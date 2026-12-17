package com.sc.datagen;

import com.sc.item.ItemBatterySC.BatteryTier;
import com.sc.energy.CableType;
import com.sc.energy.Tier;
import com.sc.datagen.SCRecipeHelpers.TransformerTier;
import com.sc.equipment.BladeType;
import com.sc.equipment.DrillType;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.SawType;
import com.sc.equipment.WeaponType;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.init.SCContent5;
import com.sc.init.SCContent7;
import com.sc.init.SCContent8;
import com.sc.init.SCContent10;
import com.sc.init.SCContent11;
import com.sc.logistics.PipeType;
import com.sc.material.Material;
import com.sc.material.SiliconMaterial;
import com.sc.machine.UpgradeType;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import java.util.Locale;

import static com.sc.datagen.SCRecipeHelpers.*;
import static com.sc.material.SimpleComponentId.*;

/**
 * Legacy ModRecipesCrafting_part2.java — exact 1-to-1 crafting-table recipes.
 */
public final class SCLegacyRecipesPart2 {

    private SCLegacyRecipesPart2() {
    }

    private static CableType cableOf(Tier t) {
        CableType best = CableType.COPPER_BARE;
        for (CableType c : CableType.values()) {
            if (c.tier == t) {
                return c;
            }
            if (c.tier.ordinal() < t.ordinal() && c.tier.ordinal() >= best.tier.ordinal()) {
                best = c;
            }
        }
        return best;
    }

    private static BatteryTier batteryTier(int legacyMeta) {
        BatteryTier[] values = BatteryTier.values();
        return values[Math.clamp(legacyMeta, 0, values.length - 1)];
    }

    private static TransformerTier transformerTier(int legacyMeta) {
        TransformerTier[] values = TransformerTier.values();
        return values[Math.clamp(legacyMeta, 0, values.length - 1)];
    }

    public static void register(RecipeOutput out) {
        wireless(out);
        radiation(out);
        singularCrafts(out);
        weaponsAndField(out);
        upgrades(out);
        tubeParts(out);
        tanks(out);
        manual(out);
        bridge(out);
        pe1(out);
    }

    private static void wireless(RecipeOutput out) {
        Item controller = si(SiliconMaterial.CONTROLLER);

        shapeless(out, "link_card",
                SCContent2.LINK_CARD.asItem(), 1,
                Items.PAPER,
                Items.REDSTONE,
                si(SiliconMaterial.TRANSISTOR),
                cable(CableType.COPPER_BARE));

        for (Tier tier : Tier.values()) {
            String suffix = tier.name().toLowerCase(Locale.ROOT);
            Item wire = cable(cableOf(tier));
            Item energyStorage = storage(tier);

            shaped(out, "wireless_tx_" + suffix,
                    SCContent2.WIRELESS_TX.get(tier).asItem(), 1,
                    new String[]{" E ", "CSC", "IXI"},
                    'E', Items.ENDER_PEARL,
                    'C', wire,
                    'S', energyStorage,
                    'I', Items.IRON_INGOT,
                    'X', controller);

            shaped(out, "wireless_rx_" + suffix,
                    SCContent2.WIRELESS_RX.get(tier).asItem(), 1,
                    new String[]{" E ", "CSC", "IXI"},
                    'E', Items.ENDER_EYE,
                    'C', wire,
                    'S', energyStorage,
                    'I', Items.IRON_INGOT,
                    'X', controller);
        }

        shaped(out, "quantum_translator",
                SCContent2.QUANTUM_TRANSLATOR.asItem(), 1,
                new String[]{"HCH", "XSX", "HCH"},
                'H', ingot(Material.HAFNIUM),
                'C', cable(CableType.EXO),
                'X', controller,
                'S', storage(Tier.XV));

        shaped(out, "entangled_crystal",
                SCContent2.ENTANGLED_CRYSTAL.asItem(), 1,
                new String[]{"PDP", "EQE", "PMP"},
                'P', Items.ENDER_PEARL,
                'D', Items.DIAMOND,
                'E', Items.ENDER_EYE,
                'Q', battery(batteryTier(4)),
                'M', si(SiliconMaterial.MEMORY_CHIP));
    }

