package com.celestialascent.client.fx;

import com.celestialascent.boss.Telegraph;

import java.util.Arrays;

/**
 * Where volumes thin out so warning zones stay readable: the footprints of the zones in view (their shape, plus a
 * margin), as plain numbers so the painters stay free of game state and testable. Inside a footprint grown by
 * {@link #MARGIN} a flake keeps a quarter of its chance ({@link #INSIDE}); within another block outside that, half way.
 * The renderer fills it once per client tick from the zones near the camera.
 */
public final class FxThin {
    /** Blocks past a zone's outline where its flakes are thinned the most. */
    public static final double MARGIN = 1;
    /** The share of flakes kept inside a zone's footprint. */
    public static final double INSIDE = 0.25;
    /** Above a zone's origin up to this many blocks (and as far below) flakes are thinned: its column, not the sky. */
    static final double REACH_UP = 12, REACH_DOWN = 3;

    private int n;
    private Telegraph.Shape[] shape = new Telegraph.Shape[8];
    private double[] num = new double[8 * 9];

    public void clear() {
        n = 0;
    }

    public boolean isEmpty() {
        return n == 0;
    }

    /** Adds a zone: its shape, origin, yaw (degrees; NaN as +z), size and length as {@link Telegraph} has them. */
    public void add(Telegraph.Shape s, double ox, double oy, double oz, float yaw, double size, double length) {
        if (n == shape.length) {
            shape = Arrays.copyOf(shape, n * 2);
            num = Arrays.copyOf(num, n * 2 * 9);
        }
        double a = Math.toRadians(Float.isNaN(yaw) ? 0 : yaw);
        double reach = (s == Telegraph.Shape.LINE || s == Telegraph.Shape.CONE ? length + size : size) + MARGIN + 1;
        shape[n] = s;
        int o = n * 9;
        num[o] = ox;
        num[o + 1] = oy;
        num[o + 2] = oz;
        num[o + 3] = Math.cos(a);
        num[o + 4] = Math.sin(a);
        num[o + 5] = size;
        num[o + 6] = length;
        num[o + 7] = reach;
        num[o + 8] = 0;
        n++;
    }

    /** Whether any zone's footprint (with its margins) may reach into the horizontal box: a cell's quick test. */
    public boolean touches(double minX, double minZ, double maxX, double maxZ) {
        for (int i = 0; i < n; i++) {
            int o = i * 9;
            double r = num[o + 7];
            if (num[o] + r >= minX && num[o] - r <= maxX && num[o + 2] + r >= minZ && num[o + 2] - r <= maxZ) return true;
        }
        return false;
    }

    /** The share of its chance a flake at (x, y, z) keeps: {@link #INSIDE} in a zone's footprint, 1 well outside them all. */
    public double factor(double x, double y, double z) {
        double best = 1;
        for (int i = 0; i < n && best > INSIDE; i++) {
            int o = i * 9;
            double dy = y - num[o + 1];
            if (dy > REACH_UP || dy < -REACH_DOWN) continue;
            double out = outside(shape[i], x - num[o], z - num[o + 2], num[o + 3], num[o + 4], num[o + 5], num[o + 6]);
            if (out <= MARGIN) best = INSIDE;
            else if (out <= MARGIN + 1) best = Math.min(best, INSIDE + (1 - INSIDE) * (out - MARGIN));
        }
        return best;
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
