package com.sc.registry;

import com.sc.SiliconAgeMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

public final class SCBookLinks {
    private static final ConcurrentHashMap<ResourceLocation, String> ENTRIES =
            new ConcurrentHashMap<>();

    private static final Set<ResourceLocation> TECHNICAL_EXEMPT =
            ConcurrentHashMap.newKeySet();

    private SCBookLinks() {
    }

    public static void bind(ResourceLocation id, String entryKey) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(entryKey, "entryKey");

        String normalizedKey = entryKey.strip();

        if (normalizedKey.isEmpty()) {
            throw new IllegalArgumentException(
                    "Handbook entry key must not be blank for " + id);
        }

        String previous = ENTRIES.putIfAbsent(id, normalizedKey);

        if (previous != null && !previous.equals(normalizedKey)) {
            throw new IllegalStateException(
                    "Conflicting handbook entries for " + id
                            + ": " + previous + " and " + normalizedKey);
        }
    }

    public static void bind(DeferredHolder<?, ?> holder, String entryKey) {
        Objects.requireNonNull(holder, "holder");
        bind(holder.getId(), entryKey);
    }

    public static void bind(DeferredBlock<?> holder, String entryKey) {
        Objects.requireNonNull(holder, "holder");
        bind(holder.getId(), entryKey);
    }

    public static void bind(DeferredItem<?> holder, String entryKey) {
        Objects.requireNonNull(holder, "holder");
        bind(holder.getId(), entryKey);
    }

    public static void bind(ItemLike content, String entryKey) {
        Objects.requireNonNull(content, "content");

        if (content instanceof DeferredHolder<?, ?> holder) {
            bind(holder.getId(), entryKey);
            return;
        }

        if (content instanceof Block block) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getResourceKey(block)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Cannot bind an unregistered block"))
                    .location();

            bind(id, entryKey);
            return;
        }

        Item item = content.asItem();

        ResourceLocation id = BuiltInRegistries.ITEM.getResourceKey(item)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Cannot bind an unregistered item"))
                .location();

        bind(id, entryKey);
    }

    public static void markTechnical(ResourceLocation id) {
        TECHNICAL_EXEMPT.add(Objects.requireNonNull(id, "id"));
    }

    /**
     * Returns the handbook entry key, or null when no binding exists.
     */
    public static String entryOf(ResourceLocation id) {
        return ENTRIES.get(Objects.requireNonNull(id, "id"));
    }

    public static java.util.Map<ResourceLocation, String> allBindings() {
        return java.util.Map.copyOf(ENTRIES);
    }

    public static boolean isTechnical(ResourceLocation id) {
        return TECHNICAL_EXEMPT.contains(Objects.requireNonNull(id, "id"));
    }

    /**
     * Checks registered content after block and item registration has completed.
     * Shared block and block-item identifiers appear only once.
     */
    public static List<ResourceLocation> findUnboundRegisteredContent() {
        Set<ResourceLocation> missing = new TreeSet<>();

        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (isUnbound(id)) {
                missing.add(id);
            }
        }

        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (isUnbound(id)) {
                missing.add(id);
            }
        }

        return List.copyOf(missing);
    }

    private static boolean isUnbound(ResourceLocation id) {
        return SiliconAgeMod.MODID.equals(id.getNamespace())
                && !TECHNICAL_EXEMPT.contains(id)
                && !ENTRIES.containsKey(id);
    }
}