    private static void radiation(RecipeOutput out) {
        var lead = ingot(Material.LEAD);
        Item window = SCContent1.LEAD_GLASS.asItem();
        Item transistor = si(SiliconMaterial.TRANSISTOR);

        shaped(out, "lead_block",
                SCContent1.LEAD_BLOCK.asItem(), 1,
                new String[]{"LLL", "LLL", "LLL"},
                'L', lead);

        shapeless(out, "lead_ingots_from_lead_block",
                ingotItem(Material.LEAD), 9,
                SCContent1.LEAD_BLOCK.asItem());

        shaped(out, "lead_glass",
                window, 5,
                new String[]{"GLG", "LGL", "GLG"},
                'G', Items.GLASS,
                'L', lead);

        shaped(out, "lead_helmet",
                SCContent5.LEAD_HELMET.asItem(), 1,
                new String[]{"LKL", "LGL"},
                'L', lead,
                'K', Items.LEATHER,
                'G', window);

        shaped(out, "lead_chestplate",
                SCContent5.LEAD_CHESTPLATE.asItem(), 1,
                new String[]{"L L", "LKL", "LLL"},
                'L', lead,
                'K', Items.LEATHER);

        shaped(out, "lead_leggings",
                SCContent5.LEAD_LEGGINGS.asItem(), 1,
                new String[]{"LKL", "L L", "L L"},
                'L', lead,
                'K', Items.LEATHER);

        shaped(out, "lead_boots",
                SCContent5.LEAD_BOOTS.asItem(), 1,
                new String[]{"K K", "L L", "L L"},
                'L', lead,
                'K', Items.LEATHER);

        shaped(out, "dosimeter",
                SCContent5.DOSIMETER.asItem(), 1,
                new String[]{"IGI", "RTR", "ILI"},
                'I', Items.IRON_INGOT,
                'G', Items.GLASS_PANE,
                'R', Items.REDSTONE,
                'T', transistor,
                'L', lead);

        shapeless(out, "radioprotector",
                SCContent5.RADIOPROTECTOR.asItem(), 2,
                Items.GLASS_BOTTLE,
                Items.SUGAR,
                Items.GLOWSTONE_DUST,
                dust(Material.CARBON));

        shaped(out, "upgrade_rad_shielding",
                upgrade(UpgradeType.RAD_SHIELDING), 1,
                new String[]{"LBL", "ITI", "LBL"},
                'L', lead,
                'B', cTag("storage_blocks/lead"),
                'I', Items.IRON_INGOT,
                'T', transistor);

        shaped(out, "shower",
                SCContent5.SHOWER.asItem(), 1,
                new String[]{"IPI", "GBG", "ICI"},
                'I', Items.IRON_INGOT,
                'P', pipe(PipeType.COPPER),
                'G', window,
                'B', Items.BUCKET,
                'C', cable(CableType.SILVER));

        shaped(out, "armor_station",
                SCContent7.ARMOR_STATION.asItem(), 1,
                new String[]{"KPK", "TXT", "ICI"},
                'K', Items.PISTON,
                'P', chargePad(Tier.MV),
                'T', SCContent0.TANK_STEEL.asItem(),
                'X', si(SiliconMaterial.CONTROLLER),
                'I', Items.IRON_INGOT,
                'C', cable(cableOf(Tier.MV)));
    }

    private static void singularCrafts(RecipeOutput out) {
        Item coil = SCContent5.GRAVITY_COIL.asItem();
        var hf = ingot(Material.HAFNIUM);
        Item singularCable = cable(CableType.SINGULAR);

        shaped(out, "singular_station",
                SCContent7.SINGULAR_STATION.asItem(), 1,
                new String[]{"GXG", "CAC", "HFH"},
                'G', coil,
                'X', battery(batteryTier(5)),
                'C', singularCable,
                'A', SCContent7.ARMOR_STATION.asItem(),
                'F', comp(FUSION_CORE),
                'H', hf);

        shaped(out, "grav_stabiliser",
                SCContent7.GRAV_STABILISER.asItem(), 1,
                new String[]{"HMH", " G ", "HCH"},
                'H', hf,
                'M', comp(MATTER_CAPSULE),
                'G', coil,
                'C', singularCable);

        shaped(out, "singular_matter_cell",
                SCContent5.SINGULAR_MATTER_CELL.asItem(), 1,
                new String[]{" T ", "GHG", " T "},
                'T', comp(TI_PLATE),
                'G', Items.GLASS_PANE,
                'H', hf);

        Item crumb = SCContent10.SINGULAR_CRUMB.asItem();

        shapeless(out, "singular_clot",
                SCContent10.SINGULAR_CLOT.asItem(), 1,
                crumb, crumb, crumb,
                crumb, crumb, crumb,
                crumb, crumb, crumb);
    }

