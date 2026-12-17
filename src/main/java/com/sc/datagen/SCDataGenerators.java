package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockCableSC;
import com.sc.component.SCDataComponents;
import com.sc.init.SCContent0;
import com.sc.machine.UpgradeType;
import com.sc.recipe.CrusherRecipe;
import com.sc.tag.SCTags;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.client.model.generators.MultiPartBlockStateBuilder;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.data.event.GatherDataEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SCDataGenerators {

    private SCDataGenerators() {
    }

    @SubscribeEvent
    public static void gatherData(GatherDataEvent event) {
        DataGenerator generator = event.getGenerator();
        PackOutput output = generator.getPackOutput();
        ExistingFileHelper existingFileHelper = event.getExistingFileHelper();
        CompletableFuture<HolderLookup.Provider> lookup =
                event.getLookupProvider();

        generator.addProvider(
                event.includeServer(),
                new net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider(
                        output,
                        lookup,
                        com.sc.worldgen.SCWorldGenBootstrap.createBuilder(),
                        Set.of(SiliconAgeMod.MODID)
                )
        );

        generator.addProvider(
                event.includeServer(),
                new SCPhase1TagsProvider.SCBiomeTags(output, lookup, existingFileHelper)
        );

        generator.addProvider(
                event.includeServer(),
                new SCPhase1TagsProvider.SCFluidTags(output, lookup, existingFileHelper)
        );

        SCBlockTagsProvider blockTags = generator.addProvider(
                event.includeServer(),
                new SCBlockTagsProvider(output, lookup, existingFileHelper)
        );

        generator.addProvider(
                event.includeServer(),
                new SCItemTagsProvider(
                        output,
                        lookup,
                        blockTags.contentsGetter(),
                        existingFileHelper
                )
        );

        generator.addProvider(
                event.includeServer(),
                new SCLootTableProvider(output, lookup)
        );

        generator.addProvider(
                event.includeServer(),
                new SCRecipeProvider(output, lookup)
        );

        generator.addProvider(
                event.includeServer(),
                SCPhase11DataGen.createAdvancementProvider(output, lookup, existingFileHelper)
        );

        generator.addProvider(
                event.includeClient(),
                new SCBlockStateProvider(output, existingFileHelper)
        );

        generator.addProvider(
                event.includeClient(),
                new SCItemModelProvider(output, existingFileHelper)
        );
    }

    public static final class SCBlockTagsProvider extends BlockTagsProvider {

        public SCBlockTagsProvider(
                PackOutput output,
                CompletableFuture<HolderLookup.Provider> lookup,
                ExistingFileHelper existingFileHelper
        ) {
            super(output, lookup, SiliconAgeMod.MODID, existingFileHelper);
        }

        @Override
        protected void addTags(HolderLookup.Provider provider) {
            tag(BlockTags.MINEABLE_WITH_PICKAXE).add(
                    SCContent0.CHALCOPYRITE_ORE.get(),
                    SCContent0.DEEPSLATE_CHALCOPYRITE_ORE.get(),
                    SCContent0.CABLE_COPPER_INSULATED.get(),
                    SCContent0.CABLE_TUNGSTEN.get(),
                    SCContent0.SOLID_FUEL_GENERATOR.get(),
                    SCContent0.CRUSHER.get(),
                    SCContent0.TANK_STEEL.get()
            );

            tag(BlockTags.NEEDS_STONE_TOOL).add(
                    SCContent0.CHALCOPYRITE_ORE.get(),
                    SCContent0.DEEPSLATE_CHALCOPYRITE_ORE.get(),
                    SCContent0.SOLID_FUEL_GENERATOR.get(),
                    SCContent0.CRUSHER.get(),
                    SCContent0.TANK_STEEL.get()
            );

            tag(SCTags.ORES_COPPER_BLOCK).add(
                    SCContent0.CHALCOPYRITE_ORE.get(),
                    SCContent0.DEEPSLATE_CHALCOPYRITE_ORE.get()
            );

            tag(Tags.Blocks.ORES).add(
                    SCContent0.CHALCOPYRITE_ORE.get(),
                    SCContent0.DEEPSLATE_CHALCOPYRITE_ORE.get()
            );

            tag(SCTags.RELOCATION_NOT_SUPPORTED).add(
                    SCContent0.CABLE_COPPER_INSULATED.get(),
                    SCContent0.CABLE_TUNGSTEN.get(),
                    SCContent0.SOLID_FUEL_GENERATOR.get(),
                    SCContent0.CRUSHER.get()
            );

            tag(SCTags.CREATE_NON_MOVABLE).add(
                    SCContent0.CABLE_COPPER_INSULATED.get(),
                    SCContent0.CABLE_TUNGSTEN.get(),
                    SCContent0.SOLID_FUEL_GENERATOR.get(),
                    SCContent0.CRUSHER.get()
            );
            SCPhase1TagsProvider.addBlockTags(this::tag);
            SCPhase2DataGen.addBlockTags(this::tag);
            SCPhase3DataGen.addBlockTags(this::tag);
            SCPhase4DataGen.addBlockTags(this::tag);
            SCPhase5DataGen.addBlockTags(this::tag);
            SCPhase6DataGen.addBlockTags(this::tag);
            SCPhase7DataGen.addBlockTags(this::tag);
            SCPhase8DataGen.addBlockTags(this::tag);
            SCPhase9DataGen.addBlockTags(this::tag);
        }
    }

    public static final class SCItemTagsProvider extends ItemTagsProvider {

        public SCItemTagsProvider(
                PackOutput output,
                CompletableFuture<HolderLookup.Provider> lookup,
                CompletableFuture<TagsProvider.TagLookup<Block>> blockTags,
                ExistingFileHelper existingFileHelper
        ) {
            super(
                    output,
                    lookup,
                    blockTags,
                    SiliconAgeMod.MODID,
                    existingFileHelper
            );
        }

        @Override
        protected void addTags(HolderLookup.Provider provider) {
            tag(SCTags.WRENCHES).add(
                    SCContent0.WRENCH.get(),
                    SCContent0.WRENCH_ELECTRIC.get(),
                    SCContent0.WRENCH_QUANTUM.get()
            );

            tag(SCTags.ORES_COPPER).add(
                    SCContent0.CHALCOPYRITE_ORE.asItem(),
                    SCContent0.DEEPSLATE_CHALCOPYRITE_ORE.asItem()
            );

            tag(SCTags.CRUSHED_ORES_COPPER).add(
                    SCContent0.CRUSHED_ORE_COPPER.get()
            );
            SCPhase1TagsProvider.addItemTags(this::tag);
            SCPhase7DataGen.addItemTags(this::tag);
            SCPhase9DataGen.addItemTags(this::tag);
            SCPhase12DataGen.addItemTags(this::tag);
        }
    }

    public static final class SCLootTableProvider extends LootTableProvider {

        public SCLootTableProvider(
                PackOutput output,
                CompletableFuture<HolderLookup.Provider> lookup
        ) {
            super(
                    output,
                    Set.of(),
                    List.of(
                            new LootTableProvider.SubProviderEntry(
                                    SCBlockLootTables::new,
                                    LootContextParamSets.BLOCK
                            )
                    ),
                    lookup
            );
        }

        private static final class SCBlockLootTables
                extends BlockLootSubProvider {

            private SCBlockLootTables(HolderLookup.Provider registries) {
                super(
                        Set.of(),
                        FeatureFlags.REGISTRY.allFlags(),
                        registries
                );
            }

            @Override
            protected void generate() {
                dropSelf(SCContent0.CHALCOPYRITE_ORE.get());
                dropSelf(SCContent0.DEEPSLATE_CHALCOPYRITE_ORE.get());

                dropSelf(SCContent0.CABLE_COPPER_INSULATED.get());
                dropSelf(SCContent0.CABLE_TUNGSTEN.get());

                dropWithSavedMachine(SCContent0.SOLID_FUEL_GENERATOR.get());
                dropWithSavedMachine(SCContent0.CRUSHER.get());
                dropWithSavedMachine(SCContent0.TANK_STEEL.get());

                SCPhase1RecipesAndLoot.addLootTables(
                        this::dropSelf,
                        this::dropOther,
                        () -> add(
                                com.sc.init.SCContent1.HEVEA_LEAVES.get(),
                                createLeavesDrops(
                                        com.sc.init.SCContent1.HEVEA_LEAVES.get(),
                                        com.sc.init.SCContent1.HEVEA_SAPLING.get(),
                                        NORMAL_LEAVES_SAPLING_CHANCES
                                )
                        )
                );
                SCPhase2DataGen.addLootTables(
                        this::dropSelf,
                        this::dropWithSavedMachine
                );
                SCPhase3DataGen.addLootTables(
                        this::dropSelf,
                        this::dropWithSavedMachine,
                        blk -> add(blk, noDrop())
                );
                SCPhase4DataGen.addLootTables(this::dropWithSavedMachine);
                SCPhase5DataGen.addLootTables(this::dropSelf, this::dropWithSavedMachine);
                SCPhase6DataGen.addLootTables(this::dropSelf, this::dropWithSavedMachine);
                SCPhase7DataGen.addLootTables(this::dropSelf, this::dropWithSavedMachine);
                SCPhase8DataGen.addLootTables(this::dropSelf, this::dropWithSavedMachine);
                SCPhase9DataGen.addLootTables(this::dropSelf, this::dropOther);
            }

            private void dropWithSavedMachine(Block block) {
                // BlockEntity.collectImplicitComponents must expose SAVED_MACHINE.
                // Loose working inventory is handled separately by onRemove.
                add(
                        block,
                        LootTable.lootTable()
                                .withPool(
                                        applyExplosionCondition(
                                                block,
                                                LootPool.lootPool()
                                                        .setRolls(
                                                                ConstantValue.exactly(1.0F)
                                                        )
                                                        .add(
                                                                LootItem.lootTableItem(block)
                                                                        .apply(
                                                                                CopyComponentsFunction
                                                                                        .copyComponents(
                                                                                                CopyComponentsFunction
                                                                                                        .Source
                                                                                                        .BLOCK_ENTITY
                                                                                        )
                                                                                        .include(
                                                                                                SCDataComponents
                                                                                                        .SAVED_MACHINE
                                                                                                        .get()
                                                                                        )
                                                                        )
                                                        )
                                        )
                                )
                );
            }

            @Override
            protected Iterable<Block> getKnownBlocks() {
                return com.sc.registry.SCRegistries.BLOCKS.getEntries().stream()
                        .map(h -> (Block) h.get())
                        .toList();
            }
        }
    }

    public static final class SCRecipeProvider extends RecipeProvider {

        public SCRecipeProvider(
                PackOutput output,
                CompletableFuture<HolderLookup.Provider> lookup
        ) {
            super(output, lookup);
        }

        @Override
        protected void buildRecipes(RecipeOutput recipeOutput) {
            buildCookingRecipes(recipeOutput);
            buildCrushingRecipes(recipeOutput);
            SCPhase1RecipesAndLoot.addProcessingRecipes(recipeOutput);
            SCLegacyRecipesPart1A.register(recipeOutput);
            SCLegacyRecipesPart1B.register(recipeOutput);
            SCLegacyRecipesPart2.register(recipeOutput);
            SCLegacyRecipesPart3.register(recipeOutput);
            SCLegacyRecipesPart4.register(recipeOutput);
            SCPhase3DataGen.addTankUpgradeRecipes(recipeOutput);
            SCPhase4ProcessRecipes.addProcessRecipes(recipeOutput);
            SCPhase7DataGen.addSpecialRecipes(recipeOutput);
            SCPhase9DataGen.addRecipes(recipeOutput);
            SCPhase10DataGen.addRecipes(recipeOutput);
        }

        private void buildCraftingRecipes(RecipeOutput recipeOutput) {
            ShapedRecipeBuilder.shaped(
                            RecipeCategory.TOOLS,
                            SCContent0.WRENCH.get()
                    )
                    .pattern("I I")
                    .pattern(" I ")
                    .pattern(" I ")
                    .define('I', Items.IRON_INGOT)
                    .unlockedBy("has_iron_ingot", has(Items.IRON_INGOT))
                    .save(recipeOutput, SiliconAgeMod.id("wrench"));

            ShapedRecipeBuilder.shaped(
                            RecipeCategory.REDSTONE,
                            SCContent0.CABLE_COPPER_INSULATED.get(),
                            6
                    )
                    .pattern("WWW")
                    .pattern("CCC")
                    .pattern("WWW")
                    .define('W', net.minecraft.tags.ItemTags.WOOL)
                    .define('C', Items.COPPER_INGOT)
                    .unlockedBy("has_copper_ingot", has(Items.COPPER_INGOT))
                    .save(
                            recipeOutput,
                            SiliconAgeMod.id("cable_copper_insulated")
                    );

            ShapedRecipeBuilder.shaped(
                            RecipeCategory.REDSTONE,
                            SCContent0.SOLID_FUEL_GENERATOR.get()
                    )
                    .pattern("ICI")
                    .pattern("IFI")
                    .pattern("IRI")
                    .define('I', Items.IRON_INGOT)
                    .define('C', SCContent0.CABLE_COPPER_INSULATED.get())
                    .define('F', Items.FURNACE)
                    .define('R', Items.REDSTONE)
                    .unlockedBy("has_furnace", has(Items.FURNACE))
                    .save(
                            recipeOutput,
                            SiliconAgeMod.id("solid_fuel_generator")
                    );

            ShapedRecipeBuilder.shaped(
                            RecipeCategory.REDSTONE,
                            SCContent0.CRUSHER.get()
                    )
                    .pattern("FFF")
                    .pattern("IPI")
                    .pattern("CRC")
                    .define('F', Items.FLINT)
                    .define('I', Items.IRON_INGOT)
                    .define('P', Items.PISTON)
                    .define('C', SCContent0.CABLE_COPPER_INSULATED.get())
                    .define('R', Items.REDSTONE)
                    .unlockedBy(
                            "has_copper_cable",
                            has(SCContent0.CABLE_COPPER_INSULATED.get())
                    )
                    .save(recipeOutput, SiliconAgeMod.id("crusher"));

            ShapedRecipeBuilder.shaped(
                            RecipeCategory.MISC,
                            SCContent0.TANK_STEEL.get()
                    )
                    .pattern("III")
                    .pattern("G G")
                    .pattern("III")
                    .define('I', Items.IRON_INGOT)
                    .define('G', Items.GLASS)
                    .unlockedBy("has_iron_ingot", has(Items.IRON_INGOT))
                    .save(recipeOutput, SiliconAgeMod.id("tank_steel"));
        }

        private void buildCookingRecipes(RecipeOutput recipeOutput) {
            Item crushedCopper = SCContent0.CRUSHED_ORE_COPPER.get();

            SimpleCookingRecipeBuilder.smelting(
                            Ingredient.of(crushedCopper),
                            RecipeCategory.MISC,
                            Items.COPPER_INGOT,
                            0.7F,
                            200
                    )
                    .unlockedBy("has_crushed_ore_copper", has(crushedCopper))
                    .save(
                            recipeOutput,
                            SiliconAgeMod.id(
                                    "smelting/copper_ingot_from_crushed_ore_copper"
                            )
                    );

            SimpleCookingRecipeBuilder.blasting(
                            Ingredient.of(crushedCopper),
                            RecipeCategory.MISC,
                            Items.COPPER_INGOT,
                            0.7F,
                            100
                    )
                    .unlockedBy("has_crushed_ore_copper", has(crushedCopper))
                    .save(
                            recipeOutput,
                            SiliconAgeMod.id(
                                    "blasting/copper_ingot_from_crushed_ore_copper"
                            )
                    );
        }

        private void buildCrushingRecipes(RecipeOutput recipeOutput) {
            recipeOutput.accept(
                    SiliconAgeMod.id("crushing/chalcopyrite_ore"),
                    new CrusherRecipe(
                            Ingredient.of(SCTags.ORES_COPPER),
                            1,
                            new ItemStack(
                                    SCContent0.CRUSHED_ORE_COPPER.get(),
                                    2
                            ),
                            ItemStack.EMPTY,
                            0.0F,
                            120,
                            8
                    ),
                    null
            );

            recipeOutput.accept(
                    SiliconAgeMod.id("crushing/raw_copper"),
                    new CrusherRecipe(
                            Ingredient.of(Items.RAW_COPPER),
                            1,
                            new ItemStack(
                                    SCContent0.CRUSHED_ORE_COPPER.get(),
                                    2
                            ),
                            ItemStack.EMPTY,
                            0.0F,
                            120,
                            8
                    ),
                    null
            );

            recipeOutput.accept(
                    SiliconAgeMod.id("crushing/cobblestone"),
                    new CrusherRecipe(
                            Ingredient.of(Items.COBBLESTONE),
                            1,
                            new ItemStack(Items.GRAVEL),
                            new ItemStack(Items.SAND),
                            0.25F,
                            80,
                            8
                    ),
                    null
            );

            recipeOutput.accept(
                    SiliconAgeMod.id("crushing/gravel"),
                    new CrusherRecipe(
                            Ingredient.of(Items.GRAVEL),
                            1,
                            new ItemStack(Items.SAND),
                            ItemStack.EMPTY,
                            0.0F,
                            80,
                            8
                    ),
                    null
            );
        }
    }

    public static final class SCBlockStateProvider extends BlockStateProvider {

        public SCBlockStateProvider(
                PackOutput output,
                ExistingFileHelper existingFileHelper
        ) {
            super(output, SiliconAgeMod.MODID, existingFileHelper);
        }

        @Override
        protected void registerStatesAndModels() {
            simpleBlockWithItem(
                    SCContent0.CHALCOPYRITE_ORE.get(),
                    models().cubeAll(
                            "chalcopyrite_ore",
                            modLoc("block/ore_chalcopyrite")
                    )
            );

            simpleBlockWithItem(
                    SCContent0.DEEPSLATE_CHALCOPYRITE_ORE.get(),
                    models().cubeAll(
                            "deepslate_chalcopyrite_ore",
                            modLoc("block/ore_chalcopyrite")
                    )
            );

            simpleBlockWithItem(
                    SCContent0.TANK_STEEL.get(),
                    models().cubeBottomTop(
                            "tank_steel",
                            modLoc("block/tank/steel_side"),
                            modLoc("block/tank/steel_top"),
                            modLoc("block/tank/steel_top")
                    ).renderType("cutout")
            );

            registerMachine(
                    SCContent0.SOLID_FUEL_GENERATOR.get(),
                    "solid_fuel",
                    "machine_solid_fuel_generator_front"
            );

            registerMachine(
                    SCContent0.CRUSHER.get(),
                    "crusher",
                    "machine_crusher_front"
            );

            registerCable(
                    SCContent0.CABLE_COPPER_INSULATED.get(),
                    "cable_copper_insulated"
            );

            registerCable(
                    SCContent0.CABLE_TUNGSTEN.get(),
                    "cable_tungsten"
            );
            SCPhase1Models.registerBlockStates(this);
            SCPhase2DataGen.registerBlockStates(this);
            SCPhase3DataGen.registerBlockStates(this);
            SCPhase4DataGen.registerBlockStates(this);
            SCPhase5DataGen.registerBlockStates(this);
            SCPhase6DataGen.registerBlockStates(this);
            SCPhase7DataGen.registerBlockStates(this);
            SCPhase8DataGen.registerBlockStates(this);
            SCPhase9DataGen.registerBlockStates(this);
        }

        private void registerMachine(
                Block block,
                String modelName,
                String frontTexture
        ) {
            ResourceLocation casing = modLoc("block/machine_casing_lv");

            BlockModelBuilder model = models().orientable(
                    modelName,
                    casing,
                    modLoc("block/" + frontTexture),
                    casing
            );

            horizontalBlock(block, model);
            simpleBlockItem(block, model);
        }

        private void registerCable(Block block, String name) {
            ResourceLocation coreTex = modLoc("block/conduit/" + name + "_core");
            ResourceLocation armTex = modLoc("block/conduit/" + name);

            BlockModelBuilder core = models()
                    .getBuilder(name + "_core")
                    .texture("particle", coreTex)
                    .texture("all", coreTex)
                    .element()
                        .from(5.0F, 5.0F, 5.0F)
                        .to(11.0F, 11.0F, 11.0F)
                        .allFaces((direction, face) -> face.texture("#all").uvs(0.0F, 0.0F, 16.0F, 16.0F))
                    .end();

            // Base arm points north. Rotations reuse the same geometry.
            BlockModelBuilder arm = models()
                    .getBuilder(name + "_arm")
                    .texture("particle", armTex)
                    .texture("all", armTex)
                    .element()
                        .from(5.0F, 5.0F, 0.0F)
                        .to(11.0F, 11.0F, 5.0F)
                        .allFaces((direction, face) -> face.texture("#all").uvs(0.0F, 0.0F, 16.0F, 16.0F))
                    .end();

            // 1.7.10 ConduitRenderer.renderInventoryBlock 3D segment (arm 0..16 x [4.8..11.2] + core [3.6..12.4])
            BlockModelBuilder inv = models()
                    .withExistingParent(name + "_inventory", mcLoc("block/block"))
                    .texture("particle", coreTex)
                    .texture("arm", armTex)
                    .texture("core", coreTex)
                    .element()
                        .from(0.0F, 4.8F, 4.8F)
                        .to(16.0F, 11.2F, 11.2F)
                        .allFaces((direction, face) -> face
                                .texture(direction.getAxis() == net.minecraft.core.Direction.Axis.X ? "#core" : "#arm")
                                .uvs(0.0F, 0.0F, 16.0F, 16.0F))
                    .end()
                    .element()
                        .from(3.6F, 3.6F, 3.6F)
                        .to(12.4F, 12.4F, 12.4F)
                        .allFaces((direction, face) -> face.texture("#core").uvs(0.0F, 0.0F, 16.0F, 16.0F))
                    .end();
            simpleBlockItem(block, inv);

            MultiPartBlockStateBuilder multipart = getMultipartBuilder(block);

            multipart.part()
                    .modelFile(core)
                    .addModel()
                    .end();

            multipart.part()
                    .modelFile(arm)
                    .addModel()
                    .condition(BlockCableSC.NORTH, true)
                    .end();

            multipart.part()
                    .modelFile(arm)
                    .rotationY(90)
                    .addModel()
                    .condition(BlockCableSC.EAST, true)
                    .end();

            multipart.part()
                    .modelFile(arm)
                    .rotationY(180)
                    .addModel()
                    .condition(BlockCableSC.SOUTH, true)
                    .end();

            multipart.part()
                    .modelFile(arm)
                    .rotationY(270)
                    .addModel()
                    .condition(BlockCableSC.WEST, true)
                    .end();

            multipart.part()
                    .modelFile(arm)
                    .rotationX(270)
                    .addModel()
                    .condition(BlockCableSC.UP, true)
                    .end();

            multipart.part()
                    .modelFile(arm)
                    .rotationX(90)
                    .addModel()
                    .condition(BlockCableSC.DOWN, true)
                    .end();

            // WATERLOGGED does not affect multipart geometry.
            // Cable item models are generated by SCItemModelProvider.
        }
    }

    public static final class SCItemModelProvider extends ItemModelProvider {

        public SCItemModelProvider(
                PackOutput output,
                ExistingFileHelper existingFileHelper
        ) {
            super(output, SiliconAgeMod.MODID, existingFileHelper);
        }

        @Override
        protected void registerModels() {
            basicItem(SCContent0.CRUSHED_ORE_COPPER.get());

            handheldItem(SCContent0.WRENCH.get());
            handheldItem(SCContent0.WRENCH_ELECTRIC.get());
            handheldItem(SCContent0.WRENCH_QUANTUM.get());

            for (UpgradeType type : UpgradeType.values()) {
                basicItem(SCContent0.upgrade(type).get());
            }
            SCPhase1Models.registerItemModels(this);
            SCPhase2DataGen.registerItemModels(this);
            SCPhase3DataGen.registerItemModels(this);
            SCPhase4DataGen.registerItemModels(this);
            SCPhase5DataGen.registerItemModels(this);
            SCPhase7DataGen.registerItemModels(this);
            SCPhase8DataGen.registerItemModels(this);
            SCPhase9DataGen.registerItemModels(this);
            SCPhase10DataGen.registerItemModels(this);
            SCPhase11DataGen.registerItemModels(this);
        }

        public net.neoforged.neoforge.client.model.generators.ItemModelBuilder
                handheldItem(Item item) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);

            return withExistingParent(
                    id.getPath(),
                    mcLoc("item/handheld")
            ).texture(
                    "layer0",
                    ResourceLocation.fromNamespaceAndPath(
                            id.getNamespace(),
                            "item/" + id.getPath()
                    )
            );
        }
    }
}
