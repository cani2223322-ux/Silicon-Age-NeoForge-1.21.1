package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.SiliconAgeMod;
import com.sc.fluid.SCFluidId;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 1 (Канон 1.7.10) fluid & gas tank standard across all Silicon Age GUIs:
 * - Outer bolted steel frame matching GuiEnergyGaugeSC.
 * - Top fluid-tinted metallic header bar with corner screws and centered glowing LED.
 * - Dark glass chamber with glossy segmented fluid column, red->orange->yellow->green
 *   right-hand level column, gold 0/50/100% + minor tick ruler, and glowing chevron pointer <<.
 * - Bottom recessed dark LCD percentage readout (75% / 50% / 30% / 0%).
 */
public final class GuiTankGaugeSC {

    public static final int WIDTH = 31, HEIGHT = 70;
    private static final int FW = 24, FH = 62;

    private static final int STEEL = 0xFF787E88;
    private static final int STEEL_HI = 0xFFCED5DF;
    private static final int STEEL_SH = 0xFF464C56;
    private static final int DARK = 0xFF0A141E;
    private static final int OFF = 0xFF152230;
    private static final int SLOT = 0xFF28323E;
    private static final int SLOT_TOP = 0xFF1A222B;

    public static final int GREEN = 0xFF5AE66E;
    public static final int ORANGE = 0xFFFF9628;
    public static final int RED = 0xFFE63C3C;
    public static final int BLUE = 0xFF66B8FF;
    public static final int YELLOW = 0xFFF0DC46;

    // Approved Canon 1.7.10 bottom-to-top level gradient: RED -> ORANGE -> YELLOW -> GREEN.
    private static final int[] LEVEL_COLS = {
            RED, RED, ORANGE, ORANGE, YELLOW, YELLOW, GREEN, GREEN, GREEN, GREEN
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

    private static final Map<String, Integer> SC_FLUID_COLORS = buildFluidColorMap();

    private static Map<String, Integer> buildFluidColorMap() {
        Map<String, Integer> map = new HashMap<>();
        for (SCFluidId id : SCFluidId.values()) {
            map.put(id.id(), id.colorArgb());
            map.put(id.flowingId(), id.colorArgb());
        }
        return map;
    }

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
        float level = !has || capacity <= 0 ? 0F : Math.min(1F, (float) stack.getAmount() / capacity);
        // Pass 1: batched frame, header, dark glass well, OFF slots, ticks, chevron & LCD readout
        g.drawManaged(() -> drawImpl(g, x, y, stack, capacity, pinned, locked));
        // Pass 2 (after Pass 1 flushes!): vibrant fluid sprites + 3D cylindrical specular highlights on top!
        if (!locked && has) {
            int wellX = x + 3;
            int wellY = y + 9;
            int wellH = FH - 11;
            int top = wellY + 1;
            int bottom = wellY + wellH - 1;
            float seg = (bottom - top) / 10F;
            float filled = level * 10F;
            for (int i = 0; i < 10; i++) {
                if (i >= filled) break;
                int b = Math.round(bottom - i * seg);
                int t = Math.round(bottom - (i + 1) * seg) + 1;
                int sh = Math.max(1, b - t);
                float part = Math.min(1F, filled - i);
                int hh = Math.max(1, Math.round(sh * part));
                drawGlossyFluid(g, wellX + 1, b - hh, 10, hh, stack);
            }
        }
    }

