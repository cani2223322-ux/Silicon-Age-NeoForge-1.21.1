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
 * Electronics Plant (ELECTRONICS, HV, 5x3x5) Variant 1 GUI (1.7.10 Canon):
 * - Classic 9-stage 2-row S-curve wafer fabrication pipeline (Si Ingot -> Wire Saw -> Oxidation ->
 *   Coater -> Stepper -> Etching -> Ion Implanter -> Annealing -> Sputterer -> Dicing Saw -> Dies)
 *   with batched 2.5D machine sprites, moving wafer icons, thermal [ЖАР] badges, and click-to-zoom.
 * - Bottom cleanroom telemetry & order deck (Order -/+ 64/256, Radiators X/Y, Yield, Defects -50%,
 *   Rate dies/min, Dopant gas, Ingot stock).
 * Pure GuiGraphics, batched g.drawManaged() fills, zero FPS drop, 100% Russian.
 */
final class ElecFactoryChainViewSC {

    private static final int ACCENT_CYAN = 0xFF72BED4;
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

    private static final String[] NODE_SHORT = {
            "Пила", "Окисл.", "Фотор.", "Степпер", "Травл.",
            "Имплант.", "Отжиг", "Напыл.", "Диск"
    };
    private static final String[] NODE_FULL = {
            "Проволочная пила", "Печь окисления", "Нанесение фоторезиста", "Степпер (литография)",
            "Ванна травления", "Ионный имплантер", "Отжиг пластин (печь)", "Магнетронный напылитель",
            "Дисковая пила кристаллов"
    };
    private static final String[] NODE_SCENES = {
            "wire_saw", "oxidation_furnace", "photoresist_coater", "stepper",
            "etching_bath", "ion_implanter", "oxidation_furnace", "sputterer", "dicing_saw"
    };
    private static final String[] NODE_REAGENTS = {
            "Вода (1 000 мБ) + Алмазная струна -> 8 пластин Si",
            "Кислород (50 мБ) -> 6 окисленных пластин",
            "Фоторезист (50 мБ) -> пластина с резистом",
            "Аргон (50 мБ) + Фотомаска [ГРЕЕТСЯ: 2 радиатора]",
            "Проявитель (20 мБ) + Плавиковая к-та (25 мБ)",
            "Газ BCl3 / PH3 / AsH3 (100 мБ) [ГРЕЕТСЯ: 2 радиатора]",
            "Термический отжиг в печи окисления (без реагентов)",
            "Аргон (30 мБ) + Мишень напыления (Cu/Al/W)",
            "Вода (1 000 мБ) + Алмазный диск -> 8 кристаллов"
    };
    private static final String[] STAGE_ITEMS = {
            "siliconage:silicon_material_si_ingot",
            "siliconage:silicon_material_si_wafer",
            "siliconage:silicon_material_oxidized_wafer",
            "siliconage:silicon_material_coated_wafer",
            "siliconage:silicon_material_exposed_wafer",
            "siliconage:silicon_material_etched_wafer",
            "siliconage:silicon_material_doped_wafer",
            "siliconage:silicon_material_annealed_wafer",
            "siliconage:silicon_material_metallized_wafer",
            "siliconage:silicon_material_die"
    };
    private static final String[] DOPANT_NAMES = {"Нет газа", "BCl3", "PH3", "AsH3"};

