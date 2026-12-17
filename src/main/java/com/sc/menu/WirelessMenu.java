package com.sc.menu;

import com.sc.blockentity.BlockEntityWirelessSC;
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
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class WirelessMenu extends AbstractContainerMenu implements ISyncedMenuSC {

    public static final int CRYSTAL_SLOT_X = 16;
    public static final int CRYSTAL_SLOT_Y = 82;

    public static final int BTN_UNLINK = 10;
    public static final int BTN_BEAM = 11;
    public static final int BTN_PAUSE = 12;
    public static final int BTN_ROLE = 13;

    private static final int PLAYER_START = 4;
    private static final int HOTBAR_START = 31;
    private static final int PLAYER_END = 40;
    private static final int STATE_SIZE = 19;
    private static final double MAX_DISTANCE_SQR = 64.0D;

    private static final Tier[] TIERS = Tier.values();
    private static final int KIND_COUNT =
            BlockEntityWirelessSC.WirelessKind.values().length;

    private final Inventory playerInv;
    private final BlockPos pos;

    @Nullable
    private final BlockEntityWirelessSC be;

    @Nullable
    private long[] lastSentState;

    private long[] syncedState = new long[STATE_SIZE];

    public WirelessMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntityWirelessSC be
    ) {
        this(menuType, containerId, playerInv,
                Objects.requireNonNull(be, "be").getBlockPos(), be);
    }

    public WirelessMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos());
    }

    private WirelessMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos
    ) {
        this(menuType, containerId, playerInv, pos,
                playerInv.player.level().getBlockEntity(pos)
                        instanceof BlockEntityWirelessSC wireless ? wireless : null);
    }

    private WirelessMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntityWirelessSC be
    ) {
        super(menuType, containerId);

        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.be = be;

        ItemStackHandler working = be != null
                ? be.getSlotInventory()
                : new ItemStackHandler(2) {
                    @Override
                    public int getSlotLimit(int slot) {
                        return 1;
                    }
                };

        ItemStackHandler upgrades = be != null
                ? be.getUpgradeInventory()
                : new ItemStackHandler(2);

        BlockEntityWirelessSC.WirelessKind initialKind = be != null
                ? be.getKind()
                : BlockEntityWirelessSC.WirelessKind.TRANSMITTER;

        if (initialKind == BlockEntityWirelessSC.WirelessKind.QUANTUM) {
            addSlot(new SlotItemHandler(working, 0, CRYSTAL_SLOT_X, CRYSTAL_SLOT_Y));
        } else {
            // Entangled crystal slot is only used by Quantum Translator.
            addSlot(new SlotItemHandler(working, 0, -2000, -2000));
        }
        addSlot(new SlotItemHandler(working, 1, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y));

        if (be != null) {
            syncedState[4] = initialKind.ordinal();
            syncedState[5] = be.getTier().ordinal();
            syncedState[15] = be.getPartnerTierOrdinal();
        } else {
            syncedState[15] = -1L;
        }

        for (int i = 0; i < 2; i++) {
            addSlot(new SlotItemHandler(
                    upgrades, i,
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

        Tier line = be.strongestAdjacentLineTier();
        long[] state = {
                be.getEnergyStored(),
                be.getMaxEnergyStored(),
                be.isPowerOn() ? 1L : 0L,
                be.getRedstoneMode(),
                be.getKind().ordinal(),
                be.getTier().ordinal(),
                be.getStatus(),
                be.getFlowPerTick(),
                be.getLossPct(),
                be.getDistance(),
                be.isBeam() ? 1L : 0L,
                be.isPaused() ? 1L : 0L,
                be.isGiving() ? 1L : 0L,
                be.isChunkForced() ? 1L : 0L,
                be.getPartnerId() != 0L ? 1L : 0L,
                be.getPartnerTierOrdinal(),
                be.inputTier().ordinal(),
                line == null ? -1L : line.ordinal(),
                be.acceptsAnyVoltage() ? 1L : 0L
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

    public Tier getSyncedInputTier() {
        long ord = syncedState[16];
        Tier[] vals = Tier.values();
        return ord >= 0L && ord < vals.length ? vals[(int) ord] : Tier.LV;
    }

    public Tier getSyncedLineTier() {
        long ord = syncedState[17];
        Tier[] vals = Tier.values();
        return ord >= 0L && ord < vals.length ? vals[(int) ord] : null;
    }

    public boolean isSyncedAcceptsAnyVoltage() {
        return syncedState[18] == 1L;
    }

    public int getSyncedRedstoneMode() {
        long mode = syncedState[3];
        return mode >= 0L && mode <= 2L ? (int) mode : 0;
    }

    public int getSyncedKindOrdinal() {
        long kind = syncedState[4];
        return kind >= 0L && kind < KIND_COUNT ? (int) kind : 0;
    }

    public Tier getSyncedTier() {
        long ordinal = syncedState[5];
        return ordinal >= 0L && ordinal < TIERS.length
                ? TIERS[(int) ordinal] : Tier.LV;
    }

    public int getSyncedStatus() {
        long status = syncedState[6];
        return status >= 0L && status <= BlockEntityWirelessSC.ST_OTHER_DIM
                ? (int) status : BlockEntityWirelessSC.ST_IDLE;
    }

    public long getSyncedFlowPerTick() {
        return syncedState[7];
    }

    public int getSyncedLossPct() {
        return Math.clamp(syncedState[8], 0, 100);
    }

    public int getSyncedDistance() {
        return Math.clamp(syncedState[9], 0, Integer.MAX_VALUE);
    }

    public boolean isSyncedBeam() {
        return syncedState[10] == 1L;
    }

    public boolean isSyncedPaused() {
        return syncedState[11] == 1L;
    }

    public boolean isSyncedGiving() {
        return syncedState[12] == 1L;
    }

    public boolean isSyncedChunkForced() {
        return syncedState[13] == 1L;
    }

    public boolean hasSyncedPartner() {
        return syncedState[14] == 1L;
    }

    public int getSyncedPartnerTierOrdinal() {
        long ord = syncedState[15];
        return ord >= 0L && ord < TIERS.length ? (int) ord : -1;
    }

    public Tier getSyncedLinkTier() {
        Tier own = getSyncedTier();
        int pt = getSyncedPartnerTierOrdinal();
        if (getSyncedKindOrdinal() == 2 || !hasSyncedPartner() || pt < 0) {
            return own;
        }
        Tier other = TIERS[pt];
        return other.ordinal() < own.ordinal() ? other : own;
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
            case BTN_UNLINK -> be.unlink();
            case BTN_BEAM -> be.toggleBeam();
            case BTN_PAUSE -> be.togglePaused();
            case BTN_ROLE -> be.toggleGiving();
            default -> {
                return;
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
