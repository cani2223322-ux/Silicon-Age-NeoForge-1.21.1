package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.item.ItemBatterySC.BatteryTier;
import com.sc.energy.CableType;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.datagen.SCRecipeHelpers.TransformerTier;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.BladeType;
import com.sc.equipment.DrillType;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.SawType;
import com.sc.equipment.WeaponType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.init.SCContent4;
import com.sc.init.SCContent5;
import com.sc.init.SCContent6;
import com.sc.init.SCContent7;
import com.sc.logistics.PipeType;
import com.sc.block.BlockTankSC.TankTier;
import com.sc.machine.MachineType;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.machine.DrillHeadKind;
import com.sc.machine.QuarryModuleKind;
import com.sc.machine.SCToolType;
import com.sc.machine.UpgradeType;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

/**
 * Shared concise recipe helpers matching legacy 1.7.10 ModRecipes* ergonomics
 * so canonical 1-to-1 crafting recipes remain compact, readable, and collision-free.
 */
public final class SCRecipeHelpers {

    public static final int PIPES_PER_CRAFT = 4;

    public enum TransformerTier {
        LV_MV(Tier.LV),
        MV_HV(Tier.MV),
        HV_EV(Tier.HV),
        EV_IV(Tier.EV),
        IV_QV(Tier.IV),
        QV_XV(Tier.QV),
        XV_SV(Tier.XV);

        public final Tier low;

        TransformerTier(Tier low) {
            this.low = low;
        }
    }

    private SCRecipeHelpers() {
    }

