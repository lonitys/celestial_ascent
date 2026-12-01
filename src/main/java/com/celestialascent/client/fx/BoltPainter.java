package com.celestialascent.client.fx;

import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxBackend.Sprite;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;

/**
 * Draws bolts and arcs from {@link Fx2Shapes#bolt}: each line a camera-facing ribbon, a wide coloured glow fading to its
 * edges around a thin white-hot core, branches thinner and tapering, a soft glow where a bolt strikes. Additive and full
 * bright (behind a nearer sheet it is hidden by the sheet's depth); the core's depth goes in after all glow, so clouds and
 * rain stay behind it. A silhouette ({@link FxForm#SILHOUETTE}) draws the main channel only, its glow and core. Version
 * independent (an {@link FxBackend}); one instance per thread.
 */
final class BoltPainter {
    /** A bolt's glow when its spec gives no colour: Storm white-blue. */
    static final int DEFAULT_GLOW = 0x9FC4FF;
    /**
     * How bright the sky is this frame (0 night .. 1 full day; set through {@link FxPainters#daylight}, the one daylight
     * every painter shares): additive glow vanishes against a bright sky, so by day a bolt gets a wider glow and a dark
     * rim round its core (drawn blended, not added; a deep shade of the bolt's own colour), and a white core reads on it.
     * 0 (the night look, and the server-side tests' default) draws no rim.
     */
    float daylight;
    /**
     * The day's dark rim: how much wider than the core it is, and how deep its shade of the bolt's colour is (each channel
     * {@code RIM_SHADE} times its square, the brightest channel taken as 1: the Storm's white-blue gives a deep storm blue,
     * about 0.09, 0.14, 0.24; the Sentinel's violet a deep violet; the Seraph's gold a dark amber).
     */
    private static final float RIM_WIDTH = 2.6f, RIM_SHADE = 0.24f;

    private float[] pts = new float[3 * 300];
    private float[] widths = new float[300];
    private final float[] q = new float[20];
    private final int[] c = new int[4];

    /**
     * The lines of the stroke last drawn for an effect, kept in its cache entry, and the effect's {@code to - from} they
     * were made for (a re-aimed arc is drawn with them turned and stretched onto its ends now: {@link #onto}).
     */
    static final class Cached {
        int strike = -1, depth = -1, branches = -1;
        float[][] lines;
        int flashed = -1;
        double dx, dy, dz;
    }

    /**
     * The turn and stretch taking the stroke's lines from the ends they were made for onto the ends now (row-major 3x3,
     * relative to {@code from}): the identity while the ends keep their offset, so a re-aimed arc (a drone's tether, a
     * chain) follows and eases with its ends and keeps its crackle until its next stroke.
     */
    private final double[] onto = new double[9];

    /** {@link #onto} for a stroke made for {@code (ax, ay, az)} drawn between ends {@code (bx, by, bz)} apart; false: the identity. */
    private boolean onto(double ax, double ay, double az, double bx, double by, double bz) {
        double la = Math.sqrt(ax * ax + ay * ay + az * az), lb = Math.sqrt(bx * bx + by * by + bz * bz);
        if (la < 1e-6 || lb < 1e-6 || (Math.abs(ax - bx) < 1e-5 && Math.abs(ay - by) < 1e-5 && Math.abs(az - bz) < 1e-5)) return false;
        double k = lb / la;
        ax /= la;
        ay /= la;
        az /= la;
        bx /= lb;
        by /= lb;
        bz /= lb;
        double c = ax * bx + ay * by + az * bz;
        double vx = ay * bz - az * by, vy = az * bx - ax * bz, vz = ax * by - ay * bx;
        if (c < -1 + 1e-6) { // turned right round: half a turn about an axis across it
            double px = Math.abs(ax) < 0.9 ? 1 : 0, py = Math.abs(ax) < 0.9 ? 0 : 1;
            double qx = py * az, qy = -px * az, qz = px * ay - py * ax, ql = Math.sqrt(qx * qx + qy * qy + qz * qz);
            qx /= ql;
            qy /= ql;
            qz /= ql;
            double[] r = {2 * qx * qx - 1, 2 * qx * qy, 2 * qx * qz, 2 * qy * qx, 2 * qy * qy - 1, 2 * qy * qz, 2 * qz * qx, 2 * qz * qy, 2 * qz * qz - 1};
            for (int i = 0; i < 9; i++) onto[i] = r[i] * k;
            return true;
        }
        double f = 1 / (1 + c); // Rodrigues: I + [v] + [v]^2 / (1 + c)
        onto[0] = k * (1 + f * (-vy * vy - vz * vz));
        onto[1] = k * (-vz + f * vx * vy);
        onto[2] = k * (vy + f * vx * vz);
        onto[3] = k * (vz + f * vx * vy);
        onto[4] = k * (1 + f * (-vx * vx - vz * vz));
        onto[5] = k * (-vx + f * vy * vz);
        onto[6] = k * (-vy + f * vx * vz);
        onto[7] = k * (vx + f * vy * vz);
        onto[8] = k * (1 + f * (-vx * vx - vy * vy));
        return true;
    }

