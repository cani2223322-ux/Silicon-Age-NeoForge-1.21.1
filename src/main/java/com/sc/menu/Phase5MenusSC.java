package com.sc.menu;

import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.block.BlockReplicatorSC.ReplicatorBlockEntity;
import com.sc.block.BlockFarmSC.FarmBlockEntity;
import com.sc.block.BlockQuarrySC.QuarryBlockEntity;
import com.sc.energy.Tier;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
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

    public static final int BTN_MODE = 10, BTN_RANGE = 11, BTN_MOB = 12,
            BTN_PROJECTILE = 13, BTN_EXPLOSION = 14, BTN_RADIATION = 15,
            BTN_SCAN = 20, BTN_PREV = 21, BTN_NEXT = 22,
            BTN_LIMIT = 30, BTN_FATTEN = 31, BTN_OFF_X_MINUS = 32, BTN_OFF_X_PLUS = 33,
            BTN_OFF_Z_MINUS = 34, BTN_OFF_Z_PLUS = 35, BTN_CENTRE = 36, BTN_SHOW = 37,
            BTN_CLEAR_WATER = 38, BTN_RUN = 40;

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

    public abstract static class Base<T extends BlockEntity>
            extends AbstractContainerMenu implements ISyncedMenuSC {
        protected final T be;
        private final Player owner;
        private final BlockPos pos;
        private int machineSlots;
        private long[] state = new long[0];
        private List<SimpleFluidContent> fluids = List.of();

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

        protected abstract long[] snapshot();
        protected List<SimpleFluidContent> tanks() { return List.of(); }
        protected abstract boolean click(int button, int arg);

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
        }

        @Override public final void applySyncedState(long[] values,
                                                     List<SimpleFluidContent> contents) {
            if (!owner.level().isClientSide) return;
            state = values.clone();
            fluids = List.copyOf(contents);
        }

        @Override public final void handleClientButton(ServerPlayer sp, BlockPos target,
                                                        int button, int arg) {
            if (sp.containerMenu != this || !pos.equals(target) || !sp.mayBuild()
                    || sp.isSpectator() || !stillValid(sp)) return;
            if (click(button, arg)) {
                be.setChanged();
                broadcastChanges();
            }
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

    public static final class FieldGeneratorMenu extends Base<FieldGeneratorBlockEntity> {
        public FieldGeneratorMenu(MenuType<?> type, int id, Inventory inv, FriendlyByteBuf buf) {
            this(type, id, inv, readBE(inv, buf, FieldGeneratorBlockEntity.class));
        }

        public FieldGeneratorMenu(MenuType<?> type, int id, Inventory inv,
                                  FieldGeneratorBlockEntity be) {
            super(type, id, inv, be);
            finish(inv, be.getUpgradeInventory());
        }

        @Override protected long[] snapshot() {
            return new long[]{be.getEnergyStored(), be.getMaxEnergyStored(),
                    flag(be.isPowerOn()), be.getRedstoneMode(), be.getFieldMode().ordinal(),
                    be.getRange(), flag(be.isMobRepel()), flag(be.isProjectileDeflect()),
                    flag(be.isExplosionShield()), flag(be.isRadiationShield()),
                    flag(be.isFieldActive()), be.getActiveClusterNodes().size()};
        }

        @Override protected boolean click(int button, int arg) {
            if (button != BTN_RANGE && button != BTN_REDSTONE && arg != 0) return false;
            switch (button) {
                case BTN_POWER -> be.setPowerOn(!be.isPowerOn());
                case BTN_REDSTONE -> {
                    if (arg < 0 || arg > 2) return false;
                    be.setRedstoneMode(arg);
                }
                case BTN_MODE -> be.setFieldMode(be.getFieldMode().next());
                case BTN_RANGE -> {
                    if (arg < 1 || arg > 128) return false;
                    be.setRange(arg);
                }
                case BTN_MOB -> be.setMobRepel(!be.isMobRepel());
                case BTN_PROJECTILE -> be.setProjectileDeflect(!be.isProjectileDeflect());
                case BTN_EXPLOSION -> be.setExplosionShield(!be.isExplosionShield());
                case BTN_RADIATION -> be.setRadiationShield(!be.isRadiationShield());
                default -> { return false; }
            }
            return true;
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
                // Slot 15: shears (stack limit 1); Slot 16: hidden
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
                // Slots 15..16: 2 fertilizer slots (bone meal)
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
        public QuarryMenu(MenuType<?> type, int id, Inventory inv, FriendlyByteBuf buf) {
            this(type, id, inv, readBE(inv, buf, QuarryBlockEntity.class));
        }
        public QuarryMenu(MenuType<?> type, int id, Inventory inv, QuarryBlockEntity be) {
            super(type, id, inv, be);
            IItemHandler items = be.getItemInventory();
            grid(items, 0, 9, 9, 15, 90, true);
            grid(items, 27, 6, 3, 15, 29, false);
            grid(items, 45, 1, 1, 79, 29, false);
            grid(items, 47, 1, 1, 79, 47, false);
            grid(items, 48, 4, 2, 107, 29, false);
            finish(inv, be.getUpgradeInventory());
        }
        @Override protected long[] snapshot() {
            return new long[]{flag(be.isExo()), flag(be.isRunning()), flag(be.isDone()),
                    be.getLayerY(), be.getMinedCount()};
        }
        @Override protected List<SimpleFluidContent> tanks() {
            return List.of(fluid(be.getPumpTank()), fluid(be.getWashTank()));
        }
        @Override protected boolean click(int button, int arg) {
            if ((button != BTN_RUN && button != BTN_POWER) || arg != 0 || be.isDone()) return false;
            be.setRunning(!be.isRunning());
            return true;
        }
    }
}
