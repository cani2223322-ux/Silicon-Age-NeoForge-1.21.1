package com.sc.client.gui;

import com.sc.capability.SCCapabilities;
import com.sc.energy.GeneratorType;
import com.sc.energy.IEnergyItemSC;
import com.sc.menu.GeneratorMenu;
import com.sc.menu.SCMenuLayout;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

final class WindRtgGeneratorViewSC {

    private static final int FRAME = 0xFF28586E;
    private static final int BG = 0xFF07131C;
    private static final int GRID = 0xFF0E2532;
    private static final int ZERO = 0xFF1A3F50;
    private static final int GREEN = 0xFF5AE66E;
    private static final int CYAN = 0xFF65D9FF;
    private static final int AMBER = 0xFFFFB64A;
    private static final int RED = 0xFFFF6558;
    private static final int WHITE = 0xFFE5F3FA;
    private static final int MUTED = 0xFF7595AA;
    private static final int DARK = 0xFF202A34;
    private static final int STEEL = 0xFF687989;
    private static final int LIGHT = 0xFFB7C7D5;
    private static final int SCOPE_Y = 77;
    private static final int SCOPE_H = 35;
    private static final int RIGHT = 205;
    private static final double TAU = Math.PI * 2.0D;

    private static final String[] TREFOIL = {
            "0011000001100",
            "0111100011110",
            "1111100011111",
            "1111100011111",
            "1111000001111",
            "0000011100000",
            "0000011100000",
            "0000011100000",
            "0000000000000",
            "0000111110000",
            "0001111111000",
            "0011111111100",
            "0001111111000"
    };

    private WindRtgGeneratorViewSC() {
    }

    static boolean handles(GeneratorType type) {
        return type == GeneratorType.WIND_TURBINE || type == GeneratorType.RTG;
    }

    static void renderBg(
            GuiGraphics g, Font font, GeneratorMenu menu, GuiPowerSC powerWidget,
            Component title, int x, int y, int mouseX, int mouseY
    ) {
        boolean wind = menu.getSyncedGeneratorType() == GeneratorType.WIND_TURBINE;
        boolean power = menu.isSyncedPowerOn();
        long energy = menu.getSyncedEnergy();
        long capacity = menu.getSyncedMaxEnergy();
        long output = Math.max(0L, menu.getSyncedLastOutputEu());
        long rated = menu.getSyncedRatedOutputEu();
        boolean running = power && output > 0L;
        float t = (Util.getMillis() % 3_600_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedOutputTier());
        GuiHoloSC.screen(g, x + SCMenuLayout.SCREEN_X, y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(g, x + SCMenuLayout.SCREEN_X + 2, y + SCMenuLayout.SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4, SCMenuLayout.SCREEN_H - 4);

        if (wind) {
            drawRotor(g, font, menu.getSlot(0).getItem(), x, y);
            drawWindScene(g, x + 67, y + 25, t, running, power);
            drawWeather(g, font, menu, x + 139, y + 25);
        } else {
            ItemStack upper = menu.getSlot(0).getItem();
            ItemStack lower = menu.getSlot(1).getItem();
            drawCapsules(g, font, x, y, upper, lower);
            drawRtgScene(g, x + 53, y + 25, t, running, power);
        }

        int start = wind ? 67 : 53;
        drawScope(g, font, x + start, y + SCOPE_Y, RIGHT - start, SCOPE_H,
                t, power, running, output, rated, !wind);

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
        GuiEnergyGaugeSC.draw(g, x + SCMenuLayout.GAUGE_X, y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, fraction(energy, capacity));
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    private static void drawWindScene(GuiGraphics g, int x, int y, float t,
                                      boolean working, boolean powerOn) {
        card(g, x, y, 69, 49);
        Gui25DSceneSC.draw(g, "wind_turbine", 112, 144,
                x + 1, y + 1, 67, 47, working, powerOn);
        if (!working) return;

        for (int i = 0; i < 7; i++) {
            int px = x + 3 + (int) (t * (1.1F + i * 0.09F) + i * 13) % 51;
            int py = y + 5 + i * 6;
            int len = 6 + i % 3 * 3;
            g.fill(px, py, px + len, py + 1, 0x7765D9FF);
            g.fill(px + len - 3, py, px + len, py + 1, 0xBBDAF8FF);
        }
        for (int i = 0; i < 3; i++) {
            double a = t * 0.28D + i * TAU / 3.0D;
            int px = x + 34 + (int) Math.round(Math.cos(a) * 13);
            int py = y + 16 + (int) Math.round(Math.sin(a) * 13);
            g.fill(px - 1, py - 1, px + 2, py + 2, 0x5565D9FF);
            g.fill(px, py, px + 1, py + 1, WHITE);
        }
    }

    private static void drawRtgScene(GuiGraphics g, int x, int y, float t,
                                     boolean working, boolean powerOn) {
        card(g, x, y, 152, 49);
        Gui25DSceneSC.draw(g, "rtg", 208, 112,
                x + 1, y + 1, 150, 47, working, powerOn);
        if (!working) return;

        Gui25DSceneSC.drawPulseAura(g, x + 76, y + 24, 13, t, GREEN);
        Gui25DSceneSC.drawSparks(g, x + 76, y + 24, 27, 11, t, GREEN, 6);
    }

    private static void card(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, FRAME);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, BG);
    }

