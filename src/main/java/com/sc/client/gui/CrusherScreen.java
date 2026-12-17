package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.item.ItemUpgradeSC;
import com.sc.machine.UpgradeType;
import com.sc.menu.CrusherMenu;
import com.sc.menu.SCMenuLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 1 (3x3 slots) GUI for the LV Ore Crusher (Дробилка):
 * - Left holographic column: 3 input slots (top) -> animated segmented cyan arrow -> 3 output slots (bottom).
 * - Right holographic panel: riveted industrial jaw crusher cutaway with top hopper grate & ore chunks,
 *   twin brass-trimmed hydraulic side pistons, converging toothed steel jaws, falling ore chunk with sparks
 *   and chips, bottom steel tray filling with dust, wide 24-segment cyan progress bar, and crisp Russian telemetry.
 * - Right sidebar: approved Variant 1 brass-capped energy gauge + power/redstone switches.
 * - Bottom steel chassis: 4 upgrade slots + live Russian summary + standard 9x3 / 9x1 player inventory.
 */
public class CrusherScreen extends AbstractContainerScreen<CrusherMenu> {

    private static final int INPUT_SLOTS = 3;
    private static final int OUTPUT_SLOTS = 3;
    private static final int UPGRADE_START = INPUT_SLOTS + OUTPUT_SLOTS;
    private static final int UPGRADE_COUNT = 4;

    // Relative coordinates inside the 248x232 GUI window.
    private static final int DIVIDER_X = 76;
    private static final int ARROW_CX = 42;
    private static final int ARROW_Y = 51;

    private static final int RIGHT_X = 82;
    private static final int RIGHT_END = 203;
    private static final int RIGHT_W = RIGHT_END - RIGHT_X;
    private static final int CRUSHER_CX = 142;

    private static final int SCENE_Y = 25;
    private static final int SCENE_H = 54;
    private static final int BAR_Y = 82;
    private static final int BAR_H = 6;
    private static final int STATUS_Y = 92;
    private static final int METRICS_Y = 102;

    // Industrial steel, brass & ore palette matching Variant 1 mockup.
    private static final int STEEL_DARK = 0xFF1F262F;
    private static final int STEEL_SHADOW = 0xFF343D48;
    private static final int STEEL_MID = 0xFF56616E;
    private static final int STEEL_FACE = 0xFF6E7A88;
    private static final int STEEL_LIGHT = 0xFF9AA6B4;
    private static final int STEEL_HIGHLIGHT = 0xFFC4CED8;
    private static final int STEEL_TOOTH = 0xFFD6DEE8;

    private static final int CHAMBER_VOID = 0xFF0A1118;
    private static final int CHAMBER_WALL = 0xFF151E28;

    private static final int BRASS_DARK = 0xFF6B4718;
    private static final int BRASS_MID = 0xFFB87F2C;
    private static final int BRASS_BRIGHT = 0xFFE2AE4E;
    private static final int BRASS_GLINT = 0xFFFFDC82;

    private static final int DUST_SHADOW = 0xFF7A4424;
    private static final int DUST_MID = 0xFFB86A38;
    private static final int DUST_LIGHT = 0xFFDE9054;
    private static final int DUST_SPEC = 0xFFF2BE86;

    private final GuiPowerSC powerWidget;

    public CrusherScreen(
            CrusherMenu menu,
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

        final int screenX = x + SCMenuLayout.SCREEN_X;
        final int screenY = y + SCMenuLayout.SCREEN_Y;
        final int screenBottom = screenY + SCMenuLayout.SCREEN_H;

        final float progress = progressFraction();
        final boolean powerOn = menu.isSyncedPowerOn();
        final boolean hasWork = menu.getSyncedTotalTicks() > 0;
        final boolean running = powerOn && hasWork && menu.getSyncedEuPerTick() > 0L
                && menu.getSyncedEnergy() > 0L;
        final boolean hasInput = hasAnyInputItem();
        final boolean hasOutput = hasAnyOutputItem();

        final float animTime = (Util.getMillis() % 1_000_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, UPGRADE_COUNT);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedInputTier());

        GuiHoloSC.screen(
                g,
                screenX,
                screenY,
                SCMenuLayout.SCREEN_W,
                SCMenuLayout.SCREEN_H
        );
        GuiHoloSC.glint(
                g,
                screenX + 2,
                screenY + 2,
                SCMenuLayout.SCREEN_W - 4,
                SCMenuLayout.SCREEN_H - 4
        );

        // Left column: 3 input slots (0..2) and 3 output slots (3..5).
        for (int i = 0; i < UPGRADE_START; i++) {
            Slot slot = menu.getSlot(i);
            GuiHoloSC.slot(g, x + slot.x, y + slot.y, slot.hasItem());
        }

        // Animated vertical segmented arrow between input and output rows.
        drawProcessingArrow(g, x + ARROW_CX, y + ARROW_Y, progress, running, powerOn, animTime);

