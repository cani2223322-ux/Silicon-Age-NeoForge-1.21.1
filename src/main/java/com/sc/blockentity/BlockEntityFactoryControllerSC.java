package com.sc.blockentity;

import com.sc.block.BlockCrusherSC;
import com.sc.block.BlockDisposalTankSC;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockFactoryPartSC.HatchBlockEntity;
import com.sc.block.BlockFactoryPartSC.SocketBlockEntity;
import com.sc.block.BlockMachineSC;
import com.sc.capability.SCCapabilities;
import com.sc.energy.Tier;
import com.sc.item.ItemToolSC;
import com.sc.machine.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.*;
import org.jetbrains.annotations.Nullable;

public class BlockEntityFactoryControllerSC extends BlockEntityEnergyBase {
    @FunctionalInterface
    public interface PlantTicker {
        boolean tick(ServerLevel level, BlockEntityFactoryControllerSC controller);
    }

    public static volatile PlantTicker processTicker = (lvl, ctl) -> false;

    public static final int IN_SLOTS = 12, OUT_SLOTS = 12, TOOL_SLOTS = 8, REAGENT_SLOTS = 6,
            SPARE_TOOL_SLOTS = 8, TOTAL_SLOTS = 46;
    public static final int REAGENT_START = 32;
    public static final int SPARE_TOOL_START = 38;
    public static final int STAGES = 4;

    public static final SCToolType[] ELEC_TOOL_TYPES = {
            SCToolType.DIAMOND_WIRE,
            SCToolType.PHOTOMASK,
            SCToolType.SPUTTER_TARGET_COPPER,
            SCToolType.DIAMOND_BLADE,
            SCToolType.MOLD_LEAD_FRAME_3,
            SCToolType.MOLD_LEAD_FRAME_16,
            SCToolType.MOLD_LEAD_FRAME_40,
            SCToolType.EUV_MASK
    };

    // 1.7.10 ORES_ADV 5-line dispatcher constants
    public static final int ADV_LINES = 5;
    public static final int LINE_ORES = 0, LINE_MAGNESIUM = 1, LINE_ALUMINIUM = 2, LINE_STEEL = 3, LINE_TITANIUM = 4;
    public static final int ADV_KINDS = 8;
    public static final int K_CRUSHER = 0, K_WASHER = 1, K_CENTRIFUGE = 2, K_FURNACE = 3,
            K_KILN = 4, K_CELL = 5, K_REACTOR = 6, K_BLAST = 7;

    // Line status codes (1-to-1 with 1.7.10 TileEntityFactoryAdvSC)
    public static final int L_OFF = 0, L_DONE = 1, L_NO_MACHINE = 2, L_STOPPED = 3, L_NO_ENERGY = 4,
            L_FULL = 5, L_NO_COAL = 6, L_NO_HALITE = 7, L_NO_WATER = 8, L_NO_MAGNESIUM = 9,
            L_NO_IRON = 10, L_LYE = 11, L_SLOW = 12, L_WORK = 13, L_IDLE = 14, L_FOR_TITANIUM = 15;

    // 1.7.10 CHEMISTRY 7-fluid dispatcher constants
    public static final int CHEM_LINES = 7;
    public static final int CHEM_SPILL_COUNT = 5; // 0=O2, 1=Ar, 2=NaOH, 3=Cl2, 4=Plates
    public static final String[] CHEM_LINE_FLUIDS = {
            "oxygen", "argon", "photoresist", "developer", "hf", "bcl3", "hcl"
    };
    public static final String[] CHEM_TANK_FLUIDS = {
            "minecraft:water", "siliconage:oxygen", "siliconage:argon", "siliconage:photoresist",
            "siliconage:developer", "siliconage:hf", "siliconage:bcl3", "siliconage:hcl",
            "siliconage:naoh", "siliconage:chlorine"
    };

    // 1.7.10 CHEMISTRY_ADV 22-substance, 6-group, 23-tank EV chemical complex constants
    public static final int CHEM_ADV_LINES = 22;
    public static final int CHEM_ADV_FLUIDS = 23;
    public static final int CA_MODE_GIVE = 0, CA_MODE_OWN = 1, CA_MODE_SPILL = 2, CA_MODES = 3;
    public static final int CA_AHEAD_MB = 2000;
    public static final int CA_CATALYST_RUNS = 4;
    /** 23 canonical fluids: index 0 = water, indices 1..22 = line + 1 (exact 1.7.10 order). */
    public static final String[] CHEM_ADV_TANK_FLUIDS = {
            "minecraft:water",
            "siliconage:oxygen", "siliconage:argon", "siliconage:liquid_helium", "siliconage:krypton",
            "siliconage:hydrogen", "siliconage:naoh", "siliconage:chlorine", "siliconage:heavy_water",
            "siliconage:deuterium", "siliconage:fluorine",
            "siliconage:hcl", "siliconage:hf", "siliconage:developer",
            "siliconage:crude_oil", "siliconage:diesel", "siliconage:photoresist",
            "siliconage:ph3", "siliconage:bcl3", "siliconage:ash3",
            "siliconage:ticl4", "siliconage:zrcl4", "siliconage:sihcl3"
    };
    /** First line index of each of the 6 groups + sentinel (22): Air, Water&Salt, Acids, Oil, Doping, Metallurgy. */
    public static final int[] CHEM_ADV_GROUP_STARTS = {0, 4, 10, 13, 16, 19, 22};
    public static final int C_OFF = 0, C_FULL = 1, C_STOPPED = 2, C_NO_ENERGY = 3, C_PLATES = 4,
            C_WAIT = 5, C_LACKS = 6, C_QUEUE = 7, C_WORK = 8;

    // 1.7.10 ELECTRONICS 9-stage wafer-to-die fab constants (8 machine kinds, 9 operations)
    public static final int ELEC_KINDS = 8;
    public static final int ELEC_NODES = 9;
    public static final int E_SAW = 0, E_OXIDE = 1, E_COAT = 2, E_STEP = 3,
            E_ETCH = 4, E_IMPLANT = 5, E_SPUTTER = 6, E_DICE = 7;
    public static final int EN_SAW = 0, EN_OXIDIZE = 1, EN_RESIST = 2, EN_EXPOSE = 3,
            EN_ETCH = 4, EN_IMPLANT = 5, EN_ANNEAL = 6, EN_SPUTTER = 7, EN_DICE = 8;
    public static final int[] ELEC_NODE_KIND = {
            E_SAW, E_OXIDE, E_COAT, E_STEP, E_ETCH, E_IMPLANT, E_OXIDE, E_SPUTTER, E_DICE
    };

    // 1.7.10 ELECTRONICS_ADV 6-line, 13-kind, 20-node chip & EUV processor fab constants
    public static final int EADV_LINES = 6;
    public static final int EADV_DIES = 0, EADV_TRANSISTOR = 1, EADV_MEMORY = 2,
            EADV_CONTROLLER = 3, EADV_HFO2 = 4, EADV_PROCESSOR = 5;
    public static final int EADV_KINDS = 13;
    public static final int E_ROLL = 8, E_REACT = 9, E_PACK = 10, E_KILN = 11, E_EUV = 12;
    public static final int EADV_NODES = 20;
    public static final int EN_FRAME3 = 9, EN_FRAME16 = 10, EN_FRAME40 = 11, EN_COMPOUND = 12,
            EN_PACK_TR = 13, EN_PACK_MEM = 14, EN_PACK_CTL = 15, EN_HFO2 = 16,
            EN_CERAMIC = 17, EN_PACK_CPU = 18, EN_EUV = 19;
    public static final int[] EADV_NODE_KIND = {
            E_SAW, E_OXIDE, E_COAT, E_STEP, E_ETCH, E_IMPLANT, E_OXIDE, E_SPUTTER, E_DICE,
            E_ROLL, E_ROLL, E_ROLL, E_REACT, E_PACK, E_PACK, E_PACK, E_OXIDE, E_KILN, E_PACK, E_EUV
    };

    public static final int STATUS_UNFORMED = 0;
    public static final int STATUS_OFF = 1;
    public static final int STATUS_WORKING = 2;
    public static final int STATUS_IDLE = 3;
    public static final int STATUS_NO_ENERGY = 4;
    public static final int STATUS_OUT_FULL = 5;
    public static final int STATUS_NO_WATER = 6;

    public static final int BAD_NONE = 0;
    public static final int BAD_WALL = 1;
    public static final int BAD_DUPLICATE_CTRL = 2;
    public static final int BAD_INTERIOR = 3;
    public static final int BAD_PART_OWNED = 4;
    public static final int BAD_UNLOADED = 5;

    private static final int MAX_BAD_POSITIONS = 16;

    private static final Set<BlockEntityFactoryControllerSC> LOADED =
            Collections.newSetFromMap(new WeakHashMap<>());

    public record InteriorStation(BlockPos pos, MachineType type, int overclockers, int quality, int heatSinks) {}

