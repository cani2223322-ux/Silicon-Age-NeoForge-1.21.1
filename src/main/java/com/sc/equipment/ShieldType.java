package com.sc.equipment;

import com.sc.energy.Tier;

/**
 * Modular Silicon Age energy shields (Variant B: Armored Plasma Bastions),
 * one per armor suit generation (Nano T1 -> Quantum T2 -> Exo T3 -> Singular T4).
 */
public enum ShieldType {
    NANO(ArmorSuit.NANO, Tier.MV, 100_000L, 150, 120.0F, 0.45F, 6.0F),
    QUANTUM(ArmorSuit.QUANTUM, Tier.HV, 1_000_000L, 300, 150.0F, 0.70F, 9.0F),
    EXO(ArmorSuit.EXO, Tier.EV, 4_000_000L, 500, 180.0F, 1.00F, 13.0F),
    SINGULAR(ArmorSuit.SINGULAR, Tier.SV, 16_000_000L, 800, 240.0F, 1.35F, 18.0F);

    private static final ShieldType[] VALUES = values();

    private final ArmorSuit suit;
    private final Tier chargeTier;
    private final long maxCharge;
    private final int euPerDamage;
    private final float blockArcDeg;
    private final float knockback;
    private final float bashDamage;

    ShieldType(ArmorSuit suit, Tier chargeTier, long maxCharge, int euPerDamage,
               float blockArcDeg, float knockback, float bashDamage) {
        this.suit = suit;
        this.chargeTier = chargeTier;
        this.maxCharge = maxCharge;
        this.euPerDamage = euPerDamage;
        this.blockArcDeg = blockArcDeg;
        this.knockback = knockback;
        this.bashDamage = bashDamage;
    }

    public ArmorSuit suit() { return suit; }
    public Tier chargeTier() { return chargeTier; }
    public long maxCharge() { return maxCharge; }
    public int euPerDamage() { return euPerDamage; }
    public float blockArcDeg() { return blockArcDeg; }
    public float knockback() { return knockback; }
    public float bashDamage() { return bashDamage; }

    public int heatCapacity() { return 100 << ordinal(); }
    public int heatDissipation() { return 2 << ordinal(); }
    public boolean isExoClass() { return ordinal() >= EXO.ordinal(); }

    public String id() { return "shield_" + suit.slug(); }
    public String textureName() { return id(); }

    public static ShieldType byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