        // Glowing cyan vertical divider between slot column and jaw crusher scene.
        drawVerticalDivider(g, x + DIVIDER_X, screenY + 5, screenBottom - 5);

        // Right upper area: riveted industrial jaw crusher cutaway with live animation.
        drawJawCrusherScene(
                g,
                x + CRUSHER_CX,
                y + SCENE_Y,
                animTime,
                running,
                powerOn,
                hasInput,
                hasOutput,
                progress
        );

        // Wide 24-segment progress bar.
        drawSegmentedProgressBar(
                g,
                x + RIGHT_X,
                y + BAR_Y,
                RIGHT_W,
                BAR_H,
                progress,
                running
        );

        // Russian telemetry rows (or overvoltage warning on line 2 when line exceeds machine tier).
        drawTelemetry(g, x, y, progress, running, powerOn, hasWork);

        // Approved Variant 1 right sidebar energy gauge + power/redstone buttons.
        GuiEnergyGaugeSC.draw(
                g,
                x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                energyFraction()
        );

        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    private void drawVerticalDivider(GuiGraphics g, int dx, int topY, int bottomY) {
        int h = bottomY - topY;
        if (h <= 6) return;
        g.fill(dx, topY, dx + 1, topY + 5, 0x263CAADC);
        g.fill(dx, topY + 5, dx + 1, bottomY - 5, 0x883CAADC);
        g.fill(dx, bottomY - 5, dx + 1, bottomY, 0x263CAADC);
        g.fill(dx - 1, topY + 12, dx, bottomY - 12, 0x166EE6FF);
        g.fill(dx + 1, topY + 12, dx + 2, bottomY - 12, 0x166EE6FF);
    }

    private void drawProcessingArrow(
            GuiGraphics g,
            int cx,
            int topY,
            float progress,
            boolean running,
            boolean powerOn,
            float animTime
    ) {
        final int segCount = 6;
        final int segW = 8;
        final int segH = 2;
        final int step = 4;

        // Subtle pulse traveling down the arrow when actively crushing.
        float pulsePos = running ? (animTime * 0.24F) % (segCount + 2.5F) : -10.0F;
        int litSegments = running
                ? Math.max(1, Math.min(segCount, (int) Math.ceil(progress * segCount)))
                : 0;

        for (int i = 0; i < segCount; i++) {
            int sy = topY + i * step;
            boolean filled = running && i < litSegments;
            boolean pulsed = running && Math.abs(pulsePos - i) < 0.85F;

            int col;
            if (!powerOn) {
                col = 0xFF1A2A36;
            } else if (pulsed) {
                col = 0xFFB8F8FF;
            } else if (filled) {
                col = GuiHoloSC.CYAN;
            } else if (running) {
                col = 0xFF286E8C;
            } else {
                col = 0xFF1D4960;
            }

            if (filled || pulsed) {
                g.fill(cx - segW / 2 - 1, sy - 1, cx + segW / 2 + 1, sy + segH + 1, 0x246EE6FF);
            }
            g.fill(cx - segW / 2, sy, cx + segW / 2, sy + segH, col);
        }

        // Triangular arrowhead below the shaft (4 rows: 14 -> 10 -> 6 -> 2 px wide).
        int headY = topY + segCount * step + 1;
        boolean headLit = running && (progress > 0.15F || pulsePos >= segCount - 0.5F);
        int headCol = !powerOn
                ? 0xFF1A2A36
                : (headLit ? GuiHoloSC.CYAN : (running ? GuiHoloSC.CYAN_MID : 0xFF21526B));
        int headHighlight = !powerOn ? 0xFF233746 : (headLit ? 0xFFB6F6FF : 0xFF3A7B9C);

        if (headLit) {
            g.fill(cx - 8, headY - 1, cx + 8, headY + 4, 0x1E6EE6FF);
            g.fill(cx - 4, headY + 4, cx + 4, headY + 8, 0x1E6EE6FF);
        }

        int[] halfWidths = {7, 6, 5, 4, 3, 2, 1};
        for (int r = 0; r < halfWidths.length; r++) {
            int hw = halfWidths[r];
            g.fill(cx - hw, headY + r, cx + hw, headY + r + 1, r == 0 ? headHighlight : headCol);
        }
    }

