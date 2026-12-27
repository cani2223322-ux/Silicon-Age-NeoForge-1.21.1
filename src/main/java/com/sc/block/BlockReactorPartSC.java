package com.sc.block;

import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.GeneratorType;
import com.sc.init.SCContent1;
import com.sc.material.SimpleComponentId;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

public class BlockReactorPartSC extends Block implements EntityBlock {
    public enum PartKind { TOKAMAK_COIL, GRAVITY_COIL, CAPSULE_PORT, DATA_PORT }

    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private final PartKind kind;
    @Nullable private final Supplier<BlockEntityType<?>> beTypeSupplier;

    public BlockReactorPartSC(BlockBehaviour.Properties props, PartKind kind,
                              @Nullable Supplier<BlockEntityType<?>> beTypeSupplier) {
        super(kind == PartKind.TOKAMAK_COIL ? props.dynamicShape() : props);
        this.kind = Objects.requireNonNull(kind);
        this.beTypeSupplier = switch (kind) {
            case CAPSULE_PORT, DATA_PORT -> Objects.requireNonNull(beTypeSupplier);
            default -> beTypeSupplier;
        };
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    public PartKind getPartKind() { return kind; }

    private static final VoxelShape TOKAMAK_COIL_CROWN_COLLISION = Shapes.or(
            Shapes.block(),
            Block.box(1.5D, 16.0D, 1.5D, 14.5D, 34.0D, 14.5D)
    );

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (kind == PartKind.TOKAMAK_COIL && hasFormedTokamakQv(level, pos)) {
            return TOKAMAK_COIL_CROWN_COLLISION;
        }
        return super.getCollisionShape(state, level, pos, ctx);
    }

