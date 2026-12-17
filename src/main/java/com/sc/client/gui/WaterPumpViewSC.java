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
 * Approved Variant 4 GUI for Water Pump (№ 15 Электропомпа, LV):
 * Strictly matches 1.7.10 layout (0 item slots, 1 output water tank, 4 upgrades, battery pocket):
 * - Left upper card: live 6-face water source compass (Верх, С, З, центр, В, Ю, Низ) lighting up
 *   bright blue for every face adjacent to a water source block.
 * - Left lower card: circular analog pressure manometer + bar & flow rate ("3.6 бар", "+200 мБ/ц").
 * - Center: riveted circular steel hydro-housing with twin counter-rotating 8-blade impellers in
 *   swirling water, bottom suction pipe, right discharge pipe into tank, and bottom status LED bar
 *   ("Качает · N EU/t" / "Нужно 2 воды" / "Выключена").
 * - Far right inside holo screen: Canon 1.7.10 vertical water output tank (outputTankA = index 2)
 *   + 2-click clear button.
 */
final class WaterPumpViewSC {

    private static final int TANK_INDEX = 2; // outputTankA
    private static final int TANK_X = 185, TANK_Y = 27, TANK_W = 18, TANK_H = 66;
    private static final int CLEAR_X = 189, CLEAR_Y = 96;

