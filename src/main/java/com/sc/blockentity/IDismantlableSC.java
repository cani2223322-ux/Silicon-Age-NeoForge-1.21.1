package com.sc.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public interface IDismantlableSC {

    default boolean canDismantle(@Nullable Player player) {
        return true;
    }

    ItemStack createDismantledStack();

    default void dropLooseWorkingInventory(Level level, BlockPos pos) {
    }
}
