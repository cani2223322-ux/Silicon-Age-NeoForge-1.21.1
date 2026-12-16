package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.SCMenuLayout;
import com.sc.menu.SolidFuelGeneratorMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

public class SolidFuelGeneratorScreen
        extends AbstractContainerScreen<SolidFuelGeneratorMenu> {

    private static final int BURN_COLOR = 0xFFFF8C1E;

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
        int x = leftPos;
        int y = topPos;

        long energy = menu.getSyncedEnergy();
        long capacity = menu.getSyncedMaxEnergy();
        long output = menu.getSyncedLastOutputEu();

        int remaining = menu.getSyncedBurnRemaining();
        int total = menu.getSyncedBurnTotal();

        float energyFrac = fraction(energy, capacity);
        float burnFrac = fraction(remaining, total);

        GuiBigSC.window(g, leftPos, topPos, true, 4);

        GuiBigSC.titleBar(
                g,
                font,
                leftPos,
                topPos,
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
                y + 56,
                remaining > 0
        );

        GuiHoloSC.bar(
                g,
                x + 52,
                y + 61,
                64,
                6,
                burnFrac,
                12,
                BURN_COLOR
        );

        drawReadout(
                g,
                x + 15,
                y + 31,
                "EU",
                formatNumber(energy) + " / " + formatNumber(capacity),
                184,
                GuiHoloSC.VALUE
        );

        g.drawString(
                font,
                Component.translatableWithFallback(
                        "gui.siliconage.fuel",
                        "Топливо"
                ),
                x + 52,
                y + 48,
                GuiHoloSC.LABEL,
                false
        );

        g.drawString(
                font,
                Math.round(burnFrac * 100.0F) + "%",
                x + 123,
                y + 60,
                remaining > 0 ? BURN_COLOR : GuiHoloSC.IDLE,
                false
        );

        drawReadout(
                g,
                x + 15,
                y + 83,
                "EU/t",
                formatNumber(output),
                119,
                output > 0L ? GuiHoloSC.OK : GuiHoloSC.VALUE
        );

        drawReadout(
                g,
                x + 141,
                y + 83,
                "Tier",
                menu.getSyncedOutputTier().name(),
                58,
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
                energyFrac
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
            Component energyTooltip = Component.literal(
                    String.format(
                            Locale.ROOT,
                            "%,d / %,d EU",
                            menu.getSyncedEnergy(),
                            menu.getSyncedMaxEnergy()
                    )
            );

            g.renderTooltip(
                    font,
                    energyTooltip,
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

        // Preserve the complete 64-bit value in constrained layouts.
        float scale = (float) available / Math.max(1, valueWidth);

        g.pose().pushPose();

        try {
            g.pose().translate(
                    x + labelWidth,
                    y + (font.lineHeight * (1.0F - scale)) / 2.0F,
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
}
