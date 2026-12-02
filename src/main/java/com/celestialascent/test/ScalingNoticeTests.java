package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.ScalingNotice;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The chat line's thresholds (B1 spec §3): first above x1.05, then on a change of more than 0.1. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ScalingNoticeTests {
    private ScalingNoticeTests() {}

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void chatLineThresholds(GameTestHelper h) {
        ScalingNotice n = new ScalingNotice();
        h.assertFalse(n.update(1.0, 1.0), "no scaling: nothing to say");
        h.assertFalse(n.update(1.04, 1.05), "x1.05 is not above x1.05");
        h.assertTrue(n.update(1.06, 1.0), "the scaling first applies");
        h.assertFalse(n.update(1.15, 1.0), "a change of 0.09: quiet");
        h.assertTrue(n.update(1.17, 1.0), "a change of 0.11 since the last line");
        h.assertTrue(n.update(1.17, 1.12), "the damage changed by 0.12");
        h.assertFalse(n.update(1.0, 1.0), "dropping back to x1 says nothing");
        h.assertTrue(n.update(1.3, 1.0), "rising again past the last line by more than 0.1");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void chatLineEdges(GameTestHelper h) {
        ScalingNotice n = new ScalingNotice();
        h.assertFalse(n.update(1.05, 1.05), "exactly x1.05 on both: quiet");
        h.assertFalse(n.update(1.05, 1.0), "exactly x1.05: quiet");
        h.assertTrue(n.update(1.0, 1.051), "just above x1.05: the line");
        // exactly 0.1 is not "more than 0.1", whatever the floating point says (1.1 - 1.0 > 0.1 in binary)
        h.assertFalse(n.update(1.0, 1.151), "a change of exactly 0.1 in damage: quiet");
        h.assertFalse(n.update(1.1, 1.051), "a change of exactly 0.1 in health, from x1: quiet");
        h.assertTrue(n.update(1.153, 1.051), "0.102: the line");
        // a fall to <= x1.05 after a line says nothing; the next rise is compared with the last line
        h.assertFalse(n.update(1.05, 1.05), "fallen back to x1.05: quiet");
        h.assertFalse(n.update(1.2, 1.0), "back up, 0.047 from the last line: quiet");
        h.assertTrue(n.update(1.3, 1.0), "0.147 from the last line: the line");
        h.succeed();
    }

    /** x1.05 with floating-point noise (1.0500000000000003) is still x1.05, as a change of 0.1 with noise is still 0.1. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void chatLineThresholdHasSlack(GameTestHelper h) {
        ScalingNotice n = new ScalingNotice();
        h.assertFalse(n.update(1.0500000000000003, 1.0), "health at x1.05 plus noise: quiet");
        h.assertFalse(n.update(1.0, 1.0500000000000003), "damage at x1.05 plus noise: quiet");
        h.assertTrue(n.update(1.051, 1.0), "just above x1.05: the line");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void chatLineIgnoresNonFinite(GameTestHelper h) {
        ScalingNotice n = new ScalingNotice();
        h.assertFalse(n.update(Double.NaN, Double.NaN), "NaN: counts as x1");
        h.assertFalse(n.update(Double.POSITIVE_INFINITY, 1.0), "infinity: counts as x1");
        h.assertTrue(n.update(1.4, Double.NaN), "a valid multiplier still counts beside a NaN");
        h.assertFalse(n.update(1.4, Double.NaN), "and the NaN stores nothing");
        h.assertFalse(n.update(Double.NaN, Double.NEGATIVE_INFINITY), "invalid after a line: quiet");
        h.assertFalse(n.update(1.4, 1.0), "the line's values were not poisoned");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void decimalIsTranslatable(GameTestHelper h) {
        CoreTests.eq(h, List.of(1, 6), args(ScalingNotice.decimal(1.649)), "x1.6");
        CoreTests.eq(h, List.of(2, 0), args(ScalingNotice.decimal(2.0)), "x2.0");
        CoreTests.eq(h, List.of(1, 3), args(ScalingNotice.decimal(1.25)), "x1.3 (half up)");
        CoreTests.eq(h, List.of(2, 0), args(ScalingNotice.decimal(1.96)), "x1.96 carries into the integer part");
        CoreTests.eq(h, List.of(1, 1), args(ScalingNotice.decimal(1.051)), "just above x1.05 reads x1.1, never x1.0");
        CoreTests.eq(h, List.of(1, 0), args(ScalingNotice.decimal(Double.NaN)), "NaN reads x1.0");
        CoreTests.eq(h, List.of(1, 0), args(ScalingNotice.decimal(Double.POSITIVE_INFINITY)), "infinity reads x1.0");
        CoreTests.eq(h, List.of(0, 0), args(ScalingNotice.decimal(-0.4)), "negative reads x0.0");
        h.succeed();
    }

    private static List<Object> args(Component c) {
        TranslatableContents t = (TranslatableContents) c.getContents();
        if (!t.getKey().equals("message.celestialascent.decimal")) throw new IllegalStateException(t.getKey());
        return List.of(t.getArgs());
    }
}
