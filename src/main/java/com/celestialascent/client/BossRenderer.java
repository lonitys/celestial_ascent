package com.celestialascent.client;

import com.mojang.blaze3d.vertex.PoseStack;
import software.bernie.geckolib.cache.object.BakedGeoModel;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Renderer for any Celestial boss: geo/entity/&lt;name&gt;.geo.json, textures/entity/&lt;name&gt;.png
 * (+ _glowmask), animations/entity/&lt;name&gt;.animation.json. The "head" bone tracks the look direction (not in a scene
 * or staggered: {@link HeadLookModel}), and a hit
 * makes the boss flinch ({@link #renderRecursively}).
 */
public class BossRenderer<T extends CelestialBoss> extends GeoEntityRenderer<T> {
    /** Texture per stage: &lt;name&gt;.png, &lt;name&gt;_stage2.png, &lt;name&gt;_stage3.png (tools/art/bosses/gen_stages.py). */
    private final ResourceLocation[] stageTextures;
    /** The shadow's radius the boss was registered with; {@link #render} scales it by {@link CelestialBoss#shadowScale}. */
    private final float baseShadow;

    public BossRenderer(EntityRendererProvider.Context ctx, String name, float shadow) {
        this(ctx, name, shadow, true);
    }

    /**
     * @param stageTextures false for a boss with one texture for every stage (the First Ascendant: his realm look is bone
     *                      visibility, B3a decision E4c): &lt;name&gt;.png for all three
     */
    public BossRenderer(EntityRendererProvider.Context ctx, String name, float shadow, boolean stageTextures) {
        super(ctx, new HeadLookModel<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, name), CelestialBoss::headLooks));
        this.shadowRadius = shadow;
        this.baseShadow = shadow;
        addRenderLayer(new AutoGlowingGeoLayer<>(this)); // glow masks follow the stage texture (<texture>_glowmask.png)
        ResourceLocation base = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/" + name + ".png");
        this.stageTextures = stageTextures ? new ResourceLocation[]{base,
                ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/" + name + "_stage2.png"),
                ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/" + name + "_stage3.png")}
                : new ResourceLocation[]{base, base, base};
    }

    /** The boss, then the shell of its projectile ward while it is up (and fading). */
    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource bufferSource,
                       int packedLight) {
        shadowRadius = baseShadow * entity.shadowScale(partialTick); // read for this entity, after its render
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        if (entity.wardShell(partialTick) <= 0) return;
        ResourceLocation model = getGeoModel().getModelResource(entity);
        WardShell.Fit fit = WardShell.fitFor(model, getGeoModel().getBakedModel(model));
        if (fit != null) WardShell.render(entity, fit, partialTick, poseStack, bufferSource);
    }

    @Override
    public ResourceLocation getTextureLocation(T animatable) {
        return stageTextures[Math.min(2, Math.max(0, animatable.phase()))];
    }

    /**
     * Evolution parts (stage2_/stage3_ bones) appear with the stage and grow out when it begins; the boss's toggled parts
     * show, hide and grow by its state. Both set the bones' scale on the model's own pass only: there GeckoLib's animation
     * then runs and a clip's scale key wins (the First Ascendant's gems kindling in a scene), and a layer's re-render (the
     * glow layer: GeoRenderer.reRender skips the animation) draws what that pass left, so both layers show one scale.
     * Visibility is set on every pass.
     */
    @Override
    public void preRender(PoseStack poseStack, T animatable, BakedGeoModel model, net.minecraft.client.renderer.MultiBufferSource bufferSource,
                          com.mojang.blaze3d.vertex.VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
        flinchNow = animatable.flinch(partialTick); // once per render (and per layer pass), not per bone
        int stage = animatable.phase() + 1;
        float t = animatable.stageGrowth(partialTick);
        float grow2 = animatable.stageBefore() < 1 ? t : 1, grow3 = animatable.stageBefore() < 2 ? t : 1;
        StageBones.apply(model, stage, grow2, grow3, !isReRender);
        // parts the boss shows and hides by its own state (none for most bosses)
        for (String name : animatable.toggledBones()) {
            float shown = animatable.boneShown(name, partialTick);
            model.getBone(name).ifPresent(b -> {
                b.setHidden(shown <= 0);
                b.setChildrenHidden(shown <= 0);
                if (shown > 0 && !isReRender) b.updateScale(shown, shown, shown);
            });
        }
    }

    /** Bosses grow a little with every stage. */
    @Override
    public void scaleModelForRender(float widthScale, float heightScale, PoseStack poseStack, T animatable, BakedGeoModel model,
                                    boolean isReRender, float partialTick, int packedLight, int packedOverlay) {
        float s = animatable.stageScale(partialTick);
        super.scaleModelForRender(widthScale * s, heightScale * s, poseStack, animatable, model, isReRender, partialTick, packedLight, packedOverlay);
    }

    /**
     * The flinch of the boss being rendered ({@link CelestialBoss#flinch}), set in {@link #preRender} before its bones are
     * drawn: entities render one after another, and each pass (the model, the glow layer) starts with preRender.
     */
    private float flinchNow;

    /** The hurt flinch at its peak (radians): the trunk leans a few degrees, the head (on top of it) a little more. */
    static final float BODY_PITCH = 4 * Mth.DEG_TO_RAD, BODY_ROLL = 2.5f * Mth.DEG_TO_RAD;
    static final float HEAD_PITCH = 6 * Mth.DEG_TO_RAD, HEAD_ROLL = 3 * Mth.DEG_TO_RAD;

    /**
     * The hurt flinch ({@link CelestialBoss#flinch}): a small decaying tilt of the boss's {@link CelestialBoss#flinchBones()}
     * (default "body" and "head") away from the hit, on top of whatever the animations and the head look set. GeckoLib 4
     * has no additive blending between controllers, and another controller would take the bones over (a pop), so it is
     * a rotation about the bone's pivot, in its parent's space, multiplied onto the pose stack around the bone's own
     * render: the bone, its children and the glow layer's pass get it, and nothing of the shared {@link GeoBone} state
     * changes (setting its rotation would mark it changed and leak into other entities of the model, and an added Euler
     * angle would land in the bone's own, possibly yawed, frame). A model without one of the bones just never gets that
     * part. Stage parts ({@link StageBones}, in {@link #preRender}) set the bones' visibility and grow-in scale, which
     * this leaves alone.
     */
    @Override
    public void renderRecursively(PoseStack poseStack, T boss, GeoBone bone, RenderType renderType, MultiBufferSource bufferSource,
                                  VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        int tint = boss.boneTint(bone.getName()); // the boss's own colour on this bone and its children (CelestialBoss.boneTint)
        if (tint != -1) colour = net.minecraft.util.FastColor.ARGB32.multiply(colour, 0xFF000000 | tint);
        float f = flinchNow;
        int part = f > 0 ? boss.flinchBones().indexOf(bone.getName()) : -1;
        if (part < 0) {
            super.renderRecursively(poseStack, boss, bone, renderType, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
            return;
        }
        boolean trunk = part == 0;
        // GeckoLib's model space faces -Z: a positive X rotation tips the top backwards, a positive Z rotation to the
        // model's left (+X is its right).
        float pitch = (trunk ? BODY_PITCH : HEAD_PITCH) * boss.flinchBack() * f;
        float roll = (trunk ? BODY_ROLL : HEAD_ROLL) * boss.flinchSide() * f;
        // The bone's pivot in its parent's space, where RenderUtil.prepMatrixForBone puts it: translateMatrixToBone
        // (-posX, posY, posZ) then translateToPivotPoint (pivot), in model units of 1/16 block.
        float px = (bone.getPivotX() - bone.getPosX()) / 16f, py = (bone.getPivotY() + bone.getPosY()) / 16f, pz = (bone.getPivotZ() + bone.getPosZ()) / 16f;
        poseStack.pushPose();
        poseStack.translate(px, py, pz);
        poseStack.mulPose(Axis.ZP.rotation(roll)); // Z outermost, as GeckoLib orders a bone's own rotations
        poseStack.mulPose(Axis.XP.rotation(pitch));
        poseStack.translate(-px, -py, -pz);
        try {
            super.renderRecursively(poseStack, boss, bone, renderType, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
        } finally {
            poseStack.popPose();
        }
    }

    @Override
    protected float getDeathMaxRotation(T animatable) {
        return 0f; // the model's own death animation plays instead of the vanilla tip-over
    }

    /** The red hurt tint: on a hit, and as the killing blow lands, not through the whole death scene. */
    @Override
    public int getPackedOverlay(T animatable, float u, float partialTick) {
        boolean red = animatable.hurtTime > 0 || (animatable.deathTime > 0 && animatable.deathTime <= DEATH_FLASH);
        return net.minecraft.client.renderer.texture.OverlayTexture.pack(net.minecraft.client.renderer.texture.OverlayTexture.u(u),
                net.minecraft.client.renderer.texture.OverlayTexture.v(red));
    }

    /** Ticks a dying boss stays tinted red, like a hit. */
    private static final int DEATH_FLASH = 10;
}
