package com.sc.blockentity;

import com.sc.energy.GeneratorType;
import net.minecraft.nbt.CompoundTag;

/**
 * Complete 1.7.10 canonical state & pure physics math for #9 Singular Reactor (SV, 7x5x7, 131 072..196 608 EU/t).
 * Owned by BlockEntityGeneratorSC and driven from MultiblockReactorsSC.
 */
public final class SingularReactorStateSC {

    // ---- 1.7.10 canonical constants ----
    public static final long IGNITION_EU = GeneratorType.SINGULAR_REACTOR.ignitionThreshold(); // 700 000 000 EU
    public static final int CHARGE_PER_TICK = 8 * 131_072; // 1 048 576 EU/t (~33 s)
    public static final int COMPRESS_TICKS = 600;          // 30 s
    public static final int DRAIN_TICKS = 1200;            // 60 s
    public static final int PULL_TICKS = 100;              // 5 s
    public static final int BURST_TICKS = 1200;            // 60 s

    public static final double HE_PER_TICK = 12.0D;
    public static final double D_PER_TICK = 0.25D;
    public static final int HE_START = (int) (COMPRESS_TICKS * HE_PER_TICK) + 800; // 8 000 mB
    public static final int D_IGNITION = 50_000;
    public static final int ARGON_STOP = 1_000;

    public static final double START_MASS = 0.50D;
    public static final double CAPSULE_MASS = 0.10D;
    public static final double AUTO_TARGET = 0.55D;
    public static final double WINDOW_LO = 0.40D;
    public static final double WINDOW_HI = 0.70D;
    public static final double LIGHT = 0.20D;
    public static final double EVAP_MASS = 0.05D;
    public static final double FEED_CEILING = 0.98D;
    public static final double E0 = CAPSULE_MASS / 9000.0D;

    public static final int MODE_ECO = 0, MODE_NORMAL = 1, MODE_FORCE = 2;
    public static final int[] FEED_TICKS = {12000, 9000, 6000};
    public static final double AUTO_GAIN = (CAPSULE_MASS / 9000.0D) / 0.05D;
    public static final double AUTO_MAX = 2.0D * CAPSULE_MASS / 9000.0D;

    public static final int RATED = GeneratorType.SINGULAR_REACTOR.euPerTick(); // 131 072 EU/t
    public static final int MAX_OUTPUT = RATED * 3 / 2;                         // 196 608 EU/t
    public static final double RETURN_SHARE = 0.20D;                            // 140M EU on soft stop

    public static final float CONT_NO_HE = 4.0F;
    public static final float CONT_NO_D = 2.0F;
    public static final float CONT_BROKEN = 10.0F;
    public static final float CONT_LIGHT = 1.0F;
    public static final float CONT_RECOVER = 2.0F;
    public static final float CONT_ARGON = 10.0F;

    public static final int PULL_RADIUS = 8;
    public static final int EJECT_RADIUS = 24;
    public static final int EVAP_RADIUS = 32;
    public static final float PULL_LEVEL = 10.0F;
    public static final float EJECT_LEVEL = 25.0F;
    public static final float EVAP_LEVEL = 30.0F;
    public static final int SM_TANK = 4000;
    public static final int SM_PER_SECOND = 1;

    public static final int PHASE_IDLE = 0, PHASE_CHARGE = 1, PHASE_COMPRESS = 2,
            PHASE_RUN = 3, PHASE_DRAIN = 4, PHASE_PULL = 5;
    public static final int EVENT_NONE = 0, EVENT_SOFT = 1, EVENT_EJECT = 2, EVENT_EVAP = 3;
    public static final int LABEL_NONE = 0, LABEL_HE = 1, LABEL_D = 2, LABEL_AR = 3,
            LABEL_CAPSULE = 4, LABEL_STORE = 5, LABEL_FREE = 6, LABEL_OTHER = 7;

    // ---- Pure 1.7.10 physics math ----

