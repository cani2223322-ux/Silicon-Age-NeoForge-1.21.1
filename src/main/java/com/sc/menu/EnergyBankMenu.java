package com.sc.menu;

import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.energy.EnergyBankMathSC;
import com.sc.energy.Tier;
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

    // Wide 316x264 dispatch console layout (matches Tokamak XV / Singular Reactor)
    public static final int BANK_INV_X = 9;
    public static final int BANK_INV_Y = 182;
    public static final int BANK_HOTBAR_Y = 240;

    // 0..12: legacy core fields; 13..15: origin; 16..23: portTiers[0..7];
    // 24: histMax; 25..32: 60s histIn (60 bytes); 33..40: 60s histOut (60 bytes)
    private static final int STATE_SIZE = 41;
    private static final double MAX_DISTANCE_SQR = 144.0D;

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
                BANK_INV_X,
                BANK_INV_Y,
                BANK_HOTBAR_Y,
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
        BlockPos origin = controller.getOrigin();

        long[] state = new long[STATE_SIZE];
        state[0] = controller.getEnergy();
        state[1] = controller.getCapacity();
        state[2] = controller.getSize();
        state[3] = controller.getSmallCells();
        state[4] = controller.getBigCells();
        state[5] = controller.getPortsIn();
        state[6] = controller.getPortsOut();
        state[7] = controller.getNowIn();
        state[8] = controller.getNowOut();
        state[9] = controller.getBadReason();
        state[10] = badPos.getX();
        state[11] = badPos.getY();
        state[12] = badPos.getZ();
        state[13] = origin.getX();
        state[14] = origin.getY();
        state[15] = origin.getZ();

        int tiers = Math.min(8, Tier.values().length);
        for (int i = 0; i < tiers; i++) {
            state[16 + i] = controller.getPortTierPacked(i);
        }

        int head = controller.getHistHead();
        long histMax = 1L;
        for (int ago = 0; ago < EnergyBankMathSC.HISTORY; ago++) {
            int idx = head - 1 - ago;
            histMax = Math.max(histMax, Math.max(controller.getHistIn(idx), controller.getHistOut(idx)));
        }
        state[24] = histMax;
        for (int ago = 0; ago < EnergyBankMathSC.HISTORY; ago++) {
            int idx = head - 1 - ago;
            long vIn = Math.clamp(Math.round(255.0D * controller.getHistIn(idx) / histMax), 0, 255);
            long vOut = Math.clamp(Math.round(255.0D * controller.getHistOut(idx) / histMax), 0, 255);
            int w = ago >> 3;
            int shift = (ago & 7) << 3;
            state[25 + w] |= (vIn << shift);
            state[33 + w] |= (vOut << shift);
        }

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

    public long getSyncedEnergy() { return syncedState[0]; }
    public long getSyncedCapacity() { return syncedState[1]; }

    public int getSyncedSize() {
        long size = syncedState[2];
        return size == 3L || size == 5L || size == 7L ? (int) size : 0;
    }

    public boolean isSyncedFormed() { return getSyncedSize() > 0; }
    public int getSyncedSmallCells() { return Math.clamp(syncedState[3], 0, Integer.MAX_VALUE); }
    public int getSyncedBigCells() { return Math.clamp(syncedState[4], 0, Integer.MAX_VALUE); }
    public int getSyncedPortsIn() { return Math.clamp(syncedState[5], 0, Integer.MAX_VALUE); }
    public int getSyncedPortsOut() { return Math.clamp(syncedState[6], 0, Integer.MAX_VALUE); }
    public long getSyncedNowIn() { return syncedState[7]; }
    public long getSyncedNowOut() { return syncedState[8]; }
    public int getSyncedBadReason() { return Math.clamp(syncedState[9], 0, Integer.MAX_VALUE); }
    public int getSyncedBadX() { return (int) syncedState[10]; }
    public int getSyncedBadY() { return (int) syncedState[11]; }
    public int getSyncedBadZ() { return (int) syncedState[12]; }

    public BlockPos getSyncedBadPos() {
        return new BlockPos(getSyncedBadX(), getSyncedBadY(), getSyncedBadZ());
    }

    public BlockPos getSyncedOrigin() {
        return new BlockPos((int) syncedState[13], (int) syncedState[14], (int) syncedState[15]);
    }

    public int getSyncedPortTierPacked(int tierOrdinal) {
        if (tierOrdinal < 0 || tierOrdinal >= 8) return 0;
        return (int) syncedState[16 + tierOrdinal];
    }

    public long getSyncedHistMax() {
        return Math.max(1L, syncedState[24]);
    }

    public int getSyncedHistInByte(int ago) {
        if (ago < 0 || ago >= EnergyBankMathSC.HISTORY) return 0;
        return (int) ((syncedState[25 + (ago >> 3)] >>> ((ago & 7) << 3)) & 0xFFL);
    }

    public int getSyncedHistOutByte(int ago) {
        if (ago < 0 || ago >= EnergyBankMathSC.HISTORY) return 0;
        return (int) ((syncedState[33 + (ago >> 3)] >>> ((ago & 7) << 3)) & 0xFFL);
    }

    public BlockPos getBlockPos() { return pos; }

    @Override
    public BlockPos getMenuBlockPos() { return pos; }

    @Override
    public void handleClientButton(
            ServerPlayer player,
            BlockPos pos,
            int buttonId,
            int arg
    ) {
        // Read-only telemetry console; tabs and world highlight are client-side.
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
                ? moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false)
                : moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false);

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
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= MAX_DISTANCE_SQR;
    }
}
