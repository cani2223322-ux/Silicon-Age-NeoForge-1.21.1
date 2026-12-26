package com.sc.substrate;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity;
import com.sc.block.BlockEnergyBankControllerSC;
import com.sc.block.BlockEnergyBankPortSC;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.block.BlockTankSC;
import com.sc.block.BlockTransformerSC;
import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.blockentity.BlockEntityEnergyStorageSC;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.blockentity.BlockEntityTankSC;
import com.sc.blockentity.BlockEntityTransformerSC;
import com.sc.blockentity.BlockEntityWirelessSC;
import com.sc.blockentity.MultiblockReactorsSC;
import com.sc.blockentity.SingularReactorStateSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.debug.ShowcaseWorldBuilderSC;
import com.sc.energy.CableType;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.init.SCContent4;
import com.sc.init.SCContent5;
import com.sc.init.SCContent6;
import com.sc.init.SCContent7;
import com.sc.init.SCContent8;
import com.sc.init.SCContent9;
import com.sc.init.SCContent10;
import com.sc.logistics.PipeType;
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.machine.UpgradeType;
import com.sc.substrate.SubstrateBlocksAndItemsSC.EmbassyRingBlockEntity;
import com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC;
import com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC;
import com.sc.substrate.SubstrateEnumsSC.AirfieldBlockKind;
import com.sc.substrate.SubstrateEnumsSC.RuinBlockKind;
import com.sc.substrate.SubstrateEnumsSC.SubstrateRockKind;
import com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * Chunk-sliced fortified Silicon Age Mega-Embassy Tech-City builder (173x107 city + 301-block runway):
 * - Single monolithic elliptical Force Field Dome (Variant A: R_D=188, R_W=108, H=62) covering the
 *   ENTIRE 301-block runway AND the ENTIRE fortified tech-city with varied heights & arched glass roofs.
 * - 100% BlockConduitBundleSC ("Conduit Bundle") multi-channel wiring (zero raw BlockCableSC,
 *   zero floating dead-end stubs!) laid under transparent glass boulevard trenches and wall trays.
 * - Full industrial showcase:
 *   1. Central Plaza & Monolithic Elliptical Dome Core (Field Generator, Settlement Core, Embassy Ring, 4 Charge Pads)
 *   2. Grand Vaulted Space Bridge Terminal (7x7 Space Bridge + Quantum Translator)
 *   3. 2-Level Panoramic Power Center (Singular Reactor SV 7x5x7 + Tokamak XV 7x3x7 + Energy Bank 5x5x5
 *      + 7-stage Transformer cascade SV..LV + EU/FE Converter + Rooftop Solar Array Si..Exo + 2 Wireless TX)
 *   4. Ore Enrichment Complex (ORES_ADV 7x3x7 + 4 workshop machines + Water Intake + Ore Barrel)
 *   5. Chemical & Cryogenics Complex (CHEMISTRY_ADV 7x3x7 + 6 Tungsten/Singular tanks + PTFE pipes + Disposal)
 *   6. Electronics Cleanroom & Armory (ELECTRONICS_ADV 7x3x7 + Replicator XV + Armor & Singular Stations)
 *   7. Hevea Botanical Bio-Dome (glass hemisphere + TreeFarm + AutoFarm + 5 live Hevea trees)
 *   8. Aviation Zone (3-tier glass ATC Control Tower with Relay & Wireless RX + West & East Arched Hangars)
 *   9. Trade Promenade (6 Tuner merchants), Medical/Decontamination Wing (Shower), Living Quarters & Depots
 *  10. 10 Armored Embassy Wardens patrolling gates, plaza, hangars, and perimeter.
 */
public final class EmbassyCampusBuilderSC {

    public static final int CAMPUS_MIN_D = -86;
    public static final int CAMPUS_MAX_D = 86;
    public static final int CAMPUS_MIN_W = 6;
    public static final int CAMPUS_MAX_W = 116;

    public static final int DOME_CENTER_D = 0;
    public static final int DOME_CENTER_W = 48;
    public static final int DOME_RADIUS_D = 188;
    public static final int DOME_RADIUS_W = 108;
    public static final int DOME_HEIGHT = 62;

    private static final int SKY_CLEAR = 26;
    private static final int SHELL_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private EmbassyCampusBuilderSC() {}

    public static BlockPos toWorld(BlockPos c, Direction.Axis axis, int d, int w, int y) {
        return axis == Direction.Axis.X ? c.offset(d, y, w) : c.offset(w, y, d);
    }

    public static Direction dirPlusD(Direction.Axis axis) {
        return axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
    }

    public static Direction dirMinusD(Direction.Axis axis) {
        return dirPlusD(axis).getOpposite();
    }

    public static Direction dirPlusW(Direction.Axis axis) {
        return axis == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
    }

    public static Direction dirMinusW(Direction.Axis axis) {
        return dirPlusW(axis).getOpposite();
    }

    private static int put(ServerLevel level, BlockPos p, Block block) {
        return putState(level, p, block.defaultBlockState());
    }

    private static int putState(ServerLevel level, BlockPos p, BlockState st) {
        var existing = level.getBlockState(p);
        if (existing.equals(st) || existing.hasBlockEntity()) return 0;
        return level.setBlock(p, st, SHELL_FLAGS) && !st.isAir() ? 1 : 0;
    }

    private static boolean isInside(int d, int w, int d0, int d1, int w0, int w1) {
        return d >= d0 && d <= d1 && w >= w0 && w <= w1;
    }

    private static boolean isBorder(int d, int w, int d0, int d1, int w0, int w1) {
        return isInside(d, w, d0, d1, w0, w1) && (d == d0 || d == d1 || w == w0 || w == w1);
    }

    private static boolean isOwnCampusBlock(BlockState st) {
        if (st.isAir()) return false;
        return SiliconAgeMod.MODID.equals(BuiltInRegistries.BLOCK.getKey(st.getBlock()).getNamespace());
    }

    private static void clearSkyAir(ServerLevel level, BlockPos p) {
        var existing = level.getBlockState(p);
        if (existing.isAir() || existing.hasBlockEntity() || isOwnCampusBlock(existing)) return;
        level.setBlock(p, Blocks.AIR.defaultBlockState(), SHELL_FLAGS);
    }

    /** Places or merges a slim multi-channel BlockConduitBundleSC (ZERO raw BlockCableSC!). */
    private static int placeConduit(
            ServerLevel level,
            BlockPos p,
            @Nullable CableType cable,
            @Nullable PipeType pipe,
            boolean tube
    ) {
        Block bundleBlock = SCContent3.CONDUIT_BUNDLE.get();
        if (!level.getBlockState(p).is(bundleBlock)) {
            level.setBlock(p, bundleBlock.defaultBlockState(), Block.UPDATE_ALL);
        }
        if (level.getBlockEntity(p) instanceof BlockEntityConduitBundleSC be) {
            boolean changed = false;
            if (cable != null && be.getCableType() == null) {
                changed |= be.addCable(cable);
            }
            if (pipe != null && be.getPipeType() == null) {
                changed |= be.addPipe(pipe);
            }
            if (tube && !be.hasTube()) {
                changed |= be.addTube();
            }
            if (changed) {
                be.markDirtyAndSync();
            }
        }
        return 1;
    }

    /** Lays a continuous BlockConduitBundleSC line from A to B in X -> Z -> Y order. */
    private static int layConduitLine(
            ServerLevel level,
            BlockPos from,
            BlockPos to,
            @Nullable CableType cable,
            @Nullable PipeType pipe,
            boolean tube
    ) {
        int n = 0;
        int x = from.getX(), y = from.getY(), z = from.getZ();
        n += placeConduit(level, new BlockPos(x, y, z), cable, pipe, tube);
        while (x != to.getX()) {
            x += Integer.compare(to.getX(), x);
            n += placeConduit(level, new BlockPos(x, y, z), cable, pipe, tube);
        }
        while (z != to.getZ()) {
            z += Integer.compare(to.getZ(), z);
            n += placeConduit(level, new BlockPos(x, y, z), cable, pipe, tube);
        }
        while (y != to.getY()) {
            y += Integer.compare(to.getY(), y);
            n += placeConduit(level, new BlockPos(x, y, z), cable, pipe, tube);
        }
        return n;
    }

    /** Sets transparent glass trench cover directly over underground conduits on boulevards & Power Center. */
    private static void placeGlassTrenchAbove(ServerLevel level, BlockPos c, BlockPos conduitPos) {
        BlockPos floorPos = new BlockPos(conduitPos.getX(), c.getY() - 1, conduitPos.getZ());
        var existing = level.getBlockState(floorPos);
        if (!existing.hasBlockEntity()) {
            level.setBlock(floorPos, SCContent9.SETTLEMENT_GLASS.get().defaultBlockState(), SHELL_FLAGS);
        }
    }

