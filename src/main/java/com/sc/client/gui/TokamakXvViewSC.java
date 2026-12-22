package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.blockentity.MultiblockReactorsSC;
import com.sc.client.render.FactoryHighlightRendererSC;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.init.SCContent4;
import com.sc.init.SCContent5;
import com.sc.item.ItemUpgradeSC;
import com.sc.machine.UpgradeType;
import com.sc.material.SimpleComponentId;
import com.sc.menu.GeneratorMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * #8 Tokamak XV (7x3x7, XV/SV, 65 536 EU/t) — GUI Variant 2 "NPP Control Room with Tabs":
 * - Wide 316x264 industrial slate console matching FactoryScreen & QuarryScreen.
 * - 3 tabs: "Плазма" | "Постройка 7x7" | "Порты и Защита".
 * - Tab 0 ("Плазма"): 2.5D reactor cutaway with animated violet plasma (or pre-ignition checklist),
 *   60-second stability graph with 40% line, heat bar, Argon Soft Stop / Allow Restart button,
 *   4 canonical GuiTankGaugeSC port gas gauges (He/H2/Ar/D), and 2 real slots (Deuterium & Li-Blanket)
 *   with translucent holo ghosts.
 * - Tab 1 ("Постройка 7x7"): layer-by-layer 7x7 blueprint (Крыша/Серед./Пол) with real block icons,
 *   port gas labels, red error markers, readiness checklist, and "Подсветить в мире".
 * - Tab 2 ("Порты и Защита"): detailed gas endurance estimates, port energy storage readout (XV/SV),
 *   radiation & Argon auto-quench protection panel.
 * - Bottom panel: player inventory (left) + 2x2 upgrade slots "Модернизации" (right) + right power column
 *   with GuiPowerSC, GuiEnergyGaugeSC (port storages level), and GuiBatterySlotSC.
 * Pure GuiGraphics, batched g.drawManaged(), shader-safe, 100% Russian.
 */
final class TokamakXvViewSC {

    private static final int SHIFT_X = SCMenuLayout.Q_GAUGE_X - SCMenuLayout.GAUGE_X; // 68
    private static final int SX = SCMenuLayout.Q_SCREEN_X;        // 8
    private static final int SY = SCMenuLayout.Q_SCREEN_Y;        // 34
    private static final int SW = SCMenuLayout.Q_SCREEN_W;        // 268
    private static final int SH = SCMenuLayout.Q_SCREEN_H_SHORT;  // 136
    private static final int TAB_Y = SCMenuLayout.Q_TAB_Y;        // 20
    private static final int TAB_H = SCMenuLayout.Q_TAB_H;        // 14

    private static final int ACCENT_CYAN = 0xFF72BED4;
    private static final int ACCENT_VIOLET = 0xFFA66AE8;
    private static final int SOFT_GREEN = 0xFF6DD488;
    private static final int SOFT_AMBER = 0xFFE0B45A;
    private static final int SOFT_RED = 0xFFE2646C;
    private static final int TEXT_MAIN = 0xFFE0EDF5;
    private static final int TEXT_DIM = 0xFF7E96A8;
    private static final int PANEL_DARK = 0xFF08121B;
    private static final int CARD_BG = 0xFF0D1B26;
    private static final int CARD_BORDER = 0xFF2B4354;
    private static final int BTN_BG = 0xFF152530;
    private static final int BTN_HOVER = 0xFF1E3646;
    private static final int BTN_BORDER = 0xFF3E596C;

    private static final String[] TABS = {"Плазма", "Постройка 7x7", "Порты и Защита"};
    private static final String[] GAS_SHORT = {"He", "H2", "Ar", "D"};
    private static final String[] GAS_FULL = {"Жидкий гелий", "Водород", "Аргон", "Дейтерий"};
    private static final SCFluidId[] GAS_IDS = {
            SCFluidId.LIQUID_HELIUM, SCFluidId.HYDROGEN, SCFluidId.ARGON, SCFluidId.DEUTERIUM
    };
    private static final String[] LABEL_SHORT = {"", "He", "H2", "Ar", "D", "EU", "?", "!"};

    // Screen-local UI state for Tab 1 (0 = floor, 1 = middle, 2 = roof)
    private static int buildLayer = 1;

    private TokamakXvViewSC() {}

    static boolean handles(GeneratorType type) {
        return type == GeneratorType.TOKAMAK_XV;
    }

    static int powerShiftX() {
        return SHIFT_X;
    }

    static void renderBg(
            GuiGraphics g,
            Font font,
            GeneratorMenu menu,
            GuiPowerSC powerWidget,
            Component title,
            int x,
            int y,
            int mouseX,
            int mouseY
    ) {
        int rx = mouseX - x;
        int ry = mouseY - y;
        float anim = (System.currentTimeMillis() % 1_000_000L) / 50.0F;

        // 1. Wide 316x264 industrial window + title bar + bottom separator + player inventory pockets
        drawWideWindow(g, font, menu, title, x, y);

        // 2. Top 3 tabs
        drawTabs(g, font, menu, x, y, rx, ry);

        // 3. Holo screen frame
        GuiHoloSC.screen(g, x + SX, y + SY, SW, SH);

        // 4. Active tab content
        int tab = menu.getXvActiveTab();
        if (tab == 0) {
            renderPlasmaTab(g, font, menu, x, y, rx, ry, anim);
        } else if (tab == 1) {
            renderBuildTab(g, font, menu, x, y, rx, ry);
        } else {
            renderPortsTab(g, font, menu, x, y, rx, ry);
        }

        // 5. Bottom right "Модернизации" 2x2 panel
        drawUpgradesPanel(g, font, menu, x, y);

        // 6. Right power column (GuiPowerSC + GuiEnergyGaugeSC showing port storages fill + GuiBatterySlotSC)
        long have = menu.getSyncedXvStoresHave();
        long max = menu.getSyncedXvStoresMax();
        float storeFrac = max > 0L
                ? Math.clamp((float) ((double) have / max), 0.0F, 1.0F)
                : (menu.getSyncedMaxEnergy() > 0L
                        ? Math.clamp((float) ((double) menu.getSyncedEnergy() / menu.getSyncedMaxEnergy()), 0.0F, 1.0F)
                        : 0.0F);
        GuiEnergyGaugeSC.draw(g, x + SCMenuLayout.Q_GAUGE_X, y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.Q_GAUGE_H, storeFrac);
        ItemStack bat = menu.getSlot(2).getItem();
        long batCharge = 0L, batCap = 0L;
        if (!bat.isEmpty()) {
            var eu = bat.getCapability(com.sc.capability.SCCapabilities.EU_ITEM);
            if (eu != null) {
                batCharge = eu.getEnergy(bat);
                batCap = eu.getMaxEnergy(bat);
            }
        }
        GuiBatterySlotSC.draw(g, x + SHIFT_X, y + (SCMenuLayout.Q_BATTERY_Y - SCMenuLayout.BATTERY_Y),
                bat, batCharge, batCap, true, menu.isSyncedPowerOn() && batCharge < batCap);
        powerWidget.drawButtons(g, x + SHIFT_X, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x + SHIFT_X, y);
    }

