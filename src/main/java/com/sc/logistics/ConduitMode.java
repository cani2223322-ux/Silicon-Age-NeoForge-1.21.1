package com.sc.logistics;

public enum ConduitMode {
    NORMAL,
    EXTRACT,
    INSERT,
    OFF,
    BOTH;

    private static final ConduitMode[] VALUES = values();

    public static ConduitMode of(int ordinal) {
        if (ordinal <= 0) {
            return VALUES[0];
        }
        if (ordinal >= VALUES.length) {
            return VALUES[VALUES.length - 1];
        }
        return VALUES[ordinal];
    }

    public ConduitMode next(ConduitKind kind, boolean hasBlockTarget) {
        if (!hasBlockTarget) {
            return this == OFF ? NORMAL : OFF;
        }
        if (kind == ConduitKind.CABLE) {
            return switch (this) {
                case NORMAL, BOTH -> EXTRACT;
                case EXTRACT -> INSERT;
                case INSERT -> OFF;
                case OFF -> NORMAL;
            };
        }
        return switch (this) {
            case NORMAL, INSERT -> EXTRACT;
            case EXTRACT -> BOTH;
            case BOTH -> OFF;
            case OFF -> NORMAL;
        };
    }

    public boolean extracts(ConduitKind kind) {
        if (kind == ConduitKind.CABLE) {
            return this == NORMAL || this == EXTRACT || this == BOTH;
        }
        return this == EXTRACT || this == BOTH;
    }

    public boolean inserts(ConduitKind kind) {
        return this != OFF && this != EXTRACT;
    }

    public boolean isConnected() {
        return this != OFF;
    }

    public String shortLabel(ConduitKind kind) {
        return switch (this) {
            case NORMAL -> kind == ConduitKind.CABLE ? "IO" : "IN";
            case EXTRACT -> "OUT";
            case INSERT -> "IN";
            case OFF -> "OFF";
            case BOTH -> "IO";
        };
    }
}
