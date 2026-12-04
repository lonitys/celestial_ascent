package com.celestialascent.boss.difficulty;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The three boss difficulty presets (B1 spec §1): one config value sets a whole server's boss difficulty
 * ({@code bosses.preset}). Health and damage multiply the global multipliers; the attack pace scales only the gaps
 * between attacks ({@link BossTuning#pacedGap}); gear scaling is the strength of {@link GearScaling}; the minimum fight
 * length is a share of the boss's target length ({@link FightPace}); the per-player factor multiplies the global
 * {@code scalePerPlayer}: with its default 0.2, +15 %, +20 % and +25 % health per extra player (the user's decision of
 * 2026-12-04, spec amendment).
 */
public enum Preset {
    RELAXED("relaxed", 0.7, 0.7, 1.25, 0.0, 0.0, 0.75),
    STANDARD("standard", 1.0, 1.0, 1.0, 0.5, 0.4, 1.0),
    FINALE("finale", 1.25, 1.5, 0.8, 1.0, 0.7, 1.25);

    /** The config value. */
    public final String id;
    public final double health, damage, attackPace, gearScaling, minFightShare, perPlayerFactor;

    Preset(String id, double health, double damage, double attackPace, double gearScaling, double minFightShare,
           double perPlayerFactor) {
        this.id = id;
        this.health = health;
        this.damage = damage;
        this.attackPace = attackPace;
        this.gearScaling = gearScaling;
        this.minFightShare = minFightShare;
        this.perPlayerFactor = perPlayerFactor;
    }

    /** The preset with this config id (any case, trimmed); Standard for an unknown or missing one (an old config file). */
    public static Preset byName(String id) {
        if (id == null) return STANDARD;
        String key = id.trim().toLowerCase(Locale.ROOT);
        for (Preset p : values()) if (p.id.equals(key)) return p;
        return STANDARD;
    }

    /** Whether a config value names a preset: any case, trimmed, exactly what {@link #byName} accepts as a known id. */
    public static boolean isId(Object value) {
        return value instanceof String s && ids().contains(s.trim().toLowerCase(Locale.ROOT));
    }

    /** The config ids in order: relaxed, standard, finale. */
    public static List<String> ids() {
        return Arrays.stream(values()).map(p -> p.id).toList();
    }
}
