package com.sc.client.gui;

import com.sc.capability.SCCapabilities;
import com.sc.energy.GeneratorType;
import com.sc.energy.IEnergyItemSC;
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
 * Генераторы высокого напряжения, варианты 46-49.
 *
 * Для совпадения отрисовки и областей взаимодействия GeneratorMenu должен
 * размещать слот 2 в BATTERY_X, BATTERY_Y, скрывать слот 1 и размещать
 * слот 0 в (13, 30) только для GEOTHERMAL, иначе скрывать его.
 * Текущая переданная реализация GeneratorMenu требует этой отдельной правки.
 */
final class HvGeneratorViewSC {

    private static final int FRAME = 0xFF28586E;
    private static final int BG = 0xFF07131C;
    private static final int DARK = 0xFF040D14;
    private static final int STEEL = 0xFF566675;
    private static final int LIGHT = 0xFFAFBFCE;
    private static final int CYAN = 0xFF55E6FF;
    private static final int BLUE = 0xFF248AC4;
    private static final int VIOLET = 0xFFB974FF;
    private static final int AMBER = 0xFFFFB749;
    private static final int COPPER = 0xFFC57435;
    private static final int HOT = 0xFFFF5924;
    private static final int GREEN = 0xFF5AE66E;
    private static final int WHITE = 0xFFEAF8FF;
    private static final int IDLE = 0xFF476575;

    private record Tank(int index, int x, int width, int clearX, String label) {
    }

    private static final Tank[] NONE = {};
    private static final Tank[] PLASMA = {
            new Tank(0, 12, 16, 14, "Аргон")
    };
    private static final Tank[] GEO = {
            new Tank(0, 35, 16, 37, "Лава")
    };
    private static final Tank[] CELL = {
            new Tank(0, 12, 15, 14, "Водород (H2)"),
            new Tank(1, 31, 15, 33, "Кислород (O2)"),
            new Tank(2, 186, 15, 188, "Вода (выход)")
    };

    private static final int TANK_Y = 25;
    private static final int TANK_H = 66;
    private static final int CLEAR_Y = 95;

    private HvGeneratorViewSC() {
    }

    static boolean handles(GeneratorType type) {
        return type == GeneratorType.PLASMA_GENERATOR
                || type == GeneratorType.THERMOELECTRIC
                || type == GeneratorType.GEOTHERMAL
                || type == GeneratorType.FUEL_CELL;
    }

