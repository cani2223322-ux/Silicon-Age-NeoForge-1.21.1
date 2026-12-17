package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.init.SCContent1;
import com.sc.init.SCContent9;
import com.sc.material.SiliconMaterial;
import com.sc.substrate.SubstrateEnumsSC.AirfieldBlockKind;
import com.sc.substrate.SubstrateEnumsSC.ArenaBlockKind;
import com.sc.substrate.SubstrateEnumsSC.BreachProtocolKind;
import com.sc.substrate.SubstrateEnumsSC.CampBlockKind;
import com.sc.substrate.SubstrateEnumsSC.RelicKind;
import com.sc.substrate.SubstrateEnumsSC.RuinBlockKind;
import com.sc.substrate.SubstrateEnumsSC.SubstrateRockKind;
import com.sc.substrate.SubstrateEnumsSC.SubstrateWildKind;
import com.sc.tag.SCTags;
import com.sc.worldgen.OreEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.tags.IntrinsicHolderTagsProvider.IntrinsicTagAppender;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.Tags;

public final class SCPhase9DataGen {
    private SCPhase9DataGen() {}

    public static void addBlockTags(
            Function<TagKey<Block>, IntrinsicTagAppender<Block>> tag) {
        List<Block> mineable = new ArrayList<>();
        SCContent9.SUBSTRATE_ROCKS.values().forEach(b -> mineable.add(b.get()));
        SCContent9.SUBSTRATE_ORES.values().forEach(b -> mineable.add(b.get()));
        SCContent9.RUIN_BLOCKS.values().forEach(b -> mineable.add(b.get()));
        SCContent9.CAMP_BLOCKS.values().forEach(b -> mineable.add(b.get()));
        mineable.add(SCContent9.CRYSTAL_DRUSE.get());
        mineable.add(SCContent9.RELAY.get());
        mineable.add(SCContent9.RELAY_MAST.get());

        Block[] solids = mineable.toArray(Block[]::new);
        tag.apply(BlockTags.MINEABLE_WITH_PICKAXE).add(solids);
        tag.apply(BlockTags.NEEDS_STONE_TOOL).add(solids);

        var ores = tag.apply(Tags.Blocks.ORES);
        for (OreEntry ore : OreEntry.values()) {
            ores.add(SCContent9.substrateOre(ore).get());
        }

        List<Block> fixed = new ArrayList<>();
        fixed.add(SCContent9.SETTLEMENT_CORE.get());
        fixed.add(SCContent9.SETTLEMENT_GLASS.get());
        fixed.add(SCContent9.DOCK_PLATE.get());
        fixed.add(SCContent9.DOCK_BEACON.get());
        fixed.add(SCContent9.EMBASSY_RING.get());
        fixed.add(SCContent9.RELAY.get());
        SCContent9.ARENA_BLOCKS.values().forEach(b -> fixed.add(b.get()));
        SCContent9.AIRFIELD_BLOCKS.values().forEach(b -> fixed.add(b.get()));
        for (SubstrateWildKind k : SubstrateWildKind.values()) {
            if (k.unbreakable()) {
                fixed.add(SCContent9.wild(k).get());
            }
        }

        Block[] immovable = fixed.toArray(Block[]::new);
        tag.apply(SCTags.RELOCATION_NOT_SUPPORTED).add(immovable);
        tag.apply(SCTags.CREATE_NON_MOVABLE).add(immovable);
    }

    public static void addItemTags(
            Function<TagKey<Item>, IntrinsicTagAppender<Item>> tag) {
        var ores = tag.apply(Tags.Items.ORES);
        for (OreEntry ore : OreEntry.values()) {
            ores.add(SCContent9.substrateOre(ore).get().asItem());
        }
    }

    public static void addLootTables(Consumer<Block> dropSelf,
                                     BiConsumer<Block, ItemLike> dropOther) {
        for (SubstrateRockKind k : SubstrateRockKind.values()) {
            Block block = SCContent9.rock(k).get();
            if (k.dropsMetallurgicalSi()) {
                dropOther.accept(block,
                        SCContent1.siliconItem(SiliconMaterial.METALLURGICAL_SI).get());
            } else {
                dropSelf.accept(block);
            }
        }

        for (OreEntry ore : OreEntry.values()) {
            dropOther.accept(SCContent9.substrateOre(ore).get(),
                    SCContent1.stoneOre(ore).get());
        }

        dropSelf.accept(SCContent9.CRYSTAL_DRUSE.get());
        for (SubstrateWildKind k : SubstrateWildKind.values()) {
            if (!k.unbreakable()) {
                dropSelf.accept(SCContent9.wild(k).get());
            }
        }

        SCContent9.RUIN_BLOCKS.values().forEach(b -> dropSelf.accept(b.get()));
        SCContent9.CAMP_BLOCKS.values().forEach(b -> dropSelf.accept(b.get()));
        dropSelf.accept(SCContent9.RELAY.get());
        dropSelf.accept(SCContent9.RELAY_MAST.get());

        // All remaining blocks use noLootTable().
    }

