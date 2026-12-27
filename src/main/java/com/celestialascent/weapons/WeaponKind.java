package com.celestialascent.weapons;

/** The five item shapes every tier gets: three for the hand, whose damage is relative to the tier's sword, and two that shoot. */
public enum WeaponKind {
    SWORD("sword", 0, 1.6f),
    BATTLEAXE("battleaxe", 2, 1.0f),
    MULTITOOL("multitool", -2, 1.2f),
    BOW("bow"),
    CROSSBOW("crossbow");

    public final String key;
    /** Added to the tier's sword damage; 0 for a ranged kind, whose damage is its arrow's (weapons.ranged.RangedValues). */
    public final int damageOffset;
    /** Attacks per second shown in the tooltip; 0 for a ranged kind, which has none. */
    public final float attackSpeed;

    WeaponKind(String key, int damageOffset, float attackSpeed) {
        this.key = key;
        this.damageOffset = damageOffset;
        this.attackSpeed = attackSpeed;
    }

    /** A ranged kind: no damage and no speed of its own in the hand. */
    WeaponKind(String key) {
        this(key, 0, 0);
    }

    /** Every kind but the multitool, which has its mining abilities, carries the combat abilities. */
    public boolean fights() {
        return this != MULTITOOL;
    }

    /** Bow and crossbow: they shoot, and are no melee weapons (no attack damage, speed or knockback in the hand). */
    public boolean ranged() {
        return this == BOW || this == CROSSBOW;
    }
}
