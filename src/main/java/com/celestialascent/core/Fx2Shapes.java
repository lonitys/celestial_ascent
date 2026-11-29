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

    /** Ticks a wave takes after its travel to break into foam and drain. */
    public static final int WAVE_BREAK = 14;
    /** The wave's parts: body (back, crest, lip), face (the front under the lip), foam (on the ground at its foot). */
    public static final int WAVE_BODY = 0, WAVE_FACE = 1, WAVE_FOAM = 2;
    /**
     * Slots of {@link #surface}'s output: position, the body's opacity (0 to 1), the band's (foam or glow) opacity, and
     * how deep the material is there (0 a thin edge or film, 1 its thick body: darker and more opaque).
     */
    public static final int X = 0, Y = 1, Z = 2, BODY = 3, BAND = 4, DEEP = 5, OUT = 6;
    /** How far a funnel's surface turns from its bottom to its top (radians): its streaks spiral. */
    static final double FUNNEL_TWIST = 1.6;
    /** Bolt and arc roughness: how far (share of the length) the channel may stray sideways. */
    static final double BOLT_ROUGH = 0.32, ARC_ROUGH = 0.22, BRANCH_ROUGH = 0.35, BRANCH_MAX = 0.42;

    /** Ticks from the start until the effect is gone. */
    public static int life(Spec s) {
        return s.kind() == Kind.WAVE ? s.ticks() + WAVE_BREAK : s.ticks();
    }

    /** How many sheets make up the effect (0 for bolts and arcs). */
    public static int parts(Spec s) {
        return s.kind() == Kind.WAVE ? 3 : s.kind().isSheet() ? 1 : 0;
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
     *   <li>funnel, tube, dome: u around; v up the funnel, along the tube (tail to head), up the dome;</li>
     *   <li>pool: u and v across a square around its centre (points outside the pool lie on its edge).</li>
     * </ul>
     */
    public static void surface(Spec s, int part, double t, double u, double v, double[] out) {
        switch (s.kind()) {
            case WAVE -> wave(s, part, t, u, v, out);
            case WALL -> wall(s, t, u, v, out);
            case FUNNEL -> funnel(s, t, u, v, out);
            case TUBE -> tube(s, t, u, v, out);
            case POOL -> pool(s, t, u, v, out);
            case DOME -> dome(s, t, u, v, out);
            default -> {
                out[X] = s.from().x;
                out[Y] = s.from().y;
                out[Z] = s.from().z;
                out[BODY] = out[BAND] = out[DEEP] = 0;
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

    /** 0 while the wave travels, rising to 1 over the {@link #WAVE_BREAK} ticks after it arrived. */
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

    private static double waveRiseTicks(Spec s) {
        return clamp(s.ticks() * 0.3, 2, 10);
    }

    /** How far the breaking wave slides on past its last front. */
    private static double waveSurge(Spec s, double t) {
        return 0.3 * s.height() * smooth(0, 1, waveBreak(s, t));
    }

    /** One column of a wave (its height, curl and coverage at u), kept while the painter walks down it. */
    private static final class Column {
        Spec spec;
        double t = Double.NaN, u = Double.NaN, k, hu, cu;
    }

    private static final ThreadLocal<Column> COLUMN = ThreadLocal.withInitial(Column::new);

    private static void wave(Spec s, int part, double t, double u, double v, double[] out) {
        double w = s.width(), full = s.height(), len = waveLength(s);
        Vec3 from = s.from();
        double dx = (s.to().x - from.x) / len, dz = (s.to().z - from.z) / len;
        double rx = -dz, rz = dx; // to the right of the travel
        double tt = Math.max(0, t);
        double frac = clamp(tt / s.ticks(), 0, 1);
        double b = waveBreak(s, tt);
        double front = len * frac + waveSurge(s, tt);
        double baseY = from.y + (s.to().y - from.y) * frac;
        double across = (2 * u - 1) * w;
        long seed = s.seed();
        Column col = COLUMN.get();
        if (col.spec != s || col.t != tt || col.u != u) {
            col.spec = s;
            col.t = tt;
            col.u = u;
            col.k = coverage(s, u, 2 * w);
            double peaks = 0.2 * noise(across * 0.15, tt * 0.03, 0.5, seed) + 0.08 * noise(across * 0.45, tt * 0.05, 1.5, seed);
            col.hu = waveHeight(s, tt) * Math.pow(col.k, 0.6) * (1 + peaks);
            col.cu = clamp(waveCurl(s, tt) * (0.8 + 0.25 * noise(across * 0.17 + 31.7, tt * 0.03, 2.5, seed)), 0, 1);
        }
        double k = col.k, hu = col.hu, cu = col.cu;
        // The profile in the plane of travel: sl along it from the front (the foot), yl up from the ground.
        double top = -hu * (0.6 - 0.45 * cu);                    // the crest moves forward as it curls
        double rho = hu * (0.18 + 0.16 * cu);                     // the lip's radius
        double theta = 0.3 + 2.2 * cu + 1.2 * smooth(0, 0.6, b);  // how far round the lip goes (it plunges as it breaks)
        double fade = Math.sqrt(k) * (1 - smooth(0.6, 1.0, b)) * smooth(0, 2, tt);
        double sl, yl, body, band, deep;
        switch (part) {
            case WAVE_BODY -> {
                double back = 1.1 * hu + 1.6 * k;
                if (v <= 0.55) {
                    double x = v / 0.55;
                    sl = -back + (top + back) * x;
                    yl = hu * x * x * (3 - 2 * x);
                } else {
                    double th = (v - 0.55) / 0.45 * theta;
                    sl = top + rho * (Math.sin(th) + 0.25 * th);
                    yl = hu - rho + rho * Math.cos(th);
                }
                // a white line along the crest and the lip's tip, whitecaps coming and going along it; breaking, the
                // whole crest turns to white water
                double patch = clamp(0.6 + 0.6 * noise(across * 0.35, v * 1.5 - tt * 0.05, 9.5, seed), 0, 1);
                double crest = Math.max(1 - Math.abs(v - 0.57) / 0.07, 0) * (0.45 + 0.55 * cu) + smooth(0.86, 1, v) * cu;
                band = clamp(crest * patch + smooth(0, 0.4, b) * smooth(0.2, 0.45, v) * (0.5 + 0.5 * patch), 0, 1) * fade;
                body = fade * smooth(0, 0.12, v);
                deep = smooth(0, 0.3, v) * (1 - 0.85 * smooth(0.35, 0.95, hu > 1e-6 ? yl / hu : 0));
            }
            case WAVE_FACE -> {
                double thJ = 0.5 * theta;
                double sJ = top + rho * (Math.sin(thJ) + 0.25 * thJ), yJ = hu - rho + rho * Math.cos(thJ);
                double m = 2 * (1 - v) * v;
                sl = m * 0.7 * sJ + v * v * sJ;
                yl = m * 0.2 * yJ + v * v * yJ;
                // white water runs down from under the lip in streaks
                double streak = clamp(0.45 + 0.8 * noise(across * 1.3, v * 0.7 - tt * 0.12, 4.5, seed), 0, 1);
                band = clamp(smooth(0.72, 1, v) * (0.1 + 0.5 * cu) * streak + smooth(0, 0.4, b) * v, 0, 1) * fade;
                body = fade;
                deep = 1 - 0.8 * v;
            }
            default -> { // foam on the ground: a whitewater line at the foot, spreading ahead as it breaks
                double back = -0.4 * full;
                double ahead = 0.25 * full + Math.min(1.4 * full * smooth(0, 0.8, b), 4);
                sl = back + (ahead - back) * v;
                yl = 0.04 + 0.015 * (1 + noise(across * 0.7, sl * 0.7, tt * 0.05, seed + 7));
                double patch = clamp(0.6 + 0.6 * noise(across * 0.35, v * 1.5 - tt * 0.05, 9.5, seed), 0, 1);
                double travel = (0.1 + 0.3 * cu) * smooth(0, 3, tt);
                double breaking = smooth(0, 0.2, b) * (1 - smooth(0.6, 1, b));
                double foam = b > 0 ? Math.max(travel * (1 - b), breaking) : travel;
                body = 0;
                band = foam * k * patch * smooth(0, 0.25, v) * (1 - smooth(0.75, 1, v));
                deep = 0;
            }
        }
        if (part != WAVE_FOAM && hu > 1e-6) { // ripples on the surface, more the higher up (the foot stays exact)
            double hf = yl / hu;
            yl += 0.06 * hu * hf * noise(across * 0.6, v * 3 + tt * 0.08, part * 7.3, seed);
            sl += 0.05 * hu * hf * noise(across * 0.5 + 11, v * 2.5 - tt * 0.06, part * 3.1 + 5, seed);
        }
        double along = front + sl;
        out[X] = from.x + dx * along + rx * across;
        out[Y] = baseY + yl;
        out[Z] = from.z + dz * along + rz * across;
        out[BODY] = body;
        out[BAND] = band;
        out[DEEP] = deep;
    }

    // ================================================================== wall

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
        double k = coverage(s, u, lh);
        double hu = wallHeight(s, t) * Math.pow(k, 0.5) * (1 + 0.1 * noise(u * lh * 0.3, t * 0.05, 1.5, seed));
        double bulge = (0.15 + 0.5 * s.width()) * noise(u * lh * 0.35, v * hu * 0.35 - t * 0.3, 4.5, seed) * smooth(0, 0.25, v);
        out[X] = from.x + hx * u + nx * bulge;
        out[Y] = from.y + (to.y - from.y) * u + v * hu;
        out[Z] = from.z + hz * u + nz * bulge;
        double body = Math.pow(k, 0.5) * smooth(0, 2, t) * (1 - smooth(s.ticks() - fall * 0.5, s.ticks(), t));
        out[BODY] = body;
        out[BAND] = clamp(smooth(0.8, 1, v) + 0.8 * (1 - smooth(0, 0.12, v)), 0, 1) * body
                * clamp(0.6 + 0.6 * noise(u * lh * 0.4, v * 2 - t * 0.1, 8.5, seed), 0, 1);
        out[DEEP] = 0.75 * (1 - smooth(0.7, 1, v));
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
        out[BAND] = smooth(0.85, 1, v) * body
                * clamp(0.55 + 0.6 * noise(Math.cos(a - spin) * 2, Math.sin(a - spin) * 2, 5.5, seed), 0, 1);
        out[DEEP] = 0.15 + 0.7 * (1 - v);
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
        double ripple = 0.5 + 0.5 * Math.sin(d * 2.4 - t * 0.5 + 2 * noise(x * 0.3, z * 0.3, t * 0.03, s.seed()));
        out[X] = s.from().x + x;
        out[Y] = s.from().y + 0.05 + s.height() * grow * end * ripple * edge;
        out[Z] = s.from().z + z;
        out[BODY] = edge * hole * show;
        out[BAND] = smooth(r - 1.1, r - 0.3, d) * (1 - smooth(r - 0.3, r, d)) * hole * show
                * clamp(0.55 + 0.6 * noise(x * 0.6, z * 0.6, t * 0.04 + 3.5, s.seed()), 0, 1);
        out[DEEP] = r > 1e-6 ? clamp(0.3 + 0.55 * (1 - d / r), 0, 1) : 0;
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
        double scale = domeScale(s, t) * (1 + 0.045 * noise(Math.cos(a) * 1.5, Math.sin(a) * 1.5, phi * 1.5 + t * 0.06, s.seed()));
        double cy = s.from().y + (sphere ? s.height() : 0);
        out[X] = s.from().x + s.width() * Math.cos(phi) * Math.cos(a) * scale;
        out[Y] = cy + s.height() * Math.sin(phi) * scale;
        out[Z] = s.from().z + s.width() * Math.cos(phi) * Math.sin(a) * scale;
        double body = smooth(0, 2, t) * (1 - domePop(s, t));
        out[BODY] = body;
        out[BAND] = sphere ? 0 : (1 - smooth(0, 0.12, v)) * body;
        out[DEEP] = 0.35;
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
                double back = -(1.48 * h + 1.61), ahead = len + 0.8 * h + Math.min(1.4 * h, 4) + 0.01;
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
                        maxX + 0.01, Math.max(from.y, to.y) + 1.36 * h + 0.08, maxZ + 0.01);
            }
            case WALL -> {
                double side = 0.15 + 0.5 * w + 0.01;
                return new AABB(Math.min(from.x, to.x) - side, Math.min(from.y, to.y) - 0.01, Math.min(from.z, to.z) - side,
                        Math.max(from.x, to.x) + side, Math.max(from.y, to.y) + 1.1 * h + 0.01, Math.max(from.z, to.z) + side);
            }
            case FUNNEL -> {
                return new AABB(from, to).inflate(Math.max(w, s.inner()) * 1.07 + 0.17 * w + 0.01); // wobble, sway
            }
            case TUBE -> {
                double r = Math.max(w, s.inner()) * 1.12 + 0.01;
                return new AABB(from, to).expandTowards(0, Math.max(0, h), 0).inflate(r);
            }
            case POOL -> {
                return new AABB(from.x - w, from.y - 0.01, from.z - w, from.x + w, from.y + 0.06 + h, from.z + w);
            }
            case DOME -> {
                double r = 1.25 * w + 0.01, cy = from.y + (s.has(Fx2.SPHERE) ? h : 0);
                double down = s.has(Fx2.SPHERE) ? 1.25 * h + 0.01 : 0.01;
                return new AABB(from.x - r, cy - down, from.z - r, from.x + r, cy + 1.25 * h + 0.01, from.z + r);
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
     * every gap of the spec's lane mask.
     */
    static double coverage(Spec s, double across, double extent) {
        double taper = Math.min(2.5, extent * 0.22);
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
