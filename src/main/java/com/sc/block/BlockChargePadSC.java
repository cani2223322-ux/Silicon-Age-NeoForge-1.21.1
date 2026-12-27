package com.sc.block;

import com.sc.blockentity.BlockEntityChargePadSC;
import com.sc.blockentity.BlockEntityEnergyStorageSC;
import com.sc.energy.Tier;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class BlockChargePadSC extends BlockEnergyStorageSC {

    public static final DirectionProperty FACING =
            BlockStateProperties.HORIZONTAL_FACING;

    public static final BooleanProperty ACTIVE =
            BooleanProperty.create("active");

    public BlockChargePadSC(
            Tier tier,
            Supplier<? extends BlockEntityType<
                    ? extends BlockEntityChargePadSC>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, BlockEntityEnergyStorageSC> menuOpener,
            BlockBehaviour.Properties properties
    ) {
        super(tier, beTypeSupplier, menuOpener, properties);

        registerDefaultState(
                stateDefinition.any()
                        .setValue(FACING, Direction.NORTH)
                        .setValue(ACTIVE, false)
        );
    }

    @Override
    protected DirectionProperty facingProperty() {
        return FACING;
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(FACING, ACTIVE);
    }

    @Override
    protected Direction placeFacing(BlockPlaceContext context) {
        return context.getHorizontalDirection().getOpposite();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, placeFacing(context))
                .setValue(ACTIVE, false);
    }

    @Override
    public BlockEntityChargePadSC newBlockEntity(
            BlockPos pos,
            BlockState state
    ) {
        return new BlockEntityChargePadSC(
                beTypeSupplier.get(),
                pos,
                state,
                tier
        );
    }

    @Override
    public void setPlacedBy(
            Level level,
            BlockPos pos,
            BlockState state,
            @Nullable LivingEntity placer,
            ItemStack stack
    ) {
        super.setPlacedBy(level, pos, state, placer, stack);

        if (!level.isClientSide
                && placer instanceof Player player
                && level.getBlockEntity(pos) instanceof BlockEntityChargePadSC pad) {
            pad.setOwner(player);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (!level.isClientSide
                && level.getBlockEntity(pos) instanceof BlockEntityChargePadSC pad
                && !pad.canAccessGui(player)) {
            player.displayClientMessage(
                    Component.literal("Зарядная плита: доступ только для владельца")
                            .withStyle(ChatFormatting.RED),
                    true
            );
            return InteractionResult.FAIL;
        }
        return super.useWithoutItem(state, level, pos, player, hitResult);
    }
}
