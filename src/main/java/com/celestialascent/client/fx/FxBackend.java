package com.celestialascent.client.fx;

import com.celestialascent.boss.WarningZone;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Everything the effect painters ({@link SheetPainter}, {@link SprayPainter}, {@link CrystalPainter},
 * {@link BoltPainter}, {@link VolumePainter}, {@link BeamPainter}, {@link DebrisPainter}) and {@link FxRenderer} need from
 * the game's renderer: atlas sprites, quads into five layers, the frame's lifecycle, and the local fog and sky flash. The painters and the renderer are plain math and bookkeeping on top of this, so the port pass
 * (spec §4: 1.20.x, render pipelines from 1.21.5, 26.x) reimplements only a backend; {@link VanillaFxBackend} is the
 * 1.21.1 one.
 *
 * <p>Positions are relative to the camera (the camera at the origin), so camera-facing shapes ({@link #beam}) need no
 * camera. Colours are 0xAARRGGBB, light is vanilla's packed light ({@link #FULL_BRIGHT} for glowing things).
 *
 * <p>One frame, after the translucent blocks: {@link #begin}; the painters' quads; {@link #endSolid}; {@link #endSheets};
 * {@link #zoneOnTop} for each warning zone under a sheet or in a volume, then {@link #endZones}; {@link #endDepth};
 * {@link #endGlow}. The renderer ends every stage even when a painter throws, so no buffer is left half-built. Before the
 * level is drawn (its fog is set up first), {@link #fog} and {@link #flash} say how this frame's fog and sky look.
 */
public interface FxBackend {
    /**
     * Draw layers, in the order a frame draws them:
     * <ol>
     *   <li>{@code SOLID}: opaque, writing depth (debris: rock, ice shards, lava bombs, feathers as cutouts): first, so
     *       what is translucent after it is hidden behind a nearer piece and a piece behind a sheet shows through it;</li>
     *   <li>{@code SHEET}: translucent sheets, their foam, frost and crust, spray, crystals, and the volumes' flakes,
     *       streaks and veils, sorted back to front (a band lies on the same corners as its body and comes right after it,
     *       and the sort is stable, so it stays on top of its own sheet and behind nearer ones); no depth written;</li>
     *   <li>then the warning zones under the sheets ({@link #zoneOnTop}), over the sheets and never hidden by them;</li>
     *   <li>{@code DEPTH}: the sheets' depth alone (no colour), so what comes later stays behind them;</li>
     *   <li>{@code GLOW}: additive (lava glow and cracks, light, lightning, beams, sparkles, embers), depth tested: glow
     *       behind a nearer sheet is hidden, glow on a sheet's own surface uses its corners and passes;</li>
     *   <li>{@code CORE_DEPTH}: the lightning cores' depth, after their glow (clouds and rain stay behind them).</li>
     * </ol>
     * (The ids are not the order: {@code SOLID} came last.)
     */
    enum Layer { SHEET, GLOW, DEPTH, CORE_DEPTH, SOLID }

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

    /** Draws {@link Layer#SOLID} (before the sheets). */
    void endSolid();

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
     * A textured ribbon facing the camera along a polyline of {@code n} points ({@code pts}, x y z each),
     * {@code halfWidth[i]} to each side of point i, coloured {@code centre[i]} along its middle fading to {@code edge[i]}
     * at its sides: the sprite runs across it (u 0 at one side, 1 at the other) and along it by {@code v[i]}, a share of
     * the sprite (0 to 1) at each point, so a scrolling texture is a v that moves. A sprite cannot repeat inside the
     * atlas: where the texture starts a new repeat the caller puts two points in the same place, the first with v 1 and
     * the second with v 0, and the segment between them (v going down) is skipped. Two quads per segment.
     */
    default void texturedBeam(Layer layer, float[] pts, int n, float[] halfWidth, int[] centre, int[] edge, float[] v, Sprite sprite,
                              int light) {
        if (n < 2) return;
        Scratch k = Scratch.get();
        float[] q = k.q;
        int[] c = k.c;
        float[] side = k.side(n * 3);
        for (int i = 0; i < n; i++) {
            int p = Math.max(0, i - 1), x = Math.min(n - 1, i + 1);
            float tx = pts[x * 3] - pts[p * 3], ty = pts[x * 3 + 1] - pts[p * 3 + 1], tz = pts[x * 3 + 2] - pts[p * 3 + 2];
            float px = pts[i * 3], py = pts[i * 3 + 1], pz = pts[i * 3 + 2];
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
        float um = sprite.u(0.5f);
        for (int i = 0; i + 1 < n; i++) {
            int j = i + 1;
            if (v[j] < v[i]) continue; // the texture's seam: two points in one place
            float va = sprite.v(v[i]), vb = sprite.v(v[j]);
            for (int s = -1; s <= 1; s += 2) {
                float ue = s < 0 ? sprite.u0() : sprite.u1();
                put(q, 0, pts[i * 3], pts[i * 3 + 1], pts[i * 3 + 2], um, va);
                put(q, 1, pts[j * 3], pts[j * 3 + 1], pts[j * 3 + 2], um, vb);
                put(q, 2, pts[j * 3] + s * side[j * 3], pts[j * 3 + 1] + s * side[j * 3 + 1], pts[j * 3 + 2] + s * side[j * 3 + 2], ue, vb);
                put(q, 3, pts[i * 3] + s * side[i * 3], pts[i * 3 + 1] + s * side[i * 3 + 1], pts[i * 3 + 2] + s * side[i * 3 + 2], ue, va);
                c[0] = centre[i];
                c[1] = centre[j];
                c[2] = edge[j];
                c[3] = edge[i];
                quad(layer, q, c, light);
            }
        }
    }

    /**
     * A box with eight corners ({@code corners}: x y z each, bit 0 of the index +x, bit 1 +y, bit 2 +z), every face
     * showing the whole sprite.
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

    /**
     * The local fog and tint for the frames from now on, while the camera is inside a volume: its colour (0xRRGGBB) and
     * strength (0 none, 1 the most: the fog closes in to {@link #FOG_NEAREST} blocks and takes the colour). The renderer
     * has faded it in and out and applied the player's {@code fx.fog} setting; the backend applies it to the game's fog.
     */
    default void fog(int rgb, float strength) {}

    /**
     * The fog's flash for the frames from now on (a bolt struck near): 0 none, 1 the most, which brightens the fog colour
     * but never to white ({@link #FLASH_MOST}). The renderer has faded it over its 2 ticks and applied the player's
     * {@code fx.flashes} setting and vanilla's "Hide Lightning Flashes"; it is never depth tested (it is the fog).
     */
    default void flash(float strength) {}

    /**
     * This frame's storm gloom over the sky (0 none, at most {@code FxRenderer.SKY_MOST}): while the camera stands in a
     * storm cloud's rain (the Storm Titan's storm, its downpour), the sky fogs over toward the local fog's slate colour, so
     * it no longer stays bright blue over a storm; the ground's fog is the fog's own (the arena stays readable).
     */
    default void sky(float strength) {}

    /**
     * A strong strike near the camera asks for the game's own lightning sky flash (vanilla's lights the whole world for
     * its two ticks); the renderer asks at most once per {@link FxFlash#SKY_GAP} ticks ({@link FxFlash}), and the backend
     * leaves it out where its fog is skipped (in a fluid, blind or in darkness).
     */
    default void skyFlash() {}

    /**
     * Whether a block is drawn in the world's translucent pass (stained glass, ice, slime): a warning zone under it keeps
     * its lines in the entity pass ({@code FxRenderer.takesOver}). The block models' render-type API is version specific
     * (1.21.5 moves it), so it lives here.
     */
    default boolean translucentBlock(BlockState state) {
        return false;
    }

    // ------------------------------------------------------------------ dev: the GPU's time (the fx_perf gate)

    /**
     * Starts timing the GPU's work on what this frame's stages draw (a GPU timer query around them); false when the
     * backend cannot (no timer queries) or a measurement is still waiting for its result. Dev only: the showcase's
     * fx_perf gate turns it on ({@code FxRenderer.profileGpu}).
     */
    default boolean beginGpuTimer() {
        return false;
    }

    /** Ends the timing begun by {@link #beginGpuTimer}. */
    default void endGpuTimer() {}

    /** A finished measurement's GPU time (nanoseconds, the oldest first), or -1 when none is ready; never waits. */
    default long pollGpuNanos() {
        return -1;
    }

    /** The nearest a volume's fog ever closes in (blocks): the arena stays readable. */
    float FOG_NEAREST = 24;
    /** The most a flash mixes the fog colour toward its pale blue-white (a share, so never white). */
    float FLASH_MOST = 0.38f;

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
