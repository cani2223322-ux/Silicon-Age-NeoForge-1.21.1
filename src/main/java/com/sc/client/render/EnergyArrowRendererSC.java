package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.equipment.BowType;
import com.sc.item.EnergyBowSC;
import com.sc.item.EnergyBowSC.EnergyArrowEntitySC;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Pure PoseStack + VertexConsumer (shader-safe) 3D glowing plasma lance renderer for EnergyArrowEntitySC.
 */
public final class EnergyArrowRendererSC extends EntityRenderer<EnergyArrowEntitySC> {

    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");

    public EnergyArrowRendererSC(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(EnergyArrowEntitySC entity) {
        return WHITE_TEX;
    }

    @Override
    public void render(
            EnergyArrowEntitySC entity,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight
    ) {
        BowType type = entity.getBowType();
        int glowRgb = EnergyBowSC.bowAccentRgb(type, entity.getScheme());
        int coreRgb = mix(glowRgb, 0xFFFFFF, 0.78F);

        poseStack.pushPose();
        try {
            float yRot = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
            float xRot = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
            poseStack.mulPose(Axis.YP.rotationDegrees(yRot - 90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(xRot));

            float shake = entity.shakeTime - partialTick;
            if (shake > 0.0F) {
                float wobble = -Mth.sin(shake * 3.0F) * shake;
                poseStack.mulPose(Axis.ZP.rotationDegrees(wobble));
            }

            poseStack.scale(0.056F, 0.056F, 0.056F);
            PoseStack.Pose pose = poseStack.last();

            int ov = OverlayTexture.NO_OVERLAY;

            // Strict sequential passes: finish all GLOW vertices before requesting TRANSLUCENT
            // (shared BufferBuilder in 1.21.1 + Sodium throws IllegalStateException: Not building!).
            VertexConsumer glow = buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX));
            // Core glowing shaft (-8 .. +5.8)
            box(glow, pose, -8.0F, -0.35F, -0.35F, 5.8F, 0.35F, 0.35F, coreRgb, 255, ov);
            // Plasma spearhead (+4.8 .. +8.4)
            box(glow, pose, 4.8F, -0.95F, -0.40F, 6.9F, 0.95F, 0.40F, glowRgb, 255, ov);
            box(glow, pose, 4.8F, -0.40F, -0.95F, 6.9F, 0.40F, 0.95F, glowRgb, 255, ov);
            box(glow, pose, 6.5F, -0.48F, -0.48F, 8.4F, 0.48F, 0.48F, coreRgb, 255, ov);
            // Cross plasma fletching (-8.2 .. -4.8)
            box(glow, pose, -8.2F, -1.25F, -0.18F, -4.8F, 1.25F, 0.18F, glowRgb, 255, ov);
            box(glow, pose, -8.2F, -0.18F, -1.25F, -4.8F, 0.18F, 1.25F, glowRgb, 255, ov);

            VertexConsumer trans = buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
            // Outer shaft sheath & spearhead halo
            box(trans, pose, -8.4F, -0.78F, -0.78F, 6.2F, 0.78F, 0.78F, glowRgb, 135, ov);
            box(trans, pose, 4.4F, -1.35F, -1.35F, 8.8F, 1.35F, 1.35F, glowRgb, 105, ov);
            // Extra plasma collar ring for Exo / Singular / Explosive / Vortex arrows
            if (type.ordinal() >= BowType.EXO.ordinal()
                    || entity.hasFlag(EnergyBowSC.FLAG_VORTEX)
                    || entity.hasFlag(EnergyBowSC.FLAG_EXPLOSIVE)) {
                box(trans, pose, 1.0F, -1.55F, -1.55F, 2.2F, 1.55F, 1.55F, glowRgb, 115, ov);
            }
        } finally {
            poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }

    private static void box(VertexConsumer vc, PoseStack.Pose pose,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            int rgb, int alpha, int overlay) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int l = LightTexture.FULL_BRIGHT;
        quad(vc, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, r, g, b, alpha, l, overlay);
        quad(vc, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, r, g, b, alpha, l, overlay);
        quad(vc, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, r, g, b, alpha, l, overlay);
        quad(vc, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, r, g, b, alpha, l, overlay);
        quad(vc, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, r, g, b, alpha, l, overlay);
        quad(vc, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, r, g, b, alpha, l, overlay);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float nx, float ny, float nz,
                             int r, int g, int b, int a, int light, int overlay) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(1, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1, 1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0, 1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
