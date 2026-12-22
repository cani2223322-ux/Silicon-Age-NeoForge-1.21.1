package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeVortexBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * 3D seamless emerald-green return portal renderer for End B (the far ringless vortex spawned
 * at the destination so players can see it clearly and walk straight back to their bridge!).
 * Pure PoseStack + RenderType.entityTranslucent, shader-safe and EntityCulling-safe.
 */
public final class BridgeVortexRendererSC implements BlockEntityRenderer<BridgeVortexBlockEntity> {

    private static final ResourceLocation TEX_VORTEX_GROUND =
            SiliconAgeMod.id("textures/block/bridge_ctm/vortex_ground.png");
    private static final ResourceLocation TEX_VORTEX_SPACE =
            SiliconAgeMod.id("textures/block/bridge_ctm/vortex_space.png");
    private static final ResourceLocation TEX_BEAM =
            SiliconAgeMod.id("textures/block/bridge_ctm/beam_emerald.png");

    public BridgeVortexRendererSC(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public AABB getRenderBoundingBox(BridgeVortexBlockEntity be) {
        BlockPos p = be.getBlockPos();
        if (!be.isMaster() || be.getEnd() != 1) {
            return new AABB(p);
        }
        int r = be.getSize() / 2 + 2;
        return new AABB(p.getX() - r, p.getY() - r, p.getZ() - r, p.getX() + r + 1, p.getY() + r + 1, p.getZ() + r + 1);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public boolean shouldRenderOffScreen(BridgeVortexBlockEntity be) {
        return be.isMaster() && be.getEnd() == 1;
    }

    @Override
    public void render(
            BridgeVortexBlockEntity be,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            int packedOverlay
    ) {
        // End A (end == 0) is rendered seamlessly inside the ring by BridgeRendererSC;
        // End B (end == 1) renders here on its central master cell as a free-standing ringless emerald portal!
        if (!be.isMaster() || be.getEnd() != 1) {
            return;
        }
        var level = be.getLevel();
        if (level == null) {
            return;
        }

        int size = Math.max(3, be.getSize());
        float half = size * 0.5F;
        boolean space = be.isSpace();
        float time = (level.getGameTime() % 24000L) + partialTick;
        float pulse = 0.85F + 0.15F * (float) Math.sin(time * 0.18F);

        ResourceLocation vortexTex = space ? TEX_VORTEX_SPACE : TEX_VORTEX_GROUND;
        VertexConsumer vortexVc = buffers.getBuffer(RenderType.entityTranslucent(vortexTex));
        VertexConsumer rimVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_BEAM));

        pose.pushPose();
        pose.translate(0.5D, 0.5D, 0.5D);
        if (be.getAxis() == Direction.Axis.Z) {
            pose.mulPose(Axis.YP.rotationDegrees(-90.0F));
        }

        // 1. Deep dark-emerald swirling backing sheet (clockwise)
        float angSlow = (time * 0.024F) % ((float) Math.PI * 2.0F);
        drawRotatingUvDoubleQuad(pose, vortexVc, half, 0.015F, angSlow, 0.68F, 16, 126, 66, 215);

        // 2. Bright emerald-green plasma vortex (counter-clockwise)
        float angFast = -(time * (space ? 0.056F : 0.044F)) % ((float) Math.PI * 2.0F);
        float scalePulse = 0.64F + 0.04F * (float) Math.sin(time * 0.16F);
        drawRotatingUvDoubleQuad(pose, vortexVc, half, 0.055F, angFast, scalePulse, 88, 255, 156, 224);

        // 3. Glowing circular emerald energy ring framing the ringless End B return portal!
        int segs = 28;
        float step = 360.0F / segs;
        float ringR = half * 1.03F;
        float segLen = (float) (2.0D * Math.PI * ringR / segs) * 0.60F;
        float thick = 0.10F + 0.025F * pulse;
        int rimAlpha = Math.round(175 + 55 * pulse);

        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees((time * 1.6F) % 360.0F));
        for (int s = 0; s < segs; s++) {
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(s * step));
            float wave = 0.85F + 0.15F * (float) Math.sin(time * 0.30F + s * 0.7F);
            drawBox(pose, rimVc, ringR - thick, -segLen, -0.09F, ringR + thick * 0.55F, segLen, 0.09F,
                    Math.round(64 * wave), Math.round(255 * wave), Math.round(145 * wave), rimAlpha);
            pose.popPose();
        }
        pose.popPose();

        pose.popPose();
    }

    private static void drawRotatingUvDoubleQuad(
            PoseStack pose, VertexConsumer vc,
            float half, float zOffset, float angleRad, float uvRadius,
            int r, int g, int b, int alpha
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;
        int light = LightTexture.FULL_BRIGHT;

        float cos = (float) Math.cos(angleRad);
        float sin = (float) Math.sin(angleRad);
        float hr = uvRadius * 0.5F;

        float u0 = 0.5F + (-hr * cos - (-hr) * sin);
        float v0 = 0.5F + (-hr * sin + (-hr) * cos);
        float u1 = 0.5F + (-hr * cos - (hr) * sin);
        float v1 = 0.5F + (-hr * sin + (hr) * cos);
        float u2 = 0.5F + (hr * cos - (hr) * sin);
        float v2 = 0.5F + (hr * sin + (hr) * cos);
        float u3 = 0.5F + (hr * cos - (-hr) * sin);
        float v3 = 0.5F + (hr * sin + (-hr) * cos);

        vc.addVertex(m, -half, half, zOffset).setColor(r, g, b, alpha).setUv(u0, v0).setOverlay(ov).setLight(light).setNormal(last, 0, 0, 1);
        vc.addVertex(m, -half, -half, zOffset).setColor(r, g, b, alpha).setUv(u1, v1).setOverlay(ov).setLight(light).setNormal(last, 0, 0, 1);
        vc.addVertex(m, half, -half, zOffset).setColor(r, g, b, alpha).setUv(u2, v2).setOverlay(ov).setLight(light).setNormal(last, 0, 0, 1);
        vc.addVertex(m, half, half, zOffset).setColor(r, g, b, alpha).setUv(u3, v3).setOverlay(ov).setLight(light).setNormal(last, 0, 0, 1);

        vc.addVertex(m, half, half, -zOffset).setColor(r, g, b, alpha).setUv(u0, v0).setOverlay(ov).setLight(light).setNormal(last, 0, 0, -1);
        vc.addVertex(m, half, -half, -zOffset).setColor(r, g, b, alpha).setUv(u1, v1).setOverlay(ov).setLight(light).setNormal(last, 0, 0, -1);
        vc.addVertex(m, -half, -half, -zOffset).setColor(r, g, b, alpha).setUv(u2, v2).setOverlay(ov).setLight(light).setNormal(last, 0, 0, -1);
        vc.addVertex(m, -half, half, -zOffset).setColor(r, g, b, alpha).setUv(u3, v3).setOverlay(ov).setLight(light).setNormal(last, 0, 0, -1);
    }

    private static void drawBox(
            PoseStack pose, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            int r, int g, int b, int alpha
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;
        int light = LightTexture.FULL_BRIGHT;

        quad(m, last, vc, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, r, g, b, light, ov, alpha);
        quad(m, last, vc, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, r, g, b, light, ov, alpha);
        quad(m, last, vc, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1, r, g, b, light, ov, alpha);
        quad(m, last, vc, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1, r, g, b, light, ov, alpha);
        quad(m, last, vc, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0, r, g, b, light, ov, alpha);
        quad(m, last, vc, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0, r, g, b, light, ov, alpha);
    }

    private static void quad(
            Matrix4f m, PoseStack.Pose last, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            int r, int g, int b, int light, int ov, int alpha
    ) {
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, alpha).setUv(0.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, alpha).setUv(0.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, alpha).setUv(1.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, alpha).setUv(1.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
    }
}
