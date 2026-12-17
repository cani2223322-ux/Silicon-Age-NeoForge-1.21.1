package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BlockBridgeControllerSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BlockBridgeVortexSC;
import com.sc.init.SCContent1;
import com.sc.init.SCContent5;
import com.sc.init.SCContent7;
import com.sc.init.SCContent8;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.tag.SCTags;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.core.Direction;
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
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.client.model.generators.ModelFile;

import static com.sc.material.SimpleComponentId.*;

public final class SCPhase8DataGen {
    private SCPhase8DataGen() {}

    private static Block[] solidBlocks() {
        return new Block[] {
                SCContent8.BRIDGE_CONTROLLER.get(),
                SCContent8.BRIDGE_ENERGY_PORT.get(),
                SCContent8.BRIDGE_GAS_PORT.get(),
                SCContent8.BRIDGE_CAPACITOR.get(),
                SCContent8.BRIDGE_FOCUSER.get(),
                SCContent8.BRIDGE_RING_COOLER.get(),
                SCContent8.BRIDGE_MASS_COMPENSATOR.get(),
                SCContent8.BRIDGE_NAV_COMPUTER.get(),
                SCContent8.BRIDGE_PORTAL_SHIELD.get(),
                SCContent8.BRIDGE_DIM_ANCHOR.get(),
                SCContent8.BRIDGE_RECEIVER_BEACON.get()
        };
    }

    public static void addBlockTags(
            Function<TagKey<Block>, IntrinsicTagAppender<Block>> tag) {
        Block[] solids = solidBlocks();
        tag.apply(BlockTags.MINEABLE_WITH_PICKAXE).add(solids);
        tag.apply(BlockTags.NEEDS_STONE_TOOL).add(solids);

        Block[] immovable = {
                SCContent8.BRIDGE_CONTROLLER.get(),
                SCContent8.BRIDGE_ENERGY_PORT.get(),
                SCContent8.BRIDGE_GAS_PORT.get(),
                SCContent8.BRIDGE_VORTEX.get()
        };
        tag.apply(SCTags.RELOCATION_NOT_SUPPORTED).add(immovable);
        tag.apply(SCTags.CREATE_NON_MOVABLE).add(immovable);
    }

    public static void addLootTables(Consumer<Block> dropSelf,
                                     Consumer<Block> dropWithSavedMachine) {
        dropWithSavedMachine.accept(SCContent8.BRIDGE_CONTROLLER.get());
        for (Block block : solidBlocks()) {
            if (block != SCContent8.BRIDGE_CONTROLLER.get()) {
                dropSelf.accept(block);
            }
        }
        // BRIDGE_VORTEX uses noLootTable().
    }

    public static void registerBlockStates(BlockStateProvider p) {
        Block controller = SCContent8.BRIDGE_CONTROLLER.get();
        ModelFile controllerModel = p.models().orientableWithBottom(
                "bridge_controller",
                p.modLoc("block/bridge_controller_side"),
                p.modLoc("block/bridge_controller_front"),
                p.modLoc("block/bridge_casing"),
                p.modLoc("block/bridge_controller_top"));

        // ACTIVE changes light emission. Both states share the same model.
        p.getVariantBuilder(controller).forAllStates(state ->
                ConfiguredModel.builder()
                        .modelFile(controllerModel)
                        .rotationY(((int) state.getValue(
                                BlockBridgeControllerSC.FACING).toYRot() + 180) % 360)
                        .build());
        p.simpleBlockItem(controller, controllerModel);

        cube(p, SCContent8.BRIDGE_ENERGY_PORT.get(), "bridge_energy_port");
        cube(p, SCContent8.BRIDGE_GAS_PORT.get(), "bridge_gas_port");
        cube(p, SCContent8.BRIDGE_FOCUSER.get(), "bridge_focuser");

        column(p, SCContent8.BRIDGE_CAPACITOR.get(),
                "bridge_capacitor", "bridge_capacitor_side", "bridge_capacitor_top");
        column(p, SCContent8.BRIDGE_RING_COOLER.get(),
                "bridge_ring_cooler", "bridge_cooler", "bridge_module_top");
        column(p, SCContent8.BRIDGE_MASS_COMPENSATOR.get(),
                "bridge_mass_compensator", "bridge_mass", "bridge_module_top");
        column(p, SCContent8.BRIDGE_NAV_COMPUTER.get(),
                "bridge_nav_computer", "bridge_nav", "bridge_module_top");
        column(p, SCContent8.BRIDGE_PORTAL_SHIELD.get(),
                "bridge_portal_shield", "bridge_shield", "bridge_module_top");
        column(p, SCContent8.BRIDGE_DIM_ANCHOR.get(),
                "bridge_dim_anchor", "bridge_anchor", "bridge_anchor_top");
        column(p, SCContent8.BRIDGE_RECEIVER_BEACON.get(),
                "bridge_receiver_beacon", "bridge_beacon", "bridge_beacon_top");

        ModelFile ground = vortexModel(p, "bridge_vortex_ground", "bridge_vortex_g_0");
        ModelFile space = vortexModel(p, "bridge_vortex_space", "bridge_vortex_s_0");

        p.getVariantBuilder(SCContent8.BRIDGE_VORTEX.get())
                .forAllStates(state -> ConfiguredModel.builder()
                        .modelFile(state.getValue(BlockBridgeVortexSC.SPACE)
                                ? space : ground)
                        .rotationY(state.getValue(BlockBridgeVortexSC.AXIS)
                                == Direction.Axis.X ? 0 : 90)
                        .build());
    }

