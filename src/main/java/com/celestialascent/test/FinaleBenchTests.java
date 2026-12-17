package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
     * The bench breaks his seals with its attackers' own swings (BenchSeals), at the hardest case: one attacker with his
     * reference gear, tier V and Finale, so 58.5 a seal (RealmSeal.healthFor: 26 x 1.8 x 1.25, solo), three of its 20s
     * each. The attacker stands on the bench's ring round him every tick, as on the bench. While the seals stand its swings
     * go to them, none to him: a full-strength hit at its weapon's cadence (10 ticks), never two closer; each seal takes the
     * hits its health needs; the flight between them is counted, at creative flight's speeds (0.544 a tick across, 0.375
     * up or down, as a player flies). Once the four are broken its swings go back to him. With sky access: he rises 20
     * blocks above his home for the charge, through the template's barrier ceiling (11 up) otherwise. The chunks round
     * the floor tick, as the bench's ground does (BossBench.Arena): his seals orbit 6 blocks round him, past the
     * template's edge, and a seal in a chunk that does not tick stands still there.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BENCH, timeoutTicks = 400, skyAccess = true)
    public static void theBenchSwingsAtTheSeals(GameTestHelper h) {
        Runnable untick = EnderColossusTests.tickArea(h, 2);
        // Let go however the test ends, unless its batch has ended with it: the runner's listener on the batch's last test
        // runs before this one, lets every forced chunk go and places the next batch, whose structures may force these.
        List<GameTestInfo> batch = List.copyOf(GameTestTicker.SINGLETON.testInfos);
        TrialTestKit.afterTest(h, () -> {
            if (!batch.stream().allMatch(GameTestInfo::isDone)) untick.run();
        });
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, FirstAscendant.ASCENDED);
        ServerPlayer p = BossBench.player(h, h.absoluteVec(AscendantKitTests.FRONT));
        TrialTestKit.afterTest(h, () -> {
            var list = h.getLevel().getServer().getPlayerList();
            if (list.getPlayer(p.getUUID()) == p) list.remove(p);
        });
        p.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(BossBench.SOAK);
        BenchGear.equip(p, BossReference.row("first_ascendant"));
        BossBench.restore(p);
        AscendantKitTests.target(h, k, p);
        k.setAscensionTier(AscensionTier.V);
        k.retune(BossTuning.forPreset(Preset.FINALE));
        int interval = BossBench.fullStrengthTicks(p.getAttributeValue(Attributes.ATTACK_SPEED));
        BenchSeals seals = (BenchSeals) BenchCompat.side(k, List.of(p), "finale_t5", 1);
        TrialTestKit.afterTest(h, seals::done);
        int[] ready = new int[1], tick = {0}, back = {-1};
        boolean[] on = {false};
        float[] his = new float[1], perHit = new float[1];
        h.runAfterDelay(AscendantKitTests.START, () -> {
            CoreTests.eq(h, 10, interval, "his reference set's cadence: a full-strength hit every 10 ticks");
            DifficultyWiringTests.near(h, 58.5, RealmSeal.healthFor(k), 1e-4, "the hardest case: 26 x 1.8 (tier V) x 1.25 (Finale), solo");
            his[0] = k.getHealth();
            k.forceAttack(LastAscension.ID, p);
            on[0] = true;
        });
        h.onEachTick(() -> {
            if (!on[0]) return;
            double r = BossBench.ring(k); // the bench's ring (its place), north of him
            p.teleportTo(k.getX(), k.getY(), k.getZ() - r);
            p.setDeltaMovement(Vec3.ZERO);
            BossBench.restore(p);
            List<RealmSeal> up = seals(h, k);
            if (perHit[0] == 0 && !up.isEmpty()) { // the reference hit on a seal: attack damage and its enchantments
                DamageSource src = p.damageSources().playerAttack(p);
                perHit[0] = EnchantmentHelper.modifyDamage(p.serverLevel(), p.getMainHandItem(), up.get(0), src,
                        (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE));
            }
            tick[0]++;
            boolean atSeals = seals.swing(tick[0], ready, interval);
            if (!atSeals && back[0] < 0 && !seals.charges().isEmpty()) back[0] = tick[0];
        });
        h.runAfterDelay(AscendantKitTests.START + LastAscension.WINDUP + 4, () -> {
            CoreTests.eq(h, 1, seals.charges().size(), "one Last Ascension");
            BenchSeals.Charge c = seals.charges().get(0);
            LogUtils.getLogger().info(c.line("boss=first_ascendant preset=finale tier=V players=1 (the hardest case, theBenchSwingsAtTheSeals)"));
            DifficultyWiringTests.near(h, 20, perHit[0], 1e-4, "his reference gear's hit on a seal: 11 + 6 (the set) + 3 (Sharpness V)");
            DifficultyWiringTests.near(h, 58.5, c.health, 1e-4, "its seals' health");
            int needed = (int) Math.ceil(c.health / perHit[0]);
            CoreTests.eq(h, 3, needed, "three reference hits a seal");
            CoreTests.eq(h, LastAscension.SEALS, c.hitsBySeal.size(), "every seal struck: " + c.hitsBySeal.values());
            for (int n : c.hitsBySeal.values()) CoreTests.eq(h, needed, n, "a seal takes the hits its health needs");
            CoreTests.eq(h, LastAscension.SEALS * needed, c.hits, "twelve hits in all");
            CoreTests.eq(h, LastAscension.SEALS, c.broken, "all four broken");
            h.assertTrue(c.allBroken >= 0 && c.allBroken <= LastAscension.CHARGE,
                    "the hardest case fits: all four broken within the charge's " + LastAscension.CHARGE + " ticks, at " + c.allBroken);
            CoreTests.eq(h, 0, c.intact, "none intact as the charge ended: the blast only threw back");
            h.assertTrue(c.blast == 0, "no blast damage on the attacker: " + c.blast);
            h.assertTrue(c.minGap >= interval, "never two hits of the attacker within its cadence: " + c.minGap);
            h.assertTrue(c.travel > 0, "the flight to and between the seals is counted: " + c.travel);
            DifficultyWiringTests.near(h, 0.375, BenchSeals.climbSpeed(p), 1e-6, "creative flight's climb: 0.15 a tick against its 0.6 drag");
            DifficultyWiringTests.near(h, 0.544, BenchSeals.flightSpeed(p), 1e-3, "creative flight across: 0.05 x 0.98 against the air's 0.91");
            h.assertTrue(c.maxClimb <= BenchSeals.climbSpeed(p) + 1e-9 && c.maxClimb > 0.99 * BenchSeals.climbSpeed(p),
                    "the flier climbs after the rising seals at creative flight's climb, never faster: " + c.maxClimb);
            h.assertTrue(c.maxAcross <= BenchSeals.flightSpeed(p) + 1e-9, "and flies across at its speed, never faster: " + c.maxAcross);
            h.assertTrue(c.lastHit > (c.hits - 1) * interval, "the flight costs time beyond the weapon's cadence: the last hit at "
                    + c.lastHit + ", the cadence alone " + (c.hits - 1) * interval);
            CoreTests.eq(h, his[0], k.getHealth(), "no swing at him while the seals stood");
            h.assertTrue(back[0] > 0 && back[0] - c.raise > c.allBroken, "the swings go back to him once the four are broken: " + back[0]);
            h.succeed();
        });
    }

    /**
     * The bench's ring stands its RING beyond his half width, the knight's and the giant's (three times as wide). The
     * survey's jobs for him (its own list, AttackSurvey.jobs): his 21 attacks, the knight's 12 and his ascended form's 9
     * (coordinator's answer A3), each once in its lowest stage, the ascended form's in stage 5 (index 4). His bench tests
     * (his fights, tier fights and surveys) have sky access, for the giant in flight (BenchCompat.SKY_ACCESS, the set the
     * factory reads); every other boss's is built exactly as before (BenchCompat.benchTest), and every test keeps its
     * timeout (BossBench.timeout of its runs for a fight, AttackSurvey.TIMEOUT for a survey). Only his fights have
     * targets besides him (his seals, BenchCompat.side): every other boss's fight swings at it alone, as before.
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
        // Every bench test by name: its boss and its timeout (a fight's and a tier fight's BossBench.timeout of its runs,
        // a survey's AttackSurvey.TIMEOUT, the tier V survey's twice that).
        Map<String, String> bossOf = new HashMap<>();
        Map<String, Integer> timeoutOf = new HashMap<>();
        for (String id : BossReference.BOSSES) {
            int fight = BossBench.timeout(BossBench.runs(id));
            for (String preset : BenchCompat.presets()) {
                for (int players : new int[]{1, 4}) {
                    String name = BossBench.BATCH_PREFIX + "fight_" + id + "_" + preset + "_" + players;
                    bossOf.put(name, id);
                    timeoutOf.put(name, fight);
                }
            }
            bossOf.put(BossBench.BATCH_PREFIX + "survey_" + id, id);
            timeoutOf.put(BossBench.BATCH_PREFIX + "survey_" + id, AttackSurvey.TIMEOUT);
            for (AscensionTier tier : AscensionBenchTests.TIERS) {
                bossOf.put(BossBench.BATCH_PREFIX + "tier_" + id + "_" + tier.number, id);
                timeoutOf.put(BossBench.BATCH_PREFIX + "tier_" + id + "_" + tier.number, fight);
            }
            bossOf.put(BossBench.BATCH_PREFIX + "survey_tier5_" + id, id);
            timeoutOf.put(BossBench.BATCH_PREFIX + "survey_tier5_" + id, AttackSurvey.TIMEOUT * 2);
        }
        CoreTests.eq(h, Set.of("first_ascendant"), BenchCompat.SKY_ACCESS, "sky access for his bench tests only");
        List<TestFunction> bench = new ArrayList<>(BenchTests.fights());
        bench.addAll(AttackSurvey.surveys());
        bench.addAll(AscensionBenchTests.tierBench());
        CoreTests.eq(h, bossOf.size(), bench.size(), "every bench test known by name");
        int his = 0;
        for (TestFunction t : bench) {
            String id = bossOf.get(t.testName());
            h.assertTrue(id != null, "a bench test of a boss of the ladder: " + t.testName());
            boolean him = BenchCompat.SKY_ACCESS.contains(id); // the set the factory reads (BenchCompat.benchTest)
            if (him) his++;
            int timeout = timeoutOf.get(t.testName());
            CoreTests.eq(h, timeout, t.maxTicks(), t.testName() + ": its timeout as before");
            TestFunction plain = new TestFunction(t.batchName(), t.testName(), t.structureName(), timeout, t.setupTicks(),
                    t.required(), t.function());
            TestFunction sky = new TestFunction(t.batchName(), t.testName(), t.structureName(), Rotation.NONE, timeout,
                    t.setupTicks(), t.required(), false, 1, 1, true, t.function());
            CoreTests.eq(h, him, t.skyAccess(), t.testName() + (him ? ": sky access for his finale" : ": no sky access, as before"));
            CoreTests.eq(h, him ? sky : plain, t, t.testName() + ": otherwise built as before (rotation, attempts and the rest)");
        }
        CoreTests.eq(h, BenchCompat.presets().size() * 2 + 1 + AscensionBenchTests.TIERS.size() + 1, his,
                "his bench tests: 6 fights (3 presets, 1 and 4 players), a survey, 4 tier fights, a tier V survey");
        for (String id : BossReference.BOSSES) {
            CelestialBoss boss = BossReferenceTests.create(h, id);
            BenchCompat.Side side = BenchCompat.side(boss, List.of(), "standard", 1);
            CoreTests.eq(h, id.equals("first_ascendant"), side instanceof BenchSeals, id + ": targets besides the boss only for his seals");
            if (side != null) side.done();
            boss.discard();
        }
        h.succeed();
    }
}
