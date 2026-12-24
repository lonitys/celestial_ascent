package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.Fx;
import com.celestialascent.core.ModConfig;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The Frost Titan, the pilot boss of the overhaul: every attack runs to its end on a real titan and lands on a survival
 * player inside its zone, holding still through its recovery; the combo; the order of an attack's callbacks; the grasp,
 * the volley, the walls, shatter, the frozen ground and its stand-in without arena edits; the hiding answer; and a real
 * fight whose arena is restored.
 *
 * <p>The titan stands in the test floor (stone at y 1), so it cannot walk; players stand on it at y 2. Each titan's only
 * target is its test's player ({@link AiRuleTests#pin}), since tests of a batch run side by side. Survival test players
 * cannot be hurt for their first 60 ticks, so attacks start at {@link #START}. Tests whose arena edits or zones reach
 * past the 16x16 floor have a batch of their own.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FrostTitanTests {
    private FrostTitanTests() {}

    private static final String ATTACKS = "frost_attacks", MECHANICS = "frost_mechanics";
    /** First tick a survival test player can be hurt, with a margin. */
    private static final int START = 65;
    /** Where the titan stands for most tests: in the floor (it cannot walk there), and on it (it can move, without AI). */
    private static final BlockPos TITAN_AT = new BlockPos(8, 1, 11), TITAN_ON = new BlockPos(8, 2, 11);

    // ------------------------------------------------------------------ helpers

    /** A Frost Titan in {@code phase} (loaded so, without a stage change: no transition, no freeze, no minions), no intro. */
    static FrostTitan titan(GameTestHelper h, BlockPos at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel the damage to players
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        boss.moveTo(pos.x, pos.y, pos.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    /** Pins the boss on the player and keeps it so each tick; the player stays alive and free of effects in between. */
    private static void target(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
    }

    /** Puts the titan's own attacks on a long cooldown (anti-air stays free), so only what a test forces runs. */
    private static void idle(CelestialBoss boss) {
        AiRuleTests.idle(boss);
    }

    /**
     * Damage the boss deals to a player, summed: the player is healed back to full every tick, and what it lost to the
     * boss (the source of its last damage) is added up.
     */
    private static float[] tracker(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        return tracker(h, () -> boss, p);
    }

    /** {@link #tracker(GameTestHelper, CelestialBoss, ServerPlayer)} for whichever titan the supplier gives (a reloaded one). */
    private static float[] tracker(GameTestHelper h, java.util.function.Supplier<? extends CelestialBoss> boss, ServerPlayer p) {
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss.get()) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        return dealt;
    }

    /**
     * {@link #target} for a titan that is reloaded during the test: the titan in {@code holder[0]} keeps its target every
     * tick. Registered at the start: a GameTest callback must never add tick callbacks of its own (onEachTick inside a
     * runAfterDelay changes the test's schedule while it is read, and crashes the server).
     */
    private static void target(GameTestHelper h, FrostTitan[] holder, ServerPlayer p) {
        AiRuleTests.pin(holder[0], p);
        holder[0].setTarget(p);
        h.onEachTick(() -> {
            if (holder[0].isAlive()) holder[0].setTarget(p);
        });
    }

    private static ServerPlayer flyer(GameTestHelper h, Vec3 relative) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, relative);
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        return p;
    }

    private static void done(GameTestHelper h, CelestialBoss boss, ServerPlayer... players) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        CoreTests.clearWeather(h.getLevel());
    }

    private static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    /** The block states of the floor and the three layers above it (helper y 1 to 4), by position. */
    private static Map<BlockPos, BlockState> snapshot(GameTestHelper h) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 1; y <= 4; y++) {
                    BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                    out.put(p, h.getLevel().getBlockState(p));
                }
            }
        }
        return out;
    }

    private static List<String> changes(GameTestHelper h, Map<BlockPos, BlockState> before) {
        List<String> out = new ArrayList<>();
        before.forEach((p, s) -> {
            BlockState now = h.getLevel().getBlockState(p);
            if (now != s && out.size() < 8) out.add(p + ": " + s + " -> " + now);
        });
        return out;
    }

    /**
     * Packed and blue ice in the test's area and 16 blocks around it, helper y -4 to 7 (past the floor the ground lies
     * lower): the glacier walls, and ice a test placed.
     */
    private static List<BlockPos> wallIce(GameTestHelper h) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = -16; x < 32; x++) {
            for (int z = -16; z < 32; z++) {
                for (int y = -4; y <= 7; y++) {
                    BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                    BlockState s = h.getLevel().getBlockState(p);
                    if (s.is(Blocks.PACKED_ICE) || s.is(Blocks.BLUE_ICE)) out.add(p);
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ every attack

    /**
     * Forces one attack (after {@code prelude}, if given: the attack that makes what it needs) on a titan in
     * {@code phase}, its target standing at {@code playerAt}, and runs it to its end: the titan is alive, a damaging
     * attack has hurt the player, and through its whole RECOVERY the titan held still, kept the attack as its current one
     * and dealt no ultimate damage. {@code after} adds checks at the end.
     */
    private static void attackRuns(GameTestHelper h, String id, int phase, Vec3 playerAt, boolean flying, String prelude,
                                   boolean damages, BiConsumer<FrostTitan, ServerPlayer> after) {
        ServerPlayer p = flying ? flyer(h, playerAt) : Bosses2Tests.survivalPlayer(h, playerAt);
        // On the floor, so attacks that move it can (frozen_grasp's skate); without AI until then, so it does not walk.
        FrostTitan boss = titan(h, TITAN_ON, phase);
        boss.setNoAi(true);
        target(h, boss, p);
        idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack(id);
        h.assertTrue(a != null, "the titan has " + id);
        int start = START;
        if (prelude != null) {
            BossAttack before = boss.attack(prelude);
            h.runAfterDelay(START, () -> {
                boss.setNoAi(false);
                boss.forceAttack(before, p);
            });
            start = START + before.duration() + 3;
        }
        int from = start;
        List<String> problems = new ArrayList<>();
        Vec3[] still = {null};
        int[] recovery = {0};
        boolean[] running = {false};
        h.onEachTick(() -> {
            if (!running[0]) return;
            if (boss.currentAttack() != a) {
                if (recovery[0] > 0) running[0] = false; // over
                return;
            }
            if (!boss.inRecovery()) return;
            recovery[0]++;
            if (still[0] == null) still[0] = boss.position();
            else if (boss.position().distanceTo(still[0]) > 1e-4) problems.add("moved in its recovery at " + h.getTick() + ": " + boss.position());
            if (boss.dealingUltimate()) problems.add("ultimate damage in its recovery at " + h.getTick());
        });
        h.runAfterDelay(from, () -> {
            dealt[0] = 0;
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
            running[0] = true;
        });
        h.runAfterDelay(from + a.duration() + 4, () -> {
            h.assertTrue(boss.isAlive(), id + ": the titan survived its attack");
            h.assertTrue(boss.currentAttack() != a, id + " ended");
            CoreTests.eq(h, List.of(), problems, id + ": its recovery");
            h.assertTrue(recovery[0] >= a.recoveryTicks() - 1, id + ": recovery ticks seen " + recovery[0] + " of " + a.recoveryTicks());
            if (damages) h.assertTrue(dealt[0] > 0, id + " hurt the player inside its zone");
            if (after != null) after.accept(boss, p);
            done(h, boss, p);
            h.succeed();
        });
    }

    private static final Vec3 NEAR = new Vec3(8.5, 2, 8.5), MID = new Vec3(8.5, 2, 6.5), FAR = new Vec3(8.5, 2, 3.5);

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void slamRuns(GameTestHelper h) {
        attackRuns(h, "slam", 0, NEAR, false, null, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void slamTripleRuns(GameTestHelper h) {
        attackRuns(h, "slam_triple", 2, NEAR, false, null, true, (b, p) ->
                h.assertTrue(b.hasFrost(), "its last wave leaves frost spikes in stage 3"));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void iceSpikesRuns(GameTestHelper h) {
        attackRuns(h, "ice_spikes", 0, FAR, false, null, true, (b, p) ->
                h.assertFalse(b.hasFrost(), "before stage 3 the spikes sink: no frost"));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void frostBreathRuns(GameTestHelper h) {
        attackRuns(h, "frost_breath", 0, MID, false, null, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void frozenGraspRuns(GameTestHelper h) {
        attackRuns(h, "frozen_grasp", 0, FAR, false, null, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS, skyAccess = true)
    public static void icicleVolleyRuns(GameTestHelper h) {
        attackRuns(h, "icicle_volley", 0, new Vec3(8.5, 10, 4.5), true, null, true, (b, p) -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the volley grounded the flier");
            h.assertFalse(p.getAbilities().flying, "no longer flying");
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = ATTACKS)
    public static void blizzardRuns(GameTestHelper h) {
        attackRuns(h, "blizzard", 1, MID, false, null, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = ATTACKS)
    public static void avalancheRuns(GameTestHelper h) {
        attackRuns(h, "avalanche", 1, FAR, false, null, true, null);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = ATTACKS)
    public static void absoluteZeroRuns(GameTestHelper h) {
        attackRuns(h, "absolute_zero", 2, MID, false, null, true, (b, p) ->
                h.assertTrue(b.isStaggered(), "the completed ultimate exhausts the titan"));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = ATTACKS)
    public static void shatterRuns(GameTestHelper h) {
        // The stage-3 spike line toward the player is the frost it bursts.
        attackRuns(h, "shatter", 2, FAR, false, "ice_spikes", true, (b, p) ->
                h.assertFalse(b.hasFrost(), "everything burst"));
    }

    /** The titan's running effects of one kind. */
    private static List<com.celestialascent.core.Fx2.Handle> running(CelestialBoss boss, com.celestialascent.core.Fx2.Kind kind) {
        return boss.runningFx().stream().filter(f -> f.spec().kind() == kind && !FrostTitan.accent(f.spec())).toList();
    }

    /**
     * The intro's ice shell ({@link FrostTitan#onIntro}): as the intro starts the titan stands in its shell (a dome of
     * crystal ice, Fx 2.0, on a ring of frost); the shell bursts on {@link FrostTitan#shellBurst()} (the clip's burst,
     * {@link FrostTitan#INTRO_BURST}, plus the clip's lag behind the scene): the dome is gone and ice shards fly, none left
     * {@link FrostTitan#SHELL_FLIGHT} ticks later.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "frost_intro_shell")
    public static void introShellBurstsAndClears(GameTestHelper h) {
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        CoreTests.eq(h, FrostTitan.INTRO_BURST + boss.clipLag(), boss.shellBurst(), "the burst: the clip's, shown its lag later");
        clock.at(3, () -> {
            CoreTests.eq(h, BossScene.INTRO, boss.scene(), "the intro runs");
            h.assertTrue(boss.introShell().running(), "the shell stands round the titan");
            CoreTests.eq(h, com.celestialascent.core.Fx2.Kind.DOME, boss.introShell().spec().kind(), "a dome");
            CoreTests.eq(h, com.celestialascent.core.Fx2.Material.ICE, boss.introShell().spec().material(), "of ice");
        });
        clock.at(boss.shellBurst() + 2, () -> {
            h.assertTrue(!boss.introShell().running(), "the shell burst");
            h.assertTrue(running(boss, com.celestialascent.core.Fx2.Kind.DEBRIS).stream().mapToInt(f -> com.celestialascent.core.Fx2Shapes
                    .debrisCount(f.spec())).sum() >= FrostTitan.SHELL_SHARDS, "its ice flies apart as shards");
        });
        clock.at(boss.shellBurst() + FrostTitan.SHELL_FLIGHT + 10, () -> {
            CoreTests.eq(h, 0, running(boss, com.celestialascent.core.Fx2.Kind.DEBRIS).size(), "shards left after their flight");
            boss.discard();
            h.succeed();
        });
    }

    /** A titan removed mid-intro takes its shell with it at once (removal ends its effects): nothing stands on. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "frost_intro_shell")
    public static void introShellGoesWithTheTitan(GameTestHelper h) {
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 8));
        BossClock clock = BossClock.of(h, boss);
        int burst = boss.shellBurst();
        com.celestialascent.core.Fx2.Handle[] shell = {null};
        clock.at(3, () -> {
            shell[0] = boss.introShell();
            h.assertTrue(shell[0].running(), "the shell stands round the titan");
            boss.discard();
            h.assertTrue(!shell[0].running(), "the shell ended once the titan is gone");
            CoreTests.eq(h, List.of(), boss.runningFx(), "effects left once the titan is gone");
        });
        clock.at(burst + 2, () -> {
            CoreTests.eq(h, List.of(), boss.runningFx(), "effects after its burst time (nothing bursts, nothing comes back)");
            h.succeed();
        });
    }

    /** glacier_wall runs too ({@link #glacierWallsRiseAndMelt} checks its walls); it hurts nobody by itself. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "frost_walls_run")
    public static void glacierWallRuns(GameTestHelper h) {
        attackRuns(h, "glacier_wall", 1, FAR, false, null, false, (b, p) ->
                h.assertTrue(b.arena().count() > 0 && b.hasFrost(), "its walls stand, as arena edits and frost"));
    }

    /** Every attack of the titan has a test above (a new attack without one fails here). */
    @GameTest(template = CoreTests.FLOOR)
    public static void everyAttackIsTested(GameTestHelper h) {
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        List<String> ids = boss.moveset().stream().map(a -> a.id).sorted().toList();
        CoreTests.eq(h, List.of("absolute_zero", "avalanche", "blizzard", "frost_breath", "frozen_grasp", "glacier_wall", "ice_spikes",
                "icicle_volley", "shatter", "slam", "slam_triple"), ids, "the Frost Titan's attacks");
        for (BossAttack a : boss.moveset()) {
            h.assertTrue(a.windupTicks() > 0 && a.recoveryTicks() > 0, a.id + " has a windup and a recovery (no legacy duration)");
        }
        h.assertTrue(boss.attack("slam").allowedIn(1) && !boss.attack("slam").allowedIn(2), "slam: stages 1 and 2 only");
        h.assertTrue(boss.attack("slam_triple").allowedIn(2) && !boss.attack("slam_triple").allowedIn(1), "slam_triple: stage 3 only");
        CoreTests.eq(h, "slam", boss.attack("slam_triple").baseId(), "slam_triple is slam's variant");
        h.assertTrue(boss.attack("frozen_grasp").isGapCloser(), "frozen_grasp is the gap closer");
        h.assertTrue(boss.attack("icicle_volley").isAntiAir(), "icicle_volley is the anti-air move");
        h.assertTrue(boss.attack("absolute_zero").isUltimate(), "absolute_zero is the ultimate");
        CoreTests.eq(h, Titans.FROST_SHARDLING.get(), boss.shownMinion(), "its minion");
        boss.discard();
        h.succeed();
    }

    // ------------------------------------------------------------------ combo and order

    /** glacial_shatter runs its chain in stage 3: slam_triple, ice_spikes, shatter; there is frost to burst, and it hurts. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 280, batch = MECHANICS)
    public static void comboRunsItsChain(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, NEAR);
        FrostTitan boss = titan(h, TITAN_AT, 2);
        target(h, boss, p);
        idle(boss);
        float[] dealt = tracker(h, boss, p);
        List<String> order = new ArrayList<>();
        boolean[] frostAtShatter = {false};
        float[] beforeShatter = {-1};
        h.onEachTick(() -> {
            BossAttack now = boss.currentAttack();
            if (now == null || (!order.isEmpty() && order.get(order.size() - 1).equals(now.id))) return;
            order.add(now.id);
            if (now.id.equals("shatter")) {
                frostAtShatter[0] = boss.hasFrost();
                beforeShatter[0] = dealt[0];
            }
        });
        h.runAfterDelay(START, () -> {
            boss.setTarget(p);
            boss.forceCombo("glacial_shatter", p);
        });
        int length = boss.attack("slam_triple").duration() + boss.attack("ice_spikes").duration() + boss.attack("shatter").duration();
        h.runAfterDelay(START + length + 4, () -> {
            CoreTests.eq(h, List.of("slam_triple", "ice_spikes", "shatter"), order, "the chain");
            h.assertTrue(frostAtShatter[0], "frost stood when shatter began");
            h.assertTrue(beforeShatter[0] >= 0 && dealt[0] > beforeShatter[0], "shatter hurt the player beside the frost");
            h.assertTrue(boss.currentCombo() == null && boss.cooldownLeft(boss.attack("shatter")) > 0, "the combo is over");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Through a real titan's loop, one log pins the order of an attack's callbacks: onStart, onTick through WINDUP, on the
     * impact tick onImpact before that tick's onTick, onTick through ACTIVE, nothing in RECOVERY, onEnd once.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = MECHANICS)
    public static void callbacksRunInOrder(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        FrostTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        idle(boss);
        List<String> log = new ArrayList<>();
        BossAttack a = BossAttack.of("test_order").windup(3).active(2).recovery(2).noAnimation()
                .onStart((b, t, i) -> log.add("start " + i))
                .onTick((b, t, i) -> log.add("tick " + i + " " + b.currentWindow()))
                .onImpact((b, t, i) -> log.add("impact " + i))
                .onEnd((b, t, i) -> log.add("end " + i));
        h.runAfterDelay(5, () -> boss.forceAttack(a, p));
        h.runAfterDelay(5 + a.duration() + 3, () -> {
            CoreTests.eq(h, List.of("start 0", "tick 0 WINDUP", "tick 1 WINDUP", "tick 2 WINDUP", "impact 3", "tick 3 ACTIVE",
                    "tick 4 ACTIVE", "end 7"), log, "the callbacks");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ frozen grasp

    /**
     * frozen_grasp on a player 8 blocks away: the titan skates up, grabs it (8 damage), holds it frozen in front of itself
     * for a second, then throws it back the way it came at a speed that carries it about 10 blocks (test players have
     * no physics, so the throw is read from its velocity; {@link #frozenGraspThrowsAPig} measures a real flight).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void frozenGraspHoldsAndThrows(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        FrostTitan boss = titan(h, TITAN_ON, 0);
        boss.setNoAi(true); // stands on the floor, so it can skate; no AI until then, so it does not walk
        target(h, boss, p);
        idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack grasp = boss.attack("frozen_grasp");
        Vec3[] titanAt = {null};
        h.runAfterDelay(START, () -> {
            titanAt[0] = boss.position();
            boss.setNoAi(false);
            boss.forceAttack(grasp, p);
        });
        int impact = START + 1 + grasp.impactTick();
        h.runAfterDelay(impact + FrostTitan.GRASP_HOLD / 2, () -> {
            h.assertTrue(dealt[0] >= 7, "the grasp hurt the player, " + dealt[0]);
            double moved = boss.position().subtract(titanAt[0]).horizontalDistance();
            h.assertTrue(moved > 4 && moved < 7, "the titan skated up to the player, " + moved + " blocks");
            h.assertTrue(p.isFullyFrozen(), "the player is frozen solid in its grip, " + p.getTicksFrozen());
            h.assertTrue(p.distanceTo(boss) < 3.5, "held in front of the titan, " + p.distanceTo(boss) + " away");
            // In its hand (FrostTitan.GRASP_GRIP, where the clip holds the fist): its chest at the grip. The titan turns
            // about 9 degrees a tick, so the side to side position is checked by distance, the height exactly.
            Vec3 pin = boss.graspPin(p);
            h.assertTrue(Math.abs(p.getY() - pin.y) < 0.05, "held at the hand's height, " + p.getY() + " for " + pin.y);
            double want = pin.subtract(boss.position()).horizontalDistance(), got = p.position().subtract(boss.position()).horizontalDistance();
            h.assertTrue(Math.abs(want - got) < 0.1, "held at the hand's reach, " + got + " blocks out for " + want);
        });
        h.runAfterDelay(impact + FrostTitan.GRASP_HOLD + 2, () -> {
            Vec3 v = p.getDeltaMovement();
            double flat = v.horizontalDistance();
            h.assertTrue(flat > 1 && v.y > 0.3, "thrown, velocity " + v);
            h.assertTrue(v.z > 0.9 * flat, "back the way the titan came (south), velocity " + v);
            double flight = flightDistance(flat, v.y, 1.0);
            h.assertTrue(Math.abs(flight - FrostTitan.GRASP_THROW) < 2, "a throw of about 10 blocks, " + flight);
            done(h, boss, p);
            h.succeed();
        });
    }

    /** How far a living thing thrown at {@code flat} and {@code up} blocks per tick flies before it lands {@code height} lower, plus its slide. */
    private static double flightDistance(double flat, double up, double height) {
        double y = height, vy = up, x = 0, vx = flat;
        for (int t = 0; t < 200 && y > 0; t++) {
            x += vx;
            y += vy;
            vx *= 0.91;
            vy = (vy - 0.08) * 0.98;
        }
        return x + vx * 0.91 / (1 - 0.546); // the slide on the ground after it lands
    }

    /** A pig the titan grasps (no player in reach) is held, then really flies about 10 blocks before it lands. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "frost_grasp_pig")
    public static void frozenGraspThrowsAPig(GameTestHelper h) {
        // Along the floor's diagonal: the titan skates north-west to the pig, turns and throws it back south-east.
        FrostTitan boss = titan(h, new BlockPos(6, 2, 6), 0);
        boss.setNoAi(true);
        // Without a will of its own: a pig's random stroll (about one run in two) can carry it out of the grasp's zone
        // during the windup, and the grasp rightly grabs nothing. Its AI stays on, so it still falls and flies.
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(1.5, 2, 1.5));
        Vec3 pigAt = pig.position();
        AiRuleTests.pin(boss, pig);
        h.onEachTick(() -> {
            if (boss.isAlive() && pig.isAlive()) boss.setTarget(pig);
        });
        idle(boss);
        BossAttack grasp = boss.attack("frozen_grasp");
        int impact = START + 1 + grasp.impactTick();
        Vec3[] release = {null}, landed = {null};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(grasp, pig);
        });
        h.runAfterDelay(impact - 1, () -> h.assertTrue(pig.position().distanceTo(pigAt) < 0.01,
                "the pig still stands where it was put as the windup ends, " + pig.position().subtract(pigAt)));
        h.runAfterDelay(impact + 5, () -> {
            h.assertTrue(pig.isFullyFrozen(), "the pig is frozen in its grip");
            h.assertTrue(pig.distanceTo(boss) < 3.5, "held in front of the titan");
        });
        h.runAfterDelay(impact + FrostTitan.GRASP_HOLD - 1, () -> release[0] = pig.position());
        h.onEachTick(() -> {
            if (release[0] != null && landed[0] == null && h.getTick() > impact + FrostTitan.GRASP_HOLD + 3 && pig.onGround()) {
                landed[0] = pig.position();
            }
        });
        h.runAfterDelay(impact + FrostTitan.GRASP_HOLD + 40, () -> {
            h.assertTrue(landed[0] != null, "the pig landed");
            double d = landed[0].subtract(release[0]).horizontalDistance();
            h.assertTrue(d > 7 && d < 13, "it flew about 10 blocks, " + d);
            AiRuleTests.unpin(boss);
            pig.discard();
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The grasp's throw never carries its victim over the void: the titan skates north to a pig, turns and throws it back
     * south, where the floor ends 2 blocks behind where the titan started (a hole down through the world beyond). The
     * full throw (about 10 blocks) would land in the hole; it comes shorter and the pig lands on the floor, still thrown.
     * In a batch of its own: the hole reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "frost_grasp_void")
    public static void frozenGraspNeverThrowsOverTheVoid(GameTestHelper h) {
        Map<BlockPos, BlockState> before = new HashMap<>();
        int bottom = h.getLevel().getMinBuildHeight() - h.absolutePos(BlockPos.ZERO).getY();
        for (int x = 2; x <= 14; x++) {
            for (int z = 13; z <= 26; z++) {
                for (int y = 2; y >= bottom; y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    before.put(pos, h.getBlockState(pos));
                    h.setBlock(pos, Blocks.AIR);
                }
            }
        }
        FrostTitan boss = titan(h, TITAN_ON, 0);
        boss.setNoAi(true);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, FAR);
        AiRuleTests.pin(boss, pig);
        idle(boss);
        BossAttack grasp = boss.attack("frozen_grasp");
        int impact = START + 1 + grasp.impactTick(), deadline = impact + FrostTitan.GRASP_HOLD + 60;
        Vec3[] release = {null}, landed = {null};
        double floorTop = h.absoluteVec(FAR).y;
        boolean[] fell = {false}, done = {false};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(grasp, pig);
        });
        h.runAfterDelay(impact + FrostTitan.GRASP_HOLD - 1, () -> release[0] = pig.position());
        h.onEachTick(() -> {
            if (done[0]) return;
            if (boss.isAlive() && pig.isAlive()) boss.setTarget(pig);
            if (pig.getY() < floorTop - 0.5) fell[0] = true;
            if (release[0] != null && landed[0] == null && h.getTick() > impact + FrostTitan.GRASP_HOLD + 3 && pig.onGround()) {
                landed[0] = pig.position();
            }
            if (landed[0] == null && !fell[0] && h.getTick() < deadline) return;
            done[0] = true;
            try {
                h.assertTrue(release[0] != null, "the pig was grasped and thrown");
                h.assertFalse(fell[0], "the pig never fell below the floor");
                h.assertTrue(landed[0] != null, "the pig landed");
                Vec3 rel = h.relativeVec(landed[0]);
                h.assertTrue(rel.z < 13, "on the floor, short of the hole, at " + rel);
                double d = landed[0].subtract(release[0]).horizontalDistance();
                h.assertTrue(d > 1.5, "still thrown, " + d + " blocks");
            } finally {
                AiRuleTests.unpin(boss);
                pig.discard();
                boss.discard();
                before.forEach(h::setBlock);
            }
            h.succeed();
        });
    }

    /** The ranged rule: arrows from 16 blocks away bring frozen_grasp, the titan's gap closer, not the ward. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = MECHANICS)
    public static void rangedCheeseBringsTheGrasp(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 2.5));
        FrostTitan boss = titan(h, new BlockPos(13, 1, 13), 0);
        target(h, boss, p);
        idle(boss);
        boss.setCooldown(boss.attack("frozen_grasp"), 0);
        boolean[] grasped = {false};
        h.onEachTick(() -> {
            if (boss.currentAttack() == boss.attack("frozen_grasp")) grasped[0] = true;
        });
        for (int i = 0; i < 5; i++) {
            h.runAfterDelay(START + i, () -> {
                net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(boss.level(), p,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
                boss.invulnerableTime = 0;
                boss.hurt(boss.damageSources().arrow(arrow, p), 2f);
            });
        }
        h.runAfterDelay(START + 30, () -> {
            h.assertTrue(grasped[0], "the titan answered with frozen_grasp");
            h.assertFalse(boss.isWarded(), "no ward when the grasp could answer");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The flying rule: a flier 8 blocks up is grounded by the titan's own icicle volley, not by the framework's pulse. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS, skyAccess = true)
    public static void flierMeetsTheVolley(GameTestHelper h) {
        ServerPlayer p = flyer(h, new Vec3(8.5, 10, 4.5));
        FrostTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        idle(boss);
        List<String> used = new ArrayList<>();
        h.onEachTick(() -> {
            BossAttack a = boss.currentAttack();
            if (a != null && (used.isEmpty() || !used.get(used.size() - 1).equals(a.id))) used.add(a.id);
            p.setHealth(p.getMaxHealth());
        });
        h.succeedWhen(() -> {
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "grounded");
            CoreTests.eq(h, List.of("icicle_volley"), used, "the titan's answer");
            done(h, boss, p);
        });
    }

    /**
     * frost_breath's cone is a channel: when its target dies mid-breath (the attack ends with its target lost), the cone is
     * gone within one tick, not left standing for the rest of the breath.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void breathConeGoesWithItsTarget(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        FrostTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        idle(boss);
        BossAttack breath = boss.attack("frost_breath");
        int impact = START + 1 + breath.impactTick();
        h.runAfterDelay(START, () -> boss.forceAttack(breath, p));
        h.runAfterDelay(impact + 10, () -> {
            CoreTests.eq(h, 1, zones(h, boss, Telegraph.Shape.CONE).size(), "the breath's cone mid-breath");
            p.kill();
        });
        h.runAfterDelay(impact + 11, () -> {
            CoreTests.eq(h, List.of(), zones(h, boss, Telegraph.Shape.CONE), "the cone, one tick after its target died");
            h.assertTrue(boss.currentAttack() == null, "the breath ended");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The grasp cut short mid-hold (by {@code cut}): the victim is let go, not thrown: no one in its grip, and no throw
     * when the hold would have ended.
     */
    private static void graspCut(GameTestHelper h, String what, BiConsumer<FrostTitan, ServerPlayer> cut) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        FrostTitan boss = titan(h, TITAN_ON, 0);
        boss.setNoAi(true);
        boss.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
        boss.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        target(h, boss, p);
        idle(boss);
        BossAttack grasp = boss.attack("frozen_grasp");
        int impact = START + 1 + grasp.impactTick();
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(grasp, p);
        });
        h.runAfterDelay(impact + 5, () -> {
            h.assertTrue(boss.graspHeld() == p, what + ": the player is held");
            cut.accept(boss, p);
        });
        // Test players have no physics: their velocity stays as it was set. A throw would set it anew.
        Vec3[] afterCut = {null};
        h.runAfterDelay(impact + 7, () -> {
            h.assertTrue(boss.graspHeld() == null, what + ": let go");
            h.assertTrue(boss.isAlive(), what + ": the titan lives");
            afterCut[0] = p.getDeltaMovement();
        });
        h.runAfterDelay(impact + FrostTitan.GRASP_HOLD + 3, () -> {
            if (p.isAlive() && !p.isRemoved()) {
                h.assertTrue(p.getDeltaMovement().distanceTo(afterCut[0]) < 1e-6,
                        what + ": not thrown, velocity " + p.getDeltaMovement() + " (after the cut " + afterCut[0] + ")");
            }
            h.assertTrue(boss.currentAttack() != grasp || what.startsWith("victim"), what + ": the grasp ended");
            done(h, boss, p);
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void graspLetsGoWhenStaggered(GameTestHelper h) {
        graspCut(h, "stagger", (b, p) -> {
            ServerPlayer hitter = h.makeMockServerPlayerInLevel();
            b.invulnerableTime = 0;
            b.hurt(b.damageSources().playerAttack(hitter), (float) (0.09 * b.effectiveMaxHealth()));
            b.addPoise(CelestialBoss.POISE_SHARE); // staggers on its next tick
            h.getLevel().getServer().getPlayerList().remove(hitter);
        });
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void graspLetsGoAtAStageChange(GameTestHelper h) {
        graspCut(h, "stage change", (b, p) -> b.setHealth(b.getMaxHealth() * 0.6f));
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void graspVictimDiesMidHold(GameTestHelper h) {
        graspCut(h, "victim died", (b, p) -> p.kill());
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void graspVictimLeavesMidHold(GameTestHelper h) {
        graspCut(h, "victim left", (b, p) -> h.getLevel().getServer().getPlayerList().remove(p));
    }

    // ------------------------------------------------------------------ glacier walls and shatter

    /**
     * The titan saved and loaded again, as a chunk unload and load would do: a new entity with the same UUID and saved
     * data, its in-memory state (cooldowns, spikes, hazards) gone. It is pinned on {@code target} and idle like the old one;
     * keep it in the holder given to {@link #target(GameTestHelper, FrostTitan[], ServerPlayer)}. Adds no tick callbacks.
     */
    private static FrostTitan reload(GameTestHelper h, FrostTitan boss, ServerPlayer target) {
        CompoundTag saved = boss.saveWithoutId(new CompoundTag());
        AiRuleTests.unpin(boss);
        boss.setRemoved(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK); // remove() is not called
        FrostTitan back = Titans.FROST_TITAN.get().create(h.getLevel());
        back.load(saved);
        h.getLevel().addFreshEntity(back);
        AiRuleTests.pin(back, target);
        back.setTarget(target);
        idle(back);
        return back;
    }

    /**
     * glacier_wall over frozen ground, through a reload. The titan changes stage on a grass floor (its freeze lays snow on
     * the grass), then raises three walls of titan ice as timed arena edits tagged frost (thick: no corner gaps; none where
     * a creature stands). Halfway through, the titan is saved and loaded again (a new entity, the same boss): it still
     * finds its walls by their tag, and they still melt on time, after {@link FrostTitan#WALL_TICKS}, back to the snow
     * under them, not to the grass. When the titan goes, the grass is back. In a batch of its own: the walls reach past
     * the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 880, batch = "frost_walls")
    public static void glacierWallsRiseAndMelt(GameTestHelper h) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.GRASS_BLOCK);
        }
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        FrostTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 0)};
        target(h, boss, p);
        idle(boss[0]);
        BossAttack wall = boss[0].attack("glacier_wall");
        int wallAt = 2 + CelestialBoss.TRANSITION_TICKS + 8, impact = wallAt + 1 + wall.impactTick();
        int[] raised = {0};
        List<BlockPos> snowUnderWalls = new ArrayList<>();
        h.runAfterDelay(2, () -> boss[0].setHealth(boss[0].getMaxHealth() * 0.6f)); // stage 2: the ground freezes
        h.runAfterDelay(wallAt, () -> {
            CoreTests.eq(h, List.of(), wallIce(h), "no titan ice before");
            for (BlockPos q : before.keySet()) {
                if (h.getLevel().getBlockState(q).is(Blocks.SNOW)) snowUnderWalls.add(q);
            }
            h.assertTrue(snowUnderWalls.size() > 20, "the freeze laid snow on the grass, " + snowUnderWalls.size());
            boss[0].forceAttack(wall, p);
        });
        // Its end puts glacier_wall on its own cooldown (500): back on the long one, or it raises new walls before these melt.
        h.runAfterDelay(wallAt + wall.duration() + 3, () -> idle(boss[0]));
        h.runAfterDelay(impact + 8, () -> {
            List<BlockPos> ice = wallIce(h);
            raised[0] = ice.size();
            h.assertTrue(ice.size() >= 30, "three walls rose, " + ice.size() + " ice blocks");
            CoreTests.eq(h, ice.size(), boss[0].arena().positions(FrostTitan.FROST).size(), "every wall block is a frost edit");
            h.assertTrue(ice.stream().noneMatch(b -> b.closerToCenterThan(p.position(), 1.5)), "no wall block where the player stands");
            snowUnderWalls.retainAll(ice); // the snow layers a wall stands in
            h.assertTrue(!snowUnderWalls.isEmpty(), "a wall stands on the frozen ground");
            h.assertTrue(boss[0].hasFrost(), "the walls are frost");
        });
        h.runAfterDelay(impact + FrostTitan.WALL_TICKS / 2, () -> {
            boss[0] = reload(h, boss[0], p);
            h.assertTrue(boss[0].hasFrost(), "after the reload the titan finds its walls by their tag");
        });
        h.runAfterDelay(impact + FrostTitan.WALL_TICKS - 20, () -> CoreTests.eq(h, raised[0], wallIce(h).size(), "the walls still stand"));
        h.runAfterDelay(impact + FrostTitan.WALL_TICKS + 5, () -> {
            CoreTests.eq(h, List.of(), wallIce(h), "the walls melted on time after the reload");
            for (BlockPos q : snowUnderWalls) h.assertTrue(h.getLevel().getBlockState(q).is(Blocks.SNOW), "melted back to the snow at " + q);
            CoreTests.eq(h, List.of(), boss[0].arena().positions(FrostTitan.FROST), "no frost edit left");
            h.assertFalse(boss[0].hasFrost(), "no frost left");
            done(h, boss[0], p);
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ once the titan is gone");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            h.succeed();
        });
    }

    /** A player standing on a wall's line keeps that column free: the wall rises around the player, not into them. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 140, batch = "frost_walls_player")
    public static void wallLeavesAStandingPlayersColumnFree(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        ServerPlayer onLine = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 13.5)); // on the southern wall's line
        FrostTitan boss = titan(h, new BlockPos(8, 1, 8), 1);
        target(h, boss, p);
        idle(boss);
        BossAttack wall = boss.attack("glacier_wall");
        h.runAfterDelay(START, () -> boss.forceAttack(wall, p));
        h.runAfterDelay(START + 1 + wall.impactTick() + 8, () -> {
            for (int y = 2; y <= 3; y++) {
                h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(8, y, 13))).isAir(), "the player's column stays free at y " + y);
            }
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(8, 2, 12))).is(Blocks.PACKED_ICE), "the wall stands before the player");
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(8, 2, 14))).is(Blocks.PACKED_ICE), "and behind the player");
            done(h, boss, p, onLine);
            h.succeed();
        });
    }

    /**
     * Shatter after part of a wall is gone (a player broke its outer half): the zones follow the blocks still standing, so
     * a player beside the gone part is safe, a player beside the standing part is hurt, and the rest of the wall bursts.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "frost_shatter_part")
    public static void shatterAfterAWallPartlyGone(GameTestHelper h) {
        ServerPlayer target = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 0.5));
        ServerPlayer nearStanding = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 7.5));
        ServerPlayer nearGone = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 15.0));
        FrostTitan boss = titan(h, new BlockPos(8, 1, 3), 2);
        target(h, boss, target);
        idle(boss);
        float[] standingHurt = tracker(h, boss, nearStanding), goneHurt = tracker(h, boss, nearGone);
        tracker(h, boss, target);
        BossAttack wall = boss.attack("glacier_wall"), shatter = boss.attack("shatter");
        int shatterAt = START + wall.duration() + 3;
        h.runAfterDelay(START, () -> boss.forceAttack(wall, target));
        h.runAfterDelay(shatterAt - 1, () -> {
            // The southern wall runs along x 8 from z 6 to 17 (past the floor it stands lower): its blocks from z 11 on are
            // broken, as a player would.
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (int z = 11; z <= 18; z++) {
                for (int y = -4; y <= 7; y++) {
                    BlockPos q = h.absolutePos(new BlockPos(8, y, z));
                    BlockState s = h.getLevel().getBlockState(q);
                    if (s.is(Blocks.PACKED_ICE) || s.is(Blocks.BLUE_ICE)) h.getLevel().setBlock(q, Blocks.AIR.defaultBlockState(), quiet);
                }
            }
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(8, 2, 8))).is(Blocks.PACKED_ICE), "the inner part stands");
        });
        h.runAfterDelay(shatterAt, () -> {
            standingHurt[0] = 0;
            goneHurt[0] = 0;
            boss.forceAttack(shatter, target);
        });
        h.runAfterDelay(shatterAt + shatter.duration() + 3, () -> {
            h.assertTrue(standingHurt[0] > 0, "the player beside the standing part was hurt");
            CoreTests.eq(h, 0f, goneHurt[0], "damage to the player beside the broken part");
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(8, 2, 8))).isAir(), "the standing part burst");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            done(h, boss, target, nearStanding, nearGone);
            h.succeed();
        });
    }

    /**
     * Shatter after a reload: the titan raises its walls, is saved and loaded again (a new entity, its in-memory frost
     * gone), and its shatter still finds the walls by their tag in the saved arena record: they burst and hurt the player
     * beside them.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "frost_shatter_reload")
    public static void shatterAfterAReloadFindsTheWalls(GameTestHelper h) {
        ServerPlayer target = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        ServerPlayer nearWall = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 13.5));
        FrostTitan[] boss = {titan(h, new BlockPos(8, 1, 8), 2)};
        target(h, boss, target);
        idle(boss[0]);
        float[] hurt = tracker(h, () -> boss[0], nearWall);
        // An attack object belongs to the titan that made it (its callbacks act on that titan): after the reload the new
        // titan's own shatter is forced, by its id.
        BossAttack wall = boss[0].attack("glacier_wall");
        int shatterAt = START + wall.duration() + 6, shatterTicks = boss[0].attack("shatter").duration();
        h.runAfterDelay(START, () -> boss[0].forceAttack(wall, target));
        h.runAfterDelay(shatterAt - 3, () -> {
            boss[0] = reload(h, boss[0], target);
            h.assertTrue(boss[0].hasFrost(), "the reloaded titan finds its walls");
            hurt[0] = 0;
        });
        h.runAfterDelay(shatterAt, () -> boss[0].forceAttack("shatter", target));
        h.runAfterDelay(shatterAt + shatterTicks + 3, () -> {
            h.assertTrue(hurt[0] > 0, "the player beside a wall was hurt");
            CoreTests.eq(h, List.of(), wallIce(h), "the walls burst");
            CoreTests.eq(h, 0, boss[0].arena().count(), "no edit left");
            done(h, boss[0], target, nearWall);
            h.succeed();
        });
    }

    /**
     * Shatter bursts only the titan's own ice: a player within reach of a glacier wall is hurt and the wall is gone, a
     * player beside natural packed ice (out of every wall's reach) is not, and the natural ice stays. In a batch of its own:
     * the walls reach past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "frost_shatter")
    public static void shatterBurstsOnlyTitanIce(GameTestHelper h) {
        // The target stands north of the titan, between two walls; the third wall runs south, past the second player.
        ServerPlayer target = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        ServerPlayer nearWall = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 13.5));
        BlockPos naturalRel = new BlockPos(10, 2, 2);
        h.setBlock(naturalRel, Blocks.PACKED_ICE);
        BlockPos natural = h.absolutePos(naturalRel);
        FrostTitan boss = titan(h, new BlockPos(8, 1, 8), 2);
        target(h, boss, target);
        idle(boss);
        float[] targetHurt = tracker(h, boss, target), nearHurt = tracker(h, boss, nearWall);
        BossAttack wall = boss.attack("glacier_wall"), shatter = boss.attack("shatter");
        int shatterAt = START + wall.duration() + 3;
        List<BlockPos> walls = new ArrayList<>();
        h.runAfterDelay(START, () -> boss.forceAttack(wall, target));
        h.runAfterDelay(shatterAt, () -> {
            walls.addAll(wallIce(h));
            walls.remove(natural);
            h.assertTrue(walls.size() > 20, "the walls stand, " + walls.size() + " ice blocks");
            targetHurt[0] = 0;
            nearHurt[0] = 0;
            boss.forceAttack(shatter, target);
        });
        h.runAfterDelay(shatterAt + shatter.duration() + 3, () -> {
            h.assertTrue(nearHurt[0] > 0, "the player beside a wall was hurt");
            CoreTests.eq(h, 0f, targetHurt[0], "damage to the player beside natural ice only");
            h.assertTrue(h.getLevel().getBlockState(natural).is(Blocks.PACKED_ICE), "the natural ice stands");
            for (BlockPos w : walls) h.assertFalse(h.getLevel().getBlockState(w).is(Blocks.PACKED_ICE) || h.getLevel().getBlockState(w).is(Blocks.BLUE_ICE),
                    "the wall burst at " + w);
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            h.setBlock(naturalRel, Blocks.AIR);
            done(h, boss, target, nearWall);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the frozen ground

    /**
     * Stage changes freeze the ground: from a titan in the floor's corner, stage 2 freezes the floor's top within 8 blocks
     * (stone to packed ice, grass gets a snow layer), stage 3 within 16; nothing farther changes. Once the titan has died
     * and its death scene is over, every block is as before. In a batch of its own: the freeze reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 360, batch = "frost_freeze")
    public static void stageChangesFreezeTheGround(GameTestHelper h) {
        // Two grass patches: one within 8 blocks of the titan, one between 8 and 16.
        for (int x = 4; x <= 6; x++) {
            for (int z = 0; z <= 2; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.GRASS_BLOCK);
                h.setBlock(new BlockPos(x + 7, 1, z), Blocks.GRASS_BLOCK);
            }
        }
        Map<BlockPos, BlockState> before = snapshot(h);
        FrostTitan boss = titan(h, new BlockPos(1, 1, 1), 0);
        BlockPos centre = boss.blockPosition();
        int stage2 = 2, stage3 = 2 + CelestialBoss.TRANSITION_TICKS + 8;
        h.runAfterDelay(stage2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(stage2 + FrostTitan.FREEZE_RADIUS[1] * FrostTitan.FREEZE_STEP + 6, () -> checkFrozen(h, centre, FrostTitan.FREEZE_RADIUS[1]));
        h.runAfterDelay(stage3, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        h.runAfterDelay(stage3 + FrostTitan.FREEZE_RADIUS[2] * FrostTitan.FREEZE_STEP + 6, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            checkFrozen(h, centre, FrostTitan.FREEZE_RADIUS[2]);
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(stage3 + FrostTitan.FREEZE_RADIUS[2] * FrostTitan.FREEZE_STEP + 10 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            h.succeed();
        });
    }

    /** Every floor column within {@code radius} of the titan's column is frozen (ice or snow on grass), every one beyond is not. */
    private static void checkFrozen(GameTestHelper h, BlockPos centre, int radius) {
        List<String> wrong = new ArrayList<>();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                BlockPos top = h.absolutePos(new BlockPos(x, 1, z));
                BlockState s = h.getLevel().getBlockState(top), above = h.getLevel().getBlockState(top.above());
                long dx = top.getX() - centre.getX(), dz = top.getZ() - centre.getZ();
                boolean inside = dx * dx + dz * dz <= (long) radius * radius;
                boolean frozen = s.is(Blocks.PACKED_ICE) || (s.is(Blocks.GRASS_BLOCK) && above.is(Blocks.SNOW));
                if (frozen != inside && wrong.size() < 6) wrong.add("(" + x + ", " + z + ") " + s + " / " + above + (inside ? " not frozen" : " frozen"));
            }
        }
        CoreTests.eq(h, List.of(), wrong, "the ground frozen within " + radius);
    }

    /** The config before arenaChangesOffFallsBack changed it, or null. */
    private static Boolean arenaBefore;

    /** After the arena-off batch, however its test ended: the config is back as it was. */
    @AfterBatch(batch = "frost_arena_off")
    public static void restoreArenaChanges(ServerLevel level) {
        if (arenaBefore != null) ModConfig.ARENA_CHANGES.set(arenaBefore);
        arenaBefore = null;
    }

    /**
     * {@code fights.arenaChanges=false}: no block changes all fight long. The stage change's freeze becomes a steady frost
     * field (a warning zone the size of the freeze); glacier_wall's walls become steady frost lines, and a player
     * standing on one is hurt by it. In a batch of its own, since the config is global.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "frost_arena_off")
    public static void arenaChangesOffFallsBack(GameTestHelper h) {
        arenaBefore = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer target = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        ServerPlayer onLine = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 13.5)); // where the southern wall would stand
        FrostTitan boss = titan(h, new BlockPos(8, 1, 8), 0);
        target(h, boss, target);
        idle(boss);
        float[] lineHurt = tracker(h, boss, onLine);
        tracker(h, boss, target);
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 3, () -> {
            List<WarningZone> fields = zones(h, boss, Telegraph.Shape.CIRCLE);
            h.assertTrue(fields.stream().anyMatch(z -> Math.abs(z.size() - FrostTitan.FREEZE_RADIUS[1]) < 0.01),
                    "a steady frost field the size of the freeze, zones " + fields.size());
        });
        int wallAt = START + CelestialBoss.TRANSITION_TICKS + 5;
        BossAttack wall = boss.attack("glacier_wall");
        h.runAfterDelay(wallAt, () -> {
            CoreTests.eq(h, BossScene.NONE, boss.scene(), "the stage change is over");
            // The shardlings the stage change brought would bite the player on the line, and each bite's 10-tick damage
            // immunity swallows the frost line's 2-damage pulse (a flake of about 1 run in 3): they go, and the line is
            // tested on its own.
            boss.minions().forEach(m -> m.discard());
            onLine.invulnerableTime = 0;
            lineHurt[0] = 0;
            boss.forceAttack(wall, target);
        });
        h.runAfterDelay(wallAt + 1 + wall.impactTick() + 2, () ->
                CoreTests.eq(h, 3, zones(h, boss, Telegraph.Shape.LINE).size(), "three steady frost lines instead of walls"));
        h.runAfterDelay(wallAt + 1 + wall.impactTick() + 45, () -> {
            h.assertTrue(lineHurt[0] > 0, "the player on a frost line was hurt");
            h.assertTrue(onLine.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "and slowed");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks changed with arena changes off");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit");
            ModConfig.ARENA_CHANGES.set(arenaBefore);
            arenaBefore = null;
            done(h, boss, target, onLine);
            h.succeed();
        });
    }

    /** Steady warning zones of that shape within 20 blocks of the boss. */
    private static List<WarningZone> zones(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(20), z -> z.isSteady() && z.shape() == shape);
    }

    // ------------------------------------------------------------------ hiding and a real fight

    /**
     * A target hiding behind a wall: the hiding rule calls the titan's answer, which breaks through the wall (arena edits)
     * instead of teleporting: line of sight is back, the titan stands where it stood. Discarded, it restores the wall.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = MECHANICS)
    public static void hidingTargetLosesItsCover(GameTestHelper h) {
        List<BlockPos> wall = new ArrayList<>();
        for (int z = 5; z <= 11; z++) {
            for (int y = 2; y <= 7; y++) {
                BlockPos at = new BlockPos(7, y, z);
                h.setBlock(at, Blocks.STONE_BRICKS);
                wall.add(h.absolutePos(at));
            }
        }
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 8.5));
        FrostTitan boss = titan(h, new BlockPos(12, 1, 8), 0);
        target(h, boss, p);
        idle(boss);
        Vec3[] at = {null};
        h.runAfterDelay(3, () -> {
            at[0] = boss.position();
            h.assertFalse(boss.hasLineOfSight(p), "the wall hides the player");
        });
        // The rule answers after 80 ticks out of sight, on one of its checks every 10 ticks.
        h.runAfterDelay(130, () -> {
            h.assertTrue(boss.ai().hiddenAnswers() >= 1, "the hiding rule answered");
            h.assertTrue(boss.hasLineOfSight(p), "the cover is broken");
            h.assertTrue(boss.position().subtract(at[0]).horizontalDistance() < 0.5, "the titan did not teleport");
            long open = wall.stream().filter(w -> h.getLevel().getBlockState(w).isAir()).count();
            h.assertTrue(open >= 1, "wall blocks opened");
            CoreTests.eq(h, open, (long) boss.arena().count(), "each through an arena edit");
            done(h, boss, p);
            for (BlockPos w : wall) h.assertTrue(h.getLevel().getBlockState(w).is(Blocks.STONE_BRICKS), "the wall is back at " + w);
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos w : wall) h.getLevel().setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    /**
     * A real fight on the titan's own AI through all three stages (its walls, frost and freezes included), then its
     * death: once the death scene is over, the arena is exactly as before. In a batch of its own: its arena reaches past
     * the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 760, batch = "frost_fight")
    public static void realFightRestoresTheArena(GameTestHelper h) {
        Map<BlockPos, BlockState> before = snapshot(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        FrostTitan boss = titan(h, TITAN_AT, 0);
        target(h, boss, p);
        List<String> seen = new ArrayList<>();
        int fightEnd = 520;
        for (int t = 1; t <= fightEnd; t++) {
            int tick = t;
            h.runAfterDelay(t, () -> {
                if (!boss.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                p.setTicksFrozen(0);
                if (p.distanceTo(boss) > 12) p.teleportTo(boss.getX(), p.getY(), boss.getZ() - 6);
                if (boss.currentAttack() != null && !seen.contains(boss.currentAttack().id)) seen.add(boss.currentAttack().id);
                if (tick == 140) boss.setHealth(boss.getMaxHealth() * 0.6f);
                if (tick == 300) boss.setHealth(boss.getMaxHealth() * 0.3f);
            });
        }
        h.runAfterDelay(fightEnd + 2, () -> {
            h.assertTrue(boss.isAlive(), "the titan survived its own fight");
            CoreTests.eq(h, 2, boss.phase(), "it reached stage 3");
            h.assertTrue(seen.size() >= 3, "it used at least three attacks, " + seen);
            h.assertTrue(boss.arena().count() > 0, "the arena changed during the fight");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(fightEnd + 6 + CelestialBoss.DEATH_TICKS, () -> {
            h.assertTrue(boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), changes(h, before), "blocks that differ after the fight");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }
}
