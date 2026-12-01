package com.celestialascent.client.fx;

import com.celestialascent.client.fx.FxBackend.Layer;
import com.celestialascent.client.fx.FxBackend.Sprite;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;

/**
 * Draws the sheets (wave, wall, funnel, whirlpool, tube, pool, dome) as deformable grids over the surfaces of
 * {@link Fx2Shapes}: the vanilla sprites tiled over them (the atlas animates them; the tiling scrolls with the flow),
 * shaded by a fixed sky light and a fresnel term, with a foam or glow band where the shape puts one, a pulsing glow and
 * floating crust on lava, facets and sparkles on ice.
 *
 * <p>Water is coloured by how thick it is (a dark teal body, a turquoise lip light shines through) and how high (darker
 * at its base); its foam lies in the same sorted layer right after its own water, so foam behind a wave stays behind it.
 *
 * <p>A sprite cannot repeat inside the atlas, so the grid gets an extra row or column wherever the tiling crosses a
 * sprite's edge: every cell then lies within one repeat and maps to a piece of the sprite (foam and crust repeat every
 * few of those, so their crossings are among them). {@link #estimate} counts those lines as the painter makes them, so
 * it is a true upper bound of the vertices drawn. Version independent: it only talks to an {@link FxBackend}. One
 * instance per thread (the render thread; the painters' tests).
 */
final class SheetPainter {
    /** Most grid lines per axis, with the tiling's extra lines. */
    private static final int MAX = 200;
    /** Most tile crossings per axis: bigger sheets get bigger tiles. */
    private static final int MAX_TILES = 70;
    /** The light direction for shading (normalised in the static block). */
    private static final float LX, LY, LZ;

    static {
        float l = (float) Math.sqrt(0.3 * 0.3 + 1 + 0.45 * 0.45);
        LX = 0.3f / l;
        LY = 1 / l;
        LZ = 0.45f / l;
    }

    /** How one effect's material looks this frame. */
    static final class Mat {
        Sprite flow, still, band;
        float flowTile, stillTile;
        Layer bodyLayer, bandLayer;
        int tint, bandTint;
        float alpha, bandAlpha;
        boolean lit, bandLit, pulse, sparkle, fresnel;
        Sprite spark;
        /** Water's thickness: a dark untextured layer where it is deep (the vanilla texture alone is 70 % opaque). */
        Sprite deep;
        /** Whether the body writes depth (everything but faint glow). */
        boolean depth = true;
        /** Light: see-through face-on, glowing where seen edge-on (a radiant shell, not a solid one). */
        boolean rimGlow;
        /**
         * Light with {@link Fx2#RIM}: untextured, clear face-on and white-bright edge-on (a fresnel alpha): a big shell of
         * light reads as light against any sky.
         */
        boolean rimMode;
        /** Nebula: thins to clear within a few blocks of the camera (standing in a breath, one sees out of it). */
        boolean nearFade;
        /**
         * Void with {@link Fx2#RIM}: a shell of void clear face-on and dark edge-on, its silhouette glowing violet (the
         * band laid along it): a blast of void reads as a shell, not a tinted lens.
         */
        boolean voidRim;
        /** Light with {@link Fx2#RIM}: how far its rim whitens (1 for white or pale light, less the more saturated its tint). */
        float rimWhite = 1;
        /** Fire: additive flame noise, its colour a ramp along a jet, smoke (the band) off its far end. */
        boolean fire;
        /** Water: its colours by thickness (0xRRGGBB): thin (turquoise), body (ocean), deep (dark teal). */
        boolean water;
        int thin, body, dark;
        /** The band sprite repeats every this many body tiles (a whole number). */
        int bandTiles = 1;
        /**
         * Lava: the closed crust (plates with hairline cracks, lit like rock), the same crust torn into fragments (where it
         * is warmer: drawn under the plates, so the cracks widen as they fade) and the glow in the cracks; repeating every
         * crustTiles body tiles, shifted by crustU and crustV tiles (from the seed: no two effects line up).
         */
        Sprite crust, broken, cracks;
        int crustTiles = 1;
        float crustU, crustV;
        /** Ice: flat-shaded facets, each catching the light its own way. */
        boolean facets;
        /** Dome: how strongly its rim lights up and its face goes clear (a bubble's skin), 0 none. */
        float rim;
        /** Water: how much darker its base is than its crest (a whirlpool's eye: much). */
        float baseDark = 0.22f;
        /** A wave: light through its thin upper water, its lower face a deep wall. */
        boolean wave;
        /** Cloud: lit by the world, darker where it is deep (low on a funnel, the underside), paler on its tops. */
        boolean cloud, cloudFunnel;
    }

    private final double[] us = new double[MAX], vs = new double[MAX], base = new double[MAX];
    private final float[] tu = new float[MAX], tv = new float[MAX], baseT = new float[MAX];
    private final float[] px = new float[MAX * MAX], py = new float[MAX * MAX], pz = new float[MAX * MAX];
    private final float[] body = new float[MAX * MAX], band = new float[MAX * MAX], deep = new float[MAX * MAX],
            crust = new float[MAX * MAX], dark = new float[MAX * MAX];
    private final float[] shade = new float[MAX * MAX], fres = new float[MAX * MAX];
    /** Per point, worked out once (each point is a corner of four cells): body, band, deep, glow and crust colours. */
    private final int[] bodyCol = new int[MAX * MAX], bandCol = new int[MAX * MAX], deepCol = new int[MAX * MAX],
            glowCol = new int[MAX * MAX], crustCol = new int[MAX * MAX], crackCol = new int[MAX * MAX], brokenCol = new int[MAX * MAX],
            foamCol = new int[MAX * MAX], dayCol = new int[MAX * MAX];
    /**
     * How bright the sky is this frame (0 night, 1 full day; {@code FxPainters#daylight}): by day a streak of light (a light
     * tube) lays a band of its colour under its glow, blended, so it still reads against a bright sky.
     */
    float daylight;
    private final double[] out = new double[Fx2Shapes.OUT];
    private final float[] q = new float[20];
    private final int[] col = new int[4];
    private int nu, nv;
    /** {@link #resolution}'s answer: grid lines along u and v before the tiling's extra ones. */
    private int resU, resV;
    /** The facet lattice (high quality's grid cells), fixed in u and v so facets keep their shade as lines come and go. */
    private int latU, latV;
    /** This part's ground height (camera relative) and height scale, for water's height gradient. */
    private float groundY, heightScale;

    /**
     * The most vertices this painter draws for an effect at a quality and form, at any moment of its life (the frame's
     * budget counts on it): per part its grid lines (even lines plus every tile crossing its tiling can make), times its
     * body quads (body and depth; light no depth) and {@link #EXTRA_SHARE} of the extra quads a cell can get (water 3:
     * deep, foam base, foam; lava 5: torn crust, crust, cracks, glow, hot band; ice, light, nebula, void 1: their band; a
     * silhouette none), and ice's sparkles.
     */
    int estimate(Spec s, FxQuality quality, FxForm form) {
        long[] split = estimateSplit(s, quality, form);
        return (int) (split[0] + Math.ceil(split[1] * extraShare(s)) + split[2]);
    }

    /**
     * The most of its cells' extra quads (the deep layer, foam, crust, cracks, glow and band: drawn only where the shape
     * puts them) a sheet draws at once, by kind (wave, wall, funnel, whirlpool, tube, pool, dome), water's and the other
     * materials': the most measured over Fx2PaintTests' shapes and the bosses' stage-3 effects at every quality and form,
     * all through their lives and from five cameras (water 0.53, 0.53, 0.66, 0.63, 0.26, 0.23, 0.63; the others 0.57,
     * 0.55, 0.83, 0.79, 0.44, 0.63, 0.43), a fifth over, never under 0.4. The painters' tests check the estimate against
     * what is drawn.
     */
    private static final double[] WATER_EXTRA = {0.65, 0.65, 0.8, 0.75, 0.4, 0.4, 0.8}, OTHER_EXTRA = {0.7, 0.7, 1, 0.95, 0.55, 0.75, 0.55};

    static double extraShare(Spec s) {
        if (s.kind() == Kind.DOME && s.material() == Fx2.Material.VOID && s.has(Fx2.RIM)) return 1; // its band follows its silhouette
        if (s.kind() == Kind.TUBE && s.material() == Fx2.Material.WATER && s.has(Fx2.TURBULENT)) return 0.75; // foam streaks along it
        int k = switch (s.kind()) {
            case WAVE -> 0;
            case WALL -> 1;
            case FUNNEL -> s.has(Fx2.VORTEX) ? 3 : 2;
            case TUBE -> 4;
            case POOL -> 5;
            case DOME -> 6;
            default -> -1;
        };
        if (k < 0) return 1;
        return (s.material() == Fx2.Material.WATER ? WATER_EXTRA : OTHER_EXTRA)[k];
    }

    /**
     * The estimate's parts (vertices): every cell's body (and its depth), every cell's extra quads at most, ice's glints.
     */
    long[] estimateSplit(Spec s, FxQuality quality, FxForm form) {
        boolean sil = form == FxForm.SILHOUETTE;
        long base = 0, extra = 0, glints = 0;
        for (int part = 0; part < Fx2Shapes.parts(s); part++) {
            boolean foamPart = s.kind() == Kind.WAVE && part == Fx2Shapes.WAVE_FOAM;
            if (foamPart && sil) continue; // a silhouette has no foam
            resolution(s, part, quality);
            int ru = resU, rv = resV;
            bounds(s, part, tile(s.material(), flowing(s, part)));
            int lu = Math.min(MAX, ru + (int) Math.floor(boundU) + 1), lv = Math.min(MAX, rv + (int) Math.floor(boundV) + 1);
            long cells = (long) (lu - 1) * (lv - 1) * 4;
            base += cells * bodyQuads(s, foamPart);
            extra += cells * extraQuads(s, foamPart, form);
            if (s.material() == Fx2.Material.ICE && !sil) glints += sparkleCount(s, part, quality) * 4L;
        }
        return new long[]{base, extra, glints};
    }

    /**
     * A grid cell's body quads: the body and its depth (light: no depth, but a light tube's daylight band); none on a
     * wave's foam part.
     */
    private static int bodyQuads(Spec s, boolean foamPart) {
        if (foamPart) return 0;
        return s.material() == Fx2.Material.LIGHT || s.material() == Fx2.Material.FIRE ? (dayBand(s) ? 2 : 1) : 2;
    }

