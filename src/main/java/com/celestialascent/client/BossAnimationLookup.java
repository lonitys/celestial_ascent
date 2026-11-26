package com.celestialascent.client;

import com.celestialascent.boss.BossAnimations;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * The client half of {@link BossAnimations}: asks the entity's GeckoLib model (through its renderer) whether its baked
 * animation file has an animation. Only a baked file that lacks the name counts as absent; without a GeckoLib renderer
 * or a baked file the answer is "cannot tell", and the name is played as asked. Installed by {@link ClientSetup}.
 */
final class BossAnimationLookup {
    private BossAnimationLookup() {}

    static BossAnimations.Found has(Entity entity, String name) {
        if (!(entity instanceof GeoAnimatable animatable)) return BossAnimations.Found.UNKNOWN;
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof GeoRenderer<?> renderer)) {
            return BossAnimations.Found.UNKNOWN;
        }
        try {
            return model(renderer).getAnimation(animatable, name) != null ? BossAnimations.Found.YES : BossAnimations.Found.NO;
        } catch (RuntimeException missingFile) { // GeckoLib throws when the whole animation file is missing (not baked)
            return BossAnimations.Found.UNKNOWN;
        }
    }

    @SuppressWarnings("unchecked")
    private static GeoModel<GeoAnimatable> model(GeoRenderer<?> renderer) {
        return (GeoModel<GeoAnimatable>) renderer.getGeoModel();
    }
}
