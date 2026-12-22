package com.sc.substrate;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity;
import com.sc.block.BlockEnergyBankControllerSC;
import com.sc.block.BlockEnergyBankPortSC;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockTankSC;
import com.sc.block.BlockTransformerSC;
import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.blockentity.BlockEntityEnergyStorageSC;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.blockentity.BlockEntityTankSC;
import com.sc.blockentity.BlockEntityTransformerSC;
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
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.substrate.SubstrateBlocksAndItemsSC.EmbassyRingBlockEntity;
import com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC;
import com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC;
import com.sc.substrate.SubstrateEnumsSC.SubstrateRockKind;
import com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * Chunk-sliced industrial Silicon Age Embassy Tech-Village builder (Hybrid Naukograd Si-14 + Expedition Citadel):
 * - Dense campus (d in [-33..28], w in [6..56]) beside the 301-block airfield runway:
 *   1. Grand Glass-Domed Space Bridge Terminal (real formed 7x7 Space Bridge + Embassy Ring + Ambassador + Dispatcher)
 *   2. Glazed Power Center & Substation (full-modification Singular Reactor SV 7x5x7 with live black hole
 *      + Dyson rings + containment shield, 75%-charged Energy Bank 3x3x3, 3 cascading Transformers,
 *      sealed underground Creative power core, and exterior HV Charge Pad)
 *   3. Ore Processing Hall (real formed MV Ore Plant 5x3x5 CTM + LV/MV workshop machines)
 *   4. Chemical Plant Hall (real formed HV Chemistry Plant 5x3x5 CTM + Tungsten Tanks)
 *   5. Electronics Cleanroom & Armory (real formed HV Electronics Plant 5x3x5 CTM + Armor & Singular Stations)
 *   6. Trade Arcade (Quartermaster, Technologist, Metallurgist, Gas Tech, Armourer, Salvager)
 *   7. Tall ATC Control Tower (Relay + Relay Mast + Settlement Core + Wardens) & Hevea Botanical Greenhouse
 * - Connected by Copper Trace boulevards and real overhead HV/MV/LV/EV cable gantries.
 */
public final class EmbassyCampusBuilderSC {

    public static final int CAMPUS_MIN_D = -33;
    public static final int CAMPUS_MAX_D = 29;
    public static final int CAMPUS_MIN_W = 6;
    public static final int CAMPUS_MAX_W = 56;
    private static final int SKY_CLEAR = 15;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private EmbassyCampusBuilderSC() {}

    public static BlockPos toWorld(BlockPos c, Direction.Axis axis, int d, int w, int y) {
        return axis == Direction.Axis.X ? c.offset(d, y, w) : c.offset(w, y, d);
    }

    private static int put(ServerLevel level, BlockPos p, Block block) {
        return putState(level, p, block.defaultBlockState());
    }

    private static int putState(ServerLevel level, BlockPos p, BlockState st) {
        var existing = level.getBlockState(p);
        if (existing.equals(st) || existing.hasBlockEntity()) return 0;
        return level.setBlock(p, st, FLAGS) && !st.isAir() ? 1 : 0;
    }

    private static boolean isInside(int d, int w, int d0, int d1, int w0, int w1) {
        return d >= d0 && d <= d1 && w >= w0 && w <= w1;
    }

    private static boolean isOwnCampusBlock(BlockState st) {
        if (st.isAir()) return false;
        return SiliconAgeMod.MODID.equals(BuiltInRegistries.BLOCK.getKey(st.getBlock()).getNamespace());
    }

    private static int clearSkyAir(ServerLevel level, BlockPos p) {
        var existing = level.getBlockState(p);
        if (existing.isAir() || existing.hasBlockEntity() || isOwnCampusBlock(existing)) return 0;
        level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
        return 0;
    }

    private static boolean isBorder(int d, int w, int d0, int d1, int w0, int w1) {
        return isInside(d, w, d0, d1, w0, w1) && (d == d0 || d == d1 || w == w0 || w == w1);
    }

    /** Builds one chunk's slice of the Embassy Campus shell, roads, cable gantries, and anchored multiblocks. */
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
        Block lamp = SCContent9.ruin(SubstrateEnumsSC.RuinBlockKind.VAULT_LAMP).get();
        Block metal = SCContent9.ruin(SubstrateEnumsSC.RuinBlockKind.RUIN_METAL).get();

