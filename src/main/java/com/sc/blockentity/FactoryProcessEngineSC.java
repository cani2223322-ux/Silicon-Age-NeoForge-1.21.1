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

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    private static boolean hot(MachineType t) {
        return t == MachineType.STEPPER || t == MachineType.STEPPER_EV || t == MachineType.ION_IMPLANTER;
    }

    private static final class Engine {
        final BlockEntityFactoryControllerSC ctl;
        final ServerLevel level;
        final PlantKind kind;
        final CompoundTag data;
        final boolean ores, oresAdv, electronics, chemBasic, elecBasic;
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
            chemBasic = kind == PlantKind.CHEMISTRY;
            elecBasic = kind == PlantKind.ELECTRONICS;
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
            if (electronics) {
                ctl.promoteSpareTools();
            }
            var inv = ctl.getItemInventory();
            for (int i = 0; i < invSlots; i++) {
                boolean take = i < 12
                        || (i >= 24 && i < BlockEntityFactoryControllerSC.REAGENT_START && electronics)
                        || (i >= BlockEntityFactoryControllerSC.REAGENT_START
                                && i < BlockEntityFactoryControllerSC.SPARE_TOOL_START && oresAdv);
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
                    if (oresAdv && !isAdvRecipeAllowed(t, r, advLine)) continue;
                    if (oresAdv && t == MachineType.KILN && isCokeRecipe(r)
                            && countInWork("coke") + countInWork("dust_carbon") >= 16) continue;
                    int chemLine = chemBasic ? classifyChemRecipeLine(t, r) : -1;
                    if (chemBasic && !isChemRecipeAllowed(t, r, chemLine)) continue;
                    if (elecBasic && !isElecRecipeAllowed(t, r)) continue;
                    Plan p = new Plan(index, holder.id().toString(), r.ticks(), t);
                    p.advLine = advLine;
                    p.chemLine = chemLine;
                    p.elecNode = elecBasic ? elecNodeFor(t, r) : -1;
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
                        p.defected = true;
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

        private boolean isAdvRecipeAllowed(MachineType mt, MachineRecipe r, int line) {
            if (!oresAdv) return true;
            if (mt == MachineType.CHLOR_ALKALI_ELECTROLYZER) {
                // 1.7.10 ORES_ADV electrolyzer runs ONLY Mg electrolysis, Al electrolysis, and Brine (NaOH + Cl2)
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
                // 1.7.10 ORES_ADV chem reactor runs ONLY Titanium Tetrachloride (TiCl4)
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
            if (mt == MachineType.WIRE_SAW && ctl.isElecOrderDone()) return false;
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
            return ctl.isLineEnabled(line) && target > 0 && ctl.getChemLineFluidMb(line) < target * 1000;
        }

        private static String fluidPath(FluidStack fs) {
            return fs.isEmpty() ? "" : BuiltInRegistries.FLUID.getKey(fs.getFluid()).getPath();
        }

        private int chemFluidAmount(String path) {
            Fluid f = BuiltInRegistries.FLUID.get(SiliconAgeMod.id(path));
            return f == Fluids.EMPTY ? 0 : ctl.getFluidAmount(f);
        }

        private int classifyChemRecipeLine(MachineType mt, MachineRecipe r) {
            String fa = fluidPath(r.fluidOutputA());
            String fb = fluidPath(r.fluidOutputB());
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
            if (fa.equals("hydrogen")) {
                if (chemLineNeedsMore(2)) return 2;
                if (chemLineNeedsMore(4)) return 4;
                if (chemLineNeedsMore(6)) return 6;
                return 2;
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
                return false; // Cryogenic helium/krypton belongs to EV CHEMISTRY_ADV
            }
            if (mt == MachineType.REFINERY) {
                return fa.equals("photoresist") && chemLineNeedsMore(2);
            }
            if (mt == MachineType.CHEM_REACTOR) {
                return switch (fa) {
                    case "crude_oil" -> chemLineNeedsMore(2) && chemFluidAmount("crude_oil") < cap;
                    case "developer" -> chemLineNeedsMore(3);
                    case "hf" -> chemLineNeedsMore(4);
                    case "bcl3" -> chemLineNeedsMore(5);
                    case "hcl" -> chemLineNeedsMore(6);
                    case "heavy_water", "ash3", "ph3", "sihcl3", "ticl4" -> false;
                    default -> !r.itemInputs().isEmpty();
                };
            }
            if (mt == MachineType.CHLOR_ALKALI_ELECTROLYZER) {
                if (fa.equals("naoh") || fb.equals("chlorine")) {
                    boolean needNaoh = chemLineNeedsMore(3)
                            || ((chemLineNeedsMore(2) || chemLineNeedsMore(4) || chemLineNeedsMore(6))
                            && chemFluidAmount("naoh") < 1000 && chemFluidAmount("hydrogen") < cap);
                    boolean needCl = chemLineNeedsMore(5) || chemLineNeedsMore(6);
                    return (needNaoh && chemFluidAmount("naoh") < ctl.getTankCapacityMb())
                            || (needCl && chemFluidAmount("chlorine") < ctl.getTankCapacityMb());
                }
                if (fa.equals("hydrogen")) {
                    boolean needH2 = chemLineNeedsMore(2) || chemLineNeedsMore(4) || chemLineNeedsMore(6);
                    return (needH2 && chemFluidAmount("hydrogen") < cap)
                            || (fb.equals("oxygen") && chemLineNeedsMore(0) && stageCounts[0] == 0);
                }
                if (fa.equals("fluorine")) {
                    return chemLineNeedsMore(4) && chemFluidAmount("fluorine") < cap;
                }
                return false;
            }
            return true;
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

        boolean crush(int index) {
            for (int i = 0; i < invSlots; i++) {
                if (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START) continue;
                if (i >= BlockEntityFactoryControllerSC.REAGENT_START && !oresAdv) continue;
                ItemStack st = stock.get(i);
                if (st.isEmpty()) continue;
                String path = id(st);
                // Ore factories turn ores into ingots — never crush finished ingots (e.g. iron for Steel, Mg for Titanium) back into dust!
                if (isFinishedIngot(path)) continue;
                if (oresAdv) {
                    if (path.equals("coal") || path.equals("charcoal")) {
                        if (!advLineActive(BlockEntityFactoryControllerSC.LINE_STEEL)
                                && !advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM)) {
                            continue;
                        }
                        if (countInWork("dust_carbon") + countInWork("coke") >= 16) continue;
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

        private boolean hasCarbonFeedstock() {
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
            if (chemFluidAmount("ticl4") > 0) return true;
            for (int i = 0; i < stock.size(); i++) {
                if (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START) continue;
                ItemStack s = stock.get(i);
                if (s.isEmpty()) continue;
                String p = id(s);
                if (p.contains("ilmenite") || p.contains("rutile")
                        || p.equals("crushed_ore_titanium") || p.equals("dust_titanium")) {
                    return true;
                }
            }
            return false;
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
                if (name.equals("silicon_material_die") || name.equals("die")) {
                    return kind == PlantKind.ELECTRONICS_ADV
                            && !ctl.isLineEnabled(0) && hasDownstreamRecipe(item, source);
                }
                boolean candidate = name.endsWith("_wafer") || name.startsWith("lead_frame")
                        || name.equals("compound") || name.equals("ceramic_package");
                return candidate && hasDownstreamRecipe(item, source);
            }
            if (!ores) {
                // Chemistry: keep intermediates in buffer if another installed machine can consume them
                return hasDownstreamRecipe(item, source);
            }
            if (oresAdv) {
                // Keep carbon dust / coke inside internal work buffer when Steel/Titanium need them
                if ((name.equals("dust_carbon") || name.equals("coke"))
                        && (advLineActive(BlockEntityFactoryControllerSC.LINE_STEEL)
                        || advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM))
                        && countInWork("dust_carbon") + countInWork("coke") < 16) {
                    return true;
                }
                // Magnesium ingots go straight to Output unless Titanium actually has ilmenite/TiCl4 waiting!
                if (name.equals("ingot_magnesium") || name.equals("magnesium_ingot")) {
                    return advLineActive(BlockEntityFactoryControllerSC.LINE_TITANIUM)
                            && hasTitaniumFeedstock()
                            && countInWork(name) < 16;
                }
                // Iron ingots go straight to Output unless Steel is active AND carbon is available!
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
                    new SingleRecipeInput(item), level).isPresent();
        }

        void publishTelemetry(int activeStage, int activePct, ItemStack activeSample, boolean runningNow) {
            publishTelemetry(activeStage, activePct, activeSample, runningNow, -1, -1, -1, -1, 0);
        }

        void publishTelemetry(int activeStage, int activePct, ItemStack activeSample, boolean runningNow,
                              int activeKind, int activeAdvLine, int activeChemLine, int activeElecNode, long activeEuPerTick) {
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
            boolean hasLithium = false, hasCatalyst = false;
            for (int i = 0; i < stock.size(); i++) {
                ItemStack st = stock.get(i);
                if (st.isEmpty() || (i >= 12 && i < BlockEntityFactoryControllerSC.REAGENT_START)) continue;
                String p = id(st);
                if (p.equals("coal") || p.equals("charcoal") || p.equals("dust_carbon") || p.equals("coal_coke")) hasCoal = true;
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
                        } else if (runningNow && activeChemLine == l) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_WORK;
                            needEu = Math.max(needEu, 32 * Math.max(1, speed));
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
                        } else if (runningNow) {
                            cStates[l] = BlockEntityFactoryControllerSC.C_QUEUE;
                        } else {
                            cStates[l] = BlockEntityFactoryControllerSC.C_WAIT;
                        }
                    }
                }
                ctl.updateChemTelemetry(cStates, needEu);
            }

            if (elecBasic) {
                int[] nProg = new int[BlockEntityFactoryControllerSC.ELEC_NODES];
                int[] nQueue = new int[BlockEntityFactoryControllerSC.ELEC_NODES];
                boolean[] nRun = new boolean[BlockEntityFactoryControllerSC.ELEC_NODES];
                if (activeElecNode >= 0 && activeElecNode < BlockEntityFactoryControllerSC.ELEC_NODES) {
                    nProg[activeElecNode] = Math.clamp(activePct, 0, 100);
                    nRun[activeElecNode] = runningNow;
                }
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
            final Set<Fluid> chemSpillable = new HashSet<>();
            ItemStack sampleInput = ItemStack.EMPTY;
            int advLine = -1;
            int chemLine = -1;
            int elecNode = -1;
            boolean defected = false;
            int catalyst = data.getInt(CAT);
            long eu = 8;

            Plan(int index, String recipe, int ticks, MachineType type) {
                this.index = index;
                this.ticks = ticks;
                this.type = type;
                key = index + "/" + recipe;
                long seed = ctl.getBlockPos().asLong()
                        ^ (data.getLong(SEQ) * 0x9E3779B97F4A7C15L)
                        ^ ((long) key.hashCode() << 32);
                seed = (seed ^ (seed >>> 30)) * 0xBF58476D1CE4E5B9L;
                seed = (seed ^ (seed >>> 27)) * 0x94D049BB133111EBL;
                seed ^= (seed >>> 31);
                random = RandomSource.create(seed);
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
                    // In ORES_ADV Titanium chain, let Crusher double ilmenite and Centrifuge make dust_titanium before Chem Reactor consumes it!
                    if (oresAdv && type == MachineType.CHEM_REACTOR) {
                        String sp = id(stack);
                        if (installed.contains(MachineType.CRUSHER) && sp.contains("ilmenite")) continue;
                        if (installed.contains(MachineType.CENTRIFUGE) && sp.equals("crushed_ore_titanium")) continue;
                    }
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
                String fp = BuiltInRegistries.FLUID.getKey(fluid).getPath();
                // 1.7.10 HV Chemical Plant ignores trace EV deuterium byproduct from dry halite electrolysis
                if (chemBasic && secondary && fp.equals("deuterium")) return;
                gain.merge(fluid, f.getAmount(), Integer::sum);
                if (secondary || fp.equals("naoh"))
                    disposable.add(fluid);
                if (chemBasic) {
                    if ((fp.equals("oxygen") && ctl.isChemSpillEnabled(0))
                            || (fp.equals("argon") && ctl.isChemSpillEnabled(1))
                            || (fp.equals("naoh") && ctl.isChemSpillEnabled(2))
                            || (fp.equals("chlorine") && ctl.isChemSpillEnabled(3))) {
                        chemSpillable.add(fluid);
                    }
                }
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
                    boolean canSpill = (ctl.hasDisposalTank() && disposable.contains(f))
                            || chemSpillable.contains(f);
                    if (!canSpill) return false;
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
                boolean spillPlates = chemBasic && ctl.isChemSpillEnabled(4);
                if (!ctl.insertOutputStacks(out, true)) {
                    if (!spillPlates) {
                        ctl.markOutputFull();
                        return false;
                    }
                }
                int progress = key.equals(data.getString(JOB)) ? data.getInt(PROG) : 0;
                int advance = Math.min(speed, ticks - Math.clamp(progress, 0, Math.max(0, ticks - 1)));
                int stIdx = stageFor(kind, type);
                int kIdx = BlockEntityFactoryControllerSC.advKindFor(type);
                long euTick = eu * advance;
                if (!ctl.spendEnergy(euTick)) {
                    publishTelemetry(stIdx, ticks > 0 ? progress * 100 / ticks : 0, sampleInput, false, kIdx, advLine, chemLine, elecNode, euTick);
                    return false;
                }
                data.putString(JOB, key);
                int nextProg = progress + advance;
                data.putInt(PROG, nextProg);
                ctl.setChanged();
                if (nextProg < ticks) {
                    publishTelemetry(stIdx, ticks > 0 ? nextProg * 100 / ticks : 100, sampleInput, true, kIdx, advLine, chemLine, elecNode, euTick);
                    return true;
                }
                var inv = ctl.getItemInventory();
                for (int i = 0; i < invSlots; i++)
                    if ((i < 12 || (i >= 24 && i < BlockEntityFactoryControllerSC.SPARE_TOOL_START))
                            && !ItemStack.matches(stock.get(i), items.get(i)))
                        inv.setStackInSlot(i, items.get(i));
                if (electronics) {
                    ctl.promoteSpareTools();
                }
                ListTag work = new ListTag();
                for (int i = invSlots; i < items.size(); i++)
                    if (!items.get(i).isEmpty()) work.add(items.get(i).save(level.registryAccess()));
                data.put(WORK, work);
                cost.forEach((f, amount) -> ctl.drainFluid(f, amount, false));
                gain.forEach((f, amount) -> { if (amount > 0) ctl.fillFluid(f, amount, false); });
                if (!ctl.insertOutputStacks(out, false) && spillPlates) {
                    for (ItemStack o : out) {
                        ctl.insertOutputStacks(List.of(o), false);
                    }
                }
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
                if (elecBasic) {
                    if (defected) {
                        ctl.recordElecLost(1);
                    } else {
                        int dies = 0;
                        for (var o : out) {
                            String p = id(o);
                            if (p.equals("silicon_material_die") || p.equals("die")) dies += o.getCount();
                        }
                        if (dies > 0) ctl.recordElecMade(dies);
                    }
                }
                data.putInt(CAT, catalyst);
                data.putInt(PROG, 0);
                data.putLong(SEQ, data.getLong(SEQ) + 1);
                data.putInt(CURSOR, index + 1);
                ctl.addProcessed(1L);
                ctl.setChanged();
                publishTelemetry(stIdx, 100, sampleInput, true, kIdx, advLine, chemLine, elecNode, euTick);
                return true;
            }
        }
    }
}
