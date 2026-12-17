package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.energy.CableType;
import com.sc.energy.GeneratorType;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.init.SCContent5;
import com.sc.logistics.PipeType;
import com.sc.material.Material;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.machine.UpgradeType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static com.sc.datagen.SCRecipeHelpers.*;

/**
 * Legacy ModRecipesCrafting_part1a.
 * 58 рецептов, включая 57 крафтов и одну плавку.
 *
 * Ограничения предоставленного API:
 * - Пять рецептов carry используют обычный shaped без переноса EU и топлива.
 * - Рецепты конвертера генерируются без проверки ForeignEnergySC.anyPresent().
 * - Registry ID wind_rotor, isotope_capsule и field_link_module предполагаются.
 * - Компиляция и datagen не запускались по требованию read-only.
 */
public final class SCLegacyRecipesPart1A {

    private SCLegacyRecipesPart1A() {
    }

    public static void register(RecipeOutput out) {
        cablesAndPipes(out);
        baseMaterials(out);
        passiveComponents(out);
        generators(out);
        newGenerators(out);
        converter(out);
        replicator(out);
    }

    private static Item registeredItem(String path) {
        return BuiltInRegistries.ITEM.getOptional(SiliconAgeMod.id(path))
                .orElseThrow(() -> new IllegalStateException(
                        "Missing Silicon Age item: " + path));
    }

    private static Item converterModule(String kind) {
        for (var entry : SCContent2.CONVERTER_MODULES.entrySet()) {
            if (entry.getKey().name().equals(kind)) {
                return entry.getValue().get();
            }
        }
        throw new IllegalStateException("Missing converter module: " + kind);
    }

    // -------------------------------------------------------------------------
    // Replicator
    // -------------------------------------------------------------------------

    private static void replicator(RecipeOutput out) {
        shaped(out, "replicator", SCContent5.REPLICATOR.asItem(), 1,
                new String[]{"HXH", "LCL", "EFE"},
                'H', ingot(Material.HAFNIUM),
                'X', si(SiliconMaterial.EXO_PROCESSOR),
                'L', comp(SimpleComponentId.FOCUS_LENS),
                'C', SCContent5.SINGULAR_MATTER_CELL.get(),
                'E', cable(CableType.EXO),
                'F', comp(SimpleComponentId.FUSION_CORE));

        shaped(out, "replicator_chip", SCContent5.REPLICATOR_CHIP.get(), 1,
                new String[]{" P ", "KMK", " H "},
                'P', comp(SimpleComponentId.POLYMER_PLATE),
                'K', si(SiliconMaterial.MEMORY_CHIP),
                'M', si(SiliconMaterial.PROCESSOR),
                'H', ingot(Material.HAFNIUM));
    }

    // -------------------------------------------------------------------------
    // Energy converter and modules
    // -------------------------------------------------------------------------

    private static void converter(RecipeOutput out) {
        Item ev = cable(CableType.SUPERCONDUCTOR);
        Item controller = si(SiliconMaterial.CONTROLLER);
        Item memory = si(SiliconMaterial.MEMORY_CHIP);

        shaped(out, "energy_converter", SCContent2.ENERGY_CONVERTER.asItem(), 1,
                new String[]{"TKT", "EXE", "TRT"},
                'T', comp(SimpleComponentId.TI_PLATE),
                'K', comp(SimpleComponentId.COPPER_COIL),
                'E', ev,
                'X', controller,
                'R', Blocks.REDSTONE_BLOCK);

        shaped(out, "converter_module_amplifier",
                converterModule("AMPLIFIER"), 1,
                new String[]{"KEK", "ECE", "KEK"},
                'K', comp(SimpleComponentId.COPPER_COIL),
                'E', ev,
                'C', comp(SimpleComponentId.TANTALUM_CAPACITOR));

        shaped(out, "converter_module_efficiency",
                converterModule("EFFICIENCY"), 1,
                new String[]{"PDP", "DXD", "PDP"},
                'P', comp(SimpleComponentId.POLYMER_PLATE),
                'D', comp(SimpleComponentId.DIELECTRIC),
                'X', controller);

        shaped(out, "converter_module_card_mekanism",
                converterModule("CARD_MEKANISM"), 1,
                new String[]{" K ", "MXM", " D "},
                'K', comp(SimpleComponentId.COPPER_COIL),
                'M', memory,
                'X', controller,
                'D', comp(SimpleComponentId.DIELECTRIC));

        shaped(out, "converter_module_card_galacticraft",
                converterModule("CARD_GALACTICRAFT"), 1,
                new String[]{" H ", "MXM", " T "},
                'H', comp(SimpleComponentId.HE_LOOP_MODULE),
                'M', memory,
                'X', controller,
                'T', comp(SimpleComponentId.TI_PLATE));
    }

