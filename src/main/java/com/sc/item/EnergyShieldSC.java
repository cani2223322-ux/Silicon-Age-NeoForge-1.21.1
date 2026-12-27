package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.ShieldType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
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
    private static final String KEY_FIELD_LIVE = "scFieldLive";
    private static final String KEY_FIELD_RADIUS = "scFieldRadius";
    private static final String KEY_FIELD_PRIVATE = "scFieldPrivate";
    private static final String KEY_FIELD_TRUSTED = "scFieldTrusted";
    private static final String KEY_FIELD_OVERHEATED = "scFieldOverheated";
    public static final int MAX_FIELD_TRUSTED = 12;

    private record ParryBonus(float mul, long expiresTick) {}
    private record RiposteBonus(float extraDamage, long expiresTick) {}
    private record HorizonCharge(int charges, long expiresTick) {}
    private record ActiveShieldField(
            UUID ownerId,
            Vec3 center,
            int radius,
            boolean privateZone,
            long updatedTick
    ) {}

    private static final Map<UUID, Long> BLOCK_START_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PARRY_COOLDOWN = new ConcurrentHashMap<>();
    private static final Map<UUID, ParryBonus> PARRY_BONUS = new ConcurrentHashMap<>();
    private static final Map<UUID, RiposteBonus> RIPOSTE_BONUS = new ConcurrentHashMap<>();
    private static final Map<UUID, HorizonCharge> HORIZON_CHARGES = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> BASH_COOLDOWN = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<UUID, ActiveShieldField>> ACTIVE_FIELDS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> SHOCK_ACTIVE = ThreadLocal.withInitial(() -> false);

    private static void removePlayerActiveFields(UUID id) {
        for (var map : ACTIVE_FIELDS.values()) {
            map.remove(id);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent ev) {
        UUID id = ev.getEntity().getUUID();
        BLOCK_START_TICK.remove(id);
        PARRY_COOLDOWN.remove(id);
        PARRY_BONUS.remove(id);
        RIPOSTE_BONUS.remove(id);
        HORIZON_CHARGES.remove(id);
        BASH_COOLDOWN.remove(id);
        removePlayerActiveFields(id);
    }

    @SubscribeEvent
    public static void onPlayerDimChange(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent ev) {
        removePlayerActiveFields(ev.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload ev) {
        if (ev.getLevel() instanceof Level lvl) {
            ACTIVE_FIELDS.remove(lvl.dimension());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent ev) {
        BLOCK_START_TICK.clear();
        PARRY_COOLDOWN.clear();
        PARRY_BONUS.clear();
        RIPOSTE_BONUS.clear();
        HORIZON_CHARGES.clear();
        BASH_COOLDOWN.clear();
        ACTIVE_FIELDS.clear();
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

    // ---- Shield Energy Field Chip (T3+ Exo / Singular) state & helpers ----

    public static boolean isEnergyFieldLive(ItemStack s) {
        return s.getItem() instanceof ItemEnergyShieldSC
                && ToolModulesSC.isChipActive(s, ToolChipKind.SHIELD_ENERGY_FIELD)
                && data(s).getBoolean(KEY_FIELD_LIVE);
    }

    public static void setEnergyFieldLive(ItemStack s, boolean live) {
        if (data(s).getBoolean(KEY_FIELD_LIVE) == live) return;
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putBoolean(KEY_FIELD_LIVE, live));
    }

    public static boolean isFieldOverheated(ItemStack s) {
        return data(s).getBoolean(KEY_FIELD_OVERHEATED);
    }

    private static void setFieldOverheated(ItemStack s, boolean v) {
        if (data(s).getBoolean(KEY_FIELD_OVERHEATED) == v) return;
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putBoolean(KEY_FIELD_OVERHEATED, v));
    }

    public static int maxFieldRadius(ItemStack s) {
        if (s.getItem() instanceof ItemEnergyShieldSC sh && sh.getShieldType() == ShieldType.SINGULAR) {
            return 10;
        }
        return 8;
    }

    public static int getFieldRadius(ItemStack s) {
        int r = data(s).getInt(KEY_FIELD_RADIUS);
        if (r <= 0) return 6;
        return Math.clamp(r, 4, maxFieldRadius(s));
    }

    public static void setFieldRadius(ItemStack s, int radius) {
        int clamped = Math.clamp(radius, 4, maxFieldRadius(s));
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(KEY_FIELD_RADIUS, clamped));
    }

    public static int cycleFieldRadius(ItemStack s) {
        int cur = getFieldRadius(s);
        int max = maxFieldRadius(s);
        int next = cur + 2;
        if (next > max) next = 4;
        setFieldRadius(s, next);
        return next;
    }

    public static boolean isFieldPrivate(ItemStack s) {
        return data(s).getBoolean(KEY_FIELD_PRIVATE);
    }

    public static void setFieldPrivate(ItemStack s, boolean priv) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putBoolean(KEY_FIELD_PRIVATE, priv));
    }

    public static List<String> getFieldTrusted(ItemStack s) {
        ListTag list = data(s).getList(KEY_FIELD_TRUSTED, Tag.TAG_STRING);
        List<String> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            String n = list.getString(i).trim();
            if (!n.isEmpty()) out.add(n);
        }
        return out;
    }

    public static boolean addFieldTrusted(ItemStack s, String name) {
        if (name == null) return false;
        String clean = name.trim();
        if (clean.isEmpty() || clean.length() > 32) return false;
        List<String> cur = getFieldTrusted(s);
        if (cur.size() >= MAX_FIELD_TRUSTED) return false;
        for (String e : cur) {
            if (e.equalsIgnoreCase(clean)) return false;
        }
        cur.add(clean);
        saveFieldTrusted(s, cur);
        return true;
    }

    public static boolean removeFieldTrusted(ItemStack s, String name) {
        if (name == null || name.isEmpty()) return false;
        String clean = name.trim();
        List<String> cur = getFieldTrusted(s);
        boolean removed = cur.removeIf(e -> e.equalsIgnoreCase(clean));
        if (removed) saveFieldTrusted(s, cur);
        return removed;
    }

    private static void saveFieldTrusted(ItemStack s, List<String> names) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
            ListTag lt = new ListTag();
            for (String n : names) lt.add(StringTag.valueOf(n));
            t.put(KEY_FIELD_TRUSTED, lt);
        });
    }

    public static boolean isTrustedForField(ItemStack s, @Nullable Player owner, @Nullable Player other) {
        if (other == null) return false;
        if (owner != null && owner.getUUID().equals(other.getUUID())) return true;
        String name = other.getGameProfile().getName();
        for (String t : getFieldTrusted(s)) {
            if (t.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    public static long fieldEuPerTick(ItemStack s) {
        int r = getFieldRadius(s);
        long base = 1_800L + (long) (r - 4) * 600L;
        return isFieldPrivate(s) ? (base * 165L / 100L) : base;
    }

    public static int fieldHeatPerSec(ItemStack s) {
        int r = getFieldRadius(s);
        int base = 12 + (r - 4) * 2;
        return isFieldPrivate(s) ? base + 10 : base;
    }

    private static ItemStack findHeldFieldShield(Player p) {
        ItemStack off = p.getOffhandItem();
        if (off.getItem() instanceof ItemEnergyShieldSC
                && ToolModulesSC.isChipActive(off, ToolChipKind.SHIELD_ENERGY_FIELD)) {
            return off;
        }
        ItemStack main = p.getMainHandItem();
        if (main.getItem() instanceof ItemEnergyShieldSC
                && ToolModulesSC.isChipActive(main, ToolChipKind.SHIELD_ENERGY_FIELD)) {
            return main;
        }
        return ItemStack.EMPTY;
    }

    private static void deactivateUnusedHeldFields(Player p, ItemStack activeStack) {
        ItemStack off = p.getOffhandItem();
        if (off != activeStack && off.getItem() instanceof ItemEnergyShieldSC && data(off).getBoolean(KEY_FIELD_LIVE)) {
            setEnergyFieldLive(off, false);
        }
        ItemStack main = p.getMainHandItem();
        if (main != activeStack && main.getItem() instanceof ItemEnergyShieldSC && data(main).getBoolean(KEY_FIELD_LIVE)) {
            setEnergyFieldLive(main, false);
        }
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

    /** Non-consuming peek for melee hit preview (Parry x2 damage). */
    public static float peekParryMultiplier(LivingEntity attacker) {
        if (!(attacker instanceof Player p)) return 1.0F;
        ParryBonus b = PARRY_BONUS.get(p.getUUID());
        if (b != null && p.level().getGameTime() <= b.expiresTick()) {
            return b.mul();
        }
        return 1.0F;
    }

    /** Synergy helper consumed by ItemBladeSC on confirmed melee strike (Perfect Parry -> x2 damage). */
    public static float consumeParryMultiplier(LivingEntity attacker) {
        if (!(attacker instanceof Player p)) return 1.0F;
        ParryBonus b = PARRY_BONUS.remove(p.getUUID());
        if (b != null && p.level().getGameTime() <= b.expiresTick()) {
            return b.mul();
        }
        return 1.0F;
    }

    /** Non-consuming peek for melee hit preview (Riposte -> +50% blocked damage up to +20). */
    public static float peekRiposteDamage(LivingEntity attacker) {
        if (!(attacker instanceof Player p)) return 0.0F;
        RiposteBonus b = RIPOSTE_BONUS.get(p.getUUID());
        if (b != null && p.level().getGameTime() <= b.expiresTick()) {
            return b.extraDamage();
        }
        return 0.0F;
    }

    /** Synergy helper consumed by ItemBladeSC on confirmed melee strike (Riposte -> +50% blocked damage up to +20). */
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

    /** Pure check (0 EU drained): true if target is holding an active EMP-screen shield with enough EU. */
    public static boolean canShieldBlockEmp(LivingEntity target) {
        if (target == null || !target.isUsingItem()) return false;
        ItemStack active = target.getUseItem();
        if (!(active.getItem() instanceof ItemEnergyShieldSC sh)) return false;
        if (!ToolModulesSC.isChipActive(active, ToolChipKind.SHIELD_EMP_SCREEN)) return false;
        if (isJammed(active) || sh.getHeat(active) >= sh.getShieldType().heatCapacity()) return false;
        return sh.pay(active, target, ToolChipKind.SHIELD_EMP_SCREEN.euCost(), true);
    }

    /** Used by EmpEquipmentSC: a raised shield with SHIELD_EMP_SCREEN blocks EMP gun shots and pays 500 EU! */
    public static boolean isProtectedByShieldEmpScreen(LivingEntity target) {
        if (!canShieldBlockEmp(target)) return false;
        ItemStack active = target.getUseItem();
        if (!(active.getItem() instanceof ItemEnergyShieldSC sh)) return false;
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
            boolean held = entity instanceof Player pl
                    && pl.isAlive()
                    && !pl.isSpectator()
                    && (pl.getMainHandItem() == s || pl.getOffhandItem() == s);
            if (!held && data(s).getBoolean(KEY_FIELD_LIVE)) {
                setEnergyFieldLive(s, false);
            }
            boolean fieldLive = held && isEnergyFieldLive(s);
            int curHeat = getHeat(s);
            if (curHeat > 0 && !fieldLive) {
                int cool = ToolModulesSC.applyCooling(s, type.heatDissipation());
                int next = Math.max(0, curHeat - cool);
                putInt(s, KEY_HEAT, next);
                if (isFieldOverheated(s) && next <= (type.heatCapacity() * 60 / 100)) {
                    setFieldOverheated(s, false);
                }
            }
        }
    }

    /**
     * Ticks both Gravitational Barrier 360 (when raised) and the Shield Energy Field dome
     * (active force field protecting everyone inside from hostile mobs/projectiles + optional Private Zone).
     */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post ev) {
        Player p = ev.getEntity();
        if (p.level().isClientSide || !(p.level() instanceof ServerLevel sl)) return;

        // 1. Mobile Energy Field Dome (SHIELD_ENERGY_FIELD, T3+ Exo/Singular)
        ItemStack fieldStack = findHeldFieldShield(p);
        deactivateUnusedHeldFields(p, fieldStack);
        if (fieldStack.isEmpty() || p.isSpectator() || !p.isAlive()) {
            if (!fieldStack.isEmpty()) {
                setEnergyFieldLive(fieldStack, false);
            }
            removePlayerActiveFields(p.getUUID());
        } else {
            tickShieldEnergyField(sl, p, fieldStack, (ItemEnergyShieldSC) fieldStack.getItem());
        }

        // 2. Gravitational Barrier 360 (when actively blocking RMB)
        if (!p.isUsingItem()) return;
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

    private static void tickShieldEnergyField(ServerLevel sl, Player p, ItemStack stack, ItemEnergyShieldSC sh) {
        int heatCap = sh.getShieldType().heatCapacity();
        boolean wasLive = data(stack).getBoolean(KEY_FIELD_LIVE);
        if (isJammed(stack) || isFieldOverheated(stack) || sh.getHeat(stack) >= heatCap) {
            if (sh.getHeat(stack) >= heatCap && !isFieldOverheated(stack)) {
                setFieldOverheated(stack, true);
                if (p instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal("Энергетическое поле отключено: перегрев щита!")
                            .withStyle(ChatFormatting.RED), true);
                }
            }
            setEnergyFieldLive(stack, false);
            removePlayerActiveFields(p.getUUID());
            return;
        }

        long cost = fieldEuPerTick(stack);
        if (!sh.pay(stack, p, cost, false)) {
            if (wasLive && p instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Энергетическое поле отключено: недостаточно энергии!")
                        .withStyle(ChatFormatting.RED), true);
            }
            setEnergyFieldLive(stack, false);
            removePlayerActiveFields(p.getUUID());
            return;
        }

        setEnergyFieldLive(stack, true);
        int radius = getFieldRadius(stack);
        boolean priv = isFieldPrivate(stack);
        Vec3 center = p.position().add(0.0, 1.0, 0.0);

        // Heat generation while dome is running (every 10 ticks = half of heat/sec)
        if (p.tickCount % 10 == 0) {
            sh.addHeat(stack, Math.max(1, fieldHeatPerSec(stack) / 2));
            if (sh.getHeat(stack) >= heatCap) {
                setFieldOverheated(stack, true);
                setEnergyFieldLive(stack, false);
                removePlayerActiveFields(p.getUUID());
                if (p instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal("Энергетическое поле отключено: перегрев щита!")
                            .withStyle(ChatFormatting.RED), true);
                }
                return;
            }
        }

        ACTIVE_FIELDS.computeIfAbsent(sl.dimension(), k -> new ConcurrentHashMap<>())
                .put(p.getUUID(), new ActiveShieldField(p.getUUID(), center, radius, priv, sl.getGameTime()));

        if (p.tickCount % 2 != 0) return;

        double rSq = (double) radius * (double) radius;
        AABB box = new AABB(
                center.x - radius, center.y - radius, center.z - radius,
                center.x + radius, center.y + radius, center.z + radius
        );
        for (Entity e : sl.getEntities(p, box, ent ->
                ent.isAlive() && (ent instanceof Enemy || ent instanceof Projectile || (priv && ent instanceof Player)))) {
            Vec3 pos = e.position().add(0.0, e.getBbHeight() * 0.5, 0.0);
            Vec3 out = pos.subtract(center);
            double dSq = out.lengthSqr();
            if (dSq > rSq) continue;

            if (e instanceof Enemy) {
                Vec3 dir = dSq < 1e-6 ? new Vec3(1, 0, 0) : new Vec3(out.x, 0, out.z).normalize();
                if (dir.lengthSqr() < 1e-6) dir = new Vec3(1, 0, 0);
                e.setDeltaMovement(dir.scale(0.85).add(0, 0.2, 0));
                e.hurtMarked = true;
                e.hasImpulse = true;
            } else if (e instanceof Projectile proj) {
                Entity projOwner = proj.getOwner();
                boolean hostile = projOwner instanceof Enemy
                        || (priv && projOwner instanceof Player pl && !isTrustedForField(stack, p, pl))
                        || (projOwner == null);
                if (!hostile) continue;
                Vec3 dir = dSq < 1e-6 ? new Vec3(1, 0, 0) : out.normalize();
                double spd = Math.max(1.3, proj.getDeltaMovement().length());
                proj.setDeltaMovement(dir.scale(spd));
                proj.hurtMarked = true;
                proj.hasImpulse = true;
            } else if (priv && e instanceof Player other && !other.isCreative() && !other.isSpectator()
                    && sl.getServer().isPvpAllowed() && p.canHarmPlayer(other)
                    && !isTrustedForField(stack, p, other)) {
                Vec3 flat = new Vec3(out.x, 0, out.z);
                Vec3 dir = flat.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : flat.normalize();
                other.setDeltaMovement(dir.scale(1.15).add(0, 0.25, 0));
                other.hurtMarked = true;
                other.hasImpulse = true;
                if (other instanceof ServerPlayer osp && sl.getGameTime() % 20L == 0L) {
                    osp.displayClientMessage(Component.literal("Доступ в приватное поле щита запрещён!")
                            .withStyle(ChatFormatting.RED), true);
                    sl.playSound(null, osp.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                            SoundSource.BLOCKS, 0.75F, 1.4F);
                }
            }
        }
    }

    /** Read-only check whether {@code defender} is sheltered inside an active Shield Energy Field dome from {@code attacker}. */
    public static boolean isProtectedByDomeFromAttacker(
            ServerLevel sl, LivingEntity defender, @Nullable Entity attacker
    ) {
        if (defender instanceof Enemy) return false;
        var fields = ACTIVE_FIELDS.get(sl.dimension());
        if (fields == null || fields.isEmpty()) return false;
        long now = sl.getGameTime();
        Vec3 defPos = defender.position().add(0.0, defender.getBbHeight() * 0.5, 0.0);

        for (var entry : fields.values()) {
            if (now - entry.updatedTick() > 4L) continue;
            double rSq = (double) entry.radius() * (double) entry.radius();
            if (defPos.distanceToSqr(entry.center()) > rSq) continue;

            Player owner = sl.getServer().getPlayerList().getPlayer(entry.ownerId());
            if (owner == null || !owner.isAlive()) continue;
            ItemStack shield = findHeldFieldShield(owner);
            if (shield.isEmpty() || !(shield.getItem() instanceof ItemEnergyShieldSC)) continue;
            if (!isEnergyFieldLive(shield) || isFieldOverheated(shield) || isJammed(shield)) continue;

            if (defender instanceof Player defPl && entry.privateZone()
                    && !isTrustedForField(shield, owner, defPl)) {
                continue;
            }
            if (attacker instanceof Player attPl) {
                if (isTrustedForField(shield, owner, attPl)) continue;
                if (!entry.privateZone()) continue;
            }
            if (attacker instanceof Enemy || attacker == null || attacker instanceof Player) {
                return true;
            }
        }
        return false;
    }

    /** Protects all allies inside an active Shield Energy Field dome from hostile mobs, projectiles, explosions, and hostile magic. */
    private static boolean isProtectedByActiveShieldField(LivingEntity defender, net.minecraft.world.damagesource.DamageSource src) {
        if (!(defender.level() instanceof ServerLevel sl)) return false;
        var fields = ACTIVE_FIELDS.get(sl.dimension());
        if (fields == null || fields.isEmpty()) return false;

        Entity attacker = src.getEntity();
        Entity direct = src.getDirectEntity();
        boolean isHostileMob = attacker instanceof Enemy || direct instanceof Enemy;
        boolean isProjectile = src.is(DamageTypeTags.IS_PROJECTILE) || direct instanceof Projectile;
        boolean isBlastOrMagic = src.is(DamageTypeTags.IS_EXPLOSION) || FieldGeneratorBlockEntity.isMagicDamage(src);
        if (!isHostileMob && !isProjectile && !isBlastOrMagic) return false;

        long now = sl.getGameTime();
        Vec3 defPos = defender.position().add(0.0, defender.getBbHeight() * 0.5, 0.0);

        for (var entry : fields.values()) {
            if (now - entry.updatedTick() > 4L) continue;
            double rSq = (double) entry.radius() * (double) entry.radius();
            if (defPos.distanceToSqr(entry.center()) > rSq) continue;

            Player owner = sl.getServer().getPlayerList().getPlayer(entry.ownerId());
            if (owner == null || !owner.isAlive()) continue;
            ItemStack shield = findHeldFieldShield(owner);
            if (shield.isEmpty() || !(shield.getItem() instanceof ItemEnergyShieldSC sh)) continue;
            if (!isEnergyFieldLive(shield) || isFieldOverheated(shield) || isJammed(shield)) continue;

            // Check if defender is allowed to be protected by this dome
            if (defender instanceof Enemy) continue;
            if (defender instanceof Player defPl && entry.privateZone()
                    && !isTrustedForField(shield, owner, defPl)) {
                continue;
            }
            // If projectile/blast/magic came from owner or trusted player, don't block friendly fire/self
            if ((isProjectile || isBlastOrMagic) && attacker instanceof Player attPl) {
                if (isTrustedForField(shield, owner, attPl)) continue;
                if (!entry.privateZone()) continue;
            }

            if (sh.pay(shield, owner, 350L, false)) {
                sh.addHeat(shield, 3);
                sl.playSound(null, defender.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.PLAYERS, 0.55F, 1.5F);
                return true;
            }
        }
        return false;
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
        if (defender.level().isClientSide) return;
        var src = ev.getSource();
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        // Check active Shield Energy Field dome protection first (protects owner and allies inside!)
        if (isProtectedByActiveShieldField(defender, src)) {
            ev.setCanceled(true);
            return;
        }

        if (!defender.isUsingItem()) return;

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
