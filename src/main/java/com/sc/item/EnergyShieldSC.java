package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.ShieldType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Modular Silicon Age Energy Shields (Variant B: Armored Plasma Bastions).
 * Works in offhand or mainhand via standard Minecraft RMB blocking (UseAnim.BLOCK).
 * Base: absorbs directional melee & projectile hits for EU (never breaks while charged, falls back to chestplate EU).
 * Modular chips: Ricochet, Electroshock, Anti-Axe, Perfect Parry (x2 blade hit), Shield Bash,
 * Block Recuperator, Phalanx (Anti-Explosion), Riposte (+50% blocked dmg to blade),
 * EMP Screen, Absorption Horizon (magic + wave charges), Gravitational Barrier 360.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class EnergyShieldSC {
    private EnergyShieldSC() {}

    private static final String KEY_HEAT = "scHeat";
    private static final String KEY_JAM = "scEmpJam";
    private static final String KEY_SCHEME = "scSingScheme";

    private record ParryBonus(float mul, long expiresTick) {}
    private record RiposteBonus(float extraDamage, long expiresTick) {}
    private record HorizonCharge(int charges, long expiresTick) {}

    private static final Map<UUID, Long> BLOCK_START_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PARRY_COOLDOWN = new ConcurrentHashMap<>();
    private static final Map<UUID, ParryBonus> PARRY_BONUS = new ConcurrentHashMap<>();
    private static final Map<UUID, RiposteBonus> RIPOSTE_BONUS = new ConcurrentHashMap<>();
    private static final Map<UUID, HorizonCharge> HORIZON_CHARGES = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> BASH_COOLDOWN = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> SHOCK_ACTIVE = ThreadLocal.withInitial(() -> false);

    @SubscribeEvent
    public static void onPlayerLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent ev) {
        UUID id = ev.getEntity().getUUID();
        BLOCK_START_TICK.remove(id);
        PARRY_COOLDOWN.remove(id);
        PARRY_BONUS.remove(id);
        RIPOSTE_BONUS.remove(id);
        HORIZON_CHARGES.remove(id);
        BASH_COOLDOWN.remove(id);
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent ev) {
        BLOCK_START_TICK.clear();
        PARRY_COOLDOWN.clear();
        PARRY_BONUS.clear();
        RIPOSTE_BONUS.clear();
        HORIZON_CHARGES.clear();
        BASH_COOLDOWN.clear();
    }

    private static CompoundTag data(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void putInt(ItemStack s, String key, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(key, value));
    }

    public static boolean isJammed(ItemStack s) {
        return data(s).getInt(KEY_JAM) > 0;
    }

    public static SingularScheme getScheme(ItemStack s) {
        if (!(s.getItem() instanceof ItemEnergyShieldSC sh) || sh.getShieldType() != ShieldType.SINGULAR) {
            return SingularScheme.A;
        }
        return SingularScheme.byKey(data(s).getString(KEY_SCHEME));
    }

    public static void setScheme(ItemStack s, SingularScheme scheme) {
        if (s.getItem() instanceof ItemEnergyShieldSC sh && sh.getShieldType() == ShieldType.SINGULAR && scheme != null) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putString(KEY_SCHEME, scheme.key()));
        }
    }

    /** Synergy helper consumed by ItemBladeSC on melee strike (Perfect Parry -> x2 damage). */
    public static float consumeParryMultiplier(LivingEntity attacker) {
        if (!(attacker instanceof Player p)) return 1.0F;
        ParryBonus b = PARRY_BONUS.remove(p.getUUID());
        if (b != null && p.level().getGameTime() <= b.expiresTick()) {
            return b.mul();
        }
        return 1.0F;
    }

    /** Synergy helper consumed by ItemBladeSC on melee strike (Riposte -> +50% blocked damage up to +20). */
    public static float consumeRiposteDamage(LivingEntity attacker) {
        if (!(attacker instanceof Player p)) return 0.0F;
        RiposteBonus b = RIPOSTE_BONUS.remove(p.getUUID());
        if (b != null && p.level().getGameTime() <= b.expiresTick()) {
            return b.extraDamage();
        }
        return 0.0F;
    }

    /** Synergy helper consumed by ItemBladeSC Wave action (Absorption Horizon -> +25% per charge up to 8). */
    public static float consumeHorizonWaveMultiplier(LivingEntity attacker) {
        if (!(attacker instanceof Player p)) return 1.0F;
        HorizonCharge hc = HORIZON_CHARGES.remove(p.getUUID());
        if (hc != null && hc.charges() > 0 && p.level().getGameTime() <= hc.expiresTick()) {
            return 1.0F + 0.25F * Math.min(8, hc.charges());
        }
        return 1.0F;
    }

    /** Used by EmpEquipmentSC: a raised shield with SHIELD_EMP_SCREEN blocks EMP gun shots! */
    public static boolean isProtectedByShieldEmpScreen(LivingEntity target) {
        if (target == null || !target.isUsingItem()) return false;
        ItemStack active = target.getUseItem();
        if (!(active.getItem() instanceof ItemEnergyShieldSC sh)) return false;
        if (!ToolModulesSC.isChipActive(active, ToolChipKind.SHIELD_EMP_SCREEN)) return false;
        if (isJammed(active) || sh.getHeat(active) >= sh.getShieldType().heatCapacity()) return false;
        return sh.pay(active, target, ToolChipKind.SHIELD_EMP_SCREEN.euCost(), false);
    }

    /** Active skill: Shield Bash forward slam (triggered via [K] bind). */
    public static boolean triggerShieldBash(ServerPlayer player, int handIdx) {
        if (player == null || player.isSpectator()) return false;
        ItemStack s = handIdx == 1 ? player.getOffhandItem() : player.getMainHandItem();
        if (!(s.getItem() instanceof ItemEnergyShieldSC)) {
            s = player.getOffhandItem().getItem() instanceof ItemEnergyShieldSC
                    ? player.getOffhandItem() : player.getMainHandItem();
        }
        if (!(s.getItem() instanceof ItemEnergyShieldSC sh)) return false;
        if (!ToolModulesSC.isChipActive(s, ToolChipKind.SHIELD_BASH)) return false;
        if (isJammed(s) || sh.getHeat(s) >= sh.getShieldType().heatCapacity()
                || player.getCooldowns().isOnCooldown(sh)) return false;
        long now = player.level().getGameTime();
        if (now < BASH_COOLDOWN.getOrDefault(player.getUUID(), 0L)) return false;
        if (!sh.pay(s, player, ToolChipKind.SHIELD_BASH.euCost(), false)) return false;

        BASH_COOLDOWN.put(player.getUUID(), now + 40L);
        sh.addHeat(s, 10);
        Vec3 look = player.getLookAngle().normalize();
        player.setDeltaMovement(look.x * 1.35, Math.max(0.22, look.y * 0.5 + 0.18), look.z * 1.35);
        player.hurtMarked = true;

        ServerLevel sl = player.serverLevel();
        Vec3 a = player.getEyePosition();
        Vec3 b = a.add(look.scale(4.5));
        float dmg = sh.getShieldType().bashDamage();
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(1.35))) {
            if (e == player || !e.isAlive() || e.isSpectator() || player.isAlliedTo(e)) continue;
            if (e instanceof Player ep && !player.canHarmPlayer(ep)) continue;
            if (!player.hasLineOfSight(e)) continue;
            AABB box = e.getBoundingBox().inflate(1.35);
            if (!box.contains(a) && box.clip(a, b).isEmpty()) continue;
            if (e.hurt(sl.damageSources().playerAttack(player), dmg)) {
                Vec3 diff = e.position().subtract(player.position());
                Vec3 dir = diff.lengthSqr() > 1e-4 ? diff.normalize() : look;
                Vec3 push = dir.scale(1.1 + sh.getShieldType().knockback() * 0.4);
                e.push(push.x, 0.45, push.z);
                e.hurtMarked = true;
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
            }
        }
        sl.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0F, 0.75F);
        return true;
    }

    public static class ItemEnergyShieldSC extends Item implements IEnergyItemSC {
        private final ShieldType type;

        public ItemEnergyShieldSC(ShieldType type, Properties props) {
            super(props.stacksTo(1));
            this.type = type;
        }

        public ShieldType getShieldType() { return type; }
        @Override public Tier getTier(ItemStack s) { return type.chargeTier(); }
        @Override public long getMaxEnergy(ItemStack s) { return ToolModulesSC.applyCapacityMultiplier(s, type.maxCharge()); }

        @Override public long getEnergy(ItemStack s) {
            var c = s.get(SCDataComponents.EU_CHARGE.get());
            return c == null ? 0L : Math.clamp(c.energy(), 0L, getMaxEnergy(s));
        }

        private void setEnergy(ItemStack s, long v) {
            s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(Math.clamp(v, 0L, getMaxEnergy(s)), 0L));
        }

        @Override public long charge(ItemStack s, long n, Tier tier, boolean sim) {
            if (n <= 0 || tier == null || tier.ordinal() < getTier(s).ordinal()) return 0;
            long old = getEnergy(s), moved = Math.min(n, getMaxEnergy(s) - old);
            if (!sim && moved > 0) setEnergy(s, old + moved);
            return moved;
        }

        @Override public long discharge(ItemStack s, long n, Tier tier, boolean sim) {
            if (n <= 0 || tier == null) return 0;
            long old = getEnergy(s), moved = Math.min(n, old);
            if (!sim && moved > 0) setEnergy(s, old - moved);
            return moved;
        }

        public int getHeat(ItemStack s) { return Math.max(0, data(s).getInt(KEY_HEAT)); }
        public void addHeat(ItemStack s, int delta) {
            int eff = delta > 0 ? ToolModulesSC.applyHeatGain(s, delta) : delta;
            putInt(s, KEY_HEAT, Math.clamp((long) getHeat(s) + eff, 0, type.heatCapacity()));
        }

        public boolean pay(ItemStack s, @Nullable LivingEntity owner, long cost, boolean sim) {
            if (cost <= 0) return true;
            if (owner instanceof Player p && p.getAbilities().instabuild) return true;
            if (isJammed(s)) return false;
            long own = discharge(s, cost, getTier(s), true);
            long missing = cost - own;
            if (missing == 0) return sim || discharge(s, cost, getTier(s), false) == cost;
            if (owner == null) return false;
            ItemStack chest = owner.getItemBySlot(EquipmentSlot.CHEST);
            if (chest == s || isJammed(chest) || !(chest.getItem() instanceof IEnergyItemSC cEu)
                    || cEu.discharge(chest, missing, cEu.getTier(chest), true) != missing) return false;
            if (sim) return true;
            return cEu.discharge(chest, missing, cEu.getTier(chest), false) == missing
                    && (own == 0 || discharge(s, own, getTier(s), false) == own);
        }

        @Override public boolean isBarVisible(ItemStack s) { return getEnergy(s) < getMaxEnergy(s); }
        @Override public int getBarWidth(ItemStack s) { return (int) Math.round(13.0 * getEnergy(s) / Math.max(1L, getMaxEnergy(s))); }
        @Override public int getBarColor(ItemStack s) {
            return switch (type) {
                case NANO -> 0x38D4F0;
                case QUANTUM -> 0x5EC8FF;
                case EXO -> 0xD868FF;
                case SINGULAR -> 0xCC5EFF;
            };
        }

        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BLOCK; }
        @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
        @Override public boolean canPerformAction(ItemStack stack, ItemAbility itemAbility) {
            return itemAbility == ItemAbilities.SHIELD_BLOCK;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player.getCooldowns().isOnCooldown(this)) {
                return InteractionResultHolder.fail(stack);
            }
            if (!level.isClientSide) {
                BLOCK_START_TICK.put(player.getUUID(), level.getGameTime());
            }
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }

        @Override
        public void inventoryTick(ItemStack s, Level level, Entity entity, int slot, boolean selected) {
            if (level.isClientSide) return;
            int jam = data(s).getInt(KEY_JAM);
            if (jam > 0) putInt(s, KEY_JAM, jam - 1);
            int curHeat = getHeat(s);
            if (curHeat > 0) {
                int cool = ToolModulesSC.applyCooling(s, type.heatDissipation());
                putInt(s, KEY_HEAT, Math.max(0, curHeat - cool));
            }
        }
    }

    /** Active Gravitational Barrier 360: pushes nearby hostile mobs out of 3.5 blocks while holding shield up! */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post ev) {
        Player p = ev.getEntity();
        if (p.level().isClientSide || !p.isUsingItem()) return;
        ItemStack active = p.getUseItem();
        if (!(active.getItem() instanceof ItemEnergyShieldSC sh)) return;
        if (!ToolModulesSC.isChipActive(active, ToolChipKind.SHIELD_GRAV_BARRIER)) return;
        if (p.tickCount % 4 != 0) return;
        if (isJammed(active) || sh.getHeat(active) >= sh.getShieldType().heatCapacity()) return;
        boolean pushed = false;
        long stepCost = Math.ceilDiv((long) ToolChipKind.SHIELD_GRAV_BARRIER.euCost(), 5L);
        for (LivingEntity mob : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(3.5), e -> e != p && e instanceof Enemy && e.isAlive())) {
            Vec3 out = mob.position().subtract(p.position());
            if (out.lengthSqr() > 0.01 && out.lengthSqr() <= 12.25) {
                if (!pushed) {
                    if (!sh.pay(active, p, stepCost, false)) return;
                    pushed = true;
                }
                Vec3 dir = out.normalize().scale(0.55);
                mob.setDeltaMovement(dir.x, Math.max(0.15, dir.y), dir.z);
                mob.hurtMarked = true;
            }
        }
        if (pushed && p.tickCount % 20 == 0) {
            sh.addHeat(active, 2);
        }
    }

    private static boolean withinArc(LivingEntity defender, @Nullable Vec3 sourcePos, float arcDeg) {
        if (arcDeg >= 359.0F || sourcePos == null) return true;
        Vec3 look = defender.getViewVector(1.0F);
        Vec3 lookFlat = new Vec3(look.x, 0.0, look.z);
        Vec3 toSrc = new Vec3(sourcePos.x - defender.getX(), 0.0, sourcePos.z - defender.getZ());
        if (lookFlat.lengthSqr() < 1e-6 || toSrc.lengthSqr() < 1e-6) return true;
        double dot = lookFlat.normalize().dot(toSrc.normalize());
        double minDot = Math.cos(Math.toRadians(arcDeg * 0.5));
        return dot >= minDot;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent ev) {
        LivingEntity defender = ev.getEntity();
        if (defender.level().isClientSide || !defender.isUsingItem()) return;
        var src = ev.getSource();
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        ItemStack shield = defender.getUseItem();
        if (!(shield.getItem() instanceof ItemEnergyShieldSC sh)) return;
        float damage = ev.getAmount();
        if (!(damage > 0.0F)) return;

        boolean grav360 = ToolModulesSC.isChipActive(shield, ToolChipKind.SHIELD_GRAV_BARRIER);
        boolean barrierBoost = ToolModulesSC.isChipActive(shield, ToolChipKind.BLADE_BLOCK);
        float arc = grav360 ? 360.0F : Math.min(360.0F, sh.getShieldType().blockArcDeg() + (barrierBoost ? 30.0F : 0.0F));
        if (!withinArc(defender, src.getSourcePosition(), arc)) return;

        boolean isExplosion = src.is(DamageTypeTags.IS_EXPLOSION);
        boolean isProjectile = src.is(DamageTypeTags.IS_PROJECTILE);
        boolean isMagic = FieldGeneratorBlockEntity.isMagicDamage(src);

        // Explosions require SHIELD_PHALANX chip; mod magic requires SHIELD_HORIZON chip
        if (isExplosion && !ToolModulesSC.isChipActive(shield, ToolChipKind.SHIELD_PHALANX)) return;
        if (isMagic && !ToolModulesSC.isChipActive(shield, ToolChipKind.SHIELD_HORIZON)) return;
        if (!isExplosion && !isMagic && src.is(DamageTypeTags.BYPASSES_SHIELD)) return;

        // Check Perfect Parry window (first 7 ticks = 0.35s after raising shield, with 30t anti-spam cooldown)
        long now = defender.level().getGameTime();
        long startTick = BLOCK_START_TICK.getOrDefault(defender.getUUID(), -100L);
        boolean perfectParry = ToolModulesSC.isChipActive(shield, ToolChipKind.SHIELD_PARRY)
                && now >= PARRY_COOLDOWN.getOrDefault(defender.getUUID(), 0L)
                && (now - startTick) >= 0L && (now - startTick) <= 7L;

        // Compute EU cost
        double costPerHp = sh.getShieldType().euPerDamage() * (barrierBoost ? 0.70 : 1.0);
        long cost = perfectParry ? 0L : Math.max(50L, (long) Math.ceil(damage * costPerHp));
        if (isExplosion && !perfectParry) cost += ToolChipKind.SHIELD_PHALANX.euCost();
        if (isMagic && !perfectParry) cost += ToolChipKind.SHIELD_HORIZON.euCost();

        if (isJammed(shield) || sh.getHeat(shield) >= sh.getShieldType().heatCapacity()
                || !sh.pay(shield, defender, cost, false)) {
            // Unpowered / jammed / overheated: weak physical 35% mitigation only
            ev.setAmount(damage * 0.65F);
            return;
        }

        // Full block succeeded!
        ev.setCanceled(true);
        sh.addHeat(shield, perfectParry ? 1 : Math.max(2, (int) Math.ceil(damage * 0.35)));
        defender.level().playSound(null, defender.blockPosition(),
                perfectParry ? SoundEvents.ANVIL_LAND : SoundEvents.SHIELD_BLOCK,
                SoundSource.PLAYERS, 0.85F, perfectParry ? 1.5F : 1.15F);

        // Block Recuperator: refund 25% of spent EU into chestplate or mainhand blade
        if (cost > 0 && ToolModulesSC.isChipActive(shield, ToolChipKind.SHIELD_RECUPERATOR)) {
            long refund = cost / 4L;
            ItemStack main = defender.getMainHandItem();
            if (main != shield && main.getItem() instanceof IEnergyItemSC mEu) {
                refund -= mEu.charge(main, refund, mEu.getTier(main), false);
            }
            ItemStack chest = defender.getItemBySlot(EquipmentSlot.CHEST);
            if (refund > 0 && chest.getItem() instanceof IEnergyItemSC cEu) {
                cEu.charge(chest, refund, cEu.getTier(chest), false);
            }
        }

        // Perfect Parry reward: slow surrounding enemies + grant x2 next blade hit!
        if (perfectParry) {
            PARRY_COOLDOWN.put(defender.getUUID(), now + 30L);
            PARRY_BONUS.put(defender.getUUID(), new ParryBonus(2.0F, now + 100L));
            for (LivingEntity mob : defender.level().getEntitiesOfClass(LivingEntity.class,
                    defender.getBoundingBox().inflate(4.0), e -> e != defender && e instanceof Enemy && e.isAlive())) {
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3));
            }
            if (defender instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Идеальное парирование! Следующий удар x2"), true);
            }
        }

        // Riposte: accumulate 50% of blocked damage (up to +20) for next blade strike!
        if (ToolModulesSC.isChipActive(shield, ToolChipKind.SHIELD_RIPOSTE)) {
            RiposteBonus prev = RIPOSTE_BONUS.get(defender.getUUID());
            float acc = (prev != null && now <= prev.expiresTick()) ? prev.extraDamage() : 0.0F;
            float next = Math.min(20.0F, acc + damage * 0.5F);
            RIPOSTE_BONUS.put(defender.getUUID(), new RiposteBonus(next, now + 100L));
        }

        // Absorption Horizon: projectiles & magic add up to 8 wave charges (+25% each)
        if ((isProjectile || isMagic) && ToolModulesSC.isChipActive(shield, ToolChipKind.SHIELD_HORIZON)) {
            HorizonCharge prev = HORIZON_CHARGES.get(defender.getUUID());
            int cur = (prev != null && now <= prev.expiresTick()) ? prev.charges() : 0;
            HORIZON_CHARGES.put(defender.getUUID(), new HorizonCharge(Math.min(8, cur + 1), now + 200L));
        }

        // Projectile Ricochet
        if (isProjectile && ToolModulesSC.isChipActive(shield, ToolChipKind.BLADE_DEFLECT)
                && src.getDirectEntity() instanceof Projectile proj) {
            Vec3 rev = proj.getDeltaMovement().scale(-1.25);
            if (rev.lengthSqr() < 0.04) {
                rev = defender.getLookAngle().normalize().scale(1.25);
            }
            if (proj.getOwner() != defender) {
                proj.setOwner(defender);
            }
            proj.setDeltaMovement(rev);
            proj.setPos(proj.position().add(rev.normalize().scale(0.4)));
            proj.hurtMarked = true;
        }

        // Melee attacker reactions: Knockback + Electroshock + Anti-Axe check
        if (src.getDirectEntity() instanceof LivingEntity attacker && attacker != defender) {
            Vec3 away = attacker.position().subtract(defender.position());
            if (away.lengthSqr() > 1e-4) {
                Vec3 push = away.normalize().scale(sh.getShieldType().knockback());
                attacker.push(push.x, 0.2, push.z);
                attacker.hurtMarked = true;
            }
            boolean pvpAllowed = !(defender instanceof Player dp && attacker instanceof Player ap && !dp.canHarmPlayer(ap));
            if (pvpAllowed && !SHOCK_ACTIVE.get() && ToolModulesSC.isChipActive(shield, ToolChipKind.SHIELD_SHOCK)
                    && sh.pay(shield, defender, ToolChipKind.SHIELD_SHOCK.euCost(), false)) {
                SHOCK_ACTIVE.set(true);
                try {
                    attacker.hurt(defender.damageSources().indirectMagic(defender, defender), 6.0F);
                    attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
                } finally {
                    SHOCK_ACTIVE.set(false);
                }
            }
            // Axe shield-disable check (vanilla = 100 ticks; Exo/Singular immune; Anti-Axe reduces T1-T2 to 20 ticks!)
            if (defender instanceof Player dp && attacker.getMainHandItem().getItem() instanceof AxeItem) {
                boolean antiAxe = ToolModulesSC.isChipActive(shield, ToolChipKind.SHIELD_ANTI_AXE);
                boolean immune = sh.getShieldType().isExoClass()
                        || (antiAxe && sh.getShieldType().ordinal() >= 2);
                if (!immune) {
                    int cd = antiAxe ? 20 : 100;
                    dp.getCooldowns().addCooldown(sh, cd);
                    dp.stopUsingItem();
                }
            }
        }
    }
}
