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

import java.util.Map;

/** Tier III's earlier moves (B2a spec §1): the next stage's attack and combo lists one stage early, the last stage kept. */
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

    /**
     * Task 7's rule on a real boss's lists, the Frost Titan's slam ({@code phases(0, 1)}) and its stage-3 form slam_triple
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
     * The fallback for a boss whose attacks no stage gates (the test boss: one attack of every stage): from tier III its
     * combo cooldowns x0.8 instead. A gated boss gets earlier moves, not the fallback. The combo ends at once (an abort
     * starts its cooldown as an end does).
     */
    private static void comboCooldown(GameTestHelper h, boolean gated, AscensionTier tier, int want) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        TestBoss boss = testBoss(h, 0);
        try {
            boss.retune(BossTuning.legacy());
            BossAttack jab = BossAttack.of("tier_jab").range(0, 10).windup(2).active(2).noAnimation();
            boss.addAttack(jab);
            if (gated) boss.addAttack(BossAttack.of("tier_gate").phase(1).range(0, 10).windup(2).active(2).noAnimation());
            BossCombo combo = BossCombo.of("tier_fallback_combo", "test_swipe", "tier_jab").cooldown(200).range(0, 10);
            boss.addCombo(combo);
            boss.setAscensionTier(tier);
            boss.forceCombo(combo, p);
            boss.abortAttack();
            CoreTests.eq(h, want, boss.cooldownLeft(combo), (gated ? "gated" : "ungated") + " at tier " + tier);
        } finally {
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void ungatedBossCombosAreFasterAtTierThree(GameTestHelper h) {
        comboCooldown(h, false, AscensionTier.III, 160);
    }

    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void ungatedBossCombosKeepTheirPaceAtTierTwo(GameTestHelper h) {
        comboCooldown(h, false, AscensionTier.II, 200);
    }

    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void gatedBossGetsNoComboFallback(GameTestHelper h) {
        comboCooldown(h, true, AscensionTier.III, 200);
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
