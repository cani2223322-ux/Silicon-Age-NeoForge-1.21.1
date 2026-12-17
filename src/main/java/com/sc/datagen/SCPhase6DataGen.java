package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFactoryPartSC;
import com.sc.energy.CableType;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent6;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.tag.SCTags;
import java.util.function.BiConsumer;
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
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;

import static com.sc.machine.PlantPartKind.CASING;
import static com.sc.machine.PlantPartKind.CONTROLLER;

public final class SCPhase6DataGen {
    private static final String[] LOOK_SUFFIX = {"off", "on", "warn"};
    private static final String[] MODE_SUFFIX = {"auto", "in", "out"};

    private SCPhase6DataGen() {}

    private static void forEachPart(BiConsumer<PlantKind, PlantPartKind> action) {
        for (PlantKind kind : PlantKind.values()) {
            for (PlantPartKind part : PlantPartKind.values()) {
                if (kind.supportsPart(part)) action.accept(kind, part);
            }
        }
    }

    private static BlockFactoryPartSC block(PlantKind kind, PlantPartKind part) {
        return SCContent6.plantBlock(kind, part).get();
    }

    public static void addBlockTags(
            Function<TagKey<Block>, IntrinsicHolderTagsProvider.IntrinsicTagAppender<Block>> tag) {
        var pickaxe = tag.apply(BlockTags.MINEABLE_WITH_PICKAXE);
        var stone = tag.apply(BlockTags.NEEDS_STONE_TOOL);
        var relocation = tag.apply(SCTags.RELOCATION_NOT_SUPPORTED);
        var nonMovable = tag.apply(SCTags.CREATE_NON_MOVABLE);

        forEachPart((kind, part) -> {
            Block b = block(kind, part);
            pickaxe.add(b);
            stone.add(b);
            if (part.hasBlockEntity()) {
                relocation.add(b);
                nonMovable.add(b);
            }
        });
    }

    public static void addLootTables(Consumer<Block> dropSelf,
                                     Consumer<Block> dropWithSavedMachine) {
        forEachPart((kind, part) -> {
            Block b = block(kind, part);
            if (part == CONTROLLER) dropWithSavedMachine.accept(b);
            else dropSelf.accept(b);
        });
    }

    public static void registerBlockStates(BlockStateProvider p) {
        forEachPart((kind, part) -> {
            Block b = block(kind, part);
            String id = kind.blockId(part);
            switch (part) {
                case CONTROLLER -> controllerModels(p, b, kind, id);
                case ITEM_HATCH, FLUID_HATCH -> hatchModels(p, b, id);
                case CASING, VENT, SOCKET, RADIATOR -> {
                    ModelFile m = p.models().cubeAll(id, p.modLoc("block/" + id));
                    p.simpleBlock(b, m);
                    p.simpleBlockItem(b, m);
                }
            }
        });
    }

    private static void controllerModels(BlockStateProvider p, Block block,
                                         PlantKind kind, String id) {
        var casing = p.modLoc("block/" + kind.prefix() + "_casing");
        ModelFile[] models = new ModelFile[LOOK_SUFFIX.length];
        for (int i = 0; i < models.length; i++) {
            String name = id + "_" + LOOK_SUFFIX[i];
            models[i] = p.models().orientable(name, casing,
                    p.modLoc("block/" + name), casing);
        }

        p.getVariantBuilder(block).forAllStates(state -> {
            var dir = state.getValue(BlockFactoryPartSC.FACING);
            int look = state.getValue(BlockFactoryPartSC.LOOK);
            return ConfiguredModel.builder()
                    .modelFile(models[look])
                    .rotationY(((int) dir.toYRot() + 180) % 360)
                    .build();
        });
        p.simpleBlockItem(block, models[0]);
    }

    private static void hatchModels(BlockStateProvider p, Block block, String id) {
        ModelFile[] models = new ModelFile[MODE_SUFFIX.length];
        for (int i = 0; i < models.length; i++) {
            String name = id + "_" + MODE_SUFFIX[i];
            models[i] = p.models().cubeAll(name, p.modLoc("block/" + name));
        }

        p.getVariantBuilder(block).forAllStates(state ->
                ConfiguredModel.builder()
                        .modelFile(models[state.getValue(BlockFactoryPartSC.MODE)])
                        .build());
        p.simpleBlockItem(block, models[0]);
    }

