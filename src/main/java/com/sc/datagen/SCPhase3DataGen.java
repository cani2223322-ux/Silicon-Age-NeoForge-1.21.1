package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockItemTubeSC;
import com.sc.block.BlockPipeSC;
import com.sc.block.BlockTankSC.TankTier;
import com.sc.energy.CableType;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.logistics.PipeType;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.recipe.TankUpgradeRecipe;
import com.sc.tag.SCTags;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.tags.IntrinsicHolderTagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.client.model.generators.MultiPartBlockStateBuilder;

public final class SCPhase3DataGen {

    private SCPhase3DataGen() {
    }

    private static Criterion<?> hasItem(ItemLike item) {
        return InventoryChangeTrigger.TriggerInstance.hasItems(item);
    }

    private static Item ingot(Material m) {
        return SCContent1.MATERIAL_ITEMS.get(m).get(MaterialItemKind.INGOT).get();
    }

    private static Item comp(SimpleComponentId id) {
        return SCContent1.SIMPLE_COMPONENTS.get(id).get();
    }

    private static Item si(SiliconMaterial id) {
        return SCContent1.siliconItem(id).get();
    }

    public static void addBlockTags(
            Function<TagKey<Block>, IntrinsicHolderTagsProvider.IntrinsicTagAppender<Block>> tag
    ) {
        var pickaxe = tag.apply(BlockTags.MINEABLE_WITH_PICKAXE);
        var stoneTool = tag.apply(BlockTags.NEEDS_STONE_TOOL);
        var nonReloc = tag.apply(SCTags.RELOCATION_NOT_SUPPORTED);
        var nonMovable = tag.apply(SCTags.CREATE_NON_MOVABLE);

        for (var b : SCContent3.PIPES.values()) {
            pickaxe.add(b.get());
            nonReloc.add(b.get());
            nonMovable.add(b.get());
        }
        pickaxe.add(SCContent3.TUBE_ITEM_PNEUMATIC.get());
        nonReloc.add(SCContent3.TUBE_ITEM_PNEUMATIC.get());
        nonMovable.add(SCContent3.TUBE_ITEM_PNEUMATIC.get());

        pickaxe.add(SCContent3.CONDUIT_BUNDLE.get());
        nonReloc.add(SCContent3.CONDUIT_BUNDLE.get());
        nonMovable.add(SCContent3.CONDUIT_BUNDLE.get());

        for (var t : SCContent3.EXTRA_TANKS.values()) {
            pickaxe.add(t.get());
            stoneTool.add(t.get());
        }

        pickaxe.add(SCContent3.WATER_INTAKE.get(), SCContent3.DISPOSAL_TANK.get());
        stoneTool.add(SCContent3.WATER_INTAKE.get(), SCContent3.DISPOSAL_TANK.get());
        nonReloc.add(SCContent3.WATER_INTAKE.get(), SCContent3.DISPOSAL_TANK.get());
        nonMovable.add(SCContent3.WATER_INTAKE.get(), SCContent3.DISPOSAL_TANK.get());
    }

    public static void addLootTables(
            Consumer<Block> dropSelf,
            Consumer<Block> dropWithSavedMachine,
            Consumer<Block> dropEmpty
    ) {
        SCContent3.PIPES.values().forEach(b -> dropSelf.accept(b.get()));
        dropSelf.accept(SCContent3.TUBE_ITEM_PNEUMATIC.get());
        dropEmpty.accept(SCContent3.CONDUIT_BUNDLE.get());
        SCContent3.EXTRA_TANKS.values().forEach(t -> dropWithSavedMachine.accept(t.get()));
        dropSelf.accept(SCContent3.WATER_INTAKE.get());
        dropSelf.accept(SCContent3.DISPOSAL_TANK.get());
    }

