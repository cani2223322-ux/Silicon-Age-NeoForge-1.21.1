package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.BladeFeature;
import com.sc.equipment.BladeType;
import com.sc.equipment.WeaponType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import javax.annotation.Nullable;
import java.util.*;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class PoweredCombatToolsSC {
    private PoweredCombatToolsSC() {}
    private static final String JAM = "scEmpJam", HEAT = "scHeat", ON = "scBladeOn";
    private static final String MASK = "scBladeMask", ACT = "scBladeAct", FORM = "SingForm";
    private static final ThreadLocal<Boolean> SPECIAL = ThreadLocal.withInitial(() -> false);

    public enum BladeForm {
        SWORD, SCYTHE, SPEAR, WHIP, SHIELD, SINGULAR;
        public String key() { return name().toLowerCase(Locale.ROOT); }
        public static BladeForm byOrdinal(int i) {
            return values()[Math.clamp(i, 0, values().length - 1)];
        }
    }

    private static CompoundTag data(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }
    private static void put(ItemStack s, String k, int v) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(k, v));
    }
    private static boolean jammed(ItemStack s) { return data(s).getInt(JAM) > 0; }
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
            return (int) Math.round(13.0 * getEnergy(s) / getMaxEnergy(s));
        }
    }
    private static boolean pay(ItemStack s, @Nullable LivingEntity owner, long n, boolean simulate) {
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
    private static Vec3 endpoint(ServerLevel l, Player p, double range) {
        Vec3 a = p.getEyePosition(), b = a.add(p.getLookAngle().scale(range));
        return l.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, p)).getLocation();
    }
    private static void beam(ServerLevel l, Vec3 a, Vec3 b) {
        int steps = Math.max(1, (int) Math.ceil(a.distanceTo(b) * 3));
        for (int i = 0; i <= steps; i++) {
            Vec3 v = a.lerp(b, (double) i / steps);
            l.sendParticles(ParticleTypes.ELECTRIC_SPARK, v.x, v.y, v.z, 1, 0, 0, 0, 0);
        }
    }
    private static void hit(ServerLevel l, Player p, LivingEntity e, float damage) {
        boolean old = SPECIAL.get();
        SPECIAL.set(true);
        try { e.hurt(l.damageSources().playerAttack(p), damage); }
        finally { SPECIAL.set(old); }
    }

    public static class ItemBladeSC extends Item implements Powered {
        private final BladeType type;
        public ItemBladeSC(BladeType type, Item.Properties props) {
            super(props.stacksTo(1));
            this.type = type;
        }
        public BladeType getBladeType() { return type; }
        public Tier getTier(ItemStack s) { return type.chargeTier(); }
        public long getMaxEnergy(ItemStack s) { return type.maxCharge(); }
        public boolean isBarVisible(ItemStack s) { return getEnergy(s) < getMaxEnergy(s); }
        public int getBarWidth(ItemStack s) { return width(s); }
        public int getBarColor(ItemStack s) { return 0x36D9FF; }
        private static BladeType type(ItemStack s) { return ((ItemBladeSC) s.getItem()).type; }
        public static boolean isActive(ItemStack s) {
            return s.getItem() instanceof ItemBladeSC b && data(s).getBoolean(ON)
                && !jammed(s) && b.getEnergy(s) > 0;
        }
        public static void setActive(ItemStack s, boolean on) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putBoolean(ON, on));
        }
        private static int mask(BladeType t, boolean defaults) {
            int m = 0;
            for (BladeFeature f : BladeFeature.values())
                if (f.unlockedOn(t) && (!defaults || f.onByDefault())) m |= f.bit();
            return m;
        }
        public static int defaultFeatureMask(BladeType t) { return mask(t, true); }
        public static int getFeatureMask(ItemStack s) {
            CompoundTag d = data(s);
            return (d.contains(MASK) ? d.getInt(MASK) : defaultFeatureMask(type(s))) & mask(type(s), false);
        }
        public static boolean isFeatureEnabled(ItemStack s, BladeFeature f) {
            return (getFeatureMask(s) & f.bit()) != 0;
        }
        public static void setFeatureEnabled(ItemStack s, BladeFeature f, boolean enabled) {
            if (!f.unlockedOn(type(s))) return;
            int m = getFeatureMask(s);
            put(s, MASK, enabled ? m | f.bit() : m & ~f.bit());
        }
        private static List<BladeFeature> actions(ItemStack s) {
            return Arrays.stream(BladeFeature.values()).filter(f -> f.isAction() && isFeatureEnabled(s, f)).toList();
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
            return type(s) == BladeType.SINGULAR ? BladeForm.byOrdinal(data(s).getInt(FORM)) : BladeForm.SWORD;
        }
        public static void setForm(ItemStack s, BladeForm f) {
            put(s, FORM, type(s) == BladeType.SINGULAR ? f.ordinal() : 0);
        }
        public static BladeForm cycleForm(ItemStack s) {
            setForm(s, BladeForm.values()[(getForm(s).ordinal() + 1) % BladeForm.values().length]);
            return getForm(s);
        }
        private void heat(ItemStack s, int n) {
            put(s, HEAT, Math.clamp((long) data(s).getInt(HEAT) + n, 0, type.heatCapacity()));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (l instanceof ServerLevel server) {
                if (p.isShiftKeyDown()) {
                    if (type == BladeType.SINGULAR && p.isSprinting() && p.getOffhandItem().isEmpty())
                        p.displayClientMessage(Component.literal(cycleForm(s).key()), true);
                    else if (!jammed(s) && getEnergy(s) > 0) {
                        setActive(s, !data(s).getBoolean(ON));
                        p.displayClientMessage(Component.literal(isActive(s) ? "Клинок включён" : "Клинок выключен"), true);
                    } else p.displayClientMessage(Component.literal("Нет энергии или ЭМИ"), true);
                } else if (isActive(s)) triggerAction(server, p, s);
            }
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }
        public boolean triggerAction(ServerLevel l, Player p, ItemStack s) {
            return performAction(l, p, s, getSelectedAction(s));
        }
        public boolean performAction(ServerLevel l, @Nullable Player p, ItemStack s, @Nullable BladeFeature f) {
            if (s.getItem() != this || !isActive(s) || f == null || !f.isAction() || !isFeatureEnabled(s, f)
                || p != null && p.getCooldowns().isOnCooldown(this)) return false;
            long cost = (long) type.euPerHit() * switch (f) { case SWEEP -> 2; case WAVE -> 3; default -> 1; };
            Vec3 dest = null;
            if (p != null && f == BladeFeature.RIFT_STEP) {
                Vec3 delta = endpoint(l, p, 6).subtract(p.getEyePosition());
                for (double d = delta.length() - 0.35; d >= 0.5; d -= 0.25) {
                    Vec3 v = delta.normalize().scale(d);
                    AABB box = p.getBoundingBox().move(v);
                    if (l.getWorldBorder().isWithinBounds(box) && l.noCollision(p, box)
                        && !l.containsAnyLiquid(box) && !l.noCollision(p, box.move(0, -0.5, 0))) {
                        dest = p.position().add(v); break;
                    }
                }
                if (dest == null) return false;
            }
            if (!pay(s, p, cost, false)) return false;
            heat(s, f.heat());
            if (p == null) return true;
            p.getCooldowns().addCooldown(this, 15);
            switch (f) {
                case LUNGE -> { p.setDeltaMovement(p.getLookAngle().scale(1.4)); p.hurtMarked = true; }
                case RIFT_STEP -> p.teleportTo(dest.x, dest.y, dest.z);
                case WAVE -> {
                    Vec3 a = p.getEyePosition(), b = endpoint(l, p, 10);
                    beam(l, a, b);
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(0.6)))
                        if (e != p && e.isAlive() && !p.isAlliedTo(e) && e.getBoundingBox().inflate(0.6).clip(a, b).isPresent())
                            hit(l, p, e, type.onDamage());
                }
                default -> {
                    double r = f == BladeFeature.GRAV_PULL ? 8 : 3.5;
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r))) {
                        if (e == p || !e.isAlive() || p.isAlliedTo(e) || e.distanceToSqr(p) > r * r) continue;
                        if (f == BladeFeature.GRAV_PULL) {
                            if (e instanceof Enemy) { e.setDeltaMovement(p.position().subtract(e.position()).normalize()); e.hurtMarked = true; }
                        } else {
                            if (f != BladeFeature.SWEEP) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
                            hit(l, p, e, type.onDamage());
                        }
                    }
                }
            }
            return true;
        }
        @Override public boolean hurtEnemy(ItemStack s, LivingEntity target, LivingEntity attacker) {
            if (!attacker.level().isClientSide && isActive(s) && pay(s, attacker, type.euPerHit(), false))
                heat(s, BladeFeature.BLADE.heat());
            return true;
        }
        @Override public void inventoryTick(ItemStack s, Level l, Entity e, int slot, boolean selected) {
            if (l.isClientSide) return;
            tickJam(s);
            if (data(s).getInt(HEAT) > 0) heat(s, -type.heatDissipation());
            if (isActive(s) && l.getGameTime() % 20 == 0) {
                if (!pay(s, null, type.idlePerSecond(), false) || getEnergy(s) == 0) setActive(s, false);
            } else if (getEnergy(s) == 0 && data(s).getBoolean(ON)) setActive(s, false);
        }
    }

    @SubscribeEvent public static void damage(LivingIncomingDamageEvent ev) {
        LivingEntity v = ev.getEntity();
        if (v.level().isClientSide) return;
        if (ev.getSource().is(DamageTypeTags.IS_PROJECTILE)) {
            for (ItemStack s : v.getHandSlots())
                if (s.getItem() instanceof ItemBladeSC b && ItemBladeSC.isActive(s)
                    && (ItemBladeSC.isFeatureEnabled(s, BladeFeature.DEFLECT) || ItemBladeSC.isFeatureEnabled(s, BladeFeature.ENERGY_BLOCK)
                    || ItemBladeSC.isFeatureEnabled(s, BladeFeature.GRAV_SHIELD)) && pay(s, v, b.type.euPerHit(), false)) {
                    ev.setCanceled(true); return;
                }
            return;
        }
        if (SPECIAL.get() || !(ev.getSource().getEntity() instanceof LivingEntity a) || ev.getSource().getDirectEntity() != a) return;
        ItemStack s = a.getMainHandItem();
        if (!(s.getItem() instanceof ItemBladeSC b)) return;
        float d = b.type.offDamage();
        if (ItemBladeSC.isActive(s) && pay(s, a, b.type.euPerHit(), true)) {
            d = b.type.onDamage();
            BladeForm form = ItemBladeSC.getForm(s);
            if (form == BladeForm.SCYTHE || form == BladeForm.SINGULAR) d *= 1.25F;
            if (ItemBladeSC.isFeatureEnabled(s, BladeFeature.CUTTING_EDGE)) d += 4;
            if (ItemBladeSC.isFeatureEnabled(s, BladeFeature.EXECUTE) && v.getHealth() <= v.getMaxHealth() * 0.3F) d *= 1.5F;
            if (ItemBladeSC.isFeatureEnabled(s, BladeFeature.ARMOR_PIERCE) && v.getArmorValue() > 0) d += 4;
        }
        ev.setAmount(d);
    }
    @SubscribeEvent public static void drops(LivingDropsEvent ev) {
        if (!(ev.getSource().getEntity() instanceof LivingEntity a) || ev.getSource().getDirectEntity() != a) return;
        ItemStack s = a.getMainHandItem();
        LivingEntity v = ev.getEntity();
        if (!(s.getItem() instanceof ItemBladeSC b) || !ItemBladeSC.isActive(s) || !ItemBladeSC.isFeatureEnabled(s, BladeFeature.BEHEADING)
            || b.type != BladeType.SINGULAR && v.getRandom().nextFloat() >= 0.25F) return;
        Item skull = v instanceof WitherSkeleton ? Items.WITHER_SKELETON_SKULL : v instanceof Skeleton ? Items.SKELETON_SKULL
            : v instanceof Zombie ? Items.ZOMBIE_HEAD : v instanceof Creeper ? Items.CREEPER_HEAD : null;
        if (skull != null) ev.getDrops().add(new ItemEntity(v.level(), v.getX(), v.getY(), v.getZ(), new ItemStack(skull)));
    }

    public static class ItemWeaponSC extends Item implements Powered {
        private final WeaponType type;
        public ItemWeaponSC(WeaponType type, Item.Properties props) { super(props.stacksTo(1)); this.type = type; }
        public WeaponType getWeaponType() { return type; }
        public Tier getTier(ItemStack s) { return type.tier(); }
        public long getMaxEnergy(ItemStack s) { return type.maxCharge(); }
        public boolean isBarVisible(ItemStack s) { return getEnergy(s) < getMaxEnergy(s); }
        public int getBarWidth(ItemStack s) { return width(s); }
        public int getBarColor(ItemStack s) { return type.beamColor(); }
        @Override public void inventoryTick(ItemStack s, Level l, Entity e, int slot, boolean selected) { if (!l.isClientSide) tickJam(s); }
        public boolean fire(ServerLevel l, Player p, ItemStack s) {
            if (s.getItem() != this || p.getCooldowns().isOnCooldown(this) || !pay(s, p, (long) type.euPerShot() * type.shotsPerUse(), false)) return false;
            Vec3 a = p.getEyePosition(), b = endpoint(l, p, type.range()), end = b;
            LivingEntity target = null;
            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(0.6))) {
                if (e == p || !e.isAlive() || e.isSpectator() || !e.isPickable()) continue;
                AABB box = e.getBoundingBox().inflate(0.6);
                Vec3 q = box.contains(a) ? a : box.clip(a, b).orElse(null);
                if (q != null && q.distanceToSqr(a) <= end.distanceToSqr(a)) { target = e; end = q; }
            }
            if (target != null) hit(l, p, target, type.damagePerHit() * type.shotsPerUse());
            beam(l, a, end);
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
