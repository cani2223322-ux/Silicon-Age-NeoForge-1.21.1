package com.sc.equipment;

import com.sc.energy.Tier;

/**
 * Powered mining drills, one per armor suit generation.
 */
public enum DrillType {
    NANO(ArmorSuit.NANO, Tier.MV, 10_000L, 12.0F, 50, 0),
    QUANTUM(ArmorSuit.QUANTUM, Tier.HV, 40_000L, 24.0F, 150, 3),
    EXO(ArmorSuit.EXO, Tier.EV, 100_000L, 48.0F, 300, 5),
    SINGULAR(ArmorSuit.SINGULAR, Tier.SV, 1_000_000L, 64.0F, 240, 5);

    private static final DrillType[] VALUES = values();

    private final ArmorSuit suit;
    private final Tier chargeTier;
    private final long maxCharge;
    private final float speed;
    private final int euPerBlock;
    private final int fortune;

    DrillType(ArmorSuit suit,
              Tier chargeTier,
              long maxCharge,
              float speed,
              int euPerBlock,
              int fortune) {
        this.suit = suit;
        this.chargeTier = chargeTier;
        this.maxCharge = maxCharge;
        this.speed = speed;
        this.euPerBlock = euPerBlock;
        this.fortune = fortune;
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

    public float speed() {
        return speed;
    }

    public int euPerBlock() {
        return euPerBlock;
    }

    public int fortune() {
        return fortune;
    }

    public int heatCapacity() {
        return 100 << ordinal();
    }

    public int heatDissipation() {
        return 2 << ordinal();
    }

    /**
     * 0 = 1x1, 1 = 3x3, 2 = 5x5.
     */
    public int maxAreaRadius() {
        return this == NANO ? 0 : (this == QUANTUM ? 1 : 2);
    }

    public String id() {
        return "drill_" + suit.slug();
    }

    public String textureName() {
        return this == SINGULAR ? "drill_singular_a" : id();
    }

    public static DrillType byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