    public static double powerFactor(double mass) {
        return mass < LIGHT ? 1.5D : mass < WINDOW_LO ? 1.2D : mass <= WINDOW_HI ? 1.0D : 0.6D;
    }

    public static int outputFor(double mass) {
        return (int) Math.min(MAX_OUTPUT, Math.round(RATED * powerFactor(mass)));
    }

    public static double evaporation(double mass) {
        return E0 * AUTO_TARGET / Math.max(0.01D, mass);
    }

    public static double feedRate(int mode, boolean auto, double mass) {
        if (mass >= FEED_CEILING) return 0.0D;
        if (auto) {
            return Math.max(0.0D, Math.min(AUTO_MAX, evaporation(mass) + AUTO_GAIN * (AUTO_TARGET - mass)));
        }
        return CAPSULE_MASS / FEED_TICKS[Math.clamp(mode, 0, 2)];
    }

    public static float containmentDelta(boolean heShort, boolean dShort, boolean buildOk, double mass) {
        float d = 0.0F;
        if (heShort) d -= CONT_NO_HE;
        if (dShort) d -= CONT_NO_D;
        if (!buildOk) d -= CONT_BROKEN;
        if (mass < LIGHT) d -= CONT_LIGHT;
        return d == 0.0F ? CONT_RECOVER : d;
    }

    public static float radiationLevelFor(double mass) {
        return mass < LIGHT ? 16.0F : mass < WINDOW_LO ? 12.0F : mass <= WINDOW_HI ? 9.0F : 6.0F;
    }

    public static int radiationRadiusFor(double mass) {
        return mass < LIGHT ? 30 : mass < WINDOW_LO ? 24 : mass <= WINDOW_HI ? 20 : 16;
    }

    public static double hawkingBillionK(double mass) {
        return 1.2D * START_MASS / Math.max(0.01D, mass);
    }

    public static int ringIndex(int dx, int dz) {
        int k = 0;
        for (int z = -1; z <= 1; z++) {
            for (int x = -1; x <= 1; x++) {
                if (x == 0 && z == 0) continue;
                if (x == dx && z == dz) return k;
                k++;
            }
        }
        return -1;
    }

    /** 0 = lead cap/floor, 1 = wall/port, 2 = gravity coil, 3 = hollow chamber air, 4 = core. */
    public static int cellRole(int dx, int dy, int dz) {
        if (Math.abs(dy) == 2) return 0;
        if (Math.abs(dx) == 3 || Math.abs(dz) == 3) return 1;
        if (dy == 0) return (dx == 0 && dz == 0) ? 4 : 3;
        return Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && (dx != 0 || dz != 0) ? 2 : 3;
    }

    // ---- Persistent & live scan state ----

    public int phase = PHASE_IDLE;
    public int phaseTicks;
    public int event = EVENT_NONE;
    public double mass;
    public double capsuleLeft;
    public double drainFrom;
    public float containment = 100.0F;
    public int feedMode = MODE_NORMAL;
    public boolean auto = true;
    public int burstTicks;
    public int burstRadius;
    public float burstLevel;
    public double heDebt, dDebt;
    public boolean heShort, dShort, noCapsule, permitted = true;
    public boolean embassySustained;

    // 60-second mass history ring buffer (0..100 %, -1 = no hole)
    private final byte[] massHist = new byte[60];
    private int massHead;

    // 7x5x7 scan telemetry
    public int coilMask;       // 16 bits (0..7 = y=-1, 8..15 = y=+1)
    public final int[] wallMask = new int[3]; // 3 wall layers (y=-1, 0, +1), 24 bits each
    public final int[] portMask = new int[3]; // 3 wall layers, 24 bits each
    public final int[] junkMask = new int[3]; // 3 interior 5x5 layers, 25 bits each
    public long capTop, capBottom;            // 49 bits each
    public int capMissing, portTanks, portStores, weakStores, dataPorts, capsulePorts, smPorts;
    public final int[] portFluid = new int[3]; // He, D, Ar (mB)
    public final int[] portCap = new int[3];   // He, D, Ar capacities (mB)
    public final String[] portMem = new String[72];
    public final int[] wallLabels = new int[72];
    public long storesHave, storesMax;

