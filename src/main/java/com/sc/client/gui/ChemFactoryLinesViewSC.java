package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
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
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.SimpleFluidContent;

/**
 * Chemical Plant (CHEMISTRY, HV, 5x3x5) Variant 5 GUI:
 * - 2-column riveted chemical module cards for all 7 fluids (O2, Ar, Photoresist, Developer, HF, BCl3, HCl)
 *   with colored chemical strip, ON/OFF switch, status, bucket target bar (-/+ 1 or Shift 4), and "Схема >".
 * - 8th card "Сводка цеха" with live water/NaOH/Cl2 reserves & installed machine counts.
 * - Full 2.5D recipe tree view for each of the 7 fluids with batched animated machine sprites and clickable 2.5D zoom.
 * Pure GuiGraphics, batched g.drawManaged() fills, zero FPS drop, 100% Russian.
 */
final class ChemFactoryLinesViewSC {

    private static final int ACCENT_CYAN = 0xFF72BED4;
    private static final int SOFT_GREEN = 0xFF72C98A;
    private static final int SOFT_AMBER = 0xFFDAB66E;
    private static final int SOFT_RED = 0xFFD96C75;
    private static final int TEXT_MAIN = 0xFFDCE8F0;
    private static final int TEXT_DIM = 0xFF7E94A4;
    private static final int PANEL_DARK = 0xFF0A141D;
    private static final int CARD_BG = 0xFF0E1B26;
    private static final int CARD_BORDER = 0xFF2B4150;
    private static final int RIVET_COL = 0xFF4F6B7C;
    private static final int BTN_BG = 0xFF15222C;
    private static final int BTN_HOVER = 0xFF1E3240;
    private static final int BTN_BORDER = 0xFF3E5261;

    private static final String[] LINE_NAMES = {
            "Кислород (O2)", "Аргон (Ar)", "Фоторезист", "Проявитель",
            "Плавик. к-та", "Газ BCl3", "Газ HCl"
    };
    private static final int[] LINE_COLORS = {
            0xFF56BFE6, // O2
            0xFFA97CE6, // Ar
            0xFFE49D4C, // Photoresist
            0xFF56C9A6, // Developer
            0xFF9ED456, // HF
            0xFFC9C458, // BCl3
            0xFF66C978  // HCl
    };
    private static final String[] LINE_RECIPES = {
            "Разделитель воздуха -> Кислород + Аргон (без сырья).",
            "Разделитель воздуха -> Аргон + Кислород (без сырья).",
            "Вода -> Электролиз (H2) + Уголь -> Реактор (Нефть) + Платина -> Нефтепер. (Фоторезист + пластины).",
            "Вода + Галит -> Электролиз (Щёлочь + Хлор) + Вода -> Реактор (Проявитель).",
            "Вода -> Электролиз (H2) + Литий -> Электролиз (F2) -> Реактор (HF).",
            "Вода + Галит -> Электролиз (Хлор) + Галит -> Реактор (BCl3).",
            "Вода -> Электролиз (H2) + Галит -> Электролиз (Хлор) -> Реактор (HCl)."
    };

    private static final String[] STAGE_SHORT = {"Воздух", "Электролиз", "Реактор", "Нефтепер."};
    private static final String[] STAGE_FULL = {
            "Разделитель воздуха", "Хлорщелочной электролизёр", "Химический реактор", "Нефтепереработка"
    };
    private static final String[] STAGE_SCENES = {"air_separator", "chlor_alkali", "chem_reactor", "refinery"};

