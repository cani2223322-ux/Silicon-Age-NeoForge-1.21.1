package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.fluid.SCFluidId;
import com.sc.init.SCContent1;
import com.sc.init.SCContent4;
import com.sc.machine.MachineType;
import com.sc.machine.SCToolType;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.recipe.CrusherRecipe;
import com.sc.recipe.MachineRecipe;
import com.sc.recipe.MachineRecipe.ChancedOutput;
import com.sc.recipe.MachineRecipe.CountedIngredient;
import com.sc.worldgen.OreEntry;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import static com.sc.fluid.SCFluidId.*;
import static com.sc.machine.MachineType.*;
import static com.sc.machine.SCToolType.*;
import static com.sc.material.Material.*;
import static com.sc.material.MaterialItemKind.*;
import static com.sc.material.SiliconMaterial.*;
import static com.sc.material.SimpleComponentId.*;

public final class SCPhase4ProcessRecipes {

    private static final Set<String> EXISTING_CRUSHING_IDS = Set.of(
            "crushing/copper_ores",
            "crushing/raw_copper",
            "crushing/cobblestone",
            "crushing/gravel"
    );

    private static final List<OreChain> ORE_CHAINS = List.of(
            new OreChain(OreEntry.CHALCOPYRITE, COPPER),
            new OreChain(OreEntry.CASSITERITE, TIN),
            new OreChain(OreEntry.GALENA, LEAD),
            new OreChain(OreEntry.SPHALERITE, ZINC),
            new OreChain(OreEntry.BAUXITE, ALUMINIUM),
            new OreChain(OreEntry.ILMENITE, TITANIUM),
            new OreChain(OreEntry.WOLFRAMITE, TUNGSTEN),
            new OreChain(OreEntry.ARGYRODITE, GERMANIUM),
            new OreChain(OreEntry.TANTALITE, TANTALUM),
            new OreChain(OreEntry.BADDELEYITE, ZIRCONIUM),
            new OreChain(OreEntry.SPERRYLITE, PLATINUM),
            new OreChain(OreEntry.MONAZITE, NEODYMIUM),
            new OreChain(OreEntry.SPODUMENE, LITHIUM)
    );

    private static final List<Target> TARGETS = List.of(
            new Target(COPPER, SPUTTER_TARGET_COPPER),
            new Target(ALUMINIUM, SPUTTER_TARGET_ALUMINIUM),
            new Target(TUNGSTEN, SPUTTER_TARGET_TUNGSTEN)
    );

    private static final List<PackageRecipe> PACKAGES = List.of(
            new PackageRecipe(1, LEAD_FRAME_3, TRANSISTOR),
            new PackageRecipe(2, LEAD_FRAME_16, MEMORY_CHIP),
            new PackageRecipe(4, LEAD_FRAME_40, CONTROLLER)
    );

    private final RecipeOutput output;
    private final Set<String> emittedIds = new HashSet<>();

    private SCPhase4ProcessRecipes(RecipeOutput output) {
        this.output = output;
    }

    public static void addProcessRecipes(RecipeOutput out) {
        SCPhase4ProcessRecipes recipes = new SCPhase4ProcessRecipes(out);
        recipes.siliconChain();
        recipes.oreProcessing();
        recipes.metallurgy();
        recipes.chemistry();
        recipes.petrochemistry();
        recipes.rolling();
        recipes.kiln();
        recipes.infrastructure();
        recipes.upgradeStations();
    }

