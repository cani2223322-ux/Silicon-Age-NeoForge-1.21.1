package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.SiliconAgeMod;
import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 3 GUI for Boilers (№ 14 Котёл LV & № 39 Котёл MV, shared design):
 * - Left: 3 input slots (14/34/54, 29), animated flame + orange downward arrow + "N%",
 *   and 3 output slots (14/34/54, 89).
 * - Right: 3 Canon 1.7.10 vertical tanks with 2-click clear buttons:
 *   Tank 0 (Вода, x=81), Tank 1 (Дизель/топливо, x=102), and Tank 2 (Пар, x=184).
 * - Center-right (x=124..180): two-tier vertical industrial boiler cutaway —
 *   riveted steel steam drum on top with boiling blue water & rising steam wisps,
 *   red brick firebox base with arched cast-iron grate showing live dancing fire when active,
 *   and steam rate badge ("+N мБ/т") below.
 */
final class BoilerViewSC {

    private static final ResourceLocation TEX_BOILER_SHELL = ResourceLocation.fromNamespaceAndPath(
            SiliconAgeMod.MODID, "textures/gui/scenes/boiler_v3_off.png"
    );
    private static final int[] TANK_IDS = {0, 1, 2};
    private static final String[] TANK_LABELS = {"Бак воды (вход)", "Бак топлива / дизеля (вход)", "Бак пара (выход)"};
    private static final int[] TANK_X = {81, 102, 184};
    private static final int TANK_Y = 29, TANK_W = 16, TANK_H = 65;
    private static final int CLEAR_Y = 97;

