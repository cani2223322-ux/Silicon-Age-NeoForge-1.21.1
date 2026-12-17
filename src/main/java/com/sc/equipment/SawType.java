package com.sc.equipment;

import com.sc.energy.Tier;

/**
 * Powered saws, one per armor suit generation.
 */
public enum SawType {
    NANO(ArmorSuit.NANO, Tier.MV, 10_000L, 12.0F, 40, 0, 6.0F),
    QUANTUM(ArmorSuit.QUANTUM, Tier.HV, 40_000L, 24.0F, 120, 3, 8.0F),
    EXO(ArmorSuit.EXO, Tier.EV, 100_000L, 48.0F, 240, 5, 10.0F),
    SINGULAR(ArmorSuit.SINGULAR, Tier.SV, 1_000_000L, 64.0F, 192, 5, 12.0F);

    private static final SawType[] VALUES = values();

    private final ArmorSuit suit;
    private final Tier chargeTier;
    private final long maxCharge;
    private final float speed;
    private final int euPerBlock;
    private final int fortune;
    private final float attackDamage;

    SawType(ArmorSuit suit,
            Tier chargeTier,
            long maxCharge,
            float speed,
            int euPerBlock,
            int fortune,
            float attackDamage) {
        this.suit = suit;
        this.chargeTier = chargeTier;
        this.maxCharge = maxCharge;
        this.speed = speed;
        this.euPerBlock = euPerBlock;
        this.fortune = fortune;
        this.attackDamage = attackDamage;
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

    public float attackDamage() {
        return attackDamage;
    }

    public int heatCapacity() {
        return 100 << ordinal();
    }

    public int heatDissipation() {
        return 2 << ordinal();
    }

    public String id() {
        return "saw_" + suit.slug();
    }

    public String textureName() {
        return this == SINGULAR ? "saw_singular_a" : id();
    }

    public static SawType byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
