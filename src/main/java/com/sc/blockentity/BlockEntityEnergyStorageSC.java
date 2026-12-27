package com.sc.blockentity;

import com.sc.capability.SCCapabilities;
import com.sc.component.SCDataComponents;
import com.sc.config.SCConfig;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.machine.UpgradeType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/*
 * Интеграционные допущения, поскольку соответствующие исходники
 * отсутствуют в переданных файлах:
 *
 * SCConfig находится в com.sc.config.
 * SCConfig.converterFePerEu() возвращает положительный целый коэффициент.
 * IEnergyItemSC предоставляет методы:
 * long charge(long amount, Tier tier, boolean simulate);
 * long discharge(long amount, Tier tier, boolean simulate).
 *
 * Сигнатуры необходимо сверить с проектом. Сборка не запускалась.
 */
public class BlockEntityEnergyStorageSC extends BlockEntityEnergyBase {

    public static final int SLOT_CHARGE = 0;
    public static final int SLOT_DISCHARGE = 1;

    public static final int FACE_REMOVED = -1;
    public static final int FACE_REJECTED = 0;
    public static final int FACE_ADDED = 1;
    public static final int FACE_LIMIT_REACHED = 2;

    private static final int FLOW_WINDOW = 20;
    private static final int DIRECTION_MASK = 0x3F;

