package com.sc.substrate;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity;
import com.sc.block.BlockCableSC;
import com.sc.block.BlockEnergyBankControllerSC;
import com.sc.block.BlockEnergyBankPortSC;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.block.BlockTankSC;
import com.sc.block.BlockTransformerSC;
import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.blockentity.BlockEntityEnergyBase;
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
import com.sc.energy.FieldMode;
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
import com.sc.machine.UpgradeType;
import com.sc.substrate.SubstrateBlocksAndItemsSC.EmbassyRingBlockEntity;
import com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC;
import com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC;
import com.sc.substrate.SubstrateEnumsSC.AirfieldBlockKind;
import com.sc.substrate.SubstrateEnumsSC.RuinBlockKind;
import com.sc.substrate.SubstrateEnumsSC.SubstrateRockKind;
import com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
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
 * Chunk-sliced fortified Silicon Age Embassy Tech-Village builder (Naukograd Si-14 + Expedition Citadel):
 * - Walled perimeter (d in [-44..44], w in [8..66]) with 4 corner Watch Towers, Main Checkpoint Gate to the
 *   301-block runway, and Rear Logistics Gate.
 * - Real active 3D Force Field Dome (BlockFieldGeneratorSC in Central Plaza, FieldMode.DOME R=54 H=30,
 *   Anti-Magic STRANGERS + Explosion Shield, visibly glowing from outside the village!).
 * - 14 distinct buildings & districts:
 *   1. Central Core & Force Field Plaza (Settlement Core, Field Generator, Embassy Ring, 4 Charge Pads)
 *   2. Glass-Domed Space Bridge Terminal (real formed 7x7 Space Bridge + Ambassador + Dispatcher)
 *   3. Power Center & 7-Stage Substation (full-mod Singular Reactor SV 7x5x7 -> SINGULAR cable ->
 *      Energy Bank 3x3x3 -> live 7-transformer cascade XV..LV -> real powered buses to every building!)
 *   4. Ore Processing Hall (formed MV Ore Plant 5x3x5 + 4 LV/MV workshop machines)
 *   5. Chemical Plant Hall (formed HV Chemistry Plant 5x3x5 + Tungsten Tanks)
 *   6. Electronics Cleanroom & Armory (formed HV Electronics Plant 5x3x5 + Armor & Singular Stations)
 *   7. Trade Arcade (6 living merchants with stalls)
 *   8. Hevea Botanical Greenhouse (3 live Hevea trees)
 *   9. Tall ATC Control Tower (Relay + Relay Mast) & Aviation Hangar (Dock Plate + Beacon)
 *   10. Two Supply Depots (storage racks & cargo bays)
 *   11. Two Living Quarters blocks + Medical/Decontamination Lab (Shower)
 * - Every cable is placed with Block.UPDATE_ALL + BlockCableSC.refreshAt() (zero disconnected floating cubes!)
 *   and carries real live EU from the Singular Reactor SV through the Energy Bank and all 7 Transformers.
 */
public final class EmbassyCampusBuilderSC {

    public static final int CAMPUS_MIN_D = -44;
    public static final int CAMPUS_MAX_D = 44;
    public static final int CAMPUS_MIN_W = 6;
    public static final int CAMPUS_MAX_W = 66;
    private static final int SKY_CLEAR = 16;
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

    /** Places a cable with full neighbor updates & visual connection refresh (zero floating cubes!). */
    private static int placeCable(ServerLevel level, BlockPos p, CableType type) {
        Block cable = SCContent2.cable(type).get();
        if (!level.getBlockState(p).is(cable)) {
            level.setBlock(p, cable.defaultBlockState(), Block.UPDATE_ALL);
        }
        BlockCableSC.refreshAt(level, p);
        return 1;
    }

    /** Lays a continuous 1-tier cable line from A to B in X -> Z -> Y order with full visual connection refresh. */
    private static int layCableLine(ServerLevel level, BlockPos from, BlockPos to, CableType type) {
        int n = 0;
        int x = from.getX(), y = from.getY(), z = from.getZ();
        n += placeCable(level, new BlockPos(x, y, z), type);
        while (x != to.getX()) {
            x += Integer.compare(to.getX(), x);
            n += placeCable(level, new BlockPos(x, y, z), type);
        }
        while (z != to.getZ()) {
            z += Integer.compare(to.getZ(), z);
            n += placeCable(level, new BlockPos(x, y, z), type);
        }
        while (y != to.getY()) {
            y += Integer.compare(to.getY(), y);
            n += placeCable(level, new BlockPos(x, y, z), type);
        }
        return n;
    }

    /** Builds one chunk's slice of the fortified Embassy Campus shell, walls, towers, roads, and buildings. */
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

