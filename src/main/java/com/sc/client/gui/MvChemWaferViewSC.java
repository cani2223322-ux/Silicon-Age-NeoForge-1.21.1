package com.sc.client.gui;

import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

final class MvChemWaferViewSC {

    private static final int CYAN = 0xFF55DDF5;
    private static final int GREEN = 0xFF67E887;
    private static final int CHLORINE = 0xFFB5ED54;
    private static final int AMBER = 0xFFFFBD55;
    private static final int RED = 0xFFFF6241;
    private static final int WHITE = 0xFFE0EDF5;
    private static final int LABEL = 0xFF91B7C9;
    private static final int DIM = 0xFF365565;
    private static final int DARK = 0xFF040D14;
    private static final int GRID = 0xFF102B39;
    private static final int FRAME = 0xFF28586E;
    private static final int STEEL = 0xFF728494;
    private static final int LIGHT = 0xFFB5C9D7;
    private static final int SHADOW = 0xFF354451;

    private static final String[] MODES = {
            "Рассол", "Вода", "Тяж.", "Соль"
    };

    private record Tank(
            int index, int x, int y, int w, int h,
            int clearX, int clearY, String label
    ) {
    }

    private static final Tank[] ELECTROLYZER_TANKS = {
            new Tank(0, 80, 38, 13, 56, 81, 97, "Входной бак 1"),
            new Tank(1, 96, 38, 13, 56, 97, 97, "Входной бак 2"),
            new Tank(2, 172, 38, 13, 56, 173, 97, "Выходной бак 1"),
            new Tank(3, 188, 38, 13, 56, 189, 97, "Выходной бак 2")
    };

    private static final Tank[] CVD_TANKS = {
            new Tank(0, 80, 27, 14, 66, 82, 96, "Трихлорсилан (SiHCl3)"),
            new Tank(1, 97, 27, 14, 66, 99, 96, "Водород (H2)")
    };

    private static final Tank[] SAW_TANKS = {
            new Tank(0, 186, 27, 15, 66, 188, 96, "Вода для охлаждения")
    };

    private static final Tank[] NO_TANKS = {};

