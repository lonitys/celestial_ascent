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

    /**
     * Every kind's perks and every side's powers, one map each. This runs in the mod's constructor, before the registries
     * are filled. So a kind class's static init and its {@code perks()} or {@code powers()} never call {@code .get()} on a
     * DeferredHolder (an effect is looked up in the hook, when it runs), reach no client class (a dedicated server has
     * none), and never read Parts (a read now would see a half-filled map).
     */
    private static void register() {
        PERKS.putAll(com.celestialascent.evolution.perk.HelmetPerks.perks());
        PERKS.putAll(com.celestialascent.evolution.perk.ChestplatePerks.perks());
        PERKS.putAll(com.celestialascent.evolution.perk.LeggingsPerks.perks());
        PERKS.putAll(com.celestialascent.evolution.perk.BootsPerks.perks());
        PERKS.putAll(com.celestialascent.evolution.perk.SwordPerks.perks());
        PERKS.putAll(com.celestialascent.evolution.perk.BattleaxePerks.perks());
        PERKS.putAll(com.celestialascent.evolution.perk.MultitoolPerks.perks());
        PERKS.putAll(com.celestialascent.evolution.perk.BowPerks.perks());
        PERKS.putAll(com.celestialascent.evolution.perk.CrossbowPerks.perks());
        POWERS.putAll(com.celestialascent.evolution.socket.ArmorPowers.powers());
        POWERS.putAll(com.celestialascent.evolution.socket.WeaponPowers.powers());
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
