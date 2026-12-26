package com.sc.blockentity;

import com.sc.energy.FieldMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

public final class FieldShapeSC {
    public static final int MIN_RANGE = 1, MAX_RANGE = 64, DEFAULT_RANGE = 8;
    public static final int MAX_ELLIPSE_RADIUS = 256, MAX_ELLIPSE_HEIGHT = 96;

    private FieldShapeSC() {}

    public static int clampRange(int range) {
        return Math.clamp(range, MIN_RANGE, MAX_RANGE);
    }

    public static int clampEllipseRadius(int radius) {
        return Math.clamp(radius, MIN_RANGE, MAX_ELLIPSE_RADIUS);
    }

    public static int heightOf(int range, int height) {
        return height > 0 ? height : range;
    }

    public static AABB bounds(FieldMode mode, List<BlockPos> nodes, int range,
                              int height, int worldMinY, int worldMaxY) {
        int r = clampRange(range);
        return bounds(mode, nodes, r, r, height, worldMinY, worldMaxY);
    }

    public static AABB bounds(FieldMode mode, List<BlockPos> nodes, int rxIn, int rzIn,
                              int height, int worldMinY, int worldMaxY) {
        if (nodes.isEmpty()) return new AABB(0, 0, 0, 0, 0, 0);
        int rx = clampEllipseRadius(rxIn), rz = clampEllipseRadius(rzIn);
        int h = Math.clamp(height > 0 ? height : Math.max(rx, rz), MIN_RANGE, MAX_ELLIPSE_HEIGHT);
        double x0 = Double.POSITIVE_INFINITY, y0 = x0, z0 = x0;
        double x1 = Double.NEGATIVE_INFINITY, y1 = x1, z1 = x1;
        for (BlockPos p : nodes) {
            double x = p.getX() + .5, z = p.getZ() + .5;
            double y = p.getY() + (mode == FieldMode.DOME ? 0 : .5);
            x0 = Math.min(x0, x - rx);
            x1 = Math.max(x1, x + rx);
            z0 = Math.min(z0, z - rz);
            z1 = Math.max(z1, z + rz);
            y0 = Math.min(y0, mode == FieldMode.DOME ? y : y - h);
            y1 = Math.max(y1, y + h);
        }
        return new AABB(x0, Math.clamp(y0, worldMinY, worldMaxY), z0,
                x1, Math.clamp(y1, worldMinY, worldMaxY), z1);
    }

    public static boolean contains(FieldMode mode, List<BlockPos> nodes, int range,
                                   int height, int worldMinY, int worldMaxY,
                                   double x, double y, double z) {
        int r = clampRange(range);
        return contains(mode, nodes, r, r, height, worldMinY, worldMaxY, x, y, z);
    }

    public static boolean contains(FieldMode mode, List<BlockPos> nodes, int rxIn, int rzIn,
                                   int height, int worldMinY, int worldMaxY,
                                   double x, double y, double z) {
        if (nodes.isEmpty() || y < worldMinY || y >= worldMaxY) return false;
        int rx = clampEllipseRadius(rxIn), rz = clampEllipseRadius(rzIn);
        int h = Math.clamp(height > 0 ? height : Math.max(rx, rz), MIN_RANGE, MAX_ELLIPSE_HEIGHT);
        if (!mode.perNode()) {
            AABB b = bounds(mode, nodes, rx, rz, h, worldMinY, worldMaxY);
            if (x < b.minX || x > b.maxX || y < b.minY || y > b.maxY
                    || z < b.minZ || z > b.maxZ) return false;
            return mode == FieldMode.BOX || inPrism(nodes, x, z, Math.max(rx, rz));
        }
        double rx2 = (double) rx * rx;
        double rz2 = (double) rz * rz;
        for (BlockPos p : nodes) {
            double dx = x - p.getX() - .5, dz = z - p.getZ() - .5;
            double dy = y - p.getY() - (mode == FieldMode.DOME ? 0 : .5);
            if (Math.abs(dy) > h || (mode == FieldMode.DOME && dy < 0)) continue;
            double d = (dx * dx) / rx2 + (dz * dz) / rz2;
            if (mode != FieldMode.CYLINDER) d += (dy / h) * (dy / h);
            if (d <= 1.0D) return true;
        }
        return false;
    }

    private record Point(double x, double z) {}

    private static double cross(Point a, Point b, Point c) {
        return (b.x - a.x) * (c.z - a.z) - (b.z - a.z) * (c.x - a.x);
    }

    private static void append(List<Point> hull, Point p, int floor) {
        while (hull.size() >= floor + 2
                && cross(hull.get(hull.size() - 2), hull.getLast(), p) <= 0)
            hull.removeLast();
        hull.add(p);
    }

    private static boolean inPrism(List<BlockPos> nodes, double x, double z, int r) {
        List<Point> points = nodes.stream()
                .map(p -> new Point(p.getX() + .5, p.getZ() + .5))
                .distinct().sorted(Comparator.comparingDouble(Point::x)
                        .thenComparingDouble(Point::z)).toList();
        List<Point> hull = new ArrayList<>();
        for (Point p : points) append(hull, p, 0);
        int floor = hull.size() - 1;
        for (int i = points.size() - 2; i >= 0; i--) append(hull, points.get(i), floor);
        if (hull.size() > 1) hull.removeLast();

        Point q = new Point(x, z);
        boolean inside = hull.size() >= 3;
        for (int i = 0; i < hull.size(); i++) {
            Point a = hull.get(i), b = hull.get((i + 1) % hull.size());
            if (cross(a, b, q) < 0) inside = false;
            double dx = b.x - a.x, dz = b.z - a.z;
            double len = dx * dx + dz * dz;
            double t = len == 0 ? 0 : Math.clamp(
                    ((x - a.x) * dx + (z - a.z) * dz) / len, 0D, 1D);
            double ex = x - a.x - t * dx, ez = z - a.z - t * dz;
            if (ex * ex + ez * ez <= r * r) return true;
        }
        return inside;
    }
}