    /**
     * Whether the sheet lays a daylight band under its glow by day: a streak of light or a jet of fire (a light or fire
     * tube), or a plain dome of light that stands where it swelled (the Sentinel's blasts: additive light alone read as
     * pale glass against a bright sky). Not a spreading one ({@link Fx2#SPREAD}: the Herald's sunburst and wind fronts
     * keep their look), a rimmed one or a ball.
     */
    private static boolean dayBand(Spec s) {
        return (s.material() == Fx2.Material.LIGHT || s.material() == Fx2.Material.FIRE) && s.kind() == Kind.TUBE
                || s.material() == Fx2.Material.LIGHT && s.kind() == Kind.DOME && !s.has(Fx2.RIM) && !s.has(Fx2.SPHERE)
                && !s.has(Fx2.SPREAD);
    }

    /** The most extra quads one grid cell of an effect gets (where the shape puts them). */
    private static int extraQuads(Spec s, boolean foamPart, FxForm form) {
        boolean band = !s.has(Fx2.NO_BAND);
        boolean water = s.material() == Fx2.Material.WATER;
        if (foamPart) return band ? water ? 2 : 1 : 0; // its band only (water: foam base and lace)
        if (form == FxForm.SILHOUETTE || s.material() == Fx2.Material.FIRE) return 0; // fire: no band
        return switch (s.material()) {
            case WATER -> 1 + (band ? 2 : 0); // deep; foam base, foam
            case LAVA -> 4 + (band ? 1 : 0); // torn crust, crust, cracks, glow; hot band
            default -> band ? 1 : 0; // frost or glow band
        };
    }

    /** {@link #bounds}'s answer: the largest ranges of TU and TV (sprite repeats across the part). */
    private double boundU, boundV;

    /**
     * The largest ranges of TU and TV a part's tiling makes over its whole life, for {@link #estimate}: the tile sizes of
     * {@link #paintPart}, with what grows (a wall's height, a jet between its tail and head, a wave's profile, capped at
     * {@link #waveArcBound}) at their most.
     */
    private void bounds(Spec s, int part, double tile) {
        double w = s.width();
        boolean vortex = s.kind() == Kind.FUNNEL && s.has(Fx2.VORTEX);
        switch (s.kind()) {
            case WAVE -> {
                double ut = waveTile(s, tile);
                boundU = 2 * w / ut;
                boundV = part == Fx2Shapes.WAVE_FOAM ? Math.max(1, s.height()) * 2.5 / ut : Math.max(1, waveArcBound(s, part) / ut);
            }
            case WALL -> {
                double lh = Math.hypot(s.to().x - s.from().x, s.to().z - s.from().z);
                double ut = Math.max(tile, Math.max(lh, s.height()) / MAX_TILES);
                boundU = lh / ut;
                boundV = s.height() / ut;
            }
            case FUNNEL -> {
                if (vortex && part == 0) {
                    double ut = Math.max(tile, 2 * Math.PI * w / VORTEX_TILES);
                    boundU = Math.max(1, Math.round(2 * Math.PI * w / ut));
                    boundV = w / ut;
                } else if (vortex) {
                    double r = Math.max(0.3, s.inner()), len = s.from().distanceTo(s.to());
                    double ut = Math.max(tile * 0.5, Math.max(2 * Math.PI * r, len) / MAX_TILES);
                    boundU = Math.max(1, Math.round(2 * Math.PI * r / ut));
                    boundV = len / ut;
                } else if (s.material() == Fx2.Material.CLOUD) {
                    double ut = cloudTile(s, tile);
                    boundU = cloudAround(s, ut);
                    boundV = s.from().distanceTo(s.to()) / (ut * Math.max(CLOUD_SHRINK, Fx2Hits.funnelEnd(s)));
                } else {
                    double r = Math.max(w, s.inner()), len = Math.hypot(s.from().distanceTo(s.to()), w - s.inner());
                    double ut = Math.max(tile, Math.max(2 * Math.PI * r, len) / MAX_TILES);
                    boundU = Math.max(1, Math.round(2 * Math.PI * r / ut));
                    boundV = len / ut;
                }
            }
            case TUBE -> {
                double r = Math.max(w, s.inner()), len = s.from().distanceTo(s.to());
                double ut = Math.max(tile, Math.max(2 * Math.PI * r, len) / MAX_TILES);
                boundU = Math.max(1, Math.round(2 * Math.PI * r / ut));
                boundV = len / ut;
            }
            case POOL -> {
                if (Fx2Shapes.ringGrid(s)) {
                    double ut = ringTile(s, tile);
                    boundU = Math.max(1, Math.round(2 * Math.PI * w / ut));
                    boundV = (w - s.inner()) / ut;
                } else {
                    double ut = Math.max(tile, 2 * w / MAX_TILES);
                    boundU = boundV = 2 * w / ut;
                }
            }
            case DOME -> {
                double ut = Math.max(tile, Math.max(2 * Math.PI * w, Math.PI * (w + s.height())) / MAX_TILES);
                boundU = Math.max(1, Math.round(2 * Math.PI * w / ut));
                boundV = (s.has(Fx2.SPHERE) ? Math.PI : Math.PI / 2) * (w + s.height()) * 0.5 / ut;
            }
            default -> boundU = boundV = 1;
        }
    }

    /** Whether a part's texture flows (the flowing sprite, scrolling) or lies still. */
    private static boolean flowing(Spec s, int part) {
        return s.kind() == Kind.WALL || s.kind() == Kind.FUNNEL || s.kind() == Kind.TUBE
                || (s.kind() == Kind.WAVE && part != Fx2Shapes.WAVE_FOAM);
    }

    /** Blocks per sprite repeat of a material's flowing or still texture (as {@link #mat} sets them). */
    static float tile(Fx2.Material material, boolean flowing) {
        return switch (material) {
            case WATER -> flowing ? 2 : 1;
            case LAVA -> 2;
            case ICE -> 2.5f;
            case LIGHT -> 2;
            case NEBULA -> 4;
            case VOID -> 3;
            case CLOUD -> 5; // big billows: one repeat over 5 blocks
            case FIRE -> 3;
        };
    }

    /**
     * The material's look for one effect this frame, into {@code m}: its sprites, tiling, layers, colours.
     * {@code waterColor} is the biome's water colour where it stands (0xRRGGBB; the spec's colour wins).
     */
    static Mat mat(FxBackend be, Spec s, int waterColor, Mat m) {
        m.spark = m.deep = m.crust = m.broken = m.cracks = null;
        m.pulse = m.sparkle = m.fresnel = m.rimGlow = m.rimMode = m.nearFade = m.water = m.facets = m.wave = m.cloud
                = m.cloudFunnel = m.voidRim = m.fire = false;
        m.depth = true;
        m.bandTiles = m.crustTiles = 1;
        boolean still = s.kind() == Kind.POOL || s.kind() == Kind.DOME;
        m.rim = s.kind() == Kind.DOME ? s.material() == Fx2.Material.ICE ? 0.12f : 0.8f : 0; // ice: a shell, not a bubble
        m.flowTile = tile(s.material(), true);
        m.stillTile = tile(s.material(), false);
        switch (s.material()) {
            case WATER -> {
                m.flow = be.sprite(FxSprites.WATER_FLOW);
                m.still = be.sprite(FxSprites.WATER_STILL);
                m.bodyLayer = Layer.SHEET;
                m.tint = s.color() != 0 ? s.color() : waterColor;
                oceanColors(m, m.tint, s.color() != 0 ? 0.8f : 0.35f);
                m.baseDark = s.kind() == Kind.FUNNEL && s.has(Fx2.VORTEX) ? 0.65f : s.kind() == Kind.WAVE ? 0.45f : 0.22f;
                m.water = true;
                m.wave = s.kind() == Kind.WAVE;
                m.alpha = 1f; // times the texture's own 0.7
                m.lit = true;
                m.fresnel = true;
                m.band = be.sprite(FxSprites.FOAM);
                m.bandLayer = Layer.SHEET; // sorted with its water: foam behind a wave stays behind it
                m.bandTiles = still ? 2 : 1; // the foam's 64 pixels over 2 blocks: fine bubbles
                m.bandTint = 0xF4F9FF;
                m.bandAlpha = 0.97f;
                m.bandLit = true;
                m.deep = be.sprite(FxSprites.WHITE);
            }
            case LAVA -> {
                m.flow = be.sprite(FxSprites.LAVA_FLOW);
                m.still = be.sprite(FxSprites.LAVA_STILL); // still tiling 2: under its crust, half a pool's extra lines
                m.bodyLayer = Layer.SHEET;
                m.tint = s.color() != 0 ? s.color() : 0xFFFFFF;
                m.alpha = 0.97f;
                m.lit = false;
                m.pulse = true;
                m.band = be.sprite(FxSprites.WHITE);
                m.bandLayer = Layer.GLOW;
                m.bandTint = 0xFFB040;
                m.bandAlpha = 0.4f;
                m.bandLit = false;
                m.crust = be.sprite(FxSprites.LAVA_CRUST);
                m.broken = be.sprite(FxSprites.LAVA_BROKEN);
                m.cracks = be.sprite(FxSprites.LAVA_CRACKS);
                m.crustTiles = 4; // one repeat over 8 blocks: plates from half a block to two and a half across
                m.crustU = (float) (Fx2Shapes.hash(s.seed(), 61, 1) * 4);
                m.crustV = (float) (Fx2Shapes.hash(s.seed(), 61, 2) * 4);
            }
            case ICE -> {
                m.flow = m.still = be.sprite(FxSprites.ICE_FX); // clear crystal: veils, bubbles, fracture planes (no blocks)
                m.bodyLayer = Layer.SHEET;
                m.tint = s.color() != 0 ? s.color() : 0xBFE2FF;
                m.alpha = s.kind() == Kind.WALL ? 1f : 0.95f; // a wall's slab thick, frosted ice
                m.lit = true;
                m.fresnel = true;
                m.band = be.sprite(FxSprites.SNOW);
                m.bandLayer = Layer.SHEET; // right after its ice (a stable sort): over its own sheet, behind nearer ones
                m.bandTint = 0xFFFFFF;
                m.bandAlpha = 0.85f;
                m.bandLit = true;
                m.sparkle = true;
                m.spark = be.sprite(FxSprites.SPARK);
                m.facets = true;
            }
            case LIGHT -> {
                m.rimMode = s.has(Fx2.RIM);
                m.rimWhite = 1 - 0.55f * saturation(s.color() != 0 ? s.color() : 0xFFC24A);
                m.flow = m.still = be.sprite(m.rimMode ? FxSprites.WHITE : FxSprites.LIGHT);
                m.bodyLayer = Layer.GLOW;
                m.tint = s.color() != 0 ? s.color() : 0xFFC24A;
                m.alpha = m.rimMode ? 1f : 0.75f;
                m.lit = false;
                m.rimGlow = !m.rimMode;
                m.depth = false; // a shell of light hides nothing behind it
                m.band = be.sprite(FxSprites.WHITE);
                m.bandLayer = Layer.GLOW;
                m.bandTint = 0xFFF2D0;
                m.bandAlpha = 0.5f;
                m.bandLit = false;
            }
            case NEBULA -> { // swirling gas with stars in it, glowing faintly on its own; a rose glow at its edge
                m.flow = m.still = be.sprite(FxSprites.NEBULA);
                m.nearFade = true;
                m.bodyLayer = Layer.SHEET;
                m.tint = s.color() != 0 ? s.color() : 0xFFFFFF;
                m.alpha = 0.88f;
                m.lit = false;
                m.band = be.sprite(FxSprites.WHITE);
                m.bandLayer = Layer.GLOW;
                m.bandTint = 0xE58CFF;
                m.bandAlpha = 0.42f;
                m.bandLit = false;
            }
            case CLOUD -> { // storm cloud: soft slate billows, lit by the world, no band, no glint
                m.flow = m.still = be.sprite(FxSprites.CLOUD);
                m.bodyLayer = Layer.SHEET;
                m.tint = s.color() != 0 ? s.color() : 0xB0B8C2; // a light slate (it read heavy, a darker 0x9AA3AE)
                m.alpha = 0.9f;
                m.lit = true;
                m.cloud = true;
                m.cloudFunnel = s.kind() == Kind.FUNNEL; // dissolves by its frayed top's erosion
                m.band = null;
            }
            case FIRE -> { // flame noise, additive, a colour ramp along a jet going out at its end (no band, no smoke)
                m.fire = true;
                m.flow = m.still = be.sprite(FxSprites.FIRE);
                m.bodyLayer = Layer.GLOW;
                m.tint = s.color() != 0 ? s.color() : 0xFFFFFF;
                m.alpha = 0.95f;
                m.lit = false;
                m.depth = false; // fire hides nothing behind it
                m.band = null; // no smoke band (a smooth band round the jet read as a glass hull): its smoke is the caller's
            }
            case VOID -> { // near-black violet with faint veins; a violet glow at its edge, nothing lights it
                m.voidRim = s.has(Fx2.RIM) && s.kind() == Kind.DOME;
                m.flow = m.still = be.sprite(FxSprites.VOID);
                m.bodyLayer = Layer.SHEET;
                m.tint = s.color() != 0 ? s.color() : 0xFFFFFF;
                m.alpha = 0.96f;
                m.lit = false;
                m.band = be.sprite(FxSprites.WHITE);
                m.bandLayer = Layer.GLOW;
                m.bandTint = 0x9B4DFF;
                m.bandAlpha = 0.5f;
                m.bandLit = false;
            }
        }
        return m;
    }