    /** Builds one chunk's slice of the Mega-Embassy Campus shell, walls, towers, roads, and varied buildings. */
    public static int buildCampusSlice(
            ServerLevel level,
            BlockPos c,
            Direction.Axis axis,
            String name,
            ChunkPos chunk,
            boolean withFoundation
    ) {
        int n = 0;
        boolean xAxis = axis == Direction.Axis.X;
        int d0 = xAxis ? chunk.getMinBlockX() - c.getX() : chunk.getMinBlockZ() - c.getZ();
        int w0 = xAxis ? chunk.getMinBlockZ() - c.getZ() : chunk.getMinBlockX() - c.getX();

        int dStart = Math.max(CAMPUS_MIN_D, d0);
        int dEnd = Math.min(CAMPUS_MAX_D, d0 + 15);
        int wStart = Math.max(CAMPUS_MIN_W, w0);
        int wEnd = Math.min(CAMPUS_MAX_W, w0 + 15);
        if (dStart > dEnd || wStart > wEnd) return 0;

        Block brick = SCContent9.rock(SubstrateRockKind.SETTLEMENT_BRICK).get();
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block trace = SCContent9.rock(SubstrateRockKind.COPPER_TRACE).get();
        Block node = SCContent9.rock(SubstrateRockKind.TRACE_NODE).get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block apron = SCContent9.airfield(AirfieldBlockKind.APRON).get();
        Block yellow = SCContent9.airfield(AirfieldBlockKind.MARK_YELLOW).get();

        // 1. Campus deck, perimeter wall, 4 bastion towers, boulevards, and 11 architectural districts
        for (int d = dStart; d <= dEnd; d++) {
            for (int w = wStart; w <= wEnd; w++) {
                BlockPos p = toWorld(c, axis, d, w, 0);
                for (int y = 0; y < SKY_CLEAR; y++) {
                    clearSkyAir(level, p.above(y));
                }

                Block floorBlock;
                if (w < 10) {
                    boolean taxiway = (d >= -77 && d <= -67) || (d >= 67 && d <= 77);
                    floorBlock = (w == 6 && Math.floorMod(d, 4) < 2) ? yellow
                            : (taxiway && d % 1 == 0 && (d == -72 || d == 72)) ? yellow
                            : apron;
                } else {
                    boolean mainBlvd = (Math.abs(d) <= 2 && w >= 10 && w <= 116);
                    boolean cross1 = (w >= 42 && w <= 45 && d >= -85 && d <= 85);
                    boolean cross2 = (w >= 77 && w <= 80 && d >= -85 && d <= 85);
                    boolean glassStrip = (d == 0 && w >= 48 && w <= 96)
                            || (w == 43 && Math.abs(d) <= 58)
                            || (w == 78 && Math.abs(d) <= 56);
                    boolean ringRoad = (w == 12 || w == 114 || Math.abs(d) == 84);
                    if (glassStrip) {
                        floorBlock = glass;
                    } else if ((mainBlvd && (cross1 || cross2 || w == 48))
                            || ((cross1 || cross2) && (Math.abs(d) == 38 || Math.abs(d) == 60))) {
                        floorBlock = node;
                    } else if (mainBlvd || cross1 || cross2) {
                        floorBlock = trace;
                    } else if (ringRoad) {
                        floorBlock = metal;
                    } else {
                        floorBlock = brick;
                    }
                }
                n += put(level, p.below(), floorBlock);

                if (withFoundation) {
                    n += buildCampusFoundation(level, p, d, w);
                }

                n += buildPerimeterWallAndTowers(level, p, d, w, brick, glass, lamp, metal);

                if (w >= 13 && w <= 112 && d >= -83 && d <= 83) {
                    n += buildDistrictShells(level, p, d, w, brick, glass, lamp, metal);
                }
            }
        }

        // 2. Atomic anchored installations (run once when anchor cell falls inside this chunk)
        if (inChunkRange(0, 48, dStart, dEnd, wStart, wEnd)) {
            n += installCentralPlazaAndEllipticalDome(level, c, axis, name);
        }
        if (inChunkRange(0, 97, dStart, dEnd, wStart, wEnd)) {
            n += installSpaceBridgeTerminal(level, c, axis);
        }
        if (inChunkRange(33, 22, dStart, dEnd, wStart, wEnd)) {
            n += installPowerCenter(level, c, axis);
        }
        if (inChunkRange(-38, 61, dStart, dEnd, wStart, wEnd)) {
            n += installOreHall(level, c, axis);
        }
        if (inChunkRange(38, 61, dStart, dEnd, wStart, wEnd)) {
            n += installChemHall(level, c, axis);
        }
        if (inChunkRange(38, 96, dStart, dEnd, wStart, wEnd)) {
            n += installElectronicsHall(level, c, axis);
        }
        if (inChunkRange(-38, 96, dStart, dEnd, wStart, wEnd)) {
            n += installHeveaBioDome(level, c, axis);
        }
        if (inChunkRange(-75, 21, dStart, dEnd, wStart, wEnd)) {
            n += installAtcAndWestHangar(level, c, axis);
        }
        if (inChunkRange(71, 27, dStart, dEnd, wStart, wEnd)) {
            n += installEastHangar(level, c, axis);
        }
        if (inChunkRange(71, 60, dStart, dEnd, wStart, wEnd)) {
            n += installMedicalLabAndDepots(level, c, axis);
        }
        if (inChunkRange(-71, 60, dStart, dEnd, wStart, wEnd)) {
            n += installLivingQuartersInteriors(level, c, axis);
        }
        // Spawn every Embassy NPC (8 Tuners + 10 Wardens) inside its OWN chunk slice right after floor/shell exist!
        n += spawnCampusCrewForSlice(level, c, axis, dStart, dEnd, wStart, wEnd);

        return n;
    }

