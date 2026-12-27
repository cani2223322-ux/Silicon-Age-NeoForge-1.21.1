package com.sc.blockentity;

import com.sc.SiliconAgeMod;
import com.sc.item.ItemToolSC;
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
import com.sc.machine.UpgradeType;
import com.sc.recipe.CrusherRecipe;
import com.sc.recipe.MachineRecipe;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.fluids.FluidStack;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class FactoryProcessEngineSC {
    private static final String WORK = "scPlantWork";
    private static final String JOBS = "scPlantJobs";
    private static final String CAT = "scChemCat", SEQ = "scPlantSeq";
    private static final String LEGACY_PROG = "scPlantProg", LEGACY_JOB = "scPlantJob", LEGACY_CURSOR = "scPlantCursor";
    private static final int BUFFER_LIMIT = 128;
    private static final int ELEC_MAX_WAFERS_IN_FLIGHT = 32;

    // Cache recipes grouped by MachineType per RecipeManager to avoid re-sorting/scanning 2,000+ recipes 20 times/sec
    private static volatile RecipeManager cachedManager;
    private static volatile List<RecipeHolder<MachineRecipe>> cachedMachineRecipes = List.of();
    private static volatile Map<MachineType, List<RecipeHolder<MachineRecipe>>> cachedByMachine = Map.of();
    private static volatile List<RecipeHolder<CrusherRecipe>> cachedCrusherRecipes = List.of();

    private static void clearRecipeCache() {
        cachedManager = null;
        cachedMachineRecipes = List.of();
        cachedByMachine = Map.of();
        cachedCrusherRecipes = List.of();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent ev) {
        clearRecipeCache();
        com.sc.energy.ExplosionLogic.clearLogs();
        com.sc.recipe.DynamicCrusherCompatSC.clearCache();
        BlockEntityWirelessSC.clearAllLoaded();
        MultiblockReactorsSC.invalidateWallCache();
        com.sc.manual.HandbookAndCommandsSC.resetUpdateProfiler();
    }

    @SubscribeEvent
    public static void onLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload ev) {
        if (ev.getLevel() instanceof net.minecraft.world.level.Level level && !level.isClientSide) {
            BlockEntityWirelessSC.clearForLevel(level);
            MultiblockReactorsSC.clearWallsForLevel(level);
        }
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent ev) {
        clearRecipeCache();
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent ev) {
        clearRecipeCache();
    }

    private static void ensureRecipeCache(RecipeManager rm) {
        if (cachedManager == rm) return;
        List<RecipeHolder<MachineRecipe>> all = rm.getAllRecipesFor(MachineRecipe.TYPE_INSTANCE)
                .stream()
                .sorted(Comparator.<RecipeHolder<MachineRecipe>>comparingInt(
                        r -> r.value().specificity()).reversed().thenComparing(r -> r.id().toString()))
                .toList();
        Map<MachineType, List<RecipeHolder<MachineRecipe>>> byMachine = new EnumMap<>(MachineType.class);
        for (var h : all) {
            byMachine.computeIfAbsent(h.value().machineType(), k -> new ArrayList<>()).add(h);
        }
        // 1.7.10 canon: Oxidation Furnace ALWAYS anneals (and HfO2-coats) downstream wafers BEFORE oxidizing raw wafers!
        List<RecipeHolder<MachineRecipe>> oxList = byMachine.get(MachineType.OXIDATION_FURNACE);
        if (oxList != null && oxList.size() > 1) {
            oxList.sort(Comparator.<RecipeHolder<MachineRecipe>>comparingInt(h -> oxidationRecipePriority(h.value()))
                    .reversed()
                    .thenComparingInt(h -> -h.value().specificity())
                    .thenComparing(h -> h.id().toString()));
        }
        Map<MachineType, List<RecipeHolder<MachineRecipe>>> frozen = new EnumMap<>(MachineType.class);
        byMachine.forEach((k, v) -> frozen.put(k, List.copyOf(v)));
        cachedMachineRecipes = all;
        cachedByMachine = frozen;
        cachedCrusherRecipes = rm.getAllRecipesFor(CrusherRecipe.TYPE_INSTANCE)
                .stream()
                .sorted(Comparator.<RecipeHolder<CrusherRecipe>>comparingInt(
                                r -> crusherRecipeSpecificity(r.value()))
                        .thenComparing(r -> r.id().toString()))
                .toList();
        cachedManager = rm;
    }

    /** Lower value = higher priority: explicit item recipes beat broad tag recipes (e.g. quartzite_ore over c:ores/quartz). */
    private static int crusherRecipeSpecificity(CrusherRecipe r) {
        Ingredient ing = r.ingredient();
        boolean hasTag = !ing.isCustom() && Arrays.stream(ing.getValues()).anyMatch(v -> v instanceof Ingredient.TagValue);
        int items = ing.getItems().length;
        return (hasTag ? 1000 : 0) + (items == 0 ? 500 : items);
    }

    private static int oxidationRecipePriority(MachineRecipe r) {
        for (var out : r.itemOutputs()) {
            String p = id(out);
            if (p.contains("hfo2")) return 30;
            if (p.contains("annealed")) return 20;
            if (p.contains("oxidized")) return 10;
        }
        return 0;
    }

    private FactoryProcessEngineSC() {}

    public static void installHook() {
        BlockEntityFactoryControllerSC.processTicker = FactoryProcessEngineSC::tickPlant;
        BlockEntityFactoryControllerSC.processFlushHook = FactoryProcessEngineSC::flushRuntimeState;
    }

    private static final class RuntimeState {
        final List<ItemStack> workBuffer = new ArrayList<>();
        final Map<Integer, ActiveJob> activeJobs = new TreeMap<>();
        boolean workDirty;
        boolean jobsDirty;
    }

    private static RuntimeState getOrLoadRuntime(ServerLevel level, BlockEntityFactoryControllerSC ctl) {
        if (ctl.processRuntimeState instanceof RuntimeState rs) {
            return rs;
        }
        RuntimeState rs = new RuntimeState();
        CompoundTag data = ctl.getPersistentData();
        ListTag list = data.getList(WORK, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ItemStack.parse(level.registryAccess(), list.getCompound(i)).ifPresent(rs.workBuffer::add);
        }
        if (data.contains(LEGACY_JOB) || data.contains(LEGACY_PROG) || data.contains(LEGACY_CURSOR)) {
            data.remove(LEGACY_JOB);
            data.remove(LEGACY_PROG);
            data.remove(LEGACY_CURSOR);
            rs.jobsDirty = true;
        }
        if (data.contains(JOBS, Tag.TAG_COMPOUND)) {
            CompoundTag jobsTag = data.getCompound(JOBS);
            for (String key : jobsTag.getAllKeys()) {
                int idx;
                try {
                    idx = Integer.parseInt(key);
                } catch (NumberFormatException ex) {
                    rs.jobsDirty = true;
                    continue;
                }
                ActiveJob job = ActiveJob.load(level, jobsTag.getCompound(key));
                if (job == null) {
                    rs.jobsDirty = true;
                    continue;
                }
                rs.activeJobs.put(idx, job);
            }
        }
        ctl.processRuntimeState = rs;
        return rs;
    }

    private static void flushRuntimeState(ServerLevel level, BlockEntityFactoryControllerSC ctl) {
        if (!(ctl.processRuntimeState instanceof RuntimeState rs)) return;
        CompoundTag data = ctl.getPersistentData();
        if (rs.workDirty) {
            ListTag work = new ListTag();
            for (ItemStack st : rs.workBuffer) {
                if (!st.isEmpty()) work.add(st.save(level.registryAccess()));
            }
            data.put(WORK, work);
            rs.workDirty = false;
        }
        if (rs.jobsDirty) {
            if (rs.activeJobs.isEmpty()) {
                data.remove(JOBS);
            } else {
                CompoundTag jobsTag = new CompoundTag();
                rs.activeJobs.forEach((idx, job) -> jobsTag.put(String.valueOf(idx), job.save(level)));
                data.put(JOBS, jobsTag);
            }
            rs.jobsDirty = false;
        }
    }

    private static boolean tickPlant(ServerLevel level, BlockEntityFactoryControllerSC ctl) {
        Engine eng = new Engine(ctl, level);
        if (ctl.getStations().isEmpty()) {
            eng.publishEmptyTelemetry();
            return false;
        }
        return eng.run();
    }

    public static int stageFor(PlantKind kind, MachineType type) {
        return switch (kind) {
            case ORES, ORES_ADV -> switch (type) {
                case CRUSHER -> 0;
                case ORE_WASHER -> 1;
                case CENTRIFUGE -> 2;
                default -> 3;
            };
            case CHEMISTRY, CHEMISTRY_ADV -> switch (type) {
                case AIR_SEPARATOR -> 0;
                case CHLOR_ALKALI_ELECTROLYZER -> 1;
                case CHEM_REACTOR -> 2;
                default -> 3;
            };
            case ELECTRONICS, ELECTRONICS_ADV -> switch (type) {
                case WIRE_SAW, ROLLING_MACHINE, KILN -> 0;
                case OXIDATION_FURNACE, PHOTORESIST_COATER, CHEM_REACTOR -> 1;
                case STEPPER, STEPPER_EV, EUV_LITHOGRAPH, ETCHING_BATH, ION_IMPLANTER -> 2;
                default -> 3;
            };
        };
    }

    private static int oreStage(MachineType type) {
        return switch (type) {
            case CRUSHER -> 0;
            case ORE_WASHER -> 1;
            case CENTRIFUGE -> 2;
            case ELECTRIC_FURNACE, INDUCTION_FURNACE -> 3;
            case KILN, CHLOR_ALKALI_ELECTROLYZER, CHEM_REACTOR, BLAST_FURNACE -> 3;
            default -> 0;
        };
    }

    private static int chainOrder(MachineType type) {
        return switch (type) {
            case CRUSHER -> 0;
            case ORE_WASHER, KILN -> 1;
            case CENTRIFUGE -> 2;
            case CHEM_REACTOR, CHLOR_ALKALI_ELECTROLYZER -> 3;
            case ELECTRIC_FURNACE, INDUCTION_FURNACE, BLAST_FURNACE -> 4;
            default -> 0;
        };
    }

    private static int dispatchPriority(PlantKind kind, MachineType type) {
        return switch (kind) {
            case ELECTRONICS, ELECTRONICS_ADV -> switch (type) {
                case PACKAGER -> 110;
                case EUV_LITHOGRAPH -> 105; // Takes metallized wafers for Processors before Dicing Saw
                case DICING_SAW -> 100;
                case SPUTTERER -> 90;
                case OXIDATION_FURNACE -> 80; // Runs HfO2 & Anneal before Oxidize
                case ION_IMPLANTER -> 70;
                case ETCHING_BATH -> 60;
                case STEPPER_EV, STEPPER -> 50;
                case PHOTORESIST_COATER -> 40;
                case CHEM_REACTOR -> 35;
                case ROLLING_MACHINE, KILN -> 25;
                case WIRE_SAW -> 10;
                default -> 5;
            };
            case ORES, ORES_ADV -> chainOrder(type) * 10;
            case CHEMISTRY, CHEMISTRY_ADV -> switch (type) {
                case REFINERY -> 40;
                case CHEM_REACTOR -> 30;
                case CHLOR_ALKALI_ELECTROLYZER -> 20;
                case AIR_SEPARATOR -> 10;
                default -> 5;
            };
        };
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    private static boolean hot(MachineType t) {
        return t == MachineType.STEPPER || t == MachineType.STEPPER_EV || t == MachineType.ION_IMPLANTER;
    }

    private record PendingFluid(Fluid fluid, int amount, boolean disposable, boolean chemSpillable) {}

    private static final class ActiveJob {
        final MachineType type;
        int progress;
        final int baseTicks;
        final long baseEu;
        int ticks;
        long eu;
        final int stage;
        final int advKind;
        final int advLine;
        final int chemLine;
        final int elecNode;
        final boolean defected;
        final ItemStack sampleInput;
        final List<ItemStack> consumedInputs;
        final List<ItemStack> outputs;
        final List<PendingFluid> fluidOutputs;

        ActiveJob(MachineType type, int progress, int baseTicks, long baseEu, int ticks, long eu, int stage,
                  int advKind, int advLine, int chemLine, int elecNode, boolean defected,
                  ItemStack sampleInput, List<ItemStack> consumedInputs,
                  List<ItemStack> outputs, List<PendingFluid> fluidOutputs) {
            this.type = type;
            this.progress = progress;
            this.baseTicks = Math.max(1, baseTicks);
            this.baseEu = Math.max(1L, baseEu);
            this.ticks = Math.max(1, ticks);
            this.eu = Math.max(1L, eu);
            this.stage = stage;
            this.advKind = advKind;
            this.advLine = advLine;
            this.chemLine = chemLine;
            this.elecNode = elecNode;
            this.defected = defected;
            this.sampleInput = sampleInput == null ? ItemStack.EMPTY : sampleInput;
            this.consumedInputs = consumedInputs;
            this.outputs = outputs;
            this.fluidOutputs = fluidOutputs;
        }

        CompoundTag save(ServerLevel level) {
            CompoundTag t = new CompoundTag();
            t.putString("mt", type.name());
            t.putInt("p", progress);
            t.putInt("bt", baseTicks);
            t.putLong("beu", baseEu);
            t.putInt("t", ticks);
            t.putLong("eu", eu);
            t.putInt("st", stage);
            t.putInt("ak", advKind);
            t.putInt("al", advLine);
            t.putInt("cl", chemLine);
            t.putInt("en", elecNode);
            if (defected) t.putBoolean("def", true);
            if (!sampleInput.isEmpty()) t.put("in", sampleInput.save(level.registryAccess()));
            if (!consumedInputs.isEmpty()) {
                ListTag inList = new ListTag();
                for (ItemStack s : consumedInputs) {
                    if (!s.isEmpty()) inList.add(s.save(level.registryAccess()));
                }
                t.put("inAll", inList);
            }
            if (!outputs.isEmpty()) {
                ListTag outList = new ListTag();
                for (ItemStack s : outputs) {
                    if (!s.isEmpty()) outList.add(s.save(level.registryAccess()));
                }
                t.put("out", outList);
            }
            if (!fluidOutputs.isEmpty()) {
                ListTag fList = new ListTag();
                for (PendingFluid pf : fluidOutputs) {
                    ResourceLocation fid = BuiltInRegistries.FLUID.getKey(pf.fluid);
                    if (pf.fluid == Fluids.EMPTY || pf.amount <= 0) continue;
                    CompoundTag ft = new CompoundTag();
                    ft.putString("id", fid.toString());
                    ft.putInt("amt", pf.amount);
                    if (pf.disposable) ft.putBoolean("disp", true);
                    if (pf.chemSpillable) ft.putBoolean("spill", true);
                    fList.add(ft);
                }
                t.put("fOut", fList);
            }
            return t;
        }

        static ActiveJob load(ServerLevel level, CompoundTag t) {
            MachineType mt;
            try {
                mt = MachineType.valueOf(t.getString("mt"));
            } catch (IllegalArgumentException ex) {
                return null;
            }
            ItemStack sample = t.contains("in", Tag.TAG_COMPOUND)
                    ? ItemStack.parse(level.registryAccess(), t.getCompound("in")).orElse(ItemStack.EMPTY)
                    : ItemStack.EMPTY;
            List<ItemStack> inAll = new ArrayList<>();
            ListTag inList = t.getList("inAll", Tag.TAG_COMPOUND);
            for (int i = 0; i < inList.size(); i++) {
                ItemStack.parse(level.registryAccess(), inList.getCompound(i)).ifPresent(inAll::add);
            }
            List<ItemStack> outs = new ArrayList<>();
            ListTag outList = t.getList("out", Tag.TAG_COMPOUND);
            for (int i = 0; i < outList.size(); i++) {
                ItemStack.parse(level.registryAccess(), outList.getCompound(i)).ifPresent(outs::add);
            }
            List<PendingFluid> fOuts = new ArrayList<>();
            ListTag fList = t.getList("fOut", Tag.TAG_COMPOUND);
            for (int i = 0; i < fList.size(); i++) {
                CompoundTag ft = fList.getCompound(i);
                ResourceLocation fid = ResourceLocation.tryParse(ft.getString("id"));
                if (fid == null) continue;
                Fluid f = BuiltInRegistries.FLUID.get(fid);
                int amt = ft.getInt("amt");
                if (f != Fluids.EMPTY && amt > 0) {
                    fOuts.add(new PendingFluid(f, amt, ft.getBoolean("disp"), ft.getBoolean("spill")));
                }
            }
            int loadedTicks = Math.max(1, t.getInt("t"));
            long loadedEu = Math.max(1L, t.getLong("eu"));
            int loadedBaseTicks = t.contains("bt") ? Math.max(1, t.getInt("bt")) : loadedTicks;
            long loadedBaseEu = t.contains("beu") ? Math.max(1L, t.getLong("beu")) : loadedEu;
            return new ActiveJob(
                    mt,
                    Math.max(0, t.getInt("p")),
                    loadedBaseTicks,
                    loadedBaseEu,
                    loadedTicks,
                    loadedEu,
                    t.getInt("st"),
                    t.getInt("ak"),
                    t.getInt("al"),
                    t.getInt("cl"),
                    t.getInt("en"),
                    t.getBoolean("def"),
                    sample,
                    inAll,
                    outs,
                    fOuts
            );
        }
    }

    private static final class Engine {
        final BlockEntityFactoryControllerSC ctl;
        final ServerLevel level;
        final PlantKind kind;
        final CompoundTag data;
        final boolean ores, oresAdv, electronics, chemBasic, chemAdv, elecBasic, elecAdv;
        final int invSlots = BlockEntityFactoryControllerSC.TOTAL_SLOTS;
        final RuntimeState runtime;
        final List<ItemStack> stock = new ArrayList<>();
        final List<RecipeHolder<MachineRecipe>> recipes;
        final List<RecipeHolder<CrusherRecipe>> crusherRecipes;
        final Set<MachineType> installed = EnumSet.noneOf(MachineType.class);
        final int[] stageCounts = new int[BlockEntityFactoryControllerSC.STAGES];
        final int[] kindCounts = new int[BlockEntityFactoryControllerSC.ADV_KINDS];
        final Map<Integer, ActiveJob> activeJobs;
        final Map<Fluid, Integer> pendingFluidGain = new LinkedHashMap<>();
        final Map<String, Integer> pendingItemCounts = new HashMap<>();
        final int heat;
        final int ctlOverclockers;
        boolean workDirty;
        boolean jobsDirty;

        Engine(BlockEntityFactoryControllerSC ctl, ServerLevel level) {
            this.ctl = ctl;
            this.level = level;
            this.runtime = getOrLoadRuntime(level, ctl);
            this.activeJobs = runtime.activeJobs;
            kind = ctl.getPlantKind();
            data = ctl.getPersistentData();
            ctlOverclockers = ctl.upgradeCount(UpgradeType.OVERCLOCKER);
            ores = kind == PlantKind.ORES || kind == PlantKind.ORES_ADV;
            oresAdv = kind == PlantKind.ORES_ADV;
            electronics = kind == PlantKind.ELECTRONICS || kind == PlantKind.ELECTRONICS_ADV;
            chemBasic = kind == PlantKind.CHEMISTRY;
            chemAdv = kind == PlantKind.CHEMISTRY_ADV;
            elecBasic = kind == PlantKind.ELECTRONICS;
            elecAdv = kind == PlantKind.ELECTRONICS_ADV;
            int h = 0;
            for (var s : ctl.getStations()) {
                if (!kind.allowedInteriorMachines().contains(s.type())) continue;
                int st = stageFor(kind, s.type());
                if (st >= 0 && st < stageCounts.length) stageCounts[st]++;
                int k = BlockEntityFactoryControllerSC.advKindFor(s.type());
                if (k >= 0 && k < kindCounts.length) kindCounts[k]++;
                if (kind == PlantKind.ORES && oreStage(s.type()) > ctl.getLastStage()) continue;
                if (oresAdv && oreStage(s.type()) > ctl.getLastStage()
                        && (s.type() == MachineType.ORE_WASHER || s.type() == MachineType.ELECTRIC_FURNACE
                        || s.type() == MachineType.INDUCTION_FURNACE)) {
                    continue;
                }
                installed.add(s.type());
                if (hot(s.type())) h++;
            }
            heat = h;
            if (electronics) {
                ctl.promoteSpareTools();
            }
            var inv = ctl.getItemInventory();
            for (int i = 0; i < invSlots; i++) {
                boolean take = i < 12
                        || (i >= 24 && i < BlockEntityFactoryControllerSC.REAGENT_START && electronics)
                        || (i >= BlockEntityFactoryControllerSC.REAGENT_START
                                && i < BlockEntityFactoryControllerSC.SPARE_TOOL_START && (oresAdv || chemAdv));
                stock.add(take ? inv.getStackInSlot(i).copy() : ItemStack.EMPTY);
            }
            stock.addAll(runtime.workBuffer);
            ensureRecipeCache(level.getRecipeManager());
            List<RecipeHolder<MachineRecipe>> matched = new ArrayList<>();
            for (MachineType mt : installed) {
                List<RecipeHolder<MachineRecipe>> bucket = cachedByMachine.get(mt);
                if (bucket != null) matched.addAll(bucket);
            }
            recipes = matched;
            crusherRecipes = installed.contains(MachineType.CRUSHER)
                    ? cachedCrusherRecipes : List.of();
        }

        private void loadActiveJobs() {
            var stations = ctl.getStations();
            Iterator<Map.Entry<Integer, ActiveJob>> it = activeJobs.entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                int idx = e.getKey();
                ActiveJob job = e.getValue();
                if (idx < 0 || idx >= stations.size()
                        || stations.get(idx).type() != job.type
                        || !installed.contains(job.type)) {
                    for (ItemStack refund : job.consumedInputs) {
                        addToWorkBuffer(refund);
                    }
                    it.remove();
                    jobsDirty = true;
                    continue;
                }
                trackPendingJob(job);
            }
        }

        private void trackPendingJob(ActiveJob job) {
            for (PendingFluid pf : job.fluidOutputs) {
                pendingFluidGain.merge(pf.fluid, pf.amount, Integer::sum);
            }
            for (ItemStack out : job.outputs) {
                if (!out.isEmpty()) {
                    pendingItemCounts.merge(id(out), out.getCount(), Integer::sum);
                }
            }
        }

        private void addToWorkBuffer(ItemStack stack) {
            if (stack.isEmpty()) return;
            ItemStack left = stack.copy();
            for (int i = invSlots; i < stock.size() && !left.isEmpty(); i++) {
                ItemStack dst = stock.get(i);
                if (dst.isEmpty() || !ItemStack.isSameItemSameComponents(dst, left)) continue;
                int move = Math.min(left.getCount(), dst.getMaxStackSize() - dst.getCount());
                if (move > 0) {
                    dst.grow(move);
                    left.shrink(move);
                }
            }
            if (!left.isEmpty()) stock.add(left);
            workDirty = true;
        }

        private int nonEmptyWorkStacks() {
            int n = 0;
            for (int i = invSlots; i < stock.size(); i++) {
                if (!stock.get(i).isEmpty()) n++;
            }
            return n;
        }

        private void syncInventorySlot(int slotIndex) {
            if (slotIndex < 0 || slotIndex >= invSlots) return;
            if (slotIndex < 12 || (slotIndex >= 24 && slotIndex < BlockEntityFactoryControllerSC.SPARE_TOOL_START)) {
                ctl.getItemInventory().setStackInSlot(slotIndex, stock.get(slotIndex).copy());
            }
        }

        private void refreshToolSlotsAfterPromote() {
            if (!electronics) return;
            ctl.promoteSpareTools();
            var inv = ctl.getItemInventory();
            for (int i = 24; i < BlockEntityFactoryControllerSC.REAGENT_START; i++) {
                stock.set(i, inv.getStackInSlot(i).copy());
            }
        }

        private void persistBuffers() {
            if (workDirty) {
                runtime.workBuffer.clear();
                ListTag work = new ListTag();
                for (int i = invSlots; i < stock.size(); i++) {
                    ItemStack st = stock.get(i);
                    if (!st.isEmpty()) {
                        runtime.workBuffer.add(st);
                        work.add(st.save(level.registryAccess()));
                    }
                }
                data.put(WORK, work);
                runtime.workDirty = false;
                ctl.setChanged();
            }
            if (jobsDirty) {
                runtime.jobsDirty = true;
                // Avoid NBT-serializing active jobs or calling setChanged() every tick; flush in saveAdditional
                if (level.getGameTime() % 20L == 0L || activeJobs.isEmpty()) {
                    ctl.setChanged();
                }
            }
        }

        boolean run() {
            var stations = ctl.getStations();
            loadActiveJobs();

            // 1. Dispatch idle stations in downstream-first priority order so downstream stages drain first
            List<Integer> idleIndices = new ArrayList<>();
            for (int i = 0; i < stations.size(); i++) {
                if (!activeJobs.containsKey(i) && installed.contains(stations.get(i).type())) {
                    idleIndices.add(i);
                }
            }
            idleIndices.sort(Comparator.<Integer>comparingInt(
                    idx -> dispatchPriority(kind, stations.get(idx).type())).reversed()
                    .thenComparingInt(idx -> idx));

            for (int idx : idleIndices) {
                var s = stations.get(idx);
                MachineType t = s.type();
                if (t == MachineType.ORE_WASHER && ctl.getFluidAmount(Fluids.WATER) < 1000) {
                    if (hasWasherWork()) ctl.markWaterMissing();
                    continue;
                }
                if (t == MachineType.CRUSHER && tryStartCrush(idx)) continue;
                if ((t == MachineType.ELECTRIC_FURNACE || t == MachineType.INDUCTION_FURNACE)
                        && tryStartSmelt(idx)) continue;
                tryStartMachineRecipe(idx, s);
            }

            // 2. Advance ALL active stations in parallel!
            int[] stProg = new int[4];
            boolean[] stRun = new boolean[4];
            ItemStack[] stSample = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
            int[] kProg = new int[BlockEntityFactoryControllerSC.ADV_KINDS];
            boolean[] kRun = new boolean[BlockEntityFactoryControllerSC.ADV_KINDS];
            int[] nProg = new int[BlockEntityFactoryControllerSC.EADV_NODES];
            boolean[] nRun = new boolean[BlockEntityFactoryControllerSC.EADV_NODES];
            int activeAdvMask = 0;
            int activeChemMask = 0;
            int activeEAdvMask = 0;
            long totalEuTick = 0L;
            long neededEuTick = 0L;
            boolean anyWorked = false;

            Iterator<Map.Entry<Integer, ActiveJob>> it = activeJobs.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                int idx = entry.getKey();
                ActiveJob job = entry.getValue();
                var s = stations.get(idx);
                int totalOc = UpgradeType.OVERCLOCKER.effectiveCount(s.overclockers() + ctlOverclockers);
                int wantTicks = UpgradeType.processingTicks(job.baseTicks, totalOc);
                long wantEu = BlockEntityFactoryControllerSC.effectiveStationEu(job.baseEu, totalOc, s.quality());
                if (wantTicks != job.ticks || wantEu != job.eu) {
                    if (wantTicks != job.ticks) {
                        job.progress = (int) Math.min(wantTicks,
                                (long) job.progress * wantTicks / Math.max(1, job.ticks));
                        job.ticks = wantTicks;
                    }
                    job.eu = wantEu;
                    jobsDirty = true;
                }

                boolean ranThisTick = false;
                if (job.progress < job.ticks) {
                    long euTick = job.eu;
                    neededEuTick += euTick;
                    if (ctl.spendEnergy(euTick)) {
                        job.progress++;
                        totalEuTick += euTick;
                        ranThisTick = true;
                        anyWorked = true;
                        jobsDirty = true;
                    }
                } else {
                    ranThisTick = true;
                }

                int pct = Math.clamp(job.ticks > 0 ? job.progress * 100 / job.ticks : 100, 0, 100);

                if (job.progress >= job.ticks) {
                    if (tryDeliverJob(job)) {
                        pct = 100;
                        ranThisTick = true;
                        anyWorked = true;
                        it.remove();
                        jobsDirty = true;
                    } else {
                        ranThisTick = false;
                    }
                }

                // Merge telemetry across all active stations
                if (job.stage >= 0 && job.stage < 4) {
                    if (pct >= stProg[job.stage]) stProg[job.stage] = pct;
                    if (ranThisTick) stRun[job.stage] = true;
                    if (stSample[job.stage].isEmpty() && !job.sampleInput.isEmpty()) {
                        stSample[job.stage] = job.sampleInput.copyWithCount(1);
                    }
                }
                if (job.advKind >= 0 && job.advKind < kProg.length) {
                    if (pct >= kProg[job.advKind]) kProg[job.advKind] = pct;
                    if (ranThisTick) kRun[job.advKind] = true;
                }
                if (ranThisTick && job.advLine >= 0 && job.advLine < BlockEntityFactoryControllerSC.ADV_LINES) {
                    activeAdvMask |= 1 << job.advLine;
                }
                if (ranThisTick && job.chemLine >= 0 && job.chemLine < (chemAdv ? BlockEntityFactoryControllerSC.CHEM_ADV_LINES : BlockEntityFactoryControllerSC.CHEM_LINES)) {
                    activeChemMask |= 1 << job.chemLine;
                }
                if (job.elecNode >= 0 && job.elecNode < nProg.length) {
                    if (pct >= nProg[job.elecNode]) nProg[job.elecNode] = pct;
                    if (ranThisTick) nRun[job.elecNode] = true;
                }
                if (elecAdv && ranThisTick) {
                    activeEAdvMask |= eAdvLineMaskForNode(job.elecNode);
                }
            }

            persistBuffers();
            publishTelemetry(stProg, stRun, stSample, kProg, kRun, activeAdvMask, activeChemMask,
                    nProg, nRun, activeEAdvMask, Math.max(totalEuTick, neededEuTick), anyWorked);
            return anyWorked;
        }

        private boolean tryDeliverJob(ActiveJob job) {
            List<ItemStack> toWork = new ArrayList<>();
            List<ItemStack> finalOut = new ArrayList<>();
            for (ItemStack o : job.outputs) {
                if (o.isEmpty()) continue;
                if (!job.defected && intermediate(o, job.type)) {
                    toWork.add(o.copy());
                } else {
                    finalOut.add(o.copy());
                }
            }

            if (!toWork.isEmpty() && nonEmptyWorkStacks() + toWork.size() > BUFFER_LIMIT) {
                return false;
            }

            Map<Fluid, Integer> fluidToFill = new LinkedHashMap<>();
            for (PendingFluid pf : job.fluidOutputs) {
                int room = Math.max(0, ctl.getTankCapacityMb() - ctl.getFluidAmount(pf.fluid));
                if (pf.amount <= room) {
                    fluidToFill.merge(pf.fluid, pf.amount, Integer::sum);
                } else {
                    boolean canSpill = (ctl.hasDisposalTank() && pf.disposable) || pf.chemSpillable;
                    if (!canSpill) return false;
                    if (room > 0) fluidToFill.merge(pf.fluid, room, Integer::sum);
                }
            }
            int newSpecies = 0;
            for (var e : fluidToFill.entrySet()) {
                if (e.getValue() > 0 && ctl.getFluidAmount(e.getKey()) <= 0) newSpecies++;
            }
            if (ctl.getDistinctFluidCount() + newSpecies > 24) return false;

            boolean spillPlates = chemBasic && ctl.isChemSpillEnabled(4);
            if (!finalOut.isEmpty() && !ctl.insertOutputStacks(finalOut, true)) {
                if (!spillPlates) {
                    ctl.markOutputFull();
                    return false;
                }
            }

            for (ItemStack w : toWork) addToWorkBuffer(w);
            fluidToFill.forEach((f, amt) -> {
                if (amt > 0) {
                    int filled = ctl.fillFluid(f, amt, false);
                    if (chemAdv && filled > 0) {
                        int fi = BlockEntityFactoryControllerSC.chemAdvFluidIndex(f);
                        if (fi > 0) ctl.recordChemAdvProduced(fi, filled);
                    }
                }
            });
            if (!finalOut.isEmpty() && !ctl.insertOutputStacks(finalOut, false) && spillPlates) {
                for (ItemStack o : finalOut) {
                    ctl.insertOutputStacks(List.of(o), false);
                }
            }

            if (oresAdv && job.advLine >= 0 && job.advLine < BlockEntityFactoryControllerSC.ADV_LINES) {
                int producedCount = 0;
                for (var o : finalOut) {
                    if (job.advLine == BlockEntityFactoryControllerSC.LINE_ORES
                            || classifyAdvItemLine(o) == job.advLine) {
                        producedCount += o.getCount();
                    }
                }
                if (producedCount > 0) {
                    ctl.recordLineMade(job.advLine, producedCount);
                } else if (job.type == MachineType.CRUSHER && job.advLine == BlockEntityFactoryControllerSC.LINE_ORES) {
                    ctl.recordLineMade(job.advLine, 1);
                }
            }
            if (elecBasic) {
                if (job.defected) {
                    ctl.recordElecLost(1);
                } else {
                    int dies = 0;
                    for (var o : finalOut) {
                        String p = id(o);
                        if (p.equals("silicon_material_die") || p.equals("die")) dies += o.getCount();
                    }
                    if (dies > 0) ctl.recordElecMade(dies);
                }
            } else if (elecAdv) {
                if (job.defected) {
                    ctl.recordElecLost(1);
                } else {
                    for (var o : finalOut) {
                        int el = eAdvLineOfProduct(o);
                        if (el >= 0) ctl.recordEAdvMade(el, o.getCount());
                    }
                }
            }
            if (chemAdv && job.type == MachineType.REFINERY) {
                for (ItemStack consumed : job.consumedInputs) {
                    String cp = id(consumed);
                    if (cp.equals("dust_platinum") || cp.equals("dust_palladium")) {
                        ctl.setChemAdvCatalyst(ctl.getChemAdvCatalyst()
                                + BlockEntityFactoryControllerSC.CA_CATALYST_RUNS - 1);
                        break;
                    }
                }
            }
            ctl.addProcessed(1L);
            ctl.setChanged();
            return true;
        }

        private RandomSource nextRandom(int index, String recipeId) {
            long seq = data.getLong(SEQ);
            data.putLong(SEQ, seq + 1);
            String key = index + "/" + recipeId;
            long seed = ctl.getBlockPos().asLong()
                    ^ (seq * 0x9E3779B97F4A7C15L)
                    ^ ((long) key.hashCode() << 32);
            seed = (seed ^ (seed >>> 30)) * 0xBF58476D1CE4E5B9L;
            seed = (seed ^ (seed >>> 27)) * 0x94D049BB133111EBL;
            seed ^= (seed >>> 31);
            return RandomSource.create(seed);
        }

        private boolean canFitFluidOutputs(Map<Fluid, Integer> cost, List<PendingFluid> fluidOutputs) {
            if (fluidOutputs.isEmpty()) return true;
            int distinctAfterCost = ctl.getDistinctFluidCount();
            for (var e : cost.entrySet()) {
                int cur = ctl.getFluidAmount(e.getKey());
                if (cur > 0 && e.getValue() >= cur && pendingFluidGain.getOrDefault(e.getKey(), 0) == 0) {
                    distinctAfterCost--;
                }
            }
            int newSpecies = 0;
            for (PendingFluid pf : fluidOutputs) {
                Fluid f = pf.fluid;
                int cur = ctl.getFluidAmount(f);
                int pend = pendingFluidGain.getOrDefault(f, 0);
                int room = ctl.getTankCapacityMb() - cur - pend + cost.getOrDefault(f, 0);
                if (pf.amount > room) {
                    boolean canSpill = (ctl.hasDisposalTank() && pf.disposable) || pf.chemSpillable;
                    if (!canSpill) return false;
                }
                if (cur - cost.getOrDefault(f, 0) + pend <= 0 && Math.min(pf.amount, Math.max(0, room)) > 0) {
                    newSpecies++;
                }
            }
            return distinctAfterCost + newSpecies <= 24;
        }

        private boolean canAcceptOutputsPreview(List<ItemStack> outputs, MachineType type, boolean defected) {
            List<ItemStack> finalOut = new ArrayList<>();
            int workAdd = 0;
            for (ItemStack o : outputs) {
                if (o.isEmpty()) continue;
                if (!defected && intermediate(o, type)) workAdd++;
                else finalOut.add(o);
            }
            if (workAdd > 0 && nonEmptyWorkStacks() + workAdd > BUFFER_LIMIT) return false;
            boolean spillPlates = chemBasic && ctl.isChemSpillEnabled(4);
            if (!finalOut.isEmpty() && !ctl.insertOutputStacks(finalOut, true)) {
                if (!spillPlates) {
                    ctl.markOutputFull();
                    return false;
                }
            }
            return true;
        }

        private boolean tryStartMachineRecipe(int index, BlockEntityFactoryControllerSC.InteriorStation station) {
            MachineType t = station.type();
            List<RecipeHolder<MachineRecipe>> baseList = cachedByMachine.get(t);
            if (baseList == null || baseList.isEmpty()) return false;
            if (elecBasic && t == MachineType.WIRE_SAW && !canCutMoreWafers()) return false;
            if (elecAdv && t == MachineType.WIRE_SAW && !canCutMoreWafersAdv()) return false;

            List<RecipeHolder<MachineRecipe>> list = baseList;
            if ((chemBasic || chemAdv) && baseList.size() > 1) {
                // Balance parallel chemistry machines across all active fluid lines: lowest stocked (+ pending) output fluid first!
                list = new ArrayList<>(baseList);
                list.sort(Comparator.comparingInt(h -> {
                    var rec = h.value();
                    if (chemAdv) {
                        int best = Math.min(chemAdvOutputPriority(rec.fluidOutputA()), chemAdvOutputPriority(rec.fluidOutputB()));
                        // Prefer fluid-only water splitting over dry_halite when both produce H2, preserving halite for Cl2/NaOH/BCl3
                        if (best < Integer.MAX_VALUE && t == MachineType.CHLOR_ALKALI_ELECTROLYZER
                                && !rec.itemInputs().isEmpty() && fluidPath(rec.fluidOutputA()).equals("hydrogen")) {
                            best += 25;
                        }
                        return best;
                    }
                    String fa = fluidPath(rec.fluidOutputA());
                    if (fa.isEmpty()) return Integer.MAX_VALUE;
                    int score = chemFluidWithPending(fa);
                    // Prefer water + NaOH splitting over dry_halite when both make H2, preserving halite for brine/BCl3
                    if (t == MachineType.CHLOR_ALKALI_ELECTROLYZER
                            && !rec.itemInputs().isEmpty() && fa.equals("hydrogen")) {
                        score += 25;
                    }
                    return score;
                }));
            } else if (oresAdv && t == MachineType.CHLOR_ALKALI_ELECTROLYZER && baseList.size() > 1) {
                // Prioritize brine (chlorine) when titanium feedstock is present and chlorine is low,
                // then alternate fairly with magnesium / aluminium electrolysis!
                boolean tiNeedsCl = hasTitaniumFeedstock() && chemFluidWithPending("chlorine") < 4000;
                list = new ArrayList<>(baseList);
                list.sort(Comparator.comparingInt(h -> {
                    boolean isBrine = fluidPath(h.value().fluidOutputB()).equals("chlorine")
                            || fluidPath(h.value().fluidOutputA()).equals("chlorine");
                    if (isBrine) return tiNeedsCl ? 0 : 2;
                    return 1;
                }));
            } else if (elecAdv && (t == MachineType.ROLLING_MACHINE || t == MachineType.PACKAGER) && baseList.size() > 1) {
                // Balance parallel Rolling Machines (3 frame sizes) and Packagers (4 chip products) fairly across active lines!
                list = new ArrayList<>(baseList);
                list.sort(Comparator.comparingInt(h -> {
                    if (h.value().itemOutputs().isEmpty()) return Integer.MAX_VALUE;
                    ItemStack out = h.value().itemOutputs().get(0);
                    String p = id(out);
                    if (t == MachineType.ROLLING_MACHINE) {
                        return countInWork(p) + pendingItemCounts.getOrDefault(p, 0);
                    }
                    int el = eAdvLineOfProduct(out);
                    int activeOf = 0;
                    for (ActiveJob aj : activeJobs.values()) {
                        if (aj.type == MachineType.PACKAGER && !aj.outputs.isEmpty() && id(aj.outputs.get(0)).equals(p)) {
                            activeOf++;
                        }
                    }
                    int rate = el >= 0 ? ctl.getEAdvLineRate(el) : 0;
                    return activeOf * 1000 + rate;
                }));
            }

            for (var holder : list) {
                var r = holder.value();
                int advLine = oresAdv ? classifyAdvRecipeLine(t, r) : -1;
                if (oresAdv && !isAdvRecipeAllowed(t, r, advLine)) continue;
                if (oresAdv && t == MachineType.KILN && isCokeRecipe(r)
                        && countInWork("coke") + pendingItemCounts.getOrDefault("coke", 0) >= 16) continue;
                if (oresAdv && t == MachineType.CHLOR_ALKALI_ELECTROLYZER
                        && (fluidPath(r.fluidOutputB()).equals("chlorine") || fluidPath(r.fluidOutputA()).equals("chlorine"))
                        && (!hasTitaniumFeedstock()
                        || chemFluidWithPending("chlorine") >= Math.max(4000, ctl.getTankCapacityMb() - 2000))) {
                    continue;
                }
                int chemLine = chemBasic ? classifyChemRecipeLine(t, r) : (chemAdv ? classifyChemAdvRecipeLine(t, r) : -1);
                if (chemBasic && !isChemRecipeAllowed(t, r, chemLine)) continue;
                if (chemAdv && !isChemAdvRecipeAllowed(t, r)) continue;
                if (elecBasic && !isElecRecipeAllowed(t, r)) continue;
                if (elecAdv && !isElecAdvRecipeAllowed(t, r)) continue;

                // Support 1.7.10 per-wafer oxidation fallback when 1..5 si_wafer remain (prevents stranded wafers)
                boolean singleWaferOxFallback = false;
                boolean chemAdvFreeCatalyst = chemAdv && t == MachineType.REFINERY
                        && isChemAdvCatalystRecipe(r) && ctl.getChemAdvCatalyst() > 0;
                int[] matchedSlots = new int[r.itemInputs().size()];
                Arrays.fill(matchedSlots, -1);
                boolean matched = chemAdvFreeCatalyst
                        || matchRecipeInputs(r, t, 0, new boolean[stock.size()], matchedSlots, false);
                if (!matched && electronics && t == MachineType.OXIDATION_FURNACE
                        && r.itemInputs().size() == 1 && r.itemInputs().get(0).count() > 1
                        && r.itemOutputs().size() == 1
                        && id(r.itemOutputs().get(0)).contains("oxidized_wafer")) {
                    Arrays.fill(matchedSlots, -1);
                    if (matchRecipeInputs(r, t, 0, new boolean[stock.size()], matchedSlots, true)) {
                        matched = true;
                        singleWaferOxFallback = true;
                    }
                }
                if (!matched) continue;

                int batchDiv = singleWaferOxFallback ? Math.max(1, r.itemInputs().get(0).count()) : 1;
                int jobTicks = singleWaferOxFallback ? Math.max(1, (r.ticks() + batchDiv - 1) / batchDiv) : r.ticks();

                Map<Fluid, Integer> cost = new LinkedHashMap<>();
                if (!r.fluidInputA().isEmpty()) {
                    int amt = singleWaferOxFallback
                            ? Math.max(1, (r.fluidInputA().getAmount() + batchDiv - 1) / batchDiv)
                            : r.fluidInputA().getAmount();
                    cost.merge(r.fluidInputA().getFluid(), amt, Integer::sum);
                }
                if (!r.fluidInputB().isEmpty()) {
                    int amt = singleWaferOxFallback
                            ? Math.max(1, (r.fluidInputB().getAmount() + batchDiv - 1) / batchDiv)
                            : r.fluidInputB().getAmount();
                    cost.merge(r.fluidInputB().getFluid(), amt, Integer::sum);
                }
                if (t == MachineType.ORE_WASHER) {
                    cost.merge(Fluids.WATER, 1000, Math::max);
                }
                boolean fluidsOk = true;
                for (var e : cost.entrySet()) {
                    if (ctl.getFluidAmount(e.getKey()) < e.getValue()) {
                        if (e.getKey() == Fluids.WATER) ctl.markWaterMissing();
                        fluidsOk = false;
                        break;
                    }
                }
                if (!fluidsOk) continue;

                // Roll outputs & check fluid/item capacity BEFORE consuming inputs
                List<PendingFluid> fluidOutputs = new ArrayList<>();
                boolean hydrogenPrimary = fluidPath(r.fluidOutputA()).equals("hydrogen");
                addProducedFluid(fluidOutputs, r.fluidOutputA(), false, false);
                addProducedFluid(fluidOutputs, r.fluidOutputB(), true, hydrogenPrimary);
                if (!canFitFluidOutputs(cost, fluidOutputs)) continue;

                // Preview item outputs (without byproducts yet) to avoid starting when Output is full
                List<ItemStack> previewOut = new ArrayList<>();
                for (var item : r.itemOutputs()) {
                    previewOut.add(singleWaferOxFallback ? item.copyWithCount(1) : item.copy());
                }
                if (!canAcceptOutputsPreview(previewOut, t, false)) continue;

                // Commit START: consume inputs, wear tools, drain input fluids
                ItemStack sample = ItemStack.EMPTY;
                List<ItemStack> consumedInputs = new ArrayList<>();
                int catalyst = data.getInt(CAT);
                if (chemAdvFreeCatalyst) {
                    ctl.setChemAdvCatalyst(ctl.getChemAdvCatalyst() - 1);
                } else {
                    for (int n = 0; n < r.itemInputs().size(); n++) {
                        int k = matchedSlots[n];
                        var req = r.itemInputs().get(n);
                        int takeCount = singleWaferOxFallback ? 1 : req.count();
                        ItemStack st = stock.get(k);
                        boolean tool = st.getItem() instanceof ItemToolSC;
                        if (sample.isEmpty() && !tool) sample = st.copyWithCount(1);
                        if (tool && !r.consumesToolsWhole()) {
                            st.setDamageValue(st.getDamageValue() + 1);
                            if (st.getDamageValue() >= st.getMaxDamage()) st.shrink(1);
                        } else if (chemAdv && t == MachineType.REFINERY
                                && (id(st).equals("dust_platinum") || id(st).equals("dust_palladium"))) {
                            // Catalyst bonus runs are credited on clean job completion (tryDeliverJob), not pre-granted at start.
                            consumedInputs.add(st.copyWithCount(takeCount));
                            st.shrink(takeCount);
                        } else if (t == MachineType.REFINERY
                                && (id(st).equals("dust_platinum") || id(st).equals("dust_palladium"))) {
                            catalyst = (catalyst + 1) % 4;
                            if (catalyst == 0) {
                                consumedInputs.add(st.copyWithCount(takeCount));
                                st.shrink(takeCount);
                            }
                        } else {
                            consumedInputs.add(st.copyWithCount(takeCount));
                            st.shrink(takeCount);
                        }
                        if (k < invSlots) syncInventorySlot(k);
                        else workDirty = true;
                    }
                }
                data.putInt(CAT, catalyst);
                refreshToolSlotsAfterPromote();
                cost.forEach((f, amt) -> ctl.drainFluid(f, amt, false));

                RandomSource random = nextRandom(index, holder.id().toString());
                float defect = t == MachineType.BLAST_FURNACE ? 0 : r.defectChance();
                if (electronics) {
                    defect *= 0.5F;
                    if (hot(t) && station.heatSinks() == 0 && ctl.getRadiatorCount() < 2 * heat) {
                        defect *= 2;
                    }
                }
                boolean defected = random.nextFloat() < defect;
                List<ItemStack> finalJobOutputs = new ArrayList<>();
                List<PendingFluid> finalFluidOutputs = new ArrayList<>();
                if (defected) {
                    var scrap = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                            SiliconAgeMod.MODID, "dust_scrap"));
                    finalJobOutputs.add(new ItemStack(scrap));
                } else {
                    for (var item : r.itemOutputs()) {
                        ItemStack produced = singleWaferOxFallback ? item.copyWithCount(1) : item.copy();
                        // 1.7.10 ELECTRONICS_ADV canon bonus: Dicing Saw yields 10 dies per wafer instead of 8!
                        if (elecAdv && t == MachineType.DICING_SAW
                                && (id(produced).equals("silicon_material_die") || id(produced).equals("die"))
                                && produced.getCount() == 8) {
                            produced.setCount(10);
                        }
                        finalJobOutputs.add(produced);
                    }
                    for (var b : r.byproducts()) {
                        if (random.nextFloat() < b.chance()) finalJobOutputs.add(b.stack().copy());
                    }
                    finalFluidOutputs.addAll(fluidOutputs);
                }

                int totalOc = UpgradeType.OVERCLOCKER.effectiveCount(station.overclockers() + ctlOverclockers);
                long baseEu = Math.max(1L, t.euPerTick());
                ActiveJob job = new ActiveJob(
                        t, 0,
                        jobTicks, baseEu,
                        UpgradeType.processingTicks(jobTicks, totalOc),
                        BlockEntityFactoryControllerSC.effectiveStationEu(baseEu, totalOc, station.quality()),
                        stageFor(kind, t),
                        BlockEntityFactoryControllerSC.advKindFor(t),
                        advLine,
                        chemLine,
                        elecBasic ? elecNodeFor(t, r) : (elecAdv ? eAdvNodeFor(t, r) : -1),
                        defected,
                        sample,
                        consumedInputs,
                        finalJobOutputs,
                        finalFluidOutputs
                );
                activeJobs.put(index, job);
                trackPendingJob(job);
                jobsDirty = true;
                return true;
            }
            return false;
        }

        private boolean matchRecipeInputs(MachineRecipe r, MachineType type, int n,
                                          boolean[] used, int[] matchedSlots, boolean singleCount) {
            if (n == r.itemInputs().size()) return true;
            var req = r.itemInputs().get(n);
            for (int i = 0; i < stock.size(); i++) {
                int k = slot(i);
                if (used[k]) continue;
                var stack = stock.get(k);
                if (stack.isEmpty()) continue;
                boolean ok = singleCount
                        ? req.ingredient().test(stack) && stack.getCount() >= 1
                        : req.test(stack, r.consumesToolsWhole());
                // Allow vanilla minecraft:copper_ingot interchangeably with siliconage:ingot_copper for lead frame rolling
                if (!ok && elecAdv && type == MachineType.ROLLING_MACHINE
                        && id(stack).equals("copper_ingot") && stack.getCount() >= req.count()) {
                    for (ItemStack cand : req.ingredient().getItems()) {
                        if (id(cand).equals("ingot_copper")) {
                            ok = true;
                            break;
                        }
                    }
                }
                if (!ok) continue;
                boolean tool = stack.getItem() instanceof ItemToolSC;
                if (k >= 24 && k < 32 && !tool) continue;
                if (oresAdv && type == MachineType.CHEM_REACTOR) {
                    String sp = id(stack);
                    if (installed.contains(MachineType.CRUSHER) && sp.contains("ilmenite")) continue;
                    if (installed.contains(MachineType.CENTRIFUGE) && sp.equals("crushed_ore_titanium")) continue;
                }
                used[k] = true;
                matchedSlots[n] = k;
                if (matchRecipeInputs(r, type, n + 1, used, matchedSlots, singleCount)) return true;
                used[k] = false;
                matchedSlots[n] = -1;
            }
            return false;
        }

        private void addProducedFluid(List<PendingFluid> list, FluidStack f, boolean secondary, boolean hydrogenPrimary) {
            if (f.isEmpty()) return;
            Fluid fluid = f.getFluid();
            String fp = BuiltInRegistries.FLUID.getKey(fluid).getPath();
            // 1.7.10 HV Chemical Plant ignores trace EV deuterium byproduct from dry halite electrolysis
            if (chemBasic && secondary && fp.equals("deuterium")) return;
            boolean disp = !chemAdv && (secondary || fp.equals("naoh"));
            // In HV CHEMISTRY, alkaline water splitting produces H2 (primary) + O2 (secondary):
            // never deadlock H2 synthesis when the O2 tank is already full from Air Separator!
            boolean autoVentO2ForH2 = chemBasic && secondary && hydrogenPrimary && fp.equals("oxygen");
            boolean spill = autoVentO2ForH2
                    || (chemBasic && (
                    (fp.equals("oxygen") && ctl.isChemSpillEnabled(0))
                    || (fp.equals("argon") && ctl.isChemSpillEnabled(1))
                    || (fp.equals("naoh") && ctl.isChemSpillEnabled(2))
                    || (fp.equals("chlorine") && ctl.isChemSpillEnabled(3))
            )) || (chemAdv && ctl.isChemAdvSpilling(BlockEntityFactoryControllerSC.chemAdvFluidIndex(fluid)));
            list.add(new PendingFluid(fluid, f.getAmount(), disp, spill));
        }

        private boolean tryStartCrush(int index) {
            var station = ctl.getStations().get(index);
            for (int i = 0; i < stock.size(); i++) {
                int k = slot(i);
                if (k >= 12 && k < BlockEntityFactoryControllerSC.REAGENT_START) continue;
                // Only coal/charcoal reagent slots (REAGENT_START + 0..1) may be crushed; never touch halite/magnesium slots!
                if (k >= BlockEntityFactoryControllerSC.REAGENT_START && k < invSlots
                        && (!oresAdv || k >= BlockEntityFactoryControllerSC.REAGENT_START + 2)) continue;
                ItemStack st = stock.get(k);
                if (st.isEmpty()) continue;
                String path = id(st);
                if (isFinishedIngot(path)) continue;
                if (oresAdv) {
                    // Never crush halite/salt in ORES_ADV: halite must go intact to Chlor-Alkali Electrolyzer for Cl2!
                    if (path.contains("halite") || path.equals("salt") || path.equals("dust_salt")) continue;
                    if (path.equals("coal") || path.equals("charcoal")) {
                        if (!advLineActive(BlockEntityFactoryControllerSC.LINE_STEEL)
                                && !advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM)) {
                            continue;
                        }
                        if (countInWork("dust_carbon") + countInWork("coke")
                                + pendingItemCounts.getOrDefault("dust_carbon", 0)
                                + pendingItemCounts.getOrDefault("coke", 0) >= 16) continue;
                    } else {
                        int itemLine = classifyAdvItemLine(st);
                        if (!advLineActive(itemLine) && !advLineActive(BlockEntityFactoryControllerSC.LINE_ORES)) {
                            continue;
                        }
                    }
                }
                var input = new SingleRecipeInput(st);
                RecipeHolder<CrusherRecipe> found = null;
                for (var h : crusherRecipes) {
                    if (h.value().matches(input, level)) {
                        found = h;
                        break;
                    }
                }
                if (found == null) {
                    var dyn = com.sc.recipe.DynamicCrusherCompatSC.findRecipe(level, st);
                    if (dyn != null && dyn.value().matches(input, level)) found = dyn;
                }
                if (found == null) continue;

                var r = found.value();
                List<ItemStack> previewOut = List.of(r.primaryOutput().copy());
                if (!canAcceptOutputsPreview(previewOut, MachineType.CRUSHER, false)) continue;

                ItemStack sample = st.copyWithCount(1);
                List<ItemStack> consumed = List.of(st.copyWithCount(r.inputCount()));
                st.shrink(r.inputCount());
                if (k < invSlots) syncInventorySlot(k);
                else workDirty = true;

                RandomSource random = nextRandom(index, found.id().toString());
                List<ItemStack> outs = new ArrayList<>();
                outs.add(r.primaryOutput().copy());
                if (random.nextFloat() < (kind == PlantKind.ORES_ADV ? .20F : .10F)) {
                    outs.add(r.primaryOutput().copyWithCount(1));
                }
                if (!r.secondaryOutput().isEmpty() && random.nextFloat() < r.secondaryChance()) {
                    outs.add(r.secondaryOutput().copy());
                }

                int totalOc = UpgradeType.OVERCLOCKER.effectiveCount(station.overclockers() + ctlOverclockers);
                int baseTicks = Math.max(1, r.ticks());
                long baseEu = Math.max(1L, r.euPerTick());
                ActiveJob job = new ActiveJob(
                        MachineType.CRUSHER, 0,
                        baseTicks, baseEu,
                        UpgradeType.processingTicks(baseTicks, totalOc),
                        BlockEntityFactoryControllerSC.effectiveStationEu(baseEu, totalOc, station.quality()),
                        stageFor(kind, MachineType.CRUSHER),
                        BlockEntityFactoryControllerSC.K_CRUSHER,
                        oresAdv ? classifyAdvItemLine(sample) : -1,
                        -1, -1, false,
                        sample, consumed, outs, List.of()
                );
                activeJobs.put(index, job);
                trackPendingJob(job);
                jobsDirty = true;
                return true;
            }
            return false;
        }

        private boolean tryStartSmelt(int index) {
            if (oresAdv && !advLineActive(BlockEntityFactoryControllerSC.LINE_ORES)) return false;
            MachineType mt = ctl.getStations().get(index).type();
            for (int i = 0; i < stock.size(); i++) {
                int k = slot(i);
                if (k >= 12 && k < invSlots) continue;
                ItemStack st = stock.get(k);
                if (st.isEmpty() || hasEarlierOreStage(st)) continue;
                if (oresAdv) {
                    int il = classifyAdvItemLine(st);
                    if (il != BlockEntityFactoryControllerSC.LINE_ORES && advLineActive(il)) continue;
                }
                var input = new SingleRecipeInput(st);
                var found = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level);
                if (found.isEmpty()) continue;
                var h = found.get();
                ItemStack out = h.value().assemble(input, level.registryAccess());
                if (out.isEmpty() || !isFactorySmeltOutput(out)) continue;
                if (!canAcceptOutputsPreview(List.of(out), mt, false)) continue;

                ItemStack sample = st.copyWithCount(1);
                List<ItemStack> consumed = List.of(st.copyWithCount(1));
                st.shrink(1);
                if (k < invSlots) syncInventorySlot(k);
                else workDirty = true;

                var station = ctl.getStations().get(index);
                int totalOc = UpgradeType.OVERCLOCKER.effectiveCount(station.overclockers() + ctlOverclockers);
                int rawTicks = Math.max(1, h.value().getCookingTime());
                int baseTicks = mt == MachineType.INDUCTION_FURNACE ? Math.max(1, rawTicks / 2) : rawTicks;
                long baseEu = Math.max(1L, mt.euPerTick());
                ActiveJob job = new ActiveJob(
                        mt, 0,
                        baseTicks, baseEu,
                        UpgradeType.processingTicks(baseTicks, totalOc),
                        BlockEntityFactoryControllerSC.effectiveStationEu(baseEu, totalOc, station.quality()),
                        stageFor(kind, mt),
                        BlockEntityFactoryControllerSC.K_FURNACE,
                        BlockEntityFactoryControllerSC.LINE_ORES,
                        -1, -1, false,
                        sample, consumed, List.of(out), List.of()
                );
                activeJobs.put(index, job);
                trackPendingJob(job);
                jobsDirty = true;
                return true;
            }
            return false;
        }

        private int wafersInFlight() {
            int n = 0;
            for (int i = invSlots; i < stock.size(); i++) {
                ItemStack st = stock.get(i);
                if (st.isEmpty()) continue;
                int en = classifyElecItemNode(st);
                if (en >= BlockEntityFactoryControllerSC.EN_OXIDIZE && en <= BlockEntityFactoryControllerSC.EN_DICE) {
                    n += st.getCount();
                }
            }
            for (ActiveJob job : activeJobs.values()) {
                if (job.elecNode == BlockEntityFactoryControllerSC.EN_SAW) {
                    n += 8;
                } else if (job.elecNode == BlockEntityFactoryControllerSC.EN_OXIDIZE) {
                    int outCnt = 0;
                    for (ItemStack o : job.outputs) outCnt += o.getCount();
                    n += Math.max(1, outCnt);
                } else if (job.elecNode >= BlockEntityFactoryControllerSC.EN_RESIST
                        && job.elecNode <= BlockEntityFactoryControllerSC.EN_DICE) {
                    n += 1;
                }
            }
            return n;
        }

        private boolean canCutMoreWafers() {
            if (ctl.isElecOrderDone()) return false;
            int inFlight = wafersInFlight();
            if (ctl.getElecOrder() > 0 && ctl.getElecMade() + inFlight * 8 >= ctl.getElecOrder()) {
                return false;
            }
            return inFlight + 8 <= ELEC_MAX_WAFERS_IN_FLIGHT;
        }

        private boolean eAdvLineActive(int line) {
            return ctl.isEAdvLineAsked(line);
        }

        private boolean eAdvNeedsWafers() {
            return eAdvLineActive(BlockEntityFactoryControllerSC.EADV_DIES)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_TRANSISTOR)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_MEMORY)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_CONTROLLER)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_HFO2)
                    || (eAdvLineActive(BlockEntityFactoryControllerSC.EADV_PROCESSOR)
                    && installed.contains(MachineType.EUV_LITHOGRAPH));
        }

        private boolean eAdvNeedsDies() {
            return eAdvLineActive(BlockEntityFactoryControllerSC.EADV_DIES)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_TRANSISTOR)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_MEMORY)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_CONTROLLER)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_HFO2);
        }

        private boolean eAdvNeedsChipConsumers() {
            return eAdvLineActive(BlockEntityFactoryControllerSC.EADV_TRANSISTOR)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_MEMORY)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_CONTROLLER)
                    || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_HFO2);
        }

        private boolean canCutMoreWafersAdv() {
            if (!eAdvNeedsWafers()) return false;
            return wafersInFlight() + 8 <= 48;
        }

        private int eAdvLineOfProduct(ItemStack st) {
            String p = id(st);
            if (p.equals("silicon_material_die") || p.equals("die")) return BlockEntityFactoryControllerSC.EADV_DIES;
            if (p.equals("silicon_material_transistor")) return BlockEntityFactoryControllerSC.EADV_TRANSISTOR;
            if (p.equals("silicon_material_memory_chip")) return BlockEntityFactoryControllerSC.EADV_MEMORY;
            if (p.equals("silicon_material_controller")) return BlockEntityFactoryControllerSC.EADV_CONTROLLER;
            if (p.equals("hfo2_die")) return BlockEntityFactoryControllerSC.EADV_HFO2;
            if (p.equals("silicon_material_processor")) return BlockEntityFactoryControllerSC.EADV_PROCESSOR;
            return -1;
        }

        private int eAdvNodeFor(MachineType mt, MachineRecipe r) {
            int base = elecNodeFor(mt, r);
            if (mt == MachineType.OXIDATION_FURNACE) {
                for (var o : r.itemOutputs()) {
                    if (id(o).equals("hfo2_die")) return BlockEntityFactoryControllerSC.EN_HFO2;
                }
                return base;
            }
            if (base >= 0) return base;
            if (mt == MachineType.ROLLING_MACHINE && !r.itemOutputs().isEmpty()) {
                String p = id(r.itemOutputs().get(0));
                if (p.equals("lead_frame3")) return BlockEntityFactoryControllerSC.EN_FRAME3;
                if (p.equals("lead_frame16")) return BlockEntityFactoryControllerSC.EN_FRAME16;
                if (p.equals("lead_frame40")) return BlockEntityFactoryControllerSC.EN_FRAME40;
            }
            if (mt == MachineType.CHEM_REACTOR && !r.itemOutputs().isEmpty()
                    && id(r.itemOutputs().get(0)).equals("compound")) {
                return BlockEntityFactoryControllerSC.EN_COMPOUND;
            }
            if (mt == MachineType.KILN && !r.itemOutputs().isEmpty()
                    && id(r.itemOutputs().get(0)).equals("ceramic_package")) {
                return BlockEntityFactoryControllerSC.EN_CERAMIC;
            }
            if (mt == MachineType.EUV_LITHOGRAPH) {
                return BlockEntityFactoryControllerSC.EN_EUV;
            }
            if (mt == MachineType.PACKAGER && !r.itemOutputs().isEmpty()) {
                String p = id(r.itemOutputs().get(0));
                if (p.equals("silicon_material_transistor")) return BlockEntityFactoryControllerSC.EN_PACK_TR;
                if (p.equals("silicon_material_memory_chip")) return BlockEntityFactoryControllerSC.EN_PACK_MEM;
                if (p.equals("silicon_material_controller")) return BlockEntityFactoryControllerSC.EN_PACK_CTL;
                if (p.equals("silicon_material_processor")) return BlockEntityFactoryControllerSC.EN_PACK_CPU;
            }
            return -1;
        }

        private int eAdvLineMaskForNode(int node) {
            if (node < 0) return 0;
            if (node <= BlockEntityFactoryControllerSC.EN_SPUTTER) {
                int mask = 0;
                for (int l = 0; l < BlockEntityFactoryControllerSC.EADV_LINES; l++) {
                    if (eAdvLineActive(l)) mask |= 1 << l;
                }
                return mask;
            }
            return switch (node) {
                case BlockEntityFactoryControllerSC.EN_DICE ->
                        (eAdvLineActive(0) ? 1 : 0) | (eAdvLineActive(1) ? 2 : 0)
                                | (eAdvLineActive(2) ? 4 : 0) | (eAdvLineActive(3) ? 8 : 0)
                                | (eAdvLineActive(4) ? 16 : 0);
                case BlockEntityFactoryControllerSC.EN_FRAME3, BlockEntityFactoryControllerSC.EN_PACK_TR -> 1 << 1;
                case BlockEntityFactoryControllerSC.EN_FRAME16, BlockEntityFactoryControllerSC.EN_PACK_MEM -> 1 << 2;
                case BlockEntityFactoryControllerSC.EN_FRAME40 ->
                        (eAdvLineActive(3) ? (1 << 3) : 0) | (eAdvLineActive(5) ? (1 << 5) : 0);
                case BlockEntityFactoryControllerSC.EN_COMPOUND ->
                        (eAdvLineActive(1) ? (1 << 1) : 0) | (eAdvLineActive(2) ? (1 << 2) : 0)
                                | (eAdvLineActive(3) ? (1 << 3) : 0);
                case BlockEntityFactoryControllerSC.EN_PACK_CTL -> 1 << 3;
                case BlockEntityFactoryControllerSC.EN_HFO2 -> 1 << 4;
                case BlockEntityFactoryControllerSC.EN_CERAMIC, BlockEntityFactoryControllerSC.EN_PACK_CPU,
                        BlockEntityFactoryControllerSC.EN_EUV -> 1 << 5;
                default -> 0;
            };
        }

        private boolean isElecAdvRecipeAllowed(MachineType mt, MachineRecipe r) {
            if (mt == MachineType.WIRE_SAW) {
                return canCutMoreWafersAdv() && !r.itemOutputs().isEmpty()
                        && id(r.itemOutputs().get(0)).equals("silicon_material_si_wafer");
            }
            if (mt == MachineType.DICING_SAW) {
                return eAdvNeedsDies();
            }
            if (mt == MachineType.EUV_LITHOGRAPH) {
                if (r.itemOutputs().isEmpty() || !id(r.itemOutputs().get(0)).equals("silicon_material_processor_wafer")) {
                    return false;
                }
                return eAdvLineActive(BlockEntityFactoryControllerSC.EADV_PROCESSOR)
                        && countInWork("silicon_material_processor_wafer")
                        + pendingItemCounts.getOrDefault("silicon_material_processor_wafer", 0) < 8;
            }
            if (mt == MachineType.OXIDATION_FURNACE) {
                if (r.itemOutputs().isEmpty()) return false;
                String p = id(r.itemOutputs().get(0));
                if (p.equals("hfo2_die")) return eAdvLineActive(BlockEntityFactoryControllerSC.EADV_HFO2);
                return p.contains("oxidized_wafer") || p.contains("annealed_wafer");
            }
            if (mt == MachineType.ROLLING_MACHINE) {
                if (r.itemOutputs().isEmpty()) return false;
                String p = id(r.itemOutputs().get(0));
                int cur = countInWork(p) + pendingItemCounts.getOrDefault(p, 0);
                if (cur >= 16) return false;
                return switch (p) {
                    case "lead_frame3" -> eAdvLineActive(BlockEntityFactoryControllerSC.EADV_TRANSISTOR);
                    case "lead_frame16" -> eAdvLineActive(BlockEntityFactoryControllerSC.EADV_MEMORY);
                    case "lead_frame40" -> eAdvLineActive(BlockEntityFactoryControllerSC.EADV_CONTROLLER)
                            || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_PROCESSOR);
                    default -> false;
                };
            }
            if (mt == MachineType.CHEM_REACTOR) {
                if (r.itemOutputs().isEmpty() || !id(r.itemOutputs().get(0)).equals("compound")) return false;
                boolean need = eAdvLineActive(BlockEntityFactoryControllerSC.EADV_TRANSISTOR)
                        || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_MEMORY)
                        || eAdvLineActive(BlockEntityFactoryControllerSC.EADV_CONTROLLER);
                return need && countInWork("compound") + pendingItemCounts.getOrDefault("compound", 0) < 16;
            }
            if (mt == MachineType.KILN) {
                if (r.itemOutputs().isEmpty() || !id(r.itemOutputs().get(0)).equals("ceramic_package")) return false;
                return eAdvLineActive(BlockEntityFactoryControllerSC.EADV_PROCESSOR)
                        && countInWork("ceramic_package") + pendingItemCounts.getOrDefault("ceramic_package", 0) < 16;
            }
            if (mt == MachineType.PACKAGER) {
                if (r.itemOutputs().isEmpty()) return false;
                int el = eAdvLineOfProduct(r.itemOutputs().get(0));
                return el >= 0 && eAdvLineActive(el);
            }
            return true;
        }

        private boolean hasWasherWork() {
            List<RecipeHolder<MachineRecipe>> list = cachedByMachine.get(MachineType.ORE_WASHER);
            if (list == null || list.isEmpty()) return false;
            for (int i = 0; i < stock.size(); i++) {
                ItemStack st = stock.get(i);
                if (st.isEmpty()) continue;
                for (var h : list) {
                    for (var req : h.value().itemInputs()) {
                        if (req.ingredient().test(st)) return true;
                    }
                }
            }
            return false;
        }

        int slot(int i) {
            int staged = stock.size() - invSlots;
            return i < staged ? i + invSlots : i - staged;
        }

        private boolean advLineActive(int line) {
            if (!oresAdv) return true;
            if (line < 0 || line >= BlockEntityFactoryControllerSC.ADV_LINES) return true;
            if (ctl.isAdvLineAsked(line)) return true;
            return line == BlockEntityFactoryControllerSC.LINE_MAGNESIUM
                    && advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM);
        }

        private int advMissingKindLocal(int line) {
            int[] needs = switch (line) {
                case BlockEntityFactoryControllerSC.LINE_ORES -> new int[]{BlockEntityFactoryControllerSC.K_CRUSHER};
                case BlockEntityFactoryControllerSC.LINE_MAGNESIUM -> new int[]{
                        BlockEntityFactoryControllerSC.K_CRUSHER, BlockEntityFactoryControllerSC.K_KILN,
                        BlockEntityFactoryControllerSC.K_CELL};
                case BlockEntityFactoryControllerSC.LINE_ALUMINIUM -> new int[]{
                        BlockEntityFactoryControllerSC.K_CRUSHER, BlockEntityFactoryControllerSC.K_CENTRIFUGE,
                        BlockEntityFactoryControllerSC.K_CELL};
                case BlockEntityFactoryControllerSC.LINE_STEEL -> new int[]{
                        BlockEntityFactoryControllerSC.K_CRUSHER, BlockEntityFactoryControllerSC.K_BLAST};
                case BlockEntityFactoryControllerSC.LINE_TITANIUM -> new int[]{
                        BlockEntityFactoryControllerSC.K_CRUSHER, BlockEntityFactoryControllerSC.K_CENTRIFUGE,
                        BlockEntityFactoryControllerSC.K_CELL, BlockEntityFactoryControllerSC.K_REACTOR,
                        BlockEntityFactoryControllerSC.K_BLAST};
                default -> new int[0];
            };
            for (int k : needs) {
                if (kindCounts[k] == 0) return k;
            }
            return -1;
        }

        private int classifyAdvItemLine(ItemStack st) {
            if (st.isEmpty()) return BlockEntityFactoryControllerSC.LINE_ORES;
            String p = id(st);
            if (p.contains("magnesite") || p.contains("magnesium") || p.contains("magnesia") || p.equals("dust_mgo")) {
                return BlockEntityFactoryControllerSC.LINE_MAGNESIUM;
            }
            if (p.contains("bauxite") || p.contains("aluminium") || p.contains("aluminum") || p.contains("alumina")) {
                return BlockEntityFactoryControllerSC.LINE_ALUMINIUM;
            }
            if (p.contains("steel")) {
                return BlockEntityFactoryControllerSC.LINE_STEEL;
            }
            if (p.contains("ilmenite") || p.contains("titanium") || p.contains("rutile") || p.contains("halite") || p.equals("salt")) {
                return BlockEntityFactoryControllerSC.LINE_TITANIUM;
            }
            return BlockEntityFactoryControllerSC.LINE_ORES;
        }

        private int classifyAdvRecipeLine(MachineType mt, MachineRecipe r) {
            for (var out : r.itemOutputs()) {
                if (id(out).equals("coke")) {
                    return advLineActive(BlockEntityFactoryControllerSC.LINE_STEEL)
                            ? BlockEntityFactoryControllerSC.LINE_STEEL
                            : BlockEntityFactoryControllerSC.LINE_TITANIUM;
                }
                int l = classifyAdvItemLine(out);
                if (l != BlockEntityFactoryControllerSC.LINE_ORES) return l;
            }
            if (!r.fluidOutputA().isEmpty()) {
                String fp = fluidPath(r.fluidOutputA());
                if (fp.contains("chlorine") || fp.contains("ticl4")) {
                    return BlockEntityFactoryControllerSC.LINE_TITANIUM;
                }
            }
            if (!r.fluidOutputB().isEmpty()) {
                String fp = fluidPath(r.fluidOutputB());
                if (fp.contains("chlorine") || fp.contains("ticl4")) {
                    return BlockEntityFactoryControllerSC.LINE_TITANIUM;
                }
            }
            if (!r.fluidInputA().isEmpty()) {
                String fp = fluidPath(r.fluidInputA());
                if (fp.contains("chlorine") || fp.contains("ticl4")) {
                    return BlockEntityFactoryControllerSC.LINE_TITANIUM;
                }
            }
            if (!r.fluidInputB().isEmpty()) {
                String fp = fluidPath(r.fluidInputB());
                if (fp.contains("chlorine") || fp.contains("ticl4")) {
                    return BlockEntityFactoryControllerSC.LINE_TITANIUM;
                }
            }
            if (mt == MachineType.KILN) return BlockEntityFactoryControllerSC.LINE_MAGNESIUM;
            if (mt == MachineType.CHEM_REACTOR) return BlockEntityFactoryControllerSC.LINE_TITANIUM;
            if (mt == MachineType.BLAST_FURNACE) return BlockEntityFactoryControllerSC.LINE_STEEL;
            return BlockEntityFactoryControllerSC.LINE_ORES;
        }

        private boolean isAdvRecipeAllowed(MachineType mt, MachineRecipe r, int line) {
            if (!oresAdv) return true;
            if (mt == MachineType.CHLOR_ALKALI_ELECTROLYZER) {
                String fa = fluidPath(r.fluidOutputA());
                String fb = fluidPath(r.fluidOutputB());
                boolean isBrine = fa.equals("naoh") || fb.equals("chlorine") || fa.equals("chlorine");
                boolean isMetal = false;
                for (var o : r.itemOutputs()) {
                    String p = id(o);
                    if (p.equals("ingot_magnesium") || p.equals("ingot_aluminium")) { isMetal = true; break; }
                }
                if (!isBrine && !isMetal) return false;
            } else if (mt == MachineType.CHEM_REACTOR) {
                if (!fluidPath(r.fluidOutputA()).equals("ticl4")) return false;
            }
            if (mt == MachineType.ORE_WASHER) {
                return advLineActive(BlockEntityFactoryControllerSC.LINE_ORES);
            }
            if (mt == MachineType.CENTRIFUGE) {
                return advLineActive(line) || advLineActive(BlockEntityFactoryControllerSC.LINE_ORES);
            }
            return advLineActive(line);
        }

        private boolean isElecRecipeAllowed(MachineType mt, MachineRecipe r) {
            if (!elecBasic) return true;
            if (mt == MachineType.WIRE_SAW && !canCutMoreWafers()) return false;
            for (var o : r.itemOutputs()) {
                if (id(o).equals("hfo2_die")) return false;
            }
            return true;
        }

        private int elecNodeFor(MachineType mt, MachineRecipe r) {
            return switch (mt) {
                case WIRE_SAW -> BlockEntityFactoryControllerSC.EN_SAW;
                case OXIDATION_FURNACE -> {
                    for (var o : r.itemOutputs()) {
                        if (id(o).contains("annealed")) yield BlockEntityFactoryControllerSC.EN_ANNEAL;
                    }
                    yield BlockEntityFactoryControllerSC.EN_OXIDIZE;
                }
                case PHOTORESIST_COATER -> BlockEntityFactoryControllerSC.EN_RESIST;
                case STEPPER, STEPPER_EV -> BlockEntityFactoryControllerSC.EN_EXPOSE;
                case ETCHING_BATH -> BlockEntityFactoryControllerSC.EN_ETCH;
                case ION_IMPLANTER -> BlockEntityFactoryControllerSC.EN_IMPLANT;
                case SPUTTERER -> BlockEntityFactoryControllerSC.EN_SPUTTER;
                case DICING_SAW -> BlockEntityFactoryControllerSC.EN_DICE;
                default -> -1;
            };
        }

        private int classifyElecItemNode(ItemStack st) {
            String p = id(st);
            if (p.endsWith("si_ingot") || p.endsWith("gaas_ingot")) return BlockEntityFactoryControllerSC.EN_SAW;
            if (p.endsWith("si_wafer") || p.endsWith("gaas_wafer")) return BlockEntityFactoryControllerSC.EN_OXIDIZE;
            if (p.contains("oxidized_wafer")) return BlockEntityFactoryControllerSC.EN_RESIST;
            if (p.contains("coated_wafer")) return BlockEntityFactoryControllerSC.EN_EXPOSE;
            if (p.contains("exposed_wafer")) return BlockEntityFactoryControllerSC.EN_ETCH;
            if (p.contains("etched_wafer")) return BlockEntityFactoryControllerSC.EN_IMPLANT;
            if (p.contains("doped_wafer")) return BlockEntityFactoryControllerSC.EN_ANNEAL;
            if (p.contains("annealed_wafer")) return BlockEntityFactoryControllerSC.EN_SPUTTER;
            if (p.contains("metallized_wafer")) return BlockEntityFactoryControllerSC.EN_DICE;
            return -1;
        }

        private boolean chemLineNeedsMore(int line) {
            if (line < 0 || line >= BlockEntityFactoryControllerSC.CHEM_LINES) return false;
            int target = ctl.getChemTargetBuckets(line);
            if (!ctl.isLineEnabled(line) || target <= 0) return false;
            Fluid lf = BuiltInRegistries.FLUID.get(SiliconAgeMod.id(BlockEntityFactoryControllerSC.CHEM_LINE_FLUIDS[line]));
            int pend = lf == Fluids.EMPTY ? 0 : pendingFluidGain.getOrDefault(lf, 0);
            return ctl.getChemLineFluidMb(line) + pend < target * 1000;
        }

        private static String fluidPath(FluidStack fs) {
            return fs.isEmpty() ? "" : BuiltInRegistries.FLUID.getKey(fs.getFluid()).getPath();
        }

        private int chemFluidAmount(String path) {
            Fluid f = BuiltInRegistries.FLUID.get(SiliconAgeMod.id(path));
            return f == Fluids.EMPTY ? 0 : ctl.getFluidAmount(f);
        }

        private int chemFluidWithPending(String path) {
            Fluid f = BuiltInRegistries.FLUID.get(SiliconAgeMod.id(path));
            return f == Fluids.EMPTY ? 0 : ctl.getFluidAmount(f) + pendingFluidGain.getOrDefault(f, 0);
        }

        private int classifyChemRecipeLine(MachineType mt, MachineRecipe r) {
            String fa = fluidPath(r.fluidOutputA());
            String fb = fluidPath(r.fluidOutputB());
            // Check hydrogen BEFORE secondary oxygen so alkaline_water (H2 + O2) is classified under H2-consuming lines!
            if (fa.equals("hydrogen")) {
                if (chemLineNeedsMore(2)) return 2;
                if (chemLineNeedsMore(4)) return 4;
                if (chemLineNeedsMore(6)) return 6;
                return 2;
            }
            if (fa.equals("oxygen") || fb.equals("oxygen")) {
                if (chemLineNeedsMore(0)) return 0;
                if (fb.equals("argon") && chemLineNeedsMore(1)) return 1;
                return 0;
            }
            if (fa.equals("argon") || fb.equals("argon")) return 1;
            if (fa.equals("photoresist") || fa.equals("crude_oil")) return 2;
            if (fa.equals("developer")) return 3;
            if (fa.equals("hf") || fa.equals("fluorine")) return 4;
            if (fa.equals("bcl3")) return 5;
            if (fa.equals("hcl")) return 6;
            if (fa.equals("naoh") || fb.equals("chlorine") || fa.equals("chlorine")) {
                if (chemLineNeedsMore(3)) return 3;
                if (chemLineNeedsMore(5)) return 5;
                if (chemLineNeedsMore(6)) return 6;
                if (chemLineNeedsMore(2)) return 2;
                if (chemLineNeedsMore(4)) return 4;
                return 3;
            }
            return -1;
        }

        private boolean isChemRecipeAllowed(MachineType mt, MachineRecipe r, int chemLine) {
            if (!chemBasic) return true;
            String fa = fluidPath(r.fluidOutputA());
            String fb = fluidPath(r.fluidOutputB());
            int cap = Math.min(ctl.getTankCapacityMb(), 4000);
            if (mt == MachineType.AIR_SEPARATOR) {
                if (fa.equals("oxygen") || fb.equals("argon")) {
                    return chemLineNeedsMore(0) || chemLineNeedsMore(1);
                }
                return false;
            }
            if (mt == MachineType.REFINERY) {
                return fa.equals("photoresist") && chemLineNeedsMore(2);
            }
            if (mt == MachineType.CHEM_REACTOR) {
                return switch (fa) {
                    case "crude_oil" -> chemLineNeedsMore(2) && chemFluidWithPending("crude_oil") < cap;
                    case "developer" -> chemLineNeedsMore(3);
                    case "hf" -> chemLineNeedsMore(4);
                    case "bcl3" -> chemLineNeedsMore(5);
                    case "hcl" -> chemLineNeedsMore(6);
                    default -> false;
                };
            }
            if (mt == MachineType.CHLOR_ALKALI_ELECTROLYZER) {
                if (fa.equals("naoh") || fb.equals("chlorine")) {
                    boolean needNaoh = chemLineNeedsMore(3)
                            || ((chemLineNeedsMore(2) || chemLineNeedsMore(4) || chemLineNeedsMore(6))
                            && chemFluidWithPending("naoh") < 1000 && chemFluidWithPending("hydrogen") < cap);
                    boolean needCl = chemLineNeedsMore(5) || chemLineNeedsMore(6);
                    return (needNaoh && chemFluidWithPending("naoh") < ctl.getTankCapacityMb())
                            || (needCl && chemFluidWithPending("chlorine") < ctl.getTankCapacityMb());
                }
                if (fa.equals("hydrogen")) {
                    boolean needH2 = chemLineNeedsMore(2) || chemLineNeedsMore(4) || chemLineNeedsMore(6);
                    return (needH2 && chemFluidWithPending("hydrogen") < cap)
                            || (fb.equals("oxygen") && chemLineNeedsMore(0) && stageCounts[0] == 0);
                }
                if (fa.equals("fluorine")) {
                    return chemLineNeedsMore(4) && chemFluidWithPending("fluorine") < cap;
                }
                return false;
            }
            return true;
        }

        private boolean isChemAdvCatalystRecipe(MachineRecipe r) {
            if (r.itemInputs().size() != 1) return false;
            for (ItemStack cand : r.itemInputs().get(0).ingredient().getItems()) {
                String p = id(cand);
                if (p.equals("dust_platinum") || p.equals("dust_palladium")) return true;
            }
            return false;
        }

        private int chemAdvSoonMb(int fluidIdx) {
            Fluid f = BlockEntityFactoryControllerSC.chemAdvFluid(fluidIdx);
            return f == Fluids.EMPTY ? 0 : ctl.getFluidAmount(f) + pendingFluidGain.getOrDefault(f, 0);
        }

        private int chemAdvOutputPriority(FluidStack fs) {
            if (fs.isEmpty()) return Integer.MAX_VALUE;
            int fi = BlockEntityFactoryControllerSC.chemAdvFluidIndex(fs.getFluid());
            if (fi <= 0 || !chemAdvFluidWanted(fi)) return Integer.MAX_VALUE;
            int amt = chemAdvSoonMb(fi);
            int targetMb = Math.max(1000, ctl.getChemAdvTargetBuckets(fi - 1) * 1000);
            int pct = (int) ((long) amt * 100L / targetMb);
            if (chemAdvNeedsAsIntermediate(fi) && amt < BlockEntityFactoryControllerSC.CA_AHEAD_MB) {
                return pct - 200;
            }
            return pct;
        }

        private boolean chemAdvLineNeedsDirectly(int line) {
            if (line < 0 || line >= BlockEntityFactoryControllerSC.CHEM_ADV_LINES) return false;
            if (!ctl.isLineEnabled(line)) return false;
            int targetMb = ctl.getChemAdvTargetBuckets(line) * 1000;
            return chemAdvSoonMb(line + 1) < targetMb;
        }

        private boolean chemAdvNeedsAsIntermediate(int fluidIdx) {
            // 1.7.10 internal dependency graph (22 substances):
            // 5=H2, 6=NaOH, 7=Cl2, 8=D2O, 10=F2, 11=HCl, 14=Oil
            return switch (fluidIdx) {
                case 5 -> chemAdvLineNeedsDirectly(7)   // D2O
                        || chemAdvLineNeedsDirectly(10) // HCl
                        || chemAdvLineNeedsDirectly(11) // HF
                        || chemAdvLineNeedsDirectly(13) // Oil
                        || chemAdvLineNeedsDirectly(16) // PH3
                        || chemAdvLineNeedsDirectly(18) // AsH3
                        || chemAdvNeedsAsIntermediate(8)
                        || chemAdvNeedsAsIntermediate(11)
                        || chemAdvNeedsAsIntermediate(14);
                case 6 -> chemAdvLineNeedsDirectly(12)  // Developer
                        || ((chemAdvLineNeedsDirectly(4) || chemAdvNeedsAsIntermediate(5))
                        && chemAdvSoonMb(6) < 150);     // Alkaline water electrolysis catalyst
                case 7 -> chemAdvLineNeedsDirectly(10)  // HCl
                        || chemAdvLineNeedsDirectly(17) // BCl3
                        || chemAdvLineNeedsDirectly(19) // TiCl4
                        || chemAdvLineNeedsDirectly(20) // ZrCl4
                        || chemAdvNeedsAsIntermediate(11);
                case 8 -> chemAdvLineNeedsDirectly(8);  // D2 from D2O
                case 10 -> chemAdvLineNeedsDirectly(11);// HF from F2
                case 11 -> chemAdvLineNeedsDirectly(21);// SiHCl3 from HCl
                case 14 -> chemAdvLineNeedsDirectly(14) // Diesel from Oil
                        || chemAdvLineNeedsDirectly(15);// Photoresist from Oil
                default -> false;
            };
        }

        private boolean chemAdvFluidWanted(int fluidIdx) {
            if (fluidIdx <= 0 || fluidIdx >= BlockEntityFactoryControllerSC.CHEM_ADV_FLUIDS) return false;
            if (chemAdvLineNeedsDirectly(fluidIdx - 1)) return true;
            return chemAdvNeedsAsIntermediate(fluidIdx)
                    && chemAdvSoonMb(fluidIdx) < BlockEntityFactoryControllerSC.CA_AHEAD_MB + 1000;
        }

        private int classifyChemAdvRecipeLine(MachineType mt, MachineRecipe r) {
            int fa = BlockEntityFactoryControllerSC.chemAdvFluidIndex(r.fluidOutputA().getFluid());
            int fb = BlockEntityFactoryControllerSC.chemAdvFluidIndex(r.fluidOutputB().getFluid());
            if (fa > 0 && chemAdvFluidWanted(fa)) return fa - 1;
            if (fb > 0 && chemAdvFluidWanted(fb)) return fb - 1;
            return fa > 0 ? fa - 1 : (fb > 0 ? fb - 1 : -1);
        }

        private boolean isChemAdvRecipeAllowed(MachineType mt, MachineRecipe r) {
            if (!chemAdv) return true;
            int fa = BlockEntityFactoryControllerSC.chemAdvFluidIndex(r.fluidOutputA().getFluid());
            int fb = BlockEntityFactoryControllerSC.chemAdvFluidIndex(r.fluidOutputB().getFluid());
            if (fa <= 0 && fb <= 0) return false; // Exclude solid-only recipes (compound, dielectric, electrolysis ingots)
            int inA = BlockEntityFactoryControllerSC.chemAdvFluidIndex(r.fluidInputA().getFluid());
            // Exclude reverse/non-plant recipes (arsine_decomposition: ash3 -> h2, hafnium_separation: zrcl4 -> cl2)
            if (mt == MachineType.CHEM_REACTOR && inA == 19) return false;
            if (mt == MachineType.REFINERY && inA == 21) return false;
            return chemAdvFluidWanted(fa) || chemAdvFluidWanted(fb);
        }

        private boolean isCokeRecipe(MachineRecipe r) {
            for (var o : r.itemOutputs()) {
                if (id(o).equals("coke")) return true;
            }
            return false;
        }

        private static boolean isFinishedIngot(String path) {
            return path.startsWith("ingot_") || path.endsWith("_ingot");
        }

        /** 1.7.10 TileEntityFactorySC.smelts(): ore-plant furnaces smelt only to ingots (or netherite scrap), never burning alumina into ceramic rods. */
        private static boolean isFactorySmeltOutput(ItemStack out) {
            if (out.isEmpty()) return false;
            String p = id(out);
            return isFinishedIngot(p)
                    || p.equals("netherite_scrap")
                    || out.is(net.neoforged.neoforge.common.Tags.Items.INGOTS);
        }

        private int countInWork(String path) {
            int sum = 0;
            for (int i = invSlots; i < stock.size(); i++) {
                ItemStack s = stock.get(i);
                if (!s.isEmpty() && id(s).equals(path)) sum += s.getCount();
            }
            return sum;
        }

        private boolean hasCarbonFeedstock() {
            if (pendingItemCounts.getOrDefault("coke", 0) > 0
                    || pendingItemCounts.getOrDefault("dust_carbon", 0) > 0) {
                return true;
            }
            for (int i = 0; i < stock.size(); i++) {
                if (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START) continue;
                ItemStack s = stock.get(i);
                if (s.isEmpty()) continue;
                String p = id(s);
                if (p.equals("coal") || p.equals("charcoal") || p.equals("dust_carbon") || p.equals("coke")) {
                    return true;
                }
            }
            return false;
        }

        private boolean hasTitaniumFeedstock() {
            if (chemFluidWithPending("ticl4") > 0) return true;
            if (pendingItemCounts.getOrDefault("crushed_ore_titanium", 0) > 0
                    || pendingItemCounts.getOrDefault("dust_titanium", 0) > 0) {
                return true;
            }
            for (ActiveJob aj : activeJobs.values()) {
                if (aj.advLine == BlockEntityFactoryControllerSC.LINE_TITANIUM
                        && aj.type != MachineType.CHLOR_ALKALI_ELECTROLYZER) {
                    return true;
                }
            }
            for (int i = 0; i < stock.size(); i++) {
                if (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START) continue;
                ItemStack s = stock.get(i);
                if (s.isEmpty()) continue;
                String p = id(s);
                if (p.contains("ilmenite") || p.contains("rutile")
                        || p.equals("raw_titanium")
                        || p.equals("crushed_ore_titanium") || p.equals("dust_titanium")) {
                    return true;
                }
            }
            return false;
        }

        boolean hasEarlierOreStage(ItemStack item) {
            if (!ores) return false;
            if (installed.contains(MachineType.CRUSHER)) {
                var input = new SingleRecipeInput(item);
                for (var h : crusherRecipes) {
                    if (h.value().matches(input, level)) return true;
                }
                var dyn = com.sc.recipe.DynamicCrusherCompatSC.findRecipe(level, item);
                if (dyn != null && dyn.value().matches(input, level)) return true;
            }
            for (var h : recipes) {
                var r = h.value();
                MachineType next = r.machineType();
                if (oreStage(next) >= 3) continue;
                for (var req : r.itemInputs())
                    if (req.ingredient().test(item)) return true;
            }
            return false;
        }

        boolean hasDownstreamRecipe(ItemStack item, MachineType source) {
            for (var h : recipes) {
                var r = h.value();
                if (r.machineType() == source) continue;
                for (var req : r.itemInputs())
                    if (req.ingredient().test(item)) return true;
            }
            return false;
        }

        boolean intermediate(ItemStack item, MachineType source) {
            String name = id(item);
            if (electronics) {
                if (name.equals("silicon_material_die") || name.equals("die")) {
                    if (kind != PlantKind.ELECTRONICS_ADV) return false;
                    boolean consumers = eAdvNeedsChipConsumers() && hasDownstreamRecipe(item, source);
                    if (!consumers) return false;
                    if (!eAdvLineActive(BlockEntityFactoryControllerSC.EADV_DIES)) return true;
                    return countInWork("silicon_material_die") < 16;
                }
                boolean candidate = name.endsWith("_wafer") || name.startsWith("lead_frame")
                        || name.equals("compound") || name.equals("ceramic_package");
                return candidate && hasDownstreamRecipe(item, source);
            }
            if (!ores) {
                return hasDownstreamRecipe(item, source);
            }
            if (oresAdv) {
                if ((name.equals("dust_carbon") || name.equals("coke"))
                        && (advLineActive(BlockEntityFactoryControllerSC.LINE_STEEL)
                        || advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM))
                        && countInWork("dust_carbon") + countInWork("coke") < 16) {
                    return true;
                }
                if (name.equals("ingot_magnesium") || name.equals("magnesium_ingot")) {
                    return advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM)
                            && hasTitaniumFeedstock()
                            && countInWork(name) < 16;
                }
                if (name.equals("iron_ingot")) {
                    return advLineActive(BlockEntityFactoryControllerSC.LINE_STEEL)
                            && hasCarbonFeedstock()
                            && countInWork("iron_ingot") < 32;
                }
            }
            int srcOrder = chainOrder(source);
            int srcStage = oreStage(source);
            for (var h : recipes) {
                var r = h.value();
                MachineType next = r.machineType();
                if (next == source || chainOrder(next) <= srcOrder) continue;
                if (kind == PlantKind.ORES && oreStage(next) > ctl.getLastStage()) continue;
                if (oresAdv && !isAdvRecipeAllowed(next, r, classifyAdvRecipeLine(next, r))) continue;
                for (var req : r.itemInputs())
                    if (req.ingredient().test(item)) return true;
            }
            return srcStage < 3 && ctl.getLastStage() >= 3
                    && (!oresAdv || advLineActive(BlockEntityFactoryControllerSC.LINE_ORES))
                    && (installed.contains(MachineType.ELECTRIC_FURNACE)
                    || installed.contains(MachineType.INDUCTION_FURNACE))
                    && level.getRecipeManager().getRecipeFor(RecipeType.SMELTING,
                    new SingleRecipeInput(item), level)
                    .map(h -> isFactorySmeltOutput(h.value().assemble(new SingleRecipeInput(item), level.registryAccess())))
                    .orElse(false);
        }

        void publishEmptyTelemetry() {
            publishTelemetry(new int[4], new boolean[4],
                    new ItemStack[]{ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY},
                    new int[BlockEntityFactoryControllerSC.ADV_KINDS],
                    new boolean[BlockEntityFactoryControllerSC.ADV_KINDS],
                    0, 0,
                    new int[BlockEntityFactoryControllerSC.EADV_NODES],
                    new boolean[BlockEntityFactoryControllerSC.EADV_NODES],
                    0, 0L, false);
        }

        void publishTelemetry(int[] progress, boolean[] running, ItemStack[] activeSamples,
                              int[] kProg, boolean[] kRun, int activeAdvMask, int activeChemMask,
                              int[] nProg, boolean[] nRun, int activeEAdvMask, long activeEuPerTick, boolean anyRunning) {
            int[] queue = new int[4];
            ItemStack[] samples = {
                    activeSamples[0], activeSamples[1], activeSamples[2], activeSamples[3], ItemStack.EMPTY
            };

            int[] kQueue = new int[BlockEntityFactoryControllerSC.ADV_KINDS];
            int[] lineStock = new int[BlockEntityFactoryControllerSC.ADV_LINES];
            boolean hasCoal = false, hasHalite = false, hasMg = false, hasIron = false;
            boolean hasLithium = false, hasCatalyst = false;
            for (int i = 0; i < stock.size(); i++) {
                ItemStack st = stock.get(i);
                if (st.isEmpty() || (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START)) continue;
                String p = id(st);
                if (p.equals("coal") || p.equals("charcoal") || p.equals("dust_carbon") || p.equals("coke") || p.equals("coal_coke")) hasCoal = true;
                if (p.contains("halite") || p.equals("salt")) hasHalite = true;
                if (p.equals("ingot_magnesium") || p.equals("magnesium_ingot") || p.contains("magnesite")) hasMg = true;
                if (p.equals("iron_ingot") || p.contains("iron_ore") || p.contains("raw_iron")) hasIron = true;
                if (p.equals("dust_lithium")) hasLithium = true;
                if (p.equals("dust_platinum") || p.equals("dust_palladium")) hasCatalyst = true;
                int s = classifyItemStage(st);
                if (s >= 0 && s < 4) {
                    queue[s] += st.getCount();
                    if (samples[s].isEmpty()) samples[s] = st.copyWithCount(1);
                }
                if (oresAdv) {
                    int advL = classifyAdvItemLine(st);
                    lineStock[advL] += st.getCount();
                    int k = classifyAdvKind(st, advL);
                    if (k >= 0 && k < kQueue.length) kQueue[k] += st.getCount();
                }
            }

            var inv = ctl.getItemInventory();
            for (int i = 12; i < 24; i++) {
                ItemStack st = inv.getStackInSlot(i);
                if (!st.isEmpty()) {
                    samples[4] = st.copyWithCount(1);
                    break;
                }
            }

            if (ores) {
                ItemStack cur = !samples[0].isEmpty() ? samples[0] : ItemStack.EMPTY;
                if (!cur.isEmpty() && samples[1].isEmpty() && stageCounts[0] > 0) {
                    ItemStack crushed = resolveCrushOutput(cur);
                    if (!crushed.isEmpty()) samples[1] = crushed;
                }
                if (!samples[1].isEmpty() && samples[2].isEmpty() && stageCounts[1] > 0 && ctl.getLastStage() >= 1) {
                    ItemStack washed = resolveMachineOutput(MachineType.ORE_WASHER, samples[1]);
                    if (!washed.isEmpty()) samples[2] = washed;
                }
                if (!samples[2].isEmpty() && samples[3].isEmpty() && stageCounts[2] > 0 && ctl.getLastStage() >= 2) {
                    ItemStack dust = resolveMachineOutput(MachineType.CENTRIFUGE, samples[2]);
                    if (!dust.isEmpty()) samples[3] = dust;
                }
                ItemStack smeltIn = !samples[3].isEmpty() ? samples[3]
                        : !samples[2].isEmpty() ? samples[2]
                        : !samples[1].isEmpty() ? samples[1] : ItemStack.EMPTY;
                if (!smeltIn.isEmpty() && samples[4].isEmpty() && stageCounts[3] > 0 && ctl.getLastStage() >= 3) {
                    var found = level.getRecipeManager().getRecipeFor(
                            RecipeType.SMELTING, new SingleRecipeInput(smeltIn), level);
                    if (found.isPresent()) {
                        ItemStack res = found.get().value().assemble(new SingleRecipeInput(smeltIn), level.registryAccess());
                        if (!res.isEmpty()) samples[4] = res.copyWithCount(1);
                    }
                }
            }

            int slow = -1;
            int maxQ = 8;
            for (int s = 0; s < 4; s++) {
                if (stageCounts[s] > 0 && queue[s] > maxQ) {
                    maxQ = queue[s];
                    slow = s;
                }
            }
            ctl.updateStageTelemetry(stageCounts, progress, queue, running, samples, slow);

            if (oresAdv) {
                int[] lStates = new int[BlockEntityFactoryControllerSC.ADV_LINES];
                boolean hasWater = ctl.getFluidAmount(Fluids.WATER) >= 1000;
                int clAmt = chemFluidAmount("chlorine");
                int ticl4Amt = chemFluidAmount("ticl4");
                boolean hasWaterTi = ctl.getFluidAmount(Fluids.WATER) >= 4000 || clAmt >= 1000 || ticl4Amt >= 1000;
                int naohAmt = ctl.getFluidAmount(BuiltInRegistries.FLUID.get(SiliconAgeMod.id("naoh")));
                boolean lyeFull = !ctl.hasDisposalTank() && naohAmt + 2000 > ctl.getTankCapacityMb();
                int needEu = (int) Math.min(Integer.MAX_VALUE, Math.max(activeEuPerTick, 0L));
                for (int l = 0; l < BlockEntityFactoryControllerSC.ADV_LINES; l++) {
                    boolean tiPullsMg = l == BlockEntityFactoryControllerSC.LINE_MAGNESIUM
                            && !ctl.isAdvLineAsked(l)
                            && advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM);
                    if (!ctl.isLineEnabled(l) && !tiPullsMg) {
                        lStates[l] = BlockEntityFactoryControllerSC.L_OFF;
                    } else if (ctl.isLineOrderDone(l) && !tiPullsMg) {
                        lStates[l] = BlockEntityFactoryControllerSC.L_DONE;
                    } else {
                        int miss = advMissingKindLocal(l);
                        if ((activeAdvMask & (1 << l)) != 0) {
                            lStates[l] = tiPullsMg ? BlockEntityFactoryControllerSC.L_FOR_TITANIUM : BlockEntityFactoryControllerSC.L_WORK;
                        } else if (ctl.getLineRate(l) > 0) {
                            lStates[l] = tiPullsMg ? BlockEntityFactoryControllerSC.L_FOR_TITANIUM : BlockEntityFactoryControllerSC.L_WORK;
                        } else if (miss >= 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_MACHINE | (miss << 8);
                        } else if (ctl.getEnergyStored() <= 0L) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_ENERGY;
                        } else if (tiPullsMg && lineStock[l] > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_FOR_TITANIUM;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_ORES && kindCounts[BlockEntityFactoryControllerSC.K_WASHER] > 0 && !hasWater && lineStock[l] > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_WATER;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_STEEL && !hasCoal && hasIron) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_COAL;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_STEEL && !hasIron && hasCoal) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_IRON;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_TITANIUM && lyeFull && clAmt < 1000 && ticl4Amt < 1000) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_LYE;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_TITANIUM && !hasWaterTi && lineStock[l] > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_WATER;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_TITANIUM && !hasHalite && clAmt < 1000 && ticl4Amt < 1000 && lineStock[l] > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_HALITE;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_TITANIUM && !hasCoal && ticl4Amt < 1000 && lineStock[l] > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_COAL;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_TITANIUM && !hasMg && lineStock[l] > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_MAGNESIUM;
                        } else {
                            lStates[l] = BlockEntityFactoryControllerSC.L_IDLE;
                        }
                    }
                }
                ctl.updateAdvTelemetry(kindCounts, kProg, kQueue, kRun, lStates, needEu);
            }

            if (chemBasic) {
                int[] cStates = new int[BlockEntityFactoryControllerSC.CHEM_LINES];
                boolean hasWater = ctl.getFluidAmount(Fluids.WATER) >= 500;
                int oilMb = chemFluidAmount("crude_oil");
                int naohMb = chemFluidAmount("naoh");
                int clMb = chemFluidAmount("chlorine");
                int f2Mb = chemFluidAmount("fluorine");
                int needEu = (int) Math.min(Integer.MAX_VALUE, Math.max(activeEuPerTick, 0L));
                boolean outSpaceOk = false;
                for (int i = 12; i < 24; i++) {
                    if (inv.getStackInSlot(i).isEmpty()) { outSpaceOk = true; break; }
                }
                for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_LINES; l++) {
                    if (!ctl.isLineEnabled(l)) {
                        cStates[l] = BlockEntityFactoryControllerSC.C_OFF;
                    } else if (ctl.getChemTargetBuckets(l) <= 0
                            || ctl.getChemLineFluidMb(l) >= ctl.getChemTargetBuckets(l) * 1000) {
                        cStates[l] = BlockEntityFactoryControllerSC.C_FULL;
                    } else {
                        boolean missingMachine = switch (l) {
                            case 0, 1 -> stageCounts[0] == 0;
                            case 2 -> stageCounts[3] == 0 || (oilMb < 1000 && stageCounts[2] == 0);
                            default -> stageCounts[2] == 0;
                        };
                        if (missingMachine) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if ((activeChemMask & (1 << l)) != 0) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_WORK;
                        } else if (ctl.getEnergyStored() <= 0L) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_NO_ENERGY;
                        } else if (l == 2 && !outSpaceOk && !ctl.isChemSpillEnabled(4)) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_PLATES;
                        } else if (l == 2 && ((!hasCatalyst) || (oilMb < 1000 && !hasCoal))) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (l == 3 && naohMb < 50 && (!hasHalite || !hasWater)) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (l == 4 && f2Mb < 500 && (!hasLithium || !hasWater)) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if ((l == 5 || l == 6) && clMb < 500 && (!hasHalite || !hasWater)) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (anyRunning) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_QUEUE;
                        } else {
                            cStates[l] = BlockEntityFactoryControllerSC.C_WAIT;
                        }
                    }
                }
                ctl.updateChemTelemetry(cStates, needEu);
            }

            if (chemAdv) {
                int[] caStates = new int[BlockEntityFactoryControllerSC.CHEM_ADV_LINES];
                int[] caReserve = new int[BlockEntityFactoryControllerSC.CHEM_ADV_FLUIDS];
                for (int f = 1; f < BlockEntityFactoryControllerSC.CHEM_ADV_FLUIDS; f++) {
                    if (chemAdvNeedsAsIntermediate(f)) {
                        caReserve[f] = BlockEntityFactoryControllerSC.CA_AHEAD_MB;
                    }
                }
                boolean hasWater = ctl.getFluidAmount(Fluids.WATER) >= 500;
                boolean outSpaceOk = false;
                for (int i = 12; i < 20; i++) {
                    if (inv.getStackInSlot(i).isEmpty()) { outSpaceOk = true; break; }
                }
                boolean hasNeodymium = false, hasArsenic = false, hasTitanium = false, hasCarbon = false,
                        hasZirconium = false, hasMetSi = false, hasRare = false;
                for (int i = 0; i < stock.size(); i++) {
                    ItemStack st = stock.get(i);
                    if (st.isEmpty() || (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START)) continue;
                    String p = id(st);
                    if (p.equals("dust_neodymium") || p.equals("crushed_ore_neodymium")) hasNeodymium = true;
                    if (p.equals("dust_arsenic")) hasArsenic = true;
                    if (p.equals("dust_titanium") || p.contains("ilmenite") || p.equals("crushed_ore_titanium")) hasTitanium = true;
                    if (p.equals("dust_carbon") || p.equals("coke") || p.equals("coal") || p.equals("charcoal")) hasCarbon = true;
                    if (p.equals("dust_zirconium")) hasZirconium = true;
                    if (p.equals("silicon_material_metallurgical_si")) hasMetSi = true;
                    if (p.equals("dust_cerium") || p.equals("dust_lanthanum")) hasRare = true;
                }
                boolean hasPtReady = hasCatalyst || ctl.getChemAdvCatalyst() > 0;
                int needEu = (int) Math.min(Integer.MAX_VALUE, Math.max(activeEuPerTick, 0L));
                for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_ADV_LINES; l++) {
                    int fIdx = l + 1;
                    int targetMb = ctl.getChemAdvTargetBuckets(l) * 1000;
                    if (!ctl.isLineEnabled(l)) {
                        caStates[l] = BlockEntityFactoryControllerSC.C_OFF;
                    } else if (ctl.getChemAdvFluidMb(fIdx) >= targetMb) {
                        caStates[l] = BlockEntityFactoryControllerSC.C_FULL;
                    } else {
                        // stageCounts for CHEMISTRY_ADV: 0=AIR_SEPARATOR, 1=CHLOR_ALKALI, 2=CHEM_REACTOR, 3=REFINERY
                        boolean missingMachine = switch (l) {
                            case 0, 1, 2, 3 -> stageCounts[0] == 0;
                            case 4, 5, 6, 8, 9 -> stageCounts[1] == 0;
                            case 14, 15 -> stageCounts[3] == 0;
                            default -> stageCounts[2] == 0;
                        };
                        if (missingMachine) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if ((activeChemMask & (1 << l)) != 0) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_WORK;
                        } else if (ctl.getEnergyStored() <= 0L) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_NO_ENERGY;
                        } else if ((l == 14 || l == 15) && !outSpaceOk) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_PLATES;
                        } else if ((l == 2 || l == 3 || l == 5 || l == 6 || l == 7 || l == 9 || l == 12) && !hasWater) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if ((l == 5 || l == 6 || l == 17) && !hasHalite) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (l == 9 && !hasLithium) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (l == 13 && !hasCoal) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (l == 15 && !hasPtReady) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (l == 16 && !hasNeodymium) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (l == 18 && !hasArsenic) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (l == 19 && (!hasTitanium || !hasCarbon)) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (l == 20 && !hasZirconium) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (l == 21 && !hasMetSi) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_LACKS;
                        } else if (anyRunning) {
                            caStates[l] = BlockEntityFactoryControllerSC.C_QUEUE;
                        } else {
                            caStates[l] = BlockEntityFactoryControllerSC.C_WAIT;
                        }
                    }
                }
                ctl.updateChemAdvTelemetry(caStates, caReserve, needEu);
            }

            if (elecBasic) {
                int[] nQueue = new int[BlockEntityFactoryControllerSC.ELEC_NODES];
                int ingotsLeft = 0;
                for (int i = 0; i < stock.size(); i++) {
                    ItemStack st = stock.get(i);
                    if (st.isEmpty() || (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START)) continue;
                    int en = classifyElecItemNode(st);
                    if (en >= 0 && en < nQueue.length) {
                        nQueue[en] += st.getCount();
                        if (en == BlockEntityFactoryControllerSC.EN_SAW) ingotsLeft += st.getCount();
                    }
                }
                int needRad = 0;
                int hotMask = 0;
                for (var st : ctl.getStations()) {
                    if (hot(st.type()) && st.heatSinks() == 0) {
                        needRad += 2;
                        if (ctl.getRadiatorCount() < needRad) {
                            int ek = BlockEntityFactoryControllerSC.elecKindFor(st.type());
                            if (ek >= 0) hotMask |= 1 << ek;
                        }
                    }
                }
                int dopant = chemFluidAmount("bcl3") > 0 ? 1
                        : chemFluidAmount("ph3") > 0 ? 2
                        : chemFluidAmount("ash3") > 0 ? 3 : 0;
                ctl.updateElecTelemetry(nProg, nQueue, nRun, needRad, hotMask, dopant, ingotsLeft);
            }

            if (elecAdv) {
                int[] nQueue = new int[BlockEntityFactoryControllerSC.EADV_NODES];
                int ingotsLeft = 0;
                int stockDies = 0;
                int stockCompound = 0;
                int stockFrames = 0;
                for (int i = 0; i < stock.size(); i++) {
                    ItemStack st = stock.get(i);
                    if (st.isEmpty() || (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START)) continue;
                    String p = id(st);
                    int en = classifyElecItemNode(st);
                    if (en >= 0 && en < BlockEntityFactoryControllerSC.ELEC_NODES) {
                        nQueue[en] += st.getCount();
                        if (en == BlockEntityFactoryControllerSC.EN_SAW) ingotsLeft += st.getCount();
                    }
                    if (p.equals("silicon_material_die") || p.equals("die")) {
                        stockDies += st.getCount();
                        nQueue[BlockEntityFactoryControllerSC.EN_PACK_TR] += st.getCount();
                        nQueue[BlockEntityFactoryControllerSC.EN_PACK_MEM] += st.getCount();
                        nQueue[BlockEntityFactoryControllerSC.EN_PACK_CTL] += st.getCount();
                        nQueue[BlockEntityFactoryControllerSC.EN_HFO2] += st.getCount();
                    } else if (p.equals("compound")) {
                        stockCompound += st.getCount();
                    } else if (p.equals("lead_frame3")) {
                        stockFrames += st.getCount();
                        nQueue[BlockEntityFactoryControllerSC.EN_FRAME3] += st.getCount();
                    } else if (p.equals("lead_frame16")) {
                        stockFrames += st.getCount();
                        nQueue[BlockEntityFactoryControllerSC.EN_FRAME16] += st.getCount();
                    } else if (p.equals("lead_frame40")) {
                        stockFrames += st.getCount();
                        nQueue[BlockEntityFactoryControllerSC.EN_FRAME40] += st.getCount();
                    } else if (p.equals("silicon_material_processor_wafer")) {
                        nQueue[BlockEntityFactoryControllerSC.EN_PACK_CPU] += st.getCount();
                    } else if (p.equals("ceramic_package")) {
                        nQueue[BlockEntityFactoryControllerSC.EN_CERAMIC] += st.getCount();
                    } else if (p.equals("polymer_plate")) {
                        nQueue[BlockEntityFactoryControllerSC.EN_COMPOUND] += st.getCount();
                    }
                }
                int needRad = 0;
                int hotMask = 0;
                for (var st : ctl.getStations()) {
                    if (hot(st.type()) && st.heatSinks() == 0) {
                        needRad += 2;
                        if (ctl.getRadiatorCount() < needRad) {
                            int ek = BlockEntityFactoryControllerSC.eAdvKindFor(st.type());
                            if (ek >= 0) hotMask |= 1 << ek;
                        }
                    }
                }
                int dopant = chemFluidAmount("bcl3") > 0 ? 1
                        : chemFluidAmount("ph3") > 0 ? 2
                        : chemFluidAmount("ash3") > 0 ? 3 : 0;
                int[] lStates = new int[BlockEntityFactoryControllerSC.EADV_LINES];
                int needEu = (int) Math.min(Integer.MAX_VALUE, Math.max(activeEuPerTick, 0L));
                for (int l = 0; l < BlockEntityFactoryControllerSC.EADV_LINES; l++) {
                    if (!ctl.isLineEnabled(l)) {
                        lStates[l] = BlockEntityFactoryControllerSC.L_OFF;
                    } else if (ctl.isEAdvLineOrderDone(l)) {
                        lStates[l] = BlockEntityFactoryControllerSC.L_DONE;
                    } else {
                        int miss = ctl.eAdvMissingKind(l);
                        if ((activeEAdvMask & (1 << l)) != 0 || ctl.getEAdvLineRate(l) > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_WORK;
                        } else if (miss >= 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_MACHINE | (miss << 8);
                        } else if (ctl.getEnergyStored() <= 0L) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_ENERGY;
                        } else {
                            lStates[l] = BlockEntityFactoryControllerSC.L_IDLE;
                        }
                    }
                }
                ctl.updateEAdvTelemetry(nProg, nQueue, nRun, lStates, needEu,
                        needRad, hotMask, dopant, ingotsLeft, stockDies, stockCompound, stockFrames);
            }
        }

        private int classifyAdvKind(ItemStack st, int advLine) {
            String p = id(st);
            if (p.contains("halite") || p.equals("salt")) return BlockEntityFactoryControllerSC.K_CELL;
            if (p.equals("iron_ingot") || p.equals("ingot_magnesium") || p.equals("magnesium_ingot")) {
                return BlockEntityFactoryControllerSC.K_BLAST;
            }
            if (p.contains("ore") || p.startsWith("raw_") || p.equals("coal") || p.equals("charcoal")) {
                return BlockEntityFactoryControllerSC.K_CRUSHER;
            }
            if (p.startsWith("crushed_")) {
                return switch (advLine) {
                    case BlockEntityFactoryControllerSC.LINE_MAGNESIUM -> BlockEntityFactoryControllerSC.K_KILN;
                    case BlockEntityFactoryControllerSC.LINE_ALUMINIUM, BlockEntityFactoryControllerSC.LINE_TITANIUM ->
                            BlockEntityFactoryControllerSC.K_CENTRIFUGE;
                    default -> BlockEntityFactoryControllerSC.K_WASHER;
                };
            }
            if (p.startsWith("purified_") || p.startsWith("washed_")) return BlockEntityFactoryControllerSC.K_CENTRIFUGE;
            if (p.startsWith("dust_")) {
                return switch (advLine) {
                    case BlockEntityFactoryControllerSC.LINE_MAGNESIUM, BlockEntityFactoryControllerSC.LINE_ALUMINIUM ->
                            BlockEntityFactoryControllerSC.K_CELL;
                    case BlockEntityFactoryControllerSC.LINE_TITANIUM -> BlockEntityFactoryControllerSC.K_REACTOR;
                    case BlockEntityFactoryControllerSC.LINE_STEEL -> BlockEntityFactoryControllerSC.K_BLAST;
                    default -> BlockEntityFactoryControllerSC.K_FURNACE;
                };
            }
            return BlockEntityFactoryControllerSC.K_CRUSHER;
        }

        private ItemStack resolveCrushOutput(ItemStack in) {
            var input = new SingleRecipeInput(in);
            for (var h : crusherRecipes) {
                if (h.value().matches(input, level)) return h.value().primaryOutput().copyWithCount(1);
            }
            var dyn = com.sc.recipe.DynamicCrusherCompatSC.findRecipe(level, in);
            if (dyn != null && dyn.value().matches(input, level)) {
                return dyn.value().primaryOutput().copyWithCount(1);
            }
            return ItemStack.EMPTY;
        }

        private ItemStack resolveMachineOutput(MachineType mt, ItemStack in) {
            List<RecipeHolder<MachineRecipe>> list = cachedByMachine.get(mt);
            if (list == null) return ItemStack.EMPTY;
            for (var h : list) {
                var r = h.value();
                if (r.itemInputs().isEmpty() || r.itemOutputs().isEmpty()) continue;
                if (r.itemInputs().get(0).ingredient().test(in)) {
                    return r.itemOutputs().get(0).copyWithCount(1);
                }
            }
            return ItemStack.EMPTY;
        }

        private int classifyItemStage(ItemStack st) {
            String path = id(st);
            if (ores) {
                if (path.startsWith("purified_") || path.startsWith("washed_")) return 2;
                if (path.startsWith("crushed_") || path.contains("crushed")) return 1;
                if (path.startsWith("dust_") || path.contains("dust")) return 3;
                if (path.contains("ore") || path.startsWith("raw_")) return 0;
                return installed.contains(MachineType.CRUSHER) ? 0 : 3;
            }
            for (var h : recipes) {
                for (var req : h.value().itemInputs()) {
                    if (req.ingredient().test(st)) return stageFor(kind, h.value().machineType());
                }
            }
            return 0;
        }
    }
}
