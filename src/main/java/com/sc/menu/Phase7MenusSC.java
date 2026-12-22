package com.sc.menu;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.energy.Tier;
import com.sc.init.SCContent7;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import static com.sc.block.ArmorStationsAndBlocksSC.SUIT_GASES;
import static com.sc.block.ArmorStationsAndBlocksSC.SINGULAR_GASES;
import static com.sc.menu.SCMenuLayout.*;

public final class Phase7MenusSC {
    private Phase7MenusSC() {}

    public static final int BTN_INSTALL_CHIP = 10, BTN_CONVERT = 20,
            BTN_MODERNISE = 21, BTN_CANCEL = 22;

    private static <T extends BlockEntity> T readBE(
            Inventory inv, FriendlyByteBuf buf, Class<T> type) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (!type.isInstance(be))
            throw new IllegalStateException("Invalid menu block entity at " + pos);
        return type.cast(be);
    }

    private static List<SimpleFluidContent> readTanks(IFluidHandler handler, int count) {
        List<SimpleFluidContent> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
            result.add(SimpleFluidContent.copyOf(handler.getFluidInTank(i)));
        return result;
    }

    public abstract static class Base<T extends BlockEntityEnergyBase>
            extends AbstractContainerMenu implements ISyncedMenuSC {
        protected final T be;
        private final Player owner;
        private final BlockPos pos;
        private int machineSlots;
        private long[] state = new long[0];
        private List<SimpleFluidContent> fluids = List.of();
        private List<String> extraStrings = List.of();

        protected Base(MenuType<?> type, int id, Inventory inv, T be) {
            super(type, id);
            this.be = Objects.requireNonNull(be);
            owner = inv.player;
            pos = be.getBlockPos().immutable();
        }

        protected final void grid(IItemHandler items, int first, int count,
                                  int columns, int x, int y) {
            for (int i = 0; i < count; i++)
                addSlot(new SlotItemHandler(items, first + i,
                        x + i % columns * 18, y + i / columns * 18));
        }

        protected final void finish(Inventory inv, IItemHandler upgrades) {
            grid(upgrades, 0, 4, 4, UPG_X, UPG_Y);
            machineSlots = slots.size();
            SCMenuLayout.addPlayerInventory(inv, INV_X, INV_Y, HOTBAR_Y, this::addSlot);
        }

        protected final void finishWide(Inventory inv, IItemHandler upgrades) {
            for (int i = 0; i < 4; i++) {
                addSlot(new SlotItemHandler(upgrades, i, 187 + (i % 2) * 20, 196 + (i / 2) * 20));
            }
            machineSlots = slots.size();
            SCMenuLayout.addPlayerInventory(inv, 9, 182, 240, this::addSlot);
        }

        protected final void addCustomSlot(Slot slot) {
            addSlot(slot);
        }

        protected final Player owner() {
            return owner;
        }

        protected List<String> extraStrings() {
            return List.of();
        }

        public final List<String> syncedExtraStrings() {
            return extraStrings;
        }

        protected void onExtraAction(ServerPlayer sp, int action, int slot, String text) {}

        protected abstract long[] snapshot();
        protected abstract List<SimpleFluidContent> tanks();
        protected abstract boolean click(int button, int arg);

        public final long value(int index) {
            return index >= 0 && index < state.length ? state[index] : 0L;
        }

        public final Tier getSyncedInputTier() {
            if (state.length < 3) return Tier.MV;
            int ord = (int) state[state.length - 3];
            Tier[] vals = Tier.values();
            return ord >= 0 && ord < vals.length ? vals[ord] : Tier.MV;
        }

        public final Tier getSyncedLineTier() {
            if (state.length < 2) return null;
            int ord = (int) state[state.length - 2];
            Tier[] vals = Tier.values();
            return ord >= 0 && ord < vals.length ? vals[ord] : null;
        }

        public final boolean isSyncedAcceptsAnyVoltage() {
            return state.length >= 1 && state[state.length - 1] != 0L;
        }

        public final SimpleFluidContent fluidAt(int index) {
            return index >= 0 && index < fluids.size()
                    ? fluids.get(index) : SimpleFluidContent.EMPTY;
        }

        @Override public final BlockPos getMenuBlockPos() { return pos; }

        @Override public final boolean stillValid(Player player) {
            return player == owner && !be.isRemoved() && be.getLevel() == player.level()
                    && player.level().isLoaded(pos)
                    && player.level().getBlockEntity(pos) == be
                    && player.distanceToSqr(pos.getX() + .5, pos.getY() + .5,
                                           pos.getZ() + .5) <= 64.0;
        }

        @Override public final void broadcastChanges() {
            super.broadcastChanges();
            if (!(owner instanceof ServerPlayer sp) || sp.containerMenu != this) return;
            long[] raw = snapshot();
            long[] next = Arrays.copyOf(raw, raw.length + 3);
            Tier line = be.strongestAdjacentLineTier();
            next[raw.length] = be.inputTier().ordinal();
            next[raw.length + 1] = line == null ? -1L : line.ordinal();
            next[raw.length + 2] = be.acceptsAnyVoltage() ? 1L : 0L;
            List<SimpleFluidContent> contents = tanks();
            if (!Arrays.equals(state, next) || !fluids.equals(contents)) {
                state = next;
                fluids = List.copyOf(contents);
                SCNetwork.sendMenuState(sp, containerId, state, fluids);
            }
            List<String> nextExtras = extraStrings();
            if (!extraStrings.equals(nextExtras)) {
                extraStrings = List.copyOf(nextExtras);
                SCNetwork.sendMenuExtras(sp, containerId, extraStrings, List.of());
            }
        }

        @Override public final void applySyncedExtras(List<String> strings, List<ItemStack> ghostItems) {
            if (!owner.level().isClientSide) return;
            extraStrings = List.copyOf(strings);
        }

        @Override public final void handleExtraAction(ServerPlayer sp, BlockPos target, int action, int slot,
                                                      String text, ItemStack sample) {
            if (!pos.equals(target) || sp.containerMenu != this || !sp.mayBuild()
                    || sp.isSpectator() || !stillValid(sp)) return;
            onExtraAction(sp, action, slot, text);
            be.setChanged();
            broadcastChanges();
        }

        @Override public final void applySyncedState(long[] values,
                                                     List<SimpleFluidContent> contents) {
            if (!owner.level().isClientSide) return;
            state = values.clone();
            fluids = List.copyOf(contents);
        }

        @Override public final void handleClientButton(ServerPlayer sp, BlockPos target,
                                                        int button, int arg) {
            if (pos.equals(target)) handleMenuButton(sp, button, arg);
        }

        public final void handleMenuButton(ServerPlayer sp, int button, int arg) {
            if (sp.containerMenu != this || !sp.mayBuild() || sp.isSpectator()
                    || !stillValid(sp)) return;
            switch (button) {
                case SCMenuLayout.BTN_POWER -> {
                    if (arg != 0) return;
                    be.setPowerOn(!be.isPowerOn());
                }
                case SCMenuLayout.BTN_REDSTONE -> {
                    if (arg != 0) return;
                    be.setRedstoneMode((be.getRedstoneMode() + 1) % 3);
                }
                default -> {
                    if (!click(button, arg)) return;
                }
            }
            be.setChanged();
            broadcastChanges();
        }

        @Override public final ItemStack quickMoveStack(Player player, int index) {
            if (index < 0 || index >= slots.size() || !stillValid(player))
                return ItemStack.EMPTY;
            Slot slot = slots.get(index);
            if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
            ItemStack stack = slot.getItem(), original = stack.copy();
            int end = slots.size(), hotbar = machineSlots + 27;
            boolean moved = index < machineSlots
                    ? moveItemStackTo(stack, machineSlots, end, true)
                    : moveItemStackTo(stack, 0, machineSlots, false);
            if (!moved && index >= machineSlots)
                moved = index < hotbar ? moveItemStackTo(stack, hotbar, end, false)
                        : moveItemStackTo(stack, machineSlots, hotbar, false);
            if (!moved || stack.getCount() == original.getCount()) return ItemStack.EMPTY;
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            slot.onTake(player, stack);
            return original;
        }
    }

    public static final class ArmorStationMenu extends Base<ArmorStationBlockEntity> {
        public ArmorStationMenu(int id, Inventory inv, FriendlyByteBuf buf) {
            this(id, inv, readBE(inv, buf, ArmorStationBlockEntity.class));
        }

        public ArmorStationMenu(int id, Inventory inv, ArmorStationBlockEntity be) {
            super(SCContent7.ARMOR_STATION_MENU.get(), id, inv, be);
            IItemHandler items = be.getItemInventory();
            grid(items, 0, 4, 2, 13, 30);
            grid(items, 4, 2, 2, 13, 74);
            finish(inv, be.getUpgradeInventory());
        }

        @Override protected long[] snapshot() {
            return new long[]{be.getEnergyStored(), be.getMaxEnergyStored(),
                    be.isPowerOn() ? 1 : 0, be.getRedstoneMode()};
        }

        @Override protected List<SimpleFluidContent> tanks() {
            return readTanks(be.getFluidHandler(), 8);
        }

        @Override protected boolean click(int button, int arg) {
            if (button != BTN_INSTALL_CHIP || arg != 0) return false;
            be.installChipIntoSlots();
            return true;
        }
    }

    public static final class SingularStationMenu extends Base<SingularStationBlockEntity> {
        public SingularStationMenu(int id, Inventory inv, FriendlyByteBuf buf) {
            this(id, inv, readBE(inv, buf, SingularStationBlockEntity.class));
        }

        public SingularStationMenu(int id, Inventory inv, SingularStationBlockEntity be) {
            super(SCContent7.SINGULAR_STATION_MENU.get(), id, inv, be);
            IItemHandler items = be.getItemInventory();
            grid(items, 0, 4, 2, 13, 30);
            grid(items, 4, 4, 2, 13, 74);
            finish(inv, be.getUpgradeInventory());
        }

        @Override protected long[] snapshot() {
            return new long[]{be.getEnergyStored(), be.getMaxEnergyStored(),
                    be.isPowerOn() ? 1 : 0, be.getRedstoneMode(),
                    be.getProgressTicks(), be.getTotalTicks(), be.getProcessMode(),
                    be.countNearbyStabilisers(), be.hasReactorResonance() ? 1 : 0};
        }

        @Override protected List<SimpleFluidContent> tanks() {
            return readTanks(be.getFluidHandler(), 4);
        }

        @Override protected boolean click(int button, int arg) {
            if (arg != 0) return false;
            switch (button) {
                case BTN_CONVERT -> be.startConversion();
                case BTN_MODERNISE -> be.startModernisation();
                case BTN_CANCEL -> be.cancelProcess();
                default -> { return false; }
            }
            return true;
        }
    }
}
