package com.sc.menu;

import com.sc.block.BlockFactoryPartSC;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.energy.Tier;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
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
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public final class FactoryMenu extends AbstractContainerMenu implements ISyncedMenuSC {

    public static final int TAB_CHAIN = 0;
    public static final int TAB_STORE = 1;
    public static final int TAB_HATCHES = 2;
    public static final int TAB_MODULES = 3;
    public static final int TAB_BUILD = 4;
    public static final int TAB_TANKS = 5;

    public static final int BTN_LAST_STAGE = 10;
    public static final int BTN_TOGGLE_LINE = 11;
    public static final int BTN_TAB = 12;
    public static final int BTN_UNLOAD = 13;
    public static final int BTN_SORT = 14;
    public static final int BTN_HATCH_MODE = 15;
    public static final int BTN_CLEAR_FLUID = 16;
    public static final int BTN_LINE_ORDER = 17;
    public static final int BTN_CHEM_TARGET = 18;
    public static final int BTN_CHEM_SPILL = 19;
    public static final int BTN_HATCH_PIN = 20;
    public static final int BTN_ELEC_ORDER = 21;
    public static final int BTN_CHEM_ADV_MODE = 22;

    public static final int INPUT_START = 0;
    public static final int INPUT_COUNT = 12;
    public static final int OUTPUT_START = 12;
    public static final int OUTPUT_COUNT = 12;
    public static final int TOOL_START = 24;
    public static final int TOOL_COUNT = 8;
    public static final int UPGRADE_START = 32;
    public static final int UPGRADE_COUNT = 4;
    public static final int BATTERY_SLOT = 36;
    public static final int REAGENT_START = 37;
    public static final int REAGENT_COUNT = 6;
    public static final int SPARE_TOOL_START = 43;
    public static final int SPARE_TOOL_COUNT = 8;
    public static final int PLAYER_START = 51;
    public static final int HOTBAR_START = PLAYER_START + 27;
    public static final int PLAYER_END = PLAYER_START + 36;

    private static final int STATE_SIZE = 38;
    private static final int MAX_FLUIDS = 24;

    // Slot coordinates inside the 316x264 wide console
    public static final int STORE_IN_X = 16;
    public static final int STORE_IN_Y = 58;
    public static final int STORE_OUT_X = 196;
    public static final int STORE_OUT_Y = 58;
    public static final int STORE_REAGENT_X = 104;
    public static final int STORE_REAGENT_Y = 58;

    // Electronics Plant (5x3x5) canonical Store tab coordinates
    public static final int ELEC_IN_X = 16;
    public static final int ELEC_IN_Y = 52;
    public static final int ELEC_TOOL_X = 92;
    public static final int ELEC_TOOL_Y = 52;
    public static final int ELEC_OUT_X = 196;
    public static final int ELEC_OUT_Y = 52;

    // Improved Electronics Plant (7x3..5x7) canonical Store tab coordinates
    public static final int ELEC_ADV_IN_X = 16;
    public static final int ELEC_ADV_IN_Y = 50;
    public static final int ELEC_ADV_OUT_X = 198;
    public static final int ELEC_ADV_OUT_Y = 50;
    public static final int ELEC_ADV_TOOL_X = 70;
    public static final int ELEC_ADV_TOOL_Y = 104;

    // Improved Chemical Plant (7x3..5x7) canonical Store tab coordinates (6x3 materials + 4x2 output)
    public static final int CHEM_ADV_IN_X = 16;
    public static final int CHEM_ADV_IN_Y = 54;
    public static final int CHEM_ADV_OUT_X = 202;
    public static final int CHEM_ADV_OUT_Y = 54;

    public static final int MOD_UPG_X = 24;
    public static final int MOD_UPG_Y = 62;
    public static final int MOD_TOOL_X = 24;
    public static final int MOD_TOOL_Y = 120;

    private final BlockEntityFactoryControllerSC controller;
    private final BlockPos pos;
    private final Player owner;

    private final List<ToggleSlot> inputSlots = new ArrayList<>(INPUT_COUNT);
    private final List<ToggleSlot> outputSlots = new ArrayList<>(OUTPUT_COUNT);
    private final List<ToggleSlot> toolSlots = new ArrayList<>(TOOL_COUNT);
    private final List<ToggleSlot> spareToolSlots = new ArrayList<>(SPARE_TOOL_COUNT);
    private final List<ToggleSlot> upgradeSlots = new ArrayList<>(UPGRADE_COUNT);
    private final List<ToggleSlot> reagentSlots = new ArrayList<>(REAGENT_COUNT);
    private final List<PlayerToggleSlot> playerSlots = new ArrayList<>(36);

    private int activeTab = TAB_CHAIN;
    private long[] state = new long[STATE_SIZE];
    private List<SimpleFluidContent> fluids = List.of();
    private List<String> extraStrings = List.of();
    private List<ItemStack> extraItems = List.of();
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
        var battery = controller.getBatteryInventory();
        PlantKind kind = controller.getPlantKind();
        boolean elec = kind == PlantKind.ELECTRONICS;
        boolean elecAdv = kind == PlantKind.ELECTRONICS_ADV;
        boolean chemAdv = kind == PlantKind.CHEMISTRY_ADV;

        // 0..11: input slots (3x2 for ELECTRONICS, 4x2 for ELECTRONICS_ADV, 4x3 for others)
        for (int i = 0; i < INPUT_COUNT; i++) {
            int sx = elec ? ELEC_IN_X + (i % 3) * 18
                    : elecAdv ? ELEC_ADV_IN_X + (i % 4) * 18
                    : chemAdv ? CHEM_ADV_IN_X + (i % 4) * 18
                    : STORE_IN_X + (i % 4) * 18;
            int sy = elec ? ELEC_IN_Y + (i / 3) * 18
                    : elecAdv ? ELEC_ADV_IN_Y + (i / 4) * 18
                    : chemAdv ? CHEM_ADV_IN_Y + (i / 4) * 18
                    : STORE_IN_Y + (i / 4) * 18;
            ToggleSlot s = new ToggleSlot(items, i, sx, sy, false, -1);
            inputSlots.add(s);
            addSlot(s);
        }

        // 12..23: output slots (4x2 for Electronics & ChemAdv plants, 4x3 for others)
        for (int i = 0; i < OUTPUT_COUNT; i++) {
            int sx = elec ? ELEC_OUT_X + (i % 4) * 18
                    : elecAdv ? ELEC_ADV_OUT_X + (i % 4) * 18
                    : chemAdv ? CHEM_ADV_OUT_X + (i % 4) * 18
                    : STORE_OUT_X + (i % 4) * 18;
            int sy = elec ? ELEC_OUT_Y + (i / 4) * 18
                    : elecAdv ? ELEC_ADV_OUT_Y + (i / 4) * 18
                    : chemAdv ? CHEM_ADV_OUT_Y + (i / 4) * 18
                    : STORE_OUT_Y + (i / 4) * 18;
            ToggleSlot s = new ToggleSlot(items, 12 + i, sx, sy, true, -1);
            outputSlots.add(s);
            addSlot(s);
        }

        // 24..31: working tool slots on Store tab (4 for ELECTRONICS, 8 for ELECTRONICS_ADV)
        for (int i = 0; i < TOOL_COUNT; i++) {
            int sx = elec ? ELEC_TOOL_X + i * 18
                    : elecAdv ? ELEC_ADV_TOOL_X + i * 18
                    : MOD_TOOL_X + i * 18;
            int sy = elec ? ELEC_TOOL_Y
                    : elecAdv ? ELEC_ADV_TOOL_Y
                    : MOD_TOOL_Y;
            ToggleSlot s = new ToggleSlot(items, 24 + i, sx, sy, false, i);
            toolSlots.add(s);
            addSlot(s);
        }

        // 32..35: 4 upgrade slots (4 cols x 1 row on Modules tab)
        for (int i = 0; i < UPGRADE_COUNT; i++) {
            ToggleSlot s = new ToggleSlot(upgrades, i,
                    MOD_UPG_X + i * 18, MOD_UPG_Y, false, -1);
            upgradeSlots.add(s);
            addSlot(s);
        }

        // 36: Battery slot (always visible in right panel under energy gauge)
        addSlot(new SlotItemHandler(battery, 0, SCMenuLayout.Q_BATTERY_X, SCMenuLayout.Q_BATTERY_Y));

        // 37..42: 6 reagent/extra-material slots (ORES_ADV reagents, or CHEMISTRY_ADV extended 6x3 store)
        for (int i = 0; i < REAGENT_COUNT; i++) {
            int sx = chemAdv ? CHEM_ADV_IN_X + (4 + (i % 2)) * 18 : STORE_REAGENT_X + (i % 2) * 18;
            int sy = chemAdv ? CHEM_ADV_IN_Y + (i / 2) * 18 : STORE_REAGENT_Y + (i / 2) * 18;
            ToggleSlot s = new ToggleSlot(items, BlockEntityFactoryControllerSC.REAGENT_START + i,
                    sx, sy, false, -1);
            reagentSlots.add(s);
            addSlot(s);
        }

        // 43..50: 8 spare tool slots (2nd row under working tools on Store tab for Electronics plants)
        for (int i = 0; i < SPARE_TOOL_COUNT; i++) {
            int sx = elec ? ELEC_TOOL_X + i * 18
                    : elecAdv ? ELEC_ADV_TOOL_X + i * 18
                    : MOD_TOOL_X + i * 18;
            int sy = elec ? ELEC_TOOL_Y + 18
                    : elecAdv ? ELEC_ADV_TOOL_Y + 18
                    : MOD_TOOL_Y + 18;
            ToggleSlot s = new ToggleSlot(items, BlockEntityFactoryControllerSC.SPARE_TOOL_START + i,
                    sx, sy, false, i);
            spareToolSlots.add(s);
            addSlot(s);
        }

        // 43..78: Player inventory (visible on Store & Modules tabs)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                PlayerToggleSlot ps = new PlayerToggleSlot(inv, 9 + row * 9 + col,
                        SCMenuLayout.Q_INV_X + col * 18, SCMenuLayout.Q_INV_Y + row * 18);
                playerSlots.add(ps);
                addSlot(ps);
            }
        }
        for (int col = 0; col < 9; col++) {
            PlayerToggleSlot ps = new PlayerToggleSlot(inv, col,
                    SCMenuLayout.Q_INV_X + col * 18, SCMenuLayout.Q_HOTBAR_Y);
            playerSlots.add(ps);
            addSlot(ps);
        }

        state[4] = controller.getPlantKind().ordinal();
        applyTabVisibility();
    }

    public int getTabCount() {
        return getPlantKind() == PlantKind.CHEMISTRY_ADV ? 6 : 5;
    }

    public int getActiveTab() {
        return activeTab;
    }

    public boolean tabShowsInventory(int tab) {
        return tab == TAB_STORE || tab == TAB_MODULES;
    }

    public void setClientTab(int tab) {
        int clamped = Math.clamp(tab, 0, getTabCount() - 1);
        if (activeTab != clamped) {
            activeTab = clamped;
            applyTabVisibility();
        }
    }

    private void applyTabVisibility() {
        boolean store = activeTab == TAB_STORE;
        boolean mods = activeTab == TAB_MODULES;
        boolean showInv = tabShowsInventory(activeTab);
        PlantKind kind = getPlantKind();
        boolean advStore = store && (kind == PlantKind.ORES_ADV || kind == PlantKind.CHEMISTRY_ADV);
        boolean elec = kind == PlantKind.ELECTRONICS;
        boolean elecAdv = kind == PlantKind.ELECTRONICS_ADV;
        boolean chemAdv = kind == PlantKind.CHEMISTRY_ADV;
        int visibleInputs = elec ? 6 : elecAdv ? 8 : INPUT_COUNT;
        int visibleOutputs = (elec || elecAdv || chemAdv) ? 8 : OUTPUT_COUNT;
        int visibleTools = elec ? 4 : elecAdv ? 8 : 0;

        for (int i = 0; i < inputSlots.size(); i++) {
            inputSlots.get(i).setVisible(store && i < visibleInputs);
        }
        for (int i = 0; i < outputSlots.size(); i++) {
            outputSlots.get(i).setVisible(store && i < visibleOutputs);
        }
        for (var s : reagentSlots) s.setVisible(advStore);
        for (int i = 0; i < toolSlots.size(); i++) {
            toolSlots.get(i).setVisible(store && i < visibleTools);
        }
        for (int i = 0; i < spareToolSlots.size(); i++) {
            spareToolSlots.get(i).setVisible(store && i < visibleTools);
        }
        for (var s : upgradeSlots) s.setVisible(mods);
        for (var s : playerSlots) s.setVisible(showInv);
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
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 144.0D;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (!(owner instanceof ServerPlayer player)
                || player.containerMenu != this || !stillValid(player)) {
            return;
        }

        BlockPos origin = controller.getBoxOrigin();
        long[] next = {
                controller.getEnergyStored(),
                controller.getMaxEnergyStored(),
                controller.isPowerOn() ? 1L : 0L,
                controller.getRedstoneMode(),
                controller.getPlantKind().ordinal(),
                controller.isFormed() ? 1L : 0L,
                controller.getExpectedHeight(),
                controller.getStations().size(),
                controller.getRadiatorCount(),
                controller.getBoundHatchCount(),
                controller.getBoundSocketCount(),
                controller.getLastStage(),
                controller.getProcessedCount(),
                controller.getTankCapacityMb(),
                controller.inputTier().ordinal(),
                controller.strongestAdjacentLineTier() == null ? -1L : controller.strongestAdjacentLineTier().ordinal(),
                controller.getStatusCode(),
                controller.getLastEuPerTick(),
                controller.getPerMinute(),
                controller.getSlowStage(),
                controller.getLineMask(),
                controller.getBadReasonCode(),
                origin.getX(),
                origin.getY(),
                origin.getZ(),
                controller.getStageCount(0),
                controller.getStageCount(1),
                controller.getStageCount(2),
                controller.getStageCount(3),
                controller.getStageProgress(0),
                controller.getStageProgress(1),
                controller.getStageProgress(2),
                controller.getStageProgress(3),
                controller.getStageQueue(0),
                controller.getStageQueue(1),
                controller.getStageQueue(2),
                controller.getStageQueue(3),
                packRunningFlags()
        };

        List<SimpleFluidContent> nextFluids = controller.getFluidSnapshot()
                .stream()
                .limit(MAX_FLUIDS)
                .map(SimpleFluidContent::copyOf)
                .toList();

        List<String> nextStrings = buildExtraStrings();
        List<ItemStack> nextItems = buildExtraItems();

        boolean stateChanged = initialSync || !Arrays.equals(state, next) || !fluids.equals(nextFluids);
        boolean extrasChanged = initialSync || !extraStrings.equals(nextStrings) || !sameItemLists(extraItems, nextItems);

        if (stateChanged) {
            SCNetwork.sendMenuState(player, containerId, next, nextFluids);
            state = next;
            fluids = nextFluids;
        }
        if (extrasChanged) {
            SCNetwork.sendMenuExtras(player, containerId, nextStrings, nextItems);
            extraStrings = nextStrings;
            extraItems = nextItems;
        }
        initialSync = false;
    }

    private long packRunningFlags() {
        long bits = 0L;
        for (int i = 0; i < 4; i++) {
            if (controller.isStageRunning(i)) bits |= 1L << i;
        }
        if (controller.hasDisposalTank()) bits |= 1L << 4;
        if (controller.acceptsAnyVoltage()) bits |= 1L << 5;
        return bits;
    }

    private List<String> buildExtraStrings() {
        List<String> out = new ArrayList<>();
        out.add("S|" + controller.getBadSummary());
        var hatches = controller.getHatches();
        for (int i = 0; i < hatches.size() && i < 16; i++) {
            var h = hatches.get(i);
            if (h.isRemoved()) continue;
            var block = (BlockFactoryPartSC) h.getBlockState().getBlock();
            String kind = block.getPartKind() == PlantPartKind.FLUID_HATCH ? "F" : "I";
            BlockPos hp = h.getBlockPos();
            String pin = h.getPinnedFluid() == null ? "" : h.getPinnedFluid().toString();
            out.add("H|" + i + "|" + kind + "|" + h.getMode() + "|" + hp.getX() + "|" + hp.getY() + "|" + hp.getZ()
                    + "|" + controller.describeHatchWall(h) + "|" + pin);
        }
        var bad = controller.getBadPositions();
        for (int i = 0; i < bad.size() && i < 16; i++) {
            BlockPos bp = bad.get(i);
            out.add("B|" + bp.getX() + "|" + bp.getY() + "|" + bp.getZ());
        }
        if (controller.getPlantKind() == PlantKind.ORES_ADV) {
            for (int l = 0; l < BlockEntityFactoryControllerSC.ADV_LINES; l++) {
                out.add("L|" + l
                        + "|" + (controller.isLineEnabled(l) ? 1 : 0)
                        + "|" + controller.getLineState(l)
                        + "|" + controller.getLineRate(l)
                        + "|" + controller.getLineOrder(l)
                        + "|" + controller.getLineMade(l));
            }
            for (int k = 0; k < BlockEntityFactoryControllerSC.ADV_KINDS; k++) {
                out.add("K|" + k
                        + "|" + controller.getKindCount(k)
                        + "|" + controller.getKindProgress(k)
                        + "|" + controller.getKindQueue(k)
                        + "|" + (controller.isKindRunning(k) ? 1 : 0));
            }
            int cl = controller.getFluidAmount(net.minecraft.core.registries.BuiltInRegistries.FLUID
                    .get(com.sc.SiliconAgeMod.id("chlorine")));
            int ticl4 = controller.getFluidAmount(net.minecraft.core.registries.BuiltInRegistries.FLUID
                    .get(com.sc.SiliconAgeMod.id("ticl4")));
            out.add("P|" + controller.getEuNeedEstimate() + "|" + controller.getEuIncomeEstimate()
                    + "|" + cl + "|" + ticl4);
        } else if (controller.getPlantKind() == PlantKind.CHEMISTRY) {
            for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_LINES; l++) {
                out.add("C|" + l
                        + "|" + (controller.isLineEnabled(l) ? 1 : 0)
                        + "|" + controller.getChemLineState(l)
                        + "|" + controller.getChemLineFluidMb(l)
                        + "|" + controller.getChemTargetBuckets(l));
            }
            out.add("X|" + controller.getChemSpillMask()
                    + "|" + controller.getEuNeedEstimate()
                    + "|" + controller.getEuIncomeEstimate());
        } else if (controller.getPlantKind() == PlantKind.CHEMISTRY_ADV) {
            out.add("CA|" + controller.getEuNeedEstimate()
                    + "|" + controller.getEuIncomeEstimate()
                    + "|" + controller.getChemAdvCatalyst()
                    + "|" + (controller.hasDisposalTank() ? 1 : 0));
            for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_ADV_LINES; l++) {
                out.add("CL|" + l
                        + "|" + (controller.isLineEnabled(l) ? 1 : 0)
                        + "|" + controller.getChemAdvLineState(l)
                        + "|" + controller.getChemAdvFluidMb(l + 1)
                        + "|" + controller.getChemAdvTargetBuckets(l)
                        + "|" + controller.getChemAdvMode(l)
                        + "|" + controller.getChemAdvLineRate(l));
            }
        } else if (controller.getPlantKind() == PlantKind.ELECTRONICS) {
            out.add("E|" + controller.getElecOrder()
                    + "|" + controller.getElecMade()
                    + "|" + controller.getElecLost()
                    + "|" + controller.getElecRate()
                    + "|" + controller.getElecNeedRadiators()
                    + "|" + controller.getElecHotMask()
                    + "|" + controller.getElecDopant()
                    + "|" + controller.getElecIngotsLeft());
            for (int n = 0; n < BlockEntityFactoryControllerSC.ELEC_NODES; n++) {
                out.add("N|" + n
                        + "|" + controller.getElecNodeCount(n)
                        + "|" + controller.getElecNodeProgress(n)
                        + "|" + controller.getElecNodeQueue(n)
                        + "|" + (controller.isElecNodeRunning(n) ? 1 : 0));
            }
            for (int k = 0; k < BlockEntityFactoryControllerSC.ELEC_KINDS; k++) {
                out.add("EK|" + k + "|" + controller.getElecKindCount(k));
            }
        } else if (controller.getPlantKind() == PlantKind.ELECTRONICS_ADV) {
            out.add("EA|" + controller.getEuNeedEstimate()
                    + "|" + controller.getEuIncomeEstimate()
                    + "|" + controller.getElecNeedRadiators()
                    + "|" + controller.getElecHotMask()
                    + "|" + controller.getElecDopant()
                    + "|" + controller.getElecIngotsLeft()
                    + "|" + controller.getEAdvStockDies()
                    + "|" + controller.getEAdvStockCompound()
                    + "|" + controller.getEAdvStockFrames()
                    + "|" + controller.getElecLost());
            for (int l = 0; l < BlockEntityFactoryControllerSC.EADV_LINES; l++) {
                out.add("EL|" + l
                        + "|" + (controller.isLineEnabled(l) ? 1 : 0)
                        + "|" + controller.getEAdvLineState(l)
                        + "|" + controller.getEAdvLineRate(l)
                        + "|" + controller.getEAdvLineOrder(l)
                        + "|" + controller.getEAdvLineMade(l));
            }
            for (int n = 0; n < BlockEntityFactoryControllerSC.EADV_NODES; n++) {
                out.add("EN|" + n
                        + "|" + controller.getEAdvNodeCount(n)
                        + "|" + controller.getEAdvNodeProgress(n)
                        + "|" + controller.getEAdvNodeQueue(n)
                        + "|" + (controller.isEAdvNodeRunning(n) ? 1 : 0));
            }
            for (int k = 0; k < BlockEntityFactoryControllerSC.EADV_KINDS; k++) {
                out.add("EK|" + k + "|" + controller.getEAdvKindCount(k));
            }
        }
        return List.copyOf(out);
    }

    private List<ItemStack> buildExtraItems() {
        List<ItemStack> out = new ArrayList<>(5);
        for (int i = 0; i < 5; i++) {
            out.add(controller.getConveyorSample(i).copy());
        }
        return out;
    }

    private static boolean sameItemLists(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        }
        return true;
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
    public void applySyncedExtras(List<String> strings, List<ItemStack> ghostItems) {
        if (!owner.level().isClientSide) return;
        this.extraStrings = List.copyOf(strings);
        this.extraItems = List.copyOf(ghostItems);
    }

    @Override
    public void handleClientButton(ServerPlayer player, BlockPos pos,
                                   int buttonId, int arg) {
        if (player.containerMenu != this || !this.pos.equals(pos)
                || !player.mayBuild() || player.isSpectator()
                || !stillValid(player) || !player.level().mayInteract(player, pos)) {
            return;
        }

        switch (buttonId) {
            case SCMenuLayout.BTN_POWER -> {
                if (arg != 0) return;
                controller.setPowerOn(!controller.isPowerOn());
            }
            case SCMenuLayout.BTN_REDSTONE -> {
                if (arg != 0) return;
                controller.setRedstoneMode((controller.getRedstoneMode() + 1) % 3);
            }
            case BTN_LAST_STAGE -> {
                if (arg == 0) {
                    controller.setLastStage((controller.getLastStage() + 1) % 4);
                } else if (arg >= 1 && arg <= 4) {
                    controller.setLastStage(arg - 1);
                } else {
                    return;
                }
            }
            case BTN_TOGGLE_LINE -> {
                if (arg < 0 || arg >= 24) return;
                controller.toggleLine(arg);
            }
            case BTN_TAB -> {
                int clamped = Math.clamp(arg, 0, getTabCount() - 1);
                activeTab = clamped;
                applyTabVisibility();
                return;
            }
            case BTN_UNLOAD -> {
                if (arg != 0) return;
                if (controller.getLevel() instanceof ServerLevel sl) {
                    controller.unloadOutputs(sl);
                }
            }
            case BTN_SORT -> {
                if (arg != 0) return;
                controller.sortInventory();
            }
            case BTN_HATCH_MODE -> {
                int hatchIdx = arg / 4;
                int mode = arg % 4;
                if (hatchIdx < 0 || mode < 0 || mode > 2) return;
                controller.setHatchMode(hatchIdx, mode);
            }
            case BTN_CLEAR_FLUID -> {
                if (controller.getPlantKind() == PlantKind.CHEMISTRY_ADV && arg >= 100) {
                    int idx = arg - 100;
                    if (idx < 0 || idx >= BlockEntityFactoryControllerSC.CHEM_ADV_FLUIDS) return;
                    var id = net.minecraft.resources.ResourceLocation.tryParse(
                            BlockEntityFactoryControllerSC.CHEM_ADV_TANK_FLUIDS[idx]);
                    controller.clearFluidById(id);
                } else {
                    if (arg < 0 || arg >= 24) return;
                    controller.clearFluidByIndex(arg);
                }
            }
            case BTN_LINE_ORDER -> {
                int line = arg / 4;
                int op = arg % 4;
                if (op < 0 || op > 3) return;
                int delta = switch (op) {
                    case 0 -> -16;
                    case 1 -> 16;
                    case 2 -> -64;
                    default -> 64;
                };
                if (controller.getPlantKind() == PlantKind.ELECTRONICS_ADV) {
                    if (line < 0 || line >= BlockEntityFactoryControllerSC.EADV_LINES) return;
                    controller.changeEAdvOrder(line, delta);
                } else {
                    if (line < 0 || line >= BlockEntityFactoryControllerSC.ADV_LINES) return;
                    controller.changeLineOrder(line, delta);
                }
            }
            case BTN_CHEM_TARGET -> {
                int line = arg / 4;
                int op = arg % 4;
                if (op < 0 || op > 3) return;
                int delta = switch (op) {
                    case 0 -> -1;
                    case 1 -> 1;
                    case 2 -> -4;
                    default -> 4;
                };
                if (controller.getPlantKind() == PlantKind.CHEMISTRY_ADV) {
                    if (line < 0 || line >= BlockEntityFactoryControllerSC.CHEM_ADV_LINES) return;
                    controller.changeChemAdvTarget(line, delta);
                } else {
                    if (line < 0 || line >= BlockEntityFactoryControllerSC.CHEM_LINES) return;
                    controller.changeChemTarget(line, delta);
                }
            }
            case BTN_CHEM_ADV_MODE -> {
                if (controller.getPlantKind() != PlantKind.CHEMISTRY_ADV) return;
                if (arg < 0 || arg >= BlockEntityFactoryControllerSC.CHEM_ADV_LINES) return;
                controller.cycleChemAdvMode(arg);
            }
            case BTN_CHEM_SPILL -> {
                if (arg < 0 || arg >= BlockEntityFactoryControllerSC.CHEM_SPILL_COUNT) return;
                controller.toggleChemSpill(arg);
            }
            case BTN_HATCH_PIN -> {
                boolean rev = arg >= 100;
                int hIdx = rev ? arg - 100 : arg;
                if (hIdx < 0 || hIdx >= 16) return;
                controller.cycleHatchFluidPin(hIdx, rev);
            }
            case BTN_ELEC_ORDER -> {
                if (arg < 0 || arg > 3) return;
                int delta = switch (arg) {
                    case 0 -> -64;
                    case 1 -> 64;
                    case 2 -> -256;
                    default -> 256;
                };
                controller.changeElecOrder(delta);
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
        if (!slot.isActive() || !slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;

        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;

        if (index < PLAYER_START) {
            moved = moveItemStackTo(stack, PLAYER_START, PLAYER_END, true);
            if (moved && index >= OUTPUT_START && index < TOOL_START) {
                slot.onQuickCraft(stack, original);
            }
        } else {
            moved = moveItemStackTo(stack, BATTERY_SLOT, BATTERY_SLOT + 1, false);
            if (!moved && activeTab == TAB_MODULES) {
                moved = moveItemStackTo(stack, UPGRADE_START, UPGRADE_START + UPGRADE_COUNT, false);
            }
            if (!moved && activeTab == TAB_STORE) {
                PlantKind pk = getPlantKind();
                if (pk == PlantKind.ORES_ADV) {
                    moved = moveItemStackTo(stack, REAGENT_START, REAGENT_START + REAGENT_COUNT, false);
                } else if (pk == PlantKind.ELECTRONICS || pk == PlantKind.ELECTRONICS_ADV) {
                    int maxTools = pk == PlantKind.ELECTRONICS ? 4 : 8;
                    int toolIdx = BlockEntityFactoryControllerSC.toolSlotIndexFor(stack);
                    if (toolIdx >= 0 && toolIdx < maxTools) {
                        moved = moveItemStackTo(stack, TOOL_START + toolIdx, TOOL_START + toolIdx + 1, false)
                                || moveItemStackTo(stack, SPARE_TOOL_START + toolIdx, SPARE_TOOL_START + toolIdx + 1, false);
                    }
                }
                if (!moved) {
                    int maxIn = pk == PlantKind.ELECTRONICS ? 6 : pk == PlantKind.ELECTRONICS_ADV ? 8 : INPUT_COUNT;
                    moved = moveItemStackTo(stack, INPUT_START, INPUT_START + maxIn, false);
                    if (!moved && pk == PlantKind.CHEMISTRY_ADV) {
                        moved = moveItemStackTo(stack, REAGENT_START, REAGENT_START + REAGENT_COUNT, false);
                    }
                }
            }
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
        if (controller != null) controller.setChanged();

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
    public Tier getSyncedInputTier() { return Tier.byOrdinal((int) state[14]); }
    public @Nullable Tier getSyncedLineTier() { return state[15] < 0L ? null : Tier.byOrdinal((int) state[15]); }
    public int getStatusCode() { return (int) state[16]; }
    public long getLastEuPerTick() { return state[17]; }
    public int getPerMinute() { return (int) state[18]; }
    public int getSlowStage() { return (int) state[19]; }
    public int getLineMask() { return (int) state[20]; }
    public int getBadReasonCode() { return (int) state[21]; }
    public BlockPos getBoxOrigin() { return new BlockPos((int) state[22], (int) state[23], (int) state[24]); }
    public int getStageCount(int s) { return s >= 0 && s < 4 ? (int) state[25 + s] : 0; }
    public int getStageProgress(int s) { return s >= 0 && s < 4 ? (int) state[29 + s] : 0; }
    public int getStageQueue(int s) { return s >= 0 && s < 4 ? (int) state[33 + s] : 0; }
    public boolean isStageRunning(int s) { return s >= 0 && s < 4 && (state[37] & (1L << s)) != 0L; }
    public boolean hasDisposalTank() { return (state[37] & (1L << 4)) != 0L; }
    public boolean acceptsSyncedAnyVoltage() { return (state[37] & (1L << 5)) != 0L; }

    public List<SimpleFluidContent> getFluidSnapshot() { return fluids; }
    public List<String> getExtraStrings() { return extraStrings; }
    public ItemStack getConveyorSample(int idx) {
        return idx >= 0 && idx < extraItems.size() ? extraItems.get(idx) : ItemStack.EMPTY;
    }

    public String getBadSummary() {
        for (String s : extraStrings) {
            if (s.startsWith("S|")) return s.substring(2);
        }
        return "";
    }

    public record HatchEntry(int index, boolean fluid, int mode, BlockPos pos, String wall, String pinnedFluid) {}

    public List<HatchEntry> getHatchEntries() {
        List<HatchEntry> list = new ArrayList<>();
        for (String s : extraStrings) {
            if (!s.startsWith("H|")) continue;
            String[] p = s.split("\\|", -1);
            if (p.length < 8) continue;
            try {
                list.add(new HatchEntry(
                        Integer.parseInt(p[1]),
                        "F".equals(p[2]),
                        Integer.parseInt(p[3]),
                        new BlockPos(Integer.parseInt(p[4]), Integer.parseInt(p[5]), Integer.parseInt(p[6])),
                        p[7],
                        p.length >= 9 ? p[8] : ""
                ));
            } catch (NumberFormatException ignored) {
            }
        }
        return list;
    }

    public record ChemLineEntry(int line, boolean on, int stateCode, int haveMb, int targetBuckets) {}
    public record ChemExtraInfo(int spillMask, int needEu, int incomeEu) {
        public boolean isSpillOn(int idx) {
            return idx >= 0 && idx < BlockEntityFactoryControllerSC.CHEM_SPILL_COUNT
                    && (spillMask & (1 << idx)) != 0;
        }
    }

    public ChemLineEntry getChemLine(int line) {
        String prefix = "C|" + line + "|";
        for (String s : extraStrings) {
            if (!s.startsWith(prefix)) continue;
            String[] p = s.split("\\|");
            if (p.length < 6) continue;
            try {
                return new ChemLineEntry(
                        line,
                        Integer.parseInt(p[2]) != 0,
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]),
                        Integer.parseInt(p[5])
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new ChemLineEntry(line, (getLineMask() & (1 << line)) != 0,
                BlockEntityFactoryControllerSC.C_STOPPED, 0, line == 6 ? 4 : 8);
    }

    public ChemExtraInfo getChemExtra() {
        for (String s : extraStrings) {
            if (!s.startsWith("X|")) continue;
            String[] p = s.split("\\|");
            if (p.length < 4) continue;
            try {
                return new ChemExtraInfo(
                        Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]),
                        Integer.parseInt(p[3])
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new ChemExtraInfo(0, 0, 0);
    }

    public record ChemAdvInfo(int needEu, int incomeEu, int catalyst, boolean hasDisposal) {}

    public record ChemAdvLineEntry(int line, boolean on, int stateCode, int haveMb,
                                   int targetBuckets, int mode, int rateMbMin) {}

    public ChemAdvInfo getChemAdvInfo() {
        for (String s : extraStrings) {
            if (!s.startsWith("CA|")) continue;
            String[] p = s.split("\\|");
            if (p.length < 5) continue;
            try {
                return new ChemAdvInfo(
                        Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]),
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]) != 0
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new ChemAdvInfo(0, 0, 0, hasDisposalTank());
    }

    public ChemAdvLineEntry getChemAdvLine(int line) {
        String prefix = "CL|" + line + "|";
        for (String s : extraStrings) {
            if (!s.startsWith(prefix)) continue;
            String[] p = s.split("\\|");
            if (p.length < 8) continue;
            try {
                return new ChemAdvLineEntry(
                        line,
                        Integer.parseInt(p[2]) != 0,
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]),
                        Integer.parseInt(p[5]),
                        Integer.parseInt(p[6]),
                        Integer.parseInt(p[7])
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new ChemAdvLineEntry(line, (getLineMask() & (1 << line)) != 0,
                BlockEntityFactoryControllerSC.C_STOPPED, 0, 16, BlockEntityFactoryControllerSC.CA_MODE_GIVE, 0);
    }

    public int getChemAdvFluidMbByIndex(int fluidIdx) {
        if (fluidIdx < 0 || fluidIdx >= BlockEntityFactoryControllerSC.CHEM_ADV_FLUIDS) return 0;
        String target = BlockEntityFactoryControllerSC.CHEM_ADV_TANK_FLUIDS[fluidIdx];
        for (SimpleFluidContent c : fluids) {
            if (c.isEmpty()) continue;
            var key = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(c.getFluid());
            if (key.toString().equals(target)) return c.getAmount();
        }
        return 0;
    }

    public record ElecInfo(int order, int made, int lost, int rate, int needRadiators,
                           int hotMask, int dopant, int ingotsLeft) {}

    public record ElecNodeEntry(int node, int count, int progress, int queue, boolean running) {}

    public ElecInfo getElecInfo() {
        for (String s : extraStrings) {
            if (!s.startsWith("E|")) continue;
            String[] p = s.split("\\|");
            if (p.length < 9) continue;
            try {
                return new ElecInfo(
                        Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]),
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]),
                        Integer.parseInt(p[5]),
                        Integer.parseInt(p[6]),
                        Integer.parseInt(p[7]),
                        Integer.parseInt(p[8])
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new ElecInfo(0, 0, 0, 0, 0, 0, 0, 0);
    }

    public ElecNodeEntry getElecNode(int node) {
        String prefix = "N|" + node + "|";
        for (String s : extraStrings) {
            if (!s.startsWith(prefix)) continue;
            String[] p = s.split("\\|");
            if (p.length < 6) continue;
            try {
                return new ElecNodeEntry(
                        node,
                        Integer.parseInt(p[2]),
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]),
                        Integer.parseInt(p[5]) != 0
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new ElecNodeEntry(node, 0, 0, 0, false);
    }

    public int getElecKindCount(int kind) {
        String prefix = "EK|" + kind + "|";
        for (String s : extraStrings) {
            if (!s.startsWith(prefix)) continue;
            String[] p = s.split("\\|");
            if (p.length < 3) continue;
            try {
                return Integer.parseInt(p[2]);
            } catch (NumberFormatException ignored) {
            }
        }
        return 0;
    }

    public record AdvLineEntry(int line, boolean on, int stateCode, int rate, int order, int made) {
        public int baseState() { return stateCode & 255; }
        public int missingKind() { return (stateCode >> 8) & 255; }
    }

    public record AdvKindEntry(int kind, int count, int progress, int queue, boolean running) {}

    public record AdvPowerInfo(int needEu, int incomeEu, int chlorineMb, int ticl4Mb) {}

    public AdvLineEntry getAdvLine(int line) {
        String prefix = "L|" + line + "|";
        for (String s : extraStrings) {
            if (!s.startsWith(prefix)) continue;
            String[] p = s.split("\\|");
            if (p.length < 7) continue;
            try {
                return new AdvLineEntry(
                        line,
                        Integer.parseInt(p[2]) != 0,
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]),
                        Integer.parseInt(p[5]),
                        Integer.parseInt(p[6])
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new AdvLineEntry(line, (getLineMask() & (1 << line)) != 0,
                BlockEntityFactoryControllerSC.L_STOPPED, 0, 0, 0);
    }

    public AdvKindEntry getAdvKind(int kind) {
        String prefix = "K|" + kind + "|";
        for (String s : extraStrings) {
            if (!s.startsWith(prefix)) continue;
            String[] p = s.split("\\|");
            if (p.length < 6) continue;
            try {
                return new AdvKindEntry(
                        kind,
                        Integer.parseInt(p[2]),
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]),
                        Integer.parseInt(p[5]) != 0
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new AdvKindEntry(kind, 0, 0, 0, false);
    }

    public AdvPowerInfo getAdvPowerInfo() {
        for (String s : extraStrings) {
            if (!s.startsWith("P|")) continue;
            String[] p = s.split("\\|");
            if (p.length < 5) continue;
            try {
                return new AdvPowerInfo(
                        Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]),
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4])
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new AdvPowerInfo(0, 0, 0, 0);
    }

    public record ElecAdvInfo(int needEu, int incomeEu, int needRadiators, int hotMask,
                              int dopant, int ingotsLeft, int stockDies, int stockCompound,
                              int stockFrames, int lost) {}

    public ElecAdvInfo getElecAdvInfo() {
        for (String s : extraStrings) {
            if (!s.startsWith("EA|")) continue;
            String[] p = s.split("\\|");
            if (p.length < 11) continue;
            try {
                return new ElecAdvInfo(
                        Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]),
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]),
                        Integer.parseInt(p[5]),
                        Integer.parseInt(p[6]),
                        Integer.parseInt(p[7]),
                        Integer.parseInt(p[8]),
                        Integer.parseInt(p[9]),
                        Integer.parseInt(p[10])
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new ElecAdvInfo(0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    public AdvLineEntry getElecAdvLine(int line) {
        String prefix = "EL|" + line + "|";
        for (String s : extraStrings) {
            if (!s.startsWith(prefix)) continue;
            String[] p = s.split("\\|");
            if (p.length < 7) continue;
            try {
                return new AdvLineEntry(
                        line,
                        Integer.parseInt(p[2]) != 0,
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]),
                        Integer.parseInt(p[5]),
                        Integer.parseInt(p[6])
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new AdvLineEntry(line, (getLineMask() & (1 << line)) != 0,
                BlockEntityFactoryControllerSC.L_STOPPED, 0, 0, 0);
    }

    public AdvKindEntry getElecAdvNode(int node) {
        String prefix = "EN|" + node + "|";
        for (String s : extraStrings) {
            if (!s.startsWith(prefix)) continue;
            String[] p = s.split("\\|");
            if (p.length < 6) continue;
            try {
                return new AdvKindEntry(
                        node,
                        Integer.parseInt(p[2]),
                        Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]),
                        Integer.parseInt(p[5]) != 0
                );
            } catch (NumberFormatException ignored) {
            }
        }
        return new AdvKindEntry(node, 0, 0, 0, false);
    }

    public int getElecAdvKindCount(int kind) {
        String prefix = "EK|" + kind + "|";
        for (String s : extraStrings) {
            if (!s.startsWith(prefix)) continue;
            String[] p = s.split("\\|");
            if (p.length < 3) continue;
            try {
                return Integer.parseInt(p[2]);
            } catch (NumberFormatException ignored) {
            }
        }
        return 0;
    }

    public List<BlockPos> getBadPositions() {
        List<BlockPos> list = new ArrayList<>();
        for (String s : extraStrings) {
            if (!s.startsWith("B|")) continue;
            String[] p = s.split("\\|");
            if (p.length < 4) continue;
            try {
                list.add(new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])));
            } catch (NumberFormatException ignored) {
            }
        }
        return list;
    }

    private static final class ToggleSlot extends SlotItemHandler {
        private final boolean outputOnly;
        private final int expectedToolIdx;
        private boolean visible = true;

        ToggleSlot(IItemHandler handler, int index, int x, int y, boolean outputOnly, int expectedToolIdx) {
            super(handler, index, x, y);
            this.outputOnly = outputOnly;
            this.expectedToolIdx = expectedToolIdx;
        }

        void setVisible(boolean v) { this.visible = v; }

        @Override public boolean isActive() { return visible; }

        @Override public boolean mayPlace(ItemStack stack) {
            if (outputOnly) return false;
            if (expectedToolIdx >= 0) {
                return BlockEntityFactoryControllerSC.isToolExpectedAt(expectedToolIdx, stack)
                        && super.mayPlace(stack);
            }
            return super.mayPlace(stack);
        }
    }

    private static final class PlayerToggleSlot extends Slot {
        private boolean visible = true;

        PlayerToggleSlot(Inventory inv, int index, int x, int y) {
            super(inv, index, x, y);
        }

        void setVisible(boolean v) { this.visible = v; }

        @Override public boolean isActive() { return visible; }
    }
}
