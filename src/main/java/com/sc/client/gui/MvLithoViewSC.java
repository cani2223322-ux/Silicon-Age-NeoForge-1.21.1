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
        var player = net.minecraft.client.Minecraft.getInstance().player;
        boolean powerOn = player != null
                && player.containerMenu instanceof MachineMenu menu
                && menu.isSyncedPowerOn();

        LVMachineViewHelperSC.drawCard(g, x, y, 102, 41);
        Gui25DSceneSC.draw(g, "oxidation_furnace", 192, 80,
                x + 1, y + 1, 100, 39, working, powerOn);

        if (working) {
            for (int i = 0; i < 3; i++) {
                Gui25DSceneSC.drawPulseAura(g, x + 31 + i * 20,
                        y + 20, 8, time + i * 2.5F, ORANGE);
            }
            Gui25DSceneSC.drawFlowPackets(g, x + 15, x + 87,
                    y + 17, time * 0.65F, CYAN, 5);
        }
    }

    private static void drawCoater(
            GuiGraphics g, int x, int y, float progress,
            float time, boolean working
    ) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        boolean powerOn = player != null
                && player.containerMenu instanceof MachineMenu menu
                && menu.isSyncedPowerOn();

        LVMachineViewHelperSC.drawCard(g, x, y, 102, 42);
        Gui25DSceneSC.draw(g, "photoresist_coater", 160, 112,
                x + 1, y + 1, 100, 40, working, powerOn);

        if (working) {
            int cx = x + 51;
            int cy = y + 26;
            if (progress < 0.25F) {
                int dy = y + 14 + (int) (time * 0.85F) % 11;
                g.fill(cx, dy - 1, cx + 1, dy + 2, 0xFFFF9A24);
                g.fill(cx - 1, dy + 1, cx + 2, dy + 3, 0xFFFFBC42);
                g.fill(cx, dy + 1, cx + 1, dy + 2, 0xFFFFF0B0);
            }

            float speed = Math.clamp(progress * 4.0F, 0.2F, 1.0F);
            for (int i = 0; i < 4; i++) {
                double angle = time * 0.38F * speed + i * Math.PI * 0.5D;
                int px = cx + (int) Math.round(Math.cos(angle) * 15);
                int py = cy + (int) Math.round(Math.sin(angle) * 5);
                g.fill(px - 1, py - 1, px + 2, py + 2, 0x66D28AFF);
                g.fill(px, py, px + 1, py + 1, WHITE);
            }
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
        var player = net.minecraft.client.Minecraft.getInstance().player;
        boolean powerOn = player != null
                && player.containerMenu instanceof MachineMenu menu
                && menu.isSyncedPowerOn();

        LVMachineViewHelperSC.drawCard(g, x, y, 88, 86);
        Gui25DSceneSC.draw(g, "etching_bath", 160, 128,
                x + 2, y + 2, 84, 65, working, powerOn);

        if (working) {
            Gui25DSceneSC.drawBubbles(g, x + 13, y + 35,
                    25, 19, time * 0.65F, CYAN, 8);
            Gui25DSceneSC.drawBubbles(g, x + 50, y + 35,
                    25, 19, time * 0.78F + 7, LIME, 9);
        }

        int stage = progress < 0.39F ? 0 : progress < 0.82F ? 1 : 2;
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