    /**
     * Water's three colours from its tint (the biome's water colour, or the spec's): pulled toward a clear ocean teal by
     * keeping {@code keep} of the tint (never navy grey), a dark teal for its thick body and a turquoise for its thin lip.
     */
    private static void oceanColors(Mat m, int tint, float keep) {
        float tr = ((tint >> 16) & 255) / 255f, tg = ((tint >> 8) & 255) / 255f, tb = (tint & 255) / 255f;
        float r = keep * tr + (1 - keep) * 0.1f, g = keep * tg + (1 - keep) * 0.68f, b = keep * tb + (1 - keep) * 0.8f;
        m.body = rgb(r, g, b);
        m.thin = rgb(r + (0.5f - r) * 0.65f, g + (1f - g) * 0.65f, b + (0.93f - b) * 0.65f);
        m.dark = rgb(r * 0.22f, g * 0.6f, b * 0.6f); // dark teal, not navy
    }

    /** A colour's saturation (0 grey or white, 1 a pure hue): how much of it a rim of light keeps. */
    static float saturation(int rgb) {
        float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
        float hi = Math.max(r, Math.max(g, b)), lo = Math.min(r, Math.min(g, b));
        return hi <= 1e-4f ? 0 : (hi - lo) / hi;
    }

    private static int rgb(float r, float g, float b) {
        return (Math.round(Math.min(1, r) * 255) << 16) | (Math.round(Math.min(1, g) * 255) << 8) | Math.round(Math.min(1, b) * 255);
    }

    /**
     * Rows along a wave's body (back foot to lip, 8 steps between its profile points) and its face (7 steps under the
     * lip): Fx2Shapes puts the rows closer together toward the lip, where the profile turns, so even low draws the curl
     * and the lip over its barrel; more rows round them off.
     */
    private static int waveRows(int part, FxQuality q) {
        boolean bodyPart = part == Fx2Shapes.WAVE_BODY;
        return switch (q) {
            case LOW -> bodyPart ? 9 : 6;
            case MEDIUM -> bodyPart ? 11 : 8;
            case HIGH -> bodyPart ? 13 : 10;
            case ULTRA -> bodyPart ? 25 : 22;
        };
    }

    /** Grid lines along u and v before the tiling's extra ones, into {@link #resU} and {@link #resV}. */
    private void resolution(Spec s, int part, FxQuality quality) {
        double cell = quality.cell;
        double w = s.width(), h = s.height();
        switch (s.kind()) {
            case WAVE -> {
                resU = lines(2 * w, cell, 4);
                resV = part == Fx2Shapes.WAVE_FOAM ? Math.max(4, quality.rows / 3 + 1) : waveRows(part, quality);
            }
            case WALL -> {
                resU = lines(Math.hypot(s.to().x - s.from().x, s.to().z - s.from().z), cell, 3);
                resV = lines(h, cell, 3);
            }
            case FUNNEL -> {
                if (s.has(Fx2.VORTEX) && part == 0) {
                    resU = quality.around * 3 / 2 + 1;
                    resV = lines(w, cell * 0.45 * Math.max(1, w / VORTEX_REACH), 8); // as many rings past it: linear cost
                } else if (s.has(Fx2.VORTEX)) {
                    resU = Math.max(10, quality.around * 3 / 4) + 1;
                    resV = lines(s.from().distanceTo(s.to()), cell * 0.7, 5);
                } else {
                    resU = quality.around + 1;
                    resV = lines(s.from().distanceTo(s.to()), cell * 1.3, 4);
                }
            }
            case TUBE -> {
                if (s.has(Fx2.TURBULENT)) { // churning: round enough for its lumps, rows close enough for its swelling
                    resU = quality.around + 1;
                    resV = lines(s.from().distanceTo(s.to()), cell * 0.6, 4);
                } else {
                    resU = Math.max(6, quality.around * 2 / 3) + 1;
                    resV = lines(s.from().distanceTo(s.to()), cell, 3);
                }
            }
            case POOL -> {
                if (Fx2Shapes.ringGrid(s)) { // round it (its edge stays round) and across its band (its bright edge stays sharp)
                    resU = lines(2 * Math.PI * w, 2 * cell, 24);
                    resV = lines(w - s.inner(), Math.min(cell, 0.3), 5);
                } else {
                    resU = resV = lines(2 * w, Math.min(cell, w / 3), 3); // at least 7 lines: its round edge stays round
                }
            }
            case DOME -> {
                if (s.material() == Fx2.Material.ICE) {
                    resU = Math.max(7, quality.around * 3 / 5) + 1;
                    resV = Math.max(3, quality.around / (s.has(Fx2.SPHERE) ? 3 : 5) + 1);
                } else {
                    resU = quality.around + 1;
                    resV = Math.max(4, quality.around / (s.has(Fx2.SPHERE) ? 2 : 3) + 1);
                }
            }
            default -> resU = resV = 2;
        }
    }

    /**
     * The length a wave's profile never exceeds, with its ripples: its body (back foot over the crest to the lip) or its
     * face (foot up under the lip to its tip). Its tiling and its estimate count on it.
     */
    static double waveArcBound(Spec s, int part) {
        return (part == Fx2Shapes.WAVE_FACE ? WAVE_ARC_FACE : WAVE_ARC) * s.height() + 1;
    }

    /**
     * Most profile lengths per wave height ({@link #waveArcBound}; measured at most 4.04 for the body and 2.07 for the
     * face, the +1 included, over Fx2PaintTests' shapes).
     */
    private static final double WAVE_ARC = 4.5, WAVE_ARC_FACE = 2.4;

    /** A cloud funnel's tile (blocks per repeat, the same round it and up it): its material's, at most MAX_TILES round it. */
    private static double cloudTile(Spec s, double tile) {
        return Math.max(tile, 2 * Math.PI * 0.5 * (s.width() + s.inner()) / MAX_TILES);
    }

    /**
     * The most a closing cloud funnel's tiles shrink up it with its radius (its rows, and its cost, grow as they do; past
     * this they are a little narrower than tall).
     */
    private static final double CLOUD_SHRINK = 0.5;

    /** A cloud funnel's whole repeats round its middle radius (its start's: they shrink with a closing wall). */
    private static int cloudAround(Spec s, double ut) {
        return (int) Math.max(1, Math.round(2 * Math.PI * 0.5 * (s.width() + s.inner()) / ut));
    }

    /** A wave's tile size (blocks per repeat): never more than {@link #MAX_TILES} across it or up its profile. */
    private static double waveTile(Spec s, double tile) {
        return Math.max(tile, Math.max(2 * s.width(), waveArcBound(s, Fx2Shapes.WAVE_BODY)) / MAX_TILES);
    }

    /**
     * A whirlpool's bowl keeps as many rings from its lip to its eye past this radius (blocks): its rings spread out, so
     * its cost grows with its radius (the turns of the texture round it), not with its area.
     */
    static final double VORTEX_REACH = 6;
    /** Most texture repeats round a whirlpool's bowl (past a radius of about 10 its tiles grow: fewer lines round it). */
    static final int VORTEX_TILES = 32;

