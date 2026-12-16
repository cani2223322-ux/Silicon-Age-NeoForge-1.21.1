package com.sc.block;

import java.util.Objects;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class BlockLatexCupSC extends Block
        implements BlockHeveaCutSC.ILatexReceiver {

    public static final int MAX = 3;

    public static final DirectionProperty FACING =
            BlockStateProperties.HORIZONTAL_FACING;

    public static final IntegerProperty LEVEL =
            IntegerProperty.create("level", 0, MAX);

    private static final VoxelShape NORTH_SHAPE =
            Block.box(5, 2, 10, 11, 8, 16);

    private static final VoxelShape SOUTH_SHAPE =
            Block.box(5, 2, 0, 11, 8, 6);

    private static final VoxelShape WEST_SHAPE =
            Block.box(10, 2, 5, 16, 8, 11);

    private static final VoxelShape EAST_SHAPE =
            Block.box(0, 2, 5, 6, 8, 11);

    private final Supplier<? extends Item> latexItemSupplier;

    public BlockLatexCupSC(Supplier<? extends Item> latexItemSupplier,
                           BlockBehaviour.Properties properties) {
        super(properties.noOcclusion().pushReaction(PushReaction.DESTROY));

        this.latexItemSupplier = Objects.requireNonNull(latexItemSupplier);

        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(LEVEL, 0));
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LEVEL);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level,
                                  BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case NORTH -> NORTH_SHAPE;
            case SOUTH -> SOUTH_SHAPE;
            case WEST -> WEST_SHAPE;
            case EAST -> EAST_SHAPE;
            default -> throw new IllegalStateException("Invalid cup facing");
        };
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level,
                                 BlockPos pos) {
        Block trunk = level.getBlockState(
                pos.relative(state.getValue(FACING).getOpposite())
        ).getBlock();

        return trunk instanceof BlockHeveaLogSC
                || trunk instanceof BlockHeveaCutSC;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();

        if (!face.getAxis().isHorizontal()) {
            return null;
        }

        BlockState state = defaultBlockState()
                .setValue(FACING, face)
                .setValue(LEVEL, 0);

        return state.canSurvive(context.getLevel(), context.getClickedPos())
                ? state
                : null;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction,
                                     BlockState neighborState,
                                     LevelAccessor level, BlockPos pos,
                                     BlockPos neighborPos) {
        if (!state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }

        return super.updateShape(
                state, direction, neighborState, level, pos, neighborPos
        );
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos,
                            BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide && !movedByPiston && !state.is(newState.getBlock())) {
            int amount = state.getValue(LEVEL);

            if (amount > 0) {
                Block.popResource(level, pos,
                        new ItemStack(latexItemSupplier.get(), amount));
            }
        }

        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level,
                                               BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        int amount = state.getValue(LEVEL);

        if (amount <= 0) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide) {
            if (level.getBlockState(pos) != state
                    || !level.setBlock(pos, state.setValue(LEVEL, 0),
                    Block.UPDATE_ALL)) {
                return InteractionResult.FAIL;
            }

            ItemStack latex = new ItemStack(latexItemSupplier.get(), amount);

            player.getInventory().add(latex);

            if (!latex.isEmpty()) {
                Block.popResource(level, pos, latex);
            }
        }

        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public int tryAddLatex(Level level, BlockPos cupPos,
                           BlockState cupState, Direction trunkFace,
                           int amount) {
        if (level.isClientSide || amount <= 0 || !cupState.is(this)) {
            return 0;
        }

        BlockState current = level.getBlockState(cupPos);

        if (!current.is(this)
                || current.getValue(FACING) != trunkFace
                || !current.canSurvive(level, cupPos)) {
            return 0;
        }

        int stored = current.getValue(LEVEL);
        int added = Math.min(amount, MAX - stored);

        if (added <= 0) {
            return 0;
        }

        return level.setBlock(
                cupPos,
                current.setValue(LEVEL, stored + added),
                Block.UPDATE_ALL
        ) ? added : 0;
    }
}