    private void drawJawCrusherScene(
            GuiGraphics g,
            int cx,
            int topY,
            float animTime,
            boolean running,
            boolean powerOn,
            boolean hasInput,
            boolean hasOutput,
            float progress
    ) {
        // Kinematics: jaws squeeze in and hydraulic pistons push inward rhythmically while running.
        float cycle = running ? (float) (0.5D + 0.5D * Math.sin(animTime * 0.52D)) : 0.0F;
        // 0 = fully closed (max squeeze), 3 = open.
        int jawGapOffset = running ? Math.round((1.0F - cycle) * 3.0F) : (powerOn ? 2 : 3);
        int pistonAdvance = 3 - jawGapOffset; // 0..3 px inward stroke

        // Subtle ambient glow behind the central chamber while running.
        if (running) {
            g.fill(cx - 28, topY + 12, cx + 28, topY + 44, 0x143CAADC);
        }

        // ---- 1. Top ore chunks resting on the hopper grate (when input slots are non-empty) ----
        if (hasInput || running) {
            int bob = running ? (int) Math.round(Math.sin(animTime * 0.45D) * 0.6D) : 0;
            drawMiniOreChunk(g, cx - 12, topY + 1 + bob, 9, 6, 0xFFD08244);
            drawMiniOreChunk(g, cx + 2, topY + (running ? -bob : 0), 10, 6, 0xFF9EC2D8);
        }

        // ---- 2. Hopper steel collar & slotted grate (topY + 4 .. topY + 13) ----
        int hopL = cx - 24;
        int hopR = cx + 24;
        int hopT = topY + 4;
        int hopB = topY + 13;

        g.fill(hopL, hopT, hopR, hopB, STEEL_DARK);
        g.fill(hopL + 1, hopT + 1, hopR - 1, hopB, STEEL_FACE);
        g.fill(hopL + 1, hopT + 1, hopR - 1, hopT + 2, STEEL_LIGHT);
        // Dark interior grate opening
        g.fill(hopL + 5, hopT + 2, hopR - 5, hopB - 1, CHAMBER_VOID);
        // Horizontal grate rails + vertical bars
        g.fill(hopL + 5, hopT + 4, hopR - 5, hopT + 5, STEEL_MID);
        g.fill(hopL + 5, hopT + 7, hopR - 5, hopT + 8, STEEL_SHADOW);
        for (int gx = hopL + 9; gx < hopR - 6; gx += 6) {
            g.fill(gx, hopT + 2, gx + 2, hopB - 1, STEEL_MID);
            g.fill(gx, hopT + 2, gx + 1, hopB - 1, STEEL_LIGHT);
        }
        // Hopper flange rivets
        drawRivet(g, hopL + 2, hopT + 3);
        drawRivet(g, hopR - 3, hopT + 3);

        // ---- 3. Side hydraulic piston wings (left: cx-53..cx-24, right: cx+24..cx+53) ----
        int wingT = topY + 14;
        int wingB = topY + 39;
        drawPistonHousing(g, cx - 53, wingT, 29, wingB - wingT, true, pistonAdvance, powerOn);
        drawPistonHousing(g, cx + 24, wingT, 29, wingB - wingT, false, pistonAdvance, powerOn);

        // ---- 4. Central riveted crushing chamber housing (cx-25..cx+25, topY+11..topY+44) ----
        int boxL = cx - 25;
        int boxR = cx + 25;
        int boxT = topY + 11;
        int boxB = topY + 44;

        // Outer beveled steel frame
        g.fill(boxL, boxT, boxR, boxB, STEEL_DARK);
        g.fill(boxL + 1, boxT + 1, boxR - 1, boxB - 1, STEEL_FACE);
        g.fill(boxL + 1, boxT + 1, boxR - 1, boxT + 2, STEEL_LIGHT);
        g.fill(boxL + 1, boxT + 1, boxL + 2, boxB - 1, STEEL_LIGHT);
        g.fill(boxL + 1, boxB - 2, boxR - 1, boxB - 1, STEEL_SHADOW);
        g.fill(boxR - 2, boxT + 1, boxR - 1, boxB - 1, STEEL_SHADOW);

        // Corner rivets on main chamber
        drawRivet(g, boxL + 2, boxT + 2);
        drawRivet(g, boxR - 3, boxT + 2);
        drawRivet(g, boxL + 2, boxB - 4);
        drawRivet(g, boxR - 3, boxB - 4);

        // Dark recessed crushing cavity
        int cavL = boxL + 4;
        int cavR = boxR - 4;
        int cavT = boxT + 3;
        int cavB = boxB - 3;
        g.fill(cavL, cavT, cavR, cavB, CHAMBER_VOID);
        g.fill(cavL, cavT, cavR, cavT + 2, CHAMBER_WALL);
        g.fill(cavL, cavT, cavL + 1, cavB, 0xFF1D2834);
        g.fill(cavR - 1, cavT, cavR, cavB, 0xFF1D2834);

        // Piston push rods connecting side cylinders into the backs of the jaws
        int rodY = topY + 25;
        int leftJawBackX = cx - 15 - jawGapOffset;
        int rightJawBackX = cx + 15 + jawGapOffset;
        drawPistonRod(g, cavL, leftJawBackX + 2, rodY);
        drawPistonRod(g, rightJawBackX - 2, cavR, rodY);

        // ---- 5. Twin angled toothed steel jaws inside the cavity ----
        // Slanted V-funnel narrowing toward the bottom exit
        int jawTopY = cavT + 2;
        int jawRows = 21;
        for (int row = 0; row < jawRows; row++) {
            int py = jawTopY + row;
            int slope = row / 4; // 0..5 px inward slope as we go down
            int jawThick = 5;

            // Left jaw
            int lx0 = cx - 18 - jawGapOffset + slope;
            int lx1 = lx0 + jawThick;
            g.fill(lx0, py, lx1, py + 1, row % 4 == 0 ? STEEL_LIGHT : STEEL_FACE);
            g.fill(lx0, py, lx0 + 1, py + 1, STEEL_SHADOW);
            g.fill(lx1 - 1, py, lx1, py + 1, STEEL_HIGHLIGHT);
            // Inner teeth on left jaw (pointing right)
            if (row >= 1 && row <= jawRows - 2) {
                int toothPhase = row % 4;
                if (toothPhase == 1 || toothPhase == 2) {
                    int tw = toothPhase == 1 ? 3 : 2;
                    g.fill(lx1, py, lx1 + tw, py + 1, STEEL_TOOTH);
                    g.fill(lx1 + tw - 1, py, lx1 + tw, py + 1, 0xFFFFFFFF);
                }
            }

            // Right jaw
            int rx1 = cx + 18 + jawGapOffset - slope;
            int rx0 = rx1 - jawThick;
            g.fill(rx0, py, rx1, py + 1, row % 4 == 0 ? STEEL_LIGHT : STEEL_FACE);
            g.fill(rx1 - 1, py, rx1, py + 1, STEEL_SHADOW);
            g.fill(rx0, py, rx0 + 1, py + 1, STEEL_HIGHLIGHT);
            // Inner teeth on right jaw (pointing left)
            if (row >= 1 && row <= jawRows - 2) {
                int toothPhase = row % 4;
                if (toothPhase == 1 || toothPhase == 2) {
                    int tw = toothPhase == 1 ? 3 : 2;
                    g.fill(rx0 - tw, py, rx0, py + 1, STEEL_TOOTH);
                    g.fill(rx0 - tw, py, rx0 - tw + 1, py + 1, 0xFFFFFFFF);
                }
            }
        }

        // ---- 6. Ore chunk being crushed, orange sparks & falling chips ----
        if (running) {
            int fall = (int) (animTime * 0.65F) % 10;
            int oreY = cavT + 4 + (fall < 7 ? fall : 6 - (fall - 7));
            int shakeX = (jawGapOffset <= 1) ? (((int) animTime & 1) == 0 ? -1 : 1) : 0;
            drawMiniOreChunk(g, cx - 5 + shakeX, oreY, 10, 8, 0xFFE07E38);

            // Bright orange/gold friction sparks when jaws squeeze tightly
            if (jawGapOffset <= 1) {
                g.fill(cx - 8, oreY - 2, cx - 6, oreY, 0xFFFFD864);
                g.fill(cx + 6, oreY - 1, cx + 8, oreY + 1, 0xFFFF9A2E);
                g.fill(cx - 7, oreY + 6, cx - 5, oreY + 8, 0xFFFF7820);
                g.fill(cx + 5, oreY + 5, cx + 7, oreY + 7, 0xFFFFEA8A);
                g.fill(cx - 2, oreY - 3, cx, oreY - 2, 0xFFFFB840);
                g.fill(cx + 2, oreY + 8, cx + 3, oreY + 9, 0xFFFFD864);
            } else {
                // Lighter trailing sparks during jaw opening
                g.fill(cx - 6, oreY + 1, cx - 5, oreY + 2, 0xCCFFB840);
                g.fill(cx + 5, oreY + 4, cx + 6, oreY + 5, 0xCCFF8828);
            }

            // Falling ore chips & dust motes dropping from the jaws into the lower tray
            for (int i = 0; i < 6; i++) {
                int drop = (int) ((animTime * 1.1F + i * 3.1F) % 14.0F);
                int chipX = cx - 5 + ((i * 7 + (int) (animTime * 0.2F)) % 11);
                int chipY = cavT + 16 + drop;
                if (chipY < topY + 48) {
                    int chipCol = (i % 2 == 0) ? DUST_LIGHT : 0xFFFFC866;
                    g.fill(chipX, chipY, chipX + 1, chipY + 2, chipCol);
                }
            }
        } else if (hasInput && powerOn) {
            // Static ore chunk waiting between open jaws
            drawMiniOreChunk(g, cx - 5, cavT + 6, 10, 8, 0xFFB07040);
        }

        // ---- 7. Bottom steel collection tray filling with crushed ore dust ----
        int trayT = topY + 43;
        int trayB = topY + 53;
        int trayTopHalf = 22;
        int trayBotHalf = 17;

        // Sloped trapezoidal steel tray walls
        for (int r = 0; r < trayB - trayT; r++) {
            int half = trayTopHalf - (r * (trayTopHalf - trayBotHalf)) / Math.max(1, trayB - trayT - 1);
            int py = trayT + r;
            g.fill(cx - half, py, cx + half, py + 1, STEEL_DARK);
            if (r > 0 && r < trayB - trayT - 1) {
                g.fill(cx - half + 1, py, cx + half - 1, py + 1, STEEL_FACE);
                g.fill(cx - half + 3, py, cx + half - 3, py + 1, CHAMBER_VOID);
            } else if (r == trayB - trayT - 1) {
                g.fill(cx - half + 1, py, cx + half - 1, py + 1, STEEL_SHADOW);
            } else {
                g.fill(cx - half + 1, py, cx + half - 1, py + 1, STEEL_LIGHT);
                g.fill(cx - half + 3, py, cx + half - 3, py + 1, CHAMBER_VOID);
            }
        }

        // Growing conical ore dust pile inside the tray
        float dustFactor = running
                ? Math.max(0.25F, progress)
                : (hasOutput ? 0.65F : (progress > 0.0F ? progress : 0.0F));
        if (dustFactor > 0.01F) {
            int maxPileH = 7;
            int pileH = Math.max(2, Math.round(dustFactor * maxPileH));
            int pileBaseY = trayB - 2;
            int maxBaseHalf = Math.min(14, 6 + Math.round(dustFactor * 8));

            for (int r = 0; r < pileH; r++) {
                int py = pileBaseY - r;
                int half = Math.max(2, maxBaseHalf - (r * (maxBaseHalf - 2)) / Math.max(1, pileH - 1));
                int col = r == pileH - 1 ? DUST_SPEC
                        : (r >= pileH - 2 ? DUST_LIGHT : (r == 0 ? DUST_SHADOW : DUST_MID));
                g.fill(cx - half, py, cx + half, py + 1, col);
                if (r > 0 && half > 3) {
                    g.fill(cx - half + 2, py, cx - half + 3, py + 1, DUST_SPEC);
                    g.fill(cx + half - 3, py, cx + half - 2, py + 1, DUST_SHADOW);
                }
            }
        }
    }

