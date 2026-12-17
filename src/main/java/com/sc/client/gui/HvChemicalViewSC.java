package com.sc.client.gui;

import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

final class HvChemicalViewSC {

    private static final int PANEL = 0xFF07131C;
    private static final int FRAME = 0xFF28586E;
    private static final int DIM = 0xFF658594;
    private static final int WHITE = 0xFFE0F4FA;
    private static final int CYAN = 0xFF55DDF4;
    private static final int BLUE = 0xFF489BE8;
    private static final int ICE = 0xFFA8EEFF;
    private static final int GREEN = 0xFF5AE66E;
    private static final int AMBER = 0xFFFFB443;
    private static final int ORANGE = 0xFFFF762E;
    private static final int VIOLET = 0xFFC789FF;
    private static final int STEEL = 0xFF687D8C;
    private static final int LIGHT = 0xFFB4C7D2;
    private static final int DARK = 0xFF243746;

    private static final String[] DOPANTS = {"P-n", "B-p", "As-n"};
    private static final int[] DOPANT_COLORS = {CYAN, ORANGE, VIOLET};

    private static final String[] AIR_MODES = {
            "Воздух: O2+Ar", "Гелий+Криптон"
    };

    private static final String[] PRODUCTS = {
            "Дизель", "Этан.", "Поли.", "Битум", "Газ"
    };

    private static final int[] PRODUCT_COLORS = {
            AMBER, GREEN, CYAN, 0xFFD59B73, VIOLET
    };

    private static final int[] PRODUCT_WIDTHS = {29, 24, 24, 25, 18};

    private record Tank(
            int index, int x, int y, int w, int h,
            int clearX, int clearY, String label
    ) {
    }

    private static final Tank[] ION_TANKS = {
            new Tank(0, 186, 27, 15, 66, 188, 96, "Легирующий газ")
    };

    private static final Tank[] AIR_TANKS = {
            new Tank(0, 80, 38, 14, 56, 82, 97, "Вода / хладагент"),
            new Tank(2, 168, 38, 14, 56, 170, 97, "Основной газ"),
            new Tank(3, 186, 38, 14, 56, 188, 97, "Побочный газ")
    };

    private static final Tank[] REFINERY_TANKS = {
            new Tank(0, 80, 38, 14, 56, 82, 97, "Нефть"),
            new Tank(2, 186, 38, 14, 56, 188, 97, "Дизель / продукт")
    };

    private HvChemicalViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.ION_IMPLANTER
                || type == MachineType.AIR_SEPARATOR
                || type == MachineType.REFINERY;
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

        float time = (Util.getMillis() % 3_600_000L) / 50.0F;
        boolean working = menu.isSyncedPowerOn() && menu.isSyncedWorking();
        float progress = LVMachineViewHelperSC.progress(menu);

        drawProgress(g, font, type, x, y, progress, working);

        switch (type) {
            case ION_IMPLANTER ->
                    drawImplanter(g, font, menu, x, y, time, working);
            case AIR_SEPARATOR ->
                    drawSeparator(g, font, menu, x, y, time, working);
            case REFINERY ->
                    drawRefinery(g, font, menu, x, y, time, working);
            default -> {
                return;
            }
        }

