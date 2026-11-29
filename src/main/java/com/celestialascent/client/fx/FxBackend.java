package com.celestialascent.client.fx;

import com.celestialascent.boss.WarningZone;

/**
 * Everything the effect painters ({@link SheetPainter}, {@link SprayPainter}, {@link CrystalPainter},
 * {@link BoltPainter}) and {@link FxRenderer} need from the game's renderer: atlas sprites, quads into four layers, and
 * the frame's lifecycle. The painters and the renderer are plain math and bookkeeping on top of this, so the port pass
 * (spec §4: 1.20.x, render pipelines from 1.21.5, 26.x) reimplements only a backend; {@link VanillaFxBackend} is the
 * 1.21.1 one.
 *
 * <p>Positions are relative to the camera (the camera at the origin), so camera-facing shapes ({@link #beam}) need no
 * camera. Colours are 0xAARRGGBB, light is vanilla's packed light ({@link #FULL_BRIGHT} for glowing things).
 *
 * <p>One frame, after the translucent blocks: {@link #begin}; the painters' quads; {@link #endSheets};
 * {@link #zoneOnTop} for each warning zone under a sheet, then {@link #endZones}; {@link #endDepth}; {@link #endGlow}.
 * The renderer ends every stage even when a painter throws, so no buffer is left half-built.
 */
public interface FxBackend {
    /**
     * Draw layers, in the order a frame draws them:
     * <ol>
     *   <li>{@code SHEET}: translucent sheets, their foam, frost and crust, spray, crystals, sorted back to front (a
     *       band lies on the same corners as its body and comes right after it, and the sort is stable, so it stays on
     *       top of its own sheet and behind nearer ones); no depth written;</li>
     *   <li>then the warning zones under the sheets ({@link #zoneOnTop}), over the sheets and never hidden by them;</li>
     *   <li>{@code DEPTH}: the sheets' depth alone (no colour), so what comes later stays behind them;</li>
     *   <li>{@code GLOW}: additive (lava glow and cracks, light, lightning, sparkles, embers), depth tested: glow behind
     *       a nearer sheet is hidden, glow on a sheet's own surface uses its corners and passes;</li>
     *   <li>{@code CORE_DEPTH}: the lightning cores' depth, after their glow (clouds and rain stay behind them).</li>
     * </ol>
     */
    enum Layer { SHEET, GLOW, DEPTH, CORE_DEPTH }

    /** Block light 15, sky light 15. */
    int FULL_BRIGHT = 0xF000F0;

    /** A sprite's rectangle in the texture the layers draw with. */
    record Sprite(float u0, float v0, float u1, float v1) {
        public float u(float f) {
            return u0 + (u1 - u0) * f;
        }

        public float v(float f) {
            return v0 + (v1 - v0) * f;
        }
    }

    // ------------------------------------------------------------------ the frame

    /** A new frame: counters reset, sprites looked up again (a resource reload moves them). */
    void begin();

    /** The sprite of a block-atlas texture, e.g. {@code "minecraft:block/water_still"}. */
    Sprite sprite(String id);

    /**
     * One quad: {@code q} holds four corners in order around it, five floats each (x, y, z, u, v), {@code argb} their
     * colours.
     */
    void quad(Layer layer, float[] q, int[] argb, int light);

    /** Vertices drawn since the frame began. */
    int vertices();

    /** Draws {@link Layer#SHEET}. */
    void endSheets();

    /**
     * Draws the lines (rim, the fill's front) of a warning zone lying under a sheet, at {@code (x, y, z)} relative to the
     * camera, on top of the sheets drawn so far (they wrote no depth yet); blocks and creatures still hide them.
     */
    void zoneOnTop(WarningZone zone, double x, double y, double z, float partialTick);

    /** Draws the zones handed to {@link #zoneOnTop} (only those). */
    void endZones();

    /** Writes {@link Layer#DEPTH}, after the zones. */
    void endDepth();

    /** Draws {@link Layer#GLOW}, then writes {@link Layer#CORE_DEPTH}. */
    void endGlow();

    // ------------------------------------------------------------------ shapes on top of quads

    /**
     * A strip of quads between two rows of {@code n} corners ({@code a[i]} and {@code b[i]} five floats each, at
     * {@code i * 5}): quad i joins a[i], a[i+1], b[i+1], b[i].
     */
    default void quadStrip(Layer layer, int n, float[] a, float[] b, int[] colorA, int[] colorB, int light) {
        Scratch k = Scratch.get();
        float[] q = k.q;
        int[] c = k.c;
        for (int i = 0; i + 1 < n; i++) {
            System.arraycopy(a, i * 5, q, 0, 5);
            System.arraycopy(a, (i + 1) * 5, q, 5, 5);
            System.arraycopy(b, (i + 1) * 5, q, 10, 5);
            System.arraycopy(b, i * 5, q, 15, 5);
            c[0] = colorA[i];
            c[1] = colorA[i + 1];
            c[2] = colorB[i + 1];
            c[3] = colorB[i];
            quad(layer, q, c, light);
        }
    }

