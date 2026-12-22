package com.sc.client.gui;

import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyItemSC;
import com.sc.menu.GeneratorMenu;
import com.sc.menu.SCMenuLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Approved Variant 5 UI for Combustion Generator (LV, 32 EU/t):
 * Engineering power-flow chain inside the holographic display:
 * - Left: canonical 1.7.10 full fluid tank gauge (31x70) + 2-click X clear button.
 * - Top chain: copper fuel pipe with amber pulses -> cutaway piston engine with live
 *   piston/rod/crankshaft kinematics & synchronized combustion flash -> rotating drive shaft
 *   with bearing coupling -> copper dynamo coil with green sparks -> glowing green power bus.
 * - Bottom left: "Топливо (EU/мБ)" 3-row table (Дизель 16 / Этанол 12 / Нефть 8) with warm
 *   amber highlight on the active fuel in the tank.
 * - Bottom right: vertically centered live green oscilloscope (+EU/t) + fuel reserve & burn
 *   rate footer ("Запас: 2м 40с · 2.0 мБ/т").
 * - Bottom bar right: battery charger pocket below the approved Variant 1 energy gauge.
 */
final class CombustionGeneratorViewSC {

    // Canonical 1.7.10 tank position (24x70 compact) & 2-click clear button below it.
    static final int TANK_X = 11;
    static final int TANK_Y = 32;
    static final int TANK_W = 24;
    static final int CLEAR_X = 18;
    static final int CLEAR_Y = 103;

    // Top mechanical chain coordinates.
    private static final int ENG_X = 68;
    private static final int ENG_Y = 25;
    private static final int ENG_W = 36;
    private static final int ENG_H = 47;

    private static final int DYN_X = 132;
    private static final int DYN_Y = 44;
    private static final int DYN_W = 40;
    private static final int DYN_H = 24;

    // Bottom instrumentation cards (y = 75..112, h = 37).
    static final int TAB_X = 46;
    static final int TAB_Y = 75;
    static final int TAB_W = 68;
    static final int TAB_H = 37;

    static final int SCOPE_X = 117;
    static final int SCOPE_Y = 75;
    static final int SCOPE_W = 88;
    static final int SCOPE_H = 37;

    private static final int FRAME_CYAN = 0xFF28586E;
    private static final int PANEL_BG = 0xFF07131C;
    private static final int DIVIDER_COL = 0xFF1A3C4E;
    private static final int AMBER_BG = 0xFF4B3516;
    private static final int AMBER_BORDER = 0xFFC88C32;
    private static final int AMBER_BAR = 0xFFF2B649;
    private static final int CYAN_BAR = 0xFF4CA8CC;
    private static final int SCOPE_GREEN = 0xFF5AE66E;
    private static final int SCOPE_GLOW = 0x4C5AE66E;
    private static final int SCOPE_GRID = 0xFF0E2532;
    private static final int SCOPE_ZERO = 0xFF1A3F50;
    private static final int SCOPE_IDLE = 0xFF2A4554;

    private static final String[] FUEL_LABELS = {"Дизель", "Этанол", "Нефть"};
    private static final int[] FUEL_EU_PER_MB = {16, 12, 8};

    private CombustionGeneratorViewSC() {
    }

