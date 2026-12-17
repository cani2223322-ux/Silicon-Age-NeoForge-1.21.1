package com.sc.substrate;

public final class SubstrateEnumsSC {
    private SubstrateEnumsSC() {}

    public enum SubstrateRockKind {
        CRYSTALLITE("substrate_rock_crystallite", "substrate_crystallite"),
        OXIDE_VIOLET("substrate_rock_oxide_violet", "substrate_oxide_violet"),
        OXIDE_BLUE("substrate_rock_oxide_blue", "substrate_oxide_blue"),
        OXIDE_GOLD("substrate_rock_oxide_gold", "substrate_oxide_gold"),
        OXIDE_GREEN("substrate_rock_oxide_green", "substrate_oxide_green"),
        COPPER_TRACE("substrate_rock_copper_trace", "substrate_copper_trace"),
        TRACE_NODE("substrate_rock_trace_node", "substrate_trace_node"),
        QUARTZ_TURF("substrate_rock_quartz_turf", "substrate_turf_side"),
        SETTLEMENT_BRICK("substrate_rock_settlement_brick", "substrate_settlement_brick"),
        MONOCRYSTAL("substrate_rock_monocrystal", "substrate_monocrystal");

        private final String id;
        private final String texture;

        SubstrateRockKind(String id, String texture) {
            this.id = id;
            this.texture = texture;
        }

        public String id() { return id; }
        public String texture() { return texture; }
        public boolean isTrace() { return this == COPPER_TRACE || this == TRACE_NODE; }
        public boolean dropsMetallurgicalSi() { return this == MONOCRYSTAL; }
        public boolean isTurf() { return this == QUARTZ_TURF; }
        public String topTexture() { return this == QUARTZ_TURF ? "substrate_turf_top" : texture; }
        public String bottomTexture() { return this == QUARTZ_TURF ? "substrate_crystallite" : texture; }
    }

    public enum SubstrateWildKind {
        SINGULAR_GLASS("wild_singular_glass", "substrate_singular_glass", 0, true, false),
        PILLAR_CORE("wild_pillar_core", "substrate_pillar_core", 15, true, false),
        WIREWEED("wild_wireweed", "substrate_wireweed", 0, false, true),
        DIODE_MOSS("wild_diode_moss", "substrate_diode_moss", 5, false, true),
        FUMAROLE("wild_fumarole", "substrate_fumarole", 4, true, false),
        ARC_CRACK("wild_arc_crack", "substrate_arc_crack", 11, true, false),
        ION_GEYSER("wild_ion_geyser", "substrate_ion_geyser", 9, true, false),
        CRACKED_RTG("wild_cracked_rtg", "substrate_cracked_rtg", 3, true, false);

        private final String id;
        private final String texture;
        private final int light;
        private final boolean unbreakable;
        private final boolean crossFlora;

        SubstrateWildKind(String id, String texture, int light, boolean unbreakable, boolean crossFlora) {
            this.id = id;
            this.texture = texture;
            this.light = light;
            this.unbreakable = unbreakable;
            this.crossFlora = crossFlora;
        }

        public String id() { return id; }
        public String texture() { return texture; }
        public int light() { return light; }
        public boolean unbreakable() { return unbreakable; }
        public boolean isCrossFlora() { return crossFlora; }
    }

    public enum RuinBlockKind {
        RUIN_METAL("ruin_ruin_metal", 0),
        BURNT_COIL("ruin_burnt_coil", 0),
        BURNT_PANEL("ruin_burnt_panel", 0),
        MACHINE_HUSK("ruin_machine_husk", 0),
        TANK_HUSK("ruin_tank_husk", 0),
        VAULT_PLATING("ruin_vault_plating", 0),
        VAULT_LAMP("ruin_vault_lamp", 12),
        CAMP_TARP("ruin_camp_tarp", 0);

        private final String id;
        private final int light;

        RuinBlockKind(String id, int light) {
            this.id = id;
            this.light = light;
        }

        public String id() { return id; }
        public String texture() { return id; }
        public int light() { return light; }
    }

    public enum CampBlockKind {
        STOLEN_SOLAR("camp_stolen_solar"),
        STOLEN_PAD("camp_stolen_pad"),
        CAMP_SAFE("camp_camp_safe"),
        CAMP_SAFE_OPEN("camp_camp_safe_open"),
        STOLEN_FIELD("camp_stolen_field");

        private final String id;

        CampBlockKind(String id) {
            this.id = id;
        }

        public String id() { return id; }
        public String topTexture() { return id; }
        public String sideTexture() { return this == STOLEN_FIELD ? "camp_stolen_field" : "camp_side"; }
    }

    public enum ArenaBlockKind {
        BREAKDOWN_CONSOLE("arena_breakdown_console", 7, true),
        COIL_PEDESTAL("arena_coil_pedestal", 4, true),
        ARENA_COLUMN("arena_arena_column", 0, false),
        ARENA_FLOOR("arena_arena_floor", 0, false),
        ARENA_WALL("arena_arena_wall", 0, false),
        ARENA_LAMP("arena_arena_lamp", 12, false);

        private final String id;
        private final int light;
        private final boolean hasDistinctTop;

        ArenaBlockKind(String id, int light, boolean hasDistinctTop) {
            this.id = id;
            this.light = light;
            this.hasDistinctTop = hasDistinctTop;
        }

        public String id() { return id; }
        public String sideTexture() { return id; }
        public String topTexture() { return hasDistinctTop ? id + "_top" : id; }
        public int light() { return light; }
        public boolean hasDistinctTop() { return hasDistinctTop; }
    }

    public enum AirfieldBlockKind {
        RUNWAY("embassy_airfield_runway", 0),
        SHOULDER("embassy_airfield_shoulder", 0),
        APRON("embassy_airfield_apron", 0),
        MARK_WHITE("embassy_airfield_mark_white", 0),
        MARK_YELLOW("embassy_airfield_mark_yellow", 0),
        LIGHT_EDGE("embassy_airfield_light_edge", 12),
        LIGHT_END("embassy_airfield_light_end", 12),
        LIGHT_TAXI("embassy_airfield_light_taxi", 10),
        LIGHT_THRESHOLD("embassy_airfield_light_threshold", 14);

        private final String id;
        private final int light;

        AirfieldBlockKind(String id, int light) {
            this.id = id;
            this.light = light;
        }

        public String id() { return id; }
        public String texture() { return id; }
        public int light() { return light; }
    }

    public enum RelicKind {
        CAMP_KEY("relic_camp_key"),
        KEY_FRAGMENT("relic_key_fragment"),
        SEALED_CRUMB("relic_sealed_crumb"),
        BREAKDOWN_KEY("relic_breakdown_key"),
        BREAKDOWN_MATRIX("relic_breakdown_matrix");

        private final String id;

        RelicKind(String id) {
            this.id = id;
        }

        public String id() { return id; }
        public String texture() { return id; }
    }

    public enum BreachProtocolKind {
        DEAF_COILS("breach_protocol_deaf_coils"),
        ECLIPSE_SHADOW("breach_protocol_eclipse_shadow"),
        JAMMING("breach_protocol_jamming"),
        SHORT_FUSE("breach_protocol_short_fuse"),
        SWARM("breach_protocol_swarm");

        private final String id;

        BreachProtocolKind(String id) {
            this.id = id;
        }

        public String id() { return id; }
        public String texture() { return id; }
    }
}