        // 1. Campus deck, roads, walls, roofs, overhead cable gantries
        for (int d = dStart; d <= dEnd; d++) {
            for (int w = wStart; w <= wEnd; w++) {
                BlockPos p = toWorld(c, axis, d, w, 0);
                // Clear sky above campus (preserve existing BlockEntities & already-placed Silicon Age multiblocks)
                for (int y = 0; y < SKY_CLEAR; y++) {
                    clearSkyAir(level, p.above(y));
                }

                // Paved floor with glowing Copper Trace boulevards & Trace Node intersections
                boolean mainBlvd = (d == 0 && w >= 6 && w <= 25);
                boolean crossBlvd1 = (w == 24 && d >= -29 && d <= 26);
                boolean crossBlvd2 = (w == 41 && d >= -27 && d <= 26);
                Block floorBlock;
                if ((mainBlvd && (crossBlvd1 || w == 15)) || (crossBlvd1 && (d == -18 || d == 18))
                        || (crossBlvd2 && (d == 0 || d == -18 || d == 18))) {
                    floorBlock = node;
                } else if (mainBlvd || crossBlvd1 || crossBlvd2) {
                    floorBlock = trace;
                } else {
                    floorBlock = brick;
                }
                n += put(level, p.below(), floorBlock);

                // Solid sub-deck & structural pilings when foundation is enabled
                if (withFoundation) {
                    n += buildCampusFoundation(level, p, d, w);
                }

                // Build the 7 industrial halls + ATC tower + Greenhouse
                n += buildHallShell(level, p, d, w, brick, glass, lamp, metal);

                // Overhead power cable gantry along cross-boulevard (w == 24, y == 5) & branches
                n += buildCableGantry(level, p, d, w, metal);
            }
        }

        // 2. Atomic anchored installations (triggered exactly once when the anchor cell falls inside this chunk)
        if (inChunkRange(0, 33, dStart, dEnd, wStart, wEnd)) {
            n += installSpaceBridgeTerminal(level, c, axis, name);
        }
        if (inChunkRange(19, 15, dStart, dEnd, wStart, wEnd)) {
            n += installPowerCenter(level, c, axis);
        }
        if (inChunkRange(-20, 33, dStart, dEnd, wStart, wEnd)) {
            n += installOreHall(level, c, axis);
        }
        if (inChunkRange(19, 33, dStart, dEnd, wStart, wEnd)) {
            n += installChemHall(level, c, axis);
        }
        if (inChunkRange(0, 49, dStart, dEnd, wStart, wEnd)) {
            n += installElectronicsHall(level, c, axis);
        }
        if (inChunkRange(-19, 15, dStart, dEnd, wStart, wEnd)) {
            n += installTradeArcade(level, c, axis);
        }
        if (inChunkRange(-31, 13, dStart, dEnd, wStart, wEnd)) {
            n += installAtcTowerAndGuards(level, c, axis);
        }
        if (inChunkRange(-20, 49, dStart, dEnd, wStart, wEnd)) {
            n += installHeveaGreenhouse(level, c, axis);
        }