    static void renderBg(
            GuiGraphics g, Font font, GeneratorMenu menu,
            GuiPowerSC powerWidget, GuiBigSC.ClearArmState clearArm,
            Component title, int x, int y, int mouseX, int mouseY
    ) {
        long energy = menu.getSyncedEnergy();
        long capacity = menu.getSyncedMaxEnergy();
        long output = menu.getSyncedLastOutputEu();
        long rated = menu.getSyncedRatedOutputEu();
        boolean powerOn = menu.isSyncedPowerOn();
        boolean working = powerOn && output > 0L;
        FluidStack fuel = menu.getSyncedFuelTankA();
        float t = (Util.getMillis() % 3_600_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedOutputTier());
        GuiHoloSC.screen(g, x + SCMenuLayout.SCREEN_X, y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(g, x + SCMenuLayout.SCREEN_X + 2, y + SCMenuLayout.SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4, SCMenuLayout.SCREEN_H - 4);

        drawCenteredScaled(g, font, fuel.isEmpty() ? "Топливо" : fuel.getHoverName().getString(),
                x + TANK_X + 12, y + 24, 34, 0.72F, 0xFFE6F4FC);
        GuiTankGaugeSC.drawCompact(g, x + TANK_X, y + TANK_Y, 24, GuiTankGaugeSC.HEIGHT,
                fuel, menu.getSyncedTankCapacity(), false);
        if (!fuel.isEmpty()) {
            GuiBigSC.drawClearButton(g, x + CLEAR_X, y + CLEAR_Y, clearArm.isArmed(0),
                    GuiBigSC.isOverClear(CLEAR_X, CLEAR_Y, mouseX - x, mouseY - y));
        }

        // Straight copper fuel feed from tank right wall (x+35) directly into the 2.5D engine pipe inlet (x+68, y+57).
        int pipeX1 = x + TANK_X + 24;
        int pipeX2 = x + 70;
        int pipeY = y + 57;
        drawPipeSegmentH(g, pipeX1, pipeX2, pipeY, !fuel.isEmpty());
        g.fill(pipeX1, pipeY - 1, pipeX1 + 2, pipeY + 6, 0xFF8C5328);
        g.fill(pipeX1, pipeY, pipeX1 + 1, pipeY + 2, 0xFFE3A45A);
        if (working) {
            int span = Math.max(4, pipeX2 - pipeX1 - 4);
            for (int i = 0; i < 3; i++) {
                int px = pipeX1 + 2 + (int) (((t * 1.4F + i * (span / 3.0F)) % span));
                g.fill(px, pipeY + 2, px + 2, pipeY + 3, 0xFFFFD86A);
            }
        }
        // Layer 1: animated piston, connecting rod, rotating crankshaft & combustion flash behind the 2.5D housing cutaway.
        drawAnimatedEngineInternals(g, x + 68, y + 25, t, working);
        // Layer 2: 2.5D riveted engine housing, copper manifold, shaft & dynamo coil.
        Gui25DSceneSC.draw(g, "combustion", 240, 112,
                x + 68, y + 25, 103, 48, working, powerOn);
        // Layer 3: rotating sheen streaks along the horizontal steel drive shaft while running.
        if (working) {
            int shaftY = y + 57;
            int offset = ((int) (t * 2.0F)) % 6;
            for (int sx = x + 112 + offset; sx < x + 134; sx += 6) {
                g.fill(sx, shaftY, sx + 2, shaftY + 1, 0xCCFFFFFF);
                g.fill(sx + 1, shaftY + 2, sx + 3, shaftY + 3, 0x88354555);
            }
        }

        int endX = x + SCMenuLayout.SCREEN_X + SCMenuLayout.SCREEN_W - 2;
        drawGreenPowerBus(g, x + 170, y + 54, endX, t, working);
        if (working) {
            Gui25DSceneSC.drawSparks(g, x + 151, y + 55, 14, 10, t, SCOPE_GREEN, 5);
            Gui25DSceneSC.drawFlowPackets(g, x + 172, endX, y + 56, t, SCOPE_GREEN, 3);
        }

        drawStatusHeader(g, font, x + 108, y + 27, 96,
                powerOn, working, output, energy, capacity, fuel);
        drawFuelTable(g, font, x + TAB_X, y + TAB_Y, TAB_W, TAB_H, activeFuelRow(fuel));
        drawScopeAndReserve(g, font, x + SCOPE_X, y + SCOPE_Y, SCOPE_W, SCOPE_H,
                t, powerOn, working, output, rated, fuel, menu.getSyncedFuelPercent());

        ItemStack battery = menu.getSlot(2).getItem();
        IEnergyItemSC item = battery.isEmpty() ? null : battery.getCapability(SCCapabilities.EU_ITEM);
        long charge = item == null ? 0L : item.getEnergy(battery);
        long maxCharge = item == null ? 0L : item.getMaxEnergy(battery);
        GuiBatterySlotSC.draw(g, x, y, battery, charge, maxCharge, true,
                powerOn && energy > 0L && maxCharge > 0L && charge < maxCharge);

        GuiEnergyGaugeSC.draw(g, x + SCMenuLayout.GAUGE_X, y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, fraction(energy, capacity));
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

        // Right energy gauge tooltip.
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

        // Canonical fuel tank tooltip.
        if (GuiBigSC.isOver(TANK_X, TANK_Y, TANK_W, GuiTankGaugeSC.HEIGHT, mx, my)) {
            FluidStack fluid = menu.getSyncedFuelTankA();
            List<Component> lines = new ArrayList<>(4);
            lines.add(Component.literal("Топливный бак").withStyle(ChatFormatting.WHITE));
            if (fluid.isEmpty()) {
                lines.add(Component.literal("Пусто").withStyle(ChatFormatting.GRAY));
            } else {
                lines.add(fluid.getHoverName().copy().withStyle(ChatFormatting.GOLD));
            }
            lines.add(Component.literal(
                    formatSpaces(fluid.getAmount())
                            + " / "
                            + formatSpaces(menu.getSyncedTankCapacity())
                            + " мБ"
            ).withStyle(ChatFormatting.AQUA));
            if (!fluid.isEmpty()) {
                lines.add(Component.literal("Shift + ЛКМ или X — слить бак").withStyle(ChatFormatting.RED));
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return true;
        }

        // Clear button tooltip.
        if (!menu.getSyncedFuelTankA().isEmpty()
                && GuiBigSC.isOverClear(CLEAR_X, CLEAR_Y, mx, my)) {
            g.renderTooltip(
                    font,
                    Component.literal("Нажмите дважды, чтобы слить топливо"),
                    mouseX,
                    mouseY
            );
            return true;
        }

        // Fuel table tooltip.
        if (GuiBigSC.isOver(TAB_X, TAB_Y, TAB_W, TAB_H, mx, my)) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal("Эффективность жидкого топлива").withStyle(ChatFormatting.GOLD),
                            Component.literal("Дизель: 16 EU/мБ (2.0 мБ/т)").withStyle(ChatFormatting.GREEN),
                            Component.literal("Этанол: 12 EU/мБ (2.7 мБ/т)").withStyle(ChatFormatting.AQUA),
                            Component.literal("Нефть: 8 EU/мБ (4.0 мБ/т)").withStyle(ChatFormatting.GRAY)
                    ),
                    mouseX,
                    mouseY
            );
            return true;
        }