    private static void label(GuiGraphics g, Font font, String text,
                              int cx, int y, int width, int color) {
        TextFitSC.drawCentered(g, font, text, cx, y, width, color);
    }

    private static void drawRotor(GuiGraphics g, Font font, ItemStack rotor, int x, int y) {
        card(g, x + 12, y + 25, 52, 87);
        label(g, font, "Ротор", x + 38, y + 28, 46, CYAN);
        GuiHoloSC.slot(g, x + 16, y + 40, !rotor.isEmpty());
        drawDurability(g, x + 16, y + 59, 44, rotor);
        label(g, font, durabilityText(rotor), x + 48, y + 45, 24, durabilityColor(rotor));
        String name = rotor.isEmpty() ? "Нет ротора" : rotor.getHoverName().getString();
        label(g, font, name, x + 38, y + 68, 46, rotor.isEmpty() ? AMBER : WHITE);
        g.fill(x + 16, y + 80, x + 60, y + 81, FRAME);
        label(g, font, "Состояние", x + 38, y + 85, 46, MUTED);
        String status = rotor.isEmpty() ? "Пусто"
                : rotor.isDamageableItem() && durability(rotor) <= 0.2F ? "Изношен" : "Установлен";
        label(g, font, status, x + 38, y + 98, 46, durabilityColor(rotor));
    }

    private static void drawCapsules(GuiGraphics g, Font font, int x, int y,
                                     ItemStack upper, ItemStack lower) {
        card(g, x + 12, y + 25, 38, 87);
        label(g, font, "Капсулы", x + 31, y + 27, 34, CYAN);
        drawCapsuleSlot(g, font, upper, x + 16, y + 36, "1");
        drawCapsuleSlot(g, font, lower, x + 16, y + 70, "2");
        label(g, font, "Ресурс", x + 31, y + 99, 34, MUTED);
    }

    private static void drawCapsuleSlot(GuiGraphics g, Font font, ItemStack stack,
                                        int x, int y, String number) {
        GuiHoloSC.slot(g, x, y, !stack.isEmpty());
        label(g, font, number, x + 24, y + 1, 10, stack.isEmpty() ? MUTED : CYAN);
        label(g, font, durabilityText(stack), x + 24, y + 11, 12, durabilityColor(stack));
        drawDurability(g, x, y + 20, 30, stack);
    }

    private static float durability(ItemStack stack) {
        if (stack.isEmpty()) return 0.0F;
        if (!stack.isDamageableItem()) return 1.0F;
        return fraction((long) stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage());
    }

    private static String durabilityText(ItemStack stack) {
        if (stack.isEmpty()) return "—";
        return stack.isDamageableItem() ? Math.round(durability(stack) * 100.0F) + "%" : "—";
    }

    private static int durabilityColor(ItemStack stack) {
        if (stack.isEmpty()) return MUTED;
        float value = durability(stack);
        return value <= 0.2F ? RED : value <= 0.5F ? AMBER : GREEN;
    }

    private static void drawDurability(GuiGraphics g, int x, int y, int w, ItemStack stack) {
        g.fill(x, y, x + w, y + 5, 0xFF02070B);
        g.fill(x + 1, y + 1, x + w - 1, y + 4, 0xFF263946);
        int fill = Math.round((w - 2) * durability(stack));
        if (fill > 0) {
            g.fill(x + 1, y + 1, x + 1 + fill, y + 4, durabilityColor(stack));
            g.fill(x + 1, y + 1, x + 1 + fill, y + 2, 0x55FFFFFF);
        }
    }

