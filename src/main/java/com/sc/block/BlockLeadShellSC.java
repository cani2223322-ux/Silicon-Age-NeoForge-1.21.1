package com.sc.block;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.energy.GeneratorType;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Lead Block and Lead Glass with 1.7.10 canonical multiblock reactor integration:
 * - Right-clicking any shell block of a Tokamak XV (7x3x7) or Singular Reactor (7x5x7) opens its GUI.
 * - On the roof (y=+1) of a formed Tokamak XV ("Cryo-Station XV"), solid dynamic collision prevents
 *   players from walking through the 4 corner cryo heat-exchanger towers and the central magnetic crown ring.
 */
public class BlockLeadShellSC extends Block {

    private static final VoxelShape CRYO_TOWER_COLLISION = Shapes.or(
            Shapes.block(),
            Block.box(1.5D, 16.0D, 1.5D, 14.5D, 34.0D, 14.5D)
    );

    private static final VoxelShape CROWN_RING_COLLISION = Shapes.or(
            Shapes.block(),
            Block.box(1.0D, 16.0D, 1.0D, 15.0D, 29.0D, 15.0D)
    );

    private static final byte SHAPE_TOWER = 1;
    private static final byte SHAPE_CROWN = 2;

    /**
     * O(1) roof collision cache keyed by dimension + roof BlockPos.
     * Avoids scanning 50 block entities per collision query on every lead block in the world.
     */
    private static final Object ROOF_LOCK = new Object();
    private static final Map<ResourceKey<Level>, Map<BlockPos, Byte>> SERVER_ROOF_SHAPES = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<BlockPos, Byte>> CLIENT_ROOF_SHAPES = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<BlockPos, List<BlockPos>>> SERVER_BY_REACTOR = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<BlockPos, List<BlockPos>>> CLIENT_BY_REACTOR = new ConcurrentHashMap<>();
    private static final Set<BlockPos> ANY_ROOF_POS = ConcurrentHashMap.newKeySet();

