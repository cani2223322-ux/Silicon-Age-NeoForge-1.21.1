package com.sc.block;

import com.sc.blockentity.BlockEntityPipeSC;
import com.sc.logistics.ConduitMode;
import com.sc.logistics.IPipeNodeSC;
import com.sc.logistics.PipeType;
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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Supplier;

public class BlockPipeSC extends Block
        implements EntityBlock, SimpleWaterloggedBlock, IWrenchActionBlockSC {

    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    private static final Direction[] DIRECTIONS = Direction.values();
    private static final VoxelShape[] SHAPES = createShapes();

    private final PipeType pipeType;
    private final Supplier<BlockEntityType<BlockEntityPipeSC>> beTypeSupplier;

    public BlockPipeSC(
            PipeType pipeType,
            Supplier<BlockEntityType<BlockEntityPipeSC>> beTypeSupplier,
            BlockBehaviour.Properties properties
    ) {
        super(properties.isRedstoneConductor((s, l, p) -> false));

        this.pipeType = Objects.requireNonNull(pipeType);
        this.beTypeSupplier = Objects.requireNonNull(beTypeSupplier);

        registerDefaultState(disconnectedState(stateDefinition.any()));
    }

    public PipeType getPipeType() {
        return pipeType;
    }

    @Override
    public BlockEntityPipeSC newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityPipeSC(beTypeSupplier.get(), pos, state);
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
            if (entity instanceof BlockEntityPipeSC pipe) {
                BlockEntityPipeSC.serverTick(world, pos, blockState, pipe);
            }
        };
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN, WATERLOGGED);
    }

    static BlockState disconnectedState(BlockState state) {
        for (Direction dir : DIRECTIONS) {
            state = state.setValue(propertyFor(dir), false);
        }

        return state.setValue(WATERLOGGED, false);
    }

    static BooleanProperty propertyFor(Direction dir) {
        return switch (dir) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            case UP -> UP;
            case DOWN -> DOWN;
        };
    }

    private static VoxelShape[] createShapes() {
        VoxelShape core = Block.box(5, 5, 5, 11, 11, 11);
        VoxelShape[] arms = new VoxelShape[6];

        arms[Direction.DOWN.ordinal()] = Block.box(5, 0, 5, 11, 5, 11);
        arms[Direction.UP.ordinal()] = Block.box(5, 11, 5, 11, 16, 11);
        arms[Direction.NORTH.ordinal()] = Block.box(5, 5, 0, 11, 11, 5);
        arms[Direction.SOUTH.ordinal()] = Block.box(5, 5, 11, 11, 11, 16);
        arms[Direction.WEST.ordinal()] = Block.box(0, 5, 5, 5, 11, 11);
        arms[Direction.EAST.ordinal()] = Block.box(11, 5, 5, 16, 11, 11);

        VoxelShape[] shapes = new VoxelShape[64];

        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = core;

            for (Direction dir : DIRECTIONS) {
                int index = dir.ordinal();

                if ((mask & (1 << index)) != 0) {
                    shape = Shapes.or(shape, arms[index]);
                }
            }

            shapes[mask] = shape.optimize();
        }

        return shapes;
    }

    static VoxelShape shapeFor(BlockState state) {
        int mask = 0;

        for (Direction dir : DIRECTIONS) {
            if (state.getValue(propertyFor(dir))) {
                mask |= 1 << dir.ordinal();
            }
        }

        return SHAPES[mask];
    }

    @Override
    protected VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return shapeFor(state);
    }

    @Override
    protected VoxelShape getCollisionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return shapeFor(state);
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

        if (level.getBlockEntity(pos) instanceof IPipeNodeSC own
                && !own.canPipeConnect(dir)) {
            return false;
        }

        Direction opposite = dir.getOpposite();

        if (level.getBlockEntity(neighbor) instanceof IPipeNodeSC other) {
            return other.getPipeType() == pipeType
                    && other.canPipeConnect(opposite);
        }

        if (level.getBlockState(neighbor).getBlock() instanceof BlockPipeSC other) {
            return other.getPipeType() == pipeType;
        }

        return level instanceof Level world
                && world.getCapability(
                        Capabilities.FluidHandler.BLOCK, neighbor, opposite
                ) != null;
    }

    private BlockState withConnections(
            BlockState state,
            LevelAccessor level,
            BlockPos pos
    ) {
        for (Direction dir : DIRECTIONS) {
            state = state.setValue(
                    propertyFor(dir),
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

        if (current.getBlock() instanceof BlockPipeSC pipe) {
            BlockState updated = pipe.withConnections(current, level, pos);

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
                propertyFor(direction),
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

    static Direction hitSide(BlockPos pos, BlockHitResult hit) {
        double x = hit.getLocation().x - pos.getX();
        double y = hit.getLocation().y - pos.getY();
        double z = hit.getLocation().z - pos.getZ();

        if (x < 5.0 / 16.0) return Direction.WEST;
        if (x > 11.0 / 16.0) return Direction.EAST;
        if (y < 5.0 / 16.0) return Direction.DOWN;
        if (y > 11.0 / 16.0) return Direction.UP;
        if (z < 5.0 / 16.0) return Direction.NORTH;
        if (z > 11.0 / 16.0) return Direction.SOUTH;

        return hit.getDirection();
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
                && level.getBlockEntity(pos) instanceof BlockEntityPipeSC pipe) {
            BlockPos neighbor = pos.relative(dir);

            boolean hasBlockTarget = level.hasChunkAt(neighbor)
                    && !(level.getBlockEntity(neighbor) instanceof IPipeNodeSC)
                    && level.getCapability(
                            Capabilities.FluidHandler.BLOCK,
                            neighbor,
                            dir.getOpposite()
                    ) != null;

            ConduitMode mode = pipe.cyclePipeMode(dir, hasBlockTarget);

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
