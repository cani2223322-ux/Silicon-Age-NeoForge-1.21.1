package com.sc.client.gui;

import net.minecraft.client.gui.GuiGraphics;

public final class GuiEnergyGaugeSC {

    public static final int GREEN = 0xFF5AE66E;
    public static final int ORANGE = 0xFFFF8C1E;
    public static final int RED = 0xFFE63C3C;

    // 3x5 glyphs, three bits per row, top to bottom.
    private static final int[] GLYPHS = {
            0b111_101_101_101_111,
            0b010_110_010_010_111,
            0b111_001_111_100_111,
            0b111_001_111_001_111,
            0b101_101_111_001_001,
            0b111_100_111_001_111,
            0b111_100_111_101_111,
            0b111_001_010_010_010,
            0b111_101_111_101_111,
            0b111_101_111_001_111,
            0b101_001_010_100_101
    };

    private GuiEnergyGaugeSC() {
    }

    public static int colour(float level) {
        return level >= 0.7F ? GREEN : level >= 0.3F ? ORANGE : RED;
    }

    public static void draw(GuiGraphics g, int x, int y, int w, int h, float level) {
        draw(g, x, y, w, h, level, colour(level));
    }

    public static void draw(GuiGraphics g, int x, int y, int w, int h,
                            float level, int col) {
        if (w < 15 || h < 32) return;

        float value = Float.isNaN(level) ? 0.0F : Math.clamp(level, 0.0F, 1.0F);
        int r = x + w;
        int b = y + h;
        int cx = x + w / 2;
        int bloom = (col & 0xFFFFFF) | 0x30000000;

        // Steel housing + brass nameplate (single managed batch).
        g.drawManaged(() -> {
            g.fill(x, y, r, b, 0xFF1E2024);
            g.fillGradient(x + 1, y + 1, r - 1, b - 1, 0xFFAAB0BA, 0xFF747A84);
            g.fill(x + 1, y + 1, r - 1, y + 2, 0xFFD0D6E0);
            g.fill(x + 1, y + 2, x + 2, b - 2, 0xFFC4CAD4);
            g.fill(r - 2, y + 2, r - 1, b - 1, 0xFF5C6068);
            g.fill(x + 2, b - 2, r - 2, b - 1, 0xFF565A62);

            g.fill(x + 2, y + 2, r - 2, y + 10, 0xFF5A4014);
            g.fillGradient(x + 3, y + 3, r - 3, y + 9, 0xFFE6B84C, 0xFF9E6E24);
            g.fill(x + 3, y + 3, r - 3, y + 4, 0xFFFFDF84);
            g.fill(x + 3, y + 8, r - 3, y + 9, 0xFF7A5218);

            g.fill(cx - 3, y + 3, cx + 3, y + 9, 0xFF2A241A);
            g.fill(cx - 2, y + 4, cx + 2, y + 8, 0xFF12161C);
            g.fill(cx - 3, y + 3, cx + 3, y + 9, bloom);
            g.fill(cx - 1, y + 4, cx + 1, y + 7, col);
            g.fill(cx - 1, y + 4, cx + 1, y + 5, 0xAAFFFFFF);

            if (w >= 20) {
                rivet(g, x + 3, y + 5);
                rivet(g, r - 6, y + 5);
            }
        });

        // Recessed display (already batched inside GuiHoloSC.screen).
        int sx = x + 2;
        int sy = y + 11;
        int sw = w - 4;
        int sh = h - 23;

        GuiHoloSC.screen(g, sx, sy, sw, sh);

        int ix = sx + 2;
        int iy = sy + 2;
        int ir = sx + sw - 2;
        int ib = sy + sh - 2;

        int left = ix + 1;
        int right = ir - (w >= 20 ? 4 : 3);
        int top = iy + 1;
        int bottom = ib - 1;
        int height = bottom - top;
        int filled = Math.round(height * value);
        int fillTop = bottom - filled;

        // All segments + scale ticks in a single managed batch!
        g.drawManaged(() -> {
            if (filled > 0) {
                g.fill(left - 1, fillTop, right + 1, bottom + 1, bloom);
            }

            for (int end = bottom; end > top; end -= 3) {
                int start = Math.max(top, end - 2);
                g.fill(left, start, right, end, 0xFF172832);

                int litTop = Math.max(start, fillTop);
                if (litTop >= end) continue;

                g.fill(left - 1, litTop, right + 1, end, bloom);
                g.fill(left, litTop, right, end, col);
                g.fill(left, litTop, right, litTop + 1, 0x55FFFFFF);
            }

            int tickStep = Math.max(3, height / 10);
            for (int i = 0; i <= 10; i++) {
                int ty = bottom - 1 - i * (height - 1) / 10;
                if (height < 30 && i % 2 != 0) continue;

                boolean major = i % 5 == 0;
                int len = major && w >= 20 ? 3 : 2;
                g.fill(ir - len, ty, ir, ty + 1,
                        major ? 0xFFFFD477 : 0xFF53616A);

                if (major && ty + 1 < bottom && tickStep > 3) {
                    g.fill(ir - len, ty + 1, ir, ty + 2, 0xFF59431F);
                }
            }
        });

        GuiHoloSC.glint(g, ix, iy, ir - ix, ib - iy);

        // Percentage window + rivets (single managed batch).
        g.drawManaged(() -> {
            int wy = b - 11;
            int inset = w >= 26 ? 4 : 1;

            g.fill(x + inset, wy, r - inset, wy + 9, 0xFF343A42);
            g.fillGradient(x + inset, wy + 1, r - inset, wy + 8,
                    0xFF08131C, 0xFF101E28);
            g.fill(x + inset, wy + 8, r - inset, wy + 9, 0xFFB4BEC8);

            percentage(g, cx, wy + 2, Math.round(value * 100.0F), col, w);

            if (w >= 26) {
                rivet(g, x + 1, b - 8);
                rivet(g, r - 4, b - 8);
            }
        });
    }

    private static void percentage(GuiGraphics g, int cx, int y,
                                   int percent, int col, int w) {
        String text = Integer.toString(percent) + "%";
        boolean compact = w < 17 && percent == 100;
        int width = text.length() * 4 - 1 - (compact ? 2 : 0);
        int x = cx - width / 2;

        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);

            if (compact && i == 0) {
                g.fill(x, y, x + 1, y + 5, col);
                x += 2;
                continue;
            }

            int bits = GLYPHS[ch == '%' ? 10 : ch - '0'];

            for (int row = 0; row < 5; row++) {
                for (int column = 0; column < 3; column++) {
                    int bit = 14 - row * 3 - column;
                    if ((bits & (1 << bit)) != 0) {
                        g.fill(x + column, y + row,
                                x + column + 1, y + row + 1, col);
                    }
                }
            }

            x += 4;
        }
    }

    private static void rivet(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 3, y + 3, 0xFF414750);
        g.fillGradient(x, y, x + 2, y + 2, 0xFFE0E5EA, 0xFF858D98);
        g.fill(x + 1, y + 1, x + 2, y + 2, 0xFF535B65);
    }
}
