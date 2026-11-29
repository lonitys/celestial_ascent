package com.celestialascent.client.fx;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.client.WarningZoneRenderer;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;

/**
 * The 1.21.1 backend: five render types on the particle shader (position, texture, colour, light; fog; no lighting from
 * normals) with the mipmapped block atlas, so the vanilla sprites animate as they do on blocks. The solid layer writes
 * colour and depth, the two depth layers depth alone; none culls faces (sheets are seen from both sides); all test depth,
 * so blocks hide them and glow hides behind the sheets' depth. They draw into the translucent target, which with Fabulous
 * graphics is composited with water by depth. The warning zones drawn on top go through their own renderer
 * ({@link WarningZoneRenderer#renderOnTop}) into the shared buffer. The local fog and the sky flash go through NeoForge's
 * fog events ({@code ViewportEvent.RenderFog}, {@code ComputeFogColor}) and vanilla's own lightning sky flash
 * ({@code ClientLevel#setSkyFlashTime}, capped by vanilla and switched off by its "Hide Lightning Flashes"). Render
 * thread only.
 */
final class VanillaFxBackend implements FxBackend {
    private static RenderType type(String name, RenderStateShard.TransparencyStateShard blend, boolean sorted,
                                   RenderStateShard.WriteMaskStateShard write) {
        return RenderType.create(CelestialAscent.MODID + "_fx_" + name, DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS,
                1 << 16, false, sorted, RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getParticleShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_BLOCKS, false, true))
                        .setTransparencyState(blend)
                        .setLightmapState(RenderStateShard.LIGHTMAP)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(write)
                        .setOutputState(RenderStateShard.TRANSLUCENT_TARGET)
                        .createCompositeState(false));
    }

    /** Translucent sheets with their bands, spray and crystals, sorted back to front on upload (a stable sort). */
    static final RenderType SHEET = type("sheet", RenderStateShard.TRANSLUCENT_TRANSPARENCY, true, RenderStateShard.COLOR_WRITE);
    /** Additive glow (order free), tested against the sheets' depth written just before it. */
    static final RenderType GLOW = type("glow", RenderStateShard.LIGHTNING_TRANSPARENCY, false, RenderStateShard.COLOR_WRITE);
    /**
     * The sheets' depth, no colour: drawn after the warning zones on top. The shader drops fragments below 0.1 alpha, so
     * faint fringes leave no depth. With Fabulous graphics it lands in the translucent target's depth, which the
     * composite sorts clouds and weather by.
     */
    static final RenderType DEPTH = type("depth", RenderStateShard.NO_TRANSPARENCY, false, RenderStateShard.DEPTH_WRITE);
    /** The lightning cores' depth, after the glow (a layer of its own, so the glow never fights its own core's depth). */
    static final RenderType CORE_DEPTH = type("core_depth", RenderStateShard.NO_TRANSPARENCY, false, RenderStateShard.DEPTH_WRITE);
    /** Opaque debris, colour and depth (the shader drops fragments under 0.1 alpha: a feather is a cutout). */
    static final RenderType SOLID = type("solid", RenderStateShard.NO_TRANSPARENCY, false, RenderStateShard.COLOR_DEPTH_WRITE);
    /** By {@link FxBackend.Layer} ordinal. */
    private static final RenderType[] TYPES = {SHEET, GLOW, DEPTH, CORE_DEPTH, SOLID};

    private final MultiBufferSource.BufferSource source;
    private final VertexConsumer[] consumers = new VertexConsumer[TYPES.length];
    private static final Map<String, ResourceLocation> IDS = new HashMap<>();
    private final Map<String, Sprite> sprites = new HashMap<>();
    private TextureAtlas atlas;
    private int vertices;

    @Override
    public void begin() {
        vertices = 0;
        atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        sprites.clear();
    }

    @Override
    public Sprite sprite(String id) {
        Sprite s = sprites.get(id);
        if (s == null) {
            TextureAtlasSprite t = atlas.getSprite(IDS.computeIfAbsent(id, ResourceLocation::parse));
            s = new Sprite(t.getU0(), t.getV0(), t.getU1(), t.getV1());
            sprites.put(id, s);
        }
        return s;
    }

    @Override
    public void quad(Layer layer, float[] q, int[] argb, int light) {
        int i = layer.ordinal();
        VertexConsumer vc = consumers[i];
        if (vc == null) vc = consumers[i] = source.getBuffer(TYPES[i]);
        for (int k = 0; k < 4; k++) {
            int o = k * 5;
            vc.addVertex(q[o], q[o + 1], q[o + 2]).setUv(q[o + 3], q[o + 4]).setColor(argb[k]).setLight(light);
        }
        vertices += 4;
    }

    @Override
    public int vertices() {
        return vertices;
    }

    private void end(Layer layer) {
        source.endBatch(TYPES[layer.ordinal()]);
        consumers[layer.ordinal()] = null;
    }

    @Override
    public void endSolid() {
        end(Layer.SOLID);
    }

    @Override
    public void endSheets() {
        end(Layer.SHEET);
    }

    @Override
    public void zoneOnTop(WarningZone zone, double x, double y, double z, float partialTick) {
        WarningZoneRenderer.renderOnTop(zone, x, y, z, partialTick, source);
    }

    /**
     * Draws the zones handed to {@link #zoneOnTop}: their render type is not one of the fixed four, so it went to the
     * shared buffer, and ending the last batch draws exactly it (the depth and glow layers wait), into the translucent
     * target like the sheets under it.
     */
    @Override
    public void endZones() {
        RenderStateShard.TRANSLUCENT_TARGET.setupRenderState();
        source.endLastBatch();
        RenderStateShard.TRANSLUCENT_TARGET.clearRenderState();
    }

    @Override
    public void endDepth() {
        end(Layer.DEPTH);
    }

    @Override
    public void endGlow() {
        end(Layer.GLOW);
        end(Layer.CORE_DEPTH);
    }

    // ------------------------------------------------------------------ fog and flash

    /** This frame's local fog (colour, strength) and sky flash, as the renderer set them; read by the fog events. */
    private static int fogRgb;
    private static float fogStrength, flashStrength;
    /** Whether the fog events are listened to (once per game, whatever backend instance comes first). */
    private static boolean listening;

    VanillaFxBackend() {
        this(true);
    }

    @Override
    public void fog(int rgb, float strength) {
        fogRgb = rgb;
        fogStrength = Math.max(0, Math.min(1, strength));
    }

    @Override
    public void flash(float strength) {
        float before = flashStrength;
        flashStrength = Math.max(0, Math.min(1, strength));
        // vanilla's own lightning sky flash brightens the sky dome (capped at 45 % toward pale blue by vanilla itself and
        // off with its "Hide Lightning Flashes"): two ticks, asked for when a flash starts
        if (flashStrength > 0.05f && before <= 0.05f) {
            var level = Minecraft.getInstance().level;
            if (level != null && level.getSkyFlashTime() <= 0) level.setSkyFlashTime(2);
        }
    }

    /**
     * The fog's distances: a volume's fog closes in toward {@link FxBackend#FOG_NEAREST} blocks (never nearer, and never
     * farther than the game's own fog already is), starting near the camera; the sky fogs over with it.
     */
    private static void renderFog(ViewportEvent.RenderFog e) {
        float k = fogStrength;
        if (k <= 0.001f) return;
        float far = e.getFarPlaneDistance(), near = e.getNearPlaneDistance();
        float nearest = Math.min(far, FOG_NEAREST); // never nearer than 24, never farther than the game's own fog
        float open = (1 - k) * (1 - k) * (1 - k); // as the eye sees it: strength 0.7 is already a near whiteout
        float end = nearest + (far - nearest) * open;
        float start = near + (Math.min(near, end * 0.04f) - near) * k;
        e.setFarPlaneDistance(end);
        e.setNearPlaneDistance(Math.min(start, end - 1));
        e.setCanceled(true); // NeoForge applies the new distances only for a cancelled event
    }

    /**
     * The fog colour: toward the volume's colour by its strength (as bright as the game's own fog is: a blizzard by night
     * is a dark haze, not a lit one), then brightened by a flash (never to white).
     */
    private static void fogColor(ViewportEvent.ComputeFogColor e) {
        float r = e.getRed(), g = e.getGreen(), b = e.getBlue();
        float k = fogStrength;
        if (k > 0.001f) {
            float m = 0.85f * k;
            float light = Math.max(0.1f, Math.min(1, (0.3f * r + 0.59f * g + 0.11f * b) / 0.8f)); // the day's fog is about 0.8
            r += (((fogRgb >> 16) & 255) / 255f * light - r) * m;
            g += (((fogRgb >> 8) & 255) / 255f * light - g) * m;
            b += ((fogRgb & 255) / 255f * light - b) * m;
        }
        float f = flashStrength * FLASH_MOST;
        if (f > 0.001f) {
            r += (0.82f - r) * f;
            g += (0.86f - g) * f;
            b += (1.0f - b) * f;
        }
        e.setRed(r);
        e.setGreen(g);
        e.setBlue(b);
    }

    private VanillaFxBackend(boolean listen) {
        SequencedMap<RenderType, ByteBufferBuilder> fixed = new LinkedHashMap<>();
        for (RenderType t : TYPES) fixed.put(t, new ByteBufferBuilder(1 << 18));
        source = MultiBufferSource.immediateWithBuffers(fixed, new ByteBufferBuilder(1 << 16));
        if (listen && !listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener(VanillaFxBackend::renderFog);
            NeoForge.EVENT_BUS.addListener(VanillaFxBackend::fogColor);
        }
    }
}
