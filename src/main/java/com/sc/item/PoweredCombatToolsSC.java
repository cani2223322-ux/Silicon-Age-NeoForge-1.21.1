package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.BladeFeature;
import com.sc.equipment.BladeType;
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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class PoweredCombatToolsSC {
    private PoweredCombatToolsSC() {}
    private static final String JAM = "scEmpJam", HEAT = "scHeat", ON = "scBladeOn";
    private static final String ACT = "scBladeAct", FORM = "SingForm";
    private static final ThreadLocal<Boolean> SPECIAL = ThreadLocal.withInitial(() -> false);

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
            return (int) Math.round(13.0 * getEnergy(s) / Math.max(1L, getMaxEnergy(s)));
        }
    }
    private static boolean pay(ItemStack s, @Nullable LivingEntity owner, long n, boolean simulate) {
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
    private static boolean hit(ServerLevel l, Player p, LivingEntity e, float damage) {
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
        private final BladeType type;
        public ItemBladeSC(BladeType type, Item.Properties props) {
            super(props.stacksTo(1));
            this.type = type;
        }
        public BladeType getBladeType() { return type; }
        public Tier getTier(ItemStack s) { return type.chargeTier(); }
        public long getMaxEnergy(ItemStack s) { return ToolModulesSC.applyCapacityMultiplier(s, type.maxCharge()); }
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

        private static List<BladeFeature> actions(ItemStack s) {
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
            if (!(s.getItem() instanceof ItemBladeSC) || type(s) != BladeType.SINGULAR
                    || !ToolModulesSC.isChipActive(s, ToolChipKind.BLADE_SINGULAR)) {
                return BladeForm.SWORD;
            }
            return BladeForm.byOrdinal(data(s).getInt(FORM));
        }
        public static void setForm(ItemStack s, BladeForm f) {
            put(s, FORM, (type(s) == BladeType.SINGULAR && ToolModulesSC.isChipActive(s, ToolChipKind.BLADE_SINGULAR))
                    ? f.ordinal() : 0);
        }
        public static BladeForm cycleForm(ItemStack s) {
            if (type(s) != BladeType.SINGULAR || !ToolModulesSC.isChipActive(s, ToolChipKind.BLADE_SINGULAR)) {
                return BladeForm.SWORD;
            }
            setForm(s, BladeForm.values()[(getForm(s).ordinal() + 1) % BladeForm.values().length]);
            return getForm(s);
        }

        private void heat(ItemStack s, int n) {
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
            if (l instanceof ServerLevel server) {
                if (p.isShiftKeyDown()) {
                    if (type == BladeType.SINGULAR && ToolModulesSC.isChipActive(s, ToolChipKind.BLADE_SINGULAR)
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

        public boolean performAction(ServerLevel l, @Nullable Player p, ItemStack s, @Nullable BladeFeature f) {
            if (s.getItem() != this || !isActive(s) || f == null || !f.isAction() || !isFeatureEnabled(s, f)
                || p != null && p.getCooldowns().isOnCooldown(this)) return false;
            long cost = (long) type.euPerHit() * switch (f) { case SWEEP -> 2; case WAVE -> 3; default -> 2; };
            Vec3 dest = null;
            if (p != null && f == BladeFeature.RIFT_STEP) {
                Vec3 delta = endpoint(l, p, 8).subtract(p.getEyePosition());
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
                case LUNGE -> {
                    Vec3 dash = p.getLookAngle().normalize();
                    p.setDeltaMovement(dash.scale(1.5));
                    p.hurtMarked = true;
                    Vec3 a = p.getEyePosition(), b = a.add(dash.scale(6.0));
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(1.2))) {
                        if (e != p && e.isAlive() && !p.isAlliedTo(e)) hit(l, p, e, type.onDamage());
                    }
                }
                case RIFT_STEP -> p.teleportTo(dest.x, dest.y, dest.z);
                case WAVE -> {
                    Vec3 a = p.getEyePosition(), b = endpoint(l, p, 12);
                    beam(l, a, b);
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(0.75)))
                        if (e != p && e.isAlive() && !p.isAlliedTo(e) && e.getBoundingBox().inflate(0.75).clip(a, b).isPresent())
                            hit(l, p, e, type.onDamage());
                }
                default -> {
                    double r = f == BladeFeature.GRAV_PULL ? 10.0 : 3.5;
                    for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r))) {
                        if (e == p || !e.isAlive() || p.isAlliedTo(e) || e.distanceToSqr(p) > r * r) continue;
                        if (f == BladeFeature.GRAV_PULL) {
                            if (e instanceof Enemy) {
                                e.setDeltaMovement(p.position().subtract(e.position()).normalize().scale(1.1));
                                e.hurtMarked = true;
                            }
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
            if (!attacker.level().isClientSide && isActive(s) && pay(s, attacker, type.euPerHit(), false)) {
                heat(s, BladeFeature.BLADE.heat());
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
                if (!pay(s, null, type.idlePerSecond(), false) || getEnergy(s) == 0) setActive(s, false);
            } else if (getEnergy(s) == 0 && data(s).getBoolean(ON)) setActive(s, false);
        }
    }

    @SubscribeEvent public static void damage(LivingIncomingDamageEvent ev) {
        LivingEntity v = ev.getEntity();
        if (v.level().isClientSide) return;
        if (ev.getSource().is(DamageTypeTags.IS_PROJECTILE)) {
            for (ItemStack s : v.getHandSlots()) {
                if (s.getItem() instanceof ItemBladeSC b && ItemBladeSC.isActive(s)) {
                    boolean deflect = ItemBladeSC.isFeatureEnabled(s, BladeFeature.DEFLECT);
                    boolean block = ItemBladeSC.isFeatureEnabled(s, BladeFeature.ENERGY_BLOCK)
                            || ItemBladeSC.isFeatureEnabled(s, BladeFeature.GRAV_SHIELD);
                    if ((deflect || block) && pay(s, v, b.type.euPerHit(), false)) {
                        if (deflect && ev.getSource().getDirectEntity() instanceof Projectile proj) {
                            proj.setDeltaMovement(proj.getDeltaMovement().scale(-1.2));
                            proj.hurtMarked = true;
                        }
                        ev.setCanceled(true);
                        return;
                    }
                }
            }
            return;
        }
        if (!SPECIAL.get() && ev.getSource().getEntity() instanceof LivingEntity a && ev.getSource().getDirectEntity() == a) {
            ItemStack s = a.getMainHandItem();
            if (s.getItem() instanceof ItemBladeSC b) {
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
        }
        // Energy Block halves incoming melee damage AFTER attacker blade damage calculation!
        for (ItemStack hand : v.getHandSlots()) {
            if (hand.getItem() instanceof ItemBladeSC b && ItemBladeSC.isActive(hand)
                    && ItemBladeSC.isFeatureEnabled(hand, BladeFeature.ENERGY_BLOCK)
                    && pay(hand, v, b.type.euPerHit(), false)) {
                ev.setAmount(ev.getAmount() * 0.5F);
                break;
            }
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
                if (e == p || !e.isAlive() || e.isSpectator() || !e.isPickable()) continue;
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
