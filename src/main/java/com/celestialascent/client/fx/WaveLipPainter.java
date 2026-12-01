package com.celestialascent.client.fx;

import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxBackend.Sprite;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;

/**
 * What makes a water wave read as a curling wall from in front, the way players meet one (Bosses 2.0 stage c, the Tide
 * Titan's tsunami and tidal wave): seen head on, the lip's overhang is foreshortened into a shading band, so two things
 * show it.
 * <ul>
 *   <li><b>The lip's curtain.</b> As the crest steepens, water spills off its tip; as it curls and pitches, the thrown lip
 *   pours over in a falling veil of water (the flowing-water sprite, streaming down), white foam pouring over its top,
 *   hanging from the lip's tip in front of the hollow under it and bending forward as it falls, longer the further the
 *   lip has pitched, until it lands and the white water takes over. Each strand spans along the crest, opaque in its
 *   middle and fading to its sides (overlapping strands blend into one veil), so head on the curtain faces the camera;
 *   from the side it stands edge-on and the curl's own profile shows.</li>
 *   <li><b>Spray thrown forward.</b> The pitching lip flings big soft puffs of spray out ahead of the wave, toward whoever
 *   it rolls at, rising a little and falling, growing and thinning.</li>
 * </ul>
 * A lava wave (the polish pass: the Magma Titan's crack surge) gets its own: seen head on its bulging nose was a smooth
 * glowing wedge, so
 * <ul>
 *   <li><b>the molten curtain</b>: lava draping over the nose and sliding down its face in strands (the flowing-lava
 *   sprite, white-hot along their middles and glowing), the nose's crust breaking into dark plates along their tops
 *   that tear apart as the nose pushes on, gone as it slumps;</li>
 *   <li><b>embers thrown forward</b> off the nose instead of spray: glowing sparks and a few molten gobs flung ahead on
 *   short arcs, falling and cooling.</li>
 * </ul>
 * Pure functions of the spec, the strand's index and the time, from the wave's own drawn cross-section
 * ({@code Fx2Shapes.waveColumn}, the lip's tip on the body's top edge), so every client draws the same and it never
 * leaves the wave's culling box ({@code Fx2Shapes.bounds}). Water and lava waves, the full form only (a detail); the
 * qualities' strands and puffs nest (medium keeps a hashed share of high's, ultra adds more), as the spray's do. No hit
 * reads it.
 */
final class WaveLipPainter {
    private final double[] out = new double[Fx2Shapes.OUT];
    private final double[] col = new double[Fx2Shapes.COL];
    private final float[] q = new float[20];
    private final int[] c = new int[4];
    private float rx, rz, ux, uy, uz;

    /** Rows down a strand of the curtain; each row-to-row band is two quads (its two halves) of water, the top one foam too. */
    static final int CURTAIN_ROWS = 3;
    /** Quads a strand draws at most: two halves per band of water, and the foam over its top band's two halves. */
    static final int STRAND_QUADS = 2 * (CURTAIN_ROWS - 1) + 2;

    /**
     * How far in front of the nose's face the molten curtain hangs (blocks): over it, never inside it, and far enough that
     * the sheets' back-to-front sort draws it over the face (at 0.08 the face's cells sorted over it).
     */
    static final double LAVA_DRAPE = 0.25;

    /** A lava strand: two halves per band, each molten and glowing, and the crust over its top band's two halves. */
    static final int LAVA_STRAND_QUADS = 4 * (CURTAIN_ROWS - 1) + 2;

    static boolean draws(Spec s) {
        return s.kind() == Kind.WAVE && (s.material() == Fx2.Material.WATER || s.material() == Fx2.Material.LAVA);
    }

    private static boolean lava(Spec s) {
        return s.material() == Fx2.Material.LAVA;
    }

