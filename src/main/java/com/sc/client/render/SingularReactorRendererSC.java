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
    private static final ResourceLocation TEX_FIELD =
            SiliconAgeMod.id("textures/block/singular_ctm/field_curtain.png");
    private static final ResourceLocation TEX_ORBIT =
            SiliconAgeMod.id("textures/block/singular_ctm/orbit_ring.png");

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

        // Strict sequential MultiBufferSource passes (Sodium/EMI safe: never interleave buffers!)
        float cOff = 3.60F;
        float yBot = -1.96F;
        float yTop = 2.96F;
        float[] cSigns = {-cOff, cOff};
        float[] yRings = {yBot + 0.02F, yTop};
        float[] cryoSigns = {-2.0F, 2.0F};
        float[] stabY = {-0.86F, 1.86F};
        int ringSegs = 16;
        float ringStep = 360.0F / ringSegs;
        float stabR = 1.62F;
        float stabLen = (float) (2.0 * Math.PI * stabR / ringSegs) * 0.56F;
        int lensLight = active ? LightTexture.FULL_BRIGHT : roofLight;

        // PASS 1: TEX_CAGE (outer cage posts/rings, roof lens cap, active stabilizer cage shrouds)
        VertexConsumer cage = buffers.getBuffer(RenderType.entitySolid(TEX_CAGE));
        for (float sx : cSigns) {
            for (float sz : cSigns) {
                drawBox(pose, cage, sx - 0.11F, yBot, sz - 0.11F, sx + 0.11F, yTop, sz + 0.11F, cageLight, 255);
                drawBox(pose, cage, sx - 0.16F, yTop - 0.16F, sz - 0.16F, sx + 0.16F, yTop + 0.16F, sz + 0.16F, cageLight, 255);
                drawBox(pose, cage, sx - 0.16F, yBot - 0.12F, sz - 0.16F, sx + 0.16F, yBot + 0.18F, sz + 0.16F, cageLight, 255);
            }
        }
        for (float ry : yRings) {
            drawBox(pose, cage, -cOff, ry - 0.10F, -cOff - 0.10F, cOff, ry + 0.10F, -cOff + 0.10F, cageLight, 255);
            drawBox(pose, cage, -cOff, ry - 0.10F,  cOff - 0.10F, cOff, ry + 0.10F,  cOff + 0.10F, cageLight, 255);
            drawBox(pose, cage, -cOff - 0.10F, ry - 0.10F, -cOff, -cOff + 0.10F, ry + 0.10F, cOff, cageLight, 255);
            drawBox(pose, cage,  cOff - 0.10F, ry - 0.10F, -cOff,  cOff + 0.10F, ry + 0.10F, cOff, cageLight, 255);
        }
        pose.pushPose();
        pose.translate(0.0D, 3.0D, 0.0D);
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 45.0F));
            drawBox(pose, cage, -0.49F, 0.70F, -1.30F, 0.49F, 0.80F, -0.92F, roofLight, 255);
            pose.popPose();
        }
        pose.popPose();
        if (active) {
            for (int rIdx = 0; rIdx < 2; rIdx++) {
                pose.pushPose();
                pose.translate(0.0D, stabY[rIdx], 0.0D);
                for (int s = 0; s < ringSegs; s++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(s * ringStep));
                    drawBox(pose, cage, stabR - 0.22F, -0.11F, -stabLen * 0.88F, stabR + 0.18F, 0.11F, stabLen * 0.88F,
                            LightTexture.FULL_BRIGHT, 255);
                    pose.popPose();
                }
                pose.popPose();
            }
        }

        // PASS 2: TEX_METAL (outer cage mid-nodes, roof corner bases & clamps, active stabilizer outer rings & pylons)
        VertexConsumer metal = buffers.getBuffer(RenderType.entitySolid(TEX_METAL));
        for (float sx : cSigns) {
            for (float sz : cSigns) {
                drawBox(pose, metal, sx - 0.14F, 0.36F, sz - 0.14F, sx + 0.14F, 0.64F, sz + 0.14F, cageLight, 255);
            }
        }
        for (float ry : yRings) {
            drawBox(pose, metal, -0.26F, ry - 0.16F, -cOff - 0.15F, 0.26F, ry + 0.16F, -cOff + 0.15F, cageLight, 255);
            drawBox(pose, metal, -0.26F, ry - 0.16F,  cOff - 0.15F, 0.26F, ry + 0.16F,  cOff + 0.15F, cageLight, 255);
            drawBox(pose, metal, -cOff - 0.15F, ry - 0.16F, -0.26F, -cOff + 0.15F, ry + 0.16F, 0.26F, cageLight, 255);
            drawBox(pose, metal,  cOff - 0.15F, ry - 0.16F, -0.26F,  cOff + 0.15F, ry + 0.16F, 0.26F, cageLight, 255);
        }
        pose.pushPose();
        pose.translate(0.0D, 3.0D, 0.0D);
        for (float sx : cryoSigns) {
            for (float sz : cryoSigns) {
                pose.pushPose();
                pose.translate(sx, 0.0D, sz);
                drawBox(pose, metal, -0.44F, 0.00F, -0.44F, 0.44F, 0.14F, 0.44F, roofLight, 255);
                pose.popPose();
            }
        }
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(45.0F + i * 90.0F));
            drawBox(pose, metal, -0.17F, 0.32F, 1.76F, 0.17F, 0.66F, 1.94F, roofLight, 255);
            pose.popPose();
        }
        pose.popPose();
        if (active) {
            for (int rIdx = 0; rIdx < 2; rIdx++) {
                boolean isTop = (rIdx == 1);
                pose.pushPose();
                pose.translate(0.0D, stabY[rIdx], 0.0D);
                for (int s = 0; s < ringSegs; s++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(s * ringStep));
                    drawBox(pose, metal, stabR - 0.12F, -0.14F, -stabLen, stabR + 0.26F, 0.14F, stabLen,
                            LightTexture.FULL_BRIGHT, 255);
                    pose.popPose();
                }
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
        }

        // PASS 3: TEX_ROOF (roof lens base collar)
        VertexConsumer roof = buffers.getBuffer(RenderType.entitySolid(TEX_ROOF));
        pose.pushPose();
        pose.translate(0.0D, 3.0D, 0.0D);
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 45.0F));
            drawBox(pose, roof, -0.50F, 0.00F, -1.32F, 0.50F, 0.18F, -0.92F, roofLight, 255);
            pose.popPose();
        }
        pose.popPose();

        // PASS 4: TEX_CRYO_FIN (4 roof cryo cooler fin blocks)
        VertexConsumer cryoFin = buffers.getBuffer(RenderType.entitySolid(TEX_CRYO_FIN));
        pose.pushPose();
        pose.translate(0.0D, 3.0D, 0.0D);
        for (float sx : cryoSigns) {
            for (float sz : cryoSigns) {
                pose.pushPose();
                pose.translate(sx, 0.0D, sz);
                drawBox(pose, cryoFin, -0.38F, 0.14F, -0.38F, 0.38F, 0.90F, 0.38F, roofLight, 255);
                pose.popPose();
            }
        }
        pose.popPose();

        // PASS 5: TEX_CRYO_PIPE (4 roof cryo cooler pipes + 4 diagonal roof pipes)
        VertexConsumer cryoPipe = buffers.getBuffer(RenderType.entitySolid(TEX_CRYO_PIPE));
        pose.pushPose();
        pose.translate(0.0D, 3.0D, 0.0D);
        for (float sx : cryoSigns) {
            for (float sz : cryoSigns) {
                pose.pushPose();
                pose.translate(sx, 0.0D, sz);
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
            pose.popPose();
        }
        pose.popPose();

        // PASS 6: TEX_LENS (roof octagonal lens ring + active stabilizer emitter teeth)
        VertexConsumer lens = buffers.getBuffer(RenderType.entitySolid(active ? TEX_LENS_ON : TEX_LENS_OFF));
        pose.pushPose();
        pose.translate(0.0D, 3.0D, 0.0D);
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 45.0F));
            drawBox(pose, lens, -0.47F, 0.18F, -1.28F, 0.47F, 0.70F, -0.94F, lensLight, 255);
            pose.popPose();
        }
        pose.popPose();
        if (active) {
            for (int rIdx = 0; rIdx < 2; rIdx++) {
                boolean isTop = (rIdx == 1);
                pose.pushPose();
                pose.translate(0.0D, stabY[rIdx], 0.0D);
                for (int s = 0; s < ringSegs; s++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(s * ringStep));
                    float emY0 = isTop ? -0.17F : 0.04F;
                    float emY1 = isTop ? -0.04F : 0.17F;
                    drawBox(pose, lens, stabR - 0.34F, emY0, -stabLen * 0.58F, stabR - 0.16F, emY1, stabLen * 0.58F,
                            LightTexture.FULL_BRIGHT, 255);
                    pose.popPose();
                }
                pose.popPose();
            }

            // PASS 7..10: ACTIVE BLACK HOLE, GYRO ORBIT RINGS, HALO/SHIELD/BEAMS, CYLINDER FIELD
            boolean isCharge = st.phase == SingularReactorStateSC.PHASE_CHARGE;
            float rHole, rRing1 = 0F, rRing2 = 0F, rShield, coreIntensity, spinMul = 1.0F;
            int shieldAlpha, arcAlpha, beamAlpha;

            if (isCharge) {
                float chargeFrac = Math.clamp((float) ((double) be.getIgnitionEu()
                        / SingularReactorStateSC.IGNITION_EU), 0.05F, 1.0F);
                rHole = (0.14F + 0.22F * chargeFrac) * (1.0F + 0.04F * (float) Math.sin(time * 0.45F));
                rShield = rHole + 0.24F;
                coreIntensity = Math.clamp(chargeFrac * 0.35F, 0.08F, 0.35F);
                shieldAlpha = 64;
                arcAlpha = 115;
                beamAlpha = 160;
            } else {
                float massF = (float) Math.clamp(st.mass, 0.0D, 1.0D);
                float compressFrac = st.phase == SingularReactorStateSC.PHASE_COMPRESS
                        ? Math.clamp(1.0F - (float) st.phaseTicks / SingularReactorStateSC.COMPRESS_TICKS, 0.05F, 1.0F)
                        : 1.0F;
                if (hasHole) {
                    rHole = massF <= 0.001F ? 0.05F : (0.06F + 0.62F * (float) Math.pow(massF, 0.80D));
                } else {
                    rHole = 0.10F + 0.36F * compressFrac;
                }
                float pulse = 1.0F + 0.022F * (float) Math.sin(time * (hasHole ? 0.50F : 0.30F));
                coreIntensity = Math.clamp((rHole - 0.06F) / 0.62F, 0.05F, 1.0F);
                float gap = 0.055F + 0.055F * coreIntensity;
                rRing1 = rHole + gap;
                rRing2 = rRing1 + gap;
                rShield = Math.min(1.08F, rRing2 + 0.075F + 0.055F * coreIntensity);
                rHole *= pulse;
                spinMul = st.phase == SingularReactorStateSC.PHASE_PULL ? 2.6F
                        : st.phase == SingularReactorStateSC.PHASE_DRAIN ? (0.28F + 0.72F * massF)
                        : (hasHole && massF < SingularReactorStateSC.LIGHT ? 1.85F : 1.0F);
                shieldAlpha = st.phase == SingularReactorStateSC.PHASE_PULL ? 105
                        : Math.round(48 + 46 * coreIntensity);
                arcAlpha = st.phase == SingularReactorStateSC.PHASE_PULL ? 180
                        : Math.round(90 + 70 * coreIntensity);
                beamAlpha = st.phase == SingularReactorStateSC.PHASE_PULL ? 225
                        : Math.round(135 + 70 * coreIntensity);
            }

            // PASS 7: TEX_HOLE (entitySolid)
            pose.pushPose();
            pose.translate(0.0D, 0.50D, 0.0D);
            VertexConsumer holeVc = buffers.getBuffer(RenderType.entitySolid(TEX_HOLE));
            if (isCharge) {
                drawSmoothSphere(pose, holeVc, rHole, 10, 18, LightTexture.FULL_BRIGHT, 255);
            } else {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees((time * 1.4F) % 360.0F));
                drawSmoothSphere(pose, holeVc, rHole, 14, 24, LightTexture.FULL_BRIGHT, 255);
                pose.popPose();
            }
            pose.popPose();

            // PASS 8: TEX_ORBIT (entitySolid)
            if (!isCharge) {
                pose.pushPose();
                pose.translate(0.0D, 0.50D, 0.0D);
                VertexConsumer orbitVc = buffers.getBuffer(RenderType.entitySolid(TEX_ORBIT));
                renderDysonOrbitRings(pose, orbitVc, rRing1, rRing2, coreIntensity, time, spinMul);
                pose.popPose();
            }

            // PASS 9: TEX_HALO (entityTranslucent — roof portal halo + containment shield + stabilizer beams)
            VertexConsumer haloVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_HALO));
            pose.pushPose();
            pose.translate(0.0D, 3.0D, 0.0D);
            float portalPulse = 0.05F * (float) Math.sin(time * 0.35F);
            drawBox(pose, haloVc, -0.84F, 0.28F + portalPulse, -0.84F, 0.84F, 0.50F + portalPulse, 0.84F,
                    LightTexture.FULL_BRIGHT, hasHole ? 215 : 145);
            pose.popPose();

            pose.pushPose();
            pose.translate(0.0D, 0.50D, 0.0D);
            renderContainmentShield(pose, haloVc, rShield, time, shieldAlpha, arcAlpha);
            renderStabilizerBeamsToShield(pose, haloVc, time, rShield, beamAlpha);
            pose.popPose();

            // PASS 10: TEX_FIELD (entityTranslucent — rotating cylindrical energy field)
            pose.pushPose();
            pose.translate(0.0D, 0.50D, 0.0D);
            VertexConsumer fieldVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_FIELD));
            renderStabilizerCylinderField(pose, fieldVc, time,
                    (!isCharge && st.phase == SingularReactorStateSC.PHASE_PULL) ? 1.0F : coreIntensity);
            pose.popPose();
        }

        pose.popPose();
    }

    /**
     * Renders two nested metallic Dyson gyro-orbit rings strictly inside the containment shield.
     * Both rings scale dynamically with the black hole mass and feature micro-textured industrial
     * structural spires along their outer & inner edges, rotating on crossing tilted axes.
     */
    private static void renderDysonOrbitRings(
            PoseStack pose, VertexConsumer orbitVc,
            float rInner, float rOuter, float scaleT, float time, float spinMul
    ) {
        float thickness = 0.011F + 0.010F * scaleT;
        float bandHalfH = 0.030F + 0.034F * scaleT;

        // Ring 1 (Inner, steep tilted gyro orbit ~66 deg)
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((time * 1.45F * spinMul) % 360.0F));
        pose.mulPose(Axis.XP.rotationDegrees(66.0F));
        pose.mulPose(Axis.YP.rotationDegrees((time * 3.1F * spinMul) % 360.0F));
        drawTexturedGyroRing(pose, orbitVc, rInner, thickness, bandHalfH, 32, 1);
        pose.popPose();

        // Ring 2 (Outer, counter-tilted ~26 deg crossing orbit)
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((-time * 1.15F * spinMul) % 360.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(-26.0F));
        pose.mulPose(Axis.XP.rotationDegrees(14.0F));
        pose.mulPose(Axis.YP.rotationDegrees((-time * 2.35F * spinMul) % 360.0F));
        drawTexturedGyroRing(pose, orbitVc, rOuter, thickness * 1.08F, bandHalfH * 1.12F, 32, 2);
        pose.popPose();
    }

    private static void drawTexturedGyroRing(
            PoseStack pose, VertexConsumer vc,
            float radius, float halfThick, float halfHeight, int segs, int seed
    ) {
        float step = 360.0F / segs;
        float segLen = (float) (2.0D * Math.PI * radius / segs) * 0.56F;
        for (int s = 0; s < segs; s++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(s * step));
            // Core solid metallic band segment
            drawBox(pose, vc, radius - halfThick, -halfHeight, -segLen,
                    radius + halfThick, halfHeight, segLen, LightTexture.FULL_BRIGHT, 255);

            // Deterministic jagged Dyson-megastructure spires along outer & inner faces
            int hCode = (s * 7 + seed * 11) % 5;
            if (hCode >= 2) {
                float spireOut = halfThick * (1.2F + 0.65F * (hCode - 1));
                float spireH = halfHeight * (0.42F + 0.14F * hCode);
                float spireW = segLen * 0.42F;
                float yOff = ((s + seed) % 3 - 1) * halfHeight * 0.35F;
                drawBox(pose, vc, radius + halfThick, yOff - spireH, -spireW,
                        radius + halfThick + spireOut, yOff + spireH, spireW,
                        LightTexture.FULL_BRIGHT, 255);
            }
            int inCode = (s * 5 + seed * 17) % 4;
            if (inCode >= 2) {
                float spireIn = halfThick * (0.85F + 0.45F * (inCode - 1));
                float spireH = halfHeight * 0.55F;
                float spireW = segLen * 0.36F;
                drawBox(pose, vc, radius - halfThick - spireIn, -spireH, -spireW,
                        radius - halfThick, spireH, spireW,
                        LightTexture.FULL_BRIGHT, 255);
            }
            pose.popPose();
        }
    }

    /**
     * Renders the spherical translucent containment energy shield surrounding the black hole,
     * plus subtle rotating field lattice bands along its surface so the shield clearly reads as
     * a live force field fed by the upper and lower stabilizer beams.
     */
    private static void renderContainmentShield(
            PoseStack pose, VertexConsumer haloVc, float radius, float time, int shellAlpha, int bandAlpha
    ) {
        float shieldPulse = 1.0F + 0.018F * (float) Math.sin(time * 0.22F);
        float r = radius * shieldPulse;

        // Smooth translucent spherical energy dome
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((time * 1.1F) % 360.0F));
        drawSmoothSphere(pose, haloVc, r, 12, 24, LightTexture.FULL_BRIGHT, shellAlpha);
        pose.popPose();

        // Subtle glowing containment field bands hugging the shield surface (upper & lower beam-contact latitudes)
        float bandLat = (float) Math.toRadians(42.0D);
        float bandR = (r + 0.014F) * (float) Math.cos(bandLat);
        float bandY = (r + 0.014F) * (float) Math.sin(bandLat);
        int segs = 24;
        float step = 360.0F / segs;
        float segLen = (float) (2.0D * Math.PI * bandR / segs) * 0.56F;

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((-time * 2.2F) % 360.0F));
        for (float sy : new float[]{-bandY, bandY}) {
            for (int s = 0; s < segs; s++) {
                pose.pushPose();
                pose.translate(0.0D, sy, 0.0D);
                pose.mulPose(Axis.YP.rotationDegrees(s * step));
                drawBox(pose, haloVc, bandR - 0.022F, -0.022F, -segLen, bandR + 0.022F, 0.022F, segLen,
                        LightTexture.FULL_BRIGHT, bandAlpha);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    /**
     * Connects the 8 upper and 8 lower stabilizer ring emitters straight to the outer surface of
     * the spherical containment shield (never penetrating inside the shield into the black hole!).
     */
    private static void renderStabilizerBeamsToShield(
            PoseStack pose, VertexConsumer haloVc, float time, float shieldR, int alpha
    ) {
        float contactLat = (float) Math.toRadians(42.0D);
        float hitR = shieldR * (float) Math.cos(contactLat);
        float hitY = shieldR * (float) Math.sin(contactLat);
        float stabR = 1.36F;
        float stabY = 1.28F;
        float beamHalf = 0.036F + 0.008F * (float) Math.sin(time * 0.30F);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((time * 1.8F) % 360.0F));
        for (int a = 0; a < 8; a++) {
            float rad = (float) Math.toRadians(a * 45.0D);
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);

            float sx = stabR * cos;
            float sz = stabR * sin;
            float hx = hitR * cos;
            float hz = hitR * sin;

            // Upper beam: stabilizer emitter -> upper shield contact node
            drawBeamBetween(pose, haloVc, sx, stabY, sz, hx, hitY, hz, beamHalf, LightTexture.FULL_BRIGHT, alpha);
            // Lower beam: stabilizer emitter -> lower shield contact node
            drawBeamBetween(pose, haloVc, sx, -stabY, sz, hx, -hitY, hz, beamHalf, LightTexture.FULL_BRIGHT, alpha);

            // Glowing energy contact nodes on the shield surface where each beam projects the field
            float node = 0.068F;
            drawBox(pose, haloVc, hx - node, hitY - node, hz - node, hx + node, hitY + node, hz + node,
                    LightTexture.FULL_BRIGHT, Math.min(240, alpha + 35));
            drawBox(pose, haloVc, hx - node, -hitY - node, hz - node, hx + node, -hitY + node, hz + node,
                    LightTexture.FULL_BRIGHT, Math.min(240, alpha + 35));
        }
        pose.popPose();
    }

    /**
     * Renders a rotating translucent cylindrical energy field spanning the full diameter
     * between the upper and lower circular stabilizer rings. Its color vibrancy and opacity
     * scale smoothly with the black hole core size (intensity 0..1): subtle dim violet when
     * the core is tiny (start/drain), vivid glowing crimson-violet when the core is large.
     */
    private static void renderStabilizerCylinderField(
            PoseStack pose, VertexConsumer fieldVc, float time, float intensity
    ) {
        float t = Math.clamp(intensity, 0.0F, 1.0F);
        float pulse = 0.90F + 0.10F * (float) Math.sin(time * 0.20F);

        // Color shifts smoothly from muted deep violet (tiny core) to vivid glowing magenta-violet (large core)
        int r = Math.clamp(Math.round((105 + 150 * t) * pulse), 0, 255);
        int g = Math.clamp(Math.round((32 + 54 * t) * pulse), 0, 255);
        int b = Math.clamp(Math.round((150 + 105 * t) * pulse), 0, 255);
        int outerAlpha = Math.clamp(Math.round((26 + 86 * t) * pulse), 20, 120);
        int innerAlpha = Math.clamp(Math.round((16 + 52 * t) * pulse), 12, 76);

        // Outer rotating energy curtain hugging the stabilizer rings (r = 1.48, y = -1.24..+1.24)
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((time * (1.8F + 2.4F * t)) % 360.0F));
        drawCylinderShell(pose, fieldVc, 1.48F, -1.24F, 1.24F, 32, r, g, b, outerAlpha, 4);
        pose.popPose();

        // Subtle counter-rotating inner harmonic layer for richer depth & unmistakable spinning motion
        int r2 = Math.clamp(Math.round((130 + 125 * t) * pulse), 0, 255);
        int g2 = Math.clamp(Math.round((24 + 42 * t) * pulse), 0, 255);
        int b2 = Math.clamp(Math.round((175 + 80 * t) * pulse), 0, 255);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((-time * (1.2F + 1.6F * t)) % 360.0F));
        drawCylinderShell(pose, fieldVc, 1.42F, -1.24F, 1.24F, 32, r2, g2, b2, innerAlpha, 8);
        pose.popPose();
    }

    private static void drawCylinderShell(
            PoseStack pose, VertexConsumer vc,
            float radius, float y0, float y1, int segs,
            int r, int g, int b, int alpha, int segsPerTile
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;
        int light = LightTexture.FULL_BRIGHT;

        for (int i = 0; i < segs; i++) {
            double a0 = 2.0D * Math.PI * i / segs;
            double a1 = 2.0D * Math.PI * (i + 1) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float x0 = radius * c0, z0 = radius * s0;
            float x1 = radius * c1, z1 = radius * s1;
            int local = i % segsPerTile;
            float u0 = (float) local / segsPerTile;
            float u1 = (float) (local + 1) / segsPerTile;

            vc.addVertex(m, x0, y0, z0).setColor(r, g, b, alpha).setUv(u0, 0.0F).setOverlay(ov).setLight(light).setNormal(last, c0, 0.0F, s0);
            vc.addVertex(m, x0, y1, z0).setColor(r, g, b, alpha).setUv(u0, 1.0F).setOverlay(ov).setLight(light).setNormal(last, c0, 0.0F, s0);
            vc.addVertex(m, x1, y1, z1).setColor(r, g, b, alpha).setUv(u1, 1.0F).setOverlay(ov).setLight(light).setNormal(last, c1, 0.0F, s1);
            vc.addVertex(m, x1, y0, z1).setColor(r, g, b, alpha).setUv(u1, 0.0F).setOverlay(ov).setLight(light).setNormal(last, c1, 0.0F, s1);
        }
    }

    private static void drawSmoothSphere(
            PoseStack pose, VertexConsumer vc, float radius, int latSteps, int lonSteps, int light, int alpha
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;

        for (int i = 0; i < latSteps; i++) {
            double lat0 = Math.PI * (-0.5D + (double) i / latSteps);
            double lat1 = Math.PI * (-0.5D + (double) (i + 1) / latSteps);
            float y0 = (float) Math.sin(lat0);
            float r0 = (float) Math.cos(lat0);
            float y1 = (float) Math.sin(lat1);
            float r1 = (float) Math.cos(lat1);
            float v0 = (float) i / latSteps;
            float v1 = (float) (i + 1) / latSteps;

            for (int j = 0; j < lonSteps; j++) {
                double lon0 = 2.0D * Math.PI * j / lonSteps;
                double lon1 = 2.0D * Math.PI * (j + 1) / lonSteps;
                float c0 = (float) Math.cos(lon0);
                float s0 = (float) Math.sin(lon0);
                float c1 = (float) Math.cos(lon1);
                float s1 = (float) Math.sin(lon1);
                float u0 = (float) j / lonSteps;
                float u1 = (float) (j + 1) / lonSteps;

                float nx00 = r0 * c0, ny00 = y0, nz00 = r0 * s0;
                float nx01 = r0 * c1, ny01 = y0, nz01 = r0 * s1;
                float nx11 = r1 * c1, ny11 = y1, nz11 = r1 * s1;
                float nx10 = r1 * c0, ny10 = y1, nz10 = r1 * s0;

                float shade = 0.78F + 0.22F * ((ny00 + ny10) * 0.5F + 1.0F) * 0.5F;
                int c = Math.clamp(Math.round(255 * shade), 0, 255);

                vc.addVertex(m, nx00 * radius, ny00 * radius, nz00 * radius).setColor(c, c, c, alpha).setUv(u0, v0).setOverlay(ov).setLight(light).setNormal(last, nx00, ny00, nz00);
                vc.addVertex(m, nx10 * radius, ny10 * radius, nz10 * radius).setColor(c, c, c, alpha).setUv(u0, v1).setOverlay(ov).setLight(light).setNormal(last, nx10, ny10, nz10);
                vc.addVertex(m, nx11 * radius, ny11 * radius, nz11 * radius).setColor(c, c, c, alpha).setUv(u1, v1).setOverlay(ov).setLight(light).setNormal(last, nx11, ny11, nz11);
                vc.addVertex(m, nx01 * radius, ny01 * radius, nz01 * radius).setColor(c, c, c, alpha).setUv(u1, v0).setOverlay(ov).setLight(light).setNormal(last, nx01, ny01, nz01);
            }
        }
    }

    private static void drawBeamBetween(
            PoseStack pose, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float halfW, int light, int alpha
    ) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-4F) return;
        float ux = dx / len, uy = dy / len, uz = dz / len;

        // Orthonormal basis (px,py,pz) and (qx,qy,qz) perpendicular to beam direction u
        float rx = Math.abs(uy) < 0.9F ? 0.0F : 1.0F;
        float ry = Math.abs(uy) < 0.9F ? 1.0F : 0.0F;
        float rz = 0.0F;
        float px = uy * rz - uz * ry;
        float py = uz * rx - ux * rz;
        float pz = ux * ry - uy * rx;
        float plen = (float) Math.sqrt(px * px + py * py + pz * pz);
        px = px / plen * halfW;
        py = py / plen * halfW;
        pz = pz / plen * halfW;

        float qx = (uy * pz - uz * py) / halfW * halfW;
        float qy = (uz * px - ux * pz) / halfW * halfW;
        float qz = (ux * py - uy * px) / halfW * halfW;

        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;

        // 4 sides of the beam prism (CCW outward)
        quad(m, last, vc, x0 + px + qx, y0 + py + qy, z0 + pz + qz, x0 - px + qx, y0 - py + qy, z0 - pz + qz,
                x1 - px + qx, y1 - py + qy, z1 - pz + qz, x1 + px + qx, y1 + py + qy, z1 + pz + qz, 0, 1, 0, 1.0F, light, ov, alpha);
        quad(m, last, vc, x0 - px - qx, y0 - py - qy, z0 - pz - qz, x0 + px - qx, y0 + py - qy, z0 + pz - qz,
                x1 + px - qx, y1 + py - qy, z1 + pz - qz, x1 - px - qx, y1 - py - qy, z1 - pz - qz, 0, -1, 0, 0.85F, light, ov, alpha);
        quad(m, last, vc, x0 + px - qx, y0 + py - qy, z0 + pz - qz, x0 + px + qx, y0 + py + qy, z0 + pz + qz,
                x1 + px + qx, y1 + py + qy, z1 + pz + qz, x1 + px - qx, y1 + py - qy, z1 + pz - qz, 1, 0, 0, 0.92F, light, ov, alpha);
        quad(m, last, vc, x0 - px + qx, y0 - py + qy, z0 - pz + qz, x0 - px - qx, y0 - py - qy, z0 - pz - qz,
                x1 - px - qx, y1 - py - qy, z1 - pz - qz, x1 - px + qx, y1 - py + qy, z1 - pz + qz, -1, 0, 0, 0.92F, light, ov, alpha);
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
