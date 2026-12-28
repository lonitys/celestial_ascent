package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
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

/**
 * The render type of what glows on a 3D weapon, named {@code celestialascent:weapon_glow} in its models (datagen.ItemModelGen):
 * NeoForge's {@code neoforge:item_unlit}, except that its shader is chosen anew at every draw.
 * <p>
 * While a shader pack is on, Iris draws nothing with a shader it does not know, and NeoForge's is one. The shaders it knows are
 * vanilla's: their getters in GameRenderer then answer with the pack's. So the weapon glows through the emissive entity shader,
 * as the armour does (GeckoLib's AutoGlowingGeoLayer), whenever its getter answers with another shader than the game's own.
 * Nothing of Iris is named here, and without a pack nothing changes: a pack switched on or off counts from the next frame.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class WeaponGlow {
    private WeaponGlow() {}

    /** The game's own emissive entity shader, by its name among GameRenderer's. */
    private static final String EMISSIVE = "rendertype_entity_translucent_emissive";

    /** NeoForgeRenderTypes.getUnlitTranslucent with its quads unsorted, but for the shader. */
    private static final RenderType TYPE = RenderType.create(CelestialAscent.MODID + "_weapon_glow", DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS, 256, true, false, RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(WeaponGlow::shader))
                    .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_BLOCKS, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .createCompositeState(true));

    private static ShaderInstance shader() {
        ShaderInstance emissive = GameRenderer.getRendertypeEntityTranslucentEmissiveShader();
        boolean replaced = emissive != Minecraft.getInstance().gameRenderer.getShader(EMISSIVE);
        return replaced ? emissive : ClientHooks.ClientEvents.getEntityTranslucentUnlitShader();
    }

    @SubscribeEvent
    public static void register(RegisterNamedRenderTypesEvent e) {
        e.register(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "weapon_glow"), RenderType.translucent(), TYPE);
    }
}
