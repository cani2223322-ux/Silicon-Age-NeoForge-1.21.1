package com.sc.client.gui;

import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Approved Variant 1 GUI for Electric Furnace (LV, 4 EU/t):
 * Faithful evolution of 1.7.10 GuiMachineSC + GuiFurnaceSceneSC:
 * - Left holographic column: 1 input slot (22, 30) -> animated warm orange-gold segmented arrow
 *   with live status & percent beside it -> 1 output slot (22, 89).
 * - Right holographic panel: riveted industrial muffle furnace cutaway with firebrick lining,
 *   four glowing helical heating coils (top, bottom, left, right), ceramic hearth, glowing hot
 *   ingot with rising heat shimmer, telemetry ("4 EU/t | 5.0с | Вход LV"), XP counter with glowing
 *   pixel XP orb ("Опыт: 24 (ур. 3)"), and full-width clickable "Забрать опыт" button.
 * - Right sidebar: approved Variant 1 energy gauge + power/redstone switches, with the battery
 *   slot pocket directly underneath in the lower steel bar.
 */
final class ElectricFurnaceViewSC {

    static final int SLOT_IN = 0;
    static final int SLOT_OUT = 3;
    static final int SLOT_BATTERY = 6;

    private static final int DIVIDER_X = 76;
    private static final int ARROW_CX = 30;
    private static final int ARROW_Y = 50;

    private static final int STATUS_X = 41;
    private static final int STATUS_W = 33;
    private static final int STATUS_Y = 57;
    private static final int PCT_Y = 67;

    private static final int RIGHT_X = 82;
    private static final int RIGHT_END = 203;
    private static final int RIGHT_W = RIGHT_END - RIGHT_X;

    private static final int CHAMBER_X = 96;
    private static final int CHAMBER_Y = 24;
    private static final int CHAMBER_W = 92;
    private static final int CHAMBER_H = 51;

    private static final int METRICS_Y = 78;
    private static final int XP_Y = 88;
    private static final int ORB_CX = 196;
    private static final int ORB_CY = 92;

    static final int BTN_XP_X = 83;
    static final int BTN_XP_Y = 99;
    static final int BTN_XP_W = 119;
    static final int BTN_XP_H = 12;

    private static final int STEEL_DARK = 0xFF1F262F;
    private static final int STEEL_SHADOW = 0xFF343D48;
    private static final int STEEL_MID = 0xFF56616E;
    private static final int STEEL_FACE = 0xFF6E7A88;
    private static final int STEEL_LIGHT = 0xFF9AA6B4;
    private static final int STEEL_HIGHLIGHT = 0xFFC4CED8;

