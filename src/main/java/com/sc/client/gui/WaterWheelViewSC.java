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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * Approved Variant 3 UI for Water Wheel (LV, up to 16 EU/t):
 * Engineering hydro power chain inside the holographic display:
 * - Top-left: live cobblestone hydro channel with cascading waterfall, spinning wooden-and-iron
 *   paddle water wheel, white splashes, and speed scaled by the count of flowing sides (0..4).
 * - Top-right: rotating steel shaft with spinning brass gearbox cogwheel & bearing coupling
 *   -> copper-wound hydro-dynamo coil with live neon-green sparks -> glowing green power bus.
 * - Bottom-left: 4-direction flow compass (С/Ю/В/З) with glowing cyan flowing sides & amber
 *   still water + 4 blue step segments ("3 / 4 сторон", "+4 EU/t за поток").
 * - Bottom-right: vertically centered live green oscilloscope (+EU/t).
 * - Bottom bar right: battery charger pocket below the approved Variant 1 energy gauge.
 */
final class WaterWheelViewSC {

    // Top-left live water wheel & hydro channel window.
    static final int WHEEL_X = 12;
    static final int WHEEL_Y = 25;
    static final int WHEEL_W = 70;
    static final int WHEEL_H = 47;

    // Top-right copper hydro-dynamo coil.
    private static final int DYN_X = 126;
    private static final int DYN_Y = 41;
    private static final int DYN_W = 42;
    private static final int DYN_H = 24;

    // Bottom split cards (y = 76..112, h = 36).
    static final int COMP_X = 12;
    static final int COMP_Y = 76;
    static final int COMP_W = 86;
    static final int COMP_H = 36;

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

    // Side order: 0=North(С), 1=South(Ю), 2=East(В), 3=West(З).
    private static final Direction[] HORIZONTAL = {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };
    private static final String[] SIDE_FULL = {"Север", "Юг", "Восток", "Запад"};

    private WaterWheelViewSC() {
    }