    private void drawPistonHousing(
            GuiGraphics g,
            int hx,
            int hy,
            int hw,
            int hh,
            boolean leftSide,
            int advance,
            boolean powerOn
    ) {
        // Outer riveted steel bracket
        g.fill(hx, hy, hx + hw, hy + hh, STEEL_DARK);
        g.fill(hx + 1, hy + 1, hx + hw - 1, hy + hh - 1, STEEL_FACE);
        g.fill(hx + 1, hy + 1, hx + hw - 1, hy + 2, STEEL_LIGHT);
        g.fill(hx + 1, hy + hh - 2, hx + hw - 1, hy + hh - 1, STEEL_SHADOW);
        if (leftSide) {
            g.fill(hx + 1, hy + 1, hx + 2, hy + hh - 1, STEEL_LIGHT);
        } else {
            g.fill(hx + hw - 2, hy + 1, hx + hw - 1, hy + hh - 1, STEEL_SHADOW);
        }

        // Rivets on corners
        drawRivet(g, hx + 2, hy + 2);
        drawRivet(g, hx + hw - 3, hy + 2);
        drawRivet(g, hx + 2, hy + hh - 4);
        drawRivet(g, hx + hw - 3, hy + hh - 4);

        // Recessed interior slot
        int inX = hx + 3;
        int inY = hy + 4;
        int inW = hw - 6;
        int inH = hh - 8;
        g.fill(inX, inY, inX + inW, inY + inH, CHAMBER_VOID);
        g.fill(inX, inY, inX + inW, inY + 1, 0xFF060B10);
        // Subtle vertical support ribs in the recess
        g.fill(inX + inW / 2, inY + 1, inX + inW / 2 + 1, inY + inH, 0xFF19232E);

        // Hydraulic cylinder barrel + brass collar + moving polished steel piston rod
        int midY = hy + hh / 2;
        if (leftSide) {
            int barrelX = inX + 1;
            int barrelW = 8;
            // Outer steel end-cap + cylinder
            g.fill(barrelX, midY - 6, barrelX + barrelW, midY + 6, STEEL_DARK);
            g.fill(barrelX + 1, midY - 5, barrelX + barrelW, midY + 5, STEEL_MID);
            g.fill(barrelX + 1, midY - 4, barrelX + barrelW, midY - 2, STEEL_LIGHT);

            // Brass hydraulic gland ring (shifts slightly with stroke)
            int brassX = barrelX + barrelW - 1 + (advance / 2);
            drawBrassCollar(g, brassX, midY - 5, 4, 10, powerOn);

            // Steel piston rod running rightward into the crushing chamber
            drawPistonRod(g, brassX + 4, hx + hw, midY - 2);
        } else {
            int barrelW = 8;
            int barrelX = inX + inW - 1 - barrelW;
            g.fill(barrelX, midY - 6, barrelX + barrelW, midY + 6, STEEL_DARK);
            g.fill(barrelX, midY - 5, barrelX + barrelW - 1, midY + 5, STEEL_MID);
            g.fill(barrelX, midY - 4, barrelX + barrelW - 1, midY - 2, STEEL_LIGHT);

            // Brass hydraulic gland ring
            int brassX = barrelX - 3 - (advance / 2);
            drawBrassCollar(g, brassX, midY - 5, 4, 10, powerOn);

            // Steel piston rod running leftward into the crushing chamber
            drawPistonRod(g, hx, brassX, midY - 2);
        }
    }

