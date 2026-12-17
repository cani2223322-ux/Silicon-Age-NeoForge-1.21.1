package com.sc.client.gui;

import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.item.ItemToolSC;
import com.sc.machine.MachineType;
import com.sc.machine.SCToolType;
import com.sc.menu.MachineMenu;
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
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 3 GUI for the LV Rolling Machine (Прокатный стан, 30 EU/t):
 * Strictly matches 1.7.10 slot layout (3 inputs, 3 outputs, 4 upgrades, battery pocket below gauge):
 * - Top-left: 3 input slots (14/34/54, 29) above an animated steel feeder conveyor carrying the
 *   metal ingot rightward into the rolling mill.
 * - Bottom-left: compact "Прокат · %" segmented progress card above 3 output slots (14/34/54, 89).
 * - Top-right: active mold badge ("Форма: Лист" / "Нет формы") + detailed cutaway hydraulic rolling
 *   and stamping press (twin rotating steel rollers flattening the ingot into a strip under a
 *   brass-trimmed hydraulic press with glowing purple-steel punch die & golden sparks).
 * - Bottom-right split cards: left Mold Durability Card ("Ресурс 184/256", 12-segment wear bar,
 *   cycle time or overvoltage warning) + right vertically centered live green load oscilloscope ("-30 EU/t").
 */
final class RollingMachineViewSC {

    private static final int INPUT_START = 0;
    private static final int INPUT_COUNT = 3;
    private static final int OUTPUT_START = 3;
    private static final int OUTPUT_COUNT = 3;
    private static final int SLOT_BATTERY = 6;

    // Left column regions (relative to GUI origin).
    private static final int CONV_X = 10;
    private static final int CONV_Y = 51;
    private static final int CONV_W = 68;
    private static final int CONV_H = 10;

    private static final int PROG_X = 13;
    private static final int PROG_Y = 65;
    private static final int PROG_W = 58;
    private static final int PROG_H = 19;

    // Right top: active mold badge + hydraulic rolling/stamping press.
    private static final int BADGE_X = 88;
    private static final int BADGE_Y = 24;
    private static final int BADGE_W = 62;
    private static final int BADGE_H = 11;

    private static final int MILL_X = 78;
    private static final int MILL_Y = 25;
    private static final int MILL_W = 126;
    private static final int MILL_H = 51;

    // Right bottom split cards (y = 79..111, h = 32).
    private static final int WEAR_X = 76;
    private static final int WEAR_Y = 79;
    private static final int WEAR_W = 60;
    private static final int WEAR_H = 32;

    private static final int SCOPE_X = 139;
    private static final int SCOPE_Y = 79;
    private static final int SCOPE_W = 65;
    private static final int SCOPE_H = 32;

    // Industrial palette matching Variant 3 mockup.
    private static final int PANEL_BG = 0xFF07131C;
    private static final int FRAME_CYAN = 0xFF28586E;
    private static final int STEEL_DARK = 0xFF1F262F;
    private static final int STEEL_SHADOW = 0xFF36404C;
    private static final int STEEL_MID = 0xFF56616E;
    private static final int STEEL_FACE = 0xFF727F8E;
    private static final int STEEL_LIGHT = 0xFF9EAAB8;
    private static final int STEEL_HIGHLIGHT = 0xFFCFD8E2;

    private static final int BRASS_DARK = 0xFF6B4718;
    private static final int BRASS_MID = 0xFFB87F2C;
    private static final int BRASS_BRIGHT = 0xFFE2AE4E;
    private static final int BRASS_GLINT = 0xFFFFDC82;

    private static final int MOLD_DARK = 0xFF4C2B78;
    private static final int MOLD_MID = 0xFF8B58C8;
    private static final int MOLD_BRIGHT = 0xFFC596FF;
    private static final int MOLD_GLOW = 0xFFE8D0FF;

    private static final int SCOPE_GREEN = 0xFF5AE66E;
    private static final int SCOPE_GLOW = 0x445AE66E;
    private static final int SCOPE_GRID = 0xFF0E2532;
    private static final int SCOPE_ZERO = 0xFF1A3F50;
    private static final int SCOPE_IDLE = 0xFF2A4554;

    private static final SCToolType[] ROLL_MOLDS = {
            SCToolType.MOLD_PLATE,
            SCToolType.MOLD_COIL,
            SCToolType.MOLD_BLADE,
            SCToolType.MOLD_TARGET,
            SCToolType.MOLD_LEAD_FRAME_3,
            SCToolType.MOLD_LEAD_FRAME_16,
            SCToolType.MOLD_LEAD_FRAME_40
    };

