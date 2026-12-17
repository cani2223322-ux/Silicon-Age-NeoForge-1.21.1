package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * 1:1 port of legacy 1.7.10 GuiTankGaugeSC (canonical fluid & gas tank standard):
 * - Full gauge (31 x 70): bolted steel frame (24 x 62), nameplate in the fluid's own
 *   texture + status LED, 10 fluid segments beside the green->yellow->orange level column,
 *   gold 0/50/100% ticks on the right frame edge, side track with double-chevron pointer <<,
 *   recessed % window below, plus pinned-fluid striping and locked padlock support.
 * - Compact gauge (11..16 px wide): bolted steel frame with glowing top status lamp,
 *   fluid segments beside the 1 px level column, gold 0/50/100% right-edge ticks,
 *   and hatched unused state.
 */
public final class GuiTankGaugeSC {

    public static final int WIDTH = 31, HEIGHT = 70;
    private static final int FW = 24, FH = 62;

    private static final int STEEL = 0xFF787E88;
    private static final int STEEL_HI = 0xFFBEC4CE;
    private static final int STEEL_SH = 0xFF464A52;
    private static final int BOLT = 0xFFC8CED8;
    private static final int DARK = 0xFF12141A;
    private static final int OFF = 0xFF242A34;
    private static final int SLOT = 0xFF3C4048;
    private static final int SLOT_TOP = 0xFF282C34;

    public static final int GREEN = 0xFF5AE66E;
    public static final int ORANGE = 0xFFFF9628;
    public static final int RED = 0xFFE63C3C;
    public static final int BLUE = 0xFF78A0FF;
    public static final int YELLOW = 0xFFF0DC46;

    private static final int[] LEVEL_COLS = {
            GREEN, GREEN, GREEN, GREEN, GREEN, GREEN, YELLOW, YELLOW, ORANGE, ORANGE
    };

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
    private static final int DASH = 0b000_000_111_000_000;

    private GuiTankGaugeSC() {
    }

    public static int statusColor(FluidStack stack, int capacity) {
        return statusColor(stack, capacity, null);
    }

    public static int statusColor(FluidStack stack, int capacity, @Nullable Fluid pinned) {
        int amount = stack == null || stack.isEmpty() ? 0 : stack.getAmount();
        if (amount <= 0) {
            return pinned != null && pinned != Fluids.EMPTY ? BLUE : RED;
        }
        return amount >= capacity ? ORANGE : GREEN;
    }

    public static void draw(GuiGraphics g, int x, int y, FluidStack stack, int capacity) {
        draw(g, x, y, stack, capacity, null, false);
    }

