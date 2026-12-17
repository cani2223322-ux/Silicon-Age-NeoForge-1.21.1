package com.sc.machine;

public enum PlantPartKind {
    CASING("casing"),
    VENT("vent"),
    CONTROLLER("controller"),
    ITEM_HATCH("item_hatch"),
    FLUID_HATCH("fluid_hatch"),
    SOCKET("socket"),
    RADIATOR("radiator");

    private static final PlantPartKind[] VALUES = values();

    private final String suffix;

    PlantPartKind(String suffix) {
        this.suffix = suffix;
    }

    public String suffix() {
        return suffix;
    }

    public boolean isHatch() {
        return this == ITEM_HATCH || this == FLUID_HATCH;
    }

    public boolean hasBlockEntity() {
        return this == CONTROLLER
                || this == ITEM_HATCH
                || this == FLUID_HATCH
                || this == SOCKET;
    }

    public static PlantPartKind byOrdinal(int ord) {
        return VALUES[Math.clamp(ord, 0, VALUES.length - 1)];
    }
}