    /** Most texture repeats round a ring pool on its ring grid ({@code Fx2Shapes.ringGrid}): a big ring's tiles grow. */
    static final int RING_TILES = 32;

    /** A ring pool's tile size on its ring grid (blocks per repeat). */
    private static double ringTile(Spec s, double tile) {
        return Math.max(tile, 2 * Math.PI * s.width() / RING_TILES);
    }

    private static int lines(double extent, double cell, int min) {
        return (int) Math.max(min, Math.min(100, Math.ceil(extent / cell) + 1));
    }

    /**
     * Draws one sheet effect {@code t} ticks after its start, {@code fade} its fade-out, relative to the camera at
     * {@code (cx, cy, cz)}.
     */
    void paint(FxBackend be, Spec s, double t, float fade, FxQuality quality, FxForm form, Mat m, double cx, double cy, double cz,
               int light) {
        discNear = uprightDisc(s);
        if (discNear) s = facingCamera(s, cx, cy, cz);
        nearSheet = !discNear && !m.nearFade && nearFades(s);
        if (nearSheet && s.kind() == Kind.DOME) fade *= insideDome(s, t, cx, cy, cz);
        double ground = s.kind() == Kind.WAVE ? Fx2Hits.waveFrontPoint(s, t).y : s.from().y;
        groundY = (float) (ground - cy);
        heightScale = (float) Math.max(1, s.kind() == Kind.FUNNEL && s.has(Fx2.VORTEX) ? Fx2Shapes.vortexRim(s)
                : s.kind() == Kind.WAVE ? s.height() * Fx2Shapes.waveSwell(s, t) : s.height());
        for (int part = 0; part < Fx2Shapes.parts(s); part++) {
            if (form == FxForm.SILHOUETTE && s.kind() == Kind.WAVE && part == Fx2Shapes.WAVE_FOAM) continue; // no foam
            paintPart(be, s, part, t, fade, quality, form, m, cx, cy, cz, light);
        }
    }