    private static boolean hasFormedTokamakQv(BlockGetter level, BlockPos coilPos) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos p = coilPos.offset(dx, 0, dz);
                if (level.getBlockEntity(p) instanceof BlockEntityGeneratorSC g
                        && g.getGeneratorType() == GeneratorType.TOKAMAK
                        && g.isStructureValid()) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        if (beTypeSupplier == null) return null;
        return switch (kind) {
            case CAPSULE_PORT -> new CapsulePortBlockEntity(beTypeSupplier.get(), pos, state);
            case DATA_PORT -> new DataPortBlockEntity(beTypeSupplier.get(), pos, state);
            default -> null;
        };
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || kind != PartKind.DATA_PORT
                || beTypeSupplier == null || type != beTypeSupplier.get()) return null;
        BlockEntityTicker<DataPortBlockEntity> ticker = DataPortBlockEntity::serverTick;
        return (BlockEntityTicker<T>) ticker;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                Player player, BlockHitResult hit) {
        if (kind == PartKind.TOKAMAK_COIL || kind == PartKind.GRAVITY_COIL) {
            BlockEntityGeneratorSC reactor = kind == PartKind.TOKAMAK_COIL
                    ? findAdjacentTokamak(level, pos)
                    : BlockLeadShellSC.findBigReactorContaining(level, pos);
            if (reactor != null) {
                if (level.isClientSide) return InteractionResult.SUCCESS;
                if (player instanceof ServerPlayer sp
                        && reactor.getBlockState().getBlock() instanceof BlockGeneratorSC gb
                        && gb.openMenu(sp, reactor)) {
                    return InteractionResult.CONSUME;
                }
                return InteractionResult.PASS;
            }
            if (kind == PartKind.GRAVITY_COIL) {
                var bridge = com.sc.bridge.BridgeBlocksAndEntitiesSC.findFormedBridgeContaining(level, pos);
                if (bridge != null) {
                    if (level.isClientSide) return InteractionResult.SUCCESS;
                    if (player instanceof ServerPlayer sp) {
                        bridge.ensureOwner(sp);
                        if (!bridge.canAccess(sp)) {
                            sp.displayClientMessage(Component.literal("Нет доступа к приватному мосту")
                                    .withStyle(net.minecraft.ChatFormatting.RED), true);
                            return InteractionResult.FAIL;
                        }
                        sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (id, inv, pl) -> new com.sc.bridge.BridgeItemsAndMenuSC.BridgeControllerMenu(id, inv, bridge),
                                bridge.getBlockState().getBlock().getName()), bridge.getBlockPos());
                        return InteractionResult.CONSUME;
                    }
                }
            }
            return InteractionResult.PASS;
        }
        if (kind != PartKind.DATA_PORT) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DataPortBlockEntity be) {
            int mode = be.toggleMode();
            player.displayClientMessage(Component.translatable(mode == 1
                    ? "sc.dataport.mode.permit" : "sc.dataport.mode.stop"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!state.is(oldState.getBlock())) {
            if (!level.isClientSide) {
                com.sc.blockentity.MultiblockReactorsSC.invalidateWallCache();
            }
            if (kind == PartKind.TOKAMAK_COIL) {
                level.invalidateCapabilities(pos);
                if (!level.isClientSide) {
                    EnergyNetSC.instance().invalidate(level);
                }
            }
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (!level.isClientSide) {
                com.sc.blockentity.MultiblockReactorsSC.invalidateWallCache();
            }
            if (kind == PartKind.TOKAMAK_COIL) {
                level.invalidateCapabilities(pos);
                if (!level.isClientSide) {
                    EnergyNetSC.instance().invalidate(level);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /**
     * Resolves an adjacent formed #7 Tokamak (QV, 3x1x3) for a Tokamak Coil block so energy cables
     * and item tubes can connect cleanly to the outer side or bottom faces of the 8 coils without
     * obstructing the 3D magnetic crown on top.
     */
    public static @Nullable BlockEntityGeneratorSC findFormedTokamakQvForSide(
            Level level, BlockPos coilPos, @Nullable Direction side) {
        if (side == Direction.UP) return null;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos p = coilPos.offset(dx, 0, dz);
                if (!level.hasChunkAt(p)) continue;
                if (level.getBlockEntity(p) instanceof BlockEntityGeneratorSC g
                        && g.getGeneratorType() == GeneratorType.TOKAMAK
                        && g.isStructureValid()) {
                    if (side != null && coilPos.relative(side).equals(p)) {
                        return null;
                    }
                    return g;
                }
            }
        }
        return null;
    }

    private static @Nullable BlockEntityGeneratorSC findAdjacentTokamak(Level level, BlockPos coilPos) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos p = coilPos.offset(dx, 0, dz);
                if (level.hasChunkAt(p) && level.getBlockEntity(p) instanceof BlockEntityGeneratorSC g
                        && (g.getGeneratorType() == GeneratorType.TOKAMAK
                        || g.getGeneratorType() == GeneratorType.TOKAMAK_XV)) {
                    return g;
                }
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) continue;
                BlockPos p = coilPos.offset(dx, 0, dz);
                if (level.hasChunkAt(p) && level.getBlockEntity(p) instanceof BlockEntityGeneratorSC g
                        && g.getGeneratorType() == GeneratorType.TOKAMAK_XV) {
                    return g;
                }
            }
        }
        return null;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return kind == PartKind.DATA_PORT;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return kind == PartKind.DATA_PORT
                && level.getBlockEntity(pos) instanceof DataPortBlockEntity be
                ? be.getComparatorLevel() : 0;
    }

    private static void saveBinding(CompoundTag tag, @Nullable BlockPos pos) {
        tag.putBoolean("Bound", pos != null);
        if (pos == null) return;
        tag.putInt("Rx", pos.getX());
        tag.putInt("Ry", pos.getY());
        tag.putInt("Rz", pos.getZ());
    }

    private static @Nullable BlockPos loadBinding(CompoundTag tag) {
        return tag.getBoolean("Bound")
                ? new BlockPos(tag.getInt("Rx"), tag.getInt("Ry"), tag.getInt("Rz"))
                : null;
    }

    private static @Nullable BlockEntityGeneratorSC resolve(
            @Nullable Level level, @Nullable BlockPos pos) {
        if (level == null || pos == null || !level.hasChunkAt(pos)) return null;
        return level.getBlockEntity(pos) instanceof BlockEntityGeneratorSC r ? r : null;
    }

    public static class CapsulePortBlockEntity extends BlockEntity {
        @Nullable private BlockPos reactorPos;

        private final IItemHandler handler = new IItemHandler() {
            @Override public int getSlots() { return 1; }

            @Override public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }

            @Override public int getSlotLimit(int slot) { return slot == 0 ? 64 : 0; }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return slot == 0 && stack.is(
                        SCContent1.component(SimpleComponentId.MATTER_CAPSULE).get());
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (stack.isEmpty() || !isItemValid(slot, stack)
                        || level == null || level.isClientSide || isRemoved()) return stack;
                var r = resolve(level, reactorPos);
                if (r == null || r.getGeneratorType() != GeneratorType.SINGULAR_REACTOR)
                    return stack;
                return r.getItemInventory().insertItem(0, stack, simulate);
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }
        };

        public CapsulePortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state);
        }

        public void bind(BlockPos pos) {
            if (pos.equals(reactorPos)) return;
            reactorPos = pos.immutable();
            setChanged();
            if (level != null) {
                level.invalidateCapabilities(worldPosition);
                if (!level.isClientSide) {
                    BlockState st = getBlockState();
                    level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_ALL);
                }
            }
        }

        public @Nullable BlockPos getBoundPos() { return reactorPos; }

        public IItemHandler getItemHandler() { return handler; }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            saveBinding(tag, reactorPos);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            reactorPos = loadBinding(tag);
            if (level != null && level.isClientSide) {
                level.invalidateCapabilities(worldPosition);
            }
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            return saveWithoutMetadata(registries);
        }

        @Override
        public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }

    public static class DataPortBlockEntity extends BlockEntity {
        public static final int MODE_STOP = 0, MODE_PERMIT = 1;

        private int mode = MODE_STOP;
        @Nullable private BlockPos reactorPos;
        private boolean lastPowered, checked;
        private int lastComp = -1;

        public DataPortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state);
        }

        public int getMode() { return mode; }

        public int toggleMode() {
            mode = mode == MODE_STOP ? MODE_PERMIT : MODE_STOP;
            setChanged();
            return mode;
        }

        public void bind(BlockPos pos) {
            if (pos.equals(reactorPos)) return;
            reactorPos = pos.immutable();
            checked = false;
            lastComp = -1;
            setChanged();
        }

        public @Nullable BlockEntityGeneratorSC resolveReactor() {
            return resolve(level, reactorPos);
        }

        public int getComparatorLevel() {
            var r = resolveReactor();
            if (r == null) return 0;
            if (r.getGeneratorType() == GeneratorType.SINGULAR_REACTOR) {
                var st = r.getSingularState();
                if (!st.hasHole()) return 0;
                return Math.clamp((int) Math.round(st.mass * 15.0D), 1, 15);
            }
            if (!r.isIgnited()) return 0;
            if (r.getGeneratorType() == GeneratorType.TOKAMAK_XV) {
                return Math.clamp(Math.round(r.getXvStability() * 15.0F / 100.0F), 1, 15);
            }
            return Math.clamp(r.getRamp() * 15 / 1000, 1, 15);
        }

        public static void serverTick(Level level, BlockPos pos, BlockState state,
                                      DataPortBlockEntity be) {
            if (level.isClientSide || level.getGameTime() % 10L != 0L) return;

            boolean powered = level.hasNeighborSignal(pos);
            boolean firstCheck = !be.checked;
            boolean changed = firstCheck || powered != be.lastPowered;

            if (state.getValue(LIT) != powered)
                level.setBlock(pos, state.setValue(LIT, powered), Block.UPDATE_ALL);

            var r = be.resolveReactor();
            if (!firstCheck && r != null && r.isIgnited()
                    && ((be.mode == MODE_STOP && powered && !be.lastPowered)
                    || (be.mode == MODE_PERMIT && !powered))) {
                r.triggerDataPortStop();
            }

            be.checked = true;
            be.lastPowered = powered;

            int comp = be.getComparatorLevel();
            if (comp != be.lastComp) {
                be.lastComp = comp;
                level.updateNeighbourForOutputSignal(pos, state.getBlock());
                changed = true;
            }
            if (changed) be.setChanged();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            saveBinding(tag, reactorPos);
            tag.putInt("Mode", mode);
            tag.putBoolean("LastPowered", lastPowered);
            tag.putBoolean("Checked", checked);
            tag.putInt("LastComp", lastComp);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            reactorPos = loadBinding(tag);
            mode = tag.getInt("Mode") == MODE_PERMIT ? MODE_PERMIT : MODE_STOP;
            lastPowered = tag.getBoolean("LastPowered");
            checked = tag.getBoolean("Checked");
            lastComp = tag.contains("LastComp")
                    ? Math.clamp(tag.getInt("LastComp"), -1, 15) : -1;
        }
    }
}
