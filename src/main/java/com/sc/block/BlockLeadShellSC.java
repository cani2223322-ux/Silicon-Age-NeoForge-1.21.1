package com.sc.block;

import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.energy.GeneratorType;
import net.minecraft.core.BlockPos;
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

    public BlockLeadShellSC(BlockBehaviour.Properties properties) {
        super(properties.dynamicShape());
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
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
        return super.getCollisionShape(state, level, pos, ctx);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                Player player, BlockHitResult hit) {
        return openBigReactorIfPresent(level, pos, player);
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
    }
}
