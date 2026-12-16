package com.sc.worldgen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import com.sc.block.BlockHeveaCutSC;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

public class HeveaTreeFeatureSC extends Feature<NoneFeatureConfiguration> {

    private static final int FLAGS = Block.UPDATE_CLIENTS;

    private static final Direction[] SIDES = {
            Direction.NORTH, Direction.SOUTH,
            Direction.WEST, Direction.EAST
    };

    private static final Direction[] ALL_DIRECTIONS = Direction.values();

    private static final int[][] BRANCH_DIRECTIONS = {
            {0, -1}, {0, 1}, {-1, 0}, {1, 0},
            {-1, -1}, {1, -1}, {-1, 1}, {1, 1}
    };

    private static final double[] SMALL_RADII = {
            0.5, 1.2, 2.3, 2.5, 2.3, 1.5, 1.2
    };

    private static final double[] BIG_RADII = {
            2.0, 3.5, 4.5, 5.2, 5.4, 5.2, 4.5, 3.2
    };

    private final Supplier<? extends Block> logSupplier;
    private final Supplier<? extends Block> cutSupplier;
    private final Supplier<? extends Block> leavesSupplier;

    public HeveaTreeFeatureSC(Supplier<? extends Block> logSupplier,
                              Supplier<? extends Block> cutSupplier,
                              Supplier<? extends Block> leavesSupplier) {
        super(NoneFeatureConfiguration.CODEC);

        this.logSupplier = Objects.requireNonNull(logSupplier);
        this.cutSupplier = Objects.requireNonNull(cutSupplier);
        this.leavesSupplier = Objects.requireNonNull(leavesSupplier);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        return generateTree(
                ctx.level(),
                ctx.random(),
                ctx.origin(),
                ctx.random().nextInt(4) == 0,
                logSupplier.get(),
                cutSupplier.get(),
                leavesSupplier.get()
        );
    }

    public static boolean generateTree(WorldGenLevel level,
                                       RandomSource rand,
                                       BlockPos origin,
                                       boolean big,
                                       Block logBlock,
                                       Block cutBlock,
                                       Block leavesBlock) {
        int width = big ? 2 : 1;
        int height = big ? 14 + rand.nextInt(5) : 9 + rand.nextInt(4);

        if (origin.getY() - 1 < level.getMinBuildHeight()
                || origin.getY() + height + 1 >= level.getMaxBuildHeight()) {
            return false;
        }

        int radius = big ? 6 : 3;

        if (!level.hasChunksAt(
                origin.offset(-radius, 0, -radius),
                origin.offset(radius, height + 1, radius))) {
            return false;
        }

        BlockState log = logBlock.defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);

        BlockState cut = cutBlock.defaultBlockState()
                .setValue(BlockHeveaCutSC.FRESH, true)
                .setValue(BlockHeveaCutSC.BIG, big);

        BlockState leaves = leavesBlock.defaultBlockState()
                .setValue(LeavesBlock.PERSISTENT, false)
                .setValue(LeavesBlock.WATERLOGGED, false);

        // Validate every mandatory position before changing the world.
        for (int dx = 0; dx < width; dx++) {
            for (int dz = 0; dz < width; dz++) {
                BlockPos base = origin.offset(dx, 0, dz);

                if (!level.getBlockState(base.below()).is(BlockTags.DIRT)) {
                    return false;
                }

                for (int dy = 0; dy < height; dy++) {
                    BlockPos pos = base.above(dy);

                    if (!level.ensureCanWrite(pos)
                            || !canReplace(level.getBlockState(pos))) {
                        return false;
                    }
                }
            }
        }

        int cutCount = big ? 4 + rand.nextInt(5) : 1 + rand.nextInt(3);

        List<CutSpot> spots = findCutSpots(level, rand, origin, big);

        if (spots.size() < (big ? 4 : 1)) {
            return false;
        }

        cutCount = Math.min(cutCount, spots.size());

        Set<BlockPos> logs = new LinkedHashSet<>();

        for (int dx = 0; dx < width; dx++) {
            for (int dz = 0; dz < width; dz++) {
                BlockPos base = origin.offset(dx, 0, dz);
                BlockPos ground = base.below();

                if (level.getBlockState(ground).is(Blocks.GRASS_BLOCK)) {
                    level.setBlock(
                            ground, Blocks.DIRT.defaultBlockState(), FLAGS
                    );
                }

                for (int dy = 0; dy < height; dy++) {
                    BlockPos pos = base.above(dy);
                    level.setBlock(pos, log, FLAGS);
                    logs.add(pos);
                }
            }
        }

