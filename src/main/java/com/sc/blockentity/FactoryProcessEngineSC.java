package com.sc.blockentity;

import com.sc.SiliconAgeMod;
import com.sc.item.ItemToolSC;
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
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
import net.neoforged.neoforge.fluids.FluidStack;

public final class FactoryProcessEngineSC {
    private static final String PROG = "scPlantProg", WORK = "scPlantWork";
    private static final String CAT = "scChemCat", SEQ = "scPlantSeq";
    private static final String JOB = "scPlantJob", CURSOR = "scPlantCursor";
    private static final int BUFFER_LIMIT = 128;

    // Cache sorted recipe lists per RecipeManager to avoid re-sorting 2,000+ recipes 20 times/sec!
    private static volatile RecipeManager cachedManager;
    private static volatile List<RecipeHolder<MachineRecipe>> cachedMachineRecipes = List.of();
    private static volatile List<RecipeHolder<CrusherRecipe>> cachedCrusherRecipes = List.of();

    private static void ensureRecipeCache(RecipeManager rm) {
        if (cachedManager == rm) return;
        cachedMachineRecipes = rm.getAllRecipesFor(MachineRecipe.TYPE_INSTANCE)
                .stream()
                .sorted(Comparator.<RecipeHolder<MachineRecipe>>comparingInt(
                        r -> r.value().specificity()).reversed().thenComparing(r -> r.id().toString()))
                .toList();
        cachedCrusherRecipes = rm.getAllRecipesFor(CrusherRecipe.TYPE_INSTANCE)
                .stream()
                .sorted(Comparator.comparing(r -> r.id().toString()))
                .toList();
        cachedManager = rm;
    }

    private FactoryProcessEngineSC() {}

    public static void installHook() {
        BlockEntityFactoryControllerSC.processTicker = FactoryProcessEngineSC::tickPlant;
    }

