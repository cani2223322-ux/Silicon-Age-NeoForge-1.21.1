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
 * Паровая и газовая турбины MV. Вариант 2.
 *
 * Для интеграции в GeneratorMenu необходимо добавить STEAM_TURBINE
 * и GAS_TURBINE в ветку размещения слотов COMBUSTION.
 * Слоты 0 и 1 скрыты, слот 2 расположен в нижней панели.
 */
final class TurbineGeneratorViewSC {

    private static final int TANK_X = 12, TANK_Y = 25;
    private static final int TANK_W = 18, TANK_H = 66;
    private static final int CLEAR_X = 15, CLEAR_Y = 95;
    private static final int CARD_X = 33, CARD_Y = 77;
    private static final int CARD_W = 77, CARD_H = 36;
    private static final int SCOPE_X = 113, SCOPE_W = 92;

    private static final int FRAME = 0xFF28586E;
    private static final int PANEL = 0xFF07131C;
    private static final int GRID = 0xFF102C3A;
    private static final int LABEL = 0xFF8CBFD6;
    private static final int WHITE = 0xFFE6F4FC;
    private static final int CYAN = 0xFF65DCFF;
    private static final int GREEN = 0xFF5AE66E;
    private static final int AMBER = 0xFFF2B649;
    private static final int DARK = 0xFF18232E;
    private static final int STEEL = 0xFF576B7D;
    private static final int LIGHT = 0xFFAFCCDE;
    private static final int BRASS = 0xFFB87F32;

    private TurbineGeneratorViewSC() {
    }

    static boolean handles(GeneratorType type) {
        return type == GeneratorType.STEAM_TURBINE
                || type == GeneratorType.GAS_TURBINE;
    }

