package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityGeneratorSC;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * 3D superstructure & interior plasma renderer for #8 Tokamak XV (7x3x7) — Variant 2 "Cryo-Station XV":
 * - 4 corner cryogenic liquid-helium heat-exchanger towers on the roof (x,z = +-2, y = +2)
 * - 4 elevated cryogenic coolant pipes connecting the 4 corner towers around the roof deck
 * - Raised central octagonal magnetic containment crown ring with dark-violet illuminated status grilles
 * - Dense fast-rotating monotone dark-violet plasma torus weaving inside the 7x3x7 chamber (visible through lead glass)
 * Pure PoseStack + RenderType.entitySolid / entityTranslucent, shader-safe.
 */
public final class TokamakXvRendererSC {

    private static final ResourceLocation TEX_CRYO_FIN =
            SiliconAgeMod.id("textures/block/tokamak_xv_ctm/cryo_fin.png");
    private static final ResourceLocation TEX_CRYO_PIPE =
            SiliconAgeMod.id("textures/block/tokamak_xv_ctm/cryo_pipe.png");
    private static final ResourceLocation TEX_CROWN_OFF =
            SiliconAgeMod.id("textures/block/tokamak_xv_ctm/crown_ring_off.png");
    private static final ResourceLocation TEX_CROWN_ON =
            SiliconAgeMod.id("textures/block/tokamak_xv_ctm/crown_ring_on.png");
    private static final ResourceLocation TEX_METAL =
            SiliconAgeMod.id("textures/block/tokamak_xv_ctm/wall_rib.png");
    private static final ResourceLocation TEX_ROOF =
            SiliconAgeMod.id("textures/block/tokamak_xv_ctm/roof_panel.png");
    private static final ResourceLocation TEX_PLASMA_ON =
            SiliconAgeMod.id("textures/block/tokamak_plasma_on.png");
    private static final ResourceLocation TEX_PLASMA_CHARGE =
            SiliconAgeMod.id("textures/block/tokamak_plasma_charge.png");

    private TokamakXvRendererSC() {}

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

        int roofLight = LevelRenderer.getLightColor(level, be.getBlockPos().above(2));
        boolean powerOn = be.isPowerOn();
        boolean ignited = be.isIgnited();
        boolean active = powerOn && ignited && be.getLastOutputEu() > 0L;
        boolean charging = powerOn && !ignited && be.getIgnitionEu() > 0L;
        float time = (level.getGameTime() % 24000L) + partialTick;

        pose.pushPose();
        // Origin at center of the core block (0.5, 0.0, 0.5)
        pose.translate(0.5D, 0.0D, 0.5D);

        // =====================================================================
        // 1. ROOF SUPERSTRUCTURE (resting flush on top of y = +1 roof -> y = 2.0)
        // =====================================================================
        pose.pushPose();
        pose.translate(0.0D, 2.0D, 0.0D);

        // Strict sequential MultiBufferSource passes (Sodium/EMI safe)
        float[] signs = {-2.0F, 2.0F};
        int crownLight = active ? LightTexture.FULL_BRIGHT : roofLight;

