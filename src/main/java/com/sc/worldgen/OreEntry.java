package com.sc.worldgen;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.biome.Biome;

/**
 * The 16 ore types ported from the legacy {@code com.sc.util.OreEntry}, rebalanced for the
 * Overworld 1.21.1 height range (Y = -64..320, deepslate below Y = 0).
 *
 * Order is fixed (ordinal order matches the legacy enum, QUARTZITE..SPODUMENE).
 * Biome filters are expressed as NeoForge 1.21.1 biome tags in the {@code c} namespace,
 * e.g. {@code c:is_hill}; an empty list means "any Overworld biome".
 */
public enum OreEntry {

    QUARTZITE("quartzite", -16, 68, 10, 6, HarvestTool.IRON, "quartz"),
    CHALCOPYRITE("chalcopyrite", -16, 80, 10, 7, HarvestTool.STONE, "copper"),
    CASSITERITE("cassiterite", -16, 80, 10, 7, HarvestTool.STONE, "tin"),
    GALENA("galena", -32, 52, 10, 6, HarvestTool.IRON, "lead"),
    SPHALERITE("sphalerite", -32, 52, 10, 6, HarvestTool.IRON, "zinc"),
    BAUXITE("bauxite", 10, 75, 10, 6, HarvestTool.STONE, "aluminium",
            "is_jungle", "is_savanna", "is_plains"),
    ILMENITE("ilmenite", -48, 36, 7, 5, HarvestTool.IRON, "titanium",
            "is_hill", "is_mountain"),
    WOLFRAMITE("wolframite", -56, 24, 6, 4, HarvestTool.IRON, "tungsten",
            "is_hill", "is_mountain"),
    ARGYRODITE("argyrodite", -56, 20, 6, 4, HarvestTool.DIAMOND, "germanium",
            "is_badlands", "is_hill"),
    TANTALITE("tantalite", -60, 16, 5, 4, HarvestTool.DIAMOND, "tantalum",
            "is_hill", "is_mountain"),
    BADDELEYITE("baddeleyite", -60, 16, 5, 4, HarvestTool.DIAMOND, "zirconium",
            "is_hill", "is_mountain"),
    SPERRYLITE("sperrylite", -60, 12, 5, 3, HarvestTool.DIAMOND, "platinum",
            "is_badlands", "is_hill"),
    MONAZITE("monazite", -40, 32, 7, 5, HarvestTool.IRON, "neodymium",
            "is_beach", "is_river"),
    HALITE("halite", -16, 56, 10, 6, HarvestTool.IRON, "salt",
            "is_desert", "is_badlands"),
    MAGNESITE("magnesite", 0, 72, 10, 6, HarvestTool.IRON, "magnesium",
            "is_hill", "is_mountain"),
    SPODUMENE("spodumene", 8, 88, 6, 5, HarvestTool.DIAMOND, "lithium",
            "is_hill", "is_mountain");

    /** Vanilla pickaxe harvest tiers (NeoForge: {@code mineable/pickaxe} + tier tag on the block). */
    public enum HarvestTool {
        STONE(1), IRON(2), DIAMOND(3);

        public final int level;

        HarvestTool(int level) {
            this.level = level;
        }
    }

    /** Overworld deepslate starts here: every ore placed at Y < 0 gets its deepslate variant. */
    public static final int DEEPSLATE_BELOW_Y = 0;

    private static final String COMMON_NAMESPACE = "c";
    private static final String BIOME_TAG_PREFIX = "is_";
    private static final String COMMON_ORE_TAG_PREFIX = "ores/";

    private final String oreName;
    private final int minY;
    private final int maxY;
    private final int veinSize;
    private final int veinsPerChunk;
    private final HarvestTool tool;
    /** Sub-name used for the {@code c:ores/<subpath>} common tag (e.g. "copper", "quartz"). */
    private final String commonOre;
    private final List<TagKey<Biome>> biomeFilters;

    OreEntry(String oreName, int minY, int maxY, int veinSize, int veinsPerChunk,
             HarvestTool tool, String commonOre, String... biomeTagIds) {
        this.oreName = oreName;
        this.minY = minY;
        this.maxY = maxY;
        this.veinSize = veinSize;
        this.veinsPerChunk = veinsPerChunk;
        this.tool = tool;
        this.commonOre = commonOre;

        if (biomeTagIds.length == 0) {
            this.biomeFilters = List.of();
        } else {
            List<TagKey<Biome>> tags = new ArrayList<>(biomeTagIds.length);
            for (String raw : biomeTagIds) {
                String id = raw.startsWith(BIOME_TAG_PREFIX) ? raw : BIOME_TAG_PREFIX + raw;
                tags.add(TagKey.create(Registries.BIOME,
                        ResourceLocation.fromNamespaceAndPath(COMMON_NAMESPACE, id)));
            }
            this.biomeFilters = List.copyOf(tags);
        }
    }

    // ---------------------------------------------------------------- ids / textures

    public String oreName() {
        return oreName;
    }

    /** Registry id of the stone-variant block, e.g. {@code sc:quartzite_ore}. */
    public String stoneBlockId() {
        return oreName + "_ore";
    }

    /** Registry id of the deepslate-variant block, e.g. {@code sc:deepslate_quartzite_ore}. */
    public String deepslateBlockId() {
        return "deepslate_" + oreName + "_ore";
    }

    /** Model/texture base path, e.g. {@code block/ore_quartzite}. */
    public String textureName() {
        return "block/ore_" + oreName;
    }

    /** Emissive overlay path, e.g. {@code block/ore_quartzite_glow}. */
    public String glowTextureName() {
        return "block/ore_" + oreName + "_glow";
    }

    // ---------------------------------------------------------------- worldgen

    public int minY() {
        return minY;
    }

    public int maxY() {
        return maxY;
    }

    public int veinSize() {
        return veinSize;
    }

    public int veinsPerChunk() {
        return veinsPerChunk;
    }

    public HarvestTool tool() {
        return tool;
    }

    /** True when the given Y requires the deepslate variant (Overworld deepslate band: Y < 0). */
    public static boolean isDeepslate(int y) {
        return y < DEEPSLATE_BELOW_Y;
    }

    // ---------------------------------------------------------------- tags

    /**
     * Subpath of the common ore tag in the {@code c} namespace, e.g. {@code "ores/quartz"}
     * for {@code c:ores/quartz}.
     */
    public String commonOreTagSubpath() {
        return COMMON_ORE_TAG_PREFIX + commonOre;
    }

    /** Convenience: the {@code c:ores/<ore>} item tag for this ore. */
    public TagKey<Item> commonOreItemTag() {
        return TagKey.create(Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath(COMMON_NAMESPACE, commonOreTagSubpath()));
    }

    /**
     * Biome tags this ore is restricted to ({@code c:is_hill}, {@code c:is_mountain}, ...).
     * An empty list means the ore may generate in any Overworld biome.
     */
    public List<TagKey<Biome>> biomeFilters() {
        return biomeFilters;
    }

    public boolean hasBiomeFilter() {
        return !biomeFilters.isEmpty();
    }
}
