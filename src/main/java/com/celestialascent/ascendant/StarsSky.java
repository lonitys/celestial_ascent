package com.celestialascent.ascendant;

import net.minecraft.world.entity.Entity;

/**
 * The Stars realm takes the stars from the Zenith's sky (spec §2.2, coordinator's answer 11): the client fades the star
 * field to DIM and back. Common code with no client imports, so the tests check the rule the client steps.
 */
public final class StarsSky {
    /** The star field's brightness while he is in the Stars realm. */
    public static final float DIM = 0.15f;
    /** Ticks from full to DIM, and back. */
    public static final int FADE_TICKS = 40;
    private static final float STEP = (1f - DIM) / FADE_TICKS;

    private StarsSky() {}

    /** One tick of the fade: toward DIM when dark, toward 1 when not; never past either end. */
    public static float approach(float current, boolean dark) {
        return dark ? Math.max(DIM, current - STEP) : Math.min(1f, current + STEP);
    }

    /** Whether this entity takes the stars now: the First Ascendant, alive, in the Stars realm (his synced phase). */
    public static boolean takesTheStars(Entity e) {
        return e instanceof FirstAscendant a && a.isAlive() && a.phase() == FirstAscendant.STARS;
    }
}
