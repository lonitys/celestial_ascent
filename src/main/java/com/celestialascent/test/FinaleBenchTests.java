package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** His finale on the fight bench and the survey (decision M). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FinaleBenchTests {
    static final String BENCH = "b3b_bench";

    /** His seals alive now. */
    private static List<RealmSeal> seals(GameTestHelper h, FirstAscendant k) {
        List<RealmSeal> out = new ArrayList<>();
        for (UUID id : k.finale().seals()) if (h.getLevel().getEntity(id) instanceof RealmSeal s && s.isAlive()) out.add(s);
        return out;
    }

    /**
     * The bench's chores break his seals as players would: not before REACTION ticks of theirs, then all four; he is
     * hurtable through the charge (the bench hits him then: the bias note). With sky access: he rises 20 blocks above his
     * home for the charge, through the template's barrier ceiling (11 up) otherwise. The chunks round the floor tick, as
     * the bench's ground does (BossBench.Arena): his seals orbit 6 blocks round him, past the template's edge, and a seal
     * in a chunk that does not tick stands still there and never ages.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BENCH, timeoutTicks = 400, skyAccess = true)
    public static void theBenchBreaksTheSeals(GameTestHelper h) {
        Runnable untick = EnderColossusTests.tickArea(h, 2);
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, FirstAscendant.ASCENDED);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, p);
        int start = AscendantKitTests.START, up = start + LastAscension.RISE + 5;
        h.runAfterDelay(start, () -> k.forceAttack(LastAscension.ID, p));
        h.runAfterDelay(up, () -> {
            CoreTests.eq(h, LastAscension.SEALS, seals(h, k).size(), "four seals up");
            h.assertTrue(BenchCompat.canBeHurt(k), "hurtable while he charges");
            BenchCompat.chores(k, 0);
            CoreTests.eq(h, LastAscension.SEALS, seals(h, k).size(), "not before the reaction time");
        });
        h.runAfterDelay(up + BossBench.REACTION + 2, () -> {
            h.assertTrue(k.isAttacking(), "still charging (the blast comes at " + LastAscension.WINDUP + ")");
            BenchCompat.chores(k, 0);
            CoreTests.eq(h, 0, seals(h, k).size(), "broken after the reaction time, as players would");
            untick.run(); // on a failure the runner lets every forced chunk go as the batch ends
            h.succeed();
        });
    }

    /**
     * The bench's ring stands its RING beyond his half width, the knight's and the giant's (three times as wide). The
     * survey's jobs for him (its own list, AttackSurvey.jobs): his 21 attacks, the knight's 12 and his ascended form's 9
     * (coordinator's answer A3), each once in its lowest stage, the ascended form's in stage 5 (index 4). His bench tests
     * (his fights, tier fights and surveys) have sky access, for the giant in flight; every other boss's is built exactly
     * as before (BenchCompat.benchTest).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BENCH)
    public static void theRingFollowsTheGiant(GameTestHelper h) {
        FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), 0, AscensionTier.I);
        DifficultyWiringTests.near(h, 0.9 / 2 + BossBench.RING, BossBench.ring(k), 1e-4, "the knight's ring");
        Map<String, Integer> surveyed = new LinkedHashMap<>();
        for (AttackSurvey.Job j : AttackSurvey.jobs(k)) if (j.attack() != null) surveyed.putIfAbsent(j.attack(), j.stage());
        CoreTests.eq(h, 21, surveyed.size(), "the survey takes his 21 attacks: " + surveyed.keySet());
        CoreTests.eq(h, k.moveset().size(), surveyed.size(), "every attack of his set");
        for (BossAttack a : k.moveset()) CoreTests.eq(h, a.minPhase(), surveyed.get(a.id), a.id + " in its lowest stage");
        CoreTests.eq(h, 9L, surveyed.values().stream().filter(s -> s == FirstAscendant.ASCENDED).count(), "his ascended form's 9 in stage 5");
        k.setFormScale(FirstAscendant.GIANT_SCALE);
        DifficultyWiringTests.near(h, 0.9 * FirstAscendant.GIANT_SCALE / 2 + BossBench.RING, BossBench.ring(k), 1e-4, "the giant's ring");
        k.discard();
        List<TestFunction> bench = new ArrayList<>(BenchTests.fights());
        bench.addAll(AttackSurvey.surveys());
        bench.addAll(AscensionBenchTests.tierBench());
        int his = 0;
        for (TestFunction t : bench) {
            boolean him = t.testName().contains("first_ascendant");
            if (him) his++;
            TestFunction plain = new TestFunction(t.batchName(), t.testName(), t.structureName(), t.maxTicks(), t.setupTicks(),
                    t.required(), t.function());
            TestFunction sky = new TestFunction(t.batchName(), t.testName(), t.structureName(), Rotation.NONE, t.maxTicks(),
                    t.setupTicks(), t.required(), false, 1, 1, true, t.function());
            CoreTests.eq(h, him, t.skyAccess(), t.testName() + (him ? ": sky access for his finale" : ": no sky access, as before"));
            CoreTests.eq(h, him ? sky : plain, t, t.testName() + ": otherwise built as before (rotation, attempts and the rest)");
        }
        CoreTests.eq(h, BenchCompat.presets().size() * 2 + 1 + AscensionBenchTests.TIERS.size() + 1, his,
                "his bench tests: 6 fights (3 presets, 1 and 4 players), a survey, 4 tier fights, a tier V survey");
        h.succeed();
    }
}
