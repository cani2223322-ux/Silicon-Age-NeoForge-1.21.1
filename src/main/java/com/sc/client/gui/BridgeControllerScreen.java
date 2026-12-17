package com.sc.client.gui;

import com.sc.bridge.BridgeItemsAndMenuSC;
import com.sc.bridge.BridgeItemsAndMenuSC.BridgeControllerMenu;
import com.sc.energy.Tier;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.fluids.FluidStack;

public final class BridgeControllerScreen extends AbstractContainerScreen<BridgeControllerMenu> {
    private static final String[] GAS_NAMES = {"He", "Ar", "Kr", "D2", "D2O", "SM"};
    private static final int[] GAS_CAPS = {32000, 16000, 8000, 16000, 16000, 16000};
    private final GuiPowerSC power;
    private int mx, my;

    public BridgeControllerScreen(BridgeControllerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;
        power = new GuiPowerSC(new GuiPowerSC.PowerView() {
            public boolean isPowerOn() { return menu.value(2) != 0; }
            public int getRedstoneMode() { return (int) menu.value(3); }
            public Tier inputTier() { return Tier.SV; }
            public Tier lineTier() { return null; }
            public boolean acceptsAnyVoltage() { return true; }
        });
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        mx = mouseX - leftPos;
        my = mouseY - topPos;
        GuiBigSC.window(g, leftPos, topPos, true, 4);
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        int sx = SCMenuLayout.SCREEN_X, sy = SCMenuLayout.SCREEN_Y;
        int sw = SCMenuLayout.SCREEN_W, sh = SCMenuLayout.SCREEN_H;
        GuiBigSC.frame(g, sx, sy, sw, sh);
        g.fillGradient(sx + 1, sy + 1, sx + sw - 1, sy + sh - 1, 0xFF081923, 0xFF103442);
        for (int i = 0; i < menu.slots.size() - 40; i++) {
            Slot s = menu.slots.get(i);
            GuiBigSC.pocket(g, s.x, s.y);
        }
        int gx = SCMenuLayout.GAUGE_X, gy = SCMenuLayout.POWER_GAUGE_Y;
        int gw = SCMenuLayout.GAUGE_W, gh = SCMenuLayout.POWER_GAUGE_H;
        GuiBigSC.frame(g, gx, gy, gw, gh);
        double frac = menu.value(1) > 0 ? Math.clamp((double) menu.value(0) / menu.value(1), 0.0, 1.0) : 0.0;
        int fill = (int) Math.round((gh - 2) * frac);
        if (fill > 0) g.fillGradient(gx + 2, gy + gh - 1 - fill, gx + gw - 2, gy + gh - 1, 0xFF61EDFF, 0xFF167DAB);
        power.drawButtons(g, 0, 0, mx, my);
        power.drawGaugeOffOverlay(g, font, 0, 0);

        for (int i = 0; i < 6; i++) {
            int tx = 66 + i * 16;
            FluidStack fs = menu.fluidAt(i).copy();
            GuiTankGaugeSC.drawCompact(g, tx, 24, 13, 30, fs, Math.max(GAS_CAPS[i], fs.getAmount()), false);
            g.drawCenteredString(font, GAS_NAMES[i], tx + 6, 56, 0xFF789DAA);
        }

        boolean valid = menu.value(8) != 0, cal = menu.value(4) != 0, open = menu.value(5) != 0;
        String kind = menu.value(9) == 1 ? "Простр. 7x7" : "Наземн. 5x5";
        String status = open ? "ВИХРЬ ОТКРЫТ (" + (menu.value(6) / 20) + " с)"
                : menu.value(7) > 0 ? "ОХЛАЖДЕНИЕ (" + (menu.value(7) / 20) + " с)"
                : !valid ? "НЕТ КОЛЬЦА" : cal ? kind + " · ГОТОВ" : kind + " · НЕ КАЛИБРОВАН";
        g.drawString(font, status, 66, 67, open ? 0xFF68FFAC : valid ? 0xFF61EDFF : 0xFFFF697D, false);

        drawBtn(g, 66, 78, 42, "Калибр.", !cal && valid);
        drawBtn(g, 110, 78, 40, "Открыть", cal && !open && menu.value(7) == 0);
        drawBtn(g, 152, 78, 40, "Закрыть", open);
        g.pose().popPose();
    }

    private void drawBtn(GuiGraphics g, int x, int y, int w, String label, boolean enabled) {
        boolean over = GuiBigSC.isOver(x, y, w, 13, mx, my);
        g.fill(x, y, x + w, y + 13, enabled ? (over ? 0xFF1E556E : 0xFF103244) : 0xFF0A1B24);
        GuiBigSC.frame(g, x, y, w, 13);
        g.drawCenteredString(font, label, x + w / 2, y + 3, enabled ? 0xFF61EDFF : 0xFF4A6875);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 7, 6, 0xFF61EDFF, false);
        GuiBigSC.labels(g, font, null, playerInventoryTitle);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int rx = (int) mouseX - leftPos, ry = (int) mouseY - topPos;
        if (button == 0) {
            if (power.mouseClicked(mouseX, mouseY, button, leftPos, topPos,
                    menu.containerId, menu.getMenuBlockPos())) return true;
            if (GuiBigSC.isOver(66, 78, 42, 13, rx, ry)) { send(BridgeItemsAndMenuSC.BTN_CALIBRATE); return true; }
            if (GuiBigSC.isOver(110, 78, 40, 13, rx, ry)) { send(BridgeItemsAndMenuSC.BTN_OPEN); return true; }
            if (GuiBigSC.isOver(152, 78, 40, 13, rx, ry)) { send(BridgeItemsAndMenuSC.BTN_CLOSE); return true; }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void send(int id) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, 0);
    }
}
