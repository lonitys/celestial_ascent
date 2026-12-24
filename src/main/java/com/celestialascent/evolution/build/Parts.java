package com.celestialascent.evolution.build;

import com.celestialascent.evolution.perk.Perk;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.SocketPower;

import java.util.EnumMap;

/**
 * What each perk and each socket power does: every kind's perks and every side's powers, put here by their classes'
 * maps. An id without an entry does what the table declares and nothing more ({@link Perk#NONE}, {@link SocketPower#NONE}).
 * Loaded from the mod's constructor, so a part's own registrations (an effect, a payload) are queued in time.
 */
public final class Parts {
    private Parts() {}

    private static final EnumMap<PerkId, Perk> PERKS = new EnumMap<>(PerkId.class);
    private static final EnumMap<PowerId, SocketPower> POWERS = new EnumMap<>(PowerId.class);

    static {
        register();
    }

    /** Every kind's perks and every side's powers, one map each. */
    private static void register() {
    }

    /** Class-loads the registry (the mod's constructor). */
    public static void init() {}

    public static Perk perk(PerkId id) {
        return PERKS.getOrDefault(id, Perk.NONE);
    }

    public static SocketPower power(PowerId id) {
        return POWERS.getOrDefault(id, SocketPower.NONE);
    }

    public static boolean hasBehaviour(PerkId id) {
        return PERKS.containsKey(id);
    }

    public static boolean hasBehaviour(PowerId id) {
        return POWERS.containsKey(id);
    }
}
