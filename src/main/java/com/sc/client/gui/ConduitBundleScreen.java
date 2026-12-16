package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.ConduitMode;
import com.sc.menu.ConduitBundleMenu;
import com.sc.menu.SCMenuLayout;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class ConduitBundleScreen
        extends AbstractContainerScreen<ConduitBundleMenu> {

    private static final ConduitKind[] KINDS = ConduitKind.values();

    private static final String[] SIDE_LABELS = {
            "D", "U", "N", "S", "W", "E"
    };

    private static final int BUTTON_X = 11;
    private static final int BUTTON_Y = 34;
    private static final int BUTTON_W = 12;
    private static final int BUTTON_H = 13;
    private static final int BUTTON_STEP = 14;
    private static final int ROW_STEP = 25;

    private static final int CABLE_COLOR = 0xFFFFCF54;
    private static final int PIPE_COLOR = 0xFF50D7FF;
    private static final int TUBE_COLOR = 0xFF81E9A3;

    private static final int BUTTON_BG = 0xFF102630;
    private static final int BUTTON_HOVER = 0xFF235061;
    private static final int BUTTON_DISABLED = 0xFF101A20;

    private static final int MODE_OFF = 0xFF657984;
    private static final int MODE_IN = 0xFF54C8FF;
    private static final int MODE_OUT = 0xFFFFAB54;
    private static final int MODE_BOTH = 0xFF73E6A1;

    private static final int REDSTONE_HIGH = 0xFFFF5555;
    private static final int REDSTONE_LOW = 0xFFAD75FF;

    public ConduitBundleScreen(
            ConduitBundleMenu menu,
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

        GuiBigSC.window(g, x, y, false, 0);
        GuiBigSC.titleBar(g, font, x, y, title, Tier.HV);

        GuiHoloSC.screen(
                g,
                x + 7,
                y + 20,
                208,
                82
        );

        int mx = mouseX - x;
        int my = mouseY - y;

        drawChannels(g, x, y, mx, my);
        drawAttachments(g, x, y);
    }

    private void drawChannels(
            GuiGraphics g,
            int x,
            int y,
            int mouseX,
            int mouseY
    ) {
        for (ConduitKind kind : KINDS) {
            int rowY = BUTTON_Y + kind.ordinal() * ROW_STEP;
            boolean present = menu.hasChannel(kind);

            g.drawString(
                    font,
                    channelName(kind),
                    x + BUTTON_X,
                    y + rowY - 10,
                    present ? channelColor(kind) : GuiHoloSC.IDLE,
                    false
            );

            for (int d = 0; d < ConduitBundleMenu.SIDE_COUNT; d++) {
                Direction side = Direction.from3DDataValue(d);
                int bx = BUTTON_X + d * BUTTON_STEP;

                boolean hovered = present && isOverButton(
                        bx, rowY, mouseX, mouseY
                );

                drawModeButton(
                        g,
                        x + bx,
                        y + rowY,
                        kind,
                        side,
                        present,
                        hovered
                );
            }
        }
    }

    private void drawModeButton(
            GuiGraphics g,
            int x,
            int y,
            ConduitKind kind,
            Direction side,
            boolean present,
            boolean hovered
    ) {
        ConduitMode mode = menu.getSyncedMode(kind, side);
        int redstone = menu.getSyncedRedstoneMode(kind, side);

        int color = present ? modeColor(kind, mode) : MODE_OFF;
        int background = !present
                ? BUTTON_DISABLED
                : hovered ? BUTTON_HOVER : BUTTON_BG;

        g.fill(x, y, x + BUTTON_W, y + BUTTON_H, background);

        g.fill(
                x,
                y + BUTTON_H - 2,
                x + BUTTON_W,
                y + BUTTON_H,
                color
        );

        if (hovered) {
            g.renderOutline(x, y, BUTTON_W, BUTTON_H, 0xFFFFFFFF);
        }

        String label = SIDE_LABELS[side.get3DDataValue()];

        g.drawString(
                font,
                label,
                x + (BUTTON_W - font.width(label)) / 2,
                y + 1,
                present ? GuiHoloSC.VALUE : GuiHoloSC.IDLE,
                false
        );

        if (present && redstone != 0) {
            g.fill(
                    x + BUTTON_W - 3,
                    y + 1,
                    x + BUTTON_W - 1,
                    y + 3,
                    redstone == 1 ? REDSTONE_HIGH : REDSTONE_LOW
            );
        }
    }

    private void drawAttachments(GuiGraphics g, int x, int y) {
        for (int d = 0; d < ConduitBundleMenu.SIDE_COUNT; d++) {
            int sx = x + ConduitBundleMenu.ATTACHMENT_X
                    + d * ConduitBundleMenu.SLOT_STEP;

            String label = SIDE_LABELS[d];

            g.drawString(
                    font,
                    label,
                    sx + (16 - font.width(label)) / 2,
                    y + ConduitBundleMenu.ATTACHMENT_Y - 12,
                    GuiHoloSC.LABEL,
                    false
            );

            for (int row = 0; row < 3; row++) {
                int sy = y + ConduitBundleMenu.ATTACHMENT_Y
                        + row * ConduitBundleMenu.SLOT_STEP;

                int index = row * ConduitBundleMenu.SIDE_COUNT + d;

                GuiHoloSC.slot(
                        g,
                        sx,
                        sy,
                        menu.getSlot(index).hasItem()
                );
            }
        }
    }

    @Override
    protected void renderLabels(
            GuiGraphics g,
            int mouseX,
            int mouseY
    ) {
        g.drawString(
                font,
                playerInventoryTitle,
                SCMenuLayout.INV_X,
                SCMenuLayout.INV_Y - 11,
                GuiHoloSC.LABEL,
                false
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

        int pair = findButton(mx, my);

        if (pair >= 0) {
            ConduitKind kind = KINDS[pair / ConduitBundleMenu.SIDE_COUNT];
            Direction side = Direction.from3DDataValue(
                    pair % ConduitBundleMenu.SIDE_COUNT
            );

            drawButtonTooltip(g, mouseX, mouseY, kind, side);
            return;
        }

        if (hoveredSlot != null
                && hoveredSlot.index >= 0
                && hoveredSlot.index < 18
                && !hoveredSlot.hasItem()
                && menu.getCarried().isEmpty()) {
            int index = hoveredSlot.index;
            int row = index / ConduitBundleMenu.SIDE_COUNT;
            int d = index % ConduitBundleMenu.SIDE_COUNT;

            g.renderComponentTooltip(
                    font,
                    List.of(
                            attachmentName(row),
                            sideName(Direction.from3DDataValue(d))
                    ),
                    mouseX,
                    mouseY
            );

            return;
        }

        renderTooltip(g, mouseX, mouseY);
    }

    private void drawButtonTooltip(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            ConduitKind kind,
            Direction side
    ) {
        Component heading = Component.literal(channelName(kind) + " · ")
                .append(sideName(side));

        if (!menu.hasChannel(kind)) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            heading,
                            Component.translatableWithFallback(
                                    "gui.siliconage.conduit.absent",
                                    "Канал не установлен"
                            )
                    ),
                    mouseX,
                    mouseY
            );

            return;
        }

        ConduitMode mode = menu.getSyncedMode(kind, side);
        int redstone = menu.getSyncedRedstoneMode(kind, side);

        g.renderComponentTooltip(
                font,
                List.of(
                        heading,
                        Component.translatableWithFallback(
                                "gui.siliconage.conduit.mode",
                                "Режим: %s",
                                mode.shortLabel(kind)
                        ),
                        Component.translatableWithFallback(
                                "gui.siliconage.conduit.redstone",
                                "Редстоун: %s",
                                redstone
                        ),
                        Component.translatableWithFallback(
                                "gui.siliconage.conduit.left_click",
                                "ЛКМ — сменить режим"
                        ),
                        Component.translatableWithFallback(
                                "gui.siliconage.conduit.right_click",
                                "ПКМ — сменить режим редстоуна"
                        )
                ),
                mouseX,
                mouseY
        );
    }

    @Override
    public boolean mouseClicked(
            double mouseX,
            double mouseY,
            int button
    ) {
        if (button == 0 || button == 1) {
            int pair = findButton(
                    mouseX - leftPos,
                    mouseY - topPos
            );

            if (pair >= 0) {
                ConduitKind kind = KINDS[
                        pair / ConduitBundleMenu.SIDE_COUNT
                ];

                if (menu.hasChannel(kind)
                        && minecraft != null
                        && minecraft.gameMode != null) {
                    int buttonId = (button == 0
                            ? ConduitBundleMenu.BTN_MODE
                            : ConduitBundleMenu.BTN_REDSTONE) + pair;

                    minecraft.gameMode.handleInventoryButtonClick(
                            menu.containerId,
                            buttonId
                    );
                }

                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static int findButton(double mouseX, double mouseY) {
        for (ConduitKind kind : KINDS) {
            int by = BUTTON_Y + kind.ordinal() * ROW_STEP;

            for (int d = 0; d < ConduitBundleMenu.SIDE_COUNT; d++) {
                int bx = BUTTON_X + d * BUTTON_STEP;

                if (isOverButton(bx, by, mouseX, mouseY)) {
                    return kind.ordinal() * ConduitBundleMenu.SIDE_COUNT + d;
                }
            }
        }

        return -1;
    }

    private static boolean isOverButton(
            int x,
            int y,
            double mouseX,
            double mouseY
    ) {
        return mouseX >= x && mouseX < x + BUTTON_W
                && mouseY >= y && mouseY < y + BUTTON_H;
    }

    private static String channelName(ConduitKind kind) {
        return switch (kind) {
            case CABLE -> "EU Cable";
            case PIPE -> "Fluid Pipe";
            case TUBE -> "Item Tube";
        };
    }

    private static int channelColor(ConduitKind kind) {
        return switch (kind) {
            case CABLE -> CABLE_COLOR;
            case PIPE -> PIPE_COLOR;
            case TUBE -> TUBE_COLOR;
        };
    }

    private static int modeColor(ConduitKind kind, ConduitMode mode) {
        return switch (mode) {
            case NORMAL -> kind == ConduitKind.CABLE
                    ? MODE_BOTH : MODE_IN;
            case EXTRACT -> MODE_OUT;
            case INSERT -> MODE_IN;
            case BOTH -> MODE_BOTH;
            case OFF -> MODE_OFF;
        };
    }

    private static Component attachmentName(int row) {
        return switch (row) {
            case 0 -> Component.translatableWithFallback(
                    "gui.siliconage.conduit.fluid_filter",
                    "Фильтр жидкости"
            );
            case 1 -> Component.translatableWithFallback(
                    "gui.siliconage.conduit.item_filter",
                    "Фильтр предметов"
            );
            default -> Component.translatableWithFallback(
                    "gui.siliconage.conduit.speed_upgrade",
                    "Ускоритель предметной трубы"
            );
        };
    }

    private static Component sideName(Direction side) {
        return Component.translatableWithFallback(
                "gui.siliconage.conduit.side." + side.getName(),
                switch (side) {
                    case DOWN -> "Вниз";
                    case UP -> "Вверх";
                    case NORTH -> "Север";
                    case SOUTH -> "Юг";
                    case WEST -> "Запад";
                    case EAST -> "Восток";
                }
        );
    }
}