        return n;
    }

    private static boolean inChunkRange(int ad, int aw, int dStart, int dEnd, int wStart, int wEnd) {
        return ad >= dStart && ad <= dEnd && aw >= wStart && aw <= wEnd;
    }

    private static int buildCampusFoundation(ServerLevel level, BlockPos p, int d, int w) {
        int n = 0;
        BlockPos sub = p.below(2);
        if (isSoftOrVoid(level, sub)) {
            n += put(level, sub, Blocks.STONE_BRICKS);
        }
        if (Math.floorMod(d, 8) == 0 && Math.floorMod(w, 8) == 0) {
            int minY = Math.max(level.getMinBuildHeight() + 2, p.getY() - 24);
            for (int y = p.getY() - 3; y >= minY; y--) {
                BlockPos col = new BlockPos(p.getX(), y, p.getZ());
                if (!isSoftOrVoid(level, col)) break;
                n += put(level, col, Blocks.STONE_BRICKS);
            }
        }
        return n;
    }

    private static boolean isSoftOrVoid(ServerLevel level, BlockPos p) {
        var st = level.getBlockState(p);
        if (st.hasBlockEntity()) return false;
        return st.isAir() || !st.blocksMotion() || !st.getFluidState().isEmpty();
    }

    private static int buildHallShell(
            ServerLevel level, BlockPos p, int d, int w,
            Block brick, Block glass, Block lamp, Block metal
    ) {
        int n = 0;
        // 1. Space Bridge Terminal (d in [-7, 7], w in [26, 39], vaulted glass dome h=11)
        if (isInside(d, w, -7, 7, 26, 39)) {
            boolean edge = isBorder(d, w, -7, 7, 26, 39);
            boolean door = (w == 26 && Math.abs(d) <= 2) || (w == 39 && Math.abs(d) <= 1);
            boolean corner = (Math.abs(d) == 7 && (w == 26 || w == 39));
            if (edge) {
                for (int y = 0; y <= 9; y++) {
                    if (door && y < 4) continue;
                    boolean win = !corner && y >= 1 && y <= 8 && (y % 4 != 0);
                    n += put(level, p.above(y), win ? glass : (corner ? metal : brick));
                }
            }
            // Vaulted skylight dome roof (y=10 on edges, y=11 on center)
            int roofY = (Math.abs(d) <= 5 && w >= 28 && w <= 37) ? 11 : 10;
            n += put(level, p.above(roofY), (Math.abs(d) <= 4 && w >= 29 && w <= 36) ? glass : brick);
            if (edge && !door && (Math.abs(d) == 7 && w == 33)) {
                n += put(level, p.above(9), lamp);
            }
            return n;
        }

        // 2. Power Center & Substation (d in [11, 29], w in [8, 22], glazed h=9)
        if (isInside(d, w, 11, 29, 8, 22)) {
            n += genericIndustrialHall(level, p, d, w, 11, 29, 8, 22, 9,
                    (d == 11 && w >= 14 && w <= 16) || (w == 22 && d >= 18 && d <= 20),
                    brick, glass, lamp, metal);
            return n;
        }

        // 3. Ore Processing Hall (d in [-27, -11], w in [26, 39], glazed h=7)
        if (isInside(d, w, -27, -11, 26, 39)) {
            n += genericIndustrialHall(level, p, d, w, -27, -11, 26, 39, 7,
                    (w == 26 && d >= -20 && d <= -18),
                    brick, glass, lamp, metal);
            return n;
        }

        // 4. Chemical Plant Hall (d in [11, 27], w in [26, 39], glazed h=7)
        if (isInside(d, w, 11, 27, 26, 39)) {
            n += genericIndustrialHall(level, p, d, w, 11, 27, 26, 39, 7,
                    (w == 26 && d >= 18 && d <= 20),
                    brick, glass, lamp, metal);
            return n;
        }

        // 5. Electronics Cleanroom & Armory (d in [-7, 7], w in [43, 55], glazed h=7)
        if (isInside(d, w, -7, 7, 43, 55)) {
            n += genericIndustrialHall(level, p, d, w, -7, 7, 43, 55, 7,
                    (w == 43 && Math.abs(d) <= 1),
                    brick, glass, lamp, metal);
            return n;
        }

        // 6. Trade Arcade (d in [-27, -11], w in [9, 21], open-front glazed market h=6)
        if (isInside(d, w, -27, -11, 9, 21)) {
            n += genericIndustrialHall(level, p, d, w, -27, -11, 9, 21, 6,
                    (w == 21 && d >= -21 && d <= -17) || (d == -11 && w >= 14 && w <= 16),
                    brick, glass, lamp, metal);
            return n;
        }

        // 7. Tall ATC Control Tower (d in [-33, -29], w in [9, 17], h=13)
        if (isInside(d, w, -33, -29, 9, 17)) {
            boolean edge = isBorder(d, w, -33, -29, 9, 17);
            boolean door = (d == -29 && w >= 12 && w <= 14);
            if (edge) {
                for (int y = 0; y <= 12; y++) {
                    if (door && y < 3) continue;
                    boolean cabGlass = y >= 9 && y <= 11 && !(Math.abs(d + 31) == 2 && (w == 9 || w == 17));
                    n += put(level, p.above(y), cabGlass ? glass : (y % 4 == 0 ? metal : brick));
                }
            }
            n += put(level, p.above(8), brick);
            n += put(level, p.above(13), metal);
            return n;
        }

        // 8. Hevea Botanical Greenhouse (d in [-27, -13], w in [43, 55], glass h=7)
        if (isInside(d, w, -27, -13, 43, 55)) {
            boolean edge = isBorder(d, w, -27, -13, 43, 55);
            boolean door = (w == 43 && d >= -21 && d <= -19);
            boolean corner = (d == -27 || d == -13) && (w == 43 || w == 55);
            if (edge) {
                for (int y = 0; y <= 6; y++) {
                    if (door && y < 3) continue;
                    n += put(level, p.above(y), (corner || y == 0 || y == 6) ? brick : glass);
                }
            }
            n += put(level, p.above(7), glass);
            return n;
        }

        // Boulevard lamps & perimeter fence
        if ((w == 23 || w == 40) && Math.floorMod(d, 10) == 0 && Math.abs(d) <= 26) {
            for (int y = 0; y <= 3; y++) n += put(level, p.above(y), metal);
            n += put(level, p.above(4), lamp);
        }
        return n;
    }

    private static int genericIndustrialHall(
            ServerLevel level, BlockPos p, int d, int w,
            int d0, int d1, int w0, int w1, int roofY, boolean isDoor,
            Block brick, Block glass, Block lamp, Block metal
    ) {
        int n = 0;
        boolean edge = isBorder(d, w, d0, d1, w0, w1);
        boolean corner = (d == d0 || d == d1) && (w == w0 || w == w1);
        if (edge) {
            for (int y = 0; y < roofY; y++) {
                if (isDoor && y < 3) continue;
                boolean win = !corner && y >= 1 && y <= roofY - 2;
                n += put(level, p.above(y), win ? glass : (corner ? metal : brick));
            }
        }
        boolean skylight = Math.abs(d - (d0 + d1) / 2) <= 2 && Math.abs(w - (w0 + w1) / 2) <= 2;
        n += put(level, p.above(roofY), skylight ? glass : brick);
        if (!edge && d == (d0 + d1) / 2 && w == (w0 + w1) / 2) {
            n += put(level, p.above(roofY - 1), lamp);
        }
        return n;
    }

    private static int buildCableGantry(ServerLevel level, BlockPos p, int d, int w, Block metal) {
        int n = 0;
        // Main overhead power spine along w == 24 at y == 5 (connecting Power Center to all halls & Bridge Terminal)
        if (w == 24 && d >= -24 && d <= 26) {
            Block cable = (d >= 0) ? SCContent2.cable(CableType.SUPERCONDUCTOR).get()
                    : SCContent2.cable(CableType.TUNGSTEN).get();
            n += put(level, p.above(5), cable);
            if (Math.floorMod(d, 8) == 0) {
                for (int y = 0; y <= 4; y++) {
                    n += put(level, p.above(y), metal);
                }
            }
        }
        // Overhead feeder branches from w == 24 into Power Center substation (d=22,24,26), Bridge Terminal (d=4), Ore Hall (d=-20), Chem Hall (d=19)
        if ((d == 22 || d == 24 || d == 26) && w >= 19 && w <= 24) {
            n += put(level, p.above(5), SCContent2.cable(CableType.SUPERCONDUCTOR).get());
        }
        if (d == 4 && w >= 24 && w <= 31) {
            n += put(level, p.above(5), SCContent2.cable(CableType.SUPERCONDUCTOR).get());
        }
        if (d == -20 && w >= 24 && w <= 31) {
            n += put(level, p.above(5), SCContent2.cable(CableType.SILVER).get());
        }
        if (d == 19 && w >= 24 && w <= 31) {
            n += put(level, p.above(5), SCContent2.cable(CableType.TUNGSTEN).get());
        }
        return n;
    }

    // -------------------------------------------------------------------------
    // Atomic Real Multiblock Installations (100% valid, formed & powered!)
    // -------------------------------------------------------------------------

    private static int installSpaceBridgeTerminal(ServerLevel level, BlockPos c, Direction.Axis axis, String name) {
        int n = 0;
        // Embassy Ring in front entrance foyer
        BlockPos ringPos = toWorld(c, axis, 0, 28, 0);
        n += put(level, ringPos, SCContent9.EMBASSY_RING.get());
        if (level.getBlockEntity(ringPos) instanceof EmbassyRingBlockEntity ring) {
            ring.setEmbassyName(name);
            ring.setChanged();
        }

        // Real formed 7x7 Space Bridge centered at (d=0, w=33, y=0)
        BlockPos bridgeCenter = toWorld(c, axis, 0, 33, 0);
        int cx = bridgeCenter.getX();
        int baseY = bridgeCenter.getY();
        int zRing = bridgeCenter.getZ();

        // Ensure chunks around the 9x5 bridge footprint are loaded
        ensureBoxLoaded(level, cx - 5, zRing - 3, cx + 5, zRing + 3);

        // Clear portal air interior first
        for (int u = -4; u <= 4; u++) {
            for (int v = 0; v <= 8; v++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(new BlockPos(cx + u, baseY + v, zRing + dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }

        placeFacing(level, new BlockPos(cx, baseY, zRing), SCContent8.BRIDGE_CONTROLLER.get(), Direction.NORTH);
        level.setBlock(new BlockPos(cx - 3, baseY, zRing), SCContent8.BRIDGE_CAPACITOR.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx - 2, baseY, zRing), SCContent8.BRIDGE_NAV_COMPUTER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx - 1, baseY, zRing), SCContent8.BRIDGE_ENERGY_PORT.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 1, baseY, zRing), SCContent8.BRIDGE_GAS_PORT.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 2, baseY, zRing), SCContent8.BRIDGE_MASS_COMPENSATOR.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 3, baseY, zRing), SCContent8.BRIDGE_RING_COOLER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx, baseY, zRing + 1), SCContent8.BRIDGE_PORTAL_SHIELD.get().defaultBlockState(), 3);

        for (int u = -3; u <= 3; u++) {
            for (int v = 1; v <= 7; v++) {
                if (Math.abs(u) == 3 || v == 1 || v == 7) {
                    level.setBlock(new BlockPos(cx + u, baseY + v, zRing),
                            SCContent5.GRAVITY_COIL.get().defaultBlockState(), 3);
                    n++;
                }
            }
        }
        level.setBlock(new BlockPos(cx - 4, baseY, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 4, baseY, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx - 4, baseY + 8, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 4, baseY + 8, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), 3);

        level.setBlock(new BlockPos(cx - 3, baseY, zRing - 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 3, baseY, zRing - 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx - 3, baseY, zRing + 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 3, baseY, zRing + 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), 3);

        if (level.getBlockEntity(bridgeCenter) instanceof BridgeControllerBlockEntity ctl) {
            ctl.prepareEmbassyBridge(level);
        }

        // Spawn Ambassador (ELDER) & Dispatcher inside Terminal foyer
        spawnTunerIfAbsent(level, toWorld(c, axis, -3, 28, 0), NpcProfessionKind.ELDER, true);
        spawnTunerIfAbsent(level, toWorld(c, axis, 3, 28, 0), NpcProfessionKind.DISPATCHER, false);
        return n + 18;
    }

    private static int installPowerCenter(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        // 1. Full-Modification Singular Reactor SV (7x5x7) centered at (d=16, w=15, y=2) -> spans d[13..19], w[12..18], y[0..4]
        BlockPos singCenter = toWorld(c, axis, 16, 15, 2);
        ensureBoxLoaded(level, singCenter.getX() - 4, singCenter.getZ() - 4, singCenter.getX() + 4, singCenter.getZ() + 4);
        Block lead = SCContent1.LEAD_BLOCK.get();
        Block leadGlass = SCContent1.LEAD_GLASS.get();
        Block gravCoil = SCContent5.GRAVITY_COIL.get();
        for (int y = -2; y <= 2; y++) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    BlockPos p = singCenter.offset(x, y, z);
                    int cheb = Math.max(Math.abs(x), Math.abs(z));
                    if (Math.abs(y) == 2 || cheb == 3) {
                        boolean panoramaWindow = Math.abs(y) <= 1 && cheb == 3
                                && ((Math.abs(z) == 3 && Math.abs(x) <= 1) || (Math.abs(x) == 3 && Math.abs(z) <= 1));
                        level.setBlock(p, (panoramaWindow ? leadGlass : lead).defaultBlockState(), 3);
                    } else if (Math.abs(y) == 1 && cheb == 1) {
                        level.setBlock(p, gravCoil.defaultBlockState(), 3);
                    } else {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    }
                    n++;
                }
            }
        }
        // Full modification wall ports: Capsule Port, Data Port, SV Energy Storage, 4 Singular Tanks (He, D, Ar, Singular Matter)
        level.setBlock(singCenter.offset(-2, -1, -3), SCContent5.CAPSULE_PORT.get().defaultBlockState(), 3);
        level.setBlock(singCenter.offset(2, -1, -3), SCContent5.DATA_PORT.get().defaultBlockState(), 3);
        BlockPos svStorePos = singCenter.offset(-3, -1, -2);
        placeFacing(level, svStorePos, SCContent2.ENERGY_STORAGES.get(Tier.SV).get(), Direction.NORTH);
        if (level.getBlockEntity(svStorePos) instanceof BlockEntityEnergyStorageSC stStore) {
            stStore.setEnergyStoredDirect(stStore.getMaxEnergyStored());
            stStore.setPowerOn(true);
        }
        Block singTank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SINGULAR).get();
        BlockPos[] tankPositions = {
                singCenter.offset(-3, -1, 2),
                singCenter.offset(3, -1, -2),
                singCenter.offset(3, -1, 2),
                singCenter.offset(2, -1, 3)
        };
        SCFluidId[] tankFluids = {
                SCFluidId.LIQUID_HELIUM,
                SCFluidId.DEUTERIUM,
                SCFluidId.ARGON,
                SCFluidId.SINGULAR_MATTER
        };
        for (int i = 0; i < tankPositions.length; i++) {
            level.setBlock(tankPositions[i], singTank.defaultBlockState(), 3);
            if (level.getBlockEntity(tankPositions[i]) instanceof BlockEntityTankSC tbe) {
                int cap = tbe.getTank().getCapacity();
                tbe.getTank().fill(new FluidStack(SCFluids.source(tankFluids[i]).get(), (int) (cap * 0.75D)), FluidAction.EXECUTE);
                tbe.setChanged();
            }
        }
        placeFacing(level, singCenter, SCContent4.generatorBlock(GeneratorType.SINGULAR_REACTOR).get(), Direction.NORTH);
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

        // 2. Real Energy Bank 3x3x3 centered at (d=24, w=13, y=0..2), pre-charged at 75%!
        BlockPos bankCenter = toWorld(c, axis, 24, 13, 0);
        int minX = bankCenter.getX() - 1;
        int minZ = bankCenter.getZ() - 1;
        int baseY = bankCenter.getY();
        ensureBoxLoaded(level, minX - 1, minZ - 1, minX + 3, minZ + 3);
        BlockPos ctrlPos = new BlockPos(minX + 1, baseY + 1, minZ);
        BlockPos inPos = new BlockPos(minX, baseY + 1, minZ + 1);
        BlockPos outPos = new BlockPos(minX + 2, baseY + 1, minZ + 1);
        Block port = SCContent2.ENERGY_BANK_PORTS.get(Tier.SV).get();
        for (int dx = 0; dx < 3; dx++) {
            for (int dy = 0; dy < 3; dy++) {
                for (int dz = 0; dz < 3; dz++) {
                    BlockPos bp = new BlockPos(minX + dx, baseY + dy, minZ + dz);
                    int b = (dx == 0 || dx == 2 ? 1 : 0) + (dy == 0 || dy == 2 ? 1 : 0) + (dz == 0 || dz == 2 ? 1 : 0);
                    if (b >= 2) level.setBlock(bp, SCContent2.ENERGY_BANK_CASING.get().defaultBlockState(), 3);
                    else if (b == 0) level.setBlock(bp, SCContent2.ENERGY_BANK_CELL16.get().defaultBlockState(), 3);
                    else if (bp.equals(ctrlPos)) level.setBlock(bp, SCContent2.ENERGY_BANK_CONTROLLER.get().defaultBlockState()
                            .setValue(BlockEnergyBankControllerSC.HORIZONTAL_FACING, Direction.NORTH), 3);
                    else if (bp.equals(inPos)) level.setBlock(bp, port.defaultBlockState().setValue(BlockEnergyBankPortSC.OUT, false), 3);
                    else if (bp.equals(outPos)) level.setBlock(bp, port.defaultBlockState().setValue(BlockEnergyBankPortSC.OUT, true), 3);
                    else level.setBlock(bp, SCContent2.ENERGY_BANK_GLASS.get().defaultBlockState(), 3);
                    n++;
                }
            }
        }
        if (level.getBlockEntity(ctrlPos) instanceof BlockEntityEnergyBankControllerSC bankCtl) {
            bankCtl.scan(level);
            if (bankCtl.isFormed()) {
                bankCtl.setEnergyDirect(Math.round(bankCtl.getCapacity() * 0.75D));
            }
        }

        // 3. Sealed underground Creative Generator powering the Embassy substation cleanly
        BlockPos genPos = bankCenter.below(2);
        level.setBlock(genPos, SCContent4.generatorBlock(GeneratorType.CREATIVE).get().defaultBlockState(), 3);
        if (level.getBlockEntity(genPos) instanceof BlockEntityGeneratorSC cg) {
            cg.setCreativeTier(Tier.SV);
            cg.setEnergyStoredDirect(cg.getMaxEnergyStored());
            cg.setPowerOn(true);
        }

        // 4. Cascading Transformer Substation Row (EV->HV, HV->MV, MV->LV, all commissioned & ON!)
        Tier[] trTiers = {Tier.HV, Tier.MV, Tier.LV};
        int[] trD = {22, 24, 26};
        for (int i = 0; i < trTiers.length; i++) {
            BlockPos tp = toWorld(c, axis, trD[i], 19, 0);
            level.setBlock(tp, SCContent2.TRANSFORMERS.get(trTiers[i]).get().defaultBlockState()
                    .setValue(BlockTransformerSC.FACING, Direction.NORTH)
                    .setValue(BlockTransformerSC.STEP_UP, false), 3);
            if (level.getBlockEntity(tp) instanceof BlockEntityTransformerSC tr) {
                tr.setPowerOn(true);
            }
            // Vertical riser cable up to the overhead gantry at y=5
            for (int y = 1; y <= 5; y++) {
                level.setBlock(tp.above(y), SCContent2.cable(CableType.SUPERCONDUCTOR).get().defaultBlockState(), 3);
            }
            n++;
        }

        // 5. Exterior HV Charge Pad right on the Power Center front porch (Trust 10+)
        BlockPos padPos = toWorld(c, axis, 10, 15, 0);
        level.setBlock(padPos, SCContent2.CHARGE_PADS.get(Tier.HV).get().defaultBlockState(), 3);
        if (level.getBlockEntity(padPos) instanceof BlockEntityEnergyStorageSC pad) {
            pad.setEnergyStoredDirect(pad.getMaxEnergyStored());
            pad.setPowerOn(true);
        }
        EnergyNetSC.instance().invalidate(level);
        return n + 4;
    }

    private static int installOreHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyFactory(level, toWorld(c, axis, -20, 33, 0), PlantKind.ORES);
        // Standalone LV/MV Workshop machines along front of Ore Hall (Trust 10+)
        Block[] workshop = {
                SCContent0.CRUSHER.get(),
                SCContent4.machineBlock(MachineType.ELECTRIC_FURNACE).get(),
                SCContent4.machineBlock(MachineType.ORE_WASHER).get(),
                SCContent4.machineBlock(MachineType.CENTRIFUGE).get()
        };
        for (int i = 0; i < workshop.length; i++) {
            BlockPos mp = toWorld(c, axis, -15 + i, 29, 0);
            placeFacing(level, mp, workshop[i], Direction.NORTH);
            if (level.getBlockEntity(mp) instanceof com.sc.blockentity.BlockEntityEnergyBase eb) {
                eb.setEnergyStoredDirect(eb.getMaxEnergyStored());
                eb.setPowerOn(true);
            }
            level.setBlock(mp.below(2), SCContent4.generatorBlock(GeneratorType.CREATIVE).get().defaultBlockState(), 3);
            if (level.getBlockEntity(mp.below(2)) instanceof BlockEntityGeneratorSC g) {
                g.setCreativeTier(Tier.LV);
                g.setPowerOn(true);
            }
            n++;
        }
        return n;
    }

    private static int installChemHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyFactory(level, toWorld(c, axis, 19, 33, 0), PlantKind.CHEMISTRY);
        Block tank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get();
        n += put(level, toWorld(c, axis, 14, 30, 0), tank);
        n += put(level, toWorld(c, axis, 14, 35, 0), tank);
        return n;
    }

    private static int installElectronicsHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyFactory(level, toWorld(c, axis, 0, 49, 0), PlantKind.ELECTRONICS);

        // Armor Station (Trust 10+) & Singular Station (Trust 50+)
        BlockPos armorPos = toWorld(c, axis, -5, 46, 0);
        placeFacing(level, armorPos, SCContent7.ARMOR_STATION.get(), Direction.NORTH);
        if (level.getBlockEntity(armorPos) instanceof ArmorStationBlockEntity aBe) {
            aBe.setEnergyStoredDirect(aBe.getMaxEnergyStored());
            aBe.setPowerOn(true);
        }

        BlockPos singPos = toWorld(c, axis, 5, 46, 0);
        placeFacing(level, singPos, SCContent7.SINGULAR_STATION.get(), Direction.NORTH);
        if (level.getBlockEntity(singPos) instanceof SingularStationBlockEntity sBe) {
            sBe.setEnergyStoredDirect(sBe.getMaxEnergyStored());
            sBe.setPowerOn(true);
        }
        return n + 2;
    }

    private static int buildEmbassyFactory(ServerLevel level, BlockPos center, PlantKind kind) {
        int side = 5;
        int height = 3;
        int minX = center.getX() - 2;
        int minZ = center.getZ() - 2;
        int baseY = center.getY();
        ensureBoxLoaded(level, minX - 1, minZ - 1, minX + side, minZ + side);

        MachineType[] interior = ShowcaseWorldBuilderSC.optimalFactoryInterior(kind, height);
        int placed = 0;

        for (int dx = 0; dx < side; dx++) {
            for (int dy = 0; dy < height; dy++) {
                for (int dz = 0; dz < side; dz++) {
                    BlockPos p = new BlockPos(minX + dx, baseY + dy, minZ + dz);
                    boolean shell = dx == 0 || dx == side - 1 || dy == 0 || dy == height - 1 || dz == 0 || dz == side - 1;
                    if (!shell) continue;
                    PlantPartKind part = PlantPartKind.CASING;
                    if (dy == 1 && dz == 0 && dx == 2) part = PlantPartKind.CONTROLLER;
                    else if (dy == 1 && dz == 0 && dx == 1) part = PlantPartKind.ITEM_HATCH;
                    else if (dy == 1 && dz == 0 && dx == 3) part = PlantPartKind.FLUID_HATCH;
                    else if (dy == 2 && dz == 0 && dx == 2) part = PlantPartKind.VENT;
                    else if (dy == 1 && dz == side - 1 && dx >= 1 && dx <= 3) part = PlantPartKind.SOCKET;
                    else if (dy == 2 && dx >= 1 && dx <= 3 && dz >= 1 && dz <= 3 && kind.hasRadiator()) part = PlantPartKind.RADIATOR;

                    BlockState st = SCContent6.plantBlock(kind, part).get().defaultBlockState();
                    if (st.hasProperty(BlockFactoryPartSC.FACING)) {
                        Direction face = dz == 0 ? Direction.NORTH
                                : dz == side - 1 ? Direction.SOUTH
                                : dx == 0 ? Direction.WEST : Direction.EAST;
                        st = st.setValue(BlockFactoryPartSC.FACING, face);
                    }
                    level.setBlock(p, st, 3);
                    placed++;
                }
            }
        }

        // Fill 3x3 interior machines
        for (int i = 0; i < 9 && i < interior.length; i++) {
            int ix = 1 + (i % 3);
            int iz = 1 + (i / 3);
            Block mb = interior[i] == MachineType.CRUSHER
                    ? SCContent0.CRUSHER.get()
                    : SCContent4.machineBlock(interior[i]).get();
            placeFacing(level, new BlockPos(minX + ix, baseY + 1, minZ + iz), mb, Direction.NORTH);
            placed++;
        }

        // Hidden dedicated Creative power feed tucked cleanly below the back energy socket
        BlockPos sockPower = new BlockPos(minX + 2, baseY + 1, minZ + side);
        level.setBlock(sockPower, SCContent2.cable(CableType.SUPERCONDUCTOR).get().defaultBlockState(), 3);
        BlockPos hiddenGen = new BlockPos(minX + 2, baseY - 2, minZ + side);
        level.setBlock(new BlockPos(minX + 2, baseY, minZ + side), SCContent2.cable(CableType.SUPERCONDUCTOR).get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(minX + 2, baseY - 1, minZ + side), SCContent2.cable(CableType.SUPERCONDUCTOR).get().defaultBlockState(), 3);
        level.setBlock(hiddenGen, SCContent4.generatorBlock(GeneratorType.CREATIVE).get().defaultBlockState(), 3);
        if (level.getBlockEntity(hiddenGen) instanceof BlockEntityGeneratorSC g) {
            g.setCreativeTier(kind.baseTier());
            g.setEnergyStoredDirect(g.getMaxEnergyStored());
            g.setPowerOn(true);
        }

        BlockPos ctrlPos = new BlockPos(minX + 2, baseY + 1, minZ);
        if (level.getBlockEntity(ctrlPos) instanceof BlockEntityFactoryControllerSC ctl) {
            ctl.scanStructure(level);
            ctl.setPowerOn(true);
            BlockEntityFactoryControllerSC.serverTick(level, ctrlPos, ctl.getBlockState(), ctl);
        }
        return placed;
    }

    private static int installTradeArcade(ServerLevel level, BlockPos c, Direction.Axis axis) {
        NpcProfessionKind[] merchants = {
                NpcProfessionKind.QUARTERMASTER,
                NpcProfessionKind.TECHNOLOGIST,
                NpcProfessionKind.METALLURGIST,
                NpcProfessionKind.GAS_TECH,
                NpcProfessionKind.ARMOURER,
                NpcProfessionKind.SALVAGER
        };
        int[][] offsets = {
                {-24, 13}, {-19, 13}, {-14, 13},
                {-24, 18}, {-19, 18}, {-14, 18}
        };
        int spawned = 0;
        for (int i = 0; i < merchants.length; i++) {
            if (spawnTunerIfAbsent(level, toWorld(c, axis, offsets[i][0], offsets[i][1], 0), merchants[i], false)) {
                spawned++;
            }
        }
        return spawned;
    }

    private static int installAtcTowerAndGuards(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        BlockPos corePos = toWorld(c, axis, -31, 13, 0);
        n += put(level, corePos, SCContent9.SETTLEMENT_CORE.get());
        n += put(level, corePos.above(14), SCContent9.RELAY.get());
        n += put(level, corePos.above(15), SCContent9.RELAY_MAST.get());
        n += put(level, corePos.above(16), SCContent9.RELAY_MAST.get());

        // Station 3 Armored Embassy Wardens (Sentry, Senior Warden, Captain)
        NpcProfessionKind[] ranks = {
                NpcProfessionKind.SENTRY,
                NpcProfessionKind.SENIOR_WARDEN,
                NpcProfessionKind.CAPTAIN
        };
        int[][] gOff = {{-28, 13}, {-6, 23}, {6, 23}};
        for (int i = 0; i < ranks.length; i++) {
            BlockPos gp = toWorld(c, axis, gOff[i][0], gOff[i][1], 0);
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

    private static int installHeveaGreenhouse(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        int[][] trees = {{-23, 49}, {-17, 49}};
        for (int[] t : trees) {
            BlockPos base = toWorld(c, axis, t[0], t[1], 0);
            n += put(level, base.below(), Blocks.GRASS_BLOCK);
            for (int y = 0; y <= 3; y++) {
                n += put(level, base.above(y), SCContent1.HEVEA_LOG.get());
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 3; dy <= 5; dy++) {
                        if (dy == 5 && Math.abs(dx) + Math.abs(dz) > 1) continue;
                        if (dx == 0 && dz == 0 && dy == 3) continue;
                        n += put(level, base.offset(dx, dy, dz), SCContent1.HEVEA_LEAVES.get());
                    }
                }
            }
        }
        return n;
    }

    private static boolean spawnTunerIfAbsent(ServerLevel level, BlockPos pos, NpcProfessionKind prof, boolean ambassadorName) {
        var existing = level.getEntitiesOfClass(SettlementTunerEntitySC.class, new AABB(pos).inflate(4.0));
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
        level.setBlock(pos, state, 3);
    }
}
