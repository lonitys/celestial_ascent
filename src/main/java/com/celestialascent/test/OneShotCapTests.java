package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** The one-shot cap (B2a spec §1): the math here; every boss's hits in the boss part below (Task 6). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class OneShotCapTests {
    private OneShotCapTests() {}

    /** The cap of every row takes exactly 16 after its gear; a hit 1 % above takes more. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void capTakesSixteenAfterTheReferenceArmor(GameTestHelper h) {
        CoreTests.eq(h, 0.8, OneShotCap.SHARE, "80 % of a full health");
        for (BossReference.Row row : BossReference.ROWS) {
            double cap = OneShotCap.preArmorCap(row);
            DifficultyWiringTests.near(h, 16, OneShotCap.limit(row), 1e-9, row.boss() + " limit");
            DifficultyWiringTests.near(h, 16, OneShotCap.afterReferenceArmor(row, cap), 1e-6, row.boss() + " at its cap");
            h.assertTrue(OneShotCap.afterReferenceArmor(row, cap * 1.01) > 16, row.boss() + " above its cap takes more than 16");
            DifficultyWiringTests.near(h, cap, OneShotCap.capOf(row), 1e-9, row.boss() + " cached");
        }
        h.succeed();
    }

    /** The numbers BALANCE.md records (rows of 72a74324); a changed row moves them, and BALANCE.md with them. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void capsOfTheTenRows(GameTestHelper h) {
        Map<String, Double> want = Map.of("frost_titan", 63.08, "tide_titan", 63.08, "storm_titan", 63.08, "magma_titan", 66.59,
                "sentinel_construct", 78.70, "ender_colossus", 78.70, "astral_seraph", 91.76, "nebula_leviathan", 91.76,
                "sun_herald", 91.76, "void_sovereign", 99.31);
        for (BossReference.Row row : BossReference.ROWS) {
            DifficultyWiringTests.near(h, want.get(row.boss()), OneShotCap.preArmorCap(row), 0.01, row.boss() + " cap");
        }
        h.succeed();
    }

    /** R1 to R3 still hold at tier I: every single hit R1 allows (at most 2 x the typical hit) stays under the cap on Hard. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void tierOneHitsStayUnderTheCap(GameTestHelper h) {
        for (BossReference.Row row : BossReference.ROWS) {
            double r1 = Math.floor(2 * row.typicalHit() * 2) / 2, hard = r1 * 1.5;
            h.assertTrue(hard < OneShotCap.preArmorCap(row), row.boss() + ": R1's largest hit on Hard " + hard
                    + " must stay under the cap " + OneShotCap.preArmorCap(row));
        }
        h.succeed();
    }
}
