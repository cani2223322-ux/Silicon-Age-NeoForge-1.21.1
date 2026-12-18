package com.sc.blockentity;

import com.sc.block.BlockCrusherSC;
import com.sc.block.BlockDisposalTankSC;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockFactoryPartSC.HatchBlockEntity;
import com.sc.block.BlockFactoryPartSC.SocketBlockEntity;
import com.sc.block.BlockMachineSC;
import com.sc.capability.SCCapabilities;
import com.sc.energy.Tier;
import com.sc.item.ItemToolSC;
import com.sc.machine.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.*;
import org.jetbrains.annotations.Nullable;

public class BlockEntityFactoryControllerSC extends BlockEntityEnergyBase {
    @FunctionalInterface
    public interface PlantTicker {
        boolean tick(ServerLevel level, BlockEntityFactoryControllerSC controller);
    }

    public static volatile PlantTicker processTicker = (lvl, ctl) -> false;

    public static final int IN_SLOTS = 12, OUT_SLOTS = 12, TOOL_SLOTS = 8, TOTAL_SLOTS = 32;
    public static final int STAGES = 4;

    public static final int STATUS_UNFORMED = 0;
    public static final int STATUS_OFF = 1;
    public static final int STATUS_WORKING = 2;
    public static final int STATUS_IDLE = 3;
    public static final int STATUS_NO_ENERGY = 4;
    public static final int STATUS_OUT_FULL = 5;
    public static final int STATUS_NO_WATER = 6;

    public static final int BAD_NONE = 0;
    public static final int BAD_WALL = 1;
    public static final int BAD_DUPLICATE_CTRL = 2;
    public static final int BAD_INTERIOR = 3;
    public static final int BAD_PART_OWNED = 4;
    public static final int BAD_UNLOADED = 5;

    private static final int MAX_BAD_POSITIONS = 16;

    private static final Set<BlockEntityFactoryControllerSC> LOADED =
            Collections.newSetFromMap(new WeakHashMap<>());

    public record InteriorStation(BlockPos pos, MachineType type, int overclockers, int quality, int heatSinks) {}