    static boolean handles(GeneratorType type) {
        return type != null && type.kind() == GeneratorType.Kind.WATER;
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
        final long energy = menu.getSyncedEnergy();
        final long capacity = menu.getSyncedMaxEnergy();
        final long output = menu.getSyncedLastOutputEu();
        final long rated = menu.getSyncedRatedOutputEu();
        final boolean powerOn = menu.isSyncedPowerOn();
        final boolean running = powerOn && output > 0L;

        final int[] sides = sampleSides(menu.getBlockPos());
        int flowingCount = 0;
        for (int s : sides) {
            if (s == 1) {
                flowingCount++;
            }
        }

        final float energyFrac = fraction(energy, capacity);
        final float animTime = (Util.getMillis() % 3_600_000L) / 50.0F;
        final float spinSpeed = running ? (0.35F + 0.65F * (Math.max(1, flowingCount) / 4.0F)) : 0.0F;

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

        // 2. Top-left: live cobblestone hydro channel & spinning paddle water wheel.
        drawHydroWheelWindow(
                g,
                x + WHEEL_X,
                y + WHEEL_Y,
                WHEEL_W,
                WHEEL_H,
                animTime,
                spinSpeed,
                flowingCount,
                running
        );

        // 3. Top-right: engineering chain (gearbox shaft -> copper hydro-dynamo -> green power bus).
        drawStatusHeader(g, font, x + 86, y + 27, 118, powerOn, running, flowingCount, energy, capacity);
        drawGearboxShaft(g, x + WHEEL_X + WHEEL_W, y + 50, x + DYN_X + 2, animTime, spinSpeed, running);
        drawDynamoCoil(g, x + DYN_X, y + DYN_Y, DYN_W, DYN_H, animTime, running);
        drawGreenPowerBus(
                g,
                x + DYN_X + DYN_W - 1,
                y + 50,
                x + SCMenuLayout.SCREEN_X + SCMenuLayout.SCREEN_W - 2,
                animTime,
                running
        );

        // 4. Bottom-left: 4-side flow compass + 4 blue step segments.
        drawCompassCard(g, font, x + COMP_X, y + COMP_Y, COMP_W, COMP_H, sides, flowingCount);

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
                running,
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

        if (GuiBigSC.isOver(COMP_X, COMP_Y, COMP_W, COMP_H, mx, my)
                || GuiBigSC.isOver(WHEEL_X, WHEEL_Y, WHEEL_W, WHEEL_H, mx, my)) {
            int[] sides = sampleSides(menu.getBlockPos());
            List<Component> lines = new ArrayList<>(6);
            lines.add(Component.literal("Течение воды вокруг колеса").withStyle(ChatFormatting.AQUA));
            for (int i = 0; i < 4; i++) {
                String state = switch (sides[i]) {
                    case 1 -> "Поток (+4 EU/t)";
                    case 2 -> "Стоячая вода (0 EU/t)";
                    default -> "Нет воды (0 EU/t)";
                };
                ChatFormatting fmt = switch (sides[i]) {
                    case 1 -> ChatFormatting.GREEN;
                    case 2 -> ChatFormatting.GOLD;
                    default -> ChatFormatting.GRAY;
                };
                lines.add(Component.literal(SIDE_FULL[i] + ": " + state).withStyle(fmt));
            }
            lines.add(Component.literal("Нужна текущая вода с боков блока").withStyle(ChatFormatting.DARK_AQUA));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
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
     * Samples the 4 horizontal sides around the water wheel block:
     * 0 = no water, 1 = flowing water (+4 EU/t), 2 = still water (0 EU/t).
     */
    private static int[] sampleSides(BlockPos pos) {
        int[] out = new int[4];
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return out;
        }
        for (int i = 0; i < HORIZONTAL.length; i++) {
            BlockPos p = pos.relative(HORIZONTAL[i]);
            FluidState f = level.getFluidState(p);
            if (!f.is(FluidTags.WATER)) {
                out[i] = 0;
            } else if (f.getType() == Fluids.FLOWING_WATER
                    || f.getFlow(level, p).lengthSqr() > 0.0D
                    || level.getFluidState(p.below()).is(FluidTags.WATER)) {
                out[i] = 1;
            } else {
                out[i] = 2;
            }
        }
        return out;
    }

    /**
     * Draws the cobblestone hydro channel with cascading waterfall, spinning wooden-and-iron
     * paddle wheel, white frothy splashes, and right-side drive shaft exit (70x47).
     */
    private static void drawHydroWheelWindow(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            float spinSpeed,
            int flowingCount,
            boolean running
    ) {
        g.fill(x, y, x + w, y + h, 0xFF3A7B96);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF0A1620);

        int ix = x + 2;
        int iy = y + 2;
        int iw = w - 4;
        int ih = h - 4;

        g.enableScissor(ix, iy, ix + iw, iy + ih);
        try {
            // Stone brick backdrop inside hydro turbine pit.
            g.fillGradient(ix, iy, ix + iw, iy + ih, 0xFF283440, 0xFF172028);
            for (int by = iy; by < iy + ih; by += 6) {
                int rowShift = ((by - iy) / 6 % 2) * 5;
                g.fill(ix, by, ix + iw, by + 1, 0xFF1D262F);
                for (int bx = ix + rowShift; bx < ix + iw; bx += 10) {
                    g.fill(bx, by, bx + 1, Math.min(iy + ih, by + 6), 0xFF1D262F);
                }
            }

            // Left stone aqueduct wall & sluice chute (top-left).
            g.fill(ix, iy + 9, ix + 19, iy + ih, 0xFF49525C);
            g.fill(ix, iy + 9, ix + 19, iy + 11, 0xFF7B8694);
            g.fill(ix + 18, iy + 9, ix + 19, iy + ih, 0xFF2A3138);
            // Dark arch recess behind wheel.
            g.fill(ix + 4, iy + 14, ix + 15, iy + ih - 8, 0xFF151C22);

            // Upper water sluice channel feeding from left.
            boolean hasFlow = flowingCount > 0;
            if (hasFlow) {
                g.fill(ix, iy + 4, ix + 22, iy + 9, 0xFF2678C8);
                g.fill(ix, iy + 4, ix + 22, iy + 6, 0xFF56B4F0);
                // Animated current highlights in upper chute.
                int shift = ((int) (t * (running ? 1.1F : 0.4F))) % 8;
                for (int sx = ix + shift; sx < ix + 21; sx += 8) {
                    g.fill(sx, iy + 5, Math.min(ix + 21, sx + 4), iy + 6, 0xAAFFFFFF);
                }
            }

            // Rear mini brass gear & shaft leading out the right side of the window.
            int wheelCx = ix + 31;
            int wheelCy = iy + 24;
            g.fill(wheelCx + 10, wheelCy - 2, ix + iw, wheelCy + 3, 0xFF39434E);
            g.fill(wheelCx + 10, wheelCy - 1, ix + iw, wheelCy + 1, 0xFF8C9CAC);
            drawSpinningGear(g, wheelCx + 18, wheelCy, 6, t * spinSpeed * 0.45F);

            // Lower river stream at bottom of channel.
            int riverY = iy + ih - 8;
            g.fill(ix, riverY, ix + iw, iy + ih, hasFlow ? 0xFF1E63AD : 0xFF163C66);
            g.fill(ix, riverY, ix + iw, riverY + 2, hasFlow ? 0xFF4BA6E8 : 0xFF285C8A);
            if (hasFlow) {
                int rShift = ((int) (t * (running ? 1.2F : 0.4F))) % 10;
                for (int rx = ix + rShift; rx < ix + iw; rx += 10) {
                    g.fill(rx, riverY + 1, Math.min(ix + iw, rx + 4), riverY + 2, 0x99E6F8FF);
                }
            }

            // Spinning wooden-and-iron paddle water wheel!
            drawPaddleWheel(g, wheelCx, wheelCy, 15, t * spinSpeed * 0.35F);

            // Cascading waterfall pouring over the paddles & white splashes below!
            if (hasFlow) {
                int fallShift = ((int) (t * (running ? 1.5F : 0.5F))) % 6;
                for (int fy = iy + 6; fy < riverY + 1; fy++) {
                    float u = (fy - (iy + 6)) / (float) Math.max(1, riverY - (iy + 6));
                    int fx = ix + 19 + (int) Math.round(Math.pow(u, 0.72D) * 19.0D);
                    int fw = 6 + (int) (u * 3.0F);
                    g.fill(fx, fy, fx + fw, fy + 1, 0xAA2B88DB);
                    g.fill(fx + 1, fy, fx + fw - 1, fy + 1, 0xBB66C8FF);
                    if ((fy - fallShift) % 6 == 0) {
                        g.fill(fx + 1, fy, fx + fw - 2, fy + 1, 0xDDECF8FF);
                    }
                }
                // Frothy splashes & flying droplets where waterfall hits the lower stream.
                int splashX = ix + 34;
                g.fill(splashX - 5, riverY - 2, splashX + 8, riverY + 1, 0xCCE8F8FF);
                for (int k = 0; k < 5; k++) {
                    float p = ((t * (running ? 0.25F : 0.08F)) + k * 0.21F) % 1.0F;
                    int dx = splashX - 4 + (k * 3) + (int) Math.round((k - 2) * p * 3.0D);
                    int dy = riverY - 2 - (int) Math.round(Math.sin(p * Math.PI) * 5.0D);
                    g.fill(dx, dy, dx + 2, dy + 1, 0xDDFFFFFF);
                }
            }
        } finally {
            g.disableScissor();
        }
    }

