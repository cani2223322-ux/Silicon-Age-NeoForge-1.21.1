package com.sc.debug;

import com.sc.block.BlockEnergyBankControllerSC;
import com.sc.block.BlockEnergyBankPortSC;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.block.BlockTankSC;
import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.blockentity.FieldShapeSC;
import com.sc.blockentity.MultiblockReactorsSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.bridge.BridgeCoreSC;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.FieldMode;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.init.SCContent4;
import com.sc.init.SCContent5;
import com.sc.init.SCContent6;
import com.sc.init.SCContent7;
import com.sc.init.SCContent8;
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.machine.UpgradeType;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;

/**
 * Generates a complete Silicon Age exhibition / showcase area on a flat pad:
 * 1) Every standalone machine, generator, storage, transformer, wireless block,
 *    farm, quarry, station, and tank grouped by Tier (LV..SV), 3 empty blocks apart.
 * 2) Every multiblock in the mod (including all size/height variants:
 *    7x3x7 / 7x4x7 / 7x5x7 factories, 3x3x3 / 5x5x5 / 7x7x7 energy banks,
 *    reactors, and 5x5 / 7x7 bridges), 5 empty blocks apart, pre-scanned and formed.
 */
public final class ShowcaseWorldBuilderSC {
    public static final int MACHINE_GAP = 3;
    public static final int MACHINE_STEP = MACHINE_GAP + 1;
    public static final int TIER_ROW_STEP_Z = 6;
    public static final int MULTIBLOCK_GAP = 5;
    public static final int MULTIBLOCK_ROW_GAP_Z = 8;

    private ShowcaseWorldBuilderSC() {}

    public record BuildSummary(
            BlockPos origin,
            BlockPos fieldCenter,
            boolean fieldActive,
            int totalMachines,
            int totalMultiblocks,
            int formedMultiblocks,
            List<String> failedMultiblocks,
            int minX,
            int maxX,
            int minZ,
            int maxZ
    ) {}

    public static BuildSummary build(ServerLevel level, BlockPos origin) {
        return build(level, origin, true);
    }

