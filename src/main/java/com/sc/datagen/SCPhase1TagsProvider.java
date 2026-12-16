package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.SCContent1;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.worldgen.OreEntry;
import com.sc.worldgen.SCWorldGenBootstrap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.BiomeTagsProvider;
import net.minecraft.data.tags.FluidTagsProvider;
import net.minecraft.data.tags.IntrinsicHolderTagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public final class SCPhase1TagsProvider {

    private SCPhase1TagsProvider() {
    }

    public static final class SCBiomeTags extends BiomeTagsProvider {

        public SCBiomeTags(
                PackOutput output,
                CompletableFuture<HolderLookup.Provider> lookup,
                ExistingFileHelper existingFileHelper
        ) {
            super(output, lookup, SiliconAgeMod.MODID, existingFileHelper);
        }

        @Override
        protected void addTags(HolderLookup.Provider provider) {
            for (OreEntry ore : OreEntry.values()) {
                if (ore.hasBiomeFilter()) {
                    var appender = tag(SCWorldGenBootstrap.biomeTagForOre(ore));
                    for (TagKey<Biome> filter : ore.biomeFilters()) {
                        appender.addOptionalTag(filter.location());
                    }
                }
            }
            tag(SCWorldGenBootstrap.HAS_HEVEA)
                    .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "is_jungle"))
                    .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "is_swamp"))
                    .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "is_forest"))
                    .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "is_plains"));
        }
    }

    public static final class SCFluidTags extends FluidTagsProvider {

        public SCFluidTags(
                PackOutput output,
                CompletableFuture<HolderLookup.Provider> lookup,
                ExistingFileHelper existingFileHelper
        ) {
            super(output, lookup, SiliconAgeMod.MODID, existingFileHelper);
        }

        @Override
        protected void addTags(HolderLookup.Provider provider) {
            TagKey<Fluid> gaseous = FluidTags.create(ResourceLocation.fromNamespaceAndPath("c", "gaseous"));
            for (SCFluidId id : SCFluidId.values()) {
                Fluid src = SCFluids.source(id).get();
                Fluid flow = SCFluids.flowing(id).get();
                tag(id.commonTag()).add(src, flow);
                if (id.isGaseous()) {
                    tag(gaseous).add(src, flow);
                }
            }
        }
    }

    public static void addBlockTags(
            Function<TagKey<Block>, IntrinsicHolderTagsProvider.IntrinsicTagAppender<Block>> tag
    ) {
        var pickaxe = tag.apply(BlockTags.MINEABLE_WITH_PICKAXE);
        var stoneTool = tag.apply(BlockTags.NEEDS_STONE_TOOL);
        var ironTool = tag.apply(BlockTags.NEEDS_IRON_TOOL);
        var diamondTool = tag.apply(BlockTags.NEEDS_DIAMOND_TOOL);
        var allOres = tag.apply(Tags.Blocks.ORES);

        for (OreEntry ore : OreEntry.values()) {
            Block s = SCContent1.STONE_ORES.get(ore).get();
            Block d = SCContent1.DEEPSLATE_ORES.get(ore).get();
            pickaxe.add(s, d);
            allOres.add(s, d);
            tag.apply(BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", ore.commonOreTagSubpath())))
                    .add(s, d);
            switch (ore.tool()) {
                case STONE -> stoneTool.add(s, d);
                case IRON -> ironTool.add(s, d);
                case DIAMOND -> diamondTool.add(s, d);
            }
        }

        Block limestone = SCContent1.LIMESTONE.get();
        Block leadBlock = SCContent1.LEAD_BLOCK.get();
        Block leadGlass = SCContent1.LEAD_GLASS.get();
        pickaxe.add(limestone, leadBlock, leadGlass);
        stoneTool.add(limestone, leadBlock);

        var beacon = tag.apply(BlockTags.BEACON_BASE_BLOCKS);
        var storageBlocks = tag.apply(Tags.Blocks.STORAGE_BLOCKS);
        beacon.add(leadBlock);
        storageBlocks.add(leadBlock);
        tag.apply(BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/lead")))
                .add(leadBlock);

        for (Material m : Material.values()) {
            if (!m.hasMetalBlock()) {
                continue;
            }
            Block mb = SCContent1.METAL_BLOCKS.get(m).get();
            pickaxe.add(mb);
            beacon.add(mb);
            storageBlocks.add(mb);
            if (m.isHardMetal()) {
                ironTool.add(mb);
            } else {
                stoneTool.add(mb);
            }
            tag.apply(BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/" + m.stem())))
                    .add(mb);
            if (m == Material.ALUMINIUM) {
                tag.apply(BlockTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/aluminum")))
                        .add(mb);
            }
        }

        Block hLog = SCContent1.HEVEA_LOG.get();
        Block hCut = SCContent1.HEVEA_CUT.get();
        Block hLeaves = SCContent1.HEVEA_LEAVES.get();
        Block hSapling = SCContent1.HEVEA_SAPLING.get();

        tag.apply(BlockTags.MINEABLE_WITH_AXE).add(hLog, hCut);
        tag.apply(BlockTags.LOGS_THAT_BURN).add(hLog, hCut);
        tag.apply(BlockTags.MINEABLE_WITH_HOE).add(hLeaves);
        tag.apply(BlockTags.LEAVES).add(hLeaves);
        tag.apply(BlockTags.SAPLINGS).add(hSapling);
    }

    public static void addItemTags(
            Function<TagKey<Item>, IntrinsicHolderTagsProvider.IntrinsicTagAppender<Item>> tag
    ) {
        for (OreEntry ore : OreEntry.values()) {
            tag.apply(ore.commonOreItemTag()).add(
                    SCContent1.STONE_ORES.get(ore).asItem(),
                    SCContent1.DEEPSLATE_ORES.get(ore).asItem()
            );
        }

        for (Material m : Material.values()) {
            for (MaterialItemKind k : MaterialItemKind.values()) {
                if (!m.has(k)) {
                    continue;
                }
                Item item = SCContent1.MATERIAL_ITEMS.get(m).get(k).get();
                TagKey<Item> common = ItemTags.create(ResourceLocation.fromNamespaceAndPath(
                        "c", k.commonTagFolder() + "/" + m.commonTagSubpath(k)
                ));
                tag.apply(common).add(item);
                if (m == Material.ALUMINIUM && k == MaterialItemKind.INGOT) {
                    tag.apply(ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "ingots/aluminum")))
                            .add(item);
                }
            }
            if (m.hasMetalBlock()) {
                Item bi = SCContent1.METAL_BLOCKS.get(m).asItem();
                tag.apply(ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/" + m.stem())))
                        .add(bi);
                if (m == Material.ALUMINIUM) {
                    tag.apply(ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/aluminum")))
                            .add(bi);
                }
            }
        }

        tag.apply(ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/lead")))
                .add(SCContent1.LEAD_BLOCK.asItem());

        tag.apply(ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "silicon"))).add(
                SCContent1.SILICON_ITEMS.get(SiliconMaterial.METALLURGICAL_SI).get(),
                SCContent1.SILICON_ITEMS.get(SiliconMaterial.ELECTRONIC_GRADE_SI).get(),
                SCContent1.SILICON_ITEMS.get(SiliconMaterial.SI_INGOT).get(),
                SCContent1.SILICON_ITEMS.get(SiliconMaterial.SI_WAFER).get()
        );

        tag.apply(ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "rubber")))
                .add(SCContent1.SIMPLE_COMPONENTS.get(SimpleComponentId.RUBBER).get());

        tag.apply(ItemTags.LOGS_THAT_BURN).add(
                SCContent1.HEVEA_LOG.asItem(),
                SCContent1.HEVEA_CUT.asItem()
        );
        tag.apply(ItemTags.LEAVES).add(SCContent1.HEVEA_LEAVES.asItem());
        tag.apply(ItemTags.SAPLINGS).add(SCContent1.HEVEA_SAPLING.asItem());
    }
}
