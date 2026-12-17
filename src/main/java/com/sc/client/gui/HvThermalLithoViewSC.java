package com.sc.client.gui;

import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

final class HvThermalLithoViewSC {

    private static final int TANK = 0;
    private static final int TX = 186;
    private static final int TY = 27;
    private static final int TW = 15;
    private static final int TH = 66;
    private static final int CLEAR_X = 188;
    private static final int CLEAR_Y = 96;

    private static final int CARD_X = 80;
    private static final int CARD_Y = 25;
    private static final int CARD_W = 102;
    private static final int CARD_H = 41;
    private static final int SCOPE_Y = 90;
    private static final int SCOPE_H = 23;

    private static final int PROGRESS_X = 12;
    private static final int PROGRESS_Y = 53;
    private static final int PROGRESS_W = 60;
    private static final int PROGRESS_H = 28;

    // Предполагается шкала нагрева 0..100.
    private static final int MAX_HEAT = 100;

    private static final int DARK = 0xFF040C14;
    private static final int GRID = 0xFF102634;
    private static final int FRAME = 0xFF28586E;
    private static final int STEEL = 0xFF657586;
    private static final int LIGHT = 0xFFAFBFCD;
    private static final int SHADOW = 0xFF303D4A;
    private static final int WHITE = 0xFFF4FCFF;
    private static final int CYAN = 0xFF6BE7FF;
    private static final int BLUE = 0xFF559EFF;
    private static final int VIOLET = 0xFFB788FF;
    private static final int GREEN = 0xFF5AE66E;
    private static final int AMBER = 0xFFFFB343;
    private static final int ORANGE = 0xFFFF781E;
    private static final int RED = 0xFFFF5353;
    private static final int MUTED = 0xFF6891A4;
    private static final int TRACK = 0xFF152D3A;

    private HvThermalLithoViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.BLAST_FURNACE
                || type == MachineType.CZOCHRALSKI_PULLER
                || type == MachineType.CZOCHRALSKI_PULLER_EV
                || type == MachineType.STEPPER
                || type == MachineType.STEPPER_EV;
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
        boolean cooling = menu.isSyncedCoolingDown();
        boolean active = power && menu.isSyncedWorking() && !cooling;
        float time = (Util.getMillis() % 600000L) / 50.0F;
        int heat = Math.clamp(menu.getSyncedHeat(), 0, MAX_HEAT);

        drawProgress(g, font, type, x, y, progress, active, cooling);

        int cx = x + CARD_X;
        int cy = y + CARD_Y;
        LVMachineViewHelperSC.drawCard(g, cx, cy, CARD_W, CARD_H);
        rect(g, cx + 1, cy + 1, CARD_W - 2, CARD_H - 2, DARK);

        for (int i = 6; i < CARD_W - 2; i += 10) {
            rect(g, cx + i, cy + 2, 1, CARD_H - 4, GRID);
        }
        for (int i = 5; i < CARD_H - 2; i += 8) {
            rect(g, cx + 2, cy + i, CARD_W - 4, 1, GRID);
        }

        switch (type) {
            case BLAST_FURNACE ->
                    drawFurnace(g, cx, cy, time, active, heat);
            case CZOCHRALSKI_PULLER, CZOCHRALSKI_PULLER_EV ->
                    drawPuller(g, cx, cy, time, progress, active, heat);
            case STEPPER, STEPPER_EV ->
                    drawStepper(g, cx, cy, time, progress, active);
            default -> {
                return;
            }
        }

        drawHeat(g, font, x, y, heat, cooling, isStepper(type));
        if (isStepper(type)) {
            drawMask(g, font, menu, x, y);
        }

        long consumption = menu.getSyncedEffectiveEuPerTick();
        if (consumption <= 0L) {
            consumption = type.euPerTick();
        }

        LVMachineViewHelperSC.drawOscilloscope(
                g, font, x + CARD_X, y + SCOPE_Y, CARD_W, SCOPE_H,
                time, active, power, consumption,
                active ? "-" + consumption + " EU/t" : "0 EU/t"
        );

        LVMachineViewHelperSC.drawCompactTankWithClear(
                g, menu, clearArm, TANK, x, y,
                TX, TY, TW, TH, CLEAR_X, CLEAR_Y,
                mouseX - x, mouseY - y
        );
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
        if (button != 0 || !handles(menu.getSyncedMachineType())) {
            return false;
        }