    private void siliconChain() {
        crush("scrap_to_silica_sand", ingredient(dust(SCRAP)), 4,
                stack(SILICA_SAND, 2), 100);

        machine(BLAST_FURNACE, "metallurgical_si", 800, 0.05F)
                .in(SILICA_SAND)
                .in(COKE)
                .in(SCContent1.LIMESTONE.get().asItem())
                .out(METALLURGICAL_SI)
                .save();

        machine(CHEM_REACTOR, "trichlorosilane", 300, 0.03F)
                .in(METALLURGICAL_SI)
                .fluidIn(HCL, 500)
                .fluidOut(SIHCL3, 500)
                .save();

        machine(CHEM_REACTOR, "arsine_decomposition", 200, 0.03F)
                .fluidIn(ASH3, 100)
                .out(dust(ARSENIC))
                .fluidOut(HYDROGEN, 100)
                .save();

        machine(CVD_CHAMBER, "electronic_grade_si", 400, 0.03F)
                .fluidIn(SIHCL3, 300)
                .fluidIn(HYDROGEN, 200)
                .out(ELECTRONIC_GRADE_SI)
                .save();

        for (MachineType puller : List.of(
                CZOCHRALSKI_PULLER, CZOCHRALSKI_PULLER_EV)) {
            boolean ev = puller == CZOCHRALSKI_PULLER_EV;
            int ticks = ev ? 900 : 1200;
            float defect = ev ? 0.05F : 0.10F;

            machine(puller, "si_ingot", ticks, defect)
                    .in(ELECTRONIC_GRADE_SI, 9)
                    .in(SEED_CRYSTAL)
                    .fluidIn(ARGON, 100)
                    .out(SI_INGOT)
                    .save();

            machine(puller, "gaas_ingot", ticks, defect)
                    .in(dust(GALLIUM), 4)
                    .in(dust(ARSENIC), 4)
                    .in(SEED_CRYSTAL)
                    .fluidIn(ARGON, 100)
                    .out(GAAS_INGOT)
                    .save();
        }

        for (WaferCut cut : List.of(
                new WaferCut("si_wafer", SI_INGOT, SI_WAFER),
                new WaferCut("gaas_wafer", GAAS_INGOT, GAAS_WAFER))) {
            machine(WIRE_SAW, cut.name(), 200, 0.08F)
                    .in(cut.ingot())
                    .in(DIAMOND_WIRE)
                    .water(1000)
                    .out(cut.wafer(), 8)
                    .save();
        }

        machine(OXIDATION_FURNACE, "oxidized_wafer", 300, 0.02F)
                .in(SI_WAFER, 6)
                .fluidIn(OXYGEN, 50)
                .out(OXIDIZED_WAFER, 6)
                .save();

        machine(OXIDATION_FURNACE, "annealed_wafer", 200, 0.01F)
                .in(DOPED_WAFER)
                .out(ANNEALED_WAFER)
                .save();

        machine(OXIDATION_FURNACE, "hfo2_die", 300, 0.03F)
                .in(DIE)
                .in(dust(HAFNIUM))
                .fluidIn(OXYGEN, 100)
                .out(HFO2_DIE)
                .save();

        machine(PHOTORESIST_COATER, "coated_wafer", 200, 0.03F)
                .in(OXIDIZED_WAFER)
                .fluidIn(PHOTORESIST, 50)
                .out(COATED_WAFER)
                .save();

        for (MachineType stepper : List.of(STEPPER, STEPPER_EV)) {
            boolean ev = stepper == STEPPER_EV;

            machine(stepper, "exposed_wafer",
                    ev ? 300 : 400, ev ? 0.06F : 0.12F)
                    .in(COATED_WAFER)
                    .in(PHOTOMASK)
                    .fluidIn(ARGON, 50)
                    .out(EXPOSED_WAFER)
                    .save();
        }

        machine(ETCHING_BATH, "etched_wafer", 200, 0.05F)
                .in(EXPOSED_WAFER)
                .fluidIn(DEVELOPER, 20)
                .fluidIn(HF, 25)
                .out(ETCHED_WAFER)
                .save();

        for (SCFluidId dopant : List.of(PH3, BCL3, ASH3)) {
            machine(ION_IMPLANTER, "doped_wafer_" + dopant.id(),
                    300, 0.04F)
                    .in(ETCHED_WAFER)
                    .fluidIn(dopant, 100)
                    .out(DOPED_WAFER)
                    .save();
        }

        for (Target target : TARGETS) {
            machine(SPUTTERER,
                    "metallized_wafer_" + target.material().stem(),
                    200, 0.03F)
                    .in(ANNEALED_WAFER)
                    .in(target.tool())
                    .fluidIn(ARGON, 30)
                    .out(METALLIZED_WAFER)
                    .save();
        }

        machine(DICING_SAW, "die", 150, 0.05F)
                .in(METALLIZED_WAFER)
                .in(DIAMOND_BLADE)
                .water(1000)
                .out(DIE, 8)
                .save();

        for (PackageRecipe recipe : PACKAGES) {
            machine(PACKAGER, recipe.result().textureName(), 250, 0.04F)
                    .in(DIE, recipe.dies())
                    .in(recipe.frame())
                    .in(COMPOUND)
                    .out(recipe.result())
                    .save();
        }

        machine(PACKAGER, "processor", 300)
                .in(PROCESSOR_WAFER)
                .in(LEAD_FRAME_40)
                .in(CERAMIC_PACKAGE)
                .out(PROCESSOR)
                .save();

        machine(UPGRADE_STATION_EV, "euv_mask", 1200)
                .in(PHOTOMASK)
                .in(ingot(TUNGSTEN), 4)
                .in(QUARTZ_CHAMBER, 2)
                .out(EUV_MASK)
                .consumeToolsWhole()
                .save();

        machine(EUV_LITHOGRAPH, "processor_wafer", 600, 0.15F)
                .in(METALLIZED_WAFER)
                .in(EUV_MASK)
                .fluidIn(KRYPTON, 250)
                .out(PROCESSOR_WAFER)
                .save();

        machine(UPGRADE_STATION_EV, "exo_processor", 1200)
                .in(PROCESSOR, 4)
                .in(ingot(HAFNIUM), 2)
                .in(HFO2_DIE)
                .fluidIn(LIQUID_HELIUM, 1000)
                .out(EXO_PROCESSOR)
                .save();

        machine(EUV_LITHOGRAPH, "singular_matrix", 2400)
                .in(EXO_PROCESSOR, 4)
                .in(GAAS_WAFER, 4)
                .fluidIn(SINGULAR_MATTER, 500)
                .out(SINGULAR_MATRIX)
                .save();
    }

