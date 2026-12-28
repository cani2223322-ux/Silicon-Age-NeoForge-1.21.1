package com.sc.init;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.BlockArmorStationSC;
import com.sc.block.ArmorStationsAndBlocksSC.BlockGravStabiliserSC;
import com.sc.block.ArmorStationsAndBlocksSC.BlockLightSC;
import com.sc.block.ArmorStationsAndBlocksSC.BlockSingularStationSC;
import com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.BladeType;
import com.sc.equipment.BowType;
import com.sc.equipment.DrillType;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.SawType;
import com.sc.equipment.ShieldType;
import com.sc.equipment.ToolChipKind;
import com.sc.equipment.WeaponType;
import com.sc.item.EnergyBowSC.EnergyArrowEntitySC;
import com.sc.item.EnergyBowSC.ItemEnergyBowSC;
import com.sc.item.EnergyShieldSC.ItemEnergyShieldSC;
import com.sc.item.ToolModulesSC.ItemToolChipSC;
import com.sc.item.EmpEquipmentSC.ItemEmpGunSC;
import com.sc.item.EmpEquipmentSC.ItemEmpModuleSC;
import com.sc.item.EnergyArmorAndPasteSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemArmorChipSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemArmorCoreSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemNanitePasteSC;
import com.sc.item.EnergyArmorAndPasteSC.PasteRepairRecipe;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import com.sc.item.GreatswordCombatSC.ItemGreatswordSC;
import com.sc.item.PoweredCombatToolsSC.ItemWeaponSC;
import com.sc.item.PoweredMiningToolsSC.ItemDrillSC;
import com.sc.item.PoweredMiningToolsSC.ItemSawSC;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.menu.Phase7MenusSC.ArmorStationMenu;
import com.sc.menu.Phase7MenusSC.SingularStationMenu;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCContent7 {
    private SCContent7() {}

    private static final ArmorItem.Type[] ARMOR_SLOTS = {
            ArmorItem.Type.HELMET,
            ArmorItem.Type.CHESTPLATE,
            ArmorItem.Type.LEGGINGS,
            ArmorItem.Type.BOOTS
    };

    private static final String[] ARMOR_SLOT_NAMES = {
            "helmet", "chestplate", "leggings", "boots"
    };

    public static final Map<ArmorSuit, DeferredHolder<ArmorMaterial, ArmorMaterial>>
            ARMOR_MATERIALS = new EnumMap<>(ArmorSuit.class);

    public static final Map<ArmorSuit, Map<ArmorItem.Type, DeferredItem<ItemEnergyArmorSC>>>
            ARMOR_PIECES = new EnumMap<>(ArmorSuit.class);

    public static final Map<ArmorChipKind, DeferredItem<ItemArmorChipSC>>
            ARMOR_CHIPS = new EnumMap<>(ArmorChipKind.class);

    public static final Map<ArmorCoreKind, DeferredItem<ItemArmorCoreSC>>
            ARMOR_CORES = new EnumMap<>(ArmorCoreKind.class);

    public static final Map<DrillType, DeferredItem<ItemDrillSC>>
            DRILLS = new EnumMap<>(DrillType.class);

    public static final Map<SawType, DeferredItem<ItemSawSC>>
            SAWS = new EnumMap<>(SawType.class);

    public static final Map<BladeType, DeferredItem<ItemBladeSC>>
            BLADES = new EnumMap<>(BladeType.class);

    public static final Map<BladeType, DeferredItem<ItemGreatswordSC>>
            GREATSWORDS = new EnumMap<>(BladeType.class);

    public static final Map<ShieldType, DeferredItem<ItemEnergyShieldSC>>
            SHIELDS = new EnumMap<>(ShieldType.class);

    public static final Map<BowType, DeferredItem<ItemEnergyBowSC>>
            BOWS = new EnumMap<>(BowType.class);

    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<EnergyArrowEntitySC>> ENERGY_ARROW =
            SCRegistries.ENTITIES.register(
                    "energy_arrow",
                    () -> net.minecraft.world.entity.EntityType.Builder
                            .<EnergyArrowEntitySC>of(EnergyArrowEntitySC::new,
                                    net.minecraft.world.entity.MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .clientTrackingRange(6)
                            .updateInterval(10)
                            .build("energy_arrow")
            );

    public static final Map<WeaponType, DeferredItem<ItemWeaponSC>>
            WEAPONS = new EnumMap<>(WeaponType.class);

    public static final Map<EmpModuleKind, DeferredItem<ItemEmpModuleSC>>
            EMP_MODULES = new EnumMap<>(EmpModuleKind.class);

    public static final Map<ToolChipKind, DeferredItem<ItemToolChipSC>>
            TOOL_CHIPS = new EnumMap<>(ToolChipKind.class);

    static {
        for (ArmorSuit suit : ArmorSuit.values()) {
            int[] def = suit.defenseBySlot();
            String layerName = suit == ArmorSuit.SINGULAR ? "singular_a" : suit.slug();
            float toughness = switch (suit) {
                case NANO -> 1.5F;
                case QUANTUM -> 2.5F;
                case EXO -> 3.5F;
                case SINGULAR -> 5.0F;
            };
            float knockbackRes = switch (suit) {
                case NANO -> 0.0F;
                case QUANTUM -> 0.1F;
                case EXO -> 0.2F;
                case SINGULAR -> 0.3F;
            };
            var mat = SCRegistries.ARMOR_MATERIALS.register(suit.slug(), () -> new ArmorMaterial(
                    Map.of(
                            ArmorItem.Type.HELMET, def[0],
                            ArmorItem.Type.CHESTPLATE, def[1],
                            ArmorItem.Type.LEGGINGS, def[2],
                            ArmorItem.Type.BOOTS, def[3]
                    ),
                    suit.enchantability(),
                    SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.of(SCContent1.materialItem(Material.TITANIUM, MaterialItemKind.INGOT).get()),
                    List.of(new ArmorMaterial.Layer(SiliconAgeMod.id(layerName))),
                    toughness,
                    knockbackRes
            ));
            ARMOR_MATERIALS.put(suit, mat);

            Map<ArmorItem.Type, DeferredItem<ItemEnergyArmorSC>> slotMap = new EnumMap<>(ArmorItem.Type.class);
            ARMOR_PIECES.put(suit, slotMap);
            for (int i = 0; i < ARMOR_SLOTS.length; i++) {
                ArmorItem.Type slot = ARMOR_SLOTS[i];
                String slotName = ARMOR_SLOT_NAMES[i];
                String itemId = suit.itemId(slotName);
                DeferredItem<ItemEnergyArmorSC> holder = registerItem(
                        itemId,
                        () -> new ItemEnergyArmorSC(suit, mat, slot, new Item.Properties()),
                        "equipment.armor." + suit.slug()
                );
                slotMap.put(slot, holder);
            }
        }

        for (ArmorChipKind chip : ArmorChipKind.values()) {
            ARMOR_CHIPS.put(chip, registerItem(
                    chip.id(),
                    () -> new ItemArmorChipSC(chip, new Item.Properties()),
                    "equipment.armor_chips"
            ));
        }

        for (ArmorCoreKind core : ArmorCoreKind.values()) {
            ARMOR_CORES.put(core, registerItem(
                    core.id(),
                    () -> new ItemArmorCoreSC(core, new Item.Properties()),
                    "equipment.armor_chips"
            ));
        }

        for (DrillType drill : DrillType.values()) {
            DRILLS.put(drill, registerItem(
                    drill.id(),
                    () -> new ItemDrillSC(drill, new Item.Properties()),
                    "equipment.drills"
            ));
        }

        for (SawType saw : SawType.values()) {
            SAWS.put(saw, registerItem(
                    saw.id(),
                    () -> new ItemSawSC(saw, new Item.Properties()),
                    "equipment.saws"
            ));
        }

        for (BladeType blade : BladeType.values()) {
            BLADES.put(blade, registerItem(
                    blade.id(),
                    () -> new ItemBladeSC(blade, new Item.Properties()),
                    "equipment.blades"
            ));
        }

        for (BladeType blade : BladeType.values()) {
            GREATSWORDS.put(blade, registerItem(
                    "greatsword_" + blade.suit().slug(),
                    () -> new ItemGreatswordSC(blade, new Item.Properties()),
                    "equipment.blades"
            ));
        }

        for (ShieldType shield : ShieldType.values()) {
            SHIELDS.put(shield, registerItem(
                    shield.id(),
                    () -> new ItemEnergyShieldSC(shield, new Item.Properties()),
                    "equipment.blades"
            ));
        }

        for (BowType bow : BowType.values()) {
            BOWS.put(bow, registerItem(
                    bow.id(),
                    () -> new ItemEnergyBowSC(bow, new Item.Properties()),
                    "equipment.weapons"
            ));
        }

        for (WeaponType weapon : WeaponType.values()) {
            WEAPONS.put(weapon, registerItem(
                    weapon.id(),
                    () -> new ItemWeaponSC(weapon, new Item.Properties()),
                    "equipment.weapons"
            ));
        }

        for (EmpModuleKind mod : EmpModuleKind.values()) {
            EMP_MODULES.put(mod, registerItem(
                    mod.id(),
                    () -> new ItemEmpModuleSC(mod, new Item.Properties()),
                    "equipment.emp"
            ));
        }

        for (ToolChipKind tc : ToolChipKind.values()) {
            TOOL_CHIPS.put(tc, registerItem(
                    tc.id(),
                    () -> new ItemToolChipSC(tc, new Item.Properties()),
                    "equipment.armor_chips"
            ));
        }
    }

    public static final DeferredItem<ItemEmpGunSC> EMP_GUN = registerItem(
            "emp_gun",
            () -> new ItemEmpGunSC(false, new Item.Properties()),
            "equipment.emp"
    );

    public static final DeferredItem<ItemEmpGunSC> EMP_GUN_M = registerItem(
            "emp_gun_m",
            () -> new ItemEmpGunSC(true, new Item.Properties()),
            "equipment.emp"
    );

    public static final DeferredItem<ItemNanitePasteSC> NANITE_PASTE = registerItem(
            "nanite_paste",
            () -> new ItemNanitePasteSC(new Item.Properties()),
            "equipment.nanite_paste"
    );

    public static final DeferredBlock<BlockArmorStationSC> ARMOR_STATION = registerBlock(
            "armor_station",
            () -> new BlockArmorStationSC(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(3.5F, 10.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .lightLevel(s -> s.getValue(BlockArmorStationSC.ACTIVE) ? 7 : 0)),
            "equipment.armor_station"
    );

    public static final DeferredBlock<BlockSingularStationSC> SINGULAR_STATION = registerBlock(
            "singular_station",
            () -> new BlockSingularStationSC(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(5.0F, 20.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .lightLevel(s -> s.getValue(BlockSingularStationSC.ACTIVE) ? 11 : 2)),
            "equipment.singular_station"
    );

    public static final DeferredBlock<BlockGravStabiliserSC> GRAV_STABILISER = registerBlock(
            "grav_stabiliser",
            () -> new BlockGravStabiliserSC(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(4.0F, 15.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .requiresCorrectToolForDrops()
                    .lightLevel(s -> 5)),
            "equipment.singular_station"
    );

    public static final DeferredBlock<BlockLightSC> LIGHT_SC = SCRegistries.BLOCKS.register(
            "light_sc",
            () -> new BlockLightSC(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .replaceable()
                    .noCollission()
                    .noLootTable()
                    .strength(-1.0F, 3600000.0F)
                    .pushReaction(PushReaction.DESTROY)
                    .lightLevel(s -> 13))
    );

    static {
        SCBookLinks.markTechnical(LIGHT_SC.getId());
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ArmorStationBlockEntity>>
            ARMOR_STATION_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "armor_station",
                    () -> BlockEntityType.Builder.of(
                            ArmorStationBlockEntity::new,
                            ARMOR_STATION.get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SingularStationBlockEntity>>
            SINGULAR_STATION_BE = SCRegistries.BLOCK_ENTITIES.register(
                    "singular_station",
                    () -> BlockEntityType.Builder.of(
                            SingularStationBlockEntity::new,
                            SINGULAR_STATION.get()
                    ).build(null)
            );

    public static final DeferredHolder<MenuType<?>, MenuType<ArmorStationMenu>>
            ARMOR_STATION_MENU = SCRegistries.MENUS.register(
                    "armor_station",
                    () -> IMenuTypeExtension.create(ArmorStationMenu::new)
            );

    public static final DeferredHolder<MenuType<?>, MenuType<SingularStationMenu>>
            SINGULAR_STATION_MENU = SCRegistries.MENUS.register(
                    "singular_station",
                    () -> IMenuTypeExtension.create(SingularStationMenu::new)
            );

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<PasteRepairRecipe>>
            PASTE_REPAIR_SERIALIZER = SCRegistries.RECIPE_SERIALIZERS.register(
                    "paste_repair",
                    () -> PasteRepairRecipe.SERIALIZER
            );

    public static DeferredItem<ItemEnergyArmorSC> armor(ArmorSuit suit, ArmorItem.Type slot) {
        return ARMOR_PIECES.get(suit).get(slot);
    }

    public static DeferredItem<ItemArmorChipSC> chip(ArmorChipKind kind) {
        return ARMOR_CHIPS.get(kind);
    }

    public static DeferredItem<ItemArmorCoreSC> core(ArmorCoreKind kind) {
        return ARMOR_CORES.get(kind);
    }

    public static DeferredItem<ItemDrillSC> drill(DrillType type) {
        return DRILLS.get(type);
    }

    public static DeferredItem<ItemSawSC> saw(SawType type) {
        return SAWS.get(type);
    }

    public static DeferredItem<ItemBladeSC> blade(BladeType type) {
        return BLADES.get(type);
    }

    public static DeferredItem<ItemGreatswordSC> greatsword(BladeType type) {
        return GREATSWORDS.get(type);
    }

    public static DeferredItem<ItemEnergyShieldSC> shield(ShieldType type) {
        return SHIELDS.get(type);
    }

    public static DeferredItem<ItemEnergyBowSC> bow(BowType type) {
        return BOWS.get(type);
    }

    public static DeferredItem<ItemWeaponSC> weapon(WeaponType type) {
        return WEAPONS.get(type);
    }

    public static DeferredItem<ItemEmpModuleSC> empModule(EmpModuleKind kind) {
        return EMP_MODULES.get(kind);
    }

    public static DeferredItem<ItemToolChipSC> toolChip(ToolChipKind kind) {
        return TOOL_CHIPS.get(kind);
    }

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

    public static synchronized void init() {
        EnergyArmorAndPasteSC.installRadiationHook();
    }
}