    static void renderBg(
            GuiGraphics g, Font font, GeneratorMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            Component title, int x, int y, int mouseX, int mouseY
    ) {
        GeneratorType type = menu.getSyncedGeneratorType();
        boolean steam = type == GeneratorType.STEAM_TURBINE;
        boolean power = menu.isSyncedPowerOn();
        long output = menu.getSyncedLastOutputEu();
        long energy = menu.getSyncedEnergy();
        long capacity = menu.getSyncedMaxEnergy();
        boolean running = power && output > 0L;
        FluidStack fuel = menu.getSyncedTank(0);
        int tankCap = menu.getSyncedTankCapacity();
        float t = (Util.getMillis() % 3_600_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedOutputTier());
        int sx = x + SCMenuLayout.SCREEN_X;
        int sy = y + SCMenuLayout.SCREEN_Y;
        GuiHoloSC.screen(g, sx, sy, SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(g, sx + 2, sy + 2,
                SCMenuLayout.SCREEN_W - 4, SCMenuLayout.SCREEN_H - 4);

        GuiTankGaugeSC.drawCompact(g, x + TANK_X, y + TANK_Y,
                TANK_W, TANK_H, fuel, tankCap, tankCap <= 0);
        if (!fuel.isEmpty()) {
            GuiBigSC.drawClearButton(g, x + CLEAR_X, y + CLEAR_Y,
                    clearArm.isArmed(0),
                    GuiBigSC.isOverClear(CLEAR_X, CLEAR_Y, mouseX - x, mouseY - y));
        }

        String status = !power ? "Выключена" : running ? "Работает"
                : capacity > 0L && energy >= capacity ? "Буфер полон"
                : fuel.isEmpty() ? (steam ? "Нет пара" : "Нет водорода")
                : "Ожидание";
        int statusColor = !power ? GuiHoloSC.IDLE : running ? GREEN
                : fuel.isEmpty() && !(capacity > 0L && energy >= capacity) ? AMBER : LABEL;
        text(g, font, status, x + 157, y + 26, 94, 0.82F, statusColor);

        drawTurbineScene(g, x + 32, y + 34, t, !steam, running, power);

        drawTelemetry(g, font, x + CARD_X, y + CARD_Y, steam,
                fuel, fuelRate(menu), running);
        drawScope(g, font, x + SCOPE_X, y + CARD_Y, t,
                power, running, output, menu.getSyncedRatedOutputEu());

        ItemStack battery = menu.getSlot(2).getItem();
        IEnergyItemSC item = battery.isEmpty() ? null
                : battery.getCapability(SCCapabilities.EU_ITEM);
        long charge = item == null ? 0L : item.getEnergy(battery);
        long maxCharge = item == null ? 0L : item.getMaxEnergy(battery);
        boolean charging = power && energy > 0L && maxCharge > 0L && charge < maxCharge;
        GuiBatterySlotSC.draw(g, x, y, battery, charge, maxCharge, true, charging);

        float fraction = capacity <= 0L ? 0.0F
                : Math.clamp((float) ((double) energy / capacity), 0.0F, 1.0F);
        GuiEnergyGaugeSC.draw(g, x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y, SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H, fraction);
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    private static void drawTurbineScene(GuiGraphics g, int x, int y, float t,
                                         boolean gas, boolean working, boolean powerOn) {
        Gui25DSceneSC.draw(g, gas ? "gas_turbine" : "steam_turbine",
                240, 96, x, y, 173, 42, working, powerOn);
        if (!working) return;

        int left = x + 34;
        if (gas) {
            for (int i = 0; i < 22; i++) {
                float f = i / 22.0F;
                int px = left + 10 + i;
                int cy = y + 21 + Math.round((float) Math.sin(t * 0.6F - i * 0.4F) * f * 2);
                int h = Math.max(1, Math.round((1 - f) * 5
                        + (float) Math.sin(t * 0.8F - i * 0.5F)));
                g.fill(px, cy - h, px + 1, cy + h + 1, 0xCC147EFF);
                g.fill(px, cy - h / 2, px + 1, cy + h / 2 + 1, 0xEE65DCFF);
                if (i < 13) g.fill(px, cy, px + 1, cy + 1, WHITE);
            }
        } else {
            for (int i = 0; i < 9; i++) {
                int rise = (int) (t * 0.65F + i * 3) % 10;
                int px = left + 15 + i % 3 * 13
                        + Math.round((float) Math.sin(t * 0.22F + i) * 2);
                int py = y + 10 - rise;
                int alpha = 190 - rise * 18;
                g.fill(px - 1, py, px + 2, py + 2, (alpha << 24) | 0xD5F5FF);
                g.fill(px, py, px + 1, py + 1, (alpha << 24) | 0xFFFFFF);
            }
        }
        Gui25DSceneSC.drawSparks(g, left + 82, y + 21, 12, 10, t, GREEN, 5);
        Gui25DSceneSC.drawFlowPackets(g, left + 96, x + 173, y + 20, t, GREEN, 3);
    }

    private static void drawPipe(GuiGraphics g, int x, int y, int end,
                                 float t, boolean running, boolean filled, boolean steam) {
        g.fill(x, y, end, y + 7, DARK);
        g.fill(x, y + 1, end, y + 6, STEEL);
        g.fill(x, y + 1, end, y + 2, LIGHT);
        g.fill(x, y + 3, end, y + 5,
                filled ? (steam ? 0xFF94C8DA : 0xFF208AC9) : 0xFF283844);
        for (int i = x + 2; i < end; i += 13) {
            g.fill(i, y - 2, i + 3, y + 9, 0xFF344452);
            g.fill(i + 1, y - 1, i + 2, y + 8, LIGHT);
        }
        if (running) {
            for (int i = 0; i < 2; i++) {
                int px = x + (int) ((t * 1.35F + i * 9) % (end - x - 2));
                g.fill(px, y + 3, px + 2, y + 5, WHITE);
            }
        }
    }

    private static void drawSteamTurbine(GuiGraphics g, int x, int y,
                                         float t, boolean running) {
        for (int i = 0; i < 3; i++) {
            int left = x + i * 24;
            int top = y + 5 - i * 2;
            int bottom = y + 32 + i * 2;
            g.fill(left, top, left + 24, bottom, DARK);
            g.fillGradient(left + 1, top + 1, left + 23, bottom - 1, LIGHT, STEEL);
            g.fill(left + 3, top + 4, left + 21, bottom - 4, 0xFF102735);
            g.fill(left + 2, top + 1, left + 22, top + 2, WHITE);
            g.fill(left + 3, bottom - 3, left + 21, bottom - 2, 0xFF334653);
            drawRotor(g, left + 12, y + 18, 8 + i * 2,
                    running ? t * 0.39F + i * 0.66F : i * 0.66F, false);
            g.fill(left + 5, top - 3, left + 11, top + 1, STEEL);
            g.fill(left + 4, top - 4, left + 12, top - 2, LIGHT);
            if (running) {
                for (int k = 0; k < 4; k++) {
                    int rise = (int) ((t * 0.85F + k * 2 + i * 3) % 8);
                    int px = left + 7 + (int) Math.round(Math.sin(t * 0.24F + k) * 2);
                    int py = top - 5 - rise;
                    int alpha = 205 - rise * 22;
                    g.fill(px - 1, py, px + 2, py + 2, (alpha << 24) | 0xBCEEFF);
                    g.fill(px, py, px + 1, py + 1, (alpha << 24) | 0xFFFFFF);
                }
            }
        }
        g.fill(x + 2, y + 17, x + 72, y + 21, 0xFF765023);
        g.fill(x + 2, y + 17, x + 72, y + 18, 0xFFFFD881);
    }

    private static void drawRotor(GuiGraphics g, int cx, int cy,
                                  int radius, float angle, boolean gas) {
        int count = gas ? 10 : 7;
        for (int i = 0; i < count; i++) {
            double a = angle + i * Math.PI * 2.0D / count;
            double sin = Math.sin(a);
            double cos = Math.cos(a);
            for (int r = 2; r <= radius; r++) {
                double bend = (r - 2) * 0.23D;
                int px = cx + (int) Math.round((cos * r - sin * bend) * (gas ? 0.85D : 0.53D));
                int py = cy + (int) Math.round(sin * r + cos * bend);
                g.fill(px - 1, py, px + 2, py + 2, 0xFF3B5265);
                g.fill(px, py, px + 2, py + 1, cos > 0 ? WHITE : 0xFF83A9BF);
            }
        }
        g.fill(cx - 3, cy - 3, cx + 4, cy + 4, DARK);
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, BRASS);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFDA82);
    }

