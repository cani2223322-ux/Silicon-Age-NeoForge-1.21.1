package com.sc.init;

import com.sc.block.BlockCableSC;
import com.sc.block.BlockCrusherSC;
import com.sc.block.BlockSolidFuelGeneratorSC;
import com.sc.block.BlockTankSC;
import com.sc.blockentity.BlockEntityCableSC;
import com.sc.blockentity.BlockEntityCrusherSC;
import com.sc.blockentity.BlockEntitySolidFuelGeneratorSC;
import com.sc.blockentity.BlockEntityTankSC;
import com.sc.energy.CableType;
import com.sc.item.ItemUpgradeSC;
import com.sc.item.ItemWrenchSC;
import com.sc.item.ItemWrenchSC.WrenchTier;
import com.sc.machine.UpgradeType;
import com.sc.menu.CrusherMenu;
import com.sc.menu.SolidFuelGeneratorMenu;
import com.sc.recipe.CrusherRecipe;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import com.sc.item.ItemConduitSC;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCContent0 {

    public static final DeferredBlock<Block> CHALCOPYRITE_ORE =
            registerBlock(
                    "chalcopyrite_ore",
                    () -> new Block(BlockBehaviour.Properties.of()
                            .strength(3.0F, 3.0F)
                            .requiresCorrectToolForDrops()),
                    "ore.chalcopyrite"
            );

    public static final DeferredBlock<Block> DEEPSLATE_CHALCOPYRITE_ORE =
            registerBlock(
                    "deepslate_chalcopyrite_ore",
                    () -> new Block(BlockBehaviour.Properties.of()
                            .strength(4.5F, 3.0F)
                            .sound(SoundType.DEEPSLATE)
                            .requiresCorrectToolForDrops()),
                    "ore.chalcopyrite"
            );

    public static final DeferredBlock<BlockCableSC> CABLE_COPPER_INSULATED =
            registerBlock(
                    "cable_copper_insulated",
                    () -> new BlockCableSC(
                            CableType.COPPER_INSULATED,
                            () -> SCContent0.CABLE_BE.get(),
                            BlockBehaviour.Properties.of()
                                    .noOcclusion()
                                    .strength(1.0F, 3.0F)
                    ),
                    "energy.cables"
            );

    public static final DeferredBlock<BlockCableSC> CABLE_TUNGSTEN =
            registerBlock(
                    "cable_tungsten",
                    () -> new BlockCableSC(
                            CableType.TUNGSTEN,
                            () -> SCContent0.CABLE_BE.get(),
                            BlockBehaviour.Properties.of()
                                    .noOcclusion()
                                    .strength(1.5F, 4.0F)
                    ),
                    "energy.cables"
            );

    public static final DeferredBlock<BlockSolidFuelGeneratorSC>
            SOLID_FUEL_GENERATOR = registerBlock(
                    "solid_fuel",
                    () -> new BlockSolidFuelGeneratorSC(
                            () -> SCContent0.SOLID_FUEL_BE.get(),
                            (sp, be) -> sp.openMenu(
                                    new SimpleMenuProvider(
                                            (id, inv, p) ->
                                                    new SolidFuelGeneratorMenu(
                                                            SCContent0.SOLID_FUEL_MENU.get(),
                                                            id, inv, be
                                                    ),
                                            be.getBlockState().getBlock().getName()
                                    ),
                                    be.getBlockPos()
                            ),
                            BlockBehaviour.Properties.of()
                                    .strength(3.5F, 6.0F)
                                    .requiresCorrectToolForDrops()
                                    .lightLevel(st ->
                                            st.getValue(BlockStateProperties.LIT)
                                                    ? 13 : 0)
                    ),
                    "generator.solid_fuel"
            );

    public static final DeferredBlock<BlockCrusherSC> CRUSHER =
            registerBlock(
                    "crusher",
                    () -> new BlockCrusherSC(
                            () -> SCContent0.CRUSHER_BE.get(),
                            (sp, be) -> sp.openMenu(
                                    new SimpleMenuProvider(
                                            (id, inv, p) -> new CrusherMenu(
                                                    SCContent0.CRUSHER_MENU.get(),
                                                    id, inv, be
                                            ),
                                            be.getBlockState().getBlock().getName()
                                    ),
                                    be.getBlockPos()
                            ),
                            BlockBehaviour.Properties.of()
                                    .strength(3.5F, 6.0F)
                                    .requiresCorrectToolForDrops()
                                    .lightLevel(st ->
                                            st.getValue(BlockStateProperties.LIT)
                                                    ? 10 : 0)
                    ),
                    "machine.crusher"
            );

    public static final DeferredBlock<BlockTankSC> TANK_STEEL =
            registerBlock(
                    "tank_steel",
                    () -> new BlockTankSC(
                            BlockTankSC.TankTier.STEEL,
                            () -> SCContent0.TANK_BE.get(),
                            BlockBehaviour.Properties.of()
                                    .noOcclusion()
                                    .strength(3.0F, 10.0F)
                                    .sound(SoundType.GLASS)
                    ),
                    "logistics.tanks"
            );

    public static final DeferredItem<Item> CRUSHED_ORE_COPPER =
            registerItem(
                    "crushed_ore_copper",
                    () -> new Item(new Item.Properties()),
                    "material.copper"
            );

    public static final DeferredItem<ItemWrenchSC> WRENCH =
            registerWrench(WrenchTier.BASIC);

    public static final DeferredItem<ItemWrenchSC> WRENCH_ELECTRIC =
            registerWrench(WrenchTier.ELECTRIC);

    public static final DeferredItem<ItemWrenchSC> WRENCH_QUANTUM =
            registerWrench(WrenchTier.QUANTUM);

    public static final Map<UpgradeType, DeferredItem<ItemUpgradeSC>>
            UPGRADES = registerUpgrades();

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityCableSC>>
            CABLE_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "cable",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityCableSC(
                                    SCContent0.CABLE_BE.get(), pos, state
                            ),
                            SCContent2.allCableBlocks()
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityTankSC>>
            TANK_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "tank",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityTankSC(
                                    SCContent0.TANK_BE.get(), pos, state
                            ),
                            SCContent3.allTankBlocks()
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntitySolidFuelGeneratorSC>>
            SOLID_FUEL_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "solid_fuel",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntitySolidFuelGeneratorSC(
                                    SCContent0.SOLID_FUEL_BE.get(), pos, state
                            ),
                            SOLID_FUEL_GENERATOR.get()
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityCrusherSC>>
            CRUSHER_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "crusher",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityCrusherSC(
                                    SCContent0.CRUSHER_BE.get(), pos, state
                            ),
                            CRUSHER.get()
                    ).build(null)
            );

    public static final DeferredHolder<
            MenuType<?>, MenuType<SolidFuelGeneratorMenu>>
            SOLID_FUEL_MENU = SCRegistries.MENUS.register(
                    "solid_fuel",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new SolidFuelGeneratorMenu(
                                    SCContent0.SOLID_FUEL_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    public static final DeferredHolder<MenuType<?>, MenuType<CrusherMenu>>
            CRUSHER_MENU = SCRegistries.MENUS.register(
                    "crusher",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new CrusherMenu(
                                    SCContent0.CRUSHER_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    public static final DeferredHolder<
            RecipeType<?>, RecipeType<CrusherRecipe>>
            CRUSHING_RECIPE_TYPE = SCRegistries.RECIPE_TYPES.register(
                    "crushing",
                    () -> CrusherRecipe.TYPE_INSTANCE
            );

    public static final DeferredHolder<
            RecipeSerializer<?>, CrusherRecipe.Serializer>
            CRUSHING_RECIPE_SERIALIZER = SCRegistries.RECIPE_SERIALIZERS.register(
                    "crushing",
                    () -> CrusherRecipe.SERIALIZER_INSTANCE
            );

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab>
            MAIN_TAB = SCRegistries.CREATIVE_TABS.register(
                    "main",
                    () -> CreativeModeTab.builder()
                            .title(Component.translatable("itemGroup.siliconage"))
                            .icon(() -> new ItemStack(CRUSHER.get()))
                            .displayItems((parameters, output) -> {
                                for (var entry : SCRegistries.ITEMS.getEntries()) {
                                    switch (entry.getId().getPath()) {
                                        case "item_filter_basic", "item_filter_advanced",
                                             "fluid_filter", "conduit_bundle" -> {}
                                        default -> output.accept(entry.get());
                                    }
                                }
                            })
                            .build()
            );

    private SCContent0() {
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
                () -> ItemConduitSC.create(block.get()),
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

    private static DeferredItem<ItemWrenchSC> registerWrench(WrenchTier tier) {
        return registerItem(
                tier.id(),
                () -> new ItemWrenchSC(
                        tier,
                        new Item.Properties().stacksTo(1)
                ),
                "tools.wrench"
        );
    }

    private static Map<UpgradeType, DeferredItem<ItemUpgradeSC>>
            registerUpgrades() {
        EnumMap<UpgradeType, DeferredItem<ItemUpgradeSC>> upgrades =
                new EnumMap<>(UpgradeType.class);

        for (UpgradeType type : UpgradeType.values()) {
            upgrades.put(
                    type,
                    registerItem(
                            type.id(),
                            () -> new ItemUpgradeSC(
                                    type,
                                    new Item.Properties().stacksTo(16)
                            ),
                            "machine.upgrades"
                    )
            );
        }

        return Collections.unmodifiableMap(upgrades);
    }

    public static DeferredItem<ItemUpgradeSC> upgrade(UpgradeType type) {
        return UPGRADES.get(Objects.requireNonNull(type, "type"));
    }

    /**
     * Вызвать из SCRegistries.register(IEventBus) до BLOCKS.register(modBus).
     * Загрузка класса заполняет отложенные реестры.
     */
    public static void init() {
    }
}
