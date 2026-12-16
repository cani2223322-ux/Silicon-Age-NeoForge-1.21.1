package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.energy.CableType;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent4;
import com.sc.machine.MachineType;
import com.sc.machine.SCToolType;
import com.sc.machine.UpgradeType;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.tag.SCTags;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.tags.IntrinsicHolderTagsProvider;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.client.model.generators.ModelFile;

import static com.sc.material.SimpleComponentId.*;

public final class SCPhase4DataGen {

    private SCPhase4DataGen() {
    }

    private static void forEachBlock(Consumer<Block> action) {
        SCContent4.EXTRA_MACHINES.values().forEach(b -> action.accept(b.get()));
        SCContent4.EXTRA_GENERATORS.values().forEach(b -> action.accept(b.get()));
    }

    public static void addBlockTags(
            Function<TagKey<Block>, IntrinsicHolderTagsProvider.IntrinsicTagAppender<Block>> tag
    ) {
        var pickaxe = tag.apply(BlockTags.MINEABLE_WITH_PICKAXE);
        var stoneTool = tag.apply(BlockTags.NEEDS_STONE_TOOL);
        var nonReloc = tag.apply(SCTags.RELOCATION_NOT_SUPPORTED);
        var nonMovable = tag.apply(SCTags.CREATE_NON_MOVABLE);

        forEachBlock(block -> {
            pickaxe.add(block);
            stoneTool.add(block);
            nonReloc.add(block);
            nonMovable.add(block);
        });
    }

    public static void addLootTables(Consumer<Block> dropWithSavedMachine) {
        forEachBlock(dropWithSavedMachine);
    }

    private static Item comp(SimpleComponentId id) {
        return SCContent1.component(id).get();
    }

    private static Item ingot(Material material) {
        return SCContent1.materialItem(material, MaterialItemKind.INGOT).get();
    }

    private static Item dust(Material material) {
        return SCContent1.materialItem(material, MaterialItemKind.DUST).get();
    }

    private static Item si(SiliconMaterial material) {
        return SCContent1.siliconItem(material).get();
    }

    private static Item hullFor(Tier tier) {
        return comp(switch (tier) {
            case LV -> STEEL_CASING;
            case MV -> AL_FRAME;
            case HV -> TI_FRAME;
            case EV, IV -> TI_CASING;
            case QV -> POWER_CORE_FRAME;
            case XV, SV -> FUSION_CORE;
        });
    }

    private static Item circuitFor(Tier tier) {
        return si(switch (tier) {
            case LV -> SiliconMaterial.TRANSISTOR;
            case MV -> SiliconMaterial.MEMORY_CHIP;
            case HV -> SiliconMaterial.CONTROLLER;
            case EV, IV, QV -> SiliconMaterial.PROCESSOR;
            case XV -> SiliconMaterial.EXO_PROCESSOR;
            case SV -> SiliconMaterial.SINGULAR_MATRIX;
        });
    }

    private static Item cableFor(Tier tier) {
        return SCContent2.cable(switch (tier) {
            case LV -> CableType.COPPER_INSULATED;
            case MV -> CableType.SILVER;
            case HV -> CableType.TUNGSTEN;
            case EV -> CableType.SUPERCONDUCTOR;
            case IV -> CableType.NIOBIUM_TITANIUM;
            case QV -> CableType.QUANTUM;
            case XV -> CableType.EXO;
            case SV -> CableType.SINGULAR;
        }).asItem();
    }

    private static Block machine(MachineType type) {
        return SCContent4.machineBlock(type).get();
    }

    private static Block generator(GeneratorType type) {
        return SCContent4.generatorBlock(type).get();
    }

    private static Item tool(SCToolType type) {
        return SCContent4.tool(type).get();
    }

    public static void addCraftingRecipes(RecipeOutput out) {
        Crafting recipes = new Crafting(out);
        recipes.components();
        recipes.tools();
        recipes.machines();
        recipes.generators();
        recipes.upgrades();
    }

    private static final class Crafting {

        private final RecipeOutput out;
        private final Set<String> recipeIds = new HashSet<>();

        private Crafting(RecipeOutput out) {
            this.out = out;
        }

