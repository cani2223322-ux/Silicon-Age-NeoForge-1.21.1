package com.sc.datagen;

import static com.sc.datagen.SCRecipeHelpers.*;
import static com.sc.material.SimpleComponentId.*;

import com.sc.SiliconAgeMod;
import com.sc.item.ItemBatterySC.BatteryTier;
import com.sc.energy.CableType;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent5;
import com.sc.init.SCContent9;
import com.sc.block.BlockTankSC.TankTier;
import com.sc.machine.MachineType;
import com.sc.material.Material;
import com.sc.material.SiliconMaterial;
import com.sc.machine.SCToolType;
import com.sc.machine.UpgradeType;

import java.util.Locale;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/**
 * Legacy ModRecipesComponents + ModRecipesIdeasSC.
 *
 * Перенесены обычные shaped, shapeless и furnace smelting.
 * Машинные процессы и PasteRepairRecipeSC исключены.
 *
 * Ограничения предоставленных исходников:
 * - Имена отсутствующих enum и registry ID требуют сверки с проектом.
 * - CarryRecipe, StorageUpgradeRecipeSC, ChargeCarryRecipeSC и
 *   EmptyStorageRecipe требуют собственных сериализаторов для полного
 *   переноса заряда, улучшений и проверки пустых накопителей.
 *   Ниже сохранены их исходные сетки, ингредиенты и количества.
 * - В предоставленном ModRecipesIdeasSC нет рецептов Relay.
 * - Компиляция и запуск datagen не проверялись в режиме read-only.
 */
public final class SCLegacyRecipesPart3 {

    private SCLegacyRecipesPart3() {
    }

    public static void register(RecipeOutput out) {
        registerFrames(out);
        registerOpticsAndModules(out);
        registerCasingsAndCoils(out);
        registerEnergyCells(out);
        registerRubberVariants(out);
        registerHevea(out);
        registerFactories(out);

        registerBreachProtocols(out);
        registerCombatLootRecipes(out);
        registerCheaperRecipes(out);
        registerDataPort(out);
        registerEnergyBank(out);
    }

    // ================================================================
    // ModRecipesComponents
    // ================================================================

    private static void registerFrames(RecipeOutput out) {
        shaped(out, "p3_al_frame", comp(AL_FRAME), 1,
                new String[]{"X X", "   ", "X X"},
                'X', ingot(Material.ALUMINIUM));

        shaped(out, "p3_ti_frame", comp(TI_FRAME), 1,
                new String[]{"X X", "   ", "X X"},
                'X', ingot(Material.TITANIUM));

        shaped(out, "p3_quartz_chamber", comp(QUARTZ_CHAMBER), 1,
                new String[]{" X ", "X X", " X "},
                'X', Items.QUARTZ);

        shaped(out, "p3_power_core_frame", comp(POWER_CORE_FRAME), 1,
                new String[]{" S ", "SCS", " S "},
                'S', ingot(Material.STEEL),
                'C', si(SiliconMaterial.CONTROLLER));
    }

    private static void registerOpticsAndModules(RecipeOutput out) {
        shapeless(out, "p3_focus_lens", comp(FOCUS_LENS), 1,
                Items.GLASS,
                Items.DIAMOND);

        shapeless(out, "p3_sensor", comp(SENSOR), 1,
                si(SiliconMaterial.DIE),
                comp(FOCUS_LENS));

        shapeless(out, "p3_lens", comp(LENS), 1,
                Items.GLASS,
                Items.QUARTZ);

        shapeless(out, "p3_quartz_emitter", comp(QUARTZ_EMITTER), 1,
                comp(QUARTZ_CHAMBER),
                si(SiliconMaterial.CONTROLLER));

        shapeless(out, "p3_he_loop_module", comp(HE_LOOP_MODULE), 1,
                comp(LIQUID_HE_CELL),
                cable(CableType.SUPERCONDUCTOR),
                si(SiliconMaterial.CONTROLLER));

        shapeless(out, "p3_li_blanket_module", comp(LI_BLANKET_MODULE), 1,
                ingot(Material.LITHIUM),
                ingot(Material.LITHIUM),
                ingot(Material.LITHIUM),
                ingot(Material.LITHIUM),
                comp(TI_PLATE),
                si(SiliconMaterial.CONTROLLER));
    }

