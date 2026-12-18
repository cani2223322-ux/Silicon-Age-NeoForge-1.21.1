package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.menu.FactoryMenu;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.SimpleFluidContent;

/**
 * Improved Ore Processing Plant (ORES_ADV, HV) Variant 3 GUI:
 * - Split HV Console on "Линии" tab: 5 line cards on left (Руды, Магний, Алюминий, Сталь, Титан)
 *   with toggle, status, rate, order -/+; live 2.5D preview of selected line + "Открыть схему 2.5D >" on right.
 * - Full 2.5D scheme view for each of the 5 lines (Line 0 routes straight to standard factory 2.5D cutaway;
 *   Lines 1..3 show 2.5D inline machine chains; Line 4 shows the 3-branch Kroll Titanium scheme).
 * - Clickable 2.5D machine close-up zoom for all 8 machine kinds.
 * Pure GuiGraphics, batched 2.5D sprite rendering, zero lag, 100% Russian.
 */
final class AdvFactoryLinesViewSC {

    private static final int ACCENT_CYAN = 0xFF72BED4;
    private static final int SOFT_GREEN = 0xFF72C98A;
    private static final int SOFT_AMBER = 0xFFDAB66E;
    private static final int SOFT_RED = 0xFFD96C75;
    private static final int TEXT_MAIN = 0xFFDCE8F0;
    private static final int TEXT_DIM = 0xFF7E94A4;
    private static final int PANEL_DARK = 0xFF0A141D;
    private static final int CARD_BG = 0xFF0E1B26;
    private static final int CARD_SEL = 0xFF132634;
    private static final int CARD_BORDER = 0xFF2B4150;
    private static final int BTN_BG = 0xFF15222C;
    private static final int BTN_HOVER = 0xFF1E3240;
    private static final int BTN_BORDER = 0xFF3E5261;

    private static final String[] LINE_NAMES = {"Руды", "Магний", "Алюминий", "Сталь", "Титан"};
    private static final String[] LINE_ABOUT = {
            "Обычные руды -> слитки (+20%): дробилка, промывка, центрифуга, печь.",
            "Магнезит -> дробилка, обжиг, электролиз -> слитки магния (и для титана).",
            "Боксит -> дробилка, центрифуга, электролиз -> слитки алюминия.",
            "Железо + уголь -> дробилка угля + доменная печь -> слитки стали.",
            "Ильменит + магний + галит + уголь + вода -> процесс Кролля -> титан."
    };

    private static final String[] KIND_SHORT = {
            "Дробилка", "Промывщик", "Центрифуга", "Печь",
            "Обжиг", "Электролиз", "Химреактор", "Доменная"
    };
    private static final String[] KIND_FULL = {
            "Дробилка руды", "Промывщик руды", "Центрифуга", "Электропечь",
            "Печь обжига", "Хлорщелочной электролизёр", "Химический реактор", "Доменная печь"
    };
    private static final String[] KIND_GENITIVE = {
            "дробилки", "промывщика", "центрифуги", "печи",
            "печи обжига", "электролизёра", "химреактора", "доменной печи"
    };
    private static final String[] KIND_SCENE = {
            "crusher", "ore_washer_chamber", "centrifuge", "electric_furnace",
            "kiln", "chlor_alkali", "chem_reactor", "blast_furnace"
    };
    private static final int[] KIND_W = {192, 192, 160, 160, 160, 160, 160, 160};
    private static final int[] KIND_H = {128, 128, 96, 128, 128, 128, 112, 128};

    private static final int[][] LINE_KINDS = {
            {0, 1, 2, 3},          // Обычные руды
            {0, 4, 5},             // Магний
            {0, 2, 5},             // Алюминий
            {0, 7},                // Сталь
            {0, 2, 6, 7, 4, 5}     // Титан (Кролль)
    };

    private record Hit(int x, int y, int w, int h, Runnable onClick, boolean enabled) {
        boolean inside(int rx, int ry) {
            return enabled && rx >= x && rx < x + w && ry >= y && ry < y + h;
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    private final ItemStack[] lineIngots = new ItemStack[5];
    private final ItemStack[] lineOres = new ItemStack[5];
    private ItemStack haliteStack = ItemStack.EMPTY;
    private ItemStack disposalStack = ItemStack.EMPTY;
    private boolean iconsResolved;

    private int selectedLine = 0; // Highlighted line in Variant 3 split list (0..4)
    private int openLine = -1;    // -1 = Variant 3 list; 0..4 = full 2.5D scheme of that line
    private int zoomKind = -1;    // -1 = scheme view; 0..7 = close-up zoom of a machine kind

    boolean isInStandardOreScheme() {
        return openLine == BlockEntityFactoryControllerSC.LINE_ORES && zoomKind < 0;
    }

    void resetToLines() {
        openLine = -1;
        zoomKind = -1;
    }

    private void ensureIcons() {
        if (iconsResolved) return;
        lineOres[0] = itemOrFallback("siliconage:chalcopyrite_ore", Items.COPPER_ORE);
        lineOres[1] = itemOrFallback("siliconage:magnesite_ore", Items.IRON_ORE);
        lineOres[2] = itemOrFallback("siliconage:bauxite_ore", Items.RAW_COPPER);
        lineOres[3] = new ItemStack(Items.COAL);
        lineOres[4] = itemOrFallback("siliconage:ilmenite_ore", Items.DEEPSLATE_IRON_ORE);

        lineIngots[0] = new ItemStack(Items.COPPER_INGOT);
        lineIngots[1] = itemOrFallback("siliconage:ingot_magnesium", Items.IRON_INGOT);
        lineIngots[2] = itemOrFallback("siliconage:ingot_aluminium", Items.IRON_INGOT);
        lineIngots[3] = itemOrFallback("siliconage:ingot_steel", Items.NETHERITE_INGOT);
        lineIngots[4] = itemOrFallback("siliconage:ingot_titanium", Items.DIAMOND);

        haliteStack = itemOrFallback("siliconage:halite_ore", Items.QUARTZ);
        disposalStack = itemOrFallback("siliconage:disposal_tank", Items.CAULDRON);
        iconsResolved = true;
    }

    private static ItemStack itemOrFallback(String id, Item fallback) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
            return new ItemStack(BuiltInRegistries.ITEM.get(rl));
        }
        return new ItemStack(fallback);
    }

