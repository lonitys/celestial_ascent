package com.celestialascent.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimatableManager;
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
 *
 * <p>It also keeps GeckoLib's animation time from running backwards ({@link #handleAnimations}), which left a boss in its
 * rest pose after a {@code /tick freeze} or {@code /tick step}.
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

    /**
     * GeckoLib's animation time must never run backwards, and vanilla's does for one frame each time the game freezes
     * ({@code /tick freeze}, the end of every {@code /tick step}): that frame draws frozen entities at their tick count plus
     * the frame clock's partial tick, which has just wrapped round, up to a tick earlier than the frame before (the frames
     * after it draw them at tick count + 1). GeckoLib 4 takes a controller that is still blending in (TRANSITIONING) back
     * at its start then and polls its animation queue a second time: a one-stage queue (a loop, an attack clip) is empty, the
     * controller stops without an animation, and setting the same loop again never rebuilds the queue, so the boss eased
     * into the model's rest pose and stayed there (and an attack clip was dropped). Such a frame counts as a re-render of
     * the last one instead: GeckoLib skips it and the entity keeps the pose of the last frame it animated.
     */
    @Override
    public void handleAnimations(T animatable, long instanceId, AnimationState<T> state, float partialTick) {
        Double tick = state.getData(DataTickets.TICK);
        AnimatableManager<T> manager = animatable.getAnimatableInstanceCache().getManagerForId(instanceId);
        double last = manager.getLastUpdateTime();
        if (tick != null && !manager.isFirstTick() && tick + partialTick < last) {
            float held = (float) (last - tick);
            while (tick + held < last) held = Math.nextUp(held);
            partialTick = held;
        }
        super.handleAnimations(animatable, instanceId, state, partialTick);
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