    private static void registerCasingsAndCoils(RecipeOutput out) {
        shaped(out, "p3_steel_casing", comp(STEEL_CASING), 1,
                new String[]{"XXX", "X X", "XXX"},
                'X', ingot(Material.STEEL));

        shaped(out, "p3_ti_casing", comp(TI_CASING), 1,
                new String[]{"XXX", "X X", "XXX"},
                'X', ingot(Material.TITANIUM));

        Item copper = cable(CableType.COPPER_BARE);

        shapeless(out, "p3_copper_coil", comp(COPPER_COIL), 1,
                copper, copper, copper, copper,
                Items.IRON_INGOT);

        shapeless(out, "p3_w_barrel", comp(W_BARREL), 1,
                ingot(Material.TUNGSTEN),
                ingot(Material.TUNGSTEN),
                ingot(Material.TUNGSTEN));

        shapeless(out, "p3_polymer_handle", comp(POLYMER_HANDLE), 1,
                comp(POLYMER_PLATE),
                comp(POLYMER_PLATE));
    }

    private static void registerEnergyCells(RecipeOutput out) {
        shapeless(out, "p3_energy_cell_lv", comp(ENERGY_CELL_LV), 1,
                ingot(Material.STEEL),
                cable(CableType.COPPER_BARE),
                cable(CableType.COPPER_BARE),
                ingot(Material.LEAD),
                ingot(Material.LEAD));

        shapeless(out, "p3_energy_cell_mv", comp(ENERGY_CELL_MV), 1,
                comp(ENERGY_CELL_LV),
                comp(ENERGY_CELL_LV),
                cable(CableType.SILVER),
                cable(CableType.SILVER),
                comp(TI_PLATE));

        shapeless(out, "p3_energy_cell_hv", comp(ENERGY_CELL_HV), 1,
                comp(ENERGY_CELL_MV),
                comp(ENERGY_CELL_MV),
                cable(CableType.TUNGSTEN),
                cable(CableType.TUNGSTEN),
                comp(W_TI_PLATE));
    }

    private static void registerRubberVariants(RecipeOutput out) {
        shapeless(out, "p3_rubber_blue", comp(RUBBER_BLUE), 1,
                rubber(),
                tinyDust(Material.SILVER));
    }

    private static void registerHevea(RecipeOutput out) {
        Item latex = comp(LATEX);
        Item log = SCContent1.HEVEA_LOG.asItem();

        smelt(out, "p3_rubber_from_latex",
                latex, rubber(), 0.2F);

        smelt(out, "p3_charcoal_from_hevea_log",
                log, Items.CHARCOAL, 0.15F);

        shapeless(out, "p3_jungle_planks_from_hevea_log",
                Items.JUNGLE_PLANKS, 4,
                log);

        shaped(out, "p3_hevea_tap", SCContent1.HEVEA_TAP.get(), 1,
                new String[]{" I", "S "},
                'I', cTag("ingots/iron"),
                'S', cTag("rods/wooden"));

        shaped(out, "p3_latex_cup", SCContent1.LATEX_CUP.asItem(), 2,
                new String[]{"B B", " B "},
                'B', Items.BRICK);

        shaped(out, "p3_sticky_piston_from_latex",
                Items.STICKY_PISTON, 1,
                new String[]{"L", "P"},
                'L', latex,
                'P', Items.PISTON);
    }

    // ================================================================
    // Factory assemblies
    // ================================================================

