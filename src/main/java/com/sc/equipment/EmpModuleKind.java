package com.sc.equipment;

import java.util.Locale;

public enum EmpModuleKind {
    CAPACITY,
    COOLING,
    EFFICIENT,
    FOCUS,
    WIDE;

    private static final EmpModuleKind[] VALUES = values();

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String id() {
        return "emp_module_" + slug();
    }

    public String textureName() {
        return id();
    }

    public int bit() {
        return 1 << ordinal();
    }

    public static EmpModuleKind byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
