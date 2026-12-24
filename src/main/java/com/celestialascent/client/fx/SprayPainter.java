package com.celestialascent.client.fx;

import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxBackend.Sprite;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;

/**
 * What a sheet throws off, drawn as camera-facing sprites over it: the spray of a wave's plunge (droplets streaking along
 * their arcs, a faint mist where the lip comes down) and the spray blown off its crest as it curls; spray spun up out of
 * a whirlpool's eye; embers rising off lava. The white water itself is the sheet (its layers churn and foam). Every
 * sprite is a pure function of the spec, its index and the time (hashed from the seed, like the sheets), so every client
 * draws the same ones. Only the full form draws any ({@link FxForm#FULL}: not at low quality, not past 64 blocks).
 *
 * <p>The qualities' sprites nest: high places its sprites; medium keeps a hashed share of exactly those (an index-placed
 * group keeps its first ones), ultra adds more; so a change of quality only adds or drops sprites and never moves the
 * others. Version independent (an {@link FxBackend}); one instance per thread.
 */
final class SprayPainter {
    private final double[] out = new double[Fx2Shapes.OUT];
    private final double[] col = new double[Fx2Shapes.COL];
    private final float[] q = new float[20];
    private final int[] c = new int[4];
    /** The last billboard's axes in the view: right and up (camera relative, unit length). */
    private float rx, rz, ux, uy, uz;
    /** The wave's travel direction on the ground (x, z), unit length, set per effect. */
    private double dirX, dirZ;

    /**
     * The most vertices an effect's spray takes at a quality and form (one quad per sprite, every sprite it may draw),
     * for the frame's budget.
     */
    int estimate(Spec s, FxQuality quality, FxForm form) {
        if (form != FxForm.FULL) return 0;
        long seed = s.seed();
        int n = 0;
        if (s.kind() == Kind.WAVE && s.material() == Fx2.Material.WATER) {
            n = plungeDrops(s, quality) + crestDrops(s, quality) + lipDrops(s, quality) + frontDrops(s, quality)
                    + nested(seed, 739, mists(s, quality), mists(s, FxQuality.HIGH))
                    + nested(seed, 766, spindrifts(s, quality), spindrifts(s, FxQuality.HIGH))
                    + nested(seed, 789, billowColumns(s, quality), billowColumns(s, FxQuality.HIGH)) * BILLOW_PUFFS;
        } else if (s.kind() == Kind.FUNNEL && s.has(Fx2.VORTEX) && s.material() == Fx2.Material.WATER) {
            int r = rimDrops(s, quality);
            n = 16 + r + r / 2;
        } else if (jetDetails(s)) {
            n = nested(seed, 1501, jetPuffs(s, quality), jetPuffs(s, FxQuality.HIGH))
                    + nested(seed, 1521, jetDrops(s, quality), jetDrops(s, FxQuality.HIGH)) + JET_CROWN;
        }
        if (s.material() == Fx2.Material.LAVA) n += embers(s, quality);
        return n * 4;
    }

    /**
     * How many items of a stratified group a quality draws: high's {@code n0} at their places; fewer ({@code nq < n0}):
     * those of high's whose hash lies under the share; more: high's and the extra ones.
     */
    private static int nested(long seed, long salt, int nq, int n0) {
        if (nq >= n0) return nq;
        int kept = 0;
        for (int j = 0; j < n0; j++) if (kept(seed, salt, j, nq, n0)) kept++;
        return kept;
    }

    /** Whether item j of a stratified group ({@link #nested}) is drawn at a quality that draws {@code nq} of high's {@code n0}. */
    private static boolean kept(long seed, long salt, int j, int nq, int n0) {
        return j >= n0 || nq >= n0 || Fx2Shapes.hash(seed, salt, j) < nq / (double) n0;
    }

