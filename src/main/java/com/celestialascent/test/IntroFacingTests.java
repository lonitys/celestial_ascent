package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.titans.Titans;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The INTRO faces the nearest player and holds it, whatever the look goals left behind. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class IntroFacingTests {
    private IntroFacingTests() {}

    /**
     * A look target 60 degrees off the player, as a look goal leaves it (cooldown 2) in the goals' tick just before the
     * intro begins in the same AI step: the look control, which ticks after the step, must not turn the head (and the body
     * after it, 40 degrees a tick in a scene) toward it. The body faces the player within a degree through the intro's
     * first 10 ticks. The goals are cleared so nothing but the test sets that look target.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "boss_intro_facing")
    public static void introHoldsItsFacing(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        CelestialBoss boss = h.spawnWithNoFreeWill(Titans.FROST_TITAN.get(), new Vec3(8.5, 2, 11.5));
        BossClock clock = BossClock.of(h, boss);
        float toPlayer = (float) (Mth.atan2(p.getZ() - boss.getZ(), p.getX() - boss.getX()) * Mth.RAD_TO_DEG) - 90f;
        boss.getLookControl().setLookAt(boss.getEyePosition().add(Vec3.directionFromRotation(0, toPlayer + 60).scale(8)));
        int[] seen = {0};
        float[] worst = {0};
        h.onEachTick(() -> {
            if (boss.scene() != BossScene.INTRO || seen[0] >= 10) return;
            seen[0]++;
            worst[0] = Math.max(worst[0], Math.abs(Mth.wrapDegrees(boss.yBodyRot - toPlayer)));
        });
        clock.at(14, () -> {
            CoreTests.eq(h, 10, seen[0], "intro ticks watched");
            h.assertTrue(worst[0] < 1, "the body faces the player through the intro's first 10 ticks, at worst " + worst[0] + " degrees off");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The same with the bosses' goals in place and their RandomLookAroundGoal running as the intro begins (started
     * before the first AI tick; each boss's random seeded, so its direction and the other goals' choices are the same
     * every run). Such a goal ticks every tick, and a disabled LOOK flag stops it only on the selector's full ticks,
     * which come every other tick by the parity of tickCount plus the entity id: on the other ticks it turns the head
     * to its random spot, the body follows. Two bosses whose ids differ in parity, so one of them always meets such a
     * tick on the intro's second. The scene must stop the goal at once. The watching player is a creative mock player,
     * so the bosses take no target.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "boss_intro_facing")
    public static void introStopsItsRunningLookGoals(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.moveTo(h.absoluteVec(new Vec3(8.5, 2, 1.5)));
        CelestialBoss[] bosses = {h.spawn(Titans.FROST_TITAN.get(), new Vec3(3.5, 2, 12.5)), h.spawn(Titans.FROST_TITAN.get(), new Vec3(13.5, 2, 12.5))};
        h.assertTrue(((bosses[0].getId() ^ bosses[1].getId()) & 1) == 1, "the bosses' ids differ in parity");
        float[] toPlayer = new float[2], worst = new float[2];
        int[] seen = new int[2];
        WrappedGoal[] look = new WrappedGoal[2];
        // On the clock of the boss that starts ticking last: both must have watched their intro by the check.
        BossClock clock = new BossClock(h, () -> bosses[0].tickCount <= bosses[1].tickCount ? bosses[0] : bosses[1]);
        for (int k = 0; k < 2; k++) {
            CelestialBoss boss = bosses[k];
            toPlayer[k] = (float) (Mth.atan2(p.getZ() - boss.getZ(), p.getX() - boss.getX()) * Mth.RAD_TO_DEG) - 90f;
            look[k] = boss.goalSelector.getAvailableGoals().stream().filter(g -> g.getGoal() instanceof RandomLookAroundGoal)
                    .findFirst().orElseThrow();
            boss.getRandom().setSeed(SEED);
            look[k].start();
        }
        h.onEachTick(() -> {
            for (int k = 0; k < 2; k++) {
                CelestialBoss boss = bosses[k];
                if (boss.scene() != BossScene.INTRO || seen[k] >= 10) continue;
                seen[k]++;
                worst[k] = Math.max(worst[k], Math.abs(Mth.wrapDegrees(boss.yBodyRot - toPlayer[k])));
            }
        });
        clock.at(14, () -> {
            try {
                for (int k = 0; k < 2; k++) {
                    CoreTests.eq(h, 10, seen[k], "boss " + k + ": intro ticks watched");
                    h.assertFalse(look[k].isRunning(), "boss " + k + ": the intro stopped the look goal");
                    h.assertTrue(worst[k] < 1, "boss " + k + " faces the player through the intro's first 10 ticks, at worst " + worst[k] + " degrees off");
                }
            } finally {
                bosses[1].discard();
                CoreTests.cleanUp(h, bosses[0], p);
            }
            h.succeed();
        });
    }

    /** The boss's random seed in {@link #introStopsItsRunningLookGoals}. */
    private static final long SEED = 20261129L;
}
