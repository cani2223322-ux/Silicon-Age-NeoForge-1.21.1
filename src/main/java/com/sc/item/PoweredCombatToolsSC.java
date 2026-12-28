package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.BladeFeature;
import com.sc.equipment.BladeType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import com.sc.equipment.WeaponType;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class PoweredCombatToolsSC {
    private PoweredCombatToolsSC() {}
    private static final String JAM = "scEmpJam", HEAT = "scHeat", ON = "scBladeOn";
    private static final String ACT = "scBladeAct", FORM = "SingForm", SCHEME = "scSingScheme";
    private static final ThreadLocal<Boolean> SPECIAL = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Float> LAST_MELEE_OUTGOING = new ThreadLocal<>();

    static float consumeLastMeleeOutgoing(float fallback) {
        Float val = LAST_MELEE_OUTGOING.get();
        LAST_MELEE_OUTGOING.remove();
        return val != null ? val : fallback;
    }

    public enum BladeForm {
        SWORD("Меч"),
        SCYTHE("Коса"),
        SPEAR("Копьё"),
        WHIP("Кнут"),
        SHIELD("Щит"),
        SINGULAR("Сингулярность");

        private final String ruName;
        BladeForm(String ruName) { this.ruName = ruName; }
        public String key() { return name().toLowerCase(Locale.ROOT); }
        public String ruName() { return ruName; }
        public static BladeForm byOrdinal(int i) {
            return values()[Math.clamp(i, 0, values().length - 1)];
        }
    }

    static CompoundTag data(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }
    static void put(ItemStack s, String k, int v) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(k, v));
    }
    static boolean jammed(ItemStack s) { return data(s).getInt(JAM) > 0; }
    static boolean isSpecialDamage() { return SPECIAL.get(); }
    private static void tickJam(ItemStack s) {
        int n = data(s).getInt(JAM);
        if (n > 0) put(s, JAM, n - 1);
    }
    private static void energy(ItemStack s, long n) {
        s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(n, 0L));
    }
    private interface Powered extends IEnergyItemSC {
        default long getEnergy(ItemStack s) {
            var c = s.get(SCDataComponents.EU_CHARGE.get());
            return c == null ? 0L : Math.clamp(c.energy(), 0L, getMaxEnergy(s));
        }
        default long charge(ItemStack s, long n, Tier tier, boolean simulate) {
            if (n <= 0 || tier == null || tier.ordinal() < getTier(s).ordinal()) return 0;
            long old = getEnergy(s), accepted = Math.min(n, getMaxEnergy(s) - old);
            if (!simulate && accepted > 0) energy(s, old + accepted);
            return accepted;
        }
        default long discharge(ItemStack s, long n, Tier tier, boolean simulate) {
            if (n <= 0 || tier == null) return 0;
            long old = getEnergy(s), extracted = Math.min(n, old);
            if (!simulate && extracted > 0) energy(s, old - extracted);
            return extracted;
        }
        default int width(ItemStack s) {
            return (int) Math.round(13.0 * getEnergy(s) / Math.max(1L, getMaxEnergy(s)));
        }
    }
    static boolean pay(ItemStack s, @Nullable LivingEntity owner, long n, boolean simulate) {
        if (n <= 0) return true;
        if (owner instanceof Player pl && pl.getAbilities().instabuild) return true;
        if (jammed(s) || !(s.getItem() instanceof IEnergyItemSC item)) return false;
        Tier tier = item.getTier(s);
        if (item.discharge(s, n, tier, true) == n)
            return simulate || item.discharge(s, n, tier, false) == n;
        if (owner == null) return false;
        ItemStack chest = owner.getItemBySlot(EquipmentSlot.CHEST);
        return chest.getItem() instanceof IEnergyItemSC battery && !jammed(chest)
            && battery.discharge(chest, n, tier, true) == n
            && (simulate || battery.discharge(chest, n, tier, false) == n);
    }
    static Vec3 endpoint(ServerLevel l, Player p, double range) {
        Vec3 a = p.getEyePosition(), b = a.add(p.getLookAngle().scale(range));
        return l.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, p)).getLocation();
    }
    static void beam(ServerLevel l, Vec3 a, Vec3 b) {
        int steps = Math.max(1, (int) Math.ceil(a.distanceTo(b) * 3));
        for (int i = 0; i <= steps; i++) {
            Vec3 v = a.lerp(b, (double) i / steps);
            l.sendParticles(ParticleTypes.ELECTRIC_SPARK, v.x, v.y, v.z, 1, 0, 0, 0, 0);
        }
    }
    static boolean hit(ServerLevel l, Player p, LivingEntity e, float damage) {
        boolean old = SPECIAL.get();
        SPECIAL.set(true);
        try { return e.hurt(l.damageSources().playerAttack(p), damage); }
        finally { SPECIAL.set(old); }
    }

    @Nullable
    public static ToolChipKind chipForFeature(BladeFeature f) {
        if (f == null) return null;
        return switch (f) {
            case CUTTING_EDGE -> ToolChipKind.BLADE_EDGE;
            case ENERGY_BLOCK -> ToolChipKind.BLADE_BLOCK;
            case LOOTING -> ToolChipKind.BLADE_LOOTING;
            case BEHEADING -> ToolChipKind.BLADE_BEHEADING;
            case ARMOR_PIERCE -> ToolChipKind.BLADE_PIERCE;
            case DEFLECT -> ToolChipKind.BLADE_DEFLECT;
            case SWEEP -> ToolChipKind.BLADE_SWEEP;
            case EXECUTE -> ToolChipKind.BLADE_EXECUTE;
            case WAVE -> ToolChipKind.BLADE_WAVE;
            case LUNGE -> ToolChipKind.BLADE_LUNGE;
            case GRAV_PULL, RIFT_STEP, GRAV_SHIELD, FORM_ATTACK,
                    CASCADE, SHEATH, PERFECT_PARRY, HUNTER_SENSE,
                    CHARGED_STRIKE, EVENT_HORIZON, CHAIN_CUT, RIPOSTE, GRAV_TETHER -> ToolChipKind.BLADE_SINGULAR;
            case BLADE -> null;
        };
    }

    public static class ItemBladeSC extends Item implements Powered {
        protected final BladeType type;
        public ItemBladeSC(BladeType type, Item.Properties props) {
            super(props.stacksTo(1));
            this.type = type;
        }
        public BladeType getBladeType() { return type; }
        public long baseMaxCharge() { return type.maxCharge(); }
        public int baseOffDamage() { return type.offDamage(); }
        public int baseOnDamage() { return type.onDamage(); }
        public int baseEuPerHit() { return type.euPerHit(); }
        public int baseIdlePerSecond() { return type.idlePerSecond(); }
        public boolean isGreatsword() { return false; }
        public Tier getTier(ItemStack s) { return type.chargeTier(); }
        public long getMaxEnergy(ItemStack s) { return ToolModulesSC.applyCapacityMultiplier(s, baseMaxCharge()); }
        public boolean isBarVisible(ItemStack s) { return getEnergy(s) < getMaxEnergy(s); }
        public int getBarWidth(ItemStack s) { return width(s); }
        public int getBarColor(ItemStack s) { return 0x36D9FF; }
        private static BladeType type(ItemStack s) { return ((ItemBladeSC) s.getItem()).type; }

        public static boolean isOverheated(ItemStack s) {
            return s.getItem() instanceof ItemBladeSC b && data(s).getInt(HEAT) >= b.type.heatCapacity();
        }

        public static boolean isJammed(ItemStack s) { return jammed(s); }

        public static boolean isActive(ItemStack s) {
            return s.getItem() instanceof ItemBladeSC b && data(s).getBoolean(ON)
                && !jammed(s) && b.getEnergy(s) > 0;
        }
        public static void setActive(ItemStack s, boolean on) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putBoolean(ON, on));
        }

        /** Base blade activation always works; all extra features require their installed & enabled ToolChipKind! */
        public static boolean isFeatureEnabled(ItemStack s, BladeFeature f) {
            if (f == null || !(s.getItem() instanceof ItemBladeSC)) return false;
            if (f == BladeFeature.BLADE) return true;
            ToolChipKind chip = chipForFeature(f);
            return chip != null && ToolModulesSC.isChipActive(s, chip);
        }

        public static void setFeatureEnabled(ItemStack s, BladeFeature f, boolean enabled) {
            ToolChipKind chip = chipForFeature(f);
            if (chip != null && ToolModulesSC.hasChip(s, chip)) {
                ToolModulesSC.setChipDisabled(s, chip, !enabled);
            }
        }

        static List<BladeFeature> actions(ItemStack s) {
            return Arrays.stream(BladeFeature.values())
                    .filter(f -> f.isAction() && isFeatureEnabled(s, f))
                    .toList();
        }
        @Nullable public static BladeFeature getSelectedAction(ItemStack s) {
            var list = actions(s);
            BladeFeature f = BladeFeature.byOrdinal(data(s).getInt(ACT));
            return list.contains(f) ? f : list.isEmpty() ? null : list.getFirst();
        }
        @Nullable public static BladeFeature cycleSelectedAction(ItemStack s) {
            var list = actions(s);
            if (list.isEmpty()) return null;
            var f = list.get((list.indexOf(getSelectedAction(s)) + 1) % list.size());
            put(s, ACT, f.ordinal());
            return f;
        }

        public static BladeForm getForm(ItemStack s) {
            if (!(s.getItem() instanceof ItemBladeSC)
                    || s.getItem() instanceof GreatswordCombatSC.ItemGreatswordSC
                    || type(s) != BladeType.SINGULAR
                    || !ToolModulesSC.isChipActive(s, ToolChipKind.BLADE_SINGULAR)) {
                return BladeForm.SWORD;
            }
            return BladeForm.byOrdinal(data(s).getInt(FORM));
        }
        public static void setForm(ItemStack s, BladeForm f) {
            if (s.getItem() instanceof GreatswordCombatSC.ItemGreatswordSC) {
                put(s, FORM, 0);
                return;
            }
            put(s, FORM, (type(s) == BladeType.SINGULAR && ToolModulesSC.isChipActive(s, ToolChipKind.BLADE_SINGULAR))
                    ? f.ordinal() : 0);
        }
        public static BladeForm cycleForm(ItemStack s) {
            if (s.getItem() instanceof GreatswordCombatSC.ItemGreatswordSC
                    || type(s) != BladeType.SINGULAR
                    || !ToolModulesSC.isChipActive(s, ToolChipKind.BLADE_SINGULAR)) {
                return BladeForm.SWORD;
            }
            setForm(s, BladeForm.values()[(getForm(s).ordinal() + 1) % BladeForm.values().length]);
            return getForm(s);
        }

        public static SingularScheme getScheme(ItemStack s) {
            if (!(s.getItem() instanceof ItemBladeSC) || type(s) != BladeType.SINGULAR) {
                return SingularScheme.A;
            }
            return SingularScheme.byOrdinal(data(s).getInt(SCHEME));
        }

        public static void setScheme(ItemStack s, SingularScheme scheme) {
            if (s.getItem() instanceof ItemBladeSC && type(s) == BladeType.SINGULAR && scheme != null) {
                put(s, SCHEME, scheme.ordinal());
            }
        }

        void heat(ItemStack s, int n) {
            int eff = n > 0 ? ToolModulesSC.applyHeatGain(s, n) : n;
            put(s, HEAT, Math.clamp((long) data(s).getInt(HEAT) + eff, 0, type.heatCapacity()));
        }

        @Override
        public float getDestroySpeed(ItemStack s, BlockState state) {
            if (isActive(s) && ToolModulesSC.isChipActive(s, ToolChipKind.BLADE_EDGE)
                    && (state.is(Blocks.COBWEB) || state.is(BlockTags.LEAVES) || state.is(BlockTags.WOOL))) {
                return 24.0F;
            }
            return super.getDestroySpeed(s, state);
        }

        @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (h == InteractionHand.MAIN_HAND && !p.isShiftKeyDown()
                    && p.getOffhandItem().getItem() instanceof EnergyShieldSC.ItemEnergyShieldSC) {
                return InteractionResultHolder.pass(s);
            }
            if (l instanceof ServerLevel server) {
                if (p.isShiftKeyDown()) {
                    if (!isGreatsword() && type == BladeType.SINGULAR && ToolModulesSC.isChipActive(s, ToolChipKind.BLADE_SINGULAR)
                            && p.isSprinting() && p.getOffhandItem().isEmpty()) {
                        p.displayClientMessage(Component.literal("Форма клинка: " + cycleForm(s).ruName()), true);
                    } else if (!jammed(s) && getEnergy(s) > 0) {
                        setActive(s, !data(s).getBoolean(ON));
                        p.displayClientMessage(Component.literal(isActive(s) ? "Клинок включён" : "Клинок выключен"), true);
                    } else {
                        p.displayClientMessage(Component.literal("Нет энергии или подавление ЭМИ"), true);
                    }
                } else if (isActive(s)) {
                    triggerAction(server, p, s);
                }
            }
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }

        public boolean triggerAction(ServerLevel l, Player p, ItemStack s) {
            return performAction(l, p, s, getSelectedAction(s));
        }

        static boolean canCombatTarget(@Nullable Player attacker, LivingEntity e) {
            if (e == null || e == attacker || !e.isAlive() || e.isSpectator() || e.isInvulnerable()) {
                return false;
            }
            if (attacker != null && attacker.isAlliedTo(e)) {
                return false;
            }
            if (e instanceof Player ep) {
                if (ep.isCreative()) return false;
                if (attacker != null && !attacker.canHarmPlayer(ep)) return false;
            }
            return true;
        }

        public boolean performAction(ServerLevel l, @Nullable Player p, ItemStack s, @Nullable BladeFeature f) {
            if (s.getItem() != this || !isActive(s) || isOverheated(s) || f == null || !f.isAction()
                || !isFeatureEnabled(s, f)
                || p != null && p.getCooldowns().isOnCooldown(this)) return false;
            long cost = (long) baseEuPerHit() * switch (f) { case SWEEP -> 2; case WAVE -> 3; default -> 2; };
            Vec3 dest = null;
            if (p != null && f == BladeFeature.RIFT_STEP) {
                Vec3 delta = endpoint(l, p, 8).subtract(p.getEyePosition());
                for (double d = delta.length() - 0.35; d >= 0.5; d -= 0.25) {
                    Vec3 v = delta.normalize().scale(d);
                    AABB box = p.getBoundingBox().move(v);
                    Vec3 cand = p.position().add(v);
                    if (l.getWorldBorder().isWithinBounds(box) && l.noCollision(p, box)
                        && !l.containsAnyLiquid(box) && !l.noCollision(p, box.move(0, -0.5, 0))
                        && !com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                                .isTeleportBlocked(l, p, cand.x, cand.y, cand.z, true)) {
                        dest = cand; break;
                    }
                }
                if (dest == null) return false;
            }
            if (!pay(s, p, cost, false)) return false;
            heat(s, f.heat());
            if (p == null) return true;
            p.getCooldowns().addCooldown(this, 15);
            float parryMul = EnergyShieldSC.peekParryMultiplier(p);
            float riposteAdd = EnergyShieldSC.peekRiposteDamage(p);
            float twoHand = GreatswordCombatSC.twoHandedDamageFactor(s, p);
            boolean landedHit = false;
            switch (f) {
                case LUNGE -> {
                    Vec3 dash = p.getLookAngle().normalize();
                    p.setDeltaMovement(dash.scale(1.5));
                    p.hurtMarked = true;
                    Vec3 a = p.getEyePosition(), b = a.add(dash.scale(6.0));
                    float dmg = (baseOnDamage() + riposteAdd) * parryMul * twoHand;
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(1.2))) {
                        if (canCombatTarget(p, e) && hit(l, p, e, dmg)) {
                            landedHit = true;
                        }
                    }
                }
                case RIFT_STEP -> {
                    p.teleportTo(dest.x, dest.y, dest.z);
                    p.resetFallDistance();
                }
                case WAVE -> {
                    Vec3 a = p.getEyePosition(), b = endpoint(l, p, 12);
                    beam(l, a, b);
                    float waveDmg = (baseOnDamage() + riposteAdd) * parryMul * twoHand
                            * EnergyShieldSC.consumeHorizonWaveMultiplier(p);
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(0.75)))
                        if (canCombatTarget(p, e)
                                && e.getBoundingBox().inflate(0.75).clip(a, b).isPresent()
                                && hit(l, p, e, waveDmg)) {
                            landedHit = true;
                        }
                }
                case GRAV_TETHER -> {
                    Vec3 anchor = p.position().add(0.0, 1.0, 0.0);
                    float tetherDmg = (baseOnDamage() * 0.5F + riposteAdd) * parryMul * twoHand;
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8.0))) {
                        if (!canCombatTarget(p, e) || e.distanceToSqr(p) > 64.0) continue;
                        if (!(e instanceof Enemy) && !(e instanceof Player)) continue;
                        Vec3 pull = anchor.subtract(e.position());
                        if (pull.lengthSqr() > 0.25) {
                            e.setDeltaMovement(pull.normalize().scale(0.85));
                            e.hurtMarked = true;
                        }
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                        beam(l, anchor, e.position().add(0.0, e.getBbHeight() * 0.5, 0.0));
                        if (hit(l, p, e, tetherDmg)) landedHit = true;
                    }
                }
                case FORM_ATTACK -> {
                    BladeForm form = getForm(s);
                    float base = (baseOnDamage() + riposteAdd) * parryMul * twoHand;
                    switch (form) {
                        case SPEAR -> {
                            Vec3 a = p.getEyePosition(), b = endpoint(l, p, 6.5);
                            beam(l, a, b);
                            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(0.8))) {
                                if (!canCombatTarget(p, e)
                                        || !e.getBoundingBox().inflate(0.8).clip(a, b).isPresent()) continue;
                                float spearDmg = base * 1.25F + (e.getArmorValue() > 0 ? 6.0F : 0.0F);
                                if (hit(l, p, e, spearDmg)) landedHit = true;
                            }
                        }
                        case WHIP -> {
                            Vec3 look = p.getLookAngle().normalize();
                            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(5.0))) {
                                if (!canCombatTarget(p, e) || e.distanceToSqr(p) > 25.0) continue;
                                Vec3 dir = e.position().subtract(p.position());
                                if (dir.lengthSqr() > 1e-4 && look.dot(dir.normalize()) > 0.25) {
                                    if (hit(l, p, e, base * 0.85F)) {
                                        e.setDeltaMovement(dir.normalize().scale(0.6).add(0.0, 0.22, 0.0));
                                        e.hurtMarked = true;
                                        landedHit = true;
                                    }
                                }
                            }
                        }
                        case SHIELD -> {
                            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 80, 1));
                            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(3.5))) {
                                if (!canCombatTarget(p, e) || e.distanceToSqr(p) > 12.25) continue;
                                Vec3 away = e.position().subtract(p.position());
                                if (away.lengthSqr() > 1e-4) {
                                    e.setDeltaMovement(away.normalize().scale(1.0).add(0.0, 0.3, 0.0));
                                    e.hurtMarked = true;
                                }
                                if (hit(l, p, e, base * 0.75F)) landedHit = true;
                            }
                        }
                        case SCYTHE -> {
                            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(4.5))) {
                                if (!canCombatTarget(p, e) || e.distanceToSqr(p) > 20.25) continue;
                                if (hit(l, p, e, base * 1.25F)) landedHit = true;
                            }
                        }
                        case SINGULAR -> {
                            Vec3 center = p.position().add(p.getLookAngle().normalize().scale(3.0));
                            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(5.0))) {
                                if (!canCombatTarget(p, e)) continue;
                                Vec3 pull = center.subtract(e.position());
                                if (pull.lengthSqr() > 0.2) {
                                    e.setDeltaMovement(pull.normalize().scale(0.65));
                                    e.hurtMarked = true;
                                }
                                if (hit(l, p, e, base * 1.25F)) landedHit = true;
                            }
                        }
                        default -> {
                            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(3.5))) {
                                if (!canCombatTarget(p, e) || e.distanceToSqr(p) > 12.25) continue;
                                if (hit(l, p, e, base)) landedHit = true;
                            }
                        }
                    }
                }
                default -> {
                    double r = f == BladeFeature.GRAV_PULL ? 10.0 : 3.5;
                    float dmg = (baseOnDamage() + riposteAdd) * parryMul * twoHand;
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r))) {
                        if (!canCombatTarget(p, e) || e.distanceToSqr(p) > r * r) continue;
                        if (f == BladeFeature.GRAV_PULL) {
                            if (e instanceof Enemy) {
                                e.setDeltaMovement(p.position().subtract(e.position()).normalize().scale(1.1));
                                e.hurtMarked = true;
                            }
                        } else {
                            if (f != BladeFeature.SWEEP) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
                            if (hit(l, p, e, dmg)) landedHit = true;
                        }
                    }
                }
            }
            if (landedHit) {
                EnergyShieldSC.consumeParryMultiplier(p);
                EnergyShieldSC.consumeRiposteDamage(p);
            }
            return true;
        }

        @Override public boolean hurtEnemy(ItemStack s, LivingEntity target, LivingEntity attacker) {
            if (!attacker.level().isClientSide && isActive(s) && !isOverheated(s)
                    && pay(s, attacker, baseEuPerHit(), false)) {
                heat(s, BladeFeature.BLADE.heat());
                if (getForm(s) == BladeForm.SHIELD) {
                    attacker.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0));
                } else if (getForm(s) == BladeForm.WHIP && attacker instanceof Player p
                        && attacker.level() instanceof ServerLevel sl) {
                    float cleave = baseOnDamage() * 0.65F * GreatswordCombatSC.twoHandedDamageFactor(s, p);
                    for (LivingEntity extra : sl.getEntitiesOfClass(LivingEntity.class,
                            target.getBoundingBox().inflate(2.5),
                            e -> e != p && e != target && e.isAlive() && !p.isAlliedTo(e) && e instanceof Enemy)) {
                        hit(sl, p, extra, cleave);
                    }
                }
            }
            return true;
        }

        @Override public void inventoryTick(ItemStack s, Level l, Entity e, int slot, boolean selected) {
            if (l.isClientSide) return;
            tickJam(s);
            int curHeat = data(s).getInt(HEAT);
            if (curHeat > 0) {
                int cool = ToolModulesSC.applyCooling(s, type.heatDissipation());
                put(s, HEAT, Math.max(0, curHeat - cool));
            }
            if (isActive(s) && l.getGameTime() % 20 == 0) {
                if (!pay(s, null, baseIdlePerSecond(), false) || getEnergy(s) == 0) setActive(s, false);
            } else if (getEnergy(s) == 0 && data(s).getBoolean(ON)) setActive(s, false);
        }
    }

    private static final ThreadLocal<java.util.UUID> SYNERGY_APPLIED_ATTACKER = new ThreadLocal<>();

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void damage(LivingIncomingDamageEvent ev) {
        LivingEntity v = ev.getEntity();
        if (v.level().isClientSide) return;
        SYNERGY_APPLIED_ATTACKER.remove();
        LAST_MELEE_OUTGOING.remove();
        // Blocking & projectile deflection now live exclusively on offhand Energy Shields (ItemEnergyShieldSC)!
        if (!SPECIAL.get() && ev.getSource().getEntity() instanceof LivingEntity a && ev.getSource().getDirectEntity() == a) {
            ItemStack s = a.getMainHandItem();
            if (s.getItem() instanceof ItemBladeSC b) {
                float d = b.baseOffDamage();
                boolean poweredHit = ItemBladeSC.isActive(s) && !ItemBladeSC.isOverheated(s) && pay(s, a, b.baseEuPerHit(), true);
                if (poweredHit) {
                    d = b.baseOnDamage();
                    BladeForm form = ItemBladeSC.getForm(s);
                    d *= switch (form) {
                        case SCYTHE, SINGULAR -> 1.25F;
                        case SPEAR -> v.getArmorValue() > 0 ? 1.25F : 1.05F;
                        case SHIELD -> 0.85F;
                        default -> 1.0F;
                    };
                    if (ItemBladeSC.isFeatureEnabled(s, BladeFeature.CUTTING_EDGE)) d += 4;
                    if (ItemBladeSC.isFeatureEnabled(s, BladeFeature.EXECUTE) && v.getHealth() <= v.getMaxHealth() * 0.3F) d *= 1.5F;
                    if (ItemBladeSC.isFeatureEnabled(s, BladeFeature.ARMOR_PIERCE) && v.getArmorValue() > 0) d += 4;
                    // Synergy with Energy Shield in offhand: peek only — consume in LivingDamageEvent.Post when hit actually lands!
                    float riposte = EnergyShieldSC.peekRiposteDamage(a);
                    float parry = EnergyShieldSC.peekParryMultiplier(a);
                    if (riposte > 0.0F || parry > 1.0F) {
                        SYNERGY_APPLIED_ATTACKER.set(a.getUUID());
                    }
                    d = (d + riposte) * parry;
                }
                if (b.isGreatsword() && a instanceof Player p) {
                    float atk = p.getAttackStrengthScale(0.5F);
                    d *= (0.2F + atk * atk * 0.8F);
                }
                d = GreatswordCombatSC.applyIncomingModifiers(a, v, s, d, poweredHit);
                LAST_MELEE_OUTGOING.set(d);
                ev.setAmount(d);
            }
        }
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post ev) {
        if (ev.getEntity().level().isClientSide || SPECIAL.get()) return;
        java.util.UUID appliedFor = SYNERGY_APPLIED_ATTACKER.get();
        SYNERGY_APPLIED_ATTACKER.remove();
        if (appliedFor == null || ev.getNewDamage() <= 0.0F) return;
        if (ev.getSource().getEntity() instanceof LivingEntity a && ev.getSource().getDirectEntity() == a
                && appliedFor.equals(a.getUUID())
                && a.getMainHandItem().getItem() instanceof ItemBladeSC) {
            EnergyShieldSC.consumeParryMultiplier(a);
            EnergyShieldSC.consumeRiposteDamage(a);
        }
    }

    @SubscribeEvent public static void drops(LivingDropsEvent ev) {
        if (!(ev.getSource().getEntity() instanceof LivingEntity a) || ev.getSource().getDirectEntity() != a) return;
        ItemStack s = a.getMainHandItem();
        LivingEntity v = ev.getEntity();
        if (!(s.getItem() instanceof ItemBladeSC b) || !ItemBladeSC.isActive(s)) return;
        // Looting chip: bonus simple stackable mob loot only (never players, equipment, damageable, or containers!)
        if (!(v instanceof Player) && ItemBladeSC.isFeatureEnabled(s, BladeFeature.LOOTING) && !ev.getDrops().isEmpty()) {
            int bonus = v.getRandom().nextInt(b.type.looting() + 1);
            if (bonus > 0) {
                for (ItemEntity ent : ev.getDrops()) {
                    ItemStack drop = ent.getItem();
                    if (!drop.isEmpty() && drop.getMaxStackSize() > 1 && !drop.isDamageableItem()
                            && !drop.has(DataComponents.CONTAINER) && !drop.has(DataComponents.BUNDLE_CONTENTS)) {
                        ItemStack extra = new ItemStack(drop.getItem(), Math.min(drop.getMaxStackSize(), Math.max(1, bonus / 2)));
                        ev.getDrops().add(new ItemEntity(v.level(), v.getX(), v.getY(), v.getZ(), extra));
                        break;
                    }
                }
            }
        }
        // Beheading chip
        if (ItemBladeSC.isFeatureEnabled(s, BladeFeature.BEHEADING)) {
            float chance = switch (b.type) {
                case NANO -> 0.15F;
                case QUANTUM -> 0.30F;
                case EXO -> 0.65F;
                case SINGULAR -> 0.85F;
            };
            if (v.getRandom().nextFloat() < chance) {
                Item skull = v instanceof WitherSkeleton ? Items.WITHER_SKELETON_SKULL
                        : v instanceof Skeleton ? Items.SKELETON_SKULL
                        : v instanceof Zombie ? Items.ZOMBIE_HEAD
                        : v instanceof Creeper ? Items.CREEPER_HEAD : null;
                if (skull != null) ev.getDrops().add(new ItemEntity(v.level(), v.getX(), v.getY(), v.getZ(), new ItemStack(skull)));
            }
        }
    }

    // ------------------------------------------------------------------ Ranged Energy Weapons

    public static class ItemWeaponSC extends Item implements Powered {
        private final WeaponType type;
        public ItemWeaponSC(WeaponType type, Item.Properties props) { super(props.stacksTo(1)); this.type = type; }
        public WeaponType getWeaponType() { return type; }
        public Tier getTier(ItemStack s) { return type.tier(); }
        public long getMaxEnergy(ItemStack s) { return ToolModulesSC.applyCapacityMultiplier(s, type.maxCharge()); }
        public boolean isBarVisible(ItemStack s) { return getEnergy(s) < getMaxEnergy(s); }
        public int getBarWidth(ItemStack s) { return width(s); }
        public int getBarColor(ItemStack s) { return type.beamColor(); }

        private int heatCap() { return type.tier().ordinal() * 80 + 120; }

        @Override public void inventoryTick(ItemStack s, Level l, Entity e, int slot, boolean selected) {
            if (l.isClientSide) return;
            tickJam(s);
            int curHeat = data(s).getInt(HEAT);
            if (curHeat > 0) {
                int cool = ToolModulesSC.applyCooling(s, 2);
                put(s, HEAT, Math.max(0, curHeat - cool));
            }
        }

        public boolean fire(ServerLevel l, Player p, ItemStack s) {
            if (s.getItem() != this || p.getCooldowns().isOnCooldown(this)) return false;
            if (data(s).getInt(HEAT) >= heatCap()) return false;
            boolean over = ToolModulesSC.isChipActive(s, ToolChipKind.WEAPON_OVERCHARGE);
            boolean ignite = ToolModulesSC.isChipActive(s, ToolChipKind.WEAPON_IGNITE);
            boolean pierce = ToolModulesSC.isChipActive(s, ToolChipKind.WEAPON_PIERCE);

            long baseCost = (long) type.euPerShot() * type.shotsPerUse();
            long cost = over ? baseCost * 3 / 2 : baseCost;
            if (ignite) cost += ToolChipKind.WEAPON_IGNITE.euCost();
            if (pierce) cost += ToolChipKind.WEAPON_PIERCE.euCost();
            if (!pay(s, p, cost, false)) return false;

            Vec3 a = p.getEyePosition(), b = endpoint(l, p, type.range()), end = b;
            List<Map.Entry<Double, LivingEntity>> hits = new ArrayList<>();
            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(0.6))) {
                if (!ItemBladeSC.canCombatTarget(p, e) || !e.isPickable()) continue;
                AABB box = e.getBoundingBox().inflate(0.6);
                Vec3 q = box.contains(a) ? a : box.clip(a, b).orElse(null);
                if (q != null) hits.add(Map.entry(q.distanceToSqr(a), e));
            }
            hits.sort(Comparator.comparingDouble(Map.Entry::getKey));

            float dmg = type.damagePerHit() * type.shotsPerUse() * (over ? 1.4F : 1.0F);
            int maxTargets = pierce ? 3 : 1;
            int dealt = 0;
            for (var entry : hits) {
                if (dealt >= maxTargets) break;
                LivingEntity target = entry.getValue();
                if (hit(l, p, target, dmg) && ignite) {
                    target.igniteForSeconds(5.0F);
                }
                end = target.getBoundingBox().getCenter();
                dealt++;
            }
            beam(l, a, end);
            int heatAdd = ToolModulesSC.applyHeatGain(s, over ? 24 : 12);
            put(s, HEAT, Math.min(heatCap(), data(s).getInt(HEAT) + heatAdd));
            p.getCooldowns().addCooldown(this, type.cooldownTicks());
            return true;
        }

        @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (l instanceof ServerLevel server && !fire(server, p, s)) return InteractionResultHolder.fail(s);
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }
    }
}
