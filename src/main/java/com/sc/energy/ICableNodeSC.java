package com.sc.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Passive cable node used by the iterative EnergyNetSC traversal.
 */
public interface ICableNodeSC {

    CableType getCableType();

    BlockPos getCablePos();

    /**
     * Returns whether this cable permits a connection on the given face.
     * Connection checks must not force chunk loading.
     */
    boolean canCableConnect(Direction side);

    /**
     * Handles an actual cable failure on the logical server.
     * Never invoke during transfer simulation.
     */
    void burnOutCable(String reason);
}
