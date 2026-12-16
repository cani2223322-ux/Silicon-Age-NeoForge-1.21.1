package com.sc.client.gui;

import net.minecraft.client.gui.GuiGraphics;

public final class GuiHoloSC {

    public static final int CYAN = 0xFF6EE6FF;
    public static final int CYAN_MID = 0xFF3CAADC;
    public static final int CYAN_DIM = 0xFF246E96;

    public static final int LABEL = 0xFF6AA8C8;
    public static final int VALUE = 0xFFE6F0FA;
    public static final int OK = 0xFF5AE66E;
    public static final int WARN = 0xFFFFB040;
    public static final int BAD = 0xFFFF5A50;
    public static final int IDLE = 0xFF8898A8;

    private GuiHoloSC() {
    }

    public static void screen(GuiGraphics g, int x, int y, int w, int h) {
        if (w < 5 || h < 5) return;

        int r = x + w;
        int b = y + h;

        // Recessed steel bevel.
        g.fill(x, y, r, b, 0xFF18212A);
        g.fill(x, b - 1, r, b, 0xFFB4BEC8);
        g.fill(r - 1, y + 1, r, b, 0xFF929EAA);
        g.fill(x + 1, y + 1, r - 1, b - 1, 0xFF03070C);

        int ix = x + 2;
        int iy = y + 2;
        int iw = w - 4;
        int ih = h - 4;

        g.fillGradient(ix, iy, ix + iw, iy + ih, 0xFF0C141E, 0xFF060A10);

        for (int dy = 1; dy < ih; dy += 4) {
            for (int dx = 1; dx < iw; dx += 4) {
                g.fill(ix + dx, iy + dy, ix + dx + 1, iy + dy + 1, 0xFF14202C);
            }
        }

        for (int dy = 0; dy < ih; dy += 2) {
            g.fill(ix, iy + dy, ix + iw, iy + dy + 1, 0x22000000);
        }

        int len = Math.min(6, Math.min(iw, ih) / 2);
        if (len < 1) return;

        int ir = ix + iw;
        int ib = iy + ih;

        g.fill(ix, iy, ix + len, iy + 1, CYAN_MID);
        g.fill(ix, iy, ix + 1, iy + len, CYAN_MID);
        g.fill(ir - len, iy, ir, iy + 1, CYAN_MID);
        g.fill(ir - 1, iy, ir, iy + len, CYAN_MID);

        g.fill(ix, ib - 1, ix + len, ib, CYAN_MID);
        g.fill(ix, ib - len, ix + 1, ib, CYAN_MID);
        g.fill(ir - len, ib - 1, ir, ib, CYAN_MID);
        g.fill(ir - 1, ib - len, ir, ib, CYAN_MID);

        g.fill(ix, iy, ix + 1, iy + 1, CYAN);
        g.fill(ir - 1, iy, ir, iy + 1, CYAN);
        g.fill(ix, ib - 1, ix + 1, ib, CYAN);
        g.fill(ir - 1, ib - 1, ir, ib, CYAN);
    }

    public static void glint(GuiGraphics g, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;

        int band = Math.max(2, w / 5);
        int slope = Math.max(1, w / 3);

        for (int dy = 0; dy < h; dy++) {
            int start = w / 3 - dy * slope / h;
            int left = Math.max(0, start);
            int right = Math.min(w, start + band);

            if (right > left) {
                g.fill(x + left, y + dy, x + right, y + dy + 1, 0x14FFFFFF);
            }
        }
    }

    public static void slot(GuiGraphics g, int x, int y, boolean lit) {
        int frame = lit ? CYAN_MID : CYAN_DIM;
        int edge = lit ? CYAN : 0xFF3684A8;

        g.fill(x - 1, y - 1, x + 17, y + 17, frame);
        g.fillGradient(x, y, x + 16, y + 16,
                lit ? 0xFF102E40 : 0xFF0A1520,
                lit ? 0xFF091D2A : 0xFF060D14);

        g.fill(x, y, x + 16, y + 1, 0x99000000);
        g.fill(x, y, x + 1, y + 16, 0x77000000);
        g.fill(x, y + 15, x + 16, y + 16, 0x223CAADC);

        g.fill(x - 1, y - 1, x + 3, y, edge);
        g.fill(x - 1, y, x, y + 3, edge);
        g.fill(x + 13, y + 16, x + 17, y + 17, edge);
        g.fill(x + 16, y + 13, x + 17, y + 16, edge);

        if (lit) {
            g.fill(x, y, x + 16, y + 16, 0x126EE6FF);
        }
    }

    public static void bar(GuiGraphics g, int x, int y, int w, int h,
                           float frac, int segments, int col) {
        if (w <= 0 || h <= 0) return;

        float value = Float.isNaN(frac) ? 0.0F : Math.clamp(frac, 0.0F, 1.0F);
        int count = Math.clamp(segments, 1, Math.max(1, (w + 1) / 2));
        int filled = Math.round(value * w);
        int bloom = (col & 0xFFFFFF) | 0x30000000;

        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF203746);
        g.fill(x, y, x + w, y + h, 0xFF050C12);

        if (filled > 0) {
            g.fill(x - 1, y - 1, x + filled + 1, y + h + 1, bloom);
        }

        for (int i = 0; i < count; i++) {
            int left = i * w / count;
            int right = (i + 1) * w / count - (i + 1 < count ? 1 : 0);

            g.fill(x + left, y, x + right, y + h, 0xFF132630);

            int end = Math.min(right, filled);
            if (end <= left) continue;

            g.fill(x + left, y, x + end, y + h, col);
            g.fill(x + left, y, x + end, y + 1, 0x70FFFFFF);

            if (h > 2) {
                g.fill(x + left, y + h - 1, x + end, y + h, 0x44000000);
            }
        }
    }
}
