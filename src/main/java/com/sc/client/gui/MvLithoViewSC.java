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
 * №34 Печь окисления — вариант 5.
 * №35 Нанесение фоторезиста — вариант 5.
 * №36 Ванна травления — вариант 2.
 *
 * Для интеграции необходимо включить все три типа в leftColumn3x3
 * конструктора MachineMenu, чтобы координаты слотов и батарейки совпадали.
 */
final class MvLithoViewSC {

    private static final int PANEL = 0xFF07131C;
    private static final int DARK = 0xFF040C13;
    private static final int FRAME = 0xFF28586E;
    private static final int GRID = 0xFF102B38;
    private static final int MUTED = 0xFF648694;
    private static final int LABEL = 0xFFB7DCE8;
    private static final int WHITE = 0xFFE5F5FF;

    private static final int STEEL_DARK = 0xFF293743;
    private static final int STEEL = 0xFF647887;
    private static final int STEEL_LIGHT = 0xFF9EB6C4;
    private static final int STEEL_HI = 0xFFD4E5EA;

    private static final int ORANGE = 0xFFFF9C36;
    private static final int HOT = 0xFFFFDB83;
    private static final int VIOLET = 0xFFC085FF;
    private static final int PURPLE = 0xFF8F47D8;
    private static final int CYAN = 0xFF42E8F7;
    private static final int LIME = 0xFFAAFA42;
    private static final int GREEN = 0xFF5AE66E;

    private static final String[] COATER_STAGES = {
            "Доза", "Разгон", "Слой", "Сушка"
    };

    private static final String[] BATH_STAGES = {
            "Проявка", "Травление", "Промывка"
    };

    private static final TankSpec OXYGEN =
            new TankSpec(0, "Кислород", 186, 27, 15, 66, 188, 96);

    private static final TankSpec RESIST =
            new TankSpec(0, "Фоторезист", 186, 27, 15, 66, 188, 96);

    private static final TankSpec DEVELOPER =
            new TankSpec(0, "Проявитель", 80, 27, 14, 66, 81, 96);

    private static final TankSpec ACID =
            new TankSpec(1, "Плавиковая кислота", 97, 27, 14, 66, 98, 96);

    private record TankSpec(
            int index, String label,
            int x, int y, int w, int h,
            int clearX, int clearY
    ) {
    }

