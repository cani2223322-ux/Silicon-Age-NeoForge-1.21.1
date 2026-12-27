package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.SiliconAgeMod;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Pure PoseStack + RenderType world highlight overlay for factory hatches and missing/wrong build blocks.
 * Shader-compatible, zero legacy fixed-function rendering.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class FactoryHighlightRendererSC {

    private static List<BlockPos> highlighted = List.of();
    private static int highlightColor = 0xFF44C8E8;
    private static long expireAtMs;

    private FactoryHighlightRendererSC() {}

    public static void highlight(List<BlockPos> positions, int argb, long durationMs) {
        if (positions == null || positions.isEmpty()) {
            clear();
            return;
        }
        highlighted = positions.stream().map(BlockPos::immutable).toList();
        highlightColor = argb;
        expireAtMs = Util.getMillis() + Math.max(1000L, durationMs);
    }

    public static void clear() {
        highlighted = List.of();
        expireAtMs = 0L;
    }

    @SubscribeEvent
    public static void onClientLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof net.minecraft.world.level.Level lvl && lvl.isClientSide) {
            clear();
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        if (highlighted.isEmpty()) {
            return;
        }
        long now = Util.getMillis();
        if (now >= expireAtMs) {
            clear();
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        float pulse = 0.70F + 0.30F * (float) Math.sin((now % 1000L) / 1000.0 * Math.PI * 2.0);
        float r = ((highlightColor >> 16) & 0xFF) / 255.0F;
        float g = ((highlightColor >> 8) & 0xFF) / 255.0F;
        float b = (highlightColor & 0xFF) / 255.0F;
        float a = Math.clamp(pulse, 0.45F, 1.0F);

        pose.pushPose();
        try {
            pose.translate(-cam.x, -cam.y, -cam.z);
            VertexConsumer lines = buffers.getBuffer(RenderType.lines());
            for (BlockPos p : highlighted) {
                LevelRenderer.renderLineBox(
                        pose, lines,
                        p.getX() - 0.015D, p.getY() - 0.015D, p.getZ() - 0.015D,
                        p.getX() + 1.015D, p.getY() + 1.015D, p.getZ() + 1.015D,
                        r, g, b, a
                );
                LevelRenderer.renderLineBox(
                        pose, lines,
                        p.getX() + 0.04D, p.getY() + 0.04D, p.getZ() + 0.04D,
                        p.getX() + 0.96D, p.getY() + 0.96D, p.getZ() + 0.96D,
                        r, g, b, a * 0.75F
                );
            }
            buffers.endBatch(RenderType.lines());
        } finally {
            pose.popPose();
        }
    }
}
