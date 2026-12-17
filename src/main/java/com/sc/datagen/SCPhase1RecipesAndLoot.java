package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.init.SCContent1;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.recipe.CrusherRecipe;
import com.sc.worldgen.OreEntry;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;

public final class SCPhase1RecipesAndLoot {

    private SCPhase1RecipesAndLoot() {
    }

    private static Criterion<?> hasItem(ItemLike item) {
        return InventoryChangeTrigger.TriggerInstance.hasItems(item);
    }

    public static void addLootTables(
            Consumer<Block> dropSelf,
            BiConsumer<Block, Block> dropOther,
            Runnable registerHeveaLeaves
    ) {
        for (OreEntry ore : OreEntry.values()) {
            if (ore == OreEntry.CHALCOPYRITE) {
                continue;
            }
            dropSelf.accept(SCContent1.STONE_ORES.get(ore).get());
            dropSelf.accept(SCContent1.DEEPSLATE_ORES.get(ore).get());
        }
        dropSelf.accept(SCContent1.LIMESTONE.get());
        dropSelf.accept(SCContent1.LEAD_BLOCK.get());
        dropSelf.accept(SCContent1.LEAD_GLASS.get());
        for (Material m : Material.values()) {
            if (m.hasMetalBlock()) {
                dropSelf.accept(SCContent1.METAL_BLOCKS.get(m).get());
            }
        }
        dropSelf.accept(SCContent1.HEVEA_LOG.get());
        dropOther.accept(SCContent1.HEVEA_CUT.get(), SCContent1.HEVEA_LOG.get());
        registerHeveaLeaves.run();
        dropSelf.accept(SCContent1.HEVEA_SAPLING.get());
        dropSelf.accept(SCContent1.LATEX_CUP.get());
    }

    public static void addRecipes(RecipeOutput out) {
        // 1. Storage blocks <-> 9 ingots (Lead + 22 metals)
        registerStorageBlock(out, "lead_block", SCContent1.LEAD_BLOCK.get(),
                SCContent1.MATERIAL_ITEMS.get(Material.LEAD).get(MaterialItemKind.INGOT).get());
        for (Material m : Material.values()) {
            if (m.hasMetalBlock()) {
                registerStorageBlock(
                        out,
                        m.metalBlockId(),
                        SCContent1.METAL_BLOCKS.get(m).get(),
                        SCContent1.MATERIAL_ITEMS.get(m).get(MaterialItemKind.INGOT).get()
                );
            }
        }

        // 2. Tiny dust x9 -> full dust
        for (Material m : Material.values()) {
            if (m.hasTinyDust && m.hasDust) {
                Item tiny = SCContent1.MATERIAL_ITEMS.get(m).get(MaterialItemKind.DUST_TINY).get();
                Item dust = SCContent1.MATERIAL_ITEMS.get(m).get(MaterialItemKind.DUST).get();
                ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, dust)
                        .requires(tiny, 9)
                        .unlockedBy("has_tiny", hasItem(tiny))
                        .save(out, SiliconAgeMod.id("dust_from_tiny/" + m.stem()));
            }
        }

        addProcessingRecipes(out);

        // 4. Hevea, Latex -> Rubber, Lead Glass
        Item latex = SCContent1.SIMPLE_COMPONENTS.get(SimpleComponentId.LATEX).get();
        Item rubber = SCContent1.SIMPLE_COMPONENTS.get(SimpleComponentId.RUBBER).get();
        cook(out, latex, rubber, 0.35F, "latex_to_rubber");