    private static final String[] MOLD_NAMES = {
            "Лист",
            "Катушка",
            "Лопатка",
            "Мишень",
            "Рамка 3",
            "Рамка 16",
            "Рамка 40"
    };

    private RollingMachineViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.ROLLING_MACHINE;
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

        final boolean powerOn = menu.isSyncedPowerOn();
        final boolean working = powerOn && menu.isSyncedWorking();
        final int totalTicks = Math.max(1, menu.getSyncedTotalTicks());
        final int progTicks = Math.clamp(menu.getSyncedProgressTicks(), 0, totalTicks);
        final float progress = menu.getSyncedTotalTicks() > 0
                ? Math.clamp((float) progTicks / totalTicks, 0.0F, 1.0F)
                : 0.0F;

        final ItemStack moldStack = findMoldStack(menu);
        final int moldIndex = moldIndexOf(moldStack);
        final ItemStack metalStack = findMetalStack(menu);
        final int metalColor = metalColorOf(metalStack);
        final boolean hasMetal = !metalStack.isEmpty();

        final float animTime = (Util.getMillis() % 1_000_000L) / 50.0F;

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

        // 3 input slots (0..2) and 3 output slots (3..5), matching 1.7.10.
        for (int i = 0; i < INPUT_COUNT; i++) {
            Slot in = menu.getSlot(INPUT_START + i);
            GuiHoloSC.slot(g, x + in.x, y + in.y, in.hasItem());
            Slot out = menu.getSlot(OUTPUT_START + i);
            GuiHoloSC.slot(g, x + out.x, y + out.y, out.hasItem());
        }

        // Animated steel feeder conveyor under the 3 input slots.
        drawFeederConveyor(g, x + CONV_X, y + CONV_Y, CONV_W, CONV_H, animTime, working, hasMetal, metalColor);

        // Compact progress card above the 3 output slots.
        drawProgressCard(g, font, x + PROG_X, y + PROG_Y, PROG_W, PROG_H, progress, working, powerOn, hasMetal, menu.getSyncedEnergy());

        // Active mold badge ("Форма: Лист" or "Нет формы").
        drawActiveMoldBadge(g, font, x + BADGE_X, y + BADGE_Y, BADGE_W, BADGE_H, moldIndex);

        // Cutaway hydraulic rolling & stamping press.
        drawRollingPressScene(
                g,
                x + MILL_X,
                y + MILL_Y,
                animTime,
                working,
                powerOn,
                hasMetal,
                moldIndex >= 0,
                progress,
                metalColor
        );

        // Bottom-right left card: mold durability & cycle time (or overvoltage warning).
        drawMoldWearCard(g, font, menu, powerWidget, x + WEAR_X, y + WEAR_Y, WEAR_W, WEAR_H, moldStack, totalTicks);

        // Bottom-right right card: vertically centered green load oscilloscope (-30 EU/t).
        drawLoadOscilloscope(
                g,
                font,
                x + SCOPE_X,
                y + SCOPE_Y,
                SCOPE_W,
                SCOPE_H,
                animTime,
                working,
                powerOn,
                working ? menu.getSyncedEffectiveEuPerTick() : 0L
        );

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

