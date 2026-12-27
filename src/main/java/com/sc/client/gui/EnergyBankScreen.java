package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.SiliconAgeMod;
import com.sc.client.render.FactoryHighlightRendererSC;
import com.sc.energy.EnergyBankMathSC;
import com.sc.energy.Tier;
import com.sc.menu.EnergyBankMenu;
import com.sc.menu.SCMenuLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * #10 Multiblock Energy Bank (3x3x3, 5x5x5, 7x7x7, up to 2T EU) — Tabbed Control Console:
 * - Wide 316x264 industrial slate window with signature crimson-violet energy accents.
 * - 3 tabs: "Ядро" | "Порты LV-SV" | "Схема куба".
 * - Tab 0 ("Ядро"): 2.5D layered Titanium-Glass cube with a LIVE pulsing, iridescent crimson-violet
 *   energy core inside that expands and shrinks dynamically with charge (0%..100%), charge bar,
 *   net EU/t flow + ETA ("До полного" / "До разряда"), 60-second dual-color inflow/outflow graph,
 *   per-tier port summary chips, and "Подсветить в мире" button.
 * - Tab 1 ("Порты LV-SV"): complete 8-tier port breakdown (IN, OUT, 4A/port capacity, totals).
 * - Tab 2 ("Схема куба"): 3x3x3 / 5x5x5 / 7x7x7 build guide + Russian error diagnostics & world highlight.
 * - Right column: canonical segmented GuiEnergyGaugeSC (Variant 1) + bottom-right Network Status card.
 * Pure GuiGraphics, batched g.drawManaged(), shader-safe, 100% Russian.
 */
public class EnergyBankScreen extends ScaledContainerScreenSC<EnergyBankMenu> {

    private static final ResourceLocation TEX_CUBE_BACK =
            SiliconAgeMod.id("textures/gui/scenes/energy_bank_cube_back.png");
    private static final ResourceLocation TEX_CUBE_FRONT =
            SiliconAgeMod.id("textures/gui/scenes/energy_bank_cube_front.png");

    private static final int SX = SCMenuLayout.Q_SCREEN_X;        // 8
    private static final int SY = SCMenuLayout.Q_SCREEN_Y;        // 34
    private static final int SW = SCMenuLayout.Q_SCREEN_W;        // 268
    private static final int SH = SCMenuLayout.Q_SCREEN_H_SHORT;  // 136
    private static final int TAB_Y = SCMenuLayout.Q_TAB_Y;        // 20
    private static final int TAB_H = SCMenuLayout.Q_TAB_H;        // 14

    private static final int CORE_CRIMSON = 0xFFFF3666;
    private static final int CORE_VIOLET = 0xFF9C3CF0;
    private static final int CORE_BORDER = 0xFFD63896;
    private static final int SOFT_GREEN = 0xFF6DD488;
    private static final int SOFT_AMBER = 0xFFE6A84C;
    private static final int SOFT_RED = 0xFFE2646C;
    private static final int ACCENT_CYAN = 0xFF72BED4;
    private static final int TEXT_MAIN = 0xFFE6F0FA;
    private static final int TEXT_DIM = 0xFF8299AC;
    private static final int PANEL_DARK = 0xFF08121B;
    private static final int CARD_BG = 0xFF0D1B26;
    private static final int CARD_BORDER = 0xFF2B4354;
    private static final int BTN_BG = 0xFF152530;
    private static final int BTN_HOVER = 0xFF1F3646;
    private static final int BTN_BORDER = 0xFF426074;

    private static final String[] TABS = {"Ядро", "Порты LV-SV", "Схема куба"};
    private static final int[] TIER_COLORS = {
            0xFF9FB0BE, 0xFF68B5E8, 0xFFE4B44C, 0xFFE07642,
            0xFF66D082, 0xFF5CE0D6, 0xFFB072F0, 0xFFFF4668
    };

    private int activeTab = 0;

    public EnergyBankScreen(EnergyBankMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = SCMenuLayout.QW;  // 316
        imageHeight = SCMenuLayout.QH; // 264
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        int rx = mouseX - x;
        int ry = mouseY - y;
        float anim = (System.currentTimeMillis() % 1_000_000L) / 50.0F;

        drawWideWindow(g, x, y);
        drawTabs(g, x, y, rx, ry);
        GuiHoloSC.screen(g, x + SX, y + SY, SW, SH);

        if (activeTab == 0) {
            renderCoreTab(g, x, y, rx, ry, anim);
        } else if (activeTab == 1) {
            renderPortsTab(g, x, y);
        } else {
            renderBuildTab(g, x, y, rx, ry);
        }

        drawStatusFooterCard(g, x, y);

        float frac = chargeFraction();
        GuiEnergyGaugeSC.draw(g,
                x + SCMenuLayout.Q_GAUGE_X, y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.Q_GAUGE_H, frac);
    }

