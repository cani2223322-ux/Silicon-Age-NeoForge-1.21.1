package com.sc.client.gui;

import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.capability.SCCapabilities;
import com.sc.energy.GeneratorType;
import com.sc.energy.IEnergyItemSC;
import com.sc.init.SCContent1;
import com.sc.material.SimpleComponentId;
import com.sc.menu.GeneratorMenu;
import com.sc.menu.SCMenuLayout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * GUI Вариант 2 для #7 Токамак (QV, 16 384 EU/t, кольцо 3x1x3):
 * Диспетчерский центр с 2.5D-разрезом и LCD-карточками телеметрии.
 * Батчинг через g.drawManaged, 100% русский интерфейс, shader-safe.
 */
public final class TokamakViewSC {

    private static final int CARD_BG = 0xFF07131C;
    private static final int CARD_BORDER = 0xFF28586E;
    private static final int GRID_COL = 0xFF123044;
    private static final int TEXT_COL = 0xFFE0F3FF;
    private static final int DIM_COL = 0xFF7A99AC;
    private static final int GREEN = 0xFF5AE66E;
    private static final int CYAN = 0xFF64DEFF;
    private static final int GOLD = 0xFFFFC45B;
    private static final int ORANGE = 0xFFFF873D;
    private static final int RED = 0xFFFF5A5A;
    private static final int VIOLET = 0xFFD474FF;
    private static final int STEEL = 0xFF3A4D5E;

    private static final String[] STAGES = {
            "Кольцо", "Заряд", "Бланкет", "Розжиг", "Разгон", "Работа"
    };

    // Layout rects inside 248x232 window (holo screen is x=10..208, y=22..116)
    private static final int STAGE_X = 14, STAGE_Y = 24, STAGE_W = 191, STAGE_H = 11;
    private static final int VIEW_X = 14, VIEW_Y = 38, VIEW_W = 101, VIEW_H = 53;
    private static final int CARD_X = 119, CARD_W = 86;
    private static final int CARD1_Y = 38, CARD1_H = 21;
    private static final int CARD2_Y = 61, CARD2_H = 16;
    private static final int CARD3_Y = 79, CARD3_H = 12;
    private static final int FUEL_SLOT_X = 15, FUEL_SLOT_Y = 95;
    private static final int BLANKET_SLOT_X = 113, BLANKET_SLOT_Y = 95;

    private static final int SCOPE_HISTORY = 40;
    private static final long[] SCOPE = new long[SCOPE_HISTORY];
    private static int scopeHead;
    private static long lastScopeMs;
    private static net.minecraft.core.BlockPos lastScopePos;

    private static ItemStack ghostDeuterium = ItemStack.EMPTY;
    private static ItemStack ghostBlanket = ItemStack.EMPTY;

    private TokamakViewSC() {
    }

    public static void resetScope() {
        java.util.Arrays.fill(SCOPE, 0L);
        scopeHead = 0;
        lastScopeMs = 0L;
        lastScopePos = null;
    }

    static boolean handles(GeneratorType type) {
        return type == GeneratorType.TOKAMAK;
    }

    private static ItemStack deuteriumIcon() {
        if (ghostDeuterium.isEmpty()) {
            ghostDeuterium = new ItemStack(SCContent1.component(SimpleComponentId.DEUTERIUM_CELL).get());
        }
        return ghostDeuterium;
    }

    private static ItemStack blanketIcon() {
        if (ghostBlanket.isEmpty()) {
            ghostBlanket = new ItemStack(SCContent1.component(SimpleComponentId.LI_BLANKET_MODULE).get());
        }
        return ghostBlanket;
    }

    private static void sampleScope(long output) {
        long now = Util.getMillis();
        if (now - lastScopeMs >= 90L) {
            lastScopeMs = now;
            SCOPE[scopeHead] = Math.max(0L, output);
            scopeHead = (scopeHead + 1) % SCOPE_HISTORY;
        }
    }

    static void renderBg(
            GuiGraphics g, Font font, GeneratorMenu menu,
            GuiPowerSC powerWidget, Component title,
            int x, int y, int mouseX, int mouseY
    ) {
        if (!handles(menu.getSyncedGeneratorType())) {
            return;
        }
        net.minecraft.core.BlockPos curPos = menu.getMenuBlockPos();
        if (!java.util.Objects.equals(lastScopePos, curPos)) {
            resetScope();
            lastScopePos = curPos;
        }

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedOutputTier());

