package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CarpetCut;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ZoneGround;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Draws a {@link WarningZone} as a decal just above the ground, in four layers:
 * <ol>
 *   <li>base: the whole zone, the accent darkened, so the area shows from its first tick (and darkens snow);</li>
 *   <li>fill: the share {@code age / life} of the zone, growing from the centre (from the origin for a line, from
 *       the apex for a cone, outward from the inner edge for a ring), brighter toward its front;</li>
 *   <li>crest: a bright band at the fill's front with a faint shadow ahead of it;</li>
 *   <li>rim: around the outline, a dark outer edge with a bright line inside it, so the zone reads on snow, sand and
 *       quartz as well as on dark stone and at night. In the last {@value #PULSE_TICKS} ticks it dips and pulses
 *       twice, the last peak on the hit.</li>
 * </ol>
 * A steady zone (lingering hazard) shows base, full fill and rim from the start, without crest or pulse, fades in
 * over its first {@value #FADE_IN_TICKS} ticks and out over its last {@value #PULSE_TICKS}. A moving zone (one step
 * of a sweep, re-made every few ticks) is steady without either fade, at full strength from its first tick to its
 * last, and is no longer drawn once the next step has taken over (WarningZone#handedOver), so overlapping steps never
 * show twice. The crest and rim are strips of constant world width cut from the 1-D profiles in
 * textures/entity/warning_zone.png (tools/art/gen_warning.py), so a 1-block spot and a 12-block circle get the same
 * crisp edge. A zone reaching past {@value #CARPET_REACH} blocks over uneven ground is laid like a carpet: every
 * piece is cut along the block columns and drawn flat on its column's surface ({@link ZoneGround}), with a riser up
 * each step of at most {@value #MAX_RISER} block so the zone folds over the edge; deeper drops (crater walls,
 * pillars) stay open. Exact on blocky terrain, no slopes or shards. Over flat ground it is drawn in one piece. A zone
 * drawn over the gaps (WarningZone#isThroughGaps: a column that strikes deeper than the zone's usual reach below) lays
 * its columns without ground (a gap between islands, a pit, a wall) flat at its own height instead of leaving them
 * open, so it stands over the gap too and a player under it sees it from below; every other zone is drawn as ever.
 * Full bright and translucent, both faces drawn (no culling); the layer constants are mirrored in gen_warning.py's
 * preview.
 */
public class WarningZoneRenderer extends EntityRenderer<WarningZone> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/warning_zone.png");

    /**
     * Translucent without depth writes, full bright (the beacon-beam shader: no lighting, no alpha cut-off, fog),
     * pulled a constant share toward the camera (view-offset layering, like block outlines) so neither the flat pieces
     * nor the risers z-fight the blocks they lie on. The quads keep their submission order (no sorting): the layers
     * lie in one plane and must draw base, fill, crest, rim.
     */
    private static final RenderType TYPE = RenderType.create(CelestialAscent.MODID + "_warning_zone", DefaultVertexFormat.BLOCK,
            VertexFormat.Mode.QUADS, 4096, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_BEACON_BEAM_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(TEXTURE, true, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                    .createCompositeState(false));

    /** Height of the decal above the ground. */
    private static final float LIFT = 0.02f;
    private static final int PULSE_TICKS = 5;
    private static final float FADE_IN_TICKS = 3;
    /** A zone the client still has this long after its life (removal packet late) is no longer drawn. */
    private static final int LINGER_TICKS = 3;

    /**
     * A strip profile in the texture: its row ({@code v}) and the world widths it was drawn for, outside and inside
     * the line it follows. A strip that has to be narrower is cut, not squeezed.
     */
    private record Band(float v, float out, float in) {}

    private static final Band RIM = new Band(8 / 64f, 0.26f, 0.62f);
    private static final Band FRONT = new Band(24 / 64f, 0.2f, 0.75f);
    private static final float SOLID_U = 0.5f, SOLID_V = 40 / 64f;

    private static final float BASE_DARK = 0.22f, BASE_ALPHA = 0.42f;
    private static final float FILL_ALPHA_START = 0.26f, FILL_ALPHA_FRONT = 0.55f;
    private static final float RIM_WHITE = 0.3f, FRONT_WHITE = 0.45f;
    /** Rim alpha in the troughs of the end pulse, and how white the rim gets at a peak (kept low: no white flash). */
    private static final float PULSE_LOW = 0.45f, PULSE_WHITE = 0.45f;
    /** Below this (blocks) the fill has not visibly started yet. */
    private static final float MIN_FILL = 0.03f;
    /** Sharp corners (cone apex) would throw the offset strip far out: clamp the miter. */
    private static final float MITER_LIMIT = 3f;
    /** Outer corners sharper than this (cosine of the turn between edge normals) get a round join. */
    private static final float SHARP_CORNER_COS = Mth.cos(25 * Mth.DEG_TO_RAD);
    private static final float ROUND_STEP = 12 * Mth.DEG_TO_RAD;

    /** Zones reaching farther than this (blocks) are laid on the ground column by column; smaller ones stay flat. */
    private static final float CARPET_REACH = 3;
    /** Steps up to this high (blocks) get a riser, so the zone visibly folds over the edge; higher drops get none. */
    private static final float MAX_RISER = 1;
    /** A riser stands this far in front of the step's face. */
    private static final float RISER_INSET = 0.02f;
    /** Closer than this (blocks) a zone gets full detail; farther away it uses fewer segments. */
    private static final float DETAIL_DISTANCE = 24;
    private static final int MAX_SEGMENTS = 128;
    private static final int MAX_POINTS = MAX_SEGMENTS + 2;

    /** Unit circle per segment count: {cos[], sin[]} of 2 pi i / n, filled on first use (render thread only). */
    private static final float[][][] UNIT = new float[MAX_SEGMENTS + 1][][];

    /** Dev (showcase runs only): time spent in render() and zones drawn, read and reset by the showcase's perf shot. */
    static final boolean PROFILE = Boolean.getBoolean("celestialascent.showcase");
    static long profileNanos;
    static int profileZones;

    private final Painter painter = new Painter();

    /** Set while FxRenderer draws the lines of the zones under its sheets ({@link #renderOnTop}). */
    private static boolean onTop;

    public WarningZoneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(WarningZone zone) {
        return TEXTURE;
    }

    @Override
    public void render(WarningZone zone, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        long started = PROFILE ? System.nanoTime() : 0;
        int life = zone.life();
        float age = zone.age() + partialTick;
        if (age > life + LINGER_TICKS) return;
        boolean steady = zone.isSteady(), moving = zone.isMoving();
        if (moving && zone.handedOver()) return; // the next step of its sweep is drawn instead: never two at once
        // Under a real effect (Fx 2.0): the base and fill now, seen through the effect; the rim and the fill's front
        // after the effect's sheets, on top of them (renderOnTop), so outline and timing always read. Asked only for a
        // zone that is drawn at all (not one past its linger, nor a sweep's step handed over), so none waits on top.
        boolean under = !onTop && com.celestialascent.client.fx.FxRenderer.takesOver(zone);
        float left = Math.max(0, life - age);
        // One step of a sweep (moving) shows at full strength from its first tick to its last: a 3-tick step would never
        // get past the fades.
        float appear = moving ? 1f : Math.min(1f, age / FADE_IN_TICKS);
        float rimAlpha = 1, rimWhite = RIM_WHITE;
        if (steady) {
            if (!moving) appear *= Math.min(1f, left / PULSE_TICKS); // a hazard ending fades out instead of pulsing
        } else if (left < PULSE_TICKS) {
            // Last ticks: the rim sinks to a trough, then peaks twice, the last peak on the hit. It blends in over the
            // window's first tick, so the pulse starts without a pop.
            float pulse = 0.5f + 0.5f * Mth.cos(left / PULSE_TICKS * 3 * Mth.PI);
            float onset = Math.min(1f, PULSE_TICKS - left);
            rimAlpha = 1 + (PULSE_LOW + (1 - PULSE_LOW) * pulse - 1) * onset;
            rimWhite = RIM_WHITE + (PULSE_WHITE - RIM_WHITE) * pulse * onset;
        }
        float distance = (float) Math.sqrt(entityRenderDispatcher.distanceToSqr(zone));
        float detail = Mth.clamp(DETAIL_DISTANCE / Math.max(distance, 1f), 0.3f, 1f);
        ZoneGround ground = null;
        float lift = LIFT;
        if (zone.reach() > CARPET_REACH) {
            ZoneGround g = zone.ground();
            if (!g.isFlat()) ground = g;
        } else {
            lift += zone.originLift(); // a small zone whose origin is the ground under snow or a carpet goes on top
        }
        pose.pushPose();
        pose.translate(0, lift, 0); // no turn: the painter turns the zone's corners into world axes (block columns)
        Painter p = painter;
        p.begin(buffers.getBuffer(TYPE), pose.last(), zone, ground, rimWhite, appear, appear * rimAlpha, detail);
        p.fills = !onTop;
        p.lines = !under;
        float fill = zone.fill(partialTick);
        switch (zone.shape()) {
            case CIRCLE -> p.circle(zone.size(), fill, !steady);
            case RING -> p.ring(zone.size(), zone.length(), fill, !steady);
            case LINE -> p.line(zone.size(), zone.length(), fill, !steady);
            case CONE -> p.cone(zone.size() * Mth.DEG_TO_RAD, zone.length(), fill, !steady);
            case SQUARE -> p.square(zone.size(), fill, !steady);
        }
        pose.popPose();
        if (PROFILE) {
            profileNanos += System.nanoTime() - started;
            profileZones++;
        }
    }

    /**
     * Draws the lines (rim, and the fill's front) of a zone under a real effect
     * ({@link com.celestialascent.client.fx.FxRenderer#takesOver}) after the effects' sheets, at {@code (x, y, z)}
     * relative to the camera: the effects write no depth until after this, so the lines lie on top of the water or lava
     * over them and still hide behind blocks and creatures. Its base and fill were drawn in the entity pass, under.
     */
    public static void renderOnTop(WarningZone zone, double x, double y, double z, float partialTick, MultiBufferSource buffers) {
        if (!(net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(zone) instanceof WarningZoneRenderer r)) return;
        PoseStack pose = new PoseStack();
        pose.translate(x, y, z);
        onTop = true;
        try {
            r.render(zone, zone.getYRot(), partialTick, pose, buffers, LightTexture.FULL_BRIGHT);
        } finally {
            onTop = false;
        }
    }

    private static float[][] unit(int n) {
        float[][] u = UNIT[n];
        if (u == null) {
            u = new float[2][n];
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                u[0][i] = (float) Math.cos(a);
                u[1][i] = (float) Math.sin(a);
            }
            UNIT[n] = u;
        }
        return u;
    }

    // ------------------------------------------------------------------ geometry

    /** Emits the layers of one zone; one instance, reused (scratch arrays), on the render thread. */
    private static final class Painter implements CarpetCut.Sink {
        VertexConsumer vc;
        PoseStack.Pose pose;
        /** Uneven ground to lay the zone on, or null to draw it flat. */
        ZoneGround ground;
        /** The zone is drawn over the gaps: a column without ground lies at the zone's own height ({@link #top}). */
        boolean throughGaps;
        double zoneX, zoneZ;
        float cos, sin, appear, rimAlpha, detail;
        /** Which layers to emit: base and fill, and the lines (crest and rim); both unless a real effect covers the zone. */
        boolean fills = true, lines = true;
        final float[] accent = new float[3], dark = new float[3], rim = new float[3], front = new float[3];

        /** Outline and fill-front points ({x}, {z}); strip work arrays; the corners of the quad being emitted. */
        final float[] ax = new float[MAX_POINTS], az = new float[MAX_POINTS], bx = new float[MAX_POINTS], bz = new float[MAX_POINTS];
        final float[] sdx = new float[MAX_POINTS], sdz = new float[MAX_POINTS], snx = new float[MAX_POINTS], snz = new float[MAX_POINTS];
        final float[] smx = new float[MAX_POINTS], smz = new float[MAX_POINTS];
        final int[] before = new int[MAX_POINTS], after = new int[MAX_POINTS];
        final boolean[] round = new boolean[MAX_POINTS];
        final float[] qx = new float[4], qz = new float[4], qu = new float[4], qa = new float[4];
        /** The quad being laid as a carpet ({x, z, u, alpha} per corner), the cutter, and the colour and row it is drawn with. */
        final float[][] quadPoly = new float[4][CarpetCut.MAX_CORNERS];
        final CarpetCut cutter = new CarpetCut();
        float[] pieceColor;
        float pieceV;

        void begin(VertexConsumer vc, PoseStack.Pose pose, WarningZone zone, ZoneGround ground, float rimWhite, float appear,
                   float rimAlpha, float detail) {
            this.vc = vc;
            this.pose = pose;
            this.ground = ground;
            this.throughGaps = zone.isThroughGaps();
            this.zoneX = zone.getX();
            this.zoneZ = zone.getZ();
            float yaw = zone.yaw() * Mth.DEG_TO_RAD;
            this.cos = Mth.cos(yaw);
            this.sin = Mth.sin(yaw);
            this.appear = appear;
            this.rimAlpha = rimAlpha;
            this.detail = detail;
            int rgb = zone.color();
            accent[0] = ((rgb >> 16) & 255) / 255f;
            accent[1] = ((rgb >> 8) & 255) / 255f;
            accent[2] = (rgb & 255) / 255f;
            for (int i = 0; i < 3; i++) {
                dark[i] = accent[i] * BASE_DARK;
                rim[i] = accent[i] + (1 - accent[i]) * rimWhite;
                front[i] = accent[i] + (1 - accent[i]) * FRONT_WHITE;
            }
        }

        // ---------------------------------------------------------------- shapes (zone space: +z is the direction)

        void circle(float r, float fill, boolean crest) {
            int n = segments(r);
            circlePoints(ax, az, r, n);
            fan(0, 0, ax, az, n, true, BASE_ALPHA, BASE_ALPHA, dark);
            float rf = fill * r;
            if (rf > MIN_FILL) {
                circlePoints(bx, bz, rf, n);
                fan(0, 0, bx, bz, n, true, FILL_ALPHA_START, FILL_ALPHA_FRONT, accent);
                if (crest) strip(bx, bz, n, true, 1, FRONT.out, Math.min(FRONT.in, rf), FRONT, front, appear);
            }
            strip(ax, az, n, true, 1, RIM.out, Math.min(RIM.in, r), RIM, rim, rimAlpha);
        }

        /** Fills outward from the inner radius (the safe hole) to the outer one; both edges get a rim. */
        void ring(float outer, float inner, float fill, boolean crest) {
            int n = segments(outer);
            float width = outer - inner;
            annulus(inner, outer, n, BASE_ALPHA, BASE_ALPHA, dark);
            float rf = inner + fill * width;
            if (rf - inner > MIN_FILL) {
                annulus(inner, rf, n, FILL_ALPHA_START, FILL_ALPHA_FRONT, accent);
                if (crest) {
                    circlePoints(bx, bz, rf, n);
                    strip(bx, bz, n, true, 1, FRONT.out, Math.min(FRONT.in, rf - inner), FRONT, front, appear);
                }
            }
            circlePoints(ax, az, outer, n);
            strip(ax, az, n, true, 1, RIM.out, Math.min(RIM.in, width), RIM, rim, rimAlpha);
            if (inner > MIN_FILL) {
                circlePoints(ax, az, inner, n);
                strip(ax, az, n, true, -1, Math.min(RIM.out, inner), Math.min(RIM.in, width), RIM, rim, rimAlpha);
            }
        }

        /** From the zone's position along the direction; fills from there to the end. */
        void line(float halfWidth, float length, float fill, boolean crest) {
            rect(ax, az, -halfWidth, 0, halfWidth, length);
            gradient(-halfWidth, 0, halfWidth, length, BASE_ALPHA, BASE_ALPHA, dark);
            float zf = fill * length;
            if (zf > MIN_FILL) {
                gradient(-halfWidth, 0, halfWidth, zf, FILL_ALPHA_START, FILL_ALPHA_FRONT, accent);
                if (crest) {
                    bx[0] = -halfWidth;
                    bx[1] = halfWidth;
                    bz[0] = bz[1] = zf;
                    strip(bx, bz, 2, false, -1, FRONT.out, Math.min(FRONT.in, zf), FRONT, front, appear);
                }
            }
            // A short line's inner glow must not run past its middle (the sides' glows would cross).
            strip(ax, az, 4, true, 1, RIM.out, Math.min(RIM.in, Math.min(halfWidth, length / 2)), RIM, rim, rimAlpha);
        }

        /** An angular wedge from its apex at the zone's position; fills outward from the apex. */
        void cone(float halfAngle, float reach, float fill, boolean crest) {
            int n = Mth.clamp(Mth.ceil(2 * halfAngle * reach * 3 * detail), 6, MAX_SEGMENTS - 2);
            arcPoints(ax, az, reach, halfAngle, n);
            fan(0, 0, ax, az, n + 1, false, BASE_ALPHA, BASE_ALPHA, dark);
            float rf = fill * reach;
            if (rf > MIN_FILL) {
                arcPoints(bx, bz, rf, halfAngle, n);
                fan(0, 0, bx, bz, n + 1, false, FILL_ALPHA_START, FILL_ALPHA_FRONT, accent);
                if (crest) strip(bx, bz, n + 1, false, -1, FRONT.out, Math.min(FRONT.in, rf), FRONT, front, appear);
            }
            // The outline: apex, then the arc. Its inner glow stops short of the wedge's incircle so the sides never cross.
            for (int i = n; i >= 0; i--) {
                ax[i + 1] = ax[i];
                az[i + 1] = az[i];
            }
            ax[0] = az[0] = 0;
            float s = Mth.sin(halfAngle);
            float incircle = reach * s / (1 + s);
            strip(ax, az, n + 2, true, 1, RIM.out, Math.min(RIM.in, incircle * 0.9f), RIM, rim, rimAlpha);
        }

        void square(float half, float fill, boolean crest) {
            rect(ax, az, -half, -half, half, half);
            gradient(-half, -half, half, half, BASE_ALPHA, BASE_ALPHA, dark);
            float hf = fill * half;
            if (hf > MIN_FILL) {
                rect(bx, bz, -hf, -hf, hf, hf);
                fan(0, 0, bx, bz, 4, true, FILL_ALPHA_START, FILL_ALPHA_FRONT, accent);
                if (crest) strip(bx, bz, 4, true, 1, FRONT.out, Math.min(FRONT.in, hf), FRONT, front, appear);
            }
            strip(ax, az, 4, true, 1, RIM.out, Math.min(RIM.in, half), RIM, rim, rimAlpha);
        }

        /** Segments of a circle: about 8 per block of radius up close, fewer with distance. */
        int segments(float radius) {
            return Mth.clamp(Mth.ceil(radius * 8 * detail), 16, MAX_SEGMENTS);
        }

        static void circlePoints(float[] xs, float[] zs, float r, int n) {
            float[][] u = unit(n);
            for (int i = 0; i < n; i++) {
                xs[i] = u[1][i] * r;
                zs[i] = u[0][i] * r;
            }
        }

        /** n + 1 points from -halfAngle to +halfAngle around the +z axis. */
        static void arcPoints(float[] xs, float[] zs, float r, float halfAngle, int n) {
            for (int i = 0; i <= n; i++) {
                float a = -halfAngle + 2 * halfAngle * i / n;
                xs[i] = Mth.sin(a) * r;
                zs[i] = Mth.cos(a) * r;
            }
        }

        static void rect(float[] xs, float[] zs, float x0, float z0, float x1, float z1) {
            xs[0] = x0;
            zs[0] = z0;
            xs[1] = x1;
            zs[1] = z0;
            xs[2] = x1;
            zs[2] = z1;
            xs[3] = x0;
            zs[3] = z1;
        }

        // ---------------------------------------------------------------- primitives

        /** Triangles from (cx, cz) to each edge of a polyline (closed: back to its start), alpha from centre to edge. */
        void fan(float cx, float cz, float[] xs, float[] zs, int n, boolean closed, float aCentre, float aEdge, float[] c) {
            if (!fills) return;
            int edges = closed ? n : n - 1;
            float ac = aCentre * appear, ae = aEdge * appear;
            for (int i = 0; i < edges; i++) {
                int j = (i + 1) % n;
                corner(0, cx, cz, SOLID_U, ac);
                corner(1, xs[i], zs[i], SOLID_U, ae);
                corner(2, xs[j], zs[j], SOLID_U, ae);
                corner(3, cx, cz, SOLID_U, ac);
                quad(c, SOLID_V);
            }
        }

        /** A band between two circles, alpha from the inner to the outer one. */
        void annulus(float r0, float r1, int n, float a0, float a1, float[] c) {
            if (!fills) return;
            float[][] u = unit(n);
            a0 *= appear;
            a1 *= appear;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                corner(0, u[1][i] * r0, u[0][i] * r0, SOLID_U, a0);
                corner(1, u[1][i] * r1, u[0][i] * r1, SOLID_U, a1);
                corner(2, u[1][j] * r1, u[0][j] * r1, SOLID_U, a1);
                corner(3, u[1][j] * r0, u[0][j] * r0, SOLID_U, a0);
                quad(c, SOLID_V);
            }
        }

        /** An axis-aligned rectangle, alpha from z0 to z1. */
        void gradient(float x0, float z0, float x1, float z1, float a0, float a1, float[] c) {
            if (!fills) return;
            a0 *= appear;
            a1 *= appear;
            corner(0, x0, z0, SOLID_U, a0);
            corner(1, x1, z0, SOLID_U, a0);
            corner(2, x1, z1, SOLID_U, a1);
            corner(3, x0, z1, SOLID_U, a1);
            quad(c, SOLID_V);
        }

        /**
         * A strip along a polyline, {@code out} blocks to its outer side and {@code in} to its inner side, textured
         * across with a band profile (u = 0 at the band's outer end). For a closed polygon {@code side} 1 puts the
         * outer side away from its inside, -1 toward it; for an open polyline 1 is to the right of its direction
         * (x right, z up), -1 to the left. The inner half is mitered. The outer half is mitered at gentle bends and
         * gets a round join at sharp outward corners (a miter would draw the soft dark edge out into a spike).
         */
        void strip(float[] xs, float[] zs, int n, boolean closed, int side, float out, float in, Band band, float[] c, float alpha) {
            if (!lines) return;
            int edges = closed ? n : n - 1;
            if (closed) side *= signedArea(xs, zs, n) >= 0 ? 1 : -1;
            for (int i = 0; i < edges; i++) {
                int j = (i + 1) % n;
                float x = xs[j] - xs[i], z = zs[j] - zs[i];
                float len = Mth.sqrt(x * x + z * z);
                if (len < 1e-6f) len = 1;
                sdx[i] = x / len;
                sdz[i] = z / len;
                snx[i] = side * sdz[i];
                snz[i] = side * -sdx[i];
            }
            for (int i = 0; i < n; i++) {
                int prev = closed ? (i - 1 + edges) % edges : Math.max(i - 1, 0);
                int next = closed ? i % edges : Math.min(i, edges - 1);
                before[i] = prev;
                after[i] = next;
                float dot = snx[prev] * snx[next] + snz[prev] * snz[next];
                float k = 1 + dot;
                float x = k > 1e-3f ? (snx[prev] + snx[next]) / k : snx[next], z = k > 1e-3f ? (snz[prev] + snz[next]) / k : snz[next];
                float m = Mth.sqrt(x * x + z * z);
                if (m > MITER_LIMIT) {
                    x *= MITER_LIMIT / m;
                    z *= MITER_LIMIT / m;
                }
                smx[i] = x;
                smz[i] = z;
                // sharp, and the outer side is the outside of the turn
                round[i] = prev != next && dot < SHARP_CORNER_COS && snx[prev] * sdx[next] + snz[prev] * sdz[next] < 0;
            }
            float width = band.out + band.in;
            float uOut = texU((band.out - out) / width), uLine = texU(band.out / width), uIn = texU((band.out + in) / width);
            for (int e = 0; e < edges; e++) {
                int i = e, j = (e + 1) % n;
                float oxi = round[i] ? snx[e] : smx[i], ozi = round[i] ? snz[e] : smz[i];
                float oxj = round[j] ? snx[e] : smx[j], ozj = round[j] ? snz[e] : smz[j];
                corner(0, xs[i] + oxi * out, zs[i] + ozi * out, uOut, alpha);
                corner(1, xs[j] + oxj * out, zs[j] + ozj * out, uOut, alpha);
                corner(2, xs[j], zs[j], uLine, alpha);
                corner(3, xs[i], zs[i], uLine, alpha);
                quad(c, band.v);
                corner(0, xs[i], zs[i], uLine, alpha);
                corner(1, xs[j], zs[j], uLine, alpha);
                corner(2, xs[j] - smx[j] * in, zs[j] - smz[j] * in, uIn, alpha);
                corner(3, xs[i] - smx[i] * in, zs[i] - smz[i] * in, uIn, alpha);
                quad(c, band.v);
            }
            for (int i = 0; i < n; i++) {
                if (!round[i]) continue;
                float ax0 = snx[before[i]], az0 = snz[before[i]], bx1 = snx[after[i]], bz1 = snz[after[i]];
                float turn = (float) Math.acos(Mth.clamp(ax0 * bx1 + az0 * bz1, -1f, 1f));
                int steps = Math.max(2, Mth.ceil(turn / ROUND_STEP));
                float px = xs[i], pz = zs[i], lx = ax0, lz = az0;
                for (int s = 1; s <= steps; s++) {
                    float t = s / (float) steps;
                    float x = ax0 + (bx1 - ax0) * t, z = az0 + (bz1 - az0) * t;
                    float len = Mth.sqrt(x * x + z * z);
                    x /= len;
                    z /= len;
                    corner(0, px + lx * out, pz + lz * out, uOut, alpha);
                    corner(1, px + x * out, pz + z * out, uOut, alpha);
                    corner(2, px, pz, uLine, alpha);
                    corner(3, px, pz, uLine, alpha);
                    quad(c, band.v);
                    lx = x;
                    lz = z;
                }
            }
        }

        /** Sets corner i of the next quad; zone space (x across, z along the direction) is turned into world axes here. */
        void corner(int i, float x, float z, float u, float a) {
            qx[i] = x * cos - z * sin;
            qz[i] = x * sin + z * cos;
            qu[i] = u;
            qa[i] = a;
        }

        /**
         * Emits the quad in corners 0..3 (0-1 and 3-2 opposite sides). Over flat ground it goes out as it is; over
         * uneven ground it is laid as a carpet ({@link #carpet}).
         */
        void quad(float[] c, float v) {
            if (ground == null) {
                for (int i = 0; i < 4; i++) vertex(qx[i], 0, qz[i], c, qa[i], qu[i], v);
                return;
            }
            carpet(c, v);
        }

        /**
         * The current quad laid on the block columns it covers. Every quad here carries attributes that are affine over
         * it (strips and bands with parallel sides, fan pieces that are triangles, linear gradients), so it is cut as
         * one convex polygon ({@link CarpetCut}) and each piece lies flat on its column ({@link #piece}). Where all
         * columns under the quad share a height it goes out in one piece.
         */
        private void carpet(float[] c, float v) {
            float minX = Math.min(Math.min(qx[0], qx[1]), Math.min(qx[2], qx[3])), maxX = Math.max(Math.max(qx[0], qx[1]), Math.max(qx[2], qx[3]));
            float minZ = Math.min(Math.min(qz[0], qz[1]), Math.min(qz[2], qz[3])), maxZ = Math.max(Math.max(qz[0], qz[1]), Math.max(qz[2], qz[3]));
            int x0 = Mth.floor(zoneX + minX), x1 = Mth.floor(zoneX + maxX), z0 = Mth.floor(zoneZ + minZ), z1 = Mth.floor(zoneZ + maxZ);
            float h0 = top(x0, z0);
            boolean same = true;
            for (int bz = z0; bz <= z1 && same; bz++) {
                for (int bx = x0; bx <= x1; bx++) {
                    if (Float.compare(top(bx, bz), h0) != 0) {
                        same = false;
                        break;
                    }
                }
            }
            if (same) { // the common case away from edges: no cut, nothing can fold
                if (!Float.isNaN(h0)) for (int i = 0; i < 4; i++) vertex(qx[i], h0, qz[i], c, qa[i], qu[i], v);
                return;
            }
            for (int i = 0; i < 4; i++) {
                quadPoly[0][i] = qx[i];
                quadPoly[1][i] = qz[i];
                quadPoly[2][i] = qu[i];
                quadPoly[3][i] = qa[i];
            }
            pieceColor = c;
            pieceV = v;
            cutter.cut(quadPoly, 4, zoneX, zoneZ, this);
        }

        /** One piece of the carpet: flat on its column's surface, with risers where it meets a slightly higher column. */
        @Override
        public void piece(float[][] poly, int m, int bx, int bz, float west, float east, float north, float south) {
            float h = top(bx, bz);
            if (Float.isNaN(h)) return; // a wall or a pit too deep: nothing drawn on it
            float[] px = poly[0], pz = poly[1], pu = poly[2], pa = poly[3], c = pieceColor;
            float v = pieceV;
            for (int k = 1; k < m - 1; k += 2) { // the piece as a fan, two triangles per quad
                int e = Math.min(k + 2, m - 1);
                vertex(px[0], h, pz[0], c, pa[0], pu[0], v);
                vertex(px[k], h, pz[k], c, pa[k], pu[k], v);
                vertex(px[k + 1], h, pz[k + 1], c, pa[k + 1], pu[k + 1], v);
                vertex(px[e], h, pz[e], c, pa[e], pu[e], v);
            }
            risers(poly, m, bx, bz, h, west, east, north, south, c, v);
        }

        /**
         * Where the piece reaches its column's edge and the neighbour column is a little higher (at most MAX_RISER), a
         * vertical strip up the step's face with the same layers, so the zone folds over the edge. Only the lower side
         * draws it, so each step gets one.
         */
        private void risers(float[][] poly, int n, int bx, int bz, float h, float west, float east, float north, float south, float[] c, float v) {
            float[] px = poly[0], pz = poly[1], pu = poly[2], pa = poly[3];
            for (int i = 0; i < n; i++) {
                int j = i + 1 == n ? 0 : i + 1;
                float x = Float.NaN, z = Float.NaN, up;
                if (on(px[i], east) && on(px[j], east)) {
                    up = top(bx + 1, bz) - h;
                    x = east - RISER_INSET;
                } else if (on(px[i], west) && on(px[j], west)) {
                    up = top(bx - 1, bz) - h;
                    x = west + RISER_INSET;
                } else if (on(pz[i], south) && on(pz[j], south)) {
                    up = top(bx, bz + 1) - h;
                    z = south - RISER_INSET;
                } else if (on(pz[i], north) && on(pz[j], north)) {
                    up = top(bx, bz - 1) - h;
                    z = north + RISER_INSET;
                } else {
                    continue;
                }
                if (!(up > 1e-4f && up <= MAX_RISER + 1e-4f)) continue;
                float xi = Float.isNaN(x) ? px[i] : x, xj = Float.isNaN(x) ? px[j] : x;
                float zi = Float.isNaN(z) ? pz[i] : z, zj = Float.isNaN(z) ? pz[j] : z;
                vertex(xi, h, zi, c, pa[i], pu[i], v);
                vertex(xj, h, zj, c, pa[j], pu[j], v);
                vertex(xj, h + up, zj, c, pa[j], pu[j], v);
                vertex(xi, h + up, zi, c, pa[i], pu[i], v);
            }
        }

        private static boolean on(float value, float edge) {
            return Math.abs(value - edge) < 1e-4f;
        }

        /**
         * The height a column's piece of the carpet lies at, relative to the zone: its ground's ({@link ZoneGround#top}),
         * or, for a zone drawn over the gaps, the zone's own height (0) where the ground has none (NaN: a gap, a pit too
         * deep, a wall, off the grid), so that part is drawn flat over the gap instead of left out. Seen from below too:
         * the render type draws both faces. Any other zone gets its ground's answer unchanged.
         */
        private float top(int bx, int bz) {
            float h = ground.top(bx, bz);
            return throughGaps && Float.isNaN(h) ? 0 : h;
        }

        private void vertex(float x, float y, float z, float[] c, float a, float u, float v) {
            vc.addVertex(pose, x, y, z).setColor(c[0], c[1], c[2], a).setUv(u, v).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        }

        /** Profile position 0..1 to a texture u on texel centres (no wrap-around under linear filtering). */
        private static float texU(float t) {
            return (0.5f + 63f * Mth.clamp(t, 0f, 1f)) / 64f;
        }

        private static float signedArea(float[] xs, float[] zs, int n) {
            float a = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                a += xs[i] * zs[j] - xs[j] * zs[i];
            }
            return a;
        }
    }
}
