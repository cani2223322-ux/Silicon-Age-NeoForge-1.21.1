package com.sc.blockentity;

import com.sc.component.SCDataComponents;
import com.sc.energy.EnergyBankMathSC;
import com.sc.energy.Tier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.fluids.FluidStack;

@EventBusSubscriber(modid = com.sc.SiliconAgeMod.MODID)
public final class BlockEntityEnergyBankControllerSC extends BlockEntityBaseSC {

    private static final Map<ServerLevel, Set<BlockEntityEnergyBankControllerSC>> LOADED =
            new IdentityHashMap<>();

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            synchronized (LOADED) {
                LOADED.remove(sl);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        synchronized (LOADED) {
            LOADED.clear();
        }
    }

    private static volatile java.util.function.BiConsumer<BlockEntityEnergyBankControllerSC, Boolean>
            clientMultiblockHook = (b, r) -> {};

    public static void setClientMultiblockHook(
            java.util.function.BiConsumer<BlockEntityEnergyBankControllerSC, Boolean> hook
    ) {
        clientMultiblockHook = hook != null ? hook : (b, r) -> {};
    }

    private static final int UNLOADED = -2;
    private static final int DIRTY_INTERVAL = 4;
    private static final int CHUNK_INTERVAL = 20;
    private static final int FULL_SCAN_INTERVAL = 600;

    static {
        EnergyBankMathSC.setChangeListener(BlockEntityEnergyBankControllerSC::markNear);
    }

    private long energy;
    private long capacity;
    private int size;
    private BlockPos origin = BlockPos.ZERO;

    private int smallCells;
    private int bigCells;
    private int portsIn;
    private int portsOut;
    private final int[] portTiers = new int[Tier.values().length];
    private long lastSyncedEnergy = Long.MIN_VALUE;

    private int badReason = EnergyBankMathSC.R_SIZE;
    private BlockPos badPos = BlockPos.ZERO;

    private final List<BlockPos> portPositions = new ArrayList<>();

    private final long[] histIn = new long[EnergyBankMathSC.HISTORY];
    private final long[] histOut = new long[EnergyBankMathSC.HISTORY];

    private int histHead;
    private long secIn;
    private long secOut;
    private long nowIn;
    private long nowOut;

    private boolean structureDirty = true;
    private boolean waitingOnChunks;
    private long lastScan = -FULL_SCAN_INTERVAL;
    private int secondTicks;
    private int lastComparator = -1;

    private ServerLevel registeredLevel;

    public BlockEntityEnergyBankControllerSC(BlockPos pos, BlockState state) {
        this(resolveType(state), pos, state);
    }

    public BlockEntityEnergyBankControllerSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(type, pos, state);
    }

    // Имя DeferredHolder контроллера отсутствует в переданных файлах.
    public static BlockEntityType<?> resolveType(BlockState state) {
        return BuiltInRegistries.BLOCK_ENTITY_TYPE.stream()
                .filter(type -> type.isValid(state))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Missing Energy Bank Controller BlockEntityType for "
                                + BuiltInRegistries.BLOCK.getKey(state.getBlock())
                ));
    }

    @Override
    public void onLoad() {
        super.onLoad();

        if (level instanceof ServerLevel server) {
            unregister();

            synchronized (LOADED) {
                LOADED.computeIfAbsent(
                        server,
                        ignored -> Collections.newSetFromMap(new IdentityHashMap<>())
                ).add(this);
            }

            registeredLevel = server;
            structureDirty = true;
            waitingOnChunks = false;
            lastScan = server.getGameTime() - FULL_SCAN_INTERVAL;
            lastComparator = -1;
        } else if (level != null && level.isClientSide) {
            clientMultiblockHook.accept(this, false);
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && level.isClientSide) {
            clientMultiblockHook.accept(this, true);
        }
        unregister();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (level != null && level.isClientSide) {
            clientMultiblockHook.accept(this, true);
        }
        unregister();
        super.onChunkUnloaded();
    }

    private void unregister() {
        ServerLevel server = registeredLevel;

        if (server == null) {
            return;
        }

        synchronized (LOADED) {
            Set<BlockEntityEnergyBankControllerSC> controllers = LOADED.get(server);

            if (controllers != null) {
                controllers.remove(this);

                if (controllers.isEmpty()) {
                    LOADED.remove(server);
                }
            }
        }

        registeredLevel = null;
    }

    public static void markNear(Level level, BlockPos changedPos) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }

        int radius = EnergyBankMathSC.SIZE_MAX - 1;

        synchronized (LOADED) {
            Set<BlockEntityEnergyBankControllerSC> controllers = LOADED.get(server);

            if (controllers == null) {
                return;
            }

            for (BlockEntityEnergyBankControllerSC controller : controllers) {
                BlockPos pos = controller.worldPosition;

                if (!controller.isRemoved()
                        && Math.abs(pos.getX() - changedPos.getX()) <= radius
                        && Math.abs(pos.getY() - changedPos.getY()) <= radius
                        && Math.abs(pos.getZ() - changedPos.getZ()) <= radius) {
                    controller.structureDirty = true;
                }
            }
        }
    }

    public void markStructureDirty() {
        structureDirty = true;
    }

    private static BlockPos positionAt(BlockPos base, int n, int index) {
        return base.offset(
                index % n,
                (index / n) % n,
                index / (n * n)
        );
    }

    private static int kindAt(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getBlock()
                instanceof EnergyBankMathSC.IEnergyBankBlock block
                ? block.getBankKind()
                : EnergyBankMathSC.K_NONE;
    }

    private BlockPos candidateOrigin(Direction inward, int n, int u, int v) {
        int end = n - 1;

        return switch (inward) {
            case EAST -> worldPosition.offset(0, -u, -v);
            case WEST -> worldPosition.offset(-end, -u, -v);
            case UP -> worldPosition.offset(-u, 0, -v);
            case DOWN -> worldPosition.offset(-u, -end, -v);
            case SOUTH -> worldPosition.offset(-u, -v, 0);
            case NORTH -> worldPosition.offset(-u, -v, -end);
        };
    }

    private static boolean insideBuildHeight(
            ServerLevel level,
            BlockPos base,
            int n
    ) {
        return base.getY() >= level.getMinBuildHeight()
                && base.getY() + n - 1 < level.getMaxBuildHeight();
    }

    private static boolean chunksLoaded(
            ServerLevel level,
            BlockPos base,
            int n
    ) {
        int end = n - 1;
        return level.hasChunksAt(base, base.offset(end, end, end));
    }

    private static int checkCandidate(
            ServerLevel level,
            BlockPos base,
            int n,
            int[] kinds
    ) {
        if (!insideBuildHeight(level, base, n)) {
            return EnergyBankMathSC.code(0, EnergyBankMathSC.R_SIZE);
        }

        if (!chunksLoaded(level, base, n)) {
            return UNLOADED;
        }

        return EnergyBankMathSC.check(n, index -> {
            int kind = kindAt(level, positionAt(base, n, index));
            kinds[index] = kind;
            return kind;
        });
    }

    public void scan(ServerLevel level) {
        lastScan = level.getGameTime();
        structureDirty = false;
        waitingOnChunks = false;

        int max = EnergyBankMathSC.SIZE_MAX;
        int[] kinds = new int[max * max * max];

        int previousSize = size;
        BlockPos previousOrigin = origin;

        int failureReason = EnergyBankMathSC.R_SIZE;
        BlockPos failurePos = worldPosition;
        int bestProgress = -1;

        if (previousSize > 0) {
            int result = checkCandidate(
                    level, previousOrigin, previousSize, kinds
            );

            if (result == UNLOADED) {
                waitingOnChunks = true;
                return;
            }

            if (result == EnergyBankMathSC.OK) {
                form(level, previousOrigin, previousSize, kinds);
                return;
            }

            failureReason = EnergyBankMathSC.badReason(result);
            failurePos = positionAt(
                    previousOrigin,
                    previousSize,
                    EnergyBankMathSC.badIndex(result)
            );
        }

        boolean unloadedCandidate = false;

        for (int n = EnergyBankMathSC.SIZE_MIN;
             n <= EnergyBankMathSC.SIZE_MAX;
             n += 2) {

            for (Direction inward : Direction.values()) {
                for (int u = 1; u <= n - 2; u++) {
                    for (int v = 1; v <= n - 2; v++) {
                        BlockPos base = candidateOrigin(inward, n, u, v);

                        if (n == previousSize && base.equals(previousOrigin)) {
                            continue;
                        }

                        if (!insideBuildHeight(level, base, n)) {
                            continue;
                        }

                        int result = checkCandidate(level, base, n, kinds);

                        if (result == UNLOADED) {
                            unloadedCandidate = true;
                            continue;
                        }

                        if (result == EnergyBankMathSC.OK) {
                            form(level, base, n, kinds);
                            return;
                        }

                        int index = EnergyBankMathSC.badIndex(result);

                        if (previousSize == 0 && index > bestProgress) {
                            bestProgress = index;
                            failureReason = EnergyBankMathSC.badReason(result);
                            failurePos = positionAt(base, n, index);
                        }
                    }
                }
            }
        }

        waitingOnChunks = unloadedCandidate;
        disband(failureReason, failurePos);
    }

    private void form(
            ServerLevel level,
            BlockPos base,
            int n,
            int[] kinds
    ) {
        int nextSmall = 0;
        int nextBig = 0;
        int nextIn = 0;
        int nextOut = 0;
        int[] nextPortTiers = new int[Tier.values().length];

        List<BlockPos> nextPorts = new ArrayList<>();

        for (int index = 0; index < n * n * n; index++) {
            int kind = kinds[index];

            if (kind == EnergyBankMathSC.K_CELL_4) {
                nextSmall++;
            } else if (kind == EnergyBankMathSC.K_CELL_16) {
                nextBig++;
            } else if (EnergyBankMathSC.isPort(kind)) {
                BlockPos pos = positionAt(base, n, index);
                nextPorts.add(pos);

                if (level.getBlockEntity(pos)
                        instanceof EnergyBankMathSC.IBankPortAccess port) {
                    port.bindController(worldPosition);
                    int tierOrd = Math.clamp(kind - EnergyBankMathSC.K_PORT_FIRST, 0, nextPortTiers.length - 1);

                    if (port.isOut()) {
                        nextOut++;
                        nextPortTiers[tierOrd] += (1 << 16);
                    } else {
                        nextIn++;
                        nextPortTiers[tierOrd]++;
                    }
                } else {
                    waitingOnChunks = true;
                }
            }
        }

        long nextCapacity = EnergyBankMathSC.capacity(nextSmall, nextBig);

        boolean changed = size != n
                || !origin.equals(base)
                || capacity != nextCapacity
                || smallCells != nextSmall
                || bigCells != nextBig
                || portsIn != nextIn
                || portsOut != nextOut
                || !Arrays.equals(portTiers, nextPortTiers)
                || badReason != 0
                || !portPositions.equals(nextPorts);

        size = n;
        origin = base.immutable();
        smallCells = nextSmall;
        bigCells = nextBig;
        portsIn = nextIn;
        portsOut = nextOut;
        System.arraycopy(nextPortTiers, 0, portTiers, 0, portTiers.length);
        capacity = nextCapacity;

        badReason = 0;
        badPos = BlockPos.ZERO;

        if (level instanceof ServerLevel server) {
            for (BlockPos portPos : portPositions) {
                if (!nextPorts.contains(portPos) && server.hasChunkAt(portPos)
                        && server.getBlockEntity(portPos) instanceof BlockEntityEnergyBankPortSC port) {
                    port.bindController(null);
                }
            }
        }
        portPositions.clear();
        portPositions.addAll(nextPorts);

        // При уменьшении ёмкости избыток EU остаётся доступен на выходе.
        if (changed) {
            markDirtyAndSync();
        }
    }

    private void disband(int reason, BlockPos pos) {
        boolean changed = size != 0
                || capacity != 0L
                || badReason != reason
                || !badPos.equals(pos);

        size = 0;
        capacity = 0L;
        origin = BlockPos.ZERO;

        smallCells = 0;
        bigCells = 0;
        portsIn = 0;
        portsOut = 0;
        Arrays.fill(portTiers, 0);

        if (level instanceof ServerLevel server) {
            for (BlockPos portPos : portPositions) {
                if (server.hasChunkAt(portPos)
                        && server.getBlockEntity(portPos) instanceof BlockEntityEnergyBankPortSC port) {
                    port.bindController(null);
                }
            }
        }
        portPositions.clear();

        badReason = reason;
        badPos = pos.immutable();

        // Энергия принадлежит контроллеру и сохраняется при разборке.
        if (changed) {
            markDirtyAndSync();
        }
    }

    public static void serverTick(
            Level level,
            BlockPos pos,
            BlockState state,
            BlockEntityEnergyBankControllerSC controller
    ) {
        if (!(level instanceof ServerLevel server) || controller.isRemoved()) {
            return;
        }

        long elapsed = server.getGameTime() - controller.lastScan;

        if (elapsed < 0L
                || (controller.structureDirty && elapsed >= DIRTY_INTERVAL)
                || (controller.waitingOnChunks && elapsed >= CHUNK_INTERVAL)
                || elapsed >= FULL_SCAN_INTERVAL) {
            controller.scan(server);
        }

        if (controller.formed()
                && !controller.structureDirty
                && !controller.waitingOnChunks) {

            if (chunksLoaded(server, controller.origin, controller.size)) {
                controller.transfer(server);
            } else {
                controller.waitingOnChunks = true;
            }
        }

        if (++controller.secondTicks >= 20) {
            controller.secondTicks = 0;
            controller.finishSecond(server);
        }
    }

    private void transfer(ServerLevel level) {
        boolean changed = false;

        for (BlockPos pos : portPositions) {
            if (!level.hasChunkAt(pos)) {
                waitingOnChunks = true;
                continue;
            }

            if (!(level.getBlockEntity(pos)
                    instanceof EnergyBankMathSC.IBankPortAccess port)) {
                structureDirty = true;
                continue;
            }

            long rate = EnergyBankMathSC.portRate(port.getPortTier());

            if (rate <= 0L) {
                continue;
            }

            if (port.isOut()) {
                long toPut = Math.min(
                        rate,
                        Math.min(energy, port.getPortRoom())
                );

                if (toPut > 0L) {
                    long put = port.bankPut(toPut);

                    if (put > 0L) {
                        energy -= put;
                        secOut += put;
                        changed = true;
                    }
                }
            } else if (energy < capacity) {
                long toTake = Math.min(
                        rate,
                        Math.min(capacity - energy, port.getPortEnergy())
                );

                if (toTake > 0L) {
                    long taken = port.bankTake(toTake);

                    if (taken > 0L) {
                        energy += taken;
                        secIn += taken;
                        changed = true;
                    }
                }
            }
        }

        if (changed) {
            setChanged();
        }
    }

    private void finishSecond(ServerLevel level) {
        nowIn = secIn / 20L;
        nowOut = secOut / 20L;

        histIn[histHead] = nowIn;
        histOut[histHead] = nowOut;
        histHead = (histHead + 1) % EnergyBankMathSC.HISTORY;

        secIn = 0L;
        secOut = 0L;

        int signal = getComparatorOutput();

        if (signal != lastComparator) {
            lastComparator = signal;
            level.updateNeighbourForOutputSignal(
                    worldPosition,
                    getBlockState().getBlock()
            );
        }

        // Keep client core render smoothly updated (max 1 packet/sec when charge changes)
        if (formed() && energy != lastSyncedEnergy) {
            lastSyncedEnergy = energy;
            markDirtyAndSync();
        }
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);

        tag.putLong("Energy", energy);
        tag.putLong("Capacity", capacity);
        tag.putInt("Size", size);
        tag.putLong("Origin", origin.asLong());

        tag.putInt("SmallCells", smallCells);
        tag.putInt("BigCells", bigCells);
        tag.putInt("PortsIn", portsIn);
        tag.putInt("PortsOut", portsOut);
        tag.putIntArray("PortTiers", portTiers);

        tag.putInt("BadReason", badReason);
        tag.putLong("BadPos", badPos.asLong());
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        int prevSize = size;
        BlockPos prevOrigin = origin;
        super.loadAdditional(tag, registries);

        energy = Math.max(0L, tag.getLong("Energy"));

        int savedSize = tag.getInt("Size");
        BlockPos savedOrigin = BlockPos.of(tag.getLong("Origin"));

        int x = worldPosition.getX() - savedOrigin.getX();
        int y = worldPosition.getY() - savedOrigin.getY();
        int z = worldPosition.getZ() - savedOrigin.getZ();

        boolean valid = EnergyBankMathSC.validSize(savedSize)
                && x >= 0 && x < savedSize
                && y >= 0 && y < savedSize
                && z >= 0 && z < savedSize
                && EnergyBankMathSC.boundaries(savedSize, x, y, z) == 1;

        size = valid ? savedSize : 0;
        origin = valid ? savedOrigin : BlockPos.ZERO;
        capacity = valid ? Math.max(0L, tag.getLong("Capacity")) : 0L;

        smallCells = valid ? Math.max(0, tag.getInt("SmallCells")) : 0;
        bigCells = valid ? Math.max(0, tag.getInt("BigCells")) : 0;
        portsIn = valid ? Math.max(0, tag.getInt("PortsIn")) : 0;
        portsOut = valid ? Math.max(0, tag.getInt("PortsOut")) : 0;
        Arrays.fill(portTiers, 0);
        if (valid && tag.contains("PortTiers")) {
            int[] savedTiers = tag.getIntArray("PortTiers");
            System.arraycopy(savedTiers, 0, portTiers, 0, Math.min(savedTiers.length, portTiers.length));
        }

        badReason = tag.contains("BadReason")
                ? tag.getInt("BadReason")
                : valid ? 0 : EnergyBankMathSC.R_SIZE;

        badPos = BlockPos.of(tag.getLong("BadPos"));

        portPositions.clear();
        structureDirty = true;
        waitingOnChunks = false;
        lastScan = -FULL_SCAN_INTERVAL;
        lastComparator = -1;
        lastSyncedEnergy = energy;

        // Refresh client CTM registry & chunks immediately whenever a bank forms or unforms
        if (level != null && level.isClientSide) {
            clientMultiblockHook.accept(this, false);
        }
    }

    @Override
    public void saveToItemStack(ItemStack stack) {
        super.saveToItemStack(stack);

        stack.set(
                SCDataComponents.SAVED_MACHINE.get(),
                SCDataComponents.SavedMachineData.of(
                        false,
                        0,
                        energy,
                        List.of(),
                        FluidStack.EMPTY,
                        FluidStack.EMPTY,
                        new CompoundTag()
                )
        );
    }

    @Override
    public void applyPlacedFromItem(ItemStack stack) {
        super.applyPlacedFromItem(stack);

        SCDataComponents.SavedMachineData data =
                stack.get(SCDataComponents.SAVED_MACHINE.get());

        if (data != null) {
            energy = Math.max(0L, data.energy());
        }

        structureDirty = true;
        waitingOnChunks = false;
        markDirtyAndSync();
    }

    public boolean formed() {
        return size > 0;
    }

    public boolean isFormed() {
        return formed();
    }

    public boolean isWaitingOnChunks() {
        return waitingOnChunks;
    }

    public boolean isStructureDirty() {
        return structureDirty;
    }

    public long getEnergy() {
        return energy;
    }

    public long getCapacity() {
        return capacity;
    }

    public int getSize() {
        return size;
    }

    public BlockPos getOrigin() {
        return origin;
    }

    public int getSmallCells() {
        return smallCells;
    }

    public int getBigCells() {
        return bigCells;
    }

    public int getPortsIn() {
        return portsIn;
    }

    public int getPortsOut() {
        return portsOut;
    }

    public int getPortTierPacked(int ordinal) {
        return ordinal >= 0 && ordinal < portTiers.length ? portTiers[ordinal] : 0;
    }

    public boolean containsBlock(BlockPos pos) {
        if (!formed()) return false;
        int dx = pos.getX() - origin.getX();
        int dy = pos.getY() - origin.getY();
        int dz = pos.getZ() - origin.getZ();
        return dx >= 0 && dx < size && dy >= 0 && dy < size && dz >= 0 && dz < size;
    }

    @org.jetbrains.annotations.Nullable
    public static BlockEntityEnergyBankControllerSC findFormedControllerContaining(
            net.minecraft.world.level.BlockAndTintGetter level,
            BlockPos pos
    ) {
        int r = EnergyBankMathSC.SIZE_MAX - 1;
        for (int dy = -r; dy <= r; dy++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    BlockPos p = pos.offset(dx, dy, dz);
                    if (level.getBlockEntity(p) instanceof BlockEntityEnergyBankControllerSC c && c.containsBlock(pos)) {
                        return c;
                    }
                }
            }
        }
        return null;
    }

    public int getBadReason() {
        return badReason;
    }

    public BlockPos getBadPos() {
        return badPos;
    }

    public List<BlockPos> getPortPositions() {
        return List.copyOf(portPositions);
    }

    public long getNowIn() {
        return nowIn;
    }

    public long getNowOut() {
        return nowOut;
    }

    public long getSecIn() {
        return secIn;
    }

    public long getSecOut() {
        return secOut;
    }

    public int getHistHead() {
        return histHead;
    }

    public long[] getHistIn() {
        return histIn.clone();
    }

    public long[] getHistOut() {
        return histOut.clone();
    }

    public long getHistIn(int index) {
        return histIn[Math.floorMod(index, histIn.length)];
    }

    public long getHistOut(int index) {
        return histOut[Math.floorMod(index, histOut.length)];
    }

    public int getComparatorOutput() {
        if (!formed() || capacity <= 0L || energy <= 0L) {
            return 0;
        }

        if (energy >= capacity) {
            return 15;
        }

        return (int) Math.floor(15.0D * energy / capacity);
    }

    public void setEnergyDirect(long energy) {
        long next = Math.max(0L, energy);

        if (this.energy != next) {
            this.energy = next;
            markDirtyAndSync();
        }
    }
}