    private static void drawImpl(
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
        int fluidCol = shown != null ? brighten(colourOf(shown), 1.18F) : RED;
        int ledCol = has ? fluidCol : statusColor(stack, capacity, pinned);

        // Outer bolted steel frame (24 x 70 total including recessed % LCD footer).
        drawSteelFrame(g, x, y, FW, HEIGHT);

        // Top fluid-tinted header bar with corner bolts & centered LED.
        drawHeaderBar(g, x + 2, y + 2, FW - 4, 6, shown, has, locked, ledCol);

        // Main dark glass well + bottom recessed % LCD window.
        int wellX = x + 3;
        int wellY = y + 9;
        int wellW = FW - 6;
        int wellH = FH - 11;
        rect(g, wellX, wellY, wellW, wellH, DARK);
        rect(g, wellX, wellY, wellW, 1, 0xFF283440);
        rect(g, wellX, wellY, 1, wellH, 0xFF283440);

        // Bottom recessed % LCD box.
        int lcdY = y + HEIGHT - 9;
        rect(g, x + 2, lcdY, FW - 4, 7, 0xFF08111A);
        rect(g, x + 2, lcdY, FW - 4, 1, 0xFF28323E);

        if (locked) {
            drawPadlock(g, x + FW / 2, y + FH / 2 + 2);
            drawGlyph(g, x + 5, lcdY + 1, DASH, 0xFF787E88);
            drawGlyph(g, x + 9, lcdY + 1, DASH, 0xFF787E88);
            drawGlyph(g, x + 13, lcdY + 1, DASH, 0xFF787E88);
            return;
        }

        // Side chevron track (6 px wide) to the right of the steel frame.
        rect(g, x + FW, wellY + 1, 6, wellH - 2, SLOT);
        rect(g, x + FW, wellY + 1, 6, 1, SLOT_TOP);

        // 10 glossy fluid segments + 3 px red->orange->yellow->green level strip.
        int top = wellY + 1;
        int bottom = wellY + wellH - 1;
        float seg = (bottom - top) / 10F;
        float filled = level * 10F;

        for (int i = 0; i < 10; i++) {
            int b = Math.round(bottom - i * seg);
            int t = Math.round(bottom - (i + 1) * seg) + 1;
            int sh = Math.max(1, b - t);
            rect(g, wellX + 1, t, 10, sh, OFF);
            if (!has && shown != null) {
                drawStripes(g, shown, wellX + 1, t, 10, sh);
            }
            rect(g, wellX + 12, t, 3, sh, has && i < filled ? LEVEL_COLS[i] : OFF);
        }

        // Right-edge ticks: gold at 0 / 50 / 100%, light grey minor ticks.
        for (int i = 0; i <= 10; i++) {
            int ty = Math.round(bottom - 1 - (bottom - 1 - top) * i / 10F);
            rect(g, x + FW - 3, ty, 2, 1, i % 5 == 0 ? 0xFFF0C450 : 0xFF687482);
        }

        // Glowing double-chevron pointer << in side track.
        if (has || shown != null) {
            int py = Math.clamp(Math.round(bottom - (bottom - top) * level), top + 2, bottom - 2);
            drawDoubleChevron(g, x + FW, py, has ? brighten(colourOf(shown), 1.35F) : ledCol);
        }

        // Bottom recessed % LCD digits.
        int pct = Math.clamp(Math.round(level * 100F), 0, 100);
        int pctCol = has ? brighten(colourOf(shown), 1.35F) : 0xFFD84848;
        drawPercentage(g, x + FW / 2, lcdY + 1, pct, pctCol);
    }

