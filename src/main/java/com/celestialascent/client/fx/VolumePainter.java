package com.celestialascent.client.fx;

import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxBackend.Sprite;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.core.Fx2Shapes.VolumeStyle;

import java.util.Arrays;

/**
 * Draws volumes ({@link Fx2.Kind#VOLUME}): a field of flakes or streaks from {@link Fx2Shapes#volumeFlake} (a pure
 * function of the spec and the time, wrapping inside its cells, so every client sees the same field and nothing is kept
 * between frames), each a quad facing the camera and stretched along its motion (motion blur: a driving blizzard streaks,
 * rain is long thin lines, embers and star dust stay round), in the sorted {@link Layer#SHEET} (no depth written, under
 * the warning zones' lines). Snow and rain add a few veils: big soft curtains drifting with the wind, the gusts seen from
 * afar.
 *
 * <p>What is drawn: each quality draws a share of a cell's flakes (the lower qualities' are exactly some of the higher
 * ones'); within {@link #NEAR} blocks of the camera all of them, farther a thinning share ((NEAR / d)^2), each grown to
 * keep its share of the view (a far blizzard is a haze of streaks, not a few dots), so the cost does not grow with the
 * volume's size. A volume that would hold more than {@link #CAP_FULL} flakes at full share thins out from a nearer radius
 * instead, the same at every quality (each quality's cap is its share of that), so the far field stays, sparser, and the
 * qualities still nest. Flakes thin out toward the region's sides and
 * top, over its first and last ticks, inside the gusts' troughs, and to a quarter inside warning zones ({@link FxThin}).
 * Version independent (an {@link FxBackend}); one instance per thread.
 */
final class VolumePainter {
    /** Share of a style's flakes per cell each quality draws (nested): low, medium, high, ultra. */
    private static final float[] SHARE = {0.22f, 0.45f, 0.7f, 1f};
    /**
     * About the most flakes a volume draws at full share (ultra), its material's: snow all of it, rain three quarters, the
     * rest half. Each quality draws its share of that (the radius of full density is chosen for the full share, so it is
     * the same at every quality and their flakes nest); a hard stop at 15 % over it.
     */
    static final int CAP_FULL = 4600;
    /** The most veils per volume at each quality (snow and rain, full form only). */
    static final int[] VEILS = {0, 8, 16, 24};
    /** All flakes within this many blocks of the camera; farther a share (NEAR / d)^2, grown to keep their share of view. */
    static final double NEAR = 14;
    /** Snow and rain flakes farther than this draw a clump of streaks in one quad (several flakes for one). */
    static final double CLUMP = 4.5;
    /** Glowing flakes (embers, star dust, glints, sparks) farther than this draw as soft dots. */
    static final double GLOW_NEAR = 7;
    /** A veil field's cell (blocks): at most one veil per cell. */
    static final double VEIL_CELL = 9;

    private final double[] gust = new double[2], f = new double[Fx2Shapes.FLAKE];
    private final float[] q = new float[20];
    private final int[] c = new int[4];
    private int[] cellI = new int[256], cellJ = new int[256], cellK = new int[256];
    private long[] order = new long[256];

    /** Flakes per cell at a quality and form ({@code base} the style's own times the spec's density). */
    private static int perCell(Spec s, VolumeStyle st, FxQuality quality, FxForm form) {
        return (int) Math.ceil(st.perCell() * Fx2Shapes.volumeDensity(s) * share(quality, form) - 1e-9);
    }

    /** About the most flakes the volume draws at full share ({@link #CAP_FULL} by its material). */
    private static double full(Spec s) {
        return switch (s.material()) {
            case ICE -> CAP_FULL;
            case WATER -> CAP_FULL * 0.75;
            default -> CAP_FULL * 0.5;
        };
    }

    private static double share(FxQuality quality, FxForm form) {
        return form == FxForm.SILHOUETTE ? SHARE[0] * 0.5 : SHARE[quality.ordinal()];
    }

    /** The hard stop on a quality's flakes: its share of the full cap and 15 % more (the estimate counts on it). */
    private static int cap(Spec s, FxQuality quality, FxForm form) {
        return (int) Math.ceil(full(s) * share(quality, form) * 1.15);
    }