    public static BuildSummary build(ServerLevel level, BlockPos origin, boolean buildFloor) {
        Map<Tier, List<Block>> byTier = collectStandaloneBlocksByTier();

        int maxMachinesInRow = 0;
        for (List<Block> row : byTier.values()) {
            maxMachinesInRow = Math.max(maxMachinesInRow, row.size());
        }
        int machinesMaxX = origin.getX() + Math.max(0, maxMachinesInRow - 1) * MACHINE_STEP + 2;
        int machinesEndZ = origin.getZ() + Tier.values().length * TIER_ROW_STEP_Z;

        // Multiblock layout extents:
        // Row M1: ORES(5), ORES_ADV(7x3, 7x4, 7x5), CHEMISTRY(5) -> width = 5+5+7+5+7+5+7+5+5 = 51
        // Row M2: CHEMISTRY_ADV(7x3, 7x4, 7x5), ELECTRONICS(5), ELECTRONICS_ADV(7x3, 7x4, 7x5) -> width = 7*6+5 + 6*5 = 77
        // Row M3: TOKAMAK(3), TOKAMAK_XV(7), SINGULAR(7), BANK(3,5,7), BRIDGE5(5), BRIDGE7(9) -> width = 46 + 7*5 = 81
        int multiStartZ = machinesEndZ + 4;
        int mRow1Z = multiStartZ;
        int mRow2Z = mRow1Z + 7 + MULTIBLOCK_ROW_GAP_Z;
        int mRow3Z = mRow2Z + 7 + MULTIBLOCK_ROW_GAP_Z;

        int padMinX = origin.getX() - 6;
        int padMaxX = Math.max(machinesMaxX + 4, origin.getX() + 92);
        int padMinZ = origin.getZ() - 5;
        int padMaxZ = mRow3Z + 12;
        int baseY = origin.getY();

        // Force-load all chunks covering the exhibition pad so every multiblock scan sees loaded chunks.
        for (int cx = (padMinX - 8) >> 4; cx <= (padMaxX + 8) >> 4; cx++) {
            for (int cz = (padMinZ - 8) >> 4; cz <= (padMaxZ + 8) >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }

        // Clear air volume and lay clean industrial floor.
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState floor = Blocks.SMOOTH_STONE.defaultBlockState();
        BlockState trim = Blocks.POLISHED_ANDESITE.defaultBlockState();
        for (int x = padMinX; x <= padMaxX; x++) {
            for (int z = padMinZ; z <= padMaxZ; z++) {
                if (buildFloor) {
                    boolean border = x == padMinX || x == padMaxX || z == padMinZ || z == padMaxZ
                            || z == multiStartZ - 2;
                    level.setBlock(new BlockPos(x, baseY - 1, z), border ? trim : floor, 2);
                }
                for (int y = baseY; y <= baseY + 11; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (!level.getBlockState(p).isAir()) {
                        level.setBlock(p, air, 2);
                    }
                }
            }
        }

        // Welcome sign at start
        placeSign(level, new BlockPos(origin.getX() - 3, baseY, origin.getZ() - 2),
                "Silicon Age", "Выставка мода", "Машины: 3 бл.", "Мультибл: 5 бл.");

        // ---------------------------------------------------------------------
        // ZONE A: Standalone machines, generators & mechanisms grouped by Tier
        // ---------------------------------------------------------------------
        int totalMachines = 0;
        int tierIndex = 0;
        for (Tier tier : Tier.values()) {
            List<Block> blocks = byTier.get(tier);
            int rowZ = origin.getZ() + tierIndex * TIER_ROW_STEP_Z;
            placeSign(level, new BlockPos(origin.getX() - 3, baseY, rowZ),
                    "УРОВЕНЬ " + tier.name(),
                    tier.getVoltage() + " EU/t",
                    "Блоков: " + blocks.size(),
                    "Шаг: 3 блока");
            for (int i = 0; i < blocks.size(); i++) {
                BlockPos pos = new BlockPos(origin.getX() + i * MACHINE_STEP, baseY, rowZ);
                placeFacingNorth(level, pos, blocks.get(i));
                if (level.getBlockEntity(pos) instanceof BlockEntityEnergyBase eb) {
                    eb.setPowerOn(false);
                }
                totalMachines++;
            }
            tierIndex++;
        }

        // ---------------------------------------------------------------------
        // ZONE B: All Multiblocks & All Size/Height Variants (gap = 5 blocks)
        // ---------------------------------------------------------------------
        List<String> failed = new ArrayList<>();
        int totalMultiblocks = 0;
        int formedMultiblocks = 0;

        // Row M1: Ore & Basic Chem Plants (100% filled with site-optimal all-lines layouts)
        int curX = origin.getX();
        placeSign(level, new BlockPos(curX - 3, baseY, mRow1Z),
                "МУЛЬТИБЛОКИ 1", "Заводы руд", "и Химзавод", "Макс. схемы");

        if (placeFactory(level, curX, baseY, mRow1Z, PlantKind.ORES, 3,
                "Завод руд MV", "5x3x5",
                optimalFactoryInterior(PlantKind.ORES, 3), false)) {
            formedMultiblocks++;
        } else failed.add("ORES 5x3x5");
        totalMultiblocks++;
        curX += 5 + MULTIBLOCK_GAP;

        for (int h = 3; h <= 5; h++) {
            if (placeFactory(level, curX, baseY, mRow1Z, PlantKind.ORES_ADV, h,
                    "Улучш. руд HV", "7x" + h + "x7",
                    optimalFactoryInterior(PlantKind.ORES_ADV, h), true)) {
                formedMultiblocks++;
            } else failed.add("ORES_ADV 7x" + h + "x7");
            totalMultiblocks++;
            curX += 7 + MULTIBLOCK_GAP;
        }

        if (placeFactory(level, curX, baseY, mRow1Z, PlantKind.CHEMISTRY, 3,
                "Химзавод HV", "5x3x5",
                optimalFactoryInterior(PlantKind.CHEMISTRY, 3), false)) {
            formedMultiblocks++;
        } else failed.add("CHEMISTRY 5x3x5");
        totalMultiblocks++;

        // Row M2: Adv Chemistry + Electronics + Adv Electronics (all heights, 100% filled!)
        curX = origin.getX();
        placeSign(level, new BlockPos(curX - 3, baseY, mRow2Z),
                "МУЛЬТИБЛОКИ 2", "Улучш. хим и", "Электроника", "Макс. 7x3/4/5");

        for (int h = 3; h <= 5; h++) {
            if (placeFactory(level, curX, baseY, mRow2Z, PlantKind.CHEMISTRY_ADV, h,
                    "Улучш. хим EV", "7x" + h + "x7",
                    optimalFactoryInterior(PlantKind.CHEMISTRY_ADV, h), true)) {
                formedMultiblocks++;
            } else failed.add("CHEMISTRY_ADV 7x" + h + "x7");
            totalMultiblocks++;
            curX += 7 + MULTIBLOCK_GAP;
        }

        if (placeFactory(level, curX, baseY, mRow2Z, PlantKind.ELECTRONICS, 3,
                "Электроника HV", "5x3x5",
                optimalFactoryInterior(PlantKind.ELECTRONICS, 3), false)) {
            formedMultiblocks++;
        } else failed.add("ELECTRONICS 5x3x5");
        totalMultiblocks++;
        curX += 5 + MULTIBLOCK_GAP;

        for (int h = 3; h <= 5; h++) {
            if (placeFactory(level, curX, baseY, mRow2Z, PlantKind.ELECTRONICS_ADV, h,
                    "Улучш. эл. HV", "7x" + h + "x7",
                    optimalFactoryInterior(PlantKind.ELECTRONICS_ADV, h), false)) {
                formedMultiblocks++;
            } else failed.add("ELECTRONICS_ADV 7x" + h + "x7");
            totalMultiblocks++;
            curX += 7 + MULTIBLOCK_GAP;
        }

        // Row M3: Reactors + Energy Banks (3/5/7) + Bridges (5x5 & 7x7)
        curX = origin.getX();
        placeSign(level, new BlockPos(curX - 3, baseY, mRow3Z),
                "МУЛЬТИБЛОКИ 3", "Реакторы,", "Энергобанки", "и Мосты");

        if (placeTokamakQv(level, curX, baseY, mRow3Z)) formedMultiblocks++;
        else failed.add("TOKAMAK QV 3x1x3");
        totalMultiblocks++;
        curX += 3 + MULTIBLOCK_GAP;

        if (placeTokamakXv(level, curX, baseY, mRow3Z)) formedMultiblocks++;
        else failed.add("TOKAMAK XV 7x3x7");
        totalMultiblocks++;
        curX += 7 + MULTIBLOCK_GAP;

        if (placeSingularReactor(level, curX, baseY, mRow3Z)) formedMultiblocks++;
        else failed.add("SINGULAR REACTOR 7x5x7");
        totalMultiblocks++;
        curX += 7 + MULTIBLOCK_GAP;

        for (int n : new int[]{3, 5, 7}) {
            if (placeEnergyBank(level, curX, baseY, mRow3Z, n)) formedMultiblocks++;
            else failed.add("ENERGY BANK " + n + "x" + n + "x" + n);
            totalMultiblocks++;
            curX += n + MULTIBLOCK_GAP;
        }

        if (placeGroundBridge(level, curX, baseY, mRow3Z)) formedMultiblocks++;
        else failed.add("GROUND BRIDGE 5x5");
        totalMultiblocks++;
        curX += 5 + MULTIBLOCK_GAP;

        if (placeSpaceBridge(level, curX, baseY, mRow3Z)) formedMultiblocks++;
        else failed.add("SPACE BRIDGE 7x7");
        totalMultiblocks++;

        // ---------------------------------------------------------------------
        // CENTRAL FORCE FIELD: active full-pad anti-mob shield powered by Creative Generator
        // ---------------------------------------------------------------------
        int centerX = (padMinX + padMaxX) / 2;
        int centerZ = origin.getZ() + Tier.values().length * TIER_ROW_STEP_Z - 1;
        BlockPos fieldPos = new BlockPos(centerX, baseY, centerZ);
        int neededRange = Math.max(
                Math.max(centerX - padMinX, padMaxX - centerX),
                Math.max(centerZ - padMinZ, padMaxZ - centerZ)
        ) + 2;
        int fieldRange = FieldShapeSC.clampRange(Math.max(neededRange, FieldShapeSC.MAX_RANGE));
        boolean fieldActive = placeCentralFieldShield(level, fieldPos, fieldRange);

        // Clear any existing hostile/nuisance mobs (slimes, zombies, creepers, Lost Souls, etc.) inside the showcase pad.
        AABB padBox = new AABB(padMinX - 2, baseY - 2, padMinZ - 2, padMaxX + 2, baseY + 24, padMaxZ + 2);
        for (Entity e : level.getEntities((Entity) null, padBox, FieldGeneratorBlockEntity::isFieldBlockedMob)) {
            e.discard();
        }

        return new BuildSummary(origin, fieldPos, fieldActive, totalMachines, totalMultiblocks,
                formedMultiblocks, List.copyOf(failed), padMinX, padMaxX, padMinZ, padMaxZ);
    }

    private static boolean placeCentralFieldShield(ServerLevel level, BlockPos fieldPos, int range) {
        BlockPos genPos = fieldPos.east();
        BlockPos signPos = fieldPos.west();

        placeFacingNorth(level, fieldPos, SCContent5.FIELD_GENERATOR.get());
        placeFacingNorth(level, genPos, SCContent4.generatorBlock(GeneratorType.CREATIVE).get());
        placeSign(level, signPos,
                "Защитное поле",
                "BOX R=" + range + " H=20",
                "Без враж. мобов",
                "Питание: Творч.");

        if (level.getBlockEntity(genPos) instanceof BlockEntityGeneratorSC creativeGen) {
            creativeGen.setCreativeTier(Tier.IV);
            creativeGen.setEnergyStoredDirect(creativeGen.getMaxEnergyStored());
            creativeGen.setPowerOn(true);
            creativeGen.serverTick();
        }

        boolean active = false;
        if (level.getBlockEntity(fieldPos) instanceof FieldGeneratorBlockEntity fg) {
            fg.getUpgradeInventory().setStackInSlot(0,
                    new ItemStack(SCContent0.upgrade(UpgradeType.UNIVERSAL_TRANSFORMER).get(), 1));
            fg.getUpgradeInventory().setStackInSlot(1,
                    new ItemStack(SCContent0.upgrade(UpgradeType.ENERGY_STORAGE).get(), 1));
            fg.getUpgradeInventory().setStackInSlot(2,
                    new ItemStack(SCContent0.upgrade(UpgradeType.ENERGY_STORAGE).get(), 1));
            fg.setFieldMode(FieldMode.BOX);
            fg.setRange(range);
            fg.setCustomHeight(20);
            fg.setMobRepel(true);
            fg.setNoSpawn(true);
            fg.setNoEnder(true);
            fg.setProjectileDeflect(true);
            fg.setExplosionShield(true);
            fg.setRadiationShield(true);
            fg.setPrivateZone(false);
            fg.setPushStrangers(false);
            fg.setShowShell(true);
            fg.setShowBeams(true);
            fg.setEnergyStoredDirect(fg.getMaxEnergyStored());
            fg.setPowerOn(true);
            EnergyNetSC.instance().invalidate(level);
            fg.serverTick();
            active = fg.isFieldActive();
        }
        return active;
    }

    public static Map<Tier, List<Block>> collectStandaloneBlocksByTier() {
        Map<Tier, List<Block>> map = new EnumMap<>(Tier.class);
        for (Tier t : Tier.values()) {
            map.put(t, new ArrayList<>());
        }

        // 1. All 35 MachineTypes (Crusher + 34 extra machines)
        for (MachineType type : MachineType.values()) {
            Block b = type == MachineType.CRUSHER
                    ? SCContent0.CRUSHER.get()
                    : SCContent4.machineBlock(type).get();
            map.get(type.tier()).add(b);
        }

        // 2. All standalone GeneratorTypes (exclude multiblock reactors placed in Zone B)
        for (GeneratorType type : GeneratorType.values()) {
            if (type.isMultiblockReactor()) continue;
            Block b = type == GeneratorType.SOLID_FUEL
                    ? SCContent0.SOLID_FUEL_GENERATOR.get()
                    : SCContent4.generatorBlock(type).get();
            map.get(type.tier()).add(b);
        }

        // 3. Farms (LV)
        map.get(Tier.LV).add(SCContent5.AUTOFARM.get());
        map.get(Tier.LV).add(SCContent5.TREEFARM.get());
        map.get(Tier.LV).add(SCContent5.LIVESTOCK.get());

        // 4. Quarries (LV, MV, HV, EV, XV)
        map.get(Tier.LV).add(SCContent5.QUARRY_LV.get());
        map.get(Tier.MV).add(SCContent5.QUARRY_MV.get());
        map.get(Tier.HV).add(SCContent5.QUARRY_HV.get());
        map.get(Tier.EV).add(SCContent5.QUARRY_EV.get());
        map.get(Tier.XV).add(SCContent5.QUARRY_XV.get());

        // 5. Special machines & stations
        map.get(Tier.MV).add(SCContent7.ARMOR_STATION.get());
        map.get(Tier.MV).add(SCContent5.SHOWER.get());
        map.get(Tier.HV).add(SCContent5.FIELD_GENERATOR.get());
        map.get(Tier.HV).add(SCContent2.ENERGY_CONVERTER.get());
        map.get(Tier.XV).add(SCContent5.REPLICATOR.get());
        map.get(Tier.XV).add(SCContent2.QUANTUM_TRANSLATOR.get());
        map.get(Tier.XV).add(SCContent3.CREATIVE_FLUID_GENERATOR.get());
        map.get(Tier.SV).add(SCContent7.SINGULAR_STATION.get());
        map.get(Tier.SV).add(SCContent7.GRAV_STABILISER.get());

        // 6. Energy infrastructure by Tier: storages, charge pads, transformers, wireless TX/RX
        for (Tier t : Tier.values()) {
            map.get(t).add(SCContent2.ENERGY_STORAGES.get(t).get());
            map.get(t).add(SCContent2.CHARGE_PADS.get(t).get());
            if (t != Tier.SV) {
                map.get(t).add(SCContent2.TRANSFORMERS.get(t).get());
            }
            map.get(t).add(SCContent2.WIRELESS_TX.get(t).get());
            map.get(t).add(SCContent2.WIRELESS_RX.get(t).get());
        }

        // 7. Fluid tanks & logistics utility blocks
        map.get(Tier.LV).add(SCContent0.TANK_STEEL.get());
        map.get(Tier.LV).add(SCContent3.WATER_INTAKE.get());
        map.get(Tier.LV).add(SCContent3.DISPOSAL_TANK.get());
        map.get(Tier.LV).add(SCContent3.CONDUIT_BUNDLE.get());
        map.get(Tier.MV).add(SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TITANIUM).get());
        map.get(Tier.HV).add(SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.TUNGSTEN).get());
        map.get(Tier.IV).add(SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SUPERCONDUCTOR).get());
        map.get(Tier.SV).add(SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SINGULAR).get());

        return map;
    }

    /**
     * Computes the exact 100%-filled optimal interior layout for every factory kind and height
     * (matching SiliconAgeSite tools/build_multiblocks.py & tall_plants.py all-lines bottleneck balancing).
     */
    public static MachineType[] optimalFactoryInterior(PlantKind kind, int height) {
        int innerSide = kind.footprintSide() - 2;
        int totalPlaces = innerSide * innerSide * (height - 2);
        return switch (kind) {
            case ORES -> expandCounts(Map.of(
                    MachineType.CRUSHER, 2,
                    MachineType.ORE_WASHER, 2,
                    MachineType.CENTRIFUGE, 4,
                    MachineType.INDUCTION_FURNACE, 1
            ), List.of(MachineType.CRUSHER, MachineType.ORE_WASHER,
                    MachineType.CENTRIFUGE, MachineType.INDUCTION_FURNACE));

            case ORES_ADV -> allocateBalanced(totalPlaces - 1,
                    List.of(MachineType.CRUSHER, MachineType.ORE_WASHER, MachineType.CENTRIFUGE,
                            MachineType.INDUCTION_FURNACE, MachineType.KILN,
                            MachineType.CHLOR_ALKALI_ELECTROLYZER, MachineType.CHEM_REACTOR,
                            MachineType.BLAST_FURNACE),
                    new int[]{2328, 720, 2400, 300, 960, 2430, 528, 1392});

            case CHEMISTRY -> expandCounts(Map.of(
                    MachineType.CHEM_REACTOR, 3,
                    MachineType.CHLOR_ALKALI_ELECTROLYZER, 3,
                    MachineType.REFINERY, 2,
                    MachineType.AIR_SEPARATOR, 1
            ), List.of(MachineType.CHEM_REACTOR, MachineType.CHLOR_ALKALI_ELECTROLYZER,
                    MachineType.REFINERY, MachineType.AIR_SEPARATOR));

            case CHEMISTRY_ADV -> allocateBalanced(totalPlaces - 1,
                    List.of(MachineType.CHLOR_ALKALI_ELECTROLYZER, MachineType.CHEM_REACTOR,
                            MachineType.REFINERY, MachineType.AIR_SEPARATOR),
                    new int[]{5100, 3550, 1000, 800});

            case ELECTRONICS -> expandCounts(Map.of(
                    MachineType.WIRE_SAW, 1,
                    MachineType.OXIDATION_FURNACE, 1,
                    MachineType.PHOTORESIST_COATER, 1,
                    MachineType.STEPPER, 2,
                    MachineType.ETCHING_BATH, 1,
                    MachineType.ION_IMPLANTER, 1,
                    MachineType.SPUTTERER, 1,
                    MachineType.DICING_SAW, 1
            ), List.of(MachineType.WIRE_SAW, MachineType.OXIDATION_FURNACE,
                    MachineType.PHOTORESIST_COATER, MachineType.STEPPER,
                    MachineType.ETCHING_BATH, MachineType.ION_IMPLANTER,
                    MachineType.SPUTTERER, MachineType.DICING_SAW));

            case ELECTRONICS_ADV -> {
                List<MachineType> order = List.of(
                        MachineType.WIRE_SAW, MachineType.OXIDATION_FURNACE,
                        MachineType.PHOTORESIST_COATER, MachineType.STEPPER_EV,
                        MachineType.ETCHING_BATH, MachineType.ION_IMPLANTER,
                        MachineType.SPUTTERER, MachineType.DICING_SAW,
                        MachineType.ROLLING_MACHINE, MachineType.CHEM_REACTOR,
                        MachineType.PACKAGER, MachineType.KILN,
                        MachineType.EUV_LITHOGRAPH
                );
                if (totalPlaces == 75) {
                    // Exact 120k-tick-verified all-6-lines EUV allocation from SiliconAgeSite tall_plants.py
                    yield expandCounts(Map.ofEntries(
                            Map.entry(MachineType.WIRE_SAW, 1),
                            Map.entry(MachineType.OXIDATION_FURNACE, 7),
                            Map.entry(MachineType.PHOTORESIST_COATER, 5),
                            Map.entry(MachineType.STEPPER_EV, 8),
                            Map.entry(MachineType.ETCHING_BATH, 5),
                            Map.entry(MachineType.ION_IMPLANTER, 8),
                            Map.entry(MachineType.SPUTTERER, 5),
                            Map.entry(MachineType.DICING_SAW, 2),
                            Map.entry(MachineType.ROLLING_MACHINE, 7),
                            Map.entry(MachineType.CHEM_REACTOR, 2),
                            Map.entry(MachineType.PACKAGER, 20),
                            Map.entry(MachineType.KILN, 1),
                            Map.entry(MachineType.EUV_LITHOGRAPH, 4)
                    ), order);
                }
                // Proportional bottleneck balancing across all 13 stations (all 6 lines + EUV)
                yield allocateBalanced(totalPlaces, order,
                        new int[]{100, 700, 500, 800, 500, 800, 500, 200, 700, 200, 2000, 100, 400});
            }
        };
    }

    private static MachineType[] allocateBalanced(int places, List<MachineType> types, int[] loads) {
        int n = types.size();
        int[] counts = new int[n];
        for (int i = 0; i < n; i++) counts[i] = 1;
        int remaining = Math.max(0, places - n);
        for (int step = 0; step < remaining; step++) {
            int best = 0;
            for (int i = 1; i < n; i++) {
                // Compare loads[i]/counts[i] > loads[best]/counts[best] using exact 64-bit cross-multiplication
                if ((long) loads[i] * counts[best] > (long) loads[best] * counts[i]) {
                    best = i;
                }
            }
            counts[best]++;
        }
        List<MachineType> result = new ArrayList<>(places);
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < counts[i] && result.size() < places; k++) {
                result.add(types.get(i));
            }
        }
        return result.toArray(MachineType[]::new);
    }

    private static MachineType[] expandCounts(Map<MachineType, Integer> counts, List<MachineType> order) {
        List<MachineType> result = new ArrayList<>();
        for (MachineType type : order) {
            int n = counts.getOrDefault(type, 0);
            for (int i = 0; i < n; i++) result.add(type);
        }
        return result.toArray(MachineType[]::new);
    }

    private static boolean placeFactory(
            ServerLevel level,
            int minX,
            int baseY,
            int minZ,
            PlantKind kind,
            int height,
            String title,
            String sizeLabel,
            MachineType[] interior,
            boolean withDisposalTank
    ) {
        int side = kind.footprintSide();
        int mid = side / 2;
        BlockPos ctrlPos = new BlockPos(minX + mid, baseY + 1, minZ);

        // Compute exact radiator & socket counts required by the full-density interior layout
        int hotMachines = 0;
        long peakEu = 0L;
        boolean hasEuv = false;
        for (MachineType mt : interior) {
            peakEu += mt.euPerTick();
            if (mt == MachineType.STEPPER || mt == MachineType.STEPPER_EV
                    || mt == MachineType.ION_IMPLANTER || mt == MachineType.EUV_LITHOGRAPH) {
                hotMachines++;
            }
            if (mt == MachineType.EUV_LITHOGRAPH) hasEuv = true;
        }
        int neededRadiators = kind.hasRadiator() ? hotMachines * 2 : 0;
        long socketVolt = hasEuv ? Tier.XV.getVoltage() : kind.baseTier().getVoltage();
        int neededSockets = (int) Math.max(2L, Math.min(12L, (peakEu + socketVolt - 1L) / socketVolt));

        // Build outer shell plan in a 3D array so we can place exact sockets & roof radiators cleanly
        PlantPartKind[][][] shellPlan = new PlantPartKind[side][height][side];
        for (int dx = 0; dx < side; dx++) {
            for (int dy = 0; dy < height; dy++) {
                for (int dz = 0; dz < side; dz++) {
                    boolean shell = dx == 0 || dx == side - 1
                            || dy == 0 || dy == height - 1
                            || dz == 0 || dz == side - 1;
                    shellPlan[dx][dy][dz] = shell ? PlantPartKind.CASING : null;
                }
            }
        }

        // Front wall (dz == 0): controller + hatches + vents
        shellPlan[mid][1][0] = PlantPartKind.CONTROLLER;
        shellPlan[mid - 1][1][0] = PlantPartKind.ITEM_HATCH;
        shellPlan[mid + 1][1][0] = PlantPartKind.FLUID_HATCH;
        if (side == 7) {
            shellPlan[1][1][0] = PlantPartKind.ITEM_HATCH;
            shellPlan[side - 2][1][0] = PlantPartKind.FLUID_HATCH;
            if (kind == PlantKind.CHEMISTRY_ADV) {
                shellPlan[side - 1][1][mid - 1] = PlantPartKind.FLUID_HATCH;
                shellPlan[side - 1][1][mid + 1] = PlantPartKind.FLUID_HATCH;
            }
        } else if (kind == PlantKind.CHEMISTRY) {
            shellPlan[side - 1][1][mid] = PlantPartKind.FLUID_HATCH;
        }
        shellPlan[mid][height - 1][0] = PlantPartKind.VENT;

        // Place exact required sockets along back & side walls (keeping front wall clean)
        int placedSockets = 0;
        for (int dy = 1; dy <= height - 2 && placedSockets < neededSockets; dy++) {
            for (int dx = 1; dx < side - 1 && placedSockets < neededSockets; dx++) {
                if (shellPlan[dx][dy][side - 1] == PlantPartKind.CASING) {
                    shellPlan[dx][dy][side - 1] = PlantPartKind.SOCKET;
                    placedSockets++;
                }
            }
            for (int dz = side - 2; dz >= 1 && placedSockets < neededSockets; dz--) {
                if (shellPlan[0][dy][dz] == PlantPartKind.CASING) {
                    shellPlan[0][dy][dz] = PlantPartKind.SOCKET;
                    placedSockets++;
                }
                if (placedSockets < neededSockets && shellPlan[side - 1][dy][dz] == PlantPartKind.CASING) {
                    shellPlan[side - 1][dy][dz] = PlantPartKind.SOCKET;
                    placedSockets++;
                }
            }
        }
        if (placedSockets < neededSockets && shellPlan[mid][0][0] == PlantPartKind.CASING) {
            shellPlan[mid][0][0] = PlantPartKind.SOCKET;
            placedSockets++;
        }

        // Place exact required radiators on the roof (center-outward so 40 radiators fit cleanly in 7x7 roof)
        int placedRadiators = 0;
        for (int dz = 1; dz < side - 1 && placedRadiators < neededRadiators; dz++) {
            for (int dx = 1; dx < side - 1 && placedRadiators < neededRadiators; dx++) {
                if (shellPlan[dx][height - 1][dz] == PlantPartKind.CASING) {
                    shellPlan[dx][height - 1][dz] = PlantPartKind.RADIATOR;
                    placedRadiators++;
                }
            }
        }
        for (int dz = 0; dz < side && placedRadiators < neededRadiators; dz++) {
            for (int dx = 0; dx < side && placedRadiators < neededRadiators; dx++) {
                if (shellPlan[dx][height - 1][dz] == PlantPartKind.CASING) {
                    shellPlan[dx][height - 1][dz] = PlantPartKind.RADIATOR;
                    placedRadiators++;
                }
            }
        }
        if (shellPlan[mid][height - 1][mid] == PlantPartKind.CASING) {
            shellPlan[mid][height - 1][mid] = PlantPartKind.VENT;
        }

        // Commit outer shell blocks to world
        for (int dx = 0; dx < side; dx++) {
            for (int dy = 0; dy < height; dy++) {
                for (int dz = 0; dz < side; dz++) {
                    BlockPos p = new BlockPos(minX + dx, baseY + dy, minZ + dz);
                    PlantPartKind part = shellPlan[dx][dy][dz];
                    if (part == null) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                        continue;
                    }
                    BlockState st = SCContent6.plantBlock(kind, part).get().defaultBlockState();
                    if (st.hasProperty(BlockFactoryPartSC.FACING)) {
                        Direction face = dz == 0 ? Direction.NORTH
                                : dz == side - 1 ? Direction.SOUTH
                                : dx == 0 ? Direction.WEST : Direction.EAST;
                        st = st.setValue(BlockFactoryPartSC.FACING, face);
                    }
                    level.setBlock(p, st, 3);
                }
            }
        }

        // Fill 100% of interior cells across all levels (y = baseY + 1 .. baseY + height - 2)
        int innerSide = side - 2;
        int innerArea = innerSide * innerSide;
        int totalPlaces = innerArea * (height - 2);
        int idx = 0;
        for (; idx < interior.length && idx < totalPlaces; idx++) {
            int layer = idx / innerArea;
            int rem = idx % innerArea;
            int ix = 1 + (rem % innerSide);
            int iz = 1 + (rem / innerSide);
            BlockPos mp = new BlockPos(minX + ix, baseY + 1 + layer, minZ + iz);
            Block mb = interior[idx] == MachineType.CRUSHER
                    ? SCContent0.CRUSHER.get()
                    : SCContent4.machineBlock(interior[idx]).get();
            placeFacingNorth(level, mp, mb);
        }

        if (withDisposalTank && idx < totalPlaces) {
            int layer = idx / innerArea;
            int rem = idx % innerArea;
            int ix = 1 + (rem % innerSide);
            int iz = 1 + (rem / innerSide);
            BlockPos dp = new BlockPos(minX + ix, baseY + 1 + layer, minZ + iz);
            level.setBlock(dp, SCContent3.DISPOSAL_TANK.get().defaultBlockState(), 3);
        }

        int usedCells = Math.min(totalPlaces, interior.length + (withDisposalTank ? 1 : 0));
        placeSign(level, new BlockPos(minX + mid, baseY, minZ - 1),
                title, sizeLabel + " (" + usedCells + "/" + totalPlaces + ")",
                kind.baseTier().name() + (placedRadiators > 0 ? " R:" + placedRadiators : ""),
                "Макс. схема");

        if (level.getBlockEntity(ctrlPos) instanceof BlockEntityFactoryControllerSC ctl) {
            ctl.setPowerOn(false);
            ctl.scanStructure(level);
            BlockEntityFactoryControllerSC.serverTick(level, ctrlPos, ctl.getBlockState(), ctl);
            return ctl.isFormed() && ctl.getFormedHeight() == height;
        }
        return false;
    }

    private static boolean placeTokamakQv(ServerLevel level, int minX, int baseY, int minZ) {
        BlockPos center = new BlockPos(minX + 1, baseY, minZ + 1);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                level.setBlock(center.offset(dx, 0, dz), SCContent5.TOKAMAK_COIL.get().defaultBlockState(), 3);
            }
        }
        placeFacingNorth(level, center, SCContent4.generatorBlock(GeneratorType.TOKAMAK).get());
        placeSign(level, new BlockPos(minX + 1, baseY, minZ - 1),
                "Токамак QV", "3x1x3", "16384 EU/t", "8 катушек");
        if (level.getBlockEntity(center) instanceof BlockEntityGeneratorSC gen) {
            gen.setPowerOn(false);
            return MultiblockReactorsSC.validate(gen);
        }
        return false;
    }

    private static boolean placeTokamakXv(ServerLevel level, int minX, int baseY, int minZ) {
        BlockPos center = new BlockPos(minX + 3, baseY + 1, minZ + 3);
        Block lead = SCContent1.LEAD_BLOCK.get();
        Block glass = SCContent1.LEAD_GLASS.get();
        Block coil = SCContent5.TOKAMAK_COIL.get();

        for (int y = -1; y <= 1; y++) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    BlockPos p = center.offset(x, y, z);
                    int d = Math.max(Math.abs(x), Math.abs(z));
                    if (Math.abs(y) == 1 || d == 3) {
                        boolean panoramaWindow = y == 0 && d == 3
                                && ((Math.abs(z) == 3 && Math.abs(x) <= 1) || (Math.abs(x) == 3 && Math.abs(z) <= 1));
                        level.setBlock(p, (panoramaWindow ? glass : lead).defaultBlockState(), 3);
                    } else {
                        level.setBlock(p, coil.defaultBlockState(), 3);
                    }
                }
            }
        }
        // Wall ports (valid inside 7x3x7 lead shell: DataPort, XV Storage, 4 gas tanks)
        level.setBlock(center.offset(-2, 0, -3), SCContent5.DATA_PORT.get().defaultBlockState(), 3);
        placeFacingNorth(level, center.offset(2, 0, -3), SCContent2.ENERGY_STORAGES.get(Tier.XV).get());
        Block tankBlock = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SUPERCONDUCTOR).get();
        level.setBlock(center.offset(-3, 0, -2), tankBlock.defaultBlockState(), 3);
        level.setBlock(center.offset(-3, 0, 2), tankBlock.defaultBlockState(), 3);
        level.setBlock(center.offset(3, 0, -2), tankBlock.defaultBlockState(), 3);
        level.setBlock(center.offset(3, 0, 2), tankBlock.defaultBlockState(), 3);

        placeFacingNorth(level, center, SCContent4.generatorBlock(GeneratorType.TOKAMAK_XV).get());
        placeSign(level, new BlockPos(minX + 3, baseY, minZ - 1),
                "Токамак XV", "7x3x7", "65536 EU/t", "Свинц. корпус");
        if (level.getBlockEntity(center) instanceof BlockEntityGeneratorSC gen) {
            gen.setPowerOn(false);
            return MultiblockReactorsSC.validate(gen);
        }
        return false;
    }

    private static boolean placeSingularReactor(ServerLevel level, int minX, int baseY, int minZ) {
        BlockPos center = new BlockPos(minX + 3, baseY + 2, minZ + 3);
        Block lead = SCContent1.LEAD_BLOCK.get();
        Block glass = SCContent1.LEAD_GLASS.get();
        Block gravCoil = SCContent5.GRAVITY_COIL.get();

        for (int y = -2; y <= 2; y++) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    BlockPos p = center.offset(x, y, z);
                    int d = Math.max(Math.abs(x), Math.abs(z));
                    if (Math.abs(y) == 2 || d == 3) {
                        boolean panoramaWindow = Math.abs(y) <= 1 && d == 3
                                && ((Math.abs(z) == 3 && Math.abs(x) <= 1) || (Math.abs(x) == 3 && Math.abs(z) <= 1));
                        level.setBlock(p, (panoramaWindow ? glass : lead).defaultBlockState(), 3);
                    } else if (Math.abs(y) == 1 && d == 1) {
                        level.setBlock(p, gravCoil.defaultBlockState(), 3);
                    } else {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
        // Wall ports (capsule port, data port, SV energy storage, 3 gas tanks He/D/Ar + 1 Singular Matter tank)
        level.setBlock(center.offset(-2, -1, -3), SCContent5.CAPSULE_PORT.get().defaultBlockState(), 3);
        level.setBlock(center.offset(2, -1, -3), SCContent5.DATA_PORT.get().defaultBlockState(), 3);
        placeFacingNorth(level, center.offset(-3, -1, -2), SCContent2.ENERGY_STORAGES.get(Tier.SV).get());
        Block tankBlock = SCContent3.EXTRA_TANKS.get(BlockTankSC.TankTier.SINGULAR).get();
        level.setBlock(center.offset(-3, -1, 2), tankBlock.defaultBlockState(), 3);
        level.setBlock(center.offset(3, -1, -2), tankBlock.defaultBlockState(), 3);
        level.setBlock(center.offset(3, -1, 2), tankBlock.defaultBlockState(), 3);
        level.setBlock(center.offset(2, -1, 3), tankBlock.defaultBlockState(), 3);

        placeFacingNorth(level, center, SCContent4.generatorBlock(GeneratorType.SINGULAR_REACTOR).get());
        placeSign(level, new BlockPos(minX + 3, baseY, minZ - 1),
                "Сингулярный", "реактор SV", "7x5x7", "131072 EU/t");
        if (level.getBlockEntity(center) instanceof BlockEntityGeneratorSC gen) {
            gen.setPowerOn(false);
            return MultiblockReactorsSC.validate(gen);
        }
        return false;
    }

    private static boolean placeEnergyBank(ServerLevel level, int minX, int baseY, int minZ, int n) {
        int mid = n / 2;
        BlockPos ctrlPos = new BlockPos(minX + mid, baseY + 1, minZ);
        BlockPos inPos = new BlockPos(minX, baseY + 1, minZ + mid);
        BlockPos outPos = new BlockPos(minX + n - 1, baseY + 1, minZ + mid);
        Block port = SCContent2.ENERGY_BANK_PORTS.get(Tier.SV).get();

        for (int dx = 0; dx < n; dx++) {
            for (int dy = 0; dy < n; dy++) {
                for (int dz = 0; dz < n; dz++) {
                    BlockPos p = new BlockPos(minX + dx, baseY + dy, minZ + dz);
                    int b = (dx == 0 || dx == n - 1 ? 1 : 0)
                            + (dy == 0 || dy == n - 1 ? 1 : 0)
                            + (dz == 0 || dz == n - 1 ? 1 : 0);
                    if (b >= 2) {
                        level.setBlock(p, SCContent2.ENERGY_BANK_CASING.get().defaultBlockState(), 3);
                    } else if (b == 0) {
                        level.setBlock(p, SCContent2.ENERGY_BANK_CELL16.get().defaultBlockState(), 3);
                    } else if (p.equals(ctrlPos)) {
                        level.setBlock(p, SCContent2.ENERGY_BANK_CONTROLLER.get().defaultBlockState()
                                .setValue(BlockEnergyBankControllerSC.HORIZONTAL_FACING, Direction.NORTH), 3);
                    } else if (p.equals(inPos)) {
                        level.setBlock(p, port.defaultBlockState()
                                .setValue(BlockEnergyBankPortSC.OUT, false), 3);
                    } else if (p.equals(outPos)) {
                        level.setBlock(p, port.defaultBlockState()
                                .setValue(BlockEnergyBankPortSC.OUT, true), 3);
                    } else {
                        level.setBlock(p, SCContent2.ENERGY_BANK_GLASS.get().defaultBlockState(), 3);
                    }
                }
            }
        }

        int cells = (n - 2) * (n - 2) * (n - 2);
        placeSign(level, new BlockPos(minX + mid, baseY, minZ - 1),
                "Энергобанк", n + "x" + n + "x" + n, "Ячеек: " + cells, "SV порт IN/OUT");

        if (level.getBlockEntity(ctrlPos) instanceof BlockEntityEnergyBankControllerSC ctl) {
            ctl.scan(level);
            if (ctl.isFormed() && ctl.getSize() == n) {
                // Pre-charge showcase banks at 20% (3x3x3), 55% (5x5x5), 90% (7x7x7) to showcase scaling core
                double fill = n == 3 ? 0.20D : (n == 5 ? 0.55D : 0.90D);
                ctl.setEnergyDirect(Math.round(ctl.getCapacity() * fill));
                return true;
            }
        }
        return false;
    }

    private static boolean placeGroundBridge(ServerLevel level, int minX, int baseY, int minZ) {
        // 5x5 ring along X axis at z = minZ + 2 so clearance d = -2..+2 stays inside minZ..minZ+4
        int zRing = minZ + 2;
        BlockPos ctrlPos = new BlockPos(minX + 2, baseY, zRing);
        placeFacingNorth(level, ctrlPos, SCContent8.BRIDGE_CONTROLLER.get());
        level.setBlock(new BlockPos(minX, baseY, zRing), SCContent8.BRIDGE_CAPACITOR.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(minX + 1, baseY, zRing), SCContent8.BRIDGE_ENERGY_PORT.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(minX + 3, baseY, zRing), SCContent8.BRIDGE_GAS_PORT.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(minX + 4, baseY, zRing), SCContent8.BRIDGE_RING_COOLER.get().defaultBlockState(), 3);

        for (int dx = 0; dx < 5; dx++) {
            for (int dy = 1; dy <= 5; dy++) {
                if (dx == 0 || dx == 4 || dy == 1 || dy == 5) {
                    level.setBlock(new BlockPos(minX + dx, baseY + dy, zRing),
                            SCContent5.GRAVITY_COIL.get().defaultBlockState(), 3);
                }
            }
        }

        // Place sign outside clearance (z = minZ - 1, d = -3)
        placeSign(level, new BlockPos(minX + 2, baseY, minZ - 1),
                "Наземный мост", "5x5 кольцо", "SV телепорт", "Собран");

        if (level.getBlockEntity(ctrlPos) instanceof BridgeControllerBlockEntity ctl) {
            ctl.rescan(level);
            var scan = ctl.getLastScan();
            return scan != null && scan.valid() && scan.kind() == BridgeCoreSC.GROUND;
        }
        return false;
    }

    private static boolean placeSpaceBridge(ServerLevel level, int minX, int baseY, int minZ) {
        // 7x7 ring (u=-3..+3) + focusers (u=-4, +4) -> width 9, zRing = minZ + 2 (clearance d=-2..+2)
        int zRing = minZ + 2;
        int cx = minX + 4;
        BlockPos ctrlPos = new BlockPos(cx, baseY, zRing);
        placeFacingNorth(level, ctrlPos, SCContent8.BRIDGE_CONTROLLER.get());
        level.setBlock(new BlockPos(cx - 3, baseY, zRing), SCContent8.BRIDGE_CAPACITOR.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx - 2, baseY, zRing), SCContent8.BRIDGE_NAV_COMPUTER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx - 1, baseY, zRing), SCContent8.BRIDGE_ENERGY_PORT.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 1, baseY, zRing), SCContent8.BRIDGE_GAS_PORT.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 2, baseY, zRing), SCContent8.BRIDGE_MASS_COMPENSATOR.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 3, baseY, zRing), SCContent8.BRIDGE_RING_COOLER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx, baseY, zRing + 1), SCContent8.BRIDGE_PORTAL_SHIELD.get().defaultBlockState(), 3);

        // 7x7 gravity coil ring (u = -3..+3, v = 1..7)
        for (int u = -3; u <= 3; u++) {
            for (int v = 1; v <= 7; v++) {
                if (Math.abs(u) == 3 || v == 1 || v == 7) {
                    level.setBlock(new BlockPos(cx + u, baseY + v, zRing),
                            SCContent5.GRAVITY_COIL.get().defaultBlockState(), 3);
                }
            }
        }
        // 4 diagonal focusers at u = +-4, v = 0 and v = 8
        level.setBlock(new BlockPos(cx - 4, baseY, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 4, baseY, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx - 4, baseY + 8, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 4, baseY + 8, zRing), SCContent8.BRIDGE_FOCUSER.get().defaultBlockState(), 3);

        // 4 gravity stabilisers outside portal interior (v = 0)
        level.setBlock(new BlockPos(cx - 3, baseY, zRing - 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 3, baseY, zRing - 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx - 3, baseY, zRing + 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), 3);
        level.setBlock(new BlockPos(cx + 3, baseY, zRing + 2), SCContent7.GRAV_STABILISER.get().defaultBlockState(), 3);

        placeSign(level, new BlockPos(cx, baseY, minZ - 1),
                "Простр. мост", "7x7 кольцо", "4 фокус. + 4 стаб", "Собран");

        if (level.getBlockEntity(ctrlPos) instanceof BridgeControllerBlockEntity ctl) {
            ctl.rescan(level);
            var scan = ctl.getLastScan();
            return scan != null && scan.valid() && scan.kind() == BridgeCoreSC.SPACE;
        }
        return false;
    }

    private static void placeFacingNorth(ServerLevel level, BlockPos pos, Block block) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        } else if (state.hasProperty(BlockStateProperties.FACING)) {
            state = state.setValue(BlockStateProperties.FACING, Direction.NORTH);
        } else {
            for (Property<?> prop : state.getProperties()) {
                if (prop.getValueClass() == Direction.class && prop.getPossibleValues().contains(Direction.NORTH)) {
                    @SuppressWarnings("unchecked")
                    Property<Direction> dirProp = (Property<Direction>) prop;
                    state = state.setValue(dirProp, Direction.NORTH);
                    break;
                }
            }
        }
        level.setBlock(pos, state, 3);
    }

    private static void placeSign(ServerLevel level, BlockPos pos,
            String l0, String l1, String l2, String l3) {
        // Rotation 8 = facing NORTH (toward players approaching from -Z)
        BlockState signState = Blocks.OAK_SIGN.defaultBlockState()
                .setValue(StandingSignBlock.ROTATION, 8);
        level.setBlock(pos, signState, 3);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            SignText text = sign.getFrontText()
                    .setMessage(0, Component.literal(l0))
                    .setMessage(1, Component.literal(l1))
                    .setMessage(2, Component.literal(l2))
                    .setMessage(3, Component.literal(l3));
            sign.setText(text, true);
            sign.setChanged();
            level.sendBlockUpdated(pos, signState, signState, 3);
        }
    }
}