    public static void registerBlockStates(BlockStateProvider p) {
        for (SubstrateRockKind k : SubstrateRockKind.values()) {
            ModelFile model = k.isTurf()
                    ? p.models().cubeBottomTop(k.id(),
                            p.modLoc("block/substrate_turf_side"),
                            p.modLoc("block/substrate_crystallite"),
                            p.modLoc("block/substrate_turf_top"))
                    : p.models().cubeAll(k.id(), p.modLoc("block/" + k.texture()));
            p.simpleBlockWithItem(SCContent9.rock(k).get(), model);
        }

        for (OreEntry ore : OreEntry.values()) {
            String id = "substrate_ore_" + ore.oreName();
            cube(p, SCContent9.substrateOre(ore).get(), id, id);
        }

        p.simpleBlockWithItem(SCContent9.CRYSTAL_DRUSE.get(),
                p.models().cubeColumn("crystal_druse",
                        p.modLoc("block/substrate_druse"),
                        p.modLoc("block/substrate_druse_top")).renderType("cutout"));

        for (SubstrateWildKind k : SubstrateWildKind.values()) {
            Block b = SCContent9.wild(k).get();
            var texture = p.modLoc("block/" + k.texture());
            if (k.isCrossFlora()) {
                var model = p.models().cross(k.id(), texture).renderType("cutout");
                p.simpleBlock(b, model);
            } else if (k == SubstrateWildKind.SINGULAR_GLASS) {
                p.simpleBlockWithItem(b, p.models().cubeAll(k.id(), texture)
                        .renderType("translucent"));
            } else {
                p.simpleBlockWithItem(b, p.models().cubeAll(k.id(), texture));
            }
        }

        column(p, SCContent9.SETTLEMENT_CORE.get(),
                "settlement_core", "settlement_core_side", "settlement_core_top");
        p.simpleBlockWithItem(SCContent9.SETTLEMENT_GLASS.get(),
                p.models().cubeAll("settlement_glass",
                        p.modLoc("block/lead_glass")).renderType("cutout"));
        column(p, SCContent9.DOCK_PLATE.get(),
                "dock_plate", "dock_plate_side", "dock_plate");
        column(p, SCContent9.DOCK_BEACON.get(),
                "dock_beacon", "dock_beacon_side", "dock_beacon_top");

        for (RuinBlockKind k : RuinBlockKind.values()) {
            cube(p, SCContent9.ruin(k).get(), k.id(), k.texture());
        }

        for (CampBlockKind k : CampBlockKind.values()) {
            ModelFile model = k == CampBlockKind.STOLEN_FIELD
                    ? p.models().cubeAll(k.id(), p.modLoc("block/camp_stolen_field"))
                    : p.models().cubeBottomTop(k.id(),
                            p.modLoc("block/camp_side"),
                            p.modLoc("block/camp_side"),
                            p.modLoc("block/" + k.topTexture()));
            p.simpleBlockWithItem(SCContent9.camp(k).get(), model);
        }

        for (ArenaBlockKind k : ArenaBlockKind.values()) {
            Block b = SCContent9.arena(k).get();
            if (k.hasDistinctTop()) {
                column(p, b, k.id(), k.sideTexture(), k.topTexture());
            } else {
                cube(p, b, k.id(), k.sideTexture());
            }
        }

        column(p, SCContent9.EMBASSY_RING.get(),
                "embassy_ring", "embassy_ring", "embassy_ring_top");

        for (AirfieldBlockKind k : AirfieldBlockKind.values()) {
            cube(p, SCContent9.airfield(k).get(), k.id(), k.texture());
        }

        column(p, SCContent9.RELAY.get(),
                "relay_relay", "relay_relay_side", "relay_relay_top");
        column(p, SCContent9.RELAY_MAST.get(),
                "relay_mast", "relay_mast_side", "relay_mast_top");
    }

    private static void cube(BlockStateProvider p, Block block,
                             String id, String texture) {
        p.simpleBlockWithItem(block,
                p.models().cubeAll(id, p.modLoc("block/" + texture)));
    }

