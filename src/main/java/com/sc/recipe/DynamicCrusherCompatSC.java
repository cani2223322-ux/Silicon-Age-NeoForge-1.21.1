package com.sc.recipe;

import com.sc.SiliconAgeMod;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 1.7.10 registerForeignOres() equivalent for NeoForge 1.21.1 common tags ("c:"):
 * Resolves crusher recipes dynamically for third-party mod ores, raw materials, ingots, and gems
 * when no explicit JSON CrusherRecipe matched.
 */
public final class DynamicCrusherCompatSC {

    private static final String COMMON_NS = "c";
    private static final Map<Item, Optional<RecipeHolder<CrusherRecipe>>> CACHE =
            new ConcurrentHashMap<>();

    private record RecipeIndex(
            List<RecipeHolder<CrusherRecipe>> staticCrusher,
            List<RecipeHolder<MachineRecipe>> machineCrusher,
            Map<com.sc.machine.MachineType, List<RecipeHolder<MachineRecipe>>> machinesByType
    ) {}

    private static final Object INDEX_LOCK = new Object();
    private static final java.util.WeakHashMap<net.minecraft.world.item.crafting.RecipeManager, RecipeIndex>
            INDEX_BY_MANAGER = new java.util.WeakHashMap<>();

    private DynamicCrusherCompatSC() {
    }

    public static void clearCache() {
        synchronized (INDEX_LOCK) {
            CACHE.clear();
            INDEX_BY_MANAGER.clear();
        }
    }

    private static RecipeIndex indexFor(Level level) {
        var rm = level.getRecipeManager();
        synchronized (INDEX_LOCK) {
            RecipeIndex existing = INDEX_BY_MANAGER.get(rm);
            if (existing != null) return existing;
            List<RecipeHolder<CrusherRecipe>> staticCrusher = List.copyOf(rm.getAllRecipesFor(CrusherRecipe.TYPE_INSTANCE));
            var byType = new java.util.EnumMap<com.sc.machine.MachineType, java.util.List<RecipeHolder<MachineRecipe>>>(
                    com.sc.machine.MachineType.class);
            var crusherMach = new java.util.ArrayList<RecipeHolder<MachineRecipe>>();
            for (var holder : rm.getAllRecipesFor(MachineRecipe.TYPE_INSTANCE)) {
                MachineRecipe mr = holder.value();
                byType.computeIfAbsent(mr.machineType(), k -> new java.util.ArrayList<>()).add(holder);
                if (mr.machineType() == com.sc.machine.MachineType.CRUSHER
                        && mr.itemInputs().size() == 1
                        && !mr.itemOutputs().isEmpty()
                        && mr.fluidInputA().isEmpty()
                        && mr.fluidInputB().isEmpty()) {
                    crusherMach.add(holder);
                }
            }
            var frozen = new java.util.EnumMap<com.sc.machine.MachineType, List<RecipeHolder<MachineRecipe>>>(
                    com.sc.machine.MachineType.class);
            for (var e : byType.entrySet()) {
                frozen.put(e.getKey(), List.copyOf(e.getValue()));
            }
            RecipeIndex built = new RecipeIndex(staticCrusher, List.copyOf(crusherMach), frozen);
            INDEX_BY_MANAGER.put(rm, built);
            return built;
        }
    }

    public static List<RecipeHolder<MachineRecipe>> getMachineRecipes(Level level, com.sc.machine.MachineType type) {
        return indexFor(level).machinesByType().getOrDefault(type, List.of());
    }

    @Nullable
    public static RecipeHolder<MachineRecipe> findMachineRecipe(
            Level level,
            com.sc.machine.MachineType type,
            MachineRecipe.MachineInput input
    ) {
        RecipeHolder<MachineRecipe> best = null;
        for (var holder : getMachineRecipes(level, type)) {
            MachineRecipe r = holder.value();
            if (r.matches(input, level) && (best == null || r.specificity() > best.value().specificity())) {
                best = holder;
            }
        }
        return best;
    }

