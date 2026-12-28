package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.SiliconAgeMod;
import com.sc.client.gui.GuiBigSC;
import com.sc.client.gui.GuiHoloSC;
import com.sc.client.gui.TextFitSC;
import com.sc.init.SCContent10;
import com.sc.substrate.SettlementEconomyAndSquadsSC;
import com.sc.substrate.SettlementEconomyAndSquadsSC.TradeOffer;
import com.sc.substrate.SubstrateEntitiesSC;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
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
            addLayer(new ArmorModelAndRendererSC.ArmorGlowLayerSC<>(this));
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
        private static final int W = 258;
        private static final int H = 224;
        private static final int LIST_X = 8;
        private static final int LIST_Y = 22;
        private static final int LIST_W = 242;
        private static final int LIST_H = 100;
        private static final int VISIBLE_ROWS = 4;
        private static final int COLS = 2;
        private static final int CARD_W = 113;
        private static final int CARD_H = 22;

        private List<TradeOffer> offers = List.of();
        private int scrollRow = 0;

        public TunerTradeScreen(SettlementEconomyAndSquadsSC.TunerTradeMenu menu,
                                Inventory inventory, Component title) {
            super(menu, inventory, Component.translatable(menu.getProfession().langKey()));
            imageWidth = W;
            imageHeight = H;
        }

        @Override
        protected void init() {
            super.init();
            offers = menu.getOffers();
            clampScroll();
        }

        @Override
        protected void containerTick() {
            super.containerTick();
            offers = menu.getOffers();
            clampScroll();
        }

        private int totalRows() {
            return (offers.size() + COLS - 1) / COLS;
        }

        private int maxScrollRow() {
            return Math.max(0, totalRows() - VISIBLE_ROWS);
        }

        private void clampScroll() {
            scrollRow = Math.clamp(scrollRow, 0, maxScrollRow());
        }

        private void sendButton(int idx) {
            if (minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, idx);
            }
        }

        private static String trustRankRu(int t) {
            if (t >= 250) return "Свой";
            if (t >= 100) return "Почётный";
            if (t >= 25) return "Партнёр";
            if (t >= 10) return "Знакомый";
            if (t >= 0) return "Чужак";
            return "Нарушитель";
        }

        @Override
        protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
            // Custom Silicon Age dark industrial header & labels rendered in renderBg.
        }

        @Override
        protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
            int x = leftPos;
            int y = topPos;
            int rx = mouseX - x;
            int ry = mouseY - y;
            int trust = menu.getSyncedTrust();

            // Silicon Age riveted steel chassis + dark inset header
            g.drawManaged(() -> {
                g.fill(x, y, x + W, y + H, 0xFF242D35);
                g.fillGradient(x + 1, y + 1, x + W - 1, y + H - 1, 0xFFA8B5C0, 0xFF84939F);
                g.fill(x + 1, y + 1, x + W - 1, y + 3, 0xFFD8E1E8);
                g.fill(x + 1, y + 3, x + 3, y + H - 3, 0xFFD8E1E8);
                g.fill(x + W - 3, y + 3, x + W - 1, y + H - 1, 0xFF53616D);
                g.fill(x + 3, y + H - 3, x + W - 3, y + H - 1, 0xFF53616D);

                g.fill(x + 4, y + 4, x + W - 4, y + 18, 0xFF1A232C);
                g.fillGradient(x + 5, y + 5, x + W - 5, y + 17, 0xFF202C36, 0xFF344654);

                // Divider above inventory
                g.fill(x + 7, y + 137, x + W - 7, y + 138, 0xFF53616D);
                g.fill(x + 7, y + 138, x + W - 7, y + 139, 0xFFD8E1E8);

                for (var slot : menu.slots) {
                    int sx = x + slot.x;
                    int sy = y + slot.y;
                    g.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xFF53616D);
                    g.fill(sx, sy, sx + 17, sy + 17, 0xFFD8E1E8);
                    g.fill(sx, sy, sx + 16, sy + 16, 0xFF8B98A4);
                }
            });

            TextFitSC.draw(g, font, title.getString(), x + 9, y + 7, 130, 0xFFEAF8FF);
            String trustStr = "Доверие: " + trust + " (" + trustRankRu(trust) + ")";
            TextFitSC.draw(g, font, trustStr, x + W - 114, y + 7, 108, trust >= 0 ? 0xFF6EF090 : 0xFFFF6860);

            // Recessed Holo Trade List
            GuiHoloSC.screen(g, x + LIST_X, y + LIST_Y, LIST_W, LIST_H);

            int startIdx = scrollRow * COLS;
            int maxVis = Math.min(offers.size() - startIdx, VISIBLE_ROWS * COLS);
            for (int slot = 0; slot < maxVis; slot++) {
                int idx = startIdx + slot;
                TradeOffer offer = offers.get(idx);
                int col = slot % COLS;
                int row = slot / COLS;
                int cx = x + LIST_X + 4 + col * (CARD_W + 4);
                int cy = y + LIST_Y + 4 + row * (CARD_H + 2);

                boolean unlocked = trust >= offer.minTrust();
                boolean affordable = unlocked && minecraft != null && minecraft.player != null
                        && SettlementEconomyAndSquadsSC.canAfford(minecraft.player, offer);
                boolean hov = GuiBigSC.isOver(cx - x, cy - y, CARD_W, CARD_H, rx, ry);

                int bd = !unlocked ? 0xFF704224 : (affordable ? (hov ? 0xFF7CFF9E : 0xFF3EA862) : (hov ? 0xFF56B8D4 : 0xFF28485C));
                int bg = !unlocked ? 0xFF1C120E : (affordable ? 0xFF0E2418 : 0xFF0B1924);
                g.fill(cx, cy, cx + CARD_W, cy + CARD_H, bd);
                g.fill(cx + 1, cy + 1, cx + CARD_W - 1, cy + CARD_H - 1, bg);

                ItemStack a = offer.displayCostA();
                ItemStack b = offer.costB().get();
                ItemStack out = offer.result().get();

                int iy = cy + 3;
                g.renderItem(a, cx + 3, iy);
                g.renderItemDecorations(font, a, cx + 3, iy);
                if (!b.isEmpty()) {
                    g.renderItem(b, cx + 21, iy);
                    g.renderItemDecorations(font, b, cx + 21, iy);
                }

                // Arrow "->"
                int arrowX = b.isEmpty() ? cx + 25 : cx + 41;
                TextFitSC.draw(g, font, "->", arrowX, cy + 7, 14, unlocked ? 0xFF7AD8F5 : 0xFF996644);

                int outX = b.isEmpty() ? cx + 40 : cx + 54;
                g.renderItem(out, outX, iy);
                g.renderItemDecorations(font, out, outX, iy);

                // Action chip on right of card
                int btnX = cx + CARD_W - 36;
                int btnBg = !unlocked ? 0xFF422216 : (affordable ? (hov ? 0xFF2D7A44 : 0xFF1F5A32) : 0xFF192A38);
                g.fill(btnX, cy + 3, cx + CARD_W - 3, cy + CARD_H - 3, btnBg);
                String lbl = !unlocked ? ("" + offer.minTrust() + "д") : "Обмен";
                int lblCol = !unlocked ? 0xFFFFB060 : (affordable ? 0xFFE8FFEC : 0xFF7D95A8);
                TextFitSC.drawCentered(g, font, lbl, btnX + 16, cy + 7, 31, lblCol);
            }

            // Bottom control strip: Scroll buttons + Contract button
            int barY = LIST_Y + LIST_H + 2;
            boolean canUp = scrollRow > 0;
            boolean canDown = scrollRow < maxScrollRow();
            drawMiniBtn(g, x + 8, y + barY, 16, 12, canUp && GuiBigSC.isOver(8, barY, 16, 12, rx, ry), canUp, "^");
            drawMiniBtn(g, x + 26, y + barY, 16, 12, canDown && GuiBigSC.isOver(26, barY, 16, 12, rx, ry), canDown, "v");
            String pageStr = offers.isEmpty() ? "0/0"
                    : ((startIdx + 1) + "-" + Math.min(offers.size(), startIdx + VISIBLE_ROWS * COLS) + " / " + offers.size());
            TextFitSC.draw(g, font, pageStr, x + 46, y + barY + 2, 54, 0xFF1B2B38);

            boolean hovContract = GuiBigSC.isOver(106, barY, 144, 12, rx, ry);
            drawMiniBtn(g, x + 106, y + barY, 144, 12, hovContract, true, "Контракт: ренегаты (+15 Доверия)");
        }

        private void drawMiniBtn(GuiGraphics g, int x, int y, int w, int h, boolean hov, boolean enabled, String text) {
            int bd = !enabled ? 0xFF444E58 : (hov ? 0xFF56EEFF : 0xFF223444);
            int top = !enabled ? 0xFF5C6670 : (hov ? 0xFF2B4B62 : 0xFF1E3546);
            int bot = !enabled ? 0xFF4A535C : (hov ? 0xFF1D3648 : 0xFF142432);
            g.fill(x, y, x + w, y + h, bd);
            g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, top, bot);
            TextFitSC.drawCentered(g, font, text, x + w / 2, y + 2, w - 4, enabled ? 0xFFEAF8FF : 0xFF9AA8B4);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            if (maxScrollRow() > 0 && scrollY != 0.0) {
                scrollRow = Math.clamp(scrollRow + (scrollY > 0 ? -1 : 1), 0, maxScrollRow());
                return true;
            }
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 0) {
                double rx = mouseX - leftPos;
                double ry = mouseY - topPos;
                int barY = LIST_Y + LIST_H + 2;
                if (GuiBigSC.isOver(8, barY, 16, 12, rx, ry) && scrollRow > 0) {
                    scrollRow--;
                    return true;
                }
                if (GuiBigSC.isOver(26, barY, 16, 12, rx, ry) && scrollRow < maxScrollRow()) {
                    scrollRow++;
                    return true;
                }
                if (GuiBigSC.isOver(106, barY, 144, 12, rx, ry)) {
                    sendButton(SettlementEconomyAndSquadsSC.TunerTradeMenu.BTN_CONTRACT);
                    return true;
                }
                int startIdx = scrollRow * COLS;
                int maxVis = Math.min(offers.size() - startIdx, VISIBLE_ROWS * COLS);
                for (int slot = 0; slot < maxVis; slot++) {
                    int col = slot % COLS;
                    int row = slot / COLS;
                    int cx = LIST_X + 4 + col * (CARD_W + 4);
                    int cy = LIST_Y + 4 + row * (CARD_H + 2);
                    if (GuiBigSC.isOver(cx, cy, CARD_W, CARD_H, rx, ry)) {
                        sendButton(startIdx + slot);
                        return true;
                    }
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);

            double rx = mouseX - leftPos;
            double ry = mouseY - topPos;
            int startIdx = scrollRow * COLS;
            int maxVis = Math.min(offers.size() - startIdx, VISIBLE_ROWS * COLS);
            for (int slot = 0; slot < maxVis; slot++) {
                int idx = startIdx + slot;
                TradeOffer offer = offers.get(idx);
                int col = slot % COLS;
                int row = slot / COLS;
                int cx = LIST_X + 4 + col * (CARD_W + 4);
                int cy = LIST_Y + 4 + row * (CARD_H + 2);
                if (!GuiBigSC.isOver(cx, cy, CARD_W, CARD_H, rx, ry)) continue;

                ItemStack a = offer.displayCostA();
                ItemStack b = offer.costB().get();
                ItemStack out = offer.result().get();
                int outX = b.isEmpty() ? cx + 40 : cx + 54;

                if (GuiBigSC.isOver(cx + 3, cy + 3, 16, 16, rx, ry) && !a.isEmpty()) {
                    g.renderTooltip(font, a, mouseX, mouseY);
                    return;
                }
                if (!b.isEmpty() && GuiBigSC.isOver(cx + 21, cy + 3, 16, 16, rx, ry)) {
                    g.renderTooltip(font, b, mouseX, mouseY);
                    return;
                }
                if (GuiBigSC.isOver(outX, cy + 3, 16, 16, rx, ry) && !out.isEmpty()) {
                    g.renderTooltip(font, out, mouseX, mouseY);
                    return;
                }

                List<Component> lines = new ArrayList<>();
                lines.add(out.getHoverName().copy().withStyle(ChatFormatting.AQUA));
                if (offer.costATag() != null) {
                    lines.add(Component.literal("Принимает любой предмет тега #" + offer.costATag().location()
                            + " (" + offer.costACount() + " шт.)").withStyle(ChatFormatting.GRAY));
                }
                int trust = menu.getSyncedTrust();
                if (trust < offer.minTrust()) {
                    lines.add(Component.literal("Требуется Доверие: " + offer.minTrust()).withStyle(ChatFormatting.RED));
                } else {
                    lines.add(Component.literal("Клик по карточке — обменять (+" + offer.trustGain() + " Доверия)")
                            .withStyle(ChatFormatting.GREEN));
                }
                g.renderComponentTooltip(font, lines, mouseX, mouseY);
                return;
            }
            renderTooltip(g, mouseX, mouseY);
        }
    }
}