        // 1. Campus deck, perimeter wall, 4 towers, roads, and 14 building shells
        for (int d = dStart; d <= dEnd; d++) {
            for (int w = wStart; w <= wEnd; w++) {
                BlockPos p = toWorld(c, axis, d, w, 0);
                for (int y = 0; y < SKY_CLEAR; y++) {
                    clearSkyAir(level, p.above(y));
                }

                // Paved floor: apron outside wall (w in 6..7), boulevards & plazas inside (w >= 8)
                Block floorBlock;
                if (w < 8) {
                    floorBlock = (w == 6 && Math.floorMod(d, 4) < 2) ? yellow : apron;
                } else {
                    boolean mainBlvd = (Math.abs(d) <= 1 && w >= 8 && w <= 66);
                    boolean cross1 = (w == 26 && d >= -42 && d <= 42);
                    boolean cross2 = (w == 42 && d >= -42 && d <= 42);
                    boolean ringRoad = (w == 10 || w == 64 || Math.abs(d) == 42);
                    if ((mainBlvd && (cross1 || cross2 || w == 34))
                            || ((cross1 || cross2) && (Math.abs(d) == 22 || Math.abs(d) == 38))) {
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

                // Solid sub-deck beneath campus (also protects underground cable ducts y = -2..-5)
                if (withFoundation) {
                    n += buildCampusFoundation(level, p, d, w);
                }

                // Fortified perimeter fence/wall + 4 corner watch towers + Checkpoint gates
                n += buildPerimeterWallAndTowers(level, p, d, w, brick, glass, lamp, metal);

                // 14 distinct buildings inside the perimeter
                if (w >= 11 && w <= 61 && d >= -41 && d <= 41) {
                    n += buildDistrictShells(level, p, d, w, brick, glass, lamp, metal);
                }
            }
        }

        // 2. Atomic anchored installations (executed once when anchor cell falls inside this chunk)
        if (inChunkRange(0, 34, dStart, dEnd, wStart, wEnd)) {
            n += installCentralPlazaAndFieldDome(level, c, axis, name);
        }
        if (inChunkRange(0, 53, dStart, dEnd, wStart, wEnd)) {
            n += installSpaceBridgeTerminal(level, c, axis);
        }
        if (inChunkRange(20, 17, dStart, dEnd, wStart, wEnd)) {
            n += installPowerCenter(level, c, axis);
        }
        if (inChunkRange(-22, 34, dStart, dEnd, wStart, wEnd)) {
            n += installOreHall(level, c, axis);
        }
        if (inChunkRange(22, 34, dStart, dEnd, wStart, wEnd)) {
            n += installChemHall(level, c, axis);
        }
        if (inChunkRange(22, 52, dStart, dEnd, wStart, wEnd)) {
            n += installElectronicsHall(level, c, axis);
        }
        if (inChunkRange(-21, 17, dStart, dEnd, wStart, wEnd)) {
            n += installTradeArcade(level, c, axis);
        }
        if (inChunkRange(-38, 14, dStart, dEnd, wStart, wEnd)) {
            n += installAtcTowerHangarAndGuards(level, c, axis);
        }
        if (inChunkRange(-22, 52, dStart, dEnd, wStart, wEnd)) {
            n += installHeveaGreenhouse(level, c, axis);
        }
        if (inChunkRange(37, 17, dStart, dEnd, wStart, wEnd)) {
            n += installMedicalLabAndDepots(level, c, axis);
        }
        if (inChunkRange(-37, 34, dStart, dEnd, wStart, wEnd)) {
            n += installLivingQuartersInteriors(level, c, axis);
        }

        return n;
    }

    /**
     * Lays & refreshes all continuous power cable buses connecting the Singular Reactor SV -> Energy Bank ->
     * 7-stage Transformer cascade -> Force Field Dome, Space Bridge, all 3 CTM Factories, Charge Pads, and Workshop!
     * Called once after full campus build (or chunk completion) so every single cable connects visually and electrically.
     */
    public static int finalizeCampusPowerAndCables(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        // Ensure entire campus core chunks are loaded before wiring buses
        BlockPos pMin = toWorld(c, axis, -34, 10, 0);
        BlockPos pMax = toWorld(c, axis, 34, 62, 0);
        ensureBoxLoaded(level,
                Math.min(pMin.getX(), pMax.getX()) - 2,
                Math.min(pMin.getZ(), pMax.getZ()) - 2,
                Math.max(pMin.getX(), pMax.getX()) + 2,
                Math.max(pMin.getZ(), pMax.getZ()) + 2);

        // 1. SV Bus (CableType.SINGULAR) at y = -2:
        //    From Energy Bank OUT tap (d=24, w=19, y=1) -> down to y=-2 -> Central Field Generator (0, 34, 0)
        //    -> Space Bridge Energy Port (bridgeCenter.offset(-1, 0, 0))
        //    + clean unified overhead SV spine at w=26, y=6 (all SINGULAR -> 100% connected!)
        BlockPos bankOutTap = toWorld(c, axis, 24, 19, 1);
        BlockPos svSpineStart = toWorld(c, axis, 24, 26, -2);
        BlockPos fieldPos = toWorld(c, axis, 0, 34, 0);
        BlockPos bridgeCenter = toWorld(c, axis, 0, 53, 0);
        BlockPos bridgeEnergyPort = bridgeCenter.offset(-1, 0, 0);

        n += layCableLine(level, bankOutTap, toWorld(c, axis, 24, 19, -2), CableType.SINGULAR);
        n += layCableLine(level, toWorld(c, axis, 24, 19, -2), svSpineStart, CableType.SINGULAR);
        n += layCableLine(level, svSpineStart, toWorld(c, axis, 0, 26, -2), CableType.SINGULAR);
        n += layCableLine(level, toWorld(c, axis, 0, 26, -2), fieldPos.below(2), CableType.SINGULAR);
        n += placeCable(level, fieldPos.below(), CableType.SINGULAR);
        n += layCableLine(level, fieldPos.below(2), new BlockPos(bridgeEnergyPort.getX(), c.getY() - 2, bridgeEnergyPort.getZ()), CableType.SINGULAR);
        n += placeCable(level, bridgeEnergyPort.below(), CableType.SINGULAR);

        // Clean unified overhead SV gantry along w == 26 at y == 6 (rises at w=19 safely clear of w=22 transformers!)
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        n += layCableLine(level, toWorld(c, axis, 24, 19, 1), toWorld(c, axis, 24, 19, 6), CableType.SINGULAR);
        n += layCableLine(level, toWorld(c, axis, 24, 19, 6), toWorld(c, axis, 24, 26, 6), CableType.SINGULAR);
        n += layCableLine(level, toWorld(c, axis, -24, 26, 6), toWorld(c, axis, 24, 26, 6), CableType.SINGULAR);
        for (int d = -24; d <= 24; d += 8) {
            if (d == 24) continue;
            BlockPos col = toWorld(c, axis, d, 26, 0);
            for (int y = 0; y <= 5; y++) {
                put(level, col.above(y), metal);
            }
        }

        // 2. HV Bus (CableType.TUNGSTEN) at y = -3:
        //    From HV transformer output (d=19, w=22, y=0) -> Chemistry Plant HV socket, Electronics Plant HV socket,
        //    Singular Station, and 2 HV Charge Pads on Central Plaza!
        BlockPos hvTap = toWorld(c, axis, 19, 22, 0);
        BlockPos hvTrunk = toWorld(c, axis, 19, 22, -3);
        n += layCableLine(level, hvTap, hvTrunk, CableType.TUNGSTEN);

        BlockPos chemSocket = toWorld(c, axis, 22, 34, 0).offset(0, 1, 3);
        BlockPos elecSocket = toWorld(c, axis, 22, 52, 0).offset(0, 1, 3);
        BlockPos singStation = toWorld(c, axis, 27, 48, 0);
        BlockPos hvPad1 = toWorld(c, axis, 6, 30, 0);
        BlockPos hvPad2 = toWorld(c, axis, -6, 30, 0);

        n += connectUndergroundBranch(level, hvTrunk, chemSocket, c.getY() - 3, CableType.TUNGSTEN);
        n += connectUndergroundBranch(level, hvTrunk, elecSocket, c.getY() - 3, CableType.TUNGSTEN);
        n += connectUndergroundBranch(level, hvTrunk, singStation.below(), c.getY() - 3, CableType.TUNGSTEN);
        n += connectUndergroundBranch(level, hvTrunk, hvPad1.below(), c.getY() - 3, CableType.TUNGSTEN);
        n += connectUndergroundBranch(level, hvTrunk, hvPad2.below(), c.getY() - 3, CableType.TUNGSTEN);

        // 3. MV Bus (CableType.SILVER) at y = -4, offset to w = 23 so vertical drop never crosses HV bus at w = 22!
        //    From MV transformer output (d=17, w=22, y=0) -> (17, 23, 0) -> (17, 23, -4) -> Ore Plant MV, Armor Station, 2 MV Pads!
        BlockPos mvTap = toWorld(c, axis, 17, 22, 0);
        BlockPos mvDropTop = toWorld(c, axis, 17, 23, 0);
        BlockPos mvTrunk = toWorld(c, axis, 17, 23, -4);
        n += layCableLine(level, mvTap, mvDropTop, CableType.SILVER);
        n += layCableLine(level, mvDropTop, mvTrunk, CableType.SILVER);

        BlockPos oreSocket = toWorld(c, axis, -22, 34, 0).offset(0, 1, 3);
        BlockPos armorStation = toWorld(c, axis, 17, 48, 0);
        BlockPos mvPad1 = toWorld(c, axis, 6, 38, 0);
        BlockPos mvPad2 = toWorld(c, axis, -6, 38, 0);

        n += connectUndergroundBranch(level, mvTrunk, oreSocket, c.getY() - 4, CableType.SILVER);
        n += connectUndergroundBranch(level, mvTrunk, armorStation.below(), c.getY() - 4, CableType.SILVER);
        n += connectUndergroundBranch(level, mvTrunk, mvPad1.below(), c.getY() - 4, CableType.SILVER);
        n += connectUndergroundBranch(level, mvTrunk, mvPad2.below(), c.getY() - 4, CableType.SILVER);

        // 4. LV Bus (CableType.COPPER_INSULATED) at y = -5, offset to w = 24 so vertical drop never crosses HV (w=22) or MV (w=23)!
        //    From LV transformer output (d=15, w=22, y=0) -> (15, 24, 0) -> (15, 24, -5) -> 4 LV/MV workshop machines!
        BlockPos lvTap = toWorld(c, axis, 15, 22, 0);
        BlockPos lvDropTop = toWorld(c, axis, 15, 24, 0);
        BlockPos lvTrunk = toWorld(c, axis, 15, 24, -5);
        n += layCableLine(level, lvTap, lvDropTop, CableType.COPPER_INSULATED);
        n += layCableLine(level, lvDropTop, lvTrunk, CableType.COPPER_INSULATED);
        for (int i = 0; i < 4; i++) {
            BlockPos mp = toWorld(c, axis, -18 + i, 30, 0);
            n += connectUndergroundBranch(level, lvTrunk, mp.below(), c.getY() - 5, CableType.COPPER_INSULATED);
        }

        // Re-validate Space Bridge once all surrounding chunks are guaranteed loaded
        if (level.getBlockEntity(bridgeCenter) instanceof BridgeControllerBlockEntity bridgeCtl) {
            bridgeCtl.prepareEmbassyBridge(level);
        }

        // 5. Refresh visual connections of EVERY cable in the Power Center & invalidate EnergyNetSC
        //    then run a few live ticks so Singular Reactor -> Energy Bank -> all 7 Transformers -> Field Dome are LIVE!
        EnergyNetSC.instance().invalidate(level);
        BlockPos singCenter = toWorld(c, axis, 16, 17, 2);
        BlockPos svStorePos = toWorld(c, axis, 19, 17, 1);
        BlockPos bankCtrl = toWorld(c, axis, 24, 16, 1);

        if (level.getBlockEntity(bankCtrl) instanceof BlockEntityEnergyBankControllerSC bank) {
            bank.scan(level);
        }

        for (int t = 0; t < 4; t++) {
            if (level.getBlockEntity(singCenter) instanceof BlockEntityGeneratorSC sing) {
                MultiblockReactorsSC.tickSingular(level, sing);
            }
            if (level.getBlockEntity(svStorePos) instanceof BlockEntityEnergyStorageSC st) {
                BlockEntityEnergyStorageSC.serverTick(level, svStorePos, st.getBlockState(), st);
            }
            if (level.getBlockEntity(bankCtrl) instanceof BlockEntityEnergyBankControllerSC bank) {
                BlockEntityEnergyBankControllerSC.serverTick(level, bankCtrl, bank.getBlockState(), bank);
            }
            for (int d : new int[]{28, 26, 24, 22, 20, 18, 16}) {
                BlockPos tp = toWorld(c, axis, d, 22, 0);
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

    private static int connectUndergroundBranch(
            ServerLevel level, BlockPos trunkPoint, BlockPos targetCablePos, int busY, CableType type
    ) {
        BlockPos dropBottom = new BlockPos(targetCablePos.getX(), busY, targetCablePos.getZ());
        int n = layCableLine(level, trunkPoint, dropBottom, type);
        n += layCableLine(level, dropBottom, targetCablePos, type);
        return n;
    }

    private static boolean inChunkRange(int ad, int aw, int dStart, int dEnd, int wStart, int wEnd) {
        return ad >= dStart && ad <= dEnd && aw >= wStart && aw <= wEnd;
    }

    private static int buildCampusFoundation(ServerLevel level, BlockPos p, int d, int w) {
        int n = 0;
        // Solid earth/stone sub-deck down to y=-6 so underground cable ducts (y=-2..-5) sit cleanly inside stone
        for (int depth = 2; depth <= 6; depth++) {
            BlockPos sub = p.below(depth);
            if (isSoftOrVoid(level, sub)) {
                n += put(level, sub, Blocks.STONE_BRICKS);
            }
        }
        // Structural pilings only if still above open void/water below y=-6
        if (Math.floorMod(d, 8) == 0 && Math.floorMod(w, 8) == 0) {
            int minY = Math.max(level.getMinBuildHeight() + 2, p.getY() - 24);
            for (int y = p.getY() - 7; y >= minY; y--) {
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
    // Fortified Perimeter Wall, 4 Corner Watch Towers & Checkpoint Gates
    // -------------------------------------------------------------------------

    private static int buildPerimeterWallAndTowers(
            ServerLevel level, BlockPos p, int d, int w,
            Block brick, Block glass, Block lamp, Block metal
    ) {
        int n = 0;
        // 4 Corner Watch Towers (5x5, h=11)
        boolean inNW = isInside(d, w, -44, -40, 8, 12);
        boolean inNE = isInside(d, w, 40, 44, 8, 12);
        boolean inSW = isInside(d, w, -44, -40, 62, 66);
        boolean inSE = isInside(d, w, 40, 44, 62, 66);
        if (inNW || inNE || inSW || inSE) {
            int td0 = (inNW || inSW) ? -44 : 40;
            int tw0 = (inNW || inNE) ? 8 : 62;
            boolean edge = isBorder(d, w, td0, td0 + 4, tw0, tw0 + 4);
            boolean corner = (d == td0 || d == td0 + 4) && (w == tw0 || w == tw0 + 4);
            if (edge) {
                for (int y = 0; y <= 10; y++) {
                    boolean door = (y < 3) && ((d == td0 + 2 && (w == tw0 || w == tw0 + 4))
                            || (w == tw0 + 2 && (d == td0 || d == td0 + 4)))
                            && !(d == -44 || d == 44 || w == 8 || w == 66);
                    if (door) continue;
                    boolean cabGlass = !corner && y >= 7 && y <= 9;
                    n += put(level, p.above(y), cabGlass ? glass : (corner || y == 6 || y == 10 ? metal : brick));
                }
            }
            n += put(level, p.above(6), brick);
            n += put(level, p.above(11), metal);
            if (corner) n += put(level, p.above(12), lamp);
            return n;
        }

        // Main Perimeter Fence/Wall along d == +-44 or w == 8 or w == 66
        if (w >= 8 && w <= 66 && isBorder(d, w, -44, 44, 8, 66)) {
            boolean frontGate = (w == 8 && Math.abs(d) <= 4);
            boolean rearGate = (w == 66 && Math.abs(d) <= 3);
            if (frontGate) {
                boolean pillar = Math.abs(d) == 4;
                for (int y = 0; y <= 6; y++) {
                    if (!pillar && y <= 4) continue;
                    n += put(level, p.above(y), (pillar && y == 6) ? lamp : metal);
                }
                return n;
            }
            if (rearGate) {
                boolean pillar = Math.abs(d) == 3;
                for (int y = 0; y <= 5; y++) {
                    if (!pillar && y <= 3) continue;
                    n += put(level, p.above(y), (pillar && y == 5) ? lamp : metal);
                }
                return n;
            }
            boolean post = (Math.floorMod(d, 6) == 0 && (w == 8 || w == 66))
                    || (Math.floorMod(w, 6) == 0 && (d == -44 || d == 44));
            n += put(level, p.above(0), brick);
            n += put(level, p.above(1), post ? metal : brick);
            n += put(level, p.above(2), post ? metal : glass);
            n += put(level, p.above(3), post ? metal : glass);
            n += put(level, p.above(4), post ? lamp : metal);
            return n;
        }
        return n;
    }

    // -------------------------------------------------------------------------
    // 14 Distinct Buildings & Districts inside the Fortified Perimeter
    // -------------------------------------------------------------------------

    private static int buildDistrictShells(
            ServerLevel level, BlockPos p, int d, int w,
            Block brick, Block glass, Block lamp, Block metal
    ) {
        int n = 0;

        // 1. Central Core & Force Field Glass Pavilion (open-sided architectural canopy in d[-3..3], w[31..37])
        if (isInside(d, w, -3, 3, 31, 37)) {
            boolean corner = Math.abs(d) == 3 && (w == 31 || w == 37);
            if (corner) {
                for (int y = 0; y <= 5; y++) n += put(level, p.above(y), metal);
                n += put(level, p.above(6), lamp);
            }
            n += put(level, p.above(6), (Math.abs(d) <= 2 && w >= 32 && w <= 36) ? glass : metal);
            return n;
        }

        // 2. Grand Vaulted Space Bridge Terminal (d in [-8, 8], w in [45, 61], vaulted dome h=11..12)
        if (isInside(d, w, -8, 8, 45, 61)) {
            boolean edge = isBorder(d, w, -8, 8, 45, 61);
            boolean door = (w == 45 && Math.abs(d) <= 2) || (w == 61 && Math.abs(d) <= 2);
            boolean corner = Math.abs(d) == 8 && (w == 45 || w == 61);
            if (edge) {
                for (int y = 0; y <= 9; y++) {
                    if (door && y < 4) continue;
                    boolean win = !corner && y >= 1 && y <= 8 && (y % 4 != 0);
                    n += put(level, p.above(y), win ? glass : (corner ? metal : brick));
                }
            }
            int roofY = (Math.abs(d) <= 6 && w >= 47 && w <= 59) ? 11 : 10;
            n += put(level, p.above(roofY), (Math.abs(d) <= 5 && w >= 48 && w <= 58) ? glass : brick);
            if (edge && !door && Math.abs(d) == 8 && w == 53) {
                n += put(level, p.above(9), lamp);
            }
            return n;
        }

        // 3. Power Center & 7-Stage Substation (d in [11, 32], w in [11, 24], panoramic hall h=9)
        if (isInside(d, w, 11, 32, 11, 24)) {
            return genericIndustrialHall(level, p, d, w, 11, 32, 11, 24, 9,
                    (d == 11 && w >= 16 && w <= 18) || (w == 24 && d >= 19 && d <= 23),
                    brick, glass, lamp, metal);
        }

        // 4. Ore Processing Hall (d in [-32, -13], w in [28, 40], h=7)
        if (isInside(d, w, -32, -13, 28, 40)) {
            return genericIndustrialHall(level, p, d, w, -32, -13, 28, 40, 7,
                    (w == 28 && d >= -23 && d <= -21) || (d == -13 && w >= 33 && w <= 35),
                    brick, glass, lamp, metal);
        }

        // 5. Chemical Plant Hall (d in [13, 32], w in [28, 40], h=7)
        if (isInside(d, w, 13, 32, 28, 40)) {
            return genericIndustrialHall(level, p, d, w, 13, 32, 28, 40, 7,
                    (w == 28 && d >= 21 && d <= 23) || (d == 13 && w >= 33 && w <= 35),
                    brick, glass, lamp, metal);
        }

        // 6. Electronics Cleanroom & Armory (d in [13, 32], w in [45, 59], h=7)
        if (isInside(d, w, 13, 32, 45, 59)) {
            return genericIndustrialHall(level, p, d, w, 13, 32, 45, 59, 7,
                    (w == 45 && d >= 21 && d <= 23) || (d == 13 && w >= 51 && w <= 53),
                    brick, glass, lamp, metal);
        }

        // 7. Trade Arcade (d in [-32, -11], w in [11, 23], open-front market h=6)
        if (isInside(d, w, -32, -11, 11, 23)) {
            return genericIndustrialHall(level, p, d, w, -32, -11, 11, 23, 6,
                    (w == 23 && d >= -24 && d <= -18) || (d == -11 && w >= 16 && w <= 18),
                    brick, glass, lamp, metal);
        }

        // 8. Hevea Botanical Greenhouse (d in [-32, -13], w in [45, 59], all-glass conservatory h=7)
        if (isInside(d, w, -32, -13, 45, 59)) {
            boolean edge = isBorder(d, w, -32, -13, 45, 59);
            boolean door = (w == 45 && d >= -23 && d <= -21) || (d == -13 && w >= 51 && w <= 53);
            boolean corner = (d == -32 || d == -13) && (w == 45 || w == 59);
            if (edge) {
                for (int y = 0; y <= 6; y++) {
                    if (door && y < 3) continue;
                    n += put(level, p.above(y), (corner || y == 0 || y == 6) ? brick : glass);
                }
            }
            n += put(level, p.above(7), glass);
            return n;
        }

        // 9. Tall ATC Control Tower (d in [-41, -35], w in [11, 17], h=13)
        if (isInside(d, w, -41, -35, 11, 17)) {
            boolean edge = isBorder(d, w, -41, -35, 11, 17);
            boolean door = (d == -35 && w >= 13 && w <= 15);
            if (edge) {
                for (int y = 0; y <= 12; y++) {
                    if (door && y < 3) continue;
                    boolean cabGlass = y >= 9 && y <= 11 && !((d == -41 || d == -35) && (w == 11 || w == 17));
                    n += put(level, p.above(y), cabGlass ? glass : (y % 4 == 0 ? metal : brick));
                }
            }
            n += put(level, p.above(8), brick);
            n += put(level, p.above(13), metal);
            return n;
        }

        // 10. Aviation Hangar (d in [-41, -34], w in [19, 25], wide open front towards w=25, h=7)
        if (isInside(d, w, -41, -34, 19, 25)) {
            return genericIndustrialHall(level, p, d, w, -41, -34, 19, 25, 7,
                    (w == 25 && d >= -40 && d <= -35),
                    brick, glass, lamp, metal);
        }

        // 11. Medical / Decontamination Lab (d in [34, 41], w in [11, 23], h=6)
        if (isInside(d, w, 34, 41, 11, 23)) {
            return genericIndustrialHall(level, p, d, w, 34, 41, 11, 23, 6,
                    (w == 23 && d >= 36 && d <= 38),
                    brick, glass, lamp, metal);
        }

        // 12. Two Supply Depots (east side: d in [34, 41], w in [28, 40] and w in [45, 59], h=6)
        if (isInside(d, w, 34, 41, 28, 40)) {
            return genericIndustrialHall(level, p, d, w, 34, 41, 28, 40, 6,
                    (w == 28 && d >= 36 && d <= 38),
                    brick, glass, lamp, metal);
        }
        if (isInside(d, w, 34, 41, 45, 59)) {
            return genericIndustrialHall(level, p, d, w, 34, 41, 45, 59, 6,
                    (w == 45 && d >= 36 && d <= 38),
                    brick, glass, lamp, metal);
        }

        // 13. Two Living Quarters Blocks (west side: d in [-41, -34], w in [28, 40] and w in [45, 59], h=5)
        if (isInside(d, w, -41, -34, 28, 40)) {
            return genericIndustrialHall(level, p, d, w, -41, -34, 28, 40, 5,
                    (w == 28 && d >= -38 && d <= -36),
                    brick, glass, lamp, metal);
        }
        if (isInside(d, w, -41, -34, 45, 59)) {
            return genericIndustrialHall(level, p, d, w, -41, -34, 45, 59, 5,
                    (w == 45 && d >= -38 && d <= -36),
                    brick, glass, lamp, metal);
        }

        // Street lamps along boulevards
        if ((w == 25 || w == 41) && Math.floorMod(d, 10) == 0 && Math.abs(d) <= 40) {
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

    // -------------------------------------------------------------------------
    // Atomic Real Multiblock & Equipment Installations
    // -------------------------------------------------------------------------

    private static int installCentralPlazaAndFieldDome(ServerLevel level, BlockPos c, Direction.Axis axis, String name) {
        int n = 0;
        // 1. Real Active Force Field Generator (DOME covering the entire fortified Embassy, visible from outside!)
        BlockPos fieldPos = toWorld(c, axis, 0, 34, 0);
        placeFacing(level, fieldPos, SCContent5.FIELD_GENERATOR.get(), dirMinusW(axis));
        if (level.getBlockEntity(fieldPos) instanceof FieldGeneratorBlockEntity fg) {
            fg.setFieldMode(FieldMode.DOME);
            fg.setRange(54);
            fg.setCustomHeight(30);
            fg.setShowShell(true);
            fg.setShowBeams(true);
            fg.setExplosionShield(true);
            fg.setRadiationShield(true);
            fg.setMobRepel(true);
            fg.setProjectileDeflect(true);
            fg.setNoSpawn(true);
            fg.setNoEnder(true);
            fg.setMagicShieldMode(FieldGeneratorBlockEntity.MAGIC_STRANGERS);
            // Install Universal Transformer + 3x Energy Storage upgrades so it runs cleanly off the SV grid!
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

        // 2. Settlement Core & Embassy Ring flanking the Field Generator
        n += put(level, toWorld(c, axis, 0, 32, 0), SCContent9.SETTLEMENT_CORE.get());
        BlockPos ringPos = toWorld(c, axis, 0, 36, 0);
        n += put(level, ringPos, SCContent9.EMBASSY_RING.get());
        if (level.getBlockEntity(ringPos) instanceof EmbassyRingBlockEntity ring) {
            ring.setEmbassyName(name);
            ring.setChanged();
        }

        // 3. Four Plaza Charge Pads (2 HV + 2 MV, Trust 10+, wired to HV & MV buses from Power Center)
        Object[][] pads = {
                {6, 30, Tier.HV}, {-6, 30, Tier.HV},
                {6, 38, Tier.MV}, {-6, 38, Tier.MV}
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
        BlockPos bridgeCenter = toWorld(c, axis, 0, 53, 0);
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

        if (level.getBlockEntity(bridgeCenter) instanceof BridgeControllerBlockEntity ctl) {
            ctl.prepareEmbassyBridge(level);
        }

        // Ambassador & Dispatcher in Terminal foyer
        spawnTunerIfAbsent(level, toWorld(c, axis, -4, 48, 0), NpcProfessionKind.ELDER, true);
        spawnTunerIfAbsent(level, toWorld(c, axis, 4, 48, 0), NpcProfessionKind.DISPATCHER, false);
        return n + 18;
    }

    private static int installPowerCenter(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        // 1. Full-Modification Singular Reactor SV (7x5x7) centered at (d=16, w=17, y=2) -> spans d[13..19], w[14..20], y[0..4]
        BlockPos singCenter = toWorld(c, axis, 16, 17, 2);
        ensureBoxLoaded(level, singCenter.getX() - 4, singCenter.getZ() - 4, singCenter.getX() + 14, singCenter.getZ() + 14);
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
                        level.setBlock(p, (panoramaWindow ? leadGlass : lead).defaultBlockState(), Block.UPDATE_ALL);
                    } else if (Math.abs(y) == 1 && cheb == 1) {
                        level.setBlock(p, gravCoil.defaultBlockState(), Block.UPDATE_ALL);
                    } else {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                    n++;
                }
            }
        }

        // Full modification wall ports placed cleanly in campus-relative frame so SV output ALWAYS faces the Energy Bank!
        level.setBlock(toWorld(c, axis, 14, 14, 1), SCContent5.CAPSULE_PORT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(toWorld(c, axis, 18, 14, 1), SCContent5.DATA_PORT.get().defaultBlockState(), Block.UPDATE_ALL);

        // SV Energy Storage on the wall facing the Energy Bank (d=19, w=17, y=1), FACING = dirPlusD(axis) -> REAL SV OUTPUT!
        BlockPos svStorePos = toWorld(c, axis, 19, 17, 1);
        placeFacing(level, svStorePos, SCContent2.ENERGY_STORAGES.get(Tier.SV).get(), dirPlusD(axis));
        if (level.getBlockEntity(svStorePos) instanceof BlockEntityEnergyStorageSC stStore) {
            stStore.setEnergyStoredDirect(stStore.getMaxEnergyStored() / 2);
            stStore.setPowerOn(true);
        }

        // 4 Singular Tanks (He, D, Ar, Singular Matter) filled to 75%
        Block singTank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SINGULAR).get();
        BlockPos[] tankPositions = {
                toWorld(c, axis, 13, 19, 1),
                toWorld(c, axis, 19, 15, 1),
                toWorld(c, axis, 19, 19, 1),
                toWorld(c, axis, 18, 20, 1)
        };
        SCFluidId[] tankFluids = {
                SCFluidId.LIQUID_HELIUM,
                SCFluidId.DEUTERIUM,
                SCFluidId.ARGON,
                SCFluidId.SINGULAR_MATTER
        };
        for (int i = 0; i < tankPositions.length; i++) {
            level.setBlock(tankPositions[i], singTank.defaultBlockState(), Block.UPDATE_ALL);
            if (level.getBlockEntity(tankPositions[i]) instanceof BlockEntityTankSC tbe) {
                int cap = tbe.getTank().getCapacity();
                tbe.getTank().fill(new FluidStack(SCFluids.source(tankFluids[i]).get(), (int) (cap * 0.75D)), FluidAction.EXECUTE);
                tbe.setChanged();
            }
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

        // 2. Real Energy Bank 3x3x3 centered at (d=24, w=17, y=0..2), IN port facing Reactor, OUT port facing Substation!
        BlockPos bankCenter = toWorld(c, axis, 24, 17, 0);
        BlockPos ctrlPos = toWorld(c, axis, 24, 16, 1);
        BlockPos inPos = toWorld(c, axis, 23, 17, 1);
        BlockPos outPos = toWorld(c, axis, 24, 18, 1);
        Block port = SCContent2.ENERGY_BANK_PORTS.get(Tier.SV).get();
        for (int dd = -1; dd <= 1; dd++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dw = -1; dw <= 1; dw++) {
                    BlockPos bp = toWorld(c, axis, 24 + dd, 17 + dw, dy);
                    int b = (Math.abs(dd) == 1 ? 1 : 0) + (dy == 0 || dy == 2 ? 1 : 0) + (Math.abs(dw) == 1 ? 1 : 0);
                    if (b >= 2) level.setBlock(bp, SCContent2.ENERGY_BANK_CASING.get().defaultBlockState(), Block.UPDATE_ALL);
                    else if (b == 0) level.setBlock(bp, SCContent2.ENERGY_BANK_CELL16.get().defaultBlockState(), Block.UPDATE_ALL);
                    else if (bp.equals(ctrlPos)) level.setBlock(bp, SCContent2.ENERGY_BANK_CONTROLLER.get().defaultBlockState()
                            .setValue(BlockEnergyBankControllerSC.HORIZONTAL_FACING, dirMinusW(axis)), Block.UPDATE_ALL);
                    else if (bp.equals(inPos)) level.setBlock(bp, port.defaultBlockState().setValue(BlockEnergyBankPortSC.OUT, false), Block.UPDATE_ALL);
                    else if (bp.equals(outPos)) level.setBlock(bp, port.defaultBlockState().setValue(BlockEnergyBankPortSC.OUT, true), Block.UPDATE_ALL);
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

        // 3. Direct live SINGULAR (SV) cable from Singular Reactor SV Storage -> Energy Bank IN port!
        n += layCableLine(level, toWorld(c, axis, 20, 17, 1), toWorld(c, axis, 22, 17, 1), CableType.SINGULAR);

        // 4. Live 7-Stage Cascading Transformer Substation: SV -> XV -> QV -> IV -> EV -> HV -> MV -> LV!
        //    Placed at w=22, y=0 along d = 28, 26, 24, 22, 20, 18, 16 with matched tier cables between every stage!
        Tier[] trTiers = {Tier.XV, Tier.QV, Tier.IV, Tier.EV, Tier.HV, Tier.MV, Tier.LV};
        CableType[] outCables = {
                CableType.EXO, CableType.QUANTUM, CableType.NIOBIUM_TITANIUM,
                CableType.SUPERCONDUCTOR, CableType.TUNGSTEN, CableType.SILVER, CableType.COPPER_INSULATED
        };
        // Feed SV from Energy Bank OUT (24, 18, 1) -> (24, 21, 1) -> (28, 21, 1) -> (28, 21, 0) into XV Transformer's HIGH face!
        n += layCableLine(level, toWorld(c, axis, 24, 19, 1), toWorld(c, axis, 24, 21, 1), CableType.SINGULAR);
        n += layCableLine(level, toWorld(c, axis, 24, 21, 1), toWorld(c, axis, 28, 21, 1), CableType.SINGULAR);
        n += placeCable(level, toWorld(c, axis, 28, 21, 0), CableType.SINGULAR);

        for (int i = 0; i < trTiers.length; i++) {
            int dPos = 28 - i * 2;
            BlockPos tp = toWorld(c, axis, dPos, 22, 0);
            Direction highFace = (i == 0) ? dirMinusW(axis) : dirPlusD(axis);
            level.setBlock(tp, SCContent2.TRANSFORMERS.get(trTiers[i]).get().defaultBlockState()
                    .setValue(BlockTransformerSC.FACING, highFace)
                    .setValue(BlockTransformerSC.STEP_UP, false), Block.UPDATE_ALL);
            if (level.getBlockEntity(tp) instanceof BlockEntityTransformerSC tr) {
                tr.setAmpLimit(BlockEntityTransformerSC.AMP_MAX);
                tr.setBreakerEnabled(true);
                tr.setPowerOn(true);
            }
            // Output cable of exact stepped-down tier connecting directly into next transformer's HIGH face!
            n += placeCable(level, toWorld(c, axis, dPos - 1, 22, 0), outCables[i]);
            n++;
        }

        // Refresh connections around all placed Power Center cables
        EnergyNetSC.instance().invalidate(level);
        return n;
    }

    private static int installOreHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyFactory(level, toWorld(c, axis, -22, 34, 0), PlantKind.ORES);
        // 4 Standalone LV/MV Workshop machines (Trust 10+), powered from LV bus underneath!
        Block[] workshop = {
                SCContent0.CRUSHER.get(),
                SCContent4.machineBlock(MachineType.ELECTRIC_FURNACE).get(),
                SCContent4.machineBlock(MachineType.ORE_WASHER).get(),
                SCContent4.machineBlock(MachineType.CENTRIFUGE).get()
        };
        for (int i = 0; i < workshop.length; i++) {
            BlockPos mp = toWorld(c, axis, -18 + i, 30, 0);
            placeFacing(level, mp, workshop[i], dirMinusW(axis));
            if (level.getBlockEntity(mp) instanceof BlockEntityEnergyBase eb) {
                eb.setEnergyStoredDirect(eb.getMaxEnergyStored());
                eb.setPowerOn(true);
            }
            n++;
        }
        return n;
    }

    private static int installChemHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyFactory(level, toWorld(c, axis, 22, 34, 0), PlantKind.CHEMISTRY);
        Block tank = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get();
        n += put(level, toWorld(c, axis, 16, 31, 0), tank);
        n += put(level, toWorld(c, axis, 16, 36, 0), tank);
        return n;
    }

    private static int installElectronicsHall(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = buildEmbassyFactory(level, toWorld(c, axis, 22, 52, 0), PlantKind.ELECTRONICS);

        // Armor Station (Trust 10+, MV) & Singular Station (Trust 50+, HV)
        BlockPos armorPos = toWorld(c, axis, 17, 48, 0);
        placeFacing(level, armorPos, SCContent7.ARMOR_STATION.get(), dirMinusW(axis));
        if (level.getBlockEntity(armorPos) instanceof ArmorStationBlockEntity aBe) {
            aBe.setEnergyStoredDirect(aBe.getMaxEnergyStored());
            aBe.setPowerOn(true);
        }

        BlockPos singPos = toWorld(c, axis, 27, 48, 0);
        placeFacing(level, singPos, SCContent7.SINGULAR_STATION.get(), dirMinusW(axis));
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
                    level.setBlock(p, st, Block.UPDATE_ALL);
                    placed++;
                }
            }
        }

        for (int i = 0; i < 9 && i < interior.length; i++) {
            int ix = 1 + (i % 3);
            int iz = 1 + (i / 3);
            Block mb = interior[i] == MachineType.CRUSHER
                    ? SCContent0.CRUSHER.get()
                    : SCContent4.machineBlock(interior[i]).get();
            placeFacing(level, new BlockPos(minX + ix, baseY + 1, minZ + iz), mb, Direction.NORTH);
            placed++;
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
        int[][] offsets = {
                {-28, 14}, {-21, 14}, {-15, 14},
                {-28, 20}, {-21, 20}, {-15, 20}
        };
        for (int i = 0; i < merchants.length; i++) {
            BlockPos mp = toWorld(c, axis, offsets[i][0], offsets[i][1], 0);
            n += put(level, toWorld(c, axis, offsets[i][0], offsets[i][1] + (i < 3 ? 1 : -1), 0), metal);
            if (spawnTunerIfAbsent(level, mp, merchants[i], false)) {
                n++;
            }
        }
        return n;
    }

    private static int installAtcTowerHangarAndGuards(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        // ATC Tower Relay + Mast
        BlockPos towerCenter = toWorld(c, axis, -38, 14, 0);
        n += put(level, towerCenter.above(14), SCContent9.RELAY.get());
        n += put(level, towerCenter.above(15), SCContent9.RELAY_MAST.get());
        n += put(level, towerCenter.above(16), SCContent9.RELAY_MAST.get());

        // Aviation Hangar dock plates & beacon
        for (int d = -39; d <= -36; d++) {
            for (int w = 20; w <= 23; w++) {
                n += put(level, toWorld(c, axis, d, w, -1), SCContent9.DOCK_PLATE.get());
            }
        }
        n += put(level, toWorld(c, axis, -37, 21, 0), SCContent9.DOCK_BEACON.get());

        // Station 6 Armored Embassy Wardens (Front Gate x2, Rear Gate, Plaza, Watch Towers)
        NpcProfessionKind[] ranks = {
                NpcProfessionKind.CAPTAIN,
                NpcProfessionKind.SENIOR_WARDEN,
                NpcProfessionKind.SENIOR_WARDEN,
                NpcProfessionKind.SENTRY,
                NpcProfessionKind.SENTRY,
                NpcProfessionKind.SENTRY
        };
        int[][] gOff = {
                {-5, 9, 0}, {5, 9, 0},
                {0, 64, 0}, {-5, 34, 0},
                {5, 34, 0}, {-37, 26, 0}
        };
        for (int i = 0; i < ranks.length; i++) {
            BlockPos gp = toWorld(c, axis, gOff[i][0], gOff[i][1], gOff[i][2]);
            if (level.getEntitiesOfClass(SettlementWardenEntitySC.class, new AABB(gp).inflate(3.5)).isEmpty()) {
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
        int[][] trees = {{-28, 52}, {-22, 52}, {-16, 52}};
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

    private static int installMedicalLabAndDepots(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        // Decontamination Shower in Medical Lab
        BlockPos showerPos = toWorld(c, axis, 37, 15, 0);
        placeFacing(level, showerPos, SCContent5.SHOWER.get(), dirPlusW(axis));
        if (level.getBlockEntity(showerPos) instanceof BlockEntityEnergyBase eb) {
            eb.setEnergyStoredDirect(eb.getMaxEnergyStored());
            eb.setPowerOn(true);
        }
        n++;

        // Cargo racks & barrels inside both Supply Depots
        Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
        int[][] depotOffsets = {
                {36, 32}, {39, 32}, {36, 37}, {39, 37},
                {36, 49}, {39, 49}, {36, 55}, {39, 55}
        };
        for (int[] dp : depotOffsets) {
            BlockPos p = toWorld(c, axis, dp[0], dp[1], 0);
            n += put(level, p, metal);
            n += put(level, p.above(), Blocks.BARREL);
        }
        return n;
    }

    private static int installLivingQuartersInteriors(ServerLevel level, BlockPos c, Direction.Axis axis) {
        int n = 0;
        Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();
        int[][] rooms = {
                {-39, 32}, {-36, 32}, {-39, 37}, {-36, 37},
                {-39, 49}, {-36, 49}, {-39, 55}, {-36, 55}
        };
        for (int[] r : rooms) {
            BlockPos p = toWorld(c, axis, r[0], r[1], 0);
            n += put(level, p, Blocks.CRAFTING_TABLE);
            n += put(level, p.above(2), lamp);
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
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }
}
