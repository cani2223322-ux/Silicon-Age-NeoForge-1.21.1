package com.sc.blockentity;

import com.sc.block.BlockTankSC;
import com.sc.component.SCDataComponents;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class BlockEntityTankSC extends BlockEntityBaseSC {

    private static final int OUTPUT_MB_PER_TICK = 1_000;

    private final FluidTank tank;
    private boolean autoOutput;
    private int lastSyncedAmount = -1;
    private net.minecraft.world.level.material.Fluid lastSyncedFluid = net.minecraft.world.level.material.Fluids.EMPTY;
    private long lastSyncTick = Long.MIN_VALUE;
    private int lastComparator = -1;

    public BlockEntityTankSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(type, pos, state);

        int capacity = state.getBlock() instanceof BlockTankSC block
                ? block.getTankTier().capacityMb()
                : BlockTankSC.TankTier.STEEL.capacityMb();

        this.tank = new FluidTank(capacity) {
            @Override
            protected void onContentsChanged() {
                setChanged();
                int amt = getFluidAmount();
                var fl = getFluid().getFluid();
                long now = level != null ? level.getGameTime() : 0L;
                int thresh = Math.max(100, getCapacity() / 64);
                boolean typeOrEmptyChanged = fl != lastSyncedFluid || (amt == 0) != (lastSyncedAmount == 0) || lastSyncedAmount < 0;
                boolean bigDelta = Math.abs(amt - lastSyncedAmount) >= thresh && (now - lastSyncTick) >= 4L;
                if (typeOrEmptyChanged || bigDelta) {
                    lastSyncedAmount = amt;
                    lastSyncedFluid = fl;
                    lastSyncTick = now;
                    markDirtyAndSync();
                }

                if (level != null) {
                    int comp = comparatorLevel();
                    if (comp != lastComparator) {
                        lastComparator = comp;
                        level.updateNeighbourForOutputSignal(
                                worldPosition,
                                getBlockState().getBlock()
                        );
                    }
                }
            }
        };
    }

    public FluidTank getTank() {
        return tank;
    }

    public boolean isAutoOutput() {
        return autoOutput;
    }

    public void setAutoOutput(boolean on) {
        if (autoOutput == on) {
            return;
        }

        autoOutput = on;
        markDirtyAndSync();
    }

    public int comparatorLevel() {
        if (tank.isEmpty()) {
            return 0;
        }

        return 1 + (int) (
                (long) tank.getFluidAmount() * 14L
                        / Math.max(1, tank.getCapacity())
        );
    }

    public static void serverTick(
            Level level,
            BlockPos pos,
            BlockState state,
            BlockEntityTankSC be
    ) {
        if (level.isClientSide || !be.autoOutput || be.tank.isEmpty()) {
            return;
        }

        BlockPos belowPos = pos.below();

        if (!level.hasChunkAt(belowPos)) {
            return;
        }

        IFluidHandler below = level.getCapability(
                Capabilities.FluidHandler.BLOCK,
                belowPos,
                Direction.UP
        );

        if (below == null || below == be.tank) {
            return;
        }

        FluidStack available = be.tank.drain(
                OUTPUT_MB_PER_TICK,
                FluidAction.SIMULATE
        );

        if (available.isEmpty()) {
            return;
        }

        int acceptedSim = below.fill(available, FluidAction.SIMULATE);
        if (acceptedSim <= 0) {
            return;
        }

        FluidStack drained = be.tank.drain(acceptedSim, FluidAction.EXECUTE);
        if (drained.isEmpty()) {
            return;
        }

        int filled = below.fill(drained.copy(), FluidAction.EXECUTE);
        if (filled < drained.getAmount()) {
            be.tank.fill(
                    drained.copyWithAmount(drained.getAmount() - filled),
                    FluidAction.EXECUTE
            );
        }
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);

        tag.putBoolean("AutoOutput", autoOutput);
        tag.put("Tank", tank.writeToNBT(registries, new CompoundTag()));
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);

        autoOutput = tag.getBoolean("AutoOutput");
        tank.readFromNBT(registries, tag.getCompound("Tank"));

        if (tank.getFluidAmount() > tank.getCapacity()) {
            tank.getFluid().setAmount(tank.getCapacity());
        }
    }

    @Override
    public void saveToItemStack(ItemStack stack) {
        super.saveToItemStack(stack);

        CompoundTag extra = new CompoundTag();

        if (autoOutput) {
            extra.putBoolean("AutoOutput", true);
        }

        stack.set(
                SCDataComponents.SAVED_MACHINE.get(),
                SCDataComponents.SavedMachineData.of(
                        false,
                        0,
                        0L,
                        List.of(),
                        tank.getFluid(),
                        FluidStack.EMPTY,
                        extra
                )
        );
    }

    @Override
    public void applyPlacedFromItem(ItemStack stack) {
        super.applyPlacedFromItem(stack);

        SCDataComponents.SavedMachineData data = stack.getOrDefault(
                SCDataComponents.SAVED_MACHINE.get(),
                SCDataComponents.SavedMachineData.EMPTY
        );

        autoOutput = data.copyExtraTag().getBoolean("AutoOutput");

        FluidStack restored = data.copyTank1();

        if (!restored.isEmpty()) {
            restored.setAmount(Math.min(
                    restored.getAmount(),
                    tank.getCapacity()
            ));
        }

        tank.setFluid(restored);
        markDirtyAndSync();
        if (level != null && !level.isClientSide) {
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }
}