    private static boolean tickPlant(ServerLevel level, BlockEntityFactoryControllerSC ctl) {
        Engine eng = new Engine(ctl, level);
        if (ctl.getStations().isEmpty()) {
            eng.publishTelemetry(-1, 0, ItemStack.EMPTY, false);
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
                default -> 3; // ELECTRIC_FURNACE, INDUCTION_FURNACE, KILN, BLAST_FURNACE, etc.
            };
            case CHEMISTRY, CHEMISTRY_ADV -> switch (type) {
                case AIR_SEPARATOR -> 0;
                case CHLOR_ALKALI_ELECTROLYZER -> 1;
                case CHEM_REACTOR -> 2;
                default -> 3; // REFINERY
            };
            case ELECTRONICS, ELECTRONICS_ADV -> switch (type) {
                case WIRE_SAW, ROLLING_MACHINE, KILN -> 0;
                case OXIDATION_FURNACE, PHOTORESIST_COATER, CHEM_REACTOR -> 1;
                case STEPPER, STEPPER_EV, EUV_LITHOGRAPH, ETCHING_BATH, ION_IMPLANTER -> 2;
                default -> 3; // SPUTTERER, DICING_SAW, PACKAGER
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

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    private static boolean hot(MachineType t) {
        return t == MachineType.STEPPER || t == MachineType.ION_IMPLANTER;
    }

    private static final class Engine {
        final BlockEntityFactoryControllerSC ctl;
        final ServerLevel level;
        final PlantKind kind;
        final CompoundTag data;
        final boolean ores, oresAdv, electronics;
        final int invSlots = BlockEntityFactoryControllerSC.TOTAL_SLOTS;
        final List<ItemStack> stock = new ArrayList<>();
        final List<RecipeHolder<MachineRecipe>> recipes;
        final List<RecipeHolder<CrusherRecipe>> crusherRecipes;
        final Set<MachineType> installed = EnumSet.noneOf(MachineType.class);
        final int[] stageCounts = new int[BlockEntityFactoryControllerSC.STAGES];
        final int[] kindCounts = new int[BlockEntityFactoryControllerSC.ADV_KINDS];
        final int heat;
        int speed = 1;

        Engine(BlockEntityFactoryControllerSC ctl, ServerLevel level) {
            this.ctl = ctl;
            this.level = level;
            kind = ctl.getPlantKind();
            data = ctl.getPersistentData();
            ores = kind == PlantKind.ORES || kind == PlantKind.ORES_ADV;
            oresAdv = kind == PlantKind.ORES_ADV;
            electronics = kind == PlantKind.ELECTRONICS || kind == PlantKind.ELECTRONICS_ADV;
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
                speed += Math.max(0, s.overclockers());
                if (hot(s.type())) h++;
            }
            heat = h;
            var inv = ctl.getItemInventory();
            for (int i = 0; i < invSlots; i++) {
                boolean take = i < 12
                        || (i >= 24 && i < BlockEntityFactoryControllerSC.REAGENT_START && electronics)
                        || (i >= BlockEntityFactoryControllerSC.REAGENT_START && oresAdv);
                stock.add(take ? inv.getStackInSlot(i).copy() : ItemStack.EMPTY);
            }
            ListTag list = data.getList(WORK, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++)
                ItemStack.parse(level.registryAccess(), list.getCompound(i)).ifPresent(stock::add);
            ensureRecipeCache(level.getRecipeManager());
            recipes = cachedMachineRecipes.stream()
                    .filter(r -> installed.contains(r.value().machineType()))
                    .toList();
            crusherRecipes = installed.contains(MachineType.CRUSHER)
                    ? cachedCrusherRecipes : List.of();
        }

        boolean run() {
            var stations = ctl.getStations();
            int start = Math.floorMod(data.getInt(CURSOR), stations.size());
            for (int n = 0; n < stations.size(); n++) {
                int index = (start + n) % stations.size();
                var s = stations.get(index);
                MachineType t = s.type();
                if (!installed.contains(t)) continue;
                if (t == MachineType.ORE_WASHER && ctl.getFluidAmount(Fluids.WATER) < 1000) {
                    if (hasWasherWork()) ctl.markWaterMissing();
                    continue;
                }
                if (t == MachineType.CRUSHER && crush(index)) return true;
                if ((t == MachineType.ELECTRIC_FURNACE || t == MachineType.INDUCTION_FURNACE)
                        && smelt(index)) return true;
                for (var holder : recipes) {
                    var r = holder.value();
                    if (r.machineType() != t) continue;
                    int advLine = oresAdv ? classifyAdvRecipeLine(t, r) : -1;
                    if (oresAdv && !isAdvRecipeAllowed(t, advLine)) continue;
                    Plan p = new Plan(index, holder.id().toString(), r.ticks(), t);
                    p.advLine = advLine;
                    if (!p.match(r, 0, new boolean[stock.size()])) continue;
                    p.consume(r.fluidInputA());
                    p.consume(r.fluidInputB());
                    if (t == MachineType.ORE_WASHER)
                        p.cost.merge(Fluids.WATER, 1000, Math::max);
                    float defect = t == MachineType.BLAST_FURNACE ? 0 : r.defectChance();
                    if (electronics) {
                        defect *= 0.5F;
                        if (hot(t) && s.heatSinks() == 0 && ctl.getRadiatorCount() < 2 * heat)
                            defect *= 2;
                    }
                    if (p.random.nextFloat() < defect) {
                        var scrap = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                                SiliconAgeMod.MODID, "dust_scrap"));
                        p.out.add(new ItemStack(scrap));
                    } else {
                        for (var item : r.itemOutputs()) p.route(item);
                        for (var b : r.byproducts())
                            if (p.random.nextFloat() < b.chance()) p.out.add(b.stack().copy());
                        p.produce(r.fluidOutputA(), false);
                        p.produce(r.fluidOutputB(), true);
                    }
                    if (p.execute()) return true;
                }
            }
            publishTelemetry(-1, 0, ItemStack.EMPTY, false);
            return false;
        }

