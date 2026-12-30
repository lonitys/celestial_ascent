package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RegisterNamedRenderTypesEvent;

import java.util.Optional;

/**
 * The render type of what glows on a 3D weapon, named {@code celestialascent:weapon_glow} in its models (datagen.ItemModelGen):
 * NeoForge's {@code neoforge:item_unlit}, except that it asks at every draw whether a shader pack is on.
 * <p>
 * While one is, Iris draws nothing with a shader it does not know, and NeoForge's is one. The shaders it knows are vanilla's:
 * their getters in GameRenderer then answer with the pack's. So a pack is on whenever the emissive entity shader's getter
 * answers with another shader than the game's own. What is drawn then depends on who draws:
 * <ul>
 * <li>Iris from 1.8.12 on calls {@code draw}, as the game itself does. The same quads are drawn twice, as
 * {@link GlowLayer} does it for the armour and the creatures: with the pack's plain entity shader, then with its emissive one.
 * Only a part of that second light is added, all of it burns out to white (BSL's by day).</li>
 * <li>Iris up to 1.8.8 (and Oculus) only sets up the states and draws the quads itself, once: with the emissive shader. So the
 * weapon glows, but as that shader only adds light to what is behind, a free crystal takes on the colour of the sky by day.</li>
 * </ul>
 * No code of Iris is used here, and without a pack nothing changes.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class WeaponGlow {
    private WeaponGlow() {}

    /** The game's own emissive entity shader, by its name among GameRenderer's. */
    private static final String EMISSIVE = "rendertype_entity_translucent_emissive";

    /** NeoForgeRenderTypes.getUnlitTranslucent with its quads unsorted, but for the shader. */
    private static final RenderType STATES = RenderType.create(CelestialAscent.MODID + "_weapon_glow", DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS, 256, true, false, RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(WeaponGlow::shader))
                    .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_BLOCKS, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .createCompositeState(true));

    /** The part of the pack's emissive light that is added. The alpha carries it, as packs bend the colours by curves of their own. */
    static final float ADDED = 0.35f;

    /** Whether {@code draw} below is setting up its first drawing, which a second with the emissive shader follows. */
    private static boolean twice;

    private static final RenderType TYPE = new RenderType(STATES.toString(), STATES.format(), STATES.mode(), STATES.bufferSize(),
            STATES.affectsCrumbling(), false, STATES::setupRenderState, STATES::clearRenderState) {
        @Override
        public void draw(MeshData mesh) {
            ShaderInstance emissive = packsEmissive();
            if (emissive == null) {
                super.draw(mesh);
                return;
            }
            VertexBuffer buffer = mesh.drawState().format().getImmediateDrawVertexBuffer(); // drawWithShader uploads the mesh to it
            twice = true;
            try {
                setupRenderState();
            } finally {
                twice = false;
            }
            BufferUploader.drawWithShader(mesh);
            if (emissive != RenderSystem.getShader()) { // they are one and the same in the pack's shadow pass
                float[] c = RenderSystem.getShaderColor().clone();
                RenderSystem.setShaderColor(c[0], c[1], c[2], c[3] * ADDED);
                try {
                    buffer.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), emissive);
                } finally {
                    RenderSystem.setShaderColor(c[0], c[1], c[2], c[3]);
                }
            }
            clearRenderState();
        }

        @Override
        public Optional<RenderType> outline() {
            return STATES.outline();
        }
    };

    /** The shader pack's emissive entity shader, or null without a pack. */
    private static ShaderInstance packsEmissive() {
        ShaderInstance emissive = GameRenderer.getRendertypeEntityTranslucentEmissiveShader();
        return emissive == Minecraft.getInstance().gameRenderer.getShader(EMISSIVE) ? null : emissive;
    }

    /** Whether a shader pack is on and adds the light of what glows by a shader of its own (in its shadow pass it does not). */
    public static boolean packAddsLight() {
        ShaderInstance emissive = packsEmissive();
        return emissive != null && emissive != GameRenderer.getRendertypeEntityTranslucentShader();
    }

    /** The shader the states are set up with: that of the only drawing, or of the first of {@code draw}'s two. */
    private static ShaderInstance shader() {
        ShaderInstance emissive = packsEmissive();
        if (emissive == null) return ClientHooks.ClientEvents.getEntityTranslucentUnlitShader();
        return twice ? GameRenderer.getRendertypeEntityTranslucentShader() : emissive;
    }

    @SubscribeEvent
    public static void register(RegisterNamedRenderTypesEvent e) {
        e.register(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "weapon_glow"), RenderType.translucent(), TYPE);
    }
}
