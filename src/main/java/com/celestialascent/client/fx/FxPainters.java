package com.celestialascent.client.fx;

import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Spec;

/**
 * The four painters behind one door: what {@link FxRenderer} draws an effect with, and what the painters' tests drive
 * with a recording {@link FxBackend}. Pure: no game state, only the spec, the time, the quality and form, and the backend.
 * One instance per thread (the painters keep working arrays).
 */
public final class FxPainters {
    /** Water's colour when nothing else gives one (the plains' water). */
    public static final int DEFAULT_WATER = 0x3F76E4;

    private final SheetPainter sheets = new SheetPainter();
    private final SprayPainter sprays = new SprayPainter();
    private final CrystalPainter crystals = new CrystalPainter();
    private final BoltPainter bolts = new BoltPainter();
    private final SheetPainter.Mat mat = new SheetPainter.Mat();

    /** What one effect keeps between frames: its bolt's lines for the stroke last drawn. */
    public static final class Memo {
        final BoltPainter.Cached bolt = new BoltPainter.Cached();
    }

    /**
     * The most vertices an effect draws at a quality and form at any moment of its life: the sum of its painters' upper
     * bounds (the frame's budget counts on it; Fx2PaintTests checks it against what they draw).
     */
    public int estimate(Spec s, FxQuality quality, FxForm form) {
        if (bolt(s.kind())) return BoltPainter.estimate(s, quality, form);
        if (!s.kind().isSheet()) return 0;
        return sheets.estimate(s, quality, form) + sprays.estimate(s, quality, form) + crystals.estimate(s, quality, form);
    }

    /**
     * Draws one effect {@code t} ticks after its start, faded by {@code fade}, relative to the camera at
     * {@code (cx, cy, cz)}, in {@code light} (packed). {@code waterColor} is the biome's water colour where it stands.
     * Returns a bolt's stroke drawn (for the sky flash), else -1.
     */
    public int paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, int waterColor, Memo memo,
                     double cx, double cy, double cz, int light) {
        if (bolt(s.kind())) return bolts.paint(be, s, t, fade, quality, form, memo.bolt, cx, cy, cz);
        if (!s.kind().isSheet()) return -1; // a kind no painter here knows (FX-2 adds its own)
        sheets.paint(be, s, t, fade, quality, form, SheetPainter.mat(be, s, waterColor, mat), cx, cy, cz, light);
        sprays.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
        crystals.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
        return -1;
    }

    /**
     * Only what a sheet throws off and grows (spray, crystals), for the painters' tests: the qualities' details nest
     * (a lower quality's are exactly some of a higher one's).
     */
    public void paintDetails(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, double cx, double cy,
                             double cz, int light) {
        if (!s.kind().isSheet()) return;
        sprays.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
        crystals.paint(be, s, t, fade, quality, form, cx, cy, cz, light);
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
