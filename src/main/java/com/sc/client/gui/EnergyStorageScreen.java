package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.EnergyStorageMenu;
import com.sc.menu.SCMenuLayout;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

public class EnergyStorageScreen
        extends AbstractContainerScreen<EnergyStorageMenu> {

    private final GuiPowerSC powerWidget;

    public EnergyStorageScreen(
            EnergyStorageMenu menu,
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
                return null;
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
        int x = leftPos;
        int y = topPos;

        long energy = menu.getSyncedEnergy();
        long capacity = menu.getSyncedMaxEnergy();
        long flow = menu.getSyncedFlowPerTick();

        boolean powered = menu.isSyncedPowerOn();

        GuiBigSC.window(g, leftPos, topPos, true, 4);

        GuiBigSC.titleBar(
                g,
                font,
                x,
                y,
                title,
                menu.getSyncedOutputTier()
        );

        GuiHoloSC.screen(
                g,
                x + SCMenuLayout.SCREEN_X,
                y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W,
                SCMenuLayout.SCREEN_H
        );

        GuiHoloSC.slot(
                g,
                x + 26,
                y + 38,
                powered && menu.getSlot(0).hasItem()
        );

        GuiHoloSC.slot(
                g,
                x + 26,
                y + 62,
                powered && menu.getSlot(1).hasItem()
        );

        drawReadout(
                g,
                x + 52,
                y + 30,
                "In / Out",
                menu.getSyncedInputTier().name()
                        + " / "
                        + menu.getSyncedOutputTier().name(),
                147,
                GuiHoloSC.CYAN
        );

        drawReadout(
                g,
                x + 52,
                y + 46,
                "Flow",
                formatFlow(flow),
                147,
                flow > 0L
                        ? GuiHoloSC.OK
                        : flow < 0L
                                ? GuiHoloSC.WARN
                                : GuiHoloSC.IDLE
        );

        GuiHoloSC.bar(
                g,
                x + 52,
                y + 64,
                147,
                6,
                fraction(energy, capacity),
                24,
                GuiHoloSC.CYAN_MID
        );

        drawReadout(
                g,
                x + 15,
                y + 83,
                "EU",
                formatNumber(energy) + " / " + formatNumber(capacity),
                184,
                GuiHoloSC.VALUE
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
                fraction(energy, capacity)
        );

        powerWidget.drawButtons(
                g,
                leftPos,
                topPos,
                mouseX,
                mouseY
        );

        powerWidget.drawGaugeOffOverlay(
                g,
                font,
                leftPos,
                topPos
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
                Component.translatable("gui.siliconage.upgrades"),
                playerInventoryTitle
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

        renderTooltip(g, mouseX, mouseY);

        double relMouseX = mouseX - leftPos;
        double relMouseY = mouseY - topPos;

        if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                relMouseX,
                relMouseY
        )) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal(
                                    formatNumber(menu.getSyncedEnergy())
                                            + " / "
                                            + formatNumber(menu.getSyncedMaxEnergy())
                                            + " EU"
                            ),
                            Component.literal(
                                    "Flow: "
                                            + formatFlow(menu.getSyncedFlowPerTick())
                            )
                    ),
                    mouseX,
                    mouseY
            );

            return;
        }

        List<Component> powerTooltip = powerWidget.tooltip(
                relMouseX,
                relMouseY
        );

        if (!powerTooltip.isEmpty()) {
            g.renderComponentTooltip(
                    font,
                    powerTooltip,
                    mouseX,
                    mouseY
            );
        }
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

    private void drawReadout(
            GuiGraphics g,
            int x,
            int y,
            String label,
            String value,
            int width,
            int valueColor
    ) {
        g.drawString(
                font,
                label,
                x,
                y,
                GuiHoloSC.LABEL,
                false
        );

        int labelWidth = font.width(label) + 6;
        int available = width - labelWidth;

        if (available <= 0) {
            return;
        }

        int valueWidth = font.width(value);

        if (valueWidth <= available) {
            g.drawString(
                    font,
                    value,
                    x + width - valueWidth,
                    y,
                    valueColor,
                    false
            );

            return;
        }

        float scale = (float) available / valueWidth;

        g.pose().pushPose();

        try {
            g.pose().translate(
                    x + labelWidth,
                    y + font.lineHeight * (1.0F - scale) / 2.0F,
                    0.0F
            );

            g.pose().scale(scale, scale, 1.0F);

            g.drawString(
                    font,
                    value,
                    0,
                    0,
                    valueColor,
                    false
            );
        } finally {
            g.pose().popPose();
        }
    }

    private static float fraction(long value, long maximum) {
        if (maximum <= 0L || value <= 0L) {
            return 0.0F;
        }

        if (value >= maximum) {
            return 1.0F;
        }

        return (float) ((double) value / (double) maximum);
    }

    private static String formatNumber(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    private static String formatFlow(long value) {
        return (value > 0L ? "+" : "")
                + formatNumber(value)
                + " EU/t";
    }
}