    /**
     * Lays & verifies 100% BlockConduitBundleSC multi-channel power, fluid & item buses with ZERO
     * raw BlockCableSC blocks and ZERO dead-end floating stubs. Runs as soon as all campus core chunks exist!
     */
    public static int finalizeCampusPowerAndCables(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        BlockPos pMin = toWorld(c, axis, CAMPUS_MIN_D + 2, 12, 0);
        BlockPos pMax = toWorld(c, axis, CAMPUS_MAX_D - 2, CAMPUS_MAX_W - 2, 0);
        ensureBoxLoaded(level,
                Math.min(pMin.getX(), pMax.getX()) - 2,
                Math.min(pMin.getZ(), pMax.getZ()) - 2,
                Math.max(pMin.getX(), pMax.getX()) + 2,
                Math.max(pMin.getZ(), pMax.getZ()) + 2);

        BlockPos fieldPos = toWorld(c, axis, DOME_CENTER_D, DOME_CENTER_W, 0);
        BlockPos bridgeCenter = toWorld(c, axis, 0, 97, 0);
        BlockPos bridgeEnergyPort = bridgeCenter.offset(-1, 0, 0);
        BlockPos quantumPos = toWorld(c, axis, 11, 92, 0);

        BlockPos singCenter = toWorld(c, axis, 22, 22, 2);
        BlockPos svStorePos = toWorld(c, axis, 25, 22, 1);
        BlockPos tokCenter = toWorld(c, axis, 22, 33, 1);
        BlockPos xvStorePos = toWorld(c, axis, 25, 33, 1);
        BlockPos bankCtrl = toWorld(c, axis, 33, 20, 1);
        BlockPos bankIn1 = toWorld(c, axis, 31, 22, 1);
        BlockPos bankOut = toWorld(c, axis, 33, 24, 1);

        // 1. SV Bus (CableType.SINGULAR) at y = -2:
        //    Singular Reactor SV Storage -> Energy Bank IN-1
        n += layConduitLine(level, toWorld(c, axis, 26, 22, 1), toWorld(c, axis, 30, 22, 1),
                CableType.SINGULAR, null, false);
        //    Energy Bank OUT -> Central Elliptical Dome Generator -> Space Bridge Energy Port & Quantum Translator
        //                    -> XV Transformer HIGH face (49, 37, 0)
        BlockPos svDrop = toWorld(c, axis, 33, 25, 1);
        BlockPos svBase = toWorld(c, axis, 33, 25, -2);
        n += layConduitLine(level, svDrop, svBase, CableType.SINGULAR, null, false);
        n += layConduitLine(level, svBase, toWorld(c, axis, 49, 25, -2), CableType.SINGULAR, null, false);
        n += layConduitLine(level, toWorld(c, axis, 49, 25, -2), toWorld(c, axis, 49, 37, -2), CableType.SINGULAR, null, false);
        n += layConduitLine(level, toWorld(c, axis, 49, 37, -2), toWorld(c, axis, 49, 37, 0), CableType.SINGULAR, null, false);

        BlockPos svMain = toWorld(c, axis, 0, 25, -2);
        n += layConduitLine(level, svBase, svMain, CableType.SINGULAR, null, false);
        n += layConduitLine(level, svMain, fieldPos.below(2), CableType.SINGULAR, null, false);
        n += placeConduit(level, fieldPos.below(), CableType.SINGULAR, null, false);
        placeGlassTrenchAbove(level, c, fieldPos.below(2));
        BlockPos bridgeDropBottom = new BlockPos(bridgeEnergyPort.getX(), c.getY() - 2, bridgeEnergyPort.getZ());
        n += layConduitLine(level, fieldPos.below(2), bridgeDropBottom, CableType.SINGULAR, null, false);
        n += placeConduit(level, bridgeEnergyPort.below(), CableType.SINGULAR, null, false);

        // Glass cover along Central Plaza SV spine
        for (int w = 48; w <= 96; w += 2) {
            placeGlassTrenchAbove(level, c, toWorld(c, axis, 0, w, -2));
        }

        // 2. Solar Array (y = 17, d = 39..47, w = 22) -> clean vertical ConduitBundle riser -> Energy Bank IN-2 (35, 22, 1)
        BlockPos solarStart = toWorld(c, axis, 47, 22, 16);
        BlockPos solarEnd = toWorld(c, axis, 37, 22, 16);
        n += layConduitLine(level, solarStart, solarEnd, CableType.EXO, null, false);
        n += layConduitLine(level, solarEnd, toWorld(c, axis, 37, 22, 1), CableType.EXO, null, false);
        n += placeConduit(level, toWorld(c, axis, 36, 22, 1), CableType.EXO, null, false);

        // 3. XV Bus (CableType.EXO) at y = -3:
        //    Tokamak XV Storage (25, 33, 1) -> XV Transformer out (48, 38, 0) -> Replicator XV (25, 90, 0)
        //                                   -> Quantum Translator (8, 92, 0) (XV input!)
        BlockPos xvTokTap = toWorld(c, axis, 26, 33, 1);
        BlockPos xvTokDrop = toWorld(c, axis, 26, 33, -3);
        BlockPos xvTrTap = toWorld(c, axis, 48, 38, 0);
        BlockPos xvTrDrop = toWorld(c, axis, 48, 38, -3);
        BlockPos repPos = toWorld(c, axis, 25, 90, 0);
        n += layConduitLine(level, xvTokTap, xvTokDrop, CableType.EXO, null, false);
        n += layConduitLine(level, xvTokDrop, xvTrDrop, CableType.EXO, null, false);
        n += layConduitLine(level, xvTrTap, xvTrDrop, CableType.EXO, null, false);
        n += connectUndergroundBranch(level, xvTrDrop, repPos.below(), c.getY() - 3, CableType.EXO, null, false);
        n += connectUndergroundBranch(level, xvTrDrop, quantumPos.below(), c.getY() - 3, CableType.EXO, null, false);

        // 4. HV Bus (CableType.TUNGSTEN) at y = -4:
        //    HV Transformer out (40, 38, 0) -> drop (40, 39) -> CHEMISTRY_ADV socket, ELECTRONICS_ADV socket,
        //    Singular Station, EU-FE Converter, 2 HV Charge Pads, and Wireless TX (HV) on Power Center roof!
        BlockPos hvTap = toWorld(c, axis, 40, 38, 0);
        BlockPos hvDropTop = toWorld(c, axis, 40, 39, 0);
        BlockPos hvTrunk = toWorld(c, axis, 40, 39, -4);
        n += layConduitLine(level, hvTap, hvDropTop, CableType.TUNGSTEN, null, false);
        n += layConduitLine(level, hvDropTop, hvTrunk, CableType.TUNGSTEN, null, false);

        BlockPos chemSocket = findFactoryPartTap(level, toWorld(c, axis, 38, 61, 0), PlantPartKind.SOCKET);
        BlockPos elecSocket = findFactoryPartTap(level, toWorld(c, axis, 38, 96, 0), PlantPartKind.SOCKET);
        BlockPos oreSocket = findFactoryPartTap(level, toWorld(c, axis, -38, 61, 0), PlantPartKind.SOCKET);
        BlockPos singStation = toWorld(c, axis, 27, 104, 0);
        BlockPos converterPos = toWorld(c, axis, 52, 31, 0);
        BlockPos hvPad1 = toWorld(c, axis, 8, 46, 0);
        BlockPos hvPad2 = toWorld(c, axis, -8, 46, 0);
        BlockPos txHvPos = toWorld(c, axis, 18, 17, 17);

        if (chemSocket != null) n += connectUndergroundBranch(level, hvTrunk, chemSocket, c.getY() - 4, CableType.TUNGSTEN, null, false);
        if (elecSocket != null) n += connectUndergroundBranch(level, hvTrunk, elecSocket, c.getY() - 4, CableType.TUNGSTEN, null, false);
        if (oreSocket != null) n += connectUndergroundBranch(level, hvTrunk, oreSocket, c.getY() - 4, CableType.TUNGSTEN, null, false);
        n += connectUndergroundBranch(level, hvTrunk, singStation.below(), c.getY() - 4, CableType.TUNGSTEN, null, false);
        n += connectUndergroundBranch(level, hvTrunk, converterPos.below(), c.getY() - 4, CableType.TUNGSTEN, null, false);
        n += connectUndergroundBranch(level, hvTrunk, hvPad1.below(), c.getY() - 4, CableType.TUNGSTEN, null, false);
        n += connectUndergroundBranch(level, hvTrunk, hvPad2.below(), c.getY() - 4, CableType.TUNGSTEN, null, false);
        // Vertical riser up Power Center interior corner to Wireless TX (HV) on roof
        BlockPos txHvRiser = toWorld(c, axis, 18, 17, 0);
        n += connectUndergroundBranch(level, hvTrunk, txHvRiser, c.getY() - 4, CableType.TUNGSTEN, null, false);
        n += layConduitLine(level, txHvRiser, txHvPos.below(), CableType.TUNGSTEN, null, false);

        // 5. MV Bus (CableType.SILVER) at y = -5:
        //    MV Transformer out (38, 38, 0) -> drop (38, 40) -> Armor Station,
        //    2 MV Charge Pads, and Wireless TX (MV) on Power Center roof!
        BlockPos mvTap = toWorld(c, axis, 38, 38, 0);
        BlockPos mvDropTop = toWorld(c, axis, 38, 40, 0);
        BlockPos mvTrunk = toWorld(c, axis, 38, 40, -5);
        n += layConduitLine(level, mvTap, mvDropTop, CableType.SILVER, null, false);
        n += layConduitLine(level, mvDropTop, mvTrunk, CableType.SILVER, null, false);

        BlockPos armorStation = toWorld(c, axis, 23, 98, 0);
        BlockPos mvPad1 = toWorld(c, axis, 8, 52, 0);
        BlockPos mvPad2 = toWorld(c, axis, -8, 52, 0);
        BlockPos txMvPos = toWorld(c, axis, 56, 17, 17);

        n += connectUndergroundBranch(level, mvTrunk, armorStation.below(), c.getY() - 5, CableType.SILVER, null, false);
        n += connectUndergroundBranch(level, mvTrunk, mvPad1.below(), c.getY() - 5, CableType.SILVER, null, false);
        n += connectUndergroundBranch(level, mvTrunk, mvPad2.below(), c.getY() - 5, CableType.SILVER, null, false);
        BlockPos txMvRiser = toWorld(c, axis, 56, 17, 0);
        n += connectUndergroundBranch(level, mvTrunk, txMvRiser, c.getY() - 5, CableType.SILVER, null, false);
        n += layConduitLine(level, txMvRiser, txMvPos.below(), CableType.SILVER, null, false);

        // 6. LV Bus (CableType.COPPER_INSULATED) at y = -6:
        //    LV Transformer out (36, 38, 0) -> drop (36, 41) -> 4 Ore workshop machines, TreeFarm, AutoFarm, Medical Shower!
        BlockPos lvTap = toWorld(c, axis, 36, 38, 0);
        BlockPos lvDropTop = toWorld(c, axis, 36, 41, 0);
        BlockPos lvTrunk = toWorld(c, axis, 36, 41, -6);
        n += layConduitLine(level, lvTap, lvDropTop, CableType.COPPER_INSULATED, null, false);
        n += layConduitLine(level, lvDropTop, lvTrunk, CableType.COPPER_INSULATED, null, false);
        for (int i = 0; i < 4; i++) {
            BlockPos mp = toWorld(c, axis, -26 + i, 52, 0);
            n += connectUndergroundBranch(level, lvTrunk, mp.below(), c.getY() - 6, CableType.COPPER_INSULATED, null, false);
        }
        n += connectUndergroundBranch(level, lvTrunk, toWorld(c, axis, -38, 92, 0).below(), c.getY() - 6, CableType.COPPER_INSULATED, null, false);
        n += connectUndergroundBranch(level, lvTrunk, toWorld(c, axis, -26, 92, 0).below(), c.getY() - 6, CableType.COPPER_INSULATED, null, false);
        n += connectUndergroundBranch(level, lvTrunk, toWorld(c, axis, 71, 60, 0).below(), c.getY() - 6, CableType.COPPER_INSULATED, null, false);

        // 7. Real 3-channel Fluid & Item Conduit Bundles for Factories & Bio-Dome!
        //    All routed strictly OUTSIDE factory 7x7 walls (via front corridor w=57 / w=92 or side d=46)!
        //    Ore Hall: Water Intake (-46, 61, 0) -> (-46, 57, 1) -> oreFluidTap (w=57) + Ore Barrel (-38, 54, 0) -> oreItemTap
        BlockPos oreFluidTap = findFactoryPartTap(level, toWorld(c, axis, -38, 61, 0), PlantPartKind.FLUID_HATCH);
        BlockPos oreWater = toWorld(c, axis, -46, 61, 0);
        if (oreFluidTap != null) {
            BlockPos oreWaterElbow = toWorld(c, axis, -46, 57, 1);
            n += layConduitLine(level, oreWater.above(), oreWaterElbow, null, PipeType.PTFE, false);
            n += layConduitLine(level, oreWaterElbow, oreFluidTap, null, PipeType.PTFE, false);
        }
        BlockPos oreItemTap = findFactoryPartTap(level, toWorld(c, axis, -38, 61, 0), PlantPartKind.ITEM_HATCH);
        BlockPos oreBarrel = toWorld(c, axis, -38, 54, 0);
        if (oreItemTap != null) {
            n += layConduitLine(level, oreBarrel.above(), oreItemTap, null, null, true);
        }

        //    Chem Hall: Water Intake (48, 61, 0) + 6 Tungsten tanks ({24..52, 54}) -> chemFluidTap along front corridor w=57!
        BlockPos chemFluidTap = findFactoryPartTap(level, toWorld(c, axis, 38, 61, 0), PlantPartKind.FLUID_HATCH);
        if (chemFluidTap != null) {
            BlockPos chemCorridor = toWorld(c, axis, 48, 57, 1);
            int[][] chemTanks = {{24, 54}, {27, 54}, {30, 54}, {46, 54}, {49, 54}, {52, 54}};
            for (int[] tk : chemTanks) {
                BlockPos tkTop = toWorld(c, axis, tk[0], tk[1], 1);
                BlockPos tkElbow = toWorld(c, axis, tk[0], 57, 1);
                n += layConduitLine(level, tkTop, tkElbow, null, PipeType.PTFE, false);
                n += layConduitLine(level, tkElbow, chemFluidTap, null, PipeType.PTFE, false);
            }
            n += layConduitLine(level, toWorld(c, axis, 48, 61, 1), chemCorridor, null, PipeType.PTFE, false);
            n += layConduitLine(level, chemCorridor, chemFluidTap, null, PipeType.PTFE, false);
        }

        //    Bio-Dome: Water Intake -> TreeFarm & AutoFarm (PTFE pipe merged right into their LV ConduitBundle!)
        BlockPos bioWater = toWorld(c, axis, -32, 92, 0);
        n += layConduitLine(level, bioWater.above(), toWorld(c, axis, -38, 92, 0).above(), null, PipeType.PTFE, false);
        n += layConduitLine(level, bioWater.above(), toWorld(c, axis, -26, 92, 0).above(), null, PipeType.PTFE, false);

        //    Electronics Hall <-> Logistics Depot pneumatic tube line routed strictly outside (w=92)!
        BlockPos elecItemTap = findFactoryPartTap(level, toWorld(c, axis, 38, 96, 0), PlantPartKind.ITEM_HATCH);
        BlockPos depotBarrel = toWorld(c, axis, 66, 96, 0);
        if (elecItemTap != null) {
            BlockPos depotElbow = toWorld(c, axis, 66, 92, 1);
            n += layConduitLine(level, depotBarrel.above(), depotElbow, null, null, true);
            n += layConduitLine(level, depotElbow, elecItemTap, null, null, true);
        }

        // 8. Link Wireless TX -> RX visible energy beams!
        BlockPos rxHvPos = toWorld(c, axis, -75, 21, 23);
        BlockPos rxMvPos = toWorld(c, axis, 71, 27, 14);
        if (level.getBlockEntity(txHvPos) instanceof BlockEntityWirelessSC txHv
                && level.getBlockEntity(rxHvPos) instanceof BlockEntityWirelessSC rxHv) {
            BlockEntityWirelessSC.link(txHv, rxHv);
            txHv.setBeam(true);
            rxHv.setBeam(true);
            txHv.setPowerOn(true);
            rxHv.setPowerOn(true);
            txHv.setEnergyStoredDirect(txHv.getMaxEnergyStored() / 2);
        }
        if (level.getBlockEntity(txMvPos) instanceof BlockEntityWirelessSC txMv
                && level.getBlockEntity(rxMvPos) instanceof BlockEntityWirelessSC rxMv) {
            BlockEntityWirelessSC.link(txMv, rxMv);
            txMv.setBeam(true);
            rxMv.setBeam(true);
            txMv.setPowerOn(true);
            rxMv.setPowerOn(true);
            txMv.setEnergyStoredDirect(txMv.getMaxEnergyStored() / 2);
        }

        // 9. Re-validate Space Bridge, Energy Bank, Reactors, Factories & run warmup ticks
        BlockPos[] facCenters = {
                toWorld(c, axis, -38, 61, 0),
                toWorld(c, axis, 38, 61, 0),
                toWorld(c, axis, 38, 96, 0)
        };
        for (BlockPos fc : facCenters) {
            ensureBoxLoaded(level, fc.getX() - 9, fc.getZ() - 9, fc.getX() + 9, fc.getZ() + 9);
            BlockPos ctrlPos = fc.offset(0, 1, -3);
            if (level.getBlockEntity(ctrlPos) instanceof BlockEntityFactoryControllerSC ctl) {
                ctl.scanStructure(level);
                ctl.setPowerOn(true);
            }
        }
        if (level.getBlockEntity(bridgeCenter) instanceof BridgeControllerBlockEntity bridgeCtl) {
            bridgeCtl.prepareEmbassyBridge(level);
        }
        if (level.getBlockEntity(bankCtrl) instanceof BlockEntityEnergyBankControllerSC bank) {
            bank.scan(level);
        }
        EnergyNetSC.instance().invalidate(level);
        for (int t = 0; t < 4; t++) {
            if (level.getBlockEntity(singCenter) instanceof BlockEntityGeneratorSC sing) {
                MultiblockReactorsSC.tickSingular(level, sing);
            }
            if (level.getBlockEntity(tokCenter) instanceof BlockEntityGeneratorSC tok) {
                MultiblockReactorsSC.validate(tok);
            }
            if (level.getBlockEntity(svStorePos) instanceof BlockEntityEnergyStorageSC st) {
                BlockEntityEnergyStorageSC.serverTick(level, svStorePos, st.getBlockState(), st);
            }
            if (level.getBlockEntity(xvStorePos) instanceof BlockEntityEnergyStorageSC xst) {
                BlockEntityEnergyStorageSC.serverTick(level, xvStorePos, xst.getBlockState(), xst);
            }
            if (level.getBlockEntity(bankCtrl) instanceof BlockEntityEnergyBankControllerSC bank) {
                BlockEntityEnergyBankControllerSC.serverTick(level, bankCtrl, bank.getBlockState(), bank);
            }
            for (int d : new int[]{49, 47, 45, 43, 41, 39, 37}) {
                BlockPos tp = toWorld(c, axis, d, 38, 0);
                if (level.getBlockEntity(tp) instanceof BlockEntityTransformerSC tr) {
                    BlockEntityTransformerSC.serverTick(level, tp, tr.getBlockState(), tr);
                }
            }
            if (level.getBlockEntity(fieldPos) instanceof FieldGeneratorBlockEntity fg) {
                fg.serverTick();
            }
        }
        return n;
    }