    private static void weaponsAndField(RecipeOutput out) {
        Item controller = si(SiliconMaterial.CONTROLLER);
        Item coil = comp(COPPER_COIL);
        Item tiPlate = comp(TI_PLATE);
        Item frame = comp(POWER_CORE_FRAME);
        Item mvCell = comp(ENERGY_CELL_MV);
        Item steelCasing = comp(STEEL_CASING);
        Item focusLens = comp(FOCUS_LENS);
        Item tiCasing = comp(TI_CASING);
        Item tungsten = cable(CableType.TUNGSTEN);

        shapeless(out, "ion_cutter",
                weapon(WeaponType.ION_CUTTER), 1,
                comp(POLYMER_HANDLE),
                focusLens,
                controller,
                comp(ENERGY_CELL_LV));

        shapeless(out, "pulse_emitter",
                weapon(WeaponType.PULSE_EMITTER), 1,
                steelCasing,
                coil, coil,
                controller,
                mvCell);

        shapeless(out, "nano_drill",
                drill(DrillType.NANO), 1,
                steelCasing,
                coil, coil,
                tiPlate, tiPlate,
                frame,
                controller,
                mvCell);

        shapeless(out, "nano_saw",
                saw(SawType.NANO), 1,
                steelCasing,
                coil, coil,
                tiPlate,
                Items.SHEARS,
                frame,
                controller,
                mvCell);

        shapeless(out, "nano_blade",
                blade(BladeType.NANO), 1,
                comp(POLYMER_HANDLE),
                tiPlate, tiPlate,
                focusLens,
                coil,
                frame,
                controller,
                mvCell);

        shapeless(out, "plasma_rifle",
                weapon(WeaponType.PLASMA_RIFLE), 1,
                tiCasing,
                comp(W_BARREL), comp(W_BARREL),
                comp(QUARTZ_CHAMBER),
                controller,
                comp(ENERGY_CELL_HV));

        shapeless(out, "field_generator",
                SCContent5.FIELD_GENERATOR.asItem(), 1,
                tiCasing, tiCasing, tiCasing, tiCasing,
                comp(QUARTZ_EMITTER),
                controller, controller,
                tungsten, tungsten);

        shapeless(out, "field_link_module",
                SCContent5.FIELD_LINK_MODULE.asItem(), 1,
                Items.QUARTZ,
                cable(CableType.SUPERCONDUCTOR),
                controller);
    }

