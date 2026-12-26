package com.sc.menu;

import com.sc.block.BlockFarmSC.FarmBlockEntity;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.block.BlockQuarrySC.QuarryBlockEntity;
import com.sc.block.BlockReplicatorSC.ReplicatorBlockEntity;
import com.sc.energy.Tier;
import com.sc.item.QuarryItemsSC.ItemDrillHeadSC;
import com.sc.machine.UpgradeType;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.*;

import static com.sc.menu.SCMenuLayout.*;

public final class Phase5MenusSC {
    private Phase5MenusSC() {}

    // Shared / existing button IDs (never renumber)
    public static final int BTN_MODE = 10, BTN_RANGE = 11, BTN_MOB = 12,
            BTN_PROJECTILE = 13, BTN_EXPLOSION = 14, BTN_RADIATION = 15,
            BTN_SCAN = 20, BTN_PREV = 21, BTN_NEXT = 22,
            BTN_LIMIT = 30, BTN_FATTEN = 31, BTN_OFF_X_MINUS = 32, BTN_OFF_X_PLUS = 33,
            BTN_OFF_Z_MINUS = 34, BTN_OFF_Z_PLUS = 35, BTN_CENTRE = 36, BTN_SHOW = 37,
            BTN_CLEAR_WATER = 38, BTN_RUN = 40;

    // Quarry / Exo Drill button IDs
    public static final int BTN_Q_TAB = 50,
            BTN_Q_RESET = 51,
            BTN_Q_TAKE_XP = 52,
            BTN_Q_POWER_MODE = 53,
            BTN_Q_SIZE_X = 54,
            BTN_Q_SIZE_Z = 55,
            BTN_Q_OFF_X = 56,
            BTN_Q_OFF_Z = 57,
            BTN_Q_RESET_OFF = 58,
            BTN_Q_BOTTOM_Y = 59,
            BTN_Q_SHAPE = 60,
            BTN_Q_REPLACE = 61,
            BTN_Q_SHOW_ZONE = 62,
            BTN_Q_SCAN = 63,
            BTN_Q_FILTER_MODE = 64,
            BTN_Q_OUT_SIDE = 65,
            BTN_Q_TOGGLE_MOD = 66,
            BTN_Q_FORTUNE = 67,
            BTN_Q_CLEAR_PUMP = 68,
            BTN_Q_CLEAR_WASH = 69,
            BTN_Q_VFLAG = 70,
            BTN_Q_BRIGHT = 71,
            BTN_Q_COLOR_FRAME = 72,
            BTN_Q_COLOR_PLANE = 73;

    // Force Field Generator extended button IDs
    public static final int BTN_F_HEIGHT = 110,
            BTN_F_OFF_X = 111,
            BTN_F_OFF_Y = 112,
            BTN_F_OFF_Z = 113,
            BTN_F_RESET_OFF = 114,
            BTN_F_SHOW = 115,
            BTN_F_NO_SPAWN = 116,
            BTN_F_NO_ENDER = 117,
            BTN_F_HEAL = 118,
            BTN_F_CHARGE = 119,
            BTN_F_PRIVATE = 120,
            BTN_F_PUSH = 121,
            BTN_F_EMP = 122,
            BTN_F_TAB = 123,
            BTN_F_OUTLINE = 124,
            BTN_F_DASH = 125,
            BTN_F_ANIM = 126,
            BTN_F_BRIGHT = 127,
            BTN_F_BEAMS = 128,
            BTN_F_COLOR_SHELL = 129,
            BTN_F_COLOR_OUTLINE = 130,
            BTN_F_MAGIC = 131;

    // Extra action IDs (MenuExtraActionPayload)
    public static final int EXTRA_ADD_TRUST = 1,
            EXTRA_DEL_TRUST = 2,
            EXTRA_SET_GHOST = 10,
            EXTRA_CLEAR_GHOST = 11;

    private static long flag(boolean value) { return value ? 1L : 0L; }

    private static SimpleFluidContent fluid(IFluidHandler tank) {
        return SimpleFluidContent.copyOf(tank.getFluidInTank(0));
    }

    private static <T extends BlockEntity> T readBE(
            Inventory inv, FriendlyByteBuf buf, Class<T> type) {
        BlockPos pos = buf.readBlockPos();
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (!type.isInstance(be))
            throw new IllegalStateException("Invalid menu block entity at " + pos);
        return type.cast(be);
    }

    public static class TabSlot extends SlotItemHandler {
        private final boolean outputOnly;
        private boolean visible = true;

        public TabSlot(IItemHandler handler, int index, int x, int y, boolean outputOnly) {
            super(handler, index, x, y);
            this.outputOnly = outputOnly;
        }

        public void setVisible(boolean v) { this.visible = v; }

        @Override public boolean isActive() { return visible; }

        @Override public boolean mayPlace(ItemStack stack) {
            return visible && !outputOnly && super.mayPlace(stack);
        }

        @Override public boolean mayPickup(Player player) {
            return visible && super.mayPickup(player);
        }
    }

    public static class PlayerTabSlot extends Slot {
        private boolean visible = true;

        public PlayerTabSlot(Inventory inv, int index, int x, int y) {
            super(inv, index, x, y);
        }

        public void setVisible(boolean v) { this.visible = v; }

        @Override public boolean isActive() { return visible; }
    }