    @Nullable
    public static RecipeHolder<CrusherRecipe> findRecipe(Level level, ItemStack input) {
        if (input == null || input.isEmpty()) {
            return null;
        }
        RecipeIndex idx = indexFor(level);
        // 1. Pick the most specific static CrusherRecipe (explicit item recipes beat broad tag recipes like c:ores/quartz).
        SingleRecipeInput single = new SingleRecipeInput(input);
        RecipeHolder<CrusherRecipe> bestStatic = null;
        int bestSpec = Integer.MAX_VALUE;
        for (var holder : idx.staticCrusher()) {
            CrusherRecipe r = holder.value();
            if (!r.matches(single, level)) continue;
            int spec = crusherSpecificity(r);
            if (bestStatic == null || spec < bestSpec
                    || (spec == bestSpec && holder.id().toString().compareTo(bestStatic.id().toString()) < 0)) {
                bestStatic = holder;
                bestSpec = spec;
            }
        }
        if (bestStatic != null) {
            return bestStatic;
        }

        // 2. Also honour siliconage:machine_processing recipes targeting machine="crusher" (e.g. phase10 combat scrap).
        RecipeHolder<MachineRecipe> bestMachine = null;
        for (var holder : idx.machineCrusher()) {
            MachineRecipe mr = holder.value();
            if (!mr.itemInputs().get(0).test(input, mr.consumesToolsWhole())) continue;
            if (bestMachine == null || mr.specificity() > bestMachine.value().specificity()) {
                bestMachine = holder;
            }
        }
        if (bestMachine != null) {
            MachineRecipe mr = bestMachine.value();
            var req = mr.itemInputs().get(0);
            ItemStack sec = mr.byproducts().isEmpty() ? ItemStack.EMPTY : mr.byproducts().get(0).stack().copy();
            float secChance = mr.byproducts().isEmpty() ? 0.0F : mr.byproducts().get(0).chance();
            return new RecipeHolder<>(
                    bestMachine.id(),
                    new CrusherRecipe(
                            req.ingredient(),
                            req.count(),
                            mr.itemOutputs().get(0).copy(),
                            sec,
                            secChance,
                            mr.ticks(),
                            com.sc.machine.MachineType.CRUSHER.euPerTick()
                    )
            );
        }

        // 3. Finally fall back to dynamic common-tag compat for third-party mod ores/ingots/gems.
        return resolveDynamic(input.getItem()).orElse(null);
    }

    private static int crusherSpecificity(CrusherRecipe r) {
        Ingredient ing = r.ingredient();
        boolean hasTag = !ing.isCustom()
                && java.util.Arrays.stream(ing.getValues()).anyMatch(v -> v instanceof Ingredient.TagValue);
        int items = ing.getItems().length;
        return (hasTag ? 1000 : 0) + (items == 0 ? 500 : items);
    }

    private static Optional<RecipeHolder<CrusherRecipe>> resolveDynamic(Item item) {
        return CACHE.computeIfAbsent(item, DynamicCrusherCompatSC::buildDynamic);
    }

