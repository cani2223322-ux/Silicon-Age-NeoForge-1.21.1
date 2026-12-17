package com.sc.debug;

import static com.sc.machine.PlantPartKind.*;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFactoryPartSC;
import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.capability.SCCapabilities;
import com.sc.energy.CableType;
import com.sc.init.SCContent0;
import com.sc.init.SCContent3;
import com.sc.init.SCContent5;
import com.sc.init.SCContent6;
import com.sc.init.SCContent8;
import com.sc.init.SCContent9;
import com.sc.logistics.PipeType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity;
import com.sc.substrate.SubstrateDimensionSC;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class DedicatedRestartSmokeSC {
    private static final String PHASE = System.getProperty("sc.restartTestPhase", "");
    private static final BlockPos STORAGE = new BlockPos(8, 180, 1);
    private static final BlockPos TANK = new BlockPos(7, 180, 2);
    private static final BlockPos BUNDLE = new BlockPos(6, 180, 1);
    private static final BlockPos PLANT = new BlockPos(3, 181, 4);
    private static final BlockPos BRIDGE = new BlockPos(11, 180, 6);
    private static final BlockPos CORE = new BlockPos(14, 180, 14);

    private static boolean active;
    private static int ticksAfterStart;
    private static long startedAtMs;

    private DedicatedRestartSmokeSC() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static void fail(Throwable ex) {
        active = false;
        SiliconAgeMod.LOGGER.error("[SC-RESTART-TEST] FAILED: " + ex.getMessage(), ex);
        Runtime.getRuntime().halt(2);
    }

    private static <T> T entity(ServerLevel level, BlockPos pos, Class<T> type) {
        var be = level.getBlockEntity(pos);
        check(type.isInstance(be), "Expected " + type.getSimpleName() + " at " + pos + ", got " + be);
        return type.cast(be);
    }

    private static void place(ServerLevel level, BlockPos pos, Block block) {
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        check(level.getBlockState(pos).is(block), "Placement failed at " + pos);
    }

    private static IFluidHandler tank(ServerLevel level) {
        check(level.getBlockState(TANK).is(SCContent0.TANK_STEEL.get()), "Missing steel tank");
        var handler = level.getCapability(Capabilities.FluidHandler.BLOCK, TANK, null);
        check(handler != null, "Missing tank FluidHandler");
        return handler;
    }

    private static Block storageBlock() {
        var block = BuiltInRegistries.BLOCK.get(SiliconAgeMod.id("energy_storage_mv"));
        check(block != Blocks.AIR, "Missing energy_storage_mv");
        return block;
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        if (!(server instanceof DedicatedServer)
                || (!"setup".equals(PHASE) && !"verify".equals(PHASE))) return;
        try {
            active = false;
            startedAtMs = System.currentTimeMillis();
            ticksAfterStart = 0;
            ServerLevel ow = server.overworld();
            ow.setChunkForced(0, 0, true);
            ow.getChunk(0, 0);
            if ("setup".equals(PHASE)) {
                setup(server, ow);
            } else {
                SiliconAgeMod.LOGGER.info(
                        "[SC-RESTART-TEST] Server Done; soaking for >= 15 seconds on reloaded world...");
            }
            active = true;
        } catch (Throwable ex) {
            fail(ex);
        }
    }

    private static void setup(MinecraftServer server, ServerLevel ow) {
        ServerLevel substrate = server.getLevel(SubstrateDimensionSC.SUBSTRATE_LEVEL);
        check(substrate != null, "Missing Substrate dimension on DedicatedServer");
        check(substrate.dimensionType().minY() == 0
                && substrate.dimensionType().height() == 256, "Invalid Substrate height");
        substrate.getChunk(0, 0);
        check(!substrate.getBlockState(new BlockPos(8, 2, 8)).isAir(),
                "Substrate terrain generation failed");

        for (int x = 0; x <= 15; x++) {
            for (int z = 0; z <= 15; z++) {
                place(ow, new BlockPos(x, 179, z), Blocks.STONE);
                for (int y = 180; y <= 192; y++) {
                    ow.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                }
            }
        }

        BlockPos generator = new BlockPos(1, 180, 1);
        place(ow, generator, SCContent0.SOLID_FUEL_GENERATOR.get());
        entity(ow, generator, BlockEntityEnergyBase.class).setEnergyStoredDirect(2_500L);
        for (int x = 2; x <= 5; x++) {
            place(ow, new BlockPos(x, 180, 1), SCContent0.CABLE_COPPER_INSULATED.get());
        }
        for (int x = 6; x <= 7; x++) {
            BlockPos pos = new BlockPos(x, 180, 1);
            place(ow, pos, SCContent3.CONDUIT_BUNDLE.get());
            var bundle = entity(ow, pos, BlockEntityConduitBundleSC.class);
            bundle.addCable(CableType.TUNGSTEN);
            bundle.addPipe(PipeType.PTFE);
            bundle.addTube();
            bundle.setChanged();
        }
        place(ow, STORAGE, storageBlock());
        var storage = entity(ow, STORAGE, BlockEntityEnergyBase.class);
        storage.setEnergyStoredDirect(45_000L);
        storage.setChanged();
        place(ow, TANK, SCContent0.TANK_STEEL.get());
        check(tank(ow).fill(new FluidStack(Fluids.WATER, 4_000),
                IFluidHandler.FluidAction.EXECUTE) == 4_000, "Tank fill failed");

        for (int x = 1; x <= 5; x++) {
            for (int y = 180; y <= 182; y++) {
                for (int z = 4; z <= 8; z++) {
                    if (x != 1 && x != 5 && z != 4 && z != 8 && y == 181) continue;
                    BlockPos pos = new BlockPos(x, y, z);
                    PlantPartKind part = CASING;
                    if (pos.equals(PLANT)) part = CONTROLLER;
                    else if (pos.equals(PLANT.west())) part = ITEM_HATCH;
                    else if (pos.equals(PLANT.east())) part = FLUID_HATCH;
                    else if (pos.equals(PLANT.below())) part = SOCKET;
                    var state = SCContent6.plantBlock(PlantKind.ORES, part).get().defaultBlockState();
                    if (part == CONTROLLER) {
                        state = state.setValue(BlockFactoryPartSC.FACING, Direction.NORTH);
                    }
                    ow.setBlockAndUpdate(pos, state);
                }
            }
        }
        place(ow, new BlockPos(2, 181, 5), SCContent0.CRUSHER.get());
        var plant = entity(ow, PLANT, BlockEntityFactoryControllerSC.class);
        BlockEntityFactoryControllerSC.serverTick(ow, PLANT, plant.getBlockState(), plant);
        plant.setEnergyStoredDirect(25_000L);
        plant.setChanged();

        place(ow, BRIDGE, SCContent8.BRIDGE_CONTROLLER.get());
        place(ow, BRIDGE.west(), SCContent8.BRIDGE_ENERGY_PORT.get());
        place(ow, BRIDGE.east(), SCContent8.BRIDGE_GAS_PORT.get());
        place(ow, BRIDGE.west(2), SCContent8.BRIDGE_CAPACITOR.get());
        place(ow, BRIDGE.east(2), SCContent8.BRIDGE_RING_COOLER.get());
        for (int x = 9; x <= 13; x++) {
            for (int y = 181; y <= 185; y++) {
                if (x == 9 || x == 13 || y == 181 || y == 185) {
                    place(ow, new BlockPos(x, y, 6), SCContent5.GRAVITY_COIL.get());
                }
            }
        }
        var bridge = scanBridge(ow);
        bridge.setEnergyStoredDirect(250_000_000L);
        bridge.setChanged();
        place(ow, CORE, SCContent9.SETTLEMENT_CORE.get());
    }

    private static BridgeControllerBlockEntity scanBridge(ServerLevel ow) {
        var ctl = entity(ow, BRIDGE, BridgeControllerBlockEntity.class);
        ctl.rescan(ow);
        check(ctl.getLastScan() != null && ctl.getLastScan().valid(), "Invalid Ground Bridge");
        return ctl;
    }

    private static void verify(MinecraftServer server, ServerLevel ow) {
        ServerLevel substrate = server.getLevel(SubstrateDimensionSC.SUBSTRATE_LEVEL);
        check(substrate != null, "Missing Substrate dimension after restart");
        check(!substrate.getBlockState(new BlockPos(8, 2, 8)).isAir(),
                "Substrate saved terrain missing after restart");

        check(ow.getBlockState(STORAGE).is(storageBlock()), "Missing MV storage");
        var storage = entity(ow, STORAGE, BlockEntityEnergyBase.class);
        check(storage.getEnergyStored() >= 40_000L, "Storage EU=" + storage.getEnergyStored());

        var fluids = tank(ow);
        int water = 0;
        for (int i = 0; i < fluids.getTanks(); i++) {
            var stack = fluids.getFluidInTank(i);
            if (stack.getFluid() == Fluids.WATER) water += stack.getAmount();
        }
        check(water == 4_000, "Tank water=" + water);

        var bundle = entity(ow, BUNDLE, BlockEntityConduitBundleSC.class);
        check(bundle.getCableType() == CableType.TUNGSTEN
                && bundle.getPipeType() == PipeType.PTFE
                && bundle.hasTube(), "Bundle channels not preserved");
        check(ow.getCapability(SCCapabilities.CABLE_BLOCK, BUNDLE, Direction.WEST) != null, "Bundle CABLE_BLOCK capability null");
        check(ow.getCapability(Capabilities.FluidHandler.BLOCK, BUNDLE, Direction.WEST) != null, "Bundle fluid capability null");

        var plant = entity(ow, PLANT, BlockEntityFactoryControllerSC.class);
        check(plant.isFormed(), "Plant unformed after restart");
        check(plant.getBoundHatchCount() == 2, "Plant hatch count=" + plant.getBoundHatchCount());
        check(plant.getBoundSocketCount() == 1, "Plant socket count=" + plant.getBoundSocketCount());
        check(plant.getEnergyStored() == 25_000L, "Plant EU=" + plant.getEnergyStored());
        check(ow.getCapability(Capabilities.ItemHandler.BLOCK, PLANT.west(), Direction.NORTH) != null,
                "Missing plant item hatch capability after restart");

        var bridge = scanBridge(ow);
        check(bridge.getEnergyStored() == 250_000_000L, "Bridge EU=" + bridge.getEnergyStored());
        check(SettlementCoreBlockEntity.isProtected(ow, CORE.offset(3, 0, 3)),
                "Settlement protection missing after restart");
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!active || !(event.getServer() instanceof DedicatedServer server)) return;
        try {
            ticksAfterStart++;
            long elapsed = System.currentTimeMillis() - startedAtMs;
            boolean setup = "setup".equals(PHASE);
            if (setup ? ticksAfterStart < 40 : (ticksAfterStart < 310 || elapsed < 15_500L)) return;
            active = false;
            ServerLevel ow = server.overworld();
            if (setup) {
                check(entity(ow, PLANT, BlockEntityFactoryControllerSC.class).isFormed(),
                        "Plant unformed after 40 ticks");
                scanBridge(ow);
                check(server.saveEverything(false, true, true), "World save failed");
                SiliconAgeMod.LOGGER.info(
                        "[SC-RESTART-TEST] PHASE_A_SETUP_OK substrateLoaded=true plantFormed=true bridgeValid=true");
            } else {
                verify(server, ow);
                ow.setChunkForced(0, 0, false);
                SiliconAgeMod.LOGGER.info(
                        "[SC-RESTART-TEST] PHASE_B_VERIFY_OK soakMs={} ticks={}", elapsed, ticksAfterStart);
            }
            server.halt(false);
        } catch (Throwable ex) {
            fail(ex);
        }
    }
}