    private static boolean veiled(Spec s, FxQuality quality, FxForm form) {
        return form == FxForm.FULL && VEILS[quality.ordinal()] > 0
                && (s.material() == Fx2.Material.ICE || s.material() == Fx2.Material.WATER);
    }

    /** Cells along one axis from -half to +half (blocks) in steps of {@code cell}: first index and how many. */
    private static int first(double half, double cell) {
        return (int) Math.floor(-half / cell);
    }

    private static int count(double half, double cell) {
        return (int) Math.ceil(half / cell) - first(half, cell);
    }

    /**
     * The most vertices a volume draws at a quality and form: its cells' flakes at that share (never more than
     * {@link #CAP}), and its veils, four vertices each.
     */
    static int estimate(Spec s, FxQuality quality, FxForm form) {
        VolumeStyle st = Fx2Shapes.volumeStyle(s);
        double cell = st.cell(), hx = s.width(), hz = s.has(Fx2.BOX) ? s.inner() : s.width();
        long cells = (long) count(hx, cell) * count(hz, cell) * Math.max(1, (int) Math.ceil(s.height() / cell));
        long flakes = Math.min(cap(s, quality, form), cells * perCell(s, st, quality, form));
        int veils = veiled(s, quality, form) ? VEILS[quality.ordinal()] * (s.material() == Fx2.Material.ICE ? 2 : 1) : 0; // snow: and its haze
        return (int) (4 * (flakes + veils));
    }

