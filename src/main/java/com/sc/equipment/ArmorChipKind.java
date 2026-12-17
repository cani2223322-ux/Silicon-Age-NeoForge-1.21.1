package com.sc.equipment;

import java.util.Locale;

/**
 * Functional upgrade chip kinds installable into armor suits.
 */
public enum ArmorChipKind {
    CRYO_LOOP,
    CRYO_TANK,
    DEFENSE,
    MOBILITY,
    OXYGEN_REGEN,
    POWER,
    RECUPERATOR,
    SENSOR,
    UTILITY;

    private static final ArmorChipKind[] VALUES = values();

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String id() {
        return "armor_chip_" + slug();
    }

    public String textureName() {
        return "chip_" + slug();
    }

    public static ArmorChipKind byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