        SimpleCookingRecipeBuilder.smelting(
                        Ingredient.of(SCContent1.HEVEA_LOG.get()),
                        RecipeCategory.MISC,
                        Items.CHARCOAL,
                        0.15F,
                        200
                )
                .unlockedBy("has_hevea_log", hasItem(SCContent1.HEVEA_LOG.get()))
                .save(out, SiliconAgeMod.id("smelting/hevea_log_to_charcoal"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.BUILDING_BLOCKS, Items.JUNGLE_PLANKS, 4)
                .requires(SCContent1.HEVEA_LOG.get())
                .unlockedBy("has_hevea_log", hasItem(SCContent1.HEVEA_LOG.get()))
                .save(out, SiliconAgeMod.id("hevea_planks"));

        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, SCContent1.HEVEA_TAP.get())
                .pattern(" S ")
                .pattern("PPP")
                .pattern("  P")
                .define('S', Items.STICK)
                .define('P', ItemTags.PLANKS)
                .unlockedBy("has_planks", hasItem(Items.OAK_PLANKS))
                .save(out, SiliconAgeMod.id("hevea_tap"));

        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, SCContent1.LATEX_CUP.get(), 2)
                .pattern("C C")
                .pattern(" C ")
                .define('C', Items.CLAY_BALL)
                .unlockedBy("has_clay", hasItem(Items.CLAY_BALL))
                .save(out, SiliconAgeMod.id("latex_cup"));

        Item leadIngot = SCContent1.MATERIAL_ITEMS.get(Material.LEAD).get(MaterialItemKind.INGOT).get();
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, SCContent1.LEAD_GLASS.get(), 4)
                .pattern("GLG")
                .pattern("LGL")
                .pattern("GLG")
                .define('G', Items.GLASS)
                .define('L', leadIngot)
                .unlockedBy("has_lead", hasItem(leadIngot))
                .save(out, SiliconAgeMod.id("lead_glass"));
    }

    /**
     * Non-crafting ore processing recipes: crushed/purified/dust smelting & blasting
     * (excluding Al/Mg which require electrolysis/Kroll) and all Phase 1 Crusher recipes.
     */
    public static void addProcessingRecipes(RecipeOutput out) {
        // 3. Smelting & Blasting of crushed / purified / dust -> ingot
        for (Material m : Material.values()) {
            if (m == Material.ALUMINIUM || m == Material.MAGNESIUM) {
                continue; // Al2O3 and MgO require electrolysis / Kroll
            }
            Item targetIngot = m == Material.IRON ? Items.IRON_INGOT
                    : m == Material.GOLD ? Items.GOLD_INGOT
                    : m.hasIngot ? SCContent1.MATERIAL_ITEMS.get(m).get(MaterialItemKind.INGOT).get()
                    : null;
            if (targetIngot == null) {
                continue;
            }
            for (MaterialItemKind k : new MaterialItemKind[]{
                    MaterialItemKind.CRUSHED_ORE,
                    MaterialItemKind.PURIFIED_CRUSHED_ORE,
                    MaterialItemKind.DUST
            }) {
                if (!m.has(k)) {
                    continue;
                }
                if (m == Material.COPPER && k == MaterialItemKind.CRUSHED_ORE) {
                    continue; // Already emitted in Phase 0C
                }
                Item src = SCContent1.MATERIAL_ITEMS.get(m).get(k).get();
                cook(out, src, targetIngot, 0.7F, m.itemId(k) + "_to_ingot_" + m.stem());
            }
        }

        // 5. Phase 1 Crusher Recipes for all ores + coal + diamond + raw vanilla ores
        Map<OreEntry, Material> oreToMat = new EnumMap<>(OreEntry.class);
        oreToMat.put(OreEntry.CASSITERITE, Material.TIN);
        oreToMat.put(OreEntry.GALENA, Material.LEAD);
        oreToMat.put(OreEntry.SPHALERITE, Material.ZINC);
        oreToMat.put(OreEntry.BAUXITE, Material.ALUMINIUM);
        oreToMat.put(OreEntry.ILMENITE, Material.TITANIUM);
        oreToMat.put(OreEntry.WOLFRAMITE, Material.TUNGSTEN);
        oreToMat.put(OreEntry.ARGYRODITE, Material.GERMANIUM);
        oreToMat.put(OreEntry.TANTALITE, Material.TANTALUM);
        oreToMat.put(OreEntry.BADDELEYITE, Material.ZIRCONIUM);
        oreToMat.put(OreEntry.SPERRYLITE, Material.PLATINUM);
        oreToMat.put(OreEntry.MONAZITE, Material.NEODYMIUM);
        oreToMat.put(OreEntry.MAGNESITE, Material.MAGNESIUM);
        oreToMat.put(OreEntry.SPODUMENE, Material.LITHIUM);

        for (var e : oreToMat.entrySet()) {
            OreEntry ore = e.getKey();
            Item crushed = SCContent1.MATERIAL_ITEMS.get(e.getValue()).get(MaterialItemKind.CRUSHED_ORE).get();
            out.accept(
                    SiliconAgeMod.id("crushing/" + ore.stoneBlockId()),
                    new CrusherRecipe(Ingredient.of(ore.commonOreItemTag()), 1, new ItemStack(crushed, 2), ItemStack.EMPTY, 0.0F, 120, 8),
                    null
            );
        }

        out.accept(
                SiliconAgeMod.id("crushing/quartzite_ore"),
                new CrusherRecipe(
                        Ingredient.of(OreEntry.QUARTZITE.commonOreItemTag()),
                        1,
                        new ItemStack(SCContent1.SILICON_ITEMS.get(SiliconMaterial.SILICA_SAND).get(), 2),
                        ItemStack.EMPTY,
                        0.0F,
                        120,
                        8
                ),
                null
        );

        out.accept(
                SiliconAgeMod.id("crushing/coal_to_carbon"),
                new CrusherRecipe(
                        Ingredient.of(Items.COAL),
                        1,
                        new ItemStack(SCContent1.MATERIAL_ITEMS.get(Material.CARBON).get(MaterialItemKind.DUST).get(), 1),
                        new ItemStack(SCContent1.MATERIAL_ITEMS.get(Material.ASH).get(MaterialItemKind.DUST_TINY).get(), 1),
                        0.10F,
                        100,
                        8
                ),
                null
        );

        out.accept(
                SiliconAgeMod.id("crushing/diamond_to_dust"),
                new CrusherRecipe(
                        Ingredient.of(Items.DIAMOND),
                        1,
                        new ItemStack(SCContent1.MATERIAL_ITEMS.get(Material.DIAMOND).get(MaterialItemKind.DUST).get(), 1),
                        ItemStack.EMPTY,
                        0.0F,
                        160,
                        8
                ),
                null
        );

        out.accept(
                SiliconAgeMod.id("crushing/raw_iron"),
                new CrusherRecipe(
                        Ingredient.of(Items.RAW_IRON),
                        1,
                        new ItemStack(SCContent1.MATERIAL_ITEMS.get(Material.IRON).get(MaterialItemKind.CRUSHED_ORE).get(), 2),
                        ItemStack.EMPTY,
                        0.0F,
                        120,
                        8
                ),
                null
        );

        out.accept(
                SiliconAgeMod.id("crushing/raw_gold"),
                new CrusherRecipe(
                        Ingredient.of(Items.RAW_GOLD),
                        1,
                        new ItemStack(SCContent1.MATERIAL_ITEMS.get(Material.GOLD).get(MaterialItemKind.CRUSHED_ORE).get(), 2),
                        ItemStack.EMPTY,
                        0.0F,
                        120,
                        8
                ),
                null
        );
    }

    private static void registerStorageBlock(RecipeOutput out, String blockId, Block block, Item ingot) {
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, block)
                .pattern("III")
                .pattern("III")
                .pattern("III")
                .define('I', ingot)
                .unlockedBy("has_ingot", hasItem(ingot))
                .save(out, SiliconAgeMod.id("storage/" + blockId));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ingot, 9)
                .requires(block)
                .unlockedBy("has_block", hasItem(block))
                .save(out, SiliconAgeMod.id("storage/unpack_" + blockId));
    }

    private static void cook(RecipeOutput out, Item src, Item dst, float xp, String key) {
        SimpleCookingRecipeBuilder.smelting(Ingredient.of(src), RecipeCategory.MISC, dst, xp, 200)
                .unlockedBy("has_src", hasItem(src))
                .save(out, SiliconAgeMod.id("smelting/" + key));
        SimpleCookingRecipeBuilder.blasting(Ingredient.of(src), RecipeCategory.MISC, dst, xp, 100)
                .unlockedBy("has_src", hasItem(src))
                .save(out, SiliconAgeMod.id("blasting/" + key));
    }
}
