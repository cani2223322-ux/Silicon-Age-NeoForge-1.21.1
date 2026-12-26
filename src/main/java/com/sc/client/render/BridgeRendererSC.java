package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.bridge.BridgeCoreSC;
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
 * 3D superstructure and emerald-green Stargate portal vortex renderer for:
 * - #11 Ground Bridge (5x5 ring, 3x3 emerald vortex)
 * - #12 Space Bridge (7x7 ring, 4 angled emerald-crystal corner focusers + beams, 5x5 emerald vortex)
 * Variant 2 ("Quantum Crown") recolored into classic 1.7.10 emerald-green & dark-green palette.
 * Pure PoseStack + RenderType.entitySolid / entityTranslucent (shader-safe, EntityCulling-safe).
 */
public final class BridgeRendererSC implements BlockEntityRenderer<BridgeControllerBlockEntity> {

    private static final ResourceLocation TEX_CLAMP =
            SiliconAgeMod.id("textures/block/bridge_ctm/ring_clamp.png");
    private static final ResourceLocation TEX_CRYSTAL =
            SiliconAgeMod.id("textures/block/bridge_ctm/focuser_crystal.png");
    private static final ResourceLocation TEX_BEAM =
            SiliconAgeMod.id("textures/block/bridge_ctm/beam_emerald.png");
    private static final ResourceLocation TEX_VORTEX_GROUND =
            SiliconAgeMod.id("textures/block/bridge_ctm/vortex_ground.png");
    private static final ResourceLocation TEX_VORTEX_SPACE =
            SiliconAgeMod.id("textures/block/bridge_ctm/vortex_space.png");