    private static void registerFactories(RecipeOutput out) {
        PlantKind ore = PlantKind.ORES;
        PlantKind oreAdv = PlantKind.ORES_ADV;
        PlantKind electronics = PlantKind.ELECTRONICS;
        PlantKind electronicsAdv = PlantKind.ELECTRONICS_ADV;
        PlantKind chemical = PlantKind.CHEMISTRY;
        PlantKind chemicalAdv = PlantKind.CHEMISTRY_ADV;

        PlantPartKind casing = part("CASING");
        PlantPartKind controller = part("CONTROLLER");

        Item plain = plant(ore, casing);
        Item elec = plant(electronics, casing);
        Item chem = plant(chemical, casing);

        Item transistor = si(SiliconMaterial.TRANSISTOR);
        Item memory = si(SiliconMaterial.MEMORY_CHIP);
        Item control = si(SiliconMaterial.CONTROLLER);

        // Ordinary Ore Processing Plant

        shaped(out, "p3_factory_ore_casing", plain, 8,
                new String[]{"III", "IBI", "III"},
                'I', cTag("ingots/iron"),
                'B', Items.BRICK);

        shaped(out, "p3_factory_ore_controller",
                plant(ore, controller), 1,
                new String[]{"FRF", "KDK", "FEF"},
                'F', plain,
                'R', cTag("dusts/redstone"),
                'K', comp(COPPER_COIL),
                'D', machine(MachineType.CRUSHER),
                'E', comp(ENERGY_CELL_MV));

        factoryParts(out, ore, "ore", false);

        // Improved Ore Processing Plant

        shaped(out, "p3_factory_ore_adv_casing",
                plant(oreAdv, casing), 8,
                new String[]{"CCC", "CSC", "CCC"},
                'C', plain,
                'S', ingot(Material.STEEL));

        shaped(out, "p3_factory_ore_adv_controller",
                plant(oreAdv, controller), 1,
                new String[]{"TST", "KFK", "TET"},
                'T', transistor,
                'S', ingot(Material.STEEL),
                'K', control,
                'F', plant(ore, controller),
                'E', comp(ENERGY_CELL_HV));

        factoryParts(out, oreAdv, "ore_adv", false);

        // Electronics Plant

        shaped(out, "p3_factory_electronics_casing", elec, 8,
                new String[]{"AGA", "GCG", "AGA"},
                'A', ingot(Material.ALUMINIUM),
                'G', Items.GLASS,
                'C', plain);

        shaped(out, "p3_factory_electronics_controller",
                plant(electronics, controller), 1,
                new String[]{"TMT", "KCE", "TMT"},
                'T', transistor,
                'M', memory,
                'K', control,
                'C', elec,
                'E', comp(ENERGY_CELL_MV));

        radiator(out, electronics, "electronics");
        factoryParts(out, electronics, "electronics", true);

        // Improved Electronics Plant

        shaped(out, "p3_factory_electronics_adv_casing",
                plant(electronicsAdv, casing), 8,
                new String[]{"CCC", "CSC", "CCC"},
                'C', elec,
                'S', ingot(Material.STEEL));

        shaped(out, "p3_factory_electronics_adv_controller",
                plant(electronicsAdv, controller), 1,
                new String[]{"TMT", "KFK", "TET"},
                'T', transistor,
                'M', memory,
                'K', control,
                'F', plant(electronics, controller),
                'E', comp(ENERGY_CELL_HV));

        radiator(out, electronicsAdv, "electronics_adv");
        factoryParts(out, electronicsAdv, "electronics_adv", true);

        // Chemical Plant

        shaped(out, "p3_factory_chemical_casing", chem, 8,
                new String[]{"LGL", "GCG", "LGL"},
                'L', ingot(Material.LEAD),
                'G', Items.GLASS,
                'C', plain);

        shaped(out, "p3_factory_chemical_controller",
                plant(chemical, controller), 1,
                new String[]{"TMT", "KRK", "TET"},
                'T', transistor,
                'M', memory,
                'K', control,
                'R', machine(MachineType.CHEM_REACTOR),
                'E', comp(ENERGY_CELL_HV));

        factoryParts(out, chemical, "chemical", true);

        // Improved Chemical Plant

        shaped(out, "p3_factory_chemical_adv_casing",
                plant(chemicalAdv, casing), 8,
                new String[]{"CCC", "CTC", "CCC"},
                'C', chem,
                'T', ingot(Material.TITANIUM));

        shaped(out, "p3_factory_chemical_adv_controller",
                plant(chemicalAdv, controller), 1,
                new String[]{"PTP", "EFE", "PTP"},
                'P', si(SiliconMaterial.PROCESSOR),
                'T', ingot(Material.TITANIUM),
                'F', plant(chemical, controller),
                'E', comp(ENERGY_CELL_HV));

        factoryParts(out, chemicalAdv, "chemical_adv", true);
    }

