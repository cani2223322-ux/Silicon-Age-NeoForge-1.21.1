package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.SiliconAgeMod;
import com.sc.block.BlockFactoryPartSC;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.machine.PlantKind;
import net.minecraft.client.renderer.LevelRenderer;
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
 * 3D roof superstructure renderer for the formed MV Ore Processing Plant (Variant 3):
 * renders the industrial exhaust hood, central roof duct bridge, rear intake cap,
 * and tall riveted smokestack chimney directly on top of the 5x3x5 roof.
 * Pure PoseStack + RenderType.entitySolid, shader-compatible.
 */
public final class FactoryStructureRendererSC implements BlockEntityRenderer<BlockEntityFactoryControllerSC> {

    private static final ResourceLocation TEX_METAL =
            SiliconAgeMod.id("textures/block/factory_roof_metal.png");
    private static final ResourceLocation TEX_VENT =
            SiliconAgeMod.id("textures/block/factory_vent.png");
    private static final ResourceLocation TEX_DARK =
            SiliconAgeMod.id("textures/block/factory_ctm/factory/roof_0.png");

    public FactoryStructureRendererSC(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public AABB getRenderBoundingBox(BlockEntityFactoryControllerSC be) {
        BlockPos p = be.getBlockPos();
        if (be.isFormed()) {
            BlockPos o = be.getBoxOrigin();
            int side = be.getPlantKind().footprintSide();
            int h = Math.max(3, be.getFormedHeight());
            return new AABB(o.getX() - 1, o.getY(), o.getZ() - 1,
                    o.getX() + side + 1, o.getY() + h + 3, o.getZ() + side + 1);
        }
        return new AABB(p).inflate(5.0);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public void render(
            BlockEntityFactoryControllerSC be,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            int packedOverlay
    ) {
        if (be.getPlantKind() != PlantKind.ORES || !be.isFormed()) {
            return;
        }
        var level = be.getLevel();
        if (level == null) {
            return;
        }

        BlockPos ctrl = be.getBlockPos();
        BlockPos origin = be.getBoxOrigin();
        int side = be.getPlantKind().footprintSide();
        int h = Math.max(3, be.getFormedHeight());

        // Roof center in local coordinates relative to the controller block
        double cx = (origin.getX() + side * 0.5) - ctrl.getX();
        double cy = (origin.getY() + h) - ctrl.getY();
        double cz = (origin.getZ() + side * 0.5) - ctrl.getZ();

        Direction facing = be.getBlockState().hasProperty(BlockFactoryPartSC.FACING)
                ? be.getBlockState().getValue(BlockFactoryPartSC.FACING)
                : Direction.NORTH;
        float rotY = switch (facing) {
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            case EAST -> -90.0F;
            default -> 0.0F;
        };

        BlockPos roofSample = origin.offset(side / 2, h, side / 2);
        int roofLight = LevelRenderer.getLightColor(level, roofSample);

        pose.pushPose();
        try {
            pose.translate(cx, cy, cz);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(rotY));

            VertexConsumer metal = buffers.getBuffer(RenderType.entitySolid(TEX_METAL));
            // 1. Left Industrial Exhaust Hood (matching Variant 3 top-left)
            //    Bolted base stack + flared stepped hood cap
            drawBox(pose, metal, -1.55F, 0.00F, -0.70F, -0.75F, 0.36F, 0.10F, roofLight);
            drawBox(pose, metal, -1.78F, 0.36F, -0.92F, -0.52F, 0.54F, 0.32F, roofLight);
            drawBox(pose, metal, -1.62F, 0.54F, -0.76F, -0.68F, 0.72F, 0.16F, roofLight);
            drawBox(pose, metal, -1.42F, 0.72F, -0.56F, -0.88F, 0.84F, -0.04F, roofLight);

            // 2. Central Overhead Duct Bridge (matching Variant 3 center roof structure)
            //    Twin support feet + horizontal steel duct beam
            drawBox(pose, metal, -0.65F, 0.00F, -0.55F, -0.30F, 0.42F, 0.15F, roofLight);
            drawBox(pose, metal,  0.30F, 0.00F, -0.55F,  0.65F, 0.42F, 0.15F, roofLight);
            drawBox(pose, metal, -0.72F, 0.24F, -0.48F,  0.72F, 0.54F, 0.08F, roofLight);

            // 3. Tall Riveted Smokestack Chimney (matching Variant 3 top-right!)
            //    Reinforced base flange + tall chimney stack + upper collar rim
            drawBox(pose, metal,  0.86F, 0.00F, -0.68F,  1.54F, 0.20F, 0.00F, roofLight);
            drawBox(pose, metal,  0.96F, 0.20F, -0.58F,  1.44F, 1.24F, -0.10F, roofLight);
            drawBox(pose, metal,  0.90F, 1.24F, -0.64F,  1.50F, 1.40F, -0.04F, roofLight);

            // 4. Rear Low Vent Cap / Exhaust Dome
            drawBox(pose, metal, -0.55F, 0.00F,  0.55F,  0.55F, 0.26F, 1.45F, roofLight);
            drawBox(pose, metal, -0.42F, 0.26F,  0.68F,  0.42F, 0.40F, 1.32F, roofLight);

            // Louver accents on the duct bridge & rear vent
            VertexConsumer vent = buffers.getBuffer(RenderType.entitySolid(TEX_VENT));
            drawBox(pose, vent, -0.46F, 0.04F,  0.53F,  0.46F, 0.22F, 1.47F, roofLight);

            // Dark flue bore inside top of smokestack
            VertexConsumer dark = buffers.getBuffer(RenderType.entitySolid(TEX_DARK));
            drawBox(pose, dark,  1.04F, 1.38F, -0.50F,  1.36F, 1.42F, -0.18F, roofLight);
        } finally {
            pose.popPose();
        }
    }

    private static void drawBox(
            PoseStack pose, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            int light
    ) {
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        int ov = OverlayTexture.NO_OVERLAY;

        // Top (+Y)
        quad(m, last, vc, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, 1.0F, light, ov);
        // Bottom (-Y)
        quad(m, last, vc, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, 0.55F, light, ov);
        // North (-Z)
        quad(m, last, vc, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1, 0.82F, light, ov);
        // South (+Z)
        quad(m, last, vc, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1, 0.82F, light, ov);
        // West (-X)
        quad(m, last, vc, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0, 0.68F, light, ov);
        // East (+X)
        quad(m, last, vc, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0, 0.68F, light, ov);
    }

    private static void quad(
            Matrix4f m, PoseStack.Pose last, VertexConsumer vc,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float nx, float ny, float nz,
            float shade, int light, int ov
    ) {
        int c = Math.clamp(Math.round(255 * shade), 0, 255);
        vc.addVertex(m, x0, y0, z0).setColor(c, c, c, 255).setUv(0.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(c, c, c, 255).setUv(0.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(c, c, c, 255).setUv(1.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(c, c, c, 255).setUv(1.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(last, nx, ny, nz);
    }
}