    private record Hit(int x, int y, int w, int h, Runnable onClick, boolean enabled) {
        boolean inside(int rx, int ry) {
            return enabled && rx >= x && rx < x + w && ry >= y && ry < y + h;
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    private ItemStack coalStack = ItemStack.EMPTY;
    private ItemStack haliteStack = ItemStack.EMPTY;
    private ItemStack lithiumStack = ItemStack.EMPTY;
    private ItemStack platinumStack = ItemStack.EMPTY;
    private boolean iconsResolved;

    private int openLine = -1;  // -1 = Variant 5 2-col grid, 0..6 = 2.5D fluid scheme
    private int zoomStage = -1; // -1 = scheme, 0..3 = 2.5D machine close-up

    void resetToGrid() {
        openLine = -1;
        zoomStage = -1;
    }

    private void ensureIcons() {
        if (iconsResolved) return;
        coalStack = new ItemStack(Items.COAL);
        haliteStack = itemOrFallback("siliconage:halite_ore", Items.QUARTZ);
        lithiumStack = itemOrFallback("siliconage:dust_lithium", Items.SUGAR);
        platinumStack = itemOrFallback("siliconage:dust_platinum", Items.GLOWSTONE_DUST);
        iconsResolved = true;
    }

    private static ItemStack itemOrFallback(String id, Item fallback) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
            return new ItemStack(BuiltInRegistries.ITEM.get(rl));
        }
        return new ItemStack(fallback);
    }

