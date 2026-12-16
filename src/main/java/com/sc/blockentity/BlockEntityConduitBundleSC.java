package com.sc.blockentity;

import com.sc.energy.*;
import com.sc.item.ItemFluidFilterSC;
import com.sc.item.ItemItemFilterSC;
import com.sc.item.ItemTubeSpeedSC;
import com.sc.logistics.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

import static com.sc.logistics.ConduitKind.*;

public class BlockEntityConduitBundleSC extends BlockEntityBaseSC
        implements ICableNodeSC, IPipeNodeSC, ITubeNodeSC {

    private static final Direction[] SIDES = Direction.values();
    private static final int SIDE_COUNT = 6;
    private static final int SLOT_COUNT = 18;
    private static final int TANK_CAPACITY = 4000;

    private static final TagKey<Fluid> CORROSIVE = TagKey.create(
            Registries.FLUID, ResourceLocation.fromNamespaceAndPath("sc", "corrosive"));

    @Nullable private CableType cable;
    @Nullable private PipeType pipe;
    private boolean tube;
    private final byte[] modes = new byte[SLOT_COUNT];
    private final byte[] redstone = new byte[SLOT_COUNT];

    private int corrosionTicks;
    private long lastCorrosivePass = Long.MIN_VALUE;
    private boolean powered;
    private boolean registered;
    private int roundRobin;

    private final ItemStackHandler attachments = new ItemStackHandler(SLOT_COUNT) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return switch (slot / SIDE_COUNT) {
                case 0 -> stack.getItem() instanceof ItemFluidFilterSC;
                case 1 -> stack.getItem() instanceof ItemItemFilterSC;
                case 2 -> stack.getItem() instanceof ItemTubeSpeedSC;
                default -> false;
            };
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot >= 12 ? 15 : 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            if (level != null && !level.isClientSide) {
                markDirtyAndSync();
            }
        }
    };

    private final FluidTank pipeTank = new FluidTank(TANK_CAPACITY) {
        @Override
        protected void onContentsChanged() {
            if (level != null && !level.isClientSide) {
                setChanged();
            }
        }
    };

    public BlockEntityConduitBundleSC(BlockEntityType<?> type,
                                      BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private static int index(ConduitKind kind, Direction side) {
        return kind.ordinal() * SIDE_COUNT + side.get3DDataValue();
    }

    private void resetChannel(ConduitKind kind) {
        int start = kind.ordinal() * SIDE_COUNT;
        Arrays.fill(modes, start, start + SIDE_COUNT, (byte) 0);
        Arrays.fill(redstone, start, start + SIDE_COUNT, (byte) 0);
    }

    @Nullable
    public CableType getCable() {
        return cable;
    }

    @Override
    @Nullable
    public CableType getCableType() {
        return cable;
    }

    public boolean addCable(CableType type) {
        if (cable != null || type == null) return false;
        cable = type;
        resetChannel(CABLE);
        registerCable();
        invalidateAll();
        return true;
    }

    @Nullable
    public CableType removeCable() {
        CableType old = cable;
        if (old == null) return null;
        unregisterCable();
        cable = null;
        resetChannel(CABLE);
        invalidateAll();
        return old;
    }

    @Override
    @Nullable
    public PipeType getPipeType() {
        return pipe;
    }

    public boolean addPipe(PipeType type) {
        if (pipe != null || type == null) return false;
        pipe = type;
        corrosionTicks = 0;
        lastCorrosivePass = Long.MIN_VALUE;
        resetChannel(PIPE);
        invalidateAll();
        return true;
    }

    @Nullable
    public PipeType removePipe() {
        PipeType old = pipe;
        if (old == null) return null;
        pipe = null;
        corrosionTicks = 0;
        lastCorrosivePass = Long.MIN_VALUE;
        pipeTank.setFluid(FluidStack.EMPTY);
        resetChannel(PIPE);
        invalidateAll();
        return old;
    }

    @Override
    public boolean hasTube() {
        return tube;
    }

    public boolean addTube() {
        if (tube) return false;
        tube = true;
        resetChannel(TUBE);
        invalidateAll();
        return true;
    }

    public boolean removeTube() {
        if (!tube) return false;
        tube = false;
        resetChannel(TUBE);
        invalidateAll();
        return true;
    }

    public boolean hasChannel(ConduitKind kind) {
        return switch (kind) {
            case CABLE -> cable != null;
            case PIPE -> pipe != null;
            case TUBE -> tube;
        };
    }

    public boolean isEmpty() {
        return cable == null && pipe == null && !tube;
    }

    public ConduitMode getMode(ConduitKind kind, Direction side) {
        return ConduitMode.of(modes[index(kind, side)]);
    }

    public void setMode(ConduitKind kind, Direction side, ConduitMode mode) {
        int i = index(kind, side);
        if (modes[i] == mode.ordinal()) return;
        modes[i] = (byte) mode.ordinal();
        invalidateAll();
    }

    public ConduitMode cycleMode(ConduitKind kind, Direction side, boolean hasTarget) {
        ConduitMode next = getMode(kind, side).next(kind, hasTarget);
        setMode(kind, side, next);
        return next;
    }

    public int getRedstoneMode(ConduitKind kind, Direction side) {
        return redstone[index(kind, side)];
    }

    public void cycleRedstoneMode(ConduitKind kind, Direction side) {
        int i = index(kind, side);
        redstone[i] = (byte) ((redstone[i] + 1) % 3);
        invalidateAll();
    }

    public boolean sideRedstoneAllows(ConduitKind kind, Direction side) {
        int mode = getRedstoneMode(kind, side);
        if (mode == 0) return true;
        boolean signal = level != null && level.hasNeighborSignal(worldPosition);
        return mode == 1 ? signal : !signal;
    }

    public ItemStackHandler getAttachmentInventory() {
        return attachments;
    }

    private void invalidateAll() {
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
            if (level instanceof ServerLevel server) {
                EnergyNetSC.instance().invalidate(server);
            }
        }
        markDirtyAndSync();
    }

    private void registerCable() {
        if (!registered && cable != null && level instanceof ServerLevel server) {
            EnergyNetSC.instance().addNode(server, worldPosition);
            registered = true;
        }
    }

    private void unregisterCable() {
        if (registered && level instanceof ServerLevel server) {
            EnergyNetSC.instance().removeNode(server, worldPosition);
            registered = false;
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        registerCable();
        powered = level != null && level.hasNeighborSignal(worldPosition);
    }

    @Override
    public void setRemoved() {
        unregisterCable();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        unregisterCable();
        super.onChunkUnloaded();
    }

    @Override
    public BlockPos getCablePos() {
        return worldPosition;
    }

    @Override
    public boolean canCableConnect(Direction side) {
        return cable != null && getMode(CABLE, side).isConnected()
                && sideRedstoneAllows(CABLE, side);
    }

    @Override
    public void burnOutCable(String reason) {
        if (!(level instanceof ServerLevel server) || removeCable() == null) return;
        if (isEmpty()) server.removeBlock(worldPosition, false);
    }

    @Nullable
    public ICableNodeSC getCableCapability(@Nullable Direction side) {
        return cable != null && (side == null || canCableConnect(side)) ? this : null;
    }

    @Override
    public boolean canPipeConnect(Direction side) {
        return pipe != null && getPipeMode(side).isConnected();
    }

    @Override
    public ConduitMode getPipeMode(Direction side) {
        return sideRedstoneAllows(PIPE, side) ? getMode(PIPE, side) : ConduitMode.OFF;
    }

    @Override
    public boolean allowsPipeFluid(Direction side, FluidStack fluid) {
        return ItemFluidFilterSC.matches(
                attachments.getStackInSlot(side.get3DDataValue()), fluid);
    }

    @Nullable
    public IFluidHandler getFluidCapability(@Nullable Direction side) {
        if (pipe == null || (side != null && !getPipeMode(side).inserts(PIPE))) {
            return null;
        }
        if (side == null) {
            return pipeTank;
        }
        return new IFluidHandler() {
            @Override
            public int getTanks() {
                return pipeTank.getTanks();
            }

            @Override
            public FluidStack getFluidInTank(int tank) {
                return pipeTank.getFluidInTank(tank);
            }

            @Override
            public int getTankCapacity(int tank) {
                return pipeTank.getTankCapacity(tank);
            }

            @Override
            public boolean isFluidValid(int tank, FluidStack stack) {
                return allowsPipeFluid(side, stack) && pipeTank.isFluidValid(tank, stack);
            }

            @Override
            public int fill(FluidStack resource, FluidAction action) {
                if (resource.isEmpty() || !allowsPipeFluid(side, resource)) {
                    return 0;
                }
                return pipeTank.fill(resource, action);
            }

            @Override
            public FluidStack drain(FluidStack resource, FluidAction action) {
                return FluidStack.EMPTY;
            }

            @Override
            public FluidStack drain(int maxDrain, FluidAction action) {
                return FluidStack.EMPTY;
            }
        };
    }

    @Override
    public boolean canTubeConnect(Direction side) {
        return tube && getTubeMode(side).isConnected();
    }

    @Override
    public ConduitMode getTubeMode(Direction side) {
        return sideRedstoneAllows(TUBE, side) ? getMode(TUBE, side) : ConduitMode.OFF;
    }

    @Override
    public boolean allowsTubeItem(Direction side, ItemStack stack) {
        return ItemItemFilterSC.matches(
                attachments.getStackInSlot(6 + side.get3DDataValue()), stack);
    }

    public int getCorrosionTicks() {
        return corrosionTicks;
    }

    private boolean corrodedThisTick;

    private static boolean isCorrosive(FluidStack fluid) {
        return !fluid.isEmpty()
                && com.sc.fluid.CorrosiveFluids.isCorrosive(fluid.getFluid());
    }

    @Override
    public void notifyFluidPassed(FluidStack fluid) {
        if (pipe != null && !pipe.isChemicallyResistant() && isCorrosive(fluid)) {
            corrodedThisTick = true;
        }
    }

    private void tickCorrosion(ServerLevel server, boolean exposed) {
        if (pipe == null || pipe.isChemicallyResistant()) {
            corrodedThisTick = false;
            return;
        }
        boolean hit = exposed || corrodedThisTick;
        corrodedThisTick = false;
        if (!hit) {
            return;
        }
        corrosionTicks++;
        setChanged();
        if (corrosionTicks < PipeType.CORROSION_TICKS) return;
        removePipe();
        server.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.8F, 1.4F);
        if (isEmpty()) server.removeBlock(worldPosition, false);
    }

    public boolean isVisuallyConnected(ConduitKind kind, Direction dir) {
        if (level == null || !hasChannel(kind) || !getMode(kind, dir).isConnected()) {
            return false;
        }
        BlockPos next = worldPosition.relative(dir);
        if (!level.hasChunkAt(next)) return false;
        Direction face = dir.getOpposite();
        BlockEntity neighbor = level.getBlockEntity(next);
        return switch (kind) {
            case CABLE -> neighbor instanceof ICableNodeSC node
                    ? node.canCableConnect(face)
                    : level.getCapability(com.sc.capability.SCCapabilities.EU_BLOCK, next, face) != null;
            case PIPE -> neighbor instanceof IPipeNodeSC node
                    ? node.getPipeType() == pipe && node.canPipeConnect(face)
                    : level.getCapability(Capabilities.FluidHandler.BLOCK, next, face) != null;
            case TUBE -> neighbor instanceof ITubeNodeSC node
                    ? node.hasTube() && node.canTubeConnect(face)
                    : level.getCapability(Capabilities.ItemHandler.BLOCK, next, face) != null;
        };
    }

    public boolean hasLiveBareCable(ServerLevel server) {
        return cable == CableType.COPPER_BARE
                && EnergyNetSC.instance().isBareCableLive(server, worldPosition);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state,
                                  BlockEntityConduitBundleSC be) {
        if (!(level instanceof ServerLevel server) || be.isRemoved()) return;
        boolean signal = server.hasNeighborSignal(pos);
        if (signal != be.powered) {
            be.powered = signal;
            be.invalidateAll();
        }

        int seed = be.roundRobin++;
        if (be.pipe != null) {
            boolean exposed = isCorrosive(be.pipeTank.getFluid());
            int budget = be.pipe.throughput();
            if (!be.pipeTank.isEmpty()) {
                budget -= LogisticsRouterSC.pushInternalFluid(
                        server, pos, be, be.pipeTank, budget, seed);
            }
            for (int i = 0; i < SIDE_COUNT && budget > 0; i++) {
                Direction side = SIDES[Math.floorMod(seed + i, SIDE_COUNT)];
                if (!be.getPipeMode(side).extracts(PIPE)) continue;
                budget -= LogisticsRouterSC.routeFluidFrom(
                        server, pos, be, side, budget, null, seed);
            }
            be.tickCorrosion(server, exposed);
            if (be.isRemoved()) return;
        }

        if (!be.tube) return;
        for (Direction side : SIDES) {
            if (!be.getTubeMode(side).extracts(TUBE)) continue;
            ItemStack speed = be.attachments.getStackInSlot(12 + side.get3DDataValue());
            int maxItems = Math.min(ItemTubeSpeedSC.MAX_ITEMS,
                    4 + ItemTubeSpeedSC.ITEMS_PER_UPGRADE * speed.getCount());
            LogisticsRouterSC.routeItemsFrom(server, pos, be, side, maxItems, null, seed);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (cable != null) tag.putString("Cable", cable.name());
        if (pipe != null) tag.putString("Pipe", pipe.name());
        tag.putBoolean("Tube", tube);
        tag.putByteArray("Modes", modes.clone());
        tag.putByteArray("Redstone", redstone.clone());
        tag.putInt("Corrosion", corrosionTicks);
        tag.put("Attachments", attachments.serializeNBT(registries));
        tag.put("PipeTank", pipeTank.writeToNBT(registries, new CompoundTag()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        cable = readEnum(CableType.class, tag.getString("Cable"));
        pipe = readEnum(PipeType.class, tag.getString("Pipe"));
        tube = tag.getBoolean("Tube");
        byte[] savedModes = tag.getByteArray("Modes");
        byte[] savedRedstone = tag.getByteArray("Redstone");
        for (int i = 0; i < SLOT_COUNT; i++) {
            modes[i] = i < savedModes.length
                    ? (byte) ConduitMode.of(savedModes[i]).ordinal() : 0;
            redstone[i] = i < savedRedstone.length
                    ? (byte) Math.clamp(savedRedstone[i], 0, 2) : 0;
        }
        corrosionTicks = pipe == null ? 0
                : Math.clamp(tag.getInt("Corrosion"), 0, PipeType.CORROSION_TICKS);
        lastCorrosivePass = Long.MIN_VALUE;
        CompoundTag inventory = tag.getCompound("Attachments").copy();
        inventory.putInt("Size", SLOT_COUNT);
        attachments.deserializeNBT(registries, inventory);
        pipeTank.setFluid(FluidStack.EMPTY);
        if (pipe != null && tag.contains("PipeTank")) {
            pipeTank.readFromNBT(registries, tag.getCompound("PipeTank"));
        }
    }

    @Nullable
    private static <E extends Enum<E>> E readEnum(Class<E> type, String name) {
        if (name.isEmpty()) return null;
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
