package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.EnergyConverterMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

public final class EnergyConverterScreen
        extends AbstractContainerScreen<EnergyConverterMenu> {

    private static final int EU_COLOR = GuiHoloSC.CYAN;
    private static final int FE_COLOR = 0xFFFF805C;

    private static final int CONV_X = 42;
    private static final int CONV_Y = 60;
    private static final int CONV_W = 61;
    private static final int CONV_H = 13;

    private static final int SIDE_X = 15;
    private static final int SIDE_Y = 77;
    private static final int SIDE_W = 29;
    private static final int SIDE_H = 17;
    private static final int SIDE_STEP = 30;

    private static final Direction[] FACES = {
            Direction.DOWN,
            Direction.UP,
            Direction.NORTH,
            Direction.SOUTH,
            Direction.WEST,
            Direction.EAST
    };

    private static final String[] FACE_LABELS = {
            "D", "U", "N", "S", "W", "E"
    };

    private final GuiPowerSC powerWidget;

    public EnergyConverterScreen(
            EnergyConverterMenu menu,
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

        long eu = menu.getSyncedEu();
        long maxEu = menu.getSyncedMaxEu();
        long fe = menu.getSyncedFe();
        long maxFe = menu.getSyncedMaxFe();

        float euFraction = fraction(eu, maxEu);
        float feFraction = fraction(fe, maxFe);

        GuiBigSC.window(g, leftPos, topPos, true, 6);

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

        GuiHoloSC.slot(
                g,
                x + 18,
                y + 56,
                menu.isSyncedPowerOn()
        );

        drawStorage(
                g, 28,
                "EU", eu, maxEu,
                euFraction, EU_COLOR
        );

        drawStorage(
                g, 44,
                "FE", fe, maxFe,
                feFraction, FE_COLOR
        );

        drawConversionButton(g, mouseX, mouseY);

        drawFitted(
                g,
                x + 107, y + 62, 88,
                "Loss " + menu.getSyncedLossPct() + "%",
                GuiHoloSC.WARN,
                false
        );

        for (int i = 0; i < FACES.length; i++) {
            drawSideButton(g, i, mouseX, mouseY);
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
                euFraction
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
        ) || GuiBigSC.isOver(42, 28, 153, 15, mx, my)) {
            renderStorageTooltip(
                    g, mouseX, mouseY,
                    "EU",
                    menu.getSyncedEu(),
                    menu.getSyncedMaxEu(),
                    menu.getSyncedConvEuPerTick()
            );
            return;
        }

        if (GuiBigSC.isOver(42, 44, 153, 15, mx, my)) {
            renderStorageTooltip(
                    g, mouseX, mouseY,
                    "FE",
                    menu.getSyncedFe(),
                    menu.getSyncedMaxFe(),
                    menu.getSyncedConvFePerTick()
            );
            return;
        }

        if (GuiBigSC.isOver(
                CONV_X, CONV_Y, CONV_W, CONV_H, mx, my
        )) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.translatableWithFallback(
                                    "gui.siliconage.converter.direction",
                                    "Conversion direction"
                            ),
                            Component.literal(conversionLabel()),
                            Component.literal(
                                    number(menu.getSyncedConvEuPerTick())
                                            + " EU/t"
                            ),
                            Component.literal(
                                    number(menu.getSyncedConvFePerTick())
                                            + " FE/t"
                            ),
                            Component.translatableWithFallback(
                                    "gui.siliconage.converter.cycle",
                                    "Left-click to change direction"
                            )
                    ),
                    mouseX, mouseY
            );
            return;
        }

        int side = sideAt(mx, my);

        if (side >= 0) {
            Direction direction = FACES[side];

            int mode = menu.getSyncedSideMode(direction);
            int buffer = menu.getSyncedSideBuffer(direction);

            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.translatableWithFallback(
                                    "gui.siliconage.side."
                                            + direction.getName(),
                                    direction.getName()
                                            .toUpperCase(Locale.ROOT)
                            ),
                            Component.translatableWithFallback(
                                    "gui.siliconage.converter.side_mode",
                                    "Mode: %s",
                                    modeLabel(mode)
                            ),
                            Component.translatableWithFallback(
                                    "gui.siliconage.converter.side_buffer",
                                    "Buffer: %s",
                                    bufferLabel(buffer)
                            ),
                            Component.translatableWithFallback(
                                    "gui.siliconage.converter.left_click",
                                    "Left-click: OFF / IN / OUT"
                            ),
                            Component.translatableWithFallback(
                                    "gui.siliconage.converter.right_click",
                                    "Right-click: AUTO / EU / FE"
                            )
                    ),
                    mouseX, mouseY
            );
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

        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

        if (button == 0 && GuiBigSC.isOver(
                CONV_X, CONV_Y, CONV_W, CONV_H, mx, my
        )) {
            sendButton(EnergyConverterMenu.BTN_CONV_DIR);
            return true;
        }

        if (button == 0 || button == 1) {
            int side = sideAt(mx, my);

            if (side >= 0) {
                int base = button == 0
                        ? EnergyConverterMenu.BTN_SIDE_MODE_BASE
                        : EnergyConverterMenu.BTN_SIDE_BUF_BASE;

                sendButton(base + FACES[side].get3DDataValue());
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void sendButton(int buttonId) {
        // Supplied SCNetwork exposes sendButtonClick.
        SCNetwork.sendButtonClick(
                menu.containerId,
                menu.getBlockPos(),
                buttonId,
                0
        );
    }

    private void drawStorage(
            GuiGraphics g,
            int localY,
            String unit,
            long stored,
            long capacity,
            float fraction,
            int color
    ) {
        int x = leftPos + 42;
        int y = topPos + localY;

        g.drawString(font, unit, x, y, color, false);

        drawFitted(
                g,
                x + 19, y, 134,
                number(stored) + " / " + number(capacity),
                GuiHoloSC.VALUE,
                true
        );

        GuiHoloSC.bar(
                g, x, y + 10,
                153, 4,
                fraction, 24, color
        );
    }

    private void drawConversionButton(
            GuiGraphics g,
            int mouseX,
            int mouseY
    ) {
        int x = leftPos + CONV_X;
        int y = topPos + CONV_Y;

        boolean hover = GuiBigSC.isOver(
                x, y, CONV_W, CONV_H,
                mouseX, mouseY
        );

        drawButtonFrame(
                g, x, y, CONV_W, CONV_H,
                GuiHoloSC.CYAN_DIM, hover
        );

        String text = conversionLabel();

        int color = switch (menu.getSyncedConversionDir()) {
            case 0 -> FE_COLOR;
            case 1 -> EU_COLOR;
            case 2 -> GuiHoloSC.OK;
            default -> GuiHoloSC.IDLE;
        };

        g.drawString(
                font,
                text,
                x + (CONV_W - font.width(text)) / 2,
                y + (CONV_H - font.lineHeight) / 2,
                color,
                false
        );
    }

    private void drawSideButton(
            GuiGraphics g,
            int index,
            int mouseX,
            int mouseY
    ) {
        Direction direction = FACES[index];

        int mode = menu.getSyncedSideMode(direction);
        int buffer = menu.getSyncedSideBuffer(direction);

        int x = leftPos + SIDE_X + index * SIDE_STEP;
        int y = topPos + SIDE_Y;

        boolean hover = GuiBigSC.isOver(
                x, y, SIDE_W, SIDE_H,
                mouseX, mouseY
        );

        int modeColor = switch (mode) {
            case 1 -> GuiHoloSC.OK;
            case 2 -> GuiHoloSC.WARN;
            default -> GuiHoloSC.IDLE;
        };

        int bufferColor = switch (buffer) {
            case 1 -> EU_COLOR;
            case 2 -> FE_COLOR;
            default -> GuiHoloSC.CYAN_DIM;
        };

        drawButtonFrame(
                g, x, y, SIDE_W, SIDE_H,
                mode == 0 ? 0xFF354854 : GuiHoloSC.CYAN_DIM,
                hover
        );

        g.drawString(
                font,
                FACE_LABELS[index],
                x + 2, y + 3,
                GuiHoloSC.VALUE,
                false
        );

        drawFitted(
                g,
                x + 10, y + 3, 17,
                modeLabel(mode),
                modeColor,
                true
        );

        g.fill(
                x + 2, y + SIDE_H - 4,
                x + SIDE_W - 2, y + SIDE_H - 2,
                bufferColor
        );

        if (buffer == 0) {
            g.fill(
                    x + SIDE_W / 2 - 1, y + SIDE_H - 4,
                    x + SIDE_W / 2 + 1, y + SIDE_H - 2,
                    0xFF081722
            );
        }
    }

    private static void drawButtonFrame(
            GuiGraphics g,
            int x,
            int y,
            int width,
            int height,
            int border,
            boolean hover
    ) {
        g.fill(
                x, y,
                x + width, y + height,
                hover ? GuiHoloSC.CYAN : border
        );

        g.fillGradient(
                x + 1, y + 1,
                x + width - 1, y + height - 1,
                hover ? 0xFF20536B : 0xFF102B3B,
                hover ? 0xFF123749 : 0xFF081722
        );
    }

    private static int sideAt(double mx, double my) {
        for (int i = 0; i < FACES.length; i++) {
            if (GuiBigSC.isOver(
                    SIDE_X + i * SIDE_STEP,
                    SIDE_Y,
                    SIDE_W,
                    SIDE_H,
                    mx, my
            )) {
                return i;
            }
        }

        return -1;
    }

    private void renderStorageTooltip(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            String unit,
            long stored,
            long capacity,
            long perTick
    ) {
        g.renderComponentTooltip(
                font,
                List.of(
                        Component.literal(
                                number(stored)
                                        + " / "
                                        + number(capacity)
                                        + " " + unit
                        ),
                        Component.literal(
                                number(perTick) + " " + unit + "/t"
                        )
                ),
                mouseX, mouseY
        );
    }

    private void drawFitted(
            GuiGraphics g,
            int x,
            int y,
            int width,
            String text,
            int color,
            boolean alignRight
    ) {
        int textWidth = font.width(text);

        if (width <= 0 || textWidth <= 0) {
            return;
        }

        float scale = Math.min(1.0F, (float) width / textWidth);
        float offset = alignRight
                ? width - textWidth * scale
                : 0.0F;

        g.pose().pushPose();

        try {
            g.pose().translate(
                    x + offset,
                    y + font.lineHeight * (1.0F - scale) / 2.0F,
                    0.0F
            );

            g.pose().scale(scale, scale, 1.0F);
            g.drawString(font, text, 0, 0, color, false);
        } finally {
            g.pose().popPose();
        }
    }

    private String conversionLabel() {
        return switch (menu.getSyncedConversionDir()) {
            case 0 -> "EU->FE";
            case 1 -> "FE->EU";
            case 2 -> "BAL";
            default -> "?";
        };
    }

    private static String modeLabel(int mode) {
        return switch (mode) {
            case 1 -> "IN";
            case 2 -> "OUT";
            default -> "OFF";
        };
    }

    private static String bufferLabel(int buffer) {
        return switch (buffer) {
            case 1 -> "EU";
            case 2 -> "FE";
            default -> "AUTO";
        };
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
