package com.sc.menu;

import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.machine.PlantKind;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class FactoryMenu extends AbstractContainerMenu implements ISyncedMenuSC {

    public static final int BTN_LAST_STAGE = 10;
    public static final int BTN_TOGGLE_LINE = 11;

    private static final int INPUT_START = 0;
    private static final int OUTPUT_START = 6;
    private static final int TOOL_START = 12;
    private static final int UPGRADE_START = 20;
    private static final int PLAYER_START = 24;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final int PLAYER_END = PLAYER_START + 36;
    private static final int STATE_SIZE = 16;
    private static final int MAX_FLUIDS = 16;

    private final BlockEntityFactoryControllerSC controller;
    private final BlockPos pos;
    private final Player owner;

    private long[] state = new long[STATE_SIZE];
    private List<SimpleFluidContent> fluids = List.of();
    private boolean initialSync = true;

    public FactoryMenu(MenuType<FactoryMenu> type, int id, Inventory inv,
                       RegistryFriendlyByteBuf buf) {
        this(type, id, inv, resolveController(inv, buf.readBlockPos()));
    }

    private static BlockEntityFactoryControllerSC resolveController(
            Inventory inv, BlockPos pos) {
        if (inv.player.level().getBlockEntity(pos)
                instanceof BlockEntityFactoryControllerSC controller) {
            return controller;
        }
        throw new IllegalStateException("Missing factory controller at " + pos);
    }

    public FactoryMenu(MenuType<FactoryMenu> type, int id, Inventory inv,
                       BlockEntityFactoryControllerSC controller) {
        super(type, id);
        this.controller = Objects.requireNonNull(controller);
        this.pos = controller.getBlockPos().immutable();
        this.owner = inv.player;

        var items = controller.getItemInventory();
        var upgrades = controller.getUpgradeInventory();

        for (int i = 0; i < 6; i++) {
            addSlot(new SlotItemHandler(items, i,
                    12 + i % 3 * 18, 54 + i / 3 * 18));
        }

        for (int i = 0; i < 6; i++) {
            addSlot(new SlotItemHandler(items, 12 + i,
                    136 + i % 3 * 18, 54 + i / 3 * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }

        for (int i = 0; i < 8; i++) {
            addSlot(new SlotItemHandler(items, 24 + i, 12 + i * 18, 94));
        }

        for (int i = 0; i < 4; i++) {
            addSlot(new SlotItemHandler(upgrades, i,
                    SCMenuLayout.UPG_X + i * 18, SCMenuLayout.UPG_Y));
        }

        SCMenuLayout.addPlayerInventory(inv, SCMenuLayout.INV_X,
                SCMenuLayout.INV_Y, SCMenuLayout.HOTBAR_Y, this::addSlot);

        state[4] = controller.getPlantKind().ordinal();
    }

    @Override
    public BlockPos getMenuBlockPos() {
        return pos;
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner
                && player.isAlive()
                && !controller.isRemoved()
                && controller.getLevel() == player.level()
                && player.level().isLoaded(pos)
                && player.level().getBlockEntity(pos) == controller
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0D;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (!(owner instanceof ServerPlayer player)
                || player.containerMenu != this || !stillValid(player)) {
            return;
        }

        long[] next = {
                controller.getEnergyStored(),
                controller.getMaxEnergyStored(),
                controller.isPowerOn() ? 1L : 0L,
                controller.getRedstoneMode(),
                controller.getPlantKind().ordinal(),
                controller.isFormed() ? 1L : 0L,
                controller.getFormedHeight(),
                controller.getStations().size(),
                controller.getRadiatorCount(),
                controller.getBoundHatchCount(),
                controller.getBoundSocketCount(),
                controller.getLastStage(),
                controller.getProcessedCount(),
                controller.getTankCapacityMb(),
                controller.inputTier().ordinal(),
                controller.strongestAdjacentLineTier() == null ? -1L : controller.strongestAdjacentLineTier().ordinal()
        };

        List<SimpleFluidContent> nextFluids = controller.getFluidSnapshot()
                .stream()
                .limit(MAX_FLUIDS)
                .map(SimpleFluidContent::copyOf)
                .toList();

        if (initialSync || !Arrays.equals(state, next) || !fluids.equals(nextFluids)) {
            SCNetwork.sendMenuState(player, containerId, next, nextFluids);
            state = next;
            fluids = nextFluids;
            initialSync = false;
        }
    }

    @Override
    public void applySyncedState(long[] longs, List<SimpleFluidContent> fluids) {
        if (!owner.level().isClientSide || longs.length != STATE_SIZE
                || fluids.size() > MAX_FLUIDS) {
            return;
        }
        this.state = longs.clone();
        this.fluids = List.copyOf(fluids);
    }

    @Override
    public void handleClientButton(ServerPlayer player, BlockPos pos,
                                   int buttonId, int arg) {
        if (player.containerMenu != this || !this.pos.equals(pos)
                || !player.mayBuild() || player.isSpectator()
                || !stillValid(player) || !player.level().mayInteract(player, pos)) {
            return;
        }

        if (buttonId != BTN_TOGGLE_LINE && arg != 0) {
            return;
        }

        switch (buttonId) {
            case SCMenuLayout.BTN_POWER ->
                    controller.setPowerOn(!controller.isPowerOn());
            case SCMenuLayout.BTN_REDSTONE ->
                    controller.setRedstoneMode((controller.getRedstoneMode() + 1) % 3);
            case BTN_LAST_STAGE ->
                    controller.setLastStage((controller.getLastStage() + 1) % 4);
            case BTN_TOGGLE_LINE -> {
                if (arg < 0 || arg >= 16) return;
                controller.toggleLine(arg);
            }
            default -> { return; }
        }

        controller.setChanged();
        broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !stillValid(player)) {
            return ItemStack.EMPTY;
        }

        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;

        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;

        if (index < PLAYER_START) {
            moved = moveItemStackTo(stack, PLAYER_START, PLAYER_END, true);
            if (moved && index >= OUTPUT_START && index < TOOL_START) {
                slot.onQuickCraft(stack, original);
            }
        } else {
            moved = moveItemStackTo(stack, UPGRADE_START, PLAYER_START, false)
                    || moveItemStackTo(stack, TOOL_START, UPGRADE_START, false)
                    || moveItemStackTo(stack, INPUT_START, OUTPUT_START, false);

            if (!moved) {
                moved = index < HOTBAR_START
                        ? moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false)
                        : moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false);
            }
        }

        if (!moved || stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();

        slot.onTake(player, stack);
        return original;
    }

    public long getEnergyStored() { return state[0]; }
    public long getMaxEnergyStored() { return state[1]; }
    public boolean isPowerOn() { return state[2] != 0; }
    public int getRedstoneMode() { return (int) state[3]; }
    public PlantKind getPlantKind() { return PlantKind.byOrdinal((int) state[4]); }
    public boolean isFormed() { return state[5] != 0; }
    public int getFormedHeight() { return (int) state[6]; }
    public int getStationCount() { return (int) state[7]; }
    public int getRadiatorCount() { return (int) state[8]; }
    public int getBoundHatchCount() { return (int) state[9]; }
    public int getBoundSocketCount() { return (int) state[10]; }
    public int getLastStage() { return (int) state[11]; }
    public long getProcessedCount() { return state[12]; }
    public int getTankCapacityMb() { return (int) state[13]; }
    public com.sc.energy.Tier getSyncedInputTier() {
        int ord = (int) state[14];
        com.sc.energy.Tier[] vals = com.sc.energy.Tier.values();
        return ord >= 0 && ord < vals.length ? vals[ord] : getPlantKind().baseTier();
    }
    public com.sc.energy.Tier getSyncedLineTier() {
        int ord = (int) state[15];
        com.sc.energy.Tier[] vals = com.sc.energy.Tier.values();
        return ord >= 0 && ord < vals.length ? vals[ord] : null;
    }
    public List<SimpleFluidContent> getFluidSnapshot() { return fluids; }
}
