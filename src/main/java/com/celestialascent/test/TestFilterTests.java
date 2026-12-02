package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.regex.Pattern;

/** The GameTest subset filter ({@link TestFilter}): by batch or name, and the bench only with -Pbench. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TestFilterTests {
    private TestFilterTests() {}

    @GameTest(template = CoreTests.FLOOR, batch = "b1_pure")
    public static void filterKeepsByBatchOrName(GameTestHelper h) {
        Pattern only = TestFilter.pattern("^b1_pure:|:filterkeeps");
        h.assertTrue(TestFilter.keep("b1_pure", "anything", only, false), "a test of the named batch");
        h.assertTrue(TestFilter.keep("defaultBatch", "filterkeepsbybatchorname", only, false), "a test whose name matches");
        h.assertFalse(TestFilter.keep("boss_stagger", "staggeronpoise", only, false), "another test");
        h.assertTrue(TestFilter.keep("boss_stagger", "staggeronpoise", null, false), "no filter keeps every test");
        h.assertFalse(TestFilter.keep("bench_fight_frost_titan_standard_1", "bench_fight_frost_titan_standard_1", null, false),
                "the bench needs -Pbench");
        h.assertTrue(TestFilter.keep("bench_fight_frost_titan_standard_1", "bench_fight_frost_titan_standard_1", null, true),
                "with -Pbench it runs");
        h.assertFalse(TestFilter.keep("bench_fight_frost_titan_standard_1", "x", TestFilter.pattern("^b1_"), true),
                "the filter applies to the bench too");
        h.assertTrue(TestFilter.pattern("") == null && TestFilter.pattern("  ") == null && TestFilter.pattern(null) == null,
                "a blank filter is none");
        h.assertTrue(TestFilter.keep("B1_PURE", "x", TestFilter.pattern("^b1_pure:"), false), "case-insensitive");
        CoreTests.eq(h, TestFilter.BENCH_PREFIX, BossBench.BATCH_PREFIX, "one bench prefix for the filter and the bench");
        h.succeed();
    }
}