    private final PlantKind plantKind;
    private final LinkedHashMap<Fluid, Integer> fluidBank = new LinkedHashMap<>();
    private final ItemStackHandler itemInventory = new ItemStackHandler(TOTAL_SLOTS) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return slot < 24 || stack.getItem() instanceof ItemToolSC;
        }
    };
    private final ItemStackHandler batteryInventory = new ItemStackHandler(1) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getCapability(SCCapabilities.EU_ITEM) != null;
        }
    };

    private List<InteriorStation> stations = List.of();
    private List<HatchBlockEntity> hatches = List.of();
    private List<SocketBlockEntity> sockets = List.of();

    private boolean formed, hasDisposalTank, scanDirty = true, lowEnergy, outFullFlag, waterMissingFlag, interiorLit;
    private int formedHeight, expectedHeight = 3, radiatorCount, lastStage = 3, lineMask = 0xFFFF;
    private BlockPos boxOrigin = BlockPos.ZERO;
    private int badReasonCode = BAD_NONE;
    private String badSummary = "";
    private List<BlockPos> badPositions = List.of();

    private long processedCount;
    private long lastEuPerTick;
    private int statusCode = STATUS_UNFORMED;
    private int slowStage = -1;
    private final int[] stageCount = new int[STAGES];
    private final int[] stageProgress = new int[STAGES];
    private final int[] stageQueue = new int[STAGES];
    private final boolean[] stageRunning = new boolean[STAGES];
    private final ItemStack[] conveyorSamples = {
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
    };
    private final ArrayDeque<Long> recentOps = new ArrayDeque<>();
    private int perMinute;

    private static PlantKind resolveKind(BlockState state) {
        return ((BlockFactoryPartSC) state.getBlock()).getPlantKind();
    }

    public BlockEntityFactoryControllerSC(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, resolveKind(state).baseTier(), 4);
        plantKind = resolveKind(state);
        expectedHeight = plantKind.minHeight();
    }

    @Override public boolean isEnergySink(@Nullable Direction side) { return false; }
    @Override public boolean isEnergySource(@Nullable Direction side) { return false; }

    @Override
    public @Nullable Tier strongestAdjacentLineTier() {
        Tier best = super.strongestAdjacentLineTier();
        for (SocketBlockEntity s : sockets) {
            if (s.isRemoved() || s.resolveController() != this) continue;
            Tier t = s.strongestAdjacentLineTier();
            if (t != null && (best == null || t.ordinal() > best.ordinal())) {
                best = t;
            }
        }
        return best;
    }

    @Override
    public void applyPlacedFromItem(ItemStack stack) {
        super.applyPlacedFromItem(stack);
        this.powerOn = false;
    }

    @Override public long getMaxEnergyStored() {
        return plantKind.baseEnergyBuffer() + (long) upgradeCount(UpgradeType.ENERGY_STORAGE) * 100_000L;
    }

    public int getTankCapacityMb() {
        return plantKind.baseTankCapacityMb() + 16_000 * Math.min(4, upgradeCount(UpgradeType.TANK_EXTENSION));
    }

    public int getDistinctFluidCount() { return fluidBank.size(); }
    public int getFluidAmount(Fluid f) { return fluidBank.getOrDefault(f, 0); }

    public int fillFluid(Fluid f, int mb, boolean simulate) {
        if (f == null || f == Fluids.EMPTY || mb <= 0 || (!fluidBank.containsKey(f) && fluidBank.size() >= 24)) return 0;
        int old = getFluidAmount(f), n = Math.min(mb, Math.max(0, getTankCapacityMb() - old));
        if (!simulate && n > 0) { fluidBank.put(f, old + n); setChanged(); }
        return n;
    }

    public int drainFluid(Fluid f, int mb, boolean simulate) {
        int old = getFluidAmount(f), n = Math.min(old, Math.max(0, mb));
        if (!simulate && n > 0) {
            if (n == old) fluidBank.remove(f); else fluidBank.put(f, old - n);
            setChanged();
        }
        return n;
    }

    public boolean clearFluidByIndex(int index) {
        if (index < 0 || index >= fluidBank.size()) return false;
        Fluid target = fluidBank.keySet().stream().skip(index).findFirst().orElse(null);
        if (target == null) return false;
        fluidBank.remove(target);
        markDirtyAndSync();
        return true;
    }

    public List<FluidStack> getFluidSnapshot() {
        return fluidBank.entrySet().stream().limit(16).map(e -> new FluidStack(e.getKey(), e.getValue())).toList();
    }

    public IItemHandler getHatchItemHandler(int mode) {
        return new IItemHandler() {
            public int getSlots() { return TOTAL_SLOTS; }
            public ItemStack getStackInSlot(int i) { return itemInventory.getStackInSlot(i); }
            public int getSlotLimit(int i) { return itemInventory.getSlotLimit(i); }
            public boolean isItemValid(int i, ItemStack s) {
                return formed && mode != 2 && (i < 12 || i >= 24 && s.getItem() instanceof ItemToolSC);
            }
            public ItemStack insertItem(int i, ItemStack s, boolean sim) {
                return isItemValid(i, s) ? itemInventory.insertItem(i, s, sim) : s;
            }
            public ItemStack extractItem(int i, int n, boolean sim) {
                return formed && mode != 1 && i >= 12 && i < 24 ? itemInventory.extractItem(i, n, sim) : ItemStack.EMPTY;
            }
        };
    }

    public IFluidHandler getHatchFluidHandler(int mode, @Nullable ResourceLocation pin) {
        return new IFluidHandler() {
            private boolean matches(Fluid f) { return pin == null || pin.equals(BuiltInRegistries.FLUID.getKey(f)); }
            public int getTanks() { return 24; }
            public int getTankCapacity(int i) { return getTankCapacityMb(); }
            public FluidStack getFluidInTank(int i) {
                if (i < 0 || i >= fluidBank.size()) return FluidStack.EMPTY;
                Fluid f = fluidBank.keySet().stream().skip(i).findFirst().orElse(Fluids.EMPTY);
                return matches(f) ? new FluidStack(f, getFluidAmount(f)) : FluidStack.EMPTY;
            }
            public boolean isFluidValid(int i, FluidStack s) {
                return formed && mode != 2 && !s.isEmpty() && matches(s.getFluid()) && s.getComponentsPatch().isEmpty();
            }
            public int fill(FluidStack s, FluidAction a) {
                return isFluidValid(0, s) ? fillFluid(s.getFluid(), s.getAmount(), a.simulate()) : 0;
            }
            public FluidStack drain(FluidStack s, FluidAction a) {
                if (!formed || mode == 1 || s.isEmpty() || !matches(s.getFluid()) || !s.getComponentsPatch().isEmpty())
                    return FluidStack.EMPTY;
                int n = drainFluid(s.getFluid(), s.getAmount(), a.simulate());
                return n > 0 ? new FluidStack(s.getFluid(), n) : FluidStack.EMPTY;
            }
            public FluidStack drain(int n, FluidAction a) {
                for (Fluid f : fluidBank.keySet()) if (matches(f) && n > 0) return drain(new FluidStack(f, n), a);
                return FluidStack.EMPTY;
            }
        };
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel) { LOADED.add(this); scanDirty = true; }
    }

    private void detach() {
        LOADED.remove(this);
        if (level instanceof ServerLevel sl) {
            if (plantKind == PlantKind.ORES && interiorLit) setInteriorLit(sl, false);
            bind(0, List.of(), List.of(), List.of(), 0, false);
        }
    }

    @Override public void setRemoved() { detach(); super.setRemoved(); }
    @Override public void onChunkUnloaded() { detach(); super.onChunkUnloaded(); }

    public static void markNearbyDirty(Level level, BlockPos p) {
        if (!level.isClientSide) for (var c : LOADED) {
            int d = Math.max(Math.max(Math.abs(c.worldPosition.getX() - p.getX()),
                    Math.abs(c.worldPosition.getY() - p.getY())),
                    Math.abs(c.worldPosition.getZ() - p.getZ()));
            if (c.level == level && d <= 8) c.scanDirty = true;
        }
    }

    public static @Nullable BlockEntityFactoryControllerSC findControllerContaining(Level level, BlockPos pos) {
        if (level.isClientSide) return null;
        for (var c : LOADED) {
            if (c.level != level || c.isRemoved() || !c.formed) continue;
            int side = c.plantKind.footprintSide();
            BlockPos o = c.boxOrigin;
            if (pos.getX() >= o.getX() && pos.getX() < o.getX() + side
                    && pos.getY() >= o.getY() && pos.getY() < o.getY() + c.formedHeight
                    && pos.getZ() >= o.getZ() && pos.getZ() < o.getZ() + side) {
                return c;
            }
        }
        return null;
    }

    private void bind(int height, List<HatchBlockEntity> hs, List<SocketBlockEntity> ss,
                      List<InteriorStation> ms, int radiators, boolean disposal) {
        boolean formedChanged = formed != (height > 0);
        boolean changed = formedChanged || !hatches.equals(hs) || !sockets.equals(ss);
        boolean sync = changed || formedHeight != height || !stations.equals(ms)
                || radiatorCount != radiators || hasDisposalTank != disposal;
        if (changed) {
            hatches.forEach(h -> { if (!h.isRemoved() && Objects.equals(h.getControllerPos(), worldPosition)) h.bind(null); });
            sockets.forEach(s -> { if (!s.isRemoved() && Objects.equals(s.getControllerPos(), worldPosition)) s.bind(null); });
        }
        formed = height > 0; formedHeight = height; radiatorCount = radiators; hasDisposalTank = disposal;
        stations = List.copyOf(ms); hatches = List.copyOf(hs); sockets = List.copyOf(ss);
        if (changed && formed) {
            hatches.forEach(h -> { h.bind(worldPosition); if (formedChanged) h.forceInvalidate(); });
            sockets.forEach(s -> { s.bind(worldPosition); if (formedChanged) s.forceInvalidate(); });
        }
        if (sync && !isRemoved()) markDirtyAndSync();
    }

    private static int upgrades(@Nullable BlockEntityEnergyBase m, String name) {
        if (m == null) return 0;
        for (UpgradeType t : UpgradeType.values()) if (t.name().equals(name)) return m.upgradeCount(t);
        return 0;
    }

    private static BlockPos minCorner(BlockPos worldPos, Direction right, Direction in, int lat, int side) {
        BlockPos a = worldPos.relative(right, -lat).below(1);
        BlockPos b = worldPos.relative(right, side - 1 - lat).below(1).relative(in, side - 1);
        return new BlockPos(
                Math.min(a.getX(), b.getX()),
                a.getY(),
                Math.min(a.getZ(), b.getZ())
        );
    }

    public void scanStructure(ServerLevel lvl) {
        scanDirty = false;
        Direction out = getBlockState().getValue(BlockFactoryPartSC.FACING);
        Direction in = out.getOpposite(), right = out.getClockWise();
        int side = plantKind.footprintSide();

        int bestMatches = -1;
        int bestHeight = plantKind.minHeight();
        BlockPos bestOrigin = minCorner(worldPosition, right, in, side / 2, side);
        int bestBadCode = BAD_WALL;
        List<BlockPos> bestBadList = List.of();
        boolean anyLoaded = false;

        for (int height = plantKind.maxHeight(); height >= 3; height--) {
            for (int lat = 1; lat < side - 1; lat++) {
                BlockPos center = worldPosition.relative(in, side / 2).relative(right, side / 2 - lat).above(height / 2 - 1);
                if (!lvl.isAreaLoaded(center, side)) continue;
                anyLoaded = true;
                List<HatchBlockEntity> hs = new ArrayList<>();
                List<SocketBlockEntity> ss = new ArrayList<>();
                List<InteriorStation> ms = new ArrayList<>();
                List<BlockPos> bad = new ArrayList<>();
                int firstBadCode = BAD_NONE;
                int matches = 0;
                int radiators = 0;
                boolean disposal = false;

                for (int x = -lat; x < side - lat; x++) {
                    for (int y = -1; y <= height - 2; y++) {
                        for (int z = 0; z < side; z++) {
                            BlockPos p = worldPosition.relative(right, x).above(y).relative(in, z);
                            BlockState st = lvl.getBlockState(p);
                            boolean shell = x == -lat || x == side - 1 - lat || y == -1 || y == height - 2 || z == 0 || z == side - 1;
                            if (shell) {
                                if (!(st.getBlock() instanceof BlockFactoryPartSC b) || b.getPlantKind() != plantKind) {
                                    if (firstBadCode == BAD_NONE) firstBadCode = BAD_WALL;
                                    if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                    continue;
                                }
                                PlantPartKind part = b.getPartKind();
                                if ((part == PlantPartKind.CONTROLLER) != p.equals(worldPosition)) {
                                    if (firstBadCode == BAD_NONE) firstBadCode = BAD_DUPLICATE_CTRL;
                                    if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                    continue;
                                }
                                if (part == PlantPartKind.RADIATOR) radiators++;
                                if (part.isHatch()) {
                                    if (!(lvl.getBlockEntity(p) instanceof HatchBlockEntity h)) {
                                        if (firstBadCode == BAD_NONE) firstBadCode = BAD_PART_OWNED;
                                        if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                        continue;
                                    }
                                    var owner = h.resolveController();
                                    if (owner != null && owner != this) {
                                        if (firstBadCode == BAD_NONE) firstBadCode = BAD_PART_OWNED;
                                        if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                        continue;
                                    }
                                    hs.add(h);
                                } else if (part == PlantPartKind.SOCKET) {
                                    if (!(lvl.getBlockEntity(p) instanceof SocketBlockEntity s)) {
                                        if (firstBadCode == BAD_NONE) firstBadCode = BAD_PART_OWNED;
                                        if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                        continue;
                                    }
                                    var owner = s.resolveController();
                                    if (owner != null && owner != this) {
                                        if (firstBadCode == BAD_NONE) firstBadCode = BAD_PART_OWNED;
                                        if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                        continue;
                                    }
                                    ss.add(s);
                                }
                                matches++;
                            } else if (!st.isAir()) {
                                if (st.getBlock() instanceof BlockDisposalTankSC) {
                                    disposal = true;
                                    matches++;
                                    continue;
                                }
                                MachineType mType = st.getBlock() instanceof BlockMachineSC b ? b.getMachineType()
                                        : st.getBlock() instanceof BlockCrusherSC ? MachineType.CRUSHER : null;
                                if (mType == null || !plantKind.allowedInteriorMachines().contains(mType)) {
                                    if (firstBadCode == BAD_NONE) firstBadCode = BAD_INTERIOR;
                                    if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                    continue;
                                }
                                var m = lvl.getBlockEntity(p) instanceof BlockEntityEnergyBase machine ? machine : null;
                                ms.add(new InteriorStation(p.immutable(), mType, upgrades(m, "OVERCLOCKER"),
                                        upgrades(m, "QUALITY"), upgrades(m, "HEAT_SINK")));
                                matches++;
                            }
                        }
                    }
                }

                if (bad.isEmpty()) {
                    boxOrigin = minCorner(worldPosition, right, in, lat, side);
                    expectedHeight = height;
                    badReasonCode = BAD_NONE;
                    badSummary = "";
                    badPositions = List.of();
                    bind(height, hs, ss, ms, radiators, disposal);
                    return;
                }

                if (matches > bestMatches) {
                    bestMatches = matches;
                    bestHeight = height;
                    bestOrigin = minCorner(worldPosition, right, in, lat, side);
                    bestBadCode = firstBadCode;
                    bestBadList = List.copyOf(bad);
                }
            }
        }

        boxOrigin = bestOrigin;
        expectedHeight = bestHeight;
        badReasonCode = anyLoaded ? bestBadCode : BAD_UNLOADED;
        badPositions = anyLoaded ? bestBadList : List.of();
        badSummary = switch (badReasonCode) {
            case BAD_WALL -> "Не хватает блоков корпуса: " + badPositions.size();
            case BAD_DUPLICATE_CTRL -> "Лишний контроллер в стене";
            case BAD_INTERIOR -> "Чужой блок внутри цеха";
            case BAD_PART_OWNED -> "Люк/розетка заняты другим заводом";
            case BAD_UNLOADED -> "Чанки конструкции не загружены";
            default -> "Структура не собрана";
        };
        bind(0, List.of(), List.of(), List.of(), 0, false);
    }

    private static void transfer(IItemHandler src, IItemHandler dst) {
        for (int i = 0; i < src.getSlots(); i++) {
            ItemStack s = src.extractItem(i, 64, true);
            if (s.isEmpty()) continue;
            int n = s.getCount() - ItemHandlerHelper.insertItemStacked(dst, s, true).getCount();
            if (n <= 0) continue;
            ItemStack rest = ItemHandlerHelper.insertItemStacked(dst, src.extractItem(i, n, false), false);
            if (!rest.isEmpty()) src.insertItem(i, rest, false);
            return;
        }
    }

    private void automate(ServerLevel lvl, boolean pull, boolean push) {
        for (var h : hatches) for (Direction d : Direction.values()) {
            BlockPos p = h.getBlockPos(), q = p.relative(d);
            if (h.isRemoved() || !lvl.hasChunkAt(q) || lvl.getBlockState(q).getBlock() instanceof BlockFactoryPartSC) continue;
            var a = lvl.getCapability(Capabilities.ItemHandler.BLOCK, p, d);
            var b = lvl.getCapability(Capabilities.ItemHandler.BLOCK, q, d.getOpposite());
            if (a != null && b != null && a != b) { if (pull) transfer(b, a); if (push) transfer(a, b); }
            var f = lvl.getCapability(Capabilities.FluidHandler.BLOCK, p, d);
            var g = lvl.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite());
            if (f != null && g != null && f != g) {
                if (pull) FluidUtil.tryFluidTransfer(f, g, 1000, true);
                if (push) FluidUtil.tryFluidTransfer(g, f, 1000, true);
            }
        }
    }

    private void dischargeBattery() {
        ItemStack stack = batteryInventory.getStackInSlot(0);
        if (stack.isEmpty()) return;
        var cap = stack.getCapability(SCCapabilities.EU_ITEM);
        if (cap == null) return;
        long space = getMaxEnergyStored() - energyStored;
        if (space <= 0L) return;
        long rate = Math.min(space, inputTier().getVoltage() * 4L);
        long pulled = cap.discharge(stack, rate, inputTier(), false);
        if (pulled > 0L) {
            addEnergyInternal(pulled);
            setChanged();
        }
    }

    public void sortInventory() {
        sortRange(0, IN_SLOTS);
        sortRange(IN_SLOTS, IN_SLOTS + OUT_SLOTS);
        markDirtyAndSync();
    }

    private void sortRange(int from, int to) {
        List<ItemStack> merged = new ArrayList<>();
        for (int i = from; i < to; i++) {
            ItemStack st = itemInventory.getStackInSlot(i);
            if (st.isEmpty()) continue;
            ItemStack copy = st.copy();
            for (ItemStack existing : merged) {
                if (ItemStack.isSameItemSameComponents(existing, copy) && existing.getCount() < existing.getMaxStackSize()) {
                    int move = Math.min(copy.getCount(), existing.getMaxStackSize() - existing.getCount());
                    existing.grow(move);
                    copy.shrink(move);
                    if (copy.isEmpty()) break;
                }
            }
            if (!copy.isEmpty()) merged.add(copy);
            itemInventory.setStackInSlot(i, ItemStack.EMPTY);
        }
        merged.sort(Comparator.comparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString()));
        for (int i = 0; i < merged.size() && from + i < to; i++) {
            itemInventory.setStackInSlot(from + i, merged.get(i));
        }
    }

    public int unloadOutputs(ServerLevel lvl) {
        if (!formed) return 0;
        int movedTotal = 0;
        for (var h : hatches) {
            if (h.isRemoved() || h.getMode() == HatchBlockEntity.MODE_IN) continue;
            if (((BlockFactoryPartSC) h.getBlockState().getBlock()).getPartKind() != PlantPartKind.ITEM_HATCH) continue;
            for (Direction d : Direction.values()) {
                BlockPos q = h.getBlockPos().relative(d);
                if (!lvl.hasChunkAt(q) || lvl.getBlockState(q).getBlock() instanceof BlockFactoryPartSC) continue;
                IItemHandler dst = lvl.getCapability(Capabilities.ItemHandler.BLOCK, q, d.getOpposite());
                if (dst == null) continue;
                for (int i = IN_SLOTS; i < IN_SLOTS + OUT_SLOTS; i++) {
                    ItemStack st = itemInventory.getStackInSlot(i);
                    if (st.isEmpty()) continue;
                    ItemStack rem = ItemHandlerHelper.insertItemStacked(dst, st.copy(), false);
                    int moved = st.getCount() - rem.getCount();
                    if (moved > 0) {
                        itemInventory.setStackInSlot(i, rem);
                        movedTotal += moved;
                    }
                }
            }
        }
        if (movedTotal > 0) markDirtyAndSync();
        return movedTotal;
    }

    public boolean setHatchMode(int hatchIndex, int mode) {
        if (hatchIndex < 0 || hatchIndex >= hatches.size()) return false;
        HatchBlockEntity h = hatches.get(hatchIndex);
        if (h.isRemoved()) return false;
        h.setMode(mode);
        markDirtyAndSync();
        return true;
    }

    public String describeHatchWall(HatchBlockEntity h) {
        BlockPos p = h.getBlockPos();
        int side = plantKind.footprintSide();
        if (p.getY() == boxOrigin.getY()) return "Низ";
        if (p.getY() == boxOrigin.getY() + Math.max(formedHeight, expectedHeight) - 1) return "Верх";
        if (p.getZ() == boxOrigin.getZ()) return "Сев";
        if (p.getZ() == boxOrigin.getZ() + side - 1) return "Юг";
        if (p.getX() == boxOrigin.getX()) return "Зап";
        if (p.getX() == boxOrigin.getX() + side - 1) return "Вост";
        return "Стена";
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BlockEntityFactoryControllerSC be) {
        if (!(level instanceof ServerLevel lvl)) return;
        if (!be.isRemoved()) LOADED.add(be);
        long time = lvl.getGameTime();
        if (be.scanDirty || time % 40 == 0) be.scanStructure(lvl);
        while (!be.recentOps.isEmpty() && time - be.recentOps.peekFirst() > 1200L) {
            be.recentOps.removeFirst();
        }
        be.perMinute = be.recentOps.size();
        be.lastEuPerTick = 0L;
        be.lowEnergy = false;
        be.outFullFlag = false;
        be.waterMissingFlag = false;

        int look = 0;
        if (!be.formed) {
            be.statusCode = STATUS_UNFORMED;
            be.clearRunningTelemetry();
        } else {
            for (var s : be.sockets) {
                long space = be.getMaxEnergyStored() - be.energyStored;
                if (space <= 0) break;
                if (!s.isRemoved() && s.resolveController() == be) be.addEnergyInternal(s.drainForController(space));
            }
            if (!be.isEffectivePowerOn()) {
                be.statusCode = STATUS_OFF;
                be.clearRunningTelemetry();
            } else {
                be.dischargeBattery();
                boolean pull = be.upgradeCount(UpgradeType.PULLER) > 0, push = be.upgradeCount(UpgradeType.EJECTOR) > 0;
                if (time % 8 == 0 && (pull || push)) be.automate(lvl, pull, push);
                boolean working = processTicker.tick(lvl, be);
                if (working) {
                    be.statusCode = STATUS_WORKING;
                    look = 1;
                } else if (be.lowEnergy || (be.energyStored == 0L && !be.stations.isEmpty())) {
                    be.statusCode = STATUS_NO_ENERGY;
                    look = 2;
                } else if (be.waterMissingFlag) {
                    be.statusCode = STATUS_NO_WATER;
                    look = 2;
                } else if (be.outFullFlag) {
                    be.statusCode = STATUS_OUT_FULL;
                    look = 2;
                } else {
                    be.statusCode = STATUS_IDLE;
                    look = be.stations.isEmpty() ? 2 : 1;
                }
            }
        }
        if (state.getValue(BlockFactoryPartSC.LOOK) != look && !be.isRemoved())
            lvl.setBlock(pos, state.setValue(BlockFactoryPartSC.LOOK, look), Block.UPDATE_CLIENTS);
        boolean wantLit = be.formed && look == 1;
        if (be.plantKind == PlantKind.ORES && be.interiorLit != wantLit && !be.isRemoved()) {
            be.setInteriorLit(lvl, wantLit);
        }
    }

    private void setInteriorLit(ServerLevel lvl, boolean lit) {
        interiorLit = lit;
        int side = plantKind.footprintSide();
        int h = Math.max(3, formedHeight > 0 ? formedHeight : expectedHeight);
        // Light the roof & middle-row shell blocks so the entire factory interior illuminates cleanly
        for (int y = 1; y < h; y++) {
            for (int x = 0; x < side; x++) {
                for (int z = 0; z < side; z++) {
                    if (y < h - 1 && x > 0 && x < side - 1 && z > 0 && z < side - 1) continue;
                    BlockPos p = boxOrigin.offset(x, y, z);
                    if (!lvl.hasChunkAt(p)) continue;
                    BlockState bs = lvl.getBlockState(p);
                    if (bs.getBlock() instanceof BlockFactoryPartSC
                            && bs.hasProperty(BlockFactoryPartSC.LIT)
                            && bs.getValue(BlockFactoryPartSC.LIT) != lit) {
                        lvl.setBlock(p, bs.setValue(BlockFactoryPartSC.LIT, lit), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    private void clearRunningTelemetry() {
        Arrays.fill(stageRunning, false);
        Arrays.fill(stageProgress, 0);
        slowStage = -1;
    }

    public void updateStageTelemetry(int[] counts, int[] progress, int[] queue, boolean[] running,
                                     ItemStack[] samples, int slow) {
        for (int i = 0; i < STAGES; i++) {
            stageCount[i] = counts[i];
            stageProgress[i] = Math.clamp(progress[i], 0, 100);
            stageQueue[i] = Math.max(0, queue[i]);
            stageRunning[i] = running[i];
        }
        for (int i = 0; i < conveyorSamples.length; i++) {
            conveyorSamples[i] = i < samples.length && samples[i] != null ? samples[i].copy() : ItemStack.EMPTY;
        }
        slowStage = slow;
    }

    public void markWaterMissing() { waterMissingFlag = true; }
    public void markOutputFull() { outFullFlag = true; }

    public boolean insertOutputStacks(List<ItemStack> stacks, boolean simulate) {
        ItemStackHandler tmp = new ItemStackHandler(OUT_SLOTS);
        for (int i = 0; i < OUT_SLOTS; i++) tmp.setStackInSlot(i, itemInventory.getStackInSlot(i + 12).copy());
        for (var s : stacks) if (!ItemHandlerHelper.insertItemStacked(tmp, s.copy(), false).isEmpty()) {
            outFullFlag = true;
            return false;
        }
        if (!simulate) for (int i = 0; i < OUT_SLOTS; i++) itemInventory.setStackInSlot(i + 12, tmp.getStackInSlot(i));
        return true;
    }

    public PlantKind getPlantKind() { return plantKind; }
    public ItemStackHandler getItemInventory() { return itemInventory; }
    public ItemStackHandler getBatteryInventory() { return batteryInventory; }
    public List<InteriorStation> getStations() { return stations; }
    public List<HatchBlockEntity> getHatches() { return hatches; }
    public int getRadiatorCount() { return radiatorCount; }
    public boolean hasDisposalTank() { return hasDisposalTank; }
    public boolean isFormed() { return formed; }
    public int getFormedHeight() { return formedHeight; }
    public int getExpectedHeight() { return formed ? formedHeight : expectedHeight; }
    public BlockPos getBoxOrigin() { return boxOrigin; }
    public int getBadReasonCode() { return badReasonCode; }
    public String getBadSummary() { return badSummary; }
    public List<BlockPos> getBadPositions() { return badPositions; }
    public int getBoundHatchCount() { return hatches.size(); }
    public int getBoundSocketCount() { return sockets.size(); }
    public int getLastStage() { return lastStage; }
    public void setLastStage(int v) { lastStage = Math.clamp(v, 0, 3); markDirtyAndSync(); }
    public boolean isLineEnabled(int i) { return i >= 0 && i < 16 && (lineMask & (1 << i)) != 0; }
    public int getLineMask() { return lineMask; }
    public void toggleLine(int i) { if (i >= 0 && i < 16) { lineMask ^= 1 << i; markDirtyAndSync(); } }
    public long getProcessedCount() { return processedCount; }
    public long getLastEuPerTick() { return lastEuPerTick; }
    public int getStatusCode() { return statusCode; }
    public int getSlowStage() { return slowStage; }
    public int getPerMinute() { return perMinute; }
    public int getStageCount(int s) { return s >= 0 && s < STAGES ? stageCount[s] : 0; }
    public int getStageProgress(int s) { return s >= 0 && s < STAGES ? stageProgress[s] : 0; }
    public int getStageQueue(int s) { return s >= 0 && s < STAGES ? stageQueue[s] : 0; }
    public boolean isStageRunning(int s) { return s >= 0 && s < STAGES && stageRunning[s]; }
    public ItemStack getConveyorSample(int i) { return i >= 0 && i < conveyorSamples.length ? conveyorSamples[i] : ItemStack.EMPTY; }

    public void addProcessed(long n) {
        if (n > 0) {
            processedCount += Math.min(n, Long.MAX_VALUE - processedCount);
            if (level instanceof ServerLevel sl) {
                long now = sl.getGameTime();
                for (long i = 0; i < Math.min(n, 16); i++) recentOps.addLast(now);
            }
            setChanged();
        }
    }

    public boolean spendEnergy(long n) {
        if (n < 0 || n > energyStored) { lowEnergy = true; return false; }
        consumeEnergyInternal(n);
        lastEuPerTick += n;
        return true;
    }

    public void dropLooseWorkingInventory(Level lvl, BlockPos pos) {
        if (!lvl.isClientSide) {
            for (int i = 0; i < TOTAL_SLOTS; i++) {
                Block.popResource(lvl, pos, itemInventory.getStackInSlot(i));
                itemInventory.setStackInSlot(i, ItemStack.EMPTY);
            }
            if (!batteryInventory.getStackInSlot(0).isEmpty()) {
                Block.popResource(lvl, pos, batteryInventory.getStackInSlot(0));
                batteryInventory.setStackInSlot(0, ItemStack.EMPTY);
            }
            ListTag work = getPersistentData().getList("scPlantWork", Tag.TAG_COMPOUND);
            for (int i = 0; i < work.size(); i++)
                ItemStack.parse(lvl.registryAccess(), work.getCompound(i)).ifPresent(s -> Block.popResource(lvl, pos, s));
            getPersistentData().remove("scPlantWork");
        }
    }

    @Override protected void writeSavedExtra(CompoundTag t) {
        t.putInt("LastStage", lastStage); t.putInt("LineMask", lineMask); t.putLong("Processed", processedCount);
        CompoundTag bank = new CompoundTag();
        fluidBank.forEach((f, n) -> bank.putInt(BuiltInRegistries.FLUID.getKey(f).toString(), n));
        t.put("FluidBank", bank);
    }

    @Override protected void readSavedExtra(CompoundTag t) {
        lastStage = t.contains("LastStage") ? Math.clamp(t.getInt("LastStage"), 0, 3) : 3;
        lineMask = t.contains("LineMask") ? t.getInt("LineMask") & 0xFFFF : 0xFFFF;
        processedCount = Math.max(0, t.getLong("Processed")); fluidBank.clear();
        CompoundTag bank = t.getCompound("FluidBank");
        for (String key : bank.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id == null || fluidBank.size() >= 24) continue;
            Fluid f = BuiltInRegistries.FLUID.get(id);
            if (f != Fluids.EMPTY && bank.getInt(key) > 0) fluidBank.put(f, bank.getInt(key));
        }
    }

    @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        writeSavedExtra(t);
        t.putBoolean("Formed", formed);
        t.putInt("FormedHeight", formedHeight);
        t.putLong("BoxOrigin", boxOrigin.asLong());
        t.put("FactoryItems", itemInventory.serializeNBT(r));
        t.put("FactoryBattery", batteryInventory.serializeNBT(r));
    }

    @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        readSavedExtra(t);
        formed = t.getBoolean("Formed");
        formedHeight = t.contains("FormedHeight") ? Math.max(0, t.getInt("FormedHeight")) : 0;
        if (t.contains("BoxOrigin")) {
            boxOrigin = BlockPos.of(t.getLong("BoxOrigin"));
        }
        CompoundTag items = t.getCompound("FactoryItems").copy(); items.putInt("Size", TOTAL_SLOTS);
        itemInventory.deserializeNBT(r, items);
        if (t.contains("FactoryBattery")) {
            CompoundTag bat = t.getCompound("FactoryBattery").copy(); bat.putInt("Size", 1);
            batteryInventory.deserializeNBT(r, bat);
        }
        scanDirty = true;
    }
}