    public SingularReactorStateSC() {
        java.util.Arrays.fill(massHist, (byte) -1);
    }

    public boolean hasHole() {
        return phase == PHASE_RUN || phase == PHASE_DRAIN || phase == PHASE_PULL;
    }

    public boolean isChamberLit() {
        return phase == PHASE_COMPRESS || phase == PHASE_RUN || phase == PHASE_DRAIN || phase == PHASE_PULL;
    }

    public void recordMassSample() {
        massHead = (massHead + 1) % 60;
        massHist[massHead] = hasHole() ? (byte) Math.clamp(Math.round(mass * 100.0D), 0, 100) : (byte) -1;
    }

    /** Packs 60-second mass ring buffer (0 = newest, 59 = oldest) into 8 longs. */
    public long getMassHistoryWord(int wordIndex) {
        long w = 0L;
        int base = wordIndex * 8;
        for (int i = 0; i < 8; i++) {
            int ago = base + i;
            int val = 0xFF;
            if (ago < 60) {
                int pos = (massHead - ago + 60) % 60;
                val = massHist[pos] & 0xFF;
            }
            w |= ((long) val) << (i * 8);
        }
        return w;
    }

    public void save(CompoundTag tag) {
        tag.putInt("SingPhase", phase);
        tag.putInt("SingPhaseTicks", phaseTicks);
        tag.putInt("SingEvent", event);
        tag.putDouble("SingMass", mass);
        tag.putDouble("SingCapLeft", capsuleLeft);
        tag.putDouble("SingDrainFrom", drainFrom);
        tag.putFloat("SingCont", containment);
        tag.putInt("SingFeedMode", feedMode);
        tag.putBoolean("SingAuto", auto);
        tag.putInt("SingBurstTicks", burstTicks);
        tag.putInt("SingBurstRad", burstRadius);
        tag.putFloat("SingBurstLvl", burstLevel);
        tag.putDouble("SingHeDebt", heDebt);
        tag.putDouble("SingDDebt", dDebt);
        if (embassySustained) tag.putBoolean("SingEmbassy", true);
    }

    public void load(CompoundTag tag) {
        phase = Math.clamp(tag.getInt("SingPhase"), PHASE_IDLE, PHASE_PULL);
        phaseTicks = Math.max(0, tag.getInt("SingPhaseTicks"));
        event = Math.clamp(tag.getInt("SingEvent"), EVENT_NONE, EVENT_EVAP);
        mass = Math.clamp(tag.getDouble("SingMass"), 0.0D, 1.0D);
        capsuleLeft = Math.max(0.0D, tag.getDouble("SingCapLeft"));
        drainFrom = Math.clamp(tag.getDouble("SingDrainFrom"), 0.0D, 1.0D);
        containment = tag.contains("SingCont") ? Math.clamp(tag.getFloat("SingCont"), 0.0F, 100.0F) : 100.0F;
        feedMode = tag.contains("SingFeedMode") ? Math.clamp(tag.getInt("SingFeedMode"), 0, 2) : MODE_NORMAL;
        auto = !tag.contains("SingAuto") || tag.getBoolean("SingAuto");
        burstTicks = Math.max(0, tag.getInt("SingBurstTicks"));
        burstRadius = Math.max(0, tag.getInt("SingBurstRad"));
        burstLevel = Math.max(0.0F, tag.getFloat("SingBurstLvl"));
        heDebt = tag.getDouble("SingHeDebt");
        dDebt = tag.getDouble("SingDDebt");
        embassySustained = tag.getBoolean("SingEmbassy");
    }
}
