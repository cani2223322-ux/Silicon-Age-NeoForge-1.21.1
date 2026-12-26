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
import com.sc.logistics.ConduitKind;
import com.sc.logistics.ConduitMode;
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
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * Chunk-sliced fortified Silicon Age Mega-Embassy Tech-City builder:
 * - Sweeping elliptical fortified perimeter wall (WALL_RD=180, WALL_RW=98) matching the approved aerial mockup,
 *   with 8 bastion watchtowers, front/rear gates, and West/East aviation portals enclosing the entire 301-block runway.
 * - Single monolithic elliptical Force Field Dome (Variant A: R_D=188, R_W=108, H=62) covering BOTH runway and fortress.
 * - 100% axis-safe campus-coordinate placement (both Direction.Axis.X AND Direction.Axis.Z!):
 *   Space Bridge 7x7 ALWAYS faces straight down the avenue; all 3 Advanced 7x3x7 Factories orient their hatches
 *   to the front exterior corridor (w=57/92) and sockets to the back wall (w=64/99) with zero conduit collisions!
 * - Cable-safe Transformer cascade amp limits (LV/MV/HV = AMP_2, EV..XV = AMP_4, NEVER AMP_MAX) and explicit side roles.
 * - Solid ground-reaching retaining walls & deep piers (no 24-block floating stilts over rivers/valleys).
 * - Sealed arched barrel-vault roofs (zero sky gaps), bright ceiling lamp grids, and richly furnished Silicon Age interiors.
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

    public static final double WALL_RD = 180.0D;
    public static final double WALL_RW = 98.0D;
    public static final int OUTER_MIN_D = -184;
    public static final int OUTER_MAX_D = 184;
    public static final int OUTER_MIN_W = -54;
    public static final int OUTER_MAX_W = 150;

    private static final int SKY_CLEAR_INNER = 26;
    private static final int SKY_CLEAR_OUTER = 20;
    private static final int SHELL_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    // 8 elliptical bastion watchtower centers (d, w) evenly spaced along the fortress arc
    private static final int[][] BASTION_TOWERS = computeBastionCenters();

    private static int[][] computeBastionCenters() {
        int[][] towers = new int[8][2];
        for (int k = 0; k < 8; k++) {
            double ang = Math.toRadians(22.5D + k * 45.0D);
            towers[k][0] = (int) Math.round(WALL_RD * Math.cos(ang));
            towers[k][1] = (int) Math.round(DOME_CENTER_W + WALL_RW * Math.sin(ang));
        }
        return towers;
    }

    public static double wallEllipseNorm(int d, int w) {
        double nd = d / WALL_RD;
        double nw = (w - DOME_CENTER_W) / WALL_RW;
        return nd * nd + nw * nw;
    }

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

    private static void setConduitSideMode(
            ServerLevel level, BlockPos p, Direction side, ConduitKind kind, ConduitMode mode
    ) {
        if (level.getBlockEntity(p) instanceof BlockEntityConduitBundleSC be && be.hasChannel(kind)) {
            be.setMode(kind, side, mode);
        }
    }

    /** Lays a continuous BlockConduitBundleSC line strictly in campus (d, w, y) space! */
    private static int layCampusConduit(
            ServerLevel level,
            BlockPos c,
            Direction.Axis axis,
            int d0, int w0, int y0,
            int d1, int w1, int y1,
            boolean wFirst,
            @Nullable CableType cable,
            @Nullable PipeType pipe,
            boolean tube
    ) {
        int n = 0;
        int d = d0, w = w0, y = y0;
        n += placeConduit(level, toWorld(c, axis, d, w, y), cable, pipe, tube);
        if (wFirst) {
            while (w != w1) {
                w += Integer.compare(w1, w);
                n += placeConduit(level, toWorld(c, axis, d, w, y), cable, pipe, tube);
            }
            while (d != d1) {
                d += Integer.compare(d1, d);
                n += placeConduit(level, toWorld(c, axis, d, w, y), cable, pipe, tube);
            }
        } else {
            while (d != d1) {
                d += Integer.compare(d1, d);
                n += placeConduit(level, toWorld(c, axis, d, w, y), cable, pipe, tube);
            }
            while (w != w1) {
                w += Integer.compare(w1, w);
                n += placeConduit(level, toWorld(c, axis, d, w, y), cable, pipe, tube);
            }
        }
        while (y != y1) {
            y += Integer.compare(y1, y);
            n += placeConduit(level, toWorld(c, axis, d, w, y), cable, pipe, tube);
        }
        return n;
    }

    /** Connects an underground bus trunk (dTrunk, wTrunk, busY) directly to a target block (td, tw, ty) in campus space. */
    private static int connectCampusBranch(
            ServerLevel level,
            BlockPos c,
            Direction.Axis axis,
            int dTrunk, int wTrunk, int busY,
            int td, int tw, int ty,
            @Nullable CableType cable,
            @Nullable PipeType pipe,
            boolean tube
    ) {
        int n = layCampusConduit(level, c, axis, dTrunk, wTrunk, busY, td, tw, busY, false, cable, pipe, tube);
        n += layCampusConduit(level, c, axis, td, tw, busY, td, tw, ty, false, cable, pipe, tube);
        return n;
    }

    /** Sets transparent glass trench cover directly over underground conduits on boulevards. */
    private static void placeGlassTrenchAbove(ServerLevel level, BlockPos c, Direction.Axis axis, int d, int w) {
        BlockPos floorPos = toWorld(c, axis, d, w, -1);
        var existing = level.getBlockState(floorPos);
        if (!existing.hasBlockEntity()) {
            level.setBlock(floorPos, SCContent9.SETTLEMENT_GLASS.get().defaultBlockState(), SHELL_FLAGS);
        }
    }

    @Nullable
    private static int[] bastionTowerFor(int d, int w) {
        for (int[] t : BASTION_TOWERS) {
            if (Math.abs(d - t[0]) <= 3 && Math.abs(w - t[1]) <= 3) {
                return t;
            }
        }
        return null;
    }

    /** Builds one chunk's slice of the elliptical Mega-Embassy fortress, outer park, roads, and varied buildings. */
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

        int dStart = Math.max(OUTER_MIN_D, d0);
        int dEnd = Math.min(OUTER_MAX_D, d0 + 15);
        int wStart = Math.max(OUTER_MIN_W, w0);
        int wEnd = Math.min(OUTER_MAX_W, w0 + 15);
        if (dStart > dEnd || wStart > wEnd) return 0;

        Block brick = SCContent9.rock(SubstrateRockKind.SETTLEMENT_BRICK).get();
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block trace = SCContent9.rock(SubstrateRockKind.COPPER_TRACE).get();
        Block node = SCContent9.rock(SubstrateRockKind.TRACE_NODE).get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block apron = SCContent9.airfield(AirfieldBlockKind.APRON).get();
        Block yellow = SCContent9.airfield(AirfieldBlockKind.MARK_YELLOW).get();

        // 1. Elliptical fortress deck, retaining wall, 8 bastion towers, landscaped grounds & 13 districts
        for (int d = dStart; d <= dEnd; d++) {
            for (int w = wStart; w <= wEnd; w++) {
                double ell = wallEllipseNorm(d, w);
                int[] tower = bastionTowerFor(d, w);
                boolean inInnerCity = isInside(d, w, CAMPUS_MIN_D, CAMPUS_MAX_D, CAMPUS_MIN_W, CAMPUS_MAX_W);
                if (ell > 1.028D && tower == null && !inInnerCity) {
                    continue;
                }

                BlockPos p = toWorld(c, axis, d, w, 0);
                boolean onRunway = Math.abs(w) <= EmbassyWorldGenSC.RUNWAY_HALF_WIDTH;

                int clearH = inInnerCity ? SKY_CLEAR_INNER : SKY_CLEAR_OUTER;
                for (int y = 0; y < clearH; y++) {
                    clearSkyAir(level, p.above(y));
                }

                // Floor (never overwrite runway asphalt strip |w| <= 5 — runway slice places it cleanly)
                if (!onRunway) {
                    Block floorBlock;
                    if (inInnerCity) {
                        if (w < 10) {
                            boolean taxiway = (d >= -77 && d <= -67) || (d >= 67 && d <= 77);
                            floorBlock = (w == 6 && Math.floorMod(d, 4) < 2) ? yellow
                                    : (taxiway && (d == -72 || d == 72)) ? yellow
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
                    } else {
                        // Outer landscaped belt inside the elliptical fortress wall
                        boolean outerRingRoad = ell >= 0.86D && ell <= 0.96D;
                        boolean mainApproach = Math.abs(d) <= 3 && (w < 6 || w > 116);
                        boolean runwayApron = Math.abs(w) <= 9;
                        if (outerRingRoad || mainApproach) {
                            floorBlock = (Math.abs(d) == 0 && (w < 6 || w > 116)) ? trace : brick;
                        } else if (runwayApron) {
                            floorBlock = apron;
                        } else if (ell > 0.955D || tower != null) {
                            floorBlock = metal;
                        } else {
                            floorBlock = Blocks.GRASS_BLOCK;
                        }
                    }
                    n += put(level, p.below(), floorBlock);
                }

                if (withFoundation && !onRunway) {
                    n += buildCampusFoundation(level, p, d, w, ell, inInnerCity, tower != null);
                }

                // Elliptical fortress wall + 8 bastion watchtowers + aviation/road gates
                if (tower != null) {
                    n += buildBastionTower(level, p, d, w, tower[0], tower[1], brick, glass, lamp, metal);
                } else if (ell >= 0.952D && ell <= 1.008D) {
                    n += buildEllipticalWallBlock(level, p, d, w, brick, glass, lamp, metal);
                } else if (inInnerCity) {
                    // Low sleek metallic plaza curb bollards around the inner city (open at roads/taxiways!)
                    n += buildInnerCurb(level, p, d, w, lamp, metal);
                    if (w >= 13 && w <= 112 && d >= -83 && d <= 83) {
                        n += buildDistrictShells(level, p, d, w, brick, glass, lamp, metal);
                    }
                } else if (!onRunway && ell < 0.85D && w > 12 && Math.floorMod(d, 20) == 0 && Math.floorMod(w, 20) == 0) {
                    // Subtle park pathway beacon lamps in the green belt
                    n += put(level, p, metal);
                    n += put(level, p.above(1), lamp);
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
        if (inChunkRange(-38, 27, dStart, dEnd, wStart, wEnd)) {
            n += installTradePromenadeInteriors(level, c, axis);
        }
        n += spawnCampusCrewForSlice(level, c, axis, dStart, dEnd, wStart, wEnd);

        return n;
    }

    /**
     * Lays & verifies 100% BlockConduitBundleSC multi-channel power, fluid & item buses strictly
     * in campus (d, w, y) space with ZERO raw BlockCableSC, ZERO conduits inside factories, and
     * ZERO dangling dead-end pipe/tube stubs.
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
        BlockPos singCenter = toWorld(c, axis, 22, 22, 2);
        BlockPos svStorePos = toWorld(c, axis, 25, 22, 1);
        BlockPos tokCenter = toWorld(c, axis, 22, 33, 1);
        BlockPos xvStorePos = toWorld(c, axis, 25, 33, 1);
        BlockPos bankCtrl = toWorld(c, axis, 33, 20, 1);

        // 1. SV Bus (CableType.SINGULAR) at y = -2:
        //    Singular Reactor SV Storage (25, 22, 1) -> Energy Bank IN-1 (31, 22, 1)
        n += layCampusConduit(level, c, axis, 26, 22, 1, 30, 22, 1, false, CableType.SINGULAR, null, false);
        //    Energy Bank OUT (33, 24, 1) -> drop (33, 25, -2) -> XV Transformer HIGH (49, 37, 0)
        n += layCampusConduit(level, c, axis, 33, 25, 1, 33, 25, -2, false, CableType.SINGULAR, null, false);
        n += layCampusConduit(level, c, axis, 33, 25, -2, 49, 37, -2, false, CableType.SINGULAR, null, false);
        n += layCampusConduit(level, c, axis, 49, 37, -2, 49, 37, 0, false, CableType.SINGULAR, null, false);
        //    Energy Bank OUT -> Central Elliptical Dome Generator (0, 48, 0) -> Space Bridge Energy Port (-1, 97, 0)
        n += layCampusConduit(level, c, axis, 33, 25, -2, 0, 25, -2, false, CableType.SINGULAR, null, false);
        n += layCampusConduit(level, c, axis, 0, 25, -2, 0, 48, -2, false, CableType.SINGULAR, null, false);
        n += placeConduit(level, fieldPos.below(), CableType.SINGULAR, null, false);
        n += layCampusConduit(level, c, axis, 0, 48, -2, -1, 97, -2, true, CableType.SINGULAR, null, false);
        n += placeConduit(level, toWorld(c, axis, -1, 97, -1), CableType.SINGULAR, null, false);
        for (int w = 48; w <= 96; w += 2) {
            placeGlassTrenchAbove(level, c, axis, 0, w);
        }

        // 2. Solar Array (y = 17, d = 39..47, w = 22) -> riser -> Energy Bank IN-2 (35, 22, 1)
        n += layCampusConduit(level, c, axis, 47, 22, 16, 37, 22, 16, false, CableType.EXO, null, false);
        n += layCampusConduit(level, c, axis, 37, 22, 16, 37, 22, 1, false, CableType.EXO, null, false);
        n += placeConduit(level, toWorld(c, axis, 36, 22, 1), CableType.EXO, null, false);

        // 3. XV Bus (CableType.EXO) at y = -3:
        //    Tokamak XV Storage (25, 33, 1) -> XV Transformer out (48, 38, 0) -> Replicator XV (25, 90, 0)
        //                                   -> Quantum Translator (11, 92, 0)
        n += layCampusConduit(level, c, axis, 26, 33, 1, 26, 33, -3, false, CableType.EXO, null, false);
        n += layCampusConduit(level, c, axis, 26, 33, -3, 48, 38, -3, false, CableType.EXO, null, false);
        n += layCampusConduit(level, c, axis, 48, 38, 0, 48, 38, -3, false, CableType.EXO, null, false);
        n += connectCampusBranch(level, c, axis, 48, 38, -3, 25, 90, -1, CableType.EXO, null, false);
        n += connectCampusBranch(level, c, axis, 48, 38, -3, 11, 92, -1, CableType.EXO, null, false);

        // 4. HV Bus (CableType.TUNGSTEN) at y = -4:
        //    HV Transformer out (40, 38, 0) -> drop (40, 39, -4)
        n += layCampusConduit(level, c, axis, 40, 38, 0, 40, 39, 0, true, CableType.TUNGSTEN, null, false);
        n += layCampusConduit(level, c, axis, 40, 39, 0, 40, 39, -4, false, CableType.TUNGSTEN, null, false);

        //    Back-wall factory sockets (ZERO interior factory crossing!):
        //    ORES_ADV back wall w=64 -> tap (-38, 65, 1) -> y=-4
        //    CHEMISTRY_ADV back wall w=64 -> tap (38, 65, 1) -> y=-4
        //    ELECTRONICS_ADV back wall w=99 -> tap (38, 100, 1) -> y=-4
        n += connectCampusBranch(level, c, axis, 40, 39, -4, -38, 65, 1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, 40, 39, -4, 38, 65, 1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, 40, 39, -4, 38, 100, 1, CableType.TUNGSTEN, null, false);
        //    Singular Station, EU-FE Converter, HV Charge Pads (plaza + hangars), HV machines & Wireless TX (HV)
        n += connectCampusBranch(level, c, axis, 40, 39, -4, 27, 104, -1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, 40, 39, -4, 52, 31, -1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, 40, 39, -4, 8, 46, -1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, 40, 39, -4, -8, 46, -1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, 40, 39, -4, -64, 34, -1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, 40, 39, -4, 64, 36, -1, CableType.TUNGSTEN, null, false);
        //    Chem Hall HV gas machines (54, 58..60)
        for (int w = 58; w <= 59; w++) {
            n += connectCampusBranch(level, c, axis, 40, 39, -4, 54, w, -1, CableType.TUNGSTEN, null, false);
        }
        //    Electronics Hall HV litho bench (54, 88..91)
        for (int w = 88; w <= 91; w++) {
            n += connectCampusBranch(level, c, axis, 40, 39, -4, 54, w, -1, CableType.TUNGSTEN, null, false);
        }
        //    Wireless TX (HV) riser on Power Center corner (18, 17, 0..16)
        n += connectCampusBranch(level, c, axis, 40, 39, -4, 18, 17, 16, CableType.TUNGSTEN, null, false);

        // 5. MV Bus (CableType.SILVER) at y = -5:
        //    MV Transformer out (38, 38, 0) -> drop (38, 40, -5)
        n += layCampusConduit(level, c, axis, 38, 38, 0, 38, 40, 0, true, CableType.SILVER, null, false);
        n += layCampusConduit(level, c, axis, 38, 40, 0, 38, 40, -5, false, CableType.SILVER, null, false);
        n += connectCampusBranch(level, c, axis, 38, 40, -5, 23, 98, -1, CableType.SILVER, null, false);
        n += connectCampusBranch(level, c, axis, 38, 40, -5, 8, 52, -1, CableType.SILVER, null, false);
        n += connectCampusBranch(level, c, axis, 38, 40, -5, -8, 52, -1, CableType.SILVER, null, false);
        //    Ore Hall MV bench (-52, 52..54)
        for (int w = 52; w <= 54; w++) {
            n += connectCampusBranch(level, c, axis, 38, 40, -5, -52, w, -1, CableType.SILVER, null, false);
        }
        //    Chem Hall MV bench (22, 52..55)
        for (int w = 52; w <= 55; w++) {
            n += connectCampusBranch(level, c, axis, 38, 40, -5, 22, w, -1, CableType.SILVER, null, false);
        }
        //    Electronics Hall MV cleanroom bench (22, 88..93)
        for (int w = 88; w <= 93; w++) {
            n += connectCampusBranch(level, c, axis, 38, 40, -5, 22, w, -1, CableType.SILVER, null, false);
        }
        //    Wireless TX (MV) riser on Power Center corner (56, 17, 0..16)
        n += connectCampusBranch(level, c, axis, 38, 40, -5, 56, 17, 16, CableType.SILVER, null, false);

        // 6. LV Bus (CableType.COPPER_INSULATED) at y = -6:
        //    LV Transformer out (36, 38, 0) -> drop (36, 41, -6)
        n += layCampusConduit(level, c, axis, 36, 38, 0, 36, 41, 0, true, CableType.COPPER_INSULATED, null, false);
        n += layCampusConduit(level, c, axis, 36, 41, 0, 36, 41, -6, false, CableType.COPPER_INSULATED, null, false);
        //    Ore Hall LV workshop line (-28..-23, 52)
        for (int d = -28; d <= -23; d++) {
            n += connectCampusBranch(level, c, axis, 36, 41, -6, d, 52, -1, CableType.COPPER_INSULATED, null, false);
        }
        //    Bio-Dome TreeFarm & AutoFarm
        n += connectCampusBranch(level, c, axis, 36, 41, -6, -38, 92, -1, CableType.COPPER_INSULATED, null, false);
        n += connectCampusBranch(level, c, axis, 36, 41, -6, -26, 92, -1, CableType.COPPER_INSULATED, null, false);
        //    Medical Wing: 3 Decontamination Showers (66, 60), (71, 60), (76, 60)
        for (int d : new int[]{66, 71, 76}) {
            n += connectCampusBranch(level, c, axis, 36, 41, -6, d, 60, -1, CableType.COPPER_INSULATED, null, false);
        }

        // 7. Exterior PTFE Fluid & Pneumatic Item Lines (strictly OUTSIDE all 7x3x7 factory walls, ZERO stubs!)
        //    Ore Hall (box d[-41..-35], w[58..64]):
        //      Water Intake (-46, 57, 0) -> PTFE -> (-37, 57, 1) -> FLUID_HATCH (-37, 58, 1)
        n += layCampusConduit(level, c, axis, -46, 57, 1, -37, 57, 1, false, null, PipeType.PTFE, false);
        setConduitSideMode(level, toWorld(c, axis, -46, 57, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        setConduitSideMode(level, toWorld(c, axis, -37, 57, 1), dirPlusW(axis), ConduitKind.PIPE, ConduitMode.INSERT);
        //      Ore Barrel (-39, 55, 0) -> Pneumatic Tube -> (-39, 57, 1) -> ITEM_HATCH (-39, 58, 1)
        n += layCampusConduit(level, c, axis, -39, 55, 1, -39, 57, 1, true, null, null, true);
        setConduitSideMode(level, toWorld(c, axis, -39, 55, 1), Direction.DOWN, ConduitKind.TUBE, ConduitMode.EXTRACT);
        setConduitSideMode(level, toWorld(c, axis, -39, 57, 1), dirPlusW(axis), ConduitKind.TUBE, ConduitMode.INSERT);

        //    Chem Hall (box d[35..41], w[58..64]):
        //      6 Tungsten Tanks at d={27,30,33,43,46,49}, w=54 + Water Intake at (52, 56, 0)
        //      -> clean straight manifold along w=56, y=1 branching at (39, 57, 1) into FLUID_HATCH (39, 58, 1)
        n += layCampusConduit(level, c, axis, 27, 56, 1, 52, 56, 1, false, null, PipeType.PTFE, false);
        setConduitSideMode(level, toWorld(c, axis, 52, 56, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        for (int td : new int[]{27, 30, 33, 43, 46, 49}) {
            n += layCampusConduit(level, c, axis, td, 54, 1, td, 56, 1, true, null, PipeType.PTFE, false);
            setConduitSideMode(level, toWorld(c, axis, td, 54, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        }
        n += placeConduit(level, toWorld(c, axis, 39, 57, 1), null, PipeType.PTFE, false);
        setConduitSideMode(level, toWorld(c, axis, 39, 57, 1), dirPlusW(axis), ConduitKind.PIPE, ConduitMode.INSERT);

        //    Bio-Dome: Water Intake (-32, 92, 0) -> PTFE -> TreeFarm (-38, 92) & AutoFarm (-26, 92)
        n += layCampusConduit(level, c, axis, -38, 92, 1, -26, 92, 1, false, null, PipeType.PTFE, false);
        setConduitSideMode(level, toWorld(c, axis, -32, 92, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        setConduitSideMode(level, toWorld(c, axis, -38, 92, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.INSERT);
        setConduitSideMode(level, toWorld(c, axis, -26, 92, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.INSERT);

        //    Electronics Hall (box d[35..41], w[93..99]) <-> Logistics Depot Barrel (66, 92, 0):
        //      Straight pneumatic tube along w=92, y=1 touching ITEM_HATCH (37, 93, 1)!
        n += layCampusConduit(level, c, axis, 66, 92, 1, 37, 92, 1, false, null, null, true);
        setConduitSideMode(level, toWorld(c, axis, 66, 92, 1), Direction.DOWN, ConduitKind.TUBE, ConduitMode.EXTRACT);
        setConduitSideMode(level, toWorld(c, axis, 37, 92, 1), dirPlusW(axis), ConduitKind.TUBE, ConduitMode.INSERT);

        //    Medical Wing: Water Intake (79, 58, 0) + 2 Steel Tanks (73, 57) & (76, 57) -> 3 Showers (66, 71, 76, w=60)
        n += layCampusConduit(level, c, axis, 66, 58, 1, 79, 58, 1, false, null, PipeType.PTFE, false);
        setConduitSideMode(level, toWorld(c, axis, 79, 58, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        for (int td : new int[]{73, 76}) {
            n += placeConduit(level, toWorld(c, axis, td, 57, 1), null, PipeType.PTFE, false);
            setConduitSideMode(level, toWorld(c, axis, td, 57, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        }
        for (int sd : new int[]{66, 71, 76}) {
            n += placeConduit(level, toWorld(c, axis, sd, 59, 1), null, PipeType.PTFE, false);
            n += placeConduit(level, toWorld(c, axis, sd, 60, 1), null, PipeType.PTFE, false);
            setConduitSideMode(level, toWorld(c, axis, sd, 60, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.INSERT);
        }

        // 8. Link Wireless TX -> RX visible energy beams!
        BlockPos txHvPos = toWorld(c, axis, 18, 17, 17);
        BlockPos txMvPos = toWorld(c, axis, 56, 17, 17);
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

        // 9. Re-validate Space Bridge, Energy Bank, Reactors, ALL 3 Factories & run warmup ticks
        int[][] facCoords = {{-38, 61}, {38, 61}, {38, 96}};
        for (int[] fc : facCoords) {
            BlockPos centerPos = toWorld(c, axis, fc[0], fc[1], 0);
            ensureBoxLoaded(level, centerPos.getX() - 9, centerPos.getZ() - 9, centerPos.getX() + 9, centerPos.getZ() + 9);
            BlockPos ctrlPos = toWorld(c, axis, fc[0], fc[1] - 3, 1);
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

    private static boolean inChunkRange(int ad, int aw, int dStart, int dEnd, int wStart, int wEnd) {
        return ad >= dStart && ad <= dEnd && aw >= wStart && aw <= wEnd;
    }

    private static int buildCampusFoundation(
            ServerLevel level, BlockPos p, int d, int w, double ell, boolean inInnerCity, boolean inTower
    ) {
        int n = 0;
        int deckDepth = inInnerCity ? 7 : 3;
        for (int depth = 2; depth <= deckDepth; depth++) {
            BlockPos sub = p.below(depth);
            if (isSoftOrVoid(level, sub)) {
                n += put(level, sub, Blocks.STONE_BRICKS);
            }
        }
        // Continuous solid retaining wall along the elliptical fortress perimeter & bastion towers,
        // plus deep 2x2 support piers every 16 blocks across the interior — ALWAYS reaching real solid ground!
        boolean retainingWall = inTower || ell >= 0.935D;
        int md = Math.floorMod(d, 16);
        int mw = Math.floorMod(w, 16);
        boolean deepPier = (md == 0 || md == 1) && (mw == 0 || mw == 1);
        if (!retainingWall && !deepPier) {
            return n;
        }
        int minY = level.getMinBuildHeight() + 2;
        for (int y = p.getY() - (deckDepth + 1); y >= minY; y--) {
            BlockPos col = new BlockPos(p.getX(), y, p.getZ());
            if (!isSoftOrVoid(level, col)) break;
            n += put(level, col, Blocks.STONE_BRICKS);
        }
        return n;
    }

    private static boolean isSoftOrVoid(ServerLevel level, BlockPos p) {
        var st = level.getBlockState(p);
        if (st.hasBlockEntity() || isOwnCampusBlock(st)) return false;
        return st.isAir() || !st.blocksMotion() || !st.getFluidState().isEmpty();
    }

    // -------------------------------------------------------------------------
    // Sweeping Elliptical Fortified Wall (h=6), 8 Bastion Towers (h=16) & Gates
    // -------------------------------------------------------------------------

    private static int buildBastionTower(
            ServerLevel level, BlockPos p, int d, int w, int tcD, int tcW,
            Block brick, Block glass, Block lamp, Block metal
    ) {
        int n = 0;
        int td0 = tcD - 3, td1 = tcD + 3;
        int tw0 = tcW - 3, tw1 = tcW + 3;
        boolean edge = isBorder(d, w, td0, td1, tw0, tw1);
        boolean corner = (d == td0 || d == td1) && (w == tw0 || w == tw1);
        if (edge) {
            for (int y = 0; y <= 14; y++) {
                boolean door = (y < 4) && (d == tcD || w == tcW) && wallEllipseNorm(d, w) < 0.96D;
                if (door) continue;
                boolean cabGlass = !corner && y >= 10 && y <= 13;
                n += put(level, p.above(y), cabGlass ? glass : (corner || y == 9 || y == 14 ? metal : brick));
            }
        }
        n += put(level, p.above(9), brick);
        n += put(level, p.above(15), metal);
        if (corner) n += put(level, p.above(16), lamp);
        else if (d == tcD && w == tcW) n += put(level, p.above(14), lamp);
        return n;
    }

    private static int buildEllipticalWallBlock(
            ServerLevel level, BlockPos p, int d, int w,
            Block brick, Block glass, Block lamp, Block metal
    ) {
        int n = 0;
        // 4 Fortified Gates: Front Main, Rear Service, West & East Aviation Runway Portals
        boolean frontGate = Math.abs(d) <= 5 && w < 0;
        boolean rearGate = Math.abs(d) <= 4 && w > 116;
        boolean runwayPortal = Math.abs(w) <= 7 && Math.abs(d) > 120;
        if (frontGate || rearGate) {
            boolean pillar = frontGate ? (Math.abs(d) == 5) : (Math.abs(d) == 4);
            for (int y = 0; y <= 8; y++) {
                if (!pillar && y <= 5) continue;
                n += put(level, p.above(y), (pillar && y == 8) ? lamp : metal);
            }
            return n;
        }
        if (runwayPortal) {
            boolean pillar = Math.abs(w) == 7;
            for (int y = 0; y <= 10; y++) {
                if (!pillar && y <= 7) continue;
                n += put(level, p.above(y), (pillar && y == 10) ? lamp : metal);
            }
            return n;
        }
        boolean post = Math.floorMod(d + w, 10) == 0;
        n += put(level, p.above(0), brick);
        n += put(level, p.above(1), post ? metal : brick);
        n += put(level, p.above(2), post ? metal : glass);
        n += put(level, p.above(3), post ? metal : glass);
        n += put(level, p.above(4), post ? metal : brick);
        n += put(level, p.above(5), post ? lamp : metal);
        return n;
    }

    private static int buildInnerCurb(ServerLevel level, BlockPos p, int d, int w, Block lamp, Block metal) {
        if (!(w >= 10 && w <= 116 && isBorder(d, w, CAMPUS_MIN_D, CAMPUS_MAX_D, 10, CAMPUS_MAX_W))) {
            return 0;
        }
        boolean open = (Math.abs(d) <= 6 && (w == 10 || w == 116))
                || (w == 10 && ((d >= -78 && d <= -66) || (d >= 66 && d <= 78)))
                || (Math.abs(d) == CAMPUS_MAX_D && ((w >= 41 && w <= 46) || (w >= 76 && w <= 81)));
        if (open) return 0;
        if (Math.floorMod(d + w, 12) == 0) {
            int n = put(level, p.above(0), metal);
            n += put(level, p.above(1), lamp);
            return n;
        }
        return 0;
    }

    // -------------------------------------------------------------------------
    // 13 Varied Architectural Districts (Sealed Arched Vaults, Stepped Roofs, Bio-Dome)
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
            if ((Math.abs(d) == 2 && (w == 46 || w == 52))) {
                n += put(level, p.above(7), lamp);
            }
            return n;
        }

        // 2. Grand Vaulted Space Bridge Terminal (d[-14..14], w[82..112], sealed arched glass vault)
        if (isInside(d, w, -14, 14, 82, 112)) {
            return archedVaultHall(level, p, d, w, -14, 14, 82, 112, 11, 7, true,
                    (w == 82 && Math.abs(d) <= 4) || (w == 112 && Math.abs(d) <= 3),
                    brick, glass, lamp, metal);
        }

        // 3. 2-Level Panoramic Power Center (d[16..58], w[14..41], sealed arched steel-glass vault)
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

        // 6. Electronics Cleanroom, Replicator & Armory (d[18..58], w[82..111], glass cleanroom h=10..12)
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
                    if (Math.floorMod(d, 8) == 0 && Math.floorMod(w, 8) == 0 && r2 < 0.65D) {
                        n += put(level, p.above(Math.max(3, domeY - 1)), lamp);
                    }
                }
            }
            return n;
        }

        // 8. 3-Tier Glass ATC Control Tower (d[-82..-68], w[14..28], h=22)
        if (isInside(d, w, -82, -68, 14, 28)) {
            boolean edge = isBorder(d, w, -82, -68, 14, 28);
            boolean door = (d == -68 && w >= 19 && w <= 23);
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

        // 9. West & East Sealed Arched Aviation Hangars (open fronts toward runway taxiways!)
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

        // 11. Medical / Decontamination Wing (d[61..82], w[46..76], h=8..10)
        if (isInside(d, w, 61, 82, 46, 76)) {
            return steppedIndustrialHall(level, p, d, w, 61, 82, 46, 76, 8,
                    (w == 46 && d >= 69 && d <= 73),
                    brick, glass, lamp, metal);
        }

        // 12. Living Quarters (west: d[-82..-61], w[46..76] & w[82..111], h=7..9)
        if (isInside(d, w, -82, -61, 46, 76)) {
            return steppedIndustrialHall(level, p, d, w, -82, -61, 46, 76, 7,
                    (w == 46 && d >= -74 && d <= -70), brick, glass, lamp, metal);
        }
        if (isInside(d, w, -82, -61, 82, 111)) {
            return steppedIndustrialHall(level, p, d, w, -82, -61, 82, 111, 7,
                    (w == 82 && d >= -74 && d <= -70), brick, glass, lamp, metal);
        }

        // 13. Logistics Depots (east: d[61..82], w[82..111], h=8..10)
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

    /**
     * Sealed arched steel-and-glass barrel vault hall:
     * fills vertical curve steps down to the outward neighbor's roof height so ZERO sky slits appear along the eaves!
     * Includes bright twin-row ceiling lamps + wall sconces every 6 blocks.
     */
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
        double offset = (alongW ? d : w) - mid;
        double t = spanHalf <= 0.0D ? 0.0D : offset / spanHalf;
        double tOut = spanHalf <= 0.0D ? 1.0D : Math.min(1.0D, (Math.abs(offset) + 1.0D) / spanHalf);
        int roofY = wallH + (int) Math.round(archRise * Math.sqrt(Math.max(0.0D, 1.0D - Math.min(1.0D, t * t))));
        int roofYOut = wallH + (int) Math.round(archRise * Math.sqrt(Math.max(0.0D, 1.0D - tOut * tOut)));

        if (edge) {
            for (int y = 0; y < roofY; y++) {
                if (isDoor && y < 6) continue;
                boolean rib = (y == 0 || y == wallH || y == roofY - 1);
                boolean win = !corner && !rib && y >= 1 && y <= roofY - 2;
                boolean sconce = !isDoor && !corner && y == 3 && (alongW ? Math.floorMod(w - w0, 6) == 3 : Math.floorMod(d - d0, 6) == 3);
                n += put(level, p.above(y), sconce ? lamp : (win ? glass : (corner || rib ? metal : brick)));
            }
        }
        boolean ribPos = (alongW ? Math.floorMod(w - w0, 6) == 0 : Math.floorMod(d - d0, 6) == 0);
        boolean glassRoof = Math.abs(t) < 0.72D && !ribPos;
        int sealBottom = Math.min(roofY, roofYOut);
        for (int y = sealBottom; y <= roofY; y++) {
            Block b = (y == roofY) ? (glassRoof ? glass : (ribPos ? metal : brick)) : (ribPos ? metal : brick);
            n += put(level, p.above(y), b);
        }
        // Bright twin-row + centerline ceiling lighting every 6 blocks
        if (!edge) {
            int lenCoord = alongW ? (w - w0) : (d - d0);
            int spanCoord = (int) Math.round(Math.abs(offset));
            boolean lenLamp = Math.floorMod(lenCoord, 6) == 3;
            boolean spanLamp = spanCoord == 0 || spanCoord == Math.max(4, (int) (spanHalf * 0.48D));
            if (lenLamp && spanLamp) {
                n += put(level, p.above(roofY - 1), lamp);
            }
        }
        return n;
    }

    /** Stepped multi-tier industrial hall with clerestory skylight monitor & full 6-block ceiling lamp grid. */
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
                boolean sconce = !isDoor && !corner && y == 3 && (Math.floorMod(d - d0, 6) == 3 || Math.floorMod(w - w0, 6) == 3);
                n += put(level, p.above(y), sconce ? lamp : (win ? glass : (corner || y == wallH - 1 ? metal : brick)));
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
        // Bright interior ceiling lamp grid every 6 blocks + recessed floor lights every 10 blocks
        if (!edge && Math.floorMod(d - d0, 6) == 3 && Math.floorMod(w - w0, 6) == 3) {
            n += put(level, p.above(clerestory ? wallH + 1 : wallH - 1), lamp);
        }
        if (!edge && Math.floorMod(d - d0, 10) == 5 && Math.floorMod(w - w0, 10) == 5) {
            n += put(level, p.below(1), lamp);
        }
        return n;
    }

    // -------------------------------------------------------------------------
    // Atomic Real Multiblock & Equipment Installations
    // -------------------------------------------------------------------------

    private static int installCentralPlazaAndEllipticalDome(ServerLevel level, BlockPos c, Direction.Axis axis, String name) {
        int n = 0;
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

        n += put(level, toWorld(c, axis, 0, 46, 0), SCContent9.SETTLEMENT_CORE.get());
        BlockPos ringPos = toWorld(c, axis, 0, 50, 0);
        n += put(level, ringPos, SCContent9.EMBASSY_RING.get());
        if (level.getBlockEntity(ringPos) instanceof EmbassyRingBlockEntity ring) {
            ring.setEmbassyName(name);
            ring.setChanged();
        }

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

    /** 100% axis-safe Space Bridge 7x7 facing straight down the avenue for BOTH Axis.X and Axis.Z! */
    private static int installSpaceBridgeTerminal(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        BlockPos bridgeCenter = toWorld(c, axis, 0, 97, 0);
        ensureBoxLoaded(level, bridgeCenter.getX() - 11, bridgeCenter.getZ() - 11,
                bridgeCenter.getX() + 11, bridgeCenter.getZ() + 11);

        // Clear portal chamber along campus coordinates (u in [-4..4], dw in [-2..2], v in [0..8])
        for (int u = -4; u <= 4; u++) {
            for (int v = 0; v <= 8; v++) {
                for (int dw = -2; dw <= 2; dw++) {
                    level.setBlock(toWorld(c, axis, u, 97 + dw, v), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }

        placeFacing(level, toWorld(c, axis, 0, 97, 0), SCContent8.BRIDGE_CONTROLLER.get(), dirMinusW(axis));
        level.setBlock(toWorld(c, axis, -3, 97, 0), SCContent8.BRIDGE_CAPACITOR.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, -2, 97, 0), SCContent8.BRIDGE_NAV_COMPUTER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, -1, 97, 0), SCContent8.BRIDGE_ENERGY_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 1, 97, 0), SCContent8.BRIDGE_GAS_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 2, 97, 0), SCContent8.BRIDGE_MASS_COMPENSATOR.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 3, 97, 0), SCContent8.BRIDGE_RING_COOLER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 0, 98, 0), SCContent8.BRIDGE_PORTAL_SHIELD.get().defaultBlockState(), Block.UPDATE_ALL);

        for (int u = -3; u <= 3; u++) {
            for (int v = 1; v <= 7; v++) {
                if (Math.abs(u) == 3 || v == 1 || v == 7) {
                    level.setBlock(toWorld(c, axis, u, 97, v),
                            SCContent5.GRAVITY_COIL.get().defaultBlockState(), Block.UPDATE_ALL);
                    n++;
                }
            }
        }
        level.setBlock(toWorld(c, axis, -4, 97, 0), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 4, 97, 0), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, -4, 97, 8), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 4, 97, 8), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);

        level.setBlock(toWorld(c, axis, -3, 95, 0), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 3, 95, 0), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, -3, 99, 0), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 3, 99, 0), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);

        // Terminal departure lounge: illuminated walkway, glass railings, benches, consoles & lamps
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block node = SCContent9.rock(SubstrateRockKind.TRACE_NODE).get();
        for (int w = 84; w <= 94; w++) {
            put(level, toWorld(c, axis, -6, w, 0), glass);
            put(level, toWorld(c, axis, 6, w, 0), glass);
            if (w % 2 == 0) {
                put(level, toWorld(c, axis, 0, w, -1), node);
            }
        }
        for (int w : new int[]{87, 93, 103, 108}) {
            put(level, toWorld(c, axis, -11, w, 0), metal);
            put(level, toWorld(c, axis, -11, w + 1, 0), metal);
            put(level, toWorld(c, axis, 11, w, 0), metal);
            put(level, toWorld(c, axis, 11, w + 1, 0), metal);
            put(level, toWorld(c, axis, -11, w, 2), lamp);
            put(level, toWorld(c, axis, 11, w, 2), lamp);
        }
        put(level, toWorld(c, axis, -11, 90, 0), Blocks.BARREL);
        put(level, toWorld(c, axis, 11, 101, 0), Blocks.BARREL);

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
        return n + 20;
    }

    private static int installPowerCenter(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        Block lead = SCContent1.LEAD_BLOCK.get();
        Block leadGlass = SCContent1.LEAD_GLASS.get();
        Block gravCoil = SCContent5.GRAVITY_COIL.get();
        Block tokCoil = SCContent5.TOKAMAK_COIL.get();

        // 1. Singular Reactor SV (7x5x7) centered at (d=22, w=22, y=2)
        BlockPos singCenter = toWorld(c, axis, 22, 22, 2);
        ensureBoxLoaded(level, singCenter.getX() - 6, singCenter.getZ() - 6, singCenter.getX() + 32, singCenter.getZ() + 26);
        for (int y = -2; y <= 2; y++) {
            for (int ld = -3; ld <= 3; ld++) {
                for (int lw = -3; lw <= 3; lw++) {
                    if (ld == 0 && y == 0 && lw == 0) continue;
                    BlockPos p = toWorld(c, axis, 22 + ld, 22 + lw, 2 + y);
                    int cheb = Math.max(Math.abs(ld), Math.abs(lw));
                    if (Math.abs(y) == 2 || cheb == 3) {
                        boolean panorama = Math.abs(y) <= 1 && cheb == 3
                                && ((Math.abs(lw) == 3 && Math.abs(ld) <= 1) || (Math.abs(ld) == 3 && Math.abs(lw) <= 1));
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

        // 2. Tokamak XV (7x3x7) centered at (d=22, w=33, y=1)
        BlockPos tokCenter = toWorld(c, axis, 22, 33, 1);
        for (int y = -1; y <= 1; y++) {
            for (int ld = -3; ld <= 3; ld++) {
                for (int lw = -3; lw <= 3; lw++) {
                    if (ld == 0 && y == 0 && lw == 0) continue;
                    BlockPos p = toWorld(c, axis, 22 + ld, 33 + lw, 1 + y);
                    int cheb = Math.max(Math.abs(ld), Math.abs(lw));
                    if (Math.abs(y) == 1 || cheb == 3) {
                        boolean panorama = y == 0 && cheb == 3
                                && ((Math.abs(lw) == 3 && Math.abs(ld) <= 1) || (Math.abs(ld) == 3 && Math.abs(lw) <= 1));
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

        // 4. 7-Stage Cascading Transformer Substation along w=38, y=0 (d=49..37)
        //    Amp limits STRICTLY matched to output cable maxAmps (LV/MV/HV=AMP_2, EV..XV=AMP_4, NEVER AMP_MAX!)
        //    Per-face roles strictly configured (HIGH input + LOW output only; remaining 4 faces OFF).
        Tier[] trTiers = {Tier.XV, Tier.QV, Tier.IV, Tier.EV, Tier.HV, Tier.MV, Tier.LV};
        CableType[] outCables = {
                CableType.EXO, CableType.QUANTUM, CableType.NIOBIUM_TITANIUM,
                CableType.SUPERCONDUCTOR, CableType.TUNGSTEN, CableType.SILVER, CableType.COPPER_INSULATED
        };
        for (int i = 0; i < trTiers.length; i++) {
            int dPos = 49 - i * 2;
            BlockPos tp = toWorld(c, axis, dPos, 38, 0);
            Direction highFace = (i == 0) ? dirMinusW(axis) : dirPlusD(axis);
            Direction lowFace = dirMinusD(axis);
            level.setBlock(tp, SCContent2.TRANSFORMERS.get(trTiers[i]).get().defaultBlockState()
                    .setValue(BlockTransformerSC.FACING, highFace)
                    .setValue(BlockTransformerSC.STEP_UP, false), Block.UPDATE_ALL);
            if (level.getBlockEntity(tp) instanceof BlockEntityTransformerSC tr) {
                int maxAmps = outCables[i].maxAmps;
                int ampSetting = maxAmps >= 4 ? BlockEntityTransformerSC.AMP_4
                        : maxAmps >= 2 ? BlockEntityTransformerSC.AMP_2
                        : BlockEntityTransformerSC.AMP_1;
                tr.setAmpLimit(ampSetting);
                for (Direction side : Direction.values()) {
                    tr.setSideRole(side, BlockEntityTransformerSC.ROLE_OFF);
                }
                tr.setSideRole(highFace, BlockEntityTransformerSC.ROLE_HIGH);
                tr.setSideRole(lowFace, BlockEntityTransformerSC.ROLE_LOW);
                tr.setBreakerEnabled(true);
                tr.setPowerOn(true);
            }
            n += placeConduit(level, toWorld(c, axis, dPos - 1, 38, 0), outCables[i], null, false);
            n++;
        }

        // 5. EU <-> FE Converter at (52, 31, 0) + Power Center monitoring desks & lamps
        BlockPos convPos = toWorld(c, axis, 52, 31, 0);
        placeFacing(level, convPos, SCContent2.ENERGY_CONVERTER.get(), dirMinusD(axis));
        if (level.getBlockEntity(convPos) instanceof BlockEntityEnergyBase cBe) {
            cBe.setEnergyStoredDirect(cBe.getMaxEnergyStored());
            cBe.setPowerOn(true);
        }
        put(level, toWorld(c, axis, 48, 22, 0), SCContent9.rock(SubstrateRockKind.TRACE_NODE).get());
        put(level, toWorld(c, axis, 50, 22, 0), Blocks.BARREL);
        put(level, toWorld(c, axis, 52, 22, 0), SCContent9.ruin(RuinBlockKind.RUIN_METAL).get());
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
        placeFacing(level, toWorld(c, axis, 18, 17, 17), SCContent2.WIRELESS_TX.get(Tier.HV).get(), dirMinusD(axis));
        placeFacing(level, toWorld(c, axis, 56, 17, 17), SCContent2.WIRELESS_TX.get(Tier.MV).get(), dirPlusD(axis));
        return n + 2;
    }

    private static int installOreHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyAdvancedFactory(level, c, axis, -38, 61, PlantKind.ORES_ADV);
        // Standalone LV workshop bench (w=52, d=-28..-23)
        Block[] lvBench = {
                SCContent0.CRUSHER.get(),
                SCContent4.machineBlock(MachineType.ELECTRIC_FURNACE).get(),
                SCContent4.machineBlock(MachineType.ORE_WASHER).get(),
                SCContent4.machineBlock(MachineType.ROLLING_MACHINE).get(),
                SCContent4.machineBlock(MachineType.KILN).get(),
                SCContent4.machineBlock(MachineType.FLUID_CELL_FILLER).get()
        };
        for (int i = 0; i < lvBench.length; i++) {
            placePoweredMachine(level, toWorld(c, axis, -28 + i, 52, 0), lvBench[i], dirMinusW(axis));
            n++;
        }
        // Standalone MV bench (d=-52, w=52..54)
        MachineType[] mvBench = {
                MachineType.CENTRIFUGE, MachineType.INDUCTION_FURNACE, MachineType.UPGRADE_STATION_MV
        };
        for (int i = 0; i < mvBench.length; i++) {
            placePoweredMachine(level, toWorld(c, axis, -52, 52 + i, 0), SCContent4.machineBlock(mvBench[i]).get(), dirPlusD(axis));
            n++;
        }
        // Storage racks
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        for (int d : new int[]{-54, -50, -24, -21}) {
            put(level, toWorld(c, axis, d, 71, 0), metal);
            put(level, toWorld(c, axis, d, 71, 1), Blocks.BARREL);
        }
        // Water Intake & Ore Barrel feeding front exterior corridor (w=57)
        BlockPos waterPos = toWorld(c, axis, -46, 57, 0);
        level.setBlock(waterPos.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        placeFacing(level, waterPos, SCContent3.WATER_INTAKE.get(), dirPlusD(axis));
        put(level, toWorld(c, axis, -39, 55, 0), Blocks.BARREL);
        return n + 2;
    }

    private static int installChemHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyAdvancedFactory(level, c, axis, 38, 61, PlantKind.CHEMISTRY_ADV);
        // 6 Tungsten reagent tanks along front manifold (w=54, connected cleanly at w=56!)
        Block tank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get();
        int[] tankDs = {27, 30, 33, 43, 46, 49};
        SCFluidId[] fluids = {
                SCFluidId.HCL, SCFluidId.HF, SCFluidId.NAOH,
                SCFluidId.HYDROGEN, SCFluidId.OXYGEN, SCFluidId.LIQUID_HELIUM
        };
        for (int i = 0; i < tankDs.length; i++) {
            fillTankBlock(level, toWorld(c, axis, tankDs[i], 54, 0), tank, fluids[i], 0.65D);
            n++;
        }
        // Standalone MV chemical line (d=22, w=52..55)
        MachineType[] mvChem = {
                MachineType.CHEM_REACTOR, MachineType.CHLOR_ALKALI_ELECTROLYZER,
                MachineType.CVD_CHAMBER, MachineType.BOILER_MV
        };
        for (int i = 0; i < mvChem.length; i++) {
            placePoweredMachine(level, toWorld(c, axis, 22, 52 + i, 0), SCContent4.machineBlock(mvChem[i]).get(), dirPlusD(axis));
            n++;
        }
        // Standalone HV gas separation line (d=54, w=58..59)
        placePoweredMachine(level, toWorld(c, axis, 54, 58, 0), SCContent4.machineBlock(MachineType.AIR_SEPARATOR).get(), dirMinusD(axis));
        placePoweredMachine(level, toWorld(c, axis, 54, 59, 0), SCContent4.machineBlock(MachineType.REFINERY).get(), dirMinusD(axis));
        // Reserve superconductor tanks
        Block scTank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SUPERCONDUCTOR).get();
        fillTankBlock(level, toWorld(c, axis, 54, 63, 0), scTank, SCFluidId.OXYGEN, 0.8D);
        fillTankBlock(level, toWorld(c, axis, 54, 65, 0), scTank, SCFluidId.ARGON, 0.8D);
        // Water Intake directly on manifold (52, 56, 0) & Disposal Tank inside hall
        BlockPos waterPos = toWorld(c, axis, 52, 56, 0);
        level.setBlock(waterPos.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        placeFacing(level, waterPos, SCContent3.WATER_INTAKE.get(), dirMinusD(axis));
        placeFacing(level, toWorld(c, axis, 48, 69, 0), SCContent3.DISPOSAL_TANK.get(), dirMinusD(axis));
        return n + 6;
    }

    private static int installElectronicsHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyAdvancedFactory(level, c, axis, 38, 96, PlantKind.ELECTRONICS_ADV);
        // Replicator XV (Trust 50+), Armor Station (MV, Trust 10+), Singular Station (HV, Trust 50+)
        placePoweredMachine(level, toWorld(c, axis, 25, 90, 0), SCContent5.REPLICATOR.get(), dirMinusW(axis));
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
        // Standalone MV cleanroom wafer line (d=22, w=88..93)
        MachineType[] mvElec = {
                MachineType.WIRE_SAW, MachineType.OXIDATION_FURNACE, MachineType.PHOTORESIST_COATER,
                MachineType.ETCHING_BATH, MachineType.SPUTTERER, MachineType.PACKAGER
        };
        for (int i = 0; i < mvElec.length; i++) {
            placePoweredMachine(level, toWorld(c, axis, 22, 88 + i, 0), SCContent4.machineBlock(mvElec[i]).get(), dirPlusD(axis));
            n++;
        }
        // Standalone HV lithography line (d=54, w=88..91)
        MachineType[] hvElec = {
                MachineType.CZOCHRALSKI_PULLER, MachineType.STEPPER,
                MachineType.ION_IMPLANTER, MachineType.UPGRADE_STATION_HV
        };
        for (int i = 0; i < hvElec.length; i++) {
            placePoweredMachine(level, toWorld(c, axis, 54, 88 + i, 0), SCContent4.machineBlock(hvElec[i]).get(), dirMinusD(axis));
            n++;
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
        placePoweredMachine(level, toWorld(c, axis, -38, 92, 0), SCContent5.TREEFARM.get(), dirMinusW(axis));
        placePoweredMachine(level, toWorld(c, axis, -26, 92, 0), SCContent5.AUTOFARM.get(), dirMinusW(axis));
        BlockPos bioWater = toWorld(c, axis, -32, 92, 0);
        level.setBlock(bioWater.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        placeFacing(level, bioWater, SCContent3.WATER_INTAKE.get(), dirMinusW(axis));
        return n + 3;
    }

    /** 100% axis-safe formed 7x3x7 Advanced Factory (front hatches face dirMinusW, back sockets face dirPlusW). */
    private static int buildEmbassyAdvancedFactory(
            ServerLevel level, BlockPos c, Direction.Axis axis, int centerD, int centerW, PlantKind kind
    ) {
        int side = kind.footprintSide();
        int height = 3;
        int half = side / 2;
        BlockPos center = toWorld(c, axis, centerD, centerW, 0);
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
        int neededSockets = (int) Math.max(2L, Math.min(10L, (peakEu + socketVolt - 1L) / socketVolt));

        // Local coordinates: ld in [0..side-1] -> d offset (ld - half), lw in [0..side-1] -> w offset (lw - half)
        PlantPartKind[][][] shellPlan = new PlantPartKind[side][height][side];
        for (int ld = 0; ld < side; ld++) {
            for (int dy = 0; dy < height; dy++) {
                for (int lw = 0; lw < side; lw++) {
                    boolean shell = ld == 0 || ld == side - 1 || dy == 0 || dy == height - 1 || lw == 0 || lw == side - 1;
                    shellPlan[ld][dy][lw] = shell ? PlantPartKind.CASING : null;
                }
            }
        }
        // Front wall (lw == 0, facing dirMinusW -> straight out to corridor w=57 / w=92)
        shellPlan[half][1][0] = PlantPartKind.CONTROLLER;
        shellPlan[half - 1][1][0] = PlantPartKind.ITEM_HATCH;
        shellPlan[half - 2][1][0] = PlantPartKind.ITEM_HATCH;
        shellPlan[half + 1][1][0] = PlantPartKind.FLUID_HATCH;
        shellPlan[half + 2][1][0] = PlantPartKind.FLUID_HATCH;
        shellPlan[half][height - 1][0] = PlantPartKind.VENT;

        // Back wall (lw == side-1, facing dirPlusW -> sockets NEVER on front wall!)
        int placedSockets = 0;
        for (int ld = 1; ld < side - 1 && placedSockets < neededSockets; ld++) {
            if (shellPlan[ld][1][side - 1] == PlantPartKind.CASING) {
                shellPlan[ld][1][side - 1] = PlantPartKind.SOCKET;
                placedSockets++;
            }
        }
        for (int lw = side - 2; lw >= 1 && placedSockets < neededSockets; lw--) {
            if (shellPlan[0][1][lw] == PlantPartKind.CASING) {
                shellPlan[0][1][lw] = PlantPartKind.SOCKET;
                placedSockets++;
            }
            if (placedSockets < neededSockets && shellPlan[side - 1][1][lw] == PlantPartKind.CASING) {
                shellPlan[side - 1][1][lw] = PlantPartKind.SOCKET;
                placedSockets++;
            }
        }

        // Roof radiators + center vent
        int placedRadiators = 0;
        for (int lw = 1; lw < side - 1 && placedRadiators < neededRadiators; lw++) {
            for (int ld = 1; ld < side - 1 && placedRadiators < neededRadiators; ld++) {
                if (shellPlan[ld][height - 1][lw] == PlantPartKind.CASING) {
                    shellPlan[ld][height - 1][lw] = PlantPartKind.RADIATOR;
                    placedRadiators++;
                }
            }
        }
        for (int lw = 0; lw < side && placedRadiators < neededRadiators; lw++) {
            for (int ld = 0; ld < side && placedRadiators < neededRadiators; ld++) {
                if (shellPlan[ld][height - 1][lw] == PlantPartKind.CASING) {
                    shellPlan[ld][height - 1][lw] = PlantPartKind.RADIATOR;
                    placedRadiators++;
                }
            }
        }
        if (shellPlan[half][height - 1][half] == PlantPartKind.CASING) {
            shellPlan[half][height - 1][half] = PlantPartKind.VENT;
        }

        int placed = 0;
        for (int ld = 0; ld < side; ld++) {
            for (int dy = 0; dy < height; dy++) {
                for (int lw = 0; lw < side; lw++) {
                    BlockPos p = toWorld(c, axis, centerD + ld - half, centerW + lw - half, dy);
                    PlantPartKind part = shellPlan[ld][dy][lw];
                    if (part == null) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        continue;
                    }
                    BlockState st = SCContent6.plantBlock(kind, part).get().defaultBlockState();
                    if (st.hasProperty(BlockFactoryPartSC.FACING)) {
                        Direction face = lw == 0 ? dirMinusW(axis)
                                : lw == side - 1 ? dirPlusW(axis)
                                : ld == 0 ? dirMinusD(axis) : dirPlusD(axis);
                        st = st.setValue(BlockFactoryPartSC.FACING, face);
                    }
                    level.setBlock(p, st, Block.UPDATE_ALL);
                    placed++;
                }
            }
        }

        // Interior 5x5 machines
        int inner = side - 2;
        int idx = 0;
        for (int lw = 1; lw <= inner; lw++) {
            for (int ld = 1; ld <= inner; ld++) {
                if (idx >= interior.length) break;
                MachineType mt = interior[idx++];
                Block mb = mt == MachineType.CRUSHER
                        ? SCContent0.CRUSHER.get()
                        : SCContent4.machineBlock(mt).get();
                placeFacing(level, toWorld(c, axis, centerD + ld - half, centerW + lw - half, 1), mb, dirMinusW(axis));
                placed++;
            }
        }

        BlockPos ctrlPos = toWorld(c, axis, centerD, centerW - half, 1);
        if (level.getBlockEntity(ctrlPos) instanceof BlockEntityFactoryControllerSC ctl) {
            ctl.scanStructure(level);
            ctl.setPowerOn(true);
            BlockEntityFactoryControllerSC.serverTick(level, ctrlPos, ctl.getBlockState(), ctl);
        }
        return placed;
    }

    private static int installAtcAndWestHangar(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block node = SCContent9.rock(SubstrateRockKind.TRACE_NODE).get();

        // ATC Tower Relay + Mast + Wireless RX (HV) + internal ladder & flight deck consoles
        BlockPos towerCenter = toWorld(c, axis, -75, 21, 0);
        n += put(level, towerCenter.above(22), SCContent9.RELAY.get());
        n += put(level, towerCenter.above(23), SCContent9.RELAY_MAST.get());
        n += put(level, towerCenter.above(24), SCContent9.RELAY_MAST.get());
        placeFacing(level, toWorld(c, axis, -75, 21, 23), SCContent2.WIRELESS_RX.get(Tier.HV).get(), dirPlusD(axis));
        for (int y = 0; y <= 15; y++) {
            putState(level, toWorld(c, axis, -78, 21, y),
                    Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, dirPlusD(axis)));
        }
        for (int d = -79; d <= -71; d++) {
            put(level, toWorld(c, axis, d, 16, 16), (d % 2 == 0) ? node : metal);
        }
        put(level, toWorld(c, axis, -75, 21, 20), lamp);

        // West Hangar dock plates, beacon, HV Charge Pad, fuel tanks & voxel Recon Lander
        for (int d = -76; d <= -67; d++) {
            for (int w = 33; w <= 41; w++) {
                n += put(level, toWorld(c, axis, d, w, -1), SCContent9.DOCK_PLATE.get());
            }
        }
        n += put(level, toWorld(c, axis, -72, 32, 0), SCContent9.DOCK_BEACON.get());
        placePoweredMachine(level, toWorld(c, axis, -64, 34, 0), SCContent2.CHARGE_PADS.get(Tier.HV).get(), dirMinusW(axis));
        Block tank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get();
        fillTankBlock(level, toWorld(c, axis, -79, 41, 0), tank, SCFluidId.DIESEL, 0.85D);
        fillTankBlock(level, toWorld(c, axis, -77, 41, 0), tank, SCFluidId.HYDROGEN, 0.85D);
        put(level, toWorld(c, axis, -64, 41, 0), Blocks.ANVIL);
        put(level, toWorld(c, axis, -63, 41, 0), Blocks.CRAFTING_TABLE);
        put(level, toWorld(c, axis, -63, 40, 0), Blocks.BARREL);

        // Voxel Recon Lander centered at (-72, 37)
        for (int ld = -1; ld <= 1; ld++) {
            for (int lw = -2; lw <= 1; lw++) {
                put(level, toWorld(c, axis, -72 + ld, 37 + lw, 1), metal);
            }
        }
        put(level, toWorld(c, axis, -74, 35, 0), metal);
        put(level, toWorld(c, axis, -70, 35, 0), metal);
        put(level, toWorld(c, axis, -74, 39, 0), metal);
        put(level, toWorld(c, axis, -70, 39, 0), metal);
        put(level, toWorld(c, axis, -72, 36, 2), glass);
        put(level, toWorld(c, axis, -72, 37, 2), glass);
        put(level, toWorld(c, axis, -72, 38, 1), lamp);
        return n + 10;
    }

    private static int installEastHangar(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block trace = SCContent9.rock(SubstrateRockKind.COPPER_TRACE).get();

        // East Hangar dock plates, beacon, Wireless RX (MV), HV Charge Pad & fuel tanks
        for (int d = 67; d <= 76; d++) {
            for (int w = 18; w <= 36; w++) {
                n += put(level, toWorld(c, axis, d, w, -1), SCContent9.DOCK_PLATE.get());
            }
        }
        n += put(level, toWorld(c, axis, 71, 16, 0), SCContent9.DOCK_BEACON.get());
        placeFacing(level, toWorld(c, axis, 71, 27, 14), SCContent2.WIRELESS_RX.get(Tier.MV).get(), dirMinusD(axis));
        placePoweredMachine(level, toWorld(c, axis, 64, 36, 0), SCContent2.CHARGE_PADS.get(Tier.HV).get(), dirMinusW(axis));
        Block tank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get();
        fillTankBlock(level, toWorld(c, axis, 79, 36, 0), tank, SCFluidId.DIESEL, 0.85D);
        fillTankBlock(level, toWorld(c, axis, 79, 38, 0), tank, SCFluidId.HYDROGEN, 0.85D);
        put(level, toWorld(c, axis, 64, 39, 0), Blocks.ANVIL);
        put(level, toWorld(c, axis, 65, 39, 0), Blocks.CRAFTING_TABLE);
        put(level, toWorld(c, axis, 66, 39, 0), Blocks.BARREL);
        put(level, toWorld(c, axis, 67, 39, 0), Blocks.BARREL);

        // Voxel Transport Shuttle parked on East Hangar pad (d[68..74], w[22..32])
        for (int w = 22; w <= 32; w++) {
            for (int ld = -1; ld <= 1; ld++) {
                put(level, toWorld(c, axis, 71 + ld, w, 1), metal);
                if (w >= 24 && w <= 30) {
                    put(level, toWorld(c, axis, 71 + ld, w, 2), (w <= 25 && ld == 0) ? glass : metal);
                }
            }
            if (w >= 26 && w <= 30) {
                put(level, toWorld(c, axis, 71, w, 3), trace);
            }
        }
        // Swept wings + wingtip lamps + twin engine thrusters
        for (int ld : new int[]{-3, -2, 2, 3}) {
            for (int w = 26; w <= 29; w++) {
                put(level, toWorld(c, axis, 71 + ld, w, 1), metal);
            }
            if (Math.abs(ld) == 3) {
                put(level, toWorld(c, axis, 71 + ld, 28, 2), lamp);
            }
        }
        put(level, toWorld(c, axis, 70, 33, 1), lamp);
        put(level, toWorld(c, axis, 72, 33, 1), lamp);
        // Landing gear struts
        for (int[] leg : new int[][]{{70, 23}, {72, 23}, {69, 30}, {73, 30}}) {
            put(level, toWorld(c, axis, leg[0], leg[1], 0), metal);
        }
        return n + 10;
    }

    private static int installMedicalLabAndDepots(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block lead = SCContent1.LEAD_BLOCK.get();
        Block leadGlass = SCContent1.LEAD_GLASS.get();
        Block node = SCContent9.rock(SubstrateRockKind.TRACE_NODE).get();

        // Medical Wing: 3 glass-partitioned Decontamination Shower bays (wired to LV + PTFE water!)
        for (int sd : new int[]{66, 71, 76}) {
            placePoweredMachine(level, toWorld(c, axis, sd, 60, 0), SCContent5.SHOWER.get(), dirMinusW(axis));
            for (int y = 0; y <= 2; y++) {
                put(level, toWorld(c, axis, sd - 2, 60, y), glass);
                put(level, toWorld(c, axis, sd + 2, 60, y), glass);
            }
            put(level, toWorld(c, axis, sd, 60, 3), lamp);
            n++;
        }
        // Medical Water Intake & 2 Steel water tanks feeding the shower line along w=58
        BlockPos waterPos = toWorld(c, axis, 79, 58, 0);
        level.setBlock(waterPos.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        placeFacing(level, waterPos, SCContent3.WATER_INTAKE.get(), dirMinusD(axis));
        Block steelTank = SCContent0.TANK_STEEL.get();
        fillTankFluid(level, toWorld(c, axis, 73, 57, 0), steelTank, Fluids.WATER, 0.9D);
        fillTankFluid(level, toWorld(c, axis, 76, 57, 0), steelTank, Fluids.WATER, 0.9D);

        // Lead-glass radiation diagnostic chamber + console
        for (int d = 64; d <= 69; d++) {
            for (int w = 66; w <= 72; w++) {
                boolean border = d == 64 || d == 69 || w == 66 || w == 72;
                if (!border) continue;
                boolean door = d == 66 && w == 66;
                for (int y = 0; y <= 3; y++) {
                    if (door && y < 3) continue;
                    put(level, toWorld(c, axis, d, w, y), (y == 1 || y == 2) ? leadGlass : lead);
                }
            }
        }
        put(level, toWorld(c, axis, 66, 69, 0), node);
        put(level, toWorld(c, axis, 67, 69, 0), lamp);

        // 4 Infirmary beds + supply tables
        for (int bd : new int[]{73, 76, 79}) {
            placeBed(level, c, axis, bd, 69, dirMinusW(axis));
            put(level, toWorld(c, axis, bd, 72, 0), Blocks.BARREL);
        }
        put(level, toWorld(c, axis, 73, 66, 0), metal);
        put(level, toWorld(c, axis, 74, 66, 0), Blocks.CRAFTING_TABLE);
        put(level, toWorld(c, axis, 75, 66, 0), Blocks.BARREL);

        // Logistics Depots: 4 cargo rack aisles + 4-tier Tank Showcase + barrel wired to Electronics pneumatic tube!
        int[][] racks = {
                {66, 98}, {66, 102}, {66, 106}, {74, 90}, {74, 96}, {74, 102}, {74, 106}, {78, 96}, {78, 102}
        };
        for (int[] rk : racks) {
            BlockPos p = toWorld(c, axis, rk[0], rk[1], 0);
            put(level, p, metal);
            put(level, p.above(1), Blocks.BARREL);
            put(level, p.above(2), Blocks.BARREL);
        }
        put(level, toWorld(c, axis, 66, 92, 0), Blocks.BARREL);
        fillTankBlock(level, toWorld(c, axis, 78, 86, 0),
                SCContent0.TANK_STEEL.get(), SCFluidId.DIESEL, 0.8D);
        fillTankBlock(level, toWorld(c, axis, 75, 86, 0),
                SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get(), SCFluidId.OXYGEN, 0.8D);
        fillTankBlock(level, toWorld(c, axis, 72, 86, 0),
                SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SUPERCONDUCTOR).get(), SCFluidId.ARGON, 0.8D);
        fillTankBlock(level, toWorld(c, axis, 69, 86, 0),
                SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SINGULAR).get(), SCFluidId.LIQUID_HELIUM, 0.8D);
        return n + 8;
    }

    private static int installLivingQuartersInteriors(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        Block brick = SCContent9.rock(SubstrateRockKind.SETTLEMENT_BRICK).get();
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        // Subdivide both Living Quarters wings into cozy furnished cabins (beds, tables, barrels, bookshelves, lamps)
        int[][] wings = {{46, 76}, {82, 111}};
        for (int[] wg : wings) {
            int wMid = (wg[0] + wg[1]) / 2;
            for (int d = -80; d <= -63; d++) {
                if (d == -72 || d == -71) continue; // central corridor doorway
                for (int y = 0; y <= 2; y++) {
                    put(level, toWorld(c, axis, d, wMid, y), y == 1 ? glass : brick);
                }
            }
            int[][] cabins = {
                    {-76, wg[0] + 6}, {-66, wg[0] + 6},
                    {-76, wg[1] - 6}, {-66, wg[1] - 6}
            };
            for (int[] cb : cabins) {
                placeBed(level, c, axis, cb[0], cb[1], dirMinusW(axis));
                put(level, toWorld(c, axis, cb[0] + 2, cb[1], 0), Blocks.CRAFTING_TABLE);
                put(level, toWorld(c, axis, cb[0] + 2, cb[1] + 1, 0), Blocks.BOOKSHELF);
                put(level, toWorld(c, axis, cb[0] - 1, cb[1] + 1, 0), Blocks.BARREL);
                put(level, toWorld(c, axis, cb[0], cb[1], 3), lamp);
                n++;
            }
        }
        return n;
    }

    private static int installTradePromenadeInteriors(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block node = SCContent9.rock(SubstrateRockKind.TRACE_NODE).get();
        int[][] mOff = {
                {-44, 20}, {-34, 20}, {-24, 20},
                {-44, 34}, {-34, 34}, {-24, 34}
        };
        for (int i = 0; i < mOff.length; i++) {
            int md = mOff[i][0], mw = mOff[i][1];
            int frontDir = i < 3 ? 2 : -2;
            for (int dd = -2; dd <= 2; dd++) {
                put(level, toWorld(c, axis, md + dd, mw + frontDir, 0), dd == 0 ? node : metal);
            }
            for (int y = 0; y <= 2; y++) {
                put(level, toWorld(c, axis, md - 3, mw, y), glass);
                put(level, toWorld(c, axis, md + 3, mw, y), glass);
            }
            put(level, toWorld(c, axis, md - 1, mw - (i < 3 ? 2 : -2), 0), Blocks.BARREL);
            put(level, toWorld(c, axis, md + 1, mw - (i < 3 ? 2 : -2), 0), Blocks.BARREL);
            put(level, toWorld(c, axis, md, mw, 3), lamp);
            n++;
        }
        return n;
    }

    /** Spawns each Embassy Tuner & Warden inside the exact chunk slice containing its home coordinate. */
    private static int spawnCampusCrewForSlice(
            ServerLevel level, BlockPos c, Direction.Axis axis,
            int dStart, int dEnd, int wStart, int wEnd
    ) {
        int n = 0;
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
            if (!inChunkRange(mOff[i][0], mOff[i][1], dStart, dEnd, wStart, wEnd)) continue;
            if (spawnTunerIfAbsent(level, toWorld(c, axis, mOff[i][0], mOff[i][1], 0), merchants[i], false)) n++;
        }

        if (inChunkRange(-4, 52, dStart, dEnd, wStart, wEnd)) {
            if (spawnTunerIfAbsent(level, toWorld(c, axis, -4, 52, 0), NpcProfessionKind.ELDER, true)) n++;
        }
        if (inChunkRange(4, 52, dStart, dEnd, wStart, wEnd)) {
            if (spawnTunerIfAbsent(level, toWorld(c, axis, 4, 52, 0), NpcProfessionKind.DISPATCHER, false)) n++;
        }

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

    private static void placeBed(ServerLevel level, BlockPos c, Direction.Axis axis, int d, int w, Direction facing) {
        BlockPos footPos = toWorld(c, axis, d, w, 0);
        BlockPos headPos = footPos.relative(facing);
        BlockState foot = Blocks.CYAN_BED.defaultBlockState()
                .setValue(BedBlock.FACING, facing)
                .setValue(BedBlock.PART, BedPart.FOOT);
        BlockState head = Blocks.CYAN_BED.defaultBlockState()
                .setValue(BedBlock.FACING, facing)
                .setValue(BedBlock.PART, BedPart.HEAD);
        level.setBlock(footPos, foot, SHELL_FLAGS);
        level.setBlock(headPos, head, SHELL_FLAGS);
    }

    private static void placePoweredMachine(ServerLevel level, BlockPos pos, Block block, Direction facing) {
        placeFacing(level, pos, block, facing);
        if (level.getBlockEntity(pos) instanceof BlockEntityEnergyBase eb) {
            eb.setEnergyStoredDirect(eb.getMaxEnergyStored());
            eb.setPowerOn(true);
        }
    }

    private static void fillTankBlock(ServerLevel level, BlockPos p, Block tank, SCFluidId fluid, double ratio) {
        fillTankFluid(level, p, tank, SCFluids.source(fluid).get(), ratio);
    }

    private static void fillTankFluid(ServerLevel level, BlockPos p, Block tank, Fluid fluid, double ratio) {
        level.setBlock(p, tank.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(p) instanceof BlockEntityTankSC tbe) {
            int cap = tbe.getTank().getCapacity();
            tbe.getTank().fill(new FluidStack(fluid, (int) (cap * ratio)), FluidAction.EXECUTE);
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
