package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.SCMenuLayout;
import com.sc.menu.WirelessMenu;
import com.sc.network.SCNetwork;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

public final class WirelessScreen
        extends AbstractContainerScreen<WirelessMenu> {

    private static final int BUTTON_Y = 81;
    private static final int BUTTON_H = 13;
    private static final int BUTTON_W = 71;
    private static final int BUTTON_LEFT = 49;
    private static final int BUTTON_RIGHT = 124;

    private final GuiPowerSC powerWidget;

    public WirelessScreen(
            WirelessMenu menu,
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
                return menu.getSyncedTier();
            }

            @Override
            @Nullable
            public Tier lineTier() {
                return null;
            }

            @Override
            public boolean acceptsAnyVoltage() {
                return false;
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

        int kind = menu.getSyncedKindOrdinal();
        boolean linked = menu.hasSyncedPartner();
        boolean paused = menu.isSyncedPaused();
        boolean active = menu.isSyncedPowerOn() && !paused;

        GuiBigSC.window(g, leftPos, topPos, true, 2);

        GuiBigSC.titleBar(
                g, font, x, y, title, menu.getSyncedTier()
        );

        GuiHoloSC.screen(
                g,
                x + SCMenuLayout.SCREEN_X,
                y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W,
                SCMenuLayout.SCREEN_H
        );

        GuiHoloSC.slot(g, x + 26, y + 38, linked);
        GuiHoloSC.slot(g, x + 26, y + 62, active && flow != 0L);

        drawReadout(
                g, 49, 29, 146,
                "EU",
                number(energy) + " / " + number(capacity),
                GuiHoloSC.VALUE
        );

        drawReadout(
                g, 49, 41, 146,
                "EU/t",
                number(flow),
                flow != 0L ? GuiHoloSC.OK : GuiHoloSC.IDLE
        );

        String distance = linked
                ? menu.getSyncedDistance() + " m"
                : "--";

        drawReadout(
                g, 49, 53, 78,
                "Dist",
                distance,
                linked ? GuiHoloSC.VALUE : GuiHoloSC.IDLE
        );

        drawReadout(
                g, 131, 53, 64,
                "Loss",
                menu.getSyncedLossPct() + "%",
                GuiHoloSC.WARN
        );

        String kindLabel = switch (kind) {
            case 0 -> "TX";
            case 1 -> "RX";
            case 2 -> "Q";
            default -> "?";
        };

        String status = statusText();

        if (menu.isSyncedChunkForced()) {
            status += " [C]";
        }

        int statusColor = !menu.isSyncedPowerOn()
                ? GuiHoloSC.IDLE
                : paused
                ? GuiHoloSC.WARN
                : linked
                ? GuiHoloSC.OK
                : GuiHoloSC.BAD;

        drawReadout(
                g, 49, 65, 146,
                kindLabel,
                status,
                statusColor
        );

        switch (kind) {
            case 0 -> {
                drawButton(
                        g, BUTTON_LEFT,
                        menu.isSyncedBeam() ? "Beam ON" : "Beam OFF",
                        menu.isSyncedBeam()
                                ? GuiHoloSC.CYAN
                                : GuiHoloSC.IDLE,
                        true, mouseX, mouseY
                );

                drawButton(
                        g, BUTTON_RIGHT,
                        "Unlink",
                        GuiHoloSC.BAD,
                        linked, mouseX, mouseY
                );
            }
            case 1 -> drawButton(
                    g, BUTTON_RIGHT,
                    "Unlink",
                    GuiHoloSC.BAD,
                    linked, mouseX, mouseY
            );
            case 2 -> {
                drawButton(
                        g, BUTTON_LEFT,
                        menu.isSyncedGiving() ? "Give" : "Take",
                        menu.isSyncedGiving()
                                ? GuiHoloSC.CYAN
                                : GuiHoloSC.OK,
                        true, mouseX, mouseY
                );

                drawButton(
                        g, BUTTON_RIGHT,
                        paused ? "Resume" : "Pause",
                        paused ? GuiHoloSC.OK : GuiHoloSC.WARN,
                        true, mouseX, mouseY
                );
            }
            default -> {
            }
        }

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

        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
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

        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

        if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                mx, my
        ) || GuiBigSC.isOver(49, 29, 146, 10, mx, my)) {
            g.renderTooltip(
                    font,
                    Component.literal(
                            number(menu.getSyncedEnergy())
                                    + " / "
                                    + number(menu.getSyncedMaxEnergy())
                                    + " EU"
                    ),
                    mouseX, mouseY
            );
            return;
        }

        if (GuiBigSC.isOver(49, 41, 146, 10, mx, my)) {
            g.renderTooltip(
                    font,
                    Component.literal(
                            number(menu.getSyncedFlowPerTick()) + " EU/t"
                    ),
                    mouseX, mouseY
            );
            return;
        }

        if (GuiBigSC.isOver(49, 65, 146, 10, mx, my)) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal(statusText()),
                            Component.translatableWithFallback(
                                    menu.isSyncedChunkForced()
                                            ? "gui.siliconage.chunk_forced"
                                            : "gui.siliconage.chunk_normal",
                                    menu.isSyncedChunkForced()
                                            ? "Chunk loading enabled"
                                            : "Chunk loading disabled"
                            )
                    ),
                    mouseX, mouseY
            );
            return;
        }

        int buttonId = buttonAt(mx, my);

        if (buttonId >= 0) {
            Component tooltip = switch (buttonId) {
                case WirelessMenu.BTN_BEAM ->
                        Component.translatableWithFallback(
                                "gui.siliconage.wireless.beam",
                                "Toggle beam visibility"
                        );
                case WirelessMenu.BTN_UNLINK ->
                        Component.translatableWithFallback(
                                "gui.siliconage.wireless.unlink",
                                "Disconnect partner"
                        );
                case WirelessMenu.BTN_ROLE ->
                        Component.translatableWithFallback(
                                "gui.siliconage.wireless.role",
                                "Switch between giving and taking energy"
                        );
                case WirelessMenu.BTN_PAUSE ->
                        Component.translatableWithFallback(
                                "gui.siliconage.wireless.pause",
                                "Pause or resume energy transfer"
                        );
                default -> Component.empty();
            };

            g.renderTooltip(font, tooltip, mouseX, mouseY);
            return;
        }

        List<Component> powerTooltip = powerWidget.tooltip(mx, my);

        if (!powerTooltip.isEmpty()) {
            g.renderComponentTooltip(
                    font, powerTooltip, mouseX, mouseY
            );
            return;
        }

        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(
            double mouseX,
            double mouseY,
            int button
    ) {
        if (powerWidget.mouseClicked(
                mouseX, mouseY, button,
                leftPos, topPos,
                menu.containerId,
                menu.getBlockPos()
        )) {
            return true;
        }

        if (button == 0) {
            int id = buttonAt(
                    mouseX - leftPos,
                    mouseY - topPos
            );

            if (id >= 0) {
                // Supplied SCNetwork exposes sendButtonClick.
                SCNetwork.sendButtonClick(
                        menu.containerId,
                        menu.getBlockPos(),
                        id,
                        0
                );
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private int buttonAt(double mx, double my) {
        boolean left = GuiBigSC.isOver(
                BUTTON_LEFT, BUTTON_Y,
                BUTTON_W, BUTTON_H, mx, my
        );

        boolean right = GuiBigSC.isOver(
                BUTTON_RIGHT, BUTTON_Y,
                BUTTON_W, BUTTON_H, mx, my
        );

        return switch (menu.getSyncedKindOrdinal()) {
            case 0 -> left
                    ? WirelessMenu.BTN_BEAM
                    : right && menu.hasSyncedPartner()
                    ? WirelessMenu.BTN_UNLINK
                    : -1;
            case 1 -> right && menu.hasSyncedPartner()
                    ? WirelessMenu.BTN_UNLINK
                    : -1;
            case 2 -> left
                    ? WirelessMenu.BTN_ROLE
                    : right
                    ? WirelessMenu.BTN_PAUSE
                    : -1;
            default -> -1;
        };
    }

    private void drawButton(
            GuiGraphics g,
            int localX,
            String text,
            int color,
            boolean enabled,
            int mouseX,
            int mouseY
    ) {
        int x = leftPos + localX;
        int y = topPos + BUTTON_Y;

        boolean hover = enabled && GuiBigSC.isOver(
                x, y, BUTTON_W, BUTTON_H,
                mouseX, mouseY
        );

        int border = !enabled
                ? 0xFF293C48
                : hover ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_DIM;

        g.fill(x, y, x + BUTTON_W, y + BUTTON_H, border);

        g.fillGradient(
                x + 1, y + 1,
                x + BUTTON_W - 1, y + BUTTON_H - 1,
                hover ? 0xFF20536B : 0xFF102B3B,
                hover ? 0xFF123749 : 0xFF081722
        );

        g.drawString(
                font,
                text,
                x + (BUTTON_W - font.width(text)) / 2,
                y + (BUTTON_H - font.lineHeight) / 2,
                enabled ? color : GuiHoloSC.IDLE,
                false
        );
    }

    private void drawReadout(
            GuiGraphics g,
            int localX,
            int localY,
            int width,
            String label,
            String value,
            int color
    ) {
        int x = leftPos + localX;
        int y = topPos + localY;

        g.drawString(font, label, x, y, GuiHoloSC.LABEL, false);

        int available = width - font.width(label) - 4;
        int valueWidth = font.width(value);

        if (available <= 0 || valueWidth <= 0) {
            return;
        }

        float scale = Math.min(1.0F, (float) available / valueWidth);

        g.pose().pushPose();

        try {
            g.pose().translate(
                    x + width - valueWidth * scale,
                    y + font.lineHeight * (1.0F - scale) / 2.0F,
                    0.0F
            );
            g.pose().scale(scale, scale, 1.0F);
            g.drawString(font, value, 0, 0, color, false);
        } finally {
            g.pose().popPose();
        }
    }

    private String statusText() {
        Object status = menu.getSyncedStatus();

        if (status instanceof Component component) {
            return component.getString();
        }

        return String.valueOf(status);
    }

    private static float fraction(long value, long maximum) {
        if (maximum <= 0L || value <= 0L) {
            return 0.0F;
        }

        return value >= maximum
                ? 1.0F
                : (float) ((double) value / maximum);
    }

    private static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }
}
