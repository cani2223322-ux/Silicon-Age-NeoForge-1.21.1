package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.blockentity.SingularReactorStateSC;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * 3D superstructure & interior black hole renderer for #9 Singular Reactor (SV, 7x5x7)
 * — Variant 2 "Gravity-Cage Crimson Cube":
 * - External crimson-iron structural Gravity Cage framing all 12 outer edges of the 7x5x7 cube
 * - 4 corner frosty-cyan liquid-helium cryo cooler modules on the roof (x,z = +-2, y = +3)
 * - 4 diagonal cryogenic coolant conduits linking the corner cryo modules into the central gravity lens
 * - Raised central crimson octagonal gravity lens ring on the roof with glowing violet-crimson aperture
 * - Interior miniature black hole at (0, 0.5, 0) scaled by mass, fast-spinning crimson-gold-violet
 *   accretion disk, and 4 vertical gravitational confinement arcs connecting to the upper/lower coil rings
 * Pure PoseStack + RenderType.entitySolid / entityTranslucent, shader-safe.
 */
public final class SingularReactorRendererSC {

    private static final ResourceLocation TEX_CAGE =
            SiliconAgeMod.id("textures/block/singular_ctm/cage_beam.png");
    private static final ResourceLocation TEX_METAL =
            SiliconAgeMod.id("textures/block/singular_ctm/wall_corner.png");
    private static final ResourceLocation TEX_ROOF =
            SiliconAgeMod.id("textures/block/singular_ctm/roof_panel.png");
    private static final ResourceLocation TEX_LENS_OFF =
            SiliconAgeMod.id("textures/block/singular_ctm/lens_ring_off.png");
    private static final ResourceLocation TEX_LENS_ON =
            SiliconAgeMod.id("textures/block/singular_ctm/lens_ring_on.png");
    private static final ResourceLocation TEX_CRYO_FIN =
            SiliconAgeMod.id("textures/block/tokamak_xv_ctm/cryo_fin.png");
    private static final ResourceLocation TEX_CRYO_PIPE =
            SiliconAgeMod.id("textures/block/tokamak_xv_ctm/cryo_pipe.png");
    private static final ResourceLocation TEX_HOLE =
            SiliconAgeMod.id("textures/block/singular_ctm/black_hole_core.png");
    private static final ResourceLocation TEX_DISK =
            SiliconAgeMod.id("textures/block/singular_ctm/accretion_disk.png");
    private static final ResourceLocation TEX_HALO =
            SiliconAgeMod.id("textures/block/singular_ctm/accretion_halo.png");

    private SingularReactorRendererSC() {}

