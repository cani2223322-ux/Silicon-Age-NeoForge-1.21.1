package com.sc.client.gui;

import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Напыление, корпусировка и станции модернизации MV/HV/EV.
 *
 * Для интеграции все пять типов необходимо включить в leftColumn3x3
 * в MachineMenu. В переданной версии меню у них другие координаты слотов.
 *
 * Определение материалов использует идентификаторы предметов.
 * Прочность мишеней читается через стандартный API ItemStack.
 * Исходник ItemToolSC и реестр предметов недоступны для проверки.
 * Компиляция в режиме только чтения не запускалась.
 */
final class MvAssemblyViewSC {

    private static final int TANK_X = 185;
    private static final int TANK_Y = 27;
    private static final int TANK_W = 18;
    private static final int TANK_H = 66;
    private static final int CLEAR_X = 189;
    private static final int CLEAR_Y = 96;

    private static final int BG = 0xFF07131C;
    private static final int DARK = 0xFF030A10;
    private static final int FRAME = 0xFF28586E;
    private static final int DIM = 0xFF496779;
    private static final int TEXT = 0xFFB7DCEB;
    private static final int CYAN = 0xFF54DEFF;
    private static final int GREEN = 0xFF5AE66E;
    private static final int GOLD = 0xFFFFCE58;
    private static final int PURPLE = 0xFFC17AFF;
    private static final int STEEL = 0xFF778A9B;
    private static final int LIGHT = 0xFFD4E3EF;
    private static final int SHADOW = 0xFF293845;

    private static final String[] TARGETS = {"Cu", "Al", "W"};
    private static final int[] METALS = {
            0xFFFF984C, 0xFFE0EAF3, 0xFF91ACCA
    };

    private static final String[] PACKAGES = {
            "Транз. 3", "Память 16", "Контр. 40"
    };
    private static final String[] STAGES = {
            "Чип", "Рамка", "Нить", "Залив"
    };

    private static final String[] TIERS = {"LV", "MV", "HV", "EV", "IV"};
    private static final int[] TIER_COLORS = {
            0xFF78D98F, 0xFF53D7FF, 0xFFFFC45B,
            0xFFC184FF, 0xFFFF7285
    };

