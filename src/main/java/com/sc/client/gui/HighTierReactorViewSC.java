package com.sc.client.gui;

import com.sc.capability.SCCapabilities;
import com.sc.energy.GeneratorType;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.menu.GeneratorMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * Интерфейсы высокоуровневых одноблочных реакторов и генераторов.
 *
 * Для интеграции требуется соответствующая раскладка в GeneratorMenu:
 * слоты 0 и 1 термоядерного реактора в (13, 42) и (13, 74),
 * скрытые слоты 0 и 1 остальных генераторов, батарея в нижней панели.
 * У творческого генератора необходимо скрыть слоты улучшений.
 *
 * Серверный обработчик BTN_CREATIVE_TIER должен принимать аргументы 1..8.
 * В переданной версии GeneratorMenu ненулевые аргументы отклоняются.
 *
 * Температура и давление отображаются как расчётные индикаторы.
 * Отдельные физические показания меню не синхронизирует.
 */
final class HighTierReactorViewSC {

    private static final int BG = 0xFF07131C;
    private static final int FRAME = 0xFF28586E;
    private static final int GRID = 0xFF123044;
    private static final int TEXT = 0xFFE0F3FF;
    private static final int DIM = 0xFF7595A8;
    private static final int GREEN = 0xFF5AE66E;
    private static final int CYAN = 0xFF64DEFF;
    private static final int GOLD = 0xFFFFC45B;
    private static final int ORANGE = 0xFFFF873D;
    private static final int PINK = 0xFFFF62BE;
    private static final int VIOLET = 0xFFBC80FF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int STEEL = 0xFF526879;

    private static final int MATRIX_X = 12;
    private static final int MATRIX_Y = 75;
    private static final int CELL_W = 46;
    private static final int CELL_H = 17;
    private static final int STEP_X = 49;
    private static final int STEP_Y = 19;

    private static final Tier[] TIERS = Tier.values();

    private static final String[] FUSION_STAGES = {
            "Заряд", "Бланкет", "Розжиг", "Разгон", "Работа"
    };
    private static final String[] EXO_STAGES = {
            "Охлажд.", "Заряд", "Сингул.", "Работа"
    };

    private record Tank(int index, int x, int w, int clearX, String name) {
    }

    private static final Tank ARGON = new Tank(0, 12, 15, 14, "Аргон");
    private static final Tank DEUTERIUM = new Tank(1, 31, 15, 33, "Дейтерий");
    private static final Tank HELIUM = new Tank(0, 12, 16, 14, "Жидкий гелий");
    private static final Tank[] PLASMA_TANKS = {ARGON, DEUTERIUM};
    private static final Tank[] EXO_TANKS = {HELIUM};
    private static final Tank[] NO_TANKS = {};

    private HighTierReactorViewSC() {
    }

    static boolean handles(GeneratorType type) {
        return type == GeneratorType.FUSION_REACTOR
                || type == GeneratorType.PLASMA_REACTOR
                || type == GeneratorType.EXO_REACTOR
                || type == GeneratorType.CREATIVE;
    }

    static void renderBg(
            GuiGraphics g, Font font, GeneratorMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            Component title, int x, int y, int mouseX, int mouseY
    ) {
        GeneratorType type = menu.getSyncedGeneratorType();
        if (!handles(type)) {
            return;
        }

        if (type == GeneratorType.CREATIVE) {
            GuiBigSC.window(g, x, y, false, 0);
        } else {
            GuiBigSC.window(g, x, y, true, 4);
        }

        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedOutputTier());
        int sx = x + SCMenuLayout.SCREEN_X;
        int sy = y + SCMenuLayout.SCREEN_Y;
        int sw = SCMenuLayout.SCREEN_W;
        int sh = SCMenuLayout.SCREEN_H;
        GuiHoloSC.screen(g, sx, sy, sw, sh);
        GuiHoloSC.glint(g, sx + 2, sy + 2, sw - 4, sh - 4);

