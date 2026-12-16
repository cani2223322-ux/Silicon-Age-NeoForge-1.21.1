package com.sc.blockentity;

import com.sc.capability.SCCapabilities;
import com.sc.component.SCDataComponents;
import com.sc.config.SCConfig;
import com.sc.energy.Tier;
import com.sc.item.ItemConverterModuleSC;
import com.sc.item.ItemConverterModuleSC.Kind;
import com.sc.item.ItemUpgradeSC;
import com.sc.machine.UpgradeType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

// Сигнатуры IEnergyItemSC и BlockEntityBaseSC требуют сверки с проектом.
// Сборка не запускалась. Тип BE передаётся через фабрику регистрации.
public class BlockEntityEnergyConverterSC extends BlockEntityEnergyBase {
    public static final int MODE_OFF = 0, MODE_IN = 1, MODE_OUT = 2;
    public static final int BUF_AUTO = 0, BUF_EU = 1, BUF_FE = 2;
    public static final int DIR_EU_TO_FE = 0, DIR_FE_TO_EU = 1, DIR_BALANCE = 2;
    public static final long BASE_EU_CAPACITY = 1_000_000L;

    private final int[] sideModes = new int[6], sideBuffers = new int[6];
    private final long[] euHistory = new long[20], feHistory = new long[20];
    private int conversionDir, historyIndex;
    private long feStored, euSum, feSum, feIn, feOut;
    private long budgetTick = Long.MIN_VALUE;
    private boolean restoring;

    private final ItemStackHandler chargeInventory = new ItemStackHandler(1) {
        @Override public int getSlotLimit(int slot) { return 1; }

        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getCapability(SCCapabilities.EU_ITEM) != null
                    || stack.getCapability(Capabilities.EnergyStorage.ITEM) != null;
        }

