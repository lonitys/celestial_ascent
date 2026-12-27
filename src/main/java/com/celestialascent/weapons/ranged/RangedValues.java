package com.celestialascent.weapons.ranged;

import com.celestialascent.armor.SetId;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;

/** The numbers of the bows and crossbows; no state. */
public final class RangedValues {
    private RangedValues() {}

    /** What an arrow and a bolt are worth in sword hits of the same set and stage (a bow shoots about every 22 ticks, a crossbow every 33). */
    private static final float ARROW = 1.45f, BOLT = 2f;

    /** How many sword hits' damage a full shot of the kind deals: what a sword's bonus is multiplied by for an arrow or a bolt. */
    public static float factor(WeaponKind kind) {
        return switch (kind) {
            case BOW -> ARROW;
            case CROSSBOW -> BOLT;
            case SWORD, BATTLEAXE, MULTITOOL -> throw new IllegalArgumentException(kind + " shoots nothing");
        };
    }

    /**
     * The damage of a full shot, from the damage D of the set's sword at the same stage: an arrow 1.45 D rounded, a half up,
     * a bolt 2 D. In whole numbers (1.45 = 29/20), so no float decides which way a half goes.
     */
    public static int damage(SetId set, WeaponKind kind, int stage) {
        int sword = WeaponTier.of(set).swordDamage() + StageValues.weaponDamage(set, stage);
        return switch (kind) {
            case BOW -> (29 * sword + 10) / 20;
            case CROSSBOW -> 2 * sword;
            case SWORD, BATTLEAXE, MULTITOOL -> throw new IllegalArgumentException(kind + " shoots nothing");
        };
    }
}
