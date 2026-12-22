package com.sc.substrate;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sc.SiliconAgeMod;
import com.sc.init.SCContent9;
import com.sc.init.SCContent10;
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

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SubstrateDimensionSC {
    private SubstrateDimensionSC() {}

    public static final ResourceKey<Level> SUBSTRATE_LEVEL =
            ResourceKey.create(Registries.DIMENSION, SiliconAgeMod.id("substrate"));
    public static final ResourceKey<DimensionType> SUBSTRATE_DIM_TYPE =
            ResourceKey.create(Registries.DIMENSION_TYPE, SiliconAgeMod.id("substrate"));
    public static final ResourceKey<Biome> SUBSTRATE_BIOME =
            ResourceKey.create(Registries.BIOME, SiliconAgeMod.id("substrate_wafer"));

    public static boolean isSubstrate(Level level) {
        return level != null && SUBSTRATE_LEVEL.equals(level.dimension());
    }

    public static final int CELL_CHUNKS = 20;
    public enum StructureKind { SETTLEMENT, RUIN, CAMP, ARENA }
    public record StructureSite(StructureKind kind, BlockPos center, int chunkX, int chunkZ) {}

    private static long hash(long seed, int x, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xD1B54A32D192ED03L);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    public static StructureSite siteForCell(long seed, int cellX, int cellZ) {
        long h = hash(seed, cellX, cellZ);
        int cx = cellX * CELL_CHUNKS + 4 + Math.floorMod(h, 12);
        int cz = cellZ * CELL_CHUNKS + 4 + Math.floorMod(h >>> 32, 12);
        StructureKind kind = switch (Math.floorMod(cellX + cellZ * 3, 4)) {
            case 1 -> StructureKind.RUIN;
            case 2 -> StructureKind.CAMP;
            case 3 -> StructureKind.ARENA;
            default -> StructureKind.SETTLEMENT;
        };
        return new StructureSite(kind, new BlockPos(cx * 16 + 8, 56, cz * 16 + 8), cx, cz);
    }

    public static BlockPos nearestStructure(long seed, BlockPos from, StructureKind wanted) {
        int gx = Math.floorDiv(from.getX(), CELL_CHUNKS * 16);
        int gz = Math.floorDiv(from.getZ(), CELL_CHUNKS * 16);
        BlockPos best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (int x = gx - 6; x <= gx + 6; x++) {
            for (int z = gz - 6; z <= gz + 6; z++) {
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
        // Arrival "Буфер прокола": Resistance II for 10 seconds + safe portal cooldown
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
        // Prevent escaping the Substrate via vanilla Nether portals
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
            if (Math.floorMod(wx + wz, 96) <= 2) return 48;
            if (Math.floorMod(wx, 32) <= 1 || Math.floorMod(wz, 32) <= 1) return 52;
            return (hash(731L, Math.floorDiv(wx, 32), Math.floorDiv(wz, 32)) & 3) == 0 ? 60 : 56;
        }

        private static BlockState rock(SubstrateRockKind k) {
            return SCContent9.rock(k).get().defaultBlockState();
        }

        private static BlockState wild(SubstrateWildKind k) {
            return SCContent9.wild(k).get().defaultBlockState();
        }

        private static BlockState surface(int x, int z, int top, long h) {
            if (top == 48) return wild(switch (Math.floorMod(h, 64)) {
                case 0 -> SubstrateWildKind.PILLAR_CORE;
                case 1, 2 -> SubstrateWildKind.ARC_CRACK;
                default -> SubstrateWildKind.SINGULAR_GLASS;
            });
            boolean bx = Math.floorMod(x, 16) == 8, bz = Math.floorMod(z, 16) == 8;
            if (bx || bz) return rock(bx && bz ? SubstrateRockKind.TRACE_NODE
                    : SubstrateRockKind.COPPER_TRACE);
            return rock(switch (Math.floorMod(hash(97, x >> 5, z >> 5), 6)) {
                case 0 -> SubstrateRockKind.OXIDE_VIOLET;
                case 1 -> SubstrateRockKind.OXIDE_BLUE;
                case 2 -> SubstrateRockKind.OXIDE_GOLD;
                case 3 -> SubstrateRockKind.OXIDE_GREEN;
                default -> SubstrateRockKind.QUARTZ_TURF;
            });
        }

        private static BlockState terrain(int x, int y, int z, int top, long h, OreEntry[] ores) {
            if (y == 0) return Blocks.BEDROCK.defaultBlockState();
            if (y == top) return surface(x, z, top, h);
            if (y >= 14 && y <= 22 && Math.floorMod(hash(831L + (y >> 2), x >> 2, z >> 2), 37) == 0)
                return rock(SubstrateRockKind.MONOCRYSTAL);
            if (y >= 6 && y <= 46) {
                long vein = hash(9137L + Math.floorDiv(y, 3), Math.floorDiv(x, 3), Math.floorDiv(z, 3));
                if (Math.floorMod(vein, 15) == 0 && (hash(h, y, 81) & 3) != 0)
                    return SCContent9.substrateOre(ores[Math.floorMod(vein >>> 16, ores.length)])
                            .get().defaultBlockState();
            }
            return rock(SubstrateRockKind.CRYSTALLITE);
        }

        private static BlockState feature(long h) {
            return switch (Math.floorMod(h, 256)) {
                case 0, 1 -> SCContent9.CRYSTAL_DRUSE.get().defaultBlockState();
                case 2, 3, 4, 5 -> wild(SubstrateWildKind.WIREWEED);
                case 6, 7, 8 -> wild(SubstrateWildKind.DIODE_MOSS);
                case 9 -> wild(SubstrateWildKind.FUMAROLE);
                case 10 -> wild(SubstrateWildKind.ION_GEYSER);
                case 11 -> wild(SubstrateWildKind.CRACKED_RTG);
                default -> null;
            };
        }

        @Override
        public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random,
                StructureManager sm, ChunkAccess chunk) {
            ChunkPos cp = chunk.getPos();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            OreEntry[] ores = OreEntry.values();
            for (int lx = 0; lx < 16; lx++) for (int lz = 0; lz < 16; lz++) {
                int x = cp.getMinBlockX() + lx, z = cp.getMinBlockZ() + lz;
                int top = surfaceHeight(x, z);
                long h = hash(0x5C21L, x, z);
                for (int y = 0; y <= top; y++)
                    chunk.setBlockState(pos.set(x, y, z), terrain(x, y, z, top, h, ores), false);
                if (top >= 56 && (lx < 2 || lx > 13 || lz < 2 || lz > 13)) {
                    BlockState f = feature(h);
                    if (f != null) chunk.setBlockState(pos.set(x, top + 1, z), f, false);
                }
            }
            return CompletableFuture.completedFuture(chunk);
        }

        private record Builder(WorldGenLevel level, BlockPos origin) {
            void put(int x, int y, int z, Block block) {
                level.setBlock(origin.offset(x, y, z), block.defaultBlockState(), 2);
            }
            void ruin(int x, int y, int z, RuinBlockKind k) {
                put(x, y, z, SCContent9.ruin(k).get());
            }
            void arena(int x, int y, int z, ArenaBlockKind k) {
                put(x, y, z, SCContent9.arena(k).get());
            }
            void camp(int x, int y, int z, CampBlockKind k) {
                put(x, y, z, SCContent9.camp(k).get());
            }
        }

        @Override
        public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager sm) {
            int cx = chunk.getPos().x, cz = chunk.getPos().z;
            StructureSite site = siteForCell(level.getSeed(), Math.floorDiv(cx, CELL_CHUNKS),
                    Math.floorDiv(cz, CELL_CHUNKS));
            if (cx != site.chunkX() || cz != site.chunkZ()) return;
            Builder b = new Builder(level, site.center());
            int lo = switch (site.kind()) {
                case ARENA -> -6;
                case SETTLEMENT -> -5;
                default -> -4;
            };
            int hi = Math.min(5, -lo);
            Block floor = switch (site.kind()) {
                case SETTLEMENT -> SCContent9.rock(SubstrateRockKind.SETTLEMENT_BRICK).get();
                case ARENA -> SCContent9.arena(ArenaBlockKind.ARENA_FLOOR).get();
                default -> SCContent9.ruin(RuinBlockKind.RUIN_METAL).get();
            };
            for (int x = lo; x <= hi; x++) for (int z = lo; z <= hi; z++) {
                int top = surfaceHeight(site.center().getX() + x, site.center().getZ() + z);
                for (int y = top + 1; y < 56; y++)
                    b.put(x, y - 56, z, SCContent9.rock(SubstrateRockKind.CRYSTALLITE).get());
                b.put(x, 0, z, floor);
                for (int y = 1; y <= 5; y++) b.put(x, y, z, Blocks.AIR);
            }
            switch (site.kind()) {
                case SETTLEMENT -> {
                    for (int i = -4; i <= 4; i++) for (int s : new int[]{-4, 4}) {
                        b.put(i, 4, s, SCContent9.SETTLEMENT_GLASS.get());
                        b.put(s, 4, i, SCContent9.SETTLEMENT_GLASS.get());
                        if (Math.abs(i) == 4) for (int y = 1; y < 4; y++)
                            b.put(i, y, s, SCContent9.SETTLEMENT_GLASS.get());
                    }
                    b.put(0, 0, 3, SCContent9.DOCK_PLATE.get());
                    b.put(1, 1, 3, SCContent9.DOCK_BEACON.get());
                    b.put(0, 1, 0, SCContent9.SETTLEMENT_CORE.get());
                    spawnSettlementCrew(level, site.center());
                }
                case RUIN -> {
                    for (int i = -4; i <= 4; i++)
                        b.ruin(i, 1, -4, RuinBlockKind.RUIN_METAL);
                    b.ruin(-2, 1, 2, RuinBlockKind.BURNT_COIL);
                    b.ruin(2, 1, -2, RuinBlockKind.MACHINE_HUSK);
                    b.ruin(0, 2, -4, RuinBlockKind.VAULT_LAMP);
                    b.put(0, 1, 0, Blocks.CHEST);
                    BlockPos p = site.center().above();
                    if (level.getBlockEntity(p) instanceof ChestBlockEntity chest) {
                        chest.setItem(0, SubstrateBlocksAndItemsSC.ItemJournalSC.createJournal(
                                1 + Math.floorMod(cx + cz, 11)));
                        chest.setItem(1, new ItemStack(SCContent9.relic(RelicKind.KEY_FRAGMENT).get()));
                        chest.setItem(2, new ItemStack(SCContent9.relic(RelicKind.CAMP_KEY).get()));
                        chest.setChanged();
                    }
                }
                case CAMP -> {
                    for (int x = -3; x <= 3; x++) for (int z = -3; z <= 0; z++) {
                        b.ruin(x, 3, z, RuinBlockKind.CAMP_TARP);
                        if (Math.abs(x) == 3 && (z == -3 || z == 0))
                            for (int y = 1; y <= 2; y++) b.ruin(x, y, z, RuinBlockKind.RUIN_METAL);
                    }
                    b.camp(-2, 1, 2, CampBlockKind.STOLEN_SOLAR);
                    b.camp(2, 0, 2, CampBlockKind.STOLEN_PAD);
                    b.camp(0, 1, 3, CampBlockKind.STOLEN_FIELD);
                    b.camp(0, 1, -2, CampBlockKind.CAMP_SAFE);
                    spawnCampGarrison(level, site.center());
                }
                case ARENA -> {
                    for (int x : new int[]{-6, 5}) for (int z : new int[]{-6, 5}) {
                        for (int y = 1; y <= 4; y++) b.arena(x, y, z, ArenaBlockKind.ARENA_COLUMN);
                        b.arena(x, 5, z, ArenaBlockKind.ARENA_LAMP);
                    }
                    b.arena(-3, 1, 0, ArenaBlockKind.COIL_PEDESTAL);
                    b.arena(3, 1, 0, ArenaBlockKind.COIL_PEDESTAL);
                    b.arena(0, 1, 0, ArenaBlockKind.BREAKDOWN_CONSOLE);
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
                    {-2, -2}, {2, -2}, {-3, 0}, {3, 0},
                    {-2, 2}, {2, 2}, {0, -3}, {-3, 3}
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
            int[][] gOff = {{-4, 3}, {4, 3}};
            for (int i = 0; i < ranks.length; i++) {
                Mob m = SCContent10.entityType(SubstrateMobKind.WARDEN).create(sl);
                if (m instanceof SubstrateEntitiesSC.SettlementWardenEntitySC warden) {
                    warden.setRank(ranks[i]);
                    warden.setPersistenceRequired();
                    warden.moveTo(center.getX() + gOff[i][0] + 0.5, center.getY() + 1.0,
                            center.getZ() + gOff[i][1] + 0.5, 0.0F, 0.0F);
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
            int[][] offsets = {{-2, 0}, {2, 0}, {0, 1}, {2, -2}};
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
            for (int y = 0; y <= top; y++) states[y] = terrain(x, y, z, top, hash(0x5C21L, x, z), ores);
            return new NoiseColumn(0, states);
        }
        @Override public void addDebugScreenInfo(List<String> lines, RandomState rs, BlockPos p) {
            lines.add("Substrate Y=" + surfaceHeight(p.getX(), p.getZ()));
        }
    }
}