    /** Finds an exterior air cell strictly outside the 7x7 factory box adjacent to a matching part. */
    @Nullable
    private static BlockPos findFactoryPartTap(ServerLevel level, BlockPos center, PlantPartKind wanted) {
        // Prefer front face (dz = -3) first so corridors at w=57/w=92 connect straight into hatches without wrapping walls
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockPos p = center.offset(dx, 1, dz);
                if (level.getBlockState(p).getBlock() instanceof BlockFactoryPartSC fp
                        && fp.getPartKind() == wanted) {
                    for (Direction dir : Direction.Plane.HORIZONTAL) {
                        BlockPos outside = p.relative(dir);
                        int ox = Math.abs(outside.getX() - center.getX());
                        int oz = Math.abs(outside.getZ() - center.getZ());
                        if (ox <= 3 && oz <= 3) continue; // never pick an interior cell!
                        var ost = level.getBlockState(outside);
                        if (ost.isAir() || ost.is(SCContent3.CONDUIT_BUNDLE.get())) {
                            return outside;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static int connectUndergroundBranch(
            ServerLevel level, BlockPos trunkPoint, BlockPos targetPos, int busY,
            @Nullable CableType cable, @Nullable PipeType pipe, boolean tube
    ) {
        BlockPos dropBottom = new BlockPos(targetPos.getX(), busY, targetPos.getZ());
        int n = layConduitLine(level, trunkPoint, dropBottom, cable, pipe, tube);
        n += layConduitLine(level, dropBottom, targetPos, cable, pipe, tube);
        return n;
    }

    private static boolean inChunkRange(int ad, int aw, int dStart, int dEnd, int wStart, int wEnd) {
        return ad >= dStart && ad <= dEnd && aw >= wStart && aw <= wEnd;
    }

    private static int buildCampusFoundation(ServerLevel level, BlockPos p, int d, int w) {
        int n = 0;
        // Solid stone-brick sub-deck down to y=-7 so underground conduit buses (y=-2..-6) sit safely in stone
        for (int depth = 2; depth <= 7; depth++) {
            BlockPos sub = p.below(depth);
            if (isSoftOrVoid(level, sub)) {
                n += put(level, sub, Blocks.STONE_BRICKS);
            }
        }
        if (Math.floorMod(d, 8) == 0 && Math.floorMod(w, 8) == 0) {
            int minY = Math.max(level.getMinBuildHeight() + 2, p.getY() - 24);
            for (int y = p.getY() - 8; y >= minY; y--) {
                BlockPos col = new BlockPos(p.getX(), y, p.getZ());
                if (!isSoftOrVoid(level, col)) break;
                n += put(level, col, Blocks.STONE_BRICKS);
            }
        }
        return n;
    }

    private static boolean isSoftOrVoid(ServerLevel level, BlockPos p) {
        var st = level.getBlockState(p);
        if (st.hasBlockEntity() || isOwnCampusBlock(st)) return false;
        return st.isAir() || !st.blocksMotion() || !st.getFluidState().isEmpty();
    }

    // -------------------------------------------------------------------------
    // Fortified Perimeter Wall (h=6), 4 Bastion Towers (h=16) & 4 Gates
    // -------------------------------------------------------------------------

    private static int buildPerimeterWallAndTowers(
            ServerLevel level, BlockPos p, int d, int w,
            Block brick, Block glass, Block lamp, Block metal
    ) {
        int n = 0;
        // 4 Corner Bastion Watch Towers (7x7, h=16)
        boolean inNW = isInside(d, w, -86, -80, 10, 16);
        boolean inNE = isInside(d, w, 80, 86, 10, 16);
        boolean inSW = isInside(d, w, -86, -80, 110, 116);
        boolean inSE = isInside(d, w, 80, 86, 110, 116);
        if (inNW || inNE || inSW || inSE) {
            int td0 = (inNW || inSW) ? -86 : 80;
            int tw0 = (inNW || inNE) ? 10 : 110;
            boolean edge = isBorder(d, w, td0, td0 + 6, tw0, tw0 + 6);
            boolean corner = (d == td0 || d == td0 + 6) && (w == tw0 || w == tw0 + 6);
            if (edge) {
                for (int y = 0; y <= 14; y++) {
                    boolean door = (y < 4) && ((d == td0 + 3 && (w == tw0 || w == tw0 + 6))
                            || (w == tw0 + 3 && (d == td0 || d == td0 + 6)))
                            && !(d == -86 || d == 86 || w == 10 || w == 116);
                    if (door) continue;
                    boolean cabGlass = !corner && y >= 10 && y <= 13;
                    n += put(level, p.above(y), cabGlass ? glass : (corner || y == 9 || y == 14 ? metal : brick));
                }
            }
            n += put(level, p.above(9), brick);
            n += put(level, p.above(15), metal);
            if (corner) n += put(level, p.above(16), lamp);
            return n;
        }

        // Main Perimeter Wall along d == +-86 or w == 10 or w == 116
        if (w >= 10 && w <= 116 && isBorder(d, w, -86, 86, 10, 116)) {
            boolean frontGate = (w == 10 && Math.abs(d) <= 5);
            boolean westTaxiGate = (w == 10 && d >= -77 && d <= -67);
            boolean eastTaxiGate = (w == 10 && d >= 67 && d <= 77);
            boolean rearGate = (w == 116 && Math.abs(d) <= 4);
            if (frontGate || westTaxiGate || eastTaxiGate) {
                boolean pillar = frontGate ? (Math.abs(d) == 5)
                        : westTaxiGate ? (d == -77 || d == -67)
                        : (d == 67 || d == 77);
                for (int y = 0; y <= 8; y++) {
                    if (!pillar && y <= 5) continue;
                    n += put(level, p.above(y), (pillar && y == 8) ? lamp : metal);
                }
                return n;
            }
            if (rearGate) {
                boolean pillar = Math.abs(d) == 4;
                for (int y = 0; y <= 7; y++) {
                    if (!pillar && y <= 4) continue;
                    n += put(level, p.above(y), (pillar && y == 7) ? lamp : metal);
                }
                return n;
            }
            boolean post = (Math.floorMod(d, 8) == 0 && (w == 10 || w == 116))
                    || (Math.floorMod(w, 8) == 0 && (d == -86 || d == 86));
            n += put(level, p.above(0), brick);
            n += put(level, p.above(1), post ? metal : brick);
            n += put(level, p.above(2), post ? metal : glass);
            n += put(level, p.above(3), post ? metal : glass);
            n += put(level, p.above(4), post ? metal : brick);
            n += put(level, p.above(5), post ? lamp : metal);
            return n;
        }
        return n;
    }

    // -------------------------------------------------------------------------
    // 11 Varied Architectural Districts (Arched Vaults, Stepped Roofs, Bio-Dome)
    // -------------------------------------------------------------------------

    private static int buildDistrictShells(
            ServerLevel level, BlockPos p, int d, int w,
            Block brick, Block glass, Block lamp, Block metal
    ) {
        int n = 0;

        // 1. Central Plaza & Dome Pavilion (open glass canopy d[-5..5], w[44..54], h=8)
        if (isInside(d, w, -5, 5, 44, 54)) {
            boolean corner = Math.abs(d) == 5 && (w == 44 || w == 54);
            if (corner) {
                for (int y = 0; y <= 7; y++) n += put(level, p.above(y), metal);
                n += put(level, p.above(8), lamp);
            }
            n += put(level, p.above(8), (Math.abs(d) <= 4 && w >= 45 && w <= 53) ? glass : metal);
            return n;
        }

        // 2. Grand Vaulted Space Bridge Terminal (d[-14..14], w[82..112], arched glass vault h=13..18)
        if (isInside(d, w, -14, 14, 82, 112)) {
            return archedVaultHall(level, p, d, w, -14, 14, 82, 112, 11, 7, true,
                    (w == 82 && Math.abs(d) <= 3) || (w == 112 && Math.abs(d) <= 3),
                    brick, glass, lamp, metal);
        }

        // 3. 2-Level Panoramic Power Center (d[16..58], w[14..41], arched steel-glass vault h=11..16)
        if (isInside(d, w, 16, 58, 14, 41)) {
            return archedVaultHall(level, p, d, w, 16, 58, 14, 41, 11, 5, false,
                    (w == 41 && d >= 30 && d <= 36) || (d == 16 && w >= 24 && w <= 28),
                    brick, glass, lamp, metal);
        }

        // 4. Ore Enrichment Complex (d[-58..-18], w[46..76], stepped hall h=9..12)
        if (isInside(d, w, -58, -18, 46, 76)) {
            return steppedIndustrialHall(level, p, d, w, -58, -18, 46, 76, 9,
                    (w == 46 && d >= -40 && d <= -36) || (d == -18 && w >= 59 && w <= 63),
                    brick, glass, lamp, metal);
        }

        // 5. Chemical & Cryogenics Complex (d[18..58], w[46..76], stepped hall h=9..12)
        if (isInside(d, w, 18, 58, 46, 76)) {
            return steppedIndustrialHall(level, p, d, w, 18, 58, 46, 76, 9,
                    (w == 46 && d >= 36 && d <= 40) || (d == 18 && w >= 59 && w <= 63),
                    brick, glass, lamp, metal);
        }

        // 6. Electronics Cleanroom, Replicator & Armory (d[18..58], w[82..111], glass-framed cleanroom h=10..12)
        if (isInside(d, w, 18, 58, 82, 111)) {
            return steppedIndustrialHall(level, p, d, w, 18, 58, 82, 111, 10,
                    (w == 82 && d >= 36 && d <= 40) || (d == 18 && w >= 94 && w <= 98),
                    brick, glass, lamp, metal);
        }

        // 7. Hevea Botanical Bio-Dome (d[-58..-18], w[82..111], real glass hemisphere h=14)
        if (isInside(d, w, -58, -18, 82, 111)) {
            double rx = 18.0D, rz = 13.5D;
            double nd = (d + 38.0D) / rx;
            double nw = (w - 96.5D) / rz;
            double r2 = nd * nd + nw * nw;
            if (r2 <= 1.05D) {
                boolean door = (w >= 82 && w <= 85 && Math.abs(d + 38) <= 2)
                        || (d >= -21 && d <= -18 && Math.abs(w - 96) <= 2);
                int domeY = (int) Math.round(14.0D * Math.sqrt(Math.max(0.0D, 1.0D - Math.min(1.0D, r2))));
                if (r2 >= 0.86D) {
                    n += put(level, p.below(), brick);
                    for (int y = 0; y <= Math.max(2, domeY); y++) {
                        if (door && y < 4) continue;
                        boolean rib = Math.abs(d + 38) <= 0 || Math.abs(w - 96) <= 0;
                        n += put(level, p.above(y), (y == 0 || rib) ? metal : glass);
                    }
                } else {
                    n += put(level, p.below(), Blocks.GRASS_BLOCK);
                    boolean rib = (d == -38 || w == 96);
                    n += put(level, p.above(Math.max(4, domeY)), rib ? metal : glass);
                }
            }
            return n;
        }

        // 8. 3-Tier Glass ATC Control Tower (d[-82..-68], w[14..28], h=22)
        if (isInside(d, w, -82, -68, 14, 28)) {
            boolean edge = isBorder(d, w, -82, -68, 14, 28);
            boolean door = (d == -68 && w >= 19 && w <= 23);
            boolean core = isInside(d, w, -79, -71, 17, 25);
            boolean coreEdge = isBorder(d, w, -79, -71, 17, 25);
            if (edge) {
                for (int y = 0; y <= 6; y++) {
                    if (door && y < 4) continue;
                    n += put(level, p.above(y), (y == 6 || (y % 3 == 0)) ? metal : (y >= 2 ? glass : brick));
                }
            }
            n += put(level, p.above(6), brick);
            if (coreEdge) {
                for (int y = 7; y <= 15; y++) {
                    n += put(level, p.above(y), (y == 15 || (y % 4 == 0)) ? metal : brick);
                }
            }
            n += put(level, p.above(15), metal);
            if (edge) {
                for (int y = 16; y <= 20; y++) {
                    boolean corner = (d == -82 || d == -68) && (w == 14 || w == 28);
                    n += put(level, p.above(y), corner ? metal : glass);
                }
                n += put(level, p.above(21), metal);
            } else {
                n += put(level, p.above(21), glass);
            }
            return n;
        }

        // 9. West & East Arched Aviation Hangars (open fronts toward runway taxiways!)
        if (isInside(d, w, -82, -61, 30, 44)) {
            return archedVaultHall(level, p, d, w, -82, -61, 30, 44, 8, 5, true,
                    (w == 30 && d >= -78 && d <= -65),
                    brick, glass, lamp, metal);
        }
        if (isInside(d, w, 61, 82, 14, 41)) {
            return archedVaultHall(level, p, d, w, 61, 82, 14, 41, 8, 5, true,
                    (w == 14 && d >= 65 && d <= 78),
                    brick, glass, lamp, metal);
        }

        // 10. Trade Promenade (d[-58..-16], w[14..41], stepped glass arcade h=7..9)
        if (isInside(d, w, -58, -16, 14, 41)) {
            return steppedIndustrialHall(level, p, d, w, -58, -16, 14, 41, 7,
                    (w == 41 && d >= -44 && d <= -30) || (d == -16 && w >= 24 && w <= 30),
                    brick, glass, lamp, metal);
        }

        // 11. Medical / Decontamination Wing (d[61..82], w[46..76], h=8..9)
        if (isInside(d, w, 61, 82, 46, 76)) {
            return steppedIndustrialHall(level, p, d, w, 61, 82, 46, 76, 8,
                    (w == 46 && d >= 69 && d <= 73),
                    brick, glass, lamp, metal);
        }

        // 12. Living Quarters (west: d[-82..-61], w[46..76] & w[82..111], h=7..8)
        if (isInside(d, w, -82, -61, 46, 76)) {
            return steppedIndustrialHall(level, p, d, w, -82, -61, 46, 76, 7,
                    (w == 46 && d >= -74 && d <= -70), brick, glass, lamp, metal);
        }
        if (isInside(d, w, -82, -61, 82, 111)) {
            return steppedIndustrialHall(level, p, d, w, -82, -61, 82, 111, 7,
                    (w == 82 && d >= -74 && d <= -70), brick, glass, lamp, metal);
        }

        // 13. Logistics Depots (east: d[61..82], w[82..111], h=8..9)
        if (isInside(d, w, 61, 82, 82, 111)) {
            return steppedIndustrialHall(level, p, d, w, 61, 82, 82, 111, 8,
                    (w == 82 && d >= 69 && d <= 73), brick, glass, lamp, metal);
        }

        // Boulevard street lamps
        if ((w == 42 || w == 77) && Math.floorMod(d, 16) == 0 && Math.abs(d) <= 80) {
            for (int y = 0; y <= 4; y++) n += put(level, p.above(y), metal);
            n += put(level, p.above(5), lamp);
        }
        return n;
    }

    /** Arched steel-and-glass barrel vault hall for flagship buildings (Space Bridge, Power Center, Hangars). */
    private static int archedVaultHall(
            ServerLevel level, BlockPos p, int d, int w,
            int d0, int d1, int w0, int w1, int wallH, int archRise, boolean alongW, boolean isDoor,
            Block brick, Block glass, Block lamp, Block metal
    ) {
        int n = 0;
        boolean edge = isBorder(d, w, d0, d1, w0, w1);
        boolean corner = (d == d0 || d == d1) && (w == w0 || w == w1);
        double spanHalf = (alongW ? (d1 - d0) : (w1 - w0)) / 2.0D;
        double mid = alongW ? (d0 + d1) / 2.0D : (w0 + w1) / 2.0D;
        double t = spanHalf <= 0.0D ? 0.0D : ((alongW ? d : w) - mid) / spanHalf;
        int roofY = wallH + (int) Math.round(archRise * Math.sqrt(Math.max(0.0D, 1.0D - t * t)));

        if (edge) {
            for (int y = 0; y < roofY; y++) {
                if (isDoor && y < 6) continue;
                boolean rib = (y == 0 || y == wallH || y == roofY - 1);
                boolean win = !corner && !rib && y >= 1 && y <= roofY - 2;
                n += put(level, p.above(y), win ? glass : (corner || rib ? metal : brick));
            }
        }
        boolean ribPos = (alongW ? Math.floorMod(w - w0, 6) == 0 : Math.floorMod(d - d0, 6) == 0);
        boolean glassRoof = Math.abs(t) < 0.72D && !ribPos;
        n += put(level, p.above(roofY), glassRoof ? glass : (ribPos ? metal : brick));
        if (!edge && Math.abs((alongW ? d : w) - mid) < 0.6D
                && (alongW ? Math.floorMod(w - w0, 8) == 4 : Math.floorMod(d - d0, 8) == 4)) {
            n += put(level, p.above(roofY - 1), lamp);
        }
        return n;
    }

    /** Stepped multi-tier industrial hall with clerestory skylight monitor (zero flat gray boxes!). */
    private static int steppedIndustrialHall(
            ServerLevel level, BlockPos p, int d, int w,
            int d0, int d1, int w0, int w1, int wallH, boolean isDoor,
            Block brick, Block glass, Block lamp, Block metal
    ) {
        int n = 0;
        boolean edge = isBorder(d, w, d0, d1, w0, w1);
        boolean corner = (d == d0 || d == d1) && (w == w0 || w == w1);
        int midD = (d0 + d1) / 2;
        int midW = (w0 + w1) / 2;
        boolean clerestory = Math.abs(d - midD) <= (d1 - d0) / 4 && Math.abs(w - midW) <= (w1 - w0) / 4;
        boolean clerestoryEdge = clerestory && (Math.abs(d - midD) == (d1 - d0) / 4 || Math.abs(w - midW) == (w1 - w0) / 4);

        if (edge) {
            for (int y = 0; y < wallH; y++) {
                if (isDoor && y < 4) continue;
                boolean win = !corner && y >= 1 && y <= wallH - 2 && (y % 4 != 0);
                n += put(level, p.above(y), win ? glass : (corner || y == wallH - 1 ? metal : brick));
            }
        }
        if (clerestoryEdge) {
            n += put(level, p.above(wallH), metal);
            n += put(level, p.above(wallH + 1), glass);
            n += put(level, p.above(wallH + 2), metal);
        } else if (clerestory) {
            n += put(level, p.above(wallH + 2), (Math.abs(d - midD) <= 3 && Math.abs(w - midW) <= 3) ? glass : brick);
        } else {
            n += put(level, p.above(wallH), edge ? metal : brick);
        }
        if (!edge && d == midD && w == midW) {
            n += put(level, p.above(wallH + 1), lamp);
        }
        return n;
    }

    // -------------------------------------------------------------------------
    // Atomic Real Multiblock & Equipment Installations
    // -------------------------------------------------------------------------

    private static int installCentralPlazaAndEllipticalDome(ServerLevel level, BlockPos c, Direction.Axis axis, String name) {
        int n = 0;
        // 1. Monolithic Elliptical Force Field Dome (Variant A) covering ALL 301-block runway + 173x107 city!
        BlockPos fieldPos = toWorld(c, axis, DOME_CENTER_D, DOME_CENTER_W, 0);
        placeFacing(level, fieldPos, SCContent5.FIELD_GENERATOR.get(), dirMinusW(axis));
        if (level.getBlockEntity(fieldPos) instanceof FieldGeneratorBlockEntity fg) {
            int rx = axis == Direction.Axis.X ? DOME_RADIUS_D : DOME_RADIUS_W;
            int rz = axis == Direction.Axis.X ? DOME_RADIUS_W : DOME_RADIUS_D;
            fg.setEllipticalDome(rx, rz, DOME_HEIGHT);
            fg.setShowShell(true);
            fg.setShowBeams(true);
            fg.setExplosionShield(true);
            fg.setRadiationShield(true);
            fg.setMobRepel(true);
            fg.setProjectileDeflect(true);
            fg.setNoSpawn(true);
            fg.setNoEnder(true);
            fg.setMagicShieldMode(FieldGeneratorBlockEntity.MAGIC_STRANGERS);
            var upg = fg.getUpgradeInventory();
            upg.setStackInSlot(0, new ItemStack(SCContent0.upgrade(UpgradeType.UNIVERSAL_TRANSFORMER).get()));
            upg.setStackInSlot(1, new ItemStack(SCContent0.upgrade(UpgradeType.ENERGY_STORAGE).get()));
            upg.setStackInSlot(2, new ItemStack(SCContent0.upgrade(UpgradeType.ENERGY_STORAGE).get()));
            upg.setStackInSlot(3, new ItemStack(SCContent0.upgrade(UpgradeType.ENERGY_STORAGE).get()));
            fg.setEnergyStoredDirect(fg.getMaxEnergyStored());
            fg.setPowerOn(true);
            fg.serverTick();
            fg.markDirtyAndSync();
            n++;
        }

        // 2. Settlement Core & Embassy Ring flanking the Dome Generator
        n += put(level, toWorld(c, axis, 0, 46, 0), SCContent9.SETTLEMENT_CORE.get());
        BlockPos ringPos = toWorld(c, axis, 0, 50, 0);
        n += put(level, ringPos, SCContent9.EMBASSY_RING.get());
        if (level.getBlockEntity(ringPos) instanceof EmbassyRingBlockEntity ring) {
            ring.setEmbassyName(name);
            ring.setChanged();
        }

        // 3. Four Plaza Charge Pads (2 HV + 2 MV, Trust 10+)
        Object[][] pads = {
                {8, 46, Tier.HV}, {-8, 46, Tier.HV},
                {8, 52, Tier.MV}, {-8, 52, Tier.MV}
        };
        for (Object[] pd : pads) {
            BlockPos pp = toWorld(c, axis, (int) pd[0], (int) pd[1], 0);
            level.setBlock(pp, SCContent2.CHARGE_PADS.get((Tier) pd[2]).get().defaultBlockState(), Block.UPDATE_ALL);
            if (level.getBlockEntity(pp) instanceof BlockEntityEnergyStorageSC st) {
                st.setEnergyStoredDirect(st.getMaxEnergyStored());
                st.setPowerOn(true);
            }
            n++;
        }
        return n;
    }

    private static int installSpaceBridgeTerminal(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        BlockPos bridgeCenter = toWorld(c, axis, 0, 97, 0);
        int cx = bridgeCenter.getX();
        int baseY = bridgeCenter.getY();
        int zRing = bridgeCenter.getZ();

        ensureBoxLoaded(level, cx - 11, zRing - 11, cx + 11, zRing + 11);
        for (int u = -4; u <= 4; u++) {
            for (int v = 0; v <= 8; v++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(new BlockPos(cx + u, baseY + v, zRing + dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }

        placeFacing(level, new BlockPos(cx, baseY, zRing), SCContent8.BRIDGE_CONTROLLER.get(), Direction.NORTH);
        level.setBlock(new BlockPos(cx - 3, baseY, zRing), SCContent8.BRIDGE_CAPACITOR.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx - 2, baseY, zRing), SCContent8.BRIDGE_NAV_COMPUTER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx - 1, baseY, zRing), SCContent8.BRIDGE_ENERGY_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx + 1, baseY, zRing), SCContent8.BRIDGE_GAS_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx + 2, baseY, zRing), SCContent8.BRIDGE_MASS_COMPENSATOR.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx + 3, baseY, zRing), SCContent8.BRIDGE_RING_COOLER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx, baseY, zRing + 1), SCContent8.BRIDGE_PORTAL_SHIELD.get().defaultBlockState(), Block.UPDATE_ALL);

        for (int u = -3; u <= 3; u++) {
            for (int v = 1; v <= 7; v++) {
                if (Math.abs(u) == 3 || v == 1 || v == 7) {
                    level.setBlock(new BlockPos(cx + u, baseY + v, zRing),
                            SCContent5.GRAVITY_COIL.get().defaultBlockState(), Block.UPDATE_ALL);
                    n++;
                }
            }
        }
        level.setBlock(new BlockPos(cx - 4, baseY, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx + 4, baseY, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx - 4, baseY + 8, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx + 4, baseY + 8, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);

        level.setBlock(new BlockPos(cx - 3, baseY, zRing - 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx + 3, baseY, zRing - 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx - 3, baseY, zRing + 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(new BlockPos(cx + 3, baseY, zRing + 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);

        // Quantum Translator inside the Terminal foyer
        BlockPos qPos = toWorld(c, axis, 11, 92, 0);
        placeFacing(level, qPos, SCContent2.QUANTUM_TRANSLATOR.get(), dirMinusW(axis));
        if (level.getBlockEntity(qPos) instanceof BlockEntityWirelessSC qBe) {
            qBe.setEnergyStoredDirect(qBe.getMaxEnergyStored());
            qBe.setPowerOn(true);
        }

        if (level.getBlockEntity(bridgeCenter) instanceof BridgeControllerBlockEntity ctl) {
            ctl.prepareEmbassyBridge(level);
        }

        return n + 19;
    }

    private static int installPowerCenter(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        Block lead = SCContent1.LEAD_BLOCK.get();
        Block leadGlass = SCContent1.LEAD_GLASS.get();
        Block gravCoil = SCContent5.GRAVITY_COIL.get();
        Block tokCoil = SCContent5.TOKAMAK_COIL.get();

        // 1. Singular Reactor SV (7x5x7) centered at (d=22, w=22, y=2) -> d[19..25], w[19..25], y[0..4]
        BlockPos singCenter = toWorld(c, axis, 22, 22, 2);
        ensureBoxLoaded(level, singCenter.getX() - 6, singCenter.getZ() - 6, singCenter.getX() + 32, singCenter.getZ() + 26);
        for (int y = -2; y <= 2; y++) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    BlockPos p = singCenter.offset(x, y, z);
                    int cheb = Math.max(Math.abs(x), Math.abs(z));
                    if (Math.abs(y) == 2 || cheb == 3) {
                        boolean panorama = Math.abs(y) <= 1 && cheb == 3
                                && ((Math.abs(z) == 3 && Math.abs(x) <= 1) || (Math.abs(x) == 3 && Math.abs(z) <= 1));
                        level.setBlock(p, (panorama ? leadGlass : lead).defaultBlockState(), Block.UPDATE_ALL);
                    } else if (Math.abs(y) == 1 && cheb == 1) {
                        level.setBlock(p, gravCoil.defaultBlockState(), Block.UPDATE_ALL);
                    } else {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                    n++;
                }
            }
        }
        level.setBlock(toWorld(c, axis, 20, 19, 1), SCContent5.CAPSULE_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 24, 19, 1), SCContent5.DATA_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        BlockPos svStorePos = toWorld(c, axis, 25, 22, 1);
        placeFacing(level, svStorePos, SCContent2.ENERGY_STORAGES.get(Tier.SV).get(), dirPlusD(axis));
        if (level.getBlockEntity(svStorePos) instanceof BlockEntityEnergyStorageSC st) {
            st.setEnergyStoredDirect(st.getMaxEnergyStored() / 2);
            st.setPowerOn(true);
        }
        Block singTank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SINGULAR).get();
        BlockPos[] singTanks = {
                toWorld(c, axis, 19, 24, 1),
                toWorld(c, axis, 25, 20, 1),
                toWorld(c, axis, 25, 24, 1),
                toWorld(c, axis, 24, 25, 1)
        };
        SCFluidId[] singFluids = {
                SCFluidId.LIQUID_HELIUM, SCFluidId.DEUTERIUM, SCFluidId.ARGON, SCFluidId.SINGULAR_MATTER
        };
        for (int i = 0; i < singTanks.length; i++) {
            fillTankBlock(level, singTanks[i], singTank, singFluids[i], 0.75D);
        }
        placeFacing(level, singCenter, SCContent4.generatorBlock(GeneratorType.SINGULAR_REACTOR).get(), dirMinusW(axis));
        if (level.getBlockEntity(singCenter) instanceof BlockEntityGeneratorSC gen) {
            SingularReactorStateSC st = gen.getSingularState();
            st.embassySustained = true;
            st.phase = SingularReactorStateSC.PHASE_RUN;
            st.mass = SingularReactorStateSC.AUTO_TARGET;
            st.containment = 100.0F;
            st.event = SingularReactorStateSC.EVENT_NONE;
            gen.setIgnitedDirectFromHook(true);
            gen.setPowerOn(true);
            MultiblockReactorsSC.validate(gen);
            MultiblockReactorsSC.tickSingular(level, gen);
            gen.markDirtyAndSync();
            n++;
        }

        // 2. Tokamak XV (7x3x7) centered at (d=22, w=33, y=1) -> d[19..25], w[30..36], y[0..2]
        BlockPos tokCenter = toWorld(c, axis, 22, 33, 1);
        for (int y = -1; y <= 1; y++) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    BlockPos p = tokCenter.offset(x, y, z);
                    int cheb = Math.max(Math.abs(x), Math.abs(z));
                    if (Math.abs(y) == 1 || cheb == 3) {
                        boolean panorama = y == 0 && cheb == 3
                                && ((Math.abs(z) == 3 && Math.abs(x) <= 1) || (Math.abs(x) == 3 && Math.abs(z) <= 1));
                        level.setBlock(p, (panorama ? leadGlass : lead).defaultBlockState(), Block.UPDATE_ALL);
                    } else {
                        level.setBlock(p, tokCoil.defaultBlockState(), Block.UPDATE_ALL);
                    }
                    n++;
                }
            }
        }
        level.setBlock(toWorld(c, axis, 20, 30, 1), SCContent5.DATA_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        BlockPos xvStorePos = toWorld(c, axis, 25, 33, 1);
        placeFacing(level, xvStorePos, SCContent2.ENERGY_STORAGES.get(Tier.XV).get(), dirPlusD(axis));
        if (level.getBlockEntity(xvStorePos) instanceof BlockEntityEnergyStorageSC st) {
            st.setEnergyStoredDirect(st.getMaxEnergyStored() / 2);
            st.setPowerOn(true);
        }
        Block scTank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SUPERCONDUCTOR).get();
        BlockPos[] tokTanks = {
                toWorld(c, axis, 19, 31, 1),
                toWorld(c, axis, 19, 35, 1),
                toWorld(c, axis, 25, 31, 1),
                toWorld(c, axis, 25, 35, 1)
        };
        SCFluidId[] tokFluids = {
                SCFluidId.DEUTERIUM, SCFluidId.LIQUID_HELIUM, SCFluidId.ARGON, SCFluidId.HEAVY_WATER
        };
        for (int i = 0; i < tokTanks.length; i++) {
            fillTankBlock(level, tokTanks[i], scTank, tokFluids[i], 0.75D);
        }
        placeFacing(level, tokCenter, SCContent4.generatorBlock(GeneratorType.TOKAMAK_XV).get(), dirMinusW(axis));
        if (level.getBlockEntity(tokCenter) instanceof BlockEntityGeneratorSC tokGen) {
            tokGen.setPowerOn(false);
            MultiblockReactorsSC.validate(tokGen);
            tokGen.markDirtyAndSync();
            n++;
        }

