package com.sc.machine;

/**
 * Port of {@code ItemDrillHeadSC.Kind} as a standalone enum.
 *
 * <p>A quarry's drill head: its speed (blocks per second), the hardest block it can take
 * (obsidian is 50), and how many blocks it lasts. A durability of 0 means unbreakable
 * (the Exo head runs for ever, at +50% energy).</p>
 *
 * <p>Declaration order is stable and matches the legacy item metadata / DRILL_HEADS indices:
 * STEEL(0), TUNGSTEN(1), DIAMOND(2), EXO(3), IRON(4). IRON is appended last on purpose.</p>
 */
public enum DrillHeadKind {

    STEEL("drill_head_steel", 1, 30.0F, 2_000),
    TUNGSTEN("drill_head_tungsten", 2, 100.0F, 8_000),
    DIAMOND("drill_head_diamond", 4, 100.0F, 32_000),
    EXO("drill_head_exo", 8, 100.0F, 0),
    IRON("drill_head_iron", 1, 30.0F, 1_000);

    private final String id;
    private final int blocksPerSecond;
    private final float maxHardness;
    private final int durability;

    DrillHeadKind(String id, int blocksPerSecond, float maxHardness, int durability) {
        this.id = id;
        this.blocksPerSecond = blocksPerSecond;
        this.maxHardness = maxHardness;
        this.durability = durability;
    }

    /** Registry / language id, e.g. {@code "drill_head_steel"}. */
    public String id() {
        return id;
    }

    /** Texture name of the head; identical to {@link #id()}. */
    public String textureName() {
        return id;
    }

    /** How many blocks this head drills per second. */
    public int blocksPerSecond() {
        return blocksPerSecond;
    }

    /** Blocks harder than this are left behind (obsidian is 50). */
    public float maxHardness() {
        return maxHardness;
    }

    /** Blocks the head lasts; {@code 0} means unbreakable. */
    public int durability() {
        return durability;
    }

    /** {@code true} when the head never wears out ({@code durability <= 0}). */
    public boolean isUnbreakable() {
        return durability <= 0;
    }

    /**
     * Resolves a head by its ordinal / metadata index.
     *
     * @param ord the ordinal, may be out of range
     * @return the matching head, or {@link #STEEL} when {@code ord} is not a valid ordinal
     */
    public static DrillHeadKind byOrdinal(int ord) {
        DrillHeadKind[] values = values();
        if (ord < 0 || ord >= values.length) {
            return STEEL;
        }
        return values[ord];
    }
}
