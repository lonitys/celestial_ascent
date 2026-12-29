package com.celestialascent.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.texture.AutoGlowingTexture;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib's layer for what glows (&lt;texture&gt;_glowmask.png), as strong as the weapons' glow while a shader pack is on.
 * <p>
 * GeckoLib cuts what glows out of the texture, so the model has holes there and only this layer fills them. Without a pack its
 * emissive shader covers them. A pack's only adds light: all of it burns out to white, and a part of it alone would be a ghost.
 * So with a pack they are filled first, with its plain entity shader, and then a part of the light is added (WeaponGlow does the
 * same). These are two render types, not one that draws twice, so it is right with every version of Iris.
 */
public class GlowLayer<T extends GeoAnimatable> extends AutoGlowingGeoLayer<T> {
    public GlowLayer(GeoRenderer<T> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, T animatable, BakedGeoModel model, @Nullable RenderType renderType, MultiBufferSource bufferSource,
                       @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
        RenderType glow = WeaponGlow.packAddsLight() ? getRenderType(animatable, bufferSource) : null;
        if (glow == null || animatable instanceof Entity e && e.isInvisible()) {
            super.render(poseStack, animatable, model, renderType, bufferSource, buffer, partialTick, packedLight, packedOverlay);
            return;
        }
        int colour = getRenderer().getRenderColor(animatable, partialTick, packedLight).argbInt();
        int added = FastColor.ARGB32.color(Math.round(FastColor.ARGB32.alpha(colour) * WeaponGlow.ADDED), colour);
        RenderType fill = RenderType.entityTranslucent(AutoGlowingTexture.getEmissiveResource(getTextureResource(animatable)));
        getRenderer().reRender(model, poseStack, bufferSource, animatable, fill, bufferSource.getBuffer(fill), partialTick,
                LightTexture.FULL_BRIGHT, packedOverlay, colour);
        getRenderer().reRender(model, poseStack, bufferSource, animatable, glow, bufferSource.getBuffer(glow), partialTick,
                LightTexture.FULL_BRIGHT, packedOverlay, added);
    }
}
