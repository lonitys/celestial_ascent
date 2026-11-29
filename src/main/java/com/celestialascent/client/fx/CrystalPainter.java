package com.celestialascent.client.fx;

import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxBackend.Sprite;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import net.minecraft.world.phys.Vec3;

/**
 * Ice as crystal (visual only): the shards that grow out of an ice sheet, drawn as flat-faced prisms with pointed tips
 * over the sheet {@link SheetPainter} draws. A wall becomes a palisade of leaning crystals with rime shards at its foot
 * (its jagged top stands above the wall's height, which stays its hit volume); a dome bristles with shards pointing out
 * of it; a frost pool grows clusters of crystals as its edge reaches them; a jet, a frozen wave and a funnel's rim carry
 * shards too. Each face is flat: lit by the sky its own way, with a sharp glint where it mirrors the light toward the
 * eye, deep blue where it turns away, whiter at grazing angles; the tips and the feet frosted white.
 *
 * <p>Every shard is a pure function of the spec, its index and the time (hashed from the seed, grown with the sheet's
 * own opacity where it stands), so every client draws the same ones. Only the full form draws them ({@link FxForm#FULL}:
 * not at low quality, not past 64 blocks). The qualities' shards nest: high places its anchors, medium keeps a hashed
 * share of exactly those (an index-placed kind its first ones), ultra adds more, so a change of quality never moves a
 * shard. Version independent (an {@link FxBackend}); one instance per thread.
 */
final class CrystalPainter {
    /** The light the facets catch (the sheets' sky light, normalised). */
    private static final float LX, LY, LZ;

    static {
        float l = (float) Math.sqrt(0.3 * 0.3 + 1 + 0.45 * 0.45);
        LX = 0.3f / l;
        LY = 1 / l;
        LZ = 0.45f / l;
    }

    /** Deep and pale ice (0..1 rgb), times the spec's tint. */
    private static final float DEEP_R = 0.05f, DEEP_G = 0.24f, DEEP_B = 0.52f, PALE_R = 0.8f, PALE_G = 0.94f, PALE_B = 1f;
    private static final int MAX_SIDES = 6;

    private final double[] out = new double[Fx2Shapes.OUT], top = new double[Fx2Shapes.OUT], column = new double[Fx2Shapes.COL];
    private final double[] axis = new double[3], ahead = new double[3], behind = new double[3];
    private final float[] q = new float[20];
    private final int[] col = new int[4];
    private final float[] bx = new float[MAX_SIDES], by = new float[MAX_SIDES], bz = new float[MAX_SIDES];
    private final float[] mx = new float[MAX_SIDES], my = new float[MAX_SIDES], mz = new float[MAX_SIDES];
    private float tr = 1, tg = 1, tb = 1;

    /**
     * The most vertices an effect's crystals take at a quality and form, for the frame's budget: per anchor drawn, its
     * shards at their most sides (two faces a side, each drawn and its depth written): a wall's crystal (6 sides) and two
     * rime shards (4), a pool's cluster of up to 5 crystals (6), a dome's shard (6), the rest one 4-sided shard.
     */
    int estimate(Spec s, FxQuality quality, FxForm form) {
        if (s.material() != Fx2.Material.ICE || form != FxForm.FULL) return 0;
        int n = count(s, quality), n0 = count(s, FxQuality.HIGH);
        long seed = s.seed();
        return switch (s.kind()) {
            case WALL -> nested(seed, 70, n, n0) * (6 + 2 * 4) * 16;
            case WAVE -> nested(seed, 71, n, n0) * 4 * 16;
            case FUNNEL -> nested(seed, 72, n, n0) * 4 * 16;
            case DOME -> n * 6 * 16;
            case POOL -> n / 4 * 5 * 6 * 16;
            case TUBE -> n * 4 * 16;
            default -> 0;
        };
    }

