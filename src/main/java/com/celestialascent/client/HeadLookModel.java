package com.celestialascent.client;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

import java.util.function.Predicate;

/**
 * A GeckoLib entity model whose "head" bone follows the look direction only while {@code looks} says so. GeckoLib's
 * head turn ({@code DefaultedEntityGeoModel} with turnsHead) sets the head's x and y rotation every frame, after the
 * animations, so a clip's own head rotation never shows. Bosses look around in their base state and while attacking,
 * not in a scene or staggered ({@link com.celestialascent.boss.CelestialBoss#headLooks}); minions not while appearing or
 * dying. The art tools refuse head x/y keys in clips that play while the head looks (titanlib.Clip.bake).
 */
public class HeadLookModel<T extends GeoAnimatable> extends DefaultedEntityGeoModel<T> {
    private final Predicate<T> looks;

    public HeadLookModel(ResourceLocation assetSubpath, Predicate<T> looks) {
        super(assetSubpath, true);
        this.looks = looks;
    }

    @Override
    public void setCustomAnimations(T animatable, long instanceId, AnimationState<T> animationState) {
        if (looks.test(animatable)) super.setCustomAnimations(animatable, instanceId, animationState);
    }
}
