package com.sc.client.gui;

import com.sc.capability.SCCapabilities;
import com.sc.energy.GeneratorType;
import com.sc.energy.IEnergyItemSC;
import com.sc.menu.GeneratorMenu;
import com.sc.menu.SCMenuLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Approved Variant 4 UI for all 5 Solar Panels (Si LV, GaAs HV, Nano IV, Quantum QV, Exo XV):
 * - Top-left: live animated sky & tilted photovoltaic panel window (sun/moon arc, clouds,
 *   rain drops, obstructed sky roof, tier-specific cell palette, and passing light glint).
 * - Top-right: engineering power chain — glowing copper DC conduit with golden photon pulses
 *   -> riveted industrial inverter with radiator fins, LED, and live green sparks -> glowing
 *   green output bus feeding directly toward the right energy gauge.
 * - Bottom-left: Day/Night cycle timeline card with sun/moon icons, moving current-time
 *   cursor, Day/Night EU/t outputs, and sunset/sunrise countdown.
 * - Bottom-right: vertically centered live green oscilloscope (+EU/t) reflecting real-time
 *   solar output.
 * - Bottom bar right: battery charger pocket below the approved Variant 1 energy gauge.
 */
final class SolarPanelViewSC {

    // Top-left live sky & solar panel window.
    static final int SKY_X = 12;
    static final int SKY_Y = 25;
    static final int SKY_W = 70;
    static final int SKY_H = 47;

    // Top-right industrial inverter box.
    private static final int INV_X = 120;
    private static final int INV_Y = 39;
    private static final int INV_W = 42;
    private static final int INV_H = 27;

    // Bottom split cards (y = 76..112, h = 36).
    static final int DAY_X = 12;
    static final int DAY_Y = 76;
    static final int DAY_W = 86;
    static final int DAY_H = 36;

    static final int SCOPE_X = 101;
    static final int SCOPE_Y = 76;
    static final int SCOPE_W = 104;
    static final int SCOPE_H = 36;

    private static final int FRAME_CYAN = 0xFF28586E;
    private static final int PANEL_BG = 0xFF07131C;
    private static final int SCOPE_GREEN = 0xFF5AE66E;
    private static final int SCOPE_GLOW = 0x4C5AE66E;
    private static final int SCOPE_GRID = 0xFF0E2532;
    private static final int SCOPE_ZERO = 0xFF1A3F50;
    private static final int SCOPE_IDLE = 0xFF2A4554;

    private SolarPanelViewSC() {
    }

    static boolean handles(GeneratorType type) {
        return type != null && type.kind() == GeneratorType.Kind.PASSIVE;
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
        final GeneratorType type = menu.getSyncedGeneratorType();
        final long energy = menu.getSyncedEnergy();
        final long capacity = menu.getSyncedMaxEnergy();
        final long output = menu.getSyncedLastOutputEu();
        final long rated = menu.getSyncedRatedOutputEu();
        final boolean powerOn = menu.isSyncedPowerOn();
        final boolean generating = powerOn && output > 0L;

        final ClientLevel level = Minecraft.getInstance().level;
        final boolean seesSky = level == null
                || (level.dimensionType().hasSkyLight() && level.canSeeSky(menu.getBlockPos().above()));
        final long dayTime = level != null ? Math.floorMod(level.getDayTime(), 24_000L) : 6_000L;
        final boolean day = dayTime < 12_000L;
        final boolean rain = level != null && (level.isRaining() || level.isThundering());

        final float energyFrac = fraction(energy, capacity);
        final float animTime = (Util.getMillis() % 3_600_000L) / 50.0F;

        // 1. Classic 1.7.10 steel window + title bar + holographic display.
        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedOutputTier());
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

        // 2. Top-left: live animated sky & tilted solar panel window.
        drawSkyAndSolarWindow(
                g,
                font,
                x + SKY_X,
                y + SKY_Y,
                SKY_W,
                SKY_H,
                animTime,
                type,
                seesSky,
                day,
                rain,
                dayTime,
                generating
        );