    public static TagKey<Item> cTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path));
    }

    public static TagKey<Item> ingot(Material m) {
        return switch (m) {
            case IRON -> cTag("ingots/iron");
            case GOLD -> cTag("ingots/gold");
            case COPPER -> cTag("ingots/copper");
            default -> cTag("ingots/" + m.stem());
        };
    }

    public static Item ingotItem(Material m) {
        return switch (m) {
            case IRON -> Items.IRON_INGOT;
            case GOLD -> Items.GOLD_INGOT;
            case COPPER -> Items.COPPER_INGOT;
            default -> SCContent1.materialItem(m, MaterialItemKind.INGOT).get();
        };
    }

    public static Item dust(Material m) {
        return SCContent1.materialItem(m, MaterialItemKind.DUST).get();
    }

    public static Item tinyDust(Material m) {
        return SCContent1.materialItem(m, MaterialItemKind.DUST_TINY).get();
    }

    public static Item crushed(Material m) {
        if (m == Material.COPPER) {
            return SCContent0.CRUSHED_ORE_COPPER.get();
        }
        return SCContent1.materialItem(m, MaterialItemKind.CRUSHED_ORE).get();
    }

    public static Item metalBlock(Material m) {
        return SCContent1.metalBlock(m).asItem();
    }

    public static Item si(SiliconMaterial m) {
        return SCContent1.siliconItem(m).get();
    }

    public static Item comp(SimpleComponentId id) {
        return SCContent1.component(id).get();
    }

    public static Item rubber() {
        return comp(SimpleComponentId.RUBBER);
    }

    public static Item cable(CableType type) {
        return switch (type) {
            case COPPER_INSULATED -> SCContent0.CABLE_COPPER_INSULATED.asItem();
            case TUNGSTEN -> SCContent0.CABLE_TUNGSTEN.asItem();
            default -> SCContent2.cable(type).asItem();
        };
    }

    public static Item pipe(PipeType type) {
        return SCContent3.PIPES.get(type).asItem();
    }

    public static Item machine(MachineType type) {
        return SCContent4.machineBlock(type).asItem();
    }

    public static Item gen(GeneratorType type) {
        return SCContent4.generatorBlock(type).asItem();
    }

    public static Item tool(SCToolType type) {
        return SCContent4.tool(type).get();
    }

    public static Item upgrade(UpgradeType type) {
        return SCContent0.upgrade(type).get();
    }

    public static Item storage(Tier tier) {
        return SCContent2.ENERGY_STORAGES.get(tier).asItem();
    }

    public static Item chargePad(Tier tier) {
        return SCContent2.CHARGE_PADS.get(tier).asItem();
    }

    public static Item transformer(Tier lowTier) {
        return SCContent2.TRANSFORMERS.get(lowTier).asItem();
    }

    public static Item transformer(TransformerTier tier) {
        return SCContent2.TRANSFORMERS.get(tier.low).asItem();
    }

    public static Item battery(BatteryTier tier) {
        return SCContent2.BATTERIES.get(tier).get();
    }

    public static Item tank(TankTier tier) {
        return SCContent3.tank(tier).asItem();
    }

    public static Item plant(PlantKind kind, PlantPartKind part) {
        return SCContent6.plantBlock(kind, part).asItem();
    }

    public static Item armor(ArmorSuit suit, ArmorItem.Type slot) {
        return SCContent7.armor(suit, slot).get();
    }

    public static Item chip(ArmorChipKind kind) {
        return SCContent7.chip(kind).get();
    }

    public static Item drill(DrillType type) {
        return SCContent7.drill(type).get();
    }

    public static Item saw(SawType type) {
        return SCContent7.saw(type).get();
    }

    public static Item blade(BladeType type) {
        return SCContent7.blade(type).get();
    }

    public static Item weapon(WeaponType type) {
        return SCContent7.weapon(type).get();
    }

    public static Item empModule(EmpModuleKind kind) {
        return SCContent7.empModule(kind).get();
    }

    public static Item quarryModule(QuarryModuleKind kind) {
        return SCContent5.quarryModule(kind).get();
    }

    public static Item drillHead(DrillHeadKind kind) {
        return SCContent5.drillHead(kind).get();
    }

    public static Criterion<InventoryChangeTrigger.TriggerInstance> hasAny(Object obj) {
        if (obj instanceof TagKey<?> tag) {
            @SuppressWarnings("unchecked")
            TagKey<Item> itemTag = (TagKey<Item>) tag;
            return InventoryChangeTrigger.TriggerInstance.hasItems(
                    ItemPredicate.Builder.item().of(itemTag).build()
            );
        }
        if (obj instanceof ItemLike itemLike) {
            return InventoryChangeTrigger.TriggerInstance.hasItems(itemLike);
        }
        return InventoryChangeTrigger.TriggerInstance.hasItems(Items.IRON_INGOT);
    }

    public static void shaped(
            RecipeOutput out,
            String id,
            ItemLike result,
            int count,
            String[] rows,
            Object... defs
    ) {
        ShapedRecipeBuilder b = ShapedRecipeBuilder.shaped(RecipeCategory.MISC, result, count);
        for (String row : rows) {
            b.pattern(row);
        }
        Object firstUnlock = null;
        for (int i = 0; i + 1 < defs.length; i += 2) {
            char key = (Character) defs[i];
            Object val = defs[i + 1];
            if (firstUnlock == null) {
                firstUnlock = val;
            }
            if (val instanceof TagKey<?> tag) {
                @SuppressWarnings("unchecked")
                TagKey<Item> itemTag = (TagKey<Item>) tag;
                b.define(key, itemTag);
            } else if (val instanceof ItemLike itemLike) {
                b.define(key, itemLike);
            } else if (val instanceof Ingredient ing) {
                b.define(key, ing);
            } else {
                throw new IllegalArgumentException("Unsupported shaped ingredient: " + val);
            }
        }
        b.unlockedBy("has_ingredient", hasAny(firstUnlock));
        b.save(out, SiliconAgeMod.id("legacy_" + id));
    }

    public static void shapeless(
            RecipeOutput out,
            String id,
            ItemLike result,
            int count,
            Object... inputs
    ) {
        ShapelessRecipeBuilder b = ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, result, count);
        Object firstUnlock = null;
        for (Object val : inputs) {
            if (firstUnlock == null) {
                firstUnlock = val;
            }
            if (val instanceof TagKey<?> tag) {
                @SuppressWarnings("unchecked")
                TagKey<Item> itemTag = (TagKey<Item>) tag;
                b.requires(itemTag);
            } else if (val instanceof ItemLike itemLike) {
                b.requires(itemLike);
            } else if (val instanceof Ingredient ing) {
                b.requires(ing);
            } else {
                throw new IllegalArgumentException("Unsupported shapeless ingredient: " + val);
            }
        }
        b.unlockedBy("has_ingredient", hasAny(firstUnlock));
        b.save(out, SiliconAgeMod.id("legacy_" + id));
    }

    public static void smelt(
            RecipeOutput out,
            String id,
            Object input,
            ItemLike result,
            float xp
    ) {
        Ingredient ing;
        if (input instanceof TagKey<?> tag) {
            @SuppressWarnings("unchecked")
            TagKey<Item> itemTag = (TagKey<Item>) tag;
            ing = Ingredient.of(itemTag);
        } else if (input instanceof ItemLike itemLike) {
            ing = Ingredient.of(itemLike);
        } else if (input instanceof Ingredient i) {
            ing = i;
        } else {
            throw new IllegalArgumentException("Unsupported smelting input: " + input);
        }
        SimpleCookingRecipeBuilder.smelting(ing, RecipeCategory.MISC, result, xp, 200)
                .unlockedBy("has_input", hasAny(input))
                .save(out, SiliconAgeMod.id("legacy_" + id));
    }
}
