package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Tier V's rage (B2a spec §1): once below a quarter of its health; threats 20 % faster, defences at their value. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RageTests {
    private RageTests() {}

    static final String RAGE = "b2a_rage";

    /**
     * A small hit with no attacker (no poise), past armor (generic) and the boss's hurt immunity: 2 % of its health, below
     * the 8 % cap. Dealt as 2 % of its effective health, since a boss past the 1024 attribute cap divides every hit by its
     * damage scale (the Astral Seraph at tier IV, 2480: x2.42).
     */
    static void nick(CelestialBoss b) {
        b.invulnerableTime = 0;
        b.hurt(b.damageSources().generic(), (float) (b.effectiveMaxHealth() * 0.02));
    }

    /** Every boss: no rage at tier IV below a quarter; at tier V the next hit below it starts the rage and turns the bar red. */
    @GameTest(template = CoreTests.FLOOR, batch = RAGE, timeoutTicks = 100)
    public static void everyBossRagesBelowAQuarterAtTierFive(GameTestHelper h) {
        for (String boss : BossReference.BOSSES) {
            EntityType<?> type = EarlierMovesTests.type(boss);
            // Below a quarter lies in the boss's last stage: the ten's third (index 2), his ascended form (index 4).
            int stage = boss.equals("first_ascendant") ? FirstAscendant.ASCENDED : 2;
            @SuppressWarnings("unchecked")
            CelestialBoss b = MoreAddsTests.inStage(h, (EntityType<CelestialBoss>) type, stage, new BlockPos(8, 1, 11));
            b.retune(BossTuning.legacy().withPerPlayer(0)); // no safety net to hold the nick back
            b.setAscensionTier(AscensionTier.IV);
            b.setHealth(b.getMaxHealth() * 0.26f);
            nick(b);
            h.assertTrue(b.getHealth() < b.getMaxHealth() * 0.25f, boss + ": below a quarter");
            h.assertFalse(b.rage(), boss + ": no rage at tier IV");
            b.setAscensionTier(AscensionTier.V);
            h.assertFalse(b.rage(), boss + ": not before a hit (or its AI step) sees it");
            nick(b);
            h.assertTrue(b.rage(), boss + ": rage at tier V");
            CoreTests.eq(h, BossEvent.BossBarColor.RED, b.barColorNow(), boss + ": the bar turns red");
            b.discard();
        }
        h.succeed();
    }

    /** The rage starts once and stays (healed above a quarter too); it is saved; a fresh boss has none. */
    @GameTest(template = CoreTests.FLOOR, batch = RAGE, timeoutTicks = 100)
    public static void rageStaysAndIsSaved(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(BossTuning.legacy().withPerPlayer(0));
        boss.setAscensionTier(AscensionTier.V);
        h.assertFalse(boss.rage(), "none at full health");
        boss.setHealth(boss.getMaxHealth() * 0.24f);
        nick(boss);
        h.assertTrue(boss.rage(), "below a quarter");
        boss.setHealth(boss.getMaxHealth());
        h.assertTrue(boss.rage(), "once begun it stays");
        CompoundTag tag = boss.saveWithoutId(new CompoundTag());
        h.assertTrue(tag.getBoolean("Rage"), "saved");
        FrostTitan back = Titans.FROST_TITAN.get().create(h.getLevel());
        back.load(tag);
        h.assertTrue(back.rage(), "loaded");
        CoreTests.eq(h, BossEvent.BossBarColor.RED, back.barColorNow(), "its bar red after a load");
        boss.discard();
        h.succeed();
    }

    /**
     * Health set without a hit (a command) starts the rage on the boss's next AI step: the test boss with its AI on, in its
     * last stage (no stage change on the way down), no player near.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RAGE, timeoutTicks = 100)
    public static void rageStartsOnAnAiStepToo(GameTestHelper h) {
        TestBoss boss = new TestBoss(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", 2);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 2, 14)));
        boss.moveTo(at.x, at.y, at.z, 180, 0);
        h.getLevel().addFreshEntity(boss);
        boss.retune(BossTuning.legacy().withPerPlayer(0));
        boss.setAscensionTier(AscensionTier.V);
        boss.setHealth(boss.getMaxHealth() * 0.2f);
        h.assertFalse(boss.rage(), "not before its AI step");
        h.succeedWhen(() -> {
            h.assertTrue(boss.rage(), "its AI step starts the rage");
            CoreTests.eq(h, BossEvent.BossBarColor.RED, boss.barColorNow(), "the bar turns red");
            boss.discard();
        });
    }

    /**
     * In rage a threat's cooldown and the gap after it take the pace x0.8, a defence's cooldown its own: the Magma
     * Titan's meteor (110) and its obsidian shell (600, floored), at Standard and under Relaxed's 1.25.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RAGE, timeoutTicks = 100)
    public static void rageQuickensThreatsNotDefences(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        MagmaTitan boss = MoreAddsTests.inStage(h, Titans.MAGMA_TITAN.get(), 0, new BlockPos(8, 1, 11));
        boss.retune(BossTuning.legacy().withPerPlayer(0));
        boss.setAscensionTier(AscensionTier.V);
        boss.setHealth(boss.getMaxHealth() * 0.2f);
        nick(boss);
        h.assertTrue(boss.rage(), "in rage");
        BossAttack meteor = boss.attack("meteor"), shell = boss.attack("obsidian_shell");
        boss.forceAttack(meteor, p);
        boss.abortAttack();
        CoreTests.eq(h, 88, boss.cooldownLeft(meteor), "a threat in rage at Standard: 110 x 0.8");
        CoreTests.eq(h, 20, boss.globalCooldownLeft(), "the gap after it keeps its floor of 20");
        boss.forceAttack(shell, p);
        boss.abortAttack();
        CoreTests.eq(h, 600, boss.cooldownLeft(shell), "a defence keeps its value");
        boss.retune(BossTuning.legacy().withPerPlayer(0).withAttackPace(1.25));
        h.assertTrue(boss.rage(), "a retune keeps the rage");
        boss.forceAttack(meteor, p);
        boss.abortAttack();
        CoreTests.eq(h, 110, boss.cooldownLeft(meteor), "a threat in rage under Relaxed: 1.25 x 0.8 = 1");
        CoreTests.eq(h, 20, boss.globalCooldownLeft(), "the gap: 20 x 1.25 x 0.8 (25 without the rage)");
        boss.forceAttack(shell, p);
        boss.abortAttack();
        CoreTests.eq(h, 750, boss.cooldownLeft(shell), "a defence keeps Relaxed's 750");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** In rage a combo's cooldown takes the pace x0.8 too (a gated test boss: no tier III fallback on top). */
    @GameTest(template = CoreTests.FLOOR, batch = RAGE, timeoutTicks = 100)
    public static void rageQuickensCombos(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        TestBoss boss = new TestBoss(h.getLevel());
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 1, 10)));
        boss.moveTo(at.x, at.y, at.z, 180, 0);
        boss.skipIntro();
        boss.setNoAi(true);
        h.getLevel().addFreshEntity(boss);
        boss.retune(BossTuning.legacy().withPerPlayer(0));
        boss.addAttack(BossAttack.of("rage_jab").range(0, 10).windup(2).active(2).noAnimation());
        boss.addAttack(BossAttack.of("rage_gate").phase(1).range(0, 10).windup(2).active(2).noAnimation());
        BossCombo combo = BossCombo.of("rage_combo", "test_swipe", "rage_jab").cooldown(200).range(0, 10);
        boss.addCombo(combo);
        boss.setAscensionTier(AscensionTier.V);
        boss.forceCombo(combo, p);
        boss.abortAttack();
        CoreTests.eq(h, 200, boss.cooldownLeft(combo), "before the rage");
        boss.setHealth(boss.getMaxHealth() * 0.2f);
        nick(boss);
        h.assertTrue(boss.rage(), "in rage");
        boss.forceCombo(combo, p);
        boss.abortAttack();
        CoreTests.eq(h, 160, boss.cooldownLeft(combo), "in rage: 200 x 0.8");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }
}