        // 3. Top-right: engineering power chain (copper DC pipe -> inverter -> green output bus).
        drawStatusHeader(g, font, x + 86, y + 27, 118, powerOn, generating, seesSky, day, rain, energy, capacity);
        drawCopperDcBus(g, x + SKY_X + SKY_W, y + 50, x + INV_X + 1, animTime, generating, seesSky && powerOn);
        drawInverterBox(g, x + INV_X, y + INV_Y, INV_W, INV_H, animTime, powerOn, generating);
        drawGreenPowerBus(
                g,
                x + INV_X + INV_W - 1,
                y + 50,
                x + SCMenuLayout.SCREEN_X + SCMenuLayout.SCREEN_W - 2,
                animTime,
                generating
        );

        // 4. Bottom-left: Day/Night cycle timeline card.
        drawDayNightCard(
                g,
                font,
                x + DAY_X,
                y + DAY_Y,
                DAY_W,
                DAY_H,
                rated,
                dayTime,
                day,
                seesSky
        );

        // 5. Bottom-right: vertically centered live green oscilloscope.
        drawOscilloscope(
                g,
                font,
                x + SCOPE_X,
                y + SCOPE_Y,
                SCOPE_W,
                SCOPE_H,
                animTime,
                powerOn,
                generating,
                output,
                rated
        );

        // 6. Battery charger slot in bottom bar under the energy gauge (1.7.10 layout).
        ItemStack battery = menu.getSlot(2).getItem();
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

        // 7. Far right sidebar: approved Variant 1 energy gauge + power/redstone buttons.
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

    static void renderLabels(GuiGraphics g, Font font, GeneratorMenu menu, Component playerInventoryTitle) {
        GuiBigSC.labels(
                g,
                font,
                Component.translatable("sc.gui.upgrades"),
                playerInventoryTitle
        );

        int installed = 0;
        for (int i = 3; i < 7 && i < menu.slots.size(); i++) {
            if (menu.slots.get(i).hasItem()) {
                installed++;
            }
        }
        GuiBigSC.drawUpgradeSummary(
                g,
                font,
                installed + " / 4",
                formatSpaces(menu.getSyncedRatedOutputEu()) + " EU/t"
        );
    }

