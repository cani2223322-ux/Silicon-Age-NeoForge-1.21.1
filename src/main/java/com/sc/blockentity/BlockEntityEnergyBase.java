package com.sc.blockentity;

import com.sc.component.SCDataComponents;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.ExplosionLogic;
import com.sc.energy.IEnergyHandlerSC;
import com.sc.energy.Tier;
import com.sc.item.ItemUpgradeSC;
import com.sc.machine.UpgradeType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public abstract class BlockEntityEnergyBase extends BlockEntityBaseSC
        implements IEnergyHandlerSC {

    protected Tier baseTier;
    protected long energyStored;
    protected boolean powerOn = false;
    protected int redstoneMode = 0;
    protected final ItemStackHandler upgradeInventory;

    private boolean registeredInEnergyNet;
    private boolean loadingState;
    private long empJamUntilTick;
    private int pendingEmpJamRem;

    protected BlockEntityEnergyBase(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state,
            Tier baseTier,
            int upgradeSlots
    ) {
        super(type, pos, state);

        this.baseTier = baseTier;

        this.upgradeInventory = new ItemStackHandler(upgradeSlots) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                UpgradeType t = ItemUpgradeSC.typeOf(stack);
                return t != null && canAcceptUpgrade(t);
            }

            @Override
            protected void onContentsChanged(int slot) {
                if (!loadingState) {
                    onUpgradesChanged();
                }
            }
        };
    }

    // -------------------------------------------------------------------------
    // EnergyNet lifecycle
    // -------------------------------------------------------------------------

    @Override
    public void onLoad() {
        super.onLoad();

        if (level != null && !level.isClientSide && !registeredInEnergyNet) {
            EnergyNetSC.instance().addNode(level, worldPosition);
            registeredInEnergyNet = true;
        }
        if (level != null && !level.isClientSide && pendingEmpJamRem > 0) {
            empJamUntilTick = level.getGameTime() + pendingEmpJamRem;
            pendingEmpJamRem = 0;
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide && registeredInEnergyNet) {
            EnergyNetSC.instance().removeNode(level, worldPosition);
            registeredInEnergyNet = false;
        }

        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (level != null && !level.isClientSide && registeredInEnergyNet) {
            EnergyNetSC.instance().removeNode(level, worldPosition);
            registeredInEnergyNet = false;
        }

        super.onChunkUnloaded();
    }

    // -------------------------------------------------------------------------
    // Tier and upgrades
    // -------------------------------------------------------------------------

    public Tier getBaseTier() {
        return baseTier;
    }

    @Override
    public Tier getTier() {
        return baseTier;
    }

    public ItemStackHandler getUpgradeInventory() {
        return upgradeInventory;
    }

    public boolean canAcceptUpgrade(UpgradeType type) {
        return type.forStandardMachines();
    }

    public int upgradeCount(UpgradeType type) {
        int sum = 0;

        for (int slot = 0; slot < upgradeInventory.getSlots(); slot++) {
            ItemStack stack = upgradeInventory.getStackInSlot(slot);

            if (ItemUpgradeSC.typeOf(stack) == type) {
                sum += stack.getCount();
            }
        }

        return type.effectiveCount(sum);
    }

    protected void onUpgradesChanged() {
        if (level != null) {
            level.invalidateCapabilities(worldPosition);

            if (!level.isClientSide) {
                EnergyNetSC.instance().invalidate(level);
            }
        }

        markDirtyAndSync();
    }

    @Override
    public boolean acceptsAnyVoltage() {
        return upgradeCount(UpgradeType.UNIVERSAL_TRANSFORMER) > 0;
    }

    @Override
    public Tier inputTier() {
        return acceptsAnyVoltage()
                ? Tier.max()
                : Tier.byOrdinal(
                        baseTier.ordinal() + upgradeCount(UpgradeType.TRANSFORMER)
                );
    }

    @Override
    public Tier outputTier() {
        return baseTier.raisedOutput(upgradeCount(UpgradeType.TRANSFORMER));
    }

    // -------------------------------------------------------------------------
    // Energy storage
    // -------------------------------------------------------------------------

    protected long baseEnergyBuffer() {
        return baseTier.getBuffer();
    }

    protected long minimumWorkingBuffer() {
        return 0L;
    }

    protected int packetsPerTick() {
        return 1;
    }

    @Override
    public long getMaxEnergyStored() {
        return Math.max(
                baseEnergyBuffer()
                        + UpgradeType.storageBonus(
                                upgradeCount(UpgradeType.ENERGY_STORAGE)
                        ),
                minimumWorkingBuffer()
        );
    }

    @Override
    public long getEnergyStored() {
        return energyStored;
    }

    public void setEnergyStoredDirect(long value) {
        this.energyStored = Math.max(0L, value);
        setChanged();
    }

    protected long addEnergyInternal(long amount) {
        long space = Math.max(0L, getMaxEnergyStored() - energyStored);
        long added = Math.min(space, Math.max(0L, amount));

        if (added > 0L) {
            energyStored += added;
            setChanged();
        }

        return added;
    }

    protected long consumeEnergyInternal(long amount) {
        long removed = Math.min(energyStored, Math.max(0L, amount));

        if (removed > 0L) {
            energyStored -= removed;
            setChanged();
        }

        return removed;
    }

    // -------------------------------------------------------------------------
    // Power and redstone
    // -------------------------------------------------------------------------

    public boolean isPowerOn() {
        return powerOn;
    }

    public void setPowerOn(boolean on) {
        if (powerOn == on) {
            return;
        }

        powerOn = on;
        EnergyNetSC.instance().invalidate(level);
        markDirtyAndSync();
    }

    public int getRedstoneMode() {
        return redstoneMode;
    }

    public void setRedstoneMode(int mode) {
        int clamped = Math.clamp(mode, 0, 2);

        if (redstoneMode == clamped) {
            return;
        }

        redstoneMode = clamped;
        EnergyNetSC.instance().invalidate(level);
        markDirtyAndSync();
    }

    public boolean redstoneAllows() {
        if (redstoneMode == 0 || level == null) {
            return true;
        }

        return redstoneMode == 1
                ? level.hasNeighborSignal(worldPosition)
                : !level.hasNeighborSignal(worldPosition);
    }

    public void applyEmpJam(int ticks) {
        if (ticks <= 0 || level == null) {
            return;
        }
        long until = level.getGameTime() + ticks;
        if (until > empJamUntilTick) {
            empJamUntilTick = until;
            markDirtyAndSync();
        }
    }

    public boolean isEmpJammed() {
        return level != null && empJamUntilTick > 0L && level.getGameTime() < empJamUntilTick;
    }

    public int getEmpJamTicksRemaining() {
        if (level == null || empJamUntilTick <= 0L) {
            return 0;
        }
        return (int) Math.max(0L, empJamUntilTick - level.getGameTime());
    }

    public boolean isEffectivePowerOn() {
        return powerOn && redstoneAllows() && !isEmpJammed();
    }

    @Nullable
    public Tier strongestAdjacentLineTier() {
        return level == null
                ? null
                : EnergyNetSC.instance().strongestAdjacentLineTier(
                        level, worldPosition
                );
    }

    public boolean isLineTooStrong() {
        if (!isEnergySink(null) || acceptsAnyVoltage()) {
            return false;
        }

        Tier line = strongestAdjacentLineTier();
        return line != null && inputTier().excessTiersOf(line) > 0;
    }

    // -------------------------------------------------------------------------
    // Native EU capability
    // -------------------------------------------------------------------------

    @Override
    public boolean canConnectEnergy(@Nullable Direction side) {
        return true;
    }

    @Override
    public long demandedEnergy() {
        if (!isEffectivePowerOn() || !isEnergySink(null)) {
            return 0L;
        }

        return Math.max(0L, getMaxEnergyStored() - energyStored);
    }

    @Override
    public long offerableEnergy() {
        if (!isEffectivePowerOn() || !isEnergySource(null)) {
            return 0L;
        }

        long maxOut = (long) outputTier().getVoltage()
                * Math.max(1, packetsPerTick());

        return Math.min(energyStored, maxOut);
    }

    @Override
    public long extractEnergy(long maxAmount, boolean simulate) {
        if (!isEffectivePowerOn() || !isEnergySource(null) || maxAmount <= 0L) {
            return 0L;
        }

        long extracted = Math.min(offerableEnergy(), maxAmount);

        if (!simulate && extracted > 0L) {
            energyStored -= extracted;
            setChanged();
        }

        return extracted;
    }

    @Override
    public long receiveEnergy(
            @Nullable Direction from,
            int voltage,
            long amount,
            boolean simulate
    ) {
        // Disabled machines must reject packets before voltage validation.
        if (!isEffectivePowerOn()) {
            return 0L;
        }

        if (amount <= 0L || voltage <= 0
                || !canConnectEnergy(from) || !isEnergySink(from)) {
            return 0L;
        }

        Tier packetTier = Tier.ofCapacity(voltage);

        if (packetTier == null) {
            return 0L;
        }

        if (!acceptsAnyVoltage() && inputTier().excessTiersOf(packetTier) > 0) {
            if (simulate) {
                return 0L;
            }

            onOvervoltage(packetTier);

            if (level instanceof ServerLevel sl) {
                boolean exploded = ExplosionLogic.checkOvervoltageAndExplode(
                        sl,
                        worldPosition,
                        this,
                        inputTier(),
                        false,
                        packetTier
                );

                EnergyNetSC.instance().invalidate(sl);
                return exploded && isRemoved() ? amount : 0L;
            }

            return 0L;
        }

        long space = Math.max(0L, getMaxEnergyStored() - energyStored);
        long accepted = Math.min(space, amount);

        if (!simulate && accepted > 0L) {
            energyStored += accepted;
            setChanged();
        }

        return accepted;
    }

    // -------------------------------------------------------------------------
    // Saved machine extension hooks
    // -------------------------------------------------------------------------

    protected FluidStack exportSavedTank1() {
        return FluidStack.EMPTY;
    }

    protected FluidStack exportSavedTank2() {
        return FluidStack.EMPTY;
    }

    protected void importSavedTanks(FluidStack tank1, FluidStack tank2) {
    }

    protected void writeSavedExtra(CompoundTag tag) {
    }

    protected void readSavedExtra(CompoundTag tag) {
    }

    // -------------------------------------------------------------------------
    // World persistence and client synchronization
    // -------------------------------------------------------------------------

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);

        tag.putInt("BaseTier", baseTier.ordinal());
        tag.put("Upgrades", upgradeInventory.serializeNBT(registries));
        tag.putLong("Energy", energyStored);
        tag.putBoolean("PowerOn", powerOn);
        tag.putInt("RedstoneMode", redstoneMode);
        int jamRem = getEmpJamTicksRemaining();
        if (jamRem > 0) {
            tag.putInt("EmpJamRem", jamRem);
        }
    }

    public static void deserializeFixedInventory(
            ItemStackHandler handler,
            HolderLookup.Provider registries,
            CompoundTag tag
    ) {
        CompoundTag copy = tag.copy();
        copy.putInt("Size", handler.getSlots());
        handler.deserializeNBT(registries, copy);
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        loadingState = true;

        try {
            super.loadAdditional(tag, registries);

            if (tag.contains("BaseTier")) {
                baseTier = Tier.byOrdinal(tag.getInt("BaseTier"));
            }

            // Restore capacity-affecting upgrades before stored energy.
            if (tag.contains("Upgrades")) {
                deserializeFixedInventory(
                        upgradeInventory,
                        registries,
                        tag.getCompound("Upgrades")
                );
            } else {
                for (int slot = 0; slot < upgradeInventory.getSlots(); slot++) {
                    upgradeInventory.setStackInSlot(slot, ItemStack.EMPTY);
                }
            }

            energyStored = Math.clamp(
                    tag.getLong("Energy"),
                    0L,
                    getMaxEnergyStored()
            );

            redstoneMode = Math.clamp(tag.getInt("RedstoneMode"), 0, 2);

            // Chunk reloads and server restarts preserve the saved power state; fresh BEs start OFF.
            powerOn = tag.contains("PowerOn") && tag.getBoolean("PowerOn");
            int jamRem = Math.max(0, tag.getInt("EmpJamRem"));
            if (jamRem > 0) {
                if (level != null) {
                    empJamUntilTick = level.getGameTime() + jamRem;
                    pendingEmpJamRem = 0;
                } else {
                    pendingEmpJamRem = jamRem;
                }
            } else {
                empJamUntilTick = 0L;
                pendingEmpJamRem = 0;
            }
        } finally {
            loadingState = false;
        }
    }

    // -------------------------------------------------------------------------
    // Dismantling and placement
    // -------------------------------------------------------------------------

    @Override
    public void saveToItemStack(ItemStack stack) {
        super.saveToItemStack(stack);

        List<ItemStack> upgrades = new ArrayList<>(upgradeInventory.getSlots());
        boolean hasUpgrades = false;

        for (int slot = 0; slot < upgradeInventory.getSlots(); slot++) {
            ItemStack upgrade = upgradeInventory.getStackInSlot(slot);

            upgrades.add(upgrade.copy());

            if (!upgrade.isEmpty()) {
                hasUpgrades = true;
            }
        }

        FluidStack t1 = exportSavedTank1();
        FluidStack t2 = exportSavedTank2();

        CompoundTag extra = new CompoundTag();
        writeSavedExtra(extra);

        if (hasUpgrades
                || energyStored > 0L
                || redstoneMode != 0
                || !t1.isEmpty()
                || !t2.isEmpty()
                || !extra.isEmpty()) {
            stack.set(
                    SCDataComponents.SAVED_MACHINE.get(),
                    SCDataComponents.SavedMachineData.of(
                            false,
                            redstoneMode,
                            energyStored,
                            upgrades,
                            t1,
                            t2,
                            extra
                    )
            );
        }
    }

    @Override
    public void applyPlacedFromItem(ItemStack stack) {
        // Every newly placed machine starts disabled.
        this.powerOn = false;

        super.applyPlacedFromItem(stack);

        if (stack.has(SCDataComponents.SAVED_MACHINE.get())) {
            SCDataComponents.SavedMachineData data = stack.getOrDefault(
                    SCDataComponents.SAVED_MACHINE.get(),
                    SCDataComponents.SavedMachineData.EMPTY
            );

            loadingState = true;

            try {
                // Validate upgrades before restoring tank and EU capacities.
                List<ItemStack> upgrades = data.copyUpgrades(
                        upgradeInventory.getSlots()
                );

                for (int slot = 0; slot < upgradeInventory.getSlots(); slot++) {
                    ItemStack upg = upgrades.get(slot);

                    if (!upg.isEmpty() && upgradeInventory.isItemValid(slot, upg)) {
                        int count = Math.min(
                                upg.getCount(),
                                upgradeInventory.getSlotLimit(slot)
                        );

                        upgradeInventory.setStackInSlot(
                                slot,
                                upg.copyWithCount(count)
                        );
                    } else {
                        upgradeInventory.setStackInSlot(slot, ItemStack.EMPTY);
                    }
                }

                redstoneMode = data.redstoneMode();

                importSavedTanks(data.copyTank1(), data.copyTank2());
                readSavedExtra(data.copyExtraTag());

                energyStored = Math.clamp(data.energy(), 0L, getMaxEnergyStored());
            } finally {
                loadingState = false;
                this.powerOn = false;
            }

            // Includes capability invalidation and markDirtyAndSync().
            onUpgradesChanged();
        } else {
            this.powerOn = false;
            markDirtyAndSync();
        }
    }
}
