package com.sc.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class BlockEntityWaterIntakeSC extends BlockEntityBaseSC {

    private static final int RATE_MB = 50;
    private static final int CAPACITY_MB = 1_000;
    private static final int PUSH_MB = 100;

    private final FluidTank tank = new FluidTank(
            CAPACITY_MB, stack -> stack.is(Fluids.WATER)
    ) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };

    private final IFluidHandler handler = new IFluidHandler() {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int index) {
            return tank.getFluid().copy();
        }

        @Override
        public int getTankCapacity(int index) {
            return CAPACITY_MB;
        }

        @Override
        public boolean isFluidValid(int index, FluidStack stack) {
            return stack.is(Fluids.WATER);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return tank.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return tank.drain(maxDrain, action);
        }
    };

    public BlockEntityWaterIntakeSC(
            BlockEntityType<?> type, BlockPos pos, BlockState state
    ) {
        super(type, pos, state);
    }

    public IFluidHandler getFluidHandler() {
        return handler;
    }

    public static void serverTick(
            Level level, BlockPos pos, BlockState state,
            BlockEntityWaterIntakeSC be
    ) {
        if (level.isClientSide) {
            return;
        }

        int sources = 0;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos neighbor = pos.relative(direction);
            if (!level.hasChunkAt(neighbor)) {
                continue;
            }

            FluidState fluid = level.getFluidState(neighbor);
            if (fluid.is(Fluids.WATER) && fluid.isSource() && ++sources >= 2) {
                break;
            }
        }

        if (sources < 2) {
            return;
        }

        be.tank.fill(new FluidStack(Fluids.WATER, RATE_MB), FluidAction.EXECUTE);

        int remaining = PUSH_MB;
        for (Direction direction : Direction.values()) {
            if (remaining <= 0 || be.tank.isEmpty()) {
                break;
            }

            BlockPos neighbor = pos.relative(direction);
            if (!level.hasChunkAt(neighbor)
                    || level.getBlockEntity(neighbor) instanceof BlockEntityWaterIntakeSC) {
                continue;
            }

            IFluidHandler target = level.getCapability(
                    Capabilities.FluidHandler.BLOCK,
                    neighbor,
                    direction.getOpposite()
            );

            if (target == null || target == be.handler) {
                continue;
            }

            FluidStack available = be.tank.drain(remaining, FluidAction.SIMULATE);
            int accepted = Math.min(
                    available.getAmount(),
                    target.fill(available, FluidAction.SIMULATE)
            );

            if (accepted <= 0) {
                continue;
            }

            FluidStack drained = be.tank.drain(accepted, FluidAction.EXECUTE);
            if (drained.isEmpty()) {
                continue;
            }

            int filled = Math.clamp(
                    target.fill(drained.copy(), FluidAction.EXECUTE),
                    0, drained.getAmount()
            );

            if (filled < drained.getAmount()) {
                be.tank.fill(
                        drained.copyWithAmount(drained.getAmount() - filled),
                        FluidAction.EXECUTE
                );
            }

            remaining -= filled;
        }
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag, HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);
        tag.putInt("WaterMb", tank.getFluidAmount());
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag, HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);
        int amount = Math.clamp(tag.getInt("WaterMb"), 0, CAPACITY_MB);
        tank.setFluid(amount == 0
                ? FluidStack.EMPTY
                : new FluidStack(Fluids.WATER, amount));
    }
}
