package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.energy.CableType;
import com.sc.energy.Tier;
import com.sc.datagen.SCRecipeHelpers.TransformerTier;
import com.sc.init.SCContent1;
import com.sc.machine.MachineType;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.machine.SCToolType;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import java.util.Locale;

import static com.sc.datagen.SCRecipeHelpers.*;

/**
 * Legacy machine blocks, transformers, energy storage, tools and metallurgy.
 *
 * Ограничения предоставленного исходника:
 * - 35 MachineType, 6 трансформаторов, 7 накопителей и 7 площадок.
 * - 11 уникальных инструментов и форм, 13 рецептов с альтернативами.
 * - Рецепты XV_SV, SV и остальных 6 инструментов отсутствуют.
 * - SCToolType.java и Material.java не предоставлены.
 * - Перенос заряда требует отдельного аналога StorageUpgradeRecipeSC.
 *
 * Отсутствующие legacy-рецепты намеренно не выдуманы.
 * Компиляция и регистрация не проверялись в режиме read-only.
 */
public final class SCLegacyRecipesPart4 {

    private SCLegacyRecipesPart4() {
    }

    public static void register(RecipeOutput out) {
        registerLV(out);
        registerMV(out);
        registerHV(out);
        registerEV(out);
        registerIV(out);
        registerQV(out);
        registerTransformers(out);
        registerEnergyStorage(out);
        registerTools(out);
        registerMaterials(out);
    }

    private static void registerLV(RecipeOutput out) {
        Item i = Items.IRON_INGOT;
        Item c = cable(CableType.COPPER_BARE);
        Item coil = comp(SimpleComponentId.COPPER_COIL);

        machineRecipe(out, MachineType.CRUSHER,
                i, c, Items.FLINT, Items.PISTON);

        machineRecipe(out, MachineType.ORE_WASHER,
                i, c, Items.GLASS, Items.CAULDRON);

        machineRecipe(out, MachineType.KILN,
                i, c, Items.BRICKS, Items.FURNACE);

        machineRecipe(out, MachineType.ROLLING_MACHINE,
                i, c, Items.PISTON, Items.IRON_BLOCK);

        machineRecipe(out, MachineType.DICING_SAW,
                i, c, Items.FLINT, Items.DIAMOND);

        machineRecipe(out, MachineType.FLUID_CELL_FILLER,
                i, c, Items.GLASS, Items.BUCKET);

        machineRecipe(out, MachineType.WATER_PUMP,
                i, c, Items.BUCKET, Items.PISTON);

        machineRecipe(out, MachineType.PLANTATION,
                i, c, Items.IRON_HOE, Items.SHEARS);

        // Отдельные блоки legacy, не входящие в MachineType.
        // Registry ID требуют сверки с регистрацией SCContent*.

        shaped(out, "machine_livestock",
                registeredItem("livestock"), 1,
                new String[]{"HWH", "KSK", "WTC"},
                'H', Items.SHEARS,
                'W', Items.WHEAT,
                'S', ingot(Material.STEEL),
                'K', coil,
                'T', si(SiliconMaterial.TRANSISTOR),
                'C', c);

        shaped(out, "machine_autofarm",
                registeredItem("autofarm"), 1,
                new String[]{"SHS", "KBK", "ICI"},
                'S', Items.WHEAT_SEEDS,
                'H', Items.IRON_HOE,
                'B', Items.WATER_BUCKET,
                'K', coil,
                'I', ingot(Material.IRON),
                'C', c);

        shaped(out, "machine_tree_farm",
                registeredItem("treefarm"), 1,
                new String[]{"SAS", "KBK", "ICI"},
                'S', ItemTags.SAPLINGS,
                'A', Items.IRON_AXE,
                'B', Items.WATER_BUCKET,
                'K', coil,
                'I', ingot(Material.IRON),
                'C', c);

        shaped(out, "machine_water_intake",
                registeredItem("water_intake"), 1,
                new String[]{"ISI", "IBI", "III"},
                'I', i,
                'S', Items.GLASS,
                'B', Items.BUCKET);

        shaped(out, "machine_disposal_tank",
                registeredItem("disposal_tank"), 1,
                new String[]{"CCC", "CBC", "CCC"},
                'C', cTag("cobblestones"),
                'B', Items.BUCKET);

        machineRecipe(out, MachineType.BOILER_LV,
                i, c, Items.BUCKET, Items.FURNACE);

        machineRecipe(out, MachineType.ELECTRIC_FURNACE,
                i, c, coil, Items.FURNACE);

        shaped(out, "machine_blast_furnace",
                machine(MachineType.BLAST_FURNACE), 1,
                new String[]{"BBB", "BFB", "ICI"},
                'B', Items.BRICKS,
                'F', Items.FURNACE,
                'I', Items.IRON_INGOT,
                'C', c);
    }

