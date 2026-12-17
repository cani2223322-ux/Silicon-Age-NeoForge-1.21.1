package com.sc.client.gui;

import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.menu.MachineMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * Shared rendering & interaction primitives for approved LV machine GUI views
 * (GuiBigSC outer chassis, Variant 1 energy gauge + power/redstone buttons,
 * Canon 1.7.10 fluid tanks with 2-click clear button, battery pocket, and
 * industrial pixel-art oscilloscope / card / fire helpers).
 */
final class LVMachineViewHelperSC {

    static final int SLOT_BATTERY = 6;

    static final int PANEL_BG = 0xFF07131C;
    static final int FRAME_CYAN = 0xFF28586E;
    static final int STEEL_DARK = 0xFF1F262F;
    static final int STEEL_SHADOW = 0xFF36404C;
    static final int STEEL_MID = 0xFF56616E;
    static final int STEEL_FACE = 0xFF727F8E;
    static final int STEEL_LIGHT = 0xFF9EAAB8;
    static final int STEEL_HI = 0xFFCFD8E2;

    static final int BRASS_DARK = 0xFF6B4718;
    static final int BRASS_MID = 0xFFB87F2C;
    static final int BRASS_BRIGHT = 0xFFE2AE4E;

    static final int SCOPE_GREEN = 0xFF5AE66E;
    static final int SCOPE_GLOW = 0x445AE66E;
    static final int SCOPE_GRID = 0xFF0E2532;
    static final int SCOPE_ZERO = 0xFF1A3F50;
    static final int SCOPE_IDLE = 0xFF2A4554;

    private LVMachineViewHelperSC() {
    }

    static void drawWindowAndEnergy(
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
        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getSyncedInputTier());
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
        GuiEnergyGaugeSC.draw(
                g,
                x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                fraction(menu.getSyncedEnergy(), menu.getSyncedMaxEnergy())
        );
        drawBatteryPocket(g, menu, x, y);
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    static void drawBatteryPocket(GuiGraphics g, MachineMenu menu, int x, int y) {
        ItemStack stack = menu.getSlot(SLOT_BATTERY).getItem();
        long charge = 0L;
        long cap = 0L;
        if (!stack.isEmpty()) {
            IEnergyItemSC capItem = stack.getCapability(SCCapabilities.EU_ITEM);
            if (capItem != null) {
                charge = capItem.getEnergy(stack);
                cap = capItem.getMaxEnergy(stack);
            }
        }
        boolean moving = menu.isSyncedPowerOn()
                && charge > 0L
                && menu.getSyncedEnergy() < menu.getSyncedMaxEnergy();
        GuiBatterySlotSC.draw(g, x, y, stack, charge, cap, false, moving);
    }

    static void draw3x3Slots(GuiGraphics g, MachineMenu menu, int x, int y) {
        for (int i = 0; i < 3; i++) {
            Slot in = menu.getSlot(i);
            GuiHoloSC.slot(g, x + in.x, y + in.y, in.hasItem());
            Slot out = menu.getSlot(i + 3);
            GuiHoloSC.slot(g, x + out.x, y + out.y, out.hasItem());
        }
    }