        // 3. Energy Bank 5x5x5 (SV) spanning d[31..35], w[20..24], y[0..4]
        BlockPos ctrlPos = toWorld(c, axis, 33, 20, 1);
        BlockPos in1Pos = toWorld(c, axis, 31, 22, 1);
        BlockPos in2Pos = toWorld(c, axis, 35, 22, 1);
        BlockPos outPos = toWorld(c, axis, 33, 24, 1);
        Block port = SCContent2.ENERGY_BANK_PORTS.get(Tier.SV).get();
        for (int dd = -2; dd <= 2; dd++) {
            for (int dy = 0; dy <= 4; dy++) {
                for (int dw = -2; dw <= 2; dw++) {
                    BlockPos bp = toWorld(c, axis, 33 + dd, 22 + dw, dy);
                    int b = (Math.abs(dd) == 2 ? 1 : 0) + (dy == 0 || dy == 4 ? 1 : 0) + (Math.abs(dw) == 2 ? 1 : 0);
                    if (b >= 2) level.setBlock(bp, SCContent2.ENERGY_BANK_CASING.get().defaultBlockState(), Block.UPDATE_ALL);
                    else if (b == 0) level.setBlock(bp, SCContent2.ENERGY_BANK_CELL16.get().defaultBlockState(), Block.UPDATE_ALL);
                    else if (bp.equals(ctrlPos)) level.setBlock(bp, SCContent2.ENERGY_BANK_CONTROLLER.get().defaultBlockState()
                            .setValue(BlockEnergyBankControllerSC.HORIZONTAL_FACING, dirMinusW(axis)), Block.UPDATE_ALL);
                    else if (bp.equals(in1Pos) || bp.equals(in2Pos)) level.setBlock(bp, port.defaultBlockState()
                            .setValue(BlockEnergyBankPortSC.OUT, false), Block.UPDATE_ALL);
                    else if (bp.equals(outPos)) level.setBlock(bp, port.defaultBlockState()
                            .setValue(BlockEnergyBankPortSC.OUT, true), Block.UPDATE_ALL);
                    else level.setBlock(bp, SCContent2.ENERGY_BANK_GLASS.get().defaultBlockState(), Block.UPDATE_ALL);
                    n++;
                }
            }
        }
        if (level.getBlockEntity(ctrlPos) instanceof BlockEntityEnergyBankControllerSC bankCtl) {
            bankCtl.scan(level);
            if (bankCtl.isFormed()) {
                bankCtl.setEnergyDirect(Math.round(bankCtl.getCapacity() * 0.65D));
            }
        }

