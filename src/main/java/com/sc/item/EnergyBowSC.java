package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.BowType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import com.sc.init.SCContent7;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.joml.Vector3f;

/**
 * Modular Silicon Age Energy Bows (Variant A: Tactical Rail-Bows).
 * 4 tiers: Nano (T1 MV) -> Quantum (T2 HV) -> Exo (T3 EV) -> Singular (T4 SV).
 * Pure EU-powered (no arrows required), with 11 modular ToolChipKind upgrades,
 * custom glowing EnergyArrowEntitySC projectiles, instant Railgun beam mode,
 * and TPS-safe server-side Gravity Vortex anomalies.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class EnergyBowSC {
    private EnergyBowSC() {}

    private static final String KEY_HEAT = "scHeat";
    private static final String KEY_JAM = "scEmpJam";
    private static final String KEY_SCHEME = "scSingScheme";

    public static final int FLAG_IGNITE = 1 << 0;
    public static final int FLAG_PIERCE = 1 << 1;
    public static final int FLAG_SHOCK = 1 << 2;
    public static final int FLAG_EXPLOSIVE = 1 << 3;
    public static final int FLAG_HOMING = 1 << 4;
    public static final int FLAG_RAILGUN = 1 << 5;
    public static final int FLAG_VORTEX = 1 << 6;
    public static final int FLAG_TELEPORT = 1 << 7;

    private static final int MAX_VORTICES_PER_DIM = 24;

    private static final class ActiveVortex {
        final Vec3 center;
        @Nullable final UUID ownerId;
        int remainingTicks;
        final float pulseDamage;

        ActiveVortex(Vec3 center, @Nullable UUID ownerId, int remainingTicks, float pulseDamage) {
            this.center = center;
            this.ownerId = ownerId;
            this.remainingTicks = remainingTicks;
            this.pulseDamage = pulseDamage;
        }
    }

    private static final Map<ResourceKey<Level>, List<ActiveVortex>> ACTIVE_VORTICES = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload ev) {
        if (ev.getLevel() instanceof Level lvl) {
            ACTIVE_VORTICES.remove(lvl.dimension());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent ev) {
        ACTIVE_VORTICES.clear();
    }

    public static void clearVorticesForTest(ServerLevel sl) {
        ACTIVE_VORTICES.remove(sl.dimension());
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post ev) {
        if (!(ev.getLevel() instanceof ServerLevel sl)) return;
        List<ActiveVortex> list = ACTIVE_VORTICES.get(sl.dimension());
        if (list == null || list.isEmpty()) return;

        List<ActiveVortex> expired = null;
        for (ActiveVortex v : list) {
            tickVortex(sl, v);
            v.remainingTicks--;
            if (v.remainingTicks <= 0) {
                if (expired == null) expired = new ArrayList<>();
                expired.add(v);
            }
        }
        if (expired != null) {
            list.removeAll(expired);
        }
    }

    private static void tickVortex(ServerLevel sl, ActiveVortex v) {
        LivingEntity owner = v.ownerId != null && sl.getEntity(v.ownerId) instanceof LivingEntity le ? le : null;
        boolean ownerMissing = v.ownerId != null && owner == null;
        AABB box = new AABB(v.center, v.center).inflate(5.2);
        List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive()
                        && (ownerMissing ? (e instanceof Enemy) : canHurtTarget(owner, e))
                        && !EnergyShieldSC.isProtectedByDomeFromAttacker(sl, e, owner));
        for (LivingEntity target : targets) {
            Vec3 toCenter = v.center.subtract(target.position().add(0.0, target.getBbHeight() * 0.4, 0.0));
            double dist = toCenter.length();
            if (dist > 0.35 && dist <= 5.2) {
                double pull = Math.clamp(0.16 * (1.0 - dist / 6.0), 0.05, 0.18);
                Vec3 push = toCenter.normalize().scale(pull);
                target.setDeltaMovement(target.getDeltaMovement().scale(0.82).add(push));
                target.hurtMarked = true;
            }
            if (v.remainingTicks % 10 == 0 && dist <= 3.8) {
                target.hurt(owner != null
                        ? sl.damageSources().indirectMagic(owner, owner)
                        : sl.damageSources().magic(), v.pulseDamage);
            }
        }

        if (v.remainingTicks % 3 == 0) {
            DustParticleOptions darkViolet = new DustParticleOptions(new Vector3f(0.68F, 0.22F, 1.0F), 1.35F);
            DustParticleOptions brightPink = new DustParticleOptions(new Vector3f(0.95F, 0.48F, 1.0F), 0.95F);
            double angleBase = v.remainingTicks * 0.45;
            for (int i = 0; i < 6; i++) {
                double a = angleBase + i * (Math.PI / 3.0);
                double r = 0.8 + (v.remainingTicks % 12) * 0.14;
                double px = v.center.x + Math.cos(a) * r;
                double py = v.center.y + Math.sin(a * 1.5) * 0.35;
                double pz = v.center.z + Math.sin(a) * r;
                sl.sendParticles(i % 2 == 0 ? darkViolet : brightPink, px, py, pz, 1, 0, 0, 0, 0);
            }
            sl.sendParticles(ParticleTypes.PORTAL, v.center.x, v.center.y, v.center.z, 3, 0.35, 0.35, 0.35, 0.15);
        }
    }

    public static void spawnVortex(ServerLevel sl, Vec3 center, @Nullable LivingEntity owner, float pulseDamage) {
        List<ActiveVortex> list = ACTIVE_VORTICES.computeIfAbsent(sl.dimension(), k -> new CopyOnWriteArrayList<>());
        if (list.size() >= MAX_VORTICES_PER_DIM) {
            list.remove(0);
        }
        list.add(new ActiveVortex(center, owner != null ? owner.getUUID() : null, 50, pulseDamage));
        sl.playSound(null, center.x, center.y, center.z, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, 0.9F, 0.65F);
    }

    public static int activeVortexCount(ServerLevel sl) {
        List<ActiveVortex> list = ACTIVE_VORTICES.get(sl.dimension());
        return list == null ? 0 : list.size();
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

    public static void setJammed(ItemStack s, int ticks) {
        putInt(s, KEY_JAM, Math.max(0, ticks));
    }

    public static boolean isOverheated(ItemStack s) {
        if (!(s.getItem() instanceof ItemEnergyBowSC bow)) return false;
        return ToolModulesSC.getHeat(s) >= bow.getBowType().heatCapacity();
    }

    public static SingularScheme getScheme(ItemStack s) {
        if (!(s.getItem() instanceof ItemEnergyBowSC b) || b.getBowType() != BowType.SINGULAR) {
            return SingularScheme.A;
        }
        return SingularScheme.byOrdinal(data(s).getInt(KEY_SCHEME));
    }

    public static void setScheme(ItemStack s, SingularScheme scheme) {
        if (s.getItem() instanceof ItemEnergyBowSC b && b.getBowType() == BowType.SINGULAR && scheme != null) {
            putInt(s, KEY_SCHEME, scheme.ordinal());
        }
    }

    public static int bowAccentRgb(BowType type, SingularScheme scheme) {
        return switch (type) {
            case NANO -> 0x38E4FF;
            case QUANTUM -> 0x4CF2FF;
            case EXO -> 0xE266FF;
            case SINGULAR -> singularSchemeRgb(scheme);
        };
    }

    public static int singularSchemeRgb(SingularScheme scheme) {
        return scheme == null ? 0x9E5BFF : (scheme.swatchArgb() & 0xFFFFFF);
    }

    public static DustParticleOptions dustFor(BowType type, SingularScheme scheme, float scale) {
        int rgb = bowAccentRgb(type, scheme);
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        return new DustParticleOptions(new Vector3f(r, g, b), scale);
    }

    public static boolean canHurtTarget(@Nullable LivingEntity shooter, LivingEntity target) {
        if (target == null || !target.isAlive() || target == shooter || target.isInvulnerable()) return false;
        if (shooter != null && shooter.isAlliedTo(target)) return false;
        if (target instanceof Player tp) {
            if (tp.isSpectator() || tp.isCreative()) return false;
            if (shooter instanceof Player sp && !sp.canHarmPlayer(tp)) return false;
        }
        return true;
    }

    private static void applyPlasmaExplosion(ServerLevel sl, Vec3 center, @Nullable LivingEntity shooter,
                                             float splashDamage, BowType type, SingularScheme scheme) {
        AABB area = new AABB(center, center).inflate(3.5);
        for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, area,
                e -> canHurtTarget(shooter, e)
                        && !EnergyShieldSC.isProtectedByDomeFromAttacker(sl, e, shooter))) {
            double dist = target.position().distanceTo(center);
            if (dist > 3.6) continue;
            float falloff = (float) Math.clamp(1.0 - dist / 4.2, 0.35, 1.0);
            target.hurt(shooter != null
                    ? sl.damageSources().indirectMagic(shooter, shooter)
                    : sl.damageSources().magic(), splashDamage * falloff);
            Vec3 away = target.position().subtract(center);
            if (away.lengthSqr() > 1e-4) {
                Vec3 push = away.normalize().scale(0.55 * falloff);
                target.push(push.x, 0.25, push.z);
                target.hurtMarked = true;
            }
        }
        sl.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 2, 0.3, 0.3, 0.3, 0.0);
        sl.sendParticles(dustFor(type, scheme, 1.6F), center.x, center.y, center.z, 18, 1.4, 1.0, 1.4, 0.05);
        sl.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.PLAYERS, 0.75F, 1.35F);
    }

    private static void applyShockArc(ServerLevel sl, LivingEntity primary, @Nullable LivingEntity shooter,
                                      float arcDamage) {
        primary.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
        if (primary instanceof Player p && p.isBlocking()) {
            p.disableShield();
        }
        AABB box = primary.getBoundingBox().inflate(5.0);
        List<LivingEntity> chained = sl.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != primary && canHurtTarget(shooter, e) && (e instanceof Enemy || e instanceof Player));
        chained.sort(Comparator.comparingDouble(e -> e.distanceToSqr(primary)));
        int hits = Math.min(2, chained.size());
        Vec3 from = primary.position().add(0.0, primary.getBbHeight() * 0.5, 0.0);
        for (int i = 0; i < hits; i++) {
            LivingEntity next = chained.get(i);
            next.hurt(shooter != null
                    ? sl.damageSources().indirectMagic(shooter, shooter)
                    : sl.damageSources().magic(), arcDamage);
            next.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0));
            Vec3 to = next.position().add(0.0, next.getBbHeight() * 0.5, 0.0);
            emitBeamParticles(sl, from, to, ParticleTypes.ELECTRIC_SPARK, null, 2.5);
        }
    }

    private static void applyPhaseTeleport(ServerLevel sl, @Nullable LivingEntity shooter, Vec3 targetPos) {
        if (shooter == null || !shooter.isAlive() || shooter.level() != sl) return;
        double tx = targetPos.x;
        double ty = targetPos.y;
        double tz = targetPos.z;
        if (!sl.getWorldBorder().isWithinBounds(tx, tz)
                || ty < sl.getMinBuildHeight() + 1.0
                || ty >= sl.getMaxBuildHeight() - 1.0) {
            if (shooter instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Небезопасная точка фазового переноса!"), true);
            }
            return;
        }
        if (com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                .isTeleportBlocked(sl, shooter, tx, ty, tz, true)) {
            if (shooter instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Перенос заблокирован силовым полем!"), true);
            }
            return;
        }
        Vec3 curPos = shooter.position();
        AABB baseBox = shooter.getBoundingBox().move(tx - curPos.x, ty - curPos.y, tz - curPos.z);
        double chosenY = Double.NaN;
        if (sl.noCollision(shooter, baseBox) && !sl.containsAnyLiquid(baseBox)) {
            chosenY = ty;
        } else {
            AABB upBox = baseBox.move(0.0, 1.0, 0.0);
            if (ty + 1.0 < sl.getMaxBuildHeight() - 1.0
                    && sl.noCollision(shooter, upBox) && !sl.containsAnyLiquid(upBox)) {
                chosenY = ty + 1.0;
            }
        }
        if (Double.isNaN(chosenY)
                || sl.getFluidState(BlockPos.containing(tx, chosenY - 0.5, tz)).is(net.minecraft.tags.FluidTags.LAVA)) {
            if (shooter instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Точка фазового переноса перекрыта или в лаве!"), true);
            }
            return;
        }
        if (com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                .isTeleportBlocked(sl, shooter, tx, chosenY, tz, true)) {
            if (shooter instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Перенос заблокирован силовым полем!"), true);
            }
            return;
        }
        sl.sendParticles(ParticleTypes.PORTAL, shooter.getX(), shooter.getY() + 1.0, shooter.getZ(),
                18, 0.4, 0.8, 0.4, 0.25);
        shooter.teleportTo(tx, chosenY, tz);
        shooter.resetFallDistance();
        shooter.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 1));
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, tx, chosenY + 1.0, tz, 24, 0.5, 0.9, 0.5, 0.2);
        sl.playSound(null, tx, chosenY, tz, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 1.15F);
    }

    private static void emitBeamParticles(ServerLevel sl, Vec3 a, Vec3 b,
                                          @Nullable net.minecraft.core.particles.ParticleOptions core,
                                          @Nullable DustParticleOptions colored,
                                          double density) {
        double dist = a.distanceTo(b);
        int steps = Math.clamp((int) Math.ceil(dist * density), 2, 160);
        for (int i = 0; i <= steps; i++) {
            Vec3 p = a.lerp(b, (double) i / steps);
            if (colored != null) {
                sl.sendParticles(colored, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            }
            if (core != null && (i % 2 == 0)) {
                sl.sendParticles(core, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            }
        }
    }

    // ---- Modular Energy Bow Item ----

    public static class ItemEnergyBowSC extends Item implements IEnergyItemSC {
        private final BowType type;

        public ItemEnergyBowSC(BowType type, Properties props) {
            super(props.stacksTo(1));
            this.type = type;
        }

        public BowType getBowType() { return type; }

        @Override public Tier getTier(ItemStack s) { return type.chargeTier(); }

        @Override public long getMaxEnergy(ItemStack s) {
            return ToolModulesSC.applyCapacityMultiplier(s, type.maxCharge());
        }

        @Override public long getEnergy(ItemStack s) {
            var c = s.get(SCDataComponents.EU_CHARGE.get());
            return c == null ? 0L : Math.clamp(c.energy(), 0L, getMaxEnergy(s));
        }

        private void setEnergy(ItemStack s, long v) {
            s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(Math.clamp(v, 0L, getMaxEnergy(s)), 0L));
        }

        @Override public long charge(ItemStack s, long n, Tier tier, boolean simulate) {
            if (n <= 0 || tier == null || tier.ordinal() < getTier(s).ordinal()) return 0;
            long old = getEnergy(s), acc = Math.min(n, getMaxEnergy(s) - old);
            if (!simulate && acc > 0) setEnergy(s, old + acc);
            return acc;
        }

        @Override public long discharge(ItemStack s, long n, Tier tier, boolean simulate) {
            if (n <= 0 || tier == null) return 0;
            long old = getEnergy(s), ext = Math.min(n, old);
            if (!simulate && ext > 0) setEnergy(s, old - ext);
            return ext;
        }

        @Override public boolean isBarVisible(ItemStack s) { return getEnergy(s) < getMaxEnergy(s); }

        @Override public int getBarWidth(ItemStack s) {
            return (int) Math.round(13.0 * getEnergy(s) / Math.max(1L, getMaxEnergy(s)));
        }

        @Override public int getBarColor(ItemStack s) {
            return bowAccentRgb(type, getScheme(s));
        }

        @Override public UseAnim getUseAnimation(ItemStack s) { return UseAnim.BOW; }

        @Override public int getUseDuration(ItemStack s, LivingEntity entity) { return 72000; }

        public int effectiveDrawTicks(ItemStack s) {
            int base = type.drawTicks();
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_QUICK_DRAW)) {
                return Math.max(3, Math.round(base * 0.65F));
            }
            return base;
        }

        public static float getDrawProgress(ItemStack s, @Nullable LivingEntity entity, float partialTick) {
            if (entity == null || !entity.isUsingItem()) return 0.0F;
            ItemStack active = entity.getUseItem();
            if (active != s && !(ItemStack.isSameItem(active, s) && active.getItem() instanceof ItemEnergyBowSC)) {
                return 0.0F;
            }
            if (!(active.getItem() instanceof ItemEnergyBowSC bow)) return 0.0F;
            float used = (active.getUseDuration(entity) - entity.getUseItemRemainingTicks()) + partialTick;
            return Math.clamp(used / Math.max(1.0F, bow.effectiveDrawTicks(active)), 0.0F, 1.0F);
        }

        public boolean pay(ItemStack s, @Nullable LivingEntity owner, long cost, boolean simulate) {
            if (cost <= 0) return true;
            if (owner instanceof Player pl && pl.getAbilities().instabuild) return true;
            if (isJammed(s)) return false;
            Tier tier = getTier(s);
            if (discharge(s, cost, tier, true) == cost) {
                return simulate || discharge(s, cost, tier, false) == cost;
            }
            if (owner == null) return false;
            ItemStack chest = owner.getItemBySlot(EquipmentSlot.CHEST);
            return chest.getItem() instanceof IEnergyItemSC bat && !isJammed(chest)
                    && bat.discharge(chest, cost, tier, true) == cost
                    && (simulate || bat.discharge(chest, cost, tier, false) == cost);
        }

        public long computeShotEuCost(ItemStack s, float pull) {
            boolean railgunShot = ToolModulesSC.isChipActive(s, ToolChipKind.BOW_RAILGUN) && pull >= 0.95F;
            long cost = type.euPerShot();
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_QUICK_DRAW)) {
                cost = (cost * 115L + 50L) / 100L;
            }
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_IGNITE)) cost += ToolChipKind.BOW_IGNITE.euCost();
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_PIERCE)) cost += ToolChipKind.BOW_PIERCE.euCost();
            if (!railgunShot && ToolModulesSC.isChipActive(s, ToolChipKind.BOW_MULTISHOT)) cost += ToolChipKind.BOW_MULTISHOT.euCost();
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_SHOCK)) cost += ToolChipKind.BOW_SHOCK.euCost();
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_EXPLOSIVE)) cost += ToolChipKind.BOW_EXPLOSIVE.euCost();
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_HOMING)) cost += ToolChipKind.BOW_HOMING.euCost();
            if (railgunShot) {
                cost += ToolChipKind.BOW_RAILGUN.euCost();
            }
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_GRAV_VORTEX)) cost += ToolChipKind.BOW_GRAV_VORTEX.euCost();
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_PHASE_TELEPORT)) cost += ToolChipKind.BOW_PHASE_TELEPORT.euCost();
            return cost;
        }

        public int computeShotHeat(ItemStack s, float pull) {
            boolean railgunShot = ToolModulesSC.isChipActive(s, ToolChipKind.BOW_RAILGUN) && pull >= 0.95F;
            int raw = type.heatPerShot();
            if (!railgunShot && ToolModulesSC.isChipActive(s, ToolChipKind.BOW_MULTISHOT)) raw += 8;
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_EXPLOSIVE)) raw += 10;
            if (railgunShot) raw += 24;
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_GRAV_VORTEX)) raw += 12;
            return ToolModulesSC.applyHeatGain(s, raw);
        }

        public void addHeat(ItemStack s, int delta) {
            int cur = ToolModulesSC.getHeat(s);
            int next = Math.clamp(cur + delta, 0, type.heatCapacity());
            putInt(s, KEY_HEAT, next);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack s = player.getItemInHand(hand);
            if (isJammed(s)) {
                if (!level.isClientSide) {
                    player.displayClientMessage(Component.literal("Энерголук заглушён ЭМИ"), true);
                }
                return InteractionResultHolder.fail(s);
            }
            if (isOverheated(s)) {
                if (!level.isClientSide) {
                    player.displayClientMessage(Component.literal("Энерголук перегрет"), true);
                }
                return InteractionResultHolder.fail(s);
            }
            if (!pay(s, player, type.euPerShot(), true)) {
                if (!level.isClientSide) {
                    player.displayClientMessage(Component.literal("Нет энергии EU для выстрела"), true);
                }
                return InteractionResultHolder.fail(s);
            }
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(s);
        }

        @Override
        public void releaseUsing(ItemStack stack, Level level, LivingEntity shooter, int timeLeft) {
            int used = getUseDuration(stack, shooter) - timeLeft;
            float pull = Math.clamp((float) used / Math.max(1.0F, effectiveDrawTicks(stack)), 0.0F, 1.0F);
            if (pull < 0.15F) return;
            if (level instanceof ServerLevel sl) {
                fireBowShot(sl, shooter, stack, pull);
            }
        }

        /**
         * Server-side firing routine used both by normal bow release and deterministic GameTests.
         * Returns the number of energy arrows spawned (or 1 for an instant Railgun beam), or 0 if blocked.
         */
        public int fireBowShot(ServerLevel sl, LivingEntity shooter, ItemStack stack, float pull) {
            if (isJammed(stack)) {
                if (shooter instanceof Player p) {
                    p.displayClientMessage(Component.literal("Энерголук заглушён ЭМИ"), true);
                }
                return 0;
            }
            if (isOverheated(stack)) {
                if (shooter instanceof Player p) {
                    p.displayClientMessage(Component.literal("Энерголук перегрет"), true);
                }
                return 0;
            }
            long euCost = computeShotEuCost(stack, pull);
            if (!pay(stack, shooter, euCost, false)) {
                if (shooter instanceof Player p) {
                    p.displayClientMessage(Component.literal("Недостаточно EU (" + euCost + " EU)"), true);
                }
                return 0;
            }
            addHeat(stack, computeShotHeat(stack, pull));

            int flags = 0;
            if (ToolModulesSC.isChipActive(stack, ToolChipKind.BOW_IGNITE)) flags |= FLAG_IGNITE;
            if (ToolModulesSC.isChipActive(stack, ToolChipKind.BOW_PIERCE)) flags |= FLAG_PIERCE;
            if (ToolModulesSC.isChipActive(stack, ToolChipKind.BOW_SHOCK)) flags |= FLAG_SHOCK;
            if (ToolModulesSC.isChipActive(stack, ToolChipKind.BOW_EXPLOSIVE)) flags |= FLAG_EXPLOSIVE;
            if (ToolModulesSC.isChipActive(stack, ToolChipKind.BOW_HOMING)) flags |= FLAG_HOMING;
            if (ToolModulesSC.isChipActive(stack, ToolChipKind.BOW_RAILGUN) && pull >= 0.95F) flags |= FLAG_RAILGUN;
            if (ToolModulesSC.isChipActive(stack, ToolChipKind.BOW_GRAV_VORTEX)) flags |= FLAG_VORTEX;
            if (ToolModulesSC.isChipActive(stack, ToolChipKind.BOW_PHASE_TELEPORT)) flags |= FLAG_TELEPORT;

            float dmg = type.baseDamage() * (0.35F + 0.65F * pull * pull);
            SingularScheme scheme = getScheme(stack);

            if ((flags & FLAG_RAILGUN) != 0) {
                fireRailgunBeam(sl, shooter, type, scheme, dmg * 1.4F, flags);
                return 1;
            }

            boolean multishot = ToolModulesSC.isChipActive(stack, ToolChipKind.BOW_MULTISHOT);
            float[] yawOffsets = multishot ? new float[]{-7.5F, 0.0F, 7.5F} : new float[]{0.0F};
            int centerIdx = yawOffsets.length / 2;
            float speed = type.arrowVelocity() * (0.55F + 0.45F * pull);

            for (int i = 0; i < yawOffsets.length; i++) {
                int arrowFlags = (i == centerIdx) ? flags : (flags & ~FLAG_TELEPORT);
                EnergyArrowEntitySC arrow = new EnergyArrowEntitySC(sl, shooter, stack, type, scheme, arrowFlags, dmg);
                arrow.shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot() + yawOffsets[i],
                        0.0F, speed, multishot ? 0.7F : 0.25F);
                if (pull >= 0.95F) arrow.setCritArrow(true);
                if ((arrowFlags & FLAG_PIERCE) != 0) arrow.setRemainingPierces(3);
                sl.addFreshEntity(arrow);
            }

            sl.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(),
                    SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0F, 1.15F + type.ordinal() * 0.12F);
            sl.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(),
                    SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.28F, 1.85F);
            return yawOffsets.length;
        }

        private static void fireRailgunBeam(ServerLevel sl, LivingEntity shooter, BowType type,
                                            SingularScheme scheme, float damage, int flags) {
            Vec3 eye = shooter.getEyePosition();
            Vec3 look = shooter.getLookAngle().normalize();
            Vec3 maxEnd = eye.add(look.scale(72.0));
            BlockHitResult blockHit = sl.clip(new ClipContext(eye, maxEnd, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, shooter));
            Vec3 end = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : maxEnd;

            AABB sweep = new AABB(eye, end).inflate(1.2);
            List<LivingEntity> candidates = sl.getEntitiesOfClass(LivingEntity.class, sweep,
                    e -> canHurtTarget(shooter, e));
            List<LivingEntity> hits = new ArrayList<>();
            for (LivingEntity e : candidates) {
                AABB bb = e.getBoundingBox().inflate(0.35);
                if (bb.clip(eye, end).isPresent()) {
                    hits.add(e);
                }
            }
            hits.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));

            int maxHits = (flags & FLAG_PIERCE) != 0 ? 4 : 1;
            Vec3 impactPoint = end;
            boolean anyHit = false;
            for (int i = 0; i < Math.min(maxHits, hits.size()); i++) {
                LivingEntity target = hits.get(i);
                impactPoint = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
                var dmgSrc = shooter instanceof Player p
                        ? sl.damageSources().playerAttack(p)
                        : sl.damageSources().mobAttack(shooter);
                if (target.hurt(dmgSrc, damage)) {
                    anyHit = true;
                    if ((flags & FLAG_PIERCE) != 0 && target.getArmorValue() > 0) {
                        target.hurt(sl.damageSources().indirectMagic(shooter, shooter), 4.0F + type.ordinal());
                    }
                    if ((flags & FLAG_IGNITE) != 0) target.igniteForSeconds(6.0F);
                    if ((flags & FLAG_SHOCK) != 0) applyShockArc(sl, target, shooter, damage * 0.45F);
                }
                if (i == maxHits - 1) {
                    end = impactPoint;
                }
            }

            if (hits.isEmpty() || anyHit) {
                if ((flags & FLAG_EXPLOSIVE) != 0) {
                    applyPlasmaExplosion(sl, impactPoint, shooter, damage * 0.55F, type, scheme);
                }
                if ((flags & FLAG_VORTEX) != 0) {
                    spawnVortex(sl, impactPoint, shooter, 4.0F);
                }
            }
            if ((flags & FLAG_TELEPORT) != 0) {
                Vec3 safe = blockHit.getType() != HitResult.Type.MISS && hits.isEmpty()
                        ? impactPoint.add(Vec3.atLowerCornerOf(blockHit.getDirection().getNormal()).scale(0.8))
                        : impactPoint;
                applyPhaseTeleport(sl, shooter, safe);
            }

            emitBeamParticles(sl, eye.add(look.scale(0.6)), end,
                    ParticleTypes.END_ROD, dustFor(type, scheme, 1.3F), 3.0);
            sl.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(),
                    SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.55F, 1.55F);
        }

        @Override
        public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
            if (level.isClientSide) return;
            int jam = data(stack).getInt(KEY_JAM);
            if (jam > 0) putInt(stack, KEY_JAM, jam - 1);
            if (level.getGameTime() % 20L == 0L) {
                int heat = ToolModulesSC.getHeat(stack);
                if (heat > 0) {
                    int cool = ToolModulesSC.applyCooling(stack, type.heatDissipation());
                    putInt(stack, KEY_HEAT, Math.max(0, heat - cool));
                }
            }
        }

        private static final ToolChipKind[] FIRE_MODE_CHIPS = {
                ToolChipKind.BOW_MULTISHOT,
                ToolChipKind.BOW_EXPLOSIVE,
                ToolChipKind.BOW_RAILGUN,
                ToolChipKind.BOW_PHASE_TELEPORT
        };

        /** Cycles active special firing mode among installed mode chips + Standard. */
        public static String cycleFireMode(ItemStack s) {
            List<ToolChipKind> installed = new ArrayList<>();
            for (ToolChipKind k : FIRE_MODE_CHIPS) {
                if (ToolModulesSC.hasChip(s, k)) installed.add(k);
            }
            if (installed.isEmpty()) return "Стандарт";
            int activeIdx = -1;
            for (int i = 0; i < installed.size(); i++) {
                if (ToolModulesSC.isChipActive(s, installed.get(i))) {
                    activeIdx = i;
                    break;
                }
            }
            int nextIdx = activeIdx + 1; // installed.size() == Standard (all off)
            for (ToolChipKind k : installed) {
                ToolModulesSC.setChipDisabled(s, k, true);
            }
            if (nextIdx < installed.size()) {
                ToolChipKind chosen = installed.get(nextIdx);
                ToolModulesSC.setChipDisabled(s, chosen, false);
                return chosen.ruName();
            }
            return "Стандарт";
        }

        public static String activeModeShortRu(ItemStack s) {
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_PHASE_TELEPORT)) return "Перенос";
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_RAILGUN)) return "Рельс";
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_EXPLOSIVE)) return "Плазма";
            if (ToolModulesSC.isChipActive(s, ToolChipKind.BOW_MULTISHOT)) return "Залп x3";
            return "Станд.";
        }
    }

    // ---- Custom Glowing Energy Arrow Projectile ----

    public static class EnergyArrowEntitySC extends AbstractArrow {
        private static final EntityDataAccessor<Integer> DATA_TIER =
                SynchedEntityData.defineId(EnergyArrowEntitySC.class, EntityDataSerializers.INT);
        private static final EntityDataAccessor<Integer> DATA_SCHEME =
                SynchedEntityData.defineId(EnergyArrowEntitySC.class, EntityDataSerializers.INT);
        private static final EntityDataAccessor<Integer> DATA_FLAGS =
                SynchedEntityData.defineId(EnergyArrowEntitySC.class, EntityDataSerializers.INT);

        private float exactDamage = 10.0F;
        private int ageTicks = 0;
        private int remainingPierces = 0;
        private boolean triggeredImpact = false;
        private final java.util.Set<Integer> piercedEntityIds = new java.util.HashSet<>();

        public void setRemainingPierces(int n) {
            this.remainingPierces = Math.max(0, n);
        }

        public EnergyArrowEntitySC(EntityType<? extends EnergyArrowEntitySC> type, Level level) {
            super(type, level);
            this.pickup = Pickup.DISALLOWED;
        }

        public EnergyArrowEntitySC(Level level, LivingEntity owner, ItemStack bowStack,
                                   BowType bowType, SingularScheme scheme, int flags, float exactDamage) {
            super(SCContent7.ENERGY_ARROW.get(), owner, level, new ItemStack(Items.ARROW), bowStack);
            this.pickup = Pickup.DISALLOWED;
            this.exactDamage = exactDamage;
            this.entityData.set(DATA_TIER, bowType.ordinal());
            this.entityData.set(DATA_SCHEME, scheme != null ? scheme.ordinal() : 0);
            this.entityData.set(DATA_FLAGS, flags);
            this.setBaseDamage(2.0);
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
            super.defineSynchedData(builder);
            builder.define(DATA_TIER, 0);
            builder.define(DATA_SCHEME, 0);
            builder.define(DATA_FLAGS, 0);
        }

        public BowType getBowType() { return BowType.byOrdinal(entityData.get(DATA_TIER)); }
        public SingularScheme getScheme() { return SingularScheme.byOrdinal(entityData.get(DATA_SCHEME)); }
        public int getFlags() { return entityData.get(DATA_FLAGS); }
        public boolean hasFlag(int bit) { return (getFlags() & bit) != 0; }
        public float getExactDamage() { return exactDamage; }

        @Override
        protected ItemStack getDefaultPickupItem() {
            return new ItemStack(Items.ARROW);
        }

        @Override
        protected boolean tryPickup(Player player) {
            return false;
        }

        @Override
        public void tick() {
            super.tick();
            ageTicks++;
            if (!level().isClientSide) {
                if ((inGround && ageTicks >= 100) || ageTicks >= 160) {
                    discard();
                    return;
                }
                if (!inGround && hasFlag(FLAG_HOMING) && ageTicks >= 2) {
                    steerHoming();
                }
                if (!inGround && ageTicks % 2 == 0 && level() instanceof ServerLevel sl) {
                    sl.sendParticles(dustFor(getBowType(), getScheme(), 0.85F),
                            getX(), getY(), getZ(), 1, 0.02, 0.02, 0.02, 0.0);
                    if (hasFlag(FLAG_IGNITE)) {
                        sl.sendParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 1, 0, 0, 0, 0.01);
                    } else if (hasFlag(FLAG_SHOCK)) {
                        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 1, 0, 0, 0, 0.01);
                    } else if (hasFlag(FLAG_VORTEX) || hasFlag(FLAG_TELEPORT)) {
                        sl.sendParticles(ParticleTypes.PORTAL, getX(), getY(), getZ(), 1, 0.05, 0.05, 0.05, 0.02);
                    }
                }
            }
        }

        private void steerHoming() {
            Vec3 vel = getDeltaMovement();
            double speed = vel.length();
            if (speed < 0.2) return;
            Vec3 dir = vel.scale(1.0 / speed);
            LivingEntity shooter = getOwner() instanceof LivingEntity le ? le : null;
            AABB search = getBoundingBox().inflate(14.0);
            List<LivingEntity> list = level().getEntitiesOfClass(LivingEntity.class, search,
                    e -> canHurtTarget(shooter, e) && (e instanceof Enemy || e instanceof Player));

            LivingEntity best = null;
            double bestScore = -1.0;
            for (LivingEntity cand : list) {
                Vec3 to = cand.position().add(0.0, cand.getBbHeight() * 0.5, 0.0).subtract(position());
                double dist = to.length();
                if (dist < 0.4 || dist > 14.5) continue;
                double dot = dir.dot(to.scale(1.0 / dist));
                if (dot < 0.65) continue;
                double score = dot / (1.0 + dist * 0.12);
                if (score > bestScore) {
                    bestScore = score;
                    best = cand;
                }
            }
            if (best == null) return;

            Vec3 desired = best.position().add(0.0, best.getBbHeight() * 0.5, 0.0).subtract(position()).normalize();
            Vec3 nextDir = dir.scale(0.80).add(desired.scale(0.20)).normalize();
            setDeltaMovement(nextDir.scale(speed));
            hasImpulse = true;
        }

        @Override
        protected boolean canHitEntity(Entity entity) {
            if (!super.canHitEntity(entity)) return false;
            LivingEntity shooter = getOwner() instanceof LivingEntity le ? le : null;
            if (entity instanceof LivingEntity target) {
                return canHurtTarget(shooter, target) && !piercedEntityIds.contains(target.getId());
            }
            if (entity instanceof net.neoforged.neoforge.entity.PartEntity<?> part
                    && part.getParent() instanceof LivingEntity parent) {
                return canHurtTarget(shooter, parent) && !piercedEntityIds.contains(parent.getId());
            }
            return true;
        }

        @Override
        protected void onHitEntity(EntityHitResult hit) {
            Entity raw = hit.getEntity();
            LivingEntity shooter = getOwner() instanceof LivingEntity le ? le : null;
            LivingEntity target = null;
            if (raw instanceof LivingEntity le) {
                target = le;
            } else if (raw instanceof net.neoforged.neoforge.entity.PartEntity<?> part
                    && part.getParent() instanceof LivingEntity parent) {
                target = parent;
            }
            if (target != null) {
                if (!piercedEntityIds.add(target.getId())) {
                    return;
                }
                if (!canHurtTarget(shooter, target)) {
                    discard();
                    return;
                }
                if (level() instanceof ServerLevel sl) {
                    var src = sl.damageSources().arrow(this, shooter != null ? shooter : this);
                    float dmg = exactDamage;
                    if (isCritArrow()) dmg *= 1.15F;
                    boolean hitOk = raw.hurt(src, dmg);
                    if (hitOk) {
                        if (hasFlag(FLAG_PIERCE) && target.getArmorValue() > 0) {
                            target.hurt(sl.damageSources().indirectMagic(this, shooter),
                                    3.0F + getBowType().ordinal());
                        }
                        if (hasFlag(FLAG_IGNITE)) {
                            target.igniteForSeconds(6.0F);
                        }
                        if (hasFlag(FLAG_SHOCK)) {
                            applyShockArc(sl, target, shooter, exactDamage * 0.45F);
                        }
                        triggerAreaEffectsOnce(sl, hit.getLocation(), null, shooter);
                    }
                }
                if (remainingPierces <= 0) {
                    discard();
                } else {
                    remainingPierces--;
                }
                return;
            }
            super.onHitEntity(hit);
        }

        @Override
        protected void onHitBlock(BlockHitResult hit) {
            super.onHitBlock(hit);
            if (level() instanceof ServerLevel sl) {
                LivingEntity shooter = getOwner() instanceof LivingEntity le ? le : null;
                Vec3 safe = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.65));
                triggerAreaEffectsOnce(sl, hit.getLocation(), safe, shooter);
            }
        }

        private void triggerAreaEffectsOnce(ServerLevel sl, Vec3 impact, @Nullable Vec3 safeTp,
                                            @Nullable LivingEntity shooter) {
            if (triggeredImpact) return;
            triggeredImpact = true;
            if (hasFlag(FLAG_EXPLOSIVE)) {
                applyPlasmaExplosion(sl, impact, shooter, exactDamage * 0.65F, getBowType(), getScheme());
            }
            if (hasFlag(FLAG_VORTEX)) {
                spawnVortex(sl, impact, shooter, 3.5F);
            }
            if (hasFlag(FLAG_TELEPORT)) {
                applyPhaseTeleport(sl, shooter, safeTp != null ? safeTp : impact);
            }
        }

        @Override
        public void addAdditionalSaveData(CompoundTag tag) {
            super.addAdditionalSaveData(tag);
            tag.putInt("scBowTier", entityData.get(DATA_TIER));
            tag.putInt("scBowScheme", entityData.get(DATA_SCHEME));
            tag.putInt("scBowFlags", entityData.get(DATA_FLAGS));
            tag.putFloat("scBowDmg", exactDamage);
            tag.putInt("scBowAge", ageTicks);
            tag.putInt("scBowPierce", remainingPierces);
            tag.putBoolean("scBowHit", triggeredImpact);
        }

        @Override
        public void readAdditionalSaveData(CompoundTag tag) {
            super.readAdditionalSaveData(tag);
            entityData.set(DATA_TIER, tag.getInt("scBowTier"));
            entityData.set(DATA_SCHEME, tag.getInt("scBowScheme"));
            entityData.set(DATA_FLAGS, tag.getInt("scBowFlags"));
            if (tag.contains("scBowDmg")) exactDamage = tag.getFloat("scBowDmg");
            ageTicks = tag.getInt("scBowAge");
            remainingPierces = tag.getInt("scBowPierce");
            triggeredImpact = tag.getBoolean("scBowHit");
            this.pickup = Pickup.DISALLOWED;
        }
    }
}
