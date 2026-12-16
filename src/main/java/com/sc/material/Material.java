package com.sc.material;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Every non-Silicon material that takes part in the 5-stage crushedOre / purifiedCrushedOre /
 * dust / dustTiny / ingot pipeline.
 *
 * <p>Silicon is deliberately absent: it has its own dedicated chain and does not go through
 * this generic metal pipeline.</p>
 *
 * <p>The boolean flags follow the stated processing path per metal: {@code hasPurifiedCrushedOre}
 * is only true where an explicit ore-washing step exists (Cu, Sn, Pb, Zn, Ge, Pt, Li);
 * {@code hasTinyDust} is only true for the centrifuge-byproduct metals (Ag, Ga, In, Nb, Hf)
 * plus Ash. Pd, Ce and La are centrifuge byproducts too, but they come out at full dust size.</p>
 *
 * <p>Order is significant: it is the source of metadata/iteration ordering, so append new
 * materials at the end rather than inserting in the middle.</p>
 */
public enum Material {

    // ---- Main-chain metals (100% guaranteed yield from their own ore) ----
    COPPER(true, true, true, false, true, null),
    TIN(true, true, true, false, true, null),
    LEAD(true, true, true, false, true, null),
    ZINC(true, true, true, false, true, null),
    GERMANIUM(true, true, true, false, true, null),
    TITANIUM(true, false, true, false, true, null),
    TUNGSTEN(true, false, true, false, true, null),
    TANTALUM(true, false, true, false, true, null),
    ZIRCONIUM(true, false, true, false, true, null),
    PLATINUM(true, true, true, false, true, null),
    NEODYMIUM(true, false, true, false, true, null),
    LITHIUM(true, true, true, false, true, null),
    // Al's dust stage is Al2O3 (alumina), not metallic dust: the same item feeds both the
    // electrolyzer (-> ingot_aluminium) and the ceramic rod / package.
    ALUMINIUM(true, false, true, false, true, "aluminium_oxide"),

    // ---- Centrifuge byproducts of another ore ----
    SILVER(false, false, true, true, true, null),
    GALLIUM(false, false, true, true, true, null),
    INDIUM(false, false, true, true, true, null),
    NIOBIUM(false, false, true, true, true, null),
    HAFNIUM(false, false, true, true, true, null),
    PALLADIUM(false, false, true, false, true, null),
    CERIUM(false, false, true, false, true, null),
    LANTHANUM(false, false, true, false, true, null),

    // ---- Non-ore / special materials ----
    CARBON(false, false, true, false, false, null),   // Coal -> Crusher -> dust_carbon
    ASH(false, false, false, true, false, null),      // 10% byproduct of Carbon dust, not compacted further
    STEEL(false, false, false, false, true, null),    // alloy, ingot only, no ore of its own
    ARSENIC(false, false, true, false, false, null),  // AsH3 -> Chem Reactor -> dust_arsenic, no ore/ingot
    SCRAP(false, false, true, false, false, null),    // defect-roll output, recyclable back through the Crusher
    // Magnesite -> Crusher -> Kiln (calcined to MgO, the "dust") -> electrolysis -> Mg,
    // the reducing agent of the Kroll titanium process.
    MAGNESIUM(true, false, true, false, true, "magnesia"),
    // Vanilla ores through the mod's pipeline. No ingot of their own: the dust smelts to
    // vanilla's iron / gold ingot.
    IRON(true, true, true, false, false, null),
    GOLD(true, true, true, false, false, null),
    DIAMOND(false, false, true, false, false, null);  // crushed diamond: cheaper diamond wire / blade

    public final boolean hasCrushedOre;
    public final boolean hasPurifiedCrushedOre;
    public final boolean hasDust;
    public final boolean hasTinyDust;
    public final boolean hasIngot;
    private final String dustNameOverride;

    Material(boolean hasCrushedOre, boolean hasPurifiedCrushedOre,
             boolean hasDust, boolean hasTinyDust, boolean hasIngot, String dustNameOverride) {
        this.hasCrushedOre = hasCrushedOre;
        this.hasPurifiedCrushedOre = hasPurifiedCrushedOre;
        this.hasDust = hasDust;
        this.hasTinyDust = hasTinyDust;
        this.hasIngot = hasIngot;
        this.dustNameOverride = dustNameOverride;
    }

    /** Lowercase snake_case stem of this material, e.g. {@code "copper"}, {@code "aluminium"}. */
    public String stem() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Stem used for the dust item / tag (handles the alumina / magnesia overrides). */
    public String dustStem() {
        return dustNameOverride != null ? dustNameOverride : stem();
    }

    /** Whether this material has an item of the given kind. */
    public boolean has(MaterialItemKind kind) {
        if (kind == null) {
            return false;
        }
        switch (kind) {
            case CRUSHED_ORE: return hasCrushedOre;
            case PURIFIED_CRUSHED_ORE: return hasPurifiedCrushedOre;
            case DUST: return hasDust;
            case DUST_TINY: return hasTinyDust;
            case INGOT: return hasIngot;
            default: return false;
        }
    }

    /**
     * Registry path of this material's item of the given kind, without the namespace,
     * e.g. {@code "crushed_ore_copper"}, {@code "dust_aluminium_oxide"}, {@code "dust_tiny_silver"},
     * {@code "ingot_titanium"}.
     */
    public String itemId(MaterialItemKind kind) {
        return kind.idPrefix() + "_" + (kind == MaterialItemKind.DUST ? dustStem() : stem());
    }

    /**
     * Subpath under the kind's common tag folder, e.g. for {@code DUST} + {@code ALUMINIUM}
     * this is {@code "aluminium_oxide"} -> {@code c:dusts/aluminium_oxide}.
     */
    public String commonTagSubpath(MaterialItemKind kind) {
        return kind == MaterialItemKind.DUST ? dustStem() : stem();
    }

    /**
     * Whether this material gets a decorative/compact metal block. Matches the 22 metals of the
     * metal-block family: every ingot material except Lead (plus Iron / Gold which have no ingot
     * of their own in this mod).
     */
    public boolean hasMetalBlock() {
        return hasIngot && this != LEAD && this != IRON && this != GOLD;
    }

    /** Registry path of this material's metal block, e.g. {@code "metal_block_copper"}. */
    public String metalBlockId() {
        return "metal_block_" + stem();
    }

    /** Refractory / high-melting metals that need special (arc furnace / vacuum) handling. */
    public boolean isHardMetal() {
        return this == TUNGSTEN || this == TANTALUM || this == HAFNIUM
                || this == NIOBIUM || this == TITANIUM;
    }

    /** Low-melting / soft metals (pressable / castable without a blast furnace). */
    public boolean isSoftMetal() {
        return this == LITHIUM || this == INDIUM || this == GALLIUM
                || this == MAGNESIUM || this == TIN;
    }

    /** Stable, declaration-ordered list of every material that has an item of the given kind. */
    public static Material[] byKind(MaterialItemKind kind) {
        List<Material> list = new ArrayList<>();
        for (Material material : values()) {
            if (material.has(kind)) {
                list.add(material);
            }
        }
        return list.toArray(new Material[0]);
    }
}
