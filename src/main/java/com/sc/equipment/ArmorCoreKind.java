package com.sc.equipment;

import java.util.Locale;

/**
 * Chestplate-only micro-reactor energy cores fueled by Deuterium (D2).
 * Each core generates EU/t to charge all 4 worn armor pieces and held Silicon Age tools.
 */
public enum ArmorCoreKind {
    NANO("nano", ArmorSuit.NANO, 1, 128L, 20, "Нано-энергоядро", "Nano Energy Core"),
    QUANTUM("quantum", ArmorSuit.QUANTUM, 2, 256L, 15, "Квантовое энергоядро", "Quantum Energy Core"),
    EXO("exo", ArmorSuit.EXO, 3, 512L, 12, "Экзо-энергоядро", "Exo Energy Core"),
    SINGULAR("singular", ArmorSuit.SINGULAR, 4, 1024L, 10, "Сингулярное энергоядро", "Singular Energy Core");

    private static final ArmorCoreKind[] VALUES = values();

    private final String slug;
    private final ArmorSuit minSuit;
    private final int tier;
    private final long euPerTick;
    private final int deuteriumIntervalTicks;
    private final String ruName;
    private final String enName;

    ArmorCoreKind(String slug, ArmorSuit minSuit, int tier, long euPerTick,
                  int deuteriumIntervalTicks, String ruName, String enName) {
        this.slug = slug;
        this.minSuit = minSuit;
        this.tier = tier;
        this.euPerTick = euPerTick;
        this.deuteriumIntervalTicks = deuteriumIntervalTicks;
        this.ruName = ruName;
        this.enName = enName;
    }

    public String slug() {
        return slug;
    }

    public String id() {
        return "armor_core_" + slug;
    }

    public String textureName() {
        return "armor_core_" + slug;
    }

    public ArmorSuit minSuit() {
        return minSuit;
    }

    public int tier() {
        return tier;
    }

    public long euPerTick() {
        return euPerTick;
    }

    public int deuteriumIntervalTicks() {
        return deuteriumIntervalTicks;
    }

    public String ruName() {
        return ruName;
    }

    public String enName() {
        return enName;
    }

    public boolean canInstallInto(ArmorSuit suit) {
        return suit != null && suit.ordinal() >= minSuit.ordinal();
    }

    public static ArmorCoreKind bySlug(String slug) {
        if (slug == null || slug.isEmpty()) return null;
        String lower = slug.toLowerCase(Locale.ROOT);
        for (ArmorCoreKind k : VALUES) {
            if (k.slug.equals(lower) || k.id().equals(lower)) return k;
        }
        return null;
    }

    public static ArmorCoreKind byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
