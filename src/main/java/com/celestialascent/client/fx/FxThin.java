package com.celestialascent.client.fx;

import com.celestialascent.boss.Telegraph;

import java.util.Arrays;

/**
 * Where volumes thin out so warning zones stay readable: the air just over the zones in view (their shape plus a margin,
 * up to {@link #REACH_UP} blocks over the floor) and the line of sight from the camera to each zone, as plain numbers so
 * the painters stay free of game state and testable. There a flake keeps a quarter of its chance ({@link #INSIDE});
 * within another block outside, half way. The renderer fills it once per client tick from the zones near the camera;
 * the painter gives it the camera each frame ({@link #camera}).
 */
public final class FxThin {
    /** Blocks past a zone's outline where its flakes are thinned the most. */
    public static final double MARGIN = 1;
    /** The share of flakes kept inside a zone's footprint and its line of sight. */
    public static final double INSIDE = 0.25;
    /**
     * Above a zone's origin up to this many blocks (and as far below) flakes are thinned: the air over its floor, where
     * its lines lie, not a column up to the sky (which cut holes into a blizzard seen from outside).
     */
    static final double REACH_UP = 3, REACH_DOWN = 3;
    /** The line of sight to a zone: this wide at the camera, as wide as the zone (at most {@link #SIGHT_MOST}) at it. */
    static final double SIGHT_NEAR = 0.3, SIGHT_MOST = 4;

    private int n;
    private Telegraph.Shape[] shape = new Telegraph.Shape[8];
    /** Per zone: origin x y z, cos, sin, size, length, reach, aim x y z (its middle), sight radius. */
    private static final int W = 13;
    private double[] num = new double[8 * W];
    private double camX, camY, camZ;
    private boolean sight;

    public void clear() {
        n = 0;
    }

    public boolean isEmpty() {
        return n == 0;
    }

    /** The camera this frame: the lines of sight to the zones start here. Never set: no lines of sight. */
    public void camera(double x, double y, double z) {
        camX = x;
        camY = y;
        camZ = z;
        sight = true;
    }

    /** Adds a zone: its shape, origin, yaw (degrees; NaN as +z), size and length as {@link Telegraph} has them. */
    public void add(Telegraph.Shape s, double ox, double oy, double oz, float yaw, double size, double length) {
        if (n == shape.length) {
            shape = Arrays.copyOf(shape, n * 2);
            num = Arrays.copyOf(num, n * 2 * W);
        }
        double a = Math.toRadians(Float.isNaN(yaw) ? 0 : yaw);
        boolean reaches = s == Telegraph.Shape.LINE || s == Telegraph.Shape.CONE;
        double reach = (reaches ? length + size : size) + MARGIN + 1;
        shape[n] = s;
        int o = n * W;
        num[o] = ox;
        num[o + 1] = oy;
        num[o + 2] = oz;
        num[o + 3] = Math.cos(a);
        num[o + 4] = Math.sin(a);
        num[o + 5] = size;
        num[o + 6] = length;
        num[o + 7] = reach;
        // its middle (a line or cone half way along it, as Telegraph.contains measures ahead) and how wide its sight is
        double ahead = reaches ? length / 2 : 0;
        num[o + 8] = ox - Math.sin(a) * ahead;
        num[o + 9] = oy + 0.3;
        num[o + 10] = oz + Math.cos(a) * ahead;
        num[o + 11] = Math.min(SIGHT_MOST, s == Telegraph.Shape.CONE ? length * 0.5 : reaches ? Math.max(size, length * 0.3) : size);
        n++;
    }

    /** Whether any zone's air or line of sight (with its margins) may reach into the box: a cell's quick test. */
    public boolean touches(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        for (int i = 0; i < n; i++) {
            int o = i * W;
            double r = num[o + 7];
            if (num[o] + r >= minX && num[o] - r <= maxX && num[o + 2] + r >= minZ && num[o + 2] - r <= maxZ
                    && num[o + 1] + REACH_UP >= minY && num[o + 1] - REACH_DOWN <= maxY) return true;
            if (sight) { // the box's middle against the line of sight, grown by the box's half diagonal and the ramp
                double mx = (minX + maxX) / 2, my = (minY + maxY) / 2, mz = (minZ + maxZ) / 2;
                double half = 0.5 * Math.sqrt(sq(maxX - minX) + sq(maxY - minY) + sq(maxZ - minZ));
                if (sightOut(o, mx, my, mz) <= half + MARGIN + 1) return true;
            }
        }
        return false;
    }

    /** The share of its chance a flake at (x, y, z) keeps: {@link #INSIDE} over a zone or in its sight, 1 well away. */
    public double factor(double x, double y, double z) {
        double best = 1;
        for (int i = 0; i < n && best > INSIDE; i++) {
            int o = i * W;
            double dy = y - num[o + 1], out = Double.MAX_VALUE;
            if (dy <= REACH_UP && dy >= -REACH_DOWN) {
                out = outside(shape[i], x - num[o], z - num[o + 2], num[o + 3], num[o + 4], num[o + 5], num[o + 6]);
            }
            if (sight) out = Math.min(out, sightOut(o, x, y, z) + MARGIN);
            if (out <= MARGIN) best = INSIDE;
            else if (out <= MARGIN + 1) best = Math.min(best, INSIDE + (1 - INSIDE) * (out - MARGIN));
        }
        return best;
    }

    /**
     * How far outside zone {@code o}'s line of sight a point lies (blocks; 0 or less inside): the cone from the camera
     * ({@link #SIGHT_NEAR} wide) to the zone's middle (its sight radius wide), only between the two.
     */
    private double sightOut(int o, double x, double y, double z) {
        double ax = num[o + 8] - camX, ay = num[o + 9] - camY, az = num[o + 10] - camZ;
        double len2 = ax * ax + ay * ay + az * az;
        if (len2 < 1e-6) return Double.MAX_VALUE;
        double px = x - camX, py = y - camY, pz = z - camZ;
        double f = (px * ax + py * ay + pz * az) / len2;
        if (f <= 0 || f >= 1) return Double.MAX_VALUE;
        double dx = px - ax * f, dy = py - ay * f, dz = pz - az * f;
        double r = SIGHT_NEAR + (num[o + 11] - SIGHT_NEAR) * f;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) - r;
    }

    private static double sq(double v) {
        return v * v;
    }

    /**
     * About how far outside the outline a point (relative to the origin) lies, in blocks (0 or less inside): exact for
     * circles, rings, lines and squares, near enough for a cone (its sides by their angle at that distance).
     */
    static double outside(Telegraph.Shape s, double dx, double dz, double cos, double sin, double size, double length) {
        double side = dx * cos + dz * sin, ahead = -dx * sin + dz * cos; // as Telegraph.contains
        double d = Math.sqrt(dx * dx + dz * dz);
        return switch (s) {
            case CIRCLE -> d - size;
            case RING -> Math.max(d - size, length - d);
            case LINE -> Math.max(Math.abs(side) - size, Math.max(-ahead, ahead - length));
            case SQUARE -> Math.max(Math.abs(side), Math.abs(ahead)) - size;
            case CONE -> {
                double half = Math.toRadians(size), ang = Math.atan2(Math.abs(side), ahead);
                double off = ang > half ? d * Math.sin(Math.min(Math.PI / 2, ang - half)) : 0;
                yield Math.max(d - length, off);
            }
        };
    }
}
