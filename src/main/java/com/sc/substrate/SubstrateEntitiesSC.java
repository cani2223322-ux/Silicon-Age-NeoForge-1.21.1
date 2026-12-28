package com.sc.substrate;

import com.sc.SiliconAgeMod;
import com.sc.bridge.BridgeCoreSC;
import com.sc.energy.IEnergyItemSC;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.BladeType;
import com.sc.equipment.ShieldType;
import com.sc.equipment.WeaponType;
import com.sc.init.SCContent7;
import com.sc.init.SCContent9;
import com.sc.init.SCContent10;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import com.sc.substrate.SettlementEconomyAndSquadsSC.SettlementEconomySavedData;
import com.sc.substrate.SubstrateEnumsSC.BreachProtocolKind;
import com.sc.substrate.SubstrateEnumsSC.RelicKind;
import com.sc.substrate.SubstrateMobEnumsSC.CombatLootKind;
import com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
import com.sc.substrate.SubstrateMobEnumsSC.TrophyKind;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SubstrateEntitiesSC {
    private SubstrateEntitiesSC() {}

    public interface ISubstrateNativeSC {
        SubstrateMobKind getMobKind();
    }

    public static Mob createEntity(SubstrateMobKind kind, EntityType<Mob> type, Level level) {
        installHooks();
        return switch (kind) {
            case WAFER_CRAB -> new SubstrateWildlifeMobSC(type, level, kind);
            case TUNER, GATHERER, CARAVAN_MASTER -> new SettlementTunerEntitySC(type, level, kind);
            case WARDEN, CARAVAN_GUARD -> new SettlementWardenEntitySC(type, level, kind);
            case CONTAINMENT_COIL -> new ContainmentCoilEntitySC(type, level, kind);
            case BREAKDOWN_WARDEN -> new BreakdownWardenBossSC(type, level, kind);
            case MARAUDER, TROOPER, JAMMER, EXECUTIONER, OVERHEATED, WARLORD, SENTINEL, ECLIPSE, WANTED_RENEGADE ->
                    new RenegadeArmoredMobSC(type, level, kind);
            default -> new SubstrateHostileMobSC(type, level, kind);
        };
    }

    @SuppressWarnings("unchecked")
    private static <T extends Mob> EntityType<T> cast(EntityType<Mob> type) {
        return (EntityType<T>) (EntityType<?>) type;
    }

    private static final ArmorItem.Type[] SLOTS = {
            ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS
    };

    private static void equipSuit(Mob mob, ArmorSuit suit, Item hand) {
        equipSuit(mob, suit, hand, false);
    }

    private static ItemStack chargedShield(ArmorSuit suit) {
        ShieldType st = ShieldType.valueOf(suit.name());
        ItemStack stack = new ItemStack(SCContent7.SHIELDS.get(st).get());
        if (stack.getItem() instanceof IEnergyItemSC eu) {
            eu.charge(stack, eu.getMaxEnergy(stack), eu.getTier(stack), false);
        }
        return stack;
    }

    private static void equipSuit(Mob mob, ArmorSuit suit, Item hand, boolean withShield) {
        for (ArmorItem.Type slot : SLOTS) {
            ItemStack armorStack = new ItemStack(SCContent7.armor(suit, slot).get());
            if (armorStack.getItem() instanceof IEnergyItemSC eu) {
                eu.charge(armorStack, eu.getMaxEnergy(armorStack), eu.getTier(armorStack), false);
            }
            if (armorStack.getItem() instanceof com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC armorItem) {
                armorItem.fillGas(armorStack, "liquid_helium",
                        armorItem.getGasCapacityMb(armorStack, "liquid_helium"), false);
            }
            mob.setItemSlot(slot.getSlot(), armorStack);
            mob.setDropChance(slot.getSlot(), 0.0F);
        }
        ItemStack handStack = new ItemStack(hand);
        if (handStack.getItem() instanceof IEnergyItemSC eu) {
            eu.charge(handStack, eu.getMaxEnergy(handStack), eu.getTier(handStack), false);
        }
        if (handStack.getItem() instanceof ItemBladeSC) {
            ItemBladeSC.setActive(handStack, false);
        }
        mob.setItemSlot(EquipmentSlot.MAINHAND, handStack);
        mob.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        if (withShield) {
            mob.setItemSlot(EquipmentSlot.OFFHAND, chargedShield(suit));
            mob.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        }
    }

    /**
     * Toggles the mob's mainhand Energy Blade activation state (glowing blade_active = 1.0F)
     * and replaces the EquipmentSlot stack via a copy so ClientboundSetEquipmentPacket syncs immediately.
     */
    private static void equipOverheatedQuantum(Mob mob, Item hand) {
        for (ArmorItem.Type slot : SLOTS) {
            ItemStack armorStack = new ItemStack(SCContent7.armor(ArmorSuit.QUANTUM, slot).get());
            if (armorStack.getItem() instanceof com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC armorItem) {
                armorItem.setHeat(armorStack, armorItem.getMaxHeat(armorStack));
            }
            mob.setItemSlot(slot.getSlot(), armorStack);
            mob.setDropChance(slot.getSlot(), 0.0F);
        }
        ItemStack handStack = new ItemStack(hand);
        if (handStack.getItem() instanceof IEnergyItemSC eu) {
            eu.charge(handStack, eu.getMaxEnergy(handStack), eu.getTier(handStack), false);
        }
        mob.setItemSlot(EquipmentSlot.MAINHAND, handStack);
        mob.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    private static void tickStackEmpJam(ItemStack s) {
        if (s.isEmpty() || !s.has(DataComponents.CUSTOM_DATA)) return;
        int jam = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("scEmpJam");
        if (jam > 0) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt("scEmpJam", Math.max(0, jam - 10)));
        }
    }

    public static void tickMobEmpJam(Mob mob) {
        if (mob.tickCount % 10 != 0) return;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            tickStackEmpJam(mob.getItemBySlot(slot));
        }
    }

    public static void syncCombatBladeState(Mob mob, boolean active) {
        ItemStack main = mob.getMainHandItem();
        if (!(main.getItem() instanceof ItemBladeSC blade)) return;
        var tag = main.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        boolean rawOn = tag.getBoolean("scBladeOn");
        boolean jammed = tag.getInt("scEmpJam") > 0;
        if (jammed) {
            if (rawOn) {
                ItemStack off = main.copy();
                ItemBladeSC.setActive(off, false);
                mob.setItemSlot(EquipmentSlot.MAINHAND, off);
            }
            return;
        }
        if (blade.getEnergy(main) <= 0L) {
            ItemStack recharged = main.copy();
            blade.charge(recharged, blade.getMaxEnergy(recharged), blade.getTier(recharged), false);
            ItemBladeSC.setActive(recharged, active);
            mob.setItemSlot(EquipmentSlot.MAINHAND, recharged);
            if (active && !mob.level().isClientSide) {
                mob.level().playSound(null, mob.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                        SoundSource.HOSTILE, 0.35F, 1.8F);
            }
            return;
        }
        if (rawOn != active) {
            ItemStack updated = main.copy();
            ItemBladeSC.setActive(updated, active);
            mob.setItemSlot(EquipmentSlot.MAINHAND, updated);
            if (active && !mob.level().isClientSide) {
                mob.level().playSound(null, mob.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                        SoundSource.HOSTILE, 0.35F, 1.8F);
            }
        }
    }

    private static Item blade(ArmorSuit suit) {
        return SCContent7.BLADES.get(BladeType.valueOf(suit.name())).get();
    }

    private static void loot(Mob mob, CombatLootKind kind) {
        mob.spawnAtLocation(SCContent10.combatLoot(kind).get());
    }

    public static class SettlementTunerEntitySC extends PathfinderMob implements ISubstrateNativeSC, Npc {
        private static final EntityDataAccessor<Integer> PROFESSION_ORD =
                SynchedEntityData.defineId(SettlementTunerEntitySC.class, EntityDataSerializers.INT);
        private final SubstrateMobKind kind;

        public SettlementTunerEntitySC(EntityType<Mob> type, Level level, SubstrateMobKind kind) {
            super(SubstrateEntitiesSC.<PathfinderMob>cast(type), level);
            this.kind = kind;
            setProfession(switch (kind) {
                case GATHERER -> NpcProfessionKind.SALVAGER;
                case CARAVAN_MASTER -> NpcProfessionKind.QUARTERMASTER;
                default -> NpcProfessionKind.TECHNOLOGIST;
            });
        }

        @Override public SubstrateMobKind getMobKind() { return kind; }
        @Override protected Component getTypeName() { return Component.translatable(kind.legacyTranslationKey()); }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(PROFESSION_ORD, 0); }
        public NpcProfessionKind getProfession() { return NpcProfessionKind.byOrdinal(entityData.get(PROFESSION_ORD)); }
        public void setProfession(NpcProfessionKind p) { entityData.set(PROFESSION_ORD, p.ordinal()); }
        @Override public void addAdditionalSaveData(CompoundTag t) { super.addAdditionalSaveData(t); t.putInt("scProfession", getProfession().ordinal()); }
        @Override public void readAdditionalSaveData(CompoundTag t) {
            super.readAdditionalSaveData(t);
            if (t.contains("scProfession")) setProfession(NpcProfessionKind.byOrdinal(t.getInt("scProfession")));
        }
        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0F));
            goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.45));
            goalSelector.addGoal(4, new RandomLookAroundGoal(this));
        }

        @Override public boolean removeWhenFarAway(double d) { return false; }

        @Override
        public boolean isInvulnerableTo(DamageSource src) {
            if (level() instanceof ServerLevel sl && src.getEntity() instanceof Player p && !p.isCreative()
                    && (SubstrateBlocksAndItemsSC.isProtected(sl, blockPosition())
                            || EmbassyWorldGenSC.isInsideEmbassyCampus(sl, blockPosition()))) {
                if (p instanceof ServerPlayer sp && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
                    SettlementAggroSC.onHitTuner(sl, sp, this);
                }
                return true;
            }
            return super.isInvulnerableTo(src);
        }

        @Override
        protected InteractionResult mobInteract(Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer sp) {
                if (SettlementAggroSC.isHostileTo(sp, this)) {
                    sp.displayClientMessage(Component.literal(
                            "Торговля закрыта: вы объявлены врагом поселения!"
                    ).withStyle(ChatFormatting.RED), true);
                    return InteractionResult.sidedSuccess(false);
                }
                if (player.isShiftKeyDown()) {
                    int trust = SettlementEconomySavedData.get(sp.serverLevel()).getTrust(sp.getUUID());
                    sp.displayClientMessage(Component.translatable(getProfession().langKey())
                            .append(" | Доверие: " + trust), true);
                } else {
                    SettlementEconomyAndSquadsSC.openTunerTrade(sp, this, getProfession());
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
    }

    public static class SettlementWardenEntitySC extends PathfinderMob implements ISubstrateNativeSC {
        private static final EntityDataAccessor<Integer> RANK_ORD =
                SynchedEntityData.defineId(SettlementWardenEntitySC.class, EntityDataSerializers.INT);
        private final SubstrateMobKind kind;
        private @Nullable BlockPos homeCenter;
        private double patrolRadius = 20.5D;
        private int patrolDir = 1;
        private double patrolAngle;
        private int bladeSheatheTicks;

        public SettlementWardenEntitySC(EntityType<Mob> type, Level level, SubstrateMobKind kind) {
            super(SubstrateEntitiesSC.<PathfinderMob>cast(type), level);
            this.kind = kind;
            setRank(kind == SubstrateMobKind.CARAVAN_GUARD ? NpcProfessionKind.CAPTAIN : NpcProfessionKind.SENTRY);
        }

        public void setPatrolHome(@Nullable BlockPos center, double radius, int dir, double startAngle) {
            this.homeCenter = center == null ? null : center.immutable();
            this.patrolRadius = Math.max(8.0D, radius);
            this.patrolDir = dir >= 0 ? 1 : -1;
            this.patrolAngle = startAngle;
        }

        public @Nullable BlockPos getPatrolHome() { return homeCenter; }
        public double getPatrolRadius() { return patrolRadius; }

        @Override public SubstrateMobKind getMobKind() { return kind; }
        @Override protected Component getTypeName() { return Component.translatable(kind.legacyTranslationKey()); }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
            super.defineSynchedData(b);
            b.define(RANK_ORD, NpcProfessionKind.SENTRY.ordinal());
        }
        public NpcProfessionKind getRank() { return NpcProfessionKind.byOrdinal(entityData.get(RANK_ORD)); }

        public void setRank(NpcProfessionKind r) {
            setRankInternal(r, true);
        }

        private void setRankInternal(NpcProfessionKind r, boolean equip) {
            if (!r.isGuard()) r = NpcProfessionKind.SENTRY;
            entityData.set(RANK_ORD, r.ordinal());
            ArmorSuit suit = switch (r) {
                case SENIOR_WARDEN -> ArmorSuit.QUANTUM;
                case CAPTAIN -> ArmorSuit.EXO;
                case COMMANDANT -> ArmorSuit.SINGULAR;
                default -> ArmorSuit.NANO;
            };
            if (equip && !level().isClientSide) equipSuit(this, suit, blade(suit), true);
        }

        @Override public void addAdditionalSaveData(CompoundTag t) {
            super.addAdditionalSaveData(t);
            t.putInt("scRank", getRank().ordinal());
            if (homeCenter != null) {
                t.putLong("scHomePos", homeCenter.asLong());
                t.putDouble("scPatrolR", patrolRadius);
                t.putInt("scPatrolDir", patrolDir);
                t.putDouble("scPatrolAng", patrolAngle);
            }
        }

        @Override public void readAdditionalSaveData(CompoundTag t) {
            super.readAdditionalSaveData(t);
            if (t.contains("scRank")) {
                boolean needsEquip = !t.contains("ArmorItems", net.minecraft.nbt.Tag.TAG_LIST)
                        || getItemBySlot(EquipmentSlot.CHEST).isEmpty();
                setRankInternal(NpcProfessionKind.byOrdinal(t.getInt("scRank")), needsEquip);
            }
            if (t.contains("scHomePos")) {
                homeCenter = BlockPos.of(t.getLong("scHomePos"));
                patrolRadius = t.contains("scPatrolR") ? Math.max(8.0D, t.getDouble("scPatrolR")) : 20.5D;
                patrolDir = t.getInt("scPatrolDir") >= 0 ? 1 : -1;
                patrolAngle = t.getDouble("scPatrolAng");
            }
        }

        @Override public boolean removeWhenFarAway(double d) { return false; }

        @Override
        public void setTarget(@Nullable LivingEntity target) {
            if (target instanceof SettlementWardenEntitySC || target instanceof SettlementTunerEntitySC) {
                return;
            }
            if (target instanceof Player p && (p.isCreative() || p.isSpectator()
                    || p instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
                return;
            }
            super.setTarget(target);
            if (!level().isClientSide && getTarget() != null && getTarget().isAlive()) {
                bladeSheatheTicks = 60;
                syncCombatBladeState(this, true);
            }
        }

        @Override
        public void aiStep() {
            super.aiStep();
            if (!level().isClientSide) {
                tickMobEmpJam(this);
                if (tickCount % 20 == 0) {
                    com.sc.item.ArmorLogicHandlerSC.coolMobArmorThermal(this, level().getGameTime());
                }
                LivingEntity cur = getTarget();
                if (cur != null && cur.isAlive()) {
                    bladeSheatheTicks = 60;
                    syncCombatBladeState(this, true);
                } else if (bladeSheatheTicks > 0) {
                    bladeSheatheTicks--;
                    if (bladeSheatheTicks == 0) {
                        syncCombatBladeState(this, false);
                    }
                } else if (tickCount % 40 == 0) {
                    syncCombatBladeState(this, false);
                }
            }
            // Disengage hostile players when hostility expires or player escapes past leash radius
            if (!level().isClientSide && (tickCount % 10 == 0) && getTarget() instanceof ServerPlayer sp) {
                boolean expired = !SettlementAggroSC.isHostileTo(sp, this);
                boolean tooFar = homeCenter != null
                        && distanceToSqr(Vec3.atCenterOf(homeCenter))
                                > Math.pow(Math.max(SettlementAggroSC.LEASH_RADIUS, patrolRadius + 48.0D), 2);
                if (expired || tooFar) {
                    setTarget(null);
                }
            }
            // Auto-bind previously spawned settlement wardens to their nearby Settlement Core dome perimeter
            if (homeCenter == null && kind == SubstrateMobKind.WARDEN
                    && level() instanceof ServerLevel sl && (tickCount % 40 == 1)) {
                BlockPos core = SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity
                        .nearestCorePos(sl, position(), 32.0D);
                if (core != null) {
                    double ang = Math.atan2(getZ() - (core.getZ() + 0.5D), getX() - (core.getX() + 0.5D));
                    setPatrolHome(core.below(), SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.DOME_RADIUS + 1.5D,
                            (getId() & 1) == 0 ? 1 : -1, ang);
                }
            }
        }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.18, true));
            goalSelector.addGoal(3, new DomePerimeterPatrolGoal(this, 0.92D));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.75));
            targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 4, true, false,
                    p -> p instanceof ServerPlayer sp && SettlementAggroSC.isHostileTo(sp, this)));
            targetSelector.addGoal(2, new HurtByTargetGoal(this));
            targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, false,
                    e -> e instanceof net.minecraft.world.entity.monster.Enemy && e.isAlive()));
        }

        private static final class DomePerimeterPatrolGoal extends net.minecraft.world.entity.ai.goal.Goal {
            private final SettlementWardenEntitySC warden;
            private final double speed;
            private int repathCooldown;

            DomePerimeterPatrolGoal(SettlementWardenEntitySC warden, double speed) {
                this.warden = warden;
                this.speed = speed;
                setFlags(java.util.EnumSet.of(Flag.MOVE));
            }

            @Override
            public boolean canUse() {
                if (warden.homeCenter == null || warden.getTarget() != null) return false;
                if (repathCooldown > 0) {
                    repathCooldown--;
                    return false;
                }
                return true;
            }

            @Override
            public boolean canContinueToUse() {
                return warden.homeCenter != null && warden.getTarget() == null
                        && !warden.getNavigation().isDone();
            }

            @Override
            public void start() {
                BlockPos c = warden.homeCenter;
                if (c == null) return;
                double cx = c.getX() + 0.5D, cz = c.getZ() + 0.5D;
                double dist = Math.hypot(warden.getX() - cx, warden.getZ() - cz);
                if (dist > warden.patrolRadius + 14.0D) {
                    // Too far away after chasing a mob: head directly back to nearest ring point
                    warden.patrolAngle = Math.atan2(warden.getZ() - cz, warden.getX() - cx);
                } else {
                    warden.patrolAngle += warden.patrolDir * (Math.PI / 7.0D);
                }
                double tx = cx + Math.cos(warden.patrolAngle) * warden.patrolRadius;
                double tz = cz + Math.sin(warden.patrolAngle) * warden.patrolRadius;
                double ty = c.getY() + 1.0D;
                if (warden.level() instanceof ServerLevel sl) {
                    int h = sl.getHeight(
                            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                            (int) Math.floor(tx), (int) Math.floor(tz));
                    if (Math.abs(h - c.getY()) <= 8) ty = h;
                }
                warden.getNavigation().moveTo(tx, ty, tz, speed);
                repathCooldown = 35 + warden.getRandom().nextInt(25);
            }
        }
    }

    public static class SubstrateWildlifeMobSC extends PathfinderMob implements ISubstrateNativeSC {
        private final SubstrateMobKind kind;

        public SubstrateWildlifeMobSC(EntityType<Mob> type, Level level, SubstrateMobKind kind) {
            super(SubstrateEntitiesSC.<PathfinderMob>cast(type), level);
            this.kind = kind;
        }

        @Override public SubstrateMobKind getMobKind() { return kind; }
        @Override protected Component getTypeName() { return Component.translatable(kind.legacyTranslationKey()); }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(1, new PanicGoal(this, 1.4));
            goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 1.0));
            goalSelector.addGoal(4, new RandomLookAroundGoal(this));
        }

        @Override
        protected void dropCustomDeathLoot(ServerLevel sl, DamageSource src, boolean hit) {
            super.dropCustomDeathLoot(sl, src, hit);
            if (random.nextFloat() < 0.25F) loot(this, CombatLootKind.NATURAL_WAFER);
        }
    }

    public static class SubstrateHostileMobSC extends Monster implements ISubstrateNativeSC {
        protected final SubstrateMobKind kind;
        protected final Map<UUID, Float> damageByPlayer = new HashMap<>();

        public SubstrateHostileMobSC(EntityType<Mob> type, Level level, SubstrateMobKind kind) {
            super(SubstrateEntitiesSC.<Monster>cast(type), level);
            this.kind = kind;
        }

        @Override public SubstrateMobKind getMobKind() { return kind; }
        @Override protected Component getTypeName() { return Component.translatable(kind.legacyTranslationKey()); }

        @Override
        protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, false));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
            targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, SettlementWardenEntitySC.class, true));
        }

        @Override
        public boolean hurt(DamageSource src, float amount) {
            float before = getHealth();
            boolean accepted = super.hurt(src, amount);
            if (accepted && src.getEntity() instanceof ServerPlayer sp && before > getHealth()) {
                damageByPlayer.merge(sp.getUUID(), before - Math.max(0.0F, getHealth()), Float::sum);
            }
            return accepted;
        }

        @Override
        public void die(DamageSource src) {
            boolean wasDead = dead;
            super.die(src);
            if (!wasDead && dead && level() instanceof ServerLevel sl && kind != SubstrateMobKind.BREAKDOWN_WARDEN) {
                ServerPlayer killer = src.getEntity() instanceof ServerPlayer sp ? sp
                        : (getKillCredit() instanceof ServerPlayer kc ? kc : null);
                if (killer != null) {
                    float denom = Math.max(1.0F, getMaxHealth());
                    Map<UUID, Float> shares = new HashMap<>();
                    damageByPlayer.forEach((u, dmg) -> shares.put(u, dmg / denom));
                    shares.putIfAbsent(killer.getUUID(), 1.0F);
                    SettlementEconomySavedData.get(sl).recordKill(killer, shares);
                }
            }
        }

        @Override
        protected void dropCustomDeathLoot(ServerLevel sl, DamageSource src, boolean hit) {
            super.dropCustomDeathLoot(sl, src, hit);
            switch (kind) {
                case LINEMAN -> loot(this, CombatLootKind.SHELL_FIRMWARE);
                case NANITE -> loot(this, CombatLootKind.NANITE_DUST);
                case PHANTOM -> loot(this, CombatLootKind.INDUCTION_THREAD);
                case STRIDER -> loot(this, CombatLootKind.PLASMA_CONDENSATE);
                case OVERHEATED -> loot(this, CombatLootKind.BOILED_LOOP);
                default -> spawnAtLocation(SCContent9.CRYSTAL_DRUSE.get().asItem());
            }
        }
    }

    public static class RenegadeArmoredMobSC extends SubstrateHostileMobSC {
        private boolean loadoutEquipped;
        private int bladeSheatheTicks;

        public RenegadeArmoredMobSC(EntityType<Mob> type, Level level, SubstrateMobKind kind) {
            super(type, level, kind);
            if (!level.isClientSide) ensureEquipped();
        }

        private ArmorSuit suit() {
            return switch (kind) {
                case MARAUDER -> ArmorSuit.NANO;
                case TROOPER, JAMMER, OVERHEATED -> ArmorSuit.QUANTUM;
                case EXECUTIONER, WARLORD, WANTED_RENEGADE -> ArmorSuit.EXO;
                default -> ArmorSuit.SINGULAR;
            };
        }

        private void ensureEquipped() {
            if (loadoutEquipped) return;
            loadoutEquipped = true;
            if (getItemBySlot(EquipmentSlot.CHEST).isEmpty()) {
                if (kind == SubstrateMobKind.OVERHEATED) {
                    equipOverheatedQuantum(this, SCContent7.WEAPONS.get(WeaponType.PLASMA_RIFLE).get());
                } else {
                    equipSuit(this, suit(), switch (kind) {
                        case JAMMER -> SCContent7.EMP_GUN.get();
                        case SENTINEL -> SCContent7.EMP_GUN_M.get();
                        case TROOPER -> SCContent7.WEAPONS.get(WeaponType.PULSE_EMITTER).get();
                        default -> blade(suit());
                    });
                }
            }
        }

        @Override
        public void setTarget(@Nullable LivingEntity target) {
            super.setTarget(target);
            if (!level().isClientSide && getTarget() != null && getTarget().isAlive()) {
                bladeSheatheTicks = 60;
                syncCombatBladeState(this, true);
            }
        }

        @Override
        public void tick() {
            if (!level().isClientSide) {
                if (!loadoutEquipped) ensureEquipped();
                tickMobEmpJam(this);
                if (kind != SubstrateMobKind.OVERHEATED && tickCount % 20 == 0) {
                    com.sc.item.ArmorLogicHandlerSC.coolMobArmorThermal(this, level().getGameTime());
                }
                LivingEntity cur = getTarget();
                if (cur != null && cur.isAlive()) {
                    bladeSheatheTicks = 60;
                    syncCombatBladeState(this, true);
                } else if (bladeSheatheTicks > 0) {
                    bladeSheatheTicks--;
                    if (bladeSheatheTicks == 0) {
                        syncCombatBladeState(this, false);
                    }
                } else if (tickCount % 40 == 0) {
                    syncCombatBladeState(this, false);
                }
            }
            super.tick();
        }

        @Override
        public boolean doHurtTarget(Entity target) {
            boolean hit = super.doHurtTarget(target);
            if (hit && target instanceof LivingEntity living
                    && (kind == SubstrateMobKind.JAMMER || kind == SubstrateMobKind.SENTINEL)) {
                for (ItemStack s : living.getArmorSlots()) {
                    if (s.getItem() instanceof ItemEnergyArmorSC) {
                        ItemEnergyArmorSC.setJamTicks(s, Math.max(80, ItemEnergyArmorSC.getJamTicks(s)));
                    }
                }
            }
            return hit;
        }

        @Override
        protected void dropCustomDeathLoot(ServerLevel sl, DamageSource src, boolean hit) {
            super.dropCustomDeathLoot(sl, src, hit);
            loot(this, CombatLootKind.valueOf(suit().name() + "_SCRAP"));
            if (kind == SubstrateMobKind.MARAUDER && random.nextFloat() < 0.10F) loot(this, CombatLootKind.STOLEN_CARGO);
            if (kind == SubstrateMobKind.EXECUTIONER && random.nextFloat() < 0.20F) loot(this, CombatLootKind.SHIELD_CORE);
            if (kind == SubstrateMobKind.WANTED_RENEGADE) spawnAtLocation(SCContent9.WANTED_TOKEN.get());
            if (random.nextFloat() < 0.05F) {
                spawnAtLocation(SCContent10.trophy(TrophyKind.values()[suit().ordinal() * 4 + random.nextInt(4)]).get());
            }
        }
    }

    public static class ContainmentCoilEntitySC extends Mob implements ISubstrateNativeSC {
        private final SubstrateMobKind kind;
        @Nullable public UUID ownerBossUuid;

        public ContainmentCoilEntitySC(EntityType<Mob> type, Level level, SubstrateMobKind kind) {
            super(type, level);
            this.kind = kind;
            setNoGravity(true);
            setNoAi(true);
        }

        @Override public SubstrateMobKind getMobKind() { return kind; }
        @Override protected Component getTypeName() { return Component.translatable(kind.legacyTranslationKey()); }
        @Override public boolean removeWhenFarAway(double d) { return false; }
        @Override public boolean isPushable() { return false; }
        @Override public void tick() {
            setDeltaMovement(Vec3.ZERO);
            super.tick();
            setDeltaMovement(Vec3.ZERO);
            if (level() instanceof ServerLevel sl && tickCount > 40 && tickCount % 40 == 0 && ownerBossUuid != null) {
                if (sl.getEntity(ownerBossUuid) == null
                        && sl.getEntitiesOfClass(BreakdownWardenBossSC.class,
                                getBoundingBox().inflate(64.0), Mob::isAlive).isEmpty()) {
                    discard();
                }
            }
        }
        @Override public void addAdditionalSaveData(CompoundTag t) {
            super.addAdditionalSaveData(t);
            if (ownerBossUuid != null) t.putUUID("scOwnerBoss", ownerBossUuid);
        }
        @Override public void readAdditionalSaveData(CompoundTag t) {
            super.readAdditionalSaveData(t);
            ownerBossUuid = t.hasUUID("scOwnerBoss") ? t.getUUID("scOwnerBoss") : null;
        }
    }

    public static class BreakdownWardenBossSC extends SubstrateHostileMobSC {
        private final ServerBossEvent bar;
        @Nullable public BreachProtocolKind protocol;
        @Nullable private BlockPos arenaOrigin;

        public BreakdownWardenBossSC(EntityType<Mob> type, Level level, SubstrateMobKind kind) {
            super(type, level, kind);
            setPersistenceRequired();
            bar = new ServerBossEvent(getTypeName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        }

        @Override public void startSeenByPlayer(ServerPlayer p) { super.startSeenByPlayer(p); bar.addPlayer(p); }
        @Override public void stopSeenByPlayer(ServerPlayer p) { super.stopSeenByPlayer(p); bar.removePlayer(p); }
        @Override protected void customServerAiStep() {
            super.customServerAiStep();
            bar.setProgress(getHealth() / getMaxHealth());
            if (arenaOrigin != null && distanceToSqr(Vec3.atCenterOf(arenaOrigin)) > 28.0 * 28.0) {
                teleportTo(arenaOrigin.getX() + 0.5, arenaOrigin.getY(), arenaOrigin.getZ() + 0.5);
                setDeltaMovement(Vec3.ZERO);
            }
        }

        private void discardOwnedCoils() {
            if (!(level() instanceof ServerLevel sl)) return;
            for (ContainmentCoilEntitySC c : sl.getEntitiesOfClass(
                    ContainmentCoilEntitySC.class, getBoundingBox().inflate(64.0),
                    e -> getUUID().equals(e.ownerBossUuid))) {
                c.discard();
            }
            if (arenaOrigin != null) {
                for (ContainmentCoilEntitySC c : sl.getEntitiesOfClass(
                        ContainmentCoilEntitySC.class, new net.minecraft.world.phys.AABB(arenaOrigin).inflate(64.0),
                        e -> getUUID().equals(e.ownerBossUuid))) {
                    c.discard();
                }
            }
        }

        @Override
        public void die(DamageSource src) {
            discardOwnedCoils();
            super.die(src);
        }

        @Override
        public void remove(RemovalReason reason) {
            if (reason.shouldDestroy()) {
                discardOwnedCoils();
            }
            super.remove(reason);
        }

        @Override
        public void addAdditionalSaveData(CompoundTag t) {
            super.addAdditionalSaveData(t);
            if (protocol != null) t.putString("scProtocol", protocol.name());
            if (arenaOrigin != null) t.putLong("scArenaOrigin", arenaOrigin.asLong());
        }

        @Override
        public void readAdditionalSaveData(CompoundTag t) {
            super.readAdditionalSaveData(t);
            protocol = null;
            if (t.contains("scProtocol")) {
                for (BreachProtocolKind k : BreachProtocolKind.values()) {
                    if (k.name().equals(t.getString("scProtocol"))) protocol = k;
                }
            }
            arenaOrigin = t.contains("scArenaOrigin") ? BlockPos.of(t.getLong("scArenaOrigin")) : null;
        }

        @Override
        public boolean hurt(DamageSource src, float amount) {
            boolean hasActiveCoil = !level().getEntitiesOfClass(
                    ContainmentCoilEntitySC.class,
                    getBoundingBox().inflate(32.0),
                    c -> c.isAlive()
                            && (c.ownerBossUuid == null || c.ownerBossUuid.equals(getUUID()))
                            && distanceToSqr(c) <= 1024.0
            ).isEmpty();
            if (!hasActiveCoil && arenaOrigin != null) {
                hasActiveCoil = !level().getEntitiesOfClass(
                        ContainmentCoilEntitySC.class,
                        new net.minecraft.world.phys.AABB(arenaOrigin).inflate(16.0),
                        c -> c.isAlive() && getUUID().equals(c.ownerBossUuid)
                ).isEmpty();
            }
            if (hasActiveCoil) amount *= 0.5F;
            return super.hurt(src, amount);
        }

        public static boolean startEncounter(ServerLevel level, BlockPos consolePos,
                                             @Nullable Player player, @Nullable BreachProtocolKind protocol) {
            if (!level.getEntitiesOfClass(
                    BreakdownWardenBossSC.class,
                    new net.minecraft.world.phys.AABB(consolePos).inflate(48.0),
                    Mob::isAlive).isEmpty()) {
                if (player != null) {
                    player.displayClientMessage(Component.literal("Босс уже активен поблизости!")
                            .withStyle(ChatFormatting.RED), true);
                }
                return false;
            }
            Mob created = SCContent10.entityType(SubstrateMobKind.BREAKDOWN_WARDEN).create(level);
            if (!(created instanceof BreakdownWardenBossSC boss)) return false;
            boss.arenaOrigin = consolePos.above().immutable();
            boss.moveTo(Vec3.atBottomCenterOf(boss.arenaOrigin));
            boss.protocol = protocol;
            if (player != null && !player.isCreative() && !player.isSpectator()) boss.setTarget(player);
            if (!level.addFreshEntity(boss)) return false;
            for (int x : new int[]{-3, 3}) {
                for (int z : new int[]{-3, 3}) {
                    BlockPos pos = consolePos.offset(x, 1, z);
                    if (!level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) continue;
                    Mob coil = SCContent10.entityType(SubstrateMobKind.CONTAINMENT_COIL).create(level);
                    if (coil instanceof ContainmentCoilEntitySC cc) {
                        cc.ownerBossUuid = boss.getUUID();
                        cc.moveTo(Vec3.atBottomCenterOf(pos));
                        level.addFreshEntity(cc);
                    }
                }
            }
            return true;
        }

        @Override
        protected void dropCustomDeathLoot(ServerLevel sl, DamageSource src, boolean hit) {
            spawnAtLocation(SCContent9.relic(RelicKind.BREAKDOWN_MATRIX).get());
            spawnAtLocation(SubstrateBlocksAndItemsSC.ItemJournalSC.createJournal(12));
            spawnAtLocation(new ItemStack(SCContent10.SINGULAR_CLOT.get(), protocol == null ? 1 : 2));
            if (protocol == BreachProtocolKind.SHORT_FUSE || random.nextFloat() < 0.05F) {
                spawnAtLocation(SCContent10.trophy(TrophyKind.PE1M).get());
            }
        }
    }

    private static final AtomicBoolean INSTALLED = new AtomicBoolean();

    public static void installHooks() {
        if (!INSTALLED.compareAndSet(false, true)) return;
        SubstrateBlocksAndItemsSC.encounterHook = BreakdownWardenBossSC::startEncounter;
        var previous = BridgeCoreSC.mayCrossDimension;
        BridgeCoreSC.mayCrossDimension = (e, dim) ->
                (!(e instanceof ISubstrateNativeSC) || dim.equals(SubstrateDimensionSC.SUBSTRATE_LEVEL))
                        && (previous == null || previous.test(e, dim));
    }

    static {
        installHooks();
    }

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        SCContent10.ENTITIES.forEach((k, h) -> event.put(h.get(), Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, k.maxHp())
                .add(Attributes.ATTACK_DAMAGE, k.attackDamage())
                .add(Attributes.ARMOR, k.armor())
                .add(Attributes.MOVEMENT_SPEED, k.moveSpeed())
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .build()));
        installHooks();
    }

    @SubscribeEvent
    public static void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        SCContent10.ENTITIES.forEach((kind, holder) -> {
            if (kind.category() == MobCategory.CREATURE || kind.category() == MobCategory.MONSTER) {
                event.register(
                        holder.get(),
                        SpawnPlacementTypes.ON_GROUND,
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        (type, level, spawnType, pos, rand) -> {
                            if (level instanceof ServerLevel sl) {
                                if (kind.category() == MobCategory.MONSTER
                                        && SubstrateBlocksAndItemsSC.isProtected(sl, pos)) {
                                    return false;
                                }
                            }
                            return level.getBlockState(pos.below()).blocksMotion();
                        },
                        RegisterSpawnPlacementsEvent.Operation.REPLACE
                );
            }
        });
    }
}
