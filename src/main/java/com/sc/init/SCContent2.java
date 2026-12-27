package com.sc.init;

import com.sc.block.BlockCableSC;
import com.sc.block.BlockChargePadSC;
import com.sc.block.BlockEnergyBankControllerSC;
import com.sc.block.BlockEnergyBankPartSC;
import com.sc.block.BlockEnergyBankPortSC;
import com.sc.block.BlockEnergyConverterSC;
import com.sc.block.BlockEnergyStorageSC;
import com.sc.block.BlockTransformerSC;
import com.sc.block.BlockWirelessSC;
import com.sc.blockentity.BlockEntityChargePadSC;
import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.blockentity.BlockEntityEnergyBankPortSC;
import com.sc.blockentity.BlockEntityEnergyConverterSC;
import com.sc.blockentity.BlockEntityEnergyStorageSC;
import com.sc.blockentity.BlockEntityTransformerSC;
import com.sc.blockentity.BlockEntityWirelessSC;
import com.sc.blockentity.BlockEntityWirelessSC.WirelessKind;
import com.sc.energy.CableType;
import com.sc.energy.EnergyBankMathSC;
import com.sc.energy.Tier;
import com.sc.item.ItemBatterySC;
import com.sc.item.ItemBatterySC.BatteryTier;
import com.sc.item.ItemConverterModuleSC;
import com.sc.item.ItemEntangledCrystalSC;
import com.sc.item.ItemLinkCardSC;
import com.sc.menu.EnergyBankMenu;
import com.sc.menu.EnergyConverterMenu;
import com.sc.menu.EnergyStorageMenu;
import com.sc.menu.TransformerMenu;
import com.sc.menu.WirelessMenu;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import com.sc.item.ItemConduitSC;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCContent2 {

    // -------------------------------------------------------------------------
    // Remaining 7 cables (completing all 9 CableType blocks)
    // -------------------------------------------------------------------------

    public static final Map<CableType, DeferredBlock<BlockCableSC>> EXTRA_CABLES =
            registerExtraCables();

    // -------------------------------------------------------------------------
    // 8 Energy Storages & 8 Charge Pads (LV..SV)
    // -------------------------------------------------------------------------

    public static final Map<Tier, DeferredBlock<BlockEnergyStorageSC>>
            ENERGY_STORAGES = registerEnergyStorages();

    public static final Map<Tier, DeferredBlock<BlockChargePadSC>>
            CHARGE_PADS = registerChargePads();

    // -------------------------------------------------------------------------
    // 7 Transformers (LV-MV .. XV-SV)
    // -------------------------------------------------------------------------

    public static final Map<Tier, DeferredBlock<BlockTransformerSC>>
            TRANSFORMERS = registerTransformers();

    // -------------------------------------------------------------------------
    // Multiblock Energy Bank (up to 2,000,000,000,000 EU)
    // -------------------------------------------------------------------------

    public static final DeferredBlock<BlockEnergyBankPartSC> ENERGY_BANK_CASING =
            registerBlock(
                    "energy_bank_casing",
                    () -> new BlockEnergyBankPartSC(
                            EnergyBankMathSC.K_CASING,
                            false,
                            BlockBehaviour.Properties.of()
                                    .strength(4.0F, 10.0F)
                                    .sound(SoundType.METAL)
                                    .requiresCorrectToolForDrops()
                                    .pushReaction(PushReaction.BLOCK)
                    ),
                    "energy.bank"
            );

    public static final DeferredBlock<BlockEnergyBankPartSC> ENERGY_BANK_GLASS =
            registerBlock(
                    "energy_bank_glass",
                    () -> new BlockEnergyBankPartSC(
                            EnergyBankMathSC.K_GLASS,
                            true,
                            BlockBehaviour.Properties.of()
                                    .noOcclusion()
                                    .strength(3.0F, 8.0F)
                                    .sound(SoundType.GLASS)
                                    .requiresCorrectToolForDrops()
                                    .pushReaction(PushReaction.BLOCK)
                    ),
                    "energy.bank"
            );

    public static final DeferredBlock<BlockEnergyBankPartSC> ENERGY_BANK_CELL4 =
            registerBlock(
                    "energy_bank_cell4",
                    () -> new BlockEnergyBankPartSC(
                            EnergyBankMathSC.K_CELL_4,
                            false,
                            BlockBehaviour.Properties.of()
                                    .noOcclusion()
                                    .strength(4.0F, 10.0F)
                                    .sound(SoundType.METAL)
                                    .requiresCorrectToolForDrops()
                                    .pushReaction(PushReaction.BLOCK)
                    ),
                    "energy.bank"
            );

    public static final DeferredBlock<BlockEnergyBankPartSC> ENERGY_BANK_CELL16 =
            registerBlock(
                    "energy_bank_cell16",
                    () -> new BlockEnergyBankPartSC(
                            EnergyBankMathSC.K_CELL_16,
                            false,
                            BlockBehaviour.Properties.of()
                                    .noOcclusion()
                                    .strength(4.5F, 12.0F)
                                    .sound(SoundType.METAL)
                                    .requiresCorrectToolForDrops()
                                    .pushReaction(PushReaction.BLOCK)
                    ),
                    "energy.bank"
            );

    public static final Map<Tier, DeferredBlock<BlockEnergyBankPortSC>>
            ENERGY_BANK_PORTS = registerEnergyBankPorts();

    public static final DeferredBlock<BlockEnergyBankControllerSC>
            ENERGY_BANK_CONTROLLER = registerBlock(
                    "energy_bank_controller",
                    () -> new BlockEnergyBankControllerSC(
                            BlockBehaviour.Properties.of()
                                    .strength(4.5F, 12.0F)
                                    .sound(SoundType.METAL)
                                    .requiresCorrectToolForDrops()
                    ),
                    "energy.bank"
            );

    // -------------------------------------------------------------------------
    // Wireless Transmitters (8), Receivers (8), Quantum Translator & Items
    // -------------------------------------------------------------------------

    public static final Map<Tier, DeferredBlock<BlockWirelessSC>>
            WIRELESS_TX = registerWireless(WirelessKind.TRANSMITTER, "wireless_tx_");

    public static final Map<Tier, DeferredBlock<BlockWirelessSC>>
            WIRELESS_RX = registerWireless(WirelessKind.RECEIVER, "wireless_rx_");

    public static final DeferredBlock<BlockWirelessSC> QUANTUM_TRANSLATOR =
            registerBlock(
                    "quantum_translator",
                    () -> new BlockWirelessSC(
                            WirelessKind.QUANTUM,
                            Tier.XV,
                            () -> SCContent2.WIRELESS_BE.get(),
                            SCContent2::openWirelessMenu,
                            BlockBehaviour.Properties.of()
                                    .strength(4.5F, 12.0F)
                                    .sound(SoundType.METAL)
                                    .requiresCorrectToolForDrops()
                    ),
                    "energy.wireless"
            );

    public static final DeferredItem<ItemLinkCardSC> LINK_CARD =
            registerItem(
                    "link_card",
                    () -> new ItemLinkCardSC(new Item.Properties().stacksTo(1)),
                    "energy.wireless"
            );

    public static final DeferredItem<ItemEntangledCrystalSC> ENTANGLED_HALF =
            registerItem(
                    "entangled_half",
                    () -> new ItemEntangledCrystalSC(
                            true,
                            null,
                            new Item.Properties().stacksTo(1)
                    ),
                    "energy.wireless"
            );

    public static final DeferredItem<ItemEntangledCrystalSC> ENTANGLED_CRYSTAL =
            registerItem(
                    "entangled_crystal",
                    () -> new ItemEntangledCrystalSC(
                            false,
                            () -> SCContent2.ENTANGLED_HALF.get(),
                            new Item.Properties().stacksTo(16)
                    ),
                    "energy.wireless"
            );

    // -------------------------------------------------------------------------
    // Portable Batteries (7 tiers) & Bidirectional EU <-> FE Energy Converter
    // -------------------------------------------------------------------------

    public static final Map<BatteryTier, DeferredItem<ItemBatterySC>>
            BATTERIES = registerBatteries();

    public static final Map<ItemConverterModuleSC.Kind, DeferredItem<ItemConverterModuleSC>>
            CONVERTER_MODULES = registerConverterModules();

    public static final DeferredBlock<BlockEnergyConverterSC> ENERGY_CONVERTER =
            registerBlock(
                    "energy_converter",
                    () -> new BlockEnergyConverterSC(
                            BlockBehaviour.Properties.of()
                                    .strength(4.0F, 10.0F)
                                    .sound(SoundType.METAL)
                                    .requiresCorrectToolForDrops(),
                            () -> SCContent2.ENERGY_CONVERTER_BE.get(),
                            (sp, be) -> sp.openMenu(
                                    new SimpleMenuProvider(
                                            (id, inv, p) -> new EnergyConverterMenu(
                                                    SCContent2.ENERGY_CONVERTER_MENU.get(),
                                                    id, inv, be
                                            ),
                                            be.getBlockState().getBlock().getName()
                                    ),
                                    be.getBlockPos()
                            )
                    ),
                    "energy.converter"
            );

    // -------------------------------------------------------------------------
    // BlockEntityTypes
    // -------------------------------------------------------------------------

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityEnergyStorageSC>>
            ENERGY_STORAGE_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "energy_storage",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityEnergyStorageSC(
                                    SCContent2.ENERGY_STORAGE_BE.get(),
                                    pos,
                                    state,
                                    state.getBlock() instanceof BlockEnergyStorageSC b
                                            ? b.getTier()
                                            : Tier.LV
                            ),
                            ENERGY_STORAGES.values().stream()
                                    .map(DeferredBlock::get)
                                    .toArray(Block[]::new)
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityChargePadSC>>
            CHARGE_PAD_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "charge_pad",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityChargePadSC(
                                    SCContent2.CHARGE_PAD_BE.get(),
                                    pos,
                                    state,
                                    state.getBlock() instanceof BlockChargePadSC b
                                            ? b.getTier()
                                            : Tier.LV
                            ),
                            CHARGE_PADS.values().stream()
                                    .map(DeferredBlock::get)
                                    .toArray(Block[]::new)
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityTransformerSC>>
            TRANSFORMER_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "transformer",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityTransformerSC(
                                    SCContent2.TRANSFORMER_BE.get(),
                                    pos,
                                    state
                            ),
                            TRANSFORMERS.values().stream()
                                    .map(DeferredBlock::get)
                                    .toArray(Block[]::new)
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityEnergyBankPortSC>>
            ENERGY_BANK_PORT_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "energy_bank_port",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityEnergyBankPortSC(
                                    SCContent2.ENERGY_BANK_PORT_BE.get(),
                                    pos,
                                    state
                            ),
                            ENERGY_BANK_PORTS.values().stream()
                                    .map(DeferredBlock::get)
                                    .toArray(Block[]::new)
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityEnergyBankControllerSC>>
            ENERGY_BANK_CONTROLLER_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "energy_bank_controller",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityEnergyBankControllerSC(
                                    SCContent2.ENERGY_BANK_CONTROLLER_BE.get(),
                                    pos,
                                    state
                            ),
                            ENERGY_BANK_CONTROLLER.get()
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityWirelessSC>>
            WIRELESS_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "wireless",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> {
                                WirelessKind kind = state.getBlock() instanceof BlockWirelessSC b
                                        ? b.getKind()
                                        : WirelessKind.TRANSMITTER;
                                Tier tier = state.getBlock() instanceof BlockWirelessSC b
                                        ? b.getTier()
                                        : Tier.LV;
                                return new BlockEntityWirelessSC(
                                        SCContent2.WIRELESS_BE.get(),
                                        pos,
                                        state,
                                        kind,
                                        tier
                                );
                            },
                            allWirelessBlocks()
                    ).build(null)
            );

    public static final DeferredHolder<
            BlockEntityType<?>, BlockEntityType<BlockEntityEnergyConverterSC>>
            ENERGY_CONVERTER_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "energy_converter",
                    () -> BlockEntityType.Builder.of(
                            (pos, state) -> new BlockEntityEnergyConverterSC(
                                    SCContent2.ENERGY_CONVERTER_BE.get(),
                                    pos,
                                    state
                            ),
                            ENERGY_CONVERTER.get()
                    ).build(null)
            );

    // -------------------------------------------------------------------------
    // MenuTypes
    // -------------------------------------------------------------------------

    public static final DeferredHolder<MenuType<?>, MenuType<EnergyStorageMenu>>
            ENERGY_STORAGE_MENU = SCRegistries.MENUS.register(
                    "energy_storage",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new EnergyStorageMenu(
                                    SCContent2.ENERGY_STORAGE_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    public static final DeferredHolder<MenuType<?>, MenuType<EnergyBankMenu>>
            ENERGY_BANK_MENU = SCRegistries.MENUS.register(
                    "energy_bank",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new EnergyBankMenu(
                                    SCContent2.ENERGY_BANK_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    public static final DeferredHolder<MenuType<?>, MenuType<WirelessMenu>>
            WIRELESS_MENU = SCRegistries.MENUS.register(
                    "wireless",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new WirelessMenu(
                                    SCContent2.WIRELESS_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    public static final DeferredHolder<MenuType<?>, MenuType<EnergyConverterMenu>>
            ENERGY_CONVERTER_MENU = SCRegistries.MENUS.register(
                    "energy_converter",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new EnergyConverterMenu(
                                    SCContent2.ENERGY_CONVERTER_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    public static final DeferredHolder<MenuType<?>, MenuType<TransformerMenu>>
            TRANSFORMER_MENU = SCRegistries.MENUS.register(
                    "transformer",
                    () -> IMenuTypeExtension.create(
                            (id, inv, buf) -> new TransformerMenu(
                                    SCContent2.TRANSFORMER_MENU.get(),
                                    id, inv, buf
                            )
                    )
            );

    static {
        BlockTransformerSC.setMenuOpener((sp, tr) -> sp.openMenu(
                new SimpleMenuProvider(
                        (id, inv, p) -> new TransformerMenu(
                                TRANSFORMER_MENU.get(),
                                id, inv, tr
                        ),
                        tr.getBlockState().getBlock().getName()
                ),
                tr.getBlockPos()
        ));
        BlockEnergyBankControllerSC.setMenuOpener((sp, ctrl) -> sp.openMenu(
                new SimpleMenuProvider(
                        (id, inv, p) -> new EnergyBankMenu(
                                ENERGY_BANK_MENU.get(),
                                id, inv, ctrl
                        ),
                        ctrl.getBlockState().getBlock().getName()
                ),
                ctrl.getBlockPos()
        ));
    }

    private SCContent2() {
    }

    public static void init() {
    }

    public static DeferredBlock<BlockCableSC> cable(CableType type) {
        return switch (type) {
            case COPPER_INSULATED -> SCContent0.CABLE_COPPER_INSULATED;
            case TUNGSTEN -> SCContent0.CABLE_TUNGSTEN;
            default -> EXTRA_CABLES.get(type);
        };
    }

    public static Block[] allCableBlocks() {
        List<Block> list = new ArrayList<>(CableType.values().length);
        for (CableType type : CableType.values()) {
            list.add(cable(type).get());
        }
        return list.toArray(Block[]::new);
    }

    private static Block[] allWirelessBlocks() {
        List<Block> list = new ArrayList<>();
        WIRELESS_TX.values().forEach(b -> list.add(b.get()));
        WIRELESS_RX.values().forEach(b -> list.add(b.get()));
        list.add(QUANTUM_TRANSLATOR.get());
        return list.toArray(Block[]::new);
    }

    private static void openStorageMenu(
            net.minecraft.server.level.ServerPlayer sp,
            BlockEntityEnergyStorageSC be
    ) {
        sp.openMenu(
                new SimpleMenuProvider(
                        (id, inv, p) -> new EnergyStorageMenu(
                                ENERGY_STORAGE_MENU.get(),
                                id, inv, be
                        ),
                        be.getBlockState().getBlock().getName()
                ),
                be.getBlockPos()
        );
    }

    private static void openWirelessMenu(
            net.minecraft.server.level.ServerPlayer sp,
            BlockEntityWirelessSC be
    ) {
        sp.openMenu(
                new SimpleMenuProvider(
                        (id, inv, p) -> new WirelessMenu(
                                WIRELESS_MENU.get(),
                                id, inv, be
                        ),
                        be.getBlockState().getBlock().getName()
                ),
                be.getBlockPos()
        );
    }

    private static Map<CableType, DeferredBlock<BlockCableSC>> registerExtraCables() {
        EnumMap<CableType, DeferredBlock<BlockCableSC>> map = new EnumMap<>(CableType.class);
        for (CableType type : CableType.values()) {
            if (type == CableType.COPPER_INSULATED || type == CableType.TUNGSTEN) {
                continue;
            }
            map.put(
                    type,
                    registerBlock(
                            type.id,
                            () -> new BlockCableSC(
                                    type,
                                    () -> SCContent0.CABLE_BE.get(),
                                    BlockBehaviour.Properties.of()
                                            .noOcclusion()
                                            .strength(1.2F, 3.5F)
                            ),
                            "energy.cables"
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<Tier, DeferredBlock<BlockEnergyStorageSC>> registerEnergyStorages() {
        EnumMap<Tier, DeferredBlock<BlockEnergyStorageSC>> map = new EnumMap<>(Tier.class);
        for (Tier tier : Tier.values()) {
            String suffix = tier.name().toLowerCase(Locale.ROOT);
            map.put(
                    tier,
                    registerBlock(
                            "energy_storage_" + suffix,
                            () -> new BlockEnergyStorageSC(
                                    tier,
                                    () -> SCContent2.ENERGY_STORAGE_BE.get(),
                                    SCContent2::openStorageMenu,
                                    BlockBehaviour.Properties.of()
                                            .strength(3.5F, 8.0F)
                                            .sound(SoundType.METAL)
                                            .requiresCorrectToolForDrops()
                            ),
                            "energy.storage"
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<Tier, DeferredBlock<BlockChargePadSC>> registerChargePads() {
        EnumMap<Tier, DeferredBlock<BlockChargePadSC>> map = new EnumMap<>(Tier.class);
        for (Tier tier : Tier.values()) {
            String suffix = tier.name().toLowerCase(Locale.ROOT);
            map.put(
                    tier,
                    registerBlock(
                            "charge_pad_" + suffix,
                            () -> new BlockChargePadSC(
                                    tier,
                                    () -> SCContent2.CHARGE_PAD_BE.get(),
                                    SCContent2::openStorageMenu,
                                    BlockBehaviour.Properties.of()
                                            .strength(3.5F, 8.0F)
                                            .sound(SoundType.METAL)
                                            .requiresCorrectToolForDrops()
                                            .lightLevel(st -> st.getValue(BlockChargePadSC.ACTIVE) ? 10 : 0)
                            ),
                            "energy.charge_pad"
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<Tier, DeferredBlock<BlockTransformerSC>> registerTransformers() {
        EnumMap<Tier, DeferredBlock<BlockTransformerSC>> map = new EnumMap<>(Tier.class);
        Tier[] tiers = Tier.values();
        for (int i = 0; i < tiers.length - 1; i++) {
            Tier low = tiers[i];
            String suffix = low.name().toLowerCase(Locale.ROOT);
            map.put(
                    low,
                    registerBlock(
                            "transformer_" + suffix,
                            () -> new BlockTransformerSC(
                                    low,
                                    () -> SCContent2.TRANSFORMER_BE.get(),
                                    BlockBehaviour.Properties.of()
                                            .strength(3.5F, 8.0F)
                                            .sound(SoundType.METAL)
                                            .requiresCorrectToolForDrops()
                            ),
                            "energy.transformer"
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<Tier, DeferredBlock<BlockEnergyBankPortSC>> registerEnergyBankPorts() {
        EnumMap<Tier, DeferredBlock<BlockEnergyBankPortSC>> map = new EnumMap<>(Tier.class);
        for (Tier tier : Tier.values()) {
            String suffix = tier.name().toLowerCase(Locale.ROOT);
            map.put(
                    tier,
                    registerBlock(
                            "energy_bank_port_" + suffix,
                            () -> new BlockEnergyBankPortSC(
                                    tier,
                                    () -> SCContent2.ENERGY_BANK_PORT_BE.get(),
                                    BlockBehaviour.Properties.of()
                                            .strength(4.0F, 10.0F)
                                            .sound(SoundType.METAL)
                                            .requiresCorrectToolForDrops()
                            ),
                            "energy.bank"
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<Tier, DeferredBlock<BlockWirelessSC>> registerWireless(
            WirelessKind kind,
            String prefix
    ) {
        EnumMap<Tier, DeferredBlock<BlockWirelessSC>> map = new EnumMap<>(Tier.class);
        for (Tier tier : Tier.values()) {
            String suffix = tier.name().toLowerCase(Locale.ROOT);
            map.put(
                    tier,
                    registerBlock(
                            prefix + suffix,
                            () -> new BlockWirelessSC(
                                    kind,
                                    tier,
                                    () -> SCContent2.WIRELESS_BE.get(),
                                    SCContent2::openWirelessMenu,
                                    BlockBehaviour.Properties.of()
                                            .strength(3.5F, 8.0F)
                                            .sound(SoundType.METAL)
                                            .requiresCorrectToolForDrops()
                            ),
                            "energy.wireless"
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<BatteryTier, DeferredItem<ItemBatterySC>> registerBatteries() {
        EnumMap<BatteryTier, DeferredItem<ItemBatterySC>> map = new EnumMap<>(BatteryTier.class);
        for (BatteryTier bt : BatteryTier.values()) {
            map.put(
                    bt,
                    registerItem(
                            bt.id(),
                            () -> new ItemBatterySC(
                                    bt,
                                    new Item.Properties().stacksTo(1)
                            ),
                            "energy.battery"
                    )
            );
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<ItemConverterModuleSC.Kind, DeferredItem<ItemConverterModuleSC>>
            registerConverterModules() {
        EnumMap<ItemConverterModuleSC.Kind, DeferredItem<ItemConverterModuleSC>> map =
                new EnumMap<>(ItemConverterModuleSC.Kind.class);
        for (ItemConverterModuleSC.Kind kind : ItemConverterModuleSC.Kind.values()) {
            map.put(
                    kind,
                    registerItem(
                            kind.id(),
                            () -> new ItemConverterModuleSC(
                                    kind,
                                    new Item.Properties().stacksTo(16)
                            ),
                            "energy.converter"
                    )
            );
        }
        return Collections.unmodifiableMap(map);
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
}