    public static void addTankUpgradeRecipes(RecipeOutput out) {
        // Exact 1.7.10 ModRecipesCrafting.tanks() (TankUpgradeRecipeSC)
        registerTankUpgrade(out, TankTier.STEEL, TankTier.TITANIUM,
                "IGI", "GXG", "IGI",
                'I', Ingredient.of(ingot(Material.TITANIUM)), 'G', Ingredient.of(Items.GLASS));
        registerTankUpgrade(out, TankTier.TITANIUM, TankTier.TUNGSTEN,
                "IGI", "GXG", "IGI",
                'I', Ingredient.of(ingot(Material.TUNGSTEN)), 'G', Ingredient.of(Items.GLASS));
        registerTankUpgrade(out, TankTier.TUNGSTEN, TankTier.SUPERCONDUCTOR,
                "NGN", "GXG", "NGN",
                'N', Ingredient.of(comp(SimpleComponentId.NB3_SN_PLATE)), 'G', Ingredient.of(Items.GLASS));
        registerTankUpgrade(out, TankTier.SUPERCONDUCTOR, TankTier.SINGULAR,
                "HCH", "GXG", "HCH",
                'H', Ingredient.of(ingot(Material.HAFNIUM)),
                'C', Ingredient.of(SCContent2.cable(CableType.SINGULAR).asItem()),
                'G', Ingredient.of(Items.GLASS));
    }

