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

    public static final int INPUT_SLOTS = 3;
    public static final int OUTPUT_SLOTS = 3;
    public static final int SLOT_INPUT_START = 0;
    public static final int SLOT_INPUT = 0;
    public static final int SLOT_OUTPUT_START = INPUT_SLOTS;
    public static final int SLOT_OUTPUT_PRIMARY = SLOT_OUTPUT_START;
    public static final int SLOT_OUTPUT_SECONDARY = SLOT_OUTPUT_START + 1;
    public static final int SLOT_OUTPUT_TERTIARY = SLOT_OUTPUT_START + 2;
    public static final int WORKING_SLOTS = INPUT_SLOTS + OUTPUT_SLOTS;
    public static final int UPGRADE_SLOT_COUNT = 4;

    private static final int AUTOMATION_INTERVAL = 10;

    private int progressTicks;
    private int totalTicks;
    private long lockedEuPerTick;
    private int lockedInputSlot = -1;
    private boolean working;

    @Nullable
    private ResourceLocation lockedRecipeId;

    private final ItemStackHandler workingInventory =
            new ItemStackHandler(WORKING_SLOTS) {
                @Override
                public boolean isItemValid(int slot, ItemStack stack) {
                    return isInputSlot(slot) && !stack.isEmpty();
                }

                @Override
                protected void onContentsChanged(int slot) {
                    setChanged();
                }
            };

    private static boolean isInputSlot(int slot) {
        return slot >= SLOT_INPUT_START
                && slot < SLOT_INPUT_START + INPUT_SLOTS;
    }

    private static boolean isOutputSlot(int slot) {
        return slot >= SLOT_OUTPUT_START
                && slot < SLOT_OUTPUT_START + OUTPUT_SLOTS;
    }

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
            if (!isInputSlot(slot)) {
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
            if (!isOutputSlot(slot)) {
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
            return isInputSlot(slot)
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
        int activeSlot = -1;
        RecipeHolder<CrusherRecipe> holder = null;

        // First try to continue the currently locked input slot & recipe.
        if (isInputSlot(lockedInputSlot) && lockedRecipeId != null) {
            ItemStack lockedStack = workingInventory.getStackInSlot(lockedInputSlot);
            if (!lockedStack.isEmpty()) {
                RecipeHolder<CrusherRecipe> candidate = level.getRecipeManager()
                        .getRecipeFor(
                                CrusherRecipe.TYPE_INSTANCE,
                                new SingleRecipeInput(lockedStack),
                                level
                        )
                        .orElse(null);
                if (candidate != null
                        && lockedRecipeId.equals(candidate.id())
                        && canFitRecipeOutputs(candidate.value())) {
                    activeSlot = lockedInputSlot;
                    holder = candidate;
                }
            }
        }

        // Otherwise pick the first input slot (0..2) with a runnable recipe.
        if (holder == null) {
            for (int slot = SLOT_INPUT_START;
                    slot < SLOT_INPUT_START + INPUT_SLOTS;
                    slot++) {
                ItemStack input = workingInventory.getStackInSlot(slot);
                if (input.isEmpty()) {
                    continue;
                }
                RecipeHolder<CrusherRecipe> candidate = level.getRecipeManager()
                        .getRecipeFor(
                                CrusherRecipe.TYPE_INSTANCE,
                                new SingleRecipeInput(input),
                                level
                        )
                        .orElse(null);
                if (candidate != null && canFitRecipeOutputs(candidate.value())) {
                    activeSlot = slot;
                    holder = candidate;
                    break;
                }
            }
        }

        if (holder == null || activeSlot < 0) {
            resetOperation();
            return false;
        }

        CrusherRecipe recipe = holder.value();
        ItemStack primary = recipe.primaryOutput();
        ItemStack secondary = recipe.secondaryOutput();

        // A different recipe or input slot must never inherit paid progress.
        if ((lockedRecipeId != null && !lockedRecipeId.equals(holder.id()))
                || (lockedInputSlot >= 0 && lockedInputSlot != activeSlot)) {
            resetOperation();
        }

        if (progressTicks == 0) {
            int oc = upgradeCount(UpgradeType.OVERCLOCKER);

            int duration = UpgradeType.processingTicks(recipe.ticks(), oc);
            long cost = UpgradeType.energyPerTick(recipe.euPerTick(), oc);

            if (totalTicks != duration
                    || lockedEuPerTick != cost
                    || lockedInputSlot != activeSlot
                    || !holder.id().equals(lockedRecipeId)) {
                totalTicks = duration;
                lockedEuPerTick = cost;
                lockedInputSlot = activeSlot;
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
                    activeSlot,
                    recipe.inputCount(),
                    false
            );

            insertOutputAny(primary);

            if (!secondary.isEmpty()
                    && level.random.nextFloat() < recipe.secondaryChance()) {
                insertOutputAny(secondary);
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
                && lockedInputSlot == -1
                && lockedRecipeId == null) {
            return;
        }

        progressTicks = 0;
        totalTicks = 0;
        lockedEuPerTick = 0L;
        lockedInputSlot = -1;
        lockedRecipeId = null;

        setChanged();
    }

    private boolean canFitRecipeOutputs(CrusherRecipe recipe) {
        ItemStack[] simulated = new ItemStack[OUTPUT_SLOTS];
        for (int i = 0; i < OUTPUT_SLOTS; i++) {
            simulated[i] = workingInventory.getStackInSlot(SLOT_OUTPUT_START + i).copy();
        }

        if (!simulateInsertOutput(simulated, recipe.primaryOutput())) {
            return false;
        }

        ItemStack secondary = recipe.secondaryOutput();
        if (recipe.secondaryChance() > 0.0F && !secondary.isEmpty()) {
            return simulateInsertOutput(simulated, secondary);
        }

        return true;
    }

    private boolean simulateInsertOutput(ItemStack[] simulated, ItemStack result) {
        if (result.isEmpty()) {
            return true;
        }

        int remaining = result.getCount();

        // First merge into matching non-full output stacks.
        for (int i = 0; i < OUTPUT_SLOTS && remaining > 0; i++) {
            ItemStack existing = simulated[i];
            if (existing.isEmpty()
                    || !ItemStack.isSameItemSameComponents(existing, result)) {
                continue;
            }
            int limit = Math.min(
                    workingInventory.getSlotLimit(SLOT_OUTPUT_START + i),
                    result.getMaxStackSize()
            );
            int space = limit - existing.getCount();
            if (space > 0) {
                int add = Math.min(remaining, space);
                existing.grow(add);
                remaining -= add;
            }
        }

        // Then place any remainder into empty output slots.
        for (int i = 0; i < OUTPUT_SLOTS && remaining > 0; i++) {
            if (!simulated[i].isEmpty()) {
                continue;
            }
            int limit = Math.min(
                    workingInventory.getSlotLimit(SLOT_OUTPUT_START + i),
                    result.getMaxStackSize()
            );
            int add = Math.min(remaining, limit);
            if (add > 0) {
                simulated[i] = result.copyWithCount(add);
                remaining -= add;
            }
        }

        return remaining <= 0;
    }

    private void insertOutputAny(ItemStack result) {
        if (result.isEmpty()) {
            return;
        }

        int remaining = result.getCount();

        for (int i = 0; i < OUTPUT_SLOTS && remaining > 0; i++) {
            int slot = SLOT_OUTPUT_START + i;
            ItemStack existing = workingInventory.getStackInSlot(slot);
            if (existing.isEmpty()
                    || !ItemStack.isSameItemSameComponents(existing, result)) {
                continue;
            }
            int limit = Math.min(
                    workingInventory.getSlotLimit(slot),
                    result.getMaxStackSize()
            );
            int space = limit - existing.getCount();
            if (space > 0) {
                int add = Math.min(remaining, space);
                ItemStack merged = existing.copy();
                merged.grow(add);
                workingInventory.setStackInSlot(slot, merged);
                remaining -= add;
            }
        }

        for (int i = 0; i < OUTPUT_SLOTS && remaining > 0; i++) {
            int slot = SLOT_OUTPUT_START + i;
            if (!workingInventory.getStackInSlot(slot).isEmpty()) {
                continue;
            }
            int limit = Math.min(
                    workingInventory.getSlotLimit(slot),
                    result.getMaxStackSize()
            );
            int add = Math.min(remaining, limit);
            if (add > 0) {
                workingInventory.setStackInSlot(slot, result.copyWithCount(add));
                remaining -= add;
            }
        }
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

    private boolean hasAnyOutput() {
        for (int i = 0; i < OUTPUT_SLOTS; i++) {
            if (!workingInventory.getStackInSlot(SLOT_OUTPUT_START + i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void ejectOutputs(ServerLevel level) {
        for (Direction side : Direction.values()) {
            if (!hasAnyOutput()) {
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

            for (int i = 0; i < OUTPUT_SLOTS; i++) {
                ejectSlot(target, SLOT_OUTPUT_START + i);
            }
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

    private boolean hasInputSpace() {
        for (int i = 0; i < INPUT_SLOTS; i++) {
            int slot = SLOT_INPUT_START + i;
            ItemStack current = workingInventory.getStackInSlot(slot);
            if (current.isEmpty()
                    || current.getCount() < Math.min(
                            current.getMaxStackSize(),
                            workingInventory.getSlotLimit(slot)
                    )) {
                return true;
            }
        }
        return false;
    }

    private int findTargetInputSlot(ItemStack candidate) {
        // First prefer merging into a matching non-full input slot.
        for (int i = 0; i < INPUT_SLOTS; i++) {
            int slot = SLOT_INPUT_START + i;
            ItemStack existing = workingInventory.getStackInSlot(slot);
            if (!existing.isEmpty()
                    && ItemStack.isSameItemSameComponents(existing, candidate)) {
                ItemStack simRem = workingInventory.insertItem(slot, candidate, true);
                if (simRem.getCount() < candidate.getCount()) {
                    return slot;
                }
            }
        }
        // Then fall back to the first empty input slot.
        for (int i = 0; i < INPUT_SLOTS; i++) {
            int slot = SLOT_INPUT_START + i;
            if (workingInventory.getStackInSlot(slot).isEmpty()) {
                ItemStack simRem = workingInventory.insertItem(slot, candidate, true);
                if (simRem.getCount() < candidate.getCount()) {
                    return slot;
                }
            }
        }
        return -1;
    }

    private void pullInputs(ServerLevel level) {
        for (Direction side : Direction.values()) {
            if (!hasInputSpace()) {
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

                int targetSlot = findTargetInputSlot(candidate);
                if (targetSlot < 0) {
                    continue;
                }

                ItemStack simulatedRemainder = workingInventory.insertItem(
                        targetSlot,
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
                            targetSlot,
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
        tag.putInt("LockedInputSlot", lockedInputSlot);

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

        int savedSize = inventoryTag.getInt("Size");
        if (savedSize == 3) {
            // Migrate legacy 3-slot crusher saves (0=in, 1=out1, 2=out2) to 6-slot (0..2=in, 3..5=out).
            ItemStackHandler legacy = new ItemStackHandler(3);
            legacy.deserializeNBT(registries, inventoryTag);
            for (int i = 0; i < WORKING_SLOTS; i++) {
                workingInventory.setStackInSlot(i, ItemStack.EMPTY);
            }
            workingInventory.setStackInSlot(SLOT_INPUT, legacy.getStackInSlot(0));
            workingInventory.setStackInSlot(SLOT_OUTPUT_PRIMARY, legacy.getStackInSlot(1));
            workingInventory.setStackInSlot(SLOT_OUTPUT_SECONDARY, legacy.getStackInSlot(2));
        } else {
            // Keep the working inventory layout fixed across save versions.
            inventoryTag.putInt("Size", WORKING_SLOTS);
            workingInventory.deserializeNBT(registries, inventoryTag);
        }

        progressTicks = Math.max(0, tag.getInt("ProgressTicks"));
        totalTicks = Math.max(0, tag.getInt("TotalTicks"));

        lockedEuPerTick = Math.clamp(
                tag.getLong("LockedEuPerTick"),
                0L,
                Long.MAX_VALUE / 2L
        );

        lockedInputSlot = tag.contains("LockedInputSlot", Tag.TAG_INT)
                ? tag.getInt("LockedInputSlot")
                : (progressTicks > 0 ? SLOT_INPUT : -1);

        lockedRecipeId = tag.contains("LockedRecipeId", Tag.TAG_STRING)
                ? ResourceLocation.tryParse(tag.getString("LockedRecipeId"))
                : null;

        if (totalTicks <= 0
                || lockedEuPerTick <= 0L
                || progressTicks >= totalTicks
                || !isInputSlot(lockedInputSlot)
                || lockedRecipeId == null) {
            progressTicks = 0;
            totalTicks = 0;
            lockedEuPerTick = 0L;
            lockedInputSlot = -1;
            lockedRecipeId = null;
        }

        working = false;
    }
}
