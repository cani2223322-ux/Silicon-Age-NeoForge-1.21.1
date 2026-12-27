package com.sc.manual;

import com.sc.SiliconAgeMod;
import com.sc.recipe.MachineRecipe;
import com.sc.registry.SCBookLinks;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class BookRegistrySC {
    private static @Nullable Map<String, BookArticle> articles;

    private BookRegistrySC() {}

    public enum BookChapter {
        INTRO, PATH, ORES, SILICON, MACHINES, GENERATORS, BRIDGE,
        ENERGY, ARMOR, FIELD, SAFETY, MATERIALS, REFERENCE, RECIPES, WORLD;

        public String titleKey() {
            return "sc.book.ch." + name().toLowerCase(Locale.ROOT);
        }

        public String descKey() {
            return titleKey() + ".desc";
        }
    }

    public record BookArticle(
            String key,
            BookChapter chapter,
            Component title,
            Component summary,
            List<ResourceLocation> contentIds,
            @Nullable ResourceLocation diagramTexture
    ) {
        public BookArticle {
            contentIds = List.copyOf(contentIds);
        }
    }

    public static synchronized void invalidate() {
        articles = null;
    }

    public static synchronized void ensureBuilt() {
        if (articles != null) return;

        Map<String, List<ResourceLocation>> groups = new TreeMap<>();
        SCBookLinks.allBindings().forEach((id, key) ->
                groups.computeIfAbsent(key, k -> new ArrayList<>()).add(id));

        EnumSet<BookChapter> covered = EnumSet.noneOf(BookChapter.class);
        for (String key : groups.keySet()) {
            covered.add(chapterOf(key));
        }
        for (BookChapter chapter : BookChapter.values()) {
            if (!covered.contains(chapter)) {
                groups.computeIfAbsent(chapter.name().toLowerCase(Locale.ROOT) + ".overview",
                        k -> new ArrayList<>());
            }
        }

        Map<String, BookArticle> built = new TreeMap<>();
        groups.forEach((key, ids) -> {
            ids.sort(ResourceLocation::compareTo);
            BookChapter chapter = chapterOf(key);
            Component title = ids.stream()
                    .flatMap(id -> namesOf(id).stream())
                    .findFirst()
                    .orElseGet(() -> Component.translatable(chapter.titleKey()));
            Component summary = Component.translatable(chapter.titleKey())
                    .append(Component.literal(" (" + ids.size() + ")\n"))
                    .append(Component.translatable(chapter.descKey()));
            built.put(key, new BookArticle(key, chapter, title, summary,
                    ids, diagramOf(chapter, key)));
        });
        articles = Collections.unmodifiableMap(built);
    }

    private static BookChapter chapterOf(String key) {
        if (key.startsWith("recipes.")) return BookChapter.RECIPES;
        if (key.startsWith("world.ore") || key.equals("substrate.ores")) return BookChapter.ORES;
        if (key.startsWith("world.hevea") || key.startsWith("world.limestone")) return BookChapter.MATERIALS;

        int dot = key.indexOf('.');
        if (dot < 0) return BookChapter.REFERENCE;
        return switch (key.substring(0, dot)) {
            case "intro" -> BookChapter.INTRO;
            case "path" -> BookChapter.PATH;
            case "ores" -> BookChapter.ORES;
            case "silicon" -> BookChapter.SILICON;
            case "machine", "machines", "factory", "quarry", "farm", "replicator" -> BookChapter.MACHINES;
            case "generator", "generators", "reactor" -> BookChapter.GENERATORS;
            case "bridge" -> BookChapter.BRIDGE;
            case "energy", "cable", "wireless", "pipe", "tube", "tank", "conduit", "logistics" -> BookChapter.ENERGY;
            case "equipment", "armor", "tools" -> BookChapter.ARMOR;
            case "field" -> BookChapter.FIELD;
            case "radiation", "safety" -> BookChapter.SAFETY;
            case "material", "materials", "component", "fluid" -> BookChapter.MATERIALS;
            case "substrate", "embassy", "world" -> BookChapter.WORLD;
            default -> BookChapter.REFERENCE;
        };
    }

    private static @Nullable ResourceLocation diagramOf(BookChapter chapter, String key) {
        String file = switch (chapter) {
            case SILICON -> "silicon";
            case GENERATORS -> key.contains("tokamak") ? "tokamakxv"
                    : key.contains("singular") ? "singular_build" : null;
            case BRIDGE -> key.contains("space") ? "bridge_space" : "bridge_ground";
            case ENERGY -> "energy";
            case ARMOR -> key.contains("singular") ? "singular_station" : null;
            case SAFETY -> "radiation";
            default -> null;
        };
        return file == null ? null : SiliconAgeMod.id("textures/gui/book/" + file + ".png");
    }

    private static List<Component> namesOf(ResourceLocation id) {
        List<Component> names = new ArrayList<>(2);
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item != null && item != Items.AIR) names.add(item.getDescription());
        Block block = BuiltInRegistries.BLOCK.get(id);
        if (block != null && block != Blocks.AIR) names.add(block.getName());
        return names;
    }

    public static synchronized Map<String, BookArticle> allArticles() {
        ensureBuilt();
        return articles;
    }

    public static List<BookArticle> articlesIn(BookChapter chapter) {
        return allArticles().values().stream()
                .filter(article -> article.chapter() == chapter)
                .toList();
    }

    public static @Nullable BookArticle articleByKey(String key) {
        return key == null ? null : allArticles().get(key);
    }

    public static @Nullable BookArticle articleFor(ResourceLocation id) {
        return id == null ? null : articleByKey(SCBookLinks.entryOf(id));
    }

    public static @Nullable BookArticle articleFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        return articleFor(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static List<BookArticle> search(String query) {
        String needle = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        return allArticles().values().stream()
                .filter(a -> needle.isEmpty()
                        || a.key().toLowerCase(Locale.ROOT).contains(needle)
                        || a.title().getString().toLowerCase(Locale.ROOT).contains(needle)
                        || a.contentIds().stream()
                                .flatMap(id -> namesOf(id).stream())
                                .anyMatch(name -> name.getString().toLowerCase(Locale.ROOT).contains(needle)))
                .toList();
    }

    public static List<RecipeHolder<?>> recipesFor(
            RecipeManager manager, HolderLookup.Provider registries, ItemStack target) {
        if (target == null || target.isEmpty()) return List.of();

        List<RecipeHolder<?>> matches = new ArrayList<>();
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            Recipe<?> recipe = holder.value();
            boolean hit = matchesStack(recipe.getResultItem(registries), target)
                    || recipe.getIngredients().stream().anyMatch(i -> i.test(target));
            if (!hit && recipe instanceof MachineRecipe mr) {
                hit = mr.itemOutputs().stream().anyMatch(s -> matchesStack(s, target))
                        || mr.byproducts().stream().anyMatch(o -> matchesStack(o.stack(), target))
                        || mr.itemInputs().stream().anyMatch(i -> i.ingredient().test(target));
            }
            if (!hit && recipe instanceof com.sc.recipe.CrusherRecipe cr) {
                hit = matchesStack(cr.secondaryOutput(), target);
            }
            if (hit) matches.add(holder);
        }
        matches.sort((a, b) -> a.id().compareTo(b.id()));
        return List.copyOf(matches);
    }

    private static boolean matchesStack(ItemStack stack, ItemStack target) {
        return stack != null && !stack.isEmpty() && ItemStack.isSameItem(stack, target);
    }
}
