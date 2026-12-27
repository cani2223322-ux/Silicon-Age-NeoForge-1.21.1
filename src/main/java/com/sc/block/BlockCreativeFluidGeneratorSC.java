package com.sc.block;

import com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

public class BlockCreativeFluidGeneratorSC extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private final Supplier<BlockEntityType<BlockEntityCreativeFluidGeneratorSC>> beTypeSupplier;
    private final @Nullable BiConsumer<ServerPlayer, BlockEntityCreativeFluidGeneratorSC> menuOpener;

    public BlockCreativeFluidGeneratorSC(
            Supplier<BlockEntityType<BlockEntityCreativeFluidGeneratorSC>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, BlockEntityCreativeFluidGeneratorSC> menuOpener,
            Properties props
    ) {
        super(props);
        this.beTypeSupplier = beTypeSupplier;
        this.menuOpener = menuOpener;
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState()
                .setValue(FACING, ctx.getHorizontalDirection().getOpposite())
                .setValue(LIT, false);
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
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityCreativeFluidGeneratorSC(beTypeSupplier.get(), pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != beTypeSupplier.get()) return null;
        return (w, p, s, be) -> ((BlockEntityCreativeFluidGeneratorSC) be).serverTick();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof BlockEntityCreativeFluidGeneratorSC be) {
            ItemStack st = be.getBucketSlot().extractItem(0, Integer.MAX_VALUE, false);
            if (!st.isEmpty()) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), st);
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof BlockEntityCreativeFluidGeneratorSC be) {
            if (!player.isCreative() && !player.hasPermissions(2)) {
                return ItemInteractionResult.FAIL;
            }
            var contained = FluidUtil.getFluidContained(stack);
            if (contained.isPresent() && !contained.get().isEmpty()) {
                if (!level.isClientSide) {
                    FluidStack fs = contained.get();
                    be.setCustomFluid(fs.getFluid());
                    player.displayClientMessage(Component.literal(
                            "Источник: " + fs.getHoverName().getString()), true);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            // Empty bucket or fluid container -> fill from creative source directly
            var handler = FluidUtil.getFluidHandler(stack);
            if (handler.isPresent()) {
                if (!level.isClientSide) {
                    boolean wasOn = be.isPowerOn();
                    if (!wasOn) be.setPowerOn(true);
                    FluidUtil.interactWithFluidHandler(player, hand, be.getFluidHandler());
                    if (!wasOn) be.setPowerOn(false);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (menuOpener != null && level.getBlockEntity(pos) instanceof BlockEntityCreativeFluidGeneratorSC be) {
            if (!player.isCreative() && !player.hasPermissions(2)) {
                return InteractionResult.FAIL;
            }
            if (player instanceof ServerPlayer sp) {
                menuOpener.accept(sp, be);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }
}
