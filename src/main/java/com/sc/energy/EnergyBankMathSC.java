package com.sc.energy;

import java.util.function.BiConsumer;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Pure 64-bit long capacity math and hollow-cube validator for the Multiblock Energy Bank (3x3x3, 5x5x5, 7x7x7).
 * A 7x7x7 bank filled with 125 16-billion-EU cells holds 2,000,000,000,000 EU (2 trillion EU) in 64-bit long.
 */
public final class EnergyBankMathSC {

    public static final int SIZE_MIN = 3;
    public static final int SIZE_MAX = 7;

    public static final long CELL_4B_EU = 4_000_000_000L;
    public static final long CELL_16B_EU = 16_000_000_000L;
    public static final long[] CELL_EU = {CELL_4B_EU, CELL_16B_EU};

    public static final int PORT_AMPS = 4;
    public static final int HISTORY = 60;

    public static final int K_NONE = -1;
    public static final int K_CASING = 0;
    public static final int K_GLASS = 1;
    public static final int K_CONTROLLER = 2;
    public static final int K_CELL_4 = 3;
    public static final int K_CELL_16 = 4;
    public static final int K_PORT_FIRST = 5;
    public static final int K_PORT_END = K_PORT_FIRST + Tier.values().length;

    public static final int OK = -1;
    public static final int R_EDGE = 1;
    public static final int R_FACE = 2;
    public static final int R_INSIDE = 3;
    public static final int R_SIZE = 4;
    public static final int R_CONTROLLERS = 5;

    public static final String[] REASON_KEYS = {
            null, "edge", "face", "inside", "size", "controllers"
    };

    public interface IEnergyBankBlock {
        int getBankKind();
    }

    public interface IBankPortAccess {
        Tier getPortTier();

        boolean isOut();

        long getPortEnergy();

        long getPortRoom();

        long bankPut(long eu);

        long bankTake(long eu);

        void bindController(BlockPos controllerPos);
    }

    @Nullable
    private static volatile BiConsumer<Level, BlockPos> changeListener;

    public static void setChangeListener(@Nullable BiConsumer<Level, BlockPos> listener) {
        changeListener = listener;
    }

    public static void notifyChanged(Level level, BlockPos pos) {
        BiConsumer<Level, BlockPos> listener = changeListener;
        if (listener != null && level != null && !level.isClientSide) {
            listener.accept(level, pos);
        }
    }

    private EnergyBankMathSC() {
    }

    public static boolean validSize(int n) {
        return n >= SIZE_MIN && n <= SIZE_MAX && (n & 1) == 1;
    }

    public static int cellSlots(int n) {
        return validSize(n) ? (n - 2) * (n - 2) * (n - 2) : 0;
    }

    public static long capacity(int smallCells, int bigCells) {
        return Math.max(0, smallCells) * CELL_4B_EU
                + Math.max(0, bigCells) * CELL_16B_EU;
    }

    public static long portRate(Tier tier) {
        return tier == null ? 0L : (long) tier.getVoltage() * PORT_AMPS;
    }

    public static boolean isPort(int kind) {
        return kind >= K_PORT_FIRST && kind < K_PORT_END;
    }

    public static Tier portTier(int kind) {
        return isPort(kind) ? Tier.byOrdinal(kind - K_PORT_FIRST) : Tier.LV;
    }

    public static int boundaries(int n, int x, int y, int z) {
        return (x == 0 || x == n - 1 ? 1 : 0)
                + (y == 0 || y == n - 1 ? 1 : 0)
                + (z == 0 || z == n - 1 ? 1 : 0);
    }

    public static int code(int index, int reason) {
        return index * 8 + reason;
    }

    public static int badIndex(int code) {
        return code < 0 ? -1 : (code >> 3);
    }

    public static int badReason(int code) {
        return code < 0 ? 0 : (code & 7);
    }

    public static int check(int n, int[] kinds) {
        return check(
                n,
                idx -> kinds != null && idx >= 0 && idx < kinds.length
                        ? kinds[idx]
                        : K_NONE
        );
    }

    public static int check(int n, IntUnaryOperator kindsAt) {
        if (!validSize(n)) {
            return code(0, R_SIZE);
        }

        int controllers = 0;

        for (int z = 0; z < n; z++) {
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    int idx = x + n * (y + n * z);
                    int b = boundaries(n, x, y, z);
                    int kind = kindsAt.applyAsInt(idx);

                    if (b >= 2) {
                        if (kind != K_CASING) {
                            return code(idx, R_EDGE);
                        }
                    } else if (b == 1) {
                        if (kind == K_CONTROLLER) {
                            if (++controllers > 1) {
                                return code(idx, R_CONTROLLERS);
                            }
                        } else if (kind != K_CASING
                                && kind != K_GLASS
                                && !isPort(kind)) {
                            return code(idx, R_FACE);
                        }
                    } else if (kind != K_CELL_4 && kind != K_CELL_16) {
                        return code(idx, R_INSIDE);
                    }
                }
            }
        }

        return controllers == 1 ? OK : code(0, R_CONTROLLERS);
    }
}