    private static void upgrades(RecipeOutput out) {
        Item transistor = si(SiliconMaterial.TRANSISTOR);
        Item controller = si(SiliconMaterial.CONTROLLER);
        Item wire = cable(CableType.COPPER_INSULATED);
        Item coil = comp(COPPER_COIL);
        Item wrench = SCContent0.WRENCH.asItem();
        Item wrenchElectric = SCContent0.WRENCH_ELECTRIC.asItem();
        Item transformerUpgrade = upgrade(UpgradeType.TRANSFORMER);

        shaped(out, "wrench",
                wrench, 1,
                new String[]{"S S", " S ", " S "},
                'S', ingot(Material.STEEL));

        shaped(out, "wrench_electric",
                wrenchElectric, 1,
                new String[]{" K ", "CWC", " E "},
                'K', coil,
                'C', wire,
                'W', wrench,
                'E', comp(ENERGY_CELL_LV));

        shaped(out, "wrench_quantum",
                SCContent0.WRENCH_QUANTUM.asItem(), 1,
                new String[]{"PKP", "CWC", "PEP"},
                'P', comp(W_TI_PLATE),
                'K', controller,
                'C', cable(CableType.TUNGSTEN),
                'W', wrenchElectric,
                'E', comp(ENERGY_CELL_HV));

        shaped(out, "upgrade_overclocker",
                upgrade(UpgradeType.OVERCLOCKER), 1,
                new String[]{"CCC", "WTW"},
                'C', comp(CAPACITOR),
                'W', wire,
                'T', transistor);

        shaped(out, "upgrade_transformer",
                transformerUpgrade, 1,
                new String[]{"GGG", "WXW", "GTG"},
                'G', Items.GLASS,
                'W', wire,
                'X', transformer(transformerTier(0)),
                'T', transistor);

        shaped(out, "upgrade_energy_storage",
                upgrade(UpgradeType.ENERGY_STORAGE), 1,
                new String[]{"PPP", "WEW", "PTP"},
                'P', ItemTags.PLANKS,
                'W', wire,
                'E', comp(ENERGY_CELL_LV),
                'T', transistor);

        shaped(out, "upgrade_ejector",
                upgrade(UpgradeType.EJECTOR), 1,
                new String[]{"IPI", "WTW"},
                'I', ingot(Material.TIN),
                'P', Items.PISTON,
                'W', wire,
                'T', transistor);

        shaped(out, "upgrade_puller",
                upgrade(UpgradeType.PULLER), 1,
                new String[]{"IPI", "WTW"},
                'I', ingot(Material.TIN),
                'P', Items.STICKY_PISTON,
                'W', wire,
                'T', transistor);

        shaped(out, "upgrade_heat_sink",
                upgrade(UpgradeType.HEAT_SINK), 1,
                new String[]{"AAA", "CCC", "AAA"},
                'A', ingot(Material.ALUMINIUM),
                'C', ingot(Material.COPPER));

        shaped(out, "upgrade_tank_extension",
                upgrade(UpgradeType.TANK_EXTENSION), 1,
                new String[]{"IGI", "WXW", " T "},
                'I', ingot(Material.TIN),
                'G', Items.GLASS,
                'W', wire,
                'X', SCContent0.TANK_STEEL.asItem(),
                'T', transistor);

        shaped(out, "upgrade_quality",
                upgrade(UpgradeType.QUALITY), 1,
                new String[]{" L ", "SXS", " T "},
                'L', comp(LENS),
                'S', comp(SENSOR),
                'X', controller,
                'T', transistor);

        shaped(out, "upgrade_output_splitter",
                upgrade(UpgradeType.OUTPUT_SPLITTER), 1,
                new String[]{"PKP", "TXT", "PKP"},
                'P', cable(CableType.TUNGSTEN),
                'K', Items.COMPARATOR,
                'T', transformer(transformerTier(2)),
                'X', transformerUpgrade);

        shaped(out, "upgrade_farm_range",
                upgrade(UpgradeType.FARM_RANGE), 1,
                new String[]{"SBS", "BCB", "SBS"},
                'S', SCContent1.HEVEA_SAPLING.asItem(),
                'B', Items.BONE_MEAL,
                'C', coil);

        shaped(out, "upgrade_farm_felling",
                upgrade(UpgradeType.FARM_FELLING), 1,
                new String[]{" A ", "ICI", " I "},
                'A', Items.IRON_AXE,
                'I', ingot(Material.IRON),
                'C', coil);

        shaped(out, "upgrade_tree_shears",
                upgrade(UpgradeType.TREE_SHEARS), 1,
                new String[]{" S ", "ICI", " I "},
                'S', Items.SHEARS,
                'I', ingot(Material.IRON),
                'C', coil);

        shaped(out, "upgrade_tree_tap",
                upgrade(UpgradeType.TREE_TAP), 1,
                new String[]{" B ", "ICI", " I "},
                'B', Items.BUCKET,
                'I', ingot(Material.IRON),
                'C', coil);

        shaped(out, "upgrade_adaptive_transformer",
                upgrade(UpgradeType.ADAPTIVE_TRANSFORMER), 1,
                new String[]{"GKG", "TXT", "GCG"},
                'G', Items.GOLD_INGOT,
                'K', Items.COMPARATOR,
                'T', transistor,
                'X', transformerUpgrade,
                'C', controller);
    }

