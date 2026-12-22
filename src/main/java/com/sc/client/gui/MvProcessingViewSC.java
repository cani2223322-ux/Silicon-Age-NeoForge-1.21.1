package com.sc.client.gui;

import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * Интерфейсы индукционной печи, центрифуги и химического реактора MV.
 *
 * Для соответствия макету MachineMenu должен включать эти три машины
 * в leftColumn3x3 и batteryUnderGauge. У индукционной печи необходимо
 * скрыть слоты 2 и 5 и запретить помещение предметов в слот 2.
 * В переданной версии MachineMenu эти условия пока отсутствуют.
 *
 * Проценты выхода центрифуги заданы согласно макету. MachineMenu
 * не передаёт индивидуальные вероятности текущего рецепта.
 *
 * Локальная сборка не выполнялась в режиме только чтения.
 */
final class MvProcessingViewSC {

    private static final int CYAN = 0xFF52DEFF;
    private static final int CYAN_DIM = 0xFF17465A;
    private static final int ORANGE = 0xFFFFA238;
    private static final int ORANGE_DIM = 0xFF65391D;
    private static final int GREEN = 0xFF71ED8C;
    private static final int WHITE = 0xFFE0F4FA;
    private static final int MUTED = 0xFF7895A6;
    private static final int DARK = 0xFF07131C;

    private static final int XP_X = 11;
    private static final int XP_Y = 74;
    private static final int XP_W = 61;
    private static final int XP_H = 12;

    private static final int HEAT_X = 12;
    private static final int HEAT_Y = 68;
    private static final int HEAT_W = 59;

    private static final int PROGRESS_X = 12;
    private static final int PROGRESS_Y = 64;
    private static final int PROGRESS_W = 59;

    private static final int TANK_Y = 27;
    private static final int TANK_H = 66;
    private static final int CLEAR_Y = 96;

    private record Tank(int index, int x, int w, int clearX, String label) {
    }

    private static final Tank INPUT_A = new Tank(0, 80, 15, 81, "Входной бак А");
    private static final Tank INPUT_B = new Tank(1, 97, 15, 98, "Входной бак Б");
    private static final Tank OUTPUT = new Tank(2, 184, 16, 186, "Выходной бак");

