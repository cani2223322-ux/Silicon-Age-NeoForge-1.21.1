package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.blockentity.BlockEntityTankSC;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class TankRendererSC implements BlockEntityRenderer<BlockEntityTankSC> {

    private static final float MIN_XZ = 2.05F / 16.0F;
    private static final float MAX_XZ = 13.95F / 16.0F;
    private static final float MIN_Y = 1.05F / 16.0F;
    private static final float HEIGHT = 13.9F / 16.0F;
    private static final float MAX_Y = MIN_Y + HEIGHT;

    public TankRendererSC(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(
            BlockEntityTankSC be,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        FluidTank tank = be.getTank();
        FluidStack stack = tank.getFluid();

        if (stack.isEmpty() || tank.getCapacity() <= 0) {
            return;
        }

        float fillFraction = Mth.clamp(
                (float) stack.getAmount() / tank.getCapacity(),
                0.0F,
                1.0F
        );

        if (fillFraction <= 0.0F) {
            return;
        }

        Fluid fluid = stack.getFluid();
        IClientFluidTypeExtensions extensions =
                IClientFluidTypeExtensions.of(fluid);

        ResourceLocation stillTexture = extensions.getStillTexture(stack);

        if (stillTexture == null) {
            return;
        }

        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(stillTexture);

        int color = extensions.getTintColor(stack);

        if ((color >>> 24) == 0) {
            return;
        }

        boolean gas = fluid.getFluidType().isLighterThanAir();

        float fluidHeight = HEIGHT * fillFraction;
        float y0 = gas ? MAX_Y - fluidHeight : MIN_Y;
        float y1 = gas ? MAX_Y : MIN_Y + fluidHeight;

        if (y1 <= y0) {
            return;
        }

        int luminosity = Mth.clamp(
                fluid.getFluidType().getLightLevel(stack),
                0,
                15
        );

        int light = LightTexture.pack(
                Math.max(LightTexture.block(packedLight), luminosity),
                LightTexture.sky(packedLight)
        );

        float x0 = MIN_XZ;
        float x1 = MAX_XZ;
        float z0 = MIN_XZ;
        float z1 = MAX_XZ;

        float u0 = sprite.getU(MIN_XZ);
        float u1 = sprite.getU(MAX_XZ);

        float v0 = sprite.getV(MIN_XZ);
        float v1 = sprite.getV(MAX_XZ);

        float vTop = sprite.getV(1.0F - y1);
        float vBottom = sprite.getV(1.0F - y0);

        PoseStack.Pose pose = poseStack.last();

        VertexConsumer buffer = bufferSource.getBuffer(
                Sheets.translucentCullBlockSheet()
        );

        // UP (+Y)
        vertex(buffer, pose, x0, y1, z0, u0, v0,
                color, packedOverlay, light, 0, 1, 0);
        vertex(buffer, pose, x0, y1, z1, u0, v1,
                color, packedOverlay, light, 0, 1, 0);
        vertex(buffer, pose, x1, y1, z1, u1, v1,
                color, packedOverlay, light, 0, 1, 0);
        vertex(buffer, pose, x1, y1, z0, u1, v0,
                color, packedOverlay, light, 0, 1, 0);

        // DOWN (-Y)
        vertex(buffer, pose, x0, y0, z0, u0, v1,
                color, packedOverlay, light, 0, -1, 0);
        vertex(buffer, pose, x1, y0, z0, u1, v1,
                color, packedOverlay, light, 0, -1, 0);
        vertex(buffer, pose, x1, y0, z1, u1, v0,
                color, packedOverlay, light, 0, -1, 0);
        vertex(buffer, pose, x0, y0, z1, u0, v0,
                color, packedOverlay, light, 0, -1, 0);

        // NORTH (-Z)
        vertex(buffer, pose, x1, y0, z0, u0, vBottom,
                color, packedOverlay, light, 0, 0, -1);
        vertex(buffer, pose, x0, y0, z0, u1, vBottom,
                color, packedOverlay, light, 0, 0, -1);
        vertex(buffer, pose, x0, y1, z0, u1, vTop,
                color, packedOverlay, light, 0, 0, -1);
        vertex(buffer, pose, x1, y1, z0, u0, vTop,
                color, packedOverlay, light, 0, 0, -1);

        // SOUTH (+Z)
        vertex(buffer, pose, x0, y0, z1, u0, vBottom,
                color, packedOverlay, light, 0, 0, 1);
        vertex(buffer, pose, x1, y0, z1, u1, vBottom,
                color, packedOverlay, light, 0, 0, 1);
        vertex(buffer, pose, x1, y1, z1, u1, vTop,
                color, packedOverlay, light, 0, 0, 1);
        vertex(buffer, pose, x0, y1, z1, u0, vTop,
                color, packedOverlay, light, 0, 0, 1);

        // WEST (-X)
        vertex(buffer, pose, x0, y0, z0, u0, vBottom,
                color, packedOverlay, light, -1, 0, 0);
        vertex(buffer, pose, x0, y0, z1, u1, vBottom,
                color, packedOverlay, light, -1, 0, 0);
        vertex(buffer, pose, x0, y1, z1, u1, vTop,
                color, packedOverlay, light, -1, 0, 0);
        vertex(buffer, pose, x0, y1, z0, u0, vTop,
                color, packedOverlay, light, -1, 0, 0);

        // EAST (+X)
        vertex(buffer, pose, x1, y0, z1, u0, vBottom,
                color, packedOverlay, light, 1, 0, 0);
        vertex(buffer, pose, x1, y0, z0, u1, vBottom,
                color, packedOverlay, light, 1, 0, 0);
        vertex(buffer, pose, x1, y1, z0, u1, vTop,
                color, packedOverlay, light, 1, 0, 0);
        vertex(buffer, pose, x1, y1, z1, u0, vTop,
                color, packedOverlay, light, 1, 0, 0);
    }

    private static void vertex(
            VertexConsumer buffer,
            PoseStack.Pose pose,
            float x,
            float y,
            float z,
            float u,
            float v,
            int color,
            int overlay,
            int light,
            float nx,
            float ny,
            float nz
    ) {
        buffer.addVertex(pose.pose(), x, y, z)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
