package com.sc.client.gui;

import com.sc.client.ArmorHudAndKeysSC;
import com.sc.client.ArmorHudAndKeysSC.HudLayout;
import com.sc.client.ArmorHudConfigSC;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

/**
 * Interactive full-screen HUD editor:
 * - Drag the live Armor HUD anywhere on screen (left, right, up, down)
 * - Scroll mouse wheel or click [-]/[+] to adjust scale, or click [Авто] for automatic fit
 * - Switch between Full (3D) and Compact styles or toggle HUD visibility
 * - Quick corner presets (СЛ / СП / НЛ / НП) and Reset
 */
public final class HudPositionScreenSC extends Screen {

    private static final int CYAN = 0xFF5CEBFF;
    private static final int AMBER = 0xFFFFC54D;
    private static final int GREEN = 0xFF64FFAC;
    private static final int RED = 0xFFFF697E;
    private static final int DIM = 0xFF839CAB;
    private static final int FRAME = 0xFF28485C;

    private final Screen parent;
    private HudLayout lastLayout;
    private boolean dragging = false;
    private double dragOffsetX;
    private double dragOffsetY;

    // Toolbar dimensions (auto-scaled on small windows)
    private static final int BAR_W = 356;
    private static final int BAR_H = 44;
    private float barScale = 1.0F;
    private int barX, barY;

