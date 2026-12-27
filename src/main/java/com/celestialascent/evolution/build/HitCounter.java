package com.celestialascent.evolution.build;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Counts a player's main-target hits on one target (every 5th hit's Focus, every 4th's Star Blade): a hit on another target
 * starts the count again, a logout forgets it. A part bumps it in afterHit and reads it in its percent query. One per
 * part, kept in a static field: each counter registers a cleaner with Build.onForget for as long as the game runs. A
 * target is counted as a whole (Build.whole: a dragon's part counts for the dragon).
 */
public final class HitCounter {
    private record Count(int target, int hits) {}

    private final Map<UUID, Count> counts = new HashMap<>();

    public HitCounter() {
        Build.onForget(counts::remove);
    }

    /** The hits counted on {@code target}; 0 when the count is another target's. */
    public int count(ServerPlayer p, Entity target) {
        Count c = counts.get(p.getUUID());
        return c != null && c.target() == Build.whole(target).getId() ? c.hits() : 0;
    }

    /** Counts one more hit on {@code target} (a new target starts at 1); the new count. */
    public int bump(ServerPlayer p, Entity target) {
        int next = count(p, target) + 1;
        counts.put(p.getUUID(), new Count(Build.whole(target).getId(), next));
        return next;
    }

    public void clear(ServerPlayer p) {
        counts.remove(p.getUUID());
    }
}