    private void oreProcessing() {
        // Unspecified processing times and yields use local defaults.
        for (OreChain chain : ORE_CHAINS) {
            processCrushedOre(chain.material());
        }

        for (Material material : List.of(IRON, GOLD)) {
            boolean iron = material == IRON;

            Ingredient ores = Ingredient.of(
                    iron ? Items.IRON_ORE : Items.GOLD_ORE,
                    iron ? Items.DEEPSLATE_IRON_ORE
                            : Items.DEEPSLATE_GOLD_ORE
            );

            Item crushed = material(material, CRUSHED_ORE);

            crush(material.stem() + "_ores", ores, 1,
                    stack(crushed, 2), 200);

            processCrushedOre(material);
        }

        for (Material material : Material.values()) {
            if (material.has(INGOT) && material.has(DUST)) {
                crush("ingot_" + material.stem(),
                        ingredient(ingot(material)), 1,
                        stack(dust(material), 1), 100);
            }
        }

        for (Material material : List.of(IRON, GOLD)) {
            crush("ingot_" + material.stem(),
                    ingredient(ingot(material)), 1,
                    stack(dust(material), 1), 100);
        }
    }

    private void processCrushedOre(Material material) {
        Item centrifugeInput = material(material, CRUSHED_ORE);

        if (material.has(PURIFIED_CRUSHED_ORE)) {
            Item purified = material(material, PURIFIED_CRUSHED_ORE);

            Process washer = machine(ORE_WASHER, material.stem(), 200)
                    .in(centrifugeInput)
                    .water(1000)
                    .out(purified);

            if (material == ZINC) {
                washer.byproduct(dust(GALLIUM), 1, 0.15F);
            }

            washer.save();
            centrifugeInput = purified;
        }

        Process centrifuge = machine(CENTRIFUGE, material.stem(), 300)
                .in(centrifugeInput)
                .out(dust(material));

        switch (material) {
            case LEAD -> centrifuge
                    .byproduct(material(SILVER, DUST_TINY), 1, 0.33F);

            case ZINC -> centrifuge
                    .byproduct(dust(GALLIUM), 1, 0.35F)
                    .byproduct(dust(INDIUM), 1, 0.30F);

            case TANTALUM -> centrifuge
                    .byproduct(dust(NIOBIUM), 1, 0.90F);

            case ZIRCONIUM -> centrifuge
                    .byproduct(dust(HAFNIUM), 1, 0.85F);

            // Material does not register tiny Pd, Ce or La dust.
            // Use their registered full dust variants.
            case PLATINUM -> centrifuge
                    .byproduct(dust(PALLADIUM), 1, 0.50F)
                    .out(dust(ARSENIC));

            case NEODYMIUM -> centrifuge
                    .byproduct(dust(CERIUM), 1, 0.70F)
                    .byproduct(dust(LANTHANUM), 1, 0.50F);

            default -> {
            }
        }

        centrifuge.save();
    }

    private void metallurgy() {
        Ingredient carbonFeed = Ingredient.of(item(COKE), dust(CARBON));

        machine(BLAST_FURNACE, "steel", 300)
                .in(Items.IRON_INGOT)
                .in(carbonFeed, 1)
                .out(ingot(STEEL))
                .save();

        machine(BLAST_FURNACE, "nb3_sn_ingot", 300, 0.02F)
                .in(ingot(NIOBIUM))
                .in(ingot(TIN))
                .out(NB3_SN_INGOT)
                .save();

        Ingredient titaniumFeed = Ingredient.of(
                SCContent1.stoneOre(OreEntry.ILMENITE).get(),
                SCContent1.deepslateOre(OreEntry.ILMENITE).get(),
                dust(TITANIUM),
                material(TITANIUM, CRUSHED_ORE)
        );

        machine(CHEM_REACTOR, "titanium_tetrachloride", 400)
                .in(titaniumFeed, 1)
                .in(carbonFeed, 1)
                .fluidIn(CHLORINE, 1000)
                .fluidOut(TICL4, 1000)
                .save();

        machine(BLAST_FURNACE, "kroll_titanium", 600)
                .in(ingot(MAGNESIUM), 2)
                .fluidIn(TICL4, 1000)
                .out(ingot(TITANIUM))
                .save();

        machine(CHEM_REACTOR, "zirconium_tetrachloride", 300)
                .in(dust(ZIRCONIUM), 4)
                .fluidIn(CHLORINE, 500)
                .fluidOut(ZRCL4, 500)
                .save();

        machine(REFINERY, "hafnium_separation", 600)
                .fluidIn(ZRCL4, 4000)
                .out(dust(ZIRCONIUM), 8)
                .out(material(HAFNIUM, DUST_TINY))
                .fluidOut(CHLORINE, 2000)
                .save();

        // Supply the registered oxide-based metallurgy routes.
        for (Material material : List.of(ALUMINIUM, MAGNESIUM)) {
            machine(CHLOR_ALKALI_ELECTROLYZER,
                    material.stem() + "_electrolysis", 400)
                    .in(dust(material))
                    .out(ingot(material))
                    .save();
        }
    }

