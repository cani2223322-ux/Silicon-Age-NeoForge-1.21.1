package com.sc.block;

import com.sc.blockentity.BlockEntityMachineSC;
import com.sc.machine.MachineType;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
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
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

public class BlockMachineSC extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private static final TagKey<Item> WRENCHES = TagKey.create(
            Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));

    private final MachineType machineType;
    private final Supplier<BlockEntityType<BlockEntityMachineSC>> beTypeSupplier;
    @Nullable private final BiConsumer<ServerPlayer, BlockEntityMachineSC> menuOpener;

    public BlockMachineSC(
            MachineType machineType,
            Supplier<BlockEntityType<BlockEntityMachineSC>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, BlockEntityMachineSC> menuOpener,
            BlockBehaviour.Properties properties
    ) {
        super(properties);
        this.machineType = machineType;
        this.beTypeSupplier = beTypeSupplier;
        this.menuOpener = menuOpener;
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(LIT, false));
    }

    public MachineType getMachineType() {
        return machineType;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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
        return new BlockEntityMachineSC(beTypeSupplier.get(), pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != beTypeSupplier.get()) return null;
        return (world, pos, current, entity) -> {
            if (entity instanceof BlockEntityMachineSC machine)
                BlockEntityMachineSC.serverTick(world, pos, current, machine);
        };
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                            @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BlockEntityMachineSC machine)
            machine.applyPlacedFromItem(stack);
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof BlockEntityMachineSC machine))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;

        if (stack.is(WRENCHES)) {
            if (stack.getItem() instanceof com.sc.item.ItemWrenchSC) {
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            }
            if (player.isShiftKeyDown())
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            if (!level.isClientSide) {
                if (!com.sc.item.ItemWrenchSC.canModifyBlock(level, pos, state, player, false)) {
                    return ItemInteractionResult.FAIL;
                }
                Direction facing = state.getValue(FACING).getClockWise();
                level.setBlock(pos, state.setValue(FACING, facing), Block.UPDATE_ALL);
                level.invalidateCapabilities(pos);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        if (stack.getCapability(Capabilities.FluidHandler.ITEM) != null) {
            if (level.isClientSide || FluidUtil.interactWithFluidHandler(
                    player, hand, machine.getAutomationFluidHandler()))
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (menuOpener == null
                || !(level.getBlockEntity(pos) instanceof BlockEntityMachineSC machine))
            return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer)
            menuOpener.accept(serverPlayer, machine);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos,
                            BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof BlockEntityMachineSC machine)
                machine.dropLooseWorkingInventory(level, pos);
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof BlockEntityMachineSC machine)) return 0;
        long progress = machine.getProgressTicks();
        int total = Math.max(1, machine.getTotalTicks());
        return Math.clamp(progress * 15L / total, 0, 15);
    }
}
