package com.sc.block;

import com.sc.blockentity.BlockEntityEnergyStorageSC;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.Tier;
import com.sc.item.ItemWrenchSC;
import com.sc.machine.UpgradeType;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class BlockEnergyStorageSC extends Block
        implements EntityBlock, IWrenchActionBlockSC {

    public static final DirectionProperty FACING =
            BlockStateProperties.FACING;

    protected final Tier tier;

    protected final Supplier<
            ? extends BlockEntityType<? extends BlockEntityEnergyStorageSC>>
            beTypeSupplier;

    @Nullable
    protected final BiConsumer<ServerPlayer, BlockEntityEnergyStorageSC>
            menuOpener;

    public BlockEnergyStorageSC(
            Tier tier,
            Supplier<? extends BlockEntityType<
                    ? extends BlockEntityEnergyStorageSC>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, BlockEntityEnergyStorageSC> menuOpener,
            BlockBehaviour.Properties properties
    ) {
        super(properties);

        this.tier = tier;
        this.beTypeSupplier = beTypeSupplier;
        this.menuOpener = menuOpener;

        registerDefaultState(
                stateDefinition.any()
                        .setValue(facingProperty(), Direction.NORTH)
        );
    }

    public Tier getTier() {
        return tier;
    }

    protected DirectionProperty facingProperty() {
        return FACING;
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(FACING);
    }

    protected Direction placeFacing(BlockPlaceContext context) {
        return context.getNearestLookingDirection().getOpposite();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(facingProperty(), placeFacing(context));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        DirectionProperty property = facingProperty();

        return state.setValue(
                property,
                rotation.rotate(state.getValue(property))
        );
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(
                state,
                mirror.getRotation(state.getValue(facingProperty()))
        );
    }

    @Override
    public BlockEntityEnergyStorageSC newBlockEntity(
            BlockPos pos,
            BlockState state
    ) {
        return new BlockEntityEnergyStorageSC(
                beTypeSupplier.get(),
                pos,
                state,
                tier
        );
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

        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof BlockEntityEnergyStorageSC storage) {
                BlockEntityEnergyStorageSC.serverTick(
                        tickLevel,
                        pos,
                        tickState,
                        storage
                );
            }
        };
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
                instanceof BlockEntityEnergyStorageSC storage) {
            storage.applyPlacedFromItem(stack);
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
        if (!(level.getBlockEntity(pos)
                instanceof BlockEntityEnergyStorageSC storage)) {
            return false;
        }

        if (storage instanceof com.sc.blockentity.BlockEntityChargePadSC pad
                && player != null
                && !pad.canAccessGui(player)) {
            return false;
        }

        DirectionProperty property = facingProperty();
        Direction current = state.getValue(property);

        if (!storage.isChargePad()
                && storage.upgradeCount(UpgradeType.OUTPUT_SPLITTER) > 0
                && clickedFace != current) {
            if (!level.isClientSide) {
                storage.toggleExtraOutputFace(clickedFace);
            }

            return true;
        }

        if (!property.getPossibleValues().contains(clickedFace)) {
            return false;
        }

        if (level.isClientSide) {
            return true;
        }

        if (current != clickedFace) {
            boolean changed = level.setBlock(
                    pos,
                    state.setValue(property, clickedFace),
                    Block.UPDATE_ALL
            );

            if (!changed) {
                return false;
            }
        }

        storage.onFacingChanged(clickedFace);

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
        if (stack.getItem() instanceof ItemWrenchSC) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }

        if (stack.is(SCTags.WRENCHES)) {
            if (player.isShiftKeyDown()) {
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide && !ItemWrenchSC.canModifyBlock(level, pos, state, player, false)) {
                return ItemInteractionResult.FAIL;
            }

            boolean handled = onWrenchUse(
                    state,
                    level,
                    pos,
                    player,
                    hitResult.getDirection()
            );

            return handled
                    ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                    : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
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

        if (menuOpener != null
                && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos)
                instanceof BlockEntityEnergyStorageSC storage) {
            menuOpener.accept(serverPlayer, storage);
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
    }

    @Override
    protected void onRemove(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState newState,
            boolean movedByPiston
    ) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            if (level.getBlockEntity(pos)
                    instanceof BlockEntityEnergyStorageSC storage) {
                storage.dropLooseWorkingInventory(level, pos);
            }

            level.updateNeighbourForOutputSignal(pos, this);
            level.invalidateCapabilities(pos);
            EnergyNetSC.instance().invalidate(level);
        }

        super.onRemove(state, level, pos, newState, movedByPiston);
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
        return level.getBlockEntity(pos)
                instanceof BlockEntityEnergyStorageSC storage
                ? storage.getComparatorOutput()
                : 0;
    }
}