    private static Tank[] tanks(GeneratorType type) {
        return switch (type) {
            case PLASMA_GENERATOR -> PLASMA;
            case GEOTHERMAL -> GEO;
            case FUEL_CELL -> CELL;
            default -> NONE;
        };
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

        long energy = menu.getSyncedEnergy();
        long capacity = menu.getSyncedMaxEnergy();
        long output = menu.getSyncedLastOutputEu();
        boolean power = menu.isSyncedPowerOn();
        boolean active = power && output > 0L;
        float time = (Util.getMillis() % 3_600_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedOutputTier());
        GuiHoloSC.screen(g, x + SCMenuLayout.SCREEN_X, y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(g, x + SCMenuLayout.SCREEN_X + 2, y + SCMenuLayout.SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4, SCMenuLayout.SCREEN_H - 4);

        for (Tank tank : tanks(type)) {
            FluidStack fluid = menu.getSyncedTank(tank.index());
            int cap = menu.getSyncedTankCapacity();
            GuiTankGaugeSC.drawCompact(g, x + tank.x(), y + TANK_Y,
                    tank.width(), TANK_H, fluid, cap, cap <= 0);
            if (!fluid.isEmpty()) {
                GuiBigSC.drawClearButton(g, x + tank.clearX(), y + CLEAR_Y,
                        clearArm.isArmed(tank.index()),
                        GuiBigSC.isOverClear(tank.clearX(), CLEAR_Y, mouseX - x, mouseY - y));
            }
        }

        switch (type) {
            case PLASMA_GENERATOR -> {
                plasma(g, font, x, y, time, active);
                scope(g, font, x + 34, y + 80, 170, 32, time, power, active, output);
            }
            case THERMOELECTRIC -> {
                thermo(g, font, x, y, time, active, output);
                scope(g, font, x + 12, y + 82, 192, 30, time, power, active, output);
            }
            case GEOTHERMAL -> {
                GuiHoloSC.slot(g, x + 13, y + 30, menu.getSlot(0).hasItem());
                geothermal(g, font, x, y, time, active);
                scope(g, font, x + 56, y + 80, 148, 32, time, power, active, output);
            }
            case FUEL_CELL -> {
                fuelCell(g, font, x, y, time, active);
                scope(g, font, x + 50, y + 82, 132, 30, time, power, active, output);
            }
            default -> {
                return;
            }
        }

        ItemStack battery = menu.getSlot(2).getItem();
        long charge = 0L;
        long maxCharge = 0L;
        if (!battery.isEmpty()) {
            IEnergyItemSC item = battery.getCapability(SCCapabilities.EU_ITEM);
            if (item != null) {
                charge = item.getEnergy(battery);
                maxCharge = item.getMaxEnergy(battery);
            }
        }
        boolean charging = power && energy > 0L && maxCharge > 0L && charge < maxCharge;
        GuiBatterySlotSC.draw(g, x, y, battery, charge, maxCharge, true, charging);
        float fraction = capacity > 0L
                ? Math.clamp((float) ((double) energy / capacity), 0.0F, 1.0F) : 0.0F;
        GuiEnergyGaugeSC.draw(g, x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y, SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H, fraction);
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    static boolean mouseClicked(
            GeneratorMenu menu, GuiBigSC.ClearArmState clearArm,
            double mouseX, double mouseY, int button,
            int x, int y, boolean shiftDown
    ) {
        if (button != 0 || !handles(menu.getSyncedGeneratorType())) {
            return false;
        }
        double mx = mouseX - x;
        double my = mouseY - y;
        for (Tank tank : tanks(menu.getSyncedGeneratorType())) {
            boolean filled = !menu.getSyncedTank(tank.index()).isEmpty();
            boolean clear = filled && GuiBigSC.isOverClear(tank.clearX(), CLEAR_Y, mx, my);
            boolean over = GuiBigSC.isOver(tank.x(), TANK_Y, tank.width(), TANK_H, mx, my);
            if (!clear && !over) {
                continue;
            }
            if (filled && (clear ? clearArm.click(tank.index()) : shiftDown)) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getBlockPos(),
                        GeneratorMenu.BTN_CLEAR_TANK_BASE + tank.index(), 0);
            }
            return true;
        }
        return false;
    }

