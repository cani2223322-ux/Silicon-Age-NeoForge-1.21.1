package com.sc.machine;

import com.sc.energy.Tier;
import java.util.Set;

public enum PlantKind {
    ORES("factory", Tier.MV, 5, 3, false, 40_000L, 16_000),
    ORES_ADV("factory_adv", Tier.HV, 7, 5, false, 400_000L, 32_000),
    CHEMISTRY("factory_chem", Tier.HV, 5, 3, false, 400_000L, 32_000),
    CHEMISTRY_ADV("factory_chem_adv", Tier.EV, 7, 5, false, 1_600_000L, 64_000),
    ELECTRONICS("factory_elec", Tier.HV, 5, 3, true, 400_000L, 32_000),
    ELECTRONICS_ADV("factory_elec_adv", Tier.HV, 7, 5, true, 800_000L, 64_000);

    private static final PlantKind[] VALUES = values();
    public static final int MIN_HEIGHT = 3;

    private final String prefix;
    private final Tier baseTier;
    private final int footprintSide;
    private final int maxHeight;
    private final boolean hasRadiator;
    private final long baseEnergyBuffer;
    private final int baseTankCapacityMb;
    private final Set<MachineType> allowedInteriorMachines;

    PlantKind(
            String prefix,
            Tier baseTier,
            int footprintSide,
            int maxHeight,
            boolean hasRadiator,
            long baseEnergyBuffer,
            int baseTankCapacityMb
    ) {
        this.prefix = prefix;
        this.baseTier = baseTier;
        this.footprintSide = footprintSide;
        this.maxHeight = maxHeight;
        this.hasRadiator = hasRadiator;
        this.baseEnergyBuffer = baseEnergyBuffer;
        this.baseTankCapacityMb = baseTankCapacityMb;
        this.allowedInteriorMachines = computeInteriorMachines();
    }

    private Set<MachineType> computeInteriorMachines() {
        return switch (this) {
            case ORES -> Set.of(
                    MachineType.CRUSHER,
                    MachineType.ORE_WASHER,
                    MachineType.CENTRIFUGE,
                    MachineType.ELECTRIC_FURNACE,
                    MachineType.INDUCTION_FURNACE
            );
            case ORES_ADV -> Set.of(
                    MachineType.CRUSHER,
                    MachineType.ORE_WASHER,
                    MachineType.CENTRIFUGE,
                    MachineType.ELECTRIC_FURNACE,
                    MachineType.INDUCTION_FURNACE,
                    MachineType.KILN,
                    MachineType.CHLOR_ALKALI_ELECTROLYZER,
                    MachineType.CHEM_REACTOR,
                    MachineType.BLAST_FURNACE
            );
            case CHEMISTRY, CHEMISTRY_ADV -> Set.of(
                    MachineType.CHEM_REACTOR,
                    MachineType.CHLOR_ALKALI_ELECTROLYZER,
                    MachineType.AIR_SEPARATOR,
                    MachineType.REFINERY
            );
            case ELECTRONICS -> Set.of(
                    MachineType.WIRE_SAW,
                    MachineType.OXIDATION_FURNACE,
                    MachineType.PHOTORESIST_COATER,
                    MachineType.STEPPER,
                    MachineType.STEPPER_EV,
                    MachineType.ETCHING_BATH,
                    MachineType.ION_IMPLANTER,
                    MachineType.SPUTTERER,
                    MachineType.DICING_SAW
            );
            case ELECTRONICS_ADV -> Set.of(
                    MachineType.WIRE_SAW,
                    MachineType.OXIDATION_FURNACE,
                    MachineType.PHOTORESIST_COATER,
                    MachineType.STEPPER,
                    MachineType.STEPPER_EV,
                    MachineType.ETCHING_BATH,
                    MachineType.ION_IMPLANTER,
                    MachineType.SPUTTERER,
                    MachineType.DICING_SAW,
                    MachineType.ROLLING_MACHINE,
                    MachineType.CHEM_REACTOR,
                    MachineType.PACKAGER,
                    MachineType.KILN,
                    MachineType.EUV_LITHOGRAPH
            );
        };
    }

    public String prefix() {
        return prefix;
    }

    public Tier baseTier() {
        return baseTier;
    }

    public int footprintSide() {
        return footprintSide;
    }

    public int minHeight() {
        return MIN_HEIGHT;
    }

    public int maxHeight() {
        return maxHeight;
    }

    public boolean hasRadiator() {
        return hasRadiator;
    }

    public long baseEnergyBuffer() {
        return baseEnergyBuffer;
    }

    public int baseTankCapacityMb() {
        return baseTankCapacityMb;
    }

    public boolean supportsPart(PlantPartKind part) {
        return part != PlantPartKind.RADIATOR || hasRadiator;
    }

    public String blockId(PlantPartKind part) {
        return prefix + "_" + part.suffix();
    }

    public Set<MachineType> allowedInteriorMachines() {
        return allowedInteriorMachines;
    }

    public static PlantKind byOrdinal(int ord) {
        return VALUES[Math.clamp(ord, 0, VALUES.length - 1)];
    }
}
