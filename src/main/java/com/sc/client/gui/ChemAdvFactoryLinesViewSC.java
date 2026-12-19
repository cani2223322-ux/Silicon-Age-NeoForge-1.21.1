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

/**
 * Improved Chemical Plant (CHEMISTRY_ADV, EV, 7x3..5x7) Variant 1 GUI:
 * Classic EV Holographic Registry (1.7.10 canon + emerald-cyan EV accents):
 * - Top 7 group filter pills: Все | Воздух | Вода | Кислоты | Нефть | Легир. | Металл.
 * - 7 scrollable rows (wheel + scrollbar) across all 22 substances:
 *   ON/OFF slider switch, colored fluid flask swatch, name, live status, N/M buckets bar,
 *   -/+ buttons (Shift x4), output mode toggle (Выдавать / Себе / Сливать), and "Схема".
 * - Clicking "Схема" opens an interactive 2.5D synthesis pipeline with batched animated pipes
 *   and clickable 2.5D zoom into all 4 machine types (Air Separator, Electrolyzer, Reactor, Refinery).
 * Pure GuiGraphics, batched g.drawManaged() fills, 0 GL11, 0 U+00D7, 100% Russian.
 */
final class ChemAdvFactoryLinesViewSC {

    private static final int ACCENT_EMERALD = 0xFF56D4A6;
    private static final int ACCENT_CYAN = 0xFF6CC8DE;
    private static final int SOFT_GREEN = 0xFF6ED48A;
    private static final int SOFT_AMBER = 0xFFE2B45E;
    private static final int SOFT_RED = 0xFFE06870;
    private static final int TEXT_MAIN = 0xFFE0EEF5;
    private static final int TEXT_DIM = 0xFF7B93A4;
    private static final int PANEL_DARK = 0xFF08121B;
    private static final int ROW_BG = 0xFF0C1A24;
    private static final int ROW_BG_ALT = 0xFF0A1620;
    private static final int ROW_BORDER = 0xFF213C4A;
    private static final int BTN_BG = 0xFF14242F;
    private static final int BTN_HOVER = 0xFF1D3545;
    private static final int BTN_BORDER = 0xFF395566;

    private static final int VISIBLE_ROWS = 7;

    private static final String[] GROUP_LABELS = {
            "Все", "Воздух", "Вода", "Кислоты", "Нефть", "Легир.", "Металл."
    };

    private static final String[] FLUID_NAMES = {
            "Кислород O2", "Аргон Ar", "Гелий He", "Криптон Kr",
            "Водород H2", "Щёлочь NaOH", "Хлор Cl2", "Тяж. вода D2O", "Дейтерий D2", "Фтор F2",
            "Соляная HCl", "Плавик. HF", "Проявитель",
            "Сырая нефть", "Дизель", "Фоторезист",
            "Фосфин PH3", "Газ BCl3", "Арсин AsH3",
            "Тетрахл. TiCl4", "Тетрахл. ZrCl4", "Трихлор. SiHCl3"
    };

    private static final String[] FLUID_SHORT = {
            "O2", "Ar", "He", "Kr",
            "H2", "NaOH", "Cl2", "D2O", "D2", "F2",
            "HCl", "HF", "Пров.",
            "Нефть", "Дизель", "Фот.",
            "PH3", "BCl3", "AsH3",
            "TiCl4", "ZrCl4", "SiHCl3"
    };

    private static final int[] FLUID_COLORS = {
            0xFF5CC4EA, 0xFFAA7EE8, 0xFFE8A47C, 0xFF8CE2EC,
            0xFF66BAEE, 0xFFD4E6F0, 0xFFB8DC4E, 0xFF3A72D8, 0xFF7ADAD8, 0xFFCCE86A,
            0xFFDEDB54, 0xFF9ED85A, 0xFFC87CE0,
            0xFF2C3238, 0xFFB67836, 0xFFA23E8E,
            0xFF66BE8A, 0xFFC9BA52, 0xFF8898A6,
            0xFFE2CA5A, 0xFFCED8DE, 0xFFC2DC82
    };

    private static final String[] FLUID_ABOUT = {
            "Разделитель воздуха -> O2 + Ar (без сырья).",
            "Разделитель воздуха -> Ar + O2 (без сырья).",
            "Разделитель воздуха: Вода -> Жидкий гелий + Криптон.",
            "Разделитель воздуха: Вода -> Криптон + Жидкий гелий.",
            "Электролизёр: Вода + Щёлочь (или Галит) -> H2 + O2.",
            "Электролизёр: Вода + Галит -> Щёлочь NaOH + Хлор Cl2.",
            "Электролизёр: Вода + Галит -> Хлор Cl2 + Щёлочь NaOH.",
            "Химреактор: Вода + Водород -> Тяжёлая вода D2O.",
            "Электролизёр: Тяжёлая вода D2O -> Дейтерий D2 + O2.",
            "Электролизёр: Вода + Литий -> Фтор F2.",
            "Химреактор: Хлор Cl2 + Водород H2 -> Соляная кислота HCl.",
            "Химреактор: Фтор F2 + Водород H2 -> Плавиковая кислота HF.",
            "Химреактор: Щёлочь NaOH + Вода -> Проявитель.",
            "Химреактор: Уголь (x4) + Водород H2 -> Сырая нефть.",
            "НПЗ: Нефть (+ Церий/Лантан для крекинга) -> Дизель + Резина.",
            "НПЗ: Нефть + Платина/Палладий (1 пыль = 4 цикла) -> Фоторезист + Пластины + PTFE.",
            "Химреактор: Неодим + Водород H2 -> Фосфин PH3.",
            "Химреактор: Галит + Хлор Cl2 -> Трихлорид бора BCl3.",
            "Химреактор: Мышьяк + Водород H2 -> Арсин AsH3.",
            "Химреактор: Титан/Ильменит + Углерод + Хлор -> TiCl4.",
            "Химреактор: Цирконий (x4) + Хлор Cl2 -> ZrCl4.",
            "Химреактор: Мет. кремний + HCl -> Трихлорсилан SiHCl3."
    };