        // Battery pocket below the right energy gauge (1.7.10 GuiBatterySlotSC).
        drawBatteryPocket(g, menu, x, y, powerOn);
    }

    static boolean renderTooltip(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            @Nullable Slot hoveredSlot,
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

        // Energy gauge tooltip.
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

        // Rolling press / active mold badge / mold wear card tooltip.
        if (GuiBigSC.isOver(MILL_X, MILL_Y, MILL_W, MILL_H, mx, my)
                || GuiBigSC.isOver(WEAR_X, WEAR_Y, WEAR_W, WEAR_H, mx, my)) {
            ItemStack mold = findMoldStack(menu);
            int idx = moldIndexOf(mold);
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal("Прокатный стан").withStyle(ChatFormatting.AQUA));
            if (idx >= 0) {
                int max = Math.max(1, mold.getMaxDamage());
                int left = Math.max(0, max - mold.getDamageValue());
                tip.add(Component.literal("Активная форма: " + MOLD_NAMES[idx])
                        .withStyle(ChatFormatting.GREEN));
                tip.add(Component.literal(
                        "Ресурс формы: " + left + " / " + max + " прессовок"
                ).withStyle(ChatFormatting.WHITE));
            } else {
                tip.add(Component.literal("Форма не установлена")
                        .withStyle(ChatFormatting.RED));
                tip.add(Component.literal(
                        "Формы: Лист, Катушка, Лопатка, Мишень, Рамка 3/16/40"
                ).withStyle(ChatFormatting.GRAY));
            }
            tip.add(Component.literal("Расход: " + menu.getSyncedEffectiveEuPerTick() + " EU/t")
                    .withStyle(ChatFormatting.YELLOW));
            if (menu.getSyncedTotalTicks() > 0) {
                tip.add(Component.literal(
                        String.format(Locale.ROOT, "Цикл: %.1f с", menu.getSyncedTotalTicks() / 20.0D)
                ).withStyle(ChatFormatting.DARK_AQUA));
            }
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return true;
        }

        // Oscilloscope tooltip.
        if (GuiBigSC.isOver(SCOPE_X, SCOPE_Y, SCOPE_W, SCOPE_H, mx, my)) {
            long eu = menu.isSyncedWorking() ? menu.getSyncedEffectiveEuPerTick() : 0L;
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal("Осциллограф нагрузки").withStyle(ChatFormatting.GREEN));
            tip.add(Component.literal("Потребление: -" + eu + " EU/t").withStyle(ChatFormatting.WHITE));
            tip.add(Component.literal("Номинал: " + menu.getSyncedEffectiveEuPerTick() + " EU/t ("
                    + menu.getSyncedInputTier().name() + ")").withStyle(ChatFormatting.GRAY));
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return true;
        }

        // Empty slot hints.
        if (hoveredSlot != null && !hoveredSlot.hasItem()) {
            if (hoveredSlot.index >= INPUT_START && hoveredSlot.index < INPUT_START + INPUT_COUNT) {
                g.renderComponentTooltip(
                        font,
                        List.of(
                                Component.literal("Вход стана (" + (hoveredSlot.index + 1) + "/3)")
                                        .withStyle(ChatFormatting.AQUA),
                                Component.literal("Слитки металла и форма-штамп")
                                        .withStyle(ChatFormatting.GRAY)
                        ),
                        mouseX,
                        mouseY
                );
                return true;
            }
            if (hoveredSlot.index >= OUTPUT_START && hoveredSlot.index < OUTPUT_START + OUTPUT_COUNT) {
                int outIdx = hoveredSlot.index - OUTPUT_START + 1;
                g.renderComponentTooltip(
                        font,
                        List.of(
                                Component.literal("Выход проката (" + outIdx + "/3)")
                                        .withStyle(ChatFormatting.AQUA),
                                Component.literal("Листы, катушки, лопатки, рамки")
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
                                Component.literal("Разряжает энергоячейку в буфер стана")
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

    private static void drawFeederConveyor(
            GuiGraphics g,
            int cx,
            int cy,
            int cw,
            int ch,
            float animTime,
            boolean working,
            boolean hasMetal,
            int metalColor
    ) {
        // Belt frame & dark rubber surface
        int beltY = cy + 3;
        int beltH = ch - 3;
        g.fill(cx, beltY, cx + cw, beltY + beltH, STEEL_DARK);
        g.fill(cx + 1, beltY + 1, cx + cw - 1, beltY + beltH - 1, STEEL_MID);
        g.fill(cx + 2, beltY + 2, cx + cw - 2, beltY + beltH - 2, 0xFF1A222B);

        // Moving belt ribs & bottom steel rollers
        int shift = working ? ((int) (animTime * 0.9F)) % 6 : 0;
        for (int rx = cx + 3 + shift; rx < cx + cw - 3; rx += 6) {
            g.fill(rx, beltY + 2, rx + 2, beltY + beltH - 2, 0xFF394654);
        }
        for (int rx = cx + 5; rx < cx + cw - 4; rx += 10) {
            g.fill(rx, beltY + beltH - 2, rx + 3, beltY + beltH, STEEL_LIGHT);
        }

        // Animated metal ingot riding rightward along the conveyor belt into the mill
        if (hasMetal || working) {
            int travelSpan = cw - 16;
            int offset = working ? ((int) (animTime * 0.85F)) % Math.max(1, travelSpan) : travelSpan / 3;
            int ix = cx + 4 + offset;
            int iy = cy;
            drawMiniIngot(g, ix, iy, 12, 6, metalColor);
        }
    }

    private static void drawMiniIngot(GuiGraphics g, int x, int y, int w, int h, int baseCol) {
        int hi = mixColor(baseCol, 0xFFFFFFFF, 0.42F);
        int dark = mixColor(baseCol, 0xFF000000, 0.42F);
        g.fill(x + 1, y, x + w - 1, y + h, dark);
        g.fill(x, y + 1, x + w, y + h - 1, dark);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, baseCol);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, hi);
    }

    private static void drawProgressCard(
            GuiGraphics g,
            Font font,
            int px,
            int py,
            int pw,
            int ph,
            float progress,
            boolean working,
            boolean powerOn,
            boolean hasMetal,
            long energy
    ) {
        g.fill(px, py, px + pw, py + ph, FRAME_CYAN);
        g.fill(px + 1, py + 1, px + pw - 1, py + ph - 1, PANEL_BG);

        String status;
        int col;
        if (!powerOn) {
            status = "ВЫКЛ";
            col = GuiHoloSC.BAD;
        } else if (working) {
            status = "Прокат";
            col = GuiHoloSC.OK;
        } else if (hasMetal && energy <= 0L) {
            status = "Нет EU";
            col = GuiHoloSC.WARN;
        } else {
            status = "Ждёт";
            col = GuiHoloSC.IDLE;
        }

        String pct = Math.round(progress * 100.0F) + "%";
        TextFitSC.drawPair(
                g, font, status, pct,
                px + 3, px + pw - 3, py + 2,
                col, working ? GuiHoloSC.CYAN : GuiHoloSC.LABEL
        );

        // 12-segment horizontal progress bar
        int bx = px + 3;
        int by = py + 12;
        int bw = pw - 6;
        int bh = 5;
        g.fill(bx, by, bx + bw, by + bh, 0xFF19445C);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, 0xFF061018);

        int segs = 12;
        int innerW = bw - 2;
        int lit = Math.round(progress * segs);
        for (int i = 0; i < segs; i++) {
            int sx0 = bx + 1 + (i * innerW) / segs;
            int sx1 = bx + 1 + ((i + 1) * innerW) / segs - 1;
            if (sx1 <= sx0) sx1 = sx0 + 1;
            if (i < lit) {
                g.fill(sx0, by + 1, sx1, by + bh - 1, working ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_MID);
                g.fill(sx0, by + 1, sx1, by + 2, working ? 0xFFB8F6FF : GuiHoloSC.CYAN);
            } else {
                g.fill(sx0, by + 1, sx1, by + bh - 1, 0xFF0E2331);
            }
        }
    }

    private static void drawActiveMoldBadge(
            GuiGraphics g,
            Font font,
            int bx,
            int by,
            int bw,
            int bh,
            int moldIndex
    ) {
        boolean hasMold = moldIndex >= 0;
        int border = hasMold ? GuiHoloSC.CYAN_MID : 0xFF7A3434;
        int bg = hasMold ? 0xFF0C2A3B : 0xFF220E12;
        int textCol = hasMold ? 0xFFB6F6FF : 0xFFFF887A;
        String text = hasMold ? ("Форма: " + MOLD_NAMES[moldIndex]) : "Нет формы";

        g.fill(bx, by, bx + bw, by + bh, border);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, bg);
        if (hasMold) {
            g.fill(bx + 1, by + 1, bx + bw - 1, by + 2, 0x286EE6FF);
        }
        TextFitSC.drawCentered(g, font, text, bx + bw / 2, by + 2, bw - 4, textCol);
    }

    private static void drawRollingPressScene(
            GuiGraphics g,
            int mx,
            int my,
            float animTime,
            boolean working,
            boolean powerOn,
            boolean hasMetal,
            boolean hasMold,
            float progress,
            int metalColor
    ) {
        // Coordinates inside the mill area (mx = x+78, my = y+25, w = 126, h = 51)
        final int frameL = mx + 18;   // 96
        final int frameR = mx + 114;  // 192
        final int frameT = my + 16;   // 41
        final int baseY = my + 46;    // 71
        final int midColX = mx + 72;  // 150 (pillar separating rollers & stamping press)
        final int passY = my + 31;    // 56 (horizontal metal passline)

        // ---- 1. Top hydraulic press cylinder mounted on the right bay (my+1 .. frameT) ----
        int cylCx = mx + 93; // 171
        // Upper steel cap & cylinder barrel
        g.fill(cylCx - 8, my + 1, cylCx + 8, my + 4, STEEL_DARK);
        g.fill(cylCx - 7, my + 1, cylCx + 7, my + 3, STEEL_LIGHT);
        g.fill(cylCx - 6, my + 4, cylCx + 6, frameT, STEEL_DARK);
        g.fill(cylCx - 5, my + 4, cylCx + 5, frameT, STEEL_MID);
        g.fill(cylCx - 3, my + 4, cylCx, frameT, STEEL_LIGHT);

        // Brass collar right above the press crossbeam
        drawBrassBand(g, cylCx - 7, frameT - 4, 14, 4, powerOn);

        // ---- 2. Heavy riveted steel mill frame (roller bay + press bay) ----
        // Base bedplate
        g.fill(frameL - 2, baseY, frameR + 2, baseY + 4, STEEL_DARK);
        g.fill(frameL - 1, baseY + 1, frameR + 1, baseY + 3, STEEL_FACE);
        g.fill(frameL - 1, baseY + 1, frameR + 1, baseY + 2, STEEL_LIGHT);

        // Top beam (left roller bay slightly lower than press bay, matching Variant 3)
        g.fill(frameL, frameT + 2, midColX + 2, frameT + 6, STEEL_DARK);
        g.fill(frameL + 1, frameT + 3, midColX + 1, frameT + 5, STEEL_FACE);
        g.fill(frameL + 1, frameT + 3, midColX + 1, frameT + 4, STEEL_LIGHT);

        g.fill(midColX, frameT, frameR, frameT + 5, STEEL_DARK);
        g.fill(midColX + 1, frameT + 1, frameR - 1, frameT + 4, STEEL_FACE);
        g.fill(midColX + 1, frameT + 1, frameR - 1, frameT + 2, STEEL_LIGHT);

        // Three vertical steel pillars (left, center divider, right)
        drawPillar(g, frameL, frameT + 2, baseY + 1);
        drawPillar(g, midColX, frameT, baseY + 1);
        drawPillar(g, frameR - 5, frameT, baseY + 1);

        // ---- 3. Metal ingot entering left & rolled thin sheet passing through the rollers ----
        int rollCx = mx + 41; // 119
        int metalHi = mixColor(metalColor, 0xFFFFFFFF, 0.45F);
        int metalDark = mixColor(metalColor, 0xFF000000, 0.38F);

        if (hasMetal || working) {
            // Thick ingot bar entering from the conveyor into the rollers (left side)
            g.fill(mx + 2, passY - 4, rollCx - 3, passY + 4, metalDark);
            g.fill(mx + 3, passY - 3, rollCx - 3, passY + 3, metalColor);
            g.fill(mx + 3, passY - 3, rollCx - 3, passY - 1, metalHi);

            // Thin flattened strip emerging rightward from the rollers into the stamping die
            int maxStripLen = (frameR - 8) - (rollCx + 4);
            int stripLen = working
                    ? Math.max(18, Math.round(maxStripLen * Math.max(0.35F, progress)))
                    : (progress > 0.0F ? Math.round(maxStripLen * progress) : maxStripLen);
            int sx0 = rollCx + 4;
            int sx1 = Math.min(frameR - 8, sx0 + stripLen);
            if (sx1 > sx0) {
                g.fill(sx0, passY - 1, sx1, passY + 3, metalDark);
                g.fill(sx0, passY - 1, sx1, passY + 2, metalColor);
                g.fill(sx0, passY - 1, sx1, passY, metalHi);
            }
        }

        // ---- 4. Twin counter-rotating steel rollers (upper & lower) ----
        int rollR = 8;
        int upperCy = passY - 8;
        int lowerCy = passY + 9;
        // Roller steel drum shadows behind the circular faces
        g.fill(rollCx, upperCy - rollR + 1, rollCx + 15, upperCy + rollR, STEEL_SHADOW);
        g.fill(rollCx, upperCy - rollR + 2, rollCx + 14, upperCy - rollR + 5, STEEL_MID);
        g.fill(rollCx, lowerCy - rollR + 1, rollCx + 15, lowerCy + rollR, STEEL_SHADOW);
        g.fill(rollCx, lowerCy - rollR + 2, rollCx + 14, lowerCy - rollR + 5, STEEL_MID);

        double angle = working ? animTime * 0.42D : 0.3D;
        drawRollerDisc(g, rollCx, upperCy, rollR, angle);
        drawRollerDisc(g, rollCx, lowerCy, rollR, -angle);

        // ---- 5. Right bay: hydraulic press plunger, purple-steel mold die & anvil ----
        // Lower fixed anvil pedestal + bottom mold cushion
        g.fill(cylCx - 11, baseY - 6, cylCx + 11, baseY, STEEL_DARK);
        g.fill(cylCx - 10, baseY - 5, cylCx + 10, baseY, STEEL_FACE);
        g.fill(cylCx - 10, baseY - 5, cylCx + 10, baseY - 4, STEEL_LIGHT);
        if (hasMold) {
            g.fill(cylCx - 8, passY + 3, cylCx + 8, baseY - 5, MOLD_DARK);
            g.fill(cylCx - 7, passY + 3, cylCx + 7, baseY - 6, MOLD_MID);
            g.fill(cylCx - 6, passY + 3, cylCx + 6, passY + 4, MOLD_BRIGHT);
        }

        // Animated vertical hydraulic ram stroke (0 = retracted, 4 = full stamp impact)
        float stampWave = working ? (float) Math.max(0.0D, Math.sin(animTime * 0.38D)) : 0.0F;
        int stroke = working ? Math.round(stampWave * 4.0F) : 0;

        // Brass gland under the top beam + moving steel piston shaft
        drawBrassBand(g, cylCx - 5, frameT + 5, 10, 3, powerOn);
        int ramBottom = frameT + 11 + stroke;
        g.fill(cylCx - 3, frameT + 8, cylCx + 3, ramBottom, STEEL_SHADOW);
        g.fill(cylCx - 2, frameT + 8, cylCx + 2, ramBottom, STEEL_LIGHT);
        g.fill(cylCx - 1, frameT + 8, cylCx, ramBottom, STEEL_HIGHLIGHT);

        // Upper steel stamp block + glowing purple mold die
        g.fill(cylCx - 9, ramBottom, cylCx + 9, ramBottom + 4, STEEL_DARK);
        g.fill(cylCx - 8, ramBottom + 1, cylCx + 8, ramBottom + 3, STEEL_FACE);
        if (hasMold) {
            int dieY = ramBottom + 4;
            g.fill(cylCx - 8, dieY, cylCx + 8, dieY + 3, MOLD_DARK);
            g.fill(cylCx - 7, dieY, cylCx + 7, dieY + 2, MOLD_MID);
            g.fill(cylCx - 6, dieY + 1, cylCx + 6, dieY + 2, working ? MOLD_GLOW : MOLD_BRIGHT);
        }

        // Bright golden stamping sparks & hot flash on impact!
        if (working && stroke >= 3) {
            g.fill(cylCx - 11, passY - 1, cylCx + 11, passY + 2, 0x48FFE070);
            g.fill(cylCx - 13, passY - 4, cylCx - 11, passY - 2, 0xFFFFE270);
            g.fill(cylCx + 11, passY - 5, cylCx + 13, passY - 3, 0xFFFFB038);
            g.fill(cylCx - 14, passY + 2, cylCx - 12, passY + 4, 0xFFFF9828);
            g.fill(cylCx + 12, passY + 1, cylCx + 14, passY + 3, 0xFFFFF2A0);
        } else if (working) {
            g.fill(cylCx - 11, passY - 2, cylCx - 10, passY - 1, 0x99FFD060);
            g.fill(cylCx + 10, passY - 1, cylCx + 11, passY, 0x99FFA038);
        }
    }

    private static void drawPillar(GuiGraphics g, int px, int topY, int botY) {
        g.fill(px, topY, px + 5, botY, STEEL_DARK);
        g.fill(px + 1, topY + 1, px + 4, botY - 1, STEEL_FACE);
        g.fill(px + 1, topY + 1, px + 2, botY - 1, STEEL_LIGHT);
        g.fill(px + 2, topY + 2, px + 3, topY + 3, STEEL_HIGHLIGHT);
        g.fill(px + 2, botY - 3, px + 3, botY - 2, STEEL_HIGHLIGHT);
    }

    private static void drawBrassBand(GuiGraphics g, int x, int y, int w, int h, boolean powerOn) {
        int dark = powerOn ? BRASS_DARK : 0xFF443622;
        int mid = powerOn ? BRASS_MID : 0xFF6B5636;
        int hi = powerOn ? BRASS_BRIGHT : 0xFF88704A;
        int glint = powerOn ? BRASS_GLINT : 0xFFA48C64;
        g.fill(x, y, x + w, y + h, dark);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, mid);
        g.fill(x + 2, y + 1, x + w / 2, y + h - 1, hi);
        g.fill(x + 2, y + 1, x + 4, y + 2, glint);
    }

    private static void drawRollerDisc(GuiGraphics g, int cx, int cy, int r, double angle) {
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                int d2 = dx * dx + dy * dy;
                if (d2 > r * r) continue;
                int col;
                if (d2 >= (r - 1) * (r - 1)) {
                    col = STEEL_DARK;
                } else if (d2 >= (r - 2) * (r - 2)) {
                    col = (dx + dy < 0) ? STEEL_HIGHLIGHT : STEEL_SHADOW;
                } else if (d2 <= 4) {
                    col = STEEL_DARK;
                } else if (d2 <= 9) {
                    col = STEEL_MID;
                } else {
                    col = (dx + dy < -2) ? STEEL_LIGHT : STEEL_FACE;
                }
                g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, col);
            }
        }
        // Center axle highlight + 3 rotating spoke dots
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, STEEL_SHADOW);
        g.fill(cx, cy, cx + 1, cy + 1, STEEL_LIGHT);
        for (int k = 0; k < 3; k++) {
            double a = angle + k * (Math.PI * 2.0D / 3.0D);
            int sx = cx + (int) Math.round(4.6D * Math.cos(a));
            int sy = cy + (int) Math.round(4.6D * Math.sin(a));
            g.fill(sx, sy, sx + 2, sy + 2, STEEL_SHADOW);
        }
    }

    private static void drawMoldWearCard(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            int wx,
            int wy,
            int ww,
            int wh,
            ItemStack moldStack,
            int totalTicks
    ) {
        g.fill(wx, wy, wx + ww, wy + wh, FRAME_CYAN);
        g.fill(wx + 1, wy + 1, wx + ww - 1, wy + wh - 1, PANEL_BG);

        boolean hasMold = !moldStack.isEmpty();
        int max = hasMold ? Math.max(1, moldStack.getMaxDamage()) : 0;
        int left = hasMold ? Math.max(0, max - moldStack.getDamageValue()) : 0;
        float frac = hasMold ? Math.clamp((float) left / max, 0.0F, 1.0F) : 0.0F;

        TextFitSC.drawPair(
                g,
                font,
                "Ресурс",
                hasMold ? (left + "/" + max) : "--",
                wx + 3,
                wx + ww - 3,
                wy + 3,
                GuiHoloSC.LABEL,
                hasMold ? GuiHoloSC.VALUE : GuiHoloSC.IDLE
        );

        // 12-segment green -> amber -> red durability bar
        int bx = wx + 3;
        int by = wy + 13;
        int bw = ww - 6;
        int bh = 5;
        g.fill(bx, by, bx + bw, by + bh, 0xFF19445C);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, 0xFF061018);

        int segs = 12;
        int innerW = bw - 2;
        int lit = hasMold ? Math.max(1, Math.round(frac * segs)) : 0;
        int barCol = frac > 0.5F ? GuiHoloSC.OK : (frac > 0.2F ? GuiHoloSC.WARN : GuiHoloSC.BAD);
        for (int i = 0; i < segs; i++) {
            int sx0 = bx + 1 + (i * innerW) / segs;
            int sx1 = bx + 1 + ((i + 1) * innerW) / segs - 1;
            if (sx1 <= sx0) sx1 = sx0 + 1;
            g.fill(sx0, by + 1, sx1, by + bh - 1, i < lit ? barCol : 0xFF0E2331);
        }

        // Bottom line: cycle time OR overvoltage warning
        Tier line = menu.getSyncedLineTier();
        boolean overvoltage = !menu.acceptsSyncedAnyVoltage()
                && line != null
                && line.ordinal() > menu.getSyncedInputTier().ordinal();
        if (overvoltage) {
            powerWidget.drawOvervoltageWarning(g, font, wx + 3, wy + 21, ww - 6);
        } else {
            String cycle = String.format(Locale.ROOT, "Цикл: %.1fс", totalTicks / 20.0D);
            TextFitSC.draw(g, font, cycle, wx + 3, wy + 21, ww - 6, GuiHoloSC.LABEL);
        }
    }

    private static void drawLoadOscilloscope(
            GuiGraphics g,
            Font font,
            int sx,
            int sy,
            int sw,
            int sh,
            float animTime,
            boolean working,
            boolean powerOn,
            long euPerTick
    ) {
        g.fill(sx, sy, sx + sw, sy + sh, FRAME_CYAN);
        g.fill(sx + 1, sy + 1, sx + sw - 1, sy + sh - 1, PANEL_BG);

        int ix = sx + 2;
        int iy = sy + 2;
        int iw = sw - 4;
        int ih = sh - 4;
        int midY = iy + ih / 2;

        // Square grid strictly centered on midY
        for (int gx = ix + 8; gx < ix + iw; gx += 8) {
            g.fill(gx, iy, gx + 1, iy + ih, SCOPE_GRID);
        }
        for (int offset = 6; midY - offset >= iy || midY + offset < iy + ih; offset += 6) {
            if (midY - offset >= iy) {
                g.fill(ix, midY - offset, ix + iw, midY - offset + 1, SCOPE_GRID);
            }
            if (midY + offset < iy + ih) {
                g.fill(ix, midY + offset, ix + iw, midY + offset + 1, SCOPE_GRID);
            }
        }
        g.fill(ix, midY, ix + iw, midY + 1, SCOPE_ZERO);

        // Live green load waveform strictly centered on midY
        if (working && euPerTick > 0L) {
            int amp = Math.max(4, Math.min(ih / 2 - 3, 7));
            int prevY = midY;
            for (int px = 0; px < iw; px++) {
                double phase = px * 0.24D - animTime * 0.45D;
                double wave = Math.sin(phase) * 0.85D + Math.sin(phase * 2.0D) * 0.15D;
                int wy = Math.clamp(midY - (int) Math.round(wave * amp), iy + 2, iy + ih - 3);
                if (px > 0) {
                    int y0 = Math.min(prevY, wy);
                    int y1 = Math.max(prevY, wy);
                    g.fill(ix + px, y0 - 1, ix + px + 1, y1 + 2, SCOPE_GLOW);
                    g.fill(ix + px, y0, ix + px + 1, y1 + 1, SCOPE_GREEN);
                } else {
                    g.fill(ix, wy, ix + 1, wy + 1, SCOPE_GREEN);
                }
                prevY = wy;
            }
        } else {
            g.fill(ix, midY, ix + iw, midY + 1, powerOn ? SCOPE_IDLE : 0xFF1A2A34);
        }

        // Crisp top-right EU/t readout
        String rate = working ? ("-" + euPerTick + " EU/t") : "0 EU/t";
        TextFitSC.drawRight(
                g,
                font,
                rate,
                ix + iw - 1,
                iy + 1,
                iw - 2,
                working ? SCOPE_GREEN : GuiHoloSC.IDLE
        );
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

    private static ItemStack findMoldStack(MachineMenu menu) {
        for (int i = 0; i < INPUT_COUNT; i++) {
            ItemStack s = menu.getSlot(INPUT_START + i).getItem();
            if (moldIndexOf(s) >= 0) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    private static int moldIndexOf(ItemStack stack) {
        SCToolType type = ItemToolSC.typeOf(stack);
        if (type == null) {
            return -1;
        }
        for (int i = 0; i < ROLL_MOLDS.length; i++) {
            if (ROLL_MOLDS[i] == type) {
                return i;
            }
        }
        return -1;
    }

    private static ItemStack findMetalStack(MachineMenu menu) {
        for (int i = 0; i < INPUT_COUNT; i++) {
            ItemStack s = menu.getSlot(INPUT_START + i).getItem();
            if (!s.isEmpty() && ItemToolSC.typeOf(s) == null) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    private static int metalColorOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0xFFD8844A; // warm copper default
        }
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().toLowerCase(Locale.ROOT);
        if (path.contains("copper") || path.contains("bronze")) return 0xFFD8844A;
        if (path.contains("gold") || path.contains("brass") || path.contains("electrum")) return 0xFFF2C840;
        if (path.contains("iron") || path.contains("silver")) return 0xFFD4DCE4;
        if (path.contains("tin") || path.contains("aluminium") || path.contains("aluminum")) return 0xFFB8CCE0;
        if (path.contains("steel")) return 0xFF8C96A4;
        if (path.contains("titanium")) return 0xFFA496C4;
        if (path.contains("tungsten") || path.contains("lead")) return 0xFF6A7284;
        if (path.contains("nickel") || path.contains("chrome")) return 0xFFC2CEB8;
        if (path.contains("silicon")) return 0xFF707E96;
        if (path.contains("platinum") || path.contains("iridium")) return 0xFFDCEEF8;
        return 0xFFD8844A;
    }

    private static int mixColor(int c1, int c2, float k) {
        int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        int r = Math.clamp(Math.round(r1 + (r2 - r1) * k), 0, 255);
        int gr = Math.clamp(Math.round(g1 + (g2 - g1) * k), 0, 255);
        int b = Math.clamp(Math.round(b1 + (b2 - b1) * k), 0, 255);
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }
}