    private final PlantKind plantKind;
    private final LinkedHashMap<Fluid, Integer> fluidBank = new LinkedHashMap<>();
    private final ItemStackHandler itemInventory = new ItemStackHandler(TOTAL_SLOTS) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            if (slot < 0 || slot >= TOTAL_SLOTS) return false;
            if (slot < 24) return true;
            if (slot < REAGENT_START) return stack.getItem() instanceof ItemToolSC;
            if (slot < SPARE_TOOL_START) {
                return plantKind == PlantKind.CHEMISTRY_ADV || isAdvReagentForSlot(slot - REAGENT_START, stack);
            }
            return stack.getItem() instanceof ItemToolSC;
        }
    };
    private final ItemStackHandler batteryInventory = new ItemStackHandler(1) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getCapability(SCCapabilities.EU_ITEM) != null;
        }
    };

    private List<InteriorStation> stations = List.of();
    private List<HatchBlockEntity> hatches = List.of();
    private List<SocketBlockEntity> sockets = List.of();

    /** Opaque in-memory runtime buffer owned by FactoryProcessEngineSC to avoid per-tick NBT churn. */
    @Nullable Object processRuntimeState;
    public static volatile java.util.function.BiConsumer<ServerLevel, BlockEntityFactoryControllerSC> processFlushHook =
            (lvl, ctl) -> {};
    private long pendingReloadEnergy = -1L;

    private boolean formed, hasDisposalTank, scanDirty = true, lowEnergy, outFullFlag, waterMissingFlag, interiorLit;
    private int formedHeight, formedLat = -1, expectedHeight = 3, radiatorCount, lastStage = 3, lineMask = 0xFFFF;
    private BlockPos boxOrigin = BlockPos.ZERO;
    private int badReasonCode = BAD_NONE;
    private String badSummary = "";
    private List<BlockPos> badPositions = List.of();

    private long processedCount;
    private long lastEuPerTick;
    private int statusCode = STATUS_UNFORMED;
    private int slowStage = -1;
    private final int[] stageCount = new int[STAGES];
    private final int[] stageProgress = new int[STAGES];
    private final int[] stageQueue = new int[STAGES];
    private final boolean[] stageRunning = new boolean[STAGES];
    private final ItemStack[] conveyorSamples = {
            ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
    };
    private final ArrayDeque<Long> recentOps = new ArrayDeque<>();
    private int perMinute;

    // ORES_ADV 5-line dispatcher state & 8-kind station telemetry
    private final int[] lineOrders = new int[ADV_LINES];
    private final int[] lineMade = new int[ADV_LINES];
    private final int[] lineStates = new int[ADV_LINES];
    private final int[] lineRates = new int[ADV_LINES];
    @SuppressWarnings("unchecked")
    private final ArrayDeque<Long>[] recentLineOps = new ArrayDeque[ADV_LINES];
    private final int[] kindCount = new int[ADV_KINDS];
    private final int[] kindProgress = new int[ADV_KINDS];
    private final int[] kindQueue = new int[ADV_KINDS];
    private final boolean[] kindRunning = new boolean[ADV_KINDS];
    private int euNeedEstimate;
    private int euIncomeEstimate;
    private long recentIncomeAcc;
    private int recentIncomeTicks;

    // CHEMISTRY 7-fluid dispatcher state (1.7.10 default targets in buckets: 16,16,8,8,8,16,8)
    private final int[] chemTargets = {16, 16, 8, 8, 8, 16, 8};
    private final int[] chemStates = new int[CHEM_LINES];
    private int chemSpillMask;

    // CHEMISTRY_ADV 22-line, 23-tank EV chemical complex state & telemetry
    private final int[] chemAdvTargets = new int[CHEM_ADV_LINES];
    private final int[] chemAdvModes = new int[CHEM_ADV_LINES];
    private final int[] chemAdvStates = new int[CHEM_ADV_LINES];
    private final int[] chemAdvRates = new int[CHEM_ADV_LINES];
    private final int[] chemAdvReserve = new int[CHEM_ADV_FLUIDS];
    private final int[] chemAdvRateBuckets = new int[CHEM_ADV_LINES];
    private int chemAdvCatalyst = 0;
    private long chemAdvRateWindowTick = 0L;
    private int chemAdvTickCounter = 0;
    private int advTickCounter = 0;

    // ELECTRONICS 9-stage wafer fab state & telemetry
    private int elecOrder;
    private int elecMade;
    private int elecLost;
    private int elecRate;
    private int elecNeedRadiators;
    private int elecHotMask;
    private int elecDopant;
    private int elecIngotsLeft;
    private final int[] elecKindCount = new int[ELEC_KINDS];
    private final int[] elecNodeProgress = new int[ELEC_NODES];
    private final int[] elecNodeQueue = new int[ELEC_NODES];
    private final boolean[] elecNodeRunning = new boolean[ELEC_NODES];
    private final ArrayDeque<Long> recentElecDies = new ArrayDeque<>();

    // ELECTRONICS_ADV 6-line, 13-kind, 20-node state & telemetry
    private final int[] eAdvOrders = new int[EADV_LINES];
    private final int[] eAdvMade = new int[EADV_LINES];
    private final int[] eAdvStates = new int[EADV_LINES];
    private final int[] eAdvRates = new int[EADV_LINES];
    @SuppressWarnings("unchecked")
    private final ArrayDeque<Long>[] recentEAdvOps = new ArrayDeque[EADV_LINES];
    private final int[] eAdvKindCount = new int[EADV_KINDS];
    private final int[] eAdvNodeProgress = new int[EADV_NODES];
    private final int[] eAdvNodeQueue = new int[EADV_NODES];
    private final boolean[] eAdvNodeRunning = new boolean[EADV_NODES];
    private int eAdvStockDies;
    private int eAdvStockCompound;
    private int eAdvStockFrames;

    public static int toolSlotIndexFor(ItemStack stack) {
        if (!(stack.getItem() instanceof ItemToolSC tool)) return -1;
        SCToolType type = tool.getToolType();
        if (type == SCToolType.SPUTTER_TARGET_COPPER
                || type == SCToolType.SPUTTER_TARGET_ALUMINIUM
                || type == SCToolType.SPUTTER_TARGET_TUNGSTEN) {
            return 2;
        }
        for (int i = 0; i < ELEC_TOOL_TYPES.length; i++) {
            if (ELEC_TOOL_TYPES[i] == type) return i;
        }
        return -1;
    }

    public static boolean isToolExpectedAt(int toolIdx, ItemStack stack) {
        if (!(stack.getItem() instanceof ItemToolSC)) return false;
        int matched = toolSlotIndexFor(stack);
        return matched < 0 || matched == toolIdx;
    }

    /** Moves spare tools (38..45) into empty working tool slots (24..31) automatically. */
    public void promoteSpareTools() {
        boolean moved = false;
        for (int i = 0; i < TOOL_SLOTS; i++) {
            int workSlot = 24 + i;
            int spareSlot = SPARE_TOOL_START + i;
            if (itemInventory.getStackInSlot(workSlot).isEmpty()
                    && !itemInventory.getStackInSlot(spareSlot).isEmpty()) {
                itemInventory.setStackInSlot(workSlot, itemInventory.getStackInSlot(spareSlot));
                itemInventory.setStackInSlot(spareSlot, ItemStack.EMPTY);
                moved = true;
            }
        }
        if (moved) setChanged();
    }

    public static boolean isAdvReagentForSlot(int relSlot, ItemStack stack) {
        if (stack.isEmpty() || relSlot < 0 || relSlot >= REAGENT_SLOTS) return false;
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return switch (relSlot / 2) {
            case 0 -> path.equals("coal") || path.equals("charcoal") || path.equals("dust_carbon")
                    || path.equals("coke") || path.equals("coal_coke");
            case 1 -> path.contains("halite") || path.equals("salt") || path.equals("dust_salt");
            case 2 -> path.equals("ingot_magnesium") || path.equals("magnesium_ingot");
            default -> false;
        };
    }

    private static PlantKind resolveKind(BlockState state) {
        return ((BlockFactoryPartSC) state.getBlock()).getPlantKind();
    }

    public BlockEntityFactoryControllerSC(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, resolveKind(state).baseTier(), 4);
        plantKind = resolveKind(state);
        expectedHeight = plantKind.minHeight();
        if (plantKind == PlantKind.ORES_ADV) {
            // 1.7.10 default: Ores, Magnesium, Aluminium, Titanium ON; Steel OFF so iron isn't eaten unexpectedly
            lineMask = 0b10111;
        } else if (plantKind == PlantKind.CHEMISTRY) {
            // 1.7.10 default: O2, Ar, Photoresist, Developer, HF, BCl3 ON; HCl OFF
            lineMask = 0b0111111;
        } else if (plantKind == PlantKind.CHEMISTRY_ADV) {
            // 1.7.10 default: all 22 substance lines ON, 16 buckets target, GIVE mode
            lineMask = (1 << CHEM_ADV_LINES) - 1;
        } else if (plantKind == PlantKind.ELECTRONICS_ADV) {
            // 1.7.10 default: Dies, Transistors, Memory, Controllers ON; HfO2, Processors OFF
            lineMask = 0b001111;
        }
        Arrays.fill(chemAdvTargets, 16);
        for (int i = 0; i < ADV_LINES; i++) {
            recentLineOps[i] = new ArrayDeque<>();
        }
        for (int i = 0; i < EADV_LINES; i++) {
            recentEAdvOps[i] = new ArrayDeque<>();
        }
    }

    @Override public boolean isEnergySink(@Nullable Direction side) { return false; }
    @Override public boolean isEnergySource(@Nullable Direction side) { return false; }

    /** 1.7.10 TileEntityFactorySC.isModule: the only modules a plant controller takes (all of them work). */
    @Override
    public boolean canAcceptUpgrade(UpgradeType type) {
        return switch (type) {
            case OVERCLOCKER, TRANSFORMER, UNIVERSAL_TRANSFORMER, ENERGY_STORAGE,
                 EJECTOR, PULLER, TANK_EXTENSION -> true;
            default -> false;
        };
    }

    @Override
    public @Nullable Tier strongestAdjacentLineTier() {
        Tier best = super.strongestAdjacentLineTier();
        for (SocketBlockEntity s : sockets) {
            if (s.isRemoved() || s.resolveController() != this) continue;
            Tier t = s.strongestAdjacentLineTier();
            if (t != null && (best == null || t.ordinal() > best.ordinal())) {
                best = t;
            }
        }
        return best;
    }

    @Override
    public void applyPlacedFromItem(ItemStack stack) {
        super.applyPlacedFromItem(stack);
        this.powerOn = false;
    }

    public static long effectiveStationEu(long baseEu, int totalOc, int quality) {
        long eu = UpgradeType.energyPerTick(Math.max(1L, baseEu), totalOc);
        int q = UpgradeType.QUALITY.effectiveCount(quality);
        if (q > 0) {
            double scaled = eu * Math.pow(1.25D, q);
            eu = scaled >= (double) Long.MAX_VALUE ? Long.MAX_VALUE : (long) Math.ceil(scaled);
        }
        return Math.max(1L, Math.min(eu, Integer.MAX_VALUE / 4L));
    }

    private long requiredWorkBuffer() {
        if (stations.isEmpty()) return 0L;
        int ctlOc = upgradeCount(UpgradeType.OVERCLOCKER);
        long sum = 0L;
        for (var st : stations) {
            int totalOc = UpgradeType.OVERCLOCKER.effectiveCount(st.overclockers() + ctlOc);
            long baseEu = Math.max(1L, st.type().euPerTick());
            sum += effectiveStationEu(baseEu, totalOc, st.quality());
            if (sum >= Integer.MAX_VALUE / 8L) {
                return Integer.MAX_VALUE / 2L;
            }
        }
        return sum * 4L;
    }

    @Override public long getMaxEnergyStored() {
        long base = plantKind.baseEnergyBuffer() + (long) upgradeCount(UpgradeType.ENERGY_STORAGE) * 100_000L;
        return Math.max(base, requiredWorkBuffer());
    }

    public int getTankCapacityMb() {
        int step = plantKind == PlantKind.CHEMISTRY_ADV ? 32_000 : 16_000;
        return plantKind.baseTankCapacityMb() + step * Math.min(4, upgradeCount(UpgradeType.TANK_EXTENSION));
    }

    public int getDistinctFluidCount() { return fluidBank.size(); }
    public int getFluidAmount(Fluid f) { return fluidBank.getOrDefault(f, 0); }

    public int fillFluid(Fluid f, int mb, boolean simulate) {
        if (f == null || f == Fluids.EMPTY || mb <= 0 || (!fluidBank.containsKey(f) && fluidBank.size() >= 24)) return 0;
        int old = getFluidAmount(f), n = Math.min(mb, Math.max(0, getTankCapacityMb() - old));
        if (!simulate && n > 0) { fluidBank.put(f, old + n); setChanged(); }
        return n;
    }

    public int drainFluid(Fluid f, int mb, boolean simulate) {
        int old = getFluidAmount(f), n = Math.min(old, Math.max(0, mb));
        if (!simulate && n > 0) {
            if (n == old) fluidBank.remove(f); else fluidBank.put(f, old - n);
            setChanged();
        }
        return n;
    }

    public boolean clearFluidByIndex(int index) {
        if (index < 0 || index >= fluidBank.size()) return false;
        Fluid target = fluidBank.keySet().stream().skip(index).findFirst().orElse(null);
        if (target == null) return false;
        fluidBank.remove(target);
        markDirtyAndSync();
        return true;
    }

    public boolean clearFluidById(ResourceLocation id) {
        if (id == null) return false;
        Fluid f = BuiltInRegistries.FLUID.get(id);
        if (f == Fluids.EMPTY || !fluidBank.containsKey(f)) return false;
        fluidBank.remove(f);
        markDirtyAndSync();
        return true;
    }

    public List<FluidStack> getFluidSnapshot() {
        return fluidBank.entrySet().stream().limit(24).map(e -> new FluidStack(e.getKey(), e.getValue())).toList();
    }

    public IItemHandler getHatchItemHandler(int mode) {
        return new IItemHandler() {
            public int getSlots() { return TOTAL_SLOTS; }
            public ItemStack getStackInSlot(int i) {
                return (i < 0 || i >= TOTAL_SLOTS) ? ItemStack.EMPTY : itemInventory.getStackInSlot(i);
            }
            public int getSlotLimit(int i) {
                return (i < 0 || i >= TOTAL_SLOTS) ? 0 : itemInventory.getSlotLimit(i);
            }
            public boolean isItemValid(int i, ItemStack s) {
                if (!formed || mode == 2 || i < 0 || i >= TOTAL_SLOTS) return false;
                if (i < 12) return true;
                if (i >= 24 && i < REAGENT_START) return s.getItem() instanceof ItemToolSC;
                if (i >= REAGENT_START && i < SPARE_TOOL_START) {
                    return plantKind == PlantKind.CHEMISTRY_ADV
                            || (plantKind == PlantKind.ORES_ADV && isAdvReagentForSlot(i - REAGENT_START, s));
                }
                return false;
            }
            public ItemStack insertItem(int i, ItemStack s, boolean sim) {
                return isItemValid(i, s) ? itemInventory.insertItem(i, s, sim) : s;
            }
            public ItemStack extractItem(int i, int n, boolean sim) {
                return n > 0 && formed && mode != 1 && i >= 12 && i < 24 ? itemInventory.extractItem(i, n, sim) : ItemStack.EMPTY;
            }
        };
    }

    public IFluidHandler getHatchFluidHandler(int mode, @Nullable ResourceLocation pin) {
        return new IFluidHandler() {
            private boolean matches(Fluid f) { return pin == null || pin.equals(BuiltInRegistries.FLUID.getKey(f)); }
            public int getTanks() { return 24; }
            public int getTankCapacity(int i) { return getTankCapacityMb(); }
            public FluidStack getFluidInTank(int i) {
                if (i < 0 || i >= fluidBank.size()) return FluidStack.EMPTY;
                Fluid f = fluidBank.keySet().stream().skip(i).findFirst().orElse(Fluids.EMPTY);
                return matches(f) ? new FluidStack(f, getFluidAmount(f)) : FluidStack.EMPTY;
            }
            public boolean isFluidValid(int i, FluidStack s) {
                return formed && mode != 2 && !s.isEmpty() && matches(s.getFluid()) && s.getComponentsPatch().isEmpty();
            }
            public int fill(FluidStack s, FluidAction a) {
                return isFluidValid(0, s) ? fillFluid(s.getFluid(), s.getAmount(), a.simulate()) : 0;
            }
            public FluidStack drain(FluidStack s, FluidAction a) {
                if (!formed || mode == 1 || s.isEmpty() || !matches(s.getFluid()) || !s.getComponentsPatch().isEmpty())
                    return FluidStack.EMPTY;
                // 1.7.10 canon: never drain input Water or internal CHEMISTRY intermediates (H2, F2, crude_oil) via hatches!
                if (plantKind != PlantKind.CHEMISTRY_ADV && s.getFluid() == Fluids.WATER) {
                    return FluidStack.EMPTY;
                }
                if (plantKind == PlantKind.CHEMISTRY) {
                    String path = BuiltInRegistries.FLUID.getKey(s.getFluid()).getPath();
                    if (path.equals("hydrogen") || path.equals("fluorine") || path.equals("crude_oil")) {
                        return FluidStack.EMPTY;
                    }
                }
                int maxDrain = s.getAmount();
                if (plantKind == PlantKind.CHEMISTRY_ADV) {
                    int idx = chemAdvFluidIndex(s.getFluid());
                    if (idx >= 0) {
                        maxDrain = Math.min(maxDrain, getChemAdvSpareMb(idx));
                        if (maxDrain <= 0) return FluidStack.EMPTY;
                    }
                }
                int n = drainFluid(s.getFluid(), maxDrain, a.simulate());
                return n > 0 ? new FluidStack(s.getFluid(), n) : FluidStack.EMPTY;
            }
            public FluidStack drain(int n, FluidAction a) {
                for (Fluid f : fluidBank.keySet()) {
                    if (matches(f) && n > 0) {
                        FluidStack res = drain(new FluidStack(f, n), a);
                        if (!res.isEmpty()) return res;
                    }
                }
                return FluidStack.EMPTY;
            }
        };
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel) { LOADED.add(this); scanDirty = true; }
    }

    private void detach(boolean chunkUnload) {
        LOADED.remove(this);
        if (chunkUnload) {
            // Never mutate world blocks or send chunk updates during chunk unload!
            hatches = List.of();
            sockets = List.of();
            return;
        }
        if (level instanceof ServerLevel sl) {
            if ((plantKind == PlantKind.ORES || plantKind == PlantKind.ORES_ADV
                    || plantKind == PlantKind.CHEMISTRY || plantKind == PlantKind.CHEMISTRY_ADV
                    || plantKind == PlantKind.ELECTRONICS || plantKind == PlantKind.ELECTRONICS_ADV)
                    && interiorLit) {
                setInteriorLit(sl, false);
            }
            bind(0, List.of(), List.of(), List.of(), 0, false);
        }
    }

    @Override public void setRemoved() { detach(false); super.setRemoved(); }
    @Override public void onChunkUnloaded() { detach(true); super.onChunkUnloaded(); }

    public static void markNearbyDirty(Level level, BlockPos p) {
        if (!level.isClientSide) for (var c : LOADED) {
            int d = Math.max(Math.max(Math.abs(c.worldPosition.getX() - p.getX()),
                    Math.abs(c.worldPosition.getY() - p.getY())),
                    Math.abs(c.worldPosition.getZ() - p.getZ()));
            if (c.level == level && d <= 8) c.scanDirty = true;
        }
    }

    public static @Nullable BlockEntityFactoryControllerSC findControllerContaining(Level level, BlockPos pos) {
        if (level.isClientSide) return null;
        for (var c : LOADED) {
            if (c.level != level || c.isRemoved() || !c.formed) continue;
            int side = c.plantKind.footprintSide();
            BlockPos o = c.boxOrigin;
            if (pos.getX() >= o.getX() && pos.getX() < o.getX() + side
                    && pos.getY() >= o.getY() && pos.getY() < o.getY() + c.formedHeight
                    && pos.getZ() >= o.getZ() && pos.getZ() < o.getZ() + side) {
                return c;
            }
        }
        return null;
    }

    private void bind(int height, List<HatchBlockEntity> hs, List<SocketBlockEntity> ss,
                      List<InteriorStation> ms, int radiators, boolean disposal) {
        boolean formedChanged = formed != (height > 0);
        boolean changed = formedChanged || !hatches.equals(hs) || !sockets.equals(ss);
        boolean sync = changed || formedHeight != height || !stations.equals(ms)
                || radiatorCount != radiators || hasDisposalTank != disposal;
        if (changed) {
            hatches.forEach(h -> { if (!h.isRemoved() && Objects.equals(h.getControllerPos(), worldPosition)) h.bind(null); });
            sockets.forEach(s -> { if (!s.isRemoved() && Objects.equals(s.getControllerPos(), worldPosition)) s.bind(null); });
        }
        formed = height > 0; formedHeight = height; radiatorCount = radiators; hasDisposalTank = disposal;
        stations = List.copyOf(ms); hatches = List.copyOf(hs); sockets = List.copyOf(ss);
        // Always refresh installed station counts immediately (so Build/Chain tabs show real counts even when OFF!)
        Arrays.fill(stageCount, 0);
        Arrays.fill(kindCount, 0);
        Arrays.fill(elecKindCount, 0);
        Arrays.fill(eAdvKindCount, 0);
        int hotNeed = 0;
        for (var st : stations) {
            int sIdx = FactoryProcessEngineSC.stageFor(plantKind, st.type());
            if (sIdx >= 0 && sIdx < STAGES) stageCount[sIdx]++;
            int kIdx = advKindFor(st.type());
            if (kIdx >= 0 && kIdx < ADV_KINDS) kindCount[kIdx]++;
            int eIdx = elecKindFor(st.type());
            if (eIdx >= 0 && eIdx < ELEC_KINDS) elecKindCount[eIdx]++;
            int eaIdx = eAdvKindFor(st.type());
            if (eaIdx >= 0 && eaIdx < EADV_KINDS) eAdvKindCount[eaIdx]++;
            if ((st.type() == MachineType.STEPPER || st.type() == MachineType.STEPPER_EV
                    || st.type() == MachineType.ION_IMPLANTER) && st.heatSinks() == 0) {
                hotNeed += 2;
            }
        }
        elecNeedRadiators = hotNeed;
        if (changed && formed) {
            hatches.forEach(h -> { h.bind(worldPosition); if (formedChanged) h.forceInvalidate(); });
            sockets.forEach(s -> { s.bind(worldPosition); if (formedChanged) s.forceInvalidate(); });
        }
        if (sync && !isRemoved()) markDirtyAndSync();
    }

    private static int upgrades(@Nullable BlockEntityEnergyBase m, String name) {
        if (m == null) return 0;
        for (UpgradeType t : UpgradeType.values()) if (t.name().equals(name)) return m.upgradeCount(t);
        return 0;
    }

    private static BlockPos minCorner(BlockPos worldPos, Direction right, Direction in, int lat, int side) {
        BlockPos a = worldPos.relative(right, -lat).below(1);
        BlockPos b = worldPos.relative(right, side - 1 - lat).below(1).relative(in, side - 1);
        return new BlockPos(
                Math.min(a.getX(), b.getX()),
                a.getY(),
                Math.min(a.getZ(), b.getZ())
        );
    }

    public void scanStructure(ServerLevel lvl) {
        scanDirty = false;
        Direction out = getBlockState().getValue(BlockFactoryPartSC.FACING);
        Direction in = out.getOpposite(), right = out.getClockWise();
        int side = plantKind.footprintSide();

        int bestMatches = -1;
        int bestHeight = plantKind.minHeight();
        BlockPos bestOrigin = minCorner(worldPosition, right, in, side / 2, side);
        int bestBadCode = BAD_WALL;
        List<BlockPos> bestBadList = List.of();
        boolean anyLoaded = false;

        int fastH = (formed && formedHeight >= 3 && formedHeight <= plantKind.maxHeight()) ? formedHeight : -1;
        int fastLat = (fastH > 0 && formedLat >= 1 && formedLat < side - 1) ? formedLat : -1;
        int totalPairs = (plantKind.maxHeight() - 2) * Math.max(0, side - 2);
        int[] candH = new int[totalPairs + 1];
        int[] candLat = new int[totalPairs + 1];
        int candCount = 0;
        if (fastH > 0 && fastLat > 0) {
            candH[candCount] = fastH;
            candLat[candCount++] = fastLat;
        }
        for (int height = plantKind.maxHeight(); height >= 3; height--) {
            for (int lat = 1; lat < side - 1; lat++) {
                if (height == fastH && lat == fastLat) continue;
                candH[candCount] = height;
                candLat[candCount++] = lat;
            }
        }

        for (int ci = 0; ci < candCount; ci++) {
            int height = candH[ci];
            int lat = candLat[ci]; {
                BlockPos minC = minCorner(worldPosition, right, in, lat, side);
                BlockPos maxC = minC.offset(side - 1, height - 1, side - 1);
                if (!lvl.hasChunksAt(minC, maxC)) {
                    if (formed && ci == 0) {
                        scanDirty = true;
                        return;
                    }
                    continue;
                }
                anyLoaded = true;
                List<HatchBlockEntity> hs = new ArrayList<>();
                List<SocketBlockEntity> ss = new ArrayList<>();
                List<InteriorStation> ms = new ArrayList<>();
                List<BlockPos> bad = new ArrayList<>();
                int firstBadCode = BAD_NONE;
                int matches = 0;
                int radiators = 0;
                boolean disposal = false;

                for (int x = -lat; x < side - lat; x++) {
                    for (int y = -1; y <= height - 2; y++) {
                        for (int z = 0; z < side; z++) {
                            BlockPos p = worldPosition.relative(right, x).above(y).relative(in, z);
                            BlockState st = lvl.getBlockState(p);
                            boolean shell = x == -lat || x == side - 1 - lat || y == -1 || y == height - 2 || z == 0 || z == side - 1;
                            if (shell) {
                                if (!(st.getBlock() instanceof BlockFactoryPartSC b) || b.getPlantKind() != plantKind) {
                                    if (firstBadCode == BAD_NONE) firstBadCode = BAD_WALL;
                                    if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                    continue;
                                }
                                PlantPartKind part = b.getPartKind();
                                if ((part == PlantPartKind.CONTROLLER) != p.equals(worldPosition)) {
                                    if (firstBadCode == BAD_NONE) firstBadCode = BAD_DUPLICATE_CTRL;
                                    if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                    continue;
                                }
                                if (part == PlantPartKind.RADIATOR) radiators++;
                                if (part.isHatch()) {
                                    if (!(lvl.getBlockEntity(p) instanceof HatchBlockEntity h)) {
                                        if (firstBadCode == BAD_NONE) firstBadCode = BAD_PART_OWNED;
                                        if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                        continue;
                                    }
                                    var owner = h.resolveController();
                                    if (owner != null && owner != this) {
                                        if (firstBadCode == BAD_NONE) firstBadCode = BAD_PART_OWNED;
                                        if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                        continue;
                                    }
                                    hs.add(h);
                                } else if (part == PlantPartKind.SOCKET) {
                                    if (!(lvl.getBlockEntity(p) instanceof SocketBlockEntity s)) {
                                        if (firstBadCode == BAD_NONE) firstBadCode = BAD_PART_OWNED;
                                        if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                        continue;
                                    }
                                    var owner = s.resolveController();
                                    if (owner != null && owner != this) {
                                        if (firstBadCode == BAD_NONE) firstBadCode = BAD_PART_OWNED;
                                        if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                        continue;
                                    }
                                    ss.add(s);
                                }
                                matches++;
                            } else if (!st.isAir()) {
                                if (st.getBlock() instanceof BlockDisposalTankSC) {
                                    disposal = true;
                                    matches++;
                                    continue;
                                }
                                MachineType mType = st.getBlock() instanceof BlockMachineSC b ? b.getMachineType()
                                        : st.getBlock() instanceof BlockCrusherSC ? MachineType.CRUSHER : null;
                                if (mType == null || !plantKind.allowedInteriorMachines().contains(mType)) {
                                    if (firstBadCode == BAD_NONE) firstBadCode = BAD_INTERIOR;
                                    if (bad.size() < MAX_BAD_POSITIONS) bad.add(p.immutable());
                                    continue;
                                }
                                var m = lvl.getBlockEntity(p) instanceof BlockEntityEnergyBase machine ? machine : null;
                                ms.add(new InteriorStation(p.immutable(), mType, upgrades(m, "OVERCLOCKER"),
                                        upgrades(m, "QUALITY"), upgrades(m, "HEAT_SINK")));
                                matches++;
                            }
                        }
                    }
                }

                if (bad.isEmpty()) {
                    boxOrigin = minCorner(worldPosition, right, in, lat, side);
                    formedLat = lat;
                    expectedHeight = height;
                    badReasonCode = BAD_NONE;
                    badSummary = "";
                    badPositions = List.of();
                    bind(height, hs, ss, ms, radiators, disposal);
                    if (pendingReloadEnergy >= 0L) {
                        energyStored = Math.clamp(pendingReloadEnergy, 0L, getMaxEnergyStored());
                        pendingReloadEnergy = -1L;
                    }
                    return;
                }

                if (matches > bestMatches) {
                    bestMatches = matches;
                    bestHeight = height;
                    bestOrigin = minCorner(worldPosition, right, in, lat, side);
                    bestBadCode = firstBadCode;
                    bestBadList = List.copyOf(bad);
                }
            }
        }

        if (!anyLoaded && formed) {
            // Do not disband a formed factory merely because neighbor chunks haven't finished loading yet
            scanDirty = true;
            return;
        }
        boxOrigin = bestOrigin;
        expectedHeight = bestHeight;
        badReasonCode = anyLoaded ? bestBadCode : BAD_UNLOADED;
        badPositions = anyLoaded ? bestBadList : List.of();
        badSummary = switch (badReasonCode) {
            case BAD_WALL -> "Не хватает блоков корпуса: " + badPositions.size();
            case BAD_DUPLICATE_CTRL -> "Лишний контроллер в стене";
            case BAD_INTERIOR -> "Чужой блок внутри цеха";
            case BAD_PART_OWNED -> "Люк/розетка заняты другим заводом";
            case BAD_UNLOADED -> "Чанки конструкции не загружены";
            default -> "Структура не собрана";
        };
        bind(0, List.of(), List.of(), List.of(), 0, false);
    }

    private static void transfer(IItemHandler src, IItemHandler dst) {
        for (int i = 0; i < src.getSlots(); i++) {
            ItemStack s = src.extractItem(i, 64, true);
            if (s.isEmpty()) continue;
            int n = s.getCount() - ItemHandlerHelper.insertItemStacked(dst, s, true).getCount();
            if (n <= 0) continue;
            ItemStack rest = ItemHandlerHelper.insertItemStacked(dst, src.extractItem(i, n, false), false);
            if (!rest.isEmpty()) src.insertItem(i, rest, false);
            return;
        }
    }

    private void automate(ServerLevel lvl, boolean pull, boolean push) {
        for (var h : hatches) for (Direction d : Direction.values()) {
            BlockPos p = h.getBlockPos(), q = p.relative(d);
            if (h.isRemoved() || !lvl.hasChunkAt(q) || lvl.getBlockState(q).getBlock() instanceof BlockFactoryPartSC) continue;
            var a = lvl.getCapability(Capabilities.ItemHandler.BLOCK, p, d);
            var b = lvl.getCapability(Capabilities.ItemHandler.BLOCK, q, d.getOpposite());
            if (a != null && b != null && a != b) { if (pull) transfer(b, a); if (push) transfer(a, b); }
            var f = lvl.getCapability(Capabilities.FluidHandler.BLOCK, p, d);
            var g = lvl.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite());
            if (f != null && g != null && f != g) {
                if (pull) FluidUtil.tryFluidTransfer(f, g, 1000, true);
                if (push) FluidUtil.tryFluidTransfer(g, f, 1000, true);
            }
        }
    }

    private void dischargeBattery() {
        ItemStack stack = batteryInventory.getStackInSlot(0);
        if (stack.isEmpty()) return;
        var cap = stack.getCapability(SCCapabilities.EU_ITEM);
        if (cap == null) return;
        long space = getMaxEnergyStored() - energyStored;
        if (space <= 0L) return;
        long rate = Math.min(space, inputTier().getVoltage() * 4L);
        long pulled = cap.discharge(stack, rate, inputTier(), false);
        if (pulled > 0L) {
            addEnergyInternal(pulled);
            setChanged();
        }
    }

    public void sortInventory() {
        sortRange(0, IN_SLOTS);
        sortRange(IN_SLOTS, IN_SLOTS + OUT_SLOTS);
        markDirtyAndSync();
    }

    private void sortRange(int from, int to) {
        List<ItemStack> merged = new ArrayList<>();
        for (int i = from; i < to; i++) {
            ItemStack st = itemInventory.getStackInSlot(i);
            if (st.isEmpty()) continue;
            ItemStack copy = st.copy();
            for (ItemStack existing : merged) {
                if (ItemStack.isSameItemSameComponents(existing, copy) && existing.getCount() < existing.getMaxStackSize()) {
                    int move = Math.min(copy.getCount(), existing.getMaxStackSize() - existing.getCount());
                    existing.grow(move);
                    copy.shrink(move);
                    if (copy.isEmpty()) break;
                }
            }
            if (!copy.isEmpty()) merged.add(copy);
            itemInventory.setStackInSlot(i, ItemStack.EMPTY);
        }
        merged.sort(Comparator.comparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString()));
        for (int i = 0; i < merged.size() && from + i < to; i++) {
            itemInventory.setStackInSlot(from + i, merged.get(i));
        }
    }

    public int unloadOutputs(ServerLevel lvl) {
        if (!formed) return 0;
        int movedTotal = 0;
        for (var h : hatches) {
            if (h.isRemoved() || h.getMode() == HatchBlockEntity.MODE_IN) continue;
            if (((BlockFactoryPartSC) h.getBlockState().getBlock()).getPartKind() != PlantPartKind.ITEM_HATCH) continue;
            for (Direction d : Direction.values()) {
                BlockPos q = h.getBlockPos().relative(d);
                if (!lvl.hasChunkAt(q) || lvl.getBlockState(q).getBlock() instanceof BlockFactoryPartSC) continue;
                IItemHandler dst = lvl.getCapability(Capabilities.ItemHandler.BLOCK, q, d.getOpposite());
                if (dst == null) continue;
                for (int i = IN_SLOTS; i < IN_SLOTS + OUT_SLOTS; i++) {
                    ItemStack st = itemInventory.getStackInSlot(i);
                    if (st.isEmpty()) continue;
                    ItemStack rem = ItemHandlerHelper.insertItemStacked(dst, st.copy(), false);
                    int moved = st.getCount() - rem.getCount();
                    if (moved > 0) {
                        itemInventory.setStackInSlot(i, rem);
                        movedTotal += moved;
                    }
                }
            }
        }
        if (movedTotal > 0) markDirtyAndSync();
        return movedTotal;
    }

    public boolean setHatchMode(int hatchIndex, int mode) {
        if (hatchIndex < 0 || hatchIndex >= hatches.size()) return false;
        HatchBlockEntity h = hatches.get(hatchIndex);
        if (h.isRemoved()) return false;
        h.setMode(mode);
        markDirtyAndSync();
        return true;
    }

    public boolean cycleHatchFluidPin(int hatchIndex) {
        return cycleHatchFluidPin(hatchIndex, false);
    }

    public boolean cycleHatchFluidPin(int hatchIndex, boolean reverse) {
        if (hatchIndex < 0 || hatchIndex >= hatches.size()) return false;
        HatchBlockEntity h = hatches.get(hatchIndex);
        if (h.isRemoved()) return false;
        if (((BlockFactoryPartSC) h.getBlockState().getBlock()).getPartKind() != PlantPartKind.FLUID_HATCH) {
            return false;
        }
        ResourceLocation cur = h.getPinnedFluid();
        String[] pool = plantKind == PlantKind.CHEMISTRY_ADV ? CHEM_ADV_TANK_FLUIDS : CHEM_TANK_FLUIDS;
        int total = pool.length + 1; // 0 = null ("Все, что примут"), 1..pool.length = pool[i-1]
        int idx = 0;
        if (cur != null) {
            for (int i = 0; i < pool.length; i++) {
                if (cur.toString().equals(pool[i])) { idx = i + 1; break; }
            }
        }
        int nextIdx = (idx + (reverse ? total - 1 : 1)) % total;
        ResourceLocation next = nextIdx == 0 ? null : ResourceLocation.tryParse(pool[nextIdx - 1]);
        h.setPinnedFluid(next);
        markDirtyAndSync();
        return true;
    }

    public String describeHatchWall(HatchBlockEntity h) {
        BlockPos p = h.getBlockPos();
        int side = plantKind.footprintSide();
        if (p.getY() == boxOrigin.getY()) return "Низ";
        if (p.getY() == boxOrigin.getY() + Math.max(formedHeight, expectedHeight) - 1) return "Верх";
        if (p.getZ() == boxOrigin.getZ()) return "Сев";
        if (p.getZ() == boxOrigin.getZ() + side - 1) return "Юг";
        if (p.getX() == boxOrigin.getX()) return "Зап";
        if (p.getX() == boxOrigin.getX() + side - 1) return "Вост";
        return "Стена";
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BlockEntityFactoryControllerSC be) {
        if (!(level instanceof ServerLevel lvl)) return;
        if (!be.isRemoved()) LOADED.add(be);
        long time = lvl.getGameTime();
        if (be.scanDirty || time % 200 == 0) be.scanStructure(lvl);
        while (!be.recentOps.isEmpty() && time - be.recentOps.peekFirst() > 1200L) {
            be.recentOps.removeFirst();
        }
        be.perMinute = be.recentOps.size();
        for (int l = 0; l < ADV_LINES; l++) {
            var q = be.recentLineOps[l];
            while (!q.isEmpty() && time - q.peekFirst() > 1200L) q.removeFirst();
            be.lineRates[l] = q.size();
        }
        while (!be.recentElecDies.isEmpty() && time - be.recentElecDies.peekFirst() > 1200L) {
            be.recentElecDies.removeFirst();
        }
        be.elecRate = be.recentElecDies.size();
        for (int l = 0; l < EADV_LINES; l++) {
            var q = be.recentEAdvOps[l];
            while (!q.isEmpty() && time - q.peekFirst() > 1200L) q.removeFirst();
            be.eAdvRates[l] = q.size();
        }
        be.lastEuPerTick = 0L;
        be.lowEnergy = false;
        be.outFullFlag = false;
        be.waterMissingFlag = false;

        int look = 0;
        if (!be.formed) {
            be.statusCode = STATUS_UNFORMED;
            be.clearRunningTelemetry();
            be.euIncomeEstimate = 0;
            be.euNeedEstimate = 0;
        } else {
            long drainedTick = 0L;
            for (var s : be.sockets) {
                long space = be.getMaxEnergyStored() - be.energyStored;
                if (space <= 0) break;
                if (!s.isRemoved() && s.resolveController() == be) {
                    long d = s.drainForController(space);
                    be.addEnergyInternal(d);
                    drainedTick += d;
                }
            }
            be.recentIncomeAcc += drainedTick;
            be.recentIncomeTicks++;
            if (be.recentIncomeTicks >= 10) {
                be.euIncomeEstimate = (int) Math.min(Integer.MAX_VALUE, be.recentIncomeAcc / be.recentIncomeTicks);
                be.recentIncomeAcc = 0L;
                be.recentIncomeTicks = 0;
            }
            if (!be.isEffectivePowerOn()) {
                be.statusCode = STATUS_OFF;
                be.clearRunningTelemetry();
            } else {
                be.dischargeBattery();
                boolean pull = be.upgradeCount(UpgradeType.PULLER) > 0, push = be.upgradeCount(UpgradeType.EJECTOR) > 0;
                if (time % 8 == 0 && (pull || push)) be.automate(lvl, pull, push);
                if (be.plantKind == PlantKind.CHEMISTRY_ADV) {
                    be.chemAdvTickCounter++;
                    if (be.chemAdvTickCounter % 10 == 0) be.pushChemAdvFluids(lvl);
                    if (be.chemAdvTickCounter % 20 == 0) {
                        be.pourOffChemAdv();
                        be.tickChemAdvRateWindow(time);
                    }
                }
                boolean working = processTicker.tick(lvl, be);
                if (be.plantKind == PlantKind.ORES_ADV && be.hasDisposalTank && ++be.advTickCounter % 20 == 0) {
                    be.disposeAdvLye();
                }
                if (working) {
                    be.statusCode = STATUS_WORKING;
                    look = 1;
                } else if (be.lowEnergy || (be.energyStored == 0L && !be.stations.isEmpty())) {
                    be.statusCode = STATUS_NO_ENERGY;
                    look = 2;
                } else if (be.waterMissingFlag) {
                    be.statusCode = STATUS_NO_WATER;
                    look = 2;
                } else if (be.outFullFlag) {
                    be.statusCode = STATUS_OUT_FULL;
                    look = 2;
                } else {
                    be.statusCode = STATUS_IDLE;
                    look = be.stations.isEmpty() ? 2 : 1;
                }
            }
        }
        if (state.getValue(BlockFactoryPartSC.LOOK) != look && !be.isRemoved())
            lvl.setBlock(pos, state.setValue(BlockFactoryPartSC.LOOK, look), Block.UPDATE_CLIENTS);
        boolean wantLit = be.formed && look == 1;
        if ((be.plantKind == PlantKind.ORES || be.plantKind == PlantKind.ORES_ADV
                || be.plantKind == PlantKind.CHEMISTRY || be.plantKind == PlantKind.CHEMISTRY_ADV
                || be.plantKind == PlantKind.ELECTRONICS || be.plantKind == PlantKind.ELECTRONICS_ADV)
                && be.interiorLit != wantLit && !be.isRemoved()) {
            be.setInteriorLit(lvl, wantLit);
        }
        if (be.plantKind == PlantKind.ORES_ADV && (!be.formed || !be.isEffectivePowerOn())) {
            be.refreshOfflineAdvLineStates();
        }
        if (be.plantKind == PlantKind.CHEMISTRY && (!be.formed || !be.isEffectivePowerOn())) {
            be.refreshOfflineChemStates();
        }
        if (be.plantKind == PlantKind.CHEMISTRY_ADV && (!be.formed || !be.isEffectivePowerOn())) {
            be.refreshOfflineChemAdvStates();
        }
        if (be.plantKind == PlantKind.ELECTRONICS_ADV && (!be.formed || !be.isEffectivePowerOn())) {
            be.refreshOfflineEAdvLineStates();
        }
    }

    private void setInteriorLit(ServerLevel lvl, boolean lit) {
        interiorLit = lit;
        int side = plantKind.footprintSide();
        int h = Math.max(3, formedHeight > 0 ? formedHeight : expectedHeight);
        // Light the roof & middle-row shell blocks so the entire factory interior illuminates cleanly
        for (int y = 1; y < h; y++) {
            for (int x = 0; x < side; x++) {
                for (int z = 0; z < side; z++) {
                    if (y < h - 1 && x > 0 && x < side - 1 && z > 0 && z < side - 1) continue;
                    BlockPos p = boxOrigin.offset(x, y, z);
                    if (!lvl.hasChunkAt(p)) continue;
                    BlockState bs = lvl.getBlockState(p);
                    if (bs.getBlock() instanceof BlockFactoryPartSC
                            && bs.hasProperty(BlockFactoryPartSC.LIT)
                            && bs.getValue(BlockFactoryPartSC.LIT) != lit) {
                        lvl.setBlock(p, bs.setValue(BlockFactoryPartSC.LIT, lit), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    /** ORES_ADV with a Disposal Tank inside: the lye (NaOH) byproduct of brine electrolysis is destroyed automatically. */
    public void disposeAdvLye() {
        Fluid naoh = BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("siliconage", "naoh"));
        if (naoh != Fluids.EMPTY && getFluidAmount(naoh) > 0) {
            fluidBank.remove(naoh);
            markDirtyAndSync();
        }
    }

    private void clearRunningTelemetry() {
        Arrays.fill(stageRunning, false);
        Arrays.fill(stageProgress, 0);
        Arrays.fill(kindRunning, false);
        Arrays.fill(kindProgress, 0);
        Arrays.fill(elecNodeRunning, false);
        Arrays.fill(elecNodeProgress, 0);
        Arrays.fill(eAdvNodeRunning, false);
        Arrays.fill(eAdvNodeProgress, 0);
        slowStage = -1;
    }

    private void refreshOfflineAdvLineStates() {
        Arrays.fill(kindCount, 0);
        for (var st : stations) {
            int k = advKindFor(st.type());
            if (k >= 0 && k < ADV_KINDS) kindCount[k]++;
        }
        for (int l = 0; l < ADV_LINES; l++) {
            if (!isLineEnabled(l)) {
                lineStates[l] = L_OFF;
            } else if (isLineOrderDone(l)) {
                lineStates[l] = L_DONE;
            } else {
                int miss = advMissingKind(l);
                lineStates[l] = miss >= 0 ? (L_NO_MACHINE | (miss << 8)) : L_STOPPED;
            }
        }
    }

    public static int advKindFor(MachineType type) {
        return switch (type) {
            case CRUSHER -> K_CRUSHER;
            case ORE_WASHER -> K_WASHER;
            case CENTRIFUGE -> K_CENTRIFUGE;
            case ELECTRIC_FURNACE, INDUCTION_FURNACE -> K_FURNACE;
            case KILN -> K_KILN;
            case CHLOR_ALKALI_ELECTROLYZER -> K_CELL;
            case CHEM_REACTOR -> K_REACTOR;
            case BLAST_FURNACE -> K_BLAST;
            default -> -1;
        };
    }

    public int advMissingKind(int line) {
        int[] needs = switch (line) {
            case LINE_ORES -> new int[]{K_CRUSHER};
            case LINE_MAGNESIUM -> new int[]{K_CRUSHER, K_KILN, K_CELL};
            case LINE_ALUMINIUM -> new int[]{K_CRUSHER, K_CENTRIFUGE, K_CELL};
            case LINE_STEEL -> new int[]{K_CRUSHER, K_BLAST};
            case LINE_TITANIUM -> new int[]{K_CRUSHER, K_CENTRIFUGE, K_CELL, K_REACTOR, K_BLAST};
            default -> new int[0];
        };
        for (int k : needs) {
            if (kindCount[k] == 0) return k;
        }
        return -1;
    }

    public boolean isLineOrderDone(int line) {
        return line >= 0 && line < ADV_LINES && lineOrders[line] > 0 && lineMade[line] >= lineOrders[line];
    }

    public boolean isAdvLineAsked(int line) {
        return line >= 0 && line < ADV_LINES && isLineEnabled(line) && !isLineOrderDone(line);
    }

    public boolean isAdvLineActive(int line) {
        if (line < 0 || line >= ADV_LINES) return false;
        if (advMissingKind(line) >= 0) return false;
        if (isAdvLineAsked(line)) return true;
        return line == LINE_MAGNESIUM && isAdvLineActive(LINE_TITANIUM);
    }

    public void changeLineOrder(int line, int delta) {
        if (line < 0 || line >= ADV_LINES || delta == 0) return;
        int cur = lineOrders[line];
        int next = Math.clamp((long) cur + delta, 0, 9999);
        lineOrders[line] = next;
        if (next == 0) {
            lineMade[line] = 0;
        } else if (lineMade[line] > next) {
            lineMade[line] = next;
        }
        markDirtyAndSync();
    }

    public void recordLineMade(int line, int count) {
        if (line < 0 || line >= ADV_LINES || count <= 0) return;
        if (lineOrders[line] > 0) {
            lineMade[line] = Math.min(lineOrders[line], lineMade[line] + count);
        }
        if (level instanceof ServerLevel sl) {
            long now = sl.getGameTime();
            var q = recentLineOps[line];
            for (int i = 0; i < Math.min(count, 16); i++) q.addLast(now);
        }
        setChanged();
    }

    public void updateAdvTelemetry(int[] kCounts, int[] kProg, int[] kQueue, boolean[] kRun,
                                   int[] lStates, int needEu) {
        for (int i = 0; i < ADV_KINDS; i++) {
            kindCount[i] = kCounts[i];
            kindProgress[i] = Math.clamp(kProg[i], 0, 100);
            kindQueue[i] = Math.max(0, kQueue[i]);
            kindRunning[i] = kRun[i];
        }
        for (int l = 0; l < ADV_LINES; l++) {
            lineStates[l] = lStates[l];
        }
        euNeedEstimate = Math.max(0, needEu);
    }

    public int getLineOrder(int l) { return l >= 0 && l < ADV_LINES ? lineOrders[l] : 0; }
    public int getLineMade(int l) { return l >= 0 && l < ADV_LINES ? lineMade[l] : 0; }
    public int getLineState(int l) { return l >= 0 && l < ADV_LINES ? lineStates[l] : L_OFF; }
    public int getLineRate(int l) { return l >= 0 && l < ADV_LINES ? lineRates[l] : 0; }
    public int getKindCount(int k) { return k >= 0 && k < ADV_KINDS ? kindCount[k] : 0; }
    public int getKindProgress(int k) { return k >= 0 && k < ADV_KINDS ? kindProgress[k] : 0; }
    public int getKindQueue(int k) { return k >= 0 && k < ADV_KINDS ? kindQueue[k] : 0; }
    public boolean isKindRunning(int k) { return k >= 0 && k < ADV_KINDS && kindRunning[k]; }
    public int getEuNeedEstimate() { return euNeedEstimate; }
    public int getEuIncomeEstimate() { return euIncomeEstimate; }

    private void refreshOfflineChemStates() {
        for (int l = 0; l < CHEM_LINES; l++) {
            if (!isLineEnabled(l)) {
                chemStates[l] = C_OFF;
            } else if (getChemLineFluidMb(l) >= chemTargets[l] * 1000) {
                chemStates[l] = C_FULL;
            } else {
                chemStates[l] = C_STOPPED;
            }
        }
    }

    public int getChemLineFluidMb(int line) {
        if (line < 0 || line >= CHEM_LINES) return 0;
        Fluid f = BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("siliconage", CHEM_LINE_FLUIDS[line]));
        return f == Fluids.EMPTY ? 0 : getFluidAmount(f);
    }

    public int getChemTargetBuckets(int line) {
        return line >= 0 && line < CHEM_LINES ? chemTargets[line] : 0;
    }

    public void changeChemTarget(int line, int deltaBuckets) {
        if (line < 0 || line >= CHEM_LINES || deltaBuckets == 0) return;
        int maxBuckets = Math.max(1, getTankCapacityMb() / 1000);
        chemTargets[line] = Math.clamp(chemTargets[line] + deltaBuckets, 0, maxBuckets);
        markDirtyAndSync();
    }

    public int getChemLineState(int line) {
        return line >= 0 && line < CHEM_LINES ? chemStates[line] : C_OFF;
    }

    public int getChemSpillMask() { return chemSpillMask; }
    public boolean isChemSpillEnabled(int idx) {
        return idx >= 0 && idx < CHEM_SPILL_COUNT && (chemSpillMask & (1 << idx)) != 0;
    }
    public void toggleChemSpill(int idx) {
        if (idx >= 0 && idx < CHEM_SPILL_COUNT) {
            chemSpillMask ^= 1 << idx;
            markDirtyAndSync();
        }
    }

    public void updateChemTelemetry(int[] states, int needEu) {
        for (int i = 0; i < CHEM_LINES; i++) chemStates[i] = states[i];
        euNeedEstimate = Math.max(0, needEu);
    }

    // CHEMISTRY_ADV 22-line, 23-tank EV chemical complex helpers
    public static int chemAdvFluidIndex(Fluid f) {
        if (f == null || f == Fluids.EMPTY) return -1;
        ResourceLocation key = BuiltInRegistries.FLUID.getKey(f);
        String s = key.toString();
        for (int i = 0; i < CHEM_ADV_FLUIDS; i++) {
            if (CHEM_ADV_TANK_FLUIDS[i].equals(s)) return i;
        }
        return -1;
    }

    public static Fluid chemAdvFluid(int idx) {
        if (idx < 0 || idx >= CHEM_ADV_FLUIDS) return Fluids.EMPTY;
        ResourceLocation id = ResourceLocation.tryParse(CHEM_ADV_TANK_FLUIDS[idx]);
        return id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(id);
    }

    public int getChemAdvFluidMb(int fluidIdx) {
        Fluid f = chemAdvFluid(fluidIdx);
        return f == Fluids.EMPTY ? 0 : getFluidAmount(f);
    }

    public int getChemAdvTargetBuckets(int line) {
        int maxB = Math.max(1, getTankCapacityMb() / 1000);
        return line >= 0 && line < CHEM_ADV_LINES ? Math.min(chemAdvTargets[line], maxB) : 16;
    }

    public void changeChemAdvTarget(int line, int deltaBuckets) {
        if (line < 0 || line >= CHEM_ADV_LINES || deltaBuckets == 0) return;
        int maxB = Math.max(1, getTankCapacityMb() / 1000);
        chemAdvTargets[line] = Math.clamp(chemAdvTargets[line] + deltaBuckets, 1, maxB);
        markDirtyAndSync();
    }

    public int getChemAdvMode(int line) {
        return line >= 0 && line < CHEM_ADV_LINES ? chemAdvModes[line] : CA_MODE_GIVE;
    }

    public void setChemAdvMode(int line, int mode) {
        if (line < 0 || line >= CHEM_ADV_LINES) return;
        chemAdvModes[line] = Math.clamp(mode, 0, CA_MODES - 1);
        markDirtyAndSync();
    }

    public void cycleChemAdvMode(int line) {
        if (line < 0 || line >= CHEM_ADV_LINES) return;
        chemAdvModes[line] = (chemAdvModes[line] + 1) % CA_MODES;
        markDirtyAndSync();
    }

    public int getChemAdvLineState(int line) {
        return line >= 0 && line < CHEM_ADV_LINES ? chemAdvStates[line] : C_OFF;
    }

    public int getChemAdvLineRate(int line) {
        return line >= 0 && line < CHEM_ADV_LINES ? chemAdvRates[line] : 0;
    }

    public int getChemAdvCatalyst() { return chemAdvCatalyst; }
    public void setChemAdvCatalyst(int runs) { chemAdvCatalyst = Math.max(0, runs); setChanged(); }

    public boolean isChemAdvSpilling(int fluidIdx) {
        return fluidIdx > 0 && fluidIdx < CHEM_ADV_FLUIDS
                && hasDisposalTank && chemAdvModes[fluidIdx - 1] == CA_MODE_SPILL;
    }

    public boolean chemAdvGives(int fluidIdx) {
        return fluidIdx > 0 && fluidIdx < CHEM_ADV_FLUIDS && chemAdvModes[fluidIdx - 1] != CA_MODE_OWN;
    }

    public int getChemAdvReserveMb(int fluidIdx) {
        return fluidIdx >= 0 && fluidIdx < CHEM_ADV_FLUIDS ? chemAdvReserve[fluidIdx] : 0;
    }

    public int getChemAdvSpareMb(int fluidIdx) {
        if (!chemAdvGives(fluidIdx)) return 0;
        return Math.max(0, getChemAdvFluidMb(fluidIdx) - chemAdvReserve[fluidIdx]);
    }

    public void recordChemAdvProduced(int fluidIdx, int mb) {
        if (fluidIdx > 0 && fluidIdx < CHEM_ADV_FLUIDS && mb > 0) {
            chemAdvRateBuckets[fluidIdx - 1] += mb;
        }
    }

    private void tickChemAdvRateWindow(long time) {
        if (chemAdvRateWindowTick == 0L) {
            chemAdvRateWindowTick = time;
            return;
        }
        long elapsed = time - chemAdvRateWindowTick;
        if (elapsed >= 60L) {
            for (int l = 0; l < CHEM_ADV_LINES; l++) {
                int instantPerMin = (int) ((long) chemAdvRateBuckets[l] * 1200L / Math.max(1L, elapsed));
                chemAdvRates[l] = (chemAdvRates[l] * 3 + instantPerMin) / 4;
                if (instantPerMin == 0 && chemAdvRates[l] < 10) chemAdvRates[l] = 0;
                chemAdvRateBuckets[l] = 0;
            }
            chemAdvRateWindowTick = time;
        }
    }

    public void updateChemAdvTelemetry(int[] states, int[] reserve, int needEu) {
        for (int i = 0; i < CHEM_ADV_LINES; i++) chemAdvStates[i] = states[i];
        for (int i = 0; i < CHEM_ADV_FLUIDS; i++) chemAdvReserve[i] = reserve[i];
        euNeedEstimate = Math.max(0, needEu);
    }

    private void refreshOfflineChemAdvStates() {
        for (int l = 0; l < CHEM_ADV_LINES; l++) {
            if (!isLineEnabled(l)) {
                chemAdvStates[l] = C_OFF;
            } else if (getChemAdvFluidMb(l + 1) >= getChemAdvTargetBuckets(l) * 1000) {
                chemAdvStates[l] = C_FULL;
            } else {
                chemAdvStates[l] = C_STOPPED;
            }
        }
    }

    private void pourOffChemAdv() {
        if (!hasDisposalTank) return;
        boolean changed = false;
        for (int f = 1; f < CHEM_ADV_FLUIDS; f++) {
            if (chemAdvModes[f - 1] != CA_MODE_SPILL) continue;
            int keep = Math.max(getChemAdvTargetBuckets(f - 1) * 1000, chemAdvReserve[f]);
            int cur = getChemAdvFluidMb(f);
            if (cur > keep) {
                drainFluid(chemAdvFluid(f), cur - keep, false);
                changed = true;
            }
        }
        if (changed) setChanged();
    }

    private void pushChemAdvFluids(ServerLevel lvl) {
        final int givePerStep = 1000;
        for (HatchBlockEntity h : hatches) {
            if (h.isRemoved() || h.getMode() == 1) continue;
            if (((BlockFactoryPartSC) h.getBlockState().getBlock()).getPartKind() != PlantPartKind.FLUID_HATCH) continue;
            ResourceLocation pin = h.getPinnedFluid();
            int pinnedIdx = -1;
            if (pin != null) {
                String ps = pin.toString();
                for (int f = 1; f < CHEM_ADV_FLUIDS; f++) {
                    if (CHEM_ADV_TANK_FLUIDS[f].equals(ps)) { pinnedIdx = f; break; }
                }
            }
            for (Direction dir : Direction.values()) {
                BlockPos np = h.getBlockPos().relative(dir);
                if (isInsideBox(np)) continue;
                var nbe = lvl.getBlockEntity(np);
                if (nbe == null) continue;
                if (nbe instanceof HatchBlockEntity otherH && otherH.resolveController() == this) continue;
                IFluidHandler target = lvl.getCapability(Capabilities.FluidHandler.BLOCK, np, dir.getOpposite());
                if (target == null) continue;
                boolean smartAny = nbe instanceof HatchBlockEntity
                        || nbe instanceof BlockEntityMachineSC;
                int fStart = pinnedIdx > 0 ? pinnedIdx : 1;
                int fEnd = pinnedIdx > 0 ? pinnedIdx : CHEM_ADV_FLUIDS - 1;
                for (int f = fStart; f <= fEnd; f++) {
                    int spare = getChemAdvSpareMb(f);
                    if (spare <= 0) continue;
                    Fluid fl = chemAdvFluid(f);
                    if (fl == Fluids.EMPTY) continue;
                    if (pinnedIdx < 0 && !smartAny && !targetHoldsFluid(target, fl)) continue;
                    int offer = Math.min(givePerStep, spare);
                    int accepted = target.fill(new FluidStack(fl, offer), IFluidHandler.FluidAction.EXECUTE);
                    if (accepted > 0) {
                        drainFluid(fl, Math.min(offer, accepted), false);
                    }
                }
            }
        }
    }

    private static boolean targetHoldsFluid(IFluidHandler target, Fluid fl) {
        int tanks = target.getTanks();
        for (int i = 0; i < tanks; i++) {
            FluidStack st = target.getFluidInTank(i);
            if (!st.isEmpty() && st.getFluid() == fl) return true;
        }
        return false;
    }

    private boolean isInsideBox(BlockPos p) {
        if (!formed) return false;
        int side = plantKind.footprintSide();
        int h = Math.max(3, formedHeight);
        return p.getX() >= boxOrigin.getX() && p.getX() < boxOrigin.getX() + side
                && p.getY() >= boxOrigin.getY() && p.getY() < boxOrigin.getY() + h
                && p.getZ() >= boxOrigin.getZ() && p.getZ() < boxOrigin.getZ() + side;
    }

    public static int elecKindFor(MachineType type) {
        return switch (type) {
            case WIRE_SAW -> E_SAW;
            case OXIDATION_FURNACE -> E_OXIDE;
            case PHOTORESIST_COATER -> E_COAT;
            case STEPPER, STEPPER_EV -> E_STEP;
            case ETCHING_BATH -> E_ETCH;
            case ION_IMPLANTER -> E_IMPLANT;
            case SPUTTERER -> E_SPUTTER;
            case DICING_SAW -> E_DICE;
            default -> -1;
        };
    }

    public void changeElecOrder(int delta) {
        if (delta == 0) return;
        int next = Math.clamp((long) elecOrder + delta, 0, 9984);
        elecOrder = next;
        if (next == 0) elecMade = 0;
        else if (elecMade > next) elecMade = next;
        markDirtyAndSync();
    }

    public boolean isElecOrderDone() {
        return elecOrder > 0 && elecMade >= elecOrder;
    }

    public void recordElecMade(int dies) {
        if (dies <= 0) return;
        if (elecOrder > 0) elecMade = Math.min(elecOrder, elecMade + dies);
        if (level instanceof ServerLevel sl) {
            long now = sl.getGameTime();
            for (int i = 0; i < Math.min(dies, 32); i++) recentElecDies.addLast(now);
        }
        setChanged();
    }

    public void recordElecLost(int wafers) {
        if (wafers > 0) {
            elecLost = Math.min(999_999, elecLost + wafers);
            setChanged();
        }
    }

    public void updateElecTelemetry(int[] nProg, int[] nQueue, boolean[] nRun,
                                    int needRad, int hotMask, int dopant, int ingotsLeft) {
        for (int i = 0; i < ELEC_NODES; i++) {
            elecNodeProgress[i] = Math.clamp(nProg[i], 0, 100);
            elecNodeQueue[i] = Math.max(0, nQueue[i]);
            elecNodeRunning[i] = nRun[i];
        }
        elecNeedRadiators = Math.max(0, needRad);
        elecHotMask = hotMask;
        elecDopant = dopant;
        elecIngotsLeft = Math.max(0, ingotsLeft);
    }

    public int getElecOrder() { return elecOrder; }
    public int getElecMade() { return elecMade; }
    public int getElecLost() { return elecLost; }
    public int getElecRate() { return elecRate; }
    public int getElecNeedRadiators() { return elecNeedRadiators; }
    public int getElecHotMask() { return elecHotMask; }
    public int getElecDopant() { return elecDopant; }
    public int getElecIngotsLeft() { return elecIngotsLeft; }
    public int getElecKindCount(int k) { return k >= 0 && k < ELEC_KINDS ? elecKindCount[k] : 0; }
    public int getElecNodeCount(int n) {
        return n >= 0 && n < ELEC_NODES ? elecKindCount[ELEC_NODE_KIND[n]] : 0;
    }
    public int getElecNodeProgress(int n) { return n >= 0 && n < ELEC_NODES ? elecNodeProgress[n] : 0; }
    public int getElecNodeQueue(int n) { return n >= 0 && n < ELEC_NODES ? elecNodeQueue[n] : 0; }
    public boolean isElecNodeRunning(int n) { return n >= 0 && n < ELEC_NODES && elecNodeRunning[n]; }

    // ELECTRONICS_ADV 6-line, 13-kind, 20-node helpers
    public static int eAdvKindFor(MachineType type) {
        int base = elecKindFor(type);
        if (base >= 0) return base;
        return switch (type) {
            case ROLLING_MACHINE -> E_ROLL;
            case CHEM_REACTOR -> E_REACT;
            case PACKAGER -> E_PACK;
            case KILN -> E_KILN;
            case EUV_LITHOGRAPH -> E_EUV;
            default -> -1;
        };
    }

    public int eAdvMissingKind(int line) {
        int[] needs = switch (line) {
            case EADV_DIES -> new int[]{E_SAW, E_OXIDE, E_COAT, E_STEP, E_ETCH, E_IMPLANT, E_SPUTTER, E_DICE};
            case EADV_TRANSISTOR, EADV_MEMORY, EADV_CONTROLLER -> new int[]{
                    E_SAW, E_OXIDE, E_COAT, E_STEP, E_ETCH, E_IMPLANT, E_SPUTTER, E_DICE, E_ROLL, E_REACT, E_PACK};
            case EADV_HFO2 -> new int[]{E_SAW, E_OXIDE, E_COAT, E_STEP, E_ETCH, E_IMPLANT, E_SPUTTER, E_DICE};
            case EADV_PROCESSOR -> new int[]{E_ROLL, E_KILN, E_PACK};
            default -> new int[0];
        };
        for (int k : needs) {
            if (eAdvKindCount[k] == 0) return k;
        }
        return -1;
    }

    private void refreshOfflineEAdvLineStates() {
        for (int l = 0; l < EADV_LINES; l++) {
            if (!isLineEnabled(l)) {
                eAdvStates[l] = L_OFF;
            } else if (isEAdvLineOrderDone(l)) {
                eAdvStates[l] = L_DONE;
            } else {
                int miss = eAdvMissingKind(l);
                eAdvStates[l] = miss >= 0 ? (L_NO_MACHINE | (miss << 8)) : L_STOPPED;
            }
        }
    }

    public boolean isEAdvLineOrderDone(int line) {
        return line >= 0 && line < EADV_LINES && eAdvOrders[line] > 0 && eAdvMade[line] >= eAdvOrders[line];
    }

    public boolean isEAdvLineAsked(int line) {
        return line >= 0 && line < EADV_LINES && isLineEnabled(line) && !isEAdvLineOrderDone(line);
    }

    public void changeEAdvOrder(int line, int delta) {
        if (line < 0 || line >= EADV_LINES || delta == 0) return;
        int next = Math.clamp((long) eAdvOrders[line] + delta, 0, 9984);
        eAdvOrders[line] = next;
        if (next == 0) eAdvMade[line] = 0;
        else if (eAdvMade[line] > next) eAdvMade[line] = next;
        markDirtyAndSync();
    }

    public void recordEAdvMade(int line, int count) {
        if (line < 0 || line >= EADV_LINES || count <= 0) return;
        if (eAdvOrders[line] > 0) {
            eAdvMade[line] = Math.min(eAdvOrders[line], eAdvMade[line] + count);
        }
        if (level instanceof ServerLevel sl) {
            long now = sl.getGameTime();
            var q = recentEAdvOps[line];
            for (int i = 0; i < Math.min(count, 32); i++) q.addLast(now);
        }
        setChanged();
    }

    public void updateEAdvTelemetry(int[] nProg, int[] nQueue, boolean[] nRun, int[] lStates,
                                    int needEu, int needRad, int hotMask, int dopant, int ingotsLeft,
                                    int stockDies, int stockCompound, int stockFrames) {
        for (int i = 0; i < EADV_NODES; i++) {
            eAdvNodeProgress[i] = Math.clamp(nProg[i], 0, 100);
            eAdvNodeQueue[i] = Math.max(0, nQueue[i]);
            eAdvNodeRunning[i] = nRun[i];
        }
        for (int l = 0; l < EADV_LINES; l++) {
            eAdvStates[l] = lStates[l];
        }
        euNeedEstimate = Math.max(0, needEu);
        elecNeedRadiators = Math.max(0, needRad);
        elecHotMask = hotMask;
        elecDopant = dopant;
        elecIngotsLeft = Math.max(0, ingotsLeft);
        eAdvStockDies = Math.max(0, stockDies);
        eAdvStockCompound = Math.max(0, stockCompound);
        eAdvStockFrames = Math.max(0, stockFrames);
    }

    public int getEAdvLineOrder(int l) { return l >= 0 && l < EADV_LINES ? eAdvOrders[l] : 0; }
    public int getEAdvLineMade(int l) { return l >= 0 && l < EADV_LINES ? eAdvMade[l] : 0; }
    public int getEAdvLineState(int l) { return l >= 0 && l < EADV_LINES ? eAdvStates[l] : L_OFF; }
    public int getEAdvLineRate(int l) { return l >= 0 && l < EADV_LINES ? eAdvRates[l] : 0; }
    public int getEAdvKindCount(int k) { return k >= 0 && k < EADV_KINDS ? eAdvKindCount[k] : 0; }
    public int getEAdvNodeCount(int n) {
        return n >= 0 && n < EADV_NODES ? eAdvKindCount[EADV_NODE_KIND[n]] : 0;
    }
    public int getEAdvNodeProgress(int n) { return n >= 0 && n < EADV_NODES ? eAdvNodeProgress[n] : 0; }
    public int getEAdvNodeQueue(int n) { return n >= 0 && n < EADV_NODES ? eAdvNodeQueue[n] : 0; }
    public boolean isEAdvNodeRunning(int n) { return n >= 0 && n < EADV_NODES && eAdvNodeRunning[n]; }
    public int getEAdvStockDies() { return eAdvStockDies; }
    public int getEAdvStockCompound() { return eAdvStockCompound; }
    public int getEAdvStockFrames() { return eAdvStockFrames; }

    public void updateStageTelemetry(int[] counts, int[] progress, int[] queue, boolean[] running,
                                     ItemStack[] samples, int slow) {
        for (int i = 0; i < STAGES; i++) {
            stageCount[i] = counts[i];
            stageProgress[i] = Math.clamp(progress[i], 0, 100);
            stageQueue[i] = Math.max(0, queue[i]);
            stageRunning[i] = running[i];
        }
        for (int i = 0; i < conveyorSamples.length; i++) {
            conveyorSamples[i] = i < samples.length && samples[i] != null ? samples[i].copy() : ItemStack.EMPTY;
        }
        slowStage = slow;
    }

    public void markWaterMissing() { waterMissingFlag = true; }
    public void markOutputFull() { outFullFlag = true; }

    public boolean insertOutputStacks(List<ItemStack> stacks, boolean simulate) {
        ItemStackHandler tmp = new ItemStackHandler(OUT_SLOTS);
        for (int i = 0; i < OUT_SLOTS; i++) tmp.setStackInSlot(i, itemInventory.getStackInSlot(i + 12).copy());
        for (var s : stacks) if (!ItemHandlerHelper.insertItemStacked(tmp, s.copy(), false).isEmpty()) {
            outFullFlag = true;
            return false;
        }
        if (!simulate) for (int i = 0; i < OUT_SLOTS; i++) itemInventory.setStackInSlot(i + 12, tmp.getStackInSlot(i));
        return true;
    }

    public PlantKind getPlantKind() { return plantKind; }
    public ItemStackHandler getItemInventory() { return itemInventory; }
    public ItemStackHandler getBatteryInventory() { return batteryInventory; }
    public List<InteriorStation> getStations() { return stations; }
    public List<HatchBlockEntity> getHatches() { return hatches; }
    public int getRadiatorCount() { return radiatorCount; }
    public boolean hasDisposalTank() { return hasDisposalTank; }
    public boolean isFormed() { return formed; }
    public int getFormedHeight() { return formedHeight; }
    public int getExpectedHeight() { return formed ? formedHeight : expectedHeight; }
    public BlockPos getBoxOrigin() { return boxOrigin; }
    public int getBadReasonCode() { return badReasonCode; }
    public String getBadSummary() { return badSummary; }
    public List<BlockPos> getBadPositions() { return badPositions; }
    public int getBoundHatchCount() { return hatches.size(); }
    public int getBoundSocketCount() { return sockets.size(); }
    public int getLastStage() { return lastStage; }
    public void setLastStage(int v) { lastStage = Math.clamp(v, 0, 3); markDirtyAndSync(); }
    public boolean isLineEnabled(int i) { return i >= 0 && i < 24 && (lineMask & (1 << i)) != 0; }
    public int getLineMask() { return lineMask; }
    public void toggleLine(int i) { if (i >= 0 && i < 24) { lineMask ^= 1 << i; markDirtyAndSync(); } }
    public long getProcessedCount() { return processedCount; }
    public long getLastEuPerTick() { return lastEuPerTick; }
    public int getStatusCode() { return statusCode; }
    public int getSlowStage() { return slowStage; }
    public int getPerMinute() { return perMinute; }
    public int getStageCount(int s) { return s >= 0 && s < STAGES ? stageCount[s] : 0; }
    public int getStageProgress(int s) { return s >= 0 && s < STAGES ? stageProgress[s] : 0; }
    public int getStageQueue(int s) { return s >= 0 && s < STAGES ? stageQueue[s] : 0; }
    public boolean isStageRunning(int s) { return s >= 0 && s < STAGES && stageRunning[s]; }
    public ItemStack getConveyorSample(int i) { return i >= 0 && i < conveyorSamples.length ? conveyorSamples[i] : ItemStack.EMPTY; }

    public void addProcessed(long n) {
        if (n > 0) {
            processedCount += Math.min(n, Long.MAX_VALUE - processedCount);
            if (level instanceof ServerLevel sl) {
                long now = sl.getGameTime();
                for (long i = 0; i < Math.min(n, 16); i++) recentOps.addLast(now);
            }
            setChanged();
        }
    }

    public boolean spendEnergy(long n) {
        if (n < 0 || n > energyStored) { lowEnergy = true; return false; }
        consumeEnergyInternal(n);
        lastEuPerTick += n;
        return true;
    }

    public void dropLooseWorkingInventory(Level lvl, BlockPos pos) {
        if (!lvl.isClientSide) {
            if (lvl instanceof ServerLevel sl) {
                processFlushHook.accept(sl, this);
            }
            processRuntimeState = null;
            for (int i = 0; i < TOTAL_SLOTS; i++) {
                Block.popResource(lvl, pos, itemInventory.getStackInSlot(i));
                itemInventory.setStackInSlot(i, ItemStack.EMPTY);
            }
            if (!batteryInventory.getStackInSlot(0).isEmpty()) {
                Block.popResource(lvl, pos, batteryInventory.getStackInSlot(0));
                batteryInventory.setStackInSlot(0, ItemStack.EMPTY);
            }
            ListTag work = getPersistentData().getList("scPlantWork", Tag.TAG_COMPOUND);
            for (int i = 0; i < work.size(); i++)
                ItemStack.parse(lvl.registryAccess(), work.getCompound(i)).ifPresent(s -> Block.popResource(lvl, pos, s));
            getPersistentData().remove("scPlantWork");
            CompoundTag jobs = getPersistentData().getCompound("scPlantJobs");
            for (String key : jobs.getAllKeys()) {
                ListTag inputs = jobs.getCompound(key).getList("inAll", Tag.TAG_COMPOUND);
                for (int i = 0; i < inputs.size(); i++) {
                    ItemStack.parse(lvl.registryAccess(), inputs.getCompound(i)).ifPresent(s -> Block.popResource(lvl, pos, s));
                }
            }
            getPersistentData().remove("scPlantJobs");
        }
    }

    @Override protected void writeSavedExtra(CompoundTag t) {
        t.putInt("LastStage", lastStage); t.putInt("LineMask", lineMask); t.putLong("Processed", processedCount);
        if (plantKind == PlantKind.ORES_ADV) {
            t.putIntArray("LineOrders", lineOrders.clone());
            t.putIntArray("LineMade", lineMade.clone());
        } else if (plantKind == PlantKind.CHEMISTRY) {
            t.putIntArray("ChemTargets", chemTargets.clone());
            t.putInt("ChemSpill", chemSpillMask);
        } else if (plantKind == PlantKind.CHEMISTRY_ADV) {
            t.putIntArray("ChemAdvTargets", chemAdvTargets.clone());
            t.putIntArray("ChemAdvModes", chemAdvModes.clone());
            t.putInt("ChemAdvCatalyst", chemAdvCatalyst);
        } else if (plantKind == PlantKind.ELECTRONICS) {
            t.putInt("ElecOrder", elecOrder);
            t.putInt("ElecMade", elecMade);
            t.putInt("ElecLost", elecLost);
        } else if (plantKind == PlantKind.ELECTRONICS_ADV) {
            t.putIntArray("EAdvOrders", eAdvOrders.clone());
            t.putIntArray("EAdvMade", eAdvMade.clone());
            t.putInt("ElecLost", elecLost);
        }
        CompoundTag bank = new CompoundTag();
        fluidBank.forEach((f, n) -> bank.putInt(BuiltInRegistries.FLUID.getKey(f).toString(), n));
        t.put("FluidBank", bank);
    }

    @Override protected void readSavedExtra(CompoundTag t) {
        lastStage = t.contains("LastStage") ? Math.clamp(t.getInt("LastStage"), 0, 3) : 3;
        lineMask = t.contains("LineMask") ? t.getInt("LineMask") & 0x3FFFFF
                : (plantKind == PlantKind.ORES_ADV ? 0b10111
                : (plantKind == PlantKind.CHEMISTRY ? 0b0111111
                : (plantKind == PlantKind.CHEMISTRY_ADV ? ((1 << CHEM_ADV_LINES) - 1)
                : (plantKind == PlantKind.ELECTRONICS_ADV ? 0b001111 : 0xFFFF))));
        processedCount = Math.max(0, t.getLong("Processed")); fluidBank.clear();
        if (t.contains("LineOrders")) {
            int[] arr = t.getIntArray("LineOrders");
            for (int i = 0; i < Math.min(ADV_LINES, arr.length); i++) lineOrders[i] = Math.max(0, arr[i]);
        }
        if (t.contains("LineMade")) {
            int[] arr = t.getIntArray("LineMade");
            for (int i = 0; i < Math.min(ADV_LINES, arr.length); i++) lineMade[i] = Math.max(0, arr[i]);
        }
        if (t.contains("ChemTargets")) {
            int[] arr = t.getIntArray("ChemTargets");
            for (int i = 0; i < Math.min(CHEM_LINES, arr.length); i++) chemTargets[i] = Math.max(0, arr[i]);
        }
        chemSpillMask = t.getInt("ChemSpill") & 0x1F;
        if (t.contains("ChemAdvTargets")) {
            int[] arr = t.getIntArray("ChemAdvTargets");
            for (int i = 0; i < Math.min(CHEM_ADV_LINES, arr.length); i++) chemAdvTargets[i] = Math.max(1, arr[i]);
        }
        if (t.contains("ChemAdvModes")) {
            int[] arr = t.getIntArray("ChemAdvModes");
            for (int i = 0; i < Math.min(CHEM_ADV_LINES, arr.length); i++) {
                chemAdvModes[i] = Math.clamp(arr[i], 0, CA_MODES - 1);
            }
        }
        chemAdvCatalyst = Math.max(0, t.getInt("ChemAdvCatalyst"));
        elecOrder = Math.max(0, t.getInt("ElecOrder"));
        elecMade = Math.max(0, t.getInt("ElecMade"));
        elecLost = Math.max(0, t.getInt("ElecLost"));
        if (t.contains("EAdvOrders")) {
            int[] arr = t.getIntArray("EAdvOrders");
            for (int i = 0; i < Math.min(EADV_LINES, arr.length); i++) eAdvOrders[i] = Math.max(0, arr[i]);
        }
        if (t.contains("EAdvMade")) {
            int[] arr = t.getIntArray("EAdvMade");
            for (int i = 0; i < Math.min(EADV_LINES, arr.length); i++) eAdvMade[i] = Math.max(0, arr[i]);
        }
        CompoundTag bank = t.getCompound("FluidBank");
        for (String key : bank.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id == null || fluidBank.size() >= 24) continue;
            Fluid f = BuiltInRegistries.FLUID.get(id);
            if (f != Fluids.EMPTY && bank.getInt(key) > 0) fluidBank.put(f, bank.getInt(key));
        }
    }

    @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        if (level instanceof ServerLevel sl) {
            processFlushHook.accept(sl, this);
        }
        super.saveAdditional(t, r);
        t.putLong("SavedRawEnergy", energyStored);
        writeSavedExtra(t);
        t.putBoolean("Formed", formed);
        t.putInt("FormedHeight", formedHeight);
        t.putLong("BoxOrigin", boxOrigin.asLong());
        t.put("FactoryItems", itemInventory.serializeNBT(r));
        t.put("FactoryBattery", batteryInventory.serializeNBT(r));
    }

    @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        boolean prevFormed = formed;
        super.loadAdditional(t, r);
        pendingReloadEnergy = t.contains("SavedRawEnergy") ? Math.max(0L, t.getLong("SavedRawEnergy")) : -1L;
        processRuntimeState = null;
        readSavedExtra(t);
        formed = t.getBoolean("Formed");
        formedHeight = t.contains("FormedHeight") ? Math.max(0, t.getInt("FormedHeight")) : 0;
        if (t.contains("BoxOrigin")) {
            boxOrigin = BlockPos.of(t.getLong("BoxOrigin"));
        }
        CompoundTag items = t.getCompound("FactoryItems").copy(); items.putInt("Size", TOTAL_SLOTS);
        itemInventory.deserializeNBT(r, items);
        if (t.contains("FactoryBattery")) {
            CompoundTag bat = t.getCompound("FactoryBattery").copy(); bat.putInt("Size", 1);
            batteryInventory.deserializeNBT(r, bat);
        }
        scanDirty = true;
        if (level != null && level.isClientSide && formed != prevFormed && formedHeight >= 3) {
            int side = plantKind.footprintSide();
            for (int dx = 0; dx < side; dx++) {
                for (int dy = 0; dy < formedHeight; dy++) {
                    for (int dz = 0; dz < side; dz++) {
                        boolean shell = dx == 0 || dx == side - 1 || dy == 0 || dy == formedHeight - 1 || dz == 0 || dz == side - 1;
                        if (!shell) continue;
                        BlockPos p = boxOrigin.offset(dx, dy, dz);
                        if (level.getBlockEntity(p) instanceof HatchBlockEntity
                                || level.getBlockEntity(p) instanceof SocketBlockEntity) {
                            level.invalidateCapabilities(p);
                        }
                    }
                }
            }
        }
    }
}