    private static void factoryParts(
            RecipeOutput out,
            PlantKind kind,
            String name,
            boolean glassVent
    ) {
        String prefix = "p3_factory_" + name + "_";

        Item casing = plant(kind, part("CASING"));
        Item vent = plant(kind, part("VENT"));

        shapeless(out, prefix + "vent", vent, 1,
                casing,
                glassVent ? Items.GLASS_PANE : Items.IRON_BARS);

        shapeless(out, prefix + "casing_from_vent", casing, 1,
                vent);

        shapeless(out, prefix + "item_hatch",
                plant(kind, part("ITEM_HATCH")), 1,
                casing,
                Items.CHEST,
                Items.HOPPER);

        shapeless(out, prefix + "fluid_hatch",
                plant(kind, part("FLUID_HATCH")), 1,
                casing,
                tank(TankTier.values()[0]),
                Items.BUCKET);

        shapeless(out, prefix + "socket",
                plant(kind, part("SOCKET")), 1,
                casing,
                cTag("dusts/redstone"));
    }

    private static void radiator(
            RecipeOutput out,
            PlantKind kind,
            String name
    ) {
        shapeless(out, "p3_factory_" + name + "_radiator",
                plant(kind, part("RADIATOR")), 1,
                plant(kind, part("CASING")),
                upgrade(UpgradeType.HEAT_SINK));
    }

    // ================================================================
    // ModRecipesIdeasSC — PD-6
    // ================================================================

    private static void registerBreachProtocols(RecipeOutput out) {
        Item matrix = mappedItem(
                SCContent9.RELICS, "BREAKDOWN_MATRIX");

        Item core = loot("shield_core");
        Item plasma = loot("plasma_condensate");
        Item firmware = loot("shell_firmware");
        Item scrap = loot("singular_scrap");
        Item thread = loot("induction_thread");
        Item coil = comp(NB3_SN_COIL);

        shapeless(out, "p3_breach_protocol_deaf_coils",
                mappedItem(SCContent9.BREACH_PROTOCOLS, "DEAF_COILS"), 1,
                matrix, core, core, coil, coil);

        shapeless(out, "p3_breach_protocol_short_fuse",
                mappedItem(SCContent9.BREACH_PROTOCOLS, "SHORT_FUSE"), 1,
                matrix, Items.TNT, Items.TNT, plasma, plasma);

        shapeless(out, "p3_breach_protocol_swarm",
                mappedItem(SCContent9.BREACH_PROTOCOLS, "SWARM"), 1,
                matrix, firmware, firmware, firmware, firmware);

        shapeless(out, "p3_breach_protocol_eclipse_shadow",
                mappedItem(SCContent9.BREACH_PROTOCOLS, "ECLIPSE_SHADOW"), 1,
                matrix, scrap, scrap, Items.ENDER_EYE);

        shapeless(out, "p3_breach_protocol_jamming",
                mappedItem(SCContent9.BREACH_PROTOCOLS, "JAMMING"), 1,
                matrix, thread, thread, thread, thread);
    }

    // ================================================================
    // OM-2
    // ================================================================

    private static void registerCombatLootRecipes(RecipeOutput out) {
        Item wafer = loot("natural_wafer");

        shapeless(out, "p3_he_loop_module_from_boiled_loop",
                comp(HE_LOOP_MODULE), 1,
                loot("boiled_loop"),
                comp(LIQUID_HE_CELL),
                cable(CableType.SUPERCONDUCTOR));

        shapeless(out, "p3_seed_crystal_from_natural_wafer",
                tool(SCToolType.SEED_CRYSTAL), 1,
                wafer,
                wafer,
                si(SiliconMaterial.ELECTRONIC_GRADE_SI));

        // Nanite Paste исходно производится только Chemical Reactor.
        // PasteRepairRecipeSC регистрируется отдельно.
    }

    // ================================================================
    // OM-4 — cheaper alternatives
    // ================================================================