        @Override protected void onContentsChanged(int slot) {
            if (!restoring) setChanged();
        }
    };

    private final ItemStackHandler moduleInventory = new ItemStackHandler(6) {
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            UpgradeType t = ItemUpgradeSC.typeOf(stack);
            return ItemConverterModuleSC.kindOf(stack) != null
                    || t == UpgradeType.TRANSFORMER
                    || t == UpgradeType.UNIVERSAL_TRANSFORMER
                    || t == UpgradeType.ENERGY_STORAGE;
        }

        @Override protected void onContentsChanged(int slot) {
            if (!restoring) onUpgradesChanged();
        }
    };

    public BlockEntityEnergyConverterSC(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, Tier.HV, 0);
        Arrays.fill(sideModes, MODE_IN);
    }

    public ItemStackHandler getChargeInventory() { return chargeInventory; }
    public ItemStackHandler getModuleInventory() { return moduleInventory; }
    public int getSideMode(Direction d) { return sideModes[d.ordinal()]; }
    public int getSideBuffer(Direction d) { return sideBuffers[d.ordinal()]; }
    public int getConversionDir() { return conversionDir; }
    public long getFeStored() { return feStored; }
    public long getConvEuPerTick() { return euSum / 20; }
    public long getConvFePerTick() { return feSum / 20; }

    private void setSide(int[] values, Direction d, int value) {
        int i = d.ordinal();
        value = Math.clamp(value, 0, 2);
        if (values[i] == value) return;
        values[i] = value;
        onUpgradesChanged();
    }

    public void setSideMode(Direction d, int v) { setSide(sideModes, d, v); }
    public void setSideBuffer(Direction d, int v) { setSide(sideBuffers, d, v); }
    public void cycleSideMode(Direction d) { setSideMode(d, (getSideMode(d) + 1) % 3); }
    public void cycleSideBuffer(Direction d) { setSideBuffer(d, (getSideBuffer(d) + 1) % 3); }
    public void cycleConversionDir() { setConversionDir((conversionDir + 1) % 3); }

    public void setConversionDir(int value) {
        value = Math.clamp(value, 0, 2);
        if (conversionDir == value) return;
        conversionDir = value;
        onUpgradesChanged();
    }

    private int count(Object kind, int limit) {
        int n = 0;
        for (int i = 0; i < moduleInventory.getSlots(); i++) {
            ItemStack s = moduleInventory.getStackInSlot(i);
            if (!s.isEmpty() && (ItemUpgradeSC.typeOf(s) == kind
                    || ItemConverterModuleSC.kindOf(s) == kind)) {
                n += s.getCount();
                if (n >= limit) return limit;
            }
        }
        return n;
    }

    @Override public boolean acceptsAnyVoltage() {
        return count(UpgradeType.UNIVERSAL_TRANSFORMER, 1) > 0;
    }

    @Override public Tier inputTier() {
        return acceptsAnyVoltage() ? Tier.max() : outputTier();
    }

    @Override public Tier outputTier() {
        return Tier.byOrdinal(Tier.HV.ordinal() + count(UpgradeType.TRANSFORMER, 5));
    }

    @Override protected int packetsPerTick() { return 1 << count(Kind.AMPLIFIER, 3); }

    @Override public long getMaxEnergyStored() {
        return BASE_EU_CAPACITY << count(UpgradeType.ENERGY_STORAGE, 4);
    }

    public long getMaxFeStored() {
        return Math.max(4_000L, Math.round(getMaxEnergyStored() * SCConfig.converterFePerEu()));
    }

    public void setFeStoredDirect(long value) {
        feStored = Math.clamp(value, 0L, getMaxFeStored());
        setChanged();
    }

    public int effectiveLossPercent() {
        return Math.max(1, SCConfig.converterLossPercent() - 2 * count(Kind.EFFICIENCY, 2));
    }

    @Override public boolean canConnectEnergy(@Nullable Direction d) {
        return d == null || (getSideMode(d) != MODE_OFF && getSideBuffer(d) != BUF_FE);
    }

    @Override public boolean isEnergySink(@Nullable Direction d) {
        return d == null || (canConnectEnergy(d) && getSideMode(d) == MODE_IN);
    }

    @Override public boolean isEnergySource(@Nullable Direction d) {
        return d == null || (canConnectEnergy(d) && getSideMode(d) == MODE_OUT);
    }

    private long euBudget() { return (long) outputTier().getVoltage() * packetsPerTick(); }

    private long feBudget() {
        return BigDecimal.valueOf(SCConfig.converterFePerEu())
                .multiply(BigDecimal.valueOf(euBudget())).longValue();
    }

    private void refreshBudget() {
        if (level != null && budgetTick != level.getGameTime()) {
            budgetTick = level.getGameTime();
            feIn = feOut = 0;
        }
    }

    private boolean allowsFe(@Nullable Direction d, int mode) {
        return d == null || (getSideBuffer(d) != BUF_EU && getSideMode(d) == mode);
    }

    private static int asInt(long v) { return Math.clamp(v, 0, Integer.MAX_VALUE); }

    @Nullable public IEnergyStorage getFeCapability(@Nullable Direction side) {
        if (side != null && (getSideMode(side) == MODE_OFF || getSideBuffer(side) == BUF_EU))
            return null;

        return new IEnergyStorage() {
            @Override public boolean canReceive() {
                return isEffectivePowerOn() && allowsFe(side, MODE_IN);
            }

            @Override public boolean canExtract() {
                return isEffectivePowerOn() && allowsFe(side, MODE_OUT);
            }

            @Override public int getEnergyStored() { return asInt(feStored); }
            @Override public int getMaxEnergyStored() { return asInt(getMaxFeStored()); }

            @Override public int receiveEnergy(int amount, boolean simulate) {
                if (!canReceive() || amount <= 0) return 0;
                refreshBudget();
                int n = Math.min(amount, asInt(Math.min(feBudget() - feIn,
                        getMaxFeStored() - feStored)));
                if (!simulate && n > 0) {
                    feStored += n;
                    feIn += n;
                    setChanged();
                }
                return n;
            }

            @Override public int extractEnergy(int amount, boolean simulate) {
                if (!canExtract() || amount <= 0) return 0;
                refreshBudget();
                int n = Math.min(amount, asInt(Math.min(feBudget() - feOut, feStored)));
                if (!simulate && n > 0) {
                    feStored -= n;
                    feOut += n;
                    setChanged();
                }
                return n;
            }
        };
    }

    private void record(long eu, long fe) {
        euSum += eu - euHistory[historyIndex];
        feSum += fe - feHistory[historyIndex];
        euHistory[historyIndex] = eu;
        feHistory[historyIndex] = fe;
        historyIndex = (historyIndex + 1) % 20;
    }

    private void convert() {
        BigDecimal ratio = BigDecimal.valueOf(SCConfig.converterFePerEu());
        BigDecimal keep = BigDecimal.valueOf(100 - effectiveLossPercent(), 2);
        BigDecimal difference = BigDecimal.valueOf(energyStored).multiply(ratio)
                .subtract(BigDecimal.valueOf(feStored));
        boolean forward = conversionDir == DIR_EU_TO_FE
                || (conversionDir == DIR_BALANCE && difference.signum() > 0);
        long available = forward ? Math.min(energyStored, euBudget())
                : Math.min(feStored, feBudget());
        long room = forward ? getMaxFeStored() - feStored : getMaxEnergyStored() - energyStored;
        BigDecimal numerator = forward ? ratio.multiply(keep) : keep;
        BigDecimal denominator = forward ? BigDecimal.ONE : ratio;

        if (conversionDir == DIR_BALANCE) {
            BigDecimal divisor = BigDecimal.ONE.add(keep);
            if (forward) divisor = divisor.multiply(ratio);
            available = Math.min(available, difference.abs()
                    .divide(divisor, 0, RoundingMode.DOWN).longValue());
        }

        if (available <= 0 || room <= 0) { record(0, 0); return; }
        long output = Math.min(room, BigDecimal.valueOf(available).multiply(numerator)
                .divide(denominator, 0, RoundingMode.FLOOR).longValue());
        if (output <= 0) { record(0, 0); return; }

        long input = BigDecimal.valueOf(output).multiply(denominator)
                .divide(numerator, 0, RoundingMode.CEILING).longValue();
        energyStored += forward ? -input : output;
        feStored += forward ? output : -input;
        record(forward ? input : output, forward ? output : input);
        setChanged();
    }

    private void pushFe(IEnergyStorage target) {
        int offer = asInt(Math.min(feStored, feBudget() - feOut));
        if (offer <= 0 || !target.canReceive()) return;
        // Резерв до вызова внешнего обработчика исключает повторную выдачу.
        feStored -= offer;
        feOut += offer;
        int sent = 0;
        try {
            sent = Math.clamp(target.receiveEnergy(offer, false), 0, offer);
        } finally {
            feStored += offer - sent;
            feOut -= offer - sent;
            if (sent > 0) setChanged();
        }
    }

    private void chargeItem() {
        ItemStack stack = chargeInventory.getStackInSlot(0);
        if (stack.isEmpty()) return;
        var eu = stack.getCapability(SCCapabilities.EU_ITEM);
        if (eu != null) {
            long offer = Math.min(energyStored, euBudget());
            if (offer > 0) consumeEnergyInternal(Math.clamp(
                    eu.charge(stack, offer, outputTier(), false), 0L, offer));
        } else {
            var fe = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            if (fe != null) pushFe(fe);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state,
                                  BlockEntityEnergyConverterSC be) {
        if (level.isClientSide) return;
        be.refreshBudget();
        if (!be.isEffectivePowerOn()) { be.record(0, 0); return; }
        be.convert();
        for (Direction d : Direction.values()) {
            if (be.feStored <= 0 || be.feOut >= be.feBudget()) break;
            if (!be.allowsFe(d, MODE_OUT) || !level.hasChunkAt(pos.relative(d))) continue;
            var target = level.getCapability(Capabilities.EnergyStorage.BLOCK,
                    pos.relative(d), d.getOpposite());
            if (target != null) be.pushFe(target);
        }
        be.chargeItem();
    }

    @Override
    public void dropLooseWorkingInventory(Level level, BlockPos pos) {
        dropLooseWorkingInventory();
    }

    public void dropLooseWorkingInventory() {
        if (level == null || level.isClientSide) return;
        ItemStack stack = chargeInventory.extractItem(0, Integer.MAX_VALUE, false);
        if (!stack.isEmpty()) Containers.dropItemStack(level, worldPosition.getX() + 0.5,
                worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, stack);
    }

    private void writeConverter(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putIntArray("SideModes", sideModes);
        tag.putIntArray("SideBuffers", sideBuffers);
        tag.putInt("ConversionDir", conversionDir);
        tag.putLong("FE", feStored);
        tag.put("Modules", moduleInventory.serializeNBT(registries));
    }

    private void readConverter(CompoundTag tag, HolderLookup.Provider registries) {
        int[] modes = tag.getIntArray("SideModes"), buffers = tag.getIntArray("SideBuffers");
        for (int i = 0; i < 6; i++) {
            sideModes[i] = modes.length == 6 ? Math.clamp(modes[i], 0, 2) : MODE_IN;
            sideBuffers[i] = buffers.length == 6 ? Math.clamp(buffers[i], 0, 2) : BUF_AUTO;
        }
        conversionDir = Math.clamp(tag.getInt("ConversionDir"), 0, 2);
        if (tag.contains("Modules")) moduleInventory.deserializeNBT(registries, tag.getCompound("Modules"));
        feStored = Math.clamp(tag.getLong("FE"), 0L, getMaxFeStored());
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeConverter(tag, registries);
        tag.put("Charge", chargeInventory.serializeNBT(registries));
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        restoring = true;
        try {
            readConverter(tag, registries);
            super.loadAdditional(tag, registries);
            if (tag.contains("Charge")) chargeInventory.deserializeNBT(registries, tag.getCompound("Charge"));
        } finally { restoring = false; }
    }

    @Override protected void writeSavedExtra(CompoundTag tag) {
        if (level != null) writeConverter(tag, level.registryAccess());
    }

    @Override protected void readSavedExtra(CompoundTag tag) {
        if (level != null) readConverter(tag, level.registryAccess());
    }

    @Override public void saveToItemStack(ItemStack stack) {
        super.saveToItemStack(stack);
        var key = SCDataComponents.SAVED_MACHINE.get();
        var data = stack.get(key);
        if (data != null) stack.set(key, SCDataComponents.SavedMachineData.of(
                powerOn, redstoneMode, energyStored, data.copyUpgrades(0),
                data.copyTank1(), data.copyTank2(), data.copyExtraTag()));
    }

    @Override public void applyPlacedFromItem(ItemStack stack) {
        var data = stack.get(SCDataComponents.SAVED_MACHINE.get());
        restoring = true;
        try { super.applyPlacedFromItem(stack); }
        finally { restoring = false; }
        powerOn = data == null || data.powerOn();
        onUpgradesChanged();
    }
}