    /**
     * A ribbon facing the camera along a polyline of {@code n} points ({@code pts}, x y z each), {@code halfWidth[i]}
     * to each side of point i: {@code centre} along the line fading to {@code edge} at its sides (glow), one sprite
     * texel stretched over it. Two quads per segment.
     */
    default void beam(Layer layer, float[] pts, int n, float[] halfWidth, int centre, int edge, Sprite sprite, int light) {
        if (n < 2) return;
        float u = sprite.u(0.5f), v = sprite.v(0.5f);
        Scratch k = Scratch.get();
        float[] q = k.q;
        int[] c = k.c;
        float[] side = k.side(n * 3);
        for (int i = 0; i < n; i++) {
            int p = Math.max(0, i - 1), x = Math.min(n - 1, i + 1);
            float tx = pts[x * 3] - pts[p * 3], ty = pts[x * 3 + 1] - pts[p * 3 + 1], tz = pts[x * 3 + 2] - pts[p * 3 + 2];
            float px = pts[i * 3], py = pts[i * 3 + 1], pz = pts[i * 3 + 2];
            // across the line and across the view: tangent x (camera to point)
            float sx = ty * pz - tz * py, sy = tz * px - tx * pz, sz = tx * py - ty * px;
            float l = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (l < 1e-6f) {
                sx = 1;
                sy = sz = 0;
                l = 1;
            }
            side[i * 3] = sx / l * halfWidth[i];
            side[i * 3 + 1] = sy / l * halfWidth[i];
            side[i * 3 + 2] = sz / l * halfWidth[i];
        }
        for (int i = 0; i + 1 < n; i++) {
            for (int s = -1; s <= 1; s += 2) { // each half: centre line to one edge
                int j = i + 1;
                put(q, 0, pts[i * 3], pts[i * 3 + 1], pts[i * 3 + 2], u, v);
                put(q, 1, pts[j * 3], pts[j * 3 + 1], pts[j * 3 + 2], u, v);
                put(q, 2, pts[j * 3] + s * side[j * 3], pts[j * 3 + 1] + s * side[j * 3 + 1], pts[j * 3 + 2] + s * side[j * 3 + 2], u, v);
                put(q, 3, pts[i * 3] + s * side[i * 3], pts[i * 3 + 1] + s * side[i * 3 + 1], pts[i * 3 + 2] + s * side[i * 3 + 2], u, v);
                c[0] = c[1] = centre;
                c[2] = c[3] = edge;
                quad(layer, q, c, light);
            }
        }
    }

    /**
     * A box with eight corners ({@code corners}: x y z each, bit 0 of the index +x, bit 1 +y, bit 2 +z), every face
     * showing the whole sprite (FX-2's debris).
     */
    default void cube(Layer layer, float[] corners, Sprite sprite, int argb, int light) {
        Scratch k = Scratch.get();
        float[] q = k.q;
        int[] c = k.c;
        c[0] = c[1] = c[2] = c[3] = argb;
        for (int[] f : Scratch.FACES) {
            put(q, 0, corners[f[0] * 3], corners[f[0] * 3 + 1], corners[f[0] * 3 + 2], sprite.u0(), sprite.v0());
            put(q, 1, corners[f[1] * 3], corners[f[1] * 3 + 1], corners[f[1] * 3 + 2], sprite.u1(), sprite.v0());
            put(q, 2, corners[f[2] * 3], corners[f[2] * 3 + 1], corners[f[2] * 3 + 2], sprite.u1(), sprite.v1());
            put(q, 3, corners[f[3] * 3], corners[f[3] * 3 + 1], corners[f[3] * 3 + 2], sprite.u0(), sprite.v1());
            quad(layer, q, c, light);
        }
    }

    /** Local fog and tint while the camera is inside a volume (FX-2); nothing yet. */
    default void fog(int rgb, float strength) {}

    private static void put(float[] q, int k, float x, float y, float z, float u, float v) {
        q[k * 5] = x;
        q[k * 5 + 1] = y;
        q[k * 5 + 2] = z;
        q[k * 5 + 3] = u;
        q[k * 5 + 4] = v;
    }

    /** The default shapes' working arrays, one set per thread (the render thread; tests on the server thread). */
    final class Scratch {
        static final int[][] FACES = {{0, 2, 6, 4}, {1, 5, 7, 3}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 6, 7, 5}};
        private static final ThreadLocal<Scratch> LOCAL = ThreadLocal.withInitial(Scratch::new);
        final float[] q = new float[20];
        final int[] c = new int[4];
        private float[] side = new float[3 * 64];

        private Scratch() {}

        static Scratch get() {
            return LOCAL.get();
        }

        float[] side(int n) {
            if (side.length < n) side = new float[n];
            return side;
        }
    }
}
