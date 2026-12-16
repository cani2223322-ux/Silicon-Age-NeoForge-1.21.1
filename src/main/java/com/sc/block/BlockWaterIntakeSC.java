package com.sc.block;

import com.sc.blockentity.BlockEntityWaterIntakeSC;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

public class BlockWaterIntakeSC extends Block implements EntityBlock {

    private final Supplier<BlockEntityType<BlockEntityWaterIntakeSC>> beTypeSupplier;

    public BlockWaterIntakeSC(
            Supplier<BlockEntityType<BlockEntityWaterIntakeSC>> beTypeSupplier,
            BlockBehaviour.Properties properties
    ) {
        super(properties);
        this.beTypeSupplier = Objects.requireNonNull(beTypeSupplier);
    }

    @Override
    public BlockEntityWaterIntakeSC newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityWaterIntakeSC(beTypeSupplier.get(), pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type
    ) {
        if (level.isClientSide || type != beTypeSupplier.get()) {
            return null;
        }

        return (lvl, pos, st, be) -> {
            if (be instanceof BlockEntityWaterIntakeSC intake) {
                BlockEntityWaterIntakeSC.serverTick(lvl, pos, st, intake);
            }
        };
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit
    ) {
        if (!stack.is(Items.BUCKET)
                || !(level.getBlockEntity(pos) instanceof BlockEntityWaterIntakeSC intake)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (!level.isClientSide) {
            FluidUtil.interactWithFluidHandler(
                    player, hand, intake.getFluidHandler()
            );
        }

        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