    private void paintPart(FxBackend be, Spec s, int part, double t, float fade, FxQuality quality, FxForm form, Mat m,
                           double cx, double cy, double cz, int light) {
        resolution(s, part, FxQuality.HIGH);
        latU = Math.max(1, resU - 1);
        latV = Math.max(1, resV - 1);
        resolution(s, part, quality);
        boolean vortex = s.kind() == Kind.FUNNEL && s.has(Fx2.VORTEX);
        boolean closed = Fx2Shapes.closedU(s);
        boolean waveFoam = s.kind() == Kind.WAVE && part == Fx2Shapes.WAVE_FOAM;
        boolean lava = s.material() == Fx2.Material.LAVA, ice = s.material() == Fx2.Material.ICE;
        boolean sil = form == FxForm.SILHOUETTE;
        // an ice wall's crystals stand above its low slab; without them (low, far, silhouette) the slab stands its height
        boolean tallSlab = ice && s.kind() == Kind.WALL && form != FxForm.FULL;
        boolean flowing = flowing(s, part);
        Sprite sprite = flowing ? m.flow : m.still;
        double tile = flowing ? m.flowTile : m.stillTile;
        double w = s.width();
        // ---- the tiling: TU(u) and TV(v) in sprite repeats, the grid lines where they cross a whole number
        double aU, bU = 0, aV = 0, bV = 0;
        boolean arcV = false;
        switch (s.kind()) {
            case WAVE -> {
                double ext = 2 * w, ut = waveTile(s, tile);
                aU = ext / ut;
                if (waveFoam) {
                    aV = Math.max(1, s.height()) * 2.5 / ut;
                } else {
                    arcV = true;
                    bV = -t * (lava ? 0.012 : 0.07); // the water runs up the back and the face into the lip; lava creeps
                }
            }
            case WALL -> {
                double lh = Math.hypot(s.to().x - s.from().x, s.to().z - s.from().z), hn = Fx2Hits.wallHeight(s, t);
                double ut = Math.max(tile, Math.max(lh, s.height()) / MAX_TILES); // its full height: one size all its life
                aU = lh / ut;
                aV = hn / ut;
                bV = ice ? 0 : t * (lava ? 0.03 : 0.12); // falling (ice stands still)
            }
            case FUNNEL -> {
                if (vortex && part == 0) {
                    double r = w, ut = Math.max(tile, 2 * Math.PI * r / VORTEX_TILES); // a big one's tiles grow a little
                    int around = (int) Math.max(1, Math.round(2 * Math.PI * r / ut));
                    aU = around;
                    bU = -Fx2Hits.funnelSpin(s, t) / (2 * Math.PI) * around; // the water turns
                    aV = r / ut;
                    bV = t * (lava ? 0.02 : 0.09); // drawn in to the eye along the spiral
                } else if (vortex) {
                    double r = Math.max(0.3, s.inner()), len = s.from().distanceTo(s.to());
                    double ut = Math.max(tile * 0.5, Math.max(2 * Math.PI * r, len) / MAX_TILES);
                    aU = Math.max(1, Math.round(2 * Math.PI * r / ut));
                    bU = -3 * Fx2Hits.funnelSpin(s, t) / (2 * Math.PI) * aU;
                    aV = len / ut;
                    bV = -t * 0.3; // spun up out of the eye
                } else if (m.cloud) {
                    // cloud: square billows of one tile (5 blocks) round its middle and up its height, shrinking with a
                    // closing wall as its radius does (no stretched streaks), turning with it, drifting up slowly
                    double ut = cloudTile(s, tile);
                    int around = cloudAround(s, ut);
                    aU = around;
                    bU = -Fx2Hits.funnelSpin(s, t) / (2 * Math.PI) * around;
                    aV = s.from().distanceTo(s.to()) / (ut * Math.max(CLOUD_SHRINK, Fx2Hits.closes(s) ? Fx2Hits.funnelScale(s, t) : 1));
                    bV = -t * 0.02;
                } else {
                    double r = Math.max(w, s.inner()), len = Math.hypot(s.from().distanceTo(s.to()), w - s.inner());
                    double ut = Math.max(tile, Math.max(2 * Math.PI * r, len) / MAX_TILES);
                    int around = (int) Math.max(1, Math.round(2 * Math.PI * r / ut));
                    aU = around;
                    // the texture turns with the funnel (a spiral whirl faster, winding into its throat)
                    bU = -Fx2Hits.funnelSpin(s, t) / (2 * Math.PI) * around * (s.has(Fx2.SPIRAL) ? 2.2 : 1);
                    aV = len / ut;
                    bV = t * (s.has(Fx2.SPIRAL) ? 0.3 : 0.08); // drawn down into its eye
                }
            }
            case TUBE -> {
                double r = Math.max(w, s.inner()), len = s.from().distanceTo(s.to());
                double ut = Math.max(tile, Math.max(2 * Math.PI * r, len) / MAX_TILES); // around or along: never past MAX_TILES
                aU = Math.max(1, Math.round(2 * Math.PI * r / ut));
                double head = Fx2Hits.tubeHead(s, t), tail = Fx2Hits.tubeTail(s, t);
                aV = (head - tail) * len / ut;
                bV = tail * len / ut - t * (lava ? 0.12 : m.fire ? 0.6 : 0.35); // rushing toward the head (fire roars)
            }
            case POOL -> {
                if (Fx2Shapes.ringGrid(s)) { // a whole number of repeats round it: no seam
                    double ut = ringTile(s, tile);
                    aU = Math.max(1, Math.round(2 * Math.PI * w / ut));
                    aV = (w - s.inner()) / ut;
                    break;
                }
                double ut = Math.max(tile, 2 * w / MAX_TILES);
                aU = aV = 2 * w / ut;
                bU = (s.from().x - w) / ut; // anchored to the world, like the water blocks around it
                bV = (s.from().z - w) / ut;
                bU -= Math.floor(bU / 4) * 4; // less whole repeats of every layer (1, 2, 4 tiles): exact far out
                bV -= Math.floor(bV / 4) * 4;
                if (lava) { // the crust drifts (Fx2Shapes moves its islands the same way)
                    bU -= Fx2Shapes.poolDriftX(s) * t / ut;
                    bV -= Fx2Shapes.poolDriftZ(s) * t / ut;
                }
            }
            case DOME -> {
                double ut = Math.max(tile, Math.max(2 * Math.PI * w, Math.PI * (w + s.height())) / MAX_TILES);
                aU = Math.max(1, Math.round(2 * Math.PI * w / ut));
                aV = (s.has(Fx2.SPHERE) ? Math.PI : Math.PI / 2) * (w + s.height()) * 0.5 / ut;
            }
            default -> aU = 1;
        }
        if (lava) { // the crust's own offset (a whole number of body tiles: its edges stay on the tiling's lines)
            bU += Math.round(m.crustU);
            bV += Math.round(m.crustV);
        }
        nu = split(us, tu, resU, aU, bU);
        if (arcV) {
            // v by arc length along the middle of the profile, so the texture keeps its size up the curl
            int n0 = resV;
            double len = 0, lx = 0, ly = 0, lz = 0;
            for (int j = 0; j < n0; j++) {
                base[j] = j / (double) (n0 - 1);
                Fx2Shapes.surface(s, part, t, 0.5, base[j], out);
                if (j > 0) len += Math.sqrt(sq(out[0] - lx) + sq(out[1] - ly) + sq(out[2] - lz));
                lx = out[0];
                ly = out[1];
                lz = out[2];
                baseT[j] = (float) len;
            }
            // the tiles up the profile: never more than its bound allows (the estimate counts on it), so a profile
            // longer than its bound (never seen) stretches its texture a little instead
            double ut = waveTile(s, tile), unit = Math.max(ut, len / Math.max(1, waveArcBound(s, part) / ut));
            for (int j = 0; j < n0; j++) baseT[j] = (float) (baseT[j] / unit + bV);
            nv = splitTable(vs, tv, n0);
        } else {
            nv = split(vs, tv, resV, aV, bV);
        }
        // ---- the surface, a column at a time (Fx2Shapes keeps a wave's column values while it walks down one)
        for (int i = 0; i < nu; i++) {
            for (int j = 0; j < nv; j++) {
                Fx2Shapes.surface(s, part, t, us[i], vs[j], out);
                int k = j * nu + i;
                if (tallSlab) { // up from its foot line by the slab's share
                    double foot = s.from().y + (s.to().y - s.from().y) * us[i];
                    out[1] = foot + (out[1] - foot) / Fx2Shapes.ICE_SLAB;
                }
                px[k] = (float) (out[0] - cx);
                py[k] = (float) (out[1] - cy);
                pz[k] = (float) (out[2] - cz);
                body[k] = (float) out[Fx2Shapes.BODY];
                band[k] = (float) out[Fx2Shapes.BAND];
                deep[k] = (float) out[Fx2Shapes.DEEP];
                crust[k] = lava ? terrace((float) out[Fx2Shapes.CRUST]) : (float) out[Fx2Shapes.CRUST];
                dark[k] = (float) out[Fx2Shapes.SHADE];
                nearA[k] = 1;
                if (discNear) { // a rift right at the camera fades out instead of filling the view with its texture's pixels
                    float near = smoothf(DISC_NEAR_GONE, DISC_NEAR_FULL, (float) Math.sqrt(px[k] * px[k] + py[k] * py[k] + pz[k] * pz[k]));
                    body[k] *= near;
                    band[k] *= near;
                    deep[k] *= near;
                } else if (nearSheet) { // a funnel, dome or jet right at the camera thins to clear: no wall of texture
                    float near = smoothf(NEAR_GONE, NEAR_FULL, (float) Math.sqrt(px[k] * px[k] + py[k] * py[k] + pz[k] * pz[k]));
                    nearA[k] = near; // (a fire's smoke thins to clear right at the camera: no glassy shell round a camera in it)
                    if (m.fire) near = FIRE_NEAR_FLOOR + (1 - FIRE_NEAR_FLOOR) * near; // standing in the fire: still in it
                    body[k] *= near;
                    band[k] *= near;
                    deep[k] *= near;
                }
            }
        }
        shadeGrid(closed);
        if (m.fire) fireRamp(s, t, m, fade);
        if (m.voidRim) { // the shell's silhouette glows violet: its band laid along where it is seen edge-on
            for (int k = 0; k < nu * nv; k++) {
                float edge = (float) Math.sqrt(fres[k]);
                band[k] = Math.max(band[k], body[k] * (float) Math.pow(edge, 2.2) * 0.85f);
            }
        }
        // ---- draw
        boolean bodyOn = !waveFoam;
        boolean bandOn = m.band != null && !s.has(Fx2.NO_BAND) && !sil;
        float day = daylight;
        boolean dayOn = bodyOn && !sil && day > 0.01f && dayBand(s);
        Sprite dayWhite = be.sprite(FxSprites.WHITE);
        boolean crustOn = m.crust != null && bodyOn && !sil;
        boolean deepOn = m.deep != null && !sil, pulseOn = m.pulse && !sil;
        boolean yGrad = s.kind() == Kind.WAVE || s.kind() == Kind.WALL || s.kind() == Kind.FUNNEL;
        int bodyLight = m.lit ? light : FxBackend.FULL_BRIGHT, bandLight = m.bandLit ? light : FxBackend.FULL_BRIGHT;
        float pulse = m.pulse ? (float) (0.5 + 0.5 * Math.sin(t * (lava ? 0.12 : 0.22))) : 0;
        for (int j = 0; j < nv; j++) {
            for (int i = 0; i < nu; i++) {
                int k = j * nu + i;
                if (bodyOn) bodyCol[k] = m.water ? waterColor(m, k, fade, yGrad) : bodyColor(m, k, fade);
                if (dayOn) dayCol[k] = m.fire ? argb(day * 0.5f * body[k] * fade * (1 - ramp[k]) * fireEnd[k], ch(bodyRamp[k], 16) * 0.9f,
                        ch(bodyRamp[k], 8) * 0.7f, ch(bodyRamp[k], 0) * 0.5f)
                        : s.kind() == Kind.DOME // a dome of light: its own colour, clear face-on and fuller toward its rim (energy, not glass)
                        ? argb(day * (0.1f + 0.42f * (float) Math.sqrt(fres[k])) * body[k] * fade, ch(m.tint, 16) * 0.8f, ch(m.tint, 8) * 0.7f,
                        ch(m.tint, 0) * 0.9f)
                        : argb(day * 0.6f * body[k] * fade, ch(m.tint, 16) * 0.75f + 0.12f, ch(m.tint, 8) * 0.62f + 0.08f,
                        ch(m.tint, 0) * 0.4f);
                if (bandOn) bandCol[k] = bandColor(m, k, fade);
                if (bandOn && m.water) foamCol[k] = foamBase(m, k, fade);
                if (deepOn) deepCol[k] = deepColor(m, k, fade);
                if (pulseOn) glowCol[k] = glowColor(k, fade, pulse, us[i], vs[j]);
                if (crustOn) {
                    float cool = crust[k], a = body[k] * fade;
                    crustCol[k] = argb(a * smoothf(0.5f, 0.62f, cool), 0.95f, 0.92f, 0.9f);
                    brokenCol[k] = argb(a * smoothf(0.14f, 0.24f, cool), 0.97f, 0.93f, 0.9f);
                    float hot = 1 - cool;
                    crackCol[k] = argb(a * smoothf(0.2f, 0.38f, cool) * (0.22f + 0.78f * hot) * (0.6f + 0.3f * pulse), 1f,
                            0.38f + 0.3f * hot, 0.08f + 0.1f * hot);
                }
            }
        }
        for (int j = 0; j + 1 < nv; j++) {
            float v0 = tv[j], v1 = tv[j + 1];
            for (int i = 0; i + 1 < nu; i++) {
                int a = j * nu + i, b = a + 1, c = a + nu + 1, d = a + nu;
                float u0 = tu[i], u1 = tu[i + 1];
                boolean bodyHere = bodyOn && max4(body, a, b, c, d) * fade > 0.003f;
                if (bodyHere) {
                    corners(a, b, c, d, sprite, u0, u1, v0, v1, 1);
                    if (m.facets) facet(s.seed(), part, i, j, a, b, c, d, fade, m);
                    else colors(bodyCol, a, b, c, d);
                    be.quad(m.bodyLayer, q, col, bodyLight);
                    if (dayOn) {
                        flat(dayWhite);
                        colors(dayCol, a, b, c, d);
                        be.quad(Layer.SHEET, q, col, FxBackend.FULL_BRIGHT);
                        corners(a, b, c, d, sprite, u0, u1, v0, v1, 1);
                    }
                    if (m.depth) {
                        // water, cloud, a rim of void: depth only where it is fairly opaque (a void rim is clear face-on:
                        // writing depth there cut out the glow behind it)
                        if (m.water || m.cloud || m.voidRim) waterDepth();
                        be.quad(Layer.DEPTH, q, col, bodyLight);
                    }
                    if (deepOn && max4(deep, a, b, c, d) > 0.02f) {
                        flat(m.deep);
                        colors(deepCol, a, b, c, d);
                        be.quad(Layer.SHEET, q, col, bodyLight);
                    }
                    if (crustOn && max4(crust, a, b, c, d) > 0.14f) {
                        // rock: lit by the world, dark at night; the torn crust only where the closed one is not whole
                        if (min4(crust, a, b, c, d) < 0.62f) {
                            corners(a, b, c, d, m.broken, u0, u1, v0, v1, m.crustTiles);
                            colors(brokenCol, a, b, c, d);
                            be.quad(Layer.SHEET, q, col, light);
                        }
                        if (max4(crust, a, b, c, d) > 0.5f) {
                            corners(a, b, c, d, m.crust, u0, u1, v0, v1, m.crustTiles);
                            colors(crustCol, a, b, c, d);
                            be.quad(Layer.SHEET, q, col, light);
                        }
                        corners(a, b, c, d, m.cracks, u0, u1, v0, v1, m.crustTiles);
                        colors(crackCol, a, b, c, d);
                        be.quad(Layer.GLOW, q, col, FxBackend.FULL_BRIGHT);
                    }
                    if (pulseOn) {
                        corners(a, b, c, d, sprite, u0, u1, v0, v1, 1);
                        colors(glowCol, a, b, c, d);
                        be.quad(Layer.GLOW, q, col, FxBackend.FULL_BRIGHT);
                    }
                }
                if (bandOn && max4(band, a, b, c, d) * fade > 0.01f) {
                    if (m.water && max4(band, a, b, c, d) > 0.55f) { // dense foam: soft white under the lace
                        flat(m.deep);
                        colors(foamCol, a, b, c, d);
                        be.quad(m.bandLayer, q, col, bandLight);
                    }
                    corners(a, b, c, d, m.band, u0, u1, v0, v1, m.bandTiles);
                    colors(bandCol, a, b, c, d);
                    be.quad(m.bandLayer, q, col, bandLight);
                }
            }
        }
        if (m.sparkle && !sil) sparkles(be, s, part, t, fade, quality, m, cx, cy, cz, tallSlab);
    }

    /**
     * Water's depth quad writes depth only where the water is at least {@link #WATER_DEPTH_FROM} opaque (its texture
     * times its colour): its alpha is scaled so the depth shader's cut at 0.1 falls there. A thick wave hides the glow
     * and the beams behind it; a thin lip, a bubble's clear face or a drained film lets them show through. Lava and ice
     * write depth wherever they show (lava is opaque; frosted ice hides the cracks of lava behind it by design).
     */
    private void waterDepth() {
        float k = 0.1f / WATER_DEPTH_FROM;
        for (int i = 0; i < 4; i++) {
            int a = (int) (((col[i] >>> 24) & 255) * k);
            col[i] = (col[i] & 0xFFFFFF) | (a << 24);
        }
    }

    /** How opaque water must be to write depth (glow and beams behind thinner water show through it). */
    static final float WATER_DEPTH_FROM = 0.42f;

    private static float max4(float[] f, int a, int b, int c, int d) {
        return Math.max(Math.max(f[a], f[b]), Math.max(f[c], f[d]));
    }

    /**
     * Lava's cooling in steps (visual): molten below a quarter, torn crust in the middle, a closed crust above two thirds,
     * each change over a short span, so no wide band of half-faded crust films the lava.
     */
    private static float terrace(float cool) {
        return 0.45f * smoothf(0.22f, 0.32f, cool) + 0.55f * smoothf(0.55f, 0.7f, cool);
    }

    private static float min4(float[] f, int a, int b, int c, int d) {
        return Math.min(Math.min(f[a], f[b]), Math.min(f[c], f[d]));
    }

