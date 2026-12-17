package com.sc.menu;

import com.sc.blockentity.BlockEntityCrusherSC;
import com.sc.energy.Tier;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import com.sc.registry.SCSounds;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class CrusherMenu extends AbstractContainerMenu implements ISyncedMenuSC {

    private static final int INPUT_START = 0;
    private static final int INPUT_END = BlockEntityCrusherSC.INPUT_SLOTS;
    private static final int OUTPUT_START = BlockEntityCrusherSC.SLOT_OUTPUT_START;
    private static final int OUTPUT_END = BlockEntityCrusherSC.WORKING_SLOTS;
    private static final int UPGRADE_START = BlockEntityCrusherSC.WORKING_SLOTS;
    private static final int PLAYER_START =
            UPGRADE_START + BlockEntityCrusherSC.UPGRADE_SLOT_COUNT;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final int PLAYER_END = HOTBAR_START + 9;
    private static final int STATE_SIZE = 10;

    private static final Tier[] TIERS = Tier.values();

    private final BlockPos pos;
    private final Player owner;

    @Nullable
    private final BlockEntityCrusherSC crusher;

    @Nullable
    private long[] lastSentState;

    private long syncedEnergy;
    private long syncedMaxEnergy;
    private boolean syncedPowerOn;
    private int syncedRedstoneMode;
    private Tier syncedInputTier = Tier.LV;

    @Nullable
    private Tier syncedLineTier;

    private boolean syncedAcceptsAnyVoltage;
    private int syncedProgress;
    private int syncedTotalTicks;
    private long syncedEuPerTick;

    public CrusherMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntityCrusherSC crusher
    ) {
        this(menuType, containerId, playerInv, crusher.getBlockPos(), crusher);
    }

    public CrusherMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos(), null);
    }

    private CrusherMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntityCrusherSC crusher
    ) {
        super(menuType, containerId);

        this.pos = pos.immutable();
        this.owner = playerInv.player;
        this.crusher = crusher;

        ItemStackHandler workingInv = crusher != null
                ? crusher.getWorkingInventory()
                : new ItemStackHandler(BlockEntityCrusherSC.WORKING_SLOTS);

        var upgradeInv = crusher != null
                ? crusher.getUpgradeInventory()
                : new ItemStackHandler(BlockEntityCrusherSC.UPGRADE_SLOT_COUNT) {
                    @Override
                    public boolean isItemValid(int slot, ItemStack stack) {
                        com.sc.machine.UpgradeType t = com.sc.item.ItemUpgradeSC.typeOf(stack);
                        return t != null && t.forStandardMachines();
                    }
                };

        // 3 input slots (0..2) and 3 output slots (3..5), matching 1.7.10 ContainerMachineSC
        // and the approved Variant 1 (3x3) Crusher GUI layout.
        for (int i = 0; i < BlockEntityCrusherSC.INPUT_SLOTS; i++) {
            final int slotIndex = BlockEntityCrusherSC.SLOT_INPUT_START + i;
            addSlot(new SlotItemHandler(
                    workingInv, slotIndex, 14 + i * 20, 30
            ) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return !stack.isEmpty()
                            && workingInv.isItemValid(slotIndex, stack)
                            && super.mayPlace(stack);
                }
            });
        }

        for (int i = 0; i < BlockEntityCrusherSC.OUTPUT_SLOTS; i++) {
            final int slotIndex = BlockEntityCrusherSC.SLOT_OUTPUT_START + i;
            addSlot(new SlotItemHandler(
                    workingInv, slotIndex, 14 + i * 20, 89
            ) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }

        for (int i = 0; i < BlockEntityCrusherSC.UPGRADE_SLOT_COUNT; i++) {
            final int index = i;

            addSlot(new SlotItemHandler(
                    upgradeInv,
                    index,
                    SCMenuLayout.UPG_X + index * 18,
                    SCMenuLayout.UPG_Y
            ) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return !stack.isEmpty()
                            && upgradeInv.isItemValid(index, stack)
                            && super.mayPlace(stack);
                }
            });
        }

        SCMenuLayout.addPlayerInventory(
                playerInv,
                SCMenuLayout.INV_X,
                SCMenuLayout.INV_Y,
                SCMenuLayout.HOTBAR_Y,
                this::addSlot
        );
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();

        if (crusher == null
                || !(owner instanceof ServerPlayer player)
                || player.containerMenu != this
                || !stillValid(player)) {
            return;
        }

        Tier inputTier = crusher.inputTier();
        Tier lineTier = crusher.strongestAdjacentLineTier();

        long[] state = {
                crusher.getEnergyStored(),
                crusher.getMaxEnergyStored(),
                crusher.isPowerOn() ? 1L : 0L,
                crusher.getRedstoneMode(),
                inputTier.ordinal(),
                lineTier == null ? -1L : lineTier.ordinal(),
                crusher.acceptsAnyVoltage() ? 1L : 0L,
                crusher.getProgressTicks(),
                crusher.getTotalTicks(),
                crusher.getCurrentEuPerTick()
        };

        if (!Arrays.equals(lastSentState, state)) {
            SCNetwork.sendMenuState(
                    player, containerId, state, List.of()
            );

            lastSentState = state;
            applySyncedState(state, List.of());
        }
    }

    @Override
    public void applySyncedState(
            long[] longs,
            List<SimpleFluidContent> fluids
    ) {
        if (longs.length != STATE_SIZE || !fluids.isEmpty()) {
            return;
        }

        if (longs[0] < 0L
                || longs[1] < 0L
                || longs[2] < 0L || longs[2] > 1L
                || longs[3] < 0L || longs[3] > 2L
                || longs[4] < 0L || longs[4] >= TIERS.length
                || longs[5] < -1L || longs[5] >= TIERS.length
                || longs[6] < 0L || longs[6] > 1L
                || longs[7] < 0L || longs[7] > Integer.MAX_VALUE
                || longs[8] < 0L || longs[8] > Integer.MAX_VALUE
                || longs[7] > longs[8]
                || longs[9] < 0L) {
            return;
        }

        syncedEnergy = longs[0];
        syncedMaxEnergy = longs[1];
        syncedPowerOn = longs[2] == 1L;
        syncedRedstoneMode = (int) longs[3];
        syncedInputTier = TIERS[(int) longs[4]];
        syncedLineTier = longs[5] == -1L
                ? null
                : TIERS[(int) longs[5]];
        syncedAcceptsAnyVoltage = longs[6] == 1L;
        syncedProgress = (int) longs[7];
        syncedTotalTicks = (int) longs[8];
        syncedEuPerTick = longs[9];
    }

    @Override
    public void handleClientButton(
            ServerPlayer player,
            BlockPos pos,
            int buttonId,
            int arg
    ) {
        if (crusher == null
                || player != owner
                || player.containerMenu != this
                || player.containerMenu.containerId != containerId
                || !this.pos.equals(pos)
                || arg != 0
                || player.isSpectator()
                || !stillValid(player)
                || !(crusher.getLevel() instanceof ServerLevel level)
                || !level.mayInteract(player, this.pos)) {
            return;
        }

        switch (buttonId) {
            case SCMenuLayout.BTN_POWER -> {
                boolean next = !crusher.isPowerOn();
                crusher.setPowerOn(next);
                SCSounds.playPowerClick(level, this.pos, next);
            }

            case SCMenuLayout.BTN_REDSTONE -> {
                int next = (crusher.getRedstoneMode() + 1) % 3;
                crusher.setRedstoneMode(next);
            }

            default -> {
                return;
            }
        }

        crusher.setChanged();
        broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (player != owner
                || player.isSpectator()
                || index < 0
                || index >= slots.size()
                || !stillValid(player)) {
            return ItemStack.EMPTY;
        }

        Slot source = slots.get(index);

        if (!source.hasItem() || !source.mayPickup(player)) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = source.getItem();
        ItemStack original = stack.copy();

        if (index < PLAYER_START) {
            if (!moveItemStackTo(
                    stack, PLAYER_START, PLAYER_END, true
            )) {
                return ItemStack.EMPTY;
            }
        } else {
            boolean moved = false;
            boolean upgrade = false;

            // Check each destination explicitly, including occupied slots.
            for (int i = UPGRADE_START; i < PLAYER_START; i++) {
                if (slots.get(i).mayPlace(stack)) {
                    upgrade = true;
                    break;
                }
            }

            if (upgrade) {
                moved = moveToValidMachineSlots(
                        stack, UPGRADE_START, PLAYER_START
                );
            } else if (slots.get(INPUT_START).mayPlace(stack)) {
                moved = moveToValidMachineSlots(stack, INPUT_START, INPUT_END);
            }

            if (!moved) {
                if (index < HOTBAR_START) {
                    moved = moveItemStackTo(
                            stack, HOTBAR_START, PLAYER_END, false
                    );
                } else {
                    moved = moveItemStackTo(
                            stack, PLAYER_START, HOTBAR_START, false
                    );
                }
            }

            if (!moved) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            source.setByPlayer(ItemStack.EMPTY);
        } else {
            // Notify ItemStackHandler even after a partial transfer.
            source.setByPlayer(stack.copy());
        }

        source.setChanged();
        source.onTake(player, stack);

        return original;
    }

    private boolean moveToValidMachineSlots(
            ItemStack stack,
            int start,
            int end
    ) {
        boolean moved = false;

        // Merge existing stacks before filling empty slots.
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = start; i < end && !stack.isEmpty(); i++) {
                Slot target = slots.get(i);

                if (!target.mayPlace(stack)) {
                    continue;
                }

                ItemStack existing = target.getItem();

                if (pass == 0 && existing.isEmpty()) {
                    continue;
                }

                if (pass == 1 && !existing.isEmpty()) {
                    continue;
                }

                if (!existing.isEmpty()
                        && !ItemStack.isSameItemSameComponents(
                                existing, stack
                        )) {
                    continue;
                }

                int limit = Math.min(
                        target.getMaxStackSize(stack),
                        stack.getMaxStackSize()
                );

                int amount = Math.min(
                        stack.getCount(),
                        limit - existing.getCount()
                );

                if (amount <= 0) {
                    continue;
                }

                ItemStack replacement = existing.isEmpty()
                        ? stack.copyWithCount(amount)
                        : existing.copyWithCount(existing.getCount() + amount);

                target.setByPlayer(replacement);
                target.setChanged();
                stack.shrink(amount);
                moved = true;
            }
        }

        return moved;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != owner
                || !player.isAlive()
                || !(player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0D)
                || !player.level().hasChunkAt(pos)) {
            return false;
        }

        if (crusher == null) {
            return player.level().isClientSide
                    && player.level().getBlockEntity(pos)
                    instanceof BlockEntityCrusherSC;
        }

        return !crusher.isRemoved()
                && crusher.getLevel() == player.level()
                && player.level().getBlockEntity(pos) == crusher;
    }

    @Override
    public BlockPos getMenuBlockPos() {
        return pos;
    }

    public BlockPos getBlockPos() {
        return pos;
    }

    public long getSyncedEnergy() {
        return syncedEnergy;
    }

    public long getSyncedMaxEnergy() {
        return syncedMaxEnergy;
    }

    public boolean isSyncedPowerOn() {
        return syncedPowerOn;
    }

    public int getSyncedRedstoneMode() {
        return syncedRedstoneMode;
    }

    public Tier getSyncedInputTier() {
        return syncedInputTier;
    }

    @Nullable
    public Tier getSyncedLineTier() {
        return syncedLineTier;
    }

    public boolean isSyncedAcceptsAnyVoltage() {
        return syncedAcceptsAnyVoltage;
    }

    public int getSyncedProgress() {
        return syncedProgress;
    }

    public int getSyncedTotalTicks() {
        return syncedTotalTicks;
    }

    public long getSyncedEuPerTick() {
        return syncedEuPerTick;
    }
}