        private void shaped(
                String id,
                RecipeCategory category,
                ItemLike result,
                int count,
                String pattern,
                ItemLike... ingredients
        ) {
            String path = "crafting/" + id;

            if (!recipeIds.add(path)) {
                throw new IllegalStateException("Duplicate recipe: " + path);
            }

            ShapedRecipeBuilder builder =
                    ShapedRecipeBuilder.shaped(category, result, count);

            for (String row : pattern.split("/")) {
                builder.pattern(row);
            }

            for (int i = 0; i < ingredients.length; i++) {
                builder.define((char) ('A' + i), ingredients[i]);
            }

            builder.unlockedBy(
                    "has_ingredient",
                    InventoryChangeTrigger.TriggerInstance.hasItems(ingredients[0])
            ).save(out, SiliconAgeMod.id(path));
        }

        private void component(
                SimpleComponentId id,
                int count,
                String pattern,
                ItemLike... ingredients
        ) {
            shaped(
                    id.id(),
                    RecipeCategory.MISC,
                    comp(id),
                    count,
                    pattern,
                    ingredients
            );
        }

        private void toolRecipe(
                SCToolType type,
                String pattern,
                ItemLike... ingredients
        ) {
            shaped(
                    type.id(),
                    RecipeCategory.TOOLS,
                    tool(type),
                    1,
                    pattern,
                    ingredients
            );
        }

        private void components() {
            Item steel = ingot(Material.STEEL);
            Item aluminium = ingot(Material.ALUMINIUM);
            Item titanium = ingot(Material.TITANIUM);
            Item copper = ingot(Material.COPPER);
            Item tin = ingot(Material.TIN);
            Item silver = ingot(Material.SILVER);
            Item tungsten = ingot(Material.TUNGSTEN);
            Item rubber = comp(RUBBER);

            component(AL_FRAME, 1, "ABA/B B/ABA",
                    aluminium, steel);

            component(TI_FRAME, 1, "ABA/B B/ABA",
                    titanium, aluminium);

            component(QUARTZ_CHAMBER, 1, "ABA/B B/ABA",
                    Items.QUARTZ, Items.GLASS);

            component(POWER_CORE_FRAME, 1, "ABA/BCB/ABA",
                    comp(W_TI_PLATE), comp(NB3_SN_PLATE), comp(TI_CASING));

            component(STEEL_CASING, 1, "AAA/A A/AAA",
                    steel);

            component(TI_CASING, 1, "AAA/ABA/AAA",
                    titanium, comp(TI_FRAME));

            component(COPPER_COIL, 2, "AAA/ABA/AAA",
                    copper, Items.IRON_NUGGET);

            component(W_BARREL, 1, "A A/A A/A A",
                    tungsten);

            component(POLYMER_HANDLE, 2, " A / B / A ",
                    comp(POLYMER_PLATE), rubber);

            component(FOCUS_LENS, 1, " A /BCB/ A ",
                    Items.QUARTZ, comp(LENS), Items.DIAMOND);

            component(LENS, 2, " A /ABA/ A ",
                    Items.GLASS_PANE, Items.QUARTZ);

            component(SENSOR, 1, " A /BCB/ D ",
                    comp(LENS), copper, Items.REDSTONE,
                    si(SiliconMaterial.TRANSISTOR));

            component(QUARTZ_EMITTER, 1, " A /BCB/ D ",
                    Items.QUARTZ, comp(COPPER_COIL),
                    comp(FOCUS_LENS), comp(SENSOR));

            component(HE_LOOP_MODULE, 1, "ABA/CDC/ABA",
                    comp(TI_PLATE), comp(LIQUID_HE_CELL),
                    comp(NB3_SN_COIL), comp(TI_CASING));

            component(LI_BLANKET_MODULE, 1, "ABA/BCB/ABA",
                    comp(TI_PLATE), ingot(Material.LITHIUM),
                    comp(TI_FRAME));

            component(ENERGY_CELL_LV, 1, "ABA/CDC/ABA",
                    tin, copper, dust(Material.LITHIUM), Items.REDSTONE);

            component(ENERGY_CELL_MV, 1, "ABA/CDC/ABA",
                    aluminium, silver, comp(ENERGY_CELL_LV),
                    comp(CAPACITOR));

            component(ENERGY_CELL_HV, 1, "ABA/CDC/ABA",
                    titanium, tungsten, comp(ENERGY_CELL_MV),
                    comp(TANTALUM_CAPACITOR));

            component(SPUTTER_BACKING, 2, "AAA/BBB",
                    copper, steel);

            component(COMBUSTION_CHAMBER, 1, "ABA/CDC/ABA",
                    steel, Items.IRON_BARS, Items.BRICK,
                    Items.FURNACE);

            component(CERAMIC_ROD, 4, "A/A/A",
                    Items.BRICK);

            component(RESISTOR, 4, "ABA",
                    copper, Items.COAL);

            component(CAPACITOR, 2, "ABA/CDC/ABA",
                    comp(AL_FOIL), comp(DIELECTRIC),
                    copper, Items.REDSTONE);

            component(TANTALUM_CAPACITOR, 2, "ABA/CDC/ABA",
                    ingot(Material.TANTALUM), comp(DIELECTRIC),
                    silver, comp(CAPACITOR));

            component(RUBBER_BLUE, 8, "AAA/ABA/AAA",
                    rubber, Items.BLUE_DYE);
        }

