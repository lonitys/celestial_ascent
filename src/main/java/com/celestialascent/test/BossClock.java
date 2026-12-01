package com.celestialascent.test;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;

import java.util.function.Supplier;

/**
 * A test's schedule on its boss's own clock. A boss can start ticking many test ticks after its test began (the
 * late-ticking boss of docs/bosses2/PHASE3.md: the entities of a freshly loaded spot of the grid load in wall-clock time,
 * and the GameTest server ticks as fast as it can), so a check timed by the test's ticks ({@code h.runAfterDelay(n, r)})
 * sees a boss that did nothing yet. {@link #at}{@code (n, r)} runs {@code r} on test tick {@code n + lag} instead, where
 * the lag is how many test ticks passed before the boss first ticked: 0 for a boss that ticks from the start, so a test
 * written for that keeps its timing exactly. Give such a test's timeout room for a late start.
 * <p>
 * Everything is registered at once, when the test sets up (callbacks must never register callbacks). The lag is measured
 * once, on the first test tick the boss has ticked, by whichever callback of that tick runs first (a tick's callbacks run
 * in no fixed order); a boss replaced later (a simulated reload) keeps that lag. Run the suite with
 * {@code -Dcelestialascent.test.lateBoss=N} (every boss starts N ticks late) to find tests that need it.
 */
public final class BossClock {
    private final GameTestHelper h;
    private final Supplier<? extends Entity> boss;
    private long lag = -1;

    /** Measures the lag of {@code boss} (the supplier's first answer must be the boss whose start counts). */
    public BossClock(GameTestHelper h, Supplier<? extends Entity> boss) {
        this.h = h;
        this.boss = boss;
        h.onEachTick(this::measure);
    }

    /** {@link #BossClock(GameTestHelper, Supplier)} for a boss that is never replaced. */
    public static BossClock of(GameTestHelper h, Entity boss) {
        return new BossClock(h, () -> boss);
    }

    /** The lag, once the boss has ticked (nothing before that, nothing once it is known). */
    private void measure() {
        if (lag >= 0) return;
        Entity b = boss.get();
        if (b != null && b.tickCount > 0) lag = h.getTick() - b.tickCount;
    }

    /** Runs {@code r} once, on test tick {@code tick} plus the boss's lag (not before the boss has ticked). */
    public void at(long tick, Runnable r) {
        boolean[] ran = {false};
        h.onEachTick(() -> {
            measure();
            if (!ran[0] && lag >= 0 && h.getTick() >= tick + lag) {
                ran[0] = true;
                r.run();
            }
        });
    }

    /** The test's tick as the boss's clock counts it: the test tick less the lag (before the boss ticked: 0). */
    public long tick() {
        measure();
        return lag < 0 ? 0 : h.getTick() - lag;
    }

    /** Test ticks the boss started late (-1 until it has ticked). */
    public long lag() {
        return lag;
    }
}