    // ------------------------------------------------------------------ Window & Tabs

    private void drawWideWindow(GuiGraphics g, int x, int y) {
        int w = imageWidth;
        int h = imageHeight;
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

            // 9x4 player inventory slots
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) {
                    pocket(g, x + EnergyBankMenu.BANK_INV_X + c * 18, y + EnergyBankMenu.BANK_INV_Y + r * 18);
                }
            }
            for (int c = 0; c < 9; c++) {
                pocket(g, x + EnergyBankMenu.BANK_INV_X + c * 18, y + EnergyBankMenu.BANK_HOTBAR_Y);
            }

            // Bottom-right Network Status card frame (matches bank_rv_gui_b.jpg!)
            g.fill(x + 181, y + 181, x + 277, y + 258, 0xFF3E4854);
            g.fill(x + 182, y + 182, x + 276, y + 257, 0xFF101C27);
            g.fill(x + 183, y + 183, x + 275, y + 195, 0xFF192836);
        });

        g.drawString(font, title, x + 9, y + 6, TEXT_MAIN, false);
        int bw = 24;
        int bx = x + w - 7 - bw;
        g.fill(bx, y + 5, bx + bw, y + 15, 0xFF7A1D56);
        TextFitSC.drawCentered(g, font, "SV", bx + bw / 2, y + 6, bw - 2, 0xFFFFFFFF);
        g.drawString(font, "Инвентарь", x + EnergyBankMenu.BANK_INV_X, y + 174, 0xFF28303B, false);
    }

    private static void pocket(GuiGraphics g, int px, int py) {
        g.fill(px - 1, py - 1, px + 17, py + 17, 0xFF555B64);
        g.fill(px, py, px + 17, py + 17, 0xFFEAF0F6);
        g.fill(px, py, px + 16, py + 16, 0xFF8C949E);
    }

    private void drawTabs(GuiGraphics g, int x, int y, int rx, int ry) {
        int count = TABS.length;
        for (int i = 0; i < count; i++) {
            int tx0 = SX + (SW * i) / count;
            int tx1 = SX + (SW * (i + 1)) / count - (i < count - 1 ? 2 : 0);
            int tw = tx1 - tx0;
            boolean sel = i == activeTab;
            boolean over = rx >= tx0 && rx < tx1 && ry >= TAB_Y && ry < TAB_Y + TAB_H;
            int brd = sel ? CORE_BORDER : over ? 0xFF6A5874 : 0xFF344452;
            int fill = sel ? 0xFF251428 : over ? 0xFF1A2534 : 0xFF0E1822;
            g.fill(x + tx0, y + TAB_Y, x + tx1, y + TAB_Y + TAB_H, brd);
            g.fill(x + tx0 + 1, y + TAB_Y + 1, x + tx1 - 1, y + TAB_Y + TAB_H - (sel ? 0 : 1), fill);
            TextFitSC.drawCentered(g, font, TABS[i], x + tx0 + tw / 2, y + TAB_Y + 3, tw - 4,
                    sel ? 0xFFFFFFFF : over ? TEXT_MAIN : TEXT_DIM);
        }
    }

    private void drawStatusFooterCard(GuiGraphics g, int x, int y) {
        boolean formed = menu.isSyncedFormed();
        long in = menu.getSyncedNowIn();
        long out = menu.getSyncedNowOut();
        long net = in - out;
        int comp = comparatorEstimate();

        TextFitSC.drawCentered(g, font, "Статус сети", x + 229, y + 185, 88, TEXT_MAIN);

        // Status row
        g.fill(x + 188, y + 201, x + 193, y + 206, formed ? SOFT_GREEN : SOFT_RED);
        TextFitSC.draw(g, font, formed ? "Куб: СОБРАН" : "Куб: ОШИБКА", x + 197, y + 200, 74,
                formed ? SOFT_GREEN : SOFT_RED);

        // Flow state row
        int netCol = net > 0L ? SOFT_GREEN : net < 0L ? SOFT_AMBER : CORE_VIOLET;
        String netLbl = net > 0L ? "Сеть: ЗАРЯД" : net < 0L ? "Сеть: РАЗРЯД" : "Сеть: ПОКОЙ";
        g.fill(x + 188, y + 216, x + 193, y + 221, netCol);
        TextFitSC.draw(g, font, netLbl, x + 197, y + 215, 74, netCol);

        // Comparator signal row
        g.fill(x + 188, y + 231, x + 193, y + 236, ACCENT_CYAN);
        TextFitSC.draw(g, font, "Компар.: " + comp + "/15", x + 197, y + 230, 74, TEXT_MAIN);

        // Capacity / Size hint
        String dim = formed
                ? (menu.getSyncedSize() + "x" + menu.getSyncedSize() + "x" + menu.getSyncedSize())
                : "Нет структуры";
        TextFitSC.drawCentered(g, font, dim, x + 229, y + 244, 86, TEXT_DIM);
    }

    // ------------------------------------------------------------------ Tab 0: Ядро

    private void renderCoreTab(GuiGraphics g, int x, int y, int rx, int ry, float anim) {
        boolean formed = menu.isSyncedFormed();
        long energy = menu.getSyncedEnergy();
        long cap = menu.getSyncedCapacity();
        float frac = chargeFraction();
        long in = menu.getSyncedNowIn();
        long out = menu.getSyncedNowOut();
        long net = in - out;

        // 3 columns inside holo screen (SX=8..276, SY=34..170)
        int c1x = x + SX + 4;   // 12, w=82 -> 94
        int c2x = x + SX + 90;  // 98, w=104 -> 202
        int c3x = x + SX + 198; // 206, w=66 -> 272
        int topY = y + SY + 4;  // 38, h=128 -> 166

        // Pass 1: batched card frames, crimson-violet charge bar, 60s graph, highlight button
        g.drawManaged(() -> {
            // Left card: 2.5D Titanium Glass Cube with Live Pulsing Crimson-Violet Core
            g.fill(c1x, topY, c1x + 82, topY + 128, CARD_BORDER);
            g.fill(c1x + 1, topY + 1, c1x + 81, topY + 127, CARD_BG);

            // Highlight button at bottom of left card
            drawBtnBg(g, c1x + 4, topY + 109, 74, 15, x, y, rx, ry,
                    formed ? CORE_BORDER : SOFT_RED, formed ? 0xFF28162B : 0xFF3A181E);

            // Center-top: Crimson-Violet gradient charge bar (c2x..c2x+104, topY..topY+18)
            g.fill(c2x, topY, c2x + 104, topY + 18, CARD_BORDER);
            g.fill(c2x + 1, topY + 1, c2x + 103, topY + 17, PANEL_DARK);
            int fillW = Math.clamp(Math.round(102 * frac), 0, 102);
            if (fillW > 0) {
                float shift = 0.5F + 0.5F * (float) Math.sin(anim * 0.16F);
                for (int px = 0; px < fillW; px++) {
                    float t = (float) px / 102.0F;
                    float wave = Math.clamp(t * 0.75F + shift * 0.25F, 0.0F, 1.0F);
                    int col = blendRgb(0xFF7E22C8, 0xFFE82A68, wave);
                    g.fill(c2x + 1 + px, topY + 2, c2x + 2 + px, topY + 16, col);
                }
            }

            // Center-bottom: 60-second dual step-line Inflow (green) / Outflow (orange) graph
            int gx = c2x, gy = topY + 52, gw = 104, gh = 76;
            g.fill(gx, gy, gx + gw, gy + gh, CARD_BORDER);
            g.fill(gx + 1, gy + 1, gx + gw - 1, gy + gh - 1, PANEL_DARK);
            for (int k = 1; k < 4; k++) {
                g.fill(gx + 1, gy + gh * k / 4, gx + gw - 1, gy + gh * k / 4 + 1, 0xFF142432);
            }
            for (int k = 1; k < 4; k++) {
                g.fill(gx + gw * k / 4, gy + 1, gx + gw * k / 4 + 1, gy + gh - 1, 0xFF101E2A);
            }
            drawGraphCurve(g, gx + 2, gy + 11, gw - 4, gh - 14, true, 0xFF56D87A);
            drawGraphCurve(g, gx + 2, gy + 11, gw - 4, gh - 14, false, 0xFFE8983E);

            // Right card: Cells & Ports
            g.fill(c3x, topY, c3x + 66, topY + 128, CARD_BORDER);
            g.fill(c3x + 1, topY + 1, c3x + 65, topY + 127, CARD_BG);
        });

        // Pass 2: Layered 2.5D Titanium-Glass Cube with Live Scaling Pulsing Red-Violet Core inside!
        int cubeX = c1x + 5;   // 72x72 display box
        int cubeY = topY + 5;
        int cubeS = 72;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            // Layer A: Back interior half of Titanium-Glass cube
            g.blit(TEX_CUBE_BACK, cubeX, cubeY, cubeS, cubeS, 0.0F, 0.0F, 96, 96, 96, 96);
        } finally {
            RenderSystem.disableBlend();
        }

        // Layer B: Live pulsing, shifting crimson-red <-> deep-violet energy core scaled by charge!
        drawGuiEnergyCore(g, cubeX + cubeS / 2, cubeY + cubeS / 2, frac, energy > 0L && formed, anim);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            // Layer C: Front Titanium casing frame & glass reflection ticks OVER the core
            g.blit(TEX_CUBE_FRONT, cubeX, cubeY, cubeS, cubeS, 0.0F, 0.0F, 96, 96, 96, 96);
        } finally {
            RenderSystem.disableBlend();
        }

        // Percentage badge centered over core
        String pctStr = formed ? Math.round(frac * 100.0F) + "%" : "--%";
        TextFitSC.drawCentered(g, font, pctStr, cubeX + cubeS / 2, cubeY + cubeS / 2 - 4, 44, 0xFFFFFFFF);

        // Cube size & highlight button labels
        String sizeText = formed
                ? ("Куб " + menu.getSyncedSize() + "x" + menu.getSyncedSize() + "x" + menu.getSyncedSize())
                : "Не собран";
        TextFitSC.drawCentered(g, font, sizeText, c1x + 41, topY + 84, 76, formed ? TEXT_MAIN : SOFT_RED);
        TextFitSC.drawCentered(g, font,
                formed ? ("Ячеек: " + (menu.getSyncedSmallCells() + menu.getSyncedBigCells())) : "См. Схему",
                c1x + 41, topY + 96, 76, formed ? TEXT_DIM : SOFT_AMBER);
        TextFitSC.drawCentered(g, font, "Подсветить", c1x + 41, topY + 113, 70, TEXT_MAIN);

        // Center charge readout inside crimson-violet bar
        String chargeStr = shortEu(energy) + " / " + shortEu(cap);
        TextFitSC.drawCentered(g, font, chargeStr, c2x + 52, topY + 5, 98, 0xFFFFFFFF);

        // Center net flow + ETA
        String netStr = (net >= 0L ? "+" : "") + groupNum(net) + " EU/t";
        TextFitSC.draw(g, font, netStr, c2x + 1, topY + 23, 102,
                net > 0L ? SOFT_GREEN : net < 0L ? SOFT_AMBER : TEXT_DIM);
        TextFitSC.draw(g, font, formatEta(energy, cap, net, formed), c2x + 1, topY + 35, 102, TEXT_MAIN);

        // Graph header inside top of graph box
        TextFitSC.draw(g, font, "Поток 60 с", c2x + 3, topY + 54, 48, TEXT_DIM);
        String peakStr = shortEu(menu.getSyncedHistMax()) + "/t";
        int pw = Math.min(50, font.width(peakStr));
        TextFitSC.draw(g, font, peakStr, c2x + 102 - pw, topY + 54, 50, ACCENT_CYAN);

        // Right card: Cells & Per-Tier Port Chips
        TextFitSC.drawCentered(g, font, "Ячейки/Порты", c3x + 33, topY + 4, 62, TEXT_MAIN);
        TextFitSC.drawCentered(g, font, "4B: " + menu.getSyncedSmallCells(), c3x + 33, topY + 17, 60, ACCENT_CYAN);
        TextFitSC.drawCentered(g, font, "16B: " + menu.getSyncedBigCells(), c3x + 33, topY + 28, 60, CORE_BORDER);
        g.fill(c3x + 4, topY + 40, c3x + 62, topY + 41, CARD_BORDER);

        int chipY = topY + 45;
        int shown = 0;
        for (int i = Tier.values().length - 1; i >= 0; i--) {
            int packed = menu.getSyncedPortTierPacked(i);
            int pIn = packed & 0xFFFF;
            int pOut = (packed >>> 16) & 0xFFFF;
            if (pIn + pOut == 0) continue;
            if (shown < 4) {
                g.fill(c3x + 3, chipY, c3x + 63, chipY + 15, CARD_BORDER);
                g.fill(c3x + 4, chipY + 1, c3x + 62, chipY + 14, PANEL_DARK);
                g.fill(c3x + 4, chipY + 1, c3x + 6, chipY + 14, TIER_COLORS[i]);
                TextFitSC.draw(g, font, Tier.values()[i].name(), c3x + 8, chipY + 4, 18, TIER_COLORS[i]);
                String io = "+" + pIn + " -" + pOut;
                TextFitSC.draw(g, font, io, c3x + 28, chipY + 4, 33, TEXT_MAIN);
                chipY += 17;
                shown++;
            }
        }
        if (shown == 0) {
            TextFitSC.drawCentered(g, font, "Нет портов", c3x + 33, topY + 62, 58, TEXT_DIM);
        }
        TextFitSC.drawCentered(g, font,
                "IN:" + menu.getSyncedPortsIn() + " OUT:" + menu.getSyncedPortsOut(),
                c3x + 33, topY + 115, 62, TEXT_DIM);
    }

    /** Draws the live pulsing, shifting crimson-violet energy orb inside the 2.5D GUI glass cube. */
    private static void drawGuiEnergyCore(GuiGraphics g, int cx, int cy, float frac, boolean active, float anim) {
        float pulse = 1.0F + (active ? (0.06F + 0.04F * frac) : 0.02F) * (float) Math.sin(anim * 0.24F);
        float shift = 0.5F + 0.5F * (float) Math.sin(anim * 0.14F);
        // Scale radius dramatically from 4px (empty/low) up to 24px (near-full 100%)
        float baseR = active
                ? (5.0F + 18.5F * (float) Math.pow(frac, 0.55D)) * pulse
                : 3.5F * pulse;

        int outerCol = blendRgb(0xFF8A22E6, 0xFFFF2A66, shift);
        int midCol = blendRgb(0xFFE6287C, 0xFF9C2CF2, shift);
        int hotCol = blendRgb(0xFFFF78A8, 0xFFFFD0E8, shift);

        int rOut = Math.max(3, Math.round(baseR * 1.18F));
        int rMid = Math.max(2, Math.round(baseR * 0.84F));
        int rHot = Math.max(1, Math.round(baseR * 0.45F));

        g.drawManaged(() -> {
            if (active) {
                fillDisc(g, cx, cy, rOut, (0x58 << 24) | (outerCol & 0xFFFFFF));
                fillDisc(g, cx, cy, rMid, (0xD8 << 24) | (midCol & 0xFFFFFF));
                fillDisc(g, cx, cy, rHot, (0xFF << 24) | (hotCol & 0xFFFFFF));
            } else {
                fillDisc(g, cx, cy, rOut, 0x4468228A);
                fillDisc(g, cx, cy, rMid, 0x99842C9E);
            }
        });
    }

    private static void fillDisc(GuiGraphics g, int cx, int cy, int r, int argb) {
        int r2 = r * r;
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(Math.max(0, r2 - dy * dy));
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, argb);
        }
    }

    private void drawGraphCurve(GuiGraphics g, int gx, int gy, int gw, int gh, boolean inflow, int color) {
        int prevY = -1;
        for (int k = 0; k < EnergyBankMathSC.HISTORY; k++) {
            int ago = EnergyBankMathSC.HISTORY - 1 - k;
            int v = inflow ? menu.getSyncedHistInByte(ago) : menu.getSyncedHistOutByte(ago);
            int px0 = gx + (k * gw) / EnergyBankMathSC.HISTORY;
            int px1 = Math.max(px0 + 1, gx + ((k + 1) * gw) / EnergyBankMathSC.HISTORY);
            int py = gy + gh - 1 - Math.round((gh - 2) * v / 255.0F);
            g.fill(px0, py, px1, py + 1, color);
            if (prevY >= 0 && prevY != py) {
                g.fill(px0, Math.min(prevY, py), px0 + 1, Math.max(prevY, py) + 1, color);
            }
            prevY = py;
        }
    }

    // ------------------------------------------------------------------ Tab 1: Порты LV-SV

    private void renderPortsTab(GuiGraphics g, int x, int y) {
        int px = x + SX + 6;
        int py = y + SY + 5;
        int pw = SW - 12;

        g.drawManaged(() -> {
            g.fill(px, py, px + pw, py + 14, 0xFF152534);
            g.fill(px, py + 14, px + pw, py + 15, CARD_BORDER);
            for (int i = 0; i < Tier.values().length; i++) {
                int ry = py + 16 + i * 13;
                g.fill(px, ry, px + pw, ry + 12, (i & 1) == 0 ? CARD_BG : PANEL_DARK);
            }
        });

        TextFitSC.draw(g, font, "Тир", px + 4, py + 3, 28, TEXT_DIM);
        TextFitSC.draw(g, font, "Порт (4A)", px + 34, py + 3, 56, TEXT_DIM);
        TextFitSC.draw(g, font, "Вход (IN)", px + 96, py + 3, 46, SOFT_GREEN);
        TextFitSC.draw(g, font, "Выход (OUT)", px + 148, py + 3, 52, SOFT_AMBER);
        TextFitSC.draw(g, font, "Лимит тира", px + 204, py + 3, 50, ACCENT_CYAN);

        long totalInRate = 0L;
        long totalOutRate = 0L;
        for (int i = 0; i < Tier.values().length; i++) {
            Tier t = Tier.values()[i];
            int ry = py + 18 + i * 13;
            int packed = menu.getSyncedPortTierPacked(i);
            int pIn = packed & 0xFFFF;
            int pOut = (packed >>> 16) & 0xFFFF;
            long rate = EnergyBankMathSC.portRate(t);
            totalInRate += pIn * rate;
            totalOutRate += pOut * rate;

            g.fill(px + 2, ry - 1, px + 4, ry + 8, TIER_COLORS[i]);
            TextFitSC.draw(g, font, t.name(), px + 7, ry, 24, TIER_COLORS[i]);
            TextFitSC.draw(g, font, groupNum(rate) + "/t", px + 34, ry, 58, TEXT_DIM);
            TextFitSC.draw(g, font, pIn > 0 ? ("+" + pIn) : "-", px + 96, ry, 42, pIn > 0 ? SOFT_GREEN : TEXT_DIM);
            TextFitSC.draw(g, font, pOut > 0 ? ("-" + pOut) : "-", px + 148, ry, 42, pOut > 0 ? SOFT_AMBER : TEXT_DIM);
            long tierSum = (pIn + pOut) * rate;
            TextFitSC.draw(g, font, tierSum > 0L ? (shortEu(tierSum) + "/t") : "-",
                    px + 204, ry, 50, tierSum > 0L ? TEXT_MAIN : TEXT_DIM);
        }

        TextFitSC.draw(g, font,
                "Макс. приток: " + shortEu(totalInRate) + "/t  |  Макс. отток: " + shortEu(totalOutRate) + "/t",
                px + 2, py + 121, pw - 4, TEXT_MAIN);
    }

    // ------------------------------------------------------------------ Tab 2: Схема куба

    private void renderBuildTab(GuiGraphics g, int x, int y, int rx, int ry) {
        boolean formed = menu.isSyncedFormed();
        int px = x + SX + 6;
        int py = y + SY + 6;
        int pw = SW - 12;

        g.drawManaged(() -> {
            g.fill(px, py, px + pw, py + 44, CARD_BORDER);
            g.fill(px + 1, py + 1, px + pw - 1, py + 43, CARD_BG);
            g.fill(px, py + 49, px + pw, py + 102, CARD_BORDER);
            g.fill(px + 1, py + 50, px + pw - 1, py + 101, PANEL_DARK);
            drawBtnBg(g, px, py + 107, 130, 17, x, y, rx, ry,
                    formed ? CORE_BORDER : SOFT_RED, formed ? 0xFF28162B : 0xFF3A181E);
        });

        if (formed) {
            int n = menu.getSyncedSize();
            TextFitSC.draw(g, font, "Структура собрана: куб " + n + "x" + n + "x" + n, px + 6, py + 5, pw - 12, SOFT_GREEN);
            TextFitSC.draw(g, font,
                    "Ячеек внутри: " + (menu.getSyncedSmallCells() + menu.getSyncedBigCells())
                            + " (4B: " + menu.getSyncedSmallCells() + ", 16B: " + menu.getSyncedBigCells() + ")",
                    px + 6, py + 18, pw - 12, TEXT_MAIN);
            TextFitSC.draw(g, font,
                    "Ёмкость: " + groupNum(menu.getSyncedCapacity()) + " EU",
                    px + 6, py + 30, pw - 12, ACCENT_CYAN);
        } else {
            TextFitSC.draw(g, font, "Структура не собрана!", px + 6, py + 5, pw - 12, SOFT_RED);
            TextFitSC.draw(g, font, reasonTextRu(menu.getSyncedBadReason()), px + 6, py + 18, pw - 12, SOFT_AMBER);
            TextFitSC.draw(g, font,
                    "Проблемный блок: X=" + menu.getSyncedBadX()
                            + "  Y=" + menu.getSyncedBadY()
                            + "  Z=" + menu.getSyncedBadZ(),
                    px + 6, py + 30, pw - 12, TEXT_MAIN);
        }

        TextFitSC.draw(g, font, "Правила сборки (3x3x3, 5x5x5 или 7x7x7):", px + 6, py + 54, pw - 12, TEXT_MAIN);
        TextFitSC.draw(g, font, "- 12 рёбер и 8 углов: Каркас энергобанка", px + 6, py + 66, pw - 12, TEXT_DIM);
        TextFitSC.draw(g, font, "- 6 граней: Стекло энергобанка + 1 Контроллер + Порты LV-SV", px + 6, py + 77, pw - 12, TEXT_DIM);
        TextFitSC.draw(g, font, "- Внутри: Ячейки 4B и/или 16B (ПКМ ключом по порту = IN/OUT)", px + 6, py + 88, pw - 12, TEXT_DIM);

        TextFitSC.drawCentered(g, font,
                formed ? "Подсветить куб в мире" : "Подсветить ошибку в мире",
                px + 65, py + 112, 124, TEXT_MAIN);
        TextFitSC.draw(g, font, "Макс. 7x7x7 (16B): 2 трлн EU", px + 136, py + 112, 118, TEXT_DIM);
    }

    // ------------------------------------------------------------------ Input & Tooltips

    @Override protected boolean onScaledMouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int rx = (int) mouseX - leftPos;
            int ry = (int) mouseY - topPos;
            // Tabs
            int count = TABS.length;
            for (int i = 0; i < count; i++) {
                int tx0 = SX + (SW * i) / count;
                int tx1 = SX + (SW * (i + 1)) / count - (i < count - 1 ? 2 : 0);
                if (rx >= tx0 && rx < tx1 && ry >= TAB_Y && ry < TAB_Y + TAB_H) {
                    activeTab = i;
                    return true;
                }
            }
            // Tab 0 "Подсветить" button
            if (activeTab == 0 && rx >= SX + 8 && rx < SX + 82 && ry >= SY + 113 && ry < SY + 128) {
                triggerWorldHighlight();
                return true;
            }
            // Tab 2 "Подсветить в мире" button
            if (activeTab == 2 && rx >= SX + 6 && rx < SX + 136 && ry >= SY + 113 && ry < SY + 130) {
                triggerWorldHighlight();
                return true;
            }
        }
        return super.onScaledMouseClicked(mouseX, mouseY, button);
    }

    private void triggerWorldHighlight() {
        if (menu.isSyncedFormed()) {
            BlockPos o = menu.getSyncedOrigin();
            int n = menu.getSyncedSize();
            List<BlockPos> edges = new ArrayList<>();
            for (int z = 0; z < n; z++) {
                for (int y = 0; y < n; y++) {
                    for (int x = 0; x < n; x++) {
                        if (EnergyBankMathSC.boundaries(n, x, y, z) >= 2) {
                            edges.add(o.offset(x, y, z));
                        }
                    }
                }
            }
            FactoryHighlightRendererSC.highlight(edges, CORE_BORDER, 10_000L);
        } else {
            FactoryHighlightRendererSC.highlight(List.of(menu.getSyncedBadPos()), SOFT_RED, 12_000L);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // Rendered inside renderBg for clean z-order and TextFitSC sizing.
    }

    @Override protected void renderScaled(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderScaled(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);

        int rx = mouseX - leftPos;
        int ry = mouseY - topPos;

        // Right energy gauge tooltip
        if (rx >= SCMenuLayout.Q_GAUGE_X && rx < SCMenuLayout.Q_GAUGE_X + SCMenuLayout.GAUGE_W
                && ry >= SCMenuLayout.POWER_GAUGE_Y && ry < SCMenuLayout.POWER_GAUGE_Y + SCMenuLayout.Q_GAUGE_H) {
            long energy = menu.getSyncedEnergy();
            long cap = menu.getSyncedCapacity();
            long in = menu.getSyncedNowIn();
            long out = menu.getSyncedNowOut();
            List<Component> tip = List.of(
                    Component.literal("Заряд: " + groupNum(energy) + " / " + groupNum(cap) + " EU")
                            .withStyle(ChatFormatting.LIGHT_PURPLE),
                    Component.literal("Приток: +" + groupNum(in) + " EU/t").withStyle(ChatFormatting.GREEN),
                    Component.literal("Отток: -" + groupNum(out) + " EU/t").withStyle(ChatFormatting.GOLD),
                    Component.literal("Баланс: " + (in - out >= 0 ? "+" : "") + groupNum(in - out) + " EU/t")
                            .withStyle(ChatFormatting.AQUA)
            );
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return;
        }

        // Tab 0 graph tooltip
        if (activeTab == 0 && rx >= SX + 90 && rx < SX + 194 && ry >= SY + 56 && ry < SY + 132) {
            List<Component> tip = List.of(
                    Component.literal("График потока за 60 секунд").withStyle(ChatFormatting.WHITE),
                    Component.literal("Зелёная линия: Приток (+" + groupNum(menu.getSyncedNowIn()) + " EU/t)")
                            .withStyle(ChatFormatting.GREEN),
                    Component.literal("Оранжевая линия: Отток (-" + groupNum(menu.getSyncedNowOut()) + " EU/t)")
                            .withStyle(ChatFormatting.GOLD),
                    Component.literal("Пик шкалы: " + groupNum(menu.getSyncedHistMax()) + " EU/t")
                            .withStyle(ChatFormatting.GRAY)
            );
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ Helpers

    private void drawBtnBg(
            GuiGraphics g, int bx, int by, int bw, int bh,
            int winX, int winY, int rx, int ry, int border, int bg
    ) {
        boolean hover = rx >= (bx - winX) && rx < (bx - winX + bw)
                && ry >= (by - winY) && ry < (by - winY + bh);
        g.fill(bx, by, bx + bw, by + bh, hover ? 0xFFE680B8 : border);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, hover ? BTN_HOVER : bg);
    }

    private float chargeFraction() {
        long e = menu.getSyncedEnergy();
        long c = menu.getSyncedCapacity();
        if (c <= 0L || e <= 0L) return 0.0F;
        if (e >= c) return 1.0F;
        return (float) ((double) e / (double) c);
    }

    private int comparatorEstimate() {
        long e = menu.getSyncedEnergy();
        long c = menu.getSyncedCapacity();
        if (!menu.isSyncedFormed() || c <= 0L || e <= 0L) return 0;
        if (e >= c) return 15;
        return (int) Math.floor(15.0D * e / c);
    }

    private static String reasonTextRu(int reason) {
        return switch (reason) {
            case EnergyBankMathSC.R_EDGE -> "Рёбра и углы куба: нужен Каркас энергобанка";
            case EnergyBankMathSC.R_FACE -> "Стенка куба: нужно Стекло, Порт, Каркас или Контроллер";
            case EnergyBankMathSC.R_INSIDE -> "Внутри куба: нужны только Ячейки 4B или 16B";
            case EnergyBankMathSC.R_CONTROLLERS -> "На гранях должен быть ровно 1 Контроллер";
            default -> "Неверный размер куба (нужен 3x3x3, 5x5x5 или 7x7x7)";
        };
    }

    private static String formatEta(long energy, long cap, long netEuPerTick, boolean formed) {
        if (!formed || cap <= 0L) return "Структура не собрана";
        if (netEuPerTick == 0L) return "Баланс: стабильно";
        long remain = netEuPerTick > 0L ? Math.max(0L, cap - energy) : energy;
        if (remain <= 0L) return netEuPerTick > 0L ? "Полностью заряжен" : "Разряжен (0%)";
        long sec = remain / (Math.abs(netEuPerTick) * 20L);
        String prefix = netEuPerTick > 0L ? "До полного: " : "До разряда: ";
        if (sec >= 360000L) return prefix + ">99 ч";
        long h = sec / 3600L;
        long m = (sec % 3600L) / 60L;
        long s = sec % 60L;
        if (h > 0L) return String.format(Locale.ROOT, "%s%dч %02dм", prefix, h, m);
        return String.format(Locale.ROOT, "%s%02d:%02d", prefix, m, s);
    }

    private static int blendRgb(int c1, int c2, float t) {
        t = Math.clamp(t, 0.0F, 1.0F);
        int r = Math.round(((c1 >> 16) & 0xFF) * (1.0F - t) + ((c2 >> 16) & 0xFF) * t);
        int g = Math.round(((c1 >> 8) & 0xFF) * (1.0F - t) + ((c2 >> 8) & 0xFF) * t);
        int b = Math.round((c1 & 0xFF) * (1.0F - t) + (c2 & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static String shortEu(long v) {
        double abs = Math.abs((double) v);
        if (abs >= 1_000_000_000_000.0D) return String.format(Locale.ROOT, "%.2fT", v / 1e12D);
        if (abs >= 1_000_000_000.0D) return String.format(Locale.ROOT, "%.1fB", v / 1e9D);
        if (abs >= 1_000_000.0D) return String.format(Locale.ROOT, "%.1fM", v / 1e6D);
        if (abs >= 10_000.0D) return String.format(Locale.ROOT, "%.1fk", v / 1e3D);
        return groupNum(v);
    }

    private static String groupNum(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }
}