        int sx = x + SCMenuLayout.SCREEN_X;
        int sy = y + SCMenuLayout.SCREEN_Y;
        int sw = SCMenuLayout.SCREEN_W;
        int sh = SCMenuLayout.SCREEN_H;
        GuiHoloSC.screen(g, sx, sy, sw, sh);
        GuiHoloSC.glint(g, sx + 2, sy + 2, sw - 4, sh - 4);

        boolean powerOn = menu.isSyncedPowerOn();
        boolean formed = menu.isSyncedStructureValid();
        boolean ignited = menu.isSyncedIgnited();
        long output = menu.getSyncedLastOutputEu();
        long rated = Math.max(1L, menu.getSyncedRatedOutputEu());
        boolean running = powerOn && formed && ignited && output > 0L;
        int mask = menu.getSyncedTokamakMask();
        int coilCount = Integer.bitCount(mask);
        long ignEu = menu.getSyncedIgnitionEu();
        long ignNeed = GeneratorType.TOKAMAK.ignitionThreshold();
        float ignFrac = ignited ? 1.0F : clamp01((float) ignEu / Math.max(1L, ignNeed));
        int heat = menu.getSyncedHeat();
        int normHeat = menu.getSyncedRunningHeat();
        int ramp = menu.getSyncedRamp();
        boolean cooling = menu.isSyncedCoolingDown();
        boolean shielded = menu.isSyncedRadShielded();
        int cellBurn = menu.getSyncedCellBurnRemaining();
        int modLife = menu.getSyncedModuleLifeRemaining();
        boolean hasFuel = menu.getSlot(0).hasItem() || cellBurn > 0;
        boolean hasBlanket = menu.getSlot(1).hasItem() || modLife > 0;
        float t = (Util.getMillis() % 3_600_000L) / 50.0F;

        sampleScope(running ? output : 0L);

