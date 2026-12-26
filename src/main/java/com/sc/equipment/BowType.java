package com.sc.equipment;

import com.sc.energy.Tier;

/**
 * Modular Silicon Age Tactical Rail-Bows (Variant A), one per armor suit generation
 * (Nano T1 -> Quantum T2 -> Exo T3 -> Singular T4).
 * Pure EU-powered (no vanilla arrows required) with modular ToolChipKind upgrades.
 */
public enum BowType {
    NANO(ArmorSuit.NANO, Tier.MV, 100_000L, 15, 10.0F, 300, 3.0F, 12),
    QUANTUM(ArmorSuit.QUANTUM, Tier.HV, 1_000_000L, 11, 16.0F, 650, 3.4F, 16),
    EXO(ArmorSuit.EXO, Tier.EV, 4_000_000L, 8, 24.0F, 1_200, 3.9F, 22),
    SINGULAR(ArmorSuit.SINGULAR, Tier.SV, 16_000_000L, 5, 34.0F, 2_000, 4.5F, 28);

    private static final BowType[] VALUES = values();

    private final ArmorSuit suit;
    private final Tier chargeTier;
    private final long maxCharge;
    private final int drawTicks;
    private final float baseDamage;
    private final int euPerShot;
    private final float arrowVelocity;
    private final int heatPerShot;

    BowType(ArmorSuit suit, Tier chargeTier, long maxCharge, int drawTicks,
            float baseDamage, int euPerShot, float arrowVelocity, int heatPerShot) {
        this.suit = suit;
        this.chargeTier = chargeTier;
        this.maxCharge = maxCharge;
        this.drawTicks = drawTicks;
        this.baseDamage = baseDamage;
        this.euPerShot = euPerShot;
        this.arrowVelocity = arrowVelocity;
        this.heatPerShot = heatPerShot;
    }

    public ArmorSuit suit() { return suit; }
    public Tier chargeTier() { return chargeTier; }
    public long maxCharge() { return maxCharge; }
    public int drawTicks() { return drawTicks; }
    public float baseDamage() { return baseDamage; }
    public int euPerShot() { return euPerShot; }
    public float arrowVelocity() { return arrowVelocity; }
    public int heatPerShot() { return heatPerShot; }

    public int heatCapacity() { return 100 << ordinal(); }
    public int heatDissipation() { return 2 << ordinal(); }
    public boolean isExoClass() { return ordinal() >= EXO.ordinal(); }

    public String id() { return "bow_" + suit.slug(); }
    public String textureName() { return id(); }

    public static BowType byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