    private static void drawGasTurbine(GuiGraphics g, int x, int y,
                                       float t, boolean running) {
        g.fill(x, y + 5, x + 44, y + 33, DARK);
        g.fillGradient(x + 1, y + 6, x + 43, y + 32, LIGHT, STEEL);
        g.fill(x + 4, y + 9, x + 42, y + 29, 0xFF06192A);
        g.fill(x + 2, y + 13, x + 9, y + 25, 0xFF304657);
        g.fill(x + 5, y + 16, x + 11, y + 22, BRASS);
        for (int i = 0; i < 4; i++) {
            int px = x + 8 + i * 9;
            g.fill(px, y + 4, px + 3, y + 9, STEEL);
            g.fill(px, y + 29, px + 3, y + 34, STEEL);
        }
        if (running) {
            g.fill(x + 6, y + 10, x + 42, y + 28, 0x55278AFF);
            for (int i = 0; i < 34; i++) {
                double f = i / 34.0D;
                int cy = y + 19 + (int) Math.round(Math.sin(i * 0.32D - t * 0.7D) * f * 2);
                int h = Math.max(1, (int) ((1.0D - f) * 6
                        + 1.5D * Math.sin(i * 0.48D - t * 0.9D) + 1));
                int px = x + 10 + i;
                g.fill(px, cy - h, px + 1, cy + h + 1, 0xFF147EE8);
                g.fill(px, cy - h / 2, px + 1, cy + h / 2 + 1, CYAN);
                if (i < 23) {
                    g.fill(px, cy - h / 4, px + 1, cy + h / 4 + 1, WHITE);
                }
            }
        }
        g.fill(x + 43, y + 2, x + 72, y + 36, DARK);
        g.fillGradient(x + 44, y + 3, x + 71, y + 35, LIGHT, STEEL);
        g.fill(x + 46, y + 5, x + 69, y + 33, 0xFF0A2030);
        drawRotor(g, x + 57, y + 18, 12, running ? t * 0.58F : 0.3F, true);
    }

