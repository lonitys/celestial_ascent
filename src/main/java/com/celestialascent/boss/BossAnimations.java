package com.celestialascent.boss;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Picks the first of several animations that a GeckoLib entity's model actually has (a boss, a minion), so a
 * trigger or a loop can fall back while an animation is not authored yet: "stagger" falls back to "phase", and
 * per-phase idles and walks fall back to the plain ones. A boss's chains are defined in one place,
 * {@link CelestialBoss#animationChain}. Animations are client resources, so the client installs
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

    /** What the client knows of an animation: its entity's baked animation file has it, lacks it, or cannot be asked. */
    public enum Found { YES, NO, UNKNOWN }

    /**
     * Whether an entity's animation file has an animation of that name: {@link Found#NO} only when the baked file exists
     * and lacks it; {@link Found#UNKNOWN} when there is no GeckoLib renderer or no baked file to ask.
     */
    public interface Lookup {
        Found has(Entity animatable, String animation);

        /** Length in ticks of that animation in the entity's baked file, or a negative number when it cannot tell. */
        default double length(Entity animatable, String animation) {
            return -1;
        }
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
     * them (then play nothing). On the server, before the client installed its lookup, or when the client cannot tell
     * (no renderer, no baked file), it is {@code name}, as if there were no fallbacks. A miss, and a "cannot tell", is
     * logged once per entity type and name, at debug level.
     */
    @Nullable
    public static <T extends Entity & GeoAnimatable> String resolve(T animatable, String name, String... fallbacks) {
        List<String> chain = new ArrayList<>(fallbacks.length + 1);
        chain.add(name);
        chain.addAll(Arrays.asList(fallbacks));
        return resolve(animatable, chain);
    }

    /** {@link #resolve(Entity, String, String...)} with the name and its fallbacks as one chain, the name first. */
    @Nullable
    public static <T extends Entity & GeoAnimatable> String resolve(T animatable, List<String> chain) {
        Lookup l = lookup;
        String name = chain.get(0);
        if (l == null || !animatable.level().isClientSide()) return name;
        if (l.has(animatable, name) == Found.UNKNOWN) {
            report(animatable, name, "cannot tell (no renderer or animation file to ask): playing it as named");
            return name;
        }
        String found = pick(chain, n -> l.has(animatable, n) == Found.YES);
        if (found == null) report(animatable, name, "playing nothing");
        else if (!found.equals(name)) report(animatable, name, "playing \"" + found + "\" instead");
        return found;
    }

    /**
     * Length in ticks of the animation the entity plays for {@code chain} (the first of it its file has): on the client the
     * baked animation GeckoLib plays, else (the server, or a client that cannot tell) the clip in the mod's animation file
     * ({@link BossClips}). 0 when it has none of them.
     */
    public static <T extends Entity & GeoAnimatable> double length(T animatable, List<String> chain) {
        Lookup l = lookup;
        if (l != null && animatable.level().isClientSide()) {
            String found = resolve(animatable, chain);
            if (found == null) return 0;
            double baked = l.length(animatable, found);
            if (baked >= 0) return baked;
        }
        return BossClips.length(EntityType.getKey(animatable.getType()).getPath(), chain);
    }

    /**
     * The first name of a chain that an animation file has ({@code has}), or null if it has none: the rule
     * {@link #resolve} follows, also for checks against an animation file read elsewhere (the animation GameTest).
     */
    @Nullable
    public static String pick(List<String> chain, Predicate<String> has) {
        for (String n : chain) {
            if (has.test(n)) return n;
        }
        return null;
    }

    private static void report(Entity animatable, String name, String instead) {
        String type = EntityType.getKey(animatable.getType()).toString();
        if (REPORTED.add(type + "/" + name)) LOGGER.debug("{} has no \"{}\" animation yet: {}", type, name, instead);
    }
}
