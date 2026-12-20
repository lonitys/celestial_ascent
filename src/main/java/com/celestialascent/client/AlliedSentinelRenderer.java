package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.empire.AlliedSentinel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

/**
 * The allied sentinel construct (empire.AlliedSentinel): the Sentinel Construct's model, textures and clips at
 * {@link AlliedSentinel#HEIGHT} blocks (it is 3.2 tall), in its stage I look, drawn translucent and tinted violet as an
 * echo is ({@link EchoLook#ALPHA}), so it reads as a summoned image of the boss, not the boss. An invisible one is drawn
 * (or left out) as GeckoLib draws any invisible entity.
 */
public class AlliedSentinelRenderer extends GeoEntityRenderer<AlliedSentinel> {
    private static final int TINT = 0xC9A0FF;

    public AlliedSentinelRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sentinel_construct")));
        withScale(AlliedSentinel.HEIGHT / 3.2f);
        this.shadowRadius = 0.4f;
    }

    @Override
    public void preRender(PoseStack poseStack, AlliedSentinel animatable, BakedGeoModel model, @Nullable MultiBufferSource bufferSource,
                          @Nullable VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
        StageBones.apply(model, 1, 1, 1, !isReRender); // the boss's stage parts stay hidden
    }

    /** Translucent while visible; an invisible one takes GeckoLib's own type (none, or see-through for a spectator). */
    @Override
    public @Nullable RenderType getRenderType(AlliedSentinel animatable, ResourceLocation texture, @Nullable MultiBufferSource bufferSource, float partialTick) {
        return animatable.isInvisible() ? super.getRenderType(animatable, texture, bufferSource, partialTick) : RenderType.entityTranslucent(texture);
    }

    /** Its violet tint at the echo's alpha, on top of GeckoLib's own colour (so an invisible one keeps its lowered alpha). */
    @Override
    public Color getRenderColor(AlliedSentinel animatable, float partialTick, int packedLight) {
        Color base = super.getRenderColor(animatable, partialTick, packedLight);
        return new Color(FastColor.ARGB32.multiply(base.argbInt(), (EchoLook.ALPHA << 24) | TINT));
    }
}