    private void chemistry() {
        Ingredient halite = ore(OreEntry.HALITE);

        machine(CHLOR_ALKALI_ELECTROLYZER, "dry_halite", 300)
                .in(halite, 1)
                .fluidOut(HYDROGEN, 500)
                .fluidOut(DEUTERIUM, 10)
                .save();

        machine(CHLOR_ALKALI_ELECTROLYZER, "brine", 300)
                .in(halite, 1)
                .water(4000)
                .fluidOut(NAOH, 2000)
                .fluidOut(CHLORINE, 2000)
                .save();

        machine(CHLOR_ALKALI_ELECTROLYZER, "alkaline_water", 800)
                .water(3000)
                .fluidIn(NAOH, 150)
                .fluidOut(HYDROGEN, 2000)
                .fluidOut(OXYGEN, 1000)
                .save();

        machine(CHLOR_ALKALI_ELECTROLYZER, "heavy_water", 200)
                .fluidIn(HEAVY_WATER, 200)
                .fluidOut(DEUTERIUM, 200)
                .fluidOut(OXYGEN, 100)
                .save();

        machine(CHLOR_ALKALI_ELECTROLYZER, "fluorine", 300)
                .in(dust(LITHIUM))
                .water(500)
                .fluidOut(FLUORINE, 500)
                .save();

        machine(CHEM_REACTOR, "heavy_water", 100)
                .water(2000)
                .fluidIn(HYDROGEN, 50)
                .fluidOut(HEAVY_WATER, 100)
                .save();

        machine(CHEM_REACTOR, "hydrogen_chloride", 200)
                .fluidIn(CHLORINE, 500)
                .fluidIn(HYDROGEN, 500)
                .fluidOut(HCL, 1000)
                .save();

        machine(CHEM_REACTOR, "developer", 150, 0.03F)
                .fluidIn(NAOH, 50)
                .water(50)
                .fluidOut(DEVELOPER, 100)
                .save();

        machine(CHEM_REACTOR, "hydrofluoric_acid", 200)
                .fluidIn(FLUORINE, 500)
                .fluidIn(HYDROGEN, 500)
                .fluidOut(HF, 1000)
                .save();

        machine(CHEM_REACTOR, "arsine", 200, 0.03F)
                .in(dust(ARSENIC))
                .fluidIn(HYDROGEN, 500)
                .fluidOut(ASH3, 100)
                .save();

        machine(CHEM_REACTOR, "phosphine", 200, 0.03F)
                .in(dust(NEODYMIUM))
                .fluidIn(HYDROGEN, 500)
                .fluidOut(PH3, 500)
                .save();

        machine(CHEM_REACTOR, "boron_trichloride", 200, 0.03F)
                .in(halite, 1)
                .fluidIn(CHLORINE, 500)
                .fluidOut(BCL3, 500)
                .save();

        machine(CHEM_REACTOR, "crude_oil", 400, 0.05F)
                .in(Items.COAL, 4)
                .fluidIn(HYDROGEN, 500)
                .fluidOut(CRUDE_OIL, 1000)
                .save();

        machine(CHEM_REACTOR, "dielectric", 200, 0.03F)
                .in(dust(TANTALUM))
                .fluidIn(OXYGEN, 50)
                .out(DIELECTRIC)
                .save();

        machine(CHEM_REACTOR, "compound", 150, 0.02F)
                .in(POLYMER_PLATE)
                .in(dust(ALUMINIUM))
                .out(COMPOUND)
                .save();

        machine(AIR_SEPARATOR, "dry_air", 400)
                .fluidOut(OXYGEN, 400)
                .fluidOut(ARGON, 800)
                .save();

        machine(AIR_SEPARATOR, "cryogenic_separation", 400)
                .water(1000)
                .fluidOut(LIQUID_HELIUM, 100)
                .fluidOut(KRYPTON, 25)
                .save();
    }

