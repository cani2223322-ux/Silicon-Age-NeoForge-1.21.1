package com.sc.machine;

import java.util.Locale;

import com.sc.energy.Tier;

/**
 * Quarry / Exo rig module kinds. The enum ordinal is the legacy item metadata -
 * never reorder or insert in the middle.
 */
public enum QuarryModuleKind {

    /** x1.4 speed, x1.6 energy per module (up to 4). */
    SPEED(4, Tier.LV, Scope.BOTH),
    /** One fortune level per module (up to V). */
    FORTUNE(5, Tier.LV, Scope.BOTH),
    SILK(1, Tier.LV, Scope.QUARRY),
    /** Ore comes out as crushed ore, like from the Crusher. */
    CRUSH(1, Tier.LV, Scope.BOTH),
    /** Crushed ore is washed too (water in the quarry's tank), like in the Ore Washer. */
    WASH(1, Tier.LV, Scope.BOTH),
    PUMP(1, Tier.LV, Scope.QUARRY),
    MAGNET(1, Tier.LV, Scope.QUARRY),
    /** +8 blocks of area size per module (up to 4). */
    RADIUS(4, Tier.LV, Scope.QUARRY),
    SILENT(1, Tier.LV, Scope.BOTH),
    AUTOSTOP(1, Tier.LV, Scope.BOTH),
    /** Cobblestone, stone, dirt, gravel, sand, netherrack go straight to nothing (1 EU an item). */
    TRASH(1, Tier.LV, Scope.BOTH),
    /** Crushed / washed ore through the Centrifuge's recipes: dust and its trace byproducts. */
    CENTRIFUGE(1, Tier.EV, Scope.BOTH),
    /** An ore found: the whole vein round it too, up to 64 blocks, even past the area. */
    VEIN(1, Tier.HV, Scope.QUARRY),
    /** Two blocks at a time: twice as fast, the head wears twice as fast. */
    DOUBLE(1, Tier.EV, Scope.QUARRY),
    /** Lava and water next to a dug block turn to stone - the pit doesn't flood. */
    FLUID_GUARD(1, Tier.LV, Scope.QUARRY),
    /** Leaves what players build: planks, glass, wool, bricks, doors, rails, torches... */
    GENTLE(1, Tier.LV, Scope.QUARRY),
    /** Its function mends the drill head for energy - the quarry pauses until the head is whole. */
    REPAIR(1, Tier.HV, Scope.QUARRY),
    /** -25% energy a block, 20% slower. */
    ECONOMY(1, Tier.MV, Scope.BOTH),
    /** Exo rig: +1 lens slot each (up to 8 lenses). */
    RESONATOR(4, Tier.LV, Scope.EXO),
    /** Exo rig: lenses x7 instead of x5, a haul costs 50% more. */
    STABILIZER(1, Tier.LV, Scope.EXO),
    /** Exo rig: other mods' ores (ore dictionary) come up too; in the Substrate the Monocrystal and druses instead. */
    DEEP_SCAN(1, Tier.LV, Scope.EXO),
    /** +32 000 mB to every compartment of the pump's tank (up to 4). */
    TANK(4, Tier.LV, Scope.QUARRY),
    /** The pump follows a fluid it finds through the whole lake or pool, past the area (range by tier). */
    FLUID_VEIN(1, Tier.LV, Scope.QUARRY),
    /** Keeps the quarry's own chunk, the dug chunk and output neighbours loaded while it works. */
    CHUNK_LOADER(1, Tier.MV, Scope.BOTH),
    /** Exo rig: ore a pickaxe breaks into items comes up as those items, fortune as a pickaxe's. */
    PICK(1, Tier.LV, Scope.EXO);

    /** Which machine a module may be installed in. */
    public enum Scope {
        BOTH,
        QUARRY,
        EXO
    }

    private static final QuarryModuleKind[] VALUES = values();

    private final int maxCount;
    /** The lowest quarry tier it goes into; the Exo rig takes every tier's. */
    private final Tier minTier;
    private final Scope scope;

    QuarryModuleKind(int maxCount, Tier minTier, Scope scope) {
        this.maxCount = maxCount;
        this.minTier = minTier;
        this.scope = scope;
    }

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String id() {
        return "quarry_module_" + slug();
    }

    public String textureName() {
        return "quarry_" + slug();
    }

    public int maxCount() {
        return maxCount;
    }

    public Tier minTier() {
        return minTier;
    }

    public Scope scope() {
        return scope;
    }

    /**
     * @param exo        true when the target is the Exo drilling rig (ignores the quarry tier requirement)
     * @param quarryTier tier of the quarry the module would go into; ignored for the Exo rig
     */
    public boolean allowedIn(boolean exo, Tier quarryTier) {
        return (scope == Scope.BOTH || (exo ? scope == Scope.EXO : scope == Scope.QUARRY))
                && (exo || quarryTier.ordinal() >= minTier.ordinal());
    }

    public static QuarryModuleKind byOrdinal(int ord) {
        return VALUES[Math.clamp(ord, 0, VALUES.length - 1)];
    }
}
