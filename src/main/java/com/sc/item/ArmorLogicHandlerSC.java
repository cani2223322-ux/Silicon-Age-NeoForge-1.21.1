package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.BlockLightSC;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.energy.IEnergyItemSC;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.equipment.ArmorSuit;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.radiation.RadiationSC;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Full server-side runtime engine for Silicon Age modular armor:
 * - Mandatory liquid_helium cooling gate for active barrier & all chips
 * - Chestplate Deuterium micro-reactor (Energy Core) charging all 4 armor pieces + held tools
 * - All 30 modular chips (Helmet, Chestplate, Leggings, Boots, Universal)
 * - Radiation shield hook, Anti-Magic Horizon, EMP suppression, Dash, Void Rescue
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class ArmorLogicHandlerSC {

    private static final ResourceLocation MOD_FLIGHT = SiliconAgeMod.id("energy_armor_flight");
    private static final ResourceLocation MOD_SPEED = SiliconAgeMod.id("energy_armor_speed");
    private static final ResourceLocation MOD_STEP = SiliconAgeMod.id("energy_armor_step");

    private record SafePos(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, Vec3 pos) {}

    private static final Map<UUID, Long> LAST_DASH_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, SafePos> LAST_SAFE_POS = new ConcurrentHashMap<>();
    private static final Map<UUID, Float> FALL_TRACK = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> WAS_FLYING = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> SOFT_DESCENT_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> TIME_SLOW_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> GRAV_DOME_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> ACTIVE_SKILL_CD = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> CRYO_STEP_BY_PLAYER = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onPlayerLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent ev) {
        UUID id = ev.getEntity().getUUID();
        LAST_DASH_TICK.remove(id);
        LAST_SAFE_POS.remove(id);
        FALL_TRACK.remove(id);
        WAS_FLYING.remove(id);
        SOFT_DESCENT_UNTIL.remove(id);
        TIME_SLOW_UNTIL.remove(id);
        GRAV_DOME_UNTIL.remove(id);
        ACTIVE_SKILL_CD.remove(id);
        CRYO_STEP_BY_PLAYER.remove(id);
    }

    @SubscribeEvent
    public static void onPlayerDimChange(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent ev) {
        UUID id = ev.getEntity().getUUID();
        LAST_SAFE_POS.remove(id);
        FALL_TRACK.remove(id);
        TIME_SLOW_UNTIL.remove(id);
        GRAV_DOME_UNTIL.remove(id);
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent ev) {
        LAST_DASH_TICK.clear();
        LAST_SAFE_POS.clear();
        FALL_TRACK.clear();
        WAS_FLYING.clear();
        SOFT_DESCENT_UNTIL.clear();
        TIME_SLOW_UNTIL.clear();
        GRAV_DOME_UNTIL.clear();
        ACTIVE_SKILL_CD.clear();
        CRYO_STEP_BY_PLAYER.clear();
    }

    private static boolean radiationInstalled;

    private ArmorLogicHandlerSC() {}

    // ---- Radiation shield hook (requires RAD_SHIELD chip + EU + mandatory He + D2O) ----

    public static synchronized void installRadiationHook() {
        if (radiationInstalled) return;
        var previous = RadiationSC.fieldShield;
        RadiationSC.fieldShield = (p, incoming) -> {
            float absorbed = previous.shield(p, incoming);
            if (!(incoming > 0F) || p.level().isClientSide) return absorbed;
            absorbed = Float.isFinite(absorbed) ? Math.clamp(absorbed, 0F, incoming) : 0F;
            float remaining = incoming - absorbed;
            if (remaining <= 0F) return absorbed;

            ItemStack legs = p.getItemBySlot(EquipmentSlot.LEGS);
            if (!(legs.getItem() instanceof ItemEnergyArmorSC a)) return absorbed;
            if (!a.canUseChip(legs, ArmorChipKind.RAD_SHIELD)) return absorbed;

            int powerMode = ItemEnergyArmorSC.getPowerMode(p.getItemBySlot(EquipmentSlot.CHEST));
            float pct = switch (a.getSuit()) {
                case NANO -> 0.50F;
                case QUANTUM -> 0.75F;
                case EXO, SINGULAR -> 1.00F;
            };
            if (powerMode == EnergyArmorAndPasteSC.POWER_ECO) pct = Math.max(0.25F, pct - 0.25F);

            long euNeed = (long) Math.ceil(remaining * 25.0);
            long paid = a.discharge(legs, euNeed, a.getSuit().chargeTier(), false);
            if (paid <= 0L) return absorbed;
            float paidRatio = Math.min(1.0F, (float) paid / Math.max(1L, euNeed));

            if (p.tickCount % 20 == 0) {
                drainGasWithCryo(legs, a, "heavy_water", 1, p.tickCount);
                drainHelium(legs, a, 1, p.tickCount);
            }
            return absorbed + remaining * pct * paidRatio;
        };
        radiationInstalled = true;
    }

    // ---- Cryo-adjusted gas & mandatory helium helpers ----

    private static boolean cryoShouldSkip(ItemStack s, long tick) {
        if (!ItemEnergyArmorSC.hasChip(s, ArmorChipKind.CRYO_LOOP)) return false;
        // Per-player deterministic-ratio skip: -35% consumption (7 out of every 20 drain calls)
        UUID ownerId = CURRENT_PLAYER_ID.get();
        if (ownerId == null) {
            return Math.floorMod(tick + System.identityHashCode(s), 20) < 7;
        }
        int step = CRYO_STEP_BY_PLAYER.merge(ownerId, 1, Integer::sum);
        return Math.floorMod(step, 20) < 7;
    }

    private static final ThreadLocal<UUID> CURRENT_PLAYER_ID = new ThreadLocal<>();

    public static void drainGasWithCryo(ItemStack s, ItemEnergyArmorSC a, String gas, int mb, long tick) {
        if (mb <= 0 || cryoShouldSkip(s, tick)) return;
        a.drainGas(s, gas, mb, false);
    }

    public static void drainHelium(ItemStack s, ItemEnergyArmorSC a, int mb, long tick) {
        if (mb <= 0 || cryoShouldSkip(s, tick)) return;
        a.drainGas(s, "liquid_helium", mb, false);
    }

    private static void refundRecuperator(ItemStack s, ItemEnergyArmorSC a, long spentCombatEu) {
        if (spentCombatEu <= 0L || !ItemEnergyArmorSC.hasChip(s, ArmorChipKind.RECUPERATOR)) return;
        long refund = spentCombatEu / 5L; // 20% refund only on external combat damage / active skills
        if (refund > 0L) a.chargeInternal(s, refund);
    }

    // ---- Active skill: Dash / Phase Dash (invoked via ArmorActionPayload on [R]) ----

    public static boolean triggerDash(ServerPlayer player) {
        if (player == null || player.isSpectator()) return false;
        ItemStack legs = player.getItemBySlot(EquipmentSlot.LEGS);
        if (!(legs.getItem() instanceof ItemEnergyArmorSC a)) return false;
        if (!a.canUseChip(legs, ArmorChipKind.DASH)) return false;

        long now = player.level().getGameTime();
        long last = LAST_DASH_TICK.getOrDefault(player.getUUID(), -100L);
        int cd = a.getSuit() == ArmorSuit.SINGULAR ? 16 : 24;
        if (now - last < cd) return false;

        long cost = ArmorChipKind.DASH.euCost();
        if (a.getEnergy(legs) < cost) return false;
        Vec3 look = player.getLookAngle().normalize();
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        boolean boosted = chest.getItem() instanceof ItemEnergyArmorSC ca
                && ca.canUseChip(chest, ArmorChipKind.BOOSTER)
                && ca.getGasMb(chest, "hydrogen") >= 2;
        boolean phaseDash = a.getSuit() == ArmorSuit.SINGULAR && a.getSingularLevel(legs) >= 2;
        Vec3 phaseDest = null;
        if (phaseDash) {
            double dist = boosted ? 16.0 : 12.0;
            Vec3 eye = player.getEyePosition();
            Vec3 target = eye.add(look.scale(dist));
            HitResult hit = player.level().clip(new ClipContext(
                    eye, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            Vec3 raw = hit.getType() == HitResult.Type.MISS
                    ? target
                    : hit.getLocation().subtract(look.scale(0.8));
            phaseDest = new Vec3(raw.x, Math.max(player.level().getMinBuildHeight() + 2, raw.y), raw.z);
            ServerLevel sl = player.serverLevel();
            BlockPos destPos = BlockPos.containing(phaseDest);
            if (!sl.getWorldBorder().isWithinBounds(destPos) || sl.isOutsideBuildHeight(destPos)) {
                return false;
            }
            AABB destBox = player.getBoundingBox().move(phaseDest.subtract(player.position()));
            if (!sl.noCollision(player, destBox)) {
                Vec3 upDest = phaseDest.add(0.0, 1.0, 0.0);
                BlockPos upPos = BlockPos.containing(upDest);
                AABB upBox = player.getBoundingBox().move(upDest.subtract(player.position()));
                if (sl.isOutsideBuildHeight(upPos) || !sl.noCollision(player, upBox)) {
                    return false;
                }
                phaseDest = upDest;
            }
            if (com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                    .isTeleportBlocked(sl, player, phaseDest.x, phaseDest.y, phaseDest.z, true)) {
                return false;
            }
        }
        long paid = a.discharge(legs, cost, a.getSuit().chargeTier(), false);
        if (paid < cost) return false;
        refundRecuperator(legs, a, paid);
        drainHelium(legs, a, 2, now);
        a.addHeat(legs, 8);
        LAST_DASH_TICK.put(player.getUUID(), now);

        if (boosted) {
            drainGasWithCryo(chest, (ItemEnergyArmorSC) chest.getItem(), "hydrogen", 2, now);
        }
        if (phaseDash && phaseDest != null) {
            player.teleportTo(phaseDest.x, phaseDest.y, phaseDest.z);
            player.fallDistance = 0F;
        } else {
            // Kinetic Dash impulse (+40% with Booster)
            double k = boosted ? 2.65 : 1.9;
            Vec3 boost = new Vec3(look.x * k, Math.max(0.28, look.y * 1.1 + 0.15), look.z * k);
            player.setDeltaMovement(boost);
            player.hurtMarked = true;
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT,
                SoundSource.PLAYERS, 0.7F, 1.35F);
        return true;
    }

    /** Active chestplate skill: Annihilation Pulse (1.7.10 canonical). */
    public static boolean triggerAnnihilation(ServerPlayer player) {
        if (player == null || player.isSpectator()) return false;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof ItemEnergyArmorSC ca)
                || !ca.canUseChip(chest, ArmorChipKind.ANNIHILATION)) return false;
        // Requires full set with >= 95% charge on each worn piece
        for (EquipmentSlot eq : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack piece = player.getItemBySlot(eq);
            if (!(piece.getItem() instanceof ItemEnergyArmorSC pa) || !pa.canOperate(piece)) return false;
            if (pa.getEnergy(piece) * 100L < pa.getMaxEnergy(piece) * 95L) {
                player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "Аннигиляция требует 95% заряда на всех 4 элементах брони!")
                        .withStyle(net.minecraft.ChatFormatting.RED), true);
                return false;
            }
        }
        long now = player.level().getGameTime();
        for (EquipmentSlot eq : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack piece = player.getItemBySlot(eq);
            ItemEnergyArmorSC pa = (ItemEnergyArmorSC) piece.getItem();
            long drain = pa.getEnergy(piece) * 95L / 100L;
            pa.discharge(piece, drain, pa.getSuit().chargeTier(), false);
            drainHelium(piece, pa, 10, now);
        }
        ca.addHeat(chest, 40);
        ServerLevel sl = player.serverLevel();
        for (LivingEntity mob : sl.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(7.0), e -> e != player && e instanceof Enemy && e.isAlive())) {
            boolean boss = mob.getMaxHealth() >= 150.0F;
            mob.hurt(sl.damageSources().playerAttack(player), boss ? 100.0F : mob.getMaxHealth() * 10.0F);
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0F, 0.7F);
        return true;
    }

    /** Active chestplate skill: Time Slow (6s in 16-block radius, SM). */
    public static boolean triggerTimeSlow(ServerPlayer player) {
        if (player == null || player.isSpectator()) return false;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof ItemEnergyArmorSC ca) || !ca.canUseChip(chest, ArmorChipKind.TIME_SLOW)) return false;
        long now = player.level().getGameTime();
        if (now < ACTIVE_SKILL_CD.getOrDefault(player.getUUID(), 0L)) return false;
        long cost = ArmorChipKind.TIME_SLOW.euCost();
        if (ca.getEnergy(chest) < cost || ca.getGasMb(chest, "singular_matter") < 5) return false;
        ca.discharge(chest, cost, ca.getSuit().chargeTier(), false);
        drainGasWithCryo(chest, ca, "singular_matter", 5, now);
        drainHelium(chest, ca, 4, now);
        ca.addHeat(chest, 12);
        TIME_SLOW_UNTIL.put(player.getUUID(), now + 120L);
        ACTIVE_SKILL_CD.put(player.getUUID(), now + 200L);
        player.displayClientMessage(net.minecraft.network.chat.Component.literal("Замедление времени (6 с)")
                .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    /** Active chestplate skill: Gravitational Dome (8s 5-block dome pushing enemies & projectiles, He). */
    public static boolean triggerGravDome(ServerPlayer player) {
        if (player == null || player.isSpectator()) return false;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof ItemEnergyArmorSC ca) || !ca.canUseChip(chest, ArmorChipKind.GRAV_DOME)) return false;
        long now = player.level().getGameTime();
        if (now < ACTIVE_SKILL_CD.getOrDefault(player.getUUID(), 0L)) return false;
        long cost = ArmorChipKind.GRAV_DOME.euCost();
        if (ca.getEnergy(chest) < cost || ca.getGasMb(chest, "liquid_helium") < 10) return false;
        ca.discharge(chest, cost, ca.getSuit().chargeTier(), false);
        drainHelium(chest, ca, 10, now);
        ca.addHeat(chest, 8);
        GRAV_DOME_UNTIL.put(player.getUUID(), now + 160L);
        ACTIVE_SKILL_CD.put(player.getUUID(), now + 240L);
        player.displayClientMessage(net.minecraft.network.chat.Component.literal("Гравитационный купол (8 с)")
                .withStyle(net.minecraft.ChatFormatting.AQUA), true);
        return true;
    }

    /** Active chestplate skill: Gravity Well / Mini Black Hole (pulls enemies to look point + crush damage, SM). */
    public static boolean triggerGravWell(ServerPlayer player) {
        if (player == null || player.isSpectator()) return false;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof ItemEnergyArmorSC ca) || !ca.canUseChip(chest, ArmorChipKind.GRAV_WELL)) return false;
        long now = player.level().getGameTime();
        if (now < ACTIVE_SKILL_CD.getOrDefault(player.getUUID(), 0L)) return false;
        long cost = ArmorChipKind.GRAV_WELL.euCost();
        if (ca.getEnergy(chest) < cost || ca.getGasMb(chest, "singular_matter") < 10) return false;
        ca.discharge(chest, cost, ca.getSuit().chargeTier(), false);
        drainGasWithCryo(chest, ca, "singular_matter", 10, now);
        drainHelium(chest, ca, 5, now);
        ca.addHeat(chest, 15);
        ACTIVE_SKILL_CD.put(player.getUUID(), now + 200L);
        Vec3 center = player.getEyePosition().add(player.getLookAngle().normalize().scale(7.0));
        ServerLevel sl = player.serverLevel();
        for (LivingEntity mob : sl.getEntitiesOfClass(LivingEntity.class,
                new AABB(center, center).inflate(8.0), e -> e != player && e instanceof Enemy && e.isAlive())) {
            Vec3 pull = center.subtract(mob.position()).scale(0.6);
            mob.setDeltaMovement(pull.x, Math.max(0.15, pull.y), pull.z);
            mob.hurtMarked = true;
            mob.hurt(sl.damageSources().playerAttack(player), 18.0F);
        }
        sl.playSound(null, BlockPos.containing(center), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 0.5F);
        player.displayClientMessage(net.minecraft.network.chat.Component.literal("Грави-сингулярность!")
                .withStyle(net.minecraft.ChatFormatting.DARK_PURPLE), true);
        return true;
    }

    // ---- Incoming Damage: Physical shell always stays; EU barrier + protective chips require EU + He ----

    private static Vec3 resolveSafeOverworldSpawn(ServerLevel ow) {
        BlockPos spawn = ow.getSharedSpawnPos();
        ow.getChunk(spawn.getX() >> 4, spawn.getZ() >> 4);
        int y = ow.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
        BlockPos cand = new BlockPos(spawn.getX(), Math.clamp(y, ow.getMinBuildHeight() + 2, ow.getMaxBuildHeight() - 3), spawn.getZ());
        for (int dy = 0; dy < 16; dy++) {
            BlockPos p = cand.above(dy);
            if (ow.isOutsideBuildHeight(p) || ow.isOutsideBuildHeight(p.above())) break;
            if (!ow.getBlockState(p).blocksMotion() && !ow.getBlockState(p.above()).blocksMotion()) {
                return Vec3.atBottomCenterOf(p);
            }
        }
        return Vec3.atBottomCenterOf(cand);
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) return;
        float damage = event.getAmount();
        if (!(damage > 0F) || !Float.isFinite(damage)) return;

        var src = event.getSource();
        long gameTick = entity.level().getGameTime();

        // 1. Void Rescue (Boots chip) — intercepts fellOutOfWorld; never block /kill (genericKill)
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (src.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) {
                return;
            }
            if (src.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)) {
                if (entity instanceof ServerPlayer sp && sp.getY() < sp.level().getMinBuildHeight() - 8) {
                    ItemStack boots = sp.getItemBySlot(EquipmentSlot.FEET);
                    if (boots.getItem() instanceof ItemEnergyArmorSC ba && ba.canUseChip(boots, ArmorChipKind.VOID_RESCUE)) {
                        long cost = ArmorChipKind.VOID_RESCUE.euCost();
                        if (ba.getEnergy(boots) >= cost
                                && ba.getGasMb(boots, "singular_matter") >= 10
                                && ba.drainGas(boots, "singular_matter", 10, false) >= 10) {
                            ba.discharge(boots, cost, ba.getSuit().chargeTier(), false);
                            drainHelium(boots, ba, 5, gameTick);
                            SafePos safeRec = LAST_SAFE_POS.get(sp.getUUID());
                            Vec3 safe = null;
                            if (safeRec != null && safeRec.dim().equals(sp.level().dimension())) {
                                BlockPos bp = BlockPos.containing(safeRec.pos());
                                if (sp.serverLevel().isLoaded(bp)
                                        && !sp.serverLevel().getBlockState(bp).blocksMotion()
                                        && !sp.serverLevel().getBlockState(bp.above()).blocksMotion()) {
                                    safe = safeRec.pos();
                                }
                            }
                            if (safe != null) {
                                sp.teleportTo(safe.x, safe.y, safe.z);
                            } else if (sp.level().dimension().equals(Level.OVERWORLD)) {
                                Vec3 safeOw = resolveSafeOverworldSpawn(sp.serverLevel());
                                sp.teleportTo(safeOw.x, safeOw.y, safeOw.z);
                            } else {
                                ServerLevel ow = sp.getServer().overworld();
                                Vec3 safeOw = resolveSafeOverworldSpawn(ow);
                                sp.changeDimension(new DimensionTransition(
                                        ow, safeOw, Vec3.ZERO, sp.getYRot(), sp.getXRot(),
                                        DimensionTransition.DO_NOTHING));
                            }
                            sp.setDeltaMovement(Vec3.ZERO);
                            sp.fallDistance = 0F;
                            event.setCanceled(true);
                            sp.level().playSound(null, sp.blockPosition(), SoundEvents.CHORUS_FRUIT_TELEPORT,
                                    SoundSource.PLAYERS, 1.0F, 1.2F);
                        }
                    }
                }
                return;
            }
            // Modded super-explosions / nuclear modules (e.g. Oritech Manhattan) with BYPASSES_INVULNERABILITY
            // are allowed to fall through to Exo/Singular Full Energy Shield & Explosion Shield below!
            ItemStack ch = entity.getItemBySlot(EquipmentSlot.CHEST);
            if (!(ch.getItem() instanceof ItemEnergyArmorSC ca) || !ca.getSuit().isExoClass() || !ca.canOperate(ch)) {
                return;
            }
        }

        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        ItemEnergyArmorSC chestItem = chest.getItem() instanceof ItemEnergyArmorSC c ? c : null;

        // 2. Fall Damping (Boots)
        if (src.is(DamageTypeTags.IS_FALL)) {
            ItemStack boots = entity.getItemBySlot(EquipmentSlot.FEET);
            if (boots.getItem() instanceof ItemEnergyArmorSC ba && ba.canUseChip(boots, ArmorChipKind.FALL_DAMPING)) {
                long cost = (long) Math.ceil(damage * ArmorChipKind.FALL_DAMPING.euCost());
                if (ba.getEnergy(boots) >= cost) {
                    long paid = ba.discharge(boots, cost, ba.getSuit().chargeTier(), false);
                    if (paid >= cost) {
                        refundRecuperator(boots, ba, paid);
                        drainHelium(boots, ba, 1, gameTick);
                        event.setCanceled(true);
                        return;
                    }
                }
            }
        }

        // 3. Fire & Lava Barrier (Chestplate + Argon)
        if (src.is(DamageTypeTags.IS_FIRE) && chestItem != null && chestItem.canUseChip(chest, ArmorChipKind.FIRE_BARRIER)) {
            long cost = 40L;
            if (chestItem.getEnergy(chest) >= cost) {
                long paid = chestItem.discharge(chest, cost, chestItem.getSuit().chargeTier(), false);
                if (paid >= cost) {
                    drainGasWithCryo(chest, chestItem, "argon", 1, gameTick);
                    drainHelium(chest, chestItem, 1, gameTick);
                    entity.clearFire();
                    event.setCanceled(true);
                    return;
                }
            }
        }

        // 4. Explosion Shield (Chestplate — covers vanilla IS_EXPLOSION and modded nuclear blasts like Oritech)
        if (isExplosionLike(src) && chestItem != null && chestItem.canUseChip(chest, ArmorChipKind.EXPLOSION_SHIELD)) {
            double eff = dampedExtremeDamage(damage);
            long cost = Math.min(500_000L, Math.max(ArmorChipKind.EXPLOSION_SHIELD.euCost(),
                    (long) Math.ceil(eff * 250.0)));
            if (totalArmorEnergy(entity) >= cost) {
                long paid = drainArmorPool(entity, chest, chestItem, cost);
                if (paid >= cost) {
                    refundRecuperator(chest, chestItem, paid);
                    int he = Math.min(20, Math.max(2, (int) Math.ceil(eff * 0.04)));
                    int heat = Math.min(30, Math.max(2, (int) Math.ceil(eff * 0.06)));
                    drainHelium(chest, chestItem, he, gameTick);
                    addHeatWithEmergencyVent(entity, chest, chestItem, heat, gameTick);
                    event.setCanceled(true);
                    return;
                }
            }
        }

        // 5. Anti-Magic & Event Horizon (Chestplate + Singular Matter)
        if (chestItem != null && chestItem.canUseChip(chest, ArmorChipKind.ANTIMAGIC_HORIZON)) {
            if (FieldGeneratorBlockEntity.isMagicDamage(src)) {
                long cost = (long) Math.ceil(damage * 250.0);
                if (chestItem.getEnergy(chest) >= cost && chestItem.getGasMb(chest, "singular_matter") >= 2) {
                    long paid = chestItem.discharge(chest, cost, chestItem.getSuit().chargeTier(), false);
                    if (paid >= cost) {
                        drainGasWithCryo(chest, chestItem, "singular_matter", 2, gameTick);
                        drainHelium(chest, chestItem, 2, gameTick);
                        // Event Horizon: recover 30% of actually spent EU (never net-positive!)
                        chestItem.chargeInternal(chest, paid * 30L / 100L);
                        event.setCanceled(true);
                        return;
                    }
                }
            }
        }

        // 6. Projectile Shield (Chestplate — reflects arrows/fireballs)
        if (src.is(DamageTypeTags.IS_PROJECTILE) && chestItem != null && chestItem.canUseChip(chest, ArmorChipKind.PROJECTILE_SHIELD)) {
            long cost = ArmorChipKind.PROJECTILE_SHIELD.euCost();
            if (chestItem.getEnergy(chest) >= cost) {
                long paid = chestItem.discharge(chest, cost, chestItem.getSuit().chargeTier(), false);
                if (paid >= cost) {
                    refundRecuperator(chest, chestItem, paid);
                    drainHelium(chest, chestItem, 1, gameTick);
                    Entity direct = src.getDirectEntity();
                    if (direct instanceof Projectile proj) {
                        proj.setDeltaMovement(proj.getDeltaMovement().scale(-1.15));
                        proj.hurtMarked = true;
                    }
                    event.setCanceled(true);
                    return;
                }
            }
        }

        // 6b. Full Energy Shield (Chestplate T3+ + Full Exo/Singular Set): absorbs 100% of ANY non-void/non-kill damage!
        // Uses sub-linear damping + safe helium/heat caps on extreme nuclear hits (e.g. Oritech Manhattan module)
        // so a single mega-blast never drains 100% He or triggers instant overheat shutdown.
        if (chestItem != null && chestItem.getSuit().isExoClass()
                && chestItem.canUseChip(chest, ArmorChipKind.FULL_ENERGY_SHIELD)) {
            boolean fullExoPlus = true;
            for (ItemStack piece : entity.getArmorSlots()) {
                if (!(piece.getItem() instanceof ItemEnergyArmorSC pa) || !pa.getSuit().isExoClass() || !pa.canOperate(piece)) {
                    fullExoPlus = false;
                    break;
                }
            }
            if (fullExoPlus) {
                boolean isSingular = chestItem.getSuit() == ArmorSuit.SINGULAR;
                int pMode = ItemEnergyArmorSC.getPowerMode(chest);
                double mul = pMode == EnergyArmorAndPasteSC.POWER_COMBAT ? 1.5
                        : pMode == EnergyArmorAndPasteSC.POWER_ECO ? 0.75 : 1.0;
                if (ItemEnergyArmorSC.hasChip(chest, ArmorChipKind.DEFENSE)) mul *= 0.75;
                double eff = dampedExtremeDamage(damage);
                long maxHitEu = chestItem.getMaxEnergy(chest) / (isSingular ? 6L : 4L);
                long cost = Math.min(maxHitEu,
                        Math.max(100L, (long) Math.ceil(eff * ArmorChipKind.FULL_ENERGY_SHIELD.euCost() * mul)));
                if (totalArmorEnergy(entity) >= cost) {
                    long paid = drainArmorPool(entity, chest, chestItem, cost);
                    if (paid >= cost) {
                        refundRecuperator(chest, chestItem, paid);
                        int heDrain = Math.min(isSingular ? 60 : 90,
                                Math.max(1, (int) Math.ceil(eff * (isSingular ? 0.12 : 0.20))));
                        int heatGain = Math.min(isSingular ? 120 : 80,
                                Math.max(2, (int) Math.ceil(eff * (isSingular ? 0.22 : 0.25))));
                        drainHelium(chest, chestItem, heDrain, gameTick);
                        addHeatWithEmergencyVent(entity, chest, chestItem, heatGain, gameTick);
                        event.setCanceled(true);
                        return;
                    }
                }
            }
        }

        // 7. Standard EU Energy Barrier across all pieces that have BOTH EU > 0 AND Liquid Helium > 0!
        // Pieces with 0 EU or 0 He still give vanilla ArmorMaterial physical protection automatically.
        float absorbed = 0F;
        double effDamage = dampedExtremeDamage(damage);
        for (ItemStack s : entity.getArmorSlots()) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC a)) continue;
            if (!a.canOperate(s)) continue;
            float ratio = switch (a.getSuit()) {
                case NANO -> 0.85F;
                case QUANTUM -> 0.95F;
                case EXO -> 0.99F;
                case SINGULAR -> 1.00F;
            };
            float share = damage * 0.25F * ratio;
            double effShare = (a.getSuit().isExoClass() ? effDamage : damage) * 0.25D * ratio;
            double costPerHp = a.getSuit().euPerDamage()
                    * (ItemEnergyArmorSC.hasChip(s, ArmorChipKind.DEFENSE) ? 0.75 : 1.0);
            long want = (long) Math.ceil(effShare * costPerHp);
            if (a.getSuit().isExoClass()) {
                want = Math.min(want, a.getMaxEnergy(s) / (a.getSuit() == ArmorSuit.SINGULAR ? 8L : 4L));
            }
            long paid = a.discharge(s, want, a.getSuit().chargeTier(), false);
            if (paid > 0L) {
                float blocked = (want > 0L && paid >= want)
                        ? share
                        : (want > 0L ? Math.min(share, share * ((float) paid / (float) want)) : 0F);
                absorbed += blocked;
                refundRecuperator(s, a, paid);
                if (blocked >= 0.5F) {
                    int heDrain = Math.min(8, Math.max(1, (int) Math.ceil(effShare * 0.04)));
                    int heatGain = Math.min(25, Math.max(1, (int) Math.round(Math.min(blocked, 25.0F) * 0.8F)));
                    drainHelium(s, a, heDrain, gameTick);
                    addHeatWithEmergencyVent(entity, s, a, heatGain, gameTick);
                }
            }
        }
        if (absorbed > 0F) {
            float left = Math.max(0F, damage - absorbed);
            if (left <= 0.001F) event.setCanceled(true);
            else event.setAmount(left);
        }
    }

    private static boolean isExplosionLike(net.minecraft.world.damagesource.DamageSource src) {
        if (src.is(DamageTypeTags.IS_EXPLOSION)) return true;
        String id = src.getMsgId().toLowerCase(java.util.Locale.ROOT);
        return id.contains("explos") || id.contains("blast") || id.contains("nuke")
                || id.contains("nuclear") || id.contains("bomb") || id.contains("detonat")
                || id.contains("manhattan");
    }

    /** Sub-linear damping above 100 HP so mega-nuclear blasts (e.g. 5 000..100 000 HP) stay survivable. */
    private static double dampedExtremeDamage(double damage) {
        if (damage <= 100.0D) return damage;
        return 100.0D + 45.0D * (Math.log(1.0D + (damage - 100.0D) / 50.0D) / Math.log(2.0D));
    }

    private static long totalArmorEnergy(LivingEntity entity) {
        long sum = 0L;
        for (ItemStack piece : entity.getArmorSlots()) {
            if (piece.getItem() instanceof ItemEnergyArmorSC pa && pa.canOperate(piece)) {
                sum += pa.getEnergy(piece);
            }
        }
        return sum;
    }

    /** Discharges {@code cost} from primary piece first, then borrows remaining EU from other worn armor pieces. */
    private static long drainArmorPool(LivingEntity entity, ItemStack primary, ItemEnergyArmorSC primaryItem, long cost) {
        long paid = primaryItem.discharge(primary, cost, primaryItem.getSuit().chargeTier(), false);
        long rem = cost - paid;
        if (rem <= 0L) return paid;
        for (ItemStack piece : entity.getArmorSlots()) {
            if (rem <= 0L) break;
            if (piece == primary || !(piece.getItem() instanceof ItemEnergyArmorSC pa) || !pa.canOperate(piece)) continue;
            long p = pa.discharge(piece, rem, pa.getSuit().chargeTier(), false);
            paid += p;
            rem -= p;
        }
        return paid;
    }

    /** Adds heat and triggers HEAT_VENT immediately on overheat so the suit stays online for multi-tick blasts. */
    private static void addHeatWithEmergencyVent(
            LivingEntity entity, ItemStack piece, ItemEnergyArmorSC armor, int heatGain, long gameTick
    ) {
        if (armor.addHeat(piece, heatGain) && armor.canUseChip(piece, ArmorChipKind.HEAT_VENT)) {
            long cost = ArmorChipKind.HEAT_VENT.euCost();
            if (armor.getEnergy(piece) >= cost && armor.getGasMb(piece, "liquid_helium") >= 5) {
                armor.discharge(piece, cost, armor.getSuit().chargeTier(), false);
                drainHelium(piece, armor, 5, gameTick);
                armor.setHeat(piece, armor.getMaxHeat(piece) / 2);
                if (entity instanceof ServerPlayer sp) {
                    sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                            "Аварийный сброс тепла (-50%)!").withStyle(net.minecraft.ChatFormatting.AQUA), true);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onKnockback(LivingKnockBackEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) return;
        ItemStack legs = entity.getItemBySlot(EquipmentSlot.LEGS);
        if (legs.getItem() instanceof ItemEnergyArmorSC a && a.canUseChip(legs, ArmorChipKind.GRAV_ANCHOR)) {
            long cost = ArmorChipKind.GRAV_ANCHOR.euCost();
            if (a.getEnergy(legs) >= cost && a.discharge(legs, cost, a.getSuit().chargeTier(), false) >= cost) {
                drainGasWithCryo(legs, a, "heavy_water", 1, entity.level().getGameTime());
                event.setCanceled(true);
            }
        }
    }

    // ---- Main Player Tick ----

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (p.level().isClientSide) return;
        if (p.isSpectator() || !p.isAlive()) {
            ItemStack deadChest = p.getItemBySlot(EquipmentSlot.CHEST);
            if (deadChest.getItem() instanceof ItemEnergyArmorSC) {
                ItemEnergyArmorSC.setFlightVisualActive(deadChest, false);
            }
            syncAttribute(p, NeoForgeMod.CREATIVE_FLIGHT, MOD_FLIGHT, false, 1.0, AttributeModifier.Operation.ADD_VALUE);
            syncAttribute(p, Attributes.MOVEMENT_SPEED, MOD_SPEED, false, 0.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            syncAttribute(p, Attributes.STEP_HEIGHT, MOD_STEP, false, 0.0, AttributeModifier.Operation.ADD_VALUE);
            WAS_FLYING.remove(p.getUUID());
            SOFT_DESCENT_UNTIL.remove(p.getUUID());
            FALL_TRACK.remove(p.getUUID());
            TIME_SLOW_UNTIL.remove(p.getUUID());
            GRAV_DOME_UNTIL.remove(p.getUUID());
            return;
        }
        long tick = p.level().getGameTime();
        boolean everySec = (tick % 20L) == 0L;
        boolean everyHalfSec = (tick % 10L) == 0L;

        UUID prev = CURRENT_PLAYER_ID.get();
        CURRENT_PLAYER_ID.set(p.getUUID());
        try {
            // 1. Migrate & tick EMP jam counters on all worn armor (throttled to 2 Hz to avoid 20 Hz packet spam)
        for (ItemStack s : p.getArmorSlots()) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC)) continue;
            ItemEnergyArmorSC.ensureMigrated(s);
            if (everyHalfSec) {
                int jam = ItemEnergyArmorSC.getJamTicks(s);
                if (jam > 0) ItemEnergyArmorSC.setJamTicks(s, Math.max(0, jam - 10));
            }
        }

        // Track safe ground position (dimension-aware!) for Void Rescue & fall distance for Grav Strike
        if (p.onGround() && p.getY() > p.level().getMinBuildHeight() + 4) {
            LAST_SAFE_POS.put(p.getUUID(), new SafePos(p.level().dimension(), p.position()));
        }

        ItemStack head = p.getItemBySlot(EquipmentSlot.HEAD);
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        ItemStack legs = p.getItemBySlot(EquipmentSlot.LEGS);
        ItemStack feet = p.getItemBySlot(EquipmentSlot.FEET);

        ItemEnergyArmorSC headItem = head.getItem() instanceof ItemEnergyArmorSC a ? a : null;
        ItemEnergyArmorSC chestItem = chest.getItem() instanceof ItemEnergyArmorSC a ? a : null;
        ItemEnergyArmorSC legsItem = legs.getItem() instanceof ItemEnergyArmorSC a ? a : null;
        ItemEnergyArmorSC feetItem = feet.getItem() instanceof ItemEnergyArmorSC a ? a : null;

        // 2. Chestplate Energy Core (Deuterium Micro-Reactor) — can start at 0 EU!
        boolean coreGenerated = false;
        if (chestItem != null && chestItem.canCoreOperate(chest)) {
            coreGenerated = tickChestplateCore(p, chest, chestItem, tick, everyHalfSec);
        }

        // 3. Chestplate internal power distribution to held/hotbar energy tools (throttled to 2 Hz)
        if (everyHalfSec && chestItem != null && chestItem.canOperate(chest)) {
            long budget = chestItem.getSuit().chargeTier().getVoltage()
                    * (ItemEnergyArmorSC.hasChip(chest, ArmorChipKind.POWER) ? 2L : 1L) * 10L;
            for (int i = -2; i < 9 && budget > 0; i++) {
                if (i == p.getInventory().selected) continue;
                ItemStack target = i == -2 ? p.getMainHandItem()
                        : i == -1 ? p.getOffhandItem()
                        : p.getInventory().getItem(i);
                if (target == chest || !(target.getItem() instanceof IEnergyItemSC item)) continue;
                long offered = Math.min(budget, chestItem.getEnergy(chest));
                if (offered <= 0) break;
                long accepted = item.charge(target, offered, chestItem.getSuit().chargeTier(), false);
                budget -= chestItem.discharge(chest, accepted, chestItem.getSuit().chargeTier(), false);
            }
        }

        // 4. HELMET chips
        if (headItem != null) {
            tickHelmet(p, head, headItem, tick, everySec);
        }

        // 5. CHESTPLATE chips (Flight, Grav Flight, Utility Magnet/Autofeed, Regeneration, Fire)
        boolean allowFlight = false;
        if (chestItem != null) {
            allowFlight = tickChestplate(p, chest, chestItem, tick, everySec, everyHalfSec);
            ItemEnergyArmorSC.setFlightVisualActive(chest, p.getAbilities().flying);
        } else {
            TIME_SLOW_UNTIL.remove(p.getUUID());
            GRAV_DOME_UNTIL.remove(p.getUUID());
        }
        boolean wasFly = Boolean.TRUE.equals(WAS_FLYING.get(p.getUUID()));
        if (wasFly && !allowFlight && !p.onGround()) {
            // 1.7.10 safety: 5 seconds of soft descent if flight cut out mid-air (overheat/He/EU/EMP)
            SOFT_DESCENT_UNTIL.put(p.getUUID(), tick + 100L);
        }
        WAS_FLYING.put(p.getUUID(), allowFlight && p.getAbilities().flying);
        syncAttribute(p, NeoForgeMod.CREATIVE_FLIGHT, MOD_FLIGHT, allowFlight, 1.0, AttributeModifier.Operation.ADD_VALUE);

        Long softUntil = SOFT_DESCENT_UNTIL.get(p.getUUID());
        if (softUntil != null) {
            if (p.onGround() || tick > softUntil || allowFlight) {
                SOFT_DESCENT_UNTIL.remove(p.getUUID());
            } else if (p.getDeltaMovement().y < -0.22) {
                p.setDeltaMovement(p.getDeltaMovement().x, -0.22, p.getDeltaMovement().z);
                p.fallDistance = 0F;
                p.hurtMarked = true;
            }
        }

        // 5b. Per-second Thermal Simulation (Heat Generation + Liquid Helium / Water / Air Cooling)
        if (everySec) {
            tickArmorThermal(p, coreGenerated, tick);
        }

        // 6. LEGGINGS chips (Mobility speed + step, Stabilizer)
        boolean allowSpeed = false;
        boolean allowStep = false;
        if (legsItem != null) {
            boolean mob = legsItem.canUseChip(legs, ArmorChipKind.MOBILITY);
            if (mob) {
                allowSpeed = true;
                allowStep = true;
                if (everySec && p.isSprinting()) {
                    legsItem.discharge(legs, ArmorChipKind.MOBILITY.euCost(), legsItem.getSuit().chargeTier(), false);
                    drainHelium(legs, legsItem, 1, tick);
                }
            }
            if (legsItem.canUseChip(legs, ArmorChipKind.STABILIZER)) {
                if (p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
                    p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    if (everySec) drainGasWithCryo(legs, legsItem, "argon", 1, tick);
                }
            }
        }
        double speedBonus = legsItem != null ? switch (legsItem.getSuit()) {
            case NANO -> 0.18;
            case QUANTUM -> 0.30;
            case EXO -> 0.42;
            case SINGULAR -> 0.55;
        } : 0.0;
        syncAttribute(p, Attributes.MOVEMENT_SPEED, MOD_SPEED, allowSpeed, speedBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        syncAttribute(p, Attributes.STEP_HEIGHT, MOD_STEP, allowStep, 0.6, AttributeModifier.Operation.ADD_VALUE);

        // 7. BOOTS chips (Fall Damping, Jump Boost, Water Walk, Grav Strike, Void Rescue slow-fall)
        if (feetItem != null) {
            tickBoots(p, feet, feetItem, tick, everySec);
        } else {
            FALL_TRACK.remove(p.getUUID());
        }
        } finally {
            if (prev == null) CURRENT_PLAYER_ID.remove();
            else CURRENT_PLAYER_ID.set(prev);
        }
    }

    private static boolean tickChestplateCore(Player p, ItemStack chest, ItemEnergyArmorSC chestItem,
                                              long tick, boolean everyHalfSec) {
        ArmorCoreKind core = ItemEnergyArmorSC.getCore(chest);
        if (core == null) return false;
        int mode = ItemEnergyArmorSC.getCoreMode(chest);

        // Check if AUTO mode actually needs energy (< 95% on any armor piece or held energy item)
        if (mode == EnergyArmorAndPasteSC.CORE_AUTO) {
            boolean needCharge = false;
            for (ItemStack s : p.getArmorSlots()) {
                if (s.getItem() instanceof ItemEnergyArmorSC a && a.getEnergy(s) * 100L < a.getMaxEnergy(s) * 95L) {
                    needCharge = true;
                    break;
                }
            }
            if (!needCharge) {
                ItemStack main = p.getMainHandItem();
                if (main.getItem() instanceof IEnergyItemSC tool && tool.getEnergy(main) * 100L < tool.getMaxEnergy(main) * 95L) {
                    needCharge = true;
                }
            }
            if (!needCharge) return false;
        }

        // Consume Deuterium + cooling He periodically
        if (tick % core.deuteriumIntervalTicks() == 0L) {
            if (chestItem.drainGas(chest, "deuterium", 1, false) <= 0) return false;
            drainHelium(chest, chestItem, 1, tick);
        } else if (chestItem.getGasMb(chest, "deuterium") <= 0) {
            return false;
        }

        if (!everyHalfSec && chestItem.getEnergy(chest) > 0L) return true;

        long remaining = everyHalfSec ? (core.euPerTick() * 10L) : core.euPerTick();
        // Distribute evenly across all worn armor pieces needing charge so all 4 pieces charge in parallel!
        int needCount = 0;
        for (ItemStack s : p.getArmorSlots()) {
            if (s.getItem() instanceof ItemEnergyArmorSC a && a.getEnergy(s) < a.getMaxEnergy(s)) needCount++;
        }
        if (needCount > 0) {
            long share = Math.max(1L, remaining / needCount);
            for (ItemStack s : p.getArmorSlots()) {
                if (remaining <= 0L) break;
                if (s.getItem() instanceof ItemEnergyArmorSC a && a.getEnergy(s) < a.getMaxEnergy(s)) {
                    remaining -= a.chargeInternal(s, Math.min(share, remaining));
                }
            }
            for (ItemStack s : p.getArmorSlots()) {
                if (remaining <= 0L) break;
                if (s.getItem() instanceof ItemEnergyArmorSC a && a.getEnergy(s) < a.getMaxEnergy(s)) {
                    remaining -= a.chargeInternal(s, remaining);
                }
            }
        }
        // Remainder charges held tool
        if (remaining > 0L) {
            ItemStack main = p.getMainHandItem();
            if (main.getItem() instanceof IEnergyItemSC tool) {
                tool.charge(main, remaining, chestItem.getSuit().chargeTier(), false);
            }
        }
        return true;
    }

    /** Public helper for per-second armor heat generation & Liquid Helium / air / water cooling. */
    public static void tickArmorThermal(Player p, boolean coreGenerated, long tick) {
        int powerMode = ItemEnergyArmorSC.getPowerMode(p.getItemBySlot(EquipmentSlot.CHEST));
        float modeHeatMul = powerMode == EnergyArmorAndPasteSC.POWER_COMBAT ? 1.35F
                : powerMode == EnergyArmorAndPasteSC.POWER_ECO ? 0.75F : 1.0F;
        boolean inNether = p.level().dimension() == net.minecraft.world.level.Level.NETHER;
        boolean wet = p.isInWaterRainOrBubble();

        for (ItemStack s : p.getArmorSlots()) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC a)) continue;
            int gain = 0;

            // Active chips heat
            if (a.canOperate(s)) {
                for (ArmorChipKind c : ItemEnergyArmorSC.getInstalledChips(s)) {
                    if (c.heat() <= 0 || !a.canUseChip(s, c)) continue;
                    // Only count flight heat while actually flying; mobility heat while sprinting
                    if ((c == ArmorChipKind.FLIGHT || c == ArmorChipKind.GRAV_FLIGHT) && !p.getAbilities().flying) continue;
                    if (c == ArmorChipKind.MOBILITY && !p.isSprinting()) continue;
                    gain += Math.max(1, Math.round(c.heat() * modeHeatMul));
                }
            }

            // Active chestplate Deuterium micro-reactor heat
            if (a.getSlotType() == ArmorItem.Type.CHESTPLATE && coreGenerated) {
                ArmorCoreKind core = ItemEnergyArmorSC.getCore(s);
                if (core != null) gain += 3 + core.tier();
            }

            // Ambient heat: Nether or on fire
            if (inNether && a.canOperate(s)) gain += 2;
            if (p.isOnFire() && !a.canUseChip(s, ArmorChipKind.FIRE_BARRIER)) gain += 3;

            // Cooling: passive air dissipation + water/rain bonus + active Liquid Helium cryo-loop
            int cool = a.getSuit().heatDissipation() * 2 + (wet ? 6 : 0);
            int curHeat = a.getHeat(s);
            if ((curHeat > 0 || gain > 0) && a.getGasMb(s, "liquid_helium") > 0) {
                int heCool = a.getSuit().heatDissipation() * 4;
                if (ItemEnergyArmorSC.hasChip(s, ArmorChipKind.CRYO_LOOP)) {
                    heCool = heCool * 3 / 2;
                }
                cool += heCool;
                if (curHeat + gain > 0) {
                    int heDrain = curHeat > a.getMaxHeat(s) / 2 ? 2 : 1;
                    drainHelium(s, a, heDrain, tick);
                }
            }

            boolean justOverheated = a.addHeat(s, gain - cool);
            if (justOverheated) {
                // HEAT_VENT chip (Singular Chestplate): emergency vent pushes mobs and drops 50% heat immediately!
                if (a.getSlotType() == ArmorItem.Type.CHESTPLATE
                        && ItemEnergyArmorSC.hasChip(s, ArmorChipKind.HEAT_VENT)
                        && !ItemEnergyArmorSC.isChipDisabled(s, ArmorChipKind.HEAT_VENT)
                        && a.getEnergy(s) >= ArmorChipKind.HEAT_VENT.euCost()
                        && a.getGasMb(s, "liquid_helium") >= 5) {
                    a.discharge(s, ArmorChipKind.HEAT_VENT.euCost(), a.getSuit().chargeTier(), false);
                    drainHelium(s, a, 5, tick);
                    a.setHeat(s, a.getMaxHeat(s) * 45 / 100);
                    for (LivingEntity mob : p.level().getEntitiesOfClass(LivingEntity.class,
                            p.getBoundingBox().inflate(5.0), e -> e != p && e instanceof Enemy && e.isAlive())) {
                        Vec3 push = mob.position().subtract(p.position()).normalize().scale(1.2);
                        mob.push(push.x, 0.4, push.z);
                    }
                    if (p instanceof ServerPlayer sp) {
                        sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                "Аварийный сброс тепла: нагрев снижен до 45%")
                                .withStyle(net.minecraft.ChatFormatting.AQUA), true);
                    }
                } else if (p instanceof ServerPlayer sp) {
                    sp.displayClientMessage(
                            net.minecraft.network.chat.Component.literal("ПЕРЕГРЕВ БРОНИ! Системы отключены до 60% охлаждения")
                                    .withStyle(net.minecraft.ChatFormatting.RED), true);
                    sp.level().playSound(null, sp.blockPosition(), SoundEvents.FIRE_EXTINGUISH,
                            SoundSource.PLAYERS, 0.8F, 1.1F);
                }
            }
        }
    }

    /** Per-second passive + water + Liquid Helium cooling for armored mobs (Wardens & Renegades). */
    public static void coolMobArmorThermal(net.minecraft.world.entity.Mob mob, long tick) {
        boolean wet = mob.isInWaterRainOrBubble();
        for (ItemStack s : mob.getArmorSlots()) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC a)) continue;
            int curHeat = a.getHeat(s);
            if (curHeat <= 0 && !ItemEnergyArmorSC.isOverheated(s)) continue;
            int cool = a.getSuit().heatDissipation() * 2 + (wet ? 6 : 0);
            if (a.getGasMb(s, "liquid_helium") > 0) {
                int heCool = a.getSuit().heatDissipation() * 4;
                cool += heCool;
                a.drainGas(s, "liquid_helium", curHeat > a.getMaxHeat(s) / 2 ? 2 : 1, false);
            }
            a.addHeat(s, -cool);
        }
    }

    private static void tickHelmet(Player p, ItemStack head, ItemEnergyArmorSC a, long tick, boolean everySec) {
        // Night Vision (SENSOR + Krypton) — instant off when disabled or out of Kr/He/EU!
        if (a.canUseChip(head, ArmorChipKind.SENSOR)) {
            if (everySec) {
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, true, false, false));
                a.discharge(head, ArmorChipKind.SENSOR.euCost(), a.getSuit().chargeTier(), false);
                drainGasWithCryo(head, a, "krypton", 1, tick);
                drainHelium(head, a, 1, tick);
            }
        } else if (ItemEnergyArmorSC.hasChip(head, ArmorChipKind.SENSOR)) {
            MobEffectInstance nv = p.getEffect(MobEffects.NIGHT_VISION);
            if (nv != null && nv.getDuration() <= 260 && nv.isAmbient()) {
                p.removeEffect(MobEffects.NIGHT_VISION);
            }
        }
        // Oxygen / Space (OXYGEN_REGEN + Oxygen)
        if (a.canUseChip(head, ArmorChipKind.OXYGEN_REGEN)) {
            if (p.isUnderWater() && p.getAirSupply() < p.getMaxAirSupply()) {
                p.setAirSupply(p.getMaxAirSupply());
                if (everySec) {
                    a.discharge(head, ArmorChipKind.OXYGEN_REGEN.euCost(), a.getSuit().chargeTier(), false);
                    drainGasWithCryo(head, a, "oxygen", 1, tick);
                    drainHelium(head, a, 1, tick);
                }
            }
        }
        // Cleanse debuffs
        if (everySec && a.canUseChip(head, ArmorChipKind.CLEANSE)) {
            var bad = List.of(MobEffects.POISON, MobEffects.WITHER, MobEffects.HUNGER,
                    MobEffects.BLINDNESS, MobEffects.CONFUSION);
            for (var eff : bad) {
                if (p.hasEffect(eff) && a.getEnergy(head) >= ArmorChipKind.CLEANSE.euCost()) {
                    a.discharge(head, ArmorChipKind.CLEANSE.euCost(), a.getSuit().chargeTier(), false);
                    p.removeEffect(eff);
                    drainHelium(head, a, 1, tick);
                }
            }
        }
        // Searchlight (Krypton + BlockLightSC)
        boolean lightOn = a.canUseChip(head, ArmorChipKind.SEARCHLIGHT);
        if (everySec && p.level() instanceof ServerLevel sl) {
            boolean prevLight = head.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                    .copyTag().getBoolean("scSearchlight");
            if (prevLight != lightOn) {
                CustomData.update(DataComponents.CUSTOM_DATA, head, t -> t.putBoolean("scSearchlight", lightOn));
            }
            if (lightOn) {
                Vec3 eye = p.getEyePosition();
                Vec3 end = eye.add(p.getLookAngle().scale(12.0));
                HitResult hit = sl.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
                BlockPos target = BlockPos.containing(hit.getLocation().subtract(p.getLookAngle().scale(0.5)));
                BlockLightSC.placeSearchlight(sl, target);
                a.discharge(head, ArmorChipKind.SEARCHLIGHT.euCost(), a.getSuit().chargeTier(), false);
                drainGasWithCryo(head, a, "krypton", 1, tick);
            }
        }
        // Ore/Threat Scanner (Krypton — client-only outline on hostiles within 24 blocks; server only consumes EU + Kr)
        if (everySec && tick % 40L == 0L && a.canUseChip(head, ArmorChipKind.ORE_SCANNER)) {
            List<LivingEntity> threats = p.level().getEntitiesOfClass(LivingEntity.class,
                    p.getBoundingBox().inflate(ArmorVisionHelperSC.THREAT_SCANNER_RANGE),
                    e -> e instanceof Enemy && e.isAlive());
            if (!threats.isEmpty()) {
                a.discharge(head, ArmorChipKind.ORE_SCANNER.euCost(), a.getSuit().chargeTier(), false);
                drainGasWithCryo(head, a, "krypton", 1, tick);
            }
        }
        // Thermal Vision (Krypton — client-only outline on ALL living entities & players within 32 blocks;
        // never applies server MobEffects.GLOWING so other players do not see highlights and Force Fields cannot block it)
        if (everySec && tick % 40L == 0L && a.canUseChip(head, ArmorChipKind.THERMAL_VISION)) {
            List<LivingEntity> living = p.level().getEntitiesOfClass(LivingEntity.class,
                    p.getBoundingBox().inflate(ArmorVisionHelperSC.THERMAL_RANGE),
                    e -> e != p && e.isAlive() && !e.isSpectator());
            if (!living.isEmpty()) {
                a.discharge(head, ArmorChipKind.THERMAL_VISION.euCost(), a.getSuit().chargeTier(), false);
                drainGasWithCryo(head, a, "krypton", 1, tick);
            }
        }
        // Solar Charge (open sky charges whole suit)
        if (everySec && a.canUseChip(head, ArmorChipKind.SOLAR) && p.level().canSeeSky(p.blockPosition().above())) {
            long gain = p.level().isDay() ? 2560L : 1280L;
            for (ItemStack piece : p.getArmorSlots()) {
                if (gain <= 0L) break;
                if (piece.getItem() instanceof ItemEnergyArmorSC pa) {
                    gain -= pa.chargeInternal(piece, gain);
                }
            }
        }
        // Auto-Feed: restores full hunger (20/20) and saturation directly via EU (no food items needed)
        if (everySec && a.canUseChip(head, ArmorChipKind.AUTO_FEED)) {
            var food = p.getFoodData();
            int missingFood = 20 - food.getFoodLevel();
            if (missingFood > 0 || food.getSaturationLevel() < 5.0F) {
                int restore = missingFood > 0 ? Math.min(4, missingFood) : 0;
                long feedCost = missingFood > 0 ? 750L * restore : 500L;
                if (a.getEnergy(head) >= feedCost) {
                    a.discharge(head, feedCost, a.getSuit().chargeTier(), false);
                    if (restore > 0) {
                        food.setFoodLevel(Math.min(20, food.getFoodLevel() + restore));
                    }
                    food.setSaturation(Math.max(food.getSaturationLevel(), Math.min(food.getFoodLevel(), 10.0F)));
                    drainHelium(head, a, 1, tick);
                }
            }
        }
    }

    private static boolean tickChestplate(Player p, ItemStack chest, ItemEnergyArmorSC a,
                                          long tick, boolean everySec, boolean everyHalfSec) {
        boolean allowFlight = false;
        // Grav Flight (Singular, He) takes priority over standard Flight (H2)
        boolean hasBooster = a.canUseChip(chest, ArmorChipKind.BOOSTER) && a.getGasMb(chest, "hydrogen") > 0;
        boolean freeFly = p.getAbilities().instabuild;
        if (a.canUseChip(chest, ArmorChipKind.GRAV_FLIGHT)) {
            allowFlight = true;
            if (p.getAbilities().flying && !freeFly) {
                if (everyHalfSec) a.discharge(chest, 160L, a.getSuit().chargeTier(), false);
                if (everySec) drainHelium(chest, a, 2, tick);
            }
        } else if (a.canUseChip(chest, ArmorChipKind.FLIGHT)) {
            allowFlight = true;
            if (p.getAbilities().flying && !freeFly) {
                if (everyHalfSec) a.discharge(chest, 80L, a.getSuit().chargeTier(), false);
                if (everySec) {
                    drainGasWithCryo(chest, a, "hydrogen", 1, tick);
                    drainHelium(chest, a, 1, tick);
                }
            }
        }
        // Engine Booster (H2): doubles flight speed while flying + consumes extra H2 & EU
        // Grav Flight (Singular, He): x3 vanilla speed (0.15F), crisp hover
        if (p instanceof ServerPlayer sp && sp.getAbilities().flying && allowFlight && !freeFly) {
            float baseFly = a.canUseChip(chest, ArmorChipKind.GRAV_FLIGHT) ? 0.15F
                    : a.getSuit().isExoClass() ? 0.08F : 0.055F;
            float targetFly = hasBooster ? Math.min(0.24F, baseFly * 1.6F) : baseFly;
            if (Math.abs(sp.getAbilities().getFlyingSpeed() - targetFly) > 0.002F) {
                sp.getAbilities().setFlyingSpeed(targetFly);
                sp.onUpdateAbilities();
            }
            if (hasBooster && everySec) {
                a.discharge(chest, ArmorChipKind.BOOSTER.euCost(), a.getSuit().chargeTier(), false);
                drainGasWithCryo(chest, a, "hydrogen", 2, tick);
            }
        } else if (p instanceof ServerPlayer sp && !freeFly
                && Math.abs(sp.getAbilities().getFlyingSpeed() - 0.05F) > 0.002F) {
            sp.getAbilities().setFlyingSpeed(0.05F);
            sp.onUpdateAbilities();
        }
        // Active Time Slow field (6s)
        if (tick < TIME_SLOW_UNTIL.getOrDefault(p.getUUID(), 0L)) {
            if (!a.canUseChip(chest, ArmorChipKind.TIME_SLOW)) {
                TIME_SLOW_UNTIL.remove(p.getUUID());
            } else if (tick % 4L == 0L) {
                for (LivingEntity mob : p.level().getEntitiesOfClass(LivingEntity.class,
                        p.getBoundingBox().inflate(16.0), e -> e != p && e instanceof Enemy && e.isAlive())) {
                    mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 4, true, false, false));
                }
                for (Projectile proj : p.level().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(16.0))) {
                    proj.setDeltaMovement(proj.getDeltaMovement().scale(0.35));
                    proj.hurtMarked = true;
                }
            }
        }
        // Active Gravitational Dome (8s)
        if (tick < GRAV_DOME_UNTIL.getOrDefault(p.getUUID(), 0L)) {
            if (!a.canUseChip(chest, ArmorChipKind.GRAV_DOME)) {
                GRAV_DOME_UNTIL.remove(p.getUUID());
            } else if (tick % 2L == 0L) {
                for (LivingEntity mob : p.level().getEntitiesOfClass(LivingEntity.class,
                        p.getBoundingBox().inflate(5.0), e -> e != p && e instanceof Enemy && e.isAlive())) {
                    Vec3 out = mob.position().subtract(p.position()).normalize().scale(0.75);
                    mob.setDeltaMovement(out.x, Math.max(0.2, out.y), out.z);
                    mob.hurtMarked = true;
                }
                for (Projectile proj : p.level().getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(5.0))) {
                    if (proj.getOwner() != p) {
                        Vec3 out = proj.position().subtract(p.position()).normalize().scale(1.1);
                        proj.setDeltaMovement(out);
                        proj.hurtMarked = true;
                    }
                }
            }
        }

        // Magnet (UTILITY): pulls items & XP within 8 blocks
        if (a.canUseChip(chest, ArmorChipKind.UTILITY)) {
            if (tick % 4L == 0L) {
                AABB box = p.getBoundingBox().inflate(8.0);
                boolean pulled = false;
                for (ItemEntity it : p.level().getEntitiesOfClass(ItemEntity.class, box, e -> !e.hasPickUpDelay() && e.isAlive())) {
                    Vec3 dir = p.position().add(0, 0.7, 0).subtract(it.position());
                    if (dir.lengthSqr() > 0.25) {
                        it.setDeltaMovement(dir.normalize().scale(0.45));
                        pulled = true;
                    }
                }
                for (ExperienceOrb xp : p.level().getEntitiesOfClass(ExperienceOrb.class, box)) {
                    Vec3 dir = p.position().add(0, 0.7, 0).subtract(xp.position());
                    if (dir.lengthSqr() > 0.25) {
                        xp.setDeltaMovement(dir.normalize().scale(0.5));
                        pulled = true;
                    }
                }
                if (pulled && everySec) {
                    a.discharge(chest, ArmorChipKind.UTILITY.euCost(), a.getSuit().chargeTier(), false);
                }
            }
        }

        // Combat Regeneration
        if (everySec && a.canUseChip(chest, ArmorChipKind.REGENERATION) && p.getHealth() < p.getMaxHealth()) {
            long cost = ArmorChipKind.REGENERATION.euCost();
            if (a.getEnergy(chest) >= cost) {
                a.discharge(chest, cost, a.getSuit().chargeTier(), false);
                float heal = switch (a.getSuit()) {
                    case NANO -> 0.5F;
                    case QUANTUM -> 1.0F;
                    case EXO -> 2.0F;
                    case SINGULAR -> 3.0F;
                };
                p.heal(heal);
                drainHelium(chest, a, 1, tick);
            }
        }
        return allowFlight;
    }

    private static void tickBoots(Player p, ItemStack feet, ItemEnergyArmorSC a, long tick, boolean everySec) {
        // Track fall for Grav Strike (clear stale distance when flying, swimming, or reset)
        if (p.getAbilities().flying || p.isInWater() || p.fallDistance == 0F) {
            if (!p.onGround()) {
                FALL_TRACK.remove(p.getUUID());
            }
        } else if (!p.onGround() && p.fallDistance > 3.5F) {
            FALL_TRACK.put(p.getUUID(), p.fallDistance);
        }
        if (p.onGround()) {
            Float peakFall = FALL_TRACK.remove(p.getUUID());
            if (peakFall != null && peakFall > 4.0F && a.canUseChip(feet, ArmorChipKind.GRAV_STRIKE)) {
                long cost = ArmorChipKind.GRAV_STRIKE.euCost();
                if (a.getEnergy(feet) >= cost && a.discharge(feet, cost, a.getSuit().chargeTier(), false) >= cost) {
                    float aoeDmg = Math.min(24.0F, peakFall * 1.5F);
                    for (LivingEntity mob : p.level().getEntitiesOfClass(LivingEntity.class,
                            p.getBoundingBox().inflate(5.0), e -> e != p && e instanceof Enemy && e.isAlive())) {
                        mob.hurt(p.damageSources().playerAttack(p), aoeDmg);
                        Vec3 push = mob.position().subtract(p.position()).normalize().scale(0.9);
                        mob.push(push.x, 0.35, push.z);
                    }
                    p.level().playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                            SoundSource.PLAYERS, 0.5F, 1.4F);
                    drainHelium(feet, a, 2, tick);
                }
            }
        }

        // Jump Boost
        if (everySec && a.canUseChip(feet, ArmorChipKind.JUMP_BOOST)) {
            int amp = a.getSuit().isExoClass() ? 2 : 1;
            p.addEffect(new MobEffectInstance(MobEffects.JUMP, 35, amp, true, false, false));
            a.discharge(feet, ArmorChipKind.JUMP_BOOST.euCost(), a.getSuit().chargeTier(), false);
            drainHelium(feet, a, 1, tick);
        }

        // Water & Lava Walk (paired with client-side physics in ArmorHudAndKeysSC to avoid flight kicks)
        if (a.canUseChip(feet, ArmorChipKind.WATER_WALK) && !p.isShiftKeyDown()) {
            BlockPos below = BlockPos.containing(p.getX(), p.getY() - 0.15, p.getZ());
            FluidState fs = p.level().getFluidState(below);
            if ((fs.is(FluidTags.WATER) || fs.is(FluidTags.LAVA)) && p.getDeltaMovement().y < 0.0) {
                double vy = p.level().getFluidState(p.blockPosition()).isEmpty() ? 0.0 : 0.06;
                p.setDeltaMovement(p.getDeltaMovement().x, vy, p.getDeltaMovement().z);
                p.setOnGround(true);
                p.fallDistance = 0F;
                if (everySec) {
                    a.discharge(feet, ArmorChipKind.WATER_WALK.euCost(), a.getSuit().chargeTier(), false);
                    drainHelium(feet, a, 1, tick);
                }
            }
        }

        // Void Rescue passive antigrav slow fall (when not sneaking) — costs EU & He, synced to client
        if (a.canUseChip(feet, ArmorChipKind.VOID_RESCUE) && !p.onGround() && !p.isShiftKeyDown()
                && !p.getAbilities().flying && p.getDeltaMovement().y < -0.25) {
            long cost = Math.max(16L, ArmorChipKind.VOID_RESCUE.euCost() / 16L);
            if (p.getAbilities().instabuild || a.discharge(feet, cost, a.getSuit().chargeTier(), true) >= cost) {
                p.setDeltaMovement(p.getDeltaMovement().x, -0.22, p.getDeltaMovement().z);
                p.fallDistance = 0F;
                p.hurtMarked = true;
                if (everySec && !p.getAbilities().instabuild) {
                    a.discharge(feet, cost, a.getSuit().chargeTier(), false);
                    drainHelium(feet, a, 1, tick);
                }
            }
        }
    }

    private static void syncAttribute(Player p, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr,
                                      ResourceLocation id, boolean active, double amount,
                                      AttributeModifier.Operation op) {
        var inst = p.getAttribute(attr);
        if (inst == null) return;
        var existing = inst.getModifier(id);
        if (active) {
            if (existing == null || Math.abs(existing.amount() - amount) > 1e-4) {
                if (existing != null) inst.removeModifier(id);
                inst.addTransientModifier(new AttributeModifier(id, amount, op));
            }
        } else if (existing != null) {
            inst.removeModifier(id);
        }
    }
}