        int stageIdx = computeStage(formed, ignFrac, hasBlanket, ignited, ramp, running);

        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 0.0F);

            // Batched background frames, stage bar, cards, heat bar, scope & slot bars
            g.drawManaged(() -> {
                drawStagesBg(g, stageIdx);
                drawCard(g, VIEW_X, VIEW_Y, VIEW_W, VIEW_H);
                drawCard(g, CARD_X, CARD1_Y, CARD_W, CARD1_H);
                drawCard(g, CARD_X, CARD2_Y, CARD_W, CARD2_H);
                drawCard(g, CARD_X, CARD3_Y, CARD_W, CARD3_H);

                // Bottom horizontal fuel & blanket bars
                drawCard(g, 13, 93, 95, 20);
                drawCard(g, 111, 93, 94, 20);
                GuiHoloSC.slot(g, FUEL_SLOT_X, FUEL_SLOT_Y, menu.getSlot(0).hasItem());
                GuiHoloSC.slot(g, BLANKET_SLOT_X, BLANKET_SLOT_Y, menu.getSlot(1).hasItem());

                float cellFrac = cellBurn > 0
                        ? clamp01((float) cellBurn / BlockEntityGeneratorSC.CELL_BURN_TICKS)
                        : (menu.getSlot(0).hasItem() ? 1.0F : 0.0F);
                float blankFrac = modLife > 0
                        ? clamp01((float) modLife / BlockEntityGeneratorSC.MODULE_LIFE_TICKS)
                        : (menu.getSlot(1).hasItem() ? 1.0F : 0.0F);

                drawBar(g, 35, 105, 69, 5, cellFrac, CYAN);
                drawBar(g, 133, 105, 68, 5, blankFrac, GOLD);

                // Card 1: output sparkline or ignition bar
                if (ignited) {
                    drawMiniScope(g, CARD_X + 3, CARD1_Y + 10, CARD_W - 6, 9, rated, running);
                } else {
                    drawBar(g, CARD_X + 3, CARD1_Y + 12, CARD_W - 6, 6, ignFrac, CYAN);
                }

                // Card 2: segmented plasma heat bar with green norm mark & red limit
                drawHeatBar(g, CARD_X + 3, CARD2_Y + 9, CARD_W - 6, 5, heat, normHeat);

                // If ring incomplete: draw 3x3 ring schematic inside VIEW
                if (!formed) {
                    drawRingMapBg(g, VIEW_X + 26, VIEW_Y + 4, 15, mask);
                }
            });

            // 2.5D scene sprite (outside drawManaged so sprite blit is never covered by batched fills)
            if (formed) {
                Gui25DSceneSC.draw(g, "tokamak", 192, 144,
                        VIEW_X + 3, VIEW_Y + 2, VIEW_W - 6, VIEW_H - 4,
                        running, powerOn);
                if (running) {
                    int cx = VIEW_X + VIEW_W / 2;
                    int cy = VIEW_Y + VIEW_H / 2 + 1;
                    Gui25DSceneSC.drawPulseAura(g, cx, cy, 13, t, VIOLET);
                    Gui25DSceneSC.drawSparks(g, cx, cy, 24, 10, t, VIOLET, 8);
                    Gui25DSceneSC.drawSparks(g, cx, cy, 18, 7, -t * 1.2F, CYAN, 5);
                } else if (powerOn && !ignited && ignEu > 0L) {
                    int cx = VIEW_X + VIEW_W / 2;
                    int cy = VIEW_Y + VIEW_H / 2 + 1;
                    Gui25DSceneSC.drawSparks(g, cx, cy, 20, 8, t * 0.7F, CYAN, 5);
                }
            }

            // Stage labels
            int stepW = STAGE_W / STAGES.length;
            for (int i = 0; i < STAGES.length; i++) {
                int bx = STAGE_X + i * stepW;
                int col = i == stageIdx ? TEXT_COL : i < stageIdx ? GREEN : DIM_COL;
                drawSmallCentered(g, font, STAGES[i], bx + stepW / 2, STAGE_Y + 2, stepW - 3, 0.62F, col);
            }

            // Ring badge inside viewport corner
            String ringBadge = coilCount + "/8";
            int badgeCol = formed ? GREEN : RED;
            drawSmallLeft(g, font, ringBadge, VIEW_X + 4, VIEW_Y + 3, 24, 0.72F, badgeCol);
            if (!formed) {
                drawSmallCentered(g, font, "Кольцо " + coilCount + "/8",
                        VIEW_X + VIEW_W / 2, VIEW_Y + VIEW_H - 9, VIEW_W - 8, 0.72F, RED);
            } else if (cooling) {
                drawSmallRight(g, font, "ОХЛАЖД.", VIEW_X + VIEW_W - 4, VIEW_Y + 3, 44, 0.64F, ORANGE);
            } else if (running) {
                drawSmallRight(g, font, "150 млн K", VIEW_X + VIEW_W - 4, VIEW_Y + 3, 48, 0.64F, VIOLET);
            }

            // Card 1 text: Output EU/t or Ignition charge
            if (ignited) {
                String outTxt = running ? ("+" + spaces(output) + " EU/t")
                        : (powerOn ? "Ожидание" : "Выключен");
                drawSmallLeft(g, font, outTxt, CARD_X + 3, CARD1_Y + 2, CARD_W - 6, 0.72F,
                        running ? GREEN : DIM_COL);
            } else {
                String chgTxt = "Розжиг " + Math.round(ignFrac * 100.0F) + "%";
                drawSmallLeft(g, font, chgTxt, CARD_X + 3, CARD1_Y + 2, CARD_W - 6, 0.72F,
                        ignFrac >= 1.0F ? GREEN : CYAN);
            }

            // Card 2 text: Heat & Ramp
            String heatTxt = "T: " + heat + "/1000";
            int heatCol = heat >= 880 ? RED : heat > normHeat + 40 ? ORANGE : TEXT_COL;
            drawSmallLeft(g, font, heatTxt, CARD_X + 3, CARD2_Y + 2, 48, 0.68F, heatCol);
            String rampTxt = cooling ? "Остыв." : ("P:" + (ramp / 10) + "%");
            drawSmallRight(g, font, rampTxt, CARD_X + CARD_W - 3, CARD2_Y + 2, 34, 0.66F,
                    cooling ? ORANGE : (ramp >= 1000 ? GREEN : CYAN));

            // Card 3 text: Radiation status
            String radTxt;
            int radCol;
            if (shielded) {
                radTxt = "Рад: 0 (Экран)";
                radCol = GREEN;
            } else if (running) {
                radTxt = "Рад: 6 рад/с!";
                radCol = ORANGE;
            } else {
                radTxt = "Рад: 0 рад/с";
                radCol = DIM_COL;
            }
            drawSmallCentered(g, font, radTxt, CARD_X + CARD_W / 2, CARD3_Y + 3, CARD_W - 6, 0.68F, radCol);

            // Bottom fuel & blanket labels
            drawSmallLeft(g, font, "Дейтерий", 35, 96, 68, 0.72F, hasFuel ? CYAN : DIM_COL);
            drawSmallLeft(g, font, "Бланкет", 133, 96, 68, 0.72F, hasBlanket ? GOLD : DIM_COL);

            // Holographic ghost icons in empty slots (Standard 7.13)
            if (!menu.getSlot(0).hasItem()) {
                drawGhostIcon(g, deuteriumIcon(), FUEL_SLOT_X, FUEL_SLOT_Y);
            }
            if (!menu.getSlot(1).hasItem()) {
                drawGhostIcon(g, blanketIcon(), BLANKET_SLOT_X, BLANKET_SLOT_Y);
            }
        } finally {
            g.pose().popPose();
        }

        // Standard battery slot below right EU gauge
        ItemStack battery = menu.getSlot(2).getItem();
        long charge = 0L;
        long cap = 0L;
        if (!battery.isEmpty()) {
            IEnergyItemSC item = battery.getCapability(SCCapabilities.EU_ITEM);
            if (item != null) {
                charge = item.getEnergy(battery);
                cap = item.getMaxEnergy(battery);
            }
        }
        boolean charging = powerOn && menu.getSyncedEnergy() > 0L && cap > 0L && charge < cap;
        GuiBatterySlotSC.draw(g, x, y, battery, charge, cap, true, charging);

        // Standard right EU gauge + power buttons + overvoltage warning
        GuiEnergyGaugeSC.draw(g,
                x + SCMenuLayout.GAUGE_X, y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H,
                clamp01((float) menu.getSyncedEnergy() / Math.max(1L, menu.getSyncedMaxEnergy())));
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    static boolean renderTooltip(
            GuiGraphics g, Font font, GeneratorMenu menu,
            GuiPowerSC powerWidget, @Nullable Slot hoveredSlot,
            int x, int y, int mouseX, int mouseY
    ) {
        if (!handles(menu.getSyncedGeneratorType())) {
            return false;
        }
        if (hoveredSlot != null && hoveredSlot.hasItem()) {
            return false;
        }

        double mx = mouseX - x;
        double my = mouseY - y;
        List<Component> powerTip = powerWidget.tooltip(mx, my);
        if (!powerTip.isEmpty()) {
            g.renderComponentTooltip(font, powerTip, mouseX, mouseY);
            return true;
        }

        List<Component> lines = new ArrayList<>();
        if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, mx, my)) {
            lines.add(Component.literal("Буфер энергии").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(spaces(menu.getSyncedEnergy()) + " / "
                    + spaces(menu.getSyncedMaxEnergy()) + " EU"));
            lines.add(Component.literal("Выход: " + menu.getSyncedOutputTier().name()
                    + " (до " + spaces(menu.getSyncedRatedOutputEu()) + " EU/t)")
                    .withStyle(ChatFormatting.GRAY));
        } else if (GuiBigSC.isOver(SCMenuLayout.BATTERY_X - 1, SCMenuLayout.BATTERY_Y - 1, 18, 18, mx, my)) {
            lines.add(Component.literal("Зарядка аккумулятора").withStyle(ChatFormatting.AQUA));
        } else if (GuiBigSC.isOver(FUEL_SLOT_X - 1, FUEL_SLOT_Y - 1, 18, 18, mx, my)) {
            lines.add(Component.literal("Капсула дейтерия").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal("1 капсула = 5 минут работы (пустое ведро возвращается)")
                    .withStyle(ChatFormatting.GRAY));
        } else if (GuiBigSC.isOver(BLANKET_SLOT_X - 1, BLANKET_SLOT_Y - 1, 18, 18, mx, my)) {
            lines.add(Component.literal("Литиевый бланкет-модуль").withStyle(ChatFormatting.GOLD));
            lines.add(Component.literal("Необходим для розжига и воспроизводства трития")
                    .withStyle(ChatFormatting.GRAY));
        } else if (GuiBigSC.isOver(VIEW_X, VIEW_Y, VIEW_W, VIEW_H, mx, my)) {
            int cnt = Integer.bitCount(menu.getSyncedTokamakMask());
            lines.add(Component.literal("Магнитное кольцо 3x1x3").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal("Катушек Токамака: " + cnt + " / 8")
                    .withStyle(cnt == 8 ? ChatFormatting.GREEN : ChatFormatting.RED));
            lines.add(Component.literal(cnt == 8
                    ? "Структура собрана — клик по любой катушке открывает пульт"
                    : "Поставьте 8 катушек Токамака кольцом вокруг центра")
                    .withStyle(ChatFormatting.GRAY));
        } else if (GuiBigSC.isOver(CARD_X, CARD1_Y, CARD_W, CARD1_H, mx, my)) {
            if (menu.isSyncedIgnited()) {
                lines.add(Component.literal("Выработка энергии").withStyle(ChatFormatting.GREEN));
                lines.add(Component.literal("Сейчас: +" + spaces(menu.getSyncedLastOutputEu()) + " EU/t"));
                lines.add(Component.literal("Номинал: " + spaces(menu.getSyncedRatedOutputEu()) + " EU/t")
                        .withStyle(ChatFormatting.GRAY));
            } else {
                long need = GeneratorType.TOKAMAK.ignitionThreshold();
                lines.add(Component.literal("Заряд розжига плазмы").withStyle(ChatFormatting.AQUA));
                lines.add(Component.literal(spaces(menu.getSyncedIgnitionEu()) + " / " + spaces(need) + " EU"));
                lines.add(Component.literal("Подайте питание для первичного розжига")
                        .withStyle(ChatFormatting.GRAY));
            }
        } else if (GuiBigSC.isOver(CARD_X, CARD2_Y, CARD_W, CARD2_H, mx, my)) {
            lines.add(Component.literal("Температура и разгон плазмы").withStyle(ChatFormatting.GOLD));
            lines.add(Component.literal("Нагрев: " + menu.getSyncedHeat() + " / 1000 (норма "
                    + menu.getSyncedRunningHeat() + ")"));
            lines.add(Component.literal("Разгон: " + (menu.getSyncedRamp() / 10) + "%")
                    .withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal("При полном буфере плазма перегревается и мягко гаснет при 1000")
                    .withStyle(ChatFormatting.GRAY));
        } else if (GuiBigSC.isOver(CARD_X, CARD3_Y, CARD_W, CARD3_H, mx, my)) {
            lines.add(Component.literal("Радиационный фон").withStyle(ChatFormatting.YELLOW));
            if (menu.isSyncedRadShielded()) {
                lines.add(Component.literal("Свинцовый экран активен: 0 рад/с (+100 к нагреву)")
                        .withStyle(ChatFormatting.GREEN));
            } else {
                lines.add(Component.literal("При работе: 6 рад/с в радиусе 12 блоков")
                        .withStyle(ChatFormatting.RED));
                lines.add(Component.literal("Установите модуль Свинцовый экран для полной защиты")
                        .withStyle(ChatFormatting.GRAY));
            }
        }

        if (!lines.isEmpty()) {
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return true;
        }
        return false;
    }

    private static int computeStage(boolean formed, float ignFrac, boolean hasBlanket,
                                    boolean ignited, int ramp, boolean running) {
        if (!formed) return 0;
        if (!ignited) {
            if (ignFrac < 1.0F) return 1;
            return hasBlanket ? 3 : 2;
        }
        if (running && ramp >= 1000) return 5;
        return 4;
    }

    private static void drawStagesBg(GuiGraphics g, int active) {
        int stepW = STAGE_W / STAGES.length;
        for (int i = 0; i < STAGES.length; i++) {
            int bx = STAGE_X + i * stepW;
            int w = stepW - 2;
            int border = i == active ? CYAN : i < active ? 0xFF287846 : CARD_BORDER;
            int fill = i == active ? 0xFF10384C : i < active ? 0xFF0C2418 : CARD_BG;
            g.fill(bx, STAGE_Y, bx + w, STAGE_Y + STAGE_H, border);
            g.fill(bx + 1, STAGE_Y + 1, bx + w - 1, STAGE_Y + STAGE_H - 1, fill);
        }
    }

    private static void drawCard(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, CARD_BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, CARD_BG);
    }

    private static void drawBar(GuiGraphics g, int x, int y, int w, int h, float frac, int color) {
        g.fill(x, y, x + w, y + h, 0xFF04090E);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF10202C);
        int inner = Math.round((w - 2) * clamp01(frac));
        if (inner > 0) {
            g.fill(x + 1, y + 1, x + 1 + inner, y + h - 1, color);
        }
    }

    private static void drawHeatBar(GuiGraphics g, int x, int y, int w, int h, int heat, int normHeat) {
        g.fill(x, y, x + w, y + h, 0xFF04090E);
        int segs = 16;
        int innerW = w - 2;
        float frac = clamp01(heat / 1000.0F);
        for (int i = 0; i < segs; i++) {
            int sx0 = x + 1 + (i * innerW) / segs;
            int sx1 = x + 1 + ((i + 1) * innerW) / segs - 1;
            if (sx1 <= sx0) sx1 = sx0 + 1;
            float k = (i + 0.5F) / segs;
            int col;
            if (k <= frac) {
                col = k > 0.85F ? RED : k > 0.65F ? ORANGE : VIOLET;
            } else {
                col = 0xFF152532;
            }
            g.fill(sx0, y + 1, sx1, y + h - 1, col);
        }
        int normX = x + 1 + Math.round(innerW * clamp01(normHeat / 1000.0F));
        g.fill(normX, y, normX + 1, y + h, GREEN);
        g.fill(x + w - 2, y, x + w - 1, y + h, RED);
    }

    private static void drawMiniScope(GuiGraphics g, int x, int y, int w, int h, long maxVal, boolean active) {
        g.fill(x, y, x + w, y + h, 0xFF050D14);
        g.fill(x, y + h / 2, x + w, y + h / 2 + 1, GRID_COL);
        for (int i = 0; i < SCOPE_HISTORY; i++) {
            int idx = (scopeHead + i) % SCOPE_HISTORY;
            long val = SCOPE[idx];
            float f = active ? clamp01((float) val / Math.max(1L, maxVal)) : 0.0F;
            int px = x + (i * (w - 1)) / Math.max(1, SCOPE_HISTORY - 1);
            int py = y + h - 1 - Math.round(f * (h - 2));
            g.fill(px, py, px + 2, py + 1, active && val > 0L ? GREEN : STEEL);
        }
    }

    private static void drawRingMapBg(GuiGraphics g, int x, int y, int cell, int mask) {
        int bit = 0;
        for (int rz = 0; rz < 3; rz++) {
            for (int rx = 0; rx < 3; rx++) {
                int cx = x + rx * cell;
                int cy = y + rz * cell;
                if (rx == 1 && rz == 1) {
                    g.fill(cx + 1, cy + 1, cx + cell - 1, cy + cell - 1, CYAN);
                    g.fill(cx + 2, cy + 2, cx + cell - 2, cy + cell - 2, 0xFF123A4E);
                } else {
                    boolean present = (mask & (1 << bit)) != 0;
                    int border = present ? GREEN : RED;
                    int fill = present ? 0xFF123B22 : 0xFF3A1216;
                    g.fill(cx + 1, cy + 1, cx + cell - 1, cy + cell - 1, border);
                    g.fill(cx + 2, cy + 2, cx + cell - 2, cy + cell - 2, fill);
                    bit++;
                }
            }
        }
    }

    private static void drawGhostIcon(GuiGraphics g, ItemStack stack, int sx, int sy) {
        g.renderItem(stack, sx, sy);
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 200.0F);
        g.fill(sx, sy, sx + 16, sy + 16, 0x9908141E);
        g.pose().popPose();
    }

    private static void drawSmallLeft(GuiGraphics g, Font f, String s, int x, int y, int maxW, float scale, int col) {
        int w = f.width(s);
        float sc = w > 0 ? Math.min(scale, (float) maxW / w) : scale;
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(sc, sc, 1.0F);
        g.drawString(f, s, 0, 0, col, false);
        g.pose().popPose();
    }

    private static void drawSmallRight(GuiGraphics g, Font f, String s, int rightX, int y, int maxW, float scale, int col) {
        int w = f.width(s);
        float sc = w > 0 ? Math.min(scale, (float) maxW / w) : scale;
        int drawnW = Math.round(w * sc);
        g.pose().pushPose();
        g.pose().translate(rightX - drawnW, y, 0.0F);
        g.pose().scale(sc, sc, 1.0F);
        g.drawString(f, s, 0, 0, col, false);
        g.pose().popPose();
    }

    private static void drawSmallCentered(GuiGraphics g, Font f, String s, int cx, int y, int maxW, float scale, int col) {
        int w = f.width(s);
        float sc = w > 0 ? Math.min(scale, (float) maxW / w) : scale;
        int drawnW = Math.round(w * sc);
        g.pose().pushPose();
        g.pose().translate(cx - drawnW / 2.0F, y, 0.0F);
        g.pose().scale(sc, sc, 1.0F);
        g.drawString(f, s, 0, 0, col, false);
        g.pose().popPose();
    }

    private static float clamp01(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }

    private static String spaces(long value) {
        String s = Long.toString(Math.max(0L, value));
        StringBuilder out = new StringBuilder(s.length() + s.length() / 3);
        int len = s.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) out.append(' ');
            out.append(s.charAt(i));
        }
        return out.toString();
    }
}
