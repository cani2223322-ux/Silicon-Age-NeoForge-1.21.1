package com.sc.machine;

import com.sc.init.SCContent1;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.worldgen.OreEntry;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

/**
 * Catalogue of items that the Replicator may scan / reconstruct, together with the matter, EU
 * and time cost of building one copy.
 *
 * <p>NeoForge 1.21.1 port: items are identified purely by their registry key
 * ({@code "namespace:path"}), no metadata components are involved. Only "clean" stacks
 * (undamaged, no component patch) may be scanned, which blocks every known dupe vector that
 * would otherwise let a modified stack be reconstructed as a fresh one.</p>
 */
public final class ReplicatorCatalogSC {

    /** Lower bound of matter for any catalogue entry. */
    public static final int MIN_MATTER_MB = 20;

    /** EU per matter millibucket used for generated (ore / material / silicon) entries. */
    private static final long EU_PER_MB = 3_000L;

    /** High-value materials: platinum group + rare semiconductors dopants / refractories. */
    private static final Set<String> HIGH_TIER_MATERIALS =
            Set.of("PLATINUM", "HAFNIUM", "INDIUM", "NEODYMIUM", "TANTALUM");

    /** Mid-value materials: structural / electronic metals. */
    private static final Set<String> MID_TIER_MATERIALS = Set.of(
            "TITANIUM", "TUNGSTEN", "GERMANIUM", "GALLIUM",
            "ARSENIC", "ZIRCONIUM", "SILVER", "COBALT", "LITHIUM"
    );

    /** Materials that must never be replicated (waste products). */
    private static final Set<String> BLOCKED_MATERIALS = Set.of("SCRAP", "ASH");

    private static volatile Map<String, Cost> catalogCache;

    private ReplicatorCatalogSC() {
    }

    /** Cost of one replicated copy: matter (mB), energy (EU) and duration (ticks). */
    public record Cost(int matterMb, long eu, int ticks) {
        public Cost {
            if (matterMb < MIN_MATTER_MB) {
                throw new IllegalArgumentException(
                        "matterMb must be >= " + MIN_MATTER_MB + ", got " + matterMb);
            }
            if (eu < 0L) {
                throw new IllegalArgumentException("eu must be >= 0, got " + eu);
            }
            if (ticks < 1) {
                throw new IllegalArgumentException("ticks must be >= 1, got " + ticks);
            }
        }
    }

    // ------------------------------------------------------------------
    // Keys
    // ------------------------------------------------------------------

