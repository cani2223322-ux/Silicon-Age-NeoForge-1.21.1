package com.sc.block;

import com.sc.blockentity.BlockEntityEnergyConverterSC;
import com.sc.component.SCDataComponents;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

// Сигнатуру onWrenchUse и пакет IWrenchActionBlockSC необходимо сверить
// с проектом. Регистрация передаёт тип BE и обработчик открытия меню.
public class BlockEnergyConverterSC extends Block implements EntityBlock, IWrenchActionBlockSC {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private final Supplier<? extends BlockEntityType<BlockEntityEnergyConverterSC>> type;
    private final BiConsumer<ServerPlayer, BlockEntityEnergyConverterSC> menuOpener;

    public BlockEnergyConverterSC(Properties properties,
            Supplier<? extends BlockEntityType<BlockEntityEnergyConverterSC>> type,
            BiConsumer<ServerPlayer, BlockEntityEnergyConverterSC> menuOpener) {
        super(properties);
        this.type = type;
        this.menuOpener = menuOpener;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override public BlockEntityEnergyConverterSC newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityEnergyConverterSC(type.get(), pos, state);
    }

    @Override @Nullable public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> entityType) {
        if (level.isClientSide || entityType != type.get()) return null;
        return (world, pos, current, entity) -> {
            if (entity instanceof BlockEntityEnergyConverterSC be)
                BlockEntityEnergyConverterSC.serverTick(world, pos, current, be);
        };
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                                      @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof BlockEntityEnergyConverterSC be))
            return;
        be.applyPlacedFromItem(stack);
        if (!stack.has(SCDataComponents.SAVED_MACHINE.get())) {
            for (Direction d : Direction.values())
                be.setSideMode(d, d == state.getValue(FACING)
                        ? BlockEntityEnergyConverterSC.MODE_OUT : BlockEntityEnergyConverterSC.MODE_IN);
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level,
            BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof BlockEntityEnergyConverterSC be))
            return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) menuOpener.accept(serverPlayer, be);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            net.minecraft.world.InteractionHand hand,
            BlockHitResult hit
    ) {
        if (stack.is(com.sc.tag.SCTags.WRENCHES)) {
            if (stack.getItem() instanceof com.sc.item.ItemWrenchSC) {
                return net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide && !com.sc.item.ItemWrenchSC.canModifyBlock(level, pos, state, player, false)) {
                return net.minecraft.world.ItemInteractionResult.FAIL;
            }
            onWrenchUse(state, level, pos, player, hit.getDirection());
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    public boolean onWrenchUse(
            BlockState state,
            Level level,
            BlockPos pos,
            @Nullable Player player,
            Direction clickedFace
    ) {
        if (!(level.getBlockEntity(pos) instanceof BlockEntityEnergyConverterSC be)) {
            return false;
        }
        if (!level.isClientSide) {
            be.cycleSideMode(clickedFace);
            String mode = switch (be.getSideMode(clickedFace)) {
                case BlockEntityEnergyConverterSC.MODE_IN -> "IN";
                case BlockEntityEnergyConverterSC.MODE_OUT -> "OUT";
                default -> "OFF";
            };
            if (player != null) {
                player.displayClientMessage(Component.literal(clickedFace.getName() + " -> " + mode), true);
            }
        }
        return true;
    }

    public ItemStack getDismantleStack(Level level, BlockPos pos) {
        ItemStack stack = new ItemStack(this);
        if (level.getBlockEntity(pos) instanceof BlockEntityEnergyConverterSC be)
            be.saveToItemStack(stack);
        return stack;
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos,
                                      BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && !level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof BlockEntityEnergyConverterSC be)
                be.dropLooseWorkingInventory();
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, next, moving);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof BlockEntityEnergyConverterSC be)) return 0;
        double eu = (double) be.getEnergyStored() / be.getMaxEnergyStored();
        double fe = (double) be.getFeStored() / be.getMaxFeStored();
        return Math.clamp((int) Math.floor(15 * (eu + fe) / 2), 0, 15);
    }
}