    /** How many anchors of a stratified kind a quality draws ({@link #kept}). */
    private static int nested(long seed, long salt, int nq, int n0) {
        if (nq >= n0) return nq;
        int kept = 0;
        for (int i = 0; i < n0; i++) if (kept(seed, salt, i, nq, n0)) kept++;
        return kept;
    }

    /**
     * Whether anchor i of a stratified kind (high spreads its {@code n0} evenly) is drawn at a quality of {@code nq}
     * anchors: fewer keep high's whose hash lies under the share, more add anchors beyond n0.
     */
    private static boolean kept(long seed, long salt, int i, int nq, int n0) {
        return i >= n0 || nq >= n0 || h(seed, salt, i) < nq / (double) n0;
    }

    /** Where anchor i lies along (0 to 1): high's spread evenly with a jitter, ultra's extra ones hashed. */
    private static double spread(long seed, long salt, int i, int n0, double jitter) {
        return i < n0 ? (i + 0.5 + jitter * (h(seed, salt, i) - 0.5)) / n0 : 0.03 + 0.94 * h(seed, salt + 100, i);
    }

    private static double density(FxQuality q) {
        return switch (q) {
            case LOW -> 0.35;
            case MEDIUM -> 0.75;
            case HIGH -> 1;
            case ULTRA -> 1.3;
        };
    }

    /** How many anchors (each one or two shards) an effect's crystals have. */
    private static int count(Spec s, FxQuality q) {
        double d = density(q), w = s.width(), h = s.height();
        return switch (s.kind()) {
            case WALL -> (int) clamp(Math.round(Math.hypot(s.to().x - s.from().x, s.to().z - s.from().z) / 0.62 * d), 2, 48);
            case DOME -> (int) clamp(Math.round(Math.PI * w * (w + h) * 0.3 * d), 5, 48);
            case POOL -> (int) clamp(Math.round(Math.PI * w * w / 4.5 * d), 2, 30) * 4;
            case TUBE -> (int) clamp(Math.round(s.from().distanceTo(s.to()) * 1.3 * d), 2, 40);
            case WAVE -> (int) clamp(Math.round(2 * w * 0.9 * d), 2, 40);
            case FUNNEL -> s.has(Fx2.VORTEX) ? 0 : (int) clamp(Math.round(2 * Math.PI * w * 0.55 * d), 3, 40);
            default -> 0;
        };
    }

