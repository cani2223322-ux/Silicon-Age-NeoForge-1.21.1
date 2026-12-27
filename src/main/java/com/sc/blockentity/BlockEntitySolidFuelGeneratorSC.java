package com.sc.blockentity;

import com.sc.energy.Tier;
import com.sc.machine.UpgradeType;
import com.sc.registry.SCSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public class BlockEntitySolidFuelGeneratorSC extends BlockEntityEnergyBase {

    public static final int BASE_EU_PER_TICK = 16;
    public static final int UPGRADE_SLOT_COUNT = 4;
    public static final int BURN_DIVISOR = 4;

    private final ItemStackHandler fuelInventory = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && getFuelTicks(stack) > 0;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private double burnTicksRemaining;
    private int burnTicksTotal;
    private int burningFuelKind = -1;
    private long lastOutputEu;

    public BlockEntitySolidFuelGeneratorSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(type, pos, state, Tier.LV, UPGRADE_SLOT_COUNT);
    }

    public static int getFuelTicks(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }

        int burn = stack.getBurnTime(RecipeType.SMELTING);

        return burn > 0 ? Math.max(1, burn / BURN_DIVISOR) : 0;
    }

    public ItemStackHandler getFuelInventory() {
        return fuelInventory;
    }

    public int getBurnTicksRemainingInt() {
        return (int) Math.ceil(burnTicksRemaining);
    }

    public static int classifyFuelKind(ItemStack stack) {
        if (stack.isEmpty()) {
            return -1;
        }
        if (stack.is(net.minecraft.world.item.Items.COAL)
                || stack.is(net.minecraft.world.item.Items.CHARCOAL)
                || stack.is(net.minecraft.world.item.Items.COAL_BLOCK)) {
            return 0;
        }
        if (stack.is(net.minecraft.tags.ItemTags.PLANKS)
                || stack.is(net.minecraft.tags.ItemTags.LOGS)
                || stack.is(net.minecraft.world.item.Items.STICK)) {
            return 1;
        }
        if (stack.is(net.minecraft.world.item.Items.BLAZE_ROD)) {
            return 2;
        }
        if (stack.is(net.minecraft.world.item.Items.LAVA_BUCKET)) {
            return 3;
        }
        return -1;
    }

    public int getBurningFuelKind() {
        return burnTicksRemaining > 0.0D ? burningFuelKind : -1;
    }

    public int getBurnTicksTotal() {
        return burnTicksTotal;
    }

    public long getLastOutputEu() {
        return lastOutputEu;
    }

    @Override
    public boolean canAcceptUpgrade(UpgradeType type) {
        return type.forGenerators();
    }

    @Override
    public boolean isEnergySource(@Nullable Direction side) {
        return true;
    }

    @Override
    public boolean isEnergySink(@Nullable Direction side) {
        return false;
    }

    @Override
    protected int packetsPerTick() {
        int voltage = outputTier().getVoltage();

        return Math.max(
                1,
                (int) ((effectiveOutputEuPerTick() + voltage - 1L) / voltage)
        );
    }

    public long effectiveOutputEuPerTick() {
        return Math.max(
                1L,
                Math.round(
                        BASE_EU_PER_TICK
                                * UpgradeType.generatorOutputMultiplier(
                                        upgradeCount(UpgradeType.OVERDRIVE),
                                        upgradeCount(UpgradeType.ECONOMIZER)
                                )
                )
        );
    }

    public double fuelConsumptionPerTick() {
        return UpgradeType.generatorFuelMultiplier(
                upgradeCount(UpgradeType.OVERDRIVE),
                upgradeCount(UpgradeType.ECONOMIZER)
        );
    }

    private void tryIgniteFuel() {
        ItemStack fuel = fuelInventory.getStackInSlot(0);
        int fuelTicks = getFuelTicks(fuel);

        if (fuelTicks <= 0) {
            return;
        }

        boolean hasRemainder = fuel.hasCraftingRemainingItem();

        // A single fuel slot must also accommodate the empty container.
        if (hasRemainder && fuel.getCount() != 1) {
            return;
        }

        ItemStack remainder = hasRemainder
                ? fuel.getCraftingRemainingItem().copy()
                : ItemStack.EMPTY;

        ItemStack consumed = fuelInventory.extractItem(0, 1, false);

        if (consumed.isEmpty()) {
            return;
        }

        if (!remainder.isEmpty()) {
            fuelInventory.setStackInSlot(0, remainder);
        }

        burnTicksTotal = fuelTicks;
        burnTicksRemaining = fuelTicks;
        burningFuelKind = classifyFuelKind(consumed);
        setChanged();
    }

    public static void serverTick(
            Level level,
            BlockPos pos,
            BlockState state,
            BlockEntitySolidFuelGeneratorSC be
    ) {
        if (level.isClientSide) {
            return;
        }

        be.lastOutputEu = 0L;

        if (be.isEffectivePowerOn()) {
            if (be.burnTicksRemaining <= 0.0D
                    && be.energyStored < be.getMaxEnergyStored()) {
                be.tryIgniteFuel();
            }

            if (be.burnTicksRemaining > 0.0D) {
                be.burnTicksRemaining = Math.max(
                        0.0D,
                        be.burnTicksRemaining - be.fuelConsumptionPerTick()
                );

                long added = be.addEnergyInternal(be.effectiveOutputEuPerTick());
                be.lastOutputEu = added;

                if (level instanceof ServerLevel sl) {
                    SCSounds.playLoop(
                            sl,
                            pos,
                            SCSounds.GEN_FIRE,
                            SoundSource.BLOCKS,
                            0.45F,
                            1.0F
                    );
                }

                if (be.burnTicksRemaining <= 0.0D) {
                    be.burnTicksTotal = 0;
                    be.burningFuelKind = -1;
                }

                be.setChanged();
            }
        }

        boolean lit = be.isEffectivePowerOn()
                && be.burnTicksRemaining > 0.0D;

        if (lit != state.getValue(BlockStateProperties.LIT)) {
            level.setBlock(
                    pos,
                    state.setValue(BlockStateProperties.LIT, lit),
                    Block.UPDATE_ALL
            );
        }
    }

    @Override
    public void dropLooseWorkingInventory(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }

        ItemStack fuel = fuelInventory.getStackInSlot(0);

        if (fuel.isEmpty()) {
            return;
        }

        // Clear ownership before spawning drops to prevent duplicate drops.
        fuelInventory.setStackInSlot(0, ItemStack.EMPTY);

        Containers.dropItemStack(
                level,
                pos.getX(),
                pos.getY(),
                pos.getZ(),
                fuel
        );

        setChanged();
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);

        tag.put("Fuel", fuelInventory.serializeNBT(registries));
        tag.putDouble("BurnRemaining", burnTicksRemaining);
        tag.putInt("BurnTotal", burnTicksTotal);
        tag.putInt("BurnFuelKind", burningFuelKind);
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);

        if (tag.contains("Fuel")) {
            BlockEntityEnergyBase.deserializeFixedInventory(
                    fuelInventory,
                    registries,
                    tag.getCompound("Fuel")
            );
        } else {
            fuelInventory.setStackInSlot(0, ItemStack.EMPTY);
        }

        burnTicksTotal = Math.max(0, tag.getInt("BurnTotal"));
        burningFuelKind = tag.contains("BurnFuelKind") ? tag.getInt("BurnFuelKind") : -1;

        double remaining = tag.getDouble("BurnRemaining");

        burnTicksRemaining = Double.isFinite(remaining)
                ? Math.clamp(remaining, 0.0D, (double) burnTicksTotal)
                : 0.0D;

        if (burnTicksRemaining <= 0.0D) {
            burnTicksTotal = 0;
            burningFuelKind = -1;
        }

        lastOutputEu = 0L;
    }
}