    private static Item ingot(Material material) {
        return SCContent1.materialItem(material, MaterialItemKind.INGOT).get();
    }

    private static Item chip(SiliconMaterial material) {
        return SCContent1.siliconItem(material).get();
    }

    private static Item component(SimpleComponentId id) {
        return SCContent1.component(id).get();
    }

    public static void addRecipes(RecipeOutput out) {
        for (PlantKind kind : PlantKind.values()) {
            new Crafting(out, kind).build();
        }
    }

    private record Crafting(RecipeOutput out, PlantKind kind) {
        private void recipe(PlantPartKind part, int count,
                            String pattern, ItemLike... ingredients) {
            var builder = ShapedRecipeBuilder.shaped(
                    RecipeCategory.MISC, block(kind, part), count);
            for (String row : pattern.split("/")) builder.pattern(row);
            for (int i = 0; i < ingredients.length; i++) {
                builder.define((char) ('A' + i), ingredients[i]);
            }
            builder.unlockedBy("has_ingredient",
                            InventoryChangeTrigger.TriggerInstance.hasItems(ingredients[0]))
                    .save(out, SiliconAgeMod.id("phase6/" + kind.blockId(part)));
        }

        private void build() {
            Block casing = block(kind, CASING);
            Item metal = switch (kind.baseTier()) {
                case MV -> ingot(Material.STEEL);
                case HV -> ingot(Material.TITANIUM);
                case EV -> ingot(Material.TUNGSTEN);
                default -> throw new IllegalStateException("Unsupported plant tier: " + kind);
            };
            Item circuit = switch (kind.baseTier()) {
                case MV -> chip(SiliconMaterial.MEMORY_CHIP);
                case HV -> chip(SiliconMaterial.CONTROLLER);
                case EV -> chip(SiliconMaterial.PROCESSOR);
                default -> throw new IllegalStateException("Unsupported plant tier: " + kind);
            };
            CableType cableType = switch (kind.baseTier()) {
                case MV -> CableType.SILVER;
                case HV -> CableType.TUNGSTEN;
                case EV -> CableType.SUPERCONDUCTOR;
                default -> throw new IllegalStateException("Unsupported plant tier: " + kind);
            };
            Item cable = SCContent2.cable(cableType).asItem();

            // Distinct cores prevent recipe collisions between same-tier plants.
            Item core = switch (kind) {
                case ORES -> component(SimpleComponentId.STEEL_CASING);
                case ORES_ADV -> component(SimpleComponentId.TI_CASING);
                case CHEMISTRY -> Items.CAULDRON;
                case CHEMISTRY_ADV -> component(SimpleComponentId.W_TI_PLATE);
                case ELECTRONICS -> component(SimpleComponentId.SENSOR);
                case ELECTRONICS_ADV -> component(SimpleComponentId.FOCUS_LENS);
            };

            recipe(CASING, 4, "ABA/ACA/ABA", metal, circuit, core);
            recipe(PlantPartKind.VENT, 1, "BBB/CAC/BBB",
                    casing, Items.IRON_BARS, metal);
            recipe(PlantPartKind.ITEM_HATCH, 1, " B /CAC/ D ",
                    casing, Items.CHEST, metal, Items.HOPPER);
            recipe(PlantPartKind.FLUID_HATCH, 1, " B /CAC/ D ",
                    casing, Items.CAULDRON, metal, Items.BUCKET);
            recipe(PlantPartKind.SOCKET, 1, " B /CAC/ B ",
                    casing, cable, component(SimpleComponentId.COPPER_COIL));
            recipe(CONTROLLER, 1, "BCB/DAD/BEB",
                    casing, circuit, chip(SiliconMaterial.PROCESSOR),
                    cable, component(SimpleComponentId.SENSOR));

            if (kind.hasRadiator()) {
                recipe(PlantPartKind.RADIATOR, 1, "BBB/CAC/BBB",
                        casing, Items.COPPER_GRATE,
                        component(SimpleComponentId.AL_FOIL));
            }
        }
    }
}
