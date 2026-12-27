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
 * Approved Variant 3 GUI for Plantation Controller (№ 17 Контроллер плантации, LV):
 * - Left: 3 input slots (14/34/54, 29), "Сбор · N%" + green progress bar, 3 output slots (14/34/54, 89).
 * - Right upper-left: close-up pixel-art diorama of a Hevea trunk with green canopy corner, brass
 *   tapping spigot dripping animated golden latex drops into a suspended iron bucket with glowing resin.
 * - Right upper-right: live green oscilloscope ("-8 EU/t") + "Зона 9x9 · N дер.".
 * - Right lower: interactive 1.7.10 offset controls X [-][v][+], Z [-][v][+] and buttons
 *   "[В центр]" and "[Показать]".
 */
public final class PlantationViewSC {

    private static final int VIEW_X = 81, VIEW_Y = 25, VIEW_W = 56, VIEW_H = 58;
    private static final Gui3DShowcaseSC.Rotation hevea3D =
            new Gui3DShowcaseSC.Rotation(35F, 18F, 0.75F, 5F, 55F);
    private static java.lang.ref.WeakReference<MachineMenu> currentMenu =
            new java.lang.ref.WeakReference<>(null);
    private static double lastMouseX, lastMouseY;

    // Interactive button hitboxes (relative to GUI origin)
    private static final int BTN_Y1 = 87, BTN_Y2 = 100, BTN_H = 11;
    private static final int XM_X = 91, XP_X = 123;
    private static final int ZM_X = 154, ZP_X = 186;
    private static final int STEP_W = 13;
    private static final int CENTRE_X = 81, CENTRE_W = 58;
    private static final int SHOW_X = 143, SHOW_W = 60;

    private PlantationViewSC() {
    }

    public static void clearMenu() {
        currentMenu = new java.lang.ref.WeakReference<>(null);
    }

    static boolean handles(MachineType type) {
        return type == MachineType.PLANTATION;
    }

    static void renderBg(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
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
        double mx = mouseX - x;
        double my = mouseY - y;

        // Left middle: "Сбор · N%" + green bar
        LVMachineViewHelperSC.drawCard(g, x + 13, y + 53, 58, 28);
        String pLabel = working
                ? "Сбор · " + Math.round(progress * 100.0F) + "%"
                : (powerOn ? "Сбор · 0%" : "Выкл");
        TextFitSC.drawCentered(g, font, pLabel, x + 42, y + 57, 54, working ? 0xFF96FFA4 : GuiHoloSC.LABEL);
        GuiHoloSC.bar(g, x + 17, y + 69, 50, 6, working ? progress : 0.0F, 10, 0xFF5AE66E);

        // Vertical cyan divider
        g.fill(x + 76, y + 25, x + 77, y + 112, 0xFF1F4D60);

        // Right upper-left: real interactive 3D Hevea rubber tree diorama
        updateRotation(menu, mouseX, mouseY);
        Gui3DShowcaseSC.renderHeveaDiorama3D(
                g, x + VIEW_X, y + VIEW_Y, VIEW_W, VIEW_H,
                hevea3D.yaw(), hevea3D.pitch(), anim, working
        );

        // Right upper-right: green oscilloscope + zone tree count
        LVMachineViewHelperSC.drawOscilloscope(
                g, font, x + 141, y + 25, 62, 46,
                anim, working, powerOn, menu.getSyncedEffectiveEuPerTick(), null
        );
        String zoneStr = "Зона 9x9 · " + menu.getSyncedPlantTreeCount() + " дер.";
        TextFitSC.drawCentered(g, font, zoneStr, x + 172, y + 74, 64, 0xFF7BE8FF);

        // Right lower row 1: X [-][v][+]   Z [-][v][+]
        int ox = menu.getSyncedPlantOffX();
        int oz = menu.getSyncedPlantOffZ();
        TextFitSC.draw(g, font, "X", x + 82, y + BTN_Y1 + 2, 8, GuiHoloSC.VALUE);
        drawHoloBtn(g, font, x + XM_X, y + BTN_Y1, STEP_W, BTN_H, "-", false,
                GuiBigSC.isOver(XM_X, BTN_Y1, STEP_W, BTN_H, mx, my));
        TextFitSC.drawCentered(g, font, formatOff(ox), x + 113, y + BTN_Y1 + 2, 18,
                ox == 0 ? GuiHoloSC.LABEL : 0xFF78F0FF);
        drawHoloBtn(g, font, x + XP_X, y + BTN_Y1, STEP_W, BTN_H, "+", false,
                GuiBigSC.isOver(XP_X, BTN_Y1, STEP_W, BTN_H, mx, my));

        TextFitSC.draw(g, font, "Z", x + 145, y + BTN_Y1 + 2, 8, GuiHoloSC.VALUE);
        drawHoloBtn(g, font, x + ZM_X, y + BTN_Y1, STEP_W, BTN_H, "-", false,
                GuiBigSC.isOver(ZM_X, BTN_Y1, STEP_W, BTN_H, mx, my));
        TextFitSC.drawCentered(g, font, formatOff(oz), x + 176, y + BTN_Y1 + 2, 18,
                oz == 0 ? GuiHoloSC.LABEL : 0xFF78F0FF);
        drawHoloBtn(g, font, x + ZP_X, y + BTN_Y1, STEP_W, BTN_H, "+", false,
                GuiBigSC.isOver(ZP_X, BTN_Y1, STEP_W, BTN_H, mx, my));

        // Right lower row 2: [В центр]  [Показать]
        drawHoloBtn(g, font, x + CENTRE_X, y + BTN_Y2, CENTRE_W, BTN_H, "В центр", false,
                GuiBigSC.isOver(CENTRE_X, BTN_Y2, CENTRE_W, BTN_H, mx, my));
        drawHoloBtn(g, font, x + SHOW_X, y + BTN_Y2, SHOW_W, BTN_H, "Показать", menu.isSyncedPlantShowing(),
                GuiBigSC.isOver(SHOW_X, BTN_Y2, SHOW_W, BTN_H, mx, my));
    }

