package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.blockentity.MultiblockReactorsSC;
import com.sc.blockentity.SingularReactorStateSC;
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
 * #9 Singular Reactor (SV, 7x5x7, 131 072..196 608 EU/t) — GUI Variant 2 "Singularity Control Room with Tabs":
 * - Wide 316x264 industrial slate console with signature SV crimson accents.
 * - 3 tabs: "Сингулярность" | "Постройка 7x7x5" | "Порты и Защита".
 * - Tab 0 ("Сингулярность"): 2.5D black hole cutaway with glowing accretion disk between two gravity coil rings
 *   (or pre-ignition checklist + 700M EU charge / 30s compression bar), 60-second Mass graph with 40-70% safe corridor,
 *   Containment 0-100% bar, Hawking temperature (billions K), "Зажечь / Стоп (Ar) / Разрешить пуск",
 *   "Подача: Эконом/Норма/Форсаж" and "Авто" toggles, 3 canonical vertical port gas gauges (He/D/Ar),
 *   Matter Capsule slot with holo ghost + injector bar, and compact Singular Matter byproduct tank.
 * - Tab 1 ("Постройка 7x7x5"): 5-layer 7x7 blueprint (Пол -2 .. Крыша +2) with real 3D block icons,
 *   port labels, red error/junk markers, readiness checklist, and "Подсветить в мире".
 * - Tab 2 ("Порты и Защита"): detailed He/D/Ar endurance & capsule reserve estimates, Singular Matter tank & ports,
 *   Port Energy Storage summary, and radiation / Argon quench / gravity pull safety panel.
 * - Bottom panel: 9x4 player inventory (left) + 2x2 "Модернизации" upgrades (right) + right power column.
 * Pure GuiGraphics, batched g.drawManaged(), shader-safe, 100% Russian.
 */
final class SingularReactorViewSC {

    private static final int SHIFT_X = SCMenuLayout.Q_GAUGE_X - SCMenuLayout.GAUGE_X; // 68
    private static final int SX = SCMenuLayout.Q_SCREEN_X;        // 8
    private static final int SY = SCMenuLayout.Q_SCREEN_Y;        // 34
    private static final int SW = SCMenuLayout.Q_SCREEN_W;        // 268
    private static final int SH = SCMenuLayout.Q_SCREEN_H_SHORT;  // 136
    private static final int TAB_Y = SCMenuLayout.Q_TAB_Y;        // 20
    private static final int TAB_H = SCMenuLayout.Q_TAB_H;        // 14

    private static final int SV_CRIMSON = 0xFFFF4658;
    private static final int SV_DARK = 0xFF7C1C28;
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

    private static final String[] TABS = {"Сингулярность", "Постройка 7x7x5", "Порты и Защита"};
    private static final String[] GAS_SHORT = {"He", "D", "Ar"};
    private static final String[] GAS_FULL = {"Жидкий гелий", "Дейтерий", "Аргон"};
    private static final SCFluidId[] GAS_IDS = {
            SCFluidId.LIQUID_HELIUM, SCFluidId.DEUTERIUM, SCFluidId.ARGON
    };
    private static final String[] FEED_NAMES = {"Эконом", "Норма", "Форсаж"};
    private static final String[] LABEL_SHORT = {"", "He", "D", "Ar", "M", "EU", "?", "SM"};

    // Screen-local layer selector for Tab 1 (0 = floor -2, 1 = -1, 2 = center 0, 3 = +1, 4 = roof +2)
    private static int buildLayer = 2;

    private SingularReactorViewSC() {}

    static boolean handles(GeneratorType type) {
        return type == GeneratorType.SINGULAR_REACTOR;
    }

    static int powerShiftX() {
        return SHIFT_X;
    }