    // ------------------------------------------------------------------ Wide Window & Tabs

    private static void drawWideWindow(GuiGraphics g, Font font, GeneratorMenu menu, Component title, int x, int y) {
        int w = SCMenuLayout.QW;
        int h = SCMenuLayout.QH;
        g.drawManaged(() -> {
            g.fill(x, y, x + w, y + h, 0xFF1E2228);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFB9C1CC);
            g.fill(x + 1, y + 1, x + w - 2, y + 2, 0xFFECF0F6);
            g.fill(x + 1, y + 1, x + 2, y + h - 2, 0xFFE2E8F0);
            g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, 0xFF6E747E);
            g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, 0xFF767C86);
            // Title bar
            g.fill(x + 4, y + 4, x + w - 4, y + 16, 0xFF28303B);
            g.fill(x + 4, y + 16, x + w - 4, y + 17, 0xFFF0F2F6);
            // Bottom separator
            int sep = SCMenuLayout.Q_SEPARATOR_Y;
            g.fill(x + 7, y + sep, x + w - 7, y + sep + 1, 0xFF5A606A);
            g.fill(x + 7, y + sep + 1, x + w - 7, y + sep + 2, 0xFFF0F2F6);
            // Player inventory 9x3 + hotbar pockets
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) {
                    pocket(g, x + GeneratorMenu.XV_INV_X + c * 18, y + GeneratorMenu.XV_INV_Y + r * 18);
                }
            }
            for (int c = 0; c < 9; c++) {
                pocket(g, x + GeneratorMenu.XV_INV_X + c * 18, y + GeneratorMenu.XV_HOTBAR_Y);
            }
            // Upgrades container frame
            g.fill(x + 181, y + 181, x + 277, y + 258, 0xFF5A636E);
            g.fill(x + 182, y + 182, x + 276, y + 257, 0xFF9EA8B4);
            for (int i = 0; i < 4; i++) {
                int ux = x + GeneratorMenu.XV_UPG_X + (i % 2) * 20;
                int uy = y + GeneratorMenu.XV_UPG_Y + (i / 2) * 20;
                pocket(g, ux, uy);
            }
        });

        g.drawString(font, title, x + 9, y + 6, 0xFFE6F0FA, false);
        Tier outTier = menu.getSyncedOutputTier();
        String badge = outTier.name();
        int bw = Math.max(24, font.width(badge) + 8);
        int bx = x + w - 7 - bw;
        g.fill(bx, y + 5, bx + bw, y + 15, outTier == Tier.SV ? 0xFF6B2FA0 : 0xFF9E561C);
        TextFitSC.drawCentered(g, font, badge, bx + bw / 2, y + 6, bw - 2, 0xFFFFFFFF);
        g.drawString(font, "Инвентарь", x + GeneratorMenu.XV_INV_X, y + 177, 0xFF28303B, false);
        g.drawString(font, "Модернизации", x + 185, y + 183, 0xFF28303B, false);
    }

    private static void pocket(GuiGraphics g, int px, int py) {
        g.fill(px - 1, py - 1, px + 17, py + 17, 0xFF555B64);
        g.fill(px, py, px + 17, py + 17, 0xFFEAF0F6);
        g.fill(px, py, px + 16, py + 16, 0xFF8C949E);
    }

    private static void drawTabs(GuiGraphics g, Font font, GeneratorMenu menu, int x, int y, int rx, int ry) {
        int active = menu.getXvActiveTab();
        int count = TABS.length;
        for (int i = 0; i < count; i++) {
            int tx0 = SX + (SW * i) / count;
            int tx1 = SX + (SW * (i + 1)) / count - (i < count - 1 ? 2 : 0);
            int tw = tx1 - tx0;
            boolean sel = i == active;
            boolean over = rx >= tx0 && rx < tx1 && ry >= TAB_Y && ry < TAB_Y + TAB_H;
            int brd = sel ? ACCENT_CYAN : over ? 0xFF5A7B90 : 0xFF344856;
            int fill = sel ? 0xFF142A3A : over ? 0xFF1A2D3C : 0xFF0E1B24;
            g.fill(x + tx0, y + TAB_Y, x + tx1, y + TAB_Y + TAB_H, brd);
            g.fill(x + tx0 + 1, y + TAB_Y + 1, x + tx1 - 1, y + TAB_Y + TAB_H - (sel ? 0 : 1), fill);
            TextFitSC.drawCentered(g, font, TABS[i], x + tx0 + tw / 2, y + TAB_Y + 3, tw - 4,
                    sel ? 0xFFFFFFFF : over ? TEXT_MAIN : TEXT_DIM);
        }
    }

    private static void drawUpgradesPanel(GuiGraphics g, Font font, GeneratorMenu menu, int x, int y) {
        int od = 0, eco = 0;
        boolean rad = menu.isSyncedRadShielded();
        for (int i = 3; i < 7; i++) {
            UpgradeType t = ItemUpgradeSC.typeOf(menu.getSlot(i).getItem());
            if (t == UpgradeType.OVERDRIVE) od += menu.getSlot(i).getItem().getCount();
            else if (t == UpgradeType.ECONOMIZER) eco += menu.getSlot(i).getItem().getCount();
        }
        int tx = x + 230;
        int tw = 44;
        TextFitSC.draw(g, font, "Форс: " + od, tx, y + 196, tw, od > 2 ? SOFT_AMBER : 0xFF1C242E);
        TextFitSC.draw(g, font, "Экон: " + eco, tx, y + 208, tw, 0xFF1C242E);
        TextFitSC.draw(g, font, rad ? "Рад:ОК" : "Рад:-", tx, y + 220, tw, rad ? 0xFF1D6B36 : 0xFF7A262A);
        TextFitSC.draw(g, font, "Топ:" + menu.getSyncedFuelPercent() + "%", tx, y + 234, tw, 0xFF283440);
    }

    // ------------------------------------------------------------------ Tab 0: Плазма

    private static void renderPlasmaTab(
            GuiGraphics g, Font font, GeneratorMenu menu, int x, int y, int rx, int ry, float anim
    ) {
        boolean ignited = menu.isSyncedIgnited();
        boolean formed = menu.isSyncedStructureValid();
        boolean powered = menu.isSyncedPowerOn();
        boolean active = ignited && powered && menu.getSyncedLastOutputEu() > 0L;
        int ev = menu.getSyncedXvEvent();

        // Column X bounds inside screen (SX=8..276, SY=34..170)
        int c1x = x + SX + 4;   // 12, w=94 -> 106
        int c2x = x + SX + 102; // 110, w=82 -> 192
        int c3x = x + SX + 188; // 196, w=76 -> 272
        int topY = y + SY + 4;  // 38

        // Pass 1: batched frames, stability graph background + dots, heat bar, button background
        g.drawManaged(() -> {
            // Left card: Reactor Chamber / Pre-ignition Checklist
            g.fill(c1x, topY, c1x + 94, topY + 128, CARD_BORDER);
            g.fill(c1x + 1, topY + 1, c1x + 93, topY + 127, CARD_BG);

            // Center top output badge
            g.fill(c2x, topY, c2x + 82, topY + 14, CARD_BORDER);
            g.fill(c2x + 1, topY + 1, c2x + 81, topY + 13, active ? 0xFF112A22 : PANEL_DARK);

            // Center 60s Stability Graph box (y+26 .. y+64, h=38)
            int gx = c2x, gy = topY + 26, gw = 82, gh = 38;
            g.fill(gx, gy, gx + gw, gy + gh, CARD_BORDER);
            g.fill(gx + 1, gy + 1, gx + gw - 1, gy + gh - 1, PANEL_DARK);
            // Grid lines & 40% amber threshold line
            for (int r = 1; r <= 3; r++) {
                g.fill(gx + 1, gy + r * 9, gx + gw - 1, gy + r * 9 + 1, 0xFF112230);
            }
            int line40 = gy + gh - 2 - Math.round((gh - 4) * 0.40F);
            g.fill(gx + 1, line40, gx + gw - 1, line40 + 1, 0xFF4A3810);
            // Plot 60s history
            for (int ago = 0; ago < 60; ago++) {
                int v = menu.getSyncedXvStabilityAgo(ago);
                if (v < 0) continue;
                int px = gx + gw - 3 - ago * (gw - 4) / 60;
                int py = gy + gh - 3 - Math.round((gh - 5) * v / 100.0F);
                int col = v > 40 ? SOFT_GREEN : v > 20 ? SOFT_AMBER : SOFT_RED;
                g.fill(px, py, px + 2, py + 2, col);
            }

            // Center Heat bar (y+77 .. y+87)
            int hx = c2x, hy = topY + 77, hw = 82, hh = 9;
            g.fill(hx, hy, hx + hw, hy + hh, CARD_BORDER);
            g.fill(hx + 1, hy + 1, hx + hw - 1, hy + hh - 1, PANEL_DARK);
            int heat = menu.getSyncedHeat();
            int fillW = Math.clamp((hw - 2) * heat / BlockEntityGeneratorSC.HEAT_LIMIT, 0, hw - 2);
            if (fillW > 0) {
                int hCol = heat > 900 ? SOFT_RED : heat > menu.getSyncedRunningHeat() ? SOFT_AMBER : ACCENT_VIOLET;
                g.fill(hx + 1, hy + 1, hx + 1 + fillW, hy + hh - 1, hCol);
            }
            int normX = hx + 1 + Math.clamp((hw - 2) * menu.getSyncedRunningHeat() / BlockEntityGeneratorSC.HEAT_LIMIT, 0, hw - 3);
            g.fill(normX, hy, normX + 1, hy + hh, SOFT_GREEN);

            // Soft Stop / Allow Restart button (y+93 .. y+109)
            int bx = c2x, by = topY + 93, bw = 82, bh = 16;
            boolean latched = !ignited && ev != BlockEntityGeneratorSC.EVENT_NONE;
            boolean btnEnabled = ignited || latched;
            boolean btnOver = btnEnabled && rx >= bx - x && rx < bx - x + bw && ry >= by - y && ry < by - y + bh;
            int bBorder = !btnEnabled ? 0xFF28343E : latched ? SOFT_GREEN : SOFT_RED;
            int bFill = !btnEnabled ? 0xFF101922 : latched
                    ? (btnOver ? 0xFF225A34 : 0xFF184226)
                    : (btnOver ? 0xFF7C2228 : 0xFF5A1A20);
            g.fill(bx, by, bx + bw, by + bh, btnOver ? 0xFFFFFFFF : bBorder);
            g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, bFill);

            // Bottom ramp/status bar in center column
            g.fill(c2x, topY + 114, c2x + 82, topY + 128, CARD_BORDER);
            g.fill(c2x + 1, topY + 115, c2x + 81, topY + 127, CARD_BG);

            // Fuel & Blanket slot frames (under 4 gas tanks)
            GuiHoloSC.slot(g, x + GeneratorMenu.XV_SLOT_D_X, y + GeneratorMenu.XV_SLOT_Y, menu.getSlot(0).hasItem());
            GuiHoloSC.slot(g, x + GeneratorMenu.XV_SLOT_B_X, y + GeneratorMenu.XV_SLOT_Y, menu.getSlot(1).hasItem());
            // Mini burn / blanket life progress bars below slots
            drawMiniBar(g, x + GeneratorMenu.XV_SLOT_D_X - 2, y + 157, 20, 3,
                    (float) menu.getSyncedCellBurnRemaining() / BlockEntityGeneratorSC.CELL_BURN_TICKS, ACCENT_CYAN);
            drawMiniBar(g, x + GeneratorMenu.XV_SLOT_B_X - 2, y + 157, 20, 3,
                    (float) menu.getSyncedModuleLifeRemaining() / BlockEntityGeneratorSC.MODULE_LIFE_TICKS, SOFT_GREEN);
        });

        // Pass 2: Left chamber 2.5D cutaway sprite OR readiness checklist before ignition
        if (ignited) {
            TextFitSC.drawCentered(g, font, "Камера реактора", c1x + 47, topY + 4, 88, TEXT_MAIN);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            try {
                g.blit(Gui25DSceneSC.tex("tokamak_xv", active),
                        c1x + 4, topY + 16, 86, 60, 0.0F, 0.0F, 160, 112, 160, 112);
            } finally {
                RenderSystem.disableBlend();
            }
            if (active) {
                Gui25DSceneSC.drawPulseAura(g, c1x + 47, topY + 46, 18, anim, ACCENT_VIOLET);
            }
            String modeTxt = menu.isSyncedXvH2Short() ? "Нет H2: x0.7!" : "Нагрев H2: 100%";
            TextFitSC.drawCentered(g, font, modeTxt, c1x + 47, topY + 82, 88,
                    menu.isSyncedXvH2Short() ? SOFT_AMBER : SOFT_GREEN);
            String heTxt = menu.isSyncedXvHeShort() ? "ГЕЛИЙ КОНЧИЛСЯ!" : "Крио-контур: ОК";
            TextFitSC.drawCentered(g, font, heTxt, c1x + 47, topY + 94, 88,
                    menu.isSyncedXvHeShort() ? SOFT_RED : ACCENT_CYAN);
            TextFitSC.drawCentered(g, font, "Рампа: " + (menu.getSyncedRamp() / 10) + "%",
                    c1x + 47, topY + 108, 88, TEXT_DIM);
        } else {
            TextFitSC.drawCentered(g, font, "Готовность пуска", c1x + 47, topY + 4, 88, ACCENT_CYAN);
            boolean wallsOk = Integer.bitCount(menu.getSyncedXvWallMask()) == 24 && menu.getSyncedXvCapMissing() == 0;
            boolean coilsOk = Integer.bitCount(menu.getSyncedXvCoilMask()) == 24;
            boolean storeOk = menu.getSyncedXvPortStores() > 0 && menu.getSyncedXvWeakStores() == 0;
            boolean heOk = menu.getSyncedXvPortFluid(0) >= BlockEntityGeneratorSC.BIG_HE_START;
            boolean blOk = menu.getSlot(1).hasItem() || menu.getSyncedModuleLifeRemaining() > 0;
            boolean dOk = menu.getSyncedXvPortFluid(3) > 0 || menu.getSlot(0).hasItem() || menu.getSyncedCellBurnRemaining() > 0;
            long need = menu.getSyncedEffectiveIgnitionThreshold();
            long ignEu = menu.getSyncedIgnitionEu();

            drawCheckRow(g, font, c1x + 5, topY + 16, wallsOk, "Оболочка 7x3x7");
            drawCheckRow(g, font, c1x + 5, topY + 28, coilsOk, "Катушки " + Integer.bitCount(menu.getSyncedXvCoilMask()) + "/24");
            drawCheckRow(g, font, c1x + 5, topY + 40, storeOk, "Порты EU (IV+)");
            drawCheckRow(g, font, c1x + 5, topY + 52, heOk, "Гелий >= 1000");
            drawCheckRow(g, font, c1x + 5, topY + 64, blOk, "Li-Бланкет");
            drawCheckRow(g, font, c1x + 5, topY + 76, dOk, "Дейтерий");
            TextFitSC.draw(g, font, "Розжиг: " + shortEu(ignEu) + "/" + shortEu(need), c1x + 5, topY + 92, 84,
                    ignEu >= need ? SOFT_GREEN : ACCENT_CYAN);
            drawMiniBar(g, c1x + 5, topY + 104, 84, 5,
                    need > 0L ? Math.clamp((float) ((double) ignEu / need), 0.0F, 1.0F) : 0.0F, ACCENT_CYAN);
            String sub = ev == BlockEntityGeneratorSC.EVENT_SOFT ? "Мягкий стоп (Ar)"
                    : ev == BlockEntityGeneratorSC.EVENT_BROKE ? "СРЫВ ПЛАЗМЫ!"
                    : ev == BlockEntityGeneratorSC.EVENT_PORT ? "Стоп: Порт данных"
                    : (menu.getSyncedXvPortFluid(1) >= BlockEntityGeneratorSC.BIG_H2_START ? "H2: розжиг 5M EU" : "Без H2: 10M EU");
            TextFitSC.drawCentered(g, font, sub, c1x + 47, topY + 114, 86,
                    ev != 0 ? SOFT_AMBER : TEXT_DIM);
        }

        // Center column texts
        long outEu = menu.getSyncedLastOutputEu();
        String outStr = (outEu > 0L ? "+" + formatNum(outEu) : "0") + " EU/t (" + menu.getSyncedOutputTier().name() + ")";
        TextFitSC.drawCentered(g, font, outStr, c2x + 41, topY + 3, 78, outEu > 0L ? SOFT_GREEN : TEXT_DIM);

        float stab = menu.getSyncedXvStability();
        int stabCol = stab > 40.0F ? SOFT_GREEN : stab > 20.0F ? SOFT_AMBER : SOFT_RED;
        TextFitSC.draw(g, font, "Стабильн.", c2x, topY + 16, 50, TEXT_DIM);
        TextFitSC.drawRight(g, font, String.format(Locale.ROOT, "%.0f%%", stab), c2x + 82, topY + 16, 30, stabCol);

        TextFitSC.draw(g, font, "Нагрев", c2x, topY + 67, 36, TEXT_DIM);
        TextFitSC.drawRight(g, font, menu.getSyncedHeat() + " / 1000", c2x + 82, topY + 67, 46, TEXT_MAIN);

        boolean latched = !ignited && ev != BlockEntityGeneratorSC.EVENT_NONE;
        String btnLabel = latched ? "Разрешить пуск" : ignited ? "Мягкий стоп (Ar)" : formed ? "Авто-розжиг" : "Не собран";
        TextFitSC.drawCentered(g, font, btnLabel, c2x + 41, topY + 97, 78,
                (ignited || latched) ? 0xFFFFFFFF : TEXT_DIM);

        String foot = ev == BlockEntityGeneratorSC.EVENT_BROKE ? "Выброс катушек!"
                : ev == BlockEntityGeneratorSC.EVENT_SOFT ? "Потушен Аргоном"
                : !formed ? "Вкладка Постройка"
                : active ? "Активная плазма"
                : powered ? "Зарядка розжига" : "Выключен";
        TextFitSC.drawCentered(g, font, foot, c2x + 41, topY + 117, 78,
                ev == BlockEntityGeneratorSC.EVENT_BROKE ? SOFT_RED : active ? SOFT_GREEN : TEXT_DIM);

        // Pass 3 (OUTSIDE drawManaged!): 4 canonical GuiTankGaugeSC port gas gauges (He, H2, Ar, D)
        for (int i = 0; i < 4; i++) {
            int tx = c3x + i * 19;
            int ty = topY + 10;
            int mb = menu.getSyncedXvPortFluid(i);
            int cap = Math.max(1, menu.getSyncedXvPortCap(i));
            boolean unused = menu.getSyncedXvPortCap(i) <= 0;
            FluidStack fs = mb > 0 ? new FluidStack(SCFluids.source(GAS_IDS[i]).get(), mb) : FluidStack.EMPTY;
            TextFitSC.drawCentered(g, font, GAS_SHORT[i], tx + 9, topY, 18, unused ? TEXT_DIM : TEXT_MAIN);
            GuiTankGaugeSC.drawCompact(g, tx, ty, 18, 56, fs, cap, unused);
            int pct = unused ? 0 : Math.clamp(mb * 100 / cap, 0, 100);
            TextFitSC.drawCentered(g, font, unused ? "-" : pct + "%", tx + 9, ty + 58, 19,
                    unused ? TEXT_DIM : (i == 0 && mb < 1000) ? SOFT_RED : ACCENT_CYAN);
        }

        // Translucent holo ghosts on empty Deuterium (slot 0) and Li-Blanket (slot 1) slots
        if (!menu.getSlot(0).hasItem()) {
            drawHoloGhost(g, new ItemStack(SCContent1.component(SimpleComponentId.DEUTERIUM_CELL).get()),
                    x + GeneratorMenu.XV_SLOT_D_X, y + GeneratorMenu.XV_SLOT_Y);
        }
        if (!menu.getSlot(1).hasItem()) {
            drawHoloGhost(g, new ItemStack(SCContent1.component(SimpleComponentId.LI_BLANKET_MODULE).get()),
                    x + GeneratorMenu.XV_SLOT_B_X, y + GeneratorMenu.XV_SLOT_Y);
        }
        TextFitSC.drawCentered(g, font, "Дейт.", x + GeneratorMenu.XV_SLOT_D_X + 8, y + 145, 34, TEXT_DIM);
        TextFitSC.drawCentered(g, font, "Бланк.", x + GeneratorMenu.XV_SLOT_B_X + 8, y + 145, 36, TEXT_DIM);
    }

    // ------------------------------------------------------------------ Tab 1: Постройка 7x7

    private static void renderBuildTab(
            GuiGraphics g, Font font, GeneratorMenu menu, int x, int y, int rx, int ry
    ) {
        int mapX = x + SX + 6;   // 14
        int mapY = y + SY + 16;  // 50
        int cell = 16;           // 7 * 16 = 112px

        // Layer selector buttons above 7x7 map
        String[] layerNames = {"Пол -1", "Серед. 0", "Крыша +1"};
        for (int i = 0; i < 3; i++) {
            int bx = mapX + i * 38;
            int by = y + SY + 3;
            boolean sel = buildLayer == i;
            boolean over = rx >= bx - x && rx < bx - x + 36 && ry >= by - y && ry < by - y + 11;
            g.fill(bx, by, bx + 36, by + 11, sel ? ACCENT_CYAN : over ? 0xFF5A7B90 : BTN_BORDER);
            g.fill(bx + 1, by + 1, bx + 35, by + 10, sel ? 0xFF1A4256 : over ? BTN_HOVER : BTN_BG);
            TextFitSC.drawCentered(g, font, layerNames[i], bx + 18, by + 2, 34, sel ? 0xFFFFFFFF : TEXT_MAIN);
        }

        // Pass 1: batched 7x7 cell backgrounds
        g.drawManaged(() -> {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    int cx = mapX + (dx + 3) * cell;
                    int cy = mapY + (dz + 3) * cell;
                    int kind = cellKind(menu, buildLayer, dx, dz);
                    int bg = switch (kind) {
                        case 0 -> 0xFF3A141A; // missing (red!)
                        case 1 -> 0xFF18242E; // lead shell
                        case 2 -> 0xFF282018; // tokamak coil
                        case 3 -> 0xFF2A1842; // tokamak XV core
                        default -> 0xFF142E38; // port (tank / storage)
                    };
                    int brd = kind == 0 ? SOFT_RED : CARD_BORDER;
                    g.fill(cx, cy, cx + cell - 1, cy + cell - 1, brd);
                    g.fill(cx + 1, cy + 1, cx + cell - 2, cy + cell - 2, bg);
                }
            }
        });

        // Pass 2: real 3D block icons inside cells + port label badges / red ! on missing cells
        ItemStack leadIcon = new ItemStack(SCContent1.LEAD_BLOCK.get());
        ItemStack coilIcon = new ItemStack(SCContent5.TOKAMAK_COIL.get());
        ItemStack coreIcon = new ItemStack(SCContent4.generatorBlock(GeneratorType.TOKAMAK_XV).get());
        ItemStack tankIcon = new ItemStack(SCContent3.EXTRA_TANKS.get(com.sc.block.BlockTankSC.TankTier.SUPERCONDUCTOR).get());
        ItemStack storeIcon = new ItemStack(SCContent2.ENERGY_STORAGES.get(Tier.XV).get());

        for (int dz = -3; dz <= 3; dz++) {
            for (int dx = -3; dx <= 3; dx++) {
                int cx = mapX + (dx + 3) * cell;
                int cy = mapY + (dz + 3) * cell;
                int kind = cellKind(menu, buildLayer, dx, dz);
                if (kind == 0) {
                    TextFitSC.drawCentered(g, font, "!", cx + cell / 2, cy + 4, 12, SOFT_RED);
                } else {
                    ItemStack icon = switch (kind) {
                        case 1 -> leadIcon;
                        case 2 -> coilIcon;
                        case 3 -> coreIcon;
                        default -> {
                            int wi = MultiblockReactorsSC.wallIndex(dx, dz);
                            int lbl = menu.getSyncedXvPortLabel(wi);
                            yield lbl == BlockEntityGeneratorSC.LABEL_STORE ? storeIcon : tankIcon;
                        }
                    };
                    g.pose().pushPose();
                    g.pose().translate(cx + 1, cy + 1, 0.0F);
                    g.pose().scale(0.82F, 0.82F, 1.0F);
                    g.renderItem(icon, 0, 0);
                    g.pose().popPose();
                    if (kind == 4) {
                        int wi = MultiblockReactorsSC.wallIndex(dx, dz);
                        int lbl = menu.getSyncedXvPortLabel(wi);
                        if (lbl > 0 && lbl < LABEL_SHORT.length) {
                            TextFitSC.drawCentered(g, font, LABEL_SHORT[lbl], cx + cell / 2, cy + 4, 14, 0xFFFFFFFF);
                        }
                    }
                }
            }
        }

        // Right checklist panel (x+130 .. x+272)
        int infoX = x + SX + 124;
        int infoW = SW - 128;
        int infoY = y + SY + 4;
        g.fill(infoX, infoY, infoX + infoW, infoY + 128, CARD_BORDER);
        g.fill(infoX + 1, infoY + 1, infoX + infoW - 1, infoY + 127, CARD_BG);

        int coils = Integer.bitCount(menu.getSyncedXvCoilMask());
        int walls = Integer.bitCount(menu.getSyncedXvWallMask());
        int topCnt = Long.bitCount(menu.getSyncedXvCapTop());
        int botCnt = Long.bitCount(menu.getSyncedXvCapBottom());
        int stores = menu.getSyncedXvPortStores();
        int weak = menu.getSyncedXvWeakStores();
        int tanks = menu.getSyncedXvPortTanks();

        TextFitSC.draw(g, font, "Чек-лист 7x3x7", infoX + 6, infoY + 5, infoW - 12, ACCENT_CYAN);
        drawCheckRow(g, font, infoX + 6, infoY + 18, topCnt == 49, "Крыша (+1): " + topCnt + "/49");
        drawCheckRow(g, font, infoX + 6, infoY + 30, botCnt == 49, "Пол (-1): " + botCnt + "/49");
        drawCheckRow(g, font, infoX + 6, infoY + 42, walls == 24, "Стены (0): " + walls + "/24");
        drawCheckRow(g, font, infoX + 6, infoY + 54, coils == 24, "Катушки: " + coils + "/24");
        drawCheckRow(g, font, infoX + 6, infoY + 66, stores > 0 && weak == 0,
                weak > 0 ? "Накопит. < IV!" : "Накопит. IV+: " + stores + "/4");
        drawCheckRow(g, font, infoX + 6, infoY + 78, tanks > 0, "Баки-порты: " + tanks + "/8");
        drawCheckRow(g, font, infoX + 6, infoY + 90, menu.isSyncedXvPermitted(),
                "Порты данн.: " + menu.getSyncedXvDataPorts());

        // "Подсветить в мире" button
        int hbx = infoX + 6, hby = infoY + 106, hbw = infoW - 12, hbh = 15;
        boolean hbOver = rx >= hbx - x && rx < hbx - x + hbw && ry >= hby - y && ry < hby - y + hbh;
        g.fill(hbx, hby, hbx + hbw, hby + hbh, hbOver ? ACCENT_CYAN : BTN_BORDER);
        g.fill(hbx + 1, hby + 1, hbx + hbw - 1, hby + hbh - 1, hbOver ? BTN_HOVER : BTN_BG);
        TextFitSC.drawCentered(g, font, "Подсветить в мире", hbx + hbw / 2, hby + 4, hbw - 4,
                hbOver ? 0xFFFFFFFF : TEXT_MAIN);
    }

    // ------------------------------------------------------------------ Tab 2: Порты и Защита

    private static void renderPortsTab(
            GuiGraphics g, Font font, GeneratorMenu menu, int x, int y, int rx, int ry
    ) {
        int lx = x + SX + 4;    // 12, w=132
        int rx0 = x + SX + 140; // 148, w=124
        int ty = y + SY + 4;    // 38

        g.drawManaged(() -> {
            g.fill(lx, ty, lx + 132, ty + 128, CARD_BORDER);
            g.fill(lx + 1, ty + 1, lx + 131, ty + 127, CARD_BG);
            g.fill(rx0, ty, rx0 + 124, ty + 62, CARD_BORDER);
            g.fill(rx0 + 1, ty + 1, rx0 + 123, ty + 61, CARD_BG);
            g.fill(rx0, ty + 66, rx0 + 124, ty + 128, CARD_BORDER);
            g.fill(rx0 + 1, ty + 67, rx0 + 123, ty + 127, CARD_BG);
        });

        // Left: 4 port gas endurance cards
        TextFitSC.draw(g, font, "Газовые порты (баки в стене)", lx + 5, ty + 5, 122, ACCENT_CYAN);
        double fm = Math.max(0.01D, menu.getSyncedFuelPercent() / 100.0D);
        for (int i = 0; i < 4; i++) {
            int rowY = ty + 18 + i * 26;
            int mb = menu.getSyncedXvPortFluid(i);
            int cap = menu.getSyncedXvPortCap(i);
            boolean has = cap > 0;
            String endur;
            if (!has) {
                endur = "Нет бака в стене";
            } else if (i == 0) {
                double sec = mb / (BlockEntityGeneratorSC.BIG_HE_PER_TICK * 20.0D);
                endur = "Хватит: " + formatTime(sec) + (sec < 300.0D ? " (!)" : "");
            } else if (i == 1) {
                double sec = mb / (BlockEntityGeneratorSC.BIG_H2_PER_TICK * 20.0D);
                endur = "Хватит: " + formatTime(sec) + (mb < 50 ? " (x0.7)" : "");
            } else if (i == 2) {
                int stops = mb / BlockEntityGeneratorSC.BIG_ARGON_STOP;
                endur = "Мягких стопов: " + stops;
            } else {
                double sec = mb / (BlockEntityGeneratorSC.BIG_D_PER_TICK * fm * 20.0D);
                endur = "Хватит: " + formatTime(sec);
            }
            int col = !has ? TEXT_DIM : (i == 0 && mb < 1000) ? SOFT_RED : (i == 2 && mb < 1000) ? SOFT_AMBER : TEXT_MAIN;
            TextFitSC.draw(g, font, GAS_FULL[i], lx + 5, rowY, 74, col);
            TextFitSC.drawRight(g, font, has ? shortMb(mb) + "/" + shortMb(cap) : "-", lx + 127, rowY, 50, ACCENT_CYAN);
            TextFitSC.draw(g, font, endur, lx + 5, rowY + 10, 122, TEXT_DIM);
        }

        // Top-right: Port Energy Storages summary
        TextFitSC.draw(g, font, "Накопители в стене", rx0 + 5, ty + 5, 114, ACCENT_CYAN);
        int stores = menu.getSyncedXvPortStores();
        long have = menu.getSyncedXvStoresHave();
        long max = menu.getSyncedXvStoresMax();
        TextFitSC.draw(g, font, "Порты EU: " + stores + " / 4 (IV+)", rx0 + 5, ty + 18, 114,
                stores > 0 ? SOFT_GREEN : SOFT_RED);
        TextFitSC.draw(g, font, "Заряд: " + shortEu(have) + " / " + shortEu(max), rx0 + 5, ty + 30, 114, TEXT_MAIN);
        TextFitSC.draw(g, font, "Вывод: " + menu.getSyncedOutputTier().name()
                + (menu.isSyncedXvSvOut() ? " (SV линия)" : " (станд. XV)"),
                rx0 + 5, ty + 42, 114, menu.isSyncedXvSvOut() ? ACCENT_VIOLET : SOFT_AMBER);
        drawMiniBar(g, rx0 + 5, ty + 54, 114, 4,
                max > 0L ? Math.clamp((float) ((double) have / max), 0.0F, 1.0F) : 0.0F, 0xFFE6C850);

        // Bottom-right: Protection & Radiation
        int py = ty + 66;
        TextFitSC.draw(g, font, "Защита и радиация", rx0 + 5, py + 5, 114, ACCENT_CYAN);
        boolean arReady = menu.getSyncedXvPortFluid(2) >= BlockEntityGeneratorSC.BIG_ARGON_STOP;
        TextFitSC.draw(g, font, "Аргон (<10%): " + (arReady ? "Готов" : "Мало Ar!"),
                rx0 + 5, py + 18, 114, arReady ? SOFT_GREEN : SOFT_RED);
        boolean burst = menu.getSyncedXvBurstTicks() > 0;
        String radStr = burst ? "ВЫБРОС: 25 рад/с (24 бл)"
                : menu.isSyncedRadShielded() ? "Рад. защита: активна"
                : menu.isSyncedIgnited() ? "Фон: 12 рад/с (20 бл)" : "Фон: 0 рад/с";
        TextFitSC.draw(g, font, radStr, rx0 + 5, py + 30, 114,
                burst ? SOFT_RED : menu.isSyncedRadShielded() ? SOFT_GREEN : TEXT_DIM);
        int ev = menu.getSyncedXvEvent();
        String evStr = switch (ev) {
            case BlockEntityGeneratorSC.EVENT_SOFT -> "Стоп: Аргон-тушение";
            case BlockEntityGeneratorSC.EVENT_BROKE -> "Авария: срыв плазмы!";
            case BlockEntityGeneratorSC.EVENT_PORT -> "Стоп: Порт данных";
            default -> "Состояние: штатно";
        };
        TextFitSC.draw(g, font, evStr, rx0 + 5, py + 43, 114, ev == 0 ? SOFT_GREEN : SOFT_AMBER);
    }

    // ------------------------------------------------------------------ Input & Tooltips

    static boolean mouseClicked(
            GeneratorMenu menu, double mouseX, double mouseY, int button, int leftPos, int topPos
    ) {
        if (button != 0) return false;
        int rx = (int) (mouseX - leftPos);
        int ry = (int) (mouseY - topPos);

        // 1. Top 3 tabs
        if (ry >= TAB_Y && ry < TAB_Y + TAB_H && rx >= SX && rx < SX + SW) {
            int clicked = Math.clamp((rx - SX) * TABS.length / SW, 0, TABS.length - 1);
            if (clicked != menu.getXvActiveTab()) {
                menu.setXvActiveTab(clicked);
                SCNetwork.sendButtonClick(menu.containerId, menu.getBlockPos(), GeneratorMenu.BTN_XV_TAB, clicked);
            }
            return true;
        }

        int tab = menu.getXvActiveTab();
        if (tab == 0) {
            // Soft Stop / Allow Restart button
            int bx = SX + 102;
            int by = SY + 4 + 93;
            boolean latched = !menu.isSyncedIgnited() && menu.getSyncedXvEvent() != BlockEntityGeneratorSC.EVENT_NONE;
            if ((menu.isSyncedIgnited() || latched) && rx >= bx && rx < bx + 82 && ry >= by && ry < by + 16) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getBlockPos(), GeneratorMenu.BTN_XV_SOFT_STOP, 0);
                return true;
            }
        } else if (tab == 1) {
            // Layer buttons (Пол -1 / Серед. 0 / Крыша +1)
            int mapX = SX + 6;
            int ly = SY + 3;
            for (int i = 0; i < 3; i++) {
                int bx = mapX + i * 38;
                if (rx >= bx && rx < bx + 36 && ry >= ly && ry < ly + 11) {
                    buildLayer = i;
                    return true;
                }
            }
            // "Подсветить в мире" button
            int infoX = SX + 124;
            int infoW = SW - 128;
            int hbx = infoX + 6, hby = SY + 4 + 106, hbw = infoW - 12, hbh = 15;
            if (rx >= hbx && rx < hbx + hbw && ry >= hby && ry < hby + hbh) {
                highlightStructureInWorld(menu);
                return true;
            }
        }
        return false;
    }

    static void renderTooltip(
            GuiGraphics g, Font font, GeneratorMenu menu, GuiPowerSC powerWidget,
            @Nullable Slot hoveredSlot, int x, int y, int mouseX, int mouseY
    ) {
        int rx = mouseX - x;
        int ry = mouseY - y;

        // Power / Redstone buttons tooltip
        List<Component> pTip = powerWidget.tooltip(rx - SHIFT_X, ry);
        if (!pTip.isEmpty()) {
            g.renderComponentTooltip(font, pTip, mouseX, mouseY);
            return;
        }

        // Right energy gauge tooltip (port storages)
        if (rx >= SCMenuLayout.Q_GAUGE_X && rx < SCMenuLayout.Q_GAUGE_X + SCMenuLayout.GAUGE_W
                && ry >= SCMenuLayout.POWER_GAUGE_Y && ry < SCMenuLayout.POWER_GAUGE_Y + SCMenuLayout.Q_GAUGE_H) {
            g.renderComponentTooltip(font, List.of(
                    Component.literal("Накопители в стене (" + menu.getSyncedXvPortStores() + "/4)").withStyle(ChatFormatting.AQUA),
                    Component.literal(formatNum(menu.getSyncedXvStoresHave()) + " / " + formatNum(menu.getSyncedXvStoresMax()) + " EU")
                            .withStyle(ChatFormatting.WHITE),
                    Component.literal("Вывод: " + formatNum(menu.getSyncedLastOutputEu()) + " EU/t (" + menu.getSyncedOutputTier().name() + ")")
                            .withStyle(ChatFormatting.GREEN)
            ), mouseX, mouseY);
            return;
        }

        if (menu.getXvActiveTab() == 0) {
            // 4 port gas gauge tooltips (full Russian names!)
            int c3x = SX + 188;
            int ty = SY + 14;
            for (int i = 0; i < 4; i++) {
                int tx = c3x + i * 19;
                if (rx >= tx && rx < tx + 18 && ry >= ty - 10 && ry < ty + 66) {
                    int mb = menu.getSyncedXvPortFluid(i);
                    int cap = menu.getSyncedXvPortCap(i);
                    List<Component> lines = new ArrayList<>();
                    lines.add(Component.literal(GAS_FULL[i]).withStyle(ChatFormatting.WHITE));
                    if (cap <= 0) {
                        lines.add(Component.literal("Нет бака-порта в стене 7x3x7").withStyle(ChatFormatting.RED));
                    } else {
                        lines.add(Component.literal(formatNum(mb) + " / " + formatNum(cap) + " мБ").withStyle(ChatFormatting.AQUA));
                    }
                    String role = switch (i) {
                        case 0 -> "Охлаждение катушек (3 мБ/t, пуск >= 1000 мБ)";
                        case 1 -> "Нагрев плазмы (1 мБ/t; 50 мБ снижают розжиг до 5M EU)";
                        case 2 -> "Аварийный мягкий стоп (1000 мБ при стабильности < 10%)";
                        default -> "Основное топливо (0.5 мБ/t, приоритет перед капсулами)";
                    };
                    lines.add(Component.literal(role).withStyle(ChatFormatting.GRAY));
                    g.renderComponentTooltip(font, lines, mouseX, mouseY);
                    return;
                }
            }
            if (hoveredSlot != null && !hoveredSlot.hasItem()) {
                if (hoveredSlot.index == 0) {
                    g.renderComponentTooltip(font, List.of(
                            Component.literal("Ячейка дейтерия (резерв)").withStyle(ChatFormatting.AQUA),
                            Component.literal("Расходуется x12 быстрее, если нет дейтерия в баке-порте").withStyle(ChatFormatting.GRAY)
                    ), mouseX, mouseY);
                    return;
                }
                if (hoveredSlot.index == 1) {
                    g.renderComponentTooltip(font, List.of(
                            Component.literal("Литиевый бланкет-модуль").withStyle(ChatFormatting.GREEN),
                            Component.literal("Обязателен для работы (износ x2 от нагрузки)").withStyle(ChatFormatting.GRAY)
                    ), mouseX, mouseY);
                    return;
                }
            }
        }
    }

    // ------------------------------------------------------------------ Helpers

    private static int cellKind(GeneratorMenu menu, int layer, int dx, int dz) {
        if (layer != 1) {
            int bit = (dz + 3) * 7 + (dx + 3);
            long mask = layer == 2 ? menu.getSyncedXvCapTop() : menu.getSyncedXvCapBottom();
            return ((mask >>> bit) & 1L) != 0L ? 1 : 0;
        }
        if (dx == 0 && dz == 0) return 3;
        if (Math.abs(dx) < 3 && Math.abs(dz) < 3) {
            int ci = MultiblockReactorsSC.coilIndex(dx, dz);
            return ((menu.getSyncedXvCoilMask() >>> ci) & 1) != 0 ? 2 : 0;
        }
        int wi = MultiblockReactorsSC.wallIndex(dx, dz);
        if (((menu.getSyncedXvPortMask() >>> wi) & 1) != 0) return 4;
        return ((menu.getSyncedXvWallMask() >>> wi) & 1) != 0 ? 1 : 0;
    }

    private static void highlightStructureInWorld(GeneratorMenu menu) {
        BlockPos c = menu.getBlockPos();
        List<BlockPos> missing = new ArrayList<>();
        for (int dy = -1; dy <= 1; dy++) {
            int lyr = dy + 1;
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    if (cellKind(menu, lyr, dx, dz) == 0) {
                        missing.add(c.offset(dx, dy, dz));
                    }
                }
            }
        }
        if (!missing.isEmpty()) {
            FactoryHighlightRendererSC.highlight(missing, 0xFFFF5A5A, 10_000L);
        } else {
            List<BlockPos> corners = List.of(
                    c.offset(-3, -1, -3), c.offset(3, -1, -3), c.offset(-3, -1, 3), c.offset(3, -1, 3),
                    c.offset(-3, 1, -3), c.offset(3, 1, -3), c.offset(-3, 1, 3), c.offset(3, 1, 3)
            );
            FactoryHighlightRendererSC.highlight(corners, 0xFF56CCE8, 10_000L);
        }
    }

    private static void drawCheckRow(GuiGraphics g, Font font, int x, int y, boolean ok, String text) {
        g.fill(x, y + 2, x + 4, y + 6, ok ? SOFT_GREEN : SOFT_RED);
        TextFitSC.draw(g, font, text, x + 7, y, 126, ok ? TEXT_MAIN : SOFT_AMBER);
    }

    private static void drawMiniBar(GuiGraphics g, int x, int y, int w, int h, float frac, int col) {
        g.fill(x, y, x + w, y + h, 0xFF1A2A36);
        int fw = Math.clamp(Math.round((w - 2) * Math.clamp(frac, 0.0F, 1.0F)), 0, Math.max(0, w - 2));
        if (fw > 0) g.fill(x + 1, y + 1, x + 1 + fw, y + h - 1, col);
    }

    private static void drawHoloGhost(GuiGraphics g, ItemStack ghost, int x, int y) {
        if (ghost.isEmpty()) return;
        g.renderItem(ghost, x, y);
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 200.0F);
        g.fill(x, y, x + 16, y + 16, 0xA8101C26);
        g.pose().popPose();
    }

    private static String formatTime(double seconds) {
        long t = Math.max(0L, (long) Math.ceil(seconds));
        if (t >= 3600L) return (t / 3600L) + " ч";
        if (t >= 60L) return (t / 60L) + " мин";
        return t + " с";
    }

    private static String shortMb(int mb) {
        return mb >= 1000 ? (mb / 1000) + "в" : mb + "мБ";
    }

    private static String shortEu(long v) {
        if (v >= 1_000_000_000L) return String.format(Locale.ROOT, "%.1fG", v / 1e9D);
        if (v >= 1_000_000L) return String.format(Locale.ROOT, "%.1fM", v / 1e6D);
        if (v >= 1_000L) return (v / 1000L) + "k";
        return Long.toString(v);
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