        for (Tank tank : tanks(type)) {
            LVMachineViewHelperSC.drawCompactTankWithClear(
                    g, menu, clearArm, tank.index(),
                    x, y, tank.x(), tank.y(), tank.w(), tank.h(),
                    tank.clearX(), tank.clearY(), mouseX - x, mouseY - y
            );
        }
    }

    static boolean mouseClicked(
            MachineMenu menu, GuiBigSC.ClearArmState clearArm,
            double mouseX, double mouseY, int button,
            int x, int y, boolean shiftDown
    ) {
        MachineType type = menu.getSyncedMachineType();
        if (button != 0 || !handles(type)) {
            return false;
        }

        for (Tank tank : tanks(type)) {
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
        if (!handles(type)) {
            return false;
        }

        if (LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY
        )) {
            return true;
        }

        if (hoveredSlot != null) {
            return false;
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
        if (GuiBigSC.isOver(13, 49, 58, 36, mx, my)) {
            tip = "Прогресс: " + menu.getSyncedProgressTicks()
                    + " / " + menu.getSyncedTotalTicks() + " тактов";
        } else if (type == MachineType.ION_IMPLANTER) {
            if (GuiBigSC.isOver(80, 24, 102, 11, mx, my)) {
                tip = "Фосфин / Трихлорид бора / Арсин";
            } else if (GuiBigSC.isOver(80, 66, 102, 13, mx, my)) {
                tip = "Нагрев: " + menu.getSyncedHeat()
                        + (menu.isSyncedCoolingDown() ? " — охлаждение" : "");
            } else if (GuiBigSC.isOver(80, 82, 102, 29, mx, my)) {
                tip = "Потребление: " + (menu.isSyncedWorking()
                        ? menu.getSyncedEffectiveEuPerTick() : 0L) + " EU/t";
            }
        } else if (type == MachineType.AIR_SEPARATOR
                && GuiBigSC.isOver(98, 38, 66, 70, mx, my)) {
            tip = "Криогенная ректификация";
        } else if (type == MachineType.REFINERY
                && GuiBigSC.isOver(98, 97, 82, 14, mx, my)) {
            tip = hasCatalyst(menu)
                    ? "Катализатор установлен" : "Нет катализатора";
        }

        if (tip != null) {
            g.renderTooltip(font, Component.literal(tip), mouseX, mouseY);
            return true;
        }
        return false;
    }

    private static Tank[] tanks(MachineType type) {
        return switch (type) {
            case ION_IMPLANTER -> ION_TANKS;
            case AIR_SEPARATOR -> AIR_TANKS;
            case REFINERY -> REFINERY_TANKS;
            default -> throw new IllegalArgumentException(type.name());
        };
    }

    private static void drawProgress(
            GuiGraphics g, Font font, MachineType type,
            int x, int y, float progress, boolean working
    ) {
        String name = switch (type) {
            case ION_IMPLANTER -> "Имплант.";
            case AIR_SEPARATOR -> "Раздел.";
            case REFINERY -> "Крекинг";
            default -> "";
        };
        int color = type == MachineType.REFINERY ? AMBER : CYAN;
        int percent = Math.round(progress * 100.0F);

        LVMachineViewHelperSC.drawCard(g, x + 13, y + 49, 58, 14);
        TextFitSC.drawCentered(g, font, name + " " + percent + "%",
                x + 42, y + 52, 54, working ? color : DIM);
        LVMachineViewHelperSC.drawDownArrow(
                g, x + 42, y + 65, 20, progress, working, color, FRAME
        );
    }

    private static void badge(
            GuiGraphics g, Font font, int x, int y, int w, int h,
            String text, boolean active, int color
    ) {
        g.fill(x, y, x + w, y + h, active ? color : FRAME);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
        if (active) {
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1,
                    0x30000000 | (color & 0xFFFFFF));
        }
        TextFitSC.drawCentered(g, font, text, x + w / 2,
                y + (h - 8) / 2, w - 4, active ? color : DIM);
    }

    private static void drawImplanter(
            GuiGraphics g, Font font, MachineMenu menu,
            int x, int y, float time, boolean working
    ) {
        int active = dopant(fluidId(menu, 0));
        for (int i = 0; i < DOPANTS.length; i++) {
            badge(g, font, x + 80 + i * 34, y + 24, 33, 11,
                    DOPANTS[i], i == active, DOPANT_COLORS[i]);
        }

        boolean power = menu.isSyncedPowerOn();
        boolean running = working && !menu.isSyncedCoolingDown();
        LVMachineViewHelperSC.drawCard(g, x + 80, y + 37, 102, 42);
        Gui25DSceneSC.draw(g, "ion_implanter", 144, 112,
                x + 81, y + 38, 100, 28, running, power);

        if (running) {
            Gui25DSceneSC.drawVerticalBeam(g, x + 131, y + 45, y + 59, time, CYAN);
            Gui25DSceneSC.drawSparks(g, x + 131, y + 59, 7, 2, time, CYAN, 6);
        }

        int heat = Math.clamp(menu.getSyncedHeat(), 0, 100);
        int heatColor = menu.isSyncedCoolingDown() ? ICE : ORANGE;
        TextFitSC.drawCentered(g, font, "Нагрев " + heat + "%",
                x + 111, y + 68, 57, heatColor);
        g.fill(x + 141, y + 69, x + 178, y + 75, DARK);
        g.fill(x + 142, y + 70, x + 142 + heat * 35 / 100, y + 74, heatColor);

        LVMachineViewHelperSC.drawOscilloscope(
                g, font, x + 80, y + 82, 102, 29, time,
                running, power, menu.getSyncedEffectiveEuPerTick(), null
        );
    }

    private static void drawSeparator(
            GuiGraphics g, Font font, MachineMenu menu,
            int x, int y, float time, boolean working
    ) {
        String fluids = fluidId(menu, 0) + " "
                + fluidId(menu, 2) + " " + fluidId(menu, 3);
        boolean rare = contains(fluids, "helium", "krypton", "гелий", "криптон");
        boolean air = !rare && contains(fluids,
                "oxygen", "argon", "air", "water", "coolant", "кислород", "аргон");

        badge(g, font, x + 80, y + 24, 61, 11, AIR_MODES[0], air, CYAN);
        badge(g, font, x + 143, y + 24, 61, 11, AIR_MODES[1], rare, VIOLET);

        LVMachineViewHelperSC.drawCard(g, x + 98, y + 38, 66, 70);
        Gui25DSceneSC.draw(g, "air_separator", 96, 144,
                x + 99, y + 39, 64, 68, working, menu.isSyncedPowerOn());

        if (working) {
            Gui25DSceneSC.drawBubbles(g, x + 123, y + 53, 16, 40,
                    time * 0.55F, CYAN, 9);
            Gui25DSceneSC.drawBubbles(g, x + 125, y + 45, 12, 15,
                    time * 0.35F, ICE, 4);
        }
    }

    private static void drawRefinery(
            GuiGraphics g, Font font, MachineMenu menu,
            int x, int y, float time, boolean working
    ) {
        int active = product(fluidId(menu, 2));
        int bx = x + 80;
        for (int i = 0; i < PRODUCTS.length; i++) {
            badge(g, font, bx, y + 24, PRODUCT_WIDTHS[i], 11,
                    PRODUCTS[i], active == i, PRODUCT_COLORS[i]);
            bx += PRODUCT_WIDTHS[i] + 1;
        }

        LVMachineViewHelperSC.drawCard(g, x + 98, y + 38, 82, 56);
        Gui25DSceneSC.draw(g, "refinery", 112, 128,
                x + 99, y + 39, 80, 54, working, menu.isSyncedPowerOn());

        if (working) {
            Gui25DSceneSC.drawBubbles(g, x + 132, y + 48, 14, 34,
                    time * 0.65F, AMBER, 8);
        }

        badge(g, font, x + 98, y + 97, 82, 14,
                "Катализатор", hasCatalyst(menu), GREEN);
    }

    private static void drawColumn(
            GuiGraphics g, int cx, int top, int height, int stages,
            float time, boolean working, boolean cold
    ) {
        int bottom = top + height;
        int liquid = cold ? 0xFF216B99 : 0xFF8F4D1F;
        int bright = cold ? ICE : AMBER;
        int inner = cold ? 0xFF102E46 : 0xFF302016;

        g.fill(cx - 13, top - 2, cx + 13, bottom + 2, STEEL);
        g.fill(cx - 17, top, cx + 17, bottom, LIGHT);
        g.fill(cx - 16, top + 1, cx + 16, bottom - 1, STEEL);
        g.fill(cx - 14, top + 2, cx + 14, bottom - 2, inner);
        g.fill(cx - 13, top + 3, cx - 11, bottom - 3, 0x445FE4FF);

        int spacing = (height - 5) / stages;
        for (int i = 0; i < stages; i++) {
            int py = bottom - 4 - i * spacing;
            g.fill(cx - 14, py - 3, cx + 14, py, liquid);
            g.fill(cx - 14, py - 3, cx + 14, py - 2, bright);
            g.fill(cx - 18, py, cx + 18, py + 2, STEEL);
            g.fill(cx - 16, py, cx + 16, py + 1, LIGHT);

            if (working) {
                for (int j = 0; j < 5; j++) {
                    float rise = (time * 0.35F + j * 2.7F + i) % (spacing - 2);
                    int px = cx - 11 + j * 5
                            + (int) Math.round(Math.sin(time * 0.2F + i + j));
                    int by = py - 2 - (int) rise;
                    g.fill(px, by, px + 2, by + 2, bright);
                    g.fill(px, by, px + 1, by + 1, WHITE);
                }
            }
        }
    }

    private static String fluidId(MachineMenu menu, int index) {
        FluidStack fluid = menu.getSyncedFluid(index);
        if (fluid.isEmpty()) {
            return "";
        }
        var key = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
        return key == null ? "" : key.getPath().toLowerCase(Locale.ROOT);
    }

    private static int dopant(String id) {
        if (contains(id, "ph3", "phosphine", "phosphorus")) return 0;
        if (contains(id, "bcl3", "boron_trichloride", "boron_chloride")) return 1;
        if (contains(id, "ash3", "arsine", "arsenic")) return 2;
        return -1;
    }

    private static int product(String id) {
        if (contains(id, "diesel")) return 0;
        if (contains(id, "ethanol", "ethane", "ethylene")) return 1;
        if (contains(id, "polymer", "polyethylene", "plastic")) return 2;
        if (contains(id, "bitumen", "asphalt", "tar")) return 3;
        if (contains(id, "gas", "methane", "propane", "butane", "lpg")) return 4;
        return -1;
    }

    private static boolean hasCatalyst(MachineMenu menu) {
        for (int i = 0; i < 3; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) {
                var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (key != null && key.getPath().contains("catalyst")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean contains(String value, String... variants) {
        for (String variant : variants) {
            if (value.contains(variant)) {
                return true;
            }
        }
        return false;
    }
}
