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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Draws a {@link WarningZone} as a flat decal just above the ground, in four layers:
 * <ol>
 *   <li>base: the whole zone, the accent darkened, so the area shows from its first tick (and darkens snow);</li>
 *   <li>fill: the share {@code age / life} of the zone, growing from the centre (from the origin for a line, from
 *       the apex for a cone, outward from the inner edge for a ring), brighter toward its front;</li>
 *   <li>crest: a bright band at the fill's front with a faint shadow ahead of it;</li>
 *   <li>rim: around the outline, a dark outer edge with a bright line inside it, so the zone reads on snow, sand and
 *       quartz as well as on dark stone and at night. In the last {@value #PULSE_TICKS} ticks it flashes twice,
 *       the last flash on the hit.</li>
 * </ol>
 * The crest and rim are strips of constant world width cut from the 1-D profiles in textures/entity/warning_zone.png
 * (tools/art/gen_warning.py), so a 1-block spot and a 12-block circle get the same crisp edge. Full bright and
 * translucent; the layer constants are mirrored in gen_warning.py's preview.
 */
public class WarningZoneRenderer extends EntityRenderer<WarningZone> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/warning_zone.png");

    /**
     * Translucent without depth writes, full bright (the beacon-beam shader: no lighting, no alpha cut-off, fog),
     * pulled toward the camera by polygon offset so it never z-fights the ground. The quads keep their submission
     * order (no sorting): the layers lie in one plane and must draw base, fill, crest, rim.
     */
    private static final RenderType TYPE = RenderType.create(CelestialAscent.MODID + "_warning_zone", DefaultVertexFormat.BLOCK,
            VertexFormat.Mode.QUADS, 4096, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_BEACON_BEAM_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(TEXTURE, true, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setLayeringState(RenderStateShard.POLYGON_OFFSET_LAYERING)
                    .createCompositeState(false));

    /** Height of the decal above the zone's position (the ground). */
    private static final float LIFT = 0.02f;
    private static final int PULSE_TICKS = 5;
    private static final float FADE_IN_TICKS = 3;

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
    /** Rim alpha between the flashes of the end pulse, and how white the rim gets at a flash. */
    private static final float PULSE_LOW = 0.45f, PULSE_WHITE = 0.75f;
    /** Below this (blocks) the fill has not visibly started yet. */
    private static final float MIN_FILL = 0.03f;
    /** Sharp corners (cone apex) would throw the offset strip far out: clamp the miter. */
    private static final float MITER_LIMIT = 3f;
    /** Outer corners sharper than this (cosine of the turn between edge normals) get a round join. */
    private static final float SHARP_CORNER_COS = Mth.cos(25 * Mth.DEG_TO_RAD);
    private static final float ROUND_STEP = 12 * Mth.DEG_TO_RAD;

    public WarningZoneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(WarningZone zone) {
        return TEXTURE;
    }

    @Override
    public void render(WarningZone zone, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int packedLight) {
        float age = zone.age() + partialTick;
        float appear = Math.min(1f, age / FADE_IN_TICKS);
        // Last ticks: the rim flashes twice, near white and fully opaque at the peaks, dimmer between them; the last
        // peak is the hit.
        float left = zone.life() - age;
        float flash = left < PULSE_TICKS ? 0.5f + 0.5f * Mth.cos(left / PULSE_TICKS * 4 * Mth.PI) : -1f;
        float rimAlpha = flash < 0 ? 1f : PULSE_LOW + (1 - PULSE_LOW) * flash;
        float rimWhite = flash < 0 ? RIM_WHITE : RIM_WHITE + (PULSE_WHITE - RIM_WHITE) * flash;
        pose.pushPose();
        pose.translate(0, LIFT, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-zone.yaw()));
        Decal d = new Decal(buffers.getBuffer(TYPE), pose.last(), zone.color(), rimWhite, appear, appear * rimAlpha);
        float fill = zone.fill(partialTick);
        switch (zone.shape()) {
            case CIRCLE -> circle(d, zone.size(), fill);
            case RING -> ring(d, zone.size(), zone.length(), fill);
            case LINE -> line(d, zone.size(), zone.length(), fill);
            case CONE -> cone(d, zone.size() * Mth.DEG_TO_RAD, zone.length(), fill);
            case SQUARE -> square(d, zone.size(), fill);
        }
        pose.popPose();
    }

    // ------------------------------------------------------------------ shapes (zone space: +z is the direction)

    private static void circle(Decal d, float r, float fill) {
        int n = segments(r);
        float[][] edge = circlePoints(r, n);
        d.fan(0, 0, edge, true, BASE_ALPHA, BASE_ALPHA, d.dark);
        float rf = fill * r;
        if (rf > MIN_FILL) {
            float[][] front = circlePoints(rf, n);
            d.fan(0, 0, front, true, FILL_ALPHA_START, FILL_ALPHA_FRONT, d.accent);
            d.strip(front, true, 1, FRONT.out, Math.min(FRONT.in, rf), FRONT, d.front, d.appear);
        }
        d.strip(edge, true, 1, RIM.out, Math.min(RIM.in, r), RIM, d.rim, d.rimAlpha);
    }

    /** Fills outward from the inner radius (the safe hole) to the outer one; both edges get a rim. */
    private static void ring(Decal d, float outer, float inner, float fill) {
        int n = segments(outer);
        float width = outer - inner;
        d.annulus(inner, outer, n, BASE_ALPHA, BASE_ALPHA, d.dark);
        float rf = inner + fill * width;
        if (rf - inner > MIN_FILL) {
            d.annulus(inner, rf, n, FILL_ALPHA_START, FILL_ALPHA_FRONT, d.accent);
            d.strip(circlePoints(rf, n), true, 1, FRONT.out, Math.min(FRONT.in, rf - inner), FRONT, d.front, d.appear);
        }
        d.strip(circlePoints(outer, n), true, 1, RIM.out, Math.min(RIM.in, width), RIM, d.rim, d.rimAlpha);
        if (inner > MIN_FILL) {
            d.strip(circlePoints(inner, n), true, -1, Math.min(RIM.out, inner), Math.min(RIM.in, width), RIM, d.rim, d.rimAlpha);
        }
    }

    /** From the zone's position along the direction; fills from there to the end. */
    private static void line(Decal d, float halfWidth, float length, float fill) {
        float[][] edge = {{-halfWidth, halfWidth, halfWidth, -halfWidth}, {0, 0, length, length}};
        d.fan(0, length / 2, edge, true, BASE_ALPHA, BASE_ALPHA, d.dark);
        float zf = fill * length;
        if (zf > MIN_FILL) {
            d.quad(-halfWidth, 0, halfWidth, zf, FILL_ALPHA_START, FILL_ALPHA_FRONT, d.accent);
            d.strip(new float[][]{{-halfWidth, halfWidth}, {zf, zf}}, false, -1, FRONT.out, Math.min(FRONT.in, zf), FRONT, d.front, d.appear);
        }
        d.strip(edge, true, 1, RIM.out, Math.min(RIM.in, halfWidth), RIM, d.rim, d.rimAlpha);
    }

    /** An angular wedge from its apex at the zone's position; fills outward from the apex. */
    private static void cone(Decal d, float halfAngle, float reach, float fill) {
        int n = Mth.clamp(Mth.ceil(2 * halfAngle * reach * 3), 6, 96);
        float[][] arc = arcPoints(reach, halfAngle, n);
        d.fan(0, 0, arc, false, BASE_ALPHA, BASE_ALPHA, d.dark);
        float rf = fill * reach;
        if (rf > MIN_FILL) {
            float[][] front = arcPoints(rf, halfAngle, n);
            d.fan(0, 0, front, false, FILL_ALPHA_START, FILL_ALPHA_FRONT, d.accent);
            d.strip(front, false, -1, FRONT.out, Math.min(FRONT.in, rf), FRONT, d.front, d.appear);
        }
        // The outline: apex, then the arc. Its inner glow stops short of the wedge's incircle so the sides never cross.
        float[][] edge = new float[2][n + 2];
        System.arraycopy(arc[0], 0, edge[0], 1, n + 1);
        System.arraycopy(arc[1], 0, edge[1], 1, n + 1);
        float sin = Mth.sin(halfAngle);
        float incircle = reach * sin / (1 + sin);
        d.strip(edge, true, 1, RIM.out, Math.min(RIM.in, incircle * 0.9f), RIM, d.rim, d.rimAlpha);
    }

    private static void square(Decal d, float half, float fill) {
        float[][] edge = squarePoints(half);
        d.fan(0, 0, edge, true, BASE_ALPHA, BASE_ALPHA, d.dark);
        float hf = fill * half;
        if (hf > MIN_FILL) {
            float[][] front = squarePoints(hf);
            d.fan(0, 0, front, true, FILL_ALPHA_START, FILL_ALPHA_FRONT, d.accent);
            d.strip(front, true, 1, FRONT.out, Math.min(FRONT.in, hf), FRONT, d.front, d.appear);
        }
        d.strip(edge, true, 1, RIM.out, Math.min(RIM.in, half), RIM, d.rim, d.rimAlpha);
    }

    private static int segments(float radius) {
        return Mth.clamp(Mth.ceil(radius * 8), 24, 128);
    }

    /** {x[], z[]} around a full circle. */
    private static float[][] circlePoints(float r, int n) {
        float[][] p = new float[2][n];
        for (int i = 0; i < n; i++) {
            float a = Mth.TWO_PI * i / n;
            p[0][i] = Mth.sin(a) * r;
            p[1][i] = Mth.cos(a) * r;
        }
        return p;
    }

    /** {x[], z[]}: n + 1 points from -halfAngle to +halfAngle around the +z axis. */
    private static float[][] arcPoints(float r, float halfAngle, int n) {
        float[][] p = new float[2][n + 1];
        for (int i = 0; i <= n; i++) {
            float a = -halfAngle + 2 * halfAngle * i / n;
            p[0][i] = Mth.sin(a) * r;
            p[1][i] = Mth.cos(a) * r;
        }
        return p;
    }

    private static float[][] squarePoints(float h) {
        return new float[][]{{-h, h, h, -h}, {-h, -h, h, h}};
    }

    // ------------------------------------------------------------------ geometry

    /** Emits the layers of one zone into the buffer. Colours are {r, g, b} in 0..1. */
    private static final class Decal {
        final VertexConsumer vc;
        final PoseStack.Pose pose;
        final float[] accent, dark, rim, front;
        final float appear, rimAlpha;

        Decal(VertexConsumer vc, PoseStack.Pose pose, int rgb, float rimWhite, float appear, float rimAlpha) {
            this.vc = vc;
            this.pose = pose;
            accent = new float[]{((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f};
            dark = tint(accent, 0, BASE_DARK);
            rim = tint(accent, 1, rimWhite);
            front = tint(accent, 1, FRONT_WHITE);
            this.appear = appear;
            this.rimAlpha = rimAlpha;
        }

        /** The accent moved toward {@code target} (0 black, 1 white) by {@code t}; t = BASE_DARK with target 0 scales it. */
        private static float[] tint(float[] c, float target, float t) {
            if (target == 0) return new float[]{c[0] * t, c[1] * t, c[2] * t};
            return new float[]{c[0] + (1 - c[0]) * t, c[1] + (1 - c[1]) * t, c[2] + (1 - c[2]) * t};
        }

        void vertex(float x, float z, float[] c, float a, float u, float v) {
            vc.addVertex(pose, x, 0, z).setColor(c[0], c[1], c[2], a).setUv(u, v).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
        }

        /** Triangles from (cx, cz) to each edge of a polyline (closed: back to its start), alpha from centre to edge. */
        void fan(float cx, float cz, float[][] p, boolean closed, float aCentre, float aEdge, float[] c) {
            int n = p[0].length, edges = closed ? n : n - 1;
            float ac = aCentre * appear, ae = aEdge * appear;
            for (int i = 0; i < edges; i++) {
                int j = (i + 1) % n;
                vertex(cx, cz, c, ac, SOLID_U, SOLID_V);
                vertex(p[0][i], p[1][i], c, ae, SOLID_U, SOLID_V);
                vertex(p[0][j], p[1][j], c, ae, SOLID_U, SOLID_V);
                vertex(cx, cz, c, ac, SOLID_U, SOLID_V);
            }
        }

        /** A band between two circles, alpha from the inner to the outer one. */
        void annulus(float r0, float r1, int n, float a0, float a1, float[] c) {
            float[][] in = circlePoints(r0, n), out = circlePoints(r1, n);
            a0 *= appear;
            a1 *= appear;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                vertex(in[0][i], in[1][i], c, a0, SOLID_U, SOLID_V);
                vertex(out[0][i], out[1][i], c, a1, SOLID_U, SOLID_V);
                vertex(out[0][j], out[1][j], c, a1, SOLID_U, SOLID_V);
                vertex(in[0][j], in[1][j], c, a0, SOLID_U, SOLID_V);
            }
        }

        /** An axis-aligned rectangle, alpha from z0 to z1. */
        void quad(float x0, float z0, float x1, float z1, float a0, float a1, float[] c) {
            a0 *= appear;
            a1 *= appear;
            vertex(x0, z0, c, a0, SOLID_U, SOLID_V);
            vertex(x1, z0, c, a0, SOLID_U, SOLID_V);
            vertex(x1, z1, c, a1, SOLID_U, SOLID_V);
            vertex(x0, z1, c, a1, SOLID_U, SOLID_V);
        }

        /**
         * A strip along a polyline, {@code out} blocks to its outer side and {@code in} to its inner side, textured
         * across with a band profile (u = 0 at the band's outer end). For a closed polygon {@code side} 1 puts the
         * outer side away from its inside, -1 toward it; for an open polyline 1 is to the right of its direction
         * (x right, z up), -1 to the left. The inner half is mitered. The outer half is mitered at gentle bends and
         * gets a round join at sharp outward corners (a miter would draw the soft dark edge out into a spike).
         */
        void strip(float[][] p, boolean closed, int side, float out, float in, Band band, float[] c, float alpha) {
            int n = p[0].length, edges = closed ? n : n - 1;
            if (closed) side *= signedArea(p) >= 0 ? 1 : -1;
            float[] dx = new float[edges], dz = new float[edges], nx = new float[edges], nz = new float[edges];
            for (int i = 0; i < edges; i++) {
                int j = (i + 1) % n;
                float x = p[0][j] - p[0][i], z = p[1][j] - p[1][i];
                float len = Mth.sqrt(x * x + z * z);
                if (len < 1e-6f) len = 1;
                dx[i] = x / len;
                dz[i] = z / len;
                nx[i] = side * dz[i];
                nz[i] = side * -dx[i];
            }
            float[] mx = new float[n], mz = new float[n];
            int[] before = new int[n], after = new int[n];
            boolean[] round = new boolean[n];
            for (int i = 0; i < n; i++) {
                int prev = closed ? (i - 1 + edges) % edges : Math.max(i - 1, 0);
                int next = closed ? i % edges : Math.min(i, edges - 1);
                before[i] = prev;
                after[i] = next;
                float dot = nx[prev] * nx[next] + nz[prev] * nz[next];
                float k = 1 + dot;
                float x = k > 1e-3f ? (nx[prev] + nx[next]) / k : nx[next], z = k > 1e-3f ? (nz[prev] + nz[next]) / k : nz[next];
                float m = Mth.sqrt(x * x + z * z);
                if (m > MITER_LIMIT) {
                    x *= MITER_LIMIT / m;
                    z *= MITER_LIMIT / m;
                }
                mx[i] = x;
                mz[i] = z;
                // sharp, and the outer side is the outside of the turn
                round[i] = prev != next && dot < SHARP_CORNER_COS && nx[prev] * dx[next] + nz[prev] * dz[next] < 0;
            }
            float width = band.out + band.in;
            float uOut = texU((band.out - out) / width), uLine = texU(band.out / width), uIn = texU((band.out + in) / width);
            for (int e = 0; e < edges; e++) {
                int i = e, j = (e + 1) % n;
                float oxi = round[i] ? nx[e] : mx[i], ozi = round[i] ? nz[e] : mz[i];
                float oxj = round[j] ? nx[e] : mx[j], ozj = round[j] ? nz[e] : mz[j];
                vertex(p[0][i] + oxi * out, p[1][i] + ozi * out, c, alpha, uOut, band.v);
                vertex(p[0][j] + oxj * out, p[1][j] + ozj * out, c, alpha, uOut, band.v);
                vertex(p[0][j], p[1][j], c, alpha, uLine, band.v);
                vertex(p[0][i], p[1][i], c, alpha, uLine, band.v);
                vertex(p[0][i], p[1][i], c, alpha, uLine, band.v);
                vertex(p[0][j], p[1][j], c, alpha, uLine, band.v);
                vertex(p[0][j] - mx[j] * in, p[1][j] - mz[j] * in, c, alpha, uIn, band.v);
                vertex(p[0][i] - mx[i] * in, p[1][i] - mz[i] * in, c, alpha, uIn, band.v);
            }
            for (int i = 0; i < n; i++) {
                if (!round[i]) continue;
                float ax = nx[before[i]], az = nz[before[i]], bx = nx[after[i]], bz = nz[after[i]];
                float turn = (float) Math.acos(Mth.clamp(ax * bx + az * bz, -1f, 1f));
                int steps = Math.max(2, Mth.ceil(turn / ROUND_STEP));
                float px = p[0][i], pz = p[1][i];
                float lx = ax, lz = az;
                for (int s = 1; s <= steps; s++) {
                    float t = s / (float) steps;
                    float x = ax + (bx - ax) * t, z = az + (bz - az) * t;
                    float len = Mth.sqrt(x * x + z * z);
                    x /= len;
                    z /= len;
                    vertex(px + lx * out, pz + lz * out, c, alpha, uOut, band.v);
                    vertex(px + x * out, pz + z * out, c, alpha, uOut, band.v);
                    vertex(px, pz, c, alpha, uLine, band.v);
                    vertex(px, pz, c, alpha, uLine, band.v);
                    lx = x;
                    lz = z;
                }
            }
        }

        /** Profile position 0..1 to a texture u on texel centres (no wrap-around under linear filtering). */
        private static float texU(float t) {
            return (0.5f + 63f * Mth.clamp(t, 0f, 1f)) / 64f;
        }

        private static float signedArea(float[][] p) {
            float a = 0;
            int n = p[0].length;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                a += p[0][i] * p[1][j] - p[0][j] * p[1][i];
            }
            return a;
        }
    }
}
