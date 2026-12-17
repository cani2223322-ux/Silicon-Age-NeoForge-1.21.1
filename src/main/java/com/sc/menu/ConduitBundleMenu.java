package com.sc.menu;

import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.item.ItemTubeSpeedSC;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class ConduitBundleMenu extends AbstractContainerMenu
        implements ISyncedMenuSC {

    public static final int SIDE_COUNT = 6;
    public static final int SLOT_STEP = 18;

    public static final int SPEED_SLOT_X = 186;
    public static final int SPEED_SLOT_Y = 47;

    public static final int FILTER_SET = 0;
    public static final int FILTER_CLEAR_SLOT = 1;
    public static final int FILTER_CLEAR_ALL = 2;
    public static final int FILTER_TOGGLE_BLACKLIST = 3;
    public static final int FILTER_TOGGLE_NBT = 4;

    public static final int BTN_MODE = 100;
    public static final int BTN_REDSTONE = 200;
    public static final int BTN_SELECT_SIDE = 300;

    private static final ConduitKind[] KINDS = ConduitKind.values();
    private static final ConduitMode[] MODES = ConduitMode.values();
    private static final Direction[] SIDES = Direction.values();

    private static final int PAIR_COUNT = KINDS.length * SIDE_COUNT;
    private static final int STATE_SIZE = 3 + PAIR_COUNT;

    private static final int PLAYER_START = SIDE_COUNT;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final int PLAYER_END = HOTBAR_START + 9;

    private static final double MAX_DISTANCE_SQR = 64.0D;

    private final Inventory playerInv;
    private final BlockPos pos;
    private final Direction initialSide;

    private Direction selectedSide;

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
        this(menuType, containerId, playerInv, be, Direction.NORTH);
    }

    public ConduitBundleMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntityConduitBundleSC be,
            Direction initialSide
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                Objects.requireNonNull(be, "be").getBlockPos(),
                be,
                initialSide
        );
    }

    public ConduitBundleMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                extraData.readBlockPos(),
                readInitialSide(extraData)
        );
    }

    private ConduitBundleMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            Direction initialSide
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                pos,
                playerInv.player.level().getBlockEntity(pos)
                        instanceof BlockEntityConduitBundleSC bundle
                        ? bundle : null,
                initialSide
        );
    }

    private ConduitBundleMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntityConduitBundleSC be,
            Direction initialSide
    ) {
        super(menuType, containerId);

        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.be = be;
        this.initialSide = Objects.requireNonNullElse(
                initialSide, Direction.NORTH
        );
        this.selectedSide = this.initialSide;

        syncedState[0] = -1L;
        syncedState[1] = -1L;

        if (be != null) {
            syncedState = createState(be);
        }

        IItemHandler speedUpgrades = be != null
                ? be.getSpeedUpgrades()
                : new ItemStackHandler(SIDE_COUNT) {
                    @Override
                    public boolean isItemValid(int slot, ItemStack stack) {
                        return stack.getItem() instanceof ItemTubeSpeedSC;
                    }

                    @Override
                    public int getSlotLimit(int slot) {
                        return 15;
                    }
                };

        for (int d = 0; d < SIDE_COUNT; d++) {
            addSlot(new SideSpeedSlot(
                    speedUpgrades,
                    Direction.from3DDataValue(d)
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

    private static Direction readInitialSide(FriendlyByteBuf buf) {
        if (!buf.isReadable()) {
            return Direction.NORTH;
        }

        int side = buf.readUnsignedByte();

        return side < SIDE_COUNT
                ? Direction.from3DDataValue(side)
                : Direction.NORTH;
    }

    private final class SideSpeedSlot extends SlotItemHandler {

        private final Direction slotSide;

        private SideSpeedSlot(
                IItemHandler handler,
                Direction slotSide
        ) {
            super(
                    handler,
                    slotSide.get3DDataValue(),
                    SPEED_SLOT_X,
                    SPEED_SLOT_Y
            );

            this.slotSide = slotSide;
        }

        @Override
        public boolean isActive() {
            return selectedSide == slotSide
                    && hasChannel(ConduitKind.TUBE);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isActive()
                    && stack.getItem() instanceof ItemTubeSpeedSC
                    && super.mayPlace(stack);
        }

        @Override
        public boolean mayPickup(Player player) {
            return isActive()
                    && player == playerInv.player
                    && super.mayPickup(player);
        }
    }

    public static int pairIndex(ConduitKind kind, Direction side) {
        return kind.ordinal() * SIDE_COUNT + side.get3DDataValue();
    }

    public Direction getInitialSide() {
        return initialSide;
    }

    public Direction getSelectedSide() {
        return selectedSide;
    }

    public void selectSide(Direction side) {
        if (side == null || selectedSide == side) {
            return;
        }

        selectedSide = side;

        if (playerInv.player.level().isClientSide) {
            SCNetwork.sendButtonClick(
                    containerId,
                    pos,
                    BTN_SELECT_SIDE + side.get3DDataValue(),
                    0
            );
        }
    }

    @Nullable
    public BlockEntityConduitBundleSC getBundle() {
        return be;
    }

    public BlockPos getBlockPos() {
        return pos;
    }

    @Override
    public BlockPos getMenuBlockPos() {
        return pos;
    }

    private static long[] createState(BlockEntityConduitBundleSC be) {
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

                state[index] = (mode & 0xFFL)
                        | ((redstone & 0xFFL) << 8);
            }
        }

        return state;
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

        long[] state = createState(be);

        if (!Arrays.equals(lastSentState, state)) {
            syncedState = state;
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
        if (!playerInv.player.level().isClientSide) {
            return be != null && be.hasChannel(kind);
        }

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

    public boolean isSideConnected(
            ConduitKind kind,
            Direction side
    ) {
        return be != null && be.isVisuallyConnected(kind, side);
    }

    public ItemStack getTubeFilter(Direction side, int slot) {
        return be != null
                ? be.getTubeFilter(side, slot)
                : ItemStack.EMPTY;
    }

    public FluidStack getPipeFilter(Direction side, int slot) {
        return be != null
                ? be.getPipeFilter(side, slot)
                : FluidStack.EMPTY;
    }

    public boolean isBlacklist(
            ConduitKind kind,
            Direction side
    ) {
        return be != null && be.isBlacklist(kind, side);
    }

    public boolean isTubeMatchNbt(Direction side) {
        return be != null && be.isTubeMatchNbt(side);
    }

    private boolean canConfigure(ServerPlayer player, BlockPos pos) {
        return be != null
                && this.pos.equals(pos)
                && be.getBlockPos().equals(pos)
                && player.containerMenu == this
                && player == playerInv.player
                && stillValid(player)
                && !player.isSpectator()
                && player.mayBuild()
                && player.level().mayInteract(player, this.pos);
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
                || !canConfigure(player, pos)
                || arg != 0) {
            return false;
        }

        if (buttonId >= BTN_SELECT_SIDE
                && buttonId < BTN_SELECT_SIDE + SIDE_COUNT) {
            selectSide(Direction.from3DDataValue(
                    buttonId - BTN_SELECT_SIDE
            ));

            return true;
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

        if (!be.hasChannel(kind)) {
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
    public void handleConduitFilterAction(
            ServerPlayer player,
            BlockPos pos,
            int kindOrd,
            int sideOrd,
            int action,
            int slot,
            ItemStack sample
    ) {
        if (be == null
                || !canConfigure(player, pos)
                || kindOrd < 0
                || kindOrd >= KINDS.length
                || sideOrd < 0
                || sideOrd >= SIDE_COUNT
                || action < FILTER_SET
                || action > FILTER_TOGGLE_NBT) {
            return;
        }

        ConduitKind kind = ConduitKind.byOrdinal(kindOrd);
        Direction side = Direction.from3DDataValue(
                Math.clamp(sideOrd, 0, SIDE_COUNT - 1)
        );

        if (kind == ConduitKind.CABLE || !be.hasChannel(kind)) {
            return;
        }

        if ((action == FILTER_SET || action == FILTER_CLEAR_SLOT)
                && (slot < 0
                || slot >= BlockEntityConduitBundleSC.MAX_FILTER_SLOTS)) {
            return;
        }

        if (action == FILTER_SET && sample == null) {
            return;
        }

        switch (kind) {
            case TUBE -> {
                switch (action) {
                    case FILTER_SET ->
                            be.setTubeFilter(side, slot, sample);

                    case FILTER_CLEAR_SLOT ->
                            be.setTubeFilter(side, slot, ItemStack.EMPTY);

                    case FILTER_CLEAR_ALL ->
                            be.clearTubeFilter(side);

                    case FILTER_TOGGLE_BLACKLIST ->
                            be.setTubeBlacklist(
                                    side,
                                    !be.isTubeBlacklist(side)
                            );

                    case FILTER_TOGGLE_NBT ->
                            be.setTubeMatchNbt(
                                    side,
                                    !be.isTubeMatchNbt(side)
                            );

                    default -> {
                        return;
                    }
                }
            }

            case PIPE -> {
                switch (action) {
                    case FILTER_SET -> {
                        if (sample.isEmpty()) {
                            be.setPipeFilter(
                                    side, slot, FluidStack.EMPTY
                            );
                            return;
                        }

                        var fh = sample.getCapability(
                                Capabilities.FluidHandler.ITEM
                        );

                        if (fh == null) {
                            return;
                        }

                        for (int tank = 0; tank < fh.getTanks(); tank++) {
                            FluidStack found = fh.getFluidInTank(tank);

                            if (!found.isEmpty()) {
                                be.setPipeFilter(side, slot, found);
                                return;
                            }
                        }
                    }

                    case FILTER_CLEAR_SLOT ->
                            be.setPipeFilter(side, slot, FluidStack.EMPTY);

                    case FILTER_CLEAR_ALL ->
                            be.clearPipeFilter(side);

                    case FILTER_TOGGLE_BLACKLIST ->
                            be.setPipeBlacklist(
                                    side,
                                    !be.isPipeBlacklist(side)
                            );

                    default -> {
                        return;
                    }
                }
            }

            case CABLE -> {
                return;
            }
        }
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return slot.isActive() && super.canDragTo(slot);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive()
                && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0
                || index >= slots.size()
                || player != playerInv.player
                || !stillValid(player)
                || player.isSpectator()) {
            return ItemStack.EMPTY;
        }

        Slot source = slots.get(index);

        if (!source.isActive()
                || !source.hasItem()
                || !source.mayPickup(player)) {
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
            moved = moveToSelectedSpeedSlot(stack);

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

    private boolean moveToSelectedSpeedSlot(ItemStack stack) {
        if (stack.isEmpty()
                || !(stack.getItem() instanceof ItemTubeSpeedSC)
                || !hasChannel(ConduitKind.TUBE)) {
            return false;
        }

        int index = selectedSide.get3DDataValue();
        Slot target = slots.get(index);

        if (!target.isActive() || !target.mayPlace(stack)) {
            return false;
        }

        ItemStack existing = target.getItem();

        if (!existing.isEmpty()
                && !ItemStack.isSameItemSameComponents(existing, stack)) {
            return false;
        }

        int limit = Math.min(
                target.getMaxStackSize(stack),
                stack.getMaxStackSize()
        );

        int available = limit - existing.getCount();

        if (available <= 0) {
            return false;
        }

        int amount = Math.min(available, stack.getCount());

        ItemStack result = existing.isEmpty()
                ? stack.copyWithCount(amount)
                : existing.copyWithCount(existing.getCount() + amount);

        target.set(result);
        target.setChanged();
        stack.shrink(amount);

        return true;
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