    private static void drawPaddleWheel(GuiGraphics g, int cx, int cy, int r, float angle) {
        // 8 wooden spokes & paddles rotating smoothly by angle.
        for (int i = 0; i < 8; i++) {
            double a = angle + i * (Math.PI / 4.0D);
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            // Spoke from hub to outer rim.
            for (int d = 3; d <= r - 2; d++) {
                int px = cx + (int) Math.round(cos * d);
                int py = cy + (int) Math.round(sin * d);
                g.fill(px, py, px + 1, py + 1, 0xFF8C5A2C);
            }
            // Outer wooden paddle bucket protruding slightly past rim.
            int bx = cx + (int) Math.round(cos * (r + 1));
            int by = cy + (int) Math.round(sin * (r + 1));
            g.fill(bx - 1, by - 1, bx + 2, by + 2, 0xFF5A3518);
            g.fill(bx - 1, by - 1, bx + 1, by + 1, 0xFFB87A3E);
        }

        // Circular iron-banded wooden wheel rim (outer & inner ring).
        for (int deg = 0; deg < 36; deg++) {
            double a = deg * (Math.PI * 2.0D / 36.0D);
            int ox = cx + (int) Math.round(Math.cos(a) * (r - 1));
            int oy = cy + (int) Math.round(Math.sin(a) * (r - 1));
            int ix = cx + (int) Math.round(Math.cos(a) * (r - 3));
            int iy = cy + (int) Math.round(Math.sin(a) * (r - 3));
            g.fill(ox - 1, oy - 1, ox + 1, oy + 1, 0xFF6B7785);
            g.fill(ix, iy, ix + 1, iy + 1, 0xFF9C6634);
        }

        // Central riveted iron axle hub.
        g.fill(cx - 4, cy - 4, cx + 5, cy + 5, 0xFF28303A);
        g.fill(cx - 3, cy - 3, cx + 4, cy + 4, 0xFF6B7887);
        g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFFAAB8C7);
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFF39434E);
    }

    private static void drawSpinningGear(GuiGraphics g, int cx, int cy, int r, float angle) {
        // 8 protruding brass gear teeth.
        for (int i = 0; i < 8; i++) {
            double a = angle + i * (Math.PI / 4.0D);
            int tx = cx + (int) Math.round(Math.cos(a) * (r + 1.5D));
            int ty = cy + (int) Math.round(Math.sin(a) * (r + 1.5D));
            g.fill(tx - 1, ty - 1, tx + 2, ty + 2, 0xFF6E431B);
            g.fill(tx - 1, ty - 1, tx + 1, ty + 1, 0xFFE3A84B);
        }
        // Main brass gear body disc.
        g.fill(cx - r, cy - r + 1, cx + r + 1, cy + r, 0xFF5A3616);
        g.fill(cx - r + 1, cy - r, cx + r, cy + r + 1, 0xFF5A3616);
        g.fill(cx - r + 1, cy - r + 1, cx + r, cy + r, 0xFFC78638);
        g.fill(cx - r + 2, cy - r + 1, cx + r - 1, cy, 0xFFF0BE62);
        // Steel center hub.
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFF39434E);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFA6B6C6);
    }

    /**
     * Draws the horizontal steel drive shaft with large spinning brass gearbox cogwheel
     * and central bearing coupling feeding the copper hydro-dynamo.
     */
    private static void drawGearboxShaft(
            GuiGraphics g,
            int x1,
            int y,
            int x2,
            float t,
            float spinSpeed,
            boolean running
    ) {
        if (x2 <= x1 + 6) {
            return;
        }
        // Horizontal steel axle (6px tall).
        g.fill(x1, y, x2, y + 6, 0xFF1B222A);
        g.fill(x1, y + 1, x2, y + 5, 0xFF5D6A78);
        g.fill(x1, y + 1, x2, y + 2, 0xFF9EB0C2);
        g.fill(x1, y + 4, x2, y + 5, 0xFF39434E);

        if (running) {
            int shift = ((int) (t * spinSpeed * 2.0F)) % 6;
            for (int sx = x1 + 2; sx < x2 - 2; sx += 6) {
                int gy = y + 1 + ((sx + shift) % 3);
                g.fill(sx, gy, Math.min(x2 - 1, sx + 2), gy + 1, 0x88E6F4FF);
            }
        }

        // Large spinning brass gearbox cogwheel at x1 + 14.
        drawSpinningGear(g, x1 + 14, y + 3, 8, -t * spinSpeed * 0.42F);

        // Central steel bearing coupling collar at x2 - 12.
        int coupX = x2 - 12;
        g.fill(coupX - 3, y - 3, coupX + 3, y + 9, 0xFF232B33);
        g.fill(coupX - 2, y - 2, coupX + 2, y + 8, 0xFF6B7887);
        g.fill(coupX - 1, y - 2, coupX + 1, y + 3, 0xFFAEBECE);
    }

    /**
     * Draws the copper-wound hydro-dynamo coil with riveted end flanges and live green sparks.
     */
    private static void drawDynamoCoil(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean running
    ) {
        g.fill(x + 2, y, x + w - 2, y + h, 0xFF1C140E);

        // Left & right copper-and-steel end-flange rings.
        drawDynamoFlange(g, x, y, 7, h);
        drawDynamoFlange(g, x + w - 7, y, 7, h);

        // Dense vertical copper wire windings across core.
        int coreL = x + 7;
        int coreR = x + w - 7;
        int coreT = y + 2;
        int coreB = y + h - 2;
        g.fill(coreL, coreT, coreR, coreB, 0xFF5A3218);

        int pulseBand = running ? (coreL + (((int) (t * 1.1F)) % Math.max(1, coreR - coreL))) : -99;
        for (int wx = coreL; wx < coreR; wx += 2) {
            boolean hot = running && Math.abs(wx - pulseBand) <= 3;
            int wireDark = hot ? 0xFFA85B26 : 0xFF7D431E;
            int wireMid = hot ? 0xFFE69645 : 0xFFC27232;
            int wireHi = hot ? 0xFFFFD885 : 0xFFE6A45A;

            g.fill(wx, coreT, wx + 1, coreB, wireMid);
            g.fill(wx, coreT + 2, wx + 1, coreT + 6, wireHi);
            g.fill(wx, coreB - 4, wx + 1, coreB, wireDark);
            if (wx + 1 < coreR) {
                g.fill(wx + 1, coreT, wx + 2, coreB, 0xFF422310);
            }
        }

        if (running) {
            int phase = (int) (t * 0.85F);
            drawSpark(g, coreL + 2 + (phase * 5) % Math.max(4, coreR - coreL - 8), y - 2, -1, phase);
            drawSpark(g, coreL + 3 + ((phase * 7 + 9) % Math.max(4, coreR - coreL - 8)), y + h, 1, phase + 3);
        }
    }

    private static void drawDynamoFlange(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF231810);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFD99552, 0xFF6B3B1A);
        g.fill(x + 2, y + 2, x + w - 2, y + 5, 0xFFFFD085);
        g.fill(x + 1, y + 6, x + w - 1, y + h - 6, 0xFF535E6B);
        g.fill(x + 2, y + 7, x + w - 2, y + 10, 0xFF94A4B5);
    }

    private static void drawSpark(GuiGraphics g, int x, int y, int dirY, int seed) {
        int dx = (seed % 2 == 0) ? 2 : -2;
        g.fill(x, y, x + 2, y + 1, 0x885AE66E);
        g.fill(x + 1, y + dirY, x + 3, y + dirY + 1, 0xFF7BFF9A);
        g.fill(x + 1 + dx, y + dirY * 2, x + 2 + dx, y + dirY * 2 + 1, 0xEEFFFFFF);
    }

    private static void drawGreenPowerBus(GuiGraphics g, int x1, int y, int x2, float t, boolean running) {
        if (x2 <= x1 + 2) {
            return;
        }
        g.fill(x1, y, x2, y + 6, 0xFF152028);
        g.fill(x1, y + 1, x2, y + 5, running ? 0xFF185832 : 0xFF22313B);
        g.fill(x1, y + 2, x2, y + 4, running ? 0xFF4BE076 : 0xFF14222B);

        if (running) {
            g.fill(x1, y - 1, x2, y, 0x335AE66E);
            g.fill(x1, y + 6, x2, y + 7, 0x335AE66E);
            int span = Math.max(1, x2 - x1);
            for (int k = 0; k < 2; k++) {
                float u = ((t * 0.55F) + k * 0.5F) % 1.0F;
                int px = x1 + (int) (u * (span - 3));
                g.fill(px, y + 2, Math.min(x2, px + 4), y + 4, 0xFFD4FFE0);
            }
        }
    }

    private static void drawStatusHeader(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            boolean powerOn,
            boolean running,
            int flowingCount,
            long energy,
            long capacity
    ) {
        String text;
        int color;
        if (!powerOn) {
            text = "Выключен";
            color = GuiHoloSC.IDLE;
        } else if (running) {
            text = "Работает · " + flowingCount + " / 4 потока";
            color = SCOPE_GREEN;
        } else if (capacity > 0L && energy >= capacity) {
            text = "Буфер полон";
            color = 0xFF7CE0FF;
        } else if (flowingCount == 0) {
            text = "Нет течения воды";
            color = 0xFFFFAE42;
        } else {
            text = "Ожидание";
            color = GuiHoloSC.LABEL;
        }
        drawCenteredScaled(g, font, text, x + w / 2, y, w, 0.78F, color);
    }

    /**
     * Draws the bottom-left 4-side flow compass + 4 blue step segments card (86x36).
     */
    private static void drawCompassCard(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            int[] sides,
            int flowingCount
    ) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        // Mini 4-direction compass on left side of card (center at x+16, y+18).
        int cx = x + 16;
        int cy = y + 18;
        // Center hub square representing the water wheel.
        g.fill(cx - 3, cy - 3, cx + 4, cy + 4, 0xFF283A4A);
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFF7B8C9C);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFF1A2530);

        // 4 directional arms + С / Ю / В / З letters.
        int northCol = sideColor(sides[0]);
        int southCol = sideColor(sides[1]);
        int eastCol = sideColor(sides[2]);
        int westCol = sideColor(sides[3]);

        // Tiny glowing directional ticks.
        g.fill(cx - 1, cy - 6, cx + 2, cy - 4, northCol);
        g.fill(cx - 1, cy + 5, cx + 2, cy + 7, southCol);
        g.fill(cx + 5, cy - 1, cx + 7, cy + 2, eastCol);
        g.fill(cx - 6, cy - 1, cx - 4, cy + 2, westCol);

        drawCenteredScaled(g, font, "С", cx, y + 3, 10, 0.70F, northCol);
        drawCenteredScaled(g, font, "Ю", cx, y + h - 9, 10, 0.70F, southCol);
        drawCenteredScaled(g, font, "В", cx + 11, cy - 3, 10, 0.70F, eastCol);
        drawCenteredScaled(g, font, "З", cx - 10, cy - 3, 10, 0.70F, westCol);

        // Right side of card: 4 chunky blue step segments + telemetry lines.
        int rx = x + 33;
        int rw = w - 37;
        int barY = y + 5;
        g.fill(rx, barY, rx + rw, barY + 7, 0xFF04090F);
        int segGap = 1;
        int segW = (rw - 2 - segGap * 3) / 4;
        for (int i = 0; i < 4; i++) {
            int sx = rx + 1 + i * (segW + segGap);
            boolean lit = i < flowingCount;
            g.fill(sx, barY + 1, sx + segW, barY + 6, lit ? 0xFF47B8F5 : 0xFF162430);
            if (lit) {
                g.fill(sx, barY + 1, sx + segW, barY + 2, 0xFF9EE4FF);
            }
        }

        drawLeftScaled(g, font, flowingCount + " / 4 сторон", rx, y + 16, rw, 0.72F, 0xFFEAF4FC);
        drawLeftScaled(g, font, "+4 EU/t за поток", rx, y + 25, rw, 0.66F, 0xFF7CA5BE);
    }

    private static int sideColor(int state) {
        return switch (state) {
            case 1 -> 0xFF56D4FF; // flowing water
            case 2 -> 0xFFFFAE42; // still water
            default -> 0xFF4A6275; // no water
        };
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
            boolean running,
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

        for (int gx = plotX + 12; gx < plotX + plotW - 1; gx += 12) {
            g.fill(gx, plotY, gx + 1, plotY + plotH, SCOPE_GRID);
        }
        g.fill(plotX, midY - 8, plotX + plotW, midY - 7, SCOPE_GRID);
        g.fill(plotX, midY + 8, plotX + plotW, midY + 9, SCOPE_GRID);
        g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_ZERO);

        if (running) {
            double ratio = Math.clamp(output / (double) Math.max(1L, rated), 0.25D, 1.0D);
            double amp = 3.5D + 7.5D * ratio;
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

        String rateBadge = !powerOn ? "ВЫКЛ" : (running ? ("+" + formatSpaces(output) + " EU/t") : "0 EU/t");
        int badgeCol = !powerOn ? GuiHoloSC.IDLE : (running ? SCOPE_GREEN : GuiHoloSC.LABEL);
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
