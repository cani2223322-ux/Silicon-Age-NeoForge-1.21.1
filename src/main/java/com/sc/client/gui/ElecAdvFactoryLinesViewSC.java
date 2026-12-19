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
 * Improved Electronics Plant (ELECTRONICS_ADV, EV, 7x3/4/5x7) Variant 1 GUI (1.7.10 Canon):
 * - Main "Линии" screen: 6 horizontal EV production rows (Кристаллы, Транзисторы, Чипы памяти,
 *   Контроллеры, HfO2-кристаллы, Процессоры) with pixel icon, LED, ВКЛ/ВЫКЛ toggle, шт/мин,
 *   - 0/N + order controls, "Схема" drilldown button, and bottom EU/t + Radiators bar.
 * - Line Scheme screen: 3-row 2.5D wafer-to-chip/EUV-processor pipeline (Row 1: Saw->Oxide->Coat->
 *   Stepper->Etch; Row 2 snake: Implant->Anneal->Sputter->Dice/EUV; Row 3: Rolling/Packager/Chem/Kiln)
 *   with live animated conveyor flow, progress bars, queue badges, and click-to-zoom.
 * - Machine Close-up Zoom: 2.5D animated view of any of the 13 installed machine types.
 * Pure GuiGraphics, batched g.drawManaged() fills, zero FPS drop, 100% Russian.
 */
final class ElecAdvFactoryLinesViewSC {

    private static final int ACCENT_CYAN = 0xFF72BED4;
    private static final int ACCENT_VIOLET = 0xFFA686E6;
    private static final int SOFT_GREEN = 0xFF72C98A;
    private static final int SOFT_AMBER = 0xFFDAB66E;
    private static final int SOFT_RED = 0xFFD96C75;
    private static final int TEXT_MAIN = 0xFFDCE8F0;
    private static final int TEXT_DIM = 0xFF7E94A4;
    private static final int PANEL_DARK = 0xFF0A141D;
    private static final int CARD_BG = 0xFF0E1B26;
    private static final int CARD_BORDER = 0xFF2B4150;
    private static final int BTN_BG = 0xFF15222C;
    private static final int BTN_HOVER = 0xFF1E3240;
    private static final int BTN_BORDER = 0xFF3E5261;

    private static final String[] LINE_NAMES = {
            "Кристаллы", "Транзисторы", "Чипы памяти",
            "Контроллеры", "HfO2-кристаллы", "Процессоры"
    };
    private static final String[] LINE_ABOUT = {
            "Кремниевые кристаллы (10 шт/пластина): 9 стадий чистой комнаты.",
            "Транзисторы: 1 кристалл + рамка 3-пин + компаунд в Упаковщике.",
            "Чипы памяти: 2 кристалла + рамка 16-пин + компаунд в Упаковщике.",
            "Контроллеры: 4 кристалла + рамка 40-пин + компаунд в Упаковщике.",
            "HfO2-кристаллы: кристалл + пыль гафния + O2 в Печи окисления.",
            "Процессоры: EUV-литограф (Криптон) + рамка 40 + керам. корпус."
    };
    private static final String[] PRODUCT_IDS = {
            "siliconage:silicon_material_die",
            "siliconage:silicon_material_transistor",
            "siliconage:silicon_material_memory_chip",
            "siliconage:silicon_material_controller",
            "siliconage:hfo2_die",
            "siliconage:silicon_material_processor"
    };

    private static final String[] KIND_GENITIVE = {
            "проволочной пилы", "печи окисления", "фоторезиста", "степпера",
            "ванны травления", "имплантера", "напылителя", "дисковой пилы",
            "прокатного стана", "химреактора", "упаковщика", "печи обжига", "EUV-литографа"
    };

