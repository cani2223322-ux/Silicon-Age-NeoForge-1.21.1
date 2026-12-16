package com.sc.energy;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public enum GeneratorType {
    COMBUSTION("combustion", "machine_combustion_generator_front", Tier.LV, 32, Kind.FLUID_FUEL, "diesel", 2, null, 0),
    SOLAR_SI("solar_si", "machine_solar_panel_si_front", Tier.LV, 8, Kind.PASSIVE, null, 0, null, 0),
    STEAM_TURBINE("steam_turbine", "machine_steam_turbine_front", Tier.MV, 128, Kind.FLUID_FUEL, "steam", 40, null, 0),
    GAS_TURBINE("gas_turbine", "machine_gas_turbine_front", Tier.MV, 128, Kind.FLUID_FUEL, "hydrogen", 2, null, 0),
    SOLAR_GAAS("solar_gaas", "machine_solar_panel_ga_as_front", Tier.HV, 64, Kind.PASSIVE, null, 0, null, 0),
    PLASMA_GENERATOR("plasma_generator", "machine_plasma_generator_front", Tier.HV, 512, Kind.FLUID_FUEL, "argon", 2, null, 0),
    FUSION_REACTOR("fusion_reactor", "machine_fusion_reactor_front", Tier.EV, 2048, Kind.FUSION, null, 0, null, 0),
    SOLID_FUEL("solid_fuel", "machine_solid_fuel_generator_front", Tier.LV, 16, Kind.SOLID, null, 0, null, 0),
    WIND_TURBINE("wind_turbine", "machine_wind_turbine_front", Tier.MV, 96, Kind.WIND, null, 0, null, 0),
    WATER_WHEEL("water_wheel", "machine_water_wheel_front", Tier.LV, 16, Kind.WATER, null, 0, null, 0),
    THERMOELECTRIC("thermoelectric", "machine_thermoelectric_generator_front", Tier.HV, 384, Kind.THERMO, null, 0, null, 0),
    GEOTHERMAL("geothermal", "machine_geothermal_generator_front", Tier.HV, 256, Kind.FLUID_FUEL, "lava", 4, null, 0),
    FUEL_CELL("fuel_cell", "machine_fuel_cell_front", Tier.HV, 400, Kind.DUAL_FLUID, "hydrogen", 4, "oxygen", 2),
    RTG("rtg", "machine_radioisotope_generator_front", Tier.MV, 64, Kind.RTG, null, 0, null, 0),
    SOLAR_NANO("solar_nano", "machine_solar_panel_nano_front", Tier.IV, 1024, Kind.PASSIVE, null, 0, null, 0),
    SOLAR_QUANTUM("solar_quantum", "machine_solar_panel_quantum_front", Tier.QV, 4096, Kind.PASSIVE, null, 0, null, 0),
    SOLAR_EXO("solar_exo", "machine_solar_panel_exo_front", Tier.XV, 16384, Kind.PASSIVE, null, 0, null, 0),
    PLASMA_REACTOR("plasma_reactor", "machine_plasma_reactor_front", Tier.IV, 8192, Kind.DUAL_FLUID, "argon", 4, "deuterium", 1),
    TOKAMAK("tokamak", "machine_tokamak_front", Tier.QV, 16384, Kind.FUSION, null, 0, null, 0),
    EXO_REACTOR("exo_reactor", "machine_exo_reactor_front", Tier.XV, 32768, Kind.EXO, "liquid_helium", 1, null, 0),
    CREATIVE("creative", "machine_creative_generator_front", Tier.XV, 32768, Kind.CREATIVE, null, 0, null, 0),
    TOKAMAK_XV("tokamak_xv", "machine_tokamak_xv_front", Tier.XV, 65536, Kind.FUSION, null, 0, null, 0),
    SINGULAR_REACTOR("singular_reactor", "machine_singular_reactor_front", Tier.SV, 131072, Kind.SINGULAR, null, 0, null, 0);

    public enum Kind {
        PASSIVE,
        FLUID_FUEL,
        FUSION,
        SOLID,
        WIND,
        WATER,
        THERMO,
        DUAL_FLUID,
        RTG,
        EXO,
        CREATIVE,
        SINGULAR
    }

    private static final GeneratorType[] VALUES = values();

    private final String id;
    private final String frontTexture;
    private final Tier tier;
    private final int euPerTick;
    private final Kind kind;
    @Nullable
    private final String fuelFluidId;
    private final int fuelRateMb;
    @Nullable
    private final String fuel2FluidId;
    private final int fuel2RateMb;

    GeneratorType(String id,
                  String frontTexture,
                  Tier tier,
                  int euPerTick,
                  Kind kind,
                  @Nullable String fuelFluidId,
                  int fuelRateMb,
                  @Nullable String fuel2FluidId,
                  int fuel2RateMb) {
        this.id = id;
        this.frontTexture = frontTexture;
        this.tier = tier;
        this.euPerTick = euPerTick;
        this.kind = kind;
        this.fuelFluidId = fuelFluidId;
        this.fuelRateMb = fuelRateMb;
        this.fuel2FluidId = fuel2FluidId;
        this.fuel2RateMb = fuel2RateMb;
    }

    public String id() {
        return id;
    }

    public String frontTexture() {
        return frontTexture;
    }

    public String casingTexture() {
        return "machine_casing_" + tier.name().toLowerCase(Locale.ROOT);
    }

    public Tier tier() {
        return tier;
    }

    public int euPerTick() {
        return euPerTick;
    }

    public Kind kind() {
        return kind;
    }

    @Nullable
    public String fuelFluidId() {
        return fuelFluidId;
    }

    public int fuelRateMb() {
        return fuelRateMb;
    }

    @Nullable
    public String fuel2FluidId() {
        return fuel2FluidId;
    }

    public int fuel2RateMb() {
        return fuel2RateMb;
    }

    public boolean burnsFuel() {
        return switch (kind) {
            case FLUID_FUEL, SOLID, DUAL_FLUID, EXO -> true;
            default -> false;
        };
    }

    public long ignitionThreshold() {
        return switch (this) {
            case FUSION_REACTOR -> 1_000_000L;
            case TOKAMAK, TOKAMAK_XV -> 10_000_000L;
            case EXO_REACTOR -> 100_000_000L;
            case SINGULAR_REACTOR -> 700_000_000L;
            default -> 0L;
        };
    }

    public boolean needsIgnition() {
        return ignitionThreshold() > 0L;
    }

    public boolean frontOnTop() {
        return kind == Kind.PASSIVE;
    }

    public boolean isMultiblockReactor() {
        return this == TOKAMAK || this == TOKAMAK_XV || this == SINGULAR_REACTOR;
    }

    public static GeneratorType byOrdinal(int ord) {
        return VALUES[Math.clamp(ord, 0, VALUES.length - 1)];
    }
}
