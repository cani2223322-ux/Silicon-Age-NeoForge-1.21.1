package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.block.BlockQuarrySC.QuarryBlockEntity;
import com.sc.client.gui.QuarryViewSC;
import com.sc.item.ItemWrenchSC;
import com.sc.item.QuarryItemsSC.ItemAreaCardSC;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * 1.7.10-parity shader-safe 3D renderer for Silicon Quarry (LV-EV) work area and
 * Exo Drilling Rig (XV) vertical plasma beam (pure PoseStack + RenderType).
 * - Dashed laser edges (square or circle) from top of quarry down to bottomY.
 * - Rotating diamond octahedron beacons floating above the 4 top corners.
 * - Floating size label (WxDxH) over the first corner when player is within 32 blocks.
 * - Translucent scanning grid plane with sweeping scan line at the active layerY.
 * - For Exo Rig XV: rotating core/glow beam down to bedrock with falling rings & bottom flare.
 */
public final class QuarryRendererSC implements BlockEntityRenderer<QuarryBlockEntity> {

    private final Font font;

    public QuarryRendererSC(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    @Override
    public void render(
            QuarryBlockEntity q,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            int packedOverlay
    ) {
        Level level = q.getLevel();
        if (level == null || !isVisible(q)) {
            return;
        }

        double time = (level.getGameTime() + partialTick) / 20.0D;
        if (q.isExo()) {
            renderExoBeam(q, level, time, poseStack, buffer);
            return;
        }

        int[] bounds = q.computeEffectiveBounds(level);
        BlockPos pos = q.getBlockPos();
        double x0 = bounds[0] - pos.getX();
        double z0 = bounds[1] - pos.getZ();
        double x1 = x0 + bounds[2];
        double z1 = z0 + bounds[3];
        double yb = bounds[4] - pos.getY();
        // Match 1.7.10: upper frame rim sits at the top of the quarry block (+1.0),
        // or top of area card box when an Area Card is installed.
        double yt = q.usesAreaCard(level) ? (bounds[5] - pos.getY() + 1.0D) : 1.0D;

        float bright = q.getBrightness() * 0.25F;
        boolean dash = (q.getVflags() & QuarryBlockEntity.V_DASH) != 0;
        boolean showPlane = (q.getVflags() & QuarryBlockEntity.V_PLANE) != 0;
        boolean circle = q.getShape() == 1 && !q.usesAreaCard(level);
        int frameRgb = q.getColorFrame();
        int planeRgb = q.getColorPlane();

        poseStack.pushPose();
        try {
            VertexConsumer lines = buffer.getBuffer(RenderType.lines());
            PoseStack.Pose linePose = poseStack.last();

            if (circle) {
                double cx = (x0 + x1) * 0.5D;
                double cz = (z0 + z1) * 0.5D;
                double rx = (x1 - x0) * 0.5D;
                double rz = (z1 - z0) * 0.5D;
                drawRing(lines, linePose, cx, cz, rx, rz, yt, frameRgb, bright, dash ? time : -1.0D);
                drawRing(lines, linePose, cx, cz, rx, rz, yb, frameRgb, bright * 0.6F, dash ? time : -1.0D);
                for (int k = 0; k < 4; k++) {
                    double ang = k * Math.PI * 0.5D;
                    double ex = cx + rx * Math.cos(ang);
                    double ez = cz + rz * Math.sin(ang);
                    drawEdge(lines, linePose, ex, yt, ez, ex, yb, ez, frameRgb, bright * 0.7F, dash ? time : -1.0D);
                }
            } else {
                double[][] c = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
                for (int i = 0; i < 4; i++) {
                    double[] p = c[i];
                    double[] n = c[(i + 1) % 4];
                    drawEdge(lines, linePose, p[0], yt, p[1], n[0], yt, n[1], frameRgb, bright, dash ? time : -1.0D);
                    drawEdge(lines, linePose, p[0], yb, p[1], n[0], yb, n[1], frameRgb, bright * 0.6F, dash ? time : -1.0D);
                    drawEdge(lines, linePose, p[0], yt, p[1], p[0], yb, p[1], frameRgb, bright * 0.7F, dash ? time : -1.0D);
                }
            }

            // Active digging layer translucent grid plane + sweeping scan line
            if (showPlane) {
                int layerY = q.getDisplayLayerY();
                if (layerY >= bounds[4] && layerY <= bounds[5]) {
                    double py = (layerY - pos.getY()) + 1.02D;
                    drawScanPlane(poseStack, buffer, x0, x1, z0, z1, py, planeRgb, bright, time);
                }
            }

            // 4 rotating diamond beacons floating above the top corners
            double[][] corners = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
            for (double[] c : corners) {
                double by = yt + 1.2D + 0.15D * Math.sin(time * 2.0D + c[0] + pos.getX());
                drawDiamondBeacon(poseStack, buffer, c[0], by, c[1], (float) (time * 60.0D), frameRgb, bright);
            }

            // Size label over the first corner when player is within 32 blocks
            Player player = Minecraft.getInstance().player;
            if (player != null && player.distanceToSqr(
                    pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) < 32.0D * 32.0D) {
                int w = Math.max(1, (int) Math.round(x1 - x0));
                int d = Math.max(1, (int) Math.round(z1 - z0));
                int h = Math.max(1, (int) Math.round(yt - yb));
                String text = w + "x" + d + "x" + h;
                drawBillboardLabel(poseStack, buffer, x0, yt + 2.1D, z0, text, frameRgb);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private void renderExoBeam(
            QuarryBlockEntity q,
            Level level,
            double time,
            PoseStack poseStack,
            MultiBufferSource buffer
    ) {
        boolean active = q.isEffectivePowerOn() && q.isRunning() && !q.isDone();
        float bright = q.getBrightness() * 0.25F * (active ? 1.0F : 0.35F);
        float pulse = 0.8F + 0.2F * (float) Math.sin(time * 6.0D);
        double top = 0.0D;
        double bottom = Math.min(-2.0D, level.getMinBuildHeight() - q.getBlockPos().getY());
        boolean glow = (q.getVflags() & QuarryBlockEntity.V_PLANE) != 0;
        boolean rings = (q.getVflags() & QuarryBlockEntity.V_DASH) != 0;
        int coreRgb = q.getColorPlane();
        int ringRgb = q.getColorFrame();

        poseStack.pushPose();
        try {
            poseStack.translate(0.5D, 0.0D, 0.5D);

            // Rotating crossed beam quads (white core + coloured sheath + wide halo)
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees((float) ((time * 40.0D) % 360.0D)));
            VertexConsumer quads = buffer.getBuffer(RenderType.lightning());
            PoseStack.Pose quadPose = poseStack.last();
            drawCrossQuads(quads, quadPose, 0.12F, (float) top, (float) bottom, 0xFFFFFF, 0.9F * bright * pulse);
            drawCrossQuads(quads, quadPose, 0.22F, (float) top, (float) bottom, coreRgb, 0.6F * bright * pulse);
            if (glow) {
                drawCrossQuads(quads, quadPose, 0.48F, (float) top, (float) bottom, coreRgb, 0.20F * bright);
            }
            poseStack.popPose();

            VertexConsumer lines = buffer.getBuffer(RenderType.lines());
            PoseStack.Pose linePose = poseStack.last();

            // Falling rings along the beam when actively running
            if (rings && active) {
                double shift = (time * 6.0D) % 3.0D;
                for (double ry = top - shift; ry > bottom; ry -= 3.0D) {
                    drawRing(lines, linePose, 0.0D, 0.0D, 0.45D, 0.45D, ry, ringRgb, 0.85F * bright, -1.0D);
                }
            }

            // Emitter ring right beneath the Exo rig
            drawRing(lines, linePose, 0.0D, 0.0D, 0.55D, 0.55D, top - 0.02D, ringRgb, bright, -1.0D);

            // Expanding flare rings near the bottom
            for (int k = 0; k < 3; k++) {
                double r = 0.3D + ((time * 1.5D + k / 3.0D) % 1.0D) * 1.8D;
                float a = (float) (bright * (1.0D - (r - 0.3D) / 1.8D));
                drawRing(lines, linePose, 0.0D, 0.0D, r, r, bottom + 0.05D, coreRgb, a, -1.0D);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static boolean isVisible(QuarryBlockEntity q) {
        return switch (q.getShowMode()) {
            case QuarryBlockEntity.SHOW_ALWAYS -> true;
            case QuarryBlockEntity.SHOW_WRENCH -> {
                Player p = Minecraft.getInstance().player;
                if (p == null) yield false;
                yield isAreaTool(p.getMainHandItem()) || isAreaTool(p.getOffhandItem());
            }
            case QuarryBlockEntity.SHOW_MENU -> q.getBlockPos().equals(QuarryViewSC.openPos);
            default -> false;
        };
    }

    private static boolean isAreaTool(ItemStack stack) {
        return !stack.isEmpty()
                && (stack.getItem() instanceof ItemWrenchSC || stack.getItem() instanceof ItemAreaCardSC);
    }

    private static void drawEdge(
            VertexConsumer lines,
            PoseStack.Pose pose,
            double ax, double ay, double az,
            double bx, double by, double bz,
            int rgb,
            float alpha,
            double time
    ) {
        double dx = bx - ax;
        double dy = by - ay;
        double dz = bz - az;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-4D) return;
        float nx = (float) (dx / len);
        float ny = (float) (dy / len);
        float nz = (float) (dz / len);
        float r = ((rgb >> 16) & 255) / 255.0F;
        float g = ((rgb >> 8) & 255) / 255.0F;
        float b = (rgb & 255) / 255.0F;
        float a = Math.clamp(alpha, 0.0F, 1.0F);

        if (time < 0.0D) {
            emitLine(lines, pose, (float) ax, (float) ay, (float) az, (float) bx, (float) by, (float) bz,
                    r, g, b, a, nx, ny, nz);
            return;
        }

        double shift = (time * 1.5D) % 1.0D;
        for (double s = shift - 1.0D; s < len; s += 1.0D) {
            double s0 = Math.max(0.0D, s);
            double s1 = Math.min(len, s + 0.55D);
            if (s1 <= s0) continue;
            float t0 = (float) (s0 / len);
            float t1 = (float) (s1 / len);
            emitLine(
                    lines, pose,
                    (float) (ax + dx * t0), (float) (ay + dy * t0), (float) (az + dz * t0),
                    (float) (ax + dx * t1), (float) (ay + dy * t1), (float) (az + dz * t1),
                    r, g, b, a, nx, ny, nz
            );
        }
    }

    private static void drawRing(
            VertexConsumer lines,
            PoseStack.Pose pose,
            double cx, double cz,
            double rx, double rz,
            double y,
            int rgb,
            float alpha,
            double time
    ) {
        int n = Math.max(24, (int) (Math.max(rx, rz) * 6.0D));
        for (int i = 0; i < n; i++) {
            double a0 = i * 2.0D * Math.PI / n;
            double a1 = (i + 1) * 2.0D * Math.PI / n;
            boolean on = time < 0.0D || ((i + (int) (time * 3.0D)) % 2 == 0);
            if (on) {
                drawEdge(
                        lines, pose,
                        cx + rx * Math.cos(a0), y, cz + rz * Math.sin(a0),
                        cx + rx * Math.cos(a1), y, cz + rz * Math.sin(a1),
                        rgb, alpha, -1.0D
                );
            }
        }
    }

    private static void drawScanPlane(
            PoseStack poseStack,
            MultiBufferSource buffer,
            double x0, double x1,
            double z0, double z1,
            double y,
            int rgb,
            float bright,
            double time
    ) {
        PoseStack.Pose pose = poseStack.last();
        float r = ((rgb >> 16) & 255) / 255.0F;
        float g = ((rgb >> 8) & 255) / 255.0F;
        float b = (rgb & 255) / 255.0F;

        // Translucent glowing plane quad
        VertexConsumer quads = buffer.getBuffer(RenderType.lightning());
        float qa = Math.clamp(0.14F * bright, 0.0F, 1.0F);
        float fy = (float) y;
        emitQuad(quads, pose,
                (float) x0, fy, (float) z0,
                (float) x0, fy, (float) z1,
                (float) x1, fy, (float) z1,
                (float) x1, fy, (float) z0,
                r, g, b, qa);

        // Grid lines + sweeping scan line
        VertexConsumer lines = buffer.getBuffer(RenderType.lines());
        double w = x1 - x0;
        double d = z1 - z0;
        int step = Math.max(w, d) > 48.0D ? 4 : Math.max(w, d) > 24.0D ? 2 : 1;
        float ga = Math.clamp(0.32F * bright, 0.0F, 1.0F);
        for (double gx = x0; gx <= x1 + 0.001D; gx += step) {
            emitLine(lines, pose, (float) gx, fy, (float) z0, (float) gx, fy, (float) z1,
                    r, g, b, ga, 0.0F, 0.0F, 1.0F);
        }
        for (double gz = z0; gz <= z1 + 0.001D; gz += step) {
            emitLine(lines, pose, (float) x0, fy, (float) gz, (float) x1, fy, (float) gz,
                    r, g, b, ga, 1.0F, 0.0F, 0.0F);
        }

        double sx = x0 + (time * 4.0D) % Math.max(1.0D, w);
        float sy = fy + 0.015F;
        emitLine(lines, pose, (float) sx, sy, (float) z0, (float) sx, sy, (float) z1,
                1.0F, 1.0F, 1.0F, Math.clamp(0.75F * bright, 0.0F, 1.0F), 0.0F, 0.0F, 1.0F);
        float trailX = (float) Math.max(x0, sx - 0.18D);
        emitLine(lines, pose, trailX, sy, (float) z0, trailX, sy, (float) z1,
                r, g, b, Math.clamp(0.9F * bright, 0.0F, 1.0F), 0.0F, 0.0F, 1.0F);
    }

    private static void drawDiamondBeacon(
            PoseStack poseStack,
            MultiBufferSource buffer,
            double x, double y, double z,
            float angleDeg,
            int rgb,
            float bright
    ) {
        float r = ((rgb >> 16) & 255) / 255.0F;
        float g = ((rgb >> 8) & 255) / 255.0F;
        float b = (rgb & 255) / 255.0F;
        float s = 0.35F;
        float h = 0.50F;
        float[][] ring = {{s, 0.0F}, {0.0F, s}, {-s, 0.0F}, {0.0F, -s}};

        poseStack.pushPose();
        try {
            poseStack.translate(x, y, z);
            poseStack.mulPose(Axis.YP.rotationDegrees(angleDeg));
            PoseStack.Pose pose = poseStack.last();

            // 8 translucent faces (each triangle emitted as a degenerate quad for RenderType.lightning)
            VertexConsumer quads = buffer.getBuffer(RenderType.lightning());
            float fa = Math.clamp(0.35F * bright, 0.0F, 1.0F);
            for (int i = 0; i < 4; i++) {
                float[] p = ring[i];
                float[] n = ring[(i + 1) % 4];
                emitQuad(quads, pose, 0.0F, h, 0.0F, p[0], 0.0F, p[1], n[0], 0.0F, n[1], 0.0F, h, 0.0F,
                        r, g, b, fa);
                emitQuad(quads, pose, 0.0F, -h, 0.0F, n[0], 0.0F, n[1], p[0], 0.0F, p[1], 0.0F, -h, 0.0F,
                        r, g, b, fa);
            }

            // 12 crisp edges
            VertexConsumer lines = buffer.getBuffer(RenderType.lines());
            float ea = Math.min(1.0F, bright + 0.25F);
            for (int i = 0; i < 4; i++) {
                float[] p = ring[i];
                float[] n = ring[(i + 1) % 4];
                drawEdge(lines, pose, p[0], 0.0D, p[1], n[0], 0.0D, n[1], rgb, ea, -1.0D);
                drawEdge(lines, pose, p[0], 0.0D, p[1], 0.0D, h, 0.0D, rgb, ea, -1.0D);
                drawEdge(lines, pose, p[0], 0.0D, p[1], 0.0D, -h, 0.0D, rgb, ea, -1.0D);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private void drawBillboardLabel(
            PoseStack poseStack,
            MultiBufferSource buffer,
            double x, double y, double z,
            String text,
            int rgb
    ) {
        Minecraft mc = Minecraft.getInstance();
        poseStack.pushPose();
        try {
            poseStack.translate(x, y, z);
            poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            float scale = 0.03F;
            poseStack.scale(scale, -scale, scale);
            Matrix4f mat = poseStack.last().pose();
            float halfW = -font.width(text) * 0.5F;
            font.drawInBatch(
                    text, halfW, 0.0F, 0xFF000000 | (rgb & 0xFFFFFF),
                    false, mat, buffer, Font.DisplayMode.SEE_THROUGH,
                    0x73000000, LightTexture.FULL_BRIGHT
            );
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawCrossQuads(
            VertexConsumer quads,
            PoseStack.Pose pose,
            float w,
            float top,
            float bottom,
            int rgb,
            float alpha
    ) {
        float r = ((rgb >> 16) & 255) / 255.0F;
        float g = ((rgb >> 8) & 255) / 255.0F;
        float b = (rgb & 255) / 255.0F;
        float a = Math.clamp(alpha, 0.0F, 1.0F);
        emitQuad(quads, pose, -w, top, 0.0F, w, top, 0.0F, w, bottom, 0.0F, -w, bottom, 0.0F, r, g, b, a);
        emitQuad(quads, pose, 0.0F, top, -w, 0.0F, top, w, 0.0F, bottom, w, 0.0F, bottom, -w, r, g, b, a);
    }

    private static void emitQuad(
            VertexConsumer vc,
            PoseStack.Pose pose,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float r, float g, float b, float a
    ) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a);
    }

    private static void emitLine(
            VertexConsumer vc,
            PoseStack.Pose pose,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float r, float g, float b, float a,
            float nx, float ny, float nz
    ) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
    }

    @Override
    public AABB getRenderBoundingBox(QuarryBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(96.0D, 384.0D, 96.0D);
    }

    @Override
    public boolean shouldRenderOffScreen(QuarryBlockEntity be) {
        return isVisible(be);
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
