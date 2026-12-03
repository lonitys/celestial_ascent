package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Attack pace (B1 spec §1): it scales an attack's cooldown, a combo's and the global gap after an attack, never below 20
 * ticks, and never the windup.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AttackPaceTests {
    private AttackPaceTests() {}

    static final String BATCH = "b1_pace";

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void attackPaceRelaxed(GameTestHelper h) {
        checkPace(h, Preset.RELAXED);
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void attackPaceStandard(GameTestHelper h) {
        checkPace(h, Preset.STANDARD);
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void attackPaceFinale(GameTestHelper h) {
        checkPace(h, Preset.FINALE);
    }

    private static void checkPace(GameTestHelper h, Preset preset) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), DifficultyWiringTests.AT);
        boss.skipIntro();
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        AiRuleTests.pin(boss, p);
        AiRuleTests.idle(boss);
        boss.retune(BossTuning.forPreset(preset).withGearScaling(0).withMinFightShare(0));
        double pace = boss.tuning().attackPace();
        BossAttack a = BossAttack.of("test_paced_" + preset.id).windup(10).active(2).recovery(3).cooldown(160).noAnimation();
        BossAttack b = BossAttack.of("test_paced_link_" + preset.id).windup(2).active(2).noAnimation();
        boss.addAttack(a);
        boss.addAttack(b);
        boss.setCooldown(b, 100_000); // only the forced combo runs it
        BossCombo combo = BossCombo.ofAttacks("test_paced_combo_" + preset.id, b, a).cooldown(200);
        long[] forcedAt = {-1}, activeAt = {-1}, endedAt = {-1};
        int[] cooldown = {-1}, global = {-1};
        BossClock clock = BossClock.of(h, boss);
        clock.at(5, () -> {
            boss.setTarget(p);
            boss.forceAttack(a, p);
            forcedAt[0] = h.getTick();
        });
        h.onEachTick(() -> {
            if (forcedAt[0] < 0 || endedAt[0] >= 0 || h.getTick() == forcedAt[0]) return;
            if (activeAt[0] < 0 && boss.currentWindow() == BossAttack.Window.ACTIVE) activeAt[0] = h.getTick();
            if (boss.currentAttack() == null) {
                endedAt[0] = h.getTick();
                cooldown[0] = boss.cooldownLeft(a);
                global[0] = boss.globalCooldownLeft();
            }
        });
        clock.at(60, () -> {
            CoreTests.eq(h, (long) a.windupTicks(), activeAt[0] - forcedAt[0], preset.id + ": the windup is the attack's own");
            int want = BossTuning.pacedGap(160, pace);
            h.assertTrue(cooldown[0] == want || cooldown[0] == want - 1, preset.id + ": its cooldown " + cooldown[0] + ", expected " + want);
            int wantGlobal = BossTuning.pacedGap(20, pace);
            h.assertTrue(global[0] == wantGlobal || global[0] == wantGlobal - 1,
                    preset.id + ": the gap after it " + global[0] + ", expected " + wantGlobal);
            boss.forceCombo(combo, p);
        });
        clock.at(60 + b.duration() + a.duration() + 3, () -> {
            int want = BossTuning.pacedGap(200, pace), left = boss.cooldownLeft(combo);
            h.assertTrue(left <= want && left >= want - 4, preset.id + ": the combo's cooldown " + left + ", expected about " + want);
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /** A cooldown with a floor (spec §4, the Colossus's crystals) is not shortened by a fast pace and still lengthened by a slow one; a normal one is scaled. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_pace_unpaced", timeoutTicks = 100)
    public static void cooldownFloorHoldsAtAnyPace(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), DifficultyWiringTests.AT);
        boss.skipIntro();
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        AiRuleTests.pin(boss, p);
        AiRuleTests.idle(boss);
        BossTuning t = BossTuning.forPreset(Preset.STANDARD).withGearScaling(0).withMinFightShare(0);
        boss.retune(t.withAttackPace(0.5));
        BossAttack paced = BossAttack.of("test_pace_normal").windup(1).active(2).cooldown(600).noAnimation();
        BossAttack floored = BossAttack.of("test_pace_floor").windup(1).active(2).cooldown(600).cooldownNeverShortened().noAnimation();
        boss.addAttack(paced);
        boss.addAttack(floored);
        int[] left = {-1, -1};
        BossClock clock = BossClock.of(h, boss);
        clock.at(5, () -> {
            boss.setTarget(p);
            boss.forceAttack(paced, p);
        });
        clock.at(25, () -> {
            left[0] = boss.cooldownLeft(paced);
            boss.forceAttack(floored, p);
        });
        clock.at(45, () -> {
            left[1] = boss.cooldownLeft(floored);
            h.assertTrue(boss.currentAttack() == null, "both attacks are over");
            h.assertTrue(left[0] <= 300 && left[0] > 250, "a normal attack's cooldown is paced: " + left[0]);
            h.assertTrue(left[1] > 560, "a floored attack keeps its cooldown at a fast pace: " + left[1]);
            boss.retune(t.withAttackPace(1.25));
            boss.forceAttack(floored, p);
        });
        clock.at(65, () -> {
            int slow = boss.cooldownLeft(floored);
            h.assertTrue(slow > 700 && slow <= BossTuning.pacedGap(600, 1.25), "at Relaxed's pace the floored cooldown is lengthened (750): " + slow);
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }
}
