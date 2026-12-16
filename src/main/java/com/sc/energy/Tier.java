package com.sc.energy;

import org.jetbrains.annotations.Nullable;

public enum Tier {
    LV(32, 3200L),
    MV(128, 12800L),
    HV(512, 51200L),
    EV(2048, 204800L),
    IV(8192, 819200L),
    QV(16384, 1638400L),
    XV(32768, 3276800L),
    SV(131072, 13107200L);

    private static final Tier[] VALUES = values();

    private final int voltage;
    private final long buffer;

    Tier(int voltage, long buffer) {
        this.voltage = voltage;
        this.buffer = buffer;
    }

    public int getVoltage() {
        return voltage;
    }

    public long getBuffer() {
        return buffer;
    }

    public int excessTiersOf(Tier other) {
        return Math.max(0, other.ordinal() - ordinal());
    }

    public static Tier max() {
        return VALUES[VALUES.length - 1];
    }

    public static Tier byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }

    public Tier up() {
        return byOrdinal(ordinal() + 1);
    }

    /**
     * Ordinary transformer upgrades cannot raise output above XV.
     * Native SV sources retain their original tier.
     */
    public static Tier outputRaiseCeiling() {
        return XV;
    }

    public Tier raisedOutput(int steps) {
        int current = ordinal();
        int ceiling = Math.max(current, outputRaiseCeiling().ordinal());
        int increase = Math.clamp(steps, 0, ceiling - current);
        return VALUES[current + increase];
    }

    /**
     * Returns the lowest tier capable of carrying the specified packet.
     * Values above SV saturate at SV.
     * Non-positive values and NaN return null.
     */
    @Nullable
    public static Tier ofCapacity(double eu) {
        if (!(eu > 0.0D)) {
            return null;
        }

        for (Tier tier : VALUES) {
            if (eu <= tier.voltage) {
                return tier;
            }
        }

        return max();
    }
}