    private void petrochemistry() {
        machine(REFINERY, "crude_oil", 500)
                .fluidIn(CRUDE_OIL, 1000)
                .out(RUBBER, 3)
                .fluidOut(DIESEL, 500)
                .save();

        for (Material catalyst : List.of(PLATINUM, PALLADIUM)) {
            machine(REFINERY, "polymer_" + catalyst.stem(), 500)
                    .in(dust(catalyst))
                    .fluidIn(CRUDE_OIL, 1000)
                    .out(POLYMER_PLATE, 2)
                    .out(PTFE_SHEET, 2)
                    .fluidOut(PHOTORESIST, 500)
                    .save();
        }

        for (Material catalyst : List.of(CERIUM, LANTHANUM)) {
            machine(REFINERY, "cracking_" + catalyst.stem(), 500)
                    .in(dust(catalyst))
                    .fluidIn(CRUDE_OIL, 1000)
                    .out(RUBBER, 3)
                    .fluidOut(DIESEL, 800)
                    .save();
        }
    }

    private void rolling() {
        List<RollingRecipe> recipes = List.of(
                new RollingRecipe(MOLD_PLATE,
                        ingot(ALUMINIUM), 1, AL_FOIL),
                new RollingRecipe(MOLD_PLATE,
                        ingot(TITANIUM), 1, TI_PLATE),
                new RollingRecipe(MOLD_PLATE,
                        item(NB3_SN_INGOT), 1, NB3_SN_PLATE),
                new RollingRecipe(MOLD_COIL,
                        item(NB3_SN_INGOT), 2, NB3_SN_COIL),
                new RollingRecipe(MOLD_LEAD_FRAME_3,
                        ingot(COPPER), 1, LEAD_FRAME_3),
                new RollingRecipe(MOLD_LEAD_FRAME_16,
                        ingot(COPPER), 2, LEAD_FRAME_16),
                new RollingRecipe(MOLD_LEAD_FRAME_40,
                        ingot(COPPER), 3, LEAD_FRAME_40),
                new RollingRecipe(MOLD_BLADE,
                        ingot(TUNGSTEN), 2, TURBINE_BLADE_TUNGSTEN),
                new RollingRecipe(MOLD_BLADE,
                        ingot(TITANIUM), 2, TURBINE_BLADE_TITANIUM)
        );

        for (RollingRecipe recipe : recipes) {
            machine(ROLLING_MACHINE, recipe.result().id(), 160)
                    .in(recipe.mold())
                    .in(recipe.input(), recipe.count())
                    .out(recipe.result())
                    .save();
        }

        for (Target target : TARGETS) {
            machine(ROLLING_MACHINE, target.tool().id(), 160)
                    .in(MOLD_TARGET)
                    .in(SPUTTER_BACKING)
                    .in(ingot(target.material()), 2)
                    .out(target.tool())
                    .save();
        }

        machine(ROLLING_MACHINE, "lead_block", 160)
                .in(ingot(LEAD), 9)
                .out(SCContent1.LEAD_BLOCK.get().asItem())
                .save();

        for (Material material : Material.values()) {
            if (!material.hasMetalBlock()) {
                continue;
            }

            machine(ROLLING_MACHINE, material.metalBlockId(), 160)
                    .in(ingot(material), 9)
                    .out(SCContent1.metalBlock(material).get().asItem())
                    .save();
        }
    }

    private void kiln() {
        // Coal dust is a common tag. This mod registers dust_carbon.
        TagKey<Item> coalDust = TagKey.create(
                net.minecraft.core.registries.Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("c", "dusts/coal")
        );

        machine(KILN, "coke_from_coal", 120)
                .in(Items.COAL)
                .out(COKE)
                .save();

        machine(KILN, "coke_from_coal_dust", 120)
                .in(Ingredient.of(coalDust), 1)
                .out(COKE)
                .save();

        machine(KILN, "coke_from_carbon", 120)
                .in(dust(CARBON))
                .out(COKE)
                .save();

        machine(KILN, "rubber_from_latex", 100)
                .in(LATEX)
                .out(RUBBER, 2)
                .save();

        machine(KILN, "rubber_from_slime_ball", 100)
                .in(Items.SLIME_BALL)
                .out(RUBBER, 2)
                .save();

        machine(KILN, "rubber_heat_resist", 150)
                .in(RUBBER)
                .in(dust(ALUMINIUM))
                .out(RUBBER_HEAT_RESIST)
                .save();

        machine(KILN, "ceramic_package", 150)
                .in(dust(ALUMINIUM), 4)
                .out(CERAMIC_PACKAGE)
                .save();

        machine(KILN, "w_ti_plate", 200)
                .in(TI_PLATE)
                .in(ingot(TUNGSTEN))
                .out(W_TI_PLATE)
                .save();

        machine(KILN, "magnesia", 150)
                .in(material(MAGNESIUM, CRUSHED_ORE))
                .out(dust(MAGNESIUM))
                .save();
    }

