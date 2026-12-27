package com.sc.block;

import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.blockentity.BlockEntityEnergyBankPortSC;
import com.sc.energy.EnergyBankMathSC;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.Tier;
import com.sc.item.ItemWrenchSC;
import com.sc.tag.SCTags;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class BlockEnergyBankPortSC extends Block
        implements EntityBlock,
        IWrenchActionBlockSC,
        EnergyBankMathSC.IEnergyBankBlock {

    public static final BooleanProperty OUT = BooleanProperty.create("out");

    private final Tier tier;

    private final Supplier<BlockEntityType<BlockEntityEnergyBankPortSC>>
            beTypeSupplier;

    public BlockEnergyBankPortSC(
            Tier tier,
            Supplier<BlockEntityType<BlockEntityEnergyBankPortSC>> beTypeSupplier,
            BlockBehaviour.Properties properties
    ) {
        super(properties);

        this.tier = tier;
        this.beTypeSupplier = beTypeSupplier;

        registerDefaultState(
                stateDefinition.any().setValue(OUT, false)
        );
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(OUT);
    }

    public Tier getTier() {
        return tier;
    }

    @Override
    public int getBankKind() {
        return EnergyBankMathSC.K_PORT_FIRST + tier.ordinal();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityEnergyBankPortSC(
                beTypeSupplier.get(),
                pos,
                state
        );
    }

    private static void invalidatePort(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }

        level.invalidateCapabilities(pos);
        EnergyNetSC.instance().invalidate(level);
        EnergyBankMathSC.notifyChanged(level, pos);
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

        if (level.isClientSide) {
            return;
        }

        if (level.getBlockEntity(pos)
                instanceof BlockEntityEnergyBankPortSC be) {
            be.applyPlacedFromItem(stack);

            if (be.getSavedPortOut() && !state.getValue(OUT)) {
                level.setBlock(
                        pos,
                        state.setValue(OUT, true),
                        Block.UPDATE_ALL
                );
            }

            invalidatePort(level, pos);
        }
    }

    @Override
    public boolean onWrenchUse(
            BlockState state,
            Level level,
            BlockPos pos,
            @Nullable Player player,
            Direction clickedFace
    ) {
        if (level.isClientSide) {
            return true;
        }

        boolean out = !state.getValue(OUT);

        level.setBlock(
                pos,
                state.setValue(OUT, out),
                Block.UPDATE_ALL
        );

        invalidatePort(level, pos);

        if (player != null) {
            player.displayClientMessage(
                    Component.translatable(
                            out ? "sc.bank.port.out" : "sc.bank.port.in"
                    ),
                    true
            );
        }

        return true;
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hitResult
    ) {
        if (stack.getItem() instanceof ItemWrenchSC) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }

        if (stack.is(SCTags.WRENCHES)) {
            if (player.isShiftKeyDown()) {
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide && !ItemWrenchSC.canModifyBlock(level, pos, state, player, false)) {
                return ItemInteractionResult.FAIL;
            }

            if (onWrenchUse(
                    state,
                    level,
                    pos,
                    player,
                    hitResult.getDirection()
            )) {
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }

        return super.useItemOn(
                stack,
                state,
                level,
                pos,
                player,
                hand,
                hitResult
        );
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hit
    ) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        var ctrl = BlockEntityEnergyBankControllerSC.findFormedControllerContaining(level, pos);
        if (ctrl == null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        var opener = BlockEnergyBankControllerSC.menuOpener;
        if (opener != null && player instanceof ServerPlayer sp) {
            opener.accept(sp, ctrl);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void neighborChanged(
            BlockState state,
            Level level,
            BlockPos pos,
            Block neighborBlock,
            BlockPos neighborPos,
            boolean movedByPiston
    ) {
        super.neighborChanged(
                state,
                level,
                pos,
                neighborBlock,
                neighborPos,
                movedByPiston
        );

        invalidatePort(level, pos);
    }

    @Override
    public void onPlace(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState oldState,
            boolean movedByPiston
    ) {
        super.onPlace(state, level, pos, oldState, movedByPiston);

        if (!oldState.is(this)) {
            invalidatePort(level, pos);
        }
    }

    @Override
    public void onRemove(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState newState,
            boolean movedByPiston
    ) {
        super.onRemove(state, level, pos, newState, movedByPiston);

        if (!newState.is(this)) {
            invalidatePort(level, pos);
        }
    }
}
