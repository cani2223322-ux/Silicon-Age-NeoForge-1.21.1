package com.sc.datagen;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockCableSC;
import com.sc.block.BlockChargePadSC;
import com.sc.block.BlockEnergyBankControllerSC;
import com.sc.block.BlockEnergyBankPortSC;
import com.sc.block.BlockEnergyStorageSC;
import com.sc.block.BlockTransformerSC;
import com.sc.energy.CableType;
import com.sc.energy.Tier;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.item.ItemBatterySC.BatteryTier;
import com.sc.item.ItemConverterModuleSC;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.tag.SCTags;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.core.Direction;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.tags.IntrinsicHolderTagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ItemModelBuilder;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.client.model.generators.MultiPartBlockStateBuilder;

public final class SCPhase2DataGen {

    private SCPhase2DataGen() {
    }

    private static Criterion<?> hasItem(ItemLike item) {
        return InventoryChangeTrigger.TriggerInstance.hasItems(item);
    }

    public static void addBlockTags(
            Function<TagKey<Block>, IntrinsicHolderTagsProvider.IntrinsicTagAppender<Block>> tag
    ) {
        var pickaxe = tag.apply(BlockTags.MINEABLE_WITH_PICKAXE);
        var stoneTool = tag.apply(BlockTags.NEEDS_STONE_TOOL);
        var nonReloc = tag.apply(SCTags.RELOCATION_NOT_SUPPORTED);
        var nonMovable = tag.apply(SCTags.CREATE_NON_MOVABLE);

        for (var b : SCContent2.EXTRA_CABLES.values()) {
            pickaxe.add(b.get());
            nonReloc.add(b.get());
            nonMovable.add(b.get());
        }

        Consumer<Block> addEnergyMachine = blk -> {
            pickaxe.add(blk);
            stoneTool.add(blk);
            nonReloc.add(blk);
            nonMovable.add(blk);
        };

        SCContent2.ENERGY_STORAGES.values().forEach(b -> addEnergyMachine.accept(b.get()));
        SCContent2.CHARGE_PADS.values().forEach(b -> addEnergyMachine.accept(b.get()));
        SCContent2.TRANSFORMERS.values().forEach(b -> addEnergyMachine.accept(b.get()));
        addEnergyMachine.accept(SCContent2.ENERGY_BANK_CASING.get());
        addEnergyMachine.accept(SCContent2.ENERGY_BANK_GLASS.get());
        addEnergyMachine.accept(SCContent2.ENERGY_BANK_CELL4.get());
        addEnergyMachine.accept(SCContent2.ENERGY_BANK_CELL16.get());
        addEnergyMachine.accept(SCContent2.ENERGY_BANK_CONTROLLER.get());
        SCContent2.ENERGY_BANK_PORTS.values().forEach(b -> addEnergyMachine.accept(b.get()));
        SCContent2.WIRELESS_TX.values().forEach(b -> addEnergyMachine.accept(b.get()));
        SCContent2.WIRELESS_RX.values().forEach(b -> addEnergyMachine.accept(b.get()));
        addEnergyMachine.accept(SCContent2.QUANTUM_TRANSLATOR.get());
        addEnergyMachine.accept(SCContent2.ENERGY_CONVERTER.get());
    }

    public static void addLootTables(
            Consumer<Block> dropSelf,
            Consumer<Block> dropWithSavedMachine
    ) {
        SCContent2.EXTRA_CABLES.values().forEach(b -> dropSelf.accept(b.get()));
        dropSelf.accept(SCContent2.ENERGY_BANK_CASING.get());
        dropSelf.accept(SCContent2.ENERGY_BANK_GLASS.get());
        dropSelf.accept(SCContent2.ENERGY_BANK_CELL4.get());
        dropSelf.accept(SCContent2.ENERGY_BANK_CELL16.get());

        SCContent2.ENERGY_STORAGES.values().forEach(b -> dropWithSavedMachine.accept(b.get()));
        SCContent2.CHARGE_PADS.values().forEach(b -> dropWithSavedMachine.accept(b.get()));
        SCContent2.TRANSFORMERS.values().forEach(b -> dropWithSavedMachine.accept(b.get()));
        SCContent2.ENERGY_BANK_PORTS.values().forEach(b -> dropWithSavedMachine.accept(b.get()));
        dropWithSavedMachine.accept(SCContent2.ENERGY_BANK_CONTROLLER.get());
        SCContent2.WIRELESS_TX.values().forEach(b -> dropWithSavedMachine.accept(b.get()));
        SCContent2.WIRELESS_RX.values().forEach(b -> dropWithSavedMachine.accept(b.get()));
        dropWithSavedMachine.accept(SCContent2.QUANTUM_TRANSLATOR.get());
        dropWithSavedMachine.accept(SCContent2.ENERGY_CONVERTER.get());
    }

