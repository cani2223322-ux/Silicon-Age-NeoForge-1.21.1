package com.sc.menu;

import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.ConduitMode;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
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
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class ConduitBundleMenu extends AbstractContainerMenu
        implements ISyncedMenuSC {

    public static final int ATTACHMENT_X = 98;
    public static final int ATTACHMENT_Y = 42;
    public static final int SLOT_STEP = 18;

    public static final int SIDE_COUNT = 6;
    public static final int BTN_MODE = 100;
    public static final int BTN_REDSTONE = 200;

    private static final ConduitKind[] KINDS = ConduitKind.values();
    private static final ConduitMode[] MODES = ConduitMode.values();
    private static final Direction[] SIDES = Direction.values();

    private static final int PAIR_COUNT = KINDS.length * SIDE_COUNT;
    private static final int STATE_SIZE = 3 + PAIR_COUNT;

    private static final int PLAYER_START = 18;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final int PLAYER_END = HOTBAR_START + 9;

    private static final double MAX_DISTANCE_SQR = 64.0D;

    private final Inventory playerInv;
    private final BlockPos pos;

    @Nullable
    private final BlockEntityConduitBundleSC be;

    @Nullable
    private long[] lastSentState;

    private long[] syncedState = new long[STATE_SIZE];

    public ConduitBundleMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntityConduitBundleSC be
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                Objects.requireNonNull(be, "be").getBlockPos(),
                be
        );
    }

    public ConduitBundleMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos());
    }

    private ConduitBundleMenu(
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
                        instanceof BlockEntityConduitBundleSC bundle
                        ? bundle : null
        );
    }

    private ConduitBundleMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntityConduitBundleSC be
    ) {
        super(menuType, containerId);

        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.be = be;

        syncedState[0] = -1L;
        syncedState[1] = -1L;

        IItemHandler attachments = be != null
                ? be.getAttachmentInventory()
                : new ItemStackHandler(PLAYER_START);

        for (int row = 0; row < 3; row++) {
            for (int d = 0; d < SIDE_COUNT; d++) {
                int index = row * SIDE_COUNT + d;

                addSlot(new SlotItemHandler(
                        attachments,
                        index,
                        ATTACHMENT_X + d * SLOT_STEP,
                        ATTACHMENT_Y + row * SLOT_STEP
                ) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return be != null && super.mayPlace(stack);
                    }
                });
            }
        }

        SCMenuLayout.addPlayerInventory(
                playerInv,
                SCMenuLayout.INV_X,
                SCMenuLayout.INV_Y,
                SCMenuLayout.HOTBAR_Y,
                this::addSlot
        );
    }

    public static int pairIndex(ConduitKind kind, Direction side) {
        return kind.ordinal() * SIDE_COUNT + side.get3DDataValue();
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

        var cable = be.getCable();
        var pipe = be.getPipeType();

        state[0] = cable != null ? cable.ordinal() : -1L;
        state[1] = pipe != null ? pipe.ordinal() : -1L;
        state[2] = be.hasTube() ? 1L : 0L;

        for (ConduitKind kind : KINDS) {
            for (Direction side : SIDES) {
                int index = 3 + pairIndex(kind, side);
                int mode = be.getMode(kind, side).ordinal();
                int redstone = be.getRedstoneMode(kind, side);

                // Low byte stores mode, next byte stores redstone mode.
                state[index] = (mode & 0xFFL)
                        | ((redstone & 0xFFL) << 8);
            }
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

    public int getSyncedCableOrdinal() {
        return (int) syncedState[0];
    }

    public int getSyncedPipeOrdinal() {
        return (int) syncedState[1];
    }

    public boolean hasSyncedTube() {
        return syncedState[2] == 1L;
    }

    public boolean hasChannel(ConduitKind kind) {
        return switch (kind) {
            case CABLE -> getSyncedCableOrdinal() >= 0;
            case PIPE -> getSyncedPipeOrdinal() >= 0;
            case TUBE -> hasSyncedTube();
        };
    }

    public ConduitMode getSyncedMode(
            ConduitKind kind,
            Direction side
    ) {
        long packed = syncedState[3 + pairIndex(kind, side)];
        int ordinal = (int) (packed & 0xFFL);

        return ordinal < MODES.length
                ? MODES[ordinal]
                : ConduitMode.OFF;
    }

    public int getSyncedRedstoneMode(
            ConduitKind kind,
            Direction side
    ) {
        long packed = syncedState[3 + pairIndex(kind, side)];
        return (int) ((packed >>> 8) & 0xFFL);
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (!(player instanceof ServerPlayer sp)) {
            return false;
        }

        return processButton(sp, pos, buttonId, 0);
    }

    @Override
    public void handleClientButton(
            ServerPlayer player,
            BlockPos pos,
            int buttonId,
            int arg
    ) {
        processButton(player, pos, buttonId, arg);
    }

    private boolean processButton(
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
            return false;
        }

        boolean redstone;
        int pair;

        if (buttonId >= BTN_MODE
                && buttonId < BTN_MODE + PAIR_COUNT) {
            redstone = false;
            pair = buttonId - BTN_MODE;
        } else if (buttonId >= BTN_REDSTONE
                && buttonId < BTN_REDSTONE + PAIR_COUNT) {
            redstone = true;
            pair = buttonId - BTN_REDSTONE;
        } else {
            return false;
        }

        ConduitKind kind = KINDS[pair / SIDE_COUNT];
        Direction side = Direction.from3DDataValue(pair % SIDE_COUNT);

        boolean present = switch (kind) {
            case CABLE -> be.getCable() != null;
            case PIPE -> be.getPipeType() != null;
            case TUBE -> be.hasTube();
        };

        if (!present) {
            return false;
        }

        if (redstone) {
            be.cycleRedstoneMode(kind, side);
        } else {
            be.cycleMode(kind, side, true);
        }

        be.setChanged();
        broadcastChanges();

        return true;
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
                    stack, PLAYER_START, PLAYER_END, true
            );
        } else {
            moved = moveToAttachments(stack);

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

    private boolean moveToAttachments(ItemStack stack) {
        boolean moved = false;

        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = 0; i < PLAYER_START && !stack.isEmpty(); i++) {
                Slot target = slots.get(i);

                if (target.hasItem() != (pass == 0)
                        || !target.mayPlace(stack)) {
                    continue;
                }

                if (target.hasItem()
                        && !ItemStack.isSameItemSameComponents(
                                target.getItem(), stack
                        )) {
                    continue;
                }

                int before = stack.getCount();

                if (moveItemStackTo(stack, i, i + 1, false)
                        && stack.getCount() < before) {
                    moved = true;

                    if (pass == 0) {
                        target.set(target.getItem().copy());
                    }
                }
            }
        }

        return moved;
    }

    public BlockPos getBlockPos() {
        return pos;
    }

    @Override
    public BlockPos getMenuBlockPos() {
        return pos;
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
                && player.distanceToSqr(Vec3.atCenterOf(pos))
                        <= MAX_DISTANCE_SQR;
    }
}
