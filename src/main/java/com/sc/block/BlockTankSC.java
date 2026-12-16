package com.sc.block;

import com.sc.blockentity.BlockEntityTankSC;
import com.sc.component.SCDataComponents;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

public class BlockTankSC extends Block implements EntityBlock {

    public enum TankTier {
        STEEL("tank_steel", 8_000),
        TITANIUM("tank_titanium", 32_000),
        TUNGSTEN("tank_tungsten", 128_000),
        SUPERCONDUCTOR("tank_superconductor", 512_000),
        SINGULAR("tank_singular", 2_048_000);

        private final String id;
        private final int capacityMb;

        TankTier(String id, int capacityMb) {
            this.id = id;
            this.capacityMb = capacityMb;
        }

        public String id() {
            return id;
        }

        public int capacityMb() {
            return capacityMb;
        }
    }

    private final TankTier tankTier;
    private final Supplier<BlockEntityType<BlockEntityTankSC>> beTypeSupplier;

    public BlockTankSC(
            TankTier tankTier,
            Supplier<BlockEntityType<BlockEntityTankSC>> beTypeSupplier,
            BlockBehaviour.Properties properties
    ) {
        super(properties);
        this.tankTier = Objects.requireNonNull(tankTier);
        this.beTypeSupplier = Objects.requireNonNull(beTypeSupplier);
    }

    public TankTier getTankTier() {
        return tankTier;
    }

    @Override
    public BlockEntityTankSC newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityTankSC(beTypeSupplier.get(), pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> type
    ) {
        if (level.isClientSide) {
            return null;
        }

        return (lvl, pos, st, be) -> {
            if (be instanceof BlockEntityTankSC tank) {
                BlockEntityTankSC.serverTick(lvl, pos, st, tank);
            }
        };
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

        if (level.getBlockEntity(pos) instanceof BlockEntityTankSC tank) {
            tank.applyPlacedFromItem(stack);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit
    ) {
        if (!stack.isEmpty()
                && FluidUtil.getFluidHandler(stack.copyWithCount(1)).isPresent()) {
            if (!level.isClientSide) {
                FluidUtil.interactWithFluidHandler(
                        player,
                        hand,
                        level,
                        pos,
                        hit.getDirection()
                );
            }

            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hit
    ) {
        if (player.isShiftKeyDown()
                && level.getBlockEntity(pos) instanceof BlockEntityTankSC tank) {
            if (!level.isClientSide) {
                tank.setAutoOutput(!tank.isAutoOutput());

                player.displayClientMessage(
                        Component.translatable(
                                tank.isAutoOutput()
                                        ? "sc.tank.output.on"
                                        : "sc.tank.output.off"
                        ),
                        true
                );
            }

            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return InteractionResult.PASS;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(
            BlockState state,
            Level level,
            BlockPos pos
    ) {
        return level.getBlockEntity(pos) instanceof BlockEntityTankSC tank
                ? tank.comparatorLevel()
                : 0;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext ctx,
            List<Component> tooltip,
            TooltipFlag flag
    ) {
        super.appendHoverText(stack, ctx, tooltip, flag);

        if (!stack.has(SCDataComponents.SAVED_MACHINE.get())) {
            return;
        }

        SCDataComponents.SavedMachineData data = stack.getOrDefault(
                SCDataComponents.SAVED_MACHINE.get(),
                SCDataComponents.SavedMachineData.EMPTY
        );

        FluidStack fluid = data.copyTank1();

        if (!fluid.isEmpty()) {
            tooltip.add(fluid.getHoverName());
            tooltip.add(Component.literal(
                    fluid.getAmount() + " / " + tankTier.capacityMb() + " mB"
            ));
        }
    }
}