    private static Item ingot(Material m) {
        return SCContent1.MATERIAL_ITEMS.get(m).get(MaterialItemKind.INGOT).get();
    }

    private static Item dust(Material m) {
        return SCContent1.MATERIAL_ITEMS.get(m).get(MaterialItemKind.DUST).get();
    }

    private static Item comp(SimpleComponentId id) {
        return SCContent1.SIMPLE_COMPONENTS.get(id).get();
    }

    private static Item si(SiliconMaterial id) {
        return SCContent1.siliconItem(id).get();
    }

    private static Item hullFor(Tier tier) {
        return switch (tier) {
            case LV -> comp(SimpleComponentId.STEEL_CASING);
            case MV -> comp(SimpleComponentId.AL_FRAME);
            case HV -> comp(SimpleComponentId.TI_FRAME);
            case EV, IV -> comp(SimpleComponentId.TI_CASING);
            case QV -> comp(SimpleComponentId.POWER_CORE_FRAME);
            case XV, SV -> comp(SimpleComponentId.FUSION_CORE);
        };
    }

    private static Item circuitFor(Tier tier) {
        return switch (tier) {
            case LV -> si(SiliconMaterial.TRANSISTOR);
            case MV -> si(SiliconMaterial.MEMORY_CHIP);
            case HV -> si(SiliconMaterial.CONTROLLER);
            case EV, IV, QV -> si(SiliconMaterial.PROCESSOR);
            case XV -> si(SiliconMaterial.EXO_PROCESSOR);
            case SV -> si(SiliconMaterial.SINGULAR_MATRIX);
        };
    }

    private static Item cableFor(Tier tier) {
        return SCContent2.cable(switch (tier) {
            case LV -> CableType.COPPER_INSULATED;
            case MV -> CableType.SILVER;
            case HV -> CableType.TUNGSTEN;
            case EV -> CableType.SUPERCONDUCTOR;
            case IV -> CableType.NIOBIUM_TITANIUM;
            case QV -> CableType.QUANTUM;
            case XV -> CableType.EXO;
            case SV -> CableType.SINGULAR;
        }).asItem();
    }

    private static Item batteryOrCapFor(Tier tier) {
        return switch (tier) {
            case LV -> SCContent2.BATTERIES.get(BatteryTier.LV).get();
            case MV -> SCContent2.BATTERIES.get(BatteryTier.MV).get();
            case HV -> SCContent2.BATTERIES.get(BatteryTier.HV).get();
            case EV, IV -> SCContent2.BATTERIES.get(BatteryTier.EV).get();
            case QV -> SCContent2.BATTERIES.get(BatteryTier.QV).get();
            case XV -> SCContent2.BATTERIES.get(BatteryTier.XV).get();
            case SV -> SCContent2.BATTERIES.get(BatteryTier.SV).get();
        };
    }