        // Oscilloscope tooltip.
        if (GuiBigSC.isOver(SCOPE_X, SCOPE_Y, SCOPE_W, SCOPE_H, mx, my)) {
            FluidStack fuel = menu.getSyncedFuelTankA();
            double rateMb = burnRateMbPerTick(fuel, menu.getSyncedFuelPercent());
            List<Component> lines = new ArrayList<>(3);
            lines.add(Component.literal(
                    "Выработка: " + formatSpaces(menu.getSyncedLastOutputEu())
                            + " / " + formatSpaces(menu.getSyncedRatedOutputEu()) + " EU/t"
            ).withStyle(ChatFormatting.GREEN));
            if (!fuel.isEmpty() && rateMb > 0.0D) {
                double secs = fuel.getAmount() / rateMb / 20.0D;
                lines.add(Component.literal(
                        "Расход: " + String.format(Locale.ROOT, "%.1f", rateMb) + " мБ/т"
                ).withStyle(ChatFormatting.AQUA));
                lines.add(Component.literal("Запас: " + formatTimeShort(secs)).withStyle(ChatFormatting.GOLD));
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return true;
        }

        return false;
    }

    static boolean mouseClicked(
            GeneratorMenu menu,
            GuiBigSC.ClearArmState clearArm,
            double mx,
            double my,
            int button,
            boolean shiftDown,
            java.util.function.IntConsumer sendButton
    ) {
        if (button != 0) {
            return false;
        }
        FluidStack fuel = menu.getSyncedFuelTankA();
        if (!fuel.isEmpty() && GuiBigSC.isOverClear(CLEAR_X, CLEAR_Y, mx, my)) {
            if (clearArm.click(0)) {
                sendButton.accept(GeneratorMenu.BTN_CLEAR_TANK_BASE);
            }
            return true;
        }
        if (GuiBigSC.isOver(TANK_X, TANK_Y, TANK_W, GuiTankGaugeSC.HEIGHT, mx, my)) {
            if (shiftDown && !fuel.isEmpty()) {
                sendButton.accept(GeneratorMenu.BTN_CLEAR_TANK_BASE);
            }
            return true;
        }
        return false;
    }

    /**
     * Draws an L-shaped copper fuel conduit from the tank right edge up into the engine head,
     * with glowing amber fuel pulses flowing toward the cylinder while running.
     */
    private static void drawCopperFuelPipe(
            GuiGraphics g,
            int x1,
            int y1,
            int x2,
            int y2,
            float t,
            boolean running,
            boolean hasFuel
    ) {
        int elbowX = x1 + 11;
        // Horizontal lower segment (x1 .. elbowX+2, y1..y1+5).
        drawPipeSegmentH(g, x1, elbowX + 2, y1, hasFuel);
        // Vertical riser segment (elbowX-2 .. elbowX+3, y2..y1+5).
        drawPipeSegmentV(g, elbowX - 2, y2, y1 + 5, hasFuel);
        // Horizontal upper segment (elbowX .. x2, y2..y2+5).
        drawPipeSegmentH(g, elbowX, x2, y2, hasFuel);

        // Copper flange couplings at both ends.
        g.fill(x1, y1 - 1, x1 + 2, y1 + 6, 0xFF8C5328);
        g.fill(x1, y1, x1 + 1, y1 + 2, 0xFFE3A45A);
        g.fill(x2 - 2, y2 - 1, x2, y2 + 6, 0xFF8C5328);
        g.fill(x2 - 2, y2, x2 - 1, y2 + 2, 0xFFE3A45A);

        // Animated glowing amber fuel droplets moving along the path (lower -> up -> upper).
        if (running) {
            int len1 = Math.max(1, elbowX - x1);
            int len2 = Math.max(1, y1 - y2);
            int len3 = Math.max(1, x2 - elbowX);
            int totalLen = len1 + len2 + len3;
            for (int k = 0; k < 3; k++) {
                float u = ((t * 0.35F) + k / 3.0F) % 1.0F;
                int d = (int) (u * totalLen);
                int px;
                int py;
                if (d < len1) {
                    px = x1 + d;
                    py = y1 + 2;
                } else if (d < len1 + len2) {
                    px = elbowX;
                    py = y1 - (d - len1) + 2;
                } else {
                    px = elbowX + (d - len1 - len2);
                    py = y2 + 2;
                }
                g.fill(px - 1, py - 1, px + 2, py + 2, 0x88FFAD33);
                g.fill(px, py, px + 1, py + 1, 0xFFFFEE99);
            }
        }
    }

