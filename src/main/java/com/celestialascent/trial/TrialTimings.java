package com.celestialascent.trial;

/**
 * A run's timings in ticks (B2b decision D7): the arrival before the first boss, the pause between two bosses (spec §3:
 * 15 s), the time after a win before everyone is sent back, and the Return Beacon's window for its second use (D14).
 * Saved with each run, so a run keeps its timings over a reload; GameTests start runs with {@link #FAST}.
 */
public record TrialTimings(int arrival, int pause, int returning, int giveUpWindow) {
    public static final TrialTimings DEFAULT = new TrialTimings(100, 300, 600, 100);
    /** The tests' timings: the same flow, a few ticks each (the give-up window as the game's). */
    public static final TrialTimings FAST = new TrialTimings(5, 10, 10, 100);

    public int[] toArray() {
        return new int[]{arrival, pause, returning, giveUpWindow};
    }

    /** The timings of a save: four values, each at least 1; anything else is {@link #DEFAULT}. */
    public static TrialTimings of(int[] a) {
        if (a == null || a.length != 4) return DEFAULT;
        for (int v : a) if (v < 1) return DEFAULT;
        return new TrialTimings(a[0], a[1], a[2], a[3]);
    }
}
