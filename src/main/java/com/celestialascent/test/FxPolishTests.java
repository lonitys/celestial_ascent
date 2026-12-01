package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxForm;
import com.celestialascent.client.fx.FxPainters;
import com.celestialascent.client.fx.FxQuality;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Material;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.core.FxStore;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The effects polish pass's shared primitives (LANE-GUIDE §3.10, "Added in the polish pass"): a pre-rolled sheet fades in
 * on its client, sheets thin to clear near the camera, a lava wave gets its molten curtain and embers thrown forward, a
 * cloud funnel's soft cap, a standing ring pool on its ring grid ({@code Fx2.RING}), a dome of void drawn as a rim, and
 * rain that reads by day. Pure: the store and the painters, driven with a recording backend.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FxPolishTests {
    private FxPolishTests() {}

    private static final String BATCH = "fx_polish";
    private static final Vec3 O = new Vec3(100.5, 64, -40.25);

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    // ------------------------------------------------------------------ fade-in

    /**
     * A sheet or volume re-sent to a late joiner ({@code BossFxPayload.startLate}), or started part run with
     * {@code Fx2.FADE_IN} (the Tide's pre-rolled tsunami, a re-centred storm), fades in from 0 over
     * {@code FxStore.FADE_IN_TICKS} on its client, whatever its age; a deliberate pre-roll without the flag (a gravity well
     * open as it pulls, a projectile's body, the thrown disc) stands whole at once, as does one started at age 0 and any
     * beam, bolt, arc or debris; sent again it does not fade in again; stopped while it fades in it fades out from there.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void preRolledEffectsFadeIn(GameTestHelper h) {
        FxStore store = new FxStore();
        Spec plainWave = Fx2.wave(O, O.add(20, 0, 0), 6, 4, 60).seed(3), wave = plainWave.with(Fx2.FADE_IN);
        store.accept(BossFxPayload.start(7, 6, Fx2.whirlpool(O, 16, 80).with(Fx2.SHALLOW).seed(4), 12), 100);
        check(h, !entry(store, 6).fadesIn() && entry(store, 6).fade(100) == 1, "a deliberate pre-roll (a well open as it pulls) stands whole at once");
        store.accept(BossFxPayload.start(7, 7, plainWave, 36), 100);
        CoreTests.eq(h, 1.0, entry(store, 7).fade(100), "a pre-rolled wave without FADE_IN stands whole at once");
        store.accept(BossFxPayload.startLate(7, 8, plainWave, 36), 100);
        check(h, entry(store, 8).fadesIn() && entry(store, 8).fade(101) < 0.5, "a late joiner's re-send fades in");
        store.accept(BossFxPayload.start(7, 1, wave, 36), 100);
        FxStore.Entry e = entry(store, 1);
        check(h, e.fadesIn(), "a pre-rolled wave fades in");
        CoreTests.eq(h, 0.0, e.fade(100), "nothing on the tick it arrives");
        check(h, e.fade(103) > 0.3 && e.fade(103) < 0.7, "half way after half the ramp: " + e.fade(103));
        CoreTests.eq(h, 1.0, e.fade(100 + FxStore.FADE_IN_TICKS), "whole after the ramp");
        CoreTests.eq(h, 36.0, e.age(100), "its age is its own (the ramp is the client's, its shape is the spec's)");
        FxStore frozen = new FxStore(); // a frozen game: the clock stands still, client ticks run on
        frozen.accept(BossFxPayload.startLate(7, 9, plainWave, 36), 100);
        for (int i = 0; i < FxStore.FADE_IN_TICKS; i++) frozen.tick(100, id -> true);
        CoreTests.eq(h, 1.0, entry(frozen, 9).fade(100), "frozen, it fades in over the client ticks it is shown");
        store.accept(BossFxPayload.start(7, 1, wave, 38), 102); // sent again (a re-track)
        CoreTests.eq(h, 1.0, entry(store, 1).fade(100 + FxStore.FADE_IN_TICKS), "sent again: the ramp from where it first came");
        store.accept(BossFxPayload.start(7, 2, Fx2.wave(O, O.add(20, 0, 0), 6, 4, 60), 0), 100);
        CoreTests.eq(h, 1.0, entry(store, 2).fade(100), "started now: no ramp (it grows in by its own shape)");
        store.accept(BossFxPayload.start(7, 3, Fx2.beam(O, O.add(0, 0, 12), 0.4, 30), 6), 100);
        CoreTests.eq(h, 1.0, entry(store, 3).fade(100), "an instant beam stands at once");
        store.accept(BossFxPayload.start(7, 4, Fx2.rain(O, 20, 12, 600).with(Fx2.FADE_IN), 40), 100);
        check(h, entry(store, 4).fadesIn() && entry(store, 4).fade(101) < 0.5, "a re-centred storm (a volume) fades in over the old");
        store.accept(BossFxPayload.start(7, 5, Fx2.funnel(O, 6, 3, 80).with(Fx2.FADE_IN), 20), 100);
        store.accept(BossFxPayload.stop(7, 5), 102);
        check(h, entry(store, 5).fade(104) <= entry(store, 5).fade(102) + 1e-9, "stopped while it fades in: it fades out from there");
        h.succeed();
    }

    private static FxStore.Entry entry(FxStore store, int id) {
        for (FxStore.Entry e : store.entries()) if (e.id == id) return e;
        throw new IllegalStateException("no effect " + id);
    }

    // ------------------------------------------------------------------ near fade

    /**
     * A funnel, a dome and a jet thin to clear right at the camera (no quad drawn wholly within
     * {@code SheetPainter.NEAR_GONE}, 1.5 blocks, of it), as nebula did; a wave, a pool, a whirlpool and a small dome stay
     * whole there; a camera deep inside a dome sees it thinned.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void sheetsThinNearTheCamera(GameTestHelper h) {
        Vec3 c = O;
        List<Spec> thin = List.of(
                Fx2.funnelAlong(c.add(-4, 0, 0), c.add(3, 1, 0), 4, 60).inner(0.7).material(Material.LIGHT).seed(5),
                Fx2.dome(c.add(0, -1.6, 0), 5, 30).height(3.2).material(Material.VOID).seed(6),
                Fx2.tube(c.add(-6, 3, 0), c.add(6, -1.6, 0), 0.6, 40).material(Material.LIGHT).with(Fx2.TURBULENT).seed(7));
        for (Spec s : thin) {
            double t = s.kind() == Fx2.Kind.TUBE ? 12 : 15;
            Vec3 cam = onSurface(s, t, 0.3, 0.6, 0.2); // a camera right at its skin
            check(h, nearest(s, t, cam) >= 1.5 - 1e-3, s.kind() + " right at the camera thins to clear: a quad " + nearest(s, t, cam) + " from it");
        }
        List<Spec> whole = List.of(
                Fx2.pool(c.add(0, -1.6, 0), 6, 40).material(Material.WATER).seed(8),
                Fx2.whirlpool(c.add(0, -1.6, 0), 8, 80).seed(9),
                Fx2.dome(c.add(0.8, -0.4, 0), 0.8, 30).with(Fx2.SPHERE).height(0.8).material(Material.LIGHT).seed(10),
                Fx2.tube(c.add(-6, -2, 0), c.add(6, -2, 0), 0.95, 400).material(Material.LAVA).with(Fx2.NO_BAND).seed(12)); // a sunk stream
        for (Spec s : whole) {
            Vec3 cam = onSurface(s, 15, 0.3, 0.6, 0.4);
            check(h, nearest(s, 15, cam) < 1.5, s.kind() + " " + s.width() + " stays whole at the camera: nearest quad " + nearest(s, 15, cam));
        }
        Spec dome = Fx2.dome(c.add(0, -1.6, 0), 6, 30).height(4).material(Material.VOID).seed(11);
        float in = alphaSum(dome, 15, c), out = alphaSum(dome, 15, c.add(0, 0, 14));
        check(h, in > 0 && in < out * 0.75, "deep inside a dome it is thinned: " + in + " against " + out + " from outside");
        h.succeed();
    }

    /** A point on a sheet's surface at (u, v), {@code lift} above it. */
    private static Vec3 onSurface(Spec s, double t, double u, double v, double lift) {
        double[] out = new double[Fx2Shapes.OUT];
        Fx2Shapes.surface(s, 0, t, u, v, out);
        return new Vec3(out[0], out[1] + lift, out[2]);
    }

    /** The nearest distance from the camera to a quad's farthest corner (a quad drawn wholly within that of it). */
    private static double nearest(Spec s, double t, Vec3 cam) {
        Fx2PaintTests.Recorder r = recorder(s, cam);
        r.quads = new ArrayList<>();
        new FxPainters().paint(r, s, t, 1, FxQuality.HIGH, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y, cam.z,
                0xF000F0);
        double best = Double.MAX_VALUE;
        for (String q : r.quads) {
            String[] f = q.split(",");
            double far = 0;
            int alpha = 0;
            for (int k = 0; k < 4; k++) {
                double x = Double.parseDouble(f[1 + k * 5]), y = Double.parseDouble(f[2 + k * 5]), z = Double.parseDouble(f[3 + k * 5]);
                far = Math.max(far, Math.sqrt(x * x + y * y + z * z));
                alpha = Math.max(alpha, Integer.parseInt(f[21 + k]) >>> 24);
            }
            if (alpha > 2) best = Math.min(best, far);
        }
        return best;
    }

    private static float alphaSum(Spec s, double t, Vec3 cam) {
        Fx2PaintTests.Recorder r = recorder(s, cam);
        r.quads = new ArrayList<>();
        new FxPainters().paint(r, s, t, 1, FxQuality.HIGH, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y, cam.z,
                0xF000F0);
        float sum = 0;
        for (String q : r.quads) {
            String[] f = q.split(",");
            for (int k = 0; k < 4; k++) sum += (Integer.parseInt(f[21 + k]) >>> 24) / 255f;
        }
        return sum;
    }

    private static Fx2PaintTests.Recorder recorder(Spec s, Vec3 cam) {
        Fx2PaintTests.Recorder r = new Fx2PaintTests.Recorder();
        r.box = Fx2Shapes.bounds(s).inflate(1e-3);
        r.cx = cam.x;
        r.cy = cam.y;
        r.cz = cam.z;
        r.begin();
        return r;
    }

    // ------------------------------------------------------------------ the lava wave head on

    /**
     * A lava wave seen head on gets the molten curtain (lava draping over its nose: sheet quads, which nothing else of a
     * lava wave's details draws) and embers thrown forward, while its nose bulges, within its estimate and its box; its
     * hit front and crest are untouched (they are {@code Fx2Hits}' and {@code Fx2Shapes.waveCrestTop}'s, pinned by
     * {@code Fx2Tests.hitFrontsAreUnchanged}).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void lavaWaveGetsACurtainAndEmbers(GameTestHelper h) {
        Spec surge = Fx2.wave(O, O.add(0, 0, 14), 1, 1.4, 14).material(Material.LAVA).seed(13);
        Spec big = Fx2.wave(O, O.add(0, 0, 24), 6, 3.5, 30).material(Material.LAVA).seed(14);
        FxPainters painters = new FxPainters();
        for (Spec s : List.of(surge, big)) {
            int curtain = 0, embers = 0;
            for (double t = 1; t < s.ticks() + Fx2Hits.WAVE_BREAK; t += 1.5) {
                Vec3 ahead = Fx2Hits.waveFrontPoint(s, t).add(0, 1.6, 0).add(new Vec3(0, 0, 1).scale(6)); // head on
                Fx2PaintTests.Recorder r = recorder(s, ahead);
                painters.paintDetails(r, s, t, 1, FxQuality.HIGH, FxForm.FULL, ahead.x, ahead.y, ahead.z, 0xF000F0);
                check(h, r.outside == null, "the curtain stays in the wave's box: " + r.outside);
                check(h, r.vertices <= painters.estimate(s, FxQuality.HIGH, FxForm.FULL),
                        "within its estimate at t " + t + ": " + r.vertices + " > " + painters.estimate(s, FxQuality.HIGH, FxForm.FULL));
                curtain += r.layers[Layer.SHEET.ordinal()];
                embers += r.layers[Layer.GLOW.ordinal()];
            }
            check(h, curtain > 0, "a molten curtain over its nose (" + s.width() + " wide)");
            check(h, embers > 0, "embers thrown forward and rising");
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the cloud's soft cap

    /** A cloud funnel's top spreads out and bends over (a soft cap, seen from above), inside its box; its hit ring is any funnel's. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void cloudFunnelHasASoftCap(GameTestHelper h) {
        Spec wall = Fx2.funnel(O, 12, 10, 80).inner(11).material(Material.CLOUD).seed(21);
        double[] out = new double[Fx2Shapes.OUT];
        double mid = 0, top = 0;
        for (int i = 0; i < 32; i++) {
            Fx2Shapes.surface(wall, 0, 30, i / 32.0, 0.5, out);
            mid += Math.hypot(out[0] - O.x, out[2] - O.z) / 32;
            Fx2Shapes.surface(wall, 0, 30, i / 32.0, 0.9, out);
            top += Math.hypot(out[0] - O.x, out[2] - O.z) / 32;
            check(h, Fx2Shapes.bounds(wall).contains(out[0], out[1], out[2]), "its cap stays inside its box");
        }
        check(h, top > mid + 1.5, "its top spreads out: " + top + " round at 0.9 of its height, " + mid + " at half");
        Spec plain = Fx2.funnel(O, 12, 10, 80).inner(11).material(Material.WATER).seed(21);
        for (double t = 0; t < 80; t += 7) {
            CoreTests.eq(h, Fx2Hits.funnelRadius(plain, t, 0), Fx2Hits.funnelRadius(wall, t, 0), "the hit ring is any funnel's");
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ a ring pool on its ring grid

    /**
     * A standing ring pool with {@code Fx2.RING} runs its grid round and across its band: an 18-wide ring costs its band (a
     * fraction of its disc on the square grid), drawn within its estimate and box; its hit (poolRadius, poolInner) is the
     * same as without it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void standingRingCostsItsBand(GameTestHelper h) {
        Spec disc = Fx2.pool(O, 18, 200).inner(16.5).material(Material.VOID).seed(31);
        Spec ring = disc.with(Fx2.RING);
        check(h, Fx2Shapes.ringGrid(ring) && !Fx2Shapes.ringGrid(disc), "RING puts it on its ring grid");
        FxPainters painters = new FxPainters();
        int a = painters.estimate(disc, FxQuality.HIGH, FxForm.FULL), b = painters.estimate(ring, FxQuality.HIGH, FxForm.FULL);
        check(h, b * 3 < a, "it costs its band: " + b + " against " + a + " on the square grid");
        for (double t : new double[]{1, 20, 100, 199}) {
            CoreTests.eq(h, Fx2Hits.poolRadius(disc, t), Fx2Hits.poolRadius(ring, t), "its outer edge as without it");
            CoreTests.eq(h, Fx2Hits.poolInner(disc, t), Fx2Hits.poolInner(ring, t), "its inner edge as without it");
            Vec3 cam = O.add(0, 12, 26);
            Fx2PaintTests.Recorder r = recorder(ring, cam);
            painters.paint(r, ring, t, 1, FxQuality.HIGH, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y, cam.z, 0xF000F0);
            check(h, r.outside == null && r.vertices <= b, "drawn within its estimate and box at t " + t + ": " + r.vertices + ", " + r.outside);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ a dome of void drawn as a rim

    /**
     * A dome of void with {@code Fx2.RIM} is a shell: clear face-on, dark edge-on, its silhouette glowing violet (more glow
     * than the plain dome, whose band is its foot only), within its estimate.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void voidRimDomeIsAShell(GameTestHelper h) {
        Spec plain = Fx2.dome(O, 4, 30).height(3).material(Material.VOID).seed(41);
        Spec rim = plain.with(Fx2.RIM);
        Vec3 cam = O.add(0, 1.6, 12);
        FxPainters painters = new FxPainters();
        int[] glow = new int[2];
        float[] sheet = new float[2];
        int k = 0;
        for (Spec s : List.of(plain, rim)) {
            Fx2PaintTests.Recorder r = recorder(s, cam);
            r.quads = new ArrayList<>();
            painters.paint(r, s, 14, 1, FxQuality.HIGH, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y, cam.z, 0xF000F0);
            check(h, r.vertices <= painters.estimate(s, FxQuality.HIGH, FxForm.FULL), s.has(Fx2.RIM) + ": within its estimate");
            glow[k] = r.layers[Layer.GLOW.ordinal()];
            for (String q : r.quads) {
                if (!q.startsWith("SHEET")) continue;
                String[] f = q.split(",");
                for (int c = 0; c < 4; c++) sheet[k] += (Integer.parseInt(f[21 + c]) >>> 24) / 255f;
            }
            k++;
        }
        check(h, glow[1] > glow[0], "its silhouette glows: " + glow[1] + " glow vertices against " + glow[0]);
        check(h, sheet[1] < sheet[0] * 0.7, "clear face-on: its skin " + sheet[1] + " against the plain dome's " + sheet[0]);
        h.succeed();
    }

    // ------------------------------------------------------------------ rain by day

    /** By day rain's streaks are darker and fuller (pale grey lines vanished into a bright sky); at night as before. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void rainReadsByDay(GameTestHelper h) {
        Spec rain = Fx2.rain(O, 10, 10, 400).density(1).seed(51);
        Vec3 cam = O.add(0, 3, 0);
        float[] night = flakes(rain, cam, 0), day = flakes(rain, cam, 1);
        check(h, night[0] > 0 && day[0] > 0, "it rains");
        check(h, day[1] < night[1] - 0.15, "darker by day: brightness " + day[1] + " against " + night[1] + " at night");
        check(h, day[2] > night[2] * 1.2, "fuller by day: alpha " + day[2] + " against " + night[2]);
        // at night as before the pass: rain's streaks (0.86, 0.89, 0.94), brightness 0.8967 whatever the camera's light
        check(h, Math.abs(night[1] - (0.86f + 0.89f + 0.94f) / 3) < 0.006, "at night as before: brightness " + night[1]);
        h.succeed();
    }

    /** Rain's quads drawn at {@code daylight}: how many, their mean brightness, their mean alpha. */
    private static float[] flakes(Spec s, Vec3 cam, float daylight) {
        FxPainters painters = new FxPainters();
        painters.daylight(daylight);
        Fx2PaintTests.Recorder r = recorder(s, cam);
        r.quads = new ArrayList<>();
        r.only = Layer.SHEET;
        painters.paint(r, s, 100, 1, FxQuality.HIGH, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y, cam.z, 0xF000F0);
        float n = 0, bright = 0, alpha = 0;
        for (String q : r.quads) {
            int c = Integer.parseInt(q.split(",")[21]);
            n++;
            bright += (((c >> 16) & 255) + ((c >> 8) & 255) + (c & 255)) / 765f;
            alpha += (c >>> 24) / 255f;
        }
        return new float[]{n, n > 0 ? bright / n : 0, n > 0 ? alpha / n : 0};
    }
}