    private static void tubeParts(RecipeOutput out) {
        Item basic = SCContent3.ITEM_FILTER_BASIC.asItem();
        Item bareCopper = cable(CableType.COPPER_BARE);

        shaped(out, "item_filter_basic",
                basic, 1,
                new String[]{" P ", "PHP", " W "},
                'P', Items.PAPER,
                'H', Items.HOPPER,
                'W', bareCopper);

        shaped(out, "item_filter_advanced",
                SCContent3.ITEM_FILTER_ADVANCED.asItem(), 1,
                new String[]{" G ", "CFC", " G "},
                'G', ingot(Material.GOLD),
                'C', Items.COMPARATOR,
                'F', basic);

        shaped(out, "fluid_filter",
                SCContent3.FLUID_FILTER.asItem(), 1,
                new String[]{" P ", "PBP", " W "},
                'P', Items.PAPER,
                'B', Items.BUCKET,
                'W', bareCopper);

        shaped(out, "tube_speed_upgrade",
                SCContent3.TUBE_SPEED_UPGRADE.asItem(), 1,
                new String[]{" I ", "PTP", " I "},
                'I', Items.IRON_INGOT,
                'P', Items.PISTON,
                'T', si(SiliconMaterial.TRANSISTOR));
    }

    private static void tanks(RecipeOutput out) {
        shaped(out, "tank_steel",
                SCContent0.TANK_STEEL.asItem(), 1,
                new String[]{"IGI", "G G", "IGI"},
                'I', ingot(Material.STEEL),
                'G', Items.GLASS);
    }

    private static void manual(RecipeOutput out) {
        shapeless(out, "manual",
                SCContent11.MANUAL.asItem(), 1,
                Items.BOOK,
                comp(RESISTOR),
                cable(CableType.COPPER_BARE));
    }

