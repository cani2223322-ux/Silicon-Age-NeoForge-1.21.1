package com.sc.logistics;

public enum PipeType {
    COPPER("pipe_copper", 400, false),
    STEEL("pipe_steel", 1000, false),
    PTFE("pipe_ptfe", 300, true),
    TITANIUM("pipe_titanium", 1500, false);

    public static final int CORROSION_TICKS = 200;
    private static final PipeType[] VALUES = values();

    public final String id;
    public final int throughputMbPerTick;
    public final boolean chemicallyResistant;

    PipeType(String id, int throughputMbPerTick, boolean chemicallyResistant) {
        this.id = id;
        this.throughputMbPerTick = throughputMbPerTick;
        this.chemicallyResistant = chemicallyResistant;
    }

    public String id() {
        return id;
    }

    public int throughput() {
        return throughputMbPerTick;
    }

    public boolean isChemicallyResistant() {
        return chemicallyResistant;
    }

    public static PipeType byOrdinal(int ord) {
        if (ord <= 0) {
            return VALUES[0];
        }
        if (ord >= VALUES.length) {
            return VALUES[VALUES.length - 1];
        }
        return VALUES[ord];
    }
}
