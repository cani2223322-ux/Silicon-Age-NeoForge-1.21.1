package com.sc.block;

import com.sc.blockentity.BlockEntityCableSC;
import com.sc.capability.SCCapabilities;
import com.sc.energy.CableType;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.ICableNodeSC;
import com.sc.energy.IEnergyHandlerSC;
import com.sc.tag.SCTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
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

import java.util.Objects;
import java.util.function.Supplier;

public class BlockCableSC extends Block implements EntityBlock, SimpleWaterloggedBlock {

    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    private static final Direction[] DIRECTIONS = Direction.values();

    private static final VoxelShape CORE = Block.box(
            5.0, 5.0, 5.0, 11.0, 11.0, 11.0
    );

    private static final VoxelShape[] SHAPES = createShapes();

    private final CableType cableType;
    private final Supplier<BlockEntityType<BlockEntityCableSC>> beTypeSupplier;

    public BlockCableSC(
            CableType cableType,
            Supplier<BlockEntityType<BlockEntityCableSC>> beTypeSupplier,
            BlockBehaviour.Properties properties
    ) {
        super(properties.isRedstoneConductor((s, l, p) -> false));

        this.cableType = Objects.requireNonNull(cableType);
        this.beTypeSupplier = Objects.requireNonNull(beTypeSupplier);

        registerDefaultState(stateDefinition.any()
                .setValue(NORTH, false)
                .setValue(SOUTH, false)
                .setValue(EAST, false)
                .setValue(WEST, false)
                .setValue(UP, false)
                .setValue(DOWN, false)
                .setValue(WATERLOGGED, false));
    }

    public CableType getCableType() {
        return cableType;
    }

