package com.sc.logistics;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

public interface ITubeNodeSC {

    boolean hasTube();

    ConduitMode getTubeMode(Direction side);

    default boolean canTubeConnect(Direction side) {
        return hasTube() && getTubeMode(side).isConnected();
    }

    default boolean allowsTubeItem(Direction side, ItemStack stack) {
        return true;
    }
}
