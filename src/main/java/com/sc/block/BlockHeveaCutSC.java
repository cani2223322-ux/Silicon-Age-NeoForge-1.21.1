package com.sc.block;

import java.util.function.Supplier;

import com.sc.item.ItemHeveaTapSC;
import com.sc.substrate.EmbassyWorldGenSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC;
import net.neoforged.neoforge.common.util.FakePlayer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

public class BlockHeveaCutSC extends Block {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty FRESH = BooleanProperty.create("fresh");
    public static final BooleanProperty BIG = BooleanProperty.create("big");

    public static final int REGROW_ODDS = 7;

    private final Supplier<? extends Item> latexItemSupplier;

    /**
     * Implemented by BlockLatexCupSC.
     * The receiver validates its orientation and available capacity.
     *
     * @return the amount of latex actually accepted, or zero
     */
    @FunctionalInterface
    public interface ILatexReceiver {

        int tryAddLatex(Level level, BlockPos cupPos, BlockState cupState,
                        Direction trunkFace, int amount);
    }

    public BlockHeveaCutSC(Supplier<? extends Item> latexItemSupplier,
                           BlockBehaviour.Properties properties) {
        super(properties.randomTicks());
        this.latexItemSupplier = latexItemSupplier;

        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(FRESH, true)
                .setValue(BIG, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FRESH, BIG);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level,
                              BlockPos pos, RandomSource random) {
        if (!state.getValue(FRESH)) {
            if (random.nextInt(REGROW_ODDS) == 0) {
                level.setBlock(pos, state.setValue(FRESH, true), Block.UPDATE_CLIENTS);
            }
            return;
        }

        Direction face = state.getValue(FACING);
        BlockPos cupPos = pos.relative(face);

        if (!level.hasChunkAt(cupPos)) {
            return;
        }

        BlockState cupState = level.getBlockState(cupPos);

        if (cupState.getBlock() instanceof ILatexReceiver cup
                && cup.tryAddLatex(level, cupPos, cupState, face,
                        computeYield(state, random)) > 0) {
            level.setBlock(pos, state.setValue(FRESH, false), Block.UPDATE_CLIENTS);
        }
    }

    /**
     * Normal tree: 1-3 latex.
     * Big tree: 2-4 latex.
     */
    public static int computeYield(BlockState state, RandomSource random) {
        return (state.getValue(BIG) ? 2 : 1) + random.nextInt(3);
    }

    /**
     * Shared server-side harvesting logic for taps and plantation controllers.
     */
    public static int harvest(Level level, BlockPos pos, RandomSource random) {
        if (level.isClientSide || !level.hasChunkAt(pos)) {
            return 0;
        }

        BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof BlockHeveaCutSC) || !state.getValue(FRESH)) {
            return 0;
        }

        if (!level.setBlock(pos, state.setValue(FRESH, false), Block.UPDATE_CLIENTS)) {
            return 0;
        }

        return computeYield(state, random);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state,
                                               Level level, BlockPos pos,
                                               Player player, InteractionHand hand,
                                               BlockHitResult hit) {
        Direction face = state.getValue(FACING);

        if (!(stack.getItem() instanceof ItemHeveaTapSC) || hit.getDirection() != face) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }

        if (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }

        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }

        if (level instanceof ServerLevel sl && (!player.isCreative() || player instanceof FakePlayer)) {
            if (EmbassyWorldGenSC.isInsideEmbassyCampus(sl, pos)
                    || SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.isProtected(sl, pos)
                    || BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isBlockChangeBlocked(sl, pos, player)) {
                return ItemInteractionResult.FAIL;
            }
        }

        int n = harvest(level, pos, level.random);

        if (n <= 0) {
            player.displayClientMessage(
                    Component.translatable("sc.hevea.msg.dry")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return ItemInteractionResult.CONSUME;
        }

        ItemEntity drop = new ItemEntity(
                level,
                pos.getX() + 0.5D + face.getStepX() * 0.7D,
                pos.getY() + 0.4D,
                pos.getZ() + 0.5D + face.getStepZ() * 0.7D,
                new ItemStack(latexItemSupplier.get(), n));

        drop.setDeltaMovement(
                face.getStepX() * 0.1D,
                0.1D,
                face.getStepZ() * 0.1D);

        level.addFreshEntity(drop);

        level.playSound(null, pos, SoundEvents.WOOD_HIT,
                SoundSource.BLOCKS, 0.6F, 1.4F);

        stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));

        return ItemInteractionResult.CONSUME;
    }

    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return 5;
    }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return 5;
    }
}
