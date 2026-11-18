package com.celestialascent.weapons;

/** The three item shapes every tier gets. Damage is relative to the tier's sword. */
public enum WeaponKind {
    SWORD("sword", 0, 1.6f),
    BATTLEAXE("battleaxe", 2, 1.0f),
    MULTITOOL("multitool", -2, 1.2f);

    public final String key;
    /** Added to the tier's sword damage. */
    public final int damageOffset;
    /** Attacks per second shown in the tooltip. */
    public final float attackSpeed;

    WeaponKind(String key, int damageOffset, float attackSpeed) {
        this.key = key;
        this.damageOffset = damageOffset;
        this.attackSpeed = attackSpeed;
    }

    /** Sword and battleaxe carry the combat abilities; the multitool has its mining ones. */
    public boolean fights() {
        return this != MULTITOOL;
    }
}