    static void renderBg(
            GuiGraphics g, Font font, GeneratorMenu menu, GuiPowerSC powerWidget,
            Component title, int x, int y, int mouseX, int mouseY
    ) {
        int rx = mouseX - x;
        int ry = mouseY - y;
        float anim = (System.currentTimeMillis() % 1_000_000L) / 50.0F;

        drawWideWindow(g, font, menu, title, x, y);
        drawTabs(g, font, menu, x, y, rx, ry);
        GuiHoloSC.screen(g, x + SX, y + SY, SW, SH);

        int tab = menu.getXvActiveTab();
        if (tab == 0) {
            renderSingularityTab(g, font, menu, x, y, rx, ry, anim);
        } else if (tab == 1) {
            renderBuildTab(g, font, menu, x, y, rx, ry);
        } else {
            renderPortsTab(g, font, menu, x, y);
        }

        drawUpgradesPanel(g, font, menu, x, y);

        long have = menu.getSyncedSingStoresHave();
        long max = menu.getSyncedSingStoresMax();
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
            g.fill(x + 4, y + 4, x + w - 4, y + 16, 0xFF282D38);
            g.fill(x + 4, y + 16, x + w - 4, y + 17, 0xFFF0F2F6);
            int sep = SCMenuLayout.Q_SEPARATOR_Y;
            g.fill(x + 7, y + sep, x + w - 7, y + sep + 1, 0xFF5A606A);
            g.fill(x + 7, y + sep + 1, x + w - 7, y + sep + 2, 0xFFF0F2F6);
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) {
                    pocket(g, x + GeneratorMenu.XV_INV_X + c * 18, y + GeneratorMenu.XV_INV_Y + r * 18);
                }
            }
            for (int c = 0; c < 9; c++) {
                pocket(g, x + GeneratorMenu.XV_INV_X + c * 18, y + GeneratorMenu.XV_HOTBAR_Y);
            }
            g.fill(x + 181, y + 181, x + 277, y + 258, 0xFF5A636E);
            g.fill(x + 182, y + 182, x + 276, y + 257, 0xFF9EA8B4);
            for (int i = 0; i < 4; i++) {
                pocket(g, x + GeneratorMenu.XV_UPG_X + (i % 2) * 20, y + GeneratorMenu.XV_UPG_Y + (i / 2) * 20);
            }
        });

        g.drawString(font, title, x + 9, y + 6, 0xFFE6F0FA, false);
        int bw = 24;
        int bx = x + w - 7 - bw;
        g.fill(bx, y + 5, bx + bw, y + 15, 0xFF9E1C2E);
        TextFitSC.drawCentered(g, font, "SV", bx + bw / 2, y + 6, bw - 2, 0xFFFFFFFF);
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
            int brd = sel ? SV_CRIMSON : over ? 0xFF6A5868 : 0xFF344452;
            int fill = sel ? 0xFF28141E : over ? 0xFF1A2534 : 0xFF0E1822;
            g.fill(x + tx0, y + TAB_Y, x + tx1, y + TAB_Y + TAB_H, brd);
            g.fill(x + tx0 + 1, y + TAB_Y + 1, x + tx1 - 1, y + TAB_Y + TAB_H - (sel ? 0 : 1), fill);
            TextFitSC.drawCentered(g, font, TABS[i], x + tx0 + tw / 2, y + TAB_Y + 3, tw - 4,
                    sel ? 0xFFFFFFFF : over ? TEXT_MAIN : TEXT_DIM);
        }
    }

    private static void drawUpgradesPanel(GuiGraphics g, Font font, GeneratorMenu menu, int x, int y) {
        boolean rad = menu.isSyncedRadShielded();
        int storageUp = 0;
        for (int i = 3; i < 7; i++) {
            UpgradeType t = ItemUpgradeSC.typeOf(menu.getSlot(i).getItem());
            if (t == UpgradeType.ENERGY_STORAGE) storageUp += menu.getSlot(i).getItem().getCount();
        }
        int tx = x + 230;
        int tw = 44;
        TextFitSC.draw(g, font, rad ? "Рад:ОК" : "Рад:-", tx, y + 196, tw, rad ? 0xFF1D6B36 : 0xFF7A262A);
        TextFitSC.draw(g, font, "Хран:" + storageUp, tx, y + 209, tw, 0xFF1C242E);
        TextFitSC.draw(g, font, "Тир:SV", tx, y + 222, tw, 0xFF7C1C28);
    }

    // ------------------------------------------------------------------ Tab 0: Сингулярность

    private static void renderSingularityTab(
            GuiGraphics g, Font font, GeneratorMenu menu, int x, int y, int rx, int ry, float anim
    ) {
        int phase = menu.getSyncedSingPhase();
        int ev = menu.getSyncedSingEvent();
        double mass = menu.getSyncedSingMass();
        float cont = menu.getSyncedSingContainment();
        boolean hasHole = phase == SingularReactorStateSC.PHASE_RUN
                || phase == SingularReactorStateSC.PHASE_DRAIN
                || phase == SingularReactorStateSC.PHASE_PULL;
        boolean showScene = hasHole || phase == SingularReactorStateSC.PHASE_COMPRESS;
        boolean formed = menu.isSyncedStructureValid();

        // Columns inside screen (SX=8..276, SY=34..170)
        int c1x = x + SX + 4;   // 12, w=86 -> 98
        int c2x = x + SX + 94;  // 102, w=92 -> 194
        int c3x = x + SX + 190; // 198, w=74 -> 272
        int topY = y + SY + 4;  // 38

        // Pass 1: batched cards, mass graph with 40-70% corridor, containment bar, buttons, slot frame
        g.drawManaged(() -> {
            // Left card: Singularity Chamber / Pre-ignition Checklist
            g.fill(c1x, topY, c1x + 86, topY + 128, CARD_BORDER);
            g.fill(c1x + 1, topY + 1, c1x + 85, topY + 127, CARD_BG);

            // Center output pill
            g.fill(c2x, topY, c2x + 92, topY + 14, CARD_BORDER);
            g.fill(c2x + 1, topY + 1, c2x + 91, topY + 13, menu.getSyncedLastOutputEu() > 0L ? 0xFF112A22 : PANEL_DARK);

            // Center 60-second Mass Graph (topY+25 .. topY+65, h=40)
            int gx = c2x, gy = topY + 25, gw = 92, gh = 40;
            g.fill(gx, gy, gx + gw, gy + gh, CARD_BORDER);
            g.fill(gx + 1, gy + 1, gx + gw - 1, gy + gh - 1, PANEL_DARK);
            // Green safe window 40-70% band
            int y70 = gy + gh - 2 - Math.round((gh - 4) * 0.70F);
            int y40 = gy + gh - 2 - Math.round((gh - 4) * 0.40F);
            int y20 = gy + gh - 2 - Math.round((gh - 4) * 0.20F);
            g.fill(gx + 1, y70, gx + gw - 1, y40, 0xFF0E241C);
            // Red <20% overclock/danger band
            g.fill(gx + 1, y20, gx + gw - 1, gy + gh - 1, 0xFF281018);
            // Plot 60s mass curve
            for (int ago = 0; ago < 60; ago++) {
                int v = menu.getSyncedXvStabilityAgo(ago); // shares words 42..49
                if (v < 0) continue;
                int px = gx + gw - 3 - ago * (gw - 4) / 60;
                int py = gy + gh - 3 - Math.round((gh - 5) * v / 100.0F);
                int col = v < 20 ? SV_CRIMSON : v <= 70 ? SOFT_GREEN : SOFT_AMBER;
                g.fill(px, py, px + 2, py + 2, col);
            }

            // Containment bar (topY+77 .. topY+85)
            int cx0 = c2x, cy0 = topY + 77, cw = 92, ch = 8;
            g.fill(cx0, cy0, cx0 + cw, cy0 + ch, CARD_BORDER);
            g.fill(cx0 + 1, cy0 + 1, cx0 + cw - 1, cy0 + ch - 1, PANEL_DARK);
            int cFill = Math.clamp((int) ((cw - 2) * cont / 100.0F), 0, cw - 2);
            if (cFill > 0) {
                g.fill(cx0 + 1, cy0 + 1, cx0 + 1 + cFill, cy0 + ch - 1,
                        cont > 40.0F ? SOFT_GREEN : cont > 20.0F ? SOFT_AMBER : SOFT_RED);
            }

            // Control buttons row 1 (topY+98..112): Left = Light/Stop, Right = Auto
            // Row 2 (topY+114..128): Full-width = Feed mode (Подача: Эконом / Норма / Форсаж)
            drawBtnBg(g, c2x, topY + 98, 56, 14, x, y, rx, ry,
                    hasHole || phase == SingularReactorStateSC.PHASE_COMPRESS || phase == SingularReactorStateSC.PHASE_CHARGE
                            ? SV_CRIMSON : (ev != 0 ? SOFT_GREEN : ACCENT_CYAN),
                    hasHole || phase == SingularReactorStateSC.PHASE_COMPRESS || phase == SingularReactorStateSC.PHASE_CHARGE
                            ? 0xFF5A1A22 : (ev != 0 ? 0xFF1A4628 : 0xFF143242),
                    true);
            boolean autoOn = menu.isSyncedSingAuto();
            drawBtnBg(g, c2x + 58, topY + 98, 34, 14, x, y, rx, ry,
                    autoOn ? ACCENT_CYAN : BTN_BORDER, autoOn ? 0xFF184252 : BTN_BG, true);
            drawBtnBg(g, c2x, topY + 114, 92, 14, x, y, rx, ry, BTN_BORDER, BTN_BG, true);

            // Matter Capsule slot frame + injector fill bar
            GuiHoloSC.slot(g, x + GeneratorMenu.SING_SLOT_CAP_X, y + GeneratorMenu.SING_SLOT_CAP_Y, menu.getSlot(0).hasItem());
            drawMiniBar(g, x + GeneratorMenu.SING_SLOT_CAP_X - 2, y + 151, 20, 4,
                    (float) Math.min(1.0D, menu.getSyncedSingCapsuleLeft() / SingularReactorStateSC.CAPSULE_MASS), SV_CRIMSON);
        });

        // Pass 2: Left Chamber 2.5D Sprite OR Pre-Ignition Checklist
        if (showScene) {
            TextFitSC.drawCentered(g, font, "Камера дыры", c1x + 43, topY + 4, 80, TEXT_MAIN);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            try {
                g.blit(Gui25DSceneSC.tex("singular_reactor", hasHole),
                        c1x + 3, topY + 16, 80, 56, 0.0F, 0.0F, 160, 112, 160, 112);
            } finally {
                RenderSystem.disableBlend();
            }
            if (hasHole) {
                Gui25DSceneSC.drawPulseAura(g, c1x + 43, topY + 44, 16, anim, SV_CRIMSON);
                double mul = SingularReactorStateSC.powerFactor(mass);
                TextFitSC.drawCentered(g, font, String.format(Locale.ROOT, "Множит.: x%.1f", mul),
                        c1x + 43, topY + 78, 80, mass < 0.20D ? SV_CRIMSON : SOFT_GREEN);
                TextFitSC.drawCentered(g, font, phase == SingularReactorStateSC.PHASE_DRAIN
                                ? "Сброс: " + (menu.getSyncedSingPhaseTicks() / 20) + " с"
                                : phase == SingularReactorStateSC.PHASE_PULL
                                        ? "ПРИТЯЖЕНИЕ!" : (menu.isSyncedSingNoCapsule() ? "Нет капсулы!" : "Инжектор: ОК"),
                        c1x + 43, topY + 92, 80, phase == SingularReactorStateSC.PHASE_PULL ? SOFT_RED : TEXT_MAIN);
                TextFitSC.drawCentered(g, font, menu.isSyncedSingHeShort() ? "НЕТ ГЕЛИЯ!" : "Охлажд.: ОК",
                        c1x + 43, topY + 106, 80, menu.isSyncedSingHeShort() ? SOFT_RED : ACCENT_CYAN);
            } else {
                // PHASE_COMPRESS
                int leftSec = Math.max(0, menu.getSyncedSingPhaseTicks() / 20);
                TextFitSC.drawCentered(g, font, "Сжатие: " + leftSec + " с", c1x + 43, topY + 78, 80, SV_CRIMSON);
                float cp = 1.0F - menu.getSyncedSingPhaseTicks() / (float) SingularReactorStateSC.COMPRESS_TICKS;
                drawMiniBar(g, c1x + 6, topY + 92, 74, 6, cp, SV_CRIMSON);
                TextFitSC.drawCentered(g, font, "Рождение ядра...", c1x + 43, topY + 104, 80, TEXT_DIM);
            }
        } else {
            TextFitSC.drawCentered(g, font, "Пуск 7x5x7", c1x + 43, topY + 4, 80, SV_CRIMSON);
            boolean coilsOk = Integer.bitCount(menu.getSyncedSingCoilMask()) == 16;
            boolean storeOk = menu.getSyncedSingPortStores() > 0 && menu.getSyncedSingWeakStores() == 0;
            boolean heOk = menu.getSyncedSingPortFluid(0) >= SingularReactorStateSC.HE_START;
            boolean dOk = menu.getSyncedSingPortFluid(1) >= SingularReactorStateSC.D_IGNITION;
            boolean capOk = menu.getSlot(0).hasItem();
            long ignEu = menu.getSyncedIgnitionEu();

            drawCheckRow(g, font, c1x + 4, topY + 16, formed, "Корпус 7x5x7");
            drawCheckRow(g, font, c1x + 4, topY + 27, coilsOk, "Грави: " + Integer.bitCount(menu.getSyncedSingCoilMask()) + "/16");
            drawCheckRow(g, font, c1x + 4, topY + 38, storeOk, "Порты EU IV+");
            drawCheckRow(g, font, c1x + 4, topY + 49, heOk, "He >= 8 000");
            drawCheckRow(g, font, c1x + 4, topY + 60, dOk, "D >= 50 000");
            drawCheckRow(g, font, c1x + 4, topY + 71, capOk, "Капсула мат.");
            TextFitSC.draw(g, font, shortEu(ignEu) + " / 700M", c1x + 4, topY + 86, 78,
                    ignEu >= SingularReactorStateSC.IGNITION_EU ? SOFT_GREEN : SV_CRIMSON);
            drawMiniBar(g, c1x + 4, topY + 98, 78, 5,
                    (float) Math.min(1.0D, (double) ignEu / SingularReactorStateSC.IGNITION_EU), SV_CRIMSON);
            String stTxt = ev == SingularReactorStateSC.EVENT_SOFT ? "Мягкий стоп"
                    : ev == SingularReactorStateSC.EVENT_EJECT ? "СРЫВ ЯДРА!"
                    : ev == SingularReactorStateSC.EVENT_EVAP ? "ИСПАРЕНИЕ!"
                    : phase == SingularReactorStateSC.PHASE_CHARGE ? "Зарядка 700M..." : "Готов к пуску";
            TextFitSC.drawCentered(g, font, stTxt, c1x + 43, topY + 112, 80, ev != 0 ? SOFT_AMBER : TEXT_DIM);
        }

        // Center texts
        long outEu = menu.getSyncedLastOutputEu();
        TextFitSC.drawCentered(g, font, (outEu > 0L ? "+" + formatNum(outEu) : "0") + " EU/t (SV)",
                c2x + 46, topY + 3, 88, outEu > 0L ? SOFT_GREEN : TEXT_DIM);
        TextFitSC.draw(g, font, "Масса", c2x, topY + 16, 40, TEXT_DIM);
        TextFitSC.drawRight(g, font, hasHole ? String.format(Locale.ROOT, "%.1f%%", mass * 100.0D) : "-",
                c2x + 92, topY + 16, 46, mass < 0.20D && hasHole ? SV_CRIMSON : SOFT_GREEN);

        TextFitSC.draw(g, font, "Удержание", c2x, topY + 67, 56, TEXT_DIM);
        TextFitSC.drawRight(g, font, String.format(Locale.ROOT, "%.0f%%", cont), c2x + 92, topY + 67, 34,
                cont > 40.0F ? SOFT_GREEN : cont > 20.0F ? SOFT_AMBER : SOFT_RED);

        String hawk = hasHole
                ? String.format(Locale.ROOT, "Хокинг: %.1f млрд K", SingularReactorStateSC.hawkingBillionK(mass))
                : "Хокинг: нет дыры";
        TextFitSC.draw(g, font, hawk, c2x, topY + 87, 92, hasHole ? SV_CRIMSON : TEXT_DIM);

        String mainBtn = ev != 0 && phase == SingularReactorStateSC.PHASE_IDLE ? "Разрешить"
                : phase == SingularReactorStateSC.PHASE_IDLE ? "Зажечь"
                : phase == SingularReactorStateSC.PHASE_CHARGE ? "Отмена"
                : phase == SingularReactorStateSC.PHASE_DRAIN ? "Сброс..." : "Стоп (Ar)";
        TextFitSC.drawCentered(g, font, mainBtn, c2x + 28, topY + 101, 52, 0xFFFFFFFF);
        TextFitSC.drawCentered(g, font, "Авто", c2x + 75, topY + 101, 30,
                menu.isSyncedSingAuto() ? 0xFFFFFFFF : TEXT_DIM);
        TextFitSC.drawCentered(g, font, "Подача: " + FEED_NAMES[menu.getSyncedSingFeedMode()],
                c2x + 46, topY + 117, 88, TEXT_MAIN);

        // Pass 3 (OUTSIDE drawManaged!): 3 canonical vertical port gas gauges (He, D, Ar) + compact Singular Matter tank!
        for (int i = 0; i < 3; i++) {
            int tx = c3x + i * 24;
            int ty = topY + 10;
            int mb = menu.getSyncedSingPortFluid(i);
            int cap = Math.max(1, menu.getSyncedSingPortCap(i));
            boolean unused = menu.getSyncedSingPortCap(i) <= 0;
            FluidStack fs = mb > 0 ? new FluidStack(SCFluids.source(GAS_IDS[i]).get(), mb) : FluidStack.EMPTY;
            TextFitSC.drawCentered(g, font, GAS_SHORT[i], tx + 11, topY, 22, unused ? TEXT_DIM : TEXT_MAIN);
            GuiTankGaugeSC.drawCompact(g, tx, ty, 22, 56, fs, cap, unused);
            int pct = unused ? 0 : Math.clamp(mb * 100 / cap, 0, 100);
            TextFitSC.drawCentered(g, font, unused ? "-" : pct + "%", tx + 11, ty + 58, 22,
                    unused ? TEXT_DIM : (i == 0 && mb < SingularReactorStateSC.HE_START) ? SOFT_RED : ACCENT_CYAN);
        }

        // Translucent holo ghost on empty Matter Capsule slot (slot 0)
        if (!menu.getSlot(0).hasItem()) {
            drawHoloGhost(g, new ItemStack(SCContent1.component(SimpleComponentId.MATTER_CAPSULE).get()),
                    x + GeneratorMenu.SING_SLOT_CAP_X, y + GeneratorMenu.SING_SLOT_CAP_Y);
        }
        TextFitSC.drawCentered(g, font, "Капсула", x + GeneratorMenu.SING_SLOT_CAP_X + 8, y + 121, 40, TEXT_DIM);

        // Compact Singular Matter byproduct tank right beside Capsule slot (x=242, y=128, w=26, h=36)
        int smMb = menu.getSyncedSingSmStored();
        FluidStack smFs = smMb > 0 ? new FluidStack(SCFluids.source(SCFluidId.SINGULAR_MATTER).get(), smMb) : FluidStack.EMPTY;
        TextFitSC.drawCentered(g, font, "Синг.", x + 255, y + 121, 34, ACCENT_VIOLET);
        GuiTankGaugeSC.drawCompact(g, x + 245, y + 130, 20, 34, smFs, SingularReactorStateSC.SM_TANK, false);
    }

    // ------------------------------------------------------------------ Tab 1: Постройка 7x7x5

    private static void renderBuildTab(
            GuiGraphics g, Font font, GeneratorMenu menu, int x, int y, int rx, int ry
    ) {
        int mapX = x + SX + 6;   // 14
        int mapY = y + SY + 16;  // 50
        int cell = 16;           // 7*16 = 112

        // 5 layer buttons (-2, -1, 0, +1, +2)
        String[] layers = {"-2", "-1", "0", "+1", "+2"};
        for (int i = 0; i < 5; i++) {
            int bx = mapX + i * 23;
            int by = y + SY + 3;
            boolean sel = buildLayer == i;
            boolean over = rx >= bx - x && rx < bx - x + 21 && ry >= by - y && ry < by - y + 11;
            g.fill(bx, by, bx + 21, by + 11, sel ? SV_CRIMSON : over ? 0xFF6A5868 : BTN_BORDER);
            g.fill(bx + 1, by + 1, bx + 20, by + 10, sel ? SV_DARK : over ? BTN_HOVER : BTN_BG);
            TextFitSC.drawCentered(g, font, layers[i], bx + 10, by + 2, 19, sel ? 0xFFFFFFFF : TEXT_MAIN);
        }

        // Pass 1: batched 7x7 cells
        g.drawManaged(() -> {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    int cx = mapX + (dx + 3) * cell;
                    int cy = mapY + (dz + 3) * cell;
                    int kind = cellKind(menu, buildLayer, dx, dz);
                    int bg = switch (kind) {
                        case 0, 6 -> 0xFF3A1218; // missing or junk in chamber (red!)
                        case 1 -> 0xFF18242E;    // lead shell
                        case 2 -> 0xFF341822;    // gravity coil
                        case 3 -> 0xFF281238;    // singular core
                        case 4 -> 0xFF142E38;    // port
                        default -> 0xFF0A141C;   // clean empty chamber air
                    };
                    int brd = (kind == 0 || kind == 6) ? SOFT_RED : CARD_BORDER;
                    g.fill(cx, cy, cx + cell - 1, cy + cell - 1, brd);
                    g.fill(cx + 1, cy + 1, cx + cell - 2, cy + cell - 2, bg);
                }
            }
        });

        // Pass 2: real 3D block icons
        ItemStack leadIcon = new ItemStack(SCContent1.LEAD_BLOCK.get());
        ItemStack coilIcon = new ItemStack(SCContent5.GRAVITY_COIL.get());
        ItemStack coreIcon = new ItemStack(SCContent4.generatorBlock(GeneratorType.SINGULAR_REACTOR).get());
        ItemStack tankIcon = new ItemStack(SCContent3.EXTRA_TANKS.get(com.sc.block.BlockTankSC.TankTier.SINGULAR).get());
        ItemStack storeIcon = new ItemStack(SCContent2.ENERGY_STORAGES.get(Tier.SV).get());
        ItemStack capPortIcon = new ItemStack(SCContent5.CAPSULE_PORT.get());

        for (int dz = -3; dz <= 3; dz++) {
            for (int dx = -3; dx <= 3; dx++) {
                int cx = mapX + (dx + 3) * cell;
                int cy = mapY + (dz + 3) * cell;
                int kind = cellKind(menu, buildLayer, dx, dz);
                if (kind == 0 || kind == 6) {
                    TextFitSC.drawCentered(g, font, kind == 6 ? "X" : "!", cx + cell / 2, cy + 4, 12, SOFT_RED);
                } else if (kind != 5) {
                    int dy = buildLayer - 2;
                    int lbl = 0;
                    if (kind == 4) {
                        int cellIdx = (dy + 1) * 24 + MultiblockReactorsSC.wallIndex(dx, dz);
                        lbl = menu.getSyncedSingWallLabel(cellIdx);
                    }
                    ItemStack icon = switch (kind) {
                        case 1 -> leadIcon;
                        case 2 -> coilIcon;
                        case 3 -> coreIcon;
                        default -> lbl == SingularReactorStateSC.LABEL_STORE ? storeIcon
                                : lbl == SingularReactorStateSC.LABEL_CAPSULE ? capPortIcon : tankIcon;
                    };
                    g.pose().pushPose();
                    g.pose().translate(cx + 1, cy + 1, 0.0F);
                    g.pose().scale(0.82F, 0.82F, 1.0F);
                    g.renderItem(icon, 0, 0);
                    g.pose().popPose();
                    if (kind == 4 && lbl > 0 && lbl < LABEL_SHORT.length) {
                        TextFitSC.drawCentered(g, font, LABEL_SHORT[lbl], cx + cell / 2, cy + 4, 14, 0xFFFFFFFF);
                    }
                }
            }
        }

        // Right checklist panel
        int infoX = x + SX + 124;
        int infoW = SW - 128;
        int infoY = y + SY + 4;
        g.fill(infoX, infoY, infoX + infoW, infoY + 128, CARD_BORDER);
        g.fill(infoX + 1, infoY + 1, infoX + infoW - 1, infoY + 127, CARD_BG);

        int coils = Integer.bitCount(menu.getSyncedSingCoilMask());
        int walls = Integer.bitCount(menu.getSyncedSingWallMask(0))
                + Integer.bitCount(menu.getSyncedSingWallMask(1))
                + Integer.bitCount(menu.getSyncedSingWallMask(2));
        int topCnt = Long.bitCount(menu.getSyncedSingCapTop());
        int botCnt = Long.bitCount(menu.getSyncedSingCapBottom());
        boolean chamberClean = menu.getSyncedSingJunkMask(0) == 0
                && menu.getSyncedSingJunkMask(1) == 0 && menu.getSyncedSingJunkMask(2) == 0;
        int stores = menu.getSyncedSingPortStores();
        int weak = menu.getSyncedSingWeakStores();

        TextFitSC.draw(g, font, "Чек-лист 7x5x7", infoX + 6, infoY + 5, infoW - 12, SV_CRIMSON);
        drawCheckRow(g, font, infoX + 6, infoY + 18, topCnt == 49 && botCnt == 49, "Крыша/Пол: " + (topCnt + botCnt) + "/98");
        drawCheckRow(g, font, infoX + 6, infoY + 30, walls == 72, "Стены (3 яр.): " + walls + "/72");
        drawCheckRow(g, font, infoX + 6, infoY + 42, coils == 16, "Грави-катушки: " + coils + "/16");
        drawCheckRow(g, font, infoX + 6, infoY + 54, chamberClean, chamberClean ? "Камера чиста" : "Посторонний блок!");
        drawCheckRow(g, font, infoX + 6, infoY + 66, stores > 0 && weak == 0,
                weak > 0 ? "Накопит. < IV!" : "Накопит. IV+: " + stores + "/4");
        drawCheckRow(g, font, infoX + 6, infoY + 78, menu.getSyncedSingPortTanks() > 0,
                "Баки: " + menu.getSyncedSingPortTanks() + "/8 | Капс.: " + menu.getSyncedSingCapsulePorts());
        drawCheckRow(g, font, infoX + 6, infoY + 90, menu.isSyncedSingPermitted(),
                "Порты данн.: " + menu.getSyncedSingDataPorts());

        // "Подсветить в мире" button
        int hbx = infoX + 6, hby = infoY + 106, hbw = infoW - 12, hbh = 15;
        boolean hbOver = rx >= hbx - x && rx < hbx - x + hbw && ry >= hby - y && ry < hby - y + hbh;
        g.fill(hbx, hby, hbx + hbw, hby + hbh, hbOver ? SV_CRIMSON : BTN_BORDER);
        g.fill(hbx + 1, hby + 1, hbx + hbw - 1, hby + hbh - 1, hbOver ? BTN_HOVER : BTN_BG);
        TextFitSC.drawCentered(g, font, "Подсветить в мире", hbx + hbw / 2, hby + 4, hbw - 4,
                hbOver ? 0xFFFFFFFF : TEXT_MAIN);
    }

    // ------------------------------------------------------------------ Tab 2: Порты и Защита

    private static void renderPortsTab(GuiGraphics g, Font font, GeneratorMenu menu, int x, int y) {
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

        TextFitSC.draw(g, font, "Газы и Синг. материя", lx + 5, ty + 5, 122, SV_CRIMSON);
        for (int i = 0; i < 3; i++) {
            int rowY = ty + 18 + i * 26;
            int mb = menu.getSyncedSingPortFluid(i);
            int cap = menu.getSyncedSingPortCap(i);
            boolean has = cap > 0;
            String endur;
            if (!has) {
                endur = "Нет бака в стене";
            } else if (i == 0) {
                double sec = mb / (SingularReactorStateSC.HE_PER_TICK * 20.0D);
                endur = "12 мБ/t | Хватит: " + formatTime(sec);
            } else if (i == 1) {
                double sec = mb / (SingularReactorStateSC.D_PER_TICK * 20.0D);
                endur = "0.25 мБ/t | Хватит: " + formatTime(sec);
            } else {
                endur = "Мягких стопов: " + (mb / SingularReactorStateSC.ARGON_STOP);
            }
            TextFitSC.draw(g, font, GAS_FULL[i], lx + 5, rowY, 74, !has ? TEXT_DIM : TEXT_MAIN);
            TextFitSC.drawRight(g, font, has ? shortMb(mb) + "/" + shortMb(cap) : "-", lx + 127, rowY, 50, ACCENT_CYAN);
            TextFitSC.draw(g, font, endur, lx + 5, rowY + 10, 122, TEXT_DIM);
        }
        int smY = ty + 98;
        TextFitSC.draw(g, font, "Синг. материя (1 мБ/с)", lx + 5, smY, 122, ACCENT_VIOLET);
        TextFitSC.draw(g, font, "Внутри: " + menu.getSyncedSingSmStored() + " / 4000 мБ | Порты: " + menu.getSyncedSingSmPorts(),
                lx + 5, smY + 11, 122, TEXT_DIM);

        // Top-right: Port Energy Storages
        TextFitSC.draw(g, font, "Накопители в стене", rx0 + 5, ty + 5, 114, ACCENT_CYAN);
        int stores = menu.getSyncedSingPortStores();
        long have = menu.getSyncedSingStoresHave();
        long max = menu.getSyncedSingStoresMax();
        TextFitSC.draw(g, font, "Порты EU: " + stores + " / 4 (IV+)", rx0 + 5, ty + 18, 114,
                stores > 0 ? SOFT_GREEN : SOFT_RED);
        TextFitSC.draw(g, font, "Заряд: " + shortEu(have) + " / " + shortEu(max), rx0 + 5, ty + 30, 114, TEXT_MAIN);
        TextFitSC.draw(g, font, "Возврат при стопе: 20%", rx0 + 5, ty + 42, 114, SOFT_AMBER);
        drawMiniBar(g, rx0 + 5, ty + 54, 114, 4,
                max > 0L ? Math.clamp((float) ((double) have / max), 0.0F, 1.0F) : 0.0F, 0xFFE6C850);

        // Bottom-right: Protection & Radiation
        int py = ty + 66;
        TextFitSC.draw(g, font, "Защита и радиация", rx0 + 5, py + 5, 114, SV_CRIMSON);
        boolean arReady = menu.getSyncedSingPortFluid(2) >= SingularReactorStateSC.ARGON_STOP;
        TextFitSC.draw(g, font, "Аргон (<10%): " + (arReady ? "Готов" : "Мало Ar!"),
                rx0 + 5, py + 18, 114, arReady ? SOFT_GREEN : SOFT_RED);
        boolean burst = menu.getSyncedSingBurstTicks() > 0;
        double mass = menu.getSyncedSingMass();
        String radStr = burst ? "ВСПЫШКА: 25-30 рад/с!"
                : menu.isSyncedRadShielded() ? "Рад. защита: активна"
                : menu.getSyncedSingPhase() == SingularReactorStateSC.PHASE_RUN
                        ? String.format(Locale.ROOT, "Фон: %.0f рад/с (%d бл)",
                                SingularReactorStateSC.radiationLevelFor(mass),
                                SingularReactorStateSC.radiationRadiusFor(mass))
                        : "Фон: 0 рад/с";
        TextFitSC.draw(g, font, radStr, rx0 + 5, py + 30, 114,
                burst ? SOFT_RED : menu.isSyncedRadShielded() ? SOFT_GREEN : TEXT_DIM);
        int ev = menu.getSyncedSingEvent();
        String evStr = switch (ev) {
            case SingularReactorStateSC.EVENT_SOFT -> "Стоп: безопасно";
            case SingularReactorStateSC.EVENT_EJECT -> "Авария: выброс катушек!";
            case SingularReactorStateSC.EVENT_EVAP -> "Авария: испарение <5%!";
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

        // Top 3 tabs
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
            int c2x = SX + 94;
            int topY = SY + 4;
            // Main Light / Stop / Allow button
            if (rx >= c2x && rx < c2x + 56 && ry >= topY + 98 && ry < topY + 112) {
                int phase = menu.getSyncedSingPhase();
                int ev = menu.getSyncedSingEvent();
                int action = (phase == SingularReactorStateSC.PHASE_IDLE && ev == SingularReactorStateSC.EVENT_NONE) ? 0 : 1;
                SCNetwork.sendButtonClick(menu.containerId, menu.getBlockPos(), GeneratorMenu.BTN_SING_ACTION, action);
                return true;
            }
            // Auto toggle button
            if (rx >= c2x + 58 && rx < c2x + 92 && ry >= topY + 98 && ry < topY + 112) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getBlockPos(), GeneratorMenu.BTN_SING_ACTION, 3);
                return true;
            }
            // Feed mode button
            if (rx >= c2x && rx < c2x + 92 && ry >= topY + 114 && ry < topY + 128) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getBlockPos(), GeneratorMenu.BTN_SING_ACTION, 2);
                return true;
            }
        } else if (tab == 1) {
            int mapX = SX + 6;
            int ly = SY + 3;
            for (int i = 0; i < 5; i++) {
                int bx = mapX + i * 23;
                if (rx >= bx && rx < bx + 21 && ry >= ly && ry < ly + 11) {
                    buildLayer = i;
                    return true;
                }
            }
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

        List<Component> pTip = powerWidget.tooltip(rx - SHIFT_X, ry);
        if (!pTip.isEmpty()) {
            g.renderComponentTooltip(font, pTip, mouseX, mouseY);
            return;
        }

        if (rx >= SCMenuLayout.Q_GAUGE_X && rx < SCMenuLayout.Q_GAUGE_X + SCMenuLayout.GAUGE_W
                && ry >= SCMenuLayout.POWER_GAUGE_Y && ry < SCMenuLayout.POWER_GAUGE_Y + SCMenuLayout.Q_GAUGE_H) {
            g.renderComponentTooltip(font, List.of(
                    Component.literal("Накопители в стене (" + menu.getSyncedSingPortStores() + "/4)").withStyle(ChatFormatting.AQUA),
                    Component.literal(formatNum(menu.getSyncedSingStoresHave()) + " / " + formatNum(menu.getSyncedSingStoresMax()) + " EU")
                            .withStyle(ChatFormatting.WHITE),
                    Component.literal("Вывод: " + formatNum(menu.getSyncedLastOutputEu()) + " EU/t (SV)")
                            .withStyle(ChatFormatting.GREEN)
            ), mouseX, mouseY);
            return;
        }

        if (menu.getXvActiveTab() == 0) {
            int c3x = SX + 190;
            int ty = SY + 14;
            for (int i = 0; i < 3; i++) {
                int tx = c3x + i * 24;
                if (rx >= tx && rx < tx + 22 && ry >= ty - 10 && ry < ty + 66) {
                    int mb = menu.getSyncedSingPortFluid(i);
                    int cap = menu.getSyncedSingPortCap(i);
                    List<Component> lines = new ArrayList<>();
                    lines.add(Component.literal(GAS_FULL[i]).withStyle(ChatFormatting.WHITE));
                    if (cap <= 0) {
                        lines.add(Component.literal("Нет бака-порта в стене 7x5x7").withStyle(ChatFormatting.RED));
                    } else {
                        lines.add(Component.literal(formatNum(mb) + " / " + formatNum(cap) + " мБ").withStyle(ChatFormatting.AQUA));
                    }
                    String role = switch (i) {
                        case 0 -> "Охлаждение 16 грави-катушек (12 мБ/t, пуск >= 8 000 мБ)";
                        case 1 -> "Сжатие ядра (50 000 мБ на пуск + 0.25 мБ/t на удержание)";
                        default -> "Аварийный мягкий стоп (1 000 мБ при удержании < 10%)";
                    };
                    lines.add(Component.literal(role).withStyle(ChatFormatting.GRAY));
                    g.renderComponentTooltip(font, lines, mouseX, mouseY);
                    return;
                }
            }
            // Singular Matter byproduct tank tooltip
            if (rx >= 245 && rx < 265 && ry >= 121 && ry < 164) {
                g.renderComponentTooltip(font, List.of(
                        Component.literal("Сингулярная материя (побочн.)").withStyle(ChatFormatting.LIGHT_PURPLE),
                        Component.literal(formatNum(menu.getSyncedSingSmStored()) + " / 4 000 мБ").withStyle(ChatFormatting.AQUA),
                        Component.literal("1 мБ/с при работе; переливается в баки-порты с синг. материей").withStyle(ChatFormatting.GRAY)
                ), mouseX, mouseY);
                return;
            }
            if (hoveredSlot != null && hoveredSlot.index == 0 && !hoveredSlot.hasItem()) {
                g.renderComponentTooltip(font, List.of(
                        Component.literal("Капсула материи").withStyle(ChatFormatting.RED),
                        Component.literal("Затравка при сжатии (1 шт.) и подпитка массы (+10% за капсулу)").withStyle(ChatFormatting.GRAY)
                ), mouseX, mouseY);
            }
        }
    }

    // ------------------------------------------------------------------ Helpers

    private static int cellKind(GeneratorMenu menu, int layer0to4, int dx, int dz) {
        int dy = layer0to4 - 2;
        int role = SingularReactorStateSC.cellRole(dx, dy, dz);
        return switch (role) {
            case 0 -> {
                int bit = (dz + 3) * 7 + (dx + 3);
                long mask = dy > 0 ? menu.getSyncedSingCapTop() : menu.getSyncedSingCapBottom();
                yield ((mask >>> bit) & 1L) != 0L ? 1 : 0;
            }
            case 4 -> 3;
            case 2 -> {
                int bit = SingularReactorStateSC.ringIndex(dx, dz) + (dy > 0 ? 8 : 0);
                yield ((menu.getSyncedSingCoilMask() >>> bit) & 1) != 0 ? 2 : 0;
            }
            case 3 -> {
                int jBit = (dz + 2) * 5 + (dx + 2);
                yield ((menu.getSyncedSingJunkMask(dy + 1) >>> jBit) & 1) != 0 ? 6 : 5;
            }
            default -> {
                int wi = MultiblockReactorsSC.wallIndex(dx, dz);
                if (((menu.getSyncedSingPortMask(dy + 1) >>> wi) & 1) != 0) yield 4;
                yield ((menu.getSyncedSingWallMask(dy + 1) >>> wi) & 1) != 0 ? 1 : 0;
            }
        };
    }

    private static void highlightStructureInWorld(GeneratorMenu menu) {
        BlockPos c = menu.getBlockPos();
        List<BlockPos> bad = new ArrayList<>();
        for (int dy = -2; dy <= 2; dy++) {
            int lyr = dy + 2;
            for (int dz = -3; dz <= 3; dz++) {
                for (int dx = -3; dx <= 3; dx++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    int k = cellKind(menu, lyr, dx, dz);
                    if (k == 0 || k == 6) {
                        bad.add(c.offset(dx, dy, dz));
                    }
                }
            }
        }
        if (!bad.isEmpty()) {
            FactoryHighlightRendererSC.highlight(bad, 0xFFFF5A5A, 10_000L);
        } else {
            List<BlockPos> corners = List.of(
                    c.offset(-3, -2, -3), c.offset(3, -2, -3), c.offset(-3, -2, 3), c.offset(3, -2, 3),
                    c.offset(-3, 2, -3), c.offset(3, 2, -3), c.offset(-3, 2, 3), c.offset(3, 2, 3)
            );
            FactoryHighlightRendererSC.highlight(corners, 0xFFFF4658, 10_000L);
        }
    }

    private static void drawBtnBg(GuiGraphics g, int bx, int by, int bw, int bh,
                                  int x, int y, int rx, int ry, int brd, int fill, boolean enabled) {
        boolean over = enabled && rx >= bx - x && rx < bx - x + bw && ry >= by - y && ry < by - y + bh;
        g.fill(bx, by, bx + bw, by + bh, over ? 0xFFFFFFFF : brd);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, over ? BTN_HOVER : fill);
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
        if (v >= 1_000_000L) return String.format(Locale.ROOT, "%.0fM", v / 1e6D);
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
