package com.celestialascent.armor;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * An entity fighting for a player (a set ability's ally: the Imperial set's allied sentinels, its Ender image). Players'
 * abilities never hit it, bosses never target it (boss.CelestialBoss), and it never counts as a player.
 */
public interface PlayerAlly {
    /** The player it fights for, or null. */
    @Nullable UUID allyOwner();
}