    static boolean renderCustomTooltips(
            GuiGraphics g,
            Font font,
            GeneratorMenu menu,
            GuiPowerSC powerWidget,
            int mouseX,
            int mouseY,
            double mx,
            double my
    ) {
        List<Component> powerTip = powerWidget.tooltip(mx, my);
        if (!powerTip.isEmpty()) {
            g.renderComponentTooltip(font, powerTip, mouseX, mouseY);
            return true;
        }

        if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                mx,
                my
        )) {
            g.renderTooltip(
                    font,
                    Component.literal(
                            formatSpaces(menu.getSyncedEnergy())
                                    + " / "
                                    + formatSpaces(menu.getSyncedMaxEnergy())
                                    + " EU"
                    ),
                    mouseX,
                    mouseY
            );
            return true;
        }

        ClientLevel level = Minecraft.getInstance().level;
        boolean seesSky = level == null
                || (level.dimensionType().hasSkyLight() && level.canSeeSky(menu.getBlockPos().above()));
        long dayTime = level != null ? Math.floorMod(level.getDayTime(), 24_000L) : 6_000L;
        boolean day = dayTime < 12_000L;
        boolean rain = level != null && (level.isRaining() || level.isThundering());

        if (GuiBigSC.isOver(SKY_X, SKY_Y, SKY_W, SKY_H, mx, my)) {
            List<Component> lines = new ArrayList<>(4);
            lines.add(Component.literal(seesSky ? "Небо открыто" : "Небо закрыто блоками")
                    .withStyle(seesSky ? ChatFormatting.GREEN : ChatFormatting.RED));
            lines.add(Component.literal("Время суток: " + (day ? "День (x1)" : "Ночь (x0,5)"))
                    .withStyle(day ? ChatFormatting.GOLD : ChatFormatting.BLUE));
            lines.add(Component.literal("Погода: " + (rain ? "Дождь (x0,5)" : "Ясно (x1)"))
                    .withStyle(rain ? ChatFormatting.AQUA : ChatFormatting.WHITE));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return true;
        }

        if (GuiBigSC.isOver(DAY_X, DAY_Y, DAY_W, DAY_H, mx, my)) {
            long rated = menu.getSyncedRatedOutputEu();
            long nightOut = Math.max(1L, rated / 2L);
            long leftTicks = day ? Math.max(0L, 12_000L - dayTime) : Math.max(0L, 24_000L - dayTime);
            int mins = Math.max(1, (int) ((leftTicks / 20L + 59L) / 60L));
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal("Днём (ясно): " + formatSpaces(rated) + " EU/t").withStyle(ChatFormatting.GOLD),
                            Component.literal("Ночью (ясно): " + formatSpaces(nightOut) + " EU/t").withStyle(ChatFormatting.AQUA),
                            Component.literal((day ? "До заката: ~" : "До рассвета: ~") + mins + " мин").withStyle(ChatFormatting.GRAY)
                    ),
                    mouseX,
                    mouseY
            );
            return true;
        }

        if (GuiBigSC.isOver(SCOPE_X, SCOPE_Y, SCOPE_W, SCOPE_H, mx, my)) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal(
                                    "Выработка: " + formatSpaces(menu.getSyncedLastOutputEu())
                                            + " / " + formatSpaces(menu.getSyncedRatedOutputEu()) + " EU/t"
                            ).withStyle(ChatFormatting.GREEN),
                            Component.literal("Выход: " + menu.getSyncedOutputTier().name()
                                    + " (" + formatSpaces(menu.getSyncedOutputTier().getVoltage()) + " EU/t)")
                                    .withStyle(ChatFormatting.AQUA)
                    ),
                    mouseX,
                    mouseY
            );
            return true;
        }

        return false;
    }

    /**
     * Draws the framed live sky & angled photovoltaic solar panel diorama (70x47).
     */
    private static void drawSkyAndSolarWindow(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            float t,
            GeneratorType type,
            boolean seesSky,
            boolean day,
            boolean rain,
            long dayTime,
            boolean generating
    ) {
        // Outer cyan holographic frame.
        g.fill(x, y, x + w, y + h, 0xFF3A7B96);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF0A1620);

        int ix = x + 2;
        int iy = y + 2;
        int iw = w - 4;
        int ih = h - 4;

        g.enableScissor(ix, iy, ix + iw, iy + ih);
        try {
            if (!seesSky) {
                // Dark obstructed roof & shadowed interior.
                g.fillGradient(ix, iy, ix + iw, iy + ih, 0xFF1A2026, 0xFF0E1318);
                // Stone blocks forming ceiling at top.
                for (int bx = ix; bx < ix + iw; bx += 11) {
                    g.fill(bx, iy, Math.min(ix + iw, bx + 10), iy + 9, 0xFF3D434A);
                    g.fill(bx, iy, Math.min(ix + iw, bx + 10), iy + 1, 0xFF565E68);
                    g.fill(bx, iy + 8, Math.min(ix + iw, bx + 10), iy + 9, 0xFF252A30);
                }
                drawCenteredScaled(g, font, "НЕТ НЕБА", ix + iw / 2, iy + 12, iw - 6, 0.72F, 0xFFFF6868);
            } else {
                // Sky gradient based on day/night & weather.
                int skyTop;
                int skyBot;
                if (day) {
                    skyTop = rain ? 0xFF3E566E : 0xFF4794DB;
                    skyBot = rain ? 0xFF6B8096 : 0xFFAEE0FF;
                } else {
                    skyTop = rain ? 0xFF0A111D : 0xFF09142B;
                    skyBot = rain ? 0xFF1A2434 : 0xFF1D335E;
                }
                g.fillGradient(ix, iy, ix + iw, iy + ih, skyTop, skyBot);

                // Stars at night when clear.
                if (!day && !rain) {
                    int[][] stars = {{8, 5}, {19, 9}, {31, 4}, {44, 11}, {56, 6}, {61, 14}, {13, 16}};
                    for (int i = 0; i < stars.length; i++) {
                        int twinkle = (((int) (t * 0.25F) + i * 3) % 8 == 0) ? 0x88FFFFFF : 0xEEFFFFFF;
                        g.fill(ix + stars[i][0], iy + stars[i][1], ix + stars[i][0] + 1, iy + stars[i][1] + 1, twinkle);
                    }
                }

                // Drifting pixel clouds (darker in rain/night).
                int cloudCol = day ? (rain ? 0xAA8E9EAB : 0xDDFFFFFF) : (rain ? 0x66404F62 : 0x446884AA);
                int drift1 = Math.floorMod((int) (t * 0.14F), iw + 24) - 18;
                int drift2 = Math.floorMod((int) (t * 0.09F) + 38, iw + 24) - 18;
                drawCloud(g, ix + drift1, iy + 5, 16, cloudCol);
                drawCloud(g, ix + drift2, iy + 13, 12, cloudCol);

                // Sun (day) or Moon (night) travelling along an arc across the sky!
                float arc = day ? (dayTime / 12_000.0F) : ((dayTime - 12_000L) / 12_000.0F);
                int bodyX = ix + 8 + Math.round(arc * (iw - 16));
                int bodyY = iy + 17 - (int) Math.round(Math.sin(arc * Math.PI) * 12.0D);

                if (day) {
                    int sunHalo = rain ? 0x33F0E6AA : 0x55FFF4A8;
                    int sunCore = rain ? 0xFFD9CFA0 : 0xFFFFF8B8;
                    int sunRim = rain ? 0xFFB8AE82 : 0xFFFFD84D;
                    // Diagonal warm sunbeams toward the solar panel when clear.
                    if (!rain) {
                        for (int r = -1; r <= 1; r++) {
                            drawSunRay(g, bodyX, bodyY + 2, ix + 24 + r * 9, iy + ih - 10, 0x26FFF29E);
                        }
                    }
                    g.fill(bodyX - 5, bodyY - 5, bodyX + 6, bodyY + 6, sunHalo);
                    g.fill(bodyX - 4, bodyY - 4, bodyX + 5, bodyY + 5, sunRim);
                    g.fill(bodyX - 3, bodyY - 3, bodyX + 4, bodyY + 4, sunCore);
                } else {
                    g.fill(bodyX - 4, bodyY - 4, bodyX + 5, bodyY + 5, 0x33A8C8FF);
                    g.fill(bodyX - 3, bodyY - 3, bodyX + 4, bodyY + 4, 0xFFDCEBFF);
                    g.fill(bodyX - 2, bodyY - 2, bodyX + 1, bodyY + 1, 0xFFB8CCE6);
                }

                // Animated falling rain streaks when raining.
                if (rain) {
                    for (int k = 0; k < 10; k++) {
                        int rx = ix + ((k * 9 + (int) (t * 0.6F)) % iw);
                        int ry = iy + ((k * 7 + (int) (t * 1.9F)) % ih);
                        g.fill(rx, ry, rx + 1, Math.min(iy + ih, ry + 4), 0x779CD0FF);
                    }
                }
            }

            // Tilted riveted photovoltaic solar panel on steel pedestal in lower foreground!
            drawTiltedSolarPanel(g, ix + 7, iy + ih - 21, 44, 19, t, type, seesSky && generating);
        } finally {
            g.disableScissor();
        }
    }

    private static void drawCloud(GuiGraphics g, int x, int y, int w, int col) {
        g.fill(x + 2, y, x + w - 2, y + 3, col);
        g.fill(x, y + 2, x + w, y + 5, col);
    }

    private static void drawSunRay(GuiGraphics g, int x0, int y0, int x1, int y1, int col) {
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= steps; i++) {
            int px = x0 + (x1 - x0) * i / steps;
            int py = y0 + (y1 - y0) * i / steps;
            g.fill(px - 1, py, px + 2, py + 1, col);
        }
    }

    private static void drawTiltedSolarPanel(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            GeneratorType type,
            boolean active
    ) {
        int[] pal = solarPalette(type);
        int cellDark = pal[0];
        int cellMid = pal[1];
        int gridCol = pal[2];

        // Steel pedestal leg at bottom center.
        int pedX = x + w / 2 - 2;
        g.fill(pedX, y + h - 5, pedX + 5, y + h + 2, 0xFF28323B);
        g.fill(pedX + 1, y + h - 5, pedX + 3, y + h + 2, 0xFF6B7887);

        // Perspective tilted parallelogram frame (15 rows tall, slanting slightly right as it goes down).
        int rows = 15;
        int panelW = w - 6;
        int glintPos = active ? Math.floorMod((int) (t * 0.7F), panelW + 20) - 8 : -99;

        for (int row = 0; row < rows; row++) {
            int shift = (row * 6) / rows;
            int rx = x + shift;
            int ry = y + row;

            // Metallic frame outline & inner bevel.
            g.fill(rx, ry, rx + panelW, ry + 1, 0xFF222A33);
            if (row == 0 || row == rows - 1) {
                g.fill(rx + 1, ry, rx + panelW - 1, ry + 1, row == 0 ? 0xFFA6B4C2 : 0xFF47525E);
                continue;
            }
            g.fill(rx + 1, ry, rx + 2, ry + 1, 0xFF8C9AA8);
            g.fill(rx + panelW - 2, ry, rx + panelW - 1, ry + 1, 0xFF47525E);

            // Inner photovoltaic cells.
            int innerL = rx + 2;
            int innerR = rx + panelW - 2;
            boolean hGrid = (row == 5 || row == 10);
            g.fill(innerL, ry, innerR, ry + 1, hGrid ? gridCol : ((row % 2 == 0) ? cellMid : cellDark));

            // 3 vertical silver/colored busbar dividers.
            int innerW = innerR - innerL;
            for (int col = 1; col <= 3; col++) {
                int gx = innerL + (innerW * col) / 4;
                g.fill(gx, ry, gx + 1, ry + 1, gridCol);
            }

            // Soft passing diagonal light glint across cells while generating.
            if (active) {
                int gx = innerL + glintPos - row / 2;
                if (gx >= innerL && gx + 2 < innerR) {
                    g.fill(gx, ry, gx + 2, ry + 1, 0x44FFFFFF);
                }
            }
        }
    }

    /**
     * Returns {cellDark, cellMid, gridAccent} for each of the 5 Silicon Age solar panel tiers.
     */
    private static int[] solarPalette(GeneratorType type) {
        return switch (type) {
            case SOLAR_GAAS -> new int[]{0xFF1E1733, 0xFF2E224C, 0xFF8E6EE0};
            case SOLAR_NANO -> new int[]{0xFF0C2A2E, 0xFF14464C, 0xFF42E8D0};
            case SOLAR_QUANTUM -> new int[]{0xFF280F3E, 0xFF3E185E, 0xFFE068FF};
            case SOLAR_EXO -> new int[]{0xFF1E160A, 0xFF332612, 0xFFFFD050};
            default -> new int[]{0xFF193559, 0xFF234A7A, 0xFF7EB6E8}; // SOLAR_SI
        };
    }

    private static void drawStatusHeader(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            boolean powerOn,
            boolean generating,
            boolean seesSky,
            boolean day,
            boolean rain,
            long energy,
            long capacity
    ) {
        String text;
        int color;
        if (!powerOn) {
            text = "Выключен";
            color = GuiHoloSC.IDLE;
        } else if (!seesSky) {
            text = "Нет неба";
            color = 0xFFFF6868;
        } else if (generating) {
            text = "Работает · " + (day ? "День" : "Ночь") + " · " + (rain ? "Дождь" : "Ясно");
            color = day && !rain ? SCOPE_GREEN : 0xFF7CE0FF;
        } else if (capacity > 0L && energy >= capacity) {
            text = "Буфер полон";
            color = 0xFF7CE0FF;
        } else {
            text = "Ожидание";
            color = GuiHoloSC.LABEL;
        }
        drawCenteredScaled(g, font, text, x + w / 2, y, w, 0.78F, color);
    }

    /**
     * Draws the horizontal copper DC bus from the solar panel into the inverter with golden photon pulses.
     */
    private static void drawCopperDcBus(
            GuiGraphics g,
            int x1,
            int y,
            int x2,
            float t,
            boolean generating,
            boolean standby
    ) {
        if (x2 <= x1 + 2) {
            return;
        }
        g.fill(x1, y, x2, y + 6, 0xFF24160E);
        g.fill(x1, y + 1, x2, y + 5, 0xFF8C5328);
        g.fill(x1, y + 1, x2, y + 2, 0xFFD99552);
        g.fill(x1, y + 2, x2, y + 4, generating ? 0xFFC77D2C : (standby ? 0xFF6B421E : 0xFF3E2614));

        // Copper flange collars.
        g.fill(x1, y - 1, x1 + 2, y + 7, 0xFF9E6030);
        g.fill(x2 - 2, y - 1, x2, y + 7, 0xFF9E6030);

        if (generating) {
            int span = Math.max(1, x2 - x1 - 4);
            for (int k = 0; k < 3; k++) {
                float u = ((t * 0.42F) + k / 3.0F) % 1.0F;
                int px = x1 + 2 + (int) (u * (span - 2));
                g.fill(px - 1, y + 1, px + 3, y + 5, 0x66FFCC44);
                g.fill(px, y + 2, px + 2, y + 4, 0xFFFFF2A6);
            }
        }
    }

    /**
     * Draws the riveted steel-and-copper industrial inverter box (42x27) with LED,
     * vertical heatsink radiator fins, and live green electric sparks while generating.
     */
    private static void drawInverterBox(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean powerOn,
            boolean generating
    ) {
        // Outer dark steel outline & beveled metallic frame.
        g.fill(x, y, x + w, y + h, 0xFF1A2028);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF6E7C8A, 0xFF3E4854);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFFA4B3C2);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, 0xFF8C9BA8);

        // Corner bolts.
        int[][] bolts = {{3, 3}, {w - 5, 3}, {3, h - 5}, {w - 5, h - 5}};
        for (int[] b : bolts) {
            g.fill(x + b[0], y + b[1], x + b[0] + 2, y + b[1] + 2, 0xFF28303A);
            g.fill(x + b[0], y + b[1], x + b[0] + 1, y + b[1] + 1, 0xFFD0DCE8);
        }

        // Inner recessed faceplate.
        g.fill(x + 5, y + 5, x + w - 5, y + h - 5, 0xFF252E38);

        // Left side: status LED + ventilation louvers.
        int ledCol = !powerOn ? 0xFFC43B3B : (generating ? 0xFF5AE66E : 0xFFE6B442);
        g.fill(x + 7, y + 7, x + 13, y + 13, 0xFF131920);
        g.fill(x + 8, y + 8, x + 12, y + 12, ledCol);
        g.fill(x + 9, y + 8, x + 11, y + 10, 0xBBFFFFFF);

        for (int ly = y + 15; ly <= y + 19; ly += 2) {
            g.fill(x + 7, ly, x + 14, ly + 1, 0xFF121820);
        }

        // Center copper bus divider.
        g.fill(x + 16, y + 6, x + 19, y + h - 6, 0xFF9C5E2E);
        g.fill(x + 17, y + 6, x + 18, y + h - 6, 0xFFE3A45A);

        // Right side: vertical steel heatsink radiator fins.
        int finL = x + 21;
        int finR = x + w - 6;
        g.fill(finL - 1, y + 6, finR + 1, y + h - 6, 0xFF141A22);
        for (int fx = finL; fx < finR; fx += 3) {
            g.fill(fx, y + 7, fx + 2, y + h - 7, 0xFF7B8B9A);
            g.fill(fx + 1, y + 7, fx + 2, y + h - 7, 0xFF47525E);
        }

        // Live neon-green electric sparks around inverter edges when generating.
        if (generating) {
            int phase = (int) (t * 0.85F);
            drawSpark(g, x + 10 + (phase * 5) % (w - 18), y - 2, -1, phase);
            drawSpark(g, x + 8 + ((phase * 7 + 5) % (w - 16)), y + h, 1, phase + 2);
            if (phase % 2 == 0) {
                g.fill(x - 2, y + 6 + (phase % 12), x, y + 8 + (phase % 12), 0xAA7BFF9A);
                g.fill(x + w, y + 8 + ((phase * 3) % 10), x + w + 2, y + 10 + ((phase * 3) % 10), 0xAA7BFF9A);
            }
        }
    }

    private static void drawSpark(GuiGraphics g, int x, int y, int dirY, int seed) {
        int dx = (seed % 2 == 0) ? 2 : -2;
        g.fill(x, y, x + 2, y + 1, 0x885AE66E);
        g.fill(x + 1, y + dirY, x + 3, y + dirY + 1, 0xFF7BFF9A);
        g.fill(x + 1 + dx, y + dirY * 2, x + 2 + dx, y + dirY * 2 + 1, 0xEEFFFFFF);
    }

    /**
     * Draws the glowing green power output bus exiting straight toward the right energy gauge.
     */
    private static void drawGreenPowerBus(GuiGraphics g, int x1, int y, int x2, float t, boolean generating) {
        if (x2 <= x1 + 2) {
            return;
        }
        g.fill(x1, y, x2, y + 6, 0xFF152028);
        g.fill(x1, y + 1, x2, y + 5, generating ? 0xFF185832 : 0xFF22313B);
        g.fill(x1, y + 2, x2, y + 4, generating ? 0xFF4BE076 : 0xFF14222B);

        if (generating) {
            g.fill(x1, y - 1, x2, y, 0x335AE66E);
            g.fill(x1, y + 6, x2, y + 7, 0x335AE66E);
            int span = Math.max(1, x2 - x1);
            for (int k = 0; k < 2; k++) {
                float u = ((t * 0.52F) + k * 0.5F) % 1.0F;
                int px = x1 + (int) (u * (span - 3));
                g.fill(px, y + 2, Math.min(x2, px + 4), y + 4, 0xFFD4FFE0);
            }
        }
    }

    /**
     * Draws the bottom-left compact Day/Night timeline card (86x36).
     */
    private static void drawDayNightCard(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            long rated,
            long dayTime,
            boolean day,
            boolean seesSky
    ) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        // Top labels: tiny pixel sun + "День" on left, "Ночь" + tiny crescent moon on right.
        drawMiniSun(g, x + 4, y + 3);
        drawLeftScaled(g, font, "День", x + 11, y + 3, 28, 0.68F, 0xFFFFDC64);

        drawRightScaled(g, font, "Ночь", x + w - 11, y + 3, 28, 0.68F, 0xFF88B0F0);
        drawMiniMoon(g, x + w - 9, y + 3);

        // Day / Night cycle bar with moving white vertical cursor.
        int barX = x + 4;
        int barY = y + 11;
        int barW = w - 8;
        int halfW = barW / 2;

        g.fill(barX, barY, barX + barW, barY + 6, 0xFF04090F);
        // Day half (golden).
        g.fill(barX + 1, barY + 1, barX + halfW, barY + 5, 0xFFE0B43E);
        g.fill(barX + 1, barY + 1, barX + halfW, barY + 2, 0xFFFFE580);
        // Night half (deep twilight blue).
        g.fill(barX + halfW, barY + 1, barX + barW - 1, barY + 5, 0xFF2D4D91);
        g.fill(barX + halfW, barY + 1, barX + barW - 1, barY + 2, 0xFF4772C4);

        // White vertical current-time marker.
        int curX = barX + 1 + Math.round((barW - 3) * (dayTime / 24_000.0F));
        g.fill(curX - 1, barY - 1, curX + 2, barY + 7, 0x6604090F);
        g.fill(curX, barY - 1, curX + 1, barY + 7, 0xFFFFFFFF);

        // Bottom two telemetry lines.
        long nightOut = Math.max(1L, rated / 2L);
        String outLine = "Днём: " + formatSpaces(rated) + " | Ночью: " + formatSpaces(nightOut);
        drawCenteredScaled(g, font, outLine, x + w / 2, y + 19, w - 6, 0.66F, 0xFF7CE0FF);

        String subLine;
        int subCol;
        if (!seesSky) {
            subLine = "Откройте небо сверху";
            subCol = 0xFFFF7878;
        } else {
            long leftTicks = day ? Math.max(0L, 12_000L - dayTime) : Math.max(0L, 24_000L - dayTime);
            int mins = Math.max(1, (int) ((leftTicks / 20L + 59L) / 60L));
            subLine = (day ? "До заката: " : "До рассвета: ") + mins + " мин";
            subCol = 0xFFB8D4E6;
        }
        drawCenteredScaled(g, font, subLine, x + w / 2, y + 27, w - 6, 0.66F, subCol);
    }

    private static void drawMiniSun(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y + 1, x + 4, y + 4, 0xFFFFDC4D);
        g.fill(x + 2, y + 2, x + 3, y + 3, 0xFFFFF8C4);
        g.fill(x + 2, y, x + 3, y + 1, 0xAAFFDC4D);
        g.fill(x + 2, y + 4, x + 3, y + 5, 0xAAFFDC4D);
        g.fill(x, y + 2, x + 1, y + 3, 0xAAFFDC4D);
        g.fill(x + 4, y + 2, x + 5, y + 3, 0xAAFFDC4D);
    }

    private static void drawMiniMoon(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 4, y + 5, 0xFFC8E0FF);
        g.fill(x, y + 1, x + 3, y + 4, 0xFFC8E0FF);
        g.fill(x + 2, y + 1, x + 4, y + 4, PANEL_BG);
    }

    /**
     * Draws the bottom-right vertically centered live green oscilloscope (104x36).
     */
    private static void drawOscilloscope(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean powerOn,
            boolean generating,
            long output,
            long rated
    ) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        int plotX = x + 1;
        int plotY = y + 1;
        int plotW = w - 2;
        int plotH = h - 2; // 34px -> exact center at plotY + 17.
        int midY = plotY + plotH / 2;

        // Crisp oscilloscope grid with centered zero baseline.
        for (int gx = plotX + 12; gx < plotX + plotW - 1; gx += 12) {
            g.fill(gx, plotY, gx + 1, plotY + plotH, SCOPE_GRID);
        }
        g.fill(plotX, midY - 8, plotX + plotW, midY - 7, SCOPE_GRID);
        g.fill(plotX, midY + 8, plotX + plotW, midY + 9, SCOPE_GRID);
        g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_ZERO);

        if (generating) {
            double ratio = Math.clamp(output / (double) Math.max(1L, rated), 0.25D, 1.0D);
            double amp = 3.5D + 7.5D * ratio; // centered symmetrically around midY.
            int prevY = midY;
            for (int px = 0; px < plotW; px++) {
                double phase = px * 0.24D - t * 0.42D;
                double wave = Math.sin(phase) * 0.88D + Math.sin(phase * 2.0D + 0.4D) * 0.12D;
                int wy = Math.clamp(midY + (int) Math.round(wave * amp), plotY + 2, plotY + plotH - 3);

                int top = Math.min(wy, midY);
                int bot = Math.max(wy, midY);
                if (bot > top) {
                    g.fill(plotX + px, top, plotX + px + 1, bot, SCOPE_GLOW);
                }
                int sTop = px == 0 ? wy : Math.min(prevY, wy);
                int sBot = px == 0 ? wy : Math.max(prevY, wy);
                g.fill(plotX + px, sTop, plotX + px + 1, sBot + 1, SCOPE_GREEN);
                prevY = wy;
            }
        } else {
            g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_IDLE);
        }

        // Top-right crisp EU/t badge inside oscilloscope.
        String rateBadge = !powerOn ? "ВЫКЛ" : (generating ? ("+" + formatSpaces(output) + " EU/t") : "0 EU/t");
        int badgeCol = !powerOn ? GuiHoloSC.IDLE : (generating ? SCOPE_GREEN : GuiHoloSC.LABEL);
        int bw = Math.min(plotW - 6, Math.round(font.width(rateBadge) * 0.72F) + 4);
        g.fill(plotX + plotW - bw - 1, plotY + 1, plotX + plotW - 1, plotY + 9, 0xAA06121A);
        drawRightScaled(g, font, rateBadge, plotX + plotW - 3, plotY + 2, plotW - 6, 0.72F, badgeCol);
    }

    private static void drawLeftScaled(
            GuiGraphics g, Font font, String text, int x, int y, int maxWidth, float baseScale, int color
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

    private static void drawRightScaled(
            GuiGraphics g, Font font, String text, int rightX, int y, int maxWidth, float baseScale, int color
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

    private static void drawCenteredScaled(
            GuiGraphics g, Font font, String text, int centerX, int y, int maxWidth, float baseScale, int color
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