        private void tools() {
            Item steel = ingot(Material.STEEL);
            Item tungsten = ingot(Material.TUNGSTEN);
            Item copper = ingot(Material.COPPER);

            // 17 total, 13 craftable, 3 sputter targets and EUV mask excluded.
            for (SCToolType type : SCToolType.values()) {
                switch (type) {
                    case DIAMOND_WIRE ->
                            toolRecipe(type, "ABA/BAB/ABA",
                                    Items.DIAMOND, steel);

                    case DIAMOND_BLADE ->
                            toolRecipe(type, " A /ABA/ A ",
                                    Items.DIAMOND, steel);

                    case SEED_CRYSTAL ->
                            toolRecipe(type, " A /ABA/ A ",
                                    Items.QUARTZ, Items.AMETHYST_SHARD);

                    case PHOTOMASK ->
                            toolRecipe(type, "ABA/BCB/ABA",
                                    Items.GLASS_PANE, Items.BLACK_DYE,
                                    Items.QUARTZ);

                    case MOLD_PLATE ->
                            toolRecipe(type, "AAA/ABA/AAA",
                                    steel, Items.HEAVY_WEIGHTED_PRESSURE_PLATE);

                    case MOLD_BLADE ->
                            toolRecipe(type, "AAA/ABA/AAA",
                                    steel, Items.IRON_SWORD);

                    case MOLD_COIL ->
                            toolRecipe(type, "AAA/ABA/AAA",
                                    steel, comp(COPPER_COIL));

                    case MOLD_TARGET ->
                            toolRecipe(type, "AAA/ABA/AAA",
                                    steel, comp(SPUTTER_BACKING));

                    case MOLD_LEAD_FRAME_3 ->
                            toolRecipe(type, "AAA/BBB/AAA",
                                    steel, copper);

                    case MOLD_LEAD_FRAME_16 ->
                            toolRecipe(type, "ABA/BCB/ABA",
                                    steel, copper,
                                    tool(SCToolType.MOLD_LEAD_FRAME_3));

                    case MOLD_LEAD_FRAME_40 ->
                            toolRecipe(type, "ABA/BCB/ABA",
                                    tungsten, copper,
                                    tool(SCToolType.MOLD_LEAD_FRAME_16));

                    case WIND_ROTOR ->
                            toolRecipe(type, " A /ABA/ A ",
                                    comp(TURBINE_BLADE_TITANIUM),
                                    comp(AL_FRAME));

                    case ISOTOPE_CAPSULE ->
                            toolRecipe(type, "ABA/BCB/ABA",
                                    SCContent1.LEAD_GLASS.get(),
                                    steel, SCContent1.LEAD_BLOCK.get());

                    case SPUTTER_TARGET_COPPER,
                         SPUTTER_TARGET_ALUMINIUM,
                         SPUTTER_TARGET_TUNGSTEN,
                         EUV_MASK -> {
                        // Produced by machine processing.
                    }
                }
            }
        }

