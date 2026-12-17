package com.sc.substrate;

import com.sc.SiliconAgeMod;
import com.sc.init.SCContent9;
import com.sc.substrate.SubstrateBlocksAndItemsSC.EmbassyRingBlockEntity;
import com.sc.substrate.SubstrateEnumsSC.AirfieldBlockKind;
import com.sc.substrate.SubstrateEnumsSC.SubstrateRockKind;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class EmbassyWorldGenSC {
    public static final int GRID_CHUNKS = 64;
    public static final int RUNWAY_HALF_LENGTH = 150;
    public static final int RUNWAY_HALF_WIDTH = 5;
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
                c.getX() + dx, 92, c.getZ() + dz);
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

    private static int slice(ServerLevel level, BlockPos c, Direction.Axis axis,
                             int length, String name, ChunkPos chunk) {
        int n = 0;
        boolean x = axis == Direction.Axis.X;
        int d0 = (x ? chunk.getMinBlockX() - c.getX() : chunk.getMinBlockZ() - c.getZ());
        int w0 = (x ? chunk.getMinBlockZ() - c.getZ() : chunk.getMinBlockX() - c.getX());
        for (int d = Math.max(-length, d0); d <= Math.min(length, d0 + 15); d++) {
            int maxW = Math.abs(d) <= 14 ? RUNWAY_HALF_WIDTH + 14 : RUNWAY_HALF_WIDTH;
            for (int w = Math.max(-RUNWAY_HALF_WIDTH, w0); w <= Math.min(maxW, w0 + 15); w++) {
                BlockPos p = pos(c, axis, d, w, 0);
                for (int y = 0; y < 3; y++) put(level, p.above(y), Blocks.AIR);
                n += put(level, p.below(), SCContent9.airfield(pavement(d, w, length)).get());
                if (w > RUNWAY_HALF_WIDTH) n += compound(level, p, d, w, name);
            }
        }
        return n;
    }

    private static Set<ChunkPos> chunks(BlockPos c, Direction.Axis axis, int length) {
        Set<ChunkPos> result = new java.util.LinkedHashSet<>();
        for (int d = -length; d <= length; d++) {
            result.add(new ChunkPos(pos(c, axis, d, -RUNWAY_HALF_WIDTH, 0)));
            result.add(new ChunkPos(pos(c, axis, d, RUNWAY_HALF_WIDTH, 0)));
            if (Math.abs(d) <= 14)
                result.add(new ChunkPos(pos(c, axis, d, RUNWAY_HALF_WIDTH + 14, 0)));
        }
        return result;
    }

    public static int buildEmbassyAndAirfield(ServerLevel level, BlockPos center,
                                              Direction.Axis axis, int halfLength) {
        if (axis == Direction.Axis.Y) throw new IllegalArgumentException("Horizontal axis required");
        int length = Math.clamp(halfLength, 16, RUNWAY_HALF_LENGTH);
        String name = siteForCell(level.getSeed(), cell(center.getX()), cell(center.getZ())).codeName();
        int n = 0;
        for (ChunkPos cp : chunks(center, axis, length))
            n += slice(level, center, axis, length, name, cp);
        return n;
    }

    private static final class EmbassyData extends SavedData {
        final Set<Long> cells = new HashSet<>();
        final Set<Long> slices = new HashSet<>();

        static EmbassyData load(CompoundTag tag, HolderLookup.Provider provider) {
            EmbassyData data = new EmbassyData();
            for (long id : tag.getLongArray("Cells")) data.cells.add(id);
            for (long id : tag.getLongArray("Slices")) data.slices.add(id);
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putLongArray("Cells", cells.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Slices", slices.stream().mapToLong(Long::longValue).toArray());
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
            BlockPos c = s.center();
            long id = cellId(c);
            if (data.cells.contains(id) || c.distSqr(player.blockPosition()) > 192.0 * 192.0) continue;
            Set<ChunkPos> parts = chunks(c, s.runwayAxis(), RUNWAY_HALF_LENGTH);
            boolean complete = true;
            for (ChunkPos cp : parts) {
                if (data.slices.contains(cp.toLong())) continue;
                complete = false;
                if (level.getChunkSource().getChunkNow(cp.x, cp.z) == null) continue;
                slice(level, c, s.runwayAxis(), RUNWAY_HALF_LENGTH, s.codeName(), cp);
                data.slices.add(cp.toLong());
                data.setDirty();
                return;
            }
            if (complete) {
                data.cells.add(id);
                for (ChunkPos cp : parts) data.slices.remove(cp.toLong());
                data.setDirty();
            }
        }
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        var root = Commands.literal("scembassy");
        for (String action : new String[]{"locate", "build", "tp"}) {
            root.then(Commands.literal(action).requires(src -> src.hasPermission(action.equals("locate") ? 0 : 2))
                    .executes(ctx -> {
                        var src = ctx.getSource();
                        ServerPlayer p = src.getPlayerOrException();
                        ServerLevel level = src.getServer().overworld();
                        BlockPos from = p.blockPosition();
                        EmbassySite s = nearestEmbassy(level.getSeed(), from);
                        BlockPos c = s.center();
                        String message;
                        if (action.equals("build")) {
                            int n = buildEmbassyAndAirfield(level, c, s.runwayAxis(), RUNWAY_HALF_LENGTH);
                            EmbassyData saved = data(level);
                            saved.cells.add(cellId(c));
                            for (ChunkPos cp : chunks(c, s.runwayAxis(), RUNWAY_HALF_LENGTH))
                                saved.slices.remove(cp.toLong());
                            saved.setDirty();
                            message = s.codeName() + " построено, блоков: " + n;
                        } else if (action.equals("tp")) {
                            BlockPos dest = pos(c, s.runwayAxis(), -8, 12, 0);
                            ChunkPos cp = new ChunkPos(dest);
                            EmbassyData saved = data(level);
                            if (!saved.cells.contains(cellId(c)) && !saved.slices.contains(cp.toLong())) {
                                level.getChunk(cp.x, cp.z);
                                slice(level, c, s.runwayAxis(), RUNWAY_HALF_LENGTH, s.codeName(), cp);
                                saved.slices.add(cp.toLong());
                                saved.setDirty();
                            }
                            p.teleportTo(level, dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5,
                                    p.getYRot(), p.getXRot());
                            message = "Телепортация на перрон " + s.codeName();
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
