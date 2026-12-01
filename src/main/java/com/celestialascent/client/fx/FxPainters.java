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
     * How bright the sky is this frame (0 night, 1 full day; {@code FxRenderer} from the level's sky darkening): light
     * beams and streaks get a daylight boost ({@code BeamPainter}, {@code SheetPainter}) so they still read against a
     * bright sky. 0 by default.
     */
    public void daylight(float day) {
        beams.daylight = Math.max(0, Math.min(1, day));
        sheets.daylight = beams.daylight;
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