    private static void registerCheaperRecipes(RecipeOutput out) {
        Item processor = si(SiliconMaterial.PROCESSOR);
        Item exo = si(SiliconMaterial.EXO_PROCESSOR);
        Item matrix = si(SiliconMaterial.SINGULAR_MATRIX);

        Item solarNano = gen(GeneratorType.SOLAR_NANO);
        Item solarQuantum = gen(GeneratorType.SOLAR_QUANTUM);

        Item quantumCable = cable(CableType.QUANTUM);
        Item exoCable = cable(CableType.EXO);

        Item hafnium = ingotItem(Material.HAFNIUM);
        Item loop = comp(HE_LOOP_MODULE);

        shapeless(out, "p3_solar_quantum_with_processor",
                solarQuantum, 1,
                solarNano, solarNano, solarNano,
                loop, loop,
                quantumCable, quantumCable,
                processor);

        shapeless(out, "p3_solar_exo_with_exo_processor",
                gen(GeneratorType.SOLAR_EXO), 1,
                solarQuantum, solarQuantum, solarQuantum,
                hafnium, hafnium,
                exoCable, exoCable,
                exo);

        // Legacy CarryRecipe.GENERATOR.
        // Для переноса состояния требуется специальный сериализатор.

        shaped(out, "p3_tokamak_with_processor",
                gen(GeneratorType.TOKAMAK), 1,
                new String[]{"NCN", "PF ", "NC "},
                'N', comp(NB3_SN_COIL),
                'C', quantumCable,
                'P', processor,
                'F', gen(GeneratorType.FUSION_REACTOR));

        shaped(out, "p3_exo_reactor_with_exo_processor",
                gen(GeneratorType.EXO_REACTOR), 1,
                new String[]{"HCH", "ET ", "HF "},
                'H', hafnium,
                'C', exoCable,
                'E', exo,
                'T', gen(GeneratorType.TOKAMAK),
                'F', comp(FUSION_CORE));

        // Legacy StorageUpgradeRecipeSC.
        // Обычный shaped не переносит заряд и установленные улучшения.

        shaped(out, "p3_storage_qv_with_processor",
                storage(Tier.QV), 1,
                new String[]{"KCK", "PX ", "KC "},
                'K', ingotItem(Material.PLATINUM),
                'C', quantumCable,
                'X', storage(Tier.IV),
                'P', processor);

        shaped(out, "p3_storage_xv_with_exo_processor",
                storage(Tier.XV), 1,
                new String[]{"KCK", "PX ", "KC "},
                'K', hafnium,
                'C', exoCable,
                'X', storage(Tier.QV),
                'P', exo);

        if (SCContent2.ENERGY_STORAGES.containsKey(Tier.SV)) {
            shaped(out, "p3_storage_sv_with_singular_matrix",
                    storage(Tier.SV), 1,
                    new String[]{"CFC", "MX ", "HCH"},
                    'C', exoCable,
                    'F', comp(FUSION_CORE),
                    'M', matrix,
                    'X', storage(Tier.XV),
                    'H', hafnium);
        }

        // Legacy ChargeCarryRecipeSC.carryFrom(armorStation).
        // Обычный shaped не переносит заряд.

        shaped(out, "p3_singular_station_with_singular_matrix",
                registeredItem("singular_station"), 1,
                new String[]{"GXG", "CAC", " M "},
                'G', SCContent5.GRAVITY_COIL.asItem(),
                'X', battery(BatteryTier.XV),
                'C', cable(CableType.SINGULAR),
                'A', registeredItem("armor_station"),
                'M', matrix);
    }

    // ================================================================
    // OM-5
    // ================================================================

    private static void registerDataPort(RecipeOutput out) {
        shaped(out, "p3_data_port",
                SCContent5.DATA_PORT.asItem(), 1,
                new String[]{"RKR", "CLP"},
                'R', Items.REDSTONE,
                'K', Items.COMPARATOR,
                'C', si(SiliconMaterial.CONTROLLER),
                'L', SCContent1.LEAD_BLOCK.asItem(),
                'P', comp(TI_PLATE));
    }

    // ================================================================
    // OM-7
    // ================================================================

