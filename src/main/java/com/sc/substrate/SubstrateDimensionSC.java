package com.sc.substrate;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sc.SiliconAgeMod;
import com.sc.init.SCContent10;
import com.sc.init.SCContent9;
import com.sc.substrate.SubstrateEnumsSC.*;
import com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
import com.sc.worldgen.OreEntry;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Substrate (Si-14) Dimension — Faithful 1.7.10 Canon Port for NeoForge 1.21.1:
 * - 256x256 Scribe grid with straight deep Scribe Canyons (width 9..15, depth 30..50, banded oxide walls,
 *   leveled floor Y=24..34, square crossing plazas with bus traces)
 * - Broad Silicon Plateaus (Y=64..74) with smooth Perlin/value-noise terraces topped with Quartz Turf,
 *   banded oxide crust underneath, straight PCB copper trace segments & glowing nodes, turquoise ponds, and druses
 * - Distinct inner cell zones (40-block plateau buffer around every canyon):
 *   Silicon Plateaus, Quartzite Ridges (crests up to Y=138), Oxide Fields (wind-swept 4-oxide dunes Y=64..80),
 *   and The Rift (banded cliff to Singular Glass floor Y=2, 6..10 floating lens islands, central Puncture Pillar)
 * - Full multi-chunk structures built cleanly per-chunk (zero cascading chunk loads):
 *   Domed Tuner Settlements (R=16), Breakdown Arena coliseum (R=16), Renegade Camps (17x17), Lithographer Ruins (19x19).
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SubstrateDimensionSC {
    private SubstrateDimensionSC() {}

    public static final ResourceKey<Level> SUBSTRATE_LEVEL =
            ResourceKey.create(Registries.DIMENSION, SiliconAgeMod.id("substrate"));
    public static final ResourceKey<DimensionType> SUBSTRATE_DIM_TYPE =
            ResourceKey.create(Registries.DIMENSION_TYPE, SiliconAgeMod.id("substrate"));
    public static final ResourceKey<Biome> SUBSTRATE_BIOME =
            ResourceKey.create(Registries.BIOME, SiliconAgeMod.id("substrate_wafer"));

    // --- 1.7.10 Canonical Substrate Terrain Constants ---
    public static final int GRID = 256;
    public static final int CELL_CHUNKS = GRID / 16; // 16 chunks per 256-block cell
    public static final int CANYON_BELT = 24;
    public static final int INNER_MARGIN = 40;
    public static final int PLATEAU_MIN = 64, PLATEAU_MAX = 74, TERRACE_STEP = 2;
    public static final int CANYON_WIDTH_MIN = 9, CANYON_WIDTH_MAX = 15;
    public static final int CANYON_FLOOR_MIN = 24, CANYON_FLOOR_MAX = 34;
    public static final int CROSSING_EXTRA = 5;
    public static final int OXIDE_FROM = 60, CRUST_MIN = 2, CRUST_MAX = 6, BAND = 3, WALL = 2;
    public static final int RIDGE_BASE = 78, RIDGE_MAX = 138, RIDGE_BLEND = 32, TURF_MAX = 122;
    public static final int DUNE_MIN = 64, DUNE_MAX = 80, DUNE_BLEND = 24;
    public static final int RIFT_RIM = 16, RIFT_WOBBLE = 8, RIFT_FLOOR = 2, PILLAR_RADIUS = 2, PILLAR_TOP = 152;
    public static final int RIFT_MIN_DIST = 768;

    private static final long TERRAIN_SEED = 0x5115C0DE14L;

    public static boolean isSubstrate(Level level) {
        return level != null && SUBSTRATE_LEVEL.equals(level.dimension());
    }

    public enum StructureKind { SETTLEMENT, RUIN, CAMP, ARENA }
    public enum CellZone { PLATEAUS, RIDGES, OXIDE, RIFT }
    public record StructureSite(StructureKind kind, BlockPos center, int chunkX, int chunkZ) {}

    // -------------------------------------------------------------------------
    // Deterministic SplitMix64 hash & thread-safe 2D gradient noise
    // -------------------------------------------------------------------------

    private static long hash(long seed, long x, long z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return h;
    }

    private static int pick(long h, int n) {
        return (int) Math.floorMod(h >>> 1, n);
    }

    private static double grad2(long seed, int ix, int iz, double fx, double fz) {
        long h = hash(seed, ix, iz);
        int g = (int) (h & 7L);
        return switch (g) {
            case 0 -> fx + fz;
            case 1 -> -fx + fz;
            case 2 -> fx - fz;
            case 3 -> -fx - fz;
            case 4 -> fx * 1.41421356;
            case 5 -> -fx * 1.41421356;
            case 6 -> fz * 1.41421356;
            default -> -fz * 1.41421356;
        };
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
    }

    private static double noise2D(long seed, double x, double z) {
        int ix = (int) Math.floor(x);
        int iz = (int) Math.floor(z);
        double fx = x - ix;
        double fz = z - iz;
        double u = fade(fx);
        double v = fade(fz);
        double n00 = grad2(seed, ix, iz, fx, fz);
        double n10 = grad2(seed, ix + 1, iz, fx - 1.0, fz);
        double n01 = grad2(seed, ix, iz + 1, fx, fz - 1.0);
        double n11 = grad2(seed, ix + 1, iz + 1, fx - 1.0, fz - 1.0);
        double nx0 = n00 + u * (n10 - n00);
        double nx1 = n01 + u * (n11 - n01);
        return nx0 + v * (nx1 - nx0);
    }

    private static double fbm(long seed, double x, double z, int octaves) {
        double sum = 0.0, amp = 1.0, freq = 1.0, norm = 0.0;
        for (int i = 0; i < octaves; i++) {
            sum += amp * noise2D(seed + i * 1013L, x * freq, z * freq);
            norm += amp;
            amp *= 0.5;
            freq *= 2.0;
        }
        return sum / norm;
    }

    private static double ridged(double v) {
        double r = 1.0 - Math.min(1.0, Math.abs(v));
        return r * r;
    }

    private static double ramp(int inside, int blend) {
        if (inside <= 0) return 0.0;
        if (inside >= blend) return 1.0;
        double t = (double) inside / blend;
        return t * t * (3.0 - 2.0 * t);
    }

    // -------------------------------------------------------------------------
    // Canonical 256-block Scribe grid, canyons & cell zones
    // -------------------------------------------------------------------------

    public static int distanceToLine(int coord) {
        int m = Math.floorMod(coord, GRID);
        return Math.min(m, GRID - m);
    }

    public static int lineIndex(int coord) {
        return Math.floorDiv(coord + GRID / 2, GRID);
    }

    public static boolean inCanyonBelt(int x, int z) {
        return distanceToLine(x) <= CANYON_BELT || distanceToLine(z) <= CANYON_BELT;
    }

    public static boolean isInnerCell(int x, int z) {
        return distanceToLine(x) > INNER_MARGIN && distanceToLine(z) > INNER_MARGIN;
    }

    public static int insideDistance(int x, int z) {
        int d = Math.min(distanceToLine(x), distanceToLine(z)) - INNER_MARGIN;
        return Math.max(0, d);
    }

    public static int canyonHalfWidth(long seed, int line) {
        int lo = (CANYON_WIDTH_MIN - 1) / 2;
        int hi = (CANYON_WIDTH_MAX - 1) / 2;
        return lo + pick(hash(seed, line, 0x77D7L), hi - lo + 1);
    }

    public static int nodeFloorY(long seed, int i, int j) {
        return CANYON_FLOOR_MIN + pick(hash(seed ^ 0xF100A5L, i, j), CANYON_FLOOR_MAX - CANYON_FLOOR_MIN + 1);
    }

    public static int canyonEdgeDistance(int x, int z) {
        int dx = distanceToLine(x), dz = distanceToLine(z);
        if (dx > CANYON_BELT && dz > CANYON_BELT) {
            return Math.min(dx, dz) - (CANYON_WIDTH_MAX - 1) / 2;
        }
        int hx = canyonHalfWidth(TERRAIN_SEED, lineIndex(x));
        int hz = canyonHalfWidth(~TERRAIN_SEED, lineIndex(z));
        int plaza = Math.max(dx, dz) - (Math.max(hx, hz) + CROSSING_EXTRA);
        return Math.min(plaza, Math.min(dx - hx, dz - hz));
    }

    public static int canyonFloorY(int x, int z) {
        int dx = distanceToLine(x), dz = distanceToLine(z);
        if (dx > CANYON_BELT && dz > CANYON_BELT) return -1;
        int i = lineIndex(x), j = lineIndex(z);
        int hx = canyonHalfWidth(TERRAIN_SEED, i);
        int hz = canyonHalfWidth(~TERRAIN_SEED, j);
        if (Math.max(dx, dz) <= Math.max(hx, hz) + CROSSING_EXTRA) {
            return nodeFloorY(TERRAIN_SEED, i, j);
        }
        if (dx <= hx) {
            int n = Math.floorDiv(z, GRID);
            int a = nodeFloorY(TERRAIN_SEED, i, n);
            int b = nodeFloorY(TERRAIN_SEED, i, n + 1);
            return a + (int) Math.round((b - a) * (double) (z - n * GRID) / GRID);
        }
        if (dz <= hz) {
            int n = Math.floorDiv(x, GRID);
            int a = nodeFloorY(TERRAIN_SEED, n, j);
            int b = nodeFloorY(TERRAIN_SEED, n + 1, j);
            return a + (int) Math.round((b - a) * (double) (x - n * GRID) / GRID);
        }
        return -1;
    }

    public static int terraceY(int x, int z) {
        double n = fbm(TERRAIN_SEED ^ 0xA1B2C3L, x / 96.0, z / 96.0, 3);
        double t = Math.clamp(n * 0.72 + 0.5, 0.0, 1.0);
        double steps = (PLATEAU_MAX - PLATEAU_MIN) / (double) TERRACE_STEP;
        double s = t * steps;
        int lvl = (int) Math.floor(s);
        int y = Math.min(PLATEAU_MAX, PLATEAU_MIN + lvl * TERRACE_STEP);
        return (s - lvl > 0.80 && y < PLATEAU_MAX) ? y + 1 : y;
    }

    public static int crustDepth(int x, int z) {
        double n = noise2D(TERRAIN_SEED ^ 0x443322L, x / 28.0, z / 28.0);
        int d = (int) Math.round((CRUST_MIN + CRUST_MAX) * 0.5 + n * 2.2);
        return Math.clamp(d, CRUST_MIN, CRUST_MAX);
    }

    public static CellZone cellZone(int cellX, int cellZ) {
        // Spawn area & cells with settlements/arenas/camps remain clean Silicon Plateaus
        if (Math.abs(cellX) <= 1 && Math.abs(cellZ) <= 1) return CellZone.PLATEAUS;
        if (hasStructureInCell(cellX, cellZ)) return CellZone.PLATEAUS;
        long h = hash(TERRAIN_SEED ^ 0xCE115F04L, cellX, cellZ);
        double mx = cellX * (double) GRID + GRID * 0.5;
        double mz = cellZ * (double) GRID + GRID * 0.5;
        boolean far = (mx * mx + mz * mz) >= (double) RIFT_MIN_DIST * RIFT_MIN_DIST;
        int roll = pick(h, 100);
        if (far && roll < 8) return CellZone.RIFT;
        int r2 = pick(hash(h, 1, 0), 100);
        if (r2 < 30) return CellZone.RIDGES;
        if (r2 < 55) return CellZone.OXIDE;
        return CellZone.PLATEAUS;
    }

    private static boolean hasStructureInCell(int cellX, int cellZ) {
        // Every 2nd cell holds a major structure; cell (0,0) is always the First Dock Settlement!
        if (cellX == 0 && cellZ == 0) return true;
        return Math.floorMod(cellX + cellZ, 2) == 0;
    }

    public static int ridgeY(int x, int z) {
        int base = terraceY(x, z);
        int e = insideDistance(x, z);
        if (e <= 0) return base;
        double crest = ridged(noise2D(TERRAIN_SEED ^ 0x81D6L, x / 72.0, z / 72.0));
        double spur = ridged(noise2D(TERRAIN_SEED ^ 0x5904L, x / 24.0, z / 24.0));
        double massif = 0.5 + 0.5 * noise2D(TERRAIN_SEED ^ 0x3A77L, x / 180.0, z / 180.0);
        double h = Math.clamp(crest * (0.5 + 0.5 * massif) + 0.22 * spur * (0.3 + 0.7 * crest), 0.0, 1.0);
        double raw = RIDGE_BASE + (RIDGE_MAX - RIDGE_BASE) * h;
        return Math.min(RIDGE_MAX, (int) Math.round(base + (raw - base) * ramp(e, RIDGE_BLEND)));
    }

    public static int duneY(int x, int z) {
        int base = terraceY(x, z);
        int e = insideDistance(x, z);
        if (e <= 0) return base;
        double c = 0.8660254, s = 0.5; // 30 deg wind direction
        double across = x * c + z * s;
        double along = z * c - x * s;
        double crest = Math.pow(ridged(noise2D(TERRAIN_SEED ^ 0xD04EL, across / 28.0, along / 72.0)), 1.45);
        double swell = 0.5 + 0.5 * noise2D(TERRAIN_SEED ^ 0x5E11L, x / 110.0, z / 110.0);
        double ripple = noise2D(TERRAIN_SEED ^ 0x9A7CL, x / 9.0, z / 9.0);
        double h = Math.clamp(crest * (0.48 + 0.52 * swell) + 0.06 * ripple, 0.0, 1.0);
        double raw = DUNE_MIN + (DUNE_MAX - DUNE_MIN) * h;
        int y = (int) Math.round(base + (raw - base) * ramp(e, DUNE_BLEND));
        return Math.clamp(y, DUNE_MIN, DUNE_MAX);
    }

    public static int oxidePatchIndex(int x, int z) {
        double v = noise2D(TERRAIN_SEED ^ 0x7711L, x / 24.0 + 37.0, z / 24.0 - 19.0)
                + 0.35 * noise2D(TERRAIN_SEED ^ 0x7722L, x / 8.0, z / 8.0);
        return Math.floorMod((int) Math.floor((v + 2.0) * 2.4), 4);
    }

    public static boolean isRiftPillar(int x, int z) {
        int cx = Math.floorDiv(x, GRID) * GRID + GRID / 2;
        int cz = Math.floorDiv(z, GRID) * GRID + GRID / 2;
        int dx = x - cx, dz = z - cz;
        return dx * dx + dz * dz <= PILLAR_RADIUS * PILLAR_RADIUS;
    }

    private static double riftVoidEdge(int x, int z) {
        int cx = Math.floorDiv(x, GRID) * GRID + GRID / 2;
        int cz = Math.floorDiv(z, GRID) * GRID + GRID / 2;
        double u = Math.abs(x - cx);
        double v = Math.abs(z - cz);
        double innerHalf = GRID / 2.0 - INNER_MARGIN - 1.0;
        double voidHalf = innerHalf + 1.0 - RIFT_RIM;
        double wobble = (0.5 + 0.5 * noise2D(TERRAIN_SEED ^ 0x1F7BL, x / 18.0, z / 18.0)) * RIFT_WOBBLE;
        double r4 = Math.pow(u * u * u * u + v * v * v * v, 0.25);
        return r4 - (voidHalf - wobble);
    }

    /** Returns {bottomY, topY} of a deterministic floating lens island in a Rift cell, or null. */
    private static int[] riftIslandSpan(int x, int z) {
        int cellX = Math.floorDiv(x, GRID);
        int cellZ = Math.floorDiv(z, GRID);
        int midX = cellX * GRID + GRID / 2;
        int midZ = cellZ * GRID + GRID / 2;
        long baseH = hash(TERRAIN_SEED ^ 0x15A7D0C4L, cellX, cellZ);
        int count = 6 + pick(baseH, 5); // 6..10 islands
        for (int i = 0; i < count; i++) {
            long ih = hash(baseH, i, 0x33L);
            double angle = (i * (Math.PI * 2.0 / count)) + (pick(ih, 100) / 100.0) * 0.45;
            double dist = 20.0 + pick(ih >>> 12, 34);
            int ix = midX + (int) Math.round(Math.cos(angle) * dist);
            int iz = midZ + (int) Math.round(Math.sin(angle) * dist);
            int rad = 5 + pick(ih >>> 24, 6); // 5..10
            int dx = x - ix, dz = z - iz;
            int d2 = dx * dx + dz * dz;
            if (d2 > rad * rad) continue;
            double f = 1.0 - Math.sqrt(d2) / rad;
            int iy = 44 + pick(ih >>> 32, 52); // 44..95
            int depth = 4 + pick(ih >>> 44, 6);
            int top = iy + (int) Math.round(f * 2.0);
            int bot = iy - (int) Math.round(f * depth);
            return new int[]{bot, top};
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Deterministic Structures (Settlement, Arena, Camp, Ruin)
    // -------------------------------------------------------------------------

    public static StructureSite siteForCell(long seed, int cellX, int cellZ) {
        // Place center cleanly inside the plateau interior (76..180 within the 256x256 cell)
        long h = hash(seed, cellX, cellZ);
        int localChunkX = (cellX == 0 && cellZ == 0) ? 8 : (5 + pick(h, 6)); // chunks 5..10 => x=80..175
        int localChunkZ = (cellX == 0 && cellZ == 0) ? 8 : (5 + pick(h >>> 24, 6));
        int cx = cellX * CELL_CHUNKS + localChunkX;
        int cz = cellZ * CELL_CHUNKS + localChunkZ;
        StructureKind kind;
        if (cellX == 0 && cellZ == 0) {
            kind = StructureKind.SETTLEMENT;
        } else {
            int idx = Math.floorDiv(cellX + cellZ, 2) + cellZ;
            kind = switch (Math.floorMod(idx, 4)) {
                case 1 -> StructureKind.RUIN;
                case 2 -> StructureKind.CAMP;
                case 3 -> StructureKind.ARENA;
                default -> StructureKind.SETTLEMENT;
            };
        }
        int wx = cx * 16 + 8;
        int wz = cz * 16 + 8;
        int wy = terraceY(wx, wz);
        return new StructureSite(kind, new BlockPos(wx, wy, wz), cx, cz);
    }

    public static BlockPos nearestStructure(long seed, BlockPos from, StructureKind wanted) {
        int gx = Math.floorDiv(from.getX(), GRID);
        int gz = Math.floorDiv(from.getZ(), GRID);
        BlockPos best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (int x = gx - 6; x <= gx + 6; x++) {
            for (int z = gz - 6; z <= gz + 6; z++) {
                if (!hasStructureInCell(x, z)) continue;
                StructureSite site = siteForCell(seed, x, z);
                if (site.kind() != wanted) continue;
                double d = site.center().distSqr(from);
                if (d < distance) {
                    distance = d;
                    best = site.center();
                }
            }
        }
        return best;
    }

    public static boolean isEmpStormActive(ServerLevel level) {
        return isSubstrate(level) && level.getGameTime() % 12000L >= 10800L;
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        if (!SUBSTRATE_LEVEL.equals(event.getTo())) return;
        sp.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1, false, true));
        sp.setPortalCooldown(200);
        if (!sp.getPersistentData().getBoolean("scSi14Seen")) {
            sp.getPersistentData().putBoolean("scSi14Seen", true);
            sp.sendSystemMessage(Component.literal(
                    "[Подложка Si-14] Буфер прокола активен (10 с). Используйте Капсулу возврата или Звёздный мост для выхода."
            ).withStyle(ChatFormatting.AQUA));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (!(player.level() instanceof ServerLevel sl) || !isSubstrate(sl)) return;
        if (sl.getGameTime() % 20L == 0 && !player.isCreative()) {
            player.setPortalCooldown(Math.max(player.getPortalCooldown(), 40));
        }
        if (sl.getGameTime() % 40L != 0
                || !isEmpStormActive(sl) || !sl.canSeeSky(player.blockPosition().above())
                || SubstrateBlocksAndItemsSC.RelayBlockEntity.hasActiveRelayNear(
                        sl, player.blockPosition(), 32)
                || com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isProtectedByEmpScreen(
                        sl, player.getX(), player.getY(), player.getZ())) return;
        ItemStack chest = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        if (chest.getItem() instanceof com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC armor
                && armor.getSuit() == com.sc.equipment.ArmorSuit.SINGULAR
                && armor.getEnergy(chest) > 0) return;
        ItemStack stack = player.getMainHandItem();
        if (stack.getItem() instanceof com.sc.energy.IEnergyItemSC eu
                && eu.getTier(stack) != com.sc.energy.Tier.SV) {
            eu.discharge(stack, 50L, eu.getTier(stack), false);
        }
    }

    // -------------------------------------------------------------------------
    // ChunkGenerator
    // -------------------------------------------------------------------------

    public static final class SubstrateChunkGenerator extends ChunkGenerator {
        public static final MapCodec<SubstrateChunkGenerator> CODEC =
                RecordCodecBuilder.mapCodec(inst -> inst.group(
                        BiomeSource.CODEC.fieldOf("biome_source")
                                .forGetter(ChunkGenerator::getBiomeSource)
                ).apply(inst, SubstrateChunkGenerator::new));

        public SubstrateChunkGenerator(BiomeSource biomeSource) { super(biomeSource); }

        @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
        @Override public int getMinY() { return 0; }
        @Override public int getGenDepth() { return 256; }
        @Override public int getSeaLevel() { return 0; }

        public static int surfaceHeight(int wx, int wz) {
            int floor = canyonFloorY(wx, wz);
            if (floor >= 0) return floor;
            if (!isInnerCell(wx, wz)) return terraceY(wx, wz);
            CellZone zone = cellZone(Math.floorDiv(wx, GRID), Math.floorDiv(wz, GRID));
            return switch (zone) {
                case RIDGES -> ridgeY(wx, wz);
                case OXIDE -> duneY(wx, wz);
                case RIFT -> {
                    if (isRiftPillar(wx, wz)) yield PILLAR_TOP;
                    if (riftVoidEdge(wx, wz) < 0.0) {
                        int[] is = riftIslandSpan(wx, wz);
                        yield is != null ? is[1] : RIFT_FLOOR;
                    }
                    yield terraceY(wx, wz);
                }
                default -> terraceY(wx, wz);
            };
        }

        private static BlockState rock(SubstrateRockKind k) {
            return SCContent9.rock(k).get().defaultBlockState();
        }

        private static BlockState wild(SubstrateWildKind k) {
            return SCContent9.wild(k).get().defaultBlockState();
        }

        private static SubstrateRockKind oxideByBand(int y) {
            return switch (Math.floorMod(Math.floorDiv(y, BAND), 4)) {
                case 0 -> SubstrateRockKind.OXIDE_VIOLET;
                case 1 -> SubstrateRockKind.OXIDE_BLUE;
                case 2 -> SubstrateRockKind.OXIDE_GOLD;
                default -> SubstrateRockKind.OXIDE_GREEN;
            };
        }

        private static SubstrateRockKind oxideByIndex(int idx) {
            return switch (idx & 3) {
                case 0 -> SubstrateRockKind.OXIDE_VIOLET;
                case 1 -> SubstrateRockKind.OXIDE_BLUE;
                case 2 -> SubstrateRockKind.OXIDE_GOLD;
                default -> SubstrateRockKind.OXIDE_GREEN;
            };
        }

        /** Deterministic PCB copper trace segments (straight runs 10..38 blocks long, node every 12 blocks). */
        private static int traceKindAt(int x, int z) {
            // Crossing plaza bus lines (also ensures (8,top,8) is a glowing Trace Node!)
            int mx = Math.floorMod(x, GRID);
            int mz = Math.floorMod(z, GRID);
            if ((mx == 8 || mx == GRID - 8) && (mz <= 14 || mz >= GRID - 14)) {
                return (mz == 8 || mz == GRID - 8 || mz == 0) ? 2 : 1;
            }
            if ((mz == 8 || mz == GRID - 8) && (mx <= 14 || mx >= GRID - 14)) {
                return (mx == 8 || mx == GRID - 8 || mx == 0) ? 2 : 1;
            }
            // Straight sparse PCB segments on plateaus (check 3x3 origin blocks of size 32)
            int bx = Math.floorDiv(x, 32);
            int bz = Math.floorDiv(z, 32);
            for (int ox = bx - 1; ox <= bx + 1; ox++) {
                for (int oz = bz - 1; oz <= bz + 1; oz++) {
                    long sh = hash(0x7ACE5L, ox, oz);
                    if ((sh & 3L) != 0L) continue; // ~1 in 4 32x32 tiles emits a trace segment
                    int sx = ox * 32 + 4 + pick(sh >>> 4, 24);
                    int sz = oz * 32 + 4 + pick(sh >>> 12, 24);
                    int len = 10 + pick(sh >>> 20, 28);
                    boolean alongX = (sh & 8L) != 0L;
                    if (alongX) {
                        if (z == sz && x >= sx && x <= sx + len) {
                            return ((x - sx) % 12 == 0) ? 2 : 1;
                        }
                    } else {
                        if (x == sx && z >= sz && z <= sz + len) {
                            return ((z - sz) % 12 == 0) ? 2 : 1;
                        }
                    }
                }
            }
            return 0;
        }

        private static BlockState deepRockOrOre(int x, int y, int z, long h, OreEntry[] ores, boolean rich) {
            if (y == 0) return Blocks.BEDROCK.defaultBlockState();
            if (y >= 14 && y <= 22 && Math.floorMod(hash(831L + (y >> 2), x >> 2, z >> 2), 37) == 0) {
                return rock(SubstrateRockKind.MONOCRYSTAL);
            }
            if (y >= 6 && y <= 52) {
                long vein = hash(9137L + Math.floorDiv(y, 3), Math.floorDiv(x, 3), Math.floorDiv(z, 3));
                int mod = rich ? 11 : 16;
                if (Math.floorMod(vein, mod) == 0 && (hash(h, y, 81) & 3) != 0) {
                    return SCContent9.substrateOre(ores[Math.floorMod(vein >>> 16, ores.length)])
                            .get().defaultBlockState();
                }
            }
            return rock(SubstrateRockKind.CRYSTALLITE);
        }

        private static void fillColumn(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                       int x, int z, OreEntry[] ores) {
            long h = hash(0x5C21L, x, z);
            int floor = canyonFloorY(x, z);
            if (floor >= 0) {
                // Scribe Canyon or Crossing Plaza: bare Crystallite + crossing bus traces
                int tr = traceKindAt(x, z);
                for (int y = 0; y <= floor; y++) {
                    BlockState st;
                    if (y == floor && tr > 0) {
                        st = rock(tr == 2 ? SubstrateRockKind.TRACE_NODE : SubstrateRockKind.COPPER_TRACE);
                    } else {
                        st = deepRockOrOre(x, y, z, h, ores, false);
                    }
                    chunk.setBlockState(pos.set(x, y, z), st, false);
                }
                // Occasional arc crack or wireweed on canyon floor away from crossing traces
                if (tr == 0 && Math.floorMod(h, 420) == 0) {
                    chunk.setBlockState(pos.set(x, floor + 1, z), wild(SubstrateWildKind.ARC_CRACK), false);
                }
                return;
            }

            CellZone zone = isInnerCell(x, z)
                    ? cellZone(Math.floorDiv(x, GRID), Math.floorDiv(z, GRID))
                    : CellZone.PLATEAUS;

            switch (zone) {
                case RIDGES -> fillRidgeColumn(chunk, pos, x, z, h, ores);
                case OXIDE -> fillOxideColumn(chunk, pos, x, z, h, ores);
                case RIFT -> fillRiftColumn(chunk, pos, x, z, h, ores);
                default -> fillPlateauColumn(chunk, pos, x, z, h, ores);
            }
        }

        private static void fillPlateauColumn(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                              int x, int z, long h, OreEntry[] ores) {
            int top = terraceY(x, z);
            int crustFrom = Math.max(OXIDE_FROM, top - crustDepth(x, z));
            boolean canyonWall = canyonEdgeDistance(x, z) <= WALL;
            int tr = canyonWall ? 0 : traceKindAt(x, z);

            for (int y = 0; y <= top; y++) {
                BlockState st;
                if (y == 0) {
                    st = Blocks.BEDROCK.defaultBlockState();
                } else if (y == top) {
                    st = tr > 0
                            ? rock(tr == 2 ? SubstrateRockKind.TRACE_NODE : SubstrateRockKind.COPPER_TRACE)
                            : rock(SubstrateRockKind.QUARTZ_TURF);
                } else if (y >= crustFrom || (canyonWall && y >= CANYON_FLOOR_MIN)) {
                    st = rock(oxideByBand(y));
                } else {
                    st = deepRockOrOre(x, y, z, h, ores, false);
                }
                chunk.setBlockState(pos.set(x, y, z), st, false);
            }

            // Sparse surface details on plateaus (never on copper traces or right on canyon cliff lip)
            if (!canyonWall && tr == 0) {
                int r = pick(h, 640);
                if (r == 0) {
                    int dh = 2 + pick(h >>> 16, 4);
                    for (int dy = 1; dy <= dh; dy++) {
                        chunk.setBlockState(pos.set(x, top + dy, z), SCContent9.CRYSTAL_DRUSE.get().defaultBlockState(), false);
                    }
                } else if (r <= 4) {
                    chunk.setBlockState(pos.set(x, top + 1, z), wild(SubstrateWildKind.WIREWEED), false);
                } else if (r <= 7) {
                    chunk.setBlockState(pos.set(x, top + 1, z), wild(SubstrateWildKind.DIODE_MOSS), false);
                }
            }
        }

        private static void fillRidgeColumn(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                            int x, int z, long h, OreEntry[] ores) {
            int top = ridgeY(x, z);
            int slope = Math.max(Math.abs(ridgeY(x + 1, z) - ridgeY(x - 1, z)),
                    Math.abs(ridgeY(x, z + 1) - ridgeY(x, z - 1)));
            int crustFrom = Math.max(OXIDE_FROM, top - crustDepth(x, z));
            for (int y = 0; y <= top; y++) {
                BlockState st;
                if (y == 0) {
                    st = Blocks.BEDROCK.defaultBlockState();
                } else if (y == top) {
                    st = (slope <= 2 && top < TURF_MAX) ? rock(SubstrateRockKind.QUARTZ_TURF)
                            : slope >= 6 ? rock(SubstrateRockKind.CRYSTALLITE)
                            : rock(oxideByBand(y));
                } else if (y >= crustFrom) {
                    st = (slope >= 6 && ((y / BAND) & 1) == 1)
                            ? rock(SubstrateRockKind.CRYSTALLITE)
                            : rock(oxideByBand(y));
                } else {
                    st = deepRockOrOre(x, y, z, h, ores, true);
                }
                chunk.setBlockState(pos.set(x, y, z), st, false);
            }
            if (slope <= 2 && pick(h, 520) == 0) {
                int dh = 3 + pick(h >>> 12, 5);
                for (int dy = 1; dy <= dh; dy++) {
                    chunk.setBlockState(pos.set(x, top + dy, z), SCContent9.CRYSTAL_DRUSE.get().defaultBlockState(), false);
                }
            }
        }

        private static void fillOxideColumn(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                            int x, int z, long h, OreEntry[] ores) {
            int top = duneY(x, z);
            int patch = oxidePatchIndex(x, z);
            double t = ramp(insideDistance(x, z), DUNE_BLEND);
            boolean turf = t < 0.25 + 0.35 * (pick(hash(TERRAIN_SEED ^ 0xD17E4L, x, z), 1000) / 1000.0);
            int crustFrom = Math.max(OXIDE_FROM, Math.min(top - crustDepth(x, z), DUNE_MIN - 2));
            for (int y = 0; y <= top; y++) {
                BlockState st;
                if (y == 0) {
                    st = Blocks.BEDROCK.defaultBlockState();
                } else if (y == top && turf) {
                    st = rock(SubstrateRockKind.QUARTZ_TURF);
                } else if (y >= crustFrom) {
                    st = rock(oxideByIndex(patch));
                } else {
                    st = deepRockOrOre(x, y, z, h, ores, false);
                }
                chunk.setBlockState(pos.set(x, y, z), st, false);
            }
            int r = pick(h, 700);
            if (r == 0) {
                chunk.setBlockState(pos.set(x, top + 1, z), wild(SubstrateWildKind.FUMAROLE), false);
            } else if (r == 1) {
                chunk.setBlockState(pos.set(x, top + 1, z), wild(SubstrateWildKind.CRACKED_RTG), false);
            } else if (r <= 4) {
                chunk.setBlockState(pos.set(x, top + 1, z), wild(SubstrateWildKind.DIODE_MOSS), false);
            }
        }

        private static void fillRiftColumn(ChunkAccess chunk, BlockPos.MutableBlockPos pos,
                                           int x, int z, long h, OreEntry[] ores) {
            if (isRiftPillar(x, z)) {
                int cx = Math.floorDiv(x, GRID) * GRID + GRID / 2;
                int cz = Math.floorDiv(z, GRID) * GRID + GRID / 2;
                boolean coreAxis = (x == cx && z == cz);
                chunk.setBlockState(pos.set(x, 0, z), Blocks.BEDROCK.defaultBlockState(), false);
                for (int y = 1; y <= PILLAR_TOP; y++) {
                    chunk.setBlockState(pos.set(x, y, z),
                            wild(coreAxis && (y % 4 == 0) ? SubstrateWildKind.PILLAR_CORE
                                    : SubstrateWildKind.SINGULAR_GLASS), false);
                }
                return;
            }
            double edge = riftVoidEdge(x, z);
            if (edge < 0.0) {
                // Rift void: Singular Glass floor + optional floating lens island
                chunk.setBlockState(pos.set(x, 0, z), Blocks.BEDROCK.defaultBlockState(), false);
                for (int y = 1; y <= RIFT_FLOOR; y++) {
                    chunk.setBlockState(pos.set(x, y, z), wild(SubstrateWildKind.SINGULAR_GLASS), false);
                }
                int[] span = riftIslandSpan(x, z);
                if (span != null) {
                    for (int y = span[0]; y <= span[1]; y++) {
                        BlockState st = (y == span[1]) ? rock(oxideByBand(y))
                                : (y == span[1] - 1) ? rock(SubstrateRockKind.MONOCRYSTAL)
                                : rock(SubstrateRockKind.CRYSTALLITE);
                        chunk.setBlockState(pos.set(x, y, z), st, false);
                    }
                    if (pick(h, 90) == 0) {
                        chunk.setBlockState(pos.set(x, span[1] + 1, z), wild(SubstrateWildKind.ION_GEYSER), false);
                    }
                }
                return;
            }
            // Rift rim: plateau column, with striped oxide cliff along the last 2 blocks before the drop
            int top = terraceY(x, z);
            boolean cliff = edge < 2.5;
            int crustFrom = Math.max(OXIDE_FROM, top - crustDepth(x, z));
            for (int y = 0; y <= top; y++) {
                BlockState st;
                if (y == 0) st = Blocks.BEDROCK.defaultBlockState();
                else if (y == top) st = rock(SubstrateRockKind.QUARTZ_TURF);
                else if (cliff && y >= RIFT_FLOOR + 1 || y >= crustFrom) st = rock(oxideByBand(y));
                else st = deepRockOrOre(x, y, z, h, ores, false);
                chunk.setBlockState(pos.set(x, y, z), st, false);
            }
        }

        private static void tryPlacePlateauPond(ChunkAccess chunk, BlockPos.MutableBlockPos pos) {
            ChunkPos cp = chunk.getPos();
            long ph = hash(TERRAIN_SEED ^ 0x904D5L, cp.x, cp.z);
            if (pick(ph, 14) != 0) return;
            int cx = cp.getMinBlockX() + 8;
            int cz = cp.getMinBlockZ() + 8;
            if (inCanyonBelt(cx, cz) || !isInnerCell(cx, cz)) return;
            if (cellZone(Math.floorDiv(cx, GRID), Math.floorDiv(cz, GRID)) != CellZone.PLATEAUS) return;
            // Don't carve pond over structures
            if (hasStructureInCell(Math.floorDiv(cx, GRID), Math.floorDiv(cz, GRID))) {
                int localX = Math.floorMod(cx, GRID);
                int localZ = Math.floorMod(cz, GRID);
                if (localX > 55 && localX < 205 && localZ > 55 && localZ < 205) return;
            }
            int baseTop = terraceY(cx, cz);
            int rx = 2 + pick(ph >>> 8, 2);
            int rz = 2 + pick(ph >>> 12, 2);
            for (int dx = -rx - 1; dx <= rx + 1; dx++) {
                for (int dz = -rz - 1; dz <= rz + 1; dz++) {
                    if (terraceY(cx + dx, cz + dz) != baseTop) return;
                }
            }
            for (int dx = -rx; dx <= rx; dx++) {
                for (int dz = -rz; dz <= rz; dz++) {
                    if ((dx * dx) / (double) (rx * rx) + (dz * dz) / (double) (rz * rz) <= 1.0) {
                        chunk.setBlockState(pos.set(cx + dx, baseTop, cz + dz), Blocks.WATER.defaultBlockState(), false);
                        chunk.setBlockState(pos.set(cx + dx, baseTop - 1, cz + dz), Blocks.WATER.defaultBlockState(), false);
                        chunk.setBlockState(pos.set(cx + dx, baseTop + 1, cz + dz), Blocks.AIR.defaultBlockState(), false);
                    }
                }
            }
        }

        @Override
        public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random,
                StructureManager sm, ChunkAccess chunk) {
            ChunkPos cp = chunk.getPos();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            OreEntry[] ores = OreEntry.values();
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    fillColumn(chunk, pos, cp.getMinBlockX() + lx, cp.getMinBlockZ() + lz, ores);
                }
            }
            tryPlacePlateauPond(chunk, pos);
            return CompletableFuture.completedFuture(chunk);
        }

        // ---------------------------------------------------------------------
        // Multi-chunk clipped structure builder (zero cascading chunk loads!)
        // ---------------------------------------------------------------------

        private record ClippedBuilder(WorldGenLevel level, BlockPos origin, int minX, int maxX, int minZ, int maxZ) {
            boolean inChunk(int dx, int dz) {
                int wx = origin.getX() + dx;
                int wz = origin.getZ() + dz;
                return wx >= minX && wx <= maxX && wz >= minZ && wz <= maxZ;
            }

            void put(int dx, int dy, int dz, Block block) {
                if (!inChunk(dx, dz)) return;
                level.setBlock(origin.offset(dx, dy, dz), block.defaultBlockState(), 2);
            }

            void air(int dx, int dy, int dz) {
                put(dx, dy, dz, Blocks.AIR);
            }

            void rock(int dx, int dy, int dz, SubstrateRockKind k) {
                put(dx, dy, dz, SCContent9.rock(k).get());
            }

            void ruin(int dx, int dy, int dz, RuinBlockKind k) {
                put(dx, dy, dz, SCContent9.ruin(k).get());
            }

            void arena(int dx, int dy, int dz, ArenaBlockKind k) {
                put(dx, dy, dz, SCContent9.arena(k).get());
            }

            void camp(int dx, int dy, int dz, CampBlockKind k) {
                put(dx, dy, dz, SCContent9.camp(k).get());
            }

            void foundationAndClear(int dx, int dz, int clearH, Block floorBlock) {
                if (!inChunk(dx, dz)) return;
                int wx = origin.getX() + dx;
                int wz = origin.getZ() + dz;
                int natY = surfaceHeight(wx, wz);
                int targetY = origin.getY();
                for (int y = Math.min(natY, targetY - 6); y < targetY; y++) {
                    level.setBlock(new BlockPos(wx, y, wz),
                            SCContent9.rock(SubstrateRockKind.CRYSTALLITE).get().defaultBlockState(), 2);
                }
                level.setBlock(new BlockPos(wx, targetY, wz), floorBlock.defaultBlockState(), 2);
                int topClear = Math.max(targetY + clearH, natY + 6);
                for (int y = targetY + 1; y <= topClear; y++) {
                    level.setBlock(new BlockPos(wx, y, wz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }

        @Override
        public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager sm) {
            ChunkPos cp = chunk.getPos();
            int minX = cp.getMinBlockX(), maxX = minX + 15;
            int minZ = cp.getMinBlockZ(), maxZ = minZ + 15;
            int cellX = Math.floorDiv(minX, GRID);
            int cellZ = Math.floorDiv(minZ, GRID);
            if (!hasStructureInCell(cellX, cellZ)) return;

            StructureSite site = siteForCell(level.getSeed(), cellX, cellZ);
            int rad = switch (site.kind()) {
                case SETTLEMENT, ARENA -> 16;
                case RUIN -> 9;
                case CAMP -> 8;
            };
            BlockPos c = site.center();
            if (c.getX() + rad < minX || c.getX() - rad > maxX || c.getZ() + rad < minZ || c.getZ() - rad > maxZ) {
                return;
            }

            ClippedBuilder b = new ClippedBuilder(level, c, minX, maxX, minZ, maxZ);
            switch (site.kind()) {
                case SETTLEMENT -> buildSettlementSlice(b, cp, site);
                case ARENA -> buildArenaSlice(b);
                case CAMP -> buildCampSlice(b, cp, site);
                case RUIN -> buildRuinSlice(b, cp, site);
            }
        }

        private static void buildSettlementSlice(ClippedBuilder b, ChunkPos cp, StructureSite site) {
            final int R = 16;
            final int domeH = 13;
            Block brick = SCContent9.rock(SubstrateRockKind.SETTLEMENT_BRICK).get();
            Block plating = SCContent9.ruin(RuinBlockKind.VAULT_PLATING).get();
            Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
            Block glass = SCContent9.SETTLEMENT_GLASS.get();
            Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();

            // 1. Circular foundation, paved plaza, cross boulevards & hemispherical dome
            for (int dx = -R; dx <= R; dx++) {
                for (int dz = -R; dz <= R; dz++) {
                    if (!b.inChunk(dx, dz)) continue;
                    double r = Math.sqrt(dx * dx + dz * dz);
                    if (r > R + 0.4) continue;

                    boolean rim = r >= R - 1.1;
                    boolean road = Math.abs(dx) <= 1 || Math.abs(dz) <= 1;
                    Block floor = rim ? plating : road ? SCContent9.rock(SubstrateRockKind.COPPER_TRACE).get() : brick;
                    b.foundationAndClear(dx, dz, domeH + 2, floor);

                    // Street lamps along cross roads
                    if ((Math.abs(dx) == 2 && (Math.abs(dz) == 5 || Math.abs(dz) == 11))
                            || (Math.abs(dz) == 2 && (Math.abs(dx) == 5 || Math.abs(dx) == 11))) {
                        b.put(dx, 0, dz, lamp);
                    }

                    // Hemispherical glass dome with structural ribs and 4 arched gates
                    for (int dy = 1; dy <= domeH; dy++) {
                        double ell = (dx * dx + dz * dz) / (double) (R * R) + (dy * dy) / (double) (domeH * domeH);
                        if (ell >= 0.89 && ell <= 1.07) {
                            boolean gate = (Math.abs(dx) <= 1 || Math.abs(dz) <= 1) && dy <= 4 && r >= R - 2.2;
                            if (gate) {
                                if (dy == 4) b.put(dx, dy, dz, lamp);
                                continue;
                            }
                            boolean rib = (dx == 0 || dz == 0 || Math.abs(Math.abs(dx) - Math.abs(dz)) <= 0)
                                    && (dy <= 2 || dy >= domeH - 1 || (dy % 3 == 0));
                            b.put(dx, dy, dz, (dy == 1 || rib) ? metal : glass);
                        }
                    }
                }
            }

            // 2. Central Settlement Core pavilion (-2..2)
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (!b.inChunk(dx, dz)) continue;
                    boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                    b.put(dx, 0, dz, corner ? SCContent9.rock(SubstrateRockKind.TRACE_NODE).get() : plating);
                    if (corner) {
                        for (int y = 1; y <= 3; y++) b.put(dx, y, dz, metal);
                        b.put(dx, 4, dz, lamp);
                    }
                }
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.abs(dx) == 2 || Math.abs(dz) == 2) b.put(dx, 4, dz, glass);
                }
            }
            b.put(0, 1, 0, SCContent9.SETTLEMENT_CORE.get());

            // 3. Four enclosed Tuner workshop buildings inside the 4 quadrants
            int[][] quads = {{-10, -10}, {5, -10}, {-10, 5}, {5, 5}};
            for (int[] q : quads) {
                int x0 = q[0], z0 = q[1], w = 5, d = 5;
                int doorX = x0 < 0 ? x0 + w : x0;
                int doorZ = z0 + 2;
                for (int x = x0; x <= x0 + w; x++) {
                    for (int z = z0; z <= z0 + d; z++) {
                        if (!b.inChunk(x, z)) continue;
                        if (x * x + z * z > (R - 2) * (R - 2)) continue;
                        boolean edgeX = (x == x0 || x == x0 + w);
                        boolean edgeZ = (z == z0 || z == z0 + d);
                        boolean corner = edgeX && edgeZ;
                        b.put(x, 0, z, plating);
                        b.put(x, 4, z, (edgeX || edgeZ) ? metal : brick);
                        if (x == x0 + 2 && z == z0 + 2) b.put(x, 4, z, lamp);
                        if (edgeX || edgeZ) {
                            for (int y = 1; y <= 3; y++) {
                                boolean isDoor = (x == doorX && z == doorZ && y <= 2);
                                if (isDoor) continue;
                                boolean isWin = !corner && y == 2 && !(x == doorX && z == doorZ);
                                b.put(x, y, z, corner ? metal : isWin ? glass : brick);
                            }
                        }
                    }
                }
            }

            // 4. Star Bridge Landing Dock on the south boulevard (z = 6..10, x = -2..2)
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = 7; dz <= 9; dz++) {
                    b.put(dx, 0, dz, SCContent9.DOCK_PLATE.get());
                }
            }
            b.put(-2, 1, 8, SCContent9.DOCK_BEACON.get());
            b.put(2, 1, 8, SCContent9.DOCK_BEACON.get());

            if (cp.x == site.chunkX() && cp.z == site.chunkZ()) {
                spawnSettlementCrew(b.level(), site.center());
                spawnOuterSettlementPatrol(b.level(), site.center());
            }
        }

        private static void buildArenaSlice(ClippedBuilder b) {
            final int R = 16;
            Block floor = SCContent9.arena(ArenaBlockKind.ARENA_FLOOR).get();
            Block wall = SCContent9.arena(ArenaBlockKind.ARENA_WALL).get();
            Block col = SCContent9.arena(ArenaBlockKind.ARENA_COLUMN).get();
            Block lamp = SCContent9.arena(ArenaBlockKind.ARENA_LAMP).get();

            for (int dx = -R; dx <= R; dx++) {
                for (int dz = -R; dz <= R; dz++) {
                    if (!b.inChunk(dx, dz)) continue;
                    double r = Math.sqrt(dx * dx + dz * dz);
                    if (r > R + 0.4) continue;
                    Block f = (Math.abs(r - 8.0) < 0.7 || Math.abs(r - 13.0) < 0.7)
                            ? SCContent9.rock(SubstrateRockKind.COPPER_TRACE).get() : floor;
                    b.foundationAndClear(dx, dz, 10, f);

                    // Outer amphitheater wall with 4 entrances
                    if (r >= R - 1.1 && Math.abs(dx) > 2 && Math.abs(dz) > 2) {
                        for (int y = 1; y <= 3; y++) b.put(dx, y, dz, wall);
                        if ((dx + dz & 3) == 0) b.put(dx, 4, dz, lamp);
                    }
                }
            }

            // 8 perimeter obelisk columns
            int[][] cols = {
                    {-13, -5}, {-13, 5}, {13, -5}, {13, 5},
                    {-5, -13}, {5, -13}, {-5, 13}, {5, 13}
            };
            for (int[] p : cols) {
                for (int y = 1; y <= 6; y++) b.put(p[0], y, p[1], col);
                b.put(p[0], 7, p[1], lamp);
            }

            // 4 Containment Coil pedestals
            int[][] peds = {{-7, -7}, {7, -7}, {-7, 7}, {7, 7}};
            for (int[] p : peds) {
                b.put(p[0], 0, p[1], SCContent9.rock(SubstrateRockKind.TRACE_NODE).get());
                b.arena(p[0], 1, p[1], ArenaBlockKind.COIL_PEDESTAL);
            }

            // Central Breakdown Console podium
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    b.put(dx, 0, dz, wall);
                }
            }
            b.arena(0, 1, 0, ArenaBlockKind.BREAKDOWN_CONSOLE);
        }

        private static void buildCampSlice(ClippedBuilder b, ChunkPos cp, StructureSite site) {
            final int R = 8;
            Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
            Block panel = SCContent9.ruin(RuinBlockKind.BURNT_PANEL).get();
            Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();

            for (int dx = -R; dx <= R; dx++) {
                for (int dz = -R; dz <= R; dz++) {
                    if (!b.inChunk(dx, dz)) continue;
                    b.foundationAndClear(dx, dz, 7, metal);
                    boolean perim = Math.abs(dx) == R || Math.abs(dz) == R;
                    boolean gate = (dz == R && Math.abs(dx) <= 2);
                    if (perim && !gate) {
                        b.put(dx, 1, dz, panel);
                        if ((dx + dz & 1) == 0) b.put(dx, 2, dz, metal);
                    }
                    if (Math.abs(dx) == R && Math.abs(dz) == R) {
                        for (int y = 1; y <= 3; y++) b.put(dx, y, dz, metal);
                        b.put(dx, 4, dz, lamp);
                    }
                }
            }

            // Command tent with tarp canopy (-4..4, -6..-2)
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -6; dz <= -2; dz++) {
                    b.ruin(dx, 3, dz, RuinBlockKind.CAMP_TARP);
                    if (Math.abs(dx) == 4 && (dz == -6 || dz == -2)) {
                        b.put(dx, 1, dz, metal);
                        b.put(dx, 2, dz, metal);
                    }
                }
            }
            b.camp(0, 1, -4, CampBlockKind.CAMP_SAFE);
            b.camp(-4, 1, 3, CampBlockKind.STOLEN_SOLAR);
            b.camp(-2, 1, 3, CampBlockKind.STOLEN_SOLAR);
            b.camp(3, 0, 3, CampBlockKind.STOLEN_PAD);
            b.camp(0, 1, 2, CampBlockKind.STOLEN_FIELD);

            if (cp.x == site.chunkX() && cp.z == site.chunkZ()) {
                spawnCampGarrison(b.level(), site.center());
            }
        }

        private static void buildRuinSlice(ClippedBuilder b, ChunkPos cp, StructureSite site) {
            final int R = 9;
            Block metal = SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
            Block plating = SCContent9.ruin(RuinBlockKind.VAULT_PLATING).get();
            Block lamp = SCContent9.ruin(RuinBlockKind.VAULT_LAMP).get();

            for (int dx = -R; dx <= R; dx++) {
                for (int dz = -R; dz <= R; dz++) {
                    if (!b.inChunk(dx, dz)) continue;
                    long rh = hash(0x4014L, site.center().getX() + dx, site.center().getZ() + dz);
                    boolean crackedEdge = (Math.abs(dx) == R || Math.abs(dz) == R) && (rh & 3L) == 0L;
                    if (crackedEdge) continue;
                    b.foundationAndClear(dx, dz, 7, (rh & 1L) == 0L ? metal : plating);
                    if (Math.abs(dx) == R - 1 || Math.abs(dz) == R - 1) {
                        int wh = 1 + pick(rh >>> 4, 4);
                        if (Math.abs(dx) > 2 && Math.abs(dz) > 2) {
                            for (int y = 1; y <= wh; y++) b.put(dx, y, dz, y == 1 ? plating : metal);
                        }
                    }
                }
            }
            b.ruin(-4, 1, -3, RuinBlockKind.BURNT_COIL);
            b.ruin(-4, 2, -3, RuinBlockKind.BURNT_COIL);
            b.ruin(4, 1, -3, RuinBlockKind.MACHINE_HUSK);
            b.ruin(4, 1, 3, RuinBlockKind.TANK_HUSK);
            b.ruin(-4, 1, 3, RuinBlockKind.BURNT_PANEL);
            b.put(0, 3, -R + 1, lamp);
            b.put(0, 1, 0, Blocks.CHEST);

            if (cp.x == site.chunkX() && cp.z == site.chunkZ()) {
                BlockPos p = site.center().above();
                if (b.level().getBlockEntity(p) instanceof ChestBlockEntity chest) {
                    chest.setItem(0, SubstrateBlocksAndItemsSC.ItemJournalSC.createJournal(
                            1 + Math.floorMod(cp.x + cp.z, 12)));
                    chest.setItem(1, new ItemStack(SCContent9.relic(RelicKind.KEY_FRAGMENT).get()));
                    chest.setItem(2, new ItemStack(SCContent9.relic(RelicKind.CAMP_KEY).get()));
                    chest.setChanged();
                }
            }
        }

        public static void spawnSettlementCrew(WorldGenLevel level, BlockPos center) {
            ServerLevel sl = level.getLevel();
            NpcProfessionKind[] profs = {
                    NpcProfessionKind.ELDER,
                    NpcProfessionKind.TECHNOLOGIST,
                    NpcProfessionKind.METALLURGIST,
                    NpcProfessionKind.GAS_TECH,
                    NpcProfessionKind.CARTOGRAPHER,
                    NpcProfessionKind.POWER_ENGINEER,
                    NpcProfessionKind.ARMOURER,
                    NpcProfessionKind.SALVAGER
            };
            int[][] offsets = {
                    {-3, -3}, {3, -3}, {-7, -7}, {7, -7},
                    {-7, 7}, {7, 7}, {0, -4}, {0, 5}
            };
            for (int i = 0; i < profs.length; i++) {
                Mob m = SCContent10.entityType(SubstrateMobKind.TUNER).create(sl);
                if (m instanceof SubstrateEntitiesSC.SettlementTunerEntitySC tuner) {
                    tuner.setProfession(profs[i]);
                    tuner.setPersistenceRequired();
                    tuner.moveTo(center.getX() + offsets[i][0] + 0.5, center.getY() + 1.0,
                            center.getZ() + offsets[i][1] + 0.5, 0.0F, 0.0F);
                    level.addFreshEntity(tuner);
                }
            }
            NpcProfessionKind[] ranks = {NpcProfessionKind.SENTRY, NpcProfessionKind.SENIOR_WARDEN};
            int[][] gOff = {{-4, 4}, {4, 4}};
            for (int i = 0; i < ranks.length; i++) {
                Mob m = SCContent10.entityType(SubstrateMobKind.WARDEN).create(sl);
                if (m instanceof SubstrateEntitiesSC.SettlementWardenEntitySC warden) {
                    warden.setRank(ranks[i]);
                    warden.setPatrolHome(center,
                            SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.DOME_RADIUS + 1.5D,
                            i == 0 ? 1 : -1, i * Math.PI);
                    warden.setPersistenceRequired();
                    warden.moveTo(center.getX() + gOff[i][0] + 0.5, center.getY() + 1.0,
                            center.getZ() + gOff[i][1] + 0.5, 0.0F, 0.0F);
                    level.addFreshEntity(warden);
                }
            }
        }

        /** Spawns 2 additional perimeter wardens patrolling outside the turquoise force-field dome. */
        private static void spawnOuterSettlementPatrol(WorldGenLevel level, BlockPos center) {
            ServerLevel sl = level.getLevel();
            NpcProfessionKind[] ranks = {NpcProfessionKind.SENTRY, NpcProfessionKind.CAPTAIN};
            int[][] gOff = {{-20, 0}, {20, 0}};
            double[] angles = {Math.PI, 0.0D};
            for (int i = 0; i < ranks.length; i++) {
                Mob m = SCContent10.entityType(SubstrateMobKind.WARDEN).create(sl);
                if (m instanceof SubstrateEntitiesSC.SettlementWardenEntitySC warden) {
                    warden.setRank(ranks[i]);
                    warden.setPatrolHome(center,
                            SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.DOME_RADIUS + 1.5D,
                            i == 0 ? 1 : -1, angles[i]);
                    warden.setPersistenceRequired();
                    int wx = center.getX() + gOff[i][0];
                    int wz = center.getZ() + gOff[i][1];
                    int wy = surfaceHeight(wx, wz) + 1;
                    warden.moveTo(wx + 0.5, wy, wz + 0.5, 0.0F, 0.0F);
                    level.addFreshEntity(warden);
                }
            }
        }

        public static void spawnCampGarrison(WorldGenLevel level, BlockPos center) {
            ServerLevel sl = level.getLevel();
            SubstrateMobKind[] kinds = {
                    SubstrateMobKind.MARAUDER,
                    SubstrateMobKind.TROOPER,
                    SubstrateMobKind.JAMMER,
                    SubstrateMobKind.SENTRY_DRONE
            };
            int[][] offsets = {{-3, 0}, {3, 0}, {0, -1}, {2, -3}};
            for (int i = 0; i < kinds.length; i++) {
                Mob m = SCContent10.entityType(kinds[i]).create(sl);
                if (m != null) {
                    m.setPersistenceRequired();
                    m.moveTo(center.getX() + offsets[i][0] + 0.5, center.getY() + 1.0,
                            center.getZ() + offsets[i][1] + 0.5, 0.0F, 0.0F);
                    level.addFreshEntity(m);
                }
            }
        }

        @Override public void buildSurface(WorldGenRegion r, StructureManager s, RandomState rs, ChunkAccess c) {}
        @Override public void applyCarvers(WorldGenRegion r, long seed, RandomState rs, BiomeManager bm,
                StructureManager sm, ChunkAccess c, GenerationStep.Carving step) {}
        @Override public void spawnOriginalMobs(WorldGenRegion region) {}
        @Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor a,
                RandomState rs) { return surfaceHeight(x, z) + 1; }
        @Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor a, RandomState rs) {
            BlockState[] states = new BlockState[256];
            Arrays.fill(states, Blocks.AIR.defaultBlockState());
            int top = surfaceHeight(x, z);
            OreEntry[] ores = OreEntry.values();
            long h = hash(0x5C21L, x, z);
            for (int y = 0; y <= top; y++) states[y] = deepRockOrOre(x, y, z, h, ores, false);
            return new NoiseColumn(0, states);
        }
        @Override public void addDebugScreenInfo(List<String> lines, RandomState rs, BlockPos p) {
            CellZone z = isInnerCell(p.getX(), p.getZ())
                    ? cellZone(Math.floorDiv(p.getX(), GRID), Math.floorDiv(p.getZ(), GRID))
                    : (inCanyonBelt(p.getX(), p.getZ()) ? CellZone.PLATEAUS : CellZone.PLATEAUS);
            String zoneStr = inCanyonBelt(p.getX(), p.getZ()) ? "CANYONS" : z.name();
            lines.add("Substrate Si-14 [" + zoneStr + "] Y=" + surfaceHeight(p.getX(), p.getZ()));
        }
    }
}
