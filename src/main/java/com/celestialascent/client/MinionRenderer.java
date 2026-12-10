package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossMinion;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.Color;

/**
 * Renderer for any boss minion, keyed by model name like {@link BossRenderer}: geo/entity/&lt;name&gt;.geo.json,
 * textures/entity/&lt;name&gt;.png (+ _glowmask), animations/entity/&lt;name&gt;.animation.json. The "head" bone tracks
 * the look direction. Each individual is a little larger or smaller ({@link BossMinion#renderScale()}); its own "death"
 * animation plays instead of the vanilla tip-over, tinted red only for the first {@link #DEATH_FLASH} ticks. A boss's echo
 * (B3a) is drawn translucent and tinted in its realm's colour ({@link EchoLook}), its glowmask too.
 */
public class MinionRenderer<T extends BossMinion> extends GeoEntityRenderer<T> {
    /** Ticks a dying minion stays tinted red, like a hit. */
    private static final int DEATH_FLASH = 3;

    /** The guardian look (textures/entity/&lt;name&gt;_guardian.png + _glowmask), or null if this minion has none. */
    private final ResourceLocation guardianTexture;

    public MinionRenderer(EntityRendererProvider.Context ctx, String name, float shadow) {
        this(ctx, name, shadow, false);
    }

    /**
     * {@code guardianLook}: a ruin vault's guardian ({@link BossMinion#isGuardian}) wears textures/entity/&lt;name&gt;_guardian.png
     * (and its _glowmask) instead of the usual texture.
     */
    public MinionRenderer(EntityRendererProvider.Context ctx, String name, float shadow, boolean guardianLook) {
        // The head looks around, except while it appears and while it dies: those clips own the head.
        super(ctx, new HeadLookModel<T>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, name),
                m -> !m.isEmerging() && !m.isDeadOrDying()));
        this.shadowRadius = shadow;
        this.guardianTexture = guardianLook ? ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/" + name + "_guardian.png") : null;
        addRenderLayer(new AutoGlowingGeoLayer<>(this)); // <texture>_glowmask.png
    }

    @Override
    public ResourceLocation getTextureLocation(T animatable) {
        return guardianTexture != null && animatable.isGuardian() ? guardianTexture : super.getTextureLocation(animatable);
    }

    /** An echo (B3a) draws translucent ({@link EchoLook}); an invisible one as GeckoLib draws any invisible entity. */
    @Override
    public @Nullable RenderType getRenderType(T animatable, ResourceLocation texture, @Nullable MultiBufferSource bufferSource, float partialTick) {
        return EchoLook.type(animatable, texture, super.getRenderType(animatable, texture, bufferSource, partialTick));
    }

    /**
     * An echo (B3a) is tinted in its realm's colour at {@link EchoLook#ALPHA}, on top of GeckoLib's own colour (so an
     * invisible echo keeps its lowered alpha); the glowmask layer takes this colour too.
     */
    @Override
    public Color getRenderColor(T animatable, float partialTick, int packedLight) {
        Color base = super.getRenderColor(animatable, partialTick, packedLight);
        return EchoLook.echo(animatable) ? new Color(EchoLook.colour(animatable, base.argbInt())) : base;
    }

    @Override
    public void scaleModelForRender(float widthScale, float heightScale, PoseStack poseStack, T animatable, BakedGeoModel model,
                                    boolean isReRender, float partialTick, int packedLight, int packedOverlay) {
        float s = animatable.renderScale();
        super.scaleModelForRender(widthScale * s, heightScale * s, poseStack, animatable, model, isReRender, partialTick, packedLight, packedOverlay);
    }

    @Override
    protected float getDeathMaxRotation(T animatable) {
        return 0f;
    }

    @Override
    public int getPackedOverlay(T animatable, float u, float partialTick) {
        // The killing blow's hurt tint would last half the shatter: while dying only the first ticks are red.
        boolean red = animatable.deathTime > 0 ? animatable.deathTime <= DEATH_FLASH : animatable.hurtTime > 0;
        return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(red));
    }
}
