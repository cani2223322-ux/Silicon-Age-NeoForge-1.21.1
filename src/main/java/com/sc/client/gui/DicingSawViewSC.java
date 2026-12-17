package com.sc.client.gui;

import com.sc.item.ItemToolSC;
import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 2 GUI for Dicing Saw (№ 16 Пила резки пластин, LV):
 * - Left: 3 input slots (14/34/54, 29), "Резка N%" + cyan progress bar, 3 output slots (14/34/54, 89).
 * - Center top: CNC diamond dicing gantry cutaway — steel bridge rails, copper-wound spindle motor
 *   sliding across an iridescent circular silicon wafer with etched golden die grid, spinning diamond
 *   blade, coolant nozzle pipe from right tank spraying blue mist & bright cutting sparks.
 * - Center bottom-left: Diamond blade durability card ("Диск N/M" + 10-segment health bar).
 * - Center bottom-right: Live green load oscilloscope ("-20 EU/t").
 * - Far right inside holo screen: Canon 1.7.10 water coolant tank + 2-click clear button.
 */
final class DicingSawViewSC {

    private static final int TANK_X = 185, TANK_Y = 27, TANK_W = 18, TANK_H = 66;
    private static final int CLEAR_X = 189, CLEAR_Y = 96;

    private DicingSawViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.DICING_SAW;
    }

    static void renderBg(
            GuiGraphics g, Font font, MachineMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            Component title, int x, int y, int mouseX, int mouseY
    ) {
        LVMachineViewHelperSC.drawWindowAndEnergy(g, font, menu, powerWidget, title, x, y, mouseX, mouseY);
        LVMachineViewHelperSC.draw3x3Slots(g, menu, x, y);

        boolean powerOn = menu.isSyncedPowerOn();
        boolean working = powerOn && menu.isSyncedWorking();
        float progress = LVMachineViewHelperSC.progress(menu);
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;
        boolean hasWater = !menu.getSyncedFluid(0).isEmpty();
        ItemStack blade = findBlade(menu);

        String label = working
                ? "Резка " + Math.round(progress * 100.0F) + "%"
                : (powerOn ? "Резка 0%" : "Выкл");
        TextFitSC.drawCentered(g, font, label, x + 42, y + 56, 62,
                working ? 0xFF66EEFF : GuiHoloSC.LABEL);
        GuiHoloSC.bar(g, x + 13, y + 68, 58, 7,
                working ? progress : 0.0F, 12, 0xFF42DCFF);
        g.fill(x + 76, y + 25, x + 77, y + 112, 0xFF1F4D60);

        // Layer 1: CNC gantry rails, silicon wafer chuck & coolant nozzle
        Gui25DSceneSC.draw(g, "dicing_saw", 176, 128,
                x + 81, y + 25, 100, 56, working, powerOn);

        // Layer 2: real sliding spindle carriage + diamond blade moving left-right along gantry rails!
        int slideX = working ? Math.round((float) Math.sin(anim * 0.22F) * 14.0F) : 0;
        int headX = x + 81 + slideX;
        g.enableScissor(x + 81, y + 25, x + 181, y + 81);
        try {
            Gui25DSceneSC.draw(g, "dicing_saw_head", 176, 128,
                    headX, y + 25, 100, 56, working, powerOn);
        } finally {
            g.disableScissor();
        }

        if (working) {
            int cx = x + 131 + slideX;
            int cy = y + 59;

            // Spinning diamond blade rim flicker & laser scribe line on wafer
            int rimCol = (((int) (anim * 2.0F)) % 2 == 0) ? 0xCCF4FFFF : 0xAA66E6FF;
            g.fill(cx - 1, cy - 8, cx + 1, cy + 2, rimCol);
            g.fill(Math.min(x + 115, cx), cy + 1, Math.max(x + 115, cx), cy + 2, 0xAA56E8FF);

            Gui25DSceneSC.drawPulseAura(g, cx, cy, 4, anim, 0xFF42E8FF);
            Gui25DSceneSC.drawSparks(g, cx, cy, 7, 4, anim * 1.4F, 0xFF7AF6FF, 7);

            if (hasWater) {
                // Dynamic coolant spray from top-right nozzle (x+148, y+38) directly onto moving cut point (cx, cy)
                int nozX = x + 148;
                int nozY = y + 38;
                for (int i = 0; i < 7; i++) {
                    float t = (anim * 0.12F + i / 7.0F) % 1.0F;
                    int px = nozX + Math.round((cx - nozX) * t);
                    int py = nozY + Math.round((cy - nozY) * t);
                    g.fill(px, py, px + 2, py + 2, 0x9942CFFF);
                    g.fill(px, py, px + 1, py + 1, 0xEED8FFFF);
                }
            }
        }

        drawBladeCard(g, font, x + 81, y + 84, 48, 28, blade);

        LVMachineViewHelperSC.drawOscilloscope(
                g, font, x + 132, y + 84, 48, 28,
                anim, working, powerOn, menu.getSyncedEffectiveEuPerTick(), null
        );

        LVMachineViewHelperSC.drawCompactTankWithClear(
                g, menu, clearArm, 0, x, y,
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y,
                mouseX - x, mouseY - y
        );
    }

    private static void drawCncDicingScene(
            GuiGraphics g, int x, int y, int w, int h, float anim,
            boolean working, boolean hasWater, float progress, boolean hasBlade
    ) {
        // Circular wafer chuck (flattened ellipse)
        int cx = x + 48;
        int cy = y + 36;
        fillEllipse(g, cx, cy + 3, 36, 15, LVMachineViewHelperSC.STEEL_DARK);
        fillEllipse(g, cx, cy, 36, 15, LVMachineViewHelperSC.STEEL_MID);
        fillEllipse(g, cx, cy, 32, 13, 0xFF465E88);
        fillEllipse(g, cx, cy, 29, 11, 0xFF6C7EC4);
        // Iridescent silicon sheen gradient bands
        fillEllipse(g, cx + 6, cy + 2, 16, 6, 0x66A864D8);
        fillEllipse(g, cx - 8, cy - 2, 14, 5, 0x5556D8F8);

        // Etched golden die grid across the wafer
        for (int gx = cx - 22; gx <= cx + 22; gx += 6) {
            g.fill(gx, cy - 8, gx + 1, cy + 9, 0x55203048);
        }
        for (int gy = cy - 7; gy <= cy + 7; gy += 4) {
            g.fill(cx - 24, gy, cx + 24, gy + 1, 0x55203048);
        }
        for (int gx = cx - 20; gx <= cx + 18; gx += 6) {
            for (int gy = cy - 6; gy <= cy + 5; gy += 4) {
                g.fill(gx, gy, gx + 3, gy + 2, 0xFFD8A848);
            }
        }

        // Steel CNC gantry uprights & twin bridge rails
        g.fill(x + 4, y + 12, x + 10, y + 38, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + w - 14, y + 12, x + w - 8, y + 38, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + 4, y + 12, x + w - 8, y + 15, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + 4, y + 17, x + w - 8, y + 20, LVMachineViewHelperSC.STEEL_SHADOW);

        // Coolant feed pipe from far-right tank to nozzle
        g.fill(x + 68, y + 5, x + w + 4, y + 8, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + 68, y + 5, x + w + 4, y + 6, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + 66, y + 6, x + 70, y + 16, LVMachineViewHelperSC.STEEL_LIGHT);

        // Sliding copper-wound spindle carriage
        int sx = cx + (working ? (int) Math.round(Math.sin(anim * 0.25F) * 14.0) : 0);
        g.fill(sx - 7, y + 8, sx + 8, y + 23, LVMachineViewHelperSC.BRASS_DARK);
        g.fill(sx - 6, y + 9, sx + 7, y + 21, 0xFFD07A3C);
        g.fill(sx - 4, y + 9, sx - 2, y + 21, 0xFFF0A662);
        g.fill(sx - 7, y + 6, sx + 8, y + 9, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(sx - 5, y + 21, sx + 6, y + 26, LVMachineViewHelperSC.STEEL_MID);

        // Spinning diamond dicing blade
        if (hasBlade || working) {
            int by = y + 31;
            int bladeCol = working && (((int) anim) % 2 == 0) ? 0xFFA8F4FF : 0xFF7AD4E8;
            g.fill(sx - 1, by - 7, sx + 2, by + 7, bladeCol);
            g.fill(sx - 4, by - 5, sx + 5, by + 5, 0x668CEEFF);
            g.fill(sx - 1, by - 1, sx + 2, by + 2, LVMachineViewHelperSC.STEEL_DARK);

            if (working) {
                // Cyan coolant jet from nozzle to cut point
                if (hasWater) {
                    for (int step = 0; step < 16; step++) {
                        int jx = (x + 67) + (sx - (x + 67)) * step / 16;
                        int jy = (y + 15) + (by + 4 - (y + 15)) * step / 16;
                        g.fill(jx, jy, jx + 2, jy + 2, 0xAA66E6FF);
                    }
                }
                // Cutting sparks & laser scribe glow
                int sp = ((int) (anim * 1.5F)) % 4;
                g.fill(sx - 7 + sp, by + 4, sx - 5 + sp, by + 6, 0xFFE8FFFF);
                g.fill(sx + 4 - sp, by + 3, sx + 6 - sp, by + 5, 0xFF72F0FF);
                g.fill(sx - 2, by + 5, sx + 3, by + 7, 0xFFFFFFFF);
            }
        }
    }

    private static void fillEllipse(GuiGraphics g, int cx, int cy, int rx, int ry, int color) {
        for (int dy = -ry; dy <= ry; dy++) {
            double norm = (double) dy / ry;
            int dx = (int) Math.floor(rx * Math.sqrt(Math.max(0.0, 1.0 - norm * norm)));
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private static void drawBladeCard(
            GuiGraphics g, Font font, int x, int y, int w, int h, ItemStack blade
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
        if (blade.isEmpty()) {
            TextFitSC.drawCentered(g, font, "Нет лезвия", x + w / 2, y + 6, w - 4, GuiHoloSC.WARN);
            GuiHoloSC.bar(g, x + 4, y + 17, w - 8, 6, 0.0F, 10, 0xFF3A4652);
            return;
        }
        int max = Math.max(1, blade.getMaxDamage());
        int left = Math.max(0, max - blade.getDamageValue());
        float frac = (float) left / max;
        int col = frac > 0.5F ? 0xFF5AE66E : (frac > 0.2F ? 0xFFF0C040 : 0xFFE63C3C);
        TextFitSC.drawCentered(g, font, "Лезвие " + left + "/" + max, x + w / 2, y + 5, w - 4, 0xFFE8F4FF);
        GuiHoloSC.bar(g, x + 4, y + 17, w - 8, 6, frac, 10, col);
    }

    private static ItemStack findBlade(MachineMenu menu) {
        for (int i = 0; i < 3; i++) {
            ItemStack st = menu.getSlot(i).getItem();
            if (!st.isEmpty() && st.getItem() instanceof ItemToolSC) {
                return st;
            }
        }
        return ItemStack.EMPTY;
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
                g, font, menu, clearArm, 0, "Бак охлаждающей воды",
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y,
                mx, my, mouseX, mouseY
        )) {
            return true;
        }
        if (GuiBigSC.isOver(81, 84, 48, 28, mx, my)) {
            ItemStack blade = findBlade(menu);
            if (blade.isEmpty()) {
                g.renderTooltip(font, Component.literal("Вставьте алмазное лезвие в один из входов"), mouseX, mouseY);
            } else {
                int max = Math.max(1, blade.getMaxDamage());
                int left = Math.max(0, max - blade.getDamageValue());
                g.renderTooltip(font, Component.literal("Алмазное лезвие: " + left + " / " + max), mouseX, mouseY);
            }
            return true;
        }
        return LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY
        );
    }
}
