package com.sc.block;

import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.capability.SCCapabilities;
import com.sc.energy.Tier;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.item.ItemReplicatorChipSC;
import com.sc.item.ItemSingularCellSC;
import com.sc.machine.ReplicatorCatalogSC;
import com.sc.machine.UpgradeType;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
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
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public class BlockReplicatorSC extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty STATE = IntegerProperty.create("state", 0, 2);

    private final Supplier<BlockEntityType<ReplicatorBlockEntity>> beTypeSupplier;
    private final @Nullable BiConsumer<ServerPlayer, ReplicatorBlockEntity> menuOpener;

    public BlockReplicatorSC(BlockBehaviour.Properties props,
            Supplier<BlockEntityType<ReplicatorBlockEntity>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, ReplicatorBlockEntity> menuOpener) {
        super(props);
        this.beTypeSupplier = beTypeSupplier;
        this.menuOpener = menuOpener;
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH).setValue(STATE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, STATE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public ReplicatorBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ReplicatorBlockEntity(beTypeSupplier.get(), pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != beTypeSupplier.get()) return null;
        return (world, pos, bs, be) -> ((ReplicatorBlockEntity) be).serverTick();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
            @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReplicatorBlockEntity be)
            be.applyPlacedFromItem(stack);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos,
            BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof ReplicatorBlockEntity be) {
            for (int i = 0; i < 6; i++) {
                ItemStack stack = be.itemInventory.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    be.itemInventory.setStackInSlot(i, ItemStack.EMPTY);
                    Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
                }
            }
        }
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level,
            BlockPos pos, Player player, BlockHitResult hit) {
        if (menuOpener == null) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp
                && level.getBlockEntity(pos) instanceof ReplicatorBlockEntity be)
            menuOpener.accept(sp, be);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static class ReplicatorBlockEntity extends BlockEntityEnergyBase {
        public static final long BASE_BUFFER = 50_000_000L, STORAGE_BONUS = 4_000_000L;
        public static final int TANK_CAPACITY = 64_000, MAX_PATTERNS = 32;
        public static final int SCAN_TICKS = 100;
        public static final long SCAN_EU = 2_000_000L;
        public static final int MODE_STOP = 0, MODE_SINGLE = 1, MODE_LOOP = 2;
        public static final int SLOT_SCAN = 0, SLOT_OUTPUT = 1, SLOT_CELL_IN = 2,
                SLOT_CELL_OUT = 3, SLOT_CHIP = 4, SLOT_BATTERY = 5;

        private final List<String> patterns = new ArrayList<>();
        private String selectedKey = "", scanKey = "", repKey = "";
        private int runMode, progress, totalTicks;
        private long euPaid, euNeed;
        private boolean scanning, repCommitted, loading, chipDirty = true;

        private final FluidTank matterTank = new FluidTank(TANK_CAPACITY,
                f -> f.getFluid() == SCFluids.source(SCFluidId.SINGULAR_MATTER).get()) {
            @Override
            protected void onContentsChanged() {
                if (!loading) setChanged();
            }
        };

        private final ItemStackHandler itemInventory = new ItemStackHandler(6) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return switch (slot) {
                    case SLOT_SCAN -> ReplicatorCatalogSC.canScan(stack);
                    case SLOT_CELL_IN -> stack.getItem() instanceof ItemSingularCellSC
                            || stack.getCapability(Capabilities.FluidHandler.ITEM) != null;
                    case SLOT_CHIP -> stack.getItem() instanceof ItemReplicatorChipSC;
                    case SLOT_BATTERY -> stack.getCapability(SCCapabilities.EU_ITEM) != null;
                    default -> false;
                };
            }

            @Override
            protected void onContentsChanged(int slot) {
                if (slot == SLOT_CHIP) chipDirty = true;
                if (!loading) setChanged();
            }
        };

        private final IItemHandler automationItems = new IItemHandler() {
            @Override public int getSlots() { return 6; }
            @Override public int getSlotLimit(int slot) { return itemInventory.getSlotLimit(slot); }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return slot == SLOT_CELL_IN || slot == SLOT_OUTPUT || slot == SLOT_CELL_OUT
                        ? itemInventory.getStackInSlot(slot).copy() : ItemStack.EMPTY;
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return slot == SLOT_CELL_IN && itemInventory.isItemValid(slot, stack);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return isItemValid(slot, stack)
                        ? itemInventory.insertItem(slot, stack, simulate) : stack;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return amount > 0 && (slot == SLOT_OUTPUT || slot == SLOT_CELL_OUT)
                        ? itemInventory.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
            }
        };

        public ReplicatorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state, Tier.XV, 4);
        }

        @Override public boolean isEnergySink(@Nullable Direction side) { return true; }
        @Override public boolean isEnergySource(@Nullable Direction side) { return false; }

        @Override
        public long getMaxEnergyStored() {
            return BASE_BUFFER + (long) upgradeCount(UpgradeType.ENERGY_STORAGE) * STORAGE_BONUS;
        }

        private int effectiveTicks(int base) {
            return Math.max(4, (int) Math.round(base * Math.pow(0.75D,
                    Math.min(8, upgradeCount(UpgradeType.OVERCLOCKER)))));
        }

        private long effectiveEu(long base) {
            return (long) Math.ceil(base * Math.pow(1.05D,
                    Math.min(8, upgradeCount(UpgradeType.OVERCLOCKER))));
        }

        public boolean startScan() {
            if (level == null || level.isClientSide || scanning || repCommitted
                    || patterns.size() >= MAX_PATTERNS) return false;
            ItemStack s = itemInventory.getStackInSlot(SLOT_SCAN);
            String key = ReplicatorCatalogSC.keyOf(s);
            if (key == null || !ReplicatorCatalogSC.canScan(s) || patterns.contains(key))
                return false;
            scanning = true;
            scanKey = key;
            begin(SCAN_TICKS, SCAN_EU);
            return true;
        }

        private void begin(int ticks, long eu) {
            progress = 0;
            totalTicks = effectiveTicks(ticks);
            euPaid = 0L;
            euNeed = effectiveEu(eu);
            markDirtyAndSync();
        }

        private void tryReplicate() {
            if (runMode == MODE_STOP || !patterns.contains(selectedKey)) return;
            var cost = ReplicatorCatalogSC.costOfKey(selectedKey);
            ItemStack out = ReplicatorCatalogSC.stackFromKey(selectedKey);
            if (cost == null || out.isEmpty() || !canOutput(out)
                    || matterTank.getFluidAmount() < cost.matterMb()) return;
            matterTank.drain(cost.matterMb(), FluidAction.EXECUTE);
            repCommitted = true;
            repKey = selectedKey;
            begin(cost.ticks(), cost.eu());
        }

        private boolean fits(int slot, ItemStack stack) {
            if (stack.isEmpty()) return true;
            ItemStack existing = itemInventory.getStackInSlot(slot);
            int limit = Math.min(stack.getMaxStackSize(), itemInventory.getSlotLimit(slot));
            return existing.isEmpty() ? stack.getCount() <= limit
                    : ItemStack.isSameItemSameComponents(existing, stack)
                    && existing.getCount() + stack.getCount() <= limit;
        }

        private boolean canOutput(ItemStack out) {
            return fits(SLOT_OUTPUT, out);
        }

        private void append(int slot, ItemStack stack) {
            if (stack.isEmpty()) return;
            ItemStack old = itemInventory.getStackInSlot(slot);
            itemInventory.setStackInSlot(slot, old.isEmpty() ? stack.copy()
                    : old.copyWithCount(old.getCount() + stack.getCount()));
        }

        private void advance() {
            if (progress < totalTicks) {
                long target = euNeed * (progress + 1L) / totalTicks;
                euPaid += consumeEnergyInternal(target - euPaid);
                if (euPaid < target) return;
                progress++;
                setChanged();
                if (progress < totalTicks) return;
            }

            if (scanning) {
                ItemStack s = itemInventory.getStackInSlot(SLOT_SCAN);
                if (scanKey.equals(ReplicatorCatalogSC.keyOf(s))
                        && ReplicatorCatalogSC.canScan(s)
                        && patterns.size() < MAX_PATTERNS && !patterns.contains(scanKey)) {
                    itemInventory.extractItem(SLOT_SCAN, 1, false);
                    patterns.add(scanKey);
                    if (selectedKey.isEmpty()) selectedKey = scanKey;
                    mergeChip();
                }
            } else {
                ItemStack out = ReplicatorCatalogSC.stackFromKey(repKey);
                if (out.isEmpty() || !canOutput(out)) return;
                append(SLOT_OUTPUT, out);
                if (runMode == MODE_SINGLE) runMode = MODE_STOP;
            }
            resetJob();
            markDirtyAndSync();
        }

        private void resetJob() {
            scanning = repCommitted = false;
            scanKey = repKey = "";
            progress = totalTicks = 0;
            euPaid = euNeed = 0L;
        }

        private void mergeChip() {
            chipDirty = false;
            ItemStack chip = itemInventory.getStackInSlot(SLOT_CHIP);
            if (!(chip.getItem() instanceof ItemReplicatorChipSC)) return;
            ItemReplicatorChipSC.merge(patterns, chip);
            setChanged();
        }

        private void drainCell() {
            ItemStack input = itemInventory.getStackInSlot(SLOT_CELL_IN);
            int space = matterTank.getSpace();
            if (input.isEmpty() || space <= 0) return;

            ItemStack cell = input.copyWithCount(1);
            var matter = SCFluids.source(SCFluidId.SINGULAR_MATTER).get();
            FluidStack drained;
            boolean empty;

            if (cell.getItem() instanceof ItemSingularCellSC) {
                int amount = ItemSingularCellSC.amountOf(cell);
                if (amount <= 0) return;
                int transfer = Math.min(space, amount);
                ItemSingularCellSC.setAmount(cell, amount - transfer);
                drained = new FluidStack(matter, transfer);
                empty = amount == transfer;
            } else {
                var handler = cell.getCapability(Capabilities.FluidHandler.ITEM);
                if (handler == null) return;
                drained = handler.drain(new FluidStack(matter, space), FluidAction.EXECUTE);
                if (drained.isEmpty() || drained.getFluid() != matter) return;
                cell = handler.getContainer();
                empty = true;
                for (int i = 0; i < handler.getTanks(); i++)
                    if (!handler.getFluidInTank(i).isEmpty()) empty = false;
            }

            if (empty && !fits(SLOT_CELL_OUT, cell)) return;
            if (!empty && input.getCount() != 1) return;
            if (matterTank.fill(drained, FluidAction.SIMULATE) != drained.getAmount()) return;

            matterTank.fill(drained, FluidAction.EXECUTE);
            if (empty) {
                itemInventory.extractItem(SLOT_CELL_IN, 1, false);
                append(SLOT_CELL_OUT, cell);
            } else {
                itemInventory.setStackInSlot(SLOT_CELL_IN, cell);
            }
        }

        private void dischargeBattery() {
            long space = getMaxEnergyStored() - energyStored;
            if (space <= 0L) return;
            ItemStack battery = itemInventory.getStackInSlot(SLOT_BATTERY);
            if (battery.isEmpty()) return;
            var handler = battery.getCapability(SCCapabilities.EU_ITEM);
            if (handler != null) {
                com.sc.energy.Tier targetTier = acceptsAnyVoltage() ? handler.getTier(battery) : inputTier();
                addEnergyInternal(handler.discharge(battery, Math.min(space, targetTier.getVoltage()), targetTier, false));
            }
        }

        private void serverTick() {
            if (level == null || level.isClientSide) return;
            if (chipDirty) mergeChip();
            drainCell();
            boolean powered = isEffectivePowerOn();
            if (powered) {
                dischargeBattery();
                if (!scanning && !repCommitted) tryReplicate();
                if (scanning || repCommitted) advance();
            }
            int state = !powered ? 0 : scanning ? 1 : repCommitted ? 2 : 0;
            BlockState bs = getBlockState();
            if (bs.getValue(STATE) != state)
                level.setBlock(worldPosition, bs.setValue(STATE, state), Block.UPDATE_CLIENTS);
        }

        @Override
        protected FluidStack exportSavedTank1() {
            return matterTank.getFluid().copy();
        }

        @Override
        protected void importSavedTanks(FluidStack first, FluidStack second) {
            matterTank.setFluid(FluidStack.EMPTY);
            if (!first.isEmpty() && matterTank.isFluidValid(first))
                matterTank.fill(first, FluidAction.EXECUTE);
        }

        @Override
        protected void writeSavedExtra(CompoundTag tag) {
            ListTag list = new ListTag();
            for (String key : patterns) list.add(StringTag.valueOf(key));
            tag.put("Patterns", list);
            tag.putString("SelectedKey", selectedKey);
            tag.putInt("RunMode", runMode);
        }

        @Override
        protected void readSavedExtra(CompoundTag tag) {
            patterns.clear();
            ListTag list = tag.getList("Patterns", Tag.TAG_STRING);
            for (int i = 0; i < list.size() && patterns.size() < MAX_PATTERNS; i++) {
                String key = list.getString(i);
                if (ReplicatorCatalogSC.costOfKey(key) != null && !patterns.contains(key))
                    patterns.add(key);
            }
            selectedKey = tag.getString("SelectedKey");
            if (!patterns.contains(selectedKey))
                selectedKey = patterns.isEmpty() ? "" : patterns.getFirst();
            runMode = Math.clamp(tag.getInt("RunMode"), MODE_STOP, MODE_LOOP);
            chipDirty = true;
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            writeSavedExtra(tag);
            tag.put("Inventory", itemInventory.serializeNBT(registries));
            tag.put("MatterTank", matterTank.writeToNBT(registries, new CompoundTag()));
            tag.putBoolean("Scanning", scanning);
            tag.putBoolean("RepCommitted", repCommitted);
            tag.putString("ScanKey", scanKey);
            tag.putString("RepKey", repKey);
            tag.putInt("Progress", progress);
            tag.putInt("TotalTicks", totalTicks);
            tag.putLong("EuPaid", euPaid);
            tag.putLong("EuNeed", euNeed);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            loading = true;
            try {
                super.loadAdditional(tag, registries);
                readSavedExtra(tag);
                CompoundTag inv = tag.getCompound("Inventory").copy();
                inv.putInt("Size", 6);
                itemInventory.deserializeNBT(registries, inv);
                matterTank.readFromNBT(registries, tag.getCompound("MatterTank"));
                importSavedTanks(matterTank.getFluid().copy(), FluidStack.EMPTY);

                resetJob();
                scanning = tag.getBoolean("Scanning");
                repCommitted = !scanning && tag.getBoolean("RepCommitted");
                scanKey = tag.getString("ScanKey");
                repKey = tag.getString("RepKey");
                totalTicks = tag.getInt("TotalTicks");
                euNeed = tag.getLong("EuNeed");
                if ((!scanning && !repCommitted) || totalTicks < 4 || totalTicks > 100_000
                        || euNeed <= 0L || euNeed > Long.MAX_VALUE / totalTicks
                        || (scanning && ReplicatorCatalogSC.costOfKey(scanKey) == null)
                        || (repCommitted && (!patterns.contains(repKey)
                        || ReplicatorCatalogSC.costOfKey(repKey) == null))) {
                    resetJob();
                    return;
                }
                progress = Math.clamp(tag.getInt("Progress"), 0, totalTicks);
                euPaid = Math.clamp(tag.getLong("EuPaid"), 0L, euNeed);
                if (euPaid < euNeed * progress / totalTicks)
                    resetJob();
            } finally {
                loading = false;
            }
        }

        public ItemStackHandler getItemInventory() { return itemInventory; }
        public IItemHandler getAutomationItemHandler() { return automationItems; }
        public FluidTank getMatterTank() { return matterTank; }
        public List<String> getPatterns() { return List.copyOf(patterns); }
        public String getSelectedKey() { return selectedKey; }
        public int getRunMode() { return runMode; }
        public int getProgress() { return progress; }
        public int getTotalTicks() { return totalTicks; }
        public boolean isScanning() { return scanning; }
        public boolean isReplicating() { return repCommitted; }

        public void setSelectedKey(String key) {
            if (patterns.contains(key) && !selectedKey.equals(key)) {
                selectedKey = key;
                markDirtyAndSync();
            }
        }

        public void selectPatternIndex(int index) {
            if (index >= 0 && index < patterns.size()) setSelectedKey(patterns.get(index));
        }

        public void setRunMode(int mode) {
            int value = Math.clamp(mode, MODE_STOP, MODE_LOOP);
            if (runMode != value) {
                runMode = value;
                markDirtyAndSync();
            }
        }
    }
}