    private WaterPumpViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.WATER_PUMP;
    }

    static void renderBg(
            GuiGraphics g, Font font, MachineMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            Component title, int x, int y, int mouseX, int mouseY
    ) {
        LVMachineViewHelperSC.drawWindowAndEnergy(g, font, menu, powerWidget, title, x, y, mouseX, mouseY);

        boolean powerOn = menu.isSyncedPowerOn();
        boolean working = powerOn && menu.isSyncedWorking();
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;
        int facesMask = menu.getSyncedPumpFacesMask();
        int horizSources = Integer.bitCount(facesMask & 0b111100);
        boolean tankFull = menu.getSyncedTankCapacity() > 0
                && menu.getSyncedFluid(TANK_INDEX).getAmount() >= menu.getSyncedTankCapacity();

        drawSixFaceCompass(g, font, x + 13, y + 25, 62, 55, facesMask);
        drawPressureCard(g, font, x + 13, y + 83, 62, 29, anim, working, horizSources);

        Gui25DSceneSC.draw(g, "water_pump", 144, 144,
                x + 80, y + 25, 100, 70, working, powerOn);

        if (working) {
            int cx = x + 130;
            int cy = y + 59;

            for (int i = 0; i < 8; i++) {
                double angle = anim * 0.22 + i * Math.PI / 4.0;
                double radius = 12.0 + 3.0 * Math.sin(anim * 0.16 + i);
                int bx = cx + (int) Math.round(Math.cos(angle) * radius);
                int by = cy + (int) Math.round(Math.sin(angle) * radius * 0.85);
                g.fill(bx, by, bx + 2, by + 2, 0xAA54DEFF);
                g.fill(bx, by, bx + 1, by + 1, 0xEEDEFFFF);
            }

            Gui25DSceneSC.drawSparks(g, cx, cy, 15, 12, anim, 0xFF42DEFF, 4);
        }

        drawStatusBar(g, font, x + 81, y + 98, 96, 14,
                powerOn, working, horizSources, tankFull, menu);

        LVMachineViewHelperSC.drawCompactTankWithClear(
                g, menu, clearArm, TANK_INDEX, x, y,
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y,
                mouseX - x, mouseY - y
        );
    }

    private static void drawSixFaceCompass(
            GuiGraphics g, Font font, int x, int y, int w, int h, int mask
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
        // Bits: 0=UP, 1=DOWN, 2=NORTH, 3=SOUTH, 4=WEST, 5=EAST
        int cx = x + 23;
        drawFaceCube(g, cx, y + 4, (mask & (1 << 0)) != 0);
        TextFitSC.draw(g, font, "Верх", cx + 11, y + 5, 26, GuiHoloSC.LABEL);

        drawFaceCube(g, cx, y + 14, (mask & (1 << 2)) != 0);
        TextFitSC.draw(g, font, "С", cx + 11, y + 15, 10, GuiHoloSC.LABEL);

        drawFaceCube(g, cx - 12, y + 24, (mask & (1 << 4)) != 0);
        TextFitSC.draw(g, font, "З", x + 3, y + 25, 8, GuiHoloSC.LABEL);

        // Center pump block icon
        g.fill(cx, y + 24, cx + 8, y + 32, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(cx + 1, y + 25, cx + 7, y + 31, LVMachineViewHelperSC.STEEL_SHADOW);
        g.fill(cx + 3, y + 27, cx + 5, y + 29, 0xFF56E4FF);

        drawFaceCube(g, cx + 12, y + 24, (mask & (1 << 5)) != 0);
        TextFitSC.draw(g, font, "В", cx + 22, y + 25, 10, GuiHoloSC.LABEL);

        drawFaceCube(g, cx, y + 34, (mask & (1 << 3)) != 0);
        TextFitSC.draw(g, font, "Ю", cx + 11, y + 35, 10, GuiHoloSC.LABEL);

        drawFaceCube(g, cx, y + 44, (mask & (1 << 1)) != 0);
        TextFitSC.draw(g, font, "Низ", cx + 11, y + 45, 24, GuiHoloSC.LABEL);
    }

    private static void drawFaceCube(GuiGraphics g, int x, int y, boolean hasWater) {
        if (hasWater) {
            g.fill(x, y, x + 8, y + 8, 0xFF52D8FF);
            g.fill(x + 1, y + 1, x + 7, y + 7, 0xFF1F7DC4);
            g.fill(x + 2, y + 2, x + 5, y + 4, 0xFF8CEEFF);
        } else {
            g.fill(x, y, x + 8, y + 8, 0xFF324656);
            g.fill(x + 1, y + 1, x + 7, y + 7, 0xFF13202B);
        }
    }

    private static void drawPressureCard(
            GuiGraphics g, Font font, int x, int y, int w, int h,
            float anim, boolean working, int horizSources
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
        int cx = x + 13;
        int cy = y + 14;
        g.fill(cx - 9, cy - 9, cx + 10, cy + 10, LVMachineViewHelperSC.STEEL_DARK);
        g.fill(cx - 8, cy - 8, cx + 9, cy + 9, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(cx - 7, cy - 7, cx + 8, cy + 8, 0xFFEAF2FA);
        // Green/red arc hint
        g.fill(cx + 3, cy - 6, cx + 6, cy - 4, 0xFF42C864);
        g.fill(cx + 5, cy - 3, cx + 7, cy, 0xFFE04848);

        double angle = working
                ? -0.35 + Math.sin(anim * 0.4F) * 0.12
                : (horizSources >= 2 ? -1.5 : -2.4);
        int nx = cx + (int) Math.round(Math.cos(angle) * 5.5);
        int ny = cy + (int) Math.round(Math.sin(angle) * 5.5);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFF1F262F);
        g.fill(nx, ny, nx + 1, ny + 1, 0xFFD83434);
        g.fill((cx + nx) / 2, (cy + ny) / 2, (cx + nx) / 2 + 1, (cy + ny) / 2 + 1, 0xFFD83434);

        String barTxt = working ? "3.6 бар" : "0.0 бар";
        String flowTxt = working ? "+200 мБ/ц" : "0 мБ/ц";
        TextFitSC.draw(g, font, barTxt, x + 26, y + 5, w - 29, working ? 0xFFFFFFFF : GuiHoloSC.LABEL);
        TextFitSC.draw(g, font, flowTxt, x + 26, y + 16, w - 29, working ? 0xFF64E4FF : GuiHoloSC.IDLE);
    }

    private static void drawTwinImpellerHousing(
            GuiGraphics g, int x, int y, int w, int h, float anim, boolean working, boolean hasSources
    ) {
        int cx = x + 46;
        int cy = y + 32;

        // Bottom vertical suction pipe
        g.fill(cx - 7, cy + 22, cx + 8, y + h, LVMachineViewHelperSC.STEEL_MID);
        g.fill(cx - 5, cy + 22, cx + 6, y + h, hasSources ? 0xFF288CD4 : 0xFF0E1D28);
        if (working) {
            int rise = ((int) (anim * 1.4F)) % 8;
            g.fill(cx - 2, y + h - 3 - rise, cx + 3, y + h - 1 - rise, 0xFF8CEEFF);
        }
        g.fill(cx - 9, cy + 23, cx + 10, cy + 26, LVMachineViewHelperSC.STEEL_LIGHT);

        // Right horizontal discharge pipe into output tank
        g.fill(cx + 24, cy - 6, x + w + 4, cy + 7, LVMachineViewHelperSC.STEEL_MID);
        g.fill(cx + 24, cy - 4, x + w + 4, cy + 5, working || hasSources ? 0xFF2E96E0 : 0xFF0E1D28);
        if (working) {
            int flow = ((int) (anim * 1.6F)) % 12;
            g.fill(cx + 26 + flow, cy - 2, cx + 32 + flow, cy + 2, 0xFF9AF2FF);
        }
        g.fill(cx + 24, cy - 8, cx + 28, cy + 9, LVMachineViewHelperSC.STEEL_LIGHT);

        // Circular steel casing
        fillDisc(g, cx, cy, 26, LVMachineViewHelperSC.STEEL_DARK);
        fillDisc(g, cx, cy, 25, LVMachineViewHelperSC.STEEL_LIGHT);
        fillDisc(g, cx, cy, 22, LVMachineViewHelperSC.STEEL_MID);
        fillDisc(g, cx, cy, 19, hasSources ? 0xFF154E7A : 0xFF0A1A26);
        if (hasSources) {
            fillDisc(g, cx, cy, 17, working ? 0xFF2588CC : 0xFF185884);
        }

        // Mounting feet & flanges
        g.fill(cx - 24, cy + 20, cx - 12, cy + 25, LVMachineViewHelperSC.STEEL_MID);
        g.fill(cx + 12, cy + 20, cx + 24, cy + 25, LVMachineViewHelperSC.STEEL_MID);
        g.fill(cx - 28, cy - 6, cx - 24, cy + 7, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(cx - 7, cy - 28, cx + 8, cy - 24, LVMachineViewHelperSC.STEEL_LIGHT);

        // Twin counter-rotating 8-blade impellers
        float a1 = working ? anim * 0.28F : 0.2F;
        float a2 = working ? -anim * 0.28F : -0.2F;
        drawImpeller(g, cx - 8, cy, 8, a1);
        drawImpeller(g, cx + 8, cy, 8, a2);

        // Swirling foam bubbles when pumping
        if (working) {
            for (int i = 0; i < 6; i++) {
                double ang = anim * 0.22 + i * 1.05;
                int bx = cx + (int) Math.round(Math.cos(ang) * 14.0);
                int by = cy + (int) Math.round(Math.sin(ang) * 14.0);
                g.fill(bx, by, bx + 2, by + 2, 0xCCBFF6FF);
            }
        }
    }

    private static void drawImpeller(GuiGraphics g, int cx, int cy, int r, float angle) {
        for (int b = 0; b < 6; b++) {
            double a = angle + b * (Math.PI / 3.0);
            for (int step = 2; step <= r; step++) {
                int px = cx + (int) Math.round(Math.cos(a) * step);
                int py = cy + (int) Math.round(Math.sin(a) * step);
                g.fill(px, py, px + 2, py + 2, step > r - 2 ? LVMachineViewHelperSC.STEEL_HI : LVMachineViewHelperSC.STEEL_LIGHT);
            }
        }
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, LVMachineViewHelperSC.STEEL_DARK);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, LVMachineViewHelperSC.STEEL_HI);
    }

    private static void fillDisc(GuiGraphics g, int cx, int cy, int r, int color) {
        int r2 = r * r;
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.floor(Math.sqrt(r2 - dy * dy));
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private static void drawStatusBar(
            GuiGraphics g, Font font, int x, int y, int w, int h,
            boolean powerOn, boolean working, int horizSources, boolean tankFull, MachineMenu menu
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
        int ledCol;
        String text;
        if (!powerOn) {
            ledCol = 0xFF56626E;
            text = "Выключена";
        } else if (working) {
            ledCol = 0xFF5AE66E;
            text = "Качает · " + menu.getSyncedEffectiveEuPerTick() + " EU/t";
        } else if (tankFull) {
            ledCol = 0xFFFFB844;
            text = "Бак заполнен";
        } else if (horizSources < 2) {
            ledCol = 0xFFFF8838;
            text = "Нужно 2 воды (" + horizSources + "/2)";
        } else {
            ledCol = 0xFFFFB844;
            text = "Мало энергии";
        }
        g.fill(x + 3, y + 3, x + 9, y + h - 3, ledCol);
        TextFitSC.draw(g, font, text, x + 13, y + 3, w - 16, working ? 0xFF9AFFA8 : GuiHoloSC.VALUE);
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
        return LVMachineViewHelperSC.handleTankClearClick(
                menu, clearArm, TANK_INDEX,
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y,
                mouseX - x, mouseY - y, shiftDown
        );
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
        if (LVMachineViewHelperSC.renderTankTooltip(
                g, font, menu, clearArm, TANK_INDEX, "Выходной бак воды",
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y,
                mx, my, mouseX, mouseY
        )) {
            return true;
        }
        return LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY
        );
    }
}