    public static void addRecipes(RecipeOutput out) {
        Item rubber = comp(SimpleComponentId.RUBBER);
        Item ptfe = comp(SimpleComponentId.PTFE_SHEET);

        // 1. Extra Cables
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.cable(CableType.COPPER_BARE).get(), 6)
                .pattern("CCC")
                .define('C', ingot(Material.COPPER))
                .unlockedBy("has_copper", hasItem(ingot(Material.COPPER)))
                .save(out, SiliconAgeMod.id("cable_copper_bare"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.REDSTONE, SCContent0.CABLE_COPPER_INSULATED.get())
                .requires(SCContent2.cable(CableType.COPPER_BARE).get())
                .requires(rubber)
                .unlockedBy("has_rubber", hasItem(rubber))
                .save(out, SiliconAgeMod.id("cable_copper_insulated_from_bare"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.cable(CableType.SILVER).get(), 6)
                .pattern("RRR").pattern("SSS").pattern("RRR")
                .define('R', rubber).define('S', ingot(Material.SILVER))
                .unlockedBy("has_silver", hasItem(ingot(Material.SILVER)))
                .save(out, SiliconAgeMod.id("cable_silver"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.cable(CableType.SUPERCONDUCTOR).get(), 4)
                .pattern("PPP").pattern("NNN").pattern("PPP")
                .define('P', ptfe).define('N', ingot(Material.NIOBIUM))
                .unlockedBy("has_nb", hasItem(ingot(Material.NIOBIUM)))
                .save(out, SiliconAgeMod.id("cable_superconductor"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.cable(CableType.NIOBIUM_TITANIUM).get(), 4)
                .pattern("PTP").pattern("NNN").pattern("PTP")
                .define('P', ptfe).define('T', ingot(Material.TITANIUM)).define('N', ingot(Material.NIOBIUM))
                .unlockedBy("has_nb", hasItem(ingot(Material.NIOBIUM)))
                .save(out, SiliconAgeMod.id("cable_niobium_titanium"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.cable(CableType.QUANTUM).get(), 4)
                .pattern("PPP").pattern("CQC").pattern("PPP")
                .define('P', ptfe)
                .define('C', SCContent2.cable(CableType.NIOBIUM_TITANIUM).get())
                .define('Q', si(SiliconMaterial.PROCESSOR))
                .unlockedBy("has_qproc", hasItem(si(SiliconMaterial.PROCESSOR)))
                .save(out, SiliconAgeMod.id("cable_quantum"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.cable(CableType.EXO).get(), 4)
                .pattern("AAA").pattern("CEC").pattern("AAA")
                .define('A', comp(SimpleComponentId.W_TI_PLATE))
                .define('C', SCContent2.cable(CableType.QUANTUM).get())
                .define('E', si(SiliconMaterial.EXO_PROCESSOR))
                .unlockedBy("has_exo", hasItem(comp(SimpleComponentId.W_TI_PLATE)))
                .save(out, SiliconAgeMod.id("cable_exo"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.cable(CableType.SINGULAR).get(), 4)
                .pattern("AAA").pattern("CSC").pattern("AAA")
                .define('A', comp(SimpleComponentId.W_TI_PLATE))
                .define('C', SCContent2.cable(CableType.EXO).get())
                .define('S', comp(SimpleComponentId.MATTER_CAPSULE))
                .unlockedBy("has_exo_cable", hasItem(SCContent2.cable(CableType.EXO).get()))
                .save(out, SiliconAgeMod.id("cable_singular"));

        // 2. Portable Batteries (7 tiers)
        registerBatteryRecipe(out, BatteryTier.LV, ingot(Material.TIN), dust(Material.LITHIUM), SCContent0.CABLE_COPPER_INSULATED.asItem());
        registerBatteryRecipe(out, BatteryTier.MV, ingot(Material.ALUMINIUM), ingot(Material.LITHIUM), SCContent2.cable(CableType.SILVER).asItem());
        registerBatteryRecipe(out, BatteryTier.HV, ingot(Material.STEEL), si(SiliconMaterial.MEMORY_CHIP), SCContent0.CABLE_TUNGSTEN.asItem());
        registerBatteryRecipe(out, BatteryTier.EV, ingot(Material.TITANIUM), comp(SimpleComponentId.TANTALUM_CAPACITOR), SCContent2.cable(CableType.SUPERCONDUCTOR).asItem());
        registerBatteryRecipe(out, BatteryTier.QV, comp(SimpleComponentId.NB3_SN_PLATE), si(SiliconMaterial.PROCESSOR), SCContent2.cable(CableType.QUANTUM).asItem());
        registerBatteryRecipe(out, BatteryTier.XV, comp(SimpleComponentId.W_TI_PLATE), si(SiliconMaterial.EXO_PROCESSOR), SCContent2.cable(CableType.EXO).asItem());
        registerBatteryRecipe(out, BatteryTier.SV, comp(SimpleComponentId.W_TI_PLATE), SCContent2.BATTERIES.get(BatteryTier.XV).get(), SCContent2.cable(CableType.SINGULAR).asItem());

        // 3. Energy Storages & Charge Pads (8 tiers)
        for (Tier tier : Tier.values()) {
            String s = tier.name().toLowerCase(Locale.ROOT);
            Block storage = SCContent2.ENERGY_STORAGES.get(tier).get();
            Block pad = SCContent2.CHARGE_PADS.get(tier).get();
            Item bat = batteryOrCapFor(tier);
            Item hull = hullFor(tier);
            Item cable = cableFor(tier);
            Item circuit = circuitFor(tier);

            ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, storage)
                    .pattern("BCB").pattern("BHB").pattern("BCB")
                    .define('B', bat).define('C', cable).define('H', hull)
                    .unlockedBy("has_hull", hasItem(hull))
                    .save(out, SiliconAgeMod.id("energy_storage_" + s));

            ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, pad)
                    .pattern("PPP").pattern("CSC")
                    .define('P', Items.HEAVY_WEIGHTED_PRESSURE_PLATE)
                    .define('C', circuit)
                    .define('S', storage)
                    .unlockedBy("has_storage", hasItem(storage))
                    .save(out, SiliconAgeMod.id("charge_pad_" + s));
        }

        // 4. Transformers (7 tiers)
        Tier[] tiers = Tier.values();
        for (int i = 0; i < tiers.length - 1; i++) {
            Tier low = tiers[i];
            Tier high = tiers[i + 1];
            String s = low.name().toLowerCase(Locale.ROOT);
            ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.TRANSFORMERS.get(low).get())
                    .pattern("LHL").pattern("CHC").pattern("LHL")
                    .define('L', cableFor(low))
                    .define('H', cableFor(high))
                    .define('C', hullFor(high))
                    .unlockedBy("has_hull", hasItem(hullFor(high)))
                    .save(out, SiliconAgeMod.id("transformer_" + s));
        }

        // 5. Multiblock Energy Bank
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.ENERGY_BANK_CASING.get(), 4)
                .pattern("STS").pattern("THT").pattern("STS")
                .define('S', ingot(Material.STEEL))
                .define('T', ingot(Material.TITANIUM))
                .define('H', comp(SimpleComponentId.TI_CASING))
                .unlockedBy("has_ti", hasItem(ingot(Material.TITANIUM)))
                .save(out, SiliconAgeMod.id("energy_bank_casing"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.ENERGY_BANK_GLASS.get(), 4)
                .pattern("GCG").pattern("CGC").pattern("GCG")
                .define('G', SCContent1.LEAD_GLASS.get())
                .define('C', SCContent2.ENERGY_BANK_CASING.get())
                .unlockedBy("has_casing", hasItem(SCContent2.ENERGY_BANK_CASING.get()))
                .save(out, SiliconAgeMod.id("energy_bank_glass"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.ENERGY_BANK_CELL4.get())
                .pattern("BCB").pattern("CHC").pattern("BCB")
                .define('B', SCContent2.BATTERIES.get(BatteryTier.QV).get())
                .define('C', SCContent2.cable(CableType.QUANTUM).get())
                .define('H', SCContent2.ENERGY_BANK_CASING.get())
                .unlockedBy("has_casing", hasItem(SCContent2.ENERGY_BANK_CASING.get()))
                .save(out, SiliconAgeMod.id("energy_bank_cell4"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.ENERGY_BANK_CELL16.get())
                .pattern("CCC").pattern("CXC").pattern("CCC")
                .define('C', SCContent2.ENERGY_BANK_CELL4.get())
                .define('X', si(SiliconMaterial.EXO_PROCESSOR))
                .unlockedBy("has_cell4", hasItem(SCContent2.ENERGY_BANK_CELL4.get()))
                .save(out, SiliconAgeMod.id("energy_bank_cell16"));

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.ENERGY_BANK_CONTROLLER.get())
                .pattern("CPC").pattern("PHP").pattern("CPC")
                .define('C', SCContent2.ENERGY_BANK_CASING.get())
                .define('P', si(SiliconMaterial.PROCESSOR))
                .define('H', comp(SimpleComponentId.POWER_CORE_FRAME))
                .unlockedBy("has_casing", hasItem(SCContent2.ENERGY_BANK_CASING.get()))
                .save(out, SiliconAgeMod.id("energy_bank_controller"));

        for (Tier tier : Tier.values()) {
            String s = tier.name().toLowerCase(Locale.ROOT);
            ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.ENERGY_BANK_PORTS.get(tier).get())
                    .pattern("KCK").pattern("CHC").pattern("KCK")
                    .define('K', cableFor(tier))
                    .define('C', circuitFor(tier))
                    .define('H', SCContent2.ENERGY_BANK_CASING.get())
                    .unlockedBy("has_casing", hasItem(SCContent2.ENERGY_BANK_CASING.get()))
                    .save(out, SiliconAgeMod.id("energy_bank_port_" + s));
        }

        // 6. Wireless TX / RX / Quantum Translator / Link Card / Entangled Crystal
        for (Tier tier : Tier.values()) {
            String s = tier.name().toLowerCase(Locale.ROOT);
            ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.WIRELESS_TX.get(tier).get())
                    .pattern(" E ").pattern("CHC").pattern("KCK")
                    .define('E', Items.ENDER_PEARL)
                    .define('C', circuitFor(tier))
                    .define('H', hullFor(tier))
                    .define('K', cableFor(tier))
                    .unlockedBy("has_hull", hasItem(hullFor(tier)))
                    .save(out, SiliconAgeMod.id("wireless_tx_" + s));

            ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.WIRELESS_RX.get(tier).get())
                    .pattern("KCK").pattern("CHC").pattern(" E ")
                    .define('E', Items.ENDER_PEARL)
                    .define('C', circuitFor(tier))
                    .define('H', hullFor(tier))
                    .define('K', cableFor(tier))
                    .unlockedBy("has_hull", hasItem(hullFor(tier)))
                    .save(out, SiliconAgeMod.id("wireless_rx_" + s));
        }

        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.QUANTUM_TRANSLATOR.get())
                .pattern("CEC").pattern("PHP").pattern("CKC")
                .define('C', comp(SimpleComponentId.W_TI_PLATE))
                .define('E', SCContent2.ENTANGLED_CRYSTAL.get())
                .define('P', si(SiliconMaterial.EXO_PROCESSOR))
                .define('H', comp(SimpleComponentId.FUSION_CORE))
                .define('K', SCContent2.cable(CableType.EXO).get())
                .unlockedBy("has_crystal", hasItem(SCContent2.ENTANGLED_CRYSTAL.get()))
                .save(out, SiliconAgeMod.id("quantum_translator"));

        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, SCContent2.LINK_CARD.get())
                .pattern(" E ").pattern("PCP").pattern(" R ")
                .define('E', Items.ENDER_PEARL)
                .define('P', si(SiliconMaterial.TRANSISTOR))
                .define('C', ingot(Material.COPPER))
                .define('R', Items.REDSTONE)
                .unlockedBy("has_chip", hasItem(si(SiliconMaterial.TRANSISTOR)))
                .save(out, SiliconAgeMod.id("link_card"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, SCContent2.ENTANGLED_CRYSTAL.get())
                .pattern("EDE").pattern("DQD").pattern("EDE")
                .define('E', Items.ENDER_EYE)
                .define('D', Items.DIAMOND)
                .define('Q', si(SiliconMaterial.PROCESSOR))
                .unlockedBy("has_qproc", hasItem(si(SiliconMaterial.PROCESSOR)))
                .save(out, SiliconAgeMod.id("entangled_crystal"));

        // 7. Energy Converter & Modules
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, SCContent2.ENERGY_CONVERTER.get())
                .pattern("RCR").pattern("KHK").pattern("RCR")
                .define('R', Items.REDSTONE_BLOCK)
                .define('C', si(SiliconMaterial.CONTROLLER))
                .define('K', SCContent0.CABLE_TUNGSTEN.get())
                .define('H', comp(SimpleComponentId.TI_FRAME))
                .unlockedBy("has_hull_hv", hasItem(comp(SimpleComponentId.TI_FRAME)))
                .save(out, SiliconAgeMod.id("energy_converter"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, SCContent2.CONVERTER_MODULES.get(ItemConverterModuleSC.Kind.AMPLIFIER).get())
                .pattern("KCK").pattern("CPC").pattern("KCK")
                .define('K', SCContent2.cable(CableType.SUPERCONDUCTOR).get())
                .define('C', comp(SimpleComponentId.TANTALUM_CAPACITOR))
                .define('P', si(SiliconMaterial.CONTROLLER))
                .unlockedBy("has_conv", hasItem(SCContent2.ENERGY_CONVERTER.get()))
                .save(out, SiliconAgeMod.id("converter_module_amplifier"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, SCContent2.CONVERTER_MODULES.get(ItemConverterModuleSC.Kind.EFFICIENCY).get())
                .pattern("SCS").pattern("CPC").pattern("SCS")
                .define('S', ingot(Material.SILVER))
                .define('C', comp(SimpleComponentId.CAPACITOR))
                .define('P', si(SiliconMaterial.MEMORY_CHIP))
                .unlockedBy("has_conv", hasItem(SCContent2.ENERGY_CONVERTER.get()))
                .save(out, SiliconAgeMod.id("converter_module_efficiency"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, SCContent2.CONVERTER_MODULES.get(ItemConverterModuleSC.Kind.CARD_MEKANISM).get())
                .pattern("ORO").pattern("RPR").pattern("ORO")
                .define('O', ingot(Material.STEEL))
                .define('R', Items.REDSTONE)
                .define('P', si(SiliconMaterial.MEMORY_CHIP))
                .unlockedBy("has_conv", hasItem(SCContent2.ENERGY_CONVERTER.get()))
                .save(out, SiliconAgeMod.id("converter_module_card_mekanism"));

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, SCContent2.CONVERTER_MODULES.get(ItemConverterModuleSC.Kind.CARD_GALACTICRAFT).get())
                .pattern("ARA").pattern("RPR").pattern("ARA")
                .define('A', ingot(Material.ALUMINIUM))
                .define('R', Items.REDSTONE)
                .define('P', si(SiliconMaterial.MEMORY_CHIP))
                .unlockedBy("has_conv", hasItem(SCContent2.ENERGY_CONVERTER.get()))
                .save(out, SiliconAgeMod.id("converter_module_card_galacticraft"));
    }

    private static void registerBatteryRecipe(
            RecipeOutput out,
            BatteryTier bt,
            Item casing,
            Item core,
            Item cable
    ) {
        ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, SCContent2.BATTERIES.get(bt).get())
                .pattern(" K ").pattern("CXC").pattern("CXC")
                .define('K', cable).define('C', casing).define('X', core)
                .unlockedBy("has_core", hasItem(core))
                .save(out, SiliconAgeMod.id(bt.id()));
    }

