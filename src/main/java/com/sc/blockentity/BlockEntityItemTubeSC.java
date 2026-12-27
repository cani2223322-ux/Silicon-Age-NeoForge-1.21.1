package com.sc.blockentity;

import com.sc.block.BlockItemTubeSC;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.ConduitMode;
import com.sc.logistics.ITubeNodeSC;
import com.sc.logistics.LogisticsRouterSC;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.Objects;

public class BlockEntityItemTubeSC extends BlockEntityBaseSC implements ITubeNodeSC {

    private static final Direction[] DIRECTIONS = Direction.values();

    private final ConduitMode[] modes = new ConduitMode[6];

    private int rrCounter;
    private final int[] idleCooldown = new int[6];

    public BlockEntityItemTubeSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(type, pos, state);
        Arrays.fill(modes, ConduitMode.NORMAL);
    }

    @Override
    public boolean hasTube() {
        return true;
    }

    @Override
    public ConduitMode getTubeMode(Direction side) {
        return modes[side.ordinal()];
    }

    public void setTubeMode(Direction side, ConduitMode mode) {
        Objects.requireNonNull(mode);

        if (getTubeMode(side) == mode) {
            return;
        }

        modes[side.ordinal()] = mode;
        Arrays.fill(idleCooldown, 0);

        if (level instanceof ServerLevel sl) {
            sl.invalidateCapabilities(worldPosition);
            BlockItemTubeSC.refreshConnections(sl, worldPosition);
            sl.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }

        markDirtyAndSync();
    }

    public ConduitMode cycleTubeMode(Direction side, boolean hasBlockTarget) {
        ConduitMode next = getTubeMode(side).next(ConduitKind.TUBE, hasBlockTarget);
        setTubeMode(side, next);
        return next;
    }

    public static void serverTick(
            Level level,
            BlockPos pos,
            BlockState state,
            BlockEntityItemTubeSC be
    ) {
        if (!(level instanceof ServerLevel sl) || be.isRemoved()) {
            return;
        }
        for (Direction dir : DIRECTIONS) {
            int d = dir.ordinal();
            if (!be.getTubeMode(dir).extracts(ConduitKind.TUBE)) {
                be.idleCooldown[d] = 0;
                continue;
            }
            if (be.idleCooldown[d] > 0) {
                be.idleCooldown[d]--;
                continue;
            }
            int moved = LogisticsRouterSC.routeItemsFrom(
                    sl, pos, be, dir, 4, null, be.rrCounter++
            );
            if (moved == 0) {
                be.idleCooldown[d] = 4;
            }
        }
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);

        for (Direction dir : DIRECTIONS) {
            tag.putString("Mode_" + dir.getName(), getTubeMode(dir).name());
        }
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);

        Arrays.fill(modes, ConduitMode.NORMAL);

        for (Direction dir : DIRECTIONS) {
            String name = tag.getString("Mode_" + dir.getName());

            for (ConduitMode mode : ConduitMode.values()) {
                if (mode.name().equals(name)) {
                    modes[dir.ordinal()] = mode;
                    break;
                }
            }
        }
    }
}
