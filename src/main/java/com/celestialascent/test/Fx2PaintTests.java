package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.client.fx.FxBackend;
import com.celestialascent.client.fx.FxForm;
import com.celestialascent.client.fx.FxPainters;
import com.celestialascent.client.fx.FxQuality;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Material;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The client's painters (pure: they only talk to an {@link FxBackend}) driven with a recording backend: for every kind
 * in every material at every quality and form, at moments all through its life, the estimate the frame's budget counts on
 * is at least what is drawn, every vertex lies inside the effect's culling box (spray, crystals, glints and glow
 * included), the qualities' details nest, ice keeps its facets, and a closed shape's grid closes its seam.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class Fx2PaintTests {
    private Fx2PaintTests() {}

    private static final String BATCH = "fx2paint";
    private static final Vec3 O = new Vec3(100.5, 64, -40.25);

    /** Records what the painters draw: vertices per layer, and every vertex that leaves a box. */
    static final class Recorder implements FxBackend {
        final Map<String, Sprite> sprites = new HashMap<>();
        final int[] layers = new int[Layer.values().length];
        int vertices;
        AABB box;
        double cx, cy, cz;
        String outside;
        /** When set, every quad as a string of its corners and colours (the nesting checks). */
        List<String> quads;
        Layer only;

        @Override
        public void begin() {
            vertices = 0;
            Arrays.fill(layers, 0);
            outside = null;
        }

        @Override
        public Sprite sprite(String id) { // every sprite its own rectangle of a 64 x 64 sheet
            return sprites.computeIfAbsent(id, k -> {
                int i = sprites.size();
                return new Sprite((i % 8) / 8f, (i / 8) / 8f, (i % 8 + 1) / 8f, (i / 8 + 1) / 8f);
            });
        }

        @Override
        public void quad(Layer layer, float[] q, int[] argb, int light) {
            vertices += 4;
            layers[layer.ordinal()] += 4;
            for (int k = 0; k < 4 && outside == null; k++) {
                double x = cx + q[k * 5], y = cy + q[k * 5 + 1], z = cz + q[k * 5 + 2];
                if (!Double.isFinite(x + y + z) || !box.contains(x, y, z)) {
                    outside = layer + " vertex " + new Vec3(x, y, z) + " outside " + box;
                }
            }
            if (quads != null && (only == null || only == layer)) {
                StringBuilder b = new StringBuilder(layer.name());
                for (int k = 0; k < 20; k++) b.append(',').append(q[k]);
                for (int k = 0; k < 4; k++) b.append(',').append(argb[k]);
                quads.add(b.toString());
            }
        }

        @Override public int vertices() { return vertices; }
        @Override public void endSheets() { }
        @Override public void zoneOnTop(WarningZone zone, double x, double y, double z, float partialTick) { }
        @Override public void endZones() { }
        @Override public void endDepth() { }
        @Override public void endGlow() { }
    }

    /** Every kind's shapes worth checking, in one material. */
    private static List<Spec> specs(Material m) {
        List<Spec> l = new ArrayList<>();
        l.add(Fx2.wave(O, O.add(-12, -2, 9), 4, 3.5, 30).material(m).seed(11));
        l.add(Fx2.wave(O, O.add(0, 0, 24), 10, 4.5, 30).material(m).seed(12).gaps(0xFF0FF0FF));
        l.add(Fx2.wave(O, O.add(6, 0, 3), 1.5, 7, 9).material(m).seed(13));
        l.add(Fx2.wall(O, O.add(10, 1, -4), 4.5, 60).material(m).seed(14));
        l.add(Fx2.wall(O, O.add(-3, 0, 12), 9, 20).width(1.5).gaps(0xFFFF00FF).material(m).seed(15));
        l.add(Fx2.funnel(O, 3.2, 6, 80).material(m).seed(16));
        l.add(Fx2.funnel(O, 3, 14, 50).inner(4).with(Fx2.COUNTER_CLOCKWISE).material(m).seed(17));
        l.add(Fx2.whirlpool(O, 6, 120).spout(4).material(m).seed(18));
        l.add(Fx2.whirlpool(O, 2, 40).material(m).seed(19));
        l.add(Fx2.tube(O, O.add(14, -6, 3), 0.7, 40).height(1.2).material(m).seed(20));
        l.add(Fx2.tube(O, O.add(0, 20, 0), 2, 30).inner(0.5).height(3).material(m).seed(21));
        l.add(Fx2.pool(O, 6.5, 80).material(m).seed(22));
        l.add(Fx2.pool(O, 12, 40).inner(9).height(0.4).material(m).seed(23));
        l.add(Fx2.dome(O, 3.5, 60).material(m).seed(24));
        l.add(Fx2.dome(O, 2.5, 30).with(Fx2.SPHERE).material(m).seed(25));
        l.add(Fx2.dome(O, 7, 12).height(3).with(Fx2.NO_BAND).material(m).seed(26));
        return l;
    }

    private static List<Spec> bolts() {
        return List.of(Fx2.bolt(O.add(3, 30, 2), O, 8).seed(31), Fx2.bolt(O.add(1, 4, 0), O, 4).seed(32).color(0xFFD36B),
                Fx2.arc(O, O.add(6, 1, 2), 40).seed(33), Fx2.arc(O.add(0, 3, 0), O.add(0, 3.5, 0.3), 8).seed(34));
    }

    /**
     * For each spec, quality and form: the estimate holds what is drawn and every vertex stays in the bounds, at moments
     * all through the life, from two cameras (one close, one off to the side and above).
     */
    private static void check(GameTestHelper h, List<Spec> specs) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        for (Spec s : specs) {
            FxPainters.Memo memo = new FxPainters.Memo(); // per effect, as the renderer keeps it
            r.box = Fx2Shapes.bounds(s).inflate(1e-3);
            Vec3 mid = r.box.getCenter();
            Vec3[] cams = {mid.add(2.5, 1.2, -6), mid.add(-9, 7, 4)};
            int life = Fx2Hits.life(s);
            double step = Math.max(0.37, life / 26.0);
            for (FxQuality q : FxQuality.values()) {
                for (FxForm f : FxForm.values()) {
                    int estimate = painters.estimate(s, q, f), most = 0;
                    for (Vec3 cam : cams) {
                        r.cx = cam.x;
                        r.cy = cam.y;
                        r.cz = cam.z;
                        for (double t = 0; t <= life + 0.5; t += step) {
                            r.begin();
                            painters.paint(r, s, t, 1, q, f, FxPainters.DEFAULT_WATER, memo, cam.x, cam.y, cam.z, FxBackend.FULL_BRIGHT);
                            String what = s.kind() + " " + s.material() + " (seed " + s.seed() + ") at " + q + " " + f + ", t=" + t;
                            if (r.outside != null) {
                                h.fail(what + ": " + r.outside);
                                return;
                            }
                            if (r.vertices > estimate) {
                                h.fail(what + ": " + r.vertices + " vertices drawn, estimate " + estimate);
                                return;
                            }
                            most = Math.max(most, r.vertices);
                        }
                    }
                    if (most == 0 && f != FxForm.SILHOUETTE) {
                        h.fail(s.kind() + " " + s.material() + " at " + q + " " + f + ": nothing drawn all its life");
                        return;
                    }
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void waterEstimatesHoldAndStayInBounds(GameTestHelper h) {
        check(h, specs(Material.WATER));
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void lavaEstimatesHoldAndStayInBounds(GameTestHelper h) {
        check(h, specs(Material.LAVA));
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void iceEstimatesHoldAndStayInBounds(GameTestHelper h) {
        check(h, specs(Material.ICE));
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void lightEstimatesHoldAndStayInBounds(GameTestHelper h) {
        check(h, specs(Material.LIGHT));
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void boltEstimatesHoldAndStayInBounds(GameTestHelper h) {
        check(h, bolts());
    }

    /** A silhouette costs less than the low form, the low form less than high: lowering an effect always helps. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void lowerFormsCostLess(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        List<Spec> all = new ArrayList<>(bolts());
        for (Material m : Material.values()) all.addAll(specs(m));
        for (Spec s : all) {
            int high = painters.estimate(s, FxQuality.HIGH, FxForm.FULL), low = painters.estimate(s, FxQuality.LOW, FxForm.PLAIN);
            int sil = painters.estimate(s, FxQuality.LOW, FxForm.SILHOUETTE);
            if (!(sil <= low && low <= high && sil > 0)) {
                h.fail(s.kind() + " " + s.material() + ": silhouette " + sil + ", low " + low + ", high " + high);
                return;
            }
        }
        h.succeed();
    }

    /**
     * Medium's spray and crystals are exactly some of high's, and high's some of ultra's (a change of quality only adds
     * or drops them, never moves one); ice's glints too.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void detailsNestAcrossQualities(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        List<Spec> specs = new ArrayList<>();
        specs.add(Fx2.wave(O, O.add(0, 0, 24), 10, 4.5, 30).seed(12));
        specs.add(Fx2.wave(O, O.add(-12, -2, 9), 4, 3.5, 30).seed(11));
        specs.add(Fx2.whirlpool(O, 6, 120).spout(4).seed(18));
        specs.add(Fx2.pool(O, 6.5, 80).material(Material.LAVA).seed(22));
        specs.addAll(specs(Material.ICE));
        FxQuality[] order = {FxQuality.MEDIUM, FxQuality.HIGH, FxQuality.ULTRA};
        for (Spec s : specs) {
            r.box = Fx2Shapes.bounds(s).inflate(1e-3);
            Vec3 cam = r.box.getCenter().add(2.5, 1.2, -6);
            r.cx = cam.x;
            r.cy = cam.y;
            r.cz = cam.z;
            for (double t = 1; t <= Fx2Hits.life(s); t += Math.max(1, Fx2Hits.life(s) / 9.0)) {
                List<List<String>> drawn = new ArrayList<>();
                for (FxQuality q : order) {
                    r.quads = new ArrayList<>();
                    r.only = null;
                    r.begin();
                    painters.paintDetails(r, s, t, 1, q, FxForm.FULL, cam.x, cam.y, cam.z, FxBackend.FULL_BRIGHT);
                    if (s.material() == Material.ICE) { // its glints: the sheet's GLOW quads
                        r.only = FxBackend.Layer.GLOW;
                        painters.paint(r, s, t, 1, q, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y,
                                cam.z, FxBackend.FULL_BRIGHT);
                    }
                    drawn.add(r.quads);
                }
                for (int k = 0; k + 1 < order.length; k++) {
                    List<String> missing = new ArrayList<>(drawn.get(k));
                    missing.removeAll(drawn.get(k + 1));
                    if (!missing.isEmpty()) {
                        h.fail(s.kind() + " " + s.material() + " at t=" + t + ": " + missing.size() + " of " + order[k]
                                + "'s details are not among " + order[k + 1] + "'s");
                        return;
                    }
                }
            }
        }
        r.quads = null;
        h.succeed();
    }

    /** An ice wall standing (its hold) looks the same from tick to tick: no scrolling, facets keyed where they are. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void iceStandsStill(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        for (Spec s : List.of(Fx2.wall(O, O.add(10, 1, -4), 4.5, 60).material(Material.ICE).seed(14),
                Fx2.dome(O, 3.5, 60).material(Material.ICE).seed(24))) {
            r.box = Fx2Shapes.bounds(s).inflate(1e-3);
            Vec3 cam = r.box.getCenter().add(2.5, 1.2, -6);
            r.cx = cam.x;
            r.cy = cam.y;
            r.cz = cam.z;
            List<List<String>> frames = new ArrayList<>();
            for (double t : new double[]{20, 27.5, 33}) {
                r.quads = new ArrayList<>();
                r.only = FxBackend.Layer.SHEET;
                r.begin();
                painters.paint(r, s, t, 1, FxQuality.HIGH, FxForm.PLAIN, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y,
                        cam.z, FxBackend.FULL_BRIGHT);
                frames.add(r.quads);
            }
            CoreTests.eq(h, frames.get(0), frames.get(1), s.kind() + ": the same ice a few ticks on");
            CoreTests.eq(h, frames.get(0), frames.get(2), s.kind() + ": and later");
        }
        h.succeed();
    }

    /**
     * A closed shape's grid closes its seam however many tile lines it would need (a fat, short jet): its body goes all
     * the way round, no gap; and a wave's profile never runs past the length its tiling counts on.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void gridsCloseAndProfilesFit(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        Spec fat = Fx2.tube(O, O.add(2, 0, 0), 60, 40).seed(5);
        r.box = Fx2Shapes.bounds(fat).inflate(1e-3);
        Vec3 cam = O.add(1, 90, 0);
        r.cx = cam.x;
        r.cy = cam.y;
        r.cz = cam.z;
        r.quads = new ArrayList<>();
        r.only = FxBackend.Layer.DEPTH; // the body's corners, once each
        r.begin();
        painters.paint(r, fat, 20, 1, FxQuality.ULTRA, FxForm.SILHOUETTE, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y,
                cam.z, FxBackend.FULL_BRIGHT);
        List<Double> angles = new ArrayList<>();
        for (String quad : r.quads) {
            String[] f = quad.split(",");
            for (int k = 0; k < 4; k++) {
                double y = cam.y + Float.parseFloat(f[2 + k * 5]) - O.y, z = cam.z + Float.parseFloat(f[3 + k * 5]) - O.z;
                angles.add(Math.atan2(z, y));
            }
        }
        angles.sort(null);
        double gap = 2 * Math.PI - (angles.getLast() - angles.getFirst());
        for (int i = 1; i < angles.size(); i++) gap = Math.max(gap, angles.get(i) - angles.get(i - 1));
        check(h, !angles.isEmpty() && gap < 0.5, "the fat jet goes all the way round: its widest gap " + gap + " radians");
        // the wave profiles: back foot to lip and foot up the face never longer than the tiling's bound
        double[] out = new double[Fx2Shapes.OUT];
        double worst = 0;
        for (Material m : Material.values()) {
            for (Spec s : specs(m)) {
                if (s.kind() != Fx2.Kind.WAVE) continue;
                for (double t = 0; t <= Fx2Hits.life(s); t += 0.5) {
                    for (int part = 0; part < 2; part++) {
                        double len = 0, lx = 0, ly = 0, lz = 0;
                        for (int j = 0; j <= 48; j++) {
                            Fx2Shapes.surface(s, part, t, 0.5, j / 48.0, out);
                            if (j > 0) len += Math.sqrt((out[0] - lx) * (out[0] - lx) + (out[1] - ly) * (out[1] - ly) + (out[2] - lz) * (out[2] - lz));
                            lx = out[0];
                            ly = out[1];
                            lz = out[2];
                        }
                        worst = Math.max(worst, (len - 1) / s.height());
                        check(h, len <= FxPainters.waveArcBound(s), s.material() + " wave profile " + len + " past its bound "
                                + FxPainters.waveArcBound(s));
                    }
                }
            }
        }
        check(h, worst < 4, "profiles stay well under the 4.5 heights the bound allows: " + worst);
        h.succeed();
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }
}
