package com.sc.client.gui;

import com.sc.item.ItemToolSC;
import com.sc.machine.MachineType;
import com.sc.machine.SCToolType;
import com.sc.menu.MachineMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

final class HighTierMachineViewSC {

    private static final int TANK_X = 186;
    private static final int TANK_Y = 27;
    private static final int TANK_W = 15;
    private static final int TANK_H = 66;
    private static final int CLEAR_X = 188;
    private static final int CLEAR_Y = 96;

    private static final int MODE_X = 80;
    private static final int MODE_Y = 82;
    private static final int MODE_W = 102;
    private static final int MODE_H = 17;

    private static final int MASS_MAX = 256;

    private static final int DARK = 0xFF080B18;
    private static final int GRID = 0xFF182039;
    private static final int FRAME = 0xFF494578;
    private static final int VIOLET = 0xFFAD72FF;
    private static final int PURPLE = 0xFF7541DB;
    private static final int MAGENTA = 0xFFFF63EA;
    private static final int CYAN = 0xFF61EDFF;
    private static final int WHITE = 0xFFF1EDFF;
    private static final int MUTED = 0xFF8293AB;
    private static final int GREEN = 0xFF65EAA3;
    private static final int AMBER = 0xFFFFC45B;
    private static final int RED = 0xFFFF626E;

