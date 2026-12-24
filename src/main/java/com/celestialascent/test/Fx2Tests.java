package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossFx;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.core.FxClock;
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
        CoreTests.eq(h, 20.0, Fx2Hits.waveLength(s), "path length");
        for (double t = 0; t <= 40; t += 0.25) {
            check(h, Math.abs(Fx2Hits.waveFront(s, t) - t / 2) < EPS, "front at t=" + t + ": " + Fx2Hits.waveFront(s, t));
            Vec3 p = Fx2Hits.waveFrontPoint(s, t), want = new Vec3(10 + 16 * t / 40, 64, 20 + 12 * t / 40);
            check(h, p.distanceTo(want) < EPS, "front point at t=" + t + ": " + p + " instead of " + want);
        }
        CoreTests.eq(h, 20.0, Fx2Hits.waveFront(s, 50), "the front stays at the end while the wave breaks");
        CoreTests.eq(h, 0.0, Fx2Hits.waveFront(s, -3), "nothing before the start");
        CoreTests.eq(h, 40 + Fx2Hits.WAVE_BREAK, s.life(), "life: travel plus the break");
        // The band a hit front checks: around the front, as wide as the wave
        var band = Fx2Hits.waveBand(s, 20, 0.8);
        Vec3 mid = Fx2Hits.waveFrontPoint(s, 20);
        check(h, band.contains(mid), "the band holds the front");
        check(h, !band.contains(Fx2Hits.waveFrontPoint(s, 26)), "the band ends ahead of the front");
        h.succeed();
    }

    /** The drawn wave's foot (its face at the ground, in the middle of its width) is the hit front, every frame. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveFootIsTheHitFront(GameTestHelper h) {
        double[] out = new double[Fx2Shapes.OUT];
        for (Spec s : List.of(wave(), wave().gaps(0xFF00FFFF), Fx2.wave(new Vec3(0, 70, 0), new Vec3(-9, 66, 3), 2, 6, 17).seed(9))) {
            for (double t = 0; t <= s.ticks(); t += 0.25) {
                Fx2Shapes.surface(s, Fx2Shapes.WAVE_FACE, t, 0.5, 0, out);
                Vec3 foot = new Vec3(out[0], out[1], out[2]), front = Fx2Hits.waveFrontPoint(s, t);
                check(h, foot.distanceTo(front) < 1e-4, "foot at t=" + t + " is " + foot + ", front " + front);
            }
        }
        h.succeed();
    }

    /**
     * The danger lines stay where they were when the effects only changed their looks (golden values from the shapes as
     * of FX-1b): a wave's front, its point and the band a hit checks, the drawn foot all along its crest; a wall's height;
     * a pool's and a ring pool's radii; a whirlpool's and a funnel's radius; a {@code SPREAD} ring pool's and dome's
     * (constant speed, the ring's band trailing its edge) and their fade; a jet's hit ({@code tubeHits}, Tide stage c).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void hitFrontsAreUnchanged(GameTestHelper h) {
        double[] out = new double[Fx2Shapes.OUT];
        // the wave: a 15-block path (-9 x, +12 z, 4 down) in 17 ticks, two blocks to each side
        Spec w = Fx2.wave(new Vec3(0.5, 70, -3), new Vec3(-8.5, 66, 9), 2, 6, 17).seed(9);
        double[][] fronts = {{0, 0}, {4.25, 3.75}, {8.5, 7.5}, {12.75, 11.25}, {17, 15}, {30, 15}};
        for (double[] f : fronts) {
            close(h, f[1], Fx2Hits.waveFront(w, f[0]), "wave front at t=" + f[0]);
            double k = f[1] / 15;
            Vec3 want = new Vec3(0.5 - 9 * k, 70 - 4 * k, -3 + 12 * k);
            check(h, Fx2Hits.waveFrontPoint(w, f[0]).distanceTo(want) < 1e-9, "wave front point at t=" + f[0]);
            for (double u = 0; u <= 1.0001; u += 0.125) { // the drawn foot lies on the front line, all along the crest
                Fx2Shapes.surface(w, Fx2Shapes.WAVE_FACE, f[0], u, 0, out);
                Vec3 foot = want.add(-0.8 * (2 * u - 1) * 2, 0, -0.6 * (2 * u - 1) * 2);
                check(h, new Vec3(out[0], out[1], out[2]).distanceTo(foot) < 1e-6, "the foot at t=" + f[0] + ", u=" + u + ": "
                        + new Vec3(out[0], out[1], out[2]) + " instead of " + foot);
            }
        }
        Vec3 p = new Vec3(-4, 68, 3), d = new Vec3(-0.6, 0, 0.8), r = new Vec3(-0.8, 0, -0.6);
        var band = Fx2Hits.waveBand(w, 8.5, 0.9);
        check(h, band.contains(p.add(d.scale(0.85))) && band.contains(p.add(d.scale(-0.85))), "the band reaches 0.9 each way");
        check(h, !band.contains(p.add(d.scale(0.97))) && !band.contains(p.add(d.scale(-0.97))), "and no further");
        check(h, band.contains(p.add(r.scale(1.97))) && band.contains(p.add(r.scale(-1.97))), "the band is the wave's width");
        check(h, !band.contains(p.add(r.scale(2.05))) && !band.contains(p.add(r.scale(-2.05))), "and no wider");
        // the wall: 60 ticks (rise 8, fall 10) and 20 ticks (rise 4, fall 5)
        Spec wall = Fx2.wall(new Vec3(0, 64, 0), new Vec3(10, 64, 0), 4.5, 60);
        double[][] walls = {{0, 0}, {2, 0.703125}, {4, 2.25}, {8, 4.5}, {30, 4.5}, {52, 4.032}, {55, 2.25}, {60, 0}};
        for (double[] f : walls) close(h, f[1], Fx2Hits.wallHeight(wall, f[0]), "wall height at t=" + f[0]);
        Spec wall2 = Fx2.wall(new Vec3(0, 64, 0), new Vec3(0, 64, 6), 9, 20);
        double[][] walls2 = {{1, 1.40625}, {10, 9}, {17, 5.832}};
        for (double[] f : walls2) close(h, f[1], Fx2Hits.wallHeight(wall2, f[0]), "short wall height at t=" + f[0]);
        // the pool: 100 ticks (spreads over 20, shrinks over 20), a ring of 2; and 40 ticks (12, 10)
        Spec pool = Fx2.pool(new Vec3(0, 64, 0), 5, 100).inner(2);
        double[][] pools = {{0, 0, 0}, {5, 2.1875, 0.875}, {10, 3.75, 1.5}, {50, 5, 2}, {90, 3.375, 1.35}, {95, 2.2578125, 0.903125}};
        for (double[] f : pools) {
            close(h, f[1], Fx2Hits.poolRadius(pool, f[0]), "pool radius at t=" + f[0]);
            close(h, f[2], Fx2Hits.poolInner(pool, f[0]), "ring pool's hole at t=" + f[0]);
        }
        Spec pool2 = Fx2.pool(new Vec3(0, 64, 0), 8, 40).material(Fx2.Material.LAVA);
        close(h, 6, Fx2Hits.poolRadius(pool2, 6), "lava pool radius while it spreads");
        close(h, 5.4, Fx2Hits.poolRadius(pool2, 35), "lava pool radius while it shrinks");
        // the whirlpool (opens over 12 ticks) and a funnel
        Spec whirl = Fx2.whirlpool(new Vec3(0, 64, 0), 6, 120);
        double[][] whirls = {{0, 0, 0}, {6, 3, 0.5}, {60, 6, 1}, {114, 3, 0.5}, {120, 0, 0}};
        for (double[] f : whirls) {
            close(h, f[1], Fx2Hits.funnelRadius(whirl, f[0], 1), "whirlpool radius at t=" + f[0]);
            close(h, f[2], Fx2Hits.funnelRadius(whirl, f[0], 0), "whirlpool eye at t=" + f[0]);
        }
        Spec funnel = Fx2.funnel(new Vec3(0, 64, 0), 6, 8, 80);
        close(h, 6, Fx2Hits.funnelRadius(funnel, 40, 1), "funnel top radius");
        close(h, 1.2 + 4.8 * Math.pow(0.5, 1.6), Fx2Hits.funnelRadius(funnel, 40, 0.5), "funnel radius half way up");
        // the jet's hit (Fx2Hits.tubeHits, Tide stage c): a 20-block jet over 40 ticks (its head lands in 8, its tail from
        // 32), 0.4 widening to 0.8, the box of a standing player; the drawn radius plus a margin
        Spec jet = Fx2.tube(new Vec3(0, 64, 0), new Vec3(0, 64, 20), 0.4, 40).inner(0.8).seed(5);
        close(h, 8, Fx2Hits.tubeExtendTicks(jet), "the jet's head lands in 8 ticks");
        check(h, Fx2Hits.tubeHits(jet, 4, jetBox(0, 63.5, 5), 0) && !Fx2Hits.tubeHits(jet, 4, jetBox(0, 63.5, 15), 1.8),
                "at t 4 its head is halfway: near hit, far not");
        check(h, Fx2Hits.tubeHits(jet, 8, jetBox(0, 63.5, 19.5), 0), "at t 8 its head has landed: its end is hit");
        check(h, !Fx2Hits.tubeHits(jet, 0, jetBox(0, 63.5, 5), 1.8), "nothing before it leaves");
        // at z 10 the pieces' drawn radii come to 0.65 (f 0.5 to 0.625): with a margin of 1 it reaches 1.65 from the axis
        check(h, Fx2Hits.tubeHits(jet, 20, jetBox(1.85, 63.5, 10), 1) && !Fx2Hits.tubeHits(jet, 20, jetBox(2.0, 63.5, 10), 1),
                "the drawn radius plus the margin: 1.85 aside hit, 2.0 not");
        check(h, Fx2Hits.tubeHits(jet, 20, jetBox(0.85, 63.5, 10), 0) && !Fx2Hits.tubeHits(jet, 20, jetBox(1.0, 63.5, 10), 0),
                "the drawn water alone: 0.85 aside hit, 1.0 not");
        check(h, !Fx2Hits.tubeHits(jet, 37, jetBox(0, 63.5, 5), 0) && Fx2Hits.tubeHits(jet, 37, jetBox(0, 63.5, 15), 0),
                "at t 37 its tail has passed the near box");
        check(h, !Fx2Hits.tubeHits(jet, 40, jetBox(0, 63.5, 19.5), 1.8), "nothing once it is gone");
        Spec arc = Fx2.tube(new Vec3(0, 64, 0), new Vec3(0, 64, 20), 0.4, 40).height(4).seed(5);
        check(h, Fx2Hits.tubeHits(arc, 20, jetBox(0, 67.5, 10), 0.3), "an arcing jet: its arc's top is hit");
        check(h, !Fx2Hits.tubeHits(arc, 20, jetBox(0, 63, 10), 0.3), "not its chord under it");
        // SPREAD: a ring pool racing out at constant speed (20 blocks in 10 ticks, its band 2 trailing the edge), a dome
        // growing the same way (8 in 8), fading over its last eighth (2 to 5 ticks)
        // (each with two fixed seeds as the framework sends them, never 0: the seed must not move these hits)
        for (long seed : new long[]{0x51A75L, 0x7E11E5L}) {
            Spec ring = Fx2.pool(new Vec3(0, 64, 0), 20, 10).inner(18).with(Fx2.SPREAD).seed(seed);
            double[][] rings = {{0, 0, 0}, {0.5, 1, 0}, {2.5, 5, 3}, {5, 10, 8}, {10, 20, 18}, {15, 20, 18}};
            for (double[] f : rings) {
                close(h, f[1], Fx2Hits.poolRadius(ring, f[0]), "spreading ring's edge at t=" + f[0] + ", seed " + seed);
                close(h, f[2], Fx2Hits.poolInner(ring, f[0]), "spreading ring's inner edge at t=" + f[0] + ", seed " + seed);
            }
            close(h, 0, Fx2Hits.poolInner(Fx2.pool(new Vec3(0, 64, 0), 20, 10).with(Fx2.SPREAD).seed(seed), 5), "a spreading plain pool has no hole");
            Spec shell = Fx2.dome(new Vec3(0, 64, 0), 8, 8).height(4).with(Fx2.SPREAD).seed(seed);
            double[][] shells = {{0, 0, 0}, {2, 0.25, 0}, {4, 0.5, 0}, {6, 0.75, 0}, {7, 0.875, 0.5}, {8, 1, 1}, {9, 1, 1}};
            for (double[] f : shells) {
                close(h, f[1], Fx2Hits.domeScale(shell, f[0]), "spreading dome's size at t=" + f[0] + ", seed " + seed);
                close(h, f[2], Fx2Hits.domePop(shell, f[0]), "spreading dome's fade at t=" + f[0] + ", seed " + seed);
            }
        }
        Spec longShell = Fx2.dome(new Vec3(0, 64, 0), 8, 40).with(Fx2.SPREAD).seed(0x51A75L); // fades over 4.8 ticks
        close(h, 0, Fx2Hits.domePop(longShell, 35.2), "a long spreading dome's fade starts 4.8 ticks before its end");
        close(h, 0.5, Fx2Hits.domePop(longShell, 37.6), "half way through it");
        h.succeed();
    }

    /** A standing player's box (0.6 wide, 1.8 high) with its feet at (x, y, z). */
    private static AABB jetBox(double x, double y, double z) {
        return new AABB(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3);
    }

    /**
     * The rest of the hit side ({@link Fx2Hits}) pinned the same way, golden values from the formulas as of FX-1c: a
     * jet's head, tail and path over its whole life, a dome's size, a funnel's spin, a wave's nominal height and where its
     * crest breaks when, a bolt's strokes and brightness, and the lanes of a wave with gaps.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void hitTimingsAreUnchanged(GameTestHelper h) {
        // the jet: 40 ticks, its head out over 8, its tail after 32; and a 6-tick one (2 each)
        Spec tube = Fx2.tube(new Vec3(0, 70, 0), new Vec3(12, 64, 0), 0.8, 40).height(2);
        double[][] tubes = {{0, 0, 0}, {2, 0.25, 0}, {4, 0.5, 0}, {8, 1, 0}, {20, 1, 0}, {32, 1, 0}, {36, 1, 0.5}, {40, 1, 1}, {44, 1, 1}};
        for (double[] f : tubes) {
            close(h, f[1], Fx2Hits.tubeHead(tube, f[0]), "jet head at t=" + f[0]);
            close(h, f[2], Fx2Hits.tubeTail(tube, f[0]), "jet tail at t=" + f[0]);
        }
        double[][] path = {{0, 0, 70}, {0.25, 3, 70}, {0.5, 6, 69}, {0.75, 9, 67}, {1, 12, 64}};
        double[] xyz = new double[3];
        for (double[] f : path) {
            check(h, Fx2Hits.tubePoint(tube, f[0]).distanceTo(new Vec3(f[1], f[2], 0)) < 1e-9, "jet path at f=" + f[0]);
            Fx2Hits.tubePoint(tube, f[0], xyz);
            check(h, new Vec3(xyz[0], xyz[1], xyz[2]).distanceTo(new Vec3(f[1], f[2], 0)) < 1e-9, "jet path (no vector) at f=" + f[0]);
        }
        Spec jab = Fx2.tube(new Vec3(0, 70, 0), new Vec3(4, 70, 0), 0.5, 6);
        double[][] jabs = {{1, 0.5, 0}, {2, 1, 0}, {4, 1, 0}, {5, 1, 0.5}, {6, 1, 1}};
        for (double[] f : jabs) {
            close(h, f[1], Fx2Hits.tubeHead(jab, f[0]), "short jet head at t=" + f[0]);
            close(h, f[2], Fx2Hits.tubeTail(jab, f[0]), "short jet tail at t=" + f[0]);
        }
        // the dome: 60 ticks (grows over 8, pops over 6) and 12 (3, 2)
        Spec dome = Fx2.dome(new Vec3(0, 64, 0), 3, 60), quick = Fx2.dome(new Vec3(0, 64, 0), 3, 12);
        double[][] domes = {{0, 0}, {2, 0.6108286886298778}, {4, 0.945}, {8, 1}, {30, 1}, {55, 1.008888888888889}, {57, 1.06}, {60, 1.12}};
        for (double[] f : domes) close(h, f[1], Fx2Hits.domeScale(dome, f[0]), "dome size at t=" + f[0]);
        double[][] quicks = {{0, 0}, {1.5, 0.945}, {3, 1}, {10, 1}, {12, 1.12}};
        for (double[] f : quicks) close(h, f[1], Fx2Hits.domeScale(quick, f[0]), "quick dome size at t=" + f[0]);
        // a funnel's spin: faster the narrower, 0.05 to 0.35 radians a tick
        double[][] spins = {{0.3, 0.35}, {3, 0.35}, {6, 0.25}, {40, 0.05}};
        for (double[] f : spins) close(h, 10 * f[1], Fx2Hits.funnelSpin(Fx2.funnel(new Vec3(0, 64, 0), f[0], 5, 80), 10), "funnel spin, radius " + f[0]);
        // the wave (17 ticks, 6 high): its nominal height rises over 5.1 ticks and falls with the break
        Spec w = Fx2.wave(new Vec3(0.5, 70, -3), new Vec3(-8.5, 66, 9), 2, 6, 17).seed(9);
        double[][] heights = {{0, 0}, {2, 2.0444625370332687}, {5.1, 6}, {10, 6}, {17, 6}, {22, 5.7421875}, {30, 1.8984375}, {37, 0}};
        for (double[] f : heights) close(h, f[1], Fx2Hits.waveHeight(w, f[0]), "wave height at t=" + f[0]);
        CoreTests.eq(h, 37, Fx2Hits.life(w), "a wave's life: travel and break");
        // where its crest breaks when (water peels from its origin; seed 9's origin is near the middle, 1's near an end)
        Object[][] peels = {{w, 0.4100501208732983, new double[]{18.87712232322649, 16.57184174241987, 15.925438838386754, 18.230719419193377, 20.536}},
                {Fx2.wave(new Vec3(0, 64, 0), new Vec3(0, 64, 24), 8, 4, 30).seed(1), 0.9,
                        new double[]{36.24, 33.57333333333333, 30.906666666666666, 28.240000000000002, 27.706666666666667}}};
        for (Object[] pe : peels) {
            Spec s = (Spec) pe[0];
            close(h, (double) pe[1], Fx2Hits.wavePeelOrigin(s), "peel origin, seed " + s.seed());
            double[] at = (double[]) pe[2];
            for (int i = 0; i < at.length; i++) close(h, at[i], Fx2Hits.waveBreakStart(s, i / 4.0), "break start, seed " + s.seed() + ", u=" + i / 4.0);
        }
        // a bolt (8 ticks, seed 77: 3 flashes) and an arc
        Spec bolt = Fx2.bolt(new Vec3(0, 90, 0), new Vec3(0, 64, 0), 8).seed(77);
        double[][] flashes = {{0, 0, 1}, {1, 0, 1}, {2, 0, 0.33287108369807955}, {3, 1, 1}, {4, 1, 0.42504698826075404},
                {5, 2, 0.925925925925926}, {6, 2, 0.31641656995170697}, {7, 2, 0.03407603505701155}, {8, 2, 0}};
        for (double[] f : flashes) {
            CoreTests.eq(h, (int) f[1], Fx2Hits.boltStrike(bolt, f[0]), "bolt stroke at t=" + f[0]);
            close(h, f[2], Fx2Hits.boltBrightness(bolt, f[0]), "bolt brightness at t=" + f[0]);
        }
        CoreTests.eq(h, 3, Fx2Hits.boltStrike(Fx2.arc(new Vec3(0, 65, 0), new Vec3(4, 65, 0), 20), 7.5), "an arc's stroke every 2 ticks");
        // the lanes of a wave with gaps, by lane and by world position (across: 0 left, 1 right, seen along its travel)
        Spec gappy = Fx2.wave(new Vec3(0, 64, 0), new Vec3(0, 64, 20), 4, 3, 20).gaps(~(0b1111 << 8)); // lanes 8 to 11 empty
        for (int lane = 0; lane < Fx2.LANES; lane++) {
            boolean filled = lane < 8 || lane > 11;
            double a = (lane + 0.5) / Fx2.LANES;
            CoreTests.eq(h, filled, Fx2Hits.covers(gappy, a), "lane " + lane);
            // travelling +z, its right is -x: across a maps to x = 4 - 8a
            Vec3 pos = new Vec3(4 - 8 * a, 64, 7.5);
            close(h, a, Fx2Hits.across(gappy, pos), "across at lane " + lane);
            close(h, 7.5, Fx2Hits.along(gappy, pos), "along at lane " + lane);
            CoreTests.eq(h, filled, Fx2Hits.covers(gappy, pos), "lane " + lane + " by position");
        }
        check(h, !Fx2Hits.covers(gappy, new Vec3(4.2, 64, 7.5)) && !Fx2Hits.covers(gappy, new Vec3(-4.2, 64, 7.5)), "nothing beside it");
        Spec wall = Fx2.wall(new Vec3(0, 64, 0), new Vec3(8, 64, 0), 4, 40).gaps(~1); // lane 0 (the first quarter block) empty
        close(h, 0.5, Fx2Hits.across(wall, new Vec3(4, 64, 1)), "a wall's lanes run along it");
        check(h, !Fx2Hits.covers(wall, new Vec3(0.1, 64, 0)) && Fx2Hits.covers(wall, new Vec3(0.3, 64, 0)), "a wall's gap by position");
        h.succeed();
    }

    /**
     * The documented hit pattern ({@link Fx2Hits#waveSweep} between the last tick and this one, each target struck
     * once) reaches every point of the path exactly once at any speed; bands at whole ticks miss points of a fast wave.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveSweepHitsEveryPointOnce(GameTestHelper h) {
        for (double speed = 0.5; speed <= 4.0001; speed += 0.25) {
            int ticks = 10;
            double len = speed * ticks;
            Spec s = Fx2.wave(new Vec3(3.5, 64, -2), new Vec3(3.5 + len * 0.6, 64, -2 + len * 0.8), 3, 3, ticks).seed(3);
            Vec3 d = new Vec3(0.6, 0, 0.8), r = new Vec3(-0.8, 0, 0.6);
            for (double x = 0; x <= len; x += 0.05) {
                for (double side : new double[]{-2.9, 0, 2.9}) {
                    Vec3 p = s.from().add(d.scale(x)).add(r.scale(side)).add(0, 1, 0);
                    int hits = 0, inSweeps = 0;
                    boolean struck = false;
                    for (int k = 1; k <= ticks; k++) {
                        if (!Fx2Hits.waveSweep(s, k - 1, k, 0.9).contains(p)) continue;
                        inSweeps++;
                        if (!struck) {
                            struck = true;
                            hits++;
                        }
                    }
                    if (hits != 1) {
                        h.fail("speed " + speed + ": the point " + x + " along, " + side + " across is hit " + hits + " times (in "
                                + inSweeps + " sweeps)");
                        return;
                    }
                }
            }
            if (speed > 1.8) { // the old pattern, a band at each whole tick, misses some point of this path
                boolean missed = false;
                for (double x = 0; x <= len && !missed; x += 0.05) {
                    Vec3 p = s.from().add(d.scale(x));
                    boolean any = false;
                    for (int k = 1; k <= ticks && !any; k++) any = Fx2Hits.waveBand(s, k, 0.9).contains(p);
                    missed = !any;
                }
                check(h, missed, "at " + speed + " blocks a tick the bands alone leave gaps");
            }
        }
        h.succeed();
    }

    /** {@link Fx2Hits#waveEnvelope} is a true bound of the drawn wave (body, face and foam), every moment of its life. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void waveEnvelopeBoundsTheDrawnWave(GameTestHelper h) {
        double[] out = new double[Fx2Shapes.OUT];
        Vec3 o = new Vec3(10.5, 64, 3);
        List<Spec> specs = new ArrayList<>();
        for (long seed = 1; seed <= 12; seed++) {
            specs.add(Fx2.wave(o, o.add(0, 0, 20), 2 + seed, 1 + seed * 0.7, 10 + (int) seed * 3).seed(seed));
            specs.add(Fx2.wave(o, o.add(15, 2, 4), 3 + seed * 0.5, 2 + seed * 0.4, 30).material(Fx2.Material.LAVA).seed(seed));
        }
        specs.add(Fx2.wave(o, o.add(-9, -4, 12), 2, 6, 17).seed(9));
        double worst = 0;
        for (Spec s : specs) {
            for (double t = 0; t <= s.life() + 1; t += 0.5) {
                double ground = Fx2Hits.waveFrontPoint(s, t).y, env = Fx2Hits.waveEnvelope(s, t);
                for (int part = 0; part < Fx2Shapes.parts(s); part++) {
                    for (int i = 0; i <= 24; i++) {
                        for (int j = 0; j <= 24; j++) {
                            Fx2Shapes.surface(s, part, t, i / 24.0, j / 24.0, out);
                            double up = out[1] - ground;
                            worst = Math.max(worst, up / Math.max(1e-9, s.height()));
                            if (up > env) {
                                h.fail(s.material() + " wave, part " + part + " at t=" + t + ": " + up + " above its ground, envelope " + env);
                                return;
                            }
                        }
                    }
                }
            }
        }
        check(h, worst > 1.05, "the drawn crest does stand over its nominal height (so waveHeight is no bound): " + worst);
        h.succeed();
    }

    private static void close(GameTestHelper h, double want, double got, String what) {
        check(h, Math.abs(want - got) < 1e-6, what + ": " + got + " instead of " + want);
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveRisesCurlsBreaksAndDrains(GameTestHelper h) {
        Spec s = wave();
        CoreTests.eq(h, 0.0, Fx2Hits.waveHeight(s, 0), "flat at its start");
        check(h, Fx2Hits.waveHeight(s, 20) > 0.99 * s.height(), "full height on its way: " + Fx2Hits.waveHeight(s, 20));
        double last = -1;
        for (double t = 0; t <= 40; t += 1) {
            double c = Fx2Hits.waveCurl(s, t);
            check(h, c >= last, "the curl only grows: " + c + " after " + last + " at t=" + t);
            last = c;
        }
        check(h, Fx2Hits.waveCurl(s, 2) < 0.05 && Fx2Hits.waveCurl(s, 40) > 0.99, "curls toward its end");
        CoreTests.eq(h, 0.0, Fx2Hits.waveBreak(s, 40), "not broken while it travels");
        CoreTests.eq(h, 1.0, Fx2Hits.waveBreak(s, s.life()), "broken at its end");
        check(h, Fx2Hits.waveHeight(s, s.life()) < EPS, "fallen at its end");
        // Its body drains away; the foam peaks while it breaks
        double[] out = new double[Fx2Shapes.OUT];
        Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, s.life(), 0.5, 0.5, out);
        check(h, out[Fx2Shapes.BODY] < EPS, "the body is gone at its end: " + out[Fx2Shapes.BODY]);
        double travelFoam = foam(s, 20), breakFoam = foam(s, 40 + 0.2 * Fx2Hits.WAVE_BREAK), endFoam = foam(s, s.life());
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
        Vec3 foot = Fx2Hits.waveFrontPoint(s, tc);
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
            double origin = Fx2Hits.wavePeelOrigin(s);
            double first = Double.MAX_VALUE, last = -Double.MAX_VALUE;
            for (double u = 0; u <= 1; u += 0.05) {
                double b = Fx2Hits.waveBreakStart(s, u);
                first = Math.min(first, b);
                last = Math.max(last, b);
            }
            check(h, last - first >= 8 && last - first <= 12, "it peels over 8 to 12 ticks (seed " + seed + "): " + (last - first));
            check(h, Fx2Hits.waveBreakStart(s, origin) <= first + 1e-6, "earliest at its origin " + origin);
            check(h, last <= s.ticks() + Fx2Hits.WAVE_BREAK - 10, "the last part still has time to break and drain: " + last);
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
            CoreTests.eq(h, !gap, Fx2Hits.covers(s, u), "lane " + lane + " covered");
            double height = 0, body = 0;
            for (int j = 0; j <= 16; j++) { // the crest: the highest point of the body in this lane
                Fx2Shapes.surface(s, Fx2Shapes.WAVE_BODY, 20, u, j / 16.0, out);
                height = Math.max(height, out[1] - Fx2Hits.waveFrontPoint(s, 20).y);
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
        CoreTests.eq(h, 0.0, Fx2Hits.funnelScale(s, 0), "closed at its start");
        check(h, Math.abs(Fx2Hits.funnelRadius(s, 40, 1) - 6) < 1e-5, "top radius while it stands: " + Fx2Hits.funnelRadius(s, 40, 1));
        check(h, Math.abs(Fx2Hits.funnelRadius(s, 40, 0) - 1.2) < 1e-5, "bottom radius a fifth: " + Fx2Hits.funnelRadius(s, 40, 0));
        check(h, Fx2Hits.funnelRadius(s, 40, 0.5) < Fx2Hits.funnelRadius(s, 40, 1), "narrower lower down");
        check(h, Fx2Hits.funnelScale(s, 80) < EPS, "closed at its end");
        check(h, Fx2Hits.funnelSpin(s, 10) > 0, "clockwise seen from above by default");
        check(h, Fx2Hits.funnelSpin(s.with(Fx2.COUNTER_CLOCKWISE), 10) < 0, "counter-clockwise on request");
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
            double phase = Math.cos(arms * (a - Fx2Hits.funnelSpin(s, t) * 1.5) + 1.3 * Math.pow(0.55, 1.35));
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
        CoreTests.eq(h, 0.0, Fx2Hits.tubeHead(s, 0), "no jet yet");
        CoreTests.eq(h, 1.0, Fx2Hits.tubeHead(s, 8), "the head arrives after its extend ticks");
        CoreTests.eq(h, 0.0, Fx2Hits.tubeTail(s, 31), "the tail waits");
        CoreTests.eq(h, 1.0, Fx2Hits.tubeTail(s, 40), "the tail arrives at the end");
        Vec3 mid = Fx2Hits.tubePoint(s, 0.5);
        check(h, mid.distanceTo(new Vec3(6, 69, 0)) < EPS, "its middle lifted by the arc: " + mid);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void poolSpreadsAndShrinks(GameTestHelper h) {
        Spec s = Fx2.pool(new Vec3(0, 64, 0), 5, 100).inner(2);
        CoreTests.eq(h, 0.0, Fx2Hits.poolRadius(s, 0), "nothing at its start");
        CoreTests.eq(h, 5.0, Fx2Hits.poolRadius(s, 50), "full while it holds");
        CoreTests.eq(h, 2.0, Fx2Hits.poolInner(s, 50), "its ring's hole");
        check(h, Math.abs(Fx2Hits.poolRadius(s, 100) - 5 * 0.35) < EPS, "shrunk to a third at its end");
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
                    for (float[] line : Fx2Shapes.bolt(s, strike, depth, 4)) { // relative to from
                        for (int k = 0; k < line.length; k += 3) {
                            double x = s.from().x + line[k], y = s.from().y + line[k + 1], z = s.from().z + line[k + 2];
                            check(h, box.contains(x, y, z), s.kind() + " point " + x + "," + y + "," + z + " outside " + box);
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
        check(h, main[0] == 0 && main[1] == 0 && main[main.length - 2] == (float) (ground.y - sky.y), "from the sky to the strike (relative)");
        // far from the origin the lines are the same (relative to from: no float jitter at 20 million blocks)
        Vec3 far = new Vec3(2.0E7, 0, -2.0E7);
        float[][] there = Fx2Shapes.bolt(Fx2.bolt(sky.add(far), ground.add(far), 6).seed(777), 0, 5, 4);
        check(h, Arrays.deepEquals(Fx2Shapes.bolt(a, 0, 5, 4), there), "the same bolt 20 million blocks out");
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
            check(h, Fx2Hits.boltBrightness(s, 0) > 0.99, "bright on its first tick (seed " + seed + ")");
            CoreTests.eq(h, 0.0, Fx2Hits.boltBrightness(s, 8), "dark at its end (seed " + seed + ")");
            check(h, Fx2Hits.boltStrike(s, 7.9) >= Fx2Hits.boltStrike(s, 0), "strokes only count up");
        }
        Spec arc = Fx2.arc(new Vec3(0, 65, 0), new Vec3(5, 66, 1), 20).seed(3);
        CoreTests.eq(h, 0, Fx2Shapes.boltBranches(arc), "an arc has no branches");
        CoreTests.eq(h, 1, Fx2Shapes.bolt(arc, 0, 4, 4).length, "only its channel");
        CoreTests.eq(h, 2, Fx2Hits.boltStrike(arc, 5), "it re-forms every 2 ticks");
        check(h, !Arrays.equals(Fx2Shapes.bolt(arc, 0, 4, 4)[0], Fx2Shapes.bolt(arc, 1, 4, 4)[0]), "a new path each time");
        h.succeed();
    }

    /** Whether the wave hits the position in any tick of its life (the recipe: each tick checks the tick just gone). */
    private static boolean struck(Spec s, Vec3 pos) {
        for (int k = 1; k <= Fx2Hits.life(s); k++) if (Fx2Hits.waveHits(s, k - 1, k, pos)) return true;
        return false;
    }

    /**
     * {@link Fx2Hits#waveHits}: the vertical reach is the drawn crest at the lane. A player on a 3-block pillar in the
     * path is hit by a 5-block wave (the zone's own check stops 2.5 blocks up and missed them) and not by a 2-block one;
     * one standing a block above the crest is not hit; nobody beside the wave or in a gap lane is. Golden values pin the
     * crest top.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void waveHitsFollowTheDrawnCrest(GameTestHelper h) {
        Vec3 from = new Vec3(0, 64, 0), to = new Vec3(0, 64, 24);
        Spec tall = Fx2.wave(from, to, 5, 5, 30).seed(321), low = Fx2.wave(from, to, 5, 2, 30).seed(321);
        Vec3 ground = new Vec3(0.3, 64, 12), pillar = new Vec3(0.3, 67, 12);
        check(h, struck(tall, ground) && struck(low, ground), "both hit a player on the ground");
        check(h, struck(tall, pillar), "the 5-block wave hits the player on the 3-block pillar");
        check(h, !struck(low, pillar), "the 2-block wave rolls past under them");
        boolean zone = false;
        for (int k = 1; k <= 30; k++) zone |= Fx2Hits.waveSweep(tall, k - 1, k, Fx2Hits.WAVE_SWEEP_DEPTH).contains(pillar);
        check(h, !zone, "a zone's own check (2.5 blocks up) never reached the pillar: the reason for waveHits");
        // a block above the crest where the front passes the pillar: not hit
        double top = 0;
        for (int k = 13; k <= 17; k++) top = Math.max(top, Fx2Shapes.waveCrestTop(tall, k, Fx2Hits.across(tall, pillar)));
        Vec3 above = new Vec3(0.3, 64 + top + 1, 12), just = new Vec3(0.3, 64 + top - 0.2, 12);
        check(h, !struck(tall, above), "a block above the crest (" + top + ") is not hit");
        check(h, struck(tall, just), "just under the crest is hit");
        check(h, !struck(tall, new Vec3(6.5, 64, 12)), "beside the wave is not hit");
        Spec gappy = tall.gaps(0xFFFF00FF); // lanes 8 to 15 dry: across 0.25 to 0.5, x from 2.5 to 0 (the left seen along +z is +x)
        check(h, !struck(gappy, new Vec3(1.2, 64, 12)) && struck(gappy, new Vec3(-1.2, 64, 12)), "a gap lane is dry");
        check(h, !struck(tall, new Vec3(0.3, 60.5, 12)), "3.5 below the ground is not hit");
        // golden: the crest top at the middle lane while it travels and breaks
        double[] ts = {5, 15, 25, 30, 38}; // swelling, standing, curled, arriving, breaking
        double[] want = {0.6046605086142396, 4.58602521929012, 4.873734659899077, 4.921281061696298, 2.665423915891055};
        for (int i = 0; i < ts.length; i++) close(h, want[i], Fx2Shapes.waveCrestTop(tall, ts[i], 0.5), "the crest top at t=" + ts[i]);
        h.succeed();
    }

    /**
     * {@link Fx2Hits#waveSweepBox} holds everything {@link Fx2Hits#waveHits} can hit: on waves in every direction, size,
     * slope and speed, for every tick of their life, positions sampled in and around the box that the wave hits always
     * put a player standing there (0.6 wide, 1.8 high) inside the box, so looking for entities in it never misses one.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void waveSweepBoxHoldsEveryHit(GameTestHelper h) {
        java.util.Random r = new java.util.Random(7);
        int[] next = {0}, hits = {0};
        h.onEachTick(() -> { // ten waves a tick (the watchdog)
            for (int n = 0; n < 10 && next[0] < 60; n++) {
                int w = next[0]++;
                Vec3 from = new Vec3(r.nextDouble() * 40 - 20, 64 + r.nextDouble() * 6, r.nextDouble() * 40 - 20);
                double ang = r.nextDouble() * Math.PI * 2, len = 6 + r.nextDouble() * 30;
                Vec3 to = from.add(Math.cos(ang) * len, r.nextDouble() * 8 - 4, Math.sin(ang) * len);
                Spec s = Fx2.wave(from, to, 1 + r.nextDouble() * 10, 1 + r.nextDouble() * 7, 10 + r.nextInt(50)).seed(w + 1);
                for (int k = 1; k <= Fx2Hits.life(s); k++) {
                    AABB box = Fx2Hits.waveSweepBox(s, k - 1, k);
                    for (int i = 0; i < 120; i++) {
                        Vec3 p = new Vec3(box.minX - 3 + r.nextDouble() * (box.getXsize() + 6), box.minY - 3 + r.nextDouble() * (box.getYsize() + 6),
                                box.minZ - 3 + r.nextDouble() * (box.getZsize() + 6));
                        if (!Fx2Hits.waveHits(s, k - 1, k, p)) continue;
                        hits[0]++;
                        AABB player = new AABB(p.x - 0.3, p.y, p.z - 0.3, p.x + 0.3, p.y + 1.8, p.z + 0.3);
                        if (!player.intersects(box)) {
                            h.fail("wave " + w + " at tick " + k + ": a hit at " + p + " outside its sweep box " + box);
                            return;
                        }
                    }
                }
            }
            if (next[0] >= 60) {
                check(h, hits[0] > 1000, "enough hits to judge: " + hits[0]);
                h.succeed();
            }
        });
    }

    /**
     * {@link Fx2Hits#waveOver} and {@link Fx2Hits#wavePassed}: {@code waveHits} is {@code waveOver} plus the crest's
     * height, so every hit lies under a sweep, and on the front's ground (where the height check always holds) the two
     * agree; once the front has passed a position at t, no sweep from t on lies over it again. On waves in every
     * direction, size, slope and speed, some with gap lanes, at every tick (and half tick) of their life.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void waveOverIsWaveHitsWithoutTheHeight(GameTestHelper h) {
        java.util.Random r = new java.util.Random(11);
        List<String> problems = new ArrayList<>();
        int hits = 0, passes = 0;
        for (int w = 0; w < 12 && problems.size() < 5; w++) {
            Vec3 from = new Vec3(r.nextDouble() * 40 - 20, 64 + r.nextDouble() * 6, r.nextDouble() * 40 - 20);
            double ang = r.nextDouble() * Math.PI * 2, len = 6 + r.nextDouble() * 30;
            Vec3 to = from.add(Math.cos(ang) * len, r.nextDouble() * 8 - 4, Math.sin(ang) * len);
            Spec s = Fx2.wave(from, to, 1 + r.nextDouble() * 10, 1 + r.nextDouble() * 7, 10 + r.nextInt(50)).seed(w + 1);
            if (w % 3 == 0) s = s.gaps(0xFFFF00FF);
            int life = Fx2Hits.life(s);
            AABB around = Fx2Hits.waveSweepBox(s, 0, life).inflate(3);
            for (int i = 0; i < 200 && problems.size() < 5; i++) {
                Vec3 p = new Vec3(around.minX + r.nextDouble() * around.getXsize(), around.minY + r.nextDouble() * around.getYsize(),
                        around.minZ + r.nextDouble() * around.getZsize());
                for (int k = 1; k <= life; k++) {
                    boolean over = Fx2Hits.waveOver(s, k - 1, k, p);
                    if (Fx2Hits.waveHits(s, k - 1, k, p)) {
                        hits++;
                        if (!over) problems.add("wave " + w + " tick " + k + ": hit but not over at " + p);
                    }
                    Vec3 ground = new Vec3(p.x, Fx2Hits.waveFrontPoint(s, k).y, p.z);
                    if (Fx2Hits.waveHits(s, k - 1, k, ground) != Fx2Hits.waveOver(s, k - 1, k, ground)) {
                        problems.add("wave " + w + " tick " + k + ": on the ground hit and over disagree at " + ground);
                    }
                }
                double t = 0;
                while (t <= life && !Fx2Hits.wavePassed(s, t, p)) t += 0.5;
                if (t > life) continue;
                passes++;
                for (double a = t; a <= life + 5; a += 0.5) {
                    for (double b : new double[] {a, a + 0.5, a + 1, a + 7.5, life + 5}) {
                        if (Fx2Hits.waveOver(s, a, b, p)) problems.add("wave " + w + ": passed at " + t + " but over from " + a + " to " + b + " at " + p);
                    }
                }
            }
        }
        CoreTests.eq(h, List.of(), problems.subList(0, Math.min(5, problems.size())), "waveOver and wavePassed against waveHits");
        check(h, hits > 1000 && passes > 500, "enough to judge: " + hits + " hits, " + passes + " passed positions");
        h.succeed();
    }

    /** The crest top bounds the drawn wave at its lane (body and face, all through its life, lava too): waveHits never misses what shows. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void waveCrestTopBoundsTheDrawnColumn(GameTestHelper h) {
        double[] out = new double[Fx2Shapes.OUT];
        for (Spec s : List.of(Fx2.wave(new Vec3(0, 64, 0), new Vec3(0, 64, 24), 5, 5, 30).seed(321),
                Fx2.wave(new Vec3(3, 70, -2), new Vec3(-9, 68, 7), 3, 3.5, 24).material(Fx2.Material.LAVA).seed(5))) {
            for (double t = 0; t <= Fx2Hits.life(s); t += 1.3) {
                double baseY = Fx2Hits.waveFrontPoint(s, t).y;
                for (double u = 0.05; u < 1; u += 0.15) {
                    double top = Fx2Shapes.waveCrestTop(s, t, u);
                    for (int part = 0; part < 2; part++) {
                        for (int j = 0; j <= 40; j++) {
                            Fx2Shapes.surface(s, part, t, u, j / 40.0, out);
                            if (out[1] - baseY > top + 1e-9) {
                                h.fail(s.material() + " part " + part + " at t=" + t + " u=" + u + ": drawn " + (out[1] - baseY) + " over its crest top " + top);
                                return;
                            }
                        }
                    }
                }
            }
        }
        h.succeed();
    }

    /** across, along and covers are a wave's or a wall's: anything else throws; a wave without a direction reads as facing south, never NaN. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void laneHelpersAreGuarded(GameTestHelper h) {
        Vec3 o = new Vec3(5, 64, 5), p = new Vec3(6, 64, 8);
        for (Spec s : List.of(Fx2.pool(o, 3, 20), Fx2.dome(o, 3, 20), Fx2.whirlpool(o, 5, 40), Fx2.bolt(o.add(0, 20, 0), o, 6))) {
            boolean threw = false;
            try {
                Fx2Hits.covers(s, p);
            } catch (IllegalArgumentException expected) {
                threw = true;
            }
            check(h, threw, s.kind() + ": covers throws");
            threw = false;
            try {
                Fx2Hits.along(s, p);
            } catch (IllegalArgumentException expected) {
                threw = true;
            }
            check(h, threw, s.kind() + ": along throws");
        }
        Spec flat = new Spec(Kind.WAVE, Fx2.Material.WATER, o, o, 3, 3, 0, 20, 0, 1, Fx2.NO_GAPS, 0); // never passed problem()
        double a = Fx2Hits.across(flat, p), l = Fx2Hits.along(flat, p);
        check(h, Double.isFinite(a) && Double.isFinite(l), "a wave without a direction: finite " + a + ", " + l);
        close(h, 3, l, "it faces south (+z)");
        Spec wall = new Spec(Kind.WALL, Fx2.Material.WATER, o, o.add(0, 2, 0), 0, 3, 0, 20, 0, 1, Fx2.NO_GAPS, 0);
        check(h, Double.isFinite(Fx2Hits.across(wall, p)), "a wall straight up: finite");
        h.succeed();
    }

    /**
     * What the boss sends ({@code BossFx.prepare}): a spec that cannot be drawn throws in development; in production it
     * is fixed, and the world border is checked on the fixed spec too (that gap is closed); a production server strips
     * the forced quality.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void bossSendsOnlyDrawableSpecsInsideTheBorder(GameTestHelper h) {
        var border = new net.minecraft.world.level.border.WorldBorder();
        border.setCenter(0, 0);
        border.setSize(200); // -100 to 100
        Vec3 in = new Vec3(10, 64, 10), out = new Vec3(150, 64, 10);
        Spec broken = Fx2.wave(out, out, 3, 3, 20); // no direction: needs fixing
        check(h, broken.problem() != null, "it needs fixing");
        check(h, BossFx.prepare(broken, border, true) == null, "production: fixed, then refused outside the border");
        Spec fixable = Fx2.wave(in, in, 3, 3, 20);
        Spec sent = BossFx.prepare(fixable, border, true);
        check(h, sent != null && sent.problem() == null, "production: fixed inside the border");
        boolean threw = false;
        try {
            BossFx.prepare(Fx2.pool(out, 3, 20), border, false);
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        check(h, threw, "development: outside the border throws");
        threw = false;
        try {
            BossFx.prepare(fixable, border, false);
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        check(h, threw, "development: a spec that needs fixing throws");
        Spec forced = Fx2.pool(in, 3, 20).quality(4);
        CoreTests.eq(h, 0, BossFx.prepare(forced, border, true).quality(), "production strips a forced quality");
        CoreTests.eq(h, 4, BossFx.prepare(forced, border, false).quality(), "development keeps it (the showcase)");
        h.succeed();
    }

    // ------------------------------------------------------------------ FX-2: volume, beam, debris

    /**
     * A volume's field is a pure function of the spec and the time: the same flake in the same place on every call, inside
     * its cell, moving smoothly between ticks (its velocity is its motion), the gusts' carry the integral of their
     * strength; density, depth into the region and its life's fade read as documented.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void volumeFieldIsAPureFunction(GameTestHelper h) {
        Spec s = Fx2.blizzard(new Vec3(10.5, 64, -3), 12, 10, 300).wind(9, 0, -4).seed(77);
        Fx2Shapes.VolumeStyle st = Fx2Shapes.volumeStyle(s);
        check(h, st == Fx2Shapes.SNOW, "ice fills a volume with snow");
        double[] g = new double[2], a = new double[Fx2Shapes.FLAKE], b = new double[Fx2Shapes.FLAKE];
        // the gusts: the carry's slope is the strength
        for (double t : new double[]{0, 13.7, 120, 299}) {
            Fx2Shapes.volumeGust(s, st, t + 0.01, a);
            Fx2Shapes.volumeGust(s, st, t - 0.01, b);
            Fx2Shapes.volumeGust(s, st, t, g);
            close3(h, g[1], (a[0] - b[0]) / 0.02, 1e-4, "the gusts' strength is the slope of their carry at t=" + t);
            check(h, g[1] >= 0.29 && g[1] <= 1.71, "the strength stays 0.3 to 1.7: " + g[1]);
        }
        long cell = Fx2Shapes.volumeCell(s, 1, 2, -1);
        double ox = 10.5 + 4, oy = 64 + 8, oz = -3 - 4;
        int smooth = 0;
        for (int n = 0; n < 16; n++) {
            Fx2Shapes.volumeGust(s, st, 50, g);
            Fx2Shapes.volumeFlake(s, st, cell, ox, oy, oz, n, 50, g, a);
            Fx2Shapes.volumeFlake(s, st, cell, ox, oy, oz, n, 50, g, b);
            check(h, Arrays.equals(a, b), "the same flake twice");
            check(h, a[0] >= ox && a[0] < ox + st.cell() && a[1] >= oy && a[1] < oy + st.cell() && a[2] >= oz && a[2] < oz + st.cell(),
                    "flake " + n + " inside its cell");
            Fx2Shapes.volumeGust(s, st, 50.05, g);
            Fx2Shapes.volumeFlake(s, st, cell, ox, oy, oz, n, 50.05, g, b);
            double mx = (b[0] - a[0]) / 0.05 * 20, my = (b[1] - a[1]) / 0.05 * 20, mz = (b[2] - a[2]) / 0.05 * 20;
            if (Math.abs(b[0] - a[0]) < 1 && Math.abs(b[1] - a[1]) < 1 && Math.abs(b[2] - a[2]) < 1) { // not across a wrap
                smooth++;
                close3(h, a[Fx2Shapes.FVX], mx, 0.2, "flake " + n + ": its velocity is its motion (x)");
                close3(h, a[Fx2Shapes.FVY], my, 0.2, "flake " + n + ": (y)");
                close3(h, a[Fx2Shapes.FVZ], mz, 0.2, "flake " + n + ": (z)");
            }
        }
        check(h, smooth >= 12, "most flakes move smoothly: " + smooth);
        close(h, 1, Fx2Shapes.volumeDensity(s), "density 1 by default");
        close(h, 2.5, Fx2Shapes.volumeDensity(s.density(2.5)), "density 2.5");
        close(h, Fx2.MAX_DENSITY, Fx2Shapes.volumeDensity(s.density(9)), "density capped");
        close(h, 6, Fx2Shapes.volumeDepth(s, 10.5, 68, -3), "its middle, 4 up: 6 under its top (the floor is ground)");
        close(h, 10, Fx2Shapes.volumeDepth(s, 10.5, 64, -3), "standing on its floor: as deep as it is high");
        check(h, Fx2Shapes.volumeDepth(s, 10.5, 63, -3) < 0, "under its floor: outside");
        close(h, 2, Fx2Shapes.volumeDepth(s, 20.5, 69, -3), "2 from its side");
        check(h, Fx2Shapes.volumeDepth(s, 30, 68, -3) < 0, "outside it");
        Spec ring = s.inner(5), box = Fx2.volumeBox(new Vec3(0, 64, 0), 6, 3, 8, 100);
        check(h, Fx2Shapes.volumeDepth(ring, 10.5, 68, -3) < 0, "a hollow middle is outside");
        close(h, 1, Fx2Shapes.volumeDepth(box, 0, 66, 2), "a box: 1 from its z side");
        close(h, 0, Fx2Shapes.volumeLife(s, 0), "it fills in from nothing");
        close(h, 1, Fx2Shapes.volumeLife(s, 150), "full in its middle");
        close(h, 0, Fx2Shapes.volumeLife(s, 300), "gone at its end");
        h.succeed();
    }

    /** Beam hit math: reach, thickness and the hit test, golden values. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void beamHitsAreUnchanged(GameTestHelper h) {
        Spec s = Fx2.beam(new Vec3(0, 80, 0), new Vec3(0, 80, 24), 0.9, 60);
        close(h, 6, Fx2Hits.beamExtendForTests(s), "it shoots out over 6 ticks");
        close(h, 0, Fx2Hits.beamReach(s, 0), "reach at 0");
        close(h, 0.5, Fx2Hits.beamReach(s, 3), "reach at 3");
        close(h, 1, Fx2Hits.beamReach(s, 6), "reach at 6");
        close(h, 0.5, Fx2Hits.beamScale(s, 1), "half thick after a tick");
        close(h, 1, Fx2Hits.beamScale(s, 30), "full thickness");
        close(h, 0.5, Fx2Hits.beamScale(s, 55), "thinning: half way through its last 10 ticks");
        close(h, 0, Fx2Hits.beamScale(s, 60), "gone at its end");
        close(h, 0.6, Fx2Hits.beamRadius(s, 30), "hit radius: the core 0.3 and half the glow 0.3");
        check(h, Fx2Hits.beamHead(s, 3).equals(new Vec3(0, 80, 12)), "the head at 3: " + Fx2Hits.beamHead(s, 3));
        AABB player = new AABB(-0.3, 79, 9.7, 0.3, 80.8, 10.3);
        check(h, Fx2Hits.beamHits(s, 30, player), "a player in its path");
        check(h, !Fx2Hits.beamHits(s, 2, player), "not before the head reaches them (at 8 by tick 2)");
        check(h, Fx2Hits.beamHits(s, 30, player.move(0.85, 0, 0)), "0.55 from the line: within its 0.6");
        check(h, !Fx2Hits.beamHits(s, 30, player.move(0.95, 0, 0)), "0.65 from the line: missed");
        check(h, !Fx2Hits.beamHits(s, 30, player.move(0, 0, 15)), "past its end");
        check(h, !Fx2Hits.beamHits(s, 60, player), "not once it is gone");
        // a 45-degree beam (along x + y = 80) past a player's top corner: the box comes within the radius of the line only
        // at that corner, far from the line's point nearest the box's middle (golden: the hit is the exact distance)
        Spec diag = Fx2.beam(new Vec3(-10, 90, 0), new Vec3(10, 70, 0), 0.9, 60);
        AABB box = new AABB(-0.3, 79, -0.3, 0.3, 80.8, 0.3);
        check(h, Fx2Hits.beamHits(diag, 30, box.move(-1.9, 0, 0)), "its corner 0.566 from the diagonal line: within 0.6");
        check(h, !Fx2Hits.beamHits(diag, 30, box.move(-2.0, 0, 0)), "its corner 0.636 from it: missed");
        check(h, Fx2Hits.beamHits(diag, 30, box.move(2.1, 0, 0)), "the other side: its bottom corner 0.566 from it");
        check(h, !Fx2Hits.beamHits(diag, 30, box.move(2.2, 0, 0)), "and 0.636: missed");
        close(h, 0.8 * 0.8 / 2, Fx2Hits.segmentBoxDistanceSq(diag.from(), diag.to(), box.move(-1.9, 0, 0)), "the exact distance, squared");
        close(h, 0, Fx2Hits.segmentBoxDistanceSq(diag.from(), diag.to(), box), "through the box: 0");
        close(h, 9, Fx2Hits.segmentBoxDistanceSq(new Vec3(0, 0, 0), new Vec3(0, 0, 4), new AABB(-1, -1, 7, 1, 1, 9)), "past its end: 3, squared");
        h.succeed();
    }

    /**
     * {@link Fx2Hits#beamHits} is the exact distance from the beam's segment to the box: against a dense sampling of the
     * segment on beams at every angle (diagonals in 2 and 3 axes) and boxes all round them, it never misses a box that
     * truly comes within the radius, and never hits one that does not (but within the sampling's own error).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void beamHitsAreExact(GameTestHelper h) {
        java.util.Random rnd = new java.util.Random(4711);
        int touching = 0;
        for (int b = 0; b < 40; b++) {
            Vec3 from = new Vec3(rnd.nextDouble() * 20 - 10, 70 + rnd.nextDouble() * 10, rnd.nextDouble() * 20 - 10);
            Vec3 dir = new Vec3(rnd.nextInt(3) - 1, rnd.nextInt(3) - 1, rnd.nextInt(3) - 1);
            if (dir.lengthSqr() < 0.5) dir = new Vec3(1, 1, 1);
            if (b % 2 == 1) dir = new Vec3(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian());
            Vec3 to = from.add(dir.normalize().scale(4 + rnd.nextDouble() * 16));
            Spec s = Fx2.beam(from, to, 0.3 + rnd.nextDouble() * 1.4, 60);
            double r = Fx2Hits.beamRadius(s, 30);
            for (int k = 0; k < 60; k++) {
                Vec3 p = from.lerp(to, rnd.nextDouble() * 1.3 - 0.15).add(rnd.nextGaussian() * 1.2, rnd.nextGaussian() * 1.2, rnd.nextGaussian() * 1.2);
                AABB box = new AABB(p.x - 0.3, p.y, p.z - 0.3, p.x + 0.3, p.y + 0.6 + rnd.nextDouble() * 1.4, p.z + 0.3);
                double best = Double.MAX_VALUE;
                for (int i = 0; i <= 4000; i++) {
                    Vec3 q = from.lerp(to, i / 4000.0);
                    double ox = Math.max(0, Math.max(box.minX - q.x, q.x - box.maxX)), oy = Math.max(0, Math.max(box.minY - q.y, q.y - box.maxY)),
                            oz = Math.max(0, Math.max(box.minZ - q.z, q.z - box.maxZ));
                    best = Math.min(best, Math.sqrt(ox * ox + oy * oy + oz * oz));
                }
                double exact = Math.sqrt(Fx2Hits.segmentBoxDistanceSq(from, to, box));
                double step = from.distanceTo(to) / 4000;
                check(h, exact <= best + 1e-9 && exact >= best - step, "beam " + b + " box " + k + ": exact " + exact + ", sampled " + best);
                if (Math.abs(best - r) < step + 1e-6) continue; // too close to call by sampling
                if (best <= r) touching++;
                check(h, Fx2Hits.beamHits(s, 30, box) == best <= r, "beam " + b + " box " + k + ": " + best + " from it, radius " + r
                        + ", hit " + Fx2Hits.beamHits(s, 30, box));
            }
        }
        check(h, touching > 200, "enough touching boxes to judge: " + touching);
        h.succeed();
    }

    /**
     * Debris: deterministic per seed and time; pieces leave over the first ticks, fly on arcs, land on the floor within
     * the spread (plus their slide) of the landing, bounce lower each time, never sink under the floor before they fade,
     * and stay inside the spec's bounds; feathers swing down; an unknown piece draws nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void debrisArcsLandAndBounce(GameTestHelper h) {
        double[] a = new double[Fx2Shapes.PIECE], b = new double[Fx2Shapes.PIECE];
        for (Fx2.Piece piece : Fx2.Piece.values()) {
            Spec s = Fx2.debris(new Vec3(3, 70, 3), new Vec3(5, 64, 6), 4, piece, 80).seed(31 + piece.ordinal());
            AABB box = Fx2Shapes.bounds(s).inflate(1e-6);
            int count = Fx2Shapes.debrisCount(s);
            check(h, count > 0, piece + " has pieces");
            int landed = 0;
            for (int i = 0; i < count; i++) {
                double peak = -1e9;
                boolean seen = false;
                for (double t = 0; t <= 80; t += 0.5) {
                    if (!Fx2Shapes.debris(s, i, t, a)) continue;
                    Fx2Shapes.debris(s, i, t, b);
                    check(h, Arrays.equals(a, b), "deterministic");
                    check(h, box.contains(a[0], a[1], a[2]), piece + " " + i + " at t=" + t + " in bounds: " + a[0] + " " + a[1] + " " + a[2]);
                    if (t < 80 - 25) check(h, a[1] >= 64 - 1e-9, piece + " " + i + " never under the floor before it fades: " + a[1]);
                    if (a[Fx2Shapes.P_LANDED] >= 1 && !seen) {
                        seen = true;
                        landed++;
                        double dx = a[0] - 5, dz = a[2] - 6;
                        check(h, Math.sqrt(dx * dx + dz * dz) <= 4 + 2.2, piece + " " + i + " lands near the landing: " + Math.sqrt(dx * dx + dz * dz));
                    }
                    peak = Math.max(peak, a[1]);
                }
                check(h, peak > 64.5, piece + " " + i + " flies: " + peak);
            }
            // feathers swing down slowly (well past this life from 6 blocks up); the rest land
            if (piece != Fx2.Piece.FEATHER) check(h, landed >= count / 2, piece + ": most pieces land: " + landed + " of " + count);
        }
        // bounces: a rock's hops get lower
        Spec rock = Fx2.debris(new Vec3(0, 72, 0), new Vec3(6, 64, 0), 0.01, Fx2.Piece.ROCK, 200).count(1).seed(5);
        List<Double> peaks = new ArrayList<>(); // the tops of its hops (one follows the other)
        double before = Double.NaN, last = Double.NaN;
        for (double t = 0; t < 120; t += 0.05) {
            if (!Fx2Shapes.debris(rock, 0, t, a)) continue;
            double y = a[1] - 64;
            if (a[Fx2Shapes.P_LANDED] > 0 && !Double.isNaN(last) && !Double.isNaN(before) && last > before && last >= y) peaks.add(last);
            before = last;
            last = y;
        }
        check(h, peaks.size() >= 2 && peaks.get(0) > peaks.get(1), "a rock bounces lower each time: " + peaks);
        Spec unknown = new Spec(Kind.DEBRIS, Fx2.Material.WATER, Vec3.ZERO, Vec3.ZERO, 1, 1, 0.3f, 20, 0, 1, 99, 0);
        check(h, Fx2Shapes.debrisPiece(unknown) == null && !Fx2Shapes.debris(unknown, 0, 5, a), "an unknown piece draws nothing");
        h.succeed();
    }

    private static void close3(GameTestHelper h, double want, double got, double tol, String what) {
        if (Math.abs(want - got) > tol) h.fail(what + ": want " + want + ", got " + got);
    }

    /** FX-2's specs: what cannot be drawn is found; a volume's wind is no position, so the border ignores it. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void fx2SpecsAreChecked(GameTestHelper h) {
        Vec3 o = new Vec3(5, 64, 5);
        check(h, Fx2.beam(o, o, 1, 20).problem() != null, "a beam without a direction");
        check(h, Fx2.beam(o, o, 1, 20).sanitized().problem() == null, "fixed: it points down");
        check(h, Fx2.blizzard(o, 10, 8, 100).problem() == null, "a blizzard");
        check(h, Fx2.volume(o, 10, 8, 100).problem() == null, "calm air is fine (no wind)");
        Spec dense = new Spec(Kind.VOLUME, Fx2.Material.ICE, o, o, 10, 8, 0, 100, 0, 1, 900, 0);
        check(h, dense.problem() != null && dense.sanitized().problem() == null, "density 9 is refused, then capped");
        Spec many = new Spec(Kind.DEBRIS, Fx2.Material.WATER, o, o, 3, 3, 0.3f, 50, 0, 1, 1 | (900 << 8), 0);
        check(h, many.problem() != null && Fx2Shapes.debrisCount(many.sanitized()) == Fx2.MAX_PIECES, "900 pieces refused, then capped");
        CoreTests.eq(h, 37, Fx2Shapes.debrisCount(Fx2.debris(o, o, 2, Fx2.Piece.ROCK, 40).count(37)), "a count");
        CoreTests.eq(h, Fx2.Piece.STAR, Fx2Shapes.debrisPiece(Fx2.debris(o, o, 2, Fx2.Piece.STAR, 40).count(5)), "the piece survives a count");
        var border = new net.minecraft.world.level.border.WorldBorder();
        border.setCenter(0, 0);
        border.setSize(40);
        Spec windy = Fx2.blizzard(new Vec3(15, 64, 0), 4, 6, 100).wind(30, 0, 0); // its to lies past the border: a wind
        check(h, BossFx.prepare(windy, border, true) != null, "a volume near the border with a strong wind is sent");
        check(h, BossFx.prepare(Fx2.beam(new Vec3(15, 64, 0), new Vec3(45, 64, 0), 1, 20), border, true) == null,
                "a beam ending past the border is not");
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
        Vec3 edge = new Vec3(Fx2.MAX_COORD + 1, 64, 0);
        check(h, Fx2.pool(edge, 3, 20).problem() != null, "past the world's edge");
        check(h, Fx2.pool(edge, 3, 20).sanitized() == null, "past the world's edge cannot be fixed");
        check(h, Fx2.pool(new Vec3(1, 64, 1.0E300), 3, 20).problem() != null, "1e300");
        check(h, Fx2.pool(new Vec3(Fx2.MAX_COORD - 10, 64, 0), 3, 20).problem() == null, "just inside is fine");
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
        Spec snow = Fx2.blizzard(new Vec3(4, 64, 4), 20, 14, 400).wind(-9.5, 0.5, 3.25).density(1.7).seed(8).inner(5);
        Spec beam = Fx2.beam(new Vec3(0, 80, 0), new Vec3(3, 64, 9), 0.9, 60).material(Fx2.Material.VOID).with(Fx2.PULSE).seed(9);
        Spec rocks = Fx2.debris(new Vec3(1, 66, 1), new Vec3(2, 64, 3), 5, Fx2.Piece.LAVA_BOMB, 80).count(37).seed(10);
        for (BossFxPayload msg : List.of(BossFxPayload.start(4711, 9, s, 37), BossFxPayload.stop(4711, 9), BossFxPayload.clear(12),
                BossFxPayload.start(5, 1, snow, 0), BossFxPayload.start(5, 2, beam, 3), BossFxPayload.start(5, 3, rocks, 0))) {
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
        Kind[] kinds = {Kind.WAVE, Kind.WALL, Kind.FUNNEL, Kind.TUBE, Kind.POOL, Kind.DOME, Kind.BOLT, Kind.ARC, Kind.VOLUME,
                Kind.BEAM, Kind.DEBRIS};
        for (int i = 0; i < kinds.length; i++) {
            CoreTests.eq(h, i, kinds[i].ordinal(), kinds[i] + "'s id never moves");
            CoreTests.eq(h, kinds[i], Kind.byId(i), "id " + i);
            CoreTests.eq(h, i < 6, kinds[i].isSheet(), kinds[i] + " is a sheet");
            CoreTests.eq(h, kinds[i] != Kind.VOLUME, kinds[i].toIsPosition(), kinds[i] + ": to is a position");
        }
        CoreTests.eq(h, kinds.length, Kind.values().length, "every kind pinned here");
        Fx2.Material[] mats = {Fx2.Material.WATER, Fx2.Material.LAVA, Fx2.Material.ICE, Fx2.Material.LIGHT, Fx2.Material.NEBULA,
                Fx2.Material.VOID, Fx2.Material.CLOUD, Fx2.Material.FIRE};
        for (int i = 0; i < mats.length; i++) {
            CoreTests.eq(h, i, mats[i].ordinal(), mats[i] + "'s id never moves");
            CoreTests.eq(h, mats[i], Fx2.Material.byId(i), "material id " + i);
        }
        CoreTests.eq(h, mats.length, Fx2.Material.values().length, "every material pinned here");
        Fx2.Piece[] pieces = {Fx2.Piece.ICE_SHARD, Fx2.Piece.ROCK, Fx2.Piece.LAVA_BOMB, Fx2.Piece.FEATHER, Fx2.Piece.ARMOR,
                Fx2.Piece.STAR, Fx2.Piece.END_STONE};
        for (int i = 0; i < pieces.length; i++) CoreTests.eq(h, pieces[i], Fx2.Piece.byId(i), "piece id " + i);
        CoreTests.eq(h, pieces.length, Fx2.Piece.values().length, "every piece pinned here");
        for (int id : new int[]{-1, 11, 12, 127, 255}) check(h, Kind.byId(id) == null, "unknown kind id " + id);
        for (int id : new int[]{-1, 8, 200}) check(h, Fx2.Material.byId(id) == null, "unknown material id " + id);
        check(h, Fx2.Piece.byId(7) == null && Fx2.Piece.byId(255) == null, "unknown piece ids");
        h.succeed();
    }

    /** A payload with a kind or material id this version does not know decodes as null and the client's store drops it. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void unknownKindsAreDropped(GameTestHelper h) {
        Spec s = Fx2.pool(new Vec3(1, 64, 2), 3, 50).seed(5);
        for (int[] patch : new int[][]{{5, 11}, {5, 200}, {6, 8}}) { // byte 4: late, 5: the kind (11: the next one), 6: the material (8: the next)
            ByteBuf buf = Unpooled.buffer();
            BossFxPayload.STREAM_CODEC.encode(buf, BossFxPayload.start(5, 1, s, 0)); // entity, op, id, elapsed: one byte each
            buf.setByte(patch[0], patch[1]);
            BossFxPayload back = BossFxPayload.STREAM_CODEC.decode(buf);
            CoreTests.eq(h, 0, buf.readableBytes(), "the rest of the payload still reads");
            buf.release();
            check(h, patch[0] == 5 ? back.spec().kind() == null : back.spec().material() == null, "the unknown id decodes as null");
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

    /**
     * The client's effects run on their own clock ({@link FxClock}), never the level's game time: a server below 20
     * ticks a second sends a time packet every 20 of its ticks that sets the client's game time back. Simulated here: a
     * 15 TPS server (the client runs 20 ticks while the server runs 15) and a frozen stretch; the effects' ages count up
     * one a tick, never back, stand still while frozen, and match the age of a warning zone born on the same tick.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void clientStoreRunsOnAMonotonicClock(GameTestHelper h) {
        FxClock clock = new FxClock();
        FxStore store = new FxStore(clock);
        for (int i = 0; i < 37; i++) clock.advance();
        long gameTime = 1000; // what the old code timed effects with
        Spec wave = Fx2.wave(new Vec3(0, 64, 0), new Vec3(0, 64, 30), 3, 3, 200).seed(4);
        store.accept(BossFxPayload.start(7, 1, wave, 0));
        long zoneBorn = clock.ticks(); // a WarningZone created on the same tick (WarningZone.age() on the client)
        store.accept(BossFxPayload.start(7, 2, Fx2.pool(Vec3.ZERO, 3, 400), 12)); // a late joiner: 12 ticks in
        FxStore.Entry first = store.entries().getFirst(), late = store.entries().getLast();
        CoreTests.eq(h, clock.ticks(), first.start, "starts now");
        CoreTests.eq(h, clock.ticks() - 12, late.start, "start = clock - elapsed");
        double last = -1, lastGameAge = -1;
        boolean gameTimeWentBack = false;
        for (int tick = 1; tick <= 120; tick++) {
            boolean frozen = tick > 60 && tick <= 75; // /tick freeze: the clock stands, the grace still counts
            if (!frozen) {
                clock.advance();
                gameTime++;
            }
            if (tick % 20 == 0) gameTime -= 5; // the time packet: the server only got 15 ticks further
            store.tick(id -> true);
            for (float pt : frozen ? new float[]{1} : new float[]{0, 0.5f, 0.99f}) { // the frame's partial tick (1 while frozen)
                double age = first.age(clock.now(pt));
                check(h, age >= last, "the age never goes back: " + age + " after " + last + " (tick " + tick + ")");
                last = age;
            }
            double gameAge = gameTime - 1000;
            gameTimeWentBack |= gameAge < lastGameAge;
            lastGameAge = gameAge;
            CoreTests.eq(h, (double) (clock.ticks() - zoneBorn), first.age(clock.ticks()), "in step with a zone born with it");
            CoreTests.eq(h, first.age(clock.ticks()) + 12, late.age(clock.ticks()), "the late joiner 12 ticks ahead");
        }
        check(h, gameTimeWentBack, "the game time did jump back (the old clock)");
        CoreTests.eq(h, 105.0, first.age(clock.ticks()), "105 ticks run (15 frozen ticks do not count)");
        CoreTests.eq(h, 2, store.entries().size(), "both still run");
        // lives count the clock: the pool (400 ticks, 12 in) ends after 388 more clock ticks, frozen ticks aside
        for (int i = 0; i < 400 - 12 - 105; i++) clock.advance();
        store.tick(id -> true);
        CoreTests.eq(h, 1, store.entries().size(), "the pool still runs on its last tick");
        clock.advance();
        store.tick(id -> true);
        check(h, store.entries().stream().noneMatch(e -> e.id == 2), "and is gone after it");
        // a bolt's strokes only count up on this clock, so its flash hook fires once per stroke
        Spec bolt = Fx2.bolt(new Vec3(0, 90, 0), Vec3.ZERO, 8).seed(77).with(Fx2.FLASH);
        int flashes = 0, shown = -1;
        for (double t = 0; t < 8; t += 0.25) {
            int stroke = Fx2Hits.boltStrike(bolt, t);
            if (stroke > shown) {
                flashes++;
                shown = stroke;
            }
        }
        CoreTests.eq(h, 3, flashes, "one flash per stroke");
        h.succeed();
    }

    /**
     * At most 64 effects per boss and 512 in all; past that the one that ends soonest goes first (an arena-wide whirlpool
     * started long ago stays, a burst about to end goes; a stopped one ends with its fade-out). Re-sends replace, never
     * double.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void clientStoreIsCapped(GameTestHelper h) {
        FxStore store = new FxStore();
        Spec s = Fx2.pool(Vec3.ZERO, 3, 5000);
        for (int i = 1; i <= 70; i++) store.accept(BossFxPayload.start(7, i, s, 0), 100 + i);
        CoreTests.eq(h, FxStore.MAX_PER_ENTITY, store.entries().size(), "64 for one boss");
        CoreTests.eq(h, 7, store.entries().getFirst().id, "the six oldest went first");
        store.accept(BossFxPayload.start(7, 70, s, 0), 300); // the same effect again: replaces
        CoreTests.eq(h, FxStore.MAX_PER_ENTITY, store.entries().size(), "a re-send replaces");
        for (int b = 0; b < 10; b++) {
            for (int i = 1; i <= 60; i++) store.accept(BossFxPayload.start(100 + b, i, s, 0), 1000 + b * 100 + i);
        }
        CoreTests.eq(h, FxStore.MAX_TOTAL, store.entries().size(), "512 in all");
        check(h, store.entries().stream().noneMatch(e -> e.entity == 7), "the oldest (boss 7's) went first");
        store.accept(BossFxPayload.clear(109), 5000);
        store.tick(5000 + FxStore.FADE_TICKS, id -> true);
        CoreTests.eq(h, FxStore.MAX_TOTAL - 60, store.entries().size(), "a clear still ends one boss's");
        // the longest-running effect is not the first to go: the one that ends soonest is
        FxStore mixed = new FxStore();
        mixed.accept(BossFxPayload.start(3, 1, Fx2.whirlpool(Vec3.ZERO, 30, 6000), 0), 100); // first, and running longest
        for (int i = 2; i <= FxStore.MAX_PER_ENTITY; i++) mixed.accept(BossFxPayload.start(3, i, Fx2.pool(Vec3.ZERO, 3, 400), 0), 100 + i);
        mixed.accept(BossFxPayload.start(3, 98, Fx2.pool(Vec3.ZERO, 3, 400), 0), 300); // the 65th, ending at 700
        CoreTests.eq(h, FxStore.MAX_PER_ENTITY, mixed.entries().size(), "still 64");
        check(h, mixed.entries().stream().anyMatch(e -> e.id == 1), "the whirlpool started first stays");
        check(h, mixed.entries().stream().noneMatch(e -> e.id == 2), "the pool that ends soonest (started at 102, 400 ticks) went");
        check(h, mixed.entries().stream().anyMatch(e -> e.id == 98), "the newcomer stays");
        mixed.accept(BossFxPayload.start(3, 99, Fx2.pool(Vec3.ZERO, 3, 30), 0), 301); // a burst ending at 331, before all
        check(h, mixed.entries().stream().noneMatch(e -> e.id == 99) && mixed.entries().stream().anyMatch(e -> e.id == 1),
                "a burst that would end before every other is the one dropped; the whirlpool still stays");
        // a stopped effect ends when its fade-out does, not on its life: the long whirlpool stopped is the one to go
        mixed.accept(BossFxPayload.stop(3, 1), 310); // fading out, gone at 316
        mixed.accept(BossFxPayload.start(3, 100, Fx2.pool(Vec3.ZERO, 3, 400), 0), 311);
        check(h, mixed.entries().stream().noneMatch(e -> e.id == 1), "the stopped whirlpool (ending at 316) went first");
        check(h, mixed.entries().stream().filter(e -> e.id >= 3 && e.id <= 64).count() == 62, "every running pool stays");
        h.succeed();
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    /**
     * The flag bits are the coordinator's allocation (LANE-GUIDE §3.10): every flag constant one bit, all distinct, none
     * in the forced quality's bits, {@code KNOWN_FLAGS} exactly their OR and the quality, every one kept by
     * {@code sanitized}; {@code Fx2.FLAGS} names every flag constant of {@code Fx2} (a new flag left out of it fails
     * here); each lane's flag on its own bit, and the bit still reserved free (18, T1). Flags travel as a VarInt (the
     * high bits are safe).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void flagBitsAreDistinct(GameTestHelper h) {
        int seen = 0;
        for (int f : Fx2.FLAGS) {
            CoreTests.eq(h, 1, Integer.bitCount(f), "one bit: " + Integer.toBinaryString(f));
            CoreTests.eq(h, 0, f & seen, "distinct: " + Integer.toBinaryString(f));
            CoreTests.eq(h, 0, f & Fx2.QUALITY_BITS, "outside the quality bits: " + Integer.toBinaryString(f));
            seen |= f;
        }
        CoreTests.eq(h, seen | Fx2.QUALITY_BITS, Fx2.KNOWN_FLAGS, "every flag known, and only those and the quality");
        // every public int constant of Fx2 that is no flag; any other is a flag and must be in FLAGS
        java.util.Set<String> notFlags = java.util.Set.of("QUALITY_BITS", "KNOWN_FLAGS", "NO_GAPS", "LANES", "MAX_TICKS", "MAX_PIECES");
        java.util.Set<Integer> listed = new java.util.HashSet<>();
        for (int f : Fx2.FLAGS) listed.add(f);
        for (java.lang.reflect.Field fd : Fx2.class.getFields()) {
            int mod = fd.getModifiers();
            if (fd.getType() != int.class || !java.lang.reflect.Modifier.isStatic(mod) || !java.lang.reflect.Modifier.isFinal(mod)
                    || notFlags.contains(fd.getName())) continue;
            try {
                check(h, listed.contains(fd.getInt(null)), "Fx2." + fd.getName() + " is a flag missing from Fx2.FLAGS (or add it to the "
                        + "constants that are none, here)");
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        CoreTests.eq(h, 1 << 7, Fx2.SPREAD, "SPREAD on the Stars' bit 7");
        CoreTests.eq(h, 7 << 8, Fx2.QUALITY_BITS, "the forced quality on bits 8-10");
        CoreTests.eq(h, 1 << 11, Fx2.CLOSING, "CLOSING on the Titans' (T2) bit 11");
        CoreTests.eq(h, 1 << 12, Fx2.TURBULENT, "TURBULENT on the Titans' (T2) bit 12");
        CoreTests.eq(h, 1 << 13, Fx2.SHALLOW, "SHALLOW on the Empire's bit 13");
        CoreTests.eq(h, 1 << 14, Fx2.RING, "RING on bit 14 (the polish pass, from the Empire's reserve)");
        CoreTests.eq(h, 1 << 15, Fx2.RIM, "RIM on the Stars' bit 15");
        CoreTests.eq(h, 1 << 17, Fx2.FADE_IN, "FADE_IN on bit 17 (the polish pass, from T1's reserve)");
        CoreTests.eq(h, 1 << 16, Fx2.SPIRAL, "SPIRAL on the Stars' bit 16");
        int reserved = 1 << 18; // T1 18
        CoreTests.eq(h, 0, seen & reserved, "the lanes' reserved bits are free: " + Integer.toBinaryString(seen & reserved));
        Spec s = Fx2.funnel(new Vec3(0, 64, 0), 6, 8, 40).closing(0.3).with(Fx2.TURBULENT).quality(3);
        CoreTests.eq(h, s.flags(), s.sanitized().flags(), "every flag kept");
        CoreTests.eq(h, 3, s.sanitized().quality(), "the quality beside them");
        Spec shell = Fx2.dome(new Vec3(0, 64, 0), 6, 40).material(Fx2.Material.LIGHT).with(Fx2.SPREAD).with(Fx2.RIM).quality(2);
        CoreTests.eq(h, shell.flags(), shell.sanitized().flags(), "the Stars' flags kept");
        Spec well = Fx2.whirlpool(new Vec3(0, 64, 0), 8, 60).with(Fx2.SHALLOW);
        CoreTests.eq(h, well.flags(), well.sanitized().flags(), "the Empire's flag kept");
        CoreTests.eq(h, 2, shell.sanitized().quality(), "the quality beside them");
        CoreTests.eq(h, 0, Fx2.pool(new Vec3(0, 64, 0), 3, 40).with(1 << 18).sanitized().flags() & (1 << 18),
                "a bit no flag holds yet is dropped");
        h.succeed();
    }
}