        return LVMachineViewHelperSC.handleTankClearClick(
                menu, clearArm, TANK, TX, TY, TW, TH,
                CLEAR_X, CLEAR_Y, mouseX - x, mouseY - y, shiftDown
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
        MachineType type = menu.getSyncedMachineType();
        if (!handles(type) || hoveredSlot != null) {
            return false;
        }

        if (LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot,
                x, y, mouseX, mouseY
        )) {
            return true;
        }

        double mx = mouseX - x;
        double my = mouseY - y;
        String tankLabel = type == MachineType.BLAST_FURNACE
                ? "Тетрахлорид титана / газ"
                : "Аргон";

        if (LVMachineViewHelperSC.renderTankTooltip(
                g, font, menu, clearArm, TANK, tankLabel,
                TX, TY, TW, TH, CLEAR_X, CLEAR_Y,
                mx, my, mouseX, mouseY
        )) {
            return true;
        }

        List<Component> lines = new ArrayList<>();
        if (GuiBigSC.isOver(
                PROGRESS_X, PROGRESS_Y, PROGRESS_W, PROGRESS_H, mx, my
        )) {
            int percent = Math.round(LVMachineViewHelperSC.progress(menu) * 100);
            lines.add(Component.literal(processName(type) + " " + percent + "%")
                    .withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(menu.getSyncedProgressTicks()
                    + " / " + menu.getSyncedTotalTicks() + " тактов")
                    .withStyle(ChatFormatting.GRAY));
        } else if (GuiBigSC.isOver(CARD_X, 67, CARD_W, isStepper(type) ? 11 : 22, mx, my)) {
            lines.add(Component.literal("Нагрев " + menu.getSyncedHeat() + "%")
                    .withStyle(ChatFormatting.GOLD));
            if (menu.isSyncedCoolingDown()) {
                lines.add(Component.literal("Перегрев! Идёт охлаждение")
                        .withStyle(ChatFormatting.RED));
            }
        } else if (isStepper(type) && GuiBigSC.isOver(CARD_X, 78, CARD_W, 11, mx, my)) {
            ItemStack mask = findMask(menu);
            lines.add(Component.literal("Прочность фотомаски")
                    .withStyle(ChatFormatting.AQUA));
            if (mask.isEmpty()) {
                lines.add(Component.literal("Фотомаска отсутствует")
                        .withStyle(ChatFormatting.GRAY));
            } else {
                lines.add(mask.getHoverName());
                lines.add(Component.literal(remaining(mask) + " / " + mask.getMaxDamage())
                        .withStyle(ChatFormatting.GREEN));
            }
        } else if (GuiBigSC.isOver(CARD_X, SCOPE_Y, CARD_W, SCOPE_H, mx, my)) {
            boolean active = menu.isSyncedPowerOn()
                    && menu.isSyncedWorking() && !menu.isSyncedCoolingDown();
            long eu = menu.getSyncedEffectiveEuPerTick();
            if (eu <= 0L) {
                eu = type.euPerTick();
            }
            lines.add(Component.literal("Потребление энергии")
                    .withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal((active ? eu : 0L) + " EU/t")
                    .withStyle(ChatFormatting.GREEN));
        }

