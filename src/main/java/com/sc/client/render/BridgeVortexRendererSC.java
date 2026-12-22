package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeVortexBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 3D high-detail circular emerald-green return portal renderer for End B (the far ringless vortex
 * spawned at the destination so players see a pure 1.7.10-style swirling circle with zero square corners!).
 */
public final class BridgeVortexRendererSC implements BlockEntityRenderer<BridgeVortexBlockEntity> {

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
        if (!be.isMaster() || be.getEnd() != 1 || be.getLevel() == null) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        Vec3 worldCenter = new Vec3(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        BridgeVortexDrawSC.drawAligned(
                pose, buffers,
                0.5D, 0.5D, 0.5D,
                worldCenter,
                be.getAxis(),
                Math.max(3, be.getSize()),
                be.isSpace(),
                true,
                BridgeVortexDrawSC.seedOf(pos.getX(), pos.getY(), pos.getZ())
        );
    }
}