    private static void column(BlockStateProvider p, Block block,
                               String id, String side, String top) {
        p.simpleBlockWithItem(block, p.models().cubeColumn(id,
                p.modLoc("block/" + side), p.modLoc("block/" + top)));
    }

    public static void registerItemModels(ItemModelProvider p) {
        for (SubstrateWildKind k : SubstrateWildKind.values()) {
            if (k.isCrossFlora()) {
                p.withExistingParent(k.id(), p.mcLoc("item/generated"))
                        .texture("layer0", p.modLoc("block/" + k.texture()));
            }
        }

        for (RelicKind k : RelicKind.values()) {
            p.basicItem(SCContent9.relic(k).get());
        }
        for (BreachProtocolKind k : BreachProtocolKind.values()) {
            p.basicItem(SCContent9.breachProtocol(k).get());
        }

        p.basicItem(SCContent9.RUIN_FINDER.get());
        p.basicItem(SCContent9.CREDIT_CHIP.get());
        p.basicItem(SCContent9.SETTLEMENT_MAP.get());
        p.basicItem(SCContent9.ARENA_COORDINATOR.get());
        p.basicItem(SCContent9.PAINT_SCHEME_LITHOGRAPHER.get());
        p.basicItem(SCContent9.PAINT_SCHEME_TUNER.get());
        p.basicItem(SCContent9.LITHO_MODULE.get());
        p.basicItem(SCContent9.NAV_RECORD.get());
        p.basicItem(SCContent9.EMBASSY_FINDER.get());
        p.basicItem(SCContent9.WANTED_TOKEN.get());

        var m12 = p.withExistingParent("journal_sc_12", p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("item/journal12"));
        p.withExistingParent("journal_sc", p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("item/journal"))
                .override()
                .predicate(SiliconAgeMod.id("journal_12"), 1.0F)
                .model(m12)
                .end();
    }

    private static void shaped(RecipeOutput out, ItemLike result,
                               String pattern, ItemLike... ingredients) {
        var builder = ShapedRecipeBuilder.shaped(RecipeCategory.MISC, result);
        for (String row : pattern.split("/")) {
            builder.pattern(row);
        }
        for (int i = 0; i < ingredients.length; i++) {
            builder.define((char) ('A' + i), ingredients[i]);
        }
        String id = BuiltInRegistries.ITEM.getKey(result.asItem()).getPath();
        builder.unlockedBy("has_ingredient",
                        InventoryChangeTrigger.TriggerInstance.hasItems(ingredients[0]))
                .save(out, SiliconAgeMod.id("phase9/" + id));
    }

    public static void addRecipes(RecipeOutput out) {
        shaped(out, SCContent9.relic(RelicKind.BREAKDOWN_KEY).get(), "AA/AA",
                SCContent9.relic(RelicKind.KEY_FRAGMENT).get());

        shaped(out, SCContent9.rock(SubstrateRockKind.SETTLEMENT_BRICK).get(),
                "AA/AA", SCContent9.rock(SubstrateRockKind.CRYSTALLITE).get());

        // Предложенный баланс шести рецептов без заданных ингредиентов.
        shaped(out, SCContent9.RUIN_FINDER.get(), "ABA/CDC/ABA",
                Items.IRON_INGOT, Items.REDSTONE, Items.QUARTZ, Items.COMPASS);

        shaped(out, SCContent9.SETTLEMENT_MAP.get(), "AAA/ABA/ACA",
                Items.PAPER, Items.COMPASS, SCContent9.CREDIT_CHIP.get());

        shaped(out, SCContent9.ARENA_COORDINATOR.get(), "ABA/CDC/ABA",
                Items.GOLD_INGOT, Items.ENDER_PEARL, Items.REDSTONE,
                SCContent9.RUIN_FINDER.get());

        shaped(out, SCContent9.EMBASSY_FINDER.get(), "ABA/CDC/ABA",
                Items.DIAMOND, Items.ENDER_EYE, Items.GOLD_INGOT,
                SCContent9.SETTLEMENT_MAP.get());

        shaped(out, SCContent9.RELAY.get(), "ABA/CDC/AEA",
                Items.IRON_INGOT, SCContent9.RELAY_MAST.get(),
                Items.COPPER_INGOT, Items.COMPARATOR, Items.REDSTONE_BLOCK);

        shaped(out, SCContent9.RELAY_MAST.get(), " A / B /CBC",
                Items.LIGHTNING_ROD, Items.IRON_BARS, Items.IRON_INGOT);
    }
}
