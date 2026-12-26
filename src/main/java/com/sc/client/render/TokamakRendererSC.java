package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.energy.GeneratorType;
import net.minecraft.client.renderer.LevelRenderer;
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
 * 3D superstructure renderer for #7 Tokamak (QV, 3x1x3) — Variant 4 "Open Magnetic Crown":
 * - Vertical riveted titanium central solenoid with copper induction rings
 * - 8 angled copper-steel magnetic yoke arches rising from the 8 Tokamak Coils
 * - Floating violet-white plasma torus ring when lit/active (or cyan-amber ring while charging ignition)
 * Pure PoseStack + RenderType.entitySolid / entityTranslucent, shader-safe.
 */
public final class TokamakRendererSC implements BlockEntityRenderer<BlockEntityGeneratorSC> {

    private static final ResourceLocation TEX_YOKE =
            SiliconAgeMod.id("textures/block/tokamak_yoke_copper.png");
    private static final ResourceLocation TEX_SOLENOID =
            SiliconAgeMod.id("textures/block/tokamak_solenoid.png");
    private static final ResourceLocation TEX_METAL =
            SiliconAgeMod.id("textures/block/tokamak_ctm/core_top_off.png");
    private static final ResourceLocation TEX_PLASMA_ON =
            SiliconAgeMod.id("textures/block/tokamak_plasma_on.png");
    private static final ResourceLocation TEX_PLASMA_CHARGE =
            SiliconAgeMod.id("textures/block/tokamak_plasma_charge.png");

    public TokamakRendererSC(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public AABB getRenderBoundingBox(BlockEntityGeneratorSC be) {
        BlockPos p = be.getBlockPos();
        if (be.getGeneratorType() == GeneratorType.TOKAMAK) {
            return new AABB(p.getX() - 2, p.getY(), p.getZ() - 2,
                    p.getX() + 3, p.getY() + 3.5, p.getZ() + 3);
        }
        if (be.getGeneratorType() == GeneratorType.TOKAMAK_XV) {
            return new AABB(p.getX() - 4, p.getY() - 1, p.getZ() - 4,
                    p.getX() + 5, p.getY() + 4.5, p.getZ() + 5);
        }
        if (be.getGeneratorType() == GeneratorType.SINGULAR_REACTOR) {
            return new AABB(p.getX() - 4, p.getY() - 2, p.getZ() - 4,
                    p.getX() + 5, p.getY() + 5.5, p.getZ() + 5);
        }
        return new AABB(p);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public boolean shouldRenderOffScreen(BlockEntityGeneratorSC be) {
        GeneratorType t = be.getGeneratorType();
        return be.isStructureValid()
                && (t == GeneratorType.TOKAMAK || t == GeneratorType.TOKAMAK_XV || t == GeneratorType.SINGULAR_REACTOR);
    }

    @Override
    public void render(
            BlockEntityGeneratorSC be,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            int packedOverlay
    ) {
        if (be.getGeneratorType() == GeneratorType.TOKAMAK_XV) {
            TokamakXvRendererSC.render(be, partialTick, pose, buffers);
            return;
        }
        if (be.getGeneratorType() == GeneratorType.SINGULAR_REACTOR) {
            SingularReactorRendererSC.render(be, partialTick, pose, buffers);
            return;
        }
        if (be.getGeneratorType() != GeneratorType.TOKAMAK || !be.isStructureValid()) {
            return;
        }
        var level = be.getLevel();
        if (level == null) {
            return;
        }

        int topLight = LevelRenderer.getLightColor(level, be.getBlockPos().above());
        boolean powerOn = be.isPowerOn();
        boolean ignited = be.isIgnited();
        boolean active = powerOn && ignited && be.getLastOutputEu() > 0L;
        boolean charging = powerOn && !ignited && be.getIgnitionEu() > 0L;
        float time = (level.getGameTime() % 24000L) + partialTick;

        pose.pushPose();
        // Origin at center of the 3x1x3 deck top surface (0.5, 1.0, 0.5)
        pose.translate(0.5D, 1.0D, 0.5D);

        // Strict sequential MultiBufferSource passes (Sodium/EMI safe)
        // 1. TEX_METAL: solenoid plinth & cap, 8 yoke base feet/shoes/struts, unlit core cap
        VertexConsumer metal = buffers.getBuffer(RenderType.entitySolid(TEX_METAL));
        drawBox(pose, metal, -0.34F, 0.00F, -0.34F, 0.34F, 0.14F, 0.34F, topLight, 255);
        drawBox(pose, metal, -0.31F, 1.18F, -0.31F, 0.31F, 1.30F, 0.31F, topLight, 255);
        if (!active && !charging) {
            drawBox(pose, metal, -0.15F, 1.30F, -0.15F, 0.15F, 1.36F, 0.15F, topLight, 255);
        }
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 45.0F));
            boolean diag = (i % 2) == 1;
            float rBase = diag ? 1.34F : 1.24F;
            drawBox(pose, metal, rBase - 0.18F, 0.00F, -0.14F, rBase + 0.12F, 0.14F, 0.14F, topLight, 255);
            drawBox(pose, metal, rBase - 0.42F, 0.00F, -0.07F, rBase - 0.18F, 0.12F, 0.07F, topLight, 255);
            pose.pushPose();
            pose.translate(rBase - 0.02F, 0.60F, 0.0F);
            pose.mulPose(Axis.ZP.rotationDegrees(34.0F));
            drawBox(pose, metal, -0.10F, 0.44F, -0.10F, 0.10F, 0.56F, 0.10F, topLight, 255);
            pose.popPose();
            pose.popPose();
        }

