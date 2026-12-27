package com.sc.blockentity;

import com.sc.energy.*;
import com.sc.item.ItemTubeSpeedSC;
import com.sc.logistics.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

import static com.sc.logistics.ConduitKind.*;

public class BlockEntityConduitBundleSC extends BlockEntityBaseSC
        implements ICableNodeSC, IPipeNodeSC, ITubeNodeSC {

    public static final int MAX_FILTER_SLOTS = 16;

    private static final Direction[] SIDES = Direction.values();
    private static final int SIDE_COUNT = 6;
    private static final int SLOT_COUNT = 18;
    private static final int TANK_CAPACITY = 4000;
    private static final int TANK_SYNC_THRESHOLD = 200;
    private static final int MAX_SPEED_UPGRADES = 15;

    @Nullable private CableType cable;
    @Nullable private PipeType pipe;
    private boolean tube;

    private final byte[] modes = new byte[SLOT_COUNT];
    private final byte[] redstone = new byte[SLOT_COUNT];

    private final ItemStack[][] tubeFilters =
            new ItemStack[SIDE_COUNT][MAX_FILTER_SLOTS];
    private final boolean[] tubeBlacklist = new boolean[SIDE_COUNT];
    private final boolean[] tubeMatchNbt = new boolean[SIDE_COUNT];

    private final FluidStack[][] pipeFilters =
            new FluidStack[SIDE_COUNT][MAX_FILTER_SLOTS];
    private final boolean[] pipeBlacklist = new boolean[SIDE_COUNT];

    private int corrosionTicks;
    private boolean corrodedThisTick;
    private boolean powered;
    private boolean registered;
    private int roundRobin;
    private int pipeIdleCooldown;
    private final int[] tubeIdleCooldown = new int[SIDE_COUNT];
    private boolean loading;

    private FluidStack lastSyncedFluid = FluidStack.EMPTY;

    private final ItemStackHandler speedUpgrades =
            new ItemStackHandler(SIDE_COUNT) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof ItemTubeSpeedSC;
        }

        @Override
        public int getSlotLimit(int slot) {
            return MAX_SPEED_UPGRADES;
        }

        @Override
        protected void onContentsChanged(int slot) {
            if (!loading && level != null && !level.isClientSide) {
                markDirtyAndSync();
            }
        }
    };

    private final FluidTank pipeTank = new FluidTank(TANK_CAPACITY) {
        @Override
        protected void onContentsChanged() {
            if (loading || level == null || level.isClientSide) {
                return;
            }

            FluidStack current = getFluid();

            boolean emptyChanged =
                    current.isEmpty() != lastSyncedFluid.isEmpty();

            boolean typeChanged = !current.isEmpty()
                    && !lastSyncedFluid.isEmpty()
                    && !FluidStack.isSameFluid(current, lastSyncedFluid);

            boolean amountChanged =
                    Math.abs(current.getAmount() - lastSyncedFluid.getAmount())
                            >= TANK_SYNC_THRESHOLD;

            if (emptyChanged || typeChanged || amountChanged) {
                markDirtyAndSync();
            } else {
                setChanged();
            }
        }
    };

    private boolean suppressDrops;

    public BlockEntityConduitBundleSC(BlockEntityType<?> type,
                                      BlockPos pos, BlockState state) {
        super(type, pos, state);
        resetFilters();
    }

    public void suppressDropsOnRemove() {
        this.suppressDrops = true;
    }

    public boolean isSuppressDrops() {
        return suppressDrops;
    }

    private static int index(ConduitKind kind, Direction side) {
        return kind.ordinal() * SIDE_COUNT + side.get3DDataValue();
    }

    private static boolean isValidFilterSlot(int slot) {
        return slot >= 0 && slot < MAX_FILTER_SLOTS;
    }

    private void resetChannel(ConduitKind kind) {
        int start = kind.ordinal() * SIDE_COUNT;
        Arrays.fill(modes, start, start + SIDE_COUNT, (byte) 0);
        Arrays.fill(redstone, start, start + SIDE_COUNT, (byte) 0);
    }

    private void resetFilters() {
        for (int d = 0; d < SIDE_COUNT; d++) {
            Arrays.fill(tubeFilters[d], ItemStack.EMPTY);
            Arrays.fill(pipeFilters[d], FluidStack.EMPTY);
        }

        Arrays.fill(tubeBlacklist, false);
        Arrays.fill(tubeMatchNbt, false);
        Arrays.fill(pipeBlacklist, false);
    }

    @Override
    public void markDirtyAndSync() {
        if (loading) return;

        if (level != null && !level.isClientSide) {
            lastSyncedFluid = pipeTank.getFluid().copy();
        }

        super.markDirtyAndSync();
    }

    @Nullable
    public CableType getCable() {
        return cable;
    }

    @Override
    @Nullable
    public CableType getCableType() {
        return cable;
    }

    public boolean addCable(CableType type) {
        if (cable != null || type == null) return false;

        cable = type;
        resetChannel(CABLE);
        registerCable();
        invalidateAll();
        return true;
    }

    @Nullable
    public CableType removeCable() {
        CableType old = cable;
        if (old == null) return null;

        unregisterCable();
        cable = null;
        resetChannel(CABLE);
        invalidateAll();
        return old;
    }

    @Override
    @Nullable
    public PipeType getPipeType() {
        return pipe;
    }

    public FluidStack getPipeFluid() {
        return pipeTank.getFluid().copy();
    }

    public boolean addPipe(PipeType type) {
        if (pipe != null || type == null) return false;

        pipe = type;
        corrosionTicks = 0;
        corrodedThisTick = false;
        resetChannel(PIPE);
        invalidateAll();
        return true;
    }

    @Nullable
    public PipeType removePipe() {
        PipeType old = pipe;
        if (old == null) return null;

        pipe = null;
        corrosionTicks = 0;
        corrodedThisTick = false;
        resetChannel(PIPE);

        for (int d = 0; d < SIDE_COUNT; d++) {
            Arrays.fill(pipeFilters[d], FluidStack.EMPTY);
            pipeBlacklist[d] = false;
        }

        pipeTank.setFluid(FluidStack.EMPTY);
        invalidateAll();
        return old;
    }

    @Override
    public boolean hasTube() {
        return tube;
    }

    public boolean addTube() {
        if (tube) return false;

        tube = true;
        resetChannel(TUBE);
        invalidateAll();
        return true;
    }

    public boolean removeTube() {
        if (!tube) return false;

        tube = false;
        resetChannel(TUBE);

        for (int d = 0; d < SIDE_COUNT; d++) {
            Arrays.fill(tubeFilters[d], ItemStack.EMPTY);
            tubeBlacklist[d] = false;
            tubeMatchNbt[d] = false;
            tubeIdleCooldown[d] = 0;
        }
        for (int slot = 0; slot < speedUpgrades.getSlots(); slot++) {
            speedUpgrades.setStackInSlot(slot, ItemStack.EMPTY);
        }

        invalidateAll();
        return true;
    }

    public void importPipeState(FluidStack fluid, int corrosion) {
        if (pipe == null) return;
        if (fluid != null && !fluid.isEmpty()) {
            pipeTank.setFluid(fluid.copyWithAmount(Math.min(fluid.getAmount(), TANK_CAPACITY)));
            lastSyncedFluid = pipeTank.getFluid().copy();
        }
        corrosionTicks = pipe.isChemicallyResistant() ? 0 : Math.max(0, corrosion);
        markDirtyAndSync();
    }

    public void importCableBlockedSides(int mask) {
        if (cable == null) return;
        for (Direction side : SIDES) {
            if ((mask & (1 << side.ordinal())) != 0) {
                setMode(CABLE, side, ConduitMode.OFF);
            }
        }
    }

    public FluidTank getInternalPipeTank() {
        return pipeTank;
    }

    public boolean hasChannel(ConduitKind kind) {
        return switch (kind) {
            case CABLE -> cable != null;
            case PIPE -> pipe != null;
            case TUBE -> tube;
        };
    }

    public boolean addChannel(ConduitKind kind, @Nullable CableType cableType, @Nullable PipeType pipeType) {
        return switch (kind) {
            case CABLE -> addCable(cableType);
            case PIPE -> addPipe(pipeType);
            case TUBE -> addTube();
        };
    }

    public boolean isEmpty() {
        return cable == null && pipe == null && !tube;
    }

    public ConduitMode getMode(ConduitKind kind, Direction side) {
        return ConduitMode.of(modes[index(kind, side)]);
    }

    public void setMode(ConduitKind kind, Direction side, ConduitMode mode) {
        int i = index(kind, side);
        if (modes[i] == mode.ordinal()) return;

        modes[i] = (byte) mode.ordinal();
        invalidateAll();
    }

    public ConduitMode cycleMode(ConduitKind kind, Direction side,
                                 boolean hasTarget) {
        ConduitMode next = getMode(kind, side).next(kind, hasTarget);
        setMode(kind, side, next);
        return next;
    }

    public int getRedstoneMode(ConduitKind kind, Direction side) {
        return redstone[index(kind, side)];
    }

    public void cycleRedstoneMode(ConduitKind kind, Direction side) {
        int i = index(kind, side);
        redstone[i] = (byte) ((redstone[i] + 1) % 3);
        invalidateAll();
    }

    public boolean sideRedstoneAllows(ConduitKind kind, Direction side) {
        int mode = getRedstoneMode(kind, side);
        if (mode == 0) return true;

        boolean signal = level != null
                && level.hasNeighborSignal(worldPosition);

        return mode == 1 ? signal : !signal;
    }

    public ItemStackHandler getSpeedUpgrades() {
        return speedUpgrades;
    }

    public ItemStackHandler getAttachmentInventory() {
        return speedUpgrades;
    }

    public int getSpeedUpgradeCount(Direction side) {
        ItemStack stack =
                speedUpgrades.getStackInSlot(side.get3DDataValue());

        return stack.getItem() instanceof ItemTubeSpeedSC
                ? Math.min(MAX_SPEED_UPGRADES, stack.getCount())
                : 0;
    }

    public ItemStack getTubeFilter(Direction side, int slot) {
        if (!isValidFilterSlot(slot)) return ItemStack.EMPTY;

        return tubeFilters[side.get3DDataValue()][slot].copy();
    }

    public void setTubeFilter(Direction side, int slot, ItemStack sample) {
        if (!isValidFilterSlot(slot)) return;

        int d = side.get3DDataValue();

        tubeFilters[d][slot] = sample == null || sample.isEmpty()
                ? ItemStack.EMPTY
                : sample.copyWithCount(1);

        markDirtyAndSync();
    }

    public void clearTubeFilter(Direction side) {
        Arrays.fill(tubeFilters[side.get3DDataValue()], ItemStack.EMPTY);
        markDirtyAndSync();
    }

    public boolean isTubeBlacklist(Direction side) {
        return tubeBlacklist[side.get3DDataValue()];
    }

    public void setTubeBlacklist(Direction side, boolean bl) {
        int d = side.get3DDataValue();
        if (tubeBlacklist[d] == bl) return;

        tubeBlacklist[d] = bl;
        markDirtyAndSync();
    }

    public boolean isTubeMatchNbt(Direction side) {
        return tubeMatchNbt[side.get3DDataValue()];
    }

    public void setTubeMatchNbt(Direction side, boolean match) {
        int d = side.get3DDataValue();
        if (tubeMatchNbt[d] == match) return;

        tubeMatchNbt[d] = match;
        markDirtyAndSync();
    }

    public FluidStack getPipeFilter(Direction side, int slot) {
        if (!isValidFilterSlot(slot)) return FluidStack.EMPTY;

        return pipeFilters[side.get3DDataValue()][slot].copy();
    }

    public void setPipeFilter(Direction side, int slot, FluidStack sample) {
        if (!isValidFilterSlot(slot)) return;

        int d = side.get3DDataValue();

        pipeFilters[d][slot] = sample == null || sample.isEmpty()
                ? FluidStack.EMPTY
                : sample.copyWithAmount(1000);

        markDirtyAndSync();
    }

    public void clearPipeFilter(Direction side) {
        Arrays.fill(pipeFilters[side.get3DDataValue()], FluidStack.EMPTY);
        markDirtyAndSync();
    }

    public boolean isPipeBlacklist(Direction side) {
        return pipeBlacklist[side.get3DDataValue()];
    }

    public void setPipeBlacklist(Direction side, boolean bl) {
        int d = side.get3DDataValue();
        if (pipeBlacklist[d] == bl) return;

        pipeBlacklist[d] = bl;
        markDirtyAndSync();
    }

    public boolean isBlacklist(ConduitKind kind, Direction side) {
        return switch (kind) {
            case CABLE -> false;
            case PIPE -> isPipeBlacklist(side);
            case TUBE -> isTubeBlacklist(side);
        };
    }

    public int getFilterCount(ConduitKind kind, Direction side) {
        int d = side.get3DDataValue();
        int count = 0;

        switch (kind) {
            case CABLE -> {
                return 0;
            }
            case PIPE -> {
                for (FluidStack filter : pipeFilters[d]) {
                    if (!filter.isEmpty()) count++;
                }
            }
            case TUBE -> {
                for (ItemStack filter : tubeFilters[d]) {
                    if (!filter.isEmpty()) count++;
                }
            }
        }

        return count;
    }

    private void invalidateAll() {
        if (level != null) {
            level.invalidateCapabilities(worldPosition);

            if (level instanceof ServerLevel server) {
                server.updateNeighborsAt(worldPosition, getBlockState().getBlock());
                EnergyNetSC.instance().invalidate(server);
            }
        }

        markDirtyAndSync();
    }

    private void registerCable() {
        if (!registered && cable != null
                && level instanceof ServerLevel server) {
            EnergyNetSC.instance().addNode(server, worldPosition);
            registered = true;
        }
    }

    private void unregisterCable() {
        if (registered && level instanceof ServerLevel server) {
            EnergyNetSC.instance().removeNode(server, worldPosition);
            registered = false;
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        registerCable();
        powered = level != null && level.hasNeighborSignal(worldPosition);
    }

    @Override
    public void setRemoved() {
        unregisterCable();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        unregisterCable();
        super.onChunkUnloaded();
    }

    @Override
    public BlockPos getCablePos() {
        return worldPosition;
    }

    @Override
    public boolean canCableConnect(Direction side) {
        return cable != null && getMode(CABLE, side).isConnected()
                && sideRedstoneAllows(CABLE, side);
    }

    @Override
    public void burnOutCable(String reason) {
        if (!(level instanceof ServerLevel server)
                || removeCable() == null) return;

        server.invalidateCapabilities(worldPosition);
        server.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        if (isEmpty()) server.removeBlock(worldPosition, false);
    }

    @Nullable
    public ICableNodeSC getCableCapability(@Nullable Direction side) {
        return cable != null && (side == null || canCableConnect(side))
                ? this : null;
    }

    @Override
    public boolean canPipeConnect(Direction side) {
        return pipe != null && getPipeMode(side).isConnected();
    }

    @Override
    public ConduitMode getPipeMode(Direction side) {
        return sideRedstoneAllows(PIPE, side)
                ? getMode(PIPE, side)
                : ConduitMode.OFF;
    }

    @Override
    public boolean allowsPipeFluid(Direction side, FluidStack fluid) {
        int d = side.get3DDataValue();
        boolean hasFilters = false;
        boolean matched = false;

        for (FluidStack f : pipeFilters[d]) {
            if (f.isEmpty()) continue;

            hasFilters = true;

            if (FluidStack.isSameFluid(f, fluid)) {
                matched = true;
                break;
            }
        }

        if (!hasFilters) return true;

        return pipeBlacklist[d] ? !matched : matched;
    }

    private final IFluidHandler pipeCapabilityAll = new IFluidHandler() {
        @Override
        public int getTanks() {
            return pipeTank.getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? pipeTank.getFluid().copy() : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? pipeTank.getCapacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && pipeTank.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return pipeTank.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return pipeTank.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return pipeTank.drain(maxDrain, action);
        }
    };

    @Nullable
    public IFluidHandler getFluidCapability(@Nullable Direction side) {
        if (pipe == null
                || (side != null && !getPipeMode(side).inserts(PIPE))) {
            return null;
        }

        if (side == null) {
            return pipeCapabilityAll;
        }

        return new IFluidHandler() {
            @Override
            public int getTanks() {
                return pipeTank.getTanks();
            }

            @Override
            public FluidStack getFluidInTank(int tank) {
                return tank == 0 ? pipeTank.getFluid().copy() : FluidStack.EMPTY;
            }

            @Override
            public int getTankCapacity(int tank) {
                return tank == 0 ? pipeTank.getCapacity() : 0;
            }

            @Override
            public boolean isFluidValid(int tank, FluidStack stack) {
                return tank == 0
                        && pipe != null
                        && getPipeMode(side).inserts(PIPE)
                        && allowsPipeFluid(side, stack)
                        && pipeTank.isFluidValid(tank, stack);
            }

            @Override
            public int fill(FluidStack resource, FluidAction action) {
                if (pipe == null
                        || resource.isEmpty()
                        || !getPipeMode(side).inserts(PIPE)
                        || !allowsPipeFluid(side, resource)) {
                    return 0;
                }

                return pipeTank.fill(resource, action);
            }

            @Override
            public FluidStack drain(FluidStack resource, FluidAction action) {
                return FluidStack.EMPTY;
            }

            @Override
            public FluidStack drain(int maxDrain, FluidAction action) {
                return FluidStack.EMPTY;
            }
        };
    }

    @Override
    public boolean canTubeConnect(Direction side) {
        return tube && getTubeMode(side).isConnected();
    }

    @Override
    public ConduitMode getTubeMode(Direction side) {
        return sideRedstoneAllows(TUBE, side)
                ? getMode(TUBE, side)
                : ConduitMode.OFF;
    }

    @Override
    public boolean allowsTubeItem(Direction side, ItemStack stack) {
        int d = side.get3DDataValue();
        boolean hasFilters = false;
        boolean matched = false;
        boolean matchNbt = tubeMatchNbt[d];

        for (ItemStack f : tubeFilters[d]) {
            if (f.isEmpty()) continue;

            hasFilters = true;

            if (matchNbt
                    ? ItemStack.isSameItemSameComponents(f, stack)
                    : ItemStack.isSameItem(f, stack)) {
                matched = true;
                break;
            }
        }

        if (!hasFilters) return true;

        return tubeBlacklist[d] ? !matched : matched;
    }

    public int getCorrosionTicks() {
        return corrosionTicks;
    }

    private static boolean isCorrosive(FluidStack fluid) {
        return !fluid.isEmpty()
                && com.sc.fluid.CorrosiveFluids.isCorrosive(fluid.getFluid());
    }

    @Override
    public void notifyFluidPassed(FluidStack fluid) {
        if (pipe != null && !pipe.isChemicallyResistant()
                && isCorrosive(fluid)) {
            corrodedThisTick = true;
        }
    }

    private void tickCorrosion(ServerLevel server, boolean exposed) {
        if (pipe == null || pipe.isChemicallyResistant()) {
            corrodedThisTick = false;
            return;
        }

        boolean hit = exposed || corrodedThisTick;
        corrodedThisTick = false;

        if (!hit) return;

        corrosionTicks++;
        setChanged();

        if (corrosionTicks < PipeType.CORROSION_TICKS) return;

        removePipe();

        server.invalidateCapabilities(worldPosition);
        server.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        server.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.8F, 1.4F);

        if (isEmpty()) server.removeBlock(worldPosition, false);
    }

    public boolean isVisuallyConnected(ConduitKind kind, Direction dir) {
        if (level == null || !hasChannel(kind)
                || !getMode(kind, dir).isConnected()) {
            return false;
        }

        BlockPos next = worldPosition.relative(dir);
        if (!level.hasChunkAt(next)) return false;

        Direction face = dir.getOpposite();
        BlockEntity neighbor = level.getBlockEntity(next);

        return switch (kind) {
            case CABLE -> neighbor instanceof BlockEntityConduitBundleSC b
                    ? b.getCableType() == cable && b.getMode(CABLE, face).isConnected()
                    : (neighbor instanceof ICableNodeSC node
                            ? node.getCableType() == cable && node.canCableConnect(face)
                            : level.getCapability(
                                    com.sc.capability.SCCapabilities.EU_BLOCK,
                                    next, face) != null);

            case PIPE -> neighbor instanceof BlockEntityConduitBundleSC b
                    ? b.getPipeType() == pipe && b.getMode(PIPE, face).isConnected()
                    : (neighbor instanceof IPipeNodeSC node
                            ? node.getPipeType() == pipe && node.canPipeConnect(face)
                            : level.getCapability(
                                    Capabilities.FluidHandler.BLOCK,
                                    next, face) != null);

            case TUBE -> neighbor instanceof BlockEntityConduitBundleSC b
                    ? b.hasTube() && b.getMode(TUBE, face).isConnected()
                    : (neighbor instanceof ITubeNodeSC node
                            ? node.hasTube() && node.canTubeConnect(face)
                            : level.getCapability(
                                    Capabilities.ItemHandler.BLOCK,
                                    next, face) != null);
        };
    }

    public boolean hasConnector(ConduitKind kind, Direction dir) {
        if (level == null || !isVisuallyConnected(kind, dir)) {
            return false;
        }

        BlockEntity neighbor =
                level.getBlockEntity(worldPosition.relative(dir));

        return switch (kind) {
            case CABLE -> !(neighbor instanceof ICableNodeSC node
                    && node.getCableType() == cable);

            case PIPE -> !(neighbor instanceof IPipeNodeSC node
                    && node.getPipeType() == pipe);

            case TUBE -> !(neighbor instanceof ITubeNodeSC node
                    && node.hasTube());
        };
    }

    public boolean hasLiveBareCable(ServerLevel server) {
        return cable == CableType.COPPER_BARE
                && EnergyNetSC.instance().isBareCableLive(
                        server, worldPosition);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state,
                                  BlockEntityConduitBundleSC be) {
        if (!(level instanceof ServerLevel server) || be.isRemoved()) {
            return;
        }

        boolean signal = server.hasNeighborSignal(pos);

        if (signal != be.powered) {
            be.powered = signal;
            be.pipeIdleCooldown = 0;
            Arrays.fill(be.tubeIdleCooldown, 0);
            be.invalidateAll();
        }

        int seed = be.roundRobin++;

        if (be.pipe != null) {
            boolean exposed = isCorrosive(be.pipeTank.getFluid());
            if (!be.pipeTank.isEmpty()) {
                be.pipeIdleCooldown = 0;
            }
            if (be.pipeIdleCooldown > 0) {
                be.pipeIdleCooldown--;
            } else {
                int initialBudget = be.pipe.throughput();
                int budget = initialBudget;

                if (!be.pipeTank.isEmpty()) {
                    budget -= LogisticsRouterSC.pushInternalFluid(
                            server, pos, be, be.pipeTank, budget, seed);
                }

                for (int i = 0; i < SIDE_COUNT && budget > 0; i++) {
                    Direction side = SIDES[Math.floorMod(seed + i, SIDE_COUNT)];

                    if (!be.getPipeMode(side).extracts(PIPE)) continue;

                    budget -= LogisticsRouterSC.routeFluidFrom(
                            server, pos, be, side, budget,
                            f -> be.allowsPipeFluid(side, f), seed);
                }

                if (budget == initialBudget && be.pipeTank.isEmpty()) {
                    be.pipeIdleCooldown = 4;
                }
            }

            be.tickCorrosion(server, exposed);

            if (be.isRemoved()) return;
        }

        if (!be.tube) return;

        for (Direction side : SIDES) {
            int d = side.get3DDataValue();
            if (!be.getTubeMode(side).extracts(TUBE)) {
                be.tubeIdleCooldown[d] = 0;
                continue;
            }
            if (be.tubeIdleCooldown[d] > 0) {
                be.tubeIdleCooldown[d]--;
                continue;
            }

            int maxItems = Math.min(ItemTubeSpeedSC.MAX_ITEMS,
                    4 + ItemTubeSpeedSC.ITEMS_PER_UPGRADE
                            * be.getSpeedUpgradeCount(side));

            int moved = LogisticsRouterSC.routeItemsFrom(
                    server, pos, be, side, maxItems,
                    s -> be.allowsTubeItem(side, s), seed);
            if (moved == 0) {
                be.tubeIdleCooldown[d] = 4;
            }
        }
    }

    private static byte[] encodeFlags(boolean[] flags) {
        byte[] result = new byte[SIDE_COUNT];

        for (int d = 0; d < SIDE_COUNT; d++) {
            result[d] = (byte) (flags[d] ? 1 : 0);
        }

        return result;
    }

    private static void decodeFlags(byte[] saved, boolean[] flags) {
        for (int d = 0; d < SIDE_COUNT; d++) {
            flags[d] = d < saved.length && saved[d] != 0;
        }
    }

    private ListTag saveTubeFilters(HolderLookup.Provider registries) {
        ListTag list = new ListTag();

        for (int d = 0; d < SIDE_COUNT; d++) {
            for (int slot = 0; slot < MAX_FILTER_SLOTS; slot++) {
                ItemStack sample = tubeFilters[d][slot];
                if (sample.isEmpty()) continue;

                CompoundTag entry = new CompoundTag();
                entry.putInt("Side", d);
                entry.putInt("Slot", slot);
                entry.put("Stack", sample.save(registries));
                list.add(entry);
            }
        }

        return list;
    }

    private ListTag savePipeFilters(HolderLookup.Provider registries) {
        ListTag list = new ListTag();

        for (int d = 0; d < SIDE_COUNT; d++) {
            for (int slot = 0; slot < MAX_FILTER_SLOTS; slot++) {
                FluidStack sample = pipeFilters[d][slot];
                if (sample.isEmpty()) continue;

                CompoundTag entry = new CompoundTag();
                entry.putInt("Side", d);
                entry.putInt("Slot", slot);
                entry.put("Stack", sample.save(registries));
                list.add(entry);
            }
        }

        return list;
    }

    private void loadTubeFilters(ListTag list,
                                 HolderLookup.Provider registries) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);

            if (!entry.contains("Side", Tag.TAG_ANY_NUMERIC)
                    || !entry.contains("Slot", Tag.TAG_ANY_NUMERIC)
                    || !entry.contains("Stack", Tag.TAG_COMPOUND)) {
                continue;
            }

            int d = entry.getInt("Side");
            int slot = entry.getInt("Slot");

            if (d < 0 || d >= SIDE_COUNT || !isValidFilterSlot(slot)) {
                continue;
            }

            ItemStack sample = ItemStack.parseOptional(
                    registries, entry.getCompound("Stack"));

            if (!sample.isEmpty()) {
                tubeFilters[d][slot] = sample.copyWithCount(1);
            }
        }
    }

    private void loadPipeFilters(ListTag list,
                                 HolderLookup.Provider registries) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);

            if (!entry.contains("Side", Tag.TAG_ANY_NUMERIC)
                    || !entry.contains("Slot", Tag.TAG_ANY_NUMERIC)
                    || !entry.contains("Stack", Tag.TAG_COMPOUND)) {
                continue;
            }

            int d = entry.getInt("Side");
            int slot = entry.getInt("Slot");

            if (d < 0 || d >= SIDE_COUNT || !isValidFilterSlot(slot)) {
                continue;
            }

            FluidStack sample = FluidStack.parseOptional(
                    registries, entry.getCompound("Stack"));

            if (!sample.isEmpty()) {
                pipeFilters[d][slot] = sample.copyWithAmount(1000);
            }
        }
    }

    private void loadSpeedUpgrades(CompoundTag tag,
                                   HolderLookup.Provider registries) {
        for (int d = 0; d < SIDE_COUNT; d++) {
            speedUpgrades.setStackInSlot(d, ItemStack.EMPTY);
        }

        CompoundTag inventory;
        int offset;

        if (tag.contains("SpeedUpgrades", Tag.TAG_COMPOUND)) {
            inventory = tag.getCompound("SpeedUpgrades");
            offset = 0;
        } else if (tag.contains("Attachments", Tag.TAG_COMPOUND)) {
            inventory = tag.getCompound("Attachments");

            if (inventory.getInt("Size") < SLOT_COUNT) return;

            offset = 12;
        } else {
            return;
        }

        ListTag items = inventory.getList("Items", Tag.TAG_COMPOUND);

        for (int i = 0; i < items.size(); i++) {
            CompoundTag entry = items.getCompound(i);

            if (!entry.contains("Slot", Tag.TAG_ANY_NUMERIC)) continue;

            int originalSlot = entry.getInt("Slot");

            if (originalSlot < offset
                    || originalSlot >= offset + SIDE_COUNT) {
                continue;
            }

            int d = originalSlot - offset;

            ItemStack stack = ItemStack.parseOptional(registries, entry);

            if (stack.isEmpty() || !speedUpgrades.isItemValid(d, stack)) {
                continue;
            }

            speedUpgrades.setStackInSlot(d, stack.copyWithCount(
                    Math.min(stack.getCount(), MAX_SPEED_UPGRADES)));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag,
                                  HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);

        if (cable != null) tag.putString("Cable", cable.name());
        if (pipe != null) tag.putString("Pipe", pipe.name());

        tag.putBoolean("Tube", tube);
        tag.putByteArray("Modes", modes.clone());
        tag.putByteArray("Redstone", redstone.clone());
        tag.putInt("Corrosion", corrosionTicks);

        tag.put("TubeFilters", saveTubeFilters(registries));
        tag.putByteArray("TubeBlacklist", encodeFlags(tubeBlacklist));
        tag.putByteArray("TubeMatchNbt", encodeFlags(tubeMatchNbt));

        tag.put("PipeFilters", savePipeFilters(registries));
        tag.putByteArray("PipeBlacklist", encodeFlags(pipeBlacklist));

        tag.put("SpeedUpgrades", speedUpgrades.serializeNBT(registries));
        tag.put("PipeTank",
                pipeTank.writeToNBT(registries, new CompoundTag()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag,
                                  HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);

        loading = true;

        try {
            cable = readEnum(CableType.class, tag.getString("Cable"));
            pipe = readEnum(PipeType.class, tag.getString("Pipe"));
            tube = tag.getBoolean("Tube");

            byte[] savedModes = tag.getByteArray("Modes");
            byte[] savedRedstone = tag.getByteArray("Redstone");

            for (int i = 0; i < SLOT_COUNT; i++) {
                modes[i] = i < savedModes.length
                        ? (byte) ConduitMode.of(savedModes[i]).ordinal()
                        : 0;

                redstone[i] = i < savedRedstone.length
                        ? (byte) Math.clamp(savedRedstone[i], 0, 2)
                        : 0;
            }

            corrosionTicks = pipe == null ? 0
                    : Math.clamp(tag.getInt("Corrosion"),
                            0, PipeType.CORROSION_TICKS);

            corrodedThisTick = false;

            resetFilters();

            loadTubeFilters(
                    tag.getList("TubeFilters", Tag.TAG_COMPOUND),
                    registries);

            decodeFlags(tag.getByteArray("TubeBlacklist"), tubeBlacklist);
            decodeFlags(tag.getByteArray("TubeMatchNbt"), tubeMatchNbt);

            loadPipeFilters(
                    tag.getList("PipeFilters", Tag.TAG_COMPOUND),
                    registries);

            decodeFlags(tag.getByteArray("PipeBlacklist"), pipeBlacklist);

            loadSpeedUpgrades(tag, registries);

            pipeTank.setFluid(FluidStack.EMPTY);

            if (pipe != null && tag.contains("PipeTank", Tag.TAG_COMPOUND)) {
                pipeTank.readFromNBT(registries, tag.getCompound("PipeTank"));

                if (pipeTank.getFluidAmount() > TANK_CAPACITY) {
                    pipeTank.setFluid(
                            pipeTank.getFluid().copyWithAmount(TANK_CAPACITY));
                }
            }

            lastSyncedFluid = pipeTank.getFluid().copy();
        } finally {
            loading = false;
        }
        if (level != null && level.isClientSide) {
            level.invalidateCapabilities(worldPosition);
            requestModelDataUpdate();
        }
    }

    @Nullable
    private static <E extends Enum<E>> E readEnum(Class<E> type,
                                                   String name) {
        if (name.isEmpty()) return null;

        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
