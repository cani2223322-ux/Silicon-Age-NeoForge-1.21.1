package com.sc.menu;

import com.sc.block.ArmorStationsAndBlocksSC;
import com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.StationBE;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.energy.Tier;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import com.sc.init.SCContent7;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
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
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class Phase7MenusSC {
    private Phase7MenusSC() {}

    // Wide 1.7.10-scale GUI dimensions with dedicated armor + sword/tool bays (fits 1920x1080 GUI Scale 4 = 480x270!)
    public static final int WIDE_W = 444;
    public static final int WIDE_H = 266;
    public static final int WIDE_INV_X = 148;
    public static final int WIDE_INV_Y = 183;
    public static final int WIDE_HOTBAR_Y = 241;
    public static final int WIDE_UPG_X = 16;
    public static final int WIDE_UPG_Y = 216;

    // Shared Station Menu button IDs
    public static final int BTN_INSTALL_CHIP = 10;      // arg = selected equipment slot (0..3, 6..8, or -1)
    public static final int BTN_EJECT_CHIP = 11;        // arg = (armorSlot << 8) | chipOrdinal
    public static final int BTN_REMOVE_ALL_CHIPS = 12;  // arg = equipment slot (0..3, 6..8)
    public static final int BTN_EJECT_CORE = 13;        // arg = armorSlot 0..3
    public static final int BTN_CORE_MODE = 14;         // arg = (armorSlot << 4) | mode(0..2)
    public static final int BTN_TOGGLE_AUTOFILL = 15;   // arg = 0
    public static final int BTN_CHARGE_ALL = 16;        // arg = 0
    public static final int BTN_SELECT_TAB = 17;        // arg = tab index (keeps server/client Slot#isActive in sync!)
    public static final int BTN_SET_SCHEME = 18;        // arg = (armorSlot << 8) | schemeOrdinal

    public static final int BTN_CONVERT = 20;
    public static final int BTN_MODERNISE = 21;
    public static final int BTN_CANCEL = 22;
    public static final int BTN_EJECT_TOOL_CHIP = 23;   // arg = (slotIdx << 8) | toolChipOrdinal
    public static final int BTN_EJECT_EMP_MOD = 24;     // arg = (slotIdx << 8) | empModuleOrdinal

    private static <T extends BlockEntity> T readBE(
            Inventory inv, FriendlyByteBuf buf, Class<T> type) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (!type.isInstance(be)) {
            throw new IllegalStateException("Invalid menu block entity at " + pos);
        }
        return type.cast(be);
    }

    private static List<SimpleFluidContent> readTanks(IFluidHandler handler, int count) {
        List<SimpleFluidContent> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            result.add(SimpleFluidContent.copyOf(handler.getFluidInTank(i)));
        }
        return result;
    }

    private static final class TabbedSlot extends SlotItemHandler {
        private final BooleanSupplier activeCond;

        TabbedSlot(IItemHandler handler, int index, int x, int y, BooleanSupplier activeCond) {
            super(handler, index, x, y);
            this.activeCond = activeCond;
        }

        @Override
        public boolean isActive() {
            return activeCond.getAsBoolean();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return activeCond.getAsBoolean() && super.mayPlace(stack);
        }

        @Override
        public boolean mayPickup(Player player) {
            return activeCond.getAsBoolean() && super.mayPickup(player);
        }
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
        protected int activeTab = 0;

        protected Base(MenuType<?> type, int id, Inventory inv, T be) {
            super(type, id);
            this.be = Objects.requireNonNull(be);
            owner = inv.player;
            pos = be.getBlockPos().immutable();
        }

        public int getActiveTab() {
            return activeTab;
        }

        public void setClientTab(int tab) {
            this.activeTab = Math.max(0, tab);
        }

        protected final void addTabbedSlot(IItemHandler items, int index, int x, int y, BooleanSupplier cond) {
            addSlot(new TabbedSlot(items, index, x, y, cond));
        }

        protected final void finishStationWide(Inventory inv, IItemHandler upgrades) {
            for (int i = 0; i < 4; i++) {
                addSlot(new SlotItemHandler(upgrades, i, WIDE_UPG_X + i * 20, WIDE_UPG_Y));
            }
            machineSlots = slots.size();
            SCMenuLayout.addPlayerInventory(inv, WIDE_INV_X, WIDE_INV_Y, WIDE_HOTBAR_Y, this::addSlot);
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
        protected boolean click(int button, int arg) { return false; }
        protected boolean click(ServerPlayer sp, int button, int arg) { return click(button, arg); }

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

        protected boolean hasMenuAccess(Player player) { return true; }

        @Override public final boolean stillValid(Player player) {
            return player == owner && !be.isRemoved() && be.getLevel() == player.level()
                    && player.level().isLoaded(pos)
                    && player.level().getBlockEntity(pos) == be
                    && hasMenuAccess(player)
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
                    if (!click(sp, button, arg)) return;
                }
            }
            be.setChanged();
            broadcastChanges();
        }

        protected boolean handleSharedStationClick(StationBE station, ServerPlayer sp, int button, int arg, int maxTab) {
            switch (button) {
                case BTN_SELECT_TAB -> {
                    activeTab = Math.clamp(arg, 0, maxTab);
                    return true;
                }
                case BTN_INSTALL_CHIP -> {
                    int slotIdx = ArmorStationsAndBlocksSC.isEquipmentSlotIndex(arg) ? arg : -1;
                    return station.installModuleIntoSlot(slotIdx);
                }
                case BTN_EJECT_CHIP -> {
                    int armorSlot = (arg >> 8) & 0xF;
                    int chipOrd = arg & 0xFF;
                    if (chipOrd >= ArmorChipKind.values().length) return false;
                    return station.ejectChipFromSlot(armorSlot, ArmorChipKind.byOrdinal(chipOrd), sp);
                }
                case BTN_EJECT_TOOL_CHIP -> {
                    int eqSlot = (arg >> 8) & 0xF;
                    int chipOrd = arg & 0xFF;
                    if (chipOrd >= ToolChipKind.values().length) return false;
                    return station.ejectToolChipFromSlot(eqSlot, ToolChipKind.byOrdinal(chipOrd), sp);
                }
                case BTN_EJECT_EMP_MOD -> {
                    int eqSlot = (arg >> 8) & 0xF;
                    int modOrd = arg & 0xFF;
                    if (modOrd >= EmpModuleKind.values().length) return false;
                    return station.ejectEmpModuleFromSlot(eqSlot, EmpModuleKind.byOrdinal(modOrd), sp);
                }
                case BTN_REMOVE_ALL_CHIPS -> {
                    return station.removeAllChipsFromSlot(arg, sp);
                }
                case BTN_EJECT_CORE -> {
                    return station.ejectCoreFromSlot(arg, sp);
                }
                case BTN_CORE_MODE -> {
                    int armorSlot = (arg >> 4) & 0xF;
                    int mode = arg & 0xF;
                    return station.setCoreModeForSlot(armorSlot, mode);
                }
                case BTN_TOGGLE_AUTOFILL -> {
                    station.setAutoFillGases(!station.isAutoFillGases());
                    return true;
                }
                case BTN_CHARGE_ALL -> {
                    return station.chargeAllNow();
                }
                default -> {
                    return false;
                }
            }
        }

        @Override public final ItemStack quickMoveStack(Player player, int index) {
            if (index < 0 || index >= slots.size() || !stillValid(player)) {
                return ItemStack.EMPTY;
            }
            Slot slot = slots.get(index);
            if (!slot.isActive() || !slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
            ItemStack stack = slot.getItem(), original = stack.copy();
            int end = slots.size(), hotbar = machineSlots + 27;
            boolean moved;
            if (index < machineSlots) {
                moved = moveItemStackTo(stack, machineSlots, end, true);
            } else {
                // Route intelligently into armor (0..3), module (4), capsule (5), or upgrades (6..9)
                moved = moveItemStackTo(stack, 0, machineSlots, false);
            }
            if (!moved && index >= machineSlots) {
                moved = index < hotbar
                        ? moveItemStackTo(stack, hotbar, end, false)
                        : moveItemStackTo(stack, machineSlots, hotbar, false);
            }
            if (!moved || stack.getCount() == original.getCount()) return ItemStack.EMPTY;
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            be.setChanged();
            slot.onTake(player, stack);
            return original;
        }
    }

    /**
     * Wide 412x258 Armor Service Station Menu (Variant A2-v2: [Сборка] [Чипы] [Баки]).
     * Fixed slots: 0..3 armor pieces, 4 chip/core input (active on Tab 0 & 1), 5 fluid capsule (active on Tab 2), 6..9 upgrades.
     */
    public static final class ArmorStationMenu extends Base<ArmorStationBlockEntity> {
        public ArmorStationMenu(int id, Inventory inv, FriendlyByteBuf buf) {
            this(id, inv, readBE(inv, buf, ArmorStationBlockEntity.class));
        }

        public ArmorStationMenu(int id, Inventory inv, ArmorStationBlockEntity be) {
            super(SCContent7.ARMOR_STATION_MENU.get(), id, inv, be);
            IItemHandler items = be.getItemInventory();
            // Menu indices 0..3 -> BE 0..3: Horizontal armor piece slots underneath 3D mannequin
            for (int i = 0; i < 4; i++) {
                addSlot(new SlotItemHandler(items, i, 18 + i * 28, 119));
            }
            // Menu index 4 -> BE 4: Module (Chip / Core / ToolChip / EMP) insertion slot — Tab 0 & 1
            addTabbedSlot(items, 4, 156, 138, () -> activeTab == 0 || activeTab == 1);
            // Menu index 5 -> BE 5: Fluid capsule/bucket slot — Tab 2
            addTabbedSlot(items, 5, 374, 56, () -> activeTab == 2);
            // Menu indices 6..9 -> BE 6,7,8,9: Blade/Weapon/EMP, Drill, Saw/Tool, Shield (aligned with 4 armor slots!)
            addSlot(new SlotItemHandler(items, ArmorStationsAndBlocksSC.SLOT_COMBAT, 18, 152));
            addSlot(new SlotItemHandler(items, ArmorStationsAndBlocksSC.SLOT_DRILL, 74, 152));
            addSlot(new SlotItemHandler(items, ArmorStationsAndBlocksSC.SLOT_SAW, 102, 152));
            addSlot(new SlotItemHandler(items, ArmorStationsAndBlocksSC.SLOT_SHIELD, 46, 152));
            finishStationWide(inv, be.getUpgradeInventory());
        }

        @Override protected long[] snapshot() {
            return new long[]{
                    be.getEnergyStored(), be.getMaxEnergyStored(),
                    be.isPowerOn() ? 1 : 0, be.getRedstoneMode(),
                    be.isAutoFillGases() ? 1 : 0,
                    be.getTankCapacity(0)
            };
        }

        @Override protected List<SimpleFluidContent> tanks() {
            return readTanks(be.getFluidHandler(), 7);
        }

        @Override protected boolean click(ServerPlayer sp, int button, int arg) {
            return handleSharedStationClick(be, sp, button, arg, 2);
        }
    }

    /**
     * Wide 412x258 Singular Service Station Menu (Variant S1-v2: [Сборка] [Чипы] [Баки] [Модернизация]).
     * Fixed slots: 0..3 armor/exo-tool pieces, 4 chip/core input (Tab 0 & 1), 5 fluid capsule (Tab 2), 6..9 upgrades.
     */
    public static final class SingularStationMenu extends Base<SingularStationBlockEntity> {
        public SingularStationMenu(int id, Inventory inv, FriendlyByteBuf buf) {
            this(id, inv, readBE(inv, buf, SingularStationBlockEntity.class));
        }

        public SingularStationMenu(int id, Inventory inv, SingularStationBlockEntity be) {
            super(SCContent7.SINGULAR_STATION_MENU.get(), id, inv, be);
            IItemHandler items = be.getItemInventory();
            // Menu indices 0..3 -> BE 0..3: Vertical armor slots flanking left of 3D cylinder
            for (int i = 0; i < 4; i++) {
                addSlot(new SlotItemHandler(items, i, 12, 24 + i * 21));
            }
            // Menu index 4 -> BE 4: Module (Chip / Core / ToolChip / EMP) insertion slot — Tab 0 & 1
            addTabbedSlot(items, 4, 156, 138, () -> activeTab == 0 || activeTab == 1);
            // Menu index 5 -> BE 5: Fluid capsule/bucket slot — Tab 2
            addTabbedSlot(items, 5, 374, 114, () -> activeTab == 2);
            // Menu indices 6..9 -> BE 6,7,8,9: Blade/Weapon/EMP, Drill, Saw/Tool, Shield (aligned with 4 armor slots!)
            addSlot(new SlotItemHandler(items, ArmorStationsAndBlocksSC.SLOT_COMBAT, 18, 152));
            addSlot(new SlotItemHandler(items, ArmorStationsAndBlocksSC.SLOT_DRILL, 74, 152));
            addSlot(new SlotItemHandler(items, ArmorStationsAndBlocksSC.SLOT_SAW, 102, 152));
            addSlot(new SlotItemHandler(items, ArmorStationsAndBlocksSC.SLOT_SHIELD, 46, 152));
            finishStationWide(inv, be.getUpgradeInventory());
        }

        @Override protected long[] snapshot() {
            return new long[]{
                    be.getEnergyStored(), be.getMaxEnergyStored(),
                    be.isPowerOn() ? 1 : 0, be.getRedstoneMode(),
                    be.getProgressTicks(), be.getTotalTicks(), be.getProcessMode(),
                    be.countNearbyStabilisers(), be.hasReactorResonance() ? 1 : 0,
                    be.isAutoFillGases() ? 1 : 0,
                    be.getTankCapacity(0)
            };
        }

        @Override protected List<SimpleFluidContent> tanks() {
            return readTanks(be.getFluidHandler(), 8);
        }

        @Override protected boolean click(ServerPlayer sp, int button, int arg) {
            if (handleSharedStationClick(be, sp, button, arg, 3)) return true;
            switch (button) {
                case BTN_SET_SCHEME -> {
                    int armorSlot = (arg >> 8) & 0xF;
                    int schemeOrd = arg & 0xFF;
                    return be.applyScheme(SingularScheme.byOrdinal(schemeOrd), armorSlot);
                }
                case BTN_CONVERT -> {
                    if (arg != 0) return false;
                    return be.startConversion();
                }
                case BTN_MODERNISE -> {
                    if (arg != 0) return false;
                    return be.startModernisation();
                }
                case BTN_CANCEL -> {
                    if (arg != 0) return false;
                    return be.cancelProcess();
                }
                default -> {
                    return false;
                }
            }
        }
    }
}