    public abstract static class Base<T extends BlockEntity>
            extends AbstractContainerMenu implements ISyncedMenuSC {
        protected final T be;
        private final Player owner;
        private final BlockPos pos;
        private int machineSlots;
        private long[] state = new long[0];
        private List<SimpleFluidContent> fluids = List.of();
        private List<String> syncedStrings = List.of();
        private List<ItemStack> syncedGhosts = List.of();
        private boolean extrasSentOnce;

        protected Base(MenuType<?> type, int id, Inventory inv, T be) {
            super(type, id);
            this.be = Objects.requireNonNull(be);
            owner = inv.player;
            pos = be.getBlockPos().immutable();
        }

        protected final void grid(IItemHandler items, int first, int count,
                                  int columns, int x, int y, boolean output) {
            for (int i = 0; i < count; i++) {
                int sx = x + i % columns * 18, sy = y + i / columns * 18;
                addSlot(new SlotItemHandler(items, first + i, sx, sy) {
                    @Override public boolean mayPlace(ItemStack stack) {
                        return !output && super.mayPlace(stack);
                    }
                });
            }
        }

        protected final void finish(Inventory inv, IItemHandler upgrades) {
            grid(upgrades, 0, 4, 4, UPG_X, UPG_Y, false);
            machineSlots = slots.size();
            SCMenuLayout.addPlayerInventory(inv, INV_X, INV_Y, HOTBAR_Y, this::addSlot);
        }

        protected final void finishTall(Inventory inv, IItemHandler upgrades) {
            grid(upgrades, 0, 4, 4, UPG_X, TALL_UPG_Y, false);
            machineSlots = slots.size();
            SCMenuLayout.addPlayerInventory(inv, INV_X, TALL_INV_Y, TALL_HOTBAR_Y, this::addSlot);
        }

        protected final void setMachineSlotsCount(int count) {
            this.machineSlots = count;
        }

        protected abstract long[] snapshot();
        protected List<SimpleFluidContent> tanks() { return List.of(); }
        protected List<String> extraStrings() { return List.of(); }
        protected List<ItemStack> extraGhosts() { return List.of(); }
        protected abstract boolean click(int button, int arg);
        protected boolean click(ServerPlayer sp, int button, int arg) { return click(button, arg); }
        protected boolean extraAction(ServerPlayer sp, int action, int slot, String text, ItemStack sample) {
            return false;
        }

        public final long value(int index) {
            return index >= 0 && index < state.length ? state[index] : 0L;
        }

        public final Tier getSyncedInputTier() {
            if (state.length < 3) return Tier.LV;
            int ord = (int) state[state.length - 3];
            Tier[] vals = Tier.values();
            return ord >= 0 && ord < vals.length ? vals[ord] : Tier.LV;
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

        public final List<String> syncedStrings() { return syncedStrings; }

        public final ItemStack syncedGhostAt(int index) {
            return index >= 0 && index < syncedGhosts.size()
                    ? syncedGhosts.get(index) : ItemStack.EMPTY;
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

        private static boolean stacksEqual(List<ItemStack> a, List<ItemStack> b) {
            if (a.size() != b.size()) return false;
            for (int i = 0; i < a.size(); i++) {
                if (!ItemStack.isSameItemSameComponents(a.get(i), b.get(i))) return false;
            }
            return true;
        }

        @Override public final void broadcastChanges() {
            super.broadcastChanges();
            if (!(owner instanceof ServerPlayer sp) || sp.containerMenu != this) return;
            long[] raw = snapshot();
            long[] next = Arrays.copyOf(raw, raw.length + 3);
            if (be instanceof com.sc.blockentity.BlockEntityEnergyBase ebe) {
                Tier line = ebe.strongestAdjacentLineTier();
                next[raw.length] = ebe.inputTier().ordinal();
                next[raw.length + 1] = line == null ? -1L : line.ordinal();
                next[raw.length + 2] = ebe.acceptsAnyVoltage() ? 1L : 0L;
            } else {
                next[raw.length] = Tier.LV.ordinal();
                next[raw.length + 1] = -1L;
                next[raw.length + 2] = 0L;
            }
            List<SimpleFluidContent> contents = tanks();
            if (!Arrays.equals(state, next) || !fluids.equals(contents)) {
                state = next;
                fluids = List.copyOf(contents);
                SCNetwork.sendMenuState(sp, containerId, state, fluids);
            }
            List<String> nextStrings = extraStrings();
            List<ItemStack> nextGhosts = extraGhosts();
            if ((!nextStrings.isEmpty() || !nextGhosts.isEmpty() || extrasSentOnce)
                    && (!extrasSentOnce || !syncedStrings.equals(nextStrings)
                        || !stacksEqual(syncedGhosts, nextGhosts))) {
                extrasSentOnce = true;
                syncedStrings = List.copyOf(nextStrings);
                List<ItemStack> copy = new ArrayList<>(nextGhosts.size());
                for (ItemStack st : nextGhosts) copy.add(st == null ? ItemStack.EMPTY : st.copy());
                syncedGhosts = List.copyOf(copy);
                SCNetwork.sendMenuExtras(sp, containerId, syncedStrings, syncedGhosts);
            }
        }

        @Override public final void applySyncedState(long[] values,
                                                     List<SimpleFluidContent> contents) {
            if (!owner.level().isClientSide) return;
            state = values.clone();
            fluids = List.copyOf(contents);
        }

        @Override public final void applySyncedExtras(List<String> strings, List<ItemStack> ghostItems) {
            if (!owner.level().isClientSide) return;
            syncedStrings = List.copyOf(strings);
            List<ItemStack> copy = new ArrayList<>(ghostItems.size());
            for (ItemStack st : ghostItems) copy.add(st == null ? ItemStack.EMPTY : st.copy());
            syncedGhosts = List.copyOf(copy);
        }

        @Override public final void handleClientButton(ServerPlayer sp, BlockPos target,
                                                        int button, int arg) {
            if (sp.containerMenu != this || !pos.equals(target) || !sp.mayBuild()
                    || sp.isSpectator() || !stillValid(sp) || !hasMenuAccess(sp)) return;
            if (click(sp, button, arg)) {
                be.setChanged();
                broadcastChanges();
            }
        }

        @Override public final void handleExtraAction(ServerPlayer sp, BlockPos target,
                                                      int action, int slot, String text, ItemStack sample) {
            if (sp.containerMenu != this || !pos.equals(target) || !sp.mayBuild()
                    || sp.isSpectator() || !stillValid(sp) || !hasMenuAccess(sp)) return;
            if (extraAction(sp, action, slot, text, sample)) {
                be.setChanged();
                broadcastChanges();
            }
        }

        @Override public final ItemStack quickMoveStack(Player player, int index) {
            if (index < 0 || index >= slots.size() || !stillValid(player) || !hasMenuAccess(player))
                return ItemStack.EMPTY;
            Slot slot = slots.get(index);
            if (!slot.isActive() || !slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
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
            be.setChanged();
            slot.onTake(player, stack);
            return original;
        }
    }

    public static final class FieldGeneratorMenu extends Base<FieldGeneratorBlockEntity> {
        public static final int TAB_FIELD = 0, TAB_FUNCS = 1, TAB_ACCESS = 2,
                TAB_MAP = 3, TAB_UPGRADES = 4, TAB_ZONE = 5;

        public static final int SLOT_BATTERY = 0;
        public static final int FIRST_UPGRADE_SLOT = 1;
        public static final int FG_UPG_X = 106, FG_UPG_Y = 58;

        public static final int FG_ENERGY = 0, FG_MAX_ENERGY = 1, FG_POWER = 2, FG_REDSTONE = 3,
                FG_MODE = 4, FG_RANGE = 5, FG_MOB = 6, FG_PROJ = 7, FG_EXPLOSION = 8,
                FG_RAD = 9, FG_ACTIVE = 10, FG_NODES = 11, FG_HEIGHT = 12,
                FG_OFF_X = 13, FG_OFF_Y = 14, FG_OFF_Z = 15, FG_SHOW = 16,
                FG_MAINT_EU = 17, FG_NO_SPAWN = 18, FG_NO_ENDER = 19, FG_HEAL = 20,
                FG_CHARGE = 21, FG_PRIVATE = 22, FG_PUSH = 23, FG_EMP = 24,
                FG_IS_SLAVE = 25, FG_UPG_ENERGY = 26, FG_UPG_TRANS = 27, FG_UPG_UNIV = 28,
                FG_OUTLINE_MODE = 29, FG_DASH = 30, FG_ANIM = 31, FG_BRIGHT = 32,
                FG_BEAMS = 33, FG_COLOR_SHELL = 34, FG_COLOR_OUTLINE = 35,
                FG_MAGIC_MODE = 36;

        private final List<TabSlot> upgradeSlots = new ArrayList<>(4);
        private final List<PlayerTabSlot> playerSlots = new ArrayList<>(36);
        private int activeTab = TAB_FIELD;

        public FieldGeneratorMenu(MenuType<?> type, int id, Inventory inv, FriendlyByteBuf buf) {
            this(type, id, inv, readBE(inv, buf, FieldGeneratorBlockEntity.class));
        }

        public FieldGeneratorMenu(MenuType<?> type, int id, Inventory inv,
                                  FieldGeneratorBlockEntity be) {
            super(type, id, inv, be);
            // Slot 0: battery always visible under right gauge column (316x264 layout)
            addSlot(new SlotItemHandler(be.getBatteryInventory(), 0, Q_BATTERY_X, Q_BATTERY_Y) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return super.mayPlace(stack);
                }
                @Override public boolean mayPickup(Player player) {
                    return be.access(player) && super.mayPickup(player);
                }
            });
            // Slots 1..4: 4 upgrades visible on TAB_UPGRADES (like 1.7.10)
            IItemHandler upgs = be.getUpgradeInventory();
            for (int i = 0; i < 4; i++) {
                TabSlot s = new TabSlot(upgs, i, FG_UPG_X + i * 18, FG_UPG_Y, false) {
                    @Override public boolean mayPickup(Player player) {
                        return be.access(player) && super.mayPickup(player);
                    }
                };
                upgradeSlots.add(s);
                addSlot(s);
            }
            setMachineSlotsCount(slots.size());
            // Player inventory visible ONLY on TAB_UPGRADES (like 1.7.10)
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    PlayerTabSlot ps = new PlayerTabSlot(inv, 9 + row * 9 + col,
                            Q_INV_X + col * 18, Q_INV_Y + row * 18);
                    playerSlots.add(ps);
                    addSlot(ps);
                }
            }
            for (int col = 0; col < 9; col++) {
                PlayerTabSlot ps = new PlayerTabSlot(inv, col, Q_INV_X + col * 18, Q_HOTBAR_Y);
                playerSlots.add(ps);
                addSlot(ps);
            }
            setActiveTab(TAB_FIELD);
        }