    public BridgeRendererSC(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public AABB getRenderBoundingBox(BridgeControllerBlockEntity be) {
        BlockPos p = be.getBlockPos();
        if (!be.isClientValid()) {
            return new AABB(p);
        }
        int n = be.getSyncedRingSize();
        int r = n / 2 + 2;
        if (be.getSyncedAxis() == Direction.Axis.X) {
            return new AABB(p.getX() - r, p.getY() - 1, p.getZ() - 2, p.getX() + r + 1, p.getY() + n + 3, p.getZ() + 3);
        }
        return new AABB(p.getX() - 2, p.getY() - 1, p.getZ() - r, p.getX() + 3, p.getY() + n + 3, p.getZ() + r + 1);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public boolean shouldRenderOffScreen(BridgeControllerBlockEntity be) {
        return be.isClientValid();
    }

    @Override
    public void render(
            BridgeControllerBlockEntity be,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            int packedOverlay
    ) {
        if (!be.isClientValid()) {
            return;
        }
        var level = be.getLevel();
        if (level == null) {
            return;
        }

        int n = be.getSyncedRingSize();
        int r = n / 2;
        boolean space = be.getSyncedKind() == BridgeCoreSC.SPACE;
        boolean open = be.isVortexOpen();
        Direction.Axis axis = be.getSyncedAxis();
        float time = (level.getGameTime() % 24000L) + partialTick;
        float cyCenter = 1.0F + n * 0.5F;
        float pulse = 0.85F + 0.15F * (float) Math.sin(time * 0.16F);

        pose.pushPose();
        // Local frame: controller center-bottom is (0, 0, 0); +X = ring span (u), +Y = height (v), +Z = depth (d)
        pose.translate(0.5D, 0.0D, 0.5D);
        if (axis == Direction.Axis.Z) {
            pose.mulPose(Axis.YP.rotationDegrees(-90.0F));
        }

        // 1. Variant 2 protruding dark-green armor clamps around the ring perimeter
        //    (strict sequential MultiBufferSource passes: never hold 2 VertexConsumers simultaneously!)
        int[] sideOffsets = (n == BridgeCoreSC.SPACE_RING) ? new int[]{-2, 0, 2} : new int[]{-1, 1};
        int[] pillarOffsets = (n == BridgeCoreSC.SPACE_RING) ? new int[]{2, 4, 6} : new int[]{2, 4};
        float[] cornerV = {0.5F, n + 1.5F};

        VertexConsumer clampVc = buffers.getBuffer(RenderType.entitySolid(TEX_CLAMP));
        // Top & bottom clamps
        for (int u : sideOffsets) {
            drawBox(pose, clampVc, u - 0.36F, 0.94F, -0.64F, u + 0.36F, 2.04F, 0.64F,
                    235, 245, 240, 255, packedLight);
            drawBox(pose, clampVc, u - 0.36F, n - 0.04F, -0.64F, u + 0.36F, n + 1.08F, 0.64F,
                    235, 245, 240, 255, packedLight);
        }
        // Left & right pillar clamps
        for (int v : pillarOffsets) {
            float vc = v + 0.5F;
            drawBox(pose, clampVc, -r - 0.58F, vc - 0.36F, -0.64F, -r + 0.54F, vc + 0.36F, 0.64F,
                    235, 245, 240, 255, packedLight);
            drawBox(pose, clampVc, r - 0.54F, vc - 0.36F, -0.64F, r + 0.58F, vc + 0.36F, 0.64F,
                    235, 245, 240, 255, packedLight);
        }
        // 4 Heavy dark-green corner shoulder brackets
        for (int su : new int[]{-1, 1}) {
            float ux = su * r;
            drawBox(pose, clampVc, ux - 0.60F, 0.92F, -0.68F, ux + 0.60F, 2.08F, 0.68F,
                    240, 250, 244, 255, packedLight);
            drawBox(pose, clampVc, ux - 0.60F, n - 0.08F, -0.68F, ux + 0.60F, n + 1.10F, 0.68F,
                    240, 250, 244, 255, packedLight);
        }
        // Space Bridge focuser collars & tapering barrels (same TEX_CLAMP pass)
        if (space) {
            for (int su : new int[]{-1, 1}) {
                for (int vi = 0; vi < 2; vi++) {
                    int sv = vi == 0 ? -1 : 1;
                    float fx = su * (r + 1);
                    float fy = cornerV[vi];
                    pose.pushPose();
                    pose.translate(fx, fy, 0.0D);
                    float angleDeg = (su < 0 ? -1.0F : 1.0F) * (sv < 0 ? 45.0F : 135.0F);
                    pose.mulPose(Axis.ZP.rotationDegrees(angleDeg));
                    drawBox(pose, clampVc, -0.34F, 0.15F, -0.34F, 0.34F, 0.72F, 0.34F,
                            235, 245, 240, 255, packedLight);
                    drawBox(pose, clampVc, -0.22F, 0.72F, -0.22F, 0.22F, 1.08F, 0.22F,
                            215, 232, 224, 255, packedLight);
                    pose.popPose();
                }
            }
        }

        // 2. Emerald-green glowing clamp strips (dimmed standby dark-emerald, bright glowing emerald when open)
        VertexConsumer stripVc = buffers.getBuffer(RenderType.entitySolid(TEX_BEAM));
        int er = open ? Math.round(52 * pulse) : 18;
        int eg = open ? Math.round(245 * pulse) : 92;
        int eb = open ? Math.round(132 * pulse) : 52;
        int eLight = open ? LightTexture.FULL_BRIGHT : packedLight;

        for (int u : sideOffsets) {
            drawBox(pose, stripVc, u - 0.16F, 1.12F, -0.66F, u + 0.16F, 1.92F, 0.66F, er, eg, eb, 255, eLight);
            drawBox(pose, stripVc, u - 0.16F, n + 0.08F, -0.66F, u + 0.16F, n + 0.88F, 0.66F, er, eg, eb, 255, eLight);
        }
        for (int v : pillarOffsets) {
            float vc = v + 0.5F;
            drawBox(pose, stripVc, -r - 0.60F, vc - 0.16F, -0.66F, -r + 0.56F, vc + 0.16F, 0.66F, er, eg, eb, 255, eLight);
            drawBox(pose, stripVc, r - 0.56F, vc - 0.16F, -0.66F, r + 0.60F, vc + 0.16F, 0.66F, er, eg, eb, 255, eLight);
        }

        // 3. Space Bridge (7x7): rotating emerald crystals pass
        if (space) {
            VertexConsumer crystalVc = buffers.getBuffer(RenderType.entitySolid(TEX_CRYSTAL));
            for (int su : new int[]{-1, 1}) {
                for (int vi = 0; vi < 2; vi++) {
                    int sv = vi == 0 ? -1 : 1;
                    float fx = su * (r + 1);
                    float fy = cornerV[vi];
                    pose.pushPose();
                    pose.translate(fx, fy, 0.0D);
                    float angleDeg = (su < 0 ? -1.0F : 1.0F) * (sv < 0 ? 45.0F : 135.0F);
                    pose.mulPose(Axis.ZP.rotationDegrees(angleDeg));
                    pose.translate(0.0D, 1.24D, 0.0D);
                    pose.mulPose(Axis.YP.rotationDegrees((time * (open ? 4.5F : 1.2F)) % 360.0F));
                    pose.mulPose(Axis.XP.rotationDegrees(35.0F));
                    float cs = open ? (0.18F * (0.92F + 0.12F * pulse)) : 0.15F;
                    drawBox(pose, crystalVc, -cs, -cs, -cs, cs, cs, cs,
                            open ? 120 : 48, open ? 255 : 170, open ? 175 : 102, 255,
                            open ? LightTexture.FULL_BRIGHT : packedLight);
                    pose.popPose();
                }
            }
        }

        // 4. Space Bridge (7x7): pulsing emerald focus beams pass
        if (space && open) {
            VertexConsumer beamVc = buffers.getBuffer(RenderType.entityTranslucent(TEX_BEAM));
            for (int su : new int[]{-1, 1}) {
                for (int vi = 0; vi < 2; vi++) {
                    int sv = vi == 0 ? -1 : 1;
                    float fx = su * (r + 1);
                    float fy = cornerV[vi];
                    pose.pushPose();
                    pose.translate(fx, fy, 0.0D);
                    float angleDeg = (su < 0 ? -1.0F : 1.0F) * (sv < 0 ? 45.0F : 135.0F);
                    pose.mulPose(Axis.ZP.rotationDegrees(angleDeg));
                    float bw = 0.075F + 0.025F * (float) Math.sin(time * 0.28F + su + sv);
                    drawBox(pose, beamVc, -bw, 1.24F, -bw, bw, 2.35F, bw,
                            68, 255, 148, 178, LightTexture.FULL_BRIGHT);
                    drawBox(pose, beamVc, -bw * 0.45F, 1.24F, -bw * 0.45F, bw * 0.45F, 2.35F, bw * 0.45F,
                            195, 255, 218, 235, LightTexture.FULL_BRIGHT);
                    pose.popPose();
                }
            }
        }

        // 4. High-Detail Circular 1.7.10 Multi-Layer Emerald Portal Vortex (pure circle, zero square corners!)
        if (open) {
            BlockPos bp = be.getBlockPos();
            net.minecraft.world.phys.Vec3 worldCenter = new net.minecraft.world.phys.Vec3(
                    bp.getX() + 0.5D, bp.getY() + cyCenter, bp.getZ() + 0.5D
            );
            pose.pushPose();
            pose.translate(0.0D, cyCenter, 0.0D);
            BridgeVortexDrawSC.draw(
                    pose, buffers,
                    worldCenter,
                    axis,
                    n - 2,
                    space,
                    false,
                    BridgeVortexDrawSC.seedOf(bp.getX(), bp.getY(), bp.getZ())
            );
            pose.popPose();
        }

        pose.popPose();
    }

    /**
     * Draws a front + back vertical quad across [-half..+half] at z = ±zOffset with smoothly rotating UVs
     * around (0.5, 0.5), keeping the portal 100% flush with the square aperture without overhanging corners.
     */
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

        // Corner offsets in UV space before rotation: (-hr,-hr), (-hr,+hr), (+hr,+hr), (+hr,-hr)
        float u0 = 0.5F + (-hr * cos - (-hr) * sin);
        float v0 = 0.5F + (-hr * sin + (-hr) * cos);
        float u1 = 0.5F + (-hr * cos - (hr) * sin);
        float v1 = 0.5F + (-hr * sin + (hr) * cos);
        float u2 = 0.5F + (hr * cos - (hr) * sin);
        float v2 = 0.5F + (hr * sin + (hr) * cos);
        float u3 = 0.5F + (hr * cos - (-hr) * sin);
        float v3 = 0.5F + (hr * sin + (-hr) * cos);

        // Front face (+Z)
        vc.addVertex(m, -half, half, zOffset).setColor(r, g, b, alpha).setUv(u0, v0).setOverlay(ov).setLight(light).setNormal(last, 0, 0, 1);
        vc.addVertex(m, -half, -half, zOffset).setColor(r, g, b, alpha).setUv(u1, v1).setOverlay(ov).setLight(light).setNormal(last, 0, 0, 1);
        vc.addVertex(m, half, -half, zOffset).setColor(r, g, b, alpha).setUv(u2, v2).setOverlay(ov).setLight(light).setNormal(last, 0, 0, 1);
        vc.addVertex(m, half, half, zOffset).setColor(r, g, b, alpha).setUv(u3, v3).setOverlay(ov).setLight(light).setNormal(last, 0, 0, 1);

        // Back face (-Z)
        vc.addVertex(m, half, half, -zOffset).setColor(r, g, b, alpha).setUv(u0, v0).setOverlay(ov).setLight(light).setNormal(last, 0, 0, -1);
        vc.addVertex(m, half, -half, -zOffset).setColor(r, g, b, alpha).setUv(u1, v1).setOverlay(ov).setLight(light).setNormal(last, 0, 0, -1);
        vc.addVertex(m, -half, -half, -zOffset).setColor(r, g, b, alpha).setUv(u2, v2).setOverlay(ov).setLight(light).setNormal(last, 0, 0, -1);
        vc.addVertex(m, -half, half, -zOffset).setColor(r, g, b, alpha).setUv(u3, v3).setOverlay(ov).setLight(light).setNormal(last, 0, 0, -1);
    }

    private static void drawBox(
            PoseStack pose, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            int r, int g, int b, int alpha, int light
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;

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
