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
 * Approved Variant 3 GUI for Ore Washer (№ 11 Промыватель руды, LV):
 * - Left: Canon 1.7.10 water tank (x=13..29, y=28..92) + 2-click clear button (y=96)
 * - Overhead steel water pipe with glowing blue sight-glass feeding 4 spray nozzles
 * - Upper-middle: 3 input slots (46/66/86, 40) above an animated steel ore belt conveyor
 * - Lower-middle: "Промывка · N%" card with 12-segment cyan bar + EU/t & cycle time
 * - Right: glass-and-steel spray chamber cutaway with 4 live water jets, splashing droplets,
 *   perforated mesh grate with ore chunks, and shimmering water sump above 3 output slots (128/148/168, 91).
 */
final class OreWasherViewSC {

    private static final int TANK_X = 13, TANK_Y = 28, TANK_W = 16, TANK_H = 65;
    private static final int CLEAR_X = 15, CLEAR_Y = 96;

    private static final int CHAMBER_X = 114, CHAMBER_Y = 34, CHAMBER_W = 88, CHAMBER_H = 51;
    private static final int PROG_X = 36, PROG_Y = 76, PROG_W = 73, PROG_H = 33;

    private OreWasherViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.ORE_WASHER;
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

        boolean powerOn = menu.isSyncedPowerOn();
        boolean working = powerOn && menu.isSyncedWorking();
        float progress = LVMachineViewHelperSC.progress(menu);
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;
        boolean hasWater = !menu.getSyncedFluid(0).isEmpty();
        boolean hasInput = menu.getSlot(0).hasItem() || menu.getSlot(1).hasItem() || menu.getSlot(2).hasItem();

        double mx = mouseX - x;
        double my = mouseY - y;

        // Left Canon water tank + 2-click clear button.
        LVMachineViewHelperSC.drawCompactTankWithClear(
                g, menu, clearArm, 0, x, y,
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y, mx, my
        );

        // Overhead steel pipe from tank to spray nozzles + blue flow sight-glass.
        int py = y + 25;
        g.fill(x + 29, py, x + 195, py + 4, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + 29, py, x + 195, py + 1, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + 29, py + 3, x + 195, py + 4, LVMachineViewHelperSC.STEEL_DARK);
        // Sight glass at x+66
        g.fill(x + 64, py - 2, x + 74, py + 6, LVMachineViewHelperSC.STEEL_DARK);
        g.fill(x + 65, py - 1, x + 73, py + 5, LVMachineViewHelperSC.STEEL_LIGHT);
        int glassCol = hasWater
                ? (working ? 0xFF42C8FF : 0xFF2878A8)
                : 0xFF142430;
        g.fill(x + 66, py, x + 72, py + 4, glassCol);
        if (working && hasWater) {
            int pulse = ((int) (anim * 0.6F)) % 4;
            g.fill(x + 66 + pulse, py + 1, x + 68 + pulse, py + 3, 0xFFB8F0FF);
        }

        // 3 input slots + 3 output slots.
        LVMachineViewHelperSC.draw3x3Slots(g, menu, x, y);

        // Animated steel feeder conveyor under the 3 input slots (y=61..70).
        drawConveyor(g, x + 35, y + 61, 79, 9, anim, working, hasInput);

        // Lower-left progress & telemetry card.
        drawProgressCard(g, font, x + PROG_X, y + PROG_Y, PROG_W, PROG_H, progress, working, powerOn, hasWater, menu);

