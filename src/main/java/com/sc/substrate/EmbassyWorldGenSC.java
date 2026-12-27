package com.sc.substrate;

import com.sc.SiliconAgeMod;
import com.sc.init.SCContent9;
import com.sc.init.SCContent10;
import com.sc.substrate.SubstrateBlocksAndItemsSC.EmbassyRingBlockEntity;
import com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC;
import com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC;
import com.sc.substrate.SubstrateEnumsSC.AirfieldBlockKind;
import com.sc.substrate.SubstrateEnumsSC.SubstrateRockKind;
import com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Overworld Embassy & Airfield worldgen for NeoForge 1.21.1:
 * - Deterministic grid placement (64x64 chunks per cell) with locator compass & /scembassy.
 * - Terrain-adaptive floorY (clamped safely above sea level so embassies never sink under oceans
 *   or bury inside tall mountains), persisted per cell in EmbassyData.
 * - Full 9-block sky clearance above runway & apron + solid stone-brick sub-deck and pilings down
 *   to solid ground so runways never float over rivers, valleys, or water.
 * - Mod-safe placement: never overwrites foreign BlockEntities (chests, machines, waystones, etc.).
 * - Spawns an idempotent live Embassy crew (Quartermaster, Dispatcher, Ambassador, 2 Wardens).
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class EmbassyWorldGenSC {
    public static final int GRID_CHUNKS = 64;
    public static final int RUNWAY_HALF_LENGTH = 150;
    public static final int RUNWAY_HALF_WIDTH = 5;
    private static final int SKY_CLEAR_HEIGHT = 9;
    private static final String DATA_ID = "siliconage_embassies";
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private EmbassyWorldGenSC() {}

    public record EmbassySite(BlockPos center, Direction.Axis runwayAxis,
                              BoundingBox airfieldBounds, String codeName) {}

    private static long mix(long v) {
        v = (v ^ (v >>> 30)) * 0xBF58476D1CE4E5B9L;
        v = (v ^ (v >>> 27)) * 0x94D049BB133111EBL;
        return v ^ (v >>> 31);
    }

    public static EmbassySite siteForCell(long seed, int cellX, int cellZ) {
        long hash = mix(seed ^ mix(cellX * 0x9E3779B97F4A7C15L
                + cellZ * 0xC2B2AE3D27D4EB4FL));
        int cx = cellX * GRID_CHUNKS + 16 + (int) ((hash >>> 1) & 31);
        int cz = cellZ * GRID_CHUNKS + 16 + (int) ((hash >>> 6) & 31);
        Direction.Axis axis = (hash & 1) == 0 ? Direction.Axis.X : Direction.Axis.Z;
        BlockPos c = new BlockPos(cx * 16 + 8, 72, cz * 16 + 8);
        int dx = axis == Direction.Axis.X ? RUNWAY_HALF_LENGTH : 20;
        int dz = axis == Direction.Axis.Z ? RUNWAY_HALF_LENGTH : 20;
        BoundingBox box = new BoundingBox(c.getX() - dx, 64, c.getZ() - dz,
                c.getX() + dx, 96, c.getZ() + dz);
        return new EmbassySite(c, axis, box, "SI14-EMB-" + Math.abs((int) (hash % 900) + 100));
    }

    private static int cell(int coordinate) {
        return Math.floorDiv(coordinate, GRID_CHUNKS * 16);
    }

    public static EmbassySite nearestEmbassy(long seed, BlockPos from) {
        int cx = cell(from.getX()), cz = cell(from.getZ());
        EmbassySite best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                EmbassySite site = siteForCell(seed, cx + x, cz + z);
                double d = site.center().distSqr(from);
                if (d < distance) {
                    best = site;
                    distance = d;
                }
            }
        }
        return best;
    }

    /**
     * Resolves a terrain-adapted floor Y for an embassy center using a 5x5 grid spanning +-64:
     * - Uses the 30th percentile of dry samples so a nearby mountain never lifts the whole city into the sky.
     * - Over oceans/rivers: elevates safely to sea level + 2.
     * - On dry superflat / low plains worlds: seats cleanly on actual terrain surface.
     * Persisted per cell in EmbassyData so every chunk slice shares the exact same elevation.
     */
    public static int resolveFloorY(ServerLevel level, BlockPos baseCenter) {
        EmbassyData saved = data(level);
        long id = cellId(baseCenter);
        Integer cached = saved.cellY.get(id);
        if (cached != null) {
            return cached;
        }
        int sea = Math.max(level.getSeaLevel() + 2, 65);
        List<Integer> dryHeights = new ArrayList<>();
        int wetCount = 0;
        int[] offsets = {-64, -32, 0, 32, 64};
        int loadedSamples = 0;
        for (int ox : offsets) {
            for (int oz : offsets) {
                int sx = baseCenter.getX() + ox;
                int sz = baseCenter.getZ() + oz;
                if (level.getChunkSource().getChunkNow(sx >> 4, sz >> 4) == null) {
                    continue;
                }
                loadedSamples++;
                int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
                if (h <= level.getMinBuildHeight() + 4) continue;
                var below = level.getBlockState(new BlockPos(sx, h - 1, sz));
                if (!below.getFluidState().isEmpty()) {
                    wetCount++;
                } else {
                    dryHeights.add(h);
                }
            }
        }
        int minSafe = level.getMinBuildHeight() + 6;
        if (loadedSamples == 0) {
            // Defer caching until at least one chunk near the center is already loaded (no sync 25-chunk gen!)
            return Math.clamp(sea, minSafe, 160);
        }
        int y;
        if (dryHeights.size() >= wetCount && !dryHeights.isEmpty()) {
            dryHeights.sort(Integer::compareTo);
            int p15 = dryHeights.get((int) (dryHeights.size() * 0.15));
            int p30 = dryHeights.get((int) (dryHeights.size() * 0.30));
            if (wetCount == 0 && p30 < sea) {
                y = Math.clamp(p30, minSafe, sea + 14);
            } else if (p15 <= sea + 14) {
                y = Math.clamp(p30, sea, sea + 14);
            } else {
                y = Math.clamp(p30, minSafe, Math.min(120, p15 + 10));
            }
        } else {
            y = Math.clamp(sea, minSafe, 160);
        }
        saved.cellY.put(id, y);
        saved.setDirty();
        return y;
    }

    private static BlockPos pos(BlockPos c, Direction.Axis axis, int d, int w, int y) {
        return axis == Direction.Axis.X ? c.offset(d, y, w) : c.offset(w, y, d);
    }

    private static int put(ServerLevel level, BlockPos p, Block block) {
        var existing = level.getBlockState(p);
        if (existing.is(block) || existing.hasBlockEntity()) return 0;
        return level.setBlock(p, block.defaultBlockState(), FLAGS) && block != Blocks.AIR ? 1 : 0;
    }

    private static AirfieldBlockKind pavement(int d, int w, int length) {
        int a = Math.abs(d), b = Math.abs(w);
        if (b > RUNWAY_HALF_WIDTH) {
            if (w == 19 && Math.floorMod(d, 6) == 0) return AirfieldBlockKind.LIGHT_TAXI;
            if (w == 8 || (d == -10 && w <= 15)) return AirfieldBlockKind.MARK_YELLOW;
            return AirfieldBlockKind.APRON;
        }
        if (a == length)
            return b >= 4 ? AirfieldBlockKind.LIGHT_END : AirfieldBlockKind.LIGHT_THRESHOLD;
        if (b == RUNWAY_HALF_WIDTH)
            return d % 12 == 0 ? AirfieldBlockKind.LIGHT_EDGE : AirfieldBlockKind.SHOULDER;
        if (a >= length - 2 && b % 2 == 0) return AirfieldBlockKind.MARK_WHITE;
        if (w == 0 && Math.floorMod(d, 6) < 3) return AirfieldBlockKind.MARK_WHITE;
        return AirfieldBlockKind.RUNWAY;
    }

    private static int buildFoundationColumn(ServerLevel level, BlockPos floorPos, int d, int w) {
        int n = 0;
        // Solid sub-deck right underneath pavement
        BlockPos sub = floorPos.below(2);
        if (isSoftOrVoid(level, sub)) {
            n += put(level, sub, Blocks.STONE_BRICKS);
        }
        // Continuous solid retaining walls along runway edges, plus deep 2x2 piers every 12 blocks —
        // always reaching real solid non-fluid ground/seafloor (no 24-block cutoff floating in mid-air!)
        boolean isEdgeWall = Math.abs(w) == RUNWAY_HALF_WIDTH
                || (Math.abs(d) == 4 && (w == 10 || w == 14 || w == 18));
        int md = Math.floorMod(d, 12);
        boolean isPier = (md == 0 || md == 1) && (Math.abs(w) <= 1);
        if (!isEdgeWall && !isPier) {
            return n;
        }
        int minY = level.getMinBuildHeight() + 2;
        for (int y = floorPos.getY() - 3; y >= minY; y--) {
            BlockPos col = new BlockPos(floorPos.getX(), y, floorPos.getZ());
            if (!isSoftOrVoid(level, col)) {
                break;
            }
            n += put(level, col, Blocks.STONE_BRICKS);
        }
        return n;
    }

    private static boolean isSoftOrVoid(ServerLevel level, BlockPos p) {
        var st = level.getBlockState(p);
        if (st.hasBlockEntity()) return false;
        return st.isAir() || !st.blocksMotion() || !st.getFluidState().isEmpty();
    }

    private static int compound(ServerLevel level, BlockPos p, int d, int w, String name) {
        int n = 0;
        if (Math.abs(d) <= 4 && w >= 10 && w <= 18) {
            Block brick = SCContent9.rock(SubstrateRockKind.SETTLEMENT_BRICK).get();
            n += put(level, p.below(), brick);
            boolean wall = Math.abs(d) == 4 || w == 10 || w == 18;
            for (int y = 0; y <= 3; y++) {
                if (y < 3 && (!wall || (w == 10 && Math.abs(d) <= 1 && y < 2))) continue;
                boolean window = y == 1 && Math.abs(d) + Math.abs(w - 14) < 8;
                n += put(level, p.above(y), window ? SCContent9.SETTLEMENT_GLASS.get() : brick);
            }
            if (d == 0 && w == 14) {
                n += put(level, p, SCContent9.EMBASSY_RING.get());
                if (level.getBlockEntity(p) instanceof EmbassyRingBlockEntity ring) {
                    ring.setEmbassyName(name);
                    ring.setChanged();
                }
                spawnEmbassyCrewIfAbsent(level, p);
            }
            if (d == 2 && w == 16) n += put(level, p, SCContent9.SETTLEMENT_CORE.get());
            if (d == -2 && w == 16) {
                n += put(level, p.above(4), SCContent9.RELAY.get());
                for (int y = 5; y <= 6; y++) n += put(level, p.above(y), SCContent9.RELAY_MAST.get());
            }
        }
        if (d >= 7 && d <= 11 && w >= 11 && w <= 15)
            n += put(level, p.below(), SCContent9.DOCK_PLATE.get());
        if (d == 12 && w == 13) n += put(level, p, SCContent9.DOCK_BEACON.get());
        return n;
    }

    /**
     * Spawns the live Embassy crew (Quartermaster, Dispatcher, Ambassador, and 2 Wardens)
     * idempotently around the Embassy Ring if no Tuners are already stationed there.
     */
    public static int spawnEmbassyCrewIfAbsent(ServerLevel level, BlockPos ringPos) {
        AABB check = new AABB(ringPos).inflate(14.0);
        if (!level.getEntitiesOfClass(SettlementTunerEntitySC.class, check).isEmpty()) {
            return 0;
        }
        int spawned = 0;
        NpcProfessionKind[] profs = {
                NpcProfessionKind.QUARTERMASTER,
                NpcProfessionKind.DISPATCHER,
                NpcProfessionKind.ELDER
        };
        int[][] offsets = {{-2, -1}, {2, -1}, {0, 2}};
        for (int i = 0; i < profs.length; i++) {
            Mob m = SCContent10.entityType(SubstrateMobKind.TUNER).create(level);
            if (m instanceof SettlementTunerEntitySC tuner) {
                tuner.setProfession(profs[i]);
                if (profs[i] == NpcProfessionKind.ELDER) {
                    tuner.setCustomName(Component.translatable(profs[i].langKey(true)));
                }
                tuner.setPersistenceRequired();
                tuner.moveTo(ringPos.getX() + offsets[i][0] + 0.5, ringPos.getY() + 0.1,
                        ringPos.getZ() + offsets[i][1] + 0.5, 0.0F, 0.0F);
                if (level.addFreshEntity(tuner)) {
                    spawned++;
                }
            }
        }
        NpcProfessionKind[] ranks = {NpcProfessionKind.SENTRY, NpcProfessionKind.CAPTAIN};
        int[][] gOff = {{-3, -4}, {3, -4}};
        for (int i = 0; i < ranks.length; i++) {
            Mob m = SCContent10.entityType(SubstrateMobKind.WARDEN).create(level);
            if (m instanceof SettlementWardenEntitySC warden) {
                warden.setRank(ranks[i]);
                warden.setPersistenceRequired();
                warden.moveTo(ringPos.getX() + gOff[i][0] + 0.5, ringPos.getY() + 0.1,
                        ringPos.getZ() + gOff[i][1] + 0.5, 0.0F, 0.0F);
                if (level.addFreshEntity(warden)) {
                    spawned++;
                }
            }
        }
        return spawned;
    }

    private static int slice(ServerLevel level, BlockPos c, Direction.Axis axis,
                             int length, String name, ChunkPos chunk,
                             boolean withFoundation, boolean withFullCampus) {
        int n = 0;
        if (withFullCampus) {
            n += EmbassyCampusBuilderSC.buildCampusSlice(level, c, axis, name, chunk, withFoundation);
        }
        boolean x = axis == Direction.Axis.X;
        int d0 = (x ? chunk.getMinBlockX() - c.getX() : chunk.getMinBlockZ() - c.getZ());
        int w0 = (x ? chunk.getMinBlockZ() - c.getZ() : chunk.getMinBlockX() - c.getX());
        for (int d = Math.max(-length, d0); d <= Math.min(length, d0 + 15); d++) {
            int maxW = (!withFullCampus && Math.abs(d) <= 14) ? RUNWAY_HALF_WIDTH + 14 : RUNWAY_HALF_WIDTH;
            for (int w = Math.max(-RUNWAY_HALF_WIDTH, w0); w <= Math.min(maxW, w0 + 15); w++) {
                BlockPos p = pos(c, axis, d, w, 0);
                for (int y = 0; y < SKY_CLEAR_HEIGHT; y++) {
                    BlockPos up = p.above(y);
                    if (withFullCampus) {
                        var ex = level.getBlockState(up);
                        if (ex.hasBlockEntity() || EmbassyCampusBuilderSC.isOwnCampusBlock(ex)) continue;
                    }
                    put(level, up, Blocks.AIR);
                }
                n += put(level, p.below(), SCContent9.airfield(pavement(d, w, length)).get());
                if (withFoundation) {
                    n += buildFoundationColumn(level, p, d, w);
                }
                if (!withFullCampus && w > RUNWAY_HALF_WIDTH) n += compound(level, p, d, w, name);
            }
        }
        return n;
    }

    private static Set<ChunkPos> chunks(BlockPos c, Direction.Axis axis, int length, boolean withFullCampus) {
        Set<ChunkPos> result = new java.util.LinkedHashSet<>();
        for (int d = -length; d <= length; d++) {
            result.add(new ChunkPos(pos(c, axis, d, -RUNWAY_HALF_WIDTH, 0)));
            result.add(new ChunkPos(pos(c, axis, d, RUNWAY_HALF_WIDTH, 0)));
            if (!withFullCampus && Math.abs(d) <= 14)
                result.add(new ChunkPos(pos(c, axis, d, RUNWAY_HALF_WIDTH + 14, 0)));
        }
        if (withFullCampus) {
            int dLimit = length < 100 ? 114 : EmbassyCampusBuilderSC.OUTER_MAX_D;
            boolean x = axis == Direction.Axis.X;
            int minD = -dLimit, maxD = dLimit;
            int minW = EmbassyCampusBuilderSC.OUTER_MIN_W, maxW = EmbassyCampusBuilderSC.OUTER_MAX_W;
            BlockPos cornerA = pos(c, axis, minD, minW, 0);
            BlockPos cornerB = pos(c, axis, maxD, maxW, 0);
            int cMinX = Math.min(cornerA.getX(), cornerB.getX()) >> 4;
            int cMaxX = Math.max(cornerA.getX(), cornerB.getX()) >> 4;
            int cMinZ = Math.min(cornerA.getZ(), cornerB.getZ()) >> 4;
            int cMaxZ = Math.max(cornerA.getZ(), cornerB.getZ()) >> 4;
            for (int cx = cMinX; cx <= cMaxX; cx++) {
                for (int cz = cMinZ; cz <= cMaxZ; cz++) {
                    int d0 = x ? (cx << 4) - c.getX() : (cz << 4) - c.getZ();
                    int w0 = x ? (cz << 4) - c.getZ() : (cx << 4) - c.getX();
                    int nearD = Math.clamp(EmbassyCampusBuilderSC.DOME_CENTER_D, d0, d0 + 15);
                    int nearW = Math.clamp(EmbassyCampusBuilderSC.DOME_CENTER_W, w0, w0 + 15);
                    boolean hitsEllipse = EmbassyCampusBuilderSC.wallEllipseNorm(nearD, nearW) <= 1.04D;
                    boolean hitsInner = d0 + 15 >= EmbassyCampusBuilderSC.CAMPUS_MIN_D
                            && d0 <= EmbassyCampusBuilderSC.CAMPUS_MAX_D
                            && w0 + 15 >= EmbassyCampusBuilderSC.CAMPUS_MIN_W
                            && w0 <= EmbassyCampusBuilderSC.CAMPUS_MAX_W;
                    if (hitsEllipse || hitsInner) {
                        result.add(new ChunkPos(cx, cz));
                    }
                }
            }
        }
        return result;
    }

    public static BoundingBox computeCampusBounds(BlockPos c, Direction.Axis axis, int halfLength) {
        int dLimit = halfLength < 100 ? Math.max(halfLength, 114) : EmbassyCampusBuilderSC.OUTER_MAX_D;
        int dMin = Math.min(-halfLength, -dLimit) - 2;
        int dMax = Math.max(halfLength, dLimit) + 2;
        int wMin = Math.min(-RUNWAY_HALF_WIDTH, EmbassyCampusBuilderSC.OUTER_MIN_W) - 2;
        int wMax = EmbassyCampusBuilderSC.OUTER_MAX_W + 2;
        BlockPos p0 = pos(c, axis, dMin, wMin, -8);
        BlockPos p1 = pos(c, axis, dMax, wMax, 64);
        return BoundingBox.fromCorners(p0, p1);
    }

    public static void registerEmbassyCampusBox(ServerLevel level, BlockPos c, Direction.Axis axis, int halfLength) {
        EmbassyData saved = data(level);
        BoundingBox box = computeCampusBounds(c, axis, halfLength);
        for (BoundingBox existing : saved.campusBoxes) {
            if (existing.equals(box)) return;
        }
        saved.campusBoxes.add(box);
        saved.setDirty();
    }

    public static boolean isInsideEmbassyCampus(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) return false;
        EmbassyData saved = data(level);
        for (BoundingBox box : saved.campusBoxes) {
            if (box.isInside(pos)) return true;
        }
        return false;
    }

    public static int buildEmbassyAndAirfield(ServerLevel level, BlockPos center,
                                              Direction.Axis axis, int halfLength) {
        return buildEmbassyAndAirfield(level, center, axis, halfLength, false);
    }

    public static int buildEmbassyAndAirfield(ServerLevel level, BlockPos center,
                                              Direction.Axis axis, int halfLength,
                                              boolean withFoundation) {
        if (axis == Direction.Axis.Y) throw new IllegalArgumentException("Horizontal axis required");
        int length = Math.clamp(halfLength, 16, RUNWAY_HALF_LENGTH);
        String name = siteForCell(level.getSeed(), cell(center.getX()), cell(center.getZ())).codeName();
        int n = 0;
        for (ChunkPos cp : chunks(center, axis, length, false))
            n += slice(level, center, axis, length, name, cp, withFoundation, false);
        return n;
    }

    /** Builds the full industrial Silicon Age Embassy Tech-Village Campus + Airfield and registers protection bounds. */
    public static int buildEmbassyCampus(ServerLevel level, BlockPos center,
                                         Direction.Axis axis, int halfLength,
                                         boolean withFoundation) {
        if (axis == Direction.Axis.Y) throw new IllegalArgumentException("Horizontal axis required");
        int length = Math.clamp(halfLength, 16, RUNWAY_HALF_LENGTH);
        String name = siteForCell(level.getSeed(), cell(center.getX()), cell(center.getZ())).codeName();
        registerEmbassyCampusBox(level, center, axis, length);
        int n = 0;
        for (ChunkPos cp : chunks(center, axis, length, true))
            n += slice(level, center, axis, length, name, cp, withFoundation, true);
        n += EmbassyCampusBuilderSC.finalizeCampusPowerAndCables(level, center, axis);
        return n;
    }

    private static final class EmbassyData extends SavedData {
        final Set<Long> cells = new HashSet<>();
        final Set<Long> wiredCores = new HashSet<>();
        final Set<Long> slices = new HashSet<>();
        final Map<Long, Integer> cellY = new HashMap<>();
        final List<BoundingBox> campusBoxes = new ArrayList<>();

        static EmbassyData load(CompoundTag tag, HolderLookup.Provider provider) {
            EmbassyData data = new EmbassyData();
            for (long id : tag.getLongArray("Cells")) data.cells.add(id);
            for (long id : tag.getLongArray("WiredCores")) data.wiredCores.add(id);
            for (long id : tag.getLongArray("Slices")) data.slices.add(id);
            long[] yKeys = tag.getLongArray("CellYKeys");
            int[] yVals = tag.getIntArray("CellYVals");
            for (int i = 0; i < Math.min(yKeys.length, yVals.length); i++) {
                data.cellY.put(yKeys[i], yVals[i]);
            }
            int[] boxes = tag.getIntArray("CampusBoxes");
            for (int i = 0; i + 5 < boxes.length; i += 6) {
                data.campusBoxes.add(new BoundingBox(
                        boxes[i], boxes[i + 1], boxes[i + 2],
                        boxes[i + 3], boxes[i + 4], boxes[i + 5]));
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putLongArray("Cells", cells.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("WiredCores", wiredCores.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Slices", slices.stream().mapToLong(Long::longValue).toArray());
            long[] yKeys = new long[cellY.size()];
            int[] yVals = new int[cellY.size()];
            int idx = 0;
            for (var e : cellY.entrySet()) {
                yKeys[idx] = e.getKey();
                yVals[idx] = e.getValue();
                idx++;
            }
            tag.putLongArray("CellYKeys", yKeys);
            tag.putIntArray("CellYVals", yVals);
            int[] boxes = new int[campusBoxes.size() * 6];
            for (int i = 0; i < campusBoxes.size(); i++) {
                BoundingBox b = campusBoxes.get(i);
                boxes[i * 6] = b.minX();
                boxes[i * 6 + 1] = b.minY();
                boxes[i * 6 + 2] = b.minZ();
                boxes[i * 6 + 3] = b.maxX();
                boxes[i * 6 + 4] = b.maxY();
                boxes[i * 6 + 5] = b.maxZ();
            }
            tag.putIntArray("CampusBoxes", boxes);
            return tag;
        }
    }

    private static EmbassyData data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(EmbassyData::new, EmbassyData::load, null), DATA_ID);
    }

    private static long cellId(BlockPos c) {
        return ChunkPos.asLong(cell(c.getX()), cell(c.getZ()));
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD
                || level.getGameTime() % 4 != 0 || level.players().isEmpty()) return;
        EmbassyData data = data(level);
        for (ServerPlayer player : level.players()) {
            EmbassySite s = nearestEmbassy(level.getSeed(), player.blockPosition());
            BlockPos baseC = s.center();
            long id = cellId(baseC);
            if (data.cells.contains(id) || baseC.distSqr(player.blockPosition()) > 192.0 * 192.0) continue;
            if (!data.cellY.containsKey(id)
                    && level.getChunkSource().getChunkNow(baseC.getX() >> 4, baseC.getZ() >> 4) == null) {
                continue;
            }
            int floorY = resolveFloorY(level, baseC);
            BlockPos c = new BlockPos(baseC.getX(), floorY, baseC.getZ());
            registerEmbassyCampusBox(level, c, s.runwayAxis(), RUNWAY_HALF_LENGTH);
            Set<ChunkPos> parts = chunks(c, s.runwayAxis(), RUNWAY_HALF_LENGTH, true);
            boolean complete = true;
            boolean coreComplete = true;
            for (ChunkPos cp : parts) {
                if (data.slices.contains(cp.toLong())) continue;
                complete = false;
                if (isCoreChunk(c, s.runwayAxis(), cp)) coreComplete = false;
                if (level.getChunkSource().getChunkNow(cp.x, cp.z) == null) continue;
                slice(level, c, s.runwayAxis(), RUNWAY_HALF_LENGTH, s.codeName(), cp, true, true);
                data.slices.add(cp.toLong());
                data.setDirty();
                return;
            }
            // Wire & energize campus core immediately without waiting for extreme +-150 runway tip chunks!
            if (coreComplete && !data.wiredCores.contains(id)) {
                EmbassyCampusBuilderSC.finalizeCampusPowerAndCables(level, c, s.runwayAxis());
                data.wiredCores.add(id);
                data.setDirty();
            }
            if (complete) {
                if (!data.wiredCores.contains(id)) {
                    EmbassyCampusBuilderSC.finalizeCampusPowerAndCables(level, c, s.runwayAxis());
                    data.wiredCores.add(id);
                }
                data.cells.add(id);
                for (ChunkPos cp : parts) data.slices.remove(cp.toLong());
                data.setDirty();
            }
        }
    }

    private static boolean isCoreChunk(BlockPos c, Direction.Axis axis, ChunkPos cp) {
        boolean x = axis == Direction.Axis.X;
        int d0 = x ? cp.getMinBlockX() - c.getX() : cp.getMinBlockZ() - c.getZ();
        int w0 = x ? cp.getMinBlockZ() - c.getZ() : cp.getMinBlockX() - c.getX();
        return d0 + 15 >= EmbassyCampusBuilderSC.CAMPUS_MIN_D - 4
                && d0 <= EmbassyCampusBuilderSC.CAMPUS_MAX_D + 4
                && w0 + 15 >= EmbassyCampusBuilderSC.CAMPUS_MIN_W - 4
                && w0 <= EmbassyCampusBuilderSC.CAMPUS_MAX_W + 4;
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        var root = Commands.literal("scembassy");
        for (String action : new String[]{"locate", "build", "tp", "here"}) {
            root.then(Commands.literal(action).requires(src -> src.hasPermission(action.equals("locate") ? 0 : 2))
                    .executes(ctx -> {
                        var src = ctx.getSource();
                        ServerPlayer p = src.getPlayerOrException();
                        ServerLevel level = src.getServer().overworld();
                        BlockPos from = p.blockPosition();
                        if (action.equals("here")) {
                            if (p.serverLevel() != level) {
                                level = p.serverLevel();
                            }
                            Direction.Axis ax = p.getDirection().getAxis() == Direction.Axis.Z
                                    ? Direction.Axis.X : Direction.Axis.Z;
                            // Offset so player stands right on Central Plaza in front of the Elliptical Dome Core & Space Bridge!
                            BlockPos hereCenter = ax == Direction.Axis.X
                                    ? from.offset(0, 0, -EmbassyCampusBuilderSC.DOME_CENTER_W)
                                    : from.offset(-EmbassyCampusBuilderSC.DOME_CENTER_W, 0, 0);
                            int n = buildEmbassyCampus(level, hereCenter, ax, RUNWAY_HALF_LENGTH, true);
                            String msg = "Мега-Посольство построено прямо здесь [" + hereCenter.toShortString()
                                    + "], ось " + ax + ", ВПП 301 бл., блоков: " + n;
                            src.sendSuccess(() -> Component.literal(msg), false);
                            return 1;
                        }
                        EmbassySite s = nearestEmbassy(level.getSeed(), from);
                        BlockPos baseC = s.center();
                        if (action.equals("build") || action.equals("tp")) {
                            level.getChunk(baseC.getX() >> 4, baseC.getZ() >> 4);
                        }
                        int floorY = resolveFloorY(level, baseC);
                        BlockPos c = new BlockPos(baseC.getX(), floorY, baseC.getZ());
                        String message;
                        if (action.equals("build")) {
                            int n = buildEmbassyCampus(level, c, s.runwayAxis(), RUNWAY_HALF_LENGTH, true);
                            EmbassyData saved = data(level);
                            saved.cells.add(cellId(c));
                            for (ChunkPos cp : chunks(c, s.runwayAxis(), RUNWAY_HALF_LENGTH, true))
                                saved.slices.remove(cp.toLong());
                            saved.setDirty();
                            message = s.codeName() + " кампус построен (Y=" + floorY + "), блоков: " + n;
                        } else if (action.equals("tp")) {
                            BlockPos dest = pos(c, s.runwayAxis(), 0, EmbassyCampusBuilderSC.DOME_CENTER_W - 6, 0);
                            ChunkPos cp = new ChunkPos(dest);
                            EmbassyData saved = data(level);
                            registerEmbassyCampusBox(level, c, s.runwayAxis(), RUNWAY_HALF_LENGTH);
                            if (!saved.cells.contains(cellId(c)) && !saved.slices.contains(cp.toLong())) {
                                level.getChunk(cp.x, cp.z);
                                slice(level, c, s.runwayAxis(), RUNWAY_HALF_LENGTH, s.codeName(), cp, true, true);
                                saved.slices.add(cp.toLong());
                                saved.setDirty();
                            }
                            p.teleportTo(level, dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5,
                                    p.getYRot(), p.getXRot());
                            message = "Телепортация в кампус Посольства " + s.codeName() + " (Y=" + floorY + ")";
                        } else {
                            message = s.codeName() + " [" + c.toShortString() + "] ось "
                                    + s.runwayAxis() + ", расстояние " + Math.round(Math.sqrt(c.distSqr(from))) + " м";
                        }
                        src.sendSuccess(() -> Component.literal(message), false);
                        return 1;
                    }));
        }
        event.getDispatcher().register(root);
    }
}