        // 1A. TEX_METAL: 4 plinths, 16 corner ribs, crossed caps, 4 junction blocks, 8 crown rim plates
        VertexConsumer metal = buffers.getBuffer(RenderType.entitySolid(TEX_METAL));
        for (float sx : signs) {
            for (float sz : signs) {
                pose.pushPose();
                pose.translate(sx, 0.0D, sz);
                drawBox(pose, metal, -0.44F, 0.00F, -0.44F, 0.44F, 0.16F, 0.44F, roofLight, 255);
                for (float rx : new float[]{-0.39F, 0.31F}) {
                    for (float rz : new float[]{-0.39F, 0.31F}) {
                        drawBox(pose, metal, rx, 0.14F, rz, rx + 0.08F, 1.00F, rz + 0.08F, roofLight, 255);
                    }
                }
                drawBox(pose, metal, -0.44F, 0.96F, -0.14F, 0.44F, 1.12F, 0.14F, roofLight, 255);
                drawBox(pose, metal, -0.14F, 0.96F, -0.44F, 0.14F, 1.12F, 0.44F, roofLight, 255);
                pose.popPose();
            }
        }
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 90.0F));
            drawBox(pose, metal, -0.24F, 0.00F, -2.22F, 0.24F, 0.64F, -1.78F, roofLight, 255);
            pose.popPose();
        }
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 45.0F));
            drawBox(pose, metal, -0.50F, 0.72F, -1.35F, 0.50F, 0.80F, -0.95F, roofLight, 255);
            pose.popPose();
        }

        // 1B. TEX_CRYO_FIN: 4 fin cores
        VertexConsumer cryoFin = buffers.getBuffer(RenderType.entitySolid(TEX_CRYO_FIN));
        for (float sx : signs) {
            for (float sz : signs) {
                pose.pushPose();
                pose.translate(sx, 0.0D, sz);
                drawBox(pose, cryoFin, -0.36F, 0.16F, -0.36F, 0.36F, 0.96F, 0.36F, roofLight, 255);
                pose.popPose();
            }
        }

        // 1C. TEX_ROOF: 4 top center caps + 8 crown collars
        VertexConsumer roof = buffers.getBuffer(RenderType.entitySolid(TEX_ROOF));
        for (float sx : signs) {
            for (float sz : signs) {
                pose.pushPose();
                pose.translate(sx, 0.0D, sz);
                drawBox(pose, roof, -0.22F, 1.02F, -0.22F, 0.22F, 1.14F, 0.22F, roofLight, 255);
                pose.popPose();
            }
        }
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 45.0F));
            drawBox(pose, roof, -0.52F, 0.00F, -1.36F, 0.52F, 0.22F, -0.96F, roofLight, 255);
            pose.popPose();
        }

        // 1D. TEX_CRYO_PIPE: 4 perimeter pipes
        VertexConsumer cryoPipe = buffers.getBuffer(RenderType.entitySolid(TEX_CRYO_PIPE));
        drawBox(pose, cryoPipe, -1.62F, 0.34F, -2.14F, 1.62F, 0.58F, -1.86F, roofLight, 255);
        drawBox(pose, cryoPipe, -1.62F, 0.34F,  1.86F, 1.62F, 0.58F,  2.14F, roofLight, 255);
        drawBox(pose, cryoPipe, -2.14F, 0.34F, -1.62F, -1.86F, 0.58F, 1.62F, roofLight, 255);
        drawBox(pose, cryoPipe,  1.86F, 0.34F, -1.62F,  2.14F, 0.58F, 1.62F, roofLight, 255);

        // 1E. TEX_CROWN: 4 radial bridges + 8 crown housings
        VertexConsumer crown = buffers.getBuffer(RenderType.entitySolid(active ? TEX_CROWN_ON : TEX_CROWN_OFF));
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 90.0F));
            drawBox(pose, crown, -0.18F, 0.10F, -1.78F, 0.18F, 0.48F, -1.26F, crownLight, 255);
            pose.popPose();
        }
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 45.0F));
            drawBox(pose, crown, -0.48F, 0.22F, -1.32F, 0.48F, 0.72F, -0.98F, crownLight, 255);
            pose.popPose();
        }
        pose.popPose(); // end roof superstructure

        // =====================================================================
        // 2. INTERIOR DENSE DARK-VIOLET PLASMA TORUS (y = 0.50 inside 7x3x7)
        //    Visible through the panoramic lead-glass middle wall band!
        // =====================================================================
        if (active || charging) {
            ResourceLocation plasmaTex = active ? TEX_PLASMA_ON : TEX_PLASMA_CHARGE;
            float pulse = 1.0F + 0.035F * (float) Math.sin(time * (active ? 0.48F : 0.24F));
            float rotDeg = (time * (active ? 8.2F : 2.8F)) % 360.0F;
            float ringR = 1.72F;
            float ringY = 0.50F;
            int segments = 32;
            float stepDeg = 360.0F / segments;
            float segLen = (float) (2.0 * Math.PI * ringR / segments) * 0.68F;

            VertexConsumer coreGlow = buffers.getBuffer(RenderType.entitySolid(plasmaTex));
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(rotDeg));
            float innerHalf = (active ? 0.15F : 0.09F) * pulse;
            for (int s = 0; s < segments; s++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(s * stepDeg));
                drawBox(pose, coreGlow,
                        ringR - innerHalf, ringY - innerHalf, -segLen,
                        ringR + innerHalf, ringY + innerHalf, segLen,
                        LightTexture.FULL_BRIGHT, 255);
                pose.popPose();
            }
            pose.popPose();

            VertexConsumer aura = buffers.getBuffer(RenderType.entityTranslucent(plasmaTex));
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-rotDeg * 0.60F));
            float outerHalf = (active ? 0.22F : 0.14F) * pulse;
            int alpha = active ? 226 : 150;
            for (int s = 0; s < segments; s++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(s * stepDeg));
                drawBox(pose, aura,
                        ringR - outerHalf, ringY - outerHalf, -segLen * 1.12F,
                        ringR + outerHalf, ringY + outerHalf, segLen * 1.12F,
                        LightTexture.FULL_BRIGHT, alpha);
                pose.popPose();
            }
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