        // 4. 7-Stage Cascading Transformer Substation along w=38, y=0 (d=49..37) using ConduitBundles!
        Tier[] trTiers = {Tier.XV, Tier.QV, Tier.IV, Tier.EV, Tier.HV, Tier.MV, Tier.LV};
        CableType[] outCables = {
                CableType.EXO, CableType.QUANTUM, CableType.NIOBIUM_TITANIUM,
                CableType.SUPERCONDUCTOR, CableType.TUNGSTEN, CableType.SILVER, CableType.COPPER_INSULATED
        };
        for (int i = 0; i < trTiers.length; i++) {
            int dPos = 49 - i * 2;
            BlockPos tp = toWorld(c, axis, dPos, 38, 0);
            Direction highFace = (i == 0) ? dirMinusW(axis) : dirPlusD(axis);
            level.setBlock(tp, SCContent2.TRANSFORMERS.get(trTiers[i]).get().defaultBlockState()
                    .setValue(BlockTransformerSC.FACING, highFace)
                    .setValue(BlockTransformerSC.STEP_UP, false), Block.UPDATE_ALL);
            if (level.getBlockEntity(tp) instanceof BlockEntityTransformerSC tr) {
                tr.setAmpLimit(BlockEntityTransformerSC.AMP_MAX);
                tr.setBreakerEnabled(true);
                tr.setPowerOn(true);
            }
            n += placeConduit(level, toWorld(c, axis, dPos - 1, 38, 0), outCables[i], null, false);
            n++;
        }

