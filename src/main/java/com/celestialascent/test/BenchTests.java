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
import java.util.List;

/**
 * The fight bench's runs (B1 spec §4): every boss, every preset BenchCompat knows, 1 and 4 players, one test per batch
 * ({@link BossBench#runs} fights in it, the median counts).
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
                    out.add(new TestFunction(name, name, CelestialAscent.MODID + ":" + CoreTests.FLOOR, BossBench.timeout(runs), 0, true,
                            h -> BossBench.fights(h, boss, preset, players, runs, m -> check(h, m))));
                }
            }
        }
        return out;
    }

    /**
     * Logs the median; every fight must have ended, the Standard solo median must stay within 10 % of the boss's target
     * length in {@link BossReference} (measured there by plan Task 21), and a Standard median with a 1.1.0 baseline
     * must land within ±20 % of it (spec §4). Both checks run and a failure names every one that missed: the ratio to
     * 1.1.0 is what the balance tasks read, so a missed target must not hide it. Each fight's own line is logged as it
     * ends (BossBench).
     */
    static void check(GameTestHelper h, BossBench.Median r) {
        com.mojang.logging.LogUtils.getLogger().info(r.line());
        if (!r.finished()) {
            BossBench.Result last = r.runs().get(r.runs().size() - 1);
            h.fail("a fight did not end within " + BossBench.MAX_TICKS + " ticks: " + last.line());
            return;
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
                if (ratio < 0.8 || ratio > 1.2) {
                    String band = "outside ±20 %";
                    problems.add(String.format(java.util.Locale.ROOT, "median %d fight ticks, 1.1.0 had %d (x%.2f, %s)",
                            r.fightTicks(), base, ratio, band));
                }
            }
        }
        if (!problems.isEmpty()) {
            h.fail(r.boss() + " " + r.preset() + " " + r.players() + "p: " + String.join("; ", problems));
            return;
        }
        h.succeed();
    }

    /** The bench's arithmetic: vanilla's full-strength gap (12 ticks at speed 1.6, not 13) and the median. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_pure")
    public static void benchArithmetic(GameTestHelper h) {
        CoreTests.eq(h, 12, BossBench.fullStrengthTicks(1.6), "a sword (1.6): (12 + 0.5) / 12.5 is full strength");
        CoreTests.eq(h, 12, BossBench.fullStrengthTicks(4.0 - 2.4), "the sword's speed as its attribute computes it");
        CoreTests.eq(h, 20, BossBench.fullStrengthTicks(1.0), "speed 1.0");
        CoreTests.eq(h, 5, BossBench.fullStrengthTicks(4.0), "speed 4.0 (the fist): 4.5 / 5 is not full yet");
        CoreTests.eq(h, 5, BossBench.median(new int[]{9, 1, 5, 3, 7}), "median of five");
        CoreTests.eq(h, 0, BossBench.median(new int[0]), "median of none");
        h.succeed();
    }
}
