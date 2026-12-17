package com.sc.client.gui;

import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.menu.EnergyConverterMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Fusion Variant A UI for Energy Converter (EU <-> FE):
 * - Left & Right: twin tall riveted steel-and-copper glass plasma capacitors ("EU" glowing
 *   cyan-green on the left, "FE" glowing fiery-orange on the right) with brass insulator coils,
 *   live plasma fill, particles, electric arcs, and centered % readouts.
 * - Center top: clickable conversion direction toggle ("EU -> FE" / "FE -> EU" / "EU <-> FE")
 *   above a transparent copper-ringed plasma conduit bridge where cyan EU arcs morph into
 *   orange FE arcs in the active flow direction.
 * - Center middle: conversion rate & loss line + vertically centered dual-trace EU/FE
 *   oscilloscope with intertwining cyan-green EU and fiery-orange FE waveforms.
 * - Bottom row: 6 Russian side-configuration buttons (Низ, Верх, С, Ю, З, В; LMB cycles
 *   mode Выкл/Вход/Выход, RMB cycles buffer Авто/EU/FE).
 * - Bottom bar: 6 expansion module slots + summary + battery charger pocket below the
 *   approved Variant 1 right-side energy gauge.
 */
public final class EnergyConverterScreen
        extends AbstractContainerScreen<EnergyConverterMenu> {

    private static final int MODULE_SLOTS = 6;

    // Twin vertical plasma capacitors (40x72, y = 25..97).
    private static final int CAP_Y = 25;
    private static final int CAP_W = 40;
    private static final int CAP_H = 72;
    private static final int EU_CAP_X = 13;
    private static final int FE_CAP_X = 163;

    // Center direction button & dual-trace oscilloscope.
    private static final int CONV_X = 80;
    private static final int CONV_Y = 25;
    private static final int CONV_W = 56;
    private static final int CONV_H = 12;

    private static final int SCOPE_X = 56;
    private static final int SCOPE_Y = 64;
    private static final int SCOPE_W = 104;
    private static final int SCOPE_H = 31;

    // Bottom 6 side configuration buttons (y = 99..112, h = 13).
    private static final int SIDE_X = 13;
    private static final int SIDE_Y = 99;
    private static final int SIDE_W = 31;
    private static final int SIDE_H = 13;
    private static final int SIDE_STEP = 32;

    private static final int FRAME_CYAN = 0xFF28586E;
    private static final int PANEL_BG = 0xFF07131C;
    private static final int EU_COL = 0xFF4AE8A8;
    private static final int EU_GLOW = 0x444AE8A8;
    private static final int FE_COL = 0xFFFF8E3C;
    private static final int FE_GLOW = 0x44FF8E3C;
    private static final int SCOPE_GRID = 0xFF0E2532;
    private static final int SCOPE_ZERO = 0xFF1A3F50;
    private static final int SCOPE_IDLE = 0xFF2A4554;

    private static final Direction[] FACES = {
            Direction.DOWN,
            Direction.UP,
            Direction.NORTH,
            Direction.SOUTH,
            Direction.WEST,
            Direction.EAST
    };

    private static final String[] FACE_SHORT = {"Низ", "Верх", "С", "Ю", "З", "В"};
    private static final String[] FACE_FULL = {"Низ", "Верх", "Север", "Юг", "Запад", "Восток"};

    private final GuiPowerSC powerWidget;

    public EnergyConverterScreen(
            EnergyConverterMenu menu,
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
                return menu.getSyncedTier();
            }

            @Override
            @Nullable
            public Tier lineTier() {
                return null;
            }

            @Override
            public boolean acceptsAnyVoltage() {
                return false;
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

        final long eu = menu.getSyncedEu();
        final long maxEu = menu.getSyncedMaxEu();
        final long fe = menu.getSyncedFe();
        final long maxFe = menu.getSyncedMaxFe();
        final long convEu = menu.getSyncedConvEuPerTick();
        final long convFe = menu.getSyncedConvFePerTick();
        final int dir = menu.getSyncedConversionDir();
        final int lossPct = menu.getSyncedLossPct();
        final boolean powerOn = menu.isSyncedPowerOn();
        final boolean converting = powerOn && (convEu > 0L || convFe > 0L);

        final float euFrac = fraction(eu, maxEu);
        final float feFrac = fraction(fe, maxFe);
        final float animTime = (Util.getMillis() % 3_600_000L) / 50.0F;
        final double relMouseX = mouseX - x;
        final double relMouseY = mouseY - y;

        // 1. Classic 1.7.10 steel window (6 module slots) + title bar + holographic screen.
        GuiBigSC.window(g, x, y, true, MODULE_SLOTS);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedTier());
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

        // 2. Twin tall riveted glass plasma capacitors: EU (left) & FE (right).
        drawPlasmaCapacitor(
                g,
                x + EU_CAP_X,
                y + CAP_Y,
                CAP_W,
                CAP_H,
                animTime,
                euFrac,
                powerOn,
                converting,
                "EU",
                true
        );
        drawPlasmaCapacitor(
                g,
                x + FE_CAP_X,
                y + CAP_Y,
                CAP_W,
                CAP_H,
                animTime,
                feFrac,
                powerOn,
                converting,
                "FE",
                false
        );

        // 3. Center top: clickable conversion direction toggle button & transparent plasma bridge.
        drawDirectionButton(g, x + CONV_X, y + CONV_Y, CONV_W, CONV_H, dir, relMouseX, relMouseY);
        drawPlasmaConduitBridge(
                g,
                x + EU_CAP_X + CAP_W - 2,
                y + 42,
                x + FE_CAP_X + 2,
                animTime,
                powerOn,
                converting,
                dir
        );

        // 4. Center telemetry line (rate & loss) directly above the dual-trace oscilloscope.
        drawCenterRateLine(g, x + SCOPE_X, y + 55, SCOPE_W, powerOn, convEu, convFe, dir, lossPct);

        // 5. Center middle: vertically centered dual-trace EU (cyan-green) & FE (orange) oscilloscope.
        long maxEuRate = Math.max(1L, menu.getSyncedTier().getVoltage());
        drawDualOscilloscope(
                g,
                x + SCOPE_X,
                y + SCOPE_Y,
                SCOPE_W,
                SCOPE_H,
                animTime,
                powerOn,
                converting,
                convEu,
                maxEuRate
        );

        // 6. Bottom row: 6 Russian side-configuration buttons.
        for (int i = 0; i < FACES.length; i++) {
            drawSideButton(g, x, y, i, relMouseX, relMouseY);
        }

        // 7. Battery charger slot under the right energy gauge (1.7.10 layout).
        ItemStack chargeItem = menu.getSlot(0).getItem();
        long itemCharge = 0L;
        long itemCap = 0L;
        if (!chargeItem.isEmpty()) {
            IEnergyItemSC euCap = chargeItem.getCapability(SCCapabilities.EU_ITEM);
            if (euCap != null) {
                itemCharge = euCap.getEnergy(chargeItem);
                itemCap = euCap.getMaxEnergy(chargeItem);
            } else {
                IEnergyStorage feCap = chargeItem.getCapability(Capabilities.EnergyStorage.ITEM);
                if (feCap != null) {
                    itemCharge = feCap.getEnergyStored();
                    itemCap = feCap.getMaxEnergyStored();
                }
            }
        }
        boolean chargingItem = powerOn && (eu > 0L || fe > 0L)
                && !chargeItem.isEmpty() && itemCap > 0L && itemCharge < itemCap;
        GuiBatterySlotSC.draw(g, x, y, chargeItem, itemCharge, itemCap, true, chargingItem);

        // 8. Far right sidebar: approved Variant 1 energy gauge + power/redstone buttons.
        GuiEnergyGaugeSC.draw(
                g,
                x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                euFrac
        );
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    /**
     * Draws one tall riveted steel-and-copper glass plasma capacitor (40x72) with twin brass
     * insulators, labeled cap ("EU" or "FE"), live plasma fill, bubbles, arcs, and centered %.
     */
    private void drawPlasmaCapacitor(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            float fillFrac,
            boolean powered,
            boolean converting,
            String label,
            boolean isEu
    ) {
        int capL = x + 1;
        int capR = x + w - 1;
        int topCapY = y + 8;
        int glassTopY = y + 17;
        int glassBotY = y + h - 8;
        int botY = y + h - 1;

        int accent = isEu ? EU_COL : FE_COL;

        // Twin ribbed brass insulator coils on top.
        drawInsulatorCoil(g, x + 7, y, 7, 8);
        drawInsulatorCoil(g, x + w - 14, y, 7, 8);

        if (powered && converting && fillFrac > 0.04F) {
            int sparkFrame = ((int) (t * 0.75F) + (isEu ? 0 : 7)) % 14;
            if (sparkFrame < 4) {
                int sy = y + 2 + (sparkFrame % 2);
                g.fill(x + 15, sy, x + 25, sy + 1, accent);
                g.fill(x + 19, sy - 1, x + 22, sy, 0xFFFFFFFF);
            }
        }

        // Top & bottom riveted steel/copper caps.
        drawCapacitorCap(g, capL, topCapY, capR - capL, glassTopY - topCapY, label, accent, true);
        drawCapacitorCap(g, capL, glassBotY, capR - capL, botY - glassBotY, "", accent, false);

        // Armored glass cylinder housing.
        int bodyL = x + 3;
        int bodyR = x + w - 3;
        int innerL = bodyL + 3;
        int innerR = bodyR - 3;
        int innerT = glassTopY + 1;
        int innerB = glassBotY - 1;
        int innerW = innerR - innerL;
        int innerH = innerB - innerT;

        g.fill(bodyL, glassTopY, bodyR, glassBotY, 0xFF151E26);
        g.fill(bodyL, glassTopY, bodyL + 3, glassBotY, 0xFF475461);
        g.fill(bodyL + 1, glassTopY, bodyL + 2, glassBotY, 0xFF7B8C9C);
        g.fill(bodyL + 2, glassTopY, bodyL + 3, glassBotY, 0xFF28323B);

        g.fill(bodyR - 3, glassTopY, bodyR, glassBotY, 0xFF39444F);
        g.fill(bodyR - 2, glassTopY, bodyR - 1, glassBotY, 0xFF607080);
        g.fill(bodyR - 1, glassTopY, bodyR, glassBotY, 0xFF232B33);

        // Dark recessed glass interior.
        g.fill(innerL, innerT, innerR, innerB, 0xFF07131B);
        g.fill(innerL, innerT, innerL + 2, innerB, 0xFF0B1C26);
        g.fill(innerR - 2, innerT, innerR, innerB, 0xFF050E15);

        int fillH = Math.round(innerH * Math.clamp(fillFrac, 0.0F, 1.0F));
        if (fillH > 0) {
            int fillTop = innerB - fillH;
            int darkCol;
            int coreCol;
            int edgeCol;
            if (!powered) {
                darkCol = isEu ? 0xFF183338 : 0xFF382418;
                coreCol = isEu ? 0xFF2B5258 : 0xFF583824;
                edgeCol = isEu ? 0xFF4B7A82 : 0xFF82563A;
            } else if (isEu) {
                darkCol = 0xFF157A48;
                coreCol = 0xFF3CE088;
                edgeCol = 0xFFA4FFD0;
            } else {
                darkCol = 0xFF9C3E10;
                coreCol = 0xFFFF8628;
                edgeCol = 0xFFFFDF80;
            }

            g.fill(innerL, fillTop, innerR, innerB, darkCol);
            g.fill(innerL + 2, fillTop, innerR - 2, innerB, coreCol);
            g.fill(innerL + 6, fillTop, innerR - 6, innerB, brighten(coreCol, 30));

            // Glowing meniscus top surface.
            g.fill(innerL, fillTop, innerR, Math.min(innerB, fillTop + 2), edgeCol);
            if (fillTop + 1 < innerB) {
                g.fill(innerL + 3, fillTop, innerR - 3, fillTop + 1, 0xCCFFFFFF);
            }

            // Live plasma particles & lightning arcs when powered.
            if (powered) {
                int count = converting ? 5 : 2;
                float spd = converting ? 0.55F : 0.22F;
                for (int k = 0; k < count; k++) {
                    float phase = ((t * spd * 0.08F) + k * 0.21F + (isEu ? 0.0F : 0.5F)) % 1.0F;
                    int py = innerT + 2 + (int) ((1.0F - phase) * (innerH - 5));
                    int px = innerL + 3 + ((k * 7 + (int) (t * 0.16F)) % Math.max(1, innerW - 6));
                    g.fill(px, py, px + 1, py + 1, py >= fillTop ? 0xDDFFFFFF : ((edgeCol & 0x00FFFFFF) | 0xAA000000));
                }

                if (fillH >= 10 && (converting || ((int) t) % 24 < 6)) {
                    int seed = (int) (t * (converting ? 0.9F : 0.35F)) + (isEu ? 3 : 19);
                    int ax = innerL + innerW / 2;
                    int segs = Math.min(5, Math.max(2, fillH / 8));
                    int stepY = Math.max(3, (fillH - 4) / segs);
                    int ay = fillTop + 2;
                    for (int s = 0; s < segs && ay < innerB - 2; s++) {
                        int hash = ((seed * 31 + s * 17) ^ (s * 11)) & 7;
                        int nextX = Math.clamp(ax + (hash - 3), innerL + 3, innerR - 4);
                        int nextY = Math.min(innerB - 2, ay + stepY);
                        drawBoltSegment(g, ax, ay, nextX, nextY, edgeCol);
                        ax = nextX;
                        ay = nextY;
                    }
                }
            }
        }

        // Specular glass reflections.
        g.fill(innerL + 1, innerT + 1, innerL + 2, innerB - 1, 0x3CD8F4FF);
        g.fill(innerR - 2, innerT + 1, innerR - 1, innerB - 1, 0x22A8D8EE);

        // Crisp centered percentage readout.
        String pctText = Math.round(fillFrac * 100.0F) + "%";
        int pctY = innerT + (innerH - 7) / 2;
        int pctBgW = Math.min(innerW - 2, font.width(pctText) + 4);
        int pctBgX = x + w / 2 - pctBgW / 2;
        g.fill(pctBgX, pctY - 1, pctBgX + pctBgW, pctY + 8, 0x9906121A);
        drawCenteredScaled(
                g,
                pctText,
                x + w / 2,
                pctY,
                innerW - 2,
                0.86F,
                powered ? 0xFFFFFFFF : 0xFF9CB2C0
        );
    }

    private static void drawInsulatorCoil(GuiGraphics g, int x, int y, int w, int h) {
        int cx = x + w / 2;
        g.fill(cx - 1, y, cx + 2, y + h, 0xFF3E4954);
        g.fill(cx, y, cx + 1, y + h, 0xFF8C9CAC);
        g.fill(cx - 1, y, cx + 2, y + 2, 0xFFE3B052);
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
            String label,
            int accent,
            boolean topCap
    ) {
        g.fill(x + 1, y, x + w - 1, y + h, 0xFF1A222A);
        g.fill(x, y + 1, x + w, y + h - 1, 0xFF1A222A);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF5D6A78, 0xFF36404B);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, 0xFF93A3B3);

        // Copper side brackets.
        g.fill(x + 1, y + 2, x + 6, y + h - 1, 0xFF8E542B);
        g.fill(x + 2, y + 2, x + 5, y + h - 2, 0xFFCC8442);
        g.fill(x + w - 6, y + 2, x + w - 1, y + h - 1, 0xFF7B4723);
        g.fill(x + w - 5, y + 2, x + w - 2, y + h - 2, 0xFFB87439);

        if (!label.isEmpty()) {
            int pL = x + 8;
            int pR = x + w - 8;
            g.fill(pL, y + 1, pR, y + h - 2, 0xFF1B2530);
            int sy = topCap ? (y + h - 2) : (y + 1);
            g.fill(pL, sy, pR, sy + 1, accent);
            drawCenteredScaled(g, label, x + w / 2, y + 2, pR - pL - 2, 0.72F, accent);
        } else {
            g.fill(x + 8, y + 2, x + w - 8, y + h - 2, 0xFF28323C);
            g.fill(x + 8, y + 2, x + w - 8, y + 3, accent);
        }
    }

    /**
     * Draws the clickable holographic direction button with crisp pixel arrow (no Unicode arrow dependency).
     */
    private void drawDirectionButton(
            GuiGraphics g,
            int bx,
            int by,
            int bw,
            int bh,
            int dir,
            double relMouseX,
            double relMouseY
    ) {
        boolean hovered = GuiBigSC.isOver(CONV_X, CONV_Y, CONV_W, CONV_H, relMouseX, relMouseY);
        int border = switch (dir) {
            case 0 -> hovered ? 0xFF7CEEFF : 0xFF42C4E8;
            case 1 -> hovered ? 0xFFFFBA66 : 0xFFE68A38;
            default -> hovered ? 0xFF8CFFAD : 0xFF4CE07A;
        };
        int bgTop = hovered ? 0xFF16384A : 0xFF0E2636;
        int bgBot = 0xFF071622;

        g.fill(bx, by, bx + bw, by + bh, border);
        g.fillGradient(bx + 1, by + 1, bx + bw - 1, by + bh - 1, bgTop, bgBot);

        // Draw "EU" on left, pixel arrow in middle, "FE" on right.
        int cy = by + bh / 2;
        drawCenteredScaled(g, "EU", bx + 13, by + 3, 18, 0.76F, EU_COL);
        drawCenteredScaled(g, "FE", bx + bw - 13, by + 3, 18, 0.76F, FE_COL);

        int ax1 = bx + 23;
        int ax2 = bx + bw - 23;
        int arrowCol = hovered ? 0xFFFFFFFF : border;
        g.fill(ax1, cy, ax2, cy + 1, arrowCol);
        if (dir == 0 || dir == 2) {
            // Right arrowhead.
            g.fill(ax2 - 2, cy - 1, ax2 - 1, cy + 2, arrowCol);
            g.fill(ax2 - 3, cy - 2, ax2 - 2, cy + 3, arrowCol);
        }
        if (dir == 1 || dir == 2) {
            // Left arrowhead.
            g.fill(ax1 + 1, cy - 1, ax1 + 2, cy + 2, arrowCol);
            g.fill(ax1 + 2, cy - 2, ax1 + 3, cy + 3, arrowCol);
        }
    }

    /**
     * Draws the transparent copper-ringed horizontal plasma conduit linking the EU and FE
     * capacitors, with live plasma lightning morphing from cyan-green (EU) to orange (FE).
     */
    private static void drawPlasmaConduitBridge(
            GuiGraphics g,
            int x1,
            int y,
            int x2,
            float t,
            boolean powered,
            boolean converting,
            int dir
    ) {
        if (x2 <= x1 + 8) {
            return;
        }
        int h = 9;
        // Dark steel & glass conduit housing.
        g.fill(x1, y, x2, y + h, 0xFF18222B);
        g.fill(x1, y + 1, x2, y + h - 1, 0xFF0A1722);
        // Glass specular sheen along top edge.
        g.fill(x1 + 2, y + 1, x2 - 2, y + 2, 0x33C8F0FF);

        // Live morphing plasma stream & lightning arc inside the glass tube!
        if (powered) {
            int span = x2 - x1 - 4;
            int startX = x1 + 2;
            int midY = y + h / 2;
            float flowDir = dir == 1 ? -1.0F : 1.0F;
            int activeH = converting ? 5 : 3;
            int topBand = midY - activeH / 2;

            for (int px = 0; px < span; px++) {
                float u = px / (float) Math.max(1, span - 1);
                int baseCol = lerpColor(EU_COL, FE_COL, u);
                int alpha = converting ? 0x66 : 0x26;
                g.fill(startX + px, topBand, startX + px + 1, topBand + activeH, (baseCol & 0x00FFFFFF) | (alpha << 24));
            }

            if (converting) {
                // Travelling plasma lightning wave & bright core pulses along the flow direction.
                int prevY = midY;
                for (int px = 0; px < span; px += 2) {
                    float u = px / (float) Math.max(1, span - 1);
                    int col = lerpColor(EU_COL, FE_COL, u);
                    double wave = Math.sin(px * 0.22D - t * 0.65D * flowDir) * 2.1D
                            + Math.sin(px * 0.55D + t * 0.9D) * 0.8D;
                    int ay = Math.clamp(midY + (int) Math.round(wave), y + 2, y + h - 3);
                    int sTop = px == 0 ? ay : Math.min(prevY, ay);
                    int sBot = px == 0 ? ay : Math.max(prevY, ay);
                    g.fill(startX + px, sTop, startX + px + 2, sBot + 1, col);
                    g.fill(startX + px, ay, startX + px + 1, ay + 1, 0xEEFFFFFF);
                    prevY = ay;
                }

                // Bright energy packet pulses gliding from source to target capacitor.
                for (int k = 0; k < 3; k++) {
                    float p = ((t * 0.38F) + k / 3.0F) % 1.0F;
                    float u = dir == 1 ? (1.0F - p) : p;
                    int px = startX + (int) (u * (span - 4));
                    g.fill(px, midY - 1, px + 3, midY + 2, 0xCCFFFFFF);
                }
            }
        }

        // Four riveted copper coupling collars along the conduit.
        int third = (x2 - x1) / 3;
        drawConduitCollar(g, x1, y - 1, 3, h + 2);
        drawConduitCollar(g, x1 + third - 1, y - 1, 4, h + 2);
        drawConduitCollar(g, x2 - third - 3, y - 1, 4, h + 2);
        drawConduitCollar(g, x2 - 3, y - 1, 3, h + 2);
    }

    private static void drawConduitCollar(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF28170E);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFB86E34);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, 0xFFE8A95C);
    }

    private void drawCenterRateLine(
            GuiGraphics g,
            int x,
            int y,
            int w,
            boolean powerOn,
            long convEu,
            long convFe,
            int dir,
            int lossPct
    ) {
        String text;
        int col;
        if (!powerOn) {
            text = "Питание выкл. · Потери " + lossPct + "%";
            col = GuiHoloSC.IDLE;
        } else if (convEu == 0L && convFe == 0L) {
            text = "Ожидание · Потери " + lossPct + "%";
            col = 0xFF9AC0D4;
        } else if (dir == 1) {
            text = formatSpaces(convFe) + " FE/t -> " + formatSpaces(convEu) + " EU/t · " + lossPct + "%";
            col = 0xFFEAF6FF;
        } else {
            text = formatSpaces(convEu) + " EU/t -> " + formatSpaces(convFe) + " FE/t · " + lossPct + "%";
            col = 0xFFEAF6FF;
        }
        drawCenteredScaled(g, text, x + w / 2, y, w, 0.66F, col);
    }

    /**
     * Draws the center vertically-centered dual-trace EU (cyan-green) & FE (fiery-orange)
     * oscilloscope directly beneath the plasma bridge (104x31).
     */
    private static void drawDualOscilloscope(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean powerOn,
            boolean converting,
            long convEu,
            long maxEuRate
    ) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        int plotX = x + 1;
        int plotY = y + 1;
        int plotW = w - 2;
        int plotH = h - 2; // 29px -> exact center at plotY + 14.
        int midY = plotY + plotH / 2;

        // Clean oscilloscope grid + emphasized centerline.
        for (int gx = plotX + 12; gx < plotX + plotW - 1; gx += 12) {
            g.fill(gx, plotY, gx + 1, plotY + plotH, SCOPE_GRID);
        }
        g.fill(plotX, midY - 7, plotX + plotW, midY - 6, SCOPE_GRID);
        g.fill(plotX, midY + 7, plotX + plotW, midY + 8, SCOPE_GRID);
        g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_ZERO);

        if (powerOn && converting) {
            double ratio = Math.clamp(convEu / (double) Math.max(1L, maxEuRate), 0.35D, 1.0D);
            double amp = 4.0D + 6.5D * ratio; // symmetrically centered around midY!

            // 1. Cyan-green EU waveform.
            int prevEuY = midY;
            for (int px = 0; px < plotW; px++) {
                double phase = px * 0.22D - t * 0.42D;
                int wy = Math.clamp(midY + (int) Math.round(Math.sin(phase) * amp), plotY + 2, plotY + plotH - 3);
                int top = Math.min(wy, midY);
                int bot = Math.max(wy, midY);
                if (bot > top) {
                    g.fill(plotX + px, top, plotX + px + 1, bot, EU_GLOW);
                }
                int sTop = px == 0 ? wy : Math.min(prevEuY, wy);
                int sBot = px == 0 ? wy : Math.max(prevEuY, wy);
                g.fill(plotX + px, sTop, plotX + px + 1, sBot + 1, EU_COL);
                prevEuY = wy;
            }

            // 2. Fiery-orange FE waveform (phase-shifted by ~110 deg so both intertwine cleanly!).
            int prevFeY = midY;
            for (int px = 0; px < plotW; px++) {
                double phase = px * 0.22D - t * 0.42D + 1.95D;
                int wy = Math.clamp(midY + (int) Math.round(Math.sin(phase) * (amp * 0.92D)), plotY + 2, plotY + plotH - 3);
                int top = Math.min(wy, midY);
                int bot = Math.max(wy, midY);
                if (bot > top) {
                    g.fill(plotX + px, top, plotX + px + 1, bot, FE_GLOW);
                }
                int sTop = px == 0 ? wy : Math.min(prevFeY, wy);
                int sBot = px == 0 ? wy : Math.max(prevFeY, wy);
                g.fill(plotX + px, sTop, plotX + px + 1, sBot + 1, FE_COL);
                prevFeY = wy;
            }
        } else {
            g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_IDLE);
        }
    }

    /**
     * Draws one of the 6 bottom Russian side buttons (Низ, Верх, С, Ю, З, В).
     */
    private void drawSideButton(
            GuiGraphics g,
            int guiX,
            int guiY,
            int index,
            double relMouseX,
            double relMouseY
    ) {
        Direction face = FACES[index];
        int mode = menu.getSyncedSideMode(face);     // 0=OFF, 1=IN, 2=OUT
        int buffer = menu.getSyncedSideBuffer(face); // 0=AUTO, 1=EU, 2=FE

        int localX = SIDE_X + index * SIDE_STEP;
        int bx = guiX + localX;
        int by = guiY + SIDE_Y;
        boolean hovered = GuiBigSC.isOver(localX, SIDE_Y, SIDE_W, SIDE_H, relMouseX, relMouseY);

        int accent;
        int bgTop;
        int bgBot;
        if (mode == 0) {
            accent = hovered ? 0xFF6B8599 : 0xFF3E5262;
            bgTop = 0xFF101C26;
            bgBot = 0xFF081018;
        } else if (buffer == 1) {
            accent = hovered ? 0xFF80F6FF : 0xFF42C8E8;
            bgTop = 0xFF0E3444;
            bgBot = 0xFF081F2B;
        } else if (buffer == 2) {
            accent = hovered ? 0xFFFFBA66 : 0xFFE68634;
            bgTop = 0xFF402510;
            bgBot = 0xFF261509;
        } else {
            accent = mode == 1 ? (hovered ? 0xFF8AFFAD : 0xFF4CE07A) : (hovered ? 0xFF9EE4FF : 0xFF56B4DC);
            bgTop = 0xFF122C3C;
            bgBot = 0xFF091A26;
        }

        g.fill(bx, by, bx + SIDE_W, by + SIDE_H, accent);
        g.fillGradient(bx + 1, by + 1, bx + SIDE_W - 1, by + SIDE_H - 1, bgTop, bgBot);

        String tag;
        if (mode == 0) {
            tag = FACE_SHORT[index] + ": -";
        } else if (buffer == 1) {
            tag = FACE_SHORT[index] + ": EU";
        } else if (buffer == 2) {
            tag = FACE_SHORT[index] + ": FE";
        } else {
            tag = FACE_SHORT[index] + ": " + (mode == 1 ? "Вх" : "Вых");
        }

        int txtCol = mode == 0 ? 0xFF88A0B0 : (hovered ? 0xFFFFFFFF : 0xFFEAF6FF);
        drawCenteredScaled(g, tag, bx + SIDE_W / 2, by + 3, SIDE_W - 3, 0.64F, txtCol);

        // Tiny bottom indicator bar showing IN (green) / OUT (gold-cyan) / OFF (none).
        if (mode != 0) {
            int indCol = mode == 1 ? 0xFF5AE66E : 0xFFFFC852;
            g.fill(bx + 3, by + SIDE_H - 2, bx + SIDE_W - 3, by + SIDE_H - 1, indCol);
        }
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
        for (int i = 1; i < 1 + MODULE_SLOTS && i < menu.slots.size(); i++) {
            if (menu.slots.get(i).hasItem()) {
                installed++;
            }
        }
        // Compact upgrade summary cleanly between the 6th module slot (x=157) and battery slot (x=218).
        String l1 = installed + " / " + MODULE_SLOTS;
        String l2 = formatSpaces(menu.getSyncedTier().getVoltage()) + " EU/t";
        drawCenteredScaled(g, l1, 185, SCMenuLayout.UPG_Y + 1, 48, 0.85F, 0xFF172E3C);
        drawCenteredScaled(g, l2, 185, SCMenuLayout.UPG_Y + 10, 48, 0.72F, 0xFF304B5B);
    }

    @Override
    public void render(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        super.render(g, mouseX, mouseY, partialTick);

        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

        List<Component> powerTooltip = powerWidget.tooltip(mx, my);
        if (!powerTooltip.isEmpty()) {
            g.renderComponentTooltip(font, powerTooltip, mouseX, mouseY);
            return;
        }

        if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                mx, my
        ) || GuiBigSC.isOver(EU_CAP_X, CAP_Y, CAP_W, CAP_H, mx, my)) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal("Буфер EU: " + formatSpaces(menu.getSyncedEu())
                                    + " / " + formatSpaces(menu.getSyncedMaxEu()) + " EU").withStyle(ChatFormatting.AQUA),
                            Component.literal("Поток: " + formatSpaces(menu.getSyncedConvEuPerTick()) + " EU/t")
                                    .withStyle(ChatFormatting.GREEN)
                    ),
                    mouseX, mouseY
            );
            return;
        }

        if (GuiBigSC.isOver(FE_CAP_X, CAP_Y, CAP_W, CAP_H, mx, my)) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal("Буфер FE: " + formatSpaces(menu.getSyncedFe())
                                    + " / " + formatSpaces(menu.getSyncedMaxFe()) + " FE").withStyle(ChatFormatting.GOLD),
                            Component.literal("Поток: " + formatSpaces(menu.getSyncedConvFePerTick()) + " FE/t")
                                    .withStyle(ChatFormatting.YELLOW)
                    ),
                    mouseX, mouseY
            );
            return;
        }

        if (GuiBigSC.isOver(CONV_X, CONV_Y, CONV_W, CONV_H, mx, my)) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal("Направление: " + directionLabel(menu.getSyncedConversionDir()))
                                    .withStyle(ChatFormatting.AQUA),
                            Component.literal("Потери преобразования: " + menu.getSyncedLossPct() + "%")
                                    .withStyle(ChatFormatting.GOLD),
                            Component.literal("ЛКМ — переключить направление").withStyle(ChatFormatting.GRAY)
                    ),
                    mouseX, mouseY
            );
            return;
        }

        int side = sideAt(mx, my);
        if (side >= 0) {
            Direction face = FACES[side];
            int mode = menu.getSyncedSideMode(face);
            int buf = menu.getSyncedSideBuffer(face);
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal("Сторона: " + FACE_FULL[side]).withStyle(ChatFormatting.WHITE),
                            Component.literal("Режим: " + modeLabel(mode)).withStyle(
                                    mode == 1 ? ChatFormatting.GREEN : (mode == 2 ? ChatFormatting.GOLD : ChatFormatting.GRAY)
                            ),
                            Component.literal("Буфер: " + bufferLabel(buf)).withStyle(
                                    buf == 1 ? ChatFormatting.AQUA : (buf == 2 ? ChatFormatting.GOLD : ChatFormatting.GRAY)
                            ),
                            Component.literal("ЛКМ — режим (Выкл / Вход / Выход)").withStyle(ChatFormatting.DARK_GRAY),
                            Component.literal("ПКМ — тип (Авто / EU / FE)").withStyle(ChatFormatting.DARK_GRAY)
                    ),
                    mouseX, mouseY
            );
            return;
        }

        if (GuiBigSC.isOver(SCOPE_X, SCOPE_Y, SCOPE_W, SCOPE_H, mx, my)) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal("Осциллограф EU / FE").withStyle(ChatFormatting.WHITE),
                            Component.literal("EU: " + formatSpaces(menu.getSyncedConvEuPerTick()) + " EU/t").withStyle(ChatFormatting.AQUA),
                            Component.literal("FE: " + formatSpaces(menu.getSyncedConvFePerTick()) + " FE/t").withStyle(ChatFormatting.GOLD)
                    ),
                    mouseX, mouseY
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
                mouseX, mouseY, button,
                leftPos, topPos,
                menu.containerId,
                menu.getBlockPos()
        )) {
            return true;
        }

        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

        if (button == 0 && GuiBigSC.isOver(CONV_X, CONV_Y, CONV_W, CONV_H, mx, my)) {
            sendButton(EnergyConverterMenu.BTN_CONV_DIR);
            return true;
        }

        if (button == 0 || button == 1) {
            int side = sideAt(mx, my);
            if (side >= 0) {
                int base = button == 0
                        ? EnergyConverterMenu.BTN_SIDE_MODE_BASE
                        : EnergyConverterMenu.BTN_SIDE_BUF_BASE;
                sendButton(base + FACES[side].get3DDataValue());
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void sendButton(int buttonId) {
        SCNetwork.sendButtonClick(
                menu.containerId,
                menu.getBlockPos(),
                buttonId,
                0
        );
    }

    private static int sideAt(double mx, double my) {
        for (int i = 0; i < FACES.length; i++) {
            if (GuiBigSC.isOver(SIDE_X + i * SIDE_STEP, SIDE_Y, SIDE_W, SIDE_H, mx, my)) {
                return i;
            }
        }
        return -1;
    }

    private static void drawBoltSegment(GuiGraphics g, int x0, int y0, int x1, int y1, int glowCol) {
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

    private void drawCenteredScaled(
            GuiGraphics g, String text, int centerX, int y, int maxWidth, float baseScale, int color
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

    private static String directionLabel(int dir) {
        return switch (dir) {
            case 0 -> "EU -> FE";
            case 1 -> "FE -> EU";
            case 2 -> "Баланс (EU <-> FE)";
            default -> "?";
        };
    }

    private static String modeLabel(int mode) {
        return switch (mode) {
            case 1 -> "Вход";
            case 2 -> "Выход";
            default -> "Выкл";
        };
    }

    private static String bufferLabel(int buffer) {
        return switch (buffer) {
            case 1 -> "EU";
            case 2 -> "FE";
            default -> "Авто";
        };
    }

    private static int brighten(int argb, int delta) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, ((argb >>> 16) & 0xFF) + delta);
        int gr = Math.min(255, ((argb >>> 8) & 0xFF) + delta);
        int b = Math.min(255, (argb & 0xFF) + delta);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    private static int lerpColor(int c1, int c2, float u) {
        float t = Math.clamp(u, 0.0F, 1.0F);
        int r = (int) (((c1 >>> 16) & 0xFF) * (1.0F - t) + ((c2 >>> 16) & 0xFF) * t);
        int gr = (int) (((c1 >>> 8) & 0xFF) * (1.0F - t) + ((c2 >>> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1.0F - t) + (c2 & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    private static float fraction(long value, long max) {
        if (max <= 0L || value <= 0L) {
            return 0.0F;
        }
        return value >= max ? 1.0F : (float) ((double) value / max);
    }

    private static String formatSpaces(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }
}