    private ElectricFurnaceViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.ELECTRIC_FURNACE;
    }

    static void renderBg(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            Component title,
            int x,
            int y,
            int mouseX,
            int mouseY
    ) {
        final int screenX = x + SCMenuLayout.SCREEN_X;
        final int screenY = y + SCMenuLayout.SCREEN_Y;
        final int screenBottom = screenY + SCMenuLayout.SCREEN_H;

        final boolean powerOn = menu.isSyncedPowerOn();
        final boolean working = powerOn && menu.isSyncedWorking();
        final int totalTicks = Math.max(1, menu.getSyncedTotalTicks());
        final int progTicks = Math.clamp(menu.getSyncedProgressTicks(), 0, totalTicks);
        final float progress = menu.getSyncedTotalTicks() > 0
                ? Math.clamp((float) progTicks / totalTicks, 0.0F, 1.0F)
                : 0.0F;
        final boolean hasInput = menu.getSlot(SLOT_IN).hasItem();
        final boolean hasOutput = menu.getSlot(SLOT_OUT).hasItem();
        final float storedXp = menu.getSyncedStoredXp();
        final int xpPoints = (int) Math.floor(storedXp);

        final float animTime = (Util.getMillis() % 1_000_000L) / 50.0F;
        final double relMouseX = mouseX - x;
        final double relMouseY = mouseY - y;

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedInputTier());

        GuiHoloSC.screen(g, screenX, screenY, SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(
                g,
                screenX + 2,
                screenY + 2,
                SCMenuLayout.SCREEN_W - 4,
                SCMenuLayout.SCREEN_H - 4
        );

        // Left column: 1 input slot (0) and 1 output slot (3), strictly matching 1.7.10.
        Slot inSlot = menu.getSlot(SLOT_IN);
        Slot outSlot = menu.getSlot(SLOT_OUT);
        GuiHoloSC.slot(g, x + inSlot.x, y + inSlot.y, inSlot.hasItem());
        GuiHoloSC.slot(g, x + outSlot.x, y + outSlot.y, outSlot.hasItem());

        // Warm orange-amber segmented vertical arrow + status & percent beside it.
        drawSmeltingArrow(g, x + ARROW_CX, y + ARROW_Y, progress, working, powerOn, animTime);
        drawLeftStatus(g, font, x, y, progress, working, powerOn, hasInput, menu.getSyncedEnergy());

        // Glowing cyan vertical divider.
        drawVerticalDivider(g, x + DIVIDER_X, screenY + 5, screenBottom - 5);

        // Right upper panel: cutaway riveted muffle furnace with glowing coils & hot ingot.
        drawMuffleChamber(
                g,
                x + CHAMBER_X,
                y + CHAMBER_Y,
                CHAMBER_W,
                CHAMBER_H,
                animTime,
                working,
                powerOn,
                hasInput || hasOutput
        );

        // Right telemetry line ("4 EU/t | 5.0с | Вход LV" or overvoltage warning).
        drawMetricsLine(g, font, menu, powerWidget, x, y, working, totalTicks);

        // Experience readout + glowing green XP orb.
        drawXpRow(g, font, x, y, xpPoints, animTime);

        // Full-width clickable "Забрать опыт" button.
        boolean xpHover = GuiBigSC.isOver(
                BTN_XP_X, BTN_XP_Y, BTN_XP_W, BTN_XP_H, relMouseX, relMouseY
        );
        drawTakeXpButton(g, font, x + BTN_XP_X, y + BTN_XP_Y, BTN_XP_W, BTN_XP_H, xpPoints >= 1, xpHover);

        // Approved Variant 1 right sidebar energy gauge + power/redstone buttons.
        float energyFrac = MachineScreenSupportSC.fraction(
                menu.getSyncedEnergy(), menu.getSyncedMaxEnergy()
        );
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

        // Battery discharge pocket directly below the right energy gauge (1.7.10 GuiBatterySlotSC).
        drawBatteryPocket(g, menu, x, y, powerOn);
    }

    static boolean mouseClicked(
            MachineMenu menu,
            double mouseX,
            double mouseY,
            int button,
            int leftPos,
            int topPos
    ) {
        if (button != 0) {
            return false;
        }
        double mx = mouseX - leftPos;
        double my = mouseY - topPos;
        if (GuiBigSC.isOver(BTN_XP_X, BTN_XP_Y, BTN_XP_W, BTN_XP_H, mx, my)) {
            if (menu.getSyncedStoredXp() >= 1.0F) {
                SCNetwork.sendButtonClick(
                        menu.containerId,
                        menu.getBlockPos(),
                        MachineMenu.BTN_TAKE_XP,
                        0
                );
            }
            return true;
        }
        return false;
    }

    static boolean renderTooltip(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            Slot hoveredSlot,
            int leftPos,
            int topPos,
            int mouseX,
            int mouseY
    ) {
        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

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
            float pct = MachineScreenSupportSC.fraction(
                    menu.getSyncedEnergy(), menu.getSyncedMaxEnergy()
            );
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal("Энергия").withStyle(ChatFormatting.AQUA));
            tip.add(Component.literal(
                    String.format(Locale.ROOT, "%,d / %,d EU",
                            menu.getSyncedEnergy(), menu.getSyncedMaxEnergy())
            ).withStyle(ChatFormatting.WHITE));
            tip.add(Component.literal("Заряд: " + Math.round(pct * 100.0F) + "%")
                    .withStyle(ChatFormatting.GRAY));
            tip.add(Component.literal(
                    "Вход: " + menu.getSyncedInputTier().name()
                            + " (до " + menu.getSyncedInputTier().getVoltage() + " EU/t)"
            ).withStyle(ChatFormatting.DARK_AQUA));
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return true;
        }

        // Take XP button & XP row tooltip.
        if (GuiBigSC.isOver(BTN_XP_X, XP_Y, BTN_XP_W, (BTN_XP_Y + BTN_XP_H) - XP_Y, mx, my)) {
            int xpPoints = (int) Math.floor(menu.getSyncedStoredXp());
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal("Накопленный опыт").withStyle(ChatFormatting.GREEN));
            if (xpPoints > 0) {
                tip.add(Component.literal(
                        xpPoints + " XP (ур. " + xpLevel(xpPoints) + ")"
                ).withStyle(ChatFormatting.WHITE));
                tip.add(Component.literal("Нажмите, чтобы забрать весь опыт")
                        .withStyle(ChatFormatting.GRAY));
            } else {
                tip.add(Component.literal("Опыт копится при переплавке предметов")
                        .withStyle(ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return true;
        }

        // Muffle chamber tooltip.
        if (GuiBigSC.isOver(CHAMBER_X, CHAMBER_Y, CHAMBER_W, CHAMBER_H, mx, my)) {
            int total = Math.max(1, menu.getSyncedTotalTicks());
            int prog = Math.clamp(menu.getSyncedProgressTicks(), 0, total);
            int pct = Math.round(100.0F * prog / total);
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal("Муфельная электропечь").withStyle(ChatFormatting.GOLD));
            if (menu.isSyncedWorking()) {
                double remSec = Math.max(0, total - prog) / 20.0D;
                tip.add(Component.literal(
                        String.format(Locale.ROOT, "Плавка: %d%% (осталось %.1f с)", pct, remSec)
                ).withStyle(ChatFormatting.WHITE));
            } else {
                tip.add(Component.literal(
                        menu.isSyncedPowerOn() ? "Ожидание сырья для переплавки" : "Печь выключена"
                ).withStyle(ChatFormatting.GRAY));
            }
            tip.add(Component.literal("Расход: " + menu.getSyncedEffectiveEuPerTick() + " EU/t")
                    .withStyle(ChatFormatting.YELLOW));
            tip.add(Component.literal(
                    String.format(Locale.ROOT, "Цикл плавки: %.1f с", total / 20.0D)
            ).withStyle(ChatFormatting.AQUA));
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return true;
        }

        // Empty slot hints (input, output, battery).
        if (hoveredSlot != null && !hoveredSlot.hasItem()) {
            if (hoveredSlot.index == SLOT_IN) {
                g.renderComponentTooltip(
                        font,
                        List.of(
                                Component.literal("Вход плавки").withStyle(ChatFormatting.AQUA),
                                Component.literal("Руды, пыль, песок, еда и сырьё")
                                        .withStyle(ChatFormatting.GRAY)
                        ),
                        mouseX,
                        mouseY
                );
                return true;
            }
            if (hoveredSlot.index == SLOT_OUT) {
                g.renderComponentTooltip(
                        font,
                        List.of(
                                Component.literal("Выход плавки").withStyle(ChatFormatting.AQUA),
                                Component.literal("Готовые слитки и обожжённые предметы")
                                        .withStyle(ChatFormatting.GRAY)
                        ),
                        mouseX,
                        mouseY
                );
                return true;
            }
            if (hoveredSlot.index == SLOT_BATTERY) {
                g.renderComponentTooltip(
                        font,
                        List.of(
                                Component.literal("Батарея питания").withStyle(ChatFormatting.AQUA),
                                Component.literal("Разряжает энергоячейку в буфер печи")
                                        .withStyle(ChatFormatting.GRAY)
                        ),
                        mouseX,
                        mouseY
                );
                return true;
            }
        }

        return false;
    }

    private static void drawVerticalDivider(GuiGraphics g, int dx, int topY, int bottomY) {
        if (bottomY - topY <= 6) return;
        g.fill(dx, topY, dx + 1, topY + 5, 0x263CAADC);
        g.fill(dx, topY + 5, dx + 1, bottomY - 5, 0x883CAADC);
        g.fill(dx, bottomY - 5, dx + 1, bottomY, 0x263CAADC);
        g.fill(dx - 1, topY + 12, dx, bottomY - 12, 0x166EE6FF);
        g.fill(dx + 1, topY + 12, dx + 2, bottomY - 12, 0x166EE6FF);
    }

    private static void drawSmeltingArrow(
            GuiGraphics g,
            int cx,
            int topY,
            float progress,
            boolean working,
            boolean powerOn,
            float animTime
    ) {
        final int segCount = 7;
        final int segW = 8;
        final int segH = 2;
        final int step = 4;

        float pulsePos = working ? (animTime * 0.25F) % (segCount + 2.5F) : -10.0F;
        int litSegments = working
                ? Math.max(1, Math.min(segCount, (int) Math.ceil(progress * segCount)))
                : 0;

        for (int i = 0; i < segCount; i++) {
            int sy = topY + i * step;
            boolean filled = working && i < litSegments;
            boolean pulsed = working && Math.abs(pulsePos - i) < 0.85F;

            int col;
            if (!powerOn) {
                col = 0xFF1F2730;
            } else if (pulsed) {
                col = 0xFFFFEE96;
            } else if (filled) {
                col = (i % 2 == 0) ? 0xFFFFA82E : 0xFFFF8A1E;
            } else if (working) {
                col = 0xFF5A3318;
            } else {
                col = 0xFF3A281D;
            }

            if (filled || pulsed) {
                g.fill(cx - segW / 2 - 1, sy - 1, cx + segW / 2 + 1, sy + segH + 1, 0x24FF9A28);
            }
            g.fill(cx - segW / 2, sy, cx + segW / 2, sy + segH, col);
        }

        // Triangular warm orange arrowhead below the shaft.
        int headY = topY + segCount * step;
        boolean headLit = working && (progress > 0.72F || pulsePos >= segCount - 0.6F);
        int headCol = !powerOn
                ? 0xFF1F2730
                : (headLit ? 0xFFFFB840 : (working ? 0xFF7A411A : 0xFF422C1E));
        int headHi = !powerOn ? 0xFF28323D : (headLit ? 0xFFFFF0A0 : 0xFF8E4D20);

        if (headLit) {
            g.fill(cx - 7, headY - 1, cx + 7, headY + 4, 0x20FFA030);
        }

        int[] halfWidths = {6, 5, 4, 3, 2, 1};
        for (int r = 0; r < halfWidths.length; r++) {
            int hw = halfWidths[r];
            g.fill(cx - hw, headY + r, cx + hw, headY + r + 1, r == 0 ? headHi : headCol);
        }
    }

    private static void drawLeftStatus(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            float progress,
            boolean working,
            boolean powerOn,
            boolean hasInput,
            long energy
    ) {
        final String status;
        final int statusCol;
        if (!powerOn) {
            status = "ВЫКЛ";
            statusCol = GuiHoloSC.BAD;
        } else if (working) {
            status = "Плавка";
            statusCol = GuiHoloSC.OK;
        } else if (hasInput && energy <= 0L) {
            status = "Нет EU";
            statusCol = GuiHoloSC.WARN;
        } else {
            status = "Ждёт";
            statusCol = GuiHoloSC.IDLE;
        }

        TextFitSC.draw(g, font, status, x + STATUS_X, y + STATUS_Y, STATUS_W, statusCol);
        String pct = Math.round(progress * 100.0F) + "%";
        TextFitSC.draw(
                g,
                font,
                pct,
                x + STATUS_X,
                y + PCT_Y,
                STATUS_W,
                working ? 0xFFFFC460 : GuiHoloSC.LABEL
        );
    }

    private static void drawMuffleChamber(
            GuiGraphics g,
            int fx,
            int fy,
            int fw,
            int fh,
            float animTime,
            boolean working,
            boolean powerOn,
            boolean showIngot
    ) {
        // Slanted top hood of the steel muffle furnace (rows 0..4).
        for (int r = 0; r < 5; r++) {
            int inset = 4 - r;
            int col = r == 0 ? STEEL_LIGHT : (r == 4 ? STEEL_SHADOW : STEEL_MID);
            g.fill(fx + inset, fy + r, fx + fw - inset, fy + r + 1, col);
            if (r > 0 && r < 4) {
                g.fill(fx + inset + 1, fy + r, fx + fw - inset - 1, fy + r + 1, STEEL_FACE);
            }
        }

        // Main riveted steel body frame (rows 5..fh).
        int bodyT = fy + 5;
        int bodyB = fy + fh;
        g.fill(fx, bodyT, fx + fw, bodyB, STEEL_DARK);
        g.fill(fx + 1, bodyT + 1, fx + fw - 1, bodyB - 1, STEEL_FACE);
        g.fill(fx + 1, bodyT + 1, fx + fw - 1, bodyT + 2, STEEL_LIGHT);
        g.fill(fx + 1, bodyT + 1, fx + 2, bodyB - 1, STEEL_LIGHT);
        g.fill(fx + 1, bodyB - 2, fx + fw - 1, bodyB - 1, STEEL_SHADOW);
        g.fill(fx + fw - 2, bodyT + 1, fx + fw - 1, bodyB - 1, STEEL_SHADOW);

        // Rivets around the furnace casing.
        drawRivet(g, fx + 3, bodyT + 2);
        drawRivet(g, fx + fw - 5, bodyT + 2);
        drawRivet(g, fx + fw / 2 - 1, bodyT + 2);
        drawRivet(g, fx + 3, bodyB - 4);
        drawRivet(g, fx + fw - 5, bodyB - 4);
        drawRivet(g, fx + 3, (bodyT + bodyB) / 2);
        drawRivet(g, fx + fw - 5, (bodyT + bodyB) / 2);

        // Recessed firebrick muffle chamber interior.
        int ix = fx + 6;
        int iy = bodyT + 4;
        int iw = fw - 12;
        int ih = (bodyB - 4) - iy;
        g.fill(ix - 1, iy - 1, ix + iw + 1, iy + ih + 1, 0xFF14181E);

        int brickBase = working ? 0xFF421C14 : (powerOn ? 0xFF2B1814 : 0xFF1B1618);
        int brickLight = working ? 0xFF5A271B : (powerOn ? 0xFF39211B : 0xFF251F22);
        int mortar = working ? 0xFF28100B : 0xFF130D0E;
        g.fill(ix, iy, ix + iw, iy + ih, mortar);

        // Firebrick masonry courses.
        int brickH = 4;
        int brickW = 9;
        for (int row = 0, by = iy + 1; by < iy + ih - 1; row++, by += brickH + 1) {
            int rowEnd = Math.min(iy + ih - 1, by + brickH);
            int offset = (row & 1) == 0 ? 0 : brickW / 2;
            for (int bx = ix + 1 - offset; bx < ix + iw - 1; bx += brickW + 1) {
                int x0 = Math.max(ix + 1, bx);
                int x1 = Math.min(ix + iw - 1, bx + brickW);
                if (x1 <= x0) continue;
                g.fill(x0, by, x1, rowEnd, brickBase);
                g.fill(x0, by, x1, by + 1, brickLight);
            }
        }

        // Warm interior thermal glow wash when actively smelting.
        if (working) {
            float pulse = 0.08F * (float) Math.sin(animTime * 0.45D);
            int alpha = Math.clamp(Math.round((0.28F + pulse) * 255.0F), 40, 95);
            g.fill(ix + 1, iy + 1, ix + iw - 1, iy + ih - 1, (alpha << 24) | 0xFF5E14);
        }

        // ---- Four helical heating coils (top, bottom, left, right) ----
        float baseHeat = working ? 0.86F : (powerOn ? 0.18F : 0.0F);
        drawHorizontalCoil(g, ix + 8, iy + 2, iw - 16, animTime, baseHeat, working);
        drawHorizontalCoil(g, ix + 8, iy + ih - 6, iw - 16, animTime + 2.0F, baseHeat, working);
        drawVerticalCoil(g, ix + 2, iy + 7, ih - 14, animTime + 1.0F, baseHeat, working);
        drawVerticalCoil(g, ix + iw - 6, iy + 7, ih - 14, animTime + 3.0F, baseHeat, working);

        // ---- Ceramic hearth plate inside the chamber ----
        int hearthL = ix + 12;
        int hearthR = ix + iw - 12;
        int hearthY = iy + ih - 12;
        g.fill(hearthL, hearthY, hearthR, hearthY + 5, working ? 0xFF74422C : 0xFF3E3A3C);
        g.fill(hearthL + 1, hearthY, hearthR - 1, hearthY + 2, working ? 0xFFB87854 : 0xFF625E62);
        g.fill(hearthL + 2, hearthY, hearthR - 2, hearthY + 1, working ? 0xFFE2A678 : 0xFF7A767C);

        // ---- Glowing metal ingot resting on the ceramic hearth ----
        if (working || showIngot) {
            int cx = ix + iw / 2;
            int ingW = 24;
            int ingH = 9;
            int ingX = cx - ingW / 2;
            int ingY = hearthY - ingH + 1;

            if (working) {
                // Soft warm halo around the red-hot ingot
                g.fill(ingX - 4, ingY - 3, ingX + ingW + 4, ingY + ingH + 2, 0x34FF9A28);
                g.fill(ingX - 2, ingY - 1, ingX + ingW + 2, ingY + ingH + 1, 0x38FFD060);

                // Ingot body (white-hot top -> golden-orange front -> deep orange base)
                g.fill(ingX, ingY + 3, ingX + ingW, ingY + ingH, 0xFFD94A10);
                g.fill(ingX + 1, ingY + 2, ingX + ingW - 1, ingY + ingH - 1, 0xFFFF8820);
                g.fill(ingX + 2, ingY + 1, ingX + ingW - 2, ingY + 4, 0xFFFFD054);
                g.fill(ingX + 4, ingY, ingX + ingW - 4, ingY + 2, 0xFFFFF4B2);
                g.fill(ingX + 6, ingY + 1, ingX + ingW - 8, ingY + 2, 0xFFFFFFFF);

                // Rising heat shimmer wisps & tiny embers above the hot ingot
                for (int i = 0; i < 4; i++) {
                    int rise = (int) ((animTime * 0.9F + i * 3.7F) % 11.0F);
                    int sx = ingX + 4 + i * 5 + (int) Math.round(Math.sin(animTime * 0.35D + i) * 1.2D);
                    int sy = ingY - 1 - rise;
                    if (sy > iy + 5) {
                        int col = rise < 5 ? 0xCCFFDA76 : 0x80FF9A3C;
                        g.fill(sx, sy, sx + 1, sy + 2, col);
                    }
                }
            } else {
                // Cool silver-steel ingot resting on the hearth
                g.fill(ingX, ingY + 3, ingX + ingW, ingY + ingH, 0xFF4C5560);
                g.fill(ingX + 1, ingY + 2, ingX + ingW - 1, ingY + ingH - 1, 0xFF7B8592);
                g.fill(ingX + 2, ingY + 1, ingX + ingW - 2, ingY + 4, 0xFFAAB4C0);
                g.fill(ingX + 4, ingY, ingX + ingW - 4, ingY + 2, 0xFFD2DCE6);
            }
        }
    }

    private static void drawHorizontalCoil(
            GuiGraphics g,
            int x,
            int y,
            int w,
            float animTime,
            float baseHeat,
            boolean working
    ) {
        if (working) {
            g.fill(x - 1, y - 1, x + w + 1, y + 5, 0x26FF7818);
        }
        int step = 6;
        for (int dx = 0; dx + 4 <= w; dx += step) {
            float flick = working ? 0.08F * (float) Math.sin(animTime * 0.65D + dx * 0.35D) : 0.0F;
            int outer = coilColor(baseHeat + flick, false);
            int core = coilColor(baseHeat + flick, true);

            // Sinusoidal loop arch: left leg -> bottom/top bend -> right leg
            g.fill(x + dx, y, x + dx + 2, y + 3, outer);
            g.fill(x + dx + 1, y + 2, x + dx + 4, y + 4, outer);
            g.fill(x + dx + 3, y, x + dx + 5, y + 3, outer);
            if (working) {
                g.fill(x + dx + 1, y + 1, x + dx + 2, y + 3, core);
                g.fill(x + dx + 2, y + 2, x + dx + 3, y + 3, core);
            }
        }
    }

    private static void drawVerticalCoil(
            GuiGraphics g,
            int x,
            int y,
            int h,
            float animTime,
            float baseHeat,
            boolean working
    ) {
        if (working) {
            g.fill(x - 1, y - 1, x + 5, y + h + 1, 0x26FF7818);
        }
        int step = 6;
        for (int dy = 0; dy + 4 <= h; dy += step) {
            float flick = working ? 0.08F * (float) Math.sin(animTime * 0.65D + dy * 0.35D) : 0.0F;
            int outer = coilColor(baseHeat + flick, false);
            int core = coilColor(baseHeat + flick, true);

            g.fill(x, y + dy, x + 3, y + dy + 2, outer);
            g.fill(x + 2, y + dy + 1, x + 4, y + dy + 4, outer);
            g.fill(x, y + dy + 3, x + 3, y + dy + 5, outer);
            if (working) {
                g.fill(x + 1, y + dy + 1, x + 3, y + dy + 2, core);
                g.fill(x + 2, y + dy + 2, x + 3, y + dy + 3, core);
            }
        }
    }

    private static int coilColor(float heat, boolean core) {
        if (heat <= 0.02F) {
            return core ? 0xFF5A636E : 0xFF3A414A;
        }
        float h = Math.clamp(heat, 0.0F, 1.0F);
        if (core && h > 0.65F) {
            return 0xFFFFEE96;
        }
        int r, gr, b;
        if (h < 0.5F) {
            float k = h / 0.5F;
            r = 85 + (int) (170 * k);
            gr = 26 + (int) (96 * k);
            b = 18;
        } else {
            float k = (h - 0.5F) / 0.5F;
            r = 255;
            gr = 122 + (int) (108 * k);
            b = 18 + (int) (140 * k);
        }
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    private static void drawRivet(GuiGraphics g, int rx, int ry) {
        g.fill(rx, ry, rx + 2, ry + 2, STEEL_SHADOW);
        g.fill(rx, ry, rx + 1, ry + 1, STEEL_HIGHLIGHT);
    }

    private static void drawMetricsLine(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            int x,
            int y,
            boolean working,
            int totalTicks
    ) {
        int rx = x + RIGHT_X;
        Tier line = menu.getSyncedLineTier();
        boolean overvoltage = !menu.acceptsSyncedAnyVoltage()
                && line != null
                && line.ordinal() > menu.getSyncedInputTier().ordinal();
        if (overvoltage) {
            powerWidget.drawOvervoltageWarning(g, font, rx, y + METRICS_Y, RIGHT_W);
            return;
        }

        long eu = menu.getSyncedEffectiveEuPerTick();
        double sec = totalTicks / 20.0D;
        String text = String.format(
                Locale.ROOT,
                "%d EU/t | %.1fс | Вход %s",
                eu,
                sec,
                menu.getSyncedInputTier().name()
        );
        TextFitSC.draw(
                g,
                font,
                text,
                rx,
                y + METRICS_Y,
                RIGHT_W,
                working ? GuiHoloSC.CYAN : GuiHoloSC.LABEL
        );
    }

    private static void drawXpRow(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int xpPoints,
            float animTime
    ) {
        int lvl = xpLevel(xpPoints);
        String label = "Опыт: " + xpPoints + " (ур. " + lvl + ")";
        TextFitSC.draw(
                g,
                font,
                label,
                x + RIGHT_X,
                y + XP_Y,
                RIGHT_W - 14,
                xpPoints > 0 ? 0xFFB8FF40 : GuiHoloSC.VALUE
        );

        drawXpOrb(g, x + ORB_CX, y + ORB_CY, xpPoints > 0, animTime);
    }

    private static void drawXpOrb(GuiGraphics g, int cx, int cy, boolean lit, float animTime) {
        if (lit) {
            float pulse = 0.5F + 0.5F * (float) Math.sin(animTime * 0.35D);
            int glowAlpha = Math.round((0.18F + 0.16F * pulse) * 255.0F);
            g.fill(cx - 5, cy - 5, cx + 5, cy + 5, (glowAlpha << 24) | 0x7CFF30);
            g.fill(cx - 3, cy - 4, cx + 3, cy + 4, 0xFF42A812);
            g.fill(cx - 4, cy - 3, cx + 4, cy + 3, 0xFF56C818);
            g.fill(cx - 2, cy - 3, cx + 2, cy + 3, 0xFF9EFF32);
            g.fill(cx - 3, cy - 2, cx + 3, cy + 2, 0xFFB8FF4A);
            g.fill(cx - 1, cy - 2, cx + 1, cy + 1, 0xFFE8FF90);
            g.fill(cx - 1, cy - 1, cx, cy, 0xFFFFFFFF);
        } else {
            g.fill(cx - 3, cy - 3, cx + 3, cy + 3, 0xFF1F381E);
            g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFF33592C);
            g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFF4B7C3F);
        }
    }

    private static void drawTakeXpButton(
            GuiGraphics g,
            Font font,
            int bx,
            int by,
            int bw,
            int bh,
            boolean enabled,
            boolean hovered
    ) {
        int border = !enabled ? 0xFF213B48 : (hovered ? 0xFF88FF66 : 0xFF3CAADC);
        int bgTop = !enabled ? 0xFF0A1620 : (hovered ? 0xFF184C42 : 0xFF123644);
        int bgBot = !enabled ? 0xFF071018 : (hovered ? 0xFF10342E : 0xFF0B2330);
        int textCol = !enabled ? 0xFF566B78 : (hovered ? 0xFFFFFFFF : 0xFFE6F8FA);

        g.fill(bx, by, bx + bw, by + bh, border);
        g.fillGradient(bx + 1, by + 1, bx + bw - 1, by + bh - 1, bgTop, bgBot);
        if (enabled) {
            g.fill(bx + 1, by + 1, bx + bw - 1, by + 2, hovered ? 0x50B8FF80 : 0x356EE6FF);
        }
        TextFitSC.drawCentered(g, font, "Забрать опыт", bx + bw / 2, by + 2, bw - 6, textCol);
    }

    private static void drawBatteryPocket(
            GuiGraphics g,
            MachineMenu menu,
            int x,
            int y,
            boolean powerOn
    ) {
        ItemStack bat = menu.getSlot(SLOT_BATTERY).getItem();
        long charge = 0L;
        long cap = 0L;
        if (!bat.isEmpty()) {
            IEnergyItemSC item = bat.getCapability(SCCapabilities.EU_ITEM);
            if (item != null) {
                charge = item.getEnergy(bat);
                cap = item.getMaxEnergy(bat);
            }
        }
        boolean moving = powerOn
                && !bat.isEmpty()
                && charge > 0L
                && menu.getSyncedEnergy() < menu.getSyncedMaxEnergy();
        GuiBatterySlotSC.draw(g, x, y, bat, charge, cap, false, moving);
    }

    /** Experience points -> level from 0 (vanilla Minecraft curve, matching 1.7.10 GuiMachineSC). */
    private static int xpLevel(int points) {
        int level = 0;
        int rem = Math.max(0, points);
        while (true) {
            int need = level >= 30
                    ? 62 + (level - 30) * 7
                    : (level >= 15 ? 17 + (level - 15) * 3 : 17);
            if (rem < need) {
                return level;
            }
            rem -= need;
            level++;
        }
    }
}
