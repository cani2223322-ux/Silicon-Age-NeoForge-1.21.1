package com.sc.machine;

import org.jetbrains.annotations.Nullable;

/**
 * Tool / consumable-tool definitions for the silicon chain and press molds.
 * The numeric value is the maximum durability (uses) of the tool item.
 */
public enum SCToolType {
    DIAMOND_WIRE("diamond_wire", 64),
    DIAMOND_BLADE("diamond_blade", 64),
    SEED_CRYSTAL("seed_crystal", 200),
    PHOTOMASK("photomask", 16),
    SPUTTER_TARGET_COPPER("sputter_target_copper", 64),
    SPUTTER_TARGET_ALUMINIUM("sputter_target_aluminium", 32),
    SPUTTER_TARGET_TUNGSTEN("sputter_target_tungsten", 128),
    MOLD_PLATE("mold_plate", 256),
    MOLD_BLADE("mold_blade", 256),
    MOLD_COIL("mold_coil", 256),
    MOLD_TARGET("mold_target", 256),
    MOLD_LEAD_FRAME_3("mold_lead_frame_3", 256),
    MOLD_LEAD_FRAME_16("mold_lead_frame_16", 256),
    MOLD_LEAD_FRAME_40("mold_lead_frame_40", 256),
    EUV_MASK("euv_mask", 24),
    WIND_ROTOR("wind_rotor", 72000),
    ISOTOPE_CAPSULE("isotope_capsule", 28800);

    private static final SCToolType[] VALUES = values();

    public final String id;
    public final int durability;

    SCToolType(String id, int durability) {
        this.id = id;
        this.durability = durability;
    }

    public String id() {
        return id;
    }

    public String textureName() {
        return switch (this) {
            case MOLD_LEAD_FRAME_3 -> "mold_lead_frame3";
            case MOLD_LEAD_FRAME_16 -> "mold_lead_frame16";
            case MOLD_LEAD_FRAME_40 -> "mold_lead_frame40";
            default -> id;
        };
    }

    public int durability() {
        return durability;
    }

    /**
     * Looks up a tool type by its registry-style id (e.g. {@code "diamond_wire"}).
     *
     * @return the matching type, or {@code null} if unknown
     */
    @Nullable
    public static SCToolType byId(String id) {
        if (id == null) {
            return null;
        }
        for (SCToolType type : VALUES) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return null;
    }
}
