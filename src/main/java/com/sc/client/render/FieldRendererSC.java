package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.blockentity.FieldShapeSC;
import com.sc.energy.FieldMode;
import com.sc.item.ItemWrenchSC;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 1.7.10-parity shader-safe 3D renderer for the Force Field Generator cluster
 * (pure PoseStack + RenderType.lightning() + RenderType.lines()).
 * Renders translucent animated shells (sphere/ellipsoid, dome, cylinder, convex prism, box),
 * solid or running-dash outlines, and cluster node energy beams from master to relays.
 */
public final class FieldRendererSC implements BlockEntityRenderer<FieldGeneratorBlockEntity> {

    public FieldRendererSC(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(
            FieldGeneratorBlockEntity field,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            int packedOverlay
    ) {
        Level level = field.getLevel();
        if (level == null || field.getMasterPos() != null) {
            return;
        }
        List<BlockPos> rawNodes = field.getActiveClusterNodes();
        if (rawNodes.isEmpty()) {
            return;
        }

        boolean active = field.isFieldActive();
        boolean shell = active && field.isShowShell();
        boolean lines = isOutlineShown(field, active, shell);
        boolean beams = active && field.isShowBeams() && rawNodes.size() > 1;
        if (!shell && !lines && !beams) {
            return;
        }

        float time = (level.getGameTime() % 100000L) + partialTick;
        int anim = field.getAnimMode();
        float bright = field.getBrightness() / 100.0F;
        float pulse = anim == FieldGeneratorBlockEntity.ANIM_PULSE
                ? (0.11F + 0.045F * (float) Math.sin(time * 0.08F))
                : 0.13F;

        BlockPos origin = field.getBlockPos();
        List<BlockPos> shifted = field.getShiftedNodes(rawNodes);
        FieldMode mode = field.getFieldMode();
        int rx = field.getHorizontalRadiusX();
        int rz = field.getHorizontalRadiusZ();
        int customH = field.getCustomHeight();
        int minW = level.getMinBuildHeight();
        int maxW = level.getMaxBuildHeight();

        poseStack.pushPose();
        try {
            // Translate into world-coordinate space so node coordinates match directly
            poseStack.translate(-origin.getX(), -origin.getY(), -origin.getZ());
            PoseStack.Pose pose = poseStack.last();

            if (shell) {
                int rgb = field.getColorShell();
                float r = ((rgb >> 16) & 255) / 255.0F;
                float g = ((rgb >> 8) & 255) / 255.0F;
                float b = (rgb & 255) / 255.0F;
                float a = Math.clamp(pulse * bright, 0.02F, 0.75F);
                VertexConsumer quads = buffer.getBuffer(RenderType.lightning());
                drawShapeFaces(quads, pose, mode, shifted, rx, rz, customH, minW, maxW, r, g, b, a, anim, time);
            }

            if (lines) {
                int rgb = field.getColorOutline();
                float r = ((rgb >> 16) & 255) / 255.0F;
                float g = ((rgb >> 8) & 255) / 255.0F;
                float b = (rgb & 255) / 255.0F;
                float a = Math.clamp((active ? Math.min(1.0F, pulse * 4.2F) : 0.45F) * bright, 0.05F, 1.0F);
                boolean dash = field.isOutlineDash() || !active;
                VertexConsumer vc = buffer.getBuffer(RenderType.lines());
                drawShapeLines(vc, pose, mode, shifted, rx, rz, customH, minW, maxW, r, g, b, a, dash, time);
            }

            if (beams) {
                int rgb = field.getColorOutline();
                float r = ((rgb >> 16) & 255) / 255.0F;
                float g = ((rgb >> 8) & 255) / 255.0F;
                float b = (rgb & 255) / 255.0F;
                float a = Math.clamp(0.8F * bright + 0.2F, 0.15F, 1.0F);
                VertexConsumer vc = buffer.getBuffer(RenderType.lines());
                double mx = origin.getX() + 0.5D;
                double my = origin.getY() + 0.8D;
                double mz = origin.getZ() + 0.5D;
                for (BlockPos n : rawNodes) {
                    if (!n.equals(origin)) {
                        drawSegment(vc, pose, mx, my, mz,
                                n.getX() + 0.5D, n.getY() + 0.8D, n.getZ() + 0.5D,
                                r, g, b, a, true, time);
                    }
                }
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static boolean isOutlineShown(FieldGeneratorBlockEntity field, boolean active, boolean shell) {
        return switch (field.getOutlineMode()) {
            case FieldGeneratorBlockEntity.OUTLINE_ALWAYS -> true;
            case FieldGeneratorBlockEntity.OUTLINE_WRENCH -> {
                Player p = Minecraft.getInstance().player;
                if (p == null) yield false;
                yield isWrench(p.getMainHandItem()) || isWrench(p.getOffhandItem());
            }
            case FieldGeneratorBlockEntity.OUTLINE_NEVER -> false;
            default -> active && shell;
        };
    }

    private static boolean isWrench(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemWrenchSC;
    }

    private static void drawShapeFaces(
            VertexConsumer vc, PoseStack.Pose pose, FieldMode mode, List<BlockPos> nodes,
            int rx, int rz, int customH, int minW, int maxW,
            float r, float g, float b, float a, int anim, float time
    ) {
        int range = Math.max(rx, rz);
        double h = FieldShapeSC.heightOf(range, customH);
        switch (mode) {
            case UNION -> {
                for (BlockPos n : nodes) {
                    drawSphereFaces(vc, pose, n.getX() + 0.5D, n.getY() + 0.5D, n.getZ() + 0.5D,
                            range, h, r, g, b, a, anim, time);
                }
            }
            case DOME -> {
                for (BlockPos n : nodes) {
                    drawDomeFaces(vc, pose, n.getX() + 0.5D, n.getY(), n.getZ() + 0.5D,
                            rx, rz, h, r, g, b, a, anim, time);
                }
            }
            case CYLINDER -> {
                for (BlockPos n : nodes) {
                    drawCylinderFaces(vc, pose, n.getX() + 0.5D, n.getY() + 0.5D, n.getZ() + 0.5D,
                            range, h, r, g, b, a, anim, time);
                }
            }
            case PRISM -> {
                List<double[]> hull = computeHull(nodes);
                AABB bounds = FieldShapeSC.bounds(mode, nodes, rx, rz, customH, minW, maxW);
                if (hull.size() >= 3) {
                    drawPrismFaces(vc, pose, hull, bounds, range, r, g, b, a, anim, time);
                } else {
                    drawBoxFaces(vc, pose, bounds, r, g, b, a, anim, time);
                }
            }
            case BOX -> {
                AABB bounds = FieldShapeSC.bounds(mode, nodes, rx, rz, customH, minW, maxW);
                drawBoxFaces(vc, pose, bounds, r, g, b, a, anim, time);
            }
        }
    }

    private static void drawShapeLines(
            VertexConsumer vc, PoseStack.Pose pose, FieldMode mode, List<BlockPos> nodes,
            int rx, int rz, int customH, int minW, int maxW,
            float r, float g, float b, float a, boolean dash, float time
    ) {
        int range = Math.max(rx, rz);
        double h = FieldShapeSC.heightOf(range, customH);
        int segs = range > 70 ? 48 : 24;
        switch (mode) {
            case UNION -> {
                for (BlockPos n : nodes) {
                    drawRing(vc, pose, n.getX() + 0.5D, n.getY() + 0.5D, n.getZ() + 0.5D,
                            rx, rz, segs, r, g, b, a, dash, time);
                }
            }
            case DOME -> {
                for (BlockPos n : nodes) {
                    drawRing(vc, pose, n.getX() + 0.5D, n.getY() + 0.02D, n.getZ() + 0.5D,
                            rx, rz, segs, r, g, b, a, dash, time);
                }
            }
            case CYLINDER -> {
                for (BlockPos n : nodes) {
                    double cx = n.getX() + 0.5D;
                    double cy = n.getY() + 0.5D;
                    double cz = n.getZ() + 0.5D;
                    drawRing(vc, pose, cx, cy - h, cz, rx, rz, segs, r, g, b, a, dash, time);
                    drawRing(vc, pose, cx, cy + h, cz, rx, rz, segs, r, g, b, a, dash, time);
                }
            }
            case PRISM -> {
                List<double[]> hull = computeHull(nodes);
                AABB bounds = FieldShapeSC.bounds(mode, nodes, rx, rz, customH, minW, maxW);
                if (hull.size() >= 3) {
                    drawPrismLines(vc, pose, hull, bounds, range, r, g, b, a, dash, time);
                } else {
                    drawBoxLines(vc, pose, bounds, r, g, b, a, dash, time);
                }
            }
            case BOX -> {
                AABB bounds = FieldShapeSC.bounds(mode, nodes, rx, rz, customH, minW, maxW);
                drawBoxLines(vc, pose, bounds, r, g, b, a, dash, time);
            }
        }
    }

    private static void faceVertex(
            VertexConsumer vc, PoseStack.Pose pose,
            double x, double y, double z,
            float r, float g, float b, float baseA, int anim, float time
    ) {
        float a = baseA;
        if (anim == FieldGeneratorBlockEntity.ANIM_WAVES) {
            float k = 0.5F + 0.5F * (float) Math.sin(y * 0.35D - time * 0.12D);
            a = Math.clamp(baseA * (0.45F + 1.15F * k), 0.02F, 0.9F);
        }
        vc.addVertex(pose, (float) x, (float) y, (float) z).setColor(r, g, b, a);
    }

    private static void drawWall(
            VertexConsumer vc, PoseStack.Pose pose,
            double x0, double z0, double x1, double z1, double y0, double y1,
            float r, float g, float b, float a, int anim, float time
    ) {
        faceVertex(vc, pose, x0, y0, z0, r, g, b, a, anim, time);
        faceVertex(vc, pose, x1, y0, z1, r, g, b, a, anim, time);
        faceVertex(vc, pose, x1, y1, z1, r, g, b, a, anim, time);
        faceVertex(vc, pose, x0, y1, z0, r, g, b, a, anim, time);
    }

    private static void drawBoxFaces(
            VertexConsumer vc, PoseStack.Pose pose, AABB b,
            float r, float g, float bl, float a, int anim, float time
    ) {
        // Bottom (-Y)
        faceVertex(vc, pose, b.minX, b.minY, b.minZ, r, g, bl, a, anim, time);
        faceVertex(vc, pose, b.maxX, b.minY, b.minZ, r, g, bl, a, anim, time);
        faceVertex(vc, pose, b.maxX, b.minY, b.maxZ, r, g, bl, a, anim, time);
        faceVertex(vc, pose, b.minX, b.minY, b.maxZ, r, g, bl, a, anim, time);
        // Top (+Y)
        faceVertex(vc, pose, b.minX, b.maxY, b.maxZ, r, g, bl, a, anim, time);
        faceVertex(vc, pose, b.maxX, b.maxY, b.maxZ, r, g, bl, a, anim, time);
        faceVertex(vc, pose, b.maxX, b.maxY, b.minZ, r, g, bl, a, anim, time);
        faceVertex(vc, pose, b.minX, b.maxY, b.minZ, r, g, bl, a, anim, time);
        // 4 outer CCW walls
        drawWall(vc, pose, b.maxX, b.minZ, b.minX, b.minZ, b.minY, b.maxY, r, g, bl, a, anim, time);
        drawWall(vc, pose, b.maxX, b.maxZ, b.maxX, b.minZ, b.minY, b.maxY, r, g, bl, a, anim, time);
        drawWall(vc, pose, b.minX, b.maxZ, b.maxX, b.maxZ, b.minY, b.maxY, r, g, bl, a, anim, time);
        drawWall(vc, pose, b.minX, b.minZ, b.minX, b.maxZ, b.minY, b.maxY, r, g, bl, a, anim, time);
    }

    private static void drawBoxLines(
            VertexConsumer vc, PoseStack.Pose pose, AABB b,
            float r, float g, float bl, float a, boolean dash, float time
    ) {
        double[] xs = {b.minX, b.maxX};
        double[] ys = {b.minY, b.maxY};
        double[] zs = {b.minZ, b.maxZ};
        for (double yy : ys) {
            for (double zz : zs) drawSegment(vc, pose, b.minX, yy, zz, b.maxX, yy, zz, r, g, bl, a, dash, time);
            for (double xx : xs) drawSegment(vc, pose, xx, yy, b.minZ, xx, yy, b.maxZ, r, g, bl, a, dash, time);
        }
        for (double xx : xs) {
            for (double zz : zs) drawSegment(vc, pose, xx, b.minY, zz, xx, b.maxY, zz, r, g, bl, a, dash, time);
        }
    }

    private static void drawSphereFaces(
            VertexConsumer vc, PoseStack.Pose pose,
            double cx, double cy, double cz, double rad, double h,
            float r, float g, float b, float a, int anim, float time
    ) {
        int lat = 10, lon = 20;
        for (int i = 0; i < lat; i++) {
            double a0 = Math.PI * i / lat - Math.PI * 0.5D;
            double a1 = Math.PI * (i + 1) / lat - Math.PI * 0.5D;
            for (int j = 0; j < lon; j++) {
                double b0 = 2.0D * Math.PI * j / lon;
                double b1 = 2.0D * Math.PI * (j + 1) / lon;
                sphereVertex(vc, pose, cx, cy, cz, rad, h, a0, b0, r, g, b, a, anim, time);
                sphereVertex(vc, pose, cx, cy, cz, rad, h, a1, b0, r, g, b, a, anim, time);
                sphereVertex(vc, pose, cx, cy, cz, rad, h, a1, b1, r, g, b, a, anim, time);
                sphereVertex(vc, pose, cx, cy, cz, rad, h, a0, b1, r, g, b, a, anim, time);
            }
        }
    }

    private static void drawDomeFaces(
            VertexConsumer vc, PoseStack.Pose pose,
            double cx, double cy, double cz, double rx, double rz, double h,
            float r, float g, float b, float a, int anim, float time
    ) {
        boolean large = Math.max(rx, rz) > 70.0D;
        int lat = large ? 10 : 7;
        int lon = large ? 36 : 20;
        for (int i = 0; i < lat; i++) {
            double a0 = Math.PI * 0.5D * i / lat;
            double a1 = Math.PI * 0.5D * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double b0 = 2.0D * Math.PI * j / lon;
                double b1 = 2.0D * Math.PI * (j + 1) / lon;
                sphereVertex(vc, pose, cx, cy, cz, rx, rz, h, a0, b0, r, g, b, a, anim, time);
                sphereVertex(vc, pose, cx, cy, cz, rx, rz, h, a1, b0, r, g, b, a, anim, time);
                sphereVertex(vc, pose, cx, cy, cz, rx, rz, h, a1, b1, r, g, b, a, anim, time);
                sphereVertex(vc, pose, cx, cy, cz, rx, rz, h, a0, b1, r, g, b, a, anim, time);
            }
        }
    }

    private static void sphereVertex(
            VertexConsumer vc, PoseStack.Pose pose,
            double cx, double cy, double cz, double rad, double h, double lat, double lon,
            float r, float g, float b, float a, int anim, float time
    ) {
        sphereVertex(vc, pose, cx, cy, cz, rad, rad, h, lat, lon, r, g, b, a, anim, time);
    }

    private static void sphereVertex(
            VertexConsumer vc, PoseStack.Pose pose,
            double cx, double cy, double cz, double rx, double rz, double h, double lat, double lon,
            float r, float g, float b, float a, int anim, float time
    ) {
        double cosLat = Math.cos(lat);
        faceVertex(vc, pose,
                cx + rx * cosLat * Math.cos(lon),
                cy + h * Math.sin(lat),
                cz + rz * cosLat * Math.sin(lon),
                r, g, b, a, anim, time);
    }

    private static void drawCylinderFaces(
            VertexConsumer vc, PoseStack.Pose pose,
            double cx, double cy, double cz, double rad, double h,
            float r, float g, float b, float a, int anim, float time
    ) {
        int lon = 24;
        for (int j = 0; j < lon; j++) {
            double b0 = 2.0D * Math.PI * j / lon;
            double b1 = 2.0D * Math.PI * (j + 1) / lon;
            drawWall(vc, pose,
                    cx + rad * Math.cos(b1), cz + rad * Math.sin(b1),
                    cx + rad * Math.cos(b0), cz + rad * Math.sin(b0),
                    cy - h, cy + h, r, g, b, a, anim, time);
        }
    }

    private static void drawRing(
            VertexConsumer vc, PoseStack.Pose pose,
            double cx, double cy, double cz, double rx, double rz, int lon,
            float r, float g, float b, float a, boolean dash, float time
    ) {
        for (int j = 0; j < lon; j++) {
            double b0 = 2.0D * Math.PI * j / lon;
            double b1 = 2.0D * Math.PI * (j + 1) / lon;
            drawSegment(vc, pose,
                    cx + rx * Math.cos(b0), cy, cz + rz * Math.sin(b0),
                    cx + rx * Math.cos(b1), cy, cz + rz * Math.sin(b1),
                    r, g, b, a, dash, time);
        }
    }

    private static void drawSegment(
            VertexConsumer vc, PoseStack.Pose pose,
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            float r, float g, float b, float a,
            boolean dash, float time
    ) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-4D) return;
        float nx = (float) (dx / len);
        float ny = (float) (dy / len);
        float nz = (float) (dz / len);

        if (!dash) {
            vc.addVertex(pose, (float) x0, (float) y0, (float) z0).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
            vc.addVertex(pose, (float) x1, (float) y1, (float) z1).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
            return;
        }
        double piece = 0.65D;
        double phase = time * 0.08D;
        int n = Math.max(1, (int) Math.ceil(len / piece));
        for (int i = 0; i < n; i++) {
            if ((((int) Math.floor(i - phase)) & 1) != 0) continue;
            double s0 = (double) i / n;
            double s1 = (double) (i + 1) / n;
            vc.addVertex(pose, (float) (x0 + dx * s0), (float) (y0 + dy * s0), (float) (z0 + dz * s0))
                    .setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
            vc.addVertex(pose, (float) (x0 + dx * s1), (float) (y0 + dy * s1), (float) (z0 + dz * s1))
                    .setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
        }
    }

    private static double[][] growHull(List<double[]> hull, int range) {
        int n = hull.size();
        double[][] grown = new double[n][];
        for (int i = 0; i < n; i++) {
            double[] prev = hull.get((i + n - 1) % n);
            double[] cur = hull.get(i);
            double[] next = hull.get((i + 1) % n);
            double[] n1 = outwardNormal(prev, cur);
            double[] n2 = outwardNormal(cur, next);
            double bx = n1[0] + n2[0];
            double bz = n1[1] + n2[1];
            double dot = n1[0] * n2[0] + n1[1] * n2[1];
            double scale = range / Math.max(0.15D, 1.0D + dot);
            grown[i] = new double[]{cur[0] + bx * scale, cur[1] + bz * scale};
        }
        return grown;
    }

    private static void drawPrismFaces(
            VertexConsumer vc, PoseStack.Pose pose, List<double[]> hull, AABB bounds, int range,
            float r, float g, float b, float a, int anim, float time
    ) {
        double[][] grown = growHull(hull, range);
        for (int i = 0; i < grown.length; i++) {
            double[] p0 = grown[i];
            double[] p1 = grown[(i + 1) % grown.length];
            drawWall(vc, pose, p1[0], p1[1], p0[0], p0[1], bounds.minY, bounds.maxY, r, g, b, a, anim, time);
        }
    }

    private static void drawPrismLines(
            VertexConsumer vc, PoseStack.Pose pose, List<double[]> hull, AABB bounds, int range,
            float r, float g, float b, float a, boolean dash, float time
    ) {
        double[][] grown = growHull(hull, range);
        for (int i = 0; i < grown.length; i++) {
            double[] p0 = grown[i];
            double[] p1 = grown[(i + 1) % grown.length];
            drawSegment(vc, pose, p0[0], bounds.maxY, p0[1], p1[0], bounds.maxY, p1[1], r, g, b, a, dash, time);
            drawSegment(vc, pose, p0[0], bounds.minY, p0[1], p1[0], bounds.minY, p1[1], r, g, b, a, dash, time);
            drawSegment(vc, pose, p0[0], bounds.minY, p0[1], p0[0], bounds.maxY, p0[1], r, g, b, a, dash, time);
        }
    }

    private static double[] outwardNormal(double[] a, double[] b) {
        double dx = b[0] - a[0];
        double dz = b[1] - a[1];
        double len = Math.max(1.0E-9D, Math.hypot(dx, dz));
        return new double[]{dz / len, -dx / len};
    }

    private static List<double[]> computeHull(List<BlockPos> nodes) {
        List<double[]> pts = new ArrayList<>();
        for (BlockPos p : nodes) pts.add(new double[]{p.getX() + 0.5D, p.getZ() + 0.5D});
        pts.sort(Comparator.<double[]>comparingDouble(p -> p[0]).thenComparingDouble(p -> p[1]));
        List<double[]> unique = new ArrayList<>();
        for (double[] p : pts) {
            if (unique.isEmpty()
                    || Math.abs(unique.getLast()[0] - p[0]) > 1.0E-6D
                    || Math.abs(unique.getLast()[1] - p[1]) > 1.0E-6D) {
                unique.add(p);
            }
        }
        if (unique.size() < 3) return unique;
        List<double[]> hull = new ArrayList<>();
        for (double[] p : unique) {
            while (hull.size() >= 2 && cross(hull.get(hull.size() - 2), hull.getLast(), p) <= 0.0D) {
                hull.removeLast();
            }
            hull.add(p);
        }
        int lower = hull.size() - 1;
        for (int i = unique.size() - 2; i >= 0; i--) {
            double[] p = unique.get(i);
            while (hull.size() >= lower + 2 && cross(hull.get(hull.size() - 2), hull.getLast(), p) <= 0.0D) {
                hull.removeLast();
            }
            hull.add(p);
        }
        if (hull.size() > 1) hull.removeLast();
        return hull;
    }

    private static double cross(double[] a, double[] b, double[] c) {
        return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
    }

    @Override
    public AABB getRenderBoundingBox(FieldGeneratorBlockEntity be) {
        int rx = be.getHorizontalRadiusX();
        int rz = be.getHorizontalRadiusZ();
        double h = FieldShapeSC.heightOf(Math.max(rx, rz), be.getCustomHeight());
        return new AABB(be.getBlockPos()).inflate(
                Math.max(128.0D, rx + 16.0D),
                Math.max(128.0D, h + 16.0D),
                Math.max(128.0D, rz + 16.0D));
    }

    @Override
    public boolean shouldRenderOffScreen(FieldGeneratorBlockEntity be) {
        return be.getMasterPos() == null;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    /**
     * Renders the eternal turquoise Force Field Dome (R=19, H=16, 0x3CD2C8) around each
     * Substrate Settlement Core using the exact same shader-safe PoseStack + RenderType pipeline.
     */
    public static final class SettlementCoreRenderer
            implements BlockEntityRenderer<com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity> {

        public SettlementCoreRenderer(BlockEntityRendererProvider.Context context) {
        }

        @Override
        public void render(
                com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity core,
                float partialTick,
                PoseStack poseStack,
                MultiBufferSource buffer,
                int packedLight,
                int packedOverlay
        ) {
            Level level = core.getLevel();
            if (level == null || !core.hasEternalDome()) return;

            float time = (level.getGameTime() % 100000L) + partialTick;
            float pulse = 0.105F + 0.04F * (float) Math.sin(time * 0.07F);
            int rgb = com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.SHELL_RGB;
            float r = ((rgb >> 16) & 255) / 255.0F;
            float g = ((rgb >> 8) & 255) / 255.0F;
            float b = (rgb & 255) / 255.0F;

            BlockPos origin = core.getBlockPos();
            // Dome sits on the settlement plaza floor (1 block below SettlementCore)
            List<BlockPos> anchor = List.of(origin.below());
            int range = com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.DOME_RADIUS;
            int height = com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.DOME_HEIGHT;
            int minW = level.getMinBuildHeight();
            int maxW = level.getMaxBuildHeight();

            poseStack.pushPose();
            try {
                poseStack.translate(-origin.getX(), -origin.getY(), -origin.getZ());
                PoseStack.Pose pose = poseStack.last();

                VertexConsumer quads = buffer.getBuffer(RenderType.lightning());
                drawShapeFaces(quads, pose, FieldMode.DOME, anchor, range, range, height, minW, maxW,
                        r, g, b, pulse, FieldGeneratorBlockEntity.ANIM_PULSE, time);

                VertexConsumer lines = buffer.getBuffer(RenderType.lines());
                drawShapeLines(lines, pose, FieldMode.DOME, anchor, range, range, height, minW, maxW,
                        r, g, b, Math.min(0.65F, pulse * 3.8F), false, time);
            } finally {
                poseStack.popPose();
            }
        }

        @Override
        public AABB getRenderBoundingBox(com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity be) {
            return new AABB(be.getBlockPos()).inflate(48.0D, 32.0D, 48.0D);
        }

        @Override
        public boolean shouldRenderOffScreen(com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity be) {
            return true;
        }

        @Override
        public int getViewDistance() {
            return 128;
        }
    }
}