    private static void drawShaft(GuiGraphics g, int x, int y, float t, boolean running) {
        g.fill(x, y, x + 28, y + 7, DARK);
        g.fill(x, y + 1, x + 28, y + 6, BRASS);
        g.fill(x, y + 1, x + 28, y + 2, 0xFFFFDB88);
        if (running) {
            int row = y + 2 + (int) (t * 0.9F) % 3;
            g.fill(x, row, x + 28, row + 1, 0xFFEFC46D);
        }
        g.fill(x + 9, y - 3, x + 18, y + 10, DARK);
        g.fillGradient(x + 10, y - 2, x + 17, y + 9, LIGHT, STEEL);
        g.fill(x + 13, y - 2, x + 14, y + 9, 0xFF354854);
    }

    private static void drawDynamo(GuiGraphics g, int x, int y, float t, boolean running) {
        g.fill(x, y, x + 39, y + 27, 0xFF281A12);
        for (int i = 0; i < 2; i++) {
            int px = x + i * 33;
            g.fillGradient(px, y + 1, px + 6, y + 26, LIGHT, STEEL);
            g.fill(px + 1, y + 5, px + 5, y + 22, 0xFF394954);
        }
        int pulse = (int) (t * 1.4F) % 27;
        for (int i = 0; i < 27; i += 2) {
            int px = x + 6 + i;
            boolean hot = running && Math.abs(i - pulse) < 4;
            g.fill(px, y + 2, px + 1, y + 25, hot ? 0xFFFFA849 : 0xFFC26C2C);
            g.fill(px, y + 5, px + 1, y + 10, hot ? 0xFFFFE6A0 : 0xFFEBAC62);
            g.fill(px, y + 21, px + 1, y + 25, 0xFF86401C);
        }
        if (running) {
            int phase = (int) (t * 0.72F);
            for (int i = 0; i < 3; i++) {
                int px = x + 7 + (phase * 7 + i * 9) % 22;
                int dir = i == 1 ? 1 : -1;
                int py = i == 1 ? y + 27 : y - 1;
                g.fill(px, py, px + 2, py + 1, GREEN);
                g.fill(px + 1, py + dir, px + 4, py + dir + 1, 0xFF92FFAA);
                g.fill(px + 3, py + 2 * dir, px + 4, py + 2 * dir + 1, WHITE);
            }
        }
    }

    private static void drawBus(GuiGraphics g, int x, int y, int end, float t, boolean running) {
        g.fill(x, y, end, y + 7, DARK);
        g.fill(x, y + 1, end, y + 6, running ? 0xFF185832 : 0xFF243843);
        if (running) {
            g.fill(x, y + 2, end, y + 5, GREEN);
            for (int i = 0; i < 2; i++) {
                int px = x + (int) ((t * 1.7F + i * 12) % (end - x - 3));
                g.fill(px, y + 2, px + 3, y + 5, 0xFFD8FFE2);
            }
        }
    }

    private static void drawTelemetry(GuiGraphics g, Font font, int x, int y,
                                      boolean steam, FluidStack fuel, double rate, boolean running) {
        card(g, x, y, CARD_W);
        int cx = x + CARD_W / 2;
        text(g, font, steam ? "Пар" : "Водород", cx, y + 3, 71, 0.78F, CYAN);
        g.fill(x + 4, y + 11, x + CARD_W - 4, y + 12, FRAME);
        text(g, font, rateText(rate) + " мБ/т", cx, y + 14, 71, 0.80F, WHITE);
        text(g, font, fuel.isEmpty() ? "Бак пуст" : "Запас: " + reserve(fuel, rate),
                cx, y + 25, 71, 0.70F, fuel.isEmpty() ? AMBER : running ? GREEN : LABEL);
    }

