package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockEnergyStorageSC;
import com.sc.block.BlockTankSC.TankTier;
import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.blockentity.BlockEntityDisposalTankSC;
import com.sc.blockentity.BlockEntityEnergyStorageSC;
import com.sc.blockentity.BlockEntityPipeSC;
import com.sc.component.SCDataComponents;
import com.sc.energy.CableType;
import com.sc.energy.Tier;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.SCContent0;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.ConduitMode;
import com.sc.logistics.PipeType;
import com.sc.recipe.TankUpgradeRecipe;
import com.sc.registry.SCBookLinks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase3GameTestsSC {

    private Phase3GameTestsSC() {
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void phase3RegistryAndTankUpgradePreservesFluid(GameTestHelper helper) {
        helper.assertTrue(PipeType.values().length == 4 && SCContent3.PIPES.size() == 4,
                "Expected exactly four fluid pipes");
        helper.assertTrue(TankTier.values().length == 5 && SCContent3.EXTRA_TANKS.size() == 4,
                "Expected exactly five portable tanks");
        helper.assertTrue(ConduitKind.values().length == 3
                        && ConduitKind.CABLE != ConduitKind.PIPE
                        && ConduitKind.PIPE != ConduitKind.TUBE
                        && ConduitKind.CABLE != ConduitKind.TUBE,
                "Conduit bundle must contain only CABLE, PIPE and TUBE");

        for (PipeType type : PipeType.values()) {
            assertBlock(helper, SCContent3.PIPES.get(type).get(), type.id());
        }
        for (TankTier tier : TankTier.values()) {
            assertBlock(helper, SCContent3.tank(tier).get(), tier.id());
        }

        assertBlock(helper, SCContent3.TUBE_ITEM_PNEUMATIC.get(), "tube_item_pneumatic");
        assertBlock(helper, SCContent3.CONDUIT_BUNDLE.get(), "conduit_bundle");
        assertBlock(helper, SCContent3.WATER_INTAKE.get(), "water_intake");
        assertBlock(helper, SCContent3.DISPOSAL_TANK.get(), "disposal_tank");
        assertRegistered(helper, BuiltInRegistries.ITEM,
                SCContent3.ITEM_FILTER_BASIC.get(), "item_filter_basic");
        assertRegistered(helper, BuiltInRegistries.ITEM,
                SCContent3.ITEM_FILTER_ADVANCED.get(), "item_filter_advanced");
        assertRegistered(helper, BuiltInRegistries.ITEM,
                SCContent3.FLUID_FILTER.get(), "fluid_filter");
        assertRegistered(helper, BuiltInRegistries.ITEM,
                SCContent3.TUBE_SPEED_UPGRADE.get(), "tube_speed_upgrade");

        var unbound = SCBookLinks.findUnboundRegisteredContent();
        helper.assertTrue(unbound.isEmpty(), "Missing handbook bindings: " + unbound);

        var level = helper.getLevel();
        var holder = level.getRecipeManager().byKey(
                SiliconAgeMod.id("tank_titanium_upgrade"));
        helper.assertTrue(holder.isPresent(), "Missing tank_titanium_upgrade recipe");
        helper.assertTrue(holder.get().value() instanceof TankUpgradeRecipe,
                "Titanium tank upgrade must use TankUpgradeRecipe");
        var recipe = (TankUpgradeRecipe) holder.get().value();

        BlockPos steelPos = new BlockPos(1, 1, 2);
        BlockPos titaniumPos = new BlockPos(3, 1, 2);
        Fluid hcl = SCFluids.source(SCFluidId.HCL).get();
        placeTank(helper, steelPos, hcl, 4_000);

        var steelEntity = entity(helper, steelPos, com.sc.blockentity.BlockEntityTankSC.class);
        ItemStack steel = new ItemStack(SCContent0.TANK_STEEL.get());
        steelEntity.saveToItemStack(steel);
        var saved = steel.get(SCDataComponents.SAVED_MACHINE.get());
        helper.assertTrue(saved != null, "Steel tank did not save SAVED_MACHINE");

        helper.assertTrue(recipe.getWidth() == 3 && recipe.getHeight() == 3,
                "Expected a 3x3 titanium tank upgrade");
        var titanium = BuiltInRegistries.ITEM.get(SiliconAgeMod.id("ingot_titanium"));
        helper.assertTrue(titanium != Items.AIR, "Missing titanium ingot");

        List<ItemStack> grid = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            // Canonical 1.7.10 pattern: "IGI" / "GXG" / "IGI" (metal in corners, glass on edges)
            grid.add(i == 4 ? steel : new ItemStack(i % 2 == 0 ? titanium : Items.GLASS));
        }

        CraftingInput input = CraftingInput.of(3, 3, grid);
        helper.assertTrue(recipe.matches(input, level), "Titanium upgrade grid rejected");
        ItemStack result = recipe.assemble(input, level.registryAccess());
        var titaniumTank = SCContent3.tank(TankTier.TITANIUM).get();
        helper.assertTrue(result.is(titaniumTank.asItem()) && result.getCount() == 1,
                "Expected one titanium tank");

        var preserved = result.get(SCDataComponents.SAVED_MACHINE.get());
        helper.assertTrue(preserved != null && saved.equals(preserved),
                "Tank upgrade lost or modified SAVED_MACHINE");

        helper.setBlock(titaniumPos, titaniumTank);
        var upgraded = entity(helper, titaniumPos, com.sc.blockentity.BlockEntityTankSC.class);
        upgraded.applyPlacedFromItem(result);
        FluidStack restored = fluidHandler(helper, titaniumPos).getFluidInTank(0);
        helper.assertTrue(restored.getFluid() == hcl && restored.getAmount() == 4_000,
                "Titanium tank must preserve exactly 4000 mB of HCL");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void corrosiveAcidDestroysCopperPipeWhilePtfeSurvives(
            GameTestHelper helper
    ) {
        BlockPos copperPos = new BlockPos(2, 1, 1);
        BlockPos ptfePos = new BlockPos(2, 1, 3);
        Fluid hf = SCFluids.source(SCFluidId.HF).get();

        for (int z : new int[]{1, 3}) {
            placeTank(helper, new BlockPos(1, 1, z), hf, 4_000);
            placeTank(helper, new BlockPos(3, 1, z), hf, 0);
        }

        var copperBlock = SCContent3.PIPES.get(PipeType.COPPER).get();
        var ptfeBlock = SCContent3.PIPES.get(PipeType.PTFE).get();
        helper.setBlock(copperPos, copperBlock);
        helper.setBlock(ptfePos, ptfeBlock);

        var copper = entity(helper, copperPos, BlockEntityPipeSC.class);
        var ptfe = entity(helper, ptfePos, BlockEntityPipeSC.class);
        copper.setPipeMode(Direction.WEST, ConduitMode.EXTRACT);
        ptfe.setPipeMode(Direction.WEST, ConduitMode.EXTRACT);
        copper.setCorrosionTicksForTest(PipeType.CORROSION_TICKS - 3);

        helper.assertTrue(copper.getCorrosionTicks() == PipeType.CORROSION_TICKS - 3,
                "Copper pipe corrosion pre-aging failed");
        helper.assertTrue(ptfe.getCorrosionTicks() == 0, "PTFE must start intact");

        helper.runAfterDelay(10, () -> {
            helper.assertTrue(!helper.getBlockState(copperPos).is(copperBlock),
                    "HF failed to destroy the pre-aged copper pipe");
            helper.assertTrue(helper.getBlockState(ptfePos).is(ptfeBlock),
                    "HF destroyed the chemically resistant PTFE pipe");
            var livePtfe = entity(helper, ptfePos, BlockEntityPipeSC.class);
            helper.assertTrue(livePtfe == ptfe && livePtfe.getCorrosionTicks() == 0,
                    "PTFE pipe was replaced or accumulated corrosion");

            FluidStack delivered = fluidHandler(helper, new BlockPos(3, 1, 3))
                    .getFluidInTank(0);
            helper.assertTrue(delivered.getFluid() == hf && delivered.getAmount() > 0,
                    "PTFE pipe delivered no HF");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void waterIntakeGeneratesAndDisposalTankVoids(GameTestHelper helper) {
        BlockPos intakePos = new BlockPos(2, 1, 2);
        BlockPos disposalPos = new BlockPos(2, 1, 3);

        helper.setBlock(new BlockPos(1, 1, 2), Blocks.WATER);
        helper.setBlock(new BlockPos(3, 1, 2), Blocks.WATER);
        helper.setBlock(intakePos, SCContent3.WATER_INTAKE.get());
        helper.setBlock(disposalPos, SCContent3.DISPOSAL_TANK.get());

        var disposal = entity(helper, disposalPos, BlockEntityDisposalTankSC.class);
        helper.assertTrue(disposal.getTotalVoidedMb() == 0L,
                "Disposal tank must start empty");

        helper.runAfterDelay(10, () -> {
            helper.assertTrue(helper.getBlockState(intakePos).is(SCContent3.WATER_INTAKE.get()),
                    "Water intake disappeared");
            var live = entity(helper, disposalPos, BlockEntityDisposalTankSC.class);
            helper.assertTrue(live == disposal && live.getTotalVoidedMb() > 0L,
                    "Disposal tank received no generated water");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void threeChannelConduitBundleMovesEuFluidAndItemsInOneBlock(
            GameTestHelper helper
    ) {
        BlockPos center = new BlockPos(2, 1, 2);
        BlockPos sourcePos = center.above();
        BlockPos sinkPos = center.below();
        BlockPos fluidTarget = center.east();
        BlockPos itemTarget = center.south();

        helper.setBlock(center, SCContent3.CONDUIT_BUNDLE.get());
        var bundle = entity(helper, center, BlockEntityConduitBundleSC.class);
        helper.assertTrue(bundle.addCable(CableType.COPPER_INSULATED), "Cable rejected");
        helper.assertTrue(bundle.addPipe(PipeType.STEEL), "Steel pipe rejected");
        helper.assertTrue(bundle.addTube(), "Pneumatic tube rejected");

        for (ConduitKind kind : List.of(ConduitKind.PIPE, ConduitKind.TUBE)) {
            bundle.setMode(kind, Direction.WEST, ConduitMode.EXTRACT);
            bundle.setMode(kind, Direction.EAST, ConduitMode.NORMAL);
        }
        bundle.setMode(ConduitKind.TUBE, Direction.NORTH, ConduitMode.EXTRACT);
        bundle.setMode(ConduitKind.TUBE, Direction.SOUTH, ConduitMode.NORMAL);

        var storage = SCContent2.ENERGY_STORAGES.get(Tier.LV).get();
        helper.setBlock(sourcePos, storage.defaultBlockState()
                .setValue(BlockEnergyStorageSC.FACING, Direction.DOWN));
        helper.setBlock(sinkPos, storage.defaultBlockState()
                .setValue(BlockEnergyStorageSC.FACING, Direction.SOUTH));

        var source = entity(helper, sourcePos, BlockEntityEnergyStorageSC.class);
        var sink = entity(helper, sinkPos, BlockEntityEnergyStorageSC.class);
        source.setPowerOn(true);
        sink.setPowerOn(true);
        source.setEnergyStoredDirect(5_000L);
        helper.assertTrue(sink.getEnergyStored() == 0L, "EU sink must start empty");

        placeTank(helper, center.west(), Fluids.WATER, 2_000);
        placeTank(helper, fluidTarget, Fluids.WATER, 0);
        helper.setBlock(center.north(), Blocks.CHEST);
        helper.setBlock(itemTarget, Blocks.CHEST);
        var chest = entity(helper, center.north(), ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.COPPER_INGOT, 16));
        var target = entity(helper, itemTarget, ChestBlockEntity.class);
        helper.assertTrue(target.isEmpty(), "Target chest must start empty");

        helper.runAfterDelay(10, () -> {
            helper.assertTrue(entity(helper, center, BlockEntityConduitBundleSC.class) == bundle,
                    "Conduit bundle disappeared or was replaced");
            for (ConduitKind kind : ConduitKind.values()) {
                helper.assertTrue(bundle.hasChannel(kind), "Lost channel: " + kind);
            }
            helper.assertTrue(sink.getEnergyStored() > 0L && source.getEnergyStored() < 5_000L,
                    "Bundle failed to transfer EU vertically");
            FluidStack water = fluidHandler(helper, fluidTarget).getFluidInTank(0);
            helper.assertTrue(water.getFluid() == Fluids.WATER && water.getAmount() > 0,
                    "Bundle failed to transfer water west to east");
            int received = target.countItem(Items.COPPER_INGOT);
            helper.assertTrue(received > 0 && received + chest.countItem(Items.COPPER_INGOT) == 16,
                    "Bundle lost, duplicated or failed to transfer copper ingots");
            helper.succeed();
        });
    }

    private static void placeTank(GameTestHelper helper, BlockPos pos, Fluid fluid, int amount) {
        helper.setBlock(pos, SCContent0.TANK_STEEL.get());
        var tank = fluidHandler(helper, pos);
        helper.assertTrue(tank.getFluidInTank(0).isEmpty(), "Tank not empty at " + pos);
        if (amount > 0) {
            int filled = tank.fill(new FluidStack(fluid, amount), IFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue(filled == amount, "Tank accepted only " + filled + " mB at " + pos);
        }
    }

    private static IFluidHandler fluidHandler(GameTestHelper helper, BlockPos pos) {
        var handler = helper.getLevel().getCapability(
                Capabilities.FluidHandler.BLOCK, helper.absolutePos(pos), null);
        helper.assertTrue(handler != null, "Missing fluid capability at " + pos);
        return handler;
    }

    private static <T extends BlockEntity> T entity(GameTestHelper helper, BlockPos pos, Class<T> type) {
        var be = helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        helper.assertTrue(type.isInstance(be), "Expected " + type.getSimpleName() + " at " + pos);
        return type.cast(be);
    }

    private static void assertBlock(GameTestHelper helper, Block block, String path) {
        assertRegistered(helper, BuiltInRegistries.BLOCK, block, path);
        assertRegistered(helper, BuiltInRegistries.ITEM, block.asItem(), path);
    }

    private static <T> void assertRegistered(GameTestHelper helper, Registry<T> registry,
                                              T value, String path) {
        var id = SiliconAgeMod.id(path);
        helper.assertTrue(value != null && registry.containsKey(id)
                        && registry.get(id) == value && id.equals(registry.getKey(value)),
                "Missing or mismatched registry entry: " + id);
    }
}
