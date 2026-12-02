package com.celestialascent.boss.difficulty;

import net.minecraft.network.chat.Component;

/**
 * When the participants hear that a boss adapts to their gear (B1 spec §3): the first time a multiplier is above
 * {@link #SHOW_ABOVE}, then whenever one changed by more than {@link #CHANGE} since the last line, and only while one is
 * above {@link #SHOW_ABOVE}. One per boss (per fight). A multiplier that is not finite counts as x1 (invalid is off, as in
 * {@code GearScaling}). The caller skips the unit when {@code showScaling} is false ({@code BossTuning.showScaling()}).
 */
public final class ScalingNotice {
    public static final double SHOW_ABOVE = 1.05, CHANGE = 0.1;
    /**
     * Floating-point slack, on both thresholds: 1.1 - 1.0 is 0.10000000000000009 in binary, yet "exactly 0.1" is not more
     * than 0.1; likewise x1.05 computed as 1.0500000000000003 is not above x1.05.
     */
    private static final double EPS = 1e-9;

    private boolean shown;
    private double health = 1, damage = 1;

    /** Whether to send the line for these multipliers now; remembers what it said. */
    public boolean update(double h, double d) {
        h = sane(h);
        d = sane(d);
        if (Math.max(h, d) <= SHOW_ABOVE + EPS) return false;
        if (shown && Math.abs(h - health) <= CHANGE + EPS && Math.abs(d - damage) <= CHANGE + EPS) return false;
        shown = true;
        health = h;
        damage = d;
        return true;
    }

    private static double sane(double v) {
        return Double.isFinite(v) ? v : 1;
    }

    /**
     * A multiplier with one decimal in the reader's language ("1.6", "1,6"): message.celestialascent.decimal with the
     * whole and the tenth as two integers, rounded half up once for every language. Not finite reads 1.0; below 0 reads 0.0.
     */
    public static Component decimal(double v) {
        long tenths = Math.round(Math.min(Math.max(sane(v), 0), 1e6) * 10);
        return Component.translatable("message.celestialascent.decimal", (int) (tenths / 10), (int) (tenths % 10));
    }
}