        @Override protected boolean hasMenuAccess(Player player) {
            return be.access(player);
        }

        public int getActiveTab() { return activeTab; }

        public boolean showsInventoryOnTab(int tab) {
            return tab == TAB_UPGRADES;
        }

        public void setActiveTab(int tab) {
            this.activeTab = Math.clamp(tab, TAB_FIELD, TAB_ZONE);
            boolean show = showsInventoryOnTab(activeTab);
            for (TabSlot s : upgradeSlots) s.setVisible(show);
            for (PlayerTabSlot ps : playerSlots) ps.setVisible(show);
        }

        @Override protected long[] snapshot() {
            return new long[]{
                    be.getEnergyStored(),
                    be.getMaxEnergyStored(),
                    flag(be.isPowerOn()),
                    be.getRedstoneMode(),
                    be.getFieldMode().ordinal(),
                    be.getRange(),
                    flag(be.isMobRepel()),
                    flag(be.isProjectileDeflect()),
                    flag(be.isExplosionShield()),
                    flag(be.isRadiationShield()),
                    flag(be.isFieldActive()),
                    be.getActiveClusterNodes().size(),
                    be.getCustomHeight(),
                    be.getOffX(),
                    be.getOffY(),
                    be.getOffZ(),
                    flag(be.isShowShell()),
                    be.isFieldActive() ? be.getLastMaintenanceEu() : be.getMaintenanceEuPerTick(),
                    flag(be.isNoSpawn()),
                    flag(be.isNoEnder()),
                    flag(be.isHealPlayers()),
                    flag(be.isWirelessCharge()),
                    flag(be.isPrivateZone()),
                    flag(be.isPushStrangers()),
                    flag(be.isEmpScreen()),
                    flag(be.getMasterPos() != null),
                    be.upgradeCount(UpgradeType.ENERGY_STORAGE),
                    be.upgradeCount(UpgradeType.TRANSFORMER),
                    be.upgradeCount(UpgradeType.UNIVERSAL_TRANSFORMER),
                    be.getOutlineMode(),
                    flag(be.isOutlineDash()),
                    be.getAnimMode(),
                    be.getBrightness(),
                    flag(be.isShowBeams()),
                    be.getColorShell(),
                    be.getColorOutline(),
                    be.getMagicShieldMode()
            };
        }