    private static final String[] NODE_SHORT = {
            "Пила", "Окисл.", "Фотор.", "Степпер", "Травл.",
            "Имплант.", "Отжиг", "Напыл.", "Диск",
            "Прокат 3", "Прокат 16", "Прокат 40", "Компаунд",
            "Упаков.", "Упаков.", "Упаков.", "HfO2", "Обжиг", "Упаков.", "EUV"
    };
    private static final String[] NODE_FULL = {
            "Проволочная пила", "Печь окисления", "Нанесение фоторезиста", "Степпер EV",
            "Ванна травления", "Ионный имплантер", "Отжиг пластин (печь)", "Магнетронный напылитель",
            "Дисковая пила (10 крист.)",
            "Прокатный стан (рамка 3-пин)", "Прокатный стан (рамка 16-пин)", "Прокатный стан (рамка 40-пин)",
            "Химреактор (компаунд)",
            "Упаковщик (транзистор)", "Упаковщик (чип памяти)", "Упаковщик (контроллер)",
            "Печь окисления (HfO2-кристалл)", "Печь обжига (керам. корпус)",
            "Упаковщик (процессор)", "EUV-литограф (процессорная пластина)"
    };
    private static final String[] NODE_SCENES = {
            "wire_saw", "oxidation_furnace", "photoresist_coater", "stepper",
            "etching_bath", "ion_implanter", "oxidation_furnace", "sputterer", "dicing_saw",
            "rolling_machine", "rolling_machine", "rolling_machine", "chem_reactor",
            "packager", "packager", "packager", "oxidation_furnace", "kiln", "packager", "euv_lithograph"
    };
    private static final String[] NODE_REAGENTS = {
            "Вода (1 000 мБ) + Алмазная струна -> 8 пластин Si",
            "Кислород (50 мБ) -> 6 окисленных пластин (остаток поштучно)",
            "Фоторезист (50 мБ) -> пластина с резистом",
            "Аргон (50 мБ) + Фотомаска [ГРЕЕТСЯ: 2 радиатора]",
            "Проявитель (20 мБ) + HF (25 мБ)",
            "Допант BCl3 / PH3 / AsH3 (100 мБ) [ГРЕЕТСЯ: 2 радиатора]",
            "Термический отжиг в печи окисления (приоритет перед окислением)",
            "Аргон (30 мБ) + Мишень напыления (Cu/Al/W)",
            "Вода (1 000 мБ) + Алмазный диск -> 10 кристаллов (бонус EV)",
            "Медный слиток (1 шт) + Пресс-форма 3-пин -> рамка 3-пин",
            "Медный слиток (2 шт) + Пресс-форма 16-пин -> рамка 16-пин",
            "Медный слиток (3 шт) + Пресс-форма 40-пин -> рамка 40-пин",
            "Полимерная пластина + Пыль Al2O3 -> компаунд",
            "1 кристалл + рамка 3-пин + компаунд -> Транзистор",
            "2 кристалла + рамка 16-пин + компаунд -> Чип памяти",
            "4 кристалла + рамка 40-пин + компаунд -> Контроллер",
            "1 кристалл + Пыль гафния + O2 (100 мБ) -> HfO2-кристалл",
            "4 Пыли Al2O3 -> Керамический корпус",
            "Процессорная пластина + рамка 40-пин + керам. корпус -> Процессор",
            "Металлиз. пластина + EUV-маска + Криптон (250 мБ) -> Проц. пластина"
    };
    private static final String[] DOPANT_NAMES = {"Нет газа", "BCl3", "PH3", "AsH3"};

