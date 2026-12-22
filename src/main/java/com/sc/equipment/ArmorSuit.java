package com.sc.equipment;

import com.sc.energy.Tier;
import net.minecraft.world.item.ArmorItem;

/**
 * Armor suit tiers. Slot order for {@link #defenseBySlot()} is
 * {helmet, chestplate, leggings, boots}.
 */
public enum ArmorSuit {
    NANO("nano", 33, new int[]{3, 8, 6, 3}, 10, 100_000L, 500, Tier.MV, 100, 2, 1, "Нано"),
    QUANTUM("quantum", 40, new int[]{3, 9, 7, 3}, 14, 1_000_000L, 2_000, Tier.HV, 200, 1, 2, "Квантовая"),
    EXO("exo", 50, new int[]{4, 9, 7, 4}, 18, 4_000_000L, 4_000, Tier.EV, 400, 2, 3, "Экзо"),
    SINGULAR("singular", 66, new int[]{5, 10, 8, 5}, 22, 64_000_000L, 8_000, Tier.SV, 1000, 2, 4, "Сингулярная");

    private static final ArmorSuit[] VALUES = values();

    private final String slug;
    private final int durabilityFactor;
    private final int[] defenseBySlot;
    private final int enchantability;
    private final long maxCharge;
    private final int euPerDamage;
    private final Tier chargeTier;
    private final int heatCapacity;
    private final int heatDissipation;
    private final int maxChipTier;
    private final String ruName;

    ArmorSuit(String slug,
              int durabilityFactor,
              int[] defenseBySlot,
              int enchantability,
              long maxCharge,
              int euPerDamage,
              Tier chargeTier,
              int heatCapacity,
              int heatDissipation,
              int maxChipTier,
              String ruName) {
        this.slug = slug;
        this.durabilityFactor = durabilityFactor;
        this.defenseBySlot = defenseBySlot.clone();
        this.enchantability = enchantability;
        this.maxCharge = maxCharge;
        this.euPerDamage = euPerDamage;
        this.chargeTier = chargeTier;
        this.heatCapacity = heatCapacity;
        this.heatDissipation = heatDissipation;
        this.maxChipTier = maxChipTier;
        this.ruName = ruName;
    }

    public String slug() {
        return slug;
    }

    public int durabilityFactor() {
        return durabilityFactor;
    }

    public int[] defenseBySlot() {
        return defenseBySlot.clone();
    }

    public int enchantability() {
        return enchantability;
    }

    public long maxCharge() {
        return maxCharge;
    }

    public int euPerDamage() {
        return euPerDamage;
    }

    public Tier chargeTier() {
        return chargeTier;
    }

    public int heatCapacity() {
        return heatCapacity;
    }

    public int heatDissipation() {
        return heatDissipation;
    }

    public boolean atLeast(ArmorSuit other) {
        return other != null && ordinal() >= other.ordinal();
    }

    public boolean isExoClass() {
        return ordinal() >= EXO.ordinal();
    }

    public boolean requiresSingularStation() {
        return isExoClass();
    }

    public int maxChipTier() {
        return maxChipTier;
    }

    public String ruName() {
        return ruName;
    }

    /**
     * Modular chip slot cap per armor piece (Variant 2 + chestplate +2):
     * NANO = 4 (chestplate 6), QUANTUM = 7 (chestplate 9), EXO = 9 (chestplate 11),
     * SINGULAR = 11..12 (chestplate 13..14 across L1..L5).
     */
    public int maxChipSlots(ArmorItem.Type slot, int singularLevel) {
        int base = switch (this) {
            case NANO -> 4;
            case QUANTUM -> 7;
            case EXO -> 9;
            case SINGULAR -> Math.clamp(singularLevel, 1, 5) <= 2 ? 11 : 12;
        };
        return slot == ArmorItem.Type.CHESTPLATE ? base + 2 : base;
    }

    public String itemId(String slotName) {
        return "armor_" + slug + "_" + slotName;
    }

    public String itemTexture(String slotName) {
        return this == SINGULAR
                ? "armor_singular_" + slotName + "_a"
                : "armor_" + slug + "_" + slotName;
    }

    public static ArmorSuit byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