        if (lines.isEmpty()) {
            return false;
        }
        g.renderComponentTooltip(font, lines, mouseX, mouseY);
        return true;
    }

    private static void drawProgress(
            GuiGraphics g, Font font, MachineType type,
            int x, int y, float progress, boolean active, boolean cooling
    ) {
        int px = x + PROGRESS_X;
        int py = y + PROGRESS_Y;
        int color = cooling ? RED : active ? CYAN : MUTED;
        LVMachineViewHelperSC.drawCard(g, px, py, PROGRESS_W, PROGRESS_H);
        TextFitSC.drawCentered(g, font, processName(type) + " "
                + Math.round(progress * 100) + "%", px + 30, py + 3, 56, color);
        bar(g, px + 4, py + 14, 52, 4, progress, color);
        for (int i = 0; i < 3; i++) {
            int ax = px + 10 + i * 20;
            rect(g, ax - 2, py + 20, 5, 1, color);
            rect(g, ax - 1, py + 21, 3, 1, color);
            rect(g, ax, py + 22, 1, 1, color);
        }
    }

    private static void drawFurnace(
            GuiGraphics g, int x, int y, float t, boolean active, int heat
    ) {
        boolean hot = active || heat > 0;
        int bath = hot ? ORANGE : 0xFF713C2B;
        int surface = hot ? AMBER : 0xFF905039;

        rect(g, x + 12, y + 10, 78, 4, STEEL);
        rect(g, x + 15, y + 11, 72, 2, LIGHT);
        rect(g, x + 17, y + 14, 68, 20, SHADOW);
        rect(g, x + 21, y + 14, 60, 19, 0xFF784832);
        rect(g, x + 25, y + 14, 52, 17, 0xFF281914);
        rect(g, x + 20, y + 33, 62, 3, STEEL);
        rect(g, x + 25, y + 36, 52, 2, SHADOW);

        for (int side : new int[]{17, 81}) {
            rect(g, x + side, y + 15, 4, 16, STEEL);
            for (int j = 0; j < 3; j++) {
                rect(g, x + side, y + 17 + j * 5, 4, 1, LIGHT);
            }
        }

        rect(g, x + 25, y + 27, 52, 5, bath);
        rect(g, x + 27, y + 32, 48, 2, bath);
        rect(g, x + 25, y + 26, 52, 2, surface);

        for (int i = 0; i < 3; i++) {
            int ex = x + 34 + i * 17;
            rect(g, ex - 5, y + 3, 10, 3, STEEL);
            rect(g, ex - 4, y + 3, 8, 1, LIGHT);
            rect(g, ex - 3, y + 6, 6, 12, 0xFF242A32);
            rect(g, ex - 2, y + 6, 2, 11, 0xFF59616C);
            rect(g, ex - 4, y + 8, 8, 2, 0xFFB88039);
            rect(g, ex - 2, y + 18, 4, 1, active ? WHITE : STEEL);

            if (active) {
                int previous = ex;
                for (int j = 0; j < 8; j++) {
                    int next = ex + Math.round(2.4F
                            * (float) Math.sin(t * 2.7 + i * 3.1 + j * 2.3));
                    int left = Math.min(previous, next);
                    int width = Math.abs(previous - next) + 1;
                    rect(g, left - 2, y + 19 + j, width + 4, 1, 0x66FF771C);
                    rect(g, left - 1, y + 19 + j, width + 2, 1, AMBER);
                    rect(g, left, y + 19 + j, width, 1, WHITE);
                    previous = next;
                }
                rect(g, ex - 4, y + 26, 9, 1, WHITE);
            }
        }

        if (hot) {
            for (int i = 0; i < 9; i++) {
                int bx = 27 + (i * 13 + (active ? (int) (t * 0.6F) : 0)) % 46;
                rect(g, x + bx, y + 28 + i % 3, 3, 1, AMBER);
            }
        }
        rect(g, x + 85, y + 28, 10, 3, STEEL);
        rect(g, x + 85, y + 28, 9, 1, hot ? AMBER : SHADOW);
        rect(g, x + 7, y + 20, 10, 4, STEEL);
        rect(g, x + 7, y + 21, 10, 1, active ? CYAN : SHADOW);
    }

    private static void drawPuller(
            GuiGraphics g, int x, int y, float t,
            float progress, boolean active, int heat
    ) {
        int center = x + 51;
        boolean hot = active || heat > 0;

        rect(g, x + 22, y + 11, 58, 24, 0xFF0B1C28);
        rect(g, x + 26, y + 7, 50, 5, 0xFF0B1C28);
        rect(g, x + 32, y + 4, 38, 4, 0xFF0B1C28);
        rect(g, x + 32, y + 4, 38, 1, LIGHT);

        for (int side = -1; side <= 1; side += 2) {
            int wall = center + side * 29;
            rect(g, wall, y + 11, 2, 24, STEEL);
            rect(g, center + side * 25, y + 7, 2, 5, LIGHT);
            rect(g, center + side * 21, y + 5, 2, 3, STEEL);
            rect(g, Math.min(wall, center + side * 25), y + 10, 6, 1, LIGHT);
            rect(g, Math.min(center + side * 25, center + side * 21),
                    y + 7, 6, 1, STEEL);
            rect(g, center + side * 26, y + 13, 1, 16, 0xFF2D5A71);
            rect(g, center + side * 23, y + 23, 3, 10, hot ? ORANGE : SHADOW);
        }

        rect(g, x + 18, y + 35, 67, 3, STEEL);
        rect(g, x + 20, y + 35, 63, 1, LIGHT);
        rect(g, center - 7, y + 2, 15, 4, STEEL);
        rect(g, center - 5, y + 2, 11, 1, LIGHT);

        int top = y + 20 - Math.round(progress * 11.0F);
        rect(g, center - 2, y + 5, 5, top - y - 4, STEEL);
        rect(g, center - 1, y + 5, 1, top - y - 4, LIGHT);

        int rotation = active ? (int) (t * 0.7F) % 4 : 0;
        for (int sy = y + 6 + rotation; sy < top; sy += 4) {
            rect(g, center - 2, sy, 5, 1, CYAN);
        }

        rect(g, center - 20, y + 25, 41, 6, STEEL);
        rect(g, center - 17, y + 31, 35, 3, SHADOW);
        rect(g, center - 14, y + 34, 29, 1, LIGHT);
        rect(g, center - 18, y + 26, 37, 4, hot ? ORANGE : 0xFF753D26);
        rect(g, center - 18, y + 25, 37, 1, hot ? AMBER : 0xFF995732);

        rect(g, center - 2, top, 5, 2, WHITE);
        rect(g, center - 4, top + 2, 9, 2, LIGHT);
        rect(g, center - 7, top + 4, 15, y + 26 - top - 4, 0xFF587EAB);
        rect(g, center - 6, top + 4, 3, y + 26 - top - 4, 0xFFAFDBEF);
        rect(g, center + 4, top + 4, 3, y + 26 - top - 4, 0xFF344E79);
        int shine = active ? Math.round((float) Math.sin(t * 0.18F) * 3) : 0;
        rect(g, center + shine, top + 4, 2, y + 26 - top - 4, WHITE);
        rect(g, center - 7, y + 25, 15, 1, hot ? AMBER : LIGHT);
    }

    private static void drawStepper(
            GuiGraphics g, int x, int y, float t, float progress, boolean active
    ) {
        int center = x + 51;
        int beam = active ? VIOLET : 0xFF36405C;

        for (int side : new int[]{13, 85}) {
            rect(g, x + side, y + 4, 4, 31, STEEL);
            rect(g, x + side, y + 4, 1, 31, LIGHT);
        }
        rect(g, x + 12, y + 3, 78, 3, STEEL);
        rect(g, center - 15, y + 3, 31, 5, SHADOW);
        rect(g, center - 11, y + 5, 23, 3, beam);
        rect(g, center - 8, y + 6, 17, 1, active ? WHITE : MUTED);

        for (int row = 0; row < 5; row++) {
            int half = 8 + row * 2;
            rect(g, center - half, y + 8 + row, half * 2 + 1, 1,
                    active ? 0x553F86FF : 0xFF152437);
            rect(g, center - half, y + 8 + row, 1, 1, beam);
            rect(g, center + half, y + 8 + row, 1, 1, beam);
        }

        rect(g, center - 22, y + 13, 45, 3, LIGHT);
        rect(g, center - 18, y + 13, 37, 3, 0xFF243345);
        for (int i = 0; i < 9; i++) {
            rect(g, center - 16 + i * 4, y + 13, 2, i % 2 + 2, beam);
        }

        for (int row = 0; row < 13; row++) {
            int half = 17 - row;
            int by = y + 16 + row;
            rect(g, center - half, by, half * 2 + 1, 1,
                    active ? 0x55486BFF : 0xFF112133);
            rect(g, center - half, by, 1, 1, beam);
            rect(g, center + half, by, 1, 1, beam);
            if (active) {
                rect(g, center, by, 1, 1, 0xFFB4CCFF);
            }
        }

        rect(g, center - 18, y + 18, 37, 2, STEEL);
        rect(g, center - 14, y + 18, 29, 2, BLUE);
        rect(g, center - 10, y + 20, 21, 1, CYAN);
        rect(g, center - 10, y + 23, 21, 2, STEEL);
        rect(g, center - 7, y + 23, 15, 2, active ? CYAN : MUTED);

        int step = Math.min(7, (int) (progress * 8));
        int stage = center - 25 + (step % 4 - 2) * 4;
        rect(g, x + 19, y + 36, 64, 2, SHADOW);
        rect(g, stage - 2, y + 33, 55, 3, STEEL);
        rect(g, stage, y + 29, 51, 4, 0xFF345A84);
        rect(g, stage + 2, y + 29, 47, 1, LIGHT);

        for (int i = 0; i < 8; i++) {
            int cell = stage + 3 + i * 6;
            int color = i <= step ? CYAN : MUTED;
            rect(g, cell, y + 30, 4, 1, color);
            rect(g, cell + i % 3, y + 31, 1, 2, color);
        }
        if (active) {
            rect(g, center - 5, y + 29, 11, 1,
                    Math.sin(t * 0.8F) > 0 ? WHITE : VIOLET);
            rect(g, center - 3, y + 30, 2, 2, WHITE);
            rect(g, center + 1, y + 30, 3, 1, WHITE);
        }
    }

    private static void drawHeat(
            GuiGraphics g, Font font, int x, int y,
            int heat, boolean cooling, boolean compact
    ) {
        int px = x + CARD_X;
        int py = y + 67;
        int color = cooling || heat >= 90 ? RED : heat >= 65 ? ORANGE : AMBER;
        float ratio = (float) heat / MAX_HEAT;
        String label = cooling ? "Перегрев " + heat + "%" : "Нагрев " + heat + "%";

        if (compact) {
            TextFitSC.drawCentered(g, font, label, px + 32, py + 1, 63, color);
            bar(g, px + 66, py + 3, 35, 5, ratio, color);
        } else {
            TextFitSC.drawCentered(g, font, "Нагрев " + heat + "%",
                    px + 51, py, 100, color);
            bar(g, px + 2, py + 10, 98, 3, ratio, color);
            if (cooling) {
                TextFitSC.drawCentered(g, font, "Перегрев!",
                        px + 51, py + 13, 98, RED);
            }
        }
    }

    private static void drawMask(
            GuiGraphics g, Font font, MachineMenu menu, int x, int y
    ) {
        ItemStack mask = findMask(menu);
        int max = mask.isEmpty() ? 0 : mask.getMaxDamage();
        int left = mask.isEmpty() ? 0 : remaining(mask);
        float ratio = LVMachineViewHelperSC.fraction(left, max);
        int color = max <= 0 ? MUTED : ratio < 0.2F ? RED : GREEN;
        String label = max > 0 ? "Маска " + left + "/" + max : "Нет маски";
        TextFitSC.drawCentered(g, font, label, x + CARD_X + 32, y + 79, 63, color);
        bar(g, x + CARD_X + 66, y + 81, 35, 5, ratio, color);
    }

    private static ItemStack findMask(MachineMenu menu) {
        ItemStack fallback = ItemStack.EMPTY;
        for (int i = 0; i < 3; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (stack.isEmpty() || stack.getMaxDamage() <= 0) {
                continue;
            }

            String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            if (path.contains("mask") || path.contains("reticle")) {
                return stack;
            }

            // Пакет ItemToolSC не указан в переданных исходниках.
            Class<?> type = stack.getItem().getClass();
            while (type != null && type != Object.class) {
                if ("ItemToolSC".equals(type.getSimpleName())) {
                    fallback = stack;
                    break;
                }
                type = type.getSuperclass();
            }
        }
        return fallback;
    }

    private static int remaining(ItemStack stack) {
        return Math.clamp(stack.getMaxDamage() - stack.getDamageValue(),
                0, stack.getMaxDamage());
    }

    private static boolean isStepper(MachineType type) {
        return type == MachineType.STEPPER || type == MachineType.STEPPER_EV;
    }

    private static String processName(MachineType type) {
        return switch (type) {
            case BLAST_FURNACE -> "Плавка";
            case CZOCHRALSKI_PULLER, CZOCHRALSKI_PULLER_EV -> "Вытяжка";
            case STEPPER, STEPPER_EV -> "Экспон.";
            default -> "Процесс";
        };
    }

    private static void bar(
            GuiGraphics g, int x, int y, int w, int h, float value, int color
    ) {
        rect(g, x, y, w, h, TRACK);
        int filled = Math.round(w * Math.clamp(value, 0.0F, 1.0F));
        if (filled > 0) {
            rect(g, x, y, filled, h, color);
            rect(g, x, y, filled, 1, 0x44FFFFFF);
        }
        for (int i = 5; i < w; i += 6) {
            rect(g, x + i, y, 1, h, 0x55040C14);
        }
    }

    private static void rect(
            GuiGraphics g, int x, int y, int w, int h, int color
    ) {
        if (w > 0 && h > 0) {
            g.fill(x, y, x + w, y + h, color);
        }
    }
}