    /**
     * Approved Canon 1.7.10 tank rendered at any width/height (14..32 px wide, 28..80 px tall):
     * - Fluid-tinted metallic header bar with corner screws and centered glowing LED
     * - Glossy segmented fluid column + red->orange->yellow->green side level column
     * - Gold 0/50/100% + minor tick ruler + glowing chevron pointer at liquid surface
     * - Bottom recessed % digital readout (automatically included when w >= 16 and h >= 34)
     */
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
        // Pass 1: batched frame, header, glass chamber, OFF slots, ticks, chevron & LCD readout
        g.drawManaged(() -> drawCompactImpl(g, x, y, w, h, stack, capacity, unused));
        // Pass 2 (after Pass 1 flushes!): vibrant fluid sprites + 3D cylindrical specular highlights on top!
        if (w < 7 || h < 12 || unused) return;
        boolean has = stack != null && !stack.isEmpty() && stack.getAmount() > 0;
        if (!has || capacity <= 0) return;
        float level = Math.min(1F, (float) stack.getAmount() / capacity);
        int hdrH = h >= 44 ? 6 : 5;
        boolean showPct = w >= 15 && h >= 34;
        int lcdH = showPct ? 7 : 0;
        int sx = x + 2;
        int sy = y + 2 + hdrH + 1;
        int sw = w - 4;
        int sh = h - (2 + hdrH + 1) - (showPct ? lcdH + 3 : 2);
        if (sh < 6) {
            sh = Math.max(4, h - (2 + hdrH + 1) - 2);
        }
        int top = sy + 1;
        int bottom = sy + sh - 1;
        int tickW = sw >= 14 ? 2 : 1;
        int lvlW = sw >= 17 ? 3 : (sw >= 12 ? 2 : 1);
        int left = sx + 1;
        int tickX = sx + sw - 1 - tickW;
        int colX = tickX - 1 - lvlW;
        int fw = Math.max(2, colX - 1 - left);
        int n = sh >= 36 ? 10 : Math.max(4, (bottom - top) / 3);
        float seg = (bottom - top) / (float) n;
        float filled = level * n;
        for (int i = 0; i < n; i++) {
            if (i >= filled) break;
            int b = Math.round(bottom - i * seg);
            int t = Math.round(bottom - (i + 1) * seg) + 1;
            int segH = Math.max(1, b - t);
            float part = Math.min(1F, filled - i);
            int hh = Math.max(1, Math.round(segH * part));
            drawGlossyFluid(g, left, b - hh, fw, hh, stack);
        }
    }

    private static void drawCompactImpl(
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
        Fluid shown = has ? stack.getFluid() : null;
        float level = !has || capacity <= 0 ? 0F : Math.min(1F, (float) stack.getAmount() / capacity);
        int fluidCol = shown != null ? brighten(colourOf(shown), 1.25F) : RED;
        int ledCol = unused ? 0xFF3C3C3C : (has ? fluidCol : RED);

        // Outer bolted steel frame matching GuiEnergyGaugeSC.
        drawSteelFrame(g, x, y, w, h);

        // Top fluid-tinted header bar with corner screws & centered LED.
        int hdrH = h >= 44 ? 6 : 5;
        drawHeaderBar(g, x + 2, y + 2, w - 4, hdrH, shown, has, unused, ledCol);

        // Reserve recessed % LCD window at bottom whenever the tank has room (w >= 15, h >= 34).
        boolean showPct = !unused && w >= 15 && h >= 34;
        int lcdH = showPct ? 7 : 0;

        // Recessed dark glass chamber.
        int sx = x + 2;
        int sy = y + 2 + hdrH + 1;
        int sw = w - 4;
        int sh = h - (2 + hdrH + 1) - (showPct ? lcdH + 3 : 2);
        if (sh < 6) {
            showPct = false;
            sh = Math.max(4, h - (2 + hdrH + 1) - 2);
        }

        rect(g, sx, sy, sw, sh, DARK);
        rect(g, sx, sy, sw, 1, 0xFF283440);
        rect(g, sx, sy, 1, sh, 0xFF283440);
        rect(g, sx, sy + sh - 1, sw, 1, 0xFF98A4B2);
        rect(g, sx + sw - 1, sy, 1, sh, 0xFF8894A2);

        int top = sy + 1;
        int bottom = sy + sh - 1;

        if (unused) {
            for (int j = top; j < bottom; j++) {
                for (int i = sx + 1; i < sx + sw - 1; i++) {
                    if ((i + j) % 3 == 0) {
                        rect(g, i, j, 1, 1, 0xFF2C3440);
                    }
                }
            }
            return;
        }

        // Column widths inside the glass chamber:
        // [1px pad][fluid column][1px gap][level bar 1..3px][1px gap][ticks 2px]
        int tickW = sw >= 14 ? 2 : 1;
        int lvlW = sw >= 17 ? 3 : (sw >= 12 ? 2 : 1);
        int left = sx + 1;
        int tickX = sx + sw - 1 - tickW;
        int colX = tickX - 1 - lvlW;
        int fw = Math.max(2, colX - 1 - left);

        int n = sh >= 36 ? 10 : Math.max(4, (bottom - top) / 3);
        float seg = (bottom - top) / (float) n;
        float filled = level * n;

        for (int i = 0; i < n; i++) {
            int b = Math.round(bottom - i * seg);
            int t = Math.round(bottom - (i + 1) * seg) + 1;
            int segH = Math.max(1, b - t);
            boolean on = has && i < filled;
            rect(g, left, t, fw, segH, OFF);
            int li = Math.min(LEVEL_COLS.length - 1, i * LEVEL_COLS.length / n);
            rect(g, colX, t, lvlW, segH, on ? LEVEL_COLS[li] : OFF);
        }

        // Gold ticks at 0 / 50 / 100% + light minor ticks inside the right tick column.
        int tickSteps = sh >= 32 ? 10 : 4;
        for (int i = 0; i <= tickSteps; i++) {
            int ty = Math.round(bottom - 1 - (bottom - 1 - top) * i / (float) tickSteps);
            boolean major = (i == 0 || i == tickSteps || i * 2 == tickSteps);
            int tw = major ? tickW : 1;
            rect(g, tickX + (tickW - tw), ty, tw, 1, major ? 0xFFF0C450 : 0xFF687482);
        }

        // Glowing chevron marker < / << right at the liquid surface.
        if (has) {
            int py = Math.clamp(Math.round(bottom - (bottom - top) * level), top + 1, bottom - 2);
            int chevCol = brighten(colourOf(shown), 1.45F);
            rect(g, tickX, py, 1, 1, chevCol);
            if (tickW >= 2) {
                rect(g, tickX + 1, py - 1, 1, 1, chevCol);
                rect(g, tickX + 1, py + 1, 1, 1, chevCol);
            }
        }

        // Bottom recessed % LCD readout window.
        if (showPct) {
            int lcdY = y + h - lcdH - 2;
            rect(g, x + 2, lcdY, w - 4, lcdH, 0xFF08111A);
            rect(g, x + 2, lcdY, w - 4, 1, 0xFF28323E);
            rect(g, x + 2, lcdY + lcdH - 1, w - 4, 1, 0xFF6A7482);
            int pct = Math.clamp(Math.round(level * 100F), 0, 100);
            int pctCol = has ? brighten(colourOf(shown), 1.38F) : 0xFFD84848;
            drawPercentage(g, x + w / 2, lcdY + 1, pct, pctCol);
        }
    }

    private static void drawSteelFrame(GuiGraphics g, int x, int y, int w, int h) {
        g.fillGradient(x, y, x + w, y + h, 0xFFAAB2BC, 0xFF6C7480);
        rect(g, x + 1, y + 1, w - 2, 1, STEEL_HI);
        rect(g, x + 1, y + 1, 1, h - 2, 0xFFC2CAD4);
        rect(g, x + 1, y + h - 2, w - 2, 1, STEEL_SH);
        rect(g, x + w - 2, y + 1, 1, h - 2, 0xFF525862);
        rect(g, x, y, w, 1, 0xFF1A1E24);
        rect(g, x, y + h - 1, w, 1, 0xFF1A1E24);
        rect(g, x, y, 1, h, 0xFF1A1E24);
        rect(g, x + w - 1, y, 1, h, 0xFF1A1E24);
    }

    private static void drawHeaderBar(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            @Nullable Fluid shown,
            boolean has,
            boolean dim,
            int ledCol
    ) {
        int base = (!dim && shown != null) ? darken(colourOf(shown), 0.72F) : 0xFF3E4652;
        int hi = (!dim && shown != null) ? brighten(colourOf(shown), 1.05F) : 0xFF586270;
        int sh = (!dim && shown != null) ? darken(colourOf(shown), 0.42F) : 0xFF282E38;

        rect(g, x, y, w, h, base);
        rect(g, x, y, w, 1, hi);
        rect(g, x, y + h - 1, w, 1, sh);

        // Corner bolts on header bar when wide enough.
        if (w >= 12) {
            rect(g, x + 1, y + h / 2, 1, 1, 0xFF1A2028);
            rect(g, x + w - 2, y + h / 2, 1, 1, 0xFF1A2028);
        }

        // Centered glowing LED jewel.
        int lx = x + (w - 4) / 2;
        int ly = y + (h - 4) / 2;
        if (!dim) {
            rect(g, lx - 1, ly, 6, 4, (ledCol & 0xFFFFFF) | 0x44000000);
        }
        rect(g, lx, ly, 4, 4, 0xFF10141A);
        rect(g, lx + 1, ly + 1, 2, 2, dim ? 0xFF3C3C3C : ledCol);
        if (!dim && has) {
            rect(g, lx + 1, ly + 1, 1, 1, brighten(ledCol, 1.45F));
        }
    }

    public static int colourOf(@Nullable Fluid fluid) {
        if (fluid == null || fluid == Fluids.EMPTY) {
            return 0xFF9098A8;
        }
        if (fluid == Fluids.WATER) {
            return 0xFF3B92EE;
        }
        if (fluid == Fluids.LAVA) {
            return 0xFFFF6818;
        }
        ResourceLocation key = BuiltInRegistries.FLUID.getKey(fluid);
        if (SiliconAgeMod.MODID.equals(key.getNamespace())) {
            Integer scCol = SC_FLUID_COLORS.get(key.getPath());
            if (scCol != null) {
                return 0xFF000000 | (scCol & 0xFFFFFF);
            }
        }
        int tint = IClientFluidTypeExtensions.of(fluid).getTintColor();
        return (tint & 0xFFFFFF) == 0xFFFFFF ? 0xFF66CCE0 : (0xFF000000 | (tint & 0xFFFFFF));
    }

    private static int brighten(int argb, float factor) {
        int r = Math.min(255, Math.round(((argb >> 16) & 255) * factor));
        int gr = Math.min(255, Math.round(((argb >> 8) & 255) * factor));
        int b = Math.min(255, Math.round((argb & 255) * factor));
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    private static int darken(int argb, float factor) {
        int r = Math.clamp(Math.round(((argb >> 16) & 255) * factor), 0, 255);
        int gr = Math.clamp(Math.round(((argb >> 8) & 255) * factor), 0, 255);
        int b = Math.clamp(Math.round((argb & 255) * factor), 0, 255);
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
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

    private static void drawGlossyFluid(GuiGraphics g, int fx, int fy, int fw, int fh, FluidStack stack) {
        // Vibrant base fill guarantees even translucent gases (O2, Ar, H2, Cl2) glow clearly in dark glass chambers
        rect(g, fx, fy, fw, fh, colourOf(stack.getFluid()));
        drawFluid(g, fx, fy, fw, fh, stack);
        if (fw >= 4) {
            // Subtle 3D cylindrical glass specular highlight on left & depth shadow on right.
            rect(g, fx, fy, 1, fh, 0x48FFFFFF);
            rect(g, fx + 1, fy, 1, fh, 0x24FFFFFF);
            rect(g, fx + fw - 1, fy, 1, fh, 0x38000000);
        }
        if (fh >= 2) {
            rect(g, fx, fy, fw, 1, 0x34FFFFFF);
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

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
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
                RenderSystem.disableBlend();
            }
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
