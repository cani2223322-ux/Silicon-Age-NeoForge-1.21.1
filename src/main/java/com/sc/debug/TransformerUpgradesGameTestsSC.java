package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFieldGeneratorSC;
import com.sc.block.BlockTransformerSC;
import com.sc.blockentity.BlockEntityCrusherSC;
import com.sc.blockentity.BlockEntityEnergyConverterSC;
import com.sc.blockentity.BlockEntityEnergyStorageSC;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.blockentity.BlockEntityMachineSC;
import com.sc.blockentity.BlockEntityTransformerSC;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent4;
import com.sc.init.SCContent5;
import com.sc.init.SCContent6;
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.machine.UpgradeType;
import com.sc.menu.TransformerMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * End-to-end GameTests for UpgradeType.TRANSFORMER and UpgradeType.UNIVERSAL_TRANSFORMER:
 * - Step-by-step input tier elevation (LV -> MV -> HV -> EV -> IV -> QV -> XV -> SV)
 * - Overvoltage explosion without transformer upgrade vs safe high-voltage operation with it
 * - Single UNIVERSAL_TRANSFORMER allowing direct SV (131072 EU/t) connection into LV machines,
 *   storages, converters, field generators, and factory controllers without intermediate transformers
 * - Generator output tier ceiling (XV) and storage output safety under UNIVERSAL_TRANSFORMER
 */