    /**
     * Grid parameters 0..1 with {@code n0} even lines plus one wherever {@code T = a * p + b} crosses a whole number;
     * {@code ts} gets T at each line (exact whole numbers at the extra ones). Returns the line count.
     */
    private static int split(double[] ps, float[] ts, int n0, double a, double b) {
        int n = 0;
        for (int k = 0; k + 1 < n0 && n < MAX - 1; k++) {
            double p0 = k / (double) (n0 - 1);
            double t0 = a * p0 + b;
            ps[n] = p0;
            ts[n++] = (float) t0;
            if (a <= 1e-9) continue;
            double t1 = a * ((k + 1) / (double) (n0 - 1)) + b;
            for (double m = Math.floor(t0) + 1; m < t1 - 1e-6 && n < MAX - 1; m++) {
                if (m - t0 < 1e-6) continue;
                ps[n] = p0 + (m - t0) / a;
                ts[n++] = (float) m;
            }
        }
        // the last line always lies at 1, even past MAX lines: no hole, and a closed shape's seam meets its start
        ps[n] = 1;
        ts[n++] = (float) (a + b);
        return n;
    }

    /** As {@link #split}, with T given at the even lines in {@link #baseT} (rising), linear between them. */
    private int splitTable(double[] ps, float[] ts, int n0) {
        int n = 0;
        for (int k = 0; k + 1 < n0 && n < MAX - 1; k++) {
            ps[n] = base[k];
            ts[n++] = baseT[k];
            double t0 = baseT[k], t1 = baseT[k + 1];
            if (t1 - t0 <= 1e-9) continue;
            for (double m = Math.floor(t0) + 1; m < t1 - 1e-6 && n < MAX - 1; m++) {
                if (m - t0 < 1e-6) continue;
                ps[n] = base[k] + (base[k + 1] - base[k]) * (m - t0) / (t1 - t0);
                ts[n++] = (float) m;
            }
        }
        ps[n] = base[n0 - 1];
        ts[n++] = baseT[n0 - 1];
        return n;
    }

    /** Normals from the neighbouring grid points; diffuse sky light and a fresnel term per point. */
    private void shadeGrid(boolean closed) {
        for (int j = 0; j < nv; j++) {
            int jp = Math.max(0, j - 1), jn = Math.min(nv - 1, j + 1);
            for (int i = 0; i < nu; i++) {
                int ip, in;
                if (closed) { // the last column is the first again
                    ip = i == 0 ? nu - 2 : i - 1;
                    in = i == nu - 1 ? 1 : i + 1;
                } else {
                    ip = Math.max(0, i - 1);
                    in = Math.min(nu - 1, i + 1);
                }
                int k = j * nu + i;
                float ux = px[j * nu + in] - px[j * nu + ip], uy = py[j * nu + in] - py[j * nu + ip], uz = pz[j * nu + in] - pz[j * nu + ip];
                float vx = px[jn * nu + i] - px[jp * nu + i], vy = py[jn * nu + i] - py[jp * nu + i], vz = pz[jn * nu + i] - pz[jp * nu + i];
                float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
                float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (l < 1e-8f) {
                    nx = 0;
                    ny = 1;
                    nz = 0;
                } else {
                    nx /= l;
                    ny /= l;
                    nz /= l;
                }
                float vl = (float) Math.sqrt(px[k] * px[k] + py[k] * py[k] + pz[k] * pz[k]);
                float facing = vl < 1e-5f ? 1 : Math.abs(nx * px[k] + ny * py[k] + nz * pz[k]) / vl;
                shade[k] = 0.62f + 0.38f * Math.abs(nx * LX + ny * LY + nz * LZ);
                float f = 1 - facing;
                fres[k] = f * f;
            }
        }
    }

    private void colors(int[] from, int a, int b, int c, int d) {
        col[0] = from[a];
        col[1] = from[b];
        col[2] = from[c];
        col[3] = from[d];
    }

    /**
     * The quad's corners with the sprite over tile coordinates (u0..u1, v0..v1), the sprite repeating every
     * {@code every} tiles (a whole number: its edges are among the grid's tile crossings).
     */
    private void corners(int a, int b, int c, int d, Sprite sp, float u0, float u1, float v0, float v1, int every) {
        if (every > 1) {
            u0 /= every;
            u1 /= every;
            v0 /= every;
            v1 /= every;
        }
        float ub = (float) Math.floor(Math.min(u0, u1)), vb = (float) Math.floor(Math.min(v0, v1));
        float fu0 = Math.min(1, u0 - ub), fu1 = Math.min(1, u1 - ub), fv0 = Math.min(1, v0 - vb), fv1 = Math.min(1, v1 - vb);
        put(0, a, sp.u(fu0), sp.v(fv0));
        put(1, b, sp.u(fu1), sp.v(fv0));
        put(2, c, sp.u(fu1), sp.v(fv1));
        put(3, d, sp.u(fu0), sp.v(fv1));
    }

    /** The current quad's corners all on the middle of one sprite (an untextured layer). */
    private void flat(Sprite sp) {
        float du = sp.u(0.5f), dv = sp.v(0.5f);
        for (int k = 0; k < 4; k++) {
            q[k * 5 + 3] = du;
            q[k * 5 + 4] = dv;
        }
    }

    private void put(int corner, int k, float u, float v) {
        int o = corner * 5;
        q[o] = px[k];
        q[o + 1] = py[k];
        q[o + 2] = pz[k];
        q[o + 3] = u;
        q[o + 4] = v;
    }

    /**
     * Water: dark teal where thick, ocean blue in between, turquoise and clearer where thin (a lip, a crest, a film: light
     * shines through it); darker at its base, lighter up its crest; the sky at grazing angles (fresnel). A dome's skin goes
     * clear face-on and bright at its rim.
     */
    private int waterColor(Mat m, int k, float fade, boolean yGrad) {
        float d = deep[k];
        float sh = m.lit ? shade[k] : 1;
        int from, to;
        float f;
        if (d > 0.5f) {
            from = m.body;
            to = m.dark;
            f = (d - 0.5f) * 2;
        } else {
            from = m.thin;
            to = m.body;
            f = d * 2;
        }
        float r = mix(ch(from, 16), ch(to, 16), f), g = mix(ch(from, 8), ch(to, 8), f), b = mix(ch(from, 0), ch(to, 0), f);
        float yf = yGrad ? clamp01((py[k] - groundY) / heightScale) : 0.5f;
        float hk = sh * (1 - m.baseDark + (m.baseDark + 0.1f) * yf) * (1 - 0.6f * dark[k]);
        r *= hk;
        g *= hk;
        b *= hk;
        if (m.wave) { // light through the thin water high on the wave: a turquoise glow under the crest
            float glow = smoothf(0.45f, 0.95f, yf) * (1 - 0.4f * d) * (1 - dark[k]) * 0.6f;
            r += (ch(m.thin, 16) * 1.12f - r) * glow;
            g += (ch(m.thin, 8) * 1.12f - g) * glow;
            b += (ch(m.thin, 0) * 1.05f - b) * glow;
        }
        float white = m.rim > 0 ? (float) Math.sqrt(fres[k]) * 0.8f * m.rim + fres[k] * 0.28f : fres[k] * (m.wave ? 0.45f : 0.28f);
        r += (0.92f - r) * white;
        g += (0.97f - g) * white;
        b += (1f - b) * white;
        float a = m.alpha * body[k] * fade * Math.min(1, 0.68f + 0.32f * d + 0.25f * dark[k] + (m.wave ? 0.3f * (1 - yf) * d : 0));
        if (m.rim > 0) a *= 1 - m.rim + m.rim * (0.3f + 1.1f * (float) Math.sqrt(fres[k]));
        return argb(Math.min(1, a), r, g, b);
    }

    /** The body (lava, ice, light): tinted, lit by the sky light, darker where deep; a touch of sky at grazing angles. */
    private int bodyColor(Mat m, int k, float fade) {
        float dp = deep[k];
        float sh = (m.lit ? shade[k] : 1) * (m.deep != null ? 1 - 0.28f * dp : 1);
        if (m.cloud) sh *= 0.84f + 0.42f * (1 - dp); // self-shadowed: dark where it is deep (its underside), lighter tops
        float r = ch(m.tint, 16) * sh, g = ch(m.tint, 8) * sh, b = ch(m.tint, 0) * sh;
        if (m.crust != null) { // lava: white-hot where molten, a deep red glow under a cooled crust
            float cool = crust[k];
            r *= 1 - 0.32f * cool;
            g *= 1 - 0.72f * cool;
            b *= 1 - 0.85f * cool;
        }
        if (m.fire) { // fire: its ramp's colour, soft at its silhouette, flickering in patches, thinning out to its end
            float flick = 0.72f + 0.28f * (float) Math.sin(fireT * 0.9 + px[k] * 1.7 + pz[k] * 1.3 + py[k] * 2.1);
            return argb(Math.min(1, m.alpha * body[k] * fade * (1 - 0.55f * fres[k]) * flick * (1 - 0.75f * ramp[k] * ramp[k]) * fireEnd[k]),
                    ch(bodyRamp[k], 16), ch(bodyRamp[k], 8), ch(bodyRamp[k], 0));
        }
        if (m.voidRim) { // a shell of void: clear face-on, dark edge-on (its band glows violet along the silhouette)
            float edge = (float) Math.sqrt(fres[k]);
            return argb(Math.min(1, m.alpha * body[k] * fade * (0.06f + 1.15f * (float) Math.pow(edge, 1.6))), r, g, b);
        }
        if (m.rimMode) { // clear face-on, white-bright edge-on (a strongly coloured light keeps more of its colour)
            float edge = (float) Math.sqrt(fres[k]), white = (0.35f + 0.65f * edge) * m.rimWhite;
            r += (1 - r) * white;
            g += (1 - g) * white;
            b += (1 - b) * white;
            return argb(Math.min(1, m.alpha * body[k] * fade * (0.03f + 1.25f * (float) Math.pow(edge, 1.8))), r, g, b);
        }
        float white = m.fresnel ? fres[k] * (0.22f + m.rim * 0.5f) + (1 - dp) * 0.06f : 0;
        r += (1 - r) * white;
        g += (1 - g) * white;
        b += (1 - b) * white;
        float a = m.alpha * body[k] * fade * (m.fresnel ? 0.8f + 0.2f * dp + 0.2f * fres[k] : 1);
        if (m.rimGlow) a *= 0.18f + 0.82f * (float) Math.sqrt(fres[k]);
        if (m.rim > 0) a *= 1 - m.rim + m.rim * (0.4f + 0.8f * (float) Math.sqrt(fres[k]));
        if (m.cloudFunnel) {
            // a cloud funnel dissolves by its erosion (the band) instead of fading evenly: whole where its body is, ragged as it
            // thins (its frayed top, its coming and going); thinner seen edge-on, so its outline is soft
            // (a wide dissolving edge, so its crowns are soft, not spiky; eroded more where seen edge-on, at its silhouette)
            float thr = 1.15f - 1.3f * body[k] * fade + 0.3f * fres[k];
            a = m.alpha * smoothf(thr - 0.3f, thr + 0.3f, band[k]) * (1 - 0.55f * fres[k]);
        }
        if (m.nearFade) a *= near(k);
        return argb(Math.min(1, a), r, g, b);
    }