    private static final String[] MODE_LABELS = {"Выдавать", "Себе", "Сливать"};
    private static final String[] MODE_HELPS = {
            "Выдавать: люки отдают всё сверх резерва цеха (2 ведра).",
            "Себе: вещество остаётся внутри цеха для зависимых цепочек.",
            "Сливать: выдаёт в люки, а излишек сверх цели уходит в Утилизатор."
    };

    private static final String[] STAGE_SHORT = {"Воздух", "Электролиз", "Реактор", "НПЗ"};
    private static final String[] STAGE_FULL = {
            "Разделитель воздуха", "Хлор-щёлочной электролизёр", "Химический реактор", "Нефтепереработка (НПЗ)"
    };
    private static final String[] STAGE_SCENES = {"air_separator", "chlor_alkali", "chem_reactor", "refinery"};

    private record Hit(int x, int y, int w, int h, Runnable onClick, boolean enabled) {
        boolean inside(int rx, int ry) {
            return enabled && rx >= x && rx < x + w && ry >= y && ry < y + h;
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    private int group = -1; // -1 = all, 0..5 = specific group
    private int scrollTop = 0;
    private int openLine = -1;  // -1 = list, 0..21 = 2.5D synthesis scheme
    private int zoomStage = -1; // -1 = scheme, 0..3 = 2.5D machine close-up

    void resetToList() {
        openLine = -1;
        zoomStage = -1;
    }

    private int[] visibleLineIndices() {
        if (group < 0 || group >= 6) {
            int[] all = new int[BlockEntityFactoryControllerSC.CHEM_ADV_LINES];
            for (int i = 0; i < all.length; i++) all[i] = i;
            return all;
        }
        int from = BlockEntityFactoryControllerSC.CHEM_ADV_GROUP_STARTS[group];
        int to = BlockEntityFactoryControllerSC.CHEM_ADV_GROUP_STARTS[group + 1];
        int[] arr = new int[to - from];
        for (int i = 0; i < arr.length; i++) arr[i] = from + i;
        return arr;
    }

    boolean mouseScrolled(double scrollY) {
        if (openLine >= 0 || zoomStage >= 0 || scrollY == 0.0D) return false;
        int[] lines = visibleLineIndices();
        int maxTop = Math.max(0, lines.length - VISIBLE_ROWS);
        scrollTop = Math.clamp(scrollTop + (scrollY < 0 ? 1 : -1), 0, maxTop);
        return true;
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

    void render(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                boolean shiftDown, AdvFactoryLinesViewSC.HoverSink hover) {
        hits.clear();

        if (zoomStage >= 0 && zoomStage < 4) {
            renderStageZoom(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, hover);
            return;
        }
        if (openLine >= 0 && openLine < BlockEntityFactoryControllerSC.CHEM_ADV_LINES) {
            renderLineScheme(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, shiftDown, hover);
            return;
        }
        renderVariant1List(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, shiftDown, hover);
    }

    // ------------------------------------------------------------------ Variant 1: Classic EV Holographic Registry

    private void renderVariant1List(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                    int sx, int sy, int sw, int sh, int rx, int ry,
                                    boolean shiftDown, AdvFactoryLinesViewSC.HoverSink hover) {
        int[] lines = visibleLineIndices();
        int maxTop = Math.max(0, lines.length - VISIBLE_ROWS);
        scrollTop = Math.clamp(scrollTop, 0, maxTop);

        int pad = 4;
        int groupY = sy + 4;
        int groupH = 12;
        int listY = sy + 20;
        int rowStep = 23;
        int rowH = 21;
        boolean hasScroll = lines.length > VISIBLE_ROWS;
        int listW = sw - pad * 2 - (hasScroll ? 6 : 0);
        int listX = sx + pad;

        // Precompute group button widths across full width
        int[] gWidths = {24, 38, 30, 44, 34, 38, 44};
        int gxStart = listX;
        int totalGW = 0;
        for (int w : gWidths) totalGW += w + 1;
        int extraPer = Math.max(0, (sw - pad * 2 - totalGW) / gWidths.length);

        // Pass 1: single batched drawManaged for group pills, all 7 rows, toggle switches, fluid swatches, fill bars & scrollbar
        g.drawManaged(() -> {
            int gx = gxStart;
            for (int gi = 0; gi < GROUP_LABELS.length; gi++) {
                int gw = gWidths[gi] + extraPer;
                boolean act = (gi - 1) == group;
                boolean ov = rx >= gx - x && rx < gx - x + gw && ry >= groupY - y && ry < groupY - y + groupH;
                g.fill(gx, groupY, gx + gw, groupY + groupH, act ? ACCENT_EMERALD : ov ? ACCENT_CYAN : BTN_BORDER);
                g.fill(gx + 1, groupY + 1, gx + gw - 1, groupY + groupH - 1, act ? 0xFF133A3E : ov ? BTN_HOVER : BTN_BG);
                gx += gw + 1;
            }

            int shownCount = Math.min(VISIBLE_ROWS, lines.length - scrollTop);
            for (int r = 0; r < shownCount; r++) {
                int l = lines[scrollTop + r];
                var e = menu.getChemAdvLine(l);
                int ryPos = listY + r * rowStep;
                boolean rowOv = rx >= listX - x && rx < listX - x + listW && ry >= ryPos - y && ry < ryPos - y + rowH;

                g.fill(listX, ryPos, listX + listW, ryPos + rowH, rowOv ? ACCENT_EMERALD : ROW_BORDER);
                g.fill(listX + 1, ryPos + 1, listX + listW - 1, ryPos + rowH - 1, r % 2 == 0 ? ROW_BG : ROW_BG_ALT);

                // Toggle slider (Variant 1 green/gray switch on left)
                int swX = listX + 4;
                int swY = ryPos + 6;
                g.fill(swX, swY, swX + 14, swY + 9, 0xFF0A141D);
                g.fill(swX + 1, swY + 1, swX + 13, swY + 8, e.on() ? 0xFF1A5236 : 0xFF28323B);
                int knobX = e.on() ? swX + 7 : swX + 2;
                g.fill(knobX, swY + 2, knobX + 5, swY + 7, e.on() ? SOFT_GREEN : 0xFF6B7D8C);

                // Colored fluid vial swatch
                int sqX = listX + 21;
                int sqY = ryPos + 4;
                int col = FLUID_COLORS[l];
                g.fill(sqX, sqY, sqX + 12, sqY + 13, 0xFF527284);
                g.fill(sqX + 1, sqY + 1, sqX + 11, sqY + 12, 0xFF101C26);
                g.fill(sqX + 2, sqY + 3, sqX + 10, sqY + 11, col);
                g.fill(sqX + 3, sqY + 4, sqX + 5, sqY + 6, 0x80FFFFFF);

                // Stock micro-bar under N/M text
                int barX = listX + 121;
                int barY = ryPos + 15;
                int barW = 36;
                g.fill(barX, barY, barX + barW, barY + 3, 0xFF162834);
                int goalMb = Math.max(1000, e.targetBuckets() * 1000);
                int fillW = Math.clamp((int) ((long) (barW - 2) * Math.min(e.haveMb(), goalMb) / goalMb), 0, barW - 2);
                if (fillW > 0) {
                    g.fill(barX + 1, barY + 1, barX + 1 + fillW, barY + 2, col);
                }

                // - / + buttons
                int minusX = listX + 160;
                int plusX = listX + 172;
                int btnY = ryPos + 4;
                boolean mOv = rx >= minusX - x && rx < minusX - x + 11 && ry >= btnY - y && ry < btnY - y + 13;
                boolean pOv = rx >= plusX - x && rx < plusX - x + 11 && ry >= btnY - y && ry < btnY - y + 13;
                g.fill(minusX, btnY, minusX + 11, btnY + 13, mOv ? ACCENT_CYAN : BTN_BORDER);
                g.fill(minusX + 1, btnY + 1, minusX + 10, btnY + 12, mOv ? BTN_HOVER : BTN_BG);
                g.fill(plusX, btnY, plusX + 11, btnY + 13, pOv ? ACCENT_CYAN : BTN_BORDER);
                g.fill(plusX + 1, btnY + 1, plusX + 10, btnY + 12, pOv ? BTN_HOVER : BTN_BG);

                // Output mode button (Выдавать / Себе / Сливать)
                int modeX = listX + 185;
                int modeW = 41;
                boolean mdOv = rx >= modeX - x && rx < modeX - x + modeW && ry >= btnY - y && ry < btnY - y + 13;
                int modeFill = switch (e.mode()) {
                    case BlockEntityFactoryControllerSC.CA_MODE_GIVE -> mdOv ? 0xFF1E4C36 : 0xFF153828;
                    case BlockEntityFactoryControllerSC.CA_MODE_OWN -> mdOv ? 0xFF1D4052 : 0xFF142E3D;
                    default -> mdOv ? 0xFF56381C : 0xFF3E2914;
                };
                int modeBord = switch (e.mode()) {
                    case BlockEntityFactoryControllerSC.CA_MODE_GIVE -> mdOv ? SOFT_GREEN : 0xFF367854;
                    case BlockEntityFactoryControllerSC.CA_MODE_OWN -> mdOv ? ACCENT_CYAN : 0xFF346880;
                    default -> mdOv ? SOFT_AMBER : 0xFF8C6232;
                };
                g.fill(modeX, btnY, modeX + modeW, btnY + 13, modeBord);
                g.fill(modeX + 1, btnY + 1, modeX + modeW - 1, btnY + 12, modeFill);

                // "Схема" button
                int schX = listX + 228;
                int schW = listX + listW - 3 - schX;
                boolean scOv = rx >= schX - x && rx < schX - x + schW && ry >= btnY - y && ry < btnY - y + 13;
                g.fill(schX, btnY, schX + schW, btnY + 13, scOv ? ACCENT_EMERALD : BTN_BORDER);
                g.fill(schX + 1, btnY + 1, schX + schW - 1, btnY + 12, scOv ? 0xFF193C3B : BTN_BG);
            }

            // Scrollbar track & thumb
            if (hasScroll) {
                int sbX = listX + listW + 2;
                int sbH = VISIBLE_ROWS * rowStep - 2;
                g.fill(sbX, listY, sbX + 3, listY + sbH, 0xFF142430);
                int thumbH = Math.max(16, sbH * VISIBLE_ROWS / lines.length);
                int thumbY = listY + (maxTop > 0 ? (sbH - thumbH) * scrollTop / maxTop : 0);
                g.fill(sbX, thumbY, sbX + 3, thumbY + thumbH, ACCENT_EMERALD);
            }

            // Footer telemetry strip
            int fy = sy + sh - 16;
            g.fill(listX, fy - 2, sx + sw - pad, fy - 1, ROW_BORDER);
            g.fill(listX, fy, sx + sw - pad, sy + sh - 3, PANEL_DARK);
        });

        // Pass 2: Crisp text, hover tooltips & hitboxes
        int gx = gxStart;
        for (int gi = 0; gi < GROUP_LABELS.length; gi++) {
            final int targetGroup = gi - 1;
            int gw = gWidths[gi] + extraPer;
            boolean act = targetGroup == group;
            TextFitSC.drawCentered(g, font, GROUP_LABELS[gi], gx + gw / 2, groupY + 2, gw - 2,
                    act ? 0xFFE8FFF6 : 0xFFB8CAD6);
            hits.add(new Hit(gx - x, groupY - y, gw, groupH, () -> {
                group = targetGroup;
                scrollTop = 0;
            }, true));
            gx += gw + 1;
        }

        var info = menu.getChemAdvInfo();
        int cap = Math.max(1, menu.getTankCapacityMb());
        int shownCount = Math.min(VISIBLE_ROWS, lines.length - scrollTop);
        for (int r = 0; r < shownCount; r++) {
            final int l = lines[scrollTop + r];
            var e = menu.getChemAdvLine(l);
            int ryPos = listY + r * rowStep;

            // Toggle hitbox
            int swX = listX + 4;
            int swY = ryPos + 4;
            hits.add(new Hit(swX - x, swY - y, 15, 13, () ->
                    SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                            FactoryMenu.BTN_TOGGLE_LINE, l), true));
            if (rx >= swX - x && rx < swX - x + 15 && ry >= swY - y && ry < swY - y + 13) {
                hover.set(tip(FLUID_NAMES[l] + ": " + (e.on() ? "ВКЛ" : "ВЫКЛ"), "ЛКМ: включить / выключить линию"));
            }

            // Fluid swatch tooltip
            int sqX = listX + 21;
            int sqY = ryPos + 4;
            if (rx >= sqX - x && rx < sqX - x + 12 && ry >= sqY - y && ry < sqY - y + 13) {
                hover.set(tip(FLUID_NAMES[l],
                        "В баке: " + formatNum(e.haveMb()) + " / " + formatNum(cap) + " мБ",
                        "Скорость: " + formatNum(e.rateMbMin()) + " мБ/мин"));
            }

            // Substance name
            TextFitSC.draw(g, font, FLUID_NAMES[l], listX + 36, ryPos + 3, 82, e.on() ? TEXT_MAIN : TEXT_DIM);
            // Status line below name (compact, clear!)
            String stText = stateText(e.stateCode());
            TextFitSC.draw(g, font, stText, listX + 36, ryPos + 12, 82, stateColor(e.stateCode()));
            if (rx >= listX + 36 - x && rx < listX + 118 - x && ry >= ryPos - y + 2 && ry < ryPos - y + rowH - 2) {
                hover.set(tip(FLUID_NAMES[l], FLUID_ABOUT[l],
                        "Статус: " + stText + " | Скорость: " + formatNum(e.rateMbMin()) + " мБ/мин"));
            }

            // Target buckets N/M вед.
            int haveBuckets = Math.min(e.targetBuckets(), (e.haveMb() + 500) / 1000);
            TextFitSC.drawCentered(g, font, haveBuckets + "/" + e.targetBuckets() + "в",
                    listX + 139, ryPos + 4, 38, e.on() ? TEXT_MAIN : TEXT_DIM);
            if (rx >= listX + 120 - x && rx < listX + 158 - x && ry >= ryPos - y + 2 && ry < ryPos - y + rowH - 2) {
                hover.set(tip("Целевой запас: " + e.targetBuckets() + " вед. (" + formatNum(e.targetBuckets() * 1000L) + " мБ)",
                        "В баке сейчас: " + formatNum(e.haveMb()) + " мБ"));
            }

            // - / + target buttons
            int minusX = listX + 160;
            int plusX = listX + 172;
            int btnY = ryPos + 4;
            TextFitSC.drawCentered(g, font, "-", minusX + 5, btnY + 2, 9, TEXT_MAIN);
            TextFitSC.drawCentered(g, font, "+", plusX + 5, btnY + 2, 9, TEXT_MAIN);
            hits.add(new Hit(minusX - x, btnY - y, 11, 13, () ->
                    SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                            FactoryMenu.BTN_CHEM_TARGET, l * 4 + (shiftDown ? 2 : 0)), true));
            hits.add(new Hit(plusX - x, btnY - y, 11, 13, () ->
                    SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                            FactoryMenu.BTN_CHEM_TARGET, l * 4 + (shiftDown ? 3 : 1)), true));
            if (rx >= minusX - x && rx < plusX + 11 - x && ry >= btnY - y && ry < btnY - y + 13) {
                hover.set(tip("Изменить целевой запас", "ЛКМ: +/- 1 ведро | Shift+ЛКМ: +/- 4 ведра"));
            }

            // Output mode button
            int modeX = listX + 185;
            int modeW = 41;
            int modeIdx = Math.clamp(e.mode(), 0, 2);
            TextFitSC.drawCentered(g, font, MODE_LABELS[modeIdx], modeX + modeW / 2, btnY + 2, modeW - 2, TEXT_MAIN);
            hits.add(new Hit(modeX - x, btnY - y, modeW, 13, () ->
                    SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                            FactoryMenu.BTN_CHEM_ADV_MODE, l), true));
            if (rx >= modeX - x && rx < modeX + modeW - x && ry >= btnY - y && ry < btnY - y + 13) {
                if (modeIdx == BlockEntityFactoryControllerSC.CA_MODE_SPILL && !info.hasDisposal()) {
                    hover.set(tip("Режим: " + MODE_LABELS[modeIdx], MODE_HELPS[modeIdx],
                            "Внимание: Утилизатор внутри цеха не найден — работает как Выдавать"));
                } else {
                    hover.set(tip("Режим: " + MODE_LABELS[modeIdx], MODE_HELPS[modeIdx], "ЛКМ: переключить режим"));
                }
            }

