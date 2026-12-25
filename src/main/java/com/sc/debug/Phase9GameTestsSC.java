package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.bridge.BridgeCoreSC;
import com.sc.capability.SCCapabilities;
import com.sc.init.SCContent9;
import com.sc.registry.SCBookLinks;
import com.sc.substrate.EmbassyWorldGenSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.ArcCrackBlockEntity;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockCampSafeSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BreakdownConsoleBlockEntity;
import com.sc.substrate.SubstrateBlocksAndItemsSC.EmbassyRingBlockEntity;
import com.sc.substrate.SubstrateBlocksAndItemsSC.ItemJournalSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.ItemNavRecordSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity;
import com.sc.substrate.SubstrateDimensionSC;
import com.sc.substrate.SubstrateDimensionSC.StructureKind;
import com.sc.substrate.SubstrateDimensionSC.SubstrateChunkGenerator;
import com.sc.substrate.SubstrateEnumsSC.AirfieldBlockKind;
import com.sc.substrate.SubstrateEnumsSC.ArenaBlockKind;
import com.sc.substrate.SubstrateEnumsSC.BreachProtocolKind;
import com.sc.substrate.SubstrateEnumsSC.CampBlockKind;
import com.sc.substrate.SubstrateEnumsSC.RelicKind;
import com.sc.substrate.SubstrateEnumsSC.SubstrateRockKind;
import com.sc.substrate.SubstrateEnumsSC.SubstrateWildKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase9GameTestsSC {
    private Phase9GameTestsSC() {}

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void phase9RegistrySubstrateDimensionAndCommands(GameTestHelper h) {
        ServerLevel overworld = h.getLevel();
        var dimTypes = overworld.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DIMENSION_TYPE);
        var dimType = dimTypes.get(SubstrateDimensionSC.SUBSTRATE_DIM_TYPE);
        h.assertTrue(dimType != null, "Substrate dimension_type siliconage:substrate missing from registry");
        h.assertTrue(dimType.minY() == 0 && dimType.height() == 256 && dimType.logicalHeight() == 256,
                "Substrate dimension_type must have min_y=0, height=256, logical_height=256");

        var biomes = overworld.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        h.assertTrue(biomes.getHolder(SubstrateDimensionSC.SUBSTRATE_BIOME).isPresent(),
                "Substrate biome siliconage:substrate_wafer missing from registry");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.CHUNK_GENERATOR
                        .get(SiliconAgeMod.id("substrate")) == SubstrateChunkGenerator.CODEC,
                "Substrate ChunkGenerator codec missing from BuiltInRegistries.CHUNK_GENERATOR");

        var cmd = overworld.getServer().getCommands().getDispatcher().getRoot().getChild("scembassy");
        h.assertTrue(cmd != null, "Missing /scembassy command registration");

        var unbound = SCBookLinks.findUnboundRegisteredContent();
        h.assertTrue(unbound.isEmpty(), "Unbound handbook content: " + unbound);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void substrateChunkGenTracesSettlementAndCrossDimArrival(GameTestHelper h) {
        ServerLevel overworld = h.getLevel();
        var biomes = overworld.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var biomeHolder = biomes.getHolderOrThrow(SubstrateDimensionSC.SUBSTRATE_BIOME);
        SubstrateChunkGenerator gen = new SubstrateChunkGenerator(new net.minecraft.world.level.biome.FixedBiomeSource(biomeHolder));
        h.assertTrue(gen.getMinY() == 0 && gen.getGenDepth() == 256, "SubstrateChunkGenerator height mismatch");

        // Verify origin cell (0,0) deterministic Settlement & chunk noise fill on a real ProtoChunk!
        var site0 = SubstrateDimensionSC.siteForCell(overworld.getSeed(), 0, 0);
        h.assertTrue(site0.kind() == StructureKind.SETTLEMENT, "Origin cell (0,0) must be a Settlement");

        var levelHeight = net.minecraft.world.level.LevelHeightAccessor.create(0, 256);
        var proto = new net.minecraft.world.level.chunk.ProtoChunk(
                new net.minecraft.world.level.ChunkPos(0, 0),
                net.minecraft.world.level.chunk.UpgradeData.EMPTY,
                levelHeight,
                biomes,
                null
        );
        gen.fillFromNoise(
                net.minecraft.world.level.levelgen.blending.Blender.empty(),
                overworld.getChunkSource().randomState(),
                overworld.structureManager(),
                proto
        ).join();

        h.assertTrue(proto.getBlockState(new BlockPos(1, 0, 1)).is(Blocks.BEDROCK),
                "Substrate Y=0 must be Bedrock");
        var deep = proto.getBlockState(new BlockPos(1, 10, 1));
        h.assertTrue(deep.is(SCContent9.rock(SubstrateRockKind.CRYSTALLITE).get())
                        || deep.is(SCContent9.rock(SubstrateRockKind.MONOCRYSTAL).get())
                        || deep.getBlock() instanceof com.sc.substrate.SubstrateBlocksAndItemsSC.BlockSubstrateOreSC,
                "Unexpected deep Substrate block: " + deep);

        // Verify Copper Trace / Trace Node bus at (8, surfaceHeight(8, 8), 8)
        int topNode = SubstrateDimensionSC.SubstrateChunkGenerator.surfaceHeight(8, 8);
        var busBlock = proto.getBlockState(new BlockPos(8, topNode, 8));
        h.assertTrue(busBlock.is(SCContent9.rock(SubstrateRockKind.TRACE_NODE).get())
                        || busBlock.is(SCContent9.rock(SubstrateRockKind.COPPER_TRACE).get())
                        || busBlock.is(SCContent9.wild(SubstrateWildKind.SINGULAR_GLASS).get()),
                "Expected Trace Node / Copper Trace / Rift Glass at (8,top,8), got " + busBlock);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void arcCrackSafeUnlockBreakdownConsoleJournalsAndNav(GameTestHelper h) {
        ServerLevel level = h.getLevel();

        // 1. Arc Crack 32 EU/t source
        BlockPos crackPos = new BlockPos(1, 1, 1);
        h.setBlock(crackPos, SCContent9.wild(SubstrateWildKind.ARC_CRACK).get());
        ArcCrackBlockEntity crack = (ArcCrackBlockEntity) level.getBlockEntity(h.absolutePos(crackPos));
        h.assertTrue(crack != null && level.getCapability(SCCapabilities.EU_BLOCK, h.absolutePos(crackPos), null) != null,
                "ArcCrack missing BE or EU_BLOCK capability");
        ArcCrackBlockEntity.serverTick(level, h.absolutePos(crackPos), crack.getBlockState(), crack);
        h.assertTrue(crack.getEnergyStored() >= 32L, "ArcCrack did not generate 32 EU/t");

        // 2. Renegade Camp Safe unlock with relic_camp_key
        BlockPos safePos = new BlockPos(2, 1, 1);
        h.setBlock(safePos, SCContent9.camp(CampBlockKind.CAMP_SAFE).get());
        ItemStack campKey = new ItemStack(SCContent9.relic(RelicKind.CAMP_KEY).get());
        h.assertTrue(BlockCampSafeSC.unlockSafe(level, h.absolutePos(safePos), null, campKey), "Safe unlock failed");
        h.assertTrue(level.getBlockState(h.absolutePos(safePos)).is(SCContent9.camp(CampBlockKind.CAMP_SAFE_OPEN).get()),
                "Safe did not transform to CAMP_SAFE_OPEN");

        // 3. Breakdown Console + Breach Protocol + Breakdown Key
        BlockPos consolePos = new BlockPos(3, 1, 1);
        h.setBlock(consolePos, SCContent9.arena(ArenaBlockKind.BREAKDOWN_CONSOLE).get());
        BreakdownConsoleBlockEntity console = (BreakdownConsoleBlockEntity) level.getBlockEntity(h.absolutePos(consolePos));
        h.assertTrue(console != null, "Missing BreakdownConsoleBlockEntity");
        ItemStack bdKey = new ItemStack(SCContent9.relic(RelicKind.BREAKDOWN_KEY).get());
        h.assertTrue(console.activateEncounter(level, null, bdKey), "Breakdown Console encounter activation failed");
        level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                new net.minecraft.world.phys.AABB(h.absolutePos(consolePos)).inflate(6.0))
                .forEach(net.minecraft.world.entity.Entity::discard);

        // 4. Settlement Core protection check + Journals + Si-14 Nav Record
        BlockPos corePos = new BlockPos(4, 1, 1);
        h.setBlock(corePos, SCContent9.SETTLEMENT_CORE.get());
        h.assertTrue(SettlementCoreBlockEntity.isProtected(level, h.absolutePos(corePos).offset(5, 0, 5)),
                "Settlement Core did not protect nearby block");

        ItemStack j12 = ItemJournalSC.createJournal(12);
        h.assertTrue(ItemJournalSC.getJournalNo(j12) == 12, "Journal #12 metadata mismatch");

        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack nav = new ItemStack(SCContent9.NAV_RECORD.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, nav);
        SCContent9.NAV_RECORD.get().use(level, p, InteractionHand.MAIN_HAND);
        h.assertTrue(ItemNavRecordSC.hasNavClearance(p), "Si-14 Nav Record did not grant clearance");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "embassy_locator")
    public static void embassyDeterministicLocatorAndAirfieldBuild(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long seed = 123456789L;
        BlockPos origin = new BlockPos(100, 70, -250);
        var s1 = EmbassyWorldGenSC.nearestEmbassy(seed, origin);
        var s2 = EmbassyWorldGenSC.nearestEmbassy(seed, origin);
        h.assertTrue(s1.equals(s2) && (s1.airfieldBounds().getXSpan() >= 300 || s1.airfieldBounds().getZSpan() >= 300),
                "Embassy locator must be deterministic with +-150 (301-block) airfield bounds");

        // Verify all 4 structure finders return non-null deterministic targets
        h.assertTrue(SCContent9.RUIN_FINDER.get().locate(level, origin) != null, "Ruin finder returned null");
        h.assertTrue(SCContent9.SETTLEMENT_MAP.get().locate(level, origin) != null, "Settlement map returned null");
        h.assertTrue(SCContent9.ARENA_COORDINATOR.get().locate(level, origin) != null, "Arena coordinator returned null");
        h.assertTrue(SCContent9.EMBASSY_FINDER.get().locate(level, origin) != null, "Embassy finder returned null");

        // Build compact 16-half-length slice at high Y=24 above plot so neighbor plots at Y=1..5 are untouched!
        BlockPos buildCenter = h.absolutePos(new BlockPos(3, 24, 3));
        int placed = EmbassyWorldGenSC.buildEmbassyAndAirfield(level, buildCenter, Direction.Axis.X, 16);
        h.assertTrue(placed > 100, "Embassy + Airfield builder placed too few blocks: " + placed);

        // Verify runway paving at y = center.y - 1 and Embassy Ring BE inside compound
        boolean foundRunway = false, foundRing = false;
        for (BlockPos p : BlockPos.betweenClosed(buildCenter.offset(-16, -2, -2), buildCenter.offset(16, 6, 22))) {
            if (level.getBlockState(p).is(SCContent9.airfield(AirfieldBlockKind.RUNWAY).get())) foundRunway = true;
            if (level.getBlockEntity(p) instanceof EmbassyRingBlockEntity) foundRing = true;
        }
        h.assertTrue(foundRunway && foundRing,
                "Embassy build missing runway (" + foundRunway + ") or EmbassyRingBlockEntity (" + foundRing + ")");
        // Clean up embassy NPCs spawned around buildCenter
        level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                new net.minecraft.world.phys.AABB(buildCenter).inflate(26.0))
                .forEach(net.minecraft.world.entity.Entity::discard);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void substrateBiomeSpawnersSettlementCrewAndCampGarrison(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var biomes = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var waferBiome = biomes.get(SubstrateDimensionSC.SUBSTRATE_BIOME);
        h.assertTrue(waferBiome != null, "Missing siliconage:substrate_wafer biome");

        // 1. Verify Substrate biome actually has live creature + monster spawners (not empty!)
        var mobSettings = waferBiome.getMobSettings();
        var creatures = mobSettings.getMobs(net.minecraft.world.entity.MobCategory.CREATURE).unwrap();
        var monsters = mobSettings.getMobs(net.minecraft.world.entity.MobCategory.MONSTER).unwrap();
        h.assertTrue(!creatures.isEmpty(), "Substrate biome missing creature spawners (wafer_crab)");
        h.assertTrue(monsters.size() >= 10, "Substrate biome expected >= 10 hostile spawners, got " + monsters.size());

        // 2. Verify live Settlement crew spawn (8 professions + 2 wardens) and AI goals
        BlockPos settleCenter = h.absolutePos(new BlockPos(6, 2, 6));
        SubstrateChunkGenerator.spawnSettlementCrew(level, settleCenter);
        var settleBox = new net.minecraft.world.phys.AABB(settleCenter).inflate(10.0);
        var tuners = level.getEntitiesOfClass(
                com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC.class, settleBox);
        var wardens = level.getEntitiesOfClass(
                com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC.class, settleBox);
        h.assertTrue(tuners.size() == 8, "Expected 8 Settlement Tuners, got " + tuners.size());
        h.assertTrue(wardens.size() == 2, "Expected 2 Settlement Wardens, got " + wardens.size());
        h.assertTrue(!tuners.getFirst().goalSelector.getAvailableGoals().isEmpty(),
                "SettlementTunerEntitySC must have active AI goals");

        // 3. Verify Renegade Camp garrison spawn (4 hostile defenders)
        BlockPos campCenter = h.absolutePos(new BlockPos(2, 10, 2));
        SubstrateChunkGenerator.spawnCampGarrison(level, campCenter);
        var campMobs = level.getEntitiesOfClass(
                com.sc.substrate.SubstrateEntitiesSC.SubstrateHostileMobSC.class,
                new net.minecraft.world.phys.AABB(campCenter).inflate(6.0));
        h.assertTrue(campMobs.size() == 4, "Expected 4 Renegade Camp defenders, got " + campMobs.size());

        // Clean up entities
        tuners.forEach(net.minecraft.world.entity.Entity::discard);
        wardens.forEach(net.minecraft.world.entity.Entity::discard);
        campMobs.forEach(net.minecraft.world.entity.Entity::discard);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "embassy_foundation")
    public static void embassyFoundationSkyClearanceForeignBlockSafetyAndIdempotentCrew(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos buildCenter = h.absolutePos(new BlockPos(3, 24, 3));

        // Place a foreign BlockEntity (Chest) inside the runway zone + stone pillar above runway
        BlockPos chestPos = buildCenter.offset(2, 0, 0);
        BlockPos overheadObstacle = buildCenter.offset(0, 6, 0);
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(overheadObstacle, Blocks.STONE.defaultBlockState());

        // Build with foundation enabled
        EmbassyWorldGenSC.buildEmbassyAndAirfield(level, buildCenter, Direction.Axis.X, 16, true);

        // 1. Foreign BlockEntity (mod chests/waystones/machines) MUST NOT be overwritten
        h.assertTrue(level.getBlockState(chestPos).is(Blocks.CHEST),
                "Embassy worldgen must never overwrite foreign BlockEntities!");
        // 2. Sky clearance up to y+8 cleared overhead obstacle at y+6
        h.assertTrue(level.getBlockState(overheadObstacle).isAir(),
                "Embassy worldgen must clear sky corridor up to y+8 above runway");
        // 3. Sub-deck foundation placed below pavement at y-2
        h.assertTrue(level.getBlockState(buildCenter.below(2)).is(Blocks.STONE_BRICKS),
                "Embassy foundation sub-deck missing at y-2");

        // 4. Embassy crew spawned idempotently (3 Tuners + 2 Wardens, calling again spawns 0 duplicates)
        BlockPos ringPos = buildCenter.offset(0, 0, 14);
        var crewBox = new net.minecraft.world.phys.AABB(ringPos).inflate(14.0);
        var tuners = level.getEntitiesOfClass(
                com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC.class, crewBox);
        var wardens = level.getEntitiesOfClass(
                com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC.class, crewBox);
        h.assertTrue(tuners.size() == 3, "Expected 3 Embassy Tuners (QM/Disp/Ambassador), got " + tuners.size());
        h.assertTrue(wardens.size() == 2, "Expected 2 Embassy Wardens, got " + wardens.size());
        int dupes = EmbassyWorldGenSC.spawnEmbassyCrewIfAbsent(level, ringPos);
        h.assertTrue(dupes == 0, "Embassy crew spawn must be idempotent, spawned dupes=" + dupes);

        // Clean up entities
        tuners.forEach(net.minecraft.world.entity.Entity::discard);
        wardens.forEach(net.minecraft.world.entity.Entity::discard);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "embassy_campus")
    public static void embassyFullIndustrialCampusSingularReactorTrustAndAntiMagic(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos center = h.absolutePos(new BlockPos(3, 48, 3));
        int placed = EmbassyWorldGenSC.buildEmbassyCampus(level, center, Direction.Axis.X, 16, false);
        h.assertTrue(placed > 1000, "Full fortified Embassy campus placed too few blocks: " + placed);

        // 1. Campus protection bounds + perimeter fence/wall & watch towers built
        BlockPos bridgePos = center.offset(0, 0, 53);
        BlockPos fieldPos = center.offset(0, 0, 34);
        h.assertTrue(EmbassyWorldGenSC.isInsideEmbassyCampus(level, bridgePos),
                "Embassy campus bounds not registered around Space Bridge Terminal");
        h.assertTrue(!level.getBlockState(center.offset(-44, 1, 20)).isAir()
                        && !level.getBlockState(center.offset(44, 1, 20)).isAir()
                        && !level.getBlockState(center.offset(10, 1, 8)).isAir()
                        && !level.getBlockState(center.offset(10, 1, 66)).isAir(),
                "Fortified Embassy perimeter wall/fence missing");

        // 2. Real active 3D Force Field Dome in Central Plaza (visible outside + Anti-Magic STRANGERS)
        var fieldBe = level.getBlockEntity(fieldPos);
        h.assertTrue(fieldBe instanceof com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity,
                "Missing Force Field Generator in Central Plaza");
        var fg = (com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity) fieldBe;
        h.assertTrue(fg.isFieldActive()
                        && fg.getFieldMode() == com.sc.energy.FieldMode.DOME
                        && fg.isShowShell()
                        && fg.getRange() >= 50
                        && fg.getMagicShieldMode() == com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity.MAGIC_STRANGERS,
                "Embassy Force Field Dome must be active, visible, R>=50, with Anti-Magic enabled");

        // 3. Real formed 7x7 Space Bridge inside Terminal + Shuttle launch works!
        var bridgeBe = level.getBlockEntity(bridgePos);
        h.assertTrue(bridgeBe instanceof com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity,
                "Missing Space Bridge Controller at Terminal");
        var bridge = (com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity) bridgeBe;
        h.assertTrue(bridge.isClientValid()
                        && bridge.getSyncedKind() == com.sc.bridge.BridgeCoreSC.SPACE
                        && bridge.getSyncedRingSize() == 7,
                "Embassy Space Bridge 7x7 must be formed as SPACE tier");
        var targetDim = level.getServer().getLevel(SubstrateDimensionSC.SUBSTRATE_LEVEL) != null
                ? SubstrateDimensionSC.SUBSTRATE_LEVEL
                : net.minecraft.world.level.Level.NETHER;
        var subTarget = net.minecraft.core.GlobalPos.of(targetDim, new BlockPos(0, 70, 0));
        h.assertTrue(bridge.openEmbassyShuttleTo(level, subTarget) && bridge.isVortexOpen(),
                "Embassy Space Bridge shuttle failed to open green vortex");

        // 4. Full-modification Singular Reactor SV (7x5x7) formed, ignited & permanently sustained!
        BlockPos singPos = center.offset(16, 2, 17);
        var singBe = level.getBlockEntity(singPos);
        h.assertTrue(singBe instanceof com.sc.blockentity.BlockEntityGeneratorSC,
                "Missing Singular Reactor SV at Power Center");
        var sing = (com.sc.blockentity.BlockEntityGeneratorSC) singBe;
        h.assertTrue(sing.isStructureValid(), "Embassy Singular Reactor SV 7x5x7 not formed");
        h.assertTrue(sing.isIgnited() && sing.getSingularState().embassySustained
                        && sing.getSingularState().hasHole(),
                "Embassy Singular Reactor must be ignited with sustained black hole");

        // 5. Energy Bank 3x3x3 formed + Cables visually connected (no floating cubes!) + live power flow into Bank & all 7 Transformers!
        BlockPos bankCtrl = center.offset(24, 1, 16);
        var bankBe = level.getBlockEntity(bankCtrl);
        h.assertTrue(bankBe instanceof com.sc.blockentity.BlockEntityEnergyBankControllerSC,
                "Missing Energy Bank Controller in Power Center");
        var bank = (com.sc.blockentity.BlockEntityEnergyBankControllerSC) bankBe;
        h.assertTrue(bank.isFormed() && bank.getEnergy() >= bank.getCapacity() / 2,
                "Embassy Energy Bank must be formed and >= 50% charged");

        // Verify cable between Reactor and Energy Bank is visually connected EAST & WEST (not isolated cube!)
        BlockPos linkCablePos = center.offset(21, 1, 17);
        var linkState = level.getBlockState(linkCablePos);
        h.assertTrue(linkState.getBlock() instanceof com.sc.block.BlockCableSC
                        && linkState.getValue(com.sc.block.BlockCableSC.EAST)
                        && linkState.getValue(com.sc.block.BlockCableSC.WEST),
                "Reactor-to-Bank cable must be visually connected EAST+WEST, got " + linkState);

        // Verify overhead SV gantry cable is connected EAST+WEST (not isolated cubes!)
        BlockPos gantryCablePos = center.offset(0, 6, 26);
        var gantryState = level.getBlockState(gantryCablePos);
        h.assertTrue(gantryState.getBlock() instanceof com.sc.block.BlockCableSC
                        && gantryState.getValue(com.sc.block.BlockCableSC.EAST)
                        && gantryState.getValue(com.sc.block.BlockCableSC.WEST),
                "Overhead SV gantry cable must be visually connected EAST+WEST, got " + gantryState);

        // Verify LIVE power flow over 25 real server ticks (EnergyNetSC.onLevelTick + all BE tickers!):
        BlockPos inPortPos = center.offset(23, 1, 17);
        BlockPos outPortPos = center.offset(24, 1, 18);
        BlockPos svStorePos = center.offset(19, 1, 17);
        long bankEnergyBefore = bank.getEnergy();
        h.runAfterDelay(25, () -> {
            // Tick bank & reactor once in case GameTestServer does not block-tick chunks far outside plot origin
            com.sc.blockentity.MultiblockReactorsSC.tickSingular(level, sing);
            com.sc.blockentity.BlockEntityEnergyBankControllerSC.serverTick(level, bankCtrl, bank.getBlockState(), bank);
            long inE = level.getBlockEntity(inPortPos) instanceof com.sc.blockentity.BlockEntityEnergyBase ib ? ib.getEnergyStored() : -1L;
            long outE = level.getBlockEntity(outPortPos) instanceof com.sc.blockentity.BlockEntityEnergyBase ob ? ob.getEnergyStored() : -1L;
            long stE = level.getBlockEntity(svStorePos) instanceof com.sc.blockentity.BlockEntityEnergyBase sb ? sb.getEnergyStored() : -1L;
            h.assertTrue(bank.getEnergy() != bankEnergyBefore || inE > 0L,
                    "Energy Bank must actively exchange live EU with Singular Reactor & Substation (before="
                            + bankEnergyBefore + ", after=" + bank.getEnergy()
                            + ", svStore=" + stE + ", inPort=" + inE + ", outPort=" + outE + ")");
            for (int d : new int[]{28, 26, 24, 22, 20, 18, 16}) {
                BlockPos tp = center.offset(d, 0, 22);
                var tbe = level.getBlockEntity(tp);
                h.assertTrue(tbe instanceof com.sc.blockentity.BlockEntityTransformerSC tr
                                && tr.isPowerOn() && tr.getEnergyStored() > 0L,
                        "Substation transformer at d=" + d + " must be ON and energized (E="
                                + (tbe instanceof com.sc.blockentity.BlockEntityTransformerSC t ? t.getEnergyStored() : -1L)
                                + ", outPort=" + outE + ")");
            }
            h.assertTrue(fg.isFieldActive() && fg.getEnergyStored() > 0L,
                    "Embassy Force Field Dome must stay powered & active after 25 live ticks");

            // 6. All 3 CTM Factories formed (Ore MV, Chemistry HV, Electronics HV)
            BlockPos[] facCtrls = {
                    center.offset(-22, 1, 32),
                    center.offset(22, 1, 32),
                    center.offset(22, 1, 50)
            };
            for (BlockPos fp : facCtrls) {
                var fbe = level.getBlockEntity(fp);
                h.assertTrue(fbe instanceof com.sc.blockentity.BlockEntityFactoryControllerSC ctl && ctl.isFormed(),
                        "Embassy factory not formed at " + fp);
            }

            // 7. Live Embassy Crew (8+ Tuners + 6 Wardens) & Dispatcher Return Capsule offer at Trust 10+
            var campusBox = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(
                    center.offset(-46, -2, 0), center.offset(46, 18, 68));
            var tuners = level.getEntitiesOfClass(
                    com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC.class, campusBox);
            var wardens = level.getEntitiesOfClass(
                    com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC.class, campusBox);
            h.assertTrue(tuners.size() >= 8, "Expected >= 8 Embassy Tuners, got " + tuners.size());
            h.assertTrue(wardens.size() >= 6, "Expected >= 6 Embassy Wardens, got " + wardens.size());
            var dispOffers = com.sc.substrate.SettlementEconomyAndSquadsSC.offersFor(
                    com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind.DISPATCHER);
            boolean hasReturnCap = dispOffers.stream().anyMatch(o -> o.id().equals("dispReturnCapsule") && o.minTrust() == 10);
            h.assertTrue(hasReturnCap, "Dispatcher must offer Return Capsule at Trust 10+");

            // 8. Trust ladder & total Embassy protection (block break + explosion + magic damage + harmful potion)
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent4.generatorBlock(com.sc.energy.GeneratorType.SINGULAR_REACTOR).get()) == -1,
                    "Singular Reactor must be engineer-only (-1)");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent5.FIELD_GENERATOR.get()) == -1,
                    "Embassy Force Field Generator must be engineer-only (-1)");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent2.CHARGE_PADS.get(com.sc.energy.Tier.HV).get())
                            == com.sc.substrate.EmbassyAccessSC.TRUST_WORKSHOP,
                    "Charge Pad must require Trust 10");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent6.plantBlock(com.sc.machine.PlantKind.ORES, com.sc.machine.PlantPartKind.CONTROLLER).get())
                            == com.sc.substrate.EmbassyAccessSC.TRUST_FACTORIES,
                    "Ore Plant must require Trust 25");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent6.plantBlock(com.sc.machine.PlantKind.ELECTRONICS, com.sc.machine.PlantPartKind.CONTROLLER).get())
                            == com.sc.substrate.EmbassyAccessSC.TRUST_HIGH_TECH,
                    "Electronics Plant must require Trust 50");

            Player surv = h.makeMockPlayer(GameType.SURVIVAL);
            var breakEv = new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(
                    level, bridgePos, level.getBlockState(bridgePos), surv);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(breakEv);
            h.assertTrue(breakEv.isCanceled(), "Survival player must not break blocks inside Embassy");

            var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
            h.assertTrue(zombie != null, "Failed to create test entity");
            zombie.setPos(bridgePos.getX() + 0.5, bridgePos.getY() + 1.0, bridgePos.getZ() + 0.5);
            var dmgEv = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                    zombie, new net.neoforged.neoforge.common.damagesource.DamageContainer(
                            level.damageSources().magic(), 8.0F));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(dmgEv);
            h.assertTrue(dmgEv.isCanceled(), "Embassy campus must block incoming magic damage");

            var potEv = new net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable(
                    zombie, new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.POISON, 100), null);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(potEv);
            h.assertTrue(potEv.getResult()
                    == net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY,
                    "Embassy campus must block harmful magic effects");

            // Clean up entities
            tuners.forEach(net.minecraft.world.entity.Entity::discard);
            wardens.forEach(net.minecraft.world.entity.Entity::discard);
            h.succeed();
        });
    }
}
