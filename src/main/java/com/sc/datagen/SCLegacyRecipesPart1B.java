package com.sc.datagen;

import com.sc.item.ItemBatterySC.BatteryTier;
import com.sc.energy.CableType;
import com.sc.energy.Tier;
import com.sc.datagen.SCRecipeHelpers.TransformerTier;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorSuit;
import com.sc.init.SCContent5;
import com.sc.logistics.PipeType;
import com.sc.block.BlockTankSC.TankTier;
import com.sc.machine.MachineType;
import com.sc.material.Material;
import com.sc.material.SiliconMaterial;
import com.sc.machine.DrillHeadKind;
import com.sc.machine.QuarryModuleKind;
import com.sc.machine.SCToolType;
import com.sc.machine.UpgradeType;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Locale;

import static com.sc.datagen.SCRecipeHelpers.*;
import static com.sc.material.SimpleComponentId.*;

/**
 * Legacy crafting recipes, part 1B.
 *
 * Ограничения предоставленного API:
 * - shaped() не переносит заряд, жидкости и настройки CarryRecipe.
 * - shaped() не проверяет пустоту резервуара.
 * - ORE_LENS требует отдельного компонента типа линзы для полного паритета.
 * - Имена и порядок отсутствующих enum требуют проверки на проекте.
 *
 * Компиляция и datagen не запускались по требованию пользователя.
 */
public final class SCLegacyRecipesPart1B {

    private SCLegacyRecipesPart1B() {
    }

    public static void register(RecipeOutput out) {
        quarry(out);
        armorAndChips(out);
        batteries(out);
        svBlocks(out);
    }