    /**
     * Draws one bolt or arc {@code t} ticks after its start. Returns the stroke drawn (for the sky flash hook), or -1
     * when it is dark now.
     */
    int paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, Cached cache, double cx, double cy,
              double cz) {
        double bright = Fx2Hits.boltBrightness(s, t) * fade;
        if (bright < 0.01) return -1;
        int strike = Fx2Hits.boltStrike(s, t);
        int depth = depth(s, quality);
        boolean sil = form == FxForm.SILHOUETTE;
        int branches = sil ? 0 : quality.branches;
        double dx = s.to().x - s.from().x, dy = s.to().y - s.from().y, dz = s.to().z - s.from().z;
        if (cache.lines == null || cache.strike != strike || cache.depth != depth || cache.branches != branches) {
            cache.lines = Fx2Shapes.bolt(s, strike, depth, branches);
            cache.strike = strike;
            cache.depth = depth;
            cache.branches = branches;
            cache.dx = dx;
            cache.dy = dy;
            cache.dz = dz;
        }
        boolean turn = onto(cache.dx, cache.dy, cache.dz, dx, dy, dz);
        Sprite white = be.sprite(FxSprites.WHITE);
        int glowRgb = s.color() != 0 ? s.color() : DEFAULT_GLOW;
        float gr = ((glowRgb >> 16) & 255) / 255f, gg = ((glowRgb >> 8) & 255) / 255f, gb = (glowRgb & 255) / 255f;
        float b = (float) bright;
        float day = sil ? 0 : Math.max(0, Math.min(1, daylight));
        float top = Math.max(1e-3f, Math.max(gr, Math.max(gg, gb)));
        float rr = RIM_SHADE * (gr / top) * (gr / top), rg = RIM_SHADE * (gg / top) * (gg / top), rb = RIM_SHADE * (gb / top) * (gb / top);
        double ox = s.from().x - cx, oy = s.from().y - cy, oz = s.from().z - cz; // the lines are relative to from
        for (int l = 0; l < cache.lines.length; l++) {
            float[] line = cache.lines[l];
            int n = line.length / 3;
            if (n < 2) continue;
            if (pts.length < n * 3) {
                pts = new float[n * 3];
                widths = new float[n];
            }
            for (int i = 0; i < n; i++) {
                double x = line[i * 3], y = line[i * 3 + 1], z = line[i * 3 + 2];
                if (turn) {
                    double tx = onto[0] * x + onto[1] * y + onto[2] * z, ty = onto[3] * x + onto[4] * y + onto[5] * z;
                    z = onto[6] * x + onto[7] * y + onto[8] * z;
                    x = tx;
                    y = ty;
                }
                pts[i * 3] = (float) (x + ox);
                pts[i * 3 + 1] = (float) (y + oy);
                pts[i * 3 + 2] = (float) (z + oz);
            }
            boolean branch = l > 0;
            float scale = branch ? 0.55f : 1f;
            // glow: wide, coloured, fading to nothing at its sides
            for (int i = 0; i < n; i++) widths[i] = s.width() * 0.5f * (1 + 0.7f * day) * scale * taper(branch, i, n);
            be.beam(Layer.GLOW, pts, n, widths, SheetPainter.argb((0.55f + 0.3f * day) * b, gr, gg, gb), SheetPainter.argb(0, gr, gg, gb),
                    white, FxBackend.FULL_BRIGHT);
            if (day > 0.02f) { // by day: a dark rim of its own colour round the core, blended (the white core is added on it)
                for (int i = 0; i < n; i++) widths[i] = s.inner() * 0.5f * RIM_WIDTH * scale * taper(branch, i, n);
                be.beam(Layer.SHEET, pts, n, widths, SheetPainter.argb(0.75f * day * b, rr, rg, rb),
                        SheetPainter.argb(0.75f * day * b, rr, rg, rb), white, FxBackend.FULL_BRIGHT);
            }
            // a tighter inner glow, then the white-hot core
            if (!sil) {
                for (int i = 0; i < n; i++) widths[i] = s.inner() * 1.6f * scale * taper(branch, i, n);
                be.beam(Layer.GLOW, pts, n, widths, SheetPainter.argb(0.7f * b, 0.6f + 0.4f * gr, 0.6f + 0.4f * gg, 0.6f + 0.4f * gb),
                        SheetPainter.argb(0, gr, gg, gb), white, FxBackend.FULL_BRIGHT);
            }
            for (int i = 0; i < n; i++) widths[i] = s.inner() * 0.5f * scale * taper(branch, i, n);
            be.beam(Layer.GLOW, pts, n, widths, SheetPainter.argb(b, 1, 1, 1), SheetPainter.argb(b * 0.8f, 1, 1, 1), white,
                    FxBackend.FULL_BRIGHT);
            be.beam(Layer.CORE_DEPTH, pts, n, widths, SheetPainter.argb(b, 1, 1, 1), SheetPainter.argb(b, 1, 1, 1), white,
                    FxBackend.FULL_BRIGHT); // after all glow: clouds and rain stay behind the core
        }
        // where it strikes (a bolt) or both ends (an arc): a soft glow
        float[] main = cache.lines[0];
        int last = main.length / 3 - 1;
        double ex = main[last * 3], ey = main[last * 3 + 1], ez = main[last * 3 + 2], sx = main[0], sy = main[1], sz = main[2];
        if (turn) {
            double tx = onto[0] * ex + onto[1] * ey + onto[2] * ez, ty = onto[3] * ex + onto[4] * ey + onto[5] * ez;
            ez = onto[6] * ex + onto[7] * ey + onto[8] * ez;
            ex = tx;
            ey = ty;
            tx = onto[0] * sx + onto[1] * sy + onto[2] * sz;
            ty = onto[3] * sx + onto[4] * sy + onto[5] * sz;
            sz = onto[6] * sx + onto[7] * sy + onto[8] * sz;
            sx = tx;
            sy = ty;
        }
        glow(be, white, ex + ox, ey + oy, ez + oz, s.width() * (s.kind() == Kind.BOLT ? 3.2f : 1.4f), 0.5f * b, gr, gg, gb);
        if (s.kind() == Kind.ARC) glow(be, white, sx + ox, sy + oy, sz + oz, s.width() * 1.4f, 0.5f * b, gr, gg, gb);
        return strike;
    }

    /** Branches thin out toward their tips; the main channel keeps its width. */
    private static float taper(boolean branch, int i, int n) {
        return branch ? 1 - 0.75f * i / (n - 1f) : 1;
    }

    /** A camera-facing disc of glow at a point: bright centre, nothing at its rim (eight wedges). */
    private void glow(FxBackend be, Sprite white, double x, double y, double z, float radius, float alpha, float r, float g, float b) {
        float fx = (float) x, fy = (float) y, fz = (float) z;
        float l = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        if (l < 0.3f) return;
        float vx = fx / l, vy = fy / l, vz = fz / l;
        float rx = -vz, rz = vx, rl = (float) Math.sqrt(rx * rx + rz * rz);
        if (rl < 1e-4f) {
            rx = 1;
            rz = 0;
            rl = 1;
        }
        rx /= rl;
        rz /= rl;
        float ux = -rz * vy, uy = rz * vx - rx * vz, uz = rx * vy;
        float u = white.u(0.5f), v = white.v(0.5f);
        int centre = SheetPainter.argb(alpha, r * 0.5f + 0.5f, g * 0.5f + 0.5f, b * 0.5f + 0.5f), rim = SheetPainter.argb(0, r, g, b);
        c[0] = c[3] = centre;
        c[1] = c[2] = rim;
        for (int k = 0; k < 8; k++) {
            double a0 = k * Math.PI / 4, a1 = (k + 1) * Math.PI / 4;
            float c0 = (float) Math.cos(a0) * radius, s0 = (float) Math.sin(a0) * radius;
            float c1 = (float) Math.cos(a1) * radius, s1 = (float) Math.sin(a1) * radius;
            set(q, 0, fx, fy, fz, u, v);
            set(q, 1, fx + rx * c0 + ux * s0, fy + uy * s0, fz + rz * c0 + uz * s0, u, v);
            set(q, 2, fx + rx * c1 + ux * s1, fy + uy * s1, fz + rz * c1 + uz * s1, u, v);
            set(q, 3, fx, fy, fz, u, v);
            be.quad(Layer.GLOW, q, c, FxBackend.FULL_BRIGHT);
        }
    }

    private static void set(float[] q, int k, float x, float y, float z, float u, float v) {
        q[k * 5] = x;
        q[k * 5 + 1] = y;
        q[k * 5 + 2] = z;
        q[k * 5 + 3] = u;
        q[k * 5 + 4] = v;
    }

    /** The main channel's subdivision depth at a quality (an arc one less, at least 2); branches one less again. */
    private static int depth(Spec s, FxQuality quality) {
        return s.kind() == Kind.ARC ? Math.max(2, quality.boltDepth - 1) : quality.boltDepth;
    }

    /**
     * The most vertices a bolt or arc takes at a quality and form, for the frame's budget: per segment two quads per beam
     * (outer glow, the day's dark rim, inner glow, core, the core's depth; a silhouette neither rim nor inner glow), its
     * branches at one depth less, and
     * the glow discs (eight wedges) at its strike, or both ends of an arc.
     */
    static int estimate(Spec s, FxQuality quality, FxForm form) {
        boolean sil = form == FxForm.SILHOUETTE;
        int d = Math.max(1, Math.min(8, depth(s, quality)));
        int perSegment = (sil ? 3 : 5) * 2 * 4;
        int branches = sil || s.kind() != Kind.BOLT ? 0 : Math.min(Fx2Shapes.boltBranches(s), quality.branches);
        int discs = s.kind() == Kind.ARC ? 2 : 1;
        return ((1 << d) + branches * (1 << Math.max(1, d - 1))) * perSegment + discs * 8 * 4;
    }
}