        private record Parts(ItemLike primary, ItemLike secondary) {
        }

        private Parts machineParts(MachineType type) {
            return switch (type) {
                case ORE_WASHER ->
                        new Parts(Items.WATER_BUCKET, Items.CAULDRON);

                case BLAST_FURNACE ->
                        new Parts(Items.BLAST_FURNACE, comp(W_BARREL));

                case CHEM_REACTOR ->
                        new Parts(comp(QUARTZ_CHAMBER), Items.BREWING_STAND);

                case CVD_CHAMBER ->
                        new Parts(comp(QUARTZ_CHAMBER), comp(QUARTZ_EMITTER));

                case CZOCHRALSKI_PULLER ->
                        new Parts(tool(SCToolType.SEED_CRYSTAL),
                                comp(QUARTZ_CHAMBER));

                case CZOCHRALSKI_PULLER_EV ->
                        new Parts(machine(MachineType.CZOCHRALSKI_PULLER),
                                comp(NB3_SN_COIL));

                case WIRE_SAW ->
                        new Parts(tool(SCToolType.DIAMOND_WIRE),
                                comp(COPPER_COIL));

                case OXIDATION_FURNACE ->
                        new Parts(Items.FURNACE, comp(QUARTZ_CHAMBER));

                case PHOTORESIST_COATER ->
                        new Parts(comp(QUARTZ_CHAMBER), comp(POLYMER_PLATE));

                case STEPPER ->
                        new Parts(comp(FOCUS_LENS), comp(QUARTZ_EMITTER));

                case STEPPER_EV ->
                        new Parts(machine(MachineType.STEPPER),
                                comp(FOCUS_LENS));

                case ETCHING_BATH ->
                        new Parts(Items.CAULDRON, comp(PTFE_SHEET));

                case ION_IMPLANTER ->
                        new Parts(comp(W_BARREL), comp(QUARTZ_EMITTER));

                case SPUTTERER ->
                        new Parts(comp(SPUTTER_BACKING), comp(QUARTZ_CHAMBER));

                case DICING_SAW ->
                        new Parts(tool(SCToolType.DIAMOND_BLADE),
                                comp(COPPER_COIL));

                case PACKAGER ->
                        new Parts(comp(CERAMIC_PACKAGE), Items.PISTON);

                case CENTRIFUGE ->
                        new Parts(comp(COPPER_COIL), Items.HOPPER);

                case CHLOR_ALKALI_ELECTROLYZER ->
                        new Parts(comp(PTFE_SHEET), comp(COPPER_COIL));

                case AIR_SEPARATOR ->
                        new Parts(comp(HE_LOOP_MODULE), Items.GLASS_BOTTLE);

                case REFINERY ->
                        new Parts(comp(COMBUS­TION_CHAMBER),
                                comp(QUARTZ_CHAMBER));

                case ROLLING_MACHINE ->
                        new Parts(Items.PISTON, ingot(Material.STEEL));

                case UPGRADE_STATION_MV ->
                        new Parts(Items.SMITHING_TABLE, comp(ENERGY_CELL_MV));

                case UPGRADE_STATION_HV ->
                        new Parts(machine(MachineType.UPGRADE_STATION_MV),
                                comp(ENERGY_CELL_HV));

                case UPGRADE_STATION_EV ->
                        new Parts(machine(MachineType.UPGRADE_STATION_HV),
                                comp(NB3_SN_COIL));

                case KILN ->
                        new Parts(Items.FURNACE, Items.BRICKS);

                case FLUID_CELL_FILLER ->
                        new Parts(Items.BUCKET, Items.DROPPER);

                case BOILER_LV ->
                        new Parts(Items.CAULDRON, Items.FURNACE);

                case BOILER_MV ->
                        new Parts(machine(MachineType.BOILER_LV),
                                comp(COM­BUSTION_CHAMBER));

                case ELECTRIC_FURNACE ->
                        new Parts(Items.FURNACE, comp(COPPER_COIL));

                case INDUCTION_FURNACE ->
                        new Parts(machine(MachineType.ELECTRIC_FURNACE),
                                comp(COPPER_COIL));

                case MATTER_COMPRESSOR ->
                        new Parts(comp(POWER_CORE_FRAME), Items.PISTON);

                case EUV_LITHOGRAPH ->
                        new Parts(machine(MachineType.STEPPER_EV),
                                comp(QUARTZ_EMITTER));

                case WATER_PUMP ->
                        new Parts(Items.BUCKET, Items.PISTON);

                case PLANTATION ->
                        new Parts(SCContent1.HEVEA_SAPLING.get(),
                                Items.BONE_MEAL);

                case CRUSHER ->
                        throw new IllegalArgumentException(
                                "Crusher belongs to Phase 0"
                        );
            };
        }