    private void infrastructure() {
        machine(FLUID_CELL_FILLER, "liquid_helium_cell", 50)
                .in(Items.BUCKET)
                .fluidIn(LIQUID_HELIUM, 1000)
                .out(LIQUID_HE_CELL)
                .save();

        machine(FLUID_CELL_FILLER, "deuterium_cell", 50)
                .in(Items.BUCKET)
                .fluidIn(DEUTERIUM, 250)
                .out(DEUTERIUM_CELL)
                .save();

        for (MachineType boiler : List.of(BOILER_LV, BOILER_MV)) {
            int ticks = boiler == BOILER_LV ? 50 : 25;

            machine(boiler, "steam_from_coal", ticks)
                    .in(Items.COAL)
                    .water(2500)
                    .fluidOut(STEAM, 2000)
                    .save();

            machine(boiler, "steam_from_diesel", ticks)
                    .fluidIn(DIESEL, 100)
                    .water(2500)
                    .fluidOut(STEAM, 2000)
                    .save();
        }

        machine(UPGRADE_STATION_EV, "fusion_core", 1200)
                .in(TI_CASING, 40)
                .in(NB3_SN_COIL, 8)
                .in(registeredItem("cable_superconductor"), 8)
                .out(FUSION_CORE)
                .save();

        machine(CHEM_REACTOR, "nanite_paste", 200)
                .in(dust(TITANIUM), 2)
                .in(ELECTRONIC_GRADE_SI, 2)
                .fluidIn(DEVELOPER, 250)
                .out(registeredItem("nanite_paste"))
                .save();
    }

    private void upgradeStations() {
        List<MachineType> mvUp = List.of(UPGRADE_STATION_MV, UPGRADE_STATION_HV, UPGRADE_STATION_EV);
        List<MachineType> hvUp = List.of(UPGRADE_STATION_HV, UPGRADE_STATION_EV);

        // MV+ Upgrade Station: 9 canonical armor chips (also craftable on HV & EV stations)
        Object[][] chipCores = {
                {"cryo_loop", Items.REDSTONE},
                {"cryo_tank", Items.GLOWSTONE_DUST},
                {"defense", Items.DIAMOND},
                {"mobility", Items.EMERALD},
                {"oxygen_regen", Items.ENDER_PEARL},
                {"power", Items.BLAZE_POWDER},
                {"recuperator", Items.QUARTZ},
                {"sensor", Items.AMETHYST_SHARD},
                {"utility", Items.GOLD_INGOT}
        };
        for (Object[] entry : chipCores) {
            String slug = (String) entry[0];
            Item core = (Item) entry[1];
            for (MachineType st : mvUp) {
                machine(st, "armor_chip_" + slug, 300)
                        .in(DIE)
                        .in(MEMORY_CHIP)
                        .in(core)
                        .out(registeredItem("armor_chip_" + slug))
                        .save();
            }
        }

        // HV+ Upgrade Station: Nano -> Quantum (4 armor pieces, drill, saw, blade) + EMP-1 -> EMP-1M
        String[] slots = {"helmet", "chestplate", "leggings", "boots"};
        for (String slot : slots) {
            for (MachineType st : hvUp) {
                machine(st, "quantum_" + slot, 400)
                        .in(registeredItem("armor_nano_" + slot))
                        .in(W_TI_PLATE, 2)
                        .in(CERAMIC_PACKAGE, 2)
                        .out(registeredItem("armor_quantum_" + slot))
                        .save();
            }
        }
        for (MachineType st : hvUp) {
            machine(st, "drill_quantum", 400)
                    .in(registeredItem("drill_nano"))
                    .in(W_TI_PLATE, 2)
                    .in(W_BARREL)
                    .out(registeredItem("drill_quantum"))
                    .save();
            machine(st, "saw_quantum", 400)
                    .in(registeredItem("saw_nano"))
                    .in(W_TI_PLATE, 2)
                    .in(W_BARREL)
                    .out(registeredItem("saw_quantum"))
                    .save();
            machine(st, "blade_quantum", 400)
                    .in(registeredItem("blade_nano"))
                    .in(W_TI_PLATE, 2)
                    .in(QUARTZ_EMITTER)
                    .out(registeredItem("blade_quantum"))
                    .save();
            machine(st, "emp_gun_m", 400)
                    .in(registeredItem("emp_gun"))
                    .in(QUARTZ_EMITTER)
                    .in(TANTALUM_CAPACITOR, 2)
                    .out(registeredItem("emp_gun_m"))
                    .save();
        }

        // EV Upgrade Station: Quantum -> Exo (4 armor pieces, drill, saw, blade) + Universal Transformer
        for (String slot : slots) {
            machine(UPGRADE_STATION_EV, "exo_" + slot, 500)
                    .in(registeredItem("armor_quantum_" + slot))
                    .in(EXO_PROCESSOR)
                    .in(HE_LOOP_MODULE)
                    .out(registeredItem("armor_exo_" + slot))
                    .save();
        }
        machine(UPGRADE_STATION_EV, "drill_exo", 500)
                .in(registeredItem("drill_quantum"))
                .in(EXO_PROCESSOR)
                .in(HE_LOOP_MODULE)
                .out(registeredItem("drill_exo"))
                .save();
        machine(UPGRADE_STATION_EV, "saw_exo", 500)
                .in(registeredItem("saw_quantum"))
                .in(EXO_PROCESSOR)
                .in(HE_LOOP_MODULE)
                .out(registeredItem("saw_exo"))
                .save();
        machine(UPGRADE_STATION_EV, "blade_exo", 500)
                .in(registeredItem("blade_quantum"))
                .in(EXO_PROCESSOR)
                .in(HE_LOOP_MODULE)
                .out(registeredItem("blade_exo"))
                .save();
        machine(UPGRADE_STATION_EV, "universal_transformer", 2400)
                .in(registeredItem("transformer_iv"))
                .in(registeredItem("upgrade_transformer"), 4)
                .in(registeredItem("cable_superconductor"), 8)
                .out(registeredItem("upgrade_universal_transformer"))
                .save();
    }