    private static void cube(BlockStateProvider p, Block block, String id) {
        ModelFile model = p.models().cubeAll(id, p.modLoc("block/" + id));
        p.simpleBlock(block, model);
        p.simpleBlockItem(block, model);
    }

    private static void column(BlockStateProvider p, Block block,
                               String id, String side, String top) {
        ModelFile model = p.models().cubeColumn(id,
                p.modLoc("block/" + side), p.modLoc("block/" + top));
        p.simpleBlock(block, model);
        p.simpleBlockItem(block, model);
    }

    private static ModelFile vortexModel(BlockStateProvider p,
                                         String id, String texture) {
        var tex = p.modLoc("block/" + texture);
        var model = p.models().getBuilder(id)
                .texture("tex", tex)
                .texture("particle", tex)
                .renderType("translucent");
        var element = model.element().from(0, 0, 7).to(16, 16, 9);
        element.face(Direction.NORTH).texture("#tex").end();
        element.face(Direction.SOUTH).texture("#tex").end();
        element.end();
        return model;
    }

    public static void registerItemModels(ItemModelProvider p) {
        p.basicItem(SCContent8.COORDINATOR.get());
        p.basicItem(SCContent8.BRIDGE_REMOTE.get());
        p.basicItem(SCContent8.BRIDGE_LINK_MODULE.get());
        p.basicItem(SCContent8.RETURN_CAPSULE.get());
    }

    private static Item metal(Material material) {
        return SCContent1.materialItem(material, MaterialItemKind.INGOT).get();
    }

    private static Item component(SimpleComponentId id) {
        return SCContent1.component(id).get();
    }

    private static Item chip(SiliconMaterial material) {
        return SCContent1.siliconItem(material).get();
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
                .save(out, SiliconAgeMod.id("phase8/" + id));
    }

    public static void addRecipes(RecipeOutput out) {
        // Предложенный баланс рецептов. Поля SCContent2 отсутствуют
        // в переданных исходниках, поэтому ссылки на них не добавлены.
        Item steel = metal(Material.STEEL);
        Item titanium = metal(Material.TITANIUM);
        Item tungsten = metal(Material.TUNGSTEN);
        Item plate = component(W_TI_PLATE);
        Item casing = component(TI_CASING);
        Item coil = component(COPPER_COIL);
        Item sensor = component(SENSOR);
        Item lens = component(FOCUS_LENS);
        Item fusion = component(FUSION_CORE);
        Item polymer = component(POLYMER_PLATE);
        Item memory = chip(SiliconMaterial.MEMORY_CHIP);
        Item controller = chip(SiliconMaterial.CONTROLLER);
        Item processor = chip(SiliconMaterial.PROCESSOR);
        Item gravity = SCContent5.GRAVITY_COIL.get().asItem();
        Item stabiliser = SCContent7.GRAV_STABILISER.get().asItem();

        shaped(out, SCContent8.BRIDGE_CONTROLLER.get(), "ABA/CDC/AEA",
                plate, processor, gravity, casing, fusion);

        shaped(out, SCContent8.BRIDGE_ENERGY_PORT.get(), "ABA/CDC/ABA",
                titanium, coil, Items.REDSTONE_BLOCK, casing);

        shaped(out, SCContent8.BRIDGE_GAS_PORT.get(), "ABA/CDC/ABA",
                steel, Items.IRON_BARS, sensor, casing);

        shaped(out, SCContent8.BRIDGE_CAPACITOR.get(), "ABA/CDC/ABA",
                plate, coil, Items.REDSTONE_BLOCK, fusion);

        shaped(out, SCContent8.BRIDGE_FOCUSER.get(), "ABA/CDC/AEA",
                titanium, lens, gravity, Items.END_CRYSTAL, controller);

        shaped(out, SCContent8.BRIDGE_RING_COOLER.get(), "ABA/CDC/ABA",
                titanium, Items.BLUE_ICE, coil, casing);

        shaped(out, SCContent8.BRIDGE_MASS_COMPENSATOR.get(), "ABA/CDC/AEA",
                tungsten, gravity, plate, stabiliser, processor);

        shaped(out, SCContent8.BRIDGE_NAV_COMPUTER.get(), "ABA/CDC/AEA",
                titanium, processor, memory, casing, sensor);

        shaped(out, SCContent8.BRIDGE_PORTAL_SHIELD.get(), "ABA/CDC/ABA",
                plate, Items.OBSIDIAN, gravity, fusion);

        shaped(out, SCContent8.BRIDGE_DIM_ANCHOR.get(), "ABA/CDC/AEA",
                plate, Items.NETHER_STAR, gravity, stabiliser, fusion);

        shaped(out, SCContent8.BRIDGE_RECEIVER_BEACON.get(), "ABA/CDC/AEA",
                titanium, Items.ENDER_EYE, lens, casing, processor);

        shaped(out, SCContent8.COORDINATOR.get(), "ABA/CDC/AEA",
                polymer, Items.COMPASS, sensor, processor, memory);

        shaped(out, SCContent8.BRIDGE_REMOTE.get(), "ABA/CDC/ A ",
                polymer, sensor, coil, controller);

        shaped(out, SCContent8.BRIDGE_LINK_MODULE.get(), "ABA/CDC",
                titanium, Items.ENDER_PEARL, memory, controller);

        shaped(out, SCContent8.RETURN_CAPSULE.get(), "ABA/CDC/ABA",
                polymer, titanium, Items.ENDER_PEARL, gravity);
    }
}
