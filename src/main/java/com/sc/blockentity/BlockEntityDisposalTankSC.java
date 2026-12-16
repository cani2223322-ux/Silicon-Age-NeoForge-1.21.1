package com.sc.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

public class BlockEntityDisposalTankSC extends BlockEntityBaseSC {

    private long totalVoidedMb;

    private final IFluidHandler handler = new IFluidHandler() {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int index) {
            return FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int index) {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean isFluidValid(int index, FluidStack stack) {
            return true;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (resource.isEmpty()) {
                return 0;
            }

            int amount = resource.getAmount();

            if (action.execute()) {
                totalVoidedMb += Math.min(
                        (long) amount, Long.MAX_VALUE - totalVoidedMb
                );
                setChanged();
            }

            return amount;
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

    public BlockEntityDisposalTankSC(
            BlockEntityType<?> type, BlockPos pos, BlockState state
    ) {
        super(type, pos, state);
    }

    public IFluidHandler getFluidHandler() {
        return handler;
    }

    public long getTotalVoidedMb() {
        return totalVoidedMb;
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag, HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);
        tag.putLong("TotalVoidedMb", totalVoidedMb);
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag, HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);
        totalVoidedMb = Math.max(0L, tag.getLong("TotalVoidedMb"));
    }
}
