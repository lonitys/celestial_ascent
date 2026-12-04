package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.core.ModConfig;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;

/** The Ascension tiers' table and arithmetic (B2a spec §1, §2) and their config section. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionTierTests {
    private AscensionTierTests() {}

    static final String PURE = "b2a_pure";
    static final String CONFIG = "b2a_config";

    /** The spec's table (§1): health and damage of tiers II to V, the defaults the config falls back to. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void defaultsMatchTheSpecTable(GameTestHelper h) {
        CoreTests.eq(h, List.of(1.2, 1.4, 1.6, 1.8), AscensionTier.DEFAULT_HEALTH, "health of II to V");
        CoreTests.eq(h, List.of(1.25, 1.5, 1.75, 2.0), AscensionTier.DEFAULT_DAMAGE, "damage of II to V");
        CoreTests.eq(h, 5, AscensionTier.values().length, "five tiers");
        CoreTests.eq(h, 5, AscensionTier.MAX, "the highest tier");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void numeralsAndNames(GameTestHelper h) {
        String[] want = {"I", "II", "III", "IV", "V"};
        for (AscensionTier t : AscensionTier.values()) {
            CoreTests.eq(h, want[t.number - 1], t.roman(), "numeral of " + t);
            CoreTests.eq(h, t, AscensionTier.of(t.number), "of(" + t.number + ")");
            CoreTests.eq(h, "ascension.celestialascent.tier." + t.number, t.nameKey(), "name key of " + t);
        }
        CoreTests.eq(h, AscensionTier.I, AscensionTier.of(0), "0 (a save without a tier) is tier I");
        CoreTests.eq(h, AscensionTier.V, AscensionTier.of(9), "above V is V");
        CoreTests.eq(h, "ascension.celestialascent.tier_plain", ((net.minecraft.network.chat.contents.TranslatableContents)
                AscensionTier.I.title().getContents()).getKey(), "tier I has no name");
        CoreTests.eq(h, "ascension.celestialascent.tier_line", ((net.minecraft.network.chat.contents.TranslatableContents)
                AscensionTier.IV.title().getContents()).getKey(), "tier IV with its name");
        h.succeed();
    }

    /** §2: the extra cost of a summon and the splitters a win pays, per tier. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void costsAndRewards(GameTestHelper h) {
        int[] seals = {0, 1, 1, 1, 1}, splitters = {0, 0, 1, 2, 3}, reward = {0, 1, 2, 3, 4};
        for (AscensionTier t : AscensionTier.values()) {
            int i = t.number - 1;
            CoreTests.eq(h, seals[i], t.seals(), t + " seals");
            CoreTests.eq(h, splitters[i], t.splitters(), t + " splitters it costs");
            CoreTests.eq(h, reward[i], t.splitterReward(), t + " splitters it pays");
            CoreTests.eq(h, t.number >= 2, t.hasTrophy(), t + " has a trophy");
        }
        h.succeed();
    }

    /** §1: which tier adds what (kept on the higher tiers), and the arithmetic of each reinforcement. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void reinforcementArithmetic(GameTestHelper h) {
        for (AscensionTier t : AscensionTier.values()) {
            CoreTests.eq(h, t.number >= 3, t.earlierMoves(), t + " earlier moves");
            CoreTests.eq(h, t.number >= 4, t.moreAdds(), t + " more adds");
            CoreTests.eq(h, t.number >= 4, t.longerHazards(), t + " longer hazards");
            CoreTests.eq(h, t.number >= 5, t.rage(), t + " rage");
        }
        CoreTests.eq(h, 4, AscensionTier.III.cap(4), "no more adds at III");
        CoreTests.eq(h, 6, AscensionTier.IV.cap(4), "MAX_MINIONS 4 at IV");
        CoreTests.eq(h, 9, AscensionTier.V.cap(6), "ADD_CAP 6 at V");
        CoreTests.eq(h, 3, AscensionTier.IV.cap(2), "rounded down: 2 x 1.5");
        CoreTests.eq(h, 7, AscensionTier.IV.cap(5), "rounded down: 5 x 1.5 = 7.5");
        CoreTests.eq(h, 200, AscensionTier.III.longer(200), "no longer hazards at III");
        CoreTests.eq(h, 300, AscensionTier.IV.longer(200), "a static field at IV");
        CoreTests.eq(h, 181, AscensionTier.V.longer(121), "rounded down: 121 x 1.5 = 181.5");
        int[][] phases = { // {phase, tier, attack phase}, the boss's last phase 2
                {0, 1, 0}, {1, 1, 1}, {2, 1, 2}, {0, 2, 0}, {1, 2, 1}, {0, 3, 1}, {1, 3, 2}, {2, 3, 2}, {0, 5, 1}, {2, 5, 2}};
        for (int[] c : phases) {
            CoreTests.eq(h, c[2], AscensionTier.attackPhase(c[0], 2, AscensionTier.of(c[1])), "stage " + c[0] + " at tier " + c[1]);
        }
        CoreTests.eq(h, 1, AscensionTier.attackPhase(1, 1, AscensionTier.V), "a boss with two stages: its last stays");
        CoreTests.eq(h, 2, AscensionTier.attackPhase(2, 1, AscensionTier.III), "a stage past the last never goes back");
        TuningTests.near(h, 0.8, AscensionTier.threatPace(1.0, true), "rage at Standard");
        TuningTests.near(h, 0.64, AscensionTier.threatPace(0.8, true), "rage under Finale");
        TuningTests.near(h, 1.25, AscensionTier.threatPace(1.25, false), "no rage keeps the pace");
        BossAttack threat = BossAttack.of("tier_threat").cooldown(110).noAnimation();
        BossAttack shell = BossAttack.of("tier_shell").cooldown(600).cooldownNeverShortened().noAnimation();
        CoreTests.eq(h, 88, AscensionTier.cooldownAfter(threat, 1.0, true), "a threat in rage at Standard: 110 x 0.8");
        CoreTests.eq(h, 110, AscensionTier.cooldownAfter(threat, 1.0, false), "a threat without rage");
        CoreTests.eq(h, 110, AscensionTier.cooldownAfter(threat, 1.25, true), "a threat in rage under Relaxed: 1.25 x 0.8 = 1");
        CoreTests.eq(h, 600, AscensionTier.cooldownAfter(shell, 1.0, true), "a defence keeps its value in rage (B1 decision 25)");
        CoreTests.eq(h, 750, AscensionTier.cooldownAfter(shell, 1.25, true), "a defence under Relaxed keeps Relaxed's 750 in rage");
        CoreTests.eq(h, 600, AscensionTier.cooldownAfter(shell, 0.8, true), "a defence under Finale in rage");
        h.succeed();
    }

    /** §2 config: four values, each from 1 to 20; anything else falls back to the defaults. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void tableFallsBackToTheDefaults(GameTestHelper h) {
        double[] own = AscensionTier.table(List.of(1.5, 2.0, 2.5, 3.0), AscensionTier.DEFAULT_HEALTH);
        CoreTests.eq(h, "[1.5, 2.0, 2.5, 3.0]", Arrays.toString(own), "a valid list");
        CoreTests.eq(h, "[1.0, 1.0, 1.0, 1.0]", Arrays.toString(AscensionTier.table(List.of(1, 1L, 1.0f, 1.0), AscensionTier.DEFAULT_HEALTH)),
                "integers and floats are numbers too, 1 is allowed");
        String defaults = Arrays.toString(AscensionTier.table(null, AscensionTier.DEFAULT_HEALTH));
        CoreTests.eq(h, "[1.2, 1.4, 1.6, 1.8]", defaults, "no list");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, 2.0, 2.5), AscensionTier.DEFAULT_HEALTH)), "three values");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, 2.0, 2.5, 3.0, 3.5), AscensionTier.DEFAULT_HEALTH)), "five values");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, 0.9, 2.5, 3.0), AscensionTier.DEFAULT_HEALTH)), "a value below 1");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, Double.NaN, 2.5, 3.0), AscensionTier.DEFAULT_HEALTH)), "NaN");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, "2", 2.5, 3.0), AscensionTier.DEFAULT_HEALTH)), "a string");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, Double.POSITIVE_INFINITY, 2.5, 3.0), AscensionTier.DEFAULT_HEALTH)), "infinity");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, -2.0, 2.5, 3.0), AscensionTier.DEFAULT_HEALTH)), "a negative value");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, 21.0, 2.5, 3.0), AscensionTier.DEFAULT_HEALTH)), "a value above 20");
        CoreTests.eq(h, "[1.5, 20.0, 2.5, 3.0]", Arrays.toString(AscensionTier.table(List.of(1.5, 20.0, 2.5, 3.0), AscensionTier.DEFAULT_HEALTH)), "20 is allowed");
        CoreTests.eq(h, "[1.25, 1.5, 1.75, 2.0]", Arrays.toString(AscensionTier.table(List.of(), AscensionTier.DEFAULT_DAMAGE)), "damage's defaults");
        h.succeed();
    }

    /** {@link AscensionTier#apply}: tier I is the tuning itself; the others multiply its health and damage, nothing else. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void applyMultipliesHealthAndDamage(GameTestHelper h) {
        BossTuning base = BossTuning.DEFAULT.withHealth(1.25).withDamage(1.5).withAttackPace(0.8);
        h.assertTrue(AscensionTier.I.apply(base) == base, "tier I returns the same tuning");
        for (AscensionTier t : AscensionTier.values()) {
            BossTuning got = t.apply(base);
            TuningTests.near(h, 1.25 * t.health(), got.health(), t + " health");
            TuningTests.near(h, 1.5 * t.damage(), got.damage(), t + " damage");
            TuningTests.near(h, 0.8, got.attackPace(), t + " keeps the pace");
            TuningTests.near(h, base.gearScaling(), got.gearScaling(), t + " keeps the gear scaling");
            TuningTests.near(h, base.minFightShare(), got.minFightShare(), t + " keeps the safety net");
            TuningTests.near(h, base.perPlayer(), got.perPlayer(), t + " keeps the health per player");
            CoreTests.eq(h, base.preset(), got.preset(), t + " keeps the preset");
        }
        h.succeed();
    }

    /** The config's lists reach the tiers; a bad list falls back; the switch turns tiers off. */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG)
    public static void configReachesTheTiers(GameTestHelper h) {
        try {
            ModConfig.ASCENSION_HEALTH.set(List.of(1.5, 2.0, 2.5, 3.0));
            ModConfig.ASCENSION_DAMAGE.set(List.of(1.1, 1.2, 1.3, 1.4));
            TuningTests.near(h, 2.0, AscensionTier.III.health(), "III health from the config");
            TuningTests.near(h, 1.4, AscensionTier.V.damage(), "V damage from the config");
            TuningTests.near(h, 1.0, AscensionTier.I.health(), "tier I is always x1");
            ModConfig.ASCENSION_HEALTH.set(List.of(1.5, 0.5, 2.5, 3.0));
            TuningTests.near(h, 1.4, AscensionTier.III.health(), "a value below 1: the defaults");
            ModConfig.ASCENSION_ENABLED.set(false);
            h.assertFalse(AscensionTier.enabled(), "the switch turns tiers off");
        } finally {
            restoreConfig(h.getLevel());
        }
        h.assertTrue(AscensionTier.enabled(), "on again");
        TuningTests.near(h, 1.75, AscensionTier.IV.damage(), "the defaults again");
        h.succeed();
    }

    @AfterBatch(batch = CONFIG)
    public static void restoreConfig(ServerLevel level) {
        ModConfig.ASCENSION_ENABLED.set(true);
        ModConfig.ASCENSION_HEALTH.set(AscensionTier.DEFAULT_HEALTH);
        ModConfig.ASCENSION_DAMAGE.set(AscensionTier.DEFAULT_DAMAGE);
    }
}