    // -------------------------------------------------------------------------
    // §1 — Cables and pipes
    // -------------------------------------------------------------------------

    private static void cablesAndPipes(RecipeOutput out) {
        shaped(out, "cable_copper_bare", cable(CableType.COPPER_BARE), 8,
                new String[]{"II"},
                'I', ingot(Material.COPPER));

        shapeless(out, "cable_copper_insulated",
                cable(CableType.COPPER_INSULATED), 1,
                cable(CableType.COPPER_BARE),
                rubber());

        shapeless(out, "cable_silver", cable(CableType.SILVER), 1,
                ingot(Material.SILVER),
                comp(SimpleComponentId.RUBBER_BLUE));

        shapeless(out, "cable_tungsten", cable(CableType.TUNGSTEN), 1,
                ingot(Material.TUNGSTEN),
                comp(SimpleComponentId.RUBBER_HEAT_RESIST));

        shapeless(out, "cable_superconductor",
                cable(CableType.SUPERCONDUCTOR), 8,
                ingot(Material.NIOBIUM),
                ingot(Material.TIN),
                comp(SimpleComponentId.LIQUID_HE_CELL));

        shapeless(out, "cable_niobium_titanium",
                cable(CableType.NIOBIUM_TITANIUM), 2,
                cable(CableType.SUPERCONDUCTOR),
                cable(CableType.SUPERCONDUCTOR),
                ingot(Material.NIOBIUM),
                ingot(Material.TITANIUM),
                comp(SimpleComponentId.LIQUID_HE_CELL));

        shapeless(out, "cable_quantum", cable(CableType.QUANTUM), 2,
                cable(CableType.NIOBIUM_TITANIUM),
                cable(CableType.NIOBIUM_TITANIUM),
                ingot(Material.PLATINUM),
                comp(SimpleComponentId.NB3_SN_PLATE),
                comp(SimpleComponentId.LIQUID_HE_CELL));

        shapeless(out, "cable_exo", cable(CableType.EXO), 2,
                cable(CableType.QUANTUM),
                cable(CableType.QUANTUM),
                ingot(Material.HAFNIUM),
                ingot(Material.TANTALUM),
                si(SiliconMaterial.CONTROLLER));

        shaped(out, "cable_singular", cable(CableType.SINGULAR), 4,
                new String[]{"HEH", "ELE", "HEH"},
                'E', cable(CableType.EXO),
                'L', comp(SimpleComponentId.HE_LOOP_MODULE),
                'H', ingot(Material.HAFNIUM));

        shaped(out, "pipe_copper", pipe(PipeType.COPPER), PIPES_PER_CRAFT,
                new String[]{" X ", "X X", " X "},
                'X', ingot(Material.COPPER));

        shaped(out, "pipe_steel", pipe(PipeType.STEEL), PIPES_PER_CRAFT,
                new String[]{" X ", "X X", " X "},
                'X', ingot(Material.STEEL));

        shaped(out, "pipe_titanium", pipe(PipeType.TITANIUM), PIPES_PER_CRAFT,
                new String[]{" X ", "X X", " X "},
                'X', ingot(Material.TITANIUM));

        shapeless(out, "pipe_ptfe", pipe(PipeType.PTFE), PIPES_PER_CRAFT,
                comp(SimpleComponentId.PTFE_SHEET),
                comp(SimpleComponentId.PTFE_SHEET));

        shapeless(out, "tube_item_pneumatic",
                SCContent3.TUBE_ITEM_PNEUMATIC.asItem(), PIPES_PER_CRAFT,
                rubber(),
                Blocks.GLASS,
                Items.IRON_INGOT);
    }