    private static void registerMV(RecipeOutput out) {
        Item s = ingotItem(Material.STEEL);
        Item c = cable(CableType.COPPER_INSULATED);

        machineRecipe(out, MachineType.CENTRIFUGE,
                s, c, Items.GOLD_INGOT, Items.PISTON);

        machineRecipe(out, MachineType.CHEM_REACTOR,
                s, c, Items.GLASS, Items.CAULDRON);

        machineRecipe(out, MachineType.CHLOR_ALKALI_ELECTROLYZER,
                s, c, Items.GOLD_INGOT, Items.CAULDRON);

        machineRecipe(out, MachineType.CVD_CHAMBER,
                s, c, Items.GLASS, Items.FURNACE);

        machineRecipe(out, MachineType.ETCHING_BATH,
                s, c, rubber(), Items.CAULDRON);

        machineRecipe(out, MachineType.OXIDATION_FURNACE,
                s, c, Items.IRON_BARS, Items.FURNACE);

        machineRecipe(out, MachineType.PACKAGER,
                s, c, Items.IRON_INGOT, Items.STICKY_PISTON);

        machineRecipe(out, MachineType.PHOTORESIST_COATER,
                s, c, Items.GLASS, Items.DISPENSER);

        machineRecipe(out, MachineType.SPUTTERER,
                s, c, Items.GOLD_INGOT, Items.DISPENSER);

        machineRecipe(out, MachineType.INDUCTION_FURNACE,
                s, c, comp(SimpleComponentId.COPPER_COIL),
                machine(MachineType.ELECTRIC_FURNACE));

        machineRecipe(out, MachineType.UPGRADE_STATION_MV,
                s, c, Items.REDSTONE, Items.CRAFTING_TABLE);

        machineRecipe(out, MachineType.WIRE_SAW,
                s, c, Items.STRING, Items.DIAMOND);

        machineRecipe(out, MachineType.BOILER_MV,
                s, c, Items.BUCKET, Items.FURNACE);
    }

    private static void registerHV(RecipeOutput out) {
        Item t = ingotItem(Material.TITANIUM);
        Item c = cable(CableType.TUNGSTEN);

        machineRecipe(out, MachineType.AIR_SEPARATOR,
                t, c, Items.GLASS, Items.PISTON);

        machineRecipe(out, MachineType.CZOCHRALSKI_PULLER,
                t, c, Items.QUARTZ, Items.FURNACE);

        machineRecipe(out, MachineType.ION_IMPLANTER,
                t, c, Items.GOLD_INGOT, Items.DISPENSER);

        machineRecipe(out, MachineType.REFINERY,
                t, c, Items.BUCKET, Items.CAULDRON);

        machineRecipe(out, MachineType.STEPPER,
                t, c, Items.GLASS, comp(SimpleComponentId.FOCUS_LENS));

        machineRecipe(out, MachineType.UPGRADE_STATION_HV,
                t, c, Items.GOLD_INGOT, Items.CRAFTING_TABLE);
    }

    private static void registerEV(RecipeOutput out) {
        upgradeRecipe(out,
                MachineType.CZOCHRALSKI_PULLER_EV,
                MachineType.CZOCHRALSKI_PULLER);

        upgradeRecipe(out,
                MachineType.STEPPER_EV,
                MachineType.STEPPER);

        upgradeRecipe(out,
                MachineType.UPGRADE_STATION_EV,
                MachineType.UPGRADE_STATION_HV);
    }

    private static void registerIV(RecipeOutput out) {
        shaped(out, "machine_matter_compressor",
                machine(MachineType.MATTER_COMPRESSOR), 1,
                new String[]{"WNW", "PXP", "TKT"},
                'W', comp(SimpleComponentId.W_TI_PLATE),
                'N', cable(CableType.NIOBIUM_TITANIUM),
                'P', Items.PISTON,
                'X', machine(MachineType.ROLLING_MACHINE),
                'T', ingotItem(Material.TUNGSTEN),
                'K', si(SiliconMaterial.CONTROLLER));
    }

