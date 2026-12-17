package com.sc.client.gui;

import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.menu.EnergyStorageMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 4 UI (refined geometry) for all Energy Storages and Charge Pads (LV-SV):
 * - Left: charge/discharge slots with live item charge bars and animated power buses wired
 *   into a vertical industrial riveted steel & copper capacitor tower with brass insulator
 *   coils, tier badges, armored glass, live glowing plasma, rising/falling particles, and arcs.
 * - Right top (expanded): spacious telemetry card showing stored EU, max EU, and In/Out limits.
 * - Right middle (compact & lowered by 2 cells): centered bidirectional EU/t oscilloscope
 *   (green wave above center when charging, amber wave below center when discharging, flat dim
 *   centerline when idle or powered off).
 * - Right bottom: Russian time-to-full / time-to-empty forecast + Charge Pad access toggle
 *   ("Все" / "Команда") or storage output status badge.
 * - Far right column: approved Variant 1 power/redstone buttons and steel-and-brass EU bar.
 */
public class EnergyStorageScreen
        extends AbstractContainerScreen<EnergyStorageMenu> {

    private static final int UPGRADE_SLOTS = 4;

    // Left slots & bus wiring (inside holographic display 7..209, 21..115).
    private static final int SLOT_X = EnergyStorageMenu.SLOT_X;
    private static final int CHARGE_Y = EnergyStorageMenu.CHARGE_Y;
    private static final int DISCHARGE_Y = EnergyStorageMenu.DISCHARGE_Y;

    // Industrial vertical power capacitor tower (50x88, aligned coaxially to side bus lugs).
    private static final int CAP_X = 43;
    private static final int CAP_Y = 24;
    private static final int CAP_W = 50;
    private static final int CAP_H = 88;

    // Right instrumentation column (x = 94..205, w = 111).
    private static final int RIGHT_X = 94;
    private static final int RIGHT_W = 111;

    // Expanded top telemetry card (y = 25..69, h = 44).
    private static final int CARD_Y = 25;
    private static final int CARD_H = 44;

    // Compact, lowered bidirectional oscilloscope (y = 72..98, h = 26 -> 4 grid cells of 6px, midY = 85).
    private static final int SCOPE_Y = 72;
    private static final int SCOPE_H = 26;

    // Bottom forecast + Charge Pad access toggle row (y = 101..112, h = 11).
    private static final int FOOTER_Y = 101;
    private static final int FOOTER_H = 11;
    private static final int MODE_BTN_W = 42;
    private static final int MODE_BTN_X = RIGHT_X + RIGHT_W - MODE_BTN_W;

    // Shared Silicon Age holographic palette (matches SolidFuelGeneratorScreen Variant C).
    private static final int FRAME_CYAN = 0xFF28586E;
    private static final int FRAME_CYAN_BRIGHT = 0xFF4AD4FF;
    private static final int PANEL_BG = 0xFF07131C;
    private static final int SUBPANEL_BG = 0xFF0A1B27;
    private static final int DIVIDER_COL = 0xFF1D4054;

    private static final int SCOPE_GREEN = 0xFF5AE66E;
    private static final int SCOPE_GREEN_GLOW = 0x555AE66E;
    private static final int SCOPE_AMBER = 0xFFFFAE42;
    private static final int SCOPE_AMBER_GLOW = 0x55FFAE42;
    private static final int SCOPE_GRID = 0xFF0E2532;
    private static final int SCOPE_ZERO = 0xFF1C4354;
    private static final int SCOPE_IDLE = 0xFF2A4554;

    private final GuiPowerSC powerWidget;

    public EnergyStorageScreen(
            EnergyStorageMenu menu,
            Inventory playerInventory,
            Component title
    ) {
        super(menu, playerInventory, title);

        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;

        powerWidget = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override
            public boolean isPowerOn() {
                return menu.isSyncedPowerOn();
            }

            @Override
            public int getRedstoneMode() {
                return menu.getSyncedRedstoneMode();
            }

            @Override
            public Tier inputTier() {
                return menu.getSyncedInputTier();
            }

            @Override
            @Nullable
            public Tier lineTier() {
                return menu.getSyncedLineTier();
            }

            @Override
            public boolean acceptsAnyVoltage() {
                return menu.isSyncedAcceptsAnyVoltage();
            }
        });
    }

    @Override
    protected void renderBg(
            GuiGraphics g,
            float partialTick,
            int mouseX,
            int mouseY
    ) {
        final int x = leftPos;
        final int y = topPos;

        final long energy = menu.getSyncedEnergy();
        final long capacity = menu.getSyncedMaxEnergy();
        final long flow = menu.getSyncedFlowPerTick();

        final Tier inputTier = menu.getSyncedInputTier();
        final Tier outputTier = menu.getSyncedOutputTier();
        final boolean anyVoltage = menu.isSyncedAcceptsAnyVoltage();
        final int packets = menu.getSyncedPacketsPerTick();
        final boolean powered = menu.isSyncedPowerOn();
        final boolean isPad = menu.isSyncedChargePad();
        final boolean ownerOnly = menu.isSyncedPadOwnerOnly();

        final float fillFrac = fraction(energy, capacity);
        final float animTime = (Util.getMillis() % 3_600_000L) / 50.0F;
        final int tierTint = tierColor(outputTier);

        final ItemStack chargeStack = menu.getSlot(0).getItem();
        final ItemStack dischargeStack = menu.getSlot(1).getItem();
        final float chargeItemFrac = itemChargeFraction(chargeStack);
        final float dischargeItemFrac = itemChargeFraction(dischargeStack);

        final boolean chargingItem = powered && !chargeStack.isEmpty() && energy > 0L && chargeItemFrac < 0.999F;
        final boolean dischargingItem = powered && !dischargeStack.isEmpty() && energy < capacity && dischargeItemFrac > 0.001F;

        // 1. Classic 1.7.10 steel window + title bar + holographic display background.
        GuiBigSC.window(g, x, y, true, UPGRADE_SLOTS);
        GuiBigSC.titleBar(g, font, x, y, title, outputTier);
        GuiHoloSC.screen(
                g,
                x + SCMenuLayout.SCREEN_X,
                y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W,
                SCMenuLayout.SCREEN_H
        );
        GuiHoloSC.glint(
                g,
                x + SCMenuLayout.SCREEN_X + 2,
                y + SCMenuLayout.SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4,
                SCMenuLayout.SCREEN_H - 4
        );

        // 2. Left slots ("заряд" & "разряд") + item charge bars + coaxial bus wiring.
        drawCenteredScaled(g, "заряд", x + SLOT_X + 8, y + 32, 30, 0.72F, GuiHoloSC.LABEL);
        GuiHoloSC.slot(g, x + SLOT_X, y + CHARGE_Y, powered && !chargeStack.isEmpty());
        drawItemMiniBar(g, x + SLOT_X - 1, y + CHARGE_Y + 19, 18, chargeStack, chargeItemFrac, true);

        drawCenteredScaled(g, "разряд", x + SLOT_X + 8, y + 76, 30, 0.72F, GuiHoloSC.LABEL);
        GuiHoloSC.slot(g, x + SLOT_X, y + DISCHARGE_Y, powered && !dischargeStack.isEmpty());
        if (!dischargeStack.isEmpty()) {
            drawItemMiniBar(g, x + SLOT_X - 1, y + DISCHARGE_Y + 19, 18, dischargeStack, dischargeItemFrac, false);
        }

        // Power buses wired coaxially directly into the capacitor's top & bottom side terminal lugs.
        int busRightX = x + CAP_X + 9;
        drawPowerBus(
                g,
                x + SLOT_X + 17,
                y + CHARGE_Y + 6,
                busRightX,
                animTime,
                powered,
                chargingItem,
                true
        );
        drawPowerBus(
                g,
                x + SLOT_X + 17,
                y + DISCHARGE_Y + 6,
                busRightX,
                animTime,
                powered,
                dischargingItem,
                false
        );

        // 3. Industrial riveted steel-and-copper vertical power capacitor tower.
        drawIndustrialCapacitor(
                g,
                x + CAP_X,
                y + CAP_Y,
                CAP_W,
                CAP_H,
                animTime,
                fillFrac,
                flow,
                powered,
                outputTier,
                tierTint
        );

        // 4. Right top (expanded): spacious telemetry card.
        long actualIn = powered ? menu.getSyncedReceivedPerTick() : 0L;
        drawTelemetryCard(
                g,
                x + RIGHT_X,
                y + CARD_Y,
                RIGHT_W,
                CARD_H,
                energy,
                capacity,
                actualIn,
                outputTier,
                packets,
                tierTint
        );

        // 5. Right middle (compact & lowered by 2 cells): centered bidirectional flow oscilloscope.
        long maxRate = Math.max(
                1L,
                Math.max((long) inputTier.getVoltage(), (long) outputTier.getVoltage()) * packets
        );
        drawFlowOscilloscope(
                g,
                x + RIGHT_X,
                y + SCOPE_Y,
                RIGHT_W,
                SCOPE_H,
                animTime,
                powered,
                flow,
                maxRate
        );

        // 6. Right bottom: forecast + Charge Pad access mode toggle or storage status badge.
        drawFooterRow(
                g,
                x + RIGHT_X,
                y + FOOTER_Y,
                RIGHT_W,
                FOOTER_H,
                energy,
                capacity,
                flow,
                powered,
                isPad,
                ownerOnly,
                outputTier,
                menu.getSyncedExtraOutputMask(),
                mouseX - x,
                mouseY - y
        );

        // 7. Far right sidebar: approved Variant 1 energy gauge + power/redstone buttons.
        GuiEnergyGaugeSC.draw(
                g,
                x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                fillFrac
        );
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    /**
     * Draws a riveted horizontal power bus tube linking an item slot to the capacitor tower.
     * When active, glowing energy pulses travel along the glass conduit in the flow direction.
     */
    private static void drawPowerBus(
            GuiGraphics g,
            int x1,
            int y,
            int x2,
            float t,
            boolean powered,
            boolean active,
            boolean flowLeft
    ) {
        if (x2 <= x1 + 2) {
            return;
        }
        // Dark steel outer casing (5px tall).
        g.fill(x1, y, x2, y + 5, 0xFF1A222A);
        g.fill(x1, y + 1, x2, y + 4, 0xFF2E3A46);
        // Copper flange collars on both ends.
        g.fill(x1, y, x1 + 2, y + 5, 0xFF9C6032);
        g.fill(x1, y + 1, x1 + 1, y + 2, 0xFFD99552);
        g.fill(x2 - 2, y, x2, y + 5, 0xFF9C6032);
        g.fill(x2 - 2, y + 1, x2 - 1, y + 2, 0xFFD99552);

        // Inner conduit glass.
        int gx1 = x1 + 2;
        int gx2 = x2 - 2;
        int idleCore = powered ? 0xFF14353C : 0xFF121C24;
        g.fill(gx1, y + 2, gx2, y + 3, idleCore);

        if (active) {
            int glowBg = flowLeft ? 0xFF1E6E3C : 0xFF6E531E;
            int pulseCol = flowLeft ? 0xFF7BFF9A : 0xFFFFD066;
            g.fill(gx1, y + 2, gx2, y + 3, glowBg);
            int span = Math.max(1, gx2 - gx1);
            float phase = (t * 0.45F) % 1.0F;
            for (int k = 0; k < 2; k++) {
                float p = (phase + k * 0.5F) % 1.0F;
                float u = flowLeft ? (1.0F - p) : p;
                int px = gx1 + (int) (u * (span - 1));
                g.fill(px, y + 1, Math.min(gx2, px + 2), y + 4, pulseCol);
            }
        } else if (powered) {
            // Subtle warm copper/green standby sheen.
            g.fill(gx1, y + 2, gx2, y + 3, 0xFF285848);
        }
    }

    /**
     * Draws a crisp 4px-tall recessed charge progress bar directly beneath the charge/discharge slot.
     */
    private static void drawItemMiniBar(
            GuiGraphics g,
            int x,
            int y,
            int w,
            ItemStack stack,
            float frac,
            boolean isChargeSlot
    ) {
        g.fill(x, y, x + w, y + 4, 0xFF12232F);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, 0xFF071119);
        if (stack.isEmpty() || frac < 0.0F) {
            return;
        }
        int innerW = w - 2;
        int fillW = Math.round(innerW * Math.clamp(frac, 0.0F, 1.0F));
        if (fillW <= 0) {
            return;
        }
        int fillCol;
        if (!isChargeSlot) {
            fillCol = 0xFFFFAE42;
        } else if (frac >= 0.5F) {
            fillCol = 0xFF4EE870;
        } else if (frac >= 0.2F) {
            fillCol = 0xFFE8B84E;
        } else {
            fillCol = 0xFFE85A4E;
        }
        g.fill(x + 1, y + 1, x + 1 + fillW, y + 3, fillCol);
        g.fill(x + 1, y + 1, x + 1 + fillW, y + 2, brighten(fillCol, 36));
    }

    /**
     * Draws the physical riveted steel & copper vertical industrial power capacitor tower
     * with twin ribbed brass insulator coils, tier badges, armored glass chamber,
     * live glowing plasma fill, rising/falling energy particles, and electric arcs.
     */
    private void drawIndustrialCapacitor(
            GuiGraphics g, int x, int y, int w, int h,
            float t, float fillFrac, long flow, boolean powered,
            Tier tier, int tierTint
    ) {
        float frac = Math.clamp(fillFrac, 0.0F, 1.0F);
        float scale = Math.min(w / 112.0F, h / 192.0F);
        int dw = Math.max(1, Math.round(112 * scale));
        int dh = Math.max(1, Math.round(192 * scale));
        int dx = x + (w - dw) / 2;
        int dy = y + (h - dh) / 2;

        // Exact glass chamber matching energy_storage_on/off.png transparent cutout (26..87, 56..163)
        // with 1px bleed tucked cleanly behind opaque steel/copper frame posts.
        int l = dx + Math.round(25 * scale);
        int r = dx + Math.round(88 * scale);
        int top = dy + Math.round(55 * scale);
        int bot = dy + Math.round(164 * scale);
        int cx = (l + r) / 2;
        int cy = (top + bot) / 2;
        int fillH = Math.round((bot - top) * frac);
        int fy = bot - fillH;

        // Layer 1: recessed glass chamber and live plasma.
        g.fill(l, top, r, bot, 0xFF07131D);

        if (fillH > 0) {
            int core = powered ? tierTint : 0xFF294950;
            int edge = brighten(core, powered ? 48 : 16);
            int base = powered ? 0xFF08756A : 0xFF14252D;

            g.enableScissor(l, fy, r, bot);
            try {
                g.fillGradient(l, fy, r, bot, core, base);
                g.fill(l, fy, r, bot, powered ? 0x3836DC98 : 0x181A3742);

                // Cylindrical glass shading.
                g.fill(l, fy, l + 2, bot, 0x44061520);
                g.fill(r - 2, fy, r, bot, 0x55061520);
                g.fill(l + 2, fy, l + 4, bot, 0x30FFFFFF);
                g.fill(cx - 3, fy, cx + 3, bot, 0x20FFFFFF);

                if (powered && fillH >= 4) {
                    float speed = flow == 0L ? 0.018F : 0.045F;
                    int count = flow == 0L ? 4 : 7;

                    for (int i = 0; i < count; i++) {
                        float p = (t * speed + i / (float) count) % 1.0F;
                        int px = l + 2 + Math.floorMod(
                                i * 7 + (int) Math.round(Math.sin(t * 0.18D + i) * 2),
                                Math.max(1, r - l - 4)
                        );
                        int py = bot - 2 - Math.round(p * (fillH - 3));

                        g.fill(px - 1, py - 1, px + 2, py + 2,
                                (core & 0x00FFFFFF) | 0x55000000);
                        g.fill(px, py, px + 1, py + 1, 0xEEFFFFFF);
                    }

                    if (flow != 0L && fillH >= 10) {
                        int bend = (int) Math.round(Math.sin(t * 0.78D) * 4);
                        int mid = (fy + bot) / 2;
                        drawPixelBoltSegment(g, cx, fy + 2, cx + bend, mid, edge);
                        drawPixelBoltSegment(g, cx + bend, mid, cx, bot - 2, edge);
                    }
                }

                // Bright plasma meniscus.
                g.fill(l, fy, r, fy + 2, (edge & 0x00FFFFFF) | 0x88000000);
                g.fill(l, fy, r, fy + 1, edge);
                if (powered) {
                    g.fill(l + 2, fy, r - 2, fy + 1, 0xAAFFFFFF);
                }
            } finally {
                g.disableScissor();
            }
        }

        // Layer 2: opaque steel cage and front rods.
        Gui25DSceneSC.draw(
                g, "energy_storage", 112, 192,
                x, y, w, h, powered && frac > 0.0F, powered
        );

        // Layer 3: dynamic tier lettering on top & bottom steel plates (replaces baked "MV").
        int plateCx = dx + Math.round(56 * scale);
        int plateMaxW = Math.round(36 * scale);
        int topPlateTop = dy + Math.round(41 * scale);
        int topPlateBot = dy + Math.round(53 * scale);
        float tierScale = Math.min(0.65F, Math.max(0.45F, (topPlateBot - topPlateTop) / 8.0F));
        int topTierY = topPlateTop + (topPlateBot - topPlateTop - Math.round(8 * tierScale)) / 2;
        drawCenteredScaled(g, tier.name(), plateCx, topTierY, plateMaxW, tierScale, tierTint);

        int botPlateTop = dy + Math.round(166 * scale);
        int botPlateBot = dy + Math.round(177 * scale);
        int botTierY = botPlateTop + (botPlateBot - botPlateTop - Math.round(8 * tierScale)) / 2;
        drawCenteredScaled(g, tier.name(), plateCx, botTierY, plateMaxW, tierScale, tierTint);

        // Compact percentage pill centered inside the chamber.
        String pct = Math.round(frac * 100.0F) + "%";
        float pctScale = 0.78F;
        int halfW = Math.min((r - l) / 2 - 1,
                (int) Math.ceil(font.width(pct) * pctScale * 0.5F) + 2);

        g.fill(cx - halfW + 1, cy - 5, cx + halfW - 1, cy - 4, 0xB806121A);
        g.fill(cx - halfW, cy - 4, cx + halfW, cy + 4, 0xB806121A);
        g.fill(cx - halfW + 1, cy + 4, cx + halfW - 1, cy + 5, 0xB806121A);

        drawCenteredScaled(g, pct, cx, cy - 3,
                halfW * 2 - 2, pctScale, powered ? 0xFFFFFFFF : 0xFF9CB2C0);
    }

    private static void drawInsulatorCoil(GuiGraphics g, int x, int y, int w, int h) {
        int cx = x + w / 2;
        // Central steel rod.
        g.fill(cx - 1, y, cx + 2, y + h, 0xFF3E4954);
        g.fill(cx, y, cx + 1, y + h, 0xFF8C9CAC);
        // Top terminal cap.
        g.fill(cx - 1, y, cx + 2, y + 2, 0xFFE3B052);
        // Three ribbed brass/copper ceramic rings.
        for (int ry = y + 2; ry <= y + h - 2; ry += 2) {
            g.fill(x, ry, x + w, ry + 1, 0xFF9E622C);
            g.fill(x + 1, ry, x + w - 2, ry + 1, 0xFFDF9E4B);
            g.fill(x + 1, ry + 1, x + w - 1, ry + 2, 0xFF5A3316);
        }
    }

    private void drawCapacitorCap(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            String tierLabel,
            int tierTint,
            boolean topCap
    ) {
        // Dark steel bevel outer rim.
        g.fill(x + 1, y, x + w - 1, y + h, 0xFF1A222A);
        g.fill(x, y + 1, x + w, y + h - 1, 0xFF1A222A);

        // Main metallic steel plate body.
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF5D6A78, 0xFF36404B);
        // Top specular edge.
        g.fill(x + 2, y + 1, x + w - 2, y + 2, 0xFF93A3B3);

        // Copper collar brackets on left and right sides.
        g.fill(x + 1, y + 2, x + 7, y + h - 1, 0xFF8E542B);
        g.fill(x + 2, y + 2, x + 5, y + h - 2, 0xFFCC8442);
        g.fill(x + w - 7, y + 2, x + w - 1, y + h - 1, 0xFF7B4723);
        g.fill(x + w - 5, y + 2, x + w - 2, y + h - 2, 0xFFB87439);

        // Corner rivets.
        g.fill(x + 3, y + 3, x + 4, y + 4, 0xFFE6C290);
        g.fill(x + w - 4, y + 3, x + w - 3, y + 4, 0xFFE6C290);

        // Recessed center nameplate with tier accent stripe & crisp tier code (LV..SV).
        int plateL = x + 8;
        int plateR = x + w - 8;
        int plateT = y + 2;
        int plateB = y + h - 2;
        g.fill(plateL, plateT, plateR, plateB, 0xFF1C2630);
        int stripeY = topCap ? plateB - 1 : plateT;
        g.fill(plateL, stripeY, plateR, stripeY + 1, tierTint);

        drawCenteredScaled(
                g,
                tierLabel,
                x + w / 2,
                y + (h - 5) / 2,
                plateR - plateL - 2,
                0.68F,
                tierTint
        );
    }

    private static void drawPixelBoltSegment(
            GuiGraphics g,
            int x0,
            int y0,
            int x1,
            int y1,
            int glowCol
    ) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps <= 0) {
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int px = x0 + (x1 - x0) * i / steps;
            int py = y0 + (y1 - y0) * i / steps;
            g.fill(px - 1, py, px + 2, py + 1, (glowCol & 0x00FFFFFF) | 0x55000000);
            g.fill(px, py, px + 1, py + 1, 0xEEFFFFFF);
        }
    }

    /**
     * Draws the expanded top-right telemetry card (44px tall):
     * - Large white stored EU readout
     * - Muted cyan capacity line ("из 300 000 EU")
     * - Two spacious sub-cells for In / Out limits
     */
    private void drawTelemetryCard(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            long energy,
            long capacity,
            long actualIn,
            Tier outputTier,
            int packets,
            int tierTint
    ) {
        // Outer cyan holographic border & dark panel background.
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFF112C3C);

        // Big stored EU counter.
        String storedText = formatSpaces(energy) + " EU";
        drawCenteredScaled(g, storedText, x + w / 2, y + 4, w - 8, 1.0F, 0xFFFFFFFF);

        // Capacity subtitle line.
        String capText = "из " + formatSpaces(capacity) + " EU";
        drawCenteredScaled(g, capText, x + w / 2, y + 15, w - 8, 0.76F, 0xFF7CA5BE);

        // Horizontal divider above In / Out sub-cells.
        int subY = y + 24;
        g.fill(x + 3, subY, x + w - 3, subY + 1, DIVIDER_COL);

        // Two spacious sub-cells: Вход | Выход.
        int cellTop = subY + 2;
        int cellBot = y + h - 3;
        int midX = x + w / 2;

        g.fill(x + 3, cellTop, midX - 1, cellBot, SUBPANEL_BG);
        g.fill(midX + 1, cellTop, x + w - 3, cellBot, SUBPANEL_BG);
        g.fill(midX, cellTop, midX + 1, cellBot, DIVIDER_COL);

        int leftCx = (x + 3 + midX - 1) / 2;
        int rightCx = (midX + 1 + x + w - 3) / 2;
        int cellW = (midX - 1) - (x + 3) - 4;

        String inVal = formatSpaces(actualIn) + " EU/t";
        String outVal = packets > 1
                ? (formatSpaces(outputTier.getVoltage()) + " x " + packets)
                : (formatSpaces(outputTier.getVoltage()) + " EU/t");

        drawCenteredScaled(g, "Вход", leftCx, cellTop + 1, cellW, 0.68F, GuiHoloSC.LABEL);
        drawCenteredScaled(g, inVal, leftCx, cellTop + 8, cellW, 0.72F,
                actualIn > 0L ? 0xFF7CE0FF : 0xFF6E8EA0);

        drawCenteredScaled(g, "Выход", rightCx, cellTop + 1, cellW, 0.68F, GuiHoloSC.LABEL);
        drawCenteredScaled(g, outVal, rightCx, cellTop + 8, cellW, 0.72F, tierTint);
    }

    /**
     * Draws the compact, lowered bidirectional flow oscilloscope (26px tall, 4 cells of 6px).
     * Zero baseline sits strictly in the vertical center (midY):
     * - Positive flow (+EU/t): live glowing green waveform above center.
     * - Negative flow (-EU/t): live glowing amber waveform below center.
     * - Zero flow or powered off: flat calm centerline strictly in the middle.
     */
    private void drawFlowOscilloscope(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean powered,
            long flow,
            long maxRate
    ) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        int plotX = x + 1;
        int plotY = y + 1;
        int plotW = w - 2;
        int plotH = h - 2; // 24px = 4 cells of 6px -> exact center at plotY + 12.
        int midY = plotY + plotH / 2;

        // Crisp 6px vertical / 12px horizontal oscilloscope grid.
        for (int gx = plotX + 12; gx < plotX + plotW - 1; gx += 12) {
            g.fill(gx, plotY, gx + 1, plotY + plotH, SCOPE_GRID);
        }
        g.fill(plotX, plotY + 6, plotX + plotW, plotY + 7, SCOPE_GRID);
        g.fill(plotX, plotY + 18, plotX + plotW, plotY + 19, SCOPE_GRID);
        // Slightly emphasized central zero baseline strictly in the middle.
        g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_ZERO);

        if (powered && flow != 0L) {
            boolean positive = flow > 0L;
            int waveCol = positive ? SCOPE_GREEN : SCOPE_AMBER;
            int glowCol = positive ? SCOPE_GREEN_GLOW : SCOPE_AMBER_GLOW;

            // Normalized strength in [0.35 .. 1.0] so both small and full flows read clearly.
            double ratio = Math.min(1.0D, Math.abs((double) flow) / Math.max(1.0D, (double) maxRate));
            double maxOffset = (plotH / 2.0D) - 3.0D; // 9px usable in each half.
            double centerShift = (0.35D + 0.35D * ratio) * maxOffset;
            double rippleAmp = (0.18D + 0.16D * ratio) * maxOffset;
            double sign = positive ? -1.0D : 1.0D; // screen Y decreases upward.

            int prevY = midY;
            for (int px = 0; px < plotW; px++) {
                double phase = px * 0.24D - t * 0.42D;
                double wave = Math.sin(phase) * 0.78D + Math.sin(phase * 2.1D + 0.6D) * 0.22D;
                double offset = sign * (centerShift + wave * rippleAmp);
                int wy = Math.clamp(midY + (int) Math.round(offset), plotY + 2, plotY + plotH - 3);

                // Soft translucent fill between centerline and waveform.
                int fillTop = Math.min(wy, midY);
                int fillBot = Math.max(wy, midY);
                if (fillBot > fillTop) {
                    g.fill(plotX + px, fillTop, plotX + px + 1, fillBot, glowCol);
                }

                // Continuous bright trace line.
                int segTop = px == 0 ? wy : Math.min(prevY, wy);
                int segBot = px == 0 ? wy : Math.max(prevY, wy);
                g.fill(plotX + px, segTop, plotX + px + 1, segBot + 1, waveCol);
                prevY = wy;
            }
        } else {
            // Flat calm centerline when OFF or 0 EU/t.
            g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_IDLE);
        }

        // Crisp live flow badge in top-right corner of oscilloscope.
        String flowText = powered ? formatFlow(flow) : "ВЫКЛ";
        int flowCol = !powered ? GuiHoloSC.IDLE : flowColor(flow);
        int textW = Math.min(plotW - 6, Math.round(font.width(flowText) * 0.72F) + 4);
        int badgeX = plotX + plotW - textW - 2;
        int badgeY = plotY + 1;
        g.fill(badgeX, badgeY, plotX + plotW - 1, badgeY + 8, 0xAA06121A);
        drawRightScaled(g, flowText, plotX + plotW - 3, badgeY + 1, plotW - 8, 0.72F, flowCol);
    }

    /**
     * Draws the bottom row under the oscilloscope:
     * - Left: time forecast ("До полного: 38 с" / "До пустого: ..." / "Полный заряд" / "Выключен")
     * - Right: interactive Charge Pad access toggle button ("Все" / "Команда") or storage status chip.
     */
    private void drawFooterRow(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            long energy,
            long capacity,
            long flow,
            boolean powered,
            boolean isPad,
            boolean ownerOnly,
            Tier outputTier,
            int extraOutputMask,
            double relMouseX,
            double relMouseY
    ) {
        String forecast = buildForecastText(energy, capacity, flow, powered);
        int forecastCol;
        if (!powered) {
            forecastCol = GuiHoloSC.IDLE;
        } else if (flow > 0L) {
            forecastCol = 0xFFEAF4FC;
        } else if (flow < 0L) {
            forecastCol = 0xFFFFD885;
        } else {
            forecastCol = 0xFF9AC0D4;
        }

        int textMaxW = w - MODE_BTN_W - 4;
        drawLeftScaled(g, forecast, x + 1, y + 3, textMaxW, 0.72F, forecastCol);

        int bx = x + w - MODE_BTN_W;
        if (isPad) {
            boolean hovered = GuiBigSC.isOver(MODE_BTN_X, FOOTER_Y, MODE_BTN_W, FOOTER_H, relMouseX, relMouseY);
            int border = ownerOnly
                    ? (hovered ? 0xFFFFD978 : 0xFFC89032)
                    : (hovered ? 0xFF7BE8FF : FRAME_CYAN_BRIGHT);
            int bgTop = ownerOnly ? 0xFF3E2B10 : 0xFF0E384A;
            int bgBot = ownerOnly ? 0xFF261A09 : 0xFF082230;
            int txtCol = ownerOnly ? 0xFFFFE49E : 0xFFEAF8FF;
            String label = ownerOnly ? "Команда" : "Все";

            g.fill(bx, y, bx + MODE_BTN_W, y + h, border);
            g.fillGradient(bx + 1, y + 1, bx + MODE_BTN_W - 1, y + h - 1, bgTop, bgBot);
            drawCenteredScaled(g, label, bx + MODE_BTN_W / 2, y + 3, MODE_BTN_W - 4, 0.72F, txtCol);
        } else {
            int outputs = 1 + Integer.bitCount(extraOutputMask);
            String badge = outputs > 1 ? ("Вых: " + outputs) : outputTier.name();
            int badgeCol = outputs > 1 ? 0xFF7CE0FF : tierColor(outputTier);

            g.fill(bx, y, bx + MODE_BTN_W, y + h, FRAME_CYAN);
            g.fill(bx + 1, y + 1, bx + MODE_BTN_W - 1, y + h - 1, SUBPANEL_BG);
            drawCenteredScaled(g, badge, bx + MODE_BTN_W / 2, y + 3, MODE_BTN_W - 4, 0.72F, badgeCol);
        }
    }

    private static String buildForecastText(long energy, long capacity, long flow, boolean powered) {
        if (!powered) {
            return "Питание выкл.";
        }
        if (flow > 0L && energy < capacity) {
            double secs = (capacity - energy) / (double) (flow * 20L);
            return "До полного: " + formatTimeShort(secs);
        }
        if (flow < 0L && energy > 0L) {
            double secs = energy / (double) (-flow * 20L);
            return "До пустого: " + formatTimeShort(secs);
        }
        if (capacity > 0L && energy >= capacity) {
            return "Полный заряд";
        }
        if (energy <= 0L) {
            return "Разряжен";
        }
        return "Стабильно";
    }

    @Override
    protected void renderLabels(
            GuiGraphics g,
            int mouseX,
            int mouseY
    ) {
        GuiBigSC.labels(
                g,
                font,
                Component.translatable("sc.gui.upgrades"),
                playerInventoryTitle
        );

        int installed = 0;
        for (var slot : menu.slots) {
            if (slot.y == SCMenuLayout.UPG_Y
                    && slot.x >= SCMenuLayout.UPG_X
                    && slot.x < SCMenuLayout.UPG_X + UPGRADE_SLOTS * 18
                    && (slot.x - SCMenuLayout.UPG_X) % 18 == 0
                    && slot.hasItem()) {
                installed++;
            }
        }

        GuiBigSC.drawUpgradeSummary(
                g,
                font,
                installed + " / " + UPGRADE_SLOTS,
                formatCompact(menu.getSyncedMaxEnergy()) + " EU"
        );
    }

    @Override
    public void render(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        super.render(g, mouseX, mouseY, partialTick);

        double relMouseX = mouseX - leftPos;
        double relMouseY = mouseY - topPos;

        List<Component> powerTooltip = powerWidget.tooltip(relMouseX, relMouseY);
        if (!powerTooltip.isEmpty()) {
            g.renderComponentTooltip(font, powerTooltip, mouseX, mouseY);
            return;
        }

        if (menu.isSyncedChargePad()
                && GuiBigSC.isOver(MODE_BTN_X, FOOTER_Y, MODE_BTN_W, FOOTER_H, relMouseX, relMouseY)) {
            boolean ownerOnly = menu.isSyncedPadOwnerOnly();
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal(ownerOnly
                                    ? "Доступ: Владелец и команда"
                                    : "Доступ: Все игроки"),
                            Component.literal("Нажмите, чтобы переключить")
                    ),
                    mouseX,
                    mouseY
            );
            return;
        }

        if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                relMouseX,
                relMouseY
        ) || GuiBigSC.isOver(CAP_X, CAP_Y, CAP_W, CAP_H, relMouseX, relMouseY)
                || GuiBigSC.isOver(RIGHT_X, CARD_Y, RIGHT_W, CARD_H, relMouseX, relMouseY)) {
            long energy = menu.getSyncedEnergy();
            long capacity = menu.getSyncedMaxEnergy();
            long flow = menu.getSyncedFlowPerTick();
            long actualIn = menu.isSyncedPowerOn() ? menu.getSyncedReceivedPerTick() : 0L;
            int pct = Math.round(fraction(energy, capacity) * 100.0F);
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(
                    formatSpaces(energy) + " / " + formatSpaces(capacity) + " EU (" + pct + "%)"
            ));
            lines.add(Component.literal("Вход сейчас: " + formatSpaces(actualIn) + " EU/t | Поток: " + formatFlow(flow)));
            String inStr = menu.isSyncedAcceptsAnyVoltage()
                    ? "любое напряжение"
                    : ("до " + formatSpaces(menu.getSyncedInputTier().getVoltage()) + " EU/t");
            int packets = menu.getSyncedPacketsPerTick();
            String outStr = packets > 1
                    ? (formatSpaces(menu.getSyncedOutputTier().getVoltage()) + " x " + packets + " EU/t")
                    : (formatSpaces(menu.getSyncedOutputTier().getVoltage()) + " EU/t");
            lines.add(Component.literal("Макс. вход: " + inStr + " | Выход: " + outStr));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }

        if (GuiBigSC.isOver(RIGHT_X, SCOPE_Y, RIGHT_W, SCOPE_H, relMouseX, relMouseY)) {
            long flow = menu.getSyncedFlowPerTick();
            String forecast = buildForecastText(
                    menu.getSyncedEnergy(),
                    menu.getSyncedMaxEnergy(),
                    flow,
                    menu.isSyncedPowerOn()
            );
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal("Поток энергии: " + formatFlow(flow)),
                            Component.literal(forecast)
                    ),
                    mouseX,
                    mouseY
            );
            return;
        }

        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(
            double mouseX,
            double mouseY,
            int button
    ) {
        if (powerWidget.mouseClicked(
                mouseX,
                mouseY,
                button,
                leftPos,
                topPos,
                menu.containerId,
                menu.getBlockPos()
        )) {
            return true;
        }

        if (button == 0 && menu.isSyncedChargePad()) {
            double relX = mouseX - leftPos;
            double relY = mouseY - topPos;
            if (GuiBigSC.isOver(MODE_BTN_X, FOOTER_Y, MODE_BTN_W, FOOTER_H, relX, relY)) {
                SCNetwork.sendButtonClick(
                        menu.containerId,
                        menu.getBlockPos(),
                        EnergyStorageMenu.BTN_PAD_MODE,
                        0
                );
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static float itemChargeFraction(ItemStack stack) {
        if (stack.isEmpty()) {
            return -1.0F;
        }
        IEnergyItemSC euItem = stack.getCapability(SCCapabilities.EU_ITEM);
        if (euItem != null) {
            long max = euItem.getMaxEnergy(stack);
            return max > 0L ? fraction(euItem.getEnergy(stack), max) : -1.0F;
        }
        IEnergyStorage feItem = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (feItem != null) {
            int max = feItem.getMaxEnergyStored();
            return max > 0 ? fraction(feItem.getEnergyStored(), max) : -1.0F;
        }
        return -1.0F;
    }

    private void drawLeftScaled(
            GuiGraphics g,
            String text,
            int x,
            int y,
            int maxWidth,
            float baseScale,
            int color
    ) {
        if (text == null || text.isEmpty() || maxWidth <= 2) {
            return;
        }
        int rawW = font.width(text);
        float scale = rawW > 0 ? Math.min(baseScale, maxWidth / (float) rawW) : baseScale;
        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            g.drawString(font, text, 0, 0, color, false);
        } finally {
            g.pose().popPose();
        }
    }

    private void drawRightScaled(
            GuiGraphics g,
            String text,
            int rightX,
            int y,
            int maxWidth,
            float baseScale,
            int color
    ) {
        if (text == null || text.isEmpty() || maxWidth <= 2) {
            return;
        }
        int rawW = font.width(text);
        float scale = rawW > 0 ? Math.min(baseScale, maxWidth / (float) rawW) : baseScale;
        float drawW = rawW * scale;
        g.pose().pushPose();
        try {
            g.pose().translate(rightX - drawW, y, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            g.drawString(font, text, 0, 0, color, false);
        } finally {
            g.pose().popPose();
        }
    }

    private void drawCenteredScaled(
            GuiGraphics g,
            String text,
            int centerX,
            int y,
            int maxWidth,
            float baseScale,
            int color
    ) {
        if (text == null || text.isEmpty() || maxWidth <= 2) {
            return;
        }
        int rawW = font.width(text);
        float scale = rawW > 0 ? Math.min(baseScale, maxWidth / (float) rawW) : baseScale;
        float drawW = rawW * scale;
        g.pose().pushPose();
        try {
            g.pose().translate(centerX - drawW * 0.5F, y, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            g.drawString(font, text, 0, 0, color, false);
        } finally {
            g.pose().popPose();
        }
    }

    private static float fraction(long value, long maximum) {
        if (maximum <= 0L || value <= 0L) {
            return 0.0F;
        }
        if (value >= maximum) {
            return 1.0F;
        }
        return (float) ((double) value / maximum);
    }

    private static int flowColor(long flow) {
        if (flow > 0L) {
            return GuiHoloSC.OK;
        }
        if (flow < 0L) {
            return GuiHoloSC.WARN;
        }
        return GuiHoloSC.IDLE;
    }

    private static int tierColor(Tier tier) {
        return switch (tier) {
            case LV -> 0xFF91E6A1;
            case MV -> 0xFFFFA94D;
            case HV -> 0xFFFFDD72;
            case EV -> 0xFFC78CFF;
            case IV -> 0xFF66E6D4;
            case QV -> 0xFF70B8FF;
            case XV -> 0xFFFF7AE0;
            case SV -> 0xFFFF6678;
        };
    }

    private static int brighten(int argb, int delta) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, ((argb >>> 16) & 0xFF) + delta);
        int gr = Math.min(255, ((argb >>> 8) & 0xFF) + delta);
        int b = Math.min(255, (argb & 0xFF) + delta);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    private static String formatSpaces(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }

    private static String formatFlow(long value) {
        return (value > 0L ? "+" : "") + formatSpaces(value) + " EU/t";
    }

    private static String formatTimeShort(double seconds) {
        long s = Math.max(1L, (long) Math.ceil(seconds));
        if (s >= 3600L) {
            long h = s / 3600L;
            long m = (s % 3600L) / 60L;
            return m > 0 ? h + "ч " + m + "м" : h + "ч";
        }
        if (s >= 60L) {
            long m = s / 60L;
            long rem = s % 60L;
            return rem > 0 ? m + "м " + rem + "с" : m + "м";
        }
        return s + " с";
    }

    private static String formatCompact(long value) {
        if (value < 1_000L) {
            return Long.toString(value);
        }
        double scaled = value;
        String suffix = "";
        for (String unit : new String[]{"k", "M", "G", "T", "P", "E"}) {
            scaled /= 1_000.0D;
            suffix = unit;
            if (scaled < 999.95D) {
                break;
            }
        }
        return String.format(Locale.ROOT, "%.1f%s", scaled, suffix);
    }
}