    private static void drawHeveaTapperDiorama(
            GuiGraphics g, int x, int y, int w, int h, float anim, boolean working
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
        // Dark forest backdrop
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF0A1D24);
        // Green leaves in upper-right corner
        g.fill(x + w - 14, y + 1, x + w - 1, y + 12, 0xFF286C2E);
        g.fill(x + w - 10, y + 3, x + w - 2, y + 9, 0xFF3E9C42);

        // Hevea textured vertical trunk (x+10..42)
        int tx = x + 10;
        int tw = 30;
        g.fill(tx, y + 1, tx + tw, y + h - 1, 0xFF5A3D26);
        g.fill(tx + 2, y + 1, tx + 6, y + h - 1, 0xFF472F1C);
        g.fill(tx + 12, y + 1, tx + 16, y + h - 1, 0xFF6B4A30);
        g.fill(tx + 22, y + 1, tx + 26, y + h - 1, 0xFF4A311E);
        // Bark vertical fissures
        for (int fy = y + 4; fy < y + h - 6; fy += 9) {
            g.fill(tx + 7, fy, tx + 9, fy + 5, 0xFF3A2516);
            g.fill(tx + 18, fy + 3, tx + 20, fy + 8, 0xFF3A2516);
        }

        // Brass tapping bracket & spout extending right
        int sy = y + 22;
        g.fill(tx + 9, sy, tx + 32, sy + 4, LVMachineViewHelperSC.BRASS_MID);
        g.fill(tx + 9, sy, tx + 32, sy + 1, LVMachineViewHelperSC.BRASS_BRIGHT);
        // Valve wheel on top of tap
        g.fill(tx + 24, sy - 4, tx + 32, sy - 2, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(tx + 27, sy - 2, tx + 29, sy, LVMachineViewHelperSC.BRASS_MID);
        // Downward brass nozzle tip
        g.fill(tx + 28, sy + 3, tx + 32, sy + 9, LVMachineViewHelperSC.BRASS_BRIGHT);

        // Suspended iron bucket with golden latex resin (below spout)
        int bx = tx + 20;
        int by = y + 37;
        g.fill(bx - 3, by - 4, bx + 1, by + 5, LVMachineViewHelperSC.STEEL_MID); // mount bracket
        g.fill(bx, by, bx + 18, by + 16, LVMachineViewHelperSC.STEEL_MID);
        g.fill(bx + 1, by + 1, bx + 17, by + 15, LVMachineViewHelperSC.STEEL_SHADOW);
        g.fill(bx + 2, by + 1, bx + 16, by + 6, 0xFFD99022);
        g.fill(bx + 3, by + 2, bx + 15, by + 5, 0xFFFFD046);
        g.fill(bx, by, bx + 18, by + 2, LVMachineViewHelperSC.STEEL_HI);

        // Animated golden latex drop falling from spigot into bucket
        if (working) {
            int dropY = sy + 9 + ((int) (anim * 0.9F)) % 9;
            g.fill(tx + 29, dropY, tx + 31, dropY + 3, 0xFFFFD248);
            g.fill(tx + 29, dropY, tx + 30, dropY + 1, 0xFFFFF4A8);
            // Overflowing golden resin rim glow
            g.fill(bx + 11, by + 5, bx + 14, by + 10, 0xFFFFC232);
        }
    }