    private static void registerQV(RecipeOutput out) {
        shaped(out, "machine_euv_lithograph",
                machine(MachineType.EUV_LITHOGRAPH), 1,
                new String[]{"QKQ", "LXL", "WTW"},
                'Q', cable(CableType.QUANTUM),
                'K', si(SiliconMaterial.CONTROLLER),
                'L', comp(SimpleComponentId.FOCUS_LENS),
                'X', machine(MachineType.STEPPER_EV),
                'W', comp(SimpleComponentId.W_TI_PLATE),
                'T', transformer(TransformerTier.IV_QV));
    }

    private static void registerTransformers(RecipeOutput out) {
        Item lvMv = transformer(TransformerTier.LV_MV);
        Item mvHv = transformer(TransformerTier.MV_HV);
        Item hvEv = transformer(TransformerTier.HV_EV);
        Item evIv = transformer(TransformerTier.EV_IV);
        Item ivQv = transformer(TransformerTier.IV_QV);
        Item qvXv = transformer(TransformerTier.QV_XV);

        shaped(out, "transformer_lv_mv", lvMv, 1,
                new String[]{"PCP", "PKP", "PSP"},
                'P', ItemTags.PLANKS,
                'C', cable(CableType.COPPER_INSULATED),
                'K', comp(SimpleComponentId.COPPER_COIL),
                'S', cable(CableType.SILVER));

        shaped(out, "transformer_mv_hv", mvHv, 1,
                new String[]{" C ", "KXK", " S "},
                'C', cable(CableType.SILVER),
                'K', comp(SimpleComponentId.COPPER_COIL),
                'X', comp(SimpleComponentId.STEEL_CASING),
                'S', cable(CableType.TUNGSTEN));

        shaped(out, "transformer_hv_ev", hvEv, 1,
                new String[]{" C ", "EXE", " S "},
                'C', cable(CableType.TUNGSTEN),
                'E', comp(SimpleComponentId.ENERGY_CELL_HV),
                'X', mvHv,
                'S', cable(CableType.SUPERCONDUCTOR));

        shaped(out, "transformer_ev_iv", evIv, 1,
                new String[]{" C ", "EXE", " S "},
                'C', cable(CableType.SUPERCONDUCTOR),
                'E', comp(SimpleComponentId.NB3_SN_COIL),
                'X', hvEv,
                'S', cable(CableType.NIOBIUM_TITANIUM));

        shaped(out, "transformer_iv_qv", ivQv, 1,
                new String[]{" C ", "EXE", " S "},
                'C', cable(CableType.NIOBIUM_TITANIUM),
                'E', comp(SimpleComponentId.NB3_SN_COIL),
                'X', evIv,
                'S', cable(CableType.QUANTUM));

        shaped(out, "transformer_qv_xv", qvXv, 1,
                new String[]{" C ", "EXE", " S "},
                'C', cable(CableType.QUANTUM),
                'E', si(SiliconMaterial.CONTROLLER),
                'X', ivQv,
                'S', cable(CableType.EXO));

        // XV_SV отсутствует в предоставленном ModRecipesMachineBlocks.
    }

