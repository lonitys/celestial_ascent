package com.celestialascent.client;

import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.zenith.ZenithBlocks;
import com.celestialascent.zenith.ZenithLampBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A realm seal, drawn as its realm's lit gate lamp (the Zenith's own block, ZenithLampBlock), full bright, turning slowly
 * about its middle and tilted, so it reads as a seal of that realm against the night sky; a struck one flashes red, and a
 * broken one shrinks away (red) over its death's 20 ticks.
 */
public class RealmSealRenderer extends EntityRenderer<RealmSeal> {
    public RealmSealRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0;
    }

    @Override
    public void render(RealmSeal seal, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        BlockState lamp = ZenithBlocks.ZENITH_LAMP.get().defaultBlockState().setValue(ZenithLampBlock.REALM, seal.realm()).setValue(ZenithLampBlock.LIT, true);
        float t = seal.tickCount + partialTick;
        float size = 0.8f * (seal.deathTime > 0 ? Math.max(0f, 1f - (seal.deathTime + partialTick) / 20f) : 1f);
        pose.pushPose();
        pose.translate(0, 0.5, 0);
        pose.mulPose(Axis.YP.rotationDegrees(t * 4f));
        pose.mulPose(Axis.XP.rotationDegrees(25f));
        pose.mulPose(Axis.ZP.rotationDegrees(25f));
        pose.scale(size, size, size);
        pose.translate(-0.5, -0.5, -0.5);
        // struck (or breaking), it flashes red as every creature does (LivingEntityRenderer's overlay)
        int overlay = OverlayTexture.pack(OverlayTexture.u(0f), OverlayTexture.v(seal.hurtTime > 0 || seal.deathTime > 0));
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(lamp, pose, buffer, LightTexture.FULL_BRIGHT, overlay);
        pose.popPose();
        super.render(seal, entityYaw, partialTick, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(RealmSeal seal) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