        @Override protected List<String> extraStrings() {
            List<String> list = new ArrayList<>();
            list.add("o:" + be.getOwnerName());
            BlockPos base = be.getBlockPos();
            for (BlockPos n : be.getActiveClusterNodes()) {
                list.add("n:" + (n.getX() - base.getX()) + "," + (n.getZ() - base.getZ()));
            }
            for (String t : be.getTrusted()) {
                list.add("t:" + t);
            }
            return list;
        }

        @Override protected boolean click(int button, int arg) {
            switch (button) {
                case BTN_POWER -> be.setPowerOn(!be.isPowerOn());
                case BTN_REDSTONE -> {
                    if (arg < 0 || arg > 2) return false;
                    be.setRedstoneMode(arg);
                }
                case BTN_MODE -> be.setFieldMode(be.getFieldMode().next());
                case BTN_RANGE -> {
                    if (arg < 1 || arg > 64) return false;
                    be.setRange(arg);
                }
                case BTN_F_HEIGHT -> {
                    if (arg < 0 || arg > 64) return false;
                    be.setCustomHeight(arg);
                }
                case BTN_F_OFF_X -> be.adjustOffset(Math.clamp(arg, -16, 16), 0, 0);
                case BTN_F_OFF_Y -> be.adjustOffset(0, Math.clamp(arg, -16, 16), 0);
                case BTN_F_OFF_Z -> be.adjustOffset(0, 0, Math.clamp(arg, -16, 16));
                case BTN_F_RESET_OFF -> be.resetOffset();
                case BTN_F_SHOW -> be.setShowShell(!be.isShowShell());
                case BTN_F_TAB -> {
                    setActiveTab(arg);
                    return false;
                }
                case BTN_F_OUTLINE -> be.cycleOutlineMode();
                case BTN_F_DASH -> be.setOutlineDash(!be.isOutlineDash());
                case BTN_F_ANIM -> be.cycleAnimMode();
                case BTN_F_BRIGHT -> be.cycleBrightness();
                case BTN_F_BEAMS -> be.setShowBeams(!be.isShowBeams());
                case BTN_F_COLOR_SHELL -> be.cycleColorShell();
                case BTN_F_COLOR_OUTLINE -> be.cycleColorOutline();
                case BTN_MOB -> be.setMobRepel(!be.isMobRepel());
                case BTN_PROJECTILE -> be.setProjectileDeflect(!be.isProjectileDeflect());
                case BTN_EXPLOSION -> be.setExplosionShield(!be.isExplosionShield());
                case BTN_RADIATION -> be.setRadiationShield(!be.isRadiationShield());
                case BTN_F_NO_SPAWN -> be.setNoSpawn(!be.isNoSpawn());
                case BTN_F_NO_ENDER -> be.setNoEnder(!be.isNoEnder());
                case BTN_F_HEAL -> be.setHealPlayers(!be.isHealPlayers());
                case BTN_F_CHARGE -> be.setWirelessCharge(!be.isWirelessCharge());
                case BTN_F_PRIVATE -> be.setPrivateZone(!be.isPrivateZone());
                case BTN_F_PUSH -> be.setPushStrangers(!be.isPushStrangers());
                case BTN_F_EMP -> be.setEmpScreen(!be.isEmpScreen());
                case BTN_F_MAGIC -> be.cycleMagicShieldMode();
                default -> { return false; }
            }
            return true;
        }

