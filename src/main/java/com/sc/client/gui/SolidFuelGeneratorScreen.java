package com.sc.client.gui;

import com.sc.blockentity.BlockEntitySolidFuelGeneratorSC;
import com.sc.client.scene.GuiSceneSC;
import com.sc.energy.Tier;
import com.sc.menu.SCMenuLayout;
import com.sc.menu.SolidFuelGeneratorMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant C UI for Solid Fuel Generator (LV):
 * - Top-left: riveted steel & firebrick cylindrical combustion chamber with transparent
 *   iron grate and live roaring flames when burning (cold/dark when OFF or idle), paired
 *   with the recessed coal slot, animated flame icon, and countdown timer.
 * - Top-right: 4-row holographic fuel reference table ("что сколько даёт") with real
 *   item icons, dynamic EU values, and warm amber highlight on the active fuel row.
 * - Bottom-left: live scrolling green EU/t oscilloscope monitor with status header.
 * - Bottom-right: 3-line fuel burn & reserve forecast card.
 * - Right column: approved Variant 1 power/redstone buttons and steel-and-brass EU bar.
 */
public class SolidFuelGeneratorScreen
        extends AbstractContainerScreen<SolidFuelGeneratorMenu> {

    private static final int FUEL_SLOT = 0;
    private static final int UPGRADE_START = 1;
    private static final int UPGRADE_COUNT = 4;

    // 2x2 holographic module coordinates (screen-relative inside 7..209, 21..115).
    private static final int CHAMBER_X = 13;
    private static final int CHAMBER_Y = 27;
    private static final int CHAMBER_W = 54;
    private static final int CHAMBER_H = 49;

    private static final int FLAME_X = 73;
    private static final int FLAME_Y = 55;
    private static final int TIMER_Y = 70;

    private static final int TABLE_X = 98;
    private static final int TABLE_Y = 26;
    private static final int TABLE_W = 106;
    private static final int TABLE_H = 51;

    private static final int SCOPE_X = 12;
    private static final int SCOPE_Y = 80;
    private static final int SCOPE_W = 82;
    private static final int SCOPE_H = 30;

    private static final int FORECAST_X = 98;
    private static final int FORECAST_Y = 80;
    private static final int FORECAST_W = 106;
    private static final int FORECAST_H = 30;

    private static final int FRAME_CYAN = 0xFF28586E;
    private static final int PANEL_BG = 0xFF07131C;
    private static final int HEADER_BG = 0xFF0E2433;
    private static final int AMBER_BG = 0xFF4B3516;
    private static final int AMBER_BORDER = 0xFFC88C32;
    private static final int AMBER_TEXT = 0xFFFFD885;
    private static final int GOLD_TEXT = 0xFFFFD062;
    private static final int SCOPE_GREEN = 0xFF5AE66E;
    private static final int SCOPE_GLOW = 0x665AE66E;
    private static final int SCOPE_GRID = 0xFF0E2532;
    private static final int SCOPE_IDLE = 0xFF2A4554;

    private static final ItemStack[] REF_FUELS = {
            new ItemStack(Items.COAL),
            new ItemStack(Items.OAK_PLANKS),
            new ItemStack(Items.BLAZE_ROD),
            new ItemStack(Items.LAVA_BUCKET)
    };

    private static final String[] REF_NAMES = {
            "Уголь",
            "Доски",
            "Стержень",
            "Лава"
    };

    private final GuiPowerSC powerWidget;

    public SolidFuelGeneratorScreen(
            SolidFuelGeneratorMenu menu,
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
                return Tier.LV;
            }

            @Override
            @Nullable
            public Tier lineTier() {
                return null;
            }

            @Override
            public boolean acceptsAnyVoltage() {
                return true;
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

        final long energy = menu.getSyncedEnergy();
        final long capacity = menu.getSyncedMaxEnergy();
        final long output = menu.getSyncedLastOutputEu();
        final long rated = menu.getSyncedRatedOutput();
        final double fuelMult = Math.max(0.01D, menu.getSyncedFuelMultiplier());

        final int remaining = menu.getSyncedBurnRemaining();
        final int total = menu.getSyncedBurnTotal();

        final float energyFrac = MachineScreenSupportSC.fraction(energy, capacity);
        final float fuelFrac = MachineScreenSupportSC.fraction(remaining, total);

        final boolean powerOn = menu.isSyncedPowerOn();
        final boolean burning = powerOn && remaining > 0 && total > 0;
        final boolean generating = burning && output > 0L;

        final float animTime = (System.currentTimeMillis() % 1_000_000L) / 50.0F;

        // 1. Classic 1.7.10 steel window + title bar + holographic display background.
        GuiBigSC.window(g, x, y, true, UPGRADE_COUNT);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedOutputTier());
        GuiHoloSC.screen(g, screenX, screenY, SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(
                g,
                screenX + 2,
                screenY + 2,
                SCMenuLayout.SCREEN_W - 4,
                SCMenuLayout.SCREEN_H - 4
        );

        // 2. Top-left: real riveted cylindrical steel & brick combustion chamber with transparent grate.
        drawCombustionChamber(
                g,
                x + CHAMBER_X,
                y + CHAMBER_Y,
                CHAMBER_W,
                CHAMBER_H,
                animTime,
                burning,
                fuelFrac
        );

        // 3. Fuel slot + animated flame + countdown timer beside the chamber.
        final Slot fuelSlot = menu.getSlot(FUEL_SLOT);
        GuiHoloSC.slot(g, x + fuelSlot.x, y + fuelSlot.y, fuelSlot.hasItem() || burning);

        GuiSceneSC.withGraphics(g, () -> GuiSceneSC.furnaceFlame(
                x + FLAME_X,
                y + FLAME_Y,
                burning ? fuelFrac : 0.0F
        ));

        double leftSecs = burning ? remaining / fuelMult / 20.0D : 0.0D;
        String timerText = burning ? formatTimeShort(leftSecs) : "-";
        drawCenteredScaled(
                g,
                timerText,
                x + FLAME_X + 7,
                y + TIMER_Y,
                24,
                0.72F,
                burning ? 0xFFFFD885 : GuiHoloSC.IDLE
        );

        // 4. Top-right: 4-row fuel table ("что сколько даёт") with real item icons & amber active highlight.
        drawFuelTable(g, x + TABLE_X, y + TABLE_Y, rated, fuelMult, burning ? menu.getSyncedBurningFuelKind() : -1);

        // 5. Bottom-left: live green oscilloscope monitor with status header.
        drawOscilloscope(
                g,
                x + SCOPE_X,
                y + SCOPE_Y,
                animTime,
                powerOn,
                burning,
                generating,
                output,
                energy,
                capacity,
                fuelSlot.hasItem()
        );

        // 6. Bottom-right: 3-line fuel burn & reserve forecast card.
        drawForecastCard(
                g,
                x + FORECAST_X,
                y + FORECAST_Y,
                powerOn,
                burning,
                leftSecs,
                fuelSlot.getItem(),
                rated,
                fuelMult
        );

        // 7. Right column: approved Variant 1 steel-and-brass energy bar + power/redstone buttons.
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

    /**
     * Draws the physical riveted dark-steel & firebrick cylindrical combustion chamber
     * with a transparent iron-bar grate so live pixel flames blaze behind the bars when burning
     * and the chamber goes dark/cold when the generator is off or out of fuel.
     */
    private static void drawCombustionChamber(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean burning,
            float fuelFrac
    ) {
        int cx = x + w / 2;

        // Flue chimney pipe on top (12x8).
        int chimX = cx - 6;
        g.fill(chimX, y, chimX + 12, y + 8, 0xFF1A1E24);
        g.fill(chimX + 1, y + 1, chimX + 11, y + 8, 0xFF474E58);
        g.fill(chimX + 2, y + 1, chimX + 5, y + 8, 0xFF6B7482);
        g.fill(chimX + 8, y + 1, chimX + 11, y + 8, 0xFF313740);
        g.fill(chimX + 1, y + 1, chimX + 11, y + 2, 0xFF8A94A3);
        g.fill(chimX + 2, y + 2, chimX + 10, y + 3, 0xFF1F242B);

        // Subtle chimney heat wisps when burning.
        if (burning) {
            for (int k = 0; k < 2; k++) {
                float phase = ((t * 0.14F + k * 0.5F) % 1.0F);
                int sy = y - 1 - (int) (phase * 2.0F);
                int sx = cx - 2 + (int) Math.round(Math.sin(t * 0.2F + k * 2.1F) * 2.0D);
                g.fill(sx, Math.max(y - 2, sy), sx + 2, Math.max(y - 1, sy + 1), 0x44C8D8E4);
            }
        }

        // Cylindrical steel dome & upper drum (y+7 .. y+35).
        int bodyL = x + 2;
        int bodyR = x + w - 2;
        int topY = y + 7;
        int midY = y + 35;
        int botY = y + h - 1;

        // Top rounded cap silhouette.
        g.fill(bodyL + 4, topY, bodyR - 4, topY + 2, 0xFF1A1E24);
        g.fill(bodyL + 2, topY + 1, bodyR - 2, topY + 3, 0xFF5D6673);
        g.fill(bodyL + 5, topY + 1, bodyR - 5, topY + 2, 0xFF8C96A5);
        g.fill(bodyL + 1, topY + 3, bodyR - 1, midY, 0xFF1A1E24);

        // Cylindrical metallic horizontal shading across drum.
        for (int px = bodyL + 2; px < bodyR - 2; px++) {
            float u = (px - (bodyL + 2)) / (float) Math.max(1, (bodyR - bodyL - 4));
            int shade;
            if (u < 0.14F) shade = 0xFF3E454F;
            else if (u < 0.34F) shade = 0xFF66707E;
            else if (u < 0.52F) shade = 0xFF56606D;
            else if (u < 0.78F) shade = 0xFF424A56;
            else shade = 0xFF2E343D;
            g.fill(px, topY + 3, px + 1, midY, shade);
        }

        // Steel collar bands & rivets.
        g.fill(bodyL + 1, topY + 4, bodyR - 1, topY + 5, 0xFF282E37);
        g.fill(bodyL + 1, topY + 5, bodyR - 1, topY + 6, 0xFF7D8898);
        g.fill(bodyL + 1, midY - 2, bodyR - 1, midY, 0xFF252A32);
        for (int rx = bodyL + 4; rx <= bodyR - 6; rx += 8) {
            g.fill(rx, topY + 7, rx + 2, topY + 9, 0xFF252A32);
            g.fill(rx, topY + 7, rx + 1, topY + 8, 0xFFA2AEBE);
        }

        // Lower firebrick foundation (midY .. botY).
        g.fill(bodyL + 1, midY, bodyR - 1, botY, 0xFF1A1E24);
        for (int by = midY + 1; by < botY - 1; by += 4) {
            int rowIdx = (by - midY) / 4;
            int offset = (rowIdx % 2) * 4;
            g.fill(bodyL + 2, by, bodyR - 2, Math.min(botY - 1, by + 3), 0xFF7D3A2A);
            g.fill(bodyL + 2, by, bodyR - 2, by + 1, 0xFF984B37);
            for (int bx = bodyL + 2 + offset; bx < bodyR - 2; bx += 8) {
                g.fill(bx, by, bx + 1, Math.min(botY - 1, by + 3), 0xFF471F17);
            }
            if (by + 3 < botY - 1) {
                g.fill(bodyL + 2, by + 3, bodyR - 2, by + 4, 0xFF471F17);
            }
        }
        // Bottom rim shadow.
        g.fill(bodyL + 3, botY - 1, bodyR - 3, botY, 0xFF2C1612);

        // Arched firebox opening inside the chamber (x+10 .. x+w-10, y+20 .. y+h-4).
        int fL = x + 10;
        int fR = x + w - 10;
        int fT = y + 20;
        int fB = y + h - 4;
        int fW = fR - fL;
        int fH = fB - fT;

        // Arch iron bezel around firebox.
        g.fill(fL - 2, fT + 2, fR + 2, fB + 1, 0xFF1E2228);
        g.fill(fL, fT, fR, fT + 2, 0xFF1E2228);
        g.fill(fL - 1, fT + 2, fR + 1, fB, 0xFF4D5560);
        g.fill(fL + 1, fT + 1, fR - 1, fT + 2, 0xFF6B7482);

        // Dark interior cavity.
        g.fill(fL + 1, fT + 3, fR - 1, fB - 1, 0xFF0A0808);
        g.fill(fL + 3, fT + 2, fR - 3, fT + 3, 0xFF0A0808);

        if (burning) {
            float intensity = 0.65F + 0.35F * Math.max(0.15F, fuelFrac);
            // Warm flickering glow inside arch.
            int glowAlpha = (int) (0x44 + 0x1E * Math.sin(t * 0.45F));
            g.fill(fL + 1, fT + 3, fR - 1, fB - 1, (glowAlpha << 24) | 0xFF5A10);

            // Glowing coal & ember bed along bottom.
            int bedY = fB - 5;
            g.fill(fL + 1, bedY, fR - 1, fB - 1, 0xFF4D1508);
            for (int px = fL + 2; px < fR - 2; px += 2) {
                double pulse = Math.sin(t * 0.35F + px * 0.85D);
                int col = pulse > 0.3D ? 0xFFFFB238 : pulse > -0.25D ? 0xFFE84A14 : 0xFF8C1E0B;
                g.fill(px, bedY + 1, px + 2, fB - 1, col);
            }

            // Multi-layered roaring animated pixel flames!
            int innerL = fL + 2;
            int innerR = fR - 2;
            int innerW = innerR - innerL;
            int baseLine = fB - 3;
            int maxFlameH = Math.max(8, fH - 7);

            for (int i = 0; i < innerW; i += 2) {
                float edgeFactor = 1.0F - Math.abs((i + 1) / (float) innerW - 0.5F) * 1.45F;
                edgeFactor = Math.max(0.25F, edgeFactor);
                double wave1 = Math.sin(t * 0.42D + i * 0.55D);
                double wave2 = Math.cos(t * 0.68D - i * 0.37D);
                int flameH = (int) Math.round(maxFlameH * edgeFactor * intensity * (0.58D + 0.24D * wave1 + 0.18D * wave2));
                flameH = Math.clamp(flameH, 3, maxFlameH);

                int fx = innerL + i;
                int topFlame = baseLine - flameH;
                // Outer red-orange flame
                g.fill(fx, topFlame, fx + 2, baseLine, 0xFFE84812);
                // Mid bright orange
                if (flameH > 4) {
                    g.fill(fx, topFlame + 2, fx + 2, baseLine, 0xFFFF8A1E);
                }
                // Inner yellow-white hot core
                if (flameH > 7) {
                    g.fill(fx, topFlame + 5, fx + 2, baseLine, 0xFFFFDC55);
                }
                if (flameH > 10 && Math.abs(i - innerW / 2) < 8) {
                    g.fill(fx, topFlame + 8, fx + 2, baseLine, 0xFFFFF6B8);
                }
            }

            // Rising bright pixel sparks inside upper arch.
            for (int s = 0; s < 4; s++) {
                float p = ((t * 0.18F + s * 0.27F) % 1.0F);
                int sx = innerL + 3 + ((s * 9 + (int) (Math.sin(t * 0.3D + s) * 3)) % Math.max(1, innerW - 6));
                int sy = baseLine - 5 - (int) (p * (maxFlameH - 3));
                if (sy > fT + 3 && sy < baseLine - 2) {
                    g.fill(sx, sy, sx + 1, sy + 1, p < 0.5F ? 0xFFFFE47A : 0xFFFF7A24);
                }
            }
        } else {
            // Cold unlit charcoal bed when OFF or no fuel.
            int bedY = fB - 4;
            g.fill(fL + 1, bedY, fR - 1, fB - 1, 0xFF181A1F);
            for (int px = fL + 2; px < fR - 2; px += 3) {
                g.fill(px, bedY + 1, px + 2, fB - 2, 0xFF262A32);
            }
        }

        // Transparent iron-bar grate OVER the fire (so flames clearly blaze behind bars!).
        int grateTop = fB - 10;
        g.fill(fL + 1, grateTop, fR - 1, grateTop + 1, 0xFF565E6B);
        g.fill(fL + 1, fB - 2, fR - 1, fB - 1, 0xFF424954);
        for (int gx = fL + 3; gx < fR - 2; gx += 4) {
            g.fill(gx, grateTop, gx + 1, fB - 1, 0xFF262B33);
            g.fill(gx + 1, grateTop + 1, gx + 2, fB - 2, burning ? 0xFF6B5349 : 0xFF4B5360);
        }
    }

    private void drawFuelTable(
            GuiGraphics g,
            int x,
            int y,
            long ratedOutput,
            double fuelMult,
            int activeFuelKind
    ) {
        // Outer cyan frame + dark interior.
        g.fill(x, y, x + TABLE_W, y + TABLE_H, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + TABLE_W - 1, y + TABLE_H - 1, PANEL_BG);

        // Header bar.
        g.fill(x + 1, y + 1, x + TABLE_W - 1, y + 10, HEADER_BG);
        g.fill(x + 1, y + 10, x + TABLE_W - 1, y + 11, FRAME_CYAN);
        String header = MachineScreenSupportSC.tr("sc.gui.sf.table", "что сколько даёт");
        drawCenteredScaled(g, header, x + TABLE_W / 2, y + 3, TABLE_W - 6, 0.72F, GuiHoloSC.CYAN);

        for (int i = 0; i < REF_FUELS.length; i++) {
            int ry = y + 11 + i * 10;
            boolean active = i == activeFuelKind;
            if (active) {
                g.fill(x + 2, ry, x + TABLE_W - 2, ry + 10, AMBER_BORDER);
                g.fill(x + 3, ry + 1, x + TABLE_W - 3, ry + 9, AMBER_BG);
            }

            // Crisp 8x8 real Minecraft item icon.
            g.pose().pushPose();
            try {
                g.pose().translate(x + 4, ry + 1, 0.0F);
                g.pose().scale(0.5F, 0.5F, 1.0F);
                g.renderFakeItem(REF_FUELS[i], 0, 0);
            } finally {
                g.pose().popPose();
            }

            int ticks = BlockEntitySolidFuelGeneratorSC.getFuelTicks(REF_FUELS[i]);
            long totalEu = Math.round((ticks / fuelMult) * ratedOutput);
            String line = REF_NAMES[i] + " - " + formatSpaces(totalEu) + " EU";
            drawLeftScaled(
                    g,
                    line,
                    x + 14,
                    ry + 2,
                    TABLE_W - 18,
                    0.70F,
                    active ? AMBER_TEXT : GuiHoloSC.VALUE
            );
        }
    }

    private void drawOscilloscope(
            GuiGraphics g,
            int x,
            int y,
            float animTime,
            boolean powerOn,
            boolean burning,
            boolean generating,
            long output,
            long energy,
            long capacity,
            boolean hasFuelInSlot
    ) {
        g.fill(x, y, x + SCOPE_W, y + SCOPE_H, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + SCOPE_W - 1, y + SCOPE_H - 1, PANEL_BG);

        // Status header line above waveform.
        String statusText;
        int statusColor;
        if (!powerOn) {
            statusText = MachineScreenSupportSC.tr("sc.gui.power.label", "ВЫКЛ");
            statusColor = GuiHoloSC.IDLE;
        } else if (generating) {
            statusText = formatSpaces(output) + " EU/t · Работает";
            statusColor = SCOPE_GREEN;
        } else if (capacity > 0L && energy >= capacity) {
            statusText = MachineScreenSupportSC.tr("sc.gui.status.full", "Буфер полон");
            statusColor = 0xFFFFB84D;
        } else if (!burning && !hasFuelInSlot) {
            statusText = MachineScreenSupportSC.tr("sc.gui.sf.nofuel", "Нет топлива");
            statusColor = GuiHoloSC.BAD;
        } else {
            statusText = MachineScreenSupportSC.tr("sc.gui.status.idle", "Ожидание");
            statusColor = GuiHoloSC.CYAN;
        }

        drawCenteredScaled(g, statusText, x + SCOPE_W / 2, y + 2, SCOPE_W - 4, 0.72F, statusColor);

        // Divider + waveform plot box.
        int plotX = x + 2;
        int plotY = y + 11;
        int plotW = SCOPE_W - 4;
        int plotH = SCOPE_H - 13;

        g.fill(x + 1, y + 10, x + SCOPE_W - 1, y + 11, 0xFF173B4E);
        g.fill(plotX, plotY, plotX + plotW, plotY + plotH, 0xFF050E15);

        // Crisp oscilloscope grid lines.
        for (int gx = plotX + 6; gx < plotX + plotW; gx += 6) {
            g.fill(gx, plotY, gx + 1, plotY + plotH, SCOPE_GRID);
        }
        for (int gy = plotY + 4; gy < plotY + plotH; gy += 4) {
            g.fill(plotX, gy, plotX + plotW, gy + 1, SCOPE_GRID);
        }

        int midY = plotY + plotH / 2;
        if (generating) {
            int amp = Math.max(3, (plotH / 2) - 2);
            int prevY = midY;
            for (int i = 0; i < plotW; i++) {
                double phase = i * 0.48D - animTime * 0.65D;
                double wave = Math.sin(phase) * 0.72D + Math.sin(phase * 2.1D + 0.8D) * 0.28D;
                int py = Math.clamp(midY - (int) Math.round(wave * amp), plotY + 1, plotY + plotH - 2);
                int yMin = i == 0 ? py : Math.min(prevY, py);
                int yMax = i == 0 ? py : Math.max(prevY, py);
                // Soft vertical glow + crisp bright green trace pixel.
                g.fill(plotX + i, Math.max(plotY, yMin - 1), plotX + i + 1, Math.min(plotY + plotH, yMax + 2), SCOPE_GLOW);
                g.fill(plotX + i, yMin, plotX + i + 1, yMax + 1, SCOPE_GREEN);
                prevY = py;
            }
        } else {
            // Flat dim baseline when generator is OFF or idle.
            g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_IDLE);
        }
    }

    private void drawForecastCard(
            GuiGraphics g,
            int x,
            int y,
            boolean powerOn,
            boolean burning,
            double leftSecs,
            ItemStack fuelStack,
            long ratedOutput,
            double fuelMult
    ) {
        g.fill(x, y, x + FORECAST_W, y + FORECAST_H, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + FORECAST_W - 1, y + FORECAST_H - 1, PANEL_BG);

        int slotFuelTicks = BlockEntitySolidFuelGeneratorSC.getFuelTicks(fuelStack);
        boolean hasSlotFuel = slotFuelTicks > 0 && !fuelStack.isEmpty();
        double slotSecs = hasSlotFuel ? (fuelStack.getCount() * (double) slotFuelTicks) / fuelMult / 20.0D : 0.0D;
        double totalSecs = (burning ? leftSecs : 0.0D) + slotSecs;
        long totalEu = Math.round(totalSecs * 20.0D * ratedOutput);

        String line1;
        int col1;
        if (!powerOn) {
            line1 = "Генератор выключен";
            col1 = GuiHoloSC.IDLE;
        } else if (burning) {
            line1 = "Догорит через: " + formatTimeShort(leftSecs);
            col1 = 0xFFEAF4FC;
        } else if (hasSlotFuel) {
            line1 = "Топливо готово";
            col1 = 0xFFEAF4FC;
        } else {
            line1 = "Положите топливо печи";
            col1 = 0xFFEAF4FC;
        }

        String line2;
        int col2;
        if (totalSecs > 0.0D) {
            line2 = "Запас в слоте: " + formatTimeShort(totalSecs);
            col2 = 0xFF6CD6FF;
        } else {
            line2 = "Уголь, доски, стержень, лава";
            col2 = GuiHoloSC.LABEL;
        }

        String line3;
        int col3;
        if (totalEu > 0L) {
            line3 = "Всего: " + formatSpaces(totalEu) + " EU";
            col3 = GOLD_TEXT;
        } else {
            line3 = "С форсажем больше EU/t";
            col3 = 0xFF56738A;
        }

        int tx = x + 4;
        int tw = FORECAST_W - 8;
        drawLeftScaled(g, line1, tx, y + 3, tw, 0.72F, col1);
        drawLeftScaled(g, line2, tx, y + 12, tw, 0.72F, col2);
        drawLeftScaled(g, line3, tx, y + 21, tw, 0.72F, col3);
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
            Component energyTooltip = Component.literal(
                    formatSpaces(menu.getSyncedEnergy()) + " / " + formatSpaces(menu.getSyncedMaxEnergy()) + " EU"
            );
            g.renderTooltip(font, energyTooltip, mouseX, mouseY);
            return;
        }

        if (GuiBigSC.isOver(TABLE_X, TABLE_Y, TABLE_W, TABLE_H, relMouseX, relMouseY)) {
            g.renderTooltip(
                    font,
                    Component.translatableWithFallback(
                            "sc.gui.sf.table.hint",
                            "Любое топливо печи: здесь оно горит вчетверо быстрее, чем в печи. Ведро лавы возвращает пустое ведро."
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

        return super.mouseClicked(mouseX, mouseY, button);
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

    private static String formatSpaces(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }
}
