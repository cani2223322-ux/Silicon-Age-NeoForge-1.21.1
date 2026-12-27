package com.sc.menu;

import com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class CreativeFluidGeneratorMenu extends AbstractContainerMenu implements ISyncedMenuSC {
    public static final int GUI_W = 316;
    public static final int GUI_H = 252;
    public static final int BUCKET_SLOT_X = 64;
    public static final int BUCKET_SLOT_Y = 128;
    public static final int INV_X = 78;
    public static final int INV_Y = 168;

    public static final int BTN_POWER = 0;
    public static final int BTN_MODE = 1;
    public static final int BTN_RATE = 2;
    public static final int BTN_SELECT_PRESET = 3;

    private static final int STATE_SIZE = 5;

    private final BlockPos pos;
    private final @Nullable BlockEntityCreativeFluidGeneratorSC be;
    private final long[] synced = new long[STATE_SIZE];
    private FluidStack syncedFluid = FluidStack.EMPTY;

    public CreativeFluidGeneratorMenu(
            MenuType<?> type, int id, Inventory inv, FriendlyByteBuf buf) {
        this(type, id, inv, resolve(inv, buf.readBlockPos()), null);
    }

    public CreativeFluidGeneratorMenu(
            MenuType<?> type, int id, Inventory inv, BlockEntityCreativeFluidGeneratorSC be) {
        this(type, id, inv, be.getBlockPos(), be);
    }

    private CreativeFluidGeneratorMenu(
            MenuType<?> type, int id, Inventory inv, BlockPos pos,
            @Nullable BlockEntityCreativeFluidGeneratorSC serverBe) {
        super(type, id);
        this.pos = pos;
        this.be = serverBe;
        ItemStackHandler bucketInv = serverBe != null ? serverBe.getBucketSlot() : new ItemStackHandler(1);
        addSlot(new SlotItemHandler(bucketInv, 0, BUCKET_SLOT_X, BUCKET_SLOT_Y));

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, INV_X + col * 18, INV_Y + 58));
        }

        if (serverBe != null) {
            captureFromServer(serverBe);
        }
    }

    private static BlockPos resolve(Inventory inv, BlockPos pos) {
        return pos;
    }

    private void captureFromServer(BlockEntityCreativeFluidGeneratorSC src) {
        synced[0] = src.isPowerOn() ? 1L : 0L;
        synced[1] = src.getMode();
        synced[2] = src.getSelectedPreset();
        synced[3] = src.getRateIndex();
        synced[4] = src.getLastPushedMb();
        syncedFluid = src.getSelectedFluidStack(10_000);
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (be != null && be.getLevel() != null && !be.getLevel().isClientSide) {
            captureFromServer(be);
            List<SimpleFluidContent> fluids = List.of(SimpleFluidContent.copyOf(syncedFluid));
            for (Player player : be.getLevel().players()) {
                if (player instanceof ServerPlayer sp && sp.containerMenu == this) {
                    SCNetwork.sendMenuState(sp, containerId, synced.clone(), fluids);
                }
            }
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (be == null) return true;
        BlockEntity cur = player.level().getBlockEntity(pos);
        return cur == be && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !stillValid(player)
                || player.isSpectator() || !(player.isCreative() || player.hasPermissions(2))) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, 37, true)) return ItemStack.EMPTY;
        } else {
            if (!moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override public BlockPos getMenuBlockPos() { return pos; }

    @Override
    public void applySyncedState(long[] longs, List<SimpleFluidContent> fluids) {
        if (longs != null) {
            System.arraycopy(longs, 0, synced, 0, Math.min(longs.length, synced.length));
        }
        syncedFluid = (fluids != null && !fluids.isEmpty()) ? fluids.get(0).copy() : FluidStack.EMPTY;
    }

    @Override
    public void handleClientButton(ServerPlayer player, BlockPos clickedPos, int buttonId, int arg) {
        if (be == null || !pos.equals(clickedPos) || player.containerMenu != this
                || !player.isCreative() || player.isSpectator() || !player.mayBuild()
                || !stillValid(player)) return;
        switch (buttonId) {
            case BTN_POWER -> be.setPowerOn(!be.isPowerOn());
            case BTN_MODE -> be.setMode(be.getMode() == BlockEntityCreativeFluidGeneratorSC.MODE_SINGLE
                    ? BlockEntityCreativeFluidGeneratorSC.MODE_ALL_REAGENTS
                    : BlockEntityCreativeFluidGeneratorSC.MODE_SINGLE);
            case BTN_RATE -> be.cycleRate();
            case BTN_SELECT_PRESET -> {
                if (arg >= 0 && arg < BlockEntityCreativeFluidGeneratorSC.PRESET_COUNT) {
                    be.selectPreset(arg);
                }
            }
            default -> { return; }
        }
        be.setChanged();
        broadcastChanges();
    }

    public boolean isPowerOn() { return synced[0] != 0L; }
    public int getMode() { return (int) synced[1]; }
    public int getSelectedPreset() { return (int) synced[2]; }
    public int getRateIndex() { return (int) Math.clamp(synced[3], 0, BlockEntityCreativeFluidGeneratorSC.RATES_MB.length - 1); }
    public int getRateMbPerTick() { return BlockEntityCreativeFluidGeneratorSC.RATES_MB[getRateIndex()]; }
    public long getLastPushedMb() { return synced[4]; }
    public FluidStack getSyncedFluid() { return syncedFluid; }
}
