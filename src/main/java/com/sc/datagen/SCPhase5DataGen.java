package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockReactorPartSC;
import com.sc.block.BlockReplicatorSC;
import com.sc.energy.CableType;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent4;
import com.sc.init.SCContent5;
import com.sc.machine.DrillHeadKind;
import com.sc.machine.MachineType;
import com.sc.machine.QuarryModuleKind;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.tag.SCTags;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.tags.IntrinsicHolderTagsProvider;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.client.model.generators.ModelFile;

import static com.sc.init.SCContent5.*;
import static com.sc.material.SimpleComponentId.*;

public final class SCPhase5DataGen {
    private SCPhase5DataGen() {}

    private static final String[] ITEMS = {
        "lead_helmet", "lead_chestplate", "lead_leggings", "lead_boots",
        "dosimeter", "radioprotector", "field_link_module", "singular_matter_cell",
        "replicator_chip", "area_card", "ore_scanner", "ore_lens"
    };

    private static Block[] machines() {
        return new Block[] {
            SHOWER.get(), FIELD_GENERATOR.get(), REPLICATOR.get(),
            AUTOFARM.get(), TREEFARM.get(), LIVESTOCK.get(),
            QUARRY_LV.get(), QUARRY_MV.get(), QUARRY_HV.get(),
            QUARRY_EV.get(), QUARRY_XV.get()
        };
    }

    private static Block[] simpleDrops() {
        return new Block[] {
            TOKAMAK_COIL.get(), GRAVITY_COIL.get(), CAPSULE_PORT.get(), DATA_PORT.get()
        };
    }

    public static void addBlockTags(
            Function<TagKey<Block>, IntrinsicHolderTagsProvider.IntrinsicTagAppender<Block>> tag) {
        Block[] machines = machines();
        Block[] simple = simpleDrops();
        tag.apply(BlockTags.MINEABLE_WITH_PICKAXE).add(simple).add(machines);
        tag.apply(BlockTags.NEEDS_STONE_TOOL).add(simple).add(machines);
        tag.apply(SCTags.RELOCATION_NOT_SUPPORTED)
                .add(CAPSULE_PORT.get(), DATA_PORT.get()).add(machines);
        tag.apply(SCTags.CREATE_NON_MOVABLE)
                .add(CAPSULE_PORT.get(), DATA_PORT.get()).add(machines);
    }

    // dropSelf delegates to createSingleItemTable.
    // dropWithSavedMachine must copy SAVED_MACHINE from BLOCK_ENTITY, as in Phase 4.
    public static void addLootTables(Consumer<Block> dropSelf,
                                     Consumer<Block> dropWithSavedMachine) {
        for (Block block : simpleDrops()) dropSelf.accept(block);
        for (Block block : machines()) dropWithSavedMachine.accept(block);
    }