    private static void drawScope(GuiGraphics g, Font font, int x, int y, float t,
                                  boolean power, boolean running, long output, long rated) {
        card(g, x, y, SCOPE_W);
        int left = x + 2, right = x + SCOPE_W - 2, mid = y + 13;
        for (int px = left + 8; px < right; px += 8) {
            g.fill(px, y + 2, px + 1, y + 25, GRID);
        }
        for (int py = mid - 5; py <= mid + 5; py += 5) {
            g.fill(left, py, right, py + 1, py == mid ? 0xFF214657 : GRID);
        }
        if (running) {
            double amp = 4.0D + 5.0D * Math.clamp(output / (double) Math.max(1L, rated), 0.0D, 1.0D);
            int prev = mid;
            for (int px = left; px < right; px++) {
                double a = (px - left) * 0.27D - t * 0.42D;
                int py = mid - (int) Math.round(amp * (0.85D * Math.sin(a) + 0.15D * Math.sin(a * 3)));
                if (px == left) prev = py;
                int top = Math.min(prev, py), bottom = Math.max(prev, py);
                g.fill(px, top - 1, px + 1, bottom + 2, 0x555AE66E);
                g.fill(px, top, px + 1, bottom + 1, GREEN);
                prev = py;
            }
        } else {
            g.fill(left, mid, right, mid + 1, power ? 0xFF426373 : 0xFF293F4C);
        }
        g.fill(left, y + 25, right, y + 26, FRAME);
        text(g, font, !power ? "Выключена" : running ? "+" + output + " EU/t" : "0 EU/t",
                x + SCOPE_W / 2, y + 27, SCOPE_W - 6, 0.76F, running ? GREEN : LABEL);
    }

    static boolean mouseClicked(
            GeneratorMenu menu, GuiBigSC.ClearArmState clearArm,
            double mouseX, double mouseY, int button, int x, int y, boolean shiftDown
    ) {
        if (button != 0 || !handles(menu.getSyncedGeneratorType())) return false;
        double mx = mouseX - x, my = mouseY - y;
        boolean filled = !menu.getSyncedTank(0).isEmpty();
        boolean clear = filled && GuiBigSC.isOverClear(CLEAR_X, CLEAR_Y, mx, my);
        boolean tank = GuiBigSC.isOver(TANK_X, TANK_Y, TANK_W, TANK_H, mx, my);
        if ((clear && clearArm.click(0)) || (tank && filled && shiftDown)) {
            SCNetwork.sendButtonClick(menu.containerId, menu.getBlockPos(),
                    GeneratorMenu.BTN_CLEAR_TANK_BASE, 0);
        }
        return clear || tank;
    }

