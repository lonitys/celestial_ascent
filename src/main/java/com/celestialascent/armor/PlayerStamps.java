package com.celestialascent.armor;

import com.celestialascent.CelestialAscent;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Per-player game-time stamps of the set abilities: when a player last used one (its cooldown), or when a short state of
 * one began (the Void dash's invulnerability). Game time is each world's own, but these live as long as the game (single
 * player opens many worlds in one): a stamp later than now, left by a world whose clock was further on, counts as none, so
 * nothing stays locked or invulnerable after a world switch (the {@code now >= last} rule). A player's stamps go at logout,
 * in every instance at once, so no map grows with every player who ever used an ability. What must outlive a logout (the
 * Void Shroud's cooldown) belongs in the player's persisted data instead.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class PlayerStamps {
    /** Every instance, for the logout (weak: an instance goes with its ability object). */
    private static final Set<PlayerStamps> ALL = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private final Map<UUID, Long> stamps = new HashMap<>();

    public PlayerStamps() {
        ALL.add(this);
    }

    /** The player's stamp, or null: none, or one later than {@code now}. */
    private Long last(Entity p, long now) {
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

    /** Stamps the player at {@code at} in every instance, as a world whose clock was further on leaves them (for the tests). */
    public static void stampEverywhere(Entity p, long at) {
        synchronized (ALL) {
            for (PlayerStamps s : ALL) s.stamps.put(p.getUUID(), at);
        }
    }

    /** Whether any instance holds a stamp of the player. */
    public static boolean anyOf(UUID player) {
        synchronized (ALL) {
            for (PlayerStamps s : ALL) if (s.stamps.containsKey(player)) return true;
        }
        return false;
    }

    /** A player who logs out leaves no stamp behind: a relog, or another world, starts every ability ready. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID id = e.getEntity().getUUID();
        synchronized (ALL) {
            for (PlayerStamps s : ALL) s.stamps.remove(id);
        }
    }
}
