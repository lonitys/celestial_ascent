package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.SafePush;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.titans.Titans;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.EffectCures;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An anti-air hit ({@link BossAi#groundTarget}) never brings a flier down in lava or into the void: where its pull
 * would, the flier gets Slow Falling (which Grounded then leaves on) and a steer toward the nearest safe ground instead,
 * with no downward part; with no safe ground in reach, it only floats. Over safe ground the pull is as it always was.
 * Pigs without free will are the fliers that really fall (mock players have no physics: theirs is read from the
 * velocity and followed with vanilla's flight, {@link SafePushTests#flight}).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SafeDescentTests {
    private SafeDescentTests() {}

    /** These tests build ground, lava and holes past the floor: a batch of their own. */
    private static final String BATCH = "safe_descent";
    /** Height of the ground blocks the tests build; whoever lands stands one higher. */
    private static final int Y = 20;
    private static final double TOP = Y + 1;
    private static final Block GROUND = Blocks.SMOOTH_STONE;
    /** How high above the ground's top the fliers are when they are grounded. */
    private static final double HIGH = 8;

    /**
     * Grounded over a lava pool, three blocks out from its shore, the boss on the shore: the pull (0.5 toward the boss,
     * 1.4 down) would drop the flier in the lava about two blocks out. A pig floats down with Slow Falling and lands on
     * the shore, never touching the lava, and its Slow Falling goes as it lands; a gliding player stops gliding, gets
     * Slow Falling for about as long as its descent takes (Grounded at least as long), is not pulled down, and its
     * flight comes down on the shore.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH, skyAccess = true)
    public static void flierOverLavaComesDownOnTheShore(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.guard(() -> {
            rig.ground(0, 15, 0, 15);
            rig.lavaPool(5, 14, 1, 14);
            CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 7.5));
            Pig pig = rig.pig(new Vec3(7.5, TOP + HIGH, 4.5));
            ServerPlayer p = rig.glider(new Vec3(7.5, TOP + HIGH, 10.5));
            rig.assertPullUnsafe(boss, pig);
            BossAi.groundTarget(boss, pig);
            BossAi.groundTarget(boss, p);
            rig.assertSafeDescent(p, "the glider over the lava");
            rig.watchLanding(pig, "the pig over the lava");
        });
    }

    /**
     * The same over the void: three blocks out from the edge of ground that floats over a hole down through the floor
     * and the world below it, the boss on the ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH, skyAccess = true)
    public static void flierOverTheVoidComesDownOnTheGround(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.guard(() -> {
            rig.voidHole(0, 15, 0, 15); // the ground floats over the void, as a Fallen Stars sanctum does
            rig.ground(0, 4, 0, 15);
            CelestialBoss boss = rig.boss(new Vec3(1.5, TOP, 7.5));
            Pig pig = rig.pig(new Vec3(7.5, TOP + HIGH, 4.5));
            ServerPlayer p = rig.glider(new Vec3(7.5, TOP + HIGH, 10.5));
            rig.assertPullUnsafe(boss, pig);
            BossAi.groundTarget(boss, pig);
            BossAi.groundTarget(boss, p);
            rig.assertSafeDescent(p, "the glider over the void");
            rig.watchLanding(pig, "the pig over the void");
        });
    }

    /**
     * Over safe ground nothing changes: a gliding player 8 blocks above ground, with Slow Falling of its own and a safe
     * descent left from an earlier hit, is pulled exactly as before (0.5 toward the boss, 1.4 down), loses its Slow
     * Falling and gets none. The long Grounded that earlier descent left does not survive at its old length: this hit
     * decides afresh, Grounded for its normal time.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH, skyAccess = true)
    public static void flierOverGroundIsPulledAsBefore(GameTestHelper h) {
        Rig rig = new Rig(h);
        try {
            rig.ground(0, 15, 0, 15);
            CelestialBoss boss = rig.boss(new Vec3(2.5, TOP, 2.5));
            ServerPlayer p = rig.glider(new Vec3(10.5, TOP + HIGH, 8.5));
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600));
            GroundedEffect.allowSlowFalling(p);
            p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 600, 0, false, false, true));
            BossAi.groundTarget(boss, p);
            Vec3 in = new Vec3(boss.getX() - p.getX(), 0, boss.getZ() - p.getZ()).normalize().scale(BossAi.PULL_IN);
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.distanceTo(new Vec3(in.x, -BossAi.PULL_DOWN, in.z)) < 1e-9, "the pull as before, " + v);
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED) && !p.isFallFlying(), "grounded, no longer gliding");
            CoreTests.eq(h, BossAi.GROUNDED_TICKS, p.getEffect(GroundedEffect.GROUNDED).getDuration(), "grounded as long as before");
            h.assertFalse(p.hasEffect(MobEffects.SLOW_FALLING), "its Slow Falling is gone");
            h.assertFalse(GroundedEffect.slowFallingAllowed(p), "and none may come back");
        } finally {
            rig.cleanUp();
        }
        h.succeed();
    }

    /**
     * With no safe ground in reach (a lava sea reaching farther than {@link BossAi#RESCUE_RADIUS} all round), the flier is
     * not pulled down at all: Slow Falling, no velocity, and Grounded for its normal time only, so it can glide away once
     * that ends. A pig grounded 120 blocks over the sea floats down far longer: past its first Slow Falling and past
     * Grounded's end, still in the air, it keeps Slow Falling (renewed) all the way, while Grounded has lapsed.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "safe_descent_sea", skyAccess = true)
    public static void flierOverALavaSeaOnlyFloats(GameTestHelper h) {
        Rig rig = new Rig(h);
        int r = BossAi.RESCUE_RADIUS + 1;
        Pig[] pig = {null};
        boolean[] lost = {false};
        rig.guard(() -> {
            rig.lavaPool(7 - r, 7 + r, 7 - r, 7 + r);
            CelestialBoss boss = rig.boss(new Vec3(7.5 - r - 3, TOP, 7.5));
            ServerPlayer p = rig.glider(new Vec3(7.5, TOP + HIGH, 7.5));
            pig[0] = rig.pig(new Vec3(8.5, TOP + 120, 6.5)); // every column in its reach is lava too
            BossAi.groundTarget(boss, p);
            BossAi.groundTarget(boss, pig[0]);
            rig.assertOnlyFloats(p, "the glider over the lava sea");
            rig.assertOnlyFloats(pig[0], "the pig over the lava sea");
            rig.watchSlowFalling(pig[0], lost);
        });
        h.runAfterDelay(Math.max(BossAi.GROUNDED_TICKS, BossAi.RESCUE_SLOW_FALLING) + 30, () -> {
            try {
                rig.assertStillFloats(pig[0], 20, lost, "the pig over the lava sea");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * The same over the void (the rule: never kill through the void): a flier high over a hole wider than
     * {@link BossAi#RESCUE_RADIUS} all round gets Grounded for its normal time only, so it can glide away once that ends,
     * and Slow Falling, and is not pulled; a pig grounded there keeps Slow Falling while it floats down, past Grounded's
     * end, which lapses. In a batch of its own: the hole reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "safe_descent_void_float", skyAccess = true)
    public static void flierOverTheVoidOutOfReachOnlyFloats(GameTestHelper h) {
        Rig rig = new Rig(h);
        int r = BossAi.RESCUE_RADIUS + 1;
        Pig[] pig = {null};
        boolean[] lost = {false};
        rig.guard(() -> {
            rig.voidHole(7 - r, 7 + r, 7 - r, 7 + r);
            CelestialBoss boss = rig.boss(new Vec3(7.5, TOP, 7.5 - r - 3));
            ServerPlayer p = rig.glider(new Vec3(7.5, TOP + HIGH, 7.5));
            pig[0] = rig.pig(new Vec3(8.5, TOP + 60, 6.5)); // every column in its reach is void too
            BossAi.groundTarget(boss, p);
            BossAi.groundTarget(boss, pig[0]);
            rig.assertOnlyFloats(p, "the glider over the void");
            rig.assertOnlyFloats(pig[0], "the pig over the void");
            rig.watchSlowFalling(pig[0], lost);
        });
        h.runAfterDelay(Math.max(BossAi.GROUNDED_TICKS, BossAi.RESCUE_SLOW_FALLING) + 30, () -> {
            try {
                rig.assertStillFloats(pig[0], 5, lost, "the pig over the void");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * A floating descent (no safe ground was in reach) ends as soon as its flier glides or flies again once Grounded has
     * lapsed: its Slow Falling is no longer renewed (what is left of it stays), and the boss's flying rule answers the
     * flight. A glide tried while Grounded still lasts is stopped and the descent goes on; so does one nobody breaks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH, skyAccess = true)
    public static void glidingAgainEndsTheDescent(GameTestHelper h) {
        Rig rig = new Rig(h);
        ServerPlayer[] p = new ServerPlayer[4];
        rig.guard(() -> {
            p[0] = rig.floater(new Vec3(3.5, TOP + HIGH, 3.5), false);
            p[1] = rig.floater(new Vec3(11.5, TOP + HIGH, 3.5), false);
            p[2] = rig.floater(new Vec3(3.5, TOP + HIGH, 11.5), false);
            p[3] = rig.floater(new Vec3(11.5, TOP + HIGH, 11.5), true);
            p[0].startFallFlying();
            p[1].getAbilities().mayfly = true;
            p[1].getAbilities().flying = true;
            p[1].onUpdateAbilities();
            p[3].startFallFlying();
        });
        h.runAfterDelay(2, () -> {
            try {
                h.assertFalse(GroundedEffect.slowFallingAllowed(p[0]), "gliding again: the descent ends");
                h.assertTrue(p[0].hasEffect(MobEffects.SLOW_FALLING), "gliding again: what is left of its Slow Falling stays");
                h.assertFalse(GroundedEffect.slowFallingAllowed(p[1]), "flying again: the descent ends");
                h.assertTrue(GroundedEffect.floating(p[2]), "nobody breaks it: the descent goes on");
                h.assertFalse(p[3].isFallFlying(), "still grounded: its glide is stopped");
                h.assertTrue(GroundedEffect.floating(p[3]), "still grounded: the descent goes on");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * The saved descent goes with Grounded, so none is left behind: when Grounded is removed (on its own, by milk, or by
     * {@code /effect clear} or a totem, which clear everything), for either kind of descent; when Grounded runs out under
     * a descent toward safe ground (a potion's longer Slow Falling stays, its own); and when its player turns creative
     * mid-descent. (A floating descent outlives Grounded's normal end on purpose: flierOverALavaSeaOnlyFloats.)
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = BATCH, skyAccess = true)
    public static void descentGoesWithGrounded(GameTestHelper h) {
        Rig rig = new Rig(h);
        ServerPlayer[] creative = {null};
        Pig[] pig = {null};
        rig.guard(() -> {
            ServerPlayer p = rig.descender(new Vec3(2.5, TOP + HIGH, 2.5), false);
            p.removeEffect(GroundedEffect.GROUNDED);
            h.assertFalse(GroundedEffect.slowFallingAllowed(p), "Grounded removed: the descent goes");
            p = rig.descender(new Vec3(6.5, TOP + HIGH, 2.5), true);
            p.removeEffect(GroundedEffect.GROUNDED);
            h.assertFalse(GroundedEffect.slowFallingAllowed(p), "Grounded removed: a floating descent goes too");
            p = rig.descender(new Vec3(10.5, TOP + HIGH, 2.5), false);
            p.removeEffectsCuredBy(EffectCures.MILK);
            h.assertFalse(GroundedEffect.slowFallingAllowed(p), "milk: the descent goes");
            p = rig.descender(new Vec3(14.5, TOP + HIGH, 2.5), true);
            p.removeAllEffects();
            h.assertFalse(GroundedEffect.slowFallingAllowed(p), "everything cleared (/effect clear, a totem): the descent goes");
            creative[0] = rig.descender(new Vec3(2.5, TOP + HIGH, 12.5), false);
            creative[0].setGameMode(GameType.CREATIVE);
            pig[0] = rig.pig(new Vec3(8.5, TOP + 60, 10.5));
            GroundedEffect.allowSlowFalling(pig[0]);
            pig[0].addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600)); // a potion's, longer than Grounded
            pig[0].addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, 5, 0, false, false, true));
        });
        h.runAfterDelay(15, () -> {
            try {
                h.assertFalse(GroundedEffect.slowFallingAllowed(creative[0]), "turned creative mid-descent: the descent goes");
                h.assertFalse(pig[0].hasEffect(GroundedEffect.GROUNDED), "the pig's Grounded ran out");
                h.assertTrue(pig[0].hasEffect(MobEffects.SLOW_FALLING), "its own Slow Falling stays");
                h.assertFalse(GroundedEffect.slowFallingAllowed(pig[0]), "Grounded ran out: the descent goes");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * A passenger is never on the ground (its vehicle is), so a safe descent counts it as down: one riding a boat loses
     * its Slow Falling and its descent at once, toward safe ground or floating, instead of having them renewed for ever.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH, skyAccess = true)
    public static void passengerDescentEnds(GameTestHelper h) {
        Rig rig = new Rig(h);
        Pig[] pig = new Pig[2];
        rig.guard(() -> {
            rig.ground(0, 15, 0, 15);
            for (int i = 0; i < 2; i++) {
                Entity boat = rig.vehicle(EntityType.BOAT, new Vec3(4.5 + 7 * i, TOP, 7.5));
                pig[i] = rig.pig(new Vec3(4.5 + 7 * i, TOP + 1, 7.5));
                h.assertTrue(pig[i].startRiding(boat, true), "the pig rides the boat");
                if (i == 0) GroundedEffect.allowSlowFalling(pig[i]);
                else GroundedEffect.allowFloating(pig[i]);
                pig[i].addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, BossAi.RESCUE_SLOW_FALLING, 0, false, false, true));
                pig[i].addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, BossAi.GROUNDED_TICKS, 0, false, false, true));
            }
        });
        h.runAfterDelay(3, () -> {
            try {
                for (Pig p : pig) {
                    String what = GroundedEffect.floating(p) ? "floating" : "toward safe ground";
                    h.assertTrue(p.isPassenger(), what + ": still riding");
                    h.assertFalse(GroundedEffect.slowFallingAllowed(p), what + ": a passenger counts as down, its descent ends");
                    h.assertFalse(p.hasEffect(MobEffects.SLOW_FALLING), what + ": and its Slow Falling goes");
                }
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * Nothing starts a descent for a target that never falls, as it would never land and have its Slow Falling renewed
     * for ever: a Ghast (a {@code FlyingMob}, which moves without gravity) and a pig without gravity, both grounded high
     * over lava where the pull would bring them down, get no Slow Falling and no descent, then or later.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH, skyAccess = true)
    public static void neverFallersGetNoDescent(GameTestHelper h) {
        Rig rig = new Rig(h);
        List<LivingEntity> fliers = new ArrayList<>();
        rig.guard(() -> {
            h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // a Ghast leaves in peaceful
            rig.ground(0, 15, 0, 15);
            rig.lavaPool(2, 13, 2, 13);
            CelestialBoss boss = rig.boss(new Vec3(0.5, TOP, 7.5));
            Ghast ghast = h.spawn(EntityType.GHAST, new Vec3(9.5, TOP + HIGH, 6.5));
            ghast.setNoAi(true);
            rig.entities.add(ghast);
            Pig pig = rig.pig(new Vec3(9.5, TOP + HIGH, 11.5));
            pig.setNoGravity(true);
            fliers.add(ghast);
            fliers.add(pig);
            for (LivingEntity t : fliers) {
                rig.assertDescentUnsafe(boss, t);
                BossAi.groundTarget(boss, t);
                h.assertTrue(t.hasEffect(GroundedEffect.GROUNDED), t.getType().getDescriptionId() + ": grounded");
                rig.assertNoDescent(t, "at once");
            }
        });
        h.runAfterDelay(5, () -> {
            try {
                for (LivingEntity t : fliers) rig.assertNoDescent(t, "later");
            } finally {
                rig.cleanUp();
            }
            h.succeed();
        });
    }

    /**
     * Looking for safe ground over the void costs next to nothing: a flier high over a hole wider than
     * {@link BossAi#RESCUE_RADIUS} all round, so every column in reach is void; each is answered from its heightmap with
     * one block read. A search ({@link BossAi#safeDescent}) looks at no more blocks than there are columns in reach
     * ({@link SafePush#blocksLookedAt}: counted, not timed, as a time limit fails when several suites share the machine;
     * the best time of ten is only logged). In a batch of its own: the hole reaches past the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "safe_descent_void_wide", skyAccess = true)
    public static void voidWideSearchIsCheap(GameTestHelper h) {
        Rig rig = new Rig(h);
        int r = BossAi.RESCUE_RADIUS + 1;
        try {
            rig.voidHole(7 - r, 7 + r, 7 - r, 7 + r);
            CelestialBoss boss = rig.boss(new Vec3(7.5, TOP, 7.5 - r - 3));
            ServerPlayer p = rig.glider(new Vec3(7.5, TOP + HIGH, 7.5));
            BossAi.groundTarget(boss, p);
            h.assertTrue(p.hasEffect(MobEffects.SLOW_FALLING) && p.getDeltaMovement().equals(Vec3.ZERO), "no safe ground in reach: it only floats");
            int columns = 0;
            for (int dx = -BossAi.RESCUE_RADIUS; dx <= BossAi.RESCUE_RADIUS; dx++) {
                for (int dz = -BossAi.RESCUE_RADIUS; dz <= BossAi.RESCUE_RADIUS; dz++) {
                    if (dx * dx + dz * dz <= BossAi.RESCUE_RADIUS * BossAi.RESCUE_RADIUS) columns++;
                }
            }
            long search = Long.MAX_VALUE, whole = Long.MAX_VALUE;
            for (int k = 0; k < 10; k++) {
                long read0 = SafePush.blocksLookedAt();
                long t0 = System.nanoTime();
                BossAi.Descent d = BossAi.safeDescent(boss, p);
                long t1 = System.nanoTime();
                long reads = SafePush.blocksLookedAt() - read0;
                BossAi.groundTarget(boss, p);
                long t2 = System.nanoTime();
                h.assertTrue(d.ticks() < 0, "no column in reach will do");
                h.assertTrue(reads > 0 && reads <= columns, "at most one block read a column: " + reads + " reads for " + columns + " columns");
                search = Math.min(search, t1 - t0);
                whole = Math.min(whole, t2 - t1);
            }
            LogUtils.getLogger().info("safe descent over the void: best search {} us, best groundTarget {} us", search / 1000, whole / 1000);
        } finally {
            rig.cleanUp();
        }
        h.succeed();
    }

    /** The ground, lava, holes and creatures of one test, all taken away again by {@link #cleanUp}. */
    private static final class Rig {
        private final GameTestHelper h;
        private final Map<BlockPos, BlockState> before = new LinkedHashMap<>();
        private final List<Entity> entities = new ArrayList<>();
        private final List<ServerPlayer> players = new ArrayList<>();

        Rig(GameTestHelper h) {
            this.h = h;
        }

        private void set(BlockPos rel, BlockState state) {
            before.putIfAbsent(rel, h.getBlockState(rel));
            h.setBlock(rel, state);
        }

        /** Ground blocks at {@link #Y} from x0 to x1 and z0 to z1. */
        void ground(int x0, int x1, int z0, int z1) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) set(new BlockPos(x, Y, z), GROUND.defaultBlockState());
            }
        }

        /** Lava sources at {@link #Y} from x0 to x1 and z0 to z1, in a basin of ground blocks (under it, a rim round it). */
        void lavaPool(int x0, int x1, int z0, int z1) {
            for (int x = x0 - 1; x <= x1 + 1; x++) {
                for (int z = z0 - 1; z <= z1 + 1; z++) {
                    set(new BlockPos(x, Y - 1, z), GROUND.defaultBlockState());
                    if (x < x0 || x > x1 || z < z0 || z > z1) set(new BlockPos(x, Y, z), GROUND.defaultBlockState());
                }
            }
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) set(new BlockPos(x, Y, z), Blocks.LAVA.defaultBlockState());
            }
        }

        /**
         * Nothing from x0 to x1 and z0 to z1, from above the floor (and the barrier ceilings other tests' floors may have
         * left around it) down through the world to its bottom: the void.
         */
        void voidHole(int x0, int x1, int z0, int z1) {
            int bottom = h.getLevel().getMinBuildHeight() - h.absolutePos(BlockPos.ZERO).getY();
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    for (int y = 12; y >= bottom; y--) set(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                }
            }
        }

        /** A Frost Titan without AI: the test grounds the fliers in its name. */
        CelestialBoss boss(Vec3 rel) {
            CelestialBoss b = h.spawn(Titans.FROST_TITAN.get(), rel);
            b.setNoAi(true);
            b.skipIntro();
            entities.add(b);
            return b;
        }

        /** A pig in the air without free will: it falls and floats as vanilla moves it, and nothing else moves it. */
        Pig pig(Vec3 rel) {
            Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, rel);
            entities.add(pig);
            return pig;
        }

        /** A vehicle of {@code type} (a boat, say), taken away again by {@link #cleanUp}. */
        Entity vehicle(EntityType<?> type, Vec3 rel) {
            Entity v = h.spawn(type, rel);
            entities.add(v);
            return v;
        }

        /** The pull as {@link BossAi#groundTarget} gives it to {@code t} would not bring it down on safe ground. */
        void assertDescentUnsafe(CelestialBoss boss, LivingEntity t) {
            Vec3 in = new Vec3(boss.getX() - t.getX(), 0, boss.getZ() - t.getZ()).normalize().scale(BossAi.PULL_IN);
            h.assertTrue(SafePush.descent(t, new Vec3(in.x, -BossAi.PULL_DOWN, in.z), false) == null,
                    t.getType().getDescriptionId() + ": the pull would not come down on safe ground");
        }

        /** {@code t} is in no descent and has no Slow Falling. */
        void assertNoDescent(LivingEntity t, String when) {
            String what = t.getType().getDescriptionId() + " " + when;
            h.assertFalse(GroundedEffect.slowFallingAllowed(t), what + ": no descent");
            h.assertFalse(t.hasEffect(MobEffects.SLOW_FALLING), what + ": no Slow Falling");
        }

        /** A mock survival player gliding with an elytra. */
        ServerPlayer glider(Vec3 rel) {
            ServerPlayer p = Bosses2Tests.survivalPlayer(h, rel);
            p.setOnGround(false);
            p.startFallFlying();
            p.setDeltaMovement(0.8, -0.3, 0.2);
            players.add(p);
            return p;
        }

        /**
         * A mock survival player in the air, not gliding, in a floating descent (no safe ground was in reach): Slow Falling
         * and the leave to keep it; Grounded too when {@code grounded}, else it has lapsed.
         */
        ServerPlayer floater(Vec3 rel, boolean grounded) {
            ServerPlayer p = Bosses2Tests.survivalPlayer(h, rel);
            players.add(p);
            p.setOnGround(false);
            GroundedEffect.allowFloating(p);
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, BossAi.RESCUE_SLOW_FALLING, 0, false, false, true));
            if (grounded) p.addEffect(new MobEffectInstance(GroundedEffect.GROUNDED, BossAi.GROUNDED_TICKS, 0, false, false, true));
            return p;
        }

        /** A mock survival player in the air, grounded, in a safe descent: floating, or toward safe ground. */
        ServerPlayer descender(Vec3 rel, boolean floating) {
            ServerPlayer p = floater(rel, true);
            if (!floating) GroundedEffect.allowSlowFalling(p);
            return p;
        }

        /**
         * {@code t}, grounded with no safe ground in reach, only floats: no longer gliding, Grounded for its normal time
         * only (it may glide away once that ends), Slow Falling for a while in a floating descent, and not pulled at all.
         */
        void assertOnlyFloats(LivingEntity t, String what) {
            h.assertTrue(t.hasEffect(GroundedEffect.GROUNDED) && !t.isFallFlying(), what + ": grounded, no longer gliding");
            CoreTests.eq(h, BossAi.GROUNDED_TICKS, t.getEffect(GroundedEffect.GROUNDED).getDuration(), what + ": grounded for its normal time only");
            h.assertTrue(t.hasEffect(MobEffects.SLOW_FALLING) && GroundedEffect.floating(t), what + ": Slow Falling, floating down");
            h.assertTrue(t.getEffect(MobEffects.SLOW_FALLING).getDuration() <= BossAi.RESCUE_SLOW_FALLING,
                    what + ": for a while at first, " + t.getEffect(MobEffects.SLOW_FALLING).getDuration());
            h.assertTrue(t.getDeltaMovement().equals(Vec3.ZERO), what + ": not pulled at all, " + t.getDeltaMovement());
        }

        /** Sets {@code lost[0]} once {@code e} is in the air without Slow Falling. */
        void watchSlowFalling(LivingEntity e, boolean[] lost) {
            h.onEachTick(() -> {
                if (e.isAlive() && !e.onGround() && !e.hasEffect(MobEffects.SLOW_FALLING)) lost[0] = true;
            });
        }

        /**
         * {@code pig} floated past Grounded's end and its first Slow Falling: still in the air more than {@code above}
         * blocks over the ground's height, its Slow Falling renewed all the way ({@link #watchSlowFalling}), Grounded
         * lapsed.
         */
        void assertStillFloats(Pig pig, double above, boolean[] lost, String what) {
            h.assertTrue(pig.isAlive() && !pig.onGround() && pig.getY() > top() + above, what + ": still floats down, at " + h.relativeVec(pig.position()));
            h.assertFalse(lost[0], what + ": never in the air without Slow Falling");
            h.assertTrue(pig.hasEffect(MobEffects.SLOW_FALLING) && GroundedEffect.floating(pig), what + ": still in the air: still Slow Falling");
            h.assertFalse(pig.hasEffect(GroundedEffect.GROUNDED), what + ": Grounded lapsed at its normal end, so it may glide away");
        }

        /** The block under an absolute position, at the ground's height. */
        BlockState under(Vec3 abs) {
            Vec3 rel = h.relativeVec(abs);
            return h.getBlockState(new BlockPos(Mth.floor(rel.x), Y, Mth.floor(rel.z)));
        }

        /** The absolute height of the ground's top. */
        double top() {
            return h.absoluteVec(new Vec3(0, TOP, 0)).y;
        }

        /** The pull as it always was (0.5 toward the boss, 1.4 down) would bring {@code t} down off the ground. */
        void assertPullUnsafe(CelestialBoss boss, LivingEntity t) {
            Vec3 in = new Vec3(boss.getX() - t.getX(), 0, boss.getZ() - t.getZ()).normalize().scale(BossAi.PULL_IN);
            Vec3 lands = SafePushTests.flight(t.position(), new Vec3(in.x, -BossAi.PULL_DOWN, in.z), top(), 0.08, false, 0.91);
            h.assertFalse(under(lands).is(GROUND), "the old pull comes down off the ground, at " + h.relativeVec(lands));
        }

        /**
         * {@code p} is grounded and no longer glides, has Slow Falling that Grounded leaves on, is not pulled down, and its
         * flight with Slow Falling comes down on the ground.
         */
        void assertSafeDescent(ServerPlayer p, String what) {
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED) && !p.isFallFlying(), what + ": grounded, no longer gliding");
            h.assertTrue(p.hasEffect(MobEffects.SLOW_FALLING) && GroundedEffect.slowFallingAllowed(p), what + ": Slow Falling, left on");
            int slow = p.getEffect(MobEffects.SLOW_FALLING).getDuration(), grounded = p.getEffect(GroundedEffect.GROUNDED).getDuration();
            h.assertTrue(slow > 40 && slow < 120, what + ": Slow Falling for about its descent (8 blocks: some 50 ticks) and a margin, " + slow);
            h.assertTrue(grounded >= slow, what + ": grounded at least as long, " + grounded);
            h.assertTrue(v.y >= 0, what + ": not pulled down, " + v);
            Vec3 lands = SafePushTests.flight(p.position(), v, top(), 0.08, true, 0.91);
            h.assertTrue(under(lands).is(GROUND), what + ": its flight comes down on the ground, at " + h.relativeVec(lands));
        }

        /**
         * Watches {@code pig} fall: it never touches lava nor sinks below the ground's top, keeps Slow Falling while it
         * floats down grounded, and lands on the ground, where its Slow Falling and the leave to keep it go. The test
         * then cleans up and succeeds; it cleans up also when it fails, or when the pig has not landed shortly before the
         * test's time is up.
         */
        void watchLanding(Pig pig, String what) {
            boolean[] lava = {false}, sank = {false}, lostSlowFalling = {false}, done = {false};
            long deadline = h.getTick() + 180;
            h.onEachTick(() -> {
                if (done[0]) return;
                if (pig.isInLava()) lava[0] = true;
                if (pig.getY() < top() - 0.5) sank[0] = true;
                if (!pig.onGround() && pig.hasEffect(GroundedEffect.GROUNDED) && !pig.hasEffect(MobEffects.SLOW_FALLING)) lostSlowFalling[0] = true;
                boolean landed = pig.isAlive() && pig.onGround();
                if (!landed && !sank[0] && pig.isAlive() && h.getTick() < deadline) return;
                done[0] = true;
                try {
                    h.assertFalse(lava[0], what + ": never in the lava");
                    h.assertFalse(sank[0], what + ": never below the ground's top");
                    h.assertFalse(lostSlowFalling[0], what + ": Slow Falling stays while it floats down");
                    h.assertTrue(landed, what + ": lands, at " + h.relativeVec(pig.position()));
                    h.assertTrue(under(pig.position()).is(GROUND), what + ": on the ground, at " + h.relativeVec(pig.position()));
                    h.assertFalse(pig.hasEffect(MobEffects.SLOW_FALLING), what + ": its Slow Falling goes as it lands");
                    h.assertFalse(GroundedEffect.slowFallingAllowed(pig), what + ": and the leave to keep it");
                } finally {
                    cleanUp();
                }
                h.succeed();
            });
        }

        /** Runs a test's set-up and checks; when one fails, everything it built is taken away before the failure shows. */
        void guard(Runnable body) {
            try {
                body.run();
            } catch (RuntimeException | AssertionError e) {
                cleanUp();
                throw e;
            }
        }

        void cleanUp() {
            entities.forEach(Entity::discard);
            players.forEach(p -> h.getLevel().getServer().getPlayerList().remove(p));
            List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>(before.entrySet());
            for (int i = blocks.size() - 1; i >= 0; i--) h.setBlock(blocks.get(i).getKey(), blocks.get(i).getValue()); // the lava first
            before.clear();
            entities.clear();
            players.clear();
        }
    }
}
