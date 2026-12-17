package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.init.SCContent11;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.critereon.ImpossibleTrigger;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.common.data.AdvancementProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public final class SCPhase11DataGen {
    private SCPhase11DataGen() {}

    public static void registerItemModels(ItemModelProvider p) {
        p.withExistingParent("manual", p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("item/sc_manual"));
    }

    public static void addRecipes(RecipeOutput out) {
        ShapelessRecipeBuilder.shapeless(
                        RecipeCategory.MISC, SCContent11.MANUAL.get(), 1)
                .requires(Items.BOOK)
                .requires(Items.COPPER_INGOT)
                .unlockedBy("has_book",
                        InventoryChangeTrigger.TriggerInstance.hasItems(Items.BOOK))
                .save(out, SiliconAgeMod.id("phase11/manual"));
    }

    public static AdvancementProvider createAdvancementProvider(
            PackOutput output,
            CompletableFuture<HolderLookup.Provider> lookup,
            ExistingFileHelper existingFileHelper) {
        return new AdvancementProvider(
                output, lookup, existingFileHelper, List.of(new SCAdvancements()));
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(SiliconAgeMod.id(id))
                .or(() -> BuiltInRegistries.ITEM.getOptional(
                        SiliconAgeMod.id(id.replace("silicon_material_", ""))))
                .orElseGet(() -> SCContent11.MANUAL.get());
    }

    private static final class SCAdvancements
            implements AdvancementProvider.AdvancementGenerator {

        @Override
        public void generate(HolderLookup.Provider registries,
                             Consumer<AdvancementHolder> consumer,
                             ExistingFileHelper existingFileHelper) {
            var start = add(consumer, null,
                    "start", "start", "manual");

            var pureSi = add(consumer, start,
                    "pure_si", "pureSi", "silicon_material_electronic_grade_si");
            var crystal = add(consumer, pureSi,
                    "crystal", "crystal", "silicon_material_si_ingot");
            var wafer = add(consumer, crystal,
                    "wafer", "wafer", "silicon_material_si_wafer");
            var transistor = add(consumer, wafer,
                    "transistor", "transistor", "silicon_material_transistor");
            var controller = add(consumer, transistor,
                    "controller", "controller", "silicon_material_controller");
            var processor = add(consumer, controller,
                    "processor", "processor", "silicon_material_processor");
            var exoProcessor = add(consumer, processor,
                    "exo_processor", "exoProcessor", "silicon_material_exo_processor");
            add(consumer, exoProcessor,
                    "singular_matrix", "singularMatrix", "silicon_material_singular_matrix");

            var spark = add(consumer, start,
                    "spark", "spark", "solid_fuel");
            var tierMV = add(consumer, spark,
                    "tier_mv", "tierMV", "energy_storage_mv");
            var tierHV = add(consumer, tierMV,
                    "tier_hv", "tierHV", "energy_storage_hv");
            var tierEV = add(consumer, tierHV,
                    "tier_ev", "tierEV", "energy_storage_ev");
            var tierIV = add(consumer, tierEV,
                    "tier_iv", "tierIV", "energy_storage_iv");
            var tierQV = add(consumer, tierIV,
                    "tier_qv", "tierQV", "energy_storage_qv");
            var tierXV = add(consumer, tierQV,
                    "tier_xv", "tierXV", "energy_storage_xv");
            var tierSV = add(consumer, tierXV,
                    "tier_sv", "tierSV", "energy_storage_sv");
            add(consumer, tierSV,
                    "bridge", "bridge", "bridge_controller");

            var fusion = add(consumer, tierEV,
                    "fusion", "fusion", "generator_fusion_reactor");
            var tokamak = add(consumer, fusion,
                    "tokamak", "tokamak", "generator_tokamak");
            var tokamakXV = add(consumer, tokamak,
                    "tokamak_xv", "tokamakXV", "generator_tokamak_xv");
            add(consumer, tokamakXV,
                    "singular_reactor", "singularReactor", "generator_singular_reactor");

            var dosimeter = add(consumer, spark,
                    "dosimeter", "dosimeter", "dosimeter");
            add(consumer, dosimeter,
                    "lead_suit", "leadSuit", "lead_chestplate");

            var ironHead = add(consumer, start,
                    "iron_head", "ironHead", "drill_head_iron");
            var quarryLV = add(consumer, ironHead,
                    "quarry_lv", "quarryLV", "quarry_lv");
            add(consumer, quarryLV,
                    "quarry", "quarry", "quarry_hv");

            add(consumer, controller,
                    "field", "field", "field_generator_sc");
            var wireless = add(consumer, controller,
                    "wireless", "wireless", "wireless_tx_lv");
            add(consumer, wireless,
                    "translator", "translator", "quantum_translator");

            var nano = add(consumer, start,
                    "nano", "nano", "armor_nano_chestplate");
            add(consumer, nano,
                    "full_set", "fullSet", "armor_nano_helmet");
            var quantum = add(consumer, nano,
                    "quantum", "quantum", "armor_quantum_chestplate");
            add(consumer, quantum,
                    "armor_station", "armorStation", "armor_station");
            var exo = add(consumer, quantum,
                    "exo", "exo", "armor_exo_chestplate");
            var singularSuit = add(consumer, exo,
                    "singular_suit", "singularSuit", "armor_singular_chestplate");
            add(consumer, singularSuit,
                    "singular_max", "singularMax", "armor_singular_helmet");
            add(consumer, singularSuit,
                    "singular_tool", "singularTool", "blade_singular");

            add(consumer, start,
                    "credit", "credit", "credit_chip");

            var substrate = add(consumer, start,
                    "substrate", "substrate", "embassy_ring");
            add(consumer, substrate,
                    "armored_kill", "armoredKill", "emp_gun");
            var fragment = add(consumer, substrate,
                    "fragment", "fragment", "relic_key_fragment");
            var breachKey = add(consumer, fragment,
                    "breach_key", "breachKey", "relic_breakdown_key");
            add(consumer, breachKey,
                    "warden", "warden", "relic_breakdown_matrix");
        }

        private static AdvancementHolder add(
                Consumer<AdvancementHolder> consumer,
                AdvancementHolder parent,
                String snakeId,
                String camelKey,
                String itemId) {
            Item iconItem = item(itemId);
            String translationKey = "achievement.siliconage." + camelKey;

            ResourceLocation background = parent == null
                    ? SiliconAgeMod.id("textures/block/substrate_rock_monocrystal.png")
                    : null;

            AdvancementType type = switch (snakeId) {
                case "singular_matrix", "tier_sv", "singular_reactor",
                        "singular_max", "warden" -> AdvancementType.CHALLENGE;
                default -> AdvancementType.TASK;
            };

            boolean runtime = switch (snakeId) {
                case "lead_suit", "full_set", "singular_max",
                        "substrate", "armored_kill", "warden" -> true;
                default -> false;
            };

            Advancement.Builder builder = Advancement.Builder.advancement();
            if (parent != null) {
                builder.parent(parent);
            }

            builder.display(
                    iconItem,
                    Component.translatable(translationKey),
                    Component.translatable(translationKey + ".desc"),
                    background,
                    type,
                    true,
                    true,
                    false
            );

            if (runtime) {
                builder.addCriterion("runtime",
                        CriteriaTriggers.IMPOSSIBLE.createCriterion(
                                new ImpossibleTrigger.TriggerInstance()));
            } else {
                builder.addCriterion("has_item",
                        InventoryChangeTrigger.TriggerInstance.hasItems(iconItem));
            }

            AdvancementHolder holder = builder.build(
                    SiliconAgeMod.id("main/" + snakeId));
            consumer.accept(holder);
            return holder;
        }
    }
}
