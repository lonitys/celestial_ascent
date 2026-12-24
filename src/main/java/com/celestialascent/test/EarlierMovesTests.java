package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.effects.GroundedEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Tier III's earlier moves (B2a spec §1): the next stage's attack and combo lists one stage early, the last stage kept;
 * only for threats: a defence with a cooldown floor (a heal, a shield, an immunity) keeps its real stage (coordinator
 * decision after the tier bench, 2026-12-06).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EarlierMovesTests {
    private EarlierMovesTests() {}

    static final String MOVES = "b2a_moves";
    static final String MOVES_AI = "b2a_moves_ai";

    /** One attack of each boss's stage 2 (index 1) without a check its test player would fail, and in reach at 7 blocks. */
    static final Map<String, String> NEXT_STAGE = Map.of("frost_titan", "blizzard", "tide_titan", "water_jet",
            "storm_titan", "chain_lightning", "magma_titan", "lava_pool", "sentinel_construct", "charge",
            "ender_colossus", "shulker_barrage", "astral_seraph", "radiant_nova", "nebula_leviathan", "star_rain",
            "sun_herald", "eclipse", "void_sovereign", "collapse");

    /** Bosses with their own tier III rule (B3a decision E4: the First Ascendant's union, AscendantTierTests). */
    static final Set<String> OWN_RULE = Set.of("first_ascendant");

    /**
     * Each boss's defences with a cooldown floor and a threat of the same first stage whose check its test player passes,
     * in reach at 7 blocks: {boss, defence, threat}.
     */
    static final List<String[]> DEFENCES = List.of(new String[]{"magma_titan", "obsidian_shell", "lava_pool"},
            new String[]{"sentinel_construct", "shield_drones", "charge"}, new String[]{"sentinel_construct", "self_repair", "overload"},
            new String[]{"ender_colossus", "healing_crystals", "shulker_barrage"},
            new String[]{"astral_seraph", "crystal_choir", "judgement_beam"});

    static EntityType<?> type(String boss) {
        return BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss));
    }

    /** A boss made (not added to the level) in a stage at a tier, as a save would load it. */
    static CelestialBoss loaded(GameTestHelper h, EntityType<?> type, int stage, AscensionTier tier) {
        CelestialBoss b = (CelestialBoss) type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", stage);
        tag.putBoolean("IntroDone", true);
        tag.putInt("AscensionTier", tier.number);
        b.load(tag);
        return b;
    }

    /** Every boss, every stage, every tier: from III on the next stage's lists, never past the last. */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES)
    public static void attackPhaseOfEveryBoss(GameTestHelper h) {
        for (String boss : BossReference.BOSSES) {
            if (OWN_RULE.contains(boss)) continue;
            for (int stage = 0; stage <= 2; stage++) {
                for (AscensionTier t : AscensionTier.values()) {
                    CelestialBoss b = loaded(h, type(boss), stage, t);
                    int want = t.number >= 3 ? Math.min(stage + 1, 2) : stage;
                    CoreTests.eq(h, want, b.attackPhase(), boss + " stage " + stage + " tier " + t);
                    CoreTests.eq(h, stage, b.phase(), boss + " keeps its own stage");
                }
            }
        }
        h.succeed();
    }

    /** Each boss in its first stage can pick one of its second stage's attacks at tier III, not at tier II. */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void everyBossDrawsItsNextStageAtTierThree(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5));
        try {
            for (String boss : BossReference.BOSSES) {
                if (OWN_RULE.contains(boss)) continue;
                CelestialBoss b = AttackSurvey.spawnInStage(h, type(boss), 0);
                try {
                    b.setNoAi(true);
                    BossAttack a = b.attack(NEXT_STAGE.get(boss));
                    h.assertTrue(a != null && a.minPhase() == 1, boss + ": " + NEXT_STAGE.get(boss) + " is a stage-2 attack");
                    b.setAscensionTier(AscensionTier.II);
                    h.assertFalse(b.canStart(a, p), boss + ": not at tier II in stage 1");
                    b.setAscensionTier(AscensionTier.III);
                    h.assertTrue(b.canStart(a, p), boss + ": at tier III in stage 1 (distance " + b.distanceTo(p) + ")");
                } finally {
                    b.discard();
                }
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** Below half its health, so every defence's own check passes (the Sentinel's self_repair wants it hurt). */
    private static void hurt(CelestialBoss b) {
        b.setHealth(b.getMaxHealth() * 0.5f);
    }

    /**
     * Each boss's floored defences ({@link #DEFENCES}) in every stage up to their own: at tier III a threat of the
     * defence's stage comes one stage early, the defence itself never does (as at tier I: the Seraph's crystal_choir is not
     * in its stage 2 at tier III); in its own stage the defence is there at both tiers, so its check passes and the "never"
     * is the stage's doing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void defencesKeepTheirStageWhileThreatsComeEarly(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5));
        try {
            for (String[] row : DEFENCES) {
                String boss = row[0];
                int own = -1;
                for (int stage = 0; own < 0 || stage <= own; stage++) {
                    CelestialBoss b = AttackSurvey.spawnInStage(h, type(boss), stage);
                    try {
                        b.setNoAi(true);
                        BossAttack defence = b.attack(row[1]), threat = b.attack(row[2]);
                        h.assertTrue(defence != null && defence.hasCooldownFloor(), boss + ": " + row[1] + " is a floored defence");
                        h.assertTrue(threat != null && !threat.hasCooldownFloor() && threat.minPhase() == defence.minPhase(),
                                boss + ": " + row[2] + " is a threat of " + row[1] + "'s stage");
                        own = defence.minPhase();
                        h.assertTrue(own >= 1, boss + ": " + row[1] + " comes after the first stage");
                        String at = boss + " in stage index " + stage + " (distance " + b.distanceTo(p) + ")";
                        b.setAscensionTier(AscensionTier.I);
                        hurt(b);
                        CoreTests.eq(h, stage >= own, b.canStart(defence, p), at + ", tier I: " + row[1]);
                        CoreTests.eq(h, stage >= own, b.canStart(threat, p), at + ", tier I: " + row[2]);
                        b.setAscensionTier(AscensionTier.III);
                        hurt(b);
                        CoreTests.eq(h, stage >= own, b.canStart(defence, p), at + ", tier III: " + row[1] + " keeps its stage");
                        CoreTests.eq(h, stage >= own - 1, b.canStart(threat, p), at + ", tier III: " + row[2] + " one stage early");
                    } finally {
                        b.discard();
                    }
                }
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * The rule on all ten bosses, whatever their defences are: in every stage, every attack with a cooldown floor is
     * gated by the real stage at tier III ({@code phaseFor}) and can start exactly when it can at tier I, which is exactly
     * in its own stages (its check passes there, so the comparison means something). No anti-air move has a floor: those
     * are threats, and the flying rule draws them from the next stage at tier III.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void everyFlooredAttackKeepsItsRealStage(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5));
        Set<String> found = new TreeSet<>();
        try {
            h.assertFalse(BossAi.GROUNDING_PULSE.hasCooldownFloor(), "the grounding pulse is a threat");
            for (String boss : BossReference.BOSSES) {
                if (OWN_RULE.contains(boss)) continue;
                for (int stage = 0; stage <= 2; stage++) {
                    CelestialBoss b = AttackSurvey.spawnInStage(h, type(boss), stage);
                    try {
                        b.setNoAi(true);
                        for (BossAttack a : b.moveset()) {
                            h.assertFalse(a.isAntiAir() && a.hasCooldownFloor(), boss + ": the anti-air move " + a.id + " is a threat");
                            if (!a.hasCooldownFloor()) continue;
                            found.add(boss + ":" + a.id);
                            String at = boss + " " + a.id + " in stage index " + stage;
                            b.setAscensionTier(AscensionTier.I);
                            hurt(b);
                            boolean tierOne = b.canStart(a, p);
                            CoreTests.eq(h, a.allowedIn(stage), tierOne, at + ", tier I: in its own stages only (its check passes here)");
                            b.setAscensionTier(AscensionTier.III);
                            hurt(b);
                            CoreTests.eq(h, stage, b.phaseFor(a), at + ", tier III: gated by its real stage");
                            CoreTests.eq(h, tierOne, b.canStart(a, p), at + ": at tier III as at tier I");
                        }
                    } finally {
                        b.discard();
                    }
                }
            }
            h.assertTrue(found.containsAll(Set.of("magma_titan:obsidian_shell", "sentinel_construct:shield_drones",
                    "sentinel_construct:self_repair", "ender_colossus:healing_crystals", "astral_seraph:crystal_choir")),
                    "the floored defences found: " + found);
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Tier III's earlier moves on a real boss's lists, the Frost Titan's slam ({@code phases(0, 1)}) and its stage-3 form slam_triple
     * ({@code phase(2)}): in its stage 2 (index 1) at tier III the slam drops and slam_triple comes; at tier I the other way
     * round; in its stage 1 (index 0) at tier III it still slams (one stage early, not two).
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void frostSlamGivesWayToItsTripleAtTierThree(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5)); // 4 blocks before it: both slams reach (5.5, 6)
        try {
            for (int stage = 0; stage <= 1; stage++) {
                CelestialBoss b = AttackSurvey.spawnInStage(h, type("frost_titan"), stage);
                try {
                    b.setNoAi(true);
                    BossAttack slam = b.attack("slam"), triple = b.attack("slam_triple");
                    h.assertTrue(slam != null && triple != null, "the Frost Titan has slam and slam_triple");
                    String at = "stage index " + stage + " (distance " + b.distanceTo(p) + ")";
                    b.setAscensionTier(AscensionTier.I);
                    h.assertTrue(b.canStart(slam, p), at + ", tier I: slam");
                    h.assertFalse(b.canStart(triple, p), at + ", tier I: no slam_triple");
                    b.setAscensionTier(AscensionTier.III);
                    CoreTests.eq(h, stage == 0, b.canStart(slam, p), at + ", tier III: slam only in stage 1");
                    CoreTests.eq(h, stage == 1, b.canStart(triple, p), at + ", tier III: slam_triple in stage 2");
                } finally {
                    b.discard();
                }
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** A test boss whose phase is loaded, at a spot on the floor, with a player 2 blocks off (its swipe reaches 3). */
    private static TestBoss testBoss(GameTestHelper h, int stage) {
        TestBoss boss = new TestBoss(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", stage);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 1, 10)));
        boss.moveTo(at.x, at.y, at.z, 180, 0);
        boss.setNoAi(true);
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    /** The lists of the next stage, exactly: a later attack comes, one that ends with this stage goes, combos follow. */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void stageListsWithTheirLimitsAndCombos(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        try {
            for (int stage = 0; stage <= 2; stage++) {
                TestBoss boss = testBoss(h, stage);
                try {
                    BossAttack early = BossAttack.of("tier_early").phase(1).range(0, 10).windup(2).active(2).noAnimation();
                    BossAttack baseOnly = BossAttack.of("tier_base_only").phases(0, 0).range(0, 10).windup(2).active(2).noAnimation();
                    BossAttack last = BossAttack.of("tier_last").phase(2).range(0, 10).windup(2).active(2).noAnimation();
                    boss.addAttack(early);
                    boss.addAttack(baseOnly);
                    boss.addAttack(last);
                    BossCombo combo = BossCombo.of("tier_combo", "test_swipe", "tier_early").phase(1).range(0, 10);
                    boss.addCombo(combo);
                    for (AscensionTier t : new AscensionTier[]{AscensionTier.I, AscensionTier.III}) {
                        boss.setAscensionTier(t);
                        int from = boss.attackPhase();
                        String at = "stage " + stage + " tier " + t;
                        CoreTests.eq(h, from >= 1, boss.canStart(early, p), at + ": a stage-2 attack");
                        CoreTests.eq(h, from == 0, boss.canStart(baseOnly, p), at + ": an attack of stage 1 only");
                        CoreTests.eq(h, from >= 2, boss.canStart(last, p), at + ": a stage-3 attack");
                        CoreTests.eq(h, from >= 1, boss.canStart(combo, p), at + ": a stage-2 combo");
                    }
                } finally {
                    boss.discard();
                }
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * A combo with a floored defence for a link is gated as one unit by the real stage, at every tier: never brought
     * forward, and in its own stage its first link is checked in that stage too, so an opener a tier III list has already
     * dropped ({@code phases(0, 1)}) still opens it there.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void comboWithADefenceKeepsItsRealStage(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        try {
            for (int stage = 0; stage <= 2; stage++) {
                TestBoss boss = testBoss(h, stage);
                try {
                    BossAttack opener = BossAttack.of("tier_opener").phases(0, 1).range(0, 10).windup(2).active(2).noAnimation();
                    BossAttack ward = BossAttack.of("tier_ward").phase(1).range(0, 10).cooldown(600).cooldownNeverShortened()
                            .windup(2).active(2).noAnimation();
                    boss.addAttack(opener);
                    boss.addAttack(ward);
                    BossCombo guarded = BossCombo.of("tier_guarded", "tier_opener", "tier_ward").phase(1).range(0, 10);
                    boss.addCombo(guarded);
                    h.assertTrue(guarded.hasFlooredLink(boss), "the combo has a floored link");
                    for (AscensionTier t : new AscensionTier[]{AscensionTier.I, AscensionTier.III}) {
                        boss.setAscensionTier(t);
                        String at = "stage " + stage + " tier " + t;
                        CoreTests.eq(h, stage, boss.phaseFor(guarded), at + ": the combo's stage is the real one");
                        CoreTests.eq(h, stage == 1, boss.canStart(guarded, p), at + ": the combo only in its stage 2, where its opener ends");
                        CoreTests.eq(h, stage >= 1, boss.canStart(ward, p), at + ": the defence alone from its own stage");
                    }
                } finally {
                    boss.discard();
                }
            }
        } finally {
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /** What gates the test boss besides its swipe of every stage, for {@link #comboCooldown}. */
    private enum Gate { NONE, THREAT, DEFENCE }

    /**
     * The fallback for a boss whose attacks no stage gates (the test boss: one attack of every stage): from tier III its
     * combo cooldowns x0.8 instead. A boss with a gated threat gets earlier moves, not the fallback; one gated only by a
     * floored defence gets the fallback, since earlier moves never bring a defence forward. The combo ends at once (an
     * abort starts its cooldown as an end does).
     */
    private static void comboCooldown(GameTestHelper h, Gate gate, AscensionTier tier, int want) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        TestBoss boss = testBoss(h, 0);
        try {
            boss.retune(BossTuning.legacy());
            BossAttack jab = BossAttack.of("tier_jab").range(0, 10).windup(2).active(2).noAnimation();
            boss.addAttack(jab);
            BossAttack gated = BossAttack.of("tier_gate").phase(1).range(0, 10).windup(2).active(2).noAnimation();
            if (gate == Gate.THREAT) boss.addAttack(gated);
            if (gate == Gate.DEFENCE) boss.addAttack(gated.cooldown(600).cooldownNeverShortened());
            BossCombo combo = BossCombo.of("tier_fallback_combo", "test_swipe", "tier_jab").cooldown(200).range(0, 10);
            boss.addCombo(combo);
            boss.setAscensionTier(tier);
            boss.forceCombo(combo, p);
            boss.abortAttack();
            CoreTests.eq(h, want, boss.cooldownLeft(combo), "gated by " + gate + " at tier " + tier);
        } finally {
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void ungatedBossCombosAreFasterAtTierThree(GameTestHelper h) {
        comboCooldown(h, Gate.NONE, AscensionTier.III, 160);
    }

    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void ungatedBossCombosKeepTheirPaceAtTierTwo(GameTestHelper h) {
        comboCooldown(h, Gate.NONE, AscensionTier.II, 200);
    }

    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void gatedBossGetsNoComboFallback(GameTestHelper h) {
        comboCooldown(h, Gate.THREAT, AscensionTier.III, 200);
    }

    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void bossGatedOnlyByADefenceGetsTheComboFallback(GameTestHelper h) {
        comboCooldown(h, Gate.DEFENCE, AscensionTier.III, 160);
    }

    /**
     * The AI's flying rule at tier III picks an anti-air move of the next stage (here the test boss's own, of stage 2), not
     * the framework's grounding pulse, which it uses only without one for the stage its lists come from.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MOVES_AI, skyAccess = true)
    public static void antiAirOfTheNextStage(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 10, 3.5));
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        TestBoss boss = new TestBoss(h.getLevel());
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 1, 13)));
        boss.moveTo(at.x, at.y, at.z, 180, 0);
        boss.skipIntro();
        boss.addAttack(BossAttack.of("tier_anti_air").phase(1).antiAir().range(0, 40).cooldown(200).windup(4).active(2).recovery(2)
                .noAnimation().onImpact((b, t, i) -> {
                    if (t != null) BossAi.groundTarget(b, t);
                }));
        boss.setAscensionTier(AscensionTier.III);
        h.getLevel().addFreshEntity(boss);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        boolean[] own = {false}, pulse = {false};
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            if (boss.isAlive()) boss.setTarget(p);
            BossAttack now = boss.currentAttack();
            if (now != null && now.id.equals("tier_anti_air")) own[0] = true;
            if (now == BossAi.GROUNDING_PULSE) pulse[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(own[0], "the next stage's anti-air move ran");
            h.assertFalse(pulse[0], "not the grounding pulse");
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the flier is grounded");
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
        });
    }
}