    void paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, double cx, double cy, double cz,
               int light) {
        if (s.material() != Fx2.Material.ICE || fade <= 0.01f || form != FxForm.FULL) return;
        int tint = s.color() != 0 ? s.color() : 0xFFFFFF;
        tr = ((tint >> 16) & 255) / 255f;
        tg = ((tint >> 8) & 255) / 255f;
        tb = (tint & 255) / 255f;
        Sprite ice = be.sprite(FxRenderer.ICE_FX);
        int n = count(s, quality), n0 = count(s, FxQuality.HIGH);
        long seed = s.seed();
        switch (s.kind()) {
            case WALL -> wall(be, s, t, fade, n, n0, seed, ice, cx, cy, cz, light);
            case DOME -> dome(be, s, t, fade, n, seed, ice, cx, cy, cz, light);
            case POOL -> pool(be, s, t, fade, n / 4, seed, ice, cx, cy, cz, light);
            case TUBE -> tube(be, s, t, fade, n, seed, ice, cx, cy, cz, light);
            case WAVE -> wave(be, s, t, fade, n, n0, seed, ice, cx, cy, cz, light);
            case FUNNEL -> funnel(be, s, t, fade, n, n0, seed, ice, cx, cy, cz, light);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ placements

    /**
     * A palisade of crystals standing along the wall, as high as it stands where they are (some spikes higher), leaning
     * a little either way; rime shards at its foot leaning out to both sides. Their feet are frosted nearly white: in front
     * of the slab's frosted foot they carry its white base on (the frost lies under them, sorted behind).
     */
    private void wall(FxBackend be, Spec s, double t, float fade, int n, int n0, long seed, Sprite ice,
                      double cx, double cy, double cz, int light) {
        Vec3 from = s.from(), to = s.to();
        double hx = to.x - from.x, hz = to.z - from.z, lh = Math.max(1e-6, Math.hypot(hx, hz));
        double ax = hx / lh, az = hz / lh, nx = -az, nz = ax;
        for (int i = 0; i < Math.max(n, n0); i++) {
            if (!kept(seed, 70, i, n, n0)) continue;
            double u = spread(seed, 1, i, n0, 0.6);
            Fx2Shapes.surface(s, 0, t, u, 0, out);
            Fx2Shapes.surface(s, 0, t, u, 1, top);
            double H = Math.min((top[1] - out[1]) / Fx2Shapes.ICE_SLAB, Fx2Hits.wallHeight(s, t) * 1.1); // the wall's height there
            double body = out[Fx2Shapes.BODY];
            if (H < 0.12 || body < 0.03) continue;
            double lean = (h(seed, 2, i) - 0.5) * 0.5, tilt = (h(seed, 3, i) - 0.5) * 0.35;
            double dx = nx * lean + ax * tilt, dy = 1, dz = nz * lean + az * tilt;
            double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double len = H * (0.82 + 0.3 * h(seed, 4, i)) * (h(seed, 5, i) < 0.2 ? 1.15 : 1) * l;
            double rad = (0.26 + 0.24 * h(seed, 6, i)) * Math.min(1, 0.35 + H / 3);
            int sides = 4 + (int) (h(seed, 7, i) * 2.4);
            shard(be, ice, out[0], out[1] - 0.08, out[2], dx / l, dy / l, dz / l, len, rad, sides,
                    h(seed, 8, i) * 6.283, 0.8f, (float) (fade * Math.min(1, body * 1.4)), cx, cy, cz, light);
            for (int side = -1; side <= 1; side += 2) { // rime shards at its foot
                if (h(seed, 9 + side, i) > 0.65) continue;
                double out2 = 0.7 + 0.5 * h(seed, 11 + side, i);
                double ex = nx * side * out2 + ax * (h(seed, 13 + side, i) - 0.5) * 0.6, ey = 0.75, ez = nz * side * out2
                        + az * (h(seed, 13 + side, i) - 0.5) * 0.6;
                double el = Math.sqrt(ex * ex + ey * ey + ez * ez);
                double sl = Math.min(H, 3.2) * (0.22 + 0.25 * h(seed, 15 + side, i));
                shard(be, ice, out[0] + nx * side * 0.15, out[1] - 0.05, out[2] + nz * side * 0.15, ex / el, ey / el, ez / el, sl,
                        sl * 0.3, 4, h(seed, 17 + side, i) * 6.283, 0.92f, 0.6f, (float) (fade * Math.min(1, body * 1.4)), cx, cy, cz,
                        light); // rime: frosted through
            }
        }
    }

    /** Shards pointing out of the dome, bigger toward its foot, as it grows and pops. */
    private void dome(FxBackend be, Spec s, double t, float fade, int n, long seed, Sprite ice, double cx, double cy, double cz,
                      int light) {
        Vec3 c = s.from();
        double cyc = c.y + (s.has(Fx2.SPHERE) ? s.height() : 0);
        double scale = Fx2Hits.domeScale(s, t);
        for (int i = 0; i < n; i++) {
            double u = h(seed, 21, i), v = s.has(Fx2.SPHERE) ? 0.08 + 0.84 * h(seed, 22, i) : 0.04 + 0.82 * Math.pow(h(seed, 22, i), 1.3);
            Fx2Shapes.surface(s, 0, t, u, v, out);
            double body = out[Fx2Shapes.BODY];
            if (body < 0.03) continue;
            double dx = out[0] - c.x, dy = (out[1] - cyc) * s.width() / Math.max(0.3, s.height()), dz = out[2] - c.z;
            double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (l < 1e-4) continue;
            dx = dx / l + (h(seed, 23, i) - 0.5) * 0.5;
            dy = dy / l + (h(seed, 24, i) - 0.3) * 0.4 + 1.3 * (1 - v) * (1 - v); // low ones stand up, not out along the ground
            dz = dz / l + (h(seed, 25, i) - 0.5) * 0.5;
            l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double up = s.has(Fx2.SPHERE) ? 1 : 1.2 - 0.6 * v;
            double len = s.width() * (0.16 + 0.3 * h(seed, 26, i)) * up * scale;
            if (len < 0.05) continue;
            shard(be, ice, out[0], out[1], out[2], dx / l, dy / l, dz / l, len, len * (0.2 + 0.1 * h(seed, 27, i)),
                    4 + (int) (h(seed, 28, i) * 2.4), h(seed, 29, i) * 6.283, 0.3f, (float) (fade * Math.min(1, body * 1.3)), cx, cy,
                    cz, light);
        }
    }

    /**
     * Clusters of crystals growing out of a frost pool (absolute zero): each where the frost has already spread, growing
     * as the edge passes it, fanning up and out.
     */
    private void pool(FxBackend be, Spec s, double t, float fade, int clusters, long seed, Sprite ice,
                      double cx, double cy, double cz, int light) {
        Vec3 c = s.from();
        double r = Fx2Hits.poolRadius(s, t), ri = s.inner() > 0 ? Fx2Hits.poolInner(s, t) : 0;
        for (int i = 0; i < clusters; i++) {
            double ang = h(seed, 31, i) * 6.283, dist = s.width() * 0.88 * Math.sqrt(h(seed, 32, i));
            double reach = r - dist;
            if (reach < 0.05 || dist < ri + 0.2) continue;
            double grow = Fx2Shapes.smooth(0, 1.6, reach) * Fx2Shapes.smooth(0, Math.max(1, s.width() * 0.25), t);
            double size = (0.7 + 1.1 * h(seed, 33, i)) * grow;
            double px = c.x + Math.cos(ang) * dist, pz = c.z + Math.sin(ang) * dist;
            int shards = 3 + (int) (h(seed, 34, i) * 2.5);
            for (int k = 0; k < shards; k++) {
                long kk = i * 8L + k;
                double a2 = h(seed, 35, kk) * 6.283, spread = k == 0 ? 0.15 : 0.35 + 0.45 * h(seed, 36, kk);
                double dx = Math.cos(a2) * spread, dz = Math.sin(a2) * spread;
                double l = Math.sqrt(dx * dx + 1 + dz * dz);
                double len = size * (k == 0 ? 1 : 0.45 + 0.4 * h(seed, 37, kk));
                if (len < 0.05) continue;
                shard(be, ice, px + dx * 0.15, c.y, pz + dz * 0.15, dx / l, 1 / l, dz / l, len, len * (0.2 + 0.08 * h(seed, 38, kk)),
                        4 + (int) (h(seed, 39, kk) * 2.4), h(seed, 40, kk) * 6.283, 0.55f, fade, cx, cy, cz, light);
            }
        }
    }

    /** Shards along an ice jet, pointing out and swept back from its head. */
    private void tube(FxBackend be, Spec s, double t, float fade, int n, long seed, Sprite ice, double cx, double cy, double cz,
                      int light) {
        double head = Fx2Hits.tubeHead(s, t), tail = Fx2Hits.tubeTail(s, t);
        if (head - tail < 1e-3) return;
        for (int i = 0; i < n; i++) {
            double u = h(seed, 41, i), v = 0.05 + 0.85 * h(seed, 42, i);
            Fx2Shapes.surface(s, 0, t, u, v, out);
            double body = out[Fx2Shapes.BODY];
            if (body < 0.03) continue;
            double f = tail + (head - tail) * v;
            Fx2Hits.tubePoint(s, f, axis);
            Fx2Hits.tubePoint(s, Math.min(1, f + 0.02), ahead);
            Fx2Hits.tubePoint(s, Math.max(0, f - 0.02), behind);
            double ax = ahead[0] - behind[0], ay = ahead[1] - behind[1], az = ahead[2] - behind[2];
            double al = Math.max(1e-6, Math.sqrt(ax * ax + ay * ay + az * az));
            double rx = out[0] - axis[0], ry = out[1] - axis[1], rz = out[2] - axis[2], rl = Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (rl < 1e-4) continue;
            double dx = rx / rl - 0.6 * ax / al, dy = ry / rl - 0.6 * ay / al, dz = rz / rl - 0.6 * az / al;
            double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double len = Fx2Hits.tubeRadius(s, f) * (0.7 + 1.1 * h(seed, 43, i));
            shard(be, ice, out[0], out[1], out[2], dx / l, dy / l, dz / l, len, len * 0.24, 4, h(seed, 44, i) * 6.283, 0.3f,
                    (float) (fade * body), cx, cy, cz, light);
        }
    }

    /** A frozen wave: shards along its crest, pointing up and forward like frozen spray. */
    private void wave(FxBackend be, Spec s, double t, float fade, int n, int n0, long seed, Sprite ice, double cx, double cy,
                      double cz, int light) {
        double dx0 = s.to().x - s.from().x, dz0 = s.to().z - s.from().z, dl = Math.max(1e-6, Math.hypot(dx0, dz0));
        for (int i = 0; i < Math.max(n, n0); i++) {
            if (!kept(seed, 71, i, n, n0)) continue;
            double u = spread(seed, 51, i, n0, 0.6);
            Fx2Shapes.waveColumn(s, t, u, column);
            double hu = column[Fx2Shapes.COL_H];
            if (hu < 0.3) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, t, u, 0.82 + 0.12 * h(seed, 52, i), out);
            double body = out[Fx2Shapes.BODY];
            if (body < 0.05) continue;
            double fw = 0.4 + 0.5 * h(seed, 53, i);
            double dx = dx0 / dl * fw + (h(seed, 54, i) - 0.5) * 0.4, dy = 1, dz = dz0 / dl * fw + (h(seed, 55, i) - 0.5) * 0.4;
            double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double len = hu * (0.12 + 0.18 * h(seed, 56, i));
            shard(be, ice, out[0], out[1] - 0.05, out[2], dx / l, dy / l, dz / l, len, len * 0.25, 4, h(seed, 57, i) * 6.283,
                    0.35f, (float) (fade * body), cx, cy, cz, light);
        }
    }

    /** Shards round a funnel's rim, pointing out and up. */
    private void funnel(FxBackend be, Spec s, double t, float fade, int n, int n0, long seed, Sprite ice, double cx, double cy,
                        double cz, int light) {
        double scale = Fx2Hits.funnelScale(s, t);
        if (scale < 0.05) return;
        Vec3 c = s.from();
        for (int i = 0; i < Math.max(n, n0); i++) {
            if (!kept(seed, 72, i, n, n0)) continue;
            double u = spread(seed, 61, i, n0, 0.6), v = 0.8 + 0.2 * h(seed, 62, i);
            Fx2Shapes.surface(s, 0, t, u, v, out);
            double body = out[Fx2Shapes.BODY];
            if (body < 0.03) continue;
            double rx = out[0] - c.x, rz = out[2] - c.z, rl = Math.max(1e-6, Math.hypot(rx, rz));
            double dx = rx / rl * 0.8, dy = 0.7 + 0.4 * h(seed, 63, i), dz = rz / rl * 0.8;
            double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double len = s.width() * (0.12 + 0.2 * h(seed, 64, i)) * scale;
            shard(be, ice, out[0], out[1], out[2], dx / l, dy / l, dz / l, len, len * 0.24, 4, h(seed, 65, i) * 6.283, 0.3f,
                    (float) (fade * body), cx, cy, cz, light);
        }
    }

    // ------------------------------------------------------------------ one shard

    /**
     * A crystal standing on (px, py, pz) (world) along the unit axis (ax, ay, az): a prism of {@code sides} faces
     * {@code rad} across its base, slightly tapering, to 62 % of {@code len}, then a pointed tip; its foot a little sunk
     * into what it grows from. {@code foot} is how white the rime at its foot is, {@code frost} how white the rest of it
     * (a clear crystal 0, a rime shard frosted through).
     */
    private void shard(FxBackend be, Sprite sp, double px, double py, double pz, double ax, double ay, double az, double len,
                       double rad, int sides, double turn, float foot, float alpha, double cx, double cy, double cz, int light) {
        shard(be, sp, px, py, pz, ax, ay, az, len, rad, sides, turn, foot, 0, alpha, cx, cy, cz, light);
    }

    private void shard(FxBackend be, Sprite sp, double px, double py, double pz, double ax, double ay, double az, double len,
                       double rad, int sides, double turn, float foot, float frost, float alpha, double cx, double cy, double cz,
                       int light) {
        if (alpha < 0.02 || len < 0.04) return;
        sides = Math.max(3, Math.min(MAX_SIDES, sides));
        // a frame across the axis
        double ex, ey, ez;
        if (Math.abs(ay) < 0.9) {
            ex = -az;
            ey = 0;
            ez = ax;
        } else {
            ex = 1;
            ey = 0;
            ez = 0;
            double d = ex * ax;
            ex -= d * ax;
            ey -= d * ay;
            ez -= d * az;
        }
        double el = Math.sqrt(ex * ex + ey * ey + ez * ez);
        ex /= el;
        ey /= el;
        ez /= el;
        double fx = ay * ez - az * ey, fy = az * ex - ax * ez, fz = ax * ey - ay * ex;
        double bx0 = px - ax * 0.1 * len - cx, by0 = py - ay * 0.1 * len - cy, bz0 = pz - az * 0.1 * len - cz;
        double mid = 0.62 * len;
        double mx0 = px + ax * mid - cx, my0 = py + ay * mid - cy, mz0 = pz + az * mid - cz;
        float tx = (float) (px + ax * len - cx), ty = (float) (py + ay * len - cy), tz = (float) (pz + az * len - cz);
        for (int i = 0; i < sides; i++) {
            double a = turn + 2 * Math.PI * i / sides;
            double ca = Math.cos(a), sa = Math.sin(a);
            double ox = ex * ca + fx * sa, oy = ey * ca + fy * sa, oz = ez * ca + fz * sa;
            bx[i] = (float) (bx0 + ox * rad);
            by[i] = (float) (by0 + oy * rad);
            bz[i] = (float) (bz0 + oz * rad);
            mx[i] = (float) (mx0 + ox * rad * 0.82);
            my[i] = (float) (my0 + oy * rad * 0.82);
            mz[i] = (float) (mz0 + oz * rad * 0.82);
        }
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            // a side: foot to shoulder
            set(0, bx[i], by[i], bz[i], sp.u(0), sp.v(1));
            set(1, bx[j], by[j], bz[j], sp.u(1), sp.v(1));
            set(2, mx[j], my[j], mz[j], sp.u(1), sp.v(0.35f));
            set(3, mx[i], my[i], mz[i], sp.u(0), sp.v(0.35f));
            face(foot, 0.16f + (0.75f - 0.16f) * frost, alpha);
            be.quad(Layer.SHEET, q, col, light);
            be.quad(Layer.DEPTH, q, col, light); // solid ice: glow behind it stays behind it
            // its facet of the tip
            set(0, mx[i], my[i], mz[i], sp.u(0), sp.v(0.35f));
            set(1, mx[j], my[j], mz[j], sp.u(1), sp.v(0.35f));
            set(2, tx, ty, tz, sp.u(0.5f), sp.v(0));
            set(3, tx, ty, tz, sp.u(0.5f), sp.v(0));
            face(0.16f + (0.75f - 0.16f) * frost, 0.5f + (0.85f - 0.5f) * frost, alpha);
            be.quad(Layer.SHEET, q, col, light);
            be.quad(Layer.DEPTH, q, col, light);
        }
    }

    /**
     * The current quad's colours: its flat normal lit by the sky light, a sharp glint where it mirrors that light to the
     * eye, deep blue turned away, whiter edge-on; {@code low} and {@code high} frost its first two and last two corners.
     */
    private void face(float low, float high, float alpha) {
        float x0 = q[0], y0 = q[1], z0 = q[2];
        float e1x = q[5] - x0, e1y = q[6] - y0, e1z = q[7] - z0;
        float e2x = q[10] - x0, e2y = q[11] - y0, e2z = q[12] - z0;
        float nx = e1y * e2z - e1z * e2y, ny = e1z * e2x - e1x * e2z, nz = e1x * e2y - e1y * e2x;
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-9f) {
            nx = 0;
            ny = 1;
            nz = 0;
        } else {
            nx /= nl;
            ny /= nl;
            nz /= nl;
        }
        float mxp = (q[0] + q[5] + q[10]) / 3, myp = (q[1] + q[6] + q[11]) / 3, mzp = (q[2] + q[7] + q[12]) / 3;
        float vl = (float) Math.sqrt(mxp * mxp + myp * myp + mzp * mzp);
        float dx = vl < 1e-5f ? 0 : -mxp / vl, dy = vl < 1e-5f ? 1 : -myp / vl, dz = vl < 1e-5f ? 0 : -mzp / vl;
        float nv = nx * dx + ny * dy + nz * dz;
        if (nv < 0) { // light it as the side the eye sees
            nx = -nx;
            ny = -ny;
            nz = -nz;
            nv = -nv;
        }
        float lam = Math.max(0, nx * LX + ny * LY + nz * LZ);
        float rx = 2 * nv * nx - dx, ry = 2 * nv * ny - dy, rz = 2 * nv * nz - dz;
        float rl = rx * LX + ry * LY + rz * LZ;
        float spec = rl > 0 ? (float) Math.pow(rl, 24) : 0;
        float fres = (1 - nv) * (1 - nv);
        float k = Math.min(1, 0.08f + 0.7f * lam + 0.25f * fres);
        float r = (DEEP_R + (PALE_R - DEEP_R) * k) * tr, g = (DEEP_G + (PALE_G - DEEP_G) * k) * tg, b = (DEEP_B + (PALE_B - DEEP_B) * k) * tb;
        float white = Math.min(1, spec * 0.95f + fres * 0.3f);
        r += (1 - r) * white;
        g += (1 - g) * white;
        b += (1 - b) * white;
        float a = Math.min(0.97f, alpha * (0.7f + 0.3f * fres + 0.35f * spec));
        col[0] = col[1] = frost(r, g, b, a, low);
        col[2] = col[3] = frost(r, g, b, a, high);
    }

    private static int frost(float r, float g, float b, float a, float f) {
        return SheetPainter.argb(Math.min(1, a + 0.25f * f), r + (0.96f - r) * f, g + (0.98f - g) * f, b + (1f - b) * f);
    }

    private void set(int corner, float x, float y, float z, float u, float v) {
        int o = corner * 5;
        q[o] = x;
        q[o + 1] = y;
        q[o + 2] = z;
        q[o + 3] = u;
        q[o + 4] = v;
    }

    private static double h(long seed, long a, long b) {
        return Fx2Shapes.hash(seed, 9000 + a, b);
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }
}