    private MvLithoViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.OXIDATION_FURNACE
                || type == MachineType.PHOTORESIST_COATER
                || type == MachineType.ETCHING_BATH;
    }

    static void renderBg(
            GuiGraphics g, Font font, MachineMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            Component title, int x, int y, int mouseX, int mouseY
    ) {
        MachineType type = menu.getSyncedMachineType();
        if (!handles(type)) {
            return;
        }

        LVMachineViewHelperSC.drawWindowAndEnergy(
                g, font, menu, powerWidget, title, x, y, mouseX, mouseY
        );
        LVMachineViewHelperSC.draw3x3Slots(g, menu, x, y);

        float progress = LVMachineViewHelperSC.progress(menu);
        boolean power = menu.isSyncedPowerOn();
        boolean working = power && menu.isSyncedWorking();
        float time = working ? (Util.getMillis() % 600000L) / 50.0F : 0.0F;
        double mx = mouseX - x;
        double my = mouseY - y;

        switch (type) {
            case OXIDATION_FURNACE -> {
                drawProgress(g, font, x, y, "Окисл.", progress, working, ORANGE);
                drawTank(g, menu, clearArm, OXYGEN, x, y, mx, my);
                boolean oxygen = !menu.getSyncedFluid(0).isEmpty();
                drawPill(g, font, x + 80, y + 24, 55, "Окисление", oxygen, ORANGE);
                drawPill(g, font, x + 137, y + 24, 45, "Отжиг", !oxygen, HOT);
                drawFurnace(g, x + 80, y + 37, progress, time, working);
                drawScope(g, font, menu, x, y, time, working, power);
            }
            case PHOTORESIST_COATER -> {
                drawProgress(g, font, x, y, "Покрытие", progress, working, VIOLET);
                drawTank(g, menu, clearArm, RESIST, x, y, mx, my);
                int stage = Math.min(3, (int) (progress * 4.0F));
                for (int i = 0; i < 4; i++) {
                    drawPill(g, font, x + 80 + i * 26, y + 24, 24,
                            COATER_STAGES[i], i == stage, VIOLET);
                }
                drawCoater(g, x + 80, y + 37, progress, time, working);
                drawScope(g, font, menu, x, y, time, working, power);
            }
            case ETCHING_BATH -> {
                drawProgress(g, font, x, y, "Травление", progress, working, LIME);
                drawTank(g, menu, clearArm, DEVELOPER, x, y, mx, my);
                drawTank(g, menu, clearArm, ACID, x, y, mx, my);
                drawEtchingBath(g, font, x + 115, y + 25, progress, time, working);
            }
            default -> {
            }
        }
    }

    private static void drawProgress(
            GuiGraphics g, Font font, int x, int y,
            String label, float progress, boolean working, int color
    ) {
        int percent = Math.min(100, (int) (progress * 100.0F));
        TextFitSC.drawCentered(g, font, label + " " + percent + "%",
                x + 42, y + 49, 59, working ? color : LABEL);

        LVMachineViewHelperSC.drawDownArrow(
                g, x + 42, y + 61, 23, progress, working, color, FRAME
        );

        int filled = Math.round(progress * 7.0F);
        for (int i = 0; i < 7; i++) {
            int col = i < filled ? color : GRID;
            int by = y + 62 + i * 3;
            g.fill(x + 24, by, x + 29, by + 2, col);
            g.fill(x + 56, by, x + 61, by + 2, col);
        }
    }

    private static void drawPill(
            GuiGraphics g, Font font, int x, int y, int w,
            String text, boolean selected, int accent
    ) {
        int edge = selected ? accent : FRAME;
        g.fill(x + 1, y, x + w - 1, y + 11, edge);
        g.fill(x, y + 1, x + w, y + 10, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + 10, PANEL);
        if (selected) {
            g.fill(x + 1, y + 1, x + w - 1, y + 10,
                    (accent & 0x00FFFFFF) | 0x30000000);
        }
        TextFitSC.drawCentered(g, font, text, x + w / 2,
                y + 2, w - 4, selected ? accent : MUTED);
    }

    private static void drawScope(
            GuiGraphics g, Font font, MachineMenu menu, int x, int y,
            float time, boolean working, boolean power
    ) {
        long consumption = menu.getSyncedEffectiveEuPerTick();
        if (consumption <= 0L) {
            consumption = menu.getSyncedMachineType().euPerTick();
        }
        LVMachineViewHelperSC.drawOscilloscope(
                g, font, x + 80, y + 82, 102, 29,
                time, working, power, consumption, null
        );
    }

    private static void drawFurnace(
            GuiGraphics g, int x, int y, float progress,
            float time, boolean working
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, 102, 41);
        g.fill(x + 2, y + 2, x + 100, y + 39, DARK);

        int pulse = working ? (int) (18.0F + 12.0F * Math.sin(time * 0.28F)) : 0;
        int glow = ((45 + pulse) << 24) | 0x00FF761A;
        int heater = working ? ORANGE : 0xFF70452C;

        for (int i = 0; i < 3; i++) {
            int hx = x + 15 + i * 25;
            g.fill(hx, y + 4, hx + 22, y + 8, STEEL_DARK);
            g.fill(hx, y + 33, hx + 22, y + 37, STEEL_DARK);
            for (int j = 0; j < 5; j++) {
                int px = hx + 2 + j * 4;
                g.fill(px, y + 5, px + 2, y + 8, heater);
                g.fill(px, y + 33, px + 2, y + 36, heater);
            }
        }

        if (working) {
            g.fill(x + 10, y + 7, x + 92, y + 34, glow);
            g.fill(x + 17, y + 10, x + 85, y + 31, glow);
        }

        g.fill(x + 3, y + 17, x + 99, y + 24, STEEL_DARK);
        g.fill(x + 3, y + 18, x + 99, y + 20, STEEL_LIGHT);
        g.fill(x + 9, y + 10, x + 93, y + 31, STEEL_LIGHT);
        g.fill(x + 10, y + 11, x + 92, y + 30,
                working ? 0xFF582710 : 0xFF1E2B34);
        g.fill(x + 12, y + 12, x + 90, y + 13, 0x99D7F6FF);
        g.fill(x + 12, y + 28, x + 90, y + 29, 0x668AC9DA);

        for (int i = 0; i < 2; i++) {
            int fx = x + 7 + i * 82;
            g.fill(fx, y + 8, fx + 6, y + 33, STEEL_DARK);
            g.fill(fx + 1, y + 9, fx + 5, y + 32, STEEL);
            g.fill(fx + 1, y + 10, fx + 2, y + 31, STEEL_HI);
            g.fill(fx + 2, y + 13, fx + 4, y + 15, DARK);
            g.fill(fx + 2, y + 26, fx + 4, y + 28, DARK);
        }

        g.fill(x + 20, y + 25, x + 82, y + 28, STEEL_DARK);
        g.fill(x + 20, y + 25, x + 82, y + 26, STEEL_HI);
        int completed = Math.min(6, (int) (progress * 6.0F));

        for (int i = 0; i < 6; i++) {
            int wx = x + 24 + i * 10;
            boolean lit = i < completed;
            boolean current = working && i == completed;
            int face = lit ? HOT : current ? ORANGE : STEEL;
            if (lit || current) {
                g.fill(wx - 2, y + 13, wx + 6, y + 25, glow);
            }
            g.fill(wx, y + 14, wx + 4, y + 25, STEEL_DARK);
            g.fill(wx, y + 15, wx + 3, y + 24, face);
            g.fill(wx + 1, y + 14, wx + 3, y + 15, face);
            g.fill(wx, y + 16, wx + 1, y + 22, lit ? WHITE : STEEL_HI);
        }
    }

    private static void drawCoater(
            GuiGraphics g, int x, int y, float progress,
            float time, boolean working
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, 102, 42);
        g.fill(x + 2, y + 2, x + 100, y + 40, DARK);

        int cx = x + 51;
        int cy = y + 24;
        float spread = Math.clamp((progress - 0.08F) / 0.67F, 0.0F, 1.0F);
        float speed = Math.clamp(progress * 3.0F, 0.15F, 1.0F);
        float angle = time * 0.48F * speed;

        for (int i = 0; i < 4; i++) {
            int py = y + 10 + i * 6;
            g.fill(x + 5, py, x + 12, py + 2, GRID);
            g.fill(x + 90, py, x + 97, py + 2, GRID);
        }

        ellipse(g, cx, cy + 2, 35, 12, STEEL_DARK);
        ellipse(g, cx, cy, 35, 12, STEEL);
        ellipse(g, cx, cy, 33, 11, DARK);
        ellipse(g, cx, cy + 2, 25, 9, STEEL_DARK);
        ellipse(g, cx, cy, 26, 10, STEEL_HI);
        ellipse(g, cx, cy, 25, 9, 0xFF496783);
        ellipse(g, cx, cy, 23, 8, 0xFF718BA7);

        if (spread > 0.0F) {
            int rx = Math.max(1, Math.round(24.0F * spread));
            int ry = Math.max(1, Math.round(9.0F * spread));
            ellipse(g, cx, cy, rx, ry, PURPLE);
            ellipse(g, cx, cy, Math.max(1, rx - 2),
                    Math.max(1, ry - 1), 0xFFAC65E0);
            ellipse(g, cx, cy, Math.max(1, rx / 2),
                    Math.max(1, ry / 2), 0xFFC785F2);
        }

        for (int i = 0; i < 3; i++) {
            double a = angle + i * Math.PI * 2.0D / 3.0D;
            int px = cx + (int) Math.round(Math.cos(a) * 29.0D);
            int py = cy + (int) Math.round(Math.sin(a) * 10.0D);
            g.fill(px - 1, py - 1, px + 2, py + 2, STEEL_LIGHT);
            g.fill(px, py - 1, px + 1, py, WHITE);
        }

        for (int i = 4; i < 23; i++) {
            int px = cx + (int) Math.round(Math.cos(angle) * i);
            int py = cy + (int) Math.round(Math.sin(angle) * i * 0.35D);
            g.fill(px, py, px + 1, py + 1, 0x88E6DCFF);
        }

        int nozzleX = cx + Math.round(28.0F
                * Math.clamp((progress - 0.25F) * 5.0F, 0.0F, 1.0F));
        g.fill(nozzleX - 3, y + 4, x + 93, y + 9, STEEL_DARK);
        g.fill(nozzleX - 2, y + 4, x + 92, y + 6, STEEL_LIGHT);
        g.fill(nozzleX - 3, y + 6, nozzleX + 4, y + 12, STEEL);
        g.fill(nozzleX - 1, y + 12, nozzleX + 2, y + 16, STEEL_HI);
        g.fill(nozzleX, y + 15, nozzleX + 1, y + 17, VIOLET);

        if (working && progress < 0.25F) {
            int dropY = y + 17 + (int) (time * 0.8F) % 7;
            g.fill(nozzleX - 1, dropY, nozzleX + 2, dropY + 2, VIOLET);
            g.fill(nozzleX, dropY, nozzleX + 1, dropY + 1, WHITE);
        }
    }

    private static void ellipse(
            GuiGraphics g, int cx, int cy, int rx, int ry, int color
    ) {
        for (int dy = -ry; dy <= ry; dy++) {
            double ratio = (double) dy / ry;
            int dx = (int) Math.round(rx * Math.sqrt(1.0D - ratio * ratio));
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private static void drawEtchingBath(
            GuiGraphics g, Font font, int x, int y,
            float progress, float time, boolean working
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, 88, 86);
        g.fill(x + 2, y + 2, x + 86, y + 70, DARK);

        for (int i = 0; i < 8; i++) {
            int gx = x + 8 + i * 10;
            g.fill(gx, y + 13, gx + 1, y + 64, GRID);
        }

        g.fill(x + 5, y + 6, x + 83, y + 11, STEEL_DARK);
        g.fill(x + 5, y + 6, x + 83, y + 7, STEEL_HI);
        g.fill(x + 5, y + 9, x + 83, y + 10, STEEL);
        for (int i = 0; i < 13; i++) {
            int px = x + 7 + i * 6;
            g.fill(px, y + 7, px + 2, y + 9, STEEL_LIGHT);
        }

        drawBath(g, x + 5, y + 37, CYAN, 0xFF10566B, time, working);
        drawBath(g, x + 46, y + 37, LIME, 0xFF39691C, time + 7.0F, working);

        float travel = smooth((progress - 0.32F) / 0.14F);
        float dipA = smooth(progress / 0.09F)
                * (1.0F - smooth((progress - 0.23F) / 0.09F));
        float dipB = smooth((progress - 0.46F) / 0.09F)
                * (1.0F - smooth((progress - 0.72F) / 0.10F));

        int cx = x + 23 + Math.round(41.0F * travel);
        int basketY = y + 22 + Math.round(22.0F * Math.max(dipA, dipB));

        g.fill(cx - 8, y + 4, cx + 9, y + 15, STEEL_DARK);
        g.fill(cx - 7, y + 5, cx + 8, y + 13, STEEL);
        g.fill(cx - 6, y + 5, cx + 7, y + 7, STEEL_HI);
        g.fill(cx - 4, y + 9, cx + 5, y + 12, DARK);
        g.fill(cx - 3, y + 10, cx + 4, y + 11, working ? GREEN : MUTED);
        g.fill(cx - 2, y + 15, cx + 3, basketY, STEEL_DARK);
        g.fill(cx - 1, y + 15, cx + 1, basketY, STEEL_LIGHT);

        g.fill(cx - 11, basketY, cx + 12, basketY + 2, STEEL_HI);
        g.fill(cx - 11, basketY + 2, cx - 9, basketY + 13, STEEL);
        g.fill(cx + 10, basketY + 2, cx + 12, basketY + 13, STEEL);
        g.fill(cx - 11, basketY + 12, cx + 12, basketY + 14, STEEL_LIGHT);

        for (int i = 0; i < 4; i++) {
            int wx = cx - 7 + i * 4;
            g.fill(wx, basketY + 3, wx + 3, basketY + 12, 0xFF53728C);
            g.fill(wx, basketY + 3, wx + 1, basketY + 11, WHITE);
        }

        if (basketY + 14 > y + 43) {
            int tint = travel < 0.5F ? 0x6642E8F7 : 0x66AAFA42;
            g.fill(cx - 11, Math.max(y + 43, basketY),
                    cx + 12, basketY + 14, tint);
        }

        int stage = progress < 0.39F ? 0 : progress < 0.82F ? 1 : 2;
        if (working && stage == 2) {
            for (int i = 0; i < 5; i++) {
                int px = cx - 8 + i * 4;
                int py = basketY + 3 + (int) (time * 1.3F + i * 5) % 16;
                g.fill(px, py, px + 1, py + 3, CYAN);
            }
        }

        int accent = stage == 1 ? LIME : CYAN;
        for (int i = 0; i < 3; i++) {
            int px = x + 5 + i * 27;
            g.fill(px, y + 68, px + 24, y + 70, i <= stage ? accent : GRID);
        }
        drawPill(g, font, x + 5, y + 72, 78, BATH_STAGES[stage], true, accent);
    }

    private static void drawBath(
            GuiGraphics g, int x, int y, int accent,
            int liquid, float time, boolean working
    ) {
        g.fill(x, y, x + 37, y + 28, STEEL_DARK);
        g.fill(x + 1, y + 1, x + 36, y + 27, STEEL);
        g.fill(x + 3, y + 1, x + 34, y + 25, DARK);
        g.fill(x + 3, y + 6, x + 34, y + 25, liquid);
        g.fill(x + 3, y + 5, x + 34, y + 7, accent);
        g.fill(x + 4, y + 7, x + 33, y + 10,
                (accent & 0x00FFFFFF) | 0x55000000);
        g.fill(x, y, x + 4, y + 2, STEEL_HI);
        g.fill(x + 33, y, x + 37, y + 2, STEEL_HI);

        for (int i = 0; i < 8; i++) {
            int px = x + 5 + (i * 11) % 27;
            int offset = working ? (int) (time * (0.32F + i * 0.025F)) : 0;
            int py = y + 23 - (offset + i * 7) % 16;
            int size = i % 3 == 0 ? 2 : 1;
            g.fill(px, py, px + size, py + size, accent);
            if (size == 2) {
                g.fill(px, py, px + 1, py + 1, WHITE);
            }
        }
    }

    private static float smooth(float value) {
        float t = Math.clamp(value, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static void drawTank(
            GuiGraphics g, MachineMenu menu, GuiBigSC.ClearArmState arm,
            TankSpec tank, int x, int y, double mx, double my
    ) {
        LVMachineViewHelperSC.drawCompactTankWithClear(
                g, menu, arm, tank.index(), x, y,
                tank.x(), tank.y(), tank.w(), tank.h(),
                tank.clearX(), tank.clearY(), mx, my
        );
    }

    private static TankSpec primaryTank(MachineType type) {
        return switch (type) {
            case PHOTORESIST_COATER -> RESIST;
            case ETCHING_BATH -> DEVELOPER;
            default -> OXYGEN;
        };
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
        return clickTank(menu, clearArm, primaryTank(type), mx, my, shiftDown)
                || (type == MachineType.ETCHING_BATH
                && clickTank(menu, clearArm, ACID, mx, my, shiftDown));
    }

    private static boolean clickTank(
            MachineMenu menu, GuiBigSC.ClearArmState arm,
            TankSpec tank, double mx, double my, boolean shiftDown
    ) {
        return LVMachineViewHelperSC.handleTankClearClick(
                menu, arm, tank.index(),
                tank.x(), tank.y(), tank.w(), tank.h(),
                tank.clearX(), tank.clearY(), mx, my, shiftDown
        );
    }

    static boolean renderTooltip(
            GuiGraphics g, Font font, MachineMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            @Nullable Slot hoveredSlot, int x, int y, int mouseX, int mouseY
    ) {
        MachineType type = menu.getSyncedMachineType();
        if (!handles(type) || hoveredSlot != null) {
            return false;
        }
        if (LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY)) {
            return true;
        }

        double mx = mouseX - x;
        double my = mouseY - y;
        if (tankTooltip(g, font, menu, clearArm, primaryTank(type),
                mx, my, mouseX, mouseY)) {
            return true;
        }
        if (type == MachineType.ETCHING_BATH) {
            if (tankTooltip(g, font, menu, clearArm, ACID,
                    mx, my, mouseX, mouseY)) {
                return true;
            }
            if (GuiBigSC.isOver(120, 93, 78, 16, mx, my)) {
                g.renderTooltip(font, Component.literal(
                        "Проявка -> Травление -> Промывка"
                ), mouseX, mouseY);
                return true;
            }
        }
        return false;
    }

    private static boolean tankTooltip(
            GuiGraphics g, Font font, MachineMenu menu,
            GuiBigSC.ClearArmState arm, TankSpec tank,
            double mx, double my, int mouseX, int mouseY
    ) {
        return LVMachineViewHelperSC.renderTankTooltip(
                g, font, menu, arm, tank.index(), tank.label(),
                tank.x(), tank.y(), tank.w(), tank.h(),
                tank.clearX(), tank.clearY(), mx, my, mouseX, mouseY
        );
    }
}