            // "Схема" button
            int schX = listX + 228;
            int schW = listX + listW - 3 - schX;
            TextFitSC.drawCentered(g, font, "Схема", schX + schW / 2, btnY + 2, schW - 2, ACCENT_EMERALD);
            hits.add(new Hit(schX - x, btnY - y, schW, 13, () -> {
                openLine = l;
                zoomStage = -1;
            }, true));
            if (rx >= schX - x && rx < schX + schW - x && ry >= btnY - y && ry < btnY - y + 13) {
                hover.set(tip("Открыть 2.5D-схему синтеза", FLUID_NAMES[l]));
            }
        }

        // Footer telemetry bar
        int fy = sy + sh - 13;
        boolean enough = info.incomeEu() >= info.needEu()
                || menu.getEnergyStored() > menu.getMaxEnergyStored() * 9L / 10L;
        String leftFoot = "Нужно: " + formatNum(info.needEu()) + " | Приход: " + formatNum(info.incomeEu()) + " EU/t";
        TextFitSC.draw(g, font, leftFoot, listX + 3, fy, 152, enough ? SOFT_GREEN : SOFT_AMBER);
        String rightFoot = "Pt:" + info.catalyst() + "/4 | Утиль:" + (info.hasDisposal() ? "Да" : "Нет");
        TextFitSC.drawRight(g, font, rightFoot, sx + sw - pad - 3, fy, 108,
                info.hasDisposal() ? ACCENT_CYAN : TEXT_DIM);
    }

    // ------------------------------------------------------------------ 2.5D Synthesis Scheme for Selected Substance

    private int[] schemeStagesFor(int line) {
        // stage 0=AIR, 1=CELL, 2=REACTOR, 3=REFINERY
        return switch (line) {
            case 0, 1, 2, 3 -> new int[]{0};
            case 4, 5, 6, 9 -> new int[]{1};
            case 7 -> new int[]{1, 2};          // H2 -> D2O
            case 8 -> new int[]{1, 2, 1};       // H2 -> D2O -> D2
            case 10, 11, 12, 13, 16, 17, 18, 19, 20 -> new int[]{1, 2}; // Electrolyzer -> Reactor
            case 14, 15 -> new int[]{1, 2, 3};  // H2 -> Oil -> Diesel / Photoresist
            case 21 -> new int[]{1, 2, 2};      // Cl2/H2 -> HCl -> SiHCl3
            default -> new int[]{2};
        };
    }

    private ItemStack[] schemeMaterialsFor(int line) {
        return switch (line) {
            case 5, 6, 10, 12, 17, 21 -> new ItemStack[]{item("siliconage:halite_ore", Items.QUARTZ)};
            case 9, 11 -> new ItemStack[]{item("siliconage:dust_lithium", Items.SUGAR)};
            case 13 -> new ItemStack[]{new ItemStack(Items.COAL)};
            case 14 -> new ItemStack[]{new ItemStack(Items.COAL), item("siliconage:dust_cerium", Items.GLOWSTONE_DUST)};
            case 15 -> new ItemStack[]{new ItemStack(Items.COAL), item("siliconage:dust_platinum", Items.GOLD_NUGGET)};
            case 16 -> new ItemStack[]{item("siliconage:dust_neodymium", Items.IRON_NUGGET)};
            case 18 -> new ItemStack[]{item("siliconage:dust_arsenic", Items.GUNPOWDER)};
            case 19 -> new ItemStack[]{item("siliconage:dust_titanium", Items.IRON_INGOT), item("siliconage:dust_carbon", Items.COAL)};
            case 20 -> new ItemStack[]{item("siliconage:dust_zirconium", Items.IRON_INGOT)};
            default -> new ItemStack[0];
        };
    }

    private static ItemStack item(String id, Item fallback) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
            return new ItemStack(BuiltInRegistries.ITEM.get(rl));
        }
        return new ItemStack(fallback);
    }

    private void renderLineScheme(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                  int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                  boolean shiftDown, AdvFactoryLinesViewSC.HoverSink hover) {
        final int l = openLine;
        var e = menu.getChemAdvLine(l);
        int cap = Math.max(1, menu.getTankCapacityMb());
        int[] stages = schemeStagesFor(l);
        ItemStack[] mats = schemeMaterialsFor(l);
        int col = FLUID_COLORS[l];

        // Top bar: "<- Все вещества" + title + mode toggle
        int backX = sx + 5;
        int backY = sy + 5;
        int backW = 76;
        int backH = 13;
        boolean backOv = rx >= backX - x && rx < backX - x + backW && ry >= backY - y && ry < backY - y + backH;

        int pipeX0 = sx + 8;
        int pipeY0 = sy + 24;
        int pipeW = sw - 16;
        int pipeH = 112;

        int n = stages.length;
        int nodeW = 42;
        int nodeH = 44;
        int spanX = n == 1 ? 0 : (n == 2 ? 78 : 66);
        int totalNodesW = nodeW + (n - 1) * spanX;
        int startX = pipeX0 + (pipeW - totalNodesW - 34) / 2 + 10;
        int nodeY = pipeY0 + 34;

        // Pass 1: batched background frames, connecting pipes & animated fluid pulses
        g.drawManaged(() -> {
            g.fill(backX, backY, backX + backW, backY + backH, backOv ? ACCENT_EMERALD : BTN_BORDER);
            g.fill(backX + 1, backY + 1, backX + backW - 1, backY + backH - 1, backOv ? BTN_HOVER : BTN_BG);

            g.fill(pipeX0, pipeY0, pipeX0 + pipeW, pipeY0 + pipeH, ROW_BORDER);
            g.fill(pipeX0 + 1, pipeY0 + 1, pipeX0 + pipeW - 1, pipeY0 + pipeH - 1, PANEL_DARK);

            int midY = nodeY + nodeH / 2;
            for (int i = 0; i < n; i++) {
                int nx = startX + i * spanX;
                int st = stages[i];
                boolean stRun = menu.isStageRunning(st);
                boolean ov = rx >= nx - x && rx < nx - x + nodeW && ry >= nodeY - y && ry < nodeY - y + nodeH;
                int border = ov ? ACCENT_EMERALD : (stRun ? SOFT_GREEN : ROW_BORDER);
                g.fill(nx, nodeY, nx + nodeW, nodeY + nodeH, border);
                g.fill(nx + 1, nodeY + 1, nx + nodeW - 1, nodeY + nodeH - 1, ROW_BG);

                // Progress bar at bottom of node card
                int prog = menu.getStageProgress(st);
                g.fill(nx + 2, nodeY + nodeH - 5, nx + nodeW - 2, nodeY + nodeH - 2, 0xFF142430);
                if (prog > 0) {
                    int pw = (nodeW - 4) * Math.clamp(prog, 0, 100) / 100;
                    g.fill(nx + 2, nodeY + nodeH - 5, nx + 2 + pw, nodeY + nodeH - 2, col);
                }

                // Pipe to next node or output tank
                int pxStart = nx + nodeW + 1;
                int pxEnd = (i + 1 < n) ? (startX + (i + 1) * spanX - 1) : (nx + nodeW + 24);
                g.fill(pxStart, midY - 3, pxEnd, midY + 3, 0xFF1A2C38);
                g.fill(pxStart, midY - 2, pxEnd, midY + 2, stRun ? col : 0xFF284252);
                if (stRun && pxEnd - pxStart > 6) {
                    int shift = ((int) (anim * 2.5F)) % 12;
                    for (int px = pxStart + shift; px < pxEnd - 3; px += 12) {
                        g.fill(px, midY - 1, px + 4, midY + 1, 0xCCFFFFFF);
                    }
                }
            }

            // Output tank badge on right
            int outX = startX + (n - 1) * spanX + nodeW + 24;
            g.fill(outX, nodeY + 4, outX + 24, nodeY + nodeH - 4, ACCENT_CYAN);
            g.fill(outX + 1, nodeY + 5, outX + 23, nodeY + nodeH - 5, 0xFF0E1B26);
            int goalMb = Math.max(1000, e.targetBuckets() * 1000);
            int fillH = Math.clamp((int) ((long) (nodeH - 12) * Math.min(e.haveMb(), goalMb) / goalMb), 0, nodeH - 12);
            if (fillH > 0) {
                g.fill(outX + 2, nodeY + nodeH - 6 - fillH, outX + 22, nodeY + nodeH - 6, col);
            }

            // Bottom recipe & control panel
            int botY = pipeY0 + pipeH + 4;
            g.fill(pipeX0, botY, pipeX0 + pipeW, sy + sh - 5, ROW_BORDER);
            g.fill(pipeX0 + 1, botY + 1, pipeX0 + pipeW - 1, sy + sh - 6, ROW_BG);
        });

        // Pass 2: 2.5D machine sprites (batched enableBlend)
        RenderSystem.enableBlend();
        for (int i = 0; i < n; i++) {
            int nx = startX + i * spanX;
            int st = stages[i];
            boolean on = menu.isStageRunning(st) && menu.isPowerOn();
            ResourceLocation sprite = Gui25DSceneSC.tex(STAGE_SCENES[st], on);
            g.blit(sprite, nx + 3, nodeY + 3, 36, 25, 0.0F, 0.0F, 160, 112, 160, 112);
        }
        RenderSystem.disableBlend();

        // Pass 3: material item icons on left + labels + hitboxes
        TextFitSC.drawCentered(g, font, "<- Все вещества", backX + backW / 2, backY + 2, backW - 4, TEXT_MAIN);
        hits.add(new Hit(backX - x, backY - y, backW, backH, () -> openLine = -1, true));

        TextFitSC.draw(g, font, FLUID_NAMES[l] + " | " + MODE_LABELS[Math.clamp(e.mode(), 0, 2)],
                backX + backW + 6, backY + 2, sw - backW - 16, ACCENT_EMERALD);

        for (int m = 0; m < mats.length; m++) {
            int mx = pipeX0 + 5;
            int my = pipeY0 + 14 + m * 22;
            GuiHoloSC.slot(g, mx, my, true);
            g.renderItem(mats[m], mx + 1, my + 1);
            if (rx >= mx - x && rx < mx - x + 18 && ry >= my - y && ry < my - y + 18) {
                hover.set(tip("Сырьё: " + mats[m].getHoverName().getString(), "Загружается на вкладке Склад"));
            }
        }

        for (int i = 0; i < n; i++) {
            final int st = stages[i];
            int nx = startX + i * spanX;
            int cnt = menu.getStageCount(st);
            TextFitSC.drawCentered(g, font, STAGE_SHORT[st], nx + nodeW / 2, nodeY + 30, nodeW - 2,
                    cnt > 0 ? TEXT_MAIN : SOFT_RED);
            TextFitSC.draw(g, font, "x" + cnt, nx + 2, nodeY + 2, 16, cnt > 0 ? ACCENT_CYAN : SOFT_RED);
            hits.add(new Hit(nx - x, nodeY - y, nodeW, nodeH, () -> zoomStage = st, true));
            if (rx >= nx - x && rx < nx - x + nodeW && ry >= nodeY - y && ry < nodeY - y + nodeH) {
                hover.set(tip(STAGE_FULL[st],
                        "Установлено внутри: " + cnt + " шт.",
                        "Прогресс: " + menu.getStageProgress(st) + "%",
                        "ЛКМ: открыть 2.5D-вид станка"));
            }
        }

        int outX = startX + (n - 1) * spanX + nodeW + 24;
        TextFitSC.drawCentered(g, font, FLUID_SHORT[l], outX + 12, nodeY - 6, 30, col);
        if (rx >= outX - x && rx < outX + 24 - x && ry >= nodeY - y + 4 && ry < nodeY + nodeH - 4 - y) {
            hover.set(tip(FLUID_NAMES[l],
                    formatNum(e.haveMb()) + " / " + formatNum(cap) + " мБ",
                    "Цель: " + e.targetBuckets() + " вед. | Скорость: " + formatNum(e.rateMbMin()) + " мБ/мин"));
        }

        int botY = pipeY0 + pipeH + 8;
        TextFitSC.draw(g, font, FLUID_ABOUT[l], pipeX0 + 6, botY, pipeW - 12, TEXT_MAIN);
        TextFitSC.draw(g, font, "Запас: " + formatNum(e.haveMb()) + " / " + formatNum(e.targetBuckets() * 1000L)
                        + " мБ | Скорость: " + formatNum(e.rateMbMin()) + " мБ/мин",
                pipeX0 + 6, botY + 13, pipeW - 12, ACCENT_CYAN);
        TextFitSC.draw(g, font, "Клик по станку выше — 2.5D-обзор и диагностика | Статус: " + stateText(e.stateCode()),
                pipeX0 + 6, botY + 26, pipeW - 12, stateColor(e.stateCode()));
    }

    // ------------------------------------------------------------------ 2.5D Machine Zoom View

    private void renderStageZoom(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                 int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                 AdvFactoryLinesViewSC.HoverSink hover) {
        int st = zoomStage;
        int cnt = menu.getStageCount(st);
        boolean run = menu.isStageRunning(st) && menu.isPowerOn();
        int prog = menu.getStageProgress(st);

        int backX = sx + 6;
        int backY = sy + 6;
        int backW = 68;
        int backH = 14;
        boolean backOv = rx >= backX - x && rx < backX - x + backW && ry >= backY - y && ry < backY - y + backH;

        int boxX = sx + 12;
        int boxY = sy + 28;
        int boxW = 112;
        int boxH = 104;

        g.drawManaged(() -> {
            g.fill(backX, backY, backX + backW, backY + backH, backOv ? ACCENT_EMERALD : BTN_BORDER);
            g.fill(backX + 1, backY + 1, backX + backW - 1, backY + backH - 1, backOv ? BTN_HOVER : BTN_BG);

            g.fill(boxX, boxY, boxX + boxW, boxY + boxH, run ? SOFT_GREEN : ROW_BORDER);
            g.fill(boxX + 1, boxY + 1, boxX + boxW - 1, boxY + boxH - 1, PANEL_DARK);

            int infoX = boxX + boxW + 8;
            int infoW = sx + sw - 12 - infoX;
            g.fill(infoX, boxY, infoX + infoW, boxY + boxH, ROW_BORDER);
            g.fill(infoX + 1, boxY + 1, infoX + infoW - 1, boxY + boxH - 1, ROW_BG);

            // Progress bar
            int pbX = infoX + 8;
            int pbY = boxY + 58;
            int pbW = infoW - 16;
            g.fill(pbX, pbY, pbX + pbW, pbY + 10, 0xFF142430);
            if (prog > 0) {
                g.fill(pbX + 1, pbY + 1, pbX + 1 + (pbW - 2) * Math.clamp(prog, 0, 100) / 100, pbY + 9, ACCENT_EMERALD);
            }
        });

        RenderSystem.enableBlend();
        ResourceLocation sprite = Gui25DSceneSC.tex(STAGE_SCENES[st], run);
        g.blit(sprite, boxX + 6, boxY + 14, 100, 70, 0.0F, 0.0F, 160, 112, 160, 112);
        RenderSystem.disableBlend();

        TextFitSC.drawCentered(g, font, "<- Схема", backX + backW / 2, backY + 3, backW - 4, TEXT_MAIN);
        hits.add(new Hit(backX - x, backY - y, backW, backH, () -> zoomStage = -1, true));
        TextFitSC.draw(g, font, STAGE_FULL[st], backX + backW + 8, backY + 3, sw - backW - 20, ACCENT_EMERALD);

        int infoX = boxX + boxW + 14;
        int infoW = sx + sw - 18 - infoX;
        TextFitSC.draw(g, font, "Установлено: " + cnt + " шт.", infoX, boxY + 10, infoW, cnt > 0 ? TEXT_MAIN : SOFT_RED);
        TextFitSC.draw(g, font, "Состояние: " + (cnt == 0 ? "Нет станка" : run ? "Работает" : "Простой"),
                infoX, boxY + 24, infoW, cnt == 0 ? SOFT_RED : run ? SOFT_GREEN : TEXT_DIM);
        TextFitSC.draw(g, font, "Прогресс цикла: " + prog + "%", infoX, boxY + 42, infoW, ACCENT_CYAN);
        TextFitSC.draw(g, font, "Параллельная работа:", infoX, boxY + 76, infoW, TEXT_DIM);
        TextFitSC.draw(g, font, "Все " + cnt + " станков работают независимо", infoX, boxY + 88, infoW, SOFT_GREEN);

        // Prev / Next machine switchers at bottom
        int navY = sy + sh - 22;
        int prevX = sx + 12;
        int nextX = sx + sw - 82;
        boolean pOv = rx >= prevX - x && rx < prevX + 70 - x && ry >= navY - y && ry < navY + 14 - y;
        boolean nOv = rx >= nextX - x && rx < nextX + 70 - x && ry >= navY - y && ry < navY + 14 - y;
        g.fill(prevX, navY, prevX + 70, navY + 14, pOv ? ACCENT_CYAN : BTN_BORDER);
        g.fill(prevX + 1, navY + 1, prevX + 69, navY + 13, pOv ? BTN_HOVER : BTN_BG);
        g.fill(nextX, navY, nextX + 70, navY + 14, nOv ? ACCENT_CYAN : BTN_BORDER);
        g.fill(nextX + 1, navY + 1, nextX + 69, navY + 13, nOv ? BTN_HOVER : BTN_BG);
        TextFitSC.drawCentered(g, font, "< Пред.", prevX + 35, navY + 3, 66, TEXT_MAIN);
        TextFitSC.drawCentered(g, font, "След. >", nextX + 35, navY + 3, 66, TEXT_MAIN);
        hits.add(new Hit(prevX - x, navY - y, 70, 14, () -> zoomStage = (zoomStage + 3) % 4, true));
        hits.add(new Hit(nextX - x, navY - y, 70, 14, () -> zoomStage = (zoomStage + 1) % 4, true));
    }

    // ------------------------------------------------------------------ Helpers

    private static String stateText(int code) {
        return switch (code & 255) {
            case BlockEntityFactoryControllerSC.C_OFF -> "Выкл.";
            case BlockEntityFactoryControllerSC.C_FULL -> "В норме";
            case BlockEntityFactoryControllerSC.C_WORK -> "Работает";
            case BlockEntityFactoryControllerSC.C_NO_ENERGY -> "Нет энерг.";
            case BlockEntityFactoryControllerSC.C_PLATES -> "Полон вых.";
            case BlockEntityFactoryControllerSC.C_LACKS -> "Нет сырья";
            case BlockEntityFactoryControllerSC.C_QUEUE -> "Очередь";
            case BlockEntityFactoryControllerSC.C_WAIT -> "Ждёт";
            default -> "Остан.";
        };
    }

    private static int stateColor(int code) {
        return switch (code & 255) {
            case BlockEntityFactoryControllerSC.C_WORK -> SOFT_GREEN;
            case BlockEntityFactoryControllerSC.C_OFF -> TEXT_DIM;
            case BlockEntityFactoryControllerSC.C_FULL, BlockEntityFactoryControllerSC.C_QUEUE -> ACCENT_CYAN;
            case BlockEntityFactoryControllerSC.C_STOPPED, BlockEntityFactoryControllerSC.C_WAIT,
                    BlockEntityFactoryControllerSC.C_PLATES -> SOFT_AMBER;
            default -> SOFT_RED;
        };
    }

    private static List<Component> tip(String... lines) {
        List<Component> out = new ArrayList<>(lines.length);
        for (int i = 0; i < lines.length; i++) {
            out.add(Component.literal(lines[i]).withStyle(i == 0 ? ChatFormatting.WHITE : ChatFormatting.GRAY));
        }
        return out;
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
