package com.celestialascent.boss.difficulty;

import java.util.Arrays;

/**
 * The safety net's window (B1 spec §2): a boss can't die faster than its target length times {@code minFightShare}. In
 * any {@link #WINDOW} ticks it loses at most {@code WINDOW / minFightTicks} of its effective max health: short bursts
 * get through, sustained melting doesn't. Shares of max health, so a rescale (players arriving or leaving) changes
 * nothing already recorded. A ring buffer by game time, as the poise's.
 */
public final class FightPace {
    /** The window in ticks (5 s). */
    public static final int WINDOW = 100;
    /** Ticks between two shimmers of a boss that holds damage back. */
    public static final int SHIMMER_EVERY = 10;

    private final float[] lost = new float[WINDOW];
    private final long[] at = new long[WINDOW];

    public FightPace() {
        clear();
    }

    /**
     * The minimum fight length in ticks: target x share, rounded; 0 (no safety net) for no share, no target or a share
     * that is not finite (as {@code GearScaling}'s strength: invalid counts as off). Capped at {@link Integer#MAX_VALUE}.
     */
    public static int minFightTicks(int targetTicks, double minFightShare) {
        if (!Double.isFinite(minFightShare) || minFightShare <= 0 || targetTicks <= 0) return 0;
        return (int) Math.min(Integer.MAX_VALUE, Math.round(targetTicks * minFightShare));
    }

    /** The share of max health a boss may lose per window; infinite (no cap) without a minimum fight length. */
    public static double windowShare(int minFightTicks) {
        return minFightTicks <= 0 ? Double.POSITIVE_INFINITY : (double) WINDOW / minFightTicks;
    }

    /** Records a share of max health lost on game tick {@code now}; a share that is not finite or not positive is ignored. */
    public void record(long now, float share) {
        if (!(share > 0) || !Float.isFinite(share)) return;
        int slot = (int) Math.floorMod(now, (long) WINDOW);
        if (at[slot] != now) {
            at[slot] = now;
            lost[slot] = 0;
        }
        lost[slot] += share;
    }

    /** The share lost in the last {@link #WINDOW} ticks, this one included. */
    public float lostIn(long now) {
        float sum = 0;
        for (int i = 0; i < WINDOW; i++) if (at[i] <= now && now - at[i] < WINDOW) sum += lost[i];
        return sum;
    }

    /** How much more may be lost now; {@link Float#MAX_VALUE} without a cap (infinite, NaN, zero or negative window share: fails open). */
    public float allowed(long now, double windowShare) {
        if (!(windowShare > 0) || Double.isInfinite(windowShare)) return Float.MAX_VALUE;
        return (float) Math.max(0, windowShare - lostIn(now));
    }

    public void clear() {
        Arrays.fill(at, Long.MIN_VALUE / 2);
        Arrays.fill(lost, 0);
    }
}
