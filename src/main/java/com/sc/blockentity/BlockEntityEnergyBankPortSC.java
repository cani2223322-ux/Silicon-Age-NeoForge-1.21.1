package com.sc.blockentity;

import com.sc.block.BlockEnergyBankPortSC;
import com.sc.energy.EnergyBankMathSC;
import com.sc.energy.Tier;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class BlockEntityEnergyBankPortSC extends BlockEntityEnergyBase
        implements EnergyBankMathSC.IBankPortAccess {

    private static final String TAG_CONTROLLER = "BankController";
    private static final String TAG_PORT_OUT = "PortOut";

    @Nullable
    private BlockPos controllerPos;

    private boolean savedPortOut;

    public BlockEntityEnergyBankPortSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(
                type,
                pos,
                state,
                state.getBlock() instanceof BlockEnergyBankPortSC b
                        ? b.getTier()
                        : Tier.LV,
                0
        );
        this.powerOn = true;
    }

    @Override
    protected long baseEnergyBuffer() {
        return EnergyBankMathSC.portRate(baseTier) * 2L;
    }

    @Override
    protected int packetsPerTick() {
        return EnergyBankMathSC.PORT_AMPS;
    }

    @Override
    public Tier getPortTier() {
        return baseTier;
    }

    @Override
    public boolean isOut() {
        BlockState state = getBlockState();

        return state.hasProperty(BlockEnergyBankPortSC.OUT)
                && state.getValue(BlockEnergyBankPortSC.OUT);
    }

    @Override
    public boolean canConnectEnergy(@Nullable Direction side) {
        if (side == null || level == null) {
            return true;
        }

        BlockPos neighbor = worldPosition.relative(side);

        if (!level.hasChunkAt(neighbor)) {
            return false;
        }

        return !(level.getBlockState(neighbor).getBlock()
                instanceof EnergyBankMathSC.IEnergyBankBlock);
    }

    @Override
    public boolean isEnergySink(@Nullable Direction side) {
        return !isOut() && (side == null || canConnectEnergy(side));
    }

    @Override
    public boolean isEnergySource(@Nullable Direction side) {
        return isOut() && (side == null || canConnectEnergy(side));
    }

    @Override
    public long getPortEnergy() {
        return energyStored;
    }

    @Override
    public long getPortRoom() {
        return Math.max(0L, getMaxEnergyStored() - energyStored);
    }

    @Override
    public long bankPut(long eu) {
        return addEnergyInternal(eu);
    }

    @Override
    public long bankTake(long eu) {
        return consumeEnergyInternal(eu);
    }

    @Override
    public void bindController(@Nullable BlockPos controllerPos) {
        if (Objects.equals(this.controllerPos, controllerPos)) {
            return;
        }

        this.controllerPos = controllerPos == null
                ? null
                : controllerPos.immutable();

        setChanged();
    }

    @Nullable
    public BlockPos getControllerPos() {
        return controllerPos;
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);

        if (controllerPos != null) {
            tag.putLong(TAG_CONTROLLER, controllerPos.asLong());
        }
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);

        if (!tag.contains("PowerOn")) {
            this.powerOn = true;
        }

        controllerPos = tag.contains(TAG_CONTROLLER, Tag.TAG_LONG)
                ? BlockPos.of(tag.getLong(TAG_CONTROLLER))
                : null;
    }

    @Override
    protected void writeSavedExtra(CompoundTag tag) {
        super.writeSavedExtra(tag);
        tag.putBoolean(TAG_PORT_OUT, isOut());
    }

    @Override
    protected void readSavedExtra(CompoundTag tag) {
        super.readSavedExtra(tag);
        savedPortOut = tag.getBoolean(TAG_PORT_OUT);
    }

    public boolean getSavedPortOut() {
        return savedPortOut;
    }

    @Override
    public void applyPlacedFromItem(ItemStack stack) {
        savedPortOut = false;

        super.applyPlacedFromItem(stack);

        // Bank ports have no GUI power button.
        this.powerOn = true;
        markDirtyAndSync();
    }
}
