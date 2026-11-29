package com.celestialascent.client.fx;

import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxBackend.Sprite;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Shapes;

/**
 * Draws the sheets (wave, wall, funnel, tube, pool, dome) as deformable grids over the surfaces of {@link Fx2Shapes}:
 * the vanilla sprites tiled over them (the atlas animates them; the tiling scrolls with the flow), shaded by a fixed sky
 * light and a fresnel term, with a foam or glow band where the shape puts one, a pulsing glow on lava and sparkles on ice.
 *
 * <p>A sprite cannot repeat inside the atlas, so the grid gets an extra row or column wherever the tiling crosses a
 * sprite's edge: every cell then lies within one repeat and maps to a piece of the sprite. Version independent: it only
 * talks to an {@link FxBackend}. One instance, render thread only.
 */
final class SheetPainter {
    /** Most grid lines per axis, with the tiling's extra lines. */
    private static final int MAX = 200;
    /** Most tile crossings per axis: bigger sheets get bigger tiles. */
    private static final int MAX_TILES = 70;
    /** The light direction for shading (normalised in the static block). */
    private static final float LX, LY, LZ;

    static {
        float l = (float) Math.sqrt(0.3 * 0.3 + 1 + 0.45 * 0.45);
        LX = 0.3f / l;
        LY = 1 / l;
        LZ = 0.45f / l;
    }

    /** How one effect's material looks this frame. */
    static final class Mat {
        Sprite flow, still, band;
        float flowTile, stillTile;
        Layer bodyLayer, bandLayer;
        int tint, bandTint;
        float alpha, bandAlpha;
        boolean lit, bandLit, pulse, sparkle, fresnel;
        Sprite spark;
        /** Water's thickness: a dark untextured layer where it is deep (the vanilla texture alone is 70 % opaque). */
        Sprite deep;
        /** Whether the body writes depth (everything but faint glow). */
        boolean depth = true;
        /** Light: see-through face-on, glowing where seen edge-on (a radiant shell, not a solid one). */
        boolean rimGlow;
    }

    private final double[] us = new double[MAX], vs = new double[MAX], base = new double[MAX];
    private final float[] tu = new float[MAX], tv = new float[MAX], baseT = new float[MAX];
    private final float[] px = new float[MAX * MAX], py = new float[MAX * MAX], pz = new float[MAX * MAX];
    private final float[] body = new float[MAX * MAX], band = new float[MAX * MAX], deep = new float[MAX * MAX];
    private final float[] shade = new float[MAX * MAX], fres = new float[MAX * MAX];
    /** Per point, worked out once (each point is a corner of four cells): body, band, deep and glow colours. */
    private final int[] bodyCol = new int[MAX * MAX], bandCol = new int[MAX * MAX], deepCol = new int[MAX * MAX],
            glowCol = new int[MAX * MAX];
    private final double[] out = new double[Fx2Shapes.OUT];
    private final float[] q = new float[20];
    private final int[] col = new int[4];
    private int nu, nv;

    /** Rough vertex count of an effect at a quality, for the frame's budget. */
    int estimate(Spec s, FxQuality quality) {
        int total = 0;
        for (int part = 0; part < Fx2Shapes.parts(s); part++) {
            int[] r = resolution(s, part, quality);
            total += r[0] * r[1] * 4 * (s.material() == Fx2.Material.WATER ? 4 : 3);
        }
        return total + total / 3; // the tiling's extra lines
    }

