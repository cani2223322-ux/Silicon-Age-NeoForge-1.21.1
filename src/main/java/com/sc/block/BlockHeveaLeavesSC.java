package com.sc.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public class BlockHeveaLeavesSC extends LeavesBlock {

    public static final MapCodec<BlockHeveaLeavesSC> CODEC =
            simpleCodec(BlockHeveaLeavesSC::new);

    public BlockHeveaLeavesSC(BlockBehaviour.Properties properties) {
        super(properties.randomTicks().noOcclusion());
    }

    @Override
    public MapCodec<BlockHeveaLeavesSC> codec() {
        return CODEC;
    }

    @Override
    public int getFlammability(BlockState state, BlockGetter level,
                               BlockPos pos, Direction direction) {
        return 60;
    }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level,
                                  BlockPos pos, Direction direction) {
        return 30;
    }
}
