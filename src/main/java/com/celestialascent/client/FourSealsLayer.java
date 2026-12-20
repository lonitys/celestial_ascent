package com.celestialascent.client;

import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithBlocks;
import com.celestialascent.zenith.ZenithLampBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Ascendant set's Four Seals (set stage V) on a player: each ready seal (the synced mask
 * abyss.AscendantAbilities.FOUR_SEALS) as its realm's lit Zenith lamp, small, full bright and turning, circling the chest,
 * as the First Ascendant's realm seals are drawn (RealmSealRenderer). A layer draws in the model's space, which the player
 * renderer flips: y points down from about the neck, so the orbit sits a little below it.
 */
public class FourSealsLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final double ORBIT = 1.1, CHEST = 0.35;
    private static final float SIZE = 0.3f;

    public FourSealsLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        int mask = player.getExistingData(AscendantAbilities.FOUR_SEALS).orElse(0);
        if (mask == 0 || player.isInvisible()) return;
        Realm[] realms = Realm.values();
        for (int i = 0; i < 4 && i < realms.length; i++) {
            if ((mask & (1 << i)) == 0) continue;
            BlockState lamp = ZenithBlocks.ZENITH_LAMP.get().defaultBlockState().setValue(ZenithLampBlock.REALM, realms[i]).setValue(ZenithLampBlock.LIT, true);
            double a = Math.toRadians(ageInTicks * 3 + i * 90);
            pose.pushPose();
            pose.translate(Math.cos(a) * ORBIT, CHEST, Math.sin(a) * ORBIT);
            pose.mulPose(Axis.YP.rotationDegrees(ageInTicks * 4f));
            pose.mulPose(Axis.XP.rotationDegrees(25f));
            pose.scale(SIZE, SIZE, SIZE);
            pose.translate(-0.5, -0.5, -0.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(lamp, pose, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }
}
