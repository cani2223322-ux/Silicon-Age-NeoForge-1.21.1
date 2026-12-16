package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockHeveaCutSC;
import com.sc.block.BlockLatexCupSC;
import com.sc.blockentity.BlockEntityTankSC;
import com.sc.fluid.CorrosiveFluids;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.registry.SCBookLinks;
import com.sc.worldgen.HeveaTreeFeatureSC;
import com.sc.worldgen.OreEntry;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidActionResult;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase1GameTestsSC {

    private static final Set<String> EXPECTED_CORROSIVE = Set.of(
            "hcl", "hf", "fluorine", "bcl3", "zrcl4"
    );

    private Phase1GameTestsSC() {
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void phase1ParityAndCorrosiveFluidsAudit(
            GameTestHelper helper
    ) {
        helper.assertTrue(
                OreEntry.values().length == 16,
                "Expected 16 ore families"
        );

        for (OreEntry ore : OreEntry.values()) {
            assertRegistered(
                    helper,
                    BuiltInRegistries.BLOCK,
                    SCContent1.stoneOre(ore).get(),
                    ore.stoneBlockId()
            );

            assertRegistered(
                    helper,
                    BuiltInRegistries.BLOCK,
                    SCContent1.deepslateOre(ore).get(),
                    ore.deepslateBlockId()
            );
        }

        int metalBlocks = 0;
        int materialItems = 0;

        for (Material material : Material.values()) {
            if (material.hasMetalBlock()) {
                assertRegistered(
                        helper,
                        BuiltInRegistries.BLOCK,
                        SCContent1.metalBlock(material).get(),
                        material.metalBlockId()
                );
                metalBlocks++;
            }

            for (MaterialItemKind kind : MaterialItemKind.values()) {
                if (!material.has(kind)) {
                    continue;
                }

                assertRegistered(
                        helper,
                        BuiltInRegistries.ITEM,
                        SCContent1.materialItem(material, kind).get(),
                        material.itemId(kind)
                );
                materialItems++;
            }
        }

        helper.assertTrue(
                metalBlocks == 22,
                "Expected 22 metal blocks, found " + metalBlocks
        );

        helper.assertTrue(
                materialItems > 0,
                "No material items were checked"
        );

        assertRegistered(
                helper,
                BuiltInRegistries.BLOCK,
                SCContent1.LIMESTONE.get(),
                "limestone"
        );

        assertRegistered(
                helper,
                BuiltInRegistries.BLOCK,
                SCContent1.LEAD_BLOCK.get(),
                "lead_block"
        );

        assertRegistered(
                helper,
                BuiltInRegistries.BLOCK,
                SCContent1.LEAD_GLASS.get(),
                "lead_glass"
        );

        helper.assertTrue(
                SiliconMaterial.values().length == 22,
                "Expected 22 silicon materials"
        );

        for (SiliconMaterial material : SiliconMaterial.values()) {
            assertRegistered(
                    helper,
                    BuiltInRegistries.ITEM,
                    SCContent1.siliconItem(material).get(),
                    material.registryId()
            );
        }

        // The supplied enum contains 49 ordinary components
        // plus the separately listed reactor fuel MATTER_CAPSULE.
        int ordinaryComponents = 0;

        for (SimpleComponentId component : SimpleComponentId.values()) {
            assertRegistered(
                    helper,
                    BuiltInRegistries.ITEM,
                    SCContent1.component(component).get(),
                    component.id()
            );

            if (component != SimpleComponentId.MATTER_CAPSULE) {
                ordinaryComponents++;
            }
        }

        helper.assertTrue(
                ordinaryComponents == 49,
                "Expected 49 ordinary components, found "
                        + ordinaryComponents
        );

        helper.assertTrue(
                SCFluidId.values().length == 25,
                "Expected 25 fluid families"
        );

        for (SCFluidId id : SCFluidId.values()) {
            Fluid source = SCFluids.source(id).get();
            Fluid flowing = SCFluids.flowing(id).get();

            assertRegistered(
                    helper,
                    BuiltInRegistries.FLUID,
                    source,
                    id.id()
            );

            assertRegistered(
                    helper,
                    BuiltInRegistries.FLUID,
                    flowing,
                    id.flowingId()
            );

            assertRegistered(
                    helper,
                    BuiltInRegistries.ITEM,
                    SCFluids.bucket(id).get(),
                    id.bucketId()
            );

            helper.assertTrue(
                    id.isCorrosive() == EXPECTED_CORROSIVE.contains(id.id()),
                    "Incorrect corrosive metadata for " + id.id()
            );

            helper.assertTrue(
                    CorrosiveFluids.isCorrosive(source) == id.isCorrosive(),
                    "Incorrect source corrosivity for " + id.id()
            );

            helper.assertTrue(
                    CorrosiveFluids.isCorrosive(flowing) == id.isCorrosive(),
                    "Incorrect flowing corrosivity for " + id.flowingId()
            );
        }

        helper.assertTrue(
                !CorrosiveFluids.isCorrosive(Fluids.WATER),
                "Vanilla water must not be corrosive"
        );

        ItemStack wafer = new ItemStack(
                SCContent1.siliconItem(SiliconMaterial.SI_WAFER).get()
        );

        helper.assertTrue(
                wafer.is(ItemTags.create(
                        ResourceLocation.fromNamespaceAndPath("c", "silicon")
                )),
                "SI_WAFER is missing from #c:silicon"
        );

        helper.assertTrue(
                SCFluids.source(SCFluidId.HYDROGEN).get()
                        .is(SCFluidId.HYDROGEN.commonTag()),
                "Hydrogen is missing from #c:hydrogen"
        );

        var unbound = SCBookLinks.findUnboundRegisteredContent();

        helper.assertTrue(
                unbound.isEmpty(),
                "Missing handbook bindings: " + unbound
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void fluidBucketsFillAndDrainTank(
            GameTestHelper helper
    ) {
        BlockPos tankPos = new BlockPos(1, 1, 1);

        helper.setBlock(tankPos, SCContent0.TANK_STEEL.get());

        if (!(helper.getLevel().getBlockEntity(helper.absolutePos(tankPos))
                instanceof BlockEntityTankSC tank)) {
            helper.fail("Steel tank block entity is missing");
            return;
        }

        helper.assertTrue(
                tank.getTank().isEmpty(),
                "New steel tank must be empty"
        );

        FluidActionResult emptied = FluidUtil.tryEmptyContainer(
                new ItemStack(SCFluids.bucket(SCFluidId.HYDROGEN).get()),
                tank.getTank(),
                1000,
                null,
                true
        );

        helper.assertTrue(
                emptied.isSuccess(),
                "Failed to empty hydrogen bucket into steel tank"
        );

        helper.assertTrue(
                emptied.getResult().is(Items.BUCKET)
                        && emptied.getResult().getCount() == 1,
                "Expected exactly one empty bucket"
        );

        helper.assertTrue(
                tank.getTank().getFluidAmount() == 1000,
                "Expected 1000 mB, found "
                        + tank.getTank().getFluidAmount()
        );

        helper.assertTrue(
                tank.getTank().getFluid().getFluid()
                        == SCFluids.source(SCFluidId.HYDROGEN).get(),
                "Steel tank contains the wrong fluid"
        );

        FluidActionResult filled = FluidUtil.tryFillContainer(
                new ItemStack(Items.BUCKET),
                tank.getTank(),
                1000,
                null,
                true
        );

        helper.assertTrue(
                filled.isSuccess(),
                "Failed to fill vanilla bucket with hydrogen"
        );

        helper.assertTrue(
                filled.getResult().is(
                        SCFluids.bucket(SCFluidId.HYDROGEN).get()
                ) && filled.getResult().getCount() == 1,
                "Expected exactly one hydrogen bucket"
        );

        helper.assertTrue(
                tank.getTank().isEmpty(),
                "Steel tank must be empty after filling the bucket"
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void heveaCutDripsIntoLatexCupAndHarvests(
            GameTestHelper helper
    ) {
        BlockPos cutPos = new BlockPos(1, 1, 0);
        BlockPos cupPos = new BlockPos(1, 1, 1);
        ServerLevel level = helper.getLevel();

        BlockState cut = SCContent1.HEVEA_CUT.get()
                .defaultBlockState()
                .setValue(BlockHeveaCutSC.FACING, Direction.SOUTH)
                .setValue(BlockHeveaCutSC.FRESH, true)
                .setValue(BlockHeveaCutSC.BIG, false);

        BlockState cup = SCContent1.LATEX_CUP.get()
                .defaultBlockState()
                .setValue(BlockLatexCupSC.FACING, Direction.SOUTH)
                .setValue(BlockLatexCupSC.LEVEL, 0);

        helper.setBlock(cutPos, cut);
        helper.setBlock(cupPos, cup);

        helper.getBlockState(cutPos).randomTick(
                level,
                helper.absolutePos(cutPos),
                level.random
        );

        helper.assertTrue(
                !helper.getBlockState(cutPos)
                        .getValue(BlockHeveaCutSC.FRESH),
                "Hevea cut must become dry after dripping"
        );

        BlockState filledCup = helper.getBlockState(cupPos);

        helper.assertTrue(
                filledCup.is(SCContent1.LATEX_CUP.get()),
                "Latex cup disappeared after dripping"
        );

        int stored = filledCup.getValue(BlockLatexCupSC.LEVEL);

        helper.assertTrue(
                stored >= 1 && stored <= BlockLatexCupSC.MAX,
                "Invalid latex cup level: " + stored
        );

        helper.setBlock(
                cutPos,
                helper.getBlockState(cutPos)
                        .setValue(BlockHeveaCutSC.FRESH, true)
        );

        int harvested = BlockHeveaCutSC.harvest(
                level,
                helper.absolutePos(cutPos),
                level.random
        );

        helper.assertTrue(
                harvested >= 1 && harvested <= 3,
                "Expected 1-3 harvested latex, found " + harvested
        );

        helper.assertTrue(
                !helper.getBlockState(cutPos)
                        .getValue(BlockHeveaCutSC.FRESH),
                "Hevea cut must become dry after harvesting"
        );

        helper.assertTrue(
                BlockHeveaCutSC.harvest(
                        level,
                        helper.absolutePos(cutPos),
                        level.random
                ) == 0,
                "Dry hevea cut produced duplicate latex"
        );

        helper.assertTrue(
                helper.getBlockState(cupPos)
                        .getValue(BlockLatexCupSC.LEVEL) == stored,
                "Manual harvesting changed stored cup latex"
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void heveaTreeGeneratorCreatesLogsLeavesAndFreshCuts(
            GameTestHelper helper
    ) {
        ServerLevel level = helper.getLevel();
        BlockPos base = helper.absolutePos(new BlockPos(1, 2, 1))
                .above(6);

        // Inclusive bounds: 9 x 18 x 9, including the dirt substrate.
        BlockPos min = base.offset(-4, -1, -4);
        BlockPos max = base.offset(4, 16, 4);

        helper.assertTrue(
                level.hasChunksAt(min, max),
                "Hevea test area contains unloaded chunks"
        );

        helper.assertTrue(
                min.getY() >= level.getMinBuildHeight()
                        && max.getY() < level.getMaxBuildHeight(),
                "Hevea test area exceeds build height"
        );

        boolean grew;
        int logs = 0;
        int leaves = 0;
        int cuts = 0;

        try {
            clearTreeArea(level, min, max);

            level.setBlock(
                    base.below(),
                    Blocks.DIRT.defaultBlockState(),
                    Block.UPDATE_CLIENTS
            );

            grew = HeveaTreeFeatureSC.generateTree(
                    level,
                    level.random,
                    base,
                    false,
                    SCContent1.HEVEA_LOG.get(),
                    SCContent1.HEVEA_CUT.get(),
                    SCContent1.HEVEA_LEAVES.get()
            );

            for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                BlockState state = level.getBlockState(pos);

                if (state.is(SCContent1.HEVEA_LOG.get())) {
                    logs++;
                } else if (state.is(SCContent1.HEVEA_LEAVES.get())) {
                    leaves++;
                } else if (state.is(SCContent1.HEVEA_CUT.get())
                        && state.getValue(BlockHeveaCutSC.FRESH)) {
                    cuts++;
                }
            }
        } finally {
            clearTreeArea(level, min, max);
        }

        helper.assertTrue(
                grew,
                "Small hevea tree generation failed"
        );

        helper.assertTrue(
                logs >= 6,
                "Expected at least 6 hevea logs, found " + logs
        );

        helper.assertTrue(
                leaves >= 10,
                "Expected at least 10 hevea leaves, found " + leaves
        );

        helper.assertTrue(
                cuts >= 1 && cuts <= 3,
                "Expected 1-3 fresh hevea cuts, found " + cuts
        );

        helper.succeed();
    }

    private static <T> void assertRegistered(
            GameTestHelper helper,
            Registry<T> registry,
            T value,
            String path
    ) {
        ResourceLocation expected = SiliconAgeMod.id(path);

        helper.assertTrue(
                value != null,
                "Null registry value for " + expected
        );

        helper.assertTrue(
                registry.containsKey(expected),
                "Missing registry entry: " + expected
        );

        helper.assertTrue(
                registry.get(expected) == value,
                "Registry instance mismatch for " + expected
        );

        helper.assertTrue(
                expected.equals(registry.getKey(value)),
                "Unexpected registry key for " + expected
        );
    }

    private static void clearTreeArea(
            ServerLevel level,
            BlockPos min,
            BlockPos max
    ) {
        BlockState air = Blocks.AIR.defaultBlockState();

        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!level.isEmptyBlock(pos)) {
                level.setBlock(pos, air, Block.UPDATE_CLIENTS);
            }
        }
    }
}
