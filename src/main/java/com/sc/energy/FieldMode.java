package com.sc.energy;

/**
 * §16: Field Generator cluster modes - "Union=1x, Box=2x, Prism=1.5x"; the dome (half spheres
 * over the nodes) and the cylinder (upright cylinders round them) were added later - ordinals
 * are saved, only ever append.
 */
public enum FieldMode {

    UNION(1.0D),
    BOX(2.0D),
    PRISM(1.5D),
    DOME(0.75D),
    CYLINDER(1.25D);

    private static final FieldMode[] VALUES = values();

    private final double costMultiplier;

    FieldMode(double costMultiplier) {
        this.costMultiplier = costMultiplier;
    }

    public double costMultiplier() {
        return costMultiplier;
    }

    public FieldMode next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    /** Shapes built node by node (bubbles, domes, cylinders): mobs are pushed away from the nearest node. */
    public boolean perNode() {
        return this == UNION || this == DOME || this == CYLINDER;
    }

    /** Safe ordinal lookup for saved data: out-of-range ordinals clamp to the nearest valid mode. */
    public static FieldMode byOrdinal(int ord) {
        return VALUES[Math.clamp(ord, 0, VALUES.length - 1)];
    }
}
