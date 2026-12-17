package com.sc.client.gui;

import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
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
        // Upper steel steam drum (y..y+42)
        int drumH = 42;
        g.fill(x + 8, y, x + w - 8, y + 4, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + 20, y - 2, x + w - 20, y + 2, LVMachineViewHelperSC.STEEL_HI);
        g.fill(x + 3, y + 4, x + w - 3, y + drumH, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + 2, y + 4, x + w - 2, y + 7, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + 2, y + drumH - 3, x + w - 2, y + drumH, LVMachineViewHelperSC.STEEL_LIGHT);

        // Glass window inside upper steam drum
        int wx = x + 9;
        int wy = y + 9;
        int ww = w - 18;
        int wh = drumH - 14;
        g.fill(wx, wy, wx + ww, wy + wh, 0xFF0A1D2A);

        if (hasWater || working) {
            int waterY = wy + wh / 2;
            g.fill(wx + 1, waterY, wx + ww - 1, wy + wh - 1, 0xFF2A88C8);
            g.fill(wx + 1, waterY, wx + ww - 1, waterY + 2, 0xFF72DCFF);
            if (working) {
                // Boiling bubbles
                for (int i = 0; i < 4; i++) {
                    int bx = wx + 5 + i * 8;
                    int by = wy + wh - 2 - ((int) (anim * 1.3F + i * 5)) % Math.max(2, wh / 2);
                    g.fill(bx, by, bx + 2, by + 2, 0xFFD8FAFF);
                }
                // Rising steam wisps above water surface
                for (int i = 0; i < 3; i++) {
                    int sx = wx + 6 + i * 10 + (int) Math.round(Math.sin(anim * 0.4F + i) * 2);
                    int sy = waterY - 2 - ((int) (anim * 0.9F + i * 4)) % Math.max(2, wh / 2 - 2);
                    g.fill(sx, sy, sx + 4, sy + 2, 0x88E4F8FF);
                }
            }
        }
        g.fill(wx + 2, wy + 2, wx + 4, wy + wh - 2, 0x28FFFFFF);

        // Lower red brick firebox base (y+drumH..y+h)
        int fy = y + drumH;
        int fh = h - drumH;
        g.fill(x + 4, fy, x + w - 4, fy + fh, 0xFF7D3B26);
        for (int by = fy + 4; by < fy + fh - 2; by += 5) {
            g.fill(x + 4, by, x + w - 4, by + 1, 0xFF472016);
        }
        g.fill(x + 2, fy + fh - 3, x + w - 2, fy + fh, LVMachineViewHelperSC.STEEL_DARK);

        // Arched firebox opening behind vertical cast-iron grate bars
        int gx = x + 13;
        int gy = fy + 5;
        int gw = w - 26;
        int gh = fh - 8;
        g.fill(gx + 3, gy - 2, gx + gw - 3, gy, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(gx - 1, gy, gx + gw + 1, gy + gh, LVMachineViewHelperSC.STEEL_SHADOW);
        g.fill(gx, gy, gx + gw, gy + gh, working ? 0xFF421008 : (powerOn ? 0xFF161418 : 0xFF0E1014));

        if (working) {
            for (int px = gx + 1; px < gx + gw - 1; px += 3) {
                int flameH = 5 + (int) (Math.abs(Math.sin(anim * 0.7F + px * 0.45F)) * (gh - 5));
                g.fill(px, gy + gh - flameH, px + 2, gy + gh, 0xFFFF6818);
                g.fill(px, gy + gh - Math.max(2, flameH - 3), px + 2, gy + gh, 0xFFFFE258);
            }
        }

        // Cast-iron vertical grate bars in front of flames
        for (int barX = gx + 3; barX < gx + gw - 1; barX += 4) {
            g.fill(barX, gy, barX + 1, gy + gh, 0xFF282E36);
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
