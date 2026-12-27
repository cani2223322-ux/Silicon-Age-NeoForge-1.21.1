package com.sc.block;

import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.energy.CableType;
import com.sc.energy.EnergyNetSC;
import com.sc.item.ItemWrenchSC;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.ConduitMode;
import com.sc.logistics.PipeType;
import com.sc.tag.SCTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

public class BlockConduitBundleSC extends Block
        implements EntityBlock, SimpleWaterloggedBlock, IWrenchActionBlockSC {

    public static final BooleanProperty WATERLOGGED =
            BlockStateProperties.WATERLOGGED;

    private static final Direction[] DIRECTIONS = Direction.values();
    private static final ConduitKind[] KINDS = ConduitKind.values();

    private static final VoxelShape FALLBACK =
            Block.box(4, 4, 4, 12, 12, 12);

    private static final VoxelShape[][] CHANNEL_SHAPES = createShapes();
    private static final ThreadLocal<Boolean> COMPUTING_SHAPE =
            ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final Supplier<BlockEntityType<BlockEntityConduitBundleSC>>
            beTypeSupplier;

    @FunctionalInterface
    public interface MenuOpener {
        void open(ServerPlayer player, BlockEntityConduitBundleSC be, Direction hitSide);
    }

    @Nullable
    private final MenuOpener menuOpener;

    private final Function<CableType, Item> cableItemLookup;
    private final Function<PipeType, Item> pipeItemLookup;
    private final Supplier<Item> tubeItemSupplier;

    public BlockConduitBundleSC(
            Supplier<BlockEntityType<BlockEntityConduitBundleSC>> beTypeSupplier,
            @Nullable MenuOpener menuOpener,
            Function<CableType, Item> cableItemLookup,
            Function<PipeType, Item> pipeItemLookup,
            Supplier<Item> tubeItemSupplier,
            BlockBehaviour.Properties properties
    ) {
        super(properties.dynamicShape().noOcclusion()
                .isRedstoneConductor((s, l, p) -> false)
                .isSuffocating((s, l, p) -> false)
                .isViewBlocking((s, l, p) -> false));

        this.beTypeSupplier = Objects.requireNonNull(beTypeSupplier);
        this.menuOpener = menuOpener;
        this.cableItemLookup = Objects.requireNonNull(cableItemLookup);
        this.pipeItemLookup = Objects.requireNonNull(pipeItemLookup);
        this.tubeItemSupplier = Objects.requireNonNull(tubeItemSupplier);

        registerDefaultState(
                stateDefinition.any().setValue(WATERLOGGED, false)
        );
    }

    @Override
    public BlockEntityConduitBundleSC newBlockEntity(
            BlockPos pos,
            BlockState state
    ) {
        return new BlockEntityConduitBundleSC(
                beTypeSupplier.get(), pos, state
        );
    }

    @Override
    @org.jetbrains.annotations.Nullable
    @SuppressWarnings("unchecked")
    public <T extends net.minecraft.world.level.block.entity.BlockEntity>
            net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
                    Level level,
                    BlockState state,
                    BlockEntityType<T> type
            ) {
        if (level.isClientSide || type != beTypeSupplier.get()) {
            return null;
        }
        net.minecraft.world.level.block.entity.BlockEntityTicker<BlockEntityConduitBundleSC> ticker =
                BlockEntityConduitBundleSC::serverTick;
        return (net.minecraft.world.level.block.entity.BlockEntityTicker<T>) ticker;
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(WATERLOGGED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(
                WATERLOGGED,
                context.getLevel()
                        .getFluidState(context.getClickedPos())
                        .getType() == Fluids.WATER
        );
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED)
                ? Fluids.WATER.getSource(false)
                : super.getFluidState(state);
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

        return state;
    }

    private static VoxelShape[][] createShapes() {
        VoxelShape[][] shapes = new VoxelShape[KINDS.length][64];

        for (ConduitKind kind : KINDS) {
            double x0 = kind.lo(0) * 16.0;
            double y0 = kind.lo(1) * 16.0;
            double z0 = kind.lo(2) * 16.0;
            double x1 = kind.hi(0) * 16.0;
            double y1 = kind.hi(1) * 16.0;
            double z1 = kind.hi(2) * 16.0;

            VoxelShape core = Block.box(x0, y0, z0, x1, y1, z1);
            VoxelShape[] arms = new VoxelShape[6];

            arms[Direction.DOWN.ordinal()] =
                    Block.box(x0, 0, z0, x1, y0, z1);
            arms[Direction.UP.ordinal()] =
                    Block.box(x0, y1, z0, x1, 16, z1);
            arms[Direction.NORTH.ordinal()] =
                    Block.box(x0, y0, 0, x1, y1, z0);
            arms[Direction.SOUTH.ordinal()] =
                    Block.box(x0, y0, z1, x1, y1, 16);
            arms[Direction.WEST.ordinal()] =
                    Block.box(0, y0, z0, x0, y1, z1);
            arms[Direction.EAST.ordinal()] =
                    Block.box(x1, y0, z0, 16, y1, z1);

            for (int mask = 0; mask < 64; mask++) {
                VoxelShape shape = core;

                for (Direction dir : DIRECTIONS) {
                    int index = dir.ordinal();

                    if ((mask & (1 << index)) != 0) {
                        shape = Shapes.or(shape, arms[index]);
                    }
                }

                shapes[kind.ordinal()][mask] = shape.optimize();
            }
        }

        return shapes;
    }

    private static VoxelShape bundleShape(
            BlockGetter level,
            BlockPos pos
    ) {
        if (COMPUTING_SHAPE.get()) {
            return FALLBACK;
        }
        if (!(level.getBlockEntity(pos)
                instanceof BlockEntityConduitBundleSC be)) {
            return FALLBACK;
        }

        COMPUTING_SHAPE.set(Boolean.TRUE);
        try {
            VoxelShape result = Shapes.empty();

            for (ConduitKind kind : KINDS) {
                if (!be.hasChannel(kind)) {
                    continue;
                }

                int mask = channelMask(be, kind);
                VoxelShape channel = CHANNEL_SHAPES[kind.ordinal()][mask];

                result = result.isEmpty()
                        ? channel
                        : Shapes.or(result, channel);
            }

            return result.isEmpty() ? FALLBACK : result;
        } finally {
            COMPUTING_SHAPE.set(Boolean.FALSE);
        }
    }

    private static int channelMask(BlockEntityConduitBundleSC be, ConduitKind kind) {
        int mask = 0;
        for (Direction dir : DIRECTIONS) {
            if (be.isVisuallyConnected(kind, dir)) {
                mask |= 1 << dir.ordinal();
            }
        }
        return mask;
    }

    @Override
    public ItemStack getCloneItemStack(
            BlockState state,
            HitResult target,
            LevelReader level,
            BlockPos pos,
            Player player
    ) {
        if (level.getBlockEntity(pos) instanceof BlockEntityConduitBundleSC be) {
            ConduitKind picked = pickAimedChannel(be, pos, target);
            if (picked != null) {
                Item item = channelItem(be, picked);
                if (item != null) {
                    return new ItemStack(item);
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Nullable
    public ConduitKind pickAimedChannel(
            BlockEntityConduitBundleSC be,
            BlockPos pos,
            @Nullable HitResult target
    ) {
        return pickAimedChannel(be, pos, target != null ? target.getLocation() : null);
    }

    @Nullable
    public ConduitKind pickAimedChannel(
            BlockEntityConduitBundleSC be,
            BlockPos pos,
            @Nullable Vec3 hitLocation
    ) {
        ConduitKind only = null;
        int count = 0;
        for (ConduitKind kind : KINDS) {
            if (be.hasChannel(kind)) {
                only = kind;
                count++;
            }
        }
        if (count == 0) {
            return null;
        }
        if (count == 1 || hitLocation == null) {
            return only;
        }

        double lx = hitLocation.x - pos.getX();
        double ly = hitLocation.y - pos.getY();
        double lz = hitLocation.z - pos.getZ();

        ConduitKind best = only;
        double bestDistSqr = Double.MAX_VALUE;
        for (ConduitKind kind : KINDS) {
            if (!be.hasChannel(kind)) {
                continue;
            }
            VoxelShape shape = CHANNEL_SHAPES[kind.ordinal()][channelMask(be, kind)];
            for (var box : shape.toAabbs()) {
                double dx = lx < box.minX ? box.minX - lx : (lx > box.maxX ? lx - box.maxX : 0.0D);
                double dy = ly < box.minY ? box.minY - ly : (ly > box.maxY ? ly - box.maxY : 0.0D);
                double dz = lz < box.minZ ? box.minZ - lz : (lz > box.maxZ ? lz - box.maxZ : 0.0D);
                double d2 = dx * dx + dy * dy + dz * dz;
                if (d2 < bestDistSqr) {
                    bestDistSqr = d2;
                    best = kind;
                }
            }
        }
        return best;
    }

    public boolean dismantleAimedChannel(
            BlockState state,
            Level level,
            BlockPos pos,
            @Nullable Player player,
            @Nullable Vec3 clickLocation
    ) {
        if (!(level.getBlockEntity(pos) instanceof BlockEntityConduitBundleSC be)) {
            return false;
        }

        ConduitKind target = pickAimedChannel(be, pos, clickLocation);
        if (target == null) {
            return false;
        }

        if (!(level instanceof ServerLevel sl)) {
            return true;
        }

        Item removedItem = channelItem(be, target);
        if (removedItem == null) {
            return false;
        }

        int rescuedMb = 0;
        int lostMb = 0;
        switch (target) {
            case CABLE -> be.removeCable();
            case PIPE -> {
                FluidStack buffered = be.getPipeFluid();
                if (!buffered.isEmpty()) {
                    FluidStack remaining = buffered.copy();
                    for (Direction dir : Direction.values()) {
                        if (remaining.isEmpty()) break;
                        BlockPos np = pos.relative(dir);
                        if (!sl.hasChunkAt(np)) continue;
                        IFluidHandler neighbor = sl.getCapability(
                                Capabilities.FluidHandler.BLOCK, np, dir.getOpposite());
                        if (neighbor != null) {
                            int filled = neighbor.fill(remaining.copy(), IFluidHandler.FluidAction.EXECUTE);
                            if (filled > 0) {
                                remaining.shrink(filled);
                            }
                        }
                    }
                    rescuedMb = buffered.getAmount() - remaining.getAmount();
                    lostMb = remaining.getAmount();
                }
                be.removePipe();
            }
            case TUBE -> {
                if (player == null || !player.isCreative()) {
                    var upgrades = be.getSpeedUpgrades();
                    for (int slot = 0; slot < upgrades.getSlots(); slot++) {
                        ItemStack upg = upgrades.getStackInSlot(slot);
                        if (!upg.isEmpty()) {
                            upgrades.setStackInSlot(slot, ItemStack.EMPTY);
                            giveOrDrop(sl, pos, player, upg.copy());
                        }
                    }
                }
                be.removeTube();
            }
        }

        ItemStack removedStack = new ItemStack(removedItem);
        if (player == null || !player.isCreative()) {
            giveOrDrop(sl, pos, player, removedStack);
        }

        if (player != null) {
            var msg = Component.literal("Демонтировано: ").append(removedStack.getHoverName());
            if (rescuedMb > 0 && lostMb == 0) {
                msg = msg.copy().append(" (жидкость перекачана: " + rescuedMb + " mB)");
            } else if (lostMb > 0) {
                msg = msg.copy().append(" (слито: " + lostMb + " mB)");
            }
            player.displayClientMessage(msg, true);
        }

        sl.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);

        if (be.isEmpty()) {
            be.suppressDropsOnRemove();
            level.removeBlock(pos, false);
            EnergyNetSC.instance().invalidate(sl);
        } else {
            refreshBundle(level, pos, state, be);
        }

        return true;
    }

    private static void giveOrDrop(
            ServerLevel level,
            BlockPos pos,
            @Nullable Player player,
            ItemStack stack
    ) {
        if (stack.isEmpty()) {
            return;
        }
        if (player != null) {
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        } else {
            Block.popResource(level, pos, stack);
        }
    }

    @Nullable
    private Item channelItem(BlockEntityConduitBundleSC be, ConduitKind kind) {
        return switch (kind) {
            case CABLE -> {
                CableType cable = be.getCable();
                yield cable != null ? cableItemLookup.apply(cable) : null;
            }
            case PIPE -> {
                PipeType pipe = be.getPipeType();
                yield pipe != null ? pipeItemLookup.apply(pipe) : null;
            }
            case TUBE -> be.hasChannel(ConduitKind.TUBE) ? tubeItemSupplier.get() : null;
        };
    }

    @Override
    protected VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return bundleShape(level, pos);
    }

    @Override
    protected VoxelShape getCollisionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return bundleShape(level, pos);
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
        if (stack.getItem() instanceof ItemWrenchSC) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }

        if (stack.is(SCTags.WRENCHES)) {
            if (player != null && player.isShiftKeyDown()) {
                if (!level.isClientSide && !ItemWrenchSC.canModifyBlock(level, pos, state, player, true)) {
                    return ItemInteractionResult.FAIL;
                }
                if (dismantleAimedChannel(state, level, pos, player, hit.getLocation())) {
                    return ItemInteractionResult.sidedSuccess(level.isClientSide);
                }
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide && !ItemWrenchSC.canModifyBlock(level, pos, state, player, false)) {
                return ItemInteractionResult.FAIL;
            }
            if (onWrenchUse(state, level, pos, player, hit.getDirection())) {
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }

            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }

        if (stack.getItem() instanceof BlockItem bi
                && level.getBlockEntity(pos)
                instanceof BlockEntityConduitBundleSC be) {

            Block block = bi.getBlock();
            ConduitKind kind;

            if (block instanceof BlockCableSC) {
                kind = ConduitKind.CABLE;
            } else if (block instanceof BlockPipeSC) {
                kind = ConduitKind.PIPE;
            } else if (block instanceof BlockItemTubeSC) {
                kind = ConduitKind.TUBE;
            } else {
                return super.useItemOn(
                        stack, state, level, pos, player, hand, hit
                );
            }

            if (be.hasChannel(kind)) {
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            }

            if (!level.isClientSide) {
                if (block instanceof BlockCableSC cb) {
                    be.addCable(cb.getCableType());
                } else if (block instanceof BlockPipeSC pb) {
                    be.addPipe(pb.getPipeType());
                } else {
                    be.addTube();
                }

                if (!be.hasChannel(kind)) {
                    return ItemInteractionResult.FAIL;
                }

                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }

                refreshBundle(level, pos, state, be);
            }

            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return super.useItemOn(
                stack, state, level, pos, player, hand, hit
        );
    }

    private static void refreshBundle(
            Level level,
            BlockPos pos,
            BlockState state,
            BlockEntityConduitBundleSC be
    ) {
        be.setChanged();
        level.invalidateCapabilities(pos);
        EnergyNetSC.instance().invalidate(level);
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        level.updateNeighborsAt(pos, state.getBlock());
    }

    @Override
    public boolean onWrenchUse(
            BlockState state,
            Level level,
            BlockPos pos,
            @org.jetbrains.annotations.Nullable Player player,
            Direction dir
    ) {
        if (!(level.getBlockEntity(pos)
                instanceof BlockEntityConduitBundleSC be)) {
            return false;
        }

        if (level instanceof ServerLevel sl) {
            if (player != null && player.isShiftKeyDown()) {
                if (!ItemWrenchSC.canModifyBlock(level, pos, state, player, true)) {
                    return false;
                }
                return dismantleAimedChannel(state, level, pos, player, null);
            }

            StringBuilder status = new StringBuilder("Сторона: ").append(switch (dir) {
                case DOWN -> "низ";
                case UP -> "верх";
                case NORTH -> "север";
                case SOUTH -> "юг";
                case WEST -> "запад";
                case EAST -> "восток";
            });

            for (ConduitKind kind : KINDS) {
                if (!be.hasChannel(kind)) {
                    continue;
                }

                ConduitMode mode = be.cycleMode(kind, dir, true);

                status.append(" | ")
                        .append(switch (kind) {
                            case CABLE -> "Кабель";
                            case PIPE -> "Труба";
                            case TUBE -> "Пневмо";
                        })
                        .append(": ")
                        .append(mode.shortLabel(kind));
            }

            refreshBundle(level, pos, state, be);

            if (player != null) {
                player.displayClientMessage(
                        Component.literal(status.toString()),
                        true
                );
            }
        }

        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hit
    ) {
        if (menuOpener == null
                || !(level.getBlockEntity(pos)
                instanceof BlockEntityConduitBundleSC be)) {
            return InteractionResult.PASS;
        }

        if (player instanceof ServerPlayer serverPlayer) {
            menuOpener.open(serverPlayer, be, hit.getDirection());
        }

        return InteractionResult.sidedSuccess(level.isClientSide);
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
            EnergyNetSC.instance().invalidate(level);
            level.sendBlockUpdated(
                    pos, state, state, Block.UPDATE_CLIENTS
            );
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
    public BlockState playerWillDestroy(
            Level level,
            BlockPos pos,
            BlockState state,
            Player player
    ) {
        if (!level.isClientSide && player.isCreative()
                && level.getBlockEntity(pos) instanceof BlockEntityConduitBundleSC be) {
            be.suppressDropsOnRemove();
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState newState,
            boolean movedByPiston
    ) {
        boolean replaced = !newState.is(this);

        if (replaced && level instanceof ServerLevel serverLevel) {
            if (level.getBlockEntity(pos)
                    instanceof BlockEntityConduitBundleSC be
                    && !be.isSuppressDrops()) {

                CableType cable = be.getCable();
                PipeType pipe = be.getPipeType();

                if (cable != null) {
                    dropItem(
                            serverLevel, pos, cableItemLookup.apply(cable)
                    );
                }

                if (pipe != null) {
                    dropItem(
                            serverLevel, pos, pipeItemLookup.apply(pipe)
                    );
                }

                if (be.hasChannel(ConduitKind.TUBE)) {
                    dropItem(serverLevel, pos, tubeItemSupplier.get());
                }

                var inventory = be.getSpeedUpgrades();

                for (int slot = 0; slot < inventory.getSlots(); slot++) {
                    ItemStack stack = inventory.getStackInSlot(slot);

                    if (!stack.isEmpty()) {
                        Block.popResource(serverLevel, pos, stack.copy());
                    }
                }
            }

            EnergyNetSC.instance().invalidate(serverLevel);
        }

        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    private static void dropItem(
            ServerLevel level,
            BlockPos pos,
            @Nullable Item item
    ) {
        if (item != null) {
            Block.popResource(level, pos, new ItemStack(item));
        }
    }

    private static void shock(
            Level level,
            BlockPos pos,
            Entity entity
    ) {
        if (!(level instanceof ServerLevel sl)
                || !(entity instanceof LivingEntity living)
                || sl.getGameTime() % 10L != 0L
                || !(sl.getBlockEntity(pos)
                instanceof BlockEntityConduitBundleSC be)) {
            return;
        }

        CableType cable = be.getCable();

        if (cable != null
                && !cable.insulated
                && EnergyNetSC.instance().isBareCableLive(sl, pos)) {
            living.hurt(sl.damageSources().lightningBolt(), 2.0F);
        }
    }

    @Override
    protected void entityInside(
            BlockState state,
            Level level,
            BlockPos pos,
            Entity entity
    ) {
        shock(level, pos, entity);
    }

    @Override
    public void stepOn(
            Level level,
            BlockPos pos,
            BlockState state,
            Entity entity
    ) {
        shock(level, pos, entity);
        super.stepOn(level, pos, state, entity);
    }
}