    private final ItemStackHandler itemInventory = new ItemStackHandler(2) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return !stack.isEmpty()
                    && (stack.getCapability(SCCapabilities.EU_ITEM) != null
                    || stack.getCapability(Capabilities.EnergyStorage.ITEM) != null);
        }

        @Override
        protected void onContentsChanged(int slot) {
            if (!loadingItems) {
                setChanged();
            }
        }
    };

    private boolean loadingItems;

    private int extraOutputMask;

    private final long[] flowHistory = new long[FLOW_WINDOW];
    private final long[] inHistory = new long[FLOW_WINDOW];
    private int flowIndex;
    private int flowSamples;
    private long flowSum;
    private long flowPerTick;
    private long inSum;
    private long receivedPerTick;
    private long tickReceived;
    private long previousEnergy;
    private boolean flowInitialized;

    private int comparatorTicks;
    private int lastComparator = -1;

    @Nullable
    private Tier adaptiveOutTier;
    private int adaptiveScanTicks;

    /*
     * Остаток FE обеспечивает сохранение энергии, если сторонний
     * обработчик принимает или отдаёт некратное количество FE.
     */
    private long feRemainder;

    public BlockEntityEnergyStorageSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state,
            Tier tier
    ) {
        super(type, pos, state, tier, 4);
    }

    public static long capacityForTier(Tier tier) {
        return switch (tier) {
            case LV -> 40_000L;
            case MV -> 300_000L;
            case HV -> 4_000_000L;
            case EV -> 40_000_000L;
            case IV -> 300_000_000L;
            case QV -> 1_000_000_000L;
            case XV -> 2_000_000_000L;
            case SV -> 8_000_000_000L;
            default -> tier.getBuffer();
        };
    }

    @Override
    protected long baseEnergyBuffer() {
        return capacityForTier(baseTier);
    }

    @Override
    public long getMaxEnergyStored() {
        return capacityForTier(baseTier)
                * (100L + 25L * upgradeCount(UpgradeType.ENERGY_STORAGE))
                / 100L;
    }

    public ItemStackHandler getItemInventory() {
        return itemInventory;
    }

    public boolean isChargePad() {
        return false;
    }

    public boolean isPadOwnerOnly() {
        return false;
    }

    public int getPacketsPerTick() {
        return packetsPerTick();
    }

    /** Extracts up to {@code maxEu} directly for a multiblock reactor's port-based ignition charge. */
    public long extractForReactorIgnition(long maxEu) {
        if (maxEu <= 0L || !isEffectivePowerOn() || energyStored <= 0L) {
            return 0L;
        }
        return consumeEnergyInternal(Math.min(maxEu, energyStored));
    }

    @Override
    public boolean canAcceptUpgrade(UpgradeType type) {
        return switch (type) {
            case TRANSFORMER, UNIVERSAL_TRANSFORMER, ENERGY_STORAGE,
                 OVERDRIVE, ADAPTIVE_TRANSFORMER -> true;
            case OUTPUT_SPLITTER -> !isChargePad()
                    && baseTier.ordinal() >= Tier.HV.ordinal();
            default -> false;
        };
    }

    @Override
    protected int packetsPerTick() {
        return 1 + Math.min(4, upgradeCount(UpgradeType.OVERDRIVE));
    }

    public Direction getFacing() {
        BlockState state = getBlockState();

        if (state.hasProperty(BlockStateProperties.FACING)) {
            return state.getValue(BlockStateProperties.FACING);
        }

        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }

        return Direction.NORTH;
    }

    private int maxExtraOutputs() {
        return canAcceptUpgrade(UpgradeType.OUTPUT_SPLITTER)
                ? upgradeCount(UpgradeType.OUTPUT_SPLITTER)
                : 0;
    }

    private void trimExtraOutputMask() {
        int mask = extraOutputMask
                & DIRECTION_MASK
                & ~(1 << getFacing().ordinal());

        int limit = maxExtraOutputs();

        while (Integer.bitCount(mask) > limit) {
            mask &= ~Integer.highestOneBit(mask);
        }

        extraOutputMask = mask;
    }

    public int getExtraOutputMask() {
        return extraOutputMask;
    }

    public boolean isOutputFace(Direction side) {
        return side == getFacing()
                || (extraOutputMask & (1 << side.ordinal())) != 0;
    }

    @Override
    public boolean isEnergySource(@Nullable Direction side) {
        return side == null || isOutputFace(side);
    }

    @Override
    public boolean isEnergySink(@Nullable Direction side) {
        return side == null || !isOutputFace(side);
    }

    public int toggleExtraOutputFace(Direction face) {
        if (face == getFacing() || maxExtraOutputs() == 0) {
            return FACE_REJECTED;
        }

        trimExtraOutputMask();

        int bit = 1 << face.ordinal();

        if ((extraOutputMask & bit) != 0) {
            extraOutputMask &= ~bit;
            invalidateOutputs();
            return FACE_REMOVED;
        }

        if (Integer.bitCount(extraOutputMask) >= maxExtraOutputs()) {
            return FACE_LIMIT_REACHED;
        }

        extraOutputMask |= bit;
        invalidateOutputs();

        return FACE_ADDED;
    }

    public void onFacingChanged(Direction facing) {
        extraOutputMask &= ~(1 << facing.ordinal());
        trimExtraOutputMask();
        invalidateOutputs();
    }

    @Override
    public Tier outputTier() {
        Tier base = super.outputTier();
        if (upgradeCount(UpgradeType.ADAPTIVE_TRANSFORMER) > 0
                && adaptiveOutTier != null
                && adaptiveOutTier.ordinal() > base.ordinal()) {
            return adaptiveOutTier;
        }
        return base;
    }

    private void refreshAdaptiveTier(ServerLevel sl) {
        if (upgradeCount(UpgradeType.ADAPTIVE_TRANSFORMER) <= 0) {
            if (adaptiveOutTier != null) {
                adaptiveOutTier = null;
                EnergyNetSC.instance().invalidate(sl);
                setChanged();
            }
            return;
        }
        Tier capTier = Tier.byOrdinal(Math.min(Tier.SV.ordinal(), baseTier.ordinal() + 2));
        Tier resolved = null;
        for (Direction d : Direction.values()) {
            if (!isOutputFace(d)) {
                continue;
            }
            if (!sl.hasChunkAt(worldPosition.relative(d))) {
                resolved = null;
                break;
            }
            boolean hasModCable = EnergyNetSC.instance().hasModCableOnFace(sl, worldPosition, d);
            Tier faceTier = EnergyNetSC.instance().weakestConnectedConsumerTier(sl, worldPosition, d);
            if (faceTier == null) {
                if (hasModCable) {
                    resolved = null;
                    break;
                }
                continue;
            }
            if (resolved == null || faceTier.ordinal() < resolved.ordinal()) {
                resolved = faceTier;
            }
        }
        if (resolved != null && resolved.ordinal() > capTier.ordinal()) {
            resolved = capTier;
        }
        if (resolved != adaptiveOutTier) {
            adaptiveOutTier = resolved;
            EnergyNetSC.instance().invalidate(sl);
            setChanged();
        }
    }

    private void invalidateOutputs() {
        adaptiveScanTicks = 0;
        if (level != null && !level.isClientSide) {
            level.invalidateCapabilities(worldPosition);
            EnergyNetSC.instance().invalidate(level);
        }

        markDirtyAndSync();
    }

    @Override
    protected void onUpgradesChanged() {
        trimExtraOutputMask();
        adaptiveScanTicks = 0;
        if (upgradeCount(UpgradeType.ADAPTIVE_TRANSFORMER) <= 0) {
            adaptiveOutTier = null;
        }

        /*
         * При снятии расширителя сохраняем уже накопленную энергию.
         * Приём возобновится после освобождения места.
         */
        super.onUpgradesChanged();
    }

    public long getFlowPerTick() {
        return flowPerTick;
    }

    public long getReceivedPerTick() {
        return receivedPerTick;
    }

    @Override
    protected long addEnergyInternal(long amount) {
        long added = super.addEnergyInternal(amount);
        if (added > 0L) {
            tickReceived += added;
        }
        return added;
    }

    @Override
    public long receiveEnergy(
            @Nullable Direction from,
            int voltage,
            long amount,
            boolean simulate
    ) {
        long accepted = super.receiveEnergy(from, voltage, amount, simulate);
        if (!simulate && accepted > 0L) {
            tickReceived += accepted;
        }
        return accepted;
    }

    public int getComparatorOutput() {
        long capacity = getMaxEnergyStored();

        if (capacity <= 0L) {
            return 0;
        }

        long stored = Math.clamp(energyStored, 0L, capacity);

        return (int) (stored * 15L / capacity);
    }

    private void updateFlow() {
        if (!flowInitialized) {
            previousEnergy = energyStored;
            tickReceived = 0L;
            flowInitialized = true;
            return;
        }

        long delta = energyStored - previousEnergy;
        previousEnergy = energyStored;
        long inTick = tickReceived;
        tickReceived = 0L;

        flowSum -= flowHistory[flowIndex];
        flowHistory[flowIndex] = delta;
        flowSum += delta;

        inSum -= inHistory[flowIndex];
        inHistory[flowIndex] = inTick;
        inSum += inTick;

        flowIndex = (flowIndex + 1) % FLOW_WINDOW;
        flowSamples = Math.min(FLOW_WINDOW, flowSamples + 1);
        flowPerTick = flowSum / flowSamples;
        receivedPerTick = inSum / flowSamples;
    }

    private void updateComparator(ServerLevel serverLevel) {
        if (++comparatorTicks < 20) {
            return;
        }

        comparatorTicks = 0;

        int signal = getComparatorOutput();

        if (signal != lastComparator) {
            lastComparator = signal;

            serverLevel.updateNeighbourForOutputSignal(
                    worldPosition,
                    getBlockState().getBlock()
            );
        }
    }

    protected static int fePerEu() {
        return Math.max(1, (int) SCConfig.converterFePerEu());
    }

    private static int toFeLimit(long eu, int ratio) {
        if (eu <= 0L) {
            return 0;
        }

        return eu > Integer.MAX_VALUE / ratio
                ? Integer.MAX_VALUE
                : (int) (eu * ratio);
    }

    /*
     * Единственная точка адаптации нативного API предметов.
     */
    protected long chargeNativeItem(
            ItemStack stack,
            IEnergyItemSC item,
            long amount,
            Tier tier
    ) {
        return item.charge(stack, amount, tier, false);
    }

    protected long dischargeNativeItem(
            ItemStack stack,
            IEnergyItemSC item,
            long amount,
            Tier tier
    ) {
        return item.discharge(stack, amount, tier, false);
    }

    /*
     * Возвращает количество списанных целых EU.
     * FE-остаток сохраняется в самой машине.
     */
    protected long chargeItem(ItemStack stack, long budget) {
        if (stack.isEmpty() || budget <= 0L) {
            return 0L;
        }

        long available = Math.min(energyStored, budget);

        if (available <= 0L) {
            return 0L;
        }

        IEnergyItemSC nativeItem =
                stack.getCapability(SCCapabilities.EU_ITEM);

        if (nativeItem != null) {
            long charged = Math.clamp(
                    chargeNativeItem(stack, nativeItem, available, outputTier()),
                    0L,
                    available
            );

            return consumeEnergyInternal(charged);
        }

        IEnergyStorage fe =
                stack.getCapability(Capabilities.EnergyStorage.ITEM);

        if (fe == null || !fe.canReceive()) {
            return 0L;
        }

        int ratio = fePerEu();
        int limit = toFeLimit(available, ratio);

        int accepted = Math.clamp(
                fe.receiveEnergy(limit, false),
                0,
                limit
        );

        if (accepted <= 0) {
            return 0L;
        }

        long required = Math.max(0L, accepted - feRemainder);
        long spent = (required + ratio - 1L) / ratio;

        feRemainder += spent * ratio - accepted;

        consumeEnergyInternal(spent);
        setChanged();

        return spent;
    }

    protected long dischargeItem(ItemStack stack, long budget) {
        if (stack.isEmpty() || budget <= 0L) {
            return 0L;
        }

        long space = Math.max(0L, getMaxEnergyStored() - energyStored);
        long available = Math.min(space, budget);

        if (available <= 0L) {
            return 0L;
        }

        IEnergyItemSC nativeItem =
                stack.getCapability(SCCapabilities.EU_ITEM);

        if (nativeItem != null) {
            long received = Math.clamp(
                    dischargeNativeItem(stack, nativeItem, available, inputTier()),
                    0L,
                    available
            );

            return addEnergyInternal(received);
        }

        IEnergyStorage fe =
                stack.getCapability(Capabilities.EnergyStorage.ITEM);

        if (fe == null || !fe.canExtract()) {
            return 0L;
        }

        int ratio = fePerEu();

        int limit = (int) Math.max(
                0L,
                (long) toFeLimit(available, ratio) - feRemainder
        );

        if (limit == 0) {
            return 0L;
        }

        int extracted = Math.clamp(
                fe.extractEnergy(limit, false),
                0,
                limit
        );

        if (extracted <= 0) {
            return 0L;
        }

        long total = feRemainder + extracted;
        long received = total / ratio;

        feRemainder = total % ratio;

        addEnergyInternal(received);
        setChanged();

        return received;
    }

    protected long getFeRemainder() {
        return feRemainder;
    }

    protected void tickExtra(ServerLevel level) {
    }

    protected void tickPoweredOff(ServerLevel level) {
    }

    public static void serverTick(
            Level level,
            BlockPos pos,
            BlockState state,
            BlockEntityEnergyStorageSC be
    ) {
        if (!(level instanceof ServerLevel serverLevel)
                || be.isRemoved()) {
            return;
        }

        if (!be.flowInitialized) {
            be.previousEnergy = be.energyStored;
            be.flowInitialized = true;
        }

        be.refreshAdaptiveTier(serverLevel);

        if (be.isEffectivePowerOn()) {
            int packets = be.packetsPerTick();

            long chargeBudget =
                    (long) be.outputTier().getVoltage() * packets;

            long dischargeBudget =
                    (long) be.inputTier().getVoltage() * packets;

            be.chargeItem(
                    be.itemInventory.getStackInSlot(SLOT_CHARGE),
                    chargeBudget
            );

            be.dischargeItem(
                    be.itemInventory.getStackInSlot(SLOT_DISCHARGE),
                    dischargeBudget
            );

            be.tickExtra(serverLevel);
        } else {
            be.tickPoweredOff(serverLevel);
        }

        be.updateFlow();
        be.updateComparator(serverLevel);
    }

    @Override
    public void dropLooseWorkingInventory(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }

        for (int slot = 0; slot < itemInventory.getSlots(); slot++) {
            ItemStack stack = itemInventory.extractItem(
                    slot,
                    Integer.MAX_VALUE,
                    false
            );

            if (!stack.isEmpty()) {
                Containers.dropItemStack(
                        level,
                        pos.getX() + 0.5D,
                        pos.getY() + 0.5D,
                        pos.getZ() + 0.5D,
                        stack
                );
            }
        }
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);

        tag.put("StorageItems", itemInventory.serializeNBT(registries));
        tag.putInt("ExtraOutputMask", extraOutputMask);
        tag.putLong("FeRemainder", feRemainder);
        tag.putLong("FlowPerTick", flowPerTick);
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);

        loadingItems = true;

        try {
            if (tag.contains("StorageItems")) {
                CompoundTag inventoryTag =
                        tag.getCompound("StorageItems").copy();

                inventoryTag.putInt("Size", 2);

                itemInventory.deserializeNBT(registries, inventoryTag);
            } else {
                itemInventory.setStackInSlot(SLOT_CHARGE, ItemStack.EMPTY);
                itemInventory.setStackInSlot(SLOT_DISCHARGE, ItemStack.EMPTY);
            }
        } finally {
            loadingItems = false;
        }

        extraOutputMask = tag.getInt("ExtraOutputMask");
        trimExtraOutputMask();

        feRemainder = Math.max(0L, tag.getLong("FeRemainder"));
        flowPerTick = tag.getLong("FlowPerTick");

        previousEnergy = energyStored;
        flowInitialized = true;
    }

    @Override
    protected void writeSavedExtra(CompoundTag tag) {
        super.writeSavedExtra(tag);

        if (extraOutputMask != 0) {
            tag.putInt("ExtraOutputMask", extraOutputMask);
        }

        if (feRemainder > 0L) {
            tag.putLong("FeRemainder", feRemainder);
        }
    }

    @Override
    protected void readSavedExtra(CompoundTag tag) {
        super.readSavedExtra(tag);

        extraOutputMask = tag.getInt("ExtraOutputMask");
        feRemainder = Math.max(0L, tag.getLong("FeRemainder"));

        trimExtraOutputMask();
    }

    @Override
    public void saveToItemStack(ItemStack stack) {
        super.saveToItemStack(stack);

        List<ItemStack> upgrades =
                new ArrayList<>(upgradeInventory.getSlots());

        for (int slot = 0; slot < upgradeInventory.getSlots(); slot++) {
            upgrades.add(upgradeInventory.getStackInSlot(slot).copy());
        }

        CompoundTag extra = new CompoundTag();
        writeSavedExtra(extra);

        /*
         * Записываем компонент даже для пустого выключенного накопителя.
         * Базовый класс принудительно сохраняет powerOn=false.
         */
        stack.set(
                SCDataComponents.SAVED_MACHINE.get(),
                SCDataComponents.SavedMachineData.of(
                        powerOn,
                        redstoneMode,
                        energyStored,
                        upgrades,
                        exportSavedTank1(),
                        exportSavedTank2(),
                        extra
                )
        );
    }

    @Override
    public void applyPlacedFromItem(ItemStack stack) {
        super.applyPlacedFromItem(stack);

        SCDataComponents.SavedMachineData data =
                stack.get(SCDataComponents.SAVED_MACHINE.get());

        powerOn = false;

        trimExtraOutputMask();

        previousEnergy = energyStored;
        flowInitialized = true;

        invalidateOutputs();
    }
}
