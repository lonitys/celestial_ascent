package com.celestialascent.client.fx;

import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxBackend.Sprite;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;

/**
 * Draws beams ({@link Fx2.Kind#BEAM}): from {@code from} to the head ({@link Fx2Hits#beamHead}) a wide soft halo and an
 * inner glow in the beam's colour, and a hot core whose energy texture ({@code fx_beam}) scrolls along it
 * ({@link FxBackend#texturedBeam}); its ends taper softly, a flare glows where it starts and a bigger one where it ends,
 * and {@link Fx2#PULSE} swells it. All additive in {@link Layer#GLOW}, depth tested: a nearer opaque sheet or a thick
 * wave hides what lies behind it, a thin film of water does not (water writes depth only where it is fairly opaque,
 * {@code SheetPainter}). The core's depth goes in after all glow ({@link Layer#CORE_DEPTH}), so the clouds and rain drawn
 * later stay behind it, as a bolt's. The flares are fans of vertex colour (smooth however big they are on screen). A void
 * ray has a dark core of void ({@link Layer#SHEET}) inside its violet glow. Version independent; one instance per thread.
 */
final class BeamPainter {
    /** Segments along a beam at each quality (more for the smooth taper and pulse along it). */
    private static final int[] SEGMENTS = {8, 14, 22, 32};

    private float[] pts = new float[3 * 128], widths = new float[128], vs = new float[128];
    private int[] centre = new int[128], edge = new int[128];
    private final float[] q = new float[20];
    private final int[] c = new int[4];

    /** Blocks per repeat of the core's texture along the beam. */
    private static double tile(Spec s) {
        return Math.max(1.5, 4 * Math.max(s.inner(), 0.05));
    }

    private static boolean dark(Spec s) {
        return s.material() == Fx2.Material.VOID;
    }

    /** How many points a beam's line takes: its segments plus a pair at every seam of the core's texture. */
    private static int points(Spec s, FxQuality quality, FxForm form) {
        int seg = form == FxForm.SILHOUETTE ? SEGMENTS[0] / 2 : SEGMENTS[quality.ordinal()];
        double len = s.from().distanceTo(s.to());
        return seg + 1 + 2 * ((int) Math.floor(len / tile(s)) + 2);
    }

    /** Wedges of a flare's fan, and of a big one's (smooth at its rim however big). */
    private static final int WEDGES = 8, BIG_WEDGES = 16;
    /** A flare bigger than this (blocks) gets {@link #BIG_WEDGES}. */
    private static final double BIG_FLARE = 2.1;
    /**
     * The flares' sizes: the start's {@link #START_FLARE} and the end's {@link #END_FLARE} times the beam's glow width (the
     * end's {@link #END_FLARE_GROWING} while the beam still shoots out), but never past what a {@link #FLARE_FREE}-wide beam
     * gets unless its core is big ({@link #FLARE_PER_CORE} times its core), and never past {@link #START_FLARE_MAX} /
     * {@link #END_FLARE_MAX}: a wide beam (a pillar of light) gets no wedge of flare over its foot and no cap the size of a
     * house over its top. Beams up to 0.8 wide are drawn exactly as before.
     */
    static final double START_FLARE = 1.3, END_FLARE = 2.3, END_FLARE_GROWING = 1.6, FLARE_FREE = 0.8, FLARE_PER_CORE = 4.5,
            START_FLARE_MAX = 1.8, END_FLARE_MAX = 2.4;

    /** The start flare's radius before its scale and swell. */
    static double startFlare(Spec s) {
        double cap = Math.min(START_FLARE_MAX, Math.max(FLARE_FREE * START_FLARE, s.inner() * FLARE_PER_CORE * 0.66));
        return Math.min(s.width() * START_FLARE, cap);
    }

    /** The end flare's radius before its scale and swell ({@code growing}: the beam still shoots out). */
    static double endFlare(Spec s, boolean growing) {
        double k = growing ? END_FLARE_GROWING : END_FLARE;
        return Math.min(s.width() * k, Math.min(END_FLARE_MAX, Math.max(FLARE_FREE * k, s.inner() * FLARE_PER_CORE)));
    }

