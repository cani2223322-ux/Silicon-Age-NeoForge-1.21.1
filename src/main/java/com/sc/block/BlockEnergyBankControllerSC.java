package com.sc.block;

import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.energy.EnergyBankMathSC;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public final class BlockEnergyBankControllerSC extends Block
        implements EntityBlock, EnergyBankMathSC.IEnergyBankBlock {

    public static final DirectionProperty HORIZONTAL_FACING =
            BlockStateProperties.HORIZONTAL_FACING;

    private static final TagKey<Item> WRENCHES = TagKey.create(
            Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("c", "tools/wrench")
    );

    @Nullable
    public static volatile BiConsumer<
            ServerPlayer,
            BlockEntityEnergyBankControllerSC
    > menuOpener;

    public BlockEnergyBankControllerSC(Properties properties) {
        super(properties);

        registerDefaultState(
                stateDefinition.any()
                        .setValue(HORIZONTAL_FACING, Direction.NORTH)
        );
    }

    public static void setMenuOpener(
            @Nullable BiConsumer<
                    ServerPlayer,
                    BlockEntityEnergyBankControllerSC
            > opener
    ) {
        menuOpener = opener;
    }

    @Override
    public int getBankKind() {
        return EnergyBankMathSC.K_CONTROLLER;
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(HORIZONTAL_FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(
                HORIZONTAL_FACING,
                context.getHorizontalDirection().getOpposite()
        );
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(
                HORIZONTAL_FACING,
                rotation.rotate(state.getValue(HORIZONTAL_FACING))
        );
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(
                mirror.getRotation(state.getValue(HORIZONTAL_FACING))
        );
    }

    @Override
    public BlockEntityEnergyBankControllerSC newBlockEntity(
            BlockPos pos,
            BlockState state
    ) {
        return new BlockEntityEnergyBankControllerSC(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> type
    ) {
        if (level.isClientSide || !type.isValid(state)) {
            return null;
        }

        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof BlockEntityEnergyBankControllerSC controller) {
                BlockEntityEnergyBankControllerSC.serverTick(
                        tickLevel,
                        pos,
                        tickState,
                        controller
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
                instanceof BlockEntityEnergyBankControllerSC controller) {
            controller.applyPlacedFromItem(stack);
            EnergyBankMathSC.notifyChanged(level, pos);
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

        if (!oldState.is(this)) {
            EnergyBankMathSC.notifyChanged(level, pos);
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
        if (!newState.is(this)) {
            EnergyBankMathSC.notifyChanged(level, pos);

            if (!level.isClientSide) {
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
            BlockHitResult hit
    ) {
        // Демонтаж обрабатывает сам ключ через Item.useOn.
        if (stack.is(WRENCHES) || player.isShiftKeyDown()) {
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
            BlockHitResult hit
    ) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }

        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        BiConsumer<ServerPlayer, BlockEntityEnergyBankControllerSC> opener =
                menuOpener;

        if (opener != null
                && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos)
                instanceof BlockEntityEnergyBankControllerSC controller) {
            opener.accept(serverPlayer, controller);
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
        return level.getBlockEntity(pos)
                instanceof BlockEntityEnergyBankControllerSC controller
                ? controller.getComparatorOutput()
                : 0;
    }

    @Override
    protected List<ItemStack> getDrops(
            BlockState state,
            LootParams.Builder builder
    ) {
        List<ItemStack> drops = super.getDrops(state, builder);

        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY)
                instanceof BlockEntityEnergyBankControllerSC controller) {
            for (ItemStack stack : drops) {
                if (stack.is(asItem())) {
                    controller.saveToItemStack(stack);
                    break;
                }
            }
        }

        return drops;
    }
}
