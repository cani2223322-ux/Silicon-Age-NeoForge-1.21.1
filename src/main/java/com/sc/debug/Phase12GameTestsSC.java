package com.sc.debug;

import com.sc.SiliconAgeMod;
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
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase12GameTestsSC {
    private Phase12GameTestsSC() {}

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void adAstraSpaceSuitCommonSiliconCircuitAndCuriosTagsPopulated(GameTestHelper helper) {
        ItemStack exoHelmet = new ItemStack(SCContent7.armor(ArmorSuit.EXO, ArmorItem.Type.HELMET).get());
        ItemStack exoChest = new ItemStack(SCContent7.armor(ArmorSuit.EXO, ArmorItem.Type.CHESTPLATE).get());
        ItemStack singularBoots = new ItemStack(SCContent7.armor(ArmorSuit.SINGULAR, ArmorItem.Type.BOOTS).get());
        ItemStack nanoHelmet = new ItemStack(SCContent7.armor(ArmorSuit.NANO, ArmorItem.Type.HELMET).get());

        helper.assertTrue(exoHelmet.is(SCPhase12DataGen.AD_ASTRA_SPACE_SUITS),
                "Exo helmet must have ad_astra:space_suit_items tag");
        helper.assertTrue(exoChest.is(SCPhase12DataGen.AD_ASTRA_JET_SUITS),
                "Exo chestplate must have ad_astra:jet_suit_items tag");
        helper.assertTrue(singularBoots.is(SCPhase12DataGen.AD_ASTRA_HEAT_RESISTANT)
                        && singularBoots.is(SCPhase12DataGen.AD_ASTRA_FREEZE_RESISTANT),
                "Singular armor must have Ad Astra freeze and heat resistance tags");
        helper.assertFalse(nanoHelmet.is(SCPhase12DataGen.AD_ASTRA_SPACE_SUITS),
                "Early Nano suit must not be tagged as sealed space suit");

        ItemStack wafer = new ItemStack(SCContent1.siliconItem(SiliconMaterial.SI_WAFER).get());
        ItemStack controller = new ItemStack(SCContent1.siliconItem(SiliconMaterial.CONTROLLER).get());
        ItemStack matrix = new ItemStack(SCContent1.siliconItem(SiliconMaterial.SINGULAR_MATRIX).get());
        helper.assertTrue(wafer.is(SCPhase12DataGen.C_SILICON), "Silicon wafer must have #c:silicon tag for AE2/mods");
        helper.assertTrue(controller.is(SCPhase12DataGen.C_CIRCUITS_ADVANCED), "Controller must have #c:circuits/advanced");
        helper.assertTrue(matrix.is(SCPhase12DataGen.C_CIRCUITS_ULTIMATE), "Singular Matrix must have #c:circuits/ultimate");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void jadeTelemetryInspectorAndCatalystMappingWorkWithoutOptionalModsLoaded(GameTestHelper helper) {
        for (MachineType type : MachineType.values()) {
            helper.assertTrue(SCCompatInspector.blockForMachine(type) != null,
                    "Missing JEI/EMI catalyst block for MachineType " + type);
        }
        helper.assertFalse(SCCompatInspector.plantControllersFor(MachineType.CRUSHER).isEmpty(),
                "Crusher must map to Ore Processing Multiblock Plant controllers");
        helper.assertFalse(SCCompatInspector.plantControllersFor(MachineType.EUV_LITHOGRAPH).isEmpty(),
                "EUV Lithograph must map to Advanced Electronics Multiblock Plant controller");

        ServerLevel level = helper.getLevel();
        BlockPos genPos = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos bundlePos = helper.absolutePos(new BlockPos(2, 2, 1));

        level.setBlockAndUpdate(genPos, SCContent0.SOLID_FUEL_GENERATOR.get().defaultBlockState());
        BlockEntitySolidFuelGeneratorSC gen = (BlockEntitySolidFuelGeneratorSC) level.getBlockEntity(genPos);
        gen.setEnergyStoredDirect(2_400L);

        CompoundTag genTag = new CompoundTag();
        SCCompatInspector.populateServerTag(genTag, level, genPos, gen);
        var genLines = SCCompatInspector.buildTooltipLines(genTag);
        helper.assertTrue(genLines.stream().anyMatch(c -> c.getString().contains("2400 / 3200") && c.getString().contains("[LV]")),
                "Jade telemetry lines must display stored EU and tier, got: " + genLines);

        level.setBlockAndUpdate(bundlePos, SCContent3.CONDUIT_BUNDLE.get().defaultBlockState());
        BlockEntityConduitBundleSC bundle = (BlockEntityConduitBundleSC) level.getBlockEntity(bundlePos);
        bundle.addCable(CableType.TUNGSTEN);
        bundle.addPipe(PipeType.PTFE);

        CompoundTag bundleTag = new CompoundTag();
        SCCompatInspector.populateServerTag(bundleTag, level, bundlePos, bundle);
        var bundleLines = SCCompatInspector.buildTooltipLines(bundleTag);
        helper.assertTrue(bundleLines.stream().anyMatch(c -> c.getString().contains("EU(TUNGSTEN)") && c.getString().contains("Fluid(PTFE)")),
                "Jade telemetry lines must display Conduit Bundle channels, got: " + bundleLines);
        helper.succeed();
    }
}