    private static void drawCompass(GuiGraphics g, Font font, int x, int y, float t, boolean running) {
        card(g, x, y, 69, 49);
        int cx = x + 23;
        int cy = y + 24;
        for (int i = 0; i < 96; i++) {
            double a = TAU * i / 96.0D;
            int px = cx + (int) Math.round(Math.cos(a) * 14);
            int py = cy + (int) Math.round(Math.sin(a) * 14);
            g.fill(px, py, px + 1, py + 1, i % 12 == 0 ? CYAN : FRAME);
        }
        g.fill(cx - 12, cy, cx + 13, cy + 1, ZERO);
        g.fill(cx, cy - 12, cx + 1, cy + 13, ZERO);
        label(g, font, "С", cx, y + 2, 8, CYAN);
        label(g, font, "Ю", cx, y + 39, 8, WHITE);
        label(g, font, "З", x + 5, cy - 4, 7, WHITE);
        label(g, font, "В", x + 41, cy - 4, 7, WHITE);

        double a = -1.05D + Math.sin(t * 0.075D) * 0.38D + Math.sin(t * 0.027D) * 0.24D;
        for (int d = -9; d <= 11; d++) {
            int px = cx + (int) Math.round(Math.cos(a) * d);
            int py = cy + (int) Math.round(Math.sin(a) * d);
            g.fill(px, py, px + 2, py + 2, d < 0 ? STEEL : AMBER);
        }
        int tipX = cx + (int) Math.round(Math.cos(a) * 11);
        int tipY = cy + (int) Math.round(Math.sin(a) * 11);
        for (int side : new int[]{-1, 1}) {
            for (int d = 0; d < 5; d++) {
                int px = tipX - (int) Math.round(Math.cos(a + side * 0.55D) * d);
                int py = tipY - (int) Math.round(Math.sin(a + side * 0.55D) * d);
                g.fill(px, py, px + 1, py + 1, AMBER);
            }
        }
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, WHITE);

