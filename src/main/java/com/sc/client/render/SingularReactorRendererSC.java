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
 * 3D superstructure, gravity stabilizers & black hole renderer for #9 Singular Reactor (SV, 7x5x7)
 * — Variant 2 "Gravity-Cage Crimson Cube":
 * - External crimson-iron structural Gravity Cage framing all 12 outer edges of the 7x5x7 cube.
 * - 4 corner frosty-cyan liquid-helium cryo cooler modules on the roof + 4 diagonal coolant pipes
 *   + raised central crimson octagonal gravity lens ring.
 * - When ignition is active (PHASE_CHARGE / COMPRESS / RUN / DRAIN / PULL):
 *   The 16 blocky gravity coils & central reactor block vanish via CTM and transform into:
 *   1) Two sleek 16-segment upper & lower 3D circular Gravity Field Stabilizer Rings with glowing emitters.
 *   2) A dramatic large Black Hole suspended between the stabilizers, surrounded by a wide fast-spinning
 *      crimson-gold-violet accretion disk, gravitational lensing arcs, and 8 confinement beams.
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
        boolean active = st.phase != SingularReactorStateSC.PHASE_IDLE;
        boolean chamberLit = st.isChamberLit();
        boolean hasHole = st.hasHole();
        float time = (level.getGameTime() % 24000L) + partialTick;

        pose.pushPose();
        // Origin at center of core block (0.5, 0.0, 0.5); shell spans x,z in [-3.5..+3.5], y in [-2.0..+3.0]
        pose.translate(0.5D, 0.0D, 0.5D);

        VertexConsumer cage = buffers.getBuffer(RenderType.entitySolid(TEX_CAGE));
        VertexConsumer metal = buffers.getBuffer(RenderType.entitySolid(TEX_METAL));
        VertexConsumer roof = buffers.getBuffer(RenderType.entitySolid(TEX_ROOF));
        VertexConsumer cryoFin = buffers.getBuffer(RenderType.entitySolid(TEX_CRYO_FIN));
        VertexConsumer cryoPipe = buffers.getBuffer(RenderType.entitySolid(TEX_CRYO_PIPE));
        VertexConsumer lens = buffers.getBuffer(RenderType.entitySolid(active ? TEX_LENS_ON : TEX_LENS_OFF));
        int lensLight = active ? LightTexture.FULL_BRIGHT : roofLight;

        // =====================================================================
        // 1. EXTERNAL CRIMSON GRAVITY CAGE (wrapping all 12 outer edges of 7x5x7)
        // =====================================================================
        float cOff = 3.60F;
        float yBot = -1.96F;
        float yTop = 2.96F;

        float[] cSigns = {-cOff, cOff};
        for (float sx : cSigns) {
            for (float sz : cSigns) {
                drawBox(pose, cage, sx - 0.11F, yBot, sz - 0.11F, sx + 0.11F, yTop, sz + 0.11F, cageLight, 255);
                drawBox(pose, cage, sx - 0.16F, yTop - 0.16F, sz - 0.16F, sx + 0.16F, yTop + 0.16F, sz + 0.16F, cageLight, 255);
                drawBox(pose, cage, sx - 0.16F, yBot - 0.12F, sz - 0.16F, sx + 0.16F, yBot + 0.18F, sz + 0.16F, cageLight, 255);
                drawBox(pose, metal, sx - 0.14F, 0.36F, sz - 0.14F, sx + 0.14F, 0.64F, sz + 0.14F, cageLight, 255);
            }
        }

        float[] yRings = {yBot + 0.02F, yTop};
        for (float ry : yRings) {
            drawBox(pose, cage, -cOff, ry - 0.10F, -cOff - 0.10F, cOff, ry + 0.10F, -cOff + 0.10F, cageLight, 255);
            drawBox(pose, cage, -cOff, ry - 0.10F,  cOff - 0.10F, cOff, ry + 0.10F,  cOff + 0.10F, cageLight, 255);
            drawBox(pose, cage, -cOff - 0.10F, ry - 0.10F, -cOff, -cOff + 0.10F, ry + 0.10F, cOff, cageLight, 255);
            drawBox(pose, cage,  cOff - 0.10F, ry - 0.10F, -cOff,  cOff + 0.10F, ry + 0.10F, cOff, cageLight, 255);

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

        float[] cryoSigns = {-2.0F, 2.0F};
        for (float sx : cryoSigns) {
            for (float sz : cryoSigns) {
                pose.pushPose();
                pose.translate(sx, 0.0D, sz);
                drawBox(pose, metal, -0.44F, 0.00F, -0.44F, 0.44F, 0.14F, 0.44F, roofLight, 255);
                drawBox(pose, cryoFin, -0.38F, 0.14F, -0.38F, 0.38F, 0.90F, 0.38F, roofLight, 255);
                drawBox(pose, cryoPipe, -0.32F, 0.90F, -0.32F, 0.32F, 0.98F, 0.32F, roofLight, 255);
                float ex = sx > 0 ? 0.48F : -0.48F;
                float ez = sz > 0 ? 0.48F : -0.48F;
                drawBox(pose, cryoPipe, Math.min(0, ex) * 0.75F, 0.38F, -0.10F, Math.max(0, ex) * 1.05F, 0.56F, 0.10F, roofLight, 255);
                drawBox(pose, cryoPipe, ex - 0.09F, 0.00F, -0.09F, ex + 0.09F, 0.56F, 0.09F, roofLight, 255);
                drawBox(pose, cryoPipe, -0.10F, 0.38F, Math.min(0, ez) * 0.75F, 0.10F, 0.56F, Math.max(0, ez) * 1.05F, roofLight, 255);
                drawBox(pose, cryoPipe, -0.09F, 0.00F, ez - 0.09F, 0.09F, 0.56F, ez + 0.09F, roofLight, 255);
                pose.popPose();
            }
        }

        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(45.0F + i * 90.0F));
            drawBox(pose, cryoPipe, -0.13F, 0.36F, 1.18F, 0.13F, 0.62F, 2.52F, roofLight, 255);
            drawBox(pose, metal, -0.17F, 0.32F, 1.76F, 0.17F, 0.66F, 1.94F, roofLight, 255);
            pose.popPose();
        }

        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 45.0F));
            drawBox(pose, roof, -0.50F, 0.00F, -1.32F, 0.50F, 0.18F, -0.92F, roofLight, 255);
            drawBox(pose, lens, -0.47F, 0.18F, -1.28F, 0.47F, 0.70F, -0.94F, lensLight, 255);
            drawBox(pose, cage, -0.49F, 0.70F, -1.30F, 0.49F, 0.80F, -0.92F, roofLight, 255);
            pose.popPose();
        }

        if (active) {
            VertexConsumer halo = buffers.getBuffer(RenderType.entityTranslucent(TEX_HALO));
            float portalPulse = 0.05F * (float) Math.sin(time * 0.35F);
            drawBox(pose, halo, -0.84F, 0.28F + portalPulse, -0.84F, 0.84F, 0.50F + portalPulse, 0.84F,
                    LightTexture.FULL_BRIGHT, hasHole ? 215 : 145);
        }
        pose.popPose(); // end roof superstructure

        // =====================================================================
        // 3. ACTIVE INTERIOR: 3D GRAVITY FIELD STABILIZERS + LARGE BLACK HOLE!
        //    (Blocky coils & central block are hidden by CTM whenever active!)
        // =====================================================================
        if (active) {
            VertexConsumer diskVc = buffers.getBuffer(RenderType.entitySolid(TEX_DISK));
            VertexConsumer haloVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_HALO));

            // 3A. Upper (y = +1.76) & Lower (y = -0.76) 16-Segment Circular Gravity Stabilizer Rings
            //     framing the black hole from above and below (matches singular_ctm_v2.jpg!)
            float[] stabY = {-0.86F, 1.86F};
            int ringSegs = 16;
            float ringStep = 360.0F / ringSegs;
            float stabR = 1.62F;
            float stabLen = (float) (2.0 * Math.PI * stabR / ringSegs) * 0.56F;

            for (int rIdx = 0; rIdx < 2; rIdx++) {
                float ry = stabY[rIdx];
                boolean isTop = (rIdx == 1);
                pose.pushPose();
                pose.translate(0.0D, ry, 0.0D);

                // 16 industrial crimson-titanium stabilizer ring segments with glowing inward emitters
                for (int s = 0; s < ringSegs; s++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(s * ringStep));
                    // Outer heavy titanium structural base ring
                    drawBox(pose, metal, stabR - 0.12F, -0.14F, -stabLen, stabR + 0.26F, 0.14F, stabLen,
                            LightTexture.FULL_BRIGHT, 255);
                    // Crimson gravity-coil armor shroud
                    drawBox(pose, cage, stabR - 0.22F, -0.11F, -stabLen * 0.88F, stabR + 0.18F, 0.11F, stabLen * 0.88F,
                            LightTexture.FULL_BRIGHT, 255);
                    // Glowing crimson-violet inner emitter tooth aimed toward the black hole
                    float emY0 = isTop ? -0.17F : 0.04F;
                    float emY1 = isTop ? -0.04F : 0.17F;
                    drawBox(pose, lens, stabR - 0.34F, emY0, -stabLen * 0.58F, stabR - 0.16F, emY1, stabLen * 0.58F,
                            LightTexture.FULL_BRIGHT, 255);
                    pose.popPose();
                }

                // 4 diagonal anchor pylons securing the stabilizer ring to the floor/ceiling of the chamber
                for (int p = 0; p < 4; p++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(45.0F + p * 90.0F));
                    float py0 = isTop ? 0.12F : -0.16F;
                    float py1 = isTop ? 0.18F : -0.10F;
                    drawBox(pose, metal, stabR + 0.14F, py0, -0.14F, 2.38F, py1, 0.14F, cageLight, 255);
                    pose.popPose();
                }
                pose.popPose();
            }

            // 3B. Central Singularity / Black Hole & Wide Accretion Ring at (0, 0.5, 0)
            pose.pushPose();
            pose.translate(0.0D, 0.50D, 0.0D);

            if (st.phase == SingularReactorStateSC.PHASE_CHARGE) {
                // Charging ignition (0..700M EU): growing violet-crimson focus orb + convergence beams
                float chargeFrac = Math.clamp((float) ((double) be.getIgnitionEu()
                        / SingularReactorStateSC.IGNITION_EU), 0.05F, 1.0F);
                float rOrb = (0.18F + 0.38F * chargeFrac) * (1.0F + 0.06F * (float) Math.sin(time * 0.45F));
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees((time * 6.0F) % 360.0F));
                pose.mulPose(Axis.XP.rotationDegrees((time * 3.5F) % 360.0F));
                drawBox(pose, diskVc, -rOrb * 0.65F, -rOrb * 0.65F, -rOrb * 0.65F,
                        rOrb * 0.65F, rOrb * 0.65F, rOrb * 0.65F, LightTexture.FULL_BRIGHT, 255);
                drawBox(pose, haloVc, -rOrb, -rOrb, -rOrb, rOrb, rOrb, rOrb, LightTexture.FULL_BRIGHT, 195);
                pose.popPose();

                renderStabilizerBeams(pose, haloVc, time, 0.25F, 170);
            } else {
                // PHASE_COMPRESS / PHASE_RUN / PHASE_DRAIN / PHASE_PULL: Full Black Hole + Wide Accretion Disk!
                float massF = (float) Math.clamp(st.mass, 0.05D, 1.0D);
                float compressFrac = st.phase == SingularReactorStateSC.PHASE_COMPRESS
                        ? Math.clamp(1.0F - (float) st.phaseTicks / SingularReactorStateSC.COMPRESS_TICKS, 0.15F, 1.0F)
                        : 1.0F;
                float rHole = hasHole
                        ? (0.42F + 0.30F * massF) // Large dramatic event horizon (0.42..0.72 blocks radius!)
                        : (0.20F + 0.34F * compressFrac);
                float pulse = 1.0F + 0.03F * (float) Math.sin(time * (hasHole ? 0.55F : 0.32F));

                // 1) Pitch-black faceted Event Horizon sphere (3 rotated obsidian cubes -> crisp Minecraft orb!)
                VertexConsumer holeVc = buffers.getBuffer(RenderType.entitySolid(TEX_HOLE));
                float hr = rHole * pulse;
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees((time * 2.0F) % 360.0F));
                drawBox(pose, holeVc, -hr, -hr, -hr, hr, hr, hr, LightTexture.FULL_BRIGHT, 255);
                pose.mulPose(Axis.YP.rotationDegrees(45.0F));
                pose.mulPose(Axis.XP.rotationDegrees(35.0F));
                drawBox(pose, holeVc, -hr * 0.97F, -hr * 0.97F, -hr * 0.97F, hr * 0.97F, hr * 0.97F, hr * 0.97F,
                        LightTexture.FULL_BRIGHT, 255);
                pose.mulPose(Axis.ZP.rotationDegrees(45.0F));
                drawBox(pose, holeVc, -hr * 0.94F, -hr * 0.94F, -hr * 0.94F, hr * 0.94F, hr * 0.94F, hr * 0.94F,
                        LightTexture.FULL_BRIGHT, 255);
                pose.popPose();

                // 2) Wide Tilted Blazing Accretion Disk filling the space inside the stabilizers!
                pose.pushPose();
                pose.mulPose(Axis.ZP.rotationDegrees(10.5F * (float) Math.sin(time * 0.028F)));
                pose.mulPose(Axis.XP.rotationDegrees(9.0F * (float) Math.cos(time * 0.022F)));

                int diskSegs = 32;
                float step = 360.0F / diskSegs;
                float rotInner = (time * (hasHole ? 10.5F : 5.0F)) % 360.0F;

                // Inner blazing crimson-gold photon ring (solid, hugs event horizon)
                float rIn = rHole + (hasHole ? 0.36F : 0.24F);
                float lenIn = (float) (2.0 * Math.PI * rIn / diskSegs) * 0.70F;
                float wIn = hasHole ? 0.24F : 0.14F;
                float hIn = hasHole ? 0.065F : 0.04F;
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(rotInner));
                for (int s = 0; s < diskSegs; s++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(s * step));
                    drawBox(pose, diskVc, rIn - wIn, -hIn, -lenIn, rIn + wIn, hIn, lenIn,
                            LightTexture.FULL_BRIGHT, 255);
                    pose.popPose();
                }
                pose.popPose();

                // Wide outer swirling crimson-magenta-violet plasma disk (counter-rotating, reaches ~1.65 radius!)
                float rOut = Math.min(1.52F, rHole + (hasHole ? 0.86F : 0.56F));
                float lenOut = (float) (2.0 * Math.PI * rOut / diskSegs) * 0.74F;
                float wOut = hasHole ? 0.38F : 0.22F;
                float hOut = hasHole ? 0.11F : 0.06F;
                int haloAlpha = hasHole ? 215 : 155;
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(-rotInner * 0.52F));
                for (int s = 0; s < diskSegs; s++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(s * step));
                    drawBox(pose, haloVc, rOut - wOut, -hOut, -lenOut, rOut + wOut, hOut, lenOut,
                            LightTexture.FULL_BRIGHT, haloAlpha);
                    pose.popPose();
                }
                pose.popPose();

                // 3) Vertical Gravitational Lensing Halo Ring (warped light bending over & under the black hole!)
                if (hasHole) {
                    float rLens = rHole + 0.18F;
                    int lSegs = 20;
                    float lStep = 360.0F / lSegs;
                    float lLen = (float) (2.0 * Math.PI * rLens / lSegs) * 0.68F;
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees((time * 1.6F) % 360.0F));
                    for (int s = 0; s < lSegs; s++) {
                        pose.pushPose();
                        pose.mulPose(Axis.ZP.rotationDegrees(s * lStep));
                        drawBox(pose, haloVc, rLens - 0.06F, -lLen, -0.06F, rLens + 0.06F, lLen, 0.06F,
                                LightTexture.FULL_BRIGHT, 145);
                        pose.popPose();
                    }
                    pose.popPose();
                }
                pose.popPose(); // end tilted accretion disk

                // 4) 8 Confinement Beams linking the Upper & Lower Stabilizer Rings to the Black Hole!
                renderStabilizerBeams(pose, haloVc, time, rHole * 0.85F,
                        st.phase == SingularReactorStateSC.PHASE_PULL ? 235 : 185);
            }

            pose.popPose(); // end chamber center
        }

        pose.popPose();
    }

    private static void renderStabilizerBeams(
            PoseStack pose, VertexConsumer haloVc, float time, float innerOffset, int alpha
    ) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((time * 2.4F) % 360.0F));
        for (int a = 0; a < 8; a++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(a * 45.0F));
            // Upper beam from stabilizer ring (y=+1.32, r=1.40) angled inward toward black hole
            pose.pushPose();
            pose.translate(innerOffset, 0.16F, 0.0F);
            pose.mulPose(Axis.ZP.rotationDegrees(-38.0F));
            drawBox(pose, haloVc, -0.045F, 0.00F, -0.045F, 0.045F, 1.48F, 0.045F,
                    LightTexture.FULL_BRIGHT, alpha);
            pose.popPose();
            // Lower beam from stabilizer ring (y=-1.32, r=1.40) angled inward toward black hole
            pose.pushPose();
            pose.translate(innerOffset, -0.16F, 0.0F);
            pose.mulPose(Axis.ZP.rotationDegrees(38.0F));
            drawBox(pose, haloVc, -0.045F, -1.48F, -0.045F, 0.045F, 0.00F, 0.045F,
                    LightTexture.FULL_BRIGHT, alpha);
            pose.popPose();
            pose.popPose();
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
