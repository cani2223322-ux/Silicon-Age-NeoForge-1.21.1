package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.SiliconAgeMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Reusable 2.5D cutaway scene renderer for Silicon Age NeoForge 1.21.1 GUIs.
 * Draws high-detail RGBA sprites from assets/siliconage/textures/gui/scenes/<id>_on.png
 * and <id>_off.png (zero GL11, shader-safe), with optional live animation overlays.
 */
public final class Gui25DSceneSC {

    private static final Map<String, ResourceLocation> CACHE = new HashMap<>();

    private Gui25DSceneSC() {
    }

    public static ResourceLocation tex(String id, boolean active) {
        String key = id + (active ? "_on" : "_off");
        return CACHE.computeIfAbsent(
                key,
                k -> ResourceLocation.fromNamespaceAndPath(
                        SiliconAgeMod.MODID, "textures/gui/scenes/" + k + ".png"
                )
        );
    }

    /**
     * Draws the 2.5D sprite fitted cleanly inside (x, y, w, h) preserving aspect ratio
     * when srcW/srcH are provided, with subtle dimming when power is OFF.
     */
    public static void draw(
            GuiGraphics g,
            String id,
            int srcW,
            int srcH,
            int x,
            int y,
            int w,
            int h,
            boolean active,
            boolean powerOn
    ) {
        drawFit(g, tex(id, active), srcW, srcH, x, y, w, h, powerOn);
    }

    /**
     * Draws a specific pre-cutout shell (e.g. solid_fuel_off.png with transparent firebox arch)
     * so live procedural flames or plasma can render BEHIND opaque grate bars or glass frames.
     */
    public static void drawShell(
            GuiGraphics g,
            String id,
            int srcW,
            int srcH,
            int x,
            int y,
            int w,
            int h,
            boolean powerOn
    ) {
        drawFit(g, tex(id, false), srcW, srcH, x, y, w, h, powerOn);
    }