    private void drawBrassCollar(GuiGraphics g, int x, int y, int w, int h, boolean powerOn) {
        int dark = powerOn ? BRASS_DARK : 0xFF443622;
        int mid = powerOn ? BRASS_MID : 0xFF6B5636;
        int bright = powerOn ? BRASS_BRIGHT : 0xFF88704A;
        int glint = powerOn ? BRASS_GLINT : 0xFFA48C64;

        g.fill(x, y, x + w, y + h, dark);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, mid);
        g.fill(x + 1, y + 2, x + w - 1, y + 4, bright);
        g.fill(x + 1, y + 2, x + w - 1, y + 3, glint);
    }

    private void drawPistonRod(GuiGraphics g, int x0, int x1, int y) {
        if (x1 <= x0) return;
        g.fill(x0, y, x1, y + 4, STEEL_SHADOW);
        g.fill(x0, y, x1, y + 3, STEEL_LIGHT);
        g.fill(x0, y + 1, x1, y + 2, STEEL_HIGHLIGHT);
    }

    private void drawRivet(GuiGraphics g, int rx, int ry) {
        g.fill(rx, ry, rx + 2, ry + 2, STEEL_SHADOW);
        g.fill(rx, ry, rx + 1, ry + 1, STEEL_HIGHLIGHT);
    }

    private void drawMiniOreChunk(GuiGraphics g, int x, int y, int w, int h, int veinCol) {
        // Rough stone outline
        g.fill(x + 1, y, x + w - 1, y + h, 0xFF3E454E);
        g.fill(x, y + 1, x + w, y + h - 1, 0xFF565E68);
        g.fill(x + 1, y + 1, x + w - 2, y + h - 2, 0xFF747D88);
        g.fill(x + 2, y + 1, x + w - 3, y + 2, 0xFF96A0AC);
        // Mineral ore flecks
        g.fill(x + 2, y + 2, x + 4, y + 4, veinCol);
        g.fill(x + w - 4, y + h - 4, x + w - 2, y + h - 2, veinCol);
        g.fill(x + 2, y + 2, x + 3, y + 3, 0xFFFFD8A0);
    }

    private void drawSegmentedProgressBar(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float frac,
            boolean running
    ) {
        // Dark cyan recessed border
        g.fill(x, y, x + w, y + h, 0xFF1F5472);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF07131D);

        final int segments = 24;
        final int innerX = x + 2;
        final int innerW = w - 4;
        final int innerH = h - 2;
        final int litCount = Math.round(Math.clamp(frac, 0.0F, 1.0F) * segments);

        for (int i = 0; i < segments; i++) {
            int sx0 = innerX + (i * innerW) / segments;
            int sx1 = innerX + ((i + 1) * innerW) / segments - 1;
            if (sx1 <= sx0) sx1 = sx0 + 1;

            if (i < litCount) {
                int mainCol = running ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_MID;
                int topCol = running ? 0xFFB8F6FF : GuiHoloSC.CYAN;
                g.fill(sx0, y + 1, sx1, y + 1 + innerH, mainCol);
                g.fill(sx0, y + 1, sx1, y + 2, topCol);
            } else {
                g.fill(sx0, y + 1, sx1, y + 1 + innerH, 0xFF0E2331);
            }
        }

        // Subtle cyan glow across active portion of the bar
        if (running && litCount > 0) {
            int litEnd = innerX + (litCount * innerW) / segments;
            g.fill(innerX, y - 1, litEnd, y, 0x226EE6FF);
            g.fill(innerX, y + h, litEnd, y + h + 1, 0x226EE6FF);
        }
    }

    private void drawTelemetry(
            GuiGraphics g,
            int x,
            int y,
            float progress,
            boolean running,
            boolean powerOn,
            boolean hasWork
    ) {
        final int rx = x + RIGHT_X;
        final int rEnd = x + RIGHT_END;

        final String status;
        final int statusCol;
        if (!powerOn) {
            status = MachineScreenSupportSC.tr("sc.gui.status.off", "Выключено");
            statusCol = GuiHoloSC.BAD;
        } else if (running) {
            status = MachineScreenSupportSC.tr("sc.gui.status.crushing", "Дробление");
            statusCol = GuiHoloSC.OK;
        } else if (hasWork && menu.getSyncedEnergy() <= 0L) {
            status = MachineScreenSupportSC.tr("sc.gui.status.no_energy", "Нет энергии");
            statusCol = GuiHoloSC.WARN;
        } else {
            status = MachineScreenSupportSC.tr("sc.gui.status.idle", "Ожидание");
            statusCol = GuiHoloSC.IDLE;
        }

        final String pct = Math.round(progress * 100.0F) + "%";
        TextFitSC.drawPair(
                g,
                font,
                status,
                pct,
                rx,
                rEnd,
                y + STATUS_Y,
                statusCol,
                running ? GuiHoloSC.CYAN : GuiHoloSC.LABEL
        );

        // If connected line voltage exceeds allowed input tier, draw the pulsing warning on line 2.
        if (isOvervoltage()) {
            powerWidget.drawOvervoltageWarning(g, font, rx, y + METRICS_Y, RIGHT_W);
            return;
        }

        // Line 2: "16 EU/t | 3.2с | Вход LV" (or "0 EU/t | Вход LV" when idle).
        long euPerTick = running ? menu.getSyncedEuPerTick() : 0L;
        String tierName = menu.getSyncedInputTier().name();
        String metrics;
        if (hasWork && menu.getSyncedTotalTicks() > 0) {
            double totalSec = menu.getSyncedTotalTicks() / 20.0D;
            metrics = String.format(
                    Locale.ROOT,
                    "%d EU/t | %.1fс | Вход %s",
                    euPerTick,
                    totalSec,
                    tierName
            );
        } else {
            metrics = euPerTick + " EU/t | Вход " + tierName;
        }

        TextFitSC.draw(
                g,
                font,
                metrics,
                rx,
                y + METRICS_Y,
                RIGHT_W,
                running ? GuiHoloSC.VALUE : GuiHoloSC.LABEL
        );
    }

    private boolean isOvervoltage() {
        Tier line = menu.getSyncedLineTier();
        return !menu.isSyncedAcceptsAnyVoltage()
                && line != null
                && line.ordinal() > menu.getSyncedInputTier().ordinal();
    }

    private boolean hasAnyInputItem() {
        for (int i = 0; i < INPUT_SLOTS; i++) {
            if (menu.getSlot(i).hasItem()) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyOutputItem() {
        for (int i = INPUT_SLOTS; i < UPGRADE_START; i++) {
            if (menu.getSlot(i).hasItem()) {
                return true;
            }
        }
        return false;
    }

    private float progressFraction() {
        return MachineScreenSupportSC.fraction(
                menu.getSyncedProgress(),
                menu.getSyncedTotalTicks()
        );
    }

    private float energyFraction() {
        return MachineScreenSupportSC.fraction(
                menu.getSyncedEnergy(),
                menu.getSyncedMaxEnergy()
        );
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
                Component.translatableWithFallback("sc.gui.upgrades", "Улучшения"),
                playerInventoryTitle
        );

        MachineScreenSupportSC.drawUpgradeSummary(
                g,
                font,
                menu,
                UPGRADE_START,
                UPGRADE_COUNT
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

        if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                relMouseX,
                relMouseY
        )) {
            List<Component> tip = new ArrayList<>();
            tip.add(Component.translatableWithFallback("gui.siliconage.energy", "Энергия")
                    .withStyle(ChatFormatting.AQUA));
            tip.add(Component.literal(
                    menu.getSyncedEnergy() + " / " + menu.getSyncedMaxEnergy() + " EU"
            ).withStyle(ChatFormatting.WHITE));
            tip.add(Component.literal(
                    "Заряд: " + Math.round(energyFraction() * 100.0F) + "%"
            ).withStyle(ChatFormatting.GRAY));
            tip.add(Component.literal(
                    "Вход: " + menu.getSyncedInputTier().name()
                            + " (до " + menu.getSyncedInputTier().getVoltage() + " EU/t)"
            ).withStyle(ChatFormatting.DARK_AQUA));
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return;
        }

        // Hover tooltip over the jaw crusher scene & progress bar.
        if (GuiBigSC.isOver(RIGHT_X, SCENE_Y, RIGHT_W, (BAR_Y + BAR_H) - SCENE_Y, relMouseX, relMouseY)) {
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal("Щековая дробилка").withStyle(ChatFormatting.AQUA));
            int pct = Math.round(progressFraction() * 100.0F);
            if (menu.getSyncedTotalTicks() > 0) {
                int remTicks = Math.max(0, menu.getSyncedTotalTicks() - menu.getSyncedProgress());
                double remSec = remTicks / 20.0D;
                tip.add(Component.literal(
                        String.format(Locale.ROOT, "Прогресс: %d%% (осталось %.1f с)", pct, remSec)
                ).withStyle(ChatFormatting.WHITE));
                tip.add(Component.literal(
                        "Расход: " + menu.getSyncedEuPerTick() + " EU/t"
                ).withStyle(ChatFormatting.YELLOW));
            } else {
                tip.add(Component.literal("Положите руду или сырьё в слоты 1-3")
                        .withStyle(ChatFormatting.GRAY));
            }
            tip.add(Component.literal("Допустимое напряжение: " + menu.getSyncedInputTier().name())
                    .withStyle(ChatFormatting.DARK_AQUA));
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return;
        }

        // Empty slot hints for inputs (0..2) and outputs (3..5).
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index < UPGRADE_START) {
            if (hoveredSlot.index < INPUT_SLOTS) {
                g.renderComponentTooltip(
                        font,
                        List.of(
                                Component.literal("Вход сырья (" + (hoveredSlot.index + 1) + "/3)")
                                        .withStyle(ChatFormatting.AQUA),
                                Component.literal("Руды, слитки, уголь, гравий")
                                        .withStyle(ChatFormatting.GRAY)
                        ),
                        mouseX,
                        mouseY
                );
                return;
            } else {
                int outIdx = hoveredSlot.index - INPUT_SLOTS + 1;
                g.renderComponentTooltip(
                        font,
                        List.of(
                                Component.literal("Выход дробления (" + outIdx + "/3)")
                                        .withStyle(ChatFormatting.AQUA),
                                Component.literal("Основная и побочная пыль")
                                        .withStyle(ChatFormatting.GRAY)
                        ),
                        mouseX,
                        mouseY
                );
                return;
            }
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

        return super.mouseClicked(mouseX, mouseY, button);
    }
}

