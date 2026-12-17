package com.sc.equipment;

import com.sc.energy.Tier;

public enum WeaponType {
    ION_CUTTER("ion_cutter", Tier.LV, 5, 20, 1, 4, 10, 0x59D9FF),
    PULSE_EMITTER("pulse_emitter", Tier.MV, 4, 60, 3, 12, 20, 0xB46AFF),
    PLASMA_RIFLE("plasma_rifle", Tier.HV, 12, 150, 1, 16, 30, 0xFF8A2A);

    private static final WeaponType[] VALUES = values();

    private final String id;
    private final Tier tier;
    private final int damagePerHit;
    private final int euPerShot;
    private final int shotsPerUse;
    private final int range;
    private final int cooldownTicks;
    private final int beamColor;

    WeaponType(String id, Tier tier, int damagePerHit, int euPerShot, int shotsPerUse,
               int range, int cooldownTicks, int beamColor) {
        this.id = id;
        this.tier = tier;
        this.damagePerHit = damagePerHit;
        this.euPerShot = euPerShot;
        this.shotsPerUse = shotsPerUse;
        this.range = range;
        this.cooldownTicks = cooldownTicks;
        this.beamColor = beamColor;
    }

    public String id() {
        return id;
    }

    public String textureName() {
        return id;
    }

    public Tier tier() {
        return tier;
    }

    public int damagePerHit() {
        return damagePerHit;
    }

    public int euPerShot() {
        return euPerShot;
    }

    public int shotsPerUse() {
        return shotsPerUse;
    }

    public int range() {
        return range;
    }

    public int cooldownTicks() {
        return cooldownTicks;
    }

    public int beamColor() {
        return beamColor;
    }

    public long maxCharge() {
        return tier == Tier.LV ? 20_000L : (tier == Tier.MV ? 80_000L : 300_000L);
    }

    public static WeaponType byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
