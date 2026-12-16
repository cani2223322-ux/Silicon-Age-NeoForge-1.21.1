package com.sc.material;

/**
 * Plain material/component items that need no custom item class or metadata.
 * The id is the registry id and item texture name.
 */
public enum SimpleComponentId {

    // Early intermediates
    COKE("coke"),
    LEAD_FRAME_3("lead_frame3"),
    LEAD_FRAME_16("lead_frame16"),
    LEAD_FRAME_40("lead_frame40"),
    COMPOUND("compound"),
    RUBBER("rubber"),
    RUBBER_BLUE("rubber_blue"),
    RUBBER_HEAT_RESIST("rubber_heat_resist"),
    LATEX("latex"),
    AL_FOIL("al_foil"),
    LIQUID_HE_CELL("liquid_he_cell"),
    DEUTERIUM_CELL("deuterium_cell"),

    // Simple components
    PTFE_SHEET("ptfe_sheet"),
    CERAMIC_ROD("ceramic_rod"),
    DIELECTRIC("dielectric"),
    RESISTOR("resistor"),
    CAPACITOR("capacitor"),
    TANTALUM_CAPACITOR("tantalum_capacitor"),
    CERAMIC_PACKAGE("ceramic_package"),
    COMBUSTION_CHAMBER("combustion_chamber"),
    AL_FRAME("al_frame"),
    TI_FRAME("ti_frame"),
    TURBINE_BLADE_TUNGSTEN("turbine_blade_tungsten"),
    TURBINE_BLADE_TITANIUM("turbine_blade_titanium"),
    TI_CASING("ti_casing"),
    QUARTZ_CHAMBER("quartz_chamber"),
    NB3_SN_COIL("nb3_sn_coil"),
    LI_BLANKET_MODULE("li_blanket_module"),
    POLYMER_PLATE("polymer_plate"),
    TI_PLATE("ti_plate"),
    POWER_CORE_FRAME("power_core_frame"),
    W_TI_PLATE("w_ti_plate"),
    NB3_SN_PLATE("nb3_sn_plate"),
    HE_LOOP_MODULE("he_loop_module"),
    HFO2_DIE("hfo2_die"),
    LENS("lens"),
    SENSOR("sensor"),
    POLYMER_HANDLE("polymer_handle"),
    FOCUS_LENS("focus_lens"),
    ENERGY_CELL_LV("energy_cell_lv"),
    ENERGY_CELL_MV("energy_cell_mv"),
    ENERGY_CELL_HV("energy_cell_hv"),
    STEEL_CASING("steel_casing"),
    COPPER_COIL("copper_coil"),
    W_BARREL("w_barrel"),
    QUARTZ_EMITTER("quartz_emitter"),
    SPUTTER_BACKING("sputter_backing"),
    NB3_SN_INGOT("nb3_sn_ingot"),
    FUSION_CORE("fusion_core"),

    // Singular reactor fuel
    MATTER_CAPSULE("matter_capsule", 16, true);

    private final String id;
    private final int maxStackSize;
    private final boolean rare;
    private final String bookEntryKey;

    SimpleComponentId(String id) {
        this(id, 64, false);
    }

    SimpleComponentId(String id, int maxStackSize, boolean rare) {
        this.id = id;
        this.maxStackSize = maxStackSize;
        this.rare = rare;
        this.bookEntryKey = id;
    }

    public String id() {
        return id;
    }

    public int maxStackSize() {
        return maxStackSize;
    }

    public boolean isRare() {
        return rare;
    }

    public String bookEntryKey() {
        return bookEntryKey;
    }
}
