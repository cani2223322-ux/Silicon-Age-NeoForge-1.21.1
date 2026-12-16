package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

public final class GuiTankGaugeSC {

    public static final int WIDTH = 31, HEIGHT = 70;

    public static final int GREEN = 0xFF5AE66E,
            ORANGE = 0xFFFF9628,
            RED = 0xFFE63C3C,
            BLUE = 0xFF78A0FF,
            YELLOW = 0xFFF0DC46;

    private static final int BORDER = 0xFF22282F;
    private static final int STEEL_LIGHT = 0xFFB8C2CC;
    private static final int STEEL_MID = 0xFF788591;
    private static final int STEEL_DARK = 0xFF414D59;
    private static final int RECESS = 0xFF11191F;
    private static final int GLASS = 0xFF203039;
    private static final int GOLD = 0xFFE4BF68;
    private static final int TICK_DARK = 0xFF303A43;
    private static final int HATCH = 0xFF48535D;

    // Five rows of three bits per glyph, most significant row first.
    private static final int[] DIGITS = {
            0b111_101_101_101_111,
            0b010_110_010_010_111,
            0b111_001_111_100_111,
            0b111_001_111_001_111,
            0b101_101_111_001_001,
            0b111_100_111_001_111,
            0b111_100_111_101_111,
            0b111_001_010_010_010,
            0b111_101_111_101_111,
            0b111_101_111_001_111
    };

    private static final int PERCENT = 0b101_001_010_100_101;

    private GuiTankGaugeSC() {
    }

    public static int statusColor(FluidStack stack, int capacity) {
        if (stack == null || stack.isEmpty()) {
            return RED;
        }
        return stack.getAmount() >= capacity ? ORANGE : GREEN;
    }

    public static void draw(GuiGraphics g, int x, int y,
                            FluidStack stack, int capacity) {
        int color = statusColor(stack, capacity);
        double level = level(stack, capacity);

        // Bolted steel housing, 24 x 62.
        drawFrame(g, x, y, 24, 62);

        drawBolt(g, x + 1, y + 1);
        drawBolt(g, x + 20, y + 1);
        drawBolt(g, x + 1, y + 58);
        drawBolt(g, x + 20, y + 58);

        // Recessed nameplate and status lamp.
        g.fill(x + 5, y + 2, x + 19, y + 7, BORDER);
        g.fillGradient(x + 6, y + 3, x + 18, y + 6,
                STEEL_DARK, RECESS);
        g.fill(x + 7, y + 4, x + 12, y + 5, GOLD);
        drawLamp(g, x + 14, y + 3, 3, 3, color);

        // Ten segments, each four pixels high with a one-pixel gap.
        int tankY = y + 8;
        int tankH = 49;

        g.fill(x + 3, tankY - 1, x + 21, tankY + tankH + 1, RECESS);

        drawSegments(g, x + 5, tankY, 11, tankH,
                stack, level, 10);

        drawLevelColumn(g, x + 17, tankY, 2, tankH, level, color);

        // Alternating gold and dark graduation marks.
        for (int i = 0; i <= 10; i++) {
            int ty = tankY + (int) Math.round(i * (tankH - 1) / 10.0);
            boolean major = i % 2 == 0;
            int tickColor = major ? GOLD : TICK_DARK;

            g.fill(x + (major ? 1 : 2), ty, x + 5, ty + 1, tickColor);
            g.fill(x + 19, ty, x + (major ? 23 : 22), ty + 1, tickColor);
        }

        // Vertical pointer track.
        g.fill(x + 25, tankY - 1, x + 30, tankY + tankH + 1, BORDER);
        g.fillGradient(x + 26, tankY, x + 29, tankY + tankH,
                RECESS, STEEL_DARK);
        g.fill(x + 27, tankY, x + 28, tankY + tankH, RECESS);

        int pointerY = tankY + tankH - 1
                - (int) Math.round(level * (tankH - 1));

        drawChevron(g, x + 24, pointerY, color);
        drawChevron(g, x + 27, pointerY, color);

        // Percentage readout aligned with the steel housing.
        int percent = (int) Math.floor(level * 100.0);
        if (capacity > 0 && stack != null && !stack.isEmpty()) {
            percent = (int) Math.min(100L,
                    (long) stack.getAmount() * 100L / capacity);
        }

        drawPercentage(g, x + 12, y + 64, percent, color);
    }

    public static void drawCompact(GuiGraphics g, int x, int y,
                                   int w, int h, FluidStack stack,
                                   int capacity, boolean unused) {
        if (w <= 0 || h <= 0) {
            return;
        }

        if (w < 7 || h < 10) {
            g.fill(x, y, x + w, y + h, BORDER);
            return;
        }

        drawFrame(g, x, y, w, h);

        int color = unused ? STEEL_MID : statusColor(stack, capacity);
        int lampW = Math.min(7, w - 4);
        int lampX = x + (w - lampW) / 2;

        g.fill(lampX - 1, y + 1, lampX + lampW + 1, y + 5, BORDER);
        drawLamp(g, lampX, y + 2, lampW, 2, color);

        int fx = x + 2;
        int fy = y + 6;
        int fw = w - 4;
        int fh = h - 8;

        g.fill(fx - 1, fy - 1, fx + fw + 1, fy + fh + 1, RECESS);
        g.fill(fx, fy, fx + fw, fy + fh, GLASS);

        if (unused) {
            drawHatch(g, fx, fy, fw, fh);
            return;
        }

        double level = level(stack, capacity);
        int columnW = fw >= 8 ? 2 : 1;
        int fluidW = fw - columnW - 1;
        int segments = Math.min(10, Math.max(1, (fh + 1) / 3));

        drawSegments(g, fx, fy, fluidW, fh, stack, level, segments);
        drawLevelColumn(g, fx + fw - columnW, fy,
                columnW, fh, level, color);
    }