        // 2. TEX_SOLENOID: central shaft
        VertexConsumer sol = buffers.getBuffer(RenderType.entitySolid(TEX_SOLENOID));
        drawBox(pose, sol, -0.25F, 0.14F, -0.25F, 0.25F, 1.18F, 0.25F, topLight, 255);

        // 3. TEX_YOKE: 3 copper collars + 8 outer pillars + 8 angled arms
        VertexConsumer yoke = buffers.getBuffer(RenderType.entitySolid(TEX_YOKE));
        drawBox(pose, yoke, -0.29F, 0.28F, -0.29F, 0.29F, 0.36F, 0.29F, topLight, 255);
        drawBox(pose, yoke, -0.29F, 0.62F, -0.29F, 0.29F, 0.70F, 0.29F, topLight, 255);
        drawBox(pose, yoke, -0.29F, 0.96F, -0.29F, 0.29F, 1.04F, 0.29F, topLight, 255);
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 45.0F));
            boolean diag = (i % 2) == 1;
            float rBase = diag ? 1.34F : 1.24F;
            drawBox(pose, yoke, rBase - 0.10F, 0.14F, -0.09F, rBase + 0.08F, 0.62F, 0.09F, topLight, 255);
            pose.pushPose();
            pose.translate(rBase - 0.02F, 0.60F, 0.0F);
            pose.mulPose(Axis.ZP.rotationDegrees(34.0F));
            drawBox(pose, yoke, -0.08F, 0.00F, -0.08F, 0.08F, 0.50F, 0.08F, topLight, 255);
            pose.popPose();
            pose.popPose();
        }

        // 4. Dense Monotone Dark-Violet Rotating Plasma Torus Ring (only when active or charging; completely dark when OFF)
        if (active || charging) {
            ResourceLocation plasmaTex = active ? TEX_PLASMA_ON : TEX_PLASMA_CHARGE;
            float pulse = 1.0F + 0.035F * (float) Math.sin(time * (active ? 0.45F : 0.22F));
            float rotDeg = (time * (active ? 7.8F : 2.6F)) % 360.0F;
            float ringR = 0.88F;
            float ringY = 0.54F;

            // Core glowing crystal cap on top of solenoid
            VertexConsumer coreGlow = buffers.getBuffer(RenderType.entitySolid(plasmaTex));
            drawBox(pose, coreGlow, -0.16F, 1.30F, -0.16F, 0.16F, 1.38F, 0.16F, LightTexture.FULL_BRIGHT, 255);

            // Dense continuous inner solid plasma stream (24 overlapping segments)
            int segments = 24;
            float stepDeg = 360.0F / segments;
            float segLen = (float) (2.0 * Math.PI * ringR / segments) * 0.68F;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(rotDeg));
            float innerHalf = (active ? 0.115F : 0.065F) * pulse;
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

            // Rich thick dark-violet outer containment sheath (counter-rotating, high opacity, 24 overlapping segments)
            VertexConsumer aura = buffers.getBuffer(RenderType.entityTranslucent(plasmaTex));
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-rotDeg * 0.60F));
            float outerHalf = (active ? 0.175F : 0.115F) * pulse;
            int alpha = active ? 222 : 145;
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
