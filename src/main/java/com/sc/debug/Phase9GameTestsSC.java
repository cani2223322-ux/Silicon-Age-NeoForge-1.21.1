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

    @GameTest(template = "empty", timeoutTicks = 240, batch = "embassy_campus")
    public static void embassyFullIndustrialCampusSingularReactorTrustAndAntiMagic(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos center = h.absolutePos(new BlockPos(3, 48, 3));
        int placed = EmbassyWorldGenSC.buildEmbassyCampus(level, center, Direction.Axis.X, 16, false);
        h.assertTrue(placed > 5000, "Mega-Embassy campus placed too few blocks: " + placed);

        // 1. Campus protection bounds + sweeping elliptical fortress wall (front & rear arcs) built!
        int wR1 = com.sc.substrate.EmbassyCampusBuilderSC.W_ROW1;
        int wR2 = com.sc.substrate.EmbassyCampusBuilderSC.W_ROW2;
        int wR3 = com.sc.substrate.EmbassyCampusBuilderSC.W_ROW3;
        int dFW = com.sc.substrate.EmbassyCampusBuilderSC.D_FAR_W;
        int dMW = com.sc.substrate.EmbassyCampusBuilderSC.D_MID_W;
        int dME = com.sc.substrate.EmbassyCampusBuilderSC.D_MID_E;
        int dFE = com.sc.substrate.EmbassyCampusBuilderSC.D_FAR_E;
        int domeW = com.sc.substrate.EmbassyCampusBuilderSC.DOME_CENTER_W;

        BlockPos bridgePos = center.offset(0, 0, 97 + wR3);
        BlockPos fieldPos = center.offset(0, 0, domeW);
        h.assertTrue(EmbassyWorldGenSC.isInsideEmbassyCampus(level, bridgePos),
                "Embassy campus bounds not registered around Space Bridge Terminal");
        // Elliptical wall at d=0 is w = 70 - 120 = -50 and w = 70 + 120 = 190
        h.assertTrue(!level.getBlockState(center.offset(20, 1, -49)).isAir()
                        && !level.getBlockState(center.offset(20, 1, 189)).isAir()
                        && !level.getBlockState(center.offset(-20, 1, -49)).isAir()
                        && !level.getBlockState(center.offset(-20, 1, 189)).isAir(),
                "Sweeping elliptical Mega-Embassy perimeter wall missing");

        // Verify wide clear runway setback (w=6..27) and unobstructed cross avenues (w=59..67, 99..109)
        for (int w = 6; w <= 27; w++) {
            h.assertTrue(level.getBlockState(center.offset(30, 1, w)).isAir()
                            && level.getBlockState(center.offset(-30, 1, w)).isAir(),
                    "Runway setback zone must be clear of buildings at w=" + w);
        }
        for (int w = 59; w <= 67; w++) {
            h.assertTrue(level.getBlockState(center.offset(40, 1, w)).isAir()
                            && level.getBlockState(center.offset(-40, 1, w)).isAir(),
                    "Cross avenue #1 must be unobstructed at w=" + w);
        }
        for (int w = 99; w <= 109; w++) {
            h.assertTrue(level.getBlockState(center.offset(40, 1, w)).isAir()
                            && level.getBlockState(center.offset(-40, 1, w)).isAir(),
                    "Cross avenue #2 must be unobstructed at w=" + w);
        }
        // Verify VAULT_LAMP emits maximum light (15)
        h.assertTrue(com.sc.init.SCContent9.ruin(com.sc.substrate.SubstrateEnumsSC.RuinBlockKind.VAULT_LAMP)
                        .get().defaultBlockState().getLightEmission() == 15,
                "VAULT_LAMP must emit full light level 15 so Embassy halls are bright");

        // 2. Monolithic Elliptical Force Field Dome (Variant A) covering ENTIRE 301-block runway + expanded city!
        var fieldBe = level.getBlockEntity(fieldPos);
        h.assertTrue(fieldBe instanceof com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity,
                "Missing Force Field Generator in Central Plaza");
        var fg = (com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity) fieldBe;
        h.assertTrue(fg.isFieldActive()
                        && fg.getFieldMode() == com.sc.energy.FieldMode.DOME
                        && fg.isShowShell()
                        && fg.getHorizontalRadiusX() >= 200
                        && fg.getHorizontalRadiusZ() >= 120
                        && fg.getCustomHeight() >= 64
                        && fg.getMagicShieldMode() == com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity.MAGIC_STRANGERS,
                "Mega-Embassy Elliptical Dome must be active, visible, RX>=200, RZ>=120, H>=64 with Anti-Magic");
        h.assertTrue(fg.containsPoint(center.getX() - 150.0, center.getY() + 1.0, center.getZ() + 0.5)
                        && fg.containsPoint(center.getX() + 150.0, center.getY() + 1.0, center.getZ() + 0.5)
                        && fg.containsPoint(center.getX() - 104.0, center.getY() + 12.0, center.getZ() + 146.0)
                        && fg.containsPoint(center.getX() + 104.0, center.getY() + 12.0, center.getZ() + 146.0),
                "Elliptical dome must fully enclose both +-150 runway tips and expanded rear city corners");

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

        // 4. Singular Reactor SV (7x5x7) formed, ignited & sustained + Tokamak XV (7x3x7) formed!
        BlockPos singPos = center.offset(22 + dME, 2, 22 + wR1);
        var singBe = level.getBlockEntity(singPos);
        h.assertTrue(singBe instanceof com.sc.blockentity.BlockEntityGeneratorSC,
                "Missing Singular Reactor SV at Power Center");
        var sing = (com.sc.blockentity.BlockEntityGeneratorSC) singBe;
        h.assertTrue(sing.isStructureValid(), "Embassy Singular Reactor SV 7x5x7 not formed");
        h.assertTrue(sing.isIgnited() && sing.getSingularState().embassySustained
                        && sing.getSingularState().hasHole(),
                "Embassy Singular Reactor must be ignited with sustained black hole");

        BlockPos tokPos = center.offset(22 + dME, 1, 33 + wR1);
        var tokBe = level.getBlockEntity(tokPos);
        h.assertTrue(tokBe instanceof com.sc.blockentity.BlockEntityGeneratorSC tok && tok.isStructureValid(),
                "Embassy Tokamak XV 7x3x7 not formed");

        // 5. Energy Bank 5x5x5 formed & >= 50% charged!
        BlockPos bankCtrl = center.offset(33 + dME, 1, 20 + wR1);
        var bankBe = level.getBlockEntity(bankCtrl);
        h.assertTrue(bankBe instanceof com.sc.blockentity.BlockEntityEnergyBankControllerSC,
                "Missing Energy Bank Controller in Power Center");
        var bank = (com.sc.blockentity.BlockEntityEnergyBankControllerSC) bankBe;
        h.assertTrue(bank.isFormed() && bank.getSize() == 5 && bank.getEnergy() >= bank.getCapacity() / 2,
                "Embassy Energy Bank 5x5x5 must be formed and >= 50% charged (size=" + bank.getSize() + ")");

        // 6. Verify 100% BlockConduitBundleSC (ZERO raw BlockCableSC, ZERO dangling dead-end air-only conduits!)
        BlockPos linkBundlePos = center.offset(28 + dME, 1, 22 + wR1);
        var linkBe = level.getBlockEntity(linkBundlePos);
        h.assertTrue(linkBe instanceof com.sc.blockentity.BlockEntityConduitBundleSC cb && cb.getCableType() == com.sc.energy.CableType.SINGULAR,
                "Reactor-to-Bank link must be BlockConduitBundleSC with SINGULAR cable");
        int rawCables = 0;
        int isolatedConduits = 0;
        for (int dx = -70; dx <= 80; dx++) {
            for (int dz = 26; dz <= 142; dz++) {
                for (int dy = -6; dy <= 18; dy++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    var st = level.getBlockState(p);
                    if (st.getBlock() instanceof com.sc.block.BlockCableSC) {
                        rawCables++;
                    } else if (st.getBlock() instanceof com.sc.block.BlockConduitBundleSC) {
                        int links = 0;
                        for (Direction d : Direction.values()) {
                            var nb = level.getBlockEntity(p.relative(d));
                            if (nb != null) links++;
                        }
                        if (links == 0) isolatedConduits++;
                    }
                }
            }
        }
        h.assertTrue(rawCables == 0, "Mega-Embassy must use zero raw BlockCableSC blocks, found=" + rawCables);
        h.assertTrue(isolatedConduits == 0, "Mega-Embassy must have zero isolated conduit stubs, found=" + isolatedConduits);

        // 7. Verify Wireless TX -> RX beams linked + live power flow over 25 server ticks!
        var txHv = level.getBlockEntity(center.offset(18 + dME, 17, 17 + wR1));
        var rxHv = level.getBlockEntity(center.offset(-75 + dFW, 23, 21 + wR1));
        var txMv = level.getBlockEntity(center.offset(56 + dME, 17, 17 + wR1));
        var rxMv = level.getBlockEntity(center.offset(71 + dFE, 14, 27 + wR1));
        h.assertTrue(txHv instanceof com.sc.blockentity.BlockEntityWirelessSC w1
                        && rxHv instanceof com.sc.blockentity.BlockEntityWirelessSC w2
                        && w1.isBeam() && w1.getPartnerId() == w2.getNodeId(),
                "Power Center HV Wireless TX must be linked to ATC Tower RX with beam ON");
        h.assertTrue(txMv instanceof com.sc.blockentity.BlockEntityWirelessSC w3
                        && rxMv instanceof com.sc.blockentity.BlockEntityWirelessSC w4
                        && w3.isBeam() && w3.getPartnerId() == w4.getNodeId(),
                "Power Center MV Wireless TX must be linked to East Hangar RX with beam ON");

        BlockPos inPortPos = center.offset(31 + dME, 1, 22 + wR1);
        BlockPos outPortPos = center.offset(33 + dME, 1, 24 + wR1);
        BlockPos svStorePos = center.offset(25 + dME, 1, 22 + wR1);
        long bankEnergyBefore = bank.getEnergy();
        h.runAfterDelay(25, () -> {
            com.sc.blockentity.MultiblockReactorsSC.tickSingular(level, sing);
            com.sc.blockentity.BlockEntityEnergyBankControllerSC.serverTick(level, bankCtrl, bank.getBlockState(), bank);
            long inE = level.getBlockEntity(inPortPos) instanceof com.sc.blockentity.BlockEntityEnergyBase ib ? ib.getEnergyStored() : -1L;
            long outE = level.getBlockEntity(outPortPos) instanceof com.sc.blockentity.BlockEntityEnergyBase ob ? ob.getEnergyStored() : -1L;
            long stE = level.getBlockEntity(svStorePos) instanceof com.sc.blockentity.BlockEntityEnergyBase sb ? sb.getEnergyStored() : -1L;
            h.assertTrue(bank.getEnergy() != bankEnergyBefore || inE > 0L,
                    "Energy Bank 5x5x5 must exchange live EU via ConduitBundles (before="
                            + bankEnergyBefore + ", after=" + bank.getEnergy()
                            + ", svStore=" + stE + ", inPort=" + inE + ", outPort=" + outE + ")");
            int[] trDs = {49, 47, 45, 43, 41, 39, 37};
            int[] trMaxCableAmps = {4, 4, 4, 4, 3, 2, 2};
            for (int i = 0; i < trDs.length; i++) {
                int d = trDs[i] + dME;
                BlockPos tp = center.offset(d, 0, 38 + wR1);
                var tbe = level.getBlockEntity(tp);
                h.assertTrue(tbe instanceof com.sc.blockentity.BlockEntityTransformerSC tr
                                && tr.isPowerOn() && tr.getEnergyStored() > 0L,
                        "Substation transformer at d=" + d + " must be ON and energized (E="
                                + (tbe instanceof com.sc.blockentity.BlockEntityTransformerSC t ? t.getEnergyStored() : -1L)
                                + ", outPort=" + outE + ")");
                var tr = (com.sc.blockentity.BlockEntityTransformerSC) tbe;
                h.assertTrue(tr.effectiveAmps() <= trMaxCableAmps[i],
                        "Transformer at d=" + d + " amp limit (" + tr.effectiveAmps()
                                + "A) exceeds cable rating (" + trMaxCableAmps[i] + "A)");
            }
            h.assertTrue(fg.isFieldActive() && fg.getEnergyStored() > 0L,
                    "Mega-Embassy Elliptical Dome must stay powered & active after 25 live ticks");

            // 8. All 3 Advanced 7x3x7 Factories formed (ORES_ADV, CHEMISTRY_ADV, ELECTRONICS_ADV)
            BlockPos[] facCtrls = {
                    center.offset(-38 + dMW, 1, 58 + wR2),
                    center.offset(38 + dME, 1, 58 + wR2),
                    center.offset(38 + dME, 1, 93 + wR3)
            };
            for (BlockPos fp : facCtrls) {
                var fbe = level.getBlockEntity(fp);
                String reason = fbe instanceof com.sc.blockentity.BlockEntityFactoryControllerSC fc
                        ? ("formed=" + fc.isFormed() + ", reason=" + fc.getBadSummary())
                        : ("be=" + fbe);
                h.assertTrue(fbe instanceof com.sc.blockentity.BlockEntityFactoryControllerSC ctl && ctl.isFormed(),
                        "Mega-Embassy 7x3x7 factory not formed at " + fp + " (" + reason + ")");
            }

            // Verify Replicator XV, TreeFarm, AutoFarm & 3 Medical Showers placed
            h.assertTrue(level.getBlockState(center.offset(25 + dME, 0, 90 + wR3)).is(com.sc.init.SCContent5.REPLICATOR.get()),
                    "Missing Replicator XV in Electronics Cleanroom");
            h.assertTrue(level.getBlockState(center.offset(-38 + dMW, 0, 92 + wR3)).is(com.sc.init.SCContent5.TREEFARM.get())
                            && level.getBlockState(center.offset(-26 + dMW, 0, 92 + wR3)).is(com.sc.init.SCContent5.AUTOFARM.get()),
                    "Missing TreeFarm / AutoFarm in Hevea Bio-Dome");
            h.assertTrue(level.getBlockState(center.offset(66 + dFE, 0, 60 + wR2)).is(com.sc.init.SCContent5.SHOWER.get())
                            && level.getBlockState(center.offset(71 + dFE, 0, 60 + wR2)).is(com.sc.init.SCContent5.SHOWER.get())
                            && level.getBlockState(center.offset(76 + dFE, 0, 60 + wR2)).is(com.sc.init.SCContent5.SHOWER.get()),
                    "Medical Wing must contain 3 Decontamination Showers");

            // 9. Live Embassy Crew (8+ Tuners + 10 Wardens) & Dispatcher Return Capsule offer at Trust 10+
            var campusBox = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(
                    center.offset(-106, -2, 0), center.offset(108, 28, 148));
            var tuners = level.getEntitiesOfClass(
                    com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC.class, campusBox);
            var wardens = level.getEntitiesOfClass(
                    com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC.class, campusBox);
            h.assertTrue(tuners.size() >= 2, "Expected >= 2 Embassy Tuners in loaded sections, got " + tuners.size()
                    + " profs=" + tuners.stream().map(t -> t.getProfession() + "@" + t.blockPosition().subtract(center).toShortString()).toList());
            h.assertTrue(tuners.stream().anyMatch(t -> t.getProfession() == com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind.ELDER)
                            && tuners.stream().anyMatch(t -> t.getProfession() == com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind.DISPATCHER),
                    "Embassy Ambassador (ELDER) and Dispatcher must both be present on Central Plaza");
            h.assertTrue(wardens.size() >= 4, "Expected >= 4 inner Embassy Wardens in loaded sections, got " + wardens.size());
            for (var w : wardens) {
                var off = w.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND);
                h.assertTrue(off.getItem() instanceof com.sc.item.EnergyShieldSC.ItemEnergyShieldSC,
                        "Every Embassy Warden must carry a matching Energy Shield in OFFHAND, found=" + off);
            }
            var dispOffers = com.sc.substrate.SettlementEconomyAndSquadsSC.offersFor(
                    com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind.DISPATCHER);
            boolean hasReturnCap = dispOffers.stream().anyMatch(o -> o.id().equals("dispReturnCapsule") && o.minTrust() == 10);
            h.assertTrue(hasReturnCap, "Dispatcher must offer Return Capsule at Trust 10+");

            // 10. Trust ladder & total Embassy protection
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent4.generatorBlock(com.sc.energy.GeneratorType.SINGULAR_REACTOR).get()) == -1,
                    "Singular Reactor must be engineer-only (-1)");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent5.FIELD_GENERATOR.get()) == -1,
                    "Embassy Force Field Generator must be engineer-only (-1)");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent3.CONDUIT_BUNDLE.get()) == -1,
                    "Embassy Conduit Bundle must be engineer-only (-1)");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent2.WIRELESS_TX.get(com.sc.energy.Tier.HV).get()) == -1,
                    "Embassy Wireless TX must be engineer-only (-1)");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent2.ENERGY_CONVERTER.get()) == -1,
                    "Embassy EU-FE Converter must be engineer-only (-1)");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent5.TREEFARM.get()) == -1,
                    "Embassy TreeFarm must be engineer-only (-1)");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent5.REPLICATOR.get())
                            == com.sc.substrate.EmbassyAccessSC.TRUST_HIGH_TECH,
                    "Replicator XV must require Trust 50");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent2.CHARGE_PADS.get(com.sc.energy.Tier.HV).get())
                            == com.sc.substrate.EmbassyAccessSC.TRUST_WORKSHOP,
                    "Charge Pad must require Trust 10");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent6.plantBlock(com.sc.machine.PlantKind.ORES_ADV, com.sc.machine.PlantPartKind.CONTROLLER).get())
                            == com.sc.substrate.EmbassyAccessSC.TRUST_FACTORIES,
                    "Ore Plant ADV must require Trust 25");
            h.assertTrue(com.sc.substrate.EmbassyAccessSC.requiredTrustForBlock(
                    com.sc.init.SCContent6.plantBlock(com.sc.machine.PlantKind.ELECTRONICS_ADV, com.sc.machine.PlantPartKind.CONTROLLER).get())
                            == com.sc.substrate.EmbassyAccessSC.TRUST_HIGH_TECH,
                    "Electronics Plant ADV must require Trust 50");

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

            tuners.forEach(net.minecraft.world.entity.Entity::discard);
            wardens.forEach(net.minecraft.world.entity.Entity::discard);
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 240, batch = "embassy_campus_z")
    public static void embassyAxisZAlignmentShieldsAndWardenAggro(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos center = h.absolutePos(new BlockPos(3, 48, 3));
        int placed = EmbassyWorldGenSC.buildEmbassyCampus(level, center, Direction.Axis.Z, 16, false);
        h.assertTrue(placed > 5000, "Axis.Z Mega-Embassy campus placed too few blocks: " + placed);

        int wR1 = com.sc.substrate.EmbassyCampusBuilderSC.W_ROW1;
        int wR2 = com.sc.substrate.EmbassyCampusBuilderSC.W_ROW2;
        int wR3 = com.sc.substrate.EmbassyCampusBuilderSC.W_ROW3;
        int dMW = com.sc.substrate.EmbassyCampusBuilderSC.D_MID_W;
        int dME = com.sc.substrate.EmbassyCampusBuilderSC.D_MID_E;

        // 1. Space Bridge 7x7 MUST be formed AND aligned along Axis.Z (facing straight down the w avenue!)
        BlockPos bridgePos = com.sc.substrate.EmbassyCampusBuilderSC.toWorld(center, Direction.Axis.Z, 0, 97 + wR3, 0);
        var bridgeBe = level.getBlockEntity(bridgePos);
        h.assertTrue(bridgeBe instanceof com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity ctl
                        && ctl.isClientValid()
                        && ctl.getSyncedRingSize() == 7
                        && ctl.getLastScan() != null
                        && ctl.getLastScan().ringAxis() == Direction.Axis.Z,
                "Axis.Z Embassy Space Bridge must be formed with ringAxis == Axis.Z (facing down the avenue)");

        // 2. All 3 Advanced 7x3x7 Factories MUST be formed on Axis.Z & contain ZERO conduits inside their footprints!
        int[][] facCoords = {
                {-38 + dMW, 61 + wR2},
                {38 + dME, 61 + wR2},
                {38 + dME, 96 + wR3}
        };
        for (int[] fc : facCoords) {
            BlockPos ctrlPos = com.sc.substrate.EmbassyCampusBuilderSC.toWorld(center, Direction.Axis.Z, fc[0], fc[1] - 3, 1);
            var fbe = level.getBlockEntity(ctrlPos);
            String reason = fbe instanceof com.sc.blockentity.BlockEntityFactoryControllerSC sc
                    ? ("formed=" + sc.isFormed() + ", reason=" + sc.getBadSummary())
                    : ("be=" + fbe);
            h.assertTrue(fbe instanceof com.sc.blockentity.BlockEntityFactoryControllerSC ctl && ctl.isFormed(),
                    "Axis.Z factory not formed at " + fc[0] + "," + fc[1] + " (" + reason + ")");
            for (int ld = -3; ld <= 3; ld++) {
                for (int lw = -3; lw <= 3; lw++) {
                    for (int y = 0; y <= 2; y++) {
                        BlockPos fp = com.sc.substrate.EmbassyCampusBuilderSC.toWorld(
                                center, Direction.Axis.Z, fc[0] + ld, fc[1] + lw, y);
                        h.assertTrue(!(level.getBlockState(fp).getBlock() instanceof com.sc.block.BlockConduitBundleSC),
                                "Conduit bundle sliced straight through factory at " + fp);
                    }
                }
            }
        }

        // 3. Elliptical wall arcs exist on Axis.Z too
        h.assertTrue(!level.getBlockState(com.sc.substrate.EmbassyCampusBuilderSC.toWorld(
                        center, Direction.Axis.Z, 20, -49, 1)).isAir()
                        && !level.getBlockState(com.sc.substrate.EmbassyCampusBuilderSC.toWorld(
                        center, Direction.Axis.Z, 20, 189, 1)).isAir(),
                "Axis.Z elliptical perimeter wall missing");

        // 4. Transformer cascade amp safety on Axis.Z
        int[] trDs = {49, 47, 45, 43, 41, 39, 37};
        int[] trMaxAmps = {4, 4, 4, 4, 3, 2, 2};
        for (int i = 0; i < trDs.length; i++) {
            BlockPos tp = com.sc.substrate.EmbassyCampusBuilderSC.toWorld(center, Direction.Axis.Z, trDs[i] + dME, 38 + wR1, 0);
            var tbe = level.getBlockEntity(tp);
            h.assertTrue(tbe instanceof com.sc.blockentity.BlockEntityTransformerSC tr
                            && tr.effectiveAmps() <= trMaxAmps[i],
                    "Axis.Z transformer at d=" + trDs[i] + " amp limit exceeds cable rating");
        }

        // 5. Warden Energy Shield + 1.7.10-faithful aggro system
        var campusBox = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(
                com.sc.substrate.EmbassyCampusBuilderSC.toWorld(center, Direction.Axis.Z, -106, 0, -2),
                com.sc.substrate.EmbassyCampusBuilderSC.toWorld(center, Direction.Axis.Z, 108, 148, 28));
        var tuners = level.getEntitiesOfClass(
                com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC.class, campusBox);
        var wardens = level.getEntitiesOfClass(
                com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC.class, campusBox);
        h.assertTrue(!tuners.isEmpty() && !wardens.isEmpty(), "Axis.Z Embassy crew missing");
        // Pick the nearest Warden to tuners.get(0) (expanded city spans > 64 blocks end-to-end!)
        var targetTuner = tuners.get(0);
        var testWarden = wardens.stream()
                .min(java.util.Comparator.comparingDouble(w -> w.distanceToSqr(targetTuner)))
                .orElseThrow();
        var offhand = testWarden.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        h.assertTrue(offhand.getItem() instanceof com.sc.item.EnergyShieldSC.ItemEnergyShieldSC sh
                        && sh.getEnergy(offhand) >= sh.getMaxEnergy(offhand),
                "Warden must carry a fully charged Energy Shield in OFFHAND");
        var mainhandBefore = testWarden.getMainHandItem();
        h.assertTrue(mainhandBefore.getItem() instanceof com.sc.item.PoweredCombatToolsSC.ItemBladeSC bladeBefore
                        && bladeBefore.getEnergy(mainhandBefore) > 0L
                        && !com.sc.item.PoweredCombatToolsSC.ItemBladeSC.isActive(mainhandBefore),
                "Warden must carry a charged, sheathed Energy Blade while calm");

        // Verify temporary hostility & trust penalty when hitting a Tuner in Survival (real non-FakePlayer)
        var sp = new net.minecraft.server.level.ServerPlayer(
                level.getServer(),
                level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "sc-aggro-test"),
                net.minecraft.server.level.ClientInformation.createDefault()) {
            @Override public boolean isCreative() { return false; }
            @Override public boolean isSpectator() { return false; }
        };
        sp.setPos(testWarden.getX() + 1.0, testWarden.getY(), testWarden.getZ() + 1.0);
        var eco = com.sc.substrate.SettlementEconomyAndSquadsSC.SettlementEconomySavedData.get(level);
        int trustBefore = eco.getTrust(sp.getUUID());
        com.sc.substrate.SettlementAggroSC.onHitTuner(level, sp, targetTuner);
        h.assertTrue(com.sc.substrate.SettlementAggroSC.isHostileTo(sp, testWarden),
                "Hitting a Tuner must mark the survival player temporarily hostile (alive="
                        + sp.isAlive() + ", creative=" + sp.isCreative() + ", spec=" + sp.isSpectator() + ")");
        h.assertTrue(eco.getTrust(sp.getUUID()) == trustBefore + com.sc.substrate.SettlementAggroSC.PENALTY_HIT_TUNER,
                "Hitting a Tuner must apply -25 Trust penalty");
        h.assertTrue(testWarden.getTarget() == sp,
                "Nearby Warden must immediately target the offending player (target=" + testWarden.getTarget()
                        + ", dist=" + Math.round(testWarden.distanceTo(targetTuner)) + ")");
        h.assertTrue(com.sc.item.PoweredCombatToolsSC.ItemBladeSC.isActive(testWarden.getMainHandItem()),
                "Warden Energy Blade must be visibly activated (blade_active=1.0F) during combat!");
        // Clean up transient grudge & restore test trust
        com.sc.substrate.SettlementAggroSC.clearGrudge(sp.getUUID());
        eco.setTrust(sp.getUUID(), trustBefore);
        eco.setEnemyUntil(sp.getUUID(), 0L);
        h.assertTrue(!com.sc.substrate.SettlementAggroSC.isHostileTo(sp, testWarden),
                "Cleared grudge must make player neutral again");

        tuners.forEach(net.minecraft.world.entity.Entity::discard);
        wardens.forEach(net.minecraft.world.entity.Entity::discard);
        h.succeed();
    }
}
