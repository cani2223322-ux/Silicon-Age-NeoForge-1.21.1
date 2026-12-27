package com.sc.blockentity;

import com.sc.block.BlockPipeSC;
import com.sc.fluid.CorrosiveFluids;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.ConduitMode;
import com.sc.logistics.IPipeNodeSC;
import com.sc.logistics.LogisticsRouterSC;
import com.sc.logistics.PipeType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;

public class BlockEntityPipeSC extends BlockEntityBaseSC implements IPipeNodeSC {

    private static final Direction[] DIRECTIONS = Direction.values();

    private final ConduitMode[] modes = new ConduitMode[6];
    private final PipeType pipeType;
    private final FluidTank bufferTank;

    private int corrosionTicks;
    private boolean corrodedThisTick;
    private int rrCounter;
    private int idleCooldown;

    public BlockEntityPipeSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(type, pos, state);

        Arrays.fill(modes, ConduitMode.NORMAL);

        pipeType = getBlockState().getBlock() instanceof BlockPipeSC b
                ? b.getPipeType()
                : PipeType.COPPER;

        bufferTank = new FluidTank(pipeType.throughput()) {
            @Override
            protected void onContentsChanged() {
                setChanged();
            }

            @Override
            public int fill(FluidStack resource, FluidAction action) {
                int filled = super.fill(resource, action);

                if (action.execute() && filled > 0) {
                    notifyFluidPassed(resource);
                }

                return filled;
            }
        };
    }

    @Override
    public PipeType getPipeType() {
        return pipeType;
    }

    @Override
    public ConduitMode getPipeMode(Direction side) {
        return modes[side.ordinal()];
    }

    public void setPipeMode(Direction side, ConduitMode mode) {
        Objects.requireNonNull(mode);

        if (getPipeMode(side) == mode) {
            return;
        }

        modes[side.ordinal()] = mode;

        if (level instanceof ServerLevel sl) {
            sl.invalidateCapabilities(worldPosition);
            BlockPipeSC.refreshConnections(sl, worldPosition);
            sl.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }

        markDirtyAndSync();
    }

    public ConduitMode cyclePipeMode(Direction side, boolean hasBlockTarget) {
        ConduitMode next = getPipeMode(side).next(ConduitKind.PIPE, hasBlockTarget);
        setPipeMode(side, next);
        return next;
    }

    private final IFluidHandler capabilityHandler = new IFluidHandler() {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? bufferTank.getFluid().copy() : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? bufferTank.getCapacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && bufferTank.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return bufferTank.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return bufferTank.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return bufferTank.drain(maxDrain, action);
        }
    };

    @Nullable
    public IFluidHandler getFluidCapability(@Nullable Direction side) {
        if (side != null && !getPipeMode(side).isConnected()) {
            return null;
        }

        return capabilityHandler;
    }

    public FluidTank getInternalBufferTank() {
        return bufferTank;
    }

    public int getCorrosionTicks() {
        return corrosionTicks;
    }

    public void setCorrosionTicksForTest(int ticks) {
        corrosionTicks = pipeType.isChemicallyResistant()
                ? 0
                : Math.max(0, ticks);
        setChanged();
    }

    @Override
    public void notifyFluidPassed(FluidStack fluid) {
        if (!pipeType.isChemicallyResistant()
                && !fluid.isEmpty()
                && CorrosiveFluids.isCorrosive(fluid.getFluid())) {
            corrodedThisTick = true;
        }
    }

    public static void serverTick(
            Level level,
            BlockPos pos,
            BlockState state,
            BlockEntityPipeSC be
    ) {
        if (!(level instanceof ServerLevel sl) || be.isRemoved()) {
            return;
        }

        if (!be.bufferTank.isEmpty()) {
            be.notifyFluidPassed(be.bufferTank.getFluid());
            be.idleCooldown = 0;
        }

        if (be.idleCooldown > 0) {
            be.idleCooldown--;
        } else {
            int initialBudget = be.pipeType.throughput();
            int budget = initialBudget;

            for (Direction dir : DIRECTIONS) {
                if (budget <= 0) {
                    break;
                }
                if (be.getPipeMode(dir).extracts(ConduitKind.PIPE)) {
                    budget -= LogisticsRouterSC.routeFluidFrom(
                            sl, pos, be, dir,
                            budget, null, be.rrCounter++
                    );
                }
            }

            if (budget > 0 && !be.bufferTank.isEmpty()) {
                be.notifyFluidPassed(be.bufferTank.getFluid());

                budget -= LogisticsRouterSC.pushInternalFluid(
                        sl, pos, be, be.bufferTank,
                        budget, be.rrCounter++
                );
            }

            if (budget == initialBudget && be.bufferTank.isEmpty()) {
                be.idleCooldown = 4;
            }
        }

        boolean exposed = be.corrodedThisTick;
        be.corrodedThisTick = false;

        if (be.pipeType.isChemicallyResistant() || !exposed) {
            return;
        }

        be.corrosionTicks++;
        be.setChanged();

        if (be.corrosionTicks >= PipeType.CORROSION_TICKS
                && sl.getBlockEntity(pos) == be
                && sl.destroyBlock(pos, false)) {
            sl.playSound(
                    null, pos, SoundEvents.FIRE_EXTINGUISH,
                    SoundSource.BLOCKS, 0.8F, 1.0F
            );
        }
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);

        for (Direction dir : DIRECTIONS) {
            tag.putString("Mode_" + dir.getName(), getPipeMode(dir).name());
        }

        tag.putInt("CorrosionTicks", corrosionTicks);
        tag.put("BufferTank", bufferTank.writeToNBT(
                registries, new CompoundTag()
        ));
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);

        Arrays.fill(modes, ConduitMode.NORMAL);

        for (Direction dir : DIRECTIONS) {
            String name = tag.getString("Mode_" + dir.getName());

            for (ConduitMode mode : ConduitMode.values()) {
                if (mode.name().equals(name)) {
                    modes[dir.ordinal()] = mode;
                    break;
                }
            }
        }

        corrosionTicks = pipeType.isChemicallyResistant()
                ? 0
                : Math.max(0, tag.getInt("CorrosionTicks"));

        corrodedThisTick = false;

        if (tag.contains("BufferTank")) {
            bufferTank.readFromNBT(registries, tag.getCompound("BufferTank"));
        } else {
            bufferTank.setFluid(FluidStack.EMPTY);
        }
    }
}
