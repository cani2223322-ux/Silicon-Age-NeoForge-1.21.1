package com.sc.block;

import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.capability.SCCapabilities;
import com.sc.energy.Tier;
import com.sc.radiation.RadiationSC;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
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
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public class BlockShowerSC extends Block implements EntityBlock {

    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private final Supplier<BlockEntityType<ShowerBlockEntity>> beTypeSupplier;

    public BlockShowerSC(BlockBehaviour.Properties props,
            Supplier<BlockEntityType<ShowerBlockEntity>> beTypeSupplier) {
        super(props);
        this.beTypeSupplier = beTypeSupplier;
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    public ShowerBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ShowerBlockEntity(beTypeSupplier.get(), pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != beTypeSupplier.get()) {
            return null;
        }
        return (world, pos, current, entity) -> {
            if (entity instanceof ShowerBlockEntity be) {
                be.serverTick(world, pos, current);
            }
        };
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
            @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide
                && level.getBlockEntity(pos) instanceof ShowerBlockEntity be) {
            be.applyPlacedFromItem(stack);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos,
            BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof ShowerBlockEntity be) {
            ItemStack battery = be.batteryInv.extractItem(0, Integer.MAX_VALUE, false);
            if (!battery.isEmpty()) {
                Containers.dropItemStack(level, pos.getX() + 0.5,
                        pos.getY() + 0.5, pos.getZ() + 0.5, battery);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state,
            Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide) {
            return FluidUtil.getFluidHandler(stack).isPresent()
                    ? ItemInteractionResult.SUCCESS
                    : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (FluidUtil.interactWithFluidHandler(
                player, hand, level, pos, hit.getDirection())) {
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level,
            BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide
                && level.getBlockEntity(pos) instanceof ShowerBlockEntity be) {
            player.displayClientMessage(Component.literal(
                    "Вода: " + be.waterTank.getFluidAmount() + "/"
                            + be.waterTank.getCapacity() + " mB | Энергия: "
                            + be.getEnergyStored() + "/"
                            + be.getMaxEnergyStored() + " EU"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static class ShowerBlockEntity extends BlockEntityEnergyBase {

        public static final int TANK_CAPACITY = 8_000;
        public static final long EU_PER_TICK = 60L;
        public static final int WATER_PER_TICK = 10;
        public static final float DOSE_PER_SEC = 2.0F;

        private int washTicks;

        private final FluidTank waterTank = new FluidTank(
                TANK_CAPACITY, fluid -> fluid.getFluid() == Fluids.WATER) {
            @Override
            protected void onContentsChanged() {
                setChanged();
            }
        };

        private final ItemStackHandler batteryInv = new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return stack.getCapability(SCCapabilities.EU_ITEM) != null;
            }

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }

            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };

        public ShowerBlockEntity(BlockEntityType<?> type,
                BlockPos pos, BlockState state) {
            super(type, pos, state, Tier.MV, 4);
            this.powerOn = false;
        }

        @Override
        public boolean isEnergySink(@Nullable Direction side) {
            return true;
        }

        @Override
        public boolean isEnergySource(@Nullable Direction side) {
            return false;
        }

        public FluidTank getWaterTank() {
            return waterTank;
        }

        public ItemStackHandler getBatteryInventory() {
            return batteryInv;
        }

        private void dischargeBattery() {
            long space = getMaxEnergyStored() - energyStored;
            ItemStack stack = batteryInv.getStackInSlot(0);
            if (space <= 0L || stack.isEmpty()) {
                return;
            }

            var cap = stack.getCapability(SCCapabilities.EU_ITEM);
            if (cap != null) {
                Tier targetTier = inputTier();
                long discharged = cap.discharge(stack,
                        Math.min(space, targetTier.getVoltage()), targetTier, false);
                addEnergyInternal(discharged);
            }
        }

        private int idleScanCooldown;

        public void serverTick(Level level, BlockPos pos, BlockState state) {
            dischargeBattery();

            boolean active = false;
            if (isEffectivePowerOn() && energyStored >= EU_PER_TICK
                    && waterTank.getFluidAmount() >= WATER_PER_TICK) {
                if (idleScanCooldown > 0) {
                    idleScanCooldown--;
                } else {
                    AABB area = new AABB(
                            pos.getX() + 0.05, pos.getY() + 1.0, pos.getZ() + 0.05,
                            pos.getX() + 0.95, pos.getY() + 2.0, pos.getZ() + 0.95);

                    List<Player> players = level.getEntitiesOfClass(Player.class,
                            area, p -> RadiationSC.doseOf(p) > 0.0F);

                    if (!players.isEmpty()) {
                        active = true;
                        consumeEnergyInternal(EU_PER_TICK);
                        waterTank.drain(WATER_PER_TICK,
                                IFluidHandler.FluidAction.EXECUTE);

                        if (++washTicks >= 20) {
                            washTicks = 0;
                            for (Player p : players) {
                                RadiationSC.setDose(p, Math.max(0.0F,
                                        RadiationSC.doseOf(p) - DOSE_PER_SEC));
                                p.clearFire();
                            }
                        }
                    } else {
                        idleScanCooldown = 4;
                    }
                }
            }

            if (!active && washTicks != 0) {
                washTicks = 0;
                setChanged();
            }

            if (state.getValue(LIT) != active) {
                level.setBlock(pos, state.setValue(LIT, active), Block.UPDATE_ALL);
            }
        }

        @Override
        protected FluidStack exportSavedTank1() {
            return waterTank.getFluid().copy();
        }

        @Override
        protected void importSavedTanks(FluidStack tank1, FluidStack tank2) {
            waterTank.setFluid(FluidStack.EMPTY);
            if (!tank1.isEmpty()) {
                waterTank.fill(tank1, IFluidHandler.FluidAction.EXECUTE);
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag,
                HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("WaterTank", waterTank.writeToNBT(registries, new CompoundTag()));
            tag.put("Battery", batteryInv.serializeNBT(registries));
            tag.putInt("WashTicks", washTicks);
        }

        @Override
        protected void loadAdditional(CompoundTag tag,
                HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            waterTank.setFluid(FluidStack.EMPTY);
            if (tag.contains("WaterTank")) {
                waterTank.readFromNBT(registries, tag.getCompound("WaterTank"));
                importSavedTanks(waterTank.getFluid().copy(), FluidStack.EMPTY);
            }
            if (tag.contains("Battery")) {
                BlockEntityEnergyBase.deserializeFixedInventory(batteryInv, registries, tag.getCompound("Battery"));
            } else {
                batteryInv.setStackInSlot(0, ItemStack.EMPTY);
            }
            washTicks = Math.clamp(tag.getInt("WashTicks"), 0, 19);
        }
    }
}