    /**
     * Draws stretched exactly to (x, y, w, h) — useful for rectangular panels like solar sky or wireless horizon.
     */
    public static void drawStretch(
            GuiGraphics g,
            String id,
            int srcW,
            int srcH,
            int x,
            int y,
            int w,
            int h,
            boolean active,
            boolean powerOn
    ) {
        if (w <= 0 || h <= 0) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (!powerOn) {
            RenderSystem.setShaderColor(0.68F, 0.72F, 0.80F, 1.0F);
        }
        try {
            g.blit(tex(id, active), x, y, w, h, 0.0F, 0.0F, srcW, srcH, srcW, srcH);
        } finally {
            if (!powerOn) {
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
            RenderSystem.disableBlend();
        }
    }

    private static void drawFit(
            GuiGraphics g,
            ResourceLocation loc,
            int srcW,
            int srcH,
            int x,
            int y,
            int w,
            int h,
            boolean powerOn
    ) {
        if (w <= 0 || h <= 0 || srcW <= 0 || srcH <= 0) {
            return;
        }
        float scale = Math.min((float) w / srcW, (float) h / srcH);
        int dw = Math.max(1, Math.round(srcW * scale));
        int dh = Math.max(1, Math.round(srcH * scale));
        int dx = x + (w - dw) / 2;
        int dy = y + (h - dh) / 2;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (!powerOn) {
            RenderSystem.setShaderColor(0.68F, 0.72F, 0.80F, 1.0F);
        }
        try {
            g.blit(loc, dx, dy, dw, dh, 0.0F, 0.0F, srcW, srcH, srcW, srcH);
        } finally {
            if (!powerOn) {
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
            RenderSystem.disableBlend();
        }
    }

    /** Animated dancing multi-layer fire rendered inside a firebox rect (behind an opaque grate cutout). */
    public static void drawLiveFire(GuiGraphics g, int x, int y, int w, int h, float anim, boolean lit, boolean powerOn) {
        g.fill(x, y, x + w, y + h, lit ? 0xFF3E0F06 : (powerOn ? 0xFF141216 : 0xFF0A0C10));
        if (!lit) {
            for (int px = x + 2; px < x + w - 2; px += 4) {
                g.fill(px, y + h - 2, px + 2, y + h, powerOn ? 0xFF3A1A14 : 0xFF1D1F24);
            }
            return;
        }
        int pulse = (int) (Math.sin(anim * 0.45F) * 16);
        int glowCol = 0xFF000000 | (Math.clamp(195 + pulse, 165, 240) << 16) | (48 << 8) | 10;
        g.fill(x + 1, y + 2, x + w - 1, y + h - 1, glowCol);

        for (int px = x + 1; px < x + w - 1; px += 2) {
            float wave = (float) Math.abs(Math.sin(anim * 0.72F + px * 0.55F));
            float wave2 = (float) Math.abs(Math.cos(anim * 0.48F - px * 0.37F));
            int flameH = Math.max(4, Math.round((h - 2) * (0.45F + 0.55F * (wave * 0.65F + wave2 * 0.35F))));
            g.fill(px, y + h - flameH, px + 2, y + h, 0xFFFF6614);
            int innerH = Math.max(2, flameH - 3);
            g.fill(px, y + h - innerH, px + 2, y + h, 0xFFFFC832);
            if (flameH > 7) {
                g.fill(px, y + h - Math.max(2, innerH - 3), px + 1, y + h, 0xFFFFF49A);
            }
        }
        for (int i = 0; i < 4; i++) {
            int ex = x + 2 + ((i * 7 + (int) (anim * 0.5F)) % Math.max(2, w - 4));
            int ey = y + h - 3 - (((int) (anim * 1.1F + i * 5)) % Math.max(3, h - 4));
            g.fill(ex, ey, ex + 1, ey + 1, 0xFFFFE478);
        }
    }

    /** Animated electric / plasma sparks dancing around an active machine core or dynamo coil. */
    public static void drawSparks(GuiGraphics g, int cx, int cy, int rx, int ry, float anim, int color, int count) {
        int core = 0xEEFFFFFF;
        for (int i = 0; i < count; i++) {
            float ang = anim * 0.32F + i * (6.28318F / Math.max(1, count));
            int sx = cx + Math.round((float) Math.cos(ang) * rx);
            int sy = cy + Math.round((float) Math.sin(ang * 1.3F) * ry);
            g.fill(sx - 1, sy - 1, sx + 2, sy + 2, (color & 0x00FFFFFF) | 0x66000000);
            g.fill(sx, sy, sx + 1, sy + 1, core);
        }
    }

    /** Animated rising bubbles or vapor wisps inside a chemical/reactor/electrolysis vessel. */
    public static void drawBubbles(GuiGraphics g, int x, int y, int w, int h, float anim, int color, int count) {
        if (w < 4 || h < 4) {
            return;
        }
        for (int i = 0; i < count; i++) {
            int bx = x + 1 + ((i * 7 + (int) Math.round(Math.sin(anim * 0.28F + i) * 2)) % Math.max(2, w - 2));
            int by = y + h - 2 - (((int) (anim * 1.1F + i * 6)) % Math.max(2, h - 2));
            g.fill(bx, by, bx + 2, by + 2, (color & 0x00FFFFFF) | 0xAA000000);
            g.fill(bx, by, bx + 1, by + 1, 0xDDFFFFFF);
        }
    }

    /** Animated pulsing glow aura around a plasma core, laser focus, or singularity. */
    public static void drawPulseAura(GuiGraphics g, int cx, int cy, int r, float anim, int color) {
        float p = 0.5F + 0.5F * (float) Math.sin(anim * 0.42F);
        int rr = Math.max(2, Math.round(r * (0.75F + 0.30F * p)));
        int a1 = Math.clamp(Math.round(36 + 34 * p), 16, 90);
        int a2 = Math.clamp(Math.round(64 + 56 * p), 32, 140);
        g.fill(cx - rr, cy - rr, cx + rr + 1, cy + rr + 1, (a1 << 24) | (color & 0x00FFFFFF));
        int r2 = Math.max(1, rr / 2);
        g.fill(cx - r2, cy - r2, cx + r2 + 1, cy + r2 + 1, (a2 << 24) | (color & 0x00FFFFFF));
    }

    /** Animated vertical or horizontal laser / ion / EUV exposure beam. */
    public static void drawVerticalBeam(GuiGraphics g, int cx, int y0, int y1, float anim, int color) {
        if (y1 <= y0) {
            return;
        }
        int pulse = (int) (anim * 1.4F) % 3;
        g.fill(cx - 2, y0, cx + 3, y1, (color & 0x00FFFFFF) | 0x44000000);
        g.fill(cx - 1, y0, cx + 2, y1, (color & 0x00FFFFFF) | 0xAA000000);
        g.fill(cx, y0, cx + 1, y1, 0xEEFFFFFF);
        int dotY = y0 + (((int) (anim * 2.2F)) % Math.max(2, y1 - y0));
        g.fill(cx - 1 - (pulse == 0 ? 1 : 0), dotY, cx + 2 + (pulse == 0 ? 1 : 0), dotY + 2, 0xFFFFFFFF);
    }

    /** Animated horizontal energy flow pulse along a shaft, bus, or beamline. */
    public static void drawFlowPackets(GuiGraphics g, int x0, int x1, int y, float anim, int color, int count) {
        int span = x1 - x0;
        if (span < 4) {
            return;
        }
        for (int i = 0; i < count; i++) {
            int px = x0 + (((int) (anim * 1.6F + i * (span / Math.max(1, count)))) % span);
            g.fill(px, y, Math.min(x1, px + 3), y + 2, (color & 0x00FFFFFF) | 0xCC000000);
            g.fill(px + 1, y, Math.min(x1, px + 2), y + 1, 0xFFFFFFFF);
        }
    }
}
