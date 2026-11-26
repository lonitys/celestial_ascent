package com.celestialascent.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * A GeckoLib entity model whose "head" bone follows the look direction while {@code looks} says so, fading the look in
 * and out over {@link #FADE_TICKS} ticks as it switches. Bosses look around in their base state and while attacking, not
 * in a scene or staggered ({@link com.celestialascent.boss.CelestialBoss#headLooks}); minions not while appearing or
 * dying. The art tools refuse head x/y keys in clips that play while the head looks (animkit's Clip.bake).
 *
 * <p>GeckoLib's own head turn ({@code DefaultedEntityGeoModel} with turnsHead) set the head's x and y rotation outright
 * every frame after the animations, so switching it off or on popped the head from the look angle to the clip's (a scene
 * or the stagger starting) and back. Worse, the rotation it set left the bone marked as changed into the next frame, so
 * GeckoLib skipped one reset there and then reset from a stale snapshot (another pop, and the shared bone could show
 * another same-model entity's angle). Here each entity has a look weight: the head is the clips' rotation blended toward
 * the look by it, so the look fades out of a scene's first frames and back in after it; and the bone's change markers are
 * cleared once it is set, so every frame starts from this entity's own clips (or GeckoLib's reset to the rest pose).
 */
public class HeadLookModel<T extends GeoAnimatable> extends DefaultedEntityGeoModel<T> {
    /** Ticks the look takes to fade fully in or out. */
    public static final double FADE_TICKS = 5;

    private final Predicate<T> looks;
    /** Each entity's look weight and when it was last updated (its animation time, ticks). */
    private final Map<T, Fade> fades = new WeakHashMap<>();

    private static final class Fade {
        double weight, at;

        Fade(double weight, double at) {
            this.weight = weight;
            this.at = at;
        }
    }

    public HeadLookModel(ResourceLocation assetSubpath, Predicate<T> looks) {
        super(assetSubpath, true);
        this.looks = looks;
    }

    @Override
    public void setCustomAnimations(T animatable, long instanceId, AnimationState<T> state) {
        GeoBone head = getAnimationProcessor().getBone("head");
        if (head == null) return;
        boolean on = looks.test(animatable);
        double now = state.getAnimationTick();
        Fade f = fades.computeIfAbsent(animatable, a -> new Fade(on ? 1 : 0, now)); // first seen: no fade
        double step = Math.max(0, now - f.at) / FADE_TICKS;
        f.at = now;
        f.weight = on ? Math.min(1, f.weight + step) : Math.max(0, f.weight - step);
        if (f.weight <= 0) return;
        EntityModelData data = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (data == null) return;
        float k = (float) (f.weight * f.weight * (3 - 2 * f.weight));
        head.setRotX(Mth.lerp(k, head.getRotX(), data.headPitch() * Mth.DEG_TO_RAD));
        head.setRotY(Mth.lerp(k, head.getRotY(), data.netHeadYaw() * Mth.DEG_TO_RAD));
        head.resetStateChanges();
    }
}