@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class TransformerUpgradesGameTestsSC {

    private TransformerUpgradesGameTestsSC() {
    }

    private static ItemStack transformerStack(int count) {
        return new ItemStack(SCContent0.UPGRADES.get(UpgradeType.TRANSFORMER).get(), count);
    }

    private static ItemStack universalStack(int count) {
        return new ItemStack(SCContent0.UPGRADES.get(UpgradeType.UNIVERSAL_TRANSFORMER).get(), count);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void transformerUpgradeStepsUpInputTierAndPreventsExplosion(GameTestHelper h) {
        BlockPos crusherPos = new BlockPos(1, 2, 1);
        h.setBlock(crusherPos, SCContent0.CRUSHER.get());
        BlockEntityCrusherSC crusher = h.getBlockEntity(crusherPos);
        if (crusher == null) {
            h.fail("Crusher BE missing");
            return;
        }
        crusher.setPowerOn(true);

        // 0 transformer upgrades: base LV (32 EU/t)
        if (crusher.inputTier() != Tier.LV || crusher.acceptsAnyVoltage()) {
            h.fail("Expected LV inputTier with 0 upgrades, got " + crusher.inputTier());
            return;
        }

        // 1 transformer upgrade -> MV (128 EU/t)
        crusher.getUpgradeInventory().setStackInSlot(0, transformerStack(1));
        if (crusher.inputTier() != Tier.MV) {
            h.fail("Expected MV with 1 transformer, got " + crusher.inputTier());
            return;
        }
        long gotMv = crusher.receiveEnergy(Direction.NORTH, Tier.MV.getVoltage(), 128L, false);
        if (gotMv != 128L || crusher.isRemoved()) {
            h.fail("LV crusher with 1x Transformer failed to accept MV safely: got=" + gotMv);
            return;
        }

        // 2 transformer upgrades (stacked in 1 slot) -> HV (512 EU/t)
        crusher.getUpgradeInventory().setStackInSlot(0, transformerStack(2));
        if (crusher.inputTier() != Tier.HV) {
            h.fail("Expected HV with 2 stacked transformers, got " + crusher.inputTier());
            return;
        }
        long gotHv = crusher.receiveEnergy(Direction.NORTH, Tier.HV.getVoltage(), 512L, false);
        if (gotHv != 512L || crusher.isRemoved()) {
            h.fail("LV crusher with 2x Transformer failed to accept HV safely: got=" + gotHv);
            return;
        }

        // 3 transformer upgrades (split across slots) -> EV (2048 EU/t)
        crusher.getUpgradeInventory().setStackInSlot(0, transformerStack(2));
        crusher.getUpgradeInventory().setStackInSlot(1, transformerStack(1));
        if (crusher.inputTier() != Tier.EV) {
            h.fail("Expected EV with 3 split transformers, got " + crusher.inputTier());
            return;
        }
        long gotEv = crusher.receiveEnergy(Direction.NORTH, Tier.EV.getVoltage(), 2048L, false);
        if (gotEv <= 0L || crusher.isRemoved()) {
            h.fail("LV crusher with 3x Transformer failed to accept EV safely: got=" + gotEv);
            return;
        }

        // 7+ transformer upgrades -> clamped safely to Tier.SV without overflow
        crusher.getUpgradeInventory().setStackInSlot(0, transformerStack(10));
        if (crusher.inputTier() != Tier.SV) {
            h.fail("Expected SV ceiling with 10 transformers, got " + crusher.inputTier());
            return;
        }

        // Control check: bare LV machine without transformer explodes when fed HV (512 EU/t)
        BlockPos barePos = new BlockPos(4, 2, 1);
        h.setBlock(barePos, SCContent4.EXTRA_MACHINES.get(MachineType.ELECTRIC_FURNACE).get());
        BlockEntityMachineSC bare = h.getBlockEntity(barePos);
        if (bare == null) {
            h.fail("Bare furnace BE missing");
            return;
        }
        bare.setPowerOn(true);
        bare.receiveEnergy(Direction.NORTH, Tier.HV.getVoltage(), 512L, false);
        if (!bare.isRemoved()) {
            h.fail("Control check failed: bare LV furnace without Transformer did not explode on HV packet!");
            return;
        }

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void universalTransformerAcceptsSvLineAndRunsLvMachineEndToEnd(GameTestHelper h) {
        // Place LV Crusher, connect directly to Creative/SV high-voltage line with 1x UNIVERSAL_TRANSFORMER
        BlockPos crusherPos = new BlockPos(1, 2, 1);
        BlockPos cablePos = new BlockPos(2, 2, 1);
        BlockPos sourcePos = new BlockPos(3, 2, 1);

        h.setBlock(crusherPos, SCContent0.CRUSHER.get());
        h.setBlock(cablePos, SCContent2.EXTRA_CABLES.get(com.sc.energy.CableType.SINGULAR).get());
        h.setBlock(sourcePos, SCContent4.EXTRA_GENERATORS.get(GeneratorType.CREATIVE).get());

        BlockEntityCrusherSC crusher = h.getBlockEntity(crusherPos);
        BlockEntityGeneratorSC source = h.getBlockEntity(sourcePos);
        if (crusher == null || source == null) {
            h.fail("Missing BEs for universal transformer end-to-end test");
            return;
        }
        source.setPowerOn(true);

        // Before inserting universal transformer: overvoltage risk must be detected on XV/SV line!
        if (!crusher.isLineTooStrong()) {
            h.fail("Expected isLineTooStrong() == true before installing Universal Transformer");
            return;
        }

        // Insert 1x UNIVERSAL_TRANSFORMER -> risk vanishes, inputTier becomes SV, acceptsAnyVoltage == true
        crusher.getUpgradeInventory().setStackInSlot(0, universalStack(1));
        if (!crusher.acceptsAnyVoltage() || crusher.inputTier() != Tier.SV) {
            h.fail("Universal Transformer did not unlock acceptsAnyVoltage/SV: any="
                    + crusher.acceptsAnyVoltage() + " tier=" + crusher.inputTier());
            return;
        }
        if (crusher.isLineTooStrong()) {
            h.fail("isLineTooStrong() remained true even with Universal Transformer installed");
            return;
        }

        // Turn LV Crusher ON directly on high-voltage line, load Chalcopyrite ore, and verify real processing!
        crusher.setPowerOn(true);
        crusher.getWorkingInventory().setStackInSlot(0, new ItemStack(SCContent0.CHALCOPYRITE_ORE.get(), 1));

        // Also directly test an SV 131072 EU/t pulse on the LV crusher with Universal Transformer
        crusher.receiveEnergy(Direction.WEST, Tier.SV.getVoltage(), 131072L, false);
        if (crusher.isRemoved()) {
            h.fail("LV Crusher with Universal Transformer exploded on SV 131072 EU/t packet!");
            return;
        }

        h.runAfterDelay(160, () -> {
            if (crusher.isRemoved()) {
                h.fail("LV Crusher disappeared during SV-powered processing");
                return;
            }
            ItemStack out = crusher.getWorkingInventory().getStackInSlot(BlockEntityCrusherSC.SLOT_OUTPUT_PRIMARY);
            if (out.isEmpty() || out.getItem() != SCContent0.CRUSHED_ORE_COPPER.get() || out.getCount() < 2) {
                h.fail("LV Crusher with Universal Transformer did not finish crushing ore on HV/XV/SV line: out=" + out);
                return;
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void universalAndStandardTransformersWorkAcrossAllDeviceTypes(GameTestHelper h) {
        // 1. LV Energy Storage:
        //    - 1x Transformer raises BOTH input & output LV -> MV
        //    - 1x Universal Transformer unlocks ANY (SV) input while keeping output SAFE at LV!
        BlockPos storagePos = new BlockPos(1, 2, 1);
        h.setBlock(storagePos, SCContent2.ENERGY_STORAGES.get(Tier.LV).get());
        BlockEntityEnergyStorageSC storage = h.getBlockEntity(storagePos);
        if (storage == null) {
            h.fail("LV EnergyStorage BE missing");
            return;
        }
        storage.setPowerOn(true);
        storage.getUpgradeInventory().setStackInSlot(0, transformerStack(1));
        if (storage.inputTier() != Tier.MV || storage.outputTier() != Tier.MV) {
            h.fail("LV Storage + 1x Transformer expected MV/MV, got " + storage.inputTier() + "/" + storage.outputTier());
            return;
        }
        storage.getUpgradeInventory().setStackInSlot(0, universalStack(1));
        if (!storage.acceptsAnyVoltage() || storage.inputTier() != Tier.SV || storage.outputTier() != Tier.LV) {
            h.fail("LV Storage + Universal Transformer expected SV in / LV out, got "
                    + storage.inputTier() + "/" + storage.outputTier());
            return;
        }
        long storageAccepted = storage.receiveEnergy(Direction.UP, Tier.SV.getVoltage(), 131072L, false);
        if (storageAccepted <= 0L || storage.isRemoved()) {
            h.fail("LV Storage + Universal Transformer failed to accept SV packet safely: got=" + storageAccepted);
            return;
        }

        // 2. LV Combustion Generator:
        //    - 1x Transformer raises outputTier LV -> MV
        //    - 10x Transformer caps outputTier at XV (Tier.outputRaiseCeiling()), never SV!
        BlockPos genPos = new BlockPos(3, 2, 1);
        h.setBlock(genPos, SCContent4.EXTRA_GENERATORS.get(GeneratorType.COMBUSTION).get());
        BlockEntityGeneratorSC gen = h.getBlockEntity(genPos);
        if (gen == null) {
            h.fail("Combustion generator BE missing");
            return;
        }
        gen.getUpgradeInventory().setStackInSlot(0, transformerStack(1));
        if (gen.outputTier() != Tier.MV) {
            h.fail("LV Generator + 1x Transformer expected MV output, got " + gen.outputTier());
            return;
        }
        gen.getUpgradeInventory().setStackInSlot(0, transformerStack(10));
        if (gen.outputTier() != Tier.XV) {
            h.fail("LV Generator + 10x Transformer expected XV ceiling, got " + gen.outputTier());
            return;
        }

        // 3. Energy Converter (base HV): 1x Transformer -> EV, 1x Universal -> SV any-voltage
        BlockPos convPos = new BlockPos(5, 2, 1);
        h.setBlock(convPos, SCContent2.ENERGY_CONVERTER.get());
        BlockEntityEnergyConverterSC conv = h.getBlockEntity(convPos);
        if (conv == null) {
            h.fail("EnergyConverter BE missing");
            return;
        }
        conv.getModuleInventory().setStackInSlot(0, transformerStack(1));
        if (conv.inputTier() != Tier.EV) {
            h.fail("EnergyConverter + 1x Transformer expected EV, got " + conv.inputTier());
            return;
        }
        conv.getModuleInventory().setStackInSlot(0, universalStack(1));
        if (!conv.acceptsAnyVoltage() || conv.inputTier() != Tier.SV) {
            h.fail("EnergyConverter + Universal Transformer expected SV/any");
            return;
        }

        // 4. Field Generator + Factory Controller accept both TRANSFORMER and UNIVERSAL_TRANSFORMER
        BlockPos fieldPos = new BlockPos(1, 2, 3);
        h.setBlock(fieldPos, SCContent5.FIELD_GENERATOR.get());
        BlockFieldGeneratorSC.FieldGeneratorBlockEntity field = h.getBlockEntity(fieldPos);
        if (field == null) {
            h.fail("FieldGenerator BE missing");
            return;
        }
        field.setPowerOn(true);
        field.getUpgradeInventory().setStackInSlot(0, universalStack(1));
        if (!field.acceptsAnyVoltage() || field.inputTier() != Tier.SV) {
            h.fail("FieldGenerator + Universal Transformer expected SV/any");
            return;
        }
        field.receiveEnergy(Direction.NORTH, Tier.SV.getVoltage(), 131072L, false);
        if (field.isRemoved()) {
            h.fail("FieldGenerator + Universal Transformer exploded on SV packet");
            return;
        }

        BlockPos plantPos = new BlockPos(3, 2, 3);
        h.setBlock(plantPos, SCContent6.PLANT_BLOCKS.get(PlantKind.ORES).get(PlantPartKind.CONTROLLER).get());
        BlockEntityFactoryControllerSC plant = h.getBlockEntity(plantPos);
        if (plant == null) {
            h.fail("Ore Plant Controller BE missing");
            return;
        }
        plant.getUpgradeInventory().setStackInSlot(0, transformerStack(2));
        if (plant.inputTier() != Tier.EV) {
            h.fail("MV Ore Plant + 2x Transformer expected EV, got " + plant.inputTier());
            return;
        }
        plant.getUpgradeInventory().setStackInSlot(0, universalStack(1));
        if (!plant.acceptsAnyVoltage() || plant.inputTier() != Tier.SV) {
            h.fail("MV Ore Plant + Universal Transformer expected SV/any");
            return;
        }

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void transformerBlockSixFaceRolesAndModelData(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, SCContent2.TRANSFORMERS.get(Tier.LV).get().defaultBlockState()
                .setValue(BlockTransformerSC.FACING, Direction.NORTH)
                .setValue(BlockTransformerSC.STEP_UP, false));
        BlockEntityTransformerSC tr = h.getBlockEntity(pos);
        if (tr == null) {
            h.fail("Transformer BE missing");
            return;
        }

        // Default: NORTH is HIGH (sink in step-down), other 5 are LOW (source in step-down)
        if (tr.getSideRole(Direction.NORTH) != BlockEntityTransformerSC.ROLE_HIGH
                || tr.getSideRole(Direction.SOUTH) != BlockEntityTransformerSC.ROLE_LOW
                || !tr.isEnergySink(Direction.NORTH) || !tr.isEnergySource(Direction.SOUTH)) {
            h.fail("Default 1-HIGH/5-LOW roles mismatch");
            return;
        }

        // Customize faces: UP=HIGH, EAST=OFF, WEST=LOW
        tr.setSideRole(Direction.UP, BlockEntityTransformerSC.ROLE_HIGH);
        tr.setSideRole(Direction.EAST, BlockEntityTransformerSC.ROLE_OFF);
        if (tr.canConnectEnergy(Direction.EAST) || tr.isEnergySink(Direction.EAST) || tr.isEnergySource(Direction.EAST)) {
            h.fail("ROLE_OFF face must refuse cable connection, sink, and source");
            return;
        }
        if (!tr.isEnergySink(Direction.UP) || tr.isEnergySource(Direction.UP)) {
            h.fail("Custom ROLE_HIGH face should be sink in step-down mode");
            return;
        }

        // Verify ModelData carries packed side mask
        var md = tr.getModelData();
        Integer mask = md.get(BlockEntityTransformerSC.PROP_SIDE_MASK);
        if (mask == null
                || BlockEntityTransformerSC.unpackSideRole(mask, Direction.UP) != BlockEntityTransformerSC.ROLE_HIGH
                || BlockEntityTransformerSC.unpackSideRole(mask, Direction.EAST) != BlockEntityTransformerSC.ROLE_OFF
                || BlockEntityTransformerSC.unpackSideRole(mask, Direction.WEST) != BlockEntityTransformerSC.ROLE_LOW) {
            h.fail("Transformer ModelData mask mismatch: " + mask);
            return;
        }

        // Flip to step-up: HIGH faces become sources, LOW faces become sinks, OFF stays disconnected
        tr.setStepUp(true);
        if (!tr.isEnergySource(Direction.UP) || !tr.isEnergySink(Direction.SOUTH) || tr.canConnectEnergy(Direction.EAST)) {
            h.fail("Step-up did not invert HIGH/LOW roles properly");
            return;
        }

        // Reset sides restores default 1 HIGH (facing) / 5 LOW
        tr.resetSidesToDefault();
        if (tr.getSideRole(Direction.UP) != BlockEntityTransformerSC.ROLE_LOW
                || tr.getSideRole(Direction.EAST) != BlockEntityTransformerSC.ROLE_LOW
                || tr.getSideRole(Direction.NORTH) != BlockEntityTransformerSC.ROLE_HIGH) {
            h.fail("resetSidesToDefault did not restore 1 HIGH / 5 LOW");
            return;
        }

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void transformerBlockAmperageLimiterAndRedstoneFlip(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, SCContent2.TRANSFORMERS.get(Tier.LV).get().defaultBlockState()
                .setValue(BlockTransformerSC.FACING, Direction.WEST)
                .setValue(BlockTransformerSC.STEP_UP, false));
        BlockEntityTransformerSC tr = h.getBlockEntity(pos);
        if (tr == null) {
            h.fail("Transformer BE missing");
            return;
        }
        if (tr.isPowerOn()) {
            h.fail("Transformer must start OFF by default per Silicon Age standard");
            return;
        }
        tr.setPowerOn(true);

        // Amperage caps in step-down (LV-MV: output LV=32 EU/t)
        tr.setAmpLimit(BlockEntityTransformerSC.AMP_1);
        if (tr.effectiveAmps() != 1) {
            h.fail("Expected 1A, got " + tr.effectiveAmps());
            return;
        }
        tr.setAmpLimit(BlockEntityTransformerSC.AMP_2);
        if (tr.effectiveAmps() != 2) {
            h.fail("Expected 2A, got " + tr.effectiveAmps());
            return;
        }
        tr.setAmpLimit(BlockEntityTransformerSC.AMP_4);
        if (tr.effectiveAmps() != 4) {
            h.fail("Expected 4A, got " + tr.effectiveAmps());
            return;
        }
        tr.setAmpLimit(BlockEntityTransformerSC.AMP_MAX);
        if (tr.effectiveAmps() != 8) {
            h.fail("Expected 8A max in step-down, got " + tr.effectiveAmps());
            return;
        }

        // Redstone Mode 3 (REDSTONE_FLIP_MODE): flips step-down -> step-up when powered by redstone!
        tr.setRedstoneMode(BlockEntityTransformerSC.REDSTONE_FLIP_MODE);
        if (tr.isStepUp()) {
            h.fail("Transformer should remain step-down without redstone signal");
            return;
        }
        h.setBlock(pos.above(), Blocks.REDSTONE_BLOCK);
        if (!tr.isStepUp() || !tr.isEffectivePowerOn()) {
            h.fail("Redstone mode 3 failed to flip transformer into step-up mode while staying powered");
            return;
        }
        // In step-up with AMP_MAX, effectiveAmps should be 4
        if (tr.effectiveAmps() != 4) {
            h.fail("Expected 4A max in step-up, got " + tr.effectiveAmps());
            return;
        }

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void transformerBlockCircuitBreakerTripsInsteadOfExploding(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, SCContent2.TRANSFORMERS.get(Tier.LV).get().defaultBlockState()
                .setValue(BlockTransformerSC.FACING, Direction.NORTH)
                .setValue(BlockTransformerSC.STEP_UP, false));
        BlockEntityTransformerSC tr = h.getBlockEntity(pos);
        if (tr == null) {
            h.fail("Transformer BE missing");
            return;
        }
        tr.setPowerOn(true);

        // Default breakerEnabled = true: HV (512 EU) into LV-MV (max MV 128 EU) must trip OFF safely!
        if (!tr.isBreakerEnabled()) {
            h.fail("Expected circuit breaker enabled by default");
            return;
        }
        long accepted = tr.receiveEnergy(Direction.NORTH, Tier.HV.getVoltage(), 512L, false);
        if (accepted != 0L || tr.isRemoved()) {
            h.fail("Breaker failed to protect transformer from HV overvoltage: accepted=" + accepted + " removed=" + tr.isRemoved());
            return;
        }
        if (tr.isPowerOn() || !tr.isBreakerTripped() || tr.getTrippedTierOrd() != Tier.HV.ordinal()) {
            h.fail("Expected powerOn=false, breakerTripped=true, trippedTier=HV; got on="
                    + tr.isPowerOn() + " tripped=" + tr.isBreakerTripped() + " tierOrd=" + tr.getTrippedTierOrd());
            return;
        }

        // Resetting power clears tripped latch
        tr.setPowerOn(true);
        if (tr.isBreakerTripped() || !tr.isPowerOn()) {
            h.fail("Turning power back ON should clear breakerTripped flag");
            return;
        }

        // Live cable overvoltage test: HV Storage (facing SOUTH) -> Singular cable -> LV-MV Transformer with breaker ON
        BlockPos cablePos = pos.north();
        BlockPos srcPos = cablePos.north();
        h.setBlock(cablePos, SCContent2.EXTRA_CABLES.get(com.sc.energy.CableType.SINGULAR).get());
        h.setBlock(srcPos, SCContent2.ENERGY_STORAGES.get(Tier.HV).get().defaultBlockState()
                .setValue(com.sc.block.BlockEnergyStorageSC.FACING, Direction.SOUTH));
        BlockEntityEnergyStorageSC hvSrc = h.getBlockEntity(srcPos);
        if (hvSrc == null) {
            h.fail("HV Storage missing");
            return;
        }
        hvSrc.setPowerOn(true);
        hvSrc.receiveEnergy(Direction.UP, Tier.HV.getVoltage(), 4096L, false);

        h.runAfterDelay(10, () -> {
            if (tr.isRemoved() || !tr.isBreakerTripped() || tr.isPowerOn()) {
                h.fail("Live HV cable did not safely trip breaker: removed=" + tr.isRemoved()
                        + " tripped=" + tr.isBreakerTripped() + " on=" + tr.isPowerOn());
                return;
            }
            // Remove HV source before testing breaker-disabled direct overvoltage explosion
            h.setBlock(srcPos, Blocks.AIR);
            h.setBlock(cablePos, Blocks.AIR);
            tr.setPowerOn(true);
            tr.setBreakerEnabled(false);
            tr.receiveEnergy(Direction.NORTH, Tier.HV.getVoltage(), 512L, false);
            if (!tr.isRemoved()) {
                h.fail("Transformer with circuit breaker DISABLED should explode on HV overvoltage!");
                return;
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void transformerPersistsSidesAndSyncsMenuOnReopen(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        // HV <-> MV transformer (lowTier = MV, highTier = HV)
        h.setBlock(pos, SCContent2.TRANSFORMERS.get(Tier.MV).get().defaultBlockState()
                .setValue(BlockTransformerSC.FACING, Direction.EAST)
                .setValue(BlockTransformerSC.STEP_UP, false));
        BlockEntityTransformerSC tr = h.getBlockEntity(pos);
        if (tr == null) {
            h.fail("HV-MV Transformer BE missing");
            return;
        }

        // Customize 6 faces, amperage, breaker, redstone mode 3
        tr.setSideRole(Direction.UP, BlockEntityTransformerSC.ROLE_HIGH);
        tr.setSideRole(Direction.WEST, BlockEntityTransformerSC.ROLE_OFF);
        tr.setSideRole(Direction.EAST, BlockEntityTransformerSC.ROLE_LOW);
        tr.setAmpLimit(BlockEntityTransformerSC.AMP_2);
        tr.setRedstoneMode(BlockEntityTransformerSC.REDSTONE_FLIP_MODE);

        // Verify client sync tag (getUpdateTag -> handleUpdateTag) preserves everything
        var reg = h.getLevel().registryAccess();
        CompoundTag syncTag = tr.getUpdateTag(reg);
        BlockEntityTransformerSC copy = new BlockEntityTransformerSC(
                SCContent2.TRANSFORMER_BE.get(), h.absolutePos(pos), tr.getBlockState()
        );
        copy.handleUpdateTag(syncTag, reg);
        if (copy.getSideRole(Direction.UP) != BlockEntityTransformerSC.ROLE_HIGH
                || copy.getSideRole(Direction.WEST) != BlockEntityTransformerSC.ROLE_OFF
                || copy.getSideRole(Direction.EAST) != BlockEntityTransformerSC.ROLE_LOW
                || copy.getAmpLimit() != BlockEntityTransformerSC.AMP_2
                || copy.getRedstoneMode() != BlockEntityTransformerSC.REDSTONE_FLIP_MODE) {
            h.fail("UpdateTag round-trip lost transformer face roles or settings!");
            return;
        }

        // Verify opening a brand-new TransformerMenu immediately shows HV <-> MV and saved sides
        var mockPlayer = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        TransformerMenu menu = new TransformerMenu(
                SCContent2.TRANSFORMER_MENU.get(), 1, mockPlayer.getInventory(), tr
        );
        if (menu.getSyncedLowTier() != Tier.MV || menu.getSyncedHighTier() != Tier.HV) {
            h.fail("Reopened TransformerMenu showed wrong tier: " + menu.getSyncedHighTier() + " <-> " + menu.getSyncedLowTier());
            return;
        }
        if (menu.getSyncedSideRole(Direction.UP) != BlockEntityTransformerSC.ROLE_HIGH
                || menu.getSyncedSideRole(Direction.WEST) != BlockEntityTransformerSC.ROLE_OFF
                || menu.getSyncedSideRole(Direction.EAST) != BlockEntityTransformerSC.ROLE_LOW
                || menu.getSyncedAmpLimit() != BlockEntityTransformerSC.AMP_2
                || menu.isSyncedPowerOn()) {
            h.fail("Reopened TransformerMenu did not preserve saved side roles or settings!");
            return;
        }

        h.succeed();
    }
}