    /** Grid lines along u and v before the tiling's extra ones. */
    private static int[] resolution(Spec s, int part, FxQuality quality) {
        double cell = quality.cell;
        double w = s.width(), h = s.height();
        return switch (s.kind()) {
            case WAVE -> new int[]{lines(2 * w, cell, 4),
                    part == Fx2Shapes.WAVE_BODY ? quality.rows : part == Fx2Shapes.WAVE_FACE ? Math.max(3, quality.rows / 2 + 1) : 3};
            case WALL -> new int[]{lines(Math.hypot(s.to().x - s.from().x, s.to().z - s.from().z), cell, 3), lines(h, cell, 3)};
            case FUNNEL -> new int[]{quality.around + 1, lines(s.from().distanceTo(s.to()), cell * 1.3, 4)};
            case TUBE -> new int[]{Math.max(6, quality.around * 2 / 3) + 1, lines(s.from().distanceTo(s.to()), cell, 3)};
            case POOL -> new int[]{lines(2 * w, cell, 3), lines(2 * w, cell, 3)};
            case DOME -> new int[]{quality.around + 1, Math.max(4, quality.around / (s.has(Fx2.SPHERE) ? 2 : 3) + 1)};
            default -> new int[]{2, 2};
        };
    }

    private static int lines(double extent, double cell, int min) {
        return (int) Math.max(min, Math.min(100, Math.ceil(extent / cell) + 1));
    }