/**
 * Shared client-side helpers for machine screens.
 * Package-private to keep the replacement limited to two files.
 */
final class MachineScreenSupportSC {

    private MachineScreenSupportSC() {
    }

    static String tr(String key, String fallback) {
        return Component.translatableWithFallback(
                key,
                fallback
        ).getString();
    }

    static float fraction(long value, long maximum) {
        if (maximum <= 0L || value <= 0L) {
            return 0.0F;
        }

        if (value >= maximum) {
            return 1.0F;
        }

        return (float) ((double) value / maximum);
    }

    static void drawUpgradeSummary(
            GuiGraphics g,
            Font font,
            AbstractContainerMenu menu,
            int firstSlot,
            int slotCount
    ) {
        int speed = 0;
        int eu = 0;
        int ejector = 0;
        int puller = 0;
        int transformer = 0;

        int end = Math.min(
                firstSlot + slotCount,
                menu.slots.size()
        );

        for (int i = firstSlot; i < end; i++) {
            ItemStack stack = menu.slots.get(i).getItem();

            if (stack.isEmpty()) {
                continue;
            }

            UpgradeType type = ItemUpgradeSC.typeOf(stack);

            if (type == null) {
                continue;
            }

            int count = stack.getCount();

            String name = type.name()
                    .toUpperCase(Locale.ROOT);

            switch (name) {
                case "SPEED",
                     "SPEED_UPGRADE",
                     "OVERCLOCKER",
                     "OVERCLOCK",
                     "OVERCLOCKER_UPGRADE" -> speed += count;

                case "EU",
                     "ENERGY",
                     "ENERGY_STORAGE",
                     "ENERGY_STORAGE_UPGRADE",
                     "STORAGE",
                     "EU_STORAGE",
                     "ENERGY_CAPACITY",
                     "EFFICIENCY" -> eu += count;

                case "EJECTOR",
                     "EJECTOR_UPGRADE",
                     "ITEM_EJECTOR",
                     "AUTO_EJECTOR" -> ejector += count;

                case "PULLER",
                     "PULLER_UPGRADE",
                     "ITEM_PULLER",
                     "AUTO_PULLER" -> puller += count;

                case "TRANSFORMER",
                     "TRANSFORMER_UPGRADE",
                     "VOLTAGE",
                     "TIER" -> transformer += count;

                default -> {
                    // Ignore unrelated upgrade types.
                }
            }
        }

        String line1 =
                tr("sc.gui.upgrade.speed.short", "Скор.")
                        + " " + speed
                        + "  EU " + eu;

        String line2 =
                tr("sc.gui.upgrade.ejector.short", "Вых.")
                        + " " + ejector
                        + "  "
                        + tr("sc.gui.upgrade.puller.short", "Вх.")
                        + " " + puller
                        + "  TR " + transformer;

        // GuiBigSC owns UPG_TEXT_X, UPG_TEXT_W and vertical alignment.
        GuiBigSC.drawUpgradeSummary(
                g,
                font,
                line1,
                line2
        );
    }
}