        // 5. EU <-> FE Converter at (52, 31, 0)
        BlockPos convPos = toWorld(c, axis, 52, 31, 0);
        placeFacing(level, convPos, SCContent2.ENERGY_CONVERTER.get(), dirMinusD(axis));
        if (level.getBlockEntity(convPos) instanceof BlockEntityEnergyBase cBe) {
            cBe.setEnergyStoredDirect(cBe.getMaxEnergyStored());
            cBe.setPowerOn(true);
        }
        n++;

        // 6. Rooftop Solar Array (Si -> GaAs -> Nano -> Quantum -> Exo) on Power Center upper terrace
        GeneratorType[] solars = {
                GeneratorType.SOLAR_SI, GeneratorType.SOLAR_GAAS, GeneratorType.SOLAR_NANO,
                GeneratorType.SOLAR_QUANTUM, GeneratorType.SOLAR_EXO
        };
        for (int i = 0; i < solars.length; i++) {
            BlockPos sp = toWorld(c, axis, 39 + i * 2, 22, 17);
            placeFacing(level, sp, SCContent4.generatorBlock(solars[i]).get(), dirMinusW(axis));
            if (level.getBlockEntity(sp) instanceof BlockEntityGeneratorSC sGen) {
                sGen.setPowerOn(true);
            }
            n++;
        }

        // 7. Two Wireless TX Towers on Power Center roof (HV -> ATC Tower, MV -> East Hangar)
        BlockPos txHvPos = toWorld(c, axis, 18, 17, 17);
        BlockPos txMvPos = toWorld(c, axis, 56, 17, 17);
        placeFacing(level, txHvPos, SCContent2.WIRELESS_TX.get(Tier.HV).get(), dirMinusD(axis));
        placeFacing(level, txMvPos, SCContent2.WIRELESS_TX.get(Tier.MV).get(), dirPlusD(axis));
        n += 2;

