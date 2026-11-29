package com.celestialascent.client.fx;

import com.celestialascent.CelestialAscent;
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

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;

/**
 * The 1.21.1 backend: three render types on the particle shader (position, texture, colour, light; fog; no lighting
 * from normals) with the mipmapped block atlas, so the vanilla sprites animate as they do on blocks. None writes depth,
 * none culls faces (sheets are seen from both sides). They draw into the translucent target, which with Fabulous
 * graphics is composited with water by depth. Render thread only.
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

    /** Translucent sheets, sorted back to front on upload. */
    static final RenderType SHEET = type("sheet", RenderStateShard.TRANSLUCENT_TRANSPARENCY, true, RenderStateShard.COLOR_WRITE);
    /** Bands on the sheets: a batch of their own after the sheets, so foam always lies on its water. */
    static final RenderType SHEET_TOP = type("sheet_top", RenderStateShard.TRANSLUCENT_TRANSPARENCY, true, RenderStateShard.COLOR_WRITE);
    /** Additive glow (order free). */
    static final RenderType GLOW = type("glow", RenderStateShard.LIGHTNING_TRANSPARENCY, false, RenderStateShard.COLOR_WRITE);
    /**
     * The sheets' depth, no colour: drawn last, after the warning zones on top. The shader drops fragments below 0.1
     * alpha, so faint fringes leave no depth. With Fabulous graphics it lands in the translucent target's depth, which
     * the composite sorts clouds and weather by.
     */
    static final RenderType DEPTH = type("depth", RenderStateShard.NO_TRANSPARENCY, false, RenderStateShard.DEPTH_WRITE);
    private static final RenderType[] TYPES = {SHEET, SHEET_TOP, GLOW, DEPTH};

    private final MultiBufferSource.BufferSource source;
    private final VertexConsumer[] consumers = new VertexConsumer[TYPES.length];
    private static final Map<String, ResourceLocation> IDS = new HashMap<>();
    private final Map<String, Sprite> sprites = new HashMap<>();
    private TextureAtlas atlas;
    private int vertices;

    VanillaFxBackend() {
        SequencedMap<RenderType, ByteBufferBuilder> fixed = new LinkedHashMap<>();
        for (RenderType t : TYPES) fixed.put(t, new ByteBufferBuilder(1 << 18));
        source = MultiBufferSource.immediateWithBuffers(fixed, new ByteBufferBuilder(1 << 16));
    }

    /**
     * A new frame: counters reset, sprites looked up again (a resource reload re-stitches the atlas in place, moving
     * them).
     */
    void begin() {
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

    /** Draws the colour layers, in order (the depth pass waits for {@link #endDepth}). */
    void endEffects() {
        for (int i = 0; i < TYPES.length; i++) {
            if (TYPES[i] == DEPTH) continue;
            source.endBatch(TYPES[i]);
            consumers[i] = null;
        }
    }

    /** Writes the sheets' depth, after the warning zones drawn on top of them. */
    void endDepth() {
        source.endBatch(DEPTH);
        consumers[Layer.DEPTH.ordinal()] = null;
    }

    /** Where the warning zones drawn on top go (their own render type, through the shared buffer). */
    MultiBufferSource buffers() {
        return source;
    }

    /** Draws the zones handed to {@link #buffers()}, into the translucent target like the sheets under them. */
    void endZones() {
        RenderStateShard.TRANSLUCENT_TARGET.setupRenderState();
        source.endBatch();
        RenderStateShard.TRANSLUCENT_TARGET.clearRenderState();
    }
}