    private static void bridge(RecipeOutput out) {
        Item ctl = si(SiliconMaterial.CONTROLLER);
        Item mem = si(SiliconMaterial.MEMORY_CHIP);
        Item tp = comp(TI_PLATE);
        var hf = ingot(Material.HAFNIUM);
        Item exo = cable(CableType.EXO);
        Item sing = cable(CableType.SINGULAR);
        Item nb = comp(NB3_SN_PLATE);
        Item cap = comp(MATTER_CAPSULE);
        Item sen = comp(SENSOR);
        Item eye = Items.ENDER_EYE;
        Item obs = Items.OBSIDIAN;
        Item ground = SCContent8.BRIDGE_REMOTE.asItem();

        shaped(out, "bridge_controller",
                SCContent8.BRIDGE_CONTROLLER.asItem(), 1,
                new String[]{"XPX", "EOE", "GKG"},
                'X', ctl,
                'P', mem,
                'E', exo,
                'O', eye,
                'G', hf,
                'K', comp(TI_CASING));

        shaped(out, "bridge_capacitor",
                SCContent8.BRIDGE_CAPACITOR.asItem(), 1,
                new String[]{"GCG", "CQC", "GCG"},
                'G', hf,
                'C', comp(TANTALUM_CAPACITOR),
                'Q', battery(batteryTier(4)));

        shaped(out, "bridge_energy_port",
                SCContent8.BRIDGE_ENERGY_PORT.asItem(), 1,
                new String[]{"TET", "EXE", "TET"},
                'T', tp,
                'E', exo,
                'X', ctl);

        shaped(out, "bridge_gas_port",
                SCContent8.BRIDGE_GAS_PORT.asItem(), 1,
                new String[]{"TPT", "PBP", "TPT"},
                'T', tp,
                'P', pipe(PipeType.TITANIUM),
                'B', SCContent0.TANK_STEEL.asItem());

        shaped(out, "bridge_focuser",
                SCContent8.BRIDGE_FOCUSER.asItem(), 2,
                new String[]{"NZN", "SMS", "NZN"},
                'N', nb,
                'Z', Items.NETHER_STAR,
                'S', sing,
                'M', cap);

        shaped(out, "bridge_nav_computer",
                SCContent8.BRIDGE_NAV_COMPUTER.asItem(), 1,
                new String[]{"PCP", "DXD", "TTT"},
                'P', mem,
                'C', Items.COMPASS,
                'D', sen,
                'X', ctl,
                'T', tp);

        shaped(out, "bridge_mass_compensator",
                SCContent8.BRIDGE_MASS_COMPENSATOR.asItem(), 1,
                new String[]{"NGN", "GOG", "NGN"},
                'N', nb,
                'G', hf,
                'O', SCContent5.GRAVITY_COIL.asItem());

        shaped(out, "bridge_ring_cooler",
                SCContent8.BRIDGE_RING_COOLER.asItem(), 1,
                new String[]{"CLC", "LHL", "CLC"},
                'C', comp(COPPER_COIL),
                'L', comp(PTFE_SHEET),
                'H', comp(HE_LOOP_MODULE));

        shaped(out, "bridge_portal_shield",
                SCContent8.BRIDGE_PORTAL_SHIELD.asItem(), 1,
                new String[]{"OFO", "DXD", "OOO"},
                'O', obs,
                'F', comp(FOCUS_LENS),
                'D', sen,
                'X', ctl);

        shaped(out, "bridge_receiver_beacon",
                SCContent8.BRIDGE_RECEIVER_BEACON.asItem(), 1,
                new String[]{"LOL", "EXE", "TTT"},
                'L', Items.GLOWSTONE_DUST,
                'O', eye,
                'E', exo,
                'X', ctl,
                'T', tp);

        shaped(out, "bridge_dim_anchor",
                SCContent8.BRIDGE_DIM_ANCHOR.asItem(), 1,
                new String[]{"BOB", "SMS", "BGB"},
                'B', obs,
                'O', eye,
                'S', sing,
                'M', cap,
                'G', hf);

        shaped(out, "bridge_remote_ground",
                ground, 1,
                new String[]{"LIL", "TXT", "TVT"},
                'L', comp(POLYMER_PLATE),
                'I', comp(QUARTZ_EMITTER),
                'T', tp,
                'X', ctl,
                'V', battery(batteryTier(3)));

        shaped(out, "coordinator",
                SCContent8.COORDINATOR.asItem(), 1,
                new String[]{"TRT", "GCG", "TRT"},
                'T', tp,
                'R', Items.REDSTONE,
                'G', Items.GLASS_PANE,
                'C', Items.COMPASS);

        shaped(out, "bridge_link_module",
                SCContent8.BRIDGE_LINK_MODULE.asItem(), 1,
                new String[]{"GOG", "PXP", "GSG"},
                'G', hf,
                'O', eye,
                'P', mem,
                'X', ctl,
                'S', sing);
    }

    private static void pe1(RecipeOutput out) {
        Item controller = si(SiliconMaterial.CONTROLLER);
        Item coil = comp(COPPER_COIL);
        Item capacitor = comp(CAPACITOR);
        Item tantalum = comp(TANTALUM_CAPACITOR);
        Item lens = comp(FOCUS_LENS);
        Item sensor = comp(SENSOR);
        Item hvCell = comp(ENERGY_CELL_HV);

        shapeless(out, "emp_gun",
                SCContent7.EMP_GUN.asItem(), 1,
                weapon(WeaponType.PULSE_EMITTER),
                coil, coil,
                capacitor, capacitor,
                lens,
                sensor,
                controller,
                hvCell);

        shapeless(out, "emp_module_capacity",
                empModule(EmpModuleKind.CAPACITY), 1,
                hvCell,
                capacitor, capacitor,
                coil);

        shapeless(out, "emp_module_focus",
                empModule(EmpModuleKind.FOCUS), 1,
                lens, lens,
                sensor);

        shapeless(out, "emp_module_cooling",
                empModule(EmpModuleKind.COOLING), 1,
                coil, coil,
                Items.WATER_BUCKET,
                comp(STEEL_CASING));

        shapeless(out, "emp_module_efficient",
                empModule(EmpModuleKind.EFFICIENT), 1,
                tantalum, tantalum,
                controller);

        shapeless(out, "emp_module_wide",
                empModule(EmpModuleKind.WIDE), 1,
                tantalum, tantalum,
                hvCell,
                coil, coil);
    }
}
