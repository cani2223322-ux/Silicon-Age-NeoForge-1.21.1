package com.sc.energy;

import net.minecraft.world.item.ItemStack;

/**
 * Native Silicon Age EU item capability.
 *
 * Energy belongs to the supplied ItemStack and must be persisted
 * through immutable, synchronized data components.
 *
 * Implementations must never retain mutable per-stack energy
 * in singleton Item instances.
 */
public interface IEnergyItemSC {

    Tier getTier(ItemStack stack);

    long getEnergy(ItemStack stack);

    long getMaxEnergy(ItemStack stack);

    /**
     * Returns the amount of EU accepted by the item.
     *
     * Rejects non-positive requests and incompatible charger tiers.
     * The result must not exceed maxReceive or available capacity.
     * Simulation must not modify the stack or its components.
     */
    long charge(
            ItemStack stack,
            long maxReceive,
            Tier chargerTier,
            boolean simulate
    );

    /**
     * Returns the amount of EU supplied by the item.
     *
     * Rejects non-positive requests and incompatible target tiers.
     * The result must not exceed maxExtract or stored energy.
     * Simulation must not modify the stack or its components.
     */
    long discharge(
            ItemStack stack,
            long maxExtract,
            Tier targetTier,
            boolean simulate
    );
}
