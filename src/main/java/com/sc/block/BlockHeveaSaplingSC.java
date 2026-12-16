package com.sc.block;

import java.util.Objects;
import java.util.function.Supplier;

import com.mojang.serialization.MapCodec;
import com.sc.worldgen.HeveaTreeFeatureSC;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class BlockHeveaSaplingSC extends BushBlock
        implements BonemealableBlock {

    public static final IntegerProperty STAGE = BlockStateProperties.STAGE;

    private static final VoxelShape SHAPE =
            Block.box(2, 0, 2, 14, 13, 14);

    private final Supplier<? extends Block> logSupplier;
    private final Supplier<? extends Block> cutSupplier;
    private final Supplier<? extends Block> leavesSupplier;

    public BlockHeveaSaplingSC(Supplier<? extends Block> logSupplier,
                               Supplier<? extends Block> cutSupplier,
                               Supplier<? extends Block> leavesSupplier,
                               BlockBehaviour.Properties properties) {
        super(properties.randomTicks().noCollission());

        this.logSupplier = Objects.requireNonNull(logSupplier);
        this.cutSupplier = Objects.requireNonNull(cutSupplier);
        this.leavesSupplier = Objects.requireNonNull(leavesSupplier);

        registerDefaultState(stateDefinition.any().setValue(STAGE, 0));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        throw new UnsupportedOperationException(
                "Hevea sapling requires registry-backed block suppliers"
        );
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STAGE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level,
                                  BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level,
                              BlockPos pos, RandomSource random) {
        if (level.getMaxLocalRawBrightness(pos.above()) >= 9
                && random.nextInt(7) == 0) {
            advanceTree(level, pos, state, random);
        }
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos,
                                         BlockState state) {
        return true;
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random,
                                     BlockPos pos, BlockState state) {
        return random.nextFloat() < 0.45F;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random,
                                BlockPos pos, BlockState state) {
        advanceTree(level, pos, state, random);
    }

    public void advanceTree(ServerLevel level, BlockPos pos,
                            BlockState state, RandomSource random) {
        if (!state.is(this) || level.getBlockState(pos) != state) {
            return;
        }

        if (state.getValue(STAGE) == 0) {
            level.setBlock(
                    pos,
                    state.setValue(STAGE, 1),
                    Block.UPDATE_CLIENTS
            );
            return;
        }

        if (!level.hasChunksAt(
                pos.offset(-1, 0, -1),
                pos.offset(1, 0, 1))) {
            return;
        }

        for (int dx = 0; dx >= -1; dx--) {
            for (int dz = 0; dz >= -1; dz--) {
                BlockPos corner = pos.offset(dx, 0, dz);

                if (isSquare(level, corner)) {
                    growTree(level, random, corner, true);
                    return;
                }
            }
        }

        growTree(level, random, pos, false);
    }

    private boolean isSquare(ServerLevel level, BlockPos corner) {
        return level.getBlockState(corner).is(this)
                && level.getBlockState(corner.east()).is(this)
                && level.getBlockState(corner.south()).is(this)
                && level.getBlockState(corner.east().south()).is(this);
    }

    private void growTree(ServerLevel level, RandomSource random,
                          BlockPos origin, boolean big) {
        BlockPos[] positions = big
                ? new BlockPos[]{
                        origin,
                        origin.east(),
                        origin.south(),
                        origin.east().south()
                }
                : new BlockPos[]{origin};

        BlockState[] originalStates = new BlockState[positions.length];

        for (int i = 0; i < positions.length; i++) {
            originalStates[i] = level.getBlockState(positions[i]);

            if (!originalStates[i].is(this)) {
                return;
            }
        }

        Block log = logSupplier.get();
        Block cut = cutSupplier.get();
        Block leaves = leavesSupplier.get();

        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        for (BlockPos position : positions) {
            level.setBlock(position, Blocks.AIR.defaultBlockState(), flags);
        }

        boolean generated = HeveaTreeFeatureSC.generateTree(
                level, random, origin, big, log, cut, leaves
        );

        if (!generated) {
            for (int i = 0; i < positions.length; i++) {
                level.setBlock(positions[i], originalStates[i], flags);
            }
        }
    }
}