        int ax = x + 56;
        int ay = y + 20;
        g.fill(ax - 1, ay, ax + 2, y + 39, STEEL);
        g.fill(ax, ay, ax + 1, y + 38, LIGHT);
        g.fill(ax - 5, y + 38, ax + 6, y + 41, STEEL);
        for (int i = 0; i < 3; i++) {
            double angle = i * TAU / 3.0D + (running ? t * 0.24D : 0.0D);
            for (int d = 1; d <= 8; d++) {
                int px = ax + (int) Math.round(Math.cos(angle) * d);
                int py = ay + (int) Math.round(Math.sin(angle) * d);
                g.fill(px, py, px + 1, py + 1, LIGHT);
                if (d == 8) {
                    g.fill(px - 2, py - 2, px + 3, py + 3, STEEL);
                    g.fill(px - 2, py - 2, px + 2, py + 1, running ? CYAN : LIGHT);
                }
            }
        }
        g.fill(ax - 1, ay - 1, ax + 2, ay + 2, WHITE);
    }

    private static String weather() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return "Нет данных";
        return level.isThundering() ? "Гроза" : level.isRaining() ? "Дождь" : "Ясно";
    }

    private static void drawWeather(GuiGraphics g, Font font, GeneratorMenu menu, int x, int y) {
        card(g, x, y, 66, 49);
        String state = weather();
        int color = switch (state) {
            case "Гроза" -> AMBER;
            case "Дождь" -> CYAN;
            case "Ясно" -> GREEN;
            default -> MUTED;
        };
        label(g, font, "Погода", x + 33, y + 3, 60, MUTED);
        label(g, font, state, x + 33, y + 13, 60, color);
        g.fill(x + 5, y + 24, x + 61, y + 25, FRAME);
        label(g, font, "Высота", x + 33, y + 27, 60, MUTED);
        label(g, font, Integer.toString(menu.getBlockPos().getY()), x + 33, y + 37, 60, WHITE);
    }

    private static void drawDrum(GuiGraphics g, int x, int y, float t,
                                 boolean upper, boolean lower, boolean running) {
        card(g, x, y, 152, 49);
        for (int i = 0; i < 15; i++) {
            int fx = x + 13 + i * 9;
            g.fill(fx, y + 6, fx + 5, y + 44, DARK);
            g.fill(fx + 1, y + 6, fx + 4, y + 43, STEEL);
            g.fill(fx + 1, y + 6, fx + 2, y + 42, LIGHT);
        }
        g.fillGradient(x + 9, y + 10, x + 143, y + 40, LIGHT, DARK);
        g.fill(x + 11, y + 12, x + 141, y + 38, STEEL);
        g.fill(x + 19, y + 12, x + 108, y + 38, 0xFF101A22);
        for (int dx : new int[]{7, 137}) {
            g.fill(x + dx, y + 9, x + dx + 8, y + 41, DARK);
            g.fillGradient(x + dx + 1, y + 10, x + dx + 7, y + 40, LIGHT, STEEL);
            g.fill(x + dx + 3, y + 14, x + dx + 5, y + 36, 0xFF40505E);
        }
        drawBay(g, x + 22, y + 14, upper, GREEN, t, running);
        drawBay(g, x + 22, y + 26, lower, AMBER, t + 12.0F, running);
        g.fill(x + 111, y + 15, x + 132, y + 36, DARK);
        g.fill(x + 112, y + 16, x + 131, y + 35, 0xFFFFD321);
        for (int row = 0; row < TREFOIL.length; row++) {
            for (int col = 0; col < TREFOIL[row].length(); col++) {
                if (TREFOIL[row].charAt(col) == '1') {
                    g.fill(x + 115 + col, y + 19 + row, x + 116 + col, y + 20 + row, 0xFF101010);
                }
            }
        }
        if (running) {
            for (int i = 0; i < 8; i++) {
                int sx = x + 22 + i * 15 + (int) Math.round(Math.sin(t * 0.18D + i) * 2);
                int sy = y + 2 + Math.floorMod(i * 3 - (int) (t * 0.25F), 5);
                g.fill(sx, sy, sx + 3, sy + 1, 0xAAFFD080);
                g.fill(sx + 2, sy + 1, sx + 5, sy + 2, 0x66FFAB42);
            }
        }
    }

    private static void drawBay(GuiGraphics g, int x, int y, boolean present,
                                int color, float t, boolean running) {
        g.fill(x, y + 1, x + 83, y + 9, DARK);
        g.fill(x + 3, y, x + 80, y + 10, STEEL);
        g.fill(x + 7, y + 1, x + 76, y + 9, present ? color : 0xFF263440);
        g.fill(x + 7, y + 6, x + 76, y + 9, 0x66000000);
        g.fill(x + 8, y + 2, x + 75, y + 3, present ? 0xAAFFFFFF : 0xFF42515B);
        for (int dx : new int[]{3, 76}) {
            g.fill(x + dx, y + 1, x + dx + 4, y + 9, LIGHT);
            g.fill(x + dx, y + 6, x + dx + 4, y + 9, STEEL);
        }
        if (present && running) {
            int px = x + 8 + (int) (t * 0.8F) % 62;
            g.fill(px, y + 1, px + 5, y + 9, 0x55FFFFFF);
        }
    }

    private static void drawScope(GuiGraphics g, Font font, int x, int y, int w, int h,
                                  float t, boolean power, boolean running, long output,
                                  long rated, boolean rtg) {
        card(g, x, y, w, h);
        int mid = y + h / 2;
        for (int px = x + 10; px < x + w - 1; px += 10)
            g.fill(px, y + 1, px + 1, y + h - 1, GRID);
        for (int dy = -8; dy <= 8; dy += 8)
            g.fill(x + 1, mid + dy, x + w - 1, mid + dy + 1, dy == 0 ? ZERO : GRID);

        double amp = 3.0D + 7.0D * fraction(output, rated);
        int previous = mid;
        for (int i = 1; i < w - 1; i++) {
            double phase = i * 0.23D - t * 0.38D;
            double wave = Math.sin(phase) * 0.85D + Math.sin(phase * 2.0D) * 0.15D;
            int py = running ? mid + (int) Math.round(wave * amp) : mid;
            if (i == 1) previous = py;
            int top = Math.min(previous, py);
            int bottom = Math.max(previous, py);
            if (running) g.fill(x + i, top - 1, x + i + 1, bottom + 2, 0x445AE66E);
            g.fill(x + i, top, x + i + 1, bottom + 1, running ? GREEN : 0xFF2A4554);
            previous = py;
        }
        String rate = !power ? "Выключен" : running ? "+" + format(output) + " EU/t" : "0 EU/t";
        g.fill(x + w - 65, y + 2, x + w - 2, y + 12, 0xDD06121A);
        label(g, font, rate, x + w - 33, y + 3, 60, running ? GREEN : MUTED);
        if (rtg && running) {
            g.fill(x + 2, y + h - 12, x + 76, y + h - 2, 0xDD06121A);
            label(g, font, "24/7 стабильно", x + 39, y + h - 11, 71, GREEN);
        }
    }

    static boolean renderTooltip(
            GuiGraphics g, Font font, GeneratorMenu menu, GuiPowerSC powerWidget,
            @Nullable Slot hoveredSlot, int x, int y, int mouseX, int mouseY
    ) {
        if (hoveredSlot != null && hoveredSlot.hasItem()) return false;
        double mx = mouseX - x;
        double my = mouseY - y;
        boolean wind = menu.getSyncedGeneratorType() == GeneratorType.WIND_TURBINE;
        int start = wind ? 67 : 53;
        List<Component> lines = powerWidget.tooltip(mx, my);
        if (lines.isEmpty()) {
            if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.POWER_GAUGE_Y,
                    SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, mx, my)) {
                lines = List.of(Component.literal("Запас энергии").withStyle(ChatFormatting.AQUA),
                        Component.literal(format(menu.getSyncedEnergy()) + " / "
                                + format(menu.getSyncedMaxEnergy()) + " EU"));
            } else if (GuiBigSC.isOver(start, SCOPE_Y, RIGHT - start, SCOPE_H, mx, my)) {
                lines = List.of(Component.literal("Выработка").withStyle(ChatFormatting.GREEN),
                        Component.literal(format(menu.getSyncedLastOutputEu()) + " / "
                                + format(menu.getSyncedRatedOutputEu()) + " EU/t"),
                        Component.literal("Напряжение выхода: "
                                + menu.getSyncedOutputTier().getVoltage() + " EU/t"));
            } else if (GuiBigSC.isOver(12, 25, wind ? 52 : 38, 87, mx, my)) {
                int index = wind || my < 65 ? 0 : 1;
                ItemStack stack = menu.getSlot(index).getItem();
                String name = wind ? "Ротор" : "Изотопная капсула " + (index + 1);
                String state = stack.isEmpty() ? "Слот пуст" : stack.isDamageableItem()
                        ? "Остаточный ресурс: " + durabilityText(stack) : "Ресурс не указан";
                lines = List.of(Component.literal(name).withStyle(ChatFormatting.AQUA),
                        Component.literal(state));
            } else if (wind && GuiBigSC.isOver(67, 25, 138, 49, mx, my)) {
                lines = List.of(Component.literal("Метеостанция").withStyle(ChatFormatting.AQUA),
                        Component.literal("Высота: " + menu.getBlockPos().getY()),
                        Component.literal("Погода: " + weather()),
                        Component.literal("Направление ветра показано условно").withStyle(ChatFormatting.GRAY));
            } else if (!wind && GuiBigSC.isOver(53, 25, 152, 49, mx, my)) {
                int count = (menu.getSlot(0).hasItem() ? 1 : 0) + (menu.getSlot(1).hasItem() ? 1 : 0);
                lines = List.of(Component.literal("Изотопный барабан").withStyle(ChatFormatting.GOLD),
                        Component.literal("Установлено капсул: " + count + " / 2"));
            } else if (GuiBigSC.isOver(SCMenuLayout.BATTERY_X - 1, SCMenuLayout.BATTERY_Y - 1,
                    18, 18, mx, my) && !menu.getSlot(2).hasItem()) {
                lines = List.of(Component.literal("Зарядка батареи").withStyle(ChatFormatting.GRAY));
            } else {
                return false;
            }
        }
        g.renderComponentTooltip(font, lines, mouseX, mouseY);
        return true;
    }

    private static float fraction(long value, long max) {
        return max <= 0L || value <= 0L ? 0.0F : value >= max ? 1.0F : (float) ((double) value / max);
    }

    private static String format(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }
}
