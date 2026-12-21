package com.sc.menu;

import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.energy.GeneratorType;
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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.IFluidTank;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class GeneratorMenu extends AbstractContainerMenu
        implements ISyncedMenuSC {

    public static final int BTN_CLEAR_TANK_BASE = 10;
    public static final int BTN_CREATIVE_TIER = 15;
    public static final int BTN_XV_SOFT_STOP = 16;
    public static final int BTN_XV_TAB = 17;

    // Tokamak XV (316x264) tabbed console slot coordinates
    public static final int XV_SLOT_D_X = 206;
    public static final int XV_SLOT_B_X = 244;
    public static final int XV_SLOT_Y = 126;
    public static final int XV_INV_X = 12;
    public static final int XV_INV_Y = 186;
    public static final int XV_HOTBAR_Y = 242;
    public static final int XV_UPG_X = 188;
    public static final int XV_UPG_Y = 194;

    private static final int ITEM_END = 3;
    private static final int UPGRADE_START = 3;
    private static final int PLAYER_START = 7;
    private static final int HOTBAR_START = 34;
    private static final int PLAYER_END = 43;

    private static final int STATE_SIZE = 50;
    private static final int TANK_COUNT = 3;
    private static final double MAX_DISTANCE_SQR = 64.0D;

    private int xvActiveTab;
    private boolean xvFuelSlotsVisible = true;

    private static final Tier[] TIERS = Tier.values();
    private static final GeneratorType[] TYPES = GeneratorType.values();

    private final Inventory playerInv;
    private final BlockPos pos;

    @Nullable
    private final BlockEntityGeneratorSC generator;

    @Nullable
    private long[] lastSentState;

    private List<SimpleFluidContent> lastSentFluids = List.of();
    private long[] syncedState = new long[STATE_SIZE];

    private List<SimpleFluidContent> syncedFluids = List.of(
            SimpleFluidContent.EMPTY,
            SimpleFluidContent.EMPTY,
            SimpleFluidContent.EMPTY
    );

    public GeneratorMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntityGeneratorSC generator
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                Objects.requireNonNull(generator, "generator").getBlockPos(),
                generator
        );
    }

    public GeneratorMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos());
    }

    private GeneratorMenu(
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
                        instanceof BlockEntityGeneratorSC g ? g : null
        );
    }

    private GeneratorMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntityGeneratorSC generator
    ) {
        super(menuType, containerId);

        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.generator = generator;

        IItemHandler items = generator != null
                ? generator.getItemInventory()
                : new ItemStackHandler(3);

        IItemHandler upgrades = generator != null
                ? generator.getUpgradeInventory()
                : new ItemStackHandler(4);

        GeneratorType initialType = generator != null
                ? generator.getGeneratorType()
                : GeneratorType.COMBUSTION;

        boolean creative = initialType == GeneratorType.CREATIVE;
        boolean tokamakXv = initialType == GeneratorType.TOKAMAK_XV;
        if (initialType == GeneratorType.COMBUSTION
                || initialType.kind() == GeneratorType.Kind.PASSIVE
                || initialType.kind() == GeneratorType.Kind.WATER
                || initialType == GeneratorType.STEAM_TURBINE
                || initialType == GeneratorType.GAS_TURBINE
                || initialType == GeneratorType.PLASMA_GENERATOR
                || initialType == GeneratorType.THERMOELECTRIC
                || initialType == GeneratorType.FUEL_CELL
                || initialType == GeneratorType.PLASMA_REACTOR
                || initialType == GeneratorType.EXO_REACTOR
                || creative) {
            addMachineSlot(items, 0, -2000, -2000, false);
            addMachineSlot(items, 1, -2000, -2000, false);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y, false);
        } else if (initialType == GeneratorType.WIND_TURBINE) {
            addMachineSlot(items, 0, 16, 40, false);
            addMachineSlot(items, 1, -2000, -2000, false);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y, false);
        } else if (initialType == GeneratorType.GEOTHERMAL) {
            addMachineSlot(items, 0, 13, 30, false);
            addMachineSlot(items, 1, -2000, -2000, false);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y, false);
        } else if (initialType == GeneratorType.RTG) {
            addMachineSlot(items, 0, 16, 36, false);
            addMachineSlot(items, 1, 16, 70, false);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y, false);
        } else if (initialType == GeneratorType.FUSION_REACTOR) {
            addMachineSlot(items, 0, 13, 42, false);
            addMachineSlot(items, 1, 13, 74, false);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y, false);
        } else if (initialType == GeneratorType.TOKAMAK) {
            addMachineSlot(items, 0, 15, 95, false);
            addMachineSlot(items, 1, 113, 95, false);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y, false);
        } else if (tokamakXv) {
            addMachineSlot(items, 0, XV_SLOT_D_X, XV_SLOT_Y, true);
            addMachineSlot(items, 1, XV_SLOT_B_X, XV_SLOT_Y, true);
            addMachineSlot(items, 2, SCMenuLayout.Q_BATTERY_X, SCMenuLayout.Q_BATTERY_Y, false);
        } else {
            addMachineSlot(items, 0, 46, 40, false);
            addMachineSlot(items, 1, 46, 62, false);
            addMachineSlot(items, 2, 152, 62, false);
        }

        if (generator != null) {
            fillStateArray(syncedState, generator);
        } else {
            syncedState[4] = initialType.ordinal();
            syncedState[14] = initialType.euPerTick();
            syncedState[15] = 100L;
            syncedState[19] = 600L;
            syncedState[21] = -1L;
            syncedState[22] = 1000L;
            syncedState[41] = initialType.ignitionThreshold();
            for (int w = 42; w < 50; w++) syncedState[w] = -1L;
        }

        for (int i = 0; i < 4; i++) {
            int ux = tokamakXv ? XV_UPG_X + (i % 2) * 20 : (creative ? -2000 : SCMenuLayout.UPG_X + i * 18);
            int uy = tokamakXv ? XV_UPG_Y + (i / 2) * 20 : (creative ? -2000 : SCMenuLayout.UPG_Y);
            addMachineSlot(upgrades, i, ux, uy, false);
        }

        SCMenuLayout.addPlayerInventory(
                playerInv,
                tokamakXv ? XV_INV_X : SCMenuLayout.INV_X,
                tokamakXv ? XV_INV_Y : SCMenuLayout.INV_Y,
                tokamakXv ? XV_HOTBAR_Y : SCMenuLayout.HOTBAR_Y,
                this::addSlot
        );
    }

    private void addMachineSlot(
            IItemHandler handler,
            int index,
            int x,
            int y,
            boolean hideWhenXvTabNotZero
    ) {
        addSlot(new SlotItemHandler(handler, index, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return generator != null && (!hideWhenXvTabNotZero || xvFuelSlotsVisible) && super.mayPlace(stack);
            }

            @Override
            public boolean isActive() {
                return !hideWhenXvTabNotZero || xvFuelSlotsVisible;
            }
        });
    }

    public int getXvActiveTab() {
        return xvActiveTab;
    }

    public void setXvActiveTab(int tab) {
        int clamped = Math.clamp(tab, 0, 2);
        xvActiveTab = clamped;
        xvFuelSlotsVisible = (clamped == 0);
    }

    private static void fillStateArray(long[] s, BlockEntityGeneratorSC g) {
        Tier adjLine = g.strongestAdjacentLineTier();
        s[0] = g.getEnergyStored();
        s[1] = g.getMaxEnergyStored();
        s[2] = g.isPowerOn() ? 1L : 0L;
        s[3] = g.getRedstoneMode();
        s[4] = g.getGeneratorType().ordinal();
        s[5] = g.outputTier().ordinal();
        s[6] = g.getIgnitionEu();
        s[7] = g.isIgnited() ? 1L : 0L;
        s[8] = g.getHeat();
        s[9] = g.getRamp();
        s[10] = g.getLastOutputEu();
        s[11] = g.isStructureValid() ? 1L : 0L;
        s[12] = g.getCreativeTier().ordinal();
        s[13] = g.getTankCapacity();
        s[14] = g.getRatedOutputEu();
        s[15] = g.getFuelPercent();
        s[16] = g.getTokamakMask();
        s[17] = g.getCellBurnRemaining();
        s[18] = g.getModuleLifeRemaining();
        s[19] = g.runningHeat(600);
        s[20] = (g.isCoolingDown() ? 1L : 0L) | (g.hasRadShielding() ? 2L : 0L);
        s[21] = adjLine != null ? adjLine.ordinal() : -1L;
        // Tokamak XV telemetry (indices 22..49)
        s[22] = Math.round(g.getXvStability() * 10.0F);
        s[23] = (g.getXvEvent() & 3L)
                | (g.isXvHeShort() ? 4L : 0L)
                | (g.isXvH2Short() ? 8L : 0L)
                | (g.isXvSvOut() ? 16L : 0L)
                | (g.isXvPermitted() ? 32L : 0L)
                | ((long) g.getXvBurstTicks() << 8);
        s[24] = g.getXvCoilMask() & 0xFFFFFFL;
        s[25] = (g.getXvWallMask() & 0xFFFFFFL) | ((long) (g.getXvPortMask() & 0xFFFFFF) << 24);
        s[26] = g.getXvCapTop();
        s[27] = g.getXvCapBottom();
        s[28] = (g.getXvCapMissing() & 0xFFFL)
                | ((long) (g.getXvPortTanks() & 0x3F) << 12)
                | ((long) (g.getXvPortStores() & 0x3F) << 18)
                | ((long) (g.getXvWeakStores() & 0x3F) << 24)
                | ((long) (g.getXvDataPorts() & 0x3F) << 30);
        s[29] = (g.getXvPortLabelWord(0) & 0xFFFFFFL) | ((long) (g.getXvPortLabelWord(1) & 0xFFFFFF) << 24);
        s[30] = g.getXvPortLabelWord(2) & 0xFFFFFFL;
        s[31] = g.getXvPortFluid(0);
        s[32] = g.getXvPortFluid(1);
        s[33] = g.getXvPortFluid(2);
        s[34] = g.getXvPortFluid(3);
        s[35] = g.getXvPortCap(0);
        s[36] = g.getXvPortCap(1);
        s[37] = g.getXvPortCap(2);
        s[38] = g.getXvPortCap(3);
        s[39] = g.getXvStoresHave();
        s[40] = g.getXvStoresMax();
        s[41] = g.getEffectiveIgnitionThreshold();
        for (int w = 0; w < 8; w++) {
            s[42 + w] = g.getXvStabHistoryWord(w);
        }
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();

        if (!(playerInv.player instanceof ServerPlayer sp)
                || generator == null
                || sp.containerMenu != this
                || !stillValid(sp)) {
            return;
        }

        long[] state = new long[STATE_SIZE];
        fillStateArray(state, generator);

        List<SimpleFluidContent> fluids = List.of(
                snapshot(generator.getFuelTankA()),
                snapshot(generator.getFuelTankB()),
                snapshot(generator.getOutputTank())
        );

        if (!Arrays.equals(lastSentState, state)
                || !lastSentFluids.equals(fluids)) {
            SCNetwork.sendMenuState(sp, containerId, state, fluids);
            lastSentState = state;
            lastSentFluids = fluids;
        }
    }

    private static SimpleFluidContent snapshot(@Nullable Object tank) {
        if (tank instanceof IFluidTank fluidTank) {
            return SimpleFluidContent.copyOf(fluidTank.getFluid());
        }

        if (tank instanceof FluidStack stack) {
            return SimpleFluidContent.copyOf(stack);
        }

        if (tank instanceof SimpleFluidContent content) {
            return content;
        }

        return SimpleFluidContent.EMPTY;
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
                || fluids.size() != TANK_COUNT
                || fluids.stream().anyMatch(Objects::isNull)) {
            return;
        }

        syncedState = longs.clone();
        syncedFluids = List.copyOf(fluids);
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

    public int getSyncedRedstoneMode() {
        long mode = syncedState[3];
        return mode >= 0L && mode <= 2L ? (int) mode : 0;
    }

    public GeneratorType getSyncedGeneratorType() {
        long ordinal = syncedState[4];

        return ordinal >= 0L && ordinal < TYPES.length
                ? TYPES[(int) ordinal]
                : GeneratorType.COMBUSTION;
    }

    public Tier getSyncedOutputTier() {
        return syncedTier(5);
    }

    public long getSyncedIgnitionEu() {
        return Math.max(0L, syncedState[6]);
    }

    public boolean isSyncedIgnited() {
        return syncedState[7] == 1L;
    }

    public int getSyncedHeat() {
        return Math.clamp(syncedState[8], 0, Integer.MAX_VALUE);
    }

    public int getSyncedRamp() {
        return Math.clamp(syncedState[9], 0, Integer.MAX_VALUE);
    }

    public long getSyncedLastOutputEu() {
        return syncedState[10];
    }

    public boolean isSyncedStructureValid() {
        return syncedState[11] == 1L;
    }

    public Tier getSyncedCreativeTier() {
        return syncedTier(12);
    }

    public int getSyncedTankCapacity() {
        return Math.clamp(syncedState[13], 0, Integer.MAX_VALUE);
    }

    public long getSyncedRatedOutputEu() {
        long rated = syncedState[14];
        return rated > 0L ? rated : getSyncedGeneratorType().euPerTick();
    }

    public int getSyncedFuelPercent() {
        long pct = syncedState[15];
        return pct > 0L ? (int) Math.min(pct, 10_000L) : 100;
    }

    public int getSyncedTokamakMask() {
        return (int) (syncedState[16] & 0xFFL);
    }

    public int getSyncedCellBurnRemaining() {
        return Math.clamp(syncedState[17], 0, Integer.MAX_VALUE);
    }

    public int getSyncedModuleLifeRemaining() {
        return Math.clamp(syncedState[18], 0, Integer.MAX_VALUE);
    }

    public int getSyncedRunningHeat() {
        long h = syncedState[19];
        return h > 0L ? (int) Math.min(h, 1000L) : 600;
    }

    public boolean isSyncedCoolingDown() {
        return (syncedState[20] & 1L) != 0L;
    }

    public boolean isSyncedRadShielded() {
        return (syncedState[20] & 2L) != 0L;
    }

    @Nullable
    public Tier getSyncedLineTier() {
        long ord = syncedState[21];
        return ord >= 0L && ord < TIERS.length ? TIERS[(int) ord] : null;
    }

    // ---- Tokamak XV synced getters ----
    public float getSyncedXvStability() { return syncedState[22] / 10.0F; }
    public int getSyncedXvEvent() { return (int) (syncedState[23] & 3L); }
    public boolean isSyncedXvHeShort() { return (syncedState[23] & 4L) != 0L; }
    public boolean isSyncedXvH2Short() { return (syncedState[23] & 8L) != 0L; }
    public boolean isSyncedXvSvOut() { return (syncedState[23] & 16L) != 0L; }
    public boolean isSyncedXvPermitted() { return (syncedState[23] & 32L) != 0L; }
    public int getSyncedXvBurstTicks() { return (int) Math.max(0L, syncedState[23] >>> 8); }
    public int getSyncedXvCoilMask() { return (int) (syncedState[24] & 0xFFFFFFL); }
    public int getSyncedXvWallMask() { return (int) (syncedState[25] & 0xFFFFFFL); }
    public int getSyncedXvPortMask() { return (int) ((syncedState[25] >>> 24) & 0xFFFFFFL); }
    public long getSyncedXvCapTop() { return syncedState[26]; }
    public long getSyncedXvCapBottom() { return syncedState[27]; }
    public int getSyncedXvCapMissing() { return (int) (syncedState[28] & 0xFFFL); }
    public int getSyncedXvPortTanks() { return (int) ((syncedState[28] >>> 12) & 0x3FL); }
    public int getSyncedXvPortStores() { return (int) ((syncedState[28] >>> 18) & 0x3FL); }
    public int getSyncedXvWeakStores() { return (int) ((syncedState[28] >>> 24) & 0x3FL); }
    public int getSyncedXvDataPorts() { return (int) ((syncedState[28] >>> 30) & 0x3FL); }
    public int getSyncedXvPortLabel(int wallIdx) {
        if (wallIdx < 0 || wallIdx >= 24) return 0;
        long word = wallIdx < 16 ? syncedState[29] : syncedState[30];
        int shift = (wallIdx < 16 ? wallIdx : wallIdx - 16) * 3;
        return (int) ((word >>> shift) & 7L);
    }
    public int getSyncedXvPortFluid(int gasIdx) {
        return gasIdx >= 0 && gasIdx < 4 ? (int) Math.max(0L, syncedState[31 + gasIdx]) : 0;
    }
    public int getSyncedXvPortCap(int gasIdx) {
        return gasIdx >= 0 && gasIdx < 4 ? (int) Math.max(0L, syncedState[35 + gasIdx]) : 0;
    }
    public long getSyncedXvStoresHave() { return Math.max(0L, syncedState[39]); }
    public long getSyncedXvStoresMax() { return Math.max(0L, syncedState[40]); }
    public long getSyncedEffectiveIgnitionThreshold() {
        long t = syncedState[41];
        return t > 0L ? t : getSyncedGeneratorType().ignitionThreshold();
    }
    /** Returns stability % (0..100) recorded {@code ago} seconds ago (0..59), or -1 if unlit. */
    public int getSyncedXvStabilityAgo(int ago) {
        if (ago < 0 || ago >= 60) return -1;
        long w = syncedState[42 + (ago / 8)];
        int b = (int) ((w >>> ((ago % 8) * 8)) & 0xFFL);
        return b == 0xFF ? -1 : b;
    }

    private Tier syncedTier(int index) {
        long ordinal = syncedState[index];

        return ordinal >= 0L && ordinal < TIERS.length
                ? TIERS[(int) ordinal]
                : Tier.LV;
    }

    public FluidStack getSyncedFuelTankA() {
        return syncedFluids.get(0).copy();
    }

    public FluidStack getSyncedFuelTankB() {
        return syncedFluids.get(1).copy();
    }

    public FluidStack getSyncedOutputTank() {
        return syncedFluids.get(2).copy();
    }

    public FluidStack getSyncedTank(int index) {
        return index >= 0 && index < TANK_COUNT
                ? syncedFluids.get(index).copy()
                : FluidStack.EMPTY;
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
        if (generator == null
                || !this.pos.equals(pos)
                || player.containerMenu != this
                || player != playerInv.player
                || !stillValid(player)
                || player.isSpectator()
                || !player.mayBuild()
                || !player.level().mayInteract(player, this.pos)
                || (buttonId != BTN_CREATIVE_TIER && buttonId != BTN_XV_TAB && arg != 0)) {
            return;
        }

        switch (buttonId) {
            case SCMenuLayout.BTN_POWER -> {
                generator.setPowerOn(!generator.isPowerOn());

                SCSounds.playPowerClick(
                        player.serverLevel(),
                        this.pos,
                        generator.isPowerOn()
                );
            }

            case SCMenuLayout.BTN_REDSTONE ->
                    generator.setRedstoneMode(
                            (generator.getRedstoneMode() + 1) % 3
                    );

            case BTN_CLEAR_TANK_BASE,
                 BTN_CLEAR_TANK_BASE + 1,
                 BTN_CLEAR_TANK_BASE + 2 ->
                    generator.clearTank(buttonId - BTN_CLEAR_TANK_BASE);

            case BTN_CREATIVE_TIER -> {
                if (generator.getGeneratorType() != GeneratorType.CREATIVE) {
                    return;
                }
                if (arg >= 1 && arg <= TIERS.length) {
                    generator.setCreativeTier(TIERS[arg - 1]);
                } else if (arg == 0) {
                    generator.cycleCreativeTier();
                } else {
                    return;
                }
            }

            case BTN_XV_SOFT_STOP -> {
                if (generator.getGeneratorType() != GeneratorType.TOKAMAK_XV) {
                    return;
                }
                generator.triggerXvSoftStopOrAllow();
            }

            case BTN_XV_TAB -> {
                if (generator.getGeneratorType() != GeneratorType.TOKAMAK_XV) {
                    return;
                }
                setXvActiveTab(arg);
                return;
            }

            default -> {
                return;
            }
        }

        generator.setChanged();
        broadcastChanges();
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
                    stack,
                    PLAYER_START,
                    PLAYER_END,
                    true
            );
        } else {
            moved = moveToMachine(stack, UPGRADE_START, PLAYER_START);

            if (!moved) {
                moved = moveToMachine(stack, 0, ITEM_END);
            }

            if (!moved) {
                moved = index < HOTBAR_START
                        ? moveItemStackTo(
                                stack, HOTBAR_START, PLAYER_END, false
                        )
                        : moveItemStackTo(
                                stack, PLAYER_START, HOTBAR_START, false
                        );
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

    private boolean moveToMachine(ItemStack stack, int start, int end) {
        boolean moved = false;

        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = start; i < end && !stack.isEmpty(); i++) {
                Slot target = slots.get(i);

                if (target.hasItem() != (pass == 0)
                        || !target.mayPlace(stack)) {
                    continue;
                }

                ItemStack existing = target.getItem();

                if (!existing.isEmpty()
                        && !ItemStack.isSameItemSameComponents(
                                existing, stack
                        )) {
                    continue;
                }

                int limit = Math.min(
                        target.getMaxStackSize(stack),
                        stack.getMaxStackSize()
                );

                int amount = Math.min(
                        stack.getCount(),
                        limit - existing.getCount()
                );

                if (amount <= 0) {
                    continue;
                }

                target.set(stack.copyWithCount(existing.getCount() + amount));
                stack.shrink(amount);
                moved = true;
            }
        }

        return moved;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != playerInv.player || !player.isAlive()) {
            return false;
        }

        if (player.level().isClientSide) {
            return true;
        }

        return generator != null
                && !generator.isRemoved()
                && generator.getLevel() == player.level()
                && player.level().hasChunkAt(pos)
                && player.level().getBlockEntity(pos) == generator
                && player.distanceToSqr(Vec3.atCenterOf(pos))
                        <= MAX_DISTANCE_SQR;
    }
}