        private void machines() {
            SCContent4.EXTRA_MACHINES.forEach((type, holder) -> {
                Tier tier = type.tier();
                Parts parts = machineParts(type);

                shaped(
                        type.id(),
                        RecipeCategory.REDSTONE,
                        holder.get(),
                        1,
                        "ABA/CDC/AEA",
                        hullFor(tier),
                        parts.secondary(),
                        cableFor(tier),
                        parts.primary(),
                        circuitFor(tier)
                );
            });
        }

        private Parts generatorParts(GeneratorType type) {
            return switch (type) {
                case COMBUSTION ->
                        new Parts(comp(COMBUSTION_CHAMBER),
                                comp(COPPER_COIL));

                case SOLAR_SI ->
                        new Parts(Items.DAYLIGHT_DETECTOR, Items.GLASS);

                case STEAM_TURBINE ->
                        new Parts(comp(TURBINE_BLADE_TITANIUM),
                                comp(COPPER_COIL));

                case GAS_TURBINE ->
                        new Parts(comp(TURBINE_BLADE_TUNGSTEN),
                                comp(COMBUSTION_CHAMBER));

                case SOLAR_GAAS ->
                        new Parts(generator(GeneratorType.SOLAR_SI),
                                comp(FOCUS_LENS));

                case PLASMA_GENERATOR ->
                        new Parts(comp(W_BARREL), comp(NB3_SN_COIL));

                case FUSION_REACTOR ->
                        new Parts(comp(LI_BLANKET_MODULE),
                                comp(HE_LOOP_MODULE));

                case WIND_TURBINE ->
                        new Parts(tool(SCToolType.WIND_ROTOR),
                                comp(COPPER_COIL));

                case WATER_WHEEL ->
                        new Parts(Items.OAK_BOAT, comp(COPPER_COIL));

                case THERMOELECTRIC ->
                        new Parts(comp(CERAMIC_ROD),
                                comp(TANTALUM_CAPACITOR));

                case GEOTHERMAL ->
                        new Parts(Items.LAVA_BUCKET,
                                comp(COMBUSTION_CHAMBER));

                case FUEL_CELL ->
                        new Parts(comp(PTFE_SHEET),
                                comp(ENERGY_CELL_HV));

                case RTG ->
                        new Parts(tool(SCToolType.ISOTOPE_CAPSULE),
                                SCContent1.LEAD_BLOCK.get());

                case SOLAR_NANO ->
                        new Parts(generator(GeneratorType.SOLAR_GAAS),
                                comp(HFO2_DIE));

                case SOLAR_QUANTUM ->
                        new Parts(generator(GeneratorType.SOLAR_NANO),
                                comp(POWER_CORE_FRAME));

                case SOLAR_EXO ->
                        new Parts(generator(GeneratorType.SOLAR_QUANTUM),
                                comp(W_TI_PLATE));

                case PLASMA_REACTOR ->
                        new Parts(generator(GeneratorType.PLASMA_GENERATOR),
                                comp(HE_LOOP_MODULE));

                case TOKAMAK ->
                        new Parts(generator(GeneratorType.FUSION_REACTOR),
                                comp(NB3_SN_COIL));

                case EXO_REACTOR ->
                        new Parts(generator(GeneratorType.PLASMA_REACTOR),
                                comp(HE_LOOP_MODULE));

                case TOKAMAK_XV ->
                        new Parts(generator(GeneratorType.TOKAMAK),
                                comp(LI_BLANKET_MODULE));

                case SINGULAR_REACTOR ->
                        new Parts(generator(GeneratorType.TOKAMAK_XV),
                                comp(MATTER_CAPSULE));

                case SOLID_FUEL, CREATIVE ->
                        throw new IllegalArgumentException(
                                "No Phase 4 crafting recipe for " + type.id()
                        );
            };
        }

