package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.gametest.framework.RetryOptions;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * {@link FailedTestCleanup}: what a failed GameTest leaves behind is gone once it fails. A deliberately failing test
 * cannot be part of the green suite, so the cleanup is checked twice: called directly, through the listener the hook put
 * on this very test, and on the real failure path, a nested test that fails for real while the outer one watches. The
 * nested tests are no part of the run (no reporter listens to them), so their failure does not count.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FailedTestCleanupTests {
    private FailedTestCleanupTests() {}

    private static final String BATCH = "test_cleanup";
    /**
     * How far above the outer test the nested ones are built (blocks): beyond its cleanup's reach and every other test's,
     * with their own ground and air around them (the grid has every test at the same height).
     */
    private static final int LIFT = 100;
    /** The grid's step from one test to the next in a row: a 16-block floor and 5 blocks between. */
    private static final int NEXT_IN_ROW = 21;

    /** A Frost Titan without an intro or AI, standing in the floor at the relative position. */
    private static CelestialBoss boss(GameTestHelper h, Vec3 at) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // monsters leave at once in peaceful
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), at);
        boss.skipIntro();
        boss.setNoAi(true);
        return boss;
    }

    /** One of the boss's minions, without AI, at the relative position. */
    private static BossMinion minion(GameTestHelper h, CelestialBoss boss, Vec3 at) {
        BossMinion m = Titans.FROST_SHARDLING.get().create(h.getLevel());
        Vec3 pos = h.absoluteVec(at);
        m.moveTo(pos.x, pos.y, pos.z, 0, 0);
        m.setBoss(boss);
        m.setNoAi(true);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    /** The GameTest framework's own mock player, moved to the relative position. */
    @SuppressWarnings("removal")
    private static ServerPlayer mockPlayer(GameTestHelper h, Vec3 at) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.moveTo(h.absoluteVec(at));
        return p;
    }

    private static boolean inPlayerList(ServerPlayer p) {
        return p.getServer().getPlayerList().getPlayer(p.getUUID()) != null;
    }

    private static void assertGone(GameTestHelper h, Entity e, String what) {
        h.assertTrue(e.isRemoved(), what + " is removed (" + e.getRemovalReason() + ")");
        if (e instanceof ServerPlayer p) h.assertFalse(inPlayerList(p), what + " is out of the player list");
    }

    /** What a test left, if it is still there: the boss discarded, the players out of the player list. */
    private static void sweep(List<? extends Entity> left) {
        for (Entity e : left) {
            if (e instanceof ServerPlayer p) p.getServer().getPlayerList().remove(p);
            else if (!e.isRemoved()) e.discard();
        }
    }

    /**
     * A test of its own on a floor whose north-west corner is {@code at}, run by the real GameTest ticker as the
     * framework runs one (GameTestRunner's in-place spawner, then the ticker), but known to no runner or reporter.
     */
    private static GameTestInfo nested(GameTestHelper h, String name, BlockPos at, int maxTicks, Consumer<GameTestHelper> body) {
        TestFunction function = new TestFunction("test_cleanup_nested", name, h.testInfo.getStructureName(), Rotation.NONE,
                maxTicks, 0L, false, body);
        GameTestInfo info = new GameTestInfo(function, Rotation.NONE, h.getLevel(), RetryOptions.noRetries());
        info.setNorthWestCorner(at);
        info.prepareTestStructure().placeStructure().startExecution(0);
        GameTestTicker.SINGLETON.add(info);
        return info;
    }

    /**
     * The cleanup a failed test gets, called as the framework calls it: through the listener the hook attached to this
     * test, which never asked for it. Afterwards the test's boss, its minion, a pig on its floor and both kinds of test
     * player (the framework's mock player and a survival one) are gone, the players out of the player list too, and the
     * sky is clear (rain and thunder set in the same tick, so no other test sees them).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void cleanupTakesTheTestsBossMinionAndPlayers(GameTestHelper h) {
        CelestialBoss boss = boss(h, new Vec3(8.5, 1, 11.5));
        BossMinion minion = minion(h, boss, new Vec3(4.5, 2, 11.5));
        Entity pig = h.spawn(EntityType.PIG, new Vec3(12.5, 2, 4.5));
        ServerPlayer survival = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ServerPlayer mock = mockPlayer(h, new Vec3(4.5, 2, 4.5));
        h.runAfterDelay(2, () -> {
            try {
                GameTestListener cleanup = h.testInfo.getListeners().filter(l -> l == FailedTestCleanup.LISTENER).findFirst().orElse(null);
                h.assertTrue(cleanup != null, "the failure cleanup listens to every test, this one too");
                ServerLevel level = h.getLevel();
                level.setWeatherParameters(0, 6000, true, true);
                level.setRainLevel(1);
                level.setThunderLevel(1);
                try {
                    cleanup.testFailed(h.testInfo, null);
                    h.assertFalse(level.isRaining() || level.isThundering() || level.getLevelData().isRaining(),
                            "the sky is clear after the cleanup");
                } finally {
                    CoreTests.clearWeather(level);
                }
                assertGone(h, boss, "the boss");
                assertGone(h, minion, "its minion");
                assertGone(h, pig, "a vanilla mob on the floor");
                assertGone(h, survival, "the survival player");
                assertGone(h, mock, "the framework's mock player");
            } finally {
                sweep(List.of(boss, minion, pig, survival, mock));
            }
            h.succeed();
        });
    }

    /**
     * A mob of this mod that loads from disk in the GameTest server is a leftover of an earlier test or run (a boss carried
     * into a chunk outside its test's loaded ground by a teleport, a blink or a throw is unloaded and saved with that
     * chunk, past its test's own discard and succeed()'s sweep, and came back later beside another test): it is dropped
     * as it loads ({@link FailedTestCleanup#dropsOnLoad}). Not a freshly spawned one, not a vanilla mob, and not one of
     * this session's own (it joined fresh this session) loading inside the ground of a test still running (a test's own
     * reload). One of an earlier run is dropped wherever it loads, inside a new test's bounds too.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void leftoverMobsDropAsTheyLoad(GameTestHelper h) {
        CelestialBoss boss = boss(h, new Vec3(8.5, 1, 11.5));
        Entity pig = h.spawn(EntityType.PIG, new Vec3(4.5, 2, 4.5));
        net.minecraft.world.phys.AABB running = h.getBounds();
        net.minecraft.world.phys.AABB elsewhere = running.move(200, 0, 0);
        h.assertTrue(FailedTestCleanup.dropsOnLoad(boss, true, true, List.of(elsewhere)), "one of this session's from disk, no running test there: dropped");
        h.assertFalse(FailedTestCleanup.dropsOnLoad(boss, true, true, List.of(running)), "one of this session's from disk inside a running test: kept");
        h.assertTrue(FailedTestCleanup.dropsOnLoad(boss, true, false, List.of(running)), "an earlier run's from disk inside a running test: dropped");
        h.assertFalse(FailedTestCleanup.dropsOnLoad(boss, false, false, List.of(elsewhere)), "a fresh boss: kept");
        h.assertFalse(FailedTestCleanup.dropsOnLoad(pig, true, false, List.of(elsewhere)), "a vanilla mob from disk: kept");
        boss.discard();
        pig.discard();
        h.succeed();
    }

    /**
     * {@code from}, or farther along +x (300 blocks a step) where a test running now holds ground there: batches run side
     * by side, laid out in an order that changes with the suite, so a fixed far point can land on another test's ground.
     */
    private static Vec3 farFromEveryTest(ServerLevel level, Vec3 from) {
        Vec3 far = from;
        for (int k = 0; k < 20; k++) {
            Vec3 at = far;
            if (FailedTestCleanup.runningGround(level).stream().noneMatch(g -> g.inflate(32).contains(at))) return at;
            far = far.add(300, 0, 0);
        }
        return far;
    }

    /**
     * The join itself, as a chunk load posts it: a boss of an earlier run (a UUID that never joined fresh this session)
     * loading from disk inside this very test's bounds is dropped, its join cancelled; this test's own boss (it joined
     * fresh) loading again there is kept, and so is it far away in an area this test holds
     * ({@link FailedTestCleanup#holdGround}), outside the test's bounds.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void staleMobsDropEvenInsideATest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CelestialBoss own = boss(h, new Vec3(8.5, 1, 11.5)); // joined fresh
        CompoundTag saved = own.saveWithoutId(new CompoundTag());
        CelestialBoss stale = Titans.FROST_TITAN.get().create(level); // never joined: an earlier run's
        Vec3 inside = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        stale.moveTo(inside.x, inside.y, inside.z, 0, 0);
        h.assertTrue(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(stale, level, true)).isCanceled(),
                "an earlier run's boss loading inside this test's bounds is dropped");
        CelestialBoss again = Titans.FROST_TITAN.get().create(level);
        again.load(saved); // the same UUID
        h.assertFalse(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(again, level, true)).isCanceled(),
                "this session's boss loading again inside its test is kept");
        Vec3 far = farFromEveryTest(level, h.absoluteVec(new Vec3(8.5, 2, 8.5)).add(600, 0, 0));
        again.moveTo(far.x, far.y, far.z, 0, 0);
        h.assertTrue(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(again, level, true)).isCanceled(),
                "far from every test's ground: dropped");
        FailedTestCleanup.holdGround(h, new AABB(far, far).inflate(24));
        h.assertFalse(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(again, level, true)).isCanceled(),
                "in an area the test holds: kept");
        own.discard();
        h.succeed();
    }

    /**
     * Not only mobs: anything else a chunk saves (an item frame, a boat) that loads from disk inside the ground of a test
     * still running and never joined fresh this session is an earlier run's leftover, and is dropped as it loads (its
     * join cancelled, so the chunk saves it no more). The GameTest world is kept between runs and the Trial tests' far
     * grids lie at the same places every run, so a thing left in a slot came back into the next test there: an earlier
     * run's item frame on the colosseum's pillar kept TrialRunTests.pauseSparesThePlayersThings' own from hanging. This
     * session's own (it joined fresh) loading again there is kept, and so is an earlier run's thing far from every test's
     * ground (no test there for it to come into); a player is never dropped.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void staleThingsDropInsideATestsGround(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos wall = h.absolutePos(new BlockPos(4, 2, 4));
        net.minecraft.world.entity.decoration.ItemFrame staleFrame =
                new net.minecraft.world.entity.decoration.ItemFrame(level, wall, net.minecraft.core.Direction.NORTH); // never joined: an earlier run's
        h.assertTrue(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(staleFrame, level, true)).isCanceled(),
                "an earlier run's item frame loading inside this test's bounds is dropped");
        Entity staleBoat = EntityType.BOAT.create(level);
        Vec3 inside = h.absoluteVec(new Vec3(8.5, 2, 4.5));
        staleBoat.moveTo(inside.x, inside.y, inside.z, 0, 0);
        h.assertTrue(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(staleBoat, level, true)).isCanceled(),
                "an earlier run's boat loading inside this test's bounds is dropped");
        Entity own = h.spawn(EntityType.BOAT, new Vec3(10.5, 2, 10.5)); // joined fresh
        CompoundTag saved = own.saveWithoutId(new CompoundTag());
        Entity again = EntityType.BOAT.create(level);
        again.load(saved); // the same UUID
        h.assertFalse(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(again, level, true)).isCanceled(),
                "this session's boat loading again inside its test is kept");
        Vec3 far = farFromEveryTest(level, h.absoluteVec(new Vec3(8.5, 2, 8.5)).add(600, 0, 0));
        staleBoat.moveTo(far.x, far.y, far.z, 0, 0);
        h.assertFalse(NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(staleBoat, level, true)).isCanceled(),
                "an earlier run's boat far from every test's ground is kept: no test there");
        h.assertFalse(FailedTestCleanup.dropsOnLoad(staleFrame, false, false, List.of(h.getBounds())), "a fresh frame: kept");
        own.discard();
        h.succeed();
    }

    /**
     * A held area far from the grid keeps the mob a chunk unload saved there (the island tests, forced chunks, the ruins
     * far away): a boss stood 600 blocks off in a held chunk, the chunk let go so it unloads (the boss saved with it),
     * then loaded again; the same boss comes back from disk. A held area is let go as its test is done: a nested test
     * holds one, which counts as running ground while it runs and no more once it passed.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1500, batch = BATCH)
    public static void heldGroundKeepsItsReloadedMob(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(8, 2, 8)).offset(600, 0, 0);
        net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(at);
        BlockPos mid = new BlockPos(chunk.getMiddleBlockX(), at.getY(), chunk.getMiddleBlockZ());
        AABB held = new AABB(mid).inflate(24, 400, 24);
        FailedTestCleanup.holdGround(h, held);
        AABB nestedHeld = held.move(0, 0, 300);
        GameTestInfo[] holder = {null};
        java.util.UUID[] id = {null};
        int[] step = {0};
        long[] wait = {0};
        h.onEachTick(() -> {
            long now = level.getGameTime();
            switch (step[0]) {
                case 0 -> { // the far chunk loaded, a boss on it
                    level.setChunkForced(chunk.x, chunk.z, true);
                    level.getChunk(chunk.x, chunk.z);
                    CelestialBoss far = Titans.FROST_TITAN.get().create(level);
                    far.moveTo(mid.getX() + 0.5, at.getY() + 40, mid.getZ() + 0.5, 0, 0);
                    far.setNoAi(true);
                    far.setNoGravity(true);
                    far.skipIntro();
                    far.setPersistenceRequired();
                    level.addFreshEntity(far);
                    id[0] = far.getUUID();
                    level.setChunkForced(chunk.x, chunk.z, false);
                    wait[0] = now + 600;
                    AABB b = h.getBounds();
                    holder[0] = nested(h, "cleanup_holder", BlockPos.containing(b.minX, b.minY + LIFT, b.minZ), 400,
                            n -> FailedTestCleanup.holdGround(n, nestedHeld));
                    step[0] = 1;
                }
                case 1 -> { // the chunk unloads, the boss with it; the nested test holds its area meanwhile
                    if (holder[0].hasStarted() && !holder[0].isDone()) {
                        h.assertTrue(FailedTestCleanup.runningGround(level).contains(nestedHeld), "a running test's held area is running ground");
                        holder[0].succeed();
                    }
                    if (level.getEntity(id[0]) != null) {
                        if (now > wait[0]) h.fail("the far chunk did not unload");
                        return;
                    }
                    level.setChunkForced(chunk.x, chunk.z, true);
                    wait[0] = now + 600;
                    step[0] = 2;
                }
                case 2 -> { // loaded again: the boss comes back from disk
                    if (level.getEntity(id[0]) == null) {
                        if (now > wait[0]) h.fail("the boss saved in the held area did not come back from disk");
                        return;
                    }
                    h.assertTrue(holder[0].isDone(), "the nested test is done");
                    h.assertFalse(FailedTestCleanup.runningGround(level).contains(nestedHeld), "a done test's held area is let go");
                    level.getEntity(id[0]).discard();
                    level.setChunkForced(chunk.x, chunk.z, false);
                    step[0] = 3;
                    h.succeed();
                }
                default -> {}
            }
        });
    }

    /**
     * The real failure path: a nested test fails (an assertion thrown from its body, as any test fails) after making a
     * boss, its minion, a second boss thrown 12 blocks off its floor, a survival player and a mock player. By the time
     * the outer test looks, all five are gone and both players are out of the player list. A second nested test, running
     * one grid step away (inside the cleanup's margin) since before the failure, keeps its boss and its player.
     * <p>
     * Timed by the nested tests themselves, not by this test's ticks: a test starts only once its chunks tick entities,
     * which for fresh chunks can take many ticks (the late-ticking boss of PHASE3.md). The failing test fails only once
     * the second one has started, and the outer test looks once the failure is in.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void aFailedTestCleansUpAfterItself(GameTestHelper h) {
        AABB bounds = h.getBounds();
        BlockPos above = BlockPos.containing(bounds.minX, bounds.minY + LIFT, bounds.minZ);
        List<Entity> made = new ArrayList<>();
        List<Entity> bystanders = new ArrayList<>();
        GameTestInfo bystander = nested(h, "cleanup_bystander", above.east(NEXT_IN_ROW), 400, n -> {
            bystanders.add(boss(n, new Vec3(8.5, 1, 11.5)));
            bystanders.add(Bosses2Tests.survivalPlayer(n, new Vec3(8.5, 2, 4.5)));
        });
        boolean[] failNow = {false};
        GameTestInfo failing = nested(h, "cleanup_failing", above, 300, n -> {
            CelestialBoss boss = boss(n, new Vec3(8.5, 1, 11.5));
            made.add(boss);
            made.add(minion(n, boss, new Vec3(4.5, 2, 11.5)));
            CelestialBoss thrown = boss(n, new Vec3(8.5, 2, -12.5)); // thrown off its floor, held in the air
            thrown.setNoGravity(true);
            made.add(thrown);
            made.add(Bosses2Tests.survivalPlayer(n, new Vec3(8.5, 2, 4.5)));
            made.add(mockPlayer(n, new Vec3(4.5, 2, 4.5)));
            n.onEachTick(() -> {
                if (bystander.hasStarted() && !failNow[0]) {
                    failNow[0] = true;
                    n.fail("deliberate failure of a nested test (FailedTestCleanupTests): the outer test checks its cleanup");
                }
            });
        });
        boolean[] checked = {false};
        h.onEachTick(() -> {
            if (checked[0] || !failing.isDone()) return;
            checked[0] = true;
            try {
                h.assertTrue(failing.hasFailed(), "the nested test failed");
                CoreTests.eq(h, 5, made.size(), "things the failing test made");
                assertGone(h, made.get(0), "the failed test's boss");
                assertGone(h, made.get(1), "its minion");
                assertGone(h, made.get(2), "its boss thrown off the floor");
                assertGone(h, made.get(3), "its survival player");
                assertGone(h, made.get(4), "its mock player");
                h.assertTrue(bystander.getListeners().anyMatch(l -> l == FailedTestCleanup.LISTENER),
                        "the cleanup listens to the second nested test too");
                h.assertTrue(bystander.hasStarted() && !bystander.isDone(), "the second nested test still runs");
                CoreTests.eq(h, 2, bystanders.size(), "things the running test made");
                h.assertTrue(bystanders.get(0).isAlive(), "a running neighbour's boss is left alone");
                h.assertTrue(inPlayerList((ServerPlayer) bystanders.get(1)), "a running neighbour's player is left alone");
            } finally {
                if (!bystander.isDone()) bystander.succeed();
                sweep(made);
                sweep(bystanders);
                CoreTests.clearWeather(h.getLevel());
            }
            h.succeed();
        });
    }
}
