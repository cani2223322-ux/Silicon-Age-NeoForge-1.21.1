package com.sc.menu;

import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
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
import org.jetbrains.annotations.Nullable;

public class EnergyBankMenu extends AbstractContainerMenu
        implements ISyncedMenuSC {

    private static final int PLAYER_START = 0;
    private static final int HOTBAR_START = 27;
    private static final int PLAYER_END = 36;

    private static final int STATE_SIZE = 13;
    private static final double MAX_DISTANCE_SQR = 64.0D;

    private final Inventory playerInv;
    private final BlockPos pos;

    @Nullable
    private final BlockEntityEnergyBankControllerSC controller;

    @Nullable
    private long[] lastSentState;

    private long[] syncedState = new long[STATE_SIZE];

    public EnergyBankMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntityEnergyBankControllerSC controller
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                Objects.requireNonNull(controller, "controller").getBlockPos(),
                controller
        );
    }

    public EnergyBankMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos());
    }

    private EnergyBankMenu(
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
                        instanceof BlockEntityEnergyBankControllerSC c
                        ? c : null
        );
    }

    private EnergyBankMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntityEnergyBankControllerSC controller
    ) {
        super(menuType, containerId);

        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.controller = controller;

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
                || controller == null
                || sp.containerMenu != this
                || !stillValid(sp)) {
            return;
        }

        BlockPos badPos = controller.getBadPos();

        long[] state = {
                controller.getEnergy(),
                controller.getCapacity(),
                controller.getSize(),
                controller.getSmallCells(),
                controller.getBigCells(),
                controller.getPortsIn(),
                controller.getPortsOut(),
                controller.getNowIn(),
                controller.getNowOut(),
                controller.getBadReason(),
                badPos.getX(),
                badPos.getY(),
                badPos.getZ()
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

    public long getSyncedCapacity() {
        return syncedState[1];
    }

    public int getSyncedSize() {
        long size = syncedState[2];

        return size == 3L || size == 5L || size == 7L
                ? (int) size : 0;
    }

    public boolean isSyncedFormed() {
        return getSyncedSize() > 0;
    }

    public int getSyncedSmallCells() {
        return Math.clamp(syncedState[3], 0, Integer.MAX_VALUE);
    }

    public int getSyncedBigCells() {
        return Math.clamp(syncedState[4], 0, Integer.MAX_VALUE);
    }

    public int getSyncedPortsIn() {
        return Math.clamp(syncedState[5], 0, Integer.MAX_VALUE);
    }

    public int getSyncedPortsOut() {
        return Math.clamp(syncedState[6], 0, Integer.MAX_VALUE);
    }

    public long getSyncedNowIn() {
        return syncedState[7];
    }

    public long getSyncedNowOut() {
        return syncedState[8];
    }

    public int getSyncedBadReason() {
        return Math.clamp(syncedState[9], 0, Integer.MAX_VALUE);
    }

    public int getSyncedBadX() {
        return (int) syncedState[10];
    }

    public int getSyncedBadY() {
        return (int) syncedState[11];
    }

    public int getSyncedBadZ() {
        return (int) syncedState[12];
    }

    public BlockPos getSyncedBadPos() {
        return new BlockPos(
                getSyncedBadX(),
                getSyncedBadY(),
                getSyncedBadZ()
        );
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
        if (controller == null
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

        // Read-only controller menu. No supported button actions.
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

        boolean moved = index < HOTBAR_START
                ? moveItemStackTo(
                        stack, HOTBAR_START, PLAYER_END, false
                )
                : moveItemStackTo(
                        stack, PLAYER_START, HOTBAR_START, false
                );

        if (!moved || stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            source.setByPlayer(ItemStack.EMPTY);
        } else {
            source.setChanged();
        }

        source.onTake(player, stack);

        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != playerInv.player || !player.isAlive()) {
            return false;
        }

        if (player.level().isClientSide) {
            return true;
        }

        return controller != null
                && !controller.isRemoved()
                && controller.getLevel() == player.level()
                && player.level().hasChunkAt(pos)
                && player.level().getBlockEntity(pos) == controller
                && player.distanceToSqr(Vec3.atCenterOf(pos))
                        <= MAX_DISTANCE_SQR;
    }
}
