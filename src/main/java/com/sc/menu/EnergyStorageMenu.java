package com.sc.menu;

import com.sc.blockentity.BlockEntityChargePadSC;
import com.sc.blockentity.BlockEntityEnergyStorageSC;
import com.sc.energy.Tier;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import com.sc.registry.SCSounds;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class EnergyStorageMenu extends AbstractContainerMenu
        implements ISyncedMenuSC {

    public static final int SLOT_X = 16;
    public static final int CHARGE_Y = 41;
    public static final int DISCHARGE_Y = 85;

    public static final int BTN_PAD_MODE = 3;

    private static final int CHARGE_SLOT = 0;
    private static final int DISCHARGE_SLOT = 1;
    private static final int UPGRADE_START = 2;
    private static final int UPGRADE_END = 6;
    private static final int PLAYER_START = 6;
    private static final int HOTBAR_START = 33;
    private static final int PLAYER_END = 42;

    private static final int STATE_SIZE = 14;
    private static final double MAX_DISTANCE_SQR = 64.0D;
    private static final Tier[] TIERS = Tier.values();

    private final Inventory playerInv;
    private final BlockPos pos;

    @Nullable
    private final BlockEntityEnergyStorageSC storage;

    @Nullable
    private long[] lastSentState;

    private long[] syncedState = new long[STATE_SIZE];

    public EnergyStorageMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntityEnergyStorageSC storage
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                Objects.requireNonNull(storage, "storage").getBlockPos(),
                storage
        );
    }

    public EnergyStorageMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos());
    }

    private EnergyStorageMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                pos,
                playerInv.player.level().getBlockEntity(pos)
                        instanceof BlockEntityEnergyStorageSC s ? s : null
        );
    }

    private EnergyStorageMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntityEnergyStorageSC storage
    ) {
        super(menuType, containerId);

        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.storage = storage;

        IItemHandler itemInv = storage != null
                ? storage.getItemInventory()
                : new ItemStackHandler(2) {
                    @Override
                    public int getSlotLimit(int slot) {
                        return 1;
                    }

                    @Override
                    public boolean isItemValid(int slot, ItemStack stack) {
                        return false;
                    }
                };

        IItemHandler upgradeInv = storage != null
                ? storage.getUpgradeInventory()
                : new ItemStackHandler(4) {
                    @Override
                    public boolean isItemValid(int slot, ItemStack stack) {
                        return false;
                    }
                };

        addSlot(new SlotItemHandler(
                itemInv,
                BlockEntityEnergyStorageSC.SLOT_CHARGE,
                SLOT_X,
                CHARGE_Y
        ));

        addSlot(new SlotItemHandler(
                itemInv,
                BlockEntityEnergyStorageSC.SLOT_DISCHARGE,
                SLOT_X,
                DISCHARGE_Y
        ));

        if (storage != null) {
            syncedState[9] = Math.max(1, storage.getPacketsPerTick());
            syncedState[10] = storage.isChargePad() ? 1L : 0L;
            syncedState[11] = storage.isPadOwnerOnly() ? 1L : 0L;
        } else {
            syncedState[9] = 1L;
        }

        for (int i = 0; i < 4; i++) {
            addSlot(new SlotItemHandler(
                    upgradeInv,
                    i,
                    SCMenuLayout.UPG_X + i * 18,
                    SCMenuLayout.UPG_Y
            ));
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

        if (!(playerInv.player instanceof ServerPlayer sp)
                || storage == null
                || sp.containerMenu != this
                || !stillValid(sp)) {
            return;
        }

        Tier line = storage.strongestAdjacentLineTier();
        long[] state = {
                storage.getEnergyStored(),
                storage.getMaxEnergyStored(),
                storage.isPowerOn() ? 1L : 0L,
                storage.getRedstoneMode(),
                storage.inputTier().ordinal(),
                storage.outputTier().ordinal(),
                storage.acceptsAnyVoltage() ? 1L : 0L,
                storage.getFlowPerTick(),
                storage.getExtraOutputMask(),
                Math.max(1, storage.getPacketsPerTick()),
                storage.isChargePad() ? 1L : 0L,
                storage.isPadOwnerOnly() ? 1L : 0L,
                line == null ? -1L : line.ordinal(),
                storage.getReceivedPerTick()
        };

        if (!Arrays.equals(lastSentState, state)) {
            SCNetwork.sendMenuState(sp, containerId, state, List.of());
            lastSentState = state;
        }
    }

    @Override
    public void applySyncedState(
            long[] longs,
            List<SimpleFluidContent> fluids
    ) {
        if (!playerInv.player.level().isClientSide
                || longs == null
                || longs.length != STATE_SIZE
                || fluids == null
                || !fluids.isEmpty()) {
            return;
        }

        syncedState = longs.clone();
    }

    public long getSyncedEnergy() {
        return syncedState[0];
    }

    public long getSyncedMaxEnergy() {
        return syncedState[1];
    }

    public boolean isSyncedPowerOn() {
        return syncedState[2] == 1L;
    }

    public int getSyncedRedstoneMode() {
        long mode = syncedState[3];
        return mode >= 0L && mode <= 2L ? (int) mode : 0;
    }

    private static Tier tierFromOrdinal(long ordinal) {
        return ordinal >= 0L && ordinal < TIERS.length
                ? TIERS[(int) ordinal]
                : Tier.LV;
    }

    public Tier getSyncedInputTier() {
        return tierFromOrdinal(syncedState[4]);
    }

    public Tier getSyncedOutputTier() {
        return tierFromOrdinal(syncedState[5]);
    }

    public boolean isSyncedAcceptsAnyVoltage() {
        return syncedState[6] == 1L;
    }

    public Tier getSyncedLineTier() {
        long ord = syncedState[12];
        return ord >= 0L && ord < TIERS.length ? TIERS[(int) ord] : null;
    }

    public long getSyncedFlowPerTick() {
        return syncedState[7];
    }

    public long getSyncedReceivedPerTick() {
        return Math.max(0L, syncedState[13]);
    }

    public int getSyncedExtraOutputMask() {
        return (int) (syncedState[8] & 0x3FL);
    }

    public int getSyncedPacketsPerTick() {
        return (int) Math.max(1L, syncedState[9]);
    }

    public boolean isSyncedChargePad() {
        return syncedState[10] == 1L
                || (storage != null && storage.isChargePad());
    }

    public boolean isSyncedPadOwnerOnly() {
        return syncedState[11] == 1L;
    }

    public BlockPos getBlockPos() {
        return pos;
    }

    @Override
    public BlockPos getMenuBlockPos() {
        return pos;
    }

    @Override
    public void handleClientButton(
            ServerPlayer player,
            BlockPos pos,
            int buttonId,
            int arg
    ) {
        if (storage == null
                || !this.pos.equals(pos)
                || player.containerMenu != this
                || player != playerInv.player
                || !stillValid(player)
                || player.isSpectator()
                || !player.mayBuild()
                || !player.level().mayInteract(player, this.pos)
                || arg != 0) {
            return;
        }

        switch (buttonId) {
            case SCMenuLayout.BTN_POWER -> {
                storage.setPowerOn(!storage.isPowerOn());

                SCSounds.playPowerClick(
                        player.serverLevel(),
                        this.pos,
                        storage.isPowerOn()
                );
            }

            case SCMenuLayout.BTN_REDSTONE -> {
                int nextMode = (storage.getRedstoneMode() + 1) % 3;
                storage.setRedstoneMode(nextMode);
            }

            case BTN_PAD_MODE -> {
                if (!(storage instanceof BlockEntityChargePadSC pad)) {
                    return;
                }
                if (pad.hasOwner() && !pad.isOwner(player) && !player.isCreative()) {
                    return;
                }
                pad.setOwnerOnly(!pad.isOwnerOnly());
                SCSounds.playPowerClick(
                        player.serverLevel(),
                        this.pos,
                        !pad.isOwnerOnly()
                );
            }

            default -> {
                return;
            }
        }

        storage.setChanged();
        broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0
                || index >= slots.size()
                || player != playerInv.player
                || !stillValid(player)) {
            return ItemStack.EMPTY;
        }

        Slot source = slots.get(index);

        if (!source.hasItem() || !source.mayPickup(player)) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = source.getItem();
        ItemStack original = stack.copy();

        boolean moved;

        if (index < PLAYER_START) {
            moved = moveItemStackTo(
                    stack,
                    PLAYER_START,
                    PLAYER_END,
                    true
            );
        } else {
            moved = moveToUpgradeSlots(stack);

            if (!moved) {
                moved = moveToEnergySlot(stack, CHARGE_SLOT)
                        || moveToEnergySlot(stack, DISCHARGE_SLOT);
            }

            if (!moved) {
                moved = index < HOTBAR_START
                        ? moveItemStackTo(
                                stack, HOTBAR_START, PLAYER_END, false
                        )
                        : moveItemStackTo(
                                stack, PLAYER_START, HOTBAR_START, false
                        );
            }
        }

        if (!moved || stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            source.setByPlayer(ItemStack.EMPTY);
        } else if (index < PLAYER_START) {
            source.set(stack.copy());
        } else {
            source.setChanged();
        }

        source.onTake(player, stack);

        return original;
    }

    private boolean moveToEnergySlot(ItemStack stack, int index) {
        Slot target = slots.get(index);

        return !target.hasItem()
                && target.mayPlace(stack)
                && moveItemStackTo(stack, index, index + 1, false);
    }

    private boolean moveToUpgradeSlots(ItemStack stack) {
        boolean moved = false;

        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = UPGRADE_START;
                    i < UPGRADE_END && !stack.isEmpty();
                    i++) {

                Slot target = slots.get(i);
                boolean occupied = target.hasItem();

                if (occupied != (pass == 0)
                        || !target.mayPlace(stack)) {
                    continue;
                }

                if (occupied && !ItemStack.isSameItemSameComponents(
                        target.getItem(), stack
                )) {
                    continue;
                }

                int before = stack.getCount();

                if (moveItemStackTo(stack, i, i + 1, false)
                        && stack.getCount() < before) {
                    moved = true;

                    if (occupied) {
                        target.set(target.getItem().copy());
                    }
                }
            }
        }

        return moved;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != playerInv.player || !player.isAlive()) {
            return false;
        }

        if (player.level().isClientSide) {
            return true;
        }

        return storage != null
                && !storage.isRemoved()
                && storage.getLevel() == player.level()
                && player.level().hasChunkAt(pos)
                && player.level().getBlockEntity(pos) == storage
                && (!(storage instanceof BlockEntityChargePadSC pad) || pad.canAccessGui(player))
                && player.distanceToSqr(Vec3.atCenterOf(pos))
                        <= MAX_DISTANCE_SQR;
    }
}
