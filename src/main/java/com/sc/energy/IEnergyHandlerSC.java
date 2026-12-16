package com.sc.energy;

import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/**
 * Native Silicon Age EU capability.
 *
 * All energy amounts are expressed as non-negative long values in EU.
 * Voltage is the rating of an individual packet.
 *
 * A null direction represents an unsided query.
 * Simulation must never modify state or trigger world effects.
 *
 * Implementations must invalidate block capabilities when exposed
 * handlers or connection modes change.
 */
public interface IEnergyHandlerSC {

    Tier getTier();

    default Tier inputTier() {
        return getTier();
    }

    default Tier outputTier() {
        return getTier();
    }

    default boolean acceptsAnyVoltage() {
        return false;
    }

    long getEnergyStored();

    long getMaxEnergyStored();

    boolean canConnectEnergy(@Nullable Direction side);

    boolean isEnergySource(@Nullable Direction side);

    boolean isEnergySink(@Nullable Direction side);

    /**
     * Returns the energy currently available for extraction.
     * Must return zero when effective power is off.
     */
    long offerableEnergy();

    /**
     * Returns the energy currently requested by this handler.
     * Must return zero when effective power is off.
     */
    long demandedEnergy();

    /**
     * Returns the extracted amount in the range [0, maxAmount].
     * Returns zero for non-positive requests or disabled output.
     * Simulation must leave stored energy unchanged.
     */
    long extractEnergy(long maxAmount, boolean simulate);

    /**
     * Returns the accepted amount in the range [0, amount].
     *
     * Required validation order:
     * 1. Reject disabled effective power before any voltage check.
     * 2. Reject invalid amounts, voltages and unavailable input sides.
     * 3. Check raw packet voltage against the permitted input voltage.
     * 4. Apply available capacity and transfer limits.
     *
     * Overvoltage must never trigger destructive effects during simulation.
     * Rejected packets return zero.
     *
     * @param from receiving face, or null for an unsided operation
     * @param voltage individual packet voltage
     * @param amount offered energy in EU
     * @param simulate whether to perform a read-only transfer query
     */
    long receiveEnergy(
            @Nullable Direction from,
            int voltage,
            long amount,
            boolean simulate
    );

    /**
     * Called for an actual overvoltage event on an enabled receiver.
     * Implementations may provide machine-specific failure behavior.
     */
    default void onOvervoltage(Tier packetTier) {
    }
}
