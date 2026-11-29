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
 * bright. Version independent (an {@link FxBackend}); render thread only.
 */
final class BoltPainter {
    /** A bolt's glow when its spec gives no colour: Storm white-blue. */
    static final int DEFAULT_GLOW = 0x9FC4FF;

    private float[] pts = new float[3 * 300];
    private float[] widths = new float[300];

    /** The lines of the stroke last drawn for an effect, kept in its cache entry. */
    static final class Cached {
        int strike = -1, depth = -1, branches = -1;
        float[][] lines;
        int flashed = -1;
    }

    /**
     * Draws one bolt or arc {@code t} ticks after its start. Returns the stroke drawn (for the sky flash hook), or -1
     * when it is dark now.
     */
    int paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, Cached cache, double cx, double cy, double cz) {
        double bright = Fx2Hits.boltBrightness(s, t) * fade;
        if (bright < 0.01) return -1;
        int strike = Fx2Hits.boltStrike(s, t);
        int depth = s.kind() == Kind.ARC ? Math.max(2, quality.boltDepth - 1) : quality.boltDepth;
        if (cache.lines == null || cache.strike != strike || cache.depth != depth || cache.branches != quality.branches) {
            cache.lines = Fx2Shapes.bolt(s, strike, depth, quality.branches);
            cache.strike = strike;
            cache.depth = depth;
            cache.branches = quality.branches;
        }
        Sprite white = be.sprite(FxRenderer.WHITE);
        int glowRgb = s.color() != 0 ? s.color() : DEFAULT_GLOW;
        float gr = ((glowRgb >> 16) & 255) / 255f, gg = ((glowRgb >> 8) & 255) / 255f, gb = (glowRgb & 255) / 255f;
        float b = (float) bright;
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
                pts[i * 3] = (float) (line[i * 3] + ox);
                pts[i * 3 + 1] = (float) (line[i * 3 + 1] + oy);
                pts[i * 3 + 2] = (float) (line[i * 3 + 2] + oz);
            }
            boolean branch = l > 0;
            float scale = branch ? 0.55f : 1f;
            // glow: wide, coloured, fading to nothing at its sides
            for (int i = 0; i < n; i++) widths[i] = s.width() * 0.5f * scale * taper(branch, i, n);
            be.beam(Layer.GLOW, pts, n, widths, SheetPainter.argb(0.55f * b, gr, gg, gb), SheetPainter.argb(0, gr, gg, gb), white,
                    FxBackend.FULL_BRIGHT);
            // a tighter inner glow, then the white-hot core
            for (int i = 0; i < n; i++) widths[i] = s.inner() * 1.6f * scale * taper(branch, i, n);
            be.beam(Layer.GLOW, pts, n, widths, SheetPainter.argb(0.7f * b, 0.6f + 0.4f * gr, 0.6f + 0.4f * gg, 0.6f + 0.4f * gb),
                    SheetPainter.argb(0, gr, gg, gb), white, FxBackend.FULL_BRIGHT);
            for (int i = 0; i < n; i++) widths[i] = s.inner() * 0.5f * scale * taper(branch, i, n);
            be.beam(Layer.GLOW, pts, n, widths, SheetPainter.argb(b, 1, 1, 1), SheetPainter.argb(b * 0.8f, 1, 1, 1), white,
                    FxBackend.FULL_BRIGHT);
            be.beam(Layer.DEPTH, pts, n, widths, SheetPainter.argb(b, 1, 1, 1), SheetPainter.argb(b, 1, 1, 1), white,
                    FxBackend.FULL_BRIGHT); // the core keeps clouds and rain behind it
        }
        // where it strikes (a bolt) or both ends (an arc): a soft glow
        float[] main = cache.lines[0];
        int last = main.length / 3 - 1;
        glow(be, white, main[last * 3] + ox, main[last * 3 + 1] + oy, main[last * 3 + 2] + oz,
                s.width() * (s.kind() == Kind.BOLT ? 3.2f : 1.4f), 0.5f * b, gr, gg, gb);
        if (s.kind() == Kind.ARC) glow(be, white, main[0] + ox, main[1] + oy, main[2] + oz, s.width() * 1.4f, 0.5f * b, gr, gg, gb);
        return strike;
    }

    /** Branches thin out toward their tips; the main channel keeps its width. */
    private static float taper(boolean branch, int i, int n) {
        return branch ? 1 - 0.75f * i / (n - 1f) : 1;
    }

    /** A camera-facing disc of glow at a point: bright centre, nothing at its rim (eight wedges). */
    private static void glow(FxBackend be, Sprite white, double x, double y, double z, float radius, float alpha, float r, float g, float b) {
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
        float[] q = new float[20];
        int[] c = {centre, rim, rim, centre};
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

    /** Vertices of a bolt at a quality, for the frame's budget. */
    static int estimate(Spec s, FxQuality quality) {
        int lines = 1 + (s.kind() == Kind.BOLT ? Math.min(Fx2Shapes.boltBranches(s), quality.branches) : 0);
        return lines * (1 << quality.boltDepth) * 4 * 6 + 64;
    }
}