    public static void registerBlockStates(BlockStateProvider p) {
        // 1. Remaining 7 cables (using block/conduit/<id>_core and block/conduit/<id>)
        for (var entry : SCContent2.EXTRA_CABLES.entrySet()) {
            registerConduitCable(p, entry.getValue().get(), entry.getKey().id);
        }

        // 2. 8 Energy Storages (6-way FACING)
        for (Tier tier : Tier.values()) {
            String s = tier.name().toLowerCase(Locale.ROOT);
            String name = "energy_storage_" + s;
            Block block = SCContent2.ENERGY_STORAGES.get(tier).get();
            ResourceLocation side = p.modLoc("block/energy_storage_" + s + "_side");
            ResourceLocation front = p.modLoc("block/energy_storage_" + s + "_front");
            BlockModelBuilder model = p.models().orientable(name, side, front, side);
            orientableSixWay(p, block, BlockEnergyStorageSC.FACING, st -> model);
            p.simpleBlockItem(block, model);
        }

        // 3. 8 Charge Pads (HORIZONTAL_FACING + ACTIVE)
        for (Tier tier : Tier.values()) {
            String s = tier.name().toLowerCase(Locale.ROOT);
            String name = "charge_pad_" + s;
            Block block = SCContent2.CHARGE_PADS.get(tier).get();
            ResourceLocation side = p.modLoc("block/energy_storage_" + s + "_side");
            ResourceLocation front = p.modLoc("block/energy_storage_" + s + "_front");
            ResourceLocation topOff = p.modLoc("block/charge_pad_" + s + "_top");
            ResourceLocation topOn = p.modLoc("block/charge_pad_" + s + "_top_on");
            BlockModelBuilder offModel = p.models().orientableWithBottom(name, side, front, side, topOff);
            BlockModelBuilder onModel = p.models().orientableWithBottom(name + "_on", side, front, side, topOn);
            p.horizontalBlock(block, st -> st.getValue(BlockChargePadSC.ACTIVE) ? onModel : offModel);
            p.simpleBlockItem(block, offModel);
        }

        // 4. 7 Transformers (6-way FACING + STEP_UP)
        Tier[] tiers = Tier.values();
        for (int i = 0; i < tiers.length - 1; i++) {
            Tier low = tiers[i];
            Tier high = tiers[i + 1];
            String lowS = low.name().toLowerCase(Locale.ROOT);
            String pairS = lowS + high.name().toLowerCase(Locale.ROOT);
            String name = "transformer_" + lowS;
            Block block = SCContent2.TRANSFORMERS.get(low).get();
            ResourceLocation side = p.modLoc("block/transformer_" + pairS + "_side");
            ResourceLocation frontDown = p.modLoc("block/transformer_" + pairS + "_front_down");
            ResourceLocation frontUp = p.modLoc("block/transformer_" + pairS + "_front_up");
            BlockModelBuilder downModel = p.models().orientable(name, side, frontDown, side);
            BlockModelBuilder upModel = p.models().orientable(name + "_up", side, frontUp, side);
            orientableSixWay(
                    p,
                    block,
                    BlockTransformerSC.FACING,
                    st -> st.getValue(BlockTransformerSC.STEP_UP) ? upModel : downModel
            );
            p.simpleBlockItem(block, downModel);
        }

        // 5. Energy Bank parts, ports & controller
        p.simpleBlockWithItem(
                SCContent2.ENERGY_BANK_CASING.get(),
                p.models().cubeAll("energy_bank_casing", p.modLoc("block/energy_bank_casing"))
        );
        p.simpleBlockWithItem(
                SCContent2.ENERGY_BANK_GLASS.get(),
                p.models().cubeAll("energy_bank_glass", p.modLoc("block/energy_bank_glass")).renderType("cutout")
        );
        p.simpleBlockWithItem(
                SCContent2.ENERGY_BANK_CELL4.get(),
                p.models().cubeAll("energy_bank_cell4", p.modLoc("block/energy_bank_cell4"))
        );
        p.simpleBlockWithItem(
                SCContent2.ENERGY_BANK_CELL16.get(),
                p.models().cubeAll("energy_bank_cell16", p.modLoc("block/energy_bank_cell16"))
        );

        ResourceLocation bankCasingTex = p.modLoc("block/energy_bank_casing");
        BlockModelBuilder ctrlModel = p.models().orientable(
                "energy_bank_controller",
                bankCasingTex,
                p.modLoc("block/energy_bank_controller"),
                bankCasingTex
        );
        p.getVariantBuilder(SCContent2.ENERGY_BANK_CONTROLLER.get()).forAllStates(st -> {
            Direction dir = st.getValue(BlockEnergyBankControllerSC.HORIZONTAL_FACING);
            return ConfiguredModel.builder()
                    .modelFile(ctrlModel)
                    .rotationY(((int) dir.toYRot() + 180) % 360)
                    .build();
        });
        p.simpleBlockItem(SCContent2.ENERGY_BANK_CONTROLLER.get(), ctrlModel);

        for (Tier tier : Tier.values()) {
            String s = tier.name().toLowerCase(Locale.ROOT);
            String name = "energy_bank_port_" + s;
            Block port = SCContent2.ENERGY_BANK_PORTS.get(tier).get();
            BlockModelBuilder portModel = p.models().cubeAll(name, p.modLoc("block/" + name));
            p.getVariantBuilder(port).forAllStatesExcept(
                    st -> ConfiguredModel.builder().modelFile(portModel).build(),
                    BlockEnergyBankPortSC.OUT
            );
            p.simpleBlockItem(port, portModel);
        }

        // 6. Wireless TX / RX & Quantum Translator
        for (Tier tier : Tier.values()) {
            String s = tier.name().toLowerCase(Locale.ROOT);
            ResourceLocation side = p.modLoc("block/wireless_" + s + "_side");

            Block tx = SCContent2.WIRELESS_TX.get(tier).get();
            BlockModelBuilder txModel = p.models().orientable(
                    "wireless_tx_" + s, side, p.modLoc("block/wireless_tx_" + s + "_front"), side
            );
            p.horizontalBlock(tx, txModel);
            p.simpleBlockItem(tx, txModel);

            Block rx = SCContent2.WIRELESS_RX.get(tier).get();
            BlockModelBuilder rxModel = p.models().orientable(
                    "wireless_rx_" + s, side, p.modLoc("block/wireless_rx_" + s + "_front"), side
            );
            p.horizontalBlock(rx, rxModel);
            p.simpleBlockItem(rx, rxModel);
        }

        Block qt = SCContent2.QUANTUM_TRANSLATOR.get();
        ResourceLocation qtSide = p.modLoc("block/quantum_translator_side");
        BlockModelBuilder qtModel = p.models().orientable(
                "quantum_translator", qtSide, p.modLoc("block/quantum_translator_front"), qtSide
        );
        p.horizontalBlock(qt, qtModel);
        p.simpleBlockItem(qt, qtModel);

        // 7. Energy Converter
        Block conv = SCContent2.ENERGY_CONVERTER.get();
        BlockModelBuilder convModel = p.models().orientable(
                "energy_converter",
                p.modLoc("block/energy_converter_side"),
                p.modLoc("block/energy_converter_front_rf"),
                p.modLoc("block/energy_converter_top")
        );
        p.horizontalBlock(conv, convModel);
        p.simpleBlockItem(conv, convModel);
    }