    private static void drawHoloBtn(
            GuiGraphics g, Font font, int x, int y, int w, int h,
            String text, boolean active, boolean hover
    ) {
        int border = active ? 0xFF5AE66E : (hover ? 0xFF70EEFF : 0xFF28586E);
        int bg = active ? 0xFF143A24 : (hover ? 0xFF163A4C : 0xFF0A1B27);
        g.fill(x, y, x + w, y + h, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);
        TextFitSC.drawCentered(g, font, text, x + w / 2, y + 2, w - 4,
                active ? 0xFFA4FFB0 : (hover ? 0xFFFFFFFF : 0xFFC0E8F8));
    }

    private static String formatOff(int v) {
        return v > 0 ? "+" + v : Integer.toString(v);
    }

    private static void updateRotation(MachineMenu menu, int mouseX, int mouseY) {
        if (currentMenu.get() != menu) {
            currentMenu = new java.lang.ref.WeakReference<>(menu);
            hevea3D.reset();
        }
        if (hevea3D.dragging()) {
            if (net.minecraft.client.Minecraft.getInstance().mouseHandler.isLeftPressed()) {
                hevea3D.drag(0, mouseX - lastMouseX, mouseY - lastMouseY);
            } else {
                hevea3D.release(0);
            }
        }
        lastMouseX = mouseX;
        lastMouseY = mouseY;
    }

    static boolean mouseClicked(
            MachineMenu menu,
            double mouseX,
            double mouseY,
            int button,
            int x,
            int y
    ) {
        if (GuiBigSC.isOver(VIEW_X, VIEW_Y, VIEW_W, VIEW_H, mouseX - x, mouseY - y)) {
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return hevea3D.click(button);
        }
        if (button != 0) {
            return false;
        }
        double mx = mouseX - x;
        double my = mouseY - y;
        if (GuiBigSC.isOver(XM_X, BTN_Y1, STEP_W, BTN_H, mx, my)) {
            LVMachineViewHelperSC.sendButton(menu, MachineMenu.BTN_PLANT_X_MINUS);
            return true;
        }
        if (GuiBigSC.isOver(XP_X, BTN_Y1, STEP_W, BTN_H, mx, my)) {
            LVMachineViewHelperSC.sendButton(menu, MachineMenu.BTN_PLANT_X_PLUS);
            return true;
        }
        if (GuiBigSC.isOver(ZM_X, BTN_Y1, STEP_W, BTN_H, mx, my)) {
            LVMachineViewHelperSC.sendButton(menu, MachineMenu.BTN_PLANT_Z_MINUS);
            return true;
        }
        if (GuiBigSC.isOver(ZP_X, BTN_Y1, STEP_W, BTN_H, mx, my)) {
            LVMachineViewHelperSC.sendButton(menu, MachineMenu.BTN_PLANT_Z_PLUS);
            return true;
        }
        if (GuiBigSC.isOver(CENTRE_X, BTN_Y2, CENTRE_W, BTN_H, mx, my)) {
            LVMachineViewHelperSC.sendButton(menu, MachineMenu.BTN_PLANT_CENTRE);
            return true;
        }
        if (GuiBigSC.isOver(SHOW_X, BTN_Y2, SHOW_W, BTN_H, mx, my)) {
            LVMachineViewHelperSC.sendButton(menu, MachineMenu.BTN_PLANT_SHOW);
            return true;
        }
        return false;
    }

    static boolean renderTooltip(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            @Nullable Slot hoveredSlot,
            int x,
            int y,
            int mouseX,
            int mouseY
    ) {
        if (hoveredSlot == null && !hevea3D.dragging()
                && GuiBigSC.isOver(VIEW_X, VIEW_Y, VIEW_W, VIEW_H, mouseX - x, mouseY - y)) {
            Gui3DShowcaseSC.tooltip3D(g, font, mouseX, mouseY, "3D — Гевея (подсочка латекса)");
            return true;
        }
        return LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY
        );
    }
}
