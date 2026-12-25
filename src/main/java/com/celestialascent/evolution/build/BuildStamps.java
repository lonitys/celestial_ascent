package com.celestialascent.evolution.build;

import net.minecraft.world.entity.Entity;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Per-player game-time stamps of a part's short state (a hover, a window after a hit or a kill), on armor.PlayerStamps'
 * rules: a stamp later than now (a world whose clock was further on) counts as none. Unlike a PlayerStamps, Build.onForget
 * clears them at logout and at respawn, so no such state carries over a death. A cooldown that may outlive a death stays
 * a PlayerStamps. Server thread only.
 *
 * <p>One per part, kept in a static field: each one's cleaner stays registered with Build.onForget for as long as the game
 * runs, so one made per entity or per call would never be freed. In development more than {@link #DEV_MAX} of them throw.
 */
public final class BuildStamps {
    /** In development, the most BuildStamps the game makes: far more than the parts have, far fewer than a misuse makes. */
    private static final int DEV_MAX = 64;
    private static final AtomicInteger MADE = new AtomicInteger();

    private final Map<UUID, Long> stamps = new HashMap<>();

    public BuildStamps() {
        if (MADE.incrementAndGet() > DEV_MAX && !FMLEnvironment.production) {
            throw new IllegalStateException("more than " + DEV_MAX + " BuildStamps: one per part, in a static field");
        }
        Build.onForget(stamps::remove);
    }

    /** The player's stamp, or null: none, or one later than {@code now}. */
    private @Nullable Long last(Entity p, long now) {
        Long last = stamps.get(p.getUUID());
        return last == null || last > now ? null : last;
    }

    /** Whether {@code gap} ticks have passed since the player's stamp; with none, yes. */
    public boolean ready(Entity p, long now, int gap) {
        Long last = last(p, now);
        return last == null || now - last >= gap;
    }

    /** Whether the player's stamp is less than {@code length} ticks old: a state that lasts {@code length} ticks from it. */
    public boolean within(Entity p, long now, int length) {
        Long last = last(p, now);
        return last != null && now - last < length;
    }

    /** Stamps the player at {@code now}. */
    public void stamp(Entity p, long now) {
        stamps.put(p.getUUID(), now);
    }

    /** Takes the player's stamp away: none, as before the first. */
    public void clear(Entity p) {
        stamps.remove(p.getUUID());
    }
}