    private static void quarry(RecipeOutput out) {
        Item transistor = si(SiliconMaterial.TRANSISTOR);
        Item controller = si(SiliconMaterial.CONTROLLER);
        Item wire = cable(CableType.COPPER_INSULATED);

        Item steelHead = drillHead(DrillHeadKind.valueOf("STEEL"));
        Item tungstenHead = drillHead(DrillHeadKind.valueOf("TUNGSTEN"));
        Item diamondHead = drillHead(DrillHeadKind.valueOf("DIAMOND"));
        Item exoHead = drillHead(DrillHeadKind.valueOf("EXO"));
        Item ironHead = drillHead(DrillHeadKind.valueOf("IRON"));

        // Обычный Ingredient по предмету допускает произвольный износ.
        shaped(out, "drill_head_steel", steelHead, 1,
                new String[]{"S S", "SXS", " S "},
                'S', ingot(Material.STEEL),
                'X', comp(STEEL_CASING));

        shaped(out, "drill_head_tungsten", tungstenHead, 1,
                new String[]{"W W", "WXW", " W "},
                'W', ingot(Material.TUNGSTEN),
                'X', steelHead);

        shaped(out, "drill_head_diamond", diamondHead, 1,
                new String[]{"D D", "DXD", " D "},
                'D', tool(SCToolType.DIAMOND_BLADE),
                'X', tungstenHead);

        shaped(out, "drill_head_exo", exoHead, 1,
                new String[]{"HEH", "CXC", "HEH"},
                'H', ingot(Material.HAFNIUM),
                'E', comp(ENERGY_CELL_HV),
                'C', controller,
                'X', diamondHead);

        shaped(out, "drill_head_iron", ironHead, 1,
                new String[]{"I I", "IXI", " I "},
                'I', Items.IRON_INGOT,
                'X', Items.IRON_BLOCK);

        Item lv = SCContent5.QUARRY_LV.asItem();
        Item mv = SCContent5.QUARRY_MV.asItem();
        Item hv = SCContent5.QUARRY_HV.asItem();
        Item ev = SCContent5.QUARRY_EV.asItem();
        Item xv = SCContent5.QUARRY_XV.asItem();

        shaped(out, "quarry_lv_iron_head", lv, 1,
                new String[]{"ITI", "KXK", "CHC"},
                'I', Items.IRON_INGOT,
                'T', Items.REPEATER,
                'K', comp(COPPER_COIL),
                'X', Items.IRON_BLOCK,
                'C', wire,
                'H', ironHead);

        shaped(out, "quarry_lv_steel_head", lv, 1,
                new String[]{"ITI", "KXK", "CHC"},
                'I', Items.IRON_INGOT,
                'T', Items.REPEATER,
                'K', comp(COPPER_COIL),
                'X', Items.IRON_BLOCK,
                'C', wire,
                'H', steelHead);

        // Legacy CarryRecipe.COPY.
        shaped(out, "quarry_mv", mv, 1,
                new String[]{"PCP", "KXK", "PCP"},
                'P', comp(TI_PLATE),
                'C', cable(CableType.SILVER),
                'K', comp(COPPER_COIL),
                'X', lv);

        shaped(out, "quarry_hv", hv, 1,
                new String[]{"PCP", "KXK", "PCP"},
                'P', comp(W_TI_PLATE),
                'C', cable(CableType.TUNGSTEN),
                'K', controller,
                'X', mv);

        shaped(out, "quarry_ev", ev, 1,
                new String[]{"PCP", "KXK", "PCP"},
                'P', comp(TI_CASING),
                'C', cable(CableType.SUPERCONDUCTOR),
                'K', comp(NB3_SN_COIL),
                'X', hv);

        module(out, "SPEED",
                comp(COPPER_COIL),
                upgrade(UpgradeType.OVERCLOCKER));

        module(out, "FORTUNE",
                comp(LENS),
                ingot(Material.PLATINUM));

        module(out, "SILK",
                comp(SENSOR),
                comp(PTFE_SHEET));

        module(out, "CRUSH",
                comp(COPPER_COIL),
                machine(MachineType.CRUSHER));

        module(out, "WASH",
                moduleItem("CRUSH"),
                machine(MachineType.ORE_WASHER));

        module(out, "PUMP",
                comp(COPPER_COIL),
                pipe(PipeType.STEEL));

        module(out, "MAGNET",
                comp(COPPER_COIL),
                ingot(Material.NEODYMIUM));

        module(out, "RADIUS",
                comp(SENSOR),
                comp(TI_PLATE));

        module(out, "SILENT",
                comp(POLYMER_PLATE),
                rubber());

        module(out, "AUTOSTOP",
                comp(SENSOR),
                controller);

        module(out, "TRASH",
                comp(SENSOR),
                comp(COMBUSTION_CHAMBER));

        module(out, "CENTRIFUGE",
                moduleItem("WASH"),
                machine(MachineType.CENTRIFUGE));

        module(out, "VEIN",
                comp(SENSOR),
                SCContent5.ORE_SCANNER.get());

        module(out, "DOUBLE",
                comp(NB3_SN_COIL),
                tungstenHead);

        module(out, "FLUID_GUARD",
                comp(PTFE_SHEET),
                comp(STEEL_CASING));

        module(out, "GENTLE",
                comp(SENSOR),
                comp(LENS));

        module(out, "REPAIR",
                controller,
                ingot(Material.TUNGSTEN));

        module(out, "ECONOMY",
                comp(CAPACITOR),
                comp(ENERGY_CELL_MV));

        module(out, "RESONATOR",
                comp(LENS),
                comp(HE_LOOP_MODULE));

        module(out, "STABILIZER",
                controller,
                comp(NB3_SN_COIL));

        module(out, "DEEP_SCAN",
                comp(HFO2_DIE),
                SCContent5.ORE_SCANNER.get());

        // Legacy CarryRecipe.EMPTY, tank meta 0.
        module(out, "TANK",
                comp(STEEL_CASING),
                tank(TankTier.values()[0]));

        module(out, "FLUID_VEIN",
                comp(SENSOR),
                moduleItem("PUMP"));

        module(out, "CHUNK_LOADER",
                Items.ENDER_EYE,
                Items.OBSIDIAN);

        module(out, "PICK",
                Items.DIAMOND_PICKAXE,
                controller);

        // Legacy CarryRecipe.COPY_DRY.
        shaped(out, "quarry_xv", xv, 1,
                new String[]{"HFH", "XQX", "CEC"},
                'H', ingot(Material.HAFNIUM),
                'F', comp(FUSION_CORE),
                'X', controller,
                'Q', ev,
                'C', cable(CableType.EXO),
                'E', exoHead);

        oreLenses(out, controller);

        shaped(out, "ore_scanner", SCContent5.ORE_SCANNER.get(), 1,
                new String[]{" L ", "SXS", " E "},
                'L', comp(LENS),
                'S', comp(SENSOR),
                'X', controller,
                'E', comp(ENERGY_CELL_LV));

        shapeless(out, "area_card", SCContent5.AREA_CARD.get(), 1,
                comp(POLYMER_PLATE),
                si(SiliconMaterial.MEMORY_CHIP),
                wire);
    }

    private static Item moduleItem(String name) {
        return quarryModule(QuarryModuleKind.valueOf(name));
    }

