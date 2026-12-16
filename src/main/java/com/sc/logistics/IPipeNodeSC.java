package com.sc.logistics;

import net.minecraft.core.Direction;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

public interface IPipeNodeSC {

    @Nullable
    PipeType getPipeType();

    ConduitMode getPipeMode(Direction side);

    default boolean canPipeConnect(Direction side) {
        return getPipeType() != null && getPipeMode(side).isConnected();
    }

    default boolean allowsPipeFluid(Direction side, FluidStack fluid) {
        return true;
    }

    void notifyFluidPassed(FluidStack fluid);
}
