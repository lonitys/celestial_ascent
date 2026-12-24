package com.celestialascent.boss;

/**
 * The scene a boss is in (spec 1.6). During any scene but NONE the boss is invulnerable to everything that does not
 * bypass invulnerability, stands still, attacks nothing, and its cooldowns wait; players within
 * {@link CelestialBoss#SCENE_RADIUS} see letterbox bars and a title card (client.SceneOverlay).
 */
public enum BossScene {
    /** Fighting. */
    NONE,
    /** The boss has just appeared: "intro", name and epithet. */
    INTRO,
    /** The boss evolves into its next stage: "phase2", "phase3", ... (CelestialBoss.transitionClip), the stage name. */
    TRANSITION,
    /** The boss is dying: "death"; the loot appears at the end. */
    DEATH;

    private static final BossScene[] VALUES = values();

    /** The scene with that ordinal, or NONE for an unknown one. */
    public static BossScene byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : NONE;
    }
}
