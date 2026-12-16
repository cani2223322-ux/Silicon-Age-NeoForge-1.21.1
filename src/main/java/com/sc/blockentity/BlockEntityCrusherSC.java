package com.sc.blockentity;

import com.sc.energy.Tier;
import com.sc.machine.UpgradeType;
import com.sc.recipe.CrusherRecipe;
import com.sc.registry.SCSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public class BlockEntityCrusherSC extends BlockEntityEnergyBase {

    public static final int SLOT_INPUT = 0;
    public static final int SLOT_OUTPUT_PRIMARY = 1;
    public static final int SLOT_OUTPUT_SECONDARY = 2;
    public static final int WORKING_SLOTS = 3;
    public static final int UPGRADE_SLOT_COUNT = 4;

    private static final int AUTOMATION_INTERVAL = 10;

    private int progressTicks;
    private int totalTicks;
    private long lockedEuPerTick;
    private boolean working;

    @Nullable
    private ResourceLocation lockedRecipeId;

    private final ItemStackHandler workingInventory =
            new ItemStackHandler(WORKING_SLOTS) {
                @Override
                public boolean isItemValid(int slot, ItemStack stack) {
                    return slot == SLOT_INPUT && !stack.isEmpty();
                }

                @Override
                protected void onContentsChanged(int slot) {
                    setChanged();
                }
            };

    private final IItemHandler automationItemHandler = new IItemHandler() {
        @Override
        public int getSlots() {
            return WORKING_SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return workingInventory.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(
                int slot,
                ItemStack stack,
                boolean simulate
        ) {
            if (slot != SLOT_INPUT) {
                return stack;
            }

            return workingInventory.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(
                int slot,
                int amount,
                boolean simulate
        ) {
            if (slot != SLOT_OUTPUT_PRIMARY
                    && slot != SLOT_OUTPUT_SECONDARY) {
                return ItemStack.EMPTY;
            }

            return workingInventory.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return workingInventory.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == SLOT_INPUT
                    && workingInventory.isItemValid(slot, stack);
        }
    };

    public BlockEntityCrusherSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(type, pos, state, Tier.LV, UPGRADE_SLOT_COUNT);
    }

    public ItemStackHandler getWorkingInventory() {
        return workingInventory;
    }

    public IItemHandler getAutomationItemHandler() {
        return automationItemHandler;
    }

    public int getProgressTicks() {
        return progressTicks;
    }

    public int getTotalTicks() {
        return totalTicks;
    }

    public long getCurrentEuPerTick() {
        return lockedEuPerTick;
    }

    public boolean isWorking() {
        return level != null && level.isClientSide
                ? getBlockState().getValue(BlockStateProperties.LIT)
                : working;
    }

    @Override
    public boolean isEnergySink(@Nullable Direction side) {
        return true;
    }

    @Override
    public boolean isEnergySource(@Nullable Direction side) {
        return false;
    }

    @Override
    protected long minimumWorkingBuffer() {
        return Math.max(
                baseTier.getBuffer(),
                lockedEuPerTick > 0L ? lockedEuPerTick * 2L : 16L
        );
    }

    public int comparatorLevel() {
        return totalTicks <= 0 || progressTicks <= 0
                ? 0
                : 1 + (int) ((long) progressTicks * 14L
                        / Math.max(1, totalTicks));
    }

    public static void serverTick(
            Level level,
            BlockPos pos,
            BlockState state,
            BlockEntityCrusherSC be
    ) {
        if (!(level instanceof ServerLevel sl) || be.isRemoved()) {
            return;
        }

        int previousSignal = be.comparatorLevel();
        boolean active = false;

        if (be.isEffectivePowerOn()) {
            if (sl.getGameTime() % AUTOMATION_INTERVAL == 0L) {
                if (be.upgradeCount(UpgradeType.EJECTOR) > 0) {
                    be.ejectOutputs(sl);
                }

                if (be.upgradeCount(UpgradeType.PULLER) > 0) {
                    be.pullInputs(sl);
                }
            }

            active = be.processTick(sl);
        }

        be.working = active;

        if (state.getValue(BlockStateProperties.LIT) != active) {
            sl.setBlock(
                    pos,
                    state.setValue(BlockStateProperties.LIT, active),
                    Block.UPDATE_CLIENTS
            );
        }

        if (previousSignal != be.comparatorLevel()) {
            sl.updateNeighbourForOutputSignal(pos, state.getBlock());
        }
    }

    private boolean processTick(ServerLevel level) {
        ItemStack input = workingInventory.getStackInSlot(SLOT_INPUT);

        if (input.isEmpty()) {
            resetOperation();
            return false;
        }

        RecipeHolder<CrusherRecipe> holder = level.getRecipeManager()
                .getRecipeFor(
                        CrusherRecipe.TYPE_INSTANCE,
                        new SingleRecipeInput(input),
                        level
                )
                .orElse(null);

        if (holder == null) {
            resetOperation();
            return false;
        }

        CrusherRecipe recipe = holder.value();

        ItemStack primary = recipe.primaryOutput();
        ItemStack secondary = recipe.secondaryOutput();

        if (!canFitOutput(SLOT_OUTPUT_PRIMARY, primary)
                || (recipe.secondaryChance() > 0.0F
                    && !secondary.isEmpty()
                    && !canFitOutput(SLOT_OUTPUT_SECONDARY, secondary))) {
            resetOperation();
            return false;
        }

        // A different recipe must never inherit paid progress.
        if (lockedRecipeId != null
                && !lockedRecipeId.equals(holder.id())) {
            resetOperation();
        }

        if (progressTicks == 0) {
            int oc = upgradeCount(UpgradeType.OVERCLOCKER);

            int duration = UpgradeType.processingTicks(recipe.ticks(), oc);
            long cost = UpgradeType.energyPerTick(recipe.euPerTick(), oc);

            if (totalTicks != duration
                    || lockedEuPerTick != cost
                    || !holder.id().equals(lockedRecipeId)) {
                totalTicks = duration;
                lockedEuPerTick = cost;
                lockedRecipeId = holder.id();
                setChanged();
            }
        }

        if (energyStored < lockedEuPerTick) {
            return false;
        }

        consumeEnergyInternal(lockedEuPerTick);
        progressTicks++;

        SCSounds.playLoop(
                level,
                worldPosition,
                SCSounds.MACHINE_GRIND,
                SoundSource.BLOCKS,
                0.5F,
                1.0F
        );

        if (progressTicks >= totalTicks) {
            workingInventory.extractItem(
                    SLOT_INPUT,
                    recipe.inputCount(),
                    false
            );

            insertOutput(SLOT_OUTPUT_PRIMARY, primary);

            if (!secondary.isEmpty()
                    && level.random.nextFloat() < recipe.secondaryChance()) {
                insertOutput(SLOT_OUTPUT_SECONDARY, secondary);
            }

            level.playSound(
                    null,
                    worldPosition,
                    SCSounds.MACHINE_DONE.get(),
                    SoundSource.BLOCKS,
                    0.4F,
                    1.0F
            );

            resetOperation();
        }

        setChanged();
        return true;
    }

    private void resetOperation() {
        if (progressTicks == 0
                && totalTicks == 0
                && lockedEuPerTick == 0L
                && lockedRecipeId == null) {
            return;
        }

        progressTicks = 0;
        totalTicks = 0;
        lockedEuPerTick = 0L;
        lockedRecipeId = null;

        setChanged();
    }

    private boolean canFitOutput(int slot, ItemStack result) {
        if (result.isEmpty()) {
            return true;
        }

        ItemStack existing = workingInventory.getStackInSlot(slot);

        int limit = Math.min(
                workingInventory.getSlotLimit(slot),
                result.getMaxStackSize()
        );

        if (existing.isEmpty()) {
            return result.getCount() <= limit;
        }

        return ItemStack.isSameItemSameComponents(existing, result)
                && result.getCount() <= limit - existing.getCount();
    }

    private void insertOutput(int slot, ItemStack result) {
        if (result.isEmpty()) {
            return;
        }

        ItemStack existing = workingInventory.getStackInSlot(slot);

        if (existing.isEmpty()) {
            workingInventory.setStackInSlot(slot, result.copy());
            return;
        }

        ItemStack merged = existing.copy();
        merged.grow(result.getCount());

        workingInventory.setStackInSlot(slot, merged);
    }

    private void ejectOutputs(ServerLevel level) {
        for (Direction side : Direction.values()) {
            if (workingInventory.getStackInSlot(SLOT_OUTPUT_PRIMARY).isEmpty()
                    && workingInventory.getStackInSlot(
                            SLOT_OUTPUT_SECONDARY
                    ).isEmpty()) {
                return;
            }

            BlockPos neighbor = worldPosition.relative(side);

            if (!level.hasChunkAt(neighbor)) {
                continue;
            }

            IItemHandler target = level.getCapability(
                    Capabilities.ItemHandler.BLOCK,
                    neighbor,
                    side.getOpposite()
            );

            if (target == null
                    || target == automationItemHandler
                    || target == workingInventory) {
                continue;
            }

            ejectSlot(target, SLOT_OUTPUT_PRIMARY);
            ejectSlot(target, SLOT_OUTPUT_SECONDARY);
        }
    }

    private void ejectSlot(IItemHandler target, int slot) {
        ItemStack available = workingInventory.getStackInSlot(slot);

        if (available.isEmpty()) {
            return;
        }

        ItemStack simulatedRemainder = ItemHandlerHelper.insertItemStacked(
                target,
                available.copy(),
                true
        );

        int transferable = available.getCount()
                - simulatedRemainder.getCount();

        if (transferable <= 0) {
            return;
        }

        ItemStack extracted = workingInventory.extractItem(
                slot,
                transferable,
                false
        );

        if (extracted.isEmpty()) {
            return;
        }

        ItemStack remainder = ItemHandlerHelper.insertItemStacked(
                target,
                extracted,
                false
        );

        if (!remainder.isEmpty()) {
            insertOutput(slot, remainder);
        }
    }

    private void pullInputs(ServerLevel level) {
        for (Direction side : Direction.values()) {
            ItemStack current = workingInventory.getStackInSlot(SLOT_INPUT);

            if (!current.isEmpty()
                    && current.getCount() >= Math.min(
                            current.getMaxStackSize(),
                            workingInventory.getSlotLimit(SLOT_INPUT)
                    )) {
                return;
            }

            BlockPos neighbor = worldPosition.relative(side);

            if (!level.hasChunkAt(neighbor)) {
                continue;
            }

            IItemHandler source = level.getCapability(
                    Capabilities.ItemHandler.BLOCK,
                    neighbor,
                    side.getOpposite()
            );

            if (source == null
                    || source == automationItemHandler
                    || source == workingInventory) {
                continue;
            }

            for (int slot = 0; slot < source.getSlots(); slot++) {
                ItemStack candidate = source.extractItem(
                        slot,
                        workingInventory.getSlotLimit(SLOT_INPUT),
                        true
                );

                if (candidate.isEmpty()) {
                    continue;
                }

                ItemStack simulatedRemainder = workingInventory.insertItem(
                        SLOT_INPUT,
                        candidate,
                        true
                );

                int transferable = candidate.getCount()
                        - simulatedRemainder.getCount();

                if (transferable <= 0) {
                    continue;
                }

                // Allow partial batches for recipes requiring multiple items.
                if (!isCrusherIngredient(level, candidate)) {
                    continue;
                }

                ItemStack extracted = source.extractItem(
                        slot,
                        transferable,
                        false
                );

                if (extracted.isEmpty()) {
                    continue;
                }

                ItemStack remainder;

                if (ItemStack.isSameItemSameComponents(extracted, candidate)) {
                    remainder = workingInventory.insertItem(
                            SLOT_INPUT,
                            extracted,
                            false
                    );
                } else {
                    remainder = extracted;
                }

                if (!remainder.isEmpty()) {
                    remainder = source.insertItem(slot, remainder, false);

                    if (!remainder.isEmpty()) {
                        remainder = ItemHandlerHelper.insertItemStacked(
                                source,
                                remainder,
                                false
                        );
                    }

                    if (!remainder.isEmpty()) {
                        Containers.dropItemStack(
                                level,
                                worldPosition.getX() + 0.5D,
                                worldPosition.getY() + 0.5D,
                                worldPosition.getZ() + 0.5D,
                                remainder
                        );
                    }
                }

                return;
            }
        }
    }

    private boolean isCrusherIngredient(ServerLevel level, ItemStack stack) {
        int maximumCount = Math.min(
                workingInventory.getSlotLimit(SLOT_INPUT),
                stack.getMaxStackSize()
        );

        ItemStack probe = stack.copyWithCount(maximumCount);

        return level.getRecipeManager()
                .getRecipeFor(
                        CrusherRecipe.TYPE_INSTANCE,
                        new SingleRecipeInput(probe),
                        level
                )
                .isPresent();
    }

    @Override
    public void dropLooseWorkingInventory(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }

        for (int i = 0; i < WORKING_SLOTS; i++) {
            ItemStack stack = workingInventory.getStackInSlot(i);

            if (stack.isEmpty()) {
                continue;
            }

            workingInventory.setStackInSlot(i, ItemStack.EMPTY);

            Containers.dropItemStack(
                    level,
                    pos.getX() + 0.5D,
                    pos.getY() + 0.5D,
                    pos.getZ() + 0.5D,
                    stack
            );
        }

        resetOperation();
        working = false;
        setChanged();
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);

        tag.put(
                "WorkingInventory",
                workingInventory.serializeNBT(registries)
        );

        tag.putInt("ProgressTicks", progressTicks);
        tag.putInt("TotalTicks", totalTicks);
        tag.putLong("LockedEuPerTick", lockedEuPerTick);

        if (lockedRecipeId != null) {
            tag.putString("LockedRecipeId", lockedRecipeId.toString());
        }
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);

        CompoundTag inventoryTag = tag.contains(
                "WorkingInventory",
                Tag.TAG_COMPOUND
        )
                ? tag.getCompound("WorkingInventory").copy()
                : new CompoundTag();

        // Keep the working inventory layout fixed across save versions.
        inventoryTag.putInt("Size", WORKING_SLOTS);
        workingInventory.deserializeNBT(registries, inventoryTag);

        progressTicks = Math.max(0, tag.getInt("ProgressTicks"));
        totalTicks = Math.max(0, tag.getInt("TotalTicks"));

        lockedEuPerTick = Math.clamp(
                tag.getLong("LockedEuPerTick"),
                0L,
                Long.MAX_VALUE / 2L
        );

        lockedRecipeId = tag.contains("LockedRecipeId", Tag.TAG_STRING)
                ? ResourceLocation.tryParse(tag.getString("LockedRecipeId"))
                : null;

        if (totalTicks <= 0
                || lockedEuPerTick <= 0L
                || progressTicks >= totalTicks
                || lockedRecipeId == null) {
            progressTicks = 0;
            totalTicks = 0;
            lockedEuPerTick = 0L;
            lockedRecipeId = null;
        }

        working = false;
    }
}
