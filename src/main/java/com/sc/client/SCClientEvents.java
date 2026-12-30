package com.sc.client;

import com.sc.SiliconAgeMod;
import com.sc.client.gui.ConduitBundleScreen;
import com.sc.client.gui.CreativeFluidGeneratorScreen;
import com.sc.client.gui.CrusherScreen;
import com.sc.client.gui.EnergyBankScreen;
import com.sc.client.gui.EnergyConverterScreen;
import com.sc.client.gui.EnergyStorageScreen;
import com.sc.client.gui.GeneratorScreen;
import com.sc.client.gui.MachineScreen;
import com.sc.client.gui.SolidFuelGeneratorScreen;
import com.sc.client.gui.TransformerScreen;
import com.sc.client.gui.WirelessScreen;
import com.sc.client.render.ArmorModelAndRendererSC;
import com.sc.client.render.ConduitBundleRendererSC;
import com.sc.client.render.EmpFxRendererSC;
import com.sc.client.render.EmpGunRendererSC;
import com.sc.client.render.EnergyArrowRendererSC;
import com.sc.client.render.EnergyBladeRendererSC;
import com.sc.client.render.EnergyBowRendererSC;
import com.sc.client.render.FactoryCtmModelSC;
import com.sc.client.render.FactoryStructureRendererSC;
import com.sc.client.render.FieldRendererSC;
import com.sc.client.render.QuarryRendererSC;
import com.sc.client.render.TankRendererSC;
import com.sc.client.render.BridgeCtmModelSC;
import com.sc.client.render.BridgeRendererSC;
import com.sc.client.render.BridgeVortexRendererSC;
import com.sc.client.render.ClientMultiblockRegistrySC;
import com.sc.client.render.EnergyBankCtmModelSC;
import com.sc.client.render.EnergyBankRendererSC;
import com.sc.client.render.TokamakCtmModelSC;
import com.sc.client.render.TokamakRendererSC;
import com.sc.client.render.TokamakXvCtmModelSC;
import com.sc.client.render.TransformerModelSC;
import com.sc.client.render.WorkZoneRendererSC;
import com.sc.energy.GeneratorType;
import com.sc.init.SCContent5;
import com.sc.init.SCContent6;
import com.sc.init.SCContent8;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.init.SCContent0;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.init.SCContent4;
import com.sc.item.ItemBatterySC;
import com.sc.item.ItemEntangledCrystalSC;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class SCClientEvents {

    private SCClientEvents() {
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(
                SCContent0.SOLID_FUEL_MENU.get(),
                SolidFuelGeneratorScreen::new
        );

        event.register(
                SCContent0.CRUSHER_MENU.get(),
                CrusherScreen::new
        );

        event.register(
                SCContent2.ENERGY_STORAGE_MENU.get(),
                EnergyStorageScreen::new
        );

        event.register(
                SCContent2.ENERGY_BANK_MENU.get(),
                EnergyBankScreen::new
        );

        event.register(
                SCContent2.WIRELESS_MENU.get(),
                WirelessScreen::new
        );

        event.register(
                SCContent2.ENERGY_CONVERTER_MENU.get(),
                EnergyConverterScreen::new
        );

        event.register(
                SCContent2.TRANSFORMER_MENU.get(),
                TransformerScreen::new
        );

        event.register(
                SCContent3.CONDUIT_BUNDLE_MENU.get(),
                ConduitBundleScreen::new
        );

        event.register(
                SCContent3.CREATIVE_FLUID_GENERATOR_MENU.get(),
                CreativeFluidGeneratorScreen::new
        );

        event.register(
                SCContent4.MACHINE_MENU.get(),
                MachineScreen::new
        );

        event.register(
                SCContent4.GENERATOR_MENU.get(),
                GeneratorScreen::new
        );

        event.register(
                com.sc.init.SCContent5.FIELD_GENERATOR_MENU.get(),
                com.sc.client.gui.Phase5ScreensSC.FieldGeneratorScreen::new
        );
        event.register(
                com.sc.init.SCContent5.REPLICATOR_MENU.get(),
                com.sc.client.gui.Phase5ScreensSC.ReplicatorScreen::new
        );
        event.register(
                com.sc.init.SCContent5.FARM_MENU.get(),
                com.sc.client.gui.Phase5ScreensSC.FarmScreen::new
        );
        event.register(
                com.sc.init.SCContent5.QUARRY_MENU.get(),
                com.sc.client.gui.Phase5ScreensSC.QuarryScreen::new
        );
        event.register(
                com.sc.init.SCContent6.FACTORY_MENU.get(),
                com.sc.client.gui.FactoryScreen::new
        );
        event.register(
                com.sc.init.SCContent7.ARMOR_STATION_MENU.get(),
                com.sc.client.gui.Phase7ScreensSC.ArmorStationScreen::new
        );
        event.register(
                com.sc.init.SCContent7.SINGULAR_STATION_MENU.get(),
                com.sc.client.gui.Phase7ScreensSC.SingularStationScreen::new
        );
        event.register(
                com.sc.init.SCContent8.BRIDGE_MENU.get(),
                com.sc.client.gui.BridgeControllerScreen::new
        );
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
                SCContent0.TANK_BE.get(),
                TankRendererSC::new
        );
        event.registerBlockEntityRenderer(
                SCContent3.CONDUIT_BUNDLE_BE.get(),
                ConduitBundleRendererSC::new
        );
        event.registerBlockEntityRenderer(
                SCContent5.FARM_BE.get(),
                WorkZoneRendererSC::forFarm
        );
        event.registerBlockEntityRenderer(
                SCContent4.MACHINE_BE.get(),
                WorkZoneRendererSC::forMachine
        );
        event.registerBlockEntityRenderer(
                SCContent5.QUARRY_BE.get(),
                QuarryRendererSC::new
        );
        event.registerBlockEntityRenderer(
                SCContent5.FIELD_GENERATOR_BE.get(),
                FieldRendererSC::new
        );
        event.registerBlockEntityRenderer(
                SCContent6.FACTORY_CONTROLLER_BE.get(),
                FactoryStructureRendererSC::new
        );
        event.registerBlockEntityRenderer(
                SCContent4.GENERATOR_BE.get(),
                TokamakRendererSC::new
        );
        event.registerBlockEntityRenderer(
                SCContent2.ENERGY_BANK_CONTROLLER_BE.get(),
                EnergyBankRendererSC::new
        );
        event.registerBlockEntityRenderer(
                SCContent8.BRIDGE_CONTROLLER_BE.get(),
                BridgeRendererSC::new
        );
        event.registerBlockEntityRenderer(
                SCContent8.BRIDGE_VORTEX_BE.get(),
                BridgeVortexRendererSC::new
        );
        event.registerBlockEntityRenderer(
                com.sc.init.SCContent9.SETTLEMENT_CORE_BE.get(),
                FieldRendererSC.SettlementCoreRenderer::new
        );
        event.registerEntityRenderer(
                com.sc.init.SCContent7.ENERGY_ARROW.get(),
                EnergyArrowRendererSC::new
        );
    }

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        ArmorModelAndRendererSC.onRegisterLayerDefinitions(event);
    }

    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        ArmorModelAndRendererSC.onRegisterClientExtensions(event);
        net.neoforged.neoforge.client.extensions.common.IClientItemExtensions empExt =
                new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                    @Override
                    public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                        return EmpGunRendererSC.getInstance();
                    }
                };
        event.registerItem(empExt, com.sc.init.SCContent7.EMP_GUN.get(), com.sc.init.SCContent7.EMP_GUN_M.get());

        net.neoforged.neoforge.client.extensions.common.IClientItemExtensions bowExt =
                new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                    @Override
                    public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                        return EnergyBowRendererSC.getInstance();
                    }
                };
        for (var bow : com.sc.init.SCContent7.BOWS.values()) {
            event.registerItem(bowExt, bow.get());
        }

        net.neoforged.neoforge.client.extensions.common.IClientItemExtensions bladeExt =
                new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                    @Override
                    public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                        return EnergyBladeRendererSC.getInstance();
                    }
                };
        for (var blade : com.sc.init.SCContent7.BLADES.values()) {
            event.registerItem(bladeExt, blade.get());
        }

        net.neoforged.neoforge.client.extensions.common.IClientItemExtensions greatswordExt =
                new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                    @Override
                    public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                        return com.sc.client.render.EnergyGreatswordRendererSC.getInstance();
                    }
                };
        for (var gs : com.sc.init.SCContent7.GREATSWORDS.values()) {
            event.registerItem(greatswordExt, gs.get());
        }

        net.neoforged.neoforge.client.extensions.common.IClientItemExtensions drillExt =
                new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                    @Override
                    public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                        return com.sc.client.render.EnergyDrillRendererSC.getInstance();
                    }
                };
        for (var drill : com.sc.init.SCContent7.DRILLS.values()) {
            event.registerItem(drillExt, drill.get());
        }

        net.neoforged.neoforge.client.extensions.common.IClientItemExtensions sawExt =
                new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                    @Override
                    public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                        return com.sc.client.render.EnergySawRendererSC.getInstance();
                    }
                };
        for (var saw : com.sc.init.SCContent7.SAWS.values()) {
            event.registerItem(sawExt, saw.get());
        }
    }

    @SubscribeEvent
    public static void addEntityLayers(EntityRenderersEvent.AddLayers event) {
        ArmorModelAndRendererSC.onAddLayers(event);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        EmpFxRendererSC.installHandler();
        ClientMultiblockRegistrySC.installHooks();
        event.enqueueWork(() -> {
            ResourceLocation chargeProp = ResourceLocation.fromNamespaceAndPath(
                    SiliconAgeMod.MODID, "charge_step"
            );
            ResourceLocation activeProp = ResourceLocation.fromNamespaceAndPath(
                    SiliconAgeMod.MODID, "mode_active"
            );
            for (var bat : SCContent2.BATTERIES.values()) {
                ItemProperties.register(
                        bat.get(),
                        chargeProp,
                        (stack, level, entity, seed) -> ItemBatterySC.getChargeStep(stack)
                );
                ItemProperties.register(
                        bat.get(),
                        activeProp,
                        (stack, level, entity, seed) -> ItemBatterySC.isModeActive(stack) ? 1.0F : 0.0F
                );
            }

            ItemProperties.register(
                    SCContent2.ENTANGLED_HALF.get(),
                    ResourceLocation.fromNamespaceAndPath(SiliconAgeMod.MODID, "half_no"),
                    (stack, level, entity, seed) -> ItemEntangledCrystalSC.halfOf(stack) == 2 ? 2.0F : 1.0F
            );

            ResourceLocation bladeActive = SiliconAgeMod.id("blade_active");
            for (var blade : com.sc.init.SCContent7.BLADES.values()) {
                ItemProperties.register(
                        blade.get(),
                        bladeActive,
                        (stack, level, entity, seed) ->
                                com.sc.item.PoweredCombatToolsSC.ItemBladeSC.isActive(stack) ? 1.0F : 0.0F
                );
            }
            for (var gs : com.sc.init.SCContent7.GREATSWORDS.values()) {
                ItemProperties.register(
                        gs.get(),
                        bladeActive,
                        (stack, level, entity, seed) ->
                                com.sc.item.PoweredCombatToolsSC.ItemBladeSC.isActive(stack) ? 1.0F : 0.0F
                );
            }

            ResourceLocation blockingProp = ResourceLocation.withDefaultNamespace("blocking");
            for (var shield : com.sc.init.SCContent7.SHIELDS.values()) {
                ItemProperties.register(
                        shield.get(),
                        blockingProp,
                        (stack, level, entity, seed) ->
                                entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F : 0.0F
                );
            }

            ResourceLocation singularSchemeProp = SiliconAgeMod.id("singular_scheme");
            var singMap = com.sc.init.SCContent7.ARMOR_PIECES.get(com.sc.equipment.ArmorSuit.SINGULAR);
            if (singMap != null) {
                for (var holder : singMap.values()) {
                    ItemProperties.register(
                            holder.get(),
                            singularSchemeProp,
                            (stack, level, entity, seed) ->
                                    com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.getScheme(stack).ordinal()
                    );
                }
            }

            ItemProperties.register(
                    com.sc.init.SCContent9.JOURNAL_SC.get(),
                    SiliconAgeMod.id("journal_12"),
                    (stack, level, entity, seed) ->
                            com.sc.substrate.SubstrateBlocksAndItemsSC.ItemJournalSC.getJournalNo(stack) == 12
                                    ? 1.0F : 0.0F
            );
        });
    }

    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        // CTM architectures are authored per-plant: MV ORES (V3), HV ORES_ADV (V3 HV), HV CHEMISTRY (V2), EV CHEMISTRY_ADV (V3), HV ELECTRONICS (V1), EV ELECTRONICS_ADV (V2).
        for (PlantKind kind : new PlantKind[]{PlantKind.ORES, PlantKind.ORES_ADV, PlantKind.CHEMISTRY,
                PlantKind.CHEMISTRY_ADV, PlantKind.ELECTRONICS, PlantKind.ELECTRONICS_ADV}) {
            for (PlantPartKind part : new PlantPartKind[]{PlantPartKind.CASING, PlantPartKind.CONTROLLER}) {
                var holder = SCContent6.plantBlock(kind, part);
                if (holder == null) continue;
                var block = holder.get();
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                    var existing = models.get(loc);
                    if (existing != null) {
                        models.put(loc, new FactoryCtmModelSC(existing, kind, part));
                    }
                }
            }
        }
        // #7 Tokamak (QV, 3x1x3) Variant 4 CTM: central tokamak + 8 tokamak_coil blocks
        var tokBlock = SCContent4.generatorBlock(GeneratorType.TOKAMAK).get();
        for (var state : tokBlock.getStateDefinition().getPossibleStates()) {
            var loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
            var existing = models.get(loc);
            if (existing != null) {
                models.put(loc, new TokamakCtmModelSC(existing, TokamakCtmModelSC.Role.CORE));
            }
        }
        var coilBlock = SCContent5.TOKAMAK_COIL.get();
        for (var state : coilBlock.getStateDefinition().getPossibleStates()) {
            var loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
            var existing = models.get(loc);
            if (existing != null) {
                models.put(loc, new TokamakCtmModelSC(existing, TokamakCtmModelSC.Role.COIL));
            }
        }
        // #8 Tokamak XV (7x3x7) Variant 2 "Cryo-Station XV" CTM: wraps lead_block & lead_glass only when part of a formed Tokamak XV
        var leadBlock = com.sc.init.SCContent1.LEAD_BLOCK.get();
        for (var state : leadBlock.getStateDefinition().getPossibleStates()) {
            var loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
            var existing = models.get(loc);
            if (existing != null) {
                models.put(loc, new TokamakXvCtmModelSC(existing, TokamakXvCtmModelSC.Role.LEAD_BLOCK));
            }
        }
        var leadGlass = com.sc.init.SCContent1.LEAD_GLASS.get();
        for (var state : leadGlass.getStateDefinition().getPossibleStates()) {
            var loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
            var existing = models.get(loc);
            if (existing != null) {
                models.put(loc, new TokamakXvCtmModelSC(existing, TokamakXvCtmModelSC.Role.LEAD_GLASS));
            }
        }
        // Hide inner Singular Reactor core & 16 Gravity Coils when ignition is active (replaced by 3D stabilizers & black hole)
        for (var block : new net.minecraft.world.level.block.Block[]{
                SCContent4.generatorBlock(GeneratorType.SINGULAR_REACTOR).get(),
                SCContent5.GRAVITY_COIL.get()
        }) {
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                var existing = models.get(loc);
                if (existing != null) {
                    models.put(loc, new TokamakXvCtmModelSC(existing, TokamakXvCtmModelSC.Role.SINGULAR_INTERIOR));
                }
            }
        }
        // #10 Energy Bank (3x3x3, 5x5x5, 7x7x7) Variant C CTM: titanium frame, seamless glass, hidden interior cells
        wrapEnergyBankBlock(models, SCContent2.ENERGY_BANK_CASING.get(), EnergyBankCtmModelSC.Role.CASING);
        wrapEnergyBankBlock(models, SCContent2.ENERGY_BANK_GLASS.get(), EnergyBankCtmModelSC.Role.GLASS);
        wrapEnergyBankBlock(models, SCContent2.ENERGY_BANK_CELL4.get(), EnergyBankCtmModelSC.Role.CELL);
        wrapEnergyBankBlock(models, SCContent2.ENERGY_BANK_CELL16.get(), EnergyBankCtmModelSC.Role.CELL);

        // #11 Ground Bridge (5x5) & #12 Space Bridge (7x7) Variant 2 green CTM (chained after Singular Reactor on GRAVITY_COIL)
        wrapBridgeBlock(models, SCContent5.GRAVITY_COIL.get(), BridgeCtmModelSC.Role.RING_COIL);
        wrapBridgeBlock(models, SCContent8.BRIDGE_CONTROLLER.get(), BridgeCtmModelSC.Role.PODIUM);
        wrapBridgeBlock(models, SCContent8.BRIDGE_CAPACITOR.get(), BridgeCtmModelSC.Role.PODIUM);
        wrapBridgeBlock(models, SCContent8.BRIDGE_ENERGY_PORT.get(), BridgeCtmModelSC.Role.PODIUM);
        wrapBridgeBlock(models, SCContent8.BRIDGE_GAS_PORT.get(), BridgeCtmModelSC.Role.PODIUM);
        wrapBridgeBlock(models, SCContent8.BRIDGE_RING_COOLER.get(), BridgeCtmModelSC.Role.PODIUM);
        wrapBridgeBlock(models, SCContent8.BRIDGE_NAV_COMPUTER.get(), BridgeCtmModelSC.Role.PODIUM);
        wrapBridgeBlock(models, SCContent8.BRIDGE_MASS_COMPENSATOR.get(), BridgeCtmModelSC.Role.PODIUM);
        wrapBridgeBlock(models, SCContent8.BRIDGE_PORTAL_SHIELD.get(), BridgeCtmModelSC.Role.PODIUM);
        wrapBridgeBlock(models, SCContent8.BRIDGE_FOCUSER.get(), BridgeCtmModelSC.Role.FOCUSER);
        wrapBridgeBlock(models, SCContent8.BRIDGE_VORTEX.get(), BridgeCtmModelSC.Role.VORTEX);

        // 7 Transformers (LV-MV .. XV-SV): per-face dynamic Variant 1 Substation models
        for (var entry : SCContent2.TRANSFORMERS.entrySet()) {
            var block = entry.getValue().get();
            String pairSlug = block.getLowTier().name().toLowerCase(java.util.Locale.ROOT)
                    + block.getHighTier().name().toLowerCase(java.util.Locale.ROOT);
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                var existing = models.get(loc);
                if (existing != null) {
                    models.put(loc, new TransformerModelSC(existing, pairSlug));
                }
            }
        }
    }

    private static void wrapBridgeBlock(
            java.util.Map<net.minecraft.client.resources.model.ModelResourceLocation,
                    net.minecraft.client.resources.model.BakedModel> models,
            net.minecraft.world.level.block.Block block,
            BridgeCtmModelSC.Role role
    ) {
        for (var state : block.getStateDefinition().getPossibleStates()) {
            var loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
            var existing = models.get(loc);
            if (existing != null) {
                models.put(loc, new BridgeCtmModelSC(existing, role));
            }
        }
    }

    private static void wrapEnergyBankBlock(
            java.util.Map<net.minecraft.client.resources.model.ModelResourceLocation,
                    net.minecraft.client.resources.model.BakedModel> models,
            net.minecraft.world.level.block.Block block,
            EnergyBankCtmModelSC.Role role
    ) {
        for (var state : block.getStateDefinition().getPossibleStates()) {
            var loc = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
            var existing = models.get(loc);
            if (existing != null) {
                models.put(loc, new EnergyBankCtmModelSC(existing, role));
            }
        }
    }

    @SubscribeEvent
    public static void registerDimensionEffects(
            net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
        event.register(
                SiliconAgeMod.id("substrate"),
                new net.minecraft.client.renderer.DimensionSpecialEffects(
                        Float.NaN, true,
                        net.minecraft.client.renderer.DimensionSpecialEffects.SkyType.NORMAL,
                        false, false
                ) {
                    @Override
                    public net.minecraft.world.phys.Vec3 getBrightnessDependentFogColor(
                            net.minecraft.world.phys.Vec3 fogColor, float brightness) {
                        return new net.minecraft.world.phys.Vec3(0.045, 0.095, 0.135);
                    }

                    @Override
                    public boolean isFoggyAt(int x, int y) {
                        return false;
                    }
                }
        );
    }
}
