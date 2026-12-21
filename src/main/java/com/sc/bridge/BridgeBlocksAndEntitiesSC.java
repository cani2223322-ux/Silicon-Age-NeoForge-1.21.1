package com.sc.bridge;

import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.component.SCDataComponents;
import com.sc.energy.Tier;
import com.sc.init.SCContent8;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;
import static com.sc.bridge.BridgeCoreSC.*;

public final class BridgeBlocksAndEntitiesSC {
    private BridgeBlocksAndEntitiesSC() {}
    public enum BridgePartKind {
        ENERGY_PORT, GAS_PORT, CAPACITOR, FOCUSER, COOLER, MASS_COMPENSATOR,
        NAV_COMPUTER, PORTAL_SHIELD, DIM_ANCHOR, RECEIVER_BEACON
    }

    public static class BlockBridgePartSC extends Block implements EntityBlock {
        private final BridgePartKind kind;
        public BlockBridgePartSC(BridgePartKind kind, Properties props) { super(props); this.kind = kind; }
        public BridgePartKind getKind() { return kind; }
        @Override public @Nullable BlockEntity newBlockEntity(BlockPos p, BlockState s) {
            return switch (kind) {
                case ENERGY_PORT -> new BridgeEnergyPortBlockEntity(p, s);
                case GAS_PORT -> new BridgeGasPortBlockEntity(p, s);
                default -> null;
            };
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l,
                BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
            if (kind == BridgePartKind.GAS_PORT && l.getBlockEntity(p) instanceof BridgeGasPortBlockEntity port) {
                IFluidHandler h = port.getFluidCapability();
                if (h != null && FluidUtil.interactWithFluidHandler(player, hand, h))
                    return ItemInteractionResult.sidedSuccess(l.isClientSide);
            }
            return super.useItemOn(stack, s, l, p, player, hand, hit);
        }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p,
                Player player, BlockHitResult hit) {
            if (player.isShiftKeyDown()) return InteractionResult.PASS;
            BridgeControllerBlockEntity ctrl = findFormedBridgeContaining(l, p);
            if (ctrl == null) return InteractionResult.PASS;
            if (l.isClientSide) return InteractionResult.SUCCESS;
            if (player instanceof ServerPlayer sp) {
                sp.openMenu(new SimpleMenuProvider((id, inv, pl) ->
                        new BridgeItemsAndMenuSC.BridgeControllerMenu(id, inv, ctrl),
                        ctrl.getBlockState().getBlock().getName()), ctrl.getBlockPos());
                return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        }
    }

