package com.sc.menu;

import com.sc.blockentity.BlockEntityEnergyConverterSC;
import com.sc.energy.Tier;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import com.sc.registry.SCSounds;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class EnergyConverterMenu extends AbstractContainerMenu
        implements ISyncedMenuSC {

    public static final int BTN_CONV_DIR = 10;
    public static final int BTN_SIDE_MODE_BASE = 20;
    public static final int BTN_SIDE_BUF_BASE = 30;

    private static final int PLAYER_START = 7;
    private static final int HOTBAR_START = 34;
    private static final int PLAYER_END = 43;
    private static final int SIDE_MODE_START = 11;
    private static final int SIDE_BUFFER_START = 17;
    private static final int STATE_SIZE = 24;
    private static final double MAX_DISTANCE_SQR = 64.0D;

    private static final Tier[] TIERS = Tier.values();
    private static final Direction[] DIRECTIONS = Direction.values();

    private final Inventory playerInv;
    private final BlockPos pos;

    @Nullable
    private final BlockEntityEnergyConverterSC be;

    @Nullable
    private long[] lastSentState;

    private long[] syncedState = new long[STATE_SIZE];

    public EnergyConverterMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntityEnergyConverterSC be
    ) {
        this(menuType, containerId, playerInv,
                Objects.requireNonNull(be, "be").getBlockPos(), be);
    }

    public EnergyConverterMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos());
    }

    private EnergyConverterMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos
    ) {
        this(menuType, containerId, playerInv, pos,
                playerInv.player.level().getBlockEntity(pos)
                        instanceof BlockEntityEnergyConverterSC converter
                        ? converter : null);
    }

    private EnergyConverterMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntityEnergyConverterSC be
    ) {
        super(menuType, containerId);

        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.be = be;

        ItemStackHandler charge = be != null
                ? be.getChargeInventory()
                : new ItemStackHandler(1) {
                    @Override
                    public int getSlotLimit(int slot) {
                        return 1;
                    }
                };

        ItemStackHandler modules = be != null
                ? be.getModuleInventory()
                : new ItemStackHandler(6);

        addSlot(new SlotItemHandler(charge, 0, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y));

        if (be != null) {
            syncedState[6] = be.outputTier().ordinal();
            syncedState[7] = be.getConversionDir();
            syncedState[8] = be.effectiveLossPercent();
        }

        for (int i = 0; i < 6; i++) {
            addSlot(new SlotItemHandler(
                    modules, i,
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
                || be == null
                || sp.containerMenu != this
                || !stillValid(sp)) {
            return;
        }

        long[] state = new long[STATE_SIZE];

        state[0] = be.getEnergyStored();
        state[1] = be.getMaxEnergyStored();
        state[2] = be.getFeStored();
        state[3] = be.getMaxFeStored();
        state[4] = be.isPowerOn() ? 1L : 0L;
        state[5] = be.getRedstoneMode();
        state[6] = be.outputTier().ordinal();
        state[7] = be.getConversionDir();
        state[8] = be.effectiveLossPercent();
        state[9] = be.getConvEuPerTick();
        state[10] = be.getConvFePerTick();

        for (Direction direction : DIRECTIONS) {
            int i = direction.ordinal();
            state[SIDE_MODE_START + i] = be.getSideMode(direction);
            state[SIDE_BUFFER_START + i] = be.getSideBuffer(direction);
        }
        Tier line = be.strongestAdjacentLineTier();
        state[23] = line == null ? -1L : line.ordinal();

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

    public long getSyncedEu() {
        return syncedState[0];
    }

    public long getSyncedMaxEu() {
        return syncedState[1];
    }

    public long getSyncedFe() {
        return syncedState[2];
    }

    public Tier getSyncedLineTier() {
        long ord = syncedState[23];
        Tier[] vals = Tier.values();
        return ord >= 0L && ord < vals.length ? vals[(int) ord] : null;
    }

    public long getSyncedMaxFe() {
        return syncedState[3];
    }

    public boolean isSyncedPowerOn() {
        return syncedState[4] == 1L;
    }

    public int getSyncedRedstoneMode() {
        return syncedMode(5);
    }

    public Tier getSyncedTier() {
        long ordinal = syncedState[6];
        return ordinal >= 0L && ordinal < TIERS.length
                ? TIERS[(int) ordinal] : Tier.HV;
    }

    public int getSyncedConversionDir() {
        return syncedMode(7);
    }

    public int getSyncedLossPct() {
        return Math.clamp(syncedState[8], 0, 100);
    }

    public long getSyncedConvEuPerTick() {
        return syncedState[9];
    }

    public long getSyncedConvFePerTick() {
        return syncedState[10];
    }

    public int getSyncedSideMode(Direction direction) {
        return syncedMode(SIDE_MODE_START + direction.ordinal());
    }

    public int getSyncedSideBuffer(Direction direction) {
        return syncedMode(SIDE_BUFFER_START + direction.ordinal());
    }

    private int syncedMode(int index) {
        long value = syncedState[index];
        return value >= 0L && value <= 2L ? (int) value : 0;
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
        if (be == null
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
                be.setPowerOn(!be.isPowerOn());
                SCSounds.playPowerClick(
                        player.serverLevel(), this.pos, be.isPowerOn());
            }
            case SCMenuLayout.BTN_REDSTONE ->
                    be.setRedstoneMode((be.getRedstoneMode() + 1) % 3);
            case BTN_CONV_DIR -> be.cycleConversionDir();
            default -> {
                if (buttonId >= BTN_SIDE_MODE_BASE
                        && buttonId < BTN_SIDE_MODE_BASE + DIRECTIONS.length) {
                    be.cycleSideMode(Direction.from3DDataValue(
                            buttonId - BTN_SIDE_MODE_BASE));
                } else if (buttonId >= BTN_SIDE_BUF_BASE
                        && buttonId < BTN_SIDE_BUF_BASE + DIRECTIONS.length) {
                    be.cycleSideBuffer(Direction.from3DDataValue(
                            buttonId - BTN_SIDE_BUF_BASE));
                } else {
                    return;
                }
            }
        }

        be.setChanged();
        broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()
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
            moved = moveItemStackTo(stack, PLAYER_START, PLAYER_END, true);
        } else {
            moved = moveToMachine(stack);

            if (!moved) {
                moved = index < HOTBAR_START
                        ? moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false)
                        : moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false);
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

    private boolean moveToMachine(ItemStack stack) {
        int initialCount = stack.getCount();

        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = 0; i < PLAYER_START && !stack.isEmpty(); i++) {
                Slot target = slots.get(i);

                if (target.hasItem() != (pass == 0)
                        || !target.mayPlace(stack)) {
                    continue;
                }

                ItemStack existing = target.getItem();
                if (!existing.isEmpty()
                        && !ItemStack.isSameItemSameComponents(existing, stack)) {
                    continue;
                }

                int limit = Math.min(
                        target.getMaxStackSize(stack), stack.getMaxStackSize());
                int amount = Math.min(stack.getCount(), limit - existing.getCount());

                if (amount > 0) {
                    target.setByPlayer(
                            stack.copyWithCount(existing.getCount() + amount));
                    stack.shrink(amount);
                }
            }
        }

        return stack.getCount() < initialCount;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != playerInv.player || !player.isAlive()) {
            return false;
        }

        if (player.level().isClientSide) {
            return true;
        }

        return be != null
                && !be.isRemoved()
                && be.getLevel() == player.level()
                && player.level().hasChunkAt(pos)
                && player.level().getBlockEntity(pos) == be
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= MAX_DISTANCE_SQR;
    }
}