    private record Hit(int x, int y, int w, int h, Runnable onClick, boolean enabled) {
        boolean inside(int rx, int ry) {
            return enabled && rx >= x && rx < x + w && ry >= y && ry < y + h;
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    private final ItemStack[] pieces = new ItemStack[10];
    private boolean iconsResolved;
    private int zoomNode = -1;

    void resetToChain() {
        zoomNode = -1;
    }

    private void ensureIcons() {
        if (iconsResolved) return;
        for (int i = 0; i < STAGE_ITEMS.length; i++) {
            pieces[i] = itemOrFallback(STAGE_ITEMS[i], i == 0 ? Items.IRON_INGOT : Items.QUARTZ);
        }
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

        if (zoomNode >= 0 && zoomNode < BlockEntityFactoryControllerSC.ELEC_NODES) {
            renderNodeZoom(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, hover);
            return;
        }
        renderVariant1SCurve(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim, shiftDown, hover);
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

    // ------------------------------------------------------------------ Variant 1: 9-Stage S-Curve

    private int nodeX(int sx, int n) {
        // Row 1 (0..4): left->right; Row 2 (5..8): right->left aligned under nodes 4..1
        int col = n < 5 ? n : (9 - n);
        return sx + 32 + col * 45;
    }

    private int nodeY(int sy, int n) {
        return n < 5 ? sy + 14 : sy + 76;
    }

    private void renderVariant1SCurve(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                      int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                      boolean shiftDown, AdvFactoryLinesViewSC.HoverSink hover) {
        var info = menu.getElecInfo();
        boolean powered = menu.isFormed() && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean working = menu.getStatusCode() == BlockEntityFactoryControllerSC.STATUS_WORKING;

        int boxW = 38;
        int boxH = 44;
        int canvasX = sx + 4;
        int canvasY = sy + 4;
        int canvasW = sw - 8;
        int canvasH = 128;

        // Pass 1: cleanroom chamber background, S-curve cyan conveyor pipes, animated pulses & machine frames
        g.drawManaged(() -> {
            g.fill(canvasX, canvasY, canvasX + canvasW, canvasY + canvasH, CARD_BORDER);
            g.fill(canvasX + 1, canvasY + 1, canvasX + canvasW - 1, canvasY + canvasH - 1, 0xFF0B1620);

            int row1MidY = nodeY(sy, 0) + 18;
            int row2MidY = nodeY(sy, 5) + 18;

            // Source -> Node 0 arrow
            g.fill(sx + 24, row1MidY, nodeX(sx, 0), row1MidY + 2, ACCENT_CYAN);
            // Row 1 connectors (0->1->2->3->4)
            for (int n = 0; n < 4; n++) {
                int px0 = nodeX(sx, n) + boxW;
                int px1 = nodeX(sx, n + 1);
                g.fill(px0, row1MidY, px1, row1MidY + 2, working ? ACCENT_CYAN : 0xFF335162);
                if (working) {
                    int dot = px0 + (((int) (anim * 1.8F) + n * 2) % Math.max(2, px1 - px0 - 1));
                    g.fill(dot, row1MidY, dot + 2, row1MidY + 2, 0xFFFFFFFF);
                }
            }
            // Right corner S-bend (Node 4 -> down -> Node 5)
            int bendX = nodeX(sx, 4) + boxW + 4;
            g.fill(nodeX(sx, 4) + boxW, row1MidY, bendX + 2, row1MidY + 2, working ? ACCENT_CYAN : 0xFF335162);
            g.fill(bendX, row1MidY, bendX + 2, row2MidY + 2, working ? ACCENT_CYAN : 0xFF335162);
            g.fill(nodeX(sx, 5) + boxW, row2MidY, bendX + 2, row2MidY + 2, working ? ACCENT_CYAN : 0xFF335162);

            // Row 2 connectors (5->6->7->8, right to left)
            for (int n = 5; n < 8; n++) {
                int px0 = nodeX(sx, n + 1) + boxW;
                int px1 = nodeX(sx, n);
                g.fill(px0, row2MidY, px1, row2MidY + 2, working ? ACCENT_CYAN : 0xFF335162);
                if (working) {
                    int span = Math.max(2, px1 - px0 - 1);
                    int dot = px1 - 2 - (((int) (anim * 1.8F) + n * 2) % span);
                    g.fill(dot, row2MidY, dot + 2, row2MidY + 2, 0xFFFFFFFF);
                }
            }
            // Node 8 -> Output Die arrow
            g.fill(sx + 54, row2MidY, nodeX(sx, 8), row2MidY + 2, working ? SOFT_GREEN : 0xFF335162);

            // 9 machine frames + progress mini-bars
            for (int n = 0; n < BlockEntityFactoryControllerSC.ELEC_NODES; n++) {
                int nx = nodeX(sx, n);
                int ny = nodeY(sy, n);
                var ne = menu.getElecNode(n);
                boolean over = rx >= nx - x && rx < nx - x + boxW && ry >= ny - y && ry < ny - y + boxH;
                boolean hot = (n == 3 || n == 5)
                        && (info.hotMask() & (1 << BlockEntityFactoryControllerSC.ELEC_NODE_KIND[n])) != 0;
                int brd = over ? ACCENT_CYAN : ne.count() == 0 ? SOFT_RED : hot ? SOFT_AMBER : CARD_BORDER;
                g.fill(nx, ny, nx + boxW, ny + boxH, brd);
                g.fill(nx + 1, ny + 1, nx + boxW - 1, ny + boxH - 1, ne.running() ? 0xFF122634 : CARD_BG);
                // Bottom mini progress strip inside box
                if (ne.progress() > 0) {
                    int pw = Math.clamp((boxW - 4) * ne.progress() / 100, 0, boxW - 4);
                    g.fill(nx + 2, ny + boxH - 3, nx + 2 + pw, ny + boxH - 1, ACCENT_CYAN);
                }
                // Thermal warning LED on Stepper (3) or Ion Implanter (5)
                if (n == 3 || n == 5) {
                    g.fill(nx + boxW - 5, ny + 2, nx + boxW - 2, ny + 5, hot ? SOFT_RED : SOFT_GREEN);
                }
            }

            // Bottom telemetry panel
            int deckY = canvasY + canvasH + 4;
            int deckH = sy + sh - 4 - deckY;
            g.fill(canvasX, deckY, canvasX + canvasW, deckY + deckH, CARD_BORDER);
            g.fill(canvasX + 1, deckY + 1, canvasX + canvasW - 1, deckY + deckH - 1, CARD_BG);
            g.fill(canvasX + 1, deckY + 22, canvasX + canvasW - 1, deckY + 23, 0xFF1F3342);
            g.fill(canvasX + 1, deckY + 62, canvasX + canvasW - 1, deckY + 63, 0xFF1F3342);
        });

        // Pass 2: ALL 9 2.5D machine sprites in ONE contiguous enableBlend() pass (zero GPU stalls!)
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            for (int n = 0; n < BlockEntityFactoryControllerSC.ELEC_NODES; n++) {
                var ne = menu.getElecNode(n);
                if (ne.count() <= 0) continue;
                int nx = nodeX(sx, n);
                int ny = nodeY(sy, n);
                boolean run = powered && (ne.running() || working);
                if (!powered) RenderSystem.setShaderColor(0.68F, 0.72F, 0.80F, 1.0F);
                g.blit(Gui25DSceneSC.tex(NODE_SCENES[n], run),
                        nx + 3, ny + 3, 32, 24, 0.0F, 0.0F, 160, 128, 160, 128);
                if (!powered) RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }

        // Pass 3: Si ingot source, output Die, mini wafer indicators, labels & click hits
        g.pose().pushPose();
        g.pose().translate(sx + 8, nodeY(sy, 0) + 10, 0.0F);
        g.renderItem(pieces[0], 0, 0);
        g.pose().popPose();
        if (rx >= 8 && rx < 24 && ry >= nodeY(sy, 0) - y + 10 && ry < nodeY(sy, 0) - y + 26) {
            setTip(hover, "Вход: Кремниевый слиток", "В наличии: " + info.ingotsLeft() + " шт.");
        }

        // Output Die on bottom-left (under Node 0)
        int dieX = sx + 36;
        int dieY = nodeY(sy, 5) + 10;
        g.pose().pushPose();
        g.pose().translate(dieX, dieY, 0.0F);
        g.renderItem(pieces[9], 0, 0);
        g.pose().popPose();
        TextFitSC.drawCentered(g, font, info.rate() + "/м", dieX + 8, dieY + 20, 44, SOFT_GREEN);
        if (rx >= dieX - x && rx < dieX - x + 16 && ry >= dieY - y && ry < dieY - y + 16) {
            setTip(hover, "Выход: Кремниевый кристалл", "Скорость: " + info.rate() + " крист/мин");
        }

        for (int n = 0; n < BlockEntityFactoryControllerSC.ELEC_NODES; n++) {
            final int nodeIdx = n;
            int nx = nodeX(sx, n);
            int ny = nodeY(sy, n);
            var ne = menu.getElecNode(n);
            TextFitSC.drawCentered(g, font, NODE_SHORT[n], nx + boxW / 2, ny + boxH - 13, boxW - 2,
                    ne.count() > 0 ? TEXT_MAIN : SOFT_RED);
            if (ne.count() == 0) {
                TextFitSC.drawCentered(g, font, "Нет", nx + boxW / 2, ny + 12, boxW - 4, SOFT_RED);
            } else if (ne.queue() > 0) {
                TextFitSC.draw(g, font, String.valueOf(ne.queue()), nx + 3, ny + 2, 16, SOFT_AMBER);
            }
            hits.add(new Hit(nx - x, ny - y, boxW, boxH, () -> zoomNode = nodeIdx, true));
            if (rx >= nx - x && rx < nx - x + boxW && ry >= ny - y && ry < ny - y + boxH) {
                setTip(hover,
                        NODE_FULL[n] + " (x" + ne.count() + ")",
                        NODE_REAGENTS[n],
                        "Очередь: " + ne.queue() + " | ЛКМ: крупный 2.5D вид");
            }
        }

        // Bottom Telemetry & Order Deck
        int deckY = canvasY + canvasH + 4;
        // Row A: Order [-] val [+] + Rate
        TextFitSC.draw(g, font, "Заказ:", canvasX + 6, deckY + 6, 36, TEXT_DIM);
        int ordX = canvasX + 44;
        int ordY = deckY + 4;
        drawMiniBtn(g, font, x, y, ordX, ordY, 12, 12, "-", rx, ry, info.order() > 0, () ->
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        FactoryMenu.BTN_ELEC_ORDER, shiftDown ? 2 : 0));
        g.fill(ordX + 13, ordY, ordX + 68, ordY + 12, PANEL_DARK);
        String ordLbl = info.order() > 0 ? (info.made() + "/" + info.order()) : "Непрерывно";
        TextFitSC.drawCentered(g, font, ordLbl, ordX + 40, ordY + 2, 54,
                info.order() > 0 ? ACCENT_CYAN : TEXT_DIM);
        drawMiniBtn(g, font, x, y, ordX + 69, ordY, 12, 12, "+", rx, ry, info.order() < 9984, () ->
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        FactoryMenu.BTN_ELEC_ORDER, shiftDown ? 3 : 1));
        if (rx >= ordX - x && rx < ordX - x + 81 && ry >= ordY - y && ry < ordY - y + 12) {
            setTip(hover, "Заказ партии кристаллов", "ЛКМ -/+ : шаг 64, с Shift: шаг 256");
        }

        TextFitSC.drawRight(g, font, "Скорость: " + info.rate() + " крист/мин",
                canvasX + canvasW - 6, deckY + 6, 124, SOFT_GREEN);

        // Row B: Radiators + Yield + Defects
        int rads = menu.getRadiatorCount();
        int needRads = info.needRadiators();
        boolean radOk = rads >= needRads;
        int rowB = deckY + 28;
        TextFitSC.draw(g, font, "Радиаторы: " + rads + "/" + needRads + (radOk ? " (норма)" : " (мало!)"),
                canvasX + 6, rowB, 134, radOk ? SOFT_GREEN : SOFT_AMBER);
        int yieldEst = radOk ? 56 : 44;
        TextFitSC.drawRight(g, font, "Выход: ~" + yieldEst + "/слит | Брак: " + info.lost(),
                canvasX + canvasW - 6, rowB, 124, TEXT_MAIN);

        // Row C: Ingots stock + Dopant gas + Plant status
        int rowC = deckY + 44;
        String dopName = DOPANT_NAMES[Math.clamp(info.dopant(), 0, DOPANT_NAMES.length - 1)];
        TextFitSC.draw(g, font, "Слитки Si: " + info.ingotsLeft() + " | Газ: " + dopName,
                canvasX + 6, rowC, 146, info.dopant() > 0 ? ACCENT_CYAN : SOFT_AMBER);
        String stText = !menu.isFormed() ? "Не собран"
                : !menu.isPowerOn() ? "Выключен"
                : menu.getStatusCode() == BlockEntityFactoryControllerSC.STATUS_WORKING ? "Работает"
                : menu.getStatusCode() == BlockEntityFactoryControllerSC.STATUS_NO_ENERGY ? "Нет EU"
                : "Ожидание";
        int stCol = menu.getStatusCode() == BlockEntityFactoryControllerSC.STATUS_WORKING ? SOFT_GREEN
                : !menu.isFormed() || menu.getStatusCode() == BlockEntityFactoryControllerSC.STATUS_NO_ENERGY ? SOFT_RED
                : TEXT_DIM;
        TextFitSC.drawRight(g, font, stText, canvasX + canvasW - 6, rowC, 100, stCol);

        // Bottom cleanroom note
        TextFitSC.draw(g, font, "Чистая комната HV: брак снижен в 2 раза | Клик по станку - 2.5D вид",
                canvasX + 6, deckY + 67, canvasW - 12, TEXT_DIM);
    }

