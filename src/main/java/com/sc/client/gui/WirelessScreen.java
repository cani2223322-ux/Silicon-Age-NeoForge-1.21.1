package com.sc.client.gui;

import com.sc.blockentity.BlockEntityWirelessSC;
import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.menu.SCMenuLayout;
import com.sc.menu.WirelessMenu;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 2 UI for all Wireless Energy Transmitters/Receivers (LV-SV)
 * and the Quantum Translator (XV):
 * - Top full-width panorama:
 *   * TX / RX: starry twilight horizon with riveted steel transmitter dish mast on the left,
 *     distant receiver dish tower on the right, animated glowing cyan radio wave arcs & beam
 *     when actively transmitting, and status header ("Связь активна · 42 м · Потери 3%").
 *   * Quantum Translator: two dimensions side by side with spinning purple-cyan quantum portal
 *     rings and entangled particle streams crossing the dimensional divide.
 * - Bottom-left card: range bar & Russian control buttons ("Луч: ВКЛ/ВЫКЛ", "Отвязать";
 *   or for Quantum: Entangled Crystal slot + chunk-loading indicator + "Отдача/Приём" & "Пауза").
 * - Bottom-right card: vertically centered live green EU/t oscilloscope.
 * - Bottom bar right: battery charger pocket below the approved Variant 1 energy gauge.
 */
