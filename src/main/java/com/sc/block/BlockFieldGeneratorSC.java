package com.sc.block;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.blockentity.FieldShapeSC;
import com.sc.capability.SCCapabilities;
import com.sc.component.SCDataComponents;
import com.sc.energy.FieldMode;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.substrate.EmbassyWorldGenSC;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public class BlockFieldGeneratorSC extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private final Supplier<BlockEntityType<FieldGeneratorBlockEntity>> type;
    private final @Nullable BiConsumer<ServerPlayer, FieldGeneratorBlockEntity> menuOpener;

    public BlockFieldGeneratorSC(BlockBehaviour.Properties props,
            Supplier<BlockEntityType<FieldGeneratorBlockEntity>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, FieldGeneratorBlockEntity> menuOpener) {
        super(props);
        this.type = beTypeSupplier;
        this.menuOpener = menuOpener;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(LIT, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, LIT);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return type.get().create(pos, state);
    }

    @Override public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> t) {
        if (level.isClientSide || t != type.get()) return null;
        return (l, p, s, be) -> ((FieldGeneratorBlockEntity) be).serverTick();
    }

    @Override public void setPlacedBy(Level l, BlockPos p, BlockState s,
                                      @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(l, p, s, placer, stack);
        if (!l.isClientSide && l.getBlockEntity(p) instanceof FieldGeneratorBlockEntity g) {
            if (placer instanceof Player player) {
                g.ownerId = player.getUUID();
                g.ownerName = player.getGameProfile().getName();
            }
            g.applyPlacedFromItem(stack);
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p,
                                                         Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && l.getBlockEntity(p) instanceof FieldGeneratorBlockEntity g) {
            if (!g.access(sp)) {
                sp.displayClientMessage(Component.literal("Нет доступа к чужому генератору силового поля")
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
            if (sp.isShiftKeyDown() && sp.getMainHandItem().isEmpty()) {
                g.setFieldMode(g.fieldMode.next());
            } else if (menuOpener != null) {
                menuOpener.accept(sp, g);
                return InteractionResult.CONSUME;
            }
            sp.displayClientMessage(Component.literal(g.fieldMode + " | R=" + g.range
                    + " | " + (g.isFieldActive() ? "ON" : "OFF")), true);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moving) {
        if (!s.is(next.getBlock()) && !l.isClientSide && l.getBlockEntity(p) instanceof FieldGeneratorBlockEntity g) {
            popResource(l, p, g.batteryInventory.extractItem(0, Integer.MAX_VALUE, false));
        }
        super.onRemove(s, l, p, next, moving);
    }

    @EventBusSubscriber(modid = SiliconAgeMod.MODID)
    public static class Events {
        @SubscribeEvent
        public static void onLevelUnload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof ServerLevel sl) {
                FieldGeneratorBlockEntity.ACTIVE.remove(sl.dimension());
            }
        }

        @SubscribeEvent
        public static void onServerStopped(ServerStoppedEvent event) {
            FieldGeneratorBlockEntity.ACTIVE.clear();
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onExplosionStart(ExplosionEvent.Start event) {
            if (!(event.getLevel() instanceof ServerLevel sl)) return;
            Vec3 center = event.getExplosion().center();
            if (FieldGeneratorBlockEntity.cancelExplosionStartIfProtected(sl, center)) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
            if (!(event.getLevel() instanceof ServerLevel sl)) return;
            Map<BlockPos, Long> spentPerGen = new HashMap<>();
            event.getAffectedBlocks().removeIf(p ->
                    FieldGeneratorBlockEntity.isBlockProtectedFromExplosionCapped(sl, p, 100L, spentPerGen));
            event.getAffectedEntities().removeIf(ent ->
                    FieldGeneratorBlockEntity.isEntityProtectedFromExplosion(sl, ent));
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
            if (!(event.getEntity().level() instanceof ServerLevel sl)) return;
            LivingEntity target = event.getEntity();
            DamageSource src = event.getSource();
            if (src.is(DamageTypeTags.IS_EXPLOSION)) {
                if (EmbassyWorldGenSC.isInsideEmbassyCampus(sl, target.blockPosition())
                        || FieldGeneratorBlockEntity.isEntityProtectedFromExplosion(sl, target)) {
                    event.setCanceled(true);
                }
                return;
            }
            if (src.is(DamageTypeTags.IS_LIGHTNING)) {
                if (FieldGeneratorBlockEntity.isProtectedByEmpScreen(sl, target.getX(), target.getY(), target.getZ())) {
                    event.setCanceled(true);
                    return;
                }
            }
            if (FieldGeneratorBlockEntity.isMagicDamage(src)) {
                if (EmbassyWorldGenSC.isInsideEmbassyCampus(sl, target.blockPosition())
                        || FieldGeneratorBlockEntity.isMagicDamageBlocked(sl, target, src)) {
                    event.setCanceled(true);
                }
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onMobEffectApplicable(MobEffectEvent.Applicable event) {
            if (!(event.getEntity().level() instanceof ServerLevel sl)) return;
            var inst = event.getEffectInstance();
            if (inst == null || inst.getEffect().value().isBeneficial()) return;
            LivingEntity target = event.getEntity();
            if (EmbassyWorldGenSC.isInsideEmbassyCampus(sl, target.blockPosition())
                    || FieldGeneratorBlockEntity.isHarmfulEffectBlocked(sl, target, event.getEffectSource())) {
                event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onProjectileImpact(ProjectileImpactEvent event) {
            Projectile proj = event.getProjectile();
            if (!(proj.level() instanceof ServerLevel sl)) return;
            if (FieldGeneratorBlockEntity.isMagicProjectile(proj)) {
                if (EmbassyWorldGenSC.isInsideEmbassyCampus(sl, proj.blockPosition())) {
                    FieldGeneratorBlockEntity.reflectProjectileAtCaster(sl, proj, Vec3.atCenterOf(proj.blockPosition()), null);
                    event.setCanceled(true);
                    return;
                }
                if (FieldGeneratorBlockEntity.interceptMagicProjectile(sl, proj)) {
                    event.setCanceled(true);
                    return;
                }
            }
            if (FieldGeneratorBlockEntity.interceptPhysicalProjectile(sl, proj)) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onEntityJoin(EntityJoinLevelEvent event) {
            if (!(event.getLevel() instanceof ServerLevel sl)) return;
            Entity ent = event.getEntity();
            if (ent instanceof LightningBolt
                    && FieldGeneratorBlockEntity.isProtectedByEmpScreen(sl, ent.getX(), ent.getY(), ent.getZ())) {
                event.setCanceled(true);
                return;
            }
            if (!FieldGeneratorBlockEntity.isMagicAoeEntity(ent)) return;
            if (EmbassyWorldGenSC.isInsideEmbassyCampus(sl, ent.blockPosition())
                    || FieldGeneratorBlockEntity.isMagicAoeBlocked(sl, ent)) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onEntityTeleport(EntityTeleportEvent event) {
            if (event instanceof EntityTeleportEvent.TeleportCommand
                    || event instanceof EntityTeleportEvent.SpreadPlayersCommand) {
                return;
            }
            if (!(event.getEntity().level() instanceof ServerLevel sl)) return;
            boolean enderItem = event instanceof EntityTeleportEvent.EnderPearl
                    || event instanceof EntityTeleportEvent.ChorusFruit;
            if (FieldGeneratorBlockEntity.isTeleportBlocked(sl, event.getEntity(),
                    event.getTargetX(), event.getTargetY(), event.getTargetZ(), enderItem)) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onBlockBreak(BlockEvent.BreakEvent event) {
            if (event.getLevel() instanceof ServerLevel sl
                    && FieldGeneratorBlockEntity.isBlockChangeBlocked(sl, event.getPos(), event.getPlayer())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
            if (event.getLevel() instanceof ServerLevel sl
                    && FieldGeneratorBlockEntity.isBlockChangeBlocked(sl, event.getPos(), event.getEntity())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onFluidPlace(BlockEvent.FluidPlaceBlockEvent event) {
            if (event.getLevel() instanceof ServerLevel sl
                    && FieldGeneratorBlockEntity.isBlockChangeBlocked(sl, event.getPos(), null)) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onToolModify(BlockEvent.BlockToolModificationEvent event) {
            if (event.getLevel() instanceof ServerLevel sl
                    && FieldGeneratorBlockEntity.isBlockChangeBlocked(sl, event.getPos(), event.getPlayer())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
            if (!(event.getLevel() instanceof ServerLevel sl)) return;
            Player pl = event.getEntity();
            if (pl.isCreative()) return;
            // Allow owner/OP to open the generator itself, but block strangers from opening containers/machines in privateZone
            if (sl.getBlockState(event.getPos()).getBlock() instanceof BlockFieldGeneratorSC) return;
            if (FieldGeneratorBlockEntity.isPrivateInteractionBlocked(sl, event.getPos(), pl)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void onAttackEntity(AttackEntityEvent event) {
            if (!(event.getEntity().level() instanceof ServerLevel sl)) return;
            Player pl = event.getEntity();
            if (pl.isCreative()) return;
            Entity target = event.getTarget();
            if (target != null && !(target instanceof Enemy)
                    && FieldGeneratorBlockEntity.isPrivateInteractionBlocked(sl, target.blockPosition(), pl)) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent public static void onMobSpawnCheck(MobSpawnEvent.PositionCheck event) {
            if (event.getLevel() instanceof ServerLevel sl) {
                Entity ent = event.getEntity();
                boolean nuisance = FieldGeneratorBlockEntity.isFieldBlockedMob(ent)
                        || ent.getType().getCategory() == MobCategory.AMBIENT;
                if (nuisance && FieldGeneratorBlockEntity.isHostileSpawnBlocked(
                        sl, event.getX(), event.getY(), event.getZ())) {
                    event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
                }
            }
        }
    }

    public static class FieldGeneratorBlockEntity extends BlockEntityEnergyBase {
        public static final int MAX_NODES = 16, MAX_LINK_DISTANCE = 64, RAD_EU_PER_LEVEL = 300;
        public static final int MAX_TRUSTED = 16;
        public static final int OUTLINE_WITH_SHELL = 0, OUTLINE_ALWAYS = 1, OUTLINE_WRENCH = 2, OUTLINE_NEVER = 3;
        public static final int ANIM_PULSE = 0, ANIM_WAVES = 1, ANIM_STATIC = 2;
        public static final int MAGIC_OFF = 0, MAGIC_STRANGERS = 1, MAGIC_ALL = 2;
        public static final long MAGIC_UPKEEP_STRANGERS = 96L;
        public static final long MAGIC_UPKEEP_ALL = 224L;
        public static final long MAGIC_REFLECT_EU = 250L;
        public static final long MAX_EXPLOSION_EU = 2500L;
        public static final Set<String> MAGIC_MOD_NAMESPACES = Set.of(
                "ars_nouveau", "ars_elemental", "ars_creo", "ars_scalaes",
                "irons_spellbooks", "mahoutsukai", "malum", "eidolon",
                "evilcraft", "forbidden_arcanus", "naturesaura", "occultism",
                "primalmagick", "psi", "relics", "artifacts", "theurgy",
                "thaumon", "botania", "bloodmagic", "hexcasting", "mana-and-artifice"
        );
        public static final int[] PALETTE = {
                0x59E6FF, 0x6BFF9E, 0xFFB84D, 0xFF5C6C,
                0xC07CFF, 0xFFFFFF, 0xFF7AC6, 0x5C8CFF
        };
        private static final Map<ResourceKey<Level>, Set<BlockPos>> ACTIVE = new HashMap<>();
        private FieldMode fieldMode = FieldMode.UNION;
        private int range = 8, customHeight;
        private int ellipseRx = 0, ellipseRz = 0;
        private int offX, offY, offZ;
        private boolean showShell = true;
        private boolean showBeams = true;
        private boolean outlineDash = false;
        private int outlineMode = OUTLINE_WITH_SHELL;
        private int animMode = ANIM_PULSE;
        private int brightness = 100; // 25, 50, 75, 100
        private int colorShell = PALETTE[0];
        private int colorOutline = PALETTE[0];
        private boolean mobRepel = true, projectileDeflect = true;
        private boolean explosionShield = true, radiationShield = true;
        private boolean noSpawn = true, noEnder = true;
        private boolean healPlayers, wirelessCharge;
        private boolean privateZone, pushStrangers, empScreen;
        private int magicShieldMode = MAGIC_OFF;
        private String ownerName = "";
        private @Nullable UUID ownerId;
        private final List<String> trusted = new ArrayList<>();
        private final List<BlockPos> linkedNodes = new ArrayList<>();
        private @Nullable BlockPos masterPos;
        private boolean active;
        private long lastMaintenanceEu;
        private final ItemStackHandler batteryInventory = new ItemStackHandler(1) {
            @Override public int getSlotLimit(int slot) { return 1; }
            @Override public boolean isItemValid(int slot, ItemStack stack) {
                return stack.getItem() instanceof IEnergyItemSC;
            }
            @Override protected void onContentsChanged(int slot) { setChanged(); }
        };

        public FieldGeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state, Tier.HV, 4);
        }

        public ItemStackHandler getBatteryInventory() { return batteryInventory; }

        @Override public boolean isEnergySink(@Nullable Direction side) { return true; }
        @Override public boolean isEnergySource(@Nullable Direction side) { return false; }
        @Override public boolean canAcceptUpgrade(com.sc.machine.UpgradeType type) {
            return type == com.sc.machine.UpgradeType.ENERGY_STORAGE
                    || type == com.sc.machine.UpgradeType.TRANSFORMER
                    || type == com.sc.machine.UpgradeType.UNIVERSAL_TRANSFORMER
                    || type == com.sc.machine.UpgradeType.CHARGE_BOOSTER;
        }
        public long wirelessChargeRatePerTick() {
            int boosters = Math.min(com.sc.machine.UpgradeType.MAX_CHARGE_BOOSTERS,
                    upgradeCount(com.sc.machine.UpgradeType.CHARGE_BOOSTER));
            return 256L << boosters;
        }

        private static @Nullable FieldGeneratorBlockEntity at(Level l, BlockPos p) {
            return l.hasChunkAt(p) && l.getBlockEntity(p) instanceof FieldGeneratorBlockEntity g
                    && !g.isRemoved() ? g : null;
        }

        @Override public boolean canDismantle(@Nullable Player player) {
            return player == null || access(player);
        }

        public boolean access(@Nullable Player p) {
            if (p == null || ownerId == null || ownerId.equals(p.getUUID()) || p.hasPermissions(2)) return true;
            return isTrusted(p);
        }

        /**
         * Strict owner/trusted check for survival field mechanics (pushStrangers, privateZone, heal, charge,
         * projectile pass-through, anti-magic, ender pearl blocking). OP permission does NOT bypass this in survival!
         */
        public boolean isOwnerOrTrusted(@Nullable Player p) {
            if (p == null || p instanceof FakePlayer) return false;
            String name = p.getGameProfile().getName();
            if (ownerId == null) {
                return ownerName.isEmpty() || ownerName.equalsIgnoreCase(name);
            }
            if (ownerId.equals(p.getUUID())) return true;
            for (String t : trusted) {
                if (t.equalsIgnoreCase(name)) return true;
            }
            return false;
        }

        public boolean isTrusted(@Nullable Player p) {
            if (p == null) return false;
            if (ownerId != null && ownerId.equals(p.getUUID())) return true;
            String name = p.getGameProfile().getName();
            for (String t : trusted) {
                if (t.equalsIgnoreCase(name)) return true;
            }
            return false;
        }

        public List<String> getTrusted() { return List.copyOf(trusted); }

        public boolean addTrusted(String name) {
            if (name == null) return false;
            String clean = name.trim();
            if (clean.isEmpty() || clean.length() > 32 || trusted.size() >= MAX_TRUSTED) return false;
            for (String t : trusted) if (t.equalsIgnoreCase(clean)) return false;
            trusted.add(clean);
            markDirtyAndSync();
            return true;
        }

        public boolean removeTrusted(String name) {
            if (name == null) return false;
            boolean ok = trusted.removeIf(t -> t.equalsIgnoreCase(name.trim()));
            if (ok) markDirtyAndSync();
            return ok;
        }

        public List<BlockPos> getActiveClusterNodes() {
            List<BlockPos> nodes = new ArrayList<>();
            nodes.add(worldPosition);
            if (level != null) for (BlockPos p : linkedNodes) {
                var g = at(level, p);
                if (g != null && worldPosition.equals(g.masterPos) && g.isEffectivePowerOn())
                    nodes.add(p);
            }
            return nodes;
        }

        public List<BlockPos> getShiftedNodes(List<BlockPos> nodes) {
            if (offX == 0 && offY == 0 && offZ == 0) return nodes;
            List<BlockPos> shifted = new ArrayList<>(nodes.size());
            for (BlockPos p : nodes) shifted.add(p.offset(offX, offY, offZ));
            return shifted;
        }

        private long maintenance(int count) {
            long base = (long) Math.ceil((double) range * FieldShapeSC.heightOf(range, customHeight)
                    * count * fieldMode.costMultiplier());
            long extra = 0;
            if (healPlayers) extra += 12;
            if (wirelessCharge) extra += 16;
            if (empScreen) extra += 10;
            if (magicShieldMode == MAGIC_STRANGERS) extra += MAGIC_UPKEEP_STRANGERS;
            else if (magicShieldMode == MAGIC_ALL) extra += MAGIC_UPKEEP_ALL;
            return base + extra;
        }

        public long getMaintenanceEuPerTick() { return maintenance(getActiveClusterNodes().size()); }
        public long getLastMaintenanceEu() { return lastMaintenanceEu; }
        public boolean isFieldActive() {
            return level != null && (level.isClientSide ? getBlockState().getValue(LIT)
                    : active && masterPos == null && isEffectivePowerOn());
        }

        private boolean contains(List<BlockPos> nodes, double x, double y, double z) {
            return FieldShapeSC.contains(fieldMode, getShiftedNodes(nodes),
                    getHorizontalRadiusX(), getHorizontalRadiusZ(), customHeight,
                    level.getMinBuildHeight(), level.getMaxBuildHeight(), x, y, z);
        }

        public boolean containsPoint(double x, double y, double z) {
            return isFieldActive() && contains(getActiveClusterNodes(), x, y, z);
        }

        private boolean pay(List<BlockPos> nodes, long cost) {
            if (cost < 0) return false;
            long left = cost;
            for (BlockPos p : nodes) {
                var g = at(level, p);
                if (g != null) left -= Math.min(left, g.energyStored);
            }
            if (left > 0) return false;
            for (BlockPos p : nodes) {
                var g = at(level, p);
                if (g != null) cost -= g.consumeEnergyInternal(cost);
                if (cost == 0) return true;
            }
            return cost == 0;
        }

        private void activate(boolean on) {
            active = on;
            if (!(level instanceof ServerLevel sl)) return;
            if (on) ACTIVE.computeIfAbsent(sl.dimension(), k -> new HashSet<>()).add(worldPosition);
            else {
                var set = ACTIVE.get(sl.dimension());
                if (set != null && set.remove(worldPosition) && set.isEmpty()) ACTIVE.remove(sl.dimension());
            }
        }

        @Override public void setRemoved() { activate(false); super.setRemoved(); }
        @Override public void onChunkUnloaded() { activate(false); super.onChunkUnloaded(); }

        public static boolean isBlockProtectedFromExplosion(Level l, BlockPos p, long euCost) {
            if (!(l instanceof ServerLevel) || euCost < 0) return false;
            if (com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity
                    .isInsideAnyDome(l, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)) return true;
            for (BlockPos pos : ACTIVE.getOrDefault(l.dimension(), Set.of())) {
                var g = at(l, pos);
                if (g != null && g.explosionShield && g.containsPoint(
                        p.getX() + .5, p.getY() + .5, p.getZ() + .5)
                        && g.pay(g.getActiveClusterNodes(), euCost)) return true;
            }
            return false;
        }

        public static boolean cancelExplosionStartIfProtected(ServerLevel sl, Vec3 center) {
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g != null && g.explosionShield && g.containsPoint(center.x, center.y, center.z)) {
                    g.pay(g.getActiveClusterNodes(), 400L);
                    return true;
                }
            }
            return false;
        }

        public static boolean isBlockProtectedFromExplosionCapped(
                ServerLevel sl, BlockPos p, long perBlockEu, Map<BlockPos, Long> spentPerGen
        ) {
            if (com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity
                    .isInsideAnyDome(sl, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)) return true;
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null || !g.explosionShield) continue;
                if (!g.containsPoint(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)) continue;
                long already = spentPerGen.getOrDefault(pos, 0L);
                if (already >= MAX_EXPLOSION_EU) return true;
                long charge = Math.min(perBlockEu, MAX_EXPLOSION_EU - already);
                if (g.pay(g.getActiveClusterNodes(), charge)) {
                    spentPerGen.put(pos, already + charge);
                    return true;
                }
            }
            return false;
        }

        public static boolean isEntityProtectedFromExplosion(ServerLevel sl, Entity e) {
            if (com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity
                    .isInsideAnyDome(sl, e.getX(), e.getY(), e.getZ())) return true;
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g != null && g.explosionShield && g.containsPoint(e.getX(), e.getY(), e.getZ())) {
                    return true;
                }
            }
            return false;
        }

        // ---- Anti-Magic classification & deflection ----

        public static boolean isMagicNamespace(@Nullable String ns) {
            return ns != null && MAGIC_MOD_NAMESPACES.contains(ns);
        }

        public static boolean isMagicEntity(Entity e) {
            String ns = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace();
            if (isMagicNamespace(ns)) return true;
            return e instanceof AreaEffectCloud
                    || e instanceof EvokerFangs
                    || e instanceof LightningBolt
                    || e instanceof ThrownPotion
                    || e instanceof WitherSkull
                    || e instanceof DragonFireball
                    || e instanceof ShulkerBullet
                    || e instanceof Fireball
                    || e instanceof EyeOfEnder;
        }

        public static boolean isMagicProjectile(Entity e) {
            if (!(e instanceof Projectile)) return false;
            String ns = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace();
            if (isMagicNamespace(ns)) return true;
            return e instanceof ThrownPotion
                    || e instanceof WitherSkull
                    || e instanceof DragonFireball
                    || e instanceof ShulkerBullet
                    || e instanceof Fireball;
        }

        public static boolean isMagicAoeEntity(Entity e) {
            if (e instanceof Player || e instanceof LivingEntity || e instanceof ItemEntity || e instanceof Projectile) {
                return false;
            }
            String ns = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace();
            if (isMagicNamespace(ns)) return true;
            return e instanceof AreaEffectCloud || e instanceof EvokerFangs || e instanceof LightningBolt;
        }

        public static boolean isMagicDamage(DamageSource src) {
            if (src.is(DamageTypeTags.WITCH_RESISTANT_TO)) return true;
            var key = src.typeHolder().unwrapKey().orElse(null);
            if (key != null && isMagicNamespace(key.location().getNamespace())) return true;
            if (src.getDirectEntity() != null && isMagicEntity(src.getDirectEntity())) return true;
            String msg = src.getMsgId().toLowerCase(Locale.ROOT);
            return msg.contains("magic") || msg.contains("spell") || msg.contains("arcane")
                    || msg.contains("eldritch") || msg.contains("blood_magic") || msg.contains("holy")
                    || msg.contains("evocation") || msg.contains("mana");
        }

        private boolean shouldBlockMagicFrom(@Nullable Entity caster) {
            if (magicShieldMode == MAGIC_OFF) return false;
            if (magicShieldMode == MAGIC_ALL) return true;
            return !(caster instanceof Player pl && isOwnerOrTrusted(pl));
        }

        /**
         * Reflects a magic projectile directly back at its caster (or outward from field center if caster is absent).
         * Clears projectile owner so the reflected spell can strike the caster on return!
         */
        public static boolean reflectProjectileAtCaster(
                ServerLevel sl, Projectile proj, Vec3 fallbackCenter, @Nullable FieldGeneratorBlockEntity gen
        ) {
            long now = sl.getGameTime();
            long last = proj.getPersistentData().getLong("SCMagicReflectedTick");
            if (last > 0L && now - last < 10L) return false;
            proj.getPersistentData().putLong("SCMagicReflectedTick", now);

            Entity owner = proj.getOwner();
            Vec3 dir;
            if (owner != null && owner.isAlive() && owner.level() == sl) {
                dir = owner.getEyePosition().subtract(proj.position());
            } else {
                dir = proj.position().subtract(fallbackCenter);
            }
            if (dir.lengthSqr() < 1E-6) {
                Vec3 v = proj.getDeltaMovement();
                dir = v.lengthSqr() > 1E-6 ? v.scale(-1.0) : new Vec3(0, 0.3, 1);
            }
            dir = dir.normalize();
            double speed = Math.max(1.6D, proj.getDeltaMovement().length() * 1.15D);
            // Vanilla Projectile.setOwner(null) is a no-op! Replace Owner UUID with a fresh random UUID
            // so getOwner() becomes null and the reflected spell actually strikes its original caster.
            CompoundTag nbt = new CompoundTag();
            proj.saveWithoutId(nbt);
            nbt.putUUID("Owner", UUID.randomUUID());
            proj.load(nbt);
            proj.getPersistentData().putLong("SCMagicReflectedTick", now);
            proj.setDeltaMovement(dir.scale(speed));
            proj.setPos(proj.getX() + dir.x * 0.65, proj.getY() + dir.y * 0.65, proj.getZ() + dir.z * 0.65);
            double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
            proj.setYRot((float) (Math.atan2(dir.x, dir.z) * (180.0 / Math.PI)));
            proj.setXRot((float) (Math.atan2(dir.y, horiz) * (180.0 / Math.PI)));
            proj.hurtMarked = true;
            proj.hasImpulse = true;

            if (gen != null) {
                gen.pay(gen.getActiveClusterNodes(), MAGIC_REFLECT_EU);
            }
            sl.playSound(null, proj.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                    SoundSource.BLOCKS, 1.0F, 1.55F);
            return true;
        }

        public static boolean interceptMagicProjectile(ServerLevel sl, Projectile proj) {
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null || g.magicShieldMode == MAGIC_OFF) continue;
                if (!g.containsPoint(proj.getX(), proj.getY(), proj.getZ())) continue;
                if (!g.shouldBlockMagicFrom(proj.getOwner())) continue;
                reflectProjectileAtCaster(sl, proj, Vec3.atCenterOf(g.worldPosition), g);
                return true;
            }
            return false;
        }

        public static boolean isMagicDamageBlocked(ServerLevel sl, LivingEntity target, DamageSource src) {
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null || g.magicShieldMode == MAGIC_OFF) continue;
                if (!g.containsPoint(target.getX(), target.getY(), target.getZ())) continue;
                if (g.shouldBlockMagicFrom(src.getEntity())) return true;
            }
            return false;
        }

        public static boolean isHarmfulEffectBlocked(ServerLevel sl, LivingEntity target, @Nullable Entity source) {
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null || g.magicShieldMode == MAGIC_OFF) continue;
                if (!g.containsPoint(target.getX(), target.getY(), target.getZ())) continue;
                if (g.magicShieldMode == MAGIC_ALL) return true;
                if (target instanceof Player pl && g.isOwnerOrTrusted(pl)) return true;
                if (source != null && g.shouldBlockMagicFrom(source)) return true;
            }
            return false;
        }

        public static boolean isMagicAoeBlocked(ServerLevel sl, Entity e) {
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null || g.magicShieldMode == MAGIC_OFF) continue;
                if (!g.containsPoint(e.getX(), e.getY(), e.getZ())) continue;
                Entity owner = e instanceof TraceableEntity te ? te.getOwner() : null;
                if (g.shouldBlockMagicFrom(owner)) return true;
            }
            return false;
        }

        public static boolean isProtectedByEmpScreen(ServerLevel sl, double x, double y, double z) {
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g != null && g.empScreen && g.containsPoint(x, y, z)) return true;
            }
            return false;
        }

        public static boolean interceptPhysicalProjectile(ServerLevel sl, Projectile proj) {
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null || !g.projectileDeflect) continue;
                if (!g.containsPoint(proj.getX(), proj.getY(), proj.getZ())) continue;
                if (proj.getOwner() instanceof Player pl && g.isOwnerOrTrusted(pl)) continue;
                Vec3 center = Vec3.atCenterOf(g.worldPosition.offset(g.offX, g.offY, g.offZ));
                Vec3 out = proj.position().subtract(center);
                if (out.lengthSqr() < 1E-8) out = new Vec3(1, 0.2, 0);
                out = out.normalize();
                double speed = Math.max(1.5D, proj.getDeltaMovement().length());
                proj.setDeltaMovement(out.scale(speed));
                proj.setPos(proj.getX() + out.x * 0.5, proj.getY() + out.y * 0.5, proj.getZ() + out.z * 0.5);
                proj.hurtMarked = true;
                proj.hasImpulse = true;
                return true;
            }
            return false;
        }

        public static boolean isTeleportBlocked(ServerLevel sl, Entity e, double tx, double ty, double tz) {
            return isTeleportBlocked(sl, e, tx, ty, tz, false);
        }

        public static boolean isTeleportBlocked(ServerLevel sl, Entity e, double tx, double ty, double tz, boolean enderItem) {
            if (!(e instanceof Player)
                    && com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity
                            .isInsideAnyDome(sl, tx, ty, tz)) {
                return true;
            }
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null) continue;
                if (!g.containsPoint(tx, ty, tz)) continue;
                if (g.noEnder) {
                    if (!(e instanceof Player pl)) return true;
                    if (enderItem && !pl.isCreative() && !g.isOwnerOrTrusted(pl)) return true;
                }
                if (g.magicShieldMode == MAGIC_ALL) return true;
                if (g.magicShieldMode == MAGIC_STRANGERS) {
                    if (!(e instanceof Player pl && g.isOwnerOrTrusted(pl))) return true;
                }
                if (g.pushStrangers && e instanceof Player pl && !pl.isCreative() && !pl.isSpectator()
                        && !g.isOwnerOrTrusted(pl)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Technology-only gate for Space/Ground Bridges and Return Capsules.
         * Anti-magic (MAGIC_ALL / MAGIC_STRANGERS) and noEnder never lock owners/trusted players
         * out of their own base — only private stranger exclusion (pushStrangers) blocks untrusted
         * survival/adventure players, while hostile mobs remain blocked by mobRepel/noEnder.
         */
        public static boolean isBridgeTeleportBlocked(ServerLevel sl, Entity e, double tx, double ty, double tz) {
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null || !g.containsPoint(tx, ty, tz)) continue;
                if (e instanceof Player pl) {
                    if (g.pushStrangers && !pl.isCreative() && !pl.isSpectator()
                            && !g.isOwnerOrTrusted(pl)) {
                        return true;
                    }
                } else {
                    if (g.noEnder || (g.mobRepel && isFieldBlockedMob(e))) {
                        return true;
                    }
                }
            }
            return false;
        }

        public static boolean isBlockChangeBlocked(ServerLevel sl, BlockPos p, @Nullable Entity actor) {
            double x = p.getX() + 0.5, y = p.getY() + 0.5, z = p.getZ() + 0.5;
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null) continue;
                if (g.magicShieldMode == MAGIC_OFF && !g.privateZone) continue;
                if (!g.containsPoint(x, y, z)) continue;
                if (actor instanceof Player pl && !(pl instanceof FakePlayer)) {
                    if (pl.isCreative()) continue;
                    if (!g.isOwnerOrTrusted(pl)) return true;
                } else {
                    if (g.magicShieldMode > MAGIC_OFF || g.privateZone) return true;
                }
            }
            return false;
        }

        /** Returns true if {@code target} is blocked by an active field that does NOT contain {@code machinePos}. */
        public static boolean isBlockChangeBlockedByOtherField(ServerLevel sl, BlockPos machinePos, BlockPos target) {
            double mx = machinePos.getX() + 0.5, my = machinePos.getY() + 0.5, mz = machinePos.getZ() + 0.5;
            double tx = target.getX() + 0.5, ty = target.getY() + 0.5, tz = target.getZ() + 0.5;
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null) continue;
                if (g.magicShieldMode == MAGIC_OFF && !g.privateZone) continue;
                if (g.containsPoint(tx, ty, tz) && !g.containsPoint(mx, my, mz)) {
                    return true;
                }
            }
            return false;
        }

        public static boolean isPrivateInteractionBlocked(ServerLevel sl, BlockPos p, Player pl) {
            if (pl.isCreative()) return false;
            double x = p.getX() + 0.5, y = p.getY() + 0.5, z = p.getZ() + 0.5;
            for (BlockPos pos : ACTIVE.getOrDefault(sl.dimension(), Set.of())) {
                var g = at(sl, pos);
                if (g == null || !g.privateZone) continue;
                if (g.containsPoint(x, y, z) && !g.isOwnerOrTrusted(pl)) return true;
            }
            return false;
        }

        public static boolean isFieldBlockedMob(Entity e) {
            if (e instanceof Enemy || e.getType().getCategory() == MobCategory.MONSTER) return true;
            String path = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
            return path.contains("lost_soul");
        }

        public static boolean isHostileSpawnBlocked(Level l, double x, double y, double z) {
            if (!(l instanceof ServerLevel)) return false;
            if (com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity
                    .isInsideAnyDome(l, x, y, z)) return true;
            for (BlockPos pos : ACTIVE.getOrDefault(l.dimension(), Set.of())) {
                var g = at(l, pos);
                if (g != null && g.noSpawn && g.containsPoint(x, y, z)) return true;
            }
            return false;
        }

        public static float shieldPlayerRadiation(Player player, float incomingLevel) {
            Level l = player.level();
            if (!(l instanceof ServerLevel) || !Float.isFinite(incomingLevel) || incomingLevel <= 0)
                return 0;
            if (com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity
                    .isInsideAnyDome(l, player.getX(), player.getY(), player.getZ())) {
                return incomingLevel;
            }
            double remaining = incomingLevel, shielded = 0;
            for (BlockPos pos : ACTIVE.getOrDefault(l.dimension(), Set.of())) {
                var g = at(l, pos);
                if (g == null || !g.radiationShield || !g.containsPoint(
                        player.getX(), player.getY(), player.getZ())) continue;
                long needed = (long) Math.ceil(remaining * RAD_EU_PER_LEVEL);
                for (BlockPos node : g.getActiveClusterNodes()) {
                    var n = at(l, node);
                    if (n == null) continue;
                    long paid = n.consumeEnergyInternal(needed);
                    needed -= paid;
                    shielded += (double) paid / RAD_EU_PER_LEVEL;
                    if (needed == 0) return incomingLevel;
                }
                remaining = incomingLevel - shielded;
                if (remaining <= 0) return incomingLevel;
            }
            return (float) Math.min(incomingLevel, shielded);
        }

        public enum LinkResult { LINKED, SAME_NODE, SAME_CLUSTER, TOO_FAR, NODE_CAP, NO_ACCESS, INVALID }

        public static LinkResult linkNodes(Level l, BlockPos first, BlockPos second,
                                           @Nullable Player actor) {
            if (!(l instanceof ServerLevel)) return LinkResult.INVALID;
            if (first.equals(second)) return LinkResult.SAME_NODE;
            var a = at(l, first);
            var b = at(l, second);
            if (a == null || b == null) return LinkResult.INVALID;
            if (!a.access(actor) || !b.access(actor)) return LinkResult.NO_ACCESS;
            BlockPos rootA = a.masterPos == null ? first : a.masterPos;
            BlockPos rootB = b.masterPos == null ? second : b.masterPos;
            if (rootA.equals(rootB)) return LinkResult.SAME_CLUSTER;
            a = at(l, rootA);
            b = at(l, rootB);
            if (a == null || b == null || a.masterPos != null || b.masterPos != null)
                return LinkResult.INVALID;
            if (!a.access(actor) || !b.access(actor)) return LinkResult.NO_ACCESS;
            if (a.linkedNodes.size() + b.linkedNodes.size() + 2 > MAX_NODES)
                return LinkResult.NODE_CAP;
            List<BlockPos> moved = new ArrayList<>(b.linkedNodes);
            moved.add(rootB);
            for (BlockPos p : moved) {
                if (rootA.distSqr(p) > MAX_LINK_DISTANCE * MAX_LINK_DISTANCE)
                    return LinkResult.TOO_FAR;
                var n = at(l, p);
                if (n == null || (!p.equals(rootB) && !rootB.equals(n.masterPos)))
                    return LinkResult.INVALID;
                if (!n.access(actor)) return LinkResult.NO_ACCESS;
            }
            b.linkedNodes.clear();
            for (BlockPos p : moved) {
                var n = at(l, p);
                n.activate(false);
                n.masterPos = rootA.immutable();
                a.linkedNodes.add(p.immutable());
                n.markDirtyAndSync();
            }
            a.markDirtyAndSync();
            return LinkResult.LINKED;
        }

        private void dischargeBattery() {
            ItemStack stack = batteryInventory.getStackInSlot(0);
            if (stack.isEmpty() || !(stack.getItem() instanceof IEnergyItemSC battery)) return;
            long space = getMaxEnergyStored() - energyStored;
            if (space <= 0) return;
            Tier targetTier = inputTier();
            long got = battery.discharge(stack, Math.min(space, targetTier.getVoltage()), targetTier, false);
            if (got > 0) {
                addEnergyInternal(got);
                setChanged();
            }
        }

        public void serverTick() {
            if (!(level instanceof ServerLevel sl)) return;
            dischargeBattery();
            if (masterPos != null && sl.hasChunkAt(masterPos)) {
                var master = at(sl, masterPos);
                if (master == null || !master.linkedNodes.contains(worldPosition)) {
                    masterPos = null;
                    markDirtyAndSync();
                }
            }
            if (linkedNodes.removeIf(p -> {
                if (!sl.hasChunkAt(p)) return false;
                var n = at(sl, p);
                return n == null || !worldPosition.equals(n.masterPos);
            })) setChanged();

            List<BlockPos> nodes = getActiveClusterNodes();
            long maint = maintenance(nodes.size());
            boolean on = masterPos == null && isEffectivePowerOn() && pay(nodes, maint);
            lastMaintenanceEu = on ? maint : 0L;
            activate(on);
            BlockState state = getBlockState();
            if (state.getValue(LIT) != on) sl.setBlock(worldPosition, state.setValue(LIT, on), 3);
            if (!on) return;

            List<BlockPos> shifted = getShiftedNodes(nodes);
            int rx = getHorizontalRadiusX();
            int rz = getHorizontalRadiusZ();
            // TPS safeguard: monolithic elliptical domes (>64 r) scan entities 5x/sec instead of every tick
            if (Math.max(rx, rz) > FieldShapeSC.MAX_RANGE && (sl.getGameTime() & 3L) != 0L) {
                return;
            }
            AABB box = FieldShapeSC.bounds(fieldMode, shifted, rx, rz, customHeight,
                    sl.getMinBuildHeight(), sl.getMaxBuildHeight());

            boolean needMagic = magicShieldMode > MAGIC_OFF;
            boolean needRepel = mobRepel || projectileDeflect;
            boolean needPlayer = healPlayers || wirelessCharge || pushStrangers;

            if (needMagic || needRepel || needPlayer) {
                for (Entity e : sl.getEntities((Entity) null, box, ent ->
                        (needMagic && (isMagicProjectile(ent) || isMagicAoeEntity(ent)))
                                || (needRepel && ((mobRepel && isFieldBlockedMob(ent)) || (projectileDeflect && ent instanceof Projectile)))
                                || (needPlayer && ent instanceof Player))) {
                    Vec3 point = e.position();
                    if (!contains(nodes, point.x, point.y, point.z)) continue;

                    if (needPlayer && e instanceof Player pl) {
                        boolean allowed = isOwnerOrTrusted(pl);
                        if (allowed) {
                            if (healPlayers && sl.getGameTime() % 20 == 0 && pl.getHealth() < pl.getMaxHealth()
                                    && pay(nodes, 80L)) {
                                pl.heal(1.0F);
                            }
                            if (wirelessCharge) {
                                long budget = wirelessChargeRatePerTick();
                                Tier chargeTier = inputTier();
                                for (int i = 0; i < pl.getInventory().getContainerSize() && budget > 0; i++) {
                                    ItemStack st = pl.getInventory().getItem(i);
                                    if (st.isEmpty()) continue;
                                    IEnergyItemSC eu = st.getCapability(SCCapabilities.EU_ITEM);
                                    if (eu == null && st.getItem() instanceof IEnergyItemSC direct) eu = direct;
                                    if (eu == null) continue;
                                    long need = eu.charge(st, budget, chargeTier, true);
                                    if (need > 0 && pay(nodes, need)) {
                                        eu.charge(st, need, chargeTier, false);
                                        budget -= need;
                                    }
                                }
                            }
                        } else if (pushStrangers && !pl.isCreative() && !pl.isSpectator()) {
                            Vec3 center = fieldMode.perNode()
                                    ? Vec3.atCenterOf(Collections.min(shifted,
                                    Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(point))))
                                    : box.getCenter();
                            Vec3 out = point.subtract(center);
                            out = new Vec3(out.x, 0, out.z);
                            if (out.lengthSqr() < 1E-6) out = new Vec3(1, 0, 0);
                            Vec3 dir = out.normalize();
                            pl.setDeltaMovement(dir.scale(1.15).add(0, 0.25, 0));
                            pl.hurtMarked = true;
                            pl.hasImpulse = true;
                            if (pl instanceof ServerPlayer sp && sl.getGameTime() % 20L == 0L) {
                                sp.displayClientMessage(Component.literal("Доступ в зону силового поля запрещён!")
                                        .withStyle(ChatFormatting.RED), true);
                                sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                                        SoundSource.BLOCKS, 0.8F, 1.4F);
                            }
                        }
                        continue;
                    }

                    boolean reflectedMagic = false;
                    if (needMagic) {
                        if (e instanceof Projectile proj && isMagicProjectile(proj)) {
                            if (shouldBlockMagicFrom(proj.getOwner())) {
                                Vec3 center = fieldMode.perNode()
                                        ? Vec3.atCenterOf(Collections.min(shifted,
                                        Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(point))))
                                        : box.getCenter();
                                reflectProjectileAtCaster(sl, proj, center, this);
                                reflectedMagic = true;
                            }
                        } else if (isMagicAoeEntity(e)) {
                            Entity owner = e instanceof TraceableEntity te ? te.getOwner() : null;
                            if (shouldBlockMagicFrom(owner)) {
                                e.discard();
                                continue;
                            }
                        }
                    }

                    if (needRepel && !reflectedMagic
                            && ((mobRepel && isFieldBlockedMob(e)) || (projectileDeflect && e instanceof Projectile))) {
                        if (e instanceof Projectile p) {
                            if (p.getOwner() instanceof Player pl && isOwnerOrTrusted(pl)) continue;
                            long refl = p.getPersistentData().getLong("SCMagicReflectedTick");
                            if (refl > 0L && sl.getGameTime() - refl < 12L) continue;
                        }
                        Vec3 center = fieldMode.perNode()
                                ? Vec3.atCenterOf(Collections.min(shifted,
                                Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(point))))
                                : box.getCenter();
                        Vec3 out = point.subtract(center);
                        if (isFieldBlockedMob(e) && e.onGround()) out = new Vec3(out.x, 0, out.z);
                        if (out.lengthSqr() < 1E-8) out = new Vec3(1, 0, 0);
                        out = out.normalize();
                        if (e instanceof Projectile)
                            e.setDeltaMovement(out.scale(Math.max(1.5, e.getDeltaMovement().length())));
                        else e.setDeltaMovement(out.scale(.75).add(0, .18, 0));
                        e.hurtMarked = true;
                        e.hasImpulse = true;
                    }
                }
            }
        }

        public FieldMode getFieldMode() { return fieldMode; }
        public void setFieldMode(FieldMode v) { fieldMode = Objects.requireNonNull(v); markDirtyAndSync(); }
        public int getRange() { return range; }
        public void setRange(int v) { range = FieldShapeSC.clampRange(v); markDirtyAndSync(); }
        public int getEllipseRx() { return ellipseRx; }
        public int getEllipseRz() { return ellipseRz; }
        public int getHorizontalRadiusX() { return ellipseRx > 0 ? ellipseRx : range; }
        public int getHorizontalRadiusZ() { return ellipseRz > 0 ? ellipseRz : range; }
        public void setEllipticalDome(int rx, int rz, int height) {
            fieldMode = FieldMode.DOME;
            range = FieldShapeSC.MAX_RANGE;
            ellipseRx = Math.clamp(rx, 0, FieldShapeSC.MAX_ELLIPSE_RADIUS);
            ellipseRz = Math.clamp(rz, 0, FieldShapeSC.MAX_ELLIPSE_RADIUS);
            customHeight = Math.clamp(height, 0, FieldShapeSC.MAX_ELLIPSE_HEIGHT);
            markDirtyAndSync();
        }
        public int getCustomHeight() { return customHeight; }
        public void setCustomHeight(int v) { customHeight = Math.clamp(v, 0, FieldShapeSC.MAX_ELLIPSE_HEIGHT); markDirtyAndSync(); }
        public int getOffX() { return offX; }
        public int getOffY() { return offY; }
        public int getOffZ() { return offZ; }
        public void adjustOffset(int dx, int dy, int dz) {
            offX = Math.clamp(offX + dx, -32, 32);
            offY = Math.clamp(offY + dy, -32, 32);
            offZ = Math.clamp(offZ + dz, -32, 32);
            markDirtyAndSync();
        }
        public void resetOffset() {
            offX = 0; offY = 0; offZ = 0;
            markDirtyAndSync();
        }
        public boolean isShowZone() { return showShell; }
        public void setShowZone(boolean v) { showShell = v; markDirtyAndSync(); }
        public boolean isShowShell() { return showShell; }
        public void setShowShell(boolean v) { showShell = v; markDirtyAndSync(); }
        public boolean isShowBeams() { return showBeams; }
        public void setShowBeams(boolean v) { showBeams = v; markDirtyAndSync(); }
        public boolean isOutlineDash() { return outlineDash; }
        public void setOutlineDash(boolean v) { outlineDash = v; markDirtyAndSync(); }
        public int getOutlineMode() { return outlineMode; }
        public void cycleOutlineMode() { outlineMode = (outlineMode + 1) % 4; markDirtyAndSync(); }
        public int getAnimMode() { return animMode; }
        public void cycleAnimMode() { animMode = (animMode + 1) % 3; markDirtyAndSync(); }
        public int getBrightness() { return brightness; }
        public void cycleBrightness() {
            brightness = brightness >= 100 ? 25 : brightness + 25;
            markDirtyAndSync();
        }
        public int getColorShell() { return colorShell; }
        public void cycleColorShell() { colorShell = nextPalette(colorShell); markDirtyAndSync(); }
        public int getColorOutline() { return colorOutline; }
        public void cycleColorOutline() { colorOutline = nextPalette(colorOutline); markDirtyAndSync(); }
        private static int nextPalette(int cur) {
            for (int i = 0; i < PALETTE.length; i++) {
                if (PALETTE[i] == cur) return PALETTE[(i + 1) % PALETTE.length];
            }
            return PALETTE[0];
        }
        public boolean isMobRepel() { return mobRepel; }
        public void setMobRepel(boolean v) { mobRepel = v; markDirtyAndSync(); }
        public boolean isProjectileDeflect() { return projectileDeflect; }
        public void setProjectileDeflect(boolean v) { projectileDeflect = v; markDirtyAndSync(); }
        public boolean isExplosionShield() { return explosionShield; }
        public void setExplosionShield(boolean v) { explosionShield = v; markDirtyAndSync(); }
        public boolean isRadiationShield() { return radiationShield; }
        public void setRadiationShield(boolean v) { radiationShield = v; markDirtyAndSync(); }
        public boolean isNoSpawn() { return noSpawn; }
        public void setNoSpawn(boolean v) { noSpawn = v; markDirtyAndSync(); }
        public boolean isNoEnder() { return noEnder; }
        public void setNoEnder(boolean v) { noEnder = v; markDirtyAndSync(); }
        public boolean isHealPlayers() { return healPlayers; }
        public void setHealPlayers(boolean v) { healPlayers = v; markDirtyAndSync(); }
        public boolean isWirelessCharge() { return wirelessCharge; }
        public void setWirelessCharge(boolean v) { wirelessCharge = v; markDirtyAndSync(); }
        public boolean isPrivateZone() { return privateZone; }
        public void setPrivateZone(boolean v) { privateZone = v; markDirtyAndSync(); }
        public boolean isPushStrangers() { return pushStrangers; }
        public void setPushStrangers(boolean v) { pushStrangers = v; markDirtyAndSync(); }
        public boolean isEmpScreen() { return empScreen; }
        public void setEmpScreen(boolean v) { empScreen = v; markDirtyAndSync(); }
        public int getMagicShieldMode() { return magicShieldMode; }
        public void setMagicShieldMode(int v) { magicShieldMode = Math.clamp(v, MAGIC_OFF, MAGIC_ALL); markDirtyAndSync(); }
        public void cycleMagicShieldMode() { magicShieldMode = (magicShieldMode + 1) % 3; markDirtyAndSync(); }
        public String getOwnerName() { return ownerName; }
        public @Nullable UUID getOwnerId() { return ownerId; }
        public void setPlacedOwnerForTest(@Nullable UUID id, String name) {
            this.ownerId = id;
            this.ownerName = name == null ? "" : name;
            markDirtyAndSync();
        }
        public @Nullable BlockPos getMasterPos() { return masterPos; }
        public List<BlockPos> getLinkedNodes() { return List.copyOf(linkedNodes); }

        @Override protected void writeSavedExtra(CompoundTag t) {
            t.putInt("FieldMode", fieldMode.ordinal());
            t.putInt("Range", range);
            t.putInt("EllipseRx", ellipseRx);
            t.putInt("EllipseRz", ellipseRz);
            t.putInt("Height", customHeight);
            t.putInt("OffX", offX);
            t.putInt("OffY", offY);
            t.putInt("OffZ", offZ);
            t.putBoolean("ShowZone", showShell);
            t.putBoolean("ShowShell", showShell);
            t.putBoolean("ShowBeams", showBeams);
            t.putBoolean("OutlineDash", outlineDash);
            t.putInt("OutlineMode", outlineMode);
            t.putInt("AnimMode", animMode);
            t.putInt("Brightness", brightness);
            t.putInt("ColorShell", colorShell);
            t.putInt("ColorOutline", colorOutline);
            t.putBoolean("MobRepel", mobRepel);
            t.putBoolean("ProjectileDeflect", projectileDeflect);
            t.putBoolean("ExplosionShield", explosionShield);
            t.putBoolean("RadiationShield", radiationShield);
            t.putBoolean("NoSpawn", noSpawn);
            t.putBoolean("NoEnder", noEnder);
            t.putBoolean("HealPlayers", healPlayers);
            t.putBoolean("WirelessCharge", wirelessCharge);
            t.putBoolean("PrivateZone", privateZone);
            t.putBoolean("PushStrangers", pushStrangers);
            t.putBoolean("EmpScreen", empScreen);
            t.putInt("MagicShieldMode", magicShieldMode);
        }

        @Override protected void readSavedExtra(CompoundTag t) {
            fieldMode = FieldMode.byOrdinal(t.getInt("FieldMode"));
            range = t.contains("Range") ? FieldShapeSC.clampRange(t.getInt("Range")) : 8;
            ellipseRx = Math.clamp(t.getInt("EllipseRx"), 0, FieldShapeSC.MAX_ELLIPSE_RADIUS);
            ellipseRz = Math.clamp(t.getInt("EllipseRz"), 0, FieldShapeSC.MAX_ELLIPSE_RADIUS);
            customHeight = Math.clamp(t.getInt("Height"), 0, FieldShapeSC.MAX_ELLIPSE_HEIGHT);
            offX = Math.clamp(t.getInt("OffX"), -32, 32);
            offY = Math.clamp(t.getInt("OffY"), -32, 32);
            offZ = Math.clamp(t.getInt("OffZ"), -32, 32);
            showShell = t.contains("ShowShell") ? t.getBoolean("ShowShell")
                    : (!t.contains("ShowZone") || t.getBoolean("ShowZone"));
            showBeams = !t.contains("ShowBeams") || t.getBoolean("ShowBeams");
            outlineDash = t.getBoolean("OutlineDash");
            outlineMode = t.contains("OutlineMode") ? Math.clamp(t.getInt("OutlineMode"), 0, 3) : OUTLINE_WITH_SHELL;
            animMode = t.contains("AnimMode") ? Math.clamp(t.getInt("AnimMode"), 0, 2) : ANIM_PULSE;
            brightness = t.contains("Brightness") ? Math.clamp(t.getInt("Brightness"), 25, 100) : 100;
            colorShell = t.contains("ColorShell") ? (t.getInt("ColorShell") & 0xFFFFFF) : PALETTE[0];
            colorOutline = t.contains("ColorOutline") ? (t.getInt("ColorOutline") & 0xFFFFFF) : PALETTE[0];
            mobRepel = !t.contains("MobRepel") || t.getBoolean("MobRepel");
            projectileDeflect = !t.contains("ProjectileDeflect") || t.getBoolean("ProjectileDeflect");
            explosionShield = !t.contains("ExplosionShield") || t.getBoolean("ExplosionShield");
            radiationShield = !t.contains("RadiationShield") || t.getBoolean("RadiationShield");
            noSpawn = !t.contains("NoSpawn") || t.getBoolean("NoSpawn");
            noEnder = !t.contains("NoEnder") || t.getBoolean("NoEnder");
            healPlayers = t.getBoolean("HealPlayers");
            wirelessCharge = t.getBoolean("WirelessCharge");
            privateZone = t.getBoolean("PrivateZone");
            pushStrangers = t.getBoolean("PushStrangers");
            empScreen = t.getBoolean("EmpScreen");
            magicShieldMode = Math.clamp(t.getInt("MagicShieldMode"), MAGIC_OFF, MAGIC_ALL);
        }

        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r);
            writeSavedExtra(t);
            t.put("Battery", batteryInventory.serializeNBT(r));
            if (ownerId != null) t.putUUID("OwnerId", ownerId);
            t.putString("OwnerName", ownerName);
            ListTag tl = new ListTag();
            for (String s : trusted) tl.add(StringTag.valueOf(s));
            t.put("Trusted", tl);
            if (masterPos != null) t.putLong("MasterPos", masterPos.asLong());
            t.putLongArray("LinkedNodes", linkedNodes.stream().mapToLong(BlockPos::asLong).toArray());
        }

        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r);
            readSavedExtra(t);
            if (t.contains("Battery")) BlockEntityEnergyBase.deserializeFixedInventory(batteryInventory, r, t.getCompound("Battery"));
            ownerId = t.hasUUID("OwnerId") ? t.getUUID("OwnerId") : null;
            ownerName = t.getString("OwnerName");
            trusted.clear();
            ListTag tl = t.getList("Trusted", Tag.TAG_STRING);
            for (int i = 0; i < Math.min(tl.size(), MAX_TRUSTED); i++) {
                String v = tl.getString(i).trim();
                if (!v.isEmpty()) trusted.add(v);
            }
            masterPos = t.contains("MasterPos") ? BlockPos.of(t.getLong("MasterPos")) : null;
            if (worldPosition.equals(masterPos)) masterPos = null;
            linkedNodes.clear();
            if (masterPos == null) Arrays.stream(t.getLongArray("LinkedNodes"))
                    .mapToObj(BlockPos::of).filter(p -> !p.equals(worldPosition)
                            && p.distSqr(worldPosition) <= MAX_LINK_DISTANCE * MAX_LINK_DISTANCE)
                    .distinct().limit(MAX_NODES - 1).forEach(linkedNodes::add);
        }
    }

    public static class ItemFieldLinkModule extends Item {
        public ItemFieldLinkModule(Properties props) { super(props.stacksTo(1)); }

        @Override public boolean isFoil(ItemStack stack) {
            return stack.has(SCDataComponents.LINK_TARGET.get()) || super.isFoil(stack);
        }

        @Override public net.minecraft.world.InteractionResultHolder<ItemStack> use(
                Level l, Player p, net.minecraft.world.InteractionHand hand) {
            ItemStack stack = p.getItemInHand(hand);
            if (!p.isShiftKeyDown()) return super.use(l, p, hand);
            if (!l.isClientSide) stack.remove(SCDataComponents.LINK_TARGET.get());
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(stack, l.isClientSide);
        }

        @Override public InteractionResult useOn(UseOnContext c) {
            Level l = c.getLevel();
            Player player = c.getPlayer();
            ItemStack stack = c.getItemInHand();
            BlockPos pos = c.getClickedPos();
            var key = SCDataComponents.LINK_TARGET.get();
            if (player == null) return InteractionResult.PASS;
            if (player.isShiftKeyDown()) {
                if (!l.isClientSide) stack.remove(key);
                return InteractionResult.sidedSuccess(l.isClientSide);
            }
            if (!(l.getBlockEntity(pos) instanceof FieldGeneratorBlockEntity g))
                return InteractionResult.PASS;
            if (l.isClientSide) return InteractionResult.SUCCESS;
            if (!g.access(player)) return InteractionResult.FAIL;
            var target = stack.get(key);
            if (target == null) {
                stack.set(key, new SCDataComponents.LinkTarget(GlobalPos.of(l.dimension(), pos),
                        pos.toShortString()));
                player.displayClientMessage(Component.literal("✓ " + pos.toShortString()), true);
            } else {
                var result = target.target().dimension().equals(l.dimension())
                        ? FieldGeneratorBlockEntity.linkNodes(l, target.target().pos(), pos, player)
                        : FieldGeneratorBlockEntity.LinkResult.INVALID;
                if (result == FieldGeneratorBlockEntity.LinkResult.LINKED) stack.remove(key);
                player.displayClientMessage(Component.literal(result.name()), true);
            }
            return InteractionResult.CONSUME;
        }
    }
}
