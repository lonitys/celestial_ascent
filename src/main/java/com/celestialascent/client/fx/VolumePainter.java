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
 * between frames but bookkeeping), each a quad facing the camera and stretched along its motion (motion blur: a driving
 * blizzard streaks, rain is long thin lines, embers and star dust stay round), in the sorted {@link Layer#SHEET} (no depth
 * written, under the warning zones' lines). Snow and rain add a few veils (big soft curtains drifting with the wind,
 * spread evenly over the volume) and, seen from outside, haze slices: a few soft sheets across the view through the
 * volume, so a blizzard reads as a wall of driving snow and rain as a grey curtain ({@link #slices}).
 *
 * <p>What is drawn: each quality draws a share of a cell's flakes, and the lower qualities' are exactly some of the higher
 * ones': a cell's flakes come in strata (a silhouette's, then what low adds, medium, high, ultra), and inside a stratum
 * their numbers are spread evenly over 0 to 1 and rise with their index, so a flake is kept where its number lies under
 * its keep (the thinning below) and the first one past it ends the stratum: a far cell costs a hash or two, not all its
 * flakes. Within {@link #NEAR} blocks of the camera all of them, farther a thinning share ((NEAR / d)^2), each grown to
 * keep its share of the view, and inside the gusts' troughs. A volume that would hold more than {@link #CAP_FULL} flakes
 * at full share thins out from a nearer radius instead (the same at every quality, the volume's own: worked out once, for
 * a camera standing in it).
 * Only the cells in view are visited, the nearest {@link #MAX_VISIT} at most, and at most {@link #CANDIDATES} times the
 * cap's flakes are worked out: a volume's cost is bounded whatever its size ({@link #estimate} counts it). Flakes grow
 * faint toward the region's sides and top, over its first and last ticks, and to a quarter just over warning zones and
 * on the line of sight to them ({@link FxThin}); each fades in and out over a narrow band of its keep, at the swaps to a
 * far quad and where it wraps inside its cell, so nothing pops as the camera moves or the flakes fly.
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
    /** Snow and rain flakes farther than this draw a clump of streaks in one quad (cross-faded over a block each side). */
    static final double CLUMP = 4.5;
    /** Glowing flakes (embers, star dust, glints, sparks) farther than this draw as soft dots (cross-faded likewise). */
    static final double GLOW_NEAR = 7;
    /** Half the width of the cross-fade at a swap of sprite (blocks): the flakes in it draw both quads. */
    static final double SWAP_BAND = 0.5;
    /** A veil field's cell (blocks): at most one veil per cell. */
    static final double VEIL_CELL = 9;
    /**
     * A flake fades in over this much of its keep (its number from keep - FADE to keep): no flake switches on or off as
     * the camera moves (its keep falls with distance) or the curtains drift.
     */
    static final double FADE = 0.08;
    /** The most cells a volume visits in a frame: the nearest in view. */
    static final int MAX_VISIT = 1500;
    /** The most flakes a volume works out in a frame, as a multiple of its quality's cap (the rest are thinned away). */
    static final int CANDIDATES = 3;
    /**
     * What visiting one cell costs, in vertices of the frame's budget (a cell's hashes and tests against the painting of
     * a vertex, measured: about a quad's worth), so a huge volume's bookkeeping counts in the budget too.
     */
    static final double CELL_COST = 3;
    /** Haze slices across the view through a snow or rain volume seen from outside (every quality, not a silhouette). */
    static final int SLICES = 7;
    /** Even columns of a haze slice (its alpha falls to 0 at both ends of its chord), before the texture's seams. */
    static final int SLICE_COLUMNS = 6;
    /** Blocks per repeat of the haze texture on a slice. */
    static final double HAZE_TILE = 8;
    /**
     * How much a block of snow or rain hides behind it (per block, times the density): a slice hides 1 - exp(-sigma ds) of
     * what is behind it on average over its texture (whose mean alpha is {@link #SNOW_HAZE_ALPHA}, {@link #RAIN_HAZE_ALPHA}),
     * so a blizzard of radius 10 hides three quarters of what is behind its middle.
     */
    static final double SNOW_SIGMA = 0.07, RAIN_SIGMA = 0.07;
    /** The haze textures' mean alpha (fx_snow_haze, fx_rain_haze). */
    static final double SNOW_HAZE_ALPHA = 0.648, RAIN_HAZE_ALPHA = 0.606;
    /**
     * How bright the sky is this frame (0 night, 1 full day; {@code FxPainters#daylight}): by day rain's streaks are a
     * darker grey and fuller, and its curtain seen from outside denser, so a storm reads against a bright sky.
     */
    float daylight;
    /** By full day: how much fuller rain's streaks are, and how much denser its curtain (haze slices). */
    static final float RAIN_DAY_ALPHA = 0.6f, RAIN_DAY_HAZE = 0.7f;

    /** Star dust's colours (by a flake's own number). */
    private static final float[][] DUST = {{0.72f, 0.52f, 1f}, {1f, 0.6f, 0.84f}, {0.55f, 0.92f, 1f}, {1f, 0.97f, 0.92f}};
    /** Star dust's colour this volume ({@code Spec.color}, 0: the nebula colours): its motes in it, a quarter white-hot. */
    private int dustTint;

    /** What one volume keeps between frames: its field (radius of full density, flakes seen) and its veils, once. */
    static final class State {
        Field field;
        /** The veils' cells (packed i, j, k), the lowest ranked first; null until worked out. */
        int[] veils;
    }

    private final double[] gust = new double[2], f = new double[Fx2Shapes.FLAKE];
    private final float[] q = new float[20];
    private final int[] c = new int[4];
    private final int[] strata = new int[6];
    private int[] cellI = new int[256], cellJ = new int[256], cellK = new int[256];
    private long[] order = new long[256];
    /** Cells per distance bin (half a block each): the radius of full density and the nearest cells in view. */
    private final int[] hist = new int[512];
    /** The haze slices' columns and rows (the even ones and the texture's seams). */
    private final double[] sx = new double[64], sy = new double[64];
    private final float[] sa = new float[64 * 64];

    /** Grid lines along one axis from -half to +half (blocks) in steps of {@code cell}: first index and how many. */
    private static int first(double half, double cell) {
        return (int) Math.floor(-half / cell);
    }

    private static int count(double half, double cell) {
        return (int) Math.ceil(half / cell) - first(half, cell);
    }

    /** The full share's flakes per cell (the style's own times the spec's density): the radius is chosen by them. */
    private static double full(Spec s, VolumeStyle st) {
        return st.perCell() * Fx2Shapes.volumeDensity(s);
    }

    /**
     * The strata of a cell's flakes into {@code out}: index 0, then where the silhouette's, low's, medium's, high's and
     * ultra's flakes end (each quality draws the first of them up to its own).
     */
    private static void strata(double nFull, int[] out) {
        out[0] = 0;
        out[1] = (int) Math.ceil(nFull * SHARE[0] * 0.5 - 1e-9);
        for (int i = 0; i < 4; i++) out[i + 2] = Math.max(out[i + 1], (int) Math.ceil(nFull * SHARE[i] - 1e-9));
    }

    /** The last stratum a quality and form draws ({@link #strata}). */
    private static int top(FxQuality quality, FxForm form) {
        return form == FxForm.SILHOUETTE ? 1 : quality.ordinal() + 2;
    }

    /** Flakes per cell at a quality and form. */
    private static int perCell(Spec s, VolumeStyle st, FxQuality quality, FxForm form) {
        return (int) Math.ceil(full(s, st) * share(quality, form) - 1e-9);
    }

    /** About the most flakes the volume draws at full share ({@link #CAP_FULL} by its material). */
    private static double most(Spec s) {
        return switch (s.material()) {
            case ICE -> CAP_FULL;
            case WATER, CLOUD -> CAP_FULL * 0.75;
            default -> CAP_FULL * 0.5;
        };
    }

    private static double share(FxQuality quality, FxForm form) {
        return form == FxForm.SILHOUETTE ? SHARE[0] * 0.5 : SHARE[quality.ordinal()];
    }

    /**
     * The hard stop on a quality's flakes (the estimate counts on it): its share of the flakes a camera in the volume
     * sees ({@link Field#seen}, a quarter over), never more than its share of the full cap and 15 % more.
     */
    private static int cap(Spec s, Field field, FxQuality quality, FxForm form) {
        double share = share(quality, form);
        return (int) Math.min(Math.ceil(most(s) * share * 1.15), Math.ceil(field.seen() * share) + 16);
    }

    static int capForTests(Spec s, FxQuality quality, FxForm form) {
        return cap(s, field(s), quality, form);
    }

    private static boolean snowOrRain(Spec s) {
        return s.material() == Fx2.Material.ICE || rain(s.material());
    }

    /** Rain: water's, and the storm cloud's (rain under a dark sky, its own gloom: {@code Fx2Shapes.STORM_RAIN}). */
    static boolean rain(Fx2.Material m) {
        return m == Fx2.Material.WATER || m == Fx2.Material.CLOUD;
    }

    private static boolean veiled(Spec s, FxQuality quality, FxForm form) {
        return form == FxForm.FULL && VEILS[quality.ordinal()] > 0 && snowOrRain(s);
    }

    private static boolean sliced(Spec s, FxForm form) {
        return form != FxForm.SILHOUETTE && snowOrRain(s);
    }

    /** The region's cells: columns (i, k) by rows j. */
    private static long cells(Spec s, VolumeStyle st) {
        double cell = st.cell(), hx = s.width(), hz = s.has(Fx2.BOX) ? s.inner() : s.width();
        return (long) count(hx, cell) * count(hz, cell) * Math.max(1, (int) Math.ceil(s.height() / cell));
    }

    /** The widest chord across the region's footprint (blocks). */
    private static double widest(Spec s) {
        return s.has(Fx2.BOX) ? 2 * Math.hypot(s.width(), s.inner()) : 2 * s.width();
    }

    /** The most quads one haze slice draws: its even columns and the texture's seams across, its rows and seams up. */
    private static int sliceQuads(Spec s) {
        int cols = SLICE_COLUMNS + 1 + (int) Math.ceil(widest(s) / HAZE_TILE) + 1;
        int rows = 3 + (int) Math.ceil(s.height() / HAZE_TILE) + 1;
        return (cols - 1) * (rows - 1);
    }

    /**
     * The most flakes that can lie in a sprite swap's cross-fade band at a quality (they draw two quads): the band's
     * shell round the camera ({@link #SWAP_BAND} each side of {@link #CLUMP} or {@link #GLOW_NEAR}) in cells, times a
     * cell's flakes, and half again (the flakes lie where their hashes put them).
     */
    private static long band(Spec s, VolumeStyle st, FxQuality quality, FxForm form) {
        double at = snowOrRain(s) ? CLUMP : GLOW_NEAR, a = at - SWAP_BAND, b = at + SWAP_BAND;
        double shell = 4 / 3.0 * Math.PI * (b * b * b - a * a * a);
        return (long) Math.ceil(1.5 * shell / (st.cell() * st.cell() * st.cell()) * perCell(s, st, quality, form));
    }

    /**
     * What a volume costs at a quality and form, in the budget's vertices: its flakes at that share (never more than its
     * cap), a second quad for those in a swap's cross-fade band, its veils (four vertices each, snow's twice with their
     * haze), its haze slices, and the cells it visits ({@link #CELL_COST} each, at most {@link #MAX_VISIT}).
     */
    static int estimate(Spec s, FxQuality quality, FxForm form) {
        VolumeStyle st = Fx2Shapes.volumeStyle(s);
        long cells = cells(s, st), flakes = Math.min(cap(s, field(s), quality, form), cells * perCell(s, st, quality, form));
        long quads = flakes + Math.min(flakes, band(s, st, quality, form));
        int veils = veiled(s, quality, form) ? VEILS[quality.ordinal()] * (s.material() == Fx2.Material.ICE ? 2 : 1) : 0;
        long slices = sliced(s, form) ? (long) SLICES * sliceQuads(s) : 0;
        return (int) (4 * (quads + veils + slices) + Math.ceil(Math.min(MAX_VISIT, cells) * CELL_COST));
    }

    /**
     * Draws one volume {@code t} ticks into it, faded by {@code fade}, relative to the camera at {@code (cx, cy, cz)}, in
     * {@code light} (packed; snow, rain and ash are lit by the world, embers and motes glow). {@code thin} (or null) thins
     * the flakes over warning zones and on the line of sight to them, {@code view} (or null: none culled) is the frustum,
     * {@code state} (or null) what this volume keeps between frames. Returns the flake quads drawn.
     */
    int paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, double cx, double cy, double cz, int light,
              FxThin thin, FxView view, State state) {
        VolumeStyle st = Fx2Shapes.volumeStyle(s);
        double life = Fx2Shapes.volumeLife(s, t) * fade;
        double nFull = full(s, st);
        strata(nFull, strata);
        int top = top(quality, form);
        if (life < 0.01 || strata[top] <= 0) return 0;
        Fx2Shapes.volumeGust(s, st, t, gust);
        if (thin != null) thin.camera(cx, cy, cz);
        double cell = st.cell(), fx = s.from().x, fy = s.from().y, fz = s.from().z;
        boolean box = s.has(Fx2.BOX);
        double hx = s.width(), hz = box ? s.inner() : s.width(), height = s.height(), inner = box ? 0 : s.inner();
        int i0 = first(hx, cell), ni = count(hx, cell), k0 = first(hz, cell), nk = count(hz, cell);
        int nj = Math.max(1, (int) Math.ceil(height / cell));
        // the radius of full density: the volume's own, never the camera's (moving or turning never changes a flake's keep)
        Field field = state != null && state.field != null ? state.field : field(s);
        if (state != null) state.field = field;
        double nearR = field.nearR();
        this.nearR = nearR;
        // the cells in view that may hold a flake, by distance (a column first, then its cells)
        int cells = 0;
        double halfDiag = cell * 0.87;
        double margin = 2; // a streak's half length and a far clump's half width
        Arrays.fill(hist, 0);
        for (int i = i0; i < i0 + ni; i++) {
            for (int k = k0; k < k0 + nk; k++) {
                double ax = fx + i * cell, az = fz + k * cell;
                if (!box && !inRing(ax, az, cell, fx, fz, hx, inner)) continue;
                if (view != null && !view.sees(ax - cx - margin, fy - cy - margin, az - cz - margin, ax + cell - cx + margin,
                        fy + nj * cell - cy + margin, az + cell - cz + margin)) continue;
                for (int j = 0; j < nj; j++) {
                    double oy = fy + j * cell;
                    if (view != null && nj > 1 && !view.sees(ax - cx - margin, oy - cy - margin, az - cz - margin, ax + cell - cx + margin,
                            oy + cell - cy + margin, az + cell - cz + margin)) continue;
                    double dx = ax + cell / 2 - cx, dy = oy + cell / 2 - cy, dz = az + cell / 2 - cz;
                    double d = Math.max(0.01, Math.sqrt(dx * dx + dy * dy + dz * dz) - halfDiag);
                    if (nFull * (d < nearR ? 1 : sq(nearR / d)) < 0.004) continue;
                    if (cells == cellI.length) grow();
                    cellI[cells] = i;
                    cellJ[cells] = j;
                    cellK[cells] = k;
                    order[cells] = ((long) Float.floatToIntBits((float) d) << 32) | cells;
                    hist[Math.min(hist.length - 1, (int) (d * 2))]++;
                    cells++;
                }
            }
        }
        // more than MAX_VISIT in view: only the nearest (the bins up to where they add up to it)
        if (cells > MAX_VISIT) {
            int sum = 0, bin = 0;
            while (bin < hist.length && sum + hist[bin] <= MAX_VISIT) sum += hist[bin++];
            int kept = 0;
            for (int o = 0; o < cells; o++) {
                float d = Float.intBitsToFloat((int) (order[o] >>> 32));
                if (Math.min(hist.length - 1, (int) (d * 2)) < bin) order[kept++] = order[o];
            }
            cells = kept;
        }
        Arrays.sort(order, 0, cells); // distances are positive: their float bits sort as they do
        int cap = cap(s, field, quality, form), candidates = cap * CANDIDATES;
        lastCells = cells;
        lastCandidates = candidates;
        // the wind's direction (for the gusts' curtains) and how far the air has moved
        double wx = s.to().x - fx, wz = s.to().z - fz, wl = Math.sqrt(wx * wx + wz * wz);
        double wnx = wl > 1e-6 ? wx / wl : 1, wnz = wl > 1e-6 ? wz / wl : 0, moved = wl / 20 * gust[0];
        boolean curtains = st.gust() >= 0.5;
        double edgeW = Math.max(0.5, Math.min(2.5, 0.2 * Math.min(hx, hz))), topW = Math.max(0.5, Math.min(2.5, 0.25 * height));
        Fx2.Material mat = s.material();
        dustTint = mat == Fx2.Material.NEBULA ? s.color() : 0;
        Sprite flake = be.sprite(FxSprites.FLAKE), glow = be.sprite(FxSprites.GLOW);
        clumpSprite = mat == Fx2.Material.ICE ? be.sprite(FxSprites.SNOW_CLUMP) : rain(mat) ? be.sprite(FxSprites.RAIN_CLUMP) : null;
        int drawn = 0;
        long seed = s.seed();
        visit:
        for (int o = 0; o < cells && drawn < cap; o++) {
            int idx = (int) order[o];
            int ci = cellI[idx], cj = cellJ[idx], ck = cellK[idx];
            double ox = fx + ci * cell, oy = fy + cj * cell, oz = fz + ck * cell;
            long cs = Fx2Shapes.volumeCell(s, ci, cj, ck);
            double near = Math.max(0.01, Float.intBitsToFloat((int) (order[o] >>> 32)));
            double best = near < nearR ? 1 : sq(nearR / near); // the most a flake of this cell can keep
            boolean zoned = false, ready = false;
            for (int k = 1; k <= top; k++) {
                int a = strata[k - 1], size = strata[k] - a;
                for (int n = 0; n < size; n++) {
                    long h1 = Fx2Shapes.volumeFlakeHash(cs, a + n), h2 = Fx2Shapes.volumeFlakeHash2(h1);
                    double key = (n + Fx2Shapes.volumeFlakeKey(h1, h2)) / size; // rising with n: the first past best ends it
                    if (key >= best) break;
                    if (--candidates < 0 || drawn >= cap) break visit;
                    if (!ready) { // the cell's zones and curtains, once it has a flake to keep (most far cells have none)
                        ready = true;
                        zoned = thin != null && thin.touches(ox - 2, oy - 2, oz - 2, ox + cell + 2, oy + cell + 2, oz + cell + 2);
                        if (curtains) curtainCorners(ox, oy, oz, cell, fx, fy, fz, wnx, wnz, moved, seed);
                    }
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
                    // how many are kept: by distance and the gusts' curtains (both change slowly for a flake: the curtains
                    // drift with the air), its number against its keep; fading in over the last stretch of its keep
                    double keep = d < nearR ? 1 : sq(nearR / d);
                    if (curtains && keep > key) keep *= curtain((x - ox) / cell, (y - oy) / cell, (z - oz) / cell);
                    double in = (keep - key) / FADE;
                    if (in <= 0) continue;
                    // how faint: the volume's life and fade, its sides and top, the zones (a flake moves through these in a
                    // fraction of a tick: as a count they popped, as alpha they fade)
                    double faint = Math.min(1, in) * life * Fx2Shapes.smooth(0, edgeW, side) * Fx2Shapes.smooth(0, topW, height - dy);
                    if (zoned) faint *= thin.factor(x, y, z);
                    if (faint < 0.01) continue;
                    if (flake(be, st, mat, t, px, py, pz, d, dy / Math.max(height, 1e-3), x - ox, y - oy, z - oz, cell, faint,
                            flake, glow, light) > 0) drawn++;
                }
            }
        }
        lastCandidates -= Math.max(0, candidates);
        if (veiled(s, quality, form)) veils(be, s, st, t, life, cx, cy, cz, light, VEILS[quality.ordinal()], state);
        if (sliced(s, form)) slices(be, s, st, t, life, cx, cy, cz, light);
        return drawn;
    }

    /** The last paint's work, for the tests: the cells it visited and the flakes it worked out. */
    int lastCells, lastCandidates;

    /** Whether a column's square (corner {@code (ax, az)}) reaches into the ring of a cylinder (outer {@code hx}). */
    private static boolean inRing(double ax, double az, double cell, double fx, double fz, double hx, double inner) {
        double nx = Math.max(ax, Math.min(fx, ax + cell)) - fx, nz = Math.max(az, Math.min(fz, az + cell)) - fz;
        if (nx * nx + nz * nz > hx * hx) return false;
        double far2 = Math.max(sq(ax - fx), sq(ax + cell - fx)) + Math.max(sq(az - fz), sq(az + cell - fz));
        return !(inner > 0 && far2 < inner * inner);
    }

    /**
     * A volume's own numbers, worked out once per spec: its radius of full density, and about the most flakes (at full
     * share) a camera anywhere in it sees (the cap and the estimate count on it).
     */
    record Field(double nearR, double seen) {}

    /** The fields of the volumes seen lately, per thread (the render thread; the painters' tests on the server's). */
    private static final ThreadLocal<java.util.LinkedHashMap<Spec, Field>> FIELDS = ThreadLocal.withInitial(
            () -> new java.util.LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<Spec, Field> eldest) {
                    return size() > 64;
                }
            });

    /** A volume's {@link Field}, from the cache or worked out. */
    static Field field(Spec s) {
        var cache = FIELDS.get();
        Field f = cache.get(s);
        if (f == null) {
            f = computeField(s);
            cache.put(s, f);
        }
        return f;
    }

    /**
     * The volume's radius of full density: {@link #NEAR}, or nearer when the whole region would hold more than the full
     * share's cap for a camera standing in it (at eye height in its middle, in a ring half way across it), so the far
     * field stays, sparser; by each cell's nearest distance (a histogram of them by half blocks, then a search over it).
     * The volume's own, worked out once: a camera that moves never shifts a flake's keep (it did, from the camera, and
     * flakes near their cut flickered). Then the flakes a camera sees at that radius, at eye height and half way up (the
     * most of the two), each cell's share averaged over eight points in it where it is near (the share saturates there)
     * and taken at its middle farther, a quarter more for the hashes' scatter.
     */
    private static Field computeField(Spec s) {
        VolumeStyle st = Fx2Shapes.volumeStyle(s);
        double nFull = full(s, st), cell = st.cell(), fx = s.from().x, fy = s.from().y, fz = s.from().z;
        boolean box = s.has(Fx2.BOX);
        double hx = s.width(), hz = box ? s.inner() : s.width(), inner = box ? 0 : s.inner();
        int i0 = first(hx, cell), ni = count(hx, cell), k0 = first(hz, cell), nk = count(hz, cell);
        int nj = Math.max(1, (int) Math.ceil(s.height() / cell));
        double halfDiag = cell * 0.87, ax = fx + (inner > 0 ? (inner + hx) / 2 : 0), az = fz;
        int[] hist = new int[512];
        double expected = 0, eye = fy + Math.min(1.6, s.height() / 2);
        for (int i = i0; i < i0 + ni; i++) {
            for (int k = k0; k < k0 + nk; k++) {
                double cx0 = fx + i * cell, cz0 = fz + k * cell;
                if (!box && !inRing(cx0, cz0, cell, fx, fz, hx, inner)) continue;
                double dx = cx0 + cell / 2 - ax, dz = cz0 + cell / 2 - az, h2 = dx * dx + dz * dz;
                for (int j = 0; j < nj; j++) {
                    double dy = fy + (j + 0.5) * cell - eye;
                    double d = Math.max(0.01, Math.sqrt(h2 + dy * dy) - halfDiag);
                    hist[Math.min(hist.length - 1, (int) (d * 2))]++;
                    expected += nFull * (d < NEAR ? 1 : sq(NEAR / d));
                }
            }
        }
        double nearR = NEAR;
        if (expected > most(s)) {
            double lo = 1, hi = NEAR;
            for (int it = 0; it < 14; it++) {
                double mid = 0.5 * (lo + hi), e = 0;
                for (int b = 0; b < hist.length; b++) {
                    if (hist[b] == 0) continue;
                    double dd = Math.max(0.01, (b + 0.5) * 0.5);
                    e += hist[b] * nFull * (dd < mid ? 1 : sq(mid / dd));
                }
                if (e > most(s)) hi = mid;
                else lo = mid;
            }
            nearR = lo;
        }
        double seen = 0;
        for (double cy : new double[]{eye, fy + s.height() / 2}) {
            double e = 0;
            for (int i = i0; i < i0 + ni; i++) {
                for (int k = k0; k < k0 + nk; k++) {
                    double cx0 = fx + i * cell, cz0 = fz + k * cell;
                    if (!box && !inRing(cx0, cz0, cell, fx, fz, hx, inner)) continue;
                    for (int j = 0; j < nj; j++) {
                        double mx = cx0 + cell / 2 - ax, my = fy + (j + 0.5) * cell - cy, mz = cz0 + cell / 2 - az;
                        double d = Math.sqrt(mx * mx + my * my + mz * mz);
                        if (d > nearR + 2 * halfDiag) {
                            e += nFull * sq(nearR / d);
                            continue;
                        }
                        double w = 0;
                        for (int q = 0; q < 8; q++) {
                            double px = mx + ((q & 1) == 0 ? -0.25 : 0.25) * cell, py = my + ((q & 2) == 0 ? -0.25 : 0.25) * cell,
                                    pz = mz + ((q & 4) == 0 ? -0.25 : 0.25) * cell;
                            double dq = Math.max(0.01, Math.sqrt(px * px + py * py + pz * pz));
                            w += dq < nearR ? 1 : sq(nearR / dq);
                        }
                        e += nFull * w / 8;
                    }
                }
            }
            seen = Math.max(seen, e);
        }
        return new Field(nearR, seen * 1.25);
    }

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
            corner[k] = curtainAt(x, y, z, wnx, wnz, moved, seed);
        }
    }

    /** The gusts' curtains at a point relative to the volume's base: 0.28 (a trough) to 1. */
    private static double curtainAt(double x, double y, double z, double wnx, double wnz, double moved, long seed) {
        double along = x * wnx + z * wnz - moved, across = -x * wnz + z * wnx;
        double nz = Fx2Shapes.noise(along * 0.075, across * 0.05, y * 0.06 + 3.5, seed);
        return 0.28 + 0.72 * Fx2Shapes.smooth(-0.4, 0.45, nz);
    }

    /** The curtains at a place inside the cell (its share along each axis, 0 to 1). */
    private double curtain(double u, double v, double w) {
        double[] k = corner;
        double a = k[0] + (k[1] - k[0]) * u, b = k[2] + (k[3] - k[2]) * u, c0 = k[4] + (k[5] - k[4]) * u, d0 = k[6] + (k[7] - k[6]) * u;
        double lo = a + (b - a) * v, hi = c0 + (d0 - c0) * v;
        return lo + (hi - lo) * w;
    }

    /**
     * One flake: a quad facing the camera, stretched along its motion, coloured as its material is, {@code fadeIn} of its
     * alpha (its keep's band). Where it swaps to its far quad (a clump of streaks past {@link #CLUMP}, a soft dot past
     * {@link #GLOW_NEAR}) both cross-fade over {@link #SWAP_BAND} each side; a streak fades where it wraps at its cell's
     * faces ({@code (lx, ly, lz)} its place in its cell). Returns the quads drawn (0 to 2).
     */
    private int flake(FxBackend be, VolumeStyle st, Fx2.Material mat, double t, double px, double py, double pz, double d,
                      double up, double lx, double ly, double lz, double cell, double fadeIn, Sprite flake, Sprite glow, int light) {
        double vx = f[Fx2Shapes.FVX], vy = f[Fx2Shapes.FVY], vz = f[Fx2Shapes.FVZ];
        double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
        // a far flake grows (both ways) as it thins out, so the far field keeps its share of the view
        boolean glowing = mat == Fx2.Material.LAVA || mat == Fx2.Material.FIRE || mat == Fx2.Material.NEBULA || mat == Fx2.Material.LIGHT;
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
            case WATER, CLOUD -> { // rain: pale grey-blue lines (by day darker and fuller: pale lines vanish into a bright sky)
                a = (float) (0.42 + 0.25 * u01) * (1 + RAIN_DAY_ALPHA * daylight);
                r = 0.86f - 0.4f * daylight;
                g = 0.89f - 0.38f * daylight;
                b = 0.94f - 0.34f * daylight;
            }
            case LAVA, FIRE -> { // embers and ash (a fire's volume is lava's)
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
            case NEBULA -> { // star dust: soft motes in nebula colours (or its spec's, a quarter of them white-hot), twinkling
                int k = (int) (u01 * 4) & 3;
                double tw = Math.pow(Math.max(0, Math.sin(t * 0.22 * (1 + h) + ph)), 3);
                a = (float) (0.5 + 0.5 * tw);
                if (dustTint != 0 && k != 3) {
                    float mix = 0.15f * k; // a little paler, mote by mote
                    r = ((dustTint >> 16) & 255) / 255f * (1 - mix) + mix;
                    g = ((dustTint >> 8) & 255) / 255f * (1 - mix) + mix;
                    b = (dustTint & 255) / 255f * (1 - mix) + mix;
                } else {
                    r = DUST[k][0];
                    g = DUST[k][1];
                    b = DUST[k][2];
                }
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
        a *= (float) (near * fadeIn);
        // along its motion (up for a round one), and across it facing the camera
        double ax, ay, az;
        if (speed > 1e-4) {
            // it fades where it wraps inside its cell (out before the face it leaves by, in after the one it comes in by,
            // over half its length or size), so none appears whole on a cell's face
            double mx = vx / speed, my = vy / speed, mz = vz / speed;
            double fade = Math.min(0.6, Math.max(len, size) * 0.5);
            double to = Math.min(faces(lx, mx, cell), Math.min(faces(ly, my, cell), faces(lz, mz, cell)));
            a *= (float) Fx2Shapes.clamp(to / fade, 0, 1);
        }
        if (len > size * 1.05 && speed > 1e-4) { // a streak
            ax = vx / speed;
            ay = vy / speed;
            az = vz / speed;
        } else {
            ax = 0;
            ay = 1;
            az = 0;
        }
        if (a < 0.01f) return 0;
        // the swap to its far quad, cross-faded: a glow to a dot, a flake to a clump of streaks
        if (sprite == glow) {
            double sw = Fx2Shapes.smooth(GLOW_NEAR - SWAP_BAND, GLOW_NEAR + SWAP_BAND, d);
            return quad(be, glow, a * (float) (1 - sw), r, g, b, size, len, ax, ay, az, px, py, pz, lit)
                    + quad(be, flake, a * (float) sw, r, g, b, size, len, ax, ay, az, px, py, pz, lit);
        }
        if (clumpSprite != null) {
            double sw = Fx2Shapes.smooth(CLUMP - SWAP_BAND, CLUMP + SWAP_BAND, d);
            double wide = rain(mat) ? 3.2 : 2.6;
            return quad(be, sprite, a * (float) (1 - sw), r, g, b, size, len, ax, ay, az, px, py, pz, lit)
                    + quad(be, clumpSprite, Math.min(1, a * 1.1f) * (float) sw, r, g, b, size * wide, len, ax, ay, az, px, py, pz, lit);
        }
        return quad(be, sprite, a, r, g, b, size, len, ax, ay, az, px, py, pz, lit);
    }

    /**
     * How far along its motion (unit component {@code v} on one axis) a flake at {@code l} in its cell is from the face it
     * leaves by or the one it came in by, whichever is nearer (no limit across the motion).
     */
    private static double faces(double l, double v, double cell) {
        double av = Math.abs(v);
        if (av < 1e-3) return Double.MAX_VALUE;
        return Math.min(l, cell - l) / av;
    }

    /** One camera-facing quad of a flake (see {@link #flake}); 1 drawn, or 0 when too faint. */
    private int quad(FxBackend be, Sprite sprite, float a, float r, float g, float b, double size, double len, double ax, double ay,
                     double az, double px, double py, double pz, int light) {
        if (a < 0.01f) return 0;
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
        c[0] = c[1] = c[2] = c[3] = SheetPainter.argb(Math.min(1, a), r, g, b);
        be.quad(Layer.SHEET, q, c, light);
        return 1;
    }

    /**
     * Snow's and rain's veils: big soft curtains (a streaky texture) drifting with the wind through the volume, one per
     * {@link #VEIL_CELL} cell at most, faint, gone within a few blocks of the camera: the gusts and sheets seen from
     * afar. Each faces the camera about its motion (rain's slant, snow's drive). The cells that get one are spread evenly
     * over the volume: those whose middle lies inside it, ranked by a hash of the cell, the lowest {@code limit} (a lower
     * quality's are the first of a higher one's), kept in {@code state}.
     */
    private void veils(FxBackend be, Spec s, VolumeStyle st, double t, double life, double cx, double cy, double cz, int light,
                       int limit, State state) {
        boolean rain = rain(s.material());
        Sprite sprite = be.sprite(rain ? FxSprites.RAIN_VEIL : FxSprites.SNOW_VEIL);
        haze = be.sprite(FxSprites.GLOW);
        double cell = VEIL_CELL, fx = s.from().x, fy = s.from().y, fz = s.from().z;
        boolean box = s.has(Fx2.BOX);
        double hx = s.width(), hz = box ? s.inner() : s.width(), height = s.height();
        double wx = (s.to().x - fx) / 20, wy = (s.to().y - fy) / 20 + st.fall() / 20, wz = (s.to().z - fz) / 20;
        double ml = Math.sqrt(wx * wx + wy * wy + wz * wz);
        double ax = ml > 1e-6 ? wx / ml : 0, ay = ml > 1e-6 ? wy / ml : 1, az = ml > 1e-6 ? wz / ml : 0;
        double along = 8, acrossW = 5.2;
        int[] chosen = state != null && state.veils != null ? state.veils : veilCells(s, cell, hx, hz, height, box);
        if (state != null) state.veils = chosen;
        // a veil drifts with the wind (not with its flakes' fall: its texture is the falling), fading where it wraps
        double moveX = (s.to().x - fx) / 20 * gust[0] * 0.9, moveY = (s.to().y - fy) / 20 * gust[0] * 0.9,
                moveZ = (s.to().z - fz) / 20 * gust[0] * 0.9;
        for (int v = 0; v < Math.min(limit, chosen.length); v++) {
            int packed = chosen[v];
            int i = (packed >> 20) - 512, j = ((packed >> 10) & 1023) - 512, k = (packed & 1023) - 512;
            long hh = Fx2Shapes.volumeCell(s, 1000 + i, 1000 + j, 1000 + k);
            double h1 = (hh & 0xFFFF) / 65536.0, h2 = (hh >>> 16 & 0xFFFF) / 65536.0, h3 = (hh >>> 32 & 0xFFFF) / 65536.0,
                    h4 = (hh >>> 48 & 0xFFFF) / 65536.0;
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
        }
    }

    /**
     * The veil cells of a volume, the lowest ranked first: every cell whose middle lies inside the region (with room for
     * a veil), ranked by a hash of the cell, so the veils spread evenly over it however large it is (packed i, j, k).
     */
    private static int[] veilCells(Spec s, double cell, double hx, double hz, double height, boolean box) {
        int i0 = first(hx, cell), ni = count(hx, cell), k0 = first(hz, cell), nk = count(hz, cell);
        int nj = Math.max(1, (int) Math.ceil(height / cell));
        long[] ranked = new long[ni * nk * nj];
        int n = 0;
        for (int i = i0; i < i0 + ni; i++) {
            for (int k = k0; k < k0 + nk; k++) {
                double mx = (i + 0.5) * cell, mz = (k + 0.5) * cell;
                double side = box ? Math.min(hx - Math.abs(mx), hz - Math.abs(mz)) : hx - Math.sqrt(mx * mx + mz * mz);
                if (!box && s.inner() > 0) side = Math.min(side, Math.sqrt(mx * mx + mz * mz) - s.inner());
                if (side < 0) continue;
                for (int j = 0; j < nj; j++) {
                    if ((j + 0.5) * cell > height) continue;
                    long rank = Fx2Shapes.volumeCell(s, 2000 + i, 2000 + j, 2000 + k) >>> 33;
                    int packed = ((i + 512) << 20) | ((j + 512) << 10) | (k + 512);
                    ranked[n++] = (rank << 32) | (packed & 0xFFFFFFFFL);
                }
            }
        }
        Arrays.sort(ranked, 0, n);
        int[] out = new int[Math.min(n, VEILS[VEILS.length - 1])];
        for (int i = 0; i < out.length; i++) out[i] = (int) ranked[i];
        return out;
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

    /**
     * Haze slices: seen from outside, snow and rain read as a wall of weather, not a cloud of specks. {@link #SLICES}
     * upright sheets across the line from the camera to the volume, evenly through its depth; each spans its chord of the
     * footprint (alpha falling to 0 at both ends) and the volume's height (to 0 at its top), and hides
     * {@code 1 - exp(-sigma ds)} of what is behind it ({@code ds} the slices' spacing, sigma by material times the
     * density), modulated by the gusts' curtains, lit as the flakes are. Its texture ({@code fx_snow_haze},
     * {@code fx_rain_haze}) drifts with the wind and the fall, each slice at its own offset. They fade out as the camera
     * goes in, over the same depth the fog comes in over (-1 to 3 blocks: entering hands over to the fog), and near the
     * camera.
     */
    private void slices(FxBackend be, Spec s, VolumeStyle st, double t, double life, double cx, double cy, double cz, int light) {
        double depth = Fx2Shapes.volumeDepth(s, cx, cy, cz);
        double outside = 1 - Fx2Shapes.smooth(-1, 3, depth);
        if (outside * life < 0.01) return;
        double fx = s.from().x, fy = s.from().y, fz = s.from().z;
        double ex = fx - cx, ez = fz - cz, el = Math.sqrt(ex * ex + ez * ez);
        if (el < 0.5) return; // right above or under it: upright slices would be seen edge on
        ex /= el;
        ez /= el;
        double lx = -ez, lz = ex; // across the view
        boolean box = s.has(Fx2.BOX), rain = rain(s.material());
        double hx = s.width(), hz = box ? s.inner() : s.width(), height = s.height(), inner = box ? 0 : s.inner();
        double reach = box ? hx * Math.abs(ex) + hz * Math.abs(ez) : hx; // the footprint's half depth along the view
        // seen steeply from above (or below) upright slices would show as bands: they give way to the flakes
        double vert = Math.max(0, cy - (fy + height)) + Math.max(0, fy - cy), gap = Math.max(0.5, el - reach);
        outside *= 1 - Fx2Shapes.smooth(1, 3, vert / gap);
        double ds = 2 * reach / SLICES;
        double sigma = (rain ? RAIN_SIGMA : SNOW_SIGMA) * Fx2Shapes.volumeDensity(s);
        double texture = rain ? RAIN_HAZE_ALPHA : SNOW_HAZE_ALPHA;
        float each = (float) (Math.min(1, (1 - Math.exp(-sigma * ds)) / texture * (rain ? 1 + RAIN_DAY_HAZE * daylight : 1)) * life * outside);
        if (each < 0.004f) return;
        Sprite sprite = be.sprite(rain ? FxSprites.RAIN_HAZE : FxSprites.SNOW_HAZE);
        // soft sides and top: the haze thins over nearly half the radius toward the volume's side, a third of its height up
        double edgeW = Math.max(0.5, Math.min(6, 0.45 * Math.min(hx, hz))), topW = Math.max(0.5, Math.min(5, 0.35 * height));
        // the texture drifts as the air does across the view and as the flakes fall
        double wx = s.to().x - fx, wy = s.to().y - fy, wz = s.to().z - fz, wl = Math.sqrt(wx * wx + wz * wz);
        double moved = gust[0] / 20; // seconds of the wind's own speed the air has travelled
        double scrollU = -(wx * lx + wz * lz) * moved, scrollV = -(wy * moved + st.fall() * t / 20) * (rain ? 0.35 : 1);
        double wnx = wl > 1e-6 ? wx / wl : 1, wnz = wl > 1e-6 ? wz / wl : 0, air = wl / 20 * gust[0];
        // snow white; rain a grey curtain, darker than the sky behind it (as light as the sky, it vanished into it)
        float cr = rain ? 0.5f - 0.06f * daylight : 0.96f, cg = rain ? 0.53f - 0.06f * daylight : 0.975f, cb = rain ? 0.58f - 0.05f * daylight : 1f;
        long seed = s.seed();
        for (int k = 0; k < SLICES; k++) {
            double off = -reach + (k + 0.5) * ds; // along the view, from the volume's axis
            double dist = el + off; // from the camera to the slice's plane
            double near = Fx2Shapes.smooth(1.5, 5, dist);
            if (near <= 0) continue;
            // its chord across the footprint
            double x0, x1;
            double qx = fx + ex * off, qz = fz + ez * off;
            if (box) {
                double[] span = {-1e9, 1e9};
                if (!chord(span, qx - fx, lx, hx) || !chord(span, qz - fz, lz, hz)) continue;
                x0 = span[0];
                x1 = span[1];
            } else {
                double c2 = hx * hx - off * off;
                if (c2 <= 0) continue;
                x1 = Math.sqrt(c2);
                x0 = -x1;
            }
            if (x1 - x0 < 0.5) continue;
            double uOff = scrollU + HAZE_TILE * Fx2Shapes.hash(seed, 3001, k), vOff = scrollV + HAZE_TILE * Fx2Shapes.hash(seed, 3002, k);
            int nx = lines(sx, x0, x1, SLICE_COLUMNS, uOff);
            int ny = rows(sy, height, topW, vOff);
            // each corner's alpha: the slice's share, its chord's ends, the volume's top, the curtains
            for (int i = 0; i < nx; i++) {
                double x = sx[i], wxp = qx + lx * x, wzp = qz + lz * x;
                double side;
                if (box) {
                    side = Math.min(hx - Math.abs(wxp - fx), hz - Math.abs(wzp - fz));
                } else {
                    double r = Math.sqrt(off * off + x * x);
                    side = hx - r;
                    if (inner > 0) side = Math.min(side, r - inner);
                }
                double lat = Fx2Shapes.smooth(0, edgeW, side);
                for (int j = 0; j < ny; j++) {
                    double y = sy[j];
                    double cur = 0.6 + 0.55 * (curtainAt(wxp - fx, y, wzp - fz, wnx, wnz, air, seed) - 0.28) / 0.72; // about 1 on average
                    sa[j * 64 + i] = (float) Math.min(1, each * near * lat * Fx2Shapes.smooth(0, topW, height - y) * cur);
                }
            }
            for (int j = 0; j + 1 < ny; j++) {
                double v0 = (sy[j] + vOff) / HAZE_TILE, v1 = (sy[j + 1] + vOff) / HAZE_TILE, vb = Math.floor(0.5 * (v0 + v1));
                for (int i = 0; i + 1 < nx; i++) {
                    int a00 = j * 64 + i, a10 = a00 + 1, a01 = a00 + 64, a11 = a01 + 1;
                    if (Math.max(Math.max(sa[a00], sa[a10]), Math.max(sa[a01], sa[a11])) < 0.004f) continue;
                    double u0 = (sx[i] + uOff) / HAZE_TILE, u1 = (sx[i + 1] + uOff) / HAZE_TILE, ub = Math.floor(0.5 * (u0 + u1));
                    float su0 = sprite.u((float) Fx2Shapes.clamp(u0 - ub, 0, 1)), su1 = sprite.u((float) Fx2Shapes.clamp(u1 - ub, 0, 1));
                    float sv0 = sprite.v((float) Fx2Shapes.clamp(1 - (v0 - vb), 0, 1)), sv1 = sprite.v((float) Fx2Shapes.clamp(1 - (v1 - vb), 0, 1));
                    corner(0, qx + lx * sx[i] - cx, fy + sy[j] - cy, qz + lz * sx[i] - cz, su0, sv0);
                    corner(1, qx + lx * sx[i + 1] - cx, fy + sy[j] - cy, qz + lz * sx[i + 1] - cz, su1, sv0);
                    corner(2, qx + lx * sx[i + 1] - cx, fy + sy[j + 1] - cy, qz + lz * sx[i + 1] - cz, su1, sv1);
                    corner(3, qx + lx * sx[i] - cx, fy + sy[j + 1] - cy, qz + lz * sx[i] - cz, su0, sv1);
                    c[0] = SheetPainter.argb(sa[a00], cr, cg, cb);
                    c[1] = SheetPainter.argb(sa[a10], cr, cg, cb);
                    c[2] = SheetPainter.argb(sa[a11], cr, cg, cb);
                    c[3] = SheetPainter.argb(sa[a01], cr, cg, cb);
                    be.quad(Layer.SHEET, q, c, light);
                }
            }
        }
    }

    /** Narrows {@code span} (a slice's chord, along its across axis) by one axis of a box: false when nothing is left. */
    private static boolean chord(double[] span, double from, double dir, double half) {
        if (Math.abs(dir) < 1e-9) return Math.abs(from) <= half;
        double a = (-half - from) / dir, b = (half - from) / dir;
        span[0] = Math.max(span[0], Math.min(a, b));
        span[1] = Math.min(span[1], Math.max(a, b));
        return span[0] < span[1];
    }

    /** A slice's columns from x0 to x1: {@code even} steps and every texture seam between them (u a whole number). */
    private static int lines(double[] out, double x0, double x1, int even, double uOff) {
        int n = 0;
        for (int i = 0; i < even && n < out.length - 1; i++) {
            double a = x0 + (x1 - x0) * i / even, b = x0 + (x1 - x0) * (i + 1) / even;
            out[n++] = a;
            for (double m = Math.floor((a + uOff) / HAZE_TILE) + 1; m * HAZE_TILE - uOff < b - 1e-6 && n < out.length - 1; m++) {
                double x = m * HAZE_TILE - uOff;
                if (x - a > 1e-6) out[n++] = x;
            }
        }
        out[n++] = x1;
        return n;
    }

    /** A slice's rows: the floor, where its top fades from, its top, and every texture seam between them. */
    private static int rows(double[] out, double height, double topW, double vOff) {
        double[] even = {0, Math.max(0, height - topW), height};
        int n = 0;
        for (int i = 0; i < 2 && n < out.length - 1; i++) {
            double a = even[i], b = even[i + 1];
            if (b - a < 1e-6) continue;
            out[n++] = a;
            for (double m = Math.floor((a + vOff) / HAZE_TILE) + 1; m * HAZE_TILE - vOff < b - 1e-6 && n < out.length - 1; m++) {
                double y = m * HAZE_TILE - vOff;
                if (y - a > 1e-6) out[n++] = y;
            }
        }
        out[n++] = height;
        return n;
    }

    private void corner(int k, double x, double y, double z, float u, float v) {
        put(k, (float) x, (float) y, (float) z, u, v);
    }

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
