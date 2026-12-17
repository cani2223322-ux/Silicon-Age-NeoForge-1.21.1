package com.sc.equipment;

import com.sc.energy.Tier;

public enum BladeType {
    NANO(ArmorSuit.NANO, Tier.MV, 100_000L, 4, 12, 200, 10, 3),
    QUANTUM(ArmorSuit.QUANTUM, Tier.HV, 1_000_000L, 5, 20, 500, 20, 4),
    EXO(ArmorSuit.EXO, Tier.EV, 4_000_000L, 6, 30, 1_000, 40, 5),
    SINGULAR(ArmorSuit.SINGULAR, Tier.SV, 16_000_000L, 7, 40, 1_600, 60, 6);

    private static final BladeType[] VALUES = values();

    private final ArmorSuit suit;
    private final Tier chargeTier;
    private final long maxCharge;
    private final int offDamage;
    private final int onDamage;
    private final int euPerHit;
    private final int idlePerSecond;
    private final int looting;

    BladeType(ArmorSuit suit, Tier chargeTier, long maxCharge,
              int offDamage, int onDamage, int euPerHit, int idlePerSecond, int looting) {
        this.suit = suit;
        this.chargeTier = chargeTier;
        this.maxCharge = maxCharge;
        this.offDamage = offDamage;
        this.onDamage = onDamage;
        this.euPerHit = euPerHit;
        this.idlePerSecond = idlePerSecond;
        this.looting = looting;
    }

    public ArmorSuit suit() {
        return suit;
    }

    public Tier chargeTier() {
        return chargeTier;
    }

    public long maxCharge() {
        return maxCharge;
    }

    public int offDamage() {
        return offDamage;
    }

    public int onDamage() {
        return onDamage;
    }

    public int euPerHit() {
        return euPerHit;
    }

    public int idlePerSecond() {
        return idlePerSecond;
    }

    public int looting() {
        return looting;
    }

    public int heatCapacity() {
        return 100 << ordinal();
    }

    public int heatDissipation() {
        return 2 << ordinal();
    }

    /**
     * EXO class covers the EXO blade and everything above it (SINGULAR).
     */
    public boolean isExoClass() {
        return ordinal() >= EXO.ordinal();
    }

    public String id() {
        return "blade_" + suit.slug();
    }

    public String offTexture() {
        return this == SINGULAR ? "blade_singular_a" : id();
    }

    public String onTexture() {
        return this == SINGULAR ? "blade_singular_on_a" : id() + "_on";
    }

    public static BladeType byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