    /**
     * Draws one sheet effect {@code t} ticks after its start, {@code fade} its fade-out, relative to the camera at
     * {@code (cx, cy, cz)}.
     */
    void paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, Mat m, double cx, double cy, double cz, int light) {
        for (int part = 0; part < Fx2Shapes.parts(s); part++) paintPart(be, s, part, t, fade, quality, m, cx, cy, cz, light);
    }

    private void paintPart(FxBackend be, Spec s, int part, double t, float fade, FxQuality quality, Mat m,
                           double cx, double cy, double cz, int light) {
        int[] res = resolution(s, part, quality);
        boolean closed = Fx2Shapes.closedU(s);
        boolean waveFoam = s.kind() == Kind.WAVE && part == Fx2Shapes.WAVE_FOAM;
        boolean flowing = s.kind() == Kind.WALL || s.kind() == Kind.FUNNEL || s.kind() == Kind.TUBE
                || (s.kind() == Kind.WAVE && part == Fx2Shapes.WAVE_BODY);
        Sprite sprite = flowing ? m.flow : m.still;
        double tile = flowing ? m.flowTile : m.stillTile;
        double w = s.width();
        // ---- the tiling: TU(u) and TV(v) in sprite repeats, the grid lines where they cross a whole number
        double aU, bU = 0, aV = 0, bV = 0;
        boolean arcV = false;
        switch (s.kind()) {
            case WAVE -> {
                double ext = 2 * w, ut = Math.max(tile, ext / MAX_TILES);
                aU = ext / ut;
                if (waveFoam) {
                    aV = Math.max(1, s.height()) * 1.5 / ut;
                } else {
                    arcV = true;
                    bV = -t * 0.05; // the water creeps up the wave
                }
            }
            case WALL -> {
                double lh = Math.hypot(s.to().x - s.from().x, s.to().z - s.from().z), hn = Fx2Shapes.wallHeight(s, t);
                double ut = Math.max(tile, Math.max(lh, hn) / MAX_TILES);
                aU = lh / ut;
                aV = hn / ut;
                bV = t * 0.12; // falling
            }
            case FUNNEL -> {
                double r = Math.max(w, s.inner()), len = Math.hypot(s.from().distanceTo(s.to()), w - s.inner());
                double ut = Math.max(tile, Math.max(2 * Math.PI * r, len) / MAX_TILES);
                int around = (int) Math.max(1, Math.round(2 * Math.PI * r / ut));
                aU = around;
                bU = -Fx2Shapes.funnelSpin(s, t) / (2 * Math.PI) * around; // the texture turns with the funnel
                aV = len / ut;
                bV = t * 0.08; // drawn down into its eye
            }
            case TUBE -> {
                double r = Math.max(w, s.inner()), len = s.from().distanceTo(s.to());
                double ut = Math.max(tile, len / MAX_TILES);
                aU = Math.max(1, Math.round(2 * Math.PI * r / ut));
                double head = Fx2Shapes.tubeHead(s, t), tail = Fx2Shapes.tubeTail(s, t);
                aV = (head - tail) * len / ut;
                bV = tail * len / ut - t * 0.35; // rushing toward the head
            }
            case POOL -> {
                double ut = Math.max(tile, 2 * w / MAX_TILES);
                aU = aV = 2 * w / ut;
                bU = (s.from().x - w) / ut; // anchored to the world, like the water blocks around it
                bV = (s.from().z - w) / ut;
            }
            case DOME -> {
                double ut = Math.max(tile, 2 * Math.PI * w / MAX_TILES);
                aU = Math.max(1, Math.round(2 * Math.PI * w / ut));
                aV = (s.has(Fx2.SPHERE) ? Math.PI : Math.PI / 2) * (w + s.height()) * 0.5 / ut;
            }
            default -> aU = 1;
        }
        nu = split(us, tu, res[0], aU, bU);
        if (arcV) {
            // v by arc length along the middle of the profile, so the texture keeps its size up the curl
            int n0 = res[1];
            double len = 0, lx = 0, ly = 0, lz = 0;
            for (int j = 0; j < n0; j++) {
                base[j] = j / (double) (n0 - 1);
                Fx2Shapes.surface(s, part, t, 0.5, base[j], out);
                if (j > 0) len += Math.sqrt(sq(out[0] - lx) + sq(out[1] - ly) + sq(out[2] - lz));
                lx = out[0];
                ly = out[1];
                lz = out[2];
                baseT[j] = (float) (len / Math.max(tile, 2 * w / MAX_TILES) + bV);
            }
            nv = splitTable(vs, tv, n0);
        } else {
            nv = split(vs, tv, res[1], aV, bV);
        }
        // ---- the surface, a column at a time (Fx2Shapes keeps a wave's column values while it walks down one)
        for (int i = 0; i < nu; i++) {
            for (int j = 0; j < nv; j++) {
                Fx2Shapes.surface(s, part, t, us[i], vs[j], out);
                int k = j * nu + i;
                px[k] = (float) (out[0] - cx);
                py[k] = (float) (out[1] - cy);
                pz[k] = (float) (out[2] - cz);
                body[k] = (float) out[Fx2Shapes.BODY];
                band[k] = (float) out[Fx2Shapes.BAND];
                deep[k] = (float) out[Fx2Shapes.DEEP];
            }
        }
        shadeGrid(closed);
        // ---- draw
        boolean bodyOn = !waveFoam;
        boolean bandOn = m.band != null && !s.has(Fx2.NO_BAND);
        float lift = s.kind() == Kind.WAVE ? (part == Fx2Shapes.WAVE_FACE ? -0.14f : 0) : 0;
        int bodyLight = m.lit ? light : FxBackend.FULL_BRIGHT, bandLight = m.bandLit ? light : FxBackend.FULL_BRIGHT;
        float pulse = m.pulse ? (float) (0.5 + 0.5 * Math.sin(t * 0.22)) : 0;
        for (int j = 0; j < nv; j++) {
            for (int i = 0; i < nu; i++) {
                int k = j * nu + i;
                if (bodyOn) bodyCol[k] = bodyColor(m, k, fade, lift);
                if (bandOn) bandCol[k] = bandColor(m, k, fade);
                if (m.deep != null) deepCol[k] = deepColor(m, k, fade);
                if (m.pulse) glowCol[k] = glowColor(k, fade, pulse, us[i], vs[j]);
            }
        }
        for (int j = 0; j + 1 < nv; j++) {
            float v0 = tv[j], v1 = tv[j + 1];
            float vb = (float) Math.floor(Math.min(v0, v1));
            float fv0 = Math.min(1, v0 - vb), fv1 = Math.min(1, v1 - vb);
            for (int i = 0; i + 1 < nu; i++) {
                int a = j * nu + i, b = a + 1, c = a + nu + 1, d = a + nu;
                float u0 = tu[i], u1 = tu[i + 1];
                float ub = (float) Math.floor(Math.min(u0, u1));
                float fu0 = Math.min(1, u0 - ub), fu1 = Math.min(1, u1 - ub);
                if (bodyOn && Math.max(Math.max(body[a], body[b]), Math.max(body[c], body[d])) * fade > 0.003f) {
                    corners(a, b, c, d, sprite, fu0, fu1, fv0, fv1);
                    colors(bodyCol, a, b, c, d);
                    be.quad(m.bodyLayer, q, col, bodyLight);
                    if (m.depth) be.quad(Layer.DEPTH, q, col, bodyLight);
                    if (m.deep != null && Math.max(Math.max(deep[a], deep[b]), Math.max(deep[c], deep[d])) > 0.02f) {
                        float du = m.deep.u(0.5f), dv = m.deep.v(0.5f);
                        for (int k = 0; k < 4; k++) {
                            q[k * 5 + 3] = du;
                            q[k * 5 + 4] = dv;
                        }
                        colors(deepCol, a, b, c, d);
                        be.quad(Layer.SHEET, q, col, bodyLight);
                        corners(a, b, c, d, sprite, fu0, fu1, fv0, fv1);
                    }
                    if (m.pulse) {
                        colors(glowCol, a, b, c, d);
                        be.quad(Layer.GLOW, q, col, FxBackend.FULL_BRIGHT);
                    }
                }
                if (bandOn && Math.max(Math.max(band[a], band[b]), Math.max(band[c], band[d])) * fade > 0.01f) {
                    corners(a, b, c, d, m.band, fu0, fu1, fv0, fv1);
                    colors(bandCol, a, b, c, d);
                    be.quad(m.bandLayer, q, col, bandLight);
                }
            }
        }
        if (m.sparkle) sparkles(be, s, t, fade, quality, m);
    }

    /**
     * Grid parameters 0..1 with {@code n0} even lines plus one wherever {@code T = a * p + b} crosses a whole number;
     * {@code ts} gets T at each line (exact whole numbers at the extra ones). Returns the line count.
     */
    private static int split(double[] ps, float[] ts, int n0, double a, double b) {
        int n = 0;
        for (int k = 0; k < n0 && n < MAX; k++) {
            double p0 = k / (double) (n0 - 1);
            double t0 = a * p0 + b;
            ps[n] = p0;
            ts[n++] = (float) t0;
            if (k + 1 == n0 || a <= 1e-9) continue;
            double t1 = a * ((k + 1) / (double) (n0 - 1)) + b;
            for (double m = Math.floor(t0) + 1; m < t1 - 1e-6 && n < MAX - 1; m++) {
                if (m - t0 < 1e-6) continue;
                ps[n] = p0 + (m - t0) / a;
                ts[n++] = (float) m;
            }
        }
        return n;
    }

    /** As {@link #split}, with T given at the even lines in {@link #baseT} (rising), linear between them. */
    private int splitTable(double[] ps, float[] ts, int n0) {
        int n = 0;
        for (int k = 0; k < n0 && n < MAX; k++) {
            ps[n] = base[k];
            ts[n++] = baseT[k];
            if (k + 1 == n0) continue;
            double t0 = baseT[k], t1 = baseT[k + 1];
            if (t1 - t0 <= 1e-9) continue;
            for (double m = Math.floor(t0) + 1; m < t1 - 1e-6 && n < MAX - 1; m++) {
                if (m - t0 < 1e-6) continue;
                ps[n] = base[k] + (base[k + 1] - base[k]) * (m - t0) / (t1 - t0);
                ts[n++] = (float) m;
            }
        }
        return n;
    }

    /** Normals from the neighbouring grid points; diffuse sky light and a fresnel term per point. */
    private void shadeGrid(boolean closed) {
        for (int j = 0; j < nv; j++) {
            int jp = Math.max(0, j - 1), jn = Math.min(nv - 1, j + 1);
            for (int i = 0; i < nu; i++) {
                int ip, in;
                if (closed) { // the last column is the first again
                    ip = i == 0 ? nu - 2 : i - 1;
                    in = i == nu - 1 ? 1 : i + 1;
                } else {
                    ip = Math.max(0, i - 1);
                    in = Math.min(nu - 1, i + 1);
                }
                int k = j * nu + i;
                float ux = px[j * nu + in] - px[j * nu + ip], uy = py[j * nu + in] - py[j * nu + ip], uz = pz[j * nu + in] - pz[j * nu + ip];
                float vx = px[jn * nu + i] - px[jp * nu + i], vy = py[jn * nu + i] - py[jp * nu + i], vz = pz[jn * nu + i] - pz[jp * nu + i];
                float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
                float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (l < 1e-8f) {
                    nx = 0;
                    ny = 1;
                    nz = 0;
                } else {
                    nx /= l;
                    ny /= l;
                    nz /= l;
                }
                float vl = (float) Math.sqrt(px[k] * px[k] + py[k] * py[k] + pz[k] * pz[k]);
                float facing = vl < 1e-5f ? 1 : Math.abs(nx * px[k] + ny * py[k] + nz * pz[k]) / vl;
                shade[k] = 0.62f + 0.38f * Math.abs(nx * LX + ny * LY + nz * LZ);
                float f = 1 - facing;
                fres[k] = f * f;
            }
        }
    }

    private void colors(int[] from, int a, int b, int c, int d) {
        col[0] = from[a];
        col[1] = from[b];
        col[2] = from[c];
        col[3] = from[d];
    }

    private void corners(int a, int b, int c, int d, Sprite sp, float fu0, float fu1, float fv0, float fv1) {
        put(0, a, sp.u(fu0), sp.v(fv0));
        put(1, b, sp.u(fu1), sp.v(fv0));
        put(2, c, sp.u(fu1), sp.v(fv1));
        put(3, d, sp.u(fu0), sp.v(fv1));
    }

    private void put(int corner, int k, float u, float v) {
        int o = corner * 5;
        q[o] = px[k];
        q[o + 1] = py[k];
        q[o + 2] = pz[k];
        q[o + 3] = u;
        q[o + 4] = v;
    }

    /**
     * The body: tinted, lit by the sky light, darker where deep; where thin (a crest, a lip, a film) lighter and a
     * little see-through; a touch of sky at grazing angles (fresnel).
     */
    private int bodyColor(Mat m, int k, float fade, float lift) {
        float dp = deep[k];
        float sh = (m.lit ? shade[k] : 1) * (1 + lift) * (m.deep != null ? 1 - 0.28f * dp : 1);
        float r = ((m.tint >> 16) & 255) / 255f * sh, g = ((m.tint >> 8) & 255) / 255f * sh, b = (m.tint & 255) / 255f * sh;
        if (m.deep != null) { // thin water (a lip, a crest, a film) is lighter and greener: light shines through it
            float thin = (1 - dp) * 0.4f;
            r += (0.45f * sh - r) * thin;
            g += (0.85f * sh - g) * thin;
            b += (0.9f * sh - b) * thin;
        }
        float white = m.fresnel ? fres[k] * 0.22f + (1 - dp) * 0.06f : 0;
        r += (1 - r) * white;
        g += (1 - g) * white;
        b += (1 - b) * white;
        float a = m.alpha * body[k] * fade * (m.fresnel ? 0.8f + 0.2f * dp + 0.2f * fres[k] : 1);
        if (m.rimGlow) a *= 0.18f + 0.82f * (float) Math.sqrt(fres[k]);
        return argb(a, r, g, b);
    }

    /** The deep layer: the tint darkened, as opaque as the water is deep. */
    private int deepColor(Mat m, int k, float fade) {
        float sh = (m.lit ? shade[k] : 1) * 0.3f;
        float r = ((m.tint >> 16) & 255) / 255f * sh, g = ((m.tint >> 8) & 255) / 255f * sh, b = (m.tint & 255) / 255f * sh;
        return argb(0.5f * deep[k] * body[k] * fade, r, g, b);
    }

    private int bandColor(Mat m, int k, float fade) {
        float sh = m.bandLit ? 0.78f + 0.22f * shade[k] : 1;
        float r = ((m.bandTint >> 16) & 255) / 255f * sh, g = ((m.bandTint >> 8) & 255) / 255f * sh, b = (m.bandTint & 255) / 255f * sh;
        return argb(m.bandAlpha * band[k] * fade, r, g, b);
    }

    /** Lava's pulsing glow: the whole sheet breathes, unevenly, brighter at its band. */
    private int glowColor(int k, float fade, float pulse, double u, double v) {
        float patch = (float) (0.5 + 0.5 * Fx2Shapes.noise(u * 7, v * 5, pulse * 0.6, 99));
        float a = (0.12f + 0.16f * pulse * patch + 0.45f * band[k]) * body[k] * fade;
        return argb(a, 1f, 0.5f + 0.25f * band[k], 0.16f + 0.2f * band[k]);
    }

    /** Ice: glints that flare and fade at fixed points of the sheet, a few at a time. */
    private void sparkles(FxBackend be, Spec s, double t, float fade, FxQuality quality, Mat m) {
        Sprite sp = m.spark;
        float uc = sp.u(0), uc1 = sp.u(1), vc = sp.v(0), vc1 = sp.v(1);
        double density = 0.22 * quality.sparkle;
        int drawn = 0, cap = (int) (60 * quality.sparkle) + 4;
        for (int j = 0; j < nv && drawn < cap; j++) {
            for (int i = 0; i < nu && drawn < cap; i++) {
                int k = j * nu + i;
                if (body[k] * fade < 0.2f) continue;
                double h = Fx2Shapes.hash(s.seed(), Math.round(us[i] * 997), Math.round(vs[j] * 991));
                if (h > density) continue;
                double phase = Math.sin(t * 0.45 + h * 400);
                if (phase < 0.55) continue;
                float glow = (float) ((phase - 0.55) / 0.45) * body[k] * fade;
                float size = 0.09f + 0.12f * glow;
                float x = px[k], y = py[k], z = pz[k];
                float l = (float) Math.sqrt(x * x + y * y + z * z);
                if (l < 0.5f) continue;
                // right = view x up, up' = right x view
                float rx = -z / l, rz = x / l, rl = (float) Math.sqrt(rx * rx + rz * rz);
                if (rl < 1e-4f) continue;
                rx /= rl;
                rz /= rl;
                float ux = -(rz * y / l), uy = rz * x / l - rx * z / l, uz = rx * y / l;
                rx *= size;
                rz *= size;
                ux *= size;
                uy *= size;
                uz *= size;
                set(0, x - rx - ux, y - uy, z - rz - uz, uc, vc1);
                set(1, x + rx - ux, y - uy, z + rz - uz, uc1, vc1);
                set(2, x + rx + ux, y + uy, z + rz + uz, uc1, vc);
                set(3, x - rx + ux, y + uy, z - rz + uz, uc, vc);
                int c = argb(Math.min(1, glow * 1.3f), 0.9f, 0.97f, 1f);
                col[0] = col[1] = col[2] = col[3] = c;
                be.quad(Layer.GLOW, q, col, FxBackend.FULL_BRIGHT);
                drawn++;
            }
        }
    }

    private void set(int corner, float x, float y, float z, float u, float v) {
        int o = corner * 5;
        q[o] = x;
        q[o + 1] = y;
        q[o + 2] = z;
        q[o + 3] = u;
        q[o + 4] = v;
    }

    static int argb(float a, float r, float g, float b) {
        return (clamp255(a) << 24) | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
    }

    private static int clamp255(float f) {
        return Math.max(0, Math.min(255, Math.round(f * 255)));
    }

    private static double sq(double x) {
        return x * x;
    }
}