    private static void registerEnergyStorage(RecipeOutput out) {
        Item lv = storage(Tier.LV);
        Item mv = storage(Tier.MV);
        Item hv = storage(Tier.HV);
        Item ev = storage(Tier.EV);
        Item iv = storage(Tier.IV);
        Item qv = storage(Tier.QV);
        Item xv = storage(Tier.XV);

        shaped(out, "energy_storage_lv", lv, 1,
                new String[]{"ICI", "EEE", "ICI"},
                'I', Items.IRON_INGOT,
                'C', cable(CableType.COPPER_BARE),
                'E', comp(SimpleComponentId.ENERGY_CELL_LV));

        // Обычный shaped сохраняет раскладку, но не переносит заряд.
        shaped(out, "energy_storage_mv", mv, 1,
                new String[]{"SCS", "EXE", "SCS"},
                'S', ingotItem(Material.STEEL),
                'C', cable(CableType.COPPER_INSULATED),
                'E', comp(SimpleComponentId.ENERGY_CELL_MV),
                'X', lv);

        shaped(out, "energy_storage_hv", hv, 1,
                new String[]{"TCT", "EXE", "TCT"},
                'T', ingotItem(Material.TITANIUM),
                'C', cable(CableType.TUNGSTEN),
                'E', comp(SimpleComponentId.ENERGY_CELL_HV),
                'X', mv);

        shaped(out, "energy_storage_ev", ev, 1,
                new String[]{"KCK", "EXE", "KCK"},
                'K', comp(SimpleComponentId.TI_CASING),
                'C', cable(CableType.SUPERCONDUCTOR),
                'E', comp(SimpleComponentId.ENERGY_CELL_HV),
                'X', hv);

        shaped(out, "energy_storage_iv", iv, 1,
                new String[]{"KCK", "EXE", "KCK"},
                'K', comp(SimpleComponentId.W_TI_PLATE),
                'C', cable(CableType.NIOBIUM_TITANIUM),
                'E', comp(SimpleComponentId.NB3_SN_COIL),
                'X', ev);

        shaped(out, "energy_storage_qv", qv, 1,
                new String[]{"KCK", "EXE", "KCK"},
                'K', ingotItem(Material.PLATINUM),
                'C', cable(CableType.QUANTUM),
                'E', comp(SimpleComponentId.HE_LOOP_MODULE),
                'X', iv);

        shaped(out, "energy_storage_xv", xv, 1,
                new String[]{"KCK", "EXE", "KCK"},
                'K', ingotItem(Material.HAFNIUM),
                'C', cable(CableType.EXO),
                'E', si(SiliconMaterial.CONTROLLER),
                'X', qv);

        chargePadRecipe(out, Tier.LV, CableType.COPPER_BARE);
        chargePadRecipe(out, Tier.MV, CableType.COPPER_INSULATED);
        chargePadRecipe(out, Tier.HV, CableType.TUNGSTEN);
        chargePadRecipe(out, Tier.EV, CableType.SUPERCONDUCTOR);
        chargePadRecipe(out, Tier.IV, CableType.NIOBIUM_TITANIUM);
        chargePadRecipe(out, Tier.QV, CableType.QUANTUM);
        chargePadRecipe(out, Tier.XV, CableType.EXO);

        // Накопитель и площадка SV отсутствуют в legacy-исходнике.
    }

    private static void registerTools(RecipeOutput out) {
        Item steel = ingotItem(Material.STEEL);
        Item grit = dust(Material.DIAMOND);

        shapeless(out, "tool_seed_crystal",
                tool(SCToolType.SEED_CRYSTAL), 1,
                si(SiliconMaterial.ELECTRONIC_GRADE_SI),
                Items.DIAMOND);

        shapeless(out, "tool_diamond_wire_from_diamond",
                tool(SCToolType.DIAMOND_WIRE), 1,
                steel, steel,
                Items.DIAMOND, Items.DIAMOND,
                Items.STRING);

        shaped(out, "tool_diamond_blade_from_diamond",
                tool(SCToolType.DIAMOND_BLADE), 1,
                new String[]{" D ", "DSD", " D "},
                'D', Items.DIAMOND,
                'S', steel);

        shapeless(out, "tool_diamond_wire_from_dust",
                tool(SCToolType.DIAMOND_WIRE), 1,
                steel, steel, grit, Items.STRING);

        shapeless(out, "tool_diamond_blade_from_dust",
                tool(SCToolType.DIAMOND_BLADE), 1,
                steel, grit, grit);

        shapeless(out, "tool_photomask",
                tool(SCToolType.PHOTOMASK), 1,
                Items.GLASS_PANE,
                Items.QUARTZ,
                Items.QUARTZ,
                Items.GOLD_INGOT);

        moldRecipe(out, SCToolType.MOLD_PLATE,
                Items.HEAVY_WEIGHTED_PRESSURE_PLATE, steel);

        moldRecipe(out, SCToolType.MOLD_BLADE,
                Items.IRON_SWORD, steel);

        moldRecipe(out, SCToolType.MOLD_COIL,
                Items.STRING, steel);

        moldRecipe(out, SCToolType.MOLD_TARGET,
                Items.GOLD_INGOT, steel);

        moldRecipe(out, SCToolType.MOLD_LEAD_FRAME_3,
                Items.REDSTONE_TORCH, steel);

        moldRecipe(out, SCToolType.MOLD_LEAD_FRAME_16,
                Items.REPEATER, steel);

        moldRecipe(out, SCToolType.MOLD_LEAD_FRAME_40,
                Items.COMPARATOR, steel);
    }

