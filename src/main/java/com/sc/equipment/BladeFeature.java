package com.sc.equipment;

public enum BladeFeature {
    BLADE(BladeType.NANO, 1, false),
    CUTTING_EDGE(BladeType.NANO, 0, true),
    ENERGY_BLOCK(BladeType.NANO, 1, true),
    ARMOR_PIERCE(BladeType.QUANTUM, 0, true),
    DEFLECT(BladeType.QUANTUM, 1, true),
    SWEEP(BladeType.QUANTUM, 5, true),
    EXECUTE(BladeType.EXO, 0, true),
    WAVE(BladeType.EXO, 10, true),
    LUNGE(BladeType.EXO, 6, true),
    LOOTING(BladeType.NANO, 0, true),
    GRAV_PULL(BladeType.SINGULAR, 6, true),
    CASCADE(BladeType.SINGULAR, 0, true),
    SHEATH(BladeType.SINGULAR, 0, true),
    RIFT_STEP(BladeType.SINGULAR, 8, true),
    PERFECT_PARRY(BladeType.SINGULAR, 2, true),
    HUNTER_SENSE(BladeType.SINGULAR, 0, false),
    CHARGED_STRIKE(BladeType.SINGULAR, 4, true),
    EVENT_HORIZON(BladeType.SINGULAR, 1, true),
    GRAV_SHIELD(BladeType.SINGULAR, 2, true),
    CHAIN_CUT(BladeType.SINGULAR, 1, true),
    RIPOSTE(BladeType.SINGULAR, 0, true),
    GRAV_TETHER(BladeType.SINGULAR, 5, true),
    FORM_ATTACK(BladeType.SINGULAR, 0, true),
    BEHEADING(BladeType.NANO, 0, false);

    private static final BladeFeature[] VALUES = values();

    private final BladeType minType;
    private final int heat;
    private final boolean onByDefault;

    BladeFeature(BladeType minType, int heat, boolean onByDefault) {
        this.minType = minType;
        this.heat = heat;
        this.onByDefault = onByDefault;
    }

    public BladeType minType() {
        return minType;
    }

    public int heat() {
        return heat;
    }

    public boolean onByDefault() {
        return onByDefault;
    }

    public boolean unlockedOn(BladeType type) {
        return type.ordinal() >= minType.ordinal();
    }

    public boolean isAction() {
        return switch (this) {
            case SWEEP, WAVE, LUNGE, GRAV_PULL, RIFT_STEP, GRAV_TETHER, FORM_ATTACK -> true;
            default -> false;
        };
    }

    public int bit() {
        return 1 << ordinal();
    }

    public static BladeFeature byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
