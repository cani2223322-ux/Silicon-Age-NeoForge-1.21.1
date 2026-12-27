package com.sc.block;

import com.sc.blockentity.BlockEntitySolidFuelGeneratorSC;
import com.sc.blockentity.IDismantlableSC;
import com.sc.item.ItemWrenchSC;
import com.sc.tag.SCTags;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class BlockSolidFuelGeneratorSC extends Block implements EntityBlock {

    public static final DirectionProperty FACING =
            BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private final Supplier<BlockEntityType<BlockEntitySolidFuelGeneratorSC>>
            beTypeSupplier;

    @Nullable
    private final BiConsumer<ServerPlayer, BlockEntitySolidFuelGeneratorSC>
            menuOpener;

    public BlockSolidFuelGeneratorSC(
            Supplier<BlockEntityType<BlockEntitySolidFuelGeneratorSC>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, BlockEntitySolidFuelGeneratorSC> menuOpener,
            BlockBehaviour.Properties properties
    ) {
        super(properties);

        this.beTypeSupplier = beTypeSupplier;
        this.menuOpener = menuOpener;

        registerDefaultState(
                stateDefinition.any()
                        .setValue(FACING, Direction.NORTH)
                        .setValue(LIT, false)
        );
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(LIT, false);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockEntitySolidFuelGeneratorSC newBlockEntity(
            BlockPos pos,
            BlockState state
    ) {
        return new BlockEntitySolidFuelGeneratorSC(
                beTypeSupplier.get(),
                pos,
                state
        );
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> type
    ) {
        if (level.isClientSide || type != beTypeSupplier.get()) {
            return null;
        }

        BlockEntityTicker<BlockEntitySolidFuelGeneratorSC> ticker =
                BlockEntitySolidFuelGeneratorSC::serverTick;

        return (BlockEntityTicker<T>) ticker;
    }

    @Override
    public void setPlacedBy(
            Level level,
            BlockPos pos,
            BlockState state,
            @Nullable LivingEntity placer,
            ItemStack stack
    ) {
        super.setPlacedBy(level, pos, state, placer, stack);

        if (!level.isClientSide
                && level.getBlockEntity(pos)
                instanceof BlockEntitySolidFuelGeneratorSC be) {
            be.applyPlacedFromItem(stack);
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
        if (!state.is(newState.getBlock())) {
            if (!level.isClientSide) {
                if (level.getBlockEntity(pos) instanceof IDismantlableSC d) {
                    d.dropLooseWorkingInventory(level, pos);
                }

                level.updateNeighbourForOutputSignal(pos, this);
            }
        }

        super.onRemove(state, level, pos, newState, movedByPiston);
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
        if (stack.is(SCTags.WRENCHES)) {
            if (!(stack.getItem() instanceof ItemWrenchSC)) {
                if (!level.isClientSide) {
                    if (!ItemWrenchSC.canModifyBlock(level, pos, state, player, false)) {
                        return ItemInteractionResult.FAIL;
                    }
                    level.setBlock(
                            pos,
                            rotate(state, Rotation.CLOCKWISE_90),
                            Block.UPDATE_ALL
                    );
                    level.invalidateCapabilities(pos);
                }

                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }

            // Skip the menu so the native wrench can execute its item action.
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        if (player instanceof ServerPlayer sp
                && level.getBlockEntity(pos)
                instanceof BlockEntitySolidFuelGeneratorSC gen
                && menuOpener != null) {
            menuOpener.accept(sp, gen);
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(
            BlockState state,
            Level level,
            BlockPos pos
    ) {
        if (!(level.getBlockEntity(pos)
                instanceof BlockEntitySolidFuelGeneratorSC gen)) {
            return 0;
        }

        long capacity = gen.getMaxEnergyStored();

        if (capacity <= 0L) {
            return 0;
        }

        long stored = Math.clamp(gen.getEnergyStored(), 0L, capacity);

        return Math.clamp(
                (int) Math.floor(15.0D * stored / capacity),
                0,
                15
        );
    }
}