    public static void render(
            BlockEntityGeneratorSC be,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers
    ) {
        if (!be.isStructureValid()) {
            return;
        }
        var level = be.getLevel();
        if (level == null) {
            return;
        }

        SingularReactorStateSC st = be.getSingularState();
        int roofLight = LevelRenderer.getLightColor(level, be.getBlockPos().above(3));
        int wallLight = LevelRenderer.getLightColor(level, be.getBlockPos().offset(4, 0, 0));
        int cageLight = Math.max(roofLight, wallLight);
        boolean chamberLit = st.isChamberLit();
        boolean hasHole = st.hasHole();
        float time = (level.getGameTime() % 24000L) + partialTick;

        pose.pushPose();
        // Origin at center of the core block (0.5, 0.0, 0.5); shell spans x,z in [-3.5..+3.5], y in [-2.0..+3.0]
        pose.translate(0.5D, 0.0D, 0.5D);

        VertexConsumer cage = buffers.getBuffer(RenderType.entitySolid(TEX_CAGE));
        VertexConsumer metal = buffers.getBuffer(RenderType.entitySolid(TEX_METAL));
        VertexConsumer roof = buffers.getBuffer(RenderType.entitySolid(TEX_ROOF));
        VertexConsumer cryoFin = buffers.getBuffer(RenderType.entitySolid(TEX_CRYO_FIN));
        VertexConsumer cryoPipe = buffers.getBuffer(RenderType.entitySolid(TEX_CRYO_PIPE));
        VertexConsumer lens = buffers.getBuffer(RenderType.entitySolid(chamberLit ? TEX_LENS_ON : TEX_LENS_OFF));
        int lensLight = chamberLit ? LightTexture.FULL_BRIGHT : roofLight;

        // =====================================================================
        // 1. EXTERNAL CRIMSON GRAVITY CAGE (wrapping all 12 outer edges of 7x5x7)
        // =====================================================================
        float cOff = 3.60F; // just outside +-3.5 shell
        float yBot = -1.96F;
        float yTop = 2.96F;

        // 1A. 4 Vertical corner crimson cage pillars + bolted top/bottom corner nodes
        float[] cSigns = {-cOff, cOff};
        for (float sx : cSigns) {
            for (float sz : cSigns) {
                // Main vertical crimson beam
                drawBox(pose, cage, sx - 0.11F, yBot, sz - 0.11F, sx + 0.11F, yTop, sz + 0.11F, cageLight, 255);
                // Top & bottom corner junction cubes
                drawBox(pose, cage, sx - 0.16F, yTop - 0.16F, sz - 0.16F, sx + 0.16F, yTop + 0.16F, sz + 0.16F, cageLight, 255);
                drawBox(pose, cage, sx - 0.16F, yBot - 0.12F, sz - 0.16F, sx + 0.16F, yBot + 0.18F, sz + 0.16F, cageLight, 255);
                // Mid-height stabilizer collars linking cage to lead corners
                drawBox(pose, metal, sx - 0.14F, 0.36F, sz - 0.14F, sx + 0.14F, 0.64F, sz + 0.14F, cageLight, 255);
            }
        }

        // 1B. 8 Horizontal crimson perimeter beams (4 top + 4 bottom) + 8 mid-edge graphite anchor clamps
        float[] yRings = {yBot + 0.02F, yTop};
        for (float ry : yRings) {
            // North & South beams (along X)
            drawBox(pose, cage, -cOff, ry - 0.10F, -cOff - 0.10F, cOff, ry + 0.10F, -cOff + 0.10F, cageLight, 255);
            drawBox(pose, cage, -cOff, ry - 0.10F,  cOff - 0.10F, cOff, ry + 0.10F,  cOff + 0.10F, cageLight, 255);
            // West & East beams (along Z)
            drawBox(pose, cage, -cOff - 0.10F, ry - 0.10F, -cOff, -cOff + 0.10F, ry + 0.10F, cOff, cageLight, 255);
            drawBox(pose, cage,  cOff - 0.10F, ry - 0.10F, -cOff,  cOff + 0.10F, ry + 0.10F, cOff, cageLight, 255);

            // Central anchor bracket blocks at midpoints of each edge
            drawBox(pose, metal, -0.26F, ry - 0.16F, -cOff - 0.15F, 0.26F, ry + 0.16F, -cOff + 0.15F, cageLight, 255);
            drawBox(pose, metal, -0.26F, ry - 0.16F,  cOff - 0.15F, 0.26F, ry + 0.16F,  cOff + 0.15F, cageLight, 255);
            drawBox(pose, metal, -cOff - 0.15F, ry - 0.16F, -0.26F, -cOff + 0.15F, ry + 0.16F, 0.26F, cageLight, 255);
            drawBox(pose, metal,  cOff - 0.15F, ry - 0.16F, -0.26F,  cOff + 0.15F, ry + 0.16F, 0.26F, cageLight, 255);
        }

        // =====================================================================
        // 2. ROOF SUPERSTRUCTURE (resting flush on y = +2 roof -> y = 3.0)
        // =====================================================================
        pose.pushPose();
        pose.translate(0.0D, 3.0D, 0.0D);

        // 2A. 4 Corner Frosty-Cyan Liquid-Helium Cryo Cooler Modules at (+-2.0, 0, +-2.0)
        float[] cryoSigns = {-2.0F, 2.0F};
        for (float sx : cryoSigns) {
            for (float sz : cryoSigns) {
                pose.pushPose();
                pose.translate(sx, 0.0D, sz);
                // Base plinth
                drawBox(pose, metal, -0.44F, 0.00F, -0.44F, 0.44F, 0.14F, 0.44F, roofLight, 255);
                // Main frosty-cyan cryo heat exchanger cube
                drawBox(pose, cryoFin, -0.38F, 0.14F, -0.38F, 0.38F, 0.90F, 0.38F, roofLight, 255);
                // Top cyan grille cap
                drawBox(pose, cryoPipe, -0.32F, 0.90F, -0.32F, 0.32F, 0.98F, 0.32F, roofLight, 255);
                // Outer vertical cryogenic elbow pipe descending into the roof deck
                float ex = sx > 0 ? 0.48F : -0.48F;
                float ez = sz > 0 ? 0.48F : -0.48F;
                drawBox(pose, cryoPipe, Math.min(0, ex) * 0.75F, 0.38F, -0.10F, Math.max(0, ex) * 1.05F, 0.56F, 0.10F, roofLight, 255);
                drawBox(pose, cryoPipe, ex - 0.09F, 0.00F, -0.09F, ex + 0.09F, 0.56F, 0.09F, roofLight, 255);
                drawBox(pose, cryoPipe, -0.10F, 0.38F, Math.min(0, ez) * 0.75F, 0.10F, 0.56F, Math.max(0, ez) * 1.05F, roofLight, 255);
                drawBox(pose, cryoPipe, -0.09F, 0.00F, ez - 0.09F, 0.09F, 0.56F, ez + 0.09F, roofLight, 255);
                pose.popPose();
            }
        }

        // 2B. 4 Diagonal Cryogenic Coolant Pipes linking all 4 corner cryo cubes to central lens ring
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(45.0F + i * 90.0F));
            // Distance from center to (+-2, +-2) is 2.828; lens outer radius is ~1.22, cryo cube reaches ~2.45
            drawBox(pose, cryoPipe, -0.13F, 0.36F, 1.18F, 0.13F, 0.62F, 2.52F, roofLight, 255);
            // Mid-pipe clamp collar
            drawBox(pose, metal, -0.17F, 0.32F, 1.76F, 0.17F, 0.66F, 1.94F, roofLight, 255);
            pose.popPose();
        }

        // 2C. Central Raised Crimson Octagonal Gravity Lens Ring (8 segments)
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 45.0F));
            // Base collar
            drawBox(pose, roof, -0.50F, 0.00F, -1.32F, 0.50F, 0.18F, -0.92F, roofLight, 255);
            // Main crimson octagonal lens housing
            drawBox(pose, lens, -0.47F, 0.18F, -1.28F, 0.47F, 0.70F, -0.94F, lensLight, 255);
            // Upper crimson bevel rim
            drawBox(pose, cage, -0.49F, 0.70F, -1.30F, 0.49F, 0.80F, -0.92F, roofLight, 255);
            pose.popPose();
        }

        // 2D. Glowing Violet-Crimson Portal Aperture inside the Roof Lens Ring when lit
        if (chamberLit) {
            VertexConsumer halo = buffers.getBuffer(RenderType.entityTranslucent(TEX_HALO));
            float portalPulse = 0.05F * (float) Math.sin(time * 0.35F);
            drawBox(pose, halo, -0.84F, 0.28F + portalPulse, -0.84F, 0.84F, 0.50F + portalPulse, 0.84F,
                    LightTexture.FULL_BRIGHT, hasHole ? 215 : 135);
        }
        pose.popPose(); // end roof superstructure

        // =====================================================================
        // 3. INTERIOR MINIATURE BLACK HOLE & ACCRETION DISK (center (0, 0.5, 0))
        //    Visible through the 3-high panoramic lead-glass walls on all 4 sides!
        // =====================================================================
        if (chamberLit) {
            float cy = 0.50F;
            float massF = (float) Math.clamp(st.mass, 0.05D, 1.0D);
            float compressScale = st.phase == SingularReactorStateSC.PHASE_COMPRESS
                    ? Math.clamp(1.0F - (float) st.phaseTicks / SingularReactorStateSC.COMPRESS_TICKS, 0.25F, 1.0F)
                    : 1.0F;
            float rHole = (hasHole ? (0.24F + 0.24F * massF) : (0.14F + 0.18F * compressScale));
            float pulse = 1.0F + 0.03F * (float) Math.sin(time * (hasHole ? 0.55F : 0.30F));

            pose.pushPose();
            pose.translate(0.0D, cy, 0.0D);

            // 3A. Event Horizon Core (pitch-black double-rotated cube -> crisp faceted sphere)
            VertexConsumer holeVc = buffers.getBuffer(RenderType.entitySolid(TEX_HOLE));
            float hr = rHole * pulse;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees((time * 2.2F) % 360.0F));
            drawBox(pose, holeVc, -hr, -hr, -hr, hr, hr, hr, LightTexture.FULL_BRIGHT, 255);
            pose.mulPose(Axis.YP.rotationDegrees(45.0F));
            pose.mulPose(Axis.XP.rotationDegrees(35.0F));
            drawBox(pose, holeVc, -hr * 0.96F, -hr * 0.96F, -hr * 0.96F, hr * 0.96F, hr * 0.96F, hr * 0.96F,
                    LightTexture.FULL_BRIGHT, 255);
            pose.popPose();

            // 3B. Tilted Fast-Spinning Crimson-Gold-Violet Accretion Disk
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(9.5F * (float) Math.sin(time * 0.03F)));
            pose.mulPose(Axis.XP.rotationDegrees(8.0F * (float) Math.cos(time * 0.025F)));

            int segs = 24;
            float step = 360.0F / segs;
            float rotInner = (time * (hasHole ? 9.8F : 4.2F)) % 360.0F;

            // Inner blazing crimson-gold ring (solid)
            VertexConsumer diskVc = buffers.getBuffer(RenderType.entitySolid(TEX_DISK));
            float rInner = rHole + (hasHole ? 0.34F : 0.22F);
            float segLenIn = (float) (2.0 * Math.PI * rInner / segs) * 0.68F;
            float wIn = hasHole ? 0.16F : 0.09F;
            float hIn = hasHole ? 0.055F : 0.035F;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(rotInner));
            for (int s = 0; s < segs; s++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(s * step));
                drawBox(pose, diskVc, rInner - wIn, -hIn, -segLenIn, rInner + wIn, hIn, segLenIn,
                        LightTexture.FULL_BRIGHT, 255);
                pose.popPose();
            }
            pose.popPose();

            // Outer translucent crimson-violet plasma halo (counter-rotating)
            VertexConsumer haloVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_HALO));
            float rOuter = rHole + (hasHole ? 0.62F : 0.40F);
            float segLenOut = (float) (2.0 * Math.PI * rOuter / segs) * 0.72F;
            float wOut = hasHole ? 0.26F : 0.15F;
            float hOut = hasHole ? 0.09F : 0.05F;
            int haloAlpha = hasHole ? 215 : 145;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-rotInner * 0.55F));
            for (int s = 0; s < segs; s++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(s * step));
                drawBox(pose, haloVc, rOuter - wOut, -hOut, -segLenOut, rOuter + wOut, hOut, segLenOut,
                        LightTexture.FULL_BRIGHT, haloAlpha);
                pose.popPose();
            }
            pose.popPose();
            pose.popPose(); // end tilted disk

            // 3C. 4 Vertical Gravitational Confinement Arcs linking Black Hole to Upper (y=+1) & Lower (y=-1) Coil Rings
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees((time * 3.1F) % 360.0F));
            for (int a = 0; a < 4; a++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(a * 90.0F + 45.0F));
                // Upper angled arc toward y = +1 gravity coil ring
                pose.pushPose();
                pose.translate(rHole * 0.75F, 0.12F, 0.0F);
                pose.mulPose(Axis.ZP.rotationDegrees(-34.0F));
                drawBox(pose, haloVc, -0.05F, 0.00F, -0.05F, 0.05F, 1.05F, 0.05F,
                        LightTexture.FULL_BRIGHT, hasHole ? 195 : 120);
                pose.popPose();
                // Lower angled arc toward y = -1 gravity coil ring
                pose.pushPose();
                pose.translate(rHole * 0.75F, -0.12F, 0.0F);
                pose.mulPose(Axis.ZP.rotationDegrees(34.0F));
                drawBox(pose, haloVc, -0.05F, -1.05F, -0.05F, 0.05F, 0.00F, 0.05F,
                        LightTexture.FULL_BRIGHT, hasHole ? 195 : 120);
                pose.popPose();
                pose.popPose();
            }
            pose.popPose();

            pose.popPose(); // end chamber center
        }

        pose.popPose();
    }

    private static void drawBox(
            PoseStack pose, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            int light, int alpha
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;

        quad(m, last, vc, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, 1.0F, light, ov, alpha);
        quad(m, last, vc, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, 0.58F, light, ov, alpha);
        quad(m, last, vc, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1, 0.84F, light, ov, alpha);
        quad(m, last, vc, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1, 0.84F, light, ov, alpha);
        quad(m, last, vc, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0, 0.72F, light, ov, alpha);
        quad(m, last, vc, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0, 0.72F, light, ov, alpha);
    }

    private static void quad(
            Matrix4f m, PoseStack.Pose last, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float shade, int light, int ov, int alpha
    ) {
        int c = Math.clamp(Math.round(255 * shade), 0, 255);
        vc.addVertex(m, x0, y0, z0).setColor(c, c, c, alpha).setUv(0.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(c, c, c, alpha).setUv(0.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(c, c, c, alpha).setUv(1.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(c, c, c, alpha).setUv(1.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
    }
}