    static void drawCard(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, FRAME_CYAN);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);
    }

    static void drawCompactTankWithClear(
            GuiGraphics g,
            MachineMenu menu,
            GuiBigSC.ClearArmState clearArm,
            int tankIndex,
            int x,
            int y,
            int tx,
            int ty,
            int tw,
            int th,
            int clearX,
            int clearY,
            double mx,
            double my
    ) {
        FluidStack fluid = menu.getSyncedFluid(tankIndex);
        int cap = menu.getSyncedTankCapacity();
        GuiTankGaugeSC.drawCompact(g, x + tx, y + ty, tw, th, fluid, cap, cap <= 0);
        if (!fluid.isEmpty()) {
            GuiBigSC.drawClearButton(
                    g,
                    x + clearX,
                    y + clearY,
                    clearArm.isArmed(tankIndex),
                    GuiBigSC.isOverClear(clearX, clearY, mx, my)
            );
        }
    }

    static boolean handleTankClearClick(
            MachineMenu menu,
            GuiBigSC.ClearArmState clearArm,
            int tankIndex,
            int tx,
            int ty,
            int tw,
            int th,
            int clearX,
            int clearY,
            double mx,
            double my,
            boolean shiftDown
    ) {
        FluidStack fluid = menu.getSyncedFluid(tankIndex);
        if (fluid.isEmpty()) {
            return false;
        }
        if (GuiBigSC.isOverClear(clearX, clearY, mx, my)) {
            if (clearArm.click(tankIndex)) {
                sendButton(menu, MachineMenu.BTN_CLEAR_TANK_BASE + tankIndex);
            }
            return true;
        }
        if (shiftDown && GuiBigSC.isOver(tx, ty, tw, th, mx, my)) {
            sendButton(menu, MachineMenu.BTN_CLEAR_TANK_BASE + tankIndex);
            return true;
        }
        return false;
    }

    static boolean renderTankTooltip(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiBigSC.ClearArmState clearArm,
            int tankIndex,
            String label,
            int tx,
            int ty,
            int tw,
            int th,
            int clearX,
            int clearY,
            double mx,
            double my,
            int mouseX,
            int mouseY
    ) {
        FluidStack fluid = menu.getSyncedFluid(tankIndex);
        if (!fluid.isEmpty() && GuiBigSC.isOverClear(clearX, clearY, mx, my)) {
            String msg = clearArm.isArmed(tankIndex)
                    ? "Кликните ещё раз для слива бака"
                    : "Очистить бак (2 клика)";
            g.renderTooltip(
                    font,
                    Component.literal(msg).withStyle(
                            clearArm.isArmed(tankIndex) ? ChatFormatting.RED : ChatFormatting.YELLOW
                    ),
                    mouseX,
                    mouseY
            );
            return true;
        }
        if (GuiBigSC.isOver(tx, ty, tw, th, mx, my)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(label).withStyle(ChatFormatting.AQUA));
            lines.add(fluid.isEmpty()
                    ? Component.literal("Пусто").withStyle(ChatFormatting.GRAY)
                    : fluid.getHoverName());
            lines.add(Component.literal(String.format(
                    Locale.ROOT,
                    "%,d / %,d mB",
                    fluid.getAmount(),
                    menu.getSyncedTankCapacity()
            )));
            if (!fluid.isEmpty()) {
                lines.add(Component.literal("Shift + ЛКМ или кнопка X — очистить")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return true;
        }
        return false;
    }

    static void drawOscilloscope(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            int h,
            float animTime,
            boolean working,
            boolean powerOn,
            long euPerTick,
            String caption
    ) {
        drawCard(g, x, y, w, h);
        int gx = x + 2;
        int gy = y + 2;
        int gw = w - 4;
        int gh = h - 11;
        g.fill(gx, gy, gx + gw, gy + gh, 0xFF040D14);
        for (int cx = gx + 6; cx < gx + gw; cx += 7) {
            g.fill(cx, gy, cx + 1, gy + gh, SCOPE_GRID);
        }
        for (int cy = gy + 4; cy < gy + gh; cy += 5) {
            g.fill(gx, cy, gx + gw, cy + 1, SCOPE_GRID);
        }
        int midY = gy + gh / 2;
        g.fill(gx, midY, gx + gw, midY + 1, SCOPE_ZERO);

        if (working && powerOn) {
            int amp = Math.max(2, gh / 2 - 2);
            int prevY = midY;
            for (int i = 0; i < gw; i++) {
                float phase = i * 0.28F - animTime * 0.36F;
                float wave = (float) (Math.sin(phase) * 0.72 + Math.sin(phase * 2.1F + 0.7F) * 0.28);
                int py = Math.clamp(midY - Math.round(wave * amp), gy + 1, gy + gh - 2);
                int y0 = Math.min(prevY, py);
                int y1 = Math.max(prevY, py) + 1;
                g.fill(gx + i, Math.max(gy, y0 - 1), gx + i + 1, Math.min(gy + gh, y1 + 1), SCOPE_GLOW);
                g.fill(gx + i, y0, gx + i + 1, y1, SCOPE_GREEN);
                prevY = py;
            }
        } else {
            g.fill(gx + 1, midY, gx + gw - 1, midY + 1, powerOn ? SCOPE_IDLE : 0xFF1A2832);
        }

        String label = caption != null ? caption : (working ? "-" + euPerTick + " EU/t" : "0 EU/t");
        int col = working ? SCOPE_GREEN : (powerOn ? GuiHoloSC.LABEL : GuiHoloSC.IDLE);
        TextFitSC.drawCentered(g, font, label, x + w / 2, y + h - 8, w - 4, col);
    }

    static void drawDownArrow(
            GuiGraphics g,
            int cx,
            int y,
            int h,
            float progress,
            boolean working,
            int activeCol,
            int dimCol
    ) {
        int shaftH = Math.max(6, h - 6);
        int litH = working ? Math.round(shaftH * progress) : 0;
        for (int row = 0; row < shaftH; row++) {
            boolean lit = row < litH;
            boolean seg = (row % 3) != 2;
            int col = lit ? activeCol : (seg ? dimCol : 0xFF10202C);
            g.fill(cx - 2, y + row, cx + 3, y + row + 1, col);
        }
        int tipY = y + shaftH;
        int tipCol = (working && progress > 0.75F) ? activeCol : dimCol;
        g.fill(cx - 5, tipY, cx + 6, tipY + 1, tipCol);
        g.fill(cx - 4, tipY + 1, cx + 5, tipY + 2, tipCol);
        g.fill(cx - 3, tipY + 2, cx + 4, tipY + 3, tipCol);
        g.fill(cx - 2, tipY + 3, cx + 3, tipY + 4, tipCol);
        g.fill(cx - 1, tipY + 4, cx + 2, tipY + 5, tipCol);
        g.fill(cx, tipY + 5, cx + 1, tipY + 6, tipCol);
    }

    static boolean renderCommonTooltips(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            @Nullable Slot hoveredSlot,
            int x,
            int y,
            int mouseX,
            int mouseY
    ) {
        if (hoveredSlot != null) {
            return false;
        }
        double mx = mouseX - x;
        double my = mouseY - y;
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
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Энергия").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(String.format(
                    Locale.ROOT,
                    "%,d / %,d EU",
                    menu.getSyncedEnergy(),
                    menu.getSyncedMaxEnergy()
            )));
            Tier inputTier = menu.getSyncedInputTier();
            lines.add(Component.literal("Вход: " + inputTier.name() + " (" + inputTier.getVoltage() + " EU/t)")
                    .withStyle(ChatFormatting.GRAY));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return true;
        }
        if (GuiBigSC.isOver(SCMenuLayout.BATTERY_X - 1, SCMenuLayout.BATTERY_Y - 1, 22, 18, mx, my)) {
            ItemStack stack = menu.getSlot(SLOT_BATTERY).getItem();
            if (stack.isEmpty()) {
                g.renderTooltip(
                        font,
                        Component.literal("Слот батарейки (подпитка машины)").withStyle(ChatFormatting.GRAY),
                        mouseX,
                        mouseY
                );
                return true;
            }
        }
        return false;
    }

    static void sendButton(MachineMenu menu, int buttonId) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getBlockPos(), buttonId, 0);
    }

    static float fraction(long value, long max) {
        if (max <= 0L || value <= 0L) {
            return 0.0F;
        }
        return value >= max ? 1.0F : (float) ((double) value / max);
    }

    static float progress(MachineMenu menu) {
        int total = menu.getSyncedTotalTicks();
        if (total <= 0) {
            return 0.0F;
        }
        return Math.clamp((float) menu.getSyncedProgressTicks() / total, 0.0F, 1.0F);
    }
}