        // Right glass-and-steel spray chamber cutaway.
        drawSprayChamber(g, x + CHAMBER_X, y + CHAMBER_Y, CHAMBER_W, CHAMBER_H, anim, working, hasWater, hasInput, progress);
    }

    private static void drawConveyor(
            GuiGraphics g, int x, int y, int w, int h, float anim, boolean working, boolean hasInput
    ) {
        g.fill(x, y, x + w, y + h, LVMachineViewHelperSC.STEEL_DARK);
        g.fill(x + 1, y + 1, x + w - 1, y + 4, 0xFF424B56);
        int shift = working ? ((int) (anim * 0.8F)) % 6 : 0;
        for (int tx = x + 2 + shift; tx < x + w - 2; tx += 6) {
            g.fill(tx, y + 1, tx + 2, y + 4, 0xFF6B7785);
        }
        g.fill(x + 1, y + 4, x + w - 1, y + h - 1, LVMachineViewHelperSC.STEEL_SHADOW);
        for (int rx = x + 6; rx < x + w - 5; rx += 12) {
            g.fill(rx, y + 5, rx + 3, y + 8, LVMachineViewHelperSC.STEEL_LIGHT);
            g.fill(rx + 1, y + 6, rx + 2, y + 7, LVMachineViewHelperSC.STEEL_DARK);
        }
        if (hasInput) {
            int ox = working ? x + 8 + ((int) (anim * 1.1F)) % Math.max(1, w - 18) : x + w - 14;
            g.fill(ox, y - 4, ox + 7, y + 1, 0xFF7D5840);
            g.fill(ox + 1, y - 3, ox + 5, y, 0xFFD97B48);
            g.fill(ox + 2, y - 2, ox + 4, y - 1, 0xFF54C8B4);
        }
    }

    private static void drawProgressCard(
            GuiGraphics g, Font font, int x, int y, int w, int h,
            float progress, boolean working, boolean powerOn, boolean hasWater, MachineMenu menu
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
        String head = !powerOn ? "Выкл"
                : !hasWater ? "Нет воды"
                : working ? "Промывка " + Math.round(progress * 100.0F) + "%"
                : "Ожидание";
        int hCol = working ? 0xFF56E8FF : (!powerOn ? GuiHoloSC.IDLE : (!hasWater ? GuiHoloSC.WARN : GuiHoloSC.LABEL));
        TextFitSC.draw(g, font, head, x + 4, y + 4, w - 8, hCol);

        GuiHoloSC.bar(g, x + 4, y + 14, w - 8, 6, working ? progress : 0.0F, 12, 0xFF3FD8FF);

        float sec = Math.max(0.1F, menu.getSyncedTotalTicks() / 20.0F);
        String foot = menu.getSyncedEffectiveEuPerTick() + " EU/t · " + String.format("%.1fс", sec);
        TextFitSC.draw(g, font, foot, x + 4, y + 23, w - 8, GuiHoloSC.LABEL);
    }

    private static void drawSprayChamber(
            GuiGraphics g, int x, int y, int w, int h, float anim,
            boolean working, boolean hasWater, boolean hasInput, float progress
    ) {
        // Steel outer frame
        g.fill(x, y, x + w, y + h, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x, y, x + w, y + 2, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x, y + h - 2, x + w, y + h, LVMachineViewHelperSC.STEEL_DARK);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xFF0A1D2B);

        // 4 overhead spray nozzles
        int[] nozzles = {x + 14, x + 34, x + 54, x + 74};
        for (int i = 0; i < nozzles.length; i++) {
            int nx = nozzles[i];
            g.fill(nx - 2, y - 5, nx + 2, y + 4, LVMachineViewHelperSC.STEEL_LIGHT);
            g.fill(nx - 3, y + 2, nx + 3, y + 5, LVMachineViewHelperSC.STEEL_DARK);

            if (working && hasWater) {
                int wave = ((int) (anim * 1.4F + i * 3)) % 4;
                // Spray cone
                g.fill(nx - 1, y + 5, nx + 1, y + 27, 0xCC70E4FF);
                g.fill(nx - 3, y + 14, nx + 3, y + 28, 0x6640B8F0);
                g.fill(nx - 5, y + 22, nx + 5, y + 29, 0x4488F0FF);
                // Falling droplet highlights
                int dy = y + 6 + ((int) (anim * 2.2F + i * 7)) % 20;
                g.fill(nx - 1, dy, nx + 1, dy + 2, 0xFFE6FAFF);
                // Splash sparks on mesh grate
                g.fill(nx - 4 + wave, y + 25, nx - 2 + wave, y + 27, 0xFFD8F8FF);
                g.fill(nx + 2 - wave, y + 24, nx + 4 - wave, y + 26, 0xFFB8F0FF);
            }
        }

        // Perforated mesh grate at y+28..33
        int gy = y + 28;
        g.fill(x + 4, gy, x + w - 4, gy + 4, LVMachineViewHelperSC.STEEL_SHADOW);
        for (int gx = x + 6; gx < x + w - 6; gx += 4) {
            g.fill(gx, gy + 1, gx + 2, gy + 3, 0xFF102838);
        }

        // Ore chunks resting on the grate (become brighter/cleaner as progress advances)
        if (hasInput || working) {
            int[] ores = {x + 17, x + 41, x + 64};
            int cleanCol = progress > 0.6F ? 0xFFE8A068 : 0xFFC0683C;
            for (int i = 0; i < ores.length; i++) {
                int ox = ores[i] + (working ? (((int) anim + i) % 2) : 0);
                g.fill(ox, gy - 4, ox + 9, gy, 0xFF5A4034);
                g.fill(ox + 1, gy - 3, ox + 8, gy - 1, cleanCol);
                g.fill(ox + 3, gy - 3, ox + 5, gy - 2, 0xFF66E8D8);
            }
        }

        // Bottom water sump basin
        int sy = y + 36;
        int sh = h - 39;
        if (hasWater) {
            g.fill(x + 4, sy, x + w - 4, sy + sh, 0xFF1E78B8);
            g.fill(x + 4, sy, x + w - 4, sy + 2, working ? 0xFF64D8FF : 0xFF3E9AD0);
            if (working) {
                int ripple = ((int) (anim * 0.9F)) % 10;
                for (int rx = x + 8 + ripple; rx < x + w - 10; rx += 14) {
                    g.fill(rx, sy + 3, rx + 5, sy + 4, 0xAA98EEFF);
                }
            }
        } else {
            g.fill(x + 4, sy, x + w - 4, sy + sh, 0xFF0E1B26);
        }

        // Subtle glass reflection
        g.fill(x + 5, y + 4, x + 7, y + 24, 0x22FFFFFF);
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
                menu, clearArm, 0,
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
                g, font, menu, clearArm, 0, "Бак промывочной воды",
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
