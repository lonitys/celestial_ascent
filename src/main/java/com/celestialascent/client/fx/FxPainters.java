package com.celestialascent.client.fx;

import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Spec;

/**
 * The painters behind one door: what {@link FxRenderer} draws an effect with, and what the painters' tests drive with a
 * recording {@link FxBackend}. Pure: no game state, only the spec, the time, the quality and form, the backend, and for
 * volumes the warning zones they thin out around ({@link FxThin}) and the view's frustum ({@link FxView}). One instance
 * per thread (the painters keep working arrays).
 */
public final class FxPainters {
    /** Water's colour when nothing else gives one (the plains' water). */
    public static final int DEFAULT_WATER = 0x3F76E4;

    private final SheetPainter sheets = new SheetPainter();
    private final SprayPainter sprays = new SprayPainter();
    private final WaveLipPainter lips = new WaveLipPainter();
    private final CrystalPainter crystals = new CrystalPainter();
    private final BoltPainter bolts = new BoltPainter();
    private final VolumePainter volumes = new VolumePainter();
    private final BeamPainter beams = new BeamPainter();
    private final DebrisPainter debris = new DebrisPainter();
    private final SheetPainter.Mat mat = new SheetPainter.Mat();
    /** The zones volumes thin out around this frame (the renderer's; null: none, as in the tests). */
    private FxThin thin;
    /** The view's frustum this frame (the renderer's; null: nothing culled, as in the tests). */
    private FxView view;

    /** The warning zones volumes thin out around from now on (null: none). */
    public void thin(FxThin zones) {
        thin = zones;
    }

    /** The view's frustum from now on: volumes visit only the cells in it (null: all). */
    public void view(FxView frustum) {
        view = frustum;
    }

    /**
     * The one daylight every painter draws by this frame (0 night, 1 full day; {@code FxRenderer} works it out once a
     * frame with {@link #skyDaylight}). Additive light barely shows against a bright sky, so by day each painter adds its
     * own response: a bolt or arc a wider glow and a dark rim round its core, a deep shade of its own colour
     * ({@code BoltPainter}); a light beam a blended band of its colour under its glow and a fuller core
     * ({@code BeamPainter}); a light tube a band under its own ({@code SheetPainter}); rain darker grey streaks and a
     * denser grey curtain ({@code VolumePainter}: pale rain vanished into a bright sky). At 0 (night, and the tests'
     * default) nothing changes.
     */
    public void daylight(float day) {
        float d = Math.max(0, Math.min(1, day));
        beams.daylight = d;
        sheets.daylight = d;
        bolts.daylight = d;
        volumes.daylight = d;
    }

    /** The fog strength at which a dark fog takes the whole day look away ({@link #skyDaylight}). */
    public static final float GLOOM_FULL = 0.5f;

    /**
     * The daylight curve, one for every painter ({@link #daylight}): {@code (skyDarken - 0.2) / 0.8} of the level's sky
     * brightness ({@code Level.getSkyDarken}: 0.2 at night, 1 at a clear noon, less under rain and thunder), but none
     * where the dimension has no sky light ({@code hasSkyLight} false: the End's fixed time reads noon under its black
     * sky, so its bosses would get the day look in the dark). Then scaled by how much sky the camera sees ({@code skySeen},
     * its block's sky light over 15: under a roof the night look stays) and by the local fog's gloom ({@code fog} its
     * strength, {@code fogRgb} its colour): a dark fog (the storm's slate gloom, void motes) takes the day look away as it
     * thickens toward {@link #GLOOM_FULL}, a bright one (a blizzard's whiteout, light's glints) keeps it.
     */
    public static float skyDaylight(boolean hasSkyLight, float skyDarken, float skySeen, float fog, int fogRgb) {
        if (!hasSkyLight) return 0;
        float day = clamp01((skyDarken - 0.2f) / 0.8f) * clamp01(skySeen);
        float brightest = Math.max((fogRgb >> 16) & 255, Math.max((fogRgb >> 8) & 255, fogRgb & 255)) / 255f;
        float gloom = clamp01(fog / GLOOM_FULL) * clamp01((0.75f - brightest) / 0.5f);
        return day * (1 - gloom);
    }