    /**
     * Registry key of the given stack as {@code "namespace:path"}, or {@code null} when the stack
     * is empty or is air.
     */
    public static @Nullable String keyOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }

        Item item = stack.getItem();
        if (item == Items.AIR) {
            return null;
        }

        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if (key == null) {
            return null;
        }

        String id = key.toString();
        return "minecraft:air".equals(id) ? null : id;
    }

    /** Builds a single, pristine stack from a registry key, or {@link ItemStack#EMPTY}. */
    public static ItemStack stackFromKey(@Nullable String key) {
        if (key == null || key.isEmpty()) {
            return ItemStack.EMPTY;
        }

        ResourceLocation rl = ResourceLocation.tryParse(key);
        if (rl == null) {
            return ItemStack.EMPTY;
        }

        Optional<Item> resolved = BuiltInRegistries.ITEM.getOptional(rl);
        if (resolved.isEmpty()) {
            return ItemStack.EMPTY;
        }

        Item item = resolved.get();
        if (item == Items.AIR) {
            return ItemStack.EMPTY;
        }

        return new ItemStack(item, 1);
    }

    // ------------------------------------------------------------------
    // Anti-dupe / scan rules
    // ------------------------------------------------------------------

    /**
     * A stack is "clean" when it is non-empty, undamaged and carries no component patch at all.
     * Anything else could hide duplicated components and is therefore rejected.
     */
    public static boolean isCleanStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.isDamaged()) {
            return false;
        }
        return stack.getComponentsPatch().isEmpty();
    }

    /** Whether the given stack can be scanned by the Replicator. */
    public static boolean canScan(ItemStack stack) {
        return isCleanStack(stack) && costOf(stack) != null;
    }

    /** Cost of the given stack, or {@code null} when it is dirty or not catalogued. */
    public static @Nullable Cost costOf(ItemStack stack) {
        if (!isCleanStack(stack)) {
            return null;
        }
        return costOfKey(keyOf(stack));
    }

    /** Cost of the given registry key, or {@code null} when it is not catalogued. */
    public static @Nullable Cost costOfKey(@Nullable String key) {
        if (key == null || key.isEmpty()) {
            return null;
        }
        return catalog().get(key);
    }

    /** Unmodifiable view of every catalogued entry. */
    public static Map<String, Cost> allEntries() {
        return catalog();
    }

    // ------------------------------------------------------------------
    // Lazy catalogue
    // ------------------------------------------------------------------

    private static Map<String, Cost> catalog() {
        Map<String, Cost> local = catalogCache;
        if (local == null) {
            synchronized (ReplicatorCatalogSC.class) {
                local = catalogCache;
                if (local == null) {
                    local = Collections.unmodifiableMap(buildCatalog());
                    catalogCache = local;
                }
            }
        }
        return local;
    }

    private static Map<String, Cost> buildCatalog() {
        Map<String, Cost> map = new LinkedHashMap<>(256);

        addVanillaEntries(map);

        try {
            addLimestone(map);
            addOreEntries(map);
            addMaterialEntries(map);
            addSiliconEntries(map);
        } catch (RuntimeException | LinkageError ignored) {
            // Custom content is not registered (yet); the vanilla part of the catalogue
            // remains usable instead of failing the whole machine.
        }

        return map;
    }

    // ---- 1. Vanilla ----

    private static void addVanillaEntries(Map<String, Cost> map) {
        put(map, Items.NETHER_STAR, 12000, 40_000_000L, 300);

        put(map, Items.DIAMOND, 1200, 4_000_000L, 100);
        put(map, Items.DIAMOND_ORE, 2200, 6_000_000L, 120);
        put(map, Items.DEEPSLATE_DIAMOND_ORE, 2200, 6_000_000L, 120);

        put(map, Items.EMERALD, 1600, 5_000_000L, 120);
        put(map, Items.EMERALD_ORE, 3000, 8_000_000L, 140);
        put(map, Items.DEEPSLATE_EMERALD_ORE, 3000, 8_000_000L, 140);

        put(map, Items.ENDER_PEARL, 400, 1_500_000L, 60);
        put(map, Items.BLAZE_ROD, 350, 1_200_000L, 60);
        put(map, Items.GHAST_TEAR, 800, 2_500_000L, 80);

        put(map, Items.GOLD_INGOT, 300, 1_000_000L, 50);
        put(map, Items.GOLD_ORE, 550, 1_600_000L, 60);
        put(map, Items.DEEPSLATE_GOLD_ORE, 550, 1_600_000L, 60);

        put(map, Items.IRON_INGOT, 120, 400_000L, 40);
        put(map, Items.IRON_ORE, 220, 700_000L, 50);
        put(map, Items.DEEPSLATE_IRON_ORE, 220, 700_000L, 50);

        put(map, Items.COPPER_INGOT, 100, 300_000L, 35);
        put(map, Items.COPPER_ORE, 180, 540_000L, 45);
        put(map, Items.DEEPSLATE_COPPER_ORE, 180, 540_000L, 45);

        put(map, Items.COAL, 60, 200_000L, 30);
        put(map, Items.CHARCOAL, 60, 200_000L, 30);
        put(map, Items.COAL_ORE, 110, 350_000L, 40);
        put(map, Items.DEEPSLATE_COAL_ORE, 110, 350_000L, 40);

        put(map, Items.REDSTONE, 80, 250_000L, 30);
        put(map, Items.REDSTONE_ORE, 320, 1_000_000L, 50);
        put(map, Items.DEEPSLATE_REDSTONE_ORE, 320, 1_000_000L, 50);

        put(map, Items.LAPIS_LAZULI, 120, 350_000L, 40);
        put(map, Items.LAPIS_ORE, 480, 1_400_000L, 60);
        put(map, Items.DEEPSLATE_LAPIS_ORE, 480, 1_400_000L, 60);

        put(map, Items.QUARTZ, 100, 300_000L, 35);
        put(map, Items.NETHER_QUARTZ_ORE, 200, 600_000L, 45);

        put(map, Items.GLOWSTONE_DUST, 120, 350_000L, 40);
        put(map, Items.GLOWSTONE, 480, 1_400_000L, 60);

        put(map, Items.SLIME_BALL, 150, 500_000L, 40);
        put(map, Items.GUNPOWDER, 100, 300_000L, 35);
        put(map, Items.BONE, 80, 250_000L, 30);
        put(map, Items.STRING, 60, 200_000L, 30);
        put(map, Items.LEATHER, 100, 300_000L, 35);
        put(map, Items.CLAY_BALL, 60, 200_000L, 30);
        put(map, Items.FLINT, 60, 200_000L, 30);

        put(map, Items.OBSIDIAN, 160, 500_000L, 50);

        put(map, Items.STONE, 30, 100_000L, 20);
        put(map, Items.COBBLESTONE, 25, 80_000L, 20);
        put(map, Items.SAND, 30, 100_000L, 20);
        put(map, Items.GRAVEL, 30, 100_000L, 20);
        put(map, Items.DIRT, 25, 80_000L, 20);
        put(map, Items.NETHERRACK, 30, 100_000L, 20);
        put(map, Items.SOUL_SAND, 60, 200_000L, 30);
        put(map, Items.END_STONE, 80, 250_000L, 35);
    }

    // ---- 2. Limestone + ores ----

    private static void addLimestone(Map<String, Cost> map) {
        putBlock(map, SCContent1.LIMESTONE, 50, 200_000L, 30);
    }

    private static void addOreEntries(Map<String, Cost> map) {
        for (Map.Entry<OreEntry, DeferredBlock<Block>> entry : SCContent1.STONE_ORES.entrySet()) {
            int mb = oreMatterMb(entry.getKey());
            putGenerated(map, entry.getValue(), mb);

            DeferredBlock<Block> deepslate = SCContent1.DEEPSLATE_ORES.get(entry.getKey());
            if (deepslate != null) {
                putGenerated(map, deepslate, mb);
            }
        }
    }

    /**
     * Rarity-based matter cost per ore. Resolved by enum name so the catalogue compiles
     * independently of which helper methods {@link OreEntry} exposes.
     */
    private static int oreMatterMb(@Nullable OreEntry ore) {
        if (ore == null) {
            return 600;
        }
        return switch (ore.name()) {
            case "CHALCOPYRITE", "CASSITERITE", "BAUXITE", "QUARTZITE", "MAGNESITE" -> 180;
            case "GALENA", "SPHALERITE", "ILMENITE", "SPODUMENE" -> 400;
            case "WOLFRAMITE", "ARGYRODITE", "BADDELEYITE" -> 900;
            case "TANTALITE", "SPERRYLITE", "MONAZITE" -> 2200;
            default -> 600;
        };
    }

    // ---- 3. Materials ----

    private static void addMaterialEntries(Map<String, Cost> map) {
        for (Map.Entry<Material, Map<MaterialItemKind, DeferredItem<Item>>> materialEntry
                : SCContent1.MATERIAL_ITEMS.entrySet()) {

            Material material = materialEntry.getKey();
            if (material == null || BLOCKED_MATERIALS.contains(material.name())) {
                continue;
            }

            int baseMb = materialBaseMatterMb(material);

            for (Map.Entry<MaterialItemKind, DeferredItem<Item>> itemEntry
                    : materialEntry.getValue().entrySet()) {

                MaterialItemKind kind = itemEntry.getKey();
                if (kind == null) {
                    continue;
                }

                putGenerated(map, itemEntry.getValue(), materialItemMatterMb(baseMb, kind));
            }
        }
    }

    private static int materialBaseMatterMb(Material material) {
        String name = material.name();
        if (HIGH_TIER_MATERIALS.contains(name)) {
            return 1200;
        }
        if (MID_TIER_MATERIALS.contains(name)) {
            return 500;
        }
        return 160;
    }

    private static int materialItemMatterMb(int baseMb, MaterialItemKind kind) {
        return switch (kind) {
            case INGOT, DUST -> baseMb;
            case CRUSHED_ORE, PURIFIED_CRUSHED_ORE -> baseMb * 3 / 4;
            case DUST_TINY -> Math.max(30, baseMb / 8);
            default -> baseMb;
        };
    }

    // ---- 4. Silicon chain ----

    private static void addSiliconEntries(Map<String, Cost> map) {
        for (Map.Entry<SiliconMaterial, DeferredItem<Item>> entry
                : SCContent1.SILICON_ITEMS.entrySet()) {

            Integer mb = siliconMatterMb(entry.getKey());
            if (mb == null) {
                continue;
            }
            putGenerated(map, entry.getValue(), mb);
        }
    }

    /** Raw silicon-chain costs, resolved by enum name for the same reason as the ores. */
    private static @Nullable Integer siliconMatterMb(@Nullable SiliconMaterial silicon) {
        if (silicon == null) {
            return null;
        }
        return switch (silicon.name()) {
            case "SILICA_SAND" -> 80;
            case "COKE" -> 80;
            case "METALLURGICAL_SI" -> 200;
            case "ELECTRONIC_GRADE_SI" -> 600;
            case "SI_INGOT" -> 2400;
            case "GAAS_INGOT" -> 3200;
            case "SI_WAFER" -> 400;
            case "GAAS_WAFER" -> 600;
            default -> null;
        };
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private static void put(
            Map<String, Cost> map,
            @Nullable Item item,
            int matterMb,
            long eu,
            int ticks
    ) {
        if (item == null || item == Items.AIR) {
            return;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if (key == null) {
            return;
        }
        int mb = Math.max(MIN_MATTER_MB, matterMb);
        map.putIfAbsent(key.toString(), new Cost(mb, eu, ticks));
    }

    /** Generated entry: EU and duration are derived from the matter cost. */
    private static void putGenerated(
            Map<String, Cost> map,
            @Nullable Item item,
            int matterMb
    ) {
        if (item == null || item == Items.AIR) {
            return;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if (key == null) {
            return;
        }
        int mb = Math.max(MIN_MATTER_MB, matterMb);
        map.putIfAbsent(
                key.toString(),
                new Cost(mb, mb * EU_PER_MB, Math.clamp(mb / 15, 40, 140))
        );
    }

    private static void putBlock(
            Map<String, Cost> map,
            @Nullable DeferredBlock<? extends Block> block,
            int matterMb,
            long eu,
            int ticks
    ) {
        if (block == null) {
            return;
        }
        try {
            put(map, block.get().asItem(), matterMb, eu, ticks);
        } catch (RuntimeException | LinkageError ignored) {
            // Holder not bound yet - skip this entry only.
        }
    }

    private static void putGenerated(
            Map<String, Cost> map,
            @Nullable DeferredBlock<? extends Block> block,
            int matterMb
    ) {
        if (block == null) {
            return;
        }
        try {
            putGenerated(map, block.get().asItem(), matterMb);
        } catch (RuntimeException | LinkageError ignored) {
            // Holder not bound yet - skip this entry only.
        }
    }

    private static void putGenerated(
            Map<String, Cost> map,
            @Nullable DeferredItem<? extends Item> holder,
            int matterMb
    ) {
        if (holder == null) {
            return;
        }
        try {
            putGenerated(map, holder.get(), matterMb);
        } catch (RuntimeException | LinkageError ignored) {
            // Holder not bound yet - skip this entry only.
        }
    }
}