    private HighTierMachineViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.MATTER_COMPRESSOR
                || type == MachineType.EUV_LITHOGRAPH;
    }

    static void renderBg(
            GuiGraphics g, Font font, MachineMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            Component title, int x, int y, int mouseX, int mouseY
    ) {
        LVMachineViewHelperSC.drawWindowAndEnergy(
                g, font, menu, powerWidget, title, x, y, mouseX, mouseY
        );
        LVMachineViewHelperSC.draw3x3Slots(g, menu, x, y);

        boolean compressor = menu.getSyncedMachineType() == MachineType.MATTER_COMPRESSOR;
        boolean active = menu.isSyncedPowerOn() && menu.isSyncedWorking();
        float time = (Util.getMillis() % 600000L) / 1000.0F;
        double mx = mouseX - x;
        double my = mouseY - y;

        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 0);
            drawProgress(g, font, menu, compressor);
            if (compressor) {
                drawPress(g, menu, time, active);
                drawModeButton(g, font, menu, mx, my);
            } else {
                drawOptics(g, time, active && !menu.isSyncedCoolingDown());
                drawDieMap(g, font, menu, time);
                drawMask(g, font, menu);
            }
            drawConsumption(g, font, menu, compressor, active);
        } finally {
            g.pose().popPose();
        }

        LVMachineViewHelperSC.drawCompactTankWithClear(
                g, menu, clearArm, compressor ? 2 : 0, x, y,
                TANK_X, TANK_Y, TANK_W, TANK_H,
                CLEAR_X, CLEAR_Y, mx, my
        );
    }

    private static void drawProgress(
            GuiGraphics g, Font font, MachineMenu menu, boolean compressor
    ) {
        long mass = Math.clamp(menu.getSyncedMatterMass(), 0L, (long) MASS_MAX);
        float progress = compressor
                ? LVMachineViewHelperSC.fraction(mass, MASS_MAX)
                : LVMachineViewHelperSC.progress(menu);
        String label = compressor
                ? "Масса " + mass + "/" + MASS_MAX
                : "ЭУФ " + (int) (progress * 100.0F) + "%";

        LVMachineViewHelperSC.drawCard(g, 11, 51, 61, 31);
        TextFitSC.drawCentered(g, font, label, 41, 55, 57, WHITE);
        drawSegments(g, 14, 67, 55, 7, 14, progress, VIOLET);
        g.fill(14, 76, 69, 77, 0xFF32254E);
        int width = Math.round(progress * 55);
        if (width > 0) {
            g.fill(14, 76, 14 + width, 77, compressor ? MAGENTA : CYAN);
        }
    }

    private static void drawSegments(
            GuiGraphics g, int x, int y, int w, int h,
            int count, float fraction, int color
    ) {
        float value = Math.clamp(fraction, 0.0F, 1.0F) * count;
        for (int i = 0; i < count; i++) {
            int left = x + i * w / count;
            int right = x + (i + 1) * w / count - 1;
            g.fill(left, y, right, y + h, 0xFF282440);
            float part = Math.clamp(value - i, 0.0F, 1.0F);
            if (part > 0.0F) {
                int end = left + (int) Math.ceil((right - left) * part);
                g.fill(left, y, end, y + h, color);
                g.fill(left, y, end, y + 1, 0x77FFFFFF);
                g.fill(left, y + h - 1, end, y + h, 0x55000000);
            }
        }
    }

    private static void drawPress(
            GuiGraphics g, MachineMenu menu, float time, boolean active
    ) {
        LVMachineViewHelperSC.drawCard(g, 80, 25, 102, 54);
        g.fill(82, 27, 180, 77, DARK);

        for (int i = 87; i < 180; i += 9) {
            g.fill(i, 28, i + 1, 76, GRID);
        }
        for (int i = 33; i < 77; i += 9) {
            g.fill(83, i, 179, i + 1, GRID);
        }

        float pulse = active ? 0.5F + 0.5F * (float) Math.sin(time * 4.0F) : 0.0F;
        int travel = Math.round(pulse * 5);
        int glow = active ? MAGENTA : 0xFF684880;

        for (int side : new int[]{85, 171}) {
            g.fill(side, 28, side + 6, 76, LVMachineViewHelperSC.STEEL_SHADOW);
            g.fill(side + 1, 28, side + 3, 76, LVMachineViewHelperSC.STEEL_FACE);
            g.fill(side + 4, 29, side + 5, 75, FRAME);
            for (int i = 31; i < 75; i += 7) {
                g.fill(side, i, side + 6, i + 2, LVMachineViewHelperSC.STEEL_DARK);
                g.fill(side + 2, i, side + 4, i + 1, glow);
            }
        }

        drawPiston(g, 27, 1, travel, glow);
        drawPiston(g, 77, -1, travel, glow);

        if (active) {
            for (int i = 0; i < 24; i++) {
                float phase = (time * 0.85F + i * 0.137F) % 1.0F;
                int dir = (i & 1) == 0 ? 1 : -1;
                int px = 131 + dir * Math.round(35 * (1.0F - phase));
                int py = 52 + Math.round((float) Math.sin(i * 2.4F + time * 3)
                        * 12 * (1.0F - phase));
                int color = i % 3 == 0 ? CYAN : VIOLET;
                g.fill(px - 1, py, px + 2, py + 1, 0x667F4FD9);
                g.fill(px, py, px + 1, py + 1, color);
            }
        }

        float mass = LVMachineViewHelperSC.fraction(menu.getSyncedMatterMass(), MASS_MAX);
        int radius = 4 + Math.round(mass * 2) + (active ? 1 : 0);
        int ry = Math.max(3, radius - Math.round(pulse * 2));
        ellipse(g, 131, 52, radius + 7, ry + 5, active ? 0x337F32EF : 0x223A225F);
        ellipse(g, 131, 52, radius + 3, ry + 2, active ? 0x77832CF2 : 0x44392657);
        ellipse(g, 131, 52, radius, ry, active ? PURPLE : 0xFF493462);
        ellipse(g, 131, 52, radius - 2, ry - 1, glow);
        ellipse(g, 130, 51, 2, 1, active ? WHITE : VIOLET);
    }

    private static void drawPiston(
            GuiGraphics g, int base, int dir, int travel, int glow
    ) {
        pistonPart(g, 95, 167, base, dir, 0, 4, LVMachineViewHelperSC.STEEL_MID);
        pistonPart(g, 97, 165, base, dir, 0, 1, LVMachineViewHelperSC.STEEL_HI);
        pistonPart(g, 115, 147, base, dir, 4, 10 + travel, LVMachineViewHelperSC.STEEL_SHADOW);
        pistonPart(g, 119, 124, base, dir, 4, 10 + travel, LVMachineViewHelperSC.STEEL_LIGHT);
        pistonPart(g, 136, 140, base, dir, 4, 10 + travel, LVMachineViewHelperSC.STEEL_FACE);
        pistonPart(g, 129, 133, base, dir, 4, 10 + travel, glow);
        pistonPart(g, 105, 157, base, dir, 9 + travel, 14 + travel, LVMachineViewHelperSC.STEEL_MID);
        pistonPart(g, 107, 155, base, dir, 10 + travel, 11 + travel, LVMachineViewHelperSC.STEEL_HI);
        pistonPart(g, 111, 151, base, dir, 14 + travel, 15 + travel, glow);

        for (int i = 108; i < 155; i += 8) {
            pistonPart(g, i, i + 3, base, dir, 12 + travel, 14 + travel, 0xFF28243B);
        }
    }

    private static void pistonPart(
            GuiGraphics g, int left, int right, int base,
            int dir, int from, int to, int color
    ) {
        int a = base + dir * from;
        int b = base + dir * to;
        g.fill(left, Math.min(a, b), right, Math.max(a, b), color);
    }

    private static void ellipse(
            GuiGraphics g, int cx, int cy, int rx, int ry, int color
    ) {
        for (int dy = -ry; dy <= ry; dy++) {
            double p = (double) dy / ry;
            int dx = (int) Math.round(rx * Math.sqrt(Math.max(0.0, 1.0 - p * p)));
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private static void drawModeButton(
            GuiGraphics g, Font font, MachineMenu menu, double mx, double my
    ) {
        boolean liquid = menu.isSyncedLiquidMatterMode();
        boolean hover = GuiBigSC.isOver(MODE_X, MODE_Y, MODE_W, MODE_H, mx, my);
        int color = liquid ? CYAN : VIOLET;
        g.fill(80, 82, 182, 99, hover ? WHITE : color);
        g.fillGradient(81, 83, 181, 98,
                hover ? 0xFF403963 : 0xFF282643,
                hover ? 0xFF232F52 : 0xFF14172B);
        g.fill(83, 86, 85, 95, color);
        g.fill(177, 86, 179, 95, color);
        TextFitSC.drawCentered(g, font,
                liquid ? "Режим: Жидкость" : "Режим: Капсулы",
                131, 86, 88, hover ? WHITE : color);
    }

    private static void drawOptics(GuiGraphics g, float time, boolean active) {
        LVMachineViewHelperSC.drawCard(g, 80, 25, 51, 54);
        g.fill(82, 27, 129, 77, DARK);
        for (int i = 87; i < 129; i += 7) {
            g.fill(i, 28, i + 1, 76, GRID);
        }

        g.fill(85, 29, 100, 36, LVMachineViewHelperSC.STEEL_MID);
        g.fill(86, 30, 99, 31, LVMachineViewHelperSC.STEEL_HI);
        g.fill(88, 32, 97, 35, active ? VIOLET : FRAME);
        g.fill(91, 36, 95, 39, active ? MAGENTA : MUTED);

        int beam = active ? VIOLET : 0xFF393253;
        int reflected = active ? CYAN : 0xFF284052;
        drawBeam(g, 93, 38, 118, 43, beam, active, time, 0.0F);
        drawBeam(g, 118, 43, 91, 52, reflected, active, time, 0.25F);
        drawBeam(g, 91, 52, 119, 59, beam, active, time, 0.5F);
        drawBeam(g, 119, 59, 105, 69, reflected, active, time, 0.75F);

        drawMirror(g, 119, 43, 1);
        drawMirror(g, 90, 52, -1);
        drawMirror(g, 120, 59, 1);

        g.fill(87, 72, 124, 76, LVMachineViewHelperSC.STEEL_SHADOW);
        g.fill(90, 72, 121, 73, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(93, 69, 118, 72, 0xFF5453A0);
        g.fill(95, 68, 116, 70, active ? CYAN : MUTED);
        for (int i = 96; i < 116; i += 4) {
            g.fill(i, 69, i + 1, 72, 0xFF323057);
        }
        if (active) {
            ellipse(g, 105, 68, 6, 2, 0x5589DFFF);
            g.fill(104, 67, 107, 70, WHITE);
        }
    }

    private static void drawMirror(GuiGraphics g, int x, int y, int slope) {
        for (int i = -4; i <= 4; i++) {
            int px = x + slope * Math.floorDiv(i, 2);
            g.fill(px - 2, y + i, px + 3, y + i + 1, 0xFF465375);
            g.fill(px - 1, y + i, px + 1, y + i + 1, 0xFFB7CBED);
            g.fill(px, y + i, px + 1, y + i + 1, CYAN);
        }
    }

    private static void drawBeam(
            GuiGraphics g, int x1, int y1, int x2, int y2,
            int color, boolean active, float time, float offset
    ) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        float pulse = (time * 1.8F + 1.0F - offset) % 1.0F;
        for (int i = 0; i <= steps; i++) {
            float t = (float) i / steps;
            int px = x1 + Math.round((x2 - x1) * t);
            int py = y1 + Math.round((y2 - y1) * t);
            if (active) {
                g.fill(px, py - 1, px + 1, py + 2, 0x448D6EFF);
            }
            g.fill(px, py, px + 1, py + 1,
                    active && Math.abs(t - pulse) < 0.10F ? WHITE : color);
        }
    }

    private static void drawDieMap(
            GuiGraphics g, Font font, MachineMenu menu, float time
    ) {
        LVMachineViewHelperSC.drawCard(g, 133, 25, 49, 54);
        float progress = LVMachineViewHelperSC.progress(menu);
        int completed = (int) (progress * 25);
        boolean cooling = menu.isSyncedCoolingDown();
        boolean scanning = menu.isSyncedWorking() && menu.isSyncedPowerOn() && !cooling;
        g.fill(139, 27, 176, 64, DARK);

        for (int i = 0; i < 25; i++) {
            int row = i / 5;
            int col = (row & 1) == 0 ? i % 5 : 4 - i % 5;
            int px = 140 + col * 7;
            int py = 28 + row * 7;
            boolean done = i < completed;
            boolean current = i == completed && scanning;
            int color = done ? PURPLE : 0xFF252941;
            if (current) {
                color = Math.sin(time * 12) > 0 ? CYAN : VIOLET;
            }
            g.fill(px, py, px + 6, py + 6, color);
            g.fill(px + 1, py + 1, px + 5, py + 2, done ? CYAN : 0xFF454766);
            g.fill(px + 1, py + 3, px + 3, py + 5, done ? VIOLET : GRID);
            if (current) {
                g.fill(px + 3, py, px + 4, py + 6, WHITE);
            }
        }

        int heat = Math.clamp(menu.getSyncedHeat(), 0, 100);
        int heatColor = cooling ? CYAN : heat >= 85 ? RED : heat >= 60 ? AMBER : GREEN;
        TextFitSC.drawCentered(g, font, cooling ? "Охлаждение" : "Нагрев " + heat + "%",
                157, 64, 45, heatColor);
        drawSegments(g, 136, 73, 43, 3, 10, heat / 100.0F, heatColor);
    }

    private static ItemStack findMask(MachineMenu menu) {
        for (int i = 0; i < 3; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (ItemToolSC.typeOf(stack) == SCToolType.EUV_MASK) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void drawMask(GuiGraphics g, Font font, MachineMenu menu) {
        ItemStack mask = findMask(menu);
        int max = mask.isEmpty() ? 0 : mask.getMaxDamage();
        int remaining = Math.clamp(max - mask.getDamageValue(), 0, max);
        float fraction = LVMachineViewHelperSC.fraction(remaining, max);
        int color = fraction > 0.5F ? GREEN : fraction > 0.2F ? AMBER : RED;

        LVMachineViewHelperSC.drawCard(g, 80, 82, 102, 18);
        String label = mask.isEmpty() ? "Нет ЭУФ-маски" : "ЭУФ-маска " + remaining + "/" + max;
        TextFitSC.drawCentered(g, font, label, 131, 84, 96, mask.isEmpty() ? MUTED : WHITE);
        drawSegments(g, 84, 94, 94, 4, 10, fraction, color);
    }

    private static void drawConsumption(
            GuiGraphics g, Font font, MachineMenu menu, boolean compressor, boolean active
    ) {
        long eu = menu.getSyncedEffectiveEuPerTick();
        if (eu <= 0) {
            eu = compressor ? 2048L : 8000L;
        }
        String value = String.format(java.util.Locale.ROOT, "%,d", eu).replace(',', ' ');
        TextFitSC.drawCentered(g, font, value + " EU/t", 131, 102, 100, active ? CYAN : MUTED);
    }

    static boolean mouseClicked(
            MachineMenu menu, GuiBigSC.ClearArmState clearArm,
            double mouseX, double mouseY, int button,
            int x, int y, boolean shiftDown
    ) {
        MachineType type = menu.getSyncedMachineType();
        if (button != 0 || !handles(type)) {
            return false;
        }
        double mx = mouseX - x;
        double my = mouseY - y;
        boolean compressor = type == MachineType.MATTER_COMPRESSOR;
        if (compressor && GuiBigSC.isOver(MODE_X, MODE_Y, MODE_W, MODE_H, mx, my)) {
            LVMachineViewHelperSC.sendButton(menu, MachineMenu.BTN_TOGGLE_MATTER_MODE);
            return true;
        }
        return LVMachineViewHelperSC.handleTankClearClick(
                menu, clearArm, compressor ? 2 : 0,
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y, mx, my, shiftDown
        );
    }

    static boolean renderTooltip(
            GuiGraphics g, Font font, MachineMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            @Nullable Slot hoveredSlot, int x, int y, int mouseX, int mouseY
    ) {
        if (hoveredSlot != null || !handles(menu.getSyncedMachineType())) {
            return false;
        }
        if (LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY)) {
            return true;
        }

        double mx = mouseX - x;
        double my = mouseY - y;
        boolean compressor = menu.getSyncedMachineType() == MachineType.MATTER_COMPRESSOR;
        if (LVMachineViewHelperSC.renderTankTooltip(
                g, font, menu, clearArm, compressor ? 2 : 0,
                compressor ? "Жидкая материя" : "Криптон / СМ",
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y, mx, my, mouseX, mouseY)) {
            return true;
        }

        String message;
        if (compressor && GuiBigSC.isOver(MODE_X, MODE_Y, MODE_W, MODE_H, mx, my)) {
            message = menu.isSyncedLiquidMatterMode()
                    ? "Переключить на производство капсул"
                    : "Переключить на производство жидкой материи";
        } else if (!compressor && GuiBigSC.isOver(80, 25, 51, 54, mx, my)) {
            message = "ЭУФ-излучение, длина волны 13,5 нм";
        } else if (!compressor && GuiBigSC.isOver(133, 25, 49, 54, mx, my)) {
            message = "Нагрев " + menu.getSyncedHeat() + "%"
                    + (menu.isSyncedCoolingDown() ? " — охлаждение" : "");
        } else if (!compressor && GuiBigSC.isOver(80, 82, 102, 18, mx, my)) {
            ItemStack mask = findMask(menu);
            message = mask.isEmpty() ? "Установите ЭУФ-маску во входной слот"
                    : "Остаток ресурса ЭУФ-маски: "
                    + Math.max(0, mask.getMaxDamage() - mask.getDamageValue())
                    + " из " + mask.getMaxDamage();
        } else {
            return false;
        }
        g.renderTooltip(font, Component.literal(message).withStyle(ChatFormatting.AQUA),
                mouseX, mouseY);
        return true;
    }
}