    // ------------------------------------------------------------------ 2.5D Machine Close-Up Zoom

    private void renderNodeZoom(GuiGraphics g, Font font, FactoryMenu menu, int x, int y,
                                int sx, int sy, int sw, int sh, int rx, int ry, float anim,
                                AdvFactoryLinesViewSC.HoverSink hover) {
        int n = zoomNode;
        var ne = menu.getElecNode(n);
        var info = menu.getElecInfo();
        boolean powered = menu.isFormed() && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean run = powered && ne.count() > 0 && ne.running();
        boolean isHot = n == 3 || n == 5;
        boolean overheat = isHot && (info.hotMask() & (1 << BlockEntityFactoryControllerSC.ELEC_NODE_KIND[n])) != 0;

        drawMiniBtn(g, font, x, y, sx + 4, sy + 4, 66, 14, "< К цепочке", rx, ry, true, () -> zoomNode = -1);
        TextFitSC.drawCentered(g, font, NODE_FULL[n], sx + sw / 2 + 16, sy + 7, sw - 96, ACCENT_CYAN);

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
            g.blit(Gui25DSceneSC.tex(NODE_SCENES[n], run), vx + 8, vy + 8, 112, 80,
                    0.0F, 0.0F, 160, 128, 160, 128);
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }
        if (run) {
            Gui25DSceneSC.drawPulseAura(g, vx + vw / 2, vy + vh / 2, 22, anim, overheat ? SOFT_AMBER : ACCENT_CYAN);
        }

