package com.sc.material;

import java.util.Locale;

/**
 * The solid intermediates of the silicon chain plus the GaAs subsystem and the
 * EUV processor/matrix stages. One constant per processing stage, in order.
 */
public enum SiliconMaterial {

    SILICA_SAND("silica_sand"),
    METALLURGICAL_SI("metallurgical_si"),
    ELECTRONIC_GRADE_SI("electronic_grade_si"),
    SI_INGOT("si_ingot"),
    SI_WAFER("si_wafer"),
    OXIDIZED_WAFER("oxidized_wafer"),
    COATED_WAFER("coated_wafer"),
    EXPOSED_WAFER("exposed_wafer"),
    ETCHED_WAFER("etched_wafer"),
    DOPED_WAFER("doped_wafer"),
    ANNEALED_WAFER("annealed_wafer"),
    METALLIZED_WAFER("metallized_wafer"),
    DIE("die"),
    TRANSISTOR("transistor"),
    MEMORY_CHIP("memory_chip"),
    CONTROLLER("controller"),
    GAAS_INGOT("ga_as_ingot"),
    GAAS_WAFER("ga_as_wafer"),
    PROCESSOR_WAFER("processor_wafer"),
    PROCESSOR("processor"),
    EXO_PROCESSOR("exo_processor"),
    SINGULAR_MATRIX("singular_matrix");

    private final String registryId;
    private final String textureName;

    SiliconMaterial(String textureName) {
        this.registryId = "silicon_material_" + name().toLowerCase(Locale.ROOT);
        this.textureName = textureName;
    }

    public String registryId() {
        return registryId;
    }

    public String textureName() {
        return textureName;
    }
}
