package com.sc.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

public final class TextFitSC {

    public static final float MIN_SCALE = 0.55F;
    private static final String ELLIPSIS = "...";
    private static final int PAIR_GAP = 3;

    private TextFitSC() {}

    public static float fitScale(Font font, String text, int maxW) {
        int width = font.width(text);

        if (width <= 0) {
            return 1.0F;
        }

        return Math.clamp((float) maxW / width, MIN_SCALE, 1.0F);
    }

    public static void draw(
            GuiGraphics g, Font font, String text,
            int x, int y, int maxW, int color
    ) {
        drawInternal(g, font, text, x, y, maxW, color, false, 0);
    }

    public static void drawShadow(
            GuiGraphics g, Font font, String text,
            int x, int y, int maxW, int color
    ) {
        drawInternal(g, font, text, x, y, maxW, color, true, 0);
    }

    public static void drawRight(
            GuiGraphics g, Font font, String text,
            int rightX, int y, int maxW, int color
    ) {
        drawInternal(g, font, text, rightX, y, maxW, color, false, 1);
    }

    public static void drawCentered(
            GuiGraphics g, Font font, String text,
            int cx, int y, int maxW, int color
    ) {
        drawInternal(g, font, text, cx, y, maxW, color, false, 2);
    }

    public static void drawPair(
            GuiGraphics g, Font font,
            String left, String right,
            int x, int rightX, int y,
            int leftColor, int rightColor
    ) {
        int available = rightX - x;

        if (available <= 0) {
            return;
        }

        if (left.isEmpty()) {
            drawRight(g, font, right, rightX, y, available, rightColor);
            return;
        }

        if (right.isEmpty()) {
            draw(g, font, left, x, y, available, leftColor);
            return;
        }

        int room = Math.max(0, available - PAIR_GAP);
        int leftWidth = font.width(left);
        int rightWidth = font.width(right);

        if (leftWidth + rightWidth <= room) {
            draw(g, font, left, x, y, leftWidth, leftColor);
            drawRight(g, font, right, rightX, y, rightWidth, rightColor);
            return;
        }

        // Preserve the numeric value whenever possible.
        int rightRoom = Math.min(rightWidth, room * 2 / 3);
        int leftRoom = Math.min(leftWidth, room - rightRoom);

        rightRoom = room - leftRoom;

        draw(g, font, left, x, y, leftRoom, leftColor);
        drawRight(g, font, right, rightX, y, rightRoom, rightColor);
    }

    private static void drawInternal(
            GuiGraphics g, Font font, String text,
            int anchorX, int y, int maxW, int color,
            boolean shadow, int alignment
    ) {
        if (text.isEmpty() || maxW <= 0) {
            return;
        }

        float scale = fitScale(font, text, maxW);
        String shown = text;

        if (font.width(text) * MIN_SCALE > maxW) {
            int room = (int) Math.floor(maxW / scale);
            int dotsWidth = font.width(ELLIPSIS);

            if (room >= dotsWidth) {
                shown = font.plainSubstrByWidth(
                        text, room - dotsWidth
                ) + ELLIPSIS;
            } else {
                shown = font.plainSubstrByWidth(ELLIPSIS, room);
            }
        }

        if (shown.isEmpty()) {
            return;
        }

        float drawnWidth = font.width(shown) * scale;

        float drawX = switch (alignment) {
            case 1 -> anchorX - drawnWidth;
            case 2 -> anchorX - drawnWidth / 2.0F;
            default -> anchorX;
        };

        float drawY = y + (1.0F - scale) * font.lineHeight / 2.0F;

        PoseStack pose = g.pose();
        pose.pushPose();

        try {
            pose.translate(drawX, drawY, 0.0F);
            pose.scale(scale, scale, 1.0F);
            g.drawString(font, shown, 0, 0, color, shadow);
        } finally {
            pose.popPose();
        }
    }
}