    private static void drawAnimatedEngineInternals(
            GuiGraphics g, int dx, int dy, float t, boolean running
    ) {
        // Exact bounds matching combustion_on/off.png cutaway (57..80 upper, 54..83 lower, y=30..105 at scale 48/112)
        int cylL = dx + 23;
        int cylR = dx + 36;
        int cylT = dy + 12;
        int crkL = dx + 22;
        int crkR = dx + 37;
        int crkB = dy + 46;
        int cx = dx + 29;

        // Recessed dark cylinder & crankcase backdrop
        g.fill(cylL, cylT, cylR, dy + 28, 0xFF0A1118);
        g.fill(crkL, dy + 28, crkR, crkB, 0xFF0A1118);
        g.fill(cylL + 1, cylT, cylL + 2, crkB - 1, 0xFF14212D);

        double angle = running ? (t * 0.55D) : 0.45D;
        int crankCy = dy + 38;
        double crankR = 3.6D;
        int pinX = cx + (int) Math.round(Math.cos(angle) * crankR);
        int pinY = crankCy + (int) Math.round(Math.sin(angle) * crankR);

        double stroke01 = 0.5D + 0.5D * Math.sin(angle); // 0 = TDC, 1 = BDC
        int pistonTop = cylT + 3 + (int) Math.round(stroke01 * 6.0D);
        int pistonH = 7;
        int pistonBot = pistonTop + pistonH;

        // Synchronized orange-white combustion flash near TDC while running
        if (running) {
            double flash = Math.max(0.0D, 1.0D - stroke01 * 1.45D);
            int chamberH = Math.max(0, pistonTop - cylT);
            if (flash > 0.08D && chamberH > 0) {
                int outer = flash > 0.55D ? 0xFFE84A18 : 0xAA9E3010;
                int mid = flash > 0.45D ? 0xFFFFA826 : 0xCCCF7418;
                g.fill(cylL + 1, cylT, cylR - 1, pistonTop, outer);
                g.fill(cylL + 2, cylT, cylR - 2, pistonTop, mid);
                if (flash > 0.35D) {
                    int cw = Math.max(2, (int) Math.round(4.0D * flash));
                    g.fill(cx - cw, cylT, cx + cw, Math.min(pistonTop, cylT + 4), 0xFFFFF4A8);
                    g.fill(cx - 1, cylT, cx + 2, Math.min(pistonTop, cylT + 3), 0xFFFFFFFF);
                }
            }
        }

        // Rotating crankshaft counterweight
        int cwX = cx - (int) Math.round(Math.cos(angle) * 2.5D);
        int cwY = crankCy - (int) Math.round(Math.sin(angle) * 2.5D);
        g.fill(cwX - 3, cwY - 2, cwX + 4, cwY + 3, 0xFF47525E);
        g.fill(cwX - 2, cwY - 1, cwX + 3, cwY + 2, 0xFF748394);

        // Articulated steel connecting rod
        drawPixelRod(g, cx, pistonBot - 2, pinX, pinY, 0xFF98A6B6, 0xFF4D5866);

        // Crank axle & crankpin
        g.fill(cx - 2, crankCy - 2, cx + 3, crankCy + 3, 0xFF2B333C);
        g.fill(cx - 1, crankCy - 1, cx + 2, crankCy + 2, 0xFF9EABB8);
        g.fill(pinX - 1, pinY - 1, pinX + 2, pinY + 2, 0xFFD8E4F0);

        // Moving steel piston with twin compression rings
        g.fill(cylL + 1, pistonTop, cylR - 1, pistonBot, 0xFF7D8A98);
        g.fill(cylL + 2, pistonTop, cylR - 2, pistonTop + 1, 0xFFD0DDE8);
        g.fill(cylL + 1, pistonTop + 2, cylR - 1, pistonTop + 3, 0xFF39424C);
        g.fill(cylL + 1, pistonTop + 4, cylR - 1, pistonTop + 5, 0xFF39424C);
        g.fill(cx - 1, pistonBot - 2, cx + 2, pistonBot - 1, 0xFFC0CEDC);
    }

    private static void drawPipeSegmentH(GuiGraphics g, int x1, int x2, int y, boolean hasFuel) {
        g.fill(x1, y, x2, y + 5, 0xFF28180E);
        g.fill(x1, y + 1, x2, y + 4, 0xFF9C5E30);
        g.fill(x1, y + 1, x2, y + 2, 0xFFD99552);
        g.fill(x1, y + 2, x2, y + 3, hasFuel ? 0xFFCF8A2E : 0xFF5A371E);
    }

