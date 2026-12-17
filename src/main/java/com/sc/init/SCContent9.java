package com.sc.init;

import com.mojang.serialization.MapCodec;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import com.sc.substrate.SubstrateBlocksAndItemsSC.ArcCrackBlockEntity;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockArcCrackSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockBreakdownConsoleSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockCampSafeSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockCrackedRtgSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockEmbassyRingSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockRelaySC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockSettlementCoreSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockStolenSolarSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockSubstrateFloraSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BlockSubstrateOreSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BreakdownConsoleBlockEntity;
import com.sc.substrate.SubstrateBlocksAndItemsSC.EmbassyRingBlockEntity;
import com.sc.substrate.SubstrateBlocksAndItemsSC.ItemBreachProtocolSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.ItemJournalSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.ItemLithoModuleSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.ItemNavRecordSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.ItemStructureFinderSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.ItemWantedTokenSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC.RelayBlockEntity;
import com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity;
import com.sc.substrate.SubstrateBlocksAndItemsSC.StolenSolarBlockEntity;
import com.sc.substrate.SubstrateDimensionSC;
import com.sc.substrate.SubstrateEnumsSC.AirfieldBlockKind;
import com.sc.substrate.SubstrateEnumsSC.ArenaBlockKind;
import com.sc.substrate.SubstrateEnumsSC.BreachProtocolKind;
import com.sc.substrate.SubstrateEnumsSC.CampBlockKind;
import com.sc.substrate.SubstrateEnumsSC.RelicKind;
import com.sc.substrate.SubstrateEnumsSC.RuinBlockKind;
import com.sc.substrate.SubstrateEnumsSC.SubstrateRockKind;
import com.sc.substrate.SubstrateEnumsSC.SubstrateWildKind;
import com.sc.worldgen.OreEntry;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCContent9 {
    private SCContent9() {}

    public static final Map<SubstrateRockKind, DeferredBlock<Block>> SUBSTRATE_ROCKS =
            new EnumMap<>(SubstrateRockKind.class);

    public static final Map<OreEntry, DeferredBlock<BlockSubstrateOreSC>> SUBSTRATE_ORES =
            new EnumMap<>(OreEntry.class);

    public static final Map<SubstrateWildKind, DeferredBlock<Block>> WILD_BLOCKS =
            new EnumMap<>(SubstrateWildKind.class);

    public static final Map<RuinBlockKind, DeferredBlock<Block>> RUIN_BLOCKS =
            new EnumMap<>(RuinBlockKind.class);

    public static final Map<CampBlockKind, DeferredBlock<Block>> CAMP_BLOCKS =
            new EnumMap<>(CampBlockKind.class);

    public static final Map<ArenaBlockKind, DeferredBlock<Block>> ARENA_BLOCKS =
            new EnumMap<>(ArenaBlockKind.class);

    public static final Map<AirfieldBlockKind, DeferredBlock<Block>> AIRFIELD_BLOCKS =
            new EnumMap<>(AirfieldBlockKind.class);

    public static final Map<RelicKind, DeferredItem<Item>> RELICS =
            new EnumMap<>(RelicKind.class);

    public static final Map<BreachProtocolKind, DeferredItem<ItemBreachProtocolSC>> BREACH_PROTOCOLS =
            new EnumMap<>(BreachProtocolKind.class);

    private static BlockBehaviour.Properties unbreakableMetal(int light) {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .strength(-1.0F, 3600000.0F)
                .noLootTable()
                .sound(SoundType.METAL)
                .lightLevel(s -> light);
    }

    static {
        for (SubstrateRockKind k : SubstrateRockKind.values()) {
            SUBSTRATE_ROCKS.put(k, registerBlock(k.id(), () -> new Block(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_CYAN)
                            .strength(3.0F, 8.0F)
                            .sound(SoundType.STONE)
                            .requiresCorrectToolForDrops()
                            .lightLevel(s -> k == SubstrateRockKind.TRACE_NODE ? 6 : 0)
            ), "substrate.rocks"));
        }

        for (OreEntry ore : OreEntry.values()) {
            String id = "substrate_ore_" + ore.oreName();
            SUBSTRATE_ORES.put(ore, registerBlock(id, () -> new BlockSubstrateOreSC(
                    ore,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_CYAN)
                            .strength(3.5F, 8.0F)
                            .sound(SoundType.STONE)
                            .requiresCorrectToolForDrops()
            ), "substrate.ores"));
        }

        for (SubstrateWildKind k : SubstrateWildKind.values()) {
            Supplier<Block> factory = switch (k) {
                case ARC_CRACK -> () -> new BlockArcCrackSC(unbreakableMetal(k.light()));
                case CRACKED_RTG -> () -> new BlockCrackedRtgSC(unbreakableMetal(k.light()).randomTicks());
                case WIREWEED, DIODE_MOSS -> () -> new BlockSubstrateFloraSC(
                        BlockBehaviour.Properties.of()
                                .mapColor(MapColor.COLOR_CYAN)
                                .noCollission()
                                .noOcclusion()
                                .instabreak()
                                .sound(SoundType.GRASS)
                                .lightLevel(s -> k.light()));
                case SINGULAR_GLASS -> () -> new Block(
                        unbreakableMetal(k.light()).noOcclusion().sound(SoundType.GLASS));
                default -> () -> new Block(unbreakableMetal(k.light()));
            };
            WILD_BLOCKS.put(k, registerBlock(k.id(), factory, "substrate.wild"));
        }

        for (RuinBlockKind k : RuinBlockKind.values()) {
            RUIN_BLOCKS.put(k, registerBlock(k.id(), () -> new Block(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.0F, 10.0F)
                            .sound(k == RuinBlockKind.CAMP_TARP ? SoundType.WOOL : SoundType.METAL)
                            .requiresCorrectToolForDrops()
                            .lightLevel(s -> k.light())
            ), "substrate.ruins"));
        }

        for (CampBlockKind k : CampBlockKind.values()) {
            Supplier<Block> factory = switch (k) {
                case STOLEN_SOLAR -> () -> new BlockStolenSolarSC(
                        BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                                .strength(3.0F, 8.0F).sound(SoundType.METAL).requiresCorrectToolForDrops());
                case CAMP_SAFE -> () -> new BlockCampSafeSC(
                        BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                                .strength(4.0F, 12.0F).sound(SoundType.METAL).requiresCorrectToolForDrops());
                default -> () -> new Block(
                        BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                                .strength(3.0F, 8.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()
                                .lightLevel(s -> k == CampBlockKind.STOLEN_FIELD ? 8 : 0));
            };
            CAMP_BLOCKS.put(k, registerBlock(k.id(), factory, "substrate.camps"));
        }

        for (ArenaBlockKind k : ArenaBlockKind.values()) {
            Supplier<Block> factory = k == ArenaBlockKind.BREAKDOWN_CONSOLE
                    ? () -> new BlockBreakdownConsoleSC(unbreakableMetal(k.light()))
                    : () -> new Block(unbreakableMetal(k.light()));
            ARENA_BLOCKS.put(k, registerBlock(k.id(), factory, "substrate.arena"));
        }

        for (AirfieldBlockKind k : AirfieldBlockKind.values()) {
            AIRFIELD_BLOCKS.put(k, registerBlock(k.id(), () -> new Block(
                    unbreakableMetal(k.light()).sound(SoundType.STONE)
            ), "embassy.airfield"));
        }

        for (RelicKind k : RelicKind.values()) {
            RELICS.put(k, registerItem(k.id(), () -> new Item(new Item.Properties().stacksTo(16)),
                    "substrate.relics"));
        }

        for (BreachProtocolKind k : BreachProtocolKind.values()) {
            BREACH_PROTOCOLS.put(k, registerItem(k.id(),
                    () -> new ItemBreachProtocolSC(k, new Item.Properties()),
                    "substrate.arena"));
        }
    }

    public static final DeferredBlock<Block> CRYSTAL_DRUSE = registerBlock(
            "crystal_druse",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIAMOND)
                    .noOcclusion()
                    .strength(1.5F, 3.0F)
                    .sound(SoundType.AMETHYST)
                    .requiresCorrectToolForDrops()
                    .lightLevel(s -> 9)),
            "substrate.druse"
    );

    public static final DeferredBlock<BlockSettlementCoreSC> SETTLEMENT_CORE = registerBlock(
            "settlement_core",
            () -> new BlockSettlementCoreSC(unbreakableMetal(12)),
            "substrate.settlements"
    );

    public static final DeferredBlock<Block> SETTLEMENT_GLASS = registerBlock(
            "settlement_glass",
            () -> new Block(unbreakableMetal(0).noOcclusion().sound(SoundType.GLASS)),
            "substrate.settlements"
    );

    public static final DeferredBlock<Block> DOCK_PLATE = registerBlock(
            "dock_plate",
            () -> new Block(unbreakableMetal(0)),
            "substrate.settlements"
    );

    public static final DeferredBlock<Block> DOCK_BEACON = registerBlock(
            "dock_beacon",
            () -> new Block(unbreakableMetal(14)),
            "substrate.settlements"
    );

    public static final DeferredBlock<BlockEmbassyRingSC> EMBASSY_RING = registerBlock(
            "embassy_ring",
            () -> new BlockEmbassyRingSC(unbreakableMetal(13)),
            "embassy.overview"
    );

    public static final DeferredBlock<BlockRelaySC> RELAY = registerBlock(
            "relay_relay",
            () -> new BlockRelaySC(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.5F, 10.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .lightLevel(s -> 7)),
            "substrate.relay"
    );

    public static final DeferredBlock<Block> RELAY_MAST = registerBlock(
            "relay_mast",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.5F, 10.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()),
            "substrate.relay"
    );

    public static final DeferredItem<ItemStructureFinderSC> RUIN_FINDER = registerItem(
            "ruin_finder",
            () -> new ItemStructureFinderSC(ItemStructureFinderSC.TargetKind.RUIN, new Item.Properties()),
            "substrate.ruins"
    );

    public static final DeferredItem<Item> CREDIT_CHIP = registerItem(
            "credit_chip",
            () -> new Item(new Item.Properties().stacksTo(64)),
            "substrate.settlements"
    );

    public static final DeferredItem<ItemStructureFinderSC> SETTLEMENT_MAP = registerItem(
            "settlement_map",
            () -> new ItemStructureFinderSC(ItemStructureFinderSC.TargetKind.SETTLEMENT, new Item.Properties()),
            "substrate.settlements"
    );

    public static final DeferredItem<ItemStructureFinderSC> ARENA_COORDINATOR = registerItem(
            "arena_coordinator",
            () -> new ItemStructureFinderSC(ItemStructureFinderSC.TargetKind.ARENA, new Item.Properties()),
            "substrate.arena"
    );

    public static final DeferredItem<ItemJournalSC> JOURNAL_SC = registerItem(
            "journal_sc",
            () -> new ItemJournalSC(new Item.Properties()),
            "substrate.journals"
    );

    public static final DeferredItem<Item> PAINT_SCHEME_LITHOGRAPHER = registerItem(
            "paint_scheme_lithographer",
            () -> new Item(new Item.Properties().stacksTo(16)),
            "substrate.finale"
    );

    public static final DeferredItem<Item> PAINT_SCHEME_TUNER = registerItem(
            "paint_scheme_tuner",
            () -> new Item(new Item.Properties().stacksTo(16)),
            "substrate.finale"
    );

    public static final DeferredItem<ItemLithoModuleSC> LITHO_MODULE = registerItem(
            "litho_module",
            () -> new ItemLithoModuleSC(new Item.Properties()),
            "substrate.finale"
    );

    public static final DeferredItem<ItemNavRecordSC> NAV_RECORD = registerItem(
            "nav_record",
            () -> new ItemNavRecordSC(new Item.Properties()),
            "substrate.finale"
    );

    public static final DeferredItem<ItemStructureFinderSC> EMBASSY_FINDER = registerItem(
            "embassy_finder",
            () -> new ItemStructureFinderSC(ItemStructureFinderSC.TargetKind.EMBASSY, new Item.Properties()),
            "embassy.overview"
    );

    public static final DeferredItem<ItemWantedTokenSC> WANTED_TOKEN = registerItem(
            "wanted_token",
            () -> new ItemWantedTokenSC(new Item.Properties()),
            "substrate.settlements"
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ArcCrackBlockEntity>>
            ARC_CRACK_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "arc_crack",
                    () -> BlockEntityType.Builder.of(
                            ArcCrackBlockEntity::new,
                            WILD_BLOCKS.get(SubstrateWildKind.ARC_CRACK).get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StolenSolarBlockEntity>>
            STOLEN_SOLAR_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "stolen_solar",
                    () -> BlockEntityType.Builder.of(
                            StolenSolarBlockEntity::new,
                            CAMP_BLOCKS.get(CampBlockKind.STOLEN_SOLAR).get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SettlementCoreBlockEntity>>
            SETTLEMENT_CORE_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "settlement_core",
                    () -> BlockEntityType.Builder.of(
                            SettlementCoreBlockEntity::new,
                            SETTLEMENT_CORE.get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BreakdownConsoleBlockEntity>>
            BREAKDOWN_CONSOLE_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "breakdown_console",
                    () -> BlockEntityType.Builder.of(
                            BreakdownConsoleBlockEntity::new,
                            ARENA_BLOCKS.get(ArenaBlockKind.BREAKDOWN_CONSOLE).get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EmbassyRingBlockEntity>>
            EMBASSY_RING_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "embassy_ring",
                    () -> BlockEntityType.Builder.of(
                            EmbassyRingBlockEntity::new,
                            EMBASSY_RING.get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RelayBlockEntity>>
            RELAY_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "relay",
                    () -> BlockEntityType.Builder.of(
                            RelayBlockEntity::new,
                            RELAY.get()
                    ).build(null)
            );

    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>,
            MapCodec<SubstrateDimensionSC.SubstrateChunkGenerator>> SUBSTRATE_CHUNK_GENERATOR =
            SCRegistries.CHUNK_GENERATORS.register(
                    "substrate",
                    () -> SubstrateDimensionSC.SubstrateChunkGenerator.CODEC
            );

    public static DeferredBlock<Block> rock(SubstrateRockKind kind) { return SUBSTRATE_ROCKS.get(kind); }
    public static DeferredBlock<BlockSubstrateOreSC> substrateOre(OreEntry ore) { return SUBSTRATE_ORES.get(ore); }
    public static DeferredBlock<Block> wild(SubstrateWildKind kind) { return WILD_BLOCKS.get(kind); }
    public static DeferredBlock<Block> ruin(RuinBlockKind kind) { return RUIN_BLOCKS.get(kind); }
    public static DeferredBlock<Block> camp(CampBlockKind kind) { return CAMP_BLOCKS.get(kind); }
    public static DeferredBlock<Block> arena(ArenaBlockKind kind) { return ARENA_BLOCKS.get(kind); }
    public static DeferredBlock<Block> airfield(AirfieldBlockKind kind) { return AIRFIELD_BLOCKS.get(kind); }
    public static DeferredItem<Item> relic(RelicKind kind) { return RELICS.get(kind); }
    public static DeferredItem<ItemBreachProtocolSC> breachProtocol(BreachProtocolKind kind) { return BREACH_PROTOCOLS.get(kind); }

    private static <T extends Block> DeferredBlock<T> registerBlock(
            String id, Supplier<T> factory, String bookEntry) {
        DeferredBlock<T> block = SCRegistries.BLOCKS.register(id, factory);
        DeferredItem<BlockItem> item = SCRegistries.ITEMS.register(
                id, () -> new BlockItem(block.get(), new Item.Properties()));
        SCBookLinks.bind(block, bookEntry);
        SCBookLinks.bind(item, bookEntry);
        return block;
    }

    private static <T extends Item> DeferredItem<T> registerItem(
            String id, Supplier<T> factory, String bookEntry) {
        DeferredItem<T> item = SCRegistries.ITEMS.register(id, factory);
        SCBookLinks.bind(item, bookEntry);
        return item;
    }

    public static void init() {}
}