    // -------------------------------------------------------------------------
    // Base materials
    // -------------------------------------------------------------------------

    private static void baseMaterials(RecipeOutput out) {
        smelt(out, "ceramic_rod_from_aluminium_dust",
                dust(Material.ALUMINIUM),
                comp(SimpleComponentId.CERAMIC_ROD),
                0.1F);

        shaped(out, "sputter_backing", comp(SimpleComponentId.SPUTTER_BACKING), 2,
                new String[]{"SS"},
                'S', ingot(Material.STEEL));
    }

    // -------------------------------------------------------------------------
    // §2 — Passive components
    // -------------------------------------------------------------------------

    private static void passiveComponents(RecipeOutput out) {
        shaped(out, "resistor", comp(SimpleComponentId.RESISTOR), 1,
                new String[]{" W ", "RCR", " W "},
                'W', cable(CableType.COPPER_BARE),
                'R', comp(SimpleComponentId.CERAMIC_ROD),
                'C', dust(Material.CARBON));

        shaped(out, "capacitor", comp(SimpleComponentId.CAPACITOR), 1,
                new String[]{" W ", "FDF", " W "},
                'W', cable(CableType.COPPER_BARE),
                'F', comp(SimpleComponentId.AL_FOIL),
                'D', comp(SimpleComponentId.DIELECTRIC));

        shapeless(out, "tantalum_capacitor",
                comp(SimpleComponentId.TANTALUM_CAPACITOR), 1,
                dust(Material.TANTALUM),
                comp(SimpleComponentId.DIELECTRIC),
                cable(CableType.COPPER_BARE),
                cable(CableType.COPPER_BARE));
    }

    // -------------------------------------------------------------------------
    // §5 — Original generators
    // -------------------------------------------------------------------------

