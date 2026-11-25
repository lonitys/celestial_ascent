package com.celestialascent.boss;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Picks the first of several animations that a GeckoLib entity's model actually has (a boss, later a minion), so a
 * trigger or a loop can fall back while an animation is not authored yet: "stagger" falls back to "phase", and
 * per-phase idles and walks can fall back to the plain ones. Animations are client resources, so the client installs
 * a lookup into GeckoLib's baked animations (client.BossAnimationLookup); the server, which never plays animations,
 * gets the first name back.
 *
 * <p>Resolve where the animation controllers are built ({@code registerControllers}), which runs on the client when
 * GeckoLib first animates the entity, and register only what it returns. A name that resolves to nothing is simply
 * not registered: a trigger of it does nothing, and GeckoLib logs no missing animation. A resource reload does not
 * re-resolve entities that are already animated.
 */
public final class BossAnimations {
    private BossAnimations() {}

    /** Whether an entity's animation file has an animation of that name. */
    @FunctionalInterface
    public interface Lookup {
        boolean has(Entity animatable, String animation);
    }

    private static volatile Lookup lookup;
    /** Entity type and name of each animation reported missing, so each is logged once. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    /** Installs the client's lookup (client setup). */
    public static void install(Lookup l) {
        lookup = l;
    }

    /**
     * The first of {@code name} and {@code fallbacks} that the entity's animation file has, or null if it has none of
     * them (then play nothing). On the server, or before the client installed its lookup, it is {@code name}. A miss
     * is logged once per entity type and name, at debug level.
     */
    @Nullable
    public static <T extends Entity & GeoAnimatable> String resolve(T animatable, String name, String... fallbacks) {
        Lookup l = lookup;
        if (l == null || !animatable.level().isClientSide()) return name;
        if (l.has(animatable, name)) return name;
        for (String f : fallbacks) {
            if (l.has(animatable, f)) {
                report(animatable, name, "playing \"" + f + "\" instead");
                return f;
            }
        }
        report(animatable, name, "playing nothing");
        return null;
    }

    private static void report(Entity animatable, String name, String instead) {
        String type = EntityType.getKey(animatable.getType()).toString();
        if (REPORTED.add(type + "/" + name)) LOGGER.debug("{} has no \"{}\" animation yet: {}", type, name, instead);
    }
}
