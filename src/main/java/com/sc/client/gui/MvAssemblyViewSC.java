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

    private static final int TANK_X = 186;
    private static final int TANK_Y = 27;
    private static final int TANK_W = 15;
    private static final int TANK_H = 66;
    private static final int CLEAR_X = 188;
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
        ItemStack target = findTarget(menu);
        int active = metalIndex(itemId(target));
        int metal = active >= 0 ? METALS[active] : STEEL;

        for (int i = 0; i < 3; i++) {
            badge(g, font, x + i * 34, y + 24, 33, 11,
                    TARGETS[i], METALS[i], active == i);
        }

        int top = y + 37;
        int cx = x + 51;
        card(g, x, top, 102, 43);
        rect(g, x + 3, top + 2, 96, 39, DARK);

        for (int side : new int[]{x + 4, x + 91}) {
            rect(g, side, top + 4, 7, 34, SHADOW);
            rect(g, side + 1, top + 5, 2, 32, STEEL);
            for (int j = 0; j < 5; j++) {
                rect(g, side, top + 6 + j * 7, 7, 2, FRAME);
            }
        }

        rect(g, cx - 31, top + 2, 62, 4, SHADOW);
        rect(g, cx - 27, top + 3, 54, 2, STEEL);
        rect(g, cx - 21, top + 6, 42, 4, metal);
        rect(g, cx - 20, top + 6, 40, 1, mix(metal, LIGHT, 0.6F));
        rect(g, cx - 13, top + 2, 26, 3, 0xFF45596D);

        if (working) {
            for (int i = -29; i <= 29; i++) {
                float a = i / 29.0F;
                int py = top + 11 + Math.round(5 * (1 - a * a)
                        + 1.4F * (float) Math.sin(i * 0.38 + time * 0.6));
                rect(g, cx + i, py - 2, 1, 6, 0x553D118C);
                rect(g, cx + i, py - 1, 1, 3, 0xFF8038CB);
                rect(g, cx + i, py, 1, 1, 0xFFE8B9FF);
            }
            for (int i = 0; i < 24; i++) {
                float t = (time * 0.045F + i * 0.618F) % 1;
                int px = cx + (i * 17 % 41) - 20
                        + Math.round((float) Math.sin(i + time * 0.2) * t * 7);
                int py = top + 16 + Math.round(t * 15);
                rect(g, px, py - 2, 1, 2, 0x665F38AF);
                rect(g, px, py, 1, 1, i % 3 == 0 ? metal : PURPLE);
            }
        } else {
            rect(g, cx - 20, top + 11, 40, 1, 0xFF34274B);
        }

        rect(g, cx - 12, top + 36, 24, 4, SHADOW);
        rect(g, cx - 29, top + 34, 58, 3, STEEL);
        rect(g, cx - 25, top + 32, 50, 2, 0xFF527A9A);
        rect(g, cx - 22, top + 31, 44, 1, working ? metal : LIGHT);
        for (int i = -18; i <= 18; i += 6) {
            rect(g, cx + i, top + 32, 1, 2, FRAME);
        }

        card(g, x, y + 83, 102, 28);
        int max = target.isDamageableItem() ? target.getMaxDamage() : 0;
        int left = Math.clamp(max - target.getDamageValue(), 0, max);
        float remaining = LVMachineViewHelperSC.fraction(left, max);
        int wearColor = remaining > 0.5F ? GREEN
                : remaining > 0.2F ? GOLD : 0xFFFF6659;
        String durability = max > 0 ? left + "/" + max : "-/-";
        text(g, font, "Мишень " + durability,
                cx, y + 87, 96, target.isEmpty() ? DIM : TEXT);
        bar(g, x + 6, y + 100, 90, 10, remaining, wearColor);
    }

    private static void drawPackager(
            GuiGraphics g, Font font, MachineMenu menu, int x, int y,
            float time, float progress, boolean working, boolean powered
    ) {
        int active = packageIndex(menu);
        for (int i = 0; i < 3; i++) {
            int start = i * 124 / 3;
            int end = (i + 1) * 124 / 3;
            badge(g, font, x + start, y + 24, end - start - 1, 12,
                    PACKAGES[i], GOLD, active == i);
        }

        int top = y + 39;
        int cx = x + 62;
        card(g, x, top, 124, 43);
        rect(g, x + 2, top + 2, 120, 27, DARK);
        rect(g, x + 9, top + 3, 106, 3, SHADOW);
        rect(g, x + 9, top + 3, 106, 1, STEEL);
        rect(g, x + 12, top + 6, 4, 21, STEEL);
        rect(g, x + 108, top + 6, 4, 21, STEEL);
        rect(g, x + 5, top + 27, 114, 2, FRAME);

        int stage = Math.min(3, (int) (progress * 4));
        int pins = active == 0 ? 3 : active == 2 ? 10 : 8;
        for (int i = 0; i < pins; i++) {
            int px = cx - 22 + i * 44 / (pins - 1);
            rect(g, px, top + 14, 3, 13, STEEL);
            rect(g, px, top + 14, 1, 13, LIGHT);
        }

        rect(g, cx - 26, top + 16, 54, 9, 0xFF384451);
        rect(g, cx - 25, top + 17, 52, 7, 0xFF151B24);
        rect(g, cx - 23, top + 18, 2, 2, LIGHT);
        rect(g, cx - 8, top + 17, 16, 7, 0xFF596D85);
        rect(g, cx - 6, top + 18, 12, 5, 0xFF293D66);

        if (working || progress > 0) {
            int wires = Math.min(8, Math.round(progress * 12));
            for (int i = 0; i < wires; i++) {
                int sign = i % 2 == 0 ? -1 : 1;
                int px = cx + sign * (10 + i / 2 * 4);
                line(g, cx + sign * 5, top + 20, px, top + 16, GOLD);
            }
            if (stage == 3) {
                int width = Math.round(50 * (progress - 0.75F) * 4);
                rect(g, cx - 24, top + 17, width, 7, 0xFF202633);
                rect(g, cx - 24, top + 17, width, 1, STEEL);
            }
        }

        int arm = cx + Math.round((float) Math.sin(time * 0.16) * 17);
        int drop = working ? Math.round(3 + 3 * (float) Math.sin(time * 0.55)) : 0;
        rect(g, arm - 8, top + 3, 16, 5, STEEL);
        rect(g, arm - 6, top + 4, 12, 3, SHADOW);
        rect(g, arm - 3, top + 8, 6, 3 + drop, LIGHT);
        rect(g, arm - 1, top + 11 + drop, 2, 3, GOLD);
        if (working) {
            line(g, arm, top + 13 + drop, cx, top + 20, GOLD);
            rect(g, arm - 1, top + 13 + drop, 3, 1, 0xFFFFF3BB);
        }

        for (int i = 0; i < 4; i++) {
            int px = x + 2 + i * 30;
            int color = i < stage ? GREEN
                    : i == stage && working ? GOLD : DIM;
            rect(g, px + 2, top + 30, 26, 2, color);
            text(g, font, STAGES[i], px + 15, top + 33, 29, color);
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
        int from = TIER_COLORS[tier - 1];
        int to = TIER_COLORS[tier];

        card(g, x, y + 24, w, 13);
        for (int i = 0; i < 5; i++) {
            int px = x + (2 * i + 1) * w / 10;
            int col = i == tier ? to : i == tier - 1 ? from : DIM;
            text(g, font, TIERS[i], px, y + 26, 14, col);
            if (i < 4) {
                int ax = x + (i + 1) * w / 5;
                int ac = i == tier - 1 ? to : FRAME;
                rect(g, ax - 3, y + 30, 6, 1, ac);
                rect(g, ax + 1, y + 29, 1, 3, ac);
                rect(g, ax, y + 28, 1, 5, ac);
            }
        }

        int top = y + 39;
        card(g, x, top, w, 43);
        rect(g, x + 2, top + 2, w - 4, 39, DARK);
        for (int i = 6; i < w - 3; i += 8) {
            rect(g, x + i, top + 3, 1, 36, 0xFF102634);
        }
        for (int i = 6; i < 40; i += 7) {
            rect(g, x + 3, top + i, w - 6, 1, 0xFF102634);
        }

        rect(g, cx - 38, top + 36, 76, 4, SHADOW);
        rect(g, cx - 35, top + 36, 70, 1, STEEL);
        rect(g, cx - 31, top + 4, 62, 3, STEEL);
        for (int side : new int[]{cx - 33, cx + 28}) {
            rect(g, side, top + 6, 5, 30, SHADOW);
            rect(g, side + 1, top + 7, 2, 28, STEEL);
            for (int i = 0; i < 4; i++) {
                rect(g, side, top + 9 + i * 7, 5, 2, FRAME);
            }
        }

        int scan = Math.round(progress * 40);
        for (int i = 0; i < 40; i++) {
            int tint = i < scan ? to : from;
            int px = cx - 20 + i;
            rect(g, px, top + 10, 1, 25, mix(SHADOW, tint, 0.25F));
            rect(g, px, top + 10, 1, 2, mix(STEEL, tint, 0.55F));
            rect(g, px, top + 32, 1, 3, mix(DARK, tint, 0.22F));
        }

        rect(g, cx - 14, top + 14, 28, 16, SHADOW);
        rect(g, cx - 12, top + 16, 24, 12, BG);
        for (int i = 0; i < 5; i++) {
            int px = cx - 10 + i * 5;
            rect(g, px, top + 17, 2, 10, px < cx - 20 + scan ? to : from);
        }

        for (int dx : new int[]{-18, 16}) {
            rect(g, cx + dx, top + 13, 2, 2, LIGHT);
            rect(g, cx + dx, top + 30, 2, 2, LIGHT);
        }

        int beam = mix(from, to, progress);
        if (working) {
            int px = cx - 20 + scan;
            int pulse = Math.round(2 + 2 * (float) Math.sin(time * 0.5));
            rect(g, px - 3, top + 8, 7, 28, 0x3354DEFF);
            rect(g, px - 1, top + 8, 3, 28, beam);
            rect(g, px, top + 8, 1, 28, LIGHT);
            rect(g, px - 4, top + 5, 9, 3, beam);
            rect(g, px - pulse, top + 35, pulse * 2 + 1, 1, LIGHT);
        }

        int blueprint = powered ? 0xFF428FA8 : FRAME;
        for (int sign : new int[]{-1, 1}) {
            int px = cx + sign * 23;
            line(g, px, top + 16, px + sign * 4, top + 12, blueprint);
            line(g, px + sign * 4, top + 12, cx + sign * 41, top + 12, blueprint);
            rect(g, cx + sign * 41 - 1, top + 11, 3, 3, blueprint);
            line(g, px, top + 26, px + sign * 5, top + 31, blueprint);
            line(g, px + sign * 5, top + 31, cx + sign * 43, top + 31, blueprint);
            rect(g, cx + sign * 43 - 1, top + 30, 3, 3, blueprint);
        }

        card(g, x, y + 85, w, 26);
        text(g, font, "Уровень: " + TIERS[tier], cx, y + 88, w - 6, to);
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
