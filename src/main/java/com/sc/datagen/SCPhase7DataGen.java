package com.sc.datagen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.BlockArmorStationSC;
import com.sc.block.ArmorStationsAndBlocksSC.BlockSingularStationSC;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.BladeType;
import com.sc.equipment.DrillType;
import com.sc.equipment.SawType;
import com.sc.init.SCContent1;
import com.sc.init.SCContent5;
import com.sc.init.SCContent7;
import com.sc.item.EnergyArmorAndPasteSC.PasteRepairRecipe;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.tag.SCTags;
import java.util.function.Function;
import java.util.function.Consumer;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.SpecialRecipeBuilder;
import net.minecraft.data.tags.IntrinsicHolderTagsProvider.IntrinsicTagAppender;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.client.model.generators.ModelFile;

import static com.sc.material.SimpleComponentId.*;

public final class SCPhase7DataGen {
    private static final ArmorItem.Type[] SLOTS = {
            ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE,
            ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS
    };
    private static final String[] NAMES = {"helmet", "chestplate", "leggings", "boots"};

    private SCPhase7DataGen() {}

    public static void addBlockTags(Function<TagKey<Block>, IntrinsicTagAppender<Block>> tag) {
        Block armor = SCContent7.ARMOR_STATION.get();
        Block singular = SCContent7.SINGULAR_STATION.get();
        Block grav = SCContent7.GRAV_STABILISER.get();
        tag.apply(BlockTags.MINEABLE_WITH_PICKAXE).add(armor, singular, grav);
        tag.apply(BlockTags.NEEDS_STONE_TOOL).add(armor, singular, grav);
        tag.apply(SCTags.RELOCATION_NOT_SUPPORTED).add(armor, singular);
        tag.apply(SCTags.CREATE_NON_MOVABLE).add(armor, singular);
    }

    public static void addItemTags(Function<TagKey<Item>, IntrinsicTagAppender<Item>> tag) {
        for (ArmorSuit suit : ArmorSuit.values()) {
            tag.apply(ItemTags.HEAD_ARMOR).add(SCContent7.armor(suit, SLOTS[0]).get());
            tag.apply(ItemTags.CHEST_ARMOR).add(SCContent7.armor(suit, SLOTS[1]).get());
            tag.apply(ItemTags.LEG_ARMOR).add(SCContent7.armor(suit, SLOTS[2]).get());
            tag.apply(ItemTags.FOOT_ARMOR).add(SCContent7.armor(suit, SLOTS[3]).get());
        }
        SCContent7.DRILLS.values().forEach(v -> tag.apply(ItemTags.PICKAXES).add(v.get()));
        SCContent7.SAWS.values().forEach(v -> tag.apply(ItemTags.AXES).add(v.get()));
        SCContent7.BLADES.values().forEach(v -> tag.apply(ItemTags.SWORDS).add(v.get()));
        SCContent7.GREATSWORDS.values().forEach(v -> tag.apply(ItemTags.SWORDS).add(v.get()));
    }

    public static void addLootTables(Consumer<Block> dropSelf,
                                     Consumer<Block> dropWithSavedMachine) {
        dropWithSavedMachine.accept(SCContent7.ARMOR_STATION.get());
        dropWithSavedMachine.accept(SCContent7.SINGULAR_STATION.get());
        dropSelf.accept(SCContent7.GRAV_STABILISER.get());
    }

    public static void registerBlockStates(BlockStateProvider p) {
        station(p, SCContent7.ARMOR_STATION.get(), "armor_station",
                BlockArmorStationSC.FACING, BlockArmorStationSC.ACTIVE);
        station(p, SCContent7.SINGULAR_STATION.get(), "singular_station",
                BlockSingularStationSC.FACING, BlockSingularStationSC.ACTIVE);

        Block grav = SCContent7.GRAV_STABILISER.get();
        var side = p.modLoc("block/grav_stabiliser");
        var model = p.models().getBuilder("grav_stabiliser")
                .texture("side", side)
                .texture("top", p.modLoc("block/grav_stabiliser_top"))
                .texture("particle", side);
        var element = model.element().from(5, 0, 5).to(11, 12, 11);
        for (Direction dir : Direction.values()) {
            element.face(dir).texture(dir.getAxis() == Direction.Axis.Y
                    ? "#top" : "#side").end();
        }
        element.end();
        p.simpleBlock(grav, model);
        p.simpleBlockItem(grav, model);

        var emptyModel = p.models().getBuilder("light_sc")
                .texture("particle", p.mcLoc("block/glass"));
        p.simpleBlock(SCContent7.LIGHT_SC.get(), emptyModel);
    }

