package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.Fx;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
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
 * on every end path (with a lost target too), a persisting zone move outlives its target, a later() inside a later()
 * keeps its attack, Fx displays never survive a reload, and the anti-cheese teleports never cut into an attack.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BossLifecycleTests {
    private BossLifecycleTests() {}

    private static final String BATCH = "boss_lifecycle";
    /** The zone tests with a survival player: in a batch of their own, as one near other tests' bosses changes what they count. */
    private static final String PERSIST_BATCH = "boss_persist";
    /** That batch's survival players, removed after it even when a failed test never reached its clean-up. */
    private static final List<ServerPlayer> PERSIST_PLAYERS = new ArrayList<>();

    @AfterBatch(batch = PERSIST_BATCH)
    public static void removePersistPlayers(ServerLevel level) {
        for (ServerPlayer p : PERSIST_PLAYERS) {
            if (!p.isRemoved()) level.getServer().getPlayerList().remove(p);
        }
        PERSIST_PLAYERS.clear();
    }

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
            b.hurt(b.damageSources().playerAttack(hitter), (float) (0.09 * b.effectiveMaxHealth()));
            b.addPoise(CelestialBoss.POISE_SHARE); // staggers on its next tick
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
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = BATCH)
    public static void onEndRunsOnEveryPath(GameTestHelper h) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 11));
        BossClock clock = BossClock.of(h, boss);
        Pig target = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 5.5));
        target.setNoAi(true);
        pinned(h, boss, target);
        List<String> log = new ArrayList<>();
        BossAttack shortOne = BossAttack.of("test_short_channel").windup(3).active(5).recovery(3).noAnimation()
                .onImpact((b, t, i) -> b.telegraphChannel(Telegraph.circle(b.floor(b.position()), 3), 200))
                .onEnd((b, t, i) -> log.add("end " + i + (t == null ? " without target" : " with target")));
        BossAttack lost = BossAttack.of("test_lost").windup(3).active(40).noAnimation()
                .onEnd((b, t, i) -> log.add("lost end " + (t == null ? "without target" : "with target")));
        clock.at(2, () -> boss.forceAttack(shortOne, target));
        // It runs 11 ticks; its channel was given 200, but goes with the attack's end.
        clock.at(2 + shortOne.duration() + 1, () -> {
            CoreTests.eq(h, List.of(), channels(h, boss), "the channel went with the normal end");
            boss.forceAttack(lost, target);
        });
        clock.at(2 + shortOne.duration() + 6, () -> target.kill());
        clock.at(2 + shortOne.duration() + 8, () -> {
            CoreTests.eq(h, List.of("end " + shortOne.duration() + " with target", "lost end without target"), log, "onEnd calls");
            h.assertTrue(boss.cooldownLeft(lost) > 0, "the cut attack's cooldown started");
            AiRuleTests.unpin(boss);
            target.discard();
            boss.discard();
            h.succeed();
        });
    }

    /**
     * A zone move whose target dies mid-attack, with a second (survival) player standing in its channel. One that
     * {@link BossAttack#persists()} runs to its normal end: its channel stays, it goes on hitting the second player, its
     * onTick sees no target, onEnd runs once at the end without one, and nothing new starts without a target. One that
     * does not ends at once, as a targeted move does, and hits no one after the death.
     */
    private static void targetDiesMidZone(GameTestHelper h, boolean persists) {
        h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true); // peaceful cancels hits on players
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 11));
        Pig first = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 7.5));
        first.setNoAi(true);
        ServerPlayer second = Bosses2Tests.survivalPlayer(h, new Vec3(11.5, 2, 9.5));
        PERSIST_PLAYERS.add(second);
        pinned(h, boss, first);
        h.onEachTick(() -> {
            // Kept alive and open to every hit, so each one the zone deals lands.
            second.setHealth(second.getMaxHealth());
            second.invulnerableTime = 0;
            second.setTicksFrozen(0);
            second.removeAllEffects();
        });
        Telegraph[] area = {null};
        int[] hitsBefore = {0}, hitsAfter = {0};
        boolean[] sawNoTarget = {false};
        List<String> ends = new ArrayList<>();
        BossAttack zone = BossAttack.of(persists ? "test_storm" : "test_storm_targeted").windup(4).active(40).recovery(4).noAnimation()
                .onImpact((b, t, i) -> {
                    area[0] = Telegraph.circle(b.floor(b.position()), 6);
                    b.telegraphChannel(area[0], b.currentAttack().activeTicks());
                })
                .onTick((b, t, i) -> {
                    if (b.currentWindow() != BossAttack.Window.ACTIVE) return;
                    if (t == null) sawNoTarget[0] = true;
                    if ((i - b.currentAttack().impactTick()) % 4 != 0) return;
                    for (LivingEntity e : b.enemiesIn(area[0])) {
                        if (e == second && b.strike(e, 1)) {
                            if (first.isAlive()) hitsBefore[0]++;
                            else hitsAfter[0]++;
                        }
                    }
                })
                .onEnd((b, t, i) -> ends.add(i + (t == null ? " without target" : " with target")));
        if (persists) zone.persists();
        h.assertTrue(zone.isPersistent() == persists, "the flag reads back");
        h.assertFalse(BossAttack.of("test_plain").isPersistent(), "attacks do not persist by default");
        // The second player cannot be hurt for its first 60 ticks: the attack comes after that.
        int start = 65, kill = start + 12;
        h.runAfterDelay(start, () -> boss.forceAttack(zone, first));
        h.runAfterDelay(kill, () -> {
            CoreTests.eq(h, 1, channels(h, boss).size(), "the channel shows before the target dies");
            h.assertTrue(hitsBefore[0] > 0, "the zone hits the second player while the target lives");
            first.kill();
            // Something the boss could start at once, if anything started without a target.
            for (BossAttack a : boss.moveset()) boss.setCooldown(a, 0);
        });
        if (persists) {
            h.runAfterDelay(kill + 20, () -> {
                h.assertTrue(boss.currentAttack() == zone, "the persisting attack still runs after its target died");
                CoreTests.eq(h, 1, channels(h, boss).size(), "its channel stays");
                h.assertTrue(sawNoTarget[0], "its onTick gets no target once the target is dead");
                h.assertTrue(hitsAfter[0] > 0, "it still hits the second player in its zone");
                CoreTests.eq(h, List.of(), ends, "no end yet");
            });
            h.runAfterDelay(start + zone.duration() + 4, () -> {
                CoreTests.eq(h, List.of(zone.duration() + " without target"), ends, "it ran to its normal end, without a target");
                CoreTests.eq(h, List.of(), channels(h, boss), "its channel went with its end");
                h.assertTrue(boss.currentAttack() == null, "nothing new starts without a target");
                h.assertTrue(boss.cooldownLeft(zone) > 0, "its cooldown started");
                AiRuleTests.unpin(boss);
                first.discard();
                CoreTests.cleanUp(h, boss, second);
                h.succeed();
            });
        } else {
            h.runAfterDelay(kill + 2, () -> {
                h.assertTrue(boss.currentAttack() == null, "a targeted attack ends with its target");
                CoreTests.eq(h, List.of(), channels(h, boss), "its channel went at once");
                h.assertTrue(ends.size() == 1 && ends.get(0).endsWith(" without target"), "onEnd ran once, without a target: " + ends);
            });
            h.runAfterDelay(kill + 20, () -> {
                CoreTests.eq(h, 0, hitsAfter[0], "hits on the second player after the target died");
                h.assertTrue(boss.currentAttack() == null, "nothing new starts without a target");
                AiRuleTests.unpin(boss);
                first.discard();
                CoreTests.cleanUp(h, boss, second);
                h.succeed();
            });
        }
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = PERSIST_BATCH)
    public static void persistingZoneOutlivesItsTarget(GameTestHelper h) {
        targetDiesMidZone(h, true);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = PERSIST_BATCH)
    public static void targetedZoneEndsWithItsTarget(GameTestHelper h) {
        targetDiesMidZone(h, false);
    }

    /**
     * One early end of a persisting attack that has already lost its target (it died, the attack ran on): {@code end}
     * on the tick given still ends it, its channel goes one tick later, and its onEnd has run once.
     */
    private static void persistingEnds(GameTestHelper h, String what, BiConsumer<CelestialBoss, Pig> end) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 11));
        Pig target = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 5.5));
        target.setNoAi(true);
        pinned(h, boss, target);
        int[] ends = {0};
        BossAttack channel = BossAttack.of("test_persisting_channel").windup(4).active(60).recovery(4).noAnimation().persists()
                .onImpact((b, t, i) -> b.telegraphChannel(Telegraph.circle(b.floor(b.position()), 4), 60))
                .onEnd((b, t, i) -> ends[0]++);
        h.runAfterDelay(2, () -> boss.forceAttack(channel, target));
        h.runAfterDelay(10, () -> target.kill());
        h.runAfterDelay(14, () -> {
            h.assertTrue(boss.currentAttack() == channel, what + ": the attack runs on without its target");
            CoreTests.eq(h, 1, channels(h, boss).size(), what + ": its channel shows");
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
    public static void persistingAttackEndsWithAStagger(GameTestHelper h) {
        persistingEnds(h, "staggered", (b, t) -> {
            b.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
            b.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
            ServerPlayer hitter = h.makeMockServerPlayerInLevel();
            b.invulnerableTime = 0;
            b.hurt(b.damageSources().playerAttack(hitter), (float) (0.09 * b.effectiveMaxHealth()));
            b.addPoise(CelestialBoss.POISE_SHARE); // staggers on its next tick
            h.getLevel().getServer().getPlayerList().remove(hitter);
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void persistingAttackEndsWithAStageChange(GameTestHelper h) {
        persistingEnds(h, "stage change", (b, t) -> b.setHealth(b.getMaxHealth() * 0.6f));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void persistingAttackEndsWithTheBossesDeath(GameTestHelper h) {
        persistingEnds(h, "death", (b, t) -> b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE));
    }

    /**
     * A combo never starts its next link without a target: a persisting link whose target died runs to its end, then
     * the combo ends there, its cooldown starts, and the next link never starts.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = BATCH)
    public static void comboEndsAfterAPersistingLinkWithoutTarget(GameTestHelper h) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 11));
        Pig target = h.spawn(EntityType.PIG, new Vec3(8.5, 2, 5.5));
        target.setNoAi(true);
        pinned(h, boss, target);
        List<String> log = new ArrayList<>();
        BossAttack storm = BossAttack.of("test_storm_link").windup(3).active(14).recovery(2).noAnimation().persists()
                .onEnd((b, t, i) -> log.add("storm end " + i + (t == null ? " without target" : " with target")));
        BossAttack next = BossAttack.of("test_next_link").windup(3).active(3).noAnimation()
                .onStart((b, t, i) -> log.add("next start"));
        BossCombo combo = BossCombo.ofAttacks("test_storm_combo", storm, next);
        h.runAfterDelay(2, () -> boss.forceCombo(combo, target));
        h.runAfterDelay(8, () -> target.kill());
        h.runAfterDelay(12, () -> {
            h.assertTrue(boss.currentAttack() == storm, "the persisting link runs on without its target");
            h.assertTrue(boss.currentCombo() == combo, "within its combo");
        });
        h.runAfterDelay(2 + storm.duration() + 4, () -> {
            CoreTests.eq(h, List.of("storm end " + storm.duration() + " without target"), log, "the link ran to its end; no next link");
            h.assertTrue(boss.currentAttack() == null, "no attack runs");
            h.assertTrue(boss.currentCombo() == null, "the combo ended with the link");
            h.assertTrue(boss.cooldownLeft(combo) > 0, "the combo's cooldown started");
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
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = BATCH)
    public static void channelOnlyForTheRunningAttack(GameTestHelper h) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 11));
        BossClock clock = BossClock.of(h, boss);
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
        clock.at(1, () -> log.add(tryChannel(boss, "idle")));
        // first: started on tick 2, its impact on tick 5, the own channel on tick 8, its end on tick 16; second from
        // tick 17; first's late callback on tick 21, while second runs.
        clock.at(2, () -> boss.forceAttack(first, target));
        clock.at(9, () -> CoreTests.eq(h, 1, channels(h, boss).size(), "the own attack's channel from its later()"));
        clock.at(17, () -> {
            CoreTests.eq(h, List.of(), channels(h, boss), "that channel went with its attack");
            boss.forceAttack(second, target);
        });
        clock.at(23, () -> {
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
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = BATCH)
    public static void nestedLaterKeepsItsAttack(GameTestHelper h) {
        CelestialBoss boss = titan(h, new BlockPos(8, 1, 11));
        BossClock clock = BossClock.of(h, boss);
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
        clock.at(2, () -> boss.forceAttack(first, target));
        // first ends on tick 6; second starts on tick 7, the outer later runs on tick 11, second is cut on tick 12, and
        // the inner later (made on tick 11) comes on tick 19.
        clock.at(7, () -> boss.forceAttack(second, target));
        clock.at(12, boss::abortAttack);
        clock.at(26, () -> {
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
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void bodyTurnsWithTheHeadWhileActing(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.moveTo(h.absoluteVec(new Vec3(8, 1, 2)));
        CelestialBoss acting = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(4, 2, 10));
        CelestialBoss resting = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(12, 2, 10));
        for (CelestialBoss b : List.of(acting, resting)) {
            b.skipIntro();
            b.setNoAi(true);
        }
        BossClock clock = new BossClock(h, () -> acting.tickCount <= resting.tickCount ? acting : resting);
        clock.at(2, () -> {
            acting.forceAttack("slam", p);
            for (CelestialBoss b : List.of(acting, resting)) {
                b.yBodyRot = 0;
                b.setYHeadRot(120);
            }
        });
        float step = CelestialBoss.BODY_TURN;
        for (int k = 1; k <= 3; k++) {
            int ticks = k;
            clock.at(2 + k, () -> {
                h.assertTrue(acting.isAttacking(), "still mid-attack");
                float lag = net.minecraft.util.Mth.wrapDegrees(acting.getYHeadRot() - acting.yBodyRot);
                float want = Math.max(0, 120 - step * ticks);
                h.assertTrue(Math.abs(lag - want) < 0.01f, "attacking, " + ticks + " ticks on: the body " + want + " degrees behind the head, was " + lag);
            });
        }
        clock.at(4, () -> {
            float rest = net.minecraft.util.Mth.wrapDegrees(resting.getYHeadRot() - resting.yBodyRot);
            h.assertTrue(Math.abs(rest - 75) < 1, "at rest: vanilla's body turn, within 75 degrees of the head, was " + rest);
        });
        clock.at(6, () -> {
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
        // Home is 50 blocks off the floor: its chunk is held loaded for the test, or the teleport would carry the boss into
        // a chunk that is not loaded, where it is unloaded and saved at once (past the discard below: a leftover for a
        // later run; FailedTestCleanup.dropLeftovers).
        net.minecraft.world.level.ChunkPos homeChunk = new net.minecraft.world.level.ChunkPos(home);
        boolean forced = h.getLevel().getForcedChunks().contains(homeChunk.toLong());
        h.getLevel().setChunkForced(homeChunk.x, homeChunk.z, true);
        FailedTestCleanup.holdGround(h, new net.minecraft.world.phys.AABB(home).inflate(8)); // its ground too while it runs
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
            CoreTests.eq(h, 1, boss.blinkCount(), "the home teleport was announced as a blink (its clients snap it)");
            AiRuleTests.unpin(boss);
            target.discard();
            boss.discard();
            if (!forced) h.getLevel().setChunkForced(homeChunk.x, homeChunk.z, false);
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