    private static Optional<RecipeHolder<CrusherRecipe>> buildDynamic(Item item) {
        // Silicon Age's own ores/items define explicit JSON crushing recipes; never synthesize
        // third-party crusher fallbacks for them (e.g. halite_ore via c:ores/salt -> mekanism:salt).
        if (SiliconAgeMod.MODID.equals(BuiltInRegistries.ITEM.getKey(item).getNamespace())) {
            return Optional.empty();
        }

        String oreMat = firstSubtag(item, "ores/");
        if (oreMat != null) {
            Item out = pickOutput("crushed_ores/" + oreMat, "dusts/" + oreMat);
            if (out != null && out != item) {
                return Optional.of(makeHolder(
                        "dynamic_crushing/ore_" + sanitize(oreMat),
                        item, new ItemStack(out, 2), ItemStack.EMPTY, 0.0F, 120, 8
                ));
            }
        }

        String rawMat = firstSubtag(item, "raw_materials/");
        if (rawMat != null) {
            Item crushed = pickFromTag("crushed_ores/" + rawMat);
            if (crushed != null && crushed != item) {
                return Optional.of(makeHolder(
                        "dynamic_crushing/raw_" + sanitize(rawMat),
                        item, new ItemStack(crushed, 2), ItemStack.EMPTY, 0.0F, 120, 8
                ));
            }
            Item dust = pickFromTag("dusts/" + rawMat);
            if (dust != null && dust != item) {
                return Optional.of(makeHolder(
                        "dynamic_crushing/raw_" + sanitize(rawMat),
                        item, new ItemStack(dust, 1), new ItemStack(dust, 1), 0.33F, 120, 8
                ));
            }
        }

        String ingotMat = firstSubtag(item, "ingots/");
        if (ingotMat != null) {
            Item dust = pickFromTag("dusts/" + ingotMat);
            if (dust != null && dust != item) {
                return Optional.of(makeHolder(
                        "dynamic_crushing/ingot_" + sanitize(ingotMat),
                        item, new ItemStack(dust, 1), ItemStack.EMPTY, 0.0F, 100, 8
                ));
            }
        }

        String gemMat = firstSubtag(item, "gems/");
        if (gemMat != null) {
            Item dust = pickFromTag("dusts/" + gemMat);
            if (dust != null && dust != item) {
                return Optional.of(makeHolder(
                        "dynamic_crushing/gem_" + sanitize(gemMat),
                        item, new ItemStack(dust, 1), ItemStack.EMPTY, 0.0F, 120, 8
                ));
            }
        }

        return Optional.empty();
    }

    @Nullable
    private static String firstSubtag(Item item, String prefix) {
        return item.builtInRegistryHolder()
                .tags()
                .map(TagKey::location)
                .filter(loc -> COMMON_NS.equals(loc.getNamespace())
                        && loc.getPath().startsWith(prefix)
                        && loc.getPath().length() > prefix.length())
                .map(loc -> loc.getPath().substring(prefix.length()))
                .filter(sub -> !sub.contains("/") && !sub.equals("in_ground"))
                .findFirst()
                .orElse(null);
    }

    @Nullable
    private static Item pickOutput(String primaryTagPath, String fallbackTagPath) {
        Item first = pickFromTag(primaryTagPath);
        return first != null ? first : pickFromTag(fallbackTagPath);
    }

    @Nullable
    private static Item pickFromTag(String cTagPath) {
        TagKey<Item> tag = TagKey.create(
                Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath(COMMON_NS, cTagPath)
        );
        Optional<HolderSet.Named<Item>> set = BuiltInRegistries.ITEM.getTag(tag);
        if (set.isEmpty()) {
            return null;
        }
        Item fallback = null;
        for (Holder<Item> h : set.get()) {
            Item candidate = h.value();
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(candidate);
            if (SiliconAgeMod.MODID.equals(key.getNamespace())) {
                return candidate;
            }
            if (fallback == null) {
                fallback = candidate;
            }
        }
        return fallback;
    }

    private static RecipeHolder<CrusherRecipe> makeHolder(
            String path,
            Item input,
            ItemStack primary,
            ItemStack secondary,
            float chance,
            int ticks,
            int euPerTick
    ) {
        return new RecipeHolder<>(
                SiliconAgeMod.id(path),
                new CrusherRecipe(
                        Ingredient.of(input),
                        1,
                        primary,
                        secondary,
                        chance,
                        ticks,
                        euPerTick
                )
        );
    }

    private static String sanitize(String s) {
        return s.replaceAll("[^a-z0-9_.-]", "_");
    }
}
