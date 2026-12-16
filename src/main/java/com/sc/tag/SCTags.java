package com.sc.tag;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class SCTags {

    public static final TagKey<Item> WRENCHES = ItemTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "tools/wrench")
    );

    public static final TagKey<Item> ORES_COPPER = ItemTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "ores/copper")
    );

    public static final TagKey<Item> CRUSHED_ORES_COPPER = ItemTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "crushed_ores/copper")
    );

    public static final TagKey<Block> ORES_COPPER_BLOCK = BlockTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "ores/copper")
    );

    public static final TagKey<Block> RELOCATION_NOT_SUPPORTED = BlockTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "relocation_not_supported")
    );

    public static final TagKey<Block> CREATE_NON_MOVABLE = BlockTags.create(
            ResourceLocation.fromNamespaceAndPath("create", "non_movable")
    );

    private SCTags() {
    }
}
