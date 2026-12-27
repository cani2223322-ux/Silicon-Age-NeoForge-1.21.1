package com.sc.block;

import com.sc.blockentity.BlockEntityTransformerSC;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.Tier;
import com.sc.item.ItemWrenchSC;
import com.sc.tag.SCTags;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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

public class BlockTransformerSC extends Block
        implements EntityBlock, IWrenchActionBlockSC {

    public static final DirectionProperty FACING =
            BlockStateProperties.FACING;

    public static final BooleanProperty STEP_UP =
            BooleanProperty.create("step_up");

    private static @Nullable BiConsumer<ServerPlayer, BlockEntityTransformerSC> menuOpener;

    public static void setMenuOpener(BiConsumer<ServerPlayer, BlockEntityTransformerSC> opener) {
        menuOpener = opener;
    }

    private final Tier lowTier;
    private final Supplier<BlockEntityType<BlockEntityTransformerSC>>
            beTypeSupplier;

    public BlockTransformerSC(
            Tier lowTier,
            Supplier<BlockEntityType<BlockEntityTransformerSC>> beTypeSupplier,
            BlockBehaviour.Properties properties
    ) {
        super(properties);

        this.lowTier = lowTier;
        this.beTypeSupplier = beTypeSupplier;

        registerDefaultState(
                stateDefinition.any()
                        .setValue(FACING, Direction.NORTH)
                        .setValue(STEP_UP, false)
        );
    }

    public Tier getLowTier() {
        return lowTier;
    }

    public Tier getHighTier() {
        return Tier.byOrdinal(lowTier.ordinal() + 1);
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(FACING, STEP_UP);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityTransformerSC(
                beTypeSupplier.get(),
                pos,
                state
        );
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType
    ) {
        if (level.isClientSide || blockEntityType != beTypeSupplier.get()) {
            return null;
        }
        return (lvl, p, st, be) -> {
            if (be instanceof BlockEntityTransformerSC tr) {
                BlockEntityTransformerSC.serverTick(lvl, p, st, tr);
            }
        };
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(
                        FACING,
                        context.getNearestLookingDirection().getOpposite()
                )
                .setValue(STEP_UP, false);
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

        if (level.isClientSide) {
            return;
        }

        if (level.getBlockEntity(pos) instanceof BlockEntityTransformerSC be) {
            be.applyPlacedFromItem(stack);

            if (be.consumeRestoredStepUp()) {
                BlockState current = level.getBlockState(pos);

                if (current.is(this) && !current.getValue(STEP_UP)) {
                    level.setBlock(
                            pos,
                            current.setValue(STEP_UP, true),
                            Block.UPDATE_ALL
                    );
                }
            }

            invalidateEnergy(level, pos);
        }
    }

    @Override
    public boolean onWrenchUse(
            BlockState state,
            Level level,
            BlockPos pos,
            @Nullable Player player,
            Direction clickedFace
    ) {
        if (level.isClientSide) {
            return true;
        }

        BlockState updated = clickedFace == state.getValue(FACING)
                ? state.cycle(STEP_UP)
                : state.setValue(FACING, clickedFace);

        applyTransformerState(level, pos, updated, player);

        return true;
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
            if (stack.getItem() instanceof ItemWrenchSC) {
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide && !ItemWrenchSC.canModifyBlock(level, pos, state, player, false)) {
                return ItemInteractionResult.FAIL;
            }

            onWrenchUse(
                    state,
                    level,
                    pos,
                    player,
                    hitResult.getDirection()
            );

            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return super.useItemOn(
                stack,
                state,
                level,
                pos,
                player,
                hand,
                hitResult
        );
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (!level.isClientSide && player instanceof ServerPlayer sp
                && level.getBlockEntity(pos) instanceof BlockEntityTransformerSC be
                && menuOpener != null) {
            menuOpener.accept(sp, be);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void applyTransformerState(
            Level level,
            BlockPos pos,
            BlockState updated,
            @Nullable Player player
    ) {
        if (level.isClientSide) {
            return;
        }

        if (!level.setBlock(pos, updated, Block.UPDATE_ALL)) {
            return;
        }

        invalidateEnergy(level, pos);

        if (player != null) {
            player.displayClientMessage(
                    Component.translatable(
                            updated.getValue(STEP_UP)
                                    ? "sc.transformer.mode.up"
                                    : "sc.transformer.mode.down"
                    ),
                    true
            );
        }
    }

    private static void invalidateEnergy(Level level, BlockPos pos) {
        level.invalidateCapabilities(pos);
        EnergyNetSC.instance().invalidate(level);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(
                FACING,
                rotation.rotate(state.getValue(FACING))
        );
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(
                mirror.getRotation(state.getValue(FACING))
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
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BlockEntityTransformerSC be) {
            be.onRedstoneChanged();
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
        boolean removed = !state.is(newState.getBlock());

        super.onRemove(state, level, pos, newState, movedByPiston);

        if (removed && !level.isClientSide) {
            invalidateEnergy(level, pos);
            level.updateNeighbourForOutputSignal(pos, this);
        }
    }
}