        private void generators() {
            SCContent4.EXTRA_GENERATORS.forEach((type, holder) -> {
                if (type == GeneratorType.CREATIVE) {
                    return;
                }

                Tier tier = type.tier();
                Parts parts = generatorParts(type);

                shaped(
                        type.id(),
                        RecipeCategory.REDSTONE,
                        holder.get(),
                        1,
                        type.frontOnTop()
                                ? "BBB/CDC/AEA"
                                : "CBC/ADA/CEC",
                        hullFor(tier),
                        parts.secondary(),
                        cableFor(tier),
                        parts.primary(),
                        circuitFor(tier)
                );
            });
        }

        private void upgrades() {
            // SCDataGenerators and UpgradeType were not supplied.
            // Dedicated recipe IDs prevent collisions with earlier phases.
            // Existing upgrade outputs require verification against Phase 0.
            ItemLike[] upgradeParts = {
                    Items.REDSTONE_BLOCK,
                    Items.REPEATER,
                    Items.COMPARATOR,
                    Items.PISTON,
                    Items.HOPPER,
                    Items.DROPPER,
                    Items.DISPENSER,
                    Items.OBSERVER,
                    Items.GLOWSTONE,
                    Items.ENDER_PEARL,
                    Items.DIAMOND,
                    Items.AMETHYST_SHARD,
                    comp(COPPER_COIL),
                    comp(CAPACITOR),
                    comp(TANTALUM_CAPACITOR),
                    comp(SENSOR),
                    comp(ENERGY_CELL_LV),
                    comp(ENERGY_CELL_MV),
                    comp(ENERGY_CELL_HV),
                    comp(FOCUS_LENS)
            };

            for (UpgradeType type : UpgradeType.values()) {
                int index = type.ordinal();
                ItemLike part = upgradeParts[index % upgradeParts.length];

                Tier[] tiers = Tier.values();
                int tierIndex = index / upgradeParts.length;

                if (tierIndex >= tiers.length) {
                    throw new IllegalStateException(
                            "Missing upgrade ingredients for " + type.id()
                    );
                }

                Tier tier = tiers[tierIndex];

                shaped(
                        "upgrade_" + type.id(),
                        RecipeCategory.MISC,
                        SCContent0.upgrade(type).get(),
                        1,
                        "ABA/CDC/ABA",
                        ingot(Material.TIN),
                        cableFor(tier),
                        circuitFor(tier),
                        part
                );
            }
        }
    }

    public static void registerBlockStates(BlockStateProvider p) {
        SCContent4.EXTRA_MACHINES.forEach((type, holder) -> {
            Block block = holder.get();
            var casing = p.modLoc("block/" + type.casingTexture());
            var front = p.modLoc("block/" + type.frontTexture());

            ModelFile model = p.models().orientable(
                    type.id(),
                    casing,
                    front,
                    casing
            );

            p.horizontalBlock(block, model);
            p.simpleBlockItem(block, model);
        });

        SCContent4.EXTRA_GENERATORS.forEach((type, holder) -> {
            Block block = holder.get();
            var casing = p.modLoc("block/" + type.casingTexture());
            var front = p.modLoc("block/" + type.frontTexture());

            ModelFile model = type.frontOnTop()
                    ? p.models().cubeBottomTop(
                            type.id(),
                            casing,
                            casing,
                            front
                    )
                    : p.models().orientable(
                            type.id(),
                            casing,
                            front,
                            casing
                    );

            p.horizontalBlock(block, model);
            p.simpleBlockItem(block, model);
        });
    }

    public static void registerItemModels(ItemModelProvider p) {
        for (SCToolType type : SCToolType.values()) {
            p.withExistingParent(type.id(), p.mcLoc("item/generated"))
                    .texture("layer0", p.modLoc("item/" + type.textureName()));
        }
    }
}
