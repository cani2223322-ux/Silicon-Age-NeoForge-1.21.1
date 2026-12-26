package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Exact 1.7.10 high-detail circular multi-layer Stargate vortex renderer ported cleanly to NeoForge 1.21.1
 * (PoseStack + RenderType.entityTranslucent + RenderType.lines, shader-safe, zero square corners!):
 * - 48-segment circular disc with living wavy rim (rimNoise) fading smoothly to alpha=0 at the edge.
 * - Dark circular backing disc so the vortex pops vividly against bright sky.
 * - Optional rotating deep starfield (vortex_stars.png) for 7x7 Space Bridges.
 * - 4 depth-stacked spiral layers (vortex_spiral.png) turning faster deeper inside -> true 3D tunnel effect!
 * - Dark central abyssal core (vortex_glow.png) between deep & front spiral layers.
 * - Soft circular glow halo, glowing wavy rim band, and live crackling emerald lightning arcs along the rim.
 * Shared by BOTH BridgeRendererSC (End A inside the ring) and BridgeVortexRendererSC (End B ringless return portal).
 */
public final class BridgeVortexDrawSC {

    private static final ResourceLocation TEX_SPIRAL = SiliconAgeMod.id("textures/fx/vortex_spiral.png");
    private static final ResourceLocation TEX_STARS = SiliconAgeMod.id("textures/fx/vortex_stars.png");
    private static final ResourceLocation TEX_GLOW = SiliconAgeMod.id("textures/fx/vortex_glow.png");

    private static final int SEG = 48;
    private static final float INNER = 0.72F;
    private static final float RIM_WAVE = 0.065F;
    private static final float DEPTH = 0.036F;
    private static final float[] SPEED = {0.48F, 0.74F, 1.05F, 1.50F};
    private static final float[] ZOOM = {1.00F, 1.18F, 1.40F, 1.70F};
    private static final float[] ALPHA = {0.92F, 0.62F, 0.48F, 0.36F};

    private BridgeVortexDrawSC() {}