    /** The wedges of a flare of this radius. */
    private static int wedges(double radius) {
        return radius > BIG_FLARE ? BIG_WEDGES : WEDGES;
    }

    /**
     * The most vertices a beam draws: per segment two quads for each of its ribbons (halo, inner glow, core and its depth;
     * a void ray's dark core too, a light beam's daylight ribbon; a silhouette no halo), and the two flares' fans.
     */
    static int estimate(Spec s, FxQuality quality, FxForm form) {
        boolean sil = form == FxForm.SILHOUETTE;
        int ribbons = (sil ? 3 : 4) + (dark(s) ? 1 : 0) + (dark(s) || sil ? 0 : 1);
        double swell = s.has(Fx2.PULSE) ? 1.12 : 1;
        return (points(s, quality, form) - 1) * 2 * 4 * ribbons
                + (wedges(startFlare(s) * swell) + wedges(endFlare(s, false) * swell)) * 4;
    }

    /** How bright the sky is this frame (0 night, 1 full day; {@code FxPainters#daylight}). */
    float daylight;

    /** Draws one beam {@code t} ticks into it, faded by {@code fade}, relative to the camera at {@code (cx, cy, cz)}. */
    void paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, double cx, double cy, double cz) {
        double scale = Fx2Hits.beamScale(s, t) * fade, reach = Fx2Hits.beamReach(s, t);
        if (scale < 0.005 || reach <= 0) return;
        boolean sil = form == FxForm.SILHOUETTE;
        double pulse = s.has(Fx2.PULSE) ? 0.5 + 0.5 * Math.sin(t * 0.9) : 0.5;
        double swell = s.has(Fx2.PULSE) ? 0.88 + 0.24 * pulse : 1, bright = s.has(Fx2.PULSE) ? 0.82 + 0.3 * pulse : 1;
        double ax = s.from().x, ay = s.from().y, az = s.from().z;
        double dx = (s.to().x - ax) * reach, dy = (s.to().y - ay) * reach, dz = (s.to().z - az) * reach;
        // the line relative to the camera, worked out in double: far out in the world an absolute float snaps to a grid
        double rx = ax - cx, ry = ay - cy, rz = az - cz;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz), full = s.from().distanceTo(s.to());
        if (len < 1e-4) return;
        int seg = sil ? SEGMENTS[0] / 2 : SEGMENTS[quality.ordinal()];
        int most = points(s, quality, form);
        if (pts.length < most * 3) {
            pts = new float[most * 3];
            widths = new float[most];
            vs = new float[most];
            centre = new int[most];
            edge = new int[most];
        }
        // the line: even segments, and two points at every seam of the scrolling texture (v 1 then v 0)
        double tileLen = tile(s), speed = s.material() == Fx2.Material.VOID ? -0.12 : 0.22; // repeats a tick
        double scroll = t * speed;
        int n = 0;
        double prevV = -1;
        for (int i = 0; i <= seg; i++) {
            double fr = (double) i / seg;
            double vRaw = fr * len / tileLen - scroll;
            if (i > 0) { // seams between the last point and this one
                double a0 = prevV, a1 = vRaw;
                for (double k = Math.floor(a0) + 1; k <= a1 && n + 2 < most; k++) {
                    double fk = (k + scroll) * tileLen / len;
                    n = point(n, rx, ry, rz, dx, dy, dz, fk, 1f);
                    n = point(n, rx, ry, rz, dx, dy, dz, fk, 0f);
                }
            }
            double v = vRaw - Math.floor(vRaw);
            if (i == seg && v == 0 && vRaw > 0) v = 1; // the end lands on a seam: keep it at the top of its repeat
            if (n < most) n = point(n, rx, ry, rz, dx, dy, dz, fr, (float) v);
            prevV = vRaw;
        }
        int rgb = s.color() != 0 ? s.color() : glowColor(s.material());
        float gr = ((rgb >> 16) & 255) / 255f, gg = ((rgb >> 8) & 255) / 255f, gb = (rgb & 255) / 255f;
        float b = (float) (scale * bright);
        Sprite white = be.sprite(FxSprites.WHITE), core = be.sprite(FxSprites.BEAM);
        // the halo: wide and faint
        if (!sil) {
            fill(n, len, full, s.width() * scale * swell, b * 0.32f, gr, gg, gb, 0f);
            ribbon(be, Layer.GLOW, n, white);
        }
        // by day a light beam lays a band of its colour under its glow (blended, not added: against a bright sky added light
        // barely shows), and its glow and core swell a little; at night nothing changes
        float day = dark(s) || sil ? 0 : daylight;
        if (day > 0.01f) {
            fill(n, len, full, s.width() * 0.5 * scale * swell, b * 0.62f * day, 0.55f * gr + 0.2f, 0.5f * gg + 0.12f, 0.45f * gb, 0.15f);
            ribbon(be, Layer.SHEET, n, white);
        }
        // the inner glow
        fill(n, len, full, s.width() * 0.45 * scale * swell * (1 + 0.25 * day), b * 0.6f * (1 + 0.5f * day), 0.4f + 0.6f * gr,
                0.4f + 0.6f * gg, 0.4f + 0.6f * gb, 0f);
        ribbon(be, Layer.GLOW, n, white);
        // a void ray's dark core, then the hot core scrolling
        if (dark(s)) {
            fill(n, len, full, s.inner() * 1.6 * scale, (float) (0.92 * scale), 0.03f, 0.01f, 0.05f, 0.92f);
            be.texturedBeam(Layer.SHEET, pts, n, widths, centre, edge, vs, be.sprite(FxSprites.VOID), FxBackend.FULL_BRIGHT);
            fill(n, len, full, s.inner() * 2.2 * scale, b * 0.9f, 0.62f + 0.38f * gr, 0.5f * gg, 0.62f + 0.38f * gb, 0.9f);
        } else {
            fill(n, len, full, s.inner() * 1.5 * scale * (1 + 0.4 * day), b, 1f, 0.97f + 0.03f * gg, 0.9f + 0.1f * gb, 1f);
        }
        be.texturedBeam(Layer.GLOW, pts, n, widths, centre, edge, vs, core, FxBackend.FULL_BRIGHT);
        // the core's depth, after all glow: the clouds and rain drawn after the effects stay behind it (as a bolt's)
        fill(n, len, full, s.inner() * 0.6 * scale, 1, 1, 1, 1, 1);
        be.texturedBeam(Layer.CORE_DEPTH, pts, n, widths, centre, edge, flatV(n), white, FxBackend.FULL_BRIGHT);
        // the flares: where it starts, and a bigger one where it has reached
        int fl = SheetPainter.argb(b * 0.7f, 0.5f + 0.5f * gr, 0.5f + 0.5f * gg, 0.5f + 0.5f * gb);
        int rim = SheetPainter.argb(0, gr, gg, gb);
        float sr = (float) (startFlare(s) * scale * swell);
        flare(be, white, pts[0], pts[1], pts[2], sr, fl, rim, wedges(sr));
        int last = (n - 1) * 3;
        float er = (float) (endFlare(s, reach < 1) * scale * swell);
        // toward the camera by half its radius, so a floor under it does not cut it in half
        float lx = pts[last], ly = pts[last + 1], lz = pts[last + 2], ll = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        float back = ll > er ? 0.5f * er / ll : 0;
        flare(be, white, lx * (1 - back), ly * (1 - back), lz * (1 - back), er, fl, rim, wedges(er));
    }

    /** The beam's own glow when its spec gives no colour: gold light, violet void, orange sun, pale cyan ice. */
    static int glowColor(Fx2.Material m) {
        return switch (m) {
            case LIGHT -> 0xFFB02E;
            case VOID -> 0xA64DFF;
            case LAVA -> 0xFF7A1F;
            case ICE -> 0x9FE4FF;
            case WATER -> 0x4FB4FF;
            case NEBULA -> 0xE07AFF;
            case CLOUD -> 0xB8C2CE;
            case FIRE -> 0xFF8A30;
        };
    }

    /** Point {@code f} of the way along the line from {@code (rx, ry, rz)} (its start relative to the camera, in double). */
    private int point(int n, double rx, double ry, double rz, double dx, double dy, double dz, double f, float v) {
        pts[n * 3] = (float) (rx + dx * f);
        pts[n * 3 + 1] = (float) (ry + dy * f);
        pts[n * 3 + 2] = (float) (rz + dz * f);
        vs[n] = v;
        return n + 1;
    }

    /**
     * Widths and colours along the line for one ribbon: {@code width} in the middle, tapering softly over its first
     * stretch and its last (at its head, into the flare), {@code alpha} along its middle fading to {@code edgeAlpha} times
     * that at its sides (each point's place along it worked out from its position).
     */
    private void fill(int n, double len, double full, double width, float alpha, float r, float g, float b, float edgeAlpha) {
        float x0 = pts[0], y0 = pts[1], z0 = pts[2];
        double in = Math.min(0.15, 1.5 / Math.max(len, 1e-3)), out = Math.min(0.12, 1.2 / Math.max(len, 1e-3));
        for (int i = 0; i < n; i++) {
            double ex = pts[i * 3] - x0, ey = pts[i * 3 + 1] - y0, ez = pts[i * 3 + 2] - z0;
            double f = Math.sqrt(ex * ex + ey * ey + ez * ez) / len;
            double taper = (0.25 + 0.75 * Fx2Shapes.smooth(0, in, f)) * (0.35 + 0.65 * Fx2Shapes.smooth(1, 1 - out, f));
            widths[i] = (float) (width * taper);
            float a = (float) (alpha * (0.4 + 0.6 * Fx2Shapes.smooth(0, in, f)) * (0.55 + 0.45 * Fx2Shapes.smooth(1, 1 - out, f)));
            centre[i] = SheetPainter.argb(a, r, g, b);
            edge[i] = SheetPainter.argb(a * edgeAlpha, r, g, b);
        }
    }

    /** A plain ribbon (one texel): colours by point, centre to edge. */
    private void ribbon(FxBackend be, Layer layer, int n, Sprite white) {
        be.texturedBeam(layer, pts, n, widths, centre, edge, flatV(n), white, FxBackend.FULL_BRIGHT);
    }

    private float[] flatTmp = new float[128];

    /** v 0.5 at every point (the plain ribbons have no texture along them). */
    private float[] flatV(int n) {
        if (flatTmp.length < n) flatTmp = new float[n];
        java.util.Arrays.fill(flatTmp, 0, n, 0.5f);
        return flatTmp;
    }

    /**
     * A soft glow facing the camera at a point (camera relative): a fan of {@code wedges} wedges, its colour falling from
     * {@code centre} to {@code rim} (one texel of white: no texture to show its pixels however close it is).
     */
    private void flare(FxBackend be, Sprite white, float x, float y, float z, float radius, int centre, int rim, int wedges) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        if (l < 0.3f || radius < 0.01f) return;
        float vx = x / l, vy = y / l, vz = z / l;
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
        c[0] = c[3] = centre;
        c[1] = c[2] = rim;
        for (int k = 0; k < wedges; k++) {
            double a0 = 2 * Math.PI * k / wedges, a1 = 2 * Math.PI * (k + 1) / wedges;
            float c0 = (float) Math.cos(a0) * radius, s0 = (float) Math.sin(a0) * radius;
            float c1 = (float) Math.cos(a1) * radius, s1 = (float) Math.sin(a1) * radius;
            set(0, x, y, z, u, v);
            set(1, x + rx * c0 + ux * s0, y + uy * s0, z + rz * c0 + uz * s0, u, v);
            set(2, x + rx * c1 + ux * s1, y + uy * s1, z + rz * c1 + uz * s1, u, v);
            set(3, x, y, z, u, v);
            be.quad(Layer.GLOW, q, c, FxBackend.FULL_BRIGHT);
        }
    }

    private void set(int k, float x, float y, float z, float u, float v) {
        q[k * 5] = x;
        q[k * 5 + 1] = y;
        q[k * 5 + 2] = z;
        q[k * 5 + 3] = u;
        q[k * 5 + 4] = v;
    }
}