    private static void registerMaterials(RecipeOutput out) {
        // Предполагаются методы hasTinyDust(), hasDust(), hasIngot()
        // и hasMetalBlock(). Material.java не предоставлен.
        for (Material m : Material.values()) {
            String stem = m.stem();

            if (m.hasTinyDust && m.hasDust) {
                shaped(out, "material_" + stem + "_dust_from_tiny_dust",
                        dust(m), 1,
                        new String[]{"TTT", "TTT", "TTT"},
                        'T', tinyDust(m));
            }

            if (m != Material.LEAD && m.hasMetalBlock()) {
                Item block = metalBlock(m);

                shaped(out, "material_" + stem + "_block_from_ingots",
                        block, 1,
                        new String[]{"III", "III", "III"},
                        'I', ingot(m));

                shapeless(out, "material_" + stem + "_ingots_from_block",
                        ingotItem(m), 9,
                        block);
            }

            // Dust/crushed/purified smelting & blasting (excluding Al/Mg) is registered
            // canonically by SCPhase1RecipesAndLoot.addProcessingRecipes(out).
        }

        // Bootstrap-металлы из описания legacy.
        // Ванильные рецепты Minecraft повторно не регистрируются.
        registerBootstrapSmelting(out, Material.COPPER);
        registerBootstrapSmelting(out, Material.TIN);
        registerBootstrapSmelting(out, Material.LEAD);
    }

    private static void registerBootstrapSmelting(
            RecipeOutput out,
            Material material
    ) {
        String stem = material.stem();
        Item result = ingotItem(material);

        // Варианты registry ID проверяются по фактическому реестру.
        // XP = 0.7 является допущением, исходный файл плавки отсутствует.
        String[] paths = {
                "raw_" + stem,
                "raw_ore_" + stem,
                stem + "_ore",
                "ore_" + stem,
                "stone_" + stem + "_ore",
                "ore_stone_" + stem,
                "deepslate_" + stem + "_ore",
                "deepslate_ore_" + stem,
                "ore_deepslate_" + stem
        };

        for (String path : paths) {
            BuiltInRegistries.ITEM
                    .getOptional(SiliconAgeMod.id(path))
                    .filter(item -> item != Items.AIR)
                    .ifPresent(input -> smelt(out,
                            "smelting_bootstrap_" + stem + "_from_" + path,
                            input, result, 0.7F));
        }
    }

    private static void machineRecipe(
            RecipeOutput out,
            MachineType type,
            ItemLike frame,
            ItemLike wire,
            ItemLike part,
            ItemLike core
    ) {
        shaped(out, "machine_" + type.id(),
                machine(type), 1,
                new String[]{"ACA", "PXP", "ACA"},
                'A', frame,
                'C', wire,
                'P', part,
                'X', core);
    }

    private static void upgradeRecipe(
            RecipeOutput out,
            MachineType ev,
            MachineType hv
    ) {
        shaped(out, "machine_" + ev.id(),
                machine(ev), 1,
                new String[]{"SCS", "CMC", "SCS"},
                'S', cable(CableType.SUPERCONDUCTOR),
                'C', si(SiliconMaterial.CONTROLLER),
                'M', machine(hv));
    }

    private static void chargePadRecipe(
            RecipeOutput out,
            Tier tier,
            CableType cableType
    ) {
        shaped(out, "charge_pad_" + tier.name().toLowerCase(Locale.ROOT),
                chargePad(tier), 1,
                new String[]{"PPP", "CXC"},
                'P', Items.HEAVY_WEIGHTED_PRESSURE_PLATE,
                'C', cable(cableType),
                'X', storage(tier));
    }

    private static void moldRecipe(
            RecipeOutput out,
            SCToolType type,
            ItemLike shape,
            ItemLike steel
    ) {
        shaped(out, "tool_" + type.name().toLowerCase(Locale.ROOT),
                tool(type), 1,
                new String[]{" S ", "SXS", " S "},
                'S', steel,
                'X', shape);
    }

    private static Item registeredItem(String path) {
        return BuiltInRegistries.ITEM
                .getOptional(SiliconAgeMod.id(path))
                .filter(item -> item != Items.AIR)
                .orElseThrow(() -> new IllegalStateException(
                        "Missing legacy recipe output: "
                                + SiliconAgeMod.id(path)));
    }
}
