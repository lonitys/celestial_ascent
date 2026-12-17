package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The fight bench's runs (B1 spec §4): every boss, every preset BenchCompat knows, 1 and 4 players, one test per batch
 * ({@link BossBench#runs} fights in it, the median counts; each built by {@link BenchCompat#benchTest}, the First
 * Ascendant's with sky access). {@link #check} holds the Standard solo fights to their target and to 1.1.0, and the
 * Standard 4-player fights to their solo fights of the same run.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BenchTests {
    private BenchTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> fights() {
        List<TestFunction> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) {
            for (String preset : BenchCompat.presets()) {
                for (int players : new int[]{1, 4}) {
                    String name = BossBench.BATCH_PREFIX + "fight_" + boss + "_" + preset + "_" + players;
                    int runs = BossBench.runs(boss);
                    out.add(BenchCompat.benchTest(name, boss, BossBench.timeout(runs),
                            h -> BossBench.fights(h, boss, preset, players, runs, m -> check(h, m))));
                }
            }
        }
        return out;
    }

    /**
     * The band of a Standard fight at 4 players against the same boss's Standard solo fight, both medians from the same
     * run (the user's decision of 2026-12-04, spec amendment): the group's health is x1.6 at +20 % per extra player and
     * its damage about x1.2 (the boss's hurt immunity), so about 1.33; the band leaves room for adds, shields and heals.
     */
    static final double GROUP_LOW = 1.10, GROUP_HIGH = 1.50;
    public static final String LOG_GROUP = "[BenchGroup]";

    /**
     * This run's medians by "boss_preset_players" (server thread): a 4-player ratio needs both fights of its pair. The map
     * lives as long as the JVM, so a second {@code /test runall} in a dev client pairs a fight with the previous run's other
     * half: harmless unless the config or the code changed between the runs.
     */
    private static final Map<String, Integer> MEDIANS = new HashMap<>();

    private static String key(String boss, String preset, int players) {
        return boss + "_" + preset + "_" + players;
    }

    /**
     * Logs the median; every fight must have ended. Under Standard on 2.0: the solo median must stay within 10 % of the
     * boss's target length in {@link BossReference} (measured there by plan Task 21) and within ±20 % of its 1.1.0
     * baseline (spec §4); the 4-player median must lie within {@link #GROUP_LOW} to {@link #GROUP_HIGH} times the solo
     * median of the same run. The pair's two tests run in batches of their own, in the runner's order, so the second of
     * them to finish checks the ratio (a run without the other, a subset, logs it as unchecked). The 4-player fights are
     * no longer held to 1.1.0's: their health changed on purpose (the user's decision of 2026-12-04); their ratio to
     * 1.1.0 is logged for information. Relaxed and Finale are reported, not pinned. Every check runs and a failure names
     * every one that missed: the ratio to 1.1.0 is what the balance tasks read, so a missed target must not hide it. Each
     * fight's own line is logged as it ends (BossBench); {@link #LOG_GROUP} lines give each pair's ratio.
     */
    static void check(GameTestHelper h, BossBench.Median r) {
        org.slf4j.Logger log = com.mojang.logging.LogUtils.getLogger();
        log.info(r.line());
        if (!r.finished()) {
            BossBench.Result last = r.runs().get(r.runs().size() - 1);
            h.fail("a fight did not end within " + BossBench.MAX_TICKS + " ticks: " + last.line());
            return;
        }
        MEDIANS.put(key(r.boss(), r.preset(), r.players()), r.fightTicks());
        Integer solo = MEDIANS.get(key(r.boss(), r.preset(), 1)), group = MEDIANS.get(key(r.boss(), r.preset(), 4));
        Double groupRatio = solo != null && group != null && solo > 0 ? (double) group / solo : null;
        if (groupRatio != null) {
            log.info(String.format(Locale.ROOT, "%s version=%s boss=%s preset=%s 4p/solo=%.3f (4p %d, solo %d)", LOG_GROUP,
                    BenchCompat.VERSION, r.boss(), r.preset(), groupRatio, group, solo));
        }
        List<String> problems = new ArrayList<>();
        if (BenchCompat.VERSION.equals("2.0") && r.preset().equals("standard")) {
            BossReference.Row row = BossReference.row(r.boss());
            if (r.players() == 1 && Math.abs(r.fightTicks() - row.targetTicks()) > 0.1 * row.targetTicks()) {
                problems.add(r.fightTicks() + " fight ticks, its target length is " + row.targetTicks()
                        + " (more than 10 % off: measure again and update BossReference, plan Task 21)");
            }
            Integer base = BossBench.BASELINE_110.get(r.boss() + "_" + r.players());
            if (base != null) {
                double ratio = (double) r.fightTicks() / base;
                if (r.players() != 1) {
                    log.info(String.format(Locale.ROOT, "%s boss=%s standard 4p: median %d, 1.1.0 had %d (x%.2f, information only)",
                            LOG_GROUP, r.boss(), r.fightTicks(), base, ratio));
                } else if (ratio < 0.8 || ratio > 1.2) {
                    String line = "median %d fight ticks, 1.1.0 had %d (x%.2f, outside ±20 %%)";
                    problems.add(String.format(Locale.ROOT, line, r.fightTicks(), base, ratio));
                }
            }
            if (groupRatio == null) {
                log.info("{} boss={} standard: 4p/solo not checked yet, the other fight of the pair has not ended in this run",
                        LOG_GROUP, r.boss());
            } else {
                String miss = groupProblem(group, solo);
                if (miss != null) problems.add(miss);
            }
        }
        if (!problems.isEmpty()) {
            h.fail(r.boss() + " " + r.preset() + " " + r.players() + "p: " + String.join("; ", problems));
            return;
        }
        h.succeed();
    }

    /** The 4-player band's verdict on a pair of medians: null inside (the edges count as inside), else the problem. */
    static String groupProblem(int group, int solo) {
        double ratio = (double) group / solo;
        if (ratio >= GROUP_LOW && ratio <= GROUP_HIGH) return null;
        return String.format(Locale.ROOT, "4 players %d against solo %d fight ticks in this run (x%.2f, outside x%.2f to x%.2f)",
                group, solo, ratio, GROUP_LOW, GROUP_HIGH);
    }

    /** The bench's arithmetic: vanilla's full-strength gap (12 ticks at speed 1.6, not 13), the median, the 4-player band. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_pure")
    public static void benchArithmetic(GameTestHelper h) {
        h.assertTrue(groupProblem(1330, 1000) == null, "x1.33, the model's ratio, is inside");
        h.assertTrue(groupProblem(1100, 1000) == null && groupProblem(1500, 1000) == null, "the edges are inside");
        h.assertTrue(groupProblem(1099, 1000) != null, "x1.099 is outside");
        h.assertTrue(groupProblem(1501, 1000) != null, "x1.501 is outside");
        h.assertTrue(groupProblem(1663, 861) != null, "x1.93, the Frost Titan's at the old +50 % per extra player, is outside");
        CoreTests.eq(h, 12, BossBench.fullStrengthTicks(1.6), "a sword (1.6): (12 + 0.5) / 12.5 is full strength");
        CoreTests.eq(h, 12, BossBench.fullStrengthTicks(4.0 - 2.4), "the sword's speed as its attribute computes it");
        CoreTests.eq(h, 20, BossBench.fullStrengthTicks(1.0), "speed 1.0");
        CoreTests.eq(h, 5, BossBench.fullStrengthTicks(4.0), "speed 4.0 (the fist): 4.5 / 5 is not full yet");
        CoreTests.eq(h, 5, BossBench.median(new int[]{9, 1, 5, 3, 7}), "median of five");
        CoreTests.eq(h, 0, BossBench.median(new int[0]), "median of none");
        h.succeed();
    }
}
