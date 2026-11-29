package com.celestialascent.core;

import com.celestialascent.boss.Telegraph;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The shapes of Fx 2.0 as pure functions of a {@link Spec} and the ticks since it started ({@code t}, fractional between
 * ticks). Common code: the client renderer draws exactly these surfaces, and a boss's hit logic reads the same functions
 * for what moves (a wave's front, a jet's head, a funnel's radius), so what players see and what hits them never drift
 * apart. Nothing here is random: noise and branches come from the spec's seed.
 *
 * <p>Sheets are surfaces over two parameters {@code u, v} in [0, 1] ({@link #surface}); a wave has three parts (its
 * body, its face, the foam on the ground), every other sheet one. {@link #bounds} is the box an effect never leaves in
 * its whole life (culling, tests).
 */
public final class Fx2Shapes {
    private Fx2Shapes() {}

    /**
     * Ticks a wave takes after its travel to break, roll on as white water and drain (its crest breaks a little earlier
     * where the break starts and later where it ends: the break peels along it, {@link #waveBreakStart}).
     */
    public static final int WAVE_BREAK = 20;
    /** Most ticks between the first and the last part of a crest breaking. */
    static final double WAVE_PEEL = 10;
    /** Share of a wave's width over which each of its ends tapers to nothing (at most 5 blocks). */
    static final double WAVE_TAPER = 0.22;
    /** The wave's parts: body (back, crest, lip), face (the front under the lip), foam (on the ground at its foot). */
    public static final int WAVE_BODY = 0, WAVE_FACE = 1, WAVE_FOAM = 2;
    /**
     * Slots of {@link #surface}'s output: position, the body's opacity (0 to 1), the band's (foam or glow) opacity, how
     * deep the material is there (0 a thin edge or film, 1 its thick body: darker and more opaque), for lava how far it
     * has cooled there (0 molten, glowing; toward 0.3 torn crust floating apart; 1 a closed crust with hairline cracks; 0 for
     * the other materials), and how much of the sky it does not
     * see (visual only: 0 open, 1 deep under a wave's lip or down a whirlpool's throat).
     */
    public static final int X = 0, Y = 1, Z = 2, BODY = 3, BAND = 4, DEEP = 5, CRUST = 6, SHADE = 7, OUT = 8;
    /** How far a funnel's surface turns from its bottom to its top (radians): its streaks spiral. */
    static final double FUNNEL_TWIST = 1.6;
    /** How far a whirlpool's surface turns from its rim to its eye (radians): its flow lines spiral in. */
    static final double VORTEX_TWIST = 3.4;
    /** Bolt and arc roughness: how far (share of the length) the channel may stray sideways. */
    static final double BOLT_ROUGH = 0.32, ARC_ROUGH = 0.22, BRANCH_ROUGH = 0.35, BRANCH_MAX = 0.42;

    /** Ticks from the start until the effect is gone. */
    public static int life(Spec s) {
        return s.kind() == Kind.WAVE ? s.ticks() + WAVE_BREAK : s.ticks();
    }

    /** How many sheets make up the effect (0 for bolts and arcs): a wave 3, a whirlpool with a spout 2. */
    public static int parts(Spec s) {
        if (s.kind() == Kind.WAVE) return 3;
        if (s.kind() == Kind.FUNNEL && s.has(Fx2.VORTEX)) return vortexSpout(s) > 0.5 ? 2 : 1;
        return s.kind().isSheet() ? 1 : 0;
    }

    /** Whether {@code u} runs once around (funnel, tube, dome): u 0 and 1 are the same points. */
    public static boolean closedU(Spec s) {
        return s.kind() == Kind.FUNNEL || s.kind() == Kind.TUBE || s.kind() == Kind.DOME;
    }

    /**
     * One point of a sheet: part {@code part} at {@code (u, v)}, {@code t} ticks after the start. Writes world position
     * and the body's and band's opacity into {@code out} ({@link #OUT} slots). Parameters:
     * <ul>
     *   <li>wave: u across (0 the left edge seen along its travel), v up its body from the back foot over the crest to
     *       the lip's tip; its face from the foot (the front) up to the lip; its foam from behind the foot to ahead;</li>
     *   <li>wall: u along {@code from} to {@code to}, v up;</li>
     *   <li>funnel, tube, dome: u around; v up the funnel, along the tube (tail to head), up the dome; a whirlpool
     *       ({@link Fx2#VORTEX}): its bowl from the eye (v 0) out to the rim, its spout (part 1) up from the eye;</li>
     *   <li>pool: u and v across a square around its centre (points outside the pool lie on its edge).</li>
     * </ul>
     */
    public static void surface(Spec s, int part, double t, double u, double v, double[] out) {
        out[SHADE] = 0;
        switch (s.kind()) {
            case WAVE -> wave(s, part, t, u, v, out);
            case WALL -> wall(s, t, u, v, out);
            case FUNNEL -> {
                if (s.has(Fx2.VORTEX)) vortex(s, part, t, u, v, out);
                else funnel(s, t, u, v, out);
            }
            case TUBE -> tube(s, t, u, v, out);
            case POOL -> pool(s, t, u, v, out);
            case DOME -> dome(s, t, u, v, out);
            default -> {
                out[X] = s.from().x;
                out[Y] = s.from().y;
                out[Z] = s.from().z;
                out[BODY] = out[BAND] = out[DEEP] = out[CRUST] = 0;
            }
        }
    }

    // ================================================================== wave

    /** Horizontal length of the wave's path. */
    public static double waveLength(Spec s) {
        return Math.hypot(s.to().x - s.from().x, s.to().z - s.from().z);
    }

    /**
     * How far the wave's front (its foot on the ground) has come from {@code from}, in blocks along the path: at constant
     * speed, from 0 at the start to the path's end after {@code ticks}, then it stays there while the wave breaks. A line
     * zone over the same path with the same life fills in step with it.
     */
    public static double waveFront(Spec s, double t) {
        return waveLength(s) * clamp(t / s.ticks(), 0, 1);
    }

    /** The front's point on the path ({@link #waveFront}), its height going linearly from {@code from} to {@code to}. */
    public static Vec3 waveFrontPoint(Spec s, double t) {
        return s.from().lerp(s.to(), clamp(t / s.ticks(), 0, 1));
    }

    /**
     * The band the front sweeps: {@code depth} blocks behind and ahead of the front, as wide as the wave. A hit front
     * checks {@code band.contains(pos)} (and {@link #covers} for a wave with gaps).
     */
    public static Telegraph waveBand(Spec s, double t, double depth) {
        Vec3 p = waveFrontPoint(s, t), d = flatDir(s);
        return Telegraph.line(p.subtract(d.scale(depth)), p.add(d.scale(depth)), s.width());
    }

    /**
     * 0 while the wave travels, rising to 1 over the {@link #WAVE_BREAK} ticks after it arrived (the wave as a whole: its
     * crest breaks a few ticks earlier where the break starts and later where it ends, {@link #waveColumn}).
     */
    public static double waveBreak(Spec s, double t) {
        return clamp((t - s.ticks()) / WAVE_BREAK, 0, 1);
    }

    /** The crest's height now: it rises over its first ticks, stands while it travels and falls as it breaks. */
    public static double waveHeight(Spec s, double t) {
        return s.height() * smooth(0, waveRiseTicks(s), t) * (1 - smooth(0.15, 0.95, waveBreak(s, t)));
    }

    /** How far the crest has curled over (0 to 1): it steepens and curls on its way, fully at its end. */
    public static double waveCurl(Spec s, double t) {
        return smooth(0.1, 0.9, t / s.ticks());
    }

    /** Whether the lane at {@code across} (0 the left edge, 1 the right, seen along the wave's travel) has water. */
    public static boolean covers(Spec s, double across) {
        return filled(s, laneOf(across));
    }

    /**
     * Visual only: how far a water wave's swell has built up (0 to 1, times its height): it grows over the first half of
     * its travel, low and broad at first, under {@link #waveHeight}, its envelope. Lava rises as waveHeight does.
     */
    public static double waveSwell(Spec s, double t) {
        return s.material() == Fx2.Material.LAVA ? 1 : smooth(0, Math.max(waveRiseTicks(s), 0.55 * s.ticks()), Math.max(0, t));
    }

    private static double waveRiseTicks(Spec s) {
        return clamp(s.ticks() * 0.3, 2, 10);
    }

    /** Ticks between the first and the last part of the crest breaking (the break peels along it). */
    static double wavePeel(Spec s) {
        return s.material() == Fx2.Material.LAVA ? clamp(0.2 * s.ticks(), 1, 5) : clamp(0.32 * s.ticks(), 1.5, WAVE_PEEL);
    }

    /** Where along the crest (0 left .. 1 right) the break starts: at one end or near the middle, from the seed. */
    public static double wavePeelOrigin(Spec s) {
        double h = hash(s.seed(), 31, 7);
        return h < 0.3 ? 0.1 : h < 0.6 ? 0.9 : 0.35 + 0.3 * hash(s.seed(), 31, 8);
    }

    /**
     * The tick the part of the crest at {@code u} starts to break: around the end of the travel, earliest at the peel's
     * origin ({@link #WAVE_PEEL}). Water's lip lands a fifth of its break later ({@link #wavePlungeTick}).
     */
    public static double waveBreakStart(Spec s, double u) {
        return s.ticks() - waveLead(s, u);
    }

    /** The tick water's lip lands at u, a fifth into its column's break (where its spray and white water start). */
    public static double wavePlungeTick(Spec s, double u) {
        return waveBreakStart(s, u) + 0.22 * waveColumnBreak(s);
    }

    /** How many ticks the column at u runs ahead of the wave as a whole (negative: behind). */
    private static double waveLead(Spec s, double u) {
        double p = wavePeel(s);
        if (s.material() == Fx2.Material.LAVA) { // lava has no peel: its lobes just come on unevenly
            return p * 0.5 * noise((2 * u - 1) * s.width() * 0.18, 3.3, 0.5, s.seed());
        }
        double o = wavePeelOrigin(s), dn = Math.abs(u - o) / Math.max(o, 1 - o);
        return p * (0.35 - dn);
    }

    /** A column's break lasts this long (the wave's break less its peel's lag). */
    private static double waveColumnBreak(Spec s) {
        return WAVE_BREAK - (s.material() == Fx2.Material.LAVA ? 0.5 : 0.65) * wavePeel(s);
    }

    /** {@link #waveColumn} slots: coverage (0 at the ends and in gaps), crest height, keyframe phase, break (0 to 1). */
    public static final int COL_K = 0, COL_H = 1, COL_PHASE = 2, COL_BREAK = 3, COL = 4;

    /**
     * The wave's cross-section at u now (for the white water and spray drawn on top): its coverage, its crest's height in
     * blocks, its phase (water: 0 swell, 1 steep, 2 curled, 3 plunging, 4 white water, 5 drained; lava: 0 swell, 1
     * bulging, 2 slumping, 3 spread) and how far it has broken (0 to 1).
     */
    public static void waveColumn(Spec s, double t, double u, double[] out) {
        Column c = column(s, Math.max(0, t), u);
        out[COL_K] = c.k;
        out[COL_H] = c.hu;
        out[COL_PHASE] = c.phi;
        out[COL_BREAK] = c.b;
    }

    /**
     * The cross-section keyframes, (s, y) pairs in crest heights: s forward from the foot, y up. 16 points in a chain: the
     * body from its back foot (0) up the gentle back slope over the crest to the lip's tip (8), then the face from under
     * the tip down to the front foot (15, always (0, 0): the hit front). Between keyframes the points move linearly.
     */
    private static final double[][] WATER_KEYS = {
            // 0 swell: gentle back, steeper concave front
            {-2.9, 0, -2.35, 0.07, -1.9, 0.28, -1.5, 0.58, -1.18, 0.83, -0.9, 0.97, -0.66, 1, -0.47, 0.93, -0.34, 0.8,
                    -0.28, 0.68, -0.24, 0.53, -0.2, 0.38, -0.15, 0.24, -0.1, 0.12, -0.05, 0.04, 0, 0},
            // 1 steep: the upper face stands up, the crest leans out
            {-2.7, 0, -2.15, 0.07, -1.7, 0.28, -1.3, 0.58, -0.98, 0.84, -0.7, 0.98, -0.44, 1.03, -0.2, 0.99, -0.06, 0.86,
                    -0.12, 0.74, -0.2, 0.6, -0.25, 0.45, -0.24, 0.3, -0.17, 0.15, -0.08, 0.05, 0, 0},
            // 2 curled: the lip thrown forward and down, a barrel under it
            {-2.5, 0, -1.95, 0.07, -1.5, 0.28, -1.1, 0.58, -0.76, 0.85, -0.44, 1, -0.1, 1.04, 0.22, 0.93, 0.4, 0.47,
                    0.32, 0.75, 0.08, 0.88, -0.17, 0.81, -0.32, 0.57, -0.29, 0.31, -0.16, 0.11, 0, 0},
            // 3 plunge: the lip lands ahead, the tube collapses
            {-2.4, 0, -1.9, 0.06, -1.45, 0.25, -1.05, 0.5, -0.7, 0.7, -0.36, 0.8, 0, 0.78, 0.34, 0.58, 0.58, 0.04,
                    0.5, 0.26, 0.32, 0.47, 0.06, 0.54, -0.14, 0.46, -0.2, 0.28, -0.13, 0.1, 0, 0},
            // 4 white water: a low churning mound rolling on
            {-2.2, 0, -1.75, 0.05, -1.3, 0.16, -0.9, 0.28, -0.5, 0.38, -0.1, 0.43, 0.28, 0.41, 0.58, 0.28, 0.8, 0.03,
                    0.68, 0.14, 0.54, 0.26, 0.36, 0.33, 0.18, 0.3, 0.05, 0.2, 0, 0.09, 0, 0},
            // 5 drained: a thin film
            {-2, 0, -1.6, 0.02, -1.2, 0.04, -0.8, 0.05, -0.4, 0.06, 0, 0.06, 0.35, 0.05, 0.65, 0.03, 0.9, 0,
                    0.8, 0.01, 0.66, 0.02, 0.52, 0.02, 0.38, 0.02, 0.24, 0.01, 0.1, 0.005, 0, 0},
    };
    /** Water: how thick it is at each point (0 a thin lip light shines through, 1 the dark body). */
    private static final double[][] WATER_THICK = {
            {0, 0.35, 0.6, 0.8, 0.9, 0.9, 0.85, 0.78, 0.7, 0.72, 0.76, 0.8, 0.85, 0.85, 0.75, 0.5},
            {0, 0.35, 0.6, 0.8, 0.9, 0.88, 0.75, 0.55, 0.35, 0.45, 0.6, 0.75, 0.85, 0.85, 0.75, 0.5},
            {0, 0.35, 0.6, 0.8, 0.88, 0.8, 0.55, 0.22, 0, 0.08, 0.2, 0.42, 0.68, 0.78, 0.7, 0.5},
            {0, 0.3, 0.55, 0.7, 0.75, 0.7, 0.55, 0.3, 0.1, 0.2, 0.35, 0.5, 0.6, 0.7, 0.65, 0.45},
            {0, 0.35, 0.55, 0.65, 0.7, 0.7, 0.65, 0.55, 0.35, 0.4, 0.5, 0.55, 0.5, 0.45, 0.35, 0.25},
            {0, 0.1, 0.15, 0.2, 0.2, 0.2, 0.15, 0.1, 0, 0, 0, 0, 0, 0, 0, 0},
    };
    /** Water: how much foam each point carries (the crest line, the lip, white water). */
    private static final double[][] WATER_FOAM = {
            {0, 0, 0, 0, 0, 0.08, 0.15, 0.08, 0.04, 0.03, 0.03, 0.03, 0.03, 0.05, 0.1, 0.2},
            {0, 0, 0, 0, 0.02, 0.04, 0.06, 0.06, 0.3, 0.15, 0.08, 0.06, 0.06, 0.06, 0.08, 0.25},
            {0, 0, 0, 0.02, 0.03, 0.06, 0.12, 0.08, 0.75, 0.3, 0.1, 0.06, 0.08, 0.1, 0.14, 0.3},
            {0, 0, 0.05, 0.12, 0.25, 0.5, 0.8, 0.95, 1, 0.95, 0.9, 0.85, 0.8, 0.7, 0.6, 0.6},
            {0.05, 0.12, 0.25, 0.4, 0.6, 0.8, 0.95, 1, 1, 0.95, 0.9, 0.9, 0.85, 0.8, 0.7, 0.5},
            {0.15, 0.25, 0.32, 0.38, 0.42, 0.46, 0.46, 0.4, 0.25, 0.25, 0.25, 0.25, 0.25, 0.25, 0.25, 0.25},
    };
    /** Lava: 0 swell, 1 a heavy bulging nose (the front overhangs its foot), 2 slumping, 3 spread out. */
    private static final double[][] LAVA_KEYS = {
            {-2.2, 0, -1.8, 0.1, -1.4, 0.35, -1.05, 0.62, -0.75, 0.84, -0.5, 0.96, -0.28, 1, -0.08, 0.96, 0.05, 0.84,
                    0.1, 0.7, 0.12, 0.56, 0.11, 0.42, 0.08, 0.28, 0.05, 0.16, 0.02, 0.06, 0, 0},
            {-2.3, 0, -1.85, 0.1, -1.45, 0.33, -1.1, 0.6, -0.78, 0.82, -0.48, 0.95, -0.2, 1, 0.05, 0.95, 0.22, 0.8,
                    0.3, 0.64, 0.33, 0.48, 0.3, 0.32, 0.22, 0.18, 0.13, 0.08, 0.05, 0.02, 0, 0},
            {-2.2, 0, -1.75, 0.07, -1.3, 0.22, -0.9, 0.38, -0.5, 0.5, -0.1, 0.55, 0.25, 0.5, 0.5, 0.38, 0.65, 0.24,
                    0.7, 0.14, 0.66, 0.08, 0.55, 0.04, 0.4, 0.02, 0.25, 0.01, 0.1, 0.004, 0, 0},
            {-2.1, 0, -1.6, 0.03, -1.15, 0.06, -0.7, 0.08, -0.3, 0.09, 0.1, 0.09, 0.45, 0.08, 0.72, 0.06, 0.9, 0.03,
                    0.86, 0.02, 0.75, 0.015, 0.6, 0.01, 0.45, 0.008, 0.3, 0.005, 0.15, 0.002, 0, 0},
    };
    /** Lava: how hot each point shows (1 the molten core breaking through at the nose, 0 cooled): crust where it is low. */
    private static final double[][] LAVA_HEAT = {
            {0.3, 0.25, 0.2, 0.2, 0.2, 0.22, 0.28, 0.36, 0.45, 0.55, 0.78, 0.85, 0.78, 0.68, 0.55, 0.45},
            {0.3, 0.2, 0.15, 0.15, 0.15, 0.18, 0.26, 0.4, 0.55, 0.68, 0.92, 1, 0.9, 0.75, 0.55, 0.45},
            {0.2, 0.15, 0.12, 0.12, 0.12, 0.15, 0.25, 0.45, 0.65, 0.7, 0.65, 0.6, 0.55, 0.5, 0.45, 0.4},
            {0.1, 0.08, 0.06, 0.06, 0.06, 0.06, 0.08, 0.12, 0.2, 0.2, 0.18, 0.16, 0.14, 0.12, 0.1, 0.08},
    };
    /** How far each face point of a lava nose bulges with its lobe (the foot stays). */
    private static final double[] LAVA_LOBE = {0, 0, 0, 0, 0, 0, 0.2, 0.5, 0.8, 1, 1, 0.9, 0.7, 0.45, 0.2, 0};
    private static final int CHAIN = 16, TIP = 8, FOOT = 15;

    /** One column of a wave (its height, phase and cross-section at u), kept while the painter walks down it. */
    private static final class Column {
        Spec spec;
        double t = Double.NaN, u = Double.NaN, k, hu, hs, phi, b, fade, across, tipS, tipY;
        final double[] p = new double[CHAIN * 2], thick = new double[CHAIN], foam = new double[CHAIN];
    }

    private static final ThreadLocal<Column> COLUMN = ThreadLocal.withInitial(Column::new);

    private static Column column(Spec s, double tt, double u) {
        Column c = COLUMN.get();
        if (c.spec == s && c.t == tt && c.u == u) return c;
        c.spec = s;
        c.t = tt;
        c.u = u;
        boolean lava = s.material() == Fx2.Material.LAVA;
        double w = s.width(), T = s.ticks();
        long seed = s.seed();
        double across = (2 * u - 1) * w;
        c.across = across;
        double k = coverage(s, u, 2 * w, WAVE_TAPER, 5);
        c.k = k;
        // the crest's height varies along it: water in peaks over broader saddles, lava in heavy lumps
        double var;
        if (lava) {
            var = 0.2 * noise(across * 0.2, tt * 0.008, 0.5, seed) + 0.12 * noise(across * 0.6, tt * 0.012, 1.5, seed);
        } else {
            double q = 0.5 + 0.5 * noise(across * 0.21, tt * 0.012, 0.5, seed);
            double peak = 1 - smooth(0, Math.min(0.3, 3.5 / Math.max(1, w)), Math.abs(u - wavePeelOrigin(s)));
            var = -0.17 + 0.28 * q * q + 0.11 * peak + 0.04 * noise(across * 0.5, tt * 0.02, 1.5, seed);
        }
        // water's swell builds over the first half of its travel, low and broad at first (drawn only: waveHeight is its
        // envelope)
        double full = s.height() * smooth(0, waveRiseTicks(s), tt) * (1 + var);
        double crest = full * waveSwell(s, tt);
        double hu = crest * Math.pow(k, lava ? 0.55 : 1.8);
        // toward its ends the wave gets lower but hardly shorter: a dying shoulder, not a shrinking cap (and its
        // texture keeps its size there)
        double hs = full * (lava ? 0.6 + 0.4 * k : 0.5 + 0.5 * k);
        c.hu = hu;
        c.hs = hs;
        // the column's own clock: the break peels along the crest
        double tau = tt + waveLead(s, u);
        double shoulder = 0.4 + 0.6 * smooth(0.1, 0.75, k); // the tapering ends curl less
        double b = clamp((tau - T) / waveColumnBreak(s), 0, 1);
        double[][] keys, ink, foam;
        double phi;
        if (lava) {
            phi = smooth(0.2 * T, 0.9 * T, tau) * shoulder;
            if (b > 0) phi += (1 + 2 * smooth(0, 1, b) - phi) * smooth(0, 0.3, b);
            keys = LAVA_KEYS;
            ink = LAVA_HEAT;
            foam = null;
        } else {
            phi = 2 * smooth(0.35 * T, 0.95 * T, tau) * shoulder;
            if (b > 0) {
                double brk = b < 0.18 ? 2 + b / 0.18 : b < 0.45 ? 3 + (b - 0.18) / 0.27 : b < 0.75 ? 4 + (b - 0.45) / 0.3 : 5;
                phi += (brk - phi) * smooth(0, 0.3, b);
            }
            keys = WATER_KEYS;
            ink = WATER_THICK;
            foam = WATER_FOAM;
        }
        c.phi = phi;
        c.b = b;
        c.fade = Math.pow(k, 0.6) * (1 - 0.35 * smooth(0.75, 1.0, b)) * smooth(0, 2, tt)
                * (1 - smooth(T + WAVE_BREAK - 7, T + WAVE_BREAK, tt));
        int i0 = (int) Math.min(keys.length - 2, Math.max(0, Math.floor(phi)));
        double f = clamp(phi - i0, 0, 1);
        double[] ka = keys[i0], kb = keys[i0 + 1];
        // a tall wave's back slope is a little shorter, so it does not reach far behind its front
        double bk = hs > 1e-6 ? Math.min(1, (1.7 * hs + 3) / (2.6 * hs)) : 1;
        double lobe = lava ? 0.24 * noise(across * 0.25, tt * 0.012, 7.5, seed) : 0;
        for (int i = 0; i < CHAIN; i++) {
            double sk = ka[2 * i] + (kb[2 * i] - ka[2 * i]) * f, yk = ka[2 * i + 1] + (kb[2 * i + 1] - ka[2 * i + 1]) * f;
            if (i < 5) sk *= bk + (1 - bk) * i / 5.0;
            if (lava) sk += lobe * LAVA_LOBE[i];
            c.p[2 * i] = sk * hs;
            c.p[2 * i + 1] = yk * hu;
            c.thick[i] = ink[i0][i] + (ink[i0 + 1][i] - ink[i0][i]) * f;
            c.foam[i] = foam == null ? 0 : foam[i0][i] + (foam[i0 + 1][i] - foam[i0][i]) * f;
        }
        c.tipS = c.p[2 * TIP];
        c.tipY = c.p[2 * TIP + 1];
        return c;
    }

    /**
     * A point of the column's cross-section chain at parameter x (0 the back foot .. 8 the lip's tip .. 15 the front
     * foot): Catmull-Rom through the chain points, written as s, y, thickness, foam into o.
     */
    private static void chain(Column c, double x, double[] o) {
        int i = (int) Math.min(CHAIN - 2, Math.max(0, Math.floor(x)));
        double f = x - i;
        double[] p = c.p;
        for (int a = 0; a < 2; a++) {
            double p1 = p[2 * i + a], p2 = p[2 * i + 2 + a];
            double p0 = i == 0 ? 2 * p1 - p2 : p[2 * i - 2 + a];
            double p3 = i + 2 >= CHAIN ? 2 * p2 - p1 : p[2 * i + 4 + a];
            o[a] = 0.5 * (2 * p1 + (p2 - p0) * f + (2 * p0 - 5 * p1 + 4 * p2 - p3) * f * f + (3 * p1 - p0 - 3 * p2 + p3) * f * f * f);
        }
        o[2] = c.thick[i] + (c.thick[i + 1] - c.thick[i]) * f;
        // the foam gathers in lines at the crest (6) and the lip's tip (8): sharp toward them, clear between
        double ff = i == 5 || i == 7 ? f * f * f : i == 6 || i == 8 ? 1 - (1 - f) * (1 - f) * (1 - f) : f;
        o[3] = c.foam[i] + (c.foam[i + 1] - c.foam[i]) * ff;
    }

    private static final ThreadLocal<double[]> CHAIN_OUT = ThreadLocal.withInitial(() -> new double[4]);

    private static void wave(Spec s, int part, double t, double u, double v, double[] out) {
        double w = s.width(), full = s.height(), len = waveLength(s);
        Vec3 from = s.from();
        double dx = (s.to().x - from.x) / len, dz = (s.to().z - from.z) / len;
        double rx = -dz, rz = dx; // to the right of the travel
        double tt = Math.max(0, t);
        double frac = clamp(tt / s.ticks(), 0, 1);
        double front = len * frac;
        double baseY = from.y + (s.to().y - from.y) * frac;
        boolean lava = s.material() == Fx2.Material.LAVA;
        long seed = s.seed();
        Column c = column(s, tt, u);
        double across = c.across, hu = c.hu, fade = c.fade, b = c.b;
        double sl, yl, body, band, deep, crust = 0;
        if (part == WAVE_FOAM) { // foam on the ground: a line at the foot, the white water's wash ahead, patches behind
            double back = -0.6 * full - 0.4;
            double ahead = 0.3 * full + Math.min(1.3 * full * smooth(0, 0.6, b), 4.5);
            sl = back + (ahead - back) * v;
            yl = 0.04 + 0.015 * (1 + noise(across * 0.7, sl * 0.7, tt * 0.05, seed + 7));
            double patch = clamp(0.25 + 0.95 * noise(across * 0.33, sl * 0.4 - tt * 0.03, 9.5, seed + 3), 0, 1);
            double line = (1 - smooth(0.2, 0.9, Math.abs(sl - 0.25))) * (0.12 + 0.25 * smooth(0.5, 2, c.phi)) * smooth(0, 3, tt);
            double wash = smooth(0, 0.15, b) * (1 - 0.5 * smooth(0.7, 1, b)) * (1 - smooth(s.ticks() + WAVE_BREAK - 7,
                    s.ticks() + WAVE_BREAK, tt));
            body = 0;
            band = lava ? 0 : clamp(Math.max(line * (1 - b), wash * patch), 0, 1) * c.k * smooth(0, 0.2, v) * (1 - smooth(0.75, 1, v));
            deep = 0;
        } else {
            // rows closer together toward the lip's tip, where the profile turns fastest (both parts end there)
            double toward = 1 - Math.pow(1 - clamp(v, 0, 1), 1.35);
            double x = part == WAVE_BODY ? TIP * toward : FOOT - (FOOT - TIP) * toward;
            double[] o = CHAIN_OUT.get();
            chain(c, x, o);
            sl = o[0];
            yl = o[1];
            double ink = o[2], fw = o[3];
            if (hu > 1e-6) { // ripples, more the higher up (the foot stays exact); by position, so the thin lip stays whole
                double hf = clamp(yl / hu, 0, 1.2);
                if (lava) { // heavy, slow bulges: a gloopy surface
                    double amp = 0.11 * hu * hf, tr = tt * 0.02;
                    yl += amp * noise(across * 0.38, sl * 0.3 + 1.7, yl * 0.3 + tr, seed);
                    sl += amp * 1.3 * noise(across * 0.34 + 11, sl * 0.28 - 2.3, yl * 0.28 - tr, seed);
                } else {
                    double churn = smooth(2.5, 3.1, c.phi) * (1 - smooth(4.2, 5, c.phi)) * smooth(3, 6, x);
                    double amp = (0.05 + 0.15 * churn) * hu * hf, tr = tt * (0.09 + 0.14 * churn);
                    yl += amp * noise(across * (0.55 + 0.5 * churn), sl * 0.4 + 1.7, yl * 0.4 + tr, seed);
                    sl += amp * 0.9 * noise(across * 0.5 + 11, sl * 0.35 - 2.3, yl * 0.35 - tr, seed);
                }
            }
            body = fade * (part == WAVE_BODY ? smooth(0, 0.6, x) : 1);
            if (lava) {
                // a closed crust on the cooler back; toward the hot nose it tears apart, the molten core shining between
                // the plates, brightest at the front; it cools over again as the wave slumps (unevenly: slow patches)
                double cool = clamp(1.12 - ink + 0.35 * smooth(0, 0.8, b), 0, 1);
                crust = clamp(cool + 0.24 * noise(across * 0.3, x * 0.45 - tt * 0.01, 13.5, seed), 0, 1);
                band = clamp((ink - 0.55) * 2.2, 0, 1) * fade;
                deep = 0.6;
            } else {
                double phi = c.phi;
                double patch = clamp(0.4 + 0.8 * noise(across * 0.6, x * 0.8 - tt * 0.05, 9.5, seed), 0, 1);
                // streaks along the flow: white water down the face, foam drawn over the crest and round the lip
                double streaky = part == WAVE_FACE ? 0.55 : smooth(5, 7.5, x) * 0.6;
                if (streaky > 0) {
                    double streak = clamp(0.1 + 1.15 * noise(across * 1.3, x * 0.24 - tt * 0.11, 4.5, seed), 0, 1);
                    patch += (streak - patch) * streaky;
                }
                // white water: broken up into patches of dense foam with darker water between them, churning on
                double ww = smooth(2.5, 3.3, phi);
                if (ww > 0) {
                    double n = noise(across * 0.42, x * 0.55 - tt * 0.1, 21.5, seed)
                            + 0.55 * noise(across * 1.15, x * 1.3 - tt * 0.17, 23.5, seed);
                    patch += (smooth(-0.1, 0.5, n) - patch) * ww;
                }
                double f = 0.25 + 0.95 * patch;
                band = clamp(fw * (f + (1.1 - f) * fw * fw), 0, 1);
                band *= 1 - 0.8 * ww * (1 - patch);
                if (part == WAVE_FACE) {
                    // foam streaks running down the steep face from under the lip, fading toward the trough
                    double on = smooth(1.05, 1.8, phi) * (1 - smooth(2.9, 3.6, phi));
                    if (on > 0) {
                        double n = noise(across * 1.7, x * 0.13 - tt * 0.08, 6.5, seed);
                        double line = smooth(0.7, 0.94, 1 - Math.abs(n));
                        double under = 1 - smooth(TIP + 0.8, FOOT - 0.3, x);
                        band = Math.max(band, line * on * (0.3 + 0.55 * under));
                    }
                    // under the lip: the sky does not reach the face the lip hangs over
                    out[SHADE] = smooth(0, 1, (c.tipS - sl) / (0.45 * c.hs + 0.05)) * smooth(0.9, 1.9, phi)
                            * (1 - smooth(2.9, 3.6, phi)) * smooth(0.04, 0.3, yl / Math.max(hu, 1e-6));
                }
                band = clamp(band, 0, 1) * fade;
                body *= 1 - 0.45 * ww * (1 - patch);
                deep = ink;
            }
        }
        double along = front + sl;
        out[X] = from.x + dx * along + rx * across;
        out[Y] = baseY + yl;
        out[Z] = from.z + dz * along + rz * across;
        out[BODY] = body;
        out[BAND] = band;
        out[DEEP] = deep;
        out[CRUST] = crust;
    }

    // ================================================================== wall

    /** An ice wall's sheet is a low slab this share of its height: its crystals (client side) stand above it. */
    public static final double ICE_SLAB = 0.5;

    /** The wall's height now: it rises over its first ticks, stands, and falls back over its last. */
    public static double wallHeight(Spec s, double t) {
        double rise = clamp(s.ticks() * 0.2, 2, 8), fall = clamp(s.ticks() * 0.25, 3, 10);
        return s.height() * smooth(0, rise, t) * (1 - smooth(s.ticks() - fall, s.ticks(), t));
    }

    private static void wall(Spec s, double t, double u, double v, double[] out) {
        Vec3 from = s.from(), to = s.to();
        double hx = to.x - from.x, hz = to.z - from.z, lh = Math.hypot(hx, hz);
        double nx = -hz / lh, nz = hx / lh;
        double fall = clamp(s.ticks() * 0.25, 3, 10);
        long seed = s.seed();
        double k = coverage(s, u, lh, 0.22, 2.5);
        boolean ice = s.material() == Fx2.Material.ICE;
        // ice stands still: its ends break off steeply, its face is creased into flat facets (drawn only; its crystals
        // stand above it, client side)
        double hu = wallHeight(s, t) * Math.pow(k, ice ? 0.25 : 0.5) * (1 + 0.1 * noise(u * lh * 0.3, ice ? 0.5 : t * 0.05, 1.5, seed))
                * (ice ? ICE_SLAB * (1 + 0.28 * (1 - 2 * Math.abs(noise(u * lh * 0.9, 0.5, 2.5, seed)))) : 1); // a broken top edge
        double bulge = (0.15 + 0.5 * s.width()) * smooth(0, 0.25, v) * (ice
                ? 1 - 2 * Math.abs(noise(u * lh * 0.55, v * hu * 0.45, 4.5, seed))
                : noise(u * lh * 0.35, v * hu * 0.35 - t * 0.3, 4.5, seed));
        out[X] = from.x + hx * u + nx * bulge;
        out[Y] = from.y + (to.y - from.y) * u + v * hu;
        out[Z] = from.z + hz * u + nz * bulge;
        double body = Math.pow(k, 0.5) * smooth(0, 2, t) * (1 - smooth(s.ticks() - fall * 0.5, s.ticks(), t));
        out[BODY] = body;
        out[BAND] = ice // a frosted foot where it meets the ground, rime along its top
                ? clamp(0.55 * smooth(0.82, 1, v) + 0.95 * (1 - smooth(0.1, 0.5, v)), 0, 1) * body
                        * clamp(0.65 + 0.6 * noise(u * lh * 0.6, v * 3, 8.5, seed), 0, 1)
                : clamp(smooth(0.8, 1, v) + 0.8 * (1 - smooth(0, 0.12, v)), 0, 1) * body
                        * clamp(0.6 + 0.6 * noise(u * lh * 0.4, v * 2 - t * 0.1, 8.5, seed), 0, 1);
        out[DEEP] = 0.75 * (1 - smooth(0.7, 1, v));
        out[CRUST] = s.material() == Fx2.Material.LAVA
                ? smooth(-0.1, 0.3, noise(u * lh * 0.3, v * hu * 0.3 + t * 0.02, 13.5, seed)) * (1 - smooth(0.75, 1, v)) : 0;
    }

    // ================================================================== funnel

    private static double funnelGrow(Spec s) {
        return clamp(s.ticks() * 0.2, 3, 12);
    }

    /** How far the funnel has opened (0 to 1): it widens over its first ticks and closes over its last. */
    public static double funnelScale(Spec s, double t) {
        double g = funnelGrow(s);
        return smooth(0, g, t) * (1 - smooth(s.ticks() - g, s.ticks(), t));
    }

    /** The funnel's radius at height {@code v} (0 bottom, 1 top) now, without its wobble. */
    public static double funnelRadius(Spec s, double t, double v) {
        return (s.inner() + (s.width() - s.inner()) * Math.pow(clamp(v, 0, 1), 1.6)) * funnelScale(s, t);
    }

    /** How far the funnel has turned (radians; clockwise seen from above is positive): faster the narrower it is. */
    public static double funnelSpin(Spec s, double t) {
        double rate = clamp(1.5 / Math.max(s.width(), 0.5), 0.05, 0.35);
        return (s.has(Fx2.COUNTER_CLOCKWISE) ? -rate : rate) * t;
    }

    private static void funnel(Spec s, double t, double u, double v, double[] out) {
        Vec3 from = s.from();
        double ax = s.to().x - from.x, ay = s.to().y - from.y, az = s.to().z - from.z;
        double[] e = frame(ax, ay, az);
        long seed = s.seed();
        double a = 2 * Math.PI * u + FUNNEL_TWIST * v, spin = funnelSpin(s, t);
        double rise = smooth(0, funnelGrow(s) * 0.7, t);
        double wob = 1 + 0.07 * noise(Math.cos(a - spin) * 1.6, Math.sin(a - spin) * 1.6, v * 2.2 - t * 0.04, seed);
        double r = funnelRadius(s, t, v) * wob;
        double sway = 0.12 * s.width() * v;
        double s1 = sway * noise(t * 0.04, 1.3, 0.7, seed), s2 = sway * noise(t * 0.04, 7.1, 3.3, seed);
        double c1 = Math.cos(a) * r + s1, c2 = Math.sin(a) * r + s2, h = v * rise;
        out[X] = from.x + ax * h + e[0] * c1 + e[3] * c2;
        out[Y] = from.y + ay * h + e[1] * c1 + e[4] * c2;
        out[Z] = from.z + az * h + e[2] * c1 + e[5] * c2;
        double body = smooth(0, 3, t) * (1 - smooth(s.ticks() - 3, s.ticks(), t));
        out[BODY] = body;
        // a broken rim, and streaks spiralling up with the spin (it reads as turning water, not a glass cone)
        double broken = clamp(0.55 + 0.6 * noise(Math.cos(a - spin) * 2, Math.sin(a - spin) * 2, 5.5, seed), 0, 1);
        double streaks = smooth(0.5, 0.92, 0.5 + 0.5 * Math.cos(5 * (a - spin * 1.3) + v * 3))
                * clamp(0.35 + 0.9 * noise(Math.cos(a) * 2.5, Math.sin(a) * 2.5, v * 3 - t * 0.12, seed + 5), 0, 1);
        out[BAND] = clamp(smooth(0.85, 1, v) * broken + 0.85 * streaks * (0.35 + 0.65 * v), 0, 1) * body;
        out[DEEP] = 0.15 + 0.7 * (1 - v);
        out[CRUST] = s.material() == Fx2.Material.LAVA
                ? smooth(-0.1, 0.35, noise(Math.cos(a - spin) * 1.4, Math.sin(a - spin) * 1.4, v * 2 - t * 0.02, seed + 13)) : 0;
    }

    /** A whirlpool's spout height (its axis length; 0 below half a block: no spout). */
    static double vortexSpout(Spec s) {
        double h = s.from().distanceTo(s.to());
        return h < 0.5 ? 0 : h;
    }

    /** How high the whirlpool's outer water stands above its eye (its bowl's depth). */
    public static double vortexRim(Spec s) {
        return clamp(0.13 * s.width() + 0.15, 0.25, 1.8);
    }

    /** Where (share of its radius) a whirlpool's raised lip runs round it. */
    static final double VORTEX_LIP = 0.8;

    /**
     * A whirlpool's bowl rows: v (0 the eye, 1 the edge) to its share of the radius, closer together toward the eye, where
     * it is steep, and over its lip.
     */
    static double vortexX(double v) {
        double x = Math.pow(clamp(v, 0, 1), 1.35);
        return x - 0.035 * Math.sin(2 * Math.PI * (x - VORTEX_LIP)) * smooth(0.45, 0.65, x) * (1 - smooth(0.95, 1, x));
    }

    /** How many foam arms a whirlpool has (3 or 4, from its seed). */
    public static int vortexArms(Spec s) {
        return 3 + (int) (hash(s.seed(), 41, 0) * 2);
    }

    /**
     * A whirlpool ({@link Fx2#VORTEX}): a wide, shallow bowl on the ground whose water slopes down, ever steeper, into a
     * dark eye (a free vortex), its outer edge tapering into the ground, with 3 or 4 spiral foam arms turning on it; part 1
     * is the spout, a narrow twisting column rising out of the eye. The radius is the top radius, {@code inner} the eye.
     */
    private static void vortex(Spec s, int part, double t, double u, double v, double[] out) {
        Vec3 c = s.from();
        double scale = funnelScale(s, t), spin = funnelSpin(s, t);
        double rad = s.width() * scale, eye = Math.max(0.15, s.inner()) * scale;
        long seed = s.seed();
        double show = smooth(0, 3, t) * (1 - smooth(s.ticks() - 3, s.ticks(), t));
        boolean lava = s.material() == Fx2.Material.LAVA;
        if (part == 0) {
            double x = vortexX(v); // rows closer together toward the eye, where it is steep, and over the rim
            double r = rad * x;
            double a = 2 * Math.PI * u + VORTEX_TWIST * (1 - v);
            double rim = vortexRim(s) * scale, e = eye / Math.max(rad, 1e-6);
            // the bowl: steep into the eye (a free vortex), straighter further out, so its far side faces a player
            double y = r <= eye ? 0 : rim * (0.6 * (1 - Math.pow(eye / r, 1.1)) + 0.4 * clamp((x - e) / (VORTEX_LIP - e), 0, 1));
            // a raised lip of churning water round it, falling steeply outside into the ground
            y += 0.16 * rim * Math.exp(-sq((x - VORTEX_LIP) / 0.07));
            y *= 1 - smooth(VORTEX_LIP + 0.03, 1, x);
            double ca = Math.cos(a - spin), sa = Math.sin(a - spin);
            y += 0.07 * rim * noise(ca * 2.2 * x, sa * 2.2 * x, t * 0.05, seed) * smooth(0.15, 0.5, x) * (1 - smooth(0.85, 1, x));
            y += 0.06 * rim * noise(ca * 6, sa * 6, t * 0.12, seed + 5) * Math.exp(-sq((x - VORTEX_LIP) / 0.09)); // churn
            out[X] = c.x + Math.cos(a) * r;
            out[Y] = c.y + 0.04 + Math.max(0, y);
            out[Z] = c.z + Math.sin(a) * r;
            double body = show * (1 - smooth(0.9, 1, x));
            out[BODY] = body;
            // many thin foam streaks spiralling in (they turn faster than the water's texture): the main arms and finer
            // ones between them, broken up; a foam lip along the rim, churn on its outer slope, a ring of churn at the eye
            int arms = vortexArms(s);
            double sw = a - spin * 1.5;
            double broken = clamp(0.55 + 0.6 * noise(x * 4 - t * 0.06, ca * 1.6, sa * 1.6, seed + 3), 0, 1);
            double main = smooth(0.86, 0.99, 0.5 + 0.5 * Math.cos(arms * sw + 2.2 * x));
            double fine = smooth(0.88, 0.99, 0.5 + 0.5 * Math.cos((3 * arms + 2) * sw + 4.5 * x
                    + 1.6 * noise(x * 3, ca * 1.2, sa * 1.2, seed + 4)));
            double window = smooth(e * 1.2, e * 1.2 + 0.12, x) * (1 - smooth(VORTEX_LIP - 0.08, VORTEX_LIP - 0.02, x));
            double lip = Math.exp(-sq((x - VORTEX_LIP) / 0.065)) * clamp(1 + 0.5 * noise(ca * 3.5, sa * 3.5, t * 0.08, seed + 7), 0, 1);
            double slope = smooth(VORTEX_LIP + 0.02, VORTEX_LIP + 0.06, x) * (1 - smooth(0.93, 1, x))
                    * clamp(0.1 + 0.6 * noise(ca * 4 + x * 2, sa * 4, t * 0.1, seed + 8), 0, 1);
            double churn = smooth(e * 0.9, e * 1.2, x) * (1 - smooth(e * 1.25, e * 1.6, x)) * (0.5 + 0.5 * broken);
            out[BAND] = clamp((0.9 * main + 0.6 * fine) * broken * window + lip + 0.7 * slope + churn, 0, 1) * body;
            out[DEEP] = clamp(0.5 + 0.5 * (1 - smooth(e, e + 0.45, x)), 0, 1);
            out[SHADE] = 0.92 * (1 - smooth(e, VORTEX_LIP - 0.1, x)) * (1 - smooth(e, e + 0.5, x) * 0.45); // its throat
            out[CRUST] = lava ? smooth(-0.1, 0.3, noise(ca * 2 * x, sa * 2 * x, 13.5 + t * 0.01, seed)) * smooth(e, e + 0.3, x) : 0;
        } else {
            double grow = funnelGrow(s);
            double h = vortexSpout(s) * smooth(grow * 0.3, grow * 1.1, t) * (1 - smooth(s.ticks() - grow, s.ticks() - 2, t));
            double a = 2 * Math.PI * u + 3.2 * v;
            double sway = 0.08 * s.width() * v * v;
            double s1 = sway * noise(t * 0.05, 2.1, 0.7, seed + 9), s2 = sway * noise(t * 0.05, 8.3, 3.3, seed + 9);
            double rs = eye * (0.48 - 0.26 * v) * (1 + 0.22 * noise(Math.cos(a - spin * 2) * 1.5, Math.sin(a - spin * 2) * 1.5,
                    v * 3 - t * 0.2, seed + 11));
            out[X] = c.x + Math.cos(a) * rs + s1;
            out[Y] = c.y + 0.04 + v * h;
            out[Z] = c.z + Math.sin(a) * rs + s2;
            double body = show * 0.5 * smooth(0, 0.06, v) * (1 - smooth(0.3, 1, v)) * (h > 0.05 ? 1 : 0);
            out[BODY] = body;
            out[BAND] = smooth(0.45, 0.9, 0.5 + 0.5 * Math.cos(2 * (a - spin * 3) + v * 6)) * (0.4 + 0.6 * smooth(0.5, 0.9, v)) * body;
            out[DEEP] = 0.3;
            out[CRUST] = 0;
        }
    }

    // ================================================================== tube

    private static double tubeExtend(Spec s) {
        return clamp(s.ticks() * 0.25, 2, 8);
    }

    /** How far the jet's head has come along its path (0 to 1): at constant speed over its first ticks. */
    public static double tubeHead(Spec s, double t) {
        return clamp(t / tubeExtend(s), 0, 1);
    }

    /** How far the jet's tail has followed (0 until its last ticks, then up to 1 at its end). */
    public static double tubeTail(Spec s, double t) {
        double e = tubeExtend(s);
        return clamp((t - (s.ticks() - e)) / e, 0, 1);
    }

    /** The point {@code f} (0 to 1) of the way along the jet's path: a straight line lifted by its arc. */
    public static Vec3 tubePoint(Spec s, double f) {
        return s.from().lerp(s.to(), f).add(0, 4 * s.height() * f * (1 - f), 0);
    }

    /** The jet's radius {@code f} of the way along, without its wobble and its rounded ends. */
    public static double tubeRadius(Spec s, double f) {
        double end = s.inner() > 0 ? s.inner() : s.width();
        return s.width() + (end - s.width()) * clamp(f, 0, 1);
    }

    private static void tube(Spec s, double t, double u, double v, double[] out) {
        double head = tubeHead(s, t), tail = tubeTail(s, t);
        double f = tail + (head - tail) * v;
        Vec3 c = tubePoint(s, f);
        double tx = s.to().x - s.from().x, ty = s.to().y - s.from().y + 4 * s.height() * (1 - 2 * f), tz = s.to().z - s.from().z;
        double[] e = frame(tx, ty, tz);
        double len = Math.max(1e-3, s.from().distanceTo(s.to()));
        double rad = tubeRadius(s, f);
        double cap = Math.min(rad * 1.2, (head - tail) * len * 0.5);
        double capK = cap > 1e-6 ? Math.sqrt(clamp((head - f) * len / cap, 0, 1)) : 0;
        if (tail > 0 && cap > 1e-6) capK *= Math.sqrt(clamp((f - tail) * len / cap, 0, 1));
        double a = 2 * Math.PI * u;
        double r = rad * capK * (1 + 0.12 * noise(f * len * 0.5 - t * 0.4, Math.cos(a) * 1.3, Math.sin(a) * 1.3, s.seed()));
        double c1 = Math.cos(a) * r, c2 = Math.sin(a) * r;
        out[X] = c.x + e[0] * c1 + e[3] * c2;
        out[Y] = c.y + e[1] * c1 + e[4] * c2;
        out[Z] = c.z + e[2] * c1 + e[5] * c2;
        double body = smooth(0, 1.5, t) * (head - tail > 1e-4 ? 1 : 0);
        out[BODY] = body;
        out[BAND] = smooth(head - Math.min(1, 1.2 / len), head, f) * body;
        out[DEEP] = 0.6;
        out[CRUST] = s.material() == Fx2.Material.LAVA
                ? 0.8 * smooth(0, 0.4, noise(f * len * 0.5 - t * 0.15, Math.cos(a) * 1.2, Math.sin(a) * 1.2, s.seed() + 13)) : 0;
    }

    // ================================================================== pool

    private static double poolGrow(Spec s, double t) {
        double x = clamp(t / clamp(s.ticks() * 0.3, 3, 20), 0, 1);
        return 1 - (1 - x) * (1 - x);
    }

    private static double poolEnd(Spec s, double t) {
        return 1 - smooth(s.ticks() - clamp(s.ticks() * 0.25, 3, 20), s.ticks(), t);
    }

    /** The pool's radius now: it spreads (fast, then slowing) and shrinks to a third over its last ticks. */
    public static double poolRadius(Spec s, double t) {
        return s.width() * poolGrow(s, t) * (0.35 + 0.65 * poolEnd(s, t));
    }

    /** A ring pool's inner radius now (0 for a plain pool): it spreads with the outer edge. */
    public static double poolInner(Spec s, double t) {
        return Math.min(s.inner() * poolGrow(s, t) * (0.35 + 0.65 * poolEnd(s, t)), poolRadius(s, t) * 0.98);
    }

    private static void pool(Spec s, double t, double u, double v, double[] out) {
        double big = s.width();
        double r = poolRadius(s, t), ri = s.inner() > 0 ? poolInner(s, t) : 0;
        double x = (2 * u - 1) * big, z = (2 * v - 1) * big, d = Math.hypot(x, z);
        double end = poolEnd(s, t), grow = poolGrow(s, t);
        double soft = Math.max(0.05, Math.min(0.8, 0.3 * r));
        // the edge is drawn by opacity alone (the grid stays square): no squeezed cells along the rim
        double edge = 1 - smooth(r - soft, r, d);
        double hole = ri > 0 ? smooth(ri, ri + soft, d) : 1;
        double show = smooth(0, 2, t) * Math.pow(end, 0.7);
        long seed = s.seed();
        double ripple, band, crust = 0;
        if (s.material() == Fx2.Material.LAVA) {
            // heavy, slow swells instead of rings; molten and bright in the middle, crust drifting on it torn apart,
            // closing toward the cooled margin
            double wx = s.from().x + x - poolDriftX(s) * t, wz = s.from().z + z - poolDriftZ(s) * t;
            ripple = 0.5 + 0.5 * noise(wx * 0.35, wz * 0.35, t * 0.02, seed + 21);
            double isl = noise(wx * 0.3, wz * 0.3, 0.5, seed + 17) + 0.45 * noise(wx * 0.75, wz * 0.75, 2.5, seed + 19);
            double margin = smooth(0.25 * r, 0.9 * r, d);
            double islands = 0.45 * smooth(0.02, 0.2, isl + 0.6 * margin); // torn crust drifting on the molten middle
            crust = clamp(Math.max(1.15 * margin - 0.12 + 0.2 * isl, islands), 0, 1)
                    * (0.35 + 0.65 * smooth(0, clamp(s.ticks() * 0.25, 4, 30), t));
            band = (1 - crust) * 0.3 * edge * hole * show;
        } else {
            ripple = 0.5 + 0.5 * Math.sin(d * 2.4 - t * 0.5 + 2 * noise(x * 0.3, z * 0.3, t * 0.03, seed));
            band = smooth(r - 1.1, r - 0.3, d) * (1 - smooth(r - 0.3, r, d)) * hole * show
                    * clamp(0.55 + 0.6 * noise(x * 0.6, z * 0.6, t * 0.04 + 3.5, seed), 0, 1);
        }
        out[X] = s.from().x + x;
        out[Y] = s.from().y + 0.05 + s.height() * grow * end * ripple * edge;
        out[Z] = s.from().z + z;
        out[BODY] = edge * hole * show;
        out[BAND] = band;
        out[DEEP] = r > 1e-6 ? clamp(0.3 + 0.55 * (1 - d / r), 0, 1) : 0;
        out[CRUST] = crust;
    }

    /** Which way and how fast a lava pool's crust drifts (blocks per tick along x and z), from its seed. */
    public static double poolDriftX(Spec s) {
        return Math.cos(2 * Math.PI * hash(s.seed(), 51, 0)) * 0.018;
    }

    public static double poolDriftZ(Spec s) {
        return Math.sin(2 * Math.PI * hash(s.seed(), 51, 0)) * 0.018;
    }

    // ================================================================== dome

    /** The dome's size now (share of its radii): grows with an overshoot, holds, swells a little as it pops. */
    public static double domeScale(Spec s, double t) {
        double x = clamp(t / clamp(s.ticks() * 0.15, 3, 8), 0, 1);
        double grow = (1 - Math.pow(1 - x, 3)) * (1 + 0.08 * Math.sin(x * Math.PI));
        return grow * (1 + 0.12 * domePop(s, t));
    }

    /** How far the dome has popped (0 to 1) over its last ticks; it is gone at 1. */
    public static double domePop(Spec s, double t) {
        return smooth(s.ticks() - clamp(s.ticks() * 0.12, 2, 6), s.ticks(), t);
    }

    private static void dome(Spec s, double t, double u, double v, double[] out) {
        boolean sphere = s.has(Fx2.SPHERE);
        double a = 2 * Math.PI * u, phi = sphere ? (v - 0.5) * Math.PI : v * Math.PI / 2;
        boolean ice = s.material() == Fx2.Material.ICE; // ice: a crystal shell, irregular facets that stand still
        double scale = domeScale(s, t) * (1 + (ice ? 0.1 : 0.045) * noise(Math.cos(a) * (ice ? 2.3 : 1.5), Math.sin(a) * (ice ? 2.3 : 1.5),
                phi * (ice ? 2.3 : 1.5) + (ice ? 0.5 : t * 0.06), s.seed()));
        double cy = s.from().y + (sphere ? s.height() : 0);
        out[X] = s.from().x + s.width() * Math.cos(phi) * Math.cos(a) * scale;
        out[Y] = cy + s.height() * Math.sin(phi) * scale;
        out[Z] = s.from().z + s.width() * Math.cos(phi) * Math.sin(a) * scale;
        double body = smooth(0, 2, t) * (1 - domePop(s, t));
        out[BODY] = body;
        out[BAND] = sphere ? 0 : (1 - smooth(0, 0.12, v)) * body;
        out[DEEP] = 0.35;
        out[CRUST] = s.material() == Fx2.Material.LAVA
                ? smooth(-0.1, 0.3, noise(Math.cos(a) * 1.5, Math.sin(a) * 1.5, phi * 1.5 + t * 0.01, s.seed() + 13)) : 0;
    }

    // ================================================================== bolt and arc

    /** How many side branches a bolt has (2 to 4, from its seed); arcs have none. */
    public static int boltBranches(Spec s) {
        return s.kind() == Kind.BOLT ? 2 + (int) (hash(s.seed(), 1001, 0) * 3) : 0;
    }

    /** How often a bolt flashes in its life (1 to 3, from its seed, at most one per 2 ticks). */
    private static int boltFlashes(Spec s) {
        return Math.max(1, Math.min(1 + (int) (hash(s.seed(), 2002, 0) * 3), s.ticks() / 2));
    }

    /**
     * Which stroke shows now: a bolt counts its flashes (its main channel stays, its branches change), an arc re-forms
     * every 2 ticks.
     */
    public static int boltStrike(Spec s, double t) {
        if (s.kind() == Kind.ARC) return (int) Math.floor(Math.max(0, t) / 2);
        int n = boltFlashes(s), k = 0;
        for (int i = 1; i < n; i++) if (t >= flashAt(s, i, n)) k = i;
        return k;
    }

    private static double flashAt(Spec s, int i, int n) {
        return i * s.ticks() / (n + 0.6);
    }

    /**
     * How bright it is now (0 to 1): each flash jumps up, holds for a tick and decays; the last fades out by the end of
     * its life.
     */
    public static double boltBrightness(Spec s, double t) {
        if (t < 0 || t >= s.ticks()) return 0;
        if (s.kind() == Kind.ARC) {
            return (0.75 + 0.25 * hash(s.seed(), boltStrike(s, t), 3)) * smooth(0, 1, t) * (1 - smooth(s.ticks() - 2, s.ticks(), t));
        }
        int n = boltFlashes(s);
        double best = 0;
        for (int i = 0; i < n; i++) {
            double at = flashAt(s, i, n);
            if (t >= at) best = Math.max(best, Math.exp(-Math.max(0, t - at - 1) * 1.1));
        }
        return best * (1 - smooth(s.ticks() * 0.55, s.ticks(), t));
    }

    /**
     * The lightning's polylines for one stroke: the main channel first ({@code 2^depth} segments from {@code from} to
     * {@code to}), then its side branches (bolts only, at most {@code maxBranches}), each as x, y, z triples. Seeded
     * midpoint displacement: the same spec, stroke and depth give the same lines on every client, and a lower depth gives
     * every other point of a higher one (the silhouette is the same at every quality). A bolt's main channel is the same
     * in every stroke; an arc's changes with it.
     */
    public static float[][] bolt(Spec s, int strike, int depth, int maxBranches) {
        int d = Math.max(1, Math.min(8, depth));
        boolean arc = s.kind() == Kind.ARC;
        long mainSeed = arc ? mix(s.seed(), strike, 77) : s.seed();
        Vec3 from = s.from(), to = s.to();
        float[] main = displace(from, to, d, arc ? ARC_ROUGH : BOLT_ROUGH, mainSeed);
        int n = arc ? 0 : Math.min(boltBranches(s), Math.max(0, maxBranches));
        float[][] lines = new float[1 + n][];
        lines[0] = main;
        if (n == 0) return lines;
        double len = from.distanceTo(to);
        Vec3 dir = to.subtract(from).normalize();
        double[] e = frame(dir.x, dir.y, dir.z);
        int segments = 1 << d;
        for (int j = 0; j < n; j++) {
            long bs = mix(s.seed(), strike, 100 + j);
            int idx = (int) Math.round((2 + Math.floor(hash(bs, 1, 0) * 5)) / 8.0 * segments);
            Vec3 start = new Vec3(main[idx * 3], main[idx * 3 + 1], main[idx * 3 + 2]);
            double ang = 2 * Math.PI * hash(bs, 2, 0);
            double qx = e[0] * Math.cos(ang) + e[3] * Math.sin(ang), qy = e[1] * Math.cos(ang) + e[4] * Math.sin(ang),
                    qz = e[2] * Math.cos(ang) + e[5] * Math.sin(ang);
            Vec3 bd = new Vec3(dir.x * 0.65 + qx * 0.75, dir.y * 0.65 + qy * 0.75, dir.z * 0.65 + qz * 0.75).normalize();
            double blen = (0.22 + (BRANCH_MAX - 0.22) * hash(bs, 3, 0)) * len;
            lines[1 + j] = displace(start, start.add(bd.scale(blen)), Math.max(1, d - 1), BRANCH_ROUGH, bs);
        }
        return lines;
    }

    /**
     * {@code 2^depth} segments from a to b, each level's midpoints pushed sideways (across the line a-b) by at most
     * {@code rough} times half that level's nominal segment length: the whole line strays at most {@code rough} times
     * its length from a-b. Each offset hashes (seed, level, index), so a level's points never depend on the depth.
     */
    private static float[] displace(Vec3 a, Vec3 b, int depth, double rough, long seed) {
        int n = 1 << depth;
        double[] px = new double[n + 1], py = new double[n + 1], pz = new double[n + 1];
        px[0] = a.x;
        py[0] = a.y;
        pz[0] = a.z;
        px[n] = b.x;
        py[n] = b.y;
        pz[n] = b.z;
        double len = a.distanceTo(b);
        double[] e = frame(b.x - a.x, b.y - a.y, b.z - a.z);
        for (int level = 1; level <= depth; level++) {
            int step = n >> (level - 1), half = step >> 1;
            double amp = rough * (len / (1 << (level - 1))) * 0.5;
            for (int i = 0, k = 0; i < n; i += step, k++) {
                int m = i + half;
                double ang = 2 * Math.PI * hash(seed, level, k * 2L);
                double mag = amp * hash(seed, level, k * 2L + 1);
                double c = Math.cos(ang) * mag, sn = Math.sin(ang) * mag;
                px[m] = (px[i] + px[i + step]) * 0.5 + e[0] * c + e[3] * sn;
                py[m] = (py[i] + py[i + step]) * 0.5 + e[1] * c + e[4] * sn;
                pz[m] = (pz[i] + pz[i + step]) * 0.5 + e[2] * c + e[5] * sn;
            }
        }
        float[] out = new float[(n + 1) * 3];
        for (int i = 0; i <= n; i++) {
            out[i * 3] = (float) px[i];
            out[i * 3 + 1] = (float) py[i];
            out[i * 3 + 2] = (float) pz[i];
        }
        return out;
    }

    // ================================================================== bounds

    /** The box the effect never leaves over its whole life (with its noise and wobble), for culling and checks. */
    public static AABB bounds(Spec s) {
        Vec3 from = s.from(), to = s.to();
        double w = s.width(), h = s.height();
        switch (s.kind()) {
            case WAVE -> {
                double len = waveLength(s);
                double dx = (to.x - from.x) / len, dz = (to.z - from.z) / len, rx = -dz, rz = dx;
                // the crest up to 1.27 times its height (its variation along it), the back foot 2.9 of those behind,
                // the white water and a lava nose 1.1 ahead, the foam's wash ahead of that; ripples; spray above
                double back = -(3.8 * h + 0.5), ahead = len + 1.6 * h + Math.min(1.3 * h, 4.5) + 1;
                double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
                for (double sl : new double[]{back, ahead}) {
                    for (double a : new double[]{-w, w}) {
                        double x = from.x + dx * sl + rx * a, z = from.z + dz * sl + rz * a;
                        minX = Math.min(minX, x);
                        maxX = Math.max(maxX, x);
                        minZ = Math.min(minZ, z);
                        maxZ = Math.max(maxZ, z);
                    }
                }
                return new AABB(minX - 0.01, Math.min(from.y, to.y) - 0.01, minZ - 0.01,
                        maxX + 0.01, Math.max(from.y, to.y) + 1.5 * h + 1, maxZ + 0.01);
            }
            case WALL -> {
                boolean ice = s.material() == Fx2.Material.ICE; // its crystals lean out and stand above it
                double side = 0.15 + 0.5 * w + 0.01 + (ice ? 0.65 * h : 0);
                return new AABB(Math.min(from.x, to.x) - side, Math.min(from.y, to.y) - 0.1, Math.min(from.z, to.z) - side,
                        Math.max(from.x, to.x) + side, Math.max(from.y, to.y) + (ice ? 1.45 : 1.1) * h + 0.01, Math.max(from.z, to.z) + side);
            }
            case FUNNEL -> { // wobble, sway; an ice funnel's crystals round its rim
                double ice = s.material() == Fx2.Material.ICE ? 0.4 * w : 0;
                return new AABB(from, to).inflate(Math.max(w, s.inner()) * 1.07 + 0.17 * w + 0.01 + ice);
            }
            case TUBE -> {
                double r = Math.max(w, s.inner()) * (s.material() == Fx2.Material.ICE ? 3.2 : 1.12) + 0.01;
                return new AABB(from, to).expandTowards(0, Math.max(0, h), 0).inflate(r);
            }
            case POOL -> { // an ice pool grows crystals
                double up = s.material() == Fx2.Material.ICE ? 1.8 : 0;
                return new AABB(from.x - w, from.y - 0.01, from.z - w, from.x + w, from.y + 0.06 + h + up, from.z + w);
            }
            case DOME -> {
                double r = (s.material() == Fx2.Material.ICE ? 1.85 : 1.25) * w + 0.01, cy = from.y + (s.has(Fx2.SPHERE) ? h : 0);
                double down = s.has(Fx2.SPHERE) ? 1.25 * h + 0.01 : 0.01;
                double up = s.material() == Fx2.Material.ICE ? 0.6 * w : 0;
                return new AABB(from.x - r, cy - down, from.z - r, from.x + r, cy + 1.25 * h + 0.01 + up, from.z + r);
            }
            default -> { // bolt, arc
                double len = from.distanceTo(to);
                double spread = s.kind() == Kind.BOLT ? (BOLT_ROUGH + BRANCH_MAX * (1 + BRANCH_ROUGH)) * len : ARC_ROUGH * len;
                return new AABB(from, to).inflate(spread + w + 0.01);
            }
        }
    }

    // ================================================================== helpers

    /** 0 below e0, 1 above e1, smooth between (e1 below e0 turns it round). */
    public static double smooth(double e0, double e1, double x) {
        if (e1 == e0) return x < e0 ? 0 : 1;
        double t = clamp((x - e0) / (e1 - e0), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double sq(double x) {
        return x * x;
    }

    public static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    private static Vec3 flatDir(Spec s) {
        double len = waveLength(s);
        return new Vec3((s.to().x - s.from().x) / len, 0, (s.to().z - s.from().z) / len);
    }

    private static int laneOf(double across) {
        return (int) Math.min(Fx2.LANES - 1, Math.max(0, Math.floor(across * Fx2.LANES)));
    }

    private static boolean filled(Spec s, int lane) {
        return (s.mask() >>> lane & 1) != 0;
    }

    /**
     * How much stands at {@code across} (0 to 1 along {@code extent} blocks): it tapers to 0 at both ends and into
     * every gap of the spec's lane mask; each end over {@code share} of the extent, at most {@code most} blocks.
     */
    static double coverage(Spec s, double across, double extent, double share, double most) {
        double taper = Math.min(most, extent * share);
        double k = smooth(0, taper, Math.min(across, 1 - across) * extent);
        if (s.mask() == Fx2.NO_GAPS || k <= 0) return Math.max(0, k);
        double pos = clamp(across, 0, 1) * Fx2.LANES;
        int lane = laneOf(across);
        if (!filled(s, lane)) return 0;
        double laneLen = extent / Fx2.LANES, soft = Math.min(0.6, Math.max(laneLen, 0.05) * 2);
        double best = Double.MAX_VALUE;
        for (int d = 1; d < Fx2.LANES && (d - 1) * laneLen <= soft; d++) {
            if (lane - d >= 0 && !filled(s, lane - d)) best = Math.min(best, (pos - lane + d - 1) * laneLen);
            if (lane + d < Fx2.LANES && !filled(s, lane + d)) best = Math.min(best, (lane + 1 - pos + d - 1) * laneLen);
        }
        return best < Double.MAX_VALUE ? k * smooth(0, soft, best) : k;
    }

    /** Two unit vectors at right angles to (x, y, z) and to each other: {e1x, e1y, e1z, e2x, e2y, e2z}. */
    static double[] frame(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        if (l < 1e-9) return new double[]{1, 0, 0, 0, 0, 1};
        x /= l;
        y /= l;
        z /= l;
        // e1: +x made square to the axis (+z when the axis is nearly along x); for an upright axis e1 = +x, e2 = +z.
        double rx = 1, ry = 0, rz = 0;
        if (Math.abs(x) > 0.9) {
            rx = 0;
            rz = 1;
        }
        double dot = rx * x + ry * y + rz * z;
        double e1x = rx - dot * x, e1y = ry - dot * y, e1z = rz - dot * z;
        double l1 = Math.sqrt(e1x * e1x + e1y * e1y + e1z * e1z);
        e1x /= l1;
        e1y /= l1;
        e1z /= l1;
        double e2x = e1y * z - e1z * y, e2y = e1z * x - e1x * z, e2z = e1x * y - e1y * x; // e1 x axis
        return new double[]{e1x, e1y, e1z, e2x, e2y, e2z};
    }

    /** Smooth value noise in [-1, 1], the same on every machine for the same arguments. */
    public static double noise(double x, double y, double z, long seed) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), z0 = (int) Math.floor(z);
        double fx = x - x0, fy = y - y0, fz = z - z0;
        double wx = fx * fx * (3 - 2 * fx), wy = fy * fy * (3 - 2 * fy), wz = fz * fz * (3 - 2 * fz);
        double c00 = lerp(wx, lattice(x0, y0, z0, seed), lattice(x0 + 1, y0, z0, seed));
        double c10 = lerp(wx, lattice(x0, y0 + 1, z0, seed), lattice(x0 + 1, y0 + 1, z0, seed));
        double c01 = lerp(wx, lattice(x0, y0, z0 + 1, seed), lattice(x0 + 1, y0, z0 + 1, seed));
        double c11 = lerp(wx, lattice(x0, y0 + 1, z0 + 1, seed), lattice(x0 + 1, y0 + 1, z0 + 1, seed));
        return lerp(wz, lerp(wy, c00, c10), lerp(wy, c01, c11));
    }

    /** A number in [0, 1) from three keys, the same on every machine. */
    public static double hash(long seed, long a, long b) {
        return (mix(seed, a, b) >>> 11) * 0x1.0p-53;
    }

    private static double lerp(double t, double a, double b) {
        return a + (b - a) * t;
    }

    private static double lattice(int x, int y, int z, long seed) {
        long h = mix64(seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL) ^ (z * 0x165667B19E3779F9L));
        return (h >>> 11) * 0x1.0p-52 - 1;
    }

    private static long mix(long seed, long a, long b) {
        return mix64(mix64(seed ^ (a * 0x9E3779B97F4A7C15L)) ^ (b * 0xC2B2AE3D27D4EB4FL));
    }

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
