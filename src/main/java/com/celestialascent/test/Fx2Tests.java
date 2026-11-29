package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossFx;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.core.FxStore;
import com.celestialascent.titans.Titans;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Fx 2.0 (real effects): the shared shapes ({@link Fx2Shapes}: the wave's front is the hit front, bolts are seeded,
 * nothing leaves its bounds), the payload, the boss's bookkeeping (long effects reach newcomers with their age, stopped
 * and expired ones do not, death and removal end them, nothing survives a reload) and the client's store (effects end on
 * their own life and with their entity).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class Fx2Tests {
    private Fx2Tests() {}

    private static final String BATCH = "fx2";
    private static final double EPS = 1e-6;

    private static Spec wave() {
        return Fx2.wave(new Vec3(10, 64, 20), new Vec3(26, 64, 32), 4, 3.5, 40).seed(12345);
    }

    // ------------------------------------------------------------------ the wave

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveFrontMovesAtConstantSpeed(GameTestHelper h) {
        Spec s = wave(); // a 20-block path (16 x, 12 z) in 40 ticks: half a block a tick
        CoreTests.eq(h, 20.0, Fx2Shapes.waveLength(s), "path length");
        for (double t = 0; t <= 40; t += 0.25) {
            check(h, Math.abs(Fx2Shapes.waveFront(s, t) - t / 2) < EPS, "front at t=" + t + ": " + Fx2Shapes.waveFront(s, t));
            Vec3 p = Fx2Shapes.waveFrontPoint(s, t), want = new Vec3(10 + 16 * t / 40, 64, 20 + 12 * t / 40);
            check(h, p.distanceTo(want) < EPS, "front point at t=" + t + ": " + p + " instead of " + want);
        }
        CoreTests.eq(h, 20.0, Fx2Shapes.waveFront(s, 50), "the front stays at the end while the wave breaks");
        CoreTests.eq(h, 0.0, Fx2Shapes.waveFront(s, -3), "nothing before the start");
        CoreTests.eq(h, 40 + Fx2Shapes.WAVE_BREAK, s.life(), "life: travel plus the break");
        // The band a hit front checks: around the front, as wide as the wave
        var band = Fx2Shapes.waveBand(s, 20, 0.8);
        Vec3 mid = Fx2Shapes.waveFrontPoint(s, 20);
        check(h, band.contains(mid), "the band holds the front");
        check(h, !band.contains(Fx2Shapes.waveFrontPoint(s, 26)), "the band ends ahead of the front");
        h.succeed();
    }

    /** The drawn wave's foot (its face at the ground, in the middle of its width) is the hit front, every frame. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveFootIsTheHitFront(GameTestHelper h) {
        double[] out = new double[Fx2Shapes.OUT];
        for (Spec s : List.of(wave(), wave().gaps(0xFF00FFFF), Fx2.wave(new Vec3(0, 70, 0), new Vec3(-9, 66, 3), 2, 6, 17).seed(9))) {
            for (double t = 0; t <= s.ticks(); t += 0.25) {
                Fx2Shapes.surface(s, Fx2Shapes.WAVE_FACE, t, 0.5, 0, out);
                Vec3 foot = new Vec3(out[0], out[1], out[2]), front = Fx2Shapes.waveFrontPoint(s, t);
                check(h, foot.distanceTo(front) < 1e-4, "foot at t=" + t + " is " + foot + ", front " + front);
            }
        }
        h.succeed();
    }

    /**
     * The danger lines stay where they were when the effects only changed their looks (golden values from the shapes as
     * of FX-1b): a wave's front, its point and the band a hit checks, the drawn foot all along its crest; a wall's height;
     * a pool's and a ring pool's radii; a whirlpool's and a funnel's radius.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void hitFrontsAreUnchanged(GameTestHelper h) {
        double[] out = new double[Fx2Shapes.OUT];
        // the wave: a 15-block path (-9 x, +12 z, 4 down) in 17 ticks, two blocks to each side
        Spec w = Fx2.wave(new Vec3(0.5, 70, -3), new Vec3(-8.5, 66, 9), 2, 6, 17).seed(9);
        double[][] fronts = {{0, 0}, {4.25, 3.75}, {8.5, 7.5}, {12.75, 11.25}, {17, 15}, {30, 15}};
        for (double[] f : fronts) {
            close(h, f[1], Fx2Shapes.waveFront(w, f[0]), "wave front at t=" + f[0]);
            double k = f[1] / 15;
            Vec3 want = new Vec3(0.5 - 9 * k, 70 - 4 * k, -3 + 12 * k);
            check(h, Fx2Shapes.waveFrontPoint(w, f[0]).distanceTo(want) < 1e-9, "wave front point at t=" + f[0]);
            for (double u = 0; u <= 1.0001; u += 0.125) { // the drawn foot lies on the front line, all along the crest
                Fx2Shapes.surface(w, Fx2Shapes.WAVE_FACE, f[0], u, 0, out);
                Vec3 foot = want.add(-0.8 * (2 * u - 1) * 2, 0, -0.6 * (2 * u - 1) * 2);
                check(h, new Vec3(out[0], out[1], out[2]).distanceTo(foot) < 1e-6, "the foot at t=" + f[0] + ", u=" + u + ": "
                        + new Vec3(out[0], out[1], out[2]) + " instead of " + foot);
            }
        }
        Vec3 p = new Vec3(-4, 68, 3), d = new Vec3(-0.6, 0, 0.8), r = new Vec3(-0.8, 0, -0.6);
        var band = Fx2Shapes.waveBand(w, 8.5, 0.9);
        check(h, band.contains(p.add(d.scale(0.85))) && band.contains(p.add(d.scale(-0.85))), "the band reaches 0.9 each way");
        check(h, !band.contains(p.add(d.scale(0.97))) && !band.contains(p.add(d.scale(-0.97))), "and no further");
        check(h, band.contains(p.add(r.scale(1.97))) && band.contains(p.add(r.scale(-1.97))), "the band is the wave's width");
        check(h, !band.contains(p.add(r.scale(2.05))) && !band.contains(p.add(r.scale(-2.05))), "and no wider");
        // the wall: 60 ticks (rise 8, fall 10) and 20 ticks (rise 4, fall 5)
        Spec wall = Fx2.wall(new Vec3(0, 64, 0), new Vec3(10, 64, 0), 4.5, 60);
        double[][] walls = {{0, 0}, {2, 0.703125}, {4, 2.25}, {8, 4.5}, {30, 4.5}, {52, 4.032}, {55, 2.25}, {60, 0}};
        for (double[] f : walls) close(h, f[1], Fx2Shapes.wallHeight(wall, f[0]), "wall height at t=" + f[0]);
        Spec wall2 = Fx2.wall(new Vec3(0, 64, 0), new Vec3(0, 64, 6), 9, 20);
        double[][] walls2 = {{1, 1.40625}, {10, 9}, {17, 5.832}};
        for (double[] f : walls2) close(h, f[1], Fx2Shapes.wallHeight(wall2, f[0]), "short wall height at t=" + f[0]);
        // the pool: 100 ticks (spreads over 20, shrinks over 20), a ring of 2; and 40 ticks (12, 10)
        Spec pool = Fx2.pool(new Vec3(0, 64, 0), 5, 100).inner(2);
        double[][] pools = {{0, 0, 0}, {5, 2.1875, 0.875}, {10, 3.75, 1.5}, {50, 5, 2}, {90, 3.375, 1.35}, {95, 2.2578125, 0.903125}};
        for (double[] f : pools) {
            close(h, f[1], Fx2Shapes.poolRadius(pool, f[0]), "pool radius at t=" + f[0]);
            close(h, f[2], Fx2Shapes.poolInner(pool, f[0]), "ring pool's hole at t=" + f[0]);
        }
        Spec pool2 = Fx2.pool(new Vec3(0, 64, 0), 8, 40).material(Fx2.Material.LAVA);
        close(h, 6, Fx2Shapes.poolRadius(pool2, 6), "lava pool radius while it spreads");
        close(h, 5.4, Fx2Shapes.poolRadius(pool2, 35), "lava pool radius while it shrinks");
        // the whirlpool (opens over 12 ticks) and a funnel
        Spec whirl = Fx2.whirlpool(new Vec3(0, 64, 0), 6, 120);
        double[][] whirls = {{0, 0, 0}, {6, 3, 0.5}, {60, 6, 1}, {114, 3, 0.5}, {120, 0, 0}};
        for (double[] f : whirls) {
            close(h, f[1], Fx2Shapes.funnelRadius(whirl, f[0], 1), "whirlpool radius at t=" + f[0]);
            close(h, f[2], Fx2Shapes.funnelRadius(whirl, f[0], 0), "whirlpool eye at t=" + f[0]);
        }
        Spec funnel = Fx2.funnel(new Vec3(0, 64, 0), 6, 8, 80);
        close(h, 6, Fx2Shapes.funnelRadius(funnel, 40, 1), "funnel top radius");
        close(h, 1.2 + 4.8 * Math.pow(0.5, 1.6), Fx2Shapes.funnelRadius(funnel, 40, 0.5), "funnel radius half way up");
        h.succeed();
    }

    private static void close(GameTestHelper h, double want, double got, String what) {
        check(h, Math.abs(want - got) < 1e-6, what + ": " + got + " instead of " + want);
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveRisesCurlsBreaksAndDrains(GameTestHelper h) {
        Spec s = wave();
        CoreTests.eq(h, 0.0, Fx2Shapes.waveHeight(s, 0), "flat at its start");
        check(h, Fx2Shapes.waveHeight(s, 20) > 0.99 * s.height(), "full height on its way: " + Fx2Shapes.waveHeight(s, 20));
        double last = -1;
        for (double t = 0; t <= 40; t += 1) {
            double c = Fx2Shapes.waveCurl(s, t);
            check(h, c >= last, "the curl only grows: " + c + " after " + last + " at t=" + t);
            last = c;
        }
        check(h, Fx2Shapes.waveCurl(s, 2) < 0.05 && Fx2Shapes.waveCurl(s, 40) > 0.99, "curls toward its end");
        CoreTests.eq(h, 0.0, Fx2Shapes.waveBreak(s, 40), "not broken while it travels");
        CoreTests.eq(h, 1.0, Fx2Shapes.waveBreak(s, s.life()), "broken at its end");
        check(h, Fx2Shapes.waveHeight(s, s.life()) < EPS, "fallen at its end");
        // Its body drains away; the foam peaks while it breaks
        double[] out = new double[Fx2Shapes.OUT];
        Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, s.life(), 0.5, 0.5, out);
        check(h, out[Fx2Shapes.BODY] < EPS, "the body is gone at its end: " + out[Fx2Shapes.BODY]);
        double travelFoam = foam(s, 20), breakFoam = foam(s, 40 + 0.2 * Fx2Shapes.WAVE_BREAK), endFoam = foam(s, s.life());
        check(h, breakFoam > travelFoam, "more foam breaking (" + breakFoam + ") than travelling (" + travelFoam + ")");
        check(h, endFoam < EPS, "the foam drains: " + endFoam);
        h.succeed();
    }

    /**
     * The cross-section: a gentle back slope, a steep concave face, and when it has curled a thin lip thrown forward and
     * down, overhanging the face by a block or two with a barrel under it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveCurlsIntoALipOverABarrel(GameTestHelper h) {
        Spec s = wave();
        double[] out = new double[Fx2Shapes.OUT], col = new double[Fx2Shapes.COL];
        Vec3 dir = new Vec3(s.to().x - s.from().x, 0, s.to().z - s.from().z).normalize();
        double tc = -1;
        for (double t = 0; t <= s.life(); t += 0.25) {
            Fx2Shapes.waveColumn(s, t, 0.5, col);
            if (col[Fx2Shapes.COL_PHASE] >= 1.95) {
                tc = t;
                break;
            }
        }
        check(h, tc > s.ticks() * 0.6 && tc < s.ticks() + 4, "it curls toward its end: " + tc);
        Vec3 foot = Fx2Shapes.waveFrontPoint(s, tc);
        double hu = col[Fx2Shapes.COL_H];
        // along: forward from the foot; the highest body point, the lip's tip, the face's backmost point
        double topY = -1e9, topAlong = 0, faceBack = 1e9, backFoot = 0;
        for (int j = 0; j <= 64; j++) {
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, tc, 0.5, j / 64.0, out);
            double along = new Vec3(out[0], foot.y, out[2]).subtract(foot).dot(dir);
            if (j == 0) backFoot = along;
            if (out[1] > topY) {
                topY = out[1];
                topAlong = along;
            }
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_FACE, tc, 0.5, j / 64.0, out);
            faceBack = Math.min(faceBack, new Vec3(out[0], foot.y, out[2]).subtract(foot).dot(dir));
        }
        Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, tc, 0.5, 1, out);
        Vec3 tip = new Vec3(out[0], out[1], out[2]);
        double tipAlong = new Vec3(tip.x, foot.y, tip.z).subtract(foot).dot(dir);
        check(h, tipAlong > 0.7 && tipAlong < 2.5, "the lip reaches 1 to 2 blocks past the foot: " + tipAlong);
        check(h, tipAlong - faceBack > 1.2, "it overhangs the face (a barrel under it): " + (tipAlong - faceBack));
        check(h, tip.y < topY - 0.3 * hu && tip.y > foot.y + 0.2 * hu, "the lip hangs down in front, clear of the ground: " + tip);
        // the back is gentle (25 to 40 degrees on average), the front steep
        double back = Math.toDegrees(Math.atan2(topY - foot.y, topAlong - backFoot));
        check(h, back > 18 && back < 40, "a gentle back slope: " + back + " degrees");
        // the face and the lip meet at the tip (one open sheet)
        Fx2Shapes.surface(s, Fx2Shapes.WAVE_FACE, tc, 0.5, 1, out);
        check(h, tip.distanceTo(new Vec3(out[0], out[1], out[2])) < 1e-6, "the face ends at the lip's tip");
        h.succeed();
    }

    /** The break starts at one end (or the middle, from the seed) and runs along the crest over several ticks. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveBreakPeelsAlongTheCrest(GameTestHelper h) {
        for (long seed = 1; seed <= 30; seed++) {
            Spec s = Fx2.wave(new Vec3(0, 64, 0), new Vec3(0, 64, 24), 8, 4, 30).seed(seed);
            double origin = Fx2Shapes.wavePeelOrigin(s);
            double first = Double.MAX_VALUE, last = -Double.MAX_VALUE;
            for (double u = 0; u <= 1; u += 0.05) {
                double b = Fx2Shapes.waveBreakStart(s, u);
                first = Math.min(first, b);
                last = Math.max(last, b);
            }
            check(h, last - first >= 8 && last - first <= 12, "it peels over 8 to 12 ticks (seed " + seed + "): " + (last - first));
            check(h, Fx2Shapes.waveBreakStart(s, origin) <= first + 1e-6, "earliest at its origin " + origin);
            check(h, last <= s.ticks() + Fx2Shapes.WAVE_BREAK - 10, "the last part still has time to break and drain: " + last);
            // mid-peel the origin is further along than the far end
            double mid = (first + last) / 2, far = origin < 0.5 ? 1 : 0;
            double[] col = new double[Fx2Shapes.COL];
            Fx2Shapes.waveColumn(s, mid, origin, col);
            double here = col[Fx2Shapes.COL_PHASE];
            Fx2Shapes.waveColumn(s, mid, origin < 0.5 ? 0.85 : 0.15, col);
            check(h, here > col[Fx2Shapes.COL_PHASE] + 0.3, "the origin breaks ahead of the far part (seed " + seed + "): " + here
                    + " vs " + col[Fx2Shapes.COL_PHASE] + " toward " + far);
        }
        h.succeed();
    }

    /** The ends taper to nothing (no closed caps) and the crest's height varies along it. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveEndsTaperAndItsCrestVaries(GameTestHelper h) {
        Spec s = Fx2.wave(new Vec3(0, 64, 0), new Vec3(0, 64, 24), 10, 4, 30).seed(5);
        double[] col = new double[Fx2Shapes.COL];
        double lo = Double.MAX_VALUE, hi = 0;
        for (double u = 0.25; u <= 0.75; u += 0.01) {
            Fx2Shapes.waveColumn(s, 15, u, col);
            lo = Math.min(lo, col[Fx2Shapes.COL_H]);
            hi = Math.max(hi, col[Fx2Shapes.COL_H]);
        }
        check(h, hi / lo > 1.1, "the crest's height varies along its middle: " + lo + " to " + hi);
        check(h, hi < 1.25 * s.height() && lo > 0.75 * s.height(), "by about a fifth at most: " + lo + " to " + hi);
        Fx2Shapes.waveColumn(s, 15, 0, col);
        CoreTests.eq(h, 0.0, col[Fx2Shapes.COL_H], "nothing at its very end");
        Fx2Shapes.waveColumn(s, 15, 0.05, col); // one block in from its end of 20
        double nearEnd = col[Fx2Shapes.COL_H];
        Fx2Shapes.waveColumn(s, 15, 0.15, col); // three blocks in
        check(h, nearEnd < 0.45 * s.height() && col[Fx2Shapes.COL_H] > nearEnd * 1.5, "it tapers over a few blocks: " + nearEnd
                + ", then " + col[Fx2Shapes.COL_H]);
        h.succeed();
    }

    private static double foam(Spec s, double t) {
        double[] out = new double[Fx2Shapes.OUT];
        double best = 0;
        for (double v = 0; v <= 1; v += 0.05) {
            Fx2Shapes.surface(s, Fx2Shapes.WAVE_FOAM, t, 0.5, v, out);
            best = Math.max(best, out[Fx2Shapes.BAND]);
        }
        return best;
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveGapsAreGaps(GameTestHelper h) {
        int mask = ~(0b111111 << 13); // lanes 13 to 18 empty
        Spec s = wave().gaps(mask);
        double[] out = new double[Fx2Shapes.OUT];
        for (int lane = 0; lane < Fx2.LANES; lane++) {
            double u = (lane + 0.5) / Fx2.LANES;
            boolean gap = lane >= 13 && lane <= 18;
            CoreTests.eq(h, !gap, Fx2Shapes.covers(s, u), "lane " + lane + " covered");
            double height = 0, body = 0;
            for (int j = 0; j <= 16; j++) { // the crest: the highest point of the body in this lane
                Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, 20, u, j / 16.0, out);
                height = Math.max(height, out[1] - Fx2Shapes.waveFrontPoint(s, 20).y);
                body = Math.max(body, out[Fx2Shapes.BODY]);
            }
            if (gap) {
                check(h, height < EPS && body < EPS, "no water in gap lane " + lane + ": " + height);
            } else if (lane >= 7 && lane <= Fx2.LANES - 8 && lane != 12 && lane != 19) {
                check(h, height > 0.5 * s.height(), "water stands in lane " + lane + ": " + height);
            }
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ other sheets

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void funnelOpensSpinsAndCloses(GameTestHelper h) {
        Spec s = Fx2.funnel(new Vec3(0, 64, 0), 6, 8, 80);
        CoreTests.eq(h, 0.0, Fx2Shapes.funnelScale(s, 0), "closed at its start");
        check(h, Math.abs(Fx2Shapes.funnelRadius(s, 40, 1) - 6) < 1e-5, "top radius while it stands: " + Fx2Shapes.funnelRadius(s, 40, 1));
        check(h, Math.abs(Fx2Shapes.funnelRadius(s, 40, 0) - 1.2) < 1e-5, "bottom radius a fifth: " + Fx2Shapes.funnelRadius(s, 40, 0));
        check(h, Fx2Shapes.funnelRadius(s, 40, 0.5) < Fx2Shapes.funnelRadius(s, 40, 1), "narrower lower down");
        check(h, Fx2Shapes.funnelScale(s, 80) < EPS, "closed at its end");
        check(h, Fx2Shapes.funnelSpin(s, 10) > 0, "clockwise seen from above by default");
        check(h, Fx2Shapes.funnelSpin(s.with(Fx2.COUNTER_CLOCKWISE), 10) < 0, "counter-clockwise on request");
        h.succeed();
    }

    /**
     * A whirlpool: a bowl on the ground sloping down into its eye, its outer edge tapering into the ground, 3 or 4 foam
     * arms around it, a spout rising from the eye (none when asked for none).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void whirlpoolSlopesIntoItsEye(GameTestHelper h) {
        Spec s = Fx2.whirlpool(new Vec3(0, 64, 0), 6, 120).spout(3).seed(3);
        check(h, s.problem() == null && s.has(Fx2.VORTEX), "a fine whirlpool: " + s.problem());
        CoreTests.eq(h, 2, Fx2Shapes.parts(s), "a bowl and a spout");
        double[] out = new double[Fx2Shapes.OUT];
        double t = 60;
        Fx2Shapes.surface(s, 0, t, 0.3, 0, out);
        double eyeY = out[1];
        check(h, eyeY >= 64 && eyeY < 64.15, "the eye lies on the ground: " + eyeY);
        double last = eyeY;
        for (double v = 0.1; v <= 0.6; v += 0.1) { // round one spiral line: always rising outward to the rim
            Fx2Shapes.surface(s, 0, t, 0.3, v, out);
            check(h, out[1] >= last - 0.08, "rising outward at v=" + v + ": " + out[1] + " after " + last);
            last = out[1];
        }
        check(h, last - eyeY > 0.6 * Fx2Shapes.vortexRim(s), "its outer water stands well above the eye: " + (last - eyeY));
        Fx2Shapes.surface(s, 0, t, 0.3, 1, out);
        check(h, out[1] < 64.1 && out[Fx2Shapes.BODY] < 0.05, "its edge tapers into the ground: " + out[1]);
        check(h, Math.hypot(out[0], out[2]) > 5.5, "as wide as its radius: " + Math.hypot(out[0], out[2]));
        // foam arms: going once round at mid radius the foam comes and goes 3 or 4 times
        int arms = Fx2Shapes.vortexArms(s), peaks = 0;
        boolean high = false;
        for (int i = 0; i <= 400; i++) {
            Fx2Shapes.surface(s, 0, t, i / 400.0, 0.55, out);
            double a = Math.atan2(out[2], out[0]);
            double phase = Math.cos(arms * (a - Fx2Shapes.funnelSpin(s, t) * 1.5) + 1.3 * Math.pow(0.55, 1.35));
            if (!high && phase > 0.8) {
                peaks++;
                high = true;
            } else if (high && phase < 0) {
                high = false;
            }
        }
        check(h, arms >= 3 && arms <= 4 && peaks >= arms - 1 && peaks <= arms + 1, arms + " arms, " + peaks + " seen");
        // the spout rises from the eye
        Fx2Shapes.surface(s, 1, t, 0.2, 0.5, out);
        check(h, out[1] > 64 + 0.3 * 3 && Math.hypot(out[0], out[2]) < 1.5, "the spout stands in the eye: " + out[1]);
        Spec flat = Fx2.whirlpool(new Vec3(0, 64, 0), 6, 120);
        check(h, flat.problem() == null, "no spout is fine: " + flat.problem());
        CoreTests.eq(h, 1, Fx2Shapes.parts(flat), "only the bowl by default");
        check(h, Fx2Shapes.bounds(flat).getXsize() > 11.9, "its bounds hold its bowl");
        h.succeed();
    }

    /** Lava: crust floats on it (cooler back, a hot nose breaking through at a wave's front), drifting on a pool. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void lavaCarriesCrust(GameTestHelper h) {
        double[] out = new double[Fx2Shapes.OUT];
        Spec lava = wave().material(Fx2.Material.LAVA);
        double back = 0, nose = 0;
        for (double u = 0.3; u <= 0.7; u += 0.02) {
            Fx2Shapes.surface(lava, Fx2Shapes.WAVE_BODY, 30, u, 0.35, out);
            back += out[Fx2Shapes.CRUST];
            Fx2Shapes.surface(lava, Fx2Shapes.WAVE_FACE, 30, u, 0.5, out);
            nose += out[Fx2Shapes.CRUST];
        }
        check(h, back > 2 * nose + 0.5, "crust on the back (" + back + "), the nose molten (" + nose + ")");
        Fx2Shapes.surface(wave(), Fx2Shapes.WAVE_BODY, 30, 0.5, 0.35, out);
        CoreTests.eq(h, 0.0, out[Fx2Shapes.CRUST], "no crust on water");
        Spec pool = Fx2.pool(new Vec3(0, 64, 0), 6, 400).material(Fx2.Material.LAVA).seed(8);
        int crusted = 0, molten = 0;
        for (int i = 0; i <= 20; i++) {
            for (int j = 0; j <= 20; j++) {
                Fx2Shapes.surface(pool, 0, 200, 0.1 + i / 25.0, 0.1 + j / 25.0, out);
                if (out[Fx2Shapes.BODY] < 0.5) continue;
                if (out[Fx2Shapes.CRUST] > 0.7) crusted++;
                if (out[Fx2Shapes.CRUST] < 0.2) molten++;
            }
        }
        check(h, crusted > 20 && molten > 20, "islands of crust on molten lava: " + crusted + " crusted, " + molten + " molten");
        check(h, Fx2Shapes.poolDriftX(pool) != 0 || Fx2Shapes.poolDriftZ(pool) != 0, "the crust drifts");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void tubeHeadAndTailRun(GameTestHelper h) {
        Spec s = Fx2.tube(new Vec3(0, 70, 0), new Vec3(12, 64, 0), 0.8, 40).height(2);
        CoreTests.eq(h, 0.0, Fx2Shapes.tubeHead(s, 0), "no jet yet");
        CoreTests.eq(h, 1.0, Fx2Shapes.tubeHead(s, 8), "the head arrives after its extend ticks");
        CoreTests.eq(h, 0.0, Fx2Shapes.tubeTail(s, 31), "the tail waits");
        CoreTests.eq(h, 1.0, Fx2Shapes.tubeTail(s, 40), "the tail arrives at the end");
        Vec3 mid = Fx2Shapes.tubePoint(s, 0.5);
        check(h, mid.distanceTo(new Vec3(6, 69, 0)) < EPS, "its middle lifted by the arc: " + mid);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void poolSpreadsAndShrinks(GameTestHelper h) {
        Spec s = Fx2.pool(new Vec3(0, 64, 0), 5, 100).inner(2);
        CoreTests.eq(h, 0.0, Fx2Shapes.poolRadius(s, 0), "nothing at its start");
        CoreTests.eq(h, 5.0, Fx2Shapes.poolRadius(s, 50), "full while it holds");
        CoreTests.eq(h, 2.0, Fx2Shapes.poolInner(s, 50), "its ring's hole");
        check(h, Math.abs(Fx2Shapes.poolRadius(s, 100) - 5 * 0.35) < EPS, "shrunk to a third at its end");
        h.succeed();
    }

    /** Every point of every sheet, every bolt line, at every moment of its life, lies inside its bounds. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void shapesStayInsideTheirBounds(GameTestHelper h) {
        List<Spec> specs = new ArrayList<>();
        Vec3 o = new Vec3(100.5, 64, -40.25);
        specs.add(wave());
        specs.add(Fx2.wave(o, o.add(-7, -3, 2), 1.5, 7, 9).seed(4));
        specs.add(Fx2.wave(o, o.add(0, 0, -30), 12, 2, 60).gaps(0x0F0F0FF0).seed(5));
        specs.add(Fx2.wave(o, o.add(30, 2, 30), 20, 12, 30).seed(6));
        specs.add(Fx2.wall(o, o.add(10, 1, -4), 5, 60).seed(7));
        specs.add(Fx2.wall(o, o.add(-3, 0, 12), 9, 20).width(1.5).gaps(0xFFFF00FF).seed(8));
        specs.add(Fx2.funnel(o, 7, 10, 100).seed(9));
        specs.add(Fx2.funnel(o, 3, 14, 50).inner(4).with(Fx2.COUNTER_CLOCKWISE).seed(10));
        specs.add(new Spec(Kind.FUNNEL, Fx2.Material.LAVA, o, o.add(5, 6, 2), 4, 8, 1, 60, 0, 11, -1, 0));
        specs.add(Fx2.tube(o, o.add(14, -6, 3), 0.7, 40).seed(12));
        specs.add(Fx2.tube(o, o.add(0, 20, 0), 2, 30).inner(0.5).height(3).seed(13));
        specs.add(Fx2.tube(o, o.add(-30, 5, 8), 1.2, 6).height(6).seed(14));
        specs.add(Fx2.pool(o, 8, 80).seed(15));
        specs.add(Fx2.pool(o, 12, 40).inner(9).height(0.4).seed(16));
        specs.add(Fx2.dome(o, 5, 60).seed(17));
        specs.add(Fx2.dome(o, 2.5, 30).with(Fx2.SPHERE).seed(18));
        specs.add(Fx2.dome(o, 7, 12).height(3).seed(19));
        specs.add(Fx2.whirlpool(o, 6, 120).spout(4).seed(20));
        specs.add(Fx2.whirlpool(o, 2, 40).with(Fx2.COUNTER_CLOCKWISE).seed(21));
        specs.add(Fx2.whirlpool(o, 9, 300).spout(12).inner(2).material(Fx2.Material.LAVA).seed(22));
        specs.add(Fx2.wave(o, o.add(-20, 0, 9), 7, 4.5, 30).material(Fx2.Material.LAVA).seed(23));
        specs.add(Fx2.wave(o, o.add(0, 1, 14), 3, 9, 14).material(Fx2.Material.LAVA).seed(24));
        specs.add(Fx2.pool(o, 7, 200).material(Fx2.Material.LAVA).seed(25));
        double[] out = new double[Fx2Shapes.OUT];
        for (Spec s : specs) {
            check(h, s.problem() == null, s + ": " + s.problem());
            AABB box = Fx2Shapes.bounds(s).inflate(1e-6);
            for (double t = -1; t <= s.life() + 2; t += 0.37) {
                for (int part = 0; part < Fx2Shapes.parts(s); part++) {
                    for (int i = 0; i <= 16; i++) {
                        for (int j = 0; j <= 16; j++) {
                            Fx2Shapes.surface(s, part, t, i / 16.0, j / 16.0, out);
                            Vec3 p = new Vec3(out[0], out[1], out[2]);
                            if (!box.contains(p)) {
                                h.fail(s.kind() + " part " + part + " at t=" + t + " u=" + i / 16.0 + " v=" + j / 16.0 + ": " + p
                                        + " outside " + box);
                                return;
                            }
                            check(h, out[Fx2Shapes.BODY] >= 0 && out[Fx2Shapes.BODY] <= 1 && out[Fx2Shapes.BAND] >= 0
                                    && out[Fx2Shapes.BAND] <= 1 && out[Fx2Shapes.CRUST] >= 0 && out[Fx2Shapes.CRUST] <= 1,
                                    s.kind() + " opacity in 0..1: " + out[3] + ", " + out[4] + ", " + out[6]);
                        }
                    }
                }
            }
        }
        List<Spec> bolts = List.of(Fx2.bolt(o.add(0, 30, 0), o, 6).seed(21), Fx2.bolt(o.add(9, 18, -4), o, 2).seed(22),
                Fx2.arc(o, o.add(6, 1, 2), 30).seed(23), Fx2.arc(o.add(0, 3, 0), o.add(0, 3.5, 0.2), 8).seed(24));
        for (Spec s : bolts) {
            AABB box = Fx2Shapes.bounds(s).inflate(1e-6);
            for (int strike = 0; strike < 6; strike++) {
                for (int depth = 1; depth <= 7; depth++) {
                    for (float[] line : Fx2Shapes.bolt(s, strike, depth, 4)) {
                        for (int k = 0; k < line.length; k += 3) {
                            check(h, box.contains(line[k], line[k + 1], line[k + 2]), s.kind() + " point " + line[k] + ","
                                    + line[k + 1] + "," + line[k + 2] + " outside " + box);
                        }
                    }
                }
            }
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ bolts

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void boltIsDeterministicPerSeed(GameTestHelper h) {
        Vec3 sky = new Vec3(3, 100, -2), ground = new Vec3(0, 64, 0);
        Spec a = Fx2.bolt(sky, ground, 6).seed(777), b = Fx2.bolt(sky, ground, 6).seed(777), c = Fx2.bolt(sky, ground, 6).seed(778);
        check(h, Arrays.deepEquals(Fx2Shapes.bolt(a, 0, 5, 4), Fx2Shapes.bolt(b, 0, 5, 4)), "the same seed draws the same bolt");
        check(h, !Arrays.deepEquals(Fx2Shapes.bolt(a, 0, 5, 4), Fx2Shapes.bolt(c, 0, 5, 4)), "another seed draws another bolt");
        float[][] lines = Fx2Shapes.bolt(a, 0, 5, 4);
        int branches = Fx2Shapes.boltBranches(a);
        check(h, branches >= 2 && branches <= 4, "2 to 4 branches: " + branches);
        CoreTests.eq(h, 1 + branches, lines.length, "main channel plus branches");
        float[] main = lines[0];
        CoreTests.eq(h, (32 + 1) * 3, main.length, "2^depth segments");
        check(h, main[0] == (float) sky.x && main[main.length - 2] == (float) ground.y, "from the sky to the strike");
        // A lower quality draws every other point of a higher one: the same silhouette
        float[] low = Fx2Shapes.bolt(a, 0, 3, 2)[0];
        for (int i = 0; i <= 8; i++) {
            for (int k = 0; k < 3; k++) {
                check(h, low[i * 3 + k] == main[i * 4 * 3 + k], "low-quality point " + i + " lies on the high-quality channel");
            }
        }
        CoreTests.eq(h, 3, Fx2Shapes.bolt(a, 0, 3, 2).length, "branches capped by quality");
        // The main channel stays through its strokes, the branches change
        float[][] second = Fx2Shapes.bolt(a, 1, 5, 4);
        check(h, Arrays.equals(main, second[0]), "the same channel in the next stroke");
        check(h, !Arrays.equals(lines[1], second[1]), "new branches in the next stroke");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void boltFlickersAndArcCrackles(GameTestHelper h) {
        Vec3 sky = new Vec3(0, 90, 0), ground = new Vec3(0, 64, 0);
        for (int seed = 1; seed <= 40; seed++) {
            Spec s = Fx2.bolt(sky, ground, 8).seed(seed);
            check(h, Fx2Shapes.boltBrightness(s, 0) > 0.99, "bright on its first tick (seed " + seed + ")");
            CoreTests.eq(h, 0.0, Fx2Shapes.boltBrightness(s, 8), "dark at its end (seed " + seed + ")");
            check(h, Fx2Shapes.boltStrike(s, 7.9) >= Fx2Shapes.boltStrike(s, 0), "strokes only count up");
        }
        Spec arc = Fx2.arc(new Vec3(0, 65, 0), new Vec3(5, 66, 1), 20).seed(3);
        CoreTests.eq(h, 0, Fx2Shapes.boltBranches(arc), "an arc has no branches");
        CoreTests.eq(h, 1, Fx2Shapes.bolt(arc, 0, 4, 4).length, "only its channel");
        CoreTests.eq(h, 2, Fx2Shapes.boltStrike(arc, 5), "it re-forms every 2 ticks");
        check(h, !Arrays.equals(Fx2Shapes.bolt(arc, 0, 4, 4)[0], Fx2Shapes.bolt(arc, 1, 4, 4)[0]), "a new path each time");
        h.succeed();
    }

    // ------------------------------------------------------------------ specs and payload

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void specProblemsAreFound(GameTestHelper h) {
        Vec3 o = Vec3.ZERO;
        check(h, wave().problem() == null, "a fine wave");
        check(h, Fx2.wave(o, o, 2, 2, 20).problem() != null, "a wave without a direction");
        check(h, Fx2.wave(o, o.add(0, 5, 0), 2, 2, 20).problem() != null, "a wave going straight up");
        check(h, Fx2.pool(o, 3, 0).problem() != null, "no life");
        check(h, Fx2.pool(o, 3, Fx2.MAX_TICKS + 1).problem() != null, "too long a life");
        check(h, Fx2.pool(o, Double.NaN, 20).problem() != null, "NaN");
        check(h, Fx2.pool(o, -1, 20).problem() != null, "a size below zero");
        check(h, Fx2.bolt(o, o.add(0, 200, 0), 5).problem() != null, "too far");
        Spec fixed = Fx2.wave(o, o, 2, 200, 0).sanitized();
        check(h, fixed != null && fixed.problem() == null, "sanitized is fine: " + fixed);
        check(h, Fx2.pool(o, Double.NaN, 20).sanitized() == null, "NaN cannot be fixed");
        CoreTests.eq(h, 3, wave().quality(3).quality(), "the showcase quality survives");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void payloadRoundTrips(GameTestHelper h) {
        Spec s = Fx2.funnel(new Vec3(1.5, 70.25, -3), 6, 9, 120).material(Fx2.Material.LAVA).color(0x123456).seed(-99L)
                .with(Fx2.COUNTER_CLOCKWISE).gaps(0x7FFFFFF0).quality(2);
        for (BossFxPayload msg : List.of(BossFxPayload.start(4711, 9, s, 37), BossFxPayload.stop(4711, 9), BossFxPayload.clear(12))) {
            ByteBuf buf = Unpooled.buffer();
            BossFxPayload.STREAM_CODEC.encode(buf, msg);
            BossFxPayload back = BossFxPayload.STREAM_CODEC.decode(buf);
            CoreTests.eq(h, msg, back, "round trip of op " + msg.op());
            CoreTests.eq(h, 0, buf.readableBytes(), "nothing left over");
            buf.release();
        }
        h.succeed();
    }

    /**
     * The wire ids are the ordinals, append-only: the known ones stay put, an unknown one is null (never wrapped onto an
     * old kind), and only the named kinds are sheets (a kind FX-2 appends is no sheet by default).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void kindAndMaterialIdsAreSafe(GameTestHelper h) {
        Kind[] kinds = {Kind.WAVE, Kind.WALL, Kind.FUNNEL, Kind.TUBE, Kind.POOL, Kind.DOME, Kind.BOLT, Kind.ARC};
        for (int i = 0; i < kinds.length; i++) {
            CoreTests.eq(h, i, kinds[i].ordinal(), kinds[i] + "'s id never moves");
            CoreTests.eq(h, kinds[i], Kind.byId(i), "id " + i);
            CoreTests.eq(h, i < 6, kinds[i].isSheet(), kinds[i] + " is a sheet");
        }
        CoreTests.eq(h, kinds.length, Kind.values().length, "every kind pinned here");
        Fx2.Material[] mats = {Fx2.Material.WATER, Fx2.Material.LAVA, Fx2.Material.ICE, Fx2.Material.LIGHT};
        for (int i = 0; i < mats.length; i++) {
            CoreTests.eq(h, i, mats[i].ordinal(), mats[i] + "'s id never moves");
            CoreTests.eq(h, mats[i], Fx2.Material.byId(i), "material id " + i);
        }
        CoreTests.eq(h, mats.length, Fx2.Material.values().length, "every material pinned here");
        for (int id : new int[]{-1, 8, 9, 127, 255}) check(h, Kind.byId(id) == null, "unknown kind id " + id);
        for (int id : new int[]{-1, 4, 200}) check(h, Fx2.Material.byId(id) == null, "unknown material id " + id);
        h.succeed();
    }

    /** A payload with a kind or material id this version does not know decodes as null and the client's store drops it. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void unknownKindsAreDropped(GameTestHelper h) {
        Spec s = Fx2.pool(new Vec3(1, 64, 2), 3, 50).seed(5);
        for (int[] patch : new int[][]{{4, 8}, {4, 200}, {5, 4}}) { // byte 4: the kind (a future BEAM is 8), 5: the material
            ByteBuf buf = Unpooled.buffer();
            BossFxPayload.STREAM_CODEC.encode(buf, BossFxPayload.start(5, 1, s, 0)); // entity, op, id, elapsed: one byte each
            buf.setByte(patch[0], patch[1]);
            BossFxPayload back = BossFxPayload.STREAM_CODEC.decode(buf);
            CoreTests.eq(h, 0, buf.readableBytes(), "the rest of the payload still reads");
            buf.release();
            check(h, patch[0] == 4 ? back.spec().kind() == null : back.spec().material() == null, "the unknown id decodes as null");
            FxStore store = new FxStore();
            store.accept(back, 100);
            check(h, store.entries().isEmpty(), "the client drops it (byte " + patch[0] + " = " + patch[1] + ")");
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the boss's bookkeeping

    /** A frost titan that does nothing (no AI, no intro, its attacks on cooldown). */
    private static CelestialBoss boss(GameTestHelper h) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 8));
        boss.skipIntro();
        boss.setNoAi(true);
        for (BossAttack a : boss.moveset()) boss.setCooldown(a, 100_000);
        return boss;
    }

    private static Spec poolAt(CelestialBoss boss, int ticks) {
        return Fx2.pool(boss.position(), 4, ticks);
    }

    /** Payloads the boss sent to that player since mark (an index into fxSent). */
    private static List<BossFxPayload> sentTo(CelestialBoss boss, ServerPlayer p, int mark) {
        List<BossFx.Sent> all = boss.fxSent();
        List<BossFxPayload> out = new ArrayList<>();
        for (int i = mark; i < all.size(); i++) if (all.get(i).player().equals(p.getUUID())) out.add(all.get(i).payload());
        return out;
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 60)
    public static void longEffectsReachNewcomersWithTheirAge(GameTestHelper h) {
        CelestialBoss boss = boss(h);
        Fx2.Handle[] fx = new Fx2.Handle[2];
        h.runAfterDelay(2, () -> {
            fx[0] = boss.fx(poolAt(boss, 200));                // long: kept
            fx[1] = boss.fx(poolAt(boss, BossFx.LONG));        // short: not kept
            check(h, fx[0].spec().seed() != 0, "a seed was picked");
            CoreTests.eq(h, 2, boss.runningFx().size(), "both run");
        });
        h.runAfterDelay(17, () -> {
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(p);
            List<BossFxPayload> got = sentTo(boss, p, mark);
            CoreTests.eq(h, 1, got.size(), "only the long effect reaches the newcomer");
            BossFxPayload msg = got.getFirst();
            CoreTests.eq(h, BossFxPayload.START, msg.op(), "a start");
            CoreTests.eq(h, fx[0].id(), msg.id(), "the long effect");
            CoreTests.eq(h, fx[0].spec(), msg.spec(), "with its spec");
            CoreTests.eq(h, 15, msg.elapsed(), "with the ticks it has run");
            CoreTests.eq(h, 15, fx[0].age(), "the handle's age");
            check(h, fx[0].running() && fx[1].running(), "both still run");
            // An effect started now goes to the player tracking the boss
            int mark2 = boss.fxSent().size();
            Fx2.Handle late = boss.fx(poolAt(boss, 10));
            List<BossFxPayload> now = sentTo(boss, p, mark2);
            check(h, now.size() == 1 && now.getFirst().id() == late.id() && now.getFirst().elapsed() == 0, "a new effect from its start");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 80)
    public static void stoppedAndExpiredEffectsAreNotResent(GameTestHelper h) {
        CelestialBoss boss = boss(h);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Fx2.Handle[] fx = new Fx2.Handle[2];
        h.runAfterDelay(2, () -> {
            boss.startSeenByPlayer(p);
            fx[0] = boss.fx(poolAt(boss, 300));
            fx[1] = boss.fx(poolAt(boss, 50));
        });
        h.runAfterDelay(5, () -> {
            int mark = boss.fxSent().size();
            fx[0].stop();
            check(h, !fx[0].running(), "stopped");
            List<BossFxPayload> got = sentTo(boss, p, mark);
            check(h, got.size() == 1 && got.getFirst().op() == BossFxPayload.STOP && got.getFirst().id() == fx[0].id(),
                    "the stop goes to the tracking player: " + got);
            fx[0].stop();
            CoreTests.eq(h, got.size(), sentTo(boss, p, mark).size(), "a second stop sends nothing");
        });
        h.runAfterDelay(55, () -> { // the 50-tick effect started on tick 2 has run out
            check(h, !fx[1].running(), "past its life");
            CoreTests.eq(h, List.of(), boss.runningFx(), "nothing left running");
            ServerPlayer q = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(q);
            CoreTests.eq(h, List.of(), sentTo(boss, q, mark), "no stopped or expired effect for a newcomer");
            h.getLevel().getServer().getPlayerList().remove(q);
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 60)
    public static void deathEndsTheEffects(GameTestHelper h) {
        CelestialBoss boss = boss(h);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        h.runAfterDelay(2, () -> {
            boss.startSeenByPlayer(p);
            Fx2.Handle fx = boss.fx(poolAt(boss, 400));
            int mark = boss.fxSent().size();
            boss.kill();
            check(h, !fx.running(), "ended with the death");
            CoreTests.eq(h, List.of(), boss.runningFx(), "none kept");
            List<BossFxPayload> got = sentTo(boss, p, mark);
            check(h, got.stream().anyMatch(m -> m.op() == BossFxPayload.CLEAR && m.entity() == boss.getId()), "a clear went out: " + got);
            // The death scene may start effects of its own
            Fx2.Handle death = boss.fx(poolAt(boss, 60));
            check(h, death.running(), "an effect during the death scene runs");
        });
        h.runAfterDelay(4, () -> {
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 60)
    public static void removalEndsTheEffects(GameTestHelper h) {
        CelestialBoss boss = boss(h);
        h.runAfterDelay(2, () -> {
            Fx2.Handle fx = boss.fx(poolAt(boss, 400));
            boss.discard();
            check(h, !fx.running(), "ended with its boss");
            CoreTests.eq(h, List.of(), boss.runningFx(), "none kept");
            CoreTests.eq(h, Fx2.Handle.NONE, boss.fx(poolAt(boss, 50)), "a removed boss starts nothing");
            h.succeed();
        });
    }

    /** Trap 11: a chunk unload never calls remove(); the boss that loads again starts without effects (nothing is saved). */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 60)
    public static void reloadedBossHasNoEffects(GameTestHelper h) {
        CelestialBoss boss = boss(h);
        h.runAfterDelay(2, () -> {
            boss.fx(poolAt(boss, 400));
            CompoundTag tag = new CompoundTag();
            boss.save(tag);
            boss.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            Entity back = net.minecraft.world.entity.EntityType.create(tag, h.getLevel()).orElseThrow();
            check(h, back instanceof CelestialBoss, "a boss again");
            CoreTests.eq(h, List.of(), ((CelestialBoss) back).runningFx(), "no effects on the reloaded boss");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the client's store

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void clientStoreEndsEffectsOnItsOwn(GameTestHelper h) {
        FxStore store = new FxStore();
        Spec s = Fx2.pool(Vec3.ZERO, 3, 50);
        store.accept(BossFxPayload.start(7, 1, s, 10), 100); // a late joiner: 10 ticks in
        CoreTests.eq(h, 90L, store.entries().getFirst().start, "started 10 ticks before it arrived");
        store.tick(140, id -> true);
        CoreTests.eq(h, 1, store.entries().size(), "runs to the end of its life");
        store.tick(141, id -> true);
        CoreTests.eq(h, 0, store.entries().size(), "gone after its life, with no stop sent (a chunk unload sends none)");
        // Its entity gone on this client
        store.accept(BossFxPayload.start(8, 1, s, 0), 200);
        for (int i = 0; i < FxStore.GONE_GRACE; i++) store.tick(200, id -> false); // frozen game: game time stands still
        CoreTests.eq(h, 1, store.entries().size(), "waits a moment for its entity");
        store.tick(200, id -> false);
        CoreTests.eq(h, 0, store.entries().size(), "dropped once its entity is gone");
        // A spec that cannot be drawn is ignored, a fixable one fixed
        store.accept(BossFxPayload.start(9, 1, Fx2.pool(Vec3.ZERO, Double.NaN, 50), 0), 300);
        store.accept(BossFxPayload.start(9, 2, Fx2.pool(Vec3.ZERO, 500, 50), 0), 300);
        CoreTests.eq(h, 1, store.entries().size(), "only the fixable one");
        CoreTests.eq(h, (float) Fx2.MAX_SIZE, store.entries().getFirst().spec.width(), "clamped");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void clientStoreStopsAndClears(GameTestHelper h) {
        FxStore store = new FxStore();
        Spec s = Fx2.pool(Vec3.ZERO, 3, 500);
        store.accept(BossFxPayload.start(7, 1, s, 0), 100);
        store.accept(BossFxPayload.start(7, 2, s, 0), 100);
        store.accept(BossFxPayload.start(5, 1, s, 0), 100);
        store.accept(BossFxPayload.start(7, 2, s, 4), 102); // sent again (a re-track): replaces, never doubles
        CoreTests.eq(h, 3, store.entries().size(), "three effects");
        store.accept(BossFxPayload.stop(7, 1), 110);
        FxStore.Entry stopped = store.entries().stream().filter(e -> e.entity == 7 && e.id == 1).findFirst().orElseThrow();
        CoreTests.eq(h, 1.0, stopped.fade(110), "starts fading when stopped");
        CoreTests.eq(h, 0.5, stopped.fade(113), "half faded");
        store.tick(110 + FxStore.FADE_TICKS, id -> true);
        CoreTests.eq(h, 2, store.entries().size(), "the stopped one is gone once faded");
        store.accept(BossFxPayload.clear(7), 120);
        store.tick(120 + FxStore.FADE_TICKS, id -> true);
        CoreTests.eq(h, 1, store.entries().size(), "a clear ends only that boss's effects");
        CoreTests.eq(h, 5, store.entries().getFirst().entity, "the other boss's stays");
        h.succeed();
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }
}