    interface HoverSink {
        void set(List<Component> lines);
    }

    void render(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                boolean shiftDown, HoverSink hover) {
        ensureIcons();
        hits.clear();

        if (zoomKind >= 0 && zoomKind < BlockEntityFactoryControllerSC.ADV_KINDS) {
            renderKindZoom(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, hover);
            return;
        }
        if (openLine > 0 && openLine < BlockEntityFactoryControllerSC.ADV_LINES) {
            renderLineScheme(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, shiftDown, hover);
            return;
        }
        renderSplitDispatcher(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, shiftDown, hover);
    }

    boolean mouseClicked(int rx, int ry) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.inside(rx, ry)) {
                h.onClick().run();
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ Variant 3 Split Console

    private void renderSplitDispatcher(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                       int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                       boolean shiftDown, HoverSink hover) {
        int leftX = sx + 4;
        int leftY = sy + 4;
        int leftW = 144;
        int panelH = sh - 26;

        int rightX = leftX + leftW + 4;
        int rightY = leftY;
        int rightW = sw - leftW - 12;

        // Left panel container: Список линий
        g.fill(leftX, leftY, leftX + leftW, leftY + panelH, CARD_BORDER);
        g.fill(leftX + 1, leftY + 1, leftX + leftW - 1, leftY + panelH - 1, PANEL_DARK);
        g.fill(leftX + 1, leftY + 1, leftX + leftW - 1, leftY + 13, 0xFF152532);
        TextFitSC.draw(g, font, "Список линий", leftX + 5, leftY + 3, leftW - 10, ACCENT_CYAN);

        int cardY0 = leftY + 15;
        int cardH = 34;
        int stepY = 35;

        for (int l = 0; l < BlockEntityFactoryControllerSC.ADV_LINES; l++) {
            final int lineIdx = l;
            var entry = menu.getAdvLine(l);
            int cy = cardY0 + l * stepY;
            boolean sel = l == selectedLine;
            boolean cardHover = rx >= leftX - x + 2 && rx < leftX - x + leftW - 2
                    && ry >= cy - y && ry < cy - y + cardH;

            int border = sel ? SOFT_AMBER : cardHover ? ACCENT_CYAN : CARD_BORDER;
            int bg = sel ? CARD_SEL : CARD_BG;
            g.fill(leftX + 2, cy, leftX + leftW - 2, cy + cardH, border);
            g.fill(leftX + 3, cy + 1, leftX + leftW - 3, cy + cardH - 1, bg);

            // Click on card body selects it for right preview
            hits.add(new Hit(leftX - x + 2, cy - y, leftW - 4, cardH,
                    () -> selectedLine = lineIdx, true));

            // Line ingot/ore icon
            g.pose().pushPose();
            g.pose().translate(leftX + 5, cy + 8, 0.0F);
            g.renderItem(l == 0 ? lineOres[0] : lineIngots[l], 0, 0);
            g.pose().popPose();

            // Name & Rate
            TextFitSC.draw(g, font, LINE_NAMES[l], leftX + 24, cy + 3, 56, entry.on() ? TEXT_MAIN : TEXT_DIM);

            // Toggle switch (green ON / grey OFF)
            int swX = leftX + 24;
            int swY = cy + 14;
            int swW = 24;
            int swH = 10;
            boolean swOver = rx >= swX - x && rx < swX - x + swW && ry >= swY - y && ry < swY - y + swH;
            g.fill(swX, swY, swX + swW, swY + swH, swOver ? TEXT_MAIN : 0xFF1A252E);
            g.fill(swX + 1, swY + 1, swX + swW - 1, swY + swH - 1, entry.on() ? 0xFF28703C : 0xFF39424B);
            TextFitSC.drawCentered(g, font, entry.on() ? "ВКЛ" : "ВЫКЛ", swX + swW / 2, swY + 1, swW - 2,
                    entry.on() ? 0xFFE6FFF0 : 0xFFA2B0BA);
            hits.add(new Hit(swX - x, swY - y, swW, swH, () -> {
                selectedLine = lineIdx;
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        FactoryMenu.BTN_TOGGLE_LINE, lineIdx);
            }, true));

            // Status pill next to toggle
            String stText = lineStateShort(entry);
            int stCol = lineStateColor(entry);
            TextFitSC.draw(g, font, stText, leftX + 51, cy + 15, 58, stCol);

            // Compact Order control [-][val][+] on right of card
            int ordX = leftX + leftW - 44;
            int ordY = cy + 3;
            boolean canLess = entry.on() && entry.order() > 0;
            boolean canMore = entry.on();
            drawMiniBtn(g, font, x, y, ordX, ordY, 10, 10, "-", rx, ry, canLess, () -> {
                selectedLine = lineIdx;
                int op = shiftDown ? 2 : 0;
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        FactoryMenu.BTN_LINE_ORDER, lineIdx * 4 + op);
            });
            g.fill(ordX + 11, ordY, ordX + 30, ordY + 10, PANEL_DARK);
            String ordLabel = entry.order() > 0 ? Integer.toString(entry.order()) : "-";
            TextFitSC.drawCentered(g, font, ordLabel, ordX + 20, ordY + 1, 18,
                    entry.order() > 0 ? TEXT_MAIN : TEXT_DIM);
            drawMiniBtn(g, font, x, y, ordX + 31, ordY, 10, 10, "+", rx, ry, canMore, () -> {
                selectedLine = lineIdx;
                int op = shiftDown ? 3 : 1;
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        FactoryMenu.BTN_LINE_ORDER, lineIdx * 4 + op);
            });

            // Rate or order progress bar at bottom of card
            if (entry.order() > 0) {
                int barX = leftX + 24;
                int barY = cy + cardH - 5;
                int barW = leftW - 30;
                g.fill(barX, barY, barX + barW, barY + 2, 0xFF15242F);
                int fillW = Math.clamp((int) ((long) barW * Math.min(entry.made(), entry.order()) / entry.order()), 0, barW);
                if (fillW > 0) g.fill(barX, barY, barX + fillW, barY + 2, ACCENT_CYAN);
            } else if (entry.rate() > 0) {
                TextFitSC.drawRight(g, font, entry.rate() + "/м", leftX + leftW - 5, cy + 24, 34, TEXT_DIM);
            }

            // Focused hover tooltip only on the toggle/order strip so cursor never lags!
            if (rx >= ordX - x && rx < ordX - x + 41 && ry >= ordY - y && ry < ordY - y + 10) {
                setTip(hover,
                        entry.order() > 0 ? ("Заказ: " + entry.made() + " из " + entry.order()) : "Без заказа (непрерывно)",
                        "ЛКМ -/+ : шаг 16, с Shift: шаг 64");
            } else if (swOver) {
                setTip(hover, LINE_NAMES[l] + ": " + (entry.on() ? "Включена" : "Выключена"),
                        lineStateHelp(entry));
            }
        }

        // Right panel container: Live 2.5D Scheme Preview + "Открыть схему 2.5D >"
        g.fill(rightX, rightY, rightX + rightW, rightY + panelH, CARD_BORDER);
        g.fill(rightX + 1, rightY + 1, rightX + rightW - 1, rightY + panelH - 1, PANEL_DARK);

        var selEntry = menu.getAdvLine(selectedLine);
        int hdrY = rightY + 6;
        g.fill(rightX + 8, hdrY, rightX + rightW - 8, hdrY + 14, CARD_BORDER);
        g.fill(rightX + 9, hdrY + 1, rightX + rightW - 9, hdrY + 13, CARD_BG);
        TextFitSC.drawCentered(g, font, "Схема: " + LINE_NAMES[selectedLine] + " (HV)",
                rightX + rightW / 2, hdrY + 3, rightW - 22, TEXT_MAIN);

        // Live 2.5D miniature machine chain preview (batched in one enableBlend pass!)
        int prevX = rightX + 6;
        int prevY = rightY + 25;
        int prevW = rightW - 12;
        int prevH = 98;
        g.fill(prevX - 1, prevY - 1, prevX + prevW + 1, prevY + prevH + 1, 0xFF1F3342);
        g.fill(prevX, prevY, prevX + prevW, prevY + prevH, 0xFF0C1722);

        boolean powered = menu.isFormed() && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean lineWorking = powered && (selEntry.baseState() == BlockEntityFactoryControllerSC.L_WORK
                || selEntry.baseState() == BlockEntityFactoryControllerSC.L_FOR_TITANIUM);
        drawPreviewChain(g, menu, selectedLine, prevX, prevY, prevW, prevH, anim, powered, lineWorking);

        // Description + status summary under preview
        int descY = prevY + prevH + 5;
        var wrapped = font.split(Component.literal(LINE_ABOUT[selectedLine]), rightW - 14);
        for (int i = 0; i < Math.min(3, wrapped.size()); i++) {
            g.drawString(font, wrapped.get(i), rightX + 7, descY + i * 9, TEXT_DIM, false);
        }

        // Gas / water mini readout if Titanium or Ores selected
        var pwr = menu.getAdvPowerInfo();
        int extraY = rightY + panelH - 38;
        if (selectedLine == BlockEntityFactoryControllerSC.LINE_TITANIUM) {
            TextFitSC.draw(g, font, "Хлор: " + formatNum(pwr.chlorineMb()) + " | TiCl4: " + formatNum(pwr.ticl4Mb()),
                    rightX + 7, extraY, rightW - 14, ACCENT_CYAN);
        } else {
            TextFitSC.draw(g, font, "Статус: " + lineStateShort(selEntry),
                    rightX + 7, extraY, rightW - 14, lineStateColor(selEntry));
        }

        // Prominent "Открыть схему 2.5D >" button at bottom of right panel
        int openBtnX = rightX + 8;
        int openBtnY = rightY + panelH - 22;
        int openBtnW = rightW - 16;
        int openBtnH = 16;
        boolean openHover = rx >= openBtnX - x && rx < openBtnX - x + openBtnW
                && ry >= openBtnY - y && ry < openBtnY - y + openBtnH;
        g.fill(openBtnX, openBtnY, openBtnX + openBtnW, openBtnY + openBtnH,
                openHover ? ACCENT_CYAN : 0xFF476375);
        g.fill(openBtnX + 1, openBtnY + 1, openBtnX + openBtnW - 1, openBtnY + openBtnH - 1,
                openHover ? 0xFF1F3849 : 0xFF152734);
        TextFitSC.drawCentered(g, font, "Открыть схему 2.5D >",
                openBtnX + openBtnW / 2, openBtnY + 4, openBtnW - 8,
                openHover ? 0xFFFFFFFF : TEXT_MAIN);
        hits.add(new Hit(openBtnX - x, openBtnY - y, openBtnW, openBtnH, () -> {
            openLine = selectedLine;
            zoomKind = -1;
        }, true));

        // Bottom full-width HV power balance footer
        int footY = sy + sh - 18;
        g.fill(sx + 4, footY, sx + sw - 4, footY + 14, CARD_BORDER);
        g.fill(sx + 5, footY + 1, sx + sw - 5, footY + 13, CARD_BG);

        String pText;
        int pCol;
        if (!menu.isFormed()) {
            pText = "Завод не собран — вкладка Постройка";
            pCol = SOFT_RED;
        } else if (menu.getBoundSocketCount() == 0) {
            pText = "Нет энергорозетки — поставьте розетку";
            pCol = SOFT_AMBER;
        } else {
            boolean ok = pwr.incomeEu() >= pwr.needEu()
                    || menu.getEnergyStored() > menu.getMaxEnergyStored() * 0.90;
            pText = "Питание: " + formatNum(pwr.needEu()) + " / " + formatNum(pwr.incomeEu())
                    + " EU/t" + (ok ? " - хватает" : " - мало");
            pCol = ok ? SOFT_GREEN : SOFT_AMBER;
        }
        g.fill(sx + 8, footY + 5, sx + 12, footY + 9, pCol);
        TextFitSC.draw(g, font, pText, sx + 15, footY + 3, sw - 76, pCol);
        TextFitSC.drawRight(g, font, "+20% выход", sx + sw - 8, footY + 3, 56, SOFT_GREEN);
    }

    private void drawPreviewChain(GuiGraphics g, FactoryMenu menu, int line,
                                  int px, int py, int pw, int ph, float anim,
                                  boolean powered, boolean working) {
        int[] kinds = LINE_KINDS[line];
        int n = Math.min(4, kinds.length);
        int cellW = 24;
        int cellH = 22;
        int dx = n > 1 ? (pw - 12 - cellW) / (n - 1) : 0;
        int dy = n > 1 ? (ph - 16 - cellH) / (n - 1) : 0;

        // Draw diagonal connecting pipes with moving pulse (isometric flow like adv_gui_v3.png)
        for (int i = 0; i < n - 1; i++) {
            int x0 = px + 6 + i * dx + cellW / 2;
            int y0 = py + 8 + i * dy + cellH / 2;
            int x1 = px + 6 + (i + 1) * dx + cellW / 2;
            int y1 = py + 8 + (i + 1) * dy + cellH / 2;
            // Elbow pipe: horizontal then vertical
            g.fill(Math.min(x0, x1), y0 - 1, Math.max(x0, x1) + 1, y0 + 2, 0xFF1F384A);
            g.fill(x1 - 1, Math.min(y0, y1), x1 + 2, Math.max(y0, y1) + 1, 0xFF1F384A);
            g.fill(Math.min(x0, x1), y0, Math.max(x0, x1), y0 + 1, working ? ACCENT_CYAN : 0xFF3A5466);
            g.fill(x1, Math.min(y0, y1), x1 + 1, Math.max(y0, y1), working ? ACCENT_CYAN : 0xFF3A5466);
            if (working) {
                float p = ((anim * 0.04F) + i * 0.25F) % 1.0F;
                if (p < 0.5F) {
                    int mx = x0 + Math.round((x1 - x0) * (p * 2.0F));
                    g.fill(mx - 1, y0 - 1, mx + 2, y0 + 2, 0xFFE6FAFF);
                } else {
                    int my = y0 + Math.round((y1 - y0) * ((p - 0.5F) * 2.0F));
                    g.fill(x1 - 1, my - 1, x1 + 2, my + 2, 0xFFE6FAFF);
                }
            }
        }

        // Batched 2.5D sprites of this line's machines
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            for (int i = 0; i < n; i++) {
                int k = kinds[i];
                int mx = px + 6 + i * dx;
                int my = py + 8 + i * dy;
                boolean has = menu.getAdvKind(k).count() > 0;
                boolean run = powered && has && (menu.getAdvKind(k).running() || working);
                if (!has) RenderSystem.setShaderColor(0.45F, 0.48F, 0.54F, 0.85F);
                else if (!powered) RenderSystem.setShaderColor(0.70F, 0.74F, 0.82F, 1.0F);
                else RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                int sw = KIND_W[k], sh = KIND_H[k];
                g.blit(Gui25DSceneSC.tex(KIND_SCENE[k], run), mx, my, cellW, cellH,
                        0.0F, 0.0F, sw, sh, sw, sh);
            }
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }
    }

    // ------------------------------------------------------------------ Full 2.5D Scheme View (Lines 1..4)

    private void renderLineScheme(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                  int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                  boolean shiftDown, HoverSink hover) {
        int line = openLine;
        var entry = menu.getAdvLine(line);
        boolean powered = menu.isFormed() && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean flows = powered && (entry.baseState() == BlockEntityFactoryControllerSC.L_WORK
                || entry.baseState() == BlockEntityFactoryControllerSC.L_FOR_TITANIUM);

        // Top bar: "< Все линии" + line title + order control
        drawMiniBtn(g, font, x, y, sx + 4, sy + 4, 68, 15, "< Все линии", rx, ry, true, () -> {
            openLine = -1;
            zoomKind = -1;
        });
        TextFitSC.drawCentered(g, font, LINE_NAMES[line] + " — 2.5D схема", sx + sw / 2 + 2, sy + 7, 118, TEXT_MAIN);

        int ordX = sx + sw - 54;
        drawMiniBtn(g, font, x, y, ordX, sy + 5, 11, 13, "-", rx, ry, entry.on() && entry.order() > 0, () -> {
            int op = shiftDown ? 2 : 0;
            SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                    FactoryMenu.BTN_LINE_ORDER, line * 4 + op);
        });
        g.fill(ordX + 12, sy + 5, ordX + 37, sy + 18, PANEL_DARK);
        TextFitSC.drawCentered(g, font, entry.order() > 0 ? Integer.toString(entry.order()) : "-",
                ordX + 24, sy + 7, 24, entry.order() > 0 ? TEXT_MAIN : TEXT_DIM);
        drawMiniBtn(g, font, x, y, ordX + 38, sy + 5, 11, 13, "+", rx, ry, entry.on(), () -> {
            int op = shiftDown ? 3 : 1;
            SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                    FactoryMenu.BTN_LINE_ORDER, line * 4 + op);
        });

        // Main 2.5D schematic canvas
        int cx = sx + 4;
        int cy = sy + 23;
        int cw = sw - 8;
        int ch = 136;
        g.fill(cx - 1, cy - 1, cx + cw + 1, cy + ch + 1, CARD_BORDER);
        g.fill(cx, cy, cx + cw, cy + ch, PANEL_DARK);

        if (line == BlockEntityFactoryControllerSC.LINE_TITANIUM) {
            renderTitaniumKrollScheme(g, font, menu, x, y, cx, cy, cw, ch, rx, ry, anim, powered, flows, hover);
        } else {
            renderLinearScheme(g, font, menu, line, x, y, cx, cy, cw, ch, rx, ry, anim, powered, flows, hover);
        }

        // Bottom telemetry card
        int fy = sy + 164;
        int fh = sh - 168;
        g.fill(cx, fy, cx + cw, fy + fh, CARD_BORDER);
        g.fill(cx + 1, fy + 1, cx + cw - 1, fy + fh - 1, CARD_BG);

        int stCol = lineStateColor(entry);
        g.fill(cx + 6, fy + 7, cx + 11, fy + 12, stCol);
        TextFitSC.draw(g, font, lineStateShort(entry), cx + 15, fy + 6, 128, stCol);
        String rateStr = entry.rate() > 0 ? ("Скорость: " + entry.rate() + " в мин") : "Скорость: -";
        TextFitSC.drawRight(g, font, rateStr, cx + cw - 6, fy + 6, 110, TEXT_MAIN);

        TextFitSC.draw(g, font, lineStateHelp(entry), cx + 6, fy + 20, cw - 12, TEXT_DIM);

        String orderLine = entry.order() > 0
                ? ("Заказ: " + entry.made() + " из " + entry.order() + " (Shift -/+ шаг 64)")
                : "Без заказа — линия работает непрерывно";
        TextFitSC.draw(g, font, orderLine, cx + 6, fy + 34, cw - 12, ACCENT_CYAN);
    }

    private void renderLinearScheme(GuiGraphics g, Font font, FactoryMenu menu, int line,
                                    int x, int y, int cx, int cy, int cw, int ch,
                                    int rx, int ry, float anim, boolean powered, boolean flows,
                                    HoverSink hover) {
        int[] kinds = LINE_KINDS[line];
        int n = kinds.length;
        int mW = 42, mH = 38;
        int mY = cy + 36;
        int startX = cx + 34;
        int spanW = cw - 68;
        int step = spanW / n;

        // Horizontal conveyor & flow arrows
        int arrowY = mY + mH / 2;
        drawFlowArrow(g, cx + 22, arrowY, startX + (step - mW) / 2 - 4, anim, flows);
        for (int i = 0; i < n - 1; i++) {
            int x0 = startX + i * step + (step + mW) / 2 + 2;
            int x1 = startX + (i + 1) * step + (step - mW) / 2 - 4;
            drawFlowArrow(g, x0, arrowY, x1, anim, flows);
        }
        int lastX0 = startX + (n - 1) * step + (step + mW) / 2 + 2;
        drawFlowArrow(g, lastX0, arrowY, cx + cw - 24, anim, flows);

        // Batched 2.5D sprites
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            for (int i = 0; i < n; i++) {
                int k = kinds[i];
                int mx = startX + i * step + (step - mW) / 2;
                var ke = menu.getAdvKind(k);
                boolean has = ke.count() > 0;
                boolean run = powered && has && (ke.running() || flows);
                if (!has) RenderSystem.setShaderColor(0.42F, 0.46F, 0.52F, 0.85F);
                else if (!powered) RenderSystem.setShaderColor(0.70F, 0.74F, 0.80F, 1.0F);
                else RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                int sw = KIND_W[k], sh = KIND_H[k];
                g.blit(Gui25DSceneSC.tex(KIND_SCENE[k], run), mx, mY, mW, mH,
                        0.0F, 0.0F, sw, sh, sw, sh);
            }
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }

        // Clickable nameplates + brackets below each machine
        for (int i = 0; i < n; i++) {
            final int kindIdx = kinds[i];
            int mx = startX + i * step + (step - mW) / 2;
            var ke = menu.getAdvKind(kindIdx);
            boolean has = ke.count() > 0;
            int plateW = Math.min(step - 4, 68);
            int plateX = mx + (mW - plateW) / 2;
            int plateY = mY + mH + 8;
            boolean over = rx >= plateX - x && rx < plateX - x + plateW
                    && ry >= mY - y - 2 && ry < plateY - y + 24;
            if (over) {
                drawCornerBrackets(g, mx - 2, mY - 2, mW + 4, mH + 4, 5, ACCENT_CYAN);
            }
            g.fill(plateX, plateY, plateX + plateW, plateY + 24, over ? ACCENT_CYAN : has ? CARD_BORDER : SOFT_RED);
            g.fill(plateX + 1, plateY + 1, plateX + plateW - 1, plateY + 23, over ? BTN_HOVER : CARD_BG);
            TextFitSC.drawCentered(g, font, KIND_SHORT[kindIdx], plateX + plateW / 2, plateY + 3, plateW - 4,
                    has ? TEXT_MAIN : SOFT_RED);
            TextFitSC.drawCentered(g, font, has ? ("x" + ke.count() + (ke.queue() > 0 ? " Оч:" + ke.queue() : "")) : "нет",
                    plateX + plateW / 2, plateY + 13, plateW - 4, has ? ACCENT_CYAN : TEXT_DIM);

            hits.add(new Hit(plateX - x, mY - y - 2, plateW, (plateY + 24) - (mY - 2),
                    () -> zoomKind = kindIdx, true));
            if (rx >= plateX - x && rx < plateX - x + plateW && ry >= plateY - y && ry < plateY - y + 24) {
                setTip(hover, KIND_FULL[kindIdx] + " (x" + ke.count() + ")",
                        has ? "ЛКМ: открыть подробный 2.5D-вид" : "Поставьте этот станок внутрь завода");
            }
        }

        // Input ore & Output ingot icons (after 2D sprites!)
        g.renderItem(lineOres[line], cx + 5, arrowY - 8);
        g.renderItem(lineIngots[line], cx + cw - 21, arrowY - 8);
        if (line == BlockEntityFactoryControllerSC.LINE_STEEL) {
            TextFitSC.drawCentered(g, font, "+ Железо", startX + step + step / 2, mY - 12, 64, SOFT_AMBER);
        }
    }

    private void renderTitaniumKrollScheme(GuiGraphics g, Font font, FactoryMenu menu,
                                           int x, int y, int cx, int cy, int cw, int ch,
                                           int rx, int ry, float anim, boolean powered, boolean flows,
                                           HoverSink hover) {
        // 3 branches faithful to 1.7.10 GuiFactoryLinesSC.titanium():
        // Row A (y+14): Ilmenite -> Crusher -> Centrifuge -> Reactor (TiCl4) -> Blast -> Titanium
        // Row B (y+56): Magnesite -> Kiln -> Electrolyzer -> Mg -> up to Blast
        // Row C (y+98): Halite + Water -> Electrolyzer -> Cl2 (up to Reactor) + NaOH -> Disposal/Hatch
        int yA = cy + 16, yB = cy + 56, yC = cy + 96;
        int mS = 24;
        int[][] pos = {
                {cx + 30, yA - 10, BlockEntityFactoryControllerSC.K_CRUSHER},
                {cx + 70, yA - 10, BlockEntityFactoryControllerSC.K_CENTRIFUGE},
                {cx + 148, yA - 10, BlockEntityFactoryControllerSC.K_REACTOR},
                {cx + 196, yA - 10, BlockEntityFactoryControllerSC.K_BLAST},
                {cx + 50, yB - 10, BlockEntityFactoryControllerSC.K_KILN},
                {cx + 98, yB - 10, BlockEntityFactoryControllerSC.K_CELL},
                {cx + 70, yC - 10, BlockEntityFactoryControllerSC.K_CELL},
        };

        // Pipes & arrows
        drawFlowArrow(g, cx + 20, yA + 2, pos[0][0] - 2, anim, flows);
        drawFlowArrow(g, pos[0][0] + mS + 2, yA + 2, pos[1][0] - 2, anim, flows);
        drawFlowArrow(g, pos[1][0] + mS + 2, yA + 2, pos[2][0] - 2, anim, flows);
        TextFitSC.draw(g, font, "+Уголь", pos[1][0] + mS + 6, yA - 9, 44, TEXT_DIM);
        drawFlowArrow(g, pos[2][0] + mS + 2, yA + 2, pos[3][0] - 2, anim, flows);
        TextFitSC.draw(g, font, "TiCl4", pos[2][0] + mS + 2, yA - 9, 26, ACCENT_CYAN);
        drawFlowArrow(g, pos[3][0] + mS + 2, yA + 2, cx + cw - 22, anim, flows);

        // Magnesium branch -> Blast
        drawFlowArrow(g, cx + 20, yB + 2, pos[4][0] - 2, anim, flows);
        drawFlowArrow(g, pos[4][0] + mS + 2, yB + 2, pos[5][0] - 2, anim, flows);
        g.fill(pos[5][0] + mS + 2, yB + 2, pos[3][0] + mS / 2 + 1, yB + 3, ACCENT_CYAN);
        g.fill(pos[3][0] + mS / 2, yA + mS - 8, pos[3][0] + mS / 2 + 1, yB + 3, ACCENT_CYAN);
        TextFitSC.draw(g, font, "Магний", pos[5][0] + mS + 14, yB - 8, 48, SOFT_AMBER);

        // Halite + Water -> Chlorine (up to Reactor) + NaOH (to Disposal)
        drawFlowArrow(g, cx + 20, yC + 2, pos[6][0] - 2, anim, flows);
        TextFitSC.draw(g, font, "Вода", cx + 24, yC - 9, 34, ACCENT_CYAN);
        g.fill(pos[6][0] + mS + 2, yC - 2, pos[2][0] + mS / 2 + 1, yC - 1, ACCENT_CYAN);
        g.fill(pos[2][0] + mS / 2, yA + mS - 8, pos[2][0] + mS / 2 + 1, yC - 1, ACCENT_CYAN);
        TextFitSC.draw(g, font, "Хлор", pos[6][0] + mS + 12, yC - 12, 34, SOFT_GREEN);

        g.fill(pos[6][0] + mS + 2, yC + 8, pos[6][0] + mS + 50, yC + 9, 0xFF609660);
        TextFitSC.draw(g, font, "Щёлочь", pos[6][0] + mS + 6, yC + 11, 44, 0xFF82B882);

        // Batched 2.5D sprites of all 7 nodes
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            for (int[] node : pos) {
                int k = node[2];
                var ke = menu.getAdvKind(k);
                boolean has = ke.count() > 0;
                boolean run = powered && has && (ke.running() || flows);
                if (!has) RenderSystem.setShaderColor(0.45F, 0.48F, 0.54F, 0.85F);
                else if (!powered) RenderSystem.setShaderColor(0.70F, 0.74F, 0.80F, 1.0F);
                else RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                g.blit(Gui25DSceneSC.tex(KIND_SCENE[k], run), node[0], node[1], mS, mS,
                        0.0F, 0.0F, KIND_W[k], KIND_H[k], KIND_W[k], KIND_H[k]);
            }
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }

        // Counts + hover/click zoom for each node
        for (int[] node : pos) {
            final int kindIdx = node[2];
            int nx = node[0], ny = node[1];
            var ke = menu.getAdvKind(kindIdx);
            boolean has = ke.count() > 0;
            boolean over = rx >= nx - x - 1 && rx < nx - x + mS + 1 && ry >= ny - y - 1 && ry < ny - y + mS + 1;
            drawCornerBrackets(g, nx - 1, ny - 1, mS + 2, mS + 2, 4, over ? ACCENT_CYAN : has ? CARD_BORDER : SOFT_RED);
            TextFitSC.drawCentered(g, font, has ? "x" + ke.count() : "0",
                    nx + mS / 2, ny + mS + 1, mS + 6, has ? TEXT_MAIN : SOFT_RED);
            hits.add(new Hit(nx - x - 1, ny - y - 1, mS + 2, mS + 10, () -> zoomKind = kindIdx, true));
            if (over) {
                setTip(hover, KIND_FULL[kindIdx] + " (x" + ke.count() + ")",
                        has ? "ЛКМ: подробный 2.5D-вид" : "Не установлен внутри цеха");
            }
        }

        // Source & output items (after 2D sprites!)
        g.renderItem(lineOres[4], cx + 3, yA - 6);
        g.renderItem(lineOres[1], cx + 3, yB - 6);
        g.renderItem(haliteStack, cx + 3, yC - 6);
        g.renderItem(lineIngots[4], cx + cw - 20, yA - 6);
        g.renderItem(disposalStack, pos[6][0] + mS + 52, yC - 1);
    }

    // ------------------------------------------------------------------ 2.5D Machine Kind Close-Up

    private void renderKindZoom(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                HoverSink hover) {
        int k = zoomKind;
        var ke = menu.getAdvKind(k);
        boolean powered = menu.isFormed() && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean running = powered && ke.count() > 0 && ke.running();

        drawMiniBtn(g, font, x, y, sx + 4, sy + 4, 58, 15, "< Схема", rx, ry, true, () -> zoomKind = -1);
        TextFitSC.drawCentered(g, font, KIND_FULL[k], sx + sw / 2 + 12, sy + 7, 160, TEXT_MAIN);

        int vx = sx + 6, vy = sy + 26, vw = 126, vh = 112;
        g.fill(vx - 1, vy - 1, vx + vw + 1, vy + vh + 1, CARD_BORDER);
        g.fill(vx, vy, vx + vw, vy + vh, PANEL_DARK);
        if (ke.count() > 0) {
            Gui25DSceneSC.draw(g, KIND_SCENE[k], KIND_W[k], KIND_H[k],
                    vx + 6, vy + 10, vw - 12, vh - 20, running, powered);
        } else {
            TextFitSC.drawCentered(g, font, "Не установлена", vx + vw / 2, vy + vh / 2 - 4, vw - 12, SOFT_RED);
        }

        int rxCard = sx + 138, rw = sw - 144;
        g.fill(rxCard, vy, rxCard + rw, vy + vh, CARD_BORDER);
        g.fill(rxCard + 1, vy + 1, rxCard + rw - 1, vy + vh - 1, CARD_BG);

        TextFitSC.draw(g, font, "Установлено: " + ke.count() + " шт.", rxCard + 6, vy + 8, rw - 12,
                ke.count() > 0 ? TEXT_MAIN : SOFT_RED);
        TextFitSC.draw(g, font, "Очередь: " + ke.queue() + " шт.", rxCard + 6, vy + 22, rw - 12,
                ke.queue() > 16 ? SOFT_AMBER : ACCENT_CYAN);
        TextFitSC.draw(g, font, "Прогресс: " + ke.progress() + "%", rxCard + 6, vy + 36, rw - 12, TEXT_DIM);

        int barX = rxCard + 6, barY = vy + 48, barW = rw - 12;
        g.fill(barX, barY, barX + barW, barY + 5, PANEL_DARK);
        int fill = Math.clamp(ke.progress() * barW / 100, 0, barW);
        if (fill > 0) g.fill(barX, barY, barX + fill, barY + 5, SOFT_GREEN);

        var pwr = menu.getAdvPowerInfo();
        String extra = switch (k) {
            case BlockEntityFactoryControllerSC.K_WASHER -> "Вода: " + formatNum(waterMb(menu)) + " мБ";
            case BlockEntityFactoryControllerSC.K_CELL, BlockEntityFactoryControllerSC.K_REACTOR ->
                    "Хлор: " + formatNum(pwr.chlorineMb()) + " мБ";
            case BlockEntityFactoryControllerSC.K_BLAST -> "TiCl4: " + formatNum(pwr.ticl4Mb()) + " мБ";
            default -> "Бонус цеха: +20%";
        };
        TextFitSC.draw(g, font, extra, rxCard + 6, vy + 62, rw - 12, ACCENT_CYAN);

        String advice = ke.count() == 0
                ? "Поставьте " + KIND_FULL[k] + " внутрь цеха"
                : running ? "Работает штатно" : "Ожидает сырьё или команду линии";
        var lines = font.split(Component.literal(advice), rw - 12);
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            g.drawString(font, lines.get(i), rxCard + 6, vy + 78 + i * 9,
                    ke.count() == 0 ? SOFT_RED : TEXT_DIM, false);
        }
    }

    // ------------------------------------------------------------------ Helpers

    private void drawMiniBtn(GuiGraphics g, Font font, int x, int y,
                             int bx, int by, int bw, int bh, String label,
                             int rx, int ry, boolean enabled, Runnable onClick) {
        boolean over = enabled && rx >= bx - x && rx < bx - x + bw && ry >= by - y && ry < by - y + bh;
        g.fill(bx, by, bx + bw, by + bh, over ? ACCENT_CYAN : enabled ? BTN_BORDER : 0xFF222E38);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, over ? BTN_HOVER : enabled ? BTN_BG : 0xFF0E1720);
        TextFitSC.drawCentered(g, font, label, bx + bw / 2, by + (bh - 8) / 2, bw - 2,
                enabled ? (over ? 0xFFFFFFFF : TEXT_MAIN) : 0xFF556674);
        if (enabled) {
            hits.add(new Hit(bx - x, by - y, bw, bh, onClick, true));
        }
    }

    private static void drawFlowArrow(GuiGraphics g, int x0, int y, int x1, float anim, boolean flows) {
        if (x1 <= x0 + 2) return;
        g.fill(x0, y, x1, y + 1, flows ? ACCENT_CYAN : 0xFF364D5E);
        if (flows) {
            int span = Math.max(1, x1 - x0 - 3);
            int p = ((int) (anim * 1.4F)) % span;
            g.fill(x0 + p, y - 1, x0 + p + 3, y + 2, 0xFFE6FAFF);
        }
        g.fill(x1 - 2, y - 2, x1 - 1, y + 3, flows ? ACCENT_CYAN : 0xFF364D5E);
        g.fill(x1 - 1, y - 1, x1, y + 2, flows ? ACCENT_CYAN : 0xFF364D5E);
        g.fill(x1, y, x1 + 1, y + 1, flows ? ACCENT_CYAN : 0xFF364D5E);
    }

    private static void drawCornerBrackets(GuiGraphics g, int x, int y, int w, int h, int len, int color) {
        g.fill(x, y, x + len, y + 1, color);
        g.fill(x, y, x + 1, y + len, color);
        g.fill(x + w - len, y, x + w, y + 1, color);
        g.fill(x + w - 1, y, x + w, y + len, color);
        g.fill(x, y + h - 1, x + len, y + h, color);
        g.fill(x, y + h - len, x + 1, y + h, color);
        g.fill(x + w - len, y + h - 1, x + w, y + h, color);
        g.fill(x + w - 1, y + h - len, x + w, y + h, color);
    }

    private static String lineStateShort(FactoryMenu.AdvLineEntry e) {
        return switch (e.baseState()) {
            case BlockEntityFactoryControllerSC.L_OFF -> "Выключена";
            case BlockEntityFactoryControllerSC.L_DONE -> "Заказ готов";
            case BlockEntityFactoryControllerSC.L_NO_MACHINE -> "Нет " + kindGen(e.missingKind());
            case BlockEntityFactoryControllerSC.L_STOPPED -> "Завод стоит";
            case BlockEntityFactoryControllerSC.L_NO_ENERGY -> "Нет энергии";
            case BlockEntityFactoryControllerSC.L_FULL -> "Выход полон";
            case BlockEntityFactoryControllerSC.L_NO_COAL -> "Нет угля";
            case BlockEntityFactoryControllerSC.L_NO_HALITE -> "Нет галита";
            case BlockEntityFactoryControllerSC.L_NO_WATER -> "Нет воды";
            case BlockEntityFactoryControllerSC.L_NO_MAGNESIUM -> "Нужен магний";
            case BlockEntityFactoryControllerSC.L_NO_IRON -> "Нет железа";
            case BlockEntityFactoryControllerSC.L_LYE -> "Бак щёлочи";
            case BlockEntityFactoryControllerSC.L_WORK -> "Работает";
            case BlockEntityFactoryControllerSC.L_FOR_TITANIUM -> "На титан";
            default -> "Ждёт сырьё";
        };
    }

    private static String lineStateHelp(FactoryMenu.AdvLineEntry e) {
        return switch (e.baseState()) {
            case BlockEntityFactoryControllerSC.L_OFF -> "Линия выключена. Её руда идёт как обычная до пыли.";
            case BlockEntityFactoryControllerSC.L_DONE -> "Заказ выполнен. Увеличьте заказ + или уберите его кнопкой -.";
            case BlockEntityFactoryControllerSC.L_NO_MACHINE -> "Поставьте внутрь цеха: " + KIND_FULL[Math.clamp(e.missingKind(), 0, 7)] + ".";
            case BlockEntityFactoryControllerSC.L_STOPPED -> "Включите питание завода или завершите сборку.";
            case BlockEntityFactoryControllerSC.L_NO_ENERGY -> "Нет энергии — подведите кабель к розетке.";
            case BlockEntityFactoryControllerSC.L_FULL -> "Выходные слоты переполнены — освободите склад.";
            case BlockEntityFactoryControllerSC.L_NO_COAL -> "Положите уголь в слот реагентов на вкладке Склад.";
            case BlockEntityFactoryControllerSC.L_NO_HALITE -> "Положите галит в слот реагентов на вкладке Склад.";
            case BlockEntityFactoryControllerSC.L_NO_WATER -> "Подведите воду к жидкостному люку завода.";
            case BlockEntityFactoryControllerSC.L_NO_MAGNESIUM -> "Положите слитки магния или магнезит + печь обжига.";
            case BlockEntityFactoryControllerSC.L_NO_IRON -> "Положите железные слитки или железную руду.";
            case BlockEntityFactoryControllerSC.L_LYE -> "Бак щёлочи полон — поставьте внутрь утилизационный бак.";
            case BlockEntityFactoryControllerSC.L_WORK -> "Линия работает штатно.";
            case BlockEntityFactoryControllerSC.L_FOR_TITANIUM -> "Магний автоматически идёт на титановую линию.";
            default -> "Положите сырьё на вкладке Склад или подайте через люк.";
        };
    }

    private static int lineStateColor(FactoryMenu.AdvLineEntry e) {
        return switch (e.baseState()) {
            case BlockEntityFactoryControllerSC.L_WORK,
                 BlockEntityFactoryControllerSC.L_FOR_TITANIUM -> SOFT_GREEN;
            case BlockEntityFactoryControllerSC.L_OFF,
                 BlockEntityFactoryControllerSC.L_IDLE,
                 BlockEntityFactoryControllerSC.L_DONE -> TEXT_DIM;
            case BlockEntityFactoryControllerSC.L_STOPPED,
                 BlockEntityFactoryControllerSC.L_NO_WATER,
                 BlockEntityFactoryControllerSC.L_LYE -> SOFT_AMBER;
            default -> SOFT_RED;
        };
    }

    private static String kindGen(int k) {
        return KIND_GENITIVE[Math.clamp(k, 0, KIND_GENITIVE.length - 1)];
    }

    private static int waterMb(FactoryMenu menu) {
        for (SimpleFluidContent c : menu.getFluidSnapshot()) {
            if (!c.isEmpty() && c.getFluid() == Fluids.WATER) return c.getAmount();
        }
        return 0;
    }

    private static void setTip(HoverSink sink, String... lines) {
        List<Component> out = new ArrayList<>(lines.length);
        for (int i = 0; i < lines.length; i++) {
            out.add(Component.literal(lines[i]).withStyle(i == 0 ? ChatFormatting.WHITE : ChatFormatting.GRAY));
        }
        sink.set(out);
    }

    private static String formatNum(long n) {
        String s = Long.toString(Math.max(0L, n));
        StringBuilder sb = new StringBuilder(s.length() + 4);
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) sb.append(' ');
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }
}