    public static void draw(
            GuiGraphics g,
            int x,
            int y,
            FluidStack stack,
            int capacity,
            @Nullable Fluid pinned,
            boolean locked
    ) {
        boolean has = stack != null && !stack.isEmpty() && stack.getAmount() > 0;
        Fluid shown = has ? stack.getFluid() : (pinned != null && pinned != Fluids.EMPTY ? pinned : null);
        float level = !has || capacity <= 0 ? 0F : Math.min(1F, (float) stack.getAmount() / capacity);
        int col = statusColor(stack, capacity, pinned);

        // Steel frame (24 x 62) with 4 corner bolts.
        rect(g, x, y, FW, FH, STEEL);
        rect(g, x, y, FW, 1, STEEL_HI);
        rect(g, x, y, 1, FH, STEEL_HI);
        rect(g, x + FW - 1, y, 1, FH, STEEL_SH);
        rect(g, x, y + FH - 1, FW, 1, STEEL_SH);

        int[][] bolts = {{2, 2}, {FW - 4, 2}, {2, FH - 4}, {FW - 4, FH - 4}};
        for (int[] b : bolts) {
            rect(g, x + b[0], y + b[1], 2, 2, STEEL_SH);
            rect(g, x + b[0], y + b[1], 1, 1, BOLT);
        }

        // Top fluid nameplate recess, status lamp socket, bottom % window, main well.
        rect(g, x + 3, y + 2, FW - 11, 6, 0xFF282C34);
        rect(g, x + FW - 7, y + 3, 3, 3, 0xFF141414);
        rect(g, x + 3, y + FH + 1, FW - 4, 7, DARK);
        rect(g, x + 4, y + 10, FW - 8, FH - 15, DARK);

        if (locked) {
            rect(g, x + FW - 6, y + 4, 1, 1, 0xFF3C3C3C);
            drawPadlock(g, x + FW / 2, y + FH / 2 + 2);
            drawGlyph(g, x + 5, y + FH + 2, DASH, 0xFF787E88);
            drawGlyph(g, x + 9, y + FH + 2, DASH, 0xFF787E88);
            drawGlyph(g, x + 13, y + FH + 2, DASH, 0xFF787E88);
            return;
        }

        // Status LED.
        rect(g, x + FW - 6, y + 4, 2, 2, col);

        // Side chevron slot (6 px wide).
        rect(g, x + FW, y + 10, 6, FH - 15, SLOT);
        rect(g, x + FW, y + 10, 6, 1, SLOT_TOP);

        // 10 fluid segments + 3 px green->yellow->orange level column.
        int top = y + 11;
        int bottom = y + FH - 6;
        float seg = (bottom - top) / 10F;
        float filled = level * 10F;

        for (int i = 0; i < 10; i++) {
            int b = Math.round(bottom - i * seg);
            int t = Math.round(bottom - (i + 1) * seg) + 1;
            int sh = b - t;
            rect(g, x + 5, t, 9, sh, OFF);
            if (has && i < filled) {
                float part = Math.min(1F, filled - i);
                int hh = Math.max(1, Math.round(sh * part));
                drawFluid(g, x + 5, b - hh, 9, hh, stack);
            } else if (!has && shown != null) {
                drawStripes(g, shown, x + 5, t, 9, sh);
            }
            rect(g, x + 15, t, 3, sh, has && i < filled ? LEVEL_COLS[i] : OFF);
        }

        // Ticks on the right edge of the steel frame: gold at 0 / 50 / 100%.
        for (int i = 0; i <= 10; i++) {
            int ty = Math.round(bottom - (bottom - top) * i / 10F);
            rect(g, x + FW - 3, ty, 2, 1, i % 5 == 0 ? 0xFFD9A834 : 0xFF282C34);
        }

        // Nameplate filled with the fluid's own texture (or pinned fluid).
        if (shown != null) {
            FluidStack plateStack = has ? stack : new FluidStack(shown, 1000);
            drawFluid(g, x + 4, y + 3, FW - 13, 4, plateStack);
        }

        // Double chevron pointer << in side track.
        if (has || shown != null) {
            int py = Math.round(bottom - (bottom - top) * level);
            drawDoubleChevron(g, x + FW, py, col);
        }

        // Bottom pixel percentage digits.
        int pct = Math.clamp(Math.round(level * 100F), 0, 100);
        drawPercentage(g, x + FW / 2, y + FH + 2, pct, col);
    }

    public static void drawCompact(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            FluidStack stack,
            int capacity,
            boolean unused
    ) {
        if (w <= 0 || h <= 0) {
            return;
        }
        if (w < 7 || h < 12) {
            rect(g, x, y, w, h, 0xFF1E2024);
            return;
        }

        boolean has = stack != null && !stack.isEmpty() && stack.getAmount() > 0;
        float level = !has || capacity <= 0 ? 0F : Math.min(1F, (float) stack.getAmount() / capacity);
        int col = statusColor(stack, capacity, null);

        // Bolted steel beveled frame matching GuiEnergyGaugeSC.
        g.fillGradient(x, y, x + w, y + h, 0xFFAAB0BA, 0xFF747A84);
        rect(g, x + 1, y + 1, w - 2, 1, 0xFFD0D6E0);
        rect(g, x + 1, y + 1, 1, h - 2, 0xFFC4CAD4);
        rect(g, x + 1, y + h - 2, w - 2, 1, 0xFF565A62);
        rect(g, x + w - 2, y + 1, 1, h - 2, 0xFF5C6068);
        rect(g, x, y, w, 1, 0xFF1E2024);
        rect(g, x, y + h - 1, w, 1, 0xFF1E2024);
        rect(g, x, y, 1, h, 0xFF1E2024);
        rect(g, x + w - 1, y, 1, h, 0xFF1E2024);

        // Top status lamp with subtle glow.
        int lx = x + (w - 4) / 2;
        int ly = y + 2;
        if (!unused) {
            rect(g, lx - 1, ly - 1, 6, 6, (col & 0xFFFFFF) | 0x48000000);
        }
        rect(g, lx, ly, 4, 4, 0xFF121214);
        rect(g, lx + 1, ly + 1, 2, 2, unused ? 0xFF3C3C3C : col);
        if (!unused) {
            rect(g, lx + 1, ly + 1, 1, 1, 0xFF000000 | ((col & 0xFFFFFF) | 0x808080));
        }

        // Recessed well.
        int sx = x + 2;
        int sy = y + 8;
        int sw = w - 4;
        int sh = h - 10;
        rect(g, sx, sy, sw, sh, DARK);
        rect(g, sx, sy, sw, 1, 0xFF3A3E46);
        rect(g, sx, sy, 1, sh, 0xFF3A3E46);
        rect(g, sx, sy + sh - 1, sw, 1, 0xFFDCE2EA);
        rect(g, sx + sw - 1, sy, 1, sh, 0xFFC8CED8);

        int left = sx + 1;
        int fw = Math.max(1, sw - 4);
        int colX = sx + sw - 2;
        int top = sy + 1;
        int bottom = sy + sh - 1;

        if (unused) {
            for (int j = top; j < bottom; j++) {
                for (int i = left; i < sx + sw - 1; i++) {
                    if ((i + j) % 3 == 0) {
                        rect(g, i, j, 1, 1, 0xFF30343C);
                    }
                }
            }
            return;
        }

        int n = Math.max(3, (bottom - top + 1) / 4);
        float seg = (bottom - top) / (float) n;
        float filled = level * n;

        for (int i = 0; i < n; i++) {
            int b = Math.round(bottom - i * seg);
            int t = Math.round(bottom - (i + 1) * seg) + 1;
            int segH = b - t;
            boolean on = has && i < filled;
            rect(g, left, t, fw, segH, OFF);
            if (on) {
                float part = Math.min(1F, filled - i);
                int hh = Math.max(1, Math.round(segH * part));
                drawFluid(g, left, b - hh, fw, hh, stack);
            }
            int li = Math.min(LEVEL_COLS.length - 1, i * LEVEL_COLS.length / n);
            rect(g, colX, t, 1, segH, on ? LEVEL_COLS[li] : OFF);
        }

        // Gold ticks at 0 / 50 / 100% along the right edge of the frame.
        for (int i = 0; i <= 10; i++) {
            int ty = Math.round(bottom - 1 - (bottom - 1 - top) * i / 10F);
            rect(g, x + w - 2, ty, 1, 1, i % 5 == 0 ? 0xFFF0C450 : 0xFF3C4048);
        }
    }

