package com.sc.machine;

public enum UpgradeType {
    OVERCLOCKER("upgrade_overclocker"),
    TRANSFORMER("upgrade_transformer"),
    ENERGY_STORAGE("upgrade_energy_storage"),
    EJECTOR("upgrade_ejector"),
    PULLER("upgrade_puller"),
    HEAT_SINK("upgrade_heat_sink"),
    QUALITY("upgrade_quality"),
    UNIVERSAL_TRANSFORMER("upgrade_universal_transformer"),
    OVERDRIVE("upgrade_overdrive"),
    ECONOMIZER("upgrade_economizer"),
    CHARGE_BOOSTER("upgrade_charge_booster"),
    TANK_EXTENSION("upgrade_tank_extension"),
    RAD_SHIELDING("upgrade_rad_shielding"),
    OUTPUT_SPLITTER("upgrade_output_splitter"),
    ADAPTIVE_TRANSFORMER("upgrade_adaptive_transformer"),
    FARM_RANGE("upgrade_farm_range"),
    FARM_FELLING("upgrade_farm_felling"),
    TREE_SHEARS("upgrade_tree_shears"),
    TREE_TAP("upgrade_tree_tap");

    public static final int MAX_EFFECTIVE = 16;
    public static final int MAX_TANK_UPGRADES = 4;
    public static final int MAX_GENERATOR_EFFECTIVE = 4;
    public static final int MAX_CHARGE_BOOSTERS = 4;
    public static final int MAX_OUTPUT_SPLITTERS = 2;
    public static final int ADAPTIVE_MAX_RAISE = 2;
    public static final int MAX_FARM_RANGE = 2;
    public static final int CLEAR_MB_PER_EU = 10;

    public static final int TANK_EXTENSION_MB = 8000;
    public static final long STORAGE_BONUS_EU = 10000L;

    private final String id;

    UpgradeType(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public int effectiveCount(int count) {
        int limit = switch (this) {
            case UNIVERSAL_TRANSFORMER, RAD_SHIELDING, ADAPTIVE_TRANSFORMER,
                 FARM_FELLING, TREE_SHEARS, TREE_TAP -> 1;
            case OUTPUT_SPLITTER, FARM_RANGE -> 2;
            case TANK_EXTENSION, OVERDRIVE, ECONOMIZER, CHARGE_BOOSTER -> 4;
            default -> MAX_EFFECTIVE;
        };
        return Math.clamp(count, 0, limit);
    }

    public boolean generatorOnly() {
        return this == OVERDRIVE || this == ECONOMIZER || this == RAD_SHIELDING;
    }

    public boolean forGenerators() {
        return switch (this) {
            case TRANSFORMER, ENERGY_STORAGE, TANK_EXTENSION,
                 OVERDRIVE, ECONOMIZER, RAD_SHIELDING -> true;
            default -> false;
        };
    }

    public boolean storageOnly() {
        return this == OUTPUT_SPLITTER || this == ADAPTIVE_TRANSFORMER;
    }

    public boolean fieldOnly() {
        return this == CHARGE_BOOSTER;
    }

    public boolean plantationOnly() {
        return this == FARM_RANGE || this == FARM_FELLING;
    }

    public boolean treeFarmOnly() {
        return this == TREE_SHEARS || this == TREE_TAP;
    }

    public boolean forStandardMachines() {
        return !generatorOnly() && !storageOnly() && !fieldOnly()
                && !plantationOnly() && !treeFarmOnly();
    }

    public static double durationMultiplier(int overclockers) {
        return Math.pow(0.7D, OVERCLOCKER.effectiveCount(overclockers));
    }

    public static double speedMultiplier(int overclockers) {
        return 1.0D / durationMultiplier(overclockers);
    }

    public static double energyMultiplier(int overclockers) {
        return Math.pow(1.6D, OVERCLOCKER.effectiveCount(overclockers));
    }

    public static int processingTicks(int baseTicks, int overclockers) {
        return Math.max(
                1,
                (int) Math.ceil(baseTicks * durationMultiplier(overclockers))
        );
    }

    /**
     * Applies the exact rational multiplier 8/5 per overclocker.
     * Rounds upward once and saturates at Long.MAX_VALUE.
     */
    public static long energyPerTick(long baseEu, int overclockers) {
        if (baseEu <= 0L) {
            return 0L;
        }

        int count = OVERCLOCKER.effectiveCount(overclockers);
        if (count == 0) {
            return baseEu;
        }

        long numerator = 1L << (3 * count);
        long denominator = 1L;
        for (int i = 0; i < count; i++) {
            denominator *= 5L;
        }

        long quotient = baseEu / denominator;
        long remainder = baseEu % denominator;

        if (quotient > Long.MAX_VALUE / numerator) {
            return Long.MAX_VALUE;
        }

        long result = quotient * numerator;
        long fraction = 0L;

        for (int i = 0; i < 3 * count; i++) {
            remainder <<= 1;
            fraction <<= 1;
            if (remainder >= denominator) {
                remainder -= denominator;
                fraction++;
            }
        }

        if (remainder != 0L) {
            fraction++;
        }

        return result > Long.MAX_VALUE - fraction
                ? Long.MAX_VALUE
                : result + fraction;
    }

    public static long storageBonus(int upgrades) {
        return STORAGE_BONUS_EU * ENERGY_STORAGE.effectiveCount(upgrades);
    }

    public static int tankBonusMb(int upgrades) {
        return TANK_EXTENSION_MB * TANK_EXTENSION.effectiveCount(upgrades);
    }

    public static double generatorOutputMultiplier(int overdrives, int economizers) {
        return Math.pow(1.5D, OVERDRIVE.effectiveCount(overdrives))
                * Math.pow(0.9D, ECONOMIZER.effectiveCount(economizers));
    }

    public static double generatorFuelMultiplier(int overdrives, int economizers) {
        return Math.pow(1.75D, OVERDRIVE.effectiveCount(overdrives))
                * Math.pow(0.7D, ECONOMIZER.effectiveCount(economizers));
    }
}
