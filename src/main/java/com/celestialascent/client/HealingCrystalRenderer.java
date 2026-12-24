package com.celestialascent.client;

import com.celestialascent.empire.HealingCrystal;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * The Ender Colossus's healing crystal, drawn as vanilla's end crystal without its bottom (vanilla's model layer,
 * texture and beam; the drawing of 1.21.1's {@code EndCrystalRenderer}). The crystal is no {@code EndCrystal}, so no
 * ender dragon heals from it, and vanilla's renderer, typed to end crystals, cannot draw it.
 */
public class HealingCrystalRenderer extends EntityRenderer<HealingCrystal> {
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/end_crystal/end_crystal.png");
    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(TEXTURE);
    private static final float SIN_45 = (float) Math.sin(Math.PI / 4);
    private final ModelPart cube;
    private final ModelPart glass;

    public HealingCrystalRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.5f;
        ModelPart model = context.bakeLayer(ModelLayers.END_CRYSTAL);
        this.glass = model.getChild("glass");
        this.cube = model.getChild("cube");
    }

    @Override
    public void render(HealingCrystal entity, float entityYaw, float partialTicks, PoseStack pose, MultiBufferSource buffer, int light) {
        pose.pushPose();
        float bob = bob(entity, partialTicks);
        float spin = (entity.time + partialTicks) * 3.0f;
        VertexConsumer vc = buffer.getBuffer(RENDER_TYPE);
        int overlay = OverlayTexture.NO_OVERLAY;
        pose.pushPose();
        pose.scale(2.0f, 2.0f, 2.0f);
        pose.translate(0.0f, -0.5f, 0.0f);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.translate(0.0f, 1.5f + bob / 2.0f, 0.0f);
        pose.mulPose(new Quaternionf().setAngleAxis((float) (Math.PI / 3), SIN_45, 0.0f, SIN_45));
        glass.render(pose, vc, light, overlay);
        pose.scale(0.875f, 0.875f, 0.875f);
        pose.mulPose(new Quaternionf().setAngleAxis((float) (Math.PI / 3), SIN_45, 0.0f, SIN_45));
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        glass.render(pose, vc, light, overlay);
        pose.scale(0.875f, 0.875f, 0.875f);
        pose.mulPose(new Quaternionf().setAngleAxis((float) (Math.PI / 3), SIN_45, 0.0f, SIN_45));
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        cube.render(pose, vc, light, overlay);
        pose.popPose();
        pose.popPose();
        BlockPos target = entity.getBeamTarget();
        if (target != null) {
            float dx = (float) (target.getX() + 0.5 - entity.getX());
            float dy = (float) (target.getY() + 0.5 - entity.getY());
            float dz = (float) (target.getZ() + 0.5 - entity.getZ());
            pose.pushPose();
            pose.translate(dx, dy, dz);
            EnderDragonRenderer.renderCrystalBeams(-dx, -dy + bob, -dz, partialTicks, entity.time, pose, buffer, light);
            pose.popPose();
        }
        super.render(entity, entityYaw, partialTicks, pose, buffer, light);
    }

    /** The crystal's bob, as vanilla's {@code EndCrystalRenderer.getY}. */
    private static float bob(HealingCrystal crystal, float partialTick) {
        float t = crystal.time + partialTick;
        float f = Mth.sin(t * 0.2f) / 2.0f + 0.5f;
        f = (f * f + f) * 0.4f;
        return f - 1.4f;
    }

    @Override
    public ResourceLocation getTextureLocation(HealingCrystal entity) {
        return TEXTURE;
    }

    @Override
    public boolean shouldRender(HealingCrystal entity, Frustum camera, double camX, double camY, double camZ) {
        return super.shouldRender(entity, camera, camX, camY, camZ) || entity.getBeamTarget() != null;
    }
}
