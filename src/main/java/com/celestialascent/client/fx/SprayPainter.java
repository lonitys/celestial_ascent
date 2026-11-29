package com.celestialascent.client.fx;

import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxBackend.Sprite;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Shapes;

/**
 * What a sheet throws off, drawn as camera-facing sprites over it: the spray of a wave's plunge (droplets streaking along
 * their arcs, a faint mist where the lip comes down) and the spray blown off its crest as it curls; spray spun up out of
 * a whirlpool's eye; embers rising off lava. The white water itself is the sheet (its layers churn and foam). Every
 * sprite is a pure function of the spec, its index and the time (hashed from the seed, like the sheets), so every client
 * draws the same ones. Version independent (an {@link FxBackend}); render thread only.
 */
final class SprayPainter {
    private final double[] out = new double[Fx2Shapes.OUT];
    private final double[] col = new double[Fx2Shapes.COL];
    private final float[] q = new float[20];
    private final int[] c = new int[4];
    /** The last billboard's axes in the view: right and up (camera relative, unit length). */
    private float rx, rz, ux, uy, uz;

    /** Rough vertex count of what an effect throws off at a quality, for the frame's budget. */
    int estimate(Spec s, FxQuality quality) {
        int n = 0;
        if (s.kind() == Kind.WAVE && s.material() == Fx2.Material.WATER) n = plungeDrops(s, quality) + mists(s, quality) + crestDrops(s, quality);
        else if (s.kind() == Kind.FUNNEL && s.has(Fx2.VORTEX) && s.material() == Fx2.Material.WATER) n = 16;
        if (s.material() == Fx2.Material.LAVA) n += embers(s, quality);
        return n * 4;
    }

