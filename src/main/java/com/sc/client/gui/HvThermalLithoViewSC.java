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
        Gui25DSceneSC.draw(g, "blast_furnace", 176, 128,
                x + 1, y + 1, CARD_W - 2, CARD_H - 2, active, true);

        if (active || heat > 0) {
            Gui25DSceneSC.drawPulseAura(g, x + 51, y + 28,
                    active ? 8 : 4, t, ORANGE);
        }
        if (active) {
            Gui25DSceneSC.drawSparks(g, x + 51, y + 23, 12, 5, t, CYAN, 8);
            Gui25DSceneSC.drawSparks(g, x + 51, y + 29, 10, 2, t, AMBER, 5);
        }
    }

    private static void drawPuller(
            GuiGraphics g, int x, int y, float t,
            float progress, boolean active, int heat
    ) {
        Gui25DSceneSC.draw(g, "czochralski", 112, 128,
                x + 1, y + 1, CARD_W - 2, CARD_H - 2, active, true);

        int cx = x + 51;
        if (active || heat > 0) {
            Gui25DSceneSC.drawPulseAura(g, cx, y + 29,
                    active ? 6 : 3, t, AMBER);
        }
        if (active) {
            int top = y + 20 - Math.round(progress * 10);
            int sy = y + 25 - (int) (t * 0.65F) % (y + 25 - top);
            int sx = cx + Math.round((float) Math.sin(t * 0.25F) * 2);
            g.fill(sx - 1, sy, sx + 2, sy + 2, 0x886BE7FF);
            g.fill(sx, sy, sx + 1, sy + 1, WHITE);
        }
    }

    private static void drawStepper(
            GuiGraphics g, int x, int y, float t, float progress, boolean active
    ) {
        Gui25DSceneSC.draw(g, "stepper", 112, 128,
                x + 1, y + 1, CARD_W - 2, CARD_H - 2, active, true);

        if (active) {
            int cx = x + 51;
            Gui25DSceneSC.drawVerticalBeam(g, cx, y + 13, y + 29, t, BLUE);
            Gui25DSceneSC.drawPulseAura(g, cx, y + 29, 4, t, BLUE);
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