        private boolean hasWasherWork() {
            for (int i = 0; i < stock.size(); i++) {
                ItemStack st = stock.get(i);
                if (st.isEmpty()) continue;
                for (var h : recipes) {
                    if (h.value().machineType() != MachineType.ORE_WASHER) continue;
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
            if (p.contains("magnesite") || p.contains("magnesium") || p.equals("dust_mgo")) {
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
                int l = classifyAdvItemLine(out);
                if (l != BlockEntityFactoryControllerSC.LINE_ORES) return l;
            }
            if (!r.fluidOutputA().isEmpty()) {
                String fp = BuiltInRegistries.FLUID.getKey(r.fluidOutputA().getFluid()).getPath();
                if (fp.contains("chlorine") || fp.contains("ticl4")) {
                    return BlockEntityFactoryControllerSC.LINE_TITANIUM;
                }
            }
            if (!r.fluidInputA().isEmpty()) {
                String fp = BuiltInRegistries.FLUID.getKey(r.fluidInputA().getFluid()).getPath();
                if (fp.contains("chlorine") || fp.contains("ticl4")) {
                    return BlockEntityFactoryControllerSC.LINE_TITANIUM;
                }
            }
            if (mt == MachineType.KILN) return BlockEntityFactoryControllerSC.LINE_MAGNESIUM;
            if (mt == MachineType.CHEM_REACTOR) return BlockEntityFactoryControllerSC.LINE_TITANIUM;
            if (mt == MachineType.BLAST_FURNACE) return BlockEntityFactoryControllerSC.LINE_STEEL;
            return BlockEntityFactoryControllerSC.LINE_ORES;
        }

        private boolean isAdvRecipeAllowed(MachineType mt, int line) {
            if (!oresAdv) return true;
            if (mt == MachineType.ORE_WASHER) {
                return advLineActive(BlockEntityFactoryControllerSC.LINE_ORES);
            }
            if (mt == MachineType.CENTRIFUGE) {
                return advLineActive(line) || advLineActive(BlockEntityFactoryControllerSC.LINE_ORES);
            }
            return advLineActive(line);
        }

        boolean crush(int index) {
            for (int i = 0; i < invSlots; i++) {
                if (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START) continue;
                if (i >= BlockEntityFactoryControllerSC.REAGENT_START && !oresAdv) continue;
                ItemStack st = stock.get(i);
                if (st.isEmpty()) continue;
                if (oresAdv) {
                    String path = id(st);
                    if (path.equals("coal") || path.equals("charcoal")) {
                        if (!advLineActive(BlockEntityFactoryControllerSC.LINE_STEEL)
                                && !advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM)) {
                            continue;
                        }
                        if (countInWork("dust_carbon") >= 16) continue;
                    } else {
                        int itemLine = classifyAdvItemLine(st);
                        if (!advLineActive(itemLine) && !advLineActive(BlockEntityFactoryControllerSC.LINE_ORES)) {
                            continue;
                        }
                    }
                }
                var input = new SingleRecipeInput(st);
                var matched = false;
                for (var h : crusherRecipes) {
                    var r = h.value();
                    if (!r.matches(input, level)) continue;
                    matched = true;
                    Plan p = new Plan(index, h.id().toString(), r.ticks(), MachineType.CRUSHER);
                    p.advLine = oresAdv ? classifyAdvItemLine(st) : -1;
                    p.sampleInput = st.copyWithCount(1);
                    p.eu = r.euPerTick();
                    p.items.get(i).shrink(r.inputCount());
                    p.route(r.primaryOutput());
                    if (p.random.nextFloat() < (kind == PlantKind.ORES_ADV ? .20F : .10F))
                        p.route(r.primaryOutput().copyWithCount(1));
                    if (!r.secondaryOutput().isEmpty() && p.random.nextFloat() < r.secondaryChance())
                        p.out.add(r.secondaryOutput());
                    if (p.execute()) return true;
                }
                if (!matched) {
                    var dyn = com.sc.recipe.DynamicCrusherCompatSC.findRecipe(level, st);
                    if (dyn != null && dyn.value().matches(input, level)) {
                        var r = dyn.value();
                        Plan p = new Plan(index, dyn.id().toString(), r.ticks(), MachineType.CRUSHER);
                        p.advLine = oresAdv ? classifyAdvItemLine(st) : -1;
                        p.sampleInput = st.copyWithCount(1);
                        p.eu = r.euPerTick();
                        p.items.get(i).shrink(r.inputCount());
                        p.route(r.primaryOutput());
                        if (p.random.nextFloat() < (kind == PlantKind.ORES_ADV ? .20F : .10F))
                            p.route(r.primaryOutput().copyWithCount(1));
                        if (!r.secondaryOutput().isEmpty() && p.random.nextFloat() < r.secondaryChance())
                            p.out.add(r.secondaryOutput());
                        if (p.execute()) return true;
                    }
                }
            }
            return false;
        }

        private int countInWork(String path) {
            int sum = 0;
            for (int i = invSlots; i < stock.size(); i++) {
                ItemStack s = stock.get(i);
                if (!s.isEmpty() && id(s).equals(path)) sum += s.getCount();
            }
            return sum;
        }

        /**
         * Returns true if this item should be processed by an earlier ore stage (Crusher / Washer / Centrifuge)
         * that is installed and within lastStage — even if water is temporarily missing (strict queue rule!).
         */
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

        boolean smelt(int index) {
            if (oresAdv && !advLineActive(BlockEntityFactoryControllerSC.LINE_ORES)) return false;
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
                Plan p = new Plan(index, h.id().toString(), h.value().getCookingTime(),
                        ctl.getStations().get(index).type());
                p.advLine = BlockEntityFactoryControllerSC.LINE_ORES;
                p.sampleInput = st.copyWithCount(1);
                p.items.get(k).shrink(1);
                p.out.add(h.value().assemble(input, level.registryAccess()));
                if (p.execute()) return true;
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

        /**
         * Strict queue rule: if a downstream stage is installed and within lastStage,
         * intermediate outputs MUST stay in the internal work buffer (never dumped to output!),
         * even if water is temporarily absent or the next machine is busy.
         */
        boolean intermediate(ItemStack item, MachineType source) {
            String name = id(item);
            if (electronics) {
                if (name.equals("die")) return kind == PlantKind.ELECTRONICS_ADV
                        && !ctl.isLineEnabled(0) && hasDownstreamRecipe(item, source);
                boolean candidate = name.endsWith("_wafer") || name.startsWith("lead_frame")
                        || name.equals("compound") || name.equals("ceramic_package");
                return candidate && hasDownstreamRecipe(item, source);
            }
            if (!ores) {
                // Chemistry: keep intermediates in buffer if another installed machine can consume them
                return hasDownstreamRecipe(item, source);
            }
            if (oresAdv) {
                // Keep carbon dust and magnesium ingots inside internal work buffer when Steel/Titanium need them
                if (name.equals("dust_carbon")
                        && (advLineActive(BlockEntityFactoryControllerSC.LINE_STEEL)
                        || advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM))
                        && countInWork("dust_carbon") < 16) {
                    return true;
                }
                if ((name.equals("ingot_magnesium") || name.equals("magnesium_ingot"))
                        && advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM)
                        && countInWork(name) < 32) {
                    return true;
                }
                if (name.equals("iron_ingot")
                        && advLineActive(BlockEntityFactoryControllerSC.LINE_STEEL)
                        && countInWork("iron_ingot") < 32) {
                    return true;
                }
            }
            int srcStage = oreStage(source);
            for (var h : recipes) {
                var r = h.value();
                MachineType next = r.machineType();
                if (next == source || oreStage(next) <= srcStage) continue;
                if (kind == PlantKind.ORES && oreStage(next) > ctl.getLastStage()) continue;
                if (oresAdv && !isAdvRecipeAllowed(next, classifyAdvRecipeLine(next, r))) continue;
                for (var req : r.itemInputs())
                    if (req.ingredient().test(item)) return true;
            }
            return srcStage < 3 && ctl.getLastStage() >= 3
                    && (!oresAdv || advLineActive(BlockEntityFactoryControllerSC.LINE_ORES))
                    && (installed.contains(MachineType.ELECTRIC_FURNACE)
                    || installed.contains(MachineType.INDUCTION_FURNACE))
                    && level.getRecipeManager().getRecipeFor(RecipeType.SMELTING,
                    new SingleRecipeInput(item), level).isPresent();
        }

