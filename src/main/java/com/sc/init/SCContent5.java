package com.sc.init;

import com.sc.block.*;
import com.sc.block.BlockFarmSC.FarmKind;
import com.sc.block.BlockReactorPartSC.PartKind;
import com.sc.blockentity.MultiblockReactorsSC;
import com.sc.energy.Tier;
import com.sc.item.ItemReplicatorChipSC;
import com.sc.item.ItemSingularCellSC;
import com.sc.item.QuarryItemsSC;
import com.sc.item.RadiationItemsSC;
import com.sc.machine.DrillHeadKind;
import com.sc.machine.QuarryModuleKind;
import com.sc.menu.Phase5MenusSC.*;
import com.sc.radiation.RadiationSC;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// Контракты отсутствующих классов предполагаются. Сборка не проверялась.
public final class SCContent5 {
    private SCContent5() {}

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().strength(4.0F, 9.0F)
                .sound(SoundType.METAL).requiresCorrectToolForDrops();
    }

    private static BlockBehaviour.Properties machine() {
        return metal().lightLevel(s ->
                (s.hasProperty(BlockStateProperties.LIT) && s.getValue(BlockStateProperties.LIT))
                        || (s.hasProperty(BlockReplicatorSC.STATE) && s.getValue(BlockReplicatorSC.STATE) > 0)
                        ? 10 : 0);
    }

    private static <B extends Block> DeferredBlock<B> block(String id, Supplier<B> factory) {
        DeferredBlock<B> result = SCRegistries.BLOCKS.register(id, factory);
        SCBookLinks.bind(result, "machines." + id);
        DeferredItem<BlockItem> bi = SCRegistries.ITEMS.register(
                id, () -> new BlockItem(result.get(), new Item.Properties()));
        SCBookLinks.bind(bi, "machines." + id);
        return result;
    }

    private static <I extends Item> DeferredItem<I> item(String id, Supplier<I> factory) {
        DeferredItem<I> result = SCRegistries.ITEMS.register(id, factory);
        SCBookLinks.bind(result, "items." + id);
        return result;
    }

    @SafeVarargs
    private static <T extends BlockEntity> DeferredHolder<BlockEntityType<?>, BlockEntityType<T>>
    entity(String id, BlockEntityType.BlockEntitySupplier<T> factory,
           DeferredBlock<? extends Block>... blocks) {
        return SCRegistries.BLOCK_ENTITIES.register(id, () -> {
            Block[] valid = new Block[blocks.length];
            for (int i = 0; i < blocks.length; i++) valid[i] = blocks[i].get();
            return BlockEntityType.Builder.of(factory, valid).build(null);
        });
    }

    // Reactor parts
    public static final DeferredBlock<BlockReactorPartSC> TOKAMAK_COIL =
            block("tokamak_coil", () -> new BlockReactorPartSC(
                    metal().lightLevel(s -> s.getValue(BlockReactorPartSC.LIT) ? 13 : 0),
                    PartKind.TOKAMAK_COIL, null));
    public static final DeferredBlock<BlockReactorPartSC> GRAVITY_COIL =
            block("gravity_coil", () -> new BlockReactorPartSC(
                    metal().noOcclusion().lightLevel(s -> s.getValue(BlockReactorPartSC.LIT) ? 12 : 0),
                    PartKind.GRAVITY_COIL, null));
    public static final DeferredBlock<BlockReactorPartSC> CAPSULE_PORT =
            block("capsule_port", () -> new BlockReactorPartSC(
                    metal(), PartKind.CAPSULE_PORT, () -> SCContent5.CAPSULE_PORT_BE.get()));
    public static final DeferredBlock<BlockReactorPartSC> DATA_PORT =
            block("data_port", () -> new BlockReactorPartSC(
                    metal(), PartKind.DATA_PORT, () -> SCContent5.DATA_PORT_BE.get()));

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<BlockReactorPartSC.CapsulePortBlockEntity>> CAPSULE_PORT_BE =
            entity("capsule_port", (p, s) -> new BlockReactorPartSC.CapsulePortBlockEntity(
                    SCContent5.CAPSULE_PORT_BE.get(), p, s), CAPSULE_PORT);
    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<BlockReactorPartSC.DataPortBlockEntity>> DATA_PORT_BE =
            entity("data_port", (p, s) -> new BlockReactorPartSC.DataPortBlockEntity(
                    SCContent5.DATA_PORT_BE.get(), p, s), DATA_PORT);

    // Radiation
    private static DeferredItem<RadiationItemsSC.LeadArmorItem> armor(
            String id, ArmorItem.Type type) {
        return item(id, () -> new RadiationItemsSC.LeadArmorItem(type, new Item.Properties()));
    }

    public static final DeferredItem<RadiationItemsSC.LeadArmorItem>
            LEAD_HELMET = armor("lead_helmet", ArmorItem.Type.HELMET),
            LEAD_CHESTPLATE = armor("lead_chestplate", ArmorItem.Type.CHESTPLATE),
            LEAD_LEGGINGS = armor("lead_leggings", ArmorItem.Type.LEGGINGS),
            LEAD_BOOTS = armor("lead_boots", ArmorItem.Type.BOOTS);

    public static final DeferredItem<RadiationItemsSC.DosimeterItem> DOSIMETER =
            item("dosimeter", () -> new RadiationItemsSC.DosimeterItem(
                    new Item.Properties().stacksTo(1)));
    public static final DeferredItem<RadiationItemsSC.RadioprotectorItem> RADIOPROTECTOR =
            item("radioprotector", () -> new RadiationItemsSC.RadioprotectorItem(
                    new Item.Properties()));

    public static final DeferredBlock<BlockShowerSC> SHOWER =
            block("shower", () -> new BlockShowerSC(metal(), () -> SCContent5.SHOWER_BE.get()));
    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<BlockShowerSC.ShowerBlockEntity>> SHOWER_BE =
            entity("shower", (p, s) -> new BlockShowerSC.ShowerBlockEntity(
                    SCContent5.SHOWER_BE.get(), p, s), SHOWER);

    // Force field
    public static final DeferredBlock<BlockFieldGeneratorSC> FIELD_GENERATOR =
            block("field_generator_sc", () -> new BlockFieldGeneratorSC(
                    machine(), () -> SCContent5.FIELD_GENERATOR_BE.get(),
                    (sp, be) -> sp.openMenu(new SimpleMenuProvider(
                            (id, inv, p) -> new FieldGeneratorMenu(
                                    SCContent5.FIELD_GENERATOR_MENU.get(), id, inv, be),
                            be.getBlockState().getBlock().getName()), be.getBlockPos())));

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<BlockFieldGeneratorSC.FieldGeneratorBlockEntity>> FIELD_GENERATOR_BE =
            entity("field_generator_sc", (p, s) -> new BlockFieldGeneratorSC.FieldGeneratorBlockEntity(
                    SCContent5.FIELD_GENERATOR_BE.get(), p, s), FIELD_GENERATOR);
    public static final DeferredHolder<MenuType<?>, MenuType<FieldGeneratorMenu>> FIELD_GENERATOR_MENU =
            SCRegistries.MENUS.register("field_generator_sc", () -> IMenuTypeExtension.create(
                    (id, inv, buf) -> new FieldGeneratorMenu(
                            SCContent5.FIELD_GENERATOR_MENU.get(), id, inv, buf)));
    public static final DeferredItem<BlockFieldGeneratorSC.ItemFieldLinkModule> FIELD_LINK_MODULE =
            item("field_link_module", () -> new BlockFieldGeneratorSC.ItemFieldLinkModule(
                    new Item.Properties().stacksTo(1)));

    // Replicator
    public static final DeferredItem<ItemSingularCellSC> SINGULAR_MATTER_CELL =
            item("singular_matter_cell", () -> new ItemSingularCellSC(new Item.Properties()));
    public static final DeferredItem<ItemReplicatorChipSC> REPLICATOR_CHIP =
            item("replicator_chip", () -> new ItemReplicatorChipSC(new Item.Properties().stacksTo(1)));

    public static final DeferredBlock<BlockReplicatorSC> REPLICATOR =
            block("replicator", () -> new BlockReplicatorSC(
                    machine(), () -> SCContent5.REPLICATOR_BE.get(),
                    (sp, be) -> sp.openMenu(new SimpleMenuProvider(
                            (id, inv, p) -> new ReplicatorMenu(
                                    SCContent5.REPLICATOR_MENU.get(), id, inv, be),
                            be.getBlockState().getBlock().getName()), be.getBlockPos())));

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<BlockReplicatorSC.ReplicatorBlockEntity>> REPLICATOR_BE =
            entity("replicator", (p, s) -> new BlockReplicatorSC.ReplicatorBlockEntity(
                    SCContent5.REPLICATOR_BE.get(), p, s), REPLICATOR);
    public static final DeferredHolder<MenuType<?>, MenuType<ReplicatorMenu>> REPLICATOR_MENU =
            SCRegistries.MENUS.register("replicator", () -> IMenuTypeExtension.create(
                    (id, inv, buf) -> new ReplicatorMenu(
                            SCContent5.REPLICATOR_MENU.get(), id, inv, buf)));

    // Automated farms
    private static DeferredBlock<BlockFarmSC> farm(String name, FarmKind kind) {
        return block(name, () -> new BlockFarmSC(
                machine(), kind, () -> SCContent5.FARM_BE.get(),
                (sp, be) -> sp.openMenu(new SimpleMenuProvider(
                        (id, inv, p) -> new FarmMenu(SCContent5.FARM_MENU.get(), id, inv, be),
                        be.getBlockState().getBlock().getName()), be.getBlockPos())));
    }

    public static final DeferredBlock<BlockFarmSC>
            AUTOFARM = farm("autofarm", FarmKind.AUTOFARM),
            TREEFARM = farm("treefarm", FarmKind.TREEFARM),
            LIVESTOCK = farm("livestock", FarmKind.LIVESTOCK);

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<BlockFarmSC.FarmBlockEntity>> FARM_BE =
            entity("farm", (p, s) -> new BlockFarmSC.FarmBlockEntity(
                    SCContent5.FARM_BE.get(), p, s), AUTOFARM, TREEFARM, LIVESTOCK);
    public static final DeferredHolder<MenuType<?>, MenuType<FarmMenu>> FARM_MENU =
            SCRegistries.MENUS.register("farm", () -> IMenuTypeExtension.create(
                    (id, inv, buf) -> new FarmMenu(SCContent5.FARM_MENU.get(), id, inv, buf)));

    // Quarries
    private static DeferredBlock<BlockQuarrySC> quarry(String name, Tier tier) {
        return block(name, () -> new BlockQuarrySC(
                machine(), tier, () -> SCContent5.QUARRY_BE.get(),
                (sp, be) -> sp.openMenu(new SimpleMenuProvider(
                        (id, inv, p) -> new QuarryMenu(SCContent5.QUARRY_MENU.get(), id, inv, be),
                        be.getBlockState().getBlock().getName()), be.getBlockPos())));
    }

    public static final DeferredBlock<BlockQuarrySC>
            QUARRY_LV = quarry("quarry_lv", Tier.LV),
            QUARRY_MV = quarry("quarry_mv", Tier.MV),
            QUARRY_HV = quarry("quarry_hv", Tier.HV),
            QUARRY_EV = quarry("quarry_ev", Tier.EV),
            QUARRY_XV = quarry("quarry_xv", Tier.XV);

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<BlockQuarrySC.QuarryBlockEntity>> QUARRY_BE =
            entity("quarry", (p, s) -> new BlockQuarrySC.QuarryBlockEntity(
                    SCContent5.QUARRY_BE.get(), p, s),
                    QUARRY_LV, QUARRY_MV, QUARRY_HV, QUARRY_EV, QUARRY_XV);
    public static final DeferredHolder<MenuType<?>, MenuType<QuarryMenu>> QUARRY_MENU =
            SCRegistries.MENUS.register("quarry", () -> IMenuTypeExtension.create(
                    (id, inv, buf) -> new QuarryMenu(SCContent5.QUARRY_MENU.get(), id, inv, buf)));

    public static final Map<QuarryModuleKind, DeferredItem<QuarryItemsSC.ItemQuarryModuleSC>>
            QUARRY_MODULES;
    public static final Map<DrillHeadKind, DeferredItem<QuarryItemsSC.ItemDrillHeadSC>>
            DRILL_HEADS;

    static {
        var modules = new EnumMap<QuarryModuleKind, DeferredItem<QuarryItemsSC.ItemQuarryModuleSC>>(
                QuarryModuleKind.class);
        for (QuarryModuleKind kind : QuarryModuleKind.values())
            modules.put(kind, item(kind.id(), () -> new QuarryItemsSC.ItemQuarryModuleSC(
                    kind, new Item.Properties())));
        QUARRY_MODULES = Collections.unmodifiableMap(modules);

        var heads = new EnumMap<DrillHeadKind, DeferredItem<QuarryItemsSC.ItemDrillHeadSC>>(
                DrillHeadKind.class);
        for (DrillHeadKind kind : DrillHeadKind.values())
            heads.put(kind, item(kind.id(), () -> new QuarryItemsSC.ItemDrillHeadSC(
                    kind, new Item.Properties().stacksTo(1))));
        DRILL_HEADS = Collections.unmodifiableMap(heads);
    }

    public static DeferredItem<QuarryItemsSC.ItemQuarryModuleSC> quarryModule(QuarryModuleKind kind) {
        return QUARRY_MODULES.get(kind);
    }

    public static DeferredItem<QuarryItemsSC.ItemDrillHeadSC> drillHead(DrillHeadKind kind) {
        return DRILL_HEADS.get(kind);
    }

    public static final DeferredItem<QuarryItemsSC.ItemAreaCardSC> AREA_CARD =
            item("area_card", () -> new QuarryItemsSC.ItemAreaCardSC(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<QuarryItemsSC.ItemOreScannerSC> ORE_SCANNER =
            item("ore_scanner", () -> new QuarryItemsSC.ItemOreScannerSC(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<QuarryItemsSC.ItemOreLensSC> ORE_LENS =
            item("ore_lens", () -> new QuarryItemsSC.ItemOreLensSC(new Item.Properties().stacksTo(1)));

    private static boolean initialized;

    public static synchronized void init() {
        if (initialized) return;
        MultiblockReactorsSC.installHooks();
        MultiblockReactorsSC.radiationReporter = RadiationSC::report;
        RadiationSC.fieldShield = BlockFieldGeneratorSC.FieldGeneratorBlockEntity::shieldPlayerRadiation;
        initialized = true;
    }
}