        if (big) {
            roots(level, rand, origin, log, logs);
            branches(level, rand, origin.above(height - 4), log, logs);
            branches(level, rand, origin.above(height - 2), log, logs);
        }

        // Keep space in front of every tapping cut clear.
        Set<BlockPos> reserved = new LinkedHashSet<>();

        for (int i = 0; i < cutCount; i++) {
            CutSpot spot = spots.get(i);

            level.setBlock(
                    spot.pos(),
                    cut.setValue(BlockHeveaCutSC.FACING, spot.face()),
                    FLAGS
            );

            reserved.add(spot.pos().relative(spot.face()));
        }

        crown(level, rand, origin, height, big, leaves, logs, reserved);

        return true;
    }

    private static boolean canReplace(BlockState state) {
        return state.getFluidState().isEmpty()
                && (state.isAir()
                || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.REPLACEABLE_BY_TREES)
                || state.canBeReplaced());
    }

    private static boolean putLog(WorldGenLevel level, BlockPos pos,
                                  BlockState log, Set<BlockPos> logs) {
        if (!level.ensureCanWrite(pos)
                || !canReplace(level.getBlockState(pos))) {
            return false;
        }

        if (level.setBlock(pos, log, FLAGS)) {
            logs.add(pos);
            return true;
        }

        return false;
    }

    private static void roots(WorldGenLevel level, RandomSource rand,
                              BlockPos origin, BlockState log,
                              Set<BlockPos> logs) {
        for (int side = 0; side < SIDES.length; side++) {
            Direction direction = SIDES[side];

            BlockState horizontalLog = log.setValue(
                    RotatedPillarBlock.AXIS, direction.getAxis()
            );

            for (int column = 0; column < 2; column++) {
                int dx = switch (direction) {
                    case EAST -> 1;
                    case WEST -> 0;
                    default -> column;
                };

                int dz = switch (direction) {
                    case SOUTH -> 1;
                    case NORTH -> 0;
                    default -> column;
                };

                BlockPos root = origin.offset(dx, 0, dz)
                        .relative(direction);

                if (!putLog(level, root, horizontalLog, logs)) {
                    continue;
                }

                if (column == (side & 1)) {
                    putLog(level, root.above(), horizontalLog, logs);

                    if (rand.nextBoolean()) {
                        putLog(level, root.relative(direction),
                                horizontalLog, logs);
                    }
                }
            }
        }
    }

    private static void branches(WorldGenLevel level, RandomSource rand,
                                 BlockPos base, BlockState log,
                                 Set<BlockPos> logs) {
        for (int[] direction : BRANCH_DIRECTIONS) {
            if (rand.nextInt(3) == 0) {
                continue;
            }

            int dx = direction[0];
            int dz = direction[1];

            int sx = dx > 0 ? 1 : dx < 0 ? 0 : rand.nextInt(2);
            int sz = dz > 0 ? 1 : dz < 0 ? 0 : rand.nextInt(2);

            BlockPos start = base.offset(sx, 0, sz);
            int length = 2 + rand.nextInt(2);

            Direction.Axis axis = dx != 0
                    ? Direction.Axis.X
                    : Direction.Axis.Z;

            BlockState branch = log.setValue(
                    RotatedPillarBlock.AXIS, axis
            );

            for (int i = 1; i <= length; i++) {
                BlockPos pos = start.offset(
                        dx * i, i == length ? 1 : 0, dz * i
                );

                if (!putLog(level, pos, branch, logs)) {
                    break;
                }
            }
        }
    }

    private static void crown(WorldGenLevel level, RandomSource rand,
                              BlockPos origin, int height, boolean big,
                              BlockState leaves, Set<BlockPos> logs,
                              Set<BlockPos> reserved) {
        double[] radii = big ? BIG_RADII : SMALL_RADII;

        int cx = origin.getX() + (big ? 1 : 0);
        int cz = origin.getZ() + (big ? 1 : 0);
        int top = origin.getY() + height;

        double centerX = cx + (big ? 0.0 : 0.5);
        double centerZ = cz + (big ? 0.0 : 0.5);

        Set<BlockPos> candidates = new LinkedHashSet<>();
        List<BlockPos> bottomEdge = new ArrayList<>();

        for (int layer = 0; layer < radii.length; layer++) {
            int y = top + 1 - layer;
            double radius = radii[layer];
            int limit = (int) Math.ceil(radius);

            for (int dx = -limit - 1; dx <= limit; dx++) {
                for (int dz = -limit - 1; dz <= limit; dz++) {
                    int x = cx + dx;
                    int z = cz + dz;

                    double fx = x + 0.5 - centerX;
                    double fz = z + 0.5 - centerZ;
                    double distanceSquared = fx * fx + fz * fz;

                    if (distanceSquared > radius * radius) {
                        continue;
                    }

                    double innerRadius = radius - 0.8;

                    if (distanceSquared > innerRadius * innerRadius
                            && rand.nextInt(4) == 0) {
                        continue;
                    }

                    BlockPos pos = new BlockPos(x, y, z);

                    if (logs.contains(pos)
                            || reserved.contains(pos)
                            || !level.ensureCanWrite(pos)
                            || !canReplace(level.getBlockState(pos))) {
                        continue;
                    }

                    candidates.add(pos);

                    double edgeRadius = radius - 1.2;

                    if (big && layer == radii.length - 1
                            && distanceSquared > edgeRadius * edgeRadius) {
                        bottomEdge.add(pos);
                    }
                }
            }
        }

        // Multi-source BFS preserves the legacy four-step canopy limit.
        // Only leaves connected through face-adjacent blocks are placed.
        Map<BlockPos, Integer> distances = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        for (BlockPos log : logs) {
            distances.put(log, 0);
            queue.addLast(log);
        }

        while (!queue.isEmpty()) {
            BlockPos current = queue.removeFirst();
            int distance = distances.get(current);

            if (distance >= 4) {
                continue;
            }

            for (Direction direction : ALL_DIRECTIONS) {
                BlockPos next = current.relative(direction);

                if (!candidates.contains(next)
                        || distances.containsKey(next)) {
                    continue;
                }

                int nextDistance = distance + 1;

                distances.put(next, nextDistance);
                queue.addLast(next);

                level.setBlock(
                        next,
                        leaves.setValue(LeavesBlock.DISTANCE, nextDistance),
                        FLAGS
                );
            }
        }

        if (big) {
            for (BlockPos edge : bottomEdge) {
                if (distances.containsKey(edge) && rand.nextInt(3) == 0) {
                    vine(level, rand, edge, centerX, centerZ, reserved);
                }
            }
        }
    }

    private static void vine(WorldGenLevel level, RandomSource rand,
                             BlockPos leaf, double centerX, double centerZ,
                             Set<BlockPos> reserved) {
        double dx = leaf.getX() + 0.5 - centerX;
        double dz = leaf.getZ() + 0.5 - centerZ;

        Direction outward;

        if (Math.abs(dx) >= Math.abs(dz)) {
            outward = dx >= 0 ? Direction.EAST : Direction.WEST;
        } else {
            outward = dz >= 0 ? Direction.SOUTH : Direction.NORTH;
        }

        BlockState vine = Blocks.VINE.defaultBlockState()
                .setValue(VineBlock.getPropertyForFace(
                        outward.getOpposite()), true);

        BlockPos start = leaf.relative(outward);
        int length = 2 + rand.nextInt(3);

        for (int i = 0; i < length; i++) {
            BlockPos pos = start.below(i);

            if (pos.getY() < level.getMinBuildHeight()
                    || reserved.contains(pos)
                    || !level.ensureCanWrite(pos)
                    || !level.isEmptyBlock(pos)) {
                break;
            }

            level.setBlock(pos, vine, FLAGS);
        }
    }

    private static List<CutSpot> findCutSpots(WorldGenLevel level,
                                              RandomSource rand,
                                              BlockPos origin,
                                              boolean big) {
        List<CutSpot> spots = new ArrayList<>();

        int width = big ? 2 : 1;
        int minHeight = big ? 2 : 1;
        int maxHeight = big ? 7 : 5;

        for (int dy = minHeight; dy <= maxHeight; dy++) {
            for (int dx = 0; dx < width; dx++) {
                for (int dz = 0; dz < width; dz++) {
                    BlockPos pos = origin.offset(dx, dy, dz);

                    List<Direction> faces = new ArrayList<>(4);

                    for (Direction face : SIDES) {
                        int adjacentX = dx + face.getStepX();
                        int adjacentZ = dz + face.getStepZ();

                        if (adjacentX >= 0 && adjacentX < width
                                && adjacentZ >= 0 && adjacentZ < width) {
                            continue;
                        }

                        if (level.isEmptyBlock(pos.relative(face))) {
                            faces.add(face);
                        }
                    }

                    if (!faces.isEmpty()) {
                        spots.add(new CutSpot(
                                pos, faces.get(rand.nextInt(faces.size()))
                        ));
                    }
                }
            }
        }

        // Fisher-Yates using the supplied world-generation RNG.
        for (int i = spots.size() - 1; i > 0; i--) {
            Collections.swap(spots, i, rand.nextInt(i + 1));
        }

        return spots;
    }

    private record CutSpot(BlockPos pos, Direction face) {
    }
}
