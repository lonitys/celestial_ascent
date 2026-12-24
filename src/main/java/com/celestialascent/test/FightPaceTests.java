package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.FightPace;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The safety net's window (B1 spec §2): a share of health per 100 ticks, sliding. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FightPaceTests {
    private FightPaceTests() {}

    /** The spec's example: a 180 s target at 40 % is 72 s, so about 6.9 % in any 5 s. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void windowShareFromTheMinimumFight(GameTestHelper h) {
        CoreTests.eq(h, 1440, FightPace.minFightTicks(3600, 0.4), "72 s");
        TuningTests.near(h, 100.0 / 1440, FightPace.windowShare(1440), "6.9 % per window");
        CoreTests.eq(h, 0, FightPace.minFightTicks(3600, 0), "no share, no minimum");
        h.assertTrue(Double.isInfinite(FightPace.windowShare(0)), "no minimum, no cap");
        h.assertTrue(new FightPace().allowed(0, Double.POSITIVE_INFINITY) == Float.MAX_VALUE, "no cap allows anything");
        h.succeed();
    }

    /** A turret-like source is held to the share in every window; a short burst gets through whole. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void steadySourceIsCappedButABurstIsNot(GameTestHelper h) {
        FightPace pace = new FightPace();
        double share = 0.10;
        float total = 0, worst = 0;
        for (long t = 0; t <= 300; t += 5) {
            float dealt = Math.min(0.03f, pace.allowed(t, share));
            pace.record(t, dealt);
            total += dealt;
            worst = Math.max(worst, pace.lostIn(t));
        }
        h.assertTrue(worst <= 0.1f + 1e-6f, "never more than the share in a window: " + worst);
        h.assertTrue(total >= 0.3f - 1e-4f && total <= 0.33f + 1e-4f, "about 0.1 per 100 ticks over 300 ticks, not 1.83: " + total);
        FightPace burst = new FightPace();
        h.assertTrue(burst.allowed(0, share) >= 0.04f, "the first hit of a burst");
        burst.record(0, 0.04f);
        h.assertTrue(burst.allowed(10, share) >= 0.04f, "the second gets through too");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void oldLossesLeaveTheWindow(GameTestHelper h) {
        FightPace pace = new FightPace();
        pace.record(0, 0.1f);
        pace.record(5, 0.02f);
        pace.record(5, 0.02f);
        TuningTests.near(h, 0.14f, pace.lostIn(5), "losses of one tick add");
        TuningTests.near(h, 0.14f, pace.lostIn(99), "still in the window at 99");
        TuningTests.near(h, 0.04f, pace.lostIn(100), "tick 0 left at 100");
        TuningTests.near(h, 0f, pace.lostIn(105), "all gone at 105");
        h.succeed();
    }

    /** The window is exactly 100 ticks: a loss at tick 0 still counts at 99 and is gone at 100. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void windowEdgesAreExact(GameTestHelper h) {
        FightPace pace = new FightPace();
        pace.record(0, 0.1f);
        TuningTests.near(h, 0, pace.allowed(99, 0.1), "full at tick 99");
        TuningTests.near(h, 0.1, pace.allowed(100, 0.1), "free again at tick 100");
        pace.record(100, 0.1f);
        TuningTests.near(h, 0.1f, pace.lostIn(100), "the slot of tick 0 was reused");
        TuningTests.near(h, 0, pace.allowed(199, 0.1), "tick 100 counts until 199");
        h.succeed();
    }

    /** Bad input never poisons the window and never turns the net into a wall. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void badInputIsGuarded(GameTestHelper h) {
        CoreTests.eq(h, 0, FightPace.minFightTicks(3600, Double.NaN), "NaN share is off");
        CoreTests.eq(h, 0, FightPace.minFightTicks(3600, Double.POSITIVE_INFINITY), "infinite share is off");
        CoreTests.eq(h, 0, FightPace.minFightTicks(3600, -0.4), "negative share is off");
        CoreTests.eq(h, 0, FightPace.minFightTicks(-5, 0.4), "negative target is off");
        h.assertTrue(FightPace.minFightTicks(Integer.MAX_VALUE, 1e9) > 0, "a huge product does not wrap negative");
        FightPace pace = new FightPace();
        pace.record(0, Float.NaN);
        pace.record(0, Float.POSITIVE_INFINITY);
        pace.record(0, -1f);
        TuningTests.near(h, 0, pace.lostIn(0), "nothing recorded");
        h.assertTrue(pace.allowed(0, Double.NaN) == Float.MAX_VALUE, "NaN window share: no cap");
        h.assertTrue(pace.allowed(0, -1) == Float.MAX_VALUE, "negative window share: no cap");
        h.assertTrue(pace.allowed(0, 0) == Float.MAX_VALUE, "zero window share: no cap");
        h.succeed();
    }

    /** Losses either side of a slot boundary: the window slides, it is not aligned to the first record. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void straddlingLossesSlideOut(GameTestHelper h) {
        FightPace pace = new FightPace();
        pace.record(95, 0.04f);
        pace.record(105, 0.03f);
        TuningTests.near(h, 0.03, pace.allowed(105, 0.1), "both losses count at 105");
        TuningTests.near(h, 0.07f, pace.lostIn(105), "0.04 + 0.03");
        TuningTests.near(h, 0.07, pace.allowed(194, 0.14), "both still in at 194");
        TuningTests.near(h, 0.03f, pace.lostIn(195), "only the 105 loss at 195");
        TuningTests.near(h, 0.07, pace.allowed(195, 0.1), "so 0.07 is left");
        TuningTests.near(h, 0f, pace.lostIn(205), "none at 205");
        h.succeed();
    }

    /** A long gap empties the window; a clock that runs backwards ignores the future and fails open. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void longGapAndBackwardsClock(GameTestHelper h) {
        FightPace pace = new FightPace();
        pace.record(0, 0.1f);
        pace.record(50, 0.1f);
        TuningTests.near(h, 0f, pace.lostIn(10_000), "a long gap empties the window");
        pace = new FightPace();
        pace.record(500, 0.1f);
        TuningTests.near(h, 0f, pace.lostIn(100), "the slot of tick 500 is in the future at 100");
        TuningTests.near(h, 0.1, pace.allowed(100, 0.1), "fails open");
        h.succeed();
    }
}