    public static void updateReactorRoof(Level level, BlockPos center, GeneratorType type, boolean formed) {
        if (level == null || (type != GeneratorType.TOKAMAK_XV && type != GeneratorType.SINGULAR_REACTOR)) {
            return;
        }
        synchronized (ROOF_LOCK) {
            ResourceKey<Level> dim = level.dimension();
            var shapesMap = (level.isClientSide ? CLIENT_ROOF_SHAPES : SERVER_ROOF_SHAPES)
                    .computeIfAbsent(dim, k -> new ConcurrentHashMap<>());
            var byReactor = (level.isClientSide ? CLIENT_BY_REACTOR : SERVER_BY_REACTOR)
                    .computeIfAbsent(dim, k -> new ConcurrentHashMap<>());

            List<BlockPos> prev = byReactor.remove(center);
            if (prev != null) {
                for (BlockPos rp : prev) {
                    shapesMap.remove(rp);
                    if (!containsRoofAnywhere(rp)) ANY_ROOF_POS.remove(rp);
                }
            }
            if (!formed) return;

            int roofDy = type == GeneratorType.SINGULAR_REACTOR ? 2 : 1;
            List<BlockPos> added = new ArrayList<>(12);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    byte kind = 0;
                    if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                        kind = SHAPE_TOWER;
                    } else if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && (dx != 0 || dz != 0)) {
                        kind = SHAPE_CROWN;
                    }
                    if (kind != 0) {
                        BlockPos rp = center.offset(dx, roofDy, dz).immutable();
                        shapesMap.put(rp, kind);
                        ANY_ROOF_POS.add(rp);
                        added.add(rp);
                    }
                }
            }
            byReactor.put(center.immutable(), added);
        }
    }

    public static void removeReactorRoof(Level level, BlockPos center, GeneratorType type) {
        updateReactorRoof(level, center, type, false);
    }

    private static boolean containsRoofAnywhere(BlockPos rp) {
        for (var m : SERVER_ROOF_SHAPES.values()) if (m.containsKey(rp)) return true;
        for (var m : CLIENT_ROOF_SHAPES.values()) if (m.containsKey(rp)) return true;
        return false;
    }

    @EventBusSubscriber(modid = SiliconAgeMod.MODID)
    public static final class Events {
        @SubscribeEvent
        public static void onLevelUnload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof Level lvl) {
                synchronized (ROOF_LOCK) {
                    ResourceKey<Level> dim = lvl.dimension();
                    var map = (lvl.isClientSide ? CLIENT_ROOF_SHAPES : SERVER_ROOF_SHAPES).remove(dim);
                    (lvl.isClientSide ? CLIENT_BY_REACTOR : SERVER_BY_REACTOR).remove(dim);
                    if (map != null) {
                        for (BlockPos rp : map.keySet()) {
                            if (!containsRoofAnywhere(rp)) ANY_ROOF_POS.remove(rp);
                        }
                    }
                }
            }
        }

        @SubscribeEvent
        public static void onServerStopped(ServerStoppedEvent event) {
            synchronized (ROOF_LOCK) {
                SERVER_ROOF_SHAPES.clear();
                SERVER_BY_REACTOR.clear();
                ANY_ROOF_POS.clear();
                for (var m : CLIENT_ROOF_SHAPES.values()) ANY_ROOF_POS.addAll(m.keySet());
            }
        }
    }

    public BlockLeadShellSC(BlockBehaviour.Properties properties) {
        super(properties.dynamicShape());
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (ANY_ROOF_POS.isEmpty()) {
            return Shapes.block();
        }
        if (level instanceof Level lvl) {
            var map = (lvl.isClientSide ? CLIENT_ROOF_SHAPES : SERVER_ROOF_SHAPES).get(lvl.dimension());
            Byte kind = map == null ? null : map.get(pos);
            if (kind == null) return Shapes.block();
            return kind == SHAPE_TOWER ? CRYO_TOWER_COLLISION : CROWN_RING_COLLISION;
        }
        if (!ANY_ROOF_POS.contains(pos)) {
            return Shapes.block();
        }
        BlockEntityGeneratorSC xv = findFormedTokamakXvRoof(level, pos);
        if (xv != null) {
            int dx = pos.getX() - xv.getBlockPos().getX();
            int dz = pos.getZ() - xv.getBlockPos().getZ();
            if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                return CRYO_TOWER_COLLISION;
            }
            if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && (dx != 0 || dz != 0)) {
                return CROWN_RING_COLLISION;
            }
        }
        BlockEntityGeneratorSC sing = findFormedSingularRoof(level, pos);
        if (sing != null) {
            int dx = pos.getX() - sing.getBlockPos().getX();
            int dz = pos.getZ() - sing.getBlockPos().getZ();
            if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                return CRYO_TOWER_COLLISION;
            }
            if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && (dx != 0 || dz != 0)) {
                return CROWN_RING_COLLISION;
            }
        }
        return Shapes.block();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                Player player, BlockHitResult hit) {
        return openBigReactorIfPresent(level, pos, player);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            com.sc.blockentity.MultiblockReactorsSC.invalidateWallCache();
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!level.isClientSide && !state.is(next.getBlock())) {
            com.sc.blockentity.MultiblockReactorsSC.invalidateWallCache();
        }
        super.onRemove(state, level, pos, next, moving);
    }

    public static @Nullable BlockEntityGeneratorSC findFormedTokamakXvRoof(BlockGetter level, BlockPos roofPos) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos c = roofPos.offset(dx, -1, dz);
                if (level.getBlockEntity(c) instanceof BlockEntityGeneratorSC g
                        && g.getGeneratorType() == GeneratorType.TOKAMAK_XV
                        && g.isStructureValid()) {
                    return g;
                }
            }
        }
        return null;
    }

    public static @Nullable BlockEntityGeneratorSC findFormedSingularRoof(BlockGetter level, BlockPos roofPos) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos c = roofPos.offset(dx, -2, dz);
                if (level.getBlockEntity(c) instanceof BlockEntityGeneratorSC g
                        && g.getGeneratorType() == GeneratorType.SINGULAR_REACTOR
                        && g.isStructureValid()) {
                    return g;
                }
            }
        }
        return null;
    }

    public static @Nullable BlockEntityGeneratorSC findBigReactorContaining(Level level, BlockPos pos) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos c = pos.offset(dx, dy, dz);
                    if (!level.hasChunkAt(c)) continue;
                    if (level.getBlockEntity(c) instanceof BlockEntityGeneratorSC g) {
                        GeneratorType t = g.getGeneratorType();
                        if (t == GeneratorType.SINGULAR_REACTOR
                                || (t == GeneratorType.TOKAMAK_XV && Math.abs(dy) <= 1)) {
                            return g;
                        }
                    }
                }
            }
        }
        return null;
    }

    public static InteractionResult openBigReactorIfPresent(Level level, BlockPos pos, Player player) {
        BlockEntityGeneratorSC reactor = findBigReactorContaining(level, pos);
        if (reactor == null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp
                && reactor.getBlockState().getBlock() instanceof BlockGeneratorSC gb
                && gb.openMenu(sp, reactor)) {
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    public static class Glass extends TransparentBlock {
        public Glass(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                    Player player, BlockHitResult hit) {
            return openBigReactorIfPresent(level, pos, player);
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
            super.onPlace(state, level, pos, oldState, movedByPiston);
            if (!level.isClientSide && !state.is(oldState.getBlock())) {
                com.sc.blockentity.MultiblockReactorsSC.invalidateWallCache();
            }
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
            if (!level.isClientSide && !state.is(next.getBlock())) {
                com.sc.blockentity.MultiblockReactorsSC.invalidateWallCache();
            }
            super.onRemove(state, level, pos, next, moving);
        }
    }
}
