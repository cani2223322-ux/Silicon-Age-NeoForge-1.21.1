package com.sc.logistics;

/**
 * Strictly 3 channels in a Conduit Bundle (CABLE, PIPE, TUBE).
 * No 4th ME channel (AE2 19.2 interacts via native NeoForge BlockCapabilities).
 */
public enum ConduitKind {
    CABLE(0.0F, 0.0F, 0.0F),
    PIPE(0.1875F, 0.1875F, 0.1875F),
    TUBE(-0.1875F, -0.1875F, -0.1875F);

    public static final float HALF_WIDTH = 0.09375F;
    private static final ConduitKind[] VALUES = values();

    public final float offsetX;
    public final float offsetY;
    public final float offsetZ;

    ConduitKind(float offsetX, float offsetY, float offsetZ) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
    }

    public float offset(int axis) {
        return switch (axis) {
            case 0 -> offsetX;
            case 1 -> offsetY;
            case 2 -> offsetZ;
            default -> 0.0F;
        };
    }

    public float lo(int axis) {
        return 0.5F + offset(axis) - HALF_WIDTH;
    }

    public float hi(int axis) {
        return 0.5F + offset(axis) + HALF_WIDTH;
    }

    public static ConduitKind byOrdinal(int ord) {
        if (ord <= 0) {
            return VALUES[0];
        }
        if (ord >= VALUES.length) {
            return VALUES[VALUES.length - 1];
        }
        return VALUES[ord];
    }
}
