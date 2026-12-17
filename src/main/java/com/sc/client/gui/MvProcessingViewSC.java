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

    private static final Tank INPUT_A = new Tank(0, 80, 14, 81, "Входной бак А");
    private static final Tank INPUT_B = new Tank(1, 97, 14, 98, "Входной бак Б");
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
        drawScope(g, font, menu, x + 78, y + 82, 125, 29, time, working, power);
    }

    private static void drawInductionChamber(
            GuiGraphics g, int x, int y, float time,
            boolean working, boolean power, int heat
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, 125, 54);
        int cx = x + 62;
        int cy = y + 27;

        g.fill(x + 4, y + 4, x + 121, y + 50, 0xFF091A25);

        for (int i = 0; i < 4; i++) {
            int rx = x + 5 + (i % 2) * 112;
            int ry = y + 5 + (i / 2) * 41;
            g.fill(rx, ry, rx + 3, ry + 3, 0xFF293844);
            g.fill(rx, ry, rx + 2, ry + 2, 0xFF8293A0);
        }

        if (working) {
            for (int i = 0; i < 3; i++) {
                float pulse = (float) Math.sin(time * 0.18F + i * 1.8F);
                int alpha = 115 + Math.round(55 * pulse);
                ellipse(g, cx, cy, 40 + i * 6, 14 + i * 3,
                        (alpha << 24) | 0x38DCFF);
            }
        }

        g.fill(cx - 29, y + 44, cx + 30, y + 48, 0xFF394954);
        g.fill(cx - 26, y + 44, cx + 27, y + 45, 0xFF9AABB5);

        int hot = working ? 0xFFFF8825 : heat > 0 ? 0xFFAE4B1D : 0xFF48505A;
        if (working) {
            g.fill(cx - 22, y + 9, cx + 23, y + 44, 0x35FF691A);
        }

        for (int row = 0; row < 31; row++) {
            int inset = row / 7;
            int left = cx - 18 + inset;
            int right = cx + 19 - inset;
            int sy = y + 12 + row;
            g.fill(left, sy, right, sy + 1, 0xFF69717A);
            g.fill(left + 3, sy, right - 3, sy + 1, hot);
            if (working && row < 25) {
                g.fill(left + 6, sy, right - 6, sy + 1,
                        row < 6 ? 0xFFFFE38A : 0xFFFFAD32);
            }
        }

        g.fill(cx - 20, y + 10, cx + 21, y + 13, 0xFF9EADB5);
        g.fill(cx - 16, y + 11, cx + 17, y + 13,
                working ? 0xFFFFF1AD : 0xFF303A43);

        for (int i = 0; i < 5; i++) {
            int sy = y + 15 + i * 6;
            int copper = working ? 0xFFE47732 : power ? 0xFFAD5C2E : 0xFF654332;
            g.fill(cx - 27, sy, cx - 17, sy + 4, 0xFF63301C);
            g.fill(cx + 18, sy, cx + 28, sy + 4, 0xFF63301C);
            g.fill(cx - 26, sy, cx - 16, sy + 3, copper);
            g.fill(cx + 17, sy, cx + 27, sy + 3, copper);
            g.fill(cx - 25, sy, cx - 17, sy + 1, 0xFFFFB46A);
            g.fill(cx + 18, sy, cx + 26, sy + 1, 0xFFFFB46A);
            g.fill(cx - 22, sy + 3, cx + 23, sy + 4,
                    working ? 0xBFFF9845 : 0xAA8B4827);
        }

        if (working) {
            for (int i = 0; i < 5; i++) {
                int rise = (int) ((time * 0.7F + i * 2.3F) % 8.0F);
                int sx = cx - 12 + i * 6;
                g.fill(sx, y + 10 - rise, sx + 1, y + 12 - rise, 0xCCFFD56A);
            }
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
        int cy = y + 51;
        int tint = productColor(menu);
        double angle = working ? time * 0.34D : Math.PI / 4.0D;

        LVMachineViewHelperSC.drawCard(g, left, y + 25, width, 54);
        disc(g, cx, cy, 24, 0xFF354854);
        disc(g, cx, cy, 22, 0xFF152A35);
        disc(g, cx, cy, 20, 0xFF07151E);
        ellipse(g, cx, cy, 18, 18, working ? 0xFF328BA3 : CYAN_DIM);

        for (int i = 0; i < 4; i++) {
            double a = angle + i * Math.PI / 2.0D;
            double cos = Math.cos(a);
            double sin = Math.sin(a);

            for (int r = 3; r <= 15; r++) {
                int px = cx + (int) Math.round(cos * r);
                int py = cy + (int) Math.round(sin * r);
                g.fill(px - 1, py - 1, px + 2, py + 2, 0xFF7E919F);
                g.fill(px, py, px + 1, py + 1, 0xFFD4E3E9);
            }

            int tx = cx + (int) Math.round(cos * 16);
            int ty = cy + (int) Math.round(sin * 16);
            disc(g, tx, ty, 4, 0xFF354550);
            disc(g, tx, ty, 3, power ? tint : 0xFF46535B);
            g.fill(tx - 1, ty - 2, tx + 1, ty - 1, 0xAAFFFFFF);

            if (working) {
                for (int j = 1; j <= 5; j++) {
                    double trail = a - j * 0.085D;
                    int px = cx + (int) Math.round(Math.cos(trail) * 16);
                    int py = cy + (int) Math.round(Math.sin(trail) * 16);
                    g.fill(px, py, px + 2, py + 2,
                            ((125 - j * 18) << 24) | (tint & 0xFFFFFF));
                }
            }
        }

        disc(g, cx, cy, 6, 0xFF344651);
        disc(g, cx, cy, 4, 0xFFA8B7C0);
        disc(g, cx, cy, 2, working ? CYAN : 0xFF445865);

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
        int cx = left + 26;
        int color = reactionColor(menu);

        LVMachineViewHelperSC.drawCard(g, left, top, 52, 54);
        g.fill(left + 5, top + 5, left + 47, top + 49, 0xFF426374);
        g.fill(left + 7, top + 6, left + 45, top + 48, 0xFF102631);

        boolean liquid = !menu.getSyncedFluid(0).isEmpty()
                || !menu.getSyncedFluid(1).isEmpty()
                || !menu.getSyncedFluid(2).isEmpty();

        if (liquid || working) {
            for (int i = 0; i < 36; i++) {
                int wave = working ? (int) Math.round(Math.sin(time * 0.22D + i * 0.4D)) : 0;
                int sx = left + 8 + i;
                int sy = top + 18 + wave;
                g.fill(sx, sy, sx + 1, top + 47, 0xA0000000 | (color & 0xFFFFFF));
                g.fill(sx, sy, sx + 1, sy + 1, color);
            }
        }

        if (working) {
            for (int i = 0; i < 13; i++) {
                int rise = (int) ((time * (0.32F + i % 4 * 0.08F) + i * 7) % 26);
                int bx = left + 11 + (i * 11) % 29;
                bx += (int) Math.round(Math.sin(time * 0.16D + i) * 1.5D);
                int by = top + 45 - rise;
                int size = 1 + i % 2;
                g.fill(bx, by, bx + size, by + size, 0xCCB7F8FF);
                g.fill(bx, by, bx + 1, by + 1, 0xEEFFFFFF);
            }
        }

        g.fill(cx - 7, top + 2, cx + 8, top + 8, 0xFF657D8D);
        g.fill(cx - 5, top + 3, cx + 6, top + 5, power ? CYAN : CYAN_DIM);
        g.fill(cx - 1, top + 7, cx + 2, top + 40, 0xFF8AABB9);
        g.fill(cx, top + 8, cx + 1, top + 39, 0xFFDBEDF3);

        double a = working ? time * 0.32D : 0.0D;
        for (int i = 0; i < 2; i++) {
            int sy = top + 29 + i * 10;
            int span = 3 + (int) Math.round(Math.abs(Math.cos(a + i * 1.57D)) * 11);
            g.fill(cx - span, sy, cx + span + 1, sy + 3, 0xFF536D7D);
            g.fill(cx - span, sy, cx + span + 1, sy + 1, 0xFFB5D9E5);
        }

        g.fill(left + 8, top + 8, left + 10, top + 46, 0x4099EFFF);
        g.fill(left + 42, top + 8, left + 44, top + 46, 0x3099EFFF);
        g.fill(left + 4, top + 48, left + 48, top + 51, 0xFF738997);
        g.fill(left + 52, top + 27, left + 68, top + 30, 0xFF365568);
        g.fill(left + 52, top + 28, left + 68, top + 29, working ? color : CYAN_DIM);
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
                tank.w(), TANK_H, tank.clearX(), CLEAR_Y, mx, my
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
