package com.celestialascent.boss.ascension;

import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.GearScore;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * No one-shot (B2a spec §1): on no combination of tier and preset may a single boss hit kill a player in the boss's
 * reference armor (its {@link BossReference} row) at full health. Each hit that goes through the boss's damage path (the
 * boss, its adds, its projectiles, its hazards) is capped before armor so that, after that armor, it takes at most
 * {@link #SHARE} of the row's full health: 16 of 20. The cap is the same at every tier; R1 to R3 hold at tier I, and the
 * tiers scale every hit evenly up to it.
 */
public final class OneShotCap {
    private OneShotCap() {}

    /** The most a single hit may take after the reference armor, as a share of the reference's full health. */
    public static final double SHARE = 0.8;

    /** Each row's cap, worked out once (the rows are constants; keyed by the whole row, so a changed row is a new key). */
    private static final Map<BossReference.Row, Double> CAPS = new ConcurrentHashMap<>();

    /** The most a single hit may take after the row's gear: {@link #SHARE} of its max health. */
    public static double limit(BossReference.Row row) {
        return SHARE * row.maxHealth();
    }

    /**
     * What a hit of {@code hit} (after the world's difficulty, before armor) takes from a player in the row's gear: its
     * armor, toughness and enchantment protection as {@code LivingEntity.actuallyHurt} applies them
     * ({@link GearScore#afterArmorAndProtection}).
     */
    public static double afterReferenceArmor(BossReference.Row row, double hit) {
        return GearScore.afterArmorAndProtection(hit, row.armorPoints(), row.toughness(), row.protectionPoints());
    }

    /**
     * The largest hit before armor that the row's gear takes down to at most {@link #limit}: a bisection, as the armor
     * formula is non-decreasing in the hit (its effective armor only falls as the hit grows).
     */
    public static double preArmorCap(BossReference.Row row) {
        double limit = limit(row), lo = 0, hi = 1;
        while (afterReferenceArmor(row, hi) <= limit && hi < 1e6) hi *= 2;
        for (int i = 0; i < 100; i++) {
            double mid = (lo + hi) / 2;
            if (afterReferenceArmor(row, mid) <= limit) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    /** {@link #preArmorCap}, worked out once per row. */
    public static double capOf(BossReference.Row row) {
        return CAPS.computeIfAbsent(row, OneShotCap::preArmorCap);
    }
}
