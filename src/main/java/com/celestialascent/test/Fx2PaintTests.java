package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.client.fx.FxBackend;
import com.celestialascent.client.fx.FxBudget;
import com.celestialascent.client.fx.FxForm;
import com.celestialascent.client.fx.FxPainters;
import com.celestialascent.client.fx.FxQuality;
import com.celestialascent.client.fx.FxThin;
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
        @Override public void endSolid() { }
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

    /** FX-2's volumes in every material (a cylinder, a box, a hollow ring, dense, a big one past the cap). */
    static List<Spec> volumes() {
        List<Spec> l = new ArrayList<>();
        l.add(Fx2.blizzard(O, 9, 7, 160).seed(41));
        l.add(Fx2.blizzard(O, 28, 16, 120).wind(-14, 0, 6).seed(42)); // big: the cap and the veils
        l.add(Fx2.volumeBox(O, 8, 5, 10, 120).material(Material.WATER).wind(4, 0, 2).seed(43));
        l.add(Fx2.embers(O, 7, 6, 140).inner(2.5).seed(44));
        l.add(Fx2.stardust(O, 6, 6, 100).density(2.5).seed(45));
        l.add(Fx2.motes(O, 6, 5, 100).seed(46));
        l.add(Fx2.volume(O, 5, 5, 80).material(Material.LIGHT).seed(47));
        return l;
    }

    /** FX-2's beams (light, a pulsing void ray, a long laser, a short sun beam) and debris (every piece, a big count). */
    static List<Spec> beamsAndDebris() {
        List<Spec> l = new ArrayList<>();
        l.add(Fx2.beam(O.add(0, 20, 0), O, 1.2, 60).seed(51));
        l.add(Fx2.beam(O, O.add(14, 3, -6), 0.8, 40).material(Material.VOID).with(Fx2.PULSE).seed(52));
        l.add(Fx2.beam(O, O.add(100, 10, 40), 0.5, 80).color(0xFF3030).seed(53));
        l.add(Fx2.beam(O.add(0, 3, 0), O.add(1, 0, 2), 2, 12).material(Material.LAVA).seed(54));
        for (Fx2.Piece piece : Fx2.Piece.values()) l.add(Fx2.debris(O.add(0, 4, 0), O.add(2, 0, 3), 4, piece, 70).seed(60 + piece.ordinal()));
        l.add(Fx2.debris(O.add(0, 8, 0), O, 9, Fx2.Piece.ROCK, 60).count(60).height(5).seed(69));
        return l;
    }

    private static List<Spec> bolts() {
        return List.of(Fx2.bolt(O.add(3, 30, 2), O, 8).seed(31), Fx2.bolt(O.add(1, 4, 0), O, 4).seed(32).color(0xFFD36B),
                Fx2.arc(O, O.add(6, 1, 2), 40).seed(33), Fx2.arc(O.add(0, 3, 0), O.add(0, 3.5, 0.3), 8).seed(34));
    }

    /**
     * For each spec, quality and form: the estimate holds what is drawn and every vertex stays in the bounds, at moments
     * all through the life, from two cameras (one close, one off to the side and above). One spec at one quality per
     * server tick (a few hundred paints), so no tick runs long enough to worry the watchdog on a slow machine.
     */
    private static void check(GameTestHelper h, List<Spec> specs) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        FxQuality[] qualities = FxQuality.values();
        int[] next = {0};
        h.onEachTick(() -> {
            int k = next[0];
            if (k >= specs.size() * qualities.length) return;
            next[0]++;
            String problem = checkOne(painters, r, specs.get(k / qualities.length), qualities[k % qualities.length]);
            if (problem != null) h.fail(problem);
            else if (next[0] == specs.size() * qualities.length) h.succeed();
        });
    }

    /** {@link #check} for one spec at one quality, every form: the problem found, or null. */
    private static String checkOne(FxPainters painters, Recorder r, Spec s, FxQuality q) {
        FxPainters.Memo memo = new FxPainters.Memo(); // per effect, as the renderer keeps it
        r.box = Fx2Shapes.bounds(s).inflate(1e-3);
        Vec3 mid = r.box.getCenter();
        Vec3[] cams = {mid.add(2.5, 1.2, -6), mid.add(-9, 7, 4)};
        int life = Fx2Hits.life(s);
        double step = Math.max(0.37, life / 26.0);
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
                    if (r.outside != null) return what + ": " + r.outside;
                    if (r.vertices > estimate) return what + ": " + r.vertices + " vertices drawn, estimate " + estimate;
                    most = Math.max(most, r.vertices);
                }
            }
            if (most == 0 && f != FxForm.SILHOUETTE) return s.kind() + " " + s.material() + " at " + q + " " + f + ": nothing drawn all its life";
        }
        return null;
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

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void volumeEstimatesHoldAndStayInBounds(GameTestHelper h) {
        check(h, volumes());
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void beamAndDebrisEstimatesHoldAndStayInBounds(GameTestHelper h) {
        check(h, beamsAndDebris());
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void nebulaAndVoidEstimatesHoldAndStayInBounds(GameTestHelper h) {
        List<Spec> l = new ArrayList<>(specs(Material.NEBULA));
        l.addAll(specs(Material.VOID));
        check(h, l);
    }

    /**
     * A volume thins out inside a warning zone: a quarter of its flakes there, all of them away from it; flakes inside
     * the zone's footprint and margin drop to about {@link FxThin#INSIDE}.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void volumesThinOutInsideZones(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        Spec s = Fx2.stardust(O, 12, 8, 400).seed(81); // star dust: no gusts' curtains (and under its cap: no nearer radius)
        r.box = Fx2Shapes.bounds(s).inflate(1e-3);
        Vec3 cam = O.add(5, 4, -8); // in it, beside the zone: the flakes over the zone all near
        r.cx = cam.x;
        r.cy = cam.y;
        r.cz = cam.z;
        int[] counts = new int[2];
        for (int pass = 0; pass < 2; pass++) {
            FxThin thin = new FxThin();
            if (pass == 1) thin.add(com.celestialascent.boss.Telegraph.Shape.CIRCLE, O.x + 5, O.y, O.z, Float.NaN, 4, 0);
            painters.thin(pass == 1 ? thin : null);
            r.quads = new ArrayList<>();
            r.only = null;
            r.begin();
            painters.paint(r, s, 200, 1, FxQuality.ULTRA, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y, cam.z,
                    FxBackend.FULL_BRIGHT);
            for (String q : r.quads) { // flakes within 3.5 of (5, 0) from the centre: inside the circle
                String[] f = q.split(",");
                double x = cam.x + (Float.parseFloat(f[1]) + Float.parseFloat(f[11])) / 2 - (O.x + 5);
                double z = cam.z + (Float.parseFloat(f[3]) + Float.parseFloat(f[13])) / 2 - O.z;
                if (x * x + z * z < 3.5 * 3.5) counts[pass]++;
            }
        }
        painters.thin(null);
        r.quads = null;
        double share = counts[1] / (double) Math.max(1, counts[0]);
        check(h, counts[0] > 40, "enough flakes to judge: " + counts[0]);
        check(h, share > 0.12 && share < 0.4, "about a quarter left inside the zone: " + counts[1] + " of " + counts[0]);
        h.succeed();
    }

    /** A silhouette costs less than the low form, the low form less than high: lowering an effect always helps. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void lowerFormsCostLess(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        List<Spec> all = new ArrayList<>(bolts());
        for (Material m : Material.values()) all.addAll(specs(m));
        all.addAll(volumes());
        all.addAll(beamsAndDebris());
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
        List<Spec> specs = new ArrayList<>();
        specs.add(Fx2.wave(O, O.add(0, 0, 24), 10, 4.5, 30).seed(12));
        specs.add(Fx2.wave(O, O.add(-12, -2, 9), 4, 3.5, 30).seed(11));
        specs.add(Fx2.whirlpool(O, 6, 120).spout(4).seed(18));
        specs.add(Fx2.pool(O, 6.5, 80).material(Material.LAVA).seed(22));
        specs.addAll(specs(Material.ICE));
        // FX-2: flakes, veils and pieces nest too (small volumes: no cap)
        specs.add(Fx2.blizzard(O, 9, 7, 160).seed(41));
        specs.add(Fx2.embers(O, 5, 5, 100).seed(44));
        specs.add(Fx2.stardust(O, 5, 5, 100).seed(45));
        specs.add(Fx2.rain(O, 8, 6, 100).seed(48));
        specs.add(Fx2.debris(O.add(0, 4, 0), O.add(2, 0, 3), 4, Fx2.Piece.LAVA_BOMB, 70).seed(62));
        specs.add(Fx2.debris(O.add(0, 4, 0), O.add(2, 0, 3), 4, Fx2.Piece.FEATHER, 70).seed(63));
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        int[] next = {0};
        h.onEachTick(() -> { // one spec a tick (the watchdog)
            if (next[0] >= specs.size()) return;
            String problem = nested(painters, r, specs.get(next[0]++));
            if (problem != null) h.fail(problem);
            else if (next[0] == specs.size()) {
                r.quads = null;
                h.succeed();
            }
        });
    }

    /** {@link #detailsNestAcrossQualities} for one spec: the problem found, or null. */
    private static String nested(FxPainters painters, Recorder r, Spec s) {
        FxQuality[] order = {FxQuality.MEDIUM, FxQuality.HIGH, FxQuality.ULTRA};
        {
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
                        return s.kind() + " " + s.material() + " at t=" + t + ": " + missing.size() + " of " + order[k]
                                + "'s details are not among " + order[k + 1] + "'s";
                    }
                }
            }
        }
        return null;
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
                        worst = Math.max(worst, len / FxPainters.waveArcBound(s, part));
                        check(h, len <= FxPainters.waveArcBound(s, part), s.material() + " wave profile (part " + part + ") " + len
                                + " past its bound " + FxPainters.waveArcBound(s, part));
                    }
                }
            }
        }
        check(h, worst < 0.95, "profiles stay under their bounds with room: " + worst);
        h.succeed();
    }

    /** High's budget: the pretend costs below are shares of it. */
    private static final int B = FxQuality.HIGH.budget;
    /** A pretend cost per quality and form: high a sixth of high's budget, medium a tenth, low a twentieth, a silhouette a sixtieth, ultra a quarter. */
    private static final FxBudget.Estimator COST = (spec, q, f) -> f == FxForm.SILHOUETTE ? B / 60
            : switch (q) {
                case LOW -> B / 20;
                case MEDIUM -> B / 10;
                case HIGH -> B / 6;
                case ULTRA -> B / 4;
            };

    private static List<FxBudget.Item> items(int n, double first, double gap) {
        List<FxBudget.Item> l = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            FxBudget.Item it = new FxBudget.Item(Fx2.pool(O, 3, 400).seed(i + 1));
            it.distance = first + gap * i;
            l.add(it);
        }
        return l;
    }

    /**
     * The quality decision ({@link FxBudget}, once per client tick): over the budget the farthest go low, then to a
     * silhouette, until it fits; it then keeps through small changes (no effect near the cut flips from tick to tick);
     * far under it the nearest come back first; a forced quality is never lowered; nothing is ever left out.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void budgetLowersTheFarthestAndKeeps(GameTestHelper h) {
        FxBudget budget = new FxBudget();
        List<FxBudget.Item> l = items(8, 5, 4); // 8 at high: 8/6 of the budget
        budget.decide(l, FxQuality.HIGH, COST);
        for (int i = 0; i < 8; i++) {
            CoreTests.eq(h, i < 5 ? FxQuality.HIGH : FxQuality.LOW, l.get(i).quality(), "effect " + i + " (the 3 farthest go low)");
        }
        check(h, budget.total() <= FxQuality.HIGH.budget, "it fits: " + budget.total());
        // small changes keep it: the effects jiggle, one more low effect far away comes; nothing flips back and forth
        List<String> seen = new ArrayList<>();
        for (int tick = 0; tick < 40; tick++) {
            for (int i = 0; i < 8; i++) l.get(i).distance = 5 + 4 * i + Math.sin(tick * 1.7 + i) * 1.9;
            budget.decide(l, FxQuality.HIGH, COST);
            StringBuilder b = new StringBuilder();
            for (FxBudget.Item it : l) b.append(it.quality().ordinal()).append(it.silhouette() ? 's' : ' ');
            seen.add(b.toString());
        }
        check(h, seen.stream().distinct().count() == 1, "no flips while it stays within 10 % over and 20 % under: " + seen.stream().distinct().toList());
        // two near ones end: 3 high and 3 low, 0.65 of the budget, under 0.8 -> the nearest low ones come back while it fits
        l.remove(0);
        l.remove(0);
        budget.decide(l, FxQuality.HIGH, COST);
        CoreTests.eq(h, FxQuality.HIGH, l.get(3).quality(), "the nearest low one is back to high");
        check(h, budget.total() <= FxQuality.HIGH.budget, "and it still fits: " + budget.total());
        // too many for low as well: the farthest become silhouettes, none is left out
        List<FxBudget.Item> crowd = items(30, 2, 1);
        budget.decide(crowd, FxQuality.HIGH, COST);
        long sil = crowd.stream().filter(FxBudget.Item::silhouette).count();
        check(h, sil > 0 && crowd.getLast().silhouette() && !crowd.getFirst().silhouette(), "the farthest are silhouettes: " + sil);
        check(h, crowd.stream().allMatch(it -> it.quality() != null), "every one still drawn");
        // a forced quality (the showcase's) is never lowered
        FxBudget.Item forced = new FxBudget.Item(Fx2.pool(O, 3, 400).seed(99).quality(4));
        forced.distance = 90;
        crowd.add(forced);
        budget.decide(crowd, FxQuality.HIGH, COST);
        CoreTests.eq(h, FxQuality.ULTRA, forced.quality(), "forced ultra stays ultra, far and over budget");
        check(h, !forced.silhouette(), "and no silhouette");
        check(h, crowd.stream().noneMatch(FxBudget.Item::dropped) && budget.dropped() == 0, "30 silhouettes fit under the ceiling: none left out");
        // a flood (200 effects, 200 silhouettes are 3.3 times the budget): past the hard ceiling the farthest are left out
        List<FxBudget.Item> flood = items(200, 2, 0.5);
        budget.decide(flood, FxQuality.HIGH, COST);
        long out = flood.stream().filter(FxBudget.Item::dropped).count();
        check(h, out > 0 && flood.getLast().dropped() && !flood.getFirst().dropped(), "the farthest are left out: " + out);
        check(h, budget.total() <= FxQuality.HIGH.budget * FxBudget.CEILING, "the rest fits under the ceiling: " + budget.total());
        CoreTests.eq(h, (int) out, budget.dropped(), "the count of those left out");
        flood.subList(100, 200).clear();
        budget.decide(flood, FxQuality.HIGH, COST);
        check(h, flood.stream().noneMatch(FxBudget.Item::dropped), "half the flood gone: everything drawn again");
        // unseen and fading effects do not count
        List<FxBudget.Item> hidden = items(8, 5, 4);
        for (int i = 0; i < 4; i++) hidden.get(i).visible = false;
        budget.decide(hidden, FxQuality.HIGH, COST);
        check(h, hidden.stream().allMatch(it -> it.quality() == FxQuality.HIGH), "four seen fit: none lowered");
        h.succeed();
    }

    /** Past 68 blocks an effect goes low, and comes back only under 60: one standing near 64 does not flip. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void budgetDistanceHasABand(GameTestHelper h) {
        FxBudget budget = new FxBudget();
        FxBudget.Item it = new FxBudget.Item(Fx2.pool(O, 3, 400).seed(1));
        List<FxBudget.Item> l = List.of(it);
        double[] path = {50, 63, 66, 67.9, 68.5, 66, 62, 60.5, 59.5, 64, 67};
        FxQuality[] want = {FxQuality.HIGH, FxQuality.HIGH, FxQuality.HIGH, FxQuality.HIGH, FxQuality.LOW, FxQuality.LOW,
                FxQuality.LOW, FxQuality.LOW, FxQuality.HIGH, FxQuality.HIGH, FxQuality.HIGH};
        for (int i = 0; i < path.length; i++) {
            it.distance = path[i];
            budget.decide(l, FxQuality.HIGH, COST);
            CoreTests.eq(h, want[i], it.quality(), "at " + path[i] + " blocks (step " + i + ")");
            CoreTests.eq(h, want[i] == FxQuality.LOW ? FxForm.PLAIN : FxForm.FULL, it.form(), "its form at " + path[i]);
        }
        // a lower setting lowers at once; a higher one waits for room (here at once: one effect is far under budget)
        budget.decide(l, FxQuality.LOW, COST);
        CoreTests.eq(h, FxQuality.LOW, it.quality(), "the setting lowered");
        budget.decide(l, FxQuality.ULTRA, COST);
        CoreTests.eq(h, FxQuality.ULTRA, it.quality(), "the setting raised, with room");
        h.succeed();
    }

    /**
     * A beam far out in the world (x 1e6 and 2e7) draws the same quads, relative to the camera, as the same beam near the
     * origin: its points are worked out relative to the camera in double, never as absolute floats (which snap to a 1/16
     * grid at 1e6 and jitter).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void beamsHoldTheirPlaceFarOut(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        Vec3 camOff = new Vec3(-3.3, 1.7, -5.1);
        List<List<String>> drawn = new ArrayList<>();
        for (Vec3 base : new Vec3[]{O, new Vec3(1.0e6 + 0.37, 64, -1.0e6 + 0.81), new Vec3(2.0e7 + 0.37, 64, 2.0e7 + 0.81)}) {
            Spec s = Fx2.beam(base.add(0.13, 9.71, 0.29), base.add(14.27, 2.31, 6.43), 0.8, 60).with(Fx2.PULSE).seed(52);
            Vec3 cam = base.add(camOff);
            r.box = Fx2Shapes.bounds(s).inflate(1e-3);
            r.cx = cam.x;
            r.cy = cam.y;
            r.cz = cam.z;
            r.quads = new ArrayList<>();
            r.only = null;
            r.begin();
            painters.paint(r, s, 17.3, 1, FxQuality.HIGH, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y, cam.z,
                    FxBackend.FULL_BRIGHT);
            drawn.add(r.quads);
        }
        r.quads = null;
        for (int k = 1; k < drawn.size(); k++) {
            List<String> near = drawn.get(0), far = drawn.get(k);
            CoreTests.eq(h, near.size(), far.size(), "as many quads far out (" + k + ")");
            double worst = 0;
            for (int i = 0; i < near.size(); i++) {
                String[] a = near.get(i).split(","), b = far.get(i).split(",");
                for (int c = 1; c < a.length; c++) {
                    double off = c <= 20 ? Math.abs(Double.parseDouble(a[c]) - Double.parseDouble(b[c])) : 0;
                    if (c <= 20 && (c - 1) % 5 < 3) worst = Math.max(worst, off); // a corner
                    else if (c <= 20) check(h, off < 1e-5, "quad " + i + " uv " + c + " far out (" + k + "): " + a[c] + " vs " + b[c]);
                    else check(h, a[c].equals(b[c]), "quad " + i + " colour " + c + " far out (" + k + "): " + a[c] + " vs " + b[c]);
                }
            }
            check(h, worst < 2e-3, "corners within 2e-3 of the near beam's far out (" + k + "): off by " + worst);
        }
        h.succeed();
    }

    /**
     * A volume's fog ({@link com.celestialascent.client.fx.FxFog}): at full strength it closes in to 24 blocks and starts
     * 7 out (the nearest blocks stay clear), never past the game's own fog; none at strength 0; it stays out of the way
     * in water, lava and powder snow and for a blind or darkened player.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void fogStartsAFewBlocksOut(GameTestHelper h) {
        float[] d = new float[2];
        com.celestialascent.client.fx.FxFog.distances(176, 192, 1, d);
        check(h, Math.abs(d[0] - 7) < 1e-4 && Math.abs(d[1] - FxBackend.FOG_NEAREST) < 1e-4, "full: from 7 to 24, not " + d[0] + " to " + d[1]);
        com.celestialascent.client.fx.FxFog.distances(176, 192, 0, d);
        check(h, d[0] == 176 && d[1] == 192, "none: the game's own fog, not " + d[0] + " to " + d[1]);
        com.celestialascent.client.fx.FxFog.distances(0, 192, 1, d);
        check(h, d[0] == 0, "the sky's fog starts at 0 and stays there: " + d[0]);
        com.celestialascent.client.fx.FxFog.distances(10, 16, 1, d);
        check(h, d[1] == 16 && d[0] == 7, "never farther than a short render distance's fog: " + d[0] + " to " + d[1]);
        float lastStart = 1e9f, lastEnd = 1e9f;
        for (float k = 0; k <= 1.0001f; k += 0.05f) {
            com.celestialascent.client.fx.FxFog.distances(176, 192, k, d);
            check(h, d[0] <= lastStart && d[1] <= lastEnd && d[0] < d[1], "closing in steadily at " + k + ": " + d[0] + " to " + d[1]);
            lastStart = d[0];
            lastEnd = d[1];
        }
        check(h, com.celestialascent.client.fx.FxFog.applies(false, false), "in the open air");
        check(h, !com.celestialascent.client.fx.FxFog.applies(true, false), "not in water, lava or powder snow");
        check(h, !com.celestialascent.client.fx.FxFog.applies(false, true), "not for a blind or darkened player");
        h.succeed();
    }

    /**
     * The sky flash's rules ({@link com.celestialascent.client.fx.FxFlash}): a Storm Titan's stage 3 striking twice a
     * second near the camera asks for vanilla's sky flash (which lights the whole world) at most once per 36 ticks, a
     * weak or far strike never; our own flashes are off with {@code fx.flashes} off or vanilla's "Hide Lightning Flashes".
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void skyFlashIsRateLimited(GameTestHelper h) {
        var flash = new com.celestialascent.client.fx.FxFlash();
        List<Double> asked = new ArrayList<>();
        for (double t = 0; t < 400; t += 10) { // two strikes every 10 ticks, one strong, one weaker
            if (flash.sky(t, 0.95)) asked.add(t);
            if (flash.sky(t + 0.5, 0.6)) asked.add(t + 0.5);
        }
        for (int i = 1; i < asked.size(); i++) {
            check(h, asked.get(i) - asked.get(i - 1) >= com.celestialascent.client.fx.FxFlash.SKY_GAP, "at most once per 36 ticks: " + asked);
        }
        check(h, asked.size() >= 9 && asked.size() <= 11, "about every 40 ticks over 400: " + asked);
        var weak = new com.celestialascent.client.fx.FxFlash();
        boolean any = false;
        for (double t = 0; t < 400; t += 10) any |= weak.sky(t, 0.45);
        check(h, !any, "a weak or far strike (power under 0.5) never asks for it");
        flash.reset();
        check(h, flash.sky(401, 0.9), "after a reset the next strong strike asks again");
        check(h, com.celestialascent.client.fx.FxFlash.allowed(true, false), "on by default");
        check(h, !com.celestialascent.client.fx.FxFlash.allowed(false, false), "off with fx.flashes off");
        check(h, !com.celestialascent.client.fx.FxFlash.allowed(true, true), "off with vanilla's Hide Lightning Flashes");
        h.succeed();
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }
}