    private static void module(
            RecipeOutput out,
            String name,
            Object top,
            Object middle
    ) {
        shaped(out,
                "quarry_module_" + name.toLowerCase(Locale.ROOT),
                moduleItem(name), 1,
                new String[]{" A ", "WMW", " T "},
                'A', top,
                'W', cable(CableType.COPPER_INSULATED),
                'M', middle,
                'T', si(SiliconMaterial.TRANSISTOR));
    }

    /**
     * В исходнике OreEntry определяет перечень руд и metadata линз.
     * Его NeoForge-аналог не предоставлен.
     *
     * Здесь используется соглашение об именах зарегистрированных блоков.
     * Для точного переноса необходимо сопоставить список с OreEntry
     * и записывать разновидность линзы в компонент выходного ItemStack.
     *
     * В исходном паттерне три O, несмотря на комментарий про четыре руды.
     */
    private static void oreLenses(RecipeOutput out, Item controller) {
        String namespace = BuiltInRegistries.ITEM
                .getKey(SCContent5.ORE_LENS.get())
                .getNamespace();

        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (!namespace.equals(id.getNamespace())) {
                continue;
            }

            String path = id.getPath();

            boolean ore = path.startsWith("ore_")
                    || path.endsWith("_ore");

            if (!ore && !path.equals("limestone")) {
                continue;
            }

            Item input = BuiltInRegistries.BLOCK.get(id).asItem();

            if (input == Items.AIR) {
                continue;
            }

            shaped(out, "ore_lens_" + path,
                    SCContent5.ORE_LENS.get(), 1,
                    new String[]{" O ", "OLO", " X "},
                    'O', input,
                    'L', comp(LENS),
                    'X', controller);
        }
    }

    private static void armorAndChips(RecipeOutput out) {
        Item polymer = comp(POLYMER_PLATE);
        Item titanium = comp(TI_PLATE);
        Item frame = comp(POWER_CORE_FRAME);
        Item controller = si(SiliconMaterial.CONTROLLER);

        shapeless(out, "nano_helmet",
                armor(ArmorSuit.NANO, ArmorItem.Type.HELMET), 1,
                polymer, polymer,
                titanium,
                frame,
                controller,
                comp(FOCUS_LENS));

        shapeless(out, "nano_chestplate",
                armor(ArmorSuit.NANO, ArmorItem.Type.CHESTPLATE), 1,
                polymer, polymer, polymer, polymer,
                titanium, titanium,
                frame,
                controller);

        shapeless(out, "nano_leggings",
                armor(ArmorSuit.NANO, ArmorItem.Type.LEGGINGS), 1,
                polymer, polymer, polymer,
                titanium, titanium,
                frame,
                controller);

        shapeless(out, "nano_boots",
                armor(ArmorSuit.NANO, ArmorItem.Type.BOOTS), 1,
                polymer, polymer,
                titanium,
                frame,
                controller);

        chipTierOne(out, "SENSOR", comp(SENSOR));
        chipTierOne(out, "POWER", comp(TANTALUM_CAPACITOR));
        chipTierOne(out, "DEFENSE", comp(TI_PLATE));
        chipTierOne(out, "MOBILITY", comp(COPPER_COIL));
        chipTierOne(out, "UTILITY", comp(RESISTOR));
        chipTierOne(out, "CRYO_LOOP", comp(HE_LOOP_MODULE));
        chipTierOne(out, "CRYO_TANK", comp(PTFE_SHEET));
        chipTierOne(out, "OXYGEN_REGEN", comp(QUARTZ_CHAMBER));
        chipTierOne(out, "RECUPERATOR", comp(NB3_SN_COIL));
    }

    private static void chipTierOne(
            RecipeOutput out,
            String type,
            Item specialisation
    ) {
        ArmorChipKind kind = enumConstant(
                ArmorChipKind.class,
                type + "_1",
                type + "_I",
                type + "_T1",
                type + "_TIER_1",
                type + "1",
                type
        );

        shapeless(out,
                "armor_chip_" + type.toLowerCase(Locale.ROOT) + "_1",
                chip(kind), 1,
                si(SiliconMaterial.DIE),
                comp(CERAMIC_PACKAGE),
                si(SiliconMaterial.CONTROLLER),
                specialisation);
    }

    private static void batteries(RecipeOutput out) {
        Item lv = battery(BatteryTier.valueOf("LV"));
        Item mv = battery(BatteryTier.valueOf("MV"));
        Item hv = battery(BatteryTier.valueOf("HV"));
        Item ev = battery(BatteryTier.valueOf("EV"));
        Item qv = battery(BatteryTier.valueOf("QV"));
        Item xv = battery(BatteryTier.valueOf("XV"));
        Item sv = battery(BatteryTier.valueOf("SV"));

        Item controller = si(SiliconMaterial.CONTROLLER);

        // Legacy BatteryRecipeSC, metadata 0–6.
        shaped(out, "battery_lv", lv, 1,
                new String[]{" C ", "IWI", "IEI"},
                'C', cable(CableType.COPPER_BARE),
                'I', Items.IRON_INGOT,
                'W', si(SiliconMaterial.SI_WAFER),
                'E', comp(ENERGY_CELL_LV));

        shaped(out, "battery_mv", mv, 1,
                new String[]{" C ", "BEB", "KSK"},
                'C', cable(CableType.COPPER_INSULATED),
                'B', lv,
                'E', comp(ENERGY_CELL_MV),
                'K', comp(COPPER_COIL),
                'S', comp(STEEL_CASING));

        shaped(out, "battery_hv", hv, 1,
                new String[]{" C ", "BEB", "GDG"},
                'C', cable(CableType.TUNGSTEN),
                'B', mv,
                'E', comp(ENERGY_CELL_HV),
                'G', Items.GOLD_INGOT,
                'D', Items.DIAMOND);

        shaped(out, "battery_ev", ev, 1,
                new String[]{" C ", "BXB", "QTQ"},
                'C', cable(CableType.SUPERCONDUCTOR),
                'B', hv,
                'X', controller,
                'Q', Items.QUARTZ,
                'T', comp(TANTALUM_CAPACITOR));

        shaped(out, "battery_qv", qv, 1,
                new String[]{" C ", "BXB", "NMN"},
                'C', cable(CableType.QUANTUM),
                'B', ev,
                'X', controller,
                'N', comp(NB3_SN_COIL),
                'M', si(SiliconMaterial.MEMORY_CHIP));

        shaped(out, "battery_xv", xv, 1,
                new String[]{" C ", "BSB", "HXH"},
                'C', cable(CableType.EXO),
                'B', qv,
                'S', Items.NETHER_STAR,
                'H', ingot(Material.HAFNIUM),
                'X', controller);

        shaped(out, "battery_sv", sv, 1,
                new String[]{" C ", "BFB", "HSH"},
                'C', cable(CableType.SINGULAR),
                'B', xv,
                'F', comp(FUSION_CORE),
                'H', ingot(Material.HAFNIUM),
                'S', Items.NETHER_STAR);
    }

    private static void svBlocks(RecipeOutput out) {
        // Предполагается, что SV-контент зарегистрирован и доступен.
        Tier sv = Tier.valueOf("SV");
        Tier xv = Tier.valueOf("XV");

        Item xvStorage = storage(xv);
        Item svStorage = storage(sv);
        Item exoCore = battery(BatteryTier.valueOf("XV"));

        // Legacy StorageUpgradeRecipeSC.
        shaped(out, "energy_storage_sv", svStorage, 1,
                new String[]{"CFC", "BXB", "HCH"},
                'C', cable(CableType.EXO),
                'F', comp(FUSION_CORE),
                'B', exoCore,
                'X', xvStorage,
                'H', ingot(Material.HAFNIUM));

        // В переданном исходнике присутствует CableType.SINGULAR.
        shaped(out, "charge_pad_sv", chargePad(sv), 1,
                new String[]{"PPP", "CXC"},
                'P', Items.HEAVY_WEIGHTED_PRESSURE_PLATE,
                'C', cable(CableType.SINGULAR),
                'X', svStorage);

        TransformerTier xvSv = enumConstant(
                TransformerTier.class,
                "XV_SV", "XV_TO_SV", "XV"
        );

        TransformerTier qvXv = enumConstant(
                TransformerTier.class,
                "QV_XV", "QV_TO_XV", "QV"
        );

        shaped(out, "transformer_xv_sv", transformer(xvSv), 1,
                new String[]{"HCH", "EXE", "HCH"},
                'H', ingot(Material.HAFNIUM),
                'C', cable(CableType.EXO),
                'E', si(SiliconMaterial.CONTROLLER),
                'X', transformer(qvXv));
    }

    /**
     * Разрешение названий констант для enum, исходники которых
     * отсутствуют в переданном контексте.
     */
    private static <E extends Enum<E>> E enumConstant(
            Class<E> type,
            String... names
    ) {
        for (String name : names) {
            for (E constant : type.getEnumConstants()) {
                if (constant.name().equals(name)) {
                    return constant;
                }
            }
        }

        throw new IllegalStateException(
                "Missing " + type.getSimpleName()
                        + " constant for legacy recipe: "
                        + String.join(", ", names)
        );
    }
}