    private static void drawPipeSegmentV(GuiGraphics g, int x, int yTop, int yBot, boolean hasFuel) {
        g.fill(x, yTop, x + 5, yBot, 0xFF28180E);
        g.fill(x + 1, yTop, x + 4, yBot, 0xFF9C5E30);
        g.fill(x + 1, yTop, x + 2, yBot, 0xFFD99552);
        g.fill(x + 2, yTop, x + 3, yBot, hasFuel ? 0xFFCF8A2E : 0xFF5A371E);
    }

    /**
     * Draws a detailed cutaway piston internal combustion engine (36x47):
     * - Brass cylinder head with twin angled valves & central fuel injector
     * - Finned cast-iron cylinder cutaway showing moving steel piston & combustion flash
     * - Lower crankcase with rotating crankshaft counterweight & articulated connecting rod
     */
    private static void drawPistonEngine(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            float t,
            boolean running
    ) {
        int cx = x + w / 2;

        // 1. Twin angled valve springs / spark coils on top (y .. y+5).
        g.fill(cx - 10, y + 1, cx - 7, y + 6, 0xFF5A6573);
        g.fill(cx - 9, y, cx - 8, y + 5, 0xFFA4B2C2);
        g.fill(cx + 7, y + 1, cx + 10, y + 6, 0xFF5A6573);
        g.fill(cx + 8, y, cx + 9, y + 5, 0xFFA4B2C2);

        // Central brass fuel injector pin.
        g.fill(cx - 2, y, cx + 2, y + 8, 0xFF8C5A24);
        g.fill(cx - 1, y, cx + 1, y + 8, 0xFFE3B052);

        // 2. Brass cylinder head block (y+5 .. y+11).
        g.fill(x + 4, y + 5, x + w - 4, y + 11, 0xFF241B12);
        g.fillGradient(x + 5, y + 6, x + w - 5, y + 10, 0xFFD99D44, 0xFF8A5822);
        g.fill(x + 6, y + 6, x + w - 6, y + 7, 0xFFFFD885);

        // 3. Cast-iron finned cylinder housing (y+11 .. y+30).
        int cylT = y + 11;
        int cylB = y + 30;
        g.fill(x + 5, cylT, x + w - 5, cylB, 0xFF1A2027);
        g.fill(x + 6, cylT, x + w - 6, cylB, 0xFF49535E);
        // Horizontal cooling fins protruding left & right.
        for (int fy = cylT + 1; fy < cylB - 1; fy += 3) {
            g.fill(x + 2, fy, x + 6, fy + 2, 0xFF6B7785);
            g.fill(x + 2, fy + 1, x + 6, fy + 2, 0xFF2D353E);
            g.fill(x + w - 6, fy, x + w - 2, fy + 2, 0xFF5A6673);
            g.fill(x + w - 6, fy + 1, x + w - 2, fy + 2, 0xFF2D353E);
        }

        // 4. Lower riveted crankcase housing (y+30 .. y+h).
        int caseT = cylB;
        int caseB = y + h;
        g.fill(x + 4, caseT, x + w - 4, caseB, 0xFF1A1E24);
        g.fillGradient(x + 5, caseT, x + w - 5, caseB - 1, 0xFF6F482D, 0xFF3E291C);
        g.fill(x + 6, caseT, x + w - 6, caseB - 2, 0xFF262D35);

        // Recessed cutaway window inside cylinder + crankcase.
        int winL = x + 9;
        int winR = x + w - 9;
        int winT = cylT + 1;
        int winB = caseB - 3;
        g.fill(winL, winT, winR, winB, 0xFF0A1118);
        g.fill(winL + 1, winT, winL + 2, winB, 0xFF121D27);

        // 5. Real piston-crank kinematics.
        double angle = running ? (t * 0.55D) : 0.45D;
        // Crank center inside lower crankcase.
        int crankCx = cx;
        int crankCy = caseB - 9;
        double crankR = 4.5D;
        int pinX = crankCx + (int) Math.round(Math.cos(angle) * crankR);
        int pinY = crankCy + (int) Math.round(Math.sin(angle) * crankR);

        // Piston top Y oscillates between winT+4 (TDC) and winT+11 (BDC).
        double stroke01 = 0.5D + 0.5D * Math.sin(angle); // 0 = top dead center, 1 = bottom dead center
        int pistonTop = winT + 4 + (int) Math.round(stroke01 * 6.0D);
        int pistonH = 8;
        int pistonBot = pistonTop + pistonH;

        // 6. Synchronized diesel combustion flash in upper chamber (strongest near TDC when running).
        if (running) {
            double flashIntensity = Math.max(0.0D, 1.0D - stroke01 * 1.45D);
            int chamberH = Math.max(0, pistonTop - winT);
            if (flashIntensity > 0.08D && chamberH > 0) {
                int glowOuter = flashIntensity > 0.55D ? 0xFFE84A18 : 0xAA9E3010;
                int glowMid = flashIntensity > 0.45D ? 0xFFFFA826 : 0xCCCF7418;
                g.fill(winL + 1, winT, winR - 1, pistonTop, glowOuter);
                g.fill(winL + 2, winT, winR - 2, pistonTop, glowMid);
                if (flashIntensity > 0.35D) {
                    int coreW = Math.max(2, (int) Math.round(5.0D * flashIntensity));
                    g.fill(cx - coreW, winT, cx + coreW, Math.min(pistonTop, winT + 4), 0xFFFFF4A8);
                    g.fill(cx - 1, winT, cx + 2, Math.min(pistonTop, winT + 3), 0xFFFFFFFF);
                }
            }
        }

        // 7. Crankshaft counterweight disc & main hub.
        int cwX = crankCx - (int) Math.round(Math.cos(angle) * 3.0D);
        int cwY = crankCy - (int) Math.round(Math.sin(angle) * 3.0D);
        g.fill(cwX - 4, cwY - 3, cwX + 4, cwY + 3, 0xFF47525E);
        g.fill(cwX - 3, cwY - 2, cwX + 3, cwY + 2, 0xFF6B7887);

        // Articulated steel connecting rod from piston wrist pin to crankpin.
        drawPixelRod(g, cx, pistonBot - 2, pinX, pinY, 0xFF8C99A8, 0xFF4D5866);

        // Crank center axle & crankpin.
        g.fill(crankCx - 2, crankCy - 2, crankCx + 3, crankCy + 3, 0xFF2B333C);
        g.fill(crankCx - 1, crankCy - 1, crankCx + 2, crankCy + 2, 0xFF9EABB8);
        g.fill(pinX - 1, pinY - 1, pinX + 2, pinY + 2, 0xFFD0DCE8);

        // 8. Steel piston crown & dual compression rings.
        g.fill(winL + 1, pistonTop, winR - 1, pistonBot, 0xFF7B8794);
        g.fill(winL + 2, pistonTop, winR - 2, pistonTop + 1, 0xFFC5D2DF);
        // Two dark compression ring grooves.
        g.fill(winL + 1, pistonTop + 2, winR - 1, pistonTop + 3, 0xFF39424C);
        g.fill(winL + 1, pistonTop + 4, winR - 1, pistonTop + 5, 0xFF39424C);
        // Wrist pin in center of piston skirt.
        g.fill(cx - 2, pistonBot - 3, cx + 2, pistonBot - 1, 0xFF47525E);
        g.fill(cx - 1, pistonBot - 2, cx + 1, pistonBot - 1, 0xFFB8C6D4);

        // Crankcase corner rivets.
        g.fill(x + 6, caseB - 3, x + 7, caseB - 2, 0xFFD6A870);
        g.fill(x + w - 7, caseB - 3, x + w - 6, caseB - 2, 0xFFD6A870);
    }

