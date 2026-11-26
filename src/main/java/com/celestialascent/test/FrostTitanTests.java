package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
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
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        return dealt;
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
        Pig pig = h.spawn(EntityType.PIG, new Vec3(1.5, 2, 1.5));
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

    // ------------------------------------------------------------------ glacier walls and shatter

    /**
     * glacier_wall raises three walls of titan ice through arena edits (none where a creature stands); after
     * {@link FrostTitan#WALL_TICKS} they melt: the ice is gone and no edit is left. In a batch of its own: the walls reach
     * past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 780, batch = "frost_walls")
    public static void glacierWallsRiseAndMelt(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        FrostTitan boss = titan(h, new BlockPos(8, 1, 8), 1);
        target(h, boss, p);
        idle(boss);
        BossAttack wall = boss.attack("glacier_wall");
        int impact = START + 1 + wall.impactTick();
        int[] raised = {0};
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, List.of(), wallIce(h), "no titan ice before");
            boss.forceAttack(wall, p);
        });
        // Its end puts glacier_wall on its own cooldown (500): back on the long one, or it raises new walls before these melt.
        h.runAfterDelay(START + wall.duration() + 3, () -> idle(boss));
        h.runAfterDelay(impact + 8, () -> {
            List<BlockPos> ice = wallIce(h);
            raised[0] = ice.size();
            h.assertTrue(ice.size() >= 30, "three walls rose, " + ice.size() + " ice blocks");
            CoreTests.eq(h, ice.size(), boss.arena().count(), "every wall block is an arena edit");
            h.assertTrue(ice.stream().noneMatch(b -> b.closerToCenterThan(p.position(), 1.5)), "no wall block where the player stands");
            h.assertTrue(boss.hasFrost(), "the walls are frost");
        });
        h.runAfterDelay(impact + FrostTitan.WALL_TICKS - 20, () -> CoreTests.eq(h, raised[0], wallIce(h).size(), "the walls still stand"));
        h.runAfterDelay(impact + FrostTitan.WALL_TICKS + 5, () -> {
            CoreTests.eq(h, List.of(), wallIce(h), "the walls melted");
            CoreTests.eq(h, 0, boss.arena().count(), "no edit left");
            h.assertFalse(boss.hasFrost(), "no frost left");
            done(h, boss, p);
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