    /** Where item j of a stratified group lies across (0 to 1): high's evenly spread with a jitter, ultra's extra ones hashed. */
    private static double spread(long seed, long salt, int j, int n0, double jitter, double h) {
        return j < n0 ? (j + 0.5 + jitter * (h - 0.5)) / n0 : 0.04 + 0.92 * Fx2Shapes.hash(seed, salt, j);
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

    private static int rimDrops(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * Math.PI * s.width() * 0.5 * Math.max(0.3, q.sparkle)), 5, 36);
    }

    private static int spindrifts(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * s.width() * 2.4 * Math.max(0.3, q.sparkle)), 4, 90);
    }

    private static int lipDrops(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * s.width() * 1.5 * q.sparkle), 3, 60);
    }

    /** Columns of white water billows along the crest; each rolls {@link #BILLOW_PUFFS} puffs. */
    private static int billowColumns(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * s.width() * 1.6 * Math.max(0.3, q.sparkle)), 4, 64);
    }

    private static final int BILLOW_ROWS = 4, BILLOW_PER_ROW = 2, BILLOW_PUFFS = BILLOW_ROWS * BILLOW_PER_ROW;
    /** Where each row of billows sits on the collapsed water (v up its body: 1 its front) and how big it is. */
    private static final double[] ROW_V = {1, 0.86, 0.68, 0}, ROW_R = {0.14, 0.17, 0.13, 0.09};

    private static int frontDrops(Spec s, FxQuality q) {
        return (int) clamp(Math.round(2 * s.width() * 2.2 * q.sparkle), 4, 90);
    }

    private static int embers(Spec s, FxQuality q) {
        double area = switch (s.kind()) {
            case WAVE -> 2 * s.width() * Math.max(1, s.height());
            case POOL -> Math.PI * s.width() * s.width();
            default -> 6 * Math.max(1, s.width());
        };
        return (int) clamp(Math.round(area / 5 * q.sparkle), 2, 40);
    }

    void paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, double cx, double cy, double cz,
               int light) {
        if (fade <= 0.01f || form != FxForm.FULL) return;
        boolean water = s.material() == Fx2.Material.WATER;
        double dx = s.to().x - s.from().x, dz = s.to().z - s.from().z, dl = Math.max(1e-6, Math.hypot(dx, dz));
        dirX = dx / dl;
        dirZ = dz / dl;
        if (s.kind() == Kind.WAVE && water) {
            Sprite spray = be.sprite(FxSprites.SPRAY), puff = be.sprite(FxSprites.WHITEWATER), mist = be.sprite(FxSprites.MIST);
            plunge(be, s, t, fade, quality, spray, mist, cx, cy, cz, light);
            crest(be, s, t, fade, quality, spray, cx, cy, cz, light);
            spindrift(be, s, t, fade, quality, mist, cx, cy, cz, light);
            lip(be, s, t, fade, quality, spray, cx, cy, cz, light);
            billows(be, s, t, fade, quality, puff, spray, cx, cy, cz, light);
        } else if (s.kind() == Kind.FUNNEL && s.has(Fx2.VORTEX) && water) {
            eye(be, s, t, fade, be.sprite(FxSprites.SPRAY), cx, cy, cz, light);
            rim(be, s, t, fade, quality, be.sprite(FxSprites.SPRAY), be.sprite(FxSprites.MIST), cx, cy, cz, light);
        } else if (jetDetails(s)) {
            jet(be, s, t, fade, quality, be.sprite(FxSprites.SPRAY), be.sprite(FxSprites.MIST), cx, cy, cz, light);
        }
        if (s.material() == Fx2.Material.LAVA) embers(be, s, t, fade, quality, be.sprite(FxSprites.EMBER), cx, cy, cz);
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
            double adv = Fx2Hits.waveFront(s, t) - Fx2Hits.waveFront(s, at); // carried on with the wave
            double x = out[0] + (dirX * fwd - dirZ * side) * age + dirX * adv, z = out[2] + (dirZ * fwd + dirX * side) * age
                    + dirZ * adv;
            double vx = dirX * fwd - dirZ * side, vy = up - 0.045 * age, vz = dirZ * fwd + dirX * side;
            double f = age / life;
            float w = (float) ((0.05 + 0.09 * Fx2Shapes.hash(seed, 706, j)) * (0.75 + 0.35 * scale));
            float a = (float) ((1 - f * f) * fade * 0.9);
            streak(be, spray, (float) (x - cx), (float) (y - cy), (float) (z - cz), vx, vy, vz, w, 3.2f,
                    SheetPainter.argb(a, 1f, 1f, 1f), SheetPainter.argb(a, 0.86f, 0.93f, 0.97f), light);
        }
        int m = mists(s, quality), m0 = mists(s, FxQuality.HIGH);
        for (int j = 0; j < Math.max(m, m0); j++) {
            if (!kept(seed, 739, j, m, m0)) continue;
            double u = spread(seed, 734, j, m0, 0.6, Fx2Shapes.hash(seed, 730, j));
            double at = Fx2Shapes.wavePlungeTick(s, u) + 1.5 * Fx2Shapes.hash(seed, 731, j);
            double age = t - at, life = 12 + 6 * Fx2Shapes.hash(seed, 732, j);
            if (age < 0 || age > life) continue;
            Fx2Shapes.waveColumn(s, at, u, col);
            double hu = col[Fx2Shapes.COL_H];
            if (hu < 0.5 || col[Fx2Shapes.COL_K] < 0.2) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, at, u, 1, out);
            double f = age / life;
            double size = hu * (0.2 + 0.12 * Fx2Shapes.hash(seed, 733, j)) * (0.7 + 0.6 * f);
            double adv = Fx2Hits.waveFront(s, t) - Fx2Hits.waveFront(s, at);
            double x = out[0] + dirX * (0.08 * age + adv), z = out[2] + dirZ * (0.08 * age + adv), y = out[1] + size * 0.3 + 0.02 * age;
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
            double adv = Fx2Hits.waveFront(s, t) - Fx2Hits.waveFront(s, at); // carried on with the crest
            double x = out[0] + dirX * (adv - back * age), z = out[2] + dirZ * (adv - back * age);
            double y = out[1] + up * age - 0.006 * age * age;
            double f = age / period;
            float w = (float) ((0.04 + 0.06 * Fx2Shapes.hash(seed, 724, j)) * (1 + f));
            float a = (float) (on * (1 - f) * fade * 0.8);
            streak(be, spray, (float) (x - cx), (float) (y - cy), (float) (z - cz), -dirX * back, up - 0.012 * age,
                    -dirZ * back, w, 3f, SheetPainter.argb(a, 1f, 1f, 1f), SheetPainter.argb(a, 0.9f, 0.95f, 1f), light);
        }
    }

    /**
     * Spindrift: as the crest steepens and curls, fine spray tears off it and streams up and back over it, a frayed white
     * veil along the crest that shows against the sky from in front (the wind of its own rush).
     */
    private void spindrift(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite mist,
                           double cx, double cy, double cz, int light) {
        int n = spindrifts(s, quality), n0 = spindrifts(s, FxQuality.HIGH);
        long seed = s.seed();
        double period = 12;
        for (int j = 0; j < Math.max(n, n0); j++) {
            if (!kept(seed, 766, j, n, n0)) continue;
            double phase = Fx2Shapes.hash(seed, 760, j) * period;
            double cyc = Math.floor((t + phase) / period), age = t + phase - cyc * period, at = t - age;
            double u = spread(seed, 767 + (long) cyc * 13, j, n0, 0.8, Fx2Shapes.hash(seed, 761 + (long) cyc * 13, j));
            Fx2Shapes.waveColumn(s, at, u, col);
            double phi = col[Fx2Shapes.COL_PHASE], hu = col[Fx2Shapes.COL_H];
            double on = Fx2Shapes.smooth(0.6, 1.5, phi) * (1 - Fx2Shapes.smooth(2.6, 3.2, phi));
            if (on < 0.04 || hu < 0.6 || col[Fx2Shapes.COL_K] < 0.25) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, at, u, 0.72, out); // the crest's top
            double scale = Math.sqrt(hu / 4);
            double up = (0.03 + 0.05 * Fx2Shapes.hash(seed, 762, j)) * scale, back = (0.1 + 0.12 * Fx2Shapes.hash(seed, 763, j)) * scale;
            double f = age / period;
            double adv = Fx2Hits.waveFront(s, t) - Fx2Hits.waveFront(s, at); // carried on with the crest
            double x = out[0] + dirX * (adv - back * age), z = out[2] + dirZ * (adv - back * age);
            double y = out[1] + 0.04 * hu + up * age;
            double size = hu * (0.09 + 0.08 * Fx2Shapes.hash(seed, 764, j)) * (0.6 + 1.3 * f);
            float a = (float) (0.55 * on * Math.sin(Math.PI * Math.min(1, f * 1.6 + 0.04)) * (1 - 0.5 * f) * fade);
            billboard(be, Layer.SHEET, mist, (float) (x - cx), (float) (y - cy), (float) (z - cz), (float) (size * 2.3), (float) size,
                    (float) ((Fx2Shapes.hash(seed, 765, j) - 0.5) * 0.5), SheetPainter.argb(a, 1f, 1f, 1f),
                    SheetPainter.argb(a * 0.75f, 0.88f, 0.94f, 0.98f), light);
        }
    }

    /** Spray thrown off the lip as it pitches: droplets flung forward out of its tip, falling in front of the face. */
    private void lip(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite spray,
                     double cx, double cy, double cz, int light) {
        int n = lipDrops(s, quality);
        long seed = s.seed();
        double period = 9;
        for (int j = 0; j < n; j++) {
            double phase = Fx2Shapes.hash(seed, 770, j) * period;
            double cyc = Math.floor((t + phase) / period), age = t + phase - cyc * period, at = t - age;
            double u = 0.05 + 0.9 * Fx2Shapes.hash(seed, 771 + (long) cyc * 17, j);
            Fx2Shapes.waveColumn(s, at, u, col);
            double phi = col[Fx2Shapes.COL_PHASE], hu = col[Fx2Shapes.COL_H];
            double on = Fx2Shapes.smooth(1.45, 1.9, phi) * (1 - Fx2Shapes.smooth(2.6, 3.0, phi));
            if (on < 0.05 || hu < 0.6 || col[Fx2Shapes.COL_K] < 0.25) continue;
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, at, u, 1, out); // the lip's tip
            double scale = Math.sqrt(hu / 4);
            double fwd = (0.06 + 0.14 * Fx2Shapes.hash(seed, 772, j)) * scale, up = (0.02 + 0.09 * Fx2Shapes.hash(seed, 773, j)) * scale;
            double side = (Fx2Shapes.hash(seed, 774, j) - 0.5) * 0.06;
            double vx = dirX * fwd - dirZ * side, vz = dirZ * fwd + dirX * side;
            double y = out[1] + up * age - 0.03 * age * age;
            if (y < out[1] - hu) continue;
            double f = age / period;
            float w = (float) ((0.04 + 0.07 * Fx2Shapes.hash(seed, 775, j)) * (0.8 + 0.4 * scale));
            float a = (float) (on * (1 - f * f) * fade * 0.85);
            double adv = Fx2Hits.waveFront(s, t) - Fx2Hits.waveFront(s, at);
            out[0] += dirX * adv;
            out[2] += dirZ * adv;
            streak(be, spray, (float) (out[0] + vx * age - cx), (float) (y - cy), (float) (out[2] + vz * age - cz), vx, up - 0.06 * age, vz,
                    w, 3f, SheetPainter.argb(a, 1f, 1f, 1f), SheetPainter.argb(a, 0.86f, 0.93f, 0.97f), light);
        }
    }

    /** How far ahead of the foot the white water's front row is, {@code pb} (0 to 1) of the way from the plunge to the end. */
    private static double billowLead(double big, double pb) {
        double ease = 1 - (1 - pb) * (1 - pb);
        return big * (0.45 + 0.35 * ease) + Math.min(0.45 * big, 1.8) * ease;
    }

    /**
     * The white water after the lip lands: rows of billowing foam rolling forward over the collapsed water (the front row
     * low and wide, the collapsed lip's billow tallest behind it, a lower row trailing), each a lumpy roll of foam puffs
     * turning forward as it goes, their heights varying along the crest, dark water left between them; spray churned up
     * off the front; the rolls shrink and thin out as the surge runs out.
     */
    private void billows(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite puff, Sprite spray,
                         double cx, double cy, double cz, int light) {
        int n = billowColumns(s, quality), n0 = billowColumns(s, FxQuality.HIGH);
        long seed = s.seed();
        double rx = -dirZ, rz = dirX;
        double w = s.width();
        net.minecraft.world.phys.Vec3 front = Fx2Hits.waveFrontPoint(s, t); // once per effect
        double life = Fx2Hits.life(s);
        for (int j = 0; j < Math.max(n, n0); j++) {
            if (!kept(seed, 789, j, n, n0)) continue;
            double u = spread(seed, 788, j, n0, 0.7, Fx2Shapes.hash(seed, 780, j));
            double plunge = Fx2Shapes.wavePlungeTick(s, u);
            double age = t - plunge;
            if (age < -0.5) continue;
            double pb = Fx2Shapes.clamp(age / Math.max(1, life - plunge), 0, 1);
            Fx2Shapes.waveColumn(s, plunge, u, col);
            double big = col[Fx2Shapes.COL_H], k = col[Fx2Shapes.COL_K];
            if (big < 0.4 || k < 0.15) continue;
            double across = (2 * u - 1) * w;
            double lead = billowLead(big, pb);
            double vary = 0.65 + 0.7 * Fx2Shapes.hash(seed, 781, j);
            double grow = Fx2Shapes.smooth(-0.5, 3.5, age), thin = 1 - Fx2Shapes.smooth(0.35, 1, pb);
            double alpha = fade * Math.sqrt(k) * Fx2Shapes.smooth(-0.5, 1.5, age) * (1 - Fx2Shapes.smooth(0.55, 1, pb));
            if (alpha < 0.02) continue;
            for (int row = 0; row < BILLOW_ROWS; row++) {
                double rad = big * ROW_R[row] * vary * grow * (0.35 + 0.65 * thin) * (0.8 + 0.4 * Fx2Shapes.hash(seed, 782 + row, j));
                if (rad < 0.06) continue;
                double bx, by, bz; // the roll's axis: on the collapsed water, or (the last row) the surge running out ahead
                if (row < 3) {
                    Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, t, u, ROW_V[row], out);
                    bx = out[0];
                    by = out[1] - front.y + rad * 0.35;
                    bz = out[2];
                } else {
                    bx = front.x + dirX * lead + rx * across;
                    by = rad * 0.5;
                    bz = front.z + dirZ * lead + rz * across;
                }
                double spin = age * (0.22 + 0.08 * Fx2Shapes.hash(seed, 783 + row, j));
                for (int p = 0; p < BILLOW_PER_ROW; p++) {
                    double th = Fx2Shapes.hash(seed, 784 + row * 3 + p, j) * 6.283 + spin;
                    double along = rad * 0.5 * Math.sin(th);
                    double y = by + rad * 0.4 * Math.cos(th);
                    double size = rad * (0.95 + 0.45 * Fx2Shapes.hash(seed, 790 + row * 3 + p, j));
                    double off = (Fx2Shapes.hash(seed, 795 + row * 3 + p, j) - 0.5) * 0.9 * w / n0;
                    double x = bx + dirX * along + rx * off, z = bz + dirZ * along + rz * off;
                    float a = (float) (alpha * (0.62 + 0.25 * Math.cos(th)));
                    float g = (float) (0.8 + 0.12 * Math.cos(th));
                    billboard(be, Layer.SHEET, puff, (float) (x - cx), (float) (front.y + y - cy), (float) (z - cz), (float) size,
                            (float) size, (float) th, SheetPainter.argb(a, 0.98f, 0.99f, 1f),
                            SheetPainter.argb(a, 0.66f * g + 0.1f, 0.75f * g + 0.1f, 0.8f * g + 0.12f), light);
                }
            }
        }
        // spray churned up off the front of the surge
        int m = frontDrops(s, quality);
        double period = 8;
        for (int j = 0; j < m; j++) {
            double phase = Fx2Shapes.hash(seed, 800, j) * period;
            double cyc = Math.floor((t + phase) / period), age = t + phase - cyc * period, at = t - age;
            double u = 0.05 + 0.9 * Fx2Shapes.hash(seed, 801 + (long) cyc * 19, j);
            double plunge = Fx2Shapes.wavePlungeTick(s, u);
            double since = at - plunge;
            if (since < 0) continue;
            double pb = Fx2Shapes.clamp(since / Math.max(1, life - plunge), 0, 1);
            double on = 1 - Fx2Shapes.smooth(0.3, 0.75, pb);
            if (on < 0.05) continue;
            Fx2Shapes.waveColumn(s, plunge, u, col);
            double big = col[Fx2Shapes.COL_H];
            if (big < 0.4 || col[Fx2Shapes.COL_K] < 0.2) continue;
            double lead = billowLead(big, pb);
            double across = (2 * u - 1) * w;
            double scale = Math.sqrt(big / 4);
            double fwd = (0.05 + 0.12 * Fx2Shapes.hash(seed, 802, j)) * scale, up = (0.1 + 0.18 * Fx2Shapes.hash(seed, 803, j)) * scale;
            double y = big * 0.25 + up * age - 0.035 * age * age;
            if (y < 0) continue;
            double x = front.x + dirX * (lead + fwd * age) + rx * across, z = front.z + dirZ * (lead + fwd * age) + rz * across;
            float wd = (float) ((0.04 + 0.08 * Fx2Shapes.hash(seed, 804, j)) * (0.8 + 0.4 * scale));
            float a = (float) (on * (1 - age / period) * fade * 0.9);
            streak(be, spray, (float) (x - cx), (float) (front.y + y - cy), (float) (z - cz), dirX * fwd, up - 0.07 * age, dirZ * fwd,
                    wd, 3f, SheetPainter.argb(a, 1f, 1f, 1f), SheetPainter.argb(a, 0.86f, 0.93f, 0.97f), light);
        }
    }

    // ------------------------------------------------------------------ whirlpool

    /** Spray spun up out of the eye, round and round, rising and thinning out. */
    private void eye(FxBackend be, Spec s, double t, float fade, Sprite spray, double cx, double cy, double cz, int light) {
        double scale = Fx2Hits.funnelScale(s, t), spin = Fx2Hits.funnelSpin(s, t);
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

    /**
     * Spray flung off the whirlpool's churning lip: droplets thrown up and on round it with the spin, falling back; and a
     * thin mist hanging over the lip.
     */
    private void rim(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite spray, Sprite mist,
                     double cx, double cy, double cz, int light) {
        double scale = Fx2Hits.funnelScale(s, t);
        if (scale < 0.15) return;
        int n = rimDrops(s, quality);
        long seed = s.seed();
        double rad = s.width() * scale, dirSpin = s.has(Fx2.COUNTER_CLOCKWISE) ? -1 : 1;
        double lipV = Math.pow(0.8, 1 / 1.35), period = 10;
        double sc = Math.sqrt(Math.max(0.3, s.width()) / 5);
        for (int j = 0; j < n; j++) {
            double phase = Fx2Shapes.hash(seed, 810, j) * period;
            double cyc = Math.floor((t + phase) / period), age = t + phase - cyc * period, at = t - age;
            double u = Fx2Shapes.hash(seed, 811 + (long) cyc * 7, j);
            Fx2Shapes.surface(s, 0, at, u, lipV, out);
            if (out[Fx2Shapes.BODY] < 0.3) continue;
            double ox = out[0] - s.from().x, oz = out[2] - s.from().z, ol = Math.max(1e-6, Math.hypot(ox, oz));
            double tx = -oz / ol * dirSpin, tz = ox / ol * dirSpin; // along the spin
            double along = (0.1 + 0.12 * Fx2Shapes.hash(seed, 812, j)) * sc, outw = (0.02 + 0.05 * Fx2Shapes.hash(seed, 813, j)) * sc;
            double up = (0.07 + 0.11 * Fx2Shapes.hash(seed, 814, j)) * sc;
            double vx = tx * along + ox / ol * outw, vz = tz * along + oz / ol * outw;
            double y = out[1] + up * age - 0.03 * age * age;
            if (y < out[1] - 0.2) continue;
            double f = age / period;
            float w = (float) ((0.06 + 0.08 * Fx2Shapes.hash(seed, 815, j)) * (0.8 + 0.4 * sc));
            float a = (float) ((1 - f * f) * fade * scale * 0.85);
            streak(be, spray, (float) (out[0] + vx * age - cx), (float) (y - cy), (float) (out[2] + vz * age - cz), vx, up - 0.06 * age, vz,
                    w, 1.4f, SheetPainter.argb(a, 1f, 1f, 1f), SheetPainter.argb(a, 0.86f, 0.93f, 0.97f), light);
        }
        int m = n / 2;
        double mp = 16;
        for (int j = 0; j < m; j++) {
            double phase = Fx2Shapes.hash(seed, 820, j) * mp;
            double cyc = Math.floor((t + phase) / mp), age = t + phase - cyc * mp, at = t - age;
            double u = Fx2Shapes.hash(seed, 821 + (long) cyc * 5, j);
            Fx2Shapes.surface(s, 0, at, u, lipV, out);
            if (out[Fx2Shapes.BODY] < 0.3) continue;
            double f = age / mp;
            double size = rad * (0.07 + 0.05 * Fx2Shapes.hash(seed, 822, j)) * (0.7 + 0.8 * f);
            float a = (float) (0.32 * Math.sin(Math.PI * Math.min(1, f * 1.5 + 0.05)) * (1 - f) * fade * scale);
            billboard(be, Layer.SHEET, mist, (float) (out[0] - cx), (float) (out[1] + size * 0.4 + 0.03 * age - cy), (float) (out[2] - cz),
                    (float) (size * 1.5), (float) size, 0, SheetPainter.argb(a, 1f, 1f, 1f), SheetPainter.argb(a * 0.7f, 0.9f, 0.95f, 1f),
                    light);
        }
    }

    // ------------------------------------------------------------------ a jet of water

    /**
     * Whether a sheet is a churning jet of water ({@code TURBULENT} water tube: the Tide's water jet and riptide) that
     * throws off spray: a mist skin peeling off its sides, droplets breaking off and falling, spray at its head, and where
     * it has landed a crown of spray rising round its end.
     */
    static boolean jetDetails(Spec s) {
        return s.kind() == Kind.TUBE && s.material() == Fx2.Material.WATER && s.has(Fx2.TURBULENT);
    }

    private static int jetPuffs(Spec s, FxQuality q) {
        return (int) clamp(Math.round(s.from().distanceTo(s.to()) * 1.1 * Math.max(0.35, q.sparkle)), 4, 36);
    }

    private static int jetDrops(Spec s, FxQuality q) {
        return (int) clamp(Math.round(s.from().distanceTo(s.to()) * 1.4 * Math.max(0.35, q.sparkle)), 4, 44);
    }

    /** Spray streaks in the crown round a landed jet's end (or puffs round its head while it shoots out). */
    static final int JET_CROWN = 10;
    private final double[] jp = new double[3];

    private void jet(FxBackend be, Spec s, double t, float fade, FxQuality quality, Sprite spray, Sprite mist, double cx, double cy, double cz,
                     int light) {
        double head = Fx2Hits.tubeHead(s, t), tail = Fx2Hits.tubeTail(s, t);
        if (head - tail < 0.02) return;
        long seed = s.seed();
        double ax = s.to().x - s.from().x, ay = s.to().y - s.from().y, az = s.to().z - s.from().z, al = Math.sqrt(ax * ax + ay * ay + az * az);
        if (al < 1e-3) return;
        ax /= al;
        ay /= al;
        az /= al;
        double sxv = az, szv = -ax, sl = Math.max(1e-4, Math.hypot(sxv, szv)); // sideways, flat
        sxv /= sl;
        szv /= sl;
        double uxv = ay * szv, uyv = az * sxv - ax * szv, uzv = -ay * sxv; // the jet's own up
        // the mist skin: soft puffs peeling off its sides and drifting away, thinning
        int n = jetPuffs(s, quality), n0 = jetPuffs(s, FxQuality.HIGH);
        for (int j = 0; j < Math.max(n, n0); j++) {
            if (!kept(seed, 1501, j, n, n0)) continue;
            double period = 12, phase = Fx2Shapes.hash(seed, 1502, j) * period;
            double cyc = Math.floor((t + phase) / period), age = t + phase - cyc * period;
            double f = tail + (head - tail) * Fx2Shapes.hash(seed, 1503 + (long) cyc * 7, j);
            Fx2Hits.tubePoint(s, f, jp);
            double r = Fx2Hits.tubeRadius(s, f), a = Fx2Shapes.hash(seed, 1504 + (long) cyc * 7, j) * Math.PI * 2;
            double ox = sxv * Math.cos(a) + uxv * Math.sin(a), oy = uyv * Math.sin(a), oz = szv * Math.cos(a) + uzv * Math.sin(a);
            double d = r * 1.05 + 0.06 * age;
            float x = (float) (jp[0] + ox * d - cx), y = (float) (jp[1] + oy * d - 0.004 * age * age - cy), z = (float) (jp[2] + oz * d - cz);
            float size = (float) (r * 0.75 + 0.05 * age), al1 = (float) (0.32 * (1 - age / period) * Math.min(1, age / 2) * fade);
            if (al1 < 0.02f) continue;
            billboard(be, Layer.SHEET, mist, x, y, z, size, size, (float) (a * 0.3), SheetPainter.argb(al1, 0.96f, 0.98f, 1f),
                    SheetPainter.argb(al1 * 0.8f, 0.86f, 0.93f, 0.97f), light);
        }
        // droplets breaking off and falling
        int m = jetDrops(s, quality), m0 = jetDrops(s, FxQuality.HIGH);
        for (int j = 0; j < Math.max(m, m0); j++) {
            if (!kept(seed, 1521, j, m, m0)) continue;
            double period = 10, phase = Fx2Shapes.hash(seed, 1522, j) * period;
            double cyc = Math.floor((t + phase) / period), age = t + phase - cyc * period;
            double f = tail + (head - tail) * Fx2Shapes.hash(seed, 1523 + (long) cyc * 7, j);
            Fx2Hits.tubePoint(s, f, jp);
            double r = Fx2Hits.tubeRadius(s, f), a = Fx2Shapes.hash(seed, 1524 + (long) cyc * 7, j) * Math.PI * 2;
            double vx = ax * 0.12 + sxv * Math.cos(a) * 0.05, vy = -0.02, vz = az * 0.12 + szv * Math.cos(a) * 0.05;
            double x = jp[0] + sxv * Math.cos(a) * r + vx * age, y = jp[1] - r * 0.8 + vy * age - 0.02 * age * age, z = jp[2] + szv * Math.cos(a) * r + vz * age;
            float al1 = (float) (0.7 * (1 - age / period) * fade);
            if (al1 < 0.03f) continue;
            streak(be, spray, (float) (x - cx), (float) (y - cy), (float) (z - cz), vx, vy - 0.04 * age, vz, 0.035f, 2.2f,
                    SheetPainter.argb(al1, 1f, 1f, 1f), SheetPainter.argb(al1 * 0.7f, 0.85f, 0.93f, 1f), light);
        }
        // its head: spray bursting off it while it shoots out; landed, a crown of spray rising round its end
        boolean landed = head >= 0.999;
        Fx2Hits.tubePoint(s, head, jp);
        for (int k = 0; k < JET_CROWN; k++) {
            double period = 8, phase = Fx2Shapes.hash(seed, 1541, k) * period;
            double age = (t + phase) % period, a = (k + Fx2Shapes.hash(seed, 1542, k)) / JET_CROWN * Math.PI * 2;
            double r = Fx2Hits.tubeRadius(s, head);
            double out = landed ? r + 0.12 * age : r * 0.6 + 0.08 * age, up = landed ? 0.22 * age - 0.025 * age * age : 0.05 * age;
            double x = jp[0] + Math.cos(a) * out, y = jp[1] + up, z = jp[2] + Math.sin(a) * out;
            float al1 = (float) (0.75 * (1 - age / period) * fade);
            if (al1 < 0.03f) continue;
            if (landed) {
                streak(be, spray, (float) (x - cx), (float) (y - cy), (float) (z - cz), Math.cos(a) * 0.12, 0.22 - 0.05 * age, Math.sin(a) * 0.12,
                        0.05f, 2.4f, SheetPainter.argb(al1, 1f, 1f, 1f), SheetPainter.argb(al1 * 0.7f, 0.85f, 0.93f, 1f), light);
            } else {
                float size = (float) (r * 0.9 + 0.06 * age);
                billboard(be, Layer.SHEET, mist, (float) (x - cx), (float) (y - cy), (float) (z - cz), size, size, (float) a,
                        SheetPainter.argb(al1 * 0.6f, 1f, 1f, 1f), SheetPainter.argb(al1 * 0.5f, 0.88f, 0.94f, 0.98f), light);
            }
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

    /**
     * A sprite facing the camera at (x, y, z) relative to it, {@code hw} by {@code hh} from its centre, turned by
     * {@code rot} in the view; corners shaded from {@code bottom} to {@code top} by their height.
     */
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
