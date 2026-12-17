package com.sc.init;

import com.sc.SiliconAgeMod;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.BladeType;
import com.sc.equipment.WeaponType;
import com.sc.registry.SCBookLinks;
import com.sc.registry.SCRegistries;
import com.sc.substrate.SettlementEconomyAndSquadsSC;
import com.sc.substrate.SettlementEconomyAndSquadsSC.ItemCombatLootSC;
import com.sc.substrate.SettlementEconomyAndSquadsSC.ItemTrophySC;
import com.sc.substrate.SettlementEconomyAndSquadsSC.TunerTradeMenu;
import com.sc.substrate.SubstrateEntitiesSC;
import com.sc.substrate.SubstrateMobEnumsSC.CombatLootKind;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
import com.sc.substrate.SubstrateMobEnumsSC.TrophyKind;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCContent10 {
    private SCContent10() {
    }

    private static final ArmorItem.Type[] ARMOR_SLOTS = {
            ArmorItem.Type.HELMET,
            ArmorItem.Type.CHESTPLATE,
            ArmorItem.Type.LEGGINGS,
            ArmorItem.Type.BOOTS
    };

    public static final Map<SubstrateMobKind, DeferredHolder<EntityType<?>, EntityType<Mob>>> ENTITIES =
            new EnumMap<>(SubstrateMobKind.class);

    public static final Map<SubstrateMobKind, DeferredItem<DeferredSpawnEggItem>> SPAWN_EGGS =
            new EnumMap<>(SubstrateMobKind.class);

    public static final Map<CombatLootKind, DeferredItem<ItemCombatLootSC>> COMBAT_LOOT =
            new EnumMap<>(CombatLootKind.class);

    public static final Map<TrophyKind, DeferredItem<ItemTrophySC>> TROPHIES =
            new EnumMap<>(TrophyKind.class);

    public static final DeferredItem<Item> SINGULAR_CRUMB = registerItem(
            "singular_crumb",
            () -> new Item(new Item.Properties().rarity(Rarity.RARE)),
            "substrate.loot"
    );

    public static final DeferredItem<Item> SINGULAR_CLOT = registerItem(
            "singular_clot",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC)),
            "substrate.loot"
    );

    static {
        for (SubstrateMobKind kind : SubstrateMobKind.values()) {
            int chunkTracking = Math.max(4, kind.trackingRange() / 16);
            int updateInterval = kind == SubstrateMobKind.CONTAINMENT_COIL ? 20 : 3;
            DeferredHolder<EntityType<?>, EntityType<Mob>> holder = SCRegistries.ENTITIES.register(
                    kind.id(),
                    () -> EntityType.Builder.<Mob>of(
                                    (type, level) -> SubstrateEntitiesSC.createEntity(kind, type, level),
                                    kind.category())
                            .sized(kind.width(), kind.height())
                            .clientTrackingRange(chunkTracking)
                            .updateInterval(updateInterval)
                            .build(SiliconAgeMod.MODID + ":" + kind.id())
            );
            ENTITIES.put(kind, holder);

            if (kind.hasSpawnEgg()) {
                SPAWN_EGGS.put(kind, registerItem(
                        kind.id() + "_spawn_egg",
                        () -> new DeferredSpawnEggItem(
                                holder::get,
                                kind.eggPrimary(),
                                kind.eggSecondary(),
                                new Item.Properties()
                        ),
                        "substrate.mobs"
                ));
            }
        }

        for (CombatLootKind kind : CombatLootKind.values()) {
            COMBAT_LOOT.put(kind, registerItem(
                    kind.itemId(),
                    () -> new ItemCombatLootSC(kind, new Item.Properties()),
                    "substrate.loot"
            ));
        }

        for (TrophyKind kind : TrophyKind.values()) {
            TROPHIES.put(kind, registerItem(
                    kind.itemId(),
                    () -> new ItemTrophySC(kind, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)),
                    "substrate.trophies"
            ));
        }
    }

    public static final DeferredHolder<MenuType<?>, MenuType<TunerTradeMenu>> TUNER_TRADE_MENU =
            SCRegistries.MENUS.register(
                    "tuner_trade",
                    () -> IMenuTypeExtension.create(TunerTradeMenu::fromNetwork)
            );

    public static EntityType<Mob> entityType(SubstrateMobKind kind) {
        return ENTITIES.get(kind).get();
    }

    public static DeferredItem<ItemCombatLootSC> combatLoot(CombatLootKind kind) {
        return COMBAT_LOOT.get(kind);
    }

    public static DeferredItem<ItemTrophySC> trophy(TrophyKind kind) {
        return TROPHIES.get(kind);
    }

    /**
     * Returns a fresh uncharged (0 EU, no gases/chips/modules) ItemStack of the real item corresponding to {@code kind}.
     */
    public static ItemStack realStackForTrophy(TrophyKind kind) {
        int ord = kind.ordinal();
        if (ord >= 0 && ord < 16) {
            ArmorSuit suit = ArmorSuit.values()[ord / 4];
            ArmorItem.Type slot = ARMOR_SLOTS[ord % 4];
            return new ItemStack(SCContent7.armor(suit, slot).get());
        }
        if (ord >= 16 && ord < 20) {
            BladeType blade = BladeType.values()[ord - 16];
            return new ItemStack(SCContent7.BLADES.get(blade).get());
        }
        if (ord >= 20 && ord < 23) {
            WeaponType weapon = WeaponType.values()[ord - 20];
            return new ItemStack(SCContent7.WEAPONS.get(weapon).get());
        }
        if (kind == TrophyKind.PE1) {
            return new ItemStack(SCContent7.EMP_GUN.get());
        }
        if (kind == TrophyKind.PE1M) {
            return new ItemStack(SCContent7.EMP_GUN_M.get());
        }
        return ItemStack.EMPTY;
    }

    private static <T extends Item> DeferredItem<T> registerItem(
            String id, Supplier<T> factory, String bookEntry) {
        DeferredItem<T> item = SCRegistries.ITEMS.register(id, factory);
        SCBookLinks.bind(item, bookEntry);
        return item;
    }

    public static void init() {
    }
}