    public static class BlockBridgeVortexSC extends Block {
        public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
        public static final BooleanProperty SPACE = BooleanProperty.create("space");
        private static final VoxelShape X = Block.box(0, 0, 6, 16, 16, 10), Z = Block.box(6, 0, 0, 10, 16, 16);
        public BlockBridgeVortexSC(Properties props) {
            super(props);
            registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.X).setValue(SPACE, false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(AXIS, SPACE); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            return s.getValue(AXIS) == Direction.Axis.X ? X : Z;
        }
        @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moving) {
            if (!l.isClientSide) l.scheduleTick(p, this, 20);
        }
        private static @Nullable BridgeControllerBlockEntity owner(ServerLevel l, BlockPos p) {
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-4, -7, -4), p.offset(4, 0, 4))) {
                if (!l.hasChunkAt(q)) return null;
                if (l.getBlockEntity(q) instanceof BridgeControllerBlockEntity c && c.isVortexOpen()) {
                    if (c.getLastScan() == null) c.rescan(l);
                    if (c.ownsVortexCell(p)) return c;
                }
            }
            return null;
        }
        @Override protected void tick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) {
            boolean allLoaded = true;
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-4, -7, -4), p.offset(4, 0, 4)))
                if (!l.hasChunkAt(q)) { allLoaded = false; break; }
            if (allLoaded && owner(l, p) == null) l.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            else l.scheduleTick(p, this, 20);
        }
        @Override protected void entityInside(BlockState s, Level l, BlockPos p, Entity e) {
            if (l instanceof ServerLevel sl && e.getPersistentData().getLong("scBridgeCd") <= sl.getGameTime()) {
                var c = owner(sl, p);
                if (c != null) c.onEntityEnterVortex(sl, e);
            }
        }
    }

    public static class BlockBridgeControllerSC extends Block implements EntityBlock {
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
        public BlockBridgeControllerSC(Properties props) {
            super(props);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(ACTIVE, false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, ACTIVE); }
        @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
        @Override protected BlockState mirror(BlockState s, Mirror m) { return rotate(s, m.getRotation(s.getValue(FACING))); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
        }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new BridgeControllerBlockEntity(p, s); }
        @Override @SuppressWarnings("unchecked")
        public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
            if (l.isClientSide || t != SCContent8.BRIDGE_CONTROLLER_BE.get()) return null;
            return (BlockEntityTicker<T>) (BlockEntityTicker<BridgeControllerBlockEntity>) BridgeControllerBlockEntity::serverTick;
        }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer sp && l.getBlockEntity(p) instanceof BridgeControllerBlockEntity c)
                sp.openMenu(new SimpleMenuProvider((id, inv, pl) ->
                        new BridgeItemsAndMenuSC.BridgeControllerMenu(id, inv, c), getName()), p);
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moving) {
            if (!s.is(next.getBlock()) && !l.isClientSide && l.getBlockEntity(p) instanceof BridgeControllerBlockEntity c) {
                c.closeBridge(false); c.dropLooseWorkingInventory(l, p);
            }
            super.onRemove(s, l, p, next, moving);
        }
    }

    public static class BridgeEnergyPortBlockEntity extends BlockEntityEnergyBase {
        public BridgeEnergyPortBlockEntity(BlockPos p, BlockState s) {
            super(SCContent8.BRIDGE_ENERGY_PORT_BE.get(), p, s, Tier.SV, 0);
            this.powerOn = true;
        }
        @Override public boolean isEnergySink(@Nullable Direction d) { return true; }
        @Override public boolean isEnergySource(@Nullable Direction d) { return false; }
        @Override public boolean acceptsAnyVoltage() { return true; }
        @Override public long getMaxEnergyStored() { return 20_000_000L; }
        public long drainForController(long max) { return consumeEnergyInternal(Math.max(0L, max)); }
    }

    public static class BridgeGasPortBlockEntity extends BlockEntity {
        private @Nullable BlockPos controllerPos;
        public BridgeGasPortBlockEntity(BlockPos p, BlockState s) { super(SCContent8.BRIDGE_GAS_PORT_BE.get(), p, s); }
        public void bind(@Nullable BlockPos p) {
            if (Objects.equals(p, controllerPos)) return;
            controllerPos = p == null ? null : p.immutable(); setChanged();
            if (level != null) {
                level.invalidateCapabilities(worldPosition);
                if (!level.isClientSide) {
                    BlockState st = getBlockState();
                    level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_ALL);
                }
            }
        }
        private @Nullable BridgeControllerBlockEntity resolve() {
            return level != null && controllerPos != null && level.hasChunkAt(controllerPos)
                    && level.getBlockEntity(controllerPos) instanceof BridgeControllerBlockEntity c
                    && !c.isRemoved() ? c : null;
        }
        private final IFluidHandler proxy = new IFluidHandler() {
            public int getTanks() { var c = resolve(); return c == null ? 0 : c.getFluidHandler().getTanks(); }
            public FluidStack getFluidInTank(int i) { var c = resolve(); return c == null ? FluidStack.EMPTY : c.getFluidHandler().getFluidInTank(i); }
            public int getTankCapacity(int i) { var c = resolve(); return c == null ? 0 : c.getFluidHandler().getTankCapacity(i); }
            public boolean isFluidValid(int i, FluidStack f) { var c = resolve(); return c != null && c.getFluidHandler().isFluidValid(i, f); }
            public int fill(FluidStack f, FluidAction a) { var c = resolve(); return c == null ? 0 : c.getFluidHandler().fill(f, a); }
            public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.EMPTY; }
            public FluidStack drain(int n, FluidAction a) { return FluidStack.EMPTY; }
        };
        public @Nullable IFluidHandler getFluidCapability() {
            return resolve() != null ? proxy : null;
        }
        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r); if (controllerPos != null) t.putLong("ControllerPos", controllerPos.asLong());
        }
        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r); controllerPos = t.contains("ControllerPos") ? BlockPos.of(t.getLong("ControllerPos")) : null;
            if (level != null && level.isClientSide) level.invalidateCapabilities(worldPosition);
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
        @Override public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }

    public static @Nullable BridgeControllerBlockEntity findFormedBridgeContaining(Level level, BlockPos pos) {
        if (level == null) return null;
        for (int dy = -8; dy <= 1; dy++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dx = -4; dx <= 4; dx++) {
                    BlockPos c = pos.offset(dx, dy, dz);
                    if (!level.hasChunkAt(c)) continue;
                    if (level.getBlockEntity(c) instanceof BridgeControllerBlockEntity ctl && ctl.containsBlock(pos)) {
                        return ctl;
                    }
                }
            }
        }
        return null;
    }

    public static class BridgeControllerBlockEntity extends BlockEntityEnergyBase {
        private static volatile java.util.function.BiConsumer<BridgeControllerBlockEntity, Boolean>
                clientMultiblockHook = (b, r) -> {};

        public static void setClientMultiblockHook(
                java.util.function.BiConsumer<BridgeControllerBlockEntity, Boolean> hook
        ) {
            clientMultiblockHook = hook != null ? hook : (b, r) -> {};
        }

        private final int[] gases = new int[6];
        private int boundGasPorts = 1, boundCapacitors, remainingLife, coolTicks, shortageTicks;
        private long calibratedSig, holdEu;
        private boolean vortexOpen;
        private @Nullable ScanResult lastScan;
        // Client-synced structure snapshot (for Sodium-safe CTM, 3D vortex renderer & right-click GUI)
        private boolean clientValid;
        private int clientKind, clientRingSize = GROUND_RING, clientStabilisers;
        private Direction.Axis clientAxis = Direction.Axis.X;
        private boolean clientHasNav, clientHasMass, clientHasCooler, clientHasShield;
        private String clientProblem = "";
        private @Nullable GlobalPos customTarget, openedTarget;
        private String targetLabel = "";
        private final ItemStackHandler items = new ItemStackHandler(2) {
            @Override protected void onContentsChanged(int slot) { markDirtyAndSync(); }
            @Override public boolean isItemValid(int slot, ItemStack s) {
                return slot == 1 || s.is(SCContent8.COORDINATOR.get()) || s.has(SCDataComponents.LINK_TARGET.get());
            }
        };
        public BridgeControllerBlockEntity(BlockPos p, BlockState s) { super(SCContent8.BRIDGE_CONTROLLER_BE.get(), p, s, Tier.SV, 4); }
        @Override public boolean isEnergySink(@Nullable Direction d) { return false; }
        @Override public boolean isEnergySource(@Nullable Direction d) { return false; }
        @Override public long getMaxEnergyStored() { return 500_000_000L + CAPACITOR_EU * boundCapacitors; }
        public ItemStackHandler getItemInventory() { return items; }
        public boolean isVortexOpen() { return vortexOpen; }
        public int getRemainingLifeTicks() { return remainingLife; }
        public int getCoolingTicks() { return coolTicks; }
        public String getTargetLabel() { return targetLabel; }
        public @Nullable ScanResult getLastScan() { return lastScan; }
        public boolean isClientValid() { return lastScan != null ? lastScan.valid() : clientValid; }
        public int getSyncedKind() { return lastScan != null ? lastScan.kind() : clientKind; }
        public int getSyncedRingSize() { return lastScan != null ? lastScan.ringSize() : clientRingSize; }
        public Direction.Axis getSyncedAxis() { return lastScan != null ? lastScan.ringAxis() : clientAxis; }
        public int getBoundCapacitors() { return boundCapacitors; }
        public int getBoundGasPorts() { return boundGasPorts; }
        public int getSyncedStabilisers() { return lastScan != null ? lastScan.stabiliserCount() : clientStabilisers; }
        public boolean hasNav() { return lastScan != null ? lastScan.hasNav() : clientHasNav; }
        public boolean hasMass() { return lastScan != null ? lastScan.hasMass() : clientHasMass; }
        public boolean hasCooler() { return lastScan != null ? lastScan.hasCooler() : clientHasCooler; }
        public boolean hasShield() { return lastScan != null ? lastScan.hasShield() : clientHasShield; }
        public String getProblemKey() { return lastScan != null ? lastScan.problemKey() : clientProblem; }

        public boolean containsBlock(BlockPos pos) {
            if (!isClientValid()) return false;
            int n = getSyncedRingSize();
            int r = n / 2;
            Direction.Axis ax = getSyncedAxis();
            int dx = pos.getX() - worldPosition.getX();
            int dy = pos.getY() - worldPosition.getY();
            int dz = pos.getZ() - worldPosition.getZ();
            int u = ax == Direction.Axis.X ? dx : dz;
            int d = ax == Direction.Axis.X ? dz : dx;
            if (dy == 0 && Math.abs(u) <= r + 1 && Math.abs(d) <= 1) return true;
            if (dy >= 1 && dy <= n && Math.abs(u) <= r && d == 0) {
                return dy == 1 || dy == n || Math.abs(u) == r;
            }
            if (getSyncedKind() == SPACE && d == 0 && Math.abs(u) == r + 1 && (dy == 0 || dy == n + 1)) {
                return true;
            }
            return false;
        }

        public boolean clearGas(int idx) {
            if (idx < 0 || idx >= 6 || gases[idx] <= 0) return false;
            gases[idx] = 0;
            markDirtyAndSync();
            return true;
        }

        private static final List<ResourceKey<Level>> TARGET_DIMS = List.of(
                Level.OVERWORLD,
                Level.NETHER,
                Level.END,
                ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("siliconage", "substrate"))
        );

        public static int dimIndexOf(@Nullable ResourceKey<Level> dim) {
            if (dim == null) return 0;
            for (int i = 0; i < TARGET_DIMS.size(); i++) {
                if (TARGET_DIMS.get(i).equals(dim)) return i;
            }
            return 0;
        }

        public boolean cycleTargetDimension() {
            if (!(level instanceof ServerLevel sl)) return false;
            GlobalPos cur = customTarget != null ? customTarget
                    : GlobalPos.of(sl.dimension(), worldPosition.offset(0, 2, 16));
            int curIdx = dimIndexOf(cur.dimension());
            int kind = getSyncedKind();
            if (kind != SPACE) {
                customTarget = GlobalPos.of(sl.dimension(), cur.pos());
                markDirtyAndSync();
                return true;
            }
            for (int step = 1; step <= TARGET_DIMS.size(); step++) {
                ResourceKey<Level> nextDim = TARGET_DIMS.get((curIdx + step) % TARGET_DIMS.size());
                if (sl.getServer().getLevel(nextDim) != null) {
                    customTarget = GlobalPos.of(nextDim, cur.pos());
                    markDirtyAndSync();
                    return true;
                }
            }
            return false;
        }

        public boolean adjustTargetCoord(int axis, int delta) {
            if (!(level instanceof ServerLevel sl)) return false;
            GlobalPos cur = customTarget != null ? customTarget
                    : GlobalPos.of(sl.dimension(), worldPosition.offset(0, 2, 0));
            BlockPos p = cur.pos();
            int nx = axis == 0 ? p.getX() + delta : p.getX();
            int ny = axis == 1 ? Math.clamp(p.getY() + delta, -60, 310) : p.getY();
            int nz = axis == 2 ? p.getZ() + delta : p.getZ();
            customTarget = GlobalPos.of(cur.dimension(), new BlockPos(nx, ny, nz));
            markDirtyAndSync();
            return true;
        }

        public boolean setTargetToSelf() {
            if (!(level instanceof ServerLevel sl)) return false;
            customTarget = GlobalPos.of(sl.dimension(), worldPosition.above(2));
            targetLabel = "Мост";
            markDirtyAndSync();
            return true;
        }

        public long estimateJumpEuCost() {
            if (!(level instanceof ServerLevel sl)) return getSyncedKind() == SPACE ? 100_000_000L : 20_000_000L;
            GlobalPos t = getEffectiveTarget();
            if (t == null) return getSyncedKind() == SPACE ? 100_000_000L : 20_000_000L;
            ServerLevel dest = sl.getServer().getLevel(t.dimension());
            if (dest == null) dest = sl;
            return computeCost(sl, worldPosition, getSyncedKind(), getSyncedStabilisers(), dest, t.pos()).eu();
        }
        private static int index(String name) { return BRIDGE_GASES.indexOf(name); }
        private static Fluid fluid(int i) {
            return BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath(SCContent8.BRIDGE_CONTROLLER.getId().getNamespace(), BRIDGE_GASES.get(i)));
        }
        public int getGasAmount(String name) { int i = index(name); return i < 0 ? 0 : gases[i]; }
        public int fillGas(String name, int amount, boolean simulate) {
            int i = index(name); if (i < 0 || amount <= 0) return 0;
            int n = Math.min(amount, Math.max(0, tankCapacity(i, boundGasPorts) - gases[i]));
            if (!simulate && n > 0) { gases[i] += n; markDirtyAndSync(); }
            return n;
        }
        private final IFluidHandler handler = new IFluidHandler() {
            public int getTanks() { return 6; }
            public int getTankCapacity(int i) { return tankCapacity(i, boundGasPorts); }
            public FluidStack getFluidInTank(int i) {
                return gases[i] <= 0 || fluid(i) == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(fluid(i), gases[i]);
            }
            public boolean isFluidValid(int i, FluidStack f) { return !f.isEmpty() && f.getFluid() == fluid(i); }
            public int fill(FluidStack f, FluidAction a) {
                for (int i = 0; i < 6; i++) if (isFluidValid(i, f)) return fillGas(BRIDGE_GASES.get(i), f.getAmount(), a.simulate());
                return 0;
            }
            public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.EMPTY; }
            public FluidStack drain(int n, FluidAction a) { return FluidStack.EMPTY; }
        };
        public IFluidHandler getFluidHandler() { return handler; }
        public void setCustomTarget(@Nullable GlobalPos p, String label) {
            customTarget = p; targetLabel = Objects.requireNonNullElse(label, ""); markDirtyAndSync();
        }
        public @Nullable GlobalPos getEffectiveTarget() {
            var link = items.getStackInSlot(0).get(SCDataComponents.LINK_TARGET.get());
            return link != null ? link.target() : customTarget;
        }
        public void rescan(ServerLevel sl) {
            ScanResult scan = BridgeCoreSC.scan(sl, worldPosition);
            if (vortexOpen && (!scan.valid() || scan.signature() != calibratedSig)) closeBridge(true);
            if (lastScan != null) for (BlockPos p : lastScan.gasPorts())
                if (!scan.gasPorts().contains(p) && sl.hasChunkAt(p) && sl.getBlockEntity(p) instanceof BridgeGasPortBlockEntity g
                        && worldPosition.equals(g.controllerPos)) g.bind(null);
            boolean prevValid = clientValid;
            int prevSize = clientRingSize;
            Direction.Axis prevAxis = clientAxis;
            lastScan = scan; boundCapacitors = scan.capacitorCount(); boundGasPorts = Math.max(1, scan.gasPorts().size());
            clientValid = scan.valid(); clientKind = scan.kind(); clientRingSize = scan.ringSize();
            clientAxis = scan.ringAxis(); clientStabilisers = scan.stabiliserCount();
            clientHasNav = scan.hasNav(); clientHasMass = scan.hasMass();
            clientHasCooler = scan.hasCooler(); clientHasShield = scan.hasShield();
            clientProblem = scan.problemKey();
            energyStored = Math.min(energyStored, getMaxEnergyStored());
            for (int i = 0; i < 6; i++) gases[i] = Math.min(gases[i], tankCapacity(i, boundGasPorts));
            for (BlockPos p : scan.gasPorts()) if (sl.getBlockEntity(p) instanceof BridgeGasPortBlockEntity g) g.bind(worldPosition);
            syncRingCoilsLit(sl, scan);
            if (prevValid != clientValid || prevSize != clientRingSize || prevAxis != clientAxis) {
                markDirtyAndSync();
            } else {
                setChanged();
            }
        }

        private void syncRingCoilsLit(ServerLevel sl, ScanResult scan) {
            int n = scan.ringSize();
            int r = n / 2;
            Direction.Axis ax = scan.ringAxis();
            boolean lit = vortexOpen && scan.valid();
            for (int v = 1; v <= n; v++) {
                for (int u = -r; u <= r; u++) {
                    if (v != 1 && v != n && Math.abs(u) != r) continue;
                    BlockPos cp = ax == Direction.Axis.X ? worldPosition.offset(u, v, 0) : worldPosition.offset(0, v, u);
                    if (!sl.hasChunkAt(cp)) continue;
                    BlockState cs = sl.getBlockState(cp);
                    if (cs.is(com.sc.init.SCContent5.GRAVITY_COIL.get())
                            && cs.hasProperty(com.sc.block.BlockReactorPartSC.LIT)
                            && cs.getValue(com.sc.block.BlockReactorPartSC.LIT) != lit) {
                        sl.setBlock(cp, cs.setValue(com.sc.block.BlockReactorPartSC.LIT, lit), 3);
                    }
                }
            }
        }
        public boolean isCalibrated() { return lastScan != null && lastScan.valid() && calibratedSig == lastScan.signature(); }
        public boolean calibrate() {
            if (!(level instanceof ServerLevel sl)) return false;
            rescan(sl);
            if (!lastScan.valid() || isCalibrated() || energyStored < CALIB_EU || getGasAmount("krypton") < CALIB_KR) return false;
            energyStored -= CALIB_EU; gases[index("krypton")] -= CALIB_KR;
            calibratedSig = lastScan.signature(); markDirtyAndSync(); return true;
        }
        private void active(boolean value) {
            if (!(level instanceof ServerLevel sl)) return;
            BlockState s = sl.getBlockState(worldPosition);
            if (s.is(getBlockState().getBlock()) && s.hasProperty(BlockBridgeControllerSC.ACTIVE))
                sl.setBlockAndUpdate(worldPosition, s.setValue(BlockBridgeControllerSC.ACTIVE, value));
        }
        public boolean openBridge() {
            if (!(level instanceof ServerLevel sl)) return false;
            rescan(sl); if (vortexOpen || coolTicks > 0 || !isCalibrated()) return false;
            GlobalPos t = getEffectiveTarget();
            if (t == null || lastScan.kind() == GROUND && !t.dimension().equals(sl.dimension())) return false;
            ServerLevel dest = sl.getServer().getLevel(t.dimension()); if (dest == null) return false;
            OpeningCost c = computeCost(sl, worldPosition, lastScan.kind(), lastScan.stabiliserCount(), dest, t.pos());
            if (energyStored < c.eu() || getGasAmount("singular_matter") < c.sm() || getGasAmount("deuterium") < c.d()
                    || getGasAmount("krypton") < c.kr() || getGasAmount("argon") < c.ar()) return false;
            for (BlockPos p : lastScan.interiorCells()) if (!sl.getBlockState(p).isAir()) return false;
            energyStored -= c.eu(); gases[index("singular_matter")] -= c.sm(); gases[index("deuterium")] -= c.d();
            gases[index("krypton")] -= c.kr(); gases[index("argon")] -= c.ar();
            BlockState v = SCContent8.BRIDGE_VORTEX.get().defaultBlockState().setValue(BlockBridgeVortexSC.AXIS, lastScan.ringAxis())
                    .setValue(BlockBridgeVortexSC.SPACE, lastScan.kind() == BridgeCoreSC.SPACE);
            vortexOpen = true; openedTarget = t; remainingLife = c.lifeTicks(); holdEu = c.holdEuPerTick(); shortageTicks = 0;
            for (BlockPos p : lastScan.interiorCells()) sl.setBlockAndUpdate(p, v);
            syncRingCoilsLit(sl, lastScan);
            active(true); markDirtyAndSync(); return true;
        }
        public void closeBridge(boolean cooling) {
            boolean wasOpen = vortexOpen; vortexOpen = false; openedTarget = null; remainingLife = shortageTicks = 0; holdEu = 0;
            if (wasOpen && level instanceof ServerLevel sl && lastScan != null) {
                for (BlockPos p : lastScan.interiorCells())
                    if (sl.hasChunkAt(p) && sl.getBlockState(p).is(SCContent8.BRIDGE_VORTEX.get())) sl.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                syncRingCoilsLit(sl, lastScan);
            }
            if (cooling) coolTicks = COOL_TICKS;
            active(false); markDirtyAndSync();
        }
        public boolean ownsVortexCell(BlockPos p) { return vortexOpen && lastScan != null && lastScan.interiorCells().contains(p); }
        public @Nullable Entity onEntityEnterVortex(ServerLevel sl, Entity e) {
            if (!vortexOpen || lastScan == null || e.getPersistentData().getLong("scBridgeCd") > sl.getGameTime()
                    || lastScan.hasShield() && e instanceof Enemy || !(e instanceof Player) && !lastScan.hasMass()) return null;
            GlobalPos t = openedTarget != null ? openedTarget : getEffectiveTarget();
            if (t == null || lastScan.kind() == GROUND && !t.dimension().equals(sl.dimension())) return null;
            ServerLevel dest = sl.getServer().getLevel(t.dimension());
            return dest != null ? BridgeCoreSC.teleport(e, dest, Vec3.atBottomCenterOf(t.pos()), e.getYRot()) : null;
        }
        public static void serverTick(Level l, BlockPos p, BlockState s, BridgeControllerBlockEntity c) {
            if (!(l instanceof ServerLevel sl)) return;
            if (c.lastScan == null || sl.getGameTime() % 40 == 0) c.rescan(sl);
            for (BlockPos q : c.lastScan.energyPorts()) if (sl.hasChunkAt(q) && sl.getBlockEntity(q) instanceof BridgeEnergyPortBlockEntity port)
                c.addEnergyInternal(port.drainForController(c.getMaxEnergyStored() - c.energyStored));
            if (c.coolTicks > 0) {
                boolean fast = c.lastScan.hasCooler() && c.getGasAmount("liquid_helium") >= 1;
                if (fast && sl.getGameTime() % 4 == 0) c.gases[index("liquid_helium")]--;
                c.coolTicks = Math.max(0, c.coolTicks - (fast ? 3 : 1)); c.setChanged();
            }
            if (!c.vortexOpen) return;
            if (c.energyStored >= c.holdEu) { c.energyStored -= c.holdEu; c.shortageTicks = 0; }
            else c.shortageTicks++;
            if (--c.remainingLife <= 0 || c.shortageTicks >= 60) c.closeBridge(true);
            else c.setChanged();
        }
        public void dropLooseWorkingInventory(Level l, BlockPos p) {
            for (int i = 0; i < 2; i++) Containers.dropItemStack(l, p.getX(), p.getY(), p.getZ(), items.extractItem(i, Integer.MAX_VALUE, false));
        }
        @Override protected void writeSavedExtra(CompoundTag t) {
            t.putIntArray("Gases", gases); t.putInt("Ports", boundGasPorts); t.putInt("Caps", boundCapacitors);
            t.putLong("Calibration", calibratedSig); t.putInt("Cooling", coolTicks); t.putString("Label", targetLabel);
            if (customTarget != null) { t.putString("Dim", customTarget.dimension().location().toString()); t.putLong("Target", customTarget.pos().asLong()); }
        }
        @Override protected void readSavedExtra(CompoundTag t) {
            boundGasPorts = Math.max(1, t.getInt("Ports")); boundCapacitors = Math.max(0, t.getInt("Caps"));
            int[] a = t.getIntArray("Gases"); for (int i = 0; i < 6; i++) gases[i] = i < a.length ? Math.max(0, a[i]) : 0;
            calibratedSig = t.getLong("Calibration"); coolTicks = Math.max(0, t.getInt("Cooling")); targetLabel = t.getString("Label");
            ResourceLocation id = ResourceLocation.tryParse(t.getString("Dim"));
            customTarget = id == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, id), BlockPos.of(t.getLong("Target")));
        }
        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r); writeSavedExtra(t); t.put("Items", items.serializeNBT(r));
            t.putBoolean("Open", vortexOpen); t.putInt("Life", remainingLife); t.putLong("Hold", holdEu); t.putInt("Shortage", shortageTicks);
            t.putBoolean("ScanValid", isClientValid()); t.putInt("ScanKind", getSyncedKind());
            t.putInt("ScanSize", getSyncedRingSize()); t.putInt("ScanAxis", getSyncedAxis() == Direction.Axis.Z ? 1 : 0);
            t.putInt("ScanStab", getSyncedStabilisers());
            int flags = (hasNav() ? 1 : 0) | (hasMass() ? 2 : 0) | (hasCooler() ? 4 : 0) | (hasShield() ? 8 : 0);
            t.putInt("ScanFlags", flags); t.putString("ScanProblem", getProblemKey());
            if (openedTarget != null) { t.putString("OpenDim", openedTarget.dimension().location().toString()); t.putLong("OpenTarget", openedTarget.pos().asLong()); }
        }
        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            readSavedExtra(t); super.loadAdditional(t, r); if (t.contains("Items")) items.deserializeNBT(r, t.getCompound("Items"));
            vortexOpen = t.getBoolean("Open"); remainingLife = t.getInt("Life"); holdEu = Math.max(0, t.getLong("Hold"));
            clientValid = t.getBoolean("ScanValid"); clientKind = t.getInt("ScanKind");
            int sz = t.getInt("ScanSize"); clientRingSize = (sz == SPACE_RING ? SPACE_RING : GROUND_RING);
            clientAxis = t.getInt("ScanAxis") == 1 ? Direction.Axis.Z : Direction.Axis.X;
            clientStabilisers = Math.clamp(t.getInt("ScanStab"), 0, 4);
            int flags = t.getInt("ScanFlags");
            clientHasNav = (flags & 1) != 0; clientHasMass = (flags & 2) != 0;
            clientHasCooler = (flags & 4) != 0; clientHasShield = (flags & 8) != 0;
            clientProblem = t.getString("ScanProblem");
            ResourceLocation od = ResourceLocation.tryParse(t.getString("OpenDim"));
            openedTarget = od == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, od), BlockPos.of(t.getLong("OpenTarget")));
            shortageTicks = t.getInt("Shortage"); lastScan = null;
            if (level != null && level.isClientSide) clientMultiblockHook.accept(this, false);
        }
        @Override public void applyPlacedFromItem(ItemStack stack) {
            super.applyPlacedFromItem(stack);
            powerOn = false;
        }
        @Override public void onLoad() {
            super.onLoad();
            if (level != null && level.isClientSide) clientMultiblockHook.accept(this, false);
        }
        @Override public void setRemoved() {
            if (level != null && level.isClientSide) clientMultiblockHook.accept(this, true);
            super.setRemoved();
        }
        @Override public void onChunkUnloaded() {
            if (level != null && level.isClientSide) clientMultiblockHook.accept(this, true);
            super.onChunkUnloaded();
        }
    }
}