        float t = (Util.getMillis() % 3_600_000L) / 50.0F;
        boolean on = menu.isSyncedPowerOn();
        boolean running = on && menu.getSyncedLastOutputEu() > 0L;
        int mx = mouseX - x;
        int my = mouseY - y;

        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 0.0F);
            for (Tank tank : tanks(type)) {
                FluidStack fluid = menu.getSyncedTank(tank.index());
                int cap = menu.getSyncedTankCapacity();
                GuiTankGaugeSC.drawCompact(g, tank.x(), 25, tank.w(), 66,
                        fluid, cap, cap <= 0);
                if (!fluid.isEmpty()) {
                    GuiBigSC.drawClearButton(g, tank.clearX(), 95,
                            clearArm.isArmed(tank.index()),
                            GuiBigSC.isOverClear(tank.clearX(), 95, mx, my));
                }
            }

            switch (type) {
                case FUSION_REACTOR -> fusion(g, font, menu, t, running);
                case PLASMA_REACTOR -> plasma(g, font, menu, t, running);
                case EXO_REACTOR -> exo(g, font, menu, t, running);
                case CREATIVE -> creative(g, font, menu, t, running, mx, my);
                default -> {
                }
            }
        } finally {
            g.pose().popPose();
        }

        ItemStack battery = menu.getSlot(2).getItem();
        long charge = 0L;
        long cap = 0L;
        if (!battery.isEmpty()) {
            IEnergyItemSC item = battery.getCapability(SCCapabilities.EU_ITEM);
            if (item != null) {
                charge = item.getEnergy(battery);
                cap = item.getMaxEnergy(battery);
            }
        }
        boolean charging = on && menu.getSyncedEnergy() > 0L
                && cap > 0L && charge < cap;
        GuiBatterySlotSC.draw(g, x, y, battery, charge, cap, true, charging);

        GuiEnergyGaugeSC.draw(g, x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y, SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                fraction(menu.getSyncedEnergy(), menu.getSyncedMaxEnergy()));
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    private static void fusion(
            GuiGraphics g, Font f, GeneratorMenu m, float t, boolean run
    ) {
        boolean fuel = m.getSlot(0).hasItem();
        boolean blanket = m.getSlot(1).hasItem();
        boolean lit = m.isSyncedIgnited();
        float ignition = ignition(m);
        float heat = run ? 1.0F : lit
                ? Math.max(0.15F, fraction(m.getSyncedRamp(), 100L)) : 0.0F;

        stages(g, f, 35, 24, 170, FUSION_STAGES,
                new boolean[]{ignition >= 1.0F || lit, blanket, lit,
                        lit && (m.getSyncedRamp() > 0 || run), run}, ORANGE);

        text(g, f, "Дейтерий", 21, 33, 25, 0.53F, fuel ? CYAN : DIM);
        text(g, f, "Бланкет", 21, 65, 25, 0.53F, blanket ? GOLD : DIM);
        fuelSlot(g, m.getSlot(0), 42, CYAN);
        fuelSlot(g, m.getSlot(1), 74, GOLD);

        card(g, 35, 37, 170, 43);
        int cx = 120;
        int cy = 54;
        float phase = lit && m.isSyncedPowerOn() ? t * 0.12F : 0.0F;
        int hot = run ? ORANGE : lit ? PINK : STEEL;

        for (int i = 0; i < 7; i++) {
            int dx = (i - 3) * 21;
            g.fill(cx + dx, 39, cx + dx + 1, 67, 0xFF0D2534);
        }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0D;
            int px = cx + (int) Math.round(Math.cos(a) * 43);
            int py = cy + (int) Math.round(Math.sin(a) * 11);
            g.fill(px - 3, py - 3, px + 4, py + 4, 0xFF263B49);
            g.fill(px - 2, py - 2, px + 3, py + 3, STEEL);
            g.fill(px - 1, py - 2, px + 1, py + 3, lit ? GOLD : DIM);
        }
        ring(g, cx, cy, 39, 10, 0.0D, phase, hot, lit ? PINK : STEEL, 2);
        ring(g, cx, cy, 34, 7, 0.0D, -phase, lit ? GOLD : DIM, hot, 1);
        if (lit) {
            orbit(g, cx, cy, 37, 9, 0.0D, phase, 6, WHITE);
            orbit(g, cx, cy, 34, 8, 0.0D, -phase, 4, PINK);
        }
        text(g, f, "Плазма", cx, 51, 35, 0.65F, lit ? GOLD : DIM);
        bar(g, 40, 69, 160, 8, heat, lit ? 0xFFAB462B : STEEL);
        text(g, f, run ? "150 млн K" : lit ? "Разогрев" : "Нет плазмы",
                cx, 70, 140, 0.71F, TEXT);
        scope(g, f, m, 35, 82, 170, 30, t, run);
    }

    private static void fuelSlot(GuiGraphics g, Slot slot, int y, int color) {
        GuiHoloSC.slot(g, 13, y, slot.hasItem());
        ItemStack stack = slot.getItem();
        float remaining = stack.isEmpty() ? 0.0F : 1.0F;
        if (!stack.isEmpty() && stack.isDamageableItem()) {
            remaining = 1.0F - fraction(stack.getDamageValue(), stack.getMaxDamage());
        }
        bar(g, 12, y + 18, 18, 3, remaining, color);
    }

    private static void plasma(
            GuiGraphics g, Font f, GeneratorMenu m, float t, boolean run
    ) {
        FluidStack argon = m.getSyncedFuelTankA();
        FluidStack deuterium = m.getSyncedFuelTankB();
        float load = fraction(m.getSyncedLastOutputEu(), m.getSyncedRatedOutputEu());
        float supply = Math.min(fraction(argon.getAmount(), 4L),
                fraction(deuterium.getAmount(), 1L));
        float phase = run ? t * 0.15F : 0.0F;

        card(g, 50, 25, 155, 54);
        text(g, f, "Камера высокого давления", 127, 27, 149, 0.70F, TEXT);
        g.fill(56, 42, 127, 63, 0xFF263948);
        g.fill(58, 43, 125, 62, 0xFF111827);
        for (int i = 0; i < 2; i++) {
            int xx = 55 + i * 66;
            g.fill(xx, 39, xx + 7, 66, STEEL);
            g.fill(xx + 1, 40, xx + 3, 65, 0xFF9DAFBE);
            g.fill(xx + 4, 41, xx + 6, 64, 0xFF334653);
        }
        int col = run ? VIOLET : STEEL;
        ring(g, 91, 52, 25, 12, 0.0D, phase, col, run ? PINK : DIM, 2);
        ring(g, 91, 52, 18, 8, 0.0D, -phase, col, run ? CYAN : STEEL, 1);
        if (run) {
            disc(g, 91, 52, 6, 0xFF612EA1);
            disc(g, 91, 52, 3, 0xFFE9C9FF);
            orbit(g, 91, 52, 23, 11, 0.0D, phase, 5, WHITE);
        }

        dial(g, f, 148, 48, "Давл.", supply, CYAN);
        dial(g, f, 185, 48, "Плазма", run ? load : 0.0F, VIOLET);

        g.fill(55, 69, 200, 76, GRID);
        g.fill(56, 70, 170, 75, argon.isEmpty() ? STEEL : 0xFF23658A);
        g.fill(171, 70, 199, 75, deuterium.isEmpty() ? STEEL : 0xFF8044A5);
        text(g, f, "Аргон / дейтерий  4:1", 127, 69, 136, 0.69F, WHITE);
        scope(g, f, m, 50, 81, 155, 31, t, run);
    }

    private static void exo(
            GuiGraphics g, Font f, GeneratorMenu m, float t, boolean run
    ) {
        FluidStack helium = m.getSyncedFuelTankA();
        boolean cooled = !helium.isEmpty();
        boolean lit = m.isSyncedIgnited();
        float charge = ignition(m);
        float output = fraction(m.getSyncedLastOutputEu(), m.getSyncedRatedOutputEu());
        float phase = lit && m.isSyncedPowerOn() ? t * 0.10F : 0.0F;

        stages(g, f, 33, 24, 172, EXO_STAGES,
                new boolean[]{cooled, charge >= 1.0F || lit, lit, run}, VIOLET);
        card(g, 33, 37, 172, 55);

        int cx = 119;
        int cy = 64;
        int violet = lit ? VIOLET : STEEL;
        int gold = lit ? GOLD : DIM;
        disc(g, cx, cy, 19, lit ? 0xFF25183E : 0xFF101E29);
        disc(g, cx, cy, 16, lit ? 0xFF442264 : 0xFF172936);
        ring(g, cx, cy, 30, 9, -0.34D, phase, violet, gold, 2);
        ring(g, cx, cy, 24, 12, 0.48D, -phase, gold, violet, 1);
        disc(g, cx, cy, 13, violet);
        disc(g, cx, cy, 11, 0xFF030108);
        disc(g, cx, cy, 8, 0xFF000003);
        if (lit) {
            orbit(g, cx, cy, 29, 9, -0.34D, phase, 7, GOLD);
            orbit(g, cx, cy, 24, 12, 0.48D, -phase, 4, VIOLET);
        }

        telemetry(g, f, 36, 40, "Розжиг", percent(charge), GOLD);
        telemetry(g, f, 36, 65, "Мощность", percent(output), GREEN);
        telemetry(g, f, 154, 40, "Плазма", lit ? "Есть" : "Нет", violet);
        telemetry(g, f, 154, 65, "Гелий",
                spaces(helium.getAmount()) + " мБ", cooled ? CYAN : DIM);

        card(g, 33, 94, 172, 18);
        bar(g, 36, 97, 166, 12, charge, 0xFF623E91);
        String label = lit ? "Розжиг завершён"
                : "Заряд " + percent(charge) + " / 100M EU";
        text(g, f, label, 119, 99, 161, 0.80F, lit ? GREEN : TEXT);
    }

    private static void creative(
            GuiGraphics g, Font f, GeneratorMenu m, float t,
            boolean run, int mx, int my
    ) {
        boolean on = m.isSyncedPowerOn();
        float phase = on ? t * 0.09F : 0.0F;
        int cx = 65;
        int cy = 48;
        int violet = on ? VIOLET : STEEL;
        int gold = on ? GOLD : DIM;

        card(g, 12, 25, 193, 47);
        for (int i = 0; i < 3; i++) {
            double tilt = Math.sin(phase * 0.35D + i * 2.094D) * 0.48D;
            ring(g, cx, cy, 36 - i * 4, 7 + i * 2,
                    tilt, phase + i, violet, gold, 1);
            if (on) {
                orbit(g, cx, cy, 36 - i * 4, 7 + i * 2,
                        tilt, phase + i * 2.0D, 3, i == 1 ? WHITE : GOLD);
            }
        }
        disc(g, cx, cy, 12, on ? 0xFF432364 : 0xFF172B39);
        disc(g, cx, cy, 9, on ? 0xFF7843BC : STEEL);
        disc(g, cx, cy, 6, violet);
        text(g, f, "∞", cx, cy - 5, 16, 1.12F, WHITE);

        text(g, f, "Квантовое ядро", 154, 30, 95, 0.82F, violet);
        text(g, f, on ? "+" + spaces(m.getSyncedLastOutputEu()) + " EU/t"
                        : "Выключен",
                154, 43, 95, 0.88F, run ? GREEN : DIM);
        text(g, f, "Напряжение: " + m.getSyncedCreativeTier().name(),
                154, 57, 95, 0.74F, gold);

        for (int i = 0; i < Math.min(8, TIERS.length); i++) {
            int bx = MATRIX_X + (i % 4) * STEP_X;
            int by = MATRIX_Y + (i / 4) * STEP_Y;
            boolean selected = TIERS[i] == m.getSyncedCreativeTier();
            boolean hover = GuiBigSC.isOver(bx, by, CELL_W, CELL_H, mx, my);
            int border = selected ? GOLD : hover ? VIOLET : FRAME;
            int face = selected ? 0xFF49321D : hover ? 0xFF302047 : 0xFF102536;
            g.fill(bx, by, bx + CELL_W, by + CELL_H, border);
            g.fill(bx + 1, by + 1, bx + CELL_W - 1, by + CELL_H - 1, face);
            text(g, f, TIERS[i].name(), bx + CELL_W / 2, by + 2,
                    40, 0.80F, selected ? GOLD : TEXT);
            text(g, f, spaces(TIERS[i].getVoltage()), bx + CELL_W / 2,
                    by + 10, 41, 0.59F, selected ? GOLD : CYAN);
        }
    }

    static boolean mouseClicked(
            GeneratorMenu menu, GuiBigSC.ClearArmState clearArm,
            double mouseX, double mouseY, int button,
            int x, int y, boolean shiftDown
    ) {
        if (button != 0) {
            return false;
        }
        double mx = mouseX - x;
        double my = mouseY - y;
        GeneratorType type = menu.getSyncedGeneratorType();
        if (type == GeneratorType.CREATIVE) {
            int i = matrixIndex(mx, my);
            if (i >= 0) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getBlockPos(),
                        GeneratorMenu.BTN_CREATIVE_TIER, i + 1);
                return true;
            }
        }
        for (Tank tank : tanks(type)) {
            int i = tank.index();
            boolean filled = !menu.getSyncedTank(i).isEmpty();
            if (filled && GuiBigSC.isOverClear(tank.clearX(), 95, mx, my)) {
                if (clearArm.click(i)) {
                    clear(menu, i);
                }
                return true;
            }
            if (GuiBigSC.isOver(tank.x(), 25, tank.w(), 66, mx, my)) {
                if (shiftDown && filled) {
                    clear(menu, i);
                }
                return true;
            }
        }
        return false;
    }

    static boolean renderTooltip(
            GuiGraphics g, Font font, GeneratorMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            @Nullable Slot hoveredSlot, int x, int y, int mouseX, int mouseY
    ) {
        GeneratorType type = menu.getSyncedGeneratorType();
        if (!handles(type) || hoveredSlot != null && hoveredSlot.hasItem()) {
            return false;
        }
        double mx = mouseX - x;
        double my = mouseY - y;
        List<Component> power = powerWidget.tooltip(mx, my);
        if (!power.isEmpty()) {
            g.renderComponentTooltip(font, power, mouseX, mouseY);
            return true;
        }

        List<Component> lines = new ArrayList<>();
        if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, mx, my)) {
            lines.add(Component.literal("Запас энергии").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(spaces(menu.getSyncedEnergy()) + " / "
                    + spaces(menu.getSyncedMaxEnergy()) + " EU"));
            lines.add(Component.literal("Выход: " + menu.getSyncedOutputTier().name()));
        } else if (GuiBigSC.isOver(SCMenuLayout.BATTERY_X - 1,
                SCMenuLayout.BATTERY_Y - 1, 18, 18, mx, my)) {
            lines.add(Component.literal("Зарядка аккумулятора"));
        }

        for (Tank tank : tanks(type)) {
            FluidStack fluid = menu.getSyncedTank(tank.index());
            if (!fluid.isEmpty() && GuiBigSC.isOverClear(tank.clearX(), 95, mx, my)) {
                boolean armed = clearArm.isArmed(tank.index());
                lines.add(Component.literal(armed ? "Нажмите ещё раз для слива"
                        : "Очистить бак за два нажатия")
                        .withStyle(armed ? ChatFormatting.RED : ChatFormatting.YELLOW));
                break;
            }
            if (GuiBigSC.isOver(tank.x(), 25, tank.w(), 66, mx, my)) {
                lines.add(Component.literal(tank.name()).withStyle(ChatFormatting.AQUA));
                lines.add(fluid.isEmpty() ? Component.literal("Пусто") : fluid.getHoverName());
                lines.add(Component.literal(spaces(fluid.getAmount()) + " / "
                        + spaces(menu.getSyncedTankCapacity()) + " мБ"));
                if (!fluid.isEmpty()) {
                    lines.add(Component.literal("Shift + ЛКМ — слить")
                            .withStyle(ChatFormatting.GRAY));
                }
                break;
            }
        }

        if (lines.isEmpty() && type == GeneratorType.CREATIVE) {
            int i = matrixIndex(mx, my);
            if (i >= 0) {
                lines.add(Component.literal("Уровень " + TIERS[i].name())
                        .withStyle(ChatFormatting.GOLD));
                lines.add(Component.literal(spaces(TIERS[i].getVoltage()) + " EU/t"));
                lines.add(Component.literal(TIERS[i] == menu.getSyncedCreativeTier()
                        ? "Выбран" : "ЛКМ — выбрать уровень"));
            }
        }
        if (lines.isEmpty() && type == GeneratorType.FUSION_REACTOR) {
            if (GuiBigSC.isOver(12, 41, 18, 21, mx, my)) {
                lines.add(Component.literal("Ячейка с дейтерием"));
            } else if (GuiBigSC.isOver(12, 73, 18, 21, mx, my)) {
                lines.add(Component.literal("Литиевый бланкет"));
            }
        }
        if (lines.isEmpty() && GuiBigSC.isOver(50, 25, 155, 87, mx, my)) {
            lines.add(Component.literal("Выработка: " + spaces(menu.getSyncedLastOutputEu())
                    + " / " + spaces(menu.getSyncedRatedOutputEu()) + " EU/t")
                    .withStyle(ChatFormatting.GREEN));
            if (type.needsIgnition()) {
                lines.add(Component.literal("Розжиг: " + spaces(menu.getSyncedIgnitionEu())
                        + " / " + spaces(type.ignitionThreshold()) + " EU"));
            }
            if (type == GeneratorType.PLASMA_REACTOR) {
                lines.add(Component.literal("Аргон / дейтерий: 4:1"));
                lines.add(Component.literal("Давление рассчитано по наличию топлива"));
            }
        }
        if (lines.isEmpty()) {
            return false;
        }
        g.renderComponentTooltip(font, lines, mouseX, mouseY);
        return true;
    }

    private static void stages(GuiGraphics g, Font f, int x, int y, int w,
                               String[] names, boolean[] active, int color) {
        for (int i = 0; i < names.length; i++) {
            int left = x + i * w / names.length;
            int right = x + (i + 1) * w / names.length - 1;
            g.fill(left, y + 1, right, y + 10, active[i] ? color : FRAME);
            g.fill(left + 1, y, right - 1, y + 11, active[i] ? color : FRAME);
            g.fill(left + 1, y + 1, right - 1, y + 10,
                    active[i] ? 0xFF322337 : BG);
            text(g, f, names[i], (left + right) / 2, y + 3,
                    right - left - 3, 0.65F, active[i] ? color : DIM);
        }
    }

    private static void dial(GuiGraphics g, Font f, int cx, int cy,
                             String label, float value, int color) {
        disc(g, cx, cy, 11, FRAME);
        disc(g, cx, cy, 10, BG);
        for (int i = 0; i <= 20; i++) {
            double a = Math.PI * (0.75D + i * 0.075D);
            int px = cx + (int) Math.round(Math.cos(a) * 9);
            int py = cy + (int) Math.round(Math.sin(a) * 9);
            g.fill(px, py, px + 2, py + 2, i < value * 21 ? color : STEEL);
        }
        text(g, f, percent(value), cx, cy - 2, 15, 0.57F, TEXT);
        text(g, f, label, cx, cy + 12, 32, 0.65F, color);
    }

    private static void telemetry(GuiGraphics g, Font f, int x, int y,
                                  String label, String value, int color) {
        card(g, x, y, 48, 23);
        text(g, f, label, x + 24, y + 3, 44, 0.65F, DIM);
        text(g, f, value, x + 24, y + 12, 44, 0.75F, color);
    }

    private static void scope(GuiGraphics g, Font f, GeneratorMenu m,
                              int x, int y, int w, int h, float t, boolean run) {
        String caption = !m.isSyncedPowerOn() ? "Выключен"
                : "+" + spaces(m.getSyncedLastOutputEu()) + " EU/t";
        LVMachineViewHelperSC.drawOscilloscope(g, f, x, y, w, h, t,
                run, m.isSyncedPowerOn(), m.getSyncedLastOutputEu(), caption);
    }

    private static void ring(GuiGraphics g, int cx, int cy, int rx, int ry,
                             double tilt, double phase, int a, int b, int size) {
        double cos = Math.cos(tilt);
        double sin = Math.sin(tilt);
        int steps = Math.max(48, rx * 6);
        for (int i = 0; i < steps; i++) {
            double angle = i * Math.PI * 2.0D / steps;
            double u = Math.cos(angle) * rx;
            double v = Math.sin(angle) * ry;
            int px = cx + (int) Math.round(u * cos - v * sin);
            int py = cy + (int) Math.round(u * sin + v * cos);
            int color = Math.sin(angle * 3.0D + phase) > 0.0D ? a : b;
            if (size > 1) {
                g.fill(px - 1, py - 1, px + 3, py + 3,
                        (color & 0x00FFFFFF) | 0x22000000);
            }
            g.fill(px, py, px + size, py + size, color);
        }
    }

    private static void orbit(GuiGraphics g, int cx, int cy, int rx, int ry,
                              double tilt, double phase, int count, int color) {
        for (int i = 0; i < count; i++) {
            double angle = phase + i * Math.PI * 2.0D / count;
            double u = Math.cos(angle) * rx;
            double v = Math.sin(angle) * ry;
            int px = cx + (int) Math.round(u * Math.cos(tilt) - v * Math.sin(tilt));
            int py = cy + (int) Math.round(u * Math.sin(tilt) + v * Math.cos(tilt));
            g.fill(px - 1, py - 1, px + 2, py + 2,
                    (color & 0x00FFFFFF) | 0x55000000);
            g.fill(px, py, px + 1, py + 1, color);
        }
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(r * r - dy * dy);
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private static void card(GuiGraphics g, int x, int y, int w, int h) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
    }

    private static void bar(GuiGraphics g, int x, int y, int w, int h,
                            float value, int color) {
        g.fill(x, y, x + w, y + h, FRAME);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, BG);
        int width = Math.round((w - 2) * Math.clamp(value, 0.0F, 1.0F));
        if (width > 0) {
            g.fill(x + 1, y + 1, x + 1 + width, y + h - 1, color);
        }
    }

    private static void text(GuiGraphics g, Font f, String value, int cx, int y,
                             int width, float scale, int color) {
        int raw = f.width(value);
        if (raw <= 0 || width <= 0) {
            return;
        }
        float s = Math.min(scale, width / (float) raw);
        g.pose().pushPose();
        try {
            g.pose().translate(cx - raw * s * 0.5F, y, 0.0F);
            g.pose().scale(s, s, 1.0F);
            g.drawString(f, value, 0, 0, color, false);
        } finally {
            g.pose().popPose();
        }
    }

    private static Tank[] tanks(GeneratorType type) {
        return switch (type) {
            case PLASMA_REACTOR -> PLASMA_TANKS;
            case EXO_REACTOR -> EXO_TANKS;
            default -> NO_TANKS;
        };
    }

    private static int matrixIndex(double mx, double my) {
        for (int i = 0; i < Math.min(8, TIERS.length); i++) {
            int x = MATRIX_X + (i % 4) * STEP_X;
            int y = MATRIX_Y + (i / 4) * STEP_Y;
            if (GuiBigSC.isOver(x, y, CELL_W, CELL_H, mx, my)) {
                return i;
            }
        }
        return -1;
    }

    private static void clear(GeneratorMenu menu, int index) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getBlockPos(),
                GeneratorMenu.BTN_CLEAR_TANK_BASE + index, 0);
    }

    private static float ignition(GeneratorMenu menu) {
        return menu.isSyncedIgnited() ? 1.0F
                : fraction(menu.getSyncedIgnitionEu(),
                        menu.getSyncedGeneratorType().ignitionThreshold());
    }

    private static float fraction(long value, long max) {
        return max <= 0L ? 0.0F
                : (float) Math.clamp(value / (double) max, 0.0D, 1.0D);
    }

    private static String percent(float value) {
        return Math.round(value * 100.0F) + "%";
    }

    private static String spaces(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }
}