    private static void station(BlockStateProvider p, Block block, String id,
                                DirectionProperty facing, BooleanProperty active) {
        String base = "block/" + id;
        var bottom = p.modLoc(base + "_bottom");
        var front = p.modLoc(base + "_front");
        var back = p.modLoc(base + "_back");
        var side = p.modLoc(base + "_side");
        ModelFile off = p.models().cube(id + "_off", bottom, p.modLoc(base + "_top"),
                front, back, side, side).texture("particle", front);
        ModelFile on = p.models().cube(id + "_on", bottom, p.modLoc(base + "_top_on"),
                front, back, side, side).texture("particle", front);
        p.getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder()
                .modelFile(state.getValue(active) ? on : off)
                .rotationY(((int) state.getValue(facing).toYRot() + 180) % 360)
                .build());
        p.simpleBlockItem(block, off);
    }

    public static void registerItemModels(ItemModelProvider p) {
        for (ArmorSuit suit : ArmorSuit.values()) {
            for (String slot : NAMES) {
                generated(p, suit.itemId(slot), suit.itemTexture(slot));
            }
        }
        SCContent7.ARMOR_CHIPS.keySet().forEach(c -> generated(p, c.id(), c.textureName()));
        SCContent7.ARMOR_CORES.keySet().forEach(c -> generated(p, c.id(), c.textureName()));
        SCContent7.DRILLS.keySet().forEach(d ->
                p.getBuilder(d.id()).parent(new ModelFile.UncheckedModelFile("builtin/entity")));
        SCContent7.SAWS.keySet().forEach(s ->
                p.getBuilder(s.id()).parent(new ModelFile.UncheckedModelFile("builtin/entity")));
        for (BladeType blade : BladeType.values()) {
            p.getBuilder(blade.id()).parent(new ModelFile.UncheckedModelFile("builtin/entity"));
            p.getBuilder("greatsword_" + blade.suit().slug()).parent(new ModelFile.UncheckedModelFile("builtin/entity"));
        }
        SCContent7.WEAPONS.keySet().forEach(w -> handheld(p, w.id(), w.textureName()));
        SCContent7.BOWS.keySet().forEach(b ->
                p.getBuilder(b.id()).parent(new ModelFile.UncheckedModelFile("builtin/entity")));
        p.getBuilder("emp_gun").parent(new ModelFile.UncheckedModelFile("builtin/entity"));
        p.getBuilder("emp_gun_m").parent(new ModelFile.UncheckedModelFile("builtin/entity"));
        SCContent7.EMP_MODULES.keySet().forEach(m -> generated(p, m.id(), m.textureName()));
        generated(p, "nanite_paste", "nanite_paste");
    }

    private static void generated(ItemModelProvider p, String id, String texture) {
        p.withExistingParent(id, p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("item/" + texture));
    }

    private static void handheld(ItemModelProvider p, String id, String texture) {
        p.withExistingParent(id, p.mcLoc("item/handheld"))
                .texture("layer0", p.modLoc("item/" + texture));
    }

    private static Item metal(Material material) {
        return SCContent1.materialItem(material, MaterialItemKind.INGOT).get();
    }

    private static Item component(SimpleComponentId id) {
        return SCContent1.component(id).get();
    }

    private static Item chip(SiliconMaterial material) {
        return SCContent1.siliconItem(material).get();
    }

    private static void shaped(RecipeOutput out, ItemLike result,
                               String pattern, ItemLike... ingredients) {
        var builder = ShapedRecipeBuilder.shaped(RecipeCategory.MISC, result);
        for (String row : pattern.split("/")) builder.pattern(row);
        for (int i = 0; i < ingredients.length; i++) {
            builder.define((char) ('A' + i), ingredients[i]);
        }
        String id = BuiltInRegistries.ITEM.getKey(result.asItem()).getPath();
        builder.unlockedBy("has_ingredient",
                        InventoryChangeTrigger.TriggerInstance.hasItems(ingredients[0]))
                .save(out, SiliconAgeMod.id("phase7/" + id));
    }

    public static void addSpecialRecipes(RecipeOutput out) {
        SpecialRecipeBuilder.special(PasteRepairRecipe::new)
                .save(out, SiliconAgeMod.id("phase7/paste_repair"));
    }

    public static void addRecipes(RecipeOutput out) {
        SpecialRecipeBuilder.special(PasteRepairRecipe::new)
                .save(out, SiliconAgeMod.id("phase7/paste_repair"));

        Item steel = metal(Material.STEEL);
        Item titanium = metal(Material.TITANIUM);
        Item tungsten = metal(Material.TUNGSTEN);
        Item polymer = component(POLYMER_PLATE);
        Item coil = component(COPPER_COIL);
        Item plate = component(W_TI_PLATE);
        Item sensor = component(SENSOR);
        Item lens = component(FOCUS_LENS);
        Item memory = chip(SiliconMaterial.MEMORY_CHIP);
        Item controller = chip(SiliconMaterial.CONTROLLER);
        Item processor = chip(SiliconMaterial.PROCESSOR);
        Item fusion = component(FUSION_CORE);
        Item gravity = SCContent5.GRAVITY_COIL.get().asItem();

        String[] nanoPatterns = {"AAA/BCB", "A A/BCB/AAA", "ABA/ACA/A A", "B B/ACA"};
        for (int i = 0; i < SLOTS.length; i++) {
            Item nano = SCContent7.armor(ArmorSuit.NANO, SLOTS[i]).get();
            Item quantum = SCContent7.armor(ArmorSuit.QUANTUM, SLOTS[i]).get();
            Item exo = SCContent7.armor(ArmorSuit.EXO, SLOTS[i]).get();
            shaped(out, nano, nanoPatterns[i], polymer, steel, memory);
            shaped(out, quantum, "ABA/ACA/ABA", titanium, controller, nano);
            shaped(out, exo, "ABA/CDC/ABA", tungsten, plate, processor, quantum);
        }

        Item[] chipCores = {Items.REDSTONE, Items.GLOWSTONE_DUST, Items.DIAMOND,
                Items.EMERALD, Items.ENDER_PEARL, Items.BLAZE_POWDER,
                Items.QUARTZ, Items.AMETHYST_SHARD, Items.GOLD_INGOT};
        int index = 0;
        for (var holder : SCContent7.ARMOR_CHIPS.values()) {
            shaped(out, holder.get(), "ABA/CDC/ABA", polymer,
                    chip(SiliconMaterial.TRANSISTOR), memory, chipCores[index++ % chipCores.length]);
        }

        Item[] metals = {steel, titanium, tungsten};
        Item[] circuits = {memory, controller, processor};
        String[] tiers = {"NANO", "QUANTUM", "EXO"};
        Item drill = Items.IRON_PICKAXE;
        Item saw = Items.IRON_AXE;
        Item blade = Items.IRON_SWORD;
        for (int i = 0; i < tiers.length; i++) {
            Item nextDrill = SCContent7.drill(DrillType.valueOf(tiers[i])).get();
            Item nextSaw = SCContent7.saw(SawType.valueOf(tiers[i])).get();
            Item nextBlade = SCContent7.blade(BladeType.valueOf(tiers[i])).get();
            shaped(out, nextDrill, "AAA/BCB/ D ", metals[i], coil, drill, circuits[i]);
            shaped(out, nextSaw, "AA /ACB/ BD", metals[i], coil, saw, circuits[i]);
            shaped(out, nextBlade, " A /ACA/ B ", metals[i], circuits[i], blade);
            drill = nextDrill;
            saw = nextSaw;
            blade = nextBlade;
        }

        for (var entry : SCContent7.WEAPONS.entrySet()) {
            Item weapon = entry.getValue().get();
            switch (entry.getKey().id()) {
                case "ion_cutter" -> shaped(out, weapon, "ABC/ DD", lens, coil, controller, steel);
                case "pulse_emitter" -> shaped(out, weapon, "ABC/ DD", sensor, coil, processor, titanium);
                case "plasma_rifle" -> shaped(out, weapon, "ABC/ DD", lens, fusion, processor, plate);
                default -> throw new IllegalStateException(entry.getKey().id());
            }
        }
        shaped(out, SCContent7.EMP_GUN.get(), "ABC/ DD", coil, sensor, controller, steel);
        shaped(out, SCContent7.EMP_GUN_M.get(), "ABA/CDC/ABA",
                titanium, processor, coil, SCContent7.EMP_GUN.get());
        Item[] moduleCores = {coil, lens, sensor, plate, gravity};
        index = 0;
        for (var holder : SCContent7.EMP_MODULES.values()) {
            shaped(out, holder.get(), "ABA/CDC", titanium, controller, polymer, moduleCores[index++]);
        }
        shaped(out, SCContent7.ARMOR_STATION.get(), "ABA/CDC/AEA",
                steel, sensor, coil, component(STEEL_CASING), controller);
        shaped(out, SCContent7.SINGULAR_STATION.get(), "ABA/CDC/AEA",
                plate, fusion, gravity, component(TI_CASING), processor);
        shaped(out, SCContent7.GRAV_STABILISER.get(), " A /BCB/ D ",
                processor, plate, gravity, component(TI_CASING));

        nanitePaste(out);
    }

    private static void nanitePaste(RecipeOutput out) {
        var devFluid = BuiltInRegistries.FLUID.getOptional(SiliconAgeMod.id("developer")).orElseThrow();
        var recipe = new com.sc.recipe.MachineRecipe(
                com.sc.machine.MachineType.CHEM_REACTOR,
                java.util.List.of(
                        new com.sc.recipe.MachineRecipe.CountedIngredient(
                                net.minecraft.world.item.crafting.Ingredient.of(
                                        SCContent1.materialItem(Material.TITANIUM, MaterialItemKind.DUST).get()), 2),
                        new com.sc.recipe.MachineRecipe.CountedIngredient(
                                net.minecraft.world.item.crafting.Ingredient.of(
                                        SCContent1.siliconItem(SiliconMaterial.ELECTRONIC_GRADE_SI).get()), 2)
                ),
                new net.neoforged.neoforge.fluids.FluidStack(devFluid, 250),
                net.neoforged.neoforge.fluids.FluidStack.EMPTY,
                java.util.List.of(new net.minecraft.world.item.ItemStack(SCContent7.NANITE_PASTE.get())),
                java.util.List.of(),
                net.neoforged.neoforge.fluids.FluidStack.EMPTY,
                net.neoforged.neoforge.fluids.FluidStack.EMPTY,
                200,
                0.0F,
                false
        );
        out.accept(SiliconAgeMod.id("phase7/nanite_paste"), recipe, null);
    }
}
