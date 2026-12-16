package com.sc.energy;

public enum CableType {
    COPPER_BARE("cable_copper_bare", Tier.LV, 1, 1, false),
    COPPER_INSULATED("cable_copper_insulated", Tier.LV, 2, 1, true),
    SILVER("cable_silver", Tier.MV, 2, 1, true),
    TUNGSTEN("cable_tungsten", Tier.HV, 3, 2, true),
    SUPERCONDUCTOR("cable_superconductor", Tier.EV, 4, 0, true),
    NIOBIUM_TITANIUM("cable_niobium_titanium", Tier.IV, 4, 0, true),
    QUANTUM("cable_quantum", Tier.QV, 4, 0, true),
    EXO("cable_exo", Tier.XV, 4, 0, true),
    SINGULAR("cable_singular", Tier.SV, 4, 0, true);

    public final String id;
    public final Tier tier;
    public final int maxAmps;
    public final int lossPerBlock;
    public final boolean insulated;

    CableType(
            String id,
            Tier tier,
            int maxAmps,
            int lossPerBlock,
            boolean insulated
    ) {
        this.id = id;
        this.tier = tier;
        this.maxAmps = maxAmps;
        this.lossPerBlock = lossPerBlock;
        this.insulated = insulated;
    }

    /**
     * Maximum aggregate throughput in EU per tick.
     * Individual packets remain subject to the voltage limit.
     */
    public long maxThroughput() {
        return (long) tier.getVoltage() * maxAmps;
    }
}
