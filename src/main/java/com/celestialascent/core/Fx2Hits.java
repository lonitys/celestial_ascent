package com.celestialascent.core;

import com.celestialascent.boss.Telegraph;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * The hit side of Fx 2.0: every function a boss's hit logic may read about an effect (where a wave's front is, how high
 * a wall stands, how far a jet's head has come, how wide a pool or funnel is, when a bolt strikes), with every timing
 * knob they depend on. Common code, pure functions of a {@link Spec} and the ticks since it started.
 *
 * <p>{@link Fx2Shapes} draws its surfaces with these, so what players see and what hits them never drift apart; but
 * nothing here may change for a look. Golden values pin all of it ({@code Fx2Tests.hitFrontsAreUnchanged} and
 * {@code hitTimingsAreUnchanged}): a visual tweak belongs in {@link Fx2Shapes} or the client painters, never here.
 *
 * <p>The pattern for a moving front ({@code docs/bosses2/LANE-GUIDE.md}, "the hit front"): check
 * {@link #waveSweep} between the last tick and this one (never a band at whole ticks only: a fast wave jumps over a
 * player between two bands), with {@link #covers(Spec, Vec3)} for a wave with gaps, and strike each target once.
 */
public final class Fx2Hits {
    private Fx2Hits() {}

    /**
     * Ticks a wave takes after its travel to break, roll on as white water and drain (its crest breaks a little earlier
     * where the break starts and later where it ends: the break peels along it, {@link #waveBreakStart}).
     */
    public static final int WAVE_BREAK = 20;
    /** Most ticks between the first and the last part of a crest breaking. */
    static final double WAVE_PEEL = 10;
    /**
     * A true bound of the drawn wave's height over its height ({@link #waveEnvelope}): the crest varies along it by up to
     * about a quarter (lava a third), its curl overshoots a little and its ripples ride on top.
     */
    static final double WAVE_ENVELOPE = 1.7;

    /** Ticks from the start until the effect is gone: a wave's travel plus its break, every other kind its ticks. */
    public static int life(Spec s) {
        return s.kind() == Kind.WAVE ? s.ticks() + WAVE_BREAK : s.ticks();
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
        return waveLength(s) * Fx2Shapes.clamp(t / s.ticks(), 0, 1);
    }

    /** The front's point on the path ({@link #waveFront}), its height going linearly from {@code from} to {@code to}. */
    public static Vec3 waveFrontPoint(Spec s, double t) {
        return s.from().lerp(s.to(), Fx2Shapes.clamp(t / s.ticks(), 0, 1));
    }

    /**
     * The band around the front at one moment: {@code depth} blocks behind and ahead of it, as wide as the wave. Prefer
     * {@link #waveSweep}: a wave faster than {@code 2 * depth} blocks a tick leaves gaps between the bands of two ticks.
     */
    public static Telegraph waveBand(Spec s, double t, double depth) {
        Vec3 p = waveFrontPoint(s, t), d = flatDir(s);
        return Telegraph.line(p.subtract(d.scale(depth)), p.add(d.scale(depth)), s.width());
    }

    /**
     * What the front swept between {@code t0} and {@code t1}: from {@code depth} blocks behind its point at t0 to
     * {@code depth} ahead of its point at t1, as wide as the wave. Checked every tick between the last tick and this one
     * ({@code waveSweep(spec, k - 1, k, 0.9)}), it reaches every point of the path at any speed; consecutive sweeps
     * overlap by {@code 2 * depth}, so strike each target once.
     */
    public static Telegraph waveSweep(Spec s, double t0, double t1, double depth) {
        Vec3 a = waveFrontPoint(s, Math.min(t0, t1)), b = waveFrontPoint(s, Math.max(t0, t1)), d = flatDir(s);
        return Telegraph.line(a.subtract(d.scale(depth)), b.add(d.scale(depth)), s.width());
    }

    /** How far behind and ahead of the front {@link #waveHits} reaches (blocks): consecutive ticks overlap by twice this. */
    public static final double WAVE_SWEEP_DEPTH = 0.9;
    /** How far above the drawn crest ({@link Fx2Shapes#waveCrestTop}) a position still counts as hit (blocks). */
    public static final double WAVE_HIT_MARGIN = 0.25;

    /**
     * Whether the wave hits a position (an entity's feet) between {@code t0} and {@code t1}: its front swept past it
     * ({@link #WAVE_SWEEP_DEPTH} behind the front at t0 to as far ahead of it at t1, as {@link #waveSweep}), its lane has
     * water ({@link #covers}), and it stands no higher than the drawn crest at that lane at either moment
     * ({@link Fx2Shapes#waveCrestTop}) plus {@link #WAVE_HIT_MARGIN}, and no lower than {@code Telegraph.HEIGHT_RANGE}
     * under the front's ground. A tall wave reaches a player on a pillar (a zone's own check stops 2.5 blocks up); a low
     * one rolls past under them. Check it every tick for the tick just gone ({@code waveHits(spec, k - 1, k, pos)}) on
     * the entities in {@link #waveSweepBox}, and strike each once.
     *
     * @throws IllegalArgumentException for a kind other than a wave
     */
    public static boolean waveHits(Spec s, double t0, double t1, Vec3 pos) {
        if (s.kind() != Kind.WAVE) throw new IllegalArgumentException("Fx2Hits.waveHits: not a wave but " + s.kind());
        if (!waveOver(s, t0, t1, pos)) return false;
        double a = Math.min(t0, t1), b = Math.max(t0, t1);
        double dy = pos.y - waveFrontPoint(s, b).y;
        if (dy < -Telegraph.HEIGHT_RANGE) return false;
        double u = across(s, pos);
        double top = Math.max(Fx2Shapes.waveCrestTop(s, a, u), Fx2Shapes.waveCrestTop(s, b, u));
        return dy <= top + WAVE_HIT_MARGIN;
    }

    /**
     * Whether the wave's sweep between {@code t0} and {@code t1} lies over a position, whatever its height: the
     * horizontal part of {@link #waveHits} (its front swept past it, {@link #WAVE_SWEEP_DEPTH} behind the front at t0 to
     * as far ahead of it at t1, and its lane has water). {@code waveHits} is this and the crest's height at the lane: a
     * position the sweep lies over that the wave does not hit stands above the crest (or far below its ground).
     *
     * @throws IllegalArgumentException for a kind other than a wave
     */
    public static boolean waveOver(Spec s, double t0, double t1, Vec3 pos) {
        if (s.kind() != Kind.WAVE) throw new IllegalArgumentException("Fx2Hits.waveOver: not a wave but " + s.kind());
        double a = Math.min(t0, t1), b = Math.max(t0, t1);
        double along = along(s, pos);
        if (along < waveFront(s, a) - WAVE_SWEEP_DEPTH || along > waveFront(s, b) + WAVE_SWEEP_DEPTH) return false;
        return covers(s, pos);
    }

    /**
     * Whether the wave's front at {@code t} has gone more than {@link #WAVE_SWEEP_DEPTH} past a position: no sweep from
     * {@code t} on ({@link #waveOver}) lies over it again, the front only moves on.
     *
     * @throws IllegalArgumentException for a kind other than a wave
     */
    public static boolean wavePassed(Spec s, double t, Vec3 pos) {
        if (s.kind() != Kind.WAVE) throw new IllegalArgumentException("Fx2Hits.wavePassed: not a wave but " + s.kind());
        return along(s, pos) < waveFront(s, t) - WAVE_SWEEP_DEPTH;
    }

    /**
     * The box to look for entities {@link #waveHits} may hit between {@code t0} and {@code t1}: the sweep's outline,
     * from {@code Telegraph.HEIGHT_RANGE} below the path to above anything the wave draws.
     */
    public static AABB waveSweepBox(Spec s, double t0, double t1) {
        double[] b = waveSweep(s, t0, t1, WAVE_SWEEP_DEPTH).bounds();
        double lo = Math.min(s.from().y, s.to().y), hi = Math.max(s.from().y, s.to().y);
        return new AABB(b[0], lo - Telegraph.HEIGHT_RANGE, b[1], b[2], hi + s.height() * WAVE_ENVELOPE + WAVE_HIT_MARGIN + 1, b[3]);
    }

    /**
     * 0 while the wave travels, rising to 1 over the {@link #WAVE_BREAK} ticks after it arrived (the wave as a whole: its
     * crest breaks a few ticks earlier where the break starts and later where it ends, {@code Fx2Shapes.waveColumn}).
     */
    public static double waveBreak(Spec s, double t) {
        return Fx2Shapes.clamp((t - s.ticks()) / WAVE_BREAK, 0, 1);
    }

    /**
     * The crest's nominal height now: it rises over its first ticks, stands while it travels and falls as it breaks. The
     * drawn crest varies along it and curls over, reaching up to about 1.3 times this (and its white water stands after
     * this has fallen): never use it for a vertical hit check, use {@link #waveEnvelope}.
     */
    public static double waveHeight(Spec s, double t) {
        return s.height() * Fx2Shapes.smooth(0, waveRiseTicks(s), t) * (1 - Fx2Shapes.smooth(0.15, 0.95, waveBreak(s, t)));
    }

    /**
     * How high above its front's ground ({@link #waveFrontPoint}) any part of the drawn wave can stand now (its body, its
     * face and its foam; not the spray thrown off it): a true bound of the whole wave. It rises with the crest and stays
     * up while the wave breaks (its white water is drawn until its end). For hits use {@link #waveHits}, which checks
     * the crest at the lane itself.
     */
    public static double waveEnvelope(Spec s, double t) {
        return s.height() * WAVE_ENVELOPE * Fx2Shapes.smooth(0, waveRiseTicks(s), t) + 0.1;
    }

    /** How far the crest has curled over (0 to 1): it steepens and curls on its way, fully at its end. */
    public static double waveCurl(Spec s, double t) {
        return Fx2Shapes.smooth(0.1, 0.9, t / s.ticks());
    }

    /** Ticks a wave's crest takes to rise (a third of its travel, 2 to 10). */
    static double waveRiseTicks(Spec s) {
        return Fx2Shapes.clamp(s.ticks() * 0.3, 2, 10);
    }

    /** Ticks between the first and the last part of the crest breaking (the break peels along it). */
    static double wavePeel(Spec s) {
        return s.material() == Fx2.Material.LAVA ? Fx2Shapes.clamp(0.2 * s.ticks(), 1, 5) : Fx2Shapes.clamp(0.32 * s.ticks(), 1.5, WAVE_PEEL);
    }

    /** Where along the crest (0 left .. 1 right) the break starts: at one end or near the middle, from the seed. */
    public static double wavePeelOrigin(Spec s) {
        double h = Fx2Shapes.hash(s.seed(), 31, 7);
        return h < 0.3 ? 0.1 : h < 0.6 ? 0.9 : 0.35 + 0.3 * Fx2Shapes.hash(s.seed(), 31, 8);
    }

    /**
     * The tick the part of the crest at {@code u} starts to break: around the end of the travel, earliest at the peel's
     * origin ({@link #WAVE_PEEL}). Water's lip lands a fifth of its break later ({@code Fx2Shapes.wavePlungeTick}).
     */
    public static double waveBreakStart(Spec s, double u) {
        return s.ticks() - waveLead(s, u);
    }

    /** How many ticks the column at u runs ahead of the wave as a whole (negative: behind). */
    static double waveLead(Spec s, double u) {
        double p = wavePeel(s);
        if (s.material() == Fx2.Material.LAVA) { // lava has no peel: its lobes just come on unevenly
            return p * 0.5 * Fx2Shapes.noise((2 * u - 1) * s.width() * 0.18, 3.3, 0.5, s.seed());
        }
        double o = wavePeelOrigin(s), dn = Math.abs(u - o) / Math.max(o, 1 - o);
        return p * (0.35 - dn);
    }

    // ================================================================== lanes (gaps)

    /**
     * Where a world position lies across a wave (0 its left edge, 1 its right, seen along its travel; outside 0..1 beyond
     * its sides) or along a wall (0 at {@code from}, 1 at {@code to}): the lane coordinate {@link #covers} takes. Waves and
     * walls only (the kinds with lanes); any other kind throws. A wave or wall without a horizontal direction (a spec that
     * never passed {@link Spec#problem}) is read as facing south, as {@link Spec#sanitized} fixes it: always finite.
     *
     * @throws IllegalArgumentException for a kind other than a wave or a wall
     */
    public static double across(Spec s, Vec3 pos) {
        lanes(s, "across");
        Vec3 d = flatDir(s);
        double dx = pos.x - s.from().x, dz = pos.z - s.from().z;
        if (s.kind() == Kind.WAVE) return 0.5 + (-d.z * dx + d.x * dz) / (2 * Math.max(1e-9, s.width()));
        return (d.x * dx + d.z * dz) / Math.max(1e-3, waveLength(s));
    }

    /**
     * How far along the path from {@code from} a world position lies, in blocks (a wave's travel, a wall's line). Waves
     * and walls only, as {@link #across}.
     *
     * @throws IllegalArgumentException for a kind other than a wave or a wall
     */
    public static double along(Spec s, Vec3 pos) {
        lanes(s, "along");
        Vec3 d = flatDir(s);
        return d.x * (pos.x - s.from().x) + d.z * (pos.z - s.from().z);
    }

    /** Lanes (across, along, covers) are a wave's or a wall's: anything else is a mistake in the calling attack. */
    private static void lanes(Spec s, String what) {
        if (s.kind() != Kind.WAVE && s.kind() != Kind.WALL) {
            throw new IllegalArgumentException("Fx2Hits." + what + ": only waves and walls have lanes, not " + s.kind());
        }
    }

    /** Whether the lane at {@code across} (0 the left edge, 1 the right, seen along the wave's travel) has water. */
    public static boolean covers(Spec s, double across) {
        return filled(s, laneOf(across));
    }

    /**
     * Whether the lane a world position lies in ({@link #across}) is filled; false beside the wave or past the wall's ends.
     * Waves and walls only, as {@link #across}.
     *
     * @throws IllegalArgumentException for a kind other than a wave or a wall
     */
    public static boolean covers(Spec s, Vec3 pos) {
        double a = across(s, pos);
        return a >= 0 && a <= 1 && covers(s, a);
    }

    static int laneOf(double across) {
        return (int) Math.min(Fx2.LANES - 1, Math.max(0, Math.floor(across * Fx2.LANES)));
    }

    static boolean filled(Spec s, int lane) {
        return (s.mask() >>> lane & 1) != 0;
    }

    /**
     * The path's horizontal direction, unit length ({@code from} to {@code to}); south (+z) when it has none, as
     * {@link Spec#sanitized} turns such a wave or wall (never NaN).
     */
    static Vec3 flatDir(Spec s) {
        double len = waveLength(s);
        if (!(len >= 1e-3)) return new Vec3(0, 0, 1);
        return new Vec3((s.to().x - s.from().x) / len, 0, (s.to().z - s.from().z) / len);
    }

    // ================================================================== wall

    /** The wall's height now: it rises over its first ticks, stands, and falls back over its last. */
    public static double wallHeight(Spec s, double t) {
        double rise = wallRise(s), fall = Fx2Shapes.clamp(s.ticks() * 0.25, 3, 10);
        return s.height() * Fx2Shapes.smooth(0, rise, t) * (1 - Fx2Shapes.smooth(s.ticks() - fall, s.ticks(), t));
    }

    /** Ticks a wall takes to rise (a fifth of its life, 2 to 8): a wall started that long ago stands its full height. */
    public static double wallRise(Spec s) {
        return Fx2Shapes.clamp(s.ticks() * 0.2, 2, 8);
    }

    // ================================================================== funnel

    /** Ticks a funnel takes to open (and to close): a funnel started that long ago is open. */
    public static double funnelGrow(Spec s) {
        return Fx2Shapes.clamp(s.ticks() * 0.2, 3, 12);
    }

    /**
     * How far the funnel has opened (0 to 1): it widens over its first ticks and closes over its last. A closing funnel
     * ({@link Fx2#CLOSING}) stands at 1 on its first tick and shrinks at a steady rate to {@link #funnelEnd} on its last.
     */
    public static double funnelScale(Spec s, double t) {
        if (closes(s)) return 1 - (1 - funnelEnd(s)) * Fx2Shapes.clamp(t / s.ticks(), 0, 1);
        double g = funnelGrow(s);
        return Fx2Shapes.smooth(0, g, t) * (1 - Fx2Shapes.smooth(s.ticks() - g, s.ticks(), t));
    }

    /** Whether a funnel closes in ({@link Fx2#CLOSING}; a whirlpool never does). */
    public static boolean closes(Spec s) {
        return s.kind() == Kind.FUNNEL && s.has(Fx2.CLOSING) && !s.has(Fx2.VORTEX);
    }

    /** A closing funnel's share of its radii on its last tick ({@link Fx2.Spec#closing}); 1 for any other. */
    public static double funnelEnd(Spec s) {
        return closes(s) && s.mask() != Fx2.NO_GAPS ? Fx2Shapes.clamp(s.mask() / 1000.0, 0, 1) : 1;
    }

    /** The funnel's radius at height {@code v} (0 bottom, 1 top) now, without its wobble. */
    public static double funnelRadius(Spec s, double t, double v) {
        return (s.inner() + (s.width() - s.inner()) * Math.pow(Fx2Shapes.clamp(v, 0, 1), 1.6)) * funnelScale(s, t);
    }

    /** How far the funnel has turned (radians; clockwise seen from above is positive): faster the narrower it is. */
    public static double funnelSpin(Spec s, double t) {
        double rate = Fx2Shapes.clamp(1.5 / Math.max(s.width(), 0.5), 0.05, 0.35);
        return (s.has(Fx2.COUNTER_CLOCKWISE) ? -rate : rate) * t;
    }

    // ================================================================== tube

    /** Ticks a jet's head takes to arrive (and its tail to follow at its end). */
    static double tubeExtend(Spec s) {
        return Fx2Shapes.clamp(s.ticks() * 0.25, 2, 8);
    }

    /** How far the jet's head has come along its path (0 to 1): at constant speed over its first ticks. */
    public static double tubeHead(Spec s, double t) {
        return Fx2Shapes.clamp(t / tubeExtend(s), 0, 1);
    }

    /** How far the jet's tail has followed (0 until its last ticks, then up to 1 at its end). */
    public static double tubeTail(Spec s, double t) {
        double e = tubeExtend(s);
        return Fx2Shapes.clamp((t - (s.ticks() - e)) / e, 0, 1);
    }

    /** The point {@code f} (0 to 1) of the way along the jet's path: a straight line lifted by its arc. */
    public static Vec3 tubePoint(Spec s, double f) {
        return s.from().lerp(s.to(), f).add(0, 4 * s.height() * f * (1 - f), 0);
    }

    /** {@link #tubePoint} into {@code out} (x, y, z), without a new vector: for the painters' inner loops. */
    public static void tubePoint(Spec s, double f, double[] out) {
        Vec3 a = s.from(), b = s.to();
        out[0] = a.x + (b.x - a.x) * f;
        out[1] = a.y + (b.y - a.y) * f + 4 * s.height() * f * (1 - f);
        out[2] = a.z + (b.z - a.z) * f;
    }

    /** The jet's radius {@code f} of the way along, without its wobble and its rounded ends. */
    public static double tubeRadius(Spec s, double f) {
        double end = s.inner() > 0 ? s.inner() : s.width();
        return s.width() + (end - s.width()) * Fx2Shapes.clamp(f, 0, 1);
    }

    /**
     * Whether a jet touches a box now (an entity's bounding box): the box comes within the jet's drawn radius
     * ({@link #tubeRadius}, the larger of each piece's two ends) plus {@code margin} of its water standing now, from its tail
     * ({@link #tubeTail}) to its head ({@link #tubeHead}) along its path ({@link #tubePoint}, its arc followed in
     * {@link #TUBE_HIT_PIECES} straight pieces), by the exact distance between each piece and the box
     * ({@link #segmentBoxDistanceSq}). {@code margin} is the attack's: the spray round the drawn water (0: the water
     * alone). Nothing before its head leaves or after its tail has passed.
     *
     * @throws IllegalArgumentException for a kind other than a tube
     */
    public static boolean tubeHits(Spec s, double t, AABB box, double margin) {
        if (s.kind() != Kind.TUBE) throw new IllegalArgumentException("Fx2Hits.tubeHits: not a tube but " + s.kind());
        double head = tubeHead(s, t), tail = tubeTail(s, t);
        if (head <= tail || margin < 0) return false;
        int n = TUBE_HIT_PIECES; // pieces along it, each with its own drawn radius (and an arc followed)
        double fa = tail;
        Vec3 a = tubePoint(s, fa);
        for (int i = 1; i <= n; i++) {
            double fb = tail + (head - tail) * i / n;
            Vec3 b = tubePoint(s, fb);
            double reach = Math.max(tubeRadius(s, fa), tubeRadius(s, fb)) + margin;
            if (segmentBoxDistanceSq(a, b, box) <= reach * reach) return true;
            a = b;
            fa = fb;
        }
        return false;
    }

    /** Ticks a jet's head takes to land and its tail to follow ({@link #tubeExtend}): an attack times its jet by it. */
    public static double tubeExtendTicks(Spec s) {
        return tubeExtend(s);
    }

    /** Straight pieces {@link #tubeHits} follows an arcing jet in. */
    static final int TUBE_HIT_PIECES = 8;

    // ================================================================== pool

    /** How far a pool has spread (0 to 1): fast, then slowing, over its first ticks. */
    static double poolGrow(Spec s, double t) {
        double x = Fx2Shapes.clamp(t / Fx2Shapes.clamp(s.ticks() * 0.3, 3, 20), 0, 1);
        return 1 - (1 - x) * (1 - x);
    }

    /** 1 while a pool holds, falling to 0 over its last ticks ({@link Fx2#SPREAD}: over its last few, {@link #spreadFade}). */
    static double poolEnd(Spec s, double t) {
        if (s.has(Fx2.SPREAD)) return 1 - Fx2Shapes.smooth(s.ticks() - spreadFade(s), s.ticks(), t);
        return 1 - Fx2Shapes.smooth(s.ticks() - Fx2Shapes.clamp(s.ticks() * 0.25, 3, 20), s.ticks(), t);
    }

    /**
     * The pool's radius now: it spreads (fast, then slowing) and shrinks to a third over its last ticks; with
     * {@link Fx2#SPREAD} it spreads at constant speed over its whole life ({@link #spreadShare}) and never shrinks.
     */
    public static double poolRadius(Spec s, double t) {
        if (s.has(Fx2.SPREAD)) return s.width() * spreadShare(s, t);
        return s.width() * poolGrow(s, t) * (0.35 + 0.65 * poolEnd(s, t));
    }

    /**
     * A ring pool's inner radius now (0 for a plain pool): it spreads with the outer edge; with {@link Fx2#SPREAD} it
     * trails the outer edge by the ring's band ({@code width - inner}), so the ring keeps its width as it races out.
     */
    public static double poolInner(Spec s, double t) {
        if (s.has(Fx2.SPREAD)) return s.inner() > 0 ? Math.max(0, poolRadius(s, t) - (s.width() - s.inner())) : 0;
        return Math.min(s.inner() * poolGrow(s, t) * (0.35 + 0.65 * poolEnd(s, t)), poolRadius(s, t) * 0.98);
    }

    // ================================================================== spread (pools and domes racing out)

    /**
     * How far a {@link Fx2#SPREAD} pool or dome has spread (0 to 1): at constant speed over its whole life, from nothing
     * at its start to its full size at its end ({@code width / ticks} blocks a tick).
     */
    public static double spreadShare(Spec s, double t) {
        return Fx2Shapes.clamp(t / s.ticks(), 0, 1);
    }

    /** Ticks a {@link Fx2#SPREAD} pool or dome fades out over at its end (an eighth of its life, 2 to 5). */
    static double spreadFade(Spec s) {
        return Fx2Shapes.clamp(s.ticks() * 0.12, 2, 5);
    }

    // ================================================================== dome

    /**
     * The dome's size now (share of its radii): grows with an overshoot, holds, swells a little as it pops; with
     * {@link Fx2#SPREAD} it grows at constant speed over its whole life ({@link #spreadShare}), an expanding shell.
     */
    public static double domeScale(Spec s, double t) {
        if (s.has(Fx2.SPREAD)) return spreadShare(s, t);
        double x = Fx2Shapes.clamp(t / Fx2Shapes.clamp(s.ticks() * 0.15, 3, 8), 0, 1);
        double grow = (1 - Math.pow(1 - x, 3)) * (1 + 0.08 * Math.sin(x * Math.PI));
        return grow * (1 + 0.12 * domePop(s, t));
    }

    /**
     * How far the dome has popped (0 to 1) over its last ticks; it is gone at 1. With {@link Fx2#SPREAD}: how far it has
     * faded out over its last few ({@link #spreadFade}).
     */
    public static double domePop(Spec s, double t) {
        if (s.has(Fx2.SPREAD)) return Fx2Shapes.smooth(s.ticks() - spreadFade(s), s.ticks(), t);
        return Fx2Shapes.smooth(s.ticks() - Fx2Shapes.clamp(s.ticks() * 0.12, 2, 6), s.ticks(), t);
    }

    // ================================================================== beam

    /** Ticks a beam takes to shoot out to its end (a sixth of its life, 1 to 6): a beam started that long ago is whole. */
    public static double beamExtend(Spec s) {
        return Fx2Shapes.clamp(s.ticks() / 6.0, 1, 6);
    }

    /** {@link #beamExtend} for the golden tests. */
    public static double beamExtendForTests(Spec s) {
        return beamExtend(s);
    }

    /** How far a beam reaches along from {@code from} to {@code to} now (0 to 1): at constant speed over its first ticks. */
    public static double beamReach(Spec s, double t) {
        return Fx2Shapes.clamp(t / beamExtend(s), 0, 1);
    }

    /** How thick a beam is now (share of its radii): it swells to full over 2 ticks and thins to nothing over its last. */
    public static double beamScale(Spec s, double t) {
        double fall = Fx2Shapes.clamp(s.ticks() * 0.25, 2, 10);
        return Fx2Shapes.smooth(0, 2, t) * (1 - Fx2Shapes.smooth(s.ticks() - fall, s.ticks(), t));
    }

    /** The point the beam has reached now ({@link #beamReach} of the way from {@code from} to {@code to}). */
    public static Vec3 beamHead(Spec s, double t) {
        return s.from().lerp(s.to(), beamReach(s, t));
    }

    /**
     * The beam's hit radius now: its core and half its glow ({@code inner} plus half of {@code width - inner}), times
     * {@link #beamScale}. The glow's soft outer half is looks only.
     */
    public static double beamRadius(Spec s, double t) {
        return (s.inner() + 0.5 * Math.max(0, s.width() - s.inner())) * beamScale(s, t);
    }

    /**
     * Whether the beam touches a box now (an entity's bounding box): the box comes within {@link #beamRadius} of the
     * segment from {@code from} to the beam's head ({@link #beamHead}), by the exact distance between the segment and the
     * box ({@link #segmentBoxDistanceSq}), so a beam grazing a box's corner at any angle hits it.
     */
    public static boolean beamHits(Spec s, double t, AABB box) {
        double r = beamRadius(s, t);
        if (r <= 0) return false;
        return segmentBoxDistanceSq(s.from(), beamHead(s, t), box) <= r * r;
    }

    /** Most an end of a re-aimed beam moves between two of {@link #beamSweepHits}'s steps (blocks). */
    public static final double BEAM_SWEEP_STEP = 0.25;

    /**
     * Whether a beam re-aimed in the tick just gone ({@code Fx2.Handle.aim}) touched a box on its way: every client eases
     * a re-aimed beam's ends from where they were ({@code before}) to the new ones ({@code after}) over a tick
     * ({@code FxStore.Entry#drawn}), so this asks {@link #beamHits} along that same ease, in steps short enough that no box
     * slips between two (each end moves at most {@link #BEAM_SWEEP_STEP} a step), ending at {@code after} at age
     * {@code t}. A sweeping beam hits whatever it was drawn crossing, at any speed; {@code before} equal to {@code after}
     * is {@link #beamHits} itself.
     *
     * @throws IllegalArgumentException for a kind other than a beam
     */
    public static boolean beamSweepHits(Spec before, Spec after, double t, AABB box) {
        if (after.kind() != Kind.BEAM) throw new IllegalArgumentException("Fx2Hits.beamSweepHits: not a beam but " + after.kind());
        double move = Math.max(before.from().distanceTo(after.from()), before.to().distanceTo(after.to()));
        int n = Math.max(1, (int) Math.ceil(move / BEAM_SWEEP_STEP));
        for (int i = n; i >= 1; i--) { // from where it is now back along the ease
            double f = (double) i / n;
            Spec s = i == n ? after : after.ends(before.from().lerp(after.from(), f), before.to().lerp(after.to(), f));
            if (beamHits(s, Math.max(0, t - 1 + f), box)) return true;
        }
        return false;
    }

    /**
     * The exact squared distance between the segment from {@code a} to {@code b} and a box (0 where they meet). Along the
     * segment the distance to the box is convex and, between the points where a coordinate crosses one of the box's
     * planes, a single quadratic: its least value is the least of each piece's, worked out in closed form.
     */
    public static double segmentBoxDistanceSq(Vec3 a, Vec3 b, AABB box) {
        double[] f = new double[8];
        int n = 0;
        f[n++] = 0;
        f[n++] = 1;
        double ax = a.x, ay = a.y, az = a.z, dx = b.x - ax, dy = b.y - ay, dz = b.z - az;
        n = crossings(f, n, ax, dx, box.minX, box.maxX);
        n = crossings(f, n, ay, dy, box.minY, box.maxY);
        n = crossings(f, n, az, dz, box.minZ, box.maxZ);
        Arrays.sort(f, 0, n);
        double best = Double.MAX_VALUE;
        double[] axis = {ax, dx, box.minX, box.maxX, ay, dy, box.minY, box.maxY, az, dz, box.minZ, box.maxZ};
        for (int i = 0; i + 1 < n; i++) {
            double f0 = f[i], f1 = f[i + 1], fm = 0.5 * (f0 + f1);
            // on this piece each axis is below its box, above it, or inside: one quadratic A f^2 + B f + C
            double qa = 0, qb = 0;
            for (int k = 0; k < 12; k += 4) {
                double p = axis[k] + axis[k + 1] * fm, c;
                if (p < axis[k + 2]) c = axis[k] - axis[k + 2];
                else if (p > axis[k + 3]) c = axis[k] - axis[k + 3];
                else continue;
                qa += axis[k + 1] * axis[k + 1];
                qb += 2 * c * axis[k + 1];
            }
            double fs = qa > 1e-300 ? Fx2Shapes.clamp(-qb / (2 * qa), f0, f1) : f0;
            best = Math.min(best, Math.min(boxDistanceSq(box, ax + dx * fs, ay + dy * fs, az + dz * fs),
                    Math.min(boxDistanceSq(box, ax + dx * f0, ay + dy * f0, az + dz * f0), boxDistanceSq(box, ax + dx * f1, ay + dy * f1, az + dz * f1))));
            if (best == 0) break;
        }
        return best;
    }

    /** Adds the segment parameters (strictly between 0 and 1) where {@code p + d f} crosses {@code lo} and {@code hi}. */
    private static int crossings(double[] f, int n, double p, double d, double lo, double hi) {
        if (Math.abs(d) < 1e-12) return n;
        double f0 = (lo - p) / d, f1 = (hi - p) / d;
        if (f0 > 0 && f0 < 1) f[n++] = f0;
        if (f1 > 0 && f1 < 1) f[n++] = f1;
        return n;
    }

    private static double boxDistanceSq(AABB box, double x, double y, double z) {
        double ox = Math.max(0, Math.max(box.minX - x, x - box.maxX)), oy = Math.max(0, Math.max(box.minY - y, y - box.maxY)),
                oz = Math.max(0, Math.max(box.minZ - z, z - box.maxZ));
        return ox * ox + oy * oy + oz * oz;
    }

    // ================================================================== bolt and arc

    /** How often a bolt flashes in its life (1 to 3, from its seed, at most one per 2 ticks). */
    private static int boltFlashes(Spec s) {
        return Math.max(1, Math.min(1 + (int) (Fx2Shapes.hash(s.seed(), 2002, 0) * 3), s.ticks() / 2));
    }

    private static double flashAt(Spec s, int i, int n) {
        return i * s.ticks() / (n + 0.6);
    }

    /**
     * Which stroke shows now: a bolt counts its flashes (its main channel stays, its branches change), an arc re-forms
     * every 2 ticks. Never falls back as t grows.
     */
    public static int boltStrike(Spec s, double t) {
        if (s.kind() == Kind.ARC) return (int) Math.floor(Math.max(0, t) / 2);
        int n = boltFlashes(s), k = 0;
        for (int i = 1; i < n; i++) if (t >= flashAt(s, i, n)) k = i;
        return k;
    }

    /**
     * How bright it is now (0 to 1): each flash jumps up, holds for a tick and decays; the last fades out by the end of
     * its life.
     */
    public static double boltBrightness(Spec s, double t) {
        if (t < 0 || t >= s.ticks()) return 0;
        if (s.kind() == Kind.ARC) {
            return (0.75 + 0.25 * Fx2Shapes.hash(s.seed(), boltStrike(s, t), 3)) * Fx2Shapes.smooth(0, 1, t)
                    * (1 - Fx2Shapes.smooth(s.ticks() - 2, s.ticks(), t));
        }
        int n = boltFlashes(s);
        double best = 0;
        for (int i = 0; i < n; i++) {
            double at = flashAt(s, i, n);
            if (t >= at) best = Math.max(best, Math.exp(-Math.max(0, t - at - 1) * 1.1));
        }
        return best * (1 - Fx2Shapes.smooth(s.ticks() * 0.55, s.ticks(), t));
    }
}
