package com.sc.block;

import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.energy.GeneratorType;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

public class BlockGeneratorSC extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private static final TagKey<Item> WRENCHES = ItemTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));

    private final GeneratorType generatorType;
    private final Supplier<BlockEntityType<BlockEntityGeneratorSC>> beTypeSupplier;
    @Nullable
    private final BiConsumer<ServerPlayer, BlockEntityGeneratorSC> menuOpener;

    public BlockGeneratorSC(
            GeneratorType generatorType,
            Supplier<BlockEntityType<BlockEntityGeneratorSC>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, BlockEntityGeneratorSC> menuOpener,
            BlockBehaviour.Properties properties
    ) {
        super(generatorType == GeneratorType.TOKAMAK ? properties.dynamicShape() : properties);
        this.generatorType = Objects.requireNonNull(generatorType);
        this.beTypeSupplier = Objects.requireNonNull(beTypeSupplier);
        this.menuOpener = menuOpener;
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(LIT, false));
    }

    public GeneratorType getGeneratorType() {
        return generatorType;
    }

    private static final VoxelShape TOKAMAK_CROWN_COLLISION = Shapes.or(
            Shapes.block(),
            Block.box(3.0D, 16.0D, 3.0D, 13.0D, 38.0D, 13.0D)
    );

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (generatorType == GeneratorType.TOKAMAK
                && level.getBlockEntity(pos) instanceof BlockEntityGeneratorSC be
                && be.isStructureValid()) {
            return TOKAMAK_CROWN_COLLISION;
        }
        return super.getCollisionShape(state, level, pos, ctx);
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
    public BlockEntityGeneratorSC newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityGeneratorSC(beTypeSupplier.get(), pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != beTypeSupplier.get()) return null;
        return (world, pos, current, entity) -> {
            if (entity instanceof BlockEntityGeneratorSC be)
                BlockEntityGeneratorSC.serverTick(world, pos, current, be);
        };
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                            @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BlockEntityGeneratorSC be)
            be.applyPlacedFromItem(stack);
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof BlockEntityGeneratorSC be))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;

        if (stack.is(WRENCHES)) {
            if (stack.getItem() instanceof com.sc.item.ItemWrenchSC) {
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            }
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;

            if (player.isShiftKeyDown()) {
                return com.sc.item.ItemWrenchSC.dismantleBlock(level, pos, player, stack)
                        ? ItemInteractionResult.CONSUME
                        : ItemInteractionResult.FAIL;
            }
            if (!com.sc.item.ItemWrenchSC.canModifyBlock(level, pos, state, player, false)) {
                return ItemInteractionResult.FAIL;
            }
            level.setBlock(pos, state.setValue(FACING,
                    state.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            level.invalidateCapabilities(pos);
            com.sc.energy.EnergyNetSC.instance().invalidate(level);
            return ItemInteractionResult.CONSUME;
        }

        if (stack.getCapability(Capabilities.FluidHandler.ITEM) != null) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (FluidUtil.interactWithFluidHandler(player, hand, be.getAutomationFluidHandler())) {
                be.setChanged();
                level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
                return ItemInteractionResult.CONSUME;
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    public boolean openMenu(ServerPlayer player, BlockEntityGeneratorSC be) {
        if (menuOpener == null) return false;
        menuOpener.accept(player, be);
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (menuOpener == null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof BlockEntityGeneratorSC be) {
            if (generatorType == GeneratorType.CREATIVE
                    && !serverPlayer.isCreative() && !serverPlayer.hasPermissions(2)) {
                serverPlayer.displayClientMessage(
                        net.minecraft.network.chat.Component.literal("Только для креативного режима"), true);
                return InteractionResult.FAIL;
            }
            menuOpener.accept(serverPlayer, be);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos,
                            BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            if (!level.isClientSide) {
                if (level.getBlockEntity(pos) instanceof BlockEntityGeneratorSC be) {
                    be.dropLooseWorkingInventory();
                }
                if (generatorType == GeneratorType.TOKAMAK) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dz == 0) continue;
                            BlockPos cp = pos.offset(dx, 0, dz);
                            BlockState cs = level.getBlockState(cp);
                            if (cs.getBlock() instanceof BlockReactorPartSC p
                                    && p.getPartKind() == BlockReactorPartSC.PartKind.TOKAMAK_COIL) {
                                if (cs.hasProperty(BlockReactorPartSC.LIT)
                                        && cs.getValue(BlockReactorPartSC.LIT)) {
                                    level.setBlock(cp, cs.setValue(BlockReactorPartSC.LIT, false), 3);
                                }
                                level.invalidateCapabilities(cp);
                                level.updateNeighborsAt(cp, cs.getBlock());
                            }
                        }
                    }
                }
            }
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
        if (!(level.getBlockEntity(pos) instanceof BlockEntityGeneratorSC be)) return 0;
        long capacity = be.getMaxEnergyStored();
        if (capacity <= 0 || be.getEnergyStored() <= 0) return 0;
        return Math.clamp(1 + (int) (14.0 * be.getEnergyStored() / capacity), 0, 15);
    }
}
