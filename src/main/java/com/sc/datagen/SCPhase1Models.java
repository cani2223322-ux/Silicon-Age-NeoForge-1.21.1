package com.sc.datagen;

import com.sc.block.BlockHeveaCutSC;
import com.sc.block.BlockLatexCupSC;
import com.sc.fluid.SCFluids;
import com.sc.init.SCContent1;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.worldgen.OreEntry;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;

public final class SCPhase1Models {

    private SCPhase1Models() {
    }

    public static void registerBlockStates(BlockStateProvider p) {
        for (OreEntry ore : OreEntry.values()) {
            if (ore == OreEntry.CHALCOPYRITE) {
                continue;
            }
            Block stone = SCContent1.STONE_ORES.get(ore).get();
            Block deep = SCContent1.DEEPSLATE_ORES.get(ore).get();
            p.simpleBlockWithItem(stone, p.models().cubeAll(ore.stoneBlockId(), p.modLoc(ore.textureName())));
            p.simpleBlockWithItem(deep, p.models().cubeAll(ore.deepslateBlockId(), p.modLoc(ore.textureName())));
        }

        p.simpleBlockWithItem(
                SCContent1.LIMESTONE.get(),
                p.models().cubeAll("limestone", p.modLoc("block/limestone"))
        );
        p.simpleBlockWithItem(
                SCContent1.LEAD_BLOCK.get(),
                p.models().cubeAll("lead_block", p.modLoc("block/lead_block"))
        );
        p.simpleBlockWithItem(
                SCContent1.LEAD_GLASS.get(),
                p.models().cubeAll("lead_glass", p.modLoc("block/lead_glass")).renderType("cutout")
        );

        for (Material m : Material.values()) {
            if (m.hasMetalBlock()) {
                Block mb = SCContent1.METAL_BLOCKS.get(m).get();
                p.simpleBlockWithItem(
                        mb,
                        p.models().cubeAll(m.metalBlockId(), p.modLoc("block/" + m.metalBlockId()))
                );
            }
        }

        // Hevea Log
        BlockModelBuilder heveaLogVert = p.models().cubeColumn(
                "hevea_log",
                p.modLoc("block/hevea_log_side"),
                p.modLoc("block/hevea_log_top")
        );
        BlockModelBuilder heveaLogHoriz = p.models().cubeColumnHorizontal(
                "hevea_log_horizontal",
                p.modLoc("block/hevea_log_side"),
                p.modLoc("block/hevea_log_top")
        );
        p.axisBlock(SCContent1.HEVEA_LOG.get(), heveaLogVert, heveaLogHoriz);
        p.simpleBlockItem(SCContent1.HEVEA_LOG.get(), heveaLogVert);

        // Hevea Tapping Cut
        BlockModelBuilder cutFresh = p.models().orientable(
                "hevea_cut_fresh",
                p.modLoc("block/hevea_log_side"),
                p.modLoc("block/hevea_tap_fresh"),
                p.modLoc("block/hevea_log_top")
        );
        BlockModelBuilder cutDry = p.models().orientable(
                "hevea_cut_dry",
                p.modLoc("block/hevea_log_side"),
                p.modLoc("block/hevea_tap_dry"),
                p.modLoc("block/hevea_log_top")
        );
        p.getVariantBuilder(SCContent1.HEVEA_CUT.get()).forAllStatesExcept(
                state -> ConfiguredModel.builder()
                        .modelFile(state.getValue(BlockHeveaCutSC.FRESH) ? cutFresh : cutDry)
                        .rotationY(((int) state.getValue(BlockHeveaCutSC.FACING).toYRot() + 180) % 360)
                        .build(),
                BlockHeveaCutSC.BIG
        );
        p.simpleBlockItem(SCContent1.HEVEA_CUT.get(), cutFresh);

        // Hevea Leaves
        p.simpleBlockWithItem(
                SCContent1.HEVEA_LEAVES.get(),
                p.models().cubeAll("hevea_leaves", p.modLoc("block/hevea_leaves")).renderType("cutout_mipped")
        );

        // Hevea Sapling
        BlockModelBuilder saplingModel = p.models()
                .cross("hevea_sapling", p.modLoc("block/hevea_sapling"))
                .renderType("cutout");
        p.getVariantBuilder(SCContent1.HEVEA_SAPLING.get()).forAllStates(
                st -> ConfiguredModel.builder().modelFile(saplingModel).build()
        );

        // Latex Cup
        BlockModelBuilder cupEmpty = buildLatexCupModel(p, "latex_cup_empty", p.modLoc("block/latex_cup_empty"));
        BlockModelBuilder cupFull = buildLatexCupModel(p, "latex_cup_full", p.modLoc("block/latex_cup_full"));
        p.getVariantBuilder(SCContent1.LATEX_CUP.get()).forAllStates(
                st -> ConfiguredModel.builder()
                        .modelFile(st.getValue(BlockLatexCupSC.LEVEL) > 0 ? cupFull : cupEmpty)
                        .rotationY(((int) st.getValue(BlockLatexCupSC.FACING).toYRot() + 180) % 360)
                        .build()
        );
        p.simpleBlockItem(SCContent1.LATEX_CUP.get(), cupEmpty);
    }

