package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.equipment.ArmorSuit;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent7;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.tags.IntrinsicHolderTagsProvider.IntrinsicTagAppender;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;

public final class SCPhase12DataGen {
    private SCPhase12DataGen() {}

    public static final TagKey<Item> AD_ASTRA_SPACE_SUITS =
            itemTag("ad_astra", "space_suit_items");
    public static final TagKey<Item> AD_ASTRA_FREEZE_RESISTANT =
            itemTag("ad_astra", "freeze_resistant_armor");
    public static final TagKey<Item> AD_ASTRA_HEAT_RESISTANT =
            itemTag("ad_astra", "heat_resistant_armor");
    public static final TagKey<Item> AD_ASTRA_JET_SUITS =
            itemTag("ad_astra", "jet_suit_items");

    public static final TagKey<Item> C_SILICON =
            itemTag("c", "silicon");
    public static final TagKey<Item> C_CIRCUITS_BASIC =
            itemTag("c", "circuits/basic");
    public static final TagKey<Item> C_CIRCUITS_ADVANCED =
            itemTag("c", "circuits/advanced");
    public static final TagKey<Item> C_CIRCUITS_ELITE =
            itemTag("c", "circuits/elite");
    public static final TagKey<Item> C_CIRCUITS_ULTIMATE =
            itemTag("c", "circuits/ultimate");
    public static final TagKey<Item> C_RUBBER =
            itemTag("c", "rubber");

    public static final TagKey<Item> CURIOS_CHARM =
            itemTag("curios", "charm");

    private static final List<ArmorItem.Type> ARMOR_SLOTS = List.of(
            ArmorItem.Type.HELMET,
            ArmorItem.Type.CHESTPLATE,
            ArmorItem.Type.LEGGINGS,
            ArmorItem.Type.BOOTS
    );

    private static TagKey<Item> itemTag(String namespace, String path) {
        return TagKey.create(Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    private static void addArmorSet(
            IntrinsicTagAppender<Item> target, ArmorSuit suit) {
        for (ArmorItem.Type slot : ARMOR_SLOTS) {
            target.add(SCContent7.armor(suit, slot).get());
        }
    }

    public static void addItemTags(
            Function<TagKey<Item>, IntrinsicTagAppender<Item>> tag) {
        var space = tag.apply(AD_ASTRA_SPACE_SUITS);
        var freeze = tag.apply(AD_ASTRA_FREEZE_RESISTANT);
        var heat = tag.apply(AD_ASTRA_HEAT_RESISTANT);
        var jet = tag.apply(AD_ASTRA_JET_SUITS);

        for (ArmorSuit suit : List.of(
                ArmorSuit.QUANTUM, ArmorSuit.EXO, ArmorSuit.SINGULAR)) {
            addArmorSet(space, suit);
            addArmorSet(freeze, suit);
        }

        for (ArmorSuit suit : List.of(ArmorSuit.EXO, ArmorSuit.SINGULAR)) {
            addArmorSet(heat, suit);
            jet.add(SCContent7.armor(suit, ArmorItem.Type.CHESTPLATE).get());
        }

        tag.apply(C_SILICON).add(
                SCContent1.siliconItem(SiliconMaterial.METALLURGICAL_SI).get(),
                SCContent1.siliconItem(SiliconMaterial.ELECTRONIC_GRADE_SI).get(),
                SCContent1.siliconItem(SiliconMaterial.SI_INGOT).get(),
                SCContent1.siliconItem(SiliconMaterial.SI_WAFER).get()
        );

        tag.apply(C_CIRCUITS_BASIC).add(
                SCContent1.siliconItem(SiliconMaterial.TRANSISTOR).get(),
                SCContent1.siliconItem(SiliconMaterial.MEMORY_CHIP).get()
        );

        tag.apply(C_CIRCUITS_ADVANCED).add(
                SCContent1.siliconItem(SiliconMaterial.CONTROLLER).get()
        );

        tag.apply(C_CIRCUITS_ELITE).add(
                SCContent1.siliconItem(SiliconMaterial.PROCESSOR).get()
        );

        tag.apply(C_CIRCUITS_ULTIMATE).add(
                SCContent1.siliconItem(SiliconMaterial.EXO_PROCESSOR).get(),
                SCContent1.siliconItem(SiliconMaterial.SINGULAR_MATRIX).get()
        );

        tag.apply(C_RUBBER).add(
                SCContent1.component(SimpleComponentId.RUBBER).get()
        );

        var charm = tag.apply(CURIOS_CHARM);
        SCContent2.BATTERIES.values().stream()
                .map(DeferredItem::get)
                .forEach(charm::add);

        BuiltInRegistries.ITEM.getOptional(SiliconAgeMod.id("dosimeter"))
                .ifPresent(charm::add);
    }
}
