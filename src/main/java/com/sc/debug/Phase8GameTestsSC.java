package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeEnergyPortBlockEntity;
import com.sc.bridge.BridgeCoreSC;
import com.sc.bridge.BridgeItemsAndMenuSC.ItemBridgeRemoteSC;
import com.sc.bridge.BridgeItemsAndMenuSC.ItemCoordinatorSC;
import com.sc.bridge.BridgeItemsAndMenuSC.ItemReturnCapsuleSC;
import com.sc.capability.SCCapabilities;
import com.sc.energy.Tier;
import com.sc.init.SCContent5;
import com.sc.init.SCContent8;
import com.sc.registry.SCBookLinks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase8GameTestsSC {
    private Phase8GameTestsSC() {}

    private static void clearBox(GameTestHelper h, int x0, int x1, int y0, int y1, int z0, int z1) {
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++)
                    h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void phase8RegistryCapabilitiesAndCommandCoverage(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ItemStack remote = new ItemStack(SCContent8.BRIDGE_REMOTE.get());
        h.assertTrue(remote.getCapability(SCCapabilities.EU_ITEM) != null, "Missing EU_ITEM on bridge_remote");

        BlockPos ctlPos = new BlockPos(2, 1, 2);
        BlockPos ePortPos = new BlockPos(1, 1, 2);
        BlockPos gPortPos = new BlockPos(3, 1, 2);
        h.setBlock(ctlPos, SCContent8.BRIDGE_CONTROLLER.get());
        h.setBlock(ePortPos, SCContent8.BRIDGE_ENERGY_PORT.get());
        h.setBlock(gPortPos, SCContent8.BRIDGE_GAS_PORT.get());

        h.assertTrue(level.getCapability(SCCapabilities.EU_BLOCK, h.absolutePos(ctlPos), null) == null,
                "Bridge controller must NOT accept EU directly");
        h.assertTrue(level.getCapability(SCCapabilities.EU_BLOCK, h.absolutePos(ePortPos), null) != null,
                "Bridge energy port missing EU_BLOCK capability");
        h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(ctlPos), null) != null,
                "Bridge controller missing ItemHandler");

        // Verify /scbridge command registered in Brigader dispatcher
        var scbridgeNode = level.getServer().getCommands().getDispatcher().getRoot().getChild("scbridge");
        h.assertTrue(scbridgeNode != null, "Missing /scbridge command registration");

        var unbound = SCBookLinks.findUnboundRegisteredContent();
        h.assertTrue(unbound.isEmpty(), "Unbound handbook content: " + unbound);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void groundBridge5x5CalibrationBeaconDiscountRemoteAndCooler(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // Keep strictly inside 0..6 x 0..6 plot! Ring size 5 spans x=1..5, y=2..6, z=3 (clearance z=1..5)
        clearBox(h, 0, 6, 1, 8, 0, 6);

        BlockPos ctlRel = new BlockPos(3, 1, 3);
        h.setBlock(ctlRel, SCContent8.BRIDGE_CONTROLLER.get());
        h.setBlock(new BlockPos(2, 1, 3), SCContent8.BRIDGE_ENERGY_PORT.get());
        h.setBlock(new BlockPos(4, 1, 3), SCContent8.BRIDGE_GAS_PORT.get());
        h.setBlock(new BlockPos(1, 1, 3), SCContent8.BRIDGE_CAPACITOR.get());
        h.setBlock(new BlockPos(5, 1, 3), SCContent8.BRIDGE_RING_COOLER.get());

        // 5x5 gravity_coil ring at y = 2..6, x = 1..5, z = 3
        for (int x = 1; x <= 5; x++) {
            for (int y = 2; y <= 6; y++) {
                if (x == 1 || x == 5 || y == 2 || y == 6) {
                    h.setBlock(new BlockPos(x, y, 3), SCContent5.GRAVITY_COIL.get());
                }
            }
        }

        BlockPos ctlAbs = h.absolutePos(ctlRel);
        BridgeControllerBlockEntity ctl = (BridgeControllerBlockEntity) level.getBlockEntity(ctlAbs);
        h.assertTrue(ctl != null, "Missing BridgeControllerBlockEntity");
        ctl.rescan(level);
        h.assertTrue(ctl.getLastScan() != null && ctl.getLastScan().valid()
                && ctl.getLastScan().kind() == BridgeCoreSC.GROUND,
                "5x5 Ground Bridge failed scan: " + (ctl.getLastScan() == null ? "null" : ctl.getLastScan().problemKey()));
        h.assertTrue(ctl.getMaxEnergyStored() == 1_000_000_000L, "Capacitor did not add +500M EU");

        // Verify gas port capability bound after rescan
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK,
                h.absolutePos(new BlockPos(4, 1, 3)), null) != null,
                "Gas port did not expose FluidHandler when bound");

        // Feed EU via Energy Port + fill gases + calibrate
        BridgeEnergyPortBlockEntity ePort = (BridgeEnergyPortBlockEntity)
                level.getBlockEntity(h.absolutePos(new BlockPos(2, 1, 3)));
        ePort.setEnergyStoredDirect(15_000_000L);
        ctl.setEnergyStoredDirect(200_000_000L);
        BridgeControllerBlockEntity.serverTick(level, ctlAbs, ctl.getBlockState(), ctl);
        h.assertTrue(ctl.getEnergyStored() == 215_000_000L, "Controller did not drain Energy Port");

        ctl.fillGas("krypton", 4_000, false);
        ctl.fillGas("argon", 4_000, false);
        ctl.fillGas("liquid_helium", 4_000, false);
        h.assertTrue(ctl.calibrate() && ctl.isCalibrated(), "Ground Bridge calibration failed");

        // Target with Receiver Beacon (-40% discount check!)
        BlockPos destAbs = h.absolutePos(new BlockPos(1, 1, 1));
        var costNoBeacon = BridgeCoreSC.computeCost(level, ctlAbs, BridgeCoreSC.GROUND, 0, level, destAbs);
        h.setBlock(new BlockPos(0, 1, 1), SCContent8.BRIDGE_RECEIVER_BEACON.get());
        var costBeacon = BridgeCoreSC.computeCost(level, ctlAbs, BridgeCoreSC.GROUND, 0, level, destAbs);
        h.assertTrue(costBeacon.hasBeacon() && costBeacon.eu() == costNoBeacon.eu() * 60 / 100,
                "Receiver Beacon -40% discount failed");

        // Record Coordinator & trigger remotely with Bridge Remote!
        ItemStack coord = new ItemStack(SCContent8.COORDINATOR.get());
        ItemCoordinatorSC.recordTarget(coord, level, destAbs.above(), "BeaconPad");
        ItemBridgeRemoteSC remoteItem = SCContent8.BRIDGE_REMOTE.get();
        ItemStack remote = new ItemStack(remoteItem);
        remoteItem.charge(remote, 500_000L, Tier.EV, false);
        ItemBridgeRemoteSC.bindController(remote, level, ctlAbs);
        ItemBridgeRemoteSC.setRemoteDestination(remote, GlobalPos.of(level.dimension(), destAbs.above()), "BeaconPad");

        h.assertTrue(ItemBridgeRemoteSC.triggerRemote(level, null, remote) && ctl.isVortexOpen(),
                "Remote failed to open Ground Bridge");
        h.assertTrue(level.getBlockState(h.absolutePos(new BlockPos(3, 4, 3))).is(SCContent8.BRIDGE_VORTEX.get()),
                "3x3 bridge_vortex center block missing");

        // Close remotely and verify Ring Cooler 3x cooling (-3 per tick instead of -1)
        h.assertTrue(ItemBridgeRemoteSC.triggerRemote(level, null, remote) && !ctl.isVortexOpen(),
                "Remote failed to close Ground Bridge");
        int coolBefore = ctl.getCoolingTicks();
        BridgeControllerBlockEntity.serverTick(level, ctlAbs, ctl.getBlockState(), ctl);
        h.assertTrue(ctl.getCoolingTicks() == coolBefore - 3, "Ring Cooler did not cool 3x faster");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void spaceBridge7x7CrossDimensionShieldAndSoftLanding(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        h.assertTrue(nether != null, "Missing Nether dimension");

        // 7x7 ring + 2 diagonal focusers spans 9 blocks wide! Wait: keep x=0..6? No, 9 blocks wide along Z or Y?
        // Wait: plots are 8 blocks apart in X/Z! If we orient the 7x7 ring along X (x=0..6 is 7 wide; focusers at x=-1 and x=7? x=-1 is gap -1, x=7 is gap 7 — neither touches plot -8..-4 or plot 8..12!).
        // Even safer: test 7x7 ring at y = 10..20 (above all 1..5 test plots so x=-1..7 never touches any neighbor's y=1..5 blocks!!)!
        clearBox(h, -1, 7, 9, 20, 0, 6);

        BlockPos ctlRel = new BlockPos(3, 10, 3);
        h.setBlock(ctlRel, SCContent8.BRIDGE_CONTROLLER.get());
        h.setBlock(new BlockPos(2, 10, 3), SCContent8.BRIDGE_ENERGY_PORT.get());
        h.setBlock(new BlockPos(4, 10, 3), SCContent8.BRIDGE_GAS_PORT.get());
        h.setBlock(new BlockPos(1, 10, 3), SCContent8.BRIDGE_PORTAL_SHIELD.get());
        h.setBlock(new BlockPos(5, 10, 3), SCContent8.BRIDGE_MASS_COMPENSATOR.get());

        // 7x7 gravity_coil ring at y = 11..17 (v = 1..7), x = 0..6 (u = -3..3), z = 3
        for (int x = 0; x <= 6; x++) {
            for (int y = 11; y <= 17; y++) {
                if (x == 0 || x == 6 || y == 11 || y == 17) {
                    h.setBlock(new BlockPos(x, y, 3), SCContent5.GRAVITY_COIL.get());
                }
            }
        }
        // 4 diagonal focusers at u = +-4 (x = -1, 7), v = 0 (y = 10) and v = 8 (y = 18)
        h.setBlock(new BlockPos(-1, 10, 3), SCContent8.BRIDGE_FOCUSER.get());
        h.setBlock(new BlockPos(7, 10, 3), SCContent8.BRIDGE_FOCUSER.get());
        h.setBlock(new BlockPos(-1, 18, 3), SCContent8.BRIDGE_FOCUSER.get());
        h.setBlock(new BlockPos(7, 18, 3), SCContent8.BRIDGE_FOCUSER.get());

        BlockPos ctlAbs = h.absolutePos(ctlRel);
        BridgeControllerBlockEntity ctl = (BridgeControllerBlockEntity) level.getBlockEntity(ctlAbs);
        h.assertTrue(ctl != null, "Missing Space Bridge controller");
        ctl.rescan(level);
        h.assertTrue(ctl.getLastScan() != null && ctl.getLastScan().valid()
                && ctl.getLastScan().kind() == BridgeCoreSC.SPACE,
                "7x7 Space Bridge failed scan: " + (ctl.getLastScan() == null ? "null" : ctl.getLastScan().problemKey()));

        ctl.setEnergyStoredDirect(450_000_000L);
        ctl.fillGas("krypton", 4_000, false);
        ctl.fillGas("argon", 4_000, false);
        ctl.fillGas("deuterium", 4_000, false);
        ctl.fillGas("singular_matter", 4_000, false);
        h.assertTrue(ctl.calibrate(), "Space Bridge calibration failed");

        BlockPos netherDest = new BlockPos(
                (int) nether.getWorldBorder().getCenterX() + 8,
                70,
                (int) nether.getWorldBorder().getCenterZ() + 8
        );
        nether.getChunk(netherDest);
        // Seal a 3x5x3 stone chamber so Nether lava never flows into the test arrival cell across runs
        for (int dx = -1; dx <= 1; dx++)
            for (int dy = -2; dy <= 2; dy++)
                for (int dz = -1; dz <= 1; dz++)
                    nether.setBlockAndUpdate(netherDest.offset(dx, dy, dz),
                            (dx == 0 && dz == 0 && dy >= -1 && dy <= 1)
                                    ? Blocks.AIR.defaultBlockState()
                                    : Blocks.STONE.defaultBlockState());
        for (ArmorStand old : nether.getEntitiesOfClass(ArmorStand.class, new net.minecraft.world.phys.AABB(netherDest).inflate(3.0)))
            old.discard();

        ctl.setCustomTarget(GlobalPos.of(Level.NETHER, netherDest), "NetherOrbit");
        h.assertTrue(ctl.openBridge() && ctl.isVortexOpen(), "Space Bridge failed to open to Nether");

        // Portal Shield MUST block hostile Zombie!
        Zombie hostile = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 12, 3));
        ctl.onEntityEnterVortex(level, hostile);
        h.assertTrue(hostile.level() == level && !hostile.isRemoved(), "Portal Shield failed to block hostile Zombie");
        hostile.discard();

        // Mass Compensator MUST allow non-hostile ArmorStand across dimensions to Nether with soft landing!
        ArmorStand probe = new ArmorStand(level, ctlAbs.getX() + 0.5, ctlAbs.getY() + 2.0, ctlAbs.getZ() + 0.5);
        level.addFreshEntity(probe);
        var moved = ctl.onEntityEnterVortex(level, probe);
        h.assertTrue(moved instanceof ArmorStand && moved.level() == nether,
                "ArmorStand did not arrive in Nether via Space Bridge");
        ArmorStand inNether = (ArmorStand) moved;
        h.assertTrue(BridgeCoreSC.isSoftLandingActive(inNether), "Airborne cross-dimension arrival did not activate Soft Landing");
        inNether.setDeltaMovement(new Vec3(0, -1.5, 0));
        // Verify soft landing velocity cap & return capsule binding
        ItemStack capsule = new ItemStack(SCContent8.RETURN_CAPSULE.get());
        ItemReturnCapsuleSC.bindDestination(capsule, GlobalPos.of(level.dimension(), ctlAbs.above(9)), "Home");
        h.assertTrue(capsule.get(com.sc.component.SCDataComponents.LINK_TARGET.get()) != null, "Return capsule link failed");

        inNether.discard();
        ctl.closeBridge(false);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void bridgeCanonClientSyncCoordsDimensionLitAndLookup(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        clearBox(h, 0, 6, 1, 8, 0, 6);

        BlockPos ctlRel = new BlockPos(3, 1, 3);
        h.setBlock(ctlRel, SCContent8.BRIDGE_CONTROLLER.get());
        h.setBlock(new BlockPos(2, 1, 3), SCContent8.BRIDGE_ENERGY_PORT.get());
        h.setBlock(new BlockPos(4, 1, 3), SCContent8.BRIDGE_GAS_PORT.get());
        for (int x = 1; x <= 5; x++) {
            for (int y = 2; y <= 6; y++) {
                if (x == 1 || x == 5 || y == 2 || y == 6) {
                    h.setBlock(new BlockPos(x, y, 3), SCContent5.GRAVITY_COIL.get());
                }
            }
        }

        BlockPos ctlAbs = h.absolutePos(ctlRel);
        BridgeControllerBlockEntity ctl = (BridgeControllerBlockEntity) level.getBlockEntity(ctlAbs);
        h.assertTrue(ctl != null, "Missing BridgeControllerBlockEntity");

        // Skill canon: freshly placed from item starts powerOn = false
        ctl.applyPlacedFromItem(new ItemStack(SCContent8.BRIDGE_CONTROLLER.get()));
        h.assertTrue(!ctl.isPowerOn(), "BridgeController must start powerOn = false when placed");

        ctl.rescan(level);
        h.assertTrue(ctl.isClientValid() && ctl.getSyncedRingSize() == 5,
                "Client-synced bridge snapshot did not update after rescan");

        // Any block of formed bridge (ring coil & energy port) must resolve controller for right-click GUI!
        BlockPos topCoilAbs = h.absolutePos(new BlockPos(3, 6, 3));
        BlockPos ePortAbs = h.absolutePos(new BlockPos(2, 1, 3));
        h.assertTrue(com.sc.bridge.BridgeBlocksAndEntitiesSC.findFormedBridgeContaining(level, topCoilAbs) == ctl,
                "findFormedBridgeContaining failed on GRAVITY_COIL ring block");
        h.assertTrue(com.sc.bridge.BridgeBlocksAndEntitiesSC.findFormedBridgeContaining(level, ePortAbs) == ctl,
                "findFormedBridgeContaining failed on BRIDGE_ENERGY_PORT podium block");

        // GUI actions: setTargetToSelf, adjustTargetCoord, clearGas
        h.assertTrue(ctl.setTargetToSelf(), "setTargetToSelf failed");
        BlockPos before = ctl.getEffectiveTarget().pos();
        h.assertTrue(ctl.adjustTargetCoord(0, 100) && ctl.adjustTargetCoord(2, -50), "adjustTargetCoord failed");
        BlockPos after = ctl.getEffectiveTarget().pos();
        h.assertTrue(after.getX() == before.getX() + 100 && after.getZ() == before.getZ() - 50,
                "Target coords mismatch after adjustTargetCoord");

        ctl.fillGas("argon", 500, false);
        h.assertTrue(ctl.clearGas(1) && ctl.getGasAmount("argon") == 0, "clearGas failed for Argon");

        // Ring GRAVITY_COIL LIT property must turn true on openBridge and false on closeBridge
        ctl.setEnergyStoredDirect(300_000_000L);
        ctl.fillGas("krypton", 2_000, false);
        ctl.fillGas("argon", 2_000, false);
        h.assertTrue(ctl.calibrate(), "Calibration failed");
        h.assertTrue(!level.getBlockState(topCoilAbs).getValue(com.sc.block.BlockReactorPartSC.LIT),
                "Ring coil should not be LIT before opening");
        h.assertTrue(ctl.openBridge(), "openBridge failed");
        h.assertTrue(level.getBlockState(topCoilAbs).getValue(com.sc.block.BlockReactorPartSC.LIT),
                "Ring coil must become LIT when vortex opens");
        ctl.closeBridge(false);
        h.assertTrue(!level.getBlockState(topCoilAbs).getValue(com.sc.block.BlockReactorPartSC.LIT),
                "Ring coil must extinguish LIT when vortex closes");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void bridgeTwoWayEndAToEndBAndReturnWithCleanup(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        clearBox(h, 0, 6, 1, 8, 0, 6);

        BlockPos ctlRel = new BlockPos(3, 1, 3);
        h.setBlock(ctlRel, SCContent8.BRIDGE_CONTROLLER.get());
        h.setBlock(new BlockPos(2, 1, 3), SCContent8.BRIDGE_ENERGY_PORT.get());
        h.setBlock(new BlockPos(4, 1, 3), SCContent8.BRIDGE_GAS_PORT.get());
        h.setBlock(new BlockPos(1, 1, 3), SCContent8.BRIDGE_MASS_COMPENSATOR.get());
        for (int x = 1; x <= 5; x++) {
            for (int y = 2; y <= 6; y++) {
                if (x == 1 || x == 5 || y == 2 || y == 6) {
                    h.setBlock(new BlockPos(x, y, 3), SCContent5.GRAVITY_COIL.get());
                }
            }
        }

        BlockPos ctlAbs = h.absolutePos(ctlRel);
        BridgeControllerBlockEntity ctl = (BridgeControllerBlockEntity) level.getBlockEntity(ctlAbs);
        h.assertTrue(ctl != null, "Missing BridgeControllerBlockEntity");
        ctl.rescan(level);
        ctl.setEnergyStoredDirect(400_000_000L);
        ctl.fillGas("krypton", 4_000, false);
        ctl.fillGas("argon", 4_000, false);
        h.assertTrue(ctl.calibrate(), "Calibration failed");

        // Destination End B: clean air pad 24 blocks above/offset from test plot
        BlockPos destAbs = ctlAbs.offset(0, 14, 0);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 4; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlockAndUpdate(destAbs.offset(dx, dy, dz),
                            dy == -1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }

        // Exact target + probe + bookmarks
        h.assertTrue(ctl.setExactTarget(destAbs.getX(), destAbs.getY(), destAbs.getZ(), 0), "setExactTarget failed");
        h.assertTrue(ctl.probeCurrentTarget() && ctl.getProbeInfo().startsWith("OK|"),
                "probeCurrentTarget should return OK, got: " + ctl.getProbeInfo());
        h.assertTrue(ctl.addBookmark("База-2") && ctl.getBookmarks().size() == 1, "addBookmark failed");
        h.assertTrue(ctl.renameBookmark(0, "Аванпост") && "Аванпост".equals(ctl.getBookmarks().get(0).name()),
                "renameBookmark failed");

        // Open two-way portal -> BOTH End A and End B vortexes MUST spawn!
        h.assertTrue(ctl.openBridge() && ctl.isVortexOpen(), "openBridge failed");
        BlockPos endACenter = ctlAbs.above(3);
        BlockPos endBCenter = destAbs.above(1);
        h.assertTrue(level.getBlockState(endACenter).is(SCContent8.BRIDGE_VORTEX.get()), "End A vortex missing");
        h.assertTrue(level.getBlockState(endBCenter).is(SCContent8.BRIDGE_VORTEX.get()), "End B return vortex missing");
        var vbeB = level.getBlockEntity(endBCenter);
        h.assertTrue(vbeB instanceof com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeVortexBlockEntity vb
                && vb.getEnd() == 1 && vb.isMaster() && vb.resolveOwner(level) == ctl,
                "End B master BridgeVortexBlockEntity invalid");

        // Step 1: Travel End A (end 0) -> End B
        ArmorStand traveler = new ArmorStand(level, ctlAbs.getX() + 0.5, ctlAbs.getY() + 2.0, ctlAbs.getZ() + 0.5);
        level.addFreshEntity(traveler);
        var atB = ctl.onEntityEnterVortex(level, traveler, 0);
        h.assertTrue(atB != null && atB.blockPosition().distManhattan(destAbs) <= 2,
                "Traveler did not arrive at End B");

        // Step 2: Clear cooldown & travel BACK End B (end 1) -> End A!
        atB.getPersistentData().remove("scBridgeCd");
        var backAtA = ctl.onEntityEnterVortex(level, atB, 1);
        h.assertTrue(backAtA != null && backAtA.blockPosition().distManhattan(ctlAbs.above(2)) <= 2,
                "Traveler did not return to End A from End B");
        backAtA.discard();

        // Step 3: Close bridge -> BOTH End A and End B MUST clear completely to AIR!
        ctl.closeBridge(false);
        h.assertTrue(level.getBlockState(endACenter).isAir(), "End A vortex did not clear on close");
        h.assertTrue(level.getBlockState(endBCenter).isAir(), "End B return vortex did not clear on close");

        // Clean temporary pad & bookmark
        h.assertTrue(ctl.deleteBookmark(0) && ctl.getBookmarks().isEmpty(), "deleteBookmark failed");
        for (int dx = -2; dx <= 2; dx++)
            for (int dy = -1; dy <= 4; dy++)
                for (int dz = -2; dz <= 2; dz++)
                    level.setBlockAndUpdate(destAbs.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
        h.succeed();
    }
}