    private static Item material(Material material, MaterialItemKind kind) {
        if (!material.has(kind)) {
            throw new IllegalArgumentException(
                    "Unregistered material form: " + material + "/" + kind);
        }
        return SCContent1.materialItem(material, kind).get();
    }

    private static Item dust(Material material) {
        return material(material, DUST);
    }

    private static Item ingot(Material material) {
        return switch (material) {
            case IRON -> Items.IRON_INGOT;
            case GOLD -> Items.GOLD_INGOT;
            default -> material(material, INGOT);
        };
    }

    private static Item item(SiliconMaterial material) {
        return SCContent1.siliconItem(material).get();
    }

    private static Item item(SimpleComponentId component) {
        return SCContent1.component(component).get();
    }

    private static Item item(SCToolType tool) {
        return SCContent4.tool(tool).get();
    }

    private static Item registeredItem(String path) {
        ResourceLocation id = SiliconAgeMod.id(path);
        return BuiltInRegistries.ITEM.getOptional(id)
                .orElseThrow(() -> new IllegalStateException(
                        "Missing registered item: " + id));
    }

    private static FluidStack fluid(SCFluidId type, int amount) {
        ResourceLocation id = SiliconAgeMod.id(type.id());
        Fluid fluid = BuiltInRegistries.FLUID.getOptional(id)
                .orElseThrow(() -> new IllegalStateException(
                        "Missing registered fluid: " + id));

        return new FluidStack(fluid, amount);
    }

    private static Ingredient ore(OreEntry ore) {
        return Ingredient.of(
                SCContent1.stoneOre(ore).get(),
                SCContent1.deepslateOre(ore).get()
        );
    }

    private static Ingredient ingredient(Item item) {
        return Ingredient.of(item);
    }

    private static ItemStack stack(Item item, int count) {
        if (item == Items.AIR || count < 1) {
            throw new IllegalArgumentException("Invalid item stack");
        }

        ItemStack stack = new ItemStack(item, count);

        if (count > stack.getMaxStackSize()) {
            throw new IllegalArgumentException(
                    "Output exceeds stack limit: " + stack);
        }

        return stack;
    }

    private static ItemStack stack(SiliconMaterial material, int count) {
        return stack(item(material), count);
    }

    private ResourceLocation recipeId(String path) {
        if (EXISTING_CRUSHING_IDS.contains(path)
                || !emittedIds.add(path)) {
            throw new IllegalStateException(
                    "Duplicate process recipe ID: " + path);
        }

        return SiliconAgeMod.id(path);
    }

    private void crush(
            String name,
            Ingredient input,
            int count,
            ItemStack result,
            int ticks
    ) {
        crush(name, input, count, result,
                ItemStack.EMPTY, 0.0F, ticks);
    }

    private void crush(
            String name,
            Ingredient input,
            int count,
            ItemStack result,
            ItemStack secondary,
            float chance,
            int ticks
    ) {
        output.accept(
                recipeId("crushing/" + name),
                new CrusherRecipe(
                        input,
                        count,
                        result,
                        secondary,
                        chance,
                        ticks,
                        CRUSHER.euPerTick()
                ),
                null
        );
    }

    private Process machine(MachineType type, String name, int ticks) {
        return machine(type, name, ticks, 0.0F);
    }

    private Process machine(
            MachineType type,
            String name,
            int ticks,
            float defect
    ) {
        return new Process(type, name, ticks, defect);
    }

    private final class Process {

        private final MachineType machine;
        private final String name;
        private final int ticks;
        private final float defect;

        private final List<CountedIngredient> inputs = new ArrayList<>(3);
        private final List<ItemStack> outputs = new ArrayList<>(3);
        private final List<ChancedOutput> byproducts = new ArrayList<>(2);
        private final List<FluidStack> fluidInputs = new ArrayList<>(2);
        private final List<FluidStack> fluidOutputs = new ArrayList<>(2);

        private boolean consumesToolsWhole;