    static boolean renderTooltip(
            GuiGraphics g, Font font, GeneratorMenu menu, GuiPowerSC powerWidget,
            GuiBigSC.ClearArmState clearArm, @Nullable Slot hoveredSlot,
            int x, int y, int mouseX, int mouseY
    ) {
        if (!handles(menu.getSyncedGeneratorType())) return false;
        double mx = mouseX - x, my = mouseY - y;
        if (hoveredSlot != null && hoveredSlot.hasItem()) return false;
        List<Component> powerTip = powerWidget.tooltip(mx, my);
        if (!powerTip.isEmpty()) {
            g.renderComponentTooltip(font, powerTip, mouseX, mouseY);
            return true;
        }
        FluidStack fuel = menu.getSyncedTank(0);
        List<Component> lines = new ArrayList<>();
        if (!fuel.isEmpty() && GuiBigSC.isOverClear(CLEAR_X, CLEAR_Y, mx, my)) {
            boolean armed = clearArm.isArmed(0);
            lines.add(Component.literal(armed ? "Нажмите ещё раз для слива" : "Очистить бак (2 клика)")
                    .withStyle(armed ? ChatFormatting.RED : ChatFormatting.YELLOW));
        } else if (GuiBigSC.isOver(TANK_X, TANK_Y, TANK_W, TANK_H, mx, my)) {
            lines.add(Component.literal(menu.getSyncedGeneratorType() == GeneratorType.STEAM_TURBINE
                    ? "Бак пара" : "Бак водорода").withStyle(ChatFormatting.AQUA));
            lines.add(fuel.isEmpty() ? Component.literal("Пусто") : fuel.getHoverName());
            lines.add(Component.literal(fuel.getAmount() + " / " + menu.getSyncedTankCapacity() + " мБ"));
            if (!fuel.isEmpty()) lines.add(Component.literal("Shift + ЛКМ — слить бак").withStyle(ChatFormatting.RED));
        } else if (GuiBigSC.isOver(CARD_X, CARD_Y, CARD_W, CARD_H, mx, my)) {
            double rate = fuelRate(menu);
            lines.add(Component.literal("Расход при работе: " + rateText(rate) + " мБ/т").withStyle(ChatFormatting.AQUA));
            if (!fuel.isEmpty()) lines.add(Component.literal("Запас: " + reserve(fuel, rate)).withStyle(ChatFormatting.GOLD));
        } else if (GuiBigSC.isOver(SCOPE_X, CARD_Y, SCOPE_W, CARD_H, mx, my)) {
            long output = menu.isSyncedPowerOn() ? menu.getSyncedLastOutputEu() : 0L;
            lines.add(Component.literal("Выработка: " + output + " / " + menu.getSyncedRatedOutputEu() + " EU/t")
                    .withStyle(ChatFormatting.GREEN));
        } else if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, mx, my)) {
            lines.add(Component.literal("Энергия").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(menu.getSyncedEnergy() + " / " + menu.getSyncedMaxEnergy() + " EU"));
        } else if (GuiBigSC.isOver(SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y, 16, 16, mx, my)
                && menu.getSlot(2).getItem().isEmpty()) {
            lines.add(Component.literal("Зарядка аккумулятора").withStyle(ChatFormatting.GRAY));
        } else {
            return false;
        }
        g.renderComponentTooltip(font, lines, mouseX, mouseY);
        return true;
    }

    private static double fuelRate(GeneratorMenu menu) {
        return menu.getSyncedGeneratorType().fuelRateMb() * (menu.getSyncedFuelPercent() / 100.0D);
    }

    private static String rateText(double rate) {
        return rate == Math.rint(rate) ? Long.toString(Math.round(rate))
                : String.format(Locale.ROOT, "%.2f", rate).replaceAll("0$", "").replace('.', ',');
    }

    private static String reserve(FluidStack fuel, double rate) {
        if (rate <= 0.0D || fuel.isEmpty()) return "0 с";
        long s = Math.max(1L, (long) Math.ceil(fuel.getAmount() / rate / 20.0D));
        if (s >= 3600L) return s / 3600 + " ч " + s % 3600 / 60 + " мин";
        if (s >= 60L) return s / 60 + " мин " + s % 60 + " с";
        return s + " с";
    }

    private static void card(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + CARD_H, FRAME);
        g.fill(x + 1, y + 1, x + w - 1, y + CARD_H - 1, PANEL);
    }

    private static void text(GuiGraphics g, Font font, String value, int cx, int y,
                             int maxWidth, float scale, int color) {
        int width = font.width(value);
        if (width <= 0) return;
        float fit = Math.min(scale, maxWidth / (float) width);
        g.pose().pushPose();
        try {
            g.pose().translate(cx - width * fit * 0.5F, y, 0.0F);
            g.pose().scale(fit, fit, 1.0F);
            g.drawString(font, value, 0, 0, color, false);
        } finally {
            g.pose().popPose();
        }
    }
}
