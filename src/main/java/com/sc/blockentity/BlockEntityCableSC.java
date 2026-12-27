package com.sc.blockentity;

import com.sc.block.BlockCableSC;
import com.sc.energy.CableType;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.ICableNodeSC;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class BlockEntityCableSC extends BlockEntityBaseSC implements ICableNodeSC {

    private static final String TAG_BLOCKED_SIDES = "BlockedSides";
    private static final int ALL_SIDES_MASK = 0x3F;

    private int blockedSidesMask;

    public BlockEntityCableSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(type, pos, state);
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);
        tag.putInt(TAG_BLOCKED_SIDES, blockedSidesMask & ALL_SIDES_MASK);
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);
        blockedSidesMask = tag.getInt(TAG_BLOCKED_SIDES) & ALL_SIDES_MASK;
    }

    @Override
    public void onLoad() {
        super.onLoad();

        if (level instanceof ServerLevel) {
            EnergyNetSC.instance().addNode(level, worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel) {
            EnergyNetSC.instance().removeNode(level, worldPosition);
        }

        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (level instanceof ServerLevel) {
            EnergyNetSC.instance().removeNode(level, worldPosition);
        }

        super.onChunkUnloaded();
    }

    @Override
    public CableType getCableType() {
        return getBlockState().getBlock() instanceof BlockCableSC c
                ? c.getCableType()
                : CableType.COPPER_INSULATED;
    }

    @Override
    public BlockPos getCablePos() {
        return worldPosition;
    }

    @Override
    public boolean canCableConnect(Direction side) {
        return (blockedSidesMask & (1 << side.ordinal())) == 0;
    }

    public boolean isSideBlocked(Direction side) {
        return (blockedSidesMask & (1 << side.ordinal())) != 0;
    }

    public int getBlockedSidesMask() {
        return blockedSidesMask;
    }

    public void toggleSideBlocked(Direction side) {
        blockedSidesMask ^= 1 << side.ordinal();

        if (level != null) {
            level.invalidateCapabilities(worldPosition);

            if (!level.isClientSide) {
                EnergyNetSC.instance().invalidate(level);
            }
        }

        markDirtyAndSync();
    }

    @Override
    public void burnOutCable(String reason) {
        if (!(level instanceof ServerLevel sl)
                || isRemoved()
                || !sl.hasChunkAt(worldPosition)
                || sl.getBlockEntity(worldPosition) != this) {
            return;
        }

        if (sl.setBlock(
                worldPosition,
                Blocks.AIR.defaultBlockState(),
                Block.UPDATE_ALL
        )) {
            sl.sendParticles(
                    ParticleTypes.LARGE_SMOKE,
                    worldPosition.getX() + 0.5,
                    worldPosition.getY() + 0.5,
                    worldPosition.getZ() + 0.5,
                    12,
                    0.2,
                    0.2,
                    0.2,
                    0.03
            );
        }
    }
}