    private static void generators(RecipeOutput out) {
        shaped(out, "combustion_chamber",
                comp(SimpleComponentId.COMBUSTION_CHAMBER), 1,
                new String[]{" I ", "IFI", " I "},
                'I', Items.IRON_INGOT,
                'F', Blocks.FURNACE);

        shapeless(out, "generator_combustion",
                gen(GeneratorType.COMBUSTION), 1,
                Items.IRON_INGOT,
                Items.IRON_INGOT,
                Items.IRON_INGOT,
                Items.IRON_INGOT,
                comp(SimpleComponentId.COMBUSTION_CHAMBER),
                cable(CableType.COPPER_BARE),
                cable(CableType.COPPER_BARE));

        shapeless(out, "generator_solar_si",
                gen(GeneratorType.SOLAR_SI), 1,
                si(SiliconMaterial.SI_WAFER),
                si(SiliconMaterial.SI_WAFER),
                si(SiliconMaterial.SI_WAFER),
                si(SiliconMaterial.SI_WAFER),
                comp(SimpleComponentId.AL_FRAME),
                cable(CableType.COPPER_BARE));

        shapeless(out, "generator_steam_turbine",
                gen(GeneratorType.STEAM_TURBINE), 1,
                ingot(Material.STEEL),
                ingot(Material.STEEL),
                ingot(Material.STEEL),
                ingot(Material.STEEL),
                ingot(Material.STEEL),
                ingot(Material.STEEL),
                comp(SimpleComponentId.TURBINE_BLADE_TUNGSTEN),
                cable(CableType.SILVER),
                cable(CableType.SILVER));

        shapeless(out, "generator_gas_turbine",
                gen(GeneratorType.GAS_TURBINE), 1,
                ingot(Material.STEEL),
                ingot(Material.STEEL),
                ingot(Material.STEEL),
                ingot(Material.STEEL),
                ingot(Material.STEEL),
                ingot(Material.STEEL),
                comp(SimpleComponentId.TURBINE_BLADE_TITANIUM),
                cable(CableType.SILVER),
                cable(CableType.SILVER));

        shapeless(out, "generator_solar_gaas",
                gen(GeneratorType.SOLAR_GAAS), 1,
                si(SiliconMaterial.GAAS_WAFER),
                si(SiliconMaterial.GAAS_WAFER),
                si(SiliconMaterial.GAAS_WAFER),
                si(SiliconMaterial.GAAS_WAFER),
                comp(SimpleComponentId.TI_FRAME),
                cable(CableType.TUNGSTEN));

        shapeless(out, "generator_plasma_generator",
                gen(GeneratorType.PLASMA_GENERATOR), 1,
                comp(SimpleComponentId.TI_CASING),
                comp(SimpleComponentId.TI_CASING),
                comp(SimpleComponentId.TI_CASING),
                comp(SimpleComponentId.TI_CASING),
                comp(SimpleComponentId.TI_CASING),
                comp(SimpleComponentId.TI_CASING),
                comp(SimpleComponentId.QUARTZ_CHAMBER),
                cable(CableType.TUNGSTEN),
                cable(CableType.TUNGSTEN));

        shapeless(out, "generator_fusion_reactor",
                gen(GeneratorType.FUSION_REACTOR), 1,
                comp(SimpleComponentId.FUSION_CORE),
                comp(SimpleComponentId.QUARTZ_CHAMBER),
                comp(SimpleComponentId.QUARTZ_CHAMBER),
                comp(SimpleComponentId.QUARTZ_CHAMBER),
                comp(SimpleComponentId.QUARTZ_CHAMBER),
                comp(SimpleComponentId.LI_BLANKET_MODULE),
                comp(SimpleComponentId.LI_BLANKET_MODULE),
                comp(SimpleComponentId.LI_BLANKET_MODULE),
                comp(SimpleComponentId.LI_BLANKET_MODULE));
    }

    // -------------------------------------------------------------------------
    // Additional generators, reactors, accessories and upgrades
    // -------------------------------------------------------------------------

