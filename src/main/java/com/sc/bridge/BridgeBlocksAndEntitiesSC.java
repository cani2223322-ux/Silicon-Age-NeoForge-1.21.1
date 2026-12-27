package com.sc.bridge;

import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.component.SCDataComponents;
import com.sc.energy.Tier;
import com.sc.init.SCContent8;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;
import static com.sc.bridge.BridgeCoreSC.*;

public final class BridgeBlocksAndEntitiesSC {
    private BridgeBlocksAndEntitiesSC() {}

    public static final TicketController BRIDGE_TICKETS = new TicketController(
            com.sc.SiliconAgeMod.id("bridge_portal"),
            (level, helper) -> helper.getBlockTickets().forEach((pos, chunks) -> {
                BlockState st = level.getBlockState(pos);
                boolean keepCtrl = st.getBlock() instanceof BlockBridgeControllerSC
                        && st.hasProperty(BlockBridgeControllerSC.ACTIVE)
                        && st.getValue(BlockBridgeControllerSC.ACTIVE);
                boolean keepVortex = st.is(SCContent8.BRIDGE_VORTEX.get());
                if (!keepCtrl && !keepVortex) {
                    helper.removeAllTickets(pos);
                }
            })
    );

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
                ctrl.ensureOwner(sp);
                if (!ctrl.canAccess(sp)) {
                    sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Нет доступа к приватному мосту")
                            .withStyle(net.minecraft.ChatFormatting.RED), true);
                    return InteractionResult.FAIL;
                }
                sp.openMenu(new SimpleMenuProvider((id, inv, pl) ->
                        new BridgeItemsAndMenuSC.BridgeControllerMenu(id, inv, ctrl),
                        ctrl.getBlockState().getBlock().getName()), ctrl.getBlockPos());
                return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        }
    }

    public static class BridgeVortexBlockEntity extends BlockEntity {
        private @Nullable ResourceKey<Level> controllerDim;
        private @Nullable BlockPos controllerPos;
        private int end; // 0 = End A (at ring), 1 = End B (at destination)
        private long openId;
        private int size = 3;
        private Direction.Axis axis = Direction.Axis.X;
        private boolean space;
        private boolean master;

        public BridgeVortexBlockEntity(BlockPos p, BlockState s) {
            super(SCContent8.BRIDGE_VORTEX_BE.get(), p, s);
        }

        public void setup(ResourceKey<Level> ctrlDim, BlockPos ctrlPos, int end, long openId,
                          int size, Direction.Axis axis, boolean space, boolean master) {
            this.controllerDim = ctrlDim;
            this.controllerPos = ctrlPos.immutable();
            this.end = end;
            this.openId = openId;
            this.size = Math.max(1, size);
            this.axis = axis;
            this.space = space;
            this.master = master;
            setChanged();
            if (level != null && !level.isClientSide) {
                BlockState st = getBlockState();
                level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_ALL);
            }
        }

        public int getEnd() { return end; }
        public long getOpenId() { return openId; }
        public int getSize() { return size; }
        public Direction.Axis getAxis() { return axis; }
        public boolean isSpace() { return space; }
        public boolean isMaster() { return master; }
        public @Nullable BlockPos getControllerPos() { return controllerPos; }

        public @Nullable BridgeControllerBlockEntity resolveOwner(ServerLevel anyLevel) {
            if (controllerDim == null || controllerPos == null || anyLevel.getServer() == null) return null;
            ServerLevel ctrlLevel = anyLevel.getServer().getLevel(controllerDim);
            if (ctrlLevel == null || !ctrlLevel.getWorldBorder().isWithinBounds(controllerPos)
                    || ctrlLevel.isOutsideBuildHeight(controllerPos)) return null;
            if (!ctrlLevel.hasChunkAt(controllerPos)) {
                // Ensure End A controller chunk is loaded when resolving return portal from another dimension
                ctrlLevel.getChunk(controllerPos.getX() >> 4, controllerPos.getZ() >> 4);
            }
            if (ctrlLevel.getBlockEntity(controllerPos) instanceof BridgeControllerBlockEntity ctl
                    && !ctl.isRemoved() && ctl.isVortexOpen() && ctl.getOpenId() == openId) {
                return ctl;
            }
            return null;
        }

        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r);
            if (controllerDim != null) t.putString("CtrlDim", controllerDim.location().toString());
            if (controllerPos != null) t.putLong("CtrlPos", controllerPos.asLong());
            t.putInt("End", end);
            t.putLong("OpenId", openId);
            t.putInt("Size", size);
            t.putInt("Axis", axis == Direction.Axis.Z ? 1 : 0);
            t.putBoolean("Space", space);
            t.putBoolean("Master", master);
        }

        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r);
            ResourceLocation rl = ResourceLocation.tryParse(t.getString("CtrlDim"));
            controllerDim = rl == null ? null : ResourceKey.create(Registries.DIMENSION, rl);
            controllerPos = t.contains("CtrlPos") ? BlockPos.of(t.getLong("CtrlPos")) : null;
            end = t.getInt("End");
            openId = t.getLong("OpenId");
            size = Math.max(1, t.contains("Size") ? t.getInt("Size") : 3);
            axis = t.getInt("Axis") == 1 ? Direction.Axis.Z : Direction.Axis.X;
            space = t.getBoolean("Space");
            master = t.getBoolean("Master");
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
        @Override public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }

    public static class BlockBridgeVortexSC extends Block implements EntityBlock {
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
        @Override public @Nullable BlockEntity newBlockEntity(BlockPos p, BlockState s) {
            return new BridgeVortexBlockEntity(p, s);
        }
        @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moving) {
            if (!l.isClientSide) l.scheduleTick(p, this, 40);
        }

        private static @Nullable BridgeControllerBlockEntity fallbackNearbyOwner(ServerLevel l, BlockPos p) {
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
            if (l.getBlockEntity(p) instanceof BridgeVortexBlockEntity vbe && vbe.getControllerPos() != null) {
                if (vbe.resolveOwner(l) == null) {
                    l.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                } else {
                    l.scheduleTick(p, this, 40);
                }
                return;
            }
            boolean allLoaded = true;
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-4, -7, -4), p.offset(4, 0, 4)))
                if (!l.hasChunkAt(q)) { allLoaded = false; break; }
            if (allLoaded && fallbackNearbyOwner(l, p) == null) l.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            else l.scheduleTick(p, this, 40);
        }

        @Override protected void entityInside(BlockState s, Level l, BlockPos p, Entity e) {
            if (!(l instanceof ServerLevel sl) || BridgeCoreSC.isOnTeleportCooldown(e)) return;
            if (sl.getBlockEntity(p) instanceof BridgeVortexBlockEntity vbe && vbe.getControllerPos() != null) {
                var c = vbe.resolveOwner(sl);
                if (c != null) {
                    c.onEntityEnterVortex(sl, e, vbe.getEnd());
                    return;
                }
                // Stale End B / End A vortex cell whose controller already closed
                sl.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                BridgeCoreSC.notifyBridgeActionbar(e, "Портал уже закрылся!", net.minecraft.ChatFormatting.YELLOW);
                return;
            }
            var c = fallbackNearbyOwner(sl, p);
            if (c != null) c.onEntityEnterVortex(sl, e, 0);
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
            if (player instanceof ServerPlayer sp && l.getBlockEntity(p) instanceof BridgeControllerBlockEntity c) {
                c.ensureOwner(sp);
                if (!c.canAccess(sp)) {
                    sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Нет доступа к приватному мосту")
                            .withStyle(net.minecraft.ChatFormatting.RED), true);
                    return InteractionResult.FAIL;
                }
                sp.openMenu(new SimpleMenuProvider((id, inv, pl) ->
                        new BridgeItemsAndMenuSC.BridgeControllerMenu(id, inv, c), getName()), p);
            }
            return InteractionResult.sidedSuccess(l.isClientSide);
        }
        @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moving) {
            if (!s.is(next.getBlock()) && !l.isClientSide && l.getBlockEntity(p) instanceof BridgeControllerBlockEntity c) {
                c.closeBridge(false);
                c.dropLooseWorkingInventory(l, p);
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

    public record Bookmark(String name, int x, int y, int z, ResourceKey<Level> dim) {}

    public static class BridgeControllerBlockEntity extends BlockEntityEnergyBase {
        public static final int AUTO_Y = Integer.MIN_VALUE;
        public static final int MAX_BOOKMARKS_BASE = 8, MAX_BOOKMARKS_NAV = 32, MAX_JOURNAL = 20;
        private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
        private static long openSeq = ((System.currentTimeMillis() & 0x7FFFFFFFL) << 16) | 1L;

        private static volatile java.util.function.BiConsumer<BridgeControllerBlockEntity, Boolean>
                clientMultiblockHook = (b, r) -> {};

        public static void setClientMultiblockHook(
                java.util.function.BiConsumer<BridgeControllerBlockEntity, Boolean> hook
        ) {
            clientMultiblockHook = hook != null ? hook : (b, r) -> {};
        }

        private final int[] gases = new int[6];
        private int boundGasPorts = 1, boundCapacitors, boundEnergyPorts, remainingLife, coolTicks, shortageTicks;
        private int heatPct, wearPct, stabilityPct = 100;
        private long calibratedSig, holdEu, openId;
        private boolean vortexOpen;
        private @Nullable ScanResult lastScan;

        // Two-way End B portal state (far end spawned at destination so player can walk back!)
        private @Nullable ResourceKey<Level> endBDim;
        private @Nullable BlockPos endBPos;
        private Direction.Axis endBAxis = Direction.Axis.X;
        private int endBSize = 3;
        private final List<BlockPos> endBCells = new ArrayList<>();
        private boolean forcedA, forcedB;
        private int forcedACx, forcedACz, forcedBCx, forcedBCz;
        private @Nullable ResourceKey<Level> forcedBDim;

        // Client-synced structure snapshot (for Sodium-safe CTM, 3D vortex renderer & right-click GUI)
        private boolean clientValid;
        private int clientKind, clientRingSize = GROUND_RING, clientStabilisers;
        private Direction.Axis clientAxis = Direction.Axis.X;
        private boolean clientHasNav, clientHasMass, clientHasCooler, clientHasShield;
        private String clientProblem = "";

        private @Nullable GlobalPos customTarget, openedTarget;
        private boolean targetAutoY;
        private String targetLabel = "";
        private String bridgeName = "";
        private String ownerName = "";
        private boolean accessPublic = true;
        private long lastProbeTick = -100L;
        private String probeInfo = "";
        private @Nullable BlockPos probeNear;
        private final List<Bookmark> bookmarks = new ArrayList<>();
        private final List<String> journal = new ArrayList<>();

        private final ItemStackHandler items = new ItemStackHandler(2) {
            @Override protected void onContentsChanged(int slot) { markDirtyAndSync(); }
            @Override public boolean isItemValid(int slot, ItemStack s) {
                return slot == 1 || s.is(SCContent8.COORDINATOR.get()) || s.has(SCDataComponents.LINK_TARGET.get());
            }
        };

        public BridgeControllerBlockEntity(BlockPos p, BlockState s) {
            super(SCContent8.BRIDGE_CONTROLLER_BE.get(), p, s, Tier.SV, 4);
        }

        @Override public boolean isEnergySink(@Nullable Direction d) { return false; }
        @Override public boolean isEnergySource(@Nullable Direction d) { return false; }
        @Override public long getMaxEnergyStored() { return 500_000_000L + CAPACITOR_EU * boundCapacitors; }
        public ItemStackHandler getItemInventory() { return items; }
        public boolean isVortexOpen() { return vortexOpen; }
        public long getOpenId() { return openId; }
        public int getRemainingLifeTicks() { return remainingLife; }
        public int getCoolingTicks() { return coolTicks; }
        public String getTargetLabel() { return targetLabel; }
        public @Nullable ScanResult getLastScan() { return lastScan; }
        public boolean isClientValid() { return lastScan != null ? lastScan.valid() : clientValid; }
        public int getSyncedKind() { return lastScan != null ? lastScan.kind() : clientKind; }
        public int getSyncedRingSize() { return lastScan != null ? lastScan.ringSize() : clientRingSize; }
        public Direction.Axis getSyncedAxis() { return lastScan != null ? lastScan.ringAxis() : clientAxis; }
        public int getBoundCapacitors() { return boundCapacitors; }
        public int getBoundEnergyPorts() { return boundEnergyPorts; }
        public int getBoundGasPorts() { return boundGasPorts; }
        public int getSyncedStabilisers() { return lastScan != null ? lastScan.stabiliserCount() : clientStabilisers; }
        public boolean hasNav() { return lastScan != null ? lastScan.hasNav() : clientHasNav; }
        public boolean hasMass() { return lastScan != null ? lastScan.hasMass() : clientHasMass; }
        public boolean hasCooler() { return lastScan != null ? lastScan.hasCooler() : clientHasCooler; }
        public boolean hasShield() { return lastScan != null ? lastScan.hasShield() : clientHasShield; }
        public String getProblemKey() { return lastScan != null ? lastScan.problemKey() : clientProblem; }
        public int getHeatPct() { return heatPct; }
        public int getWearPct() { return wearPct; }
        public int getStabilityPct() { return stabilityPct; }
        public String getBridgeName() { return bridgeName; }
        public String getOwnerName() { return ownerName; }
        public boolean isAccessPublic() { return accessPublic; }
        public boolean isTargetAutoY() { return targetAutoY; }
        public String getProbeInfo() { return probeInfo; }
        public @Nullable BlockPos getProbeNear() { return probeNear; }
        public @Nullable BlockPos getEndBPos() { return endBPos; }
        public @Nullable ResourceKey<Level> getEndBDim() { return endBDim; }
        public List<BlockPos> getEndBCells() { return List.copyOf(endBCells); }
        public List<Bookmark> getBookmarks() { return List.copyOf(bookmarks); }
        public List<String> getJournal() { return List.copyOf(journal); }
        public int getMaxBookmarks() { return hasNav() ? MAX_BOOKMARKS_NAV : MAX_BOOKMARKS_BASE; }

        public void ensureOwner(Player player) {
            if (ownerName.isEmpty() && player != null
                    && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
                ownerName = player.getName().getString();
                markDirtyAndSync();
            }
        }

        public boolean isOwner(@Nullable Player player) {
            if (ownerName.isEmpty() || player == null) return true;
            if (player instanceof net.neoforged.neoforge.common.util.FakePlayer) return false;
            return ownerName.equalsIgnoreCase(player.getName().getString())
                    || player.hasPermissions(2);
        }

        public boolean canAccess(@Nullable Player player) {
            return accessPublic || isOwner(player);
        }

        @Override
        public boolean canDismantle(@Nullable Player player) {
            return player == null || isOwner(player);
        }

        private void logEvent(String msg) {
            String line = LocalTime.now().format(TIME_FMT) + " " + msg;
            journal.add(line);
            while (journal.size() > MAX_JOURNAL) journal.remove(0);
        }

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

        public static final List<ResourceKey<Level>> TARGET_DIMS = List.of(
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

        public boolean setExactTarget(int x, int y, int z, int dimIdx) {
            if (!(level instanceof ServerLevel sl)) return false;
            int cx = Math.clamp(x, -29_999_000, 29_999_000);
            int cz = Math.clamp(z, -29_999_000, 29_999_000);
            boolean auto = (y == AUTO_Y);
            int cy = auto ? 64 : Math.clamp(y, sl.getMinBuildHeight() + 2, sl.getMaxBuildHeight() - 6);
            ResourceKey<Level> dim = (getSyncedKind() == SPACE && dimIdx >= 0 && dimIdx < TARGET_DIMS.size()
                    && sl.getServer().getLevel(TARGET_DIMS.get(dimIdx)) != null)
                    ? TARGET_DIMS.get(dimIdx) : sl.dimension();
            ServerLevel dest = sl.getServer().getLevel(dim);
            if (dest == null) dest = sl;
            if (!dest.getWorldBorder().isWithinBounds(cx, cz)) return false;
            customTarget = GlobalPos.of(dim, new BlockPos(cx, cy, cz));
            targetAutoY = auto;
            markDirtyAndSync();
            return true;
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
            int nx = axis == 0 ? Math.clamp(p.getX() + delta, -29_999_000, 29_999_000) : p.getX();
            int ny = axis == 1 ? Math.clamp(p.getY() + delta, -60, 310) : p.getY();
            int nz = axis == 2 ? Math.clamp(p.getZ() + delta, -29_999_000, 29_999_000) : p.getZ();
            customTarget = GlobalPos.of(cur.dimension(), new BlockPos(nx, ny, nz));
            if (axis == 1) targetAutoY = false;
            markDirtyAndSync();
            return true;
        }

        public boolean setTargetToSelf() {
            if (!(level instanceof ServerLevel sl)) return false;
            customTarget = GlobalPos.of(sl.dimension(), worldPosition.above(2));
            targetAutoY = false;
            targetLabel = "Мост";
            markDirtyAndSync();
            return true;
        }

        private static int resolveAutoY(ServerLevel dest, int x, int z) {
            dest.getChunk(x >> 4, z >> 4);
            if (dest.dimensionType().hasCeiling()) {
                for (int y = 32; y < 118; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (dest.getBlockState(p.below()).blocksMotion()
                            && !dest.getFluidState(p.below()).is(net.minecraft.tags.FluidTags.LAVA)
                            && !dest.getBlockState(p).blocksMotion()
                            && dest.getFluidState(p).isEmpty()
                            && !dest.getBlockState(p.above()).blocksMotion()
                            && dest.getFluidState(p.above()).isEmpty()
                            && !dest.getBlockState(p.above(2)).blocksMotion()
                            && dest.getFluidState(p.above(2)).isEmpty()) {
                        return y;
                    }
                }
                return 64;
            }
            int surf = dest.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            int y = Math.clamp(surf, dest.getMinBuildHeight() + 4, dest.getMaxBuildHeight() - 6);
            BlockPos cand = new BlockPos(x, y, z);
            if (dest.getFluidState(cand.below()).is(net.minecraft.tags.FluidTags.LAVA)
                    || !dest.getFluidState(cand).isEmpty()) {
                BlockPos safe = findNearbySafe(dest, cand, 3);
                if (safe != null) return safe.getY();
            }
            return y;
        }

        public boolean probeCurrentTarget() {
            if (!(level instanceof ServerLevel sl)) return false;
            if (!isClientValid()) {
                probeInfo = "ERR|Сначала соберите кольцо моста";
                probeNear = null;
                markDirtyAndSync();
                return false;
            }
            long now = sl.getGameTime();
            if (now - lastProbeTick < 20L) {
                return false;
            }
            GlobalPos t = getEffectiveTarget();
            if (t == null) {
                probeInfo = "ERR|Задайте координаты цели";
                probeNear = null;
                markDirtyAndSync();
                return true;
            }
            ServerLevel dest = sl.getServer().getLevel(t.dimension());
            if (dest == null) {
                probeInfo = "ERR|Измерение недоступно";
                probeNear = null;
                markDirtyAndSync();
                return true;
            }
            int vSize = getSyncedKind() == SPACE ? 5 : 3;
            if (getSyncedKind() != SPACE && !t.dimension().equals(sl.dimension())) {
                probeInfo = "ERR|Наземный мост работает только в своём измерении";
                probeNear = null;
                markDirtyAndSync();
                return true;
            }
            int tx = t.pos().getX(), tz = t.pos().getZ();
            if (!dest.getWorldBorder().isWithinBounds(tx, tz)) {
                probeInfo = "ERR|Цель вне границ мира";
                probeNear = null;
                markDirtyAndSync();
                return true;
            }
            lastProbeTick = now;
            int ty = targetAutoY ? resolveAutoY(dest, tx, tz) : t.pos().getY();
            BlockPos checkPos = new BlockPos(tx, ty, tz);
            dest.getChunk(tx >> 4, tz >> 4);
            long dist = dest == sl ? Math.round(Math.sqrt(worldPosition.distSqr(checkPos))) : 10_000L;
            OpeningCost cost = computeCost(sl, worldPosition, getSyncedKind(), getSyncedStabilisers(), dest, checkPos);
            boolean safe = isSpaceSafe(dest, checkPos, vSize);
            if (safe) {
                probeNear = null;
                probeInfo = "OK|" + tx + "|" + ty + "|" + tz + "|" + dist + "|" + (cost.hasBeacon() ? 1 : 0);
            } else {
                BlockPos near = findNearbySafe(dest, checkPos, vSize);
                probeNear = near;
                if (near != null) {
                    probeInfo = "NEAR|" + near.getX() + "|" + near.getY() + "|" + near.getZ() + "|" + dist;
                } else {
                    probeInfo = "ERR|Место занято блоками";
                }
            }
            logEvent("Проверка цели: " + tx + " " + ty + " " + tz + (safe ? " (OK)" : " (занято)"));
            markDirtyAndSync();
            return true;
        }

        private static @Nullable BlockPos findNearbySafe(ServerLevel dest, BlockPos origin, int vSize) {
            for (int r = 1; r <= 6; r++) {
                for (int dy = -2; dy <= 4; dy++) {
                    for (int dx = -r; dx <= r; dx++) {
                        for (int dz = -r; dz <= r; dz++) {
                            if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                            BlockPos cand = origin.offset(dx, dy, dz);
                            if (isSpaceSafe(dest, cand, vSize)) return cand.immutable();
                        }
                    }
                }
            }
            return null;
        }

        public boolean takeProbeNear() {
            if (!(level instanceof ServerLevel sl) || probeNear == null) return false;
            GlobalPos cur = getEffectiveTarget();
            ResourceKey<Level> dim = cur != null ? cur.dimension() : sl.dimension();
            customTarget = GlobalPos.of(dim, probeNear);
            targetAutoY = false;
            probeNear = null;
            markDirtyAndSync();
            return true;
        }

        public boolean addBookmark(String rawName) {
            if (!(level instanceof ServerLevel sl) || bookmarks.size() >= getMaxBookmarks()) return false;
            GlobalPos t = getEffectiveTarget();
            if (t == null) return false;
            String n = (rawName == null || rawName.isBlank()) ? ("Точка #" + (bookmarks.size() + 1)) : rawName.trim();
            if (n.length() > 28) n = n.substring(0, 28);
            int y = targetAutoY ? AUTO_Y : t.pos().getY();
            bookmarks.add(new Bookmark(n, t.pos().getX(), y, t.pos().getZ(), t.dimension()));
            logEvent("Закладка: " + n);
            markDirtyAndSync();
            return true;
        }

        public boolean renameBookmark(int idx, String rawName) {
            if (idx < 0 || idx >= bookmarks.size() || rawName == null || rawName.isBlank()) return false;
            String n = rawName.trim();
            if (n.length() > 28) n = n.substring(0, 28);
            Bookmark old = bookmarks.get(idx);
            bookmarks.set(idx, new Bookmark(n, old.x(), old.y(), old.z(), old.dim()));
            markDirtyAndSync();
            return true;
        }

        public boolean deleteBookmark(int idx) {
            if (idx < 0 || idx >= bookmarks.size()) return false;
            bookmarks.remove(idx);
            markDirtyAndSync();
            return true;
        }

        public boolean selectBookmark(int idx) {
            if (idx < 0 || idx >= bookmarks.size()) return false;
            Bookmark b = bookmarks.get(idx);
            ResourceKey<Level> dim = (getSyncedKind() == SPACE) ? b.dim() : (level != null ? level.dimension() : Level.OVERWORLD);
            boolean auto = (b.y() == AUTO_Y);
            customTarget = GlobalPos.of(dim, new BlockPos(b.x(), auto ? 64 : b.y(), b.z()));
            targetAutoY = auto;
            targetLabel = b.name();
            markDirtyAndSync();
            return true;
        }

        public boolean setBridgeName(String rawName) {
            bridgeName = rawName == null ? "" : rawName.trim();
            if (bridgeName.length() > 28) bridgeName = bridgeName.substring(0, 28);
            markDirtyAndSync();
            return true;
        }

        public boolean toggleAccess() {
            accessPublic = !accessPublic;
            markDirtyAndSync();
            return true;
        }

        public boolean loadFromCoordinator(ServerPlayer player) {
            ItemStack coord = findCoordinatorStack(player, true);
            if (coord.isEmpty()) return false;
            var link = coord.get(SCDataComponents.LINK_TARGET.get());
            if (link == null) return false;
            if (getSyncedKind() != SPACE && level != null && !link.target().dimension().equals(level.dimension())) {
                return false;
            }
            customTarget = link.target();
            targetAutoY = false;
            targetLabel = link.label() == null ? "" : link.label();
            logEvent("Загружено с коорд.: " + link.target().pos().toShortString());
            markDirtyAndSync();
            return true;
        }

        public boolean saveToCoordinator(ServerPlayer player) {
            if (!(level instanceof ServerLevel sl)) return false;
            GlobalPos t = getEffectiveTarget();
            if (t == null) return false;
            ItemStack coord = findCoordinatorStack(player, false);
            if (coord.isEmpty()) return false;
            ServerLevel dest = sl.getServer().getLevel(t.dimension());
            if (dest == null) dest = sl;
            if (!dest.getWorldBorder().isWithinBounds(t.pos().getX(), t.pos().getZ())) return false;
            int ty = targetAutoY ? resolveAutoY(dest, t.pos().getX(), t.pos().getZ()) : t.pos().getY();
            BlockPos p = new BlockPos(t.pos().getX(), ty, t.pos().getZ());
            BridgeItemsAndMenuSC.ItemCoordinatorSC.recordTarget(coord, dest, p,
                    targetLabel.isEmpty() ? p.toShortString() : targetLabel);
            logEvent("Записано в коорд.: " + p.toShortString());
            markDirtyAndSync();
            return true;
        }

        private ItemStack findCoordinatorStack(ServerPlayer player, boolean requireLink) {
            ItemStack slot0 = items.getStackInSlot(0);
            if (slot0.is(SCContent8.COORDINATOR.get()) && (!requireLink || slot0.has(SCDataComponents.LINK_TARGET.get()))) {
                return slot0;
            }
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack st = player.getInventory().getItem(i);
                if (st.is(SCContent8.COORDINATOR.get()) && (!requireLink || st.has(SCDataComponents.LINK_TARGET.get()))) {
                    return st;
                }
            }
            return ItemStack.EMPTY;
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
            public int getTankCapacity(int i) { return (i < 0 || i >= 6) ? 0 : tankCapacity(i, boundGasPorts); }
            public FluidStack getFluidInTank(int i) {
                if (i < 0 || i >= 6) return FluidStack.EMPTY;
                return gases[i] <= 0 || fluid(i) == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(fluid(i), gases[i]);
            }
            public boolean isFluidValid(int i, FluidStack f) {
                return i >= 0 && i < 6 && !f.isEmpty() && f.getFluid() == fluid(i);
            }
            public int fill(FluidStack f, FluidAction a) {
                for (int i = 0; i < 6; i++) if (isFluidValid(i, f)) return fillGas(BRIDGE_GASES.get(i), f.getAmount(), a.simulate());
                return 0;
            }
            public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.EMPTY; }
            public FluidStack drain(int n, FluidAction a) { return FluidStack.EMPTY; }
        };
        public IFluidHandler getFluidHandler() { return handler; }

        public void setCustomTarget(@Nullable GlobalPos p, String label) {
            customTarget = p; targetAutoY = false; targetLabel = Objects.requireNonNullElse(label, ""); markDirtyAndSync();
        }
        public @Nullable GlobalPos getEffectiveTarget() {
            var link = items.getStackInSlot(0).get(SCDataComponents.LINK_TARGET.get());
            return link != null ? link.target() : customTarget;
        }

        public void rescan(ServerLevel sl) {
            ScanResult scan = BridgeCoreSC.scan(sl, worldPosition);
            if ("bridge.error.unloaded".equals(scan.problemKey())) {
                return;
            }
            if (vortexOpen && (!scan.valid() || scan.signature() != calibratedSig)) closeBridge(true);
            if (lastScan != null) for (BlockPos p : lastScan.gasPorts())
                if (!scan.gasPorts().contains(p) && sl.hasChunkAt(p) && sl.getBlockEntity(p) instanceof BridgeGasPortBlockEntity g
                        && worldPosition.equals(g.controllerPos)) g.bind(null);
            boolean prevValid = clientValid;
            int prevSize = clientRingSize;
            Direction.Axis prevAxis = clientAxis;
            int prevCaps = boundCapacitors;
            int prevEnergyPorts = boundEnergyPorts;
            int prevGasPorts = boundGasPorts;
            int prevStab = clientStabilisers;
            String prevProblem = clientProblem;
            lastScan = scan;
            boundCapacitors = scan.capacitorCount();
            boundEnergyPorts = scan.energyPorts().size();
            boundGasPorts = Math.max(1, scan.gasPorts().size());
            clientValid = scan.valid(); clientKind = scan.kind(); clientRingSize = scan.ringSize();
            clientAxis = scan.ringAxis(); clientStabilisers = scan.stabiliserCount();
            clientHasNav = scan.hasNav(); clientHasMass = scan.hasMass();
            clientHasCooler = scan.hasCooler(); clientHasShield = scan.hasShield();
            clientProblem = scan.problemKey();
            stabilityPct = Math.clamp(100 - wearPct / 2 + clientStabilisers * 3, 25, 100);
            energyStored = Math.min(energyStored, getMaxEnergyStored());
            for (int i = 0; i < 6; i++) gases[i] = Math.min(gases[i], tankCapacity(i, boundGasPorts));
            for (BlockPos p : scan.gasPorts()) if (sl.getBlockEntity(p) instanceof BridgeGasPortBlockEntity g) g.bind(worldPosition);
            syncRingCoilsLit(sl, scan);
            if (prevValid != clientValid || prevSize != clientRingSize || prevAxis != clientAxis) {
                markDirtyAndSync();
            } else if (prevCaps != boundCapacitors || prevEnergyPorts != boundEnergyPorts
                    || prevGasPorts != boundGasPorts || prevStab != clientStabilisers
                    || !Objects.equals(prevProblem, clientProblem)) {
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
            if (lastScan == null || !lastScan.valid() || isCalibrated() || energyStored < CALIB_EU || getGasAmount("krypton") < CALIB_KR) return false;
            energyStored -= CALIB_EU;
            gases[index("krypton")] -= CALIB_KR;
            calibratedSig = lastScan.signature();
            logEvent("Калибровка выполнена");
            markDirtyAndSync();
            return true;
        }

        private void active(boolean value) {
            if (!(level instanceof ServerLevel sl)) return;
            BlockState s = sl.getBlockState(worldPosition);
            if (s.is(getBlockState().getBlock()) && s.hasProperty(BlockBridgeControllerSC.ACTIVE))
                sl.setBlockAndUpdate(worldPosition, s.setValue(BlockBridgeControllerSC.ACTIVE, value));
        }

        private static boolean canPlaceVortexAt(ServerLevel lvl, BlockPos p) {
            if (lvl.isOutsideBuildHeight(p)) return false;
            if (com.sc.substrate.EmbassyWorldGenSC.isInsideEmbassyCampus(lvl, p)) return false;
            if (com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                    .isBlockProtectedFromExplosion(lvl, p, 0L)) return false;
            BlockState st = lvl.getBlockState(p);
            return st.isAir() || st.is(SCContent8.BRIDGE_VORTEX.get());
        }

        private @Nullable BlockPos forcedBOwnerPos;

        private void forcePortalChunks(ServerLevel ctrlLevel, ServerLevel destLevel, BlockPos destPos) {
            releaseForcedChunks(ctrlLevel);
            forcedACx = worldPosition.getX() >> 4;
            forcedACz = worldPosition.getZ() >> 4;
            // Force a 3x3 chunk region around End A so the entire 7x7 ring & BridgeCoreSC.scan(r=10) stay loaded
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BRIDGE_TICKETS.forceChunk(ctrlLevel, worldPosition, forcedACx + dx, forcedACz + dz, true, true);
                }
            }
            forcedA = true;

            forcedBDim = destLevel.dimension();
            forcedBCx = destPos.getX() >> 4;
            forcedBCz = destPos.getZ() >> 4;
            forcedBOwnerPos = destPos.immutable();
            destLevel.getChunk(forcedBCx, forcedBCz);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int cx = forcedBCx + dx, cz = forcedBCz + dz;
                    if (destLevel == ctrlLevel
                            && Math.abs(cx - forcedACx) <= 1 && Math.abs(cz - forcedACz) <= 1) {
                        continue;
                    }
                    BRIDGE_TICKETS.forceChunk(destLevel, forcedBOwnerPos, cx, cz, true, true);
                }
            }
            forcedB = true;
        }

        private void releaseForcedChunks(ServerLevel ctrlLevel) {
            if (forcedA) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BRIDGE_TICKETS.forceChunk(ctrlLevel, worldPosition, forcedACx + dx, forcedACz + dz, false, true);
                    }
                }
                forcedA = false;
            }
            if (forcedB && forcedBDim != null && ctrlLevel.getServer() != null) {
                ServerLevel dl = ctrlLevel.getServer().getLevel(forcedBDim);
                BlockPos owner = forcedBOwnerPos != null ? forcedBOwnerPos : worldPosition;
                if (dl != null) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            int cx = forcedBCx + dx, cz = forcedBCz + dz;
                            if (dl == ctrlLevel
                                    && Math.abs(cx - forcedACx) <= 1 && Math.abs(cz - forcedACz) <= 1) {
                                continue;
                            }
                            BRIDGE_TICKETS.forceChunk(dl, owner, cx, cz, false, true);
                        }
                    }
                }
                forcedB = false;
                forcedBDim = null;
                forcedBOwnerPos = null;
            }
        }

        /** Prepares a newly constructed Embassy Space Bridge: calibrated, charged, and fueled. */
        public boolean prepareEmbassyBridge(ServerLevel sl) {
            rescan(sl);
            if (lastScan == null || !lastScan.valid() || lastScan.kind() != BridgeCoreSC.SPACE) {
                return false;
            }
            this.calibratedSig = lastScan.signature();
            this.energyStored = getMaxEnergyStored();
            for (int i = 0; i < gases.length; i++) {
                gases[i] = Math.max(gases[i], 100_000);
            }
            var site = com.sc.substrate.SubstrateDimensionSC.siteForCell(sl.getSeed(), 0, 0);
            this.customTarget = GlobalPos.of(
                    com.sc.substrate.SubstrateDimensionSC.SUBSTRATE_LEVEL,
                    site.center().offset(0, 1, 8)
            );
            this.targetAutoY = false;
            this.targetLabel = "Поселение Подложки";
            markDirtyAndSync();
            return true;
        }

        /** Opens a paid Embassy shuttle vortex directly to the target (e.g. Substrate Settlement 0,0). */
        public boolean openEmbassyShuttleTo(ServerLevel sl, GlobalPos target) {
            rescan(sl);
            if (lastScan == null || !lastScan.valid() || lastScan.kind() != BridgeCoreSC.SPACE) {
                return false;
            }
            if (vortexOpen) {
                return true;
            }
            this.coolTicks = 0;
            this.calibratedSig = lastScan.signature();
            this.customTarget = target;
            this.targetAutoY = false;
            this.targetLabel = "Поселение Подложки";
            this.energyStored = Math.max(this.energyStored, getMaxEnergyStored());
            for (int i = 0; i < gases.length; i++) {
                gases[i] = Math.max(gases[i], 100_000);
            }
            return openBridge();
        }

        public boolean openBridgeWithOverride(@Nullable GlobalPos target, @Nullable String label) {
            if (target == null) {
                return openBridge();
            }
            if (getSyncedKind() != SPACE && level != null && !target.dimension().equals(level.dimension())) {
                return false;
            }
            GlobalPos prevTarget = this.customTarget;
            String prevLabel = this.targetLabel;
            boolean prevAutoY = this.targetAutoY;
            this.customTarget = target;
            this.targetAutoY = false;
            this.targetLabel = label == null ? "" : label;
            if (!openBridge()) {
                this.customTarget = prevTarget;
                this.targetLabel = prevLabel;
                this.targetAutoY = prevAutoY;
                markDirtyAndSync();
                return false;
            }
            markDirtyAndSync();
            return true;
        }

        public boolean openBridge() {
            if (!(level instanceof ServerLevel sl)) return false;
            rescan(sl);
            if (lastScan == null || vortexOpen || coolTicks > 0 || !isCalibrated()) return false;
            GlobalPos t = getEffectiveTarget();
            if (t == null || (lastScan.kind() == GROUND && !t.dimension().equals(sl.dimension()))) return false;
            ServerLevel dest = sl.getServer().getLevel(t.dimension());
            if (dest == null) return false;

            int bx = t.pos().getX(), bz = t.pos().getZ();
            if (!dest.getWorldBorder().isWithinBounds(bx, bz)) {
                logEvent("Ошибка: цель вне границ мира");
                return false;
            }
            int by = targetAutoY ? resolveAutoY(dest, bx, bz) : t.pos().getY();
            BlockPos destOrigin = new BlockPos(bx, by, bz);
            GlobalPos resolvedTarget = GlobalPos.of(dest.dimension(), destOrigin);

            // Load destination chunk and verify safe exit (no lava / void / solid wall) BEFORE spending EU & gases!
            if (dest.isOutsideBuildHeight(destOrigin)
                    || destOrigin.getY() <= dest.getMinBuildHeight()) {
                logEvent("Ошибка: цель вне границ мира");
                return false;
            }
            dest.getChunk(bx >> 4, bz >> 4);
            Direction.Axis preAx = lastScan.ringAxis();
            Direction preOut = (preAx == Direction.Axis.X) ? Direction.SOUTH : Direction.EAST;
            if (!isSpaceSafe(dest, destOrigin, 1) && !isExitCellFree(dest, pickClearExit(dest, destOrigin, preOut))) {
                logEvent("Ошибка: небезопасная точка выхода");
                return false;
            }

            OpeningCost c = computeCost(sl, worldPosition, lastScan.kind(), lastScan.stabiliserCount(), dest, destOrigin);
            if (energyStored < c.eu() || getGasAmount("singular_matter") < c.sm() || getGasAmount("deuterium") < c.d()
                    || getGasAmount("krypton") < c.kr() || getGasAmount("argon") < c.ar()) return false;
            for (BlockPos p : lastScan.interiorCells()) if (!sl.getBlockState(p).isAir()) return false;

            energyStored -= c.eu();
            gases[index("singular_matter")] -= c.sm();
            gases[index("deuterium")] -= c.d();
            gases[index("krypton")] -= c.kr();
            gases[index("argon")] -= c.ar();

            openId = ++openSeq;
            if (openId == 0L) openId = ++openSeq;

            boolean isSpace = lastScan.kind() == BridgeCoreSC.SPACE;
            Direction.Axis ax = lastScan.ringAxis();
            int vSize = lastScan.ringSize() - 2; // 3 (Ground) or 5 (Space)
            BlockState vState = SCContent8.BRIDGE_VORTEX.get().defaultBlockState()
                    .setValue(BlockBridgeVortexSC.AXIS, ax)
                    .setValue(BlockBridgeVortexSC.SPACE, isSpace);

            vortexOpen = true;
            openedTarget = resolvedTarget;
            remainingLife = c.lifeTicks();
            holdEu = c.holdEuPerTick();
            shortageTicks = 0;

            // Keep both End A and End B chunks loaded while portal is active!
            forcePortalChunks(sl, dest, destOrigin);

            // 1. Place End A vortex cells inside the ring
            for (BlockPos p : lastScan.interiorCells()) {
                sl.setBlockAndUpdate(p, vState);
                if (sl.getBlockEntity(p) instanceof BridgeVortexBlockEntity vbe) {
                    vbe.setup(sl.dimension(), worldPosition, 0, openId, vSize, ax, isSpace, false);
                }
            }

            // 2. Place two-way End B vortex plane at the destination so player can see it and walk back!
            endBDim = dest.dimension();
            endBPos = destOrigin.immutable();
            endBAxis = ax;
            endBSize = vSize;
            endBCells.clear();
            int half = vSize / 2;
            BlockPos centerCand = destOrigin.above(half);
            boolean masterPlaced = false;
            for (int v = 0; v < vSize; v++) {
                for (int u = -half; u <= half; u++) {
                    BlockPos bp = (ax == Direction.Axis.X)
                            ? destOrigin.offset(u, v, 0)
                            : destOrigin.offset(0, v, u);
                    if (!canPlaceVortexAt(dest, bp)) continue;
                    boolean isCenter = (u == 0 && v == half);
                    dest.setBlockAndUpdate(bp, vState);
                    if (dest.getBlockEntity(bp) instanceof BridgeVortexBlockEntity vbe) {
                        vbe.setup(sl.dimension(), worldPosition, 1, openId, vSize, ax, isSpace, isCenter);
                        if (isCenter) masterPlaced = true;
                    }
                    endBCells.add(bp.immutable());
                }
            }
            // Fallback: if exact center was blocked, promote closest placed cell to master so 3D portal always renders!
            if (!masterPlaced && !endBCells.isEmpty()) {
                BlockPos best = endBCells.get(0);
                double bestD = best.distSqr(centerCand);
                for (BlockPos bp : endBCells) {
                    double d2 = bp.distSqr(centerCand);
                    if (d2 < bestD) { best = bp; bestD = d2; }
                }
                if (dest.getBlockEntity(best) instanceof BridgeVortexBlockEntity vbe) {
                    vbe.setup(sl.dimension(), worldPosition, 1, openId, vSize, ax, isSpace, true);
                }
            }

            syncRingCoilsLit(sl, lastScan);
            active(true);
            sl.playSound(null, worldPosition.above(3), SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1.0F, 0.85F);
            dest.playSound(null, destOrigin.above(1), SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 1.0F, 0.85F);
            logEvent("Открыт: " + destOrigin.toShortString());
            markDirtyAndSync();
            return true;
        }

        public void closeBridge(boolean cooling) {
            boolean wasOpen = vortexOpen;
            long closingId = openId;
            vortexOpen = false;
            openedTarget = null;
            remainingLife = shortageTicks = 0;
            holdEu = 0;

            if (level instanceof ServerLevel sl) {
                if (wasOpen && lastScan != null) {
                    for (BlockPos p : lastScan.interiorCells()) {
                        if (sl.hasChunkAt(p) && sl.getBlockState(p).is(SCContent8.BRIDGE_VORTEX.get())) {
                            if (sl.getBlockEntity(p) instanceof BridgeVortexBlockEntity vbe
                                    && vbe.getOpenId() != 0L && vbe.getOpenId() != closingId) continue;
                            sl.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                        }
                    }
                    syncRingCoilsLit(sl, lastScan);
                }
                if (endBDim != null && !endBCells.isEmpty() && sl.getServer() != null) {
                    ServerLevel dest = sl.getServer().getLevel(endBDim);
                    if (dest != null) {
                        for (BlockPos p : endBCells) {
                            if (dest.hasChunkAt(p) && dest.getBlockState(p).is(SCContent8.BRIDGE_VORTEX.get())) {
                                if (dest.getBlockEntity(p) instanceof BridgeVortexBlockEntity vbe
                                        && vbe.getOpenId() != 0L && vbe.getOpenId() != closingId) continue;
                                dest.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                            }
                        }
                    }
                }
                endBCells.clear();
                endBPos = null;
                endBDim = null;
                releaseForcedChunks(sl);
                if (wasOpen) {
                    sl.playSound(null, worldPosition.above(3), SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.9F, 0.55F);
                    logEvent("Портал закрыт");
                }
            }
            if (cooling) coolTicks = COOL_TICKS;
            active(false);
            markDirtyAndSync();
        }

        public boolean ownsVortexCell(BlockPos p) {
            return vortexOpen && ((lastScan != null && lastScan.interiorCells().contains(p)) || endBCells.contains(p));
        }

        /** Legacy 2-arg overload (defaults to End A -> End B). */
        public @Nullable Entity onEntityEnterVortex(ServerLevel sl, Entity e) {
            return onEntityEnterVortex(sl, e, 0);
        }

        /** Two-way teleport: end 0 (ring End A) -> End B; end 1 (destination End B) -> back to ring End A! */
        public @Nullable Entity onEntityEnterVortex(ServerLevel fromLevel, Entity e, int end) {
            if (!vortexOpen || BridgeCoreSC.isOnTeleportCooldown(e)) return null;
            if (lastScan == null && this.level instanceof ServerLevel ctrlSl) {
                rescan(ctrlSl);
            }
            boolean hasShield = lastScan != null ? lastScan.hasShield() : clientHasShield;
            boolean hasMass = lastScan != null ? lastScan.hasMass() : clientHasMass;
            int kind = lastScan != null ? lastScan.kind() : clientKind;
            Direction.Axis ringAx = lastScan != null ? lastScan.ringAxis() : clientAxis;
            if ((hasShield && e instanceof Enemy) || (!(e instanceof Player) && !hasMass)) return null;

            ServerLevel destLevel;
            BlockPos destPos;
            float exitYaw;

            if (end == 0) {
                // End A (ring) -> End B (destination)
                GlobalPos t = openedTarget != null ? openedTarget : getEffectiveTarget();
                if (t == null || (kind == GROUND && !t.dimension().equals(fromLevel.dimension()))) return null;
                destLevel = fromLevel.getServer().getLevel(t.dimension());
                if (destLevel == null) return null;
                BlockPos baseB = endBPos != null ? endBPos : t.pos();
                Direction outDir = (endBAxis == Direction.Axis.X) ? Direction.SOUTH : Direction.EAST;
                destPos = pickClearExit(destLevel, baseB, outDir);
                exitYaw = (endBAxis == Direction.Axis.X) ? 0.0F : -90.0F;
            } else {
                // End B (destination) -> Back to End A (ring)!
                if (!(this.level instanceof ServerLevel ctrlLevel)) return null;
                destLevel = ctrlLevel;
                BlockPos ringFloor = worldPosition.above(2);
                Direction outDir = (ringAx == Direction.Axis.X) ? Direction.SOUTH : Direction.EAST;
                destPos = pickClearExit(destLevel, ringFloor, outDir);
                exitYaw = (ringAx == Direction.Axis.X) ? 0.0F : -90.0F;
            }

            Entity moved = BridgeCoreSC.teleport(e, destLevel, Vec3.atBottomCenterOf(destPos), exitYaw);
            if (moved != null) {
                fromLevel.playSound(null, e.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.0F);
                destLevel.playSound(null, destPos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.0F);
            }
            return moved;
        }

        private static BlockPos pickClearExit(ServerLevel lvl, BlockPos center, Direction outDir) {
            BlockPos[] candidates = {
                    center.relative(outDir),
                    center.relative(outDir.getOpposite()),
                    center.relative(outDir).above(),
                    center.relative(outDir.getOpposite()).above(),
                    center,
                    center.above()
            };
            for (BlockPos c : candidates) {
                if (!lvl.getWorldBorder().isWithinBounds(c) || lvl.isOutsideBuildHeight(c)) continue;
                lvl.getChunk(c.getX() >> 4, c.getZ() >> 4);
                if (isExitCellFree(lvl, c)) return c;
            }
            return center;
        }

        private static boolean isExitCellFree(ServerLevel lvl, BlockPos p) {
            if (!lvl.getWorldBorder().isWithinBounds(p) || lvl.isOutsideBuildHeight(p)
                    || lvl.isOutsideBuildHeight(p.above()) || p.getY() <= lvl.getMinBuildHeight()) {
                return false;
            }
            BlockState s0 = lvl.getBlockState(p);
            BlockState s1 = lvl.getBlockState(p.above());
            return !s0.blocksMotion() && s0.getFluidState().isEmpty() && !s0.is(SCContent8.BRIDGE_VORTEX.get())
                    && !s1.blocksMotion() && s1.getFluidState().isEmpty() && !s1.is(SCContent8.BRIDGE_VORTEX.get())
                    && !lvl.getFluidState(p.below()).is(net.minecraft.tags.FluidTags.LAVA);
        }

        public static void serverTick(Level l, BlockPos p, BlockState s, BridgeControllerBlockEntity c) {
            if (!(l instanceof ServerLevel sl)) return;
            if (c.lastScan == null || sl.getGameTime() % 40 == 0) c.rescan(sl);
            if (c.vortexOpen && c.endBDim != null && c.endBPos != null && (!c.forcedA || !c.forcedB)
                    && sl.getServer() != null) {
                ServerLevel dest = sl.getServer().getLevel(c.endBDim);
                if (dest != null) c.forcePortalChunks(sl, dest, c.endBPos);
            }
            if (c.lastScan == null) return;
            for (BlockPos q : c.lastScan.energyPorts()) if (sl.hasChunkAt(q) && sl.getBlockEntity(q) instanceof BridgeEnergyPortBlockEntity port)
                c.addEnergyInternal(port.drainForController(c.getMaxEnergyStored() - c.energyStored));
            if (c.coolTicks > 0) {
                boolean fast = c.lastScan.hasCooler() && c.getGasAmount("liquid_helium") >= 1;
                if (fast && sl.getGameTime() % 4 == 0) c.gases[index("liquid_helium")]--;
                c.coolTicks = Math.max(0, c.coolTicks - (fast ? 3 : 1));
                c.heatPct = Math.max(0, c.coolTicks * 100 / COOL_TICKS);
                c.setChanged();
            } else if (c.heatPct > 0 && !c.vortexOpen && sl.getGameTime() % 20 == 0) {
                c.heatPct = Math.max(0, c.heatPct - 2);
                c.setChanged();
            }
            if (!c.vortexOpen) return;
            if (sl.getGameTime() % 40 == 0 && c.heatPct < 85) {
                c.heatPct = Math.min(85, c.heatPct + 2);
            }
            if (c.energyStored >= c.holdEu) { c.energyStored -= c.holdEu; c.shortageTicks = 0; }
            else c.shortageTicks++;
            if (--c.remainingLife <= 0 || c.shortageTicks >= 60) c.closeBridge(true);
            else c.setChanged();
        }

        public void dropLooseWorkingInventory(Level l, BlockPos p) {
            for (int i = 0; i < 2; i++) Containers.dropItemStack(l, p.getX(), p.getY(), p.getZ(), items.extractItem(i, Integer.MAX_VALUE, false));
        }

        @Override protected void writeSavedExtra(CompoundTag t) {
            t.putIntArray("Gases", gases);
            t.putInt("Ports", boundGasPorts);
            t.putInt("Caps", boundCapacitors);
            t.putInt("EPorts", boundEnergyPorts);
            t.putLong("Calibration", calibratedSig);
            t.putInt("Cooling", coolTicks);
            t.putInt("HeatPct", heatPct);
            t.putInt("WearPct", wearPct);
            t.putInt("StabPct", stabilityPct);
            t.putString("Label", targetLabel);
            t.putString("BridgeName", bridgeName);
            t.putString("OwnerName", ownerName);
            t.putBoolean("AccessPub", accessPublic);
            t.putBoolean("AutoY", targetAutoY);
            if (customTarget != null) {
                t.putString("Dim", customTarget.dimension().location().toString());
                t.putLong("Target", customTarget.pos().asLong());
            }
            ListTag bmList = new ListTag();
            for (Bookmark bm : bookmarks) {
                CompoundTag bt = new CompoundTag();
                bt.putString("N", bm.name());
                bt.putInt("X", bm.x());
                bt.putInt("Y", bm.y());
                bt.putInt("Z", bm.z());
                bt.putString("D", bm.dim().location().toString());
                bmList.add(bt);
            }
            t.put("Bookmarks", bmList);
            ListTag jList = new ListTag();
            for (String line : journal) jList.add(StringTag.valueOf(line));
            t.put("Journal", jList);
        }

        @Override protected void readSavedExtra(CompoundTag t) {
            boundGasPorts = Math.max(1, t.getInt("Ports"));
            boundCapacitors = Math.max(0, t.getInt("Caps"));
            boundEnergyPorts = Math.max(0, t.getInt("EPorts"));
            int[] a = t.getIntArray("Gases");
            for (int i = 0; i < 6; i++) gases[i] = i < a.length ? Math.max(0, a[i]) : 0;
            calibratedSig = t.getLong("Calibration");
            coolTicks = Math.max(0, t.getInt("Cooling"));
            heatPct = Math.clamp(t.getInt("HeatPct"), 0, 100);
            wearPct = Math.clamp(t.getInt("WearPct"), 0, 100);
            stabilityPct = t.contains("StabPct") ? Math.clamp(t.getInt("StabPct"), 0, 100) : 100;
            targetLabel = t.getString("Label");
            bridgeName = t.getString("BridgeName");
            ownerName = t.getString("OwnerName");
            accessPublic = !t.contains("AccessPub") || t.getBoolean("AccessPub");
            targetAutoY = t.getBoolean("AutoY");
            ResourceLocation id = ResourceLocation.tryParse(t.getString("Dim"));
            customTarget = id == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, id), BlockPos.of(t.getLong("Target")));
            bookmarks.clear();
            ListTag bmList = t.getList("Bookmarks", Tag.TAG_COMPOUND);
            for (int i = 0; i < bmList.size(); i++) {
                CompoundTag bt = bmList.getCompound(i);
                ResourceLocation d = ResourceLocation.tryParse(bt.getString("D"));
                ResourceKey<Level> rk = d == null ? Level.OVERWORLD : ResourceKey.create(Registries.DIMENSION, d);
                bookmarks.add(new Bookmark(bt.getString("N"), bt.getInt("X"), bt.getInt("Y"), bt.getInt("Z"), rk));
            }
            journal.clear();
            ListTag jList = t.getList("Journal", Tag.TAG_STRING);
            for (int i = 0; i < jList.size(); i++) journal.add(jList.getString(i));
        }

        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r);
            writeSavedExtra(t);
            t.put("Items", items.serializeNBT(r));
            t.putBoolean("Open", vortexOpen);
            t.putLong("OpenId", openId);
            t.putInt("Life", remainingLife);
            t.putLong("Hold", holdEu);
            t.putInt("Shortage", shortageTicks);
            t.putBoolean("ScanValid", isClientValid());
            t.putInt("ScanKind", getSyncedKind());
            t.putInt("ScanSize", getSyncedRingSize());
            t.putInt("ScanAxis", getSyncedAxis() == Direction.Axis.Z ? 1 : 0);
            t.putInt("ScanStab", getSyncedStabilisers());
            int flags = (hasNav() ? 1 : 0) | (hasMass() ? 2 : 0) | (hasCooler() ? 4 : 0) | (hasShield() ? 8 : 0);
            t.putInt("ScanFlags", flags);
            t.putString("ScanProblem", getProblemKey());
            if (openedTarget != null) {
                t.putString("OpenDim", openedTarget.dimension().location().toString());
                t.putLong("OpenTarget", openedTarget.pos().asLong());
            }
            if (endBDim != null && endBPos != null) {
                t.putString("EndBDim", endBDim.location().toString());
                t.putLong("EndBPos", endBPos.asLong());
                t.putInt("EndBAxis", endBAxis == Direction.Axis.Z ? 1 : 0);
                t.putInt("EndBSize", endBSize);
                long[] packedCells = new long[endBCells.size()];
                for (int i = 0; i < endBCells.size(); i++) packedCells[i] = endBCells.get(i).asLong();
                t.putLongArray("EndBCells", packedCells);
            }
            if (forcedA) {
                t.putBoolean("ForcedA", true);
                t.putInt("ForcedACx", forcedACx);
                t.putInt("ForcedACz", forcedACz);
            }
            if (forcedB && forcedBDim != null) {
                t.putBoolean("ForcedB", true);
                t.putString("ForcedBDim", forcedBDim.location().toString());
                t.putInt("ForcedBCx", forcedBCx);
                t.putInt("ForcedBCz", forcedBCz);
                if (forcedBOwnerPos != null) t.putLong("ForcedBOwner", forcedBOwnerPos.asLong());
            }
        }

        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            readSavedExtra(t);
            super.loadAdditional(t, r);
            if (t.contains("Items")) BlockEntityEnergyBase.deserializeFixedInventory(items, r, t.getCompound("Items"));
            vortexOpen = t.getBoolean("Open");
            openId = t.getLong("OpenId");
            remainingLife = t.getInt("Life");
            holdEu = Math.max(0, t.getLong("Hold"));
            clientValid = t.getBoolean("ScanValid");
            clientKind = t.getInt("ScanKind");
            int sz = t.getInt("ScanSize");
            clientRingSize = (sz == SPACE_RING ? SPACE_RING : GROUND_RING);
            clientAxis = t.getInt("ScanAxis") == 1 ? Direction.Axis.Z : Direction.Axis.X;
            clientStabilisers = Math.clamp(t.getInt("ScanStab"), 0, 4);
            int flags = t.getInt("ScanFlags");
            clientHasNav = (flags & 1) != 0;
            clientHasMass = (flags & 2) != 0;
            clientHasCooler = (flags & 4) != 0;
            clientHasShield = (flags & 8) != 0;
            clientProblem = t.getString("ScanProblem");
            ResourceLocation od = ResourceLocation.tryParse(t.getString("OpenDim"));
            openedTarget = od == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, od), BlockPos.of(t.getLong("OpenTarget")));
            ResourceLocation bd = ResourceLocation.tryParse(t.getString("EndBDim"));
            endBDim = bd == null ? null : ResourceKey.create(Registries.DIMENSION, bd);
            endBPos = t.contains("EndBPos") ? BlockPos.of(t.getLong("EndBPos")) : null;
            endBAxis = t.getInt("EndBAxis") == 1 ? Direction.Axis.Z : Direction.Axis.X;
            endBSize = Math.max(1, t.contains("EndBSize") ? t.getInt("EndBSize") : 3);
            endBCells.clear();
            for (long lp : t.getLongArray("EndBCells")) endBCells.add(BlockPos.of(lp));
            shortageTicks = t.getInt("Shortage");
            forcedA = t.getBoolean("ForcedA");
            forcedACx = t.getInt("ForcedACx");
            forcedACz = t.getInt("ForcedACz");
            forcedB = t.getBoolean("ForcedB");
            ResourceLocation fbd = ResourceLocation.tryParse(t.getString("ForcedBDim"));
            forcedBDim = fbd == null ? null : ResourceKey.create(Registries.DIMENSION, fbd);
            forcedBCx = t.getInt("ForcedBCx");
            forcedBCz = t.getInt("ForcedBCz");
            forcedBOwnerPos = t.contains("ForcedBOwner") ? BlockPos.of(t.getLong("ForcedBOwner")) : null;
            lastScan = null;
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
