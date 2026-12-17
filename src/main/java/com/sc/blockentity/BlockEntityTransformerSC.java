package com.sc.blockentity;

import com.sc.block.BlockTransformerSC;
import com.sc.energy.Tier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class BlockEntityTransformerSC extends BlockEntityEnergyBase {

    private final Tier lowTier;
    private boolean restoredStepUp;

    public BlockEntityTransformerSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(
                type,
                pos,
                state,
                Tier.byOrdinal(resolveLowTier(state).ordinal() + 1),
                0
        );

        this.lowTier = resolveLowTier(state);
        this.powerOn = true;
    }

    private static Tier resolveLowTier(BlockState state) {
        return state.getBlock() instanceof BlockTransformerSC b
                ? b.getLowTier()
                : Tier.LV;
    }

    public Tier getLowTier() {
        return lowTier;
    }

    public Tier getHighTier() {
        return Tier.byOrdinal(lowTier.ordinal() + 1);
    }

    public Direction getFacing() {
        BlockState state = getBlockState();

        return state.hasProperty(BlockTransformerSC.FACING)
                ? state.getValue(BlockTransformerSC.FACING)
                : Direction.NORTH;
    }

    public boolean isStepUp() {
        BlockState state = getBlockState();

        return state.hasProperty(BlockTransformerSC.STEP_UP)
                && state.getValue(BlockTransformerSC.STEP_UP);
    }

    @Override
    public void applyPlacedFromItem(ItemStack stack) {
        restoredStepUp = false;

        super.applyPlacedFromItem(stack);

        this.powerOn = true;
        markDirtyAndSync();
    }

    @Override
    protected long baseEnergyBuffer() {
        return (long) getHighTier().getVoltage() * 8L;
    }

    @Override
    public Tier inputTier() {
        return isStepUp() ? getLowTier() : getHighTier();
    }

    @Override
    public Tier outputTier() {
        return isStepUp() ? getHighTier() : getLowTier();
    }

    @Override
    protected int packetsPerTick() {
        return isStepUp() ? 1 : 4;
    }

    @Override
    public boolean isEnergySink(@Nullable Direction side) {
        if (side == null) {
            return true;
        }

        return isStepUp()
                ? side != getFacing()
                : side == getFacing();
    }

    @Override
    public boolean isEnergySource(@Nullable Direction side) {
        if (side == null) {
            return true;
        }

        return isStepUp()
                ? side == getFacing()
                : side != getFacing();
    }

    @Override
    protected void writeSavedExtra(CompoundTag tag) {
        super.writeSavedExtra(tag);
        tag.putBoolean("StepUp", isStepUp());
    }

    @Override
    protected void readSavedExtra(CompoundTag tag) {
        super.readSavedExtra(tag);
        restoredStepUp = tag.getBoolean("StepUp");
    }

    /**
     * Consumes the temporary placement value.
     * The block state remains the authoritative source of the mode.
     */
    public boolean consumeRestoredStepUp() {
        boolean result = restoredStepUp;
        restoredStepUp = false;
        return result;
    }
}
