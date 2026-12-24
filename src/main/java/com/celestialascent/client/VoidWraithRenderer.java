package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.VexModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VexRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.monster.Vex;

/** Void Wraith uses the vex body with its own spectral texture; a boss's echo (B3a) translucent and tinted (EchoLook). */
public class VoidWraithRenderer extends VexRenderer {
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/entity/void_wraith.png");

    public VoidWraithRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = new EchoVexModel(ctx.bakeLayer(ModelLayers.VEX)); // the held-item layer reads the model through getModel()
    }

    @Override
    public ResourceLocation getTextureLocation(Vex entity) {
        return TEX;
    }

    /**
     * The vex model drawing an echo in EchoLook's colour: LivingEntityRenderer passes a fixed colour to renderToBuffer,
     * but calls setupAnim with the entity just before, so the model remembers the colour there. Any other wraith: white
     * (no change). The vex model already draws translucent ({@link VexModel}'s render type is entityTranslucent), so an
     * echo's alpha shows with no render type of its own, and an invisible wraith is drawn as vanilla draws it.
     */
    static final class EchoVexModel extends VexModel {
        private int echo = 0xFFFFFFFF;

        EchoVexModel(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(Vex entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            echo = EchoLook.colour(entity);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int colour) {
            super.renderToBuffer(pose, buffer, light, overlay, FastColor.ARGB32.multiply(colour, echo));
        }
    }
}
