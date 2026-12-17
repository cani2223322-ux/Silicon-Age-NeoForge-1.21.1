package com.sc.client.gui;

import com.sc.menu.SCMenuLayout;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class GuiBatterySlotSC {

    public static final int COLUMN_W = SCMenuLayout.GAUGE_W;

    private static final int X = SCMenuLayout.BATTERY_X;
    private static final int Y = SCMenuLayout.BATTERY_Y;

    private static final int CYAN = 0xFF6EE6FF;
    private static final int CYAN_MID = 0xFF2A6A8A;
    private static final int BACKGROUND = 0xFF0E1A26;
    private static final int OUTLINE = 0xFF284557;
    private static final int INACTIVE = 0xFF3A4450;
    private static final int GREEN = 0xFF5AE66E;
    private static final int AMBER = 0xFFF0C040;
    private static final int RED = 0xFFE63C3C;
    private static final int BLUE = 0xFF6EB4FF;

    public static final int MODE_X = SCMenuLayout.GAUGE_X;
    public static final int MODE_Y = Y + 18;
    public static final int MODE_W = COLUMN_W;
    public static final int MODE_H = 9;

    private GuiBatterySlotSC() {}

    /**
     * Draws the battery background.
     * x and y are the menu origin in screen coordinates.
     * The container renders the actual ItemStack.
     */
    public static void draw(
            GuiGraphics g,
            int x, int y,
            ItemStack battery,
            long charge, long capacity,
            boolean charging,
            boolean moving
    ) {
        int sx = x + X;
        int sy = y + Y;

        boolean present = !battery.isEmpty();

        drawArrows(
                g,
                sx,
                sy - 5,
                charging,
                moving && present
        );

        GuiBigSC.pocket(g, sx, sy);

        rect(g, sx - 1, sy - 1, 18, 18,
                present ? CYAN : CYAN_MID);

        rect(g, sx, sy, 16, 16, BACKGROUND);

        if (!present) {
            drawEmptyBattery(g, sx, sy);
        }

        // Vertical charge strip, entirely inside the gauge column.
        int barX = sx + 18;

        rect(g, barX, sy - 1, 4, 18, 0xFF04080C);
        rect(g, barX + 1, sy, 2, 16, 0xFF172631);

        if (present && capacity > 0L) {
            double fraction = Math.clamp(
                    (double) charge / capacity,
                    0.0D,
                    1.0D
            );

            int filled = (int) Math.round(16.0D * fraction);

            int color = fraction > 0.5D
                    ? GREEN
                    : fraction > 0.2D ? AMBER : RED;

            if (filled > 0) {
                rect(
                        g,
                        barX + 1,
                        sy + 16 - filled,
                        2,
                        filled,
                        color
                );
            }
        }
    }

    /**
     * Empty battery pocket.
     */
    public static void draw(GuiGraphics g, int x, int y) {
        draw(g, x, y, ItemStack.EMPTY, 0L, 0L, false, false);
    }

    private static void drawArrows(
            GuiGraphics g,
            int x, int y,
            boolean charging,
            boolean moving
    ) {
        int color = moving ? GREEN : INACTIVE;

        for (int i = 0; i < 3; i++) {
            int ax = x + 1 + i * 6;

            if (charging) {
                // Gauge -> battery.
                rect(g, ax + 1, y, 1, 1, color);
                rect(g, ax, y + 1, 3, 1, color);
                rect(g, ax + 1, y + 2, 1, 1, color);
            } else {
                // Battery -> gauge.
                rect(g, ax + 1, y, 1, 1, color);
                rect(g, ax, y + 1, 3, 1, color);
                rect(g, ax + 1, y + 2, 1, 1, color);
            }
        }
    }

    private static void drawEmptyBattery(
            GuiGraphics g, int x, int y
    ) {
        rect(g, x + 6, y + 2, 4, 2, OUTLINE);
        rect(g, x + 4, y + 4, 8, 10, OUTLINE);
        rect(g, x + 5, y + 5, 6, 8, BACKGROUND);

        rect(g, x + 7, y + 6, 2, 4, OUTLINE);
        rect(g, x + 6, y + 7, 4, 2, OUTLINE);
        rect(g, x + 6, y + 11, 4, 1, OUTLINE);
    }

    /**
     * Menu-local mouse coordinates.
     */
    public static boolean isOver(int mx, int my) {
        return GuiBigSC.isOver(X - 1, Y - 1, 18, 18, mx, my);
    }

    public static boolean isOverMode(int mx, int my) {
        return GuiBigSC.isOver(
                MODE_X, MODE_Y, MODE_W, MODE_H, mx, my
        );
    }

    public static void drawModeButton(
            GuiGraphics g, Font font,
            int x, int y,
            int mode,
            boolean always,
            boolean charging,
            boolean hovered,
            boolean enabled
    ) {
        int bx = x + MODE_X;
        int by = y + MODE_Y;

        rect(g, bx, by, MODE_W, MODE_H,
                hovered && enabled ? CYAN : CYAN_MID);

        rect(g, bx + 1, by + 1, MODE_W - 2, MODE_H - 2,
                0xFF0E3A50);

        int lamp = always ? GREEN : charging ? BLUE : AMBER;

        rect(g, bx + 2, by + 3, 3, 3,
                enabled ? lamp : INACTIVE);

        String text = Component.translatable(
                key(charging, "mode.short." + mode)
        ).getString();

        float scale = Math.min(
                0.5F,
                18.0F / Math.max(1, font.width(text))
        );

        g.pose().pushPose();

        try {
            g.pose().translate(
                    bx + 7.0F,
                    by + (MODE_H - font.lineHeight * scale) / 2.0F,
                    0.0F
            );

            g.pose().scale(scale, scale, 1.0F);

            g.drawString(
                    font, text, 0, 0,
                    enabled ? 0xFFE6F0FA : 0xFF6A8098,
                    false
            );
        } finally {
            g.pose().popPose();
        }
    }

    /**
     * Returns null when vanilla should handle the tooltip.
     * Mouse coordinates are menu-local.
     */
    @Nullable
    public static List<Component> tooltip(
            int mx, int my,
            ItemStack battery,
            long charge, long capacity,
            long rate,
            int mode,
            boolean charging
    ) {
        if (isOverMode(mx, my)) {
            List<Component> lines = new ArrayList<>();

            lines.add(Component.translatable(
                    key(charging, "mode"),
                    Component.translatable(
                            key(charging, "mode." + mode)
                    )
            ));

            lines.add(Component.translatable(
                    key(charging, "mode." + mode + ".desc")
            ).withStyle(ChatFormatting.GRAY));

            if (!battery.isEmpty()) {
                long safeRate = Math.max(0L, rate);

                lines.add(Component.translatable(
                        key(charging, "rate"),
                        safeRate
                ));

                if (safeRate > 0L && capacity > 0L) {
                    long stored = Math.clamp(charge, 0L, capacity);
                    long remaining = charging
                            ? capacity - stored
                            : stored;

                    long minutes = remaining / safeRate / 1200L;

                    lines.add(Component.translatable(
                            key(charging, "lasts"),
                            minutes / 60L,
                            minutes % 60L
                    ).withStyle(ChatFormatting.GREEN));
                }
            }

            return lines;
        }

        if (battery.isEmpty() && isOver(mx, my)) {
            return List.of(
                    Component.translatable("sc.gui.battery.slot"),
                    Component.translatable(
                            key(charging, "slot.desc")
                    ).withStyle(ChatFormatting.GRAY)
            );
        }

        return null;
    }

    private static String key(boolean charging, String suffix) {
        return (charging
                ? "sc.gui.battery.gen."
                : "sc.gui.battery.") + suffix;
    }

    private static void rect(
            GuiGraphics g,
            int x, int y, int w, int h, int color
    ) {
        if (w > 0 && h > 0) {
            g.fill(x, y, x + w, y + h, color);
        }
    }
}
