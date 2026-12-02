package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** The fight bench's runs (B1 spec §4): every boss, every preset BenchCompat knows, 1 and 4 players, one fight per batch. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BenchTests {
    private BenchTests() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    @GameTestGenerator
    public static Collection<TestFunction> fights() {
        List<TestFunction> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) {
            for (String preset : BenchCompat.presets()) {
                for (int players : new int[]{1, 4}) {
                    String name = BossBench.BATCH_PREFIX + "fight_" + boss + "_" + preset + "_" + players;
                    out.add(new TestFunction(name, name, CelestialAscent.MODID + ":" + CoreTests.FLOOR, BossBench.MAX_TICKS + 400, 0, true,
                            h -> BossBench.fight(h, boss, preset, players, r -> check(h, r))));
                }
            }
        }
        return out;
    }

    /** Logs the result; a Standard fight with a 1.1.0 baseline must land within ±20 % of it (spec §4). */
    static void check(GameTestHelper h, BossBench.Result r) {
        LOGGER.info(r.line());
        if (!r.finished()) {
            h.fail("the fight did not end within " + BossBench.MAX_TICKS + " ticks: " + r.line());
            return;
        }
        Integer base = BossBench.BASELINE_110.get(r.boss() + "_" + r.players());
        if (BenchCompat.VERSION.equals("2.0") && r.preset().equals("standard") && base != null) {
            double ratio = (double) r.fightTicks() / base;
            if (ratio < 0.8 || ratio > 1.2) {
                h.fail(String.format(java.util.Locale.ROOT, "%s: %d fight ticks, 1.1.0 had %d (x%.2f, outside ±20 %%)", r.boss(),
                        r.fightTicks(), base, ratio));
                return;
            }
        }
        h.succeed();
    }
}