    private static BlockModelBuilder buildLatexCupModel(
            BlockStateProvider p,
            String name,
            ResourceLocation topTex
    ) {
        ResourceLocation sideTex = p.modLoc("block/latex_cup_side");
        return p.models().getBuilder(name)
                .texture("particle", sideTex)
                .texture("side", sideTex)
                .texture("top", topTex)
                .element()
                .from(5.0F, 2.0F, 10.0F)
                .to(11.0F, 8.0F, 16.0F)
                .allFaces((dir, face) -> face.texture(dir == Direction.UP ? "#top" : "#side"))
                .end();
    }

    public static void registerItemModels(SCDataGenerators.SCItemModelProvider p) {
        for (Material m : Material.values()) {
            for (MaterialItemKind k : MaterialItemKind.values()) {
                if (!m.has(k)) {
                    continue;
                }
                if (m == Material.COPPER && k == MaterialItemKind.CRUSHED_ORE) {
                    continue;
                }
                var item = SCContent1.MATERIAL_ITEMS.get(m).get(k);
                switch (k) {
                    case INGOT -> p.withExistingParent(
                                    item.getId().getPath(),
                                    p.mcLoc("item/generated")
                            )
                            .texture("layer0", p.mcLoc("item/iron_ingot"));
                    case DUST -> p.withExistingParent(
                                    item.getId().getPath(),
                                    p.mcLoc("item/generated")
                            )
                            .texture("layer0", p.modLoc("item/dust_ic2_base"));
                    case DUST_TINY -> p.withExistingParent(
                                    item.getId().getPath(),
                                    p.mcLoc("item/generated")
                            )
                            .texture("layer0", p.modLoc("item/tiny_dust_ic2_base"));
                    default -> p.basicItem(item.get());
                }
            }
        }

        for (SiliconMaterial si : SiliconMaterial.values()) {
            p.withExistingParent(si.registryId(), p.mcLoc("item/generated"))
                    .texture("layer0", p.modLoc("item/" + si.textureName()));
        }

        for (SimpleComponentId c : SimpleComponentId.values()) {
            var item = SCContent1.SIMPLE_COMPONENTS.get(c);
            if (c == SimpleComponentId.NB3_SN_INGOT) {
                // Nb3Sn ingot borrows the (greyscale) vanilla iron ingot shape and is tinted.
                p.withExistingParent(
                                item.getId().getPath(),
                                p.mcLoc("item/generated")
                        )
                        .texture("layer0", p.mcLoc("item/iron_ingot"));
            } else {
                p.basicItem(item.get());
            }
        }

        p.handheldItem(SCContent1.HEVEA_TAP.get());
        p.withExistingParent("hevea_sapling", p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("block/hevea_sapling"));

        for (var b : SCFluids.allBuckets()) {
            p.withExistingParent(b.getId().getPath(), p.mcLoc("item/generated"))
                    .texture("layer0", p.mcLoc("item/bucket"))
                    .texture("layer1", p.modLoc("item/bucket_fluid"));
        }
    }
}