    private static int embers(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * s.width() * 2.2 * Math.max(0.35, q.sparkle)), 6, 80);
    }

    private static int strands(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * s.width() * 0.9 * Math.max(0.35, q.sparkle)), 5, 64);
    }

    private static int puffs(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * s.width() * 0.75 * Math.max(0.35, q.sparkle)), 3, 48);
    }

    /** The most vertices it draws at a quality and form (every strand's quads and every puff), for the frame's budget. */
    int estimate(Spec s, FxQuality quality, FxForm form) {
        if (form != FxForm.FULL || !draws(s)) return 0;
        long seed = s.seed();
        if (lava(s)) {
            return (nested(seed, 941, strands(s, quality), strands(s, FxQuality.HIGH)) * LAVA_STRAND_QUADS
                    + nested(seed, 961, embers(s, quality), embers(s, FxQuality.HIGH))) * 4;
        }
        int n = nested(seed, 901, strands(s, quality), strands(s, FxQuality.HIGH)) * STRAND_QUADS
                + nested(seed, 931, puffs(s, quality), puffs(s, FxQuality.HIGH));
        return n * 4;
    }

    void paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, double cx, double cy, double cz,
               int light) {
        if (fade <= 0.01f || form != FxForm.FULL || !draws(s)) return;
        double dl = Math.max(1e-6, Math.hypot(s.to().x - s.from().x, s.to().z - s.from().z));
        double dirX = (s.to().x - s.from().x) / dl, dirZ = (s.to().z - s.from().z) / dl;
        if (lava(s)) {
            moltenCurtain(be, s, t, fade, quality, be.sprite(FxSprites.LAVA_FLOW), be.sprite(FxSprites.LAVA_BROKEN), dirX, dirZ, cx, cy, cz, light);
            embersForward(be, s, t, fade, quality, be.sprite(FxSprites.EMBER), dirX, dirZ, cx, cy, cz);
            return;
        }
        curtain(be, s, t, fade, quality, be.sprite(FxSprites.WATER_FLOW), be.sprite(FxSprites.FOAM), dirX, dirZ, cx, cy, cz, light);
        forwardSpray(be, s, t, fade, quality, be.sprite(FxSprites.MIST), dirX, dirZ, cx, cy, cz, light);
    }

    // ------------------------------------------------------------------ the lip's curtain

    /**
     * The curtain: per strand, a band of falling water (the flowing-water sprite, so it streams down as the atlas animates
     * it) from the lip's tip down and a little forward, opaque along its middle and fading to nothing at its two sides, so
     * the strands, overlapping, blend into one veil; white foam pours over its top band. Its rows fade toward its foot.
     */
    private void curtain(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite water, Sprite foam, double dirX,
                         double dirZ, double cx, double cy, double cz, int light) {
        int n = strands(s, quality), n0 = strands(s, FxQuality.HIGH);
        long seed = s.seed();
        double sideX = -dirZ, sideZ = dirX; // along the crest (to its right)
        double frontY = Fx2Hits.waveFrontPoint(s, t).y;
        double half = s.width() / n0 * 1.15; // each strand twice its spacing wide: neighbours blend into one veil
        for (int j = 0; j < Math.max(n, n0); j++) {
            if (!kept(seed, 901, j, n, n0)) continue;
            double u = spread(seed, 902, j, n0, 0.55, Fx2Shapes.hash(seed, 903, j));
            Fx2Shapes.waveColumn(s, t, u, col);
            double phi = col[Fx2Shapes.COL_PHASE], hu = col[Fx2Shapes.COL_H], k = col[Fx2Shapes.COL_K];
            double on = Fx2Shapes.smooth(1.0, 1.5, phi) * (1 - Fx2Shapes.smooth(2.85, 3.3, phi));
            if (on < 0.03 || hu < 0.5 || k < 0.15) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, t, u, 1, out); // the lip's tip
            double tx = out[0], ty = out[1], tz = out[2];
            double tipH = ty - frontY;
            if (tipH < 0.3) continue;
            double grow = Fx2Shapes.smooth(1.0, 2.55, phi);
            double len = Math.min(tipH - 0.05, tipH * (0.18 + 0.72 * grow) * (0.85 + 0.3 * Fx2Shapes.hash(seed, 904, j)));
            double throwF = hu * (0.04 + 0.12 * grow); // how far it falls forward of the tip over its length
            double side = (1 - Math.abs(2 * u - 1)) * s.width(); // to the wave's end: a strand never reaches past it
            double hw = Math.min(side, half * (0.85 + 0.3 * Fx2Shapes.hash(seed, 905, j)) * Math.min(1, 0.4 + k));
            float a = (float) (fade * on * (0.5 + 0.18 * Fx2Shapes.hash(seed, 906, j)) * Math.sqrt(k));
            if (a < 0.02f) continue;
            float foamA = (float) (a * (0.55 + 0.35 * grow));
            double prevX = tx, prevY = ty, prevZ = tz, prevF = 0;
            for (int r = 1; r < CURTAIN_ROWS; r++) {
                double f = r / (double) (CURTAIN_ROWS - 1);
                double x = tx + dirX * throwF * f, y = ty - len * f * (0.55 + 0.45 * f), z = tz + dirZ * throwF * f;
                float at = a * (float) (1 - 0.25 * prevF), ab = a * (float) (1 - 0.25 * f) * (float) (1 - 0.8 * f * f);
                int topMid = SheetPainter.argb(at, 0.74f, 0.88f, 0.94f), botMid = SheetPainter.argb(ab, 0.7f, 0.85f, 0.92f);
                int topEdge = topMid & 0xFFFFFF, botEdge = botMid & 0xFFFFFF; // the sides: nothing
                band(be, water, prevX, prevY, prevZ, prevF, x, y, z, f, sideX, sideZ, hw, topMid, botMid, topEdge, botEdge, cx, cy, cz, light);
                if (r == 1) { // white foam pouring over the lip, gone halfway down
                    int ft = SheetPainter.argb(foamA, 1f, 1f, 1f), fb = SheetPainter.argb(0, 1f, 1f, 1f);
                    band(be, foam, prevX, prevY, prevZ, prevF, x, y, z, f, sideX, sideZ, hw * 0.85, ft, fb, ft & 0xFFFFFF, fb, cx, cy, cz, light);
                }
                prevX = x;
                prevY = y;
                prevZ = z;
                prevF = f;
            }
        }
    }

    /**
     * One band of a strand between two rows (their centres at a and b, {@code fa} and {@code fb} of the way down): two
     * quads, its left and right half, its middle coloured {@code topMid} / {@code botMid}, its sides {@code topEdge} /
     * {@code botEdge}; the sprite spans its width and its rows' share of the way down.
     */
    private void band(FxBackend be, Sprite sp, double ax, double ay, double az, double fa, double bx, double by, double bz, double fb,
                      double sideX, double sideZ, double hw, int topMid, int botMid, int topEdge, int botEdge,
                      double cx, double cy, double cz, int light) {
        band(be, Layer.SHEET, sp, ax, ay, az, fa, bx, by, bz, fb, sideX, sideZ, hw, topMid, botMid, topEdge, botEdge, cx, cy, cz, light);
    }

    private void band(FxBackend be, Layer layer, Sprite sp, double ax, double ay, double az, double fa, double bx, double by, double bz,
                      double fb, double sideX, double sideZ, double hw, int topMid, int botMid, int topEdge, int botEdge,
                      double cx, double cy, double cz, int light) {
        float va = sp.v((float) fa), vb = sp.v((float) fb);
        for (int h = -1; h <= 1; h += 2) {
            double ex = sideX * hw * h, ez = sideZ * hw * h;
            float ue = sp.u(h < 0 ? 0 : 1), um = sp.u(0.5f);
            put(0, ax - cx, ay - cy, az - cz, um, va);
            put(1, ax + ex - cx, ay - cy, az + ez - cz, ue, va);
            put(2, bx + ex - cx, by - cy, bz + ez - cz, ue, vb);
            put(3, bx - cx, by - cy, bz - cz, um, vb);
            c[0] = topMid;
            c[1] = topEdge;
            c[2] = botEdge;
            c[3] = botMid;
            be.quad(layer, q, c, light);
        }
    }

    // ------------------------------------------------------------------ lava: the molten curtain

    /**
     * Lava draping over the nose: per strand, a band of molten lava from the nose's tip down its face (bulging a little
     * forward, as a heavy flow rolls over), white-hot along its middle and fading to its sides, drawn once in the sheet
     * layer (the flowing-lava sprite) and once as glow; over its top band the nose's crust in dark torn plates (the
     * broken-crust sprite, lit by the world), torn apart as the nose pushes on. On from the bulging nose (phase 0.45) and
     * gone as it slumps (2.3).
     */
    private void moltenCurtain(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite molten, Sprite crust,
                               double dirX, double dirZ, double cx, double cy, double cz, int light) {
        int n = strands(s, quality), n0 = strands(s, FxQuality.HIGH);
        long seed = s.seed();
        double sideX = -dirZ, sideZ = dirX;
        double frontY = Fx2Hits.waveFrontPoint(s, t).y;
        double half = s.width() / n0 * 1.2;
        for (int j = 0; j < Math.max(n, n0); j++) {
            if (!kept(seed, 941, j, n, n0)) continue;
            double u = spread(seed, 942, j, n0, 0.6, Fx2Shapes.hash(seed, 943, j));
            Fx2Shapes.waveColumn(s, t, u, col);
            double phi = col[Fx2Shapes.COL_PHASE], hu = col[Fx2Shapes.COL_H], k = col[Fx2Shapes.COL_K];
            double on = Fx2Shapes.smooth(0.45, 0.9, phi) * (1 - Fx2Shapes.smooth(1.8, 2.3, phi));
            if (on < 0.03 || hu < 0.25 || k < 0.15) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, t, u, 1, out); // the nose's tip
            double tx = out[0], ty = out[1], tz = out[2];
            double tipH = ty - frontY;
            if (tipH < 0.2) continue;
            // each strand slides down and is fed again: its length breathes, so the curtain never stands still
            double slide = 0.5 + 0.5 * Math.sin(t * 0.21 + Fx2Shapes.hash(seed, 944, j) * 6.283);
            double len = Math.min(tipH - 0.03, tipH * (0.55 + 0.35 * slide) * (0.85 + 0.25 * Fx2Shapes.hash(seed, 945, j)));
            double bulge = hu * 0.07; // rolls a little out over the face below the nose
            double side = (1 - Math.abs(2 * u - 1)) * s.width();
            double hw = Math.min(side, half * (0.8 + 0.4 * Fx2Shapes.hash(seed, 946, j)) * Math.min(1, 0.45 + k));
            float a = (float) (fade * on * (0.78 + 0.2 * Fx2Shapes.hash(seed, 947, j)) * Math.sqrt(k));
            if (a < 0.02f) continue;
            float heat = (float) (0.75 + 0.25 * Math.sin(t * 0.35 + j * 1.7)); // the glow flickers
            // draped over the nose's own face (its points from the lip down, a little in front of it): the bulging nose
            // stands in front of its tip, so strands hung straight down from the tip were inside it, seen only at its ends
            double drop = Math.min(0.95, len / Math.max(0.2, tipH));
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_FACE, t, u, 1, out);
            double prevX = out[0] + dirX * (LAVA_DRAPE + bulge * 0.3), prevY = out[1] + 0.03, prevZ = out[2] + dirZ * (LAVA_DRAPE + bulge * 0.3), prevF = 0;
            tx = prevX;
            ty = prevY;
            tz = prevZ;
            for (int r = 1; r < CURTAIN_ROWS; r++) {
                double f = r / (double) (CURTAIN_ROWS - 1);
                Fx2Shapes.surface(s, Fx2Shapes.WAVE_FACE, t, u, 1 - drop * f, out);
                double fwd = LAVA_DRAPE + bulge * Math.sin(Math.PI * Math.min(1, f * 1.4));
                double x = out[0] + dirX * fwd, y = out[1], z = out[2] + dirZ * fwd;
                float at = a * (float) (1 - 0.15 * prevF), ab = a * (float) (1 - 0.15 * f) * (float) (1 - 0.7 * f * f);
                int topMid = SheetPainter.argb(at, 1f, 0.7f, 0.28f), botMid = SheetPainter.argb(ab, 1f, 0.52f, 0.12f);
                band(be, Layer.SHEET, molten, prevX, prevY, prevZ, prevF, x, y, z, f, sideX, sideZ, hw, topMid, botMid,
                        topMid & 0xFFFFFF, botMid & 0xFFFFFF, cx, cy, cz, FxBackend.FULL_BRIGHT);
                int gt = SheetPainter.argb(at * 0.42f * heat, 1f, 0.6f, 0.2f), gb = SheetPainter.argb(ab * 0.3f * heat, 1f, 0.42f, 0.1f);
                band(be, Layer.GLOW, molten, prevX, prevY, prevZ, prevF, x, y, z, f, sideX, sideZ, hw * 0.8, gt, gb,
                        gt & 0xFFFFFF, gb & 0xFFFFFF, cx, cy, cz, FxBackend.FULL_BRIGHT);
                if (r == 1 && Fx2Shapes.hash(seed, 949, j) < 0.7) { // the crust breaking: torn plates over some strands, uneven
                    float torn = (float) (0.55 + 0.45 * Fx2Shapes.hash(seed, 948 + (long) Math.floor(t / 9), j));
                    int ct = SheetPainter.argb(a * 0.95f * torn, 0.9f, 0.86f, 0.84f), cb = SheetPainter.argb(0, 0.9f, 0.86f, 0.84f);
                    double cut = 0.35 + 0.5 * Fx2Shapes.hash(seed, 950, j); // each plate its own length (no regular stripe)
                    double mx = prevX + (x - prevX) * cut, my = prevY + (y - prevY) * cut, mz = prevZ + (z - prevZ) * cut;
                    band(be, Layer.SHEET, crust, prevX, prevY + 0.04, prevZ, prevF, mx, my, mz, f * cut, sideX, sideZ, hw * 0.95, ct, cb,
                            ct, cb, cx, cy, cz, light);
                }
                prevX = x;
                prevY = y;
                prevZ = z;
                prevF = f;
            }
        }
    }

    /**
     * Embers thrown forward off the pitching nose (phase 0.6 to 2.2), as the water's lip throws spray: glowing sparks
     * (and every fifth a bigger molten gob) flung ahead on short arcs from a place along the crest, falling and cooling,
     * carried on with the wave; never more than its height ahead of the nose.
     */
    private void embersForward(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite ember, double dirX,
                               double dirZ, double cx, double cy, double cz) {
        int n = embers(s, quality), n0 = embers(s, FxQuality.HIGH);
        long seed = s.seed();
        double period = 9;
        double ground = Fx2Hits.waveFrontPoint(s, t).y;
        for (int j = 0; j < Math.max(n, n0); j++) {
            if (!kept(seed, 961, j, n, n0)) continue;
            double phase = Fx2Shapes.hash(seed, 962, j) * period;
            double cyc = Math.floor((t + phase) / period), age = t + phase - cyc * period, at = t - age;
            if (at < 0) continue;
            double u = spread(seed, 963 + (long) cyc * 13, j, n0, 0.9, Fx2Shapes.hash(seed, 964 + (long) cyc * 13, j));
            Fx2Shapes.waveColumn(s, at, u, col);
            double phi = col[Fx2Shapes.COL_PHASE], hu = col[Fx2Shapes.COL_H];
            double on = Fx2Shapes.smooth(0.6, 1.0, phi) * (1 - Fx2Shapes.smooth(1.8, 2.2, phi));
            if (on < 0.04 || hu < 0.25 || col[Fx2Shapes.COL_K] < 0.2) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, at, u, 1, out);
            double scale = Math.sqrt(Math.max(0.3, hu));
            double fwd = (0.07 + 0.09 * Fx2Shapes.hash(seed, 965, j)) * scale, up = (0.08 + 0.1 * Fx2Shapes.hash(seed, 966, j)) * scale;
            double adv = Fx2Hits.waveFront(s, t) - Fx2Hits.waveFront(s, at);
            double ahead = Math.min(fwd * age, 0.9 * s.height());
            double side = (Fx2Shapes.hash(seed, 967, j) - 0.5) * 0.025 * age;
            double x = out[0] + dirX * (adv + ahead) - dirZ * side, z = out[2] + dirZ * (adv + ahead) + dirX * side;
            double y = out[1] + up * age - 0.03 * age * age;
            if (y < ground + 0.05) continue; // landed
            boolean gob = j % 5 == 0;
            double f = age / period;
            float size = (float) ((gob ? 0.13 : 0.055) * (0.8 + 0.4 * Fx2Shapes.hash(seed, 968, j)) * (1 - 0.35 * f));
            float a = (float) (on * (1 - f * f) * fade * (0.75 + 0.25 * Math.sin(t * 1.1 + j)));
            if (a < 0.03f) continue;
            float g = (float) ((gob ? 0.55 : 0.5 + 0.3 * Fx2Shapes.hash(seed, 969, j)) * (1 - 0.4 * f));
            spark(be, ember, (float) (x - cx), (float) (y - cy), (float) (z - cz), size, SheetPainter.argb(a, 1f, g, 0.12f));
        }
    }

    /** A small glowing square facing the camera (an ember), additive. */
    private void spark(FxBackend be, Sprite sp, float x, float y, float z, float size, int argb) {
        if (!axes(x, y, z)) return;
        float ax = rx * size, az = rz * size, bx = ux * size, by = uy * size, bz = uz * size;
        put(0, x - ax - bx, y - by, z - az - bz, sp.u(0), sp.v(1));
        put(1, x + ax - bx, y - by, z + az - bz, sp.u(1), sp.v(1));
        put(2, x + ax + bx, y + by, z + az + bz, sp.u(1), sp.v(0));
        put(3, x - ax + bx, y + by, z - az + bz, sp.u(0), sp.v(0));
        c[0] = c[1] = c[2] = c[3] = argb;
        be.quad(Layer.GLOW, q, c, FxBackend.FULL_BRIGHT);
    }

    // ------------------------------------------------------------------ spray thrown forward

    /**
     * Big soft puffs flung forward off the pitching lip (phase 1.7 to 3.1), each from a place along the crest, rising a
     * little, falling and growing as it goes, carried on with the wave; never more than its height ahead of the lip.
     */
    private void forwardSpray(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite mist, double dirX,
                              double dirZ, double cx, double cy, double cz, int light) {
        int n = puffs(s, quality), n0 = puffs(s, FxQuality.HIGH);
        long seed = s.seed();
        double period = 11;
        for (int j = 0; j < Math.max(n, n0); j++) {
            if (!kept(seed, 931, j, n, n0)) continue;
            double phase = Fx2Shapes.hash(seed, 932, j) * period;
            double cyc = Math.floor((t + phase) / period), age = t + phase - cyc * period, at = t - age;
            double u = spread(seed, 933 + (long) cyc * 11, j, n0, 0.8, Fx2Shapes.hash(seed, 934 + (long) cyc * 11, j));
            Fx2Shapes.waveColumn(s, at, u, col);
            double phi = col[Fx2Shapes.COL_PHASE], hu = col[Fx2Shapes.COL_H];
            double on = Fx2Shapes.smooth(1.6, 2.1, phi) * (1 - Fx2Shapes.smooth(2.7, 3.1, phi));
            if (on < 0.04 || hu < 0.8 || col[Fx2Shapes.COL_K] < 0.25) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, at, u, 1, out); // the lip's tip, as the puff left it
            double scale = Math.sqrt(hu / 4);
            double fwd = (0.12 + 0.16 * Fx2Shapes.hash(seed, 935, j)) * scale, up = (0.04 + 0.08 * Fx2Shapes.hash(seed, 936, j)) * scale;
            double adv = Fx2Hits.waveFront(s, t) - Fx2Hits.waveFront(s, at); // carried on with the wave
            double ahead = Math.min(fwd * age, 0.9 * s.height());
            double x = out[0] + dirX * (adv + ahead), z = out[2] + dirZ * (adv + ahead);
            double y = out[1] + up * age - 0.014 * age * age;
            double f = age / period;
            double size = Math.min((1 - Math.abs(2 * u - 1)) * s.width() / 1.3, hu * (0.11 + 0.08 * Fx2Shapes.hash(seed, 937, j)) * (0.7 + 0.9 * f));
            float a = (float) (0.5 * on * Math.sin(Math.PI * Math.min(1, f * 1.5 + 0.05)) * (1 - 0.6 * f) * fade);
            if (a < 0.02f) continue;
            billboard(be, mist, (float) (x - cx), (float) (y - cy), (float) (z - cz), (float) (size * 1.3), (float) size,
                    (float) ((Fx2Shapes.hash(seed, 938, j) - 0.5) * 0.8), SheetPainter.argb(a, 1f, 1f, 1f),
                    SheetPainter.argb(a * 0.8f, 0.86f, 0.93f, 0.97f), light);
        }
    }

    // ------------------------------------------------------------------ helpers

    /** How many items of a stratified group a quality draws (high's {@code n0} at their places; fewer kept by hash). */
    private static int nested(long seed, long salt, int nq, int n0) {
        if (nq >= n0) return nq;
        int kept = 0;
        for (int j = 0; j < n0; j++) if (kept(seed, salt, j, nq, n0)) kept++;
        return kept;
    }

    private static boolean kept(long seed, long salt, int j, int nq, int n0) {
        return j >= n0 || nq >= n0 || Fx2Shapes.hash(seed, salt, j) < nq / (double) n0;
    }

    /** Where item j lies across (0 to 1): high's evenly spread with a jitter, ultra's extra ones hashed. */
    private static double spread(long seed, long salt, int j, int n0, double jitter, double h) {
        return j < n0 ? (j + 0.5 + jitter * (h - 0.5)) / n0 : 0.04 + 0.92 * Fx2Shapes.hash(seed, salt, j);
    }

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
        ux = -rz * dy;
        uy = rz * dx - rx * dz;
        uz = rx * dy;
        return true;
    }

    private void billboard(FxBackend be, Sprite sp, float x, float y, float z, float hw, float hh, float rot, int top, int bottom,
                           int light) {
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
        be.quad(Layer.SHEET, q, c, light);
    }

    private void put(int corner, double x, double y, double z, float u, float v) {
        int o = corner * 5;
        q[o] = (float) x;
        q[o + 1] = (float) y;
        q[o + 2] = (float) z;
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