        private Process(
                MachineType machine,
                String name,
                int ticks,
                float defect
        ) {
            if (machine == CRUSHER) {
                throw new IllegalArgumentException(
                        "CRUSHER requires CrusherRecipe");
            }

            if (ticks < 1 || !Float.isFinite(defect)
                    || defect < 0.0F || defect > 1.0F) {
                throw new IllegalArgumentException(
                        "Invalid process parameters: " + name);
            }

            this.machine = machine;
            this.name = name;
            this.ticks = ticks;
            this.defect = defect;
        }

        private Process in(Ingredient ingredient, int count) {
            if (count < 1 || inputs.size() >= 3) {
                throw new IllegalArgumentException(
                        "Invalid item input: " + name);
            }

            inputs.add(new CountedIngredient(ingredient, count));
            return this;
        }

        private Process in(Item item) {
            return in(item, 1);
        }

        private Process in(Item item, int count) {
            if (item == Items.AIR) {
                throw new IllegalArgumentException(
                        "Empty item input: " + name);
            }
            return in(ingredient(item), count);
        }

        private Process in(SiliconMaterial material) {
            return in(item(material));
        }

        private Process in(SiliconMaterial material, int count) {
            return in(item(material), count);
        }

        private Process in(SimpleComponentId component) {
            return in(item(component));
        }

        private Process in(SimpleComponentId component, int count) {
            return in(item(component), count);
        }

        private Process in(SCToolType tool) {
            return in(item(tool));
        }

        private Process out(Item item) {
            return out(item, 1);
        }

        private Process out(Item item, int count) {
            if (outputs.size() >= 3) {
                throw new IllegalArgumentException(
                        "Too many item outputs: " + name);
            }

            outputs.add(stack(item, count));
            return this;
        }

        private Process out(SiliconMaterial material) {
            return out(item(material));
        }

        private Process out(SiliconMaterial material, int count) {
            return out(item(material), count);
        }

        private Process out(SimpleComponentId component) {
            return out(item(component));
        }

        private Process out(SimpleComponentId component, int count) {
            return out(item(component), count);
        }

        private Process out(SCToolType tool) {
            return out(item(tool));
        }

        private Process byproduct(Item item, int count, float chance) {
            if (!Float.isFinite(chance)
                    || chance <= 0.0F || chance > 1.0F) {
                throw new IllegalArgumentException(
                        "Invalid byproduct chance: " + name);
            }

            byproducts.add(new ChancedOutput(stack(item, count), chance));
            return this;
        }

        private Process water(int amount) {
            return fluidIn(new FluidStack(Fluids.WATER, amount));
        }

        private Process fluidIn(SCFluidId type, int amount) {
            return fluidIn(fluid(type, amount));
        }

        private Process fluidIn(FluidStack stack) {
            if (stack.isEmpty() || fluidInputs.size() >= 2) {
                throw new IllegalArgumentException(
                        "Invalid fluid input: " + name);
            }

            fluidInputs.add(stack);
            return this;
        }

        private Process fluidOut(SCFluidId type, int amount) {
            if (amount < 1 || fluidOutputs.size() >= 2) {
                throw new IllegalArgumentException(
                        "Invalid fluid output: " + name);
            }

            fluidOutputs.add(fluid(type, amount));
            return this;
        }

        private Process consumeToolsWhole() {
            consumesToolsWhole = true;
            return this;
        }

        private static FluidStack tank(List<FluidStack> fluids, int index) {
            return index < fluids.size()
                    ? fluids.get(index)
                    : FluidStack.EMPTY;
        }

        private void save() {
            if (outputs.isEmpty() && fluidOutputs.isEmpty()) {
                throw new IllegalStateException(
                        "Process without guaranteed output: " + name);
            }

            if (inputs.isEmpty() && fluidInputs.isEmpty()
                    && machine != AIR_SEPARATOR) {
                throw new IllegalStateException(
                        "Process without input: " + name);
            }

            MachineRecipe recipe = new MachineRecipe(
                    machine,
                    inputs,
                    tank(fluidInputs, 0),
                    tank(fluidInputs, 1),
                    outputs,
                    byproducts,
                    tank(fluidOutputs, 0),
                    tank(fluidOutputs, 1),
                    ticks,
                    defect,
                    consumesToolsWhole
            );

            output.accept(
                    recipeId("machine/" + machine.id() + "/" + name),
                    recipe,
                    null
            );
        }
    }

    private record OreChain(OreEntry ore, Material material) {
    }

    private record Target(Material material, SCToolType tool) {
    }

    private record WaferCut(
            String name,
            SiliconMaterial ingot,
            SiliconMaterial wafer
    ) {
    }

    private record PackageRecipe(
            int dies,
            SimpleComponentId frame,
            SiliconMaterial result
    ) {
    }

    private record RollingRecipe(
            SCToolType mold,
            Item input,
            int count,
            SimpleComponentId result
    ) {
    }
}
