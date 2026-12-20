package com.celestialascent.armor;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * An entity fighting for a player (a set ability's ally: the Imperial set's allied sentinels, its Ender image). Players'
 * abilities never hit it, bosses never target it (boss.CelestialBoss), and it never counts as a player. A decoy among them
 * ({@link #decoy}: the Ender image) is what monsters, a boss's minions too, take as a target in its owner's place.
 */
public interface PlayerAlly {
    /** The player it fights for, or null. */
    @Nullable UUID allyOwner();

    /** Whether monsters take it as a target in its owner's place (a decoy: the Afterimage); an allied fighter is none. */
    default boolean decoy() {
        return false;
    }
}
