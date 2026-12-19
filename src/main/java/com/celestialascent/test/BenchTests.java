package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.math.BigDecimal;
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
     * A boss whose model has another centre is held to the same band scaled to it ({@link #groupScale}).
     */
    static final double GROUP_LOW = 1.10, GROUP_HIGH = 1.50;

    /**
     * The band's scale per boss, 1 for every boss not named. The flat band models a solo attacker swinging a sword
     * (attack speed 1.6: a full-damage swing every 12 ticks in real play; 13 on the bench's strict count of full
     * strength, {@link BossBench#fullStrengthTicks}, as the sword's modifier, the float -2.4F, leaves the attribute just
     * under 1.6) and a group held to vanilla's cap on the boss, one full hit per 10 ticks (its hurt immunity): the group
     * gains x1.2 in hits in real play (x1.3 on the bench's count), against x1.6 in health. The First Ascendant's reference
     * set swings at the cap already: the Ascendant set's +25 % attack speed (1.6 to 2.0) gives one attacker a full hit
     * every 10 ticks, so a group gains no hits on him and his model's centre is x1.6. His band is the flat band scaled by
     * the real-play cadences, a player's 12 ticks against the ten bosses over the cap's 10 against him: 1.2 (x1.32 to
     * x1.80). The bench's strict 13 would make it 1.3; the band models real play, so it is 1.2 (his measured Standard
     * ratios, x1.541 and x1.556, lie inside either), and no other check decides it: Relaxed and Finale are logged, not
     * pinned. A melee group in that set takes relatively longer against him than against the others.
     * BossReferenceTests.referenceRowsMatchTheRealItems pins the premise: each row's cadence on the bench (13 ticks for
     * the ten, 10 for him), and a scaled band exactly for a row at the cap.
     */
    static final Map<String, Double> GROUP_SCALE = Map.of("first_ascendant", 1.2);

    /** The 4-player band's scale for {@code boss} ({@link #GROUP_SCALE}; 1 for a boss it does not name). */
    static double groupScale(String boss) {
        return GROUP_SCALE.getOrDefault(boss, 1.0);
    }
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
     * median of the same run, both edges times the boss's {@link #groupScale}. The pair's two tests run in batches of
     * their own, in the runner's order, so the second of them to finish checks the ratio (a run without the other, a
     * subset, logs it as unchecked). The 4-player fights are no longer held to 1.1.0's: their health changed on purpose
     * (the user's decision of 2026-12-04); their ratio to 1.1.0 is logged for information. Relaxed and Finale are
     * reported, not pinned. Every check runs and a failure names every one that missed: the ratio to 1.1.0 is what the
     * balance tasks read, so a missed target must not hide it. Each fight's own line is logged as it ends (BossBench);
     * {@link #LOG_GROUP} lines give each pair's ratio.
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
                String miss = groupProblem(r.boss(), group, solo);
                if (miss != null) problems.add(miss);
            }
        }
        if (!problems.isEmpty()) {
            h.fail(r.boss() + " " + r.preset() + " " + r.players() + "p: " + String.join("; ", problems));
            return;
        }
        h.succeed();
    }

    /**
     * The 4-player band's verdict on a pair of {@code boss}'s medians: null inside (the edges count as inside), else the
     * problem. The band's edges are the flat band's times the boss's {@link #groupScale}, the very numbers the problem
     * names, taken as the decimals they are written as (1.5 x 1.2 is 1.80, where the doubles' product is
     * 1.7999999999999998), and the medians are held to them without a division: a ratio exactly on an edge is inside, by
     * no rounding of the arithmetic.
     */
    static String groupProblem(String boss, int group, int solo) {
        BigDecimal scale = BigDecimal.valueOf(groupScale(boss));
        BigDecimal low = BigDecimal.valueOf(GROUP_LOW).multiply(scale), high = BigDecimal.valueOf(GROUP_HIGH).multiply(scale);
        BigDecimal g = BigDecimal.valueOf(group), s = BigDecimal.valueOf(solo);
        if (g.compareTo(low.multiply(s)) >= 0 && g.compareTo(high.multiply(s)) <= 0) return null;
        return String.format(Locale.ROOT, "4 players %d against solo %d fight ticks in this run (x%.2f, outside x%.2f to x%.2f)",
                group, solo, (double) group / solo, low.doubleValue(), high.doubleValue());
    }

    /**
     * The bench's arithmetic: vanilla's full-strength gap (12 ticks at exactly 1.6, the cadence of real play; 13 for a
     * vanilla sword's float modifier, the bench's strict count), the median, the 4-player band, its edges exact: flat
     * for the ten bosses of the ladder, x1.2 for the First Ascendant (his set at the cap, {@link #GROUP_SCALE}).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_pure")
    public static void benchArithmetic(GameTestHelper h) {
        for (String boss : BossReference.BOSSES) {
            if (boss.equals("first_ascendant")) continue;
            CoreTests.eq(h, 1.0, groupScale(boss), boss + ": the flat band");
            h.assertTrue(groupProblem(boss, 1330, 1000) == null, boss + ": x1.33, the model's ratio, is inside");
            h.assertTrue(groupProblem(boss, 1100, 1000) == null && groupProblem(boss, 1500, 1000) == null, boss + ": the edges are inside");
            h.assertTrue(groupProblem(boss, 1099, 1000) != null, boss + ": x1.099 is outside");
            h.assertTrue(groupProblem(boss, 1501, 1000) != null, boss + ": x1.501 is outside");
        }
        h.assertTrue(groupProblem("frost_titan", 1663, 861) != null, "x1.93, the Frost Titan's at the old +50 % per extra player, is outside");
        String him = "first_ascendant";
        CoreTests.eq(h, 1.2, groupScale(him), "his band: the flat band x1.2");
        h.assertTrue(groupProblem(him, 1600, 1000) == null, "x1.6, his model's ratio, is inside");
        h.assertTrue(groupProblem(him, 18317, 11888) == null, "x1.541, his measured Standard ratio, is inside");
        h.assertTrue(groupProblem(him, 1320, 1000) == null && groupProblem(him, 1800, 1000) == null, "his edges, x1.32 and x1.80, are inside");
        h.assertTrue(groupProblem(him, 1319, 1000) != null, "x1.319 is outside his band");
        h.assertTrue(groupProblem(him, 1801, 1000) != null, "x1.801 is outside his band");
        h.assertTrue(groupProblem("void_sovereign", 18317, 11888) != null, "x1.541 is outside the flat band");
        CoreTests.eq(h, 12, BossBench.fullStrengthTicks(1.6), "a sword (1.6): (12 + 0.5) / 12.5 is full strength");
        CoreTests.eq(h, 12, BossBench.fullStrengthTicks(4.0 - 2.4), "with a double -2.4, exactly 1.6: 12, the cadence of real play");
        CoreTests.eq(h, 13, BossBench.fullStrengthTicks(4.0 + (double) -2.4F), "a sword's real modifier, the float -2.4F: just under 1.6, 13");
        CoreTests.eq(h, 20, BossBench.fullStrengthTicks(1.0), "speed 1.0");
        CoreTests.eq(h, 5, BossBench.fullStrengthTicks(4.0), "speed 4.0 (the fist): 4.5 / 5 is not full yet");
        CoreTests.eq(h, 5, BossBench.median(new int[]{9, 1, 5, 3, 7}), "median of five");
        CoreTests.eq(h, 0, BossBench.median(new int[0]), "median of none");
        h.succeed();
    }
}