    void render(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                boolean shiftDown, AdvFactoryLinesViewSC.HoverSink hover) {
        ensureIcons();
        hits.clear();

        if (zoomStage >= 0 && zoomStage < 4) {
            renderStageZoom(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, hover);
            return;
        }
        if (openLine >= 0 && openLine < BlockEntityFactoryControllerSC.CHEM_LINES) {
            renderFluidScheme(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, shiftDown, hover);
            return;
        }
        renderVariant5Cards(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, shiftDown, hover);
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

    // ------------------------------------------------------------------ Variant 5: 2-Col Riveted Cards

    private void renderVariant5Cards(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                     int sx, int sy, int sw, int sh, int rx, int ry,
                                     boolean shiftDown, AdvFactoryLinesViewSC.HoverSink hover) {
        int pad = 4;
        int gapX = 4;
        int gapY = 3;
        int cardW = (sw - pad * 2 - gapX) / 2; // 128
        int cardH = 46;
        int startY = sy + 4;

        // Pass 1: all card frames, chemical color strips, rivets & progress bars batched in ONE drawManaged!
        g.drawManaged(() -> {
            for (int i = 0; i < 8; i++) {
                int col = i % 2;
                int row = i / 2;
                int cx = sx + pad + col * (cardW + gapX);
                int cy = startY + row * (cardH + gapY);

                boolean isCardHover = rx >= cx - x && rx < cx - x + cardW && ry >= cy - y && ry < cy - y + cardH;
                int border = isCardHover ? ACCENT_CYAN : CARD_BORDER;
                g.fill(cx, cy, cx + cardW, cy + cardH, border);
                g.fill(cx + 1, cy + 1, cx + cardW - 1, cy + cardH - 1, CARD_BG);
                // Rivet dots on corners (Variant 5 riveted metal aesthetic)
                g.fill(cx + cardW - 3, cy + 2, cx + cardW - 2, cy + 3, RIVET_COL);
                g.fill(cx + cardW - 3, cy + cardH - 3, cx + cardW - 2, cy + cardH - 2, RIVET_COL);

                if (i < BlockEntityFactoryControllerSC.CHEM_LINES) {
                    var entry = menu.getChemLine(i);
                    int accent = entry.on() ? LINE_COLORS[i] : 0xFF3E4F5B;
                    // Left vertical chemical accent bar
                    g.fill(cx + 1, cy + 1, cx + 4, cy + cardH - 1, accent);
                    // Mini droplet/beaker icon badge
                    g.fill(cx + 7, cy + 4, cx + 13, cy + 11, 0xFF1A2A36);
                    g.fill(cx + 8, cy + 5, cx + 12, cy + 10, accent);
                    // Bucket stock progress bar
                    int bx = cx + 7;
                    int by = cy + 32;
                    int bw = 54;
                    int bh = 8;
                    g.fill(bx, by, bx + bw, by + bh, 0xFF1A2A36);
                    g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, PANEL_DARK);
                    int targetMb = Math.max(1000, entry.targetBuckets() * 1000);
                    int fillW = entry.targetBuckets() > 0
                            ? Math.clamp((int) ((long) (bw - 2) * Math.min(entry.haveMb(), targetMb) / targetMb), 0, bw - 2)
                            : 0;
                    if (fillW > 0) {
                        g.fill(bx + 1, by + 1, bx + 1 + fillW, by + bh - 1, accent);
                    }
                } else {
                    // 8th card: Сводка цеха header strip
                    g.fill(cx + 1, cy + 1, cx + 4, cy + cardH - 1, ACCENT_CYAN);
                    g.fill(cx + 4, cy + 1, cx + cardW - 1, cy + 12, 0xFF132532);
                }
            }
        });

        // Pass 2: interactive switches, target -/+, "Схема >" buttons & crisp text
        for (int i = 0; i < BlockEntityFactoryControllerSC.CHEM_LINES; i++) {
            final int lineIdx = i;
            var entry = menu.getChemLine(i);
            int col = i % 2;
            int row = i / 2;
            int cx = sx + pad + col * (cardW + gapX);
            int cy = startY + row * (cardH + gapY);

            // Title
            TextFitSC.draw(g, font, LINE_NAMES[i], cx + 15, cy + 4, 78, entry.on() ? TEXT_MAIN : TEXT_DIM);

            // ON/OFF pill button (top-right)
            int swX = cx + cardW - 31;
            int swY = cy + 3;
            int swW = 26;
            int swH = 10;
            boolean swOver = rx >= swX - x && rx < swX - x + swW && ry >= swY - y && ry < swY - y + swH;
            g.fill(swX, swY, swX + swW, swY + swH, swOver ? TEXT_MAIN : 0xFF1A2630);
            g.fill(swX + 1, swY + 1, swX + swW - 1, swY + swH - 1, entry.on() ? 0xFF28703C : 0xFF39424B);
            TextFitSC.drawCentered(g, font, entry.on() ? "ВКЛ" : "ВЫКЛ", swX + swW / 2, swY + 1, swW - 2,
                    entry.on() ? 0xFFE6FFF0 : 0xFFA2B0BA);
            hits.add(new Hit(swX - x, swY - y, swW, swH, () ->
                    SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                            FactoryMenu.BTN_TOGGLE_LINE, lineIdx), true));

            // Status label (row 2 left)
            TextFitSC.draw(g, font, chemStateShort(entry.stateCode()), cx + 7, cy + 17, 74, chemStateColor(entry.stateCode()));

            // "Схема >" button (row 2 right)
            int schX = cx + cardW - 43;
            int schY = cy + 16;
            int schW = 38;
            int schH = 11;
            boolean schOver = rx >= schX - x && rx < schX - x + schW && ry >= schY - y && ry < schY - y + schH;
            g.fill(schX, schY, schX + schW, schY + schH, schOver ? ACCENT_CYAN : BTN_BORDER);
            g.fill(schX + 1, schY + 1, schX + schW - 1, schY + schH - 1, schOver ? BTN_HOVER : BTN_BG);
            TextFitSC.drawCentered(g, font, "Схема >", schX + schW / 2, schY + 2, schW - 2,
                    schOver ? 0xFFFFFFFF : TEXT_MAIN);
            hits.add(new Hit(schX - x, schY - y, schW, schH, () -> {
                openLine = lineIdx;
                zoomStage = -1;
            }, true));

            // Bucket stock readout & target control [-][val][+] (row 3)
            int haveBuckets = entry.haveMb() / 1000;
            int tgt = entry.targetBuckets();
            int ctrlX = cx + cardW - 62;
            int ctrlY = cy + 31;
            drawMiniBtn(g, font, x, y, ctrlX, ctrlY, 10, 10, "-", rx, ry, entry.on() && tgt > 0, () -> {
                int op = shiftDown ? 2 : 0;
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        FactoryMenu.BTN_CHEM_TARGET, lineIdx * 4 + op);
            });
            g.fill(ctrlX + 11, ctrlY, ctrlX + 46, ctrlY + 10, PANEL_DARK);
            TextFitSC.drawCentered(g, font, haveBuckets + "/" + tgt + " в", ctrlX + 28, ctrlY + 1, 34,
                    entry.on() ? TEXT_MAIN : TEXT_DIM);
            int maxBuckets = Math.max(1, menu.getTankCapacityMb() / 1000);
            drawMiniBtn(g, font, x, y, ctrlX + 47, ctrlY, 10, 10, "+", rx, ry, entry.on() && tgt < maxBuckets, () -> {
                int op = shiftDown ? 3 : 1;
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        FactoryMenu.BTN_CHEM_TARGET, lineIdx * 4 + op);
            });

            if (rx >= ctrlX - x && rx < ctrlX - x + 57 && ry >= ctrlY - y && ry < ctrlY - y + 10) {
                setTip(hover, LINE_NAMES[i] + ": " + formatNum(entry.haveMb()) + " / " + formatNum(tgt * 1000L) + " мБ",
                        "ЛКМ -/+ : шаг 1 ведро, с Shift: шаг 4 ведра");
            } else if (swOver) {
                setTip(hover, LINE_NAMES[i] + ": " + (entry.on() ? "Включена" : "Выключена"),
                        LINE_RECIPES[i]);
            }
        }

        // 8th card (bottom-right): Сводка цеха
        int sumX = sx + pad + cardW + gapX;
        int sumY = startY + 3 * (cardH + gapY);
        TextFitSC.draw(g, font, "Сводка цеха (HV)", sumX + 7, sumY + 3, cardW - 14, ACCENT_CYAN);
        int waterMb = getFluidAmount(menu, Fluids.WATER);
        int naohMb = getFluidAmountById(menu, "siliconage:naoh");
        int clMb = getFluidAmountById(menu, "siliconage:chlorine");
        int h2Mb = getFluidAmountById(menu, "siliconage:hydrogen");
        int f2Mb = getFluidAmountById(menu, "siliconage:fluorine");
        int oilMb = getFluidAmountById(menu, "siliconage:crude_oil");
        TextFitSC.draw(g, font, "Вода: " + formatNum(waterMb) + " мБ", sumX + 7, sumY + 14, cardW - 12,
                waterMb >= 1000 ? TEXT_MAIN : SOFT_AMBER);
        TextFitSC.draw(g, font, "Щёл:" + (naohMb / 1000) + "в Cl2:" + (clMb / 1000) + "в H2:" + (h2Mb / 1000) + "в",
                sumX + 7, sumY + 24, cardW - 12, TEXT_DIM);
        TextFitSC.draw(g, font, "В:" + menu.getStageCount(0) + " Э:" + menu.getStageCount(1)
                        + " Р:" + menu.getStageCount(2) + " Н:" + menu.getStageCount(3),
                sumX + 7, sumY + 34, cardW - 12, SOFT_GREEN);
        if (rx >= sumX - x && rx < sumX - x + cardW && ry >= sumY - y && ry < sumY - y + cardH) {
            setTip(hover, "Внутренние реагенты Химзавода",
                    "Водород: " + formatNum(h2Mb) + " мБ | Фтор: " + formatNum(f2Mb) + " мБ",
                    "Сырая нефть: " + formatNum(oilMb) + " мБ | Вода: " + formatNum(waterMb) + " мБ");
        }

        // Bottom full-width HV power balance footer
        var extra = menu.getChemExtra();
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
            boolean ok = extra.incomeEu() >= extra.needEu()
                    || menu.getEnergyStored() > menu.getMaxEnergyStored() * 0.90;
            pText = "Питание: " + formatNum(extra.needEu()) + " / " + formatNum(extra.incomeEu())
                    + " EU/t" + (ok ? " - хватает" : " - мало");
            pCol = ok ? SOFT_GREEN : SOFT_AMBER;
        }
        g.fill(sx + 8, footY + 5, sx + 12, footY + 9, pCol);
        TextFitSC.draw(g, font, pText, sx + 15, footY + 3, sw - 82, pCol);
        TextFitSC.drawRight(g, font, "7 линий | 10 баков", sx + sw - 8, footY + 3, 66, TEXT_DIM);
    }

    // ------------------------------------------------------------------ 2.5D Scheme for Fluid 0..6

    private void renderFluidScheme(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                   int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                   boolean shiftDown, AdvFactoryLinesViewSC.HoverSink hover) {
        int line = openLine;
        var entry = menu.getChemLine(line);
        int accent = LINE_COLORS[line];

        // Top bar: "< Все жидкости" + Fluid title + ON/OFF + Target -/+
        drawMiniBtn(g, font, x, y, sx + 4, sy + 4, 72, 14, "< Все жидкости", rx, ry, true, () -> {
            openLine = -1;
            zoomStage = -1;
        });
        TextFitSC.draw(g, font, LINE_NAMES[line], sx + 80, sy + 7, 82, accent);

        int swX = sx + sw - 92;
        int swY = sy + 5;
        boolean swOver = rx >= swX - x && rx < swX - x + 26 && ry >= swY - y && ry < swY - y + 12;
        g.fill(swX, swY, swX + 26, swY + 12, swOver ? TEXT_MAIN : 0xFF1A2630);
        g.fill(swX + 1, swY + 1, swX + 25, swY + 11, entry.on() ? 0xFF28703C : 0xFF39424B);
        TextFitSC.drawCentered(g, font, entry.on() ? "ВКЛ" : "ВЫКЛ", swX + 13, swY + 2, 24,
                entry.on() ? 0xFFE6FFF0 : 0xFFA2B0BA);
        hits.add(new Hit(swX - x, swY - y, 26, 12, () ->
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        FactoryMenu.BTN_TOGGLE_LINE, line), true));

        int maxBuckets = Math.max(1, menu.getTankCapacityMb() / 1000);
        int ctrlX = sx + sw - 62;
        drawMiniBtn(g, font, x, y, ctrlX, swY, 11, 12, "-", rx, ry, entry.on() && entry.targetBuckets() > 0, () ->
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        FactoryMenu.BTN_CHEM_TARGET, line * 4 + (shiftDown ? 2 : 0)));
        g.fill(ctrlX + 12, swY, ctrlX + 44, swY + 12, PANEL_DARK);
        TextFitSC.drawCentered(g, font, (entry.haveMb() / 1000) + "/" + entry.targetBuckets() + "в",
                ctrlX + 28, swY + 2, 30, TEXT_MAIN);
        drawMiniBtn(g, font, x, y, ctrlX + 45, swY, 11, 12, "+", rx, ry, entry.on() && entry.targetBuckets() < maxBuckets, () ->
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        FactoryMenu.BTN_CHEM_TARGET, line * 4 + (shiftDown ? 3 : 1)));

        // 2.5D Scheme canvas
        int bx = sx + 4;
        int by = sy + 22;
        int bw = sw - 8;
        int bh = 134;
        g.fill(bx, by, bx + bw, by + bh, CARD_BORDER);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, 0xFF0B1620);

        boolean powered = menu.isFormed() && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean working = powered && entry.stateCode() == BlockEntityFactoryControllerSC.C_WORK;

        int[] stages = switch (line) {
            case 0, 1 -> new int[]{0};       // Air Separator
            case 2 -> new int[]{1, 2, 3};    // Electrolyzer -> Chem Reactor -> Refinery
            default -> new int[]{1, 2};      // Electrolyzer -> Chem Reactor
        };

        int n = stages.length;
        int boxW = 62;
        int boxH = 56;
        int totalW = n * boxW + (n - 1) * 24;
        int startX = bx + (bw - totalW) / 2;
        int boxY = by + 34;

        // Reagent badge strip at top of canvas
        drawSchemeReagentBanner(g, font, menu, line, bx + 6, by + 6, bw - 12);

        // Connecting pipes between machines
        for (int i = 0; i < n - 1; i++) {
            int px0 = startX + i * (boxW + 24) + boxW;
            int px1 = px0 + 24;
            int py = boxY + boxH / 2 - 2;
            g.fill(px0, py, px1, py + 4, 0xFF284152);
            g.fill(px0, py + 1, px1, py + 3, working ? accent : 0xFF3A5A6E);
            if (working) {
                int dot = px0 + (((int) (anim * 2.2F) + i * 6) % Math.max(4, px1 - px0 - 3));
                g.fill(dot, py + 1, dot + 3, py + 3, 0xFFFFFFFF);
            }
        }

        // Batched 2.5D machine sprites in ONE contiguous enableBlend pass
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            for (int i = 0; i < n; i++) {
                int st = stages[i];
                int mx = startX + i * (boxW + 24);
                boolean installed = menu.getStageCount(st) > 0;
                boolean run = working && installed;
                if (installed) {
                    if (!powered) RenderSystem.setShaderColor(0.68F, 0.72F, 0.80F, 1.0F);
                    g.blit(Gui25DSceneSC.tex(STAGE_SCENES[st], run),
                            mx + 6, boxY + 4, 50, 36, 0.0F, 0.0F, 160, 112, 160, 112);
                    if (!powered) RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                }
            }
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }

        // Machine frames, counts, click-to-zoom hits
        for (int i = 0; i < n; i++) {
            final int st = stages[i];
            int mx = startX + i * (boxW + 24);
            int cnt = menu.getStageCount(st);
            boolean over = rx >= mx - x && rx < mx - x + boxW && ry >= boxY - y && ry < boxY - y + boxH;
            int brd = over ? ACCENT_CYAN : cnt > 0 ? CARD_BORDER : SOFT_RED;
            g.fill(mx, boxY, mx + boxW, boxY + 1, brd);
            g.fill(mx, boxY + boxH - 1, mx + boxW, boxY + boxH, brd);
            g.fill(mx, boxY, mx + 1, boxY + boxH, brd);
            g.fill(mx + boxW - 1, boxY, mx + boxW, boxY + boxH, brd);
            if (cnt == 0) {
                TextFitSC.drawCentered(g, font, "Нет", mx + boxW / 2, boxY + 18, boxW - 6, SOFT_RED);
            }
            TextFitSC.drawCentered(g, font, STAGE_SHORT[st] + " x" + cnt,
                    mx + boxW / 2, boxY + boxH - 12, boxW - 4, cnt > 0 ? TEXT_MAIN : SOFT_RED);
            hits.add(new Hit(mx - x, boxY - y, boxW, boxH, () -> zoomStage = st, true));
            if (over) {
                setTip(hover, STAGE_FULL[st] + " (x" + cnt + ")", "ЛКМ: крупный вид 2.5D");
            }
        }

        // Product & byproduct footer inside canvas
        String prodLine = switch (line) {
            case 0 -> "Выход: Кислород " + formatNum(entry.haveMb()) + " мБ (побочн.: Аргон)";
            case 1 -> "Выход: Аргон " + formatNum(entry.haveMb()) + " мБ (побочн.: Кислород)";
            case 2 -> "Выход: Фоторезист " + formatNum(entry.haveMb()) + " мБ + пластины полимера/PTFE";
            case 3 -> "Выход: Проявитель " + formatNum(entry.haveMb()) + " мБ (побочн.: Хлор)";
            case 4 -> "Выход: Плавиковая к-та " + formatNum(entry.haveMb()) + " мБ";
            case 5 -> "Выход: Газ BCl3 " + formatNum(entry.haveMb()) + " мБ (побочн.: Щёлочь)";
            default -> "Выход: Газ HCl " + formatNum(entry.haveMb()) + " мБ (побочн.: Щёлочь)";
        };
        TextFitSC.draw(g, font, prodLine, bx + 6, by + bh - 14, bw - 12, accent);

        // Recipe & status info box below canvas
        int iy = by + bh + 5;
        int ih = sy + sh - 5 - iy;
        g.fill(bx, iy, bx + bw, iy + ih, CARD_BORDER);
        g.fill(bx + 1, iy + 1, bx + bw - 1, iy + ih - 1, CARD_BG);
        TextFitSC.draw(g, font, "Статус: " + chemStateShort(entry.stateCode()), bx + 6, iy + 5, bw - 12,
                chemStateColor(entry.stateCode()));
        var wrapped = font.split(Component.literal(LINE_RECIPES[line]), bw - 12);
        for (int r = 0; r < Math.min(3, wrapped.size()); r++) {
            g.drawString(font, wrapped.get(r), bx + 6, iy + 17 + r * 10, TEXT_DIM, false);
        }
    }

    private void drawSchemeReagentBanner(GuiGraphics g, Font font, FactoryMenu menu, int line, int x, int y, int w) {
        g.fill(x, y, x + w, y + 18, 0xFF10202C);
        int waterMb = getFluidAmount(menu, Fluids.WATER);
        if (line == 0 || line == 1) {
            TextFitSC.draw(g, font, "Сырьё: атмосферный воздух (реагенты не требуются)", x + 6, y + 5, w - 12, TEXT_DIM);
            return;
        }
        ItemStack iconA = line == 2 ? coalStack : line == 4 ? lithiumStack : haliteStack;
        ItemStack iconB = line == 2 ? platinumStack : ItemStack.EMPTY;
        g.pose().pushPose();
        g.pose().translate(x + 3, y + 1, 0.0F);
        g.pose().scale(0.9F, 0.9F, 1.0F);
        g.renderItem(iconA, 0, 0);
        if (!iconB.isEmpty()) g.renderItem(iconB, 18, 0);
        g.pose().popPose();
        int tx = x + (iconB.isEmpty() ? 22 : 40);
        String req = switch (line) {
            case 2 -> "Сырьё: Уголь + Платина/Палладий + Вода (" + (waterMb / 1000) + "в)";
            case 3 -> "Сырьё: Галит + Вода (" + (waterMb / 1000) + "в)";
            case 4 -> "Сырьё: Литиевая пыль + Вода (" + (waterMb / 1000) + "в)";
            default -> "Сырьё: Галит + Вода (" + (waterMb / 1000) + "в)";
        };
        TextFitSC.draw(g, font, req, tx, y + 5, w - (tx - x) - 4, TEXT_MAIN);
    }

    // ------------------------------------------------------------------ 2.5D Machine Close-Up Zoom

    private void renderStageZoom(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                 int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                 AdvFactoryLinesViewSC.HoverSink hover) {
        int s = zoomStage;
        int cnt = menu.getStageCount(s);
        int prog = menu.getStageProgress(s);
        int queue = menu.getStageQueue(s);
        boolean powered = menu.isFormed() && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean run = powered && cnt > 0 && menu.isStageRunning(s);

        drawMiniBtn(g, font, x, y, sx + 4, sy + 4, 62, 14, "< К схеме", rx, ry, true, () -> zoomStage = -1);
        TextFitSC.drawCentered(g, font, STAGE_FULL[s], sx + sw / 2 + 12, sy + 7, sw - 90, ACCENT_CYAN);

        int vx = sx + 6;
        int vy = sy + 24;
        int vw = 128;
        int vh = 96;
        g.fill(vx - 1, vy - 1, vx + vw + 1, vy + vh + 1, CARD_BORDER);
        g.fill(vx, vy, vx + vw, vy + vh, 0xFF0C1822);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            if (!powered) RenderSystem.setShaderColor(0.68F, 0.72F, 0.80F, 1.0F);
            g.blit(Gui25DSceneSC.tex(STAGE_SCENES[s], run), vx + 8, vy + 8, 112, 80,
                    0.0F, 0.0F, 160, 112, 160, 112);
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }
        if (run) {
            Gui25DSceneSC.drawPulseAura(g, vx + vw / 2, vy + vh / 2, 22, anim, ACCENT_CYAN);
        }

        int rx0 = vx + vw + 6;
        int rw = sx + sw - 6 - rx0;
        g.fill(rx0, vy, rx0 + rw, vy + vh, CARD_BORDER);
        g.fill(rx0 + 1, vy + 1, rx0 + rw - 1, vy + vh - 1, CARD_BG);
        TextFitSC.draw(g, font, "Установлено: " + cnt, rx0 + 6, vy + 8, rw - 12, cnt > 0 ? SOFT_GREEN : SOFT_RED);
        TextFitSC.draw(g, font, "Статус: " + (cnt == 0 ? "Нет в цехе" : run ? "Работает" : "Ожидание"),
                rx0 + 6, vy + 22, rw - 12, cnt == 0 ? SOFT_RED : run ? SOFT_GREEN : TEXT_DIM);
        TextFitSC.draw(g, font, "В очереди: " + queue, rx0 + 6, vy + 36, rw - 12, TEXT_MAIN);
        TextFitSC.draw(g, font, "Прогресс: " + prog + "%", rx0 + 6, vy + 52, rw - 12, ACCENT_CYAN);
        g.fill(rx0 + 6, vy + 64, rx0 + rw - 6, vy + 72, PANEL_DARK);
        int fillW = Math.clamp((rw - 12) * prog / 100, 0, rw - 12);
        if (fillW > 0) g.fill(rx0 + 6, vy + 64, rx0 + 6 + fillW, vy + 72, ACCENT_CYAN);

        int ay = vy + vh + 8;
        int ah = sy + sh - 6 - ay;
        g.fill(vx - 1, ay - 1, sx + sw - 5, ay + ah + 1, CARD_BORDER);
        g.fill(vx, ay, sx + sw - 6, ay + ah, CARD_BG);
        TextFitSC.draw(g, font, "Рекомендация:", vx + 6, ay + 6, sw - 24, ACCENT_CYAN);
        String advice = cnt == 0
                ? "Поставьте " + STAGE_FULL[s].toLowerCase() + " внутрь корпуса 5x3x5, чтобы включить эту стадию."
                : "Машина подключена к общему банку из 10 жидкостей. Добавьте ускорители внутрь машины для ускорения.";
        var wrapped = font.split(Component.literal(advice), sw - 24);
        for (int r = 0; r < Math.min(3, wrapped.size()); r++) {
            g.drawString(font, wrapped.get(r), vx + 6, ay + 19 + r * 10, TEXT_MAIN, false);
        }
    }

    // ------------------------------------------------------------------ Helpers

    private void drawMiniBtn(GuiGraphics g, Font font, int x, int y, int bx, int by, int bw, int bh,
                             String label, int rx, int ry, boolean enabled, Runnable onClick) {
        boolean over = enabled && rx >= bx - x && rx < bx - x + bw && ry >= by - y && ry < by - y + bh;
        g.fill(bx, by, bx + bw, by + bh, !enabled ? 0xFF25323C : over ? ACCENT_CYAN : BTN_BORDER);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, !enabled ? 0xFF0E171F : over ? BTN_HOVER : BTN_BG);
        TextFitSC.drawCentered(g, font, label, bx + bw / 2, by + (bh - font.lineHeight) / 2,
                bw - 2, !enabled ? TEXT_DIM : over ? 0xFFFFFFFF : TEXT_MAIN);
        hits.add(new Hit(bx - x, by - y, bw, bh, onClick, enabled));
    }

    private static void setTip(AdvFactoryLinesViewSC.HoverSink hover, String... lines) {
        List<Component> out = new ArrayList<>(lines.length);
        for (int i = 0; i < lines.length; i++) {
            out.add(Component.literal(lines[i]).withStyle(i == 0 ? ChatFormatting.WHITE : ChatFormatting.GRAY));
        }
        hover.set(out);
    }

    private static int getFluidAmount(FactoryMenu menu, Fluid fluid) {
        for (SimpleFluidContent c : menu.getFluidSnapshot()) {
            if (!c.isEmpty() && c.getFluid() == fluid) return c.getAmount();
        }
        return 0;
    }

    private static int getFluidAmountById(FactoryMenu menu, String rlStr) {
        ResourceLocation rl = ResourceLocation.tryParse(rlStr);
        if (rl == null) return 0;
        Fluid f = BuiltInRegistries.FLUID.get(rl);
        return f == Fluids.EMPTY ? 0 : getFluidAmount(menu, f);
    }

    private static String chemStateShort(int code) {
        return switch (code) {
            case BlockEntityFactoryControllerSC.C_OFF -> "Выкл";
            case BlockEntityFactoryControllerSC.C_FULL -> "Полон";
            case BlockEntityFactoryControllerSC.C_STOPPED -> "Стоп";
            case BlockEntityFactoryControllerSC.C_NO_ENERGY -> "Нет EU";
            case BlockEntityFactoryControllerSC.C_PLATES -> "Пластины!";
            case BlockEntityFactoryControllerSC.C_LACKS -> "Не хватает";
            case BlockEntityFactoryControllerSC.C_QUEUE -> "В очереди";
            case BlockEntityFactoryControllerSC.C_WORK -> "Работает";
            default -> "Ожидание";
        };
    }

    private static int chemStateColor(int code) {
        return switch (code) {
            case BlockEntityFactoryControllerSC.C_WORK -> SOFT_GREEN;
            case BlockEntityFactoryControllerSC.C_FULL -> ACCENT_CYAN;
            case BlockEntityFactoryControllerSC.C_NO_ENERGY,
                 BlockEntityFactoryControllerSC.C_PLATES -> SOFT_RED;
            case BlockEntityFactoryControllerSC.C_LACKS -> SOFT_AMBER;
            default -> TEXT_DIM;
        };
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