    private MvProcessingViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.INDUCTION_FURNACE
                || type == MachineType.CENTRIFUGE
                || type == MachineType.CHEM_REACTOR;
    }

    static void renderBg(
            GuiGraphics g, Font font, MachineMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            Component title, int x, int y, int mouseX, int mouseY
    ) {
        MachineType type = menu.getSyncedMachineType();
        if (!handles(type)) return;

        LVMachineViewHelperSC.drawWindowAndEnergy(
                g, font, menu, powerWidget, title, x, y, mouseX, mouseY
        );

        boolean power = menu.isSyncedPowerOn();
        boolean working = power && menu.isSyncedWorking();
        float progress = LVMachineViewHelperSC.progress(menu);
        float time = (Util.getMillis() % 1_000_000L) / 50.0F;
        double mx = mouseX - x;
        double my = mouseY - y;

        g.fill(x + 74, y + 26, x + 75, y + 109, 0x883CAADC);
        g.fill(x + 75, y + 32, x + 76, y + 103, 0x203CAADC);

        if (type == MachineType.INDUCTION_FURNACE) {
            drawInduction(g, font, menu, x, y, mx, my, time, progress, working, power);
            return;
        }

        LVMachineViewHelperSC.draw3x3Slots(g, menu, x, y);

        if (type == MachineType.CENTRIFUGE) {
            drawProgress(g, font, x, y, "Разделение", progress, working, power);
            boolean fluidOutput = !menu.getSyncedFluid(2).isEmpty();
            drawCentrifuge(g, font, menu, x, y, time, working, power, fluidOutput);
            if (fluidOutput) {
                drawTank(g, menu, clearArm, OUTPUT, x, y, mx, my);
            }
        } else {
            drawProgress(g, font, x, y, "Реакция", progress, working, power);
            drawTank(g, menu, clearArm, INPUT_A, x, y, mx, my);
            drawTank(g, menu, clearArm, INPUT_B, x, y, mx, my);
            drawTank(g, menu, clearArm, OUTPUT, x, y, mx, my);
            drawReactor(g, menu, x, y, time, working, power);
            drawScope(g, font, menu, x + 114, y + 83, 66, 28, time, working, power);
        }
    }

    private static void drawInduction(
            GuiGraphics g, Font font, MachineMenu menu,
            int x, int y, double mx, double my, float time,
            float progress, boolean working, boolean power
    ) {
        for (int i = 0; i < 2; i++) {
            Slot input = menu.getSlot(i);
            Slot output = menu.getSlot(i + 3);
            GuiHoloSC.slot(g, x + input.x, y + input.y, input.hasItem());
            GuiHoloSC.slot(g, x + output.x, y + output.y, output.hasItem());

            LVMachineViewHelperSC.drawDownArrow(
                    g, x + 22 + i * 20, y + 48, 17,
                    progress, working, ORANGE, power ? ORANGE_DIM : 0xFF28313A
            );
        }

        int heat = Math.clamp(menu.getSyncedHeat(), 0, 100);
        int xp = (int) Math.floor(menu.getSyncedStoredXp());

        TextFitSC.drawCentered(g, font, heat + "%", x + 61, y + 33, 22, ORANGE);
        TextFitSC.drawCentered(g, font, "Нагрев", x + 61, y + 47, 22, MUTED);
        TextFitSC.drawCentered(g, font, xp + " XP", x + 61, y + 57, 22, GREEN);

        drawBar(g, x + HEAT_X, y + HEAT_Y, HEAT_W, 4, heat / 100.0F, ORANGE);

        boolean hover = GuiBigSC.isOver(XP_X, XP_Y, XP_W, XP_H, mx, my);
        int bx = x + XP_X;
        int by = y + XP_Y;
        int border = xp <= 0 ? 0xFF284052 : hover ? 0xFF94FF70 : 0xFF45AC80;

        g.fill(bx, by, bx + XP_W, by + XP_H, border);
        g.fillGradient(
                bx + 1, by + 1, bx + XP_W - 1, by + XP_H - 1,
                xp <= 0 ? 0xFF11202A : hover ? 0xFF225544 : 0xFF153C35,
                xp <= 0 ? DARK : 0xFF0A211D
        );
        TextFitSC.drawCentered(
                g, font, "Забрать XP", bx + XP_W / 2, by + 2,
                XP_W - 4, xp > 0 ? WHITE : MUTED
        );

        drawInductionChamber(g, x + 78, y + 25, time, working, power, heat);

        // Keep-warm toggle button in the free top-right corner of the crucible card
        boolean warm = menu.isSyncedKeepWarm();
        int wx = x + 153;
        int wy = y + 28;
        int ww = 47;
        int wh = 12;
        boolean wHover = GuiBigSC.isOver(153, 28, ww, wh, mx, my);
        int wBorder = warm ? (wHover ? 0xFFFFD070 : ORANGE) : (wHover ? 0xFF66B8D8 : 0xFF28485A);
        g.fill(wx, wy, wx + ww, wy + wh, wBorder);
        g.fillGradient(wx + 1, wy + 1, wx + ww - 1, wy + wh - 1,
                warm ? 0xFF563210 : (wHover ? 0xFF1A3A4A : 0xFF11222E),
                warm ? 0xFF2D1606 : DARK);
        TextFitSC.drawCentered(g, font, "Подогрев", wx + ww / 2, wy + 2, ww - 4,
                warm ? 0xFFFFE08A : MUTED);

        drawScope(g, font, menu, x + 78, y + 82, 125, 29, time, working, power);
    }

    private static void drawInductionChamber(
            GuiGraphics g, int x, int y, float time,
            boolean working, boolean power, int heat
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, 125, 54);
        Gui25DSceneSC.draw(g, "induction_furnace", 160, 128,
                x + 2, y + 2, 121, 50, working, power);

        if (working) {
            Gui25DSceneSC.drawPulseAura(g, x + 62, y + 29,
                    7 + Math.clamp(heat, 0, 100) / 25, time, ORANGE);
            Gui25DSceneSC.drawSparks(g, x + 62, y + 26,
                    19, 13, time, CYAN, 6);
        }
    }

    private static void drawProgress(
            GuiGraphics g, Font font, int x, int y, String label,
            float progress, boolean working, boolean power
    ) {
        TextFitSC.drawCentered(
                g, font, label + " " + Math.round(progress * 100) + "%",
                x + 41, y + 52, 61, working ? CYAN : MUTED
        );
        drawBar(g, x + PROGRESS_X, y + PROGRESS_Y, PROGRESS_W, 7, progress, CYAN);

        String status = !power ? "Выключено" : working ? "Работает" : "Ожидание";
        TextFitSC.drawCentered(
                g, font, status, x + 41, y + 76, 59,
                !power ? GuiHoloSC.BAD : working ? GREEN : MUTED
        );
    }

    private static void drawBar(
            GuiGraphics g, int x, int y, int w, int h, float value, int color
    ) {
        g.fill(x, y, x + w, y + h, 0xFF315062);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, DARK);
        int filled = Math.round((w - 2) * Math.clamp(value, 0.0F, 1.0F));
        if (filled > 0) {
            g.fill(x + 1, y + 1, x + 1 + filled, y + h - 1, color);
            g.fill(x + 1, y + 1, x + 1 + filled, y + 2, 0x66FFFFFF);
        }
    }

    private static void drawCentrifuge(
            GuiGraphics g, Font font, MachineMenu menu, int x, int y,
            float time, boolean working, boolean power, boolean fluidOutput
    ) {
        int left = x + 78;
        int width = fluidOutput ? 102 : 125;
        int cx = left + width / 2;
        int cy = y + 50;

        LVMachineViewHelperSC.drawCard(g, left, y + 25, width, 54);
        Gui25DSceneSC.draw(g, "centrifuge", 160, 96,
                left + 2, y + 27, width - 4, 50, working, power);

        if (working) {
            int tint = productColor(menu);
            for (int i = 0; i < 3; i++) {
                double a = time * 0.42D + i * Math.PI * 2.0D / 3.0D;
                int px = cx + (int) Math.round(Math.cos(a) * 17);
                int py = cy + (int) Math.round(Math.sin(a) * 8);
                g.fill(px - 2, py - 1, px + 3, py + 2, 0x6652DEFF);
                g.fill(px - 1, py, px + 2, py + 1, 0xEEFFFFFF);
            }
            Gui25DSceneSC.drawSparks(g, cx, cy, 21, 11, time, tint, 5);
        }

        LVMachineViewHelperSC.drawCard(g, left, y + 81, width, 30);
        ItemStack product = firstStack(menu, 3, 6);
        if (product.isEmpty()) product = firstStack(menu, 0, 3);

        String name = product.isEmpty() ? "Нет сырья" : product.getHoverName().getString();
        TextFitSC.drawCentered(g, font, name, cx, y + 84, width - 6, WHITE);
        TextFitSC.draw(g, font, "Осн. 100%", left + 4, y + 97, width / 2 - 5, GREEN);
        TextFitSC.draw(g, font, "Побочн. +15%", cx + 1, y + 97, width / 2 - 5, CYAN);
    }

    private static void drawReactor(
            GuiGraphics g, MachineMenu menu, int x, int y,
            float time, boolean working, boolean power
    ) {
        int left = x + 114;
        int top = y + 26;

        LVMachineViewHelperSC.drawCard(g, left, top, 66, 54);
        Gui25DSceneSC.draw(g, "chem_reactor", 96, 160,
                left + 2, top + 2, 62, 50, working, power);

        if (working) {
            Gui25DSceneSC.drawBubbles(g, left + 27, top + 15,
                    12, 25, time, reactionColor(menu), 8);
        }
    }

    private static void drawScope(
            GuiGraphics g, Font font, MachineMenu menu, int x, int y,
            int w, int h, float time, boolean working, boolean power
    ) {
        long eu = menu.getSyncedEffectiveEuPerTick();
        if (eu <= 0) eu = menu.getSyncedMachineType().euPerTick();
        LVMachineViewHelperSC.drawOscilloscope(
                g, font, x, y, w, h, time, working, power, eu, null
        );
    }

    private static void drawTank(
            GuiGraphics g, MachineMenu menu, GuiBigSC.ClearArmState arm,
            Tank tank, int x, int y, double mx, double my
    ) {
        LVMachineViewHelperSC.drawCompactTankWithClear(
                g, menu, arm, tank.index(), x, y, tank.x(), TANK_Y,
                Math.max(15, tank.w()), TANK_H, tank.clearX(), CLEAR_Y, mx, my
        );
    }

    static boolean mouseClicked(
            MachineMenu menu, GuiBigSC.ClearArmState clearArm,
            double mouseX, double mouseY, int button,
            int x, int y, boolean shiftDown
    ) {
        if (button != 0) return false;
        MachineType type = menu.getSyncedMachineType();
        double mx = mouseX - x;
        double my = mouseY - y;

        if (type == MachineType.INDUCTION_FURNACE) {
            if (GuiBigSC.isOver(153, 28, 47, 12, mx, my)) {
                LVMachineViewHelperSC.sendButton(menu, MachineMenu.BTN_TOGGLE_KEEP_WARM);
                return true;
            }
            if (!GuiBigSC.isOver(XP_X, XP_Y, XP_W, XP_H, mx, my)) return false;
            if (menu.getSyncedStoredXp() >= 1.0F) {
                LVMachineViewHelperSC.sendButton(menu, MachineMenu.BTN_TAKE_XP);
            }
            return true;
        }

        if (type == MachineType.CHEM_REACTOR) {
            if (clickTank(menu, clearArm, INPUT_A, mx, my, shiftDown)) return true;
            if (clickTank(menu, clearArm, INPUT_B, mx, my, shiftDown)) return true;
        }

        return (type == MachineType.CHEM_REACTOR || type == MachineType.CENTRIFUGE)
                && clickTank(menu, clearArm, OUTPUT, mx, my, shiftDown);
    }

    private static boolean clickTank(
            MachineMenu menu, GuiBigSC.ClearArmState arm,
            Tank tank, double mx, double my, boolean shift
    ) {
        return LVMachineViewHelperSC.handleTankClearClick(
                menu, arm, tank.index(), tank.x(), TANK_Y, tank.w(), TANK_H,
                tank.clearX(), CLEAR_Y, mx, my, shift
        );
    }

    static boolean renderTooltip(
            GuiGraphics g, Font font, MachineMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            @Nullable Slot hoveredSlot, int x, int y, int mouseX, int mouseY
    ) {
        MachineType type = menu.getSyncedMachineType();
        if (!handles(type)) return false;

        if (LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY
        )) return true;

        if (hoveredSlot != null) {
            if (hoveredSlot.hasItem()) return false;
            int index = hoveredSlot.index;
            if (index < 0 || index > 6) return false;
            if (type == MachineType.INDUCTION_FURNACE && (index == 2 || index == 5)) {
                return false;
            }
            String label = index == 6 ? "Батарея питания"
                    : index < 3 ? "Вход сырья" : "Выход продукции";
            g.renderTooltip(font, Component.literal(label).withStyle(ChatFormatting.AQUA),
                    mouseX, mouseY);
            return true;
        }

        double mx = mouseX - x;
        double my = mouseY - y;

        if (type == MachineType.CHEM_REACTOR) {
            if (tankTip(g, font, menu, clearArm, INPUT_A, mx, my, mouseX, mouseY)) return true;
            if (tankTip(g, font, menu, clearArm, INPUT_B, mx, my, mouseX, mouseY)) return true;
        }

        if (type == MachineType.CHEM_REACTOR
                || (type == MachineType.CENTRIFUGE && !menu.getSyncedFluid(2).isEmpty())) {
            if (tankTip(g, font, menu, clearArm, OUTPUT, mx, my, mouseX, mouseY)) return true;
        }

        List<Component> lines = new ArrayList<>();
        if (type == MachineType.INDUCTION_FURNACE
                && GuiBigSC.isOver(153, 28, 47, 12, mx, my)) {
            boolean warm = menu.isSyncedKeepWarm();
            lines.add(Component.literal("Поддержание нагрева: " + (warm ? "ВКЛ" : "ВЫКЛ"))
                    .withStyle(warm ? ChatFormatting.GOLD : ChatFormatting.GRAY));
            lines.add(Component.literal("Расход на холостом ходу: 2 EU/t").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal("Удерживает 100% нагрева для мгновенной плавки")
                    .withStyle(ChatFormatting.GRAY));
        } else if (type == MachineType.INDUCTION_FURNACE
                && GuiBigSC.isOver(XP_X, XP_Y, XP_W, XP_H, mx, my)) {
            lines.add(Component.literal("Накопленный опыт").withStyle(ChatFormatting.GREEN));
            lines.add(Component.literal(String.format(
                    Locale.ROOT, "%.2f XP", menu.getSyncedStoredXp()
            )));
            lines.add(Component.literal(menu.getSyncedStoredXp() >= 1.0F
                    ? "Нажмите, чтобы забрать опыт" : "Опыт накапливается при плавке")
                    .withStyle(ChatFormatting.GRAY));
        } else if (type == MachineType.INDUCTION_FURNACE
                && GuiBigSC.isOver(11, 47, 61, 26, mx, my)) {
            lines.add(Component.literal("Индукционный нагрев").withStyle(ChatFormatting.GOLD));
            lines.add(Component.literal("Нагрев: " + menu.getSyncedHeat() + "%"));
            lines.add(Component.literal("Параллельных потоков: 2").withStyle(ChatFormatting.GRAY));
        } else if (GuiBigSC.isOver(12, 49, 59, 35, mx, my)
                || GuiBigSC.isOver(
                        type == MachineType.CHEM_REACTOR ? 114 : 78, 25,
                        type == MachineType.CHEM_REACTOR ? 66
                                : type == MachineType.CENTRIFUGE
                                && !menu.getSyncedFluid(2).isEmpty() ? 102 : 125,
                        86, mx, my
                )) {
            String name = switch (type) {
                case INDUCTION_FURNACE -> "Индукционная плавка";
                case CENTRIFUGE -> "Центробежное разделение";
                default -> "Химическая реакция";
            };
            lines.add(Component.literal(name).withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal("Прогресс: "
                    + Math.round(LVMachineViewHelperSC.progress(menu) * 100) + "%"));
            int remaining = Math.max(0, menu.getSyncedTotalTicks() - menu.getSyncedProgressTicks());
            if (menu.getSyncedTotalTicks() > 0) {
                lines.add(Component.literal(String.format(
                        Locale.ROOT, "Осталось: %.1f с", remaining / 20.0D
                )).withStyle(ChatFormatting.GRAY));
            }
            lines.add(Component.literal("Расход: " + menu.getSyncedEffectiveEuPerTick()
                    + " EU/t").withStyle(ChatFormatting.YELLOW));
        }

        if (lines.isEmpty()) return false;
        g.renderComponentTooltip(font, lines, mouseX, mouseY);
        return true;
    }

    private static boolean tankTip(
            GuiGraphics g, Font font, MachineMenu menu, GuiBigSC.ClearArmState arm,
            Tank tank, double mx, double my, int mouseX, int mouseY
    ) {
        return LVMachineViewHelperSC.renderTankTooltip(
                g, font, menu, arm, tank.index(), tank.label(), tank.x(), TANK_Y,
                tank.w(), TANK_H, tank.clearX(), CLEAR_Y, mx, my, mouseX, mouseY
        );
    }

    private static ItemStack firstStack(MachineMenu menu, int start, int end) {
        for (int i = start; i < end; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static int productColor(MachineMenu menu) {
        ItemStack stack = firstStack(menu, 0, 3);
        if (stack.isEmpty()) stack = firstStack(menu, 3, 6);
        if (stack.isEmpty()) return fluidColor(menu.getSyncedFluid(2), CYAN);

        int tint = Minecraft.getInstance().getItemColors().getColor(stack, 0);
        if (tint != -1) return 0xFF000000 | (tint & 0xFFFFFF);

        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (id.contains("copper")) return 0xFFE78D55;
        if (id.contains("gold")) return 0xFFFFCF52;
        if (id.contains("iron")) return 0xFFC9CFD4;
        if (id.contains("uranium")) return 0xFF86DB48;
        if (id.contains("redstone")) return 0xFFEA4848;
        if (id.contains("silicon")) return 0xFF9AA4D6;
        return 0xFF76BED8;
    }

    private static int reactionColor(MachineMenu menu) {
        int a = fluidColor(menu.getSyncedFluid(0), CYAN);
        int b = fluidColor(menu.getSyncedFluid(1), GREEN);
        if (menu.getSyncedFluid(0).isEmpty()) a = b;
        if (menu.getSyncedFluid(1).isEmpty()) b = a;
        int mixed = 0xFF000000 | (((a & 0xFEFEFE) + (b & 0xFEFEFE)) >>> 1);
        return fluidColor(menu.getSyncedFluid(2), mixed);
    }

    private static int fluidColor(FluidStack fluid, int fallback) {
        if (fluid.isEmpty()) return fallback;
        int tint = IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid);
        return tint == -1 ? fallback : 0xFF000000 | (tint & 0xFFFFFF);
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(r * r - dy * dy);
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private static void ellipse(GuiGraphics g, int cx, int cy, int rx, int ry, int color) {
        int steps = Math.max(rx, ry) * 7;
        for (int i = 0; i < steps; i++) {
            double angle = i * Math.PI * 2.0D / steps;
            int px = cx + (int) Math.round(Math.cos(angle) * rx);
            int py = cy + (int) Math.round(Math.sin(angle) * ry);
            g.fill(px, py, px + 1, py + 1, color);
        }
    }
}
