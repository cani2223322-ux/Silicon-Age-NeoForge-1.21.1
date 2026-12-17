package com.sc.block;

import com.sc.blockentity.BlockEntityItemTubeSC;
import com.sc.logistics.ConduitMode;
import com.sc.logistics.ITubeNodeSC;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Supplier;

public class BlockItemTubeSC extends Block
        implements EntityBlock, SimpleWaterloggedBlock, IWrenchActionBlockSC {

    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    private static final Direction[] DIRECTIONS = Direction.values();

    private final Supplier<BlockEntityType<BlockEntityItemTubeSC>> beTypeSupplier;

    public BlockItemTubeSC(
            Supplier<BlockEntityType<BlockEntityItemTubeSC>> beTypeSupplier,
            BlockBehaviour.Properties properties
    ) {
        super(properties.isRedstoneConductor((s, l, p) -> false));

        this.beTypeSupplier = Objects.requireNonNull(beTypeSupplier);

        registerDefaultState(BlockPipeSC.disconnectedState(stateDefinition.any()));
    }

    @Override
    public BlockEntityItemTubeSC newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityItemTubeSC(beTypeSupplier.get(), pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> type
    ) {
        if (level.isClientSide || type != beTypeSupplier.get()) {
            return null;
        }

        return (world, pos, blockState, entity) -> {
            if (entity instanceof BlockEntityItemTubeSC tube) {
                BlockEntityItemTubeSC.serverTick(world, pos, blockState, tube);
            }
        };
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN, WATERLOGGED);
    }

    @Override
    protected VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return BlockPipeSC.shapeFor(state);
    }

    @Override
    protected VoxelShape getCollisionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return BlockPipeSC.shapeFor(state);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED)
                ? Fluids.WATER.getSource(false)
                : super.getFluidState(state);
    }

    public boolean canVisuallyConnect(
            LevelAccessor level,
            BlockPos pos,
            Direction dir
    ) {
        BlockPos neighbor = pos.relative(dir);

        if (!level.hasChunkAt(pos) || !level.hasChunkAt(neighbor)) {
            return false;
        }

        if (level.getBlockEntity(pos) instanceof ITubeNodeSC own
                && !own.canTubeConnect(dir)) {
            return false;
        }

        Direction opposite = dir.getOpposite();

        if (level.getBlockEntity(neighbor) instanceof ITubeNodeSC other) {
            return other.canTubeConnect(opposite);
        }

        if (level.getBlockState(neighbor).getBlock() instanceof BlockItemTubeSC) {
            return true;
        }

        return level instanceof Level world
                && world.getCapability(
                        Capabilities.ItemHandler.BLOCK, neighbor, opposite
                ) != null;
    }

    private BlockState withConnections(
            BlockState state,
            LevelAccessor level,
            BlockPos pos
    ) {
        for (Direction dir : DIRECTIONS) {
            state = state.setValue(
                    BlockPipeSC.propertyFor(dir),
                    canVisuallyConnect(level, pos, dir)
            );
        }

        return state;
    }

    public static void refreshConnections(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return;
        }

        BlockState current = level.getBlockState(pos);

        if (current.getBlock() instanceof BlockItemTubeSC tube) {
            BlockState updated = tube.withConnections(current, level, pos);

            if (updated != current) {
                level.setBlock(pos, updated, Block.UPDATE_ALL);
            }
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        BlockState state = defaultBlockState().setValue(
                WATERLOGGED,
                level.getFluidState(pos).getType() == Fluids.WATER
        );

        return withConnections(state, level, pos);
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            Direction direction,
            BlockState neighborState,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos
    ) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }

        return state.setValue(
                BlockPipeSC.propertyFor(direction),
                canVisuallyConnect(level, pos, direction)
        );
    }

    @Override
    protected void neighborChanged(
            BlockState state,
            Level level,
            BlockPos pos,
            Block neighborBlock,
            BlockPos neighborPos,
            boolean movedByPiston
    ) {
        super.neighborChanged(
                state, level, pos, neighborBlock, neighborPos, movedByPiston
        );

        if (!level.isClientSide) {
            refreshConnections(level, pos);
        }
    }

    @Override
    public boolean onWrenchUse(
            BlockState state,
            Level level,
            BlockPos pos,
            @org.jetbrains.annotations.Nullable Player player,
            Direction dir
    ) {
        if (!level.isClientSide
                && level.getBlockEntity(pos) instanceof BlockEntityItemTubeSC tube) {
            BlockPos neighbor = pos.relative(dir);

            boolean hasBlockTarget = level.hasChunkAt(neighbor)
                    && !(level.getBlockEntity(neighbor) instanceof ITubeNodeSC)
                    && level.getCapability(
                            Capabilities.ItemHandler.BLOCK,
                            neighbor,
                            dir.getOpposite()
                    ) != null;

            ConduitMode mode = tube.cycleTubeMode(dir, hasBlockTarget);

            if (player != null) {
                player.displayClientMessage(
                        Component.literal(dir.getName() + " -> " + mode.name()),
                        true
                );
            }
        }

        return true;
    }
}

// Сборка не запускалась. Сигнатуры ConduitMode.next(boolean),
// IWrenchActionBlockSC.onWrenchUse, routeFluidFrom и pushInternalFluid
// предполагаются, поскольку их исходники отсутствуют во входных данных.
