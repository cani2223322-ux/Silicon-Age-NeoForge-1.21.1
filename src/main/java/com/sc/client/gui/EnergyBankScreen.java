package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.EnergyBankMenu;
import com.sc.menu.SCMenuLayout;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class EnergyBankScreen
        extends AbstractContainerScreen<EnergyBankMenu> {

    private static final int READOUT_X = 15;
    private static final int READOUT_W = 184;

    public EnergyBankScreen(
            EnergyBankMenu menu,
            Inventory playerInventory,
            Component title
    ) {
        super(menu, playerInventory, title);

        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;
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
        long capacity = menu.getSyncedCapacity();
        long input = menu.getSyncedNowIn();
        long output = menu.getSyncedNowOut();

        GuiBigSC.window(g, leftPos, topPos, false, 0);

        GuiBigSC.titleBar(
                g,
                font,
                x,
                y,
                title,
                Tier.SV
        );

        GuiHoloSC.screen(
                g,
                x + SCMenuLayout.SCREEN_X,
                y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W,
                SCMenuLayout.SCREEN_H
        );

        drawReadout(
                g,
                x + READOUT_X,
                y + 27,
                "EU",
                formatNumber(energy) + " / " + formatNumber(capacity),
                READOUT_W,
                GuiHoloSC.VALUE
        );

        if (menu.isSyncedFormed()) {
            drawFormedStatus(g, x, y);
        } else {
            drawUnformedStatus(g, x, y);
        }

        drawReadout(
                g,
                x + READOUT_X,
                y + 75,
                "In",
                formatNumber(input) + " EU/t",
                READOUT_W,
                input > 0L ? GuiHoloSC.OK : GuiHoloSC.IDLE
        );

        drawReadout(
                g,
                x + READOUT_X,
                y + 86,
                "Out",
                formatNumber(output) + " EU/t",
                READOUT_W,
                output > 0L ? GuiHoloSC.WARN : GuiHoloSC.IDLE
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
                y + SCMenuLayout.GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.GAUGE_H,
                fraction(energy, capacity)
        );
    }

    private void drawFormedStatus(GuiGraphics g, int x, int y) {
        int size = menu.getSyncedSize();

        drawReadout(
                g,
                x + READOUT_X,
                y + 39,
                Component.translatableWithFallback(
                        "gui.siliconage.energy_bank.formed",
                        "Собран"
                ).getString(),
                size + "x" + size + "x" + size,
                READOUT_W,
                GuiHoloSC.OK
        );

        drawReadout(
                g,
                x + READOUT_X,
                y + 51,
                "4B / 16B",
                formatNumber(menu.getSyncedSmallCells())
                        + " / "
                        + formatNumber(menu.getSyncedBigCells()),
                READOUT_W,
                GuiHoloSC.CYAN
        );

        drawReadout(
                g,
                x + READOUT_X,
                y + 63,
                "Ports IN / OUT",
                formatNumber(menu.getSyncedPortsIn())
                        + " / "
                        + formatNumber(menu.getSyncedPortsOut()),
                READOUT_W,
                GuiHoloSC.VALUE
        );
    }

    private void drawUnformedStatus(GuiGraphics g, int x, int y) {
        int reason = menu.getSyncedBadReason();

        drawFittedText(
                g,
                x + READOUT_X,
                y + 39,
                Component.translatableWithFallback(
                        "gui.siliconage.energy_bank.unformed",
                        "Структура не собрана"
                ).getString(),
                READOUT_W,
                GuiHoloSC.BAD
        );

        drawFittedText(
                g,
                x + READOUT_X,
                y + 51,
                diagnosticReason(reason).getString(),
                READOUT_W,
                GuiHoloSC.WARN
        );

        drawFittedText(
                g,
                x + READOUT_X,
                y + 63,
                diagnosticCoordinates(),
                READOUT_W,
                GuiHoloSC.VALUE
        );
    }

    private static Component diagnosticReason(int reason) {
        return Component.translatableWithFallback(
                "gui.siliconage.energy_bank.reason." + reason,
                "Код диагностики: " + reason
        );
    }

    private String diagnosticCoordinates() {
        return "X: " + menu.getSyncedBadX()
                + "  Y: " + menu.getSyncedBadY()
                + "  Z: " + menu.getSyncedBadZ();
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
                null,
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
                SCMenuLayout.GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.GAUGE_H,
                relMouseX,
                relMouseY
        )) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal(
                                    formatNumber(menu.getSyncedEnergy())
                                            + " / "
                                            + formatNumber(menu.getSyncedCapacity())
                                            + " EU"
                            ),
                            Component.literal(
                                    "In: "
                                            + formatNumber(menu.getSyncedNowIn())
                                            + " EU/t"
                            ),
                            Component.literal(
                                    "Out: "
                                            + formatNumber(menu.getSyncedNowOut())
                                            + " EU/t"
                            )
                    ),
                    mouseX,
                    mouseY
            );

            return;
        }

        if (!menu.isSyncedFormed()
                && GuiBigSC.isOver(
                        READOUT_X,
                        38,
                        READOUT_W,
                        34,
                        relMouseX,
                        relMouseY
                )) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            diagnosticReason(menu.getSyncedBadReason()),
                            Component.literal(diagnosticCoordinates())
                    ),
                    mouseX,
                    mouseY
            );
        }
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
        int labelWidth = Math.min(font.width(label), width / 2);

        drawFittedText(
                g,
                x,
                y,
                label,
                labelWidth,
                GuiHoloSC.LABEL
        );

        int available = width - labelWidth - 6;

        if (available <= 0) {
            return;
        }

        int valueWidth = font.width(value);

        drawFittedText(
                g,
                x + width - Math.min(valueWidth, available),
                y,
                value,
                available,
                valueColor
        );
    }

    private void drawFittedText(
            GuiGraphics g,
            int x,
            int y,
            String text,
            int width,
            int color
    ) {
        if (width <= 0 || text.isEmpty()) {
            return;
        }

        int textWidth = font.width(text);

        if (textWidth <= width) {
            g.drawString(font, text, x, y, color, false);
            return;
        }

        float scale = (float) width / textWidth;

        g.pose().pushPose();

        try {
            g.pose().translate(
                    x,
                    y + font.lineHeight * (1.0F - scale) / 2.0F,
                    0.0F
            );

            g.pose().scale(scale, scale, 1.0F);

            g.drawString(font, text, 0, 0, color, false);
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
