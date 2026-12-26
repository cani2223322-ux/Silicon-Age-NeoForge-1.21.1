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

    // District spacing offsets: pushes city 22 blocks clear of runway (w=-5..5) and widens all avenues to 9-12 blocks!
    public static final int W_ROW1 = 14;   // w [14..41] -> [28..55] (West Hangar [44..58])
    public static final int W_ROW2 = 22;   // w [46..76] -> [68..98] (cross avenue #1: w [59..67] = 9 blocks wide!)
    public static final int W_ROW3 = 28;   // w [82..112] -> [110..140] (cross avenue #2: w [99..109] = 11 blocks wide!)
    public static final int D_FAR_W = -16; // d [-82..-61] -> [-98..-77] (street: [-76..-67] = 10 blocks!)
    public static final int D_MID_W = -8;  // d [-58..-16] -> [-66..-24] (street: [-23..-15] = 9 blocks!)
    public static final int D_MID_E = 8;   // d [16..58]   -> [24..66]   (street: [15..23]   = 9 blocks!)
    public static final int D_FAR_E = 18;  // d [61..82]   -> [79..100]  (street: [67..78]   = 12 blocks!)

    public static final int CAMPUS_MIN_D = -104;
    public static final int CAMPUS_MAX_D = 106;
    public static final int CAMPUS_MIN_W = 6;
    public static final int CAMPUS_MAX_W = 146;

    public static final int DOME_CENTER_D = 0;
    public static final int DOME_CENTER_W = 70;
    public static final int DOME_RADIUS_D = 208;
    public static final int DOME_RADIUS_W = 130;
    public static final int DOME_HEIGHT = 68;

    public static final double WALL_RD = 198.0D;
    public static final double WALL_RW = 120.0D;
    public static final int OUTER_MIN_D = -202;
    public static final int OUTER_MAX_D = 202;
    public static final int OUTER_MIN_W = -54;
    public static final int OUTER_MAX_W = 194;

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

    static boolean isOwnCampusBlock(BlockState st) {
        if (st.isAir()) return false;
        return SiliconAgeMod.MODID.equals(BuiltInRegistries.BLOCK.getKey(st.getBlock()).getNamespace());
    }

    static boolean isProtectedInteriorBlock(BlockState st) {
        return st.is(Blocks.LADDER) || st.is(Blocks.ANVIL) || st.is(Blocks.CRAFTING_TABLE)
                || st.is(Blocks.BARREL) || st.is(Blocks.IRON_BARS) || st.is(Blocks.BOOKSHELF)
                || st.is(Blocks.LANTERN) || st.is(Blocks.WATER) || st.is(Blocks.CHEST)
                || st.is(Blocks.TRAPPED_CHEST) || st.is(Blocks.ENCHANTING_TABLE)
                || st.is(Blocks.BREWING_STAND) || st.is(Blocks.CAULDRON)
                || st.is(Blocks.WATER_CAULDRON) || st.is(Blocks.FURNACE)
                || st.is(Blocks.BLAST_FURNACE) || st.is(Blocks.SMOKER)
                || st.is(Blocks.STONECUTTER) || st.is(Blocks.SMITHING_TABLE)
                || st.is(Blocks.CARTOGRAPHY_TABLE) || st.is(Blocks.LOOM)
                || st.is(Blocks.GRINDSTONE) || st.is(Blocks.LECTERN);
    }

    private static void clearSkyAir(ServerLevel level, BlockPos p, boolean preserveInterior) {
        var existing = level.getBlockState(p);
        if (existing.isAir() || existing.hasBlockEntity() || isOwnCampusBlock(existing)
                || (preserveInterior && isProtectedInteriorBlock(existing))) return;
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
                    clearSkyAir(level, p.above(y), inInnerCity);
                }

                // Floor (never overwrite runway asphalt strip |w| <= 5 — runway slice places it cleanly)
                if (!onRunway) {
                    Block floorBlock;
                    if (inInnerCity) {
                        if (w < 20) {
                            boolean taxiway = (d >= -93 && d <= -83) || (d >= 85 && d <= 95);
                            floorBlock = (w == 6 && Math.floorMod(d, 4) < 2) ? yellow
                                    : (taxiway && (d == -88 || d == 90)) ? yellow
                                    : apron;
                        } else {
                            boolean mainBlvd = (Math.abs(d) <= 5 && w >= 20 && w <= 146);
                            boolean cross1 = (w >= 59 && w <= 67 && d >= -102 && d <= 104);
                            boolean cross2 = (w >= 99 && w <= 109 && d >= -102 && d <= 104);
                            boolean sideWest = (d >= -76 && d <= -67 && w >= 20 && w <= 145);
                            boolean sideMidW = (d >= -23 && d <= -15 && w >= 20 && w <= 145);
                            boolean sideMidE = (d >= 15 && d <= 23 && w >= 20 && w <= 145);
                            boolean sideEast = (d >= 67 && d <= 78 && w >= 20 && w <= 145);
                            boolean glassStrip = (d == 0 && w >= 70 && w <= 125)
                                    || (w == 63 && Math.abs(d) <= 74)
                                    || (w == 104 && Math.abs(d) <= 74);
                            boolean ringRoad = (w >= 20 && w <= 25) || (w >= 142 && w <= 145)
                                    || (d <= -100 && d >= -102) || (d >= 102 && d <= 104);
                            boolean avenue = mainBlvd || cross1 || cross2 || sideWest || sideMidW || sideMidE || sideEast;
                            if (glassStrip) {
                                floorBlock = glass;
                            } else if ((mainBlvd && (cross1 || cross2 || w == DOME_CENTER_W))
                                    || ((cross1 || cross2) && (Math.abs(d) == 46 || Math.abs(d) == 72))) {
                                floorBlock = node;
                            } else if (avenue) {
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
                        boolean mainApproach = Math.abs(d) <= 4 && (w < 6 || w > 146);
                        boolean runwayApron = Math.abs(w) <= 9;
                        if (outerRingRoad || mainApproach) {
                            floorBlock = (Math.abs(d) == 0 && (w < 6 || w > 146)) ? trace : brick;
                        } else if (runwayApron) {
                            floorBlock = apron;
                        } else if (ell > 0.955D || tower != null) {
                            floorBlock = metal;
                        } else {
                            floorBlock = Blocks.GRASS_BLOCK;
                        }
                    }
                    if (!(inInnerCity && level.getBlockState(p.below()).is(Blocks.WATER))) {
                        n += put(level, p.below(), floorBlock);
                    }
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
                    if (w >= 26 && w <= 141 && d >= -99 && d <= 101) {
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
        if (inChunkRange(DOME_CENTER_D, DOME_CENTER_W, dStart, dEnd, wStart, wEnd)) {
            n += installCentralPlazaAndEllipticalDome(level, c, axis, name);
        }
        if (inChunkRange(0, 97 + W_ROW3, dStart, dEnd, wStart, wEnd)) {
            n += installSpaceBridgeTerminal(level, c, axis);
        }
        if (inChunkRange(33 + D_MID_E, 22 + W_ROW1, dStart, dEnd, wStart, wEnd)) {
            n += installPowerCenter(level, c, axis);
        }
        if (inChunkRange(-38 + D_MID_W, 61 + W_ROW2, dStart, dEnd, wStart, wEnd)) {
            n += installOreHall(level, c, axis);
        }
        if (inChunkRange(38 + D_MID_E, 61 + W_ROW2, dStart, dEnd, wStart, wEnd)) {
            n += installChemHall(level, c, axis);
        }
        if (inChunkRange(38 + D_MID_E, 96 + W_ROW3, dStart, dEnd, wStart, wEnd)) {
            n += installElectronicsHall(level, c, axis);
        }
        if (inChunkRange(-38 + D_MID_W, 96 + W_ROW3, dStart, dEnd, wStart, wEnd)) {
            n += installHeveaBioDome(level, c, axis);
        }
        if (inChunkRange(-75 + D_FAR_W, 21 + W_ROW1, dStart, dEnd, wStart, wEnd)) {
            n += installAtcAndWestHangar(level, c, axis);
        }
        if (inChunkRange(71 + D_FAR_E, 27 + W_ROW1, dStart, dEnd, wStart, wEnd)) {
            n += installEastHangar(level, c, axis);
        }
        if (inChunkRange(71 + D_FAR_E, 60 + W_ROW2, dStart, dEnd, wStart, wEnd)) {
            n += installMedicalLabAndDepots(level, c, axis);
        }
        if (inChunkRange(-71 + D_FAR_W, 60 + W_ROW2, dStart, dEnd, wStart, wEnd)) {
            n += installLivingQuartersInteriors(level, c, axis);
        }
        if (inChunkRange(-38 + D_MID_W, 27 + W_ROW1, dStart, dEnd, wStart, wEnd)) {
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
        BlockPos bridgeCenter = toWorld(c, axis, 0, 97 + W_ROW3, 0);
        BlockPos singCenter = toWorld(c, axis, 22 + D_MID_E, 22 + W_ROW1, 2);
        BlockPos svStorePos = toWorld(c, axis, 25 + D_MID_E, 22 + W_ROW1, 1);
        BlockPos tokCenter = toWorld(c, axis, 22 + D_MID_E, 33 + W_ROW1, 1);
        BlockPos xvStorePos = toWorld(c, axis, 25 + D_MID_E, 33 + W_ROW1, 1);
        BlockPos bankCtrl = toWorld(c, axis, 33 + D_MID_E, 20 + W_ROW1, 1);

        // 1. SV Bus (CableType.SINGULAR) at y = -2:
        n += layCampusConduit(level, c, axis, 26 + D_MID_E, 22 + W_ROW1, 1, 30 + D_MID_E, 22 + W_ROW1, 1, false, CableType.SINGULAR, null, false);
        n += layCampusConduit(level, c, axis, 33 + D_MID_E, 25 + W_ROW1, 1, 33 + D_MID_E, 25 + W_ROW1, -2, false, CableType.SINGULAR, null, false);
        n += layCampusConduit(level, c, axis, 33 + D_MID_E, 25 + W_ROW1, -2, 49 + D_MID_E, 37 + W_ROW1, -2, false, CableType.SINGULAR, null, false);
        n += layCampusConduit(level, c, axis, 49 + D_MID_E, 37 + W_ROW1, -2, 49 + D_MID_E, 37 + W_ROW1, 0, false, CableType.SINGULAR, null, false);
        //    Energy Bank OUT -> Central Elliptical Dome Generator -> Space Bridge Energy Port
        n += layCampusConduit(level, c, axis, 33 + D_MID_E, 25 + W_ROW1, -2, 0, 25 + W_ROW1, -2, false, CableType.SINGULAR, null, false);
        n += layCampusConduit(level, c, axis, 0, 25 + W_ROW1, -2, 0, DOME_CENTER_W, -2, false, CableType.SINGULAR, null, false);
        n += placeConduit(level, fieldPos.below(), CableType.SINGULAR, null, false);
        n += layCampusConduit(level, c, axis, 0, DOME_CENTER_W, -2, -1, 97 + W_ROW3, -2, true, CableType.SINGULAR, null, false);
        n += placeConduit(level, toWorld(c, axis, -1, 97 + W_ROW3, -1), CableType.SINGULAR, null, false);
        for (int w = DOME_CENTER_W; w <= 96 + W_ROW3; w += 2) {
            placeGlassTrenchAbove(level, c, axis, 0, w);
        }

        // 2. Solar Array -> riser -> Energy Bank IN-2
        n += layCampusConduit(level, c, axis, 47 + D_MID_E, 22 + W_ROW1, 16, 37 + D_MID_E, 22 + W_ROW1, 16, false, CableType.EXO, null, false);
        n += layCampusConduit(level, c, axis, 37 + D_MID_E, 22 + W_ROW1, 16, 37 + D_MID_E, 22 + W_ROW1, 1, false, CableType.EXO, null, false);
        n += placeConduit(level, toWorld(c, axis, 36 + D_MID_E, 22 + W_ROW1, 1), CableType.EXO, null, false);

        // 3. XV Bus (CableType.EXO) at y = -3:
        n += layCampusConduit(level, c, axis, 26 + D_MID_E, 33 + W_ROW1, 1, 26 + D_MID_E, 33 + W_ROW1, -3, false, CableType.EXO, null, false);
        n += layCampusConduit(level, c, axis, 26 + D_MID_E, 33 + W_ROW1, -3, 48 + D_MID_E, 38 + W_ROW1, -3, false, CableType.EXO, null, false);
        n += layCampusConduit(level, c, axis, 48 + D_MID_E, 38 + W_ROW1, 0, 48 + D_MID_E, 38 + W_ROW1, -3, false, CableType.EXO, null, false);
        n += connectCampusBranch(level, c, axis, 48 + D_MID_E, 38 + W_ROW1, -3, 25 + D_MID_E, 90 + W_ROW3, -1, CableType.EXO, null, false);
        n += connectCampusBranch(level, c, axis, 48 + D_MID_E, 38 + W_ROW1, -3, 11, 92 + W_ROW3, -1, CableType.EXO, null, false);

        // 4. HV Bus (CableType.TUNGSTEN) at y = -4:
        int hvD = 40 + D_MID_E, hvW = 39 + W_ROW1;
        n += layCampusConduit(level, c, axis, hvD, 38 + W_ROW1, 0, hvD, hvW, 0, true, CableType.TUNGSTEN, null, false);
        n += layCampusConduit(level, c, axis, hvD, hvW, 0, hvD, hvW, -4, false, CableType.TUNGSTEN, null, false);

        //    Back-wall factory sockets (ZERO interior factory crossing!)
        n += connectCampusBranch(level, c, axis, hvD, hvW, -4, -38 + D_MID_W, 65 + W_ROW2, 1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, hvD, hvW, -4, 38 + D_MID_E, 65 + W_ROW2, 1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, hvD, hvW, -4, 38 + D_MID_E, 100 + W_ROW3, 1, CableType.TUNGSTEN, null, false);
        //    Singular Station, EU-FE Converter, HV Charge Pads (plaza + hangars), HV machines & Wireless TX (HV)
        n += connectCampusBranch(level, c, axis, hvD, hvW, -4, 27 + D_MID_E, 104 + W_ROW3, -1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, hvD, hvW, -4, 52 + D_MID_E, 31 + W_ROW1, -1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, hvD, hvW, -4, 8, 46 + W_ROW2, -1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, hvD, hvW, -4, -8, 46 + W_ROW2, -1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, hvD, hvW, -4, -64 + D_FAR_W, 34 + W_ROW1, -1, CableType.TUNGSTEN, null, false);
        n += connectCampusBranch(level, c, axis, hvD, hvW, -4, 64 + D_FAR_E, 36 + W_ROW1, -1, CableType.TUNGSTEN, null, false);
        for (int w = 58; w <= 59; w++) {
            n += connectCampusBranch(level, c, axis, hvD, hvW, -4, 54 + D_MID_E, w + W_ROW2, -1, CableType.TUNGSTEN, null, false);
        }
        for (int w = 88; w <= 91; w++) {
            n += connectCampusBranch(level, c, axis, hvD, hvW, -4, 54 + D_MID_E, w + W_ROW3, -1, CableType.TUNGSTEN, null, false);
        }
        n += connectCampusBranch(level, c, axis, hvD, hvW, -4, 18 + D_MID_E, 17 + W_ROW1, 16, CableType.TUNGSTEN, null, false);

        // 5. MV Bus (CableType.SILVER) at y = -5:
        int mvD = 38 + D_MID_E, mvW = 40 + W_ROW1;
        n += layCampusConduit(level, c, axis, mvD, 38 + W_ROW1, 0, mvD, mvW, 0, true, CableType.SILVER, null, false);
        n += layCampusConduit(level, c, axis, mvD, mvW, 0, mvD, mvW, -5, false, CableType.SILVER, null, false);
        n += connectCampusBranch(level, c, axis, mvD, mvW, -5, 23 + D_MID_E, 98 + W_ROW3, -1, CableType.SILVER, null, false);
        n += connectCampusBranch(level, c, axis, mvD, mvW, -5, 8, 52 + W_ROW2, -1, CableType.SILVER, null, false);
        n += connectCampusBranch(level, c, axis, mvD, mvW, -5, -8, 52 + W_ROW2, -1, CableType.SILVER, null, false);
        for (int w = 52; w <= 54; w++) {
            n += connectCampusBranch(level, c, axis, mvD, mvW, -5, -52 + D_MID_W, w + W_ROW2, -1, CableType.SILVER, null, false);
        }
        for (int w = 52; w <= 55; w++) {
            n += connectCampusBranch(level, c, axis, mvD, mvW, -5, 22 + D_MID_E, w + W_ROW2, -1, CableType.SILVER, null, false);
        }
        for (int w = 88; w <= 93; w++) {
            n += connectCampusBranch(level, c, axis, mvD, mvW, -5, 22 + D_MID_E, w + W_ROW3, -1, CableType.SILVER, null, false);
        }
        n += connectCampusBranch(level, c, axis, mvD, mvW, -5, 56 + D_MID_E, 17 + W_ROW1, 16, CableType.SILVER, null, false);

        // 6. LV Bus (CableType.COPPER_INSULATED) at y = -6:
        int lvD = 36 + D_MID_E, lvW = 41 + W_ROW1;
        n += layCampusConduit(level, c, axis, lvD, 38 + W_ROW1, 0, lvD, lvW, 0, true, CableType.COPPER_INSULATED, null, false);
        n += layCampusConduit(level, c, axis, lvD, lvW, 0, lvD, lvW, -6, false, CableType.COPPER_INSULATED, null, false);
        for (int d = -28; d <= -23; d++) {
            n += connectCampusBranch(level, c, axis, lvD, lvW, -6, d + D_MID_W, 52 + W_ROW2, -1, CableType.COPPER_INSULATED, null, false);
        }
        n += connectCampusBranch(level, c, axis, lvD, lvW, -6, -38 + D_MID_W, 92 + W_ROW3, -1, CableType.COPPER_INSULATED, null, false);
        n += connectCampusBranch(level, c, axis, lvD, lvW, -6, -26 + D_MID_W, 92 + W_ROW3, -1, CableType.COPPER_INSULATED, null, false);
        for (int sd : new int[]{66, 71, 76}) {
            n += connectCampusBranch(level, c, axis, lvD, lvW, -6, sd + D_FAR_E, 60 + W_ROW2, -1, CableType.COPPER_INSULATED, null, false);
        }

        // 7. Exterior PTFE Fluid & Pneumatic Item Lines (strictly OUTSIDE all 7x3x7 factory walls, ZERO stubs!)
        n += layCampusConduit(level, c, axis, -46 + D_MID_W, 57 + W_ROW2, 1, -37 + D_MID_W, 57 + W_ROW2, 1, false, null, PipeType.PTFE, false);
        setConduitSideMode(level, toWorld(c, axis, -46 + D_MID_W, 57 + W_ROW2, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        setConduitSideMode(level, toWorld(c, axis, -37 + D_MID_W, 57 + W_ROW2, 1), dirPlusW(axis), ConduitKind.PIPE, ConduitMode.INSERT);
        n += layCampusConduit(level, c, axis, -39 + D_MID_W, 55 + W_ROW2, 1, -39 + D_MID_W, 57 + W_ROW2, 1, true, null, null, true);
        setConduitSideMode(level, toWorld(c, axis, -39 + D_MID_W, 55 + W_ROW2, 1), Direction.DOWN, ConduitKind.TUBE, ConduitMode.EXTRACT);
        setConduitSideMode(level, toWorld(c, axis, -39 + D_MID_W, 57 + W_ROW2, 1), dirPlusW(axis), ConduitKind.TUBE, ConduitMode.INSERT);

        n += layCampusConduit(level, c, axis, 27 + D_MID_E, 56 + W_ROW2, 1, 52 + D_MID_E, 56 + W_ROW2, 1, false, null, PipeType.PTFE, false);
        setConduitSideMode(level, toWorld(c, axis, 52 + D_MID_E, 56 + W_ROW2, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        for (int td : new int[]{27, 30, 33, 43, 46, 49}) {
            n += layCampusConduit(level, c, axis, td + D_MID_E, 54 + W_ROW2, 1, td + D_MID_E, 56 + W_ROW2, 1, true, null, PipeType.PTFE, false);
            setConduitSideMode(level, toWorld(c, axis, td + D_MID_E, 54 + W_ROW2, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        }
        n += placeConduit(level, toWorld(c, axis, 39 + D_MID_E, 57 + W_ROW2, 1), null, PipeType.PTFE, false);
        setConduitSideMode(level, toWorld(c, axis, 39 + D_MID_E, 57 + W_ROW2, 1), dirPlusW(axis), ConduitKind.PIPE, ConduitMode.INSERT);

        n += layCampusConduit(level, c, axis, -38 + D_MID_W, 92 + W_ROW3, 1, -26 + D_MID_W, 92 + W_ROW3, 1, false, null, PipeType.PTFE, false);
        setConduitSideMode(level, toWorld(c, axis, -32 + D_MID_W, 92 + W_ROW3, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        setConduitSideMode(level, toWorld(c, axis, -38 + D_MID_W, 92 + W_ROW3, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.INSERT);
        setConduitSideMode(level, toWorld(c, axis, -26 + D_MID_W, 92 + W_ROW3, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.INSERT);

        n += layCampusConduit(level, c, axis, 66 + D_FAR_E, 92 + W_ROW3, 1, 37 + D_MID_E, 92 + W_ROW3, 1, false, null, null, true);
        setConduitSideMode(level, toWorld(c, axis, 66 + D_FAR_E, 92 + W_ROW3, 1), Direction.DOWN, ConduitKind.TUBE, ConduitMode.EXTRACT);
        setConduitSideMode(level, toWorld(c, axis, 37 + D_MID_E, 92 + W_ROW3, 1), dirPlusW(axis), ConduitKind.TUBE, ConduitMode.INSERT);

        n += layCampusConduit(level, c, axis, 66 + D_FAR_E, 58 + W_ROW2, 1, 79 + D_FAR_E, 58 + W_ROW2, 1, false, null, PipeType.PTFE, false);
        setConduitSideMode(level, toWorld(c, axis, 79 + D_FAR_E, 58 + W_ROW2, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        for (int td : new int[]{73, 76}) {
            n += placeConduit(level, toWorld(c, axis, td + D_FAR_E, 57 + W_ROW2, 1), null, PipeType.PTFE, false);
            setConduitSideMode(level, toWorld(c, axis, td + D_FAR_E, 57 + W_ROW2, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.EXTRACT);
        }
        for (int sd : new int[]{66, 71, 76}) {
            n += placeConduit(level, toWorld(c, axis, sd + D_FAR_E, 59 + W_ROW2, 1), null, PipeType.PTFE, false);
            n += placeConduit(level, toWorld(c, axis, sd + D_FAR_E, 60 + W_ROW2, 1), null, PipeType.PTFE, false);
            setConduitSideMode(level, toWorld(c, axis, sd + D_FAR_E, 60 + W_ROW2, 1), Direction.DOWN, ConduitKind.PIPE, ConduitMode.INSERT);
        }

        // 8. Link Wireless TX -> RX visible energy beams!
        BlockPos txHvPos = toWorld(c, axis, 18 + D_MID_E, 17 + W_ROW1, 17);
        BlockPos txMvPos = toWorld(c, axis, 56 + D_MID_E, 17 + W_ROW1, 17);
        BlockPos rxHvPos = toWorld(c, axis, -74 + D_FAR_W, 21 + W_ROW1, 22);
        BlockPos rxMvPos = toWorld(c, axis, 71 + D_FAR_E, 27 + W_ROW1, 14);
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
        int[][] facCoords = {
                {-38 + D_MID_W, 61 + W_ROW2},
                {38 + D_MID_E, 61 + W_ROW2},
                {38 + D_MID_E, 96 + W_ROW3}
        };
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
                BlockPos tp = toWorld(c, axis, d + D_MID_E, 38 + W_ROW1, 0);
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
        boolean rearGate = Math.abs(d) <= 4 && w > CAMPUS_MAX_W;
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
        if (!(w >= 20 && w <= CAMPUS_MAX_W && isBorder(d, w, CAMPUS_MIN_D, CAMPUS_MAX_D, 20, CAMPUS_MAX_W))) {
            return 0;
        }
        boolean open = (Math.abs(d) <= 7 && (w == 20 || w == CAMPUS_MAX_W))
                || (w == 20 && ((d >= -94 && d <= -82) || (d >= 84 && d <= 96)))
                || (Math.abs(d) >= CAMPUS_MAX_D - 2 && ((w >= 58 && w <= 68) || (w >= 98 && w <= 110)));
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

        // 1. Central Plaza & Dome Pavilion (open glass canopy d[-5..5], w[66..76], h=8)
        if (isInside(d, w, -5, 5, 44 + W_ROW2, 54 + W_ROW2)) {
            boolean corner = Math.abs(d) == 5 && (w == 44 + W_ROW2 || w == 54 + W_ROW2);
            if (corner) {
                for (int y = 0; y <= 7; y++) n += put(level, p.above(y), metal);
                n += put(level, p.above(8), lamp);
            }
            n += put(level, p.above(8), (Math.abs(d) <= 4 && w >= 45 + W_ROW2 && w <= 53 + W_ROW2) ? glass : metal);
            if ((Math.abs(d) == 2 && (w == 46 + W_ROW2 || w == 52 + W_ROW2))) {
                n += put(level, p.above(7), lamp);
            }
            return n;
        }

        // 2. Grand Vaulted Space Bridge Terminal (d[-14..14], w[110..140], sealed arched glass vault)
        if (isInside(d, w, -14, 14, 82 + W_ROW3, 112 + W_ROW3)) {
            return archedVaultHall(level, p, d, w, -14, 14, 82 + W_ROW3, 112 + W_ROW3, 11, 7, true,
                    (w == 82 + W_ROW3 && Math.abs(d) <= 4) || (w == 112 + W_ROW3 && Math.abs(d) <= 3),
                    brick, glass, lamp, metal);
        }

        // 3. 2-Level Panoramic Power Center (d[24..66], w[28..55], sealed arched steel-glass vault)
        if (isInside(d, w, 16 + D_MID_E, 58 + D_MID_E, 14 + W_ROW1, 41 + W_ROW1)) {
            return archedVaultHall(level, p, d, w, 16 + D_MID_E, 58 + D_MID_E, 14 + W_ROW1, 41 + W_ROW1, 11, 5, false,
                    (w == 41 + W_ROW1 && d >= 30 + D_MID_E && d <= 36 + D_MID_E)
                            || (d == 16 + D_MID_E && w >= 24 + W_ROW1 && w <= 28 + W_ROW1),
                    brick, glass, lamp, metal);
        }

        // 4. Ore Enrichment Complex (d[-66..-26], w[68..98], stepped hall h=9..12)
        if (isInside(d, w, -58 + D_MID_W, -18 + D_MID_W, 46 + W_ROW2, 76 + W_ROW2)) {
            return steppedIndustrialHall(level, p, d, w, -58 + D_MID_W, -18 + D_MID_W, 46 + W_ROW2, 76 + W_ROW2, 9,
                    (w == 46 + W_ROW2 && d >= -40 + D_MID_W && d <= -36 + D_MID_W)
                            || (d == -18 + D_MID_W && w >= 59 + W_ROW2 && w <= 63 + W_ROW2),
                    brick, glass, lamp, metal);
        }

        // 5. Chemical & Cryogenics Complex (d[26..66], w[68..98], stepped hall h=9..12)
        if (isInside(d, w, 18 + D_MID_E, 58 + D_MID_E, 46 + W_ROW2, 76 + W_ROW2)) {
            return steppedIndustrialHall(level, p, d, w, 18 + D_MID_E, 58 + D_MID_E, 46 + W_ROW2, 76 + W_ROW2, 9,
                    (w == 46 + W_ROW2 && d >= 36 + D_MID_E && d <= 40 + D_MID_E)
                            || (d == 18 + D_MID_E && w >= 59 + W_ROW2 && w <= 63 + W_ROW2),
                    brick, glass, lamp, metal);
        }

        // 6. Electronics Cleanroom, Replicator & Armory (d[26..66], w[110..139], glass cleanroom h=10..12)
        if (isInside(d, w, 18 + D_MID_E, 58 + D_MID_E, 82 + W_ROW3, 111 + W_ROW3)) {
            return steppedIndustrialHall(level, p, d, w, 18 + D_MID_E, 58 + D_MID_E, 82 + W_ROW3, 111 + W_ROW3, 10,
                    (w == 82 + W_ROW3 && d >= 36 + D_MID_E && d <= 40 + D_MID_E)
                            || (d == 18 + D_MID_E && w >= 94 + W_ROW3 && w <= 98 + W_ROW3),
                    brick, glass, lamp, metal);
        }

        // 7. Hevea Botanical Bio-Dome (d[-66..-26], w[110..139], real glass hemisphere h=14)
        if (isInside(d, w, -58 + D_MID_W, -18 + D_MID_W, 82 + W_ROW3, 111 + W_ROW3)) {
            double rx = 18.0D, rz = 13.5D;
            int bioD = -38 + D_MID_W;
            double bioW = 96.5D + W_ROW3;
            double nd = (d - bioD) / rx;
            double nw = (w - bioW) / rz;
            double r2 = nd * nd + nw * nw;
            if (r2 <= 1.05D) {
                boolean door = (w >= 82 + W_ROW3 && w <= 85 + W_ROW3 && Math.abs(d - bioD) <= 2)
                        || (d >= -21 + D_MID_W && d <= -18 + D_MID_W && Math.abs(w - (96 + W_ROW3)) <= 2);
                int domeY = (int) Math.round(14.0D * Math.sqrt(Math.max(0.0D, 1.0D - Math.min(1.0D, r2))));
                if (r2 >= 0.86D) {
                    n += put(level, p.below(), brick);
                    for (int y = 0; y <= Math.max(2, domeY); y++) {
                        if (door && y < 4) continue;
                        boolean rib = d == bioD || w == (96 + W_ROW3);
                        n += put(level, p.above(y), (y == 0 || rib) ? metal : glass);
                    }
                } else {
                    boolean floorLight = Math.floorMod(d - bioD, 6) == 0 && Math.floorMod(w - (96 + W_ROW3), 6) == 0 && r2 < 0.72D;
                    n += put(level, p.below(), floorLight ? lamp : Blocks.GRASS_BLOCK);
                    boolean rib = (d == bioD || w == (96 + W_ROW3));
                    n += put(level, p.above(Math.max(4, domeY)), rib ? metal : glass);
                    if (Math.floorMod(d, 6) == 0 && Math.floorMod(w, 6) == 0 && r2 < 0.65D) {
                        n += put(level, p.above(Math.max(3, domeY - 1)), lamp);
                    }
                }
            }
            return n;
        }

        // 8. 3-Tier Glass ATC Control Tower (d[-98..-84], w[28..42], h=22)
        if (isInside(d, w, -82 + D_FAR_W, -68 + D_FAR_W, 14 + W_ROW1, 28 + W_ROW1)) {
            int ad0 = -82 + D_FAR_W, ad1 = -68 + D_FAR_W;
            int aw0 = 14 + W_ROW1, aw1 = 28 + W_ROW1;
            boolean edge = isBorder(d, w, ad0, ad1, aw0, aw1);
            boolean door = (d == ad1 && w >= 19 + W_ROW1 && w <= 23 + W_ROW1);
            boolean coreEdge = isBorder(d, w, ad0 + 3, ad1 - 3, aw0 + 3, aw1 - 3);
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
                    boolean corner = (d == ad0 || d == ad1) && (w == aw0 || w == aw1);
                    n += put(level, p.above(y), corner ? metal : glass);
                }
                n += put(level, p.above(21), metal);
            } else {
                n += put(level, p.above(21), glass);
                if (Math.floorMod(d - ad0, 5) == 2 && Math.floorMod(w - aw0, 5) == 2) {
                    n += put(level, p.below(1), lamp);
                    n += put(level, p.above(5), lamp);
                    n += put(level, p.above(14), lamp);
                    n += put(level, p.above(20), lamp);
                }
            }
            return n;
        }

        // 9. West & East Sealed Arched Aviation Hangars (open fronts toward runway taxiways!)
        if (isInside(d, w, -82 + D_FAR_W, -61 + D_FAR_W, 30 + W_ROW1, 44 + W_ROW1)) {
            return archedVaultHall(level, p, d, w, -82 + D_FAR_W, -61 + D_FAR_W, 30 + W_ROW1, 44 + W_ROW1, 8, 5, true,
                    (w == 30 + W_ROW1 && d >= -78 + D_FAR_W && d <= -65 + D_FAR_W),
                    brick, glass, lamp, metal);
        }
        if (isInside(d, w, 61 + D_FAR_E, 82 + D_FAR_E, 14 + W_ROW1, 41 + W_ROW1)) {
            return archedVaultHall(level, p, d, w, 61 + D_FAR_E, 82 + D_FAR_E, 14 + W_ROW1, 41 + W_ROW1, 8, 5, true,
                    (w == 14 + W_ROW1 && d >= 65 + D_FAR_E && d <= 78 + D_FAR_E),
                    brick, glass, lamp, metal);
        }

        // 10. Trade Promenade (d[-66..-24], w[28..55], stepped glass arcade h=7..9)
        if (isInside(d, w, -58 + D_MID_W, -16 + D_MID_W, 14 + W_ROW1, 41 + W_ROW1)) {
            return steppedIndustrialHall(level, p, d, w, -58 + D_MID_W, -16 + D_MID_W, 14 + W_ROW1, 41 + W_ROW1, 7,
                    (w == 41 + W_ROW1 && d >= -44 + D_MID_W && d <= -30 + D_MID_W)
                            || (d == -16 + D_MID_W && w >= 24 + W_ROW1 && w <= 30 + W_ROW1),
                    brick, glass, lamp, metal);
        }

        // 11. Medical / Decontamination Wing (d[79..100], w[68..98], h=8..10)
        if (isInside(d, w, 61 + D_FAR_E, 82 + D_FAR_E, 46 + W_ROW2, 76 + W_ROW2)) {
            return steppedIndustrialHall(level, p, d, w, 61 + D_FAR_E, 82 + D_FAR_E, 46 + W_ROW2, 76 + W_ROW2, 8,
                    (w == 46 + W_ROW2 && d >= 69 + D_FAR_E && d <= 73 + D_FAR_E),
                    brick, glass, lamp, metal);
        }

        // 12. Living Quarters (west: d[-98..-77], w[68..98] & w[110..139], h=7..9)
        if (isInside(d, w, -82 + D_FAR_W, -61 + D_FAR_W, 46 + W_ROW2, 76 + W_ROW2)) {
            return steppedIndustrialHall(level, p, d, w, -82 + D_FAR_W, -61 + D_FAR_W, 46 + W_ROW2, 76 + W_ROW2, 7,
                    (w == 46 + W_ROW2 && d >= -74 + D_FAR_W && d <= -70 + D_FAR_W), brick, glass, lamp, metal);
        }
        if (isInside(d, w, -82 + D_FAR_W, -61 + D_FAR_W, 82 + W_ROW3, 111 + W_ROW3)) {
            return steppedIndustrialHall(level, p, d, w, -82 + D_FAR_W, -61 + D_FAR_W, 82 + W_ROW3, 111 + W_ROW3, 7,
                    (w == 82 + W_ROW3 && d >= -74 + D_FAR_W && d <= -70 + D_FAR_W), brick, glass, lamp, metal);
        }

        // 13. Logistics Depots (east: d[79..100], w[110..139], h=8..10)
        if (isInside(d, w, 61 + D_FAR_E, 82 + D_FAR_E, 82 + W_ROW3, 111 + W_ROW3)) {
            return steppedIndustrialHall(level, p, d, w, 61 + D_FAR_E, 82 + D_FAR_E, 82 + W_ROW3, 111 + W_ROW3, 8,
                    (w == 82 + W_ROW3 && d >= 69 + D_FAR_E && d <= 73 + D_FAR_E), brick, glass, lamp, metal);
        }

        // Boulevard street lamps along the wide avenues
        if ((w == 26 || w == 60 || w == 66 || w == 100 || w == 108)
                && Math.floorMod(d, 16) == 0 && Math.abs(d) <= 96
                && Math.abs(d) > 6 && !(d >= -23 && d <= -15) && !(d >= 15 && d <= 23)
                && !(d >= -76 && d <= -67) && !(d >= 67 && d <= 78)) {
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
                boolean sconce = !isDoor && !corner && (y == 2 || y == 5)
                        && (alongW ? Math.floorMod(w - w0, 4) == 2 : Math.floorMod(d - d0, 4) == 2);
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
        // Dense high-output lighting (VAULT_LAMP=15): 3-row ceiling grid every 4 blocks + 5x5 recessed floor grid!
        if (!edge) {
            int lenCoord = alongW ? (w - w0) : (d - d0);
            int spanCoord = (int) Math.round(Math.abs(offset));
            boolean lenLamp = Math.floorMod(lenCoord, 4) == 2;
            boolean spanLamp = spanCoord == 0 || spanCoord == Math.max(4, (int) (spanHalf * 0.50D));
            if (lenLamp && spanLamp) {
                n += put(level, p.above(roofY - 1), lamp);
            }
            if (Math.floorMod(d - d0, 5) == 2 && Math.floorMod(w - w0, 5) == 2) {
                n += put(level, p.below(1), lamp);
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
                boolean sconce = !isDoor && !corner && (y == 2 || y == 5)
                        && (Math.floorMod(d - d0, 4) == 2 || Math.floorMod(w - w0, 4) == 2);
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
        // Dense high-output lighting (VAULT_LAMP=15): 5x5 ceiling grid + 5x5 recessed floor grid!
        if (!edge && Math.floorMod(d - d0, 5) == 2 && Math.floorMod(w - w0, 5) == 2) {
            n += put(level, p.above(clerestory ? wallH + 1 : wallH - 1), lamp);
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

        n += put(level, toWorld(c, axis, 0, 46 + W_ROW2, 0), SCContent9.SETTLEMENT_CORE.get());
        BlockPos ringPos = toWorld(c, axis, 0, 50 + W_ROW2, 0);
        n += put(level, ringPos, SCContent9.EMBASSY_RING.get());
        if (level.getBlockEntity(ringPos) instanceof EmbassyRingBlockEntity ring) {
            ring.setEmbassyName(name);
            ring.setChanged();
        }

        Object[][] pads = {
                {8, 46 + W_ROW2, Tier.HV}, {-8, 46 + W_ROW2, Tier.HV},
                {8, 52 + W_ROW2, Tier.MV}, {-8, 52 + W_ROW2, Tier.MV}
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
        final int bw = 97 + W_ROW3;
        BlockPos bridgeCenter = toWorld(c, axis, 0, bw, 0);
        ensureBoxLoaded(level, bridgeCenter.getX() - 11, bridgeCenter.getZ() - 11,
                bridgeCenter.getX() + 11, bridgeCenter.getZ() + 11);

        for (int u = -4; u <= 4; u++) {
            for (int v = 0; v <= 8; v++) {
                for (int dw = -2; dw <= 2; dw++) {
                    level.setBlock(toWorld(c, axis, u, bw + dw, v), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }

        placeFacing(level, toWorld(c, axis, 0, bw, 0), SCContent8.BRIDGE_CONTROLLER.get(), dirMinusW(axis));
        level.setBlock(toWorld(c, axis, -3, bw, 0), SCContent8.BRIDGE_CAPACITOR.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, -2, bw, 0), SCContent8.BRIDGE_NAV_COMPUTER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, -1, bw, 0), SCContent8.BRIDGE_ENERGY_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 1, bw, 0), SCContent8.BRIDGE_GAS_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 2, bw, 0), SCContent8.BRIDGE_MASS_COMPENSATOR.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 3, bw, 0), SCContent8.BRIDGE_RING_COOLER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 0, bw + 1, 0), SCContent8.BRIDGE_PORTAL_SHIELD.get().defaultBlockState(), Block.UPDATE_ALL);

        for (int u = -3; u <= 3; u++) {
            for (int v = 1; v <= 7; v++) {
                if (Math.abs(u) == 3 || v == 1 || v == 7) {
                    level.setBlock(toWorld(c, axis, u, bw, v),
                            SCContent5.GRAVITY_COIL.get().defaultBlockState(), Block.UPDATE_ALL);
                    n++;
                }
            }
        }
        level.setBlock(toWorld(c, axis, -4, bw, 0), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 4, bw, 0), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, -4, bw, 8), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 4, bw, 8), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), Block.UPDATE_ALL);

        level.setBlock(toWorld(c, axis, -3, bw - 2, 0), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 3, bw - 2, 0), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, -3, bw + 2, 0), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 3, bw + 2, 0), SCContent7.GRAV_STABILISER.get().defaultBlockState(), Block.UPDATE_ALL);

        // Terminal departure lounge: illuminated walkway, glass railings, benches, consoles & lamps
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block node = SCContent9.rock(SubstrateRockKind.TRACE_NODE).get();
        for (int w = 84 + W_ROW3; w <= 94 + W_ROW3; w++) {
            put(level, toWorld(c, axis, -6, w, 0), glass);
            put(level, toWorld(c, axis, 6, w, 0), glass);
            if (w % 2 == 0) {
                put(level, toWorld(c, axis, 0, w, -1), node);
            }
        }
        for (int w : new int[]{87, 93, 103, 108}) {
            int ww = w + W_ROW3;
            put(level, toWorld(c, axis, -11, ww, 0), metal);
            put(level, toWorld(c, axis, -11, ww + 1, 0), metal);
            put(level, toWorld(c, axis, 11, ww, 0), metal);
            put(level, toWorld(c, axis, 11, ww + 1, 0), metal);
            put(level, toWorld(c, axis, -11, ww, 2), lamp);
            put(level, toWorld(c, axis, 11, ww, 2), lamp);
        }
        put(level, toWorld(c, axis, -11, 90 + W_ROW3, 0), Blocks.BARREL);
        put(level, toWorld(c, axis, 11, 101 + W_ROW3, 0), Blocks.BARREL);

        // Quantum Translator inside the Terminal foyer
        BlockPos qPos = toWorld(c, axis, 11, 92 + W_ROW3, 0);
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
        final int od = D_MID_E, ow = W_ROW1;
        Block lead = SCContent1.LEAD_BLOCK.get();
        Block leadGlass = SCContent1.LEAD_GLASS.get();
        Block gravCoil = SCContent5.GRAVITY_COIL.get();
        Block tokCoil = SCContent5.TOKAMAK_COIL.get();

        // 1. Singular Reactor SV (7x5x7)
        BlockPos singCenter = toWorld(c, axis, 22 + od, 22 + ow, 2);
        ensureBoxLoaded(level, singCenter.getX() - 6, singCenter.getZ() - 6, singCenter.getX() + 32, singCenter.getZ() + 26);
        for (int y = -2; y <= 2; y++) {
            for (int ld = -3; ld <= 3; ld++) {
                for (int lw = -3; lw <= 3; lw++) {
                    if (ld == 0 && y == 0 && lw == 0) continue;
                    BlockPos p = toWorld(c, axis, 22 + od + ld, 22 + ow + lw, 2 + y);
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
        level.setBlock(toWorld(c, axis, 20 + od, 19 + ow, 1), SCContent5.CAPSULE_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 24 + od, 19 + ow, 1), SCContent5.DATA_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        BlockPos svStorePos = toWorld(c, axis, 25 + od, 22 + ow, 1);
        placeFacing(level, svStorePos, SCContent2.ENERGY_STORAGES.get(Tier.SV).get(), dirPlusD(axis));
        if (level.getBlockEntity(svStorePos) instanceof BlockEntityEnergyStorageSC st) {
            st.setEnergyStoredDirect(st.getMaxEnergyStored() / 2);
            st.setPowerOn(true);
        }
        Block singTank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SINGULAR).get();
        BlockPos[] singTanks = {
                toWorld(c, axis, 19 + od, 24 + ow, 1),
                toWorld(c, axis, 25 + od, 20 + ow, 1),
                toWorld(c, axis, 25 + od, 24 + ow, 1),
                toWorld(c, axis, 24 + od, 25 + ow, 1)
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

        // 2. Tokamak XV (7x3x7)
        BlockPos tokCenter = toWorld(c, axis, 22 + od, 33 + ow, 1);
        for (int y = -1; y <= 1; y++) {
            for (int ld = -3; ld <= 3; ld++) {
                for (int lw = -3; lw <= 3; lw++) {
                    if (ld == 0 && y == 0 && lw == 0) continue;
                    BlockPos p = toWorld(c, axis, 22 + od + ld, 33 + ow + lw, 1 + y);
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
        level.setBlock(toWorld(c, axis, 20 + od, 30 + ow, 1), SCContent5.DATA_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        BlockPos xvStorePos = toWorld(c, axis, 25 + od, 33 + ow, 1);
        placeFacing(level, xvStorePos, SCContent2.ENERGY_STORAGES.get(Tier.XV).get(), dirPlusD(axis));
        if (level.getBlockEntity(xvStorePos) instanceof BlockEntityEnergyStorageSC st) {
            st.setEnergyStoredDirect(st.getMaxEnergyStored() / 2);
            st.setPowerOn(true);
        }
        Block scTank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SUPERCONDUCTOR).get();
        BlockPos[] tokTanks = {
                toWorld(c, axis, 19 + od, 31 + ow, 1),
                toWorld(c, axis, 19 + od, 35 + ow, 1),
                toWorld(c, axis, 25 + od, 31 + ow, 1),
                toWorld(c, axis, 25 + od, 35 + ow, 1)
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

        // 3. Energy Bank 5x5x5 (SV)
        BlockPos ctrlPos = toWorld(c, axis, 33 + od, 20 + ow, 1);
        BlockPos in1Pos = toWorld(c, axis, 31 + od, 22 + ow, 1);
        BlockPos in2Pos = toWorld(c, axis, 35 + od, 22 + ow, 1);
        BlockPos outPos = toWorld(c, axis, 33 + od, 24 + ow, 1);
        Block port = SCContent2.ENERGY_BANK_PORTS.get(Tier.SV).get();
        for (int dd = -2; dd <= 2; dd++) {
            for (int dy = 0; dy <= 4; dy++) {
                for (int dw = -2; dw <= 2; dw++) {
                    BlockPos bp = toWorld(c, axis, 33 + od + dd, 22 + ow + dw, dy);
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

        // 4. 7-Stage Cascading Transformer Substation
        Tier[] trTiers = {Tier.XV, Tier.QV, Tier.IV, Tier.EV, Tier.HV, Tier.MV, Tier.LV};
        CableType[] outCables = {
                CableType.EXO, CableType.QUANTUM, CableType.NIOBIUM_TITANIUM,
                CableType.SUPERCONDUCTOR, CableType.TUNGSTEN, CableType.SILVER, CableType.COPPER_INSULATED
        };
        for (int i = 0; i < trTiers.length; i++) {
            int dPos = 49 + od - i * 2;
            BlockPos tp = toWorld(c, axis, dPos, 38 + ow, 0);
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
            n += placeConduit(level, toWorld(c, axis, dPos - 1, 38 + ow, 0), outCables[i], null, false);
            n++;
        }

        // 5. EU <-> FE Converter + Power Center monitoring desks
        BlockPos convPos = toWorld(c, axis, 52 + od, 31 + ow, 0);
        placeFacing(level, convPos, SCContent2.ENERGY_CONVERTER.get(), dirMinusD(axis));
        if (level.getBlockEntity(convPos) instanceof BlockEntityEnergyBase cBe) {
            cBe.setEnergyStoredDirect(cBe.getMaxEnergyStored());
            cBe.setPowerOn(true);
        }
        put(level, toWorld(c, axis, 48 + od, 22 + ow, 0), SCContent9.rock(SubstrateRockKind.TRACE_NODE).get());
        put(level, toWorld(c, axis, 50 + od, 22 + ow, 0), Blocks.BARREL);
        put(level, toWorld(c, axis, 52 + od, 22 + ow, 0), SCContent9.ruin(RuinBlockKind.RUIN_METAL).get());
        n++;

        // 6. Rooftop Solar Array
        GeneratorType[] solars = {
                GeneratorType.SOLAR_SI, GeneratorType.SOLAR_GAAS, GeneratorType.SOLAR_NANO,
                GeneratorType.SOLAR_QUANTUM, GeneratorType.SOLAR_EXO
        };
        for (int i = 0; i < solars.length; i++) {
            BlockPos sp = toWorld(c, axis, 39 + od + i * 2, 22 + ow, 17);
            placeFacing(level, sp, SCContent4.generatorBlock(solars[i]).get(), dirMinusW(axis));
            if (level.getBlockEntity(sp) instanceof BlockEntityGeneratorSC sGen) {
                sGen.setPowerOn(true);
            }
            n++;
        }

        // 7. Two Wireless TX Towers on Power Center roof (HV -> ATC Tower, MV -> East Hangar)
        placeFacing(level, toWorld(c, axis, 18 + od, 17 + ow, 17), SCContent2.WIRELESS_TX.get(Tier.HV).get(), dirMinusD(axis));
        placeFacing(level, toWorld(c, axis, 56 + od, 17 + ow, 17), SCContent2.WIRELESS_TX.get(Tier.MV).get(), dirPlusD(axis));
        return n + 2;
    }

    private static int installOreHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        final int od = D_MID_W, ow = W_ROW2;
        int n = buildEmbassyAdvancedFactory(level, c, axis, -38 + od, 61 + ow, PlantKind.ORES_ADV);
        Block[] lvBench = {
                SCContent0.CRUSHER.get(),
                SCContent4.machineBlock(MachineType.ELECTRIC_FURNACE).get(),
                SCContent4.machineBlock(MachineType.ORE_WASHER).get(),
                SCContent4.machineBlock(MachineType.ROLLING_MACHINE).get(),
                SCContent4.machineBlock(MachineType.KILN).get(),
                SCContent4.machineBlock(MachineType.FLUID_CELL_FILLER).get()
        };
        for (int i = 0; i < lvBench.length; i++) {
            placePoweredMachine(level, toWorld(c, axis, -28 + od + i, 52 + ow, 0), lvBench[i], dirMinusW(axis));
            n++;
        }
        MachineType[] mvBench = {
                MachineType.CENTRIFUGE, MachineType.INDUCTION_FURNACE, MachineType.UPGRADE_STATION_MV
        };
        for (int i = 0; i < mvBench.length; i++) {
            placePoweredMachine(level, toWorld(c, axis, -52 + od, 52 + ow + i, 0), SCContent4.machineBlock(mvBench[i]).get(), dirPlusD(axis));
            n++;
        }
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        for (int d : new int[]{-54, -50, -24, -21}) {
            put(level, toWorld(c, axis, d + od, 71 + ow, 0), metal);
            put(level, toWorld(c, axis, d + od, 71 + ow, 1), Blocks.BARREL);
        }
        BlockPos waterPos = toWorld(c, axis, -46 + od, 57 + ow, 0);
        level.setBlock(waterPos.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        placeFacing(level, waterPos, SCContent3.WATER_INTAKE.get(), dirPlusD(axis));
        put(level, toWorld(c, axis, -39 + od, 55 + ow, 0), Blocks.BARREL);
        return n + 2;
    }

    private static int installChemHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        final int od = D_MID_E, ow = W_ROW2;
        int n = buildEmbassyAdvancedFactory(level, c, axis, 38 + od, 61 + ow, PlantKind.CHEMISTRY_ADV);
        Block tank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get();
        int[] tankDs = {27, 30, 33, 43, 46, 49};
        SCFluidId[] fluids = {
                SCFluidId.HCL, SCFluidId.HF, SCFluidId.NAOH,
                SCFluidId.HYDROGEN, SCFluidId.OXYGEN, SCFluidId.LIQUID_HELIUM
        };
        for (int i = 0; i < tankDs.length; i++) {
            fillTankBlock(level, toWorld(c, axis, tankDs[i] + od, 54 + ow, 0), tank, fluids[i], 0.65D);
            n++;
        }
        MachineType[] mvChem = {
                MachineType.CHEM_REACTOR, MachineType.CHLOR_ALKALI_ELECTROLYZER,
                MachineType.CVD_CHAMBER, MachineType.BOILER_MV
        };
        for (int i = 0; i < mvChem.length; i++) {
            placePoweredMachine(level, toWorld(c, axis, 22 + od, 52 + ow + i, 0), SCContent4.machineBlock(mvChem[i]).get(), dirPlusD(axis));
            n++;
        }
        placePoweredMachine(level, toWorld(c, axis, 54 + od, 58 + ow, 0), SCContent4.machineBlock(MachineType.AIR_SEPARATOR).get(), dirMinusD(axis));
        placePoweredMachine(level, toWorld(c, axis, 54 + od, 59 + ow, 0), SCContent4.machineBlock(MachineType.REFINERY).get(), dirMinusD(axis));
        Block scTank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SUPERCONDUCTOR).get();
        fillTankBlock(level, toWorld(c, axis, 54 + od, 63 + ow, 0), scTank, SCFluidId.OXYGEN, 0.8D);
        fillTankBlock(level, toWorld(c, axis, 54 + od, 65 + ow, 0), scTank, SCFluidId.ARGON, 0.8D);
        BlockPos waterPos = toWorld(c, axis, 52 + od, 56 + ow, 0);
        level.setBlock(waterPos.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        placeFacing(level, waterPos, SCContent3.WATER_INTAKE.get(), dirMinusD(axis));
        placeFacing(level, toWorld(c, axis, 48 + od, 69 + ow, 0), SCContent3.DISPOSAL_TANK.get(), dirMinusD(axis));
        return n + 6;
    }

    private static int installElectronicsHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        final int od = D_MID_E, ow = W_ROW3;
        int n = buildEmbassyAdvancedFactory(level, c, axis, 38 + od, 96 + ow, PlantKind.ELECTRONICS_ADV);
        placePoweredMachine(level, toWorld(c, axis, 25 + od, 90 + ow, 0), SCContent5.REPLICATOR.get(), dirMinusW(axis));
        BlockPos armorPos = toWorld(c, axis, 23 + od, 98 + ow, 0);
        placeFacing(level, armorPos, SCContent7.ARMOR_STATION.get(), dirMinusW(axis));
        if (level.getBlockEntity(armorPos) instanceof ArmorStationBlockEntity aBe) {
            aBe.setEnergyStoredDirect(aBe.getMaxEnergyStored());
            aBe.setPowerOn(true);
        }
        BlockPos singPos = toWorld(c, axis, 27 + od, 104 + ow, 0);
        placeFacing(level, singPos, SCContent7.SINGULAR_STATION.get(), dirMinusW(axis));
        if (level.getBlockEntity(singPos) instanceof SingularStationBlockEntity sBe) {
            sBe.setEnergyStoredDirect(sBe.getMaxEnergyStored());
            sBe.setPowerOn(true);
        }
        MachineType[] mvElec = {
                MachineType.WIRE_SAW, MachineType.OXIDATION_FURNACE, MachineType.PHOTORESIST_COATER,
                MachineType.ETCHING_BATH, MachineType.SPUTTERER, MachineType.PACKAGER
        };
        for (int i = 0; i < mvElec.length; i++) {
            placePoweredMachine(level, toWorld(c, axis, 22 + od, 88 + ow + i, 0), SCContent4.machineBlock(mvElec[i]).get(), dirPlusD(axis));
            n++;
        }
        MachineType[] hvElec = {
                MachineType.CZOCHRALSKI_PULLER, MachineType.STEPPER,
                MachineType.ION_IMPLANTER, MachineType.UPGRADE_STATION_HV
        };
        for (int i = 0; i < hvElec.length; i++) {
            placePoweredMachine(level, toWorld(c, axis, 54 + od, 88 + ow + i, 0), SCContent4.machineBlock(hvElec[i]).get(), dirMinusD(axis));
            n++;
        }
        return n + 3;
    }

    private static int installHeveaBioDome(ServerLevel level, BlockPos c, Direction.Axis axis) {
        final int od = D_MID_W, ow = W_ROW3;
        int n = 0;
        int[][] trees = {{-46, 98}, {-38, 102}, {-30, 98}, {-44, 90}, {-32, 90}};
        for (int[] t : trees) {
            BlockPos base = toWorld(c, axis, t[0] + od, t[1] + ow, 0);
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
        placePoweredMachine(level, toWorld(c, axis, -38 + od, 92 + ow, 0), SCContent5.TREEFARM.get(), dirMinusW(axis));
        placePoweredMachine(level, toWorld(c, axis, -26 + od, 92 + ow, 0), SCContent5.AUTOFARM.get(), dirMinusW(axis));
        BlockPos bioWater = toWorld(c, axis, -32 + od, 92 + ow, 0);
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
        final int od = D_FAR_W, ow = W_ROW1;
        int n = 0;
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block node = SCContent9.rock(SubstrateRockKind.TRACE_NODE).get();

        // ATC Tower Relay + Mast + Wireless RX (HV) beside relay + internal ladder & flight deck consoles
        BlockPos towerCenter = toWorld(c, axis, -75 + od, 21 + ow, 0);
        n += put(level, towerCenter.above(22), SCContent9.RELAY.get());
        n += put(level, towerCenter.above(23), SCContent9.RELAY_MAST.get());
        n += put(level, towerCenter.above(24), SCContent9.RELAY_MAST.get());
        placeFacing(level, toWorld(c, axis, -74 + od, 21 + ow, 22), SCContent2.WIRELESS_RX.get(Tier.HV).get(), dirPlusD(axis));
        for (int y = 0; y <= 15; y++) {
            putState(level, toWorld(c, axis, -78 + od, 21 + ow, y),
                    Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, dirPlusD(axis)));
        }
        for (int d = -79; d <= -71; d++) {
            put(level, toWorld(c, axis, d + od, 16 + ow, 16), (d % 2 == 0) ? node : metal);
        }
        put(level, toWorld(c, axis, -75 + od, 21 + ow, 20), lamp);

        // West Hangar dock plates, beacon, HV Charge Pad, fuel tanks & voxel Recon Lander
        for (int d = -76; d <= -67; d++) {
            for (int w = 33; w <= 41; w++) {
                n += put(level, toWorld(c, axis, d + od, w + ow, -1), SCContent9.DOCK_PLATE.get());
            }
        }
        n += put(level, toWorld(c, axis, -72 + od, 32 + ow, 0), SCContent9.DOCK_BEACON.get());
        placePoweredMachine(level, toWorld(c, axis, -64 + od, 34 + ow, 0), SCContent2.CHARGE_PADS.get(Tier.HV).get(), dirMinusW(axis));
        Block tank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get();
        fillTankBlock(level, toWorld(c, axis, -79 + od, 41 + ow, 0), tank, SCFluidId.DIESEL, 0.85D);
        fillTankBlock(level, toWorld(c, axis, -77 + od, 41 + ow, 0), tank, SCFluidId.HYDROGEN, 0.85D);
        put(level, toWorld(c, axis, -64 + od, 41 + ow, 0), Blocks.ANVIL);
        put(level, toWorld(c, axis, -63 + od, 41 + ow, 0), Blocks.CRAFTING_TABLE);
        put(level, toWorld(c, axis, -63 + od, 40 + ow, 0), Blocks.BARREL);

        // Voxel Recon Lander
        for (int ld = -1; ld <= 1; ld++) {
            for (int lw = -2; lw <= 1; lw++) {
                put(level, toWorld(c, axis, -72 + od + ld, 37 + ow + lw, 1), metal);
            }
        }
        put(level, toWorld(c, axis, -74 + od, 35 + ow, 0), metal);
        put(level, toWorld(c, axis, -70 + od, 35 + ow, 0), metal);
        put(level, toWorld(c, axis, -74 + od, 39 + ow, 0), metal);
        put(level, toWorld(c, axis, -70 + od, 39 + ow, 0), metal);
        put(level, toWorld(c, axis, -72 + od, 36 + ow, 2), glass);
        put(level, toWorld(c, axis, -72 + od, 37 + ow, 2), glass);
        put(level, toWorld(c, axis, -72 + od, 38 + ow, 1), lamp);
        return n + 10;
    }

    private static int installEastHangar(ServerLevel level, BlockPos c, Direction.Axis axis) {
        final int od = D_FAR_E, ow = W_ROW1;
        int n = 0;
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block trace = SCContent9.rock(SubstrateRockKind.COPPER_TRACE).get();

        // East Hangar dock plates, beacon, Wireless RX (MV), HV Charge Pad & fuel tanks
        for (int d = 67; d <= 76; d++) {
            for (int w = 18; w <= 36; w++) {
                n += put(level, toWorld(c, axis, d + od, w + ow, -1), SCContent9.DOCK_PLATE.get());
            }
        }
        n += put(level, toWorld(c, axis, 71 + od, 16 + ow, 0), SCContent9.DOCK_BEACON.get());
        placeFacing(level, toWorld(c, axis, 71 + od, 27 + ow, 14), SCContent2.WIRELESS_RX.get(Tier.MV).get(), dirMinusD(axis));
        placePoweredMachine(level, toWorld(c, axis, 64 + od, 36 + ow, 0), SCContent2.CHARGE_PADS.get(Tier.HV).get(), dirMinusW(axis));
        Block tank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get();
        fillTankBlock(level, toWorld(c, axis, 79 + od, 36 + ow, 0), tank, SCFluidId.DIESEL, 0.85D);
        fillTankBlock(level, toWorld(c, axis, 79 + od, 38 + ow, 0), tank, SCFluidId.HYDROGEN, 0.85D);
        put(level, toWorld(c, axis, 64 + od, 39 + ow, 0), Blocks.ANVIL);
        put(level, toWorld(c, axis, 65 + od, 39 + ow, 0), Blocks.CRAFTING_TABLE);
        put(level, toWorld(c, axis, 66 + od, 39 + ow, 0), Blocks.BARREL);
        put(level, toWorld(c, axis, 67 + od, 39 + ow, 0), Blocks.BARREL);

        // Voxel Transport Shuttle
        for (int w = 22; w <= 32; w++) {
            for (int ld = -1; ld <= 1; ld++) {
                put(level, toWorld(c, axis, 71 + od + ld, w + ow, 1), metal);
                if (w >= 24 && w <= 30) {
                    put(level, toWorld(c, axis, 71 + od + ld, w + ow, 2), (w <= 25 && ld == 0) ? glass : metal);
                }
            }
            if (w >= 26 && w <= 30) {
                put(level, toWorld(c, axis, 71 + od, w + ow, 3), trace);
            }
        }
        for (int ld : new int[]{-3, -2, 2, 3}) {
            for (int w = 26; w <= 29; w++) {
                put(level, toWorld(c, axis, 71 + od + ld, w + ow, 1), metal);
            }
            if (Math.abs(ld) == 3) {
                put(level, toWorld(c, axis, 71 + od + ld, 28 + ow, 2), lamp);
            }
        }
        put(level, toWorld(c, axis, 70 + od, 33 + ow, 1), lamp);
        put(level, toWorld(c, axis, 72 + od, 33 + ow, 1), lamp);
        for (int[] leg : new int[][]{{70, 23}, {72, 23}, {69, 30}, {73, 30}}) {
            put(level, toWorld(c, axis, leg[0] + od, leg[1] + ow, 0), metal);
        }
        return n + 10;
    }

    private static int installMedicalLabAndDepots(ServerLevel level, BlockPos c, Direction.Axis axis) {
        final int od = D_FAR_E, owM = W_ROW2, owD = W_ROW3;
        int n = 0;
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        Block lead = SCContent1.LEAD_BLOCK.get();
        Block leadGlass = SCContent1.LEAD_GLASS.get();
        Block node = SCContent9.rock(SubstrateRockKind.TRACE_NODE).get();

        // Medical Wing: 3 glass-partitioned Decontamination Shower bays
        for (int sd : new int[]{66, 71, 76}) {
            placePoweredMachine(level, toWorld(c, axis, sd + od, 60 + owM, 0), SCContent5.SHOWER.get(), dirMinusW(axis));
            for (int y = 0; y <= 2; y++) {
                put(level, toWorld(c, axis, sd + od - 2, 60 + owM, y), glass);
                put(level, toWorld(c, axis, sd + od + 2, 60 + owM, y), glass);
            }
            put(level, toWorld(c, axis, sd + od, 60 + owM, 3), lamp);
            n++;
        }
        BlockPos waterPos = toWorld(c, axis, 79 + od, 58 + owM, 0);
        level.setBlock(waterPos.below(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        placeFacing(level, waterPos, SCContent3.WATER_INTAKE.get(), dirMinusD(axis));
        Block steelTank = SCContent0.TANK_STEEL.get();
        fillTankFluid(level, toWorld(c, axis, 73 + od, 57 + owM, 0), steelTank, Fluids.WATER, 0.9D);
        fillTankFluid(level, toWorld(c, axis, 76 + od, 57 + owM, 0), steelTank, Fluids.WATER, 0.9D);

        for (int d = 64; d <= 69; d++) {
            for (int w = 66; w <= 72; w++) {
                boolean border = d == 64 || d == 69 || w == 66 || w == 72;
                if (!border) continue;
                boolean door = d == 66 && w == 66;
                for (int y = 0; y <= 3; y++) {
                    if (door && y < 3) continue;
                    put(level, toWorld(c, axis, d + od, w + owM, y), (y == 1 || y == 2) ? leadGlass : lead);
                }
            }
        }
        put(level, toWorld(c, axis, 66 + od, 69 + owM, 0), node);
        put(level, toWorld(c, axis, 67 + od, 69 + owM, 0), lamp);

        for (int bd : new int[]{73, 76, 79}) {
            placeBed(level, c, axis, bd + od, 69 + owM, dirMinusW(axis));
            put(level, toWorld(c, axis, bd + od, 72 + owM, 0), Blocks.BARREL);
        }
        put(level, toWorld(c, axis, 73 + od, 66 + owM, 0), metal);
        put(level, toWorld(c, axis, 74 + od, 66 + owM, 0), Blocks.CRAFTING_TABLE);
        put(level, toWorld(c, axis, 75 + od, 66 + owM, 0), Blocks.BARREL);

        // Logistics Depots
        int[][] racks = {
                {66, 98}, {66, 102}, {66, 106}, {74, 90}, {74, 96}, {74, 102}, {74, 106}, {78, 96}, {78, 102}
        };
        for (int[] rk : racks) {
            BlockPos p = toWorld(c, axis, rk[0] + od, rk[1] + owD, 0);
            put(level, p, metal);
            put(level, p.above(1), Blocks.BARREL);
            put(level, p.above(2), Blocks.BARREL);
        }
        put(level, toWorld(c, axis, 66 + od, 92 + owD, 0), Blocks.BARREL);
        fillTankBlock(level, toWorld(c, axis, 78 + od, 86 + owD, 0),
                SCContent0.TANK_STEEL.get(), SCFluidId.DIESEL, 0.8D);
        fillTankBlock(level, toWorld(c, axis, 75 + od, 86 + owD, 0),
                SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get(), SCFluidId.OXYGEN, 0.8D);
        fillTankBlock(level, toWorld(c, axis, 72 + od, 86 + owD, 0),
                SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SUPERCONDUCTOR).get(), SCFluidId.ARGON, 0.8D);
        fillTankBlock(level, toWorld(c, axis, 69 + od, 86 + owD, 0),
                SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SINGULAR).get(), SCFluidId.LIQUID_HELIUM, 0.8D);
        return n + 8;
    }

    private static int installLivingQuartersInteriors(ServerLevel level, BlockPos c, Direction.Axis axis) {
        final int od = D_FAR_W;
        int n = 0;
        Block brick = SCContent9.rock(SubstrateRockKind.SETTLEMENT_BRICK).get();
        Block glass = SCContent9.SETTLEMENT_GLASS.get();
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        int[][] wings = {{46 + W_ROW2, 76 + W_ROW2}, {82 + W_ROW3, 111 + W_ROW3}};
        for (int[] wg : wings) {
            int wMid = (wg[0] + wg[1]) / 2;
            for (int d = -80; d <= -63; d++) {
                if (d == -72 || d == -71) continue;
                for (int y = 0; y <= 2; y++) {
                    put(level, toWorld(c, axis, d + od, wMid, y), y == 1 ? glass : brick);
                }
            }
            int[][] cabins = {
                    {-76 + od, wg[0] + 6}, {-66 + od, wg[0] + 6},
                    {-76 + od, wg[1] - 6}, {-66 + od, wg[1] - 6}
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
        final int od = D_MID_W, ow = W_ROW1;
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
            int md = mOff[i][0] + od, mw = mOff[i][1] + ow;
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
                {-44 + D_MID_W, 20 + W_ROW1}, {-34 + D_MID_W, 20 + W_ROW1}, {-24 + D_MID_W, 20 + W_ROW1},
                {-44 + D_MID_W, 34 + W_ROW1}, {-34 + D_MID_W, 34 + W_ROW1}, {-24 + D_MID_W, 34 + W_ROW1}
        };
        for (int i = 0; i < merchants.length; i++) {
            if (!inChunkRange(mOff[i][0], mOff[i][1], dStart, dEnd, wStart, wEnd)) continue;
            if (spawnTunerIfAbsent(level, toWorld(c, axis, mOff[i][0], mOff[i][1], 0), merchants[i], false)) n++;
        }

        if (inChunkRange(-4, 52 + W_ROW2, dStart, dEnd, wStart, wEnd)) {
            if (spawnTunerIfAbsent(level, toWorld(c, axis, -4, 52 + W_ROW2, 0), NpcProfessionKind.ELDER, true)) n++;
        }
        if (inChunkRange(4, 52 + W_ROW2, dStart, dEnd, wStart, wEnd)) {
            if (spawnTunerIfAbsent(level, toWorld(c, axis, 4, 52 + W_ROW2, 0), NpcProfessionKind.DISPATCHER, false)) n++;
        }

        NpcProfessionKind[] ranks = {
                NpcProfessionKind.CAPTAIN, NpcProfessionKind.CAPTAIN,
                NpcProfessionKind.SENIOR_WARDEN, NpcProfessionKind.SENIOR_WARDEN,
                NpcProfessionKind.SENIOR_WARDEN, NpcProfessionKind.SENTRY,
                NpcProfessionKind.SENTRY, NpcProfessionKind.SENTRY,
                NpcProfessionKind.SENTRY, NpcProfessionKind.SENTRY
        };
        int[][] gOff = {
                {-8, 22, 0}, {8, 22, 0}, {0, 142, 0},
                {-10, DOME_CENTER_W, 0}, {10, DOME_CENTER_W, 0}, {-88, 42, 0},
                {89, 22, 0}, {-46, 63, 0}, {46, 63, 0},
                {0, 104, 0}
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