        void publishTelemetry(int activeStage, int activePct, ItemStack activeSample, boolean runningNow) {
            publishTelemetry(activeStage, activePct, activeSample, runningNow, -1, -1, 0);
        }

        void publishTelemetry(int activeStage, int activePct, ItemStack activeSample, boolean runningNow,
                              int activeKind, int activeAdvLine, long activeEuPerTick) {
            int[] progress = new int[4];
            int[] queue = new int[4];
            boolean[] running = new boolean[4];
            ItemStack[] samples = {
                    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
            };

            if (activeStage >= 0 && activeStage < 4) {
                progress[activeStage] = Math.clamp(activePct, 0, 100);
                running[activeStage] = runningNow;
                if (!activeSample.isEmpty()) {
                    samples[activeStage] = activeSample.copyWithCount(1);
                }
            }

            // Estimate per-stage queue from input slots & internal work buffer
            int[] kQueue = new int[BlockEntityFactoryControllerSC.ADV_KINDS];
            int[] lineStock = new int[BlockEntityFactoryControllerSC.ADV_LINES];
            boolean hasCoal = false, hasHalite = false, hasMg = false, hasIron = false;
            for (int i = 0; i < stock.size(); i++) {
                ItemStack st = stock.get(i);
                if (st.isEmpty() || (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START)) continue;
                String p = id(st);
                if (p.equals("coal") || p.equals("charcoal") || p.equals("dust_carbon") || p.equals("coal_coke")) hasCoal = true;
                if (p.contains("halite") || p.equals("salt")) hasHalite = true;
                if (p.equals("ingot_magnesium") || p.equals("magnesium_ingot") || p.contains("magnesite")) hasMg = true;
                if (p.equals("iron_ingot") || p.contains("iron_ore") || p.contains("raw_iron")) hasIron = true;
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
            // Output sample for conveyor exit (index 4)
            var inv = ctl.getItemInventory();
            for (int i = 12; i < 24; i++) {
                ItemStack st = inv.getStackInSlot(i);
                if (!st.isEmpty()) {
                    samples[4] = st.copyWithCount(1);
                    break;
                }
            }

            // 1.7.10-style stage follow: derive transformed downstream samples for ore plants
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

            // Detect bottleneck (stage with largest waiting queue among installed stages)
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
                int[] kProg = new int[BlockEntityFactoryControllerSC.ADV_KINDS];
                boolean[] kRun = new boolean[BlockEntityFactoryControllerSC.ADV_KINDS];
                if (activeKind >= 0 && activeKind < BlockEntityFactoryControllerSC.ADV_KINDS) {
                    kProg[activeKind] = Math.clamp(activePct, 0, 100);
                    kRun[activeKind] = runningNow;
                }
                int[] lStates = new int[BlockEntityFactoryControllerSC.ADV_LINES];
                boolean hasWater = ctl.getFluidAmount(Fluids.WATER) >= 1000;
                int naohAmt = ctl.getFluidAmount(BuiltInRegistries.FLUID.get(SiliconAgeMod.id("naoh")));
                boolean lyeFull = !ctl.hasDisposalTank() && naohAmt + 1000 > ctl.getTankCapacityMb();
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
                        if (runningNow && activeAdvLine == l) {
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
                        } else if (l == BlockEntityFactoryControllerSC.LINE_TITANIUM && lyeFull) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_LYE;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_TITANIUM && !hasWater && lineStock[l] > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_WATER;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_TITANIUM && !hasHalite && lineStock[l] > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_HALITE;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_TITANIUM && !hasCoal && lineStock[l] > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_COAL;
                        } else if (l == BlockEntityFactoryControllerSC.LINE_TITANIUM && !hasMg && lineStock[l] > 0) {
                            lStates[l] = BlockEntityFactoryControllerSC.L_NO_MAGNESIUM;
                        } else {
                            lStates[l] = BlockEntityFactoryControllerSC.L_IDLE;
                        }
                    }
                    if (lStates[l] == BlockEntityFactoryControllerSC.L_WORK
                            || lStates[l] == BlockEntityFactoryControllerSC.L_FOR_TITANIUM) {
                        needEu = Math.max(needEu, (l == BlockEntityFactoryControllerSC.LINE_TITANIUM ? 96 : 32) * Math.max(1, speed));
                    }
                }
                ctl.updateAdvTelemetry(kindCounts, kProg, kQueue, kRun, lStates, needEu);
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
            for (var h : recipes) {
                var r = h.value();
                if (r.machineType() != mt || r.itemInputs().isEmpty() || r.itemOutputs().isEmpty()) continue;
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

        final class Plan {
            final int index, ticks;
            final String key;
            final MachineType type;
            final RandomSource random;
            final List<ItemStack> items = new ArrayList<>(), out = new ArrayList<>();
            final Map<Fluid, Integer> cost = new LinkedHashMap<>(), gain = new LinkedHashMap<>();
            final Set<Fluid> disposable = new HashSet<>();
            ItemStack sampleInput = ItemStack.EMPTY;
            int advLine = -1;
            int catalyst = data.getInt(CAT);
            long eu = 8;

            Plan(int index, String recipe, int ticks, MachineType type) {
                this.index = index;
                this.ticks = ticks;
                this.type = type;
                key = index + "/" + recipe;
                random = RandomSource.create(ctl.getBlockPos().asLong() ^ data.getLong(SEQ)
                        ^ ((long) key.hashCode() << 32));
                for (var stack : stock) items.add(stack.copy());
            }

            boolean match(MachineRecipe r, int n, boolean[] used) {
                if (n == r.itemInputs().size()) return true;
                var req = r.itemInputs().get(n);
                for (int i = 0; i < stock.size(); i++) {
                    int k = slot(i);
                    var stack = stock.get(k);
                    if (used[k] || !req.test(stack, r.consumesToolsWhole())) continue;
                    boolean tool = stack.getItem() instanceof ItemToolSC;
                    if (k >= 24 && k < 32 && !tool) continue;
                    used[k] = true;
                    if (!match(r, n + 1, used)) { used[k] = false; continue; }
                    if (sampleInput.isEmpty() && !tool) sampleInput = stack.copyWithCount(1);
                    var copy = items.get(k);
                    if (tool && !r.consumesToolsWhole()) {
                        copy.setDamageValue(copy.getDamageValue() + 1);
                        if (copy.getDamageValue() >= copy.getMaxDamage()) copy.shrink(1);
                    } else if (type == MachineType.REFINERY && id(stack).equals("dust_platinum")) {
                        catalyst = (catalyst + 1) % 4;
                        if (catalyst == 0) copy.shrink(req.count());
                    } else copy.shrink(req.count());
                    return true;
                }
                return false;
            }

            void consume(FluidStack f) {
                if (!f.isEmpty()) cost.merge(f.getFluid(), f.getAmount(), Integer::sum);
            }

            void produce(FluidStack f, boolean secondary) {
                if (f.isEmpty()) return;
                Fluid fluid = f.getFluid();
                gain.merge(fluid, f.getAmount(), Integer::sum);
                if (secondary || BuiltInRegistries.FLUID.getKey(fluid).getPath().equals("naoh"))
                    disposable.add(fluid);
            }

            void route(ItemStack stack) {
                if (!intermediate(stack, type)) { out.add(stack.copy()); return; }
                ItemStack left = stack.copy();
                for (int i = invSlots; i < items.size() && !left.isEmpty(); i++) {
                    ItemStack dst = items.get(i);
                    if (!ItemStack.isSameItemSameComponents(dst, left)) continue;
                    int move = Math.min(left.getCount(), dst.getMaxStackSize() - dst.getCount());
                    dst.grow(move);
                    left.shrink(move);
                }
                if (!left.isEmpty()) items.add(left);
            }

            boolean execute() {
                for (var e : cost.entrySet()) {
                    if (ctl.getFluidAmount(e.getKey()) < e.getValue()) {
                        if (e.getKey() == Fluids.WATER && !sampleInput.isEmpty()) ctl.markWaterMissing();
                        return false;
                    }
                }
                int distinctAfterCost = ctl.getDistinctFluidCount();
                for (var e : cost.entrySet())
                    if (e.getValue() >= ctl.getFluidAmount(e.getKey()) && ctl.getFluidAmount(e.getKey()) > 0)
                        distinctAfterCost--;
                for (var e : gain.entrySet()) {
                    Fluid f = e.getKey();
                    int room = ctl.getTankCapacityMb() - ctl.getFluidAmount(f)
                            + cost.getOrDefault(f, 0);
                    if (e.getValue() <= room) continue;
                    if (!ctl.hasDisposalTank() || !disposable.contains(f)) return false;
                    e.setValue(Math.max(0, room));
                }
                int newSpecies = 0;
                for (var e : gain.entrySet()) {
                    if (e.getValue() <= 0) continue;
                    Fluid f = e.getKey();
                    int remainingBeforeFill = ctl.getFluidAmount(f) - cost.getOrDefault(f, 0);
                    if (remainingBeforeFill <= 0) newSpecies++;
                }
                if (distinctAfterCost + newSpecies > 24) return false;
                if (items.stream().skip(invSlots).filter(s -> !s.isEmpty()).count() > BUFFER_LIMIT)
                    return false;
                if (!ctl.insertOutputStacks(out, true)) {
                    ctl.markOutputFull();
                    return false;
                }
                int progress = key.equals(data.getString(JOB)) ? data.getInt(PROG) : 0;
                int advance = Math.min(speed, ticks - Math.clamp(progress, 0, Math.max(0, ticks - 1)));
                int stIdx = stageFor(kind, type);
                int kIdx = BlockEntityFactoryControllerSC.advKindFor(type);
                long euTick = eu * advance;
                if (!ctl.spendEnergy(euTick)) {
                    publishTelemetry(stIdx, ticks > 0 ? progress * 100 / ticks : 0, sampleInput, false, kIdx, advLine, euTick);
                    return false;
                }
                data.putString(JOB, key);
                int nextProg = progress + advance;
                data.putInt(PROG, nextProg);
                ctl.setChanged();
                if (nextProg < ticks) {
                    publishTelemetry(stIdx, ticks > 0 ? nextProg * 100 / ticks : 100, sampleInput, true, kIdx, advLine, euTick);
                    return true;
                }
                var inv = ctl.getItemInventory();
                for (int i = 0; i < invSlots; i++)
                    if ((i < 12 || i >= 24) && !ItemStack.matches(stock.get(i), items.get(i)))
                        inv.setStackInSlot(i, items.get(i));
                ListTag work = new ListTag();
                for (int i = invSlots; i < items.size(); i++)
                    if (!items.get(i).isEmpty()) work.add(items.get(i).save(level.registryAccess()));
                data.put(WORK, work);
                cost.forEach((f, amount) -> ctl.drainFluid(f, amount, false));
                gain.forEach((f, amount) -> { if (amount > 0) ctl.fillFluid(f, amount, false); });
                ctl.insertOutputStacks(out, false);
                if (oresAdv && advLine >= 0 && advLine < BlockEntityFactoryControllerSC.ADV_LINES) {
                    int producedCount = 0;
                    for (var o : out) {
                        if (advLine == BlockEntityFactoryControllerSC.LINE_ORES
                                || classifyAdvItemLine(o) == advLine) {
                            producedCount += o.getCount();
                        }
                    }
                    if (producedCount > 0) {
                        ctl.recordLineMade(advLine, producedCount);
                    } else if (type == MachineType.CRUSHER && advLine == BlockEntityFactoryControllerSC.LINE_ORES) {
                        ctl.recordLineMade(advLine, 1);
                    }
                }
                data.putInt(CAT, catalyst);
                data.putInt(PROG, 0);
                data.putLong(SEQ, data.getLong(SEQ) + 1);
                data.putInt(CURSOR, index + 1);
                ctl.addProcessed(1L);
                ctl.setChanged();
                publishTelemetry(stIdx, 100, sampleInput, true, kIdx, advLine, euTick);
                return true;
            }
        }
    }
}