    @Override
    public BlockEntityCableSC newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityCableSC(beTypeSupplier.get(), pos, state);
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN, WATERLOGGED);
    }

    private static BooleanProperty propertyFor(Direction direction) {
        return switch (direction) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            case UP -> UP;
            case DOWN -> DOWN;
        };
    }

    private static VoxelShape[] createShapes() {
        VoxelShape[] arms = new VoxelShape[6];

        arms[Direction.DOWN.ordinal()] =
                Block.box(5.0, 0.0, 5.0, 11.0, 5.0, 11.0);
        arms[Direction.UP.ordinal()] =
                Block.box(5.0, 11.0, 5.0, 11.0, 16.0, 11.0);
        arms[Direction.NORTH.ordinal()] =
                Block.box(5.0, 5.0, 0.0, 11.0, 11.0, 5.0);
        arms[Direction.SOUTH.ordinal()] =
                Block.box(5.0, 5.0, 11.0, 11.0, 11.0, 16.0);
        arms[Direction.WEST.ordinal()] =
                Block.box(0.0, 5.0, 5.0, 5.0, 11.0, 11.0);
        arms[Direction.EAST.ordinal()] =
                Block.box(11.0, 5.0, 5.0, 16.0, 11.0, 11.0);

        VoxelShape[] shapes = new VoxelShape[64];

        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = CORE;

            for (Direction direction : DIRECTIONS) {
                int index = direction.ordinal();

                if ((mask & (1 << index)) != 0) {
                    shape = Shapes.or(shape, arms[index]);
                }
            }

            shapes[mask] = shape.optimize();
        }

        return shapes;
    }

    private static int connectionMask(BlockState state) {
        int mask = 0;

        for (Direction direction : DIRECTIONS) {
            if (state.getValue(propertyFor(direction))) {
                mask |= 1 << direction.ordinal();
            }
        }

        return mask;
    }

    @Override
    protected VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return SHAPES[connectionMask(state)];
    }

    @Override
    protected VoxelShape getCollisionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return SHAPES[connectionMask(state)];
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
        if (!level.hasChunkAt(pos)) {
            return false;
        }

        if (level.getBlockEntity(pos) instanceof BlockEntityCableSC own
                && own.isSideBlocked(dir)) {
            return false;
        }

        BlockPos neighbor = pos.relative(dir);

        if (!level.hasChunkAt(neighbor)) {
            return false;
        }

        if (!(level instanceof Level fullLevel)) {
            return level.getBlockState(neighbor).getBlock()
                    instanceof BlockCableSC other
                    && other.getCableType() == cableType;
        }

        Direction opposite = dir.getOpposite();

        ICableNodeSC cable = fullLevel.getCapability(
                SCCapabilities.CABLE_BLOCK, neighbor, opposite
        );

        if (cable != null) {
            return cable.getCableType() == cableType
                    && cable.canCableConnect(opposite);
        }

        // A cable may hide its capability on a blocked face.
        if (fullLevel.getBlockState(neighbor).getBlock() instanceof BlockCableSC
                || fullLevel.getCapability(
                        SCCapabilities.CABLE_BLOCK, neighbor, null
                ) != null) {
            return false;
        }

        for (Direction face : DIRECTIONS) {
            if (face != opposite && fullLevel.getCapability(
                    SCCapabilities.CABLE_BLOCK, neighbor, face
            ) != null) {
                return false;
            }
        }

        IEnergyHandlerSC handler = fullLevel.getCapability(
                SCCapabilities.EU_BLOCK, neighbor, opposite
        );

        return handler != null && handler.canConnectEnergy(opposite);
    }

    private BlockState withConnections(
            BlockState state,
            LevelAccessor level,
            BlockPos pos
    ) {
        for (Direction direction : DIRECTIONS) {
            state = state.setValue(
                    propertyFor(direction),
                    canVisuallyConnect(level, pos, direction)
            );
        }

        return state;
    }

    public void refreshConnections(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return;
        }

        BlockState current = level.getBlockState(pos);

        if (!current.is(this)) {
            return;
        }

        BlockState updated = withConnections(current, level, pos);

        if (updated != current) {
            level.setBlock(pos, updated, Block.UPDATE_ALL);
        }
    }

    /** Refreshes visual connections of a cable block and its 6 cable neighbors (for worldgen/builders). */
    public static void refreshAt(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return;
        BlockState st = level.getBlockState(pos);
        if (st.getBlock() instanceof BlockCableSC c) {
            c.refreshConnections(level, pos);
        }
        for (Direction d : DIRECTIONS) {
            BlockPos nb = pos.relative(d);
            if (!level.hasChunkAt(nb)) continue;
            BlockState nst = level.getBlockState(nb);
            if (nst.getBlock() instanceof BlockCableSC nc) {
                nc.refreshConnections(level, nb);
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
            level.scheduleTick(
                    pos,
                    Fluids.WATER,
                    Fluids.WATER.getTickDelay(level)
            );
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
            EnergyNetSC.instance().invalidate(level);
        }
    }

    @Override
    protected void onPlace(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState oldState,
            boolean movedByPiston
    ) {
        super.onPlace(state, level, pos, oldState, movedByPiston);

        if (!level.isClientSide && !oldState.is(this)) {
            EnergyNetSC.instance().invalidate(level);
        }
    }

    @Override
    protected void onRemove(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState newState,
            boolean movedByPiston
    ) {
        super.onRemove(state, level, pos, newState, movedByPiston);

        if (!level.isClientSide && !newState.is(this)) {
            EnergyNetSC.instance().invalidate(level);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hitResult
    ) {
        if (stack.is(SCTags.WRENCHES) && !player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                if (!com.sc.item.ItemWrenchSC.canModifyBlock(level, pos, state, player, false)) {
                    return ItemInteractionResult.FAIL;
                }
                if (level.getBlockEntity(pos) instanceof BlockEntityCableSC cable) {
                    cable.toggleSideBlocked(hitResult.getDirection());
                    refreshConnections(level, pos);
                }
            }

            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return super.useItemOn(
                stack, state, level, pos, player, hand, hitResult
        );
    }

    @Override
    protected void entityInside(
            BlockState state,
            Level level,
            BlockPos pos,
            Entity entity
    ) {
        if (!cableType.insulated
                && level instanceof ServerLevel sl
                && entity instanceof LivingEntity living
                && sl.getGameTime() % 10L == 0L
                && EnergyNetSC.instance().isBareCableLive(sl, pos)) {
            living.hurt(sl.damageSources().lightningBolt(), 2.0F);
        }
    }

    @Override
    public void stepOn(
            Level level,
            BlockPos pos,
            BlockState state,
            Entity entity
    ) {
        if (!cableType.insulated
                && level instanceof ServerLevel sl
                && entity instanceof LivingEntity living
                && sl.getGameTime() % 10L == 0L
                && EnergyNetSC.instance().isBareCableLive(sl, pos)) {
            living.hurt(sl.damageSources().lightningBolt(), 2.0F);
        }
        super.stepOn(level, pos, state, entity);
    }
}