    private static void orientableSixWay(
            BlockStateProvider p,
            Block block,
            net.minecraft.world.level.block.state.properties.DirectionProperty facingProp,
            Function<BlockState, ModelFile> modelFunc
    ) {
        p.getVariantBuilder(block).forAllStates(state -> {
            Direction dir = state.getValue(facingProp);
            int rotX = dir == Direction.DOWN ? 90 : dir == Direction.UP ? 270 : 0;
            int rotY = dir.getAxis().isVertical() ? 0 : (((int) dir.toYRot() + 180) % 360);
            return ConfiguredModel.builder()
                    .modelFile(modelFunc.apply(state))
                    .rotationX(rotX)
                    .rotationY(rotY)
                    .build();
        });
    }

    private static void registerConduitCable(BlockStateProvider p, Block block, String name) {
        ResourceLocation coreTex = p.modLoc("block/conduit/" + name + "_core");
        ResourceLocation armTex = p.modLoc("block/conduit/" + name);

        BlockModelBuilder core = p.models()
                .getBuilder(name + "_core")
                .texture("particle", coreTex)
                .texture("all", coreTex)
                .element()
                    .from(5.0F, 5.0F, 5.0F)
                    .to(11.0F, 11.0F, 11.0F)
                    .allFaces((direction, face) -> face.texture("#all").uvs(0.0F, 0.0F, 16.0F, 16.0F))
                .end();

        BlockModelBuilder arm = p.models()
                .getBuilder(name + "_arm")
                .texture("particle", armTex)
                .texture("all", armTex)
                .element()
                    .from(5.0F, 5.0F, 0.0F)
                    .to(11.0F, 11.0F, 5.0F)
                    .allFaces((direction, face) -> face.texture("#all").uvs(0.0F, 0.0F, 16.0F, 16.0F))
                .end();

        // 1.7.10 ConduitRenderer.renderInventoryBlock 3D segment (arm + central core cube)
        BlockModelBuilder inv = p.models()
                .withExistingParent(name + "_inventory", p.mcLoc("block/block"))
                .texture("particle", coreTex)
                .texture("arm", armTex)
                .texture("core", coreTex)
                .element()
                    .from(0.0F, 4.8F, 4.8F)
                    .to(16.0F, 11.2F, 11.2F)
                    .allFaces((direction, face) -> face
                            .texture(direction.getAxis() == net.minecraft.core.Direction.Axis.X ? "#core" : "#arm")
                            .uvs(0.0F, 0.0F, 16.0F, 16.0F))
                .end()
                .element()
                    .from(3.6F, 3.6F, 3.6F)
                    .to(12.4F, 12.4F, 12.4F)
                    .allFaces((direction, face) -> face.texture("#core").uvs(0.0F, 0.0F, 16.0F, 16.0F))
                .end();
        p.simpleBlockItem(block, inv);

        MultiPartBlockStateBuilder mp = p.getMultipartBuilder(block);
        mp.part().modelFile(core).addModel().end();
        mp.part().modelFile(arm).addModel().condition(BlockCableSC.NORTH, true).end();
        mp.part().modelFile(arm).rotationY(90).addModel().condition(BlockCableSC.EAST, true).end();
        mp.part().modelFile(arm).rotationY(180).addModel().condition(BlockCableSC.SOUTH, true).end();
        mp.part().modelFile(arm).rotationY(270).addModel().condition(BlockCableSC.WEST, true).end();
        mp.part().modelFile(arm).rotationX(270).addModel().condition(BlockCableSC.UP, true).end();
        mp.part().modelFile(arm).rotationX(90).addModel().condition(BlockCableSC.DOWN, true).end();
    }