        @Override protected boolean extraAction(ServerPlayer sp, int action, int slot, String text, ItemStack sample) {
            if (!be.access(sp)) return false;
            return switch (action) {
                case EXTRA_ADD_TRUST -> be.addTrusted(text);
                case EXTRA_DEL_TRUST -> be.removeTrusted(text);
                default -> false;
            };
        }
    }

    public static final class ReplicatorMenu extends Base<ReplicatorBlockEntity> {
        public ReplicatorMenu(MenuType<?> type, int id, Inventory inv, FriendlyByteBuf buf) {
            this(type, id, inv, readBE(inv, buf, ReplicatorBlockEntity.class));
        }

        public ReplicatorMenu(MenuType<?> type, int id, Inventory inv, ReplicatorBlockEntity be) {
            super(type, id, inv, be);
            IItemHandler items = be.getItemInventory();
            addSlot(new SlotItemHandler(items, 0, 62, 34));
            addSlot(new SlotItemHandler(items, 1, 62, 76) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
            addSlot(new SlotItemHandler(items, 2, 160, 38));
            addSlot(new SlotItemHandler(items, 3, 160, 74) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
            addSlot(new SlotItemHandler(items, 4, 20, 44));
            addSlot(new SlotItemHandler(items, 5, BATTERY_X, BATTERY_Y));
            finish(inv, be.getUpgradeInventory());
        }

        private List<?> patterns() {
            Object p = be.getPatterns();
            if (p instanceof Map<?, ?> map) return new ArrayList<>(map.keySet());
            return p instanceof Collection<?> c ? new ArrayList<>(c) : List.of();
        }

        @Override protected long[] snapshot() {
            List<?> p = patterns();
            return new long[]{be.getEnergyStored(), be.getMaxEnergyStored(),
                    flag(be.isPowerOn()), be.getRedstoneMode(), be.getRunMode(),
                    p.size(), p.indexOf(be.getSelectedKey()), be.getProgress(),
                    be.getTotalTicks(), flag(be.isScanning()), flag(be.isReplicating())};
        }

        @Override protected List<SimpleFluidContent> tanks() {
            return List.of(fluid(be.getMatterTank()));
        }

        @Override protected boolean click(int button, int arg) {
            if (button != BTN_MODE && button != BTN_REDSTONE && arg != 0) return false;
            switch (button) {
                case BTN_POWER -> be.setPowerOn(!be.isPowerOn());
                case BTN_REDSTONE, BTN_MODE -> {
                    if (arg < 0 || arg > 2) return false;
                    if (button == BTN_MODE) be.setRunMode(arg);
                    else be.setRedstoneMode(arg);
                }
                case BTN_SCAN -> {
                    if (be.isScanning() || be.isReplicating()) return false;
                    be.startScan();
                }
                case BTN_PREV, BTN_NEXT -> {
                    List<?> p = patterns();
                    if (p.isEmpty() || be.isScanning() || be.isReplicating()) return false;
                    int i = p.indexOf(be.getSelectedKey());
                    if (i < 0) i = button == BTN_NEXT ? -1 : 0;
                    be.selectPatternIndex(Math.floorMod(i + (button == BTN_NEXT ? 1 : -1), p.size()));
                }
                default -> { return false; }
            }
            return true;
        }
    }

    public static final class FarmMenu extends Base<FarmBlockEntity> {
        public static final int SEED_X = 13, SEED_Y = 49, OUT_X = 74, OUT_Y = 49;
        public static final int EXTRA_X = 13, EXTRA_Y = 96;

        public FarmMenu(MenuType<?> type, int id, Inventory inv, FriendlyByteBuf buf) {
            this(type, id, inv, readBE(inv, buf, FarmBlockEntity.class));
        }

        public FarmMenu(MenuType<?> type, int id, Inventory inv, FarmBlockEntity be) {
            super(type, id, inv, be);
            boolean livestock = be.getFarmKind() == com.sc.block.BlockFarmSC.FarmKind.LIVESTOCK;
            grid(be.getItemInventory(), 0, 6, 3, SEED_X, SEED_Y, false);
            grid(be.getItemInventory(), 6, 9, 3, OUT_X, OUT_Y, true);
            if (livestock) {
                addSlot(new SlotItemHandler(be.getItemInventory(), FarmBlockEntity.SLOT_EXTRA_0, EXTRA_X, EXTRA_Y) {
                    @Override public boolean mayPlace(ItemStack stack) {
                        return stack.is(net.minecraft.world.item.Items.SHEARS);
                    }
                    @Override public int getMaxStackSize() { return 1; }
                });
                addSlot(new SlotItemHandler(be.getItemInventory(), FarmBlockEntity.SLOT_EXTRA_1, -2000, -2000) {
                    @Override public boolean mayPlace(ItemStack stack) { return false; }
                });
            } else {
                for (int i = 0; i < 2; i++) {
                    addSlot(new SlotItemHandler(be.getItemInventory(),
                            FarmBlockEntity.SLOT_EXTRA_0 + i, EXTRA_X + i * 18, EXTRA_Y) {
                        @Override public boolean mayPlace(ItemStack stack) {
                            return stack.is(net.minecraft.world.item.Items.BONE_MEAL);
                        }
                    });
                }
            }
            finish(inv, be.getUpgradeInventory());
        }

        public com.sc.block.BlockFarmSC.FarmKind getFarmKind() {
            return be.getFarmKind();
        }

        @Override protected long[] snapshot() {
            return new long[]{
                    be.getEnergyStored(),
                    be.getMaxEnergyStored(),
                    flag(be.isPowerOn()),
                    be.getRedstoneMode(),
                    be.getFarmKind().ordinal(),
                    be.getMode(),
                    be.getHerdLimit(),
                    flag(be.isFatten()),
                    be.getDoneOps(),
                    be.getOffX(),
                    be.getOffZ(),
                    flag(be.isShowing()),
                    be.getInZoneCount(),
                    ((long) be.halfSize() << 1) | flag(be.isActiveNow())
            };
        }

        @Override protected List<SimpleFluidContent> tanks() { return List.of(fluid(be.getWaterTank())); }

        @Override protected boolean click(int button, int arg) {
            switch (button) {
                case BTN_POWER -> be.setPowerOn(!be.isPowerOn());
                case BTN_REDSTONE -> {
                    if (arg < 0 || arg > 2) return false;
                    be.setRedstoneMode(arg);
                }
                case BTN_MODE -> {
                    int max = be.getFarmKind() == com.sc.block.BlockFarmSC.FarmKind.LIVESTOCK ? 3 : 2;
                    if (arg < 0 || arg > max) return false;
                    be.setMode(arg);
                }
                case BTN_LIMIT -> {
                    if (arg < 2 || arg > 256) return false;
                    be.setHerdLimit(arg);
                }
                case BTN_FATTEN -> {
                    if (arg != 0) return false;
                    be.setFatten(!be.isFatten());
                }
                case BTN_OFF_X_MINUS -> be.changeOffset(0, -1);
                case BTN_OFF_X_PLUS -> be.changeOffset(0, 1);
                case BTN_OFF_Z_MINUS -> be.changeOffset(2, -1);
                case BTN_OFF_Z_PLUS -> be.changeOffset(2, 1);
                case BTN_CENTRE -> be.centreOffsets();
                case BTN_SHOW -> be.toggleShow();
                case BTN_CLEAR_WATER -> be.clearWaterTank();
                default -> { return false; }
            }
            return true;
        }
    }

    public static final class QuarryMenu extends Base<QuarryBlockEntity> {
        // Tab constants
        public static final int TAB_MAIN = 0, TAB_ZONE = 1, TAB_MAP_LENS = 2,
                TAB_OUTPUT = 3, TAB_FUNCS = 4, TAB_MODULES = 5, TAB_TANKS = 6;

        // Wide 316x264 slot coordinates (holo screen x=8..276, short y=34..170)
        public static final int OUT_X = 61, OUT_Y = 108;
        public static final int MOD_X = 61, MOD_Y = 52;
        public static final int HEAD_X = 24, SCANNER_X = 68, CARD_X = 112, TOOLS_Y = 128;
        public static final int Q_UPG_X = 186, Q_UPG_Y = 128;
        public static final int LENS_X = 16, LENS_Y = 54;
        public static final int SLOT_BATTERY = 56;
        public static final int FIRST_UPGRADE_SLOT = 57;

        // Snapshot indices
        public static final int Q_ENERGY = 0, Q_MAX_ENERGY = 1, Q_POWER = 2, Q_REDSTONE = 3,
                Q_EXO = 4, Q_TIER = 5, Q_RUNNING = 6, Q_DONE = 7,
                Q_LAYER_Y = 8, Q_BOTTOM_Y = 9, Q_MINED = 10, Q_LAST_EU = 11,
                Q_HEAD_DMG = 12, Q_HEAD_MAX = 13, Q_SIZE_X = 14, Q_SIZE_Z = 15,
                Q_MAX_SIZE = 16, Q_OFF_X = 17, Q_OFF_Z = 18, Q_SHAPE = 19,
                Q_REPLACE = 20, Q_SHOW_ZONE = 21, Q_POWER_MODE = 22, Q_STORED_XP = 23,
                Q_FILTER_MODE = 24, Q_OUT_SIDE = 25, Q_DISABLED_MASK = 26, Q_FORTUNE_CAP = 27,
                Q_UNLOCKED_MODS = 28, Q_UNLOCKED_LENSES = 29, Q_UNLOCKED_TANKS = 30,
                Q_PUMP_CAP = 31, Q_WASH_CAP = 32, Q_SCAN_ORES = 33,
                Q_MAP_LO = 34, Q_MAP_HI = 35, Q_WORK_PCT = 36,
                Q_HAS_HEAD = 37, Q_HAS_SCANNER = 38, Q_HAS_CARD = 39,
                Q_INSTALLED_MASK = 40, Q_FORTUNE_MODS = 41, Q_BLOCK_Y = 42,
                Q_SHOW_MODE = 43, Q_VFLAGS = 44, Q_BRIGHTNESS = 45,
                Q_COLOR_FRAME = 46, Q_COLOR_PLANE = 47;

        private final List<TabSlot> outputSlots = new ArrayList<>(27);
        private final List<TabSlot> moduleSlots = new ArrayList<>(18);
        private final TabSlot headSlot;
        private final TabSlot scannerSlot;
        private final TabSlot cardSlot;
        private final List<TabSlot> lensSlots = new ArrayList<>(8);
        private final List<TabSlot> upgradeSlots = new ArrayList<>(4);
        private final List<PlayerTabSlot> playerSlots = new ArrayList<>(36);
        private int activeTab = TAB_MAIN;

        public QuarryMenu(MenuType<?> type, int id, Inventory inv, FriendlyByteBuf buf) {
            this(type, id, inv, readBE(inv, buf, QuarryBlockEntity.class));
        }

        public QuarryMenu(MenuType<?> type, int id, Inventory inv, QuarryBlockEntity be) {
            super(type, id, inv, be);
            IItemHandler items = be.getItemInventory();
            // 0..26: 27 output slots (9x3) on TAB_OUTPUT
            for (int i = 0; i < 27; i++) {
                TabSlot s = new TabSlot(items, i, OUT_X + (i % 9) * 18, OUT_Y + (i / 9) * 18, true);
                outputSlots.add(s);
                addSlot(s);
            }
            // 27..44: 18 module slots (9x2) on TAB_MODULES
            for (int i = 0; i < 18; i++) {
                TabSlot s = new TabSlot(items, 27 + i, MOD_X + (i % 9) * 18, MOD_Y + (i / 9) * 18, false);
                moduleSlots.add(s);
                addSlot(s);
            }
            // 45..47: tools on TAB_MODULES
            headSlot = new TabSlot(items, 45, HEAD_X, TOOLS_Y, false);
            scannerSlot = new TabSlot(items, 46, SCANNER_X, TOOLS_Y, false);
            cardSlot = new TabSlot(items, 47, CARD_X, TOOLS_Y, false);
            addSlot(headSlot);
            addSlot(scannerSlot);
            addSlot(cardSlot);
            // 48..55: 8 ore lenses (4x2) on TAB_MAP_LENS (XV only)
            for (int i = 0; i < 8; i++) {
                TabSlot s = new TabSlot(items, 48 + i, LENS_X + (i % 4) * 18, LENS_Y + (i / 4) * 18, false);
                lensSlots.add(s);
                addSlot(s);
            }
            // 56: Battery slot always visible under right gauge column
            addSlot(new SlotItemHandler(be.getBatteryInventory(), 0, Q_BATTERY_X, Q_BATTERY_Y));
            // 57..60: 4 machine upgrade slots on TAB_MODULES
            IItemHandler upgs = be.getUpgradeInventory();
            for (int i = 0; i < 4; i++) {
                TabSlot s = new TabSlot(upgs, i, Q_UPG_X + i * 18, Q_UPG_Y, false);
                upgradeSlots.add(s);
                addSlot(s);
            }
            setMachineSlotsCount(slots.size());
            // Player inventory shown only on tabs that host item slots (like 1.7.10)
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    PlayerTabSlot ps = new PlayerTabSlot(inv, 9 + row * 9 + col,
                            Q_INV_X + col * 18, Q_INV_Y + row * 18);
                    playerSlots.add(ps);
                    addSlot(ps);
                }
            }
            for (int col = 0; col < 9; col++) {
                PlayerTabSlot ps = new PlayerTabSlot(inv, col, Q_INV_X + col * 18, Q_HOTBAR_Y);
                playerSlots.add(ps);
                addSlot(ps);
            }
            setActiveTab(TAB_MAIN);
        }

        public boolean isExo() { return be.isExo(); }
        public Tier getBaseTier() { return be.getBaseTier(); }
        @Override protected boolean hasMenuAccess(Player player) {
            return be.hasAccess(player);
        }

        public int getActiveTab() { return activeTab; }

        public boolean showsInventoryOnTab(int tab) {
            return tab == TAB_OUTPUT || tab == TAB_MODULES || (tab == TAB_MAP_LENS && be.isExo());
        }

        public List<QuarryBlockEntity.ExoOreChance> computeExoChancesClient() {
            long inst = value(Q_INSTALLED_MASK);
            long dis = value(Q_DISABLED_MASK);
            boolean deep = ((inst & (1L << com.sc.machine.QuarryModuleKind.DEEP_SCAN.ordinal())) != 0L)
                    && ((dis & (1L << com.sc.machine.QuarryModuleKind.DEEP_SCAN.ordinal())) == 0L);
            boolean stab = ((inst & (1L << com.sc.machine.QuarryModuleKind.STABILIZER.ordinal())) != 0L)
                    && ((dis & (1L << com.sc.machine.QuarryModuleKind.STABILIZER.ordinal())) == 0L);
            int unlocked = (int) Math.max(4, value(Q_UNLOCKED_LENSES));
            return be.computeExoChances(deep, stab, unlocked);
        }

        public void setActiveTab(int tab) {
            int maxTab = be.isExo() ? TAB_MODULES : TAB_TANKS;
            this.activeTab = Math.clamp(tab, TAB_MAIN, maxTab);
            boolean exo = be.isExo();
            int unlockedMods = (int) (value(Q_UNLOCKED_MODS) > 0 ? value(Q_UNLOCKED_MODS) : be.getUnlockedModuleSlots());
            int unlockedLenses = (int) (value(Q_UNLOCKED_LENSES) > 0 ? value(Q_UNLOCKED_LENSES) : be.getUnlockedLensSlots());
            for (TabSlot s : outputSlots) s.setVisible(activeTab == TAB_OUTPUT);
            for (int i = 0; i < moduleSlots.size(); i++) {
                moduleSlots.get(i).setVisible(activeTab == TAB_MODULES && i < unlockedMods);
            }
            headSlot.setVisible(activeTab == TAB_MODULES && !exo);
            scannerSlot.setVisible(activeTab == TAB_MODULES);
            cardSlot.setVisible(activeTab == TAB_MODULES && !exo);
            for (int i = 0; i < lensSlots.size(); i++) {
                lensSlots.get(i).setVisible(activeTab == TAB_MAP_LENS && exo && i < unlockedLenses);
            }
            for (TabSlot s : upgradeSlots) {
                s.setVisible(activeTab == TAB_MODULES);
            }
            boolean showInv = showsInventoryOnTab(activeTab);
            for (PlayerTabSlot ps : playerSlots) {
                ps.setVisible(showInv);
            }
        }

        @Override protected long[] snapshot() {
            ItemStack headStack = be.getItemInventory().getStackInSlot(QuarryBlockEntity.SLOT_HEAD);
            var headKind = ItemDrillHeadSC.kindOf(headStack);
            int headDmg = headKind == null ? 0 : headStack.getDamageValue();
            int headMax = headKind == null ? 0 : (headKind.isUnbreakable() ? -1 : headKind.durability());
            return new long[]{
                    be.getEnergyStored(),
                    be.getMaxEnergyStored(),
                    flag(be.isPowerOn()),
                    be.getRedstoneMode(),
                    flag(be.isExo()),
                    be.getBaseTier().ordinal(),
                    flag(be.isRunning()),
                    flag(be.isDone()),
                    be.getDisplayLayerY(),
                    be.getBottomY(),
                    be.getMinedCount(),
                    be.getLastEuPerTick(),
                    headDmg,
                    headMax,
                    be.getEffectiveSizeX(),
                    be.getEffectiveSizeZ(),
                    be.getMaxAreaSize(),
                    be.getOffX(),
                    be.getOffZ(),
                    be.getShape(),
                    be.getReplaceMode(),
                    flag(be.isShowZone()),
                    be.getPowerMode(),
                    be.getStoredXp(),
                    be.getFilterMode(),
                    be.getOutSide(),
                    be.getDisabledModulesMask(),
                    be.getActiveFortuneCap(),
                    be.getUnlockedModuleSlots(),
                    be.getUnlockedLensSlots(),
                    be.getUnlockedPumpTanks(),
                    be.getPumpTank(0).getCapacity(),
                    be.getWashTank().getCapacity(),
                    be.getLastScannedOres(),
                    be.getMapBitsLo(),
                    be.getMapBitsHi(),
                    be.getWorkProgressPct(),
                    flag(headKind != null),
                    flag(!be.getItemInventory().getStackInSlot(QuarryBlockEntity.SLOT_SCANNER).isEmpty()),
                    flag(!be.getItemInventory().getStackInSlot(QuarryBlockEntity.SLOT_CARD).isEmpty()),
                    be.getInstalledModulesMask(),
                    be.moduleCount(com.sc.machine.QuarryModuleKind.FORTUNE),
                    be.getBlockPos().getY(),
                    be.getShowMode(),
                    be.getVflags(),
                    be.getBrightness(),
                    be.getColorFrame(),
                    be.getColorPlane()
            };
        }

        @Override protected List<SimpleFluidContent> tanks() {
            return List.of(
                    fluid(be.getPumpTank(0)),
                    fluid(be.getPumpTank(1)),
                    fluid(be.getPumpTank(2)),
                    fluid(be.getPumpTank(3)),
                    fluid(be.getWashTank())
            );
        }

        @Override protected List<String> extraStrings() {
            List<String> list = new ArrayList<>();
            list.add("o:" + be.getOwnerName());
            for (String t : be.getTrusted()) list.add("t:" + t);
            List<Map.Entry<net.minecraft.resources.ResourceLocation, Integer>> hauled =
                    new ArrayList<>(be.getOreCounts().entrySet());
            hauled.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
            int cap = Math.min(80, hauled.size());
            for (int i = 0; i < cap; i++) {
                var e = hauled.get(i);
                list.add("h:" + e.getKey() + "=" + e.getValue());
            }
            return list;
        }

        @Override protected List<ItemStack> extraGhosts() {
            List<ItemStack> list = new ArrayList<>(QuarryBlockEntity.FILTER_SLOTS);
            for (int i = 0; i < QuarryBlockEntity.FILTER_SLOTS; i++) {
                list.add(be.getFilterGhost().getStackInSlot(i).copy());
            }
            return list;
        }

        @Override protected boolean click(int button, int arg) {
            return click(null, button, arg);
        }

        @Override protected boolean click(ServerPlayer sp, int button, int arg) {
            if (button == BTN_Q_TAB) {
                setActiveTab(arg);
                return false;
            }
            if (!be.hasAccess(sp)) return false;
            switch (button) {
                case BTN_POWER -> be.setPowerOn(!be.isPowerOn());
                case BTN_REDSTONE -> {
                    if (arg < 0 || arg > 2) return false;
                    be.setRedstoneMode(arg);
                }
                case BTN_RUN -> {
                    if (be.isDone()) return false;
                    be.setRunning(!be.isRunning());
                }
                case BTN_Q_RESET -> be.resetQuarry();
                case BTN_Q_TAKE_XP -> {
                    if (sp == null) return false;
                    return be.takeXp(sp);
                }
                case BTN_Q_POWER_MODE -> be.cyclePowerMode();
                case BTN_Q_SIZE_X -> be.adjustSizeX(Math.clamp(arg, -16, 16));
                case BTN_Q_SIZE_Z -> be.adjustSizeZ(Math.clamp(arg, -16, 16));
                case BTN_Q_OFF_X -> be.adjustOffset(Math.clamp(arg, -16, 16), 0);
                case BTN_Q_OFF_Z -> be.adjustOffset(0, Math.clamp(arg, -16, 16));
                case BTN_Q_RESET_OFF -> be.resetOffset();
                case BTN_Q_BOTTOM_Y -> be.setBottomY(be.getBottomY() + Math.clamp(arg, -32, 32));
                case BTN_Q_SHAPE -> be.cycleShape();
                case BTN_Q_REPLACE -> be.cycleReplaceMode();
                case BTN_Q_SHOW_ZONE -> be.cycleShowMode();
                case BTN_Q_VFLAG -> be.toggleVflag(arg);
                case BTN_Q_BRIGHT -> be.cycleBrightness();
                case BTN_Q_COLOR_FRAME -> be.cycleColorFrame();
                case BTN_Q_COLOR_PLANE -> be.cycleColorPlane();
                case BTN_Q_SCAN -> {
                    if (be.getLevel() instanceof ServerLevel sl) {
                        be.scanCurrentLayer(sl);
                    }
                }
                case BTN_Q_FILTER_MODE -> be.cycleFilterMode();
                case BTN_Q_OUT_SIDE -> be.cycleOutSide();
                case BTN_Q_TOGGLE_MOD -> be.toggleModuleEnabled(arg);
                case BTN_Q_FORTUNE -> be.adjustFortuneCap(Math.clamp(arg, -1, 1));
                case BTN_Q_CLEAR_PUMP -> { return be.clearPumpTank(arg); }
                case BTN_Q_CLEAR_WASH -> { return be.clearWashTank(); }
                default -> { return false; }
            }
            return true;
        }

        @Override protected boolean extraAction(ServerPlayer sp, int action, int slot, String text, ItemStack sample) {
            if (!be.hasAccess(sp)) return false;
            return switch (action) {
                case EXTRA_SET_GHOST -> {
                    if (slot < 0 || slot >= QuarryBlockEntity.FILTER_SLOTS) yield false;
                    be.setFilterGhostSlot(slot, sample);
                    yield true;
                }
                case EXTRA_CLEAR_GHOST -> {
                    if (slot < 0 || slot >= QuarryBlockEntity.FILTER_SLOTS) yield false;
                    be.setFilterGhostSlot(slot, ItemStack.EMPTY);
                    yield true;
                }
                case EXTRA_ADD_TRUST -> be.addTrusted(text);
                case EXTRA_DEL_TRUST -> be.removeTrusted(text);
                default -> false;
            };
        }
    }
}