    private static int plungeDrops(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * s.width() * 4 * q.sparkle), 8, 160);
    }

    private static int mists(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * s.width() * 0.6 * Math.max(0.5, q.sparkle)), 3, 30);
    }

    private static int crestDrops(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * s.width() * 2 * q.sparkle), 3, 80);
    }

    private static int embers(Spec s, FxQuality q) {
        double area = switch (s.kind()) {
            case WAVE -> 2 * s.width() * Math.max(1, s.height());
            case POOL -> Math.PI * s.width() * s.width();
            default -> 6 * Math.max(1, s.width());
        };
        return (int) clamp(Math.round(area / 5 * q.sparkle), 2, 40);
    }

    void paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, double cx, double cy, double cz, int light) {
        if (fade <= 0.01f) return;
        boolean water = s.material() == Fx2.Material.WATER;
        if (s.kind() == Kind.WAVE && water) {
            Sprite spray = be.sprite(FxRenderer.SPRAY);
            plunge(be, s, t, fade, quality, spray, be.sprite(FxRenderer.FOAM_PUFF), cx, cy, cz, light);
            crest(be, s, t, fade, quality, spray, cx, cy, cz, light);
        } else if (s.kind() == Kind.FUNNEL && s.has(Fx2.VORTEX) && water) {
            eye(be, s, t, fade, be.sprite(FxRenderer.SPRAY), cx, cy, cz, light);
        }
        if (s.material() == Fx2.Material.LAVA) embers(be, s, t, fade, quality, be.sprite(FxRenderer.EMBER), cx, cy, cz);
    }

    // ------------------------------------------------------------------ the wave

    /**
     * Where the lip comes down: droplets thrown up and forward on arcs, each a streak along its flight, falling back; and
     * a faint mist that rises a little and thins out.
     */
    private void plunge(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite spray, Sprite mist,
                        double cx, double cy, double cz, int light) {
        int n = plungeDrops(s, quality);
        long seed = s.seed();
        double[] dir = dir(s);
        for (int j = 0; j < n; j++) {
            double u = 0.04 + 0.92 * Fx2Shapes.hash(seed, 700, j);
            double at = Fx2Shapes.wavePlungeTick(s, u) + 4 * Fx2Shapes.hash(seed, 701, j) - 0.5;
            double age = t - at, life = 7 + 8 * Fx2Shapes.hash(seed, 702, j);
            if (age < 0 || age > life) continue;
            Fx2Shapes.waveColumn(s, at, u, col);
            double hu = col[Fx2Shapes.COL_H];
            if (hu < 0.3 || col[Fx2Shapes.COL_K] < 0.12) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, at, u, 1, out); // where the lip comes down
            double scale = Math.sqrt(hu / 4);
            double up = (0.14 + 0.34 * Fx2Shapes.hash(seed, 703, j)) * scale;
            double fwd = (0.04 + 0.22 * Fx2Shapes.hash(seed, 704, j)) * scale, side = (Fx2Shapes.hash(seed, 705, j) - 0.5) * 0.14;
            double y = out[1] + up * age - 0.0225 * age * age;
            if (y < out[1] - 0.3) continue;
            double x = out[0] + (dir[0] * fwd - dir[1] * side) * age, z = out[2] + (dir[1] * fwd + dir[0] * side) * age;
            double vx = dir[0] * fwd - dir[1] * side, vy = up - 0.045 * age, vz = dir[1] * fwd + dir[0] * side;
            double f = age / life;
            float w = (float) ((0.05 + 0.09 * Fx2Shapes.hash(seed, 706, j)) * (0.75 + 0.35 * scale));
            float a = (float) ((1 - f * f) * fade * 0.9);
            streak(be, spray, (float) (x - cx), (float) (y - cy), (float) (z - cz), vx, vy, vz, w, 3.2f,
                    SheetPainter.argb(a, 1f, 1f, 1f), SheetPainter.argb(a, 0.86f, 0.93f, 0.97f), light);
        }
        int m = mists(s, quality);
        for (int j = 0; j < m; j++) {
            double u = (j + 0.5 + 0.6 * (Fx2Shapes.hash(seed, 730, j) - 0.5)) / m;
            double at = Fx2Shapes.wavePlungeTick(s, u) + 1.5 * Fx2Shapes.hash(seed, 731, j);
            double age = t - at, life = 12 + 6 * Fx2Shapes.hash(seed, 732, j);
            if (age < 0 || age > life) continue;
            Fx2Shapes.waveColumn(s, at, u, col);
            double hu = col[Fx2Shapes.COL_H];
            if (hu < 0.5 || col[Fx2Shapes.COL_K] < 0.2) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, at, u, 1, out);
            double f = age / life;
            double size = hu * (0.2 + 0.12 * Fx2Shapes.hash(seed, 733, j)) * (0.7 + 0.6 * f);
            double x = out[0] + dir[0] * 0.08 * age, z = out[2] + dir[1] * 0.08 * age, y = out[1] + size * 0.5 + 0.05 * age;
            float a = (float) (0.32 * Math.sin(Math.PI * Math.min(1, f * 1.4 + 0.05)) * (1 - f) * fade);
            billboard(be, Layer.SHEET, mist, (float) (x - cx), (float) (y - cy), (float) (z - cz), (float) size, (float) size,
                    (float) (j + t * 0.05), SheetPainter.argb(a, 1f, 1f, 1f), SheetPainter.argb(a * 0.8f, 0.9f, 0.95f, 1f), light);
        }
    }

    /** Spray blown off the crest while it curls: fine droplets streaming up and back from the lip. */
    private void crest(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite spray,
                       double cx, double cy, double cz, int light) {
        int n = crestDrops(s, quality);
        long seed = s.seed();
        double[] dir = dir(s);
        double period = 7;
        for (int j = 0; j < n; j++) {
            double phase = Fx2Shapes.hash(seed, 720, j) * period;
            double cyc = Math.floor((t + phase) / period), age = t + phase - cyc * period, at = t - age;
            double u = 0.06 + 0.88 * Fx2Shapes.hash(seed, 721 + (long) cyc * 13, j);
            Fx2Shapes.waveColumn(s, at, u, col);
            double phi = col[Fx2Shapes.COL_PHASE], hu = col[Fx2Shapes.COL_H];
            double on = Fx2Shapes.smooth(1.2, 1.7, phi) * (1 - Fx2Shapes.smooth(2.4, 2.8, phi));
            if (on < 0.05 || hu < 0.5 || col[Fx2Shapes.COL_K] < 0.2) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, at, u, 0.8, out); // at the crest
            double back = 0.05 + 0.08 * Fx2Shapes.hash(seed, 722, j), up = 0.05 + 0.07 * Fx2Shapes.hash(seed, 723, j);
            double x = out[0] - dir[0] * back * age, z = out[2] - dir[1] * back * age;
            double y = out[1] + up * age - 0.006 * age * age;
            double f = age / period;
            float w = (float) ((0.04 + 0.06 * Fx2Shapes.hash(seed, 724, j)) * (1 + f));
            float a = (float) (on * (1 - f) * fade * 0.8);
            streak(be, spray, (float) (x - cx), (float) (y - cy), (float) (z - cz), -dir[0] * back, up - 0.012 * age,
                    -dir[1] * back, w, 3f, SheetPainter.argb(a, 1f, 1f, 1f), SheetPainter.argb(a, 0.9f, 0.95f, 1f), light);
        }
    }

    // ------------------------------------------------------------------ whirlpool

    /** Spray spun up out of the eye, round and round, rising and thinning out. */
    private void eye(FxBackend be, Spec s, double t, float fade, Sprite spray, double cx, double cy, double cz, int light) {
        double scale = Fx2Shapes.funnelScale(s, t), spin = Fx2Shapes.funnelSpin(s, t);
        double eye = Math.max(0.15, s.inner()) * scale;
        if (eye < 0.1) return;
        long seed = s.seed();
        double period = 16, dirSpin = s.has(Fx2.COUNTER_CLOCKWISE) ? -1 : 1;
        for (int j = 0; j < 16; j++) {
            double phase = Fx2Shapes.hash(seed, 750, j) * period;
            double age = (t + phase) % period, f = age / period;
            double a = Fx2Shapes.hash(seed, 751, j) * 6.283 + spin * 2.5 + dirSpin * age * 0.25;
            double r = eye * (0.6 + 0.9 * f);
            double y = s.from().y + 0.1 + age * 0.09;
            float w = (float) (0.06 + 0.07 * Fx2Shapes.hash(seed, 752, j));
            float al = (float) ((1 - f) * fade * scale * 0.85);
            double vx = -Math.sin(a) * r * 0.25 * dirSpin, vz = Math.cos(a) * r * 0.25 * dirSpin;
            streak(be, spray, (float) (s.from().x + Math.cos(a) * r - cx), (float) (y - cy), (float) (s.from().z + Math.sin(a) * r - cz),
                    vx, 0.09, vz, w, 2.5f, SheetPainter.argb(al, 1f, 1f, 1f), SheetPainter.argb(al, 0.88f, 0.94f, 1f), light);
        }
    }

    // ------------------------------------------------------------------ lava

    /** Sparse embers rising off the lava, swaying, flickering, gone after a second or two; each born again elsewhere. */
    private void embers(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite ember, double cx, double cy, double cz) {
        int n = embers(s, quality);
        long seed = s.seed();
        int part = s.kind() == Kind.WAVE ? Fx2Shapes.WAVE_BODY : 0;
        for (int j = 0; j < n; j++) {
            double period = 26 + 18 * Fx2Shapes.hash(seed, 800, j);
            double phase = Fx2Shapes.hash(seed, 801, j) * period;
            double cyc = Math.floor((t + phase) / period), age = t + phase - cyc * period, life = period * 0.8;
            if (age > life) continue;
            double at = t - age;
            if (at < 0) continue;
            double u = Fx2Shapes.hash(seed, 802 + (long) cyc * 7, j), v = Fx2Shapes.hash(seed, 803 + (long) cyc * 7, j);
            if (part == Fx2Shapes.WAVE_BODY) v = 0.35 + 0.65 * v;
            Fx2Shapes.surface(s, part, at, u, v, out);
            if (out[Fx2Shapes.BODY] < 0.3) continue;
            double rise = 0.035 + 0.04 * Fx2Shapes.hash(seed, 804, j);
            double sway = 0.35 * Math.sin(age * 0.17 + j);
            double x = out[0] + sway * Math.cos(j * 2.4), z = out[2] + sway * Math.sin(j * 2.4), y = out[1] + 0.05 + rise * age;
            float size = (float) (0.045 + 0.055 * Fx2Shapes.hash(seed, 805, j));
            float flicker = (float) (0.6 + 0.4 * Math.sin(t * 0.9 + j * 1.3));
            float a = (float) ((1 - age / life) * fade * flicker);
            float g = (float) (0.45 + 0.35 * Fx2Shapes.hash(seed, 806, j));
            int cc = SheetPainter.argb(a, 1f, g, 0.15f);
            billboard(be, Layer.GLOW, ember, (float) (x - cx), (float) (y - cy), (float) (z - cz), size, size, 0, cc, cc,
                    FxBackend.FULL_BRIGHT);
        }
    }

    // ------------------------------------------------------------------ helpers

    /** The wave's travel direction on the ground (x, z), unit length. */
    private static double[] dir(Spec s) {
        double dx = s.to().x - s.from().x, dz = s.to().z - s.from().z, l = Math.max(1e-6, Math.hypot(dx, dz));
        return new double[]{dx / l, dz / l};
    }

    /**
     * A sprite facing the camera at (x, y, z) relative to it, {@code hw} by {@code hh} from its centre, turned by
     * {@code rot} in the view; corners shaded from {@code bottom} to {@code top} by their height.
     */
    /**
     * A droplet streaking along its velocity (vx, vy, vz, blocks per tick): {@code w} wide, as long as it travels in
     * {@code stretch} ticks (at least as long as it is wide), seen from wherever the camera is.
     */
    private void streak(FxBackend be, Sprite sp, float x, float y, float z, double vx, double vy, double vz, float w, float stretch,
                        int top, int bottom, int light) {
        if (!axes(x, y, z)) return;
        double pr = vx * rx + vz * rz, pu = vx * ux + vy * uy + vz * uz;
        float along = (float) Math.max(w, Math.hypot(pr, pu) * stretch * 0.5);
        billboard(be, Layer.SHEET, sp, x, y, z, along, w, (float) Math.atan2(pu, pr), top, bottom, light);
    }

    /** The view's right and up axes at (x, y, z) relative to the camera; false when it is too close to see. */
    private boolean axes(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        if (l < 0.25f) return false;
        float dx = x / l, dy = y / l, dz = z / l;
        rx = -dz;
        rz = dx;
        float rl = (float) Math.sqrt(rx * rx + rz * rz);
        if (rl < 1e-4f) {
            rx = 1;
            rz = 0;
        } else {
            rx /= rl;
            rz /= rl;
        }
        ux = -rz * dy; // right x view
        uy = rz * dx - rx * dz;
        uz = rx * dy;
        return true;
    }

    private void billboard(FxBackend be, Layer layer, Sprite sp, float x, float y, float z, float hw, float hh, float rot,
                           int top, int bottom, int light) {
        if (!axes(x, y, z)) return;
        float cs = (float) Math.cos(rot), sn = (float) Math.sin(rot);
        float ax = (cs * rx + sn * ux) * hw, ay = sn * uy * hw, az = (cs * rz + sn * uz) * hw;
        float bx = (-sn * rx + cs * ux) * hh, by = cs * uy * hh, bz = (-sn * rz + cs * uz) * hh;
        put(0, x - ax - bx, y - ay - by, z - az - bz, sp.u(0), sp.v(1));
        put(1, x + ax - bx, y + ay - by, z + az - bz, sp.u(1), sp.v(1));
        put(2, x + ax + bx, y + ay + by, z + az + bz, sp.u(1), sp.v(0));
        put(3, x - ax + bx, y - ay + by, z - az + bz, sp.u(0), sp.v(0));
        float span = Math.max(1e-4f, Math.abs(ay) + Math.abs(by));
        for (int k = 0; k < 4; k++) c[k] = lerpColor(bottom, top, 0.5f + 0.5f * (q[k * 5 + 1] - y) / span);
        be.quad(layer, q, c, light);
    }

    private void put(int corner, float x, float y, float z, float u, float v) {
        int o = corner * 5;
        q[o] = x;
        q[o + 1] = y;
        q[o + 2] = z;
        q[o + 3] = u;
        q[o + 4] = v;
    }

    private static int lerpColor(int a, int b, float f) {
        f = f < 0 ? 0 : f > 1 ? 1 : f;
        int r = 0;
        for (int sh = 0; sh < 32; sh += 8) {
            int ca = (a >>> sh) & 255, cb = (b >>> sh) & 255;
            r |= Math.round(ca + (cb - ca) * f) << sh;
        }
        return r;
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }
}
