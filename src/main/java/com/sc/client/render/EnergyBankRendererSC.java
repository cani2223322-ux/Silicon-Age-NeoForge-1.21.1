package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * 3D suspended energy core renderer for #10 Multiblock Energy Bank (3x3x3, 5x5x5, 7x7x7)
 * — Variant C: Pulsing, iridescent crimson-red to deep-violet energy sphere inside the clear glass cube.
 * Dynamically expands and shrinks smoothly with the stored energy fraction (0%..100%).
 * Pure PoseStack + RenderType.entitySolid / entityTranslucent, shader-safe.
 */
public final class EnergyBankRendererSC implements BlockEntityRenderer<BlockEntityEnergyBankControllerSC> {

    private static final ResourceLocation TEX_INNER =
            SiliconAgeMod.id("textures/block/energy_bank_ctm/core_inner.png");
    private static final ResourceLocation TEX_OUTER =
            SiliconAgeMod.id("textures/block/energy_bank_ctm/core_outer.png");

    public EnergyBankRendererSC(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public AABB getRenderBoundingBox(BlockEntityEnergyBankControllerSC be) {
        if (!be.isFormed()) {
            return new AABB(be.getBlockPos());
        }
        BlockPos o = be.getOrigin();
        int n = be.getSize();
        return new AABB(o.getX(), o.getY(), o.getZ(), o.getX() + n, o.getY() + n, o.getZ() + n);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public boolean shouldRenderOffScreen(BlockEntityEnergyBankControllerSC be) {
        return be.isFormed();
    }

    @Override
    public void render(
            BlockEntityEnergyBankControllerSC be,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            int packedOverlay
    ) {
        if (!be.isFormed()) {
            return;
        }
        var level = be.getLevel();
        if (level == null) {
            return;
        }

        BlockPos pos = be.getBlockPos();
        BlockPos origin = be.getOrigin();
        int size = be.getSize();
        long cap = be.getCapacity();
        long eu = be.getEnergy();
        float frac = cap > 0L ? Math.clamp((float) ((double) eu / cap), 0.0F, 1.0F) : 0.0F;
        float time = (level.getGameTime() % 24000L) + partialTick;

        // Center of the hollow glass cube relative to the controller block
        double cx = (origin.getX() - pos.getX()) + size * 0.5D;
        double cy = (origin.getY() - pos.getY()) + size * 0.5D;
        double cz = (origin.getZ() - pos.getZ()) + size * 0.5D;

        // Inner glass cavity half-width: 0.5 (3x3x3), 1.5 (5x5x5), 2.5 (7x7x7)
        float innerHalf = (size - 2) * 0.5F;
        float minR = innerHalf * 0.20F;
        float maxR = innerHalf * 0.84F;
        float baseR = eu <= 0L
                ? innerHalf * 0.12F
                : (minR + (maxR - minR) * (float) Math.pow(frac, 0.55D));

        // Live organic pulse & shimmering crimson-red <-> deep-violet hue wave
        float pulse = 1.0F + (eu <= 0L ? 0.025F : (0.045F + 0.030F * frac)) * (float) Math.sin(time * 0.14F);
        float shift1 = 0.5F + 0.5F * (float) Math.sin(time * 0.085F);
        float shift2 = 0.5F + 0.5F * (float) Math.cos(time * 0.065F + 1.1F);

        // Inner core color: shifts between vivid crimson (255, 36, 86) and rich magenta-violet (172, 42, 245)
        int inR = lerp(255, 178, shift1);
        int inG = lerp(34, 48, shift1);
        int inB = lerp(88, 248, shift1);
        if (eu <= 0L) {
            inR = 110;
            inG = 28;
            inB = 135;
        }

        // Mid/outer aura color: counter-shifting deep violet (138, 30, 240) <-> hot crimson (255, 44, 112)
        int outR = lerp(142, 255, shift2);
        int outG = lerp(30, 48, shift2);
        int outB = lerp(242, 118, shift2);

        pose.pushPose();
        pose.translate(cx, cy, cz);

        // 1. Solid faceted inner energy sphere (3 overlapping rotated cubes -> crisp Minecraft voxel orb!)
        VertexConsumer innerVc = buffers.getBuffer(RenderType.entitySolid(TEX_INNER));
        float r1 = baseR * 0.78F * pulse;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((time * (1.8F + 2.2F * frac)) % 360.0F));
        pose.mulPose(Axis.XP.rotationDegrees((time * 0.9F) % 360.0F));
        drawTintedBox(pose, innerVc, -r1, -r1, -r1, r1, r1, r1, inR, inG, inB, 255);
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(35.0F));
        drawTintedBox(pose, innerVc, -r1 * 0.97F, -r1 * 0.97F, -r1 * 0.97F, r1 * 0.97F, r1 * 0.97F, r1 * 0.97F,
                inR, inG, inB, 255);
        pose.mulPose(Axis.XP.rotationDegrees(45.0F));
        drawTintedBox(pose, innerVc, -r1 * 0.94F, -r1 * 0.94F, -r1 * 0.94F, r1 * 0.94F, r1 * 0.94F, r1 * 0.94F,
                lerp(inR, outR, 0.35F), lerp(inG, outG, 0.35F), lerp(inB, outB, 0.35F), 255);
        pose.popPose();

        // 2. Counter-rotating translucent crimson-violet plasma shell
        VertexConsumer outerVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_OUTER));
        float r2 = Math.min(innerHalf * 0.93F, baseR * 0.98F * (1.0F + 0.03F * (float) Math.cos(time * 0.17F)));
        int midAlpha = eu <= 0L ? 90 : (int) (145 + 65 * frac);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees((-time * (1.4F + 1.6F * frac)) % 360.0F));
        pose.mulPose(Axis.ZP.rotationDegrees((time * 0.75F) % 360.0F));
        drawTintedBox(pose, outerVc, -r2, -r2, -r2, r2, r2, r2, outR, outG, outB, midAlpha);
        pose.mulPose(Axis.XP.rotationDegrees(45.0F));
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));
        drawTintedBox(pose, outerVc, -r2 * 0.96F, -r2 * 0.96F, -r2 * 0.96F, r2 * 0.96F, r2 * 0.96F, r2 * 0.96F,
                outR, outG, outB, midAlpha);
        pose.popPose();

        // 3. Soft shimmering outer energy halo (visible when charge > 0)
        if (eu > 0L) {
            float r3 = Math.min(innerHalf * 0.97F, baseR * 1.15F * pulse);
            int haloAlpha = (int) (56 + 52 * frac);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees((time * 0.8F) % 360.0F));
            pose.mulPose(Axis.XP.rotationDegrees(28.0F));
            drawTintedBox(pose, outerVc, -r3, -r3, -r3, r3, r3, r3,
                    lerp(255, 160, shift1), lerp(36, 40, shift1), lerp(110, 245, shift1), haloAlpha);
            pose.popPose();
        }

        pose.popPose();
    }

    private static int lerp(int a, int b, float t) {
        return Math.clamp(Math.round(a + (b - a) * t), 0, 255);
    }

    private static void drawTintedBox(
            PoseStack pose, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            int r, int g, int b, int alpha
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;
        int light = LightTexture.FULL_BRIGHT;

        quad(m, last, vc, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, r, g, b, 1.0F, light, ov, alpha);
        quad(m, last, vc, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, r, g, b, 0.72F, light, ov, alpha);
        quad(m, last, vc, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1, r, g, b, 0.90F, light, ov, alpha);
        quad(m, last, vc, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1, r, g, b, 0.90F, light, ov, alpha);
        quad(m, last, vc, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0, r, g, b, 0.82F, light, ov, alpha);
        quad(m, last, vc, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0, r, g, b, 0.82F, light, ov, alpha);
    }

    private static void quad(
            Matrix4f m, PoseStack.Pose last, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            int r, int g, int b, float shade, int light, int ov, int alpha
    ) {
        int cr = Math.clamp(Math.round(r * shade), 0, 255);
        int cg = Math.clamp(Math.round(g * shade), 0, 255);
        int cb = Math.clamp(Math.round(b * shade), 0, 255);
        vc.addVertex(m, x0, y0, z0).setColor(cr, cg, cb, alpha).setUv(0.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(cr, cg, cb, alpha).setUv(0.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(cr, cg, cb, alpha).setUv(1.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(cr, cg, cb, alpha).setUv(1.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
    }
}