    public HudPositionScreenSC(Screen parent) {
        super(Component.literal("Настройка позиции и масштаба HUD брони"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void updateBarLayout() {
        barScale = Math.clamp((width - 12.0F) / BAR_W, 0.50F, 1.0F);
        barX = Math.round((width - BAR_W * barScale) * 0.5F);
        // Place toolbar at the bottom unless HUD is parked at the bottom-center
        boolean hudAtBottom = ArmorHudConfigSC.getPosY() > 0.65F;
        barY = hudAtBottom ? 10 : Math.max(8, height - Math.round(BAR_H * barScale) - 10);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Light dim so player sees the actual game world & hotbar clearly
        g.fill(0, 0, width, height, 0x48050B12);

        // Subtle alignment guides (center crosshair & safe margin border)
        g.fill(4, 4, width - 4, 5, 0x33386B82);
        g.fill(4, height - 5, width - 4, height - 4, 0x33386B82);
        g.fill(4, 4, 5, height - 4, 0x33386B82);
        g.fill(width - 5, 4, width - 4, height - 4, 0x33386B82);
        g.fill(width / 2, 4, width / 2 + 1, height - 4, 0x225CEBFF);
        g.fill(4, height / 2, width - 4, height / 2 + 1, 0x225CEBFF);

        Player p = Minecraft.getInstance().player;
        if (p != null) {
            lastLayout = ArmorHudAndKeysSC.renderArmorHud(g, p, width, height, true);
            if (lastLayout != null) {
                int lx = lastLayout.drawX() - 2;
                int ly = lastLayout.drawY() - 2;
                int lw = lastLayout.scaledW() + 4;
                int lh = lastLayout.scaledH() + 4;
                int borderCol = dragging ? AMBER : ArmorHudConfigSC.isVisible() ? CYAN : RED;
                g.fill(lx, ly, lx + lw, ly + 1, borderCol);
                g.fill(lx, ly + lh - 1, lx + lw, ly + lh, borderCol);
                g.fill(lx, ly, lx + 1, ly + lh, borderCol);
                g.fill(lx + lw - 1, ly, lx + lw, ly + lh, borderCol);

                String tag = dragging ? "Перемещение..." : "Тяните мышкой | Колесо: масштаб";
                int tw = font.width(tag) + 8;
                int tx = Math.clamp(lx, 4, Math.max(4, width - tw - 4));
                int ty = ly >= 16 ? ly - 13 : ly + lh + 3;
                g.fill(tx, ty, tx + tw, ty + 11, 0xD00B1622);
                g.drawString(font, tag, tx + 4, ty + 2, dragging ? AMBER : CYAN, false);
            }
        }

        updateBarLayout();
        double bmx = (mouseX - barX) / barScale;
        double bmy = (mouseY - barY) / barScale;

        g.pose().pushPose();
        g.pose().translate(barX, barY, 0.0F);
        g.pose().scale(barScale, barScale, 1.0F);

        g.fill(0, 0, BAR_W, BAR_H, 0xEE101C28);
        g.fill(1, 1, BAR_W - 1, BAR_H - 1, 0xEE09121B);
        g.fill(1, 1, BAR_W - 1, 2, CYAN);

        // Row 1 (y = 5..21): Visibility, Style, Scale [-], Auto/XX%, [+], Done
        boolean vis = ArmorHudConfigSC.isVisible();
        drawBtn(g, 5, 5, 62, 16, vis ? "HUD: ВКЛ" : "HUD: ВЫК", vis ? GREEN : RED,
                GuiBigSC.isOver(5, 5, 62, 16, bmx, bmy));
        drawBtn(g, 71, 5, 84, 16, "Вид: " + ArmorHudConfigSC.styleNameRu(), CYAN,
                GuiBigSC.isOver(71, 5, 84, 16, bmx, bmy));
        drawBtn(g, 159, 5, 18, 16, "-", AMBER, GuiBigSC.isOver(159, 5, 18, 16, bmx, bmy));
        int pct = Math.round((lastLayout != null ? lastLayout.scale() : ArmorHudConfigSC.getManualScale()) * 100.0F);
        String scLabel = ArmorHudConfigSC.isAutoScale() ? ("Авто " + pct + "%") : ("Руч. " + pct + "%");
        drawBtn(g, 180, 5, 66, 16, scLabel, ArmorHudConfigSC.isAutoScale() ? CYAN : AMBER,
                GuiBigSC.isOver(180, 5, 66, 16, bmx, bmy));
        drawBtn(g, 249, 5, 18, 16, "+", AMBER, GuiBigSC.isOver(249, 5, 18, 16, bmx, bmy));
        drawBtn(g, 273, 5, 78, 16, "Готово [Esc]", GREEN, GuiBigSC.isOver(273, 5, 78, 16, bmx, bmy));

        // Row 2 (y = 24..39): Corner presets, arrows, pos readout, reset
        drawBtn(g, 5, 24, 28, 15, "СЛ", CYAN, GuiBigSC.isOver(5, 24, 28, 15, bmx, bmy));
        drawBtn(g, 36, 24, 28, 15, "СП", CYAN, GuiBigSC.isOver(36, 24, 28, 15, bmx, bmy));
        drawBtn(g, 67, 24, 28, 15, "НЛ", CYAN, GuiBigSC.isOver(67, 24, 28, 15, bmx, bmy));
        drawBtn(g, 98, 24, 28, 15, "НП", CYAN, GuiBigSC.isOver(98, 24, 28, 15, bmx, bmy));

        drawBtn(g, 132, 24, 18, 15, "<", 0xFFEAF8FF, GuiBigSC.isOver(132, 24, 18, 15, bmx, bmy));
        drawBtn(g, 153, 24, 18, 15, "^", 0xFFEAF8FF, GuiBigSC.isOver(153, 24, 18, 15, bmx, bmy));
        drawBtn(g, 174, 24, 18, 15, "v", 0xFFEAF8FF, GuiBigSC.isOver(174, 24, 18, 15, bmx, bmy));
        drawBtn(g, 195, 24, 18, 15, ">", 0xFFEAF8FF, GuiBigSC.isOver(195, 24, 18, 15, bmx, bmy));

        String posTxt = "X:" + Math.round(ArmorHudConfigSC.getPosX() * 100.0F) + "% Y:"
                + Math.round(ArmorHudConfigSC.getPosY() * 100.0F) + "%";
        TextFitSC.drawCentered(g, font, posTxt, 250, 28, 66, DIM);

        drawBtn(g, 287, 24, 64, 15, "Сброс", RED, GuiBigSC.isOver(287, 24, 64, 15, bmx, bmy));

        g.pose().popPose();
    }

    private void drawBtn(GuiGraphics g, int x, int y, int w, int h, String txt, int fg, boolean hot) {
        g.fill(x, y, x + w, y + h, hot ? 0xFFFFFFFF : fg);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hot ? 0xFF193748 : 0xFF0D1B26);
        TextFitSC.drawCentered(g, font, txt, x + w / 2, y + (h - 8) / 2, w - 4, fg);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        updateBarLayout();
        double bmx = (mouseX - barX) / barScale;
        double bmy = (mouseY - barY) / barScale;

        // Toolbar clicks first
        if (GuiBigSC.isOver(0, 0, BAR_W, BAR_H, bmx, bmy)) {
            float curScale = lastLayout != null ? lastLayout.scale() : ArmorHudConfigSC.getManualScale();
            if (GuiBigSC.isOver(5, 5, 62, 16, bmx, bmy)) {
                ArmorHudConfigSC.toggleVisible();
                return true;
            }
            if (GuiBigSC.isOver(71, 5, 84, 16, bmx, bmy)) {
                ArmorHudConfigSC.toggleStyle();
                return true;
            }
            if (GuiBigSC.isOver(159, 5, 18, 16, bmx, bmy)) {
                ArmorHudConfigSC.adjustScale(-0.05F, curScale);
                return true;
            }
            if (GuiBigSC.isOver(180, 5, 66, 16, bmx, bmy)) {
                ArmorHudConfigSC.setAutoScale(true);
                return true;
            }
            if (GuiBigSC.isOver(249, 5, 18, 16, bmx, bmy)) {
                ArmorHudConfigSC.adjustScale(0.05F, curScale);
                return true;
            }
            if (GuiBigSC.isOver(273, 5, 78, 16, bmx, bmy)) {
                onClose();
                return true;
            }
            if (GuiBigSC.isOver(5, 24, 28, 15, bmx, bmy)) { ArmorHudConfigSC.setCorner(0); return true; }
            if (GuiBigSC.isOver(36, 24, 28, 15, bmx, bmy)) { ArmorHudConfigSC.setCorner(1); return true; }
            if (GuiBigSC.isOver(67, 24, 28, 15, bmx, bmy)) { ArmorHudConfigSC.setCorner(2); return true; }
            if (GuiBigSC.isOver(98, 24, 28, 15, bmx, bmy)) { ArmorHudConfigSC.setCorner(3); return true; }
            if (GuiBigSC.isOver(132, 24, 18, 15, bmx, bmy)) { ArmorHudConfigSC.nudge(-0.04F, 0.0F); return true; }
            if (GuiBigSC.isOver(153, 24, 18, 15, bmx, bmy)) { ArmorHudConfigSC.nudge(0.0F, -0.04F); return true; }
            if (GuiBigSC.isOver(174, 24, 18, 15, bmx, bmy)) { ArmorHudConfigSC.nudge(0.0F, 0.04F); return true; }
            if (GuiBigSC.isOver(195, 24, 18, 15, bmx, bmy)) { ArmorHudConfigSC.nudge(0.04F, 0.0F); return true; }
            if (GuiBigSC.isOver(287, 24, 64, 15, bmx, bmy)) { ArmorHudConfigSC.reset(); return true; }
            return true;
        }

        // Start dragging HUD (clicking on HUD grabs at pointer; clicking anywhere else snaps HUD center to pointer)
        if (lastLayout != null) {
            boolean onHud = mouseX >= lastLayout.drawX() - 4 && mouseX <= lastLayout.drawX() + lastLayout.scaledW() + 4
                    && mouseY >= lastLayout.drawY() - 4 && mouseY <= lastLayout.drawY() + lastLayout.scaledH() + 4;
            dragging = true;
            if (onHud) {
                dragOffsetX = mouseX - lastLayout.drawX();
                dragOffsetY = mouseY - lastLayout.drawY();
            } else {
                dragOffsetX = lastLayout.scaledW() * 0.5;
                dragOffsetY = lastLayout.scaledH() * 0.5;
                applyDragPosition(mouseX, mouseY);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging && button == 0 && lastLayout != null) {
            applyDragPosition(mouseX, mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging && button == 0) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0.0) {
            float cur = lastLayout != null ? lastLayout.scale() : ArmorHudConfigSC.getManualScale();
            ArmorHudConfigSC.adjustScale(scrollY > 0 ? 0.05F : -0.05F, cur);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT) { ArmorHudConfigSC.nudge(-0.03F, 0.0F); return true; }
        if (keyCode == GLFW.GLFW_KEY_RIGHT) { ArmorHudConfigSC.nudge(0.03F, 0.0F); return true; }
        if (keyCode == GLFW.GLFW_KEY_UP) { ArmorHudConfigSC.nudge(0.0F, -0.03F); return true; }
        if (keyCode == GLFW.GLFW_KEY_DOWN) { ArmorHudConfigSC.nudge(0.0F, 0.03F); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void applyDragPosition(double mouseX, double mouseY) {
        int margin = 4;
        int minX = margin;
        int maxX = Math.max(minX, width - lastLayout.scaledW() - margin);
        int minY = margin;
        int maxY = Math.max(minY, height - lastLayout.scaledH() - margin);
        float nx = maxX > minX ? (float) ((mouseX - dragOffsetX - minX) / (maxX - minX)) : 0.0F;
        float ny = maxY > minY ? (float) ((mouseY - dragOffsetY - minY) / (maxY - minY)) : 0.0F;
        ArmorHudConfigSC.setPosition(nx, ny);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
