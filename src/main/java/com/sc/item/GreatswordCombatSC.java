package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.equipment.BladeFeature;
import com.sc.equipment.BladeType;
import com.sc.equipment.ToolChipKind;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Heavy armored Two-Handed Energy Greatswords (Variant B) and their 8 unique chips:
 * - Soft two-handed balance: 100% damage with empty offhand, -25% with any item/shield in offhand.
 * - Weighty attack rhythm (1.15 - 1.25 att/s) with extended reach (+0.60 - +1.10 blocks).
 * - Full compatibility with all universal chips, all 1-handed blade chips, and the 8 unique GREATSWORD_* chips.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class GreatswordCombatSC {

    private GreatswordCombatSC() {}

    private static final int SHATTER_DURATION_TICKS = 100;
    private static final int JUGGERNAUT_WINDOW_TICKS = 60;
    private static final String GS_ACT = "scGsAct";
    private static final int GS_ACT_BLADE_FALLBACK = -2;
    private static final ResourceLocation MOD_JUGGERNAUT_SPEED = SiliconAgeMod.id("greatsword_juggernaut_speed");

    private static final ToolChipKind[] GS_ACTION_CHIPS = {
            ToolChipKind.GREATSWORD_SEISMIC_SLAM,
            ToolChipKind.GREATSWORD_FISSURE,
            ToolChipKind.GREATSWORD_TITAN_COLLAPSE,
            ToolChipKind.GREATSWORD_VORTEX_WHIRLWIND
    };

    private record TimedStacks(int stacks, long expiresTick) {}
    private record PendingCollapse(ResourceKey<Level> dim, UUID attackerId, WeakReference<Player> attackerRef,
                                   List<UUID> targets, long executeTick, float damage) {}
    private record PendingWhirlwind(ResourceKey<Level> dim, UUID attackerId, WeakReference<Player> attackerRef,
                                    InteractionHand hand, long executeTick, float damage, int slashIndex) {}

    private static final Map<UUID, TimedStacks> SHATTER_MAP = new HashMap<>();
    private static final Map<UUID, TimedStacks> JUGGERNAUT_MAP = new HashMap<>();
    private static final Map<UUID, Boolean> GUARD_BLOCKED = new HashMap<>();
    private static final List<PendingCollapse> PENDING_COLLAPSES = new ArrayList<>();
    private static final List<PendingWhirlwind> PENDING_WHIRLWINDS = new ArrayList<>();

    public static List<ToolChipKind> activeGreatswordActions(ItemStack s) {
        if (!(s.getItem() instanceof ItemGreatswordSC)) return List.of();
        List<ToolChipKind> out = new ArrayList<>();
        for (ToolChipKind k : GS_ACTION_CHIPS) {
            if (ToolModulesSC.isChipActive(s, k)) out.add(k);
        }
        return out;
    }

    @Nullable
    public static ToolChipKind getSelectedGreatswordAction(ItemStack s) {
        List<ToolChipKind> avail = activeGreatswordActions(s);
        if (avail.isEmpty()) return null;
        int raw = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt(GS_ACT);
        if (raw == GS_ACT_BLADE_FALLBACK && !ItemBladeSC.actions(s).isEmpty()) {
            return null;
        }
        if (raw > 0) {
            ToolChipKind byOrd = ToolChipKind.byOrdinal(raw);
            if (avail.contains(byOrd)) return byOrd;
        }
        return avail.getFirst();
    }

    private static String bladeFeatureRu(@Nullable BladeFeature bf) {
        if (bf == null) return "Нет";
        ToolChipKind chip = PoweredCombatToolsSC.chipForFeature(bf);
        return chip != null ? chip.ruName() : bf.name();
    }

    public static boolean hasSelectableActions(ItemStack s) {
        return !activeGreatswordActions(s).isEmpty() || !ItemBladeSC.actions(s).isEmpty();
    }

    public static String cycleSelectedGreatswordAction(ItemStack s) {
        List<ToolChipKind> avail = activeGreatswordActions(s);
        List<BladeFeature> bladeActs = ItemBladeSC.actions(s);
        boolean hasBladeAct = !bladeActs.isEmpty();
        if (avail.isEmpty()) {
            if (hasBladeAct) {
                var bf = ItemBladeSC.cycleSelectedAction(s);
                return bf != null ? bladeFeatureRu(bf) : "Клинок";
            }
            return "Нет";
        }
        ToolChipKind cur = getSelectedGreatswordAction(s);
        if (cur == null && hasBladeAct) {
            BladeFeature curBf = ItemBladeSC.getSelectedAction(s);
            int bIdx = bladeActs.indexOf(curBf);
            if (bIdx >= 0 && bIdx + 1 < bladeActs.size()) {
                BladeFeature nextBf = ItemBladeSC.cycleSelectedAction(s);
                return nextBf != null ? bladeFeatureRu(nextBf) : "Клинок";
            }
            ToolChipKind next = avail.getFirst();
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(GS_ACT, next.ordinal()));
            return next.ruName();
        }
        int curIdx = cur == null ? -1 : avail.indexOf(cur);
        if (curIdx >= 0 && curIdx + 1 < avail.size()) {
            ToolChipKind next = avail.get(curIdx + 1);
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(GS_ACT, next.ordinal()));
            return next.ruName();
        }
        if (hasBladeAct) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(GS_ACT, GS_ACT_BLADE_FALLBACK));
            BladeFeature firstBf = bladeActs.getFirst();
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt("scBladeAct", firstBf.ordinal()));
            return bladeFeatureRu(firstBf);
        }
        ToolChipKind next = avail.getFirst();
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(GS_ACT, next.ordinal()));
        return next.ruName();
    }

    public static String selectedActionNameRu(ItemStack s) {
        ToolChipKind gs = getSelectedGreatswordAction(s);
        if (gs != null) return gs.ruName();
        var bf = ItemBladeSC.getSelectedAction(s);
        return bladeFeatureRu(bf);
    }

    private static Vec3 horizontalLook(Player p) {
        Vec3 look = p.getLookAngle();
        Vec3 h = new Vec3(look.x, 0.0D, look.z);
        if (h.lengthSqr() > 1e-4D) return h.normalize();
        float rad = p.getYRot() * ((float) Math.PI / 180.0F);
        return new Vec3(-Math.sin(rad), 0.0D, Math.cos(rad));
    }

    @Nullable
    private static Player resolvePlayerInLevel(MinecraftServer server, ServerLevel sl,
                                                 UUID id, @Nullable WeakReference<Player> ref) {
        Player p = sl.getPlayerByUUID(id);
        if (p != null && p.level() == sl) return p;
        Player listed = server.getPlayerList().getPlayer(id);
        if (listed != null && listed.level() == sl) return listed;
        if (ref != null) {
            Player cached = ref.get();
            if (cached != null && !cached.isRemoved() && cached.level() == sl) return cached;
        }
        return null;
    }

    /** Soft two-handed multiplier: 1.0 when offhand is empty, 0.75 when holding any offhand item/shield. */
    public static float twoHandedDamageFactor(ItemStack stack, @Nullable LivingEntity owner) {
        if (!(stack.getItem() instanceof ItemGreatswordSC) || owner == null) return 1.0F;
        return owner.getOffhandItem().isEmpty() ? 1.0F : 0.75F;
    }

    /** Called by PoweredCombatToolsSC.damage before ev.setAmount(d). */
    public static float applyIncomingModifiers(LivingEntity attacker, LivingEntity victim,
                                               ItemStack weapon, float damage, boolean poweredHit) {
        if (!(weapon.getItem() instanceof ItemGreatswordSC)) return damage;
        float out = damage * twoHandedDamageFactor(weapon, attacker);
        if (poweredHit && ItemBladeSC.isActive(weapon) && !ItemBladeSC.isOverheated(weapon)
                && ToolModulesSC.isChipActive(weapon, ToolChipKind.GREATSWORD_JUGGERNAUT)) {
            TimedStacks combo = JUGGERNAUT_MAP.get(attacker.getUUID());
            if (combo != null && combo.expiresTick() >= attacker.level().getGameTime()) {
                out *= (1.0F + 0.15F * Math.clamp(combo.stacks(), 1, 3));
            }
        }
        return out;
    }

    public static class ItemGreatswordSC extends ItemBladeSC {
        public ItemGreatswordSC(BladeType type, Item.Properties props) {
            super(type, props.attributes(buildAttributes(type)));
        }

        private static ItemAttributeModifiers buildAttributes(BladeType type) {
            double speedDelta = switch (type) {
                case NANO -> -2.85D;
                case QUANTUM -> -2.82D;
                case EXO -> -2.78D;
                case SINGULAR -> -2.75D;
            };
            double reachBonus = switch (type) {
                case NANO -> 0.60D;
                case QUANTUM -> 0.75D;
                case EXO -> 0.90D;
                case SINGULAR -> 1.10D;
            };
            return ItemAttributeModifiers.builder()
                    .add(Attributes.ATTACK_SPEED,
                            new AttributeModifier(SiliconAgeMod.id("greatsword_speed"), speedDelta,
                                    AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .add(Attributes.ENTITY_INTERACTION_RANGE,
                            new AttributeModifier(SiliconAgeMod.id("greatsword_reach"), reachBonus,
                                    AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .build();
        }

        @Override public boolean isGreatsword() { return true; }

        @Override public long baseMaxCharge() {
            return switch (type) {
                case NANO -> 150_000L;
                case QUANTUM -> 1_500_000L;
                case EXO -> 6_000_000L;
                case SINGULAR -> 24_000_000L;
            };
        }

        @Override public int baseOffDamage() {
            return switch (type) {
                case NANO -> 6;
                case QUANTUM -> 8;
                case EXO -> 10;
                case SINGULAR -> 12;
            };
        }

        @Override public int baseOnDamage() {
            return switch (type) {
                case NANO -> 18;
                case QUANTUM -> 30;
                case EXO -> 45;
                case SINGULAR -> 60;
            };
        }

        @Override public int baseEuPerHit() {
            return switch (type) {
                case NANO -> 320;
                case QUANTUM -> 800;
                case EXO -> 1_600;
                case SINGULAR -> 2_500;
            };
        }

        @Override public int baseIdlePerSecond() {
            return switch (type) {
                case NANO -> 15;
                case QUANTUM -> 30;
                case EXO -> 60;
                case SINGULAR -> 90;
            };
        }

        public float attackSpeedPerSec() {
            return switch (type) {
                case NANO -> 1.15F;
                case QUANTUM -> 1.18F;
                case EXO -> 1.22F;
                case SINGULAR -> 1.25F;
            };
        }

        public double reachBonus() {
            return switch (type) {
                case NANO -> 0.60D;
                case QUANTUM -> 0.75D;
                case EXO -> 0.90D;
                case SINGULAR -> 1.10D;
            };
        }

        public float guardBlockRatio() {
            return switch (type) {
                case NANO -> 0.55F;
                case QUANTUM -> 0.60F;
                case EXO -> 0.68F;
                case SINGULAR -> 0.75F;
            };
        }

        @Override
        public UseAnim getUseAnimation(ItemStack stack) {
            return ToolModulesSC.isChipActive(stack, ToolChipKind.GREATSWORD_GUARD_STANCE)
                    ? UseAnim.BLOCK : UseAnim.NONE;
        }

        @Override
        public int getUseDuration(ItemStack stack, LivingEntity entity) {
            return ToolModulesSC.isChipActive(stack, ToolChipKind.GREATSWORD_GUARD_STANCE) ? 72000 : 0;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (h == InteractionHand.MAIN_HAND && !p.isShiftKeyDown()
                    && p.getOffhandItem().getItem() instanceof EnergyShieldSC.ItemEnergyShieldSC) {
                return InteractionResultHolder.pass(s);
            }
            if (p.isShiftKeyDown()) {
                return super.use(l, p, h);
            }
            if (isActive(s) && !isOverheated(s) && p.getOffhandItem().isEmpty()
                    && h == InteractionHand.MAIN_HAND
                    && ToolModulesSC.isChipActive(s, ToolChipKind.GREATSWORD_GUARD_STANCE)) {
                if (!l.isClientSide) {
                    GUARD_BLOCKED.remove(p.getUUID());
                }
                p.startUsingItem(h);
                return InteractionResultHolder.consume(s);
            }
            if (l instanceof ServerLevel server && isActive(s)) {
                triggerGreatswordOrBladeAction(server, p, s, h);
            }
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }

        @Override
        public void releaseUsing(ItemStack s, Level l, LivingEntity entity, int timeLeft) {
            if (!(l instanceof ServerLevel sl) || !(entity instanceof Player p)) return;
            int heldTicks = getUseDuration(s, entity) - timeLeft;
            boolean blockedAny = GUARD_BLOCKED.remove(p.getUUID()) != null;
            if (heldTicks >= 6 && isActive(s) && !isOverheated(s)) {
                emitGuardWave(sl, p);
            } else if (!blockedAny && isActive(s) && !isOverheated(s)) {
                triggerGreatswordOrBladeAction(sl, p, s, p.getUsedItemHand());
            }
        }

        private void emitGuardWave(ServerLevel sl, Player p) {
            Vec3 origin = p.position();
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(3.5D))) {
                if (!ItemBladeSC.canCombatTarget(p, e) || e.distanceToSqr(p) > 12.25D) continue;
                Vec3 away = e.position().subtract(origin);
                if (away.lengthSqr() > 1e-4D) {
                    Vec3 push = away.normalize().scale(0.85D);
                    e.setDeltaMovement(push.x, 0.25D, push.z);
                    e.hurtMarked = true;
                }
            }
            for (int i = 0; i < 18; i++) {
                double a = i * (2.0D * Math.PI / 18.0D);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        origin.x + Math.cos(a) * 2.4D, origin.y + 1.0D, origin.z + Math.sin(a) * 2.4D,
                        2, 0.05D, 0.05D, 0.05D, 0.02D);
            }
            sl.playSound(null, p.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.85F, 0.8F);
        }

        private boolean triggerGreatswordOrBladeAction(ServerLevel sl, Player p, ItemStack s, InteractionHand hand) {
            ToolChipKind selected = getSelectedGreatswordAction(s);
            if (selected != null && ToolModulesSC.isChipActive(s, selected)) {
                return performGreatswordAction(sl, p, s, selected, hand);
            }
            return triggerAction(sl, p, s);
        }

        public boolean performGreatswordAction(ServerLevel l, Player p, ItemStack s, ToolChipKind chip) {
            return performGreatswordAction(l, p, s, chip, InteractionHand.MAIN_HAND);
        }

        public boolean performGreatswordAction(ServerLevel l, Player p, ItemStack s, ToolChipKind chip, InteractionHand hand) {
            if (s.getItem() != this || !isActive(s) || isOverheated(s)
                    || !ToolModulesSC.isChipActive(s, chip)
                    || p.getCooldowns().isOnCooldown(this)) {
                return false;
            }
            long cost = chip.euCost();
            if (!PoweredCombatToolsSC.pay(s, p, cost, false)) return false;

            float parryMul = EnergyShieldSC.peekParryMultiplier(p);
            float riposteAdd = EnergyShieldSC.peekRiposteDamage(p);
            float twoHand = twoHandedDamageFactor(s, p);
            boolean landedHit = false;

            switch (chip) {
                case GREATSWORD_SEISMIC_SLAM -> {
                    heat(s, 6);
                    p.getCooldowns().addCooldown(this, 24);
                    float fallBonus = 1.0F + Math.clamp(p.fallDistance / 10.0F, 0.0F, 0.5F);
                    p.resetFallDistance();
                    float dmg = (baseOnDamage() * fallBonus + riposteAdd) * parryMul * twoHand;
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(5.5D))) {
                        if (!ItemBladeSC.canCombatTarget(p, e) || e.distanceToSqr(p) > 30.25D) continue;
                        if (PoweredCombatToolsSC.hit(l, p, e, dmg)) {
                            Vec3 v = e.getDeltaMovement();
                            e.setDeltaMovement(v.x, Math.max(v.y, 0.55D), v.z);
                            e.hurtMarked = true;
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
                            landedHit = true;
                        }
                    }
                    l.sendParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY() + 0.3D, p.getZ(), 2, 1.2D, 0.2D, 1.2D, 0.0D);
                    l.sendParticles(ParticleTypes.CRIT, p.getX(), p.getY() + 0.5D, p.getZ(), 24, 2.5D, 0.2D, 2.5D, 0.1D);
                    l.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7F, 0.65F);
                }
                case GREATSWORD_FISSURE -> {
                    heat(s, 8);
                    p.getCooldowns().addCooldown(this, 26);
                    Vec3 dir = horizontalLook(p);
                    Vec3 start = p.position().add(0.0D, 0.25D, 0.0D);
                    Vec3 waist = p.position().add(0.0D, 1.05D, 0.0D);
                    Vec3 clipped = l.clip(new ClipContext(waist, waist.add(dir.scale(14.0D)),
                            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
                    double maxDist = clipped.subtract(waist).horizontalDistance();
                    int maxStep = (int) Math.floor(maxDist);
                    Vec3 end = start.add(dir.scale(maxDist));
                    for (int step = 1; step <= maxStep; step++) {
                        Vec3 pt = start.add(dir.scale(step));
                        l.sendParticles(ParticleTypes.FLAME, pt.x, pt.y + 0.2D, pt.z, 3, 0.35D, 0.15D, 0.35D, 0.02D);
                        l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pt.x, pt.y + 0.35D, pt.z, 2, 0.25D, 0.15D, 0.25D, 0.01D);
                        l.sendParticles(ParticleTypes.ELECTRIC_SPARK, pt.x, pt.y + 0.5D, pt.z, 2, 0.2D, 0.2D, 0.2D, 0.04D);
                    }
                    float baseDmg = (baseOnDamage() * 1.15F + riposteAdd) * parryMul * twoHand;
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(1.6D, 2.2D, 1.6D))) {
                        if (!ItemBladeSC.canCombatTarget(p, e) || !p.hasLineOfSight(e)) continue;
                        Vec3 rel = e.position().subtract(start);
                        double proj = rel.x * dir.x + rel.z * dir.z;
                        if (proj < -0.5D || proj > maxDist + 0.15D) continue;
                        double perp = Math.abs(rel.x * -dir.z + rel.z * dir.x);
                        if (perp > 1.4D) continue;
                        float dmg = baseDmg + (e.getArmorValue() > 0 ? 5.0F : 0.0F);
                        if (PoweredCombatToolsSC.hit(l, p, e, dmg)) {
                            Vec3 v = e.getDeltaMovement();
                            e.setDeltaMovement(v.x, Math.max(v.y, 0.42D), v.z);
                            e.hurtMarked = true;
                            e.igniteForSeconds(5.0F);
                            landedHit = true;
                        }
                    }
                    l.playSound(null, p.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.85F, 0.6F);
                }
                case GREATSWORD_TITAN_COLLAPSE -> {
                    heat(s, 12);
                    p.getCooldowns().addCooldown(this, 35);
                    List<UUID> lifted = new ArrayList<>();
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(6.0D))) {
                        if (!ItemBladeSC.canCombatTarget(p, e) || e.distanceToSqr(p) > 36.0D || !p.hasLineOfSight(e)) continue;
                        e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 16, 1, false, false));
                        Vec3 v = e.getDeltaMovement();
                        e.setDeltaMovement(v.x, 0.65D, v.z);
                        e.hurtMarked = true;
                        lifted.add(e.getUUID());
                    }
                    float slamDmg = (baseOnDamage() * 1.6F + riposteAdd) * parryMul * twoHand;
                    if (!lifted.isEmpty()) {
                        PENDING_COLLAPSES.add(new PendingCollapse(
                                l.dimension(), p.getUUID(), new WeakReference<>(p),
                                lifted, l.getGameTime() + 16L, slamDmg));
                        landedHit = true;
                    }
                    l.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1.0D, p.getZ(), 28, 3.0D, 0.8D, 3.0D, 0.08D);
                    l.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.85F, 0.55F);
                }
                case GREATSWORD_VORTEX_WHIRLWIND -> {
                    heat(s, 10);
                    p.getCooldowns().addCooldown(this, 30);
                    float slashDmg = (baseOnDamage() * 0.65F + riposteAdd * 0.34F) * parryMul * twoHand;
                    if (performWhirlwindSlash(l, p, hand, slashDmg) || parryMul > 1.0F || riposteAdd > 0.0F) {
                        landedHit = true;
                    }
                    long now = l.getGameTime();
                    WeakReference<Player> ref = new WeakReference<>(p);
                    PENDING_WHIRLWINDS.add(new PendingWhirlwind(l.dimension(), p.getUUID(), ref, hand, now + 6L, slashDmg, 1));
                    PENDING_WHIRLWINDS.add(new PendingWhirlwind(l.dimension(), p.getUUID(), ref, hand, now + 12L, slashDmg, 2));
                }
                default -> {
                    return false;
                }
            }
            if (landedHit) {
                EnergyShieldSC.consumeParryMultiplier(p);
                EnergyShieldSC.consumeRiposteDamage(p);
            }
            return true;
        }
    }

    private static boolean performWhirlwindSlash(ServerLevel l, @Nullable Player p,
                                                 InteractionHand hand, float slashDmg) {
        if (p == null || !p.isAlive() || p.isSpectator() || p.level() != l) return false;
        ItemStack held = p.getItemInHand(hand);
        if (!(held.getItem() instanceof ItemGreatswordSC)
                || !ItemBladeSC.isActive(held)
                || ItemBladeSC.isOverheated(held)
                || !ToolModulesSC.isChipActive(held, ToolChipKind.GREATSWORD_VORTEX_WHIRLWIND)) {
            return false;
        }
        Vec3 anchor = p.position().add(0.0D, 1.0D, 0.0D);
        boolean anyHit = false;
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(4.5D))) {
            if (!ItemBladeSC.canCombatTarget(p, e) || e.distanceToSqr(p) > 20.25D || !p.hasLineOfSight(e)) continue;
            Vec3 pull = anchor.subtract(e.position());
            if (pull.lengthSqr() > 0.35D) {
                Vec3 v = pull.normalize().scale(0.55D);
                e.setDeltaMovement(v.x, 0.16D, v.z);
                e.hurtMarked = true;
            }
            if (PoweredCombatToolsSC.hit(l, p, e, slashDmg)) {
                anyHit = true;
            }
        }
        for (int i = 0; i < 20; i++) {
            double a = i * (2.0D * Math.PI / 20.0D);
            double r = 3.2D;
            l.sendParticles(i % 2 == 0 ? ParticleTypes.PORTAL : ParticleTypes.ELECTRIC_SPARK,
                    anchor.x + Math.cos(a) * r, anchor.y, anchor.z + Math.sin(a) * r,
                    1, 0.05D, 0.05D, 0.05D, 0.05D);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9F, 0.7F);
        return anyHit;
    }

    // ---- Passive Combat Hooks ----

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent ev) {
        LivingEntity victim = ev.getEntity();
        if (victim.level().isClientSide) return;

        // 1. Power Guard Stance damage reduction when holding right-click in mainhand with empty offhand
        var src = ev.getSource();
        if (ev.getAmount() > 0.0F
                && victim instanceof Player p && p.isUsingItem()
                && p.getUsedItemHand() == InteractionHand.MAIN_HAND
                && p.getOffhandItem().isEmpty()
                && p.getUseItem().getItem() instanceof ItemGreatswordSC gs
                && ItemBladeSC.isActive(p.getUseItem())
                && !ItemBladeSC.isOverheated(p.getUseItem())
                && ToolModulesSC.isChipActive(p.getUseItem(), ToolChipKind.GREATSWORD_GUARD_STANCE)
                && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !src.is(DamageTypeTags.BYPASSES_SHIELD)
                && !src.is(DamageTypeTags.BYPASSES_ARMOR)
                && !src.is(DamageTypeTags.IS_FIRE)
                && !src.is(DamageTypeTags.IS_DROWNING)
                && !src.is(DamageTypeTags.IS_FALL)
                && !src.is(DamageTypeTags.IS_FREEZING)
                && !src.is(DamageTypeTags.IS_EXPLOSION)
                && isInsideGuardArc(p, src.getSourcePosition())
                && !(victim.level() instanceof ServerLevel sl
                    && EnergyShieldSC.isProtectedByDomeFromAttacker(sl, victim, src.getEntity()))) {
            ItemStack held = p.getUseItem();
            if (PoweredCombatToolsSC.pay(held, p, ToolChipKind.GREATSWORD_GUARD_STANCE.euCost(), false)) {
                float reduced = ev.getAmount() * (1.0F - gs.guardBlockRatio());
                ev.setAmount(reduced);
                gs.heat(held, 2);
                GUARD_BLOCKED.put(p.getUUID(), Boolean.TRUE);
                p.level().playSound(null, p.blockPosition(), SoundEvents.SHIELD_BLOCK,
                        SoundSource.PLAYERS, 0.9F, 0.75F);
            }
        }

        // 2. Armor Shatter vulnerability (+20% / +40% incoming damage for 5 seconds)
        if (!ev.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            TimedStacks shatter = SHATTER_MAP.get(victim.getUUID());
            if (shatter != null) {
                if (shatter.expiresTick() >= victim.level().getGameTime()) {
                    ev.setAmount(ev.getAmount() * (1.0F + 0.20F * Math.clamp(shatter.stacks(), 1, 2)));
                } else {
                    SHATTER_MAP.remove(victim.getUUID());
                }
            }
        }
    }

    @SubscribeEvent
    public static void onShieldBlock(LivingShieldBlockEvent ev) {
        if (!ev.getBlocked()) return;
        LivingEntity victim = ev.getEntity();
        if (victim.level().isClientSide || !(victim instanceof Player vp)) return;
        if (vp.getUseItem().getItem() instanceof EnergyShieldSC.ItemEnergyShieldSC) return;
        if (!(ev.getDamageSource().getEntity() instanceof LivingEntity attacker)
                || ev.getDamageSource().getDirectEntity() != attacker) return;
        ItemStack main = attacker.getMainHandItem();
        if (!(main.getItem() instanceof ItemGreatswordSC)
                || !ItemBladeSC.isActive(main)
                || ItemBladeSC.isOverheated(main)
                || !ToolModulesSC.isChipActive(main, ToolChipKind.GREATSWORD_CLEAVE)) return;
        if (attacker instanceof Player ap && ap.getAttackStrengthScale(0.5F) < 0.70F) return;
        if (PoweredCombatToolsSC.pay(main, attacker, ToolChipKind.GREATSWORD_CLEAVE.euCost(), false)) {
            vp.disableShield();
        }
    }

    @SubscribeEvent
    public static void onKnockBack(LivingKnockBackEvent ev) {
        LivingEntity entity = ev.getEntity();
        if (entity.level().isClientSide) return;
        ItemStack main = entity.getMainHandItem();
        if (main.getItem() instanceof ItemGreatswordSC
                && ItemBladeSC.isActive(main)
                && !ItemBladeSC.isOverheated(main)
                && ToolModulesSC.isChipActive(main, ToolChipKind.GREATSWORD_JUGGERNAUT)) {
            ev.setCanceled(true);
        }
    }

    public static boolean canCleaveDisableShield(Player vp) {
        if (!vp.isBlocking()) return false;
        ItemStack use = vp.getUseItem();
        return use.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHIELD_BLOCK)
                && !(use.getItem() instanceof EnergyShieldSC.ItemEnergyShieldSC)
                && !(use.getItem() instanceof ItemGreatswordSC);
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post ev) {
        float cleanOutgoing = PoweredCombatToolsSC.consumeLastMeleeOutgoing(ev.getOriginalDamage());
        LivingEntity victim = ev.getEntity();
        if (victim.level().isClientSide || PoweredCombatToolsSC.isSpecialDamage() || ev.getNewDamage() <= 0.0F) return;
        if (!(ev.getSource().getEntity() instanceof LivingEntity attacker) || ev.getSource().getDirectEntity() != attacker) return;
        ItemStack main = attacker.getMainHandItem();
        if (!(main.getItem() instanceof ItemGreatswordSC) || !ItemBladeSC.isActive(main) || ItemBladeSC.isOverheated(main)) return;
        if (attacker instanceof Player ap && ap.getAttackStrengthScale(0.5F) < 0.70F) return;
        if (!(victim.level() instanceof ServerLevel sl)) return;
        long now = sl.getGameTime();

        // 1. Wide Cleave (140 deg frontal arc, 3.2 blocks, 65% clean outgoing damage, disables vanilla shields)
        if (ToolModulesSC.isChipActive(main, ToolChipKind.GREATSWORD_CLEAVE)
                && PoweredCombatToolsSC.pay(main, attacker, ToolChipKind.GREATSWORD_CLEAVE.euCost(), false)) {
            if (victim instanceof Player vp && canCleaveDisableShield(vp)) {
                vp.disableShield();
            }
            if (attacker instanceof Player p) {
                Vec3 horizLook = horizontalLook(p);
                float cleaveDmg = cleanOutgoing * 0.65F;
                for (LivingEntity extra : sl.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(3.2D))) {
                    if (extra == victim || !ItemBladeSC.canCombatTarget(p, extra)
                            || extra.distanceToSqr(p) > 10.24D || !p.hasLineOfSight(extra)) continue;
                    Vec3 to = extra.position().subtract(p.position());
                    Vec3 hTo = new Vec3(to.x, 0.0D, to.z);
                    if (hTo.lengthSqr() <= 1e-4D || horizLook.dot(hTo.normalize()) >= 0.342D) {
                        PoweredCombatToolsSC.hit(sl, p, extra, cleaveDmg);
                        if (extra instanceof Player ep && canCleaveDisableShield(ep)) {
                            ep.disableShield();
                        }
                    }
                }
            }
        }

        // 2. Armor Shatter (+20% / +40% incoming damage for 5 seconds + heavy knockback)
        if (ToolModulesSC.isChipActive(main, ToolChipKind.GREATSWORD_SHATTER)
                && PoweredCombatToolsSC.pay(main, attacker, ToolChipKind.GREATSWORD_SHATTER.euCost(), false)) {
            TimedStacks prev = SHATTER_MAP.get(victim.getUUID());
            int nextStacks = (prev != null && prev.expiresTick() >= now) ? Math.min(2, prev.stacks() + 1) : 1;
            SHATTER_MAP.put(victim.getUUID(), new TimedStacks(nextStacks, now + SHATTER_DURATION_TICKS));
            Vec3 away = victim.position().subtract(attacker.position());
            if (away.lengthSqr() > 1e-4D) {
                Vec3 push = away.normalize().scale(0.55D);
                victim.setDeltaMovement(push.x, Math.max(victim.getDeltaMovement().y, 0.18D), push.z);
                victim.hurtMarked = true;
            }
            sl.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                    8, 0.3D, 0.3D, 0.3D, 0.08D);
        }

        // 3. Titan Juggernaut combo ramp (up to 3 stacks = +45% damage + real Attack Speed boost; players only)
        if (attacker instanceof Player
                && ToolModulesSC.isChipActive(main, ToolChipKind.GREATSWORD_JUGGERNAUT)
                && PoweredCombatToolsSC.pay(main, attacker, ToolChipKind.GREATSWORD_JUGGERNAUT.euCost(), false)) {
            TimedStacks prev = JUGGERNAUT_MAP.get(attacker.getUUID());
            int nextStacks = (prev != null && prev.expiresTick() >= now) ? Math.min(3, prev.stacks() + 1) : 1;
            JUGGERNAUT_MAP.put(attacker.getUUID(), new TimedStacks(nextStacks, now + JUGGERNAUT_WINDOW_TICKS));
            attacker.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, JUGGERNAUT_WINDOW_TICKS, 0, true, false));
            applyJuggernautSpeed(attacker, nextStacks);
        }
    }

    private static boolean isInsideGuardArc(Player p, @Nullable Vec3 sourcePos) {
        if (sourcePos == null) return true;
        Vec3 hLook = horizontalLook(p);
        Vec3 to = new Vec3(sourcePos.x - p.getX(), 0.0D, sourcePos.z - p.getZ());
        if (to.lengthSqr() < 1e-6D) return true;
        return hLook.dot(to.normalize()) >= 0.1736D; // 160 deg frontal arc
    }

    private static void applyJuggernautSpeed(LivingEntity entity, int stacks) {
        AttributeInstance attr = entity.getAttribute(Attributes.ATTACK_SPEED);
        if (attr == null) return;
        attr.removeModifier(MOD_JUGGERNAUT_SPEED);
        if (stacks > 0) {
            attr.addTransientModifier(new AttributeModifier(
                    MOD_JUGGERNAUT_SPEED, 0.12D * Math.clamp(stacks, 1, 3),
                    AttributeModifier.Operation.ADD_VALUE));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post ev) {
        Player p = ev.getEntity();
        if (p.level().isClientSide) return;
        if (!p.isUsingItem()) {
            GUARD_BLOCKED.remove(p.getUUID());
        }
        AttributeInstance attr = p.getAttribute(Attributes.ATTACK_SPEED);
        if (attr != null && attr.hasModifier(MOD_JUGGERNAUT_SPEED)) {
            TimedStacks combo = JUGGERNAUT_MAP.get(p.getUUID());
            ItemStack main = p.getMainHandItem();
            boolean valid = combo != null && combo.expiresTick() >= p.level().getGameTime()
                    && main.getItem() instanceof ItemGreatswordSC
                    && ItemBladeSC.isActive(main)
                    && !ItemBladeSC.isOverheated(main)
                    && ToolModulesSC.isChipActive(main, ToolChipKind.GREATSWORD_JUGGERNAUT);
            if (!valid) {
                attr.removeModifier(MOD_JUGGERNAUT_SPEED);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent ev) {
        Player p = ev.getEntity();
        GUARD_BLOCKED.remove(p.getUUID());
        JUGGERNAUT_MAP.remove(p.getUUID());
        AttributeInstance attr = p.getAttribute(Attributes.ATTACK_SPEED);
        if (attr != null) attr.removeModifier(MOD_JUGGERNAUT_SPEED);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post ev) {
        MinecraftServer server = ev.getServer();
        if (!PENDING_COLLAPSES.isEmpty()) {
            Iterator<PendingCollapse> it = PENDING_COLLAPSES.iterator();
            while (it.hasNext()) {
                PendingCollapse pc = it.next();
                ServerLevel sl = server.getLevel(pc.dim());
                if (sl == null) {
                    it.remove();
                    continue;
                }
                if (sl.getGameTime() < pc.executeTick()) continue;
                it.remove();
                Player attacker = resolvePlayerInLevel(server, sl, pc.attackerId(), pc.attackerRef());
                boolean playedSound = false;
                for (UUID id : pc.targets()) {
                    Entity ent = sl.getEntity(id);
                    if (!(ent instanceof LivingEntity target) || !target.isAlive() || target.isSpectator()) continue;
                    if (target instanceof Player tp && tp.isCreative()) continue;
                    target.removeEffect(MobEffects.LEVITATION);
                    target.setDeltaMovement(0.0D, -1.6D, 0.0D);
                    target.hurtMarked = true;
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1));
                    if (attacker != null && attacker.isAlive() && !attacker.isSpectator()) {
                        PoweredCombatToolsSC.hit(sl, attacker, target, pc.damage());
                    } else {
                        target.hurt(sl.damageSources().fall(), pc.damage());
                    }
                    sl.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 0.5D, target.getZ(),
                            1, 0.2D, 0.2D, 0.2D, 0.0D);
                    if (!playedSound) {
                        sl.playSound(null, target.blockPosition(), SoundEvents.ANVIL_LAND,
                                SoundSource.PLAYERS, 0.9F, 0.45F);
                        playedSound = true;
                    }
                }
            }
        }

        if (!PENDING_WHIRLWINDS.isEmpty()) {
            Iterator<PendingWhirlwind> it = PENDING_WHIRLWINDS.iterator();
            while (it.hasNext()) {
                PendingWhirlwind pw = it.next();
                ServerLevel sl = server.getLevel(pw.dim());
                if (sl == null) {
                    it.remove();
                    continue;
                }
                if (sl.getGameTime() < pw.executeTick()) continue;
                it.remove();
                Player attacker = resolvePlayerInLevel(server, sl, pw.attackerId(), pw.attackerRef());
                performWhirlwindSlash(sl, attacker, pw.hand(), pw.damage());
            }
        }

        if (server.getTickCount() % 100 == 0) {
            long now = server.overworld().getGameTime();
            SHATTER_MAP.entrySet().removeIf(e -> e.getValue().expiresTick() < now);
            JUGGERNAUT_MAP.entrySet().removeIf(e -> e.getValue().expiresTick() < now);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent ev) {
        clearRuntimeStateForTest();
    }

    public static int pendingQueueCountForTest() {
        return PENDING_COLLAPSES.size() + PENDING_WHIRLWINDS.size();
    }

    public static void clearRuntimeStateForTest() {
        SHATTER_MAP.clear();
        JUGGERNAUT_MAP.clear();
        GUARD_BLOCKED.clear();
        PENDING_COLLAPSES.clear();
        PENDING_WHIRLWINDS.clear();
    }

    public static int getShatterStacks(UUID entityId, long gameTime) {
        TimedStacks ts = SHATTER_MAP.get(entityId);
        return (ts != null && ts.expiresTick() >= gameTime) ? ts.stacks() : 0;
    }

    public static int getJuggernautStacks(UUID entityId, long gameTime) {
        TimedStacks ts = JUGGERNAUT_MAP.get(entityId);
        return (ts != null && ts.expiresTick() >= gameTime) ? ts.stacks() : 0;
    }
}
