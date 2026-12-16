package com.sc.worldgen;

import com.sc.SiliconAgeMod;
import java.util.List;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.data.worldgen.placement.PlacementUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.SurfaceWaterDepthFilter;
import net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.BiomeModifiers;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Datapack world generation bootstrap for Silicon Age.
 *
 * <p>Biome tag definitions must be supplied by the biome tag provider.
 * Each filtered ore uses a single combined tag to prevent duplicate
 * feature insertion when multiple biome filters overlap.
 */
public final class SCWorldGenBootstrap {

    public static final TagKey<Biome> HAS_HEVEA =
            TagKey.create(Registries.BIOME, SiliconAgeMod.id("has_hevea"));

    private static final String LIMESTONE = "limestone";
    private static final String HEVEA_TREE = "hevea_tree";

    private SCWorldGenBootstrap() {
    }

    public static RegistrySetBuilder createBuilder() {
        return new RegistrySetBuilder()
                .add(Registries.CONFIGURED_FEATURE,
                        SCWorldGenBootstrap::bootstrapConfiguredFeatures)
                .add(Registries.PLACED_FEATURE,
                        SCWorldGenBootstrap::bootstrapPlacedFeatures)
                .add(NeoForgeRegistries.Keys.BIOME_MODIFIERS,
                        SCWorldGenBootstrap::bootstrapBiomeModifiers);
    }

    /**
     * Combined biome tag containing the union of an ore's biome filters.
     */
    public static TagKey<Biome> biomeTagForOre(OreEntry ore) {
        return TagKey.create(Registries.BIOME,
                SiliconAgeMod.id("has_ore_" + ore.oreName()));
    }

    private static ResourceKey<ConfiguredFeature<?, ?>> configuredKey(String path) {
        return ResourceKey.create(Registries.CONFIGURED_FEATURE, SiliconAgeMod.id(path));
    }

    private static ResourceKey<PlacedFeature> placedKey(String path) {
        return ResourceKey.create(Registries.PLACED_FEATURE, SiliconAgeMod.id(path));
    }

    private static ResourceKey<BiomeModifier> modifierKey(String path) {
        return ResourceKey.create(NeoForgeRegistries.Keys.BIOME_MODIFIERS,
                SiliconAgeMod.id(path));
    }

    private static String orePath(OreEntry ore) {
        return "ore_" + ore.oreName();
    }

    // ---------------------------------------------------------------- configured features

    private static void bootstrapConfiguredFeatures(
            BootstrapContext<ConfiguredFeature<?, ?>> context) {

        TagMatchTest stone = new TagMatchTest(BlockTags.STONE_ORE_REPLACEABLES);
        TagMatchTest deepslate = new TagMatchTest(BlockTags.DEEPSLATE_ORE_REPLACEABLES);

        for (OreEntry ore : OreEntry.values()) {
            OreConfiguration configuration = new OreConfiguration(
                    List.of(
                            OreConfiguration.target(
                                    stone,
                                    BuiltInRegistries.BLOCK.get(
                                            SiliconAgeMod.id(ore.stoneBlockId()))
                                            .defaultBlockState()),
                            OreConfiguration.target(
                                    deepslate,
                                    BuiltInRegistries.BLOCK.get(
                                            SiliconAgeMod.id(ore.deepslateBlockId()))
                                            .defaultBlockState())
                    ),
                    ore.veinSize());

            context.register(configuredKey(orePath(ore)),
                    new ConfiguredFeature<>(Feature.ORE, configuration));
        }

        context.register(configuredKey(LIMESTONE),
                new ConfiguredFeature<>(Feature.ORE,
                        new OreConfiguration(
                                stone,
                                BuiltInRegistries.BLOCK.get(SiliconAgeMod.id(LIMESTONE))
                                        .defaultBlockState(),
                                20)));

        @SuppressWarnings("unchecked")
        Feature<NoneFeatureConfiguration> heveaFeature =
                (Feature<NoneFeatureConfiguration>) BuiltInRegistries.FEATURE.get(
                        SiliconAgeMod.id(HEVEA_TREE));

        if (heveaFeature == null) {
            throw new IllegalStateException(
                    "Missing registered feature: " + SiliconAgeMod.id(HEVEA_TREE));
        }

        context.register(configuredKey(HEVEA_TREE),
                new ConfiguredFeature<>(heveaFeature, NoneFeatureConfiguration.INSTANCE));
    }

    // ---------------------------------------------------------------- placed features

    private static void bootstrapPlacedFeatures(
            BootstrapContext<PlacedFeature> context) {

        HolderGetter<ConfiguredFeature<?, ?>> configured =
                context.lookup(Registries.CONFIGURED_FEATURE);

        for (OreEntry ore : OreEntry.values()) {
            String path = orePath(ore);

            context.register(placedKey(path),
                    new PlacedFeature(
                            configured.getOrThrow(configuredKey(path)),
                            orePlacement(ore.veinsPerChunk(), ore.minY(), ore.maxY())));
        }

        context.register(placedKey(LIMESTONE),
                new PlacedFeature(
                        configured.getOrThrow(configuredKey(LIMESTONE)),
                        orePlacement(6, 32, 96)));

        context.register(placedKey(HEVEA_TREE),
                new PlacedFeature(
                        configured.getOrThrow(configuredKey(HEVEA_TREE)),
                        List.of(
                                PlacementUtils.countExtra(0, 0.1F, 1),
                                InSquarePlacement.spread(),
                                SurfaceWaterDepthFilter.forMaxDepth(0),
                                PlacementUtils.HEIGHTMAP_OCEAN_FLOOR,
                                BiomeFilter.biome()
                        )));
    }

    private static List<PlacementModifier> orePlacement(int count, int minY, int maxY) {
        return List.of(
                CountPlacement.of(count),
                InSquarePlacement.spread(),
                HeightRangePlacement.uniform(
                        VerticalAnchor.absolute(minY),
                        VerticalAnchor.absolute(maxY)),
                BiomeFilter.biome()
        );
    }

    // ---------------------------------------------------------------- biome modifiers

    private static void bootstrapBiomeModifiers(
            BootstrapContext<BiomeModifier> context) {

        HolderGetter<Biome> biomes = context.lookup(Registries.BIOME);
        HolderGetter<PlacedFeature> placed = context.lookup(Registries.PLACED_FEATURE);

        for (OreEntry ore : OreEntry.values()) {
            String path = orePath(ore);
            TagKey<Biome> biomeTag = ore.hasBiomeFilter()
                    ? biomeTagForOre(ore)
                    : BiomeTags.IS_OVERWORLD;

            registerAddFeatures(context, biomes, placed, path, biomeTag,
                    GenerationStep.Decoration.UNDERGROUND_ORES);
        }

        registerAddFeatures(context, biomes, placed, LIMESTONE,
                BiomeTags.IS_OVERWORLD,
                GenerationStep.Decoration.UNDERGROUND_ORES);

        registerAddFeatures(context, biomes, placed, HEVEA_TREE,
                HAS_HEVEA,
                GenerationStep.Decoration.VEGETAL_DECORATION);
    }

    private static void registerAddFeatures(
            BootstrapContext<BiomeModifier> context,
            HolderGetter<Biome> biomes,
            HolderGetter<PlacedFeature> placed,
            String path,
            TagKey<Biome> biomeTag,
            GenerationStep.Decoration step) {

        context.register(modifierKey("add_" + path),
                new BiomeModifiers.AddFeaturesBiomeModifier(
                        biomes.getOrThrow(biomeTag),
                        net.minecraft.core.HolderSet.direct(
                                placed.getOrThrow(placedKey(path))),
                        step));
    }
}
