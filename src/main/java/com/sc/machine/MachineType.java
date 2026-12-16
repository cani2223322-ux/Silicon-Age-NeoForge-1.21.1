package com.sc.machine;

import com.sc.energy.Tier;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public enum MachineType {
    CRUSHER("crusher", Tier.LV, 8, false),
    ORE_WASHER("ore_washer", Tier.LV, 10, false),
    BLAST_FURNACE("blast_furnace", Tier.HV, 400, true),
    CHEM_REACTOR("chem_reactor", Tier.MV, 100, false),
    CVD_CHAMBER("cvd_chamber", Tier.MV, 120, false),
    CZOCHRALSKI_PULLER("czochralski_puller", Tier.HV, 480, true),
    CZOCHRALSKI_PULLER_EV("czochralski_puller_ev", Tier.EV, 1900, true),
    WIRE_SAW("wire_saw", Tier.MV, 60, false),
    OXIDATION_FURNACE("oxidation_furnace", Tier.MV, 90, false),
    PHOTORESIST_COATER("photoresist_coater", Tier.MV, 50, false),
    STEPPER("stepper", Tier.HV, 450, true),
    STEPPER_EV("stepper_ev", Tier.EV, 1800, true),
    ETCHING_BATH("etching_bath", Tier.MV, 70, false),
    ION_IMPLANTER("ion_implanter", Tier.HV, 400, true),
    SPUTTERER("sputterer", Tier.MV, 110, false),
    DICING_SAW("dicing_saw", Tier.LV, 20, false),
    PACKAGER("packager", Tier.MV, 80, false),
    CENTRIFUGE("centrifuge", Tier.MV, 100, false),
    CHLOR_ALKALI_ELECTROLYZER("chlor_alkali_electrolyzer", Tier.MV, 90, false),
    AIR_SEPARATOR("air_separator", Tier.HV, 200, false),
    REFINERY("refinery", Tier.HV, 250, false),
    ROLLING_MACHINE("rolling_machine", Tier.LV, 30, false),
    UPGRADE_STATION_MV("upgrade_station_mv", Tier.MV, 120, false),
    UPGRADE_STATION_HV("upgrade_station_hv", Tier.HV, 450, false),
    UPGRADE_STATION_EV("upgrade_station_ev", Tier.EV, 1800, false),
    KILN("kiln", Tier.LV, 15, false),
    FLUID_CELL_FILLER("fluid_cell_filler", Tier.LV, 10, false),
    BOILER_LV("boiler_lv", Tier.LV, 25, false),
    BOILER_MV("boiler_mv", Tier.MV, 90, false),
    ELECTRIC_FURNACE("electric_furnace", Tier.LV, 4, false),
    INDUCTION_FURNACE("induction_furnace", Tier.MV, 24, false),
    MATTER_COMPRESSOR("matter_compressor", Tier.IV, 2048, false),
    EUV_LITHOGRAPH("euv_lithograph", Tier.QV, 8000, true),
    WATER_PUMP("water_pump", Tier.LV, 2, false),
    PLANTATION("plantation", Tier.LV, 8, false);

    private static final MachineType[] VALUES = values();

    public final String id;
    public final Tier tier;
    public final int euPerTick;
    public final boolean heatCapable;

    MachineType(String id, Tier tier, int euPerTick, boolean heatCapable) {
        this.id = id;
        this.tier = tier;
        this.euPerTick = euPerTick;
        this.heatCapable = heatCapable;
    }

    public String id() {
        return id;
    }

    public Tier tier() {
        return tier;
    }

    public int euPerTick() {
        return euPerTick;
    }

    public boolean isHeatCapable() {
        return heatCapable;
    }

    public String frontTexture() {
        return "machine_" + id + "_front";
    }

    public String casingTexture() {
        return "machine_casing_" + tier.name().toLowerCase(Locale.ROOT);
    }

    public boolean isSmelter() {
        return switch (this) {
            case BLAST_FURNACE, KILN, ELECTRIC_FURNACE, INDUCTION_FURNACE -> true;
            default -> false;
        };
    }

    public int smeltStreams() {
        return switch (this) {
            case BLAST_FURNACE, INDUCTION_FURNACE -> 2;
            case KILN, ELECTRIC_FURNACE -> 1;
            default -> 0;
        };
    }

    public boolean isCompressor() {
        return this == MATTER_COMPRESSOR;
    }

    public boolean isPump() {
        return this == WATER_PUMP;
    }

    public boolean isPlantation() {
        return this == PLANTATION;
    }

    public static MachineType byOrdinal(int ord) {
        return VALUES[Math.clamp(ord, 0, VALUES.length - 1)];
    }

    @Nullable
    public static MachineType byId(String id) {
        if (id == null) {
            return null;
        }
        for (MachineType type : VALUES) {
            if (type.id.equalsIgnoreCase(id)) {
                return type;
            }
        }
        return null;
    }
}