    /**
     * Ice facets: the cell's own flat normal lights it (one colour for the whole cell), each facet a little brighter or
     * darker than its neighbours, the way a crystal's faces catch the light.
     */
    private void facet(long seed, int part, int i, int j, int a, int b, int c, int d, float fade, Mat m) {
        float ex = px[c] - px[a], ey = py[c] - py[a], ez = pz[c] - pz[a];
        float fx = px[d] - px[b], fy = py[d] - py[b], fz = pz[d] - pz[b];
        float nx = ey * fz - ez * fy, ny = ez * fx - ex * fz, nz = ex * fy - ey * fx;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-8f) {
            nx = 0;
            ny = 1;
            nz = 0;
        } else {
            nx /= l;
            ny /= l;
            nz /= l;
        }
        float lit = Math.abs(nx * LX + ny * LY + nz * LZ);
        // a sharp glint where the facet mirrors the sky light toward the eye
        float cxp = (px[a] + px[c]) * 0.5f, cyp = (py[a] + py[c]) * 0.5f, czp = (pz[a] + pz[c]) * 0.5f;
        float vl = (float) Math.sqrt(cxp * cxp + cyp * cyp + czp * czp);
        float glint = 0;
        if (vl > 1e-4f) {
            float dx = -cxp / vl, dy = -cyp / vl, dz = -czp / vl, nv = nx * dx + ny * dy + nz * dz;
            if (nv < 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
                nv = -nv;
            }
            float rl = (2 * nv * nx - dx) * LX + (2 * nv * ny - dy) * LY + (2 * nv * nz - dz) * LZ;
            glint = rl > 0 ? (float) Math.pow(rl, 20) : 0;
        }
        // keyed on where the cell lies in u and v (high quality's lattice), not on its grid index: a tile line coming
        // or going, or a scrolling one, never changes the facets around it
        int lu = (int) Math.min(latU - 1, Math.floor((us[i] + us[i + 1]) * 0.5 * latU));
        int lv = (int) Math.min(latV - 1, Math.floor((vs[j] + vs[j + 1]) * 0.5 * latV));
        float jitter = (float) Fx2Shapes.hash(seed, 1400 + part, lu * 4099L + lv) - 0.5f;
        float dp = (deep[a] + deep[c]) * 0.5f;
        float sh = 0.45f + 0.55f * lit + 0.32f * jitter;
        // blue depth: thick ice a deeper, more saturated blue
        float r = ch(m.tint, 16) * sh * (1 - 0.45f * dp), g = ch(m.tint, 8) * sh * (1 - 0.18f * dp), bl = ch(m.tint, 0) * sh;
        float fr = (fres[a] + fres[b] + fres[c] + fres[d]) * 0.25f;
        float white = Math.min(1, fr * 0.35f + Math.max(0, jitter) * 0.14f + glint * 0.9f);
        r += (1 - r) * white;
        g += (1 - g) * white;
        bl += (1 - bl) * white;
        float alpha = m.alpha * fade * (body[a] + body[b] + body[c] + body[d]) * 0.25f * (0.74f + 0.3f * fr + 0.3f * glint);
        int cc = argb(Math.min(1, alpha), r, g, bl);
        col[0] = col[1] = col[2] = col[3] = cc;
    }

    /** The deep layer: the darkest colour, as opaque as the material is deep. */
    private int deepColor(Mat m, int k, float fade) {
        float sh = m.lit ? shade[k] : 1;
        int dark = m.water ? m.dark : m.tint;
        float mul = m.water ? 0.8f : 0.3f;
        float r = ch(dark, 16) * sh * mul, g = ch(dark, 8) * sh * mul, b = ch(dark, 0) * sh * mul;
        return argb((m.water ? 0.36f : 0.5f) * deep[k] * body[k] * fade, r, g, b);
    }

    /** Under dense foam (white water, a crest line): smooth white filling the lace's holes, none under thin foam. */
    private int foamBase(Mat m, int k, float fade) {
        float sh = 0.72f + 0.28f * shade[k]; // its shaded side a little grey-blue
        float a = 0.6f * smoothf(0.55f, 1f, band[k]) * fade;
        return argb(a, 0.9f * sh, 0.95f * sh, 1f * sh);
    }

    // ------------------------------------------------------------------ upright discs (rifts)

    /** The sheet being drawn is an {@link #uprightDisc}: it fades out right at the camera. */
    private boolean discNear;
    /**
     * The least an upright disc turns toward the camera (the sine of its angle to the view: its narrowest apparent width
     * is this share of its height, about 0.42): seen edge-on, a rift would read as a spike.
     */
    static final double DISC_MIN_FACING = Math.sin(Math.toRadians(25));
    /** An upright disc is gone this near the camera (blocks) and whole from this far on. */
    static final float DISC_NEAR_GONE = 1.4f, DISC_NEAR_FULL = 4.2f;

    /**
     * Whether a sheet is an upright disc: a funnel (no whirlpool) whose axis is shorter than half its radius and lies
     * mostly flat, a rift standing upright ({@code Fx2.funnelAlong}, the Empire lane's rift sheets). Looks only.
     */
    static boolean uprightDisc(Spec s) {
        if (s.kind() != Kind.FUNNEL || s.has(Fx2.VORTEX)) return false;
        double ax = s.to().x - s.from().x, ay = s.to().y - s.from().y, az = s.to().z - s.from().z;
        double len = Math.sqrt(ax * ax + ay * ay + az * az);
        return len > 1e-6 && len < 0.5 * s.width() && Math.abs(ay) < 0.5 * len;
    }

    /**
     * An upright disc as drawn for a camera at {@code (cx, cy, cz)}: turned about its middle toward the camera just enough
     * that it never faces it at less than {@link #DISC_MIN_FACING} (seen face-on it is as it was; edge-on it opens into an
     * ellipse instead of a spike). Looks only: hits never read it.
     */
    static Spec facingCamera(Spec s, double cx, double cy, double cz) {
        double mx = (s.from().x + s.to().x) * 0.5, my = (s.from().y + s.to().y) * 0.5, mz = (s.from().z + s.to().z) * 0.5;
        double ax = s.to().x - s.from().x, ay = s.to().y - s.from().y, az = s.to().z - s.from().z;
        double half = Math.sqrt(ax * ax + ay * ay + az * az) * 0.5;
        double wx = cx - mx, wy = cy - my, wz = cz - mz, wl = Math.sqrt(wx * wx + wy * wy + wz * wz);
        if (half < 1e-6 || wl < 1e-6) return s;
        ax /= 2 * half;
        ay /= 2 * half;
        az /= 2 * half;
        wx /= wl;
        wy /= wl;
        wz /= wl;
        double dot = ax * wx + ay * wy + az * wz;
        if (Math.abs(dot) >= DISC_MIN_FACING) return s;
        if (dot < 0) { // toward the nearer of its faces
            wx = -wx;
            wy = -wy;
            wz = -wz;
            dot = -dot;
        }
        double px = ax - dot * wx, py = ay - dot * wy, pz = az - dot * wz, pl = Math.sqrt(px * px + py * py + pz * pz);
        if (pl < 1e-6) return s;
        double side = Math.sqrt(1 - DISC_MIN_FACING * DISC_MIN_FACING) / pl;
        double nx = (DISC_MIN_FACING * wx + side * px) * half, ny = (DISC_MIN_FACING * wy + side * py) * half,
                nz = (DISC_MIN_FACING * wz + side * pz) * half;
        return s.ends(new net.minecraft.world.phys.Vec3(mx - nx, my - ny, mz - nz), new net.minecraft.world.phys.Vec3(mx + nx, my + ny, mz + nz));
    }

    private static float smoothf(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3 - 2 * t);
    }

    private int bandColor(Mat m, int k, float fade) {
        float sh = m.bandLit ? 0.8f + 0.2f * shade[k] : 1;
        float r = ch(m.bandTint, 16) * sh, g = ch(m.bandTint, 8) * sh, b = ch(m.bandTint, 0) * sh;
        return argb(m.bandAlpha * band[k] * fade * (m.nearFade ? near(k) : 1), r, g, b);
    }

    // ------------------------------------------------------------------ fire

    /**
     * Per grid point of a fire sheet: how far along its jet (0 its source, 1 its far end), how much of it shows as its
     * end goes out ({@link #FIRE_END}), and its ramp's colour.
     */
    private final float[] ramp = new float[MAX * MAX], fireEnd = new float[MAX * MAX], nearA = new float[MAX * MAX];
    private final int[] bodyRamp = new int[MAX * MAX];
    private double fireT;
    /** How much of a fire sheet still shows right at the camera (standing in a breath, one is still in the fire). */
    static final float FIRE_NEAR_FLOOR = 0.35f;
    /**
     * The fire's colour ramp along its jet: white-yellow, yellow-orange, orange, a deep red, a dark ember going out (drawn
     * additively: its end fades to nothing, no hard edge).
     */
    private static final float[][] FIRE_RAMP = {{0, 1f, 0.97f, 0.78f}, {0.22f, 1f, 0.74f, 0.3f}, {0.48f, 1f, 0.46f, 0.1f},
            {0.74f, 0.86f, 0.2f, 0.04f}, {0.9f, 0.5f, 0.07f, 0.02f}, {1f, 0.2f, 0.03f, 0.01f}};
    /**
     * Over how much of its path (a share, back from its head) a fire's end goes out: its opacity falls to nothing there,
     * at its far end and at its head as it shoots out, so a jet of fire never ends in a hard rim.
     */
    static final float FIRE_END = 0.16f;

    /**
     * A fire sheet's ramp: per grid point how far along its jet it lies (a tube's point along its whole path, so the
     * colour stays where it is as the head shoots out; any other kind its v), its colour on {@link #FIRE_RAMP} times the
     * tint, and its end going out ({@link #FIRE_END}).
     */
    private void fireRamp(Spec s, double t, Mat m, float fade) {
        fireT = t;
        double head = s.kind() == Kind.TUBE ? Fx2Hits.tubeHead(s, t) : 1, tail = s.kind() == Kind.TUBE ? Fx2Hits.tubeTail(s, t) : 0;
        for (int j = 0; j < nv; j++) {
            float f = (float) (tail + (head - tail) * vs[j]);
            int seg = 0;
            while (seg + 2 < FIRE_RAMP.length && f > FIRE_RAMP[seg + 1][0]) seg++;
            float[] a = FIRE_RAMP[seg], b = FIRE_RAMP[seg + 1];
            float w = clamp01((f - a[0]) / (b[0] - a[0]));
            int c = rgb(mix(a[1], b[1], w) * ch(m.tint, 16), mix(a[2], b[2], w) * ch(m.tint, 8), mix(a[3], b[3], w) * ch(m.tint, 0));
            float out = smoothf(0, FIRE_END, (float) (head - f));
            for (int i = 0; i < nu; i++) {
                int k = j * nu + i;
                ramp[k] = f;
                fireEnd[k] = out;
                bodyRamp[k] = c;
            }
        }
    }

    // ------------------------------------------------------------------ near the camera (funnels, domes, jets)

    /** The sheet being drawn thins to clear near the camera ({@link #nearFades}). */
    private boolean nearSheet;
    /** A funnel, dome or jet is gone this near the camera (blocks) and whole from this far on (the nebula's own near fade). */
    static final float NEAR_GONE = 1.5f, NEAR_FULL = 5f;
    /** How much of a dome shows to a camera deep inside it (it thins toward this as the camera goes in). */
    static final float INSIDE_DOME = 0.3f;

    /**
     * Whether a sheet thins to clear within a few blocks of the camera ({@link #NEAR_GONE} to {@link #NEAR_FULL}): a funnel
     * (not a whirlpool: one stands in its bowl) or a dome at least {@link #NEAR_SIZE} wide, or a jet off the ground (its
     * source higher than its end: a breath, a water jet; a sunk stream or a geyser rising under a flier stays whole), so a camera in a
     * breath, beside a vortex or inside a shell sees out of it instead of a wall of texture (a small thing, a thrown disc
     * or a bubble round one creature, stays whole: it never fills the view). Waves, walls and pools stay whole (one stands
     * on a pool; a wave's face is the thing to read). Nebula has its own (the same distances). Looks only.
     */
    static boolean nearFades(Spec s) {
        return switch (s.kind()) {
            case FUNNEL -> !s.has(Fx2.VORTEX) && Math.max(s.width(), s.inner()) >= NEAR_SIZE;
            case DOME -> s.width() >= NEAR_SIZE;
            case TUBE -> s.from().y - s.to().y > 0.5; // a jet off the ground, aimed down and out (a breath, a jet)
            default -> false;
        };
    }

    /** The least radius of a funnel or dome that thins near the camera (blocks). */
    static final double NEAR_SIZE = 1.5;

    /**
     * How much of a dome shows to a camera at {@code (cx, cy, cz)}: all from outside, thinning to {@link #INSIDE_DOME} as
     * the camera goes inside its shell (over the outer fifth of its radius), so a camera inside a blast sees through it.
     */
    static float insideDome(Spec s, double t, double cx, double cy, double cz) {
        double sc = Fx2Hits.domeScale(s, t);
        if (!(sc > 1e-4)) return 1;
        boolean sphere = s.has(Fx2.SPHERE);
        double oy = s.from().y + (sphere ? s.height() : 0);
        double dy = cy - oy;
        if (!sphere && dy < -0.5) return 1; // under a dome's foot: outside it
        double rw = Math.max(0.1, s.width() * sc), rh = Math.max(0.1, s.height() * sc);
        double rho = Math.sqrt(sq((cx - s.from().x) / rw) + sq(Math.max(0, sphere ? Math.abs(dy) : dy) / rh) + sq((cz - s.from().z) / rw));
        return 1 - (1 - INSIDE_DOME) * (1 - smoothf(0.8f, 1f, (float) rho));
    }

    /** How much of a nebula sheet shows at grid point k: none within 1.5 blocks of the camera, all from 5 blocks out. */
    private float near(int k) {
        float d = (float) Math.sqrt(px[k] * px[k] + py[k] * py[k] + pz[k] * pz[k]);
        return smoothf(1.5f, 5f, d);
    }

    /** Lava's pulsing glow: the whole sheet breathes, unevenly, brighter at its band, dimmer under its crust. */
    private int glowColor(int k, float fade, float pulse, double u, double v) {
        float patch = (float) (0.5 + 0.5 * Fx2Shapes.noise(u * 7, v * 5, pulse * 0.6, 99));
        float a = ((0.03f + 0.06f * pulse * patch) * (1 - 0.9f * crust[k]) + 0.2f * band[k]) * body[k] * fade;
        return argb(a, 1f, 0.5f + 0.25f * band[k], 0.16f + 0.2f * band[k]);
    }

    /**
     * Ice's glint candidates on one part: about two fifths of high quality's grid points, at most 240 (the far side's are
     * hidden by the near side's depth, so about as many show as when every grid point could glint). Each quality keeps the
     * candidates whose hash lies under its share (low a sixth of ultra's), so a lower quality only drops glints and never
     * moves one.
     */
    private int sparkleCandidates(Spec s, int part) {
        resolution(s, part, FxQuality.HIGH);
        return (int) Math.max(4, Math.min(240, Math.round(0.92 * resU * resV)));
    }

    private static boolean sparkleKept(Spec s, int part, int i, FxQuality quality) {
        return Fx2Shapes.hash(s.seed(), 1300 + part, i) < quality.sparkle / FxQuality.ULTRA.sparkle;
    }

    /** How many glints a part can show at once at a quality (all its kept candidates), for {@link #estimate}. */
    private int sparkleCount(Spec s, int part, FxQuality quality) {
        int n = sparkleCandidates(s, part), kept = 0;
        for (int i = 0; i < n; i++) if (sparkleKept(s, part, i, quality)) kept++;
        return kept;
    }

    /**
     * Ice: glints that flare and fade at fixed points of the sheet (hashed u and v, not grid points: the grid's lines move
     * as its tiling scrolls), a few at a time; each pulled a little toward the eye, so the ice's own depth does not cut it.
     */
    private void sparkles(FxBackend be, Spec s, int part, double t, float fade, FxQuality quality, Mat m,
                          double cx, double cy, double cz, boolean tallSlab) {
        Sprite sp = m.spark;
        float uc = sp.u(0), uc1 = sp.u(1), vc = sp.v(0), vc1 = sp.v(1);
        int n = sparkleCandidates(s, part);
        long seed = s.seed();
        for (int i = 0; i < n; i++) {
            if (!sparkleKept(s, part, i, quality)) continue;
            double phase = Math.sin(t * 0.45 + Fx2Shapes.hash(seed, 1310 + part, i) * 400);
            if (phase < 0.55) continue;
            double su = Fx2Shapes.hash(seed, 1320 + part, i);
            Fx2Shapes.surface(s, part, t, su, Fx2Shapes.hash(seed, 1330 + part, i), out);
            float bk = (float) out[Fx2Shapes.BODY];
            if (bk * fade < 0.2f) continue;
            if (tallSlab) {
                double foot = s.from().y + (s.to().y - s.from().y) * su;
                out[1] = foot + (out[1] - foot) / Fx2Shapes.ICE_SLAB;
            }
            float glow = (float) ((phase - 0.55) / 0.45) * bk * fade;
            float size = 0.09f + 0.12f * glow;
            float x = (float) (out[0] - cx), y = (float) (out[1] - cy), z = (float) (out[2] - cz);
            float l = (float) Math.sqrt(x * x + y * y + z * z);
            if (l < 0.6f) continue;
            float pull = Math.min(0.4f, size * 1.6f + 0.04f) / l; // toward the eye
            x -= x * pull;
            y -= y * pull;
            z -= z * pull;
            l *= 1 - pull;
            // right = view x up, up' = right x view
            float rx = -z / l, rz = x / l, rl = (float) Math.sqrt(rx * rx + rz * rz);
            if (rl < 1e-4f) continue;
            rx /= rl;
            rz /= rl;
            float ux = -(rz * y / l), uy = rz * x / l - rx * z / l, uz = rx * y / l;
            rx *= size;
            rz *= size;
            ux *= size;
            uy *= size;
            uz *= size;
            set(0, x - rx - ux, y - uy, z - rz - uz, uc, vc1);
            set(1, x + rx - ux, y - uy, z + rz - uz, uc1, vc1);
            set(2, x + rx + ux, y + uy, z + rz + uz, uc1, vc);
            set(3, x - rx + ux, y + uy, z - rz + uz, uc, vc);
            int c = argb(Math.min(1, glow * 1.3f), 0.9f, 0.97f, 1f);
            col[0] = col[1] = col[2] = col[3] = c;
            be.quad(Layer.GLOW, q, col, FxBackend.FULL_BRIGHT);
        }
    }

    private void set(int corner, float x, float y, float z, float u, float v) {
        int o = corner * 5;
        q[o] = x;
        q[o + 1] = y;
        q[o + 2] = z;
        q[o + 3] = u;
        q[o + 4] = v;
    }

    static int argb(float a, float r, float g, float b) {
        return (clamp255(a) << 24) | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
    }

    private static float ch(int rgb, int shift) {
        return ((rgb >> shift) & 255) / 255f;
    }

    private static float mix(float a, float b, float f) {
        return a + (b - a) * f;
    }

    private static float clamp01(float f) {
        return f < 0 ? 0 : f > 1 ? 1 : f;
    }

    private static int clamp255(float f) {
        return Math.max(0, Math.min(255, Math.round(f * 255)));
    }

    private static double sq(double x) {
        return x * x;
    }
}