    public static void registerItemModels(ItemModelProvider p) {
        // 1. Extra 7 cable items use 3D *_inventory block models generated in registerConduitCable

        // 2. Link card & Entangled crystals
        p.basicItem(SCContent2.LINK_CARD.get());
        p.basicItem(SCContent2.ENTANGLED_CRYSTAL.get());

        ItemModelBuilder half2 = p.withExistingParent("entangled_half_2", p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("item/entangled_half2"));
        p.withExistingParent("entangled_half", p.mcLoc("item/generated"))
                .texture("layer0", p.modLoc("item/entangled_half1"))
                .override()
                    .predicate(p.modLoc("half_no"), 2.0F)
                    .model(half2)
                .end();

        // 3. Converter modules (textures: converter_amplifier, converter_efficiency, converter_card_*)
        for (ItemConverterModuleSC.Kind kind : ItemConverterModuleSC.Kind.values()) {
            p.withExistingParent(kind.id(), p.mcLoc("item/generated"))
                    .texture("layer0", p.modLoc("item/converter_" + kind.shortKey()));
        }

        // 4. 7 Portable Batteries with 5 charge steps (0..4) + active mode lamp overlay
        ResourceLocation chargeProp = p.modLoc("charge_step");
        ResourceLocation activeProp = p.modLoc("mode_active");
        ResourceLocation lampTex = p.modLoc("item/battery_lamp");

        for (BatteryTier bt : BatteryTier.values()) {
            String baseId = bt.id(); // e.g. battery_lv
            ItemModelBuilder baseModel = p.withExistingParent(baseId, p.mcLoc("item/generated"))
                    .texture("layer0", p.modLoc("item/" + baseId + "_0"));

            for (int step = 0; step <= 4; step++) {
                ResourceLocation stepTex = p.modLoc("item/" + baseId + "_" + step);
                if (step > 0) {
                    ItemModelBuilder stepOff = p.withExistingParent(
                            baseId + "_step_" + step,
                            p.mcLoc("item/generated")
                    ).texture("layer0", stepTex);
                    baseModel.override()
                            .predicate(chargeProp, step)
                            .predicate(activeProp, 0.0F)
                            .model(stepOff)
                            .end();
                }
                if (step > 0) {
                    ItemModelBuilder stepOn = p.withExistingParent(
                            baseId + "_step_" + step + "_on",
                            p.mcLoc("item/generated")
                    ).texture("layer0", stepTex).texture("layer1", lampTex);
                    baseModel.override()
                            .predicate(chargeProp, step)
                            .predicate(activeProp, 1.0F)
                            .model(stepOn)
                            .end();
                }
            }
        }
    }
}
