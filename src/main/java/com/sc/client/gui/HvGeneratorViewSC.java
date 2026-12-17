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
        card(g, x + 34, y + 25, 170, 52);
        Gui25DSceneSC.draw(g, "plasma_generator", 192, 112,
                x + 35, y + 26, 168, 50, on, on);
        if (on) {
            Gui25DSceneSC.drawPulseAura(g, x + 119, y + 51, 10, t, VIOLET);
            Gui25DSceneSC.drawSparks(g, x + 119, y + 51, 23, 9, t, VIOLET, 7);
        }
    }

    private static void thermo(
            GuiGraphics g, Font font, int x, int y, float t, boolean on, long output
    ) {
        card(g, x + 12, y + 25, 192, 42);
        Gui25DSceneSC.draw(g, "thermoelectric", 224, 112,
                x + 13, y + 26, 190, 40, on, on);
        if (on) {
            Gui25DSceneSC.drawFlowPackets(g, x + 74, x + 108, y + 43, t, HOT, 4);
            Gui25DSceneSC.drawFlowPackets(g, x + 108, x + 142, y + 48, t, CYAN, 4);
        }
        card(g, x + 12, y + 69, 192, 11);
        label(g, font, on ? "Перепад температур  +" + output + " EU/t"
                : "Нет выработки", x + 108, y + 70, 184, on ? AMBER : IDLE);
    }

    private static void geothermal(GuiGraphics g, Font font, int x, int y, float t, boolean on) {
        card(g, x + 56, y + 25, 148, 52);
        Gui25DSceneSC.draw(g, "geothermal", 224, 96,
                x + 57, y + 26, 146, 50, on, on);
        if (on) {
            Gui25DSceneSC.drawPulseAura(g, x + 97, y + 55, 10, t, HOT);
            Gui25DSceneSC.drawSparks(g, x + 165, y + 50, 9, 8, t, CYAN, 5);
        }
    }

    private static void fuelCell(GuiGraphics g, Font font, int x, int y, float t, boolean on) {
        card(g, x + 50, y + 25, 132, 55);
        Gui25DSceneSC.draw(g, "fuel_cell", 176, 96,
                x + 51, y + 26, 130, 53, on, on);
        if (on) {
            Gui25DSceneSC.drawFlowPackets(g, x + 86, x + 146, y + 51, t, CYAN, 6);
            Gui25DSceneSC.drawSparks(g, x + 148, y + 45, 7, 6, t, AMBER, 4);
        }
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
