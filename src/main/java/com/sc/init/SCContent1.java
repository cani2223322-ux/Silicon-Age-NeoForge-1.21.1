package com.sc.init;

import com.sc.block.BlockHeveaCutSC;
import com.sc.block.BlockHeveaLeavesSC;
import com.sc.block.BlockHeveaLogSC;
import com.sc.block.BlockHeveaSaplingSC;
import com.sc.block.BlockLatexCupSC;
import com.sc.block.BlockLeadShellSC;
import com.sc.item.ItemHeveaTapSC;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import com.sc.worldgen.HeveaTreeFeatureSC;
import com.sc.worldgen.OreEntry;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCContent1 {

    private static final String HEVEA_BOOK_KEY = "world.hevea";

    public static final Map<OreEntry, DeferredBlock<Block>> STONE_ORES =
            registerOres(false);

    public static final Map<OreEntry, DeferredBlock<Block>> DEEPSLATE_ORES =
            registerOres(true);

    public static final DeferredBlock<Block> LIMESTONE =
            registerBlock(
                    "limestone",
                    () -> new Block(BlockBehaviour.Properties.of()
                            .strength(1.5F, 5.0F)
                            .requiresCorrectToolForDrops()),
                    "world.limestone"
            );

    public static final DeferredBlock<Block> LEAD_BLOCK =
            registerBlock(
                    "lead_block",
                    () -> new BlockLeadShellSC(BlockBehaviour.Properties.of()
                            .strength(5.0F, 12.0F)
                            .sound(SoundType.METAL)
                            .requiresCorrectToolForDrops()
                            .pushReaction(PushReaction.BLOCK)),
                    "radiation.lead"
            );

    public static final DeferredBlock<TransparentBlock> LEAD_GLASS =
            registerBlock(
                    "lead_glass",
                    () -> new BlockLeadShellSC.Glass(BlockBehaviour.Properties.of()
                            .strength(1.5F, 10.0F)
                            .sound(SoundType.GLASS)
                            .noOcclusion()
                            .isViewBlocking((s, g, p) -> false)
                            .isSuffocating((s, g, p) -> false)
                            .pushReaction(PushReaction.BLOCK)),
                    "radiation.lead"
            );

    public static final Map<Material, DeferredBlock<Block>> METAL_BLOCKS =
            registerMetalBlocks();

    public static final Map<
            Material, Map<MaterialItemKind, DeferredItem<Item>>>
            MATERIAL_ITEMS = registerMaterialItems();

    public static final Map<SiliconMaterial, DeferredItem<Item>>
            SILICON_ITEMS = registerSiliconItems();

    public static final Map<SimpleComponentId, DeferredItem<Item>>
            SIMPLE_COMPONENTS = registerSimpleComponents();

    public static final DeferredBlock<BlockHeveaLogSC> HEVEA_LOG =
            registerBlock(
                    "hevea_log",
                    () -> new BlockHeveaLogSC(BlockBehaviour.Properties.of()
                            .strength(2.0F)
                            .sound(SoundType.WOOD)),
                    HEVEA_BOOK_KEY
            );

    public static final DeferredBlock<BlockHeveaCutSC> HEVEA_CUT =
            registerBlock(
                    "hevea_cut",
                    () -> new BlockHeveaCutSC(
                            () -> component(SimpleComponentId.LATEX).get(),
                            BlockBehaviour.Properties.of()
                                    .strength(2.0F)
                                    .sound(SoundType.WOOD)
                    ),
                    HEVEA_BOOK_KEY
            );

    public static final DeferredBlock<BlockHeveaLeavesSC> HEVEA_LEAVES =
            registerBlock(
                    "hevea_leaves",
                    () -> new BlockHeveaLeavesSC(BlockBehaviour.Properties.of()
                            .strength(0.2F)
                            .sound(SoundType.GRASS)
                            .noOcclusion()
                            .isSuffocating((s, g, p) -> false)
                            .isViewBlocking((s, g, p) -> false)),
                    HEVEA_BOOK_KEY
            );

    public static final DeferredBlock<BlockHeveaSaplingSC> HEVEA_SAPLING =
            registerBlock(
                    "hevea_sapling",
                    () -> new BlockHeveaSaplingSC(
                            () -> HEVEA_LOG.get(),
                            () -> HEVEA_CUT.get(),
                            () -> HEVEA_LEAVES.get(),
                            BlockBehaviour.Properties.of()
                                    .strength(0.0F)
                                    .sound(SoundType.GRASS)
                                    .noCollission()
                    ),
                    HEVEA_BOOK_KEY
            );

    public static final DeferredBlock<BlockLatexCupSC> LATEX_CUP =
            registerBlock(
                    "latex_cup",
                    () -> new BlockLatexCupSC(
                            () -> component(SimpleComponentId.LATEX).get(),
                            BlockBehaviour.Properties.of()
                                    .strength(0.4F)
                                    .sound(SoundType.STONE)
                                    .noOcclusion()
                    ),
                    HEVEA_BOOK_KEY
            );

    public static final DeferredItem<ItemHeveaTapSC> HEVEA_TAP =
            registerItem(
                    "hevea_tap",
                    () -> new ItemHeveaTapSC(
                            new Item.Properties()
                                    .durability(ItemHeveaTapSC.MAX_USES)
                    ),
                    HEVEA_BOOK_KEY
            );

    public static final DeferredHolder<Feature<?>, HeveaTreeFeatureSC>
            HEVEA_TREE_FEATURE = SCRegistries.FEATURES.register(
                    "hevea_tree",
                    () -> new HeveaTreeFeatureSC(
                            () -> HEVEA_LOG.get(),
                            () -> HEVEA_CUT.get(),
                            () -> HEVEA_LEAVES.get()
                    )
            );

    private SCContent1() {
    }

    private static <B extends Block> DeferredBlock<B> registerBlock(
            String id,
            Supplier<B> factory,
            String bookKey
    ) {
        DeferredBlock<B> block = SCRegistries.BLOCKS.register(id, factory);
        SCBookLinks.bind(block, bookKey);

        registerItem(
                id,
                () -> new BlockItem(block.get(), new Item.Properties()),
                bookKey
        );

        return block;
    }

    private static <I extends Item> DeferredItem<I> registerItem(
            String id,
            Supplier<I> factory,
            String bookKey
    ) {
        DeferredItem<I> item = SCRegistries.ITEMS.register(id, factory);
        SCBookLinks.bind(item, bookKey);
        return item;
    }

    private static Map<OreEntry, DeferredBlock<Block>> registerOres(
            boolean deepslate
    ) {
        EnumMap<OreEntry, DeferredBlock<Block>> ores =
                new EnumMap<>(OreEntry.class);

        for (OreEntry ore : OreEntry.values()) {
            if (ore == OreEntry.CHALCOPYRITE) {
                ores.put(
                        ore,
                        deepslate
                                ? SCContent0.DEEPSLATE_CHALCOPYRITE_ORE
                                : SCContent0.CHALCOPYRITE_ORE
                );
                continue;
            }

            String id = deepslate
                    ? ore.deepslateBlockId()
                    : ore.stoneBlockId();

            ores.put(
                    ore,
                    registerBlock(
                            id,
                            () -> {
                                BlockBehaviour.Properties properties =
                                        BlockBehaviour.Properties.of()
                                                .strength(
                                                        deepslate ? 4.5F : 3.0F,
                                                        3.0F
                                                )
                                                .requiresCorrectToolForDrops();

                                if (deepslate) {
                                    properties.sound(SoundType.DEEPSLATE);
                                }

                                return new Block(properties);
                            },
                            "ore." + ore.oreName()
                    )
            );
        }

        return Collections.unmodifiableMap(ores);
    }

    private static Map<Material, DeferredBlock<Block>> registerMetalBlocks() {
        EnumMap<Material, DeferredBlock<Block>> blocks =
                new EnumMap<>(Material.class);

        for (Material m : Material.values()) {
            if (!m.hasMetalBlock()) {
                continue;
            }

            float hardness = m.isHardMetal()
                    ? 8.0F : m.isSoftMetal() ? 3.0F : 5.0F;

            float resistance = m.isHardMetal()
                    ? 60.0F : m.isSoftMetal() ? 6.0F : 10.0F;

            blocks.put(
                    m,
                    registerBlock(
                            m.metalBlockId(),
                            () -> new Block(BlockBehaviour.Properties.of()
                                    .strength(hardness, resistance)
                                    .sound(SoundType.METAL)
                                    .requiresCorrectToolForDrops()),
                            "material." + m.stem()
                    )
            );
        }

        return Collections.unmodifiableMap(blocks);
    }

    private static Map<Material, Map<MaterialItemKind, DeferredItem<Item>>>
            registerMaterialItems() {
        EnumMap<Material, Map<MaterialItemKind, DeferredItem<Item>>> materials =
                new EnumMap<>(Material.class);

        for (Material m : Material.values()) {
            EnumMap<MaterialItemKind, DeferredItem<Item>> items =
                    new EnumMap<>(MaterialItemKind.class);

            for (MaterialItemKind k : MaterialItemKind.values()) {
                if (!m.has(k)) {
                    continue;
                }

                if (m == Material.COPPER
                        && k == MaterialItemKind.CRUSHED_ORE) {
                    items.put(k, SCContent0.CRUSHED_ORE_COPPER);
                    continue;
                }

                items.put(
                        k,
                        registerItem(
                                m.itemId(k),
                                () -> new Item(new Item.Properties()),
                                "material." + m.stem()
                        )
                );
            }

            materials.put(m, Collections.unmodifiableMap(items));
        }

        return Collections.unmodifiableMap(materials);
    }

    private static Map<SiliconMaterial, DeferredItem<Item>>
            registerSiliconItems() {
        EnumMap<SiliconMaterial, DeferredItem<Item>> items =
                new EnumMap<>(SiliconMaterial.class);

        for (SiliconMaterial si : SiliconMaterial.values()) {
            items.put(
                    si,
                    registerItem(
                            si.registryId(),
                            () -> new Item(new Item.Properties()),
                            "silicon." + si.textureName()
                    )
            );
        }

        return Collections.unmodifiableMap(items);
    }

    private static Map<SimpleComponentId, DeferredItem<Item>>
            registerSimpleComponents() {
        EnumMap<SimpleComponentId, DeferredItem<Item>> components =
                new EnumMap<>(SimpleComponentId.class);

        for (SimpleComponentId c : SimpleComponentId.values()) {
            components.put(
                    c,
                    registerItem(
                            c.id(),
                            () -> new Item(new Item.Properties()
                                    .stacksTo(c.maxStackSize())
                                    .rarity(c.isRare()
                                            ? Rarity.RARE
                                            : Rarity.COMMON)),
                            "component." + c.bookEntryKey()
                    )
            );
        }

        return Collections.unmodifiableMap(components);
    }

    public static DeferredBlock<Block> stoneOre(OreEntry ore) {
        return STONE_ORES.get(Objects.requireNonNull(ore, "ore"));
    }

    public static DeferredBlock<Block> deepslateOre(OreEntry ore) {
        return DEEPSLATE_ORES.get(Objects.requireNonNull(ore, "ore"));
    }

    public static DeferredBlock<Block> metalBlock(Material m) {
        return METAL_BLOCKS.get(Objects.requireNonNull(m, "material"));
    }

    public static DeferredItem<Item> materialItem(
            Material m,
            MaterialItemKind k
    ) {
        return MATERIAL_ITEMS
                .get(Objects.requireNonNull(m, "material"))
                .get(Objects.requireNonNull(k, "kind"));
    }

    public static DeferredItem<Item> siliconItem(SiliconMaterial si) {
        return SILICON_ITEMS.get(Objects.requireNonNull(si, "siliconMaterial"));
    }

    public static DeferredItem<Item> component(SimpleComponentId c) {
        return SIMPLE_COMPONENTS.get(Objects.requireNonNull(c, "component"));
    }

    /**
     * Вызвать SCContent1.init() и SCFluids.init() из SCRegistries.register()
     * после SCContent0.init() и до подключения DeferredRegister к modBus.
     */
    public static void init() {
    }
}