    private static void drawPixelRod(GuiGraphics g, int x0, int y0, int x1, int y1, int hi, int sh) {
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= steps; i++) {
            int px = x0 + (x1 - x0) * i / steps;
            int py = y0 + (y1 - y0) * i / steps;
            g.fill(px - 1, py, px + 2, py + 1, sh);
            g.fill(px, py, px + 1, py + 1, hi);
        }
    }

    /**
     * Draws the horizontal steel drive shaft with central bearing coupling between engine & dynamo.
     */
    private static void drawDriveShaft(GuiGraphics g, int x1, int y, int x2, float t, boolean running) {
        if (x2 <= x1 + 4) {
            return;
        }
        // Main horizontal steel axle (6px tall).
        g.fill(x1, y, x2, y + 6, 0xFF1B222A);
        g.fill(x1, y + 1, x2, y + 5, 0xFF5D6A78);
        g.fill(x1, y + 1, x2, y + 2, 0xFF9EB0C2);
        g.fill(x1, y + 4, x2, y + 5, 0xFF39434E);

        // Rotating metallic glint stripes when running.
        if (running) {
            int shift = ((int) (t * 1.4F)) % 6;
            for (int sx = x1 + 2; sx < x2 - 2; sx += 6) {
                int gy = y + 1 + ((sx + shift) % 3);
                g.fill(sx, gy, Math.min(x2 - 1, sx + 2), gy + 1, 0x88E6F4FF);
            }
        }

        // Left flange on engine exit & central bearing coupling collar.
        g.fill(x1, y - 2, x1 + 3, y + 8, 0xFF39434E);
        g.fill(x1 + 1, y - 1, x1 + 2, y + 7, 0xFF94A4B5);

        int midX = (x1 + x2) / 2;
        g.fill(midX - 3, y - 3, midX + 3, y + 9, 0xFF232B33);
        g.fill(midX - 2, y - 2, midX + 2, y + 8, 0xFF6B7887);
        g.fill(midX - 1, y - 2, midX + 1, y + 3, 0xFFAEBECE);
    }

    /**
     * Draws the copper-wound dynamo generator coil with riveted end rings and live neon-green
     * induction sparks arching along the top and bottom edges while generating.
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
        // Dark silhouette border.
        g.fill(x + 2, y, x + w - 2, y + h, 0xFF1C140E);

        // Left & right copper-and-steel end-flange rings (7px wide each).
        drawDynamoFlange(g, x, y, 7, h);
        drawDynamoFlange(g, x + w - 7, y, 7, h);

        // Dense vertical copper wire windings across the core (x+7 .. x+w-7).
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

        // Top & bottom neon-green induction sparks when running!
        if (running) {
            int phase = (int) (t * 0.85F);
            drawDynamoSpark(g, coreL + 2 + (phase * 5) % Math.max(4, coreR - coreL - 8), y - 2, true, phase);
            drawDynamoSpark(g, coreL + 3 + ((phase * 7 + 9) % Math.max(4, coreR - coreL - 8)), y + h, false, phase + 3);
            if (phase % 3 != 0) {
                drawDynamoSpark(g, coreL + 4 + ((phase * 11 + 4) % Math.max(4, coreR - coreL - 8)), y - 1, true, phase + 7);
            }
        }
    }

    private static void drawDynamoFlange(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF231810);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFD99552, 0xFF6B3B1A);
        g.fill(x + 2, y + 2, x + w - 2, y + 5, 0xFFFFD085);
        // Steel collar trim.
        g.fill(x + 1, y + 6, x + w - 1, y + h - 6, 0xFF535E6B);
        g.fill(x + 2, y + 7, x + w - 2, y + 10, 0xFF94A4B5);
    }

    private static void drawDynamoSpark(GuiGraphics g, int x, int y, boolean top, int seed) {
        int dir = top ? -1 : 1;
        int dx = (seed % 2 == 0) ? 2 : -2;
        g.fill(x, y, x + 2, y + 1, 0x885AE66E);
        g.fill(x + 1, y + dir, x + 3, y + dir + 1, 0xFF7BFF9A);
        g.fill(x + 1 + dx, y + dir * 2, x + 2 + dx, y + dir * 2 + 1, 0xEEFFFFFF);
    }

    /**
     * Draws the green power output bus exiting from the dynamo straight to the right edge of the display.
     */
    private static void drawGreenPowerBus(GuiGraphics g, int x1, int y, int x2, float t, boolean running) {
        if (x2 <= x1 + 2) {
            return;
        }
        g.fill(x1, y, x2, y + 6, 0xFF152028);
        g.fill(x1, y + 1, x2, y + 5, running ? 0xFF185832 : 0xFF22313B);
        g.fill(x1, y + 2, x2, y + 4, running ? 0xFF4BE076 : 0xFF14222B);

        if (running) {
            // Soft outer neon-green aura & travelling bright pulses toward the energy gauge.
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
            long output,
            long energy,
            long capacity,
            FluidStack fuel
    ) {
        String text;
        int color;
        if (!powerOn) {
            text = "Выключен";
            color = GuiHoloSC.IDLE;
        } else if (running) {
            text = "Работает · " + formatSpaces(output) + " EU/t";
            color = SCOPE_GREEN;
        } else if (capacity > 0L && energy >= capacity) {
            text = "Буфер полон";
            color = 0xFF7CE0FF;
        } else if (fuel.isEmpty()) {
            text = "Нет топлива";
            color = AMBER_BAR;
        } else {
            text = "Ожидание";
            color = GuiHoloSC.LABEL;
        }
        drawCenteredScaled(g, font, text, x + w / 2, y, w, 0.80F, color);
    }

    /**
     * Draws the compact 3-row liquid fuel efficiency table ("Топливо (EU/мБ)").
     */
    private static void drawFuelTable(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            int activeRow
    ) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        drawCenteredScaled(g, font, "Топливо (EU/мБ)", x + w / 2, y + 2, w - 4, 0.66F, 0xFF8CC4DC);
        g.fill(x + 2, y + 9, x + w - 2, y + 10, DIVIDER_COL);

        int maxVal = FUEL_EU_PER_MB[0];
        for (int i = 0; i < FUEL_LABELS.length; i++) {
            int ry = y + 11 + i * 8;
            boolean active = i == activeRow;
            if (active) {
                g.fill(x + 1, ry, x + w - 1, ry + 8, AMBER_BORDER);
                g.fill(x + 2, ry + 1, x + w - 2, ry + 7, AMBER_BG);
            }

            int txtCol = active ? 0xFFFFE59E : 0xFFA2C4D8;
            drawLeftScaled(g, font, FUEL_LABELS[i], x + 3, ry + 1, 27, 0.66F, txtCol);

            // Compact efficiency comparison bar in the middle.
            int barX = x + 31;
            int barW = 22;
            int barY = ry + 3;
            g.fill(barX, barY, barX + barW, barY + 2, 0xFF0A1B26);
            int fillW = Math.max(2, Math.round(barW * (FUEL_EU_PER_MB[i] / (float) maxVal)));
            g.fill(barX, barY, barX + fillW, barY + 2, active ? AMBER_BAR : CYAN_BAR);

            String valStr = Integer.toString(FUEL_EU_PER_MB[i]);
            drawRightScaled(g, font, valStr, x + w - 3, ry + 1, 13, 0.66F, active ? 0xFFFFE59E : 0xFF7FA6BC);
        }
    }

    /**
     * Draws the bottom-right oscilloscope (vertically centered wave!) + reserve & burn rate footer.
     */
    private static void drawScopeAndReserve(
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
            long rated,
            FluidStack fuel,
            int fuelPct
    ) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);

        // Upper oscilloscope well: y+1 .. y+25 (24px = 4 grid cells of 6px -> exact vertical center at midY).
        int plotX = x + 1;
        int plotY = y + 1;
        int plotW = w - 2;
        int plotH = 24;
        int midY = plotY + plotH / 2;

        for (int gx = plotX + 12; gx < plotX + plotW - 1; gx += 12) {
            g.fill(gx, plotY, gx + 1, plotY + plotH, SCOPE_GRID);
        }
        g.fill(plotX, plotY + 6, plotX + plotW, plotY + 7, SCOPE_GRID);
        g.fill(plotX, plotY + 18, plotX + plotW, plotY + 19, SCOPE_GRID);
        g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_ZERO);

        if (running) {
            double ratio = Math.clamp(output / (double) Math.max(1L, rated), 0.35D, 1.0D);
            double amp = 4.0D + 4.5D * ratio; // centered around midY in [-8.5 .. +8.5] px.
            int prevY = midY;
            for (int px = 0; px < plotW; px++) {
                double phase = px * 0.27D - t * 0.45D;
                double wave = Math.sin(phase) * 0.85D + Math.sin(phase * 2.0D + 0.5D) * 0.15D;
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
            // Flat calm centerline when OFF or idle.
            g.fill(plotX, midY, plotX + plotW, midY + 1, SCOPE_IDLE);
        }

        // Crisp top-right live EU/t badge inside oscilloscope.
        String rateBadge = !powerOn ? "ВЫКЛ" : (running ? ("+" + formatSpaces(output) + " EU/t") : "0 EU/t");
        int badgeCol = !powerOn ? GuiHoloSC.IDLE : (running ? SCOPE_GREEN : GuiHoloSC.LABEL);
        int bw = Math.min(plotW - 4, Math.round(font.width(rateBadge) * 0.68F) + 4);
        g.fill(plotX + plotW - bw - 1, plotY + 1, plotX + plotW - 1, plotY + 8, 0xAA06121A);
        drawRightScaled(g, font, rateBadge, plotX + plotW - 3, plotY + 2, plotW - 6, 0.68F, badgeCol);

        // Divider + bottom footer line ("Запас: 2м 40с · 2.0 мБ/т").
        int footY = y + 26;
        g.fill(x + 1, footY, x + w - 1, footY + 1, DIVIDER_COL);

        double rateMb = burnRateMbPerTick(fuel, fuelPct);
        String footText;
        int footCol;
        if (fuel.isEmpty() || rateMb <= 0.0D) {
            footText = "Бак пуст · залейте топливо";
            footCol = GuiHoloSC.IDLE;
        } else {
            double secs = fuel.getAmount() / rateMb / 20.0D;
            footText = "Запас: " + formatTimeShort(secs)
                    + " · " + String.format(Locale.ROOT, "%.1f", rateMb) + " мБ/т";
            footCol = 0xFFEAF4FC;
        }
        drawCenteredScaled(g, font, footText, x + w / 2, footY + 3, w - 6, 0.66F, footCol);
    }

    private static int activeFuelRow(FluidStack fuel) {
        if (fuel == null || fuel.isEmpty()) {
            return -1;
        }
        String path = BuiltInRegistries.FLUID.getKey(fuel.getFluid()).getPath();
        if (path.contains("ethanol")) {
            return 1;
        }
        if (path.equals("crude_oil")) {
            return 2;
        }
        return BlockEntityGeneratorSC.combustionEuPerMb(fuel) > 0 ? 0 : -1;
    }

    private static double burnRateMbPerTick(FluidStack fuel, int fuelPct) {
        int euPerMb = BlockEntityGeneratorSC.combustionEuPerMb(fuel);
        if (euPerMb <= 0) {
            return 0.0D;
        }
        return (32.0D / euPerMb) * (Math.max(1, fuelPct) / 100.0D);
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
}