    static boolean renderTooltip(
            GuiGraphics g, Font font, GeneratorMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            @Nullable Slot hoveredSlot, int x, int y, int mouseX, int mouseY
    ) {
        GeneratorType type = menu.getSyncedGeneratorType();
        if (!handles(type)) {
            return false;
        }
        double mx = mouseX - x;
        double my = mouseY - y;
        if (hoveredSlot != null && hoveredSlot.hasItem()) {
            return false;
        }

        List<Component> powerTip = powerWidget.tooltip(mx, my);
        if (!powerTip.isEmpty()) {
            g.renderComponentTooltip(font, powerTip, mouseX, mouseY);
            return true;
        }

        for (Tank tank : tanks(type)) {
            FluidStack fluid = menu.getSyncedTank(tank.index());
            if (!fluid.isEmpty() && GuiBigSC.isOverClear(tank.clearX(), CLEAR_Y, mx, my)) {
                boolean armed = clearArm.isArmed(tank.index());
                g.renderTooltip(font, Component.literal(armed
                        ? "Нажмите ещё раз для слива" : "Слить содержимое за два нажатия")
                        .withStyle(armed ? ChatFormatting.RED : ChatFormatting.YELLOW),
                        mouseX, mouseY);
                return true;
            }
            if (GuiBigSC.isOver(tank.x(), TANK_Y, tank.width(), TANK_H, mx, my)) {
                List<Component> lines = new ArrayList<>();
                lines.add(Component.literal(tank.label()).withStyle(ChatFormatting.AQUA));
                lines.add(fluid.isEmpty()
                        ? Component.literal("Пусто").withStyle(ChatFormatting.GRAY)
                        : fluid.getHoverName());
                lines.add(Component.literal(number(fluid.getAmount()) + " / "
                        + number(menu.getSyncedTankCapacity()) + " мБ"));
                if (!fluid.isEmpty()) {
                    lines.add(Component.literal("Shift + ЛКМ для быстрого слива")
                            .withStyle(ChatFormatting.RED));
                }
                g.renderComponentTooltip(font, lines, mouseX, mouseY);
                return true;
            }
        }

        if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, mx, my)) {
            g.renderComponentTooltip(font, List.of(
                    Component.literal("Энергия").withStyle(ChatFormatting.AQUA),
                    Component.literal(number(menu.getSyncedEnergy()) + " / "
                            + number(menu.getSyncedMaxEnergy()) + " EU"),
                    Component.literal("Выход " + menu.getSyncedOutputTier().name())
                            .withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            return true;
        }

        if (GuiBigSC.isOver(SCMenuLayout.BATTERY_X - 1, SCMenuLayout.BATTERY_Y - 1,
                18, 18, mx, my) && !menu.getSlot(2).hasItem()) {
            g.renderTooltip(font, Component.literal("Зарядка аккумулятора"), mouseX, mouseY);
            return true;
        }
        if (type == GeneratorType.GEOTHERMAL && GuiBigSC.isOver(13, 30, 16, 16, mx, my)) {
            g.renderTooltip(font, Component.literal("Слот для ведра лавы"), mouseX, mouseY);
            return true;
        }

        int left = switch (type) {
            case PLASMA_GENERATOR -> 34;
            case GEOTHERMAL -> 56;
            case FUEL_CELL -> 50;
            default -> 12;
        };
        int right = type == GeneratorType.FUEL_CELL ? 182 : 204;
        int top = type == GeneratorType.FUEL_CELL || type == GeneratorType.THERMOELECTRIC
                ? 82 : 80;
        if (GuiBigSC.isOver(left, top, right - left, 112 - top, mx, my)) {
            g.renderComponentTooltip(font, List.of(
                    Component.literal("Выработка " + number(menu.getSyncedLastOutputEu())
                            + " EU/t").withStyle(ChatFormatting.GREEN),
                    Component.literal("Номинальная мощность "
                            + number(menu.getSyncedRatedOutputEu()) + " EU/t")
                            .withStyle(ChatFormatting.AQUA)), mouseX, mouseY);
            return true;
        }
        return false;
    }

    private static void plasma(GuiGraphics g, Font font, int x, int y, float t, boolean on) {
        card(g, x + 34, y + 25, 117, 52);
        int cx = x + 92;
        int cy = y + 51;
        g.fill(x + 38, cy - 5, x + 147, cy + 6, STEEL);
        g.fill(x + 39, cy - 3, x + 146, cy + 4, on ? BLUE : FRAME);
        g.fill(x + 49, y + 31, x + 136, y + 72, 0xFF273441);
        g.fillGradient(x + 51, y + 33, x + 134, y + 70, 0xFF465363, 0xFF162431);
        g.fill(x + 54, y + 36, x + 131, y + 67, 0xFF100D24);

        for (int i = 0; i < 7; i++) {
            int px = x + 57 + i * 11;
            g.fill(px, y + 29, px + 6, y + 73, 0xFF39284D);
            g.fill(px + 1, y + 30, px + 5, y + 72, on ? VIOLET : STEEL);
            g.fill(px + 2, y + 31, px + 3, y + 71, on ? CYAN : LIGHT);
            g.fill(px, y + 39, px + 6, y + 64, 0xFF18132D);
        }

        for (int dx = -35; dx <= 35; dx++) {
            double shape = Math.sqrt(Math.max(0.0D, 1.0D - dx * dx / 1225.0D));
            double pulse = on ? Math.sin(t * 0.28D + dx * 0.31D) : 0.0D;
            int radius = Math.max(1, (int) Math.round(shape * (9.0D + pulse * 1.8D)));
            int py = cy + (on ? (int) Math.round(Math.sin(dx * 0.16D - t * 0.2D)) : 0);
            int px = cx + dx;
            g.fill(px, py - radius, px + 1, py + radius + 1, on ? 0xFF703DC2 : 0xFF302748);
            int inner = radius * 2 / 3;
            g.fill(px, py - inner, px + 1, py + inner + 1, on ? VIOLET : 0xFF453A61);
            if (on) {
                g.fill(px, py - radius / 3, px + 1, py + radius / 3 + 1, CYAN);
                g.fill(px, py, px + 1, py + 1, WHITE);
            }
        }

        card(g, x + 154, y + 25, 50, 52);
        label(g, font, "Ar+", x + 179, y + 28, 44, on ? CYAN : IDLE);
        for (int i = 0; i < 10; i++) {
            int px = x + 158 + i * 4;
            double wave = Math.sin(i * 2.37D + t * 0.17D);
            int h = on ? 5 + (int) ((wave + 1.0D) * 11.0D) + i % 3 : 2;
            g.fill(px, y + 39, px + 2, y + 72, 0xFF152638);
            g.fillGradient(px, y + 72 - h, px + 2, y + 72,
                    on ? CYAN : IDLE, on ? VIOLET : FRAME);
        }
    }

    private static void thermo(
            GuiGraphics g, Font font, int x, int y, float t, boolean on, long output
    ) {
        card(g, x + 12, y + 25, 192, 42);
        g.fillGradient(x + 17, y + 29, x + 35, y + 63, on ? AMBER : STEEL, 0xFF872619);
        g.fillGradient(x + 166, y + 29, x + 184, y + 63, on ? CYAN : STEEL, 0xFF174E83);
        for (int i = 0; i < 6; i++) {
            int py = y + 31 + i * 5;
            g.fill(x + 15, py, x + 32, py + 2, on ? HOT : 0xFF864335);
            g.fill(x + 169, py, x + 186, py + 2, on ? CYAN : FRAME);
        }
        g.fill(x + 36, y + 29, x + 165, y + 32, LIGHT);
        g.fill(x + 36, y + 60, x + 165, y + 63, LIGHT);
        for (int i = 0; i < 8; i++) {
            int px = x + 39 + i * 16;
            boolean n = (i & 1) == 0;
            g.fill(px, y + 34, px + 11, y + 58, 0xFF1B303D);
            g.fillGradient(px + 1, y + 35, px + 10, y + 57,
                    n ? BLUE : COPPER, n ? 0xFF164463 : 0xFF71341F);
            label(g, font, n ? "N" : "P", px + 5, y + 41, 9, WHITE);
            int bridgeY = y + (n ? 32 : 58);
            g.fill(px, bridgeY, px + (i == 7 ? 11 : 27), bridgeY + 2, AMBER);
        }
        for (int i = 0; i < 4; i++) {
            int px = x + 38 + (int) ((on ? t * 1.5F + i * 30 : i * 30) % 120);
            arrow(g, px, y + 53, on ? AMBER : IDLE);
        }
        g.fill(x + 189, y + 31, x + 195, y + 61, COPPER);
        g.fill(x + 190, y + 32, x + 192, y + 60, AMBER);
        bus(g, x + 195, y + 44, x + 203, t, on);
        card(g, x + 12, y + 69, 192, 11);
        label(g, font, "dT  " + (on ? "Перепад температур  +" + output + " EU/t"
                : "Нет выработки"), x + 108, y + 70, 184, on ? AMBER : IDLE);
    }

    private static void geothermal(GuiGraphics g, Font font, int x, int y, float t, boolean on) {
        card(g, x + 56, y + 25, 148, 52);
        label(g, font, "Теплообмен", x + 86, y + 28, 56, AMBER);
        label(g, font, "Турбина", x + 135, y + 28, 38, LIGHT);
        label(g, font, "Динамо", x + 178, y + 28, 40, CYAN);
        g.fill(x + 51, y + 52, x + 72, y + 59, 0xFF69351D);
        g.fill(x + 51, y + 54, x + 72, y + 57, on ? HOT : COPPER);
        g.fill(x + 69, y + 39, x + 106, y + 73, STEEL);
        g.fill(x + 71, y + 41, x + 104, y + 71, 0xFF291613);
        for (int i = 0; i < 5; i++) {
            int py = y + 43 + i * 5;
            int col = on && ((int) (t * 0.4F) + i) % 5 == 0 ? AMBER : HOT;
            g.fill(x + 74, py, x + 101, py + 3, on ? col : 0xFF874026);
            g.fill(x + 75, py, x + 100, py + 1, on ? 0xFFFFD477 : COPPER);
            if (i < 4) {
                int px = x + ((i & 1) == 0 ? 98 : 74);
                g.fill(px, py + 3, px + 3, py + 5, on ? HOT : COPPER);
            }
        }
        g.fill(x + 106, y + 51, x + 164, y + 59, STEEL);
        g.fill(x + 106, y + 53, x + 164, y + 55, on ? CYAN : LIGHT);
        int cx = x + 134;
        int cy = y + 55;
        for (int dy = -16; dy <= 16; dy++) {
            int r = (int) Math.sqrt(256 - dy * dy);
            g.fill(cx - r, cy + dy, cx + r + 1, cy + dy + 1, STEEL);
            if (r > 2) {
                g.fill(cx - r + 2, cy + dy, cx + r - 1, cy + dy + 1, DARK);
            }
        }
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3.0D + (on ? t * 0.32D : 0.0D);
            for (int r = 3; r <= 12; r++) {
                int px = cx + (int) Math.round(Math.cos(a + r * 0.035D) * r);
                int py = cy + (int) Math.round(Math.sin(a + r * 0.035D) * r);
                g.fill(px - 1, py - 1, px + 2, py + 2, r > 8 ? LIGHT : STEEL);
            }
        }
        g.fill(cx - 3, cy - 3, cx + 4, cy + 4, COPPER);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, AMBER);
        g.fill(x + 159, y + 42, x + 190, y + 69, STEEL);
        g.fill(x + 162, y + 43, x + 187, y + 68, 0xFF492716);
        for (int i = 0; i < 8; i++) {
            int px = x + 163 + i * 3;
            g.fillGradient(px, y + 44, px + 2, y + 67, AMBER, COPPER);
            if (on && (i + (int) t) % 5 == 0) {
                g.fill(px, y + 40, px + 2, y + 43, GREEN);
                g.fill(px + 1, y + 39, px + 3, y + 40, WHITE);
            }
        }
        bus(g, x + 190, y + 53, x + 203, t, on);
    }

    private static void fuelCell(GuiGraphics g, Font font, int x, int y, float t, boolean on) {
        card(g, x + 50, y + 25, 132, 55);
        label(g, font, "2H2 + O2 -> 2H2O", x + 116, y + 28, 126, WHITE);
        g.fill(x + 55, y + 39, x + 177, y + 66, 0xFF0B2433);
        g.fill(x + 59, y + 39, x + 66, y + 66, BLUE);
        g.fill(x + 166, y + 39, x + 173, y + 66, COPPER);
        for (int i = 0; i < 6; i++) {
            int py = y + 40 + i * 4;
            g.fill(x + 60, py, x + 65, py + 2, CYAN);
            g.fill(x + 167, py, x + 172, py + 2, AMBER);
        }
        g.fill(x + 109, y + 38, x + 123, y + 67, on ? 0xFF306B82 : FRAME);
        for (int i = 0; i < 4; i++) {
            int px = x + 110 + i * 3;
            g.fill(px, y + 39, px + 2, y + 66, on ? CYAN : STEEL);
        }
        for (int i = 0; i < 12; i++) {
            float phase = ((on ? t * 0.018F : 0.0F) + i / 12.0F) % 1.0F;
            int px = x + 68 + (int) (phase * 94);
            int py = y + 42 + (i % 4) * 6;
            int col = on ? (i % 3 == 0 ? AMBER : CYAN) : IDLE;
            g.fill(px - 1, py - 1, px + 2, py + 2, col);
            g.fill(px, py, px + 1, py + 1, on ? WHITE : STEEL);
        }
        g.fill(x + 173, y + 50, x + 186, y + 55, FRAME);
        g.fill(x + 173, y + 51, x + 186, y + 54, on ? CYAN : IDLE);
        g.fill(x + 55, y + 70, x + 119, y + 75, BLUE);
        g.fill(x + 55, y + 70, x + 119, y + 72, CYAN);
        g.fill(x + 120, y + 70, x + 152, y + 75, COPPER);
        g.fill(x + 120, y + 70, x + 152, y + 72, AMBER);
        label(g, font, "2:1", x + 166, y + 68, 24, WHITE);
    }

    private static void scope(
            GuiGraphics g, Font font, int x, int y, int w, int h,
            float t, boolean power, boolean active, long output
    ) {
        card(g, x, y, w, h);
        int left = x + 2;
        int right = x + w - 2;
        int top = y + 2;
        int bottom = y + h - 11;
        int mid = (top + bottom) / 2;
        g.fill(left, top, right, bottom, DARK);
        for (int px = left + 8; px < right; px += 8) {
            g.fill(px, top, px + 1, bottom, 0xFF102936);
        }
        for (int py = top + 5; py < bottom; py += 5) {
            g.fill(left, py, right, py + 1, 0xFF102936);
        }
        g.fill(left, mid, right, mid + 1, 0xFF205064);
        if (active) {
            int previous = mid;
            int amp = Math.max(2, (bottom - top) / 2 - 2);
            for (int px = left; px < right; px++) {
                double phase = (px - left) * 0.23D - t * 0.36D;
                double wave = 0.8D * Math.sin(phase) + 0.2D * Math.sin(phase * 2.0D);
                int py = mid + (int) Math.round(wave * amp);
                if (px == left) {
                    previous = py;
                }
                int a = Math.min(previous, py);
                int b = Math.max(previous, py) + 1;
                g.fill(px, a - 1, px + 1, b + 1, 0x445AE66E);
                g.fill(px, a, px + 1, b, GREEN);
                previous = py;
            }
        } else {
            g.fill(left, mid, right, mid + 1, IDLE);
        }
        String text = !power ? "Выключен" : active ? "+" + number(output) + " EU/t" : "0 EU/t";
        label(g, font, text, x + w / 2, y + h - 10, w - 6, active ? GREEN : LIGHT);
    }

    private static void bus(GuiGraphics g, int x, int y, int end, float t, boolean on) {
        g.fill(x, y, end, y + 5, 0xFF16352A);
        g.fill(x, y + 1, end, y + 4, on ? GREEN : IDLE);
        if (on) {
            int px = x + (int) (t * 0.8F) % Math.max(1, end - x - 2);
            g.fill(px, y + 1, px + 2, y + 4, WHITE);
        }
    }

    private static void arrow(GuiGraphics g, int x, int y, int color) {
        g.fill(x, y, x + 7, y + 1, color);
        g.fill(x + 4, y - 2, x + 5, y + 3, color);
        g.fill(x + 5, y - 1, x + 6, y + 2, color);
    }

    private static void card(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, FRAME);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, BG);
    }

    private static void label(
            GuiGraphics g, Font font, String text, int cx, int y, int width, int color
    ) {
        TextFitSC.drawCentered(g, font, text, cx, y, width, color);
    }

    private static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }
}
