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
        // a boulder in flight (its streak, smoke and embers: the Magma Titan's meteor) and tinted shards (its own light, a glow)
        l.add(Fx2.debris(O.add(-6, 14, 2), O.add(3, 0, -1), 0.01, Fx2.Piece.LAVA_BOMB, 50).count(1).height(0).inner(1.2).seed(70));
        l.add(Fx2.debris(O.add(0, 4, 0), O.add(2, 0, 3), 2.6, Fx2.Piece.ICE_SHARD, 26).count(5).height(1.2).inner(0.3)
                .color(0xD4F2FF).seed(71));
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
        check(h, specs, 0);
    }

    /**
     * {@link #check(GameTestHelper, List)} with the painters drawing by each of {@code daylights} in turn (0 night, 1 full
     * day): every spec, quality and daylight.
     */
    private static void check(GameTestHelper h, List<Spec> specs, float... daylights) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        FxQuality[] qualities = FxQuality.values();
        int n = specs.size() * qualities.length * daylights.length;
        int[] next = {0};
        h.onEachTick(() -> {
            int k = next[0];
            if (k >= n) return;
            next[0]++;
            float day = daylights[k % daylights.length];
            int sq = k / daylights.length;
            painters.daylight(day);
            String problem = checkOne(painters, r, specs.get(sq / qualities.length), qualities[sq % qualities.length]);
            if (problem != null) h.fail((day > 0 ? "by day " + day + ": " : "") + problem);
            else if (next[0] == n) h.succeed();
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

    /**
     * Fire, by night and by day (its daylight band under the glow): every kind's shapes in the fire material, a fire
     * volume (embers), churning ({@link Fx2#TURBULENT}) jets of fire and water, round and flat ({@link Fx2#SHALLOW}), and
     * the Magma Titan's breath at its stage-1 and stage-3 size for three seeds: the estimate holds what is drawn (a fire
     * sheet draws no band: its body and its daylight band are all) and every vertex stays in the bounds.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 600)
    public static void fireEstimatesHoldAndStayInBounds(GameTestHelper h) {
        List<Spec> l = new ArrayList<>(specs(Material.FIRE));
        l.add(Fx2.volume(O, 5, 4, 80).material(Material.FIRE).seed(80));
        l.add(Fx2.tube(O.add(0, 3, 0), O.add(10, 1.1, 2), 0.3, 40).inner(4.25).height(0.35).material(Material.FIRE).with(Fx2.TURBULENT).seed(81));
        l.add(Fx2.tube(O.add(0, 3, 0), O.add(10, 0.5, 2), 0.3, 40).inner(3.3).material(Material.FIRE).with(Fx2.TURBULENT).with(Fx2.SHALLOW).seed(82));
        l.add(Fx2.tube(O, O.add(14, -6, 3), 0.7, 40).inner(2.5).height(1.2).material(Material.WATER).with(Fx2.TURBULENT).seed(83));
        l.add(Fx2.tube(O, O.add(14, -2, 3), 0.7, 40).inner(3).material(Material.WATER).with(Fx2.TURBULENT).with(Fx2.SHALLOW).seed(84));
        for (double size : new double[]{1, 1.16}) {
            Vec3 mouth = O.add(26 * size / 16, 42 * size / 16, 0);
            for (long seed : new long[]{85, 86, 87}) {
                l.addAll(com.celestialascent.titans.MagmaTitan.breathFire(mouth, O.add(0.8, 0, 0), new Vec3(1, 0, 0), 40, seed));
            }
        }
        check(h, l, 0, 1);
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

    /**
     * By day (the painters' one daylight at 1) every painter's daylight response stays within its estimate and its
     * bounds, the same checks as at night: the bolts' and arcs' dark rim (the Sentinel's violet too), the light sheets'
     * (a tube's band; a rim-of-light dome) and the beams' bands.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void daylightEstimatesHoldAndStayInBounds(GameTestHelper h) {
        List<Spec> l = new ArrayList<>(bolts());
        l.add(Fx2.arc(O, O.add(5, 2, 1), 30).color(0xB06BFF).seed(35));
        l.addAll(specs(Material.LIGHT));
        l.add(Fx2.dome(O, 6, 40).height(4).material(Material.LIGHT).with(Fx2.RIM).with(Fx2.SPREAD).seed(27));
        for (Spec spec : beamsAndDebris()) if (spec.kind() == Fx2.Kind.BEAM) l.add(spec);
        check(h, l, 1);
    }

    /**
     * Daylight is one curve for every painter ({@code FxPainters.skyDaylight}, handed to all of them through
     * {@code FxPainters.daylight}, once a frame by the renderer): full at a clear noon, none at night, none in a
     * dimension without sky light whatever its clock says (the End reads a fixed noon under its black sky), none under a
     * roof, next to none deep in the storm's dark gloom while a blizzard's white whiteout keeps it. Each painter keeps
     * its own response, blended (the sheet layer), by day only: a bolt's dark rim, a deep shade of the bolt's own colour
     * (the Storm's still its deep blue, the Sentinel's violet arcs a deep violet one), a light beam's band, a light
     * tube's band.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void daylightIsOneCurveForEveryPainter(GameTestHelper h) {
        float[][] curve = { // has sky light (1/0), sky brightness, sky seen, fog, fog colour, the daylight wanted
                {1, 1, 1, 0, 0, 1}, {1, 0.2f, 1, 0, 0, 0}, {1, 0.6f, 1, 0, 0, 0.5f}, {0, 1, 1, 0, 0, 0}, {1, 1, 0, 0, 0, 0},
                {1, 1, 0.4f, 0, 0, 0.4f}, {1, 1, 1, 1, 0xB9C3CD, 1}, {1, 1, 1, 0.65f, 0x0B0611, 0}};
        String[] what = {"a clear noon", "night", "half way (dusk)", "the End: its fixed noon has no sky", "under a roof",
                "under an overhang, some sky", "a blizzard's white whiteout keeps the day", "void motes: none"};
        for (int i = 0; i < curve.length; i++) {
            float[] c = curve[i];
            float day = FxPainters.skyDaylight(c[0] > 0, c[1], c[2], c[3], (int) c[4]);
            check(h, Math.abs(day - c[5]) < 1e-4, what[i] + ": daylight " + day + ", wanted " + c[5]);
        }
        float storm = FxPainters.skyDaylight(true, 1, 1, 0.5f, 0x3A414B);
        check(h, storm < 0.15f, "deep in the storm's slate gloom at noon: the night look, not " + storm);
        // every painter's own response, by day only
        Spec bolt = Fx2.bolt(O.add(2, 20, 1), O, 8).seed(31);
        Spec violetArc = Fx2.arc(O, O.add(5, 2, 1), 30).color(0xB06BFF).seed(35);
        Spec lance = Fx2.beam(O.add(0, 20, 0), O, 0.8, 30).seed(34);
        Spec streak = Fx2.tube(O, O.add(10, 2, 0), 0.6, 40).material(Material.LIGHT).seed(36);
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        for (Spec spec : List.of(bolt, violetArc, lance, streak)) {
            String name = spec.kind() + " " + spec.material();
            check(h, blended(painters, r, spec, 0).isEmpty(), name + ": nothing blended at night");
            check(h, !blended(painters, r, spec, 1).isEmpty(), name + ": its daylight band by day");
        }
        Spec blast = Fx2.dome(O, 2.6, 30).height(2.1).material(Material.LIGHT).color(0xB06BFF).seed(37); // the Sentinel's blast
        Spec sunburst = Fx2.dome(O, 6, 12).height(3).material(Material.LIGHT).color(0xFFD36B).with(Fx2.SPREAD).seed(38); // the Herald's
        check(h, !blended(painters, r, blast, 1).isEmpty(), "the Sentinel's blast dome: its daylight band by day");
        check(h, blended(painters, r, sunburst, 1).isEmpty(), "the Herald's spreading sunburst: no daylight band (its own look)");
        float[] blue = firstColour(blended(painters, r, bolt, 1));
        check(h, Math.abs(blue[0] - 0.1f) < 0.03f && Math.abs(blue[1] - 0.13f) < 0.03f && Math.abs(blue[2] - 0.24f) < 0.03f,
                "the Storm's rim stays its deep storm blue: " + Arrays.toString(blue));
        float[] violet = firstColour(blended(painters, r, violetArc, 1));
        check(h, violet[2] > violet[0] && violet[0] > violet[1] * 1.8f && violet[2] < 0.3f,
                "the Sentinel's violet arc gets a deep violet rim: " + Arrays.toString(violet));
        h.succeed();
    }

    /** The blended (sheet layer) quads an effect draws over its life by {@code daylight}, from a camera off its side. */
    private static List<String> blended(FxPainters painters, Recorder r, Spec s, float daylight) {
        painters.daylight(daylight);
        FxPainters.Memo memo = new FxPainters.Memo();
        r.box = Fx2Shapes.bounds(s).inflate(1e-3);
        Vec3 cam = r.box.getCenter().add(3, 1.5, -7);
        r.cx = cam.x;
        r.cy = cam.y;
        r.cz = cam.z;
        r.quads = new ArrayList<>();
        r.only = FxBackend.Layer.SHEET;
        int life = Fx2Hits.life(s);
        for (double t = 0.5; t < life; t += Math.max(0.5, life / 12.0)) {
            r.begin();
            painters.paint(r, s, t, 1, FxQuality.HIGH, FxForm.FULL, FxPainters.DEFAULT_WATER, memo, cam.x, cam.y, cam.z, FxBackend.FULL_BRIGHT);
        }
        List<String> out = r.quads;
        r.quads = null;
        r.only = null;
        painters.daylight(0);
        return out;
    }

    /** The first quad's first corner colour (r, g, b, 0 to 1) from {@link #blended}'s quads. */
    private static float[] firstColour(List<String> quads) {
        String[] f = quads.getFirst().split(",");
        int c = Integer.parseInt(f[21]);
        return new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 400)
    public static void nebulaAndVoidEstimatesHoldAndStayInBounds(GameTestHelper h) {
        List<Spec> l = new ArrayList<>(specs(Material.NEBULA));
        l.addAll(specs(Material.VOID));
        check(h, l);
    }

    /**
     * A volume thins out over a warning zone ({@link FxThin}): in the air just over its floor (up to 3 blocks) its flakes
     * a quarter as strong (their alpha summed), all of it higher up (no column cut up to the sky), and a quarter on the
     * line of sight from the camera to the zone, all of it beside it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void volumesThinOutInsideZones(GameTestHelper h) {
        Spec s = Fx2.stardust(O, 12, 10, 400).seed(81); // star dust: no gusts' curtains (and under its cap: no nearer radius)
        Vec3 zone = O.add(5, 0, 0);
        // in it, beside the zone: low over the zone a quarter, high over it all
        double[][] near = thinned(s, O.add(-4, 4, -8), zone, (x, y, z) -> {
            double hx = x - zone.x, hz = z - zone.z, hy = y - zone.y;
            return hx * hx + hz * hz < 3.5 * 3.5 ? hy < 2.5 ? 0 : hy > 6 ? 1 : -1 : -1;
        });
        double low = near[1][0] / (double) Math.max(1, near[0][0]), high = near[1][1] / (double) Math.max(1, near[0][1]);
        check(h, near[0][0] > 25 && near[0][1] > 25, "enough flakes to judge (alpha summed): " + near[0][0] + " low, " + near[0][1] + " high");
        check(h, low > 0.12 && low < 0.4, "about a quarter left just over the zone: " + near[1][0] + " of " + near[0][0]);
        check(h, high > 0.85, "all of them high over it: " + near[1][1] + " of " + near[0][1]);
        // outside it, the zone in it 15 blocks off: on the line of sight a quarter, a few blocks beside it all
        Vec3 cam = O.add(5, 5, -20), aim = zone.add(0, 0.3, 0);
        double[][] sight = thinned(s, cam, zone, (x, y, z) -> {
            double ax = aim.x - cam.x, ay = aim.y - cam.y, az = aim.z - cam.z, len2 = ax * ax + ay * ay + az * az;
            double px = x - cam.x, py = y - cam.y, pz = z - cam.z, f = (px * ax + py * ay + pz * az) / len2;
            if (f < 0.45 || f > 0.8) return -1;
            double dx = px - ax * f, dy = py - ay * f, dz = pz - az * f, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double r = 0.3 + (4 - 0.3) * f;
            return d < r - 0.5 ? 0 : d > r + 3 && d < r + 6 && y - O.y > 4 ? 1 : -1;
        });
        double on = sight[1][0] / (double) Math.max(1, sight[0][0]), beside = sight[1][1] / (double) Math.max(1, sight[0][1]);
        check(h, sight[0][0] > 20 && sight[0][1] > 20, "enough flakes to judge the sight (alpha summed): " + sight[0][0] + " on, " + sight[0][1] + " beside");
        check(h, on > 0.1 && on < 0.42, "about a quarter left on the line of sight: " + sight[1][0] + " of " + sight[0][0]);
        check(h, beside > 0.85, "all of them beside it: " + sight[1][1] + " of " + sight[0][1]);
        h.succeed();
    }

    /** Where a flake lies (world position): the group it counts in, or -1 for none. */
    private interface Group {
        int of(double x, double y, double z);
    }

    /**
     * Draws {@code s} from {@code cam} without and with a circle zone of radius 4 at {@code zone}: per pass the flakes'
     * alpha summed in group 0 and group 1 ({@code [pass][group]}).
     */
    private static double[][] thinned(Spec s, Vec3 cam, Vec3 zone, Group group) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        r.box = Fx2Shapes.bounds(s).inflate(1e-3);
        r.cx = cam.x;
        r.cy = cam.y;
        r.cz = cam.z;
        double[][] counts = new double[2][2];
        for (int pass = 0; pass < 2; pass++) {
            FxThin thin = new FxThin();
            if (pass == 1) thin.add(com.celestialascent.boss.Telegraph.Shape.CIRCLE, zone.x, zone.y, zone.z, Float.NaN, 4, 0);
            painters.thin(pass == 1 ? thin : null);
            r.quads = new ArrayList<>();
            r.only = null;
            for (int k = 0; k < 10; k++) { // ten moments: the flakes move on, more of them to count
                r.begin();
                painters.paint(r, s, 200 + 9.7 * k, 1, FxQuality.ULTRA, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y,
                        cam.z, FxBackend.FULL_BRIGHT);
            }
            for (String q : r.quads) { // each flake by its quad's middle
                String[] f = q.split(",");
                double x = cam.x + (Float.parseFloat(f[1]) + Float.parseFloat(f[11])) / 2;
                double y = cam.y + (Float.parseFloat(f[2]) + Float.parseFloat(f[12])) / 2;
                double z = cam.z + (Float.parseFloat(f[3]) + Float.parseFloat(f[13])) / 2;
                int g = group.of(x, y, z);
                if (g >= 0) counts[pass][g] += (Integer.parseInt(f[21]) >>> 24) / 255.0;
            }
        }
        painters.thin(null);
        r.quads = null;
        return counts;
    }

    /**
     * A volume's cost is bounded whatever its size: the largest and densest blizzard with the camera inside visits at most
     * {@code VolumePainter.MAX_VISIT} cells and works out at most a few times its cap of flakes; and with a view only the
     * cells in it (looking away from it, no flakes; what it draws is some of what it draws unculled).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void volumesCostIsBounded(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        Spec huge = Fx2.blizzard(O, 64, 64, 4000).density(4).seed(77);
        r.box = Fx2Shapes.bounds(huge).inflate(1e-3);
        Vec3 cam = O.add(3, 2, 2);
        r.cx = cam.x;
        r.cy = cam.y;
        r.cz = cam.z;
        for (FxQuality q : FxQuality.values()) {
            r.begin();
            painters.paint(r, huge, 300, 1, q, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y, cam.z,
                    FxBackend.FULL_BRIGHT);
            int[] work = painters.volumeWork(huge, q, FxForm.FULL);
            check(h, work[0] <= work[2], q + ": cells visited " + work[0] + ", at most " + work[2]);
            check(h, work[1] <= work[3], q + ": flakes worked out " + work[1] + ", at most " + work[3]);
            check(h, r.vertices > 0 && r.vertices <= painters.estimate(huge, q, FxForm.FULL), q + ": drawn " + r.vertices);
        }
        // a view: just outside a small blizzard, looking away from it (no flakes: its veils and haze slices are left to
        // the frustum), then across it
        Spec s = Fx2.blizzard(O, 9, 7, 400).seed(41);
        r.box = Fx2Shapes.bounds(s).inflate(1e-3);
        Vec3 out = O.add(-12, 2, 1);
        r.cx = out.x;
        r.cy = out.y;
        r.cz = out.z;
        List<String> all = paintQuads(painters, r, s, 150, out, null);
        List<String> away = paintQuads(painters, r, s, 150, out, view(-1, 0, 0.1));
        List<String> across = paintQuads(painters, r, s, 150, out, view(1, -0.05, 1.4));
        check(h, away.size() < all.size() / 3, "looking away: far fewer quads (" + away.size() + " of " + all.size() + ")");
        check(h, across.size() > away.size() && across.size() < all.size(), "looking across it: " + across.size() + " of " + all.size());
        for (List<String> seen : List.of(away, across)) {
            List<String> extra = new ArrayList<>(seen);
            extra.removeAll(all);
            check(h, extra.isEmpty(), "what a view draws is some of what is drawn unculled: " + extra.size() + " not");
        }
        painters.view(null);
        h.succeed();
    }

    /** A frustum looking along (dx, dy, dz) from the camera: 70 degrees high, 16:9 (as the game's, camera relative). */
    private static com.celestialascent.client.fx.FxView view(double dx, double dy, double dz) {
        org.joml.Matrix4f m = new org.joml.Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 512)
                .lookAt(0, 0, 0, (float) dx, (float) dy, (float) dz, 0, 1, 0);
        var v = new com.celestialascent.client.fx.FxView();
        org.joml.Vector4f p = new org.joml.Vector4f();
        for (int i = 0; i < 6; i++) {
            m.frustumPlane(i, p);
            v.plane(i, p.x, p.y, p.z, p.w);
        }
        return v;
    }

    private static List<String> paintQuads(FxPainters painters, Recorder r, Spec s, double t, Vec3 cam, com.celestialascent.client.fx.FxView view) {
        painters.view(view);
        r.quads = new ArrayList<>();
        r.only = FxBackend.Layer.SHEET;
        r.begin();
        painters.paint(r, s, t, 1, FxQuality.HIGH, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y, cam.z,
                FxBackend.FULL_BRIGHT);
        List<String> out = r.quads;
        r.quads = null;
        painters.view(null);
        return out;
    }

    /**
     * A big volume's veils spread evenly over it (not all on its -x side, as picking them in grid order did): seen from
     * its middle, about as many on each side of it, both ways.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void volumeVeilsSpreadEvenly(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        Spec s = Fx2.blizzard(O, 40, 16, 400).seed(42);
        r.box = Fx2Shapes.bounds(s).inflate(1e-3);
        Vec3 cam = O.add(0, 30, 0); // high over its middle: every veil far enough to show
        r.cx = cam.x;
        r.cy = cam.y;
        r.cz = cam.z;
        FxBackend.Sprite veil = r.sprite(com.celestialascent.client.fx.FxSprites.SNOW_VEIL);
        int[] sides = new int[4];
        int veils = 0;
        for (int k = 0; k < 4; k++) {
            r.quads = new ArrayList<>();
            r.only = FxBackend.Layer.SHEET;
            r.begin();
            painters.paint(r, s, 100 + 13 * k, 1, FxQuality.ULTRA, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y,
                    cam.z, FxBackend.FULL_BRIGHT);
            for (String q : r.quads) {
                String[] f = q.split(",");
                float u = Float.parseFloat(f[4]), v = Float.parseFloat(f[5]);
                if (u < veil.u0() - 1e-6 || u > veil.u1() + 1e-6 || v < veil.v0() - 1e-6 || v > veil.v1() + 1e-6) continue;
                double x = (Float.parseFloat(f[1]) + Float.parseFloat(f[11])) / 2 + cam.x - O.x;
                double z = (Float.parseFloat(f[3]) + Float.parseFloat(f[13])) / 2 + cam.z - O.z;
                veils++;
                sides[x < 0 ? 0 : 1]++;
                sides[z < 0 ? 2 : 3]++;
            }
        }
        r.quads = null;
        check(h, veils >= 40, "veils drawn: " + veils);
        for (int i = 0; i < 4; i++) {
            check(h, sides[i] >= veils / 5, "veils on every side of its middle (-x, +x, -z, +z): " + Arrays.toString(sides));
        }
        h.succeed();
    }

    /**
     * Nothing in a volume pops: as the camera moves in small steps (through the clump and glow swaps) and as time goes on
     * in small steps (flakes wrapping in their cells, thinning at the region's edges), every quad that appears or goes
     * from one step to the next is faint (it faded in or out: {@link #POP}), for snow, rain and embers.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void volumesNeverPop(GameTestHelper h) {
        List<Spec> specs = List.of(Fx2.blizzard(O, 9, 7, 400).seed(41), Fx2.rain(O, 8, 6, 400).seed(48), Fx2.embers(O, 9, 6, 400).seed(44));
        int[] next = {0};
        h.onEachTick(() -> { // one volume a tick (the watchdog)
            if (next[0] >= specs.size() * 2) return;
            int k = next[0]++;
            Spec s = specs.get(k / 2);
            boolean moveCamera = k % 2 == 0;
            String problem = pops(s, moveCamera);
            if (problem != null) h.fail(s.material() + (moveCamera ? " (camera moving)" : " (time going on)") + ": " + problem);
            else if (next[0] == specs.size() * 2) h.succeed();
        });
    }

    /**
     * The most alpha a quad may appear or go with from one step to the next (a twentieth of a block, or of a tick): a flake
     * fades in over a twentieth of its keep (a few tenths of a block where the keep falls with distance), a whole flake
     * popping in is half to all of its alpha.
     */
    private static final float POP = 0.3f;

    /** {@link #volumesNeverPop} for one volume and one way of stepping: the problem found, or null. */
    private static String pops(Spec s, boolean moveCamera) {
        FxPainters painters = new FxPainters();
        Recorder r = new Recorder();
        r.box = Fx2Shapes.bounds(s).inflate(1e-3);
        Map<String, List<float[]>> before = null;
        int checked = 0;
        for (int step = 0; step < 60; step++) {
            Vec3 cam = moveCamera ? O.add(-2.5 + 0.05 * step, 2, -1.2 + 0.02 * step) : O.add(1, 2, -1);
            double t = moveCamera ? 150 : 150 + 0.04 * step;
            r.cx = cam.x;
            r.cy = cam.y;
            r.cz = cam.z;
            r.quads = new ArrayList<>();
            r.only = FxBackend.Layer.SHEET;
            r.begin();
            painters.paint(r, s, t, 1, FxQuality.HIGH, FxForm.FULL, FxPainters.DEFAULT_WATER, new FxPainters.Memo(), cam.x, cam.y, cam.z,
                    FxBackend.FULL_BRIGHT);
            Map<String, List<float[]>> now = new HashMap<>(); // by sprite and world middle, rounded: alpha, middle
            for (String q : r.quads) {
                String[] f = q.split(",");
                float mx = 0, my = 0, mz = 0;
                for (int c = 0; c < 4; c++) {
                    mx += Float.parseFloat(f[1 + c * 5]) / 4;
                    my += Float.parseFloat(f[2 + c * 5]) / 4;
                    mz += Float.parseFloat(f[3 + c * 5]) / 4;
                }
                float alpha = (Integer.parseInt(f[21]) >>> 24) / 255f;
                double wx = cam.x + mx, wy = cam.y + my, wz = cam.z + mz;
                now.computeIfAbsent(f[4] + "|" + Math.round(wx * 4) + "," + Math.round(wy * 4) + "," + Math.round(wz * 4), k -> new ArrayList<>())
                        .add(new float[]{alpha, (float) wx, (float) wy, (float) wz});
            }
            if (before != null) {
                for (var e : now.entrySet()) for (float[] v : e.getValue()) if (v[0] > POP && !near(before, e.getKey(), v)) {
                    return "a quad appeared at alpha " + v[0] + " (step " + step + ", at " + v[1] + " " + v[2] + " " + v[3] + ")";
                }
                for (var e : before.entrySet()) for (float[] v : e.getValue()) if (v[0] > POP && !near(now, e.getKey(), v)) {
                    return "a quad went at alpha " + v[0] + " (step " + step + ", at " + v[1] + " " + v[2] + " " + v[3] + ")";
                }
                checked += r.quads.size();
            }
            before = now;
        }
        r.quads = null;
        return checked < 2000 ? "too few quads to judge: " + checked : null;
    }

    /** Whether {@code map} has a quad of the same sprite within a tenth of a block of this one's middle. */
    private static boolean near(Map<String, List<float[]>> map, String key, float[] v) {
        String sprite = key.substring(0, key.indexOf('|'));
        long x = Math.round(v[1] * 4), y = Math.round(v[2] * 4), z = Math.round(v[3] * 4);
        for (long dx = -1; dx <= 1; dx++) {
            for (long dy = -1; dy <= 1; dy++) {
                for (long dz = -1; dz <= 1; dz++) {
                    List<float[]> l = map.get(sprite + "|" + (x + dx) + "," + (y + dy) + "," + (z + dz));
                    if (l == null) continue;
                    for (float[] o : l) if (Math.abs(o[1] - v[1]) < 0.1 && Math.abs(o[2] - v[2]) < 0.1 && Math.abs(o[3] - v[3]) < 0.1) return true;
                }
            }
        }
        return false;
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

    /**
     * Over the budget the backdrop volumes go low and then to a silhouette before any hero sheet, even with the camera
     * standing in one (distance 0); with room again the heroes come back before them.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void budgetLowersBackdropsFirst(GameTestHelper h) {
        // pretend costs: a hero a seventh of the budget at high (a twentieth low, a sixtieth a silhouette), the rain a third
        FxBudget.Estimator cost = (spec, q, f) -> spec.kind() == Fx2.Kind.VOLUME
                ? f == FxForm.SILHOUETTE ? B / 30 : q == FxQuality.LOW ? B / 10 : B / 3
                : f == FxForm.SILHOUETTE ? B / 60 : q == FxQuality.LOW ? B / 20 : B / 7;
        FxBudget budget = new FxBudget();
        FxBudget.Item rain = new FxBudget.Item(Fx2.rain(O, 24, 16, 400).seed(5));
        rain.distance = 0; // the camera stands in it
        List<FxBudget.Item> l = items(6, 6, 4);
        l.add(rain);
        budget.decide(l, FxQuality.HIGH, cost); // 6/7 + 1/3 of the budget: over 1.1
        check(h, rain.quality() == FxQuality.LOW && !rain.silhouette(), "the rain went low first: " + rain.quality());
        for (int i = 0; i < 6; i++) CoreTests.eq(h, FxQuality.HIGH, l.get(i).quality(), "hero " + i + " kept high");
        check(h, budget.total() <= FxQuality.HIGH.budget, "it fits: " + budget.total());
        // eight heroes: the rain to a silhouette before any hero goes low, then the farthest heroes
        List<FxBudget.Item> more = items(8, 6, 4);
        more.add(rain);
        budget.decide(more, FxQuality.HIGH, cost);
        check(h, rain.silhouette(), "the rain is a silhouette");
        check(h, more.getFirst().quality() == FxQuality.HIGH && more.get(6).quality() == FxQuality.LOW && more.get(7).quality() == FxQuality.LOW,
                "then the two farthest heroes go low");
        // the two nearest heroes end: with room the heroes come back to high before the rain gets its quality back
        more.removeFirst();
        more.removeFirst();
        budget.decide(more, FxQuality.HIGH, cost);
        check(h, more.get(4).quality() == FxQuality.HIGH && more.get(5).quality() == FxQuality.HIGH, "the far heroes are back at high");
        check(h, !rain.silhouette() && rain.quality() == FxQuality.LOW, "the rain is no silhouette, still low: " + rain.quality()
                + (rain.silhouette() ? " (silhouette)" : ""));
        h.succeed();
    }

    /**
     * The bosses' stage-3 mixes (the reviewer's table, with the real estimates) hold at high through the budget: nothing
     * lowered, nothing a silhouette, the camera standing in the volume. These are hand-written for the budget alone; the
     * real mixes (each boss's own running effects as its heaviest moves play out, four players, at high, medium and low)
     * are {@code TitansFxMixTests} (Tide, Frost), {@code StormTitanTests} / {@code MagmaTitanTests}
     * {@code .stageThreeMixHoldsAtHigh} (Storm, Magma) and {@code StarsFxMixTests} (the Seraph, the Leviathan, the Herald,
     * which have no hand-written mix here). Tide and Frost: their stage-c effects as the attacks make them (the pre-rolled
     * tsunami, the sea storm and a bubble; the whirlpool in the storm; the undertow's waves and crash; the blizzard,
     * absolute zero and the triple slam with the glacier walls' crystals); Storm: the closing eye wall (cloud), its storm's
     * rain of 28, 4 bolts and 6 arcs; Magma: 3 pools, 4 stream segments, embers of 16 and of its heat, 3 fissure walls,
     * bombs and rock; the Sentinel's.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void bossStageThreeMixesHoldAtHigh(GameTestHelper h) {
        FxPainters painters = new FxPainters();
        FxBudget.Estimator est = painters::estimate;
        Vec3 o = O;
        Spec arc = Fx2.arc(o.add(0, 2, 0), o.add(5, 3, 1), 20).seed(13);
        Spec bolt = Fx2.bolt(o.add(3, 28, 0), o, 8).with(Fx2.FLASH).seed(12);
        Spec laser = Fx2.beam(o.add(0, 3, 0), o.add(0, 0, 20), 0.42, 60).color(0xFF3A3A).with(Fx2.PULSE).seed(26);
        Spec lavaPool = Fx2.pool(o, 4.5, 400).material(Material.LAVA).seed(19);
        Map<String, List<Spec>> mixes = new java.util.LinkedHashMap<>();
        // The Tide Titan's stage-3 effects (stage c): the pre-rolled tsunami (6.5 over the stage-3 tide's 2 blocks of water,
        // its path 19.8 longer behind the titan), a bubble still holding someone and the sea storm (the risen tide's surface
        // settles as a big move starts); the whirlpool in the storm; the undertow's five waves and its crash in the storm
        Spec seaStorm = Fx2.rain(o, 32, 16, 1200).wind(3, 0, 1.2).density(0.5).seed(4);
        mixes.put("Tide", List.of(Fx2.wave(o.add(0, 0, -19.8), o.add(0, 0, 26.4), 10.5, 8.4, 84).seed(1), seaStorm,
                Fx2.dome(o.add(3, 2, 6), 0.88, 62).height(1.34).with(Fx2.SPHERE).seed(3)));
        mixes.put("Tide whirlpool", List.of(Fx2.whirlpool(o.add(0, 1.9, 0), 14, 58).inner(3.5).seed(6), seaStorm));
        List<Spec> undertow = new ArrayList<>(List.of(seaStorm, Fx2.pool(o.add(0, 1.9, 0), 5.2, 22).inner(1.3).height(0.5).seed(5)));
        for (int n = 0; n < 5; n++) {
            double a = Math.PI * 2 * n / 5;
            undertow.add(Fx2.wave(o.add(Math.cos(a) * 15, 1.9, Math.sin(a) * 15), o.add(Math.cos(a) * 5.2, 1.9, Math.sin(a) * 5.2), 4.0, 1.9, 40)
                    .seed(50 + n));
        }
        mixes.put("Tide undertow", undertow);
        // The Frost Titan's real stage-3 mixes (stage c), with its three glacier walls' crystals standing (600 ticks) and
        // the stage-3 frost left by the spike line: the blizzard (snow, its frost sheet, spikes under two players); the
        // absolute zero (diamond dust, its frost, two players' still zones, both encased); the triple slam's second wave
        // (the first wave's frost and crystals still standing, the ring of crystals bursting out, the shards of both)
        List<Spec> glaciers = new ArrayList<>(), lingering = new ArrayList<>();
        for (int n = 0; n < 3; n++) {
            double a = Math.PI * 2 * n / 3;
            glaciers.add(Fx2.wall(o.add(Math.cos(a) * 3, 3.05, Math.sin(a) * 3), o.add(Math.cos(a) * 14, 3.05, Math.sin(a) * 14), 1.8, 600)
                    .material(Material.ICE).width(1.4).seed(60 + n));
        }
        for (int n = 0; n < 6; n++) lingering.add(Fx2.wall(o.add(2.8 * n, 0, 4), o.add(2.8 * n + 2.8, 0, 4), 2.7, 120).material(Material.ICE).width(0.9).seed(70 + n));
        List<Spec> frost = new ArrayList<>(List.of(Fx2.blizzard(o, 14, 18, 86).wind(8, 0, 7).density(2).seed(6),
                Fx2.pool(o, 9, 70).material(Material.ICE).seed(7),
                Fx2.wall(o.add(4, 0, 3), o.add(5.4, 0, 3), 3.2, 30).material(Material.ICE).width(1).seed(8),
                Fx2.wall(o.add(-4, 0, 3), o.add(-2.6, 0, 3), 3.2, 30).material(Material.ICE).width(1).seed(9)));
        frost.addAll(glaciers);
        frost.addAll(lingering);
        mixes.put("Frost", frost);
        List<Spec> zero = new ArrayList<>(List.of(Fx2.volume(o, 24, 9, 90).material(Material.ICE).wind(0.8, 0, 0.4).density(0.7).seed(11),
                Fx2.pool(o, 5, 90).material(Material.ICE).seed(12)));
        for (int n = 0; n < 4; n++) { // four players still: three crystal clusters at each zone's edge, each encased
            Vec3 z = o.add(6 * Math.cos(n * 1.6), 0, 6 * Math.sin(n * 1.6));
            for (int k = 0; k < 3; k++) {
                double a = k * 2.1;
                Vec3 at = z.add(2 * Math.cos(a), 0, 2 * Math.sin(a)), along = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(0.7);
                zero.add(Fx2.wall(at.subtract(along), at.add(along), 1.3, 20).material(Material.ICE).width(0.8).seed(90 + 3 * n + k));
            }
            zero.add(Fx2.dome(z, 0.9, 30).height(1.5).material(Material.ICE).seed(15 + n));
        }
        zero.addAll(glaciers); // (the spike line's clusters and the shards: TitansFxMixTests, whose distances are real)
        mixes.put("Frost absolute zero", zero);
        List<Spec> slam = new ArrayList<>(List.of(Fx2.pool(o, 4.5, 24).material(Material.ICE).seed(17),
                Fx2.debris(o.add(0, 0.6, 0), o, 3.6, Fx2.Piece.ICE_SHARD, 28).count(15).seed(18),
                Fx2.debris(o.add(0, 0.6, 0), o, 6.8, Fx2.Piece.ICE_SHARD, 28).count(23).seed(19)));
        for (int n = 0; n < 12; n++) { // the first wave's 5 clusters at 3, the second's 7 at 6.5
            double r = n < 5 ? 3 : 6.5, a = Math.PI * 2 * n / (n < 5 ? 5 : 7);
            slam.add(Fx2.wall(o.add(Math.cos(a) * r - 0.9, 0, Math.sin(a) * r), o.add(Math.cos(a) * r + 0.9, 0, Math.sin(a) * r), 2.4, 22)
                    .material(Material.ICE).width(0.9).seed(80 + n));
        }
        slam.addAll(glaciers);
        mixes.put("Frost triple slam", slam);
        // Storm (stage c, its own effects): its storm over the arena (rain of 28 at 1.4), the eye's closing wall and its
        // arcs, bolts from the sky (StormTitanTests.stageThreeMixHoldsAtHigh checks its whole real mix)
        mixes.put("Storm", List.of(com.celestialascent.titans.StormTitan.eyeWallSpec(o).seed(11), Fx2.rain(o, 28, 24, 6000).density(1.4).seed(4),
                bolt, bolt.seed(14), bolt.seed(15), bolt.seed(16), arc, arc.seed(17), arc.seed(18), arc.seed(39), arc.seed(40), arc.seed(41)));
        // Magma (stage c, its own effects): its streams' lava, the heat over its cracks and round it, pools standing, the
        // cataclysm's walls and rock, a molten bomb's splash (MagmaTitanTests.stageThreeMixHoldsAtHigh: its whole real mix)
        Spec stream = Fx2.tube(o.add(3, -0.55, 0), o.add(5.8, -0.55, 0.4), 0.95, 6000).material(Material.LAVA).seed(23);
        Spec fissure = Fx2.wall(o.add(2, 0, 0), o.add(16, 0, 0), 3, 24).width(1.2).material(Material.LAVA).seed(20);
        mixes.put("Magma", List.of(lavaPool, lavaPool.seed(24), lavaPool.seed(25), stream, stream.seed(42), stream.seed(43), stream.seed(44),
                Fx2.embers(o, 16, 4.5, 6000).density(0.9).seed(21), Fx2.embers(o, 4.5, 3.8, 32).density(1.6).seed(45),
                fissure, fissure.seed(46), fissure.seed(47), Fx2.debris(o.add(0, 2, 0), o, 6, Fx2.Piece.LAVA_BOMB, 60).count(6).seed(22),
                Fx2.debris(o.add(0, 2, 0), o, 6, Fx2.Piece.ROCK, 44).count(14).seed(48)));
        mixes.put("Sentinel", List.of(laser, laser.seed(27), laser.seed(28), laser.seed(29), arc, arc.seed(30), arc.seed(31),
                Fx2.debris(o.add(0, 4, 0), o.add(0, 0, 8), 4, Fx2.Piece.ROCK, 60).seed(32), Fx2.debris(o.add(0, 4, 0), o.add(4, 0, 8), 4, Fx2.Piece.ARMOR, 60).seed(33)));
        // the Stars bosses' stage-3 mixes are their real running effects at four players: StarsFxMixTests
        for (var mix : mixes.entrySet()) {
            FxBudget budget = new FxBudget();
            List<FxBudget.Item> l = new ArrayList<>();
            int k = 0;
            for (Spec spec : mix.getValue()) {
                FxBudget.Item it = new FxBudget.Item(spec);
                it.distance = spec.kind() == Fx2.Kind.VOLUME ? 0 : 6 + 3 * k++;
                l.add(it);
            }
            for (int tick = 0; tick < 3; tick++) budget.decide(l, FxQuality.HIGH, est);
            for (FxBudget.Item it : l) {
                check(h, it.quality() == FxQuality.HIGH && !it.silhouette(), mix.getKey() + " stage 3: " + it.spec.kind() + " "
                        + it.spec.material() + " at " + it.quality() + (it.silhouette() ? " (silhouette)" : "") + ", the mix costs "
                        + budget.total() + " of " + FxQuality.HIGH.budget);
            }
        }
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

    /**
     * A cloud funnel frays at its top (Fx2Shapes.funnel: no hard rim, a storm's cloud, not a tub): its body is at most
     * 0.15 on its top row and at least 0.9 at mid height, whole at its foot (a closing wall's hit ring), all round it and
     * through its life; its band is its erosion, in [0, 1]. Any other funnel's body is unchanged, bit for bit (its fade
     * in and out only), and so is the cloud funnel's drawn radius (Fx2Hits.funnelRadius, which its hits read).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "fx2_paint_cloud")
    public static void cloudFunnelFraysAtItsTop(GameTestHelper h) {
        Vec3 o = new Vec3(0.5, 70, 0.5);
        Spec wall = Fx2.funnel(o, 8.5, 7, 80).inner(7.5).material(Material.CLOUD).with(Fx2.COUNTER_CLOCKWISE).closing(0.5).seed(951);
        Spec knot = Fx2.funnel(o, 3.0, 5.5, 60).inner(2.3).material(Material.CLOUD).seed(77);
        double[] out = new double[Fx2Shapes.OUT];
        for (Spec s : List.of(wall, knot)) {
            for (double t = 4; t < s.ticks() - 4; t += 7) {
                for (int i = 0; i < 64; i++) {
                    double u = i / 64.0;
                    Fx2Shapes.surface(s, 0, t, u, 1, out);
                    check(h, out[Fx2Shapes.BODY] <= 0.15, "top row thinned out: " + out[Fx2Shapes.BODY] + " at u " + u + ", t " + t);
                    Fx2Shapes.surface(s, 0, t, u, 0.5, out);
                    check(h, out[Fx2Shapes.BODY] >= 0.9, "mid height whole: " + out[Fx2Shapes.BODY] + " at u " + u + ", t " + t);
                    check(h, out[Fx2Shapes.BAND] >= 0 && out[Fx2Shapes.BAND] <= 1, "erosion in [0, 1]: " + out[Fx2Shapes.BAND]);
                    Fx2Shapes.surface(s, 0, t, u, 0, out);
                    check(h, out[Fx2Shapes.BODY] >= 0.999, "foot whole: " + out[Fx2Shapes.BODY] + " at u " + u + ", t " + t);
                }
            }
        }
        for (Material m : Material.values()) {
            if (m == Material.CLOUD) continue;
            Spec s = Fx2.funnel(o, 6, 8, 60).inner(3).material(m).seed(12);
            for (double t : new double[]{0.5, 2, 10, 33.3, 58, 59.5}) {
                double want = Fx2Shapes.smooth(0, 3, t) * (1 - Fx2Shapes.smooth(s.ticks() - 3, s.ticks(), t));
                for (double v : new double[]{0, 0.4, 0.7, 0.9, 1}) {
                    Fx2Shapes.surface(s, 0, t, 0.37, v, out);
                    check(h, out[Fx2Shapes.BODY] == want, m + " funnel body unchanged at t " + t + ", v " + v + ": " + out[Fx2Shapes.BODY] + " not " + want);
                }
            }
        }
        for (double t = 0; t < wall.ticks(); t += 5) {
            Spec plain = Fx2.funnel(o, 8.5, 7, 80).inner(7.5).material(Material.WATER).with(Fx2.COUNTER_CLOCKWISE).closing(0.5).seed(951);
            check(h, Fx2Hits.funnelRadius(wall, t, 0) == Fx2Hits.funnelRadius(plain, t, 0), "the cloud's hit ring is any funnel's");
        }
        h.succeed();
    }
}