    private static void registerEnergyBank(RecipeOutput out) {
        Item casing = SCContent2.ENERGY_BANK_CASING.asItem();
        Item small = SCContent2.ENERGY_BANK_CELL4.asItem();
        Item sv = storage(Tier.SV);
        Item matrix = si(SiliconMaterial.SINGULAR_MATRIX);

        shaped(out, "p3_energy_bank_casing", casing, 4,
                new String[]{"WHW", "HTH", "WHW"},
                'W', comp(W_TI_PLATE),
                'H', ingot(Material.HAFNIUM),
                'T', comp(TI_CASING));

        shaped(out, "p3_energy_bank_glass",
                SCContent2.ENERGY_BANK_GLASS.asItem(), 4,
                new String[]{" G ", "GCG", " G "},
                'G', SCContent1.LEAD_GLASS.asItem(),
                'C', casing);

        // Legacy EmptyStorageRecipe.
        // Требуется проверка отсутствия заряда и улучшений у SV.

        shaped(out, "p3_energy_bank_controller",
                SCContent2.ENERGY_BANK_CONTROLLER.asItem(), 1,
                new String[]{"EME", " C ", " S "},
                'E', si(SiliconMaterial.EXO_PROCESSOR),
                'M', matrix,
                'C', casing,
                'S', sv);

        shaped(out, "p3_energy_bank_cell4", small, 1,
                new String[]{"SCS", "P P"},
                'S', sv,
                'C', casing,
                'P', si(SiliconMaterial.PROCESSOR));

        shaped(out, "p3_energy_bank_cell16",
                SCContent2.ENERGY_BANK_CELL16.asItem(), 1,
                new String[]{" X ", "XMX", " X "},
                'X', small,
                'M', matrix);

        for (Tier tier : Tier.values()) {
            CableType type = energyBankCable(tier);

            if (type == null) {
                continue;
            }

            var port = SCContent2.ENERGY_BANK_PORTS.get(tier);

            if (port == null) {
                throw new IllegalStateException(
                        "Missing Energy Bank port for tier " + tier);
            }

            shapeless(out,
                    "p3_energy_bank_port_"
                            + tier.name().toLowerCase(Locale.ROOT),
                    port.asItem(), 1,
                    casing,
                    cable(type),
                    si(SiliconMaterial.CONTROLLER));
        }
    }

    /**
     * Исходный алгоритм om7Cable выбирает первый изолированный
     * кабель соответствующего уровня либо первый доступный.
     *
     * Поддерживает accessor-методы и публичные поля CableType.
     */
    private static CableType energyBankCable(Tier tier) {
        CableType fallback = null;

        for (CableType type : CableType.values()) {
            if (type.tier != tier) {
                continue;
            }
            if (type.insulated) {
                return type;
            }
            if (fallback == null) {
                fallback = type;
            }
        }

        return fallback;
    }

    // ================================================================
    // Resolution helpers for declarations absent from supplied sources
    // ================================================================

    private static PlantPartKind part(String name) {
        return PlantPartKind.valueOf(name);
    }

    private static <E extends Enum<E>> E enumValue(
            Class<E> type,
            String... candidates
    ) {
        for (String candidate : candidates) {
            for (E value : type.getEnumConstants()) {
                if (value.name().equals(candidate)) {
                    return value;
                }
            }
        }

        throw new IllegalStateException(
                "Missing " + type.getSimpleName()
                        + " constant for "
                        + String.join(", ", candidates));
    }

    private static Item mappedItem(Map<?, ?> map, String enumName) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof Enum<?> key)
                    || !key.name().equals(enumName)) {
                continue;
            }

            Object value = entry.getValue();

            if (value instanceof ItemLike itemLike) {
                return itemLike.asItem();
            }

            if (value instanceof java.util.function.Supplier<?> supplier
                    && supplier.get() instanceof ItemLike itemLike) {
                return itemLike.asItem();
            }

            throw new IllegalStateException(
                    "Unsupported registry holder for " + enumName);
        }

        throw new IllegalStateException(
                "Missing registered item for " + enumName);
    }

    private static Item loot(String name) {
        return registeredItem(
                name,
                "combat_loot_" + name,
                "loot_" + name,
                "combat_" + name);
    }

    private static Item registeredItem(String... paths) {
        for (String path : paths) {
            var id = SiliconAgeMod.id(path);
            var item = BuiltInRegistries.ITEM.getOptional(id);

            if (item.isPresent() && item.get() != Items.AIR) {
                return item.get();
            }
        }

        throw new IllegalStateException(
                "Missing Silicon Age item. Checked registry paths: "
                        + String.join(", ", paths));
    }
}