    private BoilerViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.BOILER_LV || type == MachineType.BOILER_MV;
    }

    static void renderBg(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            GuiBigSC.ClearArmState clearArm,
            Component title,
            int x,
            int y,
            int mouseX,
            int mouseY
    ) {
        LVMachineViewHelperSC.drawWindowAndEnergy(g, font, menu, powerWidget, title, x, y, mouseX, mouseY);
        LVMachineViewHelperSC.draw3x3Slots(g, menu, x, y);

        boolean powerOn = menu.isSyncedPowerOn();
        boolean working = powerOn && menu.isSyncedWorking();
        float progress = LVMachineViewHelperSC.progress(menu);
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;
        boolean hasWater = !menu.getSyncedFluid(0).isEmpty();
        boolean mv = menu.getSyncedMachineType() == MachineType.BOILER_MV;

        double mx = mouseX - x;
        double my = mouseY - y;

        // Left middle: animated flame + orange downward arrow + progress %
        drawSmallFlame(g, x + 31, y + 53, anim, working);
        LVMachineViewHelperSC.drawDownArrow(
                g, x + 35, y + 66, 17, progress, working, 0xFFFF9628, 0xFF3A281E
        );
        String pct = working ? Math.round(progress * 100.0F) + "%" : (powerOn ? "0%" : "Выкл");
        TextFitSC.draw(g, font, pct, x + 46, y + 63, 28, working ? 0xFFFFDC88 : GuiHoloSC.LABEL);

        // Vertical cyan divider
        g.fill(x + 76, y + 25, x + 77, y + 112, 0xFF1F4D60);

        // 3 Canon 1.7.10 tanks: Вода (0), Дизель (1), Пар (2)
        for (int i = 0; i < TANK_IDS.length; i++) {
            LVMachineViewHelperSC.drawCompactTankWithClear(
                    g, menu, clearArm, TANK_IDS[i], x, y,
                    TANK_X[i], TANK_Y, TANK_W, TANK_H,
                    TANK_X[i] + 2, CLEAR_Y, mx, my
            );
        }

        // Two-tier boiler cutaway (steel steam drum + brick firebox behind grate)
        drawBoilerCutaway(g, x + 124, y + 25, 55, 68, anim, working, powerOn, hasWater);

        // Bottom steam output rate badge
        int steamRate = working ? (mv ? 320 : 120) : 0;
        LVMachineViewHelperSC.drawCard(g, x + 122, y + 96, 59, 14);
        String rateStr = steamRate > 0 ? "+" + steamRate + " мБ/т" : "0 мБ/т";
        TextFitSC.drawCentered(
                g, font, rateStr, x + 151, y + 99, 55,
                working ? 0xFFB8F6FF : GuiHoloSC.LABEL
        );
    }

    private static void drawSmallFlame(GuiGraphics g, int x, int y, float anim, boolean working) {
        if (!working) {
            g.fill(x + 2, y + 4, x + 6, y + 10, 0xFF2E323A);
            g.fill(x + 3, y + 2, x + 5, y + 4, 0xFF2E323A);
            return;
        }
        int flick = ((int) (anim * 0.9F)) % 3;
        g.fill(x + 1, y + 4, x + 8, y + 11, 0xFFFF5E14);
        g.fill(x + 2, y + 2 - (flick == 1 ? 1 : 0), x + 7, y + 10, 0xFFFF9A24);
        g.fill(x + 3, y + 5, x + 6, y + 10, 0xFFFFE666);
    }

    private static void drawBoilerCutaway(
            GuiGraphics g, int x, int y, int w, int h, float anim,
            boolean working, boolean powerOn, boolean hasWater
    ) {
        // Layer 1 (BACK): Firebox backing & roaring live flames behind the cast-iron grate cutout
        int fx = x + Math.round(w * 0.25F);
        int fy = y + Math.round(h * 0.69F);
        int fw = Math.round(w * 0.50F);
        int fh = Math.round(h * 0.25F);
        g.fill(fx, fy, fx + fw, fy + fh, working ? 0xFF3E0F06 : (powerOn ? 0xFF141216 : 0xFF0A0C10));

        if (working) {
            // Warm glowing firebox core
            int pulse = (int) (Math.sin(anim * 0.45F) * 16);
            int glowCol = 0xFF000000 | (Math.clamp(195 + pulse, 165, 240) << 16) | (48 << 8) | 10;
            g.fill(fx + 1, fy + 2, fx + fw - 1, fy + fh - 1, glowCol);

            // Multi-layer animated dancing flame tongues (rendered BEHIND the opaque steel grate bars!)
            for (int px = fx + 1; px < fx + fw - 1; px += 2) {
                float wave = (float) Math.abs(Math.sin(anim * 0.72F + px * 0.55F));
                float wave2 = (float) Math.abs(Math.cos(anim * 0.48F - px * 0.37F));
                int flameH = Math.max(4, Math.round((fh - 2) * (0.45F + 0.55F * (wave * 0.65F + wave2 * 0.35F))));
                g.fill(px, fy + fh - flameH, px + 2, fy + fh, 0xFFFF6614);
                int innerH = Math.max(2, flameH - 3);
                g.fill(px, fy + fh - innerH, px + 2, fy + fh, 0xFFFFC832);
                if (flameH > 7) {
                    g.fill(px, fy + fh - Math.max(2, innerH - 3), px + 1, fy + fh, 0xFFFFF49A);
                }
            }
            // Rising glowing embers
            for (int i = 0; i < 4; i++) {
                int ex = fx + 3 + ((i * 7 + (int) (anim * 0.5F)) % Math.max(2, fw - 6));
                int ey = fy + fh - 3 - (((int) (anim * 1.1F + i * 5)) % Math.max(3, fh - 4));
                g.fill(ex, ey, ex + 1, ey + 1, 0xFFFFE478);
            }
        } else {
            // Cold/dim resting coals at bottom of firebox
            for (int px = fx + 2; px < fx + fw - 2; px += 4) {
                g.fill(px, fy + fh - 2, px + 2, fy + fh, powerOn ? 0xFF3A1A14 : 0xFF1D1F24);
            }
        }

        // Layer 2 (MIDDLE): Detailed 2.5D shaded boiler PNG with opaque steel grate bars in front of flames
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (!powerOn) {
            RenderSystem.setShaderColor(0.72F, 0.75F, 0.82F, 1.0F);
        }
        g.blit(TEX_BOILER_SHELL, x, y, w, h, 0.0F, 0.0F, 128, 160, 128, 160);
        if (!powerOn) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
        RenderSystem.disableBlend();

        // Layer 3 (FRONT OVERLAY): Live animated boiling bubbles & rising steam wisps in upper water drum
        if (working && (hasWater || true)) {
            int wx = x + Math.round(w * 0.25F);
            int wy = y + Math.round(h * 0.24F);
            int ww = Math.round(w * 0.50F);
            int wh = Math.round(h * 0.34F);
            int waterTop = wy + Math.round(wh * 0.35F);

            for (int i = 0; i < 5; i++) {
                int bx = wx + 3 + ((i * 6 + (int) Math.round(Math.sin(anim * 0.3F + i) * 2)) % Math.max(2, ww - 6));
                int by = wy + wh - 2 - (((int) (anim * 1.15F + i * 5)) % Math.max(2, wh - (waterTop - wy)));
                g.fill(bx, by, bx + 2, by + 2, 0xAADAF8FF);
            }
            for (int i = 0; i < 3; i++) {
                int sx = wx + 5 + i * 8 + (int) Math.round(Math.sin(anim * 0.38F + i * 1.4F) * 2.0);
                int sy = waterTop - 1 - (((int) (anim * 0.75F + i * 4)) % Math.max(2, (waterTop - wy)));
                g.fill(sx, sy, sx + 4, sy + 2, 0x77E8FAFF);
            }
        }
    }

    static boolean mouseClicked(
            MachineMenu menu,
            GuiBigSC.ClearArmState clearArm,
            double mouseX,
            double mouseY,
            int button,
            int x,
            int y,
            boolean shiftDown
    ) {
        if (button != 0) {
            return false;
        }
        double mx = mouseX - x;
        double my = mouseY - y;
        for (int i = 0; i < TANK_IDS.length; i++) {
            if (LVMachineViewHelperSC.handleTankClearClick(
                    menu, clearArm, TANK_IDS[i],
                    TANK_X[i], TANK_Y, TANK_W, TANK_H,
                    TANK_X[i] + 2, CLEAR_Y, mx, my, shiftDown
            )) {
                return true;
            }
        }
        return false;
    }

    static boolean renderTooltip(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            GuiBigSC.ClearArmState clearArm,
            @Nullable Slot hoveredSlot,
            int x,
            int y,
            int mouseX,
            int mouseY
    ) {
        if (hoveredSlot != null) {
            return false;
        }
        double mx = mouseX - x;
        double my = mouseY - y;
        for (int i = 0; i < TANK_IDS.length; i++) {
            if (LVMachineViewHelperSC.renderTankTooltip(
                    g, font, menu, clearArm, TANK_IDS[i], TANK_LABELS[i],
                    TANK_X[i], TANK_Y, TANK_W, TANK_H,
                    TANK_X[i] + 2, CLEAR_Y, mx, my, mouseX, mouseY
            )) {
                return true;
            }
        }
        return LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY
        );
    }
}