    /**
     * Draws the full circular multi-layer vortex centered at the current PoseStack origin (0, 0, 0).
     * Assumes PoseStack is already rotated so local +Z is the portal normal (XY is the disc plane).
     *
     * @param worldCenter world coordinates of the portal center (used to orient tunnel depth away from viewer)
     * @param axis        X means portal spans X (normal along Z); Z means portal spans Z (normal along X)
     * @param openingSize 3 for 5x5 Ground Bridge, 5 for 7x7 Space Bridge
     * @param space       true for 7x7 Space Bridge (adds deep rotating starfield)
     * @param ringless    true for End B (destination without ring: stronger rim glow & 4 lightning arcs)
     * @param seed        deterministic phase seed per portal position
     */
    public static void draw(
            PoseStack pose,
            MultiBufferSource buffers,
            Vec3 worldCenter,
            Direction.Axis axis,
            int openingSize,
            boolean space,
            boolean ringless,
            long seed
    ) {
        long ms = System.currentTimeMillis();
        double t = (ms % 3_600_000L) / 1000.0D;
        float br = 0.90F + 0.10F * (float) Math.sin(t * 2.2D);

        // Radius slightly smaller inside a ring so it nests cleanly inside the frame; full lively disc when ringless!
        double rad = openingSize * 0.5D * (ringless ? 1.08D : 0.98D);

        // Determine which side of the disc the camera is on so the 4 spiral layers always recede AWAY from the viewer!
        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double camDot = (axis == Direction.Axis.X)
                ? (camPos.z - worldCenter.z)
                : (worldCenter.x - camPos.x); // matches RY(-90 deg) where local +Z maps to world -X
        float side = camDot >= 0.0D ? 1.0F : -1.0F;

        // Emerald-green / dark-green 1.7.10 palette (Space gets richer emerald-teal tint + starfield)
        float colR = space ? 0.22F : 0.28F;
        float colG = space ? 0.98F : 1.00F;
        float colB = space ? 0.66F : 0.48F;

        // Strict sequential MultiBufferSource passes (Sodium/EMI safe: never interleave buffers!)
        // 1. Deep dark-emerald circular backing disc
        VertexConsumer glowVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_GLOW));
        drawSolidCircularDisc(pose, glowVc, rad, -side * DEPTH * 4.4F,
                colR * 0.14F, colG * 0.24F, colB * 0.18F, 0.84F, t, seed);

        // 2. Deep rotating starfield inside 7x7 Space Bridge
        if (space) {
            VertexConsumer starsVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_STARS));
            drawTexturedCircularDisc(pose, starsVc, rad * 0.95D, -side * DEPTH * 4.0F,
                    t * 0.14D, 1.10F, 0.72F, 1.00F, 0.85F, 0.88F * br, t, seed);
        }

        // 3. Deep spiral layers (3, 2)
        VertexConsumer spiralDeepVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_SPIRAL));
        for (int i = ALPHA.length - 1; i >= 2; i--) {
            float k = (1.0F - 0.14F * i) * br;
            drawTexturedCircularDisc(pose, spiralDeepVc, rad * (1.0D - 0.075D * i), -side * DEPTH * i,
                    -t * SPEED[i], ZOOM[i], colR * k, colG * k, colB * k, ALPHA[i], t, seed);
        }

        // 4. Dark central funnel core between deep & front spiral layers
        VertexConsumer coreGlowVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_GLOW));
        drawCenteredGlowQuad(pose, coreGlowVc, rad * 0.58D, -side * DEPTH * 1.55F,
                0.01F, 0.06F, 0.03F, space ? 0.76F : 0.70F);

        // 5. Front spiral layers (1, 0)
        VertexConsumer spiralFrontVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_SPIRAL));
        for (int i = 1; i >= 0; i--) {
            float k = (1.0F - 0.14F * i) * br;
            drawTexturedCircularDisc(pose, spiralFrontVc, rad * (1.0D - 0.075D * i), -side * DEPTH * i,
                    -t * SPEED[i], ZOOM[i], colR * k, colG * k, colB * k, ALPHA[i], t, seed);
        }

        // 6. Soft circular halo glow + glowing circular wavy rim band
        VertexConsumer rimGlowVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_GLOW));
        drawCenteredGlowQuad(pose, rimGlowVc, rad * (ringless ? 1.55D : 1.22D), side * 0.008F,
                colR, colG, colB, (ringless ? 0.34F : 0.22F) * br);
        drawRimBand(pose, rimGlowVc, rad, side, colR, colG, colB, ringless, br, t, seed);

        // 7. Live crackling emerald lightning arcs running along the circular rim
        VertexConsumer linesVc = buffers.getBuffer(RenderType.lines());
        drawRimArcs(pose, linesVc, rad, side, colR, colG, colB, ringless, br, t, ms, seed);
    }

    /** Convenience helper: pushes PoseStack, translates, aligns axis, calls draw(), pops PoseStack. */
    public static void drawAligned(
            PoseStack pose,
            MultiBufferSource buffers,
            double localX, double localY, double localZ,
            Vec3 worldCenter,
            Direction.Axis axis,
            int openingSize,
            boolean space,
            boolean ringless,
            long seed
    ) {
        pose.pushPose();
        pose.translate(localX, localY, localZ);
        if (axis == Direction.Axis.Z) {
            pose.mulPose(Axis.YP.rotationDegrees(-90.0F));
        }
        draw(pose, buffers, worldCenter, axis, openingSize, space, ringless, seed);
        pose.popPose();
    }

    private static float rimNoise(double theta, double t, long seed) {
        double s1 = (seed & 1023L) * 0.0061D;
        double s2 = ((seed >> 10) & 1023L) * 0.0073D;
        double s3 = ((seed >> 20) & 1023L) * 0.0089D;
        double v = 0.50D * Math.sin(3.0D * theta + 1.3D * t + s1)
                + 0.30D * Math.sin(5.0D * theta - 0.9D * t + s2)
                + 0.20D * Math.sin(8.0D * theta + 2.1D * t + s3);
        return (float) Math.clamp(v, -1.0D, 1.0D);
    }

    private static double rimAt(double rad, double theta, double t, long seed) {
        return rad * (1.0D + RIM_WAVE * rimNoise(theta, t, seed));
    }

    private static void drawSolidCircularDisc(
            PoseStack pose, VertexConsumer vc,
            double rad, float depth,
            float r, float g, float b, float a, double t, long seed
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;
        int light = LightTexture.FULL_BRIGHT;
        int cr = c255(r), cg = c255(g), cb = c255(b), ca = c255(a);

        double prevTh = 0.0D, prevR = rimAt(rad, 0.0D, t, seed);
        for (int i = 1; i <= SEG; i++) {
            double th = Math.PI * 2.0D * i / SEG;
            double rr = rimAt(rad, th, t, seed);
            float ix0 = (float) (Math.cos(prevTh) * prevR * INNER);
            float iy0 = (float) (Math.sin(prevTh) * prevR * INNER);
            float ix1 = (float) (Math.cos(th) * rr * INNER);
            float iy1 = (float) (Math.sin(th) * rr * INNER);
            float ox0 = (float) (Math.cos(prevTh) * prevR);
            float oy0 = (float) (Math.sin(prevTh) * prevR);
            float ox1 = (float) (Math.cos(th) * rr);
            float oy1 = (float) (Math.sin(th) * rr);

            // Sample solid bright center pixel (0.5, 0.5) of vortex_glow.png
            addV(m, last, vc, 0.0F, 0.0F, depth, cr, cg, cb, ca, 0.5F, 0.5F, ov, light);
            addV(m, last, vc, 0.0F, 0.0F, depth, cr, cg, cb, ca, 0.5F, 0.5F, ov, light);
            addV(m, last, vc, ix0, iy0, depth, cr, cg, cb, ca, 0.5F, 0.5F, ov, light);
            addV(m, last, vc, ix1, iy1, depth, cr, cg, cb, ca, 0.5F, 0.5F, ov, light);

            // Outer feather fading smoothly to alpha=0 at the wavy circular rim
            addV(m, last, vc, ix0, iy0, depth, cr, cg, cb, ca, 0.5F, 0.5F, ov, light);
            addV(m, last, vc, ox0, oy0, depth, cr, cg, cb, 0, 0.5F, 0.5F, ov, light);
            addV(m, last, vc, ox1, oy1, depth, cr, cg, cb, 0, 0.5F, 0.5F, ov, light);
            addV(m, last, vc, ix1, iy1, depth, cr, cg, cb, ca, 0.5F, 0.5F, ov, light);

            prevTh = th;
            prevR = rr;
        }
    }

    private static void drawTexturedCircularDisc(
            PoseStack pose, VertexConsumer vc,
            double rad, float depth, double rot, float zoom,
            float r, float g, float b, float a, double t, long seed
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;
        int light = LightTexture.FULL_BRIGHT;
        int cr = c255(r), cg = c255(g), cb = c255(b), ca = c255(a);

        double ref = rad * (1.0D + RIM_WAVE) * 2.0D * zoom;
        double crRot = Math.cos(rot), srRot = Math.sin(rot);

        double prevTh = 0.0D, prevR = rimAt(rad, 0.0D, t, seed);
        for (int i = 1; i <= SEG; i++) {
            double th = Math.PI * 2.0D * i / SEG;
            double rr = rimAt(rad, th, t, seed);
            float ix0 = (float) (Math.cos(prevTh) * prevR * INNER);
            float iy0 = (float) (Math.sin(prevTh) * prevR * INNER);
            float ix1 = (float) (Math.cos(th) * rr * INNER);
            float iy1 = (float) (Math.sin(th) * rr * INNER);
            float ox0 = (float) (Math.cos(prevTh) * prevR);
            float oy0 = (float) (Math.sin(prevTh) * prevR);
            float ox1 = (float) (Math.cos(th) * rr);
            float oy1 = (float) (Math.sin(th) * rr);

            // Inner fan (full alpha)
            addRotV(m, last, vc, 0.0F, 0.0F, depth, cr, cg, cb, ca, crRot, srRot, ref, ov, light);
            addRotV(m, last, vc, 0.0F, 0.0F, depth, cr, cg, cb, ca, crRot, srRot, ref, ov, light);
            addRotV(m, last, vc, ix0, iy0, depth, cr, cg, cb, ca, crRot, srRot, ref, ov, light);
            addRotV(m, last, vc, ix1, iy1, depth, cr, cg, cb, ca, crRot, srRot, ref, ov, light);

            // Outer feather band fading to alpha=0 at the rim
            addRotV(m, last, vc, ix0, iy0, depth, cr, cg, cb, ca, crRot, srRot, ref, ov, light);
            addRotV(m, last, vc, ox0, oy0, depth, cr, cg, cb, 0, crRot, srRot, ref, ov, light);
            addRotV(m, last, vc, ox1, oy1, depth, cr, cg, cb, 0, crRot, srRot, ref, ov, light);
            addRotV(m, last, vc, ix1, iy1, depth, cr, cg, cb, ca, crRot, srRot, ref, ov, light);

            prevTh = th;
            prevR = rr;
        }
    }

    private static void drawCenteredGlowQuad(
            PoseStack pose, VertexConsumer vc,
            double half, float depth,
            float r, float g, float b, float a
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;
        int light = LightTexture.FULL_BRIGHT;
        int cr = c255(r), cg = c255(g), cb = c255(b), ca = c255(a);
        float h = (float) half;

        addV(m, last, vc, -h, -h, depth, cr, cg, cb, ca, 0.0F, 1.0F, ov, light);
        addV(m, last, vc,  h, -h, depth, cr, cg, cb, ca, 1.0F, 1.0F, ov, light);
        addV(m, last, vc,  h,  h, depth, cr, cg, cb, ca, 1.0F, 0.0F, ov, light);
        addV(m, last, vc, -h,  h, depth, cr, cg, cb, ca, 0.0F, 0.0F, ov, light);
    }

    private static void drawRimBand(
            PoseStack pose, VertexConsumer vc,
            double rad, float side,
            float colR, float colG, float colB,
            boolean ringless, float br, double t, long seed
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;
        int light = LightTexture.FULL_BRIGHT;

        float a = (ringless ? 0.78F : 0.36F) * br;
        int cr = c255(colR + (1.0F - colR) * 0.35F);
        int cg = c255(colG + (1.0F - colG) * 0.35F);
        int cb = c255(colB + (1.0F - colB) * 0.35F);
        int ca = c255(a);
        float d = side * 0.014F;
        double[] f = {0.88D, 1.00D, 1.14D};

        double prevTh = 0.0D, prevR = rimAt(rad, 0.0D, t, seed);
        for (int i = 1; i <= SEG; i++) {
            double th = Math.PI * 2.0D * i / SEG;
            double rr = rimAt(rad, th, t, seed);
            for (int s = 0; s < 2; s++) {
                int a0 = s == 0 ? 0 : ca;
                int a1 = s == 0 ? ca : 0;
                double k0 = f[s], k1 = f[s + 1];
                float x00 = (float) (Math.cos(prevTh) * prevR * k0);
                float y00 = (float) (Math.sin(prevTh) * prevR * k0);
                float x01 = (float) (Math.cos(prevTh) * prevR * k1);
                float y01 = (float) (Math.sin(prevTh) * prevR * k1);
                float x11 = (float) (Math.cos(th) * rr * k1);
                float y11 = (float) (Math.sin(th) * rr * k1);
                float x10 = (float) (Math.cos(th) * rr * k0);
                float y10 = (float) (Math.sin(th) * rr * k0);

                addV(m, last, vc, x00, y00, d, cr, cg, cb, a0, 0.5F, 0.5F, ov, light);
                addV(m, last, vc, x01, y01, d, cr, cg, cb, a1, 0.5F, 0.5F, ov, light);
                addV(m, last, vc, x11, y11, d, cr, cg, cb, a1, 0.5F, 0.5F, ov, light);
                addV(m, last, vc, x10, y10, d, cr, cg, cb, a0, 0.5F, 0.5F, ov, light);
            }
            prevTh = th;
            prevR = rr;
        }
    }

    private static void drawRimArcs(
            PoseStack pose, VertexConsumer linesVc,
            double rad, float side,
            float colR, float colG, float colB,
            boolean ringless, float br, double t, long ms, long seed
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int arcs = ringless ? 4 : 1;
        int cr = c255(0.82F + 0.18F * colR);
        int cg = c255(0.88F + 0.12F * colG);
        int cb = c255(0.84F + 0.16F * colB);
        int ca = c255((ringless ? 0.95F : 0.55F) * br);
        float dz = side * 0.022F;

        for (int k = 0; k < arcs; k++) {
            Random rr = new Random(seed * 31L + (ms / 90L) * 7919L + k * 104729L);
            double start = rr.nextDouble() * Math.PI * 2.0D;
            double len = 0.55D + 0.65D * rr.nextDouble();
            int segs = 7;
            float pxp = 0.0F, pyp = 0.0F;
            for (int j = 0; j <= segs; j++) {
                double th = start + len * j / segs;
                double rj = rimAt(rad, th, t, seed)
                        * (j == 0 || j == segs ? 1.0D : 1.02D + (rr.nextDouble() - 0.5D) * 0.14D);
                float px = (float) (Math.cos(th) * rj);
                float py = (float) (Math.sin(th) * rj);
                if (j > 0) {
                    float dx = px - pxp, dy = py - pyp;
                    float dlen = (float) Math.max(1.0E-4D, Math.sqrt(dx * dx + dy * dy));
                    linesVc.addVertex(m, pxp, pyp, dz).setColor(cr, cg, cb, ca).setNormal(last, dx / dlen, dy / dlen, 0.0F);
                    linesVc.addVertex(m, px, py, dz).setColor(cr, cg, cb, ca).setNormal(last, dx / dlen, dy / dlen, 0.0F);
                }
                pxp = px;
                pyp = py;
            }
        }
    }

    private static void addRotV(
            Matrix4f m, PoseStack.Pose last, VertexConsumer vc,
            float px, float py, float pz,
            int r, int g, int b, int a,
            double crRot, double srRot, double ref, int ov, int light
    ) {
        float u = (float) (0.5D + (px * crRot - py * srRot) / ref);
        float v = (float) (0.5D + (px * srRot + py * crRot) / ref);
        addV(m, last, vc, px, py, pz, r, g, b, a, u, v, ov, light);
    }

    private static void addV(
            Matrix4f m, PoseStack.Pose last, VertexConsumer vc,
            float x, float y, float z,
            int r, int g, int b, int a,
            float u, float v, int ov, int light
    ) {
        vc.addVertex(m, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(ov).setLight(light).setNormal(last, 0.0F, 0.0F, 1.0F);
    }

    private static int c255(float f) {
        return Math.clamp(Math.round(f * 255.0F), 0, 255);
    }

    public static long seedOf(int x, int y, int z) {
        return (x * 73856093L) ^ (y * 19349663L) ^ (z * 83492791L);
    }
}
