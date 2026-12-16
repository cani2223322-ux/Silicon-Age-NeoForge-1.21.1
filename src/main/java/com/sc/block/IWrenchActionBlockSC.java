package com.sc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Optional hook for blocks that react to a non-sneaking wrench click
 * (e.g. 6-way facing selection, transformer step-up toggle, extra output faces, or port IN/OUT toggle).
 */
public interface IWrenchActionBlockSC {

    boolean onWrenchUse(
            BlockState state,
            Level level,
            BlockPos pos,
            @Nullable Player player,
            Direction clickedFace
    );
}