        int rx0 = vx + vw + 6;
        int rw = sx + sw - 6 - rx0;
        g.fill(rx0, vy, rx0 + rw, vy + vh, CARD_BORDER);
        g.fill(rx0 + 1, vy + 1, rx0 + rw - 1, vy + vh - 1, CARD_BG);
        TextFitSC.draw(g, font, "Установлено: " + ne.count(), rx0 + 6, vy + 8, rw - 12,
                ne.count() > 0 ? SOFT_GREEN : SOFT_RED);
        TextFitSC.draw(g, font, "Статус: " + (ne.count() == 0 ? "Нет в цехе" : run ? "Работает" : "Ожидание"),
                rx0 + 6, vy + 22, rw - 12, ne.count() == 0 ? SOFT_RED : run ? SOFT_GREEN : TEXT_DIM);
        TextFitSC.draw(g, font, "В очереди: " + ne.queue(), rx0 + 6, vy + 36, rw - 12, TEXT_MAIN);
        if (isHot) {
            TextFitSC.draw(g, font, overheat ? "Перегрев! Мало радиаторов" : "Охлаждение: норма",
                    rx0 + 6, vy + 49, rw - 12, overheat ? SOFT_RED : SOFT_GREEN);
        }
        TextFitSC.draw(g, font, "Прогресс: " + ne.progress() + "%", rx0 + 6, vy + 63, rw - 12, ACCENT_CYAN);
        g.fill(rx0 + 6, vy + 75, rx0 + rw - 6, vy + 83, PANEL_DARK);
        int fillW = Math.clamp((rw - 12) * ne.progress() / 100, 0, rw - 12);
        if (fillW > 0) g.fill(rx0 + 6, vy + 75, rx0 + 6 + fillW, vy + 83, ACCENT_CYAN);

        int ay = vy + vh + 8;
        int ah = sy + sh - 6 - ay;
        g.fill(vx - 1, ay - 1, sx + sw - 5, ay + ah + 1, CARD_BORDER);
        g.fill(vx, ay, sx + sw - 6, ay + ah, CARD_BG);
        TextFitSC.draw(g, font, "Процесс стадии (" + (n + 1) + "/9):", vx + 6, ay + 6, sw - 24, ACCENT_CYAN);
        String advice = ne.count() == 0
                ? "Установите " + NODE_FULL[n].toLowerCase() + " внутрь корпуса 5x3x5. " + NODE_REAGENTS[n]
                : NODE_REAGENTS[n] + (overheat ? ". Поставьте 2 радиатора электроники в стены корпуса!" : ".");
        var wrapped = font.split(Component.literal(advice), sw - 24);
        for (int r = 0; r < Math.min(4, wrapped.size()); r++) {
            g.drawString(font, wrapped.get(r), vx + 6, ay + 19 + r * 10, overheat ? SOFT_AMBER : TEXT_MAIN, false);
        }
    }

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
}
