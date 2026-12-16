package com.sc.block;

import com.sc.energy.EnergyBankMathSC;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public class BlockEnergyBankPartSC extends Block
        implements EnergyBankMathSC.IEnergyBankBlock {

    private final int bankKind;
    private final boolean transparentGlass;

    public BlockEnergyBankPartSC(
            int bankKind,
            boolean transparentGlass,
            BlockBehaviour.Properties properties
    ) {
        super(properties);
        this.bankKind = bankKind;
        this.transparentGlass = transparentGlass;
    }

    @Override
    public int getBankKind() {
        return bankKind;
    }

    @Override
    public boolean skipRendering(
            BlockState state,
            BlockState adjacentState,
            Direction direction
    ) {
        return transparentGlass && adjacentState.is(this)
                || super.skipRendering(state, adjacentState, direction);
    }

    @Override
    public float getShadeBrightness(
            BlockState state,
            BlockGetter level,
            BlockPos pos
    ) {
        return transparentGlass
                ? 1.0F
                : super.getShadeBrightness(state, level, pos);
    }

    @Override
    public boolean propagatesSkylightDown(
            BlockState state,
            BlockGetter level,
            BlockPos pos
    ) {
        return transparentGlass
                || super.propagatesSkylightDown(state, level, pos);
    }

    @Override
    public void onPlace(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState oldState,
            boolean movedByPiston
    ) {
        super.onPlace(state, level, pos, oldState, movedByPiston);

        if (!level.isClientSide && !oldState.is(this)) {
            EnergyBankMathSC.notifyChanged(level, pos);
        }
    }

    @Override
    public void onRemove(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState newState,
            boolean movedByPiston
    ) {
        super.onRemove(state, level, pos, newState, movedByPiston);

        if (!level.isClientSide && !newState.is(this)) {
            EnergyBankMathSC.notifyChanged(level, pos);
        }
    }
}