    private static void newGenerators(RecipeOutput out) {
        Item coil = comp(SimpleComponentId.COPPER_COIL);
        Item controller = si(SiliconMaterial.CONTROLLER);

        // LV

        shaped(out, "generator_solid_fuel", gen(GeneratorType.SOLID_FUEL), 1,
                new String[]{"CKC", "IXI", "CKC"},
                'C', ingot(Material.COPPER),
                'K', coil,
                'I', ingot(Material.TIN),
                'X', comp(SimpleComponentId.COMBUSTION_CHAMBER));

        shaped(out, "generator_water_wheel", gen(GeneratorType.WATER_WHEEL), 1,
                new String[]{"T T", "TKT", "LCL"},
                'T', ingot(Material.TIN),
                'K', coil,
                'L', ingot(Material.LEAD),
                'C', cable(CableType.COPPER_INSULATED));

        // MV

        shaped(out, "generator_wind_turbine", gen(GeneratorType.WIND_TURBINE), 1,
                new String[]{"SKS", "SXS", "SCS"},
                'S', ingot(Material.STEEL),
                'K', coil,
                'X', comp(SimpleComponentId.STEEL_CASING),
                'C', cable(CableType.SILVER));

        shaped(out, "wind_rotor", registeredItem("wind_rotor"), 1,
                new String[]{" B ", "BSB", " B "},
                'B', comp(SimpleComponentId.TURBINE_BLADE_TITANIUM),
                'S', ingot(Material.STEEL));

        shaped(out, "generator_rtg", gen(GeneratorType.RTG), 1,
                new String[]{"LKL", "LXL", "LCL"},
                'L', ingot(Material.LEAD),
                'K', coil,
                'X', comp(SimpleComponentId.STEEL_CASING),
                'C', cable(CableType.SILVER));

        shaped(out, "isotope_capsule", registeredItem("isotope_capsule"), 1,
                new String[]{"LZL", "YPY", "LZL"},
                'L', ingot(Material.LEAD),
                'Z', ingot(Material.ZIRCONIUM),
                'Y', ingot(Material.LITHIUM),
                'P', comp(SimpleComponentId.TI_PLATE));

        // HV

        shaped(out, "generator_thermoelectric",
                gen(GeneratorType.THERMOELECTRIC), 1,
                new String[]{"PDP", "DXD", "CDC"},
                'P', comp(SimpleComponentId.TI_PLATE),
                'D', si(SiliconMaterial.DIE),
                'X', controller,
                'C', cable(CableType.TUNGSTEN));

        shaped(out, "generator_geothermal", gen(GeneratorType.GEOTHERMAL), 1,
                new String[]{"TQT", "KTK", "CTC"},
                'T', comp(SimpleComponentId.TI_CASING),
                'Q', comp(SimpleComponentId.QUARTZ_CHAMBER),
                'K', coil,
                'C', cable(CableType.TUNGSTEN));

        shaped(out, "generator_fuel_cell", gen(GeneratorType.FUEL_CELL), 1,
                new String[]{"PMP", "MXM", "CTC"},
                'P', ingot(Material.PLATINUM),
                'M', comp(SimpleComponentId.POLYMER_PLATE),
                'X', controller,
                'C', cable(CableType.TUNGSTEN),
                'T', comp(SimpleComponentId.TI_PLATE));

        // Solar IV / QV / XV

        shaped(out, "generator_solar_nano", gen(GeneratorType.SOLAR_NANO), 1,
                new String[]{"SHS", "CXC", "SHS"},
                'S', gen(GeneratorType.SOLAR_GAAS),
                'H', comp(SimpleComponentId.HFO2_DIE),
                'C', cable(CableType.NIOBIUM_TITANIUM),
                'X', controller);

        shaped(out, "generator_solar_quantum",
                gen(GeneratorType.SOLAR_QUANTUM), 1,
                new String[]{"SHS", "CXC", "SHS"},
                'S', gen(GeneratorType.SOLAR_NANO),
                'H', comp(SimpleComponentId.HE_LOOP_MODULE),
                'C', cable(CableType.QUANTUM),
                'X', controller);

        shaped(out, "generator_solar_exo", gen(GeneratorType.SOLAR_EXO), 1,
                new String[]{"SHS", "CXC", "SHS"},
                'S', gen(GeneratorType.SOLAR_QUANTUM),
                'H', ingot(Material.HAFNIUM),
                'C', cable(CableType.EXO),
                'X', controller);

        // IV — Legacy CarryRecipe

        shaped(out, "generator_plasma_reactor",
                gen(GeneratorType.PLASMA_REACTOR), 1,
                new String[]{"NGN", "CXC", "NGN"},
                'N', comp(SimpleComponentId.NB3_SN_COIL),
                'G', gen(GeneratorType.PLASMA_GENERATOR),
                'C', cable(CableType.NIOBIUM_TITANIUM),
                'X', controller);

        // QV — Legacy CarryRecipe

        shaped(out, "generator_tokamak", gen(GeneratorType.TOKAMAK), 1,
                new String[]{"NCN", "XFX", "NCN"},
                'N', comp(SimpleComponentId.NB3_SN_COIL),
                'C', cable(CableType.QUANTUM),
                'X', controller,
                'F', gen(GeneratorType.FUSION_REACTOR));

        shaped(out, "tokamak_coil", SCContent5.TOKAMAK_COIL.asItem(), 1,
                new String[]{"NTN", "CHC", "NTN"},
                'N', comp(SimpleComponentId.NB3_SN_COIL),
                'T', comp(SimpleComponentId.TI_CASING),
                'C', cable(CableType.NIOBIUM_TITANIUM),
                'H', comp(SimpleComponentId.LIQUID_HE_CELL));

        // XV — Legacy CarryRecipe

        shaped(out, "generator_tokamak_xv", gen(GeneratorType.TOKAMAK_XV), 1,
                new String[]{"NCN", "FTF", "NCN"},
                'N', comp(SimpleComponentId.NB3_SN_COIL),
                'C', cable(CableType.EXO),
                'F', comp(SimpleComponentId.FUSION_CORE),
                'T', gen(GeneratorType.TOKAMAK));

        shaped(out, "generator_exo_reactor", gen(GeneratorType.EXO_REACTOR), 1,
                new String[]{"HCH", "XTX", "HFH"},
                'H', ingot(Material.HAFNIUM),
                'C', cable(CableType.EXO),
                'X', controller,
                'T', gen(GeneratorType.TOKAMAK),
                'F', comp(SimpleComponentId.FUSION_CORE));

        // SV — Legacy CarryRecipe

        shaped(out, "generator_singular_reactor",
                gen(GeneratorType.SINGULAR_REACTOR), 1,
                new String[]{"CNC", "EFT", "CCC"},
                'C', cable(CableType.SINGULAR),
                'N', Items.NETHER_STAR,
                'E', gen(GeneratorType.EXO_REACTOR),
                'F', comp(SimpleComponentId.FUSION_CORE),
                'T', gen(GeneratorType.TOKAMAK_XV));

        shaped(out, "capsule_port", SCContent5.CAPSULE_PORT.asItem(), 1,
                new String[]{" L ", "LHL", " L "},
                'L', SCContent1.LEAD_BLOCK.asItem(),
                'H', Blocks.HOPPER);

        shaped(out, "gravity_coil_from_singular",
                SCContent5.GRAVITY_COIL.asItem(), 2,
                new String[]{"HSH", "KFK", "HSH"},
                'H', ingot(Material.HAFNIUM),
                'S', cable(CableType.SINGULAR),
                'K', SCContent5.TOKAMAK_COIL.asItem(),
                'F', comp(SimpleComponentId.FUSION_CORE));

        shaped(out, "gravity_coil_from_exo",
                SCContent5.GRAVITY_COIL.asItem(), 1,
                new String[]{"HSH", "KFK", "HSH"},
                'H', ingot(Material.HAFNIUM),
                'S', cable(CableType.EXO),
                'K', SCContent5.TOKAMAK_COIL.asItem(),
                'F', comp(SimpleComponentId.FUSION_CORE));

        // Generator upgrades

        Item transistor = si(SiliconMaterial.TRANSISTOR);

        shaped(out, "upgrade_overdrive", upgrade(UpgradeType.OVERDRIVE), 1,
                new String[]{"KKK", "WTW", "WCW"},
                'K', comp(SimpleComponentId.CAPACITOR),
                'W', cable(CableType.SILVER),
                'T', transistor,
                'C', comp(SimpleComponentId.COMBUSTION_CHAMBER));

        shaped(out, "upgrade_economizer", upgrade(UpgradeType.ECONOMIZER), 1,
                new String[]{"RRR", "WTW", "WSW"},
                'R', comp(SimpleComponentId.RESISTOR),
                'W', cable(CableType.SILVER),
                'T', transistor,
                'S', comp(SimpleComponentId.SENSOR));

        shaped(out, "upgrade_charge_booster",
                upgrade(UpgradeType.CHARGE_BOOSTER), 1,
                new String[]{" L ", "WTW", "KEK"},
                'L', registeredItem("field_link_module"),
                'W', cable(CableType.TUNGSTEN),
                'T', transistor,
                'K', comp(SimpleComponentId.COPPER_COIL),
                'E', comp(SimpleComponentId.ENERGY_CELL_HV));
    }
}
