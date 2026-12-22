package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockEnergyBankPortSC;
import com.sc.block.BlockEnergyStorageSC;
import com.sc.block.BlockTransformerSC;
import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.blockentity.BlockEntityEnergyBankPortSC;
import com.sc.blockentity.BlockEntityEnergyConverterSC;
import com.sc.blockentity.BlockEntityEnergyStorageSC;
import com.sc.blockentity.BlockEntityWirelessSC;
import com.sc.capability.SCCapabilities;
import com.sc.config.SCConfig;
import com.sc.energy.CableType;
import com.sc.energy.Tier;
import com.sc.init.SCContent2;
import com.sc.item.ItemBatterySC.BatteryTier;
import com.sc.item.ItemConverterModuleSC;
import com.sc.item.ItemEntangledCrystalSC;
import com.sc.registry.SCBookLinks;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase2GameTestsSC {

    private Phase2GameTestsSC() {
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void phase2RegistryAndBatteryAudit(GameTestHelper helper) {
        helper.assertTrue(CableType.values().length == 9, "Expected 9 cables");
        helper.assertTrue(Tier.values().length == 8, "Expected 8 energy tiers");
        helper.assertTrue(SCContent2.ENERGY_STORAGES.size() == 8, "Expected 8 storages");
        helper.assertTrue(SCContent2.CHARGE_PADS.size() == 8, "Expected 8 charge pads");
        helper.assertTrue(SCContent2.TRANSFORMERS.size() == 7, "Expected 7 transformers");
        helper.assertTrue(SCContent2.ENERGY_BANK_PORTS.size() == 8, "Expected 8 bank ports");
        helper.assertTrue(SCContent2.WIRELESS_TX.size() == 8, "Expected 8 transmitters");
        helper.assertTrue(SCContent2.WIRELESS_RX.size() == 8, "Expected 8 receivers");
        helper.assertTrue(SCContent2.BATTERIES.size() == 7, "Expected 7 batteries");
        helper.assertTrue(SCContent2.CONVERTER_MODULES.size() == 4, "Expected 4 modules");

        for (CableType cable : CableType.values()) {
            assertBlock(helper, SCContent2.cable(cable).get(), cable.id);
        }

        for (Tier tier : Tier.values()) {
            String suffix = tier.name().toLowerCase(Locale.ROOT);
            assertBlock(helper, SCContent2.ENERGY_STORAGES.get(tier).get(),
                    "energy_storage_" + suffix);
            assertBlock(helper, SCContent2.CHARGE_PADS.get(tier).get(),
                    "charge_pad_" + suffix);
            assertBlock(helper, SCContent2.ENERGY_BANK_PORTS.get(tier).get(),
                    "energy_bank_port_" + suffix);
            assertBlock(helper, SCContent2.WIRELESS_TX.get(tier).get(),
                    "wireless_tx_" + suffix);
            assertBlock(helper, SCContent2.WIRELESS_RX.get(tier).get(),
                    "wireless_rx_" + suffix);

            if (tier != Tier.SV) {
                assertBlock(helper, SCContent2.TRANSFORMERS.get(tier).get(),
                        "transformer_" + suffix);
            }
        }

        assertBlock(helper, SCContent2.ENERGY_BANK_CASING.get(), "energy_bank_casing");
        assertBlock(helper, SCContent2.ENERGY_BANK_GLASS.get(), "energy_bank_glass");
        assertBlock(helper, SCContent2.ENERGY_BANK_CELL4.get(), "energy_bank_cell4");
        assertBlock(helper, SCContent2.ENERGY_BANK_CELL16.get(), "energy_bank_cell16");
        assertBlock(helper, SCContent2.ENERGY_BANK_CONTROLLER.get(), "energy_bank_controller");
        assertBlock(helper, SCContent2.QUANTUM_TRANSLATOR.get(), "quantum_translator");
        assertBlock(helper, SCContent2.ENERGY_CONVERTER.get(), "energy_converter");

        for (BatteryTier tier : BatteryTier.values()) {
            assertRegistered(helper, BuiltInRegistries.ITEM,
                    SCContent2.BATTERIES.get(tier).get(), tier.id());
        }

        for (ItemConverterModuleSC.Kind kind : ItemConverterModuleSC.Kind.values()) {
            assertRegistered(helper, BuiltInRegistries.ITEM,
                    SCContent2.CONVERTER_MODULES.get(kind).get(), kind.id());
        }

        assertRegistered(helper, BuiltInRegistries.ITEM,
                SCContent2.LINK_CARD.get(), "link_card");
        assertRegistered(helper, BuiltInRegistries.ITEM,
                SCContent2.ENTANGLED_CRYSTAL.get(), "entangled_crystal");
        assertRegistered(helper, BuiltInRegistries.ITEM,
                SCContent2.ENTANGLED_HALF.get(), "entangled_half");

        var unbound = SCBookLinks.findUnboundRegisteredContent();
        helper.assertTrue(unbound.isEmpty(), "Missing handbook bindings: " + unbound);

        ItemStack battery = new ItemStack(SCContent2.BATTERIES.get(BatteryTier.SV).get());
        var eu = battery.getCapability(SCCapabilities.EU_ITEM);
        helper.assertTrue(eu != null, "SV battery has no EU_ITEM capability");

        // Assumes the charge/discharge signatures used by BlockEntityEnergyStorageSC.
        // IEnergyItemSC and BatteryTier definitions were not supplied for verification.
        long amount = 10_000_000_000L;
        long charged = eu.charge(battery, amount, Tier.SV, false);
        helper.assertTrue(charged == amount,
                "SV battery accepted " + charged + " EU instead of " + amount);

        var stored = battery.getCapability(SCCapabilities.EU_ITEM);
        helper.assertTrue(stored != null, "Charged SV battery lost its capability");
        long simulated = stored.discharge(battery, amount, Tier.SV, true);
        helper.assertTrue(simulated == amount && simulated > Integer.MAX_VALUE,
                "SV battery storage truncated to " + simulated + " EU");

        long discharged = stored.discharge(battery, amount, Tier.SV, false);
        helper.assertTrue(discharged == amount,
                "SV battery discharged " + discharged + " EU instead of " + amount);
        helper.assertTrue(stored.discharge(battery, amount, Tier.SV, true) == 0L,
                "SV battery retained energy after complete discharge");

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void transformerStepsDownWithoutOvervoltingLvStorage(
            GameTestHelper helper
    ) {
        BlockPos sourcePos = new BlockPos(1, 1, 2);
        BlockPos transformerPos = new BlockPos(2, 1, 2);
        BlockPos targetPos = new BlockPos(3, 1, 2);

        var mvBlock = SCContent2.ENERGY_STORAGES.get(Tier.MV).get();
        var lvBlock = SCContent2.ENERGY_STORAGES.get(Tier.LV).get();
        var transformer = SCContent2.TRANSFORMERS.get(Tier.LV).get();

        helper.setBlock(sourcePos, mvBlock.defaultBlockState()
                .setValue(BlockEnergyStorageSC.FACING, Direction.EAST));
        helper.setBlock(transformerPos, transformer.defaultBlockState()
                .setValue(BlockTransformerSC.FACING, Direction.WEST)
                .setValue(BlockTransformerSC.STEP_UP, false));
        helper.setBlock(targetPos, lvBlock.defaultBlockState()
                .setValue(BlockEnergyStorageSC.FACING, Direction.EAST));

        var source = entity(helper, sourcePos, BlockEntityEnergyStorageSC.class);
        var trBe = entity(helper, transformerPos, com.sc.blockentity.BlockEntityTransformerSC.class);
        var target = entity(helper, targetPos, BlockEntityEnergyStorageSC.class);
        helper.assertTrue(!trBe.isPowerOn(), "Transformer must be OFF by default when placed");
        source.setPowerOn(true);
        trBe.setPowerOn(true);
        target.setPowerOn(true);
        source.setEnergyStoredDirect(10_000L);

        helper.assertTrue(target.getEnergyStored() == 0L, "LV storage must start empty");

        helper.runAfterDelay(10, () -> {
            helper.assertTrue(helper.getBlockState(targetPos).is(lvBlock),
                    "LV storage exploded or disappeared");
            helper.assertTrue(helper.getBlockState(transformerPos).is(transformer),
                    "LV-MV transformer disappeared");

            var liveTarget = entity(helper, targetPos, BlockEntityEnergyStorageSC.class);
            helper.assertTrue(liveTarget == target, "LV storage was replaced");
            helper.assertTrue(liveTarget.getEnergyStored() > 0L,
                    "LV storage received no stepped-down EU");
            helper.assertTrue(source.getEnergyStored() < 10_000L,
                    "MV storage supplied no energy");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void multiblockEnergyBankForms3x3x3AndHolds64BitBillions(
            GameTestHelper helper
    ) {
        BlockPos controllerPos = new BlockPos(2, 2, 1);
        BlockPos inputPos = new BlockPos(1, 2, 2);
        BlockPos outputPos = new BlockPos(3, 2, 2);
        var port = SCContent2.ENERGY_BANK_PORTS.get(Tier.SV).get();

        for (BlockPos pos : BlockPos.betweenClosed(
                new BlockPos(1, 1, 1), new BlockPos(3, 3, 3))) {
            int boundaries = (pos.getX() == 2 ? 0 : 1)
                    + (pos.getY() == 2 ? 0 : 1)
                    + (pos.getZ() == 2 ? 0 : 1);

            if (boundaries >= 2) {
                helper.setBlock(pos, SCContent2.ENERGY_BANK_CASING.get());
            } else if (boundaries == 0) {
                helper.setBlock(pos, SCContent2.ENERGY_BANK_CELL16.get());
            } else if (pos.equals(controllerPos)) {
                helper.setBlock(pos, SCContent2.ENERGY_BANK_CONTROLLER.get());
            } else if (pos.equals(inputPos) || pos.equals(outputPos)) {
                helper.setBlock(pos, port.defaultBlockState()
                        .setValue(BlockEnergyBankPortSC.OUT, pos.equals(outputPos)));
            } else {
                helper.setBlock(pos, SCContent2.ENERGY_BANK_GLASS.get());
            }
        }

        var controller = entity(helper, controllerPos, BlockEntityEnergyBankControllerSC.class);
        var input = entity(helper, inputPos, BlockEntityEnergyBankPortSC.class);
        var output = entity(helper, outputPos, BlockEntityEnergyBankPortSC.class);

        controller.setEnergyDirect(5_000_000_000L);
        input.setEnergyStoredDirect(100_000L);
        helper.assertTrue(input.getPortEnergy() == 100_000L, "Failed to prefill IN port");
        helper.assertTrue(output.getPortEnergy() == 0L, "OUT port must start empty");

        helper.runAfterDelay(10, () -> {
            helper.assertTrue(controller.isFormed(),
                    "Bank formation failed, reason=" + controller.getBadReason()
                            + ", position=" + controller.getBadPos());
            helper.assertTrue(controller.getSize() == 3, "Expected a 3x3x3 bank");
            helper.assertTrue(controller.getCapacity() == 16_000_000_000L,
                    "Incorrect bank capacity: " + controller.getCapacity());
            helper.assertTrue(controller.getPortsIn() == 1 && controller.getPortsOut() == 1,
                    "Expected one IN port and one OUT port");
            helper.assertTrue(input.getPortEnergy() < 100_000L, "IN port supplied no EU");
            helper.assertTrue(output.getPortEnergy() > 0L, "OUT port received no EU");
            helper.assertTrue(controller.getEnergy() > Integer.MAX_VALUE,
                    "Bank energy truncated: " + controller.getEnergy());
            helper.assertTrue(controller.getEnergy() + input.getPortEnergy()
                            + output.getPortEnergy() == 5_000_100_000L,
                    "Energy bank violated EU conservation");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void wirelessLinkAndQuantumTranslatorTransferEu(GameTestHelper helper) {
        BlockPos txPos = new BlockPos(1, 1, 1);
        BlockPos rxPos = new BlockPos(3, 1, 1);
        BlockPos givingPos = new BlockPos(1, 2, 1);
        BlockPos receivingPos = new BlockPos(3, 2, 1);

        helper.setBlock(txPos, SCContent2.WIRELESS_TX.get(Tier.LV).get());
        helper.setBlock(rxPos, SCContent2.WIRELESS_RX.get(Tier.LV).get());
        helper.setBlock(givingPos, SCContent2.QUANTUM_TRANSLATOR.get());
        helper.setBlock(receivingPos, SCContent2.QUANTUM_TRANSLATOR.get());

        var tx = entity(helper, txPos, BlockEntityWirelessSC.class);
        var rx = entity(helper, rxPos, BlockEntityWirelessSC.class);
        var giving = entity(helper, givingPos, BlockEntityWirelessSC.class);
        var receiving = entity(helper, receivingPos, BlockEntityWirelessSC.class);

        tx.setPowerOn(true);
        rx.setPowerOn(true);
        giving.setPowerOn(true);
        receiving.setPowerOn(true);
        giving.setGiving(true);
        receiving.setGiving(false);

        // Wait for onLoad() to assign and register wireless node IDs.
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(tx.getNodeId() != 0L && rx.getNodeId() != 0L,
                    "Wireless nodes were not registered");
            BlockEntityWirelessSC.link(tx, rx);
            helper.assertTrue(tx.isLinkedTo(rx), "Wireless link failed");

            tx.setEnergyStoredDirect(2_000L);
            giving.setEnergyStoredDirect(50_000L);

            var half = SCContent2.ENTANGLED_HALF.get();
            long pairId = (helper.getLevel().random.nextLong() & Long.MAX_VALUE) | 1L;
            giving.getSlotInventory().setStackInSlot(0,
                    ItemEntangledCrystalSC.createHalf(half, pairId, 1));
            receiving.getSlotInventory().setStackInSlot(0,
                    ItemEntangledCrystalSC.createHalf(half, pairId, 2));

            helper.runAfterDelay(10, () -> {
                try {
                    helper.assertTrue(rx.getEnergyStored() > 0L,
                            "Wireless transfer failed, TX status=" + tx.getStatus());
                    helper.assertTrue(receiving.getEnergyStored() > 0L,
                            "Quantum transfer failed, status=" + giving.getStatus());
                    helper.assertTrue(giving.isLinkedTo(receiving),
                            "Quantum translators did not establish a mutual link");
                } finally {
                    giving.getSlotInventory().setStackInSlot(0, ItemStack.EMPTY);
                    receiving.getSlotInventory().setStackInSlot(0, ItemStack.EMPTY);
                    giving.setPaused(true);
                    receiving.setPaused(true);
                }
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void energyConverterConvertsEuAndFeWithoutInfiniteLoop(
            GameTestHelper helper
    ) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, SCContent2.ENERGY_CONVERTER.get());
        var converter = entity(helper, pos, BlockEntityEnergyConverterSC.class);

        converter.setPowerOn(true);
        converter.setConversionDir(BlockEntityEnergyConverterSC.DIR_EU_TO_FE);
        converter.setEnergyStoredDirect(10_000L);
        converter.setFeStoredDirect(0L);

        helper.assertTrue(converter.effectiveLossPercent() > 0,
                "Strict conversion loss requires a positive configured loss");

        helper.runAfterDelay(5, () -> {
            long feProduced = converter.getFeStored();
            long euSpent = 10_000L - converter.getEnergyStored();
            double ratio = SCConfig.converterFePerEu();

            helper.assertTrue(feProduced > 0L, "EU-to-FE conversion produced no FE");
            helper.assertTrue(feProduced < Math.round(10_000L * ratio),
                    "FE output exceeded the initial EU equivalent");
            helper.assertTrue(euSpent > 0L && feProduced < euSpent * ratio,
                    "EU-to-FE conversion applied no loss");

            converter.setConversionDir(BlockEntityEnergyConverterSC.DIR_FE_TO_EU);
            converter.setEnergyStoredDirect(0L);
            helper.assertTrue(converter.getFeStored() == feProduced,
                    "Switching direction changed the FE buffer");

            helper.runAfterDelay(5, () -> {
                long recovered = converter.getEnergyStored();
                long feSpent = feProduced - converter.getFeStored();

                helper.assertTrue(recovered > 0L && recovered < 10_000L,
                        "Invalid round-trip EU output: " + recovered);
                helper.assertTrue(feSpent > 0L && recovered * ratio < feSpent,
                        "FE-to-EU conversion applied no loss");
                helper.assertTrue(recovered * ratio + converter.getFeStored()
                                < euSpent * ratio,
                        "Round trip preserved or created energy");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void energyBankCanonPortTiersHistoryLookupAndAllSizes(GameTestHelper helper) {
        var level = helper.getLevel();
        var casing = SCContent2.ENERGY_BANK_CASING.get();
        var glass = SCContent2.ENERGY_BANK_GLASS.get();
        var cell4 = SCContent2.ENERGY_BANK_CELL4.get();
        var cell16 = SCContent2.ENERGY_BANK_CELL16.get();
        var portHv = SCContent2.ENERGY_BANK_PORTS.get(Tier.HV).get();
        var portSv = SCContent2.ENERGY_BANK_PORTS.get(Tier.SV).get();

        // Build 3x3x3 Energy Bank with mixed HV IN port + SV OUT port + 16B cell
        BlockPos o = new BlockPos(2, 2, 2);
        BlockPos ctrlPos = o.offset(1, 1, 0);
        BlockPos inPos = o.offset(0, 1, 1);
        BlockPos outPos = o.offset(2, 1, 1);
        for (int dx = 0; dx < 3; dx++) {
            for (int dy = 0; dy < 3; dy++) {
                for (int dz = 0; dz < 3; dz++) {
                    BlockPos p = o.offset(dx, dy, dz);
                    int b = (dx == 0 || dx == 2 ? 1 : 0)
                            + (dy == 0 || dy == 2 ? 1 : 0)
                            + (dz == 0 || dz == 2 ? 1 : 0);
                    if (b >= 2) helper.setBlock(p, casing);
                    else if (b == 0) helper.setBlock(p, cell16);
                    else if (p.equals(ctrlPos)) helper.setBlock(p, SCContent2.ENERGY_BANK_CONTROLLER.get());
                    else if (p.equals(inPos)) helper.setBlock(p, portHv.defaultBlockState().setValue(BlockEnergyBankPortSC.OUT, false));
                    else if (p.equals(outPos)) helper.setBlock(p, portSv.defaultBlockState().setValue(BlockEnergyBankPortSC.OUT, true));
                    else helper.setBlock(p, glass);
                }
            }
        }

        var ctrl = entity(helper, ctrlPos, BlockEntityEnergyBankControllerSC.class);
        var inPort = entity(helper, inPos, BlockEntityEnergyBankPortSC.class);
        var outPort = entity(helper, outPos, BlockEntityEnergyBankPortSC.class);
        ctrl.scan(level);

        helper.assertTrue(ctrl.isFormed() && ctrl.getSize() == 3, "3x3x3 Energy Bank must form");
        helper.assertTrue(ctrl.getCapacity() == 16_000_000_000L, "1x 16B cell must give 16B EU capacity");
        helper.assertTrue(ctrl.getBigCells() == 1 && ctrl.getSmallCells() == 0, "Expected 1 big cell");
        helper.assertTrue(ctrl.getPortTierPacked(Tier.HV.ordinal()) == 1, "Expected 1 HV IN port");
        helper.assertTrue(ctrl.getPortTierPacked(Tier.SV.ordinal()) == (1 << 16), "Expected 1 SV OUT port");

        // Any block of the formed bank resolves back to its controller (for right-click GUI & CTM)
        helper.assertTrue(BlockEntityEnergyBankControllerSC.findFormedControllerContaining(
                level, helper.absolutePos(o)) == ctrl, "Corner casing must resolve formed controller");
        helper.assertTrue(BlockEntityEnergyBankControllerSC.findFormedControllerContaining(
                level, helper.absolutePos(o.offset(1, 2, 1))) == ctrl, "Top glass must resolve formed controller");
        helper.assertTrue(BlockEntityEnergyBankControllerSC.findFormedControllerContaining(
                level, helper.absolutePos(o.offset(1, 1, 1))) == ctrl, "Interior cell must resolve formed controller");
        helper.assertTrue(BlockEntityEnergyBankControllerSC.findFormedControllerContaining(
                level, helper.absolutePos(inPos)) == ctrl, "Port must resolve formed controller");

        // Feed energy through IN port & drain through OUT port -> verify 60s history + comparator
        ctrl.setEnergyDirect(8_000_000_000L); // 50% -> comparator ~ 7
        helper.assertTrue(ctrl.getComparatorOutput() == 7, "50% charge must output comparator 7, got " + ctrl.getComparatorOutput());
        inPort.bankPut(2_048L);
        for (int t = 0; t < 25; t++) {
            BlockEntityEnergyBankControllerSC.serverTick(level, helper.absolutePos(ctrlPos),
                    level.getBlockState(helper.absolutePos(ctrlPos)), ctrl);
        }
        helper.assertTrue(outPort.getPortEnergy() > 0L, "OUT port must draw energy from Energy Bank");
        helper.assertTrue(ctrl.getNowOut() > 0L, "1-second flow history must record outflow EU/t");

        // Break one glass -> bank disbands cleanly WITHOUT losing stored energy
        long savedEu = ctrl.getEnergy();
        helper.setBlock(o.offset(1, 2, 1), net.minecraft.world.level.block.Blocks.AIR);
        ctrl.scan(level);
        helper.assertTrue(!ctrl.isFormed() && ctrl.getEnergy() == savedEu && ctrl.getBadReason() == com.sc.energy.EnergyBankMathSC.R_FACE,
                "Disbanded bank must keep energy and report R_FACE");

        // Swap interior cell to 4B + restore glass -> reforms with 4B capacity while preserving excess energy for discharge
        helper.setBlock(o.offset(1, 1, 1), cell4);
        helper.setBlock(o.offset(1, 2, 1), glass);
        ctrl.scan(level);
        helper.assertTrue(ctrl.isFormed() && ctrl.getCapacity() == 4_000_000_000L && ctrl.getEnergy() == savedEu,
                "Reformed 4B bank must keep excess energy available for discharge");
        helper.succeed();
    }

    private static <T extends BlockEntity> T entity(
            GameTestHelper helper, BlockPos pos, Class<T> type
    ) {
        var be = helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        helper.assertTrue(type.isInstance(be),
                "Expected " + type.getSimpleName() + " at " + pos);
        return type.cast(be);
    }

    private static void assertBlock(GameTestHelper helper, Block block, String path) {
        assertRegistered(helper, BuiltInRegistries.BLOCK, block, path);
        assertRegistered(helper, BuiltInRegistries.ITEM, block.asItem(), path);
    }

    private static <T> void assertRegistered(
            GameTestHelper helper, Registry<T> registry, T value, String path
    ) {
        var id = SiliconAgeMod.id(path);
        helper.assertTrue(value != null && registry.containsKey(id)
                        && registry.get(id) == value && id.equals(registry.getKey(value)),
                "Missing or mismatched registry entry: " + id);
    }
}
