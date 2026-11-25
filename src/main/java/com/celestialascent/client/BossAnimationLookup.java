package com.celestialascent.client;

import com.celestialascent.boss.BossAnimations;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * The client half of {@link BossAnimations}: asks the entity's GeckoLib model (through its renderer) whether its baked
 * animation file has an animation. Installed by {@link ClientSetup}.
 */
final class BossAnimationLookup {
    private BossAnimationLookup() {}

    static boolean has(Entity entity, String name) {
        if (!(entity instanceof GeoAnimatable animatable)) return false;
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof GeoRenderer<?> renderer)) return false;
        try {
            return model(renderer).getAnimation(animatable, name) != null;
        } catch (RuntimeException missingFile) { // GeckoLib throws when the whole animation file is missing
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private static GeoModel<GeoAnimatable> model(GeoRenderer<?> renderer) {
        return (GeoModel<GeoAnimatable>) renderer.getGeoModel();
    }
}