    private static String id(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    private static void simple(BlockStateProvider p, Block block, ModelFile model) {
        p.simpleBlock(block, model);
        p.simpleBlockItem(block, model);
    }

    private static void horizontal(BlockStateProvider p, Block block, ModelFile model) {
        p.horizontalBlock(block, model);
        p.simpleBlockItem(block, model);
    }

    public static void registerBlockStates(BlockStateProvider p) {
        var m = p.models();
        simple(p, TOKAMAK_COIL.get(), m.cubeAll("tokamak_coil", p.modLoc("block/tokamak_coil")));
        var off = m.cubeAll("gravity_coil", p.modLoc("block/gravity_coil"));
        var on = m.cubeAll("gravity_coil_on", p.modLoc("block/gravity_coil_on"));
        p.getVariantBuilder(GRAVITY_COIL.get()).forAllStates(s ->
                ConfiguredModel.builder().modelFile(s.getValue(BlockReactorPartSC.LIT)
                        ? on : off).build());
        p.simpleBlockItem(GRAVITY_COIL.get(), off);
        simple(p, CAPSULE_PORT.get(), m.cubeAll("capsule_port", p.modLoc("block/capsule_port")));
        simple(p, DATA_PORT.get(), m.cubeColumn("data_port",
                p.modLoc("block/data_port_side"), p.modLoc("block/data_port")));
        simple(p, SHOWER.get(), m.cubeBottomTop("shower", p.modLoc("block/shower_side"),
                p.modLoc("block/shower_bottom"), p.modLoc("block/shower_top")));
        var hv = p.modLoc("block/machine_casing_hv");
        horizontal(p, FIELD_GENERATOR.get(), m.orientable("field_generator_sc", hv,
                p.modLoc("block/machine_field_generator_front"), hv));
        String[] suffix = {"", "_scan", "_active"};
        ModelFile[] models = new ModelFile[3];
        for (int i = 0; i < 3; i++) {
            models[i] = m.orientableWithBottom("replicator" + suffix[i],
                    p.modLoc("block/replicator_side"),
                    p.modLoc("block/replicator_front" + suffix[i]),
                    p.modLoc("block/replicator_bottom"), p.modLoc("block/replicator_top"));
        }
        p.horizontalBlock(REPLICATOR.get(), s -> models[s.getValue(BlockReplicatorSC.STATE)]);
        p.simpleBlockItem(REPLICATOR.get(), models[0]);
        var lv = p.modLoc("block/machine_casing_lv");
        for (Block b : new Block[]{AUTOFARM.get(), TREEFARM.get(), LIVESTOCK.get()}) {
            horizontal(p, b, m.orientable(id(b), lv, p.modLoc("block/" + id(b) + "_front"), lv));
        }
        for (Block b : new Block[]{QUARRY_LV.get(), QUARRY_MV.get(), QUARRY_HV.get(),
                QUARRY_EV.get(), QUARRY_XV.get()}) {
            String t = id(b).substring("quarry_".length());
            boolean exo = t.equals("xv");
            var casing = p.modLoc("block/machine_casing_" + t);
            horizontal(p, b, m.orientableWithBottom(id(b), casing,
                    p.modLoc(exo ? "block/exo_drill_front" : "block/quarry_front_" + t),
                    casing, p.modLoc(exo ? "block/exo_drill_top" : "block/quarry_top")));
        }
    }

    private static void generated(ItemModelProvider p, String id, String texture) {
        p.withExistingParent(id, p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("item/" + texture));
    }

    public static void registerItemModels(ItemModelProvider p) {
        for (String id : ITEMS) generated(p, id, id);
        for (DrillHeadKind k : DrillHeadKind.values()) generated(p, k.id(), k.textureName());
        for (QuarryModuleKind k : QuarryModuleKind.values()) generated(p, k.id(), k.textureName());
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(SiliconAgeMod.id(id))
                .orElseThrow(() -> new IllegalStateException("Missing Phase 5 item: " + id));
    }

    private static Item c(SimpleComponentId id) {
        return SCContent1.component(id).get();
    }

    private static Item ingot(Material m) {
        return SCContent1.materialItem(m, MaterialItemKind.INGOT).get();
    }

    private static Item chip(SiliconMaterial m) {
        return SCContent1.siliconItem(m).get();
    }

    private static Item cable(CableType t) {
        return SCContent2.cable(t).asItem();
    }

    public static void addRecipes(RecipeOutput out) {
        new Crafting(out).build();
    }

    public static void addCraftingRecipes(RecipeOutput out) {
        addRecipes(out);
    }

    private static final class Crafting {
        private final RecipeOutput out;
        private final Set<String> ids = new HashSet<>();

        Crafting(RecipeOutput out) {
            this.out = out;
        }

        private void recipe(ItemLike result, String pattern, ItemLike... parts) {
            String path = "phase5/" + BuiltInRegistries.ITEM.getKey(result.asItem()).getPath();
            if (!ids.add(path)) throw new IllegalStateException("Duplicate recipe: " + path);
            var b = ShapedRecipeBuilder.shaped(RecipeCategory.MISC, result, 1);
            for (String row : pattern.split("/")) b.pattern(row);
            for (int i = 0; i < parts.length; i++) b.define((char) ('A' + i), parts[i]);
            b.unlockedBy("has_ingredient", InventoryChangeTrigger.TriggerInstance.hasItems(parts[0]))
                    .save(out, SiliconAgeMod.id(path));
        }

        private void build() {
            Item steel = ingot(Material.STEEL), ti = ingot(Material.TITANIUM);
            Item lead = ingot(Material.LEAD), w = ingot(Material.TUNGSTEN);
            Item lv = chip(SiliconMaterial.TRANSISTOR), mv = chip(SiliconMaterial.MEMORY_CHIP);
            Item hv = chip(SiliconMaterial.CONTROLLER), ev = chip(SiliconMaterial.PROCESSOR);
            Item xv = chip(SiliconMaterial.EXO_PROCESSOR), coil = c(COPPER_COIL);
            Item sensor = c(SENSOR), frame = c(STEEL_CASING), supercoil = c(NB3_SN_COIL);
            recipe(TOKAMAK_COIL.get(), "ABA/BCB/ABA", c(W_TI_PLATE), supercoil, c(TI_CASING));
            recipe(GRAVITY_COIL.get(), "ABA/CDC/ABA", c(NB3_SN_PLATE), xv, supercoil, c(POWER_CORE_FRAME));
            recipe(CAPSULE_PORT.get(), "ABA/CDC/ABA", ti, Items.HOPPER, hv, c(TI_CASING));
            recipe(DATA_PORT.get(), "ABA/CDC/ABA", ti, Items.COMPARATOR, mv, c(TI_CASING));
            recipe(SHOWER.get(), "ABA/CDC/AEA", steel, Items.DISPENSER, lead, Items.BUCKET, lv);
            recipe(FIELD_GENERATOR.get(), "ABA/CDC/AEA", c(TI_FRAME), sensor, coil, hv, c(ENERGY_CELL_HV));
            recipe(REPLICATOR.get(), "ABA/CDC/AEA", c(POWER_CORE_FRAME), xv, supercoil,
                    SCContent4.machineBlock(MachineType.MATTER_COMPRESSOR).get(), c(FOCUS_LENS));
            recipe(AUTOFARM.get(), "ABA/CDC/AEA", frame, Items.IRON_HOE, coil, lv, Items.WHEAT_SEEDS);
            recipe(TREEFARM.get(), "ABA/CDC/AEA", frame, Items.IRON_AXE, coil, lv, Items.OAK_SAPLING);
            recipe(LIVESTOCK.get(), "ABA/CDC/AEA", frame, Items.WHEAT, coil, lv, Items.LEAD);
            recipe(QUARRY_LV.get(), "ABA/CDC/AEA", frame, Items.IRON_PICKAXE,
                    cable(CableType.COPPER_INSULATED), lv, Items.PISTON);
            recipe(QUARRY_MV.get(), "ABA/CDC/AEA", c(AL_FRAME), mv, cable(CableType.SILVER),
                    QUARRY_LV.get(), c(ENERGY_CELL_MV));
            recipe(QUARRY_HV.get(), "ABA/CDC/AEA", c(TI_FRAME), hv, cable(CableType.TUNGSTEN),
                    QUARRY_MV.get(), c(ENERGY_CELL_HV));
            recipe(QUARRY_EV.get(), "ABA/CDC/AEA", c(TI_CASING), ev, cable(CableType.SUPERCONDUCTOR),
                    QUARRY_HV.get(), supercoil);
            recipe(QUARRY_XV.get(), "ABA/CDC/AEA", c(POWER_CORE_FRAME), xv, cable(CableType.EXO),
                    QUARRY_EV.get(), GRAVITY_COIL.get());
            recipe(item("lead_helmet"), "AAA/A A", lead);
            recipe(item("lead_chestplate"), "A A/AAA/AAA", lead);
            recipe(item("lead_leggings"), "AAA/A A/A A", lead);
            recipe(item("lead_boots"), "A A/A A", lead);
            recipe(item("dosimeter"), "ABA/CDC/AEA", steel, sensor, lead, lv, Items.REDSTONE);
            recipe(item("radioprotector"), " A /BCB/ D ", Items.GOLDEN_APPLE, Items.HONEY_BOTTLE,
                    Items.MILK_BUCKET, Items.GLASS_BOTTLE);
            recipe(item("field_link_module"), "ABA/CDC/ABA", ti, coil, sensor, hv);
            recipe(item("singular_matter_cell"), "ABA/B B/ABA", c(W_TI_PLATE), c(NB3_SN_PLATE));
            recipe(item("replicator_chip"), "ABA/CDC/ABA", c(AL_FOIL), mv, ev, xv);
            recipe(item("area_card"), "ABA/CDC/ABA", Items.PAPER, Items.REDSTONE, steel, lv);
            recipe(item("ore_scanner"), "ABA/CDC/AEA", steel, sensor, coil, mv, c(ENERGY_CELL_LV));
            recipe(item("ore_lens"), "ABA/BCB/ABA", ti, c(LENS), c(FOCUS_LENS));
            for (DrillHeadKind k : DrillHeadKind.values()) {
                Item tip = switch (k) {
                    case IRON -> Items.IRON_INGOT;
                    case STEEL -> steel;
                    case TUNGSTEN -> w;
                    case DIAMOND -> Items.DIAMOND;
                    case EXO -> c(W_TI_PLATE);
                };
                recipe(item(k.id()), "ABA/AAA/ A ", tip, k == DrillHeadKind.EXO ? xv : coil);
            }
            for (QuarryModuleKind k : QuarryModuleKind.values()) {
                ItemLike part = switch (k) {
                    case SPEED -> Items.SUGAR;
                    case FORTUNE -> Items.EMERALD;
                    case SILK -> Items.COBWEB;
                    case CRUSH -> Items.IRON_PICKAXE;
                    case WASH -> Items.WATER_BUCKET;
                    case PUMP -> Items.BUCKET;
                    case MAGNET -> Items.IRON_BLOCK;
                    case RADIUS -> item("area_card");
                    case SILENT -> Items.WHITE_WOOL;
                    case AUTOSTOP -> Items.COMPARATOR;
                    case TRASH -> Items.LAVA_BUCKET;
                    case CENTRIFUGE -> SCContent4.machineBlock(MachineType.CENTRIFUGE).get();
                    case VEIN -> item("ore_scanner");
                    case DOUBLE -> item(DrillHeadKind.DIAMOND.id());
                    case FLUID_GUARD -> Items.SPONGE;
                    case GENTLE -> Items.FEATHER;
                    case REPAIR -> Items.ANVIL;
                    case ECONOMY -> c(CAPACITOR);
                    case RESONATOR -> item("ore_lens");
                    case STABILIZER -> supercoil;
                    case DEEP_SCAN -> xv;
                    case TANK -> Items.CAULDRON;
                    case FLUID_VEIN -> Items.HEART_OF_THE_SEA;
                    case CHUNK_LOADER -> Items.ENDER_EYE;
                    case PICK -> Items.DIAMOND_PICKAXE;
                };
                Item circuit = switch (k.minTier()) {
                    case LV -> lv;
                    case MV -> mv;
                    case HV -> hv;
                    case EV, IV, QV -> ev;
                    case XV, SV -> xv;
                };
                recipe(item(k.id()), "ABA/CDC/ABA", steel, circuit, coil, part);
            }
        }
    }
}