        return n;
    }

    private static int installOreHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyAdvancedFactory(level, toWorld(c, axis, -38, 61, 0), PlantKind.ORES_ADV);
        // 4 LV/MV Workshop machines (Trust 10+)
        Block[] workshop = {
                SCContent0.CRUSHER.get(),
                SCContent4.machineBlock(MachineType.ELECTRIC_FURNACE).get(),
                SCContent4.machineBlock(MachineType.ORE_WASHER).get(),
                SCContent4.machineBlock(MachineType.CENTRIFUGE).get()
        };
        for (int i = 0; i < workshop.length; i++) {
            BlockPos mp = toWorld(c, axis, -26 + i, 52, 0);
            placeFacing(level, mp, workshop[i], dirMinusW(axis));
            if (level.getBlockEntity(mp) instanceof BlockEntityEnergyBase eb) {
                eb.setEnergyStoredDirect(eb.getMaxEnergyStored());
                eb.setPowerOn(true);
            }
            n++;
        }
        // Water Intake over water source + Ore input barrel
        BlockPos waterPos = toWorld(c, axis, -46, 61, 0);
        level.setBlock(waterPos.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        placeFacing(level, waterPos, SCContent3.WATER_INTAKE.get(), dirPlusD(axis));
        put(level, toWorld(c, axis, -38, 54, 0), Blocks.BARREL);
        return n + 2;
    }

    private static int installChemHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyAdvancedFactory(level, toWorld(c, axis, 38, 61, 0), PlantKind.CHEMISTRY_ADV);
        Block tank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get();
        int[][] tankOffsets = {{24, 54}, {27, 54}, {30, 54}, {46, 54}, {49, 54}, {52, 54}};
        SCFluidId[] fluids = {
                SCFluidId.HCL, SCFluidId.HF, SCFluidId.NAOH,
                SCFluidId.HYDROGEN, SCFluidId.OXYGEN, SCFluidId.LIQUID_HELIUM
        };
        for (int i = 0; i < tankOffsets.length; i++) {
            fillTankBlock(level, toWorld(c, axis, tankOffsets[i][0], tankOffsets[i][1], 0), tank, fluids[i], 0.65D);
            n++;
        }
        BlockPos waterPos = toWorld(c, axis, 48, 61, 0);
        level.setBlock(waterPos.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        placeFacing(level, waterPos, SCContent3.WATER_INTAKE.get(), dirMinusD(axis));
        placeFacing(level, toWorld(c, axis, 48, 64, 0), SCContent3.DISPOSAL_TANK.get(), dirMinusD(axis));
        return n + 2;
    }

    private static int installElectronicsHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyAdvancedFactory(level, toWorld(c, axis, 38, 96, 0), PlantKind.ELECTRONICS_ADV);

        // Replicator XV (Trust 50+)
        BlockPos repPos = toWorld(c, axis, 25, 90, 0);
        placeFacing(level, repPos, SCContent5.REPLICATOR.get(), dirMinusW(axis));
        if (level.getBlockEntity(repPos) instanceof BlockEntityEnergyBase eb) {
            eb.setEnergyStoredDirect(eb.getMaxEnergyStored());
            eb.setPowerOn(true);
        }

        // Armor Station (Trust 10+) & Singular Station (Trust 50+)
        BlockPos armorPos = toWorld(c, axis, 23, 98, 0);
        placeFacing(level, armorPos, SCContent7.ARMOR_STATION.get(), dirMinusW(axis));
        if (level.getBlockEntity(armorPos) instanceof ArmorStationBlockEntity aBe) {
            aBe.setEnergyStoredDirect(aBe.getMaxEnergyStored());
            aBe.setPowerOn(true);
        }
        BlockPos singPos = toWorld(c, axis, 27, 104, 0);
        placeFacing(level, singPos, SCContent7.SINGULAR_STATION.get(), dirMinusW(axis));
        if (level.getBlockEntity(singPos) instanceof SingularStationBlockEntity sBe) {
            sBe.setEnergyStoredDirect(sBe.getMaxEnergyStored());
            sBe.setPowerOn(true);
        }
        return n + 3;
    }

    private static int installHeveaBioDome(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        int[][] trees = {{-46, 98}, {-38, 102}, {-30, 98}, {-44, 90}, {-32, 90}};
        for (int[] t : trees) {
            BlockPos base = toWorld(c, axis, t[0], t[1], 0);
            n += put(level, base.below(), Blocks.GRASS_BLOCK);
            for (int y = 0; y <= 4; y++) {
                n += put(level, base.above(y), SCContent1.HEVEA_LOG.get());
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 4; dy <= 6; dy++) {
                        if (dy == 6 && Math.abs(dx) + Math.abs(dz) > 1) continue;
                        if (dx == 0 && dz == 0 && dy == 4) continue;
                        n += put(level, base.offset(dx, dy, dz), SCContent1.HEVEA_LEAVES.get());
                    }
                }
            }
        }
        // Working TreeFarm & AutoFarm + Water Intake inside the glass bio-dome
        BlockPos tfPos = toWorld(c, axis, -38, 92, 0);
        BlockPos afPos = toWorld(c, axis, -26, 92, 0);
        placeFacing(level, tfPos, SCContent5.TREEFARM.get(), dirMinusW(axis));
        placeFacing(level, afPos, SCContent5.AUTOFARM.get(), dirMinusW(axis));
        if (level.getBlockEntity(tfPos) instanceof BlockEntityEnergyBase teb) {
            teb.setEnergyStoredDirect(teb.getMaxEnergyStored());
            teb.setPowerOn(true);
        }
        if (level.getBlockEntity(afPos) instanceof BlockEntityEnergyBase aeb) {
            aeb.setEnergyStoredDirect(aeb.getMaxEnergyStored());
            aeb.setPowerOn(true);
        }
        BlockPos bioWater = toWorld(c, axis, -32, 92, 0);
        level.setBlock(bioWater.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        placeFacing(level, bioWater, SCContent3.WATER_INTAKE.get(), dirMinusW(axis));
        return n + 3;
    }

    /** Builds a real formed 7x3x7 Advanced Factory (ORES_ADV / CHEMISTRY_ADV / ELECTRONICS_ADV). */
    private static int buildEmbassyAdvancedFactory(ServerLevel level, BlockPos center, PlantKind kind) {
        int side = kind.footprintSide();
        int height = 3;
        int mid = side / 2;
        int minX = center.getX() - mid;
        int minZ = center.getZ() - mid;
        int baseY = center.getY();
        ensureBoxLoaded(level, center.getX() - side - 2, center.getZ() - side - 2,
                center.getX() + side + 2, center.getZ() + side + 2);

        MachineType[] interior = ShowcaseWorldBuilderSC.optimalFactoryInterior(kind, height);
        int hotMachines = 0;
        long peakEu = 0L;
        boolean hasEuv = false;
        for (MachineType mt : interior) {
            peakEu += mt.euPerTick();
            if (mt == MachineType.STEPPER || mt == MachineType.STEPPER_EV
                    || mt == MachineType.ION_IMPLANTER || mt == MachineType.EUV_LITHOGRAPH) {
                hotMachines++;
            }
            if (mt == MachineType.EUV_LITHOGRAPH) hasEuv = true;
        }
        int neededRadiators = kind.hasRadiator() ? hotMachines * 2 : 0;
        long socketVolt = hasEuv ? Tier.XV.getVoltage() : kind.baseTier().getVoltage();
        int neededSockets = (int) Math.max(2L, Math.min(12L, (peakEu + socketVolt - 1L) / socketVolt));

        PlantPartKind[][][] shellPlan = new PlantPartKind[side][height][side];
        for (int dx = 0; dx < side; dx++) {
            for (int dy = 0; dy < height; dy++) {
                for (int dz = 0; dz < side; dz++) {
                    boolean shell = dx == 0 || dx == side - 1 || dy == 0 || dy == height - 1 || dz == 0 || dz == side - 1;
                    shellPlan[dx][dy][dz] = shell ? PlantPartKind.CASING : null;
                }
            }
        }
        shellPlan[mid][1][0] = PlantPartKind.CONTROLLER;
        shellPlan[mid - 1][1][0] = PlantPartKind.ITEM_HATCH;
        shellPlan[mid + 1][1][0] = PlantPartKind.FLUID_HATCH;
        if (side == 7) {
            shellPlan[1][1][0] = PlantPartKind.ITEM_HATCH;
            shellPlan[side - 2][1][0] = PlantPartKind.FLUID_HATCH;
            if (kind == PlantKind.CHEMISTRY_ADV) {
                shellPlan[side - 1][1][mid - 1] = PlantPartKind.FLUID_HATCH;
                shellPlan[side - 1][1][mid + 1] = PlantPartKind.FLUID_HATCH;
            }
        }
        shellPlan[mid][height - 1][0] = PlantPartKind.VENT;

        int placedSockets = 0;
        for (int dy = 1; dy <= height - 2 && placedSockets < neededSockets; dy++) {
            for (int dx = 1; dx < side - 1 && placedSockets < neededSockets; dx++) {
                if (shellPlan[dx][dy][side - 1] == PlantPartKind.CASING) {
                    shellPlan[dx][dy][side - 1] = PlantPartKind.SOCKET;
                    placedSockets++;
                }
            }
            for (int dz = side - 2; dz >= 1 && placedSockets < neededSockets; dz--) {
                if (shellPlan[0][dy][dz] == PlantPartKind.CASING) {
                    shellPlan[0][dy][dz] = PlantPartKind.SOCKET;
                    placedSockets++;
                }
                if (placedSockets < neededSockets && shellPlan[side - 1][dy][dz] == PlantPartKind.CASING) {
                    shellPlan[side - 1][dy][dz] = PlantPartKind.SOCKET;
                    placedSockets++;
                }
            }
        }
        if (placedSockets < neededSockets && shellPlan[mid][0][0] == PlantPartKind.CASING) {
            shellPlan[mid][0][0] = PlantPartKind.SOCKET;
        }

        int placedRadiators = 0;
        for (int dz = 1; dz < side - 1 && placedRadiators < neededRadiators; dz++) {
            for (int dx = 1; dx < side - 1 && placedRadiators < neededRadiators; dx++) {
                if (shellPlan[dx][height - 1][dz] == PlantPartKind.CASING) {
                    shellPlan[dx][height - 1][dz] = PlantPartKind.RADIATOR;
                    placedRadiators++;
                }
            }
        }
        for (int dz = 0; dz < side && placedRadiators < neededRadiators; dz++) {
            for (int dx = 0; dx < side && placedRadiators < neededRadiators; dx++) {
                if (shellPlan[dx][height - 1][dz] == PlantPartKind.CASING) {
                    shellPlan[dx][height - 1][dz] = PlantPartKind.RADIATOR;
                    placedRadiators++;
                }
            }
        }
        if (shellPlan[mid][height - 1][mid] == PlantPartKind.CASING) {
            shellPlan[mid][height - 1][mid] = PlantPartKind.VENT;
        }

        int placed = 0;
        for (int dx = 0; dx < side; dx++) {
            for (int dy = 0; dy < height; dy++) {
                for (int dz = 0; dz < side; dz++) {
                    BlockPos p = new BlockPos(minX + dx, baseY + dy, minZ + dz);
                    PlantPartKind part = shellPlan[dx][dy][dz];
                    if (part == null) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        continue;
                    }
                    BlockState st = SCContent6.plantBlock(kind, part).get().defaultBlockState();
                    if (st.hasProperty(BlockFactoryPartSC.FACING)) {
                        Direction face = dz == 0 ? Direction.NORTH
                                : dz == side - 1 ? Direction.SOUTH
                                : dx == 0 ? Direction.WEST : Direction.EAST;
                        st = st.setValue(BlockFactoryPartSC.FACING, face);
                    }
                    level.setBlock(p, st, Block.UPDATE_ALL);
                    placed++;
                }
            }
        }

        int inner = side - 2;
        int idx = 0;
        for (int iz = 1; iz <= inner; iz++) {
            for (int ix = 1; ix <= inner; ix++) {
                if (idx >= interior.length) break;
                MachineType mt = interior[idx++];
                Block mb = mt == MachineType.CRUSHER
                        ? SCContent0.CRUSHER.get()
                        : SCContent4.machineBlock(mt).get();
                placeFacing(level, new BlockPos(minX + ix, baseY + 1, minZ + iz), mb, Direction.NORTH);
                placed++;
            }
        }

        BlockPos ctrlPos = new BlockPos(minX + mid, baseY + 1, minZ);
        if (level.getBlockEntity(ctrlPos) instanceof BlockEntityFactoryControllerSC ctl) {
            ctl.scanStructure(level);
            ctl.setPowerOn(true);
            BlockEntityFactoryControllerSC.serverTick(level, ctrlPos, ctl.getBlockState(), ctl);
        }
        return placed;
    }

    /** Spawns each Embassy Tuner & Warden inside the exact chunk slice that contains its home coordinate. */
    private static int spawnCampusCrewForSlice(
            ServerLevel level, BlockPos c, Direction.Axis axis,
            int dStart, int dEnd, int wStart, int wEnd
    ) {
        int n = 0;
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        NpcProfessionKind[] merchants = {
                NpcProfessionKind.QUARTERMASTER,
                NpcProfessionKind.TECHNOLOGIST,
                NpcProfessionKind.METALLURGIST,
                NpcProfessionKind.GAS_TECH,
                NpcProfessionKind.ARMOURER,
                NpcProfessionKind.SALVAGER
        };
        int[][] mOff = {
                {-44, 20}, {-34, 20}, {-24, 20},
                {-44, 34}, {-34, 34}, {-24, 34}
        };
        for (int i = 0; i < merchants.length; i++) {
            int md = mOff[i][0], mw = mOff[i][1];
            if (!inChunkRange(md, mw, dStart, dEnd, wStart, wEnd)) continue;
            BlockPos mp = toWorld(c, axis, md, mw, 0);
            n += put(level, toWorld(c, axis, md, mw + (i < 3 ? 2 : -2), 0), metal);
            if (spawnTunerIfAbsent(level, mp, merchants[i], false)) n++;
        }

        // Ambassador (ELDER) & Dispatcher on Central Plaza beside the Embassy Ring
        if (inChunkRange(-4, 52, dStart, dEnd, wStart, wEnd)) {
            if (spawnTunerIfAbsent(level, toWorld(c, axis, -4, 52, 0), NpcProfessionKind.ELDER, true)) n++;
        }
        if (inChunkRange(4, 52, dStart, dEnd, wStart, wEnd)) {
            if (spawnTunerIfAbsent(level, toWorld(c, axis, 4, 52, 0), NpcProfessionKind.DISPATCHER, false)) n++;
        }

        // 10 Armored Embassy Wardens patrolling gates, plaza, hangars & perimeter
        NpcProfessionKind[] ranks = {
                NpcProfessionKind.CAPTAIN, NpcProfessionKind.CAPTAIN,
                NpcProfessionKind.SENIOR_WARDEN, NpcProfessionKind.SENIOR_WARDEN,
                NpcProfessionKind.SENIOR_WARDEN, NpcProfessionKind.SENTRY,
                NpcProfessionKind.SENTRY, NpcProfessionKind.SENTRY,
                NpcProfessionKind.SENTRY, NpcProfessionKind.SENTRY
        };
        int[][] gOff = {
                {-6, 12, 0}, {6, 12, 0}, {0, 112, 0},
                {-10, 48, 0}, {10, 48, 0}, {-72, 28, 0},
                {72, 12, 0}, {-40, 44, 0}, {40, 44, 0},
                {0, 78, 0}
        };
        for (int i = 0; i < ranks.length; i++) {
            if (!inChunkRange(gOff[i][0], gOff[i][1], dStart, dEnd, wStart, wEnd)) continue;
            BlockPos gp = toWorld(c, axis, gOff[i][0], gOff[i][1], gOff[i][2]);
            if (level.getEntitiesOfClass(SettlementWardenEntitySC.class, new AABB(gp).inflate(4.0)).isEmpty()) {
                Mob m = SCContent10.entityType(SubstrateMobKind.WARDEN).create(level);
                if (m instanceof SettlementWardenEntitySC warden) {
                    warden.setRank(ranks[i]);
                    warden.setPersistenceRequired();
                    warden.moveTo(gp.getX() + 0.5, gp.getY() + 0.1, gp.getZ() + 0.5, 0.0F, 0.0F);
                    level.addFreshEntity(warden);
                    n++;
                }
            }
        }
        return n;
    }

    private static int installAtcAndWestHangar(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        // ATC Tower Relay + Mast + Wireless RX (HV)
        BlockPos towerCenter = toWorld(c, axis, -75, 21, 0);
        n += put(level, towerCenter.above(22), SCContent9.RELAY.get());
        n += put(level, towerCenter.above(23), SCContent9.RELAY_MAST.get());
        n += put(level, towerCenter.above(24), SCContent9.RELAY_MAST.get());
        placeFacing(level, toWorld(c, axis, -75, 21, 23), SCContent2.WIRELESS_RX.get(Tier.HV).get(), dirPlusD(axis));

        // West Hangar dock plates & beacon
        for (int d = -76; d <= -67; d++) {
            for (int w = 33; w <= 41; w++) {
                n += put(level, toWorld(c, axis, d, w, -1), SCContent9.DOCK_PLATE.get());
            }
        }
        n += put(level, toWorld(c, axis, -72, 37, 0), SCContent9.DOCK_BEACON.get());
        return n;
    }

    private static int installEastHangar(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        // East Hangar dock plates, beacon & Wireless RX (MV) on roof
        for (int d = 67; d <= 76; d++) {
            for (int w = 18; w <= 36; w++) {
                n += put(level, toWorld(c, axis, d, w, -1), SCContent9.DOCK_PLATE.get());
            }
        }
        n += put(level, toWorld(c, axis, 71, 27, 0), SCContent9.DOCK_BEACON.get());
        placeFacing(level, toWorld(c, axis, 71, 27, 14), SCContent2.WIRELESS_RX.get(Tier.MV).get(), dirMinusD(axis));
        return n;
    }

    private static int installMedicalLabAndDepots(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        // Powered Decontamination Shower in Medical Lab
        BlockPos showerPos = toWorld(c, axis, 71, 60, 0);
        placeFacing(level, showerPos, SCContent5.SHOWER.get(), dirPlusW(axis));
        if (level.getBlockEntity(showerPos) instanceof BlockEntityEnergyBase eb) {
            eb.setEnergyStoredDirect(eb.getMaxEnergyStored());
            eb.setPowerOn(true);
        }
        n++;

        // Cargo racks & barrels inside Logistics Depot (66, 96 connects via pneumatic tube to Electronics!)
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        int[][] depots = {
                {66, 90}, {66, 96}, {66, 102}, {74, 90}, {74, 96}, {74, 102}
        };
        for (int[] dp : depots) {
            BlockPos p = toWorld(c, axis, dp[0], dp[1], 0);
            if (dp[0] == 66 && dp[1] == 96) {
                n += put(level, p, Blocks.BARREL);
            } else {
                n += put(level, p, metal);
                n += put(level, p.above(), Blocks.BARREL);
            }
        }
        return n;
    }

    private static int installLivingQuartersInteriors(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        int[][] rooms = {
                {-75, 56}, {-67, 56}, {-75, 68}, {-67, 68},
                {-75, 92}, {-67, 92}, {-75, 104}, {-67, 104}
        };
        for (int[] r : rooms) {
            BlockPos p = toWorld(c, axis, r[0], r[1], 0);
            n += put(level, p, Blocks.CRAFTING_TABLE);
            n += put(level, p.above(2), lamp);
        }
        return n;
    }

    private static void fillTankBlock(ServerLevel level, BlockPos p, Block tank, SCFluidId fluid, double ratio) {
        level.setBlock(p, tank.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(p) instanceof BlockEntityTankSC tbe) {
            int cap = tbe.getTank().getCapacity();
            tbe.getTank().fill(new FluidStack(SCFluids.source(fluid).get(), (int) (cap * ratio)), FluidAction.EXECUTE);
            tbe.setChanged();
        }
    }

    private static boolean spawnTunerIfAbsent(ServerLevel level, BlockPos pos, NpcProfessionKind prof, boolean ambassadorName) {
        level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        var existing = level.getEntitiesOfClass(SettlementTunerEntitySC.class, new AABB(pos).inflate(4.5));
        for (var e : existing) {
            if (e.getProfession() == prof) return false;
        }
        Mob m = SCContent10.entityType(SubstrateMobKind.TUNER).create(level);
        if (m instanceof SettlementTunerEntitySC tuner) {
            tuner.setProfession(prof);
            if (ambassadorName) {
                tuner.setCustomName(Component.translatable(prof.langKey(true)));
            }
            tuner.setPersistenceRequired();
            tuner.moveTo(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, 0.0F, 0.0F);
            return level.addFreshEntity(tuner);
        }
        return false;
    }

    private static void ensureBoxLoaded(ServerLevel level, int minX, int minZ, int maxX, int maxZ) {
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
    }

    private static void placeFacing(ServerLevel level, BlockPos pos, Block block, Direction dir) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, dir);
        } else if (state.hasProperty(BlockStateProperties.FACING)) {
            state = state.setValue(BlockStateProperties.FACING, dir);
        }
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }
}