    private static float clamp01(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    /**
     * What one effect keeps between frames: its bolt's lines for the stroke last drawn, a volume's radius of full density
     * and its veils.
     */
    public static final class Memo {
        final BoltPainter.Cached bolt = new BoltPainter.Cached();
        final VolumePainter.State volume = new VolumePainter.State();
    }

    /**
     * The most vertices an effect draws at a quality and form at any moment of its life: the sum of its painters' upper
     * bounds (the frame's budget counts on it; Fx2PaintTests checks it against what they draw).
     */
    public int estimate(Spec s, FxQuality quality, FxForm form) {
        if (bolt(s.kind())) return BoltPainter.estimate(s, quality, form);
        switch (s.kind()) {
            case VOLUME -> {
                return VolumePainter.estimate(s, quality, form);
            }
            case BEAM -> {
                return BeamPainter.estimate(s, quality, form);
            }
            case DEBRIS -> {
                return DebrisPainter.estimate(s, quality, form);
            }
            default -> { }
        }
        if (!s.kind().isSheet()) return 0;
        return sheets.estimate(s, quality, form) + sprays.estimate(s, quality, form) + crystals.estimate(s, quality, form)
                + lips.estimate(s, quality, form);
    }

    /**
     * Draws one effect {@code t} ticks after its start, faded by {@code fade}, relative to the camera at
     * {@code (cx, cy, cz)}, in {@code light} (packed). {@code waterColor} is the biome's water colour where it stands.
     * Returns a bolt's stroke drawn (for the sky flash), else -1.
     */
    public int paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, int waterColor, Memo memo,
                     double cx, double cy, double cz, int light) {
        if (bolt(s.kind())) return bolts.paint(be, s, t, fade, quality, form, memo.bolt, cx, cy, cz);
        switch (s.kind()) {
            case VOLUME -> {
                volumes.paint(be, s, t, fade, quality, form, cx, cy, cz, light, thin, view, memo.volume);
                return -1;
            }
            case BEAM -> {
                beams.paint(be, s, t, fade, quality, form, cx, cy, cz);
                return -1;
            }
            case DEBRIS -> {
                debris.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
                return -1;
            }
            default -> { }
        }
        if (!s.kind().isSheet()) return -1; // a kind no painter here knows
        sheets.paint(be, s, t, fade, quality, form, SheetPainter.mat(be, s, waterColor, mat), cx, cy, cz, light);
        sprays.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
        crystals.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
        lips.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
        return -1;
    }

    /**
     * Only what a sheet throws off and grows (spray, crystals), for the painters' tests: the qualities' details nest
     * (a lower quality's are exactly some of a higher one's).
     */
    public void paintDetails(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, double cx, double cy,
                             double cz, int light) {
        if (s.kind() == Fx2.Kind.VOLUME || s.kind() == Fx2.Kind.DEBRIS) { // their flakes and pieces are their details
            paint(be, s, t, fade, quality, form, DEFAULT_WATER, new Memo(), cx, cy, cz, light);
            return;
        }
        if (!s.kind().isSheet()) return;
        sprays.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
        crystals.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
        lips.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
    }

    /**
     * The last volume painted's work (tests: its cost is bounded): the cells it visited and the flakes it worked out, and
     * the most of each it may ({@link VolumePainter#MAX_VISIT}; {@link VolumePainter#CANDIDATES} times its cap of quads).
     */
    public int[] volumeWork(Spec s, FxQuality quality, FxForm form) {
        return new int[]{volumes.lastCells, volumes.lastCandidates, VolumePainter.MAX_VISIT,
                VolumePainter.CANDIDATES * VolumePainter.capForTests(s, quality, form)};
    }

    /**
     * The length a wave's drawn profile never exceeds, its body ({@code Fx2Shapes.WAVE_BODY}) or its face (its tiling
     * counts on it; the painters' tests check it).
     */
    public static double waveArcBound(Spec s, int part) {
        return SheetPainter.waveArcBound(s, part);
    }

    private static boolean bolt(Fx2.Kind kind) {
        return kind == Fx2.Kind.BOLT || kind == Fx2.Kind.ARC;
    }
}
