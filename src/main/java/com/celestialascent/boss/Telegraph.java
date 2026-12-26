package com.celestialascent.boss;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where an attack lands: an immutable shape on the ground. The same value draws the warning zone players read
 * ({@link CelestialBoss#telegraph}, {@link com.celestialascent.core.Fx#warn}) and answers the attack's hit test
 * ({@link #contains}), so what is shown and what hits always agree:
 * <pre>{@code
 * Telegraph t = Telegraph.circle(ground(x, z, getY()), 4);
 * telegraph(t);                                        // in onStart or onTick: full on the impact tick
 * ... onImpact: if (t.contains(e.position())) hitTarget(e, 9);
 * }</pre>
 * {@code size} is always a half measure, like a hit check: a radius, a half side, a half width or a half angle.
 * There is no delay property (spec 1.2's "optional delay"): a telegraph that should appear later is spawned later,
 * with {@link com.celestialascent.core.Scheduler#later}.
 */
public final class Telegraph {
    /** Outline of a zone in zone space, where +z is its direction (see the factories for what size and length are). */
    public enum Shape { CIRCLE, RING, LINE, CONE, SQUARE }

    /**
     * How far below the zone the drawn zone follows the ground (client carpet, {@link ZoneGround}) and a point still
     * counts as inside ({@link #contains}): the shown area and the hit area agree.
     */
    public static final double HEIGHT_RANGE = 3;
    /**
     * How far above the zone a point still counts as inside: the highest step the drawn zone climbs onto
     * ({@link ZoneGround#MAX_STEP}) plus half a block. Anyone higher, on a 3-high pillar say, is neither shown the zone
     * nor hit by it; the boss AI's anti-pillar rules deal with that.
     */
    public static final double REACH_UP = ZoneGround.MAX_STEP + 0.5;
    /** Farthest a zone may reach from its origin, in blocks. */
    public static final float MAX_REACH = 64;
    /** Shortest line or cone a zone draws, and the narrowest ring band, when it fixes bad values. */
    static final float MIN_LENGTH = 0.1f, MIN_RING_WIDTH = 0.05f;

    private final Shape shape;
    private final Vec3 origin;
    /** Degrees like an entity's yaw (0 = +z); NaN for a line or cone built without a horizontal direction. */
    private final float yaw;
    private final float size;
    private final float length;
    private final boolean steady;
    /** A steady zone drawn without fades (implies steady). */
    private final boolean moving;
    /** Drawn over the gaps in the ground too ({@link #throughGaps()}). */
    private final boolean throughGaps;

    Telegraph(Shape shape, Vec3 origin, float yaw, float size, float length, boolean steady) {
        this(shape, origin, yaw, size, length, steady, false);
    }

    Telegraph(Shape shape, Vec3 origin, float yaw, float size, float length, boolean steady, boolean moving) {
        this(shape, origin, yaw, size, length, steady, moving, false);
    }

    Telegraph(Shape shape, Vec3 origin, float yaw, float size, float length, boolean steady, boolean moving, boolean throughGaps) {
        this.shape = shape;
        this.origin = origin;
        this.yaw = yaw;
        this.size = size;
        this.length = length;
        this.steady = steady || moving;
        this.moving = moving;
        this.throughGaps = throughGaps;
    }

    /** A disc of radius {@code radius} around {@code center}. */
    public static Telegraph circle(Vec3 center, double radius) {
        return new Telegraph(Shape.CIRCLE, center, 0, (float) radius, 0, false);
    }

    /** A band from {@code inner} to {@code outer} around {@code center}; the hole inside {@code inner} is safe. */
    public static Telegraph ring(Vec3 center, double inner, double outer) {
        return new Telegraph(Shape.RING, center, 0, (float) outer, (float) inner, false);
    }

    /** A strip from {@code from} to {@code to} (its horizontal length), {@code halfWidth} wide on each side. */
    public static Telegraph line(Vec3 from, Vec3 to, double halfWidth) {
        Vec3 d = to.subtract(from);
        return new Telegraph(Shape.LINE, from, yawOf(d), (float) halfWidth, (float) d.horizontalDistance(), false);
    }

    /** A wedge from its {@code apex} along {@code dir}, {@code reach} long, opening {@code halfAngleDeg} to each side. */
    public static Telegraph cone(Vec3 apex, Vec3 dir, double halfAngleDeg, double reach) {
        return new Telegraph(Shape.CONE, apex, yawOf(dir), (float) halfAngleDeg, (float) reach, false);
    }

    /** A square of half side {@code half} around {@code center}, turned to {@code dir} (null: not turned). */
    public static Telegraph square(Vec3 center, Vec3 dir, double half) {
        float yaw = yawOf(dir);
        return new Telegraph(Shape.SQUARE, center, Float.isNaN(yaw) ? 0 : yaw, (float) half, 0, false);
    }

    /**
     * The same area as a lingering hazard (lava pool, static field): the zone shows the whole area at once, with no
     * fill and no flash, until its life ends or its owner discards it. It fades in over its first 3 ticks and out over
     * its last 5, so a zone living only a few ticks never shows at full strength: a sweep wants {@link #moving()}.
     * Called on a moving telegraph it makes a plain steady one (the last of steady() and moving() wins).
     */
    public Telegraph steady() {
        return new Telegraph(shape, origin, yaw, size, length, true, false, throughGaps);
    }

    /**
     * The same area as one step of a sweep (a wall closing in, a ring or a wave rolling across the arena): a steady
     * zone drawn at full strength from its first tick to its last, without fading in or out, re-made every few ticks
     * where the sweep is then. It is steady in every other way ({@link #isSteady()}: no fill, no crest, no end pulse,
     * owned like a steady zone). When a newer moving zone of the same shape and colour nearby, made in this one's last
     * tick or later, appears, the client draws only the newer one (WarningZone#takesOverFrom), so steps that overlap by a
     * tick never show twice and never leave a gap. Pattern: re-make every {@code n} ticks with a life of {@code n + 1}
     * ({@code telegraph(t.moving(), color, n + 1)} on every {@code n}th tick). Not {@code n}: the old step then goes on
     * the tick the new one comes, and made from a later() (after the zones' own tick) the client can miss a frame
     * between them; not more: the extra ticks show both. Called on a steady telegraph it makes it moving (the last wins).
     */
    public Telegraph moving() {
        return new Telegraph(shape, origin, yaw, size, length, true, true, throughGaps);
    }

    /**
     * The same area drawn over the gaps in the ground too: where a column of the zone has no ground within its reach
     * below ({@link #HEIGHT_RANGE}; a gap between floating islands), the client draws that part flat at the zone's own
     * height instead of leaving it out, so a player in the gap or under the ground's edge sees the warning from below
     * (WarningZone#isThroughGaps). For the zone of a hit whose column reaches deeper than the zone's usual reach (the
     * First Ascendant's over his islands). Its area, its hit test and every other way it is drawn stay as they are.
     */
    public Telegraph throughGaps() {
        return new Telegraph(shape, origin, yaw, size, length, steady, moving, true);
    }

    /**
     * The area within about {@code reach} blocks of this one (what a burst of it hits), same steadiness (moving too): a
     * circle or a square grows by reach, a ring by reach on both sides, a cone reaches farther. A line grows by reach on
     * each side but only by half of it past its ends, so its corners stay near the reach (about 1.1 times it) instead of
     * 1.4 times: a rectangle stands in for the round-ended shape, slightly short at the very ends. Drawn over the gaps
     * if this one is.
     */
    public Telegraph grown(double reach) {
        float r = (float) reach;
        return switch (shape) {
            case CIRCLE, SQUARE -> new Telegraph(shape, origin, yaw, size + r, length, steady, moving, throughGaps);
            case RING -> new Telegraph(shape, origin, yaw, size + r, Math.max(0, length - r), steady, moving, throughGaps);
            case CONE -> new Telegraph(shape, origin, yaw, size, length + r, steady, moving, throughGaps);
            case LINE -> {
                double a = Math.toRadians(Float.isNaN(yaw) ? 0 : yaw);
                Vec3 back = new Vec3(Math.sin(a), 0, -Math.cos(a)).scale(r / 2); // yaw 0 faces +z, as an entity's
                yield new Telegraph(shape, origin.add(back), yaw, size + r, length + r, steady, moving, throughGaps);
            }
        };
    }

    /** The same shape turned to {@code yawDeg} (CelestialBoss#telegraph uses the boss's facing for a missing direction). */
    public Telegraph facing(float yawDeg) {
        return new Telegraph(shape, origin, yawDeg, size, length, steady, moving, throughGaps);
    }

    /** Yaw in degrees of a direction's horizontal part, like an entity's (0 = +z, -90 = +x); NaN if it has none. */
    public static float yawOf(Vec3 dir) {
        if (dir == null || dir.horizontalDistanceSqr() < 1e-8) return Float.NaN;
        return (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)) + 0f; // + 0f: south is 0, not -0
    }

    public Shape shape() { return shape; }
    public Vec3 origin() { return origin; }
    public float yaw() { return yaw; }
    public float size() { return size; }
    public float length() { return length; }
    public boolean isSteady() { return steady; }
    /** One step of a sweep ({@link #moving()}): steady, at full strength from its first tick to its last. */
    public boolean isMoving() { return moving; }
    /** Drawn over the gaps in the ground too ({@link #throughGaps()}). */
    public boolean isThroughGaps() { return throughGaps; }

    /** A line or cone that was given no horizontal direction: it cannot be drawn or hit-tested as meant. */
    public boolean needsDirection() {
        return Float.isNaN(yaw) && (shape == Shape.LINE || shape == Shape.CONE);
    }

    /**
     * Whether a point lies in the zone: inside the outline (edges count), at most {@link #REACH_UP} above it and
     * {@link #HEIGHT_RANGE} below it, the heights the drawn zone covers. A line or cone without a direction answers as
     * if facing +z.
     */
    public boolean contains(Vec3 p) {
        double dy = p.y - origin.y;
        if (dy > REACH_UP || dy < -HEIGHT_RANGE) return false;
        double dx = p.x - origin.x, dz = p.z - origin.z;
        double d2 = dx * dx + dz * dz;
        double a = Math.toRadians(Float.isNaN(yaw) ? 0 : yaw), cos = Math.cos(a), sin = Math.sin(a);
        double side = dx * cos + dz * sin, ahead = -dx * sin + dz * cos; // zone space: x across, z along the direction
        double eps = 1e-6;
        return switch (shape) {
            case CIRCLE -> d2 <= sq(size) + eps;
            case RING -> d2 >= sq(length) - eps && d2 <= sq(size) + eps;
            case LINE -> ahead >= -eps && ahead <= length + eps && Math.abs(side) <= size + eps;
            case CONE -> d2 <= sq(length) + eps && (d2 < eps || ahead >= Math.sqrt(d2) * Math.cos(Math.toRadians(size)) - eps);
            case SQUARE -> Math.abs(side) <= size + eps && Math.abs(ahead) <= size + eps;
        };
    }

    /**
     * Whether a point lies over or under the zone: inside the outline ({@link #contains}'s), whatever its height. No hit
     * test of the zone's own: a player's dodge asks it (CelestialBoss#zoneCovers), as a blow may strike the zone's whole
     * column.
     */
    public boolean containsFlat(Vec3 p) {
        return contains(new Vec3(p.x, origin.y, p.z));
    }

    private static double sq(double v) {
        return v * v;
    }

    /**
     * The outline's horizontal bounding box in world coordinates, turned with the zone: {minX, minZ, maxX, maxZ}. A
     * 64-block line gets a box along it, not a 128-block square.
     */
    public double[] bounds() {
        double a = Math.toRadians(Float.isNaN(yaw) ? 0 : yaw), cos = Math.cos(a), sin = Math.sin(a);
        double[] b = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        switch (shape) {
            case CIRCLE, RING -> {
                return new double[]{origin.x - size, origin.z - size, origin.x + size, origin.z + size};
            }
            case SQUARE -> {
                for (int i = 0; i < 4; i++) include(b, cos, sin, (i & 1) == 0 ? -size : size, (i & 2) == 0 ? -size : size);
            }
            case LINE -> {
                for (int i = 0; i < 4; i++) include(b, cos, sin, (i & 1) == 0 ? -size : size, (i & 2) == 0 ? 0 : length);
            }
            case CONE -> {
                include(b, cos, sin, 0, 0);
                double half = Math.toRadians(size);
                int n = Math.max(2, (int) Math.ceil(2 * half / Math.toRadians(10)));
                for (int i = 0; i <= n; i++) {
                    double t = -half + 2 * half * i / n;
                    include(b, cos, sin, Math.sin(t) * length, Math.cos(t) * length);
                }
                // The arc between samples bulges outward by at most length * (1 - cos(step / 2)).
                double bulge = length * (1 - Math.cos(half / n));
                b[0] -= bulge;
                b[1] -= bulge;
                b[2] += bulge;
                b[3] += bulge;
            }
        }
        return new double[]{origin.x + b[0], origin.z + b[1], origin.x + b[2], origin.z + b[3]};
    }

    /** Grows box b (relative to the origin) by zone-space point (x, z) turned into world axes. */
    private static void include(double[] b, double cos, double sin, double x, double z) {
        double wx = x * cos - z * sin, wz = x * sin + z * cos;
        b[0] = Math.min(b[0], wx);
        b[1] = Math.min(b[1], wz);
        b[2] = Math.max(b[2], wx);
        b[3] = Math.max(b[3], wz);
    }

    /** Farthest horizontal distance of the outline from the origin, in blocks. */
    public float reach() {
        return reach(shape, size, length);
    }

    static float reach(Shape shape, float size, float length) {
        return switch (shape) {
            case CIRCLE, RING -> size;
            case SQUARE -> size * Mth.SQRT_OF_TWO;
            case LINE -> (float) Math.hypot(length, size);
            case CONE -> length;
        };
    }

    /**
     * What makes this zone impossible to show for {@code life} ticks, or null if nothing does: life under 1 tick,
     * values that are not finite, no size, a line or cone shorter than {@value #MIN_LENGTH}, a cone wider than 90
     * degrees, a ring without width, a reach beyond {@value #MAX_REACH} blocks.
     */
    public String problem(int life) {
        if (life < 1) return "life must be at least 1 tick";
        if (!isFinite()) return "position, size and length must be finite numbers";
        if (!(size > 0)) return "size must be positive";
        if (reach() > MAX_REACH) return "it reaches " + reach() + " blocks, more than " + MAX_REACH;
        return switch (shape) {
            case LINE -> length >= MIN_LENGTH ? null : "a line needs a length of at least " + MIN_LENGTH;
            case CONE -> length < MIN_LENGTH ? "a cone needs a reach of at least " + MIN_LENGTH
                    : size > 90 ? "a cone's half angle is at most 90 degrees" : null;
            case RING -> length >= 0 && length <= Math.max(0, size - MIN_RING_WIDTH) ? null
                    : "a ring's inner radius lies in [0, size - " + MIN_RING_WIDTH + "]";
            default -> null;
        };
    }

    /** Origin, size and length are finite numbers (a missing direction, NaN yaw, is allowed: see needsDirection). */
    public boolean isFinite() {
        return Double.isFinite(origin.x) && Double.isFinite(origin.y) && Double.isFinite(origin.z) && Float.isFinite(size)
                && Float.isFinite(length) && !Float.isInfinite(yaw);
    }

    /**
     * The nearest zone that can be shown (what a production server draws instead of crashing on a bad one): lines and
     * cones at least {@value #MIN_LENGTH} long, cones at most 90 degrees, the ring's inner radius in
     * [0, size - {@value #MIN_RING_WIDTH}], shrunk to reach at most {@value #MAX_REACH} blocks. A zone without size or
     * with values that are not finite cannot be fixed (check {@code size() > 0 && isFinite()}).
     */
    public Telegraph sanitized() {
        float len = length, sz = size;
        if (shape == Shape.CONE) sz = Math.min(90, sz);
        float reach = reach(shape, sz, len);
        if (reach > MAX_REACH) { // shrink first, so the clamps below still hold afterwards
            float k = MAX_REACH / reach * 0.99f;
            if (shape == Shape.CONE) len *= k;
            else {
                sz *= k;
                len *= k;
            }
        }
        switch (shape) {
            case LINE, CONE -> len = Math.max(MIN_LENGTH, len);
            case RING -> len = Mth.clamp(len, 0, Math.max(0, sz - MIN_RING_WIDTH));
            default -> {}
        }
        return new Telegraph(shape, origin, yaw, sz, len, steady, moving, throughGaps);
    }

    @Override
    public String toString() {
        return shape + (moving ? " (moving)" : steady ? " (steady)" : "") + (throughGaps ? " (through gaps)" : "") + " at " + origin
                + " yaw " + yaw + " size " + size + " length " + length;
    }
}