    private record Hit(int x, int y, int w, int h, Runnable onClick, boolean enabled) {
        boolean inside(int rx, int ry) {
            return enabled && rx >= x && rx < x + w && ry >= y && ry < y + h;
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    private final ItemStack[] productIcons = new ItemStack[6];
    private ItemStack ingotIcon = ItemStack.EMPTY;
    private ItemStack dieIcon = ItemStack.EMPTY;
    private ItemStack procWaferIcon = ItemStack.EMPTY;
    private ItemStack copperIcon = ItemStack.EMPTY;
    private ItemStack polymerIcon = ItemStack.EMPTY;
    private ItemStack aluminaIcon = ItemStack.EMPTY;
    private ItemStack hafniumIcon = ItemStack.EMPTY;
    private boolean iconsResolved;

    private int openLine = -1; // -1 = Variant 1 6-line list; 0..5 = 3-row scheme for that line
    private int zoomNode = -1; // -1 = scheme/list; 0..19 = 2.5D machine close-up zoom

    void resetToLines() {
        openLine = -1;
        zoomNode = -1;
    }

    private void ensureIcons() {
        if (iconsResolved) return;
        for (int i = 0; i < PRODUCT_IDS.length; i++) {
            productIcons[i] = itemOrFallback(PRODUCT_IDS[i], Items.QUARTZ);
        }
        ingotIcon = itemOrFallback("siliconage:silicon_material_si_ingot", Items.IRON_INGOT);
        dieIcon = productIcons[0];
        procWaferIcon = itemOrFallback("siliconage:silicon_material_processor_wafer", Items.AMETHYST_SHARD);
        copperIcon = itemOrFallback("siliconage:ingot_copper", Items.COPPER_INGOT);
        polymerIcon = itemOrFallback("siliconage:polymer_plate", Items.PAPER);
        aluminaIcon = itemOrFallback("siliconage:dust_aluminium_oxide", Items.SUGAR);
        hafniumIcon = itemOrFallback("siliconage:dust_hafnium", Items.GUNPOWDER);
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

        if (zoomNode >= 0 && zoomNode < BlockEntityFactoryControllerSC.EADV_NODES) {
            renderNodeZoom(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, hover);
            return;
        }
        if (openLine >= 0 && openLine < BlockEntityFactoryControllerSC.EADV_LINES) {
            renderLineScheme(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, hover);
            return;
        }
        renderVariant1LinesList(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, shiftDown, hover);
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

    // ------------------------------------------------------------------ Variant 1: 6-Line EV List

    private void renderVariant1LinesList(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                         int sx, int sy, int sw, int sh, int rx, int ry,
                                         boolean shiftDown, AdvFactoryLinesViewSC.HoverSink hover) {
        var info = menu.getElecAdvInfo();
        int rowX = sx + 5;
        int rowW = sw - 10;
        int rowH = 28;
        int rowStep = 30;
        int startY = sy + 6;
        int footerY = sy + sh - 22;

        // Pass 1: All card frames, status LEDs, toggle buttons, order boxes, scheme buttons & footer in ONE drawManaged batch!
        g.drawManaged(() -> {
            // Subtle violet-cyan EV accent hairline at top of screen
            g.fill(sx + 4, sy + 2, sx + sw - 4, sy + 3, ACCENT_VIOLET);

            for (int l = 0; l < BlockEntityFactoryControllerSC.EADV_LINES; l++) {
                var e = menu.getElecAdvLine(l);
                int ry0 = startY + l * rowStep;
                boolean rowOver = rx >= rowX - x && rx < rowX - x + rowW && ry >= ry0 - y && ry < ry0 - y + rowH;
                int brd = rowOver ? (l == 5 ? ACCENT_VIOLET : ACCENT_CYAN) : CARD_BORDER;
                g.fill(rowX, ry0, rowX + rowW, ry0 + rowH, brd);
                g.fill(rowX + 1, ry0 + 1, rowX + rowW - 1, ry0 + rowH - 1, e.on() ? CARD_BG : 0xFF0A131C);

                // Left accent stripe on active line
                int ledCol = lineColor(e);
                g.fill(rowX + 1, ry0 + 2, rowX + 3, ry0 + rowH - 2, ledCol);

                // Status LED dot
                int ledX = rowX + 86;
                int ledY = ry0 + 12;
                g.fill(ledX, ledY, ledX + 4, ledY + 4, ledCol);

                // Toggle button [ВКЛ / ВЫКЛ]
                int swX = rowX + 93;
                int swY = ry0 + 7;
                int swW = 28;
                int swH = 14;
                boolean swOver = rx >= swX - x && rx < swX - x + swW && ry >= swY - y && ry < swY - y + swH;
                g.fill(swX, swY, swX + swW, swY + swH, swOver ? TEXT_MAIN : BTN_BORDER);
                g.fill(swX + 1, swY + 1, swX + swW - 1, swY + swH - 1, e.on() ? 0xFF225C36 : 0xFF2A343E);

                // Order controls [-] [val] [+]
                int ordX = rowX + 162;
                int ordY = ry0 + 7;
                boolean mOver = rx >= ordX - x && rx < ordX - x + 11 && ry >= ordY - y && ry < ordY - y + 14;
                boolean pOver = rx >= ordX + 45 - x && rx < ordX + 56 - x && ry >= ordY - y && ry < ordY - y + 14;
                g.fill(ordX, ordY, ordX + 11, ordY + 14, mOver && e.order() > 0 ? ACCENT_CYAN : BTN_BORDER);
                g.fill(ordX + 1, ordY + 1, ordX + 10, ordY + 13, mOver && e.order() > 0 ? BTN_HOVER : BTN_BG);
                g.fill(ordX + 12, ordY, ordX + 44, ordY + 14, CARD_BORDER);
                g.fill(ordX + 13, ordY + 1, ordX + 43, ordY + 13, PANEL_DARK);
                g.fill(ordX + 45, ordY, ordX + 56, ordY + 14, pOver && e.on() ? ACCENT_CYAN : BTN_BORDER);
                g.fill(ordX + 46, ordY + 1, ordX + 55, ordY + 13, pOver && e.on() ? BTN_HOVER : BTN_BG);

                // Right [Схема] button
                int scX = rowX + rowW - 38;
                int scY = ry0 + 7;
                int scW = 35;
                int scH = 14;
                boolean scOver = rx >= scX - x && rx < scX - x + scW && ry >= scY - y && ry < scY - y + scH;
                int scBrd = scOver ? TEXT_MAIN : (l == 5 ? ACCENT_VIOLET : ACCENT_CYAN);
                g.fill(scX, scY, scX + scW, scY + scH, scBrd);
                g.fill(scX + 1, scY + 1, scX + scW - 1, scY + scH - 1, scOver ? 0xFF1F3B4D : 0xFF122634);
            }

            // Bottom EV power & radiators strip
            g.fill(rowX, footerY, rowX + rowW, footerY + 18, CARD_BORDER);
            g.fill(rowX + 1, footerY + 1, rowX + rowW - 1, footerY + 17, 0xFF0D1822);
        });

        // Pass 2: 6 item icons, crisp Russian labels, hover tooltips, and click hit regions
        for (int l = 0; l < BlockEntityFactoryControllerSC.EADV_LINES; l++) {
            final int lineIdx = l;
            var e = menu.getElecAdvLine(l);
            int ry0 = startY + l * rowStep;

            g.pose().pushPose();
            g.pose().translate(rowX + 6, ry0 + 6, 0.0F);
            g.renderItem(productIcons[l], 0, 0);
            g.pose().popPose();

            TextFitSC.draw(g, font, LINE_NAMES[l], rowX + 25, ry0 + 5, 59, e.on() ? TEXT_MAIN : TEXT_DIM);
            TextFitSC.draw(g, font, lineStateText(e), rowX + 25, ry0 + 16, 59, lineColor(e));

            int swX = rowX + 93;
            int swY = ry0 + 7;
            TextFitSC.drawCentered(g, font, e.on() ? "ВКЛ" : "ВЫКЛ", swX + 14, swY + 3, 26,
                    e.on() ? 0xFFE6FFF0 : 0xFFA2B0BA);
            hits.add(new Hit(swX - x, swY - y, 28, 14, () -> SCNetwork.sendButtonClick(
                    menu.containerId, menu.getMenuBlockPos(), FactoryMenu.BTN_TOGGLE_LINE, lineIdx), true));

            String rateStr = e.rate() > 0 ? e.rate() + "/м" : "-";
            TextFitSC.drawCentered(g, font, rateStr, rowX + 141, ry0 + 10, 36,
                    e.rate() > 0 ? SOFT_GREEN : TEXT_DIM);

            int ordX = rowX + 162;
            int ordY = ry0 + 7;
            TextFitSC.drawCentered(g, font, "-", ordX + 5, ordY + 3, 9,
                    e.on() && e.order() > 0 ? TEXT_MAIN : TEXT_DIM);
            String ordText = e.order() > 0 ? e.made() + "/" + e.order() : "-";
            TextFitSC.drawCentered(g, font, ordText, ordX + 28, ordY + 3, 30,
                    e.order() > 0 ? ACCENT_CYAN : TEXT_DIM);
            TextFitSC.drawCentered(g, font, "+", ordX + 50, ordY + 3, 9,
                    e.on() ? TEXT_MAIN : TEXT_DIM);

            hits.add(new Hit(ordX - x, ordY - y, 11, 14, () -> SCNetwork.sendButtonClick(
                    menu.containerId, menu.getMenuBlockPos(), FactoryMenu.BTN_LINE_ORDER,
                    lineIdx * 4 + (shiftDown ? 2 : 0)), e.on() && e.order() > 0));
            hits.add(new Hit(ordX + 45 - x, ordY - y, 11, 14, () -> SCNetwork.sendButtonClick(
                    menu.containerId, menu.getMenuBlockPos(), FactoryMenu.BTN_LINE_ORDER,
                    lineIdx * 4 + (shiftDown ? 3 : 1)), e.on()));

            int scX = rowX + rowW - 38;
            int scY = ry0 + 7;
            TextFitSC.drawCentered(g, font, "Схема", scX + 17, scY + 3, 33, TEXT_MAIN);
            hits.add(new Hit(scX - x, scY - y, 35, 14, () -> openLine = lineIdx, true));

            // Hover tooltips
            if (rx >= rowX - x + 4 && rx < swX - x && ry >= ry0 - y && ry < ry0 - y + rowH) {
                setTip(hover, LINE_NAMES[l] + " — " + lineStateText(e),
                        LINE_ABOUT[l],
                        e.order() > 0 ? "Заказ: " + e.made() + " / " + e.order() : "Заказ: без лимита (ЛКМ +/-16, Shift +/-64)");
            } else if (rx >= ordX - x && rx < ordX + 56 - x && ry >= ordY - y && ry < ordY - y + 14) {
                setTip(hover, "Заказ линии: " + (e.order() > 0 ? e.made() + "/" + e.order() : "не задан"),
                        "ЛКМ: +/-16 | Shift+ЛКМ: +/-64");
            } else if (rx >= scX - x && rx < scX + 35 - x && ry >= scY - y && ry < scY - y + 14) {
                setTip(hover, "Открыть 3-рядную схему линии", "Клик по любому станку откроет 2.5D-вид");
            }
        }

        // Bottom EV power & radiator bar
        int radHave = menu.getRadiatorCount();
        int radNeed = info.needRadiators();
        boolean radOk = radHave >= radNeed;
        TextFitSC.draw(g, font, "Нужно: " + info.needEu() + " | Приход: " + info.incomeEu() + " EU/t",
                rowX + 5, footerY + 5, 162, TEXT_MAIN);
        TextFitSC.drawRight(g, font, "Рад: " + radHave + "/" + radNeed,
                rowX + rowW - 5, footerY + 5, 84, radOk ? SOFT_GREEN : SOFT_AMBER);
        if (rx >= rowX - x && rx < rowX - x + rowW && ry >= footerY - y && ry < footerY - y + 18) {
            setTip(hover,
                    "Радиаторы охлаждения: " + radHave + " / " + radNeed + (radOk ? " (норма)" : " (перегрев!)"),
                    "На каждый Степпер EV и Ионный имплантер нужно 2 радиатора в оболочке",
                    "Газ имплантера: " + DOPANT_NAMES[Math.clamp(info.dopant(), 0, DOPANT_NAMES.length - 1)]
                            + " | Слитки Si: " + info.ingotsLeft() + " | Брак: " + info.lost());
        }
    }

    // ------------------------------------------------------------------ 3-Row Line Scheme (1.7.10 Canon)

    private int r12X(int sx, int n) {
        int col = n < 5 ? n : (n == BlockEntityFactoryControllerSC.EN_EUV ? 1 : (9 - n));
        return sx + 30 + col * 45;
    }

    private int r12Y(int sy, int n) {
        return n < 5 ? sy + 20 : sy + 72;
    }

    private int[] row3NodesFor(int line) {
        return switch (line) {
            case 1 -> new int[]{BlockEntityFactoryControllerSC.EN_FRAME3,
                    BlockEntityFactoryControllerSC.EN_PACK_TR, BlockEntityFactoryControllerSC.EN_COMPOUND};
            case 2 -> new int[]{BlockEntityFactoryControllerSC.EN_FRAME16,
                    BlockEntityFactoryControllerSC.EN_PACK_MEM, BlockEntityFactoryControllerSC.EN_COMPOUND};
            case 3 -> new int[]{BlockEntityFactoryControllerSC.EN_FRAME40,
                    BlockEntityFactoryControllerSC.EN_PACK_CTL, BlockEntityFactoryControllerSC.EN_COMPOUND};
            case 4 -> new int[]{BlockEntityFactoryControllerSC.EN_HFO2};
            case 5 -> new int[]{BlockEntityFactoryControllerSC.EN_FRAME40,
                    BlockEntityFactoryControllerSC.EN_PACK_CPU, BlockEntityFactoryControllerSC.EN_CERAMIC};
            default -> new int[0];
        };
    }

    private void renderLineScheme(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                  int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                  AdvFactoryLinesViewSC.HoverSink hover) {
        int l = openLine;
        var lineEntry = menu.getElecAdvLine(l);
        var info = menu.getElecAdvInfo();
        boolean powered = menu.isFormed() && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean working = menu.getStatusCode() == BlockEntityFactoryControllerSC.STATUS_WORKING;
        boolean cpu = l == BlockEntityFactoryControllerSC.EADV_PROCESSOR;

        int boxW = 38;
        int boxH = 40;
        int[] r12Nodes = {0, 1, 2, 3, 4, 5, 6, 7, cpu ? BlockEntityFactoryControllerSC.EN_EUV : 8};
        int[] r3Nodes = row3NodesFor(l);
        int r3Y = sy + 128;

        int backX = sx + 5;
        int backY = sy + 4;
        boolean backOver = rx >= backX - x && rx < backX - x + 64 && ry >= backY - y && ry < backY - y + 13;

        // Pass 1: header, pipes, animated flow dots, all 9..12 node frames + progress bars in ONE drawManaged batch!
        g.drawManaged(() -> {
            g.fill(backX, backY, backX + 64, backY + 13, backOver ? ACCENT_CYAN : BTN_BORDER);
            g.fill(backX + 1, backY + 1, backX + 63, backY + 12, backOver ? BTN_HOVER : BTN_BG);

            int r1Mid = r12Y(sy, 0) + 16;
            int r2Mid = r12Y(sy, 5) + 16;
            int r3Mid = r3Y + 16;
            int pipeCol = working ? ACCENT_CYAN : 0xFF335162;
            int euvCol = working ? ACCENT_VIOLET : 0xFF473766;

            // Source -> Node 0
            g.fill(sx + 22, r1Mid, r12X(sx, 0), r1Mid + 2, pipeCol);
            // Row 1 pipes (0->1->2->3->4)
            for (int n = 0; n < 4; n++) {
                int px0 = r12X(sx, n) + boxW;
                int px1 = r12X(sx, n + 1);
                g.fill(px0, r1Mid, px1, r1Mid + 2, pipeCol);
                if (working) {
                    int dot = px0 + (((int) (anim * 1.8F) + n * 2) % Math.max(2, px1 - px0 - 1));
                    g.fill(dot, r1Mid, dot + 2, r1Mid + 2, 0xFFFFFFFF);
                }
            }
            // S-bend right (Node 4 -> Node 5)
            int bendX = r12X(sx, 4) + boxW + 4;
            g.fill(r12X(sx, 4) + boxW, r1Mid, bendX + 2, r1Mid + 2, pipeCol);
            g.fill(bendX, r1Mid, bendX + 2, r2Mid + 2, pipeCol);
            g.fill(r12X(sx, 5) + boxW, r2Mid, bendX + 2, r2Mid + 2, pipeCol);
            // Row 2 pipes (5->6->7->8/EUV, right to left)
            for (int i = 5; i < 8; i++) {
                int nCur = r12Nodes[i];
                int nNext = r12Nodes[i + 1];
                int px0 = r12X(sx, nNext) + boxW;
                int px1 = r12X(sx, nCur);
                int col = (cpu && i == 7) ? euvCol : pipeCol;
                g.fill(px0, r2Mid, px1, r2Mid + 2, col);
                if (working) {
                    int span = Math.max(2, px1 - px0 - 1);
                    int dot = px1 - 2 - (((int) (anim * 1.8F) + i * 2) % span);
                    g.fill(dot, r2Mid, dot + 2, r2Mid + 2, 0xFFFFFFFF);
                }
            }
            // Output of Row 2 -> Die / Processor wafer icon
            int r2End = r12X(sx, r12Nodes[8]);
            g.fill(sx + 52, r2Mid, r2End, r2Mid + 2, cpu ? euvCol : (working ? SOFT_GREEN : 0xFF335162));

            // Row 3 connectors (if line != 0)
            if (r3Nodes.length == 3) {
                int cX = sx + 114; // Center Packager
                int lX = sx + 48;  // Left Rolling Machine
                int rX = sx + 180; // Right Chem Reactor or Kiln
                // Vertical drop from Row 2 intermediate icon down to Row 3 Packager
                g.fill(sx + 40, r2Mid + 10, sx + 42, r3Y - 6, pipeCol);
                g.fill(sx + 40, r3Y - 6, cX + boxW / 2 + 1, r3Y - 4, pipeCol);
                g.fill(cX + boxW / 2 - 1, r3Y - 6, cX + boxW / 2 + 1, r3Y, pipeCol);
                // Copper -> Rolling -> Packager
                g.fill(sx + 24, r3Mid, lX, r3Mid + 2, pipeCol);
                g.fill(lX + boxW, r3Mid, cX, r3Mid + 2, pipeCol);
                // Packager <- Chem/Kiln <- Feedstocks
                g.fill(cX + boxW, r3Mid, rX, r3Mid + 2, pipeCol);
                g.fill(rX + boxW, r3Mid, rX + boxW + 14, r3Mid + 2, pipeCol);
            } else if (r3Nodes.length == 1) {
                // HfO2 Oxidation Furnace
                int cX = sx + 114;
                g.fill(sx + 40, r2Mid + 10, sx + 42, r3Y - 6, pipeCol);
                g.fill(sx + 40, r3Y - 6, cX + boxW / 2 + 1, r3Y - 4, pipeCol);
                g.fill(cX + boxW / 2 - 1, r3Y - 6, cX + boxW / 2 + 1, r3Y, pipeCol);
                g.fill(cX + boxW, r3Mid, cX + boxW + 18, r3Mid + 2, pipeCol);
            }

            // Draw Row 1 & Row 2 node boxes
            for (int n : r12Nodes) {
                drawNodeBox(g, menu, info, x, y, r12X(sx, n), r12Y(sy, n), boxW, boxH, n, rx, ry);
            }
            // Draw Row 3 node boxes
            if (r3Nodes.length == 3) {
                drawNodeBox(g, menu, info, x, y, sx + 48, r3Y, boxW, boxH, r3Nodes[0], rx, ry);
                drawNodeBox(g, menu, info, x, y, sx + 114, r3Y, boxW, boxH, r3Nodes[1], rx, ry);
                drawNodeBox(g, menu, info, x, y, sx + 180, r3Y, boxW, boxH, r3Nodes[2], rx, ry);
            } else if (r3Nodes.length == 1) {
                drawNodeBox(g, menu, info, x, y, sx + 114, r3Y, boxW, boxH, r3Nodes[0], rx, ry);
            }

            // Bottom summary bar
            int fy = sy + sh - 20;
            g.fill(sx + 4, fy, sx + sw - 4, fy + 16, CARD_BORDER);
            g.fill(sx + 5, fy + 1, sx + sw - 5, fy + 15, CARD_BG);
        });

        // Pass 2: ALL 2.5D machine sprites in ONE contiguous enableBlend() pass
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            for (int n : r12Nodes) {
                blitNodeSprite(g, menu, r12X(sx, n), r12Y(sy, n), n, powered, working);
            }
            if (r3Nodes.length == 3) {
                blitNodeSprite(g, menu, sx + 48, r3Y, r3Nodes[0], powered, working);
                blitNodeSprite(g, menu, sx + 114, r3Y, r3Nodes[1], powered, working);
                blitNodeSprite(g, menu, sx + 180, r3Y, r3Nodes[2], powered, working);
            } else if (r3Nodes.length == 1) {
                blitNodeSprite(g, menu, sx + 114, r3Y, r3Nodes[0], powered, working);
            }
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }

        // Pass 3: Header, labels, item icons, click hits, tooltips
        TextFitSC.drawCentered(g, font, "<- Линии", backX + 32, backY + 3, 60, TEXT_MAIN);
        hits.add(new Hit(backX - x, backY - y, 64, 13, () -> openLine = -1, true));
        TextFitSC.draw(g, font, LINE_NAMES[l], backX + 68, backY + 3, 108, l == 5 ? ACCENT_VIOLET : ACCENT_CYAN);
        String rateLbl = lineEntry.rate() > 0 ? lineEntry.rate() + " шт/м" : lineStateText(lineEntry);
        TextFitSC.drawRight(g, font, rateLbl, sx + sw - 6, backY + 3, 76, lineColor(lineEntry));

        // Si ingot source icon
        renderSmallItem(g, ingotIcon, sx + 7, r12Y(sy, 0) + 10);
        // Row 2 output icon (Die or Processor wafer)
        renderSmallItem(g, cpu ? procWaferIcon : dieIcon, sx + 34, r12Y(sy, 5) + 10);

        // Row 3 feedstock & product icons
        if (r3Nodes.length == 3) {
            renderSmallItem(g, copperIcon, sx + 8, r3Y + 10);
            if (cpu) {
                renderSmallItem(g, aluminaIcon, sx + 234, r3Y + 10);
            } else {
                renderSmallItem(g, polymerIcon, sx + 230, r3Y + 2);
                renderSmallItem(g, aluminaIcon, sx + 230, r3Y + 20);
            }
        } else if (r3Nodes.length == 1) {
            renderSmallItem(g, hafniumIcon, sx + 174, r3Y + 10);
        }

        for (int n : r12Nodes) {
            decorateNodeOverlay(g, font, menu, info, x, y, r12X(sx, n), r12Y(sy, n), boxW, boxH, n, rx, ry, hover);
        }
        if (r3Nodes.length == 3) {
            decorateNodeOverlay(g, font, menu, info, x, y, sx + 48, r3Y, boxW, boxH, r3Nodes[0], rx, ry, hover);
            decorateNodeOverlay(g, font, menu, info, x, y, sx + 114, r3Y, boxW, boxH, r3Nodes[1], rx, ry, hover);
            decorateNodeOverlay(g, font, menu, info, x, y, sx + 180, r3Y, boxW, boxH, r3Nodes[2], rx, ry, hover);
        } else if (r3Nodes.length == 1) {
            decorateNodeOverlay(g, font, menu, info, x, y, sx + 114, r3Y, boxW, boxH, r3Nodes[0], rx, ry, hover);
        }

        // Bottom output product icon + summary
        int fy = sy + sh - 20;
        renderSmallItem(g, productIcons[l], sx + 7, fy);
        int radHave = menu.getRadiatorCount();
        int radNeed = info.needRadiators();
        TextFitSC.draw(g, font, "Выход: " + LINE_NAMES[l] + " | Клик по станку — 2.5D",
                sx + 26, fy + 4, 166, TEXT_DIM);
        TextFitSC.drawRight(g, font, "Рад: " + radHave + "/" + radNeed,
                sx + sw - 7, fy + 4, 68, radHave >= radNeed ? SOFT_GREEN : SOFT_AMBER);
    }

    private void drawNodeBox(GuiGraphics g, FactoryMenu menu, FactoryMenu.ElecAdvInfo info,
                             int x, int y, int nx, int ny, int boxW, int boxH, int n, int rx, int ry) {
        var ne = menu.getElecAdvNode(n);
        boolean over = rx >= nx - x && rx < nx - x + boxW && ry >= ny - y && ry < ny - y + boxH;
        boolean hot = (n == 3 || n == 5)
                && (info.hotMask() & (1 << BlockEntityFactoryControllerSC.EADV_NODE_KIND[n])) != 0;
        int brd = over ? (n == BlockEntityFactoryControllerSC.EN_EUV ? ACCENT_VIOLET : ACCENT_CYAN)
                : ne.count() == 0 ? SOFT_RED : hot ? SOFT_AMBER : CARD_BORDER;
        g.fill(nx, ny, nx + boxW, ny + boxH, brd);
        g.fill(nx + 1, ny + 1, nx + boxW - 1, ny + boxH - 1, ne.running() ? 0xFF122634 : CARD_BG);
        if (ne.progress() > 0) {
            int pw = Math.clamp((boxW - 4) * ne.progress() / 100, 0, boxW - 4);
            g.fill(nx + 2, ny + boxH - 3, nx + 2 + pw, ny + boxH - 1,
                    n == BlockEntityFactoryControllerSC.EN_EUV ? ACCENT_VIOLET : ACCENT_CYAN);
        }
        if (n == 3 || n == 5) {
            g.fill(nx + boxW - 5, ny + 2, nx + boxW - 2, ny + 5, hot ? SOFT_RED : SOFT_GREEN);
        }
    }

    private void blitNodeSprite(GuiGraphics g, FactoryMenu menu, int nx, int ny,
                                int n, boolean powered, boolean working) {
        var ne = menu.getElecAdvNode(n);
        if (ne.count() <= 0) return;
        boolean run = powered && (ne.running() || working);
        if (!powered) RenderSystem.setShaderColor(0.68F, 0.72F, 0.80F, 1.0F);
        g.blit(Gui25DSceneSC.tex(NODE_SCENES[n], run),
                nx + 3, ny + 2, 32, 22, 0.0F, 0.0F, 160, 128, 160, 128);
        if (!powered) RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void decorateNodeOverlay(GuiGraphics g, Font font, FactoryMenu menu, FactoryMenu.ElecAdvInfo info,
                                     int x, int y, int nx, int ny, int boxW, int boxH, int n,
                                     int rx, int ry, AdvFactoryLinesViewSC.HoverSink hover) {
        var ne = menu.getElecAdvNode(n);
        if (ne.count() <= 0) {
            TextFitSC.drawCentered(g, font, "НЕТ", nx + boxW / 2, ny + 10, boxW - 4, SOFT_RED);
        } else {
            TextFitSC.draw(g, font, "x" + ne.count(), nx + 2, ny + 2, 16, TEXT_DIM);
            if (ne.queue() > 0) {
                TextFitSC.drawRight(g, font, String.valueOf(ne.queue()), nx + boxW - 2, ny + 2, 18, SOFT_AMBER);
            }
        }
        TextFitSC.drawCentered(g, font, NODE_SHORT[n], nx + boxW / 2, ny + boxH - 12, boxW - 2,
                ne.running() ? TEXT_MAIN : TEXT_DIM);

        final int nodeIdx = n;
        hits.add(new Hit(nx - x, ny - y, boxW, boxH, () -> zoomNode = nodeIdx, true));
        if (rx >= nx - x && rx < nx - x + boxW && ry >= ny - y && ry < ny - y + boxH) {
            boolean hot = (n == 3 || n == 5)
                    && (info.hotMask() & (1 << BlockEntityFactoryControllerSC.EADV_NODE_KIND[n])) != 0;
            setTip(hover,
                    NODE_FULL[n] + " (установлено: " + ne.count() + ")",
                    NODE_REAGENTS[n],
                    "Очередь: " + ne.queue() + " | Прогресс: " + ne.progress() + "%" + (hot ? " | ПЕРЕГРЕВ!" : ""),
                    "Клик: открыть 2.5D-вид станка");
        }
    }

    // ------------------------------------------------------------------ 2.5D Machine Close-Up Zoom

    private void renderNodeZoom(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                AdvFactoryLinesViewSC.HoverSink hover) {
        int n = zoomNode;
        var ne = menu.getElecAdvNode(n);
        var info = menu.getElecAdvInfo();
        boolean powered = menu.isFormed() && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean run = powered && ne.running();
        boolean hot = (n == 3 || n == 5)
                && (info.hotMask() & (1 << BlockEntityFactoryControllerSC.EADV_NODE_KIND[n])) != 0;

        int backX = sx + 6;
        int backY = sy + 6;
        boolean backOver = rx >= backX - x && rx < backX - x + 68 && ry >= backY - y && ry < backY - y + 14;
        int sceneX = sx + (sw - 144) / 2;
        int sceneY = sy + 26;
        int barX = sx + 14;
        int barY = sy + 146;
        int barW = sw - 28;

        g.drawManaged(() -> {
            g.fill(backX, backY, backX + 68, backY + 14, backOver ? ACCENT_CYAN : BTN_BORDER);
            g.fill(backX + 1, backY + 1, backX + 67, backY + 13, backOver ? BTN_HOVER : BTN_BG);

            g.fill(sceneX - 2, sceneY - 2, sceneX + 146, sceneY + 116, CARD_BORDER);
            g.fill(sceneX - 1, sceneY - 1, sceneX + 145, sceneY + 115, PANEL_DARK);

            g.fill(barX, barY, barX + barW, barY + 10, CARD_BORDER);
            g.fill(barX + 1, barY + 1, barX + barW - 1, barY + 9, PANEL_DARK);
            int pw = Math.clamp((barW - 2) * ne.progress() / 100, 0, barW - 2);
            if (pw > 0) {
                g.fill(barX + 1, barY + 1, barX + 1 + pw, barY + 9,
                        n == BlockEntityFactoryControllerSC.EN_EUV ? ACCENT_VIOLET : ACCENT_CYAN);
            }
        });

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            if (!powered) RenderSystem.setShaderColor(0.68F, 0.72F, 0.80F, 1.0F);
            g.blit(Gui25DSceneSC.tex(NODE_SCENES[n], run),
                    sceneX, sceneY, 144, 114, 0.0F, 0.0F, 160, 128, 160, 128);
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }

        TextFitSC.drawCentered(g, font, "<- К схеме", backX + 34, backY + 3, 64, TEXT_MAIN);
        hits.add(new Hit(backX - x, backY - y, 68, 14, () -> zoomNode = -1, true));
        TextFitSC.draw(g, font, NODE_FULL[n], backX + 74, backY + 3, sw - 84, ACCENT_CYAN);

        TextFitSC.draw(g, font, "Станки: " + ne.count() + " | Очередь: " + ne.queue()
                + " | Прогресс: " + ne.progress() + "%", barX, barY + 14, barW, TEXT_MAIN);
        TextFitSC.draw(g, font, NODE_REAGENTS[n], barX, barY + 28, barW, TEXT_DIM);
        if (hot) {
            TextFitSC.draw(g, font, "Перегрев! Установите радиаторы: "
                    + menu.getRadiatorCount() + "/" + info.needRadiators(), barX, barY + 42, barW, SOFT_RED);
        } else {
            TextFitSC.draw(g, font, "Чистая комната EV: брак снижен в 2 раза | 10 крист./пласт.",
                    barX, barY + 42, barW, SOFT_GREEN);
        }
    }

    private static void renderSmallItem(GuiGraphics g, ItemStack stack, int ix, int iy) {
        g.pose().pushPose();
        g.pose().translate(ix, iy, 0.0F);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    private static String lineStateText(FactoryMenu.AdvLineEntry e) {
        int code = e.stateCode() & 0xFF;
        int extra = e.stateCode() >> 8;
        return switch (code) {
            case BlockEntityFactoryControllerSC.L_OFF -> "Выкл";
            case BlockEntityFactoryControllerSC.L_DONE -> "Готово";
            case BlockEntityFactoryControllerSC.L_WORK -> "Работает";
            case BlockEntityFactoryControllerSC.L_NO_ENERGY -> "Нет EU";
            case BlockEntityFactoryControllerSC.L_STOPPED -> "Останов";
            case BlockEntityFactoryControllerSC.L_NO_MACHINE -> extra >= 0 && extra < KIND_GENITIVE.length
                    ? "Нет: " + KIND_GENITIVE[extra] : "Нет станка";
            default -> "Ожидание";
        };
    }

    private static int lineColor(FactoryMenu.AdvLineEntry e) {
        int code = e.stateCode() & 0xFF;
        return switch (code) {
            case BlockEntityFactoryControllerSC.L_WORK -> SOFT_GREEN;
            case BlockEntityFactoryControllerSC.L_DONE -> ACCENT_CYAN;
            case BlockEntityFactoryControllerSC.L_OFF -> TEXT_DIM;
            case BlockEntityFactoryControllerSC.L_STOPPED, BlockEntityFactoryControllerSC.L_IDLE -> SOFT_AMBER;
            default -> SOFT_RED;
        };
    }

    private static void setTip(AdvFactoryLinesViewSC.HoverSink hover, String... lines) {
        List<Component> list = new ArrayList<>(lines.length);
        for (int i = 0; i < lines.length; i++) {
            list.add(Component.literal(lines[i]).withStyle(i == 0 ? ChatFormatting.WHITE : ChatFormatting.GRAY));
        }
        hover.set(list);
    }
}
