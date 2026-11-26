package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.Fx;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * The attack lifecycle's ends (boss overhaul, after the Frost Titan pilot): channel zones go on every end path, onEnd runs
 * on every end path (with a lost target too), a later() inside a later() keeps its attack, Fx displays never survive a
 * reload, and the anti-cheese teleports never cut into an attack.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BossLifecycleTests {
    private BossLifecycleTests() {}

    private static final String BATCH = "boss_lifecycle";

    /** A frost titan in the floor (it cannot walk), no intro, its own attacks on cooldown. */
    private static CelestialBoss titan(GameTestHelper h, BlockPos at) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), at);
        boss.skipIntro();
        for (BossAttack a : boss.moveset()) boss.setCooldown(a, 100_000);
        return boss;
    }

    /** The boss's only target, kept every tick (the tests of a batch run side by side). */
    private static void pinned(GameTestHelper h, CelestialBoss boss, LivingEntity target) {
        AiRuleTests.pin(boss, target);
        boss.setTarget(target);
        h.onEachTick(() -> {
            if (boss.isAlive() && target.isAlive()) boss.setTarget(target);
        });
    }

    /** Channel zones (steady, owned) of the boss's attacks within 12 blocks. */
    private static List<WarningZone> channels(GameTestHelper h, CelestialBoss boss) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(12), z -> z.isSteady() && !z.isRemoved());
    }

    /**
     * One end path: a channelling attack (its channel from the impact, for its whole ACTIVE), cut by {@code end} on the
     * tick given; one tick later its channel is gone and its onEnd has run once.
     */
    private static void channelEnds(GameTestHelper h, String what, BiConsumer<CelestialBoss, Pig> end) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 11));
        Pig target = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 5.5));
        target.setNoAi(true);
        pinned(h, boss, target);
        int[] ends = {0};
        boolean[] targetAtEnd = {false};
        BossAttack channel = BossAttack.of("test_channel").windup(4).active(60).recovery(4).noAnimation()
                .onImpact((b, t, i) -> b.telegraphChannel(Telegraph.circle(b.floor(b.position()), 4), 60))
                .onEnd((b, t, i) -> {
                    ends[0]++;
                    targetAtEnd[0] = t != null;
                });
        h.runAfterDelay(2, () -> {
            boss.setTarget(target);
            boss.forceAttack(channel, target);
        });
        h.runAfterDelay(14, () -> {
            CoreTests.eq(h, 1, channels(h, boss).size(), what + ": the channel shows mid-attack");
            end.accept(boss, target);
        });
        h.runAfterDelay(15, () -> {
            CoreTests.eq(h, List.of(), channels(h, boss), what + ": the channel is gone one tick later");
            CoreTests.eq(h, 1, ends[0], what + ": onEnd ran once");
            h.assertTrue(boss.currentAttack() != channel, what + ": the attack ended");
            AiRuleTests.unpin(boss);
            target.discard();
            boss.discard();
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void channelGoesWhenItsTargetDies(GameTestHelper h) {
        channelEnds(h, "target killed", (b, t) -> t.kill());
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void channelGoesWhenTheAttackIsAborted(GameTestHelper h) {
        channelEnds(h, "aborted", (b, t) -> b.abortAttack());
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void channelGoesWithAStagger(GameTestHelper h) {
        channelEnds(h, "staggered", (b, t) -> {
            b.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
            b.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
            ServerPlayer hitter = h.makeMockServerPlayerInLevel();
            b.invulnerableTime = 0;
            b.hurt(b.damageSources().playerAttack(hitter), (float) (0.09 * b.effectiveMaxHealth())); // staggers on its next tick
            h.getLevel().getServer().getPlayerList().remove(hitter);
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void channelGoesWithAStageChange(GameTestHelper h) {
        channelEnds(h, "stage change", (b, t) -> b.setHealth(b.getMaxHealth() * 0.6f));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void channelGoesWithTheBossesDeath(GameTestHelper h) {
        channelEnds(h, "death", (b, t) -> b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE));
    }

    /**
     * A channel also ends with its attack's normal end; with the target lost (it died) onEnd still runs, with no target,
     * and the cooldown starts.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = BATCH)
    public static void onEndRunsOnEveryPath(GameTestHelper h) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 11));
        Pig target = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 5.5));
        target.setNoAi(true);
        pinned(h, boss, target);
        List<String> log = new ArrayList<>();
        BossAttack shortOne = BossAttack.of("test_short_channel").windup(3).active(5).recovery(3).noAnimation()
                .onImpact((b, t, i) -> b.telegraphChannel(Telegraph.circle(b.floor(b.position()), 3), 200))
                .onEnd((b, t, i) -> log.add("end " + i + (t == null ? " without target" : " with target")));
        BossAttack lost = BossAttack.of("test_lost").windup(3).active(40).noAnimation()
                .onEnd((b, t, i) -> log.add("lost end " + (t == null ? "without target" : "with target")));
        h.runAfterDelay(2, () -> boss.forceAttack(shortOne, target));
        // It runs 11 ticks; its channel was given 200, but goes with the attack's end.
        h.runAfterDelay(2 + shortOne.duration() + 1, () -> {
            CoreTests.eq(h, List.of(), channels(h, boss), "the channel went with the normal end");
            boss.forceAttack(lost, target);
        });
        h.runAfterDelay(2 + shortOne.duration() + 6, () -> target.kill());
        h.runAfterDelay(2 + shortOne.duration() + 8, () -> {
            CoreTests.eq(h, List.of("end " + shortOne.duration() + " with target", "lost end without target"), log, "onEnd calls");
            h.assertTrue(boss.cooldownLeft(lost) > 0, "the cut attack's cooldown started");
            AiRuleTests.unpin(boss);
            target.discard();
            boss.discard();
            h.succeed();
        });
    }

    /**
     * A channel belongs to the attack running now. From a later() of that attack while it still runs it is made, and goes
     * with the attack's end; from a later() of an attack that has ended (another one runs), or between attacks, it is
     * refused: it would belong to a run that is over and never go.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = BATCH)
    public static void channelOnlyForTheRunningAttack(GameTestHelper h) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 11));
        Pig target = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 5.5));
        target.setNoAi(true);
        pinned(h, boss, target);
        List<String> log = new ArrayList<>();
        BossAttack first = BossAttack.of("test_first_channel").windup(2).active(12).noAnimation()
                .onImpact((b, t, i) -> {
                    b.later(3, () -> log.add(tryChannel(b, "own")));
                    b.later(16, () -> log.add(tryChannel(b, "ended")));
                });
        BossAttack second = BossAttack.of("test_second_channel").windup(30).active(2).noAnimation();
        h.runAfterDelay(1, () -> log.add(tryChannel(boss, "idle")));
        // first: started on tick 2, its impact on tick 5, the own channel on tick 8, its end on tick 16; second from
        // tick 17; first's late callback on tick 21, while second runs.
        h.runAfterDelay(2, () -> boss.forceAttack(first, target));
        h.runAfterDelay(9, () -> CoreTests.eq(h, 1, channels(h, boss).size(), "the own attack's channel from its later()"));
        h.runAfterDelay(17, () -> {
            CoreTests.eq(h, List.of(), channels(h, boss), "that channel went with its attack");
            boss.forceAttack(second, target);
        });
        h.runAfterDelay(23, () -> {
            CoreTests.eq(h, List.of("idle refused", "own made", "ended refused"), log, "the channels asked for");
            CoreTests.eq(h, List.of(), channels(h, boss), "no channel left");
            AiRuleTests.unpin(boss);
            target.discard();
            boss.discard();
            h.succeed();
        });
    }

    /** Asks for a channel now: "made", or "refused" (null, or the development failure). */
    private static String tryChannel(CelestialBoss b, String what) {
        try {
            return what + (b.telegraphChannel(Telegraph.circle(b.floor(b.position()), 3), 100) == null ? " refused" : " made");
        } catch (IllegalStateException e) {
            return what + " refused";
        }
    }

    /**
     * A later() made inside a later() belongs to the attack of the outer one, also when the outer one runs after its
     * attack ended normally: another attack cut short meanwhile does not take it along.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = BATCH)
    public static void nestedLaterKeepsItsAttack(GameTestHelper h) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 11));
        Pig target = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 5.5));
        target.setNoAi(true);
        pinned(h, boss, target);
        List<String> log = new ArrayList<>();
        BossAttack first = BossAttack.of("test_first").windup(2).active(2).noAnimation()
                .onImpact((b, t, i) -> b.later(6, () -> {
                    log.add("outer");
                    b.later(8, () -> log.add("inner"));
                }));
        BossAttack second = BossAttack.of("test_second").windup(30).active(2).noAnimation();
        h.runAfterDelay(2, () -> boss.forceAttack(first, target));
        // first ends on tick 6; second starts on tick 7, the outer later runs on tick 11, second is cut on tick 12, and
        // the inner later (made on tick 11) comes on tick 19.
        h.runAfterDelay(7, () -> boss.forceAttack(second, target));
        h.runAfterDelay(12, boss::abortAttack);
        h.runAfterDelay(26, () -> {
            CoreTests.eq(h, List.of("outer", "inner"), log, "the delayed parts of the first attack");
            AiRuleTests.unpin(boss);
            target.discard();
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The body turns with the head while the boss acts ({@link CelestialBoss#tickHeadTurn}): mid-attack, a head turned 120
     * degrees draws the body along at {@link CelestialBoss#BODY_TURN} degrees a tick, so it neither snaps (a pop as an
     * attack starts) nor stays behind (it faces where the server faces three ticks later, faster than any scripted turn).
     * In the base state vanilla's body turn stays: the body follows only to within 75 degrees of the head. Both titans
     * stand without AI, so nothing turns them back (and the forced attack never ticks on: it stays mid-attack).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void bodyTurnsWithTheHeadWhileActing(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.moveTo(h.absoluteVec(new Vec3(8, 1, 2)));
        CelestialBoss acting = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(4, 2, 10));
        CelestialBoss resting = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(12, 2, 10));
        for (CelestialBoss b : List.of(acting, resting)) {
            b.skipIntro();
            b.setNoAi(true);
        }
        h.runAfterDelay(2, () -> {
            acting.forceAttack("slam", p);
            for (CelestialBoss b : List.of(acting, resting)) {
                b.yBodyRot = 0;
                b.setYHeadRot(120);
            }
        });
        float step = CelestialBoss.BODY_TURN;
        for (int k = 1; k <= 3; k++) {
            int ticks = k;
            h.runAfterDelay(2 + k, () -> {
                h.assertTrue(acting.isAttacking(), "still mid-attack");
                float lag = net.minecraft.util.Mth.wrapDegrees(acting.getYHeadRot() - acting.yBodyRot);
                float want = Math.max(0, 120 - step * ticks);
                h.assertTrue(Math.abs(lag - want) < 0.01f, "attacking, " + ticks + " ticks on: the body " + want + " degrees behind the head, was " + lag);
            });
        }
        h.runAfterDelay(4, () -> {
            float rest = net.minecraft.util.Mth.wrapDegrees(resting.getYHeadRot() - resting.yBodyRot);
            h.assertTrue(Math.abs(rest - 75) < 1, "at rest: vanilla's body turn, within 75 degrees of the head, was " + rest);
        });
        h.runAfterDelay(6, () -> {
            resting.discard();
            CoreTests.cleanUp(h, acting, p);
            h.succeed();
        });
    }

    /**
     * Fx displays carry the Fx tag; one read back from disk is dropped as it joins the level (the join is cancelled),
     * while a fresh one, or an untagged display from disk, joins as usual.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void fxDisplaysDoNotSurviveAReload(GameTestHelper h) {
        Display.BlockDisplay spike = Fx.spike(h.getLevel(), h.absoluteVec(new Vec3(4.5, 2, 4.5)), Blocks.PACKED_ICE.defaultBlockState(),
                0.6f, 2f, 0, 3, 400, false);
        h.assertTrue(spike.getTags().contains(Fx.TAG), "an Fx display carries the Fx tag");
        // The spike as a chunk would load it: its saved data in a new entity.
        Display.BlockDisplay loaded = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, h.getLevel());
        loaded.load(spike.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
        h.assertTrue(loaded.getTags().contains(Fx.TAG), "the tag is saved with it");
        h.assertTrue(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(loaded, h.getLevel(), true)).isCanceled(), "a saved Fx display is dropped");
        h.assertFalse(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(loaded, h.getLevel(), false)).isCanceled(), "a fresh one joins");
        Display.BlockDisplay plain = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, h.getLevel());
        h.assertFalse(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(plain, h.getLevel(), true)).isCanceled(), "an untagged display stays");
        spike.discard();
        h.succeed();
    }

    /**
     * The home teleport waits for a running attack, at most {@link CelestialBoss#HOME_WAIT_MAX} ticks: a boss far from
     * home in a long attack keeps attacking, then is pulled home with the attack cut short.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = BATCH)
    public static void homeTeleportWaitsForTheAttack(GameTestHelper h) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 8));
        Pig target = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 4.5));
        target.setNoAi(true);
        pinned(h, boss, target);
        BlockPos home = h.absolutePos(new BlockPos(8, 1, 8)).offset(CelestialBoss.HOME_LEASH + 2, 0, 0);
        BossAttack slow = BossAttack.of("test_slow").windup(150).active(2).noAnimation();
        Vec3[] at = {null};
        h.runAfterDelay(2, () -> {
            at[0] = boss.position();
            boss.forceAttack(slow, target);
            boss.setHome(home); // far away now, with the attack running
        });
        h.runAfterDelay(2 + CelestialBoss.HOME_WAIT_MAX - 10, () -> {
            h.assertTrue(boss.currentAttack() == slow, "the attack still runs");
            // Horizontally: a boss in the test floor settles into it over its first ticks.
            h.assertTrue(boss.position().subtract(at[0]).horizontalDistance() < 0.5, "not pulled home mid-attack");
        });
        h.runAfterDelay(2 + CelestialBoss.HOME_WAIT_MAX + 5, () -> {
            h.assertTrue(boss.currentAttack() == null, "the attack was cut for the home teleport");
            double d = Math.hypot(boss.getX() - (home.getX() + 0.5), boss.getZ() - (home.getZ() + 0.5));
            h.assertTrue(d < 1, "pulled home after the longest wait, " + d + " from home");
            AiRuleTests.unpin(boss);
            target.discard();
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The unreachable teleport counts only time between attacks: a target out of reach through a long attack (longer than
     * the 160 ticks it takes) gets no teleport when the attack ends, in the opening that follows.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = BATCH)
    public static void unreachableCountsOnlyBetweenAttacks(GameTestHelper h) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 13));
        Pig target = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 2.5)); // 11 blocks: out of reach of a boss in the floor
        target.setNoAi(true);
        pinned(h, boss, target);
        BossAttack slow = BossAttack.of("test_slow").windup(180).active(2).recovery(10).noAnimation();
        Vec3[] at = {null};
        h.runAfterDelay(2, () -> {
            at[0] = boss.position();
            boss.forceAttack(slow, target);
        });
        h.runAfterDelay(2 + slow.duration() + 20, () -> {
            h.assertTrue(boss.currentAttack() == null, "the attack is over");
            h.assertTrue(boss.position().subtract(at[0]).horizontalDistance() < 0.5, "no teleport in the opening after it");
            AiRuleTests.unpin(boss);
            target.discard();
            boss.discard();
            h.succeed();
        });
    }
}
