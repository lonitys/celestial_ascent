package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.WarningZone;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;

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
 * A steady zone (lingering hazard) shows base, full fill and rim from the start, without crest or pulse, and fades
 * out over its last ticks. The crest and rim are strips of constant world width cut from the 1-D profiles in
 * textures/entity/warning_zone.png (tools/art/gen_warning.py), so a 1-block spot and a 12-block circle get the same
 * crisp edge. Zones reaching past {@value #DRAPE_REACH} blocks are cut into cells of half a block (a block far away)
 * whose corners follow the ground (steps, slabs, craters, within {@link WarningZone#DRAPE_RANGE} blocks), sloping
 * over edges instead of sinking into them; smaller ones stay flat.
 * Full bright and translucent; the layer constants are mirrored in gen_warning.py's preview.
 */
public class WarningZoneRenderer extends EntityRenderer<WarningZone> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/warning_zone.png");

    /**
     * Translucent without depth writes, full bright (the beacon-beam shader: no lighting, no alpha cut-off, fog),
     * pulled a constant share toward the camera (view-offset layering, like block outlines) so it never z-fights the
     * ground; polygon offset grows with the slope and pushed steep draped cells through nearby blocks. The quads keep
     * their submission order (no sorting): the layers lie in one plane and must draw base, fill, crest, rim.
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

    /** Zones reaching farther than this (blocks) follow the ground; smaller ones are drawn flat. */
    private static final float DRAPE_REACH = 3;
    /**
     * Largest side of a draped cell up close, and farther than {@link #COARSE_DISTANCE} blocks. Every corner of a cell
     * takes the highest ground within {@link #GROUND_REACH} blocks, which covers every column a half-block cell
     * touches: no part of a cell sinks into a step or slab, it slopes over the edge instead.
     */
    private static final float CELL = 0.5f, COARSE_CELL = 1, COARSE_DISTANCE = 32, GROUND_REACH = 0.75f;
    /** Ground heights under a draped zone are sampled again this often (arena edits). */
    private static final int DRAPE_REFRESH_TICKS = 10;
    /** Closer than this (blocks) a zone gets full detail; farther away it uses fewer segments. */
    private static final float DETAIL_DISTANCE = 24;
    private static final int MAX_SEGMENTS = 128;
    private static final int MAX_POINTS = MAX_SEGMENTS + 2;

    /** Unit circle per segment count: {cos[], sin[]} of 2 pi i / n, filled on first use (render thread only). */
    private static final float[][][] UNIT = new float[MAX_SEGMENTS + 1][][];

    private final Painter painter = new Painter();
    private final Map<WarningZone, Drape> drapes = new WeakHashMap<>();

    public WarningZoneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(WarningZone zone) {
        return TEXTURE;
    }

    @Override
    public void render(WarningZone zone, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        int life = zone.life();
        float age = zone.age() + partialTick;
        if (age > life + LINGER_TICKS) return;
        boolean steady = zone.isSteady();
        float left = Math.max(0, life - age);
        float appear = Math.min(1f, age / FADE_IN_TICKS);
        float rimAlpha = 1, rimWhite = RIM_WHITE;
        if (steady) {
            appear *= Math.min(1f, left / PULSE_TICKS); // a hazard ending fades out instead of pulsing
        } else if (left < PULSE_TICKS) {
            // Last ticks: the rim drops to a trough, then peaks twice, the last peak on the hit.
            float pulse = 0.5f + 0.5f * Mth.cos(left / PULSE_TICKS * 3 * Mth.PI);
            rimAlpha = PULSE_LOW + (1 - PULSE_LOW) * pulse;
            rimWhite = RIM_WHITE + (PULSE_WHITE - RIM_WHITE) * pulse;
        }
        float distance = (float) Math.sqrt(entityRenderDispatcher.distanceToSqr(zone));
        float detail = Mth.clamp(DETAIL_DISTANCE / Math.max(distance, 1f), 0.3f, 1f);
        Drape drape = null;
        if (zone.reach() > DRAPE_REACH) {
            drape = drapes.computeIfAbsent(zone, Drape::new);
            drape.refresh(zone);
        }
        pose.pushPose();
        pose.translate(0, LIFT, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-zone.yaw()));
        Painter p = painter;
        p.begin(buffers.getBuffer(TYPE), pose.last(), zone, drape, rimWhite, appear, appear * rimAlpha, detail,
                distance > COARSE_DISTANCE ? COARSE_CELL : CELL);
        float fill = zone.fill(partialTick);
        switch (zone.shape()) {
            case CIRCLE -> p.circle(zone.size(), fill, !steady);
            case RING -> p.ring(zone.size(), zone.length(), fill, !steady);
            case LINE -> p.line(zone.size(), zone.length(), fill, !steady);
            case CONE -> p.cone(zone.size() * Mth.DEG_TO_RAD, zone.length(), fill, !steady);
            case SQUARE -> p.square(zone.size(), fill, !steady);
        }
        pose.popPose();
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

    // ------------------------------------------------------------------ ground under big zones

    /** Top surfaces under a draped zone, per block column, sampled lazily and dropped every few ticks. */
    private static final class Drape {
        final int minX, minZ, size;
        final double baseY;
        final float[] tops;
        /** Zone age when the heights were last dropped. */
        int sampledAt;

        Drape(WarningZone zone) {
            int r = Mth.ceil(zone.reach()) + 2;
            minX = Mth.floor(zone.getX()) - r;
            minZ = Mth.floor(zone.getZ()) - r;
            size = 2 * r + 1;
            baseY = zone.getY();
            tops = new float[size * size];
            Arrays.fill(tops, Float.NaN);
            sampledAt = zone.age();
        }

        void refresh(WarningZone zone) {
            int since = zone.age() - sampledAt;
            if (since >= DRAPE_REFRESH_TICKS || since < 0) {
                Arrays.fill(tops, Float.NaN);
                sampledAt = zone.age();
            }
        }

        /**
         * Height a draped corner at a world position sits at, relative to the zone: the highest ground within
         * {@link #GROUND_REACH} blocks (nine samples), so the cells around it never dip into a block.
         */
        float offset(Level level, double x, double z) {
            float best = column(level, x, z);
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    if (i != 0 || j != 0) best = Math.max(best, column(level, x + i * GROUND_REACH, z + j * GROUND_REACH));
                }
            }
            return best;
        }

        /** Ground height of the block column at a world position, relative to the zone (0 off the sampled area). */
        private float column(Level level, double x, double z) {
            int bx = Mth.floor(x), bz = Mth.floor(z), ix = bx - minX, iz = bz - minZ;
            if (ix < 0 || iz < 0 || ix >= size || iz >= size) return 0;
            int i = iz * size + ix;
            float v = tops[i];
            if (Float.isNaN(v)) tops[i] = v = surface(level, bx, bz);
            return v;
        }

        /** The highest uncovered top of a solid block within DRAPE_RANGE of the zone's height, or the zone's own height. */
        private float surface(Level level, int bx, int bz) {
            double max = baseY + WarningZone.DRAPE_RANGE;
            int top = Mth.floor(max), bottom = Mth.floor(baseY - WarningZone.DRAPE_RANGE);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, top + 1, bz);
            boolean covered = !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
            for (int y = top; y >= bottom; y--) {
                p.setY(y);
                VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
                if (shape.isEmpty()) {
                    covered = false;
                    continue;
                }
                double h = y + shape.max(Direction.Axis.Y);
                if (!covered && h <= max) return (float) (h - baseY);
                covered = true;
            }
            return 0;
        }
    }

    // ------------------------------------------------------------------ geometry

    /** Emits the layers of one zone; one instance, reused (scratch arrays), on the render thread. */
    private static final class Painter {
        VertexConsumer vc;
        PoseStack.Pose pose;
        Level level;
        Drape drape;
        double zoneX, zoneZ;
        float cos, sin, appear, rimAlpha, detail, cell;
        final float[] accent = new float[3], dark = new float[3], rim = new float[3], front = new float[3];

        /** Outline and fill-front points ({x}, {z}); strip work arrays; the corners of the quad being emitted. */
        final float[] ax = new float[MAX_POINTS], az = new float[MAX_POINTS], bx = new float[MAX_POINTS], bz = new float[MAX_POINTS];
        final float[] sdx = new float[MAX_POINTS], sdz = new float[MAX_POINTS], snx = new float[MAX_POINTS], snz = new float[MAX_POINTS];
        final float[] smx = new float[MAX_POINTS], smz = new float[MAX_POINTS];
        final int[] before = new int[MAX_POINTS], after = new int[MAX_POINTS];
        final boolean[] round = new boolean[MAX_POINTS];
        final float[] qx = new float[4], qz = new float[4], qu = new float[4], qa = new float[4];

        void begin(VertexConsumer vc, PoseStack.Pose pose, WarningZone zone, Drape drape, float rimWhite, float appear,
                   float rimAlpha, float detail, float cell) {
            this.vc = vc;
            this.pose = pose;
            this.level = zone.level();
            this.drape = drape;
            this.zoneX = zone.getX();
            this.zoneZ = zone.getZ();
            float yaw = zone.yaw() * Mth.DEG_TO_RAD;
            this.cos = Mth.cos(yaw);
            this.sin = Mth.sin(yaw);
            this.appear = appear;
            this.rimAlpha = rimAlpha;
            this.detail = detail;
            this.cell = cell;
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
            fan(0, length / 2, ax, az, 4, true, BASE_ALPHA, BASE_ALPHA, dark);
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
            fan(0, 0, ax, az, 4, true, BASE_ALPHA, BASE_ALPHA, dark);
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

        void corner(int i, float x, float z, float u, float a) {
            qx[i] = x;
            qz[i] = z;
            qu[i] = u;
            qa[i] = a;
        }

        /**
         * Emits the quad in corners 0..3 (0-1 and 3-2 opposite sides). Flat zones send it as it is; draped ones cut it
         * into cells of at most {@code cell} blocks, each corner on the ground below it ({@link Drape#offset}).
         */
        void quad(float[] c, float v) {
            if (drape == null) {
                for (int i = 0; i < 4; i++) vertex(qx[i], 0, qz[i], c, qa[i], qu[i], v);
                return;
            }
            int m = cells(dist(0, 1), dist(3, 2), cell), k = cells(dist(0, 3), dist(1, 2), cell);
            for (int i = 0; i < m; i++) {
                float s0 = i / (float) m, s1 = (i + 1) / (float) m;
                for (int j = 0; j < k; j++) {
                    float t0 = j / (float) k, t1 = (j + 1) / (float) k;
                    draped(s0, t0, c, v);
                    draped(s1, t0, c, v);
                    draped(s1, t1, c, v);
                    draped(s0, t1, c, v);
                }
            }
        }

        private float dist(int a, int b) {
            float x = qx[b] - qx[a], z = qz[b] - qz[a];
            return Mth.sqrt(x * x + z * z);
        }

        private static int cells(float d1, float d2, float cell) {
            return Math.max(1, Mth.ceil(Math.max(d1, d2) / cell));
        }

        /** The point (s along 0-1, t along 0-3) of the current quad, bilinear, lifted onto the ground. */
        private void draped(float s, float t, float[] c, float v) {
            float w0 = (1 - s) * (1 - t), w1 = s * (1 - t), w2 = s * t, w3 = (1 - s) * t;
            float x = qx[0] * w0 + qx[1] * w1 + qx[2] * w2 + qx[3] * w3;
            float z = qz[0] * w0 + qz[1] * w1 + qz[2] * w2 + qz[3] * w3;
            float u = qu[0] * w0 + qu[1] * w1 + qu[2] * w2 + qu[3] * w3;
            float a = qa[0] * w0 + qa[1] * w1 + qa[2] * w2 + qa[3] * w3;
            float y = drape.offset(level, zoneX + x * cos - z * sin, zoneZ + x * sin + z * cos);
            vertex(x, y, z, c, a, u, v);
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