    private static double level(FluidStack stack, int capacity) {
        if (stack == null || stack.isEmpty() || capacity <= 0) {
            return 0.0;
        }
        return Math.clamp((double) stack.getAmount() / capacity, 0.0, 1.0);
    }

    private static void drawFrame(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, BORDER);

        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1,
                STEEL_LIGHT, STEEL_DARK);

        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFFD8E0E7);
        g.fill(x + 1, y + 2, x + 2, y + h - 2, STEEL_LIGHT);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, STEEL_DARK);
        g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, TICK_DARK);
    }

    private static void drawBolt(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 3, y + 3, BORDER);
        g.fill(x, y, x + 2, y + 2, STEEL_LIGHT);
        g.fill(x + 1, y + 1, x + 3, y + 2, STEEL_DARK);
    }

    private static void drawLamp(GuiGraphics g, int x, int y,
                                 int w, int h, int color) {
        g.fill(x, y, x + w, y + h, color);
        g.fill(x, y, x + w, y + 1, 0x55FFFFFF);
        g.fill(x, y + h - 1, x + w, y + h, 0x44000000);
    }

    private static void drawSegments(GuiGraphics g, int x, int y,
                                     int w, int h, FluidStack stack,
                                     double level, int segments) {
        if (w <= 0 || h <= 0 || segments <= 0) {
            return;
        }

        g.fill(x, y, x + w, y + h, GLASS);

        int filled = level > 0.0
                ? Math.max(1, (int) Math.ceil(level * h))
                : 0;

        if (filled > 0 && stack != null && !stack.isEmpty()) {
            drawFluid(g, x, y + h - filled, w, filled, stack);
        }

        // Glass reflections.
        g.fill(x, y, x + 1, y + h, 0x38FFFFFF);

        if (w >= 4) {
            g.fill(x + w - 1, y, x + w, y + h, 0x46000000);
        }

        // Separators preserve a continuous bottom-up fluid level.
        for (int i = 1; i < segments; i++) {
            int sy = y + i * (h + 1) / segments - 1;
            if (sy >= y && sy < y + h) {
                g.fill(x, sy, x + w, sy + 1, RECESS);
            }
        }
    }

    private static void drawLevelColumn(GuiGraphics g, int x, int y,
                                        int w, int h, double level,
                                        int color) {
        if (w <= 0 || h <= 0) {
            return;
        }

        g.fill(x, y, x + w, y + h, RECESS);

        int filled = level > 0.0
                ? Math.max(1, (int) Math.ceil(level * h))
                : 0;

        if (filled > 0) {
            int top = y + h - filled;
            g.fill(x, top, x + w, y + h, color);
            g.fill(x, top, x + w, top + 1, 0x66FFFFFF);
        } else {
            g.fill(x, y + h - 1, x + w, y + h, color);
        }
    }

    private static void drawFluid(GuiGraphics g, int fx, int fy,
                                  int fw, int fh, FluidStack stack) {
        if (fw <= 0 || fh <= 0 || stack.isEmpty()) {
            return;
        }

        IClientFluidTypeExtensions ext =
                IClientFluidTypeExtensions.of(stack.getFluid());
        ResourceLocation still = ext.getStillTexture(stack);
        int tint = ext.getTintColor(stack);

        if (still != null) {
            TextureAtlasSprite sprite = Minecraft.getInstance()
                    .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(still);

            RenderSystem.setShaderColor(
                    ((tint >> 16) & 255) / 255F,
                    ((tint >> 8) & 255) / 255F,
                    (tint & 255) / 255F,
                    ((tint >>> 24) == 0 ? 255 : (tint >>> 24)) / 255F
            );

            try {
                g.blit(fx, fy, 0, fw, fh, sprite);
            } finally {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }
        } else {
            g.fill(fx, fy, fx + fw, fy + fh,
                    0xFF000000 | (tint & 0xFFFFFF));
        }
    }

    private static void drawChevron(GuiGraphics g, int x, int y, int color) {
        for (int dy = -2; dy <= 2; dy++) {
            int px = x + Math.abs(dy);
            g.fill(px, y + dy, px + 2, y + dy + 1, color);
        }
    }

    private static void drawHatch(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, RECESS);

        for (int row = 0; row < h; row++) {
            int start = Math.floorMod(-row, 6);

            for (int col = start; col < w; col += 6) {
                int end = Math.min(w, col + 2);
                g.fill(x + col, y + row, x + end, y + row + 1, HATCH);
            }
        }
    }

    private static void drawPercentage(GuiGraphics g, int centerX, int y,
                                       int percent, int color) {
        percent = Math.clamp(percent, 0, 100);

        int digits = percent >= 100 ? 3 : percent >= 10 ? 2 : 1;
        int width = (digits + 1) * 4 - 1;
        int x = centerX - width / 2;

        if (digits == 3) {
            drawGlyph(g, x, y, DIGITS[percent / 100], color);
            x += 4;
        }

        if (digits >= 2) {
            drawGlyph(g, x, y, DIGITS[(percent / 10) % 10], color);
            x += 4;
        }

        drawGlyph(g, x, y, DIGITS[percent % 10], color);
        drawGlyph(g, x + 4, y, PERCENT, color);
    }

    private static void drawGlyph(GuiGraphics g, int x, int y,
                                  int glyph, int color) {
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 3; col++) {
                int bit = 14 - row * 3 - col;

                if ((glyph & (1 << bit)) != 0) {
                    g.fill(x + col, y + row,
                            x + col + 1, y + row + 1, color);
                }
            }
        }
    }
}
