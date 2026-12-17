package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.SiliconAgeMod;
import com.sc.init.SCContent10;
import com.sc.substrate.SettlementEconomyAndSquadsSC;
import com.sc.substrate.SettlementEconomyAndSquadsSC.TradeOffer;
import com.sc.substrate.SubstrateEntitiesSC;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class SubstrateEntityRenderersSC {
    private static final ModelLayerLocation HUMANOID_2X1 = layer("substrate_humanoid_2x1");
    private static final ModelLayerLocation HUMANOID_1X1 = layer("substrate_humanoid_1x1");
    private static final ModelLayerLocation COMPACT_2X1 = layer("substrate_compact_2x1");
    private static final ModelLayerLocation COMPACT_1X1 = layer("substrate_compact_1x1");

    private SubstrateEntityRenderersSC() {
    }

    private static ModelLayerLocation layer(String path) {
        return new ModelLayerLocation(SiliconAgeMod.id(path), "main");
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(HUMANOID_2X1, () -> LayerDefinition.create(
                HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F), 64, 32));
        event.registerLayerDefinition(HUMANOID_1X1, () -> LayerDefinition.create(
                HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F), 64, 64));
        event.registerLayerDefinition(COMPACT_2X1, () -> compactLayer(32));
        event.registerLayerDefinition(COMPACT_1X1, () -> compactLayer(64));
    }

    private static LayerDefinition compactLayer(int textureHeight) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-5.0F, 8.0F, -5.0F, 10.0F, 10.0F, 10.0F),
                PartPose.ZERO);
        mesh.getRoot().addOrReplaceChild("core",
                CubeListBuilder.create().texOffs(0, 20)
                        .addBox(-3.0F, 18.0F, -3.0F, 6.0F, 4.0F, 6.0F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, textureHeight);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        SCContent10.ENTITIES.forEach((kind, holder) -> {
            switch (kind) {
                case REPAIR_DRONE, NANITE, SENTRY_DRONE, MIMIC, LEECH,
                        STRIDER, SCRAPPER, WAFER_CRAB, CONTAINMENT_COIL ->
                        event.registerEntityRenderer(holder.get(),
                                context -> new CompactRenderer(context, kind));
                default -> event.registerEntityRenderer(holder.get(),
                        context -> new SubstrateHumanoidRenderer(context, kind));
            }
        });
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(SCContent10.TUNER_TRADE_MENU.get(), TunerTradeScreen::new);
    }

    private static final class SubstrateHumanoidRenderer
            extends HumanoidMobRenderer<Mob, HumanoidModel<Mob>> {
        private final ResourceLocation texture;
        private final float scaleFactor;

        private SubstrateHumanoidRenderer(EntityRendererProvider.Context context,
                                          SubstrateMobKind kind) {
            super(context, new HumanoidModel<>(context.bakeLayer(
                    kind.twoByOneUv() ? HUMANOID_2X1 : HUMANOID_1X1)), 0.5F);
            texture = SiliconAgeMod.id(kind.texturePath());
            scaleFactor = switch (kind) {
                case COLOSSUS, BREAKDOWN_WARDEN -> 1.5F;
                case EXECUTIONER, WARLORD, SENTINEL -> 1.05F;
                default -> 1.0F;
            };
            addLayer(new HumanoidArmorLayer<>(this,
                    new HumanoidModel<Mob>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                    new HumanoidModel<Mob>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                    context.getModelManager()));
        }

        @Override
        public ResourceLocation getTextureLocation(Mob entity) {
            if (entity instanceof SubstrateEntitiesSC.SettlementTunerEntitySC t) {
                return SiliconAgeMod.id(t.getProfession().texturePath());
            }
            if (entity instanceof SubstrateEntitiesSC.SettlementWardenEntitySC w) {
                return SiliconAgeMod.id(w.getRank().texturePath());
            }
            return texture;
        }

        @Override
        protected void scale(Mob entity, PoseStack pose, float partialTick) {
            pose.scale(scaleFactor, scaleFactor, scaleFactor);
        }
    }

    private static final class CompactSubstrateModel extends EntityModel<Mob> {
        private final ModelPart root;

        private CompactSubstrateModel(ModelPart root) {
            this.root = root;
        }

        @Override
        public void setupAnim(Mob entity, float limbSwing, float limbSwingAmount,
                              float ageInTicks, float netHeadYaw, float headPitch) {
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer vertices,
                                   int light, int overlay, int color) {
            root.render(pose, vertices, light, overlay, color);
        }
    }

    private static final class CompactRenderer extends MobRenderer<Mob, CompactSubstrateModel> {
        private final ResourceLocation texture;

        private CompactRenderer(EntityRendererProvider.Context context, SubstrateMobKind kind) {
            super(context, new CompactSubstrateModel(context.bakeLayer(
                    kind.twoByOneUv() ? COMPACT_2X1 : COMPACT_1X1)), kind.width() * 0.45F);
            texture = SiliconAgeMod.id(kind.texturePath());
        }

        @Override
        public ResourceLocation getTextureLocation(Mob entity) {
            return texture;
        }
    }

    public static class TunerTradeScreen
            extends AbstractContainerScreen<SettlementEconomyAndSquadsSC.TunerTradeMenu> {
        private static final int BORDER = 0xFF28B8C8;
        private static final int TEXT = 0xFFB4F7FF;
        private static final int BACKGROUND = 0xEE08151C;
        private final Button[] trades = new Button[6];
        private List<List<ItemStack>> offers = List.of();

        public TunerTradeScreen(SettlementEconomyAndSquadsSC.TunerTradeMenu menu,
                                Inventory inventory, Component title) {
            super(menu, inventory, Component.translatable(menu.getProfession().langKey()));
            imageWidth = 176;
            imageHeight = 190;
            inventoryLabelY = 96;
        }

        @Override
        protected void init() {
            super.init();
            for (int i = 0; i < trades.length; i++) {
                int idx = i;
                trades[i] = addRenderableWidget(Button.builder(Component.literal(">"),
                        btn -> sendButton(idx))
                        .bounds(leftPos + 65 + i % 2 * 83,
                                topPos + 20 + i / 2 * 19, 17, 18).build());
            }
            addRenderableWidget(Button.builder(Component.translatable("sc.trade.tab.contracts"),
                    btn -> sendButton(100))
                    .bounds(leftPos + 91, topPos + 78, 77, 16).build());
            refreshOffers();
        }

        private void sendButton(int idx) {
            if (minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, idx);
            }
        }

        @Override
        protected void containerTick() {
            super.containerTick();
            refreshOffers();
        }

        private void refreshOffers() {
            List<List<ItemStack>> result = new ArrayList<>();
            for (TradeOffer offer : menu.getOffers()) {
                if (result.size() == 6) break;
                List<ItemStack> stacks = new ArrayList<>(3);
                ItemStack a = offer.costA().get();
                ItemStack b = offer.costB().get();
                ItemStack out = offer.result().get();
                if (!a.isEmpty()) stacks.add(a);
                if (!b.isEmpty()) stacks.add(b);
                if (!out.isEmpty()) stacks.add(out);
                result.add(stacks);
            }
            offers = result;
            for (int i = 0; i < trades.length; i++) {
                trades[i].visible = i < offers.size();
            }
        }

        @Override
        protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
            int x = leftPos;
            int y = topPos;
            g.fill(x, y, x + imageWidth, y + imageHeight, BACKGROUND);
            g.renderOutline(x, y, imageWidth, imageHeight, BORDER);
            g.fill(x + 5, y + 17, x + 171, y + 18, BORDER);
            for (var slot : menu.slots) {
                g.fill(x + slot.x - 1, y + slot.y - 1,
                        x + slot.x + 17, y + slot.y + 17, 0x99305C68);
                g.fill(x + slot.x, y + slot.y,
                        x + slot.x + 16, y + slot.y + 16, 0xFF0B202A);
            }
            for (int i = 0; i < offers.size(); i++) {
                int ox = x + 7 + i % 2 * 83;
                int oy = y + 21 + i / 2 * 19;
                g.fill(ox - 1, oy - 1, ox + 57, oy + 17, 0xAA103340);
                List<ItemStack> stacks = offers.get(i);
                for (int j = 0; j < Math.min(3, stacks.size()); j++) {
                    ItemStack stack = stacks.get(j);
                    int sx = ox + j * 19;
                    g.renderItem(stack, sx, oy);
                    g.renderItemDecorations(font, stack, sx, oy);
                }
            }
        }

        @Override
        protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
            g.drawString(font, title, 7, 6, TEXT, false);
            g.drawString(font, "Trust: " + menu.getSyncedTrust(), 7, 82, TEXT, false);
            g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, TEXT, false);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            renderTooltip(g, mouseX, mouseY);
        }
    }
}
