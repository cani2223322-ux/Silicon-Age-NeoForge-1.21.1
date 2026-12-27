package com.sc.block;

import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.Tier;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.tag.SCTags;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

public class BlockFactoryPartSC extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty LOOK = IntegerProperty.create("look", 0, 2);
    public static final IntegerProperty MODE = IntegerProperty.create("mode", 0, 2);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final ThreadLocal<PlantPartKind> INIT_PART = new ThreadLocal<>();
    private static final ThreadLocal<PlantKind> INIT_KIND = new ThreadLocal<>();

    private final PlantKind plantKind;
    private final PlantPartKind partKind;
    @Nullable private final Supplier<BlockEntityType<?>> beTypeSupplier;
    @Nullable private final BiConsumer<ServerPlayer, BlockEntityFactoryControllerSC> menuOpener;

    private static BlockBehaviour.Properties withPart(PlantKind kind, PlantPartKind part, BlockBehaviour.Properties props) {
        INIT_KIND.set(Objects.requireNonNull(kind));
        INIT_PART.set(Objects.requireNonNull(part));
        return props;
    }

    public static boolean hasLitProperty(PlantKind kind, PlantPartKind part) {
        return (kind == PlantKind.ORES || kind == PlantKind.ORES_ADV
                || kind == PlantKind.CHEMISTRY || kind == PlantKind.CHEMISTRY_ADV
                || kind == PlantKind.ELECTRONICS || kind == PlantKind.ELECTRONICS_ADV)
                && (part == PlantPartKind.CASING || part == PlantPartKind.VENT);
    }

    public BlockFactoryPartSC(BlockBehaviour.Properties props, PlantKind plantKind,
            PlantPartKind partKind, @Nullable Supplier<BlockEntityType<?>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, BlockEntityFactoryControllerSC> menuOpener) {
        super(withPart(plantKind, partKind, props));
        this.plantKind = Objects.requireNonNull(plantKind);
        this.partKind = partKind;
        this.beTypeSupplier = beTypeSupplier;
        this.menuOpener = menuOpener;
        BlockState state = stateDefinition.any();
        if (partKind == PlantPartKind.CONTROLLER)
            state = state.setValue(FACING, Direction.NORTH).setValue(LOOK, 0);
        else if (partKind.isHatch()) state = state.setValue(MODE, 0);
        else if (hasLitProperty(plantKind, partKind)) state = state.setValue(LIT, false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        PlantKind kind = INIT_KIND.get();
        PlantPartKind part = INIT_PART.get();
        INIT_KIND.remove();
        INIT_PART.remove();
        if (part == PlantPartKind.CONTROLLER) builder.add(FACING, LOOK);
        else if (part != null && part.isHatch()) builder.add(MODE);
        else if (kind != null && part != null && hasLitProperty(kind, part)) builder.add(LIT);
    }

    public PlantKind getPlantKind() { return plantKind; }
    public PlantPartKind getPartKind() { return partKind; }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return partKind == PlantPartKind.CONTROLLER
                ? defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
                : defaultBlockState();
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        if (beTypeSupplier == null || !partKind.hasBlockEntity()) return null;
        BlockEntityType<?> type = beTypeSupplier.get();
        return switch (partKind) {
            case CONTROLLER -> new BlockEntityFactoryControllerSC(type, pos, state);
            case ITEM_HATCH, FLUID_HATCH -> new HatchBlockEntity(type, pos, state);
            case SOCKET -> new SocketBlockEntity(type, pos, state);
            default -> null;
        };
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || partKind != PlantPartKind.CONTROLLER
                || beTypeSupplier == null || type != beTypeSupplier.get()) return null;
        return (world, pos, bs, be) -> {
            if (be instanceof BlockEntityFactoryControllerSC controller)
                BlockEntityFactoryControllerSC.serverTick(world, pos, bs, controller);
        };
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentState, Direction side) {
        // Never blindly cull adjacent casing faces: FactoryCtmModelSC selectively hides only
        // a cutout window block's own inner seam faces while keeping solid corner pillars,
        // foundation, cornice, and hatches 100% watertight when viewed diagonally through glass.
        return super.skipRendering(state, adjacentState, side);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if ((plantKind != PlantKind.ORES && plantKind != PlantKind.ORES_ADV && plantKind != PlantKind.CHEMISTRY)
                || partKind != PlantPartKind.CONTROLLER) return;
        if (state.getValue(LOOK) != 1 || random.nextInt(3) != 0) return;
        if (!(level.getBlockEntity(pos) instanceof BlockEntityFactoryControllerSC be) || !be.isFormed()) return;
        BlockPos o = be.getBoxOrigin();
        int side = plantKind.footprintSide();
        int h = Math.max(3, be.getFormedHeight());
        Direction facing = state.getValue(FACING);
        double cx = o.getX() + side * 0.5;
        double cz = o.getZ() + side * 0.5;
        if (plantKind == PlantKind.ORES) {
            spawnRoofSmoke(level, random, facing, cx, o.getY() + h + 1.45, cz, 1.20, -0.34);
        } else if (plantKind == PlantKind.ORES_ADV) {
            // Twin tall HV chimneys on left-rear of the 7x7 roof (works at H=3, 4, 5)
            spawnRoofSmoke(level, random, facing, cx, o.getY() + h + 1.85, cz, -2.05, -0.85);
            if (random.nextBoolean()) {
                spawnRoofSmoke(level, random, facing, cx, o.getY() + h + 1.65, cz, -1.25, -0.85);
            }
        } else {
            // Light chemical vapor puff from rooftop distillation tower (+1.28 X, -0.80 Z)
            spawnRoofSmoke(level, random, facing, cx, o.getY() + h + 1.75, cz, 1.28, -0.80);
        }
    }

    private static void spawnRoofSmoke(Level level, RandomSource random, Direction facing,
                                       double cx, double cy, double cz, double lx, double lz) {
        double rx = switch (facing) {
            case SOUTH -> -lx;
            case WEST -> lz;
            case EAST -> -lz;
            default -> lx;
        };
        double rz = switch (facing) {
            case SOUTH -> -lz;
            case WEST -> -lx;
            case EAST -> lx;
            default -> lz;
        };
        level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                cx + rx + (random.nextDouble() - 0.5) * 0.14,
                cy,
                cz + rz + (random.nextDouble() - 0.5) * 0.14,
                0.0, 0.045, 0.0);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!level.isClientSide && !old.is(this))
            BlockEntityFactoryControllerSC.markNearbyDirty(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        boolean removed = !next.is(this);
        if (removed && !level.isClientSide && partKind == PlantPartKind.CONTROLLER
                && level.getBlockEntity(pos) instanceof BlockEntityFactoryControllerSC controller)
            controller.dropLooseWorkingInventory(level, pos);
        super.onRemove(state, level, pos, next, moving);
        if (removed && !level.isClientSide)
            BlockEntityFactoryControllerSC.markNearbyDirty(level, pos);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos,
            Block neighbor, BlockPos neighborPos, boolean moving) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, moving);
        if (!level.isClientSide) BlockEntityFactoryControllerSC.markNearbyDirty(level, pos);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (partKind.isHatch() && stack.is(SCTags.WRENCHES)) {
            if (!level.isClientSide) {
                if (!com.sc.item.ItemWrenchSC.canModifyBlock(level, pos, state, player, false)) {
                    return ItemInteractionResult.FAIL;
                }
                if (level.getBlockEntity(pos) instanceof HatchBlockEntity hatch) {
                    hatch.cycleMode();
                    String mode = switch (hatch.getMode()) {
                        case HatchBlockEntity.MODE_IN -> "Режим люка: Вход";
                        case HatchBlockEntity.MODE_OUT -> "Режим люка: Выход";
                        default -> "Режим люка: Авто";
                    };
                    player.displayClientMessage(Component.literal(mode), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (partKind == PlantPartKind.FLUID_HATCH && stack.getItem() instanceof BucketItem) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (level.getBlockEntity(pos) instanceof HatchBlockEntity hatch) {
                IFluidHandler handler = hatch.getFluidCapability();
                if (handler != null && FluidUtil.interactWithFluidHandler(player, hand, handler))
                    return ItemInteractionResult.CONSUME;
            }
            return ItemInteractionResult.FAIL;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return partKind.hasBlockEntity() ? InteractionResult.SUCCESS : InteractionResult.sidedSuccess(true);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;
        BlockEntityFactoryControllerSC controller = switch (level.getBlockEntity(pos)) {
            case BlockEntityFactoryControllerSC c -> c;
            case HatchBlockEntity hatch -> hatch.resolveController();
            case SocketBlockEntity socket -> socket.resolveController();
            case null, default -> BlockEntityFactoryControllerSC.findControllerContaining(level, pos);
        };
        if (controller == null) return InteractionResult.PASS;
        var opener = menuOpener;
        if (opener == null && controller.getBlockState().getBlock() instanceof BlockFactoryPartSC block)
            opener = block.menuOpener;
        if (opener == null) return InteractionResult.PASS;
        opener.accept(serverPlayer, controller);
        return InteractionResult.CONSUME;
    }

    private static @Nullable BlockEntityFactoryControllerSC resolve(
            BlockEntity part, @Nullable BlockPos pos) {
        Level level = part.getLevel();
        if (level == null || pos == null || !level.hasChunkAt(pos)) return null;
        if (level.getBlockEntity(pos) instanceof BlockEntityFactoryControllerSC c
                && !c.isRemoved() && c.isFormed()
                && part.getBlockState().getBlock() instanceof BlockFactoryPartSC block
                && c.getPlantKind() == block.plantKind) return c;
        return null;
    }

    public static class HatchBlockEntity extends BlockEntity {
        public static final int MODE_AUTO = 0, MODE_IN = 1, MODE_OUT = 2;
        @Nullable private BlockPos controllerPos;
        private int mode = MODE_AUTO;
        @Nullable private ResourceLocation pinnedFluid;

        public HatchBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state);
            mode = state.getValue(MODE);
        }

        private void changed() {
            setChanged();
            if (level != null) {
                level.invalidateCapabilities(worldPosition);
                if (!level.isClientSide) {
                    BlockState st = getBlockState();
                    level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_ALL);
                }
            }
        }

        public @Nullable BlockPos getControllerPos() { return controllerPos; }
        public void forceInvalidate() {
            if (level != null) {
                level.invalidateCapabilities(worldPosition);
                if (!level.isClientSide) {
                    BlockState st = getBlockState();
                    level.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_ALL);
                }
            }
        }

        public void bind(@Nullable BlockPos pos) {
            if (Objects.equals(controllerPos, pos)) return;
            controllerPos = pos == null ? null : pos.immutable();
            changed();
        }

        public int getMode() { return mode; }
        public void cycleMode() { setMode((mode + 1) % 3); }
        public void setMode(int value) {
            int next = Math.clamp(value, MODE_AUTO, MODE_OUT);
            if (mode == next) return;
            mode = next;
            if (level != null && !level.isClientSide)
                level.setBlock(worldPosition, getBlockState().setValue(MODE, mode), Block.UPDATE_ALL);
            changed();
        }

        public @Nullable ResourceLocation getPinnedFluid() { return pinnedFluid; }
        public void setPinnedFluid(@Nullable ResourceLocation fluid) {
            if (Objects.equals(pinnedFluid, fluid)) return;
            pinnedFluid = fluid;
            changed();
        }

        public @Nullable BlockEntityFactoryControllerSC resolveController() { return resolve(this, controllerPos); }
        public @Nullable IItemHandler getItemCapability() {
            if (((BlockFactoryPartSC) getBlockState().getBlock()).partKind != PlantPartKind.ITEM_HATCH) return null;
            var c = resolveController();
            return c == null ? null : c.getHatchItemHandler(mode);
        }
        public @Nullable IFluidHandler getFluidCapability() {
            if (((BlockFactoryPartSC) getBlockState().getBlock()).partKind != PlantPartKind.FLUID_HATCH) return null;
            var c = resolveController();
            return c == null ? null : c.getHatchFluidHandler(mode, pinnedFluid);
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            if (controllerPos != null) tag.putLong("ControllerPos", controllerPos.asLong());
            tag.putInt("Mode", mode);
            if (pinnedFluid != null) tag.putString("PinnedFluid", pinnedFluid.toString());
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            controllerPos = tag.contains("ControllerPos") ? BlockPos.of(tag.getLong("ControllerPos")) : null;
            mode = tag.contains("Mode") ? Math.clamp(tag.getInt("Mode"), 0, 2) : getBlockState().getValue(MODE);
            pinnedFluid = tag.contains("PinnedFluid") ? ResourceLocation.tryParse(tag.getString("PinnedFluid")) : null;
            if (level != null && level.isClientSide) {
                level.invalidateCapabilities(worldPosition);
            }
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            return saveWithoutMetadata(registries);
        }

        @Override public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }

    public static class SocketBlockEntity extends BlockEntityEnergyBase {
        @Nullable private BlockPos controllerPos;
        public SocketBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state, ((BlockFactoryPartSC) state.getBlock()).getPlantKind().baseTier(), 0);
            this.powerOn = true;
        }

        public @Nullable BlockPos getControllerPos() { return controllerPos; }
        public void forceInvalidate() {
            if (level instanceof ServerLevel sl) {
                sl.invalidateCapabilities(worldPosition);
                EnergyNetSC.instance().invalidate(sl);
                BlockState st = getBlockState();
                sl.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_ALL);
            }
        }

        public void bind(@Nullable BlockPos pos) {
            if (Objects.equals(controllerPos, pos)) return;
            controllerPos = pos == null ? null : pos.immutable();
            setChanged();
            if (level instanceof ServerLevel sl) {
                sl.invalidateCapabilities(worldPosition);
                EnergyNetSC.instance().invalidate(sl);
                BlockState st = getBlockState();
                sl.sendBlockUpdated(worldPosition, st, st, Block.UPDATE_ALL);
            }
        }

        public @Nullable BlockEntityFactoryControllerSC resolveController() { return resolve(this, controllerPos); }
        @Override public boolean isEnergySink(@Nullable Direction side) { return true; }
        @Override public boolean isEnergySource(@Nullable Direction side) { return false; }
        @Override public long getMaxEnergyStored() { return 4L * inputTier().getVoltage(); }
        @Override public Tier inputTier() {
            var c = resolveController();
            return c != null ? c.inputTier() : super.inputTier();
        }
        @Override public boolean acceptsAnyVoltage() {
            var c = resolveController();
            return c != null && c.acceptsAnyVoltage();
        }
        @Override public long demandedEnergy() { return resolveController() == null ? 0L : super.demandedEnergy(); }
        @Override public long receiveEnergy(@Nullable Direction from, int voltage, long amount, boolean simulate) {
            return resolveController() == null ? 0L : super.receiveEnergy(from, voltage, amount, simulate);
        }
        public long drainForController(long max) { return consumeEnergyInternal(Math.max(0L, max)); }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            if (controllerPos != null) tag.putLong("ControllerPos", controllerPos.asLong());
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            controllerPos = tag.contains("ControllerPos") ? BlockPos.of(tag.getLong("ControllerPos")) : null;
            super.loadAdditional(tag, registries);
            if (!tag.contains("PowerOn")) {
                this.powerOn = true;
            }
            if (level != null && level.isClientSide) {
                level.invalidateCapabilities(worldPosition);
            }
        }
    }
}