    private MvAssemblyViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.SPUTTERER
                || type == MachineType.PACKAGER
                || type == MachineType.UPGRADE_STATION_MV
                || type == MachineType.UPGRADE_STATION_HV
                || type == MachineType.UPGRADE_STATION_EV;
    }

    private static boolean hasTank(MachineType type) {
        return type == MachineType.SPUTTERER
                || type == MachineType.UPGRADE_STATION_EV;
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
        boolean powered = menu.isSyncedPowerOn();
        boolean working = powered && menu.isSyncedWorking();
        float time = working
                ? (System.nanoTime() % 600_000_000_000L) / 50_000_000.0F
                : 0.0F;

        String label = switch (type) {
            case SPUTTERER -> "Напыл.";
            case PACKAGER -> "Корпус";
            default -> "Апгрейд";
        };

        drawProgress(g, font, x, y, label, progress, working, powered);

        if (hasTank(type)) {
            LVMachineViewHelperSC.drawCompactTankWithClear(
                    g, menu, clearArm, 0, x, y,
                    TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y,
                    mouseX - x, mouseY - y
            );
        }

        switch (type) {
            case SPUTTERER ->
                    drawSputterer(g, font, menu, x + 80, y, time, working);
            case PACKAGER ->
                    drawPackager(g, font, menu, x + 80, y, time,
                            progress, working, powered);
            default ->
                    drawUpgrade(g, font, menu, type, x + 80, y, time,
                            progress, working, powered);
        }
    }

    static boolean mouseClicked(
            MachineMenu menu, GuiBigSC.ClearArmState clearArm,
            double mouseX, double mouseY, int button,
            int x, int y, boolean shiftDown
    ) {
        if (button != 0 || !hasTank(menu.getSyncedMachineType())) {
            return false;
        }
        return LVMachineViewHelperSC.handleTankClearClick(
                menu, clearArm, 0, TANK_X, TANK_Y, TANK_W, TANK_H,
                CLEAR_X, CLEAR_Y, mouseX - x, mouseY - y, shiftDown
        );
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
        if (hasTank(type) && LVMachineViewHelperSC.renderTankTooltip(
                g, font, menu, clearArm, 0,
                type == MachineType.SPUTTERER ? "Аргон" : "Жидкий гелий",
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y,
                mx, my, mouseX, mouseY
        )) {
            return true;
        }

        if (GuiBigSC.isOver(12, 49, 60, 36, mx, my)) {
            String value = "Прогресс: " + menu.getSyncedProgressTicks()
                    + " / " + menu.getSyncedTotalTicks() + " тиков";
            g.renderTooltip(font, Component.literal(value), mouseX, mouseY);
            return true;
        }

        if (type == MachineType.SPUTTERER
                && GuiBigSC.isOver(80, 83, 102, 28, mx, my)) {
            ItemStack target = findTarget(menu);
            Component tip = target.isEmpty()
                    ? Component.literal("Установите мишень")
                    : target.getHoverName();
            g.renderTooltip(font, tip, mouseX, mouseY);
            return true;
        }
        return false;
    }

    private static void drawProgress(
            GuiGraphics g, Font font, int x, int y, String label,
            float progress, boolean working, boolean powered
    ) {
        int color = working ? GREEN : powered ? TEXT : DIM;
        LVMachineViewHelperSC.drawDownArrow(
                g, x + 42, y + 49, 19, progress, working, GREEN, DIM
        );
        text(g, font, label + " " + Math.round(progress * 100) + "%",
                x + 42, y + 70, 60, color);
        bar(g, x + 14, y + 81, 56, 10, progress, color);
    }

    private static String itemId(ItemStack stack) {
        return stack.isEmpty() ? ""
                : BuiltInRegistries.ITEM.getKey(stack.getItem())
                        .getPath().toLowerCase(Locale.ROOT);
    }

    private static int metalIndex(String id) {
        if (id.contains("copper") || token(id, "cu")) return 0;
        if (id.contains("aluminium") || id.contains("aluminum")
                || token(id, "al")) return 1;
        if (id.contains("tungsten") || id.contains("wolfram")
                || token(id, "w")) return 2;
        return -1;
    }

    private static boolean token(String id, String token) {
        return ("_" + id + "_").contains("_" + token + "_");
    }

    private static ItemStack findTarget(MachineMenu menu) {
        ItemStack fallback = ItemStack.EMPTY;
        for (int i = 0; i < 3; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            String id = itemId(stack);
            if (id.contains("target") || id.contains("mishen")) {
                return stack;
            }
            if (fallback.isEmpty() && stack.isDamageableItem()
                    && metalIndex(id) >= 0) {
                fallback = stack;
            }
        }
        return fallback;
    }

    private static int packageIndex(MachineMenu menu) {
        for (int i = 0; i < 3; i++) {
            String id = itemId(menu.getSlot(i).getItem());
            if (!id.contains("frame") && !id.contains("mold")
                    && !id.contains("mould") && !id.contains("package")
                    && !id.contains("leadframe")) {
                continue;
            }
            if (id.contains("transistor") || token(id, "3")
                    || id.contains("to92")) return 0;
            if (id.contains("memory") || id.contains("16")
                    || token(id, "ram")) return 1;
            if (id.contains("controller") || id.contains("40")
                    || token(id, "mcu")) return 2;
        }
        return -1;
    }

    private static void drawSputterer(
            GuiGraphics g, Font font, MachineMenu menu,
            int x, int y, float time, boolean working
    ) {
        boolean powerOn = menu.isSyncedPowerOn();
        ItemStack target = findTarget(menu);
        int cx = x + 51;

        Gui25DSceneSC.draw(g, "sputterer", 160, 112,
                x, y + 23, 102, 59, working, powerOn);

        if (working) {
            Gui25DSceneSC.drawPulseAura(g, cx, y + 51, 10, time, PURPLE);
            Gui25DSceneSC.drawSparks(g, cx, y + 51, 17, 7,
                    time, 0xFFB456FF, 8);
            Gui25DSceneSC.drawSparks(g, cx, y + 57, 14, 5,
                    time * 1.3F, 0xFFFFAB42, 4);
        }

        card(g, x, y + 83, 102, 28);
        int max = target.isDamageableItem() ? target.getMaxDamage() : 0;
        int left = Math.clamp(max - target.getDamageValue(), 0, max);
        float remaining = LVMachineViewHelperSC.fraction(left, max);
        int color = remaining > 0.5F ? GREEN
                : remaining > 0.2F ? GOLD : 0xFFFF6659;
        String durability = max > 0 ? left + "/" + max : "-/-";
        text(g, font, "Мишень " + durability,
                cx, y + 87, 96, target.isEmpty() ? DIM : TEXT);
        bar(g, x + 6, y + 100, 90, 10, remaining, color);
    }

    private static void drawPackager(
            GuiGraphics g, Font font, MachineMenu menu, int x, int y,
            float time, float progress, boolean working, boolean powered
    ) {
        int cx = x + 62;
        int sx = x;
        int sy = y + 23;

        // Layer 1: conveyor base, IC package die bed & twin robot arms
        Gui25DSceneSC.draw(g, "packager", 144, 144,
                sx, sy, 124, 60, working, powered);

        // Moving conveyor belt rollers & glowing status dots while running
        if (working) {
            int step = ((int) (time * 1.4F)) % 6;
            for (int rx = sx + 34 + step; rx < sx + 92; rx += 6) {
                g.fill(rx, sy + 49, rx + 2, sy + 50, 0xAA66E6FF);
            }
        }

        // Layer 2: real vertical reciprocating hydraulic press head + chip (moves down onto IC package!)
        float pressCycle = working ? (0.5F - 0.5F * (float) Math.cos(time * 0.42F)) : 0.0F;
        int pressDy = Math.round(pressCycle * 6.0F);
        g.enableScissor(sx, sy, sx + 124, sy + 60);
        try {
            Gui25DSceneSC.draw(g, "packager_press", 144, 144,
                    sx, sy + pressDy, 124, 60, working, powered);
        } finally {
            g.disableScissor();
        }

        // Soldering flash & golden sparks when the press stamps down onto the package
        if (working && pressCycle > 0.65F) {
            int tipX = cx - 2;
            int tipY = sy + 36;
            Gui25DSceneSC.drawPulseAura(g, tipX, tipY, 5, time, GOLD);
            Gui25DSceneSC.drawSparks(g, tipX, tipY, 8, 4,
                    time * 1.8F, 0xFFFFCA52, 7);
        }

        LVMachineViewHelperSC.drawOscilloscope(
                g, font, x, y + 85, 124, 26, time, working, powered,
                menu.getSyncedEffectiveEuPerTick(), null
        );
    }

    private static void drawUpgrade(
            GuiGraphics g, Font font, MachineMenu menu, MachineType type,
            int x, int y, float time, float progress,
            boolean working, boolean powered
    ) {
        int tier = switch (type) {
            case UPGRADE_STATION_HV -> 2;
            case UPGRADE_STATION_EV -> 3;
            default -> 1;
        };
        int w = tier == 3 ? 102 : 124;
        int cx = x + w / 2;

        Gui25DSceneSC.draw(g, "upgrade_station", 192, 112,
                x, y + 23, w, 60, working, powered);

        if (working) {
            int laserX = cx - 13 + Math.round(
                    26 * Math.clamp(progress, 0.0F, 1.0F));
            int laserY = y + 59;
            int color = mix(CYAN, PURPLE,
                    0.5F + 0.5F * (float) Math.sin(time * 0.35F));

            Gui25DSceneSC.drawVerticalBeam(g, laserX, y + 43,
                    laserY, time, color);
            Gui25DSceneSC.drawPulseAura(g, laserX, laserY, 5, time, color);
            Gui25DSceneSC.drawSparks(g, laserX, laserY, 7, 4,
                    time * 1.4F, CYAN, 5);
            Gui25DSceneSC.drawSparks(g, laserX, laserY, 5, 6,
                    time * 1.8F, PURPLE, 4);
        }

        card(g, x, y + 85, w, 26);
        text(g, font, "Уровень: " + TIERS[tier],
                cx, y + 88, w - 6, TIER_COLORS[tier]);
        long eu = working ? menu.getSyncedEffectiveEuPerTick() : 0L;
        text(g, font, (eu > 0 ? "-" : "") + eu + " EU/t",
                cx, y + 99, w - 6, working ? GREEN : DIM);
    }

    private static void badge(
            GuiGraphics g, Font font, int x, int y, int w, int h,
            String label, int color, boolean active
    ) {
        rect(g, x, y, w, h, active ? color : FRAME);
        rect(g, x + 1, y + 1, w - 2, h - 2,
                active ? mix(BG, color, 0.21F) : BG);
        text(g, font, label, x + w / 2, y + (h - 8) / 2,
                w - 3, active ? color : DIM);
    }

    private static void bar(
            GuiGraphics g, int x, int y, int w, int count,
            float value, int color
    ) {
        int lit = (int) Math.ceil(Math.clamp(value, 0.0F, 1.0F) * count);
        for (int i = 0; i < count; i++) {
            int a = i * w / count;
            int b = (i + 1) * w / count;
            rect(g, x + a, y, b - a - 1, 4, i < lit ? color : SHADOW);
        }
    }

    private static int mix(int a, int b, float t) {
        t = Math.clamp(t, 0.0F, 1.0F);
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static void line(
            GuiGraphics g, int x1, int y1, int x2, int y2, int color
    ) {
        int n = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        for (int i = 0; i <= n; i++) {
            float t = n == 0 ? 0 : (float) i / n;
            rect(g, x1 + Math.round((x2 - x1) * t),
                    y1 + Math.round((y2 - y1) * t), 1, 1, color);
        }
    }

    private static void card(GuiGraphics g, int x, int y, int w, int h) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
    }

    private static void rect(GuiGraphics g, int x, int y, int w, int h, int color) {
        if (w > 0 && h > 0) {
            g.fill(x, y, x + w, y + h, color);
        }
    }

    private static void text(
            GuiGraphics g, Font font, String value, int cx, int y, int w, int color
    ) {
        TextFitSC.drawCentered(g, font, value, cx, y, w, color);
    }
}
