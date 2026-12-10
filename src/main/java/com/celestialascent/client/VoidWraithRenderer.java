package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.VexModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VexRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.monster.Vex;
import org.jetbrains.annotations.Nullable;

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

    /** An echo draws translucent (its colour and alpha come from {@link EchoVexModel}). */
    @Override
    protected @Nullable RenderType getRenderType(Vex entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        return EchoLook.echo(entity) && bodyVisible ? RenderType.entityTranslucent(getTextureLocation(entity))
                : super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    /**
     * The vex model drawing an echo in EchoLook's colour: LivingEntityRenderer passes a fixed colour to renderToBuffer,
     * but calls setupAnim with the entity just before, so the model remembers the colour there. Any other wraith: white
     * (no change).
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
