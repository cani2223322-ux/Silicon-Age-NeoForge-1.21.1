package com.sc.block;

import com.sc.blockentity.BlockEntityDisposalTankSC;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;

public class BlockDisposalTankSC extends Block implements EntityBlock {

    private final Supplier<BlockEntityType<BlockEntityDisposalTankSC>> beTypeSupplier;

    public BlockDisposalTankSC(
            Supplier<BlockEntityType<BlockEntityDisposalTankSC>> beTypeSupplier,
            BlockBehaviour.Properties properties
    ) {
        super(properties);
        this.beTypeSupplier = Objects.requireNonNull(beTypeSupplier);
    }

    @Override
    public BlockEntityDisposalTankSC newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityDisposalTankSC(beTypeSupplier.get(), pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit
    ) {
        if (stack.isEmpty()
                || FluidUtil.getFluidHandler(stack.copyWithCount(1)).isEmpty()
                || !(level.getBlockEntity(pos) instanceof BlockEntityDisposalTankSC tank)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (!level.isClientSide) {
            FluidUtil.interactWithFluidHandler(
                    player, hand, tank.getFluidHandler()
            );
        }

        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