    public static int colourOf(@Nullable Fluid fluid) {
        if (fluid == null || fluid == Fluids.EMPTY) {
            return 0xFF9098A8;
        }
        if (fluid == Fluids.WATER) {
            return 0xFF3F76E4;
        }
        if (fluid == Fluids.LAVA) {
            return 0xFFFF6010;
        }
        int tint = IClientFluidTypeExtensions.of(fluid).getTintColor();
        return (tint & 0xFFFFFF) == 0xFFFFFF ? 0xFF9098A8 : (0xFF000000 | (tint & 0xFFFFFF));
    }

    private static void rect(GuiGraphics g, int x, int y, int w, int h, int c) {
        if (w > 0 && h > 0) {
            g.fill(x, y, x + w, y + h, c);
        }
    }

    private static void drawPadlock(GuiGraphics g, int cx, int cy) {
        rect(g, cx - 2, cy - 5, 5, 1, 0xFFB8C0CB);
        rect(g, cx - 2, cy - 5, 1, 4, 0xFFB8C0CB);
        rect(g, cx + 2, cy - 5, 1, 4, 0xFFB8C0CB);
        rect(g, cx - 3, cy - 1, 7, 5, 0xFFD9A834);
        rect(g, cx, cy + 1, 1, 2, 0xFF3A2A08);
    }

    private static void drawStripes(GuiGraphics g, Fluid f, int x, int y, int w, int h) {
        int c = 0x70000000 | (colourOf(f) & 0xFFFFFF);
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                if ((x + i + y + j) % 4 == 0) {
                    rect(g, x + i, y + j, 1, 1, c);
                }
            }
        }
    }

    private static void drawDoubleChevron(GuiGraphics g, int x, int py, int col) {
        for (int k = 0; k <= 3; k += 3) {
            rect(g, x + k, py, 1, 1, col);
            rect(g, x + k + 1, py - 1, 1, 1, col);
            rect(g, x + k + 2, py - 2, 1, 1, col);
            rect(g, x + k + 1, py + 1, 1, 1, col);
            rect(g, x + k + 2, py + 2, 1, 1, col);
        }
    }

    private static void drawFluid(GuiGraphics g, int fx, int fy, int fw, int fh, FluidStack stack) {
        if (fw <= 0 || fh <= 0 || stack.isEmpty()) {
            return;
        }
        IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(stack.getFluid());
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
            rect(g, fx, fy, fw, fh, 0xFF000000 | (tint & 0xFFFFFF));
        }
    }

    private static void drawPercentage(GuiGraphics g, int centerX, int y, int percent, int color) {
        percent = Math.clamp(percent, 0, 100);
        int digits = percent >= 100 ? 3 : percent >= 10 ? 2 : 1;
        int width = digits * 4 + 3;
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

    private static void drawGlyph(GuiGraphics g, int x, int y, int glyph, int color) {
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 3; col++) {
                int bit = 14 - row * 3 - col;
                if ((glyph & (1 << bit)) != 0) {
                    g.fill(x + col, y + row, x + col + 1, y + row + 1, color);
                }
            }
        }
    }
}