    private MvChemWaferViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.CHLOR_ALKALI_ELECTROLYZER
                || type == MachineType.CVD_CHAMBER
                || type == MachineType.WIRE_SAW;
    }

    private static Tank[] tanks(MachineType type) {
        return switch (type) {
            case CHLOR_ALKALI_ELECTROLYZER -> ELECTROLYZER_TANKS;
            case CVD_CHAMBER -> CVD_TANKS;
            case WIRE_SAW -> SAW_TANKS;
            default -> NO_TANKS;
        };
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

        drawProgress(g, font, type, x, y, progress, working);

        for (Tank tank : tanks(type)) {
            LVMachineViewHelperSC.drawCompactTankWithClear(
                    g, menu, clearArm, tank.index(), x, y,
                    tank.x(), tank.y(), tank.w(), tank.h(),
                    tank.clearX(), tank.clearY(), mouseX - x, mouseY - y
            );
        }

        switch (type) {
            case CHLOR_ALKALI_ELECTROLYZER ->
                    drawElectrolyzer(g, font, menu, x, y, time, working);
            case CVD_CHAMBER ->
                    drawReactor(g, font, menu, x, y, time, progress, working, power);
            case WIRE_SAW ->
                    drawSaw(g, font, menu, x, y, time, progress, working);
            default -> {
            }
        }
    }

    private static void drawProgress(
            GuiGraphics g, Font font, MachineType type,
            int x, int y, float progress, boolean working
    ) {
        String name = switch (type) {
            case CHLOR_ALKALI_ELECTROLYZER -> "Электролиз";
            case CVD_CHAMBER -> "Осаждение";
            case WIRE_SAW -> "Резка";
            default -> "";
        };
        int color = type == MachineType.CVD_CHAMBER ? AMBER : CYAN;
        int percent = Math.round(progress * 100.0F);

        LVMachineViewHelperSC.drawCard(g, x + 12, y + 49, 60, 35);
        TextFitSC.drawCentered(
                g, font, name + " " + percent + "%",
                x + 42, y + 52, 56, working ? color : LABEL
        );
        g.fill(x + 16, y + 63, x + 68, y + 67, DARK);
        int width = Math.round(progress * 50.0F);
        if (width > 0) {
            g.fill(x + 17, y + 64, x + 17 + width, y + 66, color);
        }
        LVMachineViewHelperSC.drawDownArrow(
                g, x + 42, y + 69, 13, progress, working, color, DIM
        );
    }

    private static int activeMode(MachineMenu menu) {
        boolean water = false;
        for (int i = 0; i < 2; i++) {
            FluidStack fluid = menu.getSyncedFluid(i);
            if (fluid.isEmpty()) {
                continue;
            }
            String id = BuiltInRegistries.FLUID.getKey(fluid.getFluid())
                    .getPath().toLowerCase(Locale.ROOT);
            if (id.contains("brine") || id.contains("salt_water")
                    || id.contains("saltwater") || id.contains("saline")) {
                return 0;
            }
            if (id.contains("heavy_water") || id.contains("heavywater")
                    || id.contains("deuterium_oxide")) {
                return 2;
            }
            if (id.contains("salt") || id.contains("sodium_chloride")) {
                return 3;
            }
            water |= id.contains("water");
        }
        for (int i = 0; i < 3; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) {
                String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
                if (id.contains("salt") || id.contains("sodium_chloride")) {
                    return 3;
                }
            }
        }
        return water ? 1 : -1;
    }

    private static void drawElectrolyzer(
            GuiGraphics g, Font font, MachineMenu menu,
            int x, int y, float time, boolean working
    ) {
        int mode = activeMode(menu);
        for (int i = 0; i < MODES.length; i++) {
            int bx = x + 78 + i * 32;
            boolean selected = i == mode;
            g.fill(bx, y + 24, bx + 31, y + 36, selected ? CYAN : FRAME);
            g.fill(bx + 1, y + 25, bx + 30, y + 35,
                    selected ? 0xFF104456 : DARK);
            TextFitSC.drawCentered(g, font, MODES[i], bx + 15, y + 26,
                    28, selected ? WHITE : LABEL);
        }

        int a = x + 112;
        int b = y + 38;
        LVMachineViewHelperSC.drawCard(g, a, b, 57, 57);
        Gui25DSceneSC.draw(g, "chlor_alkali", 80, 128,
                a + 1, b + 1, 55, 55, working, menu.isSyncedPowerOn());

        if (working) {
            Gui25DSceneSC.drawBubbles(g, a + 17, b + 20, 10, 25, time, CHLORINE, 6);
            Gui25DSceneSC.drawBubbles(g, a + 30, b + 20, 10, 25, time + 7, CYAN, 6);
            Gui25DSceneSC.drawSparks(g, a + 21, b + 15, 3, 3, time, CHLORINE, 3);
            Gui25DSceneSC.drawSparks(g, a + 35, b + 15, 3, 3, time + 4, CYAN, 3);
        }

        TextFitSC.drawCentered(g, font, "Анод", a + 13, y + 98, 26, CHLORINE);
        TextFitSC.drawCentered(g, font, "Катод", a + 43, y + 98, 28, CYAN);
    }

    private static void drawElectrode(
            GuiGraphics g, int x, int y, int color, boolean positive
    ) {
        g.fill(x, y, x + 6, y + 35, SHADOW);
        g.fill(x + 1, y + 1, x + 5, y + 34, STEEL);
        g.fill(x + 1, y + 2, x + 2, y + 32, LIGHT);
        g.fill(x, y, x + 6, y + 3, color);
        g.fill(x + 1, y + 7, x + 5, y + 8, WHITE);
        if (positive) {
            g.fill(x + 2, y + 6, x + 3, y + 10, WHITE);
        }
    }

    private static void drawBubbles(
            GuiGraphics g, int x, int y, float time, int color
    ) {
        for (int i = 0; i < 9; i++) {
            float phase = (time * (0.65F + i % 3 * 0.13F) + i * 4.3F) % 36.0F;
            int bx = x + 3 + (int) Math.round(Math.sin(time * 0.13 + i * 2.7) * 3);
            int by = y + 36 - (int) phase;
            int size = i % 3 == 0 ? 3 : 2;
            g.fill(bx, by, bx + size, by + size, color);
            g.fill(bx, by, bx + 1, by + 1, WHITE);
            if (size == 3) {
                g.fill(bx + 1, by + 1, bx + 2, by + 2, DARK);
            }
        }
    }

    private static void drawReactor(
            GuiGraphics g, Font font, MachineMenu menu,
            int x, int y, float time, float progress,
            boolean working, boolean power
    ) {
        int a = x + 115;
        int b = y + 25;
        LVMachineViewHelperSC.drawCard(g, a, b, 88, 55);
        Gui25DSceneSC.draw(g, "cvd_chamber", 112, 144,
                a + 1, b + 1, 86, 53, working, power);

        if (working) {
            for (int i = 0; i < 3; i++) {
                int rx = a + 34 + i * 10;
                float phase = time + i * 3.0F;
                int alpha = 65 + (int) (24 * Math.sin(phase * 0.32F));
                int glow = (alpha << 24) | 0x00FF6518;
                g.fill(rx - 3, b + 21, rx - 1, b + 39, glow);
                g.fill(rx + 2, b + 21, rx + 4, b + 39, glow);
                g.fill(rx - 3, b + 19, rx + 4, b + 22, glow);
                Gui25DSceneSC.drawPulseAura(g, rx, b + 22, 4, phase, 0xFFFF701C);
            }

            for (int i = 0; i < 10; i++) {
                int px = a + 30 + (i * 11) % 28
                        + (int) Math.round(Math.sin(time * 0.17F + i));
                int py = b + 34 - (int) ((time * 0.48F + i * 3.7F) % 22);
                g.fill(px, py, px + 1, py + 2, 0x77FFE2BC);
            }
        }

        long eu = menu.getSyncedEffectiveEuPerTick();
        LVMachineViewHelperSC.drawOscilloscope(
                g, font, a, y + 83, 88, 29, time, working, power,
                eu, working ? "-" + eu + " EU/t" : "0 EU/t"
        );
    }

    private static void drawSiliconRod(
            GuiGraphics g, int x, int y,
            float progress, float time, boolean working
    ) {
        float smooth = progress * progress * (3.0F - 2.0F * progress);
        float radius = 0.75F + smooth * 2.25F;
        int r = Math.round(radius);
        int body = working ? 0xFFFF4827 : STEEL;
        int core = working ? 0xFFFFD18B : LIGHT;

        if (working) {
            int alpha = 45 + (int) (12.0 * Math.sin(time * 0.24));
            drawU(g, x, y, r + 2, (alpha << 24) | 0x00FF4820);
            drawU(g, x, y, r + 1, 0x77FF401C);
        }
        drawU(g, x, y, r, body);
        drawU(g, x, y, 0, core);
    }

    private static void drawU(GuiGraphics g, int x, int y, int r, int color) {
        g.fill(x - r, y + 2, x + r + 1, y + 24, color);
        g.fill(x + 10 - r, y + 2, x + 11 + r, y + 24, color);
        g.fill(x + 2 - r, y - r, x + 9 + r, y + r + 1, color);
        g.fill(x + 1 - r, y + 1 - r, x + 2 + r, y + 3, color);
        g.fill(x + 9 - r, y + 1 - r, x + 10 + r, y + 3, color);
    }

    private static void drawSaw(
            GuiGraphics g, Font font, MachineMenu menu,
            int x, int y, float time, float progress, boolean working
    ) {
        int a = x + 80;
        int b = y + 25;
        LVMachineViewHelperSC.drawCard(g, a, b, 103, 47);
        Gui25DSceneSC.draw(g, "wire_saw", 176, 96,
                a + 1, b + 1, 101, 45, working, menu.isSyncedPowerOn());

        if (working) {
            int wireY = b + 25;
            int sx = a + 51 + (int) Math.round(Math.sin(time * 0.42F) * 17);
            Gui25DSceneSC.drawSparks(g, sx, wireY, 5, 3, time, AMBER, 5);
            Gui25DSceneSC.drawSparks(g, a + 102 - (sx - a), wireY,
                    3, 2, time + 6, CYAN, 3);
            Gui25DSceneSC.drawFlowPackets(g, a + 24, a + 79, wireY, time, CYAN, 4);
        }

        int lit = Math.clamp((int) (progress * 8.0F), 0, 8);
        for (int i = 0; i < 8; i++) {
            drawWafer(g, a + 4 + i * 12, y + 75, i < lit);
        }
        drawWireCard(g, font, menu, a, y + 89);
    }

    private static void drawWafer(GuiGraphics g, int x, int y, boolean lit) {
        int edge = lit ? CYAN : DIM;
        int face = lit ? 0xFF408DB9 : 0xFF1E3545;
        g.fill(x + 2, y, x + 8, y + 10, edge);
        g.fill(x, y + 2, x + 10, y + 8, edge);
        g.fill(x + 1, y + 1, x + 9, y + 9, edge);
        g.fill(x + 2, y + 2, x + 8, y + 8, face);
        g.fill(x + 3, y + 1, x + 7, y + 9, face);
        g.fill(x + 1, y + 3, x + 9, y + 7, face);
        g.fill(x + 2, y + 3, x + 7, y + 4, lit ? WHITE : STEEL);
        g.fill(x + 4, y + 5, x + 5, y + 8, edge);
    }

    private static ItemStack findWire(MachineMenu menu) {
        for (int i = 0; i < 3; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (stack.isEmpty() || !stack.isDamageableItem()) {
                continue;
            }
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            if (id.contains("wire")
                    || stack.getItem().getClass().getSimpleName().equals("ItemToolSC")) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void drawWireCard(
            GuiGraphics g, Font font, MachineMenu menu, int x, int y
    ) {
        ItemStack wire = findWire(menu);
        int max = wire.isEmpty() ? 0 : wire.getMaxDamage();
        int remaining = Math.max(0, max - wire.getDamageValue());
        float fraction = LVMachineViewHelperSC.fraction(remaining, max);
        int color = fraction > 0.5F ? GREEN : fraction > 0.2F ? AMBER : RED;
        LVMachineViewHelperSC.drawCard(g, x, y, 103, 23);
        TextFitSC.drawCentered(
                g, font, "Проволока " + remaining + "/" + max,
                x + 51, y + 3, 97, wire.isEmpty() ? LABEL : WHITE
        );
        int segments = (int) Math.ceil(fraction * 10.0F);
        for (int i = 0; i < 10; i++) {
            int sx = x + 7 + i * 9;
            g.fill(sx, y + 15, sx + 8, y + 19, i < segments ? color : DIM);
        }
    }

    static boolean mouseClicked(
            MachineMenu menu, GuiBigSC.ClearArmState clearArm,
            double mouseX, double mouseY, int button,
            int x, int y, boolean shiftDown
    ) {
        if (button != 0) {
            return false;
        }
        for (Tank tank : tanks(menu.getSyncedMachineType())) {
            if (LVMachineViewHelperSC.handleTankClearClick(
                    menu, clearArm, tank.index(),
                    tank.x(), tank.y(), tank.w(), tank.h(),
                    tank.clearX(), tank.clearY(),
                    mouseX - x, mouseY - y, shiftDown
            )) {
                return true;
            }
        }
        return false;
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
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY
        )) {
            return true;
        }

        double mx = mouseX - x;
        double my = mouseY - y;
        for (Tank tank : tanks(type)) {
            if (LVMachineViewHelperSC.renderTankTooltip(
                    g, font, menu, clearArm, tank.index(), tank.label(),
                    tank.x(), tank.y(), tank.w(), tank.h(),
                    tank.clearX(), tank.clearY(), mx, my, mouseX, mouseY
            )) {
                return true;
            }
        }

        String tip = null;
        if (GuiBigSC.isOver(12, 49, 60, 35, mx, my)) {
            tip = "Прогресс: " + menu.getSyncedProgressTicks()
                    + " / " + menu.getSyncedTotalTicks() + " тиков";
        } else if (type == MachineType.WIRE_SAW
                && GuiBigSC.isOver(80, 89, 103, 23, mx, my)) {
            ItemStack wire = findWire(menu);
            tip = wire.isEmpty() ? "Установите алмазную проволоку"
                    : "Остаток прочности: "
                    + Math.max(0, wire.getMaxDamage() - wire.getDamageValue())
                    + " / " + wire.getMaxDamage();
        } else if (type == MachineType.CVD_CHAMBER
                && GuiBigSC.isOver(115, 25, 88, 55, mx, my)) {
            tip = "Осаждение поликристаллического кремния";
        } else if (type == MachineType.CHLOR_ALKALI_ELECTROLYZER
                && GuiBigSC.isOver(112, 38, 57, 57, mx, my)) {
            tip = "Мембранная электролитическая ячейка";
        }
        if (tip != null) {
            g.renderTooltip(font, Component.literal(tip).withStyle(ChatFormatting.AQUA),
                    mouseX, mouseY);
            return true;
        }
        return false;
    }
}
