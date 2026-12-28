package com.celestialascent.evolution.socket;

/**
 * Every boss power's numbers, for one socketed copy (spec §4.2; decisions F, B.4–B.6): a power counted n times (at most 3)
 * gives n times each (decision B.5). Shares as fractions, times in ticks unless named seconds.
 */
public final class PowerValues {
    private PowerValues() {}

    public static final int FROST_ARMOR_TICKS = 20;
    public static final int FROST_WEAPON_TICKS = 40;
    /** Health (half a heart) every {@link #TIDE_HEAL_EVERY} ticks in water or rain. */
    public static final float TIDE_HEAL = 1;
    public static final int TIDE_HEAL_EVERY = 200;
    public static final double TIDE_PUSH = 0.3;
    public static final double STORM_SPEED = 0.05;
    public static final float STORM_CHANCE = 0.10f;
    public static final float STORM_DAMAGE = 2;
    public static final int MAGMA_ARMOR_SECONDS = 2;
    public static final int MAGMA_WEAPON_SECONDS = 3;
    /** A ward (decision B.6: +1 armour and +0.5 toughness as 1.25 % less damage). */
    public static final float SENTINEL_WARD = 0.0125f;
    public static final float SENTINEL_PIERCE = 0.05f;
    public static final float COLOSSUS_DODGE = 0.10f;
    public static final double COLOSSUS_REACH = 0.5;
    /** On a bow or crossbow instead of the reach: how much faster its arrows fly. */
    public static final float COLOSSUS_ARROW_SPEED = 0.10f;
    public static final float SERAPH_FALL = 0.15f;
    public static final float SERAPH_FLYING = 0.10f;
    public static final float NEBULA_DODGE = 0.05f;
    public static final int NEBULA_BLIND_TICKS = 20;
    /** At most one blind on the same target in this time (ruling B.21: "briefly"), counted from the last this power gave it. */
    public static final int NEBULA_BLIND_EVERY = 100;
    /** Health (half a heart) every {@link #HERALD_HEAL_EVERY} ticks in daylight under the open sky. */
    public static final float HERALD_HEAL = 1;
    public static final int HERALD_HEAL_EVERY = 160;
    public static final float HERALD_UNDEAD = 0.10f;
    public static final double VOID_HEALTH = 2;
    public static final float VOID_LIFESTEAL = 0.02f;
    /** A ward (decision B.6: +1 armour as 1 % less damage). */
    public static final float ASCENDANT_WARD = 0.01f;
    public static final double ASCENDANT_HEALTH = 1;
    public static final double ASCENDANT_SPEED = 0.03;
    public static final float ASCENDANT_DAMAGE = 0.05f;
}