    public static void addRecipes(RecipeOutput out) {
        // 1. 4 Fluid Pipes & Pneumatic Item Tube & Conduit Bundle frame
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent3.PIPES.get(PipeType.COPPER).get(), 6)
                .pattern("CCC").pattern("GGG").pattern("CCC")
                .define('C', ingot(Material.COPPER)).define('G', Items.GLASS)
                .unlockedBy("has_copper", hasItem(ingot(Material.COPPER)))
                .save(out, SiliconAgeMod.id("pipe_copper"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent3.PIPES.get(PipeType.STEEL).get(), 6)
                .pattern("SSS").pattern("GGG").pattern("SSS")
                .define('S', ingot(Material.STEEL)).define('G', Items.GLASS)
                .unlockedBy("has_steel", hasItem(ingot(Material.STEEL)))
                .save(out, SiliconAgeMod.id("pipe_steel"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent3.PIPES.get(PipeType.PTFE).get(), 6)
                .pattern("PPP").pattern("GGG").pattern("PPP")
                .define('P', comp(SimpleComponentId.PTFE_SHEET)).define('G', Items.GLASS)
                .unlockedBy("has_ptfe", hasItem(comp(SimpleComponentId.PTFE_SHEET)))
                .save(out, SiliconAgeMod.id("pipe_ptfe"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent3.PIPES.get(PipeType.TITANIUM).get(), 6)
                .pattern("TTT").pattern("GGG").pattern("TTT")
                .define('T', ingot(Material.TITANIUM)).define('G', Items.GLASS)
                .unlockedBy("has_ti", hasItem(ingot(Material.TITANIUM)))
                .save(out, SiliconAgeMod.id("pipe_titanium"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent3.TUBE_ITEM_PNEUMATIC.get(), 6)
                .pattern("ASA").pattern("G G").pattern("ASA")
                .define('A', ingot(Material.ALUMINIUM))
                .define('S', comp(SimpleComponentId.RUBBER))
                .define('G', Items.GLASS)
                .unlockedBy("has_al", hasItem(ingot(Material.ALUMINIUM)))
                .save(out, SiliconAgeMod.id("tube_item_pneumatic"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent3.CONDUIT_BUNDLE.get(), 4)
                .pattern("SRS").pattern("R R").pattern("SRS")
                .define('S', ingot(Material.STEEL))
                .define('R', comp(SimpleComponentId.RUBBER))
                .unlockedBy("has_steel", hasItem(ingot(Material.STEEL)))
                .save(out, SiliconAgeMod.id("conduit_bundle"));

        // 2. Fluid-preserving Tank Tier Upgrade Recipes
        registerTankUpgrade(out, TankTier.STEEL, TankTier.TITANIUM, ingot(Material.TITANIUM), Items.GLASS);
        registerTankUpgrade(out, TankTier.TITANIUM, TankTier.TUNGSTEN, ingot(Material.TUNGSTEN), SCContent1.LEAD_GLASS.asItem());
        registerTankUpgrade(out, TankTier.TUNGSTEN, TankTier.SUPERCONDUCTOR, comp(SimpleComponentId.NB3_SN_PLATE), SCContent2.cable(CableType.SUPERCONDUCTOR).asItem());
        registerTankUpgrade(out, TankTier.SUPERCONDUCTOR, TankTier.SINGULAR, comp(SimpleComponentId.W_TI_PLATE), comp(SimpleComponentId.MATTER_CAPSULE));

        // 3. Water Intake & Disposal Tank
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent3.WATER_INTAKE.get())
                .pattern("BIB").pattern("CHC").pattern("CPC")
                .define('B', Items.IRON_BARS)
                .define('I', Items.BUCKET)
                .define('C', ingot(Material.COPPER))
                .define('H', comp(SimpleComponentId.STEEL_CASING))
                .define('P', SCContent3.PIPES.get(PipeType.COPPER).get())
                .unlockedBy("has_copper", hasItem(ingot(Material.COPPER)))
                .save(out, SiliconAgeMod.id("water_intake"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent3.DISPOSAL_TANK.get())
                .pattern("SBS").pattern("CHC").pattern("SLS")
                .define('S', ingot(Material.STEEL))
                .define('B', Items.IRON_BARS)
                .define('C', SCContent3.PIPES.get(PipeType.STEEL).get())
                .define('H', comp(SimpleComponentId.STEEL_CASING))
                .define('L', Items.LAVA_BUCKET)
                .unlockedBy("has_steel", hasItem(ingot(Material.STEEL)))
                .save(out, SiliconAgeMod.id("disposal_tank"));

        // 4. Filters & Tube Speed Upgrade
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, SCContent3.ITEM_FILTER_BASIC.get())
                .pattern(" P ").pattern("PHP").pattern(" P ")
                .define('P', Items.PAPER)
                .define('H', Items.HOPPER)
                .unlockedBy("has_hopper", hasItem(Items.HOPPER))
                .save(out, SiliconAgeMod.id("item_filter_basic"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, SCContent3.ITEM_FILTER_ADVANCED.get())
                .pattern(" G ").pattern("CFC").pattern(" R ")
                .define('G', ingot(Material.SILVER))
                .define('C', si(SiliconMaterial.TRANSISTOR))
                .define('F', SCContent3.ITEM_FILTER_BASIC.get())
                .define('R', Items.REDSTONE)
                .unlockedBy("has_filter", hasItem(SCContent3.ITEM_FILTER_BASIC.get()))
                .save(out, SiliconAgeMod.id("item_filter_advanced"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, SCContent3.FLUID_FILTER.get())
                .pattern(" P ").pattern("BHB").pattern(" P ")
                .define('P', Items.PAPER)
                .define('B', Items.BUCKET)
                .define('H', si(SiliconMaterial.TRANSISTOR))
                .unlockedBy("has_bucket", hasItem(Items.BUCKET))
                .save(out, SiliconAgeMod.id("fluid_filter"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, SCContent3.TUBE_SPEED_UPGRADE.get(), 2)
                .pattern(" R ").pattern("ATA").pattern(" P ")
                .define('R', Items.REDSTONE)
                .define('A', ingot(Material.ALUMINIUM))
                .define('T', SCContent3.TUBE_ITEM_PNEUMATIC.get())
                .define('P', Items.PISTON)
                .unlockedBy("has_tube", hasItem(SCContent3.TUBE_ITEM_PNEUMATIC.get()))
                .save(out, SiliconAgeMod.id("tube_speed_upgrade"));
    }

    private static void registerTankUpgrade(
            RecipeOutput out,
            TankTier prev,
            TankTier next,
            String r1,
            String r2,
            String r3,
            Object... defs
    ) {
        java.util.Map<Character, Ingredient> keys = new java.util.HashMap<>();
        keys.put('X', Ingredient.of(SCContent3.tank(prev).get()));
        for (int i = 0; i + 1 < defs.length; i += 2) {
            keys.put((Character) defs[i], (Ingredient) defs[i + 1]);
        }
        ShapedRecipePattern pattern = ShapedRecipePattern.of(keys, List.of(r1, r2, r3));
        ShapedRecipe base = new ShapedRecipe(
                "tanks",
                CraftingBookCategory.MISC,
                pattern,
                new ItemStack(SCContent3.tank(next).get()),
                true
        );
        out.accept(
                SiliconAgeMod.id(next.id() + "_upgrade"),
                new TankUpgradeRecipe(base),
                null
        );
    }

    private static void registerTankUpgrade(
            RecipeOutput out,
            TankTier prev,
            TankTier next,
            Item plate,
            Item corner
    ) {
        ShapedRecipePattern pattern = ShapedRecipePattern.of(
                Map.of(
                        'C', Ingredient.of(corner),
                        'P', Ingredient.of(plate),
                        'T', Ingredient.of(SCContent3.tank(prev).get())
                ),
                List.of("CPC", "PTP", "CPC")
        );
        ShapedRecipe base = new ShapedRecipe(
                "tanks",
                CraftingBookCategory.MISC,
                pattern,
                new ItemStack(SCContent3.tank(next).get()),
                true
        );
        out.accept(
                SiliconAgeMod.id(next.id() + "_upgrade"),
                new TankUpgradeRecipe(base),
                null
        );
    }

    public static void registerBlockStates(BlockStateProvider p) {
        for (var entry : SCContent3.PIPES.entrySet()) {
            registerConduitMultipart(
                    p,
                    entry.getValue().get(),
                    entry.getKey().id(),
                    BlockPipeSC.NORTH, BlockPipeSC.EAST, BlockPipeSC.SOUTH,
                    BlockPipeSC.WEST, BlockPipeSC.UP, BlockPipeSC.DOWN
            );
        }

        registerConduitMultipart(
                p,
                SCContent3.TUBE_ITEM_PNEUMATIC.get(),
                "tube_item_pneumatic",
                BlockItemTubeSC.NORTH, BlockItemTubeSC.EAST, BlockItemTubeSC.SOUTH,
                BlockItemTubeSC.WEST, BlockItemTubeSC.UP, BlockItemTubeSC.DOWN
        );

        // Conduit bundle renders dynamically via ConduitBundleRendererSC; provide particle model & item model
        BlockModelBuilder bundleModel = p.models().getBuilder("conduit_bundle")
                .texture("particle", p.modLoc("block/conduit/cable_copper_insulated_core"));
        p.simpleBlock(SCContent3.CONDUIT_BUNDLE.get(), bundleModel);

        // Remaining 4 Portable Tanks
        registerTankModel(p, TankTier.TITANIUM, "titanium");
        registerTankModel(p, TankTier.TUNGSTEN, "tungsten");
        registerTankModel(p, TankTier.SUPERCONDUCTOR, "superconductor");
        registerTankModel(p, TankTier.SINGULAR, "singular");

        // Water Intake & Disposal Tank
        p.simpleBlockWithItem(
                SCContent3.WATER_INTAKE.get(),
                p.models().cubeBottomTop(
                        "water_intake",
                        p.modLoc("block/water_intake_side"),
                        p.modLoc("block/water_intake_bottom"),
                        p.modLoc("block/water_intake_top")
                )
        );

        p.simpleBlockWithItem(
                SCContent3.DISPOSAL_TANK.get(),
                p.models().cubeBottomTop(
                        "disposal_tank",
                        p.modLoc("block/disposal_tank_side"),
                        p.modLoc("block/disposal_tank_top"),
                        p.modLoc("block/disposal_tank_top")
                )
        );
    }

    private static void registerTankModel(BlockStateProvider p, TankTier tier, String stem) {
        Block block = SCContent3.tank(tier).get();
        p.simpleBlockWithItem(
                block,
                p.models().cubeBottomTop(
                        tier.id(),
                        p.modLoc("block/tank/" + stem + "_side"),
                        p.modLoc("block/tank/" + stem + "_top"),
                        p.modLoc("block/tank/" + stem + "_top")
                ).renderType("cutout")
        );
    }

    private static void registerConduitMultipart(
            BlockStateProvider p,
            Block block,
            String name,
            BooleanProperty north,
            BooleanProperty east,
            BooleanProperty south,
            BooleanProperty west,
            BooleanProperty up,
            BooleanProperty down
    ) {
        ResourceLocation coreTex = p.modLoc("block/conduit/" + name + "_core");
        ResourceLocation armTex = p.modLoc("block/conduit/" + name);

        BlockModelBuilder core = p.models()
                .getBuilder(name + "_core")
                .texture("particle", coreTex)
                .texture("all", coreTex)
                .element()
                    .from(5.0F, 5.0F, 5.0F)
                    .to(11.0F, 11.0F, 11.0F)
                    .allFaces((direction, face) -> face.texture("#all"))
                .end();

        BlockModelBuilder arm = p.models()
                .getBuilder(name + "_arm")
                .texture("particle", armTex)
                .texture("all", armTex)
                .element()
                    .from(5.0F, 5.0F, 0.0F)
                    .to(11.0F, 11.0F, 5.0F)
                    .allFaces((direction, face) -> face.texture("#all"))
                .end();

        // 1.7.10 ConduitRenderer.renderInventoryBlock 3D segment for fluid pipes & pneumatic tube
        BlockModelBuilder inv = p.models()
                .withExistingParent(name + "_inventory", p.mcLoc("block/block"))
                .texture("particle", coreTex)
                .texture("arm", armTex)
                .texture("core", coreTex)
                .element()
                    .from(0.0F, 4.8F, 4.8F)
                    .to(16.0F, 11.2F, 11.2F)
                    .allFaces((direction, face) -> face.texture("#arm"))
                .end()
                .element()
                    .from(3.6F, 3.6F, 3.6F)
                    .to(12.4F, 12.4F, 12.4F)
                    .allFaces((direction, face) -> face.texture("#core"))
                .end();
        p.simpleBlockItem(block, inv);

        MultiPartBlockStateBuilder mp = p.getMultipartBuilder(block);
        mp.part().modelFile(core).addModel().end();
        mp.part().modelFile(arm).addModel().condition(north, true).end();
        mp.part().modelFile(arm).rotationY(90).addModel().condition(east, true).end();
        mp.part().modelFile(arm).rotationY(180).addModel().condition(south, true).end();
        mp.part().modelFile(arm).rotationY(270).addModel().condition(west, true).end();
        mp.part().modelFile(arm).rotationX(270).addModel().condition(up, true).end();
        mp.part().modelFile(arm).rotationX(90).addModel().condition(down, true).end();
    }

    public static void registerItemModels(ItemModelProvider p) {
        // Pipes & pneumatic tube use 3D *_inventory block models generated in registerConduitMultipart
        p.withExistingParent("conduit_bundle", p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("item/cable_copper_insulated"))
                .texture("layer1", p.modLoc("item/pipe_steel"));

        p.basicItem(SCContent3.ITEM_FILTER_BASIC.get());
        p.basicItem(SCContent3.ITEM_FILTER_ADVANCED.get());
        p.basicItem(SCContent3.FLUID_FILTER.get());
        p.basicItem(SCContent3.TUBE_SPEED_UPGRADE.get());
    }
}
