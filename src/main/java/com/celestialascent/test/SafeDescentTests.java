package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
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
     * the shore, never touching the lava; a gliding player stops gliding, gets Slow Falling, is not pulled down, and its
     * flight comes down on the shore.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH, skyAccess = true)
    public static void flierOverLavaComesDownOnTheShore(GameTestHelper h) {
        Rig rig = new Rig(h);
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
    }

    /**
     * The same over the void: three blocks out from the edge of ground that floats over a hole down through the floor
     * and the world below it, the boss on the ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH, skyAccess = true)
    public static void flierOverTheVoidComesDownOnTheGround(GameTestHelper h) {
        Rig rig = new Rig(h);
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
    }

    /**
     * Over safe ground nothing changes: a gliding player 8 blocks above ground, with Slow Falling of its own and a safe
     * descent left from an earlier hit, is pulled exactly as before (0.5 toward the boss, 1.4 down), loses its Slow
     * Falling and gets none.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH, skyAccess = true)
    public static void flierOverGroundIsPulledAsBefore(GameTestHelper h) {
        Rig rig = new Rig(h);
        rig.ground(0, 15, 0, 15);
        CelestialBoss boss = rig.boss(new Vec3(2.5, TOP, 2.5));
        ServerPlayer p = rig.glider(new Vec3(10.5, TOP + HIGH, 8.5));
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600));
        GroundedEffect.allowSlowFalling(p, 600);
        try {
            BossAi.groundTarget(boss, p);
            Vec3 in = new Vec3(boss.getX() - p.getX(), 0, boss.getZ() - p.getZ()).normalize().scale(BossAi.PULL_IN);
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.distanceTo(new Vec3(in.x, -BossAi.PULL_DOWN, in.z)) < 1e-9, "the pull as before, " + v);
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED) && !p.isFallFlying(), "grounded, no longer gliding");
            h.assertFalse(p.hasEffect(MobEffects.SLOW_FALLING), "its Slow Falling is gone");
            h.assertFalse(GroundedEffect.slowFallingAllowed(p), "and none may come back");
        } finally {
            rig.cleanUp();
        }
        h.succeed();
    }

    /**
     * With no safe ground in reach (a lava sea reaching farther than {@link BossAi#RESCUE_RADIUS} all round), the flier is
     * not pulled down at all: Slow Falling, no velocity, still in the air.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "safe_descent_sea", skyAccess = true)
    public static void flierOverALavaSeaOnlyFloats(GameTestHelper h) {
        Rig rig = new Rig(h);
        int r = BossAi.RESCUE_RADIUS + 1;
        rig.lavaPool(7 - r, 7 + r, 7 - r, 7 + r);
        CelestialBoss boss = rig.boss(new Vec3(7.5 - r - 3, TOP, 7.5));
        ServerPlayer p = rig.glider(new Vec3(7.5, TOP + HIGH, 7.5));
        try {
            BossAi.groundTarget(boss, p);
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED) && !p.isFallFlying(), "grounded, no longer gliding");
            h.assertTrue(p.hasEffect(MobEffects.SLOW_FALLING), "Slow Falling");
            h.assertTrue(p.getDeltaMovement().equals(Vec3.ZERO), "not pulled at all, " + p.getDeltaMovement());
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

        /** Nothing from x0 to x1 and z0 to z1, from above the floor down through the world to its bottom: the void. */
        void voidHole(int x0, int x1, int z0, int z1) {
            int bottom = h.getLevel().getMinBuildHeight() - h.absolutePos(BlockPos.ZERO).getY();
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    for (int y = 9; y >= bottom; y--) set(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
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

        /** A mock survival player gliding with an elytra. */
        ServerPlayer glider(Vec3 rel) {
            ServerPlayer p = Bosses2Tests.survivalPlayer(h, rel);
            p.setOnGround(false);
            p.startFallFlying();
            p.setDeltaMovement(0.8, -0.3, 0.2);
            players.add(p);
            return p;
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
            h.assertTrue(v.y >= 0, what + ": not pulled down, " + v);
            Vec3 lands = SafePushTests.flight(p.position(), v, top(), 0.08, true, 0.91);
            h.assertTrue(under(lands).is(GROUND), what + ": its flight comes down on the ground, at " + h.relativeVec(lands));
        }

        /**
         * Watches {@code pig} fall: it never touches lava nor sinks below the ground's top, keeps Slow Falling while it
         * floats down grounded, and lands on the ground; then the test cleans up and succeeds.
         */
        void watchLanding(Pig pig, String what) {
            boolean[] lava = {false}, sank = {false}, lostSlowFalling = {false};
            h.onEachTick(() -> {
                if (pig.isInLava()) lava[0] = true;
                if (pig.getY() < top() - 0.5) sank[0] = true;
                if (!pig.onGround() && pig.hasEffect(GroundedEffect.GROUNDED) && !pig.hasEffect(MobEffects.SLOW_FALLING)) lostSlowFalling[0] = true;
            });
            h.succeedWhen(() -> {
                h.assertFalse(lava[0], what + ": never in the lava");
                h.assertFalse(sank[0], what + ": never below the ground's top");
                h.assertFalse(lostSlowFalling[0], what + ": Slow Falling stays while it floats down");
                h.assertTrue(pig.isAlive() && pig.onGround(), what + ": lands, at " + h.relativeVec(pig.position()));
                h.assertTrue(under(pig.position()).is(GROUND), what + ": on the ground, at " + h.relativeVec(pig.position()));
                cleanUp();
            });
        }

        void cleanUp() {
            entities.forEach(Entity::discard);
            players.forEach(p -> h.getLevel().getServer().getPlayerList().remove(p));
            List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>(before.entrySet());
            for (int i = blocks.size() - 1; i >= 0; i--) h.setBlock(blocks.get(i).getKey(), blocks.get(i).getValue()); // the lava first
            before.clear();
        }
    }
}
