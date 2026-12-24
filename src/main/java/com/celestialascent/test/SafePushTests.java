package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.SafePush;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** {@link SafePush}: pushes that never land anyone in the void, in lava, in fire or on magma. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SafePushTests {
    private SafePushTests() {}

    /** The SafePush tests build their own ground and push past it: a batch of their own. */
    private static final String BATCH = "safe_push";

    /**
     * A push that would land in lava, in fire or on a magma block counts as unsafe, as one over the void does: it is
     * shortened to the first share that lands on plain ground ({@link SafePush#of}), still away and with its lift. Four
     * lanes of the floor, a pig at the start of each and the same push along each (1 block a tick out, 0.4 up: it lands
     * about 7 blocks out); from 4.5 to 8.5 blocks out lie a lava pool, fire on the floor and magma blocks; the last lane
     * is plain floor, where the push stays in full.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void pushNeverLandsInLavaFireOrMagma(GameTestHelper h) {
        Vec3 push = new Vec3(1.0, 0.4, 0);
        String[] lanes = {"lava", "fire", "magma", "plain"};
        Map<BlockPos, BlockState> before = new HashMap<>();
        List<Entity> pigs = new ArrayList<>();
        for (int lane = 0; lane < lanes.length; lane++) {
            int z = 3 + 3 * lane;
            for (int x = 7; x <= 10; x++) {
                BlockPos floor = new BlockPos(x, 1, z);
                before.put(floor, h.getBlockState(floor));
                before.put(floor.above(), h.getBlockState(floor.above()));
                switch (lanes[lane]) {
                    case "lava" -> h.setBlock(floor, Blocks.LAVA);
                    case "fire" -> h.setBlock(floor.above(), Blocks.FIRE);
                    case "magma" -> h.setBlock(floor, Blocks.MAGMA_BLOCK);
                    default -> { }
                }
            }
            pigs.add(h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(2.5, 2, z + 0.5)));
        }
        h.runAfterDelay(1, () -> {
            for (int lane = 0; lane < lanes.length; lane++) {
                Entity pig = pigs.get(lane);
                Vec3 from = pig.position();
                double fullX = h.relativeVec(SafePush.landing(from, push)).x;
                h.assertTrue(fullX >= 7 && fullX < 11, lanes[lane] + ": the full push lands 7 to 10 blocks out, at " + fullX);
                Vec3 safe = SafePush.of(pig, push);
                if (lanes[lane].equals("plain")) {
                    h.assertTrue(safe.equals(push), "plain floor: the full push, " + safe);
                    continue;
                }
                h.assertFalse(SafePush.landsOnGround(h.getLevel(), from, push), lanes[lane] + ": the full push is unsafe");
                h.assertTrue(safe.x > 0.05 && safe.x < push.x - 1e-6, lanes[lane] + ": a shorter push away, " + safe);
                h.assertTrue(Math.abs(safe.y - push.y) < 1e-9 && Math.abs(safe.z) < 1e-9, lanes[lane] + ": the lift kept, " + safe);
                double x = h.relativeVec(SafePush.landing(from, safe)).x;
                h.assertTrue(x < 7, lanes[lane] + ": it lands short of it, at " + x);
            }
            before.forEach(h::setBlock);
            pigs.forEach(Entity::discard);
            h.succeed();
        });
    }

    /**
     * Unsafe landing ground is a block tag, {@code celestialascent:unsafe_landing}, so the framework names no lane's
     * block: lava, fire and soul fire, magma, the Sun Herald's sun fire and campfires are in it. A landing on any of them
     * is unsafe, an unlit campfire excepted (it no longer burns: plain ground), as plain floor is safe.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void unsafeLandingIsABlockTag(GameTestHelper h) {
        for (Block b : List.of(Blocks.LAVA, Blocks.FIRE, Blocks.SOUL_FIRE, Blocks.MAGMA_BLOCK, Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE,
                com.celestialascent.stars.Stars.SUN_FIRE.get())) {
            h.assertTrue(b.defaultBlockState().is(SafePush.UNSAFE_LANDING), b + " is in #celestialascent:unsafe_landing");
        }
        h.assertFalse(Blocks.STONE.defaultBlockState().is(SafePush.UNSAFE_LANDING), "stone is not");
        Map<BlockPos, BlockState> before = new HashMap<>();
        Map<String, BlockPos> cells = new java.util.LinkedHashMap<>();
        cells.put("sun fire", new BlockPos(4, 2, 4));
        cells.put("lit campfire", new BlockPos(8, 2, 4));
        cells.put("unlit campfire", new BlockPos(12, 2, 4));
        cells.put("plain", new BlockPos(8, 2, 10));
        cells.values().forEach(c -> before.put(c, h.getBlockState(c)));
        h.setBlock(cells.get("sun fire"), com.celestialascent.stars.Stars.SUN_FIRE.get());
        h.setBlock(cells.get("lit campfire"), Blocks.CAMPFIRE.defaultBlockState());
        h.setBlock(cells.get("unlit campfire"), Blocks.CAMPFIRE.defaultBlockState().setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false));
        cells.forEach((what, c) -> {
            Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(c));
            boolean safe = SafePush.safeGround(h.getLevel(), at.x, at.z, at.y);
            boolean want = what.equals("unlit campfire") || what.equals("plain");
            h.assertTrue(safe == want, what + ": " + (want ? "safe" : "unsafe") + " to land on");
        });
        before.forEach(h::setBlock);
        h.succeed();
    }

    // ------------------------------------------------------------------ the entity-aware landing (on a platform over the void)

    /** Height of the platform blocks the void tests build (players stand one higher), above the floor template. */
    private static final int PLATFORM_Y = 20;
    /** The top of the platform blocks: where the players stand. */
    private static final double TOP = PLATFORM_Y + 1;
    private static final Block PLATFORM = Blocks.SMOOTH_STONE;

    /**
     * A victim already in the air is followed down to the ground under it, not just back to its own height. A player 1.2
     * blocks above the platform, coming down from a jump (0.3 a tick), is pushed 1 block a tick toward the edge 2.5 blocks
     * away: the plain guess ({@link SafePush#landing(Vec3, Vec3)}) has it land a tick out, on the platform, while it
     * really falls 4 ticks and comes down 3.5 blocks out, over the void. {@link SafePush#of} shortens the push to one that
     * comes down on the platform; {@link SafePush#landing(net.minecraft.world.entity.LivingEntity, Vec3)} is that flight.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void airborneVictimIsFollowedDownToTheGround(GameTestHelper h) {
        platform(h, 0, 6, 3, 7);
        ServerPlayer p = player(h, new Vec3(4.5, TOP + 1.2, 5.5), false);
        Vec3 push = new Vec3(1.0, -0.3, 0);
        try {
            h.assertTrue(SafePush.landsOnGround(h.getLevel(), p.position(), push), "the plain guess lands on the platform");
            Vec3 full = flight(p.position(), push, top(h), 0.08, false, 0.91);
            h.assertFalse(onPlatform(h, full), "the full push comes down over the void, at " + h.relativeVec(full));
            Vec3 safe = SafePush.of(p, push);
            h.assertTrue(safe.x > 0.05 && safe.x < push.x - 1e-6, "a shorter push toward the edge, " + safe);
            h.assertTrue(Math.abs(safe.y - push.y) < 1e-9, "its vertical speed kept, " + safe);
            Vec3 lands = flight(p.position(), safe, top(h), 0.08, false, 0.91);
            h.assertTrue(onPlatform(h, lands), "it comes down on the platform, at " + h.relativeVec(lands));
            Vec3 predicted = SafePush.landing(p, safe);
            h.assertTrue(predicted.distanceTo(lands) < 1e-6, "SafePush.landing follows that flight, " + predicted + " vs " + lands);
        } finally {
            clear(h, p, 0, 12, 3, 9);
        }
        h.succeed();
    }

    /**
     * Slow Falling (standard kit over the void) and the gravity attribute are part of the flight. Two players stand on the
     * platform 5.5 blocks from its edge, one with Slow Falling, and get the same push (0.6 out, 0.5 up): the one without
     * lands 4.9 blocks out, on the platform, and keeps the push; the one with it floats a quarter farther, over the edge,
     * and its push is shortened until it lands on the platform, both with and without the first tick's ground friction.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void slowFallingFloatsFartherAndIsScaled(GameTestHelper h) {
        platform(h, 0, 5, 3, 9);
        ServerPlayer plain = player(h, new Vec3(0.5, TOP, 4.5), true);
        ServerPlayer slow = player(h, new Vec3(0.5, TOP, 8.5), true);
        slow.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200));
        Vec3 push = new Vec3(0.6, 0.5, 0);
        try {
            Vec3 plainLands = SafePush.landing(plain, push), slowLands = SafePush.landing(slow, push);
            h.assertTrue(slowLands.x - slow.getX() > (plainLands.x - plain.getX()) * 1.2,
                    "Slow Falling floats farther, " + (slowLands.x - slow.getX()) + " vs " + (plainLands.x - plain.getX()));
            Vec3 slowFlight = flight(slow.position(), push, top(h), 0.08, true, 0.91);
            h.assertTrue(slowLands.distanceTo(slowFlight) < 1e-6, "as vanilla floats it down, " + slowLands + " vs " + slowFlight);
            h.assertTrue(SafePush.of(plain, push).equals(push), "without it: the full push");
            Vec3 safe = SafePush.of(slow, push);
            h.assertTrue(safe.x > 0.05 && safe.x < push.x - 1e-6, "with it: a shorter push, " + safe);
            for (double first : new double[]{0.91, 0.546}) {
                Vec3 lands = flight(slow.position(), safe, top(h), 0.08, true, first);
                h.assertTrue(onPlatform(h, lands), "it lands on the platform (first tick " + first + "), at " + h.relativeVec(lands));
            }
        } finally {
            clear(h, plain, 0, 12, 3, 9);
            h.getLevel().getServer().getPlayerList().remove(slow);
        }
        h.succeed();
    }

    /**
     * Both the far and the near landing need ground. A player standing on the platform is pushed (1.2 out, 0.42 up)
     * across a bay, 4.5 to 7.5 blocks out: with air drag from the first tick it lands 9 blocks out, on the far shore (all
     * the plain guess checks), but from the ground the first tick keeps only 0.546 of the speed and it comes down 5.9
     * blocks out, in the bay. The push is shortened until both land on the near shore.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void nearLandingInABayIsScaled(GameTestHelper h) {
        platform(h, 0, 4, 3, 7);
        platform(h, 8, 12, 3, 7);
        ServerPlayer p = player(h, new Vec3(0.5, TOP, 5.5), true);
        Vec3 push = new Vec3(1.2, 0.42, 0);
        try {
            h.assertTrue(SafePush.landsOnGround(h.getLevel(), p.position(), push), "the far landing is on the far shore");
            Vec3 near = flight(p.position(), push, top(h), 0.08, false, 0.546);
            h.assertFalse(onPlatform(h, near), "the near one is in the bay, at " + h.relativeVec(near));
            Vec3 safe = SafePush.of(p, push);
            h.assertTrue(safe.x > 0.05 && safe.x < push.x - 1e-6, "a shorter push, " + safe);
            for (double first : new double[]{0.91, 0.546}) {
                Vec3 lands = flight(p.position(), safe, top(h), 0.08, false, first);
                h.assertTrue(onPlatform(h, lands) && h.relativeVec(lands).x < 5,
                        "it lands on the near shore (first tick " + first + "), at " + h.relativeVec(lands));
            }
        } finally {
            clear(h, p, 0, 12, 3, 9);
        }
        h.succeed();
    }

    /**
     * Water flowing off an edge into the void is no ground: only a water source is water to fall into (or ground under
     * flowing water). Past the platform's edge lie flowing water in one lane and water sources in the other, nothing under
     * either; a push that lands in it (0.8 out, 0.42 up: 6 blocks out) is shortened over the flowing water and kept over
     * the sources.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH, skyAccess = true)
    public static void flowingWaterOffAnEdgeIsNoGround(GameTestHelper h) {
        platform(h, 0, 5, 3, 9);
        BlockState flowing = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 2);
        for (int x = 6; x <= 9; x++) {
            h.setBlock(new BlockPos(x, PLATFORM_Y, 4), flowing);
            h.setBlock(new BlockPos(x, PLATFORM_Y, 8), Blocks.WATER);
        }
        ServerPlayer overFlowing = player(h, new Vec3(0.5, TOP, 4.5), true);
        ServerPlayer overSource = player(h, new Vec3(0.5, TOP, 8.5), true);
        Vec3 push = new Vec3(0.8, 0.42, 0);
        try {
            h.assertFalse(h.getBlockState(new BlockPos(6, PLATFORM_Y, 4)).getFluidState().isSource(), "the water there flows");
            double out = h.relativeVec(SafePush.landing(overFlowing, push)).x;
            h.assertTrue(out >= 6 && out < 10, "the full push lands in the water, at " + out);
            Vec3 safe = SafePush.of(overFlowing, push);
            h.assertTrue(safe.x > 0.05 && safe.x < push.x - 1e-6, "over flowing water: a shorter push, " + safe);
            h.assertTrue(h.relativeVec(SafePush.landing(overFlowing, safe)).x < 6, "landing on the platform");
            h.assertTrue(SafePush.of(overSource, push).equals(push), "over water sources: the full push");
        } finally {
            clear(h, overFlowing, 0, 12, 3, 9);
            h.getLevel().getServer().getPlayerList().remove(overSource);
        }
        h.succeed();
    }

    /**
     * {@link SafePush#knockback} is vanilla's knockback made safe. On the floor (wide ground) a pig gets exactly the
     * velocity vanilla's {@code knockback} gives an identical pig, its own velocity untouched; a direction of next to
     * nothing becomes a random one, the full strength away; a knockback resistance of 1 leaves the velocity as it is.
     * Near the platform's edge a player knocked toward the void gets a shorter knockback that lands on the platform.
     * {@link SafePush#keptOnGround} judges where a grounded player's drift comes to rest ({@code v / (1 - f)} ahead), not
     * one tick ahead: 0.35 from the edge on smooth stone (f 0.546), 0.2 a tick toward it would carry 0.44 and off, so it
     * is cut to 3/4 (0.15: 0.33 ahead), though one tick of it (0.2) would still stand on the platform; 0.1 a tick (0.22
     * ahead) stays whole.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH, skyAccess = true)
    public static void knockbackIsVanillasMadeSafe(GameTestHelper h) {
        var pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(8.5, 2, 8.5));
        var twin = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(3.5, 2, 12.5));
        h.runAfterDelay(5, () -> {
            h.assertTrue(pig.onGround() && twin.onGround(), "the pigs stand on the floor");
            Vec3 still = pig.getDeltaMovement();
            Vec3 v = SafePush.knockback(pig, 0.8, -1, -0.5);
            twin.knockback(0.8, -1, -0.5);
            h.assertTrue(v.distanceTo(twin.getDeltaMovement()) < 1e-9, "vanilla's knockback, " + v + " vs " + twin.getDeltaMovement());
            h.assertTrue(pig.getDeltaMovement().equals(still), "and the pig's own velocity is untouched");
            Vec3 random = SafePush.knockback(pig, 0.5, 0, 0);
            h.assertTrue(Math.abs(random.horizontalDistance() - 0.5) < 1e-6, "no direction: a random one, in full, " + random);
            var resistance = pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
            resistance.setBaseValue(1);
            h.assertTrue(SafePush.knockback(pig, 0.8, -1, 0).equals(still), "full resistance: no knockback");
            resistance.setBaseValue(0);
            pig.discard();
            twin.discard();

            platform(h, 0, 6, 3, 7);
            ServerPlayer p = player(h, new Vec3(4.5, TOP, 5.5), true);
            try {
                Vec3 k = SafePush.knockback(p, 1.0, -1, 0); // vanilla: 1 a tick toward +x, 0.4 up, past the edge 2.5 out
                h.assertTrue(k.x > 0.05 && k.x < 1 - 1e-6 && Math.abs(k.y - 0.4) < 1e-9, "near the edge: shorter, with the lift, " + k);
                for (double first : new double[]{0.91, 0.546}) {
                    Vec3 lands = flight(p.position(), k, top(h), 0.08, false, first);
                    h.assertTrue(onPlatform(h, lands), "it lands on the platform (first tick " + first + "), at " + h.relativeVec(lands));
                }
                p.moveTo(h.absoluteVec(new Vec3(6.65, TOP, 5.5)));   // 0.35 from the platform's +x edge (x 7)
                p.setOnGround(true);
                h.assertTrue(onPlatform(h, p.position().add(0.2, 0, 0)), "one tick of the drift still stands on the platform");
                Vec3 kept = SafePush.keptOnGround(p, new Vec3(0.2, 0, 0));
                h.assertTrue(Math.abs(kept.x - 0.15) < 1e-9 && kept.y == 0 && kept.z == 0,
                        "a drift that would carry off is cut to 3/4 of it, where it comes to rest on the platform: " + kept);
                h.assertTrue(SafePush.keptOnGround(p, new Vec3(0.1, 0, 0)).equals(new Vec3(0.1, 0, 0)),
                        "a drift that comes to rest on the platform stays whole");
            } finally {
                clear(h, p, 0, 12, 3, 9);
            }
            h.succeed();
        });
    }

    /** Fills platform blocks (test height {@link #PLATFORM_Y}) from x0 to x1 and z0 to z1. */
    private static void platform(GameTestHelper h, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) h.setBlock(new BlockPos(x, PLATFORM_Y, z), PLATFORM);
        }
    }

    /** Removes the player and everything at platform height from x0 to x1 and z0 to z1. */
    private static void clear(GameTestHelper h, ServerPlayer p, int x0, int x1, int z0, int z1) {
        h.getLevel().getServer().getPlayerList().remove(p);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) h.setBlock(new BlockPos(x, PLATFORM_Y, z), Blocks.AIR);
        }
    }

    /** A mock survival player at a test position, on ground or not (mock players have no physics of their own). */
    private static ServerPlayer player(GameTestHelper h, Vec3 rel, boolean onGround) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(rel));
        p.setOnGround(onGround);
        return p;
    }

    /** The absolute height of the platform's top. */
    private static double top(GameTestHelper h) {
        return h.absoluteVec(new Vec3(0, TOP, 0)).y;
    }

    /** Whether there is a platform block under an absolute position. */
    private static boolean onPlatform(GameTestHelper h, Vec3 abs) {
        Vec3 rel = h.relativeVec(abs);
        return h.getBlockState(new BlockPos(Mth.floor(rel.x), PLATFORM_Y, Mth.floor(rel.z))).is(PLATFORM);
    }

    /**
     * Where a living thing pushed with {@code v} from {@code from} comes down to the height {@code ground}, in vanilla's
     * air (LivingEntity.travel), written out here apart from SafePush: each tick it moves, then its vertical speed loses
     * the gravity {@code g} (with Slow Falling at most 0.01 when the tick began falling) and keeps 0.98, its horizontal
     * speed keeps 0.91 ({@code first} on the first tick). At most 100 ticks.
     */
    static Vec3 flight(Vec3 from, Vec3 v, double ground, double g, boolean slowFalling, double first) {
        double x = from.x, y = from.y, z = from.z, vx = v.x, vy = v.y, vz = v.z;
        for (int t = 0; t < 100; t++) {
            double pull = slowFalling && vy <= 0 ? Math.min(g, 0.01) : g;
            x += vx;
            y += vy;
            z += vz;
            if (y <= ground) break;
            vy = (vy - pull) * 0.98;
            vx *= t == 0 ? first : 0.91;
            vz *= t == 0 ? first : 0.91;
        }
        return new Vec3(x, Math.max(y, ground), z);
    }
}
