package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockCableSC;
import com.sc.blockentity.BlockEntityCableSC;
import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.blockentity.BlockEntitySolidFuelGeneratorSC;
import com.sc.compat.SCCompatInspector;
import com.sc.datagen.SCPhase12DataGen;
import com.sc.energy.CableType;
import com.sc.equipment.ArmorSuit;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.init.SCContent3;
import com.sc.init.SCContent7;
import com.sc.logistics.PipeType;
import com.sc.machine.MachineType;
import com.sc.material.SiliconMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase12GameTestsSC {
    private Phase12GameTestsSC() {}

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void adAstraSpaceSuitCommonSiliconCircuitAndCuriosTagsPopulated(
            GameTestHelper helper
    ) {
        ItemStack exoHelmet = new ItemStack(
                SCContent7.armor(ArmorSuit.EXO, ArmorItem.Type.HELMET).get()
        );
        ItemStack exoChest = new ItemStack(
                SCContent7.armor(ArmorSuit.EXO, ArmorItem.Type.CHESTPLATE).get()
        );
        ItemStack singularBoots = new ItemStack(
                SCContent7.armor(ArmorSuit.SINGULAR, ArmorItem.Type.BOOTS).get()
        );
        ItemStack nanoHelmet = new ItemStack(
                SCContent7.armor(ArmorSuit.NANO, ArmorItem.Type.HELMET).get()
        );

        helper.assertTrue(exoHelmet.is(SCPhase12DataGen.AD_ASTRA_SPACE_SUITS),
                "Exo helmet must have ad_astra:space_suit_items tag");
        helper.assertTrue(exoChest.is(SCPhase12DataGen.AD_ASTRA_JET_SUITS),
                "Exo chestplate must have ad_astra:jet_suit_items tag");
        helper.assertTrue(singularBoots.is(SCPhase12DataGen.AD_ASTRA_HEAT_RESISTANT)
                        && singularBoots.is(SCPhase12DataGen.AD_ASTRA_FREEZE_RESISTANT),
                "Singular armor must have Ad Astra freeze and heat resistance tags");
        helper.assertFalse(nanoHelmet.is(SCPhase12DataGen.AD_ASTRA_SPACE_SUITS),
                "Early Nano suit must not be tagged as sealed space suit");

        ItemStack wafer = new ItemStack(
                SCContent1.siliconItem(SiliconMaterial.SI_WAFER).get()
        );
        ItemStack controller = new ItemStack(
                SCContent1.siliconItem(SiliconMaterial.CONTROLLER).get()
        );
        ItemStack matrix = new ItemStack(
                SCContent1.siliconItem(SiliconMaterial.SINGULAR_MATRIX).get()
        );

        helper.assertTrue(wafer.is(SCPhase12DataGen.C_SILICON),
                "Silicon wafer must have #c:silicon tag for AE2/mods");
        helper.assertTrue(controller.is(SCPhase12DataGen.C_CIRCUITS_ADVANCED),
                "Controller must have #c:circuits/advanced");
        helper.assertTrue(matrix.is(SCPhase12DataGen.C_CIRCUITS_ULTIMATE),
                "Singular Matrix must have #c:circuits/ultimate");

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void jadeTelemetryInspectorAndCatalystMappingWorkWithoutOptionalModsLoaded(
            GameTestHelper helper
    ) {
        for (MachineType type : MachineType.values()) {
            helper.assertTrue(SCCompatInspector.blockForMachine(type) != null,
                    "Missing JEI/EMI catalyst block for MachineType " + type);
        }

        helper.assertFalse(
                SCCompatInspector.plantControllersFor(MachineType.CRUSHER).isEmpty(),
                "Crusher must map to Ore Processing Multiblock Plant controllers"
        );
        helper.assertFalse(
                SCCompatInspector.plantControllersFor(MachineType.EUV_LITHOGRAPH).isEmpty(),
                "EUV Lithograph must map to Advanced Electronics Multiblock Plant controller"
        );

        ServerLevel level = helper.getLevel();
        BlockPos genPos = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos bundlePos = helper.absolutePos(new BlockPos(2, 2, 1));

        level.setBlockAndUpdate(
                genPos,
                SCContent0.SOLID_FUEL_GENERATOR.get().defaultBlockState()
        );

        helper.assertTrue(
                level.getBlockEntity(genPos) instanceof BlockEntitySolidFuelGeneratorSC,
                "Solid fuel generator block entity must exist"
        );

        BlockEntitySolidFuelGeneratorSC gen =
                (BlockEntitySolidFuelGeneratorSC) level.getBlockEntity(genPos);

        gen.setEnergyStoredDirect(2_400L);

        CompoundTag genTag = new CompoundTag();
        SCCompatInspector.populateServerTag(genTag, level, genPos, gen);

        var genLines = SCCompatInspector.buildTooltipLines(genTag);

        helper.assertTrue(
                genLines.stream().anyMatch(c ->
                        c.getString().contains("2400 / 3200")
                                && c.getString().contains("[LV]")),
                "Jade telemetry must display stored EU and tier, got: " + genLines
        );

        level.setBlockAndUpdate(
                bundlePos,
                SCContent3.CONDUIT_BUNDLE.get().defaultBlockState()
        );

        helper.assertTrue(
                level.getBlockEntity(bundlePos) instanceof BlockEntityConduitBundleSC,
                "Conduit Bundle block entity must exist"
        );

        BlockEntityConduitBundleSC bundle =
                (BlockEntityConduitBundleSC) level.getBlockEntity(bundlePos);

        bundle.addCable(CableType.TUNGSTEN);
        bundle.addPipe(PipeType.PTFE);

        CompoundTag bundleTag = new CompoundTag();
        SCCompatInspector.populateServerTag(
                bundleTag,
                level,
                bundlePos,
                bundle,
                Direction.NORTH
        );

        var bundleLines = SCCompatInspector.buildTooltipLines(bundleTag);

        helper.assertTrue(
                bundleLines.stream().anyMatch(c ->
                        c.getString().contains("Кабель [HV]")
                                && c.getString().contains("512 EU/t")),
                "Jade must display HV cable voltage, got: " + bundleLines
        );

        helper.assertTrue(
                bundleLines.stream().anyMatch(c ->
                        c.getString().contains("макс. 1 536 EU/t")
                                && c.getString().contains("(3A)")),
                "Jade must display tungsten cable throughput, got: " + bundleLines
        );

        helper.assertTrue(
                bundleLines.stream().anyMatch(c ->
                        c.getString().contains("Потери: 2 EU/блок")
                                && c.getString().contains("Изолированный")),
                "Jade must display tungsten cable loss and insulation, got: "
                        + bundleLines
        );

        helper.assertTrue(
                bundleLines.stream().anyMatch(c ->
                        c.getString().contains("ПТФЭ")
                                && c.getString().contains("300 мБ/т")
                                && c.getString().contains("химостойкая")),
                "Jade must display PTFE pipe telemetry, got: " + bundleLines
        );

        helper.assertTrue(
                bundleLines.stream().anyMatch(c ->
                        c.getString().contains("Сторона (Север)")
                                && c.getString().contains("Кабель")
                                && c.getString().contains("Труба")),
                "Jade must display targeted bundle side, got: " + bundleLines
        );

        helper.assertTrue(
                bundleLines.stream().anyMatch(c ->
                        c.getString().contains("Белый список:")
                                || c.getString().contains("Чёрный список:")),
                "Jade must display bundle filter telemetry, got: " + bundleLines
        );

        CompoundTag noSideTag = new CompoundTag();
        SCCompatInspector.populateServerTag(
                noSideTag,
                level,
                bundlePos,
                bundle
        );

        var noSideLines = SCCompatInspector.buildTooltipLines(noSideTag);

        helper.assertFalse(
                noSideLines.stream().anyMatch(c ->
                        c.getString().contains("Сторона (")),
                "Legacy telemetry overload must omit side details, got: " + noSideLines
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void jadeStandaloneSingularCableTelemetry(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos cablePos = helper.absolutePos(new BlockPos(1, 2, 1));

        Block singularCable = BuiltInRegistries.BLOCK.stream()
                .filter(block -> block instanceof BlockCableSC cable
                        && cable.getCableType() == CableType.SINGULAR)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Missing registered SINGULAR cable block"
                ));

        level.setBlockAndUpdate(cablePos, singularCable.defaultBlockState());

        helper.assertTrue(
                level.getBlockEntity(cablePos) instanceof BlockEntityCableSC,
                "Standalone SINGULAR cable block entity must exist"
        );

        BlockEntityCableSC cable =
                (BlockEntityCableSC) level.getBlockEntity(cablePos);

        helper.assertTrue(
                cable.getCableType() == CableType.SINGULAR,
                "Standalone cable must have SINGULAR type"
        );

        CompoundTag cableTag = new CompoundTag();
        SCCompatInspector.populateServerTag(
                cableTag,
                level,
                cablePos,
                cable,
                Direction.EAST
        );

        var cableLines = SCCompatInspector.buildTooltipLines(cableTag);

        helper.assertTrue(
                cableLines.stream().anyMatch(c ->
                        c.getString().contains("Кабель [SV]: 131 072 EU/t")),
                "Jade must display SV voltage with grouped digits, got: " + cableLines
        );

        helper.assertTrue(
                cableLines.stream().anyMatch(c ->
                        c.getString().contains("макс. 524 288 EU/t")
                                && c.getString().contains("(4A)")),
                "Jade must display SINGULAR cable throughput, got: " + cableLines
        );

        helper.assertTrue(
                cableLines.stream().anyMatch(c ->
                        c.getString().contains("Потери: 0 EU/блок")
                                && c.getString().contains("Изолированный")),
                "Jade must display lossless insulated cable, got: " + cableLines
        );

        helper.assertTrue(
                cableLines.stream().anyMatch(c ->
                        c.getString().contains("Сторона (Восток)")
                                && c.getString().contains("Ввод и вывод")),
                "Jade must display enabled east cable side, got: " + cableLines
        );

        helper.assertFalse(
                cableLines.stream().anyMatch(c ->
                        c.getString().contains("ОПАСНО")),
                "Insulated SINGULAR cable must not display electric danger"
        );

        cable.toggleSideBlocked(Direction.EAST);

        CompoundTag blockedTag = new CompoundTag();
        SCCompatInspector.populateServerTag(
                blockedTag,
                level,
                cablePos,
                cable,
                Direction.EAST
        );

        var blockedLines = SCCompatInspector.buildTooltipLines(blockedTag);

        helper.assertTrue(
                blockedLines.stream().anyMatch(c ->
                        c.getString().contains("Сторона (Восток)")
                                && c.getString().contains("Отключено")),
                "Jade must display blocked east cable side, got: " + blockedLines
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void showcaseBuilderPlacesAllTiersAndFormsAllTwentyMultiblocks(
            GameTestHelper helper
    ) {
        ServerLevel level = helper.getLevel();
        var root = level.getServer().getCommands().getDispatcher().getRoot();
        helper.assertTrue(root.getChild("sc_showcase") != null, "Missing /sc_showcase command");
        helper.assertTrue(root.getChild("scshowcase") != null, "Missing /scshowcase alias");

        BlockPos origin = new BlockPos(2048, 64, 2048);
        var summary = ShowcaseWorldBuilderSC.build(level, origin, true);

        helper.assertTrue(summary.totalMachines() >= 100,
                "Expected >= 100 standalone machines/mechanisms, got " + summary.totalMachines());
        helper.assertTrue(summary.totalMultiblocks() == 20,
                "Expected 20 multiblocks (all kinds + size variants), got " + summary.totalMultiblocks());
        helper.assertTrue(summary.formedMultiblocks() == 20 && summary.failedMultiblocks().isEmpty(),
                "Some multiblocks failed to form: " + summary.failedMultiblocks());

        // Verify 3-block gap between adjacent standalone machines in LV row
        helper.assertFalse(level.getBlockState(origin).isAir(), "Missing first LV machine at origin");
        for (int dx = 1; dx <= ShowcaseWorldBuilderSC.MACHINE_GAP; dx++) {
            helper.assertTrue(level.getBlockState(origin.offset(dx, 0, 0)).isAir(),
                    "Expected air gap at dx=" + dx + " between standalone machines");
        }
        helper.assertFalse(level.getBlockState(origin.offset(ShowcaseWorldBuilderSC.MACHINE_STEP, 0, 0)).isAir(),
                "Missing second LV machine at step=" + ShowcaseWorldBuilderSC.MACHINE_STEP);

        // Verify 5-block gap between ORES 5x3x5 (x=0..4) and ORES_ADV 7x3x7 (x=10..16)
        int multiZ = origin.getZ() + com.sc.energy.Tier.values().length
                * ShowcaseWorldBuilderSC.TIER_ROW_STEP_Z + 4;
        for (int dx = 5; dx < 5 + ShowcaseWorldBuilderSC.MULTIBLOCK_GAP; dx++) {
            helper.assertTrue(level.getBlockState(new BlockPos(origin.getX() + dx, origin.getY(), multiZ)).isAir(),
                    "Expected 5-block air gap between multiblocks at dx=" + dx);
        }

        // Verify ORES controller is formed, OFF, and 100% filled (9/9 machines)
        BlockPos oresCtrl = new BlockPos(origin.getX() + 2, origin.getY() + 1, multiZ);
        helper.assertTrue(
                level.getBlockEntity(oresCtrl) instanceof com.sc.blockentity.BlockEntityFactoryControllerSC ctl
                        && ctl.isFormed() && !ctl.isPowerOn() && ctl.getStations().size() == 9,
                "ORES showcase controller must be formed, OFF, and 9/9 filled at " + oresCtrl
        );

        // Verify factory fluid hatch syncs ControllerPos to clients AND connects visually to a pipe bundle
        BlockPos hatchPos = oresCtrl.east();
        helper.assertTrue(
                level.getBlockEntity(hatchPos) instanceof com.sc.block.BlockFactoryPartSC.HatchBlockEntity hatch
                        && hatch.getUpdatePacket() != null
                        && hatch.getUpdateTag(level.registryAccess()).contains("ControllerPos"),
                "Factory fluid hatch must sync ControllerPos to client via getUpdateTag/getUpdatePacket"
        );
        BlockPos pipePos = hatchPos.north();
        level.setBlock(pipePos, SCContent3.CONDUIT_BUNDLE.get().defaultBlockState(), 3);
        var bundle = (BlockEntityConduitBundleSC) level.getBlockEntity(pipePos);
        helper.assertTrue(bundle != null && bundle.addPipe(PipeType.PTFE), "Failed to add PTFE pipe to bundle");
        helper.assertTrue(
                bundle.isVisuallyConnected(com.sc.logistics.ConduitKind.PIPE, Direction.SOUTH),
                "PTFE conduit bundle must visually connect to adjacent formed factory fluid hatch"
        );
        level.setBlock(pipePos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);

        // Verify ORES_ADV 7x5x7 is 100% filled (74 machines + 1 disposal tank = 75/75)
        int oresAdv5X = origin.getX() + (5 + 5) + 2 * (7 + 5);
        BlockPos oresAdv5Ctrl = new BlockPos(oresAdv5X + 3, origin.getY() + 1, multiZ);
        helper.assertTrue(
                level.getBlockEntity(oresAdv5Ctrl) instanceof com.sc.blockentity.BlockEntityFactoryControllerSC ctlAdv
                        && ctlAdv.isFormed() && ctlAdv.getFormedHeight() == 5
                        && ctlAdv.getStations().size() == 74 && ctlAdv.hasDisposalTank(),
                "ORES_ADV 7x5x7 must be 74 machines + disposal tank (75/75)"
        );

        // Verify ELECTRONICS_ADV 7x5x7 is 100% filled (75/75 EUV all-6-lines layout + 40 radiators)
        int mRow2Z = multiZ + 7 + ShowcaseWorldBuilderSC.MULTIBLOCK_ROW_GAP_Z;
        int elecAdv5X = origin.getX() + 3 * (7 + 5) + (5 + 5) + 2 * (7 + 5);
        BlockPos elecAdv5Ctrl = new BlockPos(elecAdv5X + 3, origin.getY() + 1, mRow2Z);
        helper.assertTrue(
                level.getBlockEntity(elecAdv5Ctrl) instanceof com.sc.blockentity.BlockEntityFactoryControllerSC ctlElec
                        && ctlElec.isFormed() && ctlElec.getFormedHeight() == 5
                        && ctlElec.getStations().size() == 75 && ctlElec.getRadiatorCount() == 40,
                "ELECTRONICS_ADV 7x5x7 must be 75/75 machines + 40 radiators"
        );

        // Verify central active Field Generator powered by Creative Generator covers entire showcase pad
        BlockPos fc = summary.fieldCenter();
        helper.assertTrue(summary.fieldActive(), "Central showcase field generator must be active");
        helper.assertTrue(
                level.getBlockEntity(fc) instanceof com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity fg
                        && fg.isFieldActive() && fg.isMobRepel() && fg.isNoSpawn()
                        && fg.getFieldMode() == com.sc.energy.FieldMode.BOX
                        && fg.containsPoint(summary.minX(), origin.getY(), summary.minZ())
                        && fg.containsPoint(summary.maxX(), origin.getY(), summary.maxZ()),
                "Central field must cover entire showcase pad and block hostile mobs"
        );
        helper.assertTrue(
                com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isHostileSpawnBlocked(
                        level, origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5),
                "Hostile mob spawning must be blocked inside showcase field"
        );
        helper.assertTrue(
                level.getBlockEntity(fc.east()) instanceof com.sc.blockentity.BlockEntityGeneratorSC cg
                        && cg.getGeneratorType() == com.sc.energy.GeneratorType.CREATIVE
                        && cg.isPowerOn(),
                "Creative generator must sit beside and power the central field generator"
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void creativeFluidGeneratorSingleAndAllFactoryReagentsModes(
            GameTestHelper helper
    ) {
        ServerLevel level = helper.getLevel();
        BlockPos genRel = new BlockPos(2, 2, 2);
        BlockPos tankRel = new BlockPos(3, 2, 2);

        helper.setBlock(genRel, SCContent3.CREATIVE_FLUID_GENERATOR.get());
        helper.setBlock(tankRel, SCContent0.TANK_STEEL.get());

        BlockPos genPos = helper.absolutePos(genRel);
        BlockPos tankPos = helper.absolutePos(tankRel);
        var gen = (com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC) level.getBlockEntity(genPos);
        var tank = (com.sc.blockentity.BlockEntityTankSC) level.getBlockEntity(tankPos);
        helper.assertTrue(gen != null && tank != null, "Missing CreativeFluidGenerator or Tank BE");

        // Must start OFF by Silicon Age standard
        helper.assertFalse(gen.isPowerOn(), "CreativeFluidGenerator must start powerOn=false");
        gen.serverTick();
        helper.assertTrue(tank.getTank().isEmpty(), "Disabled CreativeFluidGenerator must not push fluid");

        // Select Oxygen (preset 2 + OXYGEN.ordinal()) and turn ON -> fills adjacent steel tank
        int oxyPreset = 2 + com.sc.fluid.SCFluidId.OXYGEN.ordinal();
        gen.selectPreset(oxyPreset);
        gen.setPowerOn(true);
        gen.serverTick();
        helper.assertTrue(
                !tank.getTank().isEmpty()
                        && tank.getTank().getFluid().getFluid() == com.sc.fluid.SCFluids.source(com.sc.fluid.SCFluidId.OXYGEN).get()
                        && tank.getTank().getFluidAmount() == 1000,
                "Expected 1000 mB Oxygen pushed into adjacent tank, got " + tank.getTank().getFluidAmount()
        );

        // Check ALL_REAGENTS mode exposes Water + all 25 Silicon Age fluids via capability
        gen.setMode(com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC.MODE_ALL_REAGENTS);
        var cap = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, genPos, Direction.EAST);
        helper.assertTrue(cap != null && cap.getTanks() == 1 + com.sc.fluid.SCFluidId.values().length,
                "ALL_REAGENTS mode must expose 26 virtual fluid/gas tanks");
        var drainedAr = cap.drain(new net.neoforged.neoforge.fluids.FluidStack(
                com.sc.fluid.SCFluids.source(com.sc.fluid.SCFluidId.ARGON).get(), 2500),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(drainedAr.getAmount() == 2500, "Failed infinite drain of Argon in ALL_REAGENTS mode");

        // Verify handbook link coverage remains 100%
        var unbound = com.sc.registry.SCBookLinks.findUnboundRegisteredContent();
        helper.assertTrue(unbound.isEmpty(), "Unbound handbook content: " + unbound);
        helper.succeed();
    }
}