    /**
     * Draws one volume {@code t} ticks into it, faded by {@code fade}, relative to the camera at {@code (cx, cy, cz)}, in
     * {@code light} (packed; snow, rain and ash are lit by the world, embers and motes glow). {@code thin} (or null) thins
     * the flakes inside warning zones. Returns the flakes drawn.
     */
    int paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, double cx, double cy, double cz, int light,
              FxThin thin) {
        VolumeStyle st = Fx2Shapes.volumeStyle(s);
        double life = Fx2Shapes.volumeLife(s, t) * fade;
        int nq = perCell(s, st, quality, form);
        double nFull = st.perCell() * Fx2Shapes.volumeDensity(s); // the full share's flakes per cell (the radius is chosen by them)
        if (life <= 0.002 || nq <= 0) return 0;
        Fx2Shapes.volumeGust(s, st, t, gust);
        double cell = st.cell(), fx = s.from().x, fy = s.from().y, fz = s.from().z;
        boolean box = s.has(Fx2.BOX);
        double hx = s.width(), hz = box ? s.inner() : s.width(), height = s.height(), inner = box ? 0 : s.inner();
        int i0 = first(hx, cell), ni = count(hx, cell), k0 = first(hz, cell), nk = count(hz, cell);
        int nj = Math.max(1, (int) Math.ceil(height / cell));
        // the cells that reach into the region, nearest to the camera first when they hold more than the cap
        int cells = 0;
        double expected = 0, halfDiag = cell * 0.87;
        for (int i = i0; i < i0 + ni; i++) {
            for (int k = k0; k < k0 + nk; k++) {
                double ax = fx + i * cell, az = fz + k * cell;
                if (!box) { // the cell's square against the ring
                    double nx = Math.max(ax, Math.min(fx, ax + cell)) - fx, nz = Math.max(az, Math.min(fz, az + cell)) - fz;
                    if (nx * nx + nz * nz > hx * hx) continue;
                    double far2 = Math.max(sq(ax - fx), sq(ax + cell - fx)) + Math.max(sq(az - fz), sq(az + cell - fz));
                    if (inner > 0 && far2 < inner * inner) continue;
                }
                for (int j = 0; j < nj; j++) {
                    double dx = ax + cell / 2 - cx, dy = fy + (j + 0.5) * cell - cy, dz = az + cell / 2 - cz;
                    double d = Math.max(0.01, Math.sqrt(dx * dx + dy * dy + dz * dz) - halfDiag);
                    double w = d < NEAR ? 1 : sq(NEAR / d);
                    if (nFull * w < 0.004) continue;
                    if (cells == cellI.length) grow();
                    cellI[cells] = i;
                    cellJ[cells] = j;
                    cellK[cells] = k;
                    order[cells] = ((long) Float.floatToIntBits((float) d) << 32) | cells;
                    cells++;
                    expected += nFull * w;
                }
            }
        }
        int cap = cap(s, quality, form);
        double most = full(s);
        // more than the full share's cap: thin out from a nearer radius (the same at every quality), so the far field stays
        // (sparser, its flakes grown) and each quality about meets its share of the cap, nearest first (the cap stops it)
        double nearR = NEAR;
        if (expected > most) {
            Arrays.sort(order, 0, cells); // distances are positive: their float bits sort as they do
            double lo = 1, hi = NEAR;
            for (int it = 0; it < 12; it++) {
                double mid = 0.5 * (lo + hi), e = 0;
                for (int o = 0; o < cells; o++) {
                    double dd = Float.intBitsToFloat((int) (order[o] >>> 32));
                    e += nFull * (dd < mid ? 1 : sq(mid / dd));
                }
                if (e > most) hi = mid;
                else lo = mid;
            }
            nearR = lo;
        }
        this.nearR = nearR;
        // the wind's direction (for the gusts' curtains) and how far the air has moved
        double wx = s.to().x - fx, wz = s.to().z - fz, wl = Math.sqrt(wx * wx + wz * wz);
        double wnx = wl > 1e-6 ? wx / wl : 1, wnz = wl > 1e-6 ? wz / wl : 0, moved = wl / 20 * gust[0];
        boolean curtains = st.gust() >= 0.5;
        double edgeW = Math.max(0.5, Math.min(2.5, 0.2 * Math.min(hx, hz))), topW = Math.max(0.5, Math.min(2.5, 0.25 * height));
        Fx2.Material mat = s.material();
        Sprite flake = be.sprite(FxSprites.FLAKE), glow = be.sprite(FxSprites.GLOW);
        clumpSprite = mat == Fx2.Material.ICE ? be.sprite(FxSprites.SNOW_CLUMP) : mat == Fx2.Material.WATER ? be.sprite(FxSprites.RAIN_CLUMP) : null;
        int drawn = 0;
        long seed = s.seed();
        for (int o = 0; o < cells && drawn < cap; o++) {
            int idx = (int) order[o];
            int ci = cellI[idx], cj = cellJ[idx], ck = cellK[idx];
            double ox = fx + ci * cell, oy = fy + cj * cell, oz = fz + ck * cell;
            long cs = Fx2Shapes.volumeCell(s, ci, cj, ck);
            boolean zoned = thin != null && thin.touches(ox - 2, oz - 2, ox + cell + 2, oz + cell + 2);
            double near = Math.max(0.01, Float.intBitsToFloat((int) (order[o] >>> 32)));
            double best = life * (near < nearR ? 1 : sq(nearR / near)); // the most a flake of this cell can keep
            if (curtains) curtainCorners(ox, oy, oz, cell, fx, fy, fz, wnx, wnz, moved, seed);
            for (int n = 0; n < nq && drawn < cap; n++) {
                long h1 = Fx2Shapes.volumeFlakeHash(cs, n), h2 = Fx2Shapes.volumeFlakeHash2(h1);
                if (Fx2Shapes.volumeFlakeKey(h1, h2) >= best) continue; // cheap: a far cell's flakes mostly stop here
                Fx2Shapes.volumeFlake(s, st, h1, h2, ox, oy, oz, t, gust, f);
                double x = f[Fx2Shapes.FX], y = f[Fx2Shapes.FY], z = f[Fx2Shapes.FZ];
                double dx = x - fx, dy = y - fy, dz = z - fz;
                if (dy < 0 || dy > height) continue;
                double side;
                if (box) {
                    side = Math.min(hx - Math.abs(dx), hz - Math.abs(dz));
                } else {
                    double r = Math.sqrt(dx * dx + dz * dz);
                    side = hx - r;
                    if (inner > 0) side = Math.min(side, r - inner);
                }
                if (side < 0) continue;
                double px = x - cx, py = y - cy, pz = z - cz, d = Math.sqrt(px * px + py * py + pz * pz);
                if (d < 0.3) continue;
                double keep = life * Fx2Shapes.smooth(0, edgeW, side) * Fx2Shapes.smooth(0, topW, height - dy)
                        * (d < nearR ? 1 : sq(nearR / d));
                if (zoned) keep *= thin.factor(x, y, z);
                if (curtains && keep > f[Fx2Shapes.FHASH]) keep *= curtain((x - ox) / cell, (y - oy) / cell, (z - oz) / cell);
                if (f[Fx2Shapes.FHASH] >= keep) continue;
                flake(be, s, st, mat, t, px, py, pz, d, dy / Math.max(height, 1e-3), flake, glow, light);
                drawn++;
            }
        }
        if (veiled(s, quality, form)) veils(be, s, st, t, life, cx, cy, cz, light, VEILS[quality.ordinal()]);
        return drawn;
    }

    /** One flake: a quad facing the camera, stretched along its motion, coloured as its material is. */
    /** This volume's clump sprite (snow, rain), or null. */
    private Sprite clumpSprite;
    /** This frame's radius of full density (NEAR, or nearer when the volume holds more than its cap). */
    private double nearR = NEAR;
    /** The gusts' curtains at a cell's eight corners (x fastest, then y, then z), interpolated for its flakes. */
    private final double[] corner = new double[8];

    /**
     * The gusts' curtains at a cell's corners: denser and thinner bands of snow or rain, a noise drifting with the air
     * (along the wind it moves as far as the air has, across it and up it stays): the share of flakes kept, 0.28 to 1.
     * Worked out per cell and interpolated for its flakes (the bands are much larger than a cell).
     */
    private void curtainCorners(double ox, double oy, double oz, double cell, double fx, double fy, double fz, double wnx, double wnz,
                                double moved, long seed) {
        for (int k = 0; k < 8; k++) {
            double x = ox + ((k & 1) == 0 ? 0 : cell) - fx, y = oy + ((k & 2) == 0 ? 0 : cell) - fy, z = oz + ((k & 4) == 0 ? 0 : cell) - fz;
            double along = x * wnx + z * wnz - moved, across = -x * wnz + z * wnx;
            double nz = Fx2Shapes.noise(along * 0.075, across * 0.05, y * 0.06 + 3.5, seed);
            corner[k] = 0.28 + 0.72 * Fx2Shapes.smooth(-0.4, 0.45, nz);
        }
    }

    /** The curtains at a place inside the cell (its share along each axis, 0 to 1). */
    private double curtain(double u, double v, double w) {
        double[] k = corner;
        double a = k[0] + (k[1] - k[0]) * u, b = k[2] + (k[3] - k[2]) * u, c0 = k[4] + (k[5] - k[4]) * u, d0 = k[6] + (k[7] - k[6]) * u;
        double lo = a + (b - a) * v, hi = c0 + (d0 - c0) * v;
        return lo + (hi - lo) * w;
    }

    private void flake(FxBackend be, Spec s, VolumeStyle st, Fx2.Material mat, double t, double px, double py, double pz, double d,
                       double up, Sprite flake, Sprite glow, int light) {
        double vx = f[Fx2Shapes.FVX], vy = f[Fx2Shapes.FVY], vz = f[Fx2Shapes.FVZ];
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        // a far flake grows (both ways) as it thins out, so the far field keeps its share of the view
        boolean glowing = mat == Fx2.Material.LAVA || mat == Fx2.Material.NEBULA || mat == Fx2.Material.LIGHT;
        double grow = d > nearR ? Math.min(glowing ? 3.5 : 3, d / nearR) : 1;
        double size = f[Fx2Shapes.FSIZE] * grow;
        double len = st.exposure() > 0 ? Fx2Shapes.clamp(speed * st.exposure() * grow, size, Fx2Shapes.STREAK_MAX) : size;
        double h = f[Fx2Shapes.FHASH], ph = f[Fx2Shapes.FPHASE], u01 = ph / (2 * Math.PI);
        float near = (float) Fx2Shapes.smooth(0.3, 1.4, d);
        float a, r, g, b;
        int lit = light;
        Sprite sprite = flake;
        switch (mat) {
            case ICE -> { // snow: white, the long streaks a little fainter (their light spread over their length)
                a = (float) ((0.75 + 0.25 * u01) * Fx2Shapes.clamp(2.6 * size / len, 0.72, 1));
                r = 0.96f;
                g = 0.975f;
                b = 1f;
            }
            case WATER -> { // rain: pale grey-blue lines
                a = (float) (0.42 + 0.25 * u01);
                r = 0.86f;
                g = 0.89f;
                b = 0.94f;
            }
            case LAVA -> {
                if (u01 < 0.28) { // ash: grey flecks, lit by the world
                    a = 0.5f;
                    r = 0.3f;
                    g = 0.285f;
                    b = 0.275f;
                    size *= 1.25;
                    len = size;
                } else { // embers: hot near the ground, cooling and fading as they rise; flickering
                    double heat = Fx2Shapes.clamp(1 - 0.7 * up - 0.3 * h, 0, 1);
                    double flick = 0.5 + 0.5 * Math.sin(t * (0.35 + 0.5 * u01) + 7 * ph);
                    a = (float) ((0.55 + 0.45 * flick * flick) * (1 - 0.55 * up * up));
                    r = 1f;
                    g = (float) (0.32 + 0.52 * heat);
                    b = (float) (0.06 + 0.32 * heat * heat);
                    lit = FxBackend.FULL_BRIGHT;
                    sprite = glow;
                }
            }
            case NEBULA -> { // star dust: soft motes in nebula colours, twinkling
                int k = (int) (u01 * 4) & 3;
                float[][] pal = {{0.72f, 0.52f, 1f}, {1f, 0.6f, 0.84f}, {0.55f, 0.92f, 1f}, {1f, 0.97f, 0.92f}};
                double tw = Math.pow(Math.max(0, Math.sin(t * 0.22 * (1 + h) + ph)), 3);
                a = (float) (0.5 + 0.5 * tw);
                r = pal[k][0];
                g = pal[k][1];
                b = pal[k][2];
                lit = FxBackend.FULL_BRIGHT;
                sprite = glow;
            }
            case VOID -> {
                if (u01 < 0.22) { // a violet spark
                    double tw = Math.pow(Math.max(0, Math.sin(t * 0.3 * (1 + h) + ph)), 2);
                    a = (float) (0.35 + 0.6 * tw);
                    r = 0.72f;
                    g = 0.42f;
                    b = 1f;
                    size *= 0.55;
                    len = size;
                    sprite = glow;
                } else { // a dark mote, swallowing light
                    a = 0.72f;
                    r = 0.055f;
                    g = 0.02f;
                    b = 0.085f;
                }
                lit = FxBackend.FULL_BRIGHT;
            }
            default -> { // light: gold glints
                double tw = Math.pow(Math.max(0, Math.sin(t * 0.25 * (1 + h) + ph)), 3);
                a = (float) (0.5 + 0.5 * tw);
                r = 1f;
                g = 0.86f;
                b = 0.5f;
                lit = FxBackend.FULL_BRIGHT;
                sprite = glow;
            }
        }
        a *= near;
        if (a < 0.01f) return;
        if (sprite == glow && d > GLOW_NEAR) sprite = flake; // a far spark is a dot: the glow's thin falloff vanishes in small mips
        if (clumpSprite != null && d > CLUMP) { // far: a clump of streaks in one quad, wider for the flakes it holds
            sprite = clumpSprite;
            size *= mat == Fx2.Material.WATER ? 3.2 : 2.6;
            a = Math.min(1, a * 1.1f);
        }
        // along its motion (up for a round one), and across it facing the camera
        double ax, ay, az;
        if (len > size * 1.05 && speed > 1e-4) {
            ax = vx / speed;
            ay = vy / speed;
            az = vz / speed;
        } else {
            ax = 0;
            ay = 1;
            az = 0;
        }
        double sx = ay * pz - az * py, sy = az * px - ax * pz, sz = ax * py - ay * px, sl = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-6) { // looking straight along it: any side
            sx = 1;
            sy = sz = 0;
            sl = 1;
        }
        double hw = size / 2 / sl, hl = len / 2;
        sx *= hw;
        sy *= hw;
        sz *= hw;
        float x0 = (float) (px - ax * hl), y0 = (float) (py - ay * hl), z0 = (float) (pz - az * hl);
        float x1 = (float) (px + ax * hl), y1 = (float) (py + ay * hl), z1 = (float) (pz + az * hl);
        put(0, x0 - (float) sx, y0 - (float) sy, z0 - (float) sz, sprite.u0(), sprite.v0());
        put(1, x1 - (float) sx, y1 - (float) sy, z1 - (float) sz, sprite.u0(), sprite.v1());
        put(2, x1 + (float) sx, y1 + (float) sy, z1 + (float) sz, sprite.u1(), sprite.v1());
        put(3, x0 + (float) sx, y0 + (float) sy, z0 + (float) sz, sprite.u1(), sprite.v0());
        c[0] = c[1] = c[2] = c[3] = SheetPainter.argb(a, r, g, b);
        be.quad(Layer.SHEET, q, c, lit);
    }

    /**
     * Snow's and rain's veils: big soft curtains (a streaky texture) drifting with the wind through the volume, one per
     * {@link #VEIL_CELL} cell at most, faint, gone within a few blocks of the camera: the gusts and sheets seen from
     * afar. Each faces the camera about its motion (rain's slant, snow's drive).
     */
    private void veils(FxBackend be, Spec s, VolumeStyle st, double t, double life, double cx, double cy, double cz, int light,
                       int limit) {
        boolean rain = s.material() == Fx2.Material.WATER;
        Sprite sprite = be.sprite(rain ? FxSprites.RAIN_VEIL : FxSprites.SNOW_VEIL);
        haze = be.sprite(FxSprites.GLOW);
        double cell = VEIL_CELL, fx = s.from().x, fy = s.from().y, fz = s.from().z;
        boolean box = s.has(Fx2.BOX);
        double hx = s.width(), hz = box ? s.inner() : s.width(), height = s.height();
        double wx = (s.to().x - fx) / 20, wy = (s.to().y - fy) / 20 + st.fall() / 20, wz = (s.to().z - fz) / 20;
        double ml = Math.sqrt(wx * wx + wy * wy + wz * wz);
        double ax = ml > 1e-6 ? wx / ml : 0, ay = ml > 1e-6 ? wy / ml : 1, az = ml > 1e-6 ? wz / ml : 0;
        double along = rain ? 8 : 8, acrossW = rain ? 5.2 : 5.2;
        int i0 = first(hx, cell), ni = count(hx, cell), k0 = first(hz, cell), nk = count(hz, cell);
        int nj = Math.max(1, (int) Math.ceil(height / cell));
        // a veil drifts with the wind (not with its flakes' fall: its texture is the falling), fading where it wraps
        double moveX = (s.to().x - fx) / 20 * gust[0] * 0.9, moveY = (s.to().y - fy) / 20 * gust[0] * 0.9,
                moveZ = (s.to().z - fz) / 20 * gust[0] * 0.9;
        int drawn = 0;
        for (int i = i0; i < i0 + ni && drawn < limit; i++) {
            for (int k = k0; k < k0 + nk && drawn < limit; k++) {
                for (int j = 0; j < nj && drawn < limit; j++) {
                    long h = Fx2Shapes.volumeCell(s, 1000 + i, 1000 + j, 1000 + k);
                    double h1 = (h & 0xFFFF) / 65536.0, h2 = (h >>> 16 & 0xFFFF) / 65536.0, h3 = (h >>> 32 & 0xFFFF) / 65536.0,
                            h4 = (h >>> 48 & 0xFFFF) / 65536.0;
                    double lx = cell * h1 + moveX, ly = cell * h2 + moveY, lz = cell * h3 + moveZ;
                    lx -= cell * Math.floor(lx / cell);
                    ly -= cell * Math.floor(ly / cell);
                    lz -= cell * Math.floor(lz / cell);
                    double wrap = Fx2Shapes.smooth(0, 1.5, Math.min(lx, cell - lx)) * Fx2Shapes.smooth(0, 1.5, Math.min(lz, cell - lz))
                            * (Math.abs(moveY) > 1e-3 ? Fx2Shapes.smooth(0, 1.5, Math.min(ly, cell - ly)) : 1);
                    double x = fx + i * cell + lx, y = fy + j * cell + ly, z = fz + k * cell + lz;
                    double dx = x - fx, dy = y - fy, dz = z - fz;
                    double side = box ? Math.min(hx - Math.abs(dx), hz - Math.abs(dz)) : hx - Math.sqrt(dx * dx + dz * dz);
                    if (!box && s.inner() > 0) side = Math.min(side, Math.sqrt(dx * dx + dz * dz) - s.inner());
                    if (side < 1.5 || dy < 1.5 || dy > height - 1.5) continue;
                    double px = x - cx, py = y - cy, pz = z - cz, d = Math.sqrt(px * px + py * py + pz * pz);
                    double base = life * wrap * Fx2Shapes.smooth(3, 7, d) * Fx2Shapes.smooth(1.5, 2.5, side);
                    float a = (float) ((rain ? 0.7 : 0.85) * (0.7 + 0.3 * h4) * base);
                    if (a < 0.01f) continue;
                    double sx = ay * pz - az * py, sy = az * px - ax * pz, sz = ax * py - ay * px, sl = Math.sqrt(sx * sx + sy * sy + sz * sz);
                    if (sl < 1e-6) continue;
                    double hw = acrossW / 2 / sl, hl = along / 2;
                    sx *= hw;
                    sy *= hw;
                    sz *= hw;
                    float x0 = (float) (px - ax * hl), y0 = (float) (py - ay * hl), z0 = (float) (pz - az * hl);
                    float x1 = (float) (px + ax * hl), y1 = (float) (py + ay * hl), z1 = (float) (pz + az * hl);
                    // snow's streaks run along u, rain's along v: both along the motion
                    if (rain) {
                        put(0, x0 - (float) sx, y0 - (float) sy, z0 - (float) sz, sprite.u0(), sprite.v0());
                        put(1, x1 - (float) sx, y1 - (float) sy, z1 - (float) sz, sprite.u0(), sprite.v1());
                        put(2, x1 + (float) sx, y1 + (float) sy, z1 + (float) sz, sprite.u1(), sprite.v1());
                        put(3, x0 + (float) sx, y0 + (float) sy, z0 + (float) sz, sprite.u1(), sprite.v0());
                    } else {
                        put(0, x0 - (float) sx, y0 - (float) sy, z0 - (float) sz, sprite.u0(), sprite.v0());
                        put(1, x1 - (float) sx, y1 - (float) sy, z1 - (float) sz, sprite.u1(), sprite.v0());
                        put(2, x1 + (float) sx, y1 + (float) sy, z1 + (float) sz, sprite.u1(), sprite.v1());
                        put(3, x0 + (float) sx, y0 + (float) sy, z0 + (float) sz, sprite.u0(), sprite.v1());
                    }
                    c[0] = c[1] = c[2] = c[3] = rain ? SheetPainter.argb(a, 0.8f, 0.84f, 0.9f) : SheetPainter.argb(a, 0.97f, 0.98f, 1f);
                    be.quad(Layer.SHEET, q, c, light);
                    if (!rain) haze(be, px, py, pz, d, (float) (0.2 * base), light);
                    drawn++;
                }
            }
        }
    }

    /** A soft white haze card facing the camera round a veil (7 blocks across): many of them make a blizzard's column. */
    private void haze(FxBackend be, double px, double py, double pz, double d, float alpha, int light) {
        if (alpha < 0.01f || d < 1e-3) return;
        Sprite g = haze;
        double vx = px / d, vy = py / d, vz = pz / d;
        double rx = -vz, rz = vx, rl = Math.sqrt(rx * rx + rz * rz);
        if (rl < 1e-4) return;
        rx /= rl;
        rz /= rl;
        double ux = -rz * vy, uy = rz * vx - rx * vz, uz = rx * vy, r = 3.5;
        put(0, (float) (px - (rx + ux) * r), (float) (py - uy * r), (float) (pz - (rz + uz) * r), g.u0(), g.v0());
        put(1, (float) (px + (rx - ux) * r), (float) (py - uy * r), (float) (pz + (rz - uz) * r), g.u1(), g.v0());
        put(2, (float) (px + (rx + ux) * r), (float) (py + uy * r), (float) (pz + (rz + uz) * r), g.u1(), g.v1());
        put(3, (float) (px - (rx - ux) * r), (float) (py + uy * r), (float) (pz - (rz - uz) * r), g.u0(), g.v1());
        c[0] = c[1] = c[2] = c[3] = SheetPainter.argb(alpha, 0.95f, 0.97f, 1f);
        be.quad(Layer.SHEET, q, c, light);
    }

    private Sprite haze;

    private void grow() {
        int n = cellI.length * 2;
        cellI = Arrays.copyOf(cellI, n);
        cellJ = Arrays.copyOf(cellJ, n);
        cellK = Arrays.copyOf(cellK, n);
        order = Arrays.copyOf(order, n);
    }

    private void put(int k, float x, float y, float z, float u, float v) {
        q[k * 5] = x;
        q[k * 5 + 1] = y;
        q[k * 5 + 2] = z;
        q[k * 5 + 3] = u;
        q[k * 5 + 4] = v;
    }

    private static double sq(double v) {
        return v * v;
    }
}