public final class WirelessScreen
        extends AbstractContainerScreen<WirelessMenu> {

    private static final int UPGRADE_SLOTS = 2;

    // Top wide radio/quantum bridge panorama (193x49).
    private static final int BRIDGE_X = 12;
    private static final int BRIDGE_Y = 25;
    private static final int BRIDGE_W = 193;
    private static final int BRIDGE_H = 49;

    // Bottom split panels (y = 77..112, h = 35).
    private static final int LEFT_X = 12;
    private static final int LEFT_Y = 77;
    private static final int LEFT_W = 91;
    private static final int LEFT_H = 35;

    private static final int SCOPE_X = 106;
    private static final int SCOPE_Y = 77;
    private static final int SCOPE_W = 99;
    private static final int SCOPE_H = 35;

    // Interactive button rectangles (relative to GUI leftPos/topPos).
    // TX mode: 2 side-by-side buttons at bottom of left panel.
    private static final int TX_BTN_Y = 97;
    private static final int TX_BTN_H = 13;
    private static final int TX_BEAM_X = 14;
    private static final int TX_BEAM_W = 43;
    private static final int TX_UNLINK_X = 59;
    private static final int TX_UNLINK_W = 42;

    // RX mode: single full-width Unlink button at bottom of left panel.
    private static final int RX_UNLINK_X = 14;
    private static final int RX_UNLINK_W = 87;

    // Quantum mode: 2 stacked compact buttons right of the Entangled Crystal slot.
    private static final int Q_BTN_X = 37;
    private static final int Q_BTN_W = 63;
    private static final int Q_BTN_H = 10;
    private static final int Q_ROLE_Y = 88;
    private static final int Q_PAUSE_Y = 100;

    private static final int FRAME_CYAN = 0xFF28586E;
    private static final int PANEL_BG = 0xFF07131C;
    private static final int SCOPE_GREEN = 0xFF5AE66E;
    private static final int SCOPE_GLOW = 0x4C5AE66E;
    private static final int SCOPE_GRID = 0xFF0E2532;
    private static final int SCOPE_ZERO = 0xFF1A3F50;
    private static final int SCOPE_IDLE = 0xFF2A4554;

    private final GuiPowerSC powerWidget;

    public WirelessScreen(
            WirelessMenu menu,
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

        final long energy = menu.getSyncedEnergy();
        final long capacity = menu.getSyncedMaxEnergy();
        final long flow = menu.getSyncedFlowPerTick();
        final int kind = menu.getSyncedKindOrdinal(); // 0=TX, 1=RX, 2=QUANTUM
        final Tier tier = menu.getSyncedTier();
        final Tier linkTier = menu.getSyncedLinkTier();
        final boolean powerOn = menu.isSyncedPowerOn();
        final boolean linked = menu.hasSyncedPartner();
        final boolean paused = menu.isSyncedPaused();
        final int status = menu.getSyncedStatus();
        final int distance = menu.getSyncedDistance();
        final int lossPct = menu.getSyncedLossPct();

        final boolean transmitting = powerOn && !paused && linked
                && status == BlockEntityWirelessSC.ST_OK;
        final boolean linkAlive = powerOn && !paused && linked
                && (status == BlockEntityWirelessSC.ST_OK
                || status == BlockEntityWirelessSC.ST_IDLE
                || status == BlockEntityWirelessSC.ST_FULL);

        final float energyFrac = fraction(energy, capacity);
        final float animTime = (Util.getMillis() % 3_600_000L) / 50.0F;
        final double relMouseX = mouseX - x;
        final double relMouseY = mouseY - y;

        // 1. Classic 1.7.10 steel window + title bar + holographic display.
        GuiBigSC.window(g, x, y, true, UPGRADE_SLOTS);
        GuiBigSC.titleBar(g, font, x, y, title, tier);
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

        // 2. Top wide bridge panorama (Radio bridge for TX/RX, Dual-dimension portal bridge for Quantum).
        drawTopPanorama(
                g,
                x + BRIDGE_X,
                y + BRIDGE_Y,
                BRIDGE_W,
                BRIDGE_H,
                animTime,
                kind,
                powerOn,
                linked,
                paused,
                status,
                transmitting,
                linkAlive,
                distance,
                lossPct,
                menu.isSyncedBeam(),
                menu.isSyncedGiving(),
                menu.isSyncedChunkForced()
        );

        // 3. Bottom-left control & range card (or Crystal + Quantum controls).
        if (kind == 2) {
            drawQuantumControlsCard(
                    g,
                    x + LEFT_X,
                    y + LEFT_Y,
                    LEFT_W,
                    LEFT_H,
                    x,
                    y,
                    relMouseX,
                    relMouseY
            );
        } else {
            drawRadioControlsCard(
                    g,
                    x + LEFT_X,
                    y + LEFT_Y,
                    LEFT_W,
                    LEFT_H,
                    x,
                    y,
                    kind,
                    linked,
                    distance,
                    BlockEntityWirelessSC.range(linkTier),
                    relMouseX,
                    relMouseY
            );
        }

        // 4. Bottom-right vertically centered live oscilloscope.
        long maxRate = kind == 2 ? BlockEntityWirelessSC.QUANTUM_RATE : (long) linkTier.getVoltage();
        drawOscilloscope(
                g,
                x + SCOPE_X,
                y + SCOPE_Y,
                SCOPE_W,
                SCOPE_H,
                animTime,
                powerOn,
                paused,
                transmitting || flow > 0L,
                flow,
                maxRate,
                kind == 2
        );

        // 5. Battery charger slot in bottom bar under the energy gauge (1.7.10 layout).
        ItemStack battery = menu.getSlot(1).getItem();
        long batCharge = 0L;
        long batCap = 0L;
        if (!battery.isEmpty()) {
            IEnergyItemSC euItem = battery.getCapability(SCCapabilities.EU_ITEM);
            if (euItem != null) {
                batCharge = euItem.getEnergy(battery);
                batCap = euItem.getMaxEnergy(battery);
            }
        }
        boolean chargingBat = powerOn && energy > 0L && !battery.isEmpty() && batCap > 0L && batCharge < batCap;
        GuiBatterySlotSC.draw(g, x, y, battery, batCharge, batCap, true, chargingBat);

        // 6. Far right sidebar: approved Variant 1 energy gauge + power/redstone buttons.
        GuiEnergyGaugeSC.draw(
                g,
                x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                energyFrac
        );
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    private void drawTopPanorama(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            int kind,
            boolean powerOn,
            boolean linked,
            boolean paused,
            int status,
            boolean transmitting,
            boolean linkAlive,
            int distance,
            int lossPct,
            boolean beamOn,
            boolean giving,
            boolean chunkForced
    ) {
        // Outer cyan frame & header bar.
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        // Status banner across top of panorama (y+1 .. y+11).
        g.fill(x + 1, y + 1, x + w - 1, y + 11, 0xFF0A1D2A);
        g.fill(x + 1, y + 11, x + w - 1, y + 12, 0xFF1A3E52);

        String headerText = buildHeaderText(kind, powerOn, linked, paused, status, distance, lossPct, chunkForced);
        int headerCol = statusColor(powerOn, linked, paused, status);
        drawCenteredScaled(g, headerText, x + w / 2, y + 3, w - 8, 0.78F, headerCol);

        // Animated scene viewport (y+12 .. y+h-1 -> 191x36 px).
        int sx = x + 1;
        int sy = y + 12;
        int sw = w - 2;
        int sh = h - 13;

        g.enableScissor(sx, sy, sx + sw, sy + sh);
        try {
            if (kind == 2) {
                drawQuantumPanoramaScene(g, sx, sy, sw, sh, t, linkAlive, transmitting, giving);
            } else {
                drawRadioBridgeScene(g, sx, sy, sw, sh, t, kind == 1, linked, linkAlive, transmitting, beamOn);
            }
        } finally {
            g.disableScissor();
        }
    }

    /**
     * Draws the starry twilight horizon with steel transmitter dish mast (left), distant receiver
     * dish tower (right), glowing cyan wave arcs, and shimmering energy beam across the sky.
     */
    private static void drawRadioBridgeScene(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean isReceiver,
            boolean linked,
            boolean linkAlive,
            boolean transmitting,
            boolean beamOn
    ) {
        // Starry twilight gradient sky.
        g.fillGradient(x, y, x + w, y + h - 5, 0xFF0A1529, 0xFF202F54);
        int[][] stars = {
                {11, 5}, {28, 12}, {52, 6}, {77, 14}, {98, 4},
                {122, 10}, {145, 5}, {168, 12}, {182, 6}, {64, 20}, {133, 18}
        };
        for (int i = 0; i < stars.length; i++) {
            int col = (((int) (t * 0.2F) + i * 3) % 9 == 0) ? 0x66FFFFFF : 0xCCFFFFFF;
            g.fill(x + stars[i][0], y + stars[i][1], x + stars[i][0] + 1, y + stars[i][1] + 1, col);
        }

        // Grass ground strip along bottom.
        int groundY = y + h - 5;
        g.fill(x, groundY, x + w, y + h, 0xFF294A2A);
        g.fill(x, groundY, x + w, groundY + 1, 0xFF569E47);
        for (int gx = x + 6; gx < x + w - 4; gx += 17) {
            g.fill(gx, groundY - 1, gx + 1, groundY, 0xFF4B8E3E);
            g.fill(gx + 2, groundY - 1, gx + 3, groundY, 0xFF3E7834);
        }

        // Left tower (Transmitter dish mast aiming right) & Right tower (Receiver dish tower aiming left).
        int txTipX = x + 31;
        int txTipY = y + 12;
        int rxTipX = x + w - 28;
        int rxTipY = y + 14;

        drawDishTower(g, x + 15, groundY, true, linkAlive, !isReceiver);
        drawDishTower(g, x + w - 25, groundY, false, linkAlive && linked, isReceiver);

        if (linkAlive) {
            // Animated curved cyan radio wave arcs travelling left -> right from transmitter to receiver!
            int waveCount = transmitting ? 5 : 2;
            float speed = transmitting ? 0.036F : 0.015F;
            for (int k = 0; k < waveCount; k++) {
                float u = ((t * speed) + k / (float) waveCount) % 1.0F;
                int wx = txTipX + 4 + (int) (u * (rxTipX - txTipX - 10));
                int alpha = (int) (230.0F * (1.0F - Math.abs(u - 0.5F) * 1.55F));
                alpha = Math.clamp(alpha, 30, 235);
                int col = (alpha << 24) | 0x56E4FF;
                int halfH = 6 + (int) (Math.sin(u * Math.PI) * 5.0D);
                for (int dy = -halfH; dy <= halfH; dy++) {
                    double norm = dy / (double) Math.max(1, halfH);
                    int bend = (int) Math.round(3.0D * (1.0D - norm * norm));
                    g.fill(wx + bend, txTipY + dy, wx + bend + 1, txTipY + dy + 1, col);
                }
            }

            // Shimmering horizontal cyan energy beam connecting both dish tips when transmitting & beam ON!
            if (transmitting && (beamOn || isReceiver)) {
                int len = Math.max(1, rxTipX - txTipX);
                for (int px = 0; px <= len; px++) {
                    float u = px / (float) len;
                    double baseLine = txTipY + (rxTipY - txTipY) * u;
                    double jitter = Math.sin(px * 0.16D - t * 0.65D) * 1.3D * Math.sin(u * Math.PI);
                    int by = (int) Math.round(baseLine + jitter);
                    g.fill(txTipX + px, by - 1, txTipX + px + 1, by + 2, 0x4442D8FF);
                    g.fill(txTipX + px, by, txTipX + px + 1, by + 1, 0xEEB8F8FF);
                }
            }
        } else if (!linked) {
            // Subtle dashed offline indicator in center.
            for (int px = txTipX + 16; px < rxTipX - 16; px += 8) {
                g.fill(px, y + 15, px + 4, y + 16, 0x554A6A80);
            }
        } else {
            // Link broken / out of range: red X mark between towers.
            int mx = (txTipX + rxTipX) / 2;
            int my = y + 15;
            for (int d = -4; d <= 4; d++) {
                g.fill(mx + d, my + d, mx + d + 2, my + d + 1, 0xFFFF5A5A);
                g.fill(mx + d, my - d, mx + d + 2, my - d + 1, 0xFFFF5A5A);
            }
        }
    }

    private static void drawDishTower(
            GuiGraphics g,
            int baseX,
            int groundY,
            boolean faceRight,
            boolean lit,
            boolean highlightSelf
    ) {
        // Steel truss tower base (11px wide at bottom, 14px tall).
        g.fill(baseX, groundY - 2, baseX + 11, groundY, 0xFF39424C);
        g.fill(baseX + 2, groundY - 14, baseX + 4, groundY - 2, 0xFF6B7887);
        g.fill(baseX + 7, groundY - 14, baseX + 9, groundY - 2, 0xFF535E6B);
        // Cross braces.
        for (int dy = 4; dy <= 12; dy += 4) {
            g.fill(baseX + 3, groundY - dy, baseX + 8, groundY - dy + 1, 0xFF8C9AA8);
        }

        // Dish mounting pedestal & parabolic dish.
        int dishCx = baseX + (faceRight ? 8 : 2);
        int dishCy = groundY - 19;
        for (int k = -6; k <= 6; k++) {
            double norm = k / 6.0D;
            int curve = (int) Math.round(4.0D * (1.0D - norm * norm));
            int dx = faceRight ? (dishCx - curve) : (dishCx + curve);
            // Copper backplate + bright silver reflector face.
            g.fill(dx - (faceRight ? 2 : 0), dishCy + k, dx + (faceRight ? 0 : 2), dishCy + k + 1, 0xFFB86C34);
            g.fill(dx, dishCy + k, dx + 2, dishCy + k + 1, 0xFFC5D4E2);
        }

        // Emitter rod & glowing tip.
        int tipX = faceRight ? (dishCx + 6) : (dishCx - 6);
        g.fill(Math.min(dishCx, tipX), dishCy, Math.max(dishCx, tipX) + 1, dishCy + 1, 0xFF8C9AA8);
        int tipCol = lit ? (faceRight ? 0xFF7CEEFF : 0xFF5AE66E) : 0xFF47525E;
        g.fill(tipX - 1, dishCy - 1, tipX + 2, dishCy + 2, (tipCol & 0x00FFFFFF) | 0x66000000);
        g.fill(tipX, dishCy, tipX + 1, dishCy + 1, lit ? 0xFFFFFFFF : tipCol);

        // Subtle status LED on own tower base.
        if (highlightSelf) {
            g.fill(baseX + 5, groundY - 12, baseX + 6, groundY - 11, lit ? 0xFF5AE66E : 0xFFFFAE42);
        }
    }

    /**
     * Draws two dimensions side-by-side with spinning purple-cyan quantum portal rings
     * and entangled particle streams crossing the dimensional divide.
     */
    private static void drawQuantumPanoramaScene(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean linkAlive,
            boolean transmitting,
            boolean giving
    ) {
        int half = w / 2;
        ClientLevel cl = Minecraft.getInstance().level;
        int[] here = dimensionPalette(cl);
        int[] there = {0xFF1B102E, 0xFF4B2870}; // remote dimension violet-void aesthetic

        g.fill(x, y, x + half, y + h - 5, here[0]);
        g.fill(x, y + h - 5, x + half, y + h, here[1]);

        g.fill(x + half, y, x + w, y + h - 5, there[0]);
        g.fill(x + half, y + h - 5, x + w, y + h, there[1]);

        // Shimmering dimensional boundary seam down the center.
        g.fill(x + half, y, x + half + 1, y + h, 0xAA8C56CC);

        int leftCx = x + 36;
        int rightCx = x + w - 36;
        int cy = y + h / 2 - 1;

        drawQuantumRing(g, leftCx, cy, 11, t, 0xFFC05AFF, 0xFF66E8FF);
        drawQuantumRing(
                g,
                rightCx,
                cy,
                11,
                linkAlive ? -t : 0.0F,
                linkAlive ? 0xFFC05AFF : 0xFF4A3A5A,
                linkAlive ? 0xFFFF8C52 : 0xFF3A3040
        );

        if (linkAlive) {
            int count = transmitting ? 11 : 5;
            for (int k = 0; k < count; k++) {
                float u = ((t * (transmitting ? 0.045F : 0.015F)) + k / (float) count) % 1.0F;
                if (!giving) {
                    u = 1.0F - u;
                }
                int px = leftCx + 13 + (int) (u * (rightCx - leftCx - 26));
                int py = cy + (int) Math.round(Math.sin(u * Math.PI * 3.0D + t * 0.22D) * 5.0D);
                int col = (k % 2 == 0) ? 0xFFE670FF : 0xFF6EE8FF;
                g.fill(px - 1, py - 1, px + 2, py + 2, (col & 0x00FFFFFF) | 0x55000000);
                g.fill(px, py, px + 1, py + 1, 0xFFFFFFFF);
            }
        } else {
            // Red break cross on dimensional seam when unlinked/paused.
            int mx = x + half;
            for (int d = -4; d <= 4; d++) {
                g.fill(mx + d, cy + d, mx + d + 2, cy + d + 1, 0xFFFF5A5A);
                g.fill(mx + d, cy - d, mx + d + 2, cy - d + 1, 0xFFFF5A5A);
            }
        }
    }

    private static void drawQuantumRing(GuiGraphics g, int cx, int cy, int r, float t, int rim, int core) {
        for (int k = 0; k < 28; k++) {
            double a = k * (Math.PI * 2.0D / 28.0D);
            int px = cx + (int) Math.round(Math.cos(a) * r);
            int py = cy + (int) Math.round(Math.sin(a) * (r * 0.85D));
            g.fill(px, py, px + 2, py + 2, rim);
        }
        for (int k = 0; k < 14; k++) {
            double a = k * (Math.PI * 2.0D / 14.0D) + t * 0.14D;
            double rr = 2.5D + (k % 4) * 1.8D;
            int px = cx + (int) Math.round(Math.cos(a) * rr);
            int py = cy + (int) Math.round(Math.sin(a) * rr * 0.85D);
            g.fill(px, py, px + 1, py + 1, core);
        }
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
    }

    private static int[] dimensionPalette(@Nullable ClientLevel cl) {
        if (cl == null) {
            return new int[]{0xFF122238, 0xFF2D5930};
        }
        var dim = cl.dimension();
        if (dim.equals(Level.NETHER)) {
            return new int[]{0xFF2E1010, 0xFF6B2420};
        }
        if (dim.equals(Level.END)) {
            return new int[]{0xFF141422, 0xFF9C9870};
        }
        if (dim.equals(Level.OVERWORLD)) {
            return new int[]{0xFF102236, 0xFF346B2E};
        }
        return new int[]{0xFF121C30, 0xFF385073};
    }

    /**
     * Draws bottom-left Range Bar + Control Buttons card for TX & RX.
     */
    private void drawRadioControlsCard(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            int guiX,
            int guiY,
            int kind,
            boolean linked,
            int distance,
            int maxRange,
            double relMouseX,
            double relMouseY
    ) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        // Slim cyan range bar (y+3 .. y+8).
        int barX = x + 3;
        int barY = y + 3;
        int barW = w - 6;
        g.fill(barX, barY, barX + barW, barY + 5, 0xFF061018);
        g.fill(barX + 1, barY + 1, barX + barW - 1, barY + 4, 0xFF132836);

        boolean unlimited = maxRange == Integer.MAX_VALUE;
        float rangeFrac = !linked ? 0.0F : (unlimited ? 1.0F : Math.min(1.0F, distance / (float) Math.max(1, maxRange)));
        int fillW = Math.round((barW - 2) * rangeFrac);
        if (fillW > 0) {
            int barCol = !unlimited && distance > maxRange ? 0xFFFF5A5A : 0xFF5CE0FF;
            g.fill(barX + 1, barY + 1, barX + 1 + fillW, barY + 4, barCol);
            g.fill(barX + 1, barY + 1, barX + 1 + fillW, barY + 2, 0xFFB8F4FF);
        }

        String rangeText;
        int rangeCol;
        if (!linked) {
            rangeText = "Не привязан";
            rangeCol = GuiHoloSC.IDLE;
        } else if (unlimited) {
            rangeText = "Дальность: " + distance + " м (макс.)";
            rangeCol = 0xFF7CE0FF;
        } else {
            rangeText = "Дальность: " + distance + " / " + maxRange + " м";
            rangeCol = distance > maxRange ? 0xFFFF7878 : 0xFFEAF4FC;
        }
        drawCenteredScaled(g, rangeText, x + w / 2, y + 10, w - 6, 0.70F, rangeCol);

        // Action buttons at bottom of left panel.
        if (kind == 0) {
            boolean beamOn = menu.isSyncedBeam();
            drawHoloButton(
                    g,
                    guiX + TX_BEAM_X,
                    guiY + TX_BTN_Y,
                    TX_BEAM_W,
                    TX_BTN_H,
                    beamOn ? "Луч: ВКЛ" : "Луч: ВЫКЛ",
                    beamOn ? 0xFF3CE09C : 0xFF4E6575,
                    beamOn ? 0xFF10382C : 0xFF121E28,
                    true,
                    GuiBigSC.isOver(TX_BEAM_X, TX_BTN_Y, TX_BEAM_W, TX_BTN_H, relMouseX, relMouseY)
            );
            drawHoloButton(
                    g,
                    guiX + TX_UNLINK_X,
                    guiY + TX_BTN_Y,
                    TX_UNLINK_W,
                    TX_BTN_H,
                    "Отвязать",
                    linked ? 0xFFE05A5A : 0xFF424E58,
                    linked ? 0xFF3A181C : 0xFF121A22,
                    linked,
                    GuiBigSC.isOver(TX_UNLINK_X, TX_BTN_Y, TX_UNLINK_W, TX_BTN_H, relMouseX, relMouseY)
            );
        } else {
            drawHoloButton(
                    g,
                    guiX + RX_UNLINK_X,
                    guiY + TX_BTN_Y,
                    RX_UNLINK_W,
                    TX_BTN_H,
                    "Отвязать передатчик",
                    linked ? 0xFFE05A5A : 0xFF424E58,
                    linked ? 0xFF3A181C : 0xFF121A22,
                    linked,
                    GuiBigSC.isOver(RX_UNLINK_X, TX_BTN_Y, RX_UNLINK_W, TX_BTN_H, relMouseX, relMouseY)
            );
        }
    }

    /**
     * Draws bottom-left Entangled Crystal slot + Chunk status + Role/Pause buttons for Quantum Translator.
     */
    private void drawQuantumControlsCard(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            int guiX,
            int guiY,
            double relMouseX,
            double relMouseY
    ) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        // Entangled Crystal slot inside left side of card.
        boolean hasCrystal = menu.getSlot(0).hasItem();
        GuiHoloSC.slot(g, guiX + WirelessMenu.CRYSTAL_SLOT_X, guiY + WirelessMenu.CRYSTAL_SLOT_Y, hasCrystal);
        drawCenteredScaled(
                g,
                "крист.",
                guiX + WirelessMenu.CRYSTAL_SLOT_X + 8,
                guiY + WirelessMenu.CRYSTAL_SLOT_Y + 19,
                22,
                0.62F,
                hasCrystal ? 0xFFE09EFF : GuiHoloSC.IDLE
        );

        // Right side: Chunk-loading status + Role & Pause buttons.
        boolean chunkForced = menu.isSyncedChunkForced();
        drawCenteredScaled(
                g,
                chunkForced ? "Чанк: ВКЛ" : "Чанк: ВЫКЛ",
                guiX + Q_BTN_X + Q_BTN_W / 2,
                y + 3,
                Q_BTN_W,
                0.66F,
                chunkForced ? SCOPE_GREEN : GuiHoloSC.IDLE
        );

        boolean giving = menu.isSyncedGiving();
        boolean paused = menu.isSyncedPaused();

        drawHoloButton(
                g,
                guiX + Q_BTN_X,
                guiY + Q_ROLE_Y,
                Q_BTN_W,
                Q_BTN_H,
                giving ? "Режим: Отдача" : "Режим: Приём",
                giving ? 0xFF4AD4FF : 0xFF5AE66E,
                giving ? 0xFF0E3446 : 0xFF103824,
                true,
                GuiBigSC.isOver(Q_BTN_X, Q_ROLE_Y, Q_BTN_W, Q_BTN_H, relMouseX, relMouseY)
        );
        drawHoloButton(
                g,
                guiX + Q_BTN_X,
                guiY + Q_PAUSE_Y,
                Q_BTN_W,
                Q_BTN_H,
                paused ? "Продолжить" : "Пауза",
                paused ? 0xFF5AE66E : 0xFFE6A842,
                paused ? 0xFF103824 : 0xFF3B2810,
                true,
                GuiBigSC.isOver(Q_BTN_X, Q_PAUSE_Y, Q_BTN_W, Q_BTN_H, relMouseX, relMouseY)
        );
    }

    private void drawHoloButton(
            GuiGraphics g,
            int bx,
            int by,
            int bw,
            int bh,
            String label,
            int accent,
            int fill,
            boolean enabled,
            boolean hovered
    ) {
        int border = !enabled ? 0xFF283540 : (hovered ? brighten(accent, 40) : accent);
        int bgTop = !enabled ? 0xFF0C151D : (hovered ? brighten(fill, 24) : brighten(fill, 8));
        int bgBot = !enabled ? 0xFF080E14 : fill;
        int txtCol = !enabled ? 0xFF536675 : (hovered ? 0xFFFFFFFF : 0xFFEAF6FF);

        g.fill(bx, by, bx + bw, by + bh, border);
        g.fillGradient(bx + 1, by + 1, bx + bw - 1, by + bh - 1, bgTop, bgBot);
        drawCenteredScaled(g, label, bx + bw / 2, by + (bh - 5) / 2, bw - 4, 0.68F, txtCol);
    }

    /**
     * Draws the bottom-right vertically centered live oscilloscope (99x35).
     */
    private void drawOscilloscope(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean powerOn,
            boolean paused,
            boolean active,
            long flow,
            long maxRate,
            boolean quantum
    ) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        int plotX = x + 1;
        int plotY = y + 1;
        int plotW = w - 2;
        int plotH = h - 2; // 33px -> exact center at plotY + 16.
        int midY = plotY + plotH / 2;

        for (int gx = plotX + 12; gx < plotX + plotW - 1; gx += 12) {
            g.fill(gx, plotY, gx + 1, plotY + plotH, SCOPE_GRID);
        }
        g.fill(plotX, midY - 8, plotX + plotW, midY - 7, SCOPE_GRID);
        g.fill(plotX, midY + 8, plotX + plotW, midY + 9, SCOPE_GRID);
        g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_ZERO);

        int waveCol = quantum ? 0xFFD978FF : SCOPE_GREEN;
        int glowCol = quantum ? 0x4CD978FF : SCOPE_GLOW;

        if (powerOn && !paused && active && flow > 0L) {
            double ratio = Math.clamp(flow / (double) Math.max(1L, maxRate), 0.25D, 1.0D);
            double amp = 3.5D + 7.5D * ratio;
            int prevY = midY;
            for (int px = 0; px < plotW; px++) {
                double phase = px * 0.25D - t * 0.44D;
                double wave = Math.sin(phase) * 0.88D + Math.sin(phase * 2.0D + 0.5D) * 0.12D;
                int wy = Math.clamp(midY + (int) Math.round(wave * amp), plotY + 2, plotY + plotH - 3);

                int top = Math.min(wy, midY);
                int bot = Math.max(wy, midY);
                if (bot > top) {
                    g.fill(plotX + px, top, plotX + px + 1, bot, glowCol);
                }
                int sTop = px == 0 ? wy : Math.min(prevY, wy);
                int sBot = px == 0 ? wy : Math.max(prevY, wy);
                g.fill(plotX + px, sTop, plotX + px + 1, sBot + 1, waveCol);
                prevY = wy;
            }
        } else {
            g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_IDLE);
        }

        String rateBadge = !powerOn ? "ВЫКЛ"
                : paused ? "ПАУЗА"
                : (formatSpaces(flow) + " EU/t");
        int badgeCol = !powerOn ? GuiHoloSC.IDLE
                : paused ? 0xFFFFAE42
                : (flow > 0L ? waveCol : GuiHoloSC.LABEL);
        int bw = Math.min(plotW - 6, Math.round(font.width(rateBadge) * 0.72F) + 4);
        g.fill(plotX + plotW - bw - 1, plotY + 1, plotX + plotW - 1, plotY + 9, 0xAA06121A);
        drawRightScaled(g, rateBadge, plotX + plotW - 3, plotY + 2, plotW - 6, 0.72F, badgeCol);
    }

    private static String buildHeaderText(
            int kind,
            boolean powerOn,
            boolean linked,
            boolean paused,
            int status,
            int distance,
            int lossPct,
            boolean chunkForced
    ) {
        if (!powerOn) {
            return "Питание выключено";
        }
        if (paused) {
            return "Передача на паузе";
        }
        if (kind == 2) {
            String base = switch (status) {
                case BlockEntityWirelessSC.ST_OK -> "Квантовый мост активен";
                case BlockEntityWirelessSC.ST_NO_CRYSTAL -> "Вставьте запутанный кристалл";
                case BlockEntityWirelessSC.ST_SPENT -> "Кристалл разряжен";
                case BlockEntityWirelessSC.ST_PAIR_MISSING -> "Второй узел не найден";
                case BlockEntityWirelessSC.ST_ROLE -> "Оба узла в одном режиме";
                case BlockEntityWirelessSC.ST_NO_ENERGY -> "Недостаточно энергии (2 048 EU/t)";
                case BlockEntityWirelessSC.ST_FULL -> "Буфер партнёра полон";
                case BlockEntityWirelessSC.ST_IDLE -> "Квантовый мост готов";
                default -> "Нет квантовой связи";
            };
            return chunkForced ? (base + " · Чанк") : base;
        }
        if (!linked || status == BlockEntityWirelessSC.ST_NO_LINK) {
            return "Нет связи · привяжите картой";
        }
        return switch (status) {
            case BlockEntityWirelessSC.ST_OK -> "Связь активна · " + distance + " м · Потери " + lossPct + "%";
            case BlockEntityWirelessSC.ST_IDLE -> "Канал готов · " + distance + " м · Потери " + lossPct + "%";
            case BlockEntityWirelessSC.ST_FULL -> "Буфер полон · " + distance + " м";
            case BlockEntityWirelessSC.ST_TOO_FAR -> "Вне радиуса · " + distance + " м";
            case BlockEntityWirelessSC.ST_UNLOADED -> "Партнёр в выгруженном чанке";
            case BlockEntityWirelessSC.ST_OTHER_DIM -> "Партнёр в другом измерении";
            default -> "Нет передачи · " + distance + " м";
        };
    }

    private static int statusColor(boolean powerOn, boolean linked, boolean paused, int status) {
        if (!powerOn) {
            return GuiHoloSC.IDLE;
        }
        if (paused) {
            return 0xFFFFAE42;
        }
        if (!linked) {
            return 0xFFFF7878;
        }
        return switch (status) {
            case BlockEntityWirelessSC.ST_OK -> SCOPE_GREEN;
            case BlockEntityWirelessSC.ST_IDLE, BlockEntityWirelessSC.ST_FULL -> 0xFF7CE0FF;
            default -> 0xFFFF7878;
        };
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
        for (int i = 2; i < 4 && i < menu.slots.size(); i++) {
            if (menu.slots.get(i).hasItem()) {
                installed++;
            }
        }
        long rate = menu.getSyncedKindOrdinal() == 2
                ? BlockEntityWirelessSC.QUANTUM_RATE
                : menu.getSyncedLinkTier().getVoltage();
        GuiBigSC.drawUpgradeSummary(
                g,
                font,
                installed + " / " + UPGRADE_SLOTS,
                formatSpaces(rate) + " EU/t"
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
        )) {
            g.renderTooltip(
                    font,
                    Component.literal(
                            formatSpaces(menu.getSyncedEnergy())
                                    + " / "
                                    + formatSpaces(menu.getSyncedMaxEnergy())
                                    + " EU"
                    ),
                    mouseX, mouseY
            );
            return;
        }

        int buttonId = buttonAt(mx, my);
        if (buttonId >= 0) {
            Component tip = switch (buttonId) {
                case WirelessMenu.BTN_BEAM -> Component.literal("Показать или скрыть энергетический луч в мире");
                case WirelessMenu.BTN_UNLINK -> Component.literal("Разорвать связь с парным узлом");
                case WirelessMenu.BTN_ROLE -> Component.literal("Переключить направление: Отдача или Приём энергии");
                case WirelessMenu.BTN_PAUSE -> Component.literal("Приостановить или возобновить передачу");
                default -> Component.empty();
            };
            if (!tip.getString().isEmpty()) {
                g.renderTooltip(font, tip, mouseX, mouseY);
                return;
            }
        }

        if (GuiBigSC.isOver(BRIDGE_X, BRIDGE_Y, BRIDGE_W, BRIDGE_H, mx, my)) {
            List<Component> lines = new ArrayList<>(4);
            lines.add(Component.literal(buildHeaderText(
                    menu.getSyncedKindOrdinal(),
                    menu.isSyncedPowerOn(),
                    menu.hasSyncedPartner(),
                    menu.isSyncedPaused(),
                    menu.getSyncedStatus(),
                    menu.getSyncedDistance(),
                    menu.getSyncedLossPct(),
                    menu.isSyncedChunkForced()
            )).withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal("Поток: " + formatSpaces(menu.getSyncedFlowPerTick()) + " EU/t")
                    .withStyle(ChatFormatting.GREEN));
            if (menu.getSyncedKindOrdinal() == 2) {
                lines.add(Component.literal(menu.isSyncedChunkForced()
                        ? "Автопрогрузка чанка: активна"
                        : "Автопрогрузка чанка: неактивна").withStyle(ChatFormatting.LIGHT_PURPLE));
            } else if (menu.hasSyncedPartner()) {
                int maxR = BlockEntityWirelessSC.range(menu.getSyncedLinkTier());
                String maxStr = maxR == Integer.MAX_VALUE ? "без лимита" : (maxR + " м");
                lines.add(Component.literal("Дистанция: " + menu.getSyncedDistance() + " м (макс. " + maxStr + ")")
                        .withStyle(ChatFormatting.GRAY));
                lines.add(Component.literal("Потери на дистанции: " + menu.getSyncedLossPct() + "%")
                        .withStyle(ChatFormatting.GOLD));
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }

        if (GuiBigSC.isOver(SCOPE_X, SCOPE_Y, SCOPE_W, SCOPE_H, mx, my)) {
            g.renderTooltip(
                    font,
                    Component.literal("Текущий поток передачи: " + formatSpaces(menu.getSyncedFlowPerTick()) + " EU/t"),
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
                menu.containerId, menu.getBlockPos()
        )) {
            return true;
        }

        if (button == 0) {
            int buttonId = buttonAt(mouseX - leftPos, mouseY - topPos);
            if (buttonId >= 0) {
                SCNetwork.sendButtonClick(
                        menu.containerId,
                        menu.getBlockPos(),
                        buttonId,
                        0
                );
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private int buttonAt(double mx, double my) {
        int kind = menu.getSyncedKindOrdinal();
        if (kind == 0) {
            if (GuiBigSC.isOver(TX_BEAM_X, TX_BTN_Y, TX_BEAM_W, TX_BTN_H, mx, my)) {
                return WirelessMenu.BTN_BEAM;
            }
            if (menu.hasSyncedPartner()
                    && GuiBigSC.isOver(TX_UNLINK_X, TX_BTN_Y, TX_UNLINK_W, TX_BTN_H, mx, my)) {
                return WirelessMenu.BTN_UNLINK;
            }
        } else if (kind == 1) {
            if (menu.hasSyncedPartner()
                    && GuiBigSC.isOver(RX_UNLINK_X, TX_BTN_Y, RX_UNLINK_W, TX_BTN_H, mx, my)) {
                return WirelessMenu.BTN_UNLINK;
            }
        } else if (kind == 2) {
            if (GuiBigSC.isOver(Q_BTN_X, Q_ROLE_Y, Q_BTN_W, Q_BTN_H, mx, my)) {
                return WirelessMenu.BTN_ROLE;
            }
            if (GuiBigSC.isOver(Q_BTN_X, Q_PAUSE_Y, Q_BTN_W, Q_BTN_H, mx, my)) {
                return WirelessMenu.BTN_PAUSE;
            }
        }
        return -1;
    }

    private void drawRightScaled(
            GuiGraphics g, String text, int rightX, int y, int maxWidth, float baseScale, int color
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

    private static int brighten(int argb, int delta) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, ((argb >>> 16) & 0xFF) + delta);
        int gr = Math.min(255, ((argb >>> 8) & 0xFF) + delta);
        int b = Math.min(255, (argb & 0xFF) + delta);
        return (a << 24) | (r << 16) | (gr << 8) | b;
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
