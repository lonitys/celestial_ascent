package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The projectile ward's shell ({@link CelestialBoss#isWarded()}): a thin translucent ellipsoid in the boss's accent
 * colour, fitted to its model ({@link #fit}) and turning with its body. Almost clear where one looks straight through
 * it, it brightens toward its outline into a soft glow with a crisp line at the very edge (worked out per vertex from the
 * view direction), and a faint band of light rises through it. It swells into place as the ward rises, flashes when a
 * projectile bounces off, and widens as it fades. No particles.
 */
final class WardShell {
    private WardShell() {}

    /** The warning zone's texture: only its solid white texel is used. */
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/warning_zone.png");
    private static final float SOLID_U = 0.5f, SOLID_V = 40 / 64f;

    /**
     * Fast and Fancy graphics: translucent, colour only (no depth writes), without culling, full bright (the beacon-beam
     * shader: no lighting, fog), the quads sorted back to front so the far side of the shell draws first. Into the main
     * target, whose depth already holds the boss's body: the body hides the shell's far side and the near side shows
     * over it.
     */
    private static final RenderType TYPE = shellType("_ward_shell", RenderStateShard.COLOR_WRITE, RenderStateShard.MAIN_TARGET);
    /**
     * Fabulous graphics: the same into the item/entity target, so the transparency pass composites it with water and
     * glass in the right order, but writing depth too. That target's depth is copied from the main one before entities
     * draw, so it holds the terrain but not the boss's body; a colour-only shell would carry the terrain's depth there
     * and be sorted behind the body. With its own depth the composite puts its near side in front of the body.
     */
    private static final RenderType TYPE_FABULOUS = shellType("_ward_shell_fabulous", RenderStateShard.COLOR_DEPTH_WRITE,
            RenderStateShard.ITEM_ENTITY_TARGET);

    private static RenderType shellType(String name, RenderStateShard.WriteMaskStateShard mask, RenderStateShard.OutputStateShard target) {
        return RenderType.create(CelestialAscent.MODID + name, DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 262144, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.RENDERTYPE_BEACON_BEAM_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(TEXTURE, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(mask)
                        .setOutputState(target)
                        .createCompositeState(false));
    }

    private static final int SEGMENTS = 64, RINGS = 32;
    /** Alpha where one looks straight through, of the soft glow toward the outline, of the line at the edge, and of the band. */
    private static final float FILL = 0.06f, GLOW = 0.42f, LINE = 0.55f, BAND = 0.14f;
    /** Ticks for the band to rise through the shell. */
    private static final float BAND_TICKS = 34;
    /** Share of the model's vertices the shell must enclose (a stray spike may poke through), and the room around them. */
    private static final float ENCLOSE = 0.985f, MARGIN = 0.35f;
    /** A model this much longer front to back than wide gets an egg along its body; others a shell round in plan. */
    private static final float LONG = 1.6f;

    /** A shell fitted to a model, in model blocks before the stage scale: centre and radii along x, y and z. */
    record Fit(float cx, float cy, float cz, float rx, float ry, float rz) {}

    /** A fit and the baked model it was measured on. */
    private record Fitted(BakedGeoModel model, @Nullable Fit fit) {}

    /** Fits per model resource, measured once (and again when a resource reload bakes the model anew). */
    private static final Map<ResourceLocation, Fitted> FITS = new HashMap<>();

    /** The shell's fit for a model, measured on first use and kept per model resource. Null for a model without cubes. */
    @Nullable
    static Fit fitFor(ResourceLocation id, BakedGeoModel model) {
        Fitted f = FITS.get(id);
        if (f == null || f.model() != model) {
            f = new Fitted(model, fit(model));
            FITS.put(id, f);
        }
        return f.fit();
    }

    /**
     * Fits the shell to a baked model's cubes in their rest pose: the box around them gives the centre and the proportions
     * (round in plan, or longer along z for a long body), then the ellipsoid of those proportions that holds
     * {@link #ENCLOSE} of the vertices, plus {@link #MARGIN}. Null for a model without cubes.
     */
    @Nullable
    static Fit fit(BakedGeoModel model) {
        List<Vector3f> points = new ArrayList<>();
        for (GeoBone bone : model.topLevelBones()) collect(bone, points);
        if (points.isEmpty()) return null;
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (Vector3f p : points) {
            for (int i = 0; i < 3; i++) {
                min[i] = Math.min(min[i], p.get(i));
                max[i] = Math.max(max[i], p.get(i));
            }
        }
        float cx = (min[0] + max[0]) / 2, cy = (min[1] + max[1]) / 2, cz = (min[2] + max[2]) / 2;
        float ax = Math.max(0.3f, (max[0] - min[0]) / 2), ay = Math.max(0.3f, (max[1] - min[1]) / 2), az = Math.max(0.3f, (max[2] - min[2]) / 2);
        if (az < LONG * ax) ax = az = Math.max(ax, az);
        float[] d = new float[points.size()];
        for (int i = 0; i < d.length; i++) {
            Vector3f p = points.get(i);
            float x = (p.x - cx) / ax, y = (p.y - cy) / ay, z = (p.z - cz) / az;
            d[i] = Mth.sqrt(x * x + y * y + z * z);
        }
        Arrays.sort(d);
        float s = Math.max(1, d[Math.min(d.length - 1, (int) (ENCLOSE * d.length))]);
        return new Fit(cx, cy, cz, ax * s + MARGIN, ay * s + MARGIN, az * s + MARGIN);
    }

    private static void collect(GeoBone bone, List<Vector3f> points) {
        for (GeoCube cube : bone.getCubes()) {
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) continue;
                for (GeoVertex v : quad.vertices()) points.add(new Vector3f(v.position()));
            }
        }
        for (GeoBone child : bone.getChildBones()) collect(child, points);
    }

    /**
     * Draws the shell of a warded boss (or one whose ward just dropped) around the entity's position in the pose, turned
     * with its body as its model is.
     */
    static void render(CelestialBoss boss, Fit fit, float partialTick, PoseStack poseStack, MultiBufferSource buffers) {
        float shown = boss.wardShell(partialTick);
        if (shown <= 0.001f) return;
        float flash = boss.wardFlash(partialTick);
        float grow = boss.stageScale(partialTick);
        // Swells into place as it rises, widens as it fades.
        float swell = boss.isWarded() ? 0.86f + 0.14f * shown : 1 + 0.12f * (1 - shown);
        float rx = fit.rx() * grow * swell, ry = fit.ry() * grow * swell, rz = fit.rz() * grow * swell;
        float cx = fit.cx() * grow, cy = fit.cy() * grow, cz = fit.cz() * grow;
        int rgb = CelestialBoss.accentColor(boss.bossId().getPath());
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        // The body's turn, as GeckoLib turns the model; the eye in the shell's own frame.
        float turn = 180f - Mth.rotLerp(partialTick, boss.yBodyRotO, boss.yBodyRot);
        Vec3 eyeWorld = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(boss.getPosition(partialTick));
        Vector3f eye = new Vector3f((float) eyeWorld.x, (float) eyeWorld.y, (float) eyeWorld.z).rotateY(-turn * Mth.DEG_TO_RAD);
        float age = boss.wardAge(partialTick);
        float band = (age % BAND_TICKS) / BAND_TICKS * 1.3f - 0.15f; // the band's height, 0 bottom to 1 top

        float[][] px = new float[RINGS + 1][SEGMENTS + 1], py = new float[RINGS + 1][SEGMENTS + 1], pz = new float[RINGS + 1][SEGMENTS + 1];
        float[][] nx = new float[RINGS + 1][SEGMENTS + 1], ny = new float[RINGS + 1][SEGMENTS + 1], nz = new float[RINGS + 1][SEGMENTS + 1];
        int[][] col = new int[RINGS + 1][SEGMENTS + 1];
        for (int i = 0; i <= RINGS; i++) {
            float theta = Mth.PI * i / RINGS;
            float sinT = Mth.sin(theta), cosT = Mth.cos(theta);
            float yn = 1 - i / (float) RINGS;
            float d = (yn - band) / 0.07f;
            float glowBand = (float) Math.exp(-d * d);
            for (int j = 0; j <= SEGMENTS; j++) {
                float phi = Mth.TWO_PI * j / SEGMENTS;
                float ux = sinT * Mth.cos(phi), uy = cosT, uz = sinT * Mth.sin(phi);
                float x = cx + rx * ux, y = cy + ry * uy, z = cz + rz * uz;
                // Ellipsoid normal, and how squarely the eye looks at it.
                float mx = ux / rx, my = uy / ry, mz = uz / rz;
                float ml = Math.max(1.0E-6f, Mth.sqrt(mx * mx + my * my + mz * mz));
                mx /= ml;
                my /= ml;
                mz /= ml;
                float vx = x - eye.x, vy = y - eye.y, vz = z - eye.z;
                float vl = Mth.sqrt(vx * vx + vy * vy + vz * vz);
                float facing = vl < 1.0E-4f ? 1 : Math.abs((mx * vx + my * vy + mz * vz) / vl);
                float edge = 1 - facing;
                float soft = edge * edge * Mth.sqrt(edge);
                float e2 = edge * edge, e4 = e2 * e2;
                float line = e4 * e4 * e2;
                float a = shown * (FILL + GLOW * soft + LINE * line + BAND * glowBand * (0.35f + soft) + flash * (0.15f + 0.55f * soft));
                float white = Math.min(1, 0.12f * soft + 0.55f * line + 0.3f * glowBand + 0.5f * flash);
                px[i][j] = x;
                py[i][j] = y;
                pz[i][j] = z;
                nx[i][j] = mx;
                ny[i][j] = my;
                nz[i][j] = mz;
                col[i][j] = argb(Math.min(1, a), r + (1 - r) * white, g + (1 - g) * white, b + (1 - b) * white);
            }
        }
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(turn));
        PoseStack.Pose pose = poseStack.last();
        VertexConsumer vc = buffers.getBuffer(Minecraft.useShaderTransparency() ? TYPE_FABULOUS : TYPE);
        for (int i = 0; i < RINGS; i++) {
            for (int j = 0; j < SEGMENTS; j++) {
                vertex(vc, pose, px, py, pz, nx, ny, nz, col, i, j);
                vertex(vc, pose, px, py, pz, nx, ny, nz, col, i + 1, j);
                vertex(vc, pose, px, py, pz, nx, ny, nz, col, i + 1, j + 1);
                vertex(vc, pose, px, py, pz, nx, ny, nz, col, i, j + 1);
            }
        }
        poseStack.popPose();
    }

    private static int argb(float a, float r, float g, float b) {
        return (int) (Mth.clamp(a, 0, 1) * 255) << 24 | (int) (Mth.clamp(r, 0, 1) * 255) << 16
                | (int) (Mth.clamp(g, 0, 1) * 255) << 8 | (int) (Mth.clamp(b, 0, 1) * 255);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float[][] px, float[][] py, float[][] pz,
                               float[][] nx, float[][] ny, float[][] nz, int[][] col, int i, int j) {
        int c = col[i][j];
        vc.addVertex(pose, px[i][j], py[i][j], pz[i][j]).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, c >>> 24)
                .setUv(SOLID_U, SOLID_V).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx[i][j], ny[i][j], nz[i][j]);
    }
}
