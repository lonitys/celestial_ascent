package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.mojang.logging.LogUtils;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Cleans up after a GameTest that fails or times out, as {@link GameTestInfo#succeed()} does for one that passes.
 *
 * <p><b>Why.</b> {@code succeed()} discards the entities in the test's bounds; {@code fail()} discards nothing, and a
 * failed test never reaches its own {@code cleanUp}/{@code done}. Its boss kept its AI, its minions lived on and its test
 * players stayed in the player list, keeping that ground loaded and ticking for the rest of the run. Batches run one
 * after another in a fixed order, and the server's {@code StructureGridSpawner} never clears old ground, so after one
 * real failure the neighbouring batches' tests broke the same way every run ({@code colossus_ambush}, then
 * {@code colossus_ambush_throw}, {@code colossus_guards}, {@code sovereign_unmaking_persist}): one failure read as a
 * cascade of flakes.
 *
 * <p><b>What.</b> {@link #cleanUp} discards everything but players in the failed test's bounds (what {@code succeed()}
 * discards), then this mod's entities (bosses, minions, their projectiles) and the test players ({@link #isTestPlayer})
 * up to {@link #MARGIN} blocks around them, since bosses wander and throw; the players leave the player list. It clears
 * the weather (the Storm Titan's thunderstorm), as {@link CoreTests#clearWeather} does. The ground of a test still
 * running is left alone (its bounds, {@link #GUARD} blocks wider and {@link #MARGIN} higher and lower): a batch's tests
 * run side by side, and sweeping a running neighbour would start the very cascade this stops. What a test made cannot be
 * traced back to it (tests spawn through the helper and through the level, bosses summon minions, test players appear
 * at the world spawn and are moved), so the cleanup goes by place; a test player never moved from the world spawn
 * stays, far from every test. Passing tests are not touched: they clean up after themselves.
 *
 * <p><b>How it hooks in, and why this way.</b> Vanilla's per-test hook is a {@link GameTestListener} on the
 * {@link GameTestInfo}, told of every failure, timeouts included ({@code GameTestInfo.tick}). Nothing hands a mod the
 * tests as they are made: NeoForge 21.1 has no GameTest lifecycle event (only {@code RegisterGameTestsEvent}), and
 * {@code GameTestServer} builds its {@code GameTestRunner} and starts it in one go (a {@code GameTestBatchListener}
 * would come too late for the first batch). Wrapping the shared helpers would need every test to opt in (tests call
 * {@code h.spawn} and {@code makeMockServerPlayerInLevel} directly), and {@code GlobalTestReporter} has room for one
 * reporter only (taking it would take the failure log's place) and hears only a flaky test's last failure. So every
 * server tick, before the ticker runs ({@link ServerTickEvent.Pre}; the ticker runs in
 * {@code MinecraftServer.tickChildren}), {@link #attach} puts {@link #LISTENER} on each test in
 * {@code GameTestTicker.SINGLETON} that lacks it (the access transformer opens the ticker's list). Tests enter the
 * ticker in {@code GameTestRunner.runBatch} (reruns too), and one added during a tick (a {@code /test} command) runs
 * none of its code on that tick (the grid spawner waits for the chunks first, the in-place one starts a tick later), so
 * every test has the listener before it can fail. The same list tells the cleanup which tests are still running.
 *
 * <p><b>Ground far from the grid.</b> A test's ground is its bounds and a little round them. A test that puts mobs far
 * from its grid spot and waits (an island high over its floor, a home 50 blocks off, forced chunks round it, a ruin
 * thousands of blocks away) holds that area too ({@link #holdGround}) until it is done.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class FailedTestCleanup {
    private FailedTestCleanup() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Blocks around a failed test's bounds in which bosses, minions and test players are taken as its own. */
    static final double MARGIN = 32;
    /**
     * Blocks beside a running test's bounds that stay its ground (a boss knocked a little past the floor's edge); less
     * than half the grid's 5-block gap, so two tests' ground never meets.
     */
    static final double GUARD = 2;

    /** Cleans up after the test it is told failed; the rest is a no-op (passing tests clean up after themselves). */
    static final GameTestListener LISTENER = new GameTestListener() {
        @Override
        public void testStructureLoaded(GameTestInfo test) {}

        @Override
        public void testPassed(GameTestInfo test, GameTestRunner runner) {
            HELD.remove(test);
        }

        @Override
        public void testFailed(GameTestInfo test, GameTestRunner runner) {
            // Called from inside the test's tick: an exception here would crash the test server.
            try {
                cleanUp(test);
            } catch (RuntimeException e) {
                LOGGER.warn("Could not clean up after the failed test {}", test.getTestName(), e);
            } finally {
                HELD.remove(test);
            }
        }

        @Override
        public void testAddedForRerun(GameTestInfo oldTest, GameTestInfo newTest, GameTestRunner runner) {
            // The rerun enters the ticker like any test, and attach finds it there.
        }
    };

    /** Areas tests hold as their ground while they run ({@link #holdGround}), by test. Server thread only. */
    private static final Map<GameTestInfo, List<AABB>> HELD = new IdentityHashMap<>();
    /**
     * UUIDs of the entities a chunk can save (no player) that joined a level fresh (not loaded from disk) this server
     * session. Server thread only.
     */
    private static final Set<UUID> FRESH = new HashSet<>();

    /**
     * Holds {@code area} as ground of the helper's test while it runs, besides its bounds: for a test that puts mobs far
     * from its grid spot and waits (an island built high over the floor, a home 50 blocks off, forced chunks round the
     * floor, a ruin thousands of blocks away). A mob of this mod that loads from disk there is kept ({@link #dropLeftovers},
     * if it joined fresh this session), a failed neighbour's cleanup leaves the area alone, and the test's own failure
     * sweeps it too ({@link #cleanUp}). Released as the test is done, however it ended.
     */
    public static void holdGround(GameTestHelper h, AABB area) {
        HELD.computeIfAbsent(h.testInfo, t -> new ArrayList<>()).add(area);
    }

    /**
     * Leftovers from disk. A boss a test carried out of its loaded ground (a teleport home 50 blocks off, a blink, a
     * throw) into a chunk that is not loaded is unloaded and saved with that chunk at once: the test's own discard then
     * hits an instance already gone, and {@code succeed()}'s sweep never sees it. The same goes for one left standing just
     * outside the sweep when the run ends. It comes back whenever a later test (often a later run: the GameTest world is
     * kept) loads that chunk, and fights there (a Sentinel Construct was found 2 blocks off an old floor). So in the
     * GameTest server a mob of this mod that loads from disk is dropped as it loads (its join cancelled, so it is not
     * saved again) unless it is one of this session's own (it joined fresh this session: a test's mob that a chunk unload
     * saved) and loads in the ground of a test still running ({@link #dropsOnLoad}). A mob of an earlier run is dropped
     * wherever it loads, also inside a new test's bounds (where it would fight that test).
     * <p>Anything else a chunk saves (an item frame, a boat, an armor stand, a vanilla mob) that an earlier run left comes
     * back the same way, and the Trial tests' far grids lie at the same places every run: an earlier run's item frame on
     * the colosseum's pillar loaded with its slot and kept TrialRunTests.pauseSparesThePlayersThings' own frame from
     * hanging there. So such a thing loading from disk inside the ground of a test still running is dropped too, unless
     * it joined fresh this session (a test's own, saved by a chunk unload and loaded again). Elsewhere it is left alone:
     * no test runs there for it to come into. The cheap checks come first: most joins are fresh, or nothing a chunk saves.
     */
    @SubscribeEvent
    public static void dropLeftovers(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || !GameTestHooks.isGametestServer() || !(e.getLevel() instanceof ServerLevel level)) return;
        Entity ent = e.getEntity();
        if (ent instanceof Player || !ent.getType().canSerialize()) return; // never saved with a chunk: never a leftover
        if (!e.loadedFromDisk()) {
            FRESH.add(ent.getUUID());
            return;
        }
        boolean fresh = FRESH.contains(ent.getUUID());
        if (fresh && !(ent instanceof net.minecraft.world.entity.Mob && isOurs(ent))) return; // this session's thing: kept anywhere
        if (!dropsOnLoad(ent, true, fresh, runningGround(level))) return;
        e.setCanceled(true);
        LOGGER.info("Dropped a leftover {} loaded from disk at {} ({})", EntityType.getKey(ent.getType()), ent.position(),
                fresh ? "no test runs there" : "not of this session");
    }

    /**
     * Whether an entity joining the level is a leftover to drop: a mob of this mod ({@link #isOurs}: a boss, a minion, a
     * guard) loaded from disk that did not join fresh this session ({@code fresh}: an earlier run's), or that loads
     * outside every {@code running} test's ground; anything else but a player loaded from disk that did not join fresh
     * this session and loads inside a {@code running} test's ground (an earlier run's thing coming into that test).
     */
    static boolean dropsOnLoad(Entity e, boolean loadedFromDisk, boolean fresh, List<AABB> running) {
        if (!loadedFromDisk || e instanceof Player) return false;
        Vec3 at = e.position();
        boolean inRunning = running.stream().anyMatch(g -> g.contains(at));
        if (e instanceof net.minecraft.world.entity.Mob && isOurs(e)) return !fresh || !inRunning;
        return !fresh && inRunning;
    }

    /**
     * The ground of every test still running in that level: its bounds ({@link #GUARD} wider, {@link #MARGIN} higher and
     * lower) and the areas it holds ({@link #holdGround}).
     */
    static List<AABB> runningGround(ServerLevel level) {
        return runningGround(level, null);
    }

    /** {@link #runningGround(ServerLevel)} without the test {@code except}. Drops what finished tests still held. */
    private static List<AABB> runningGround(ServerLevel level, GameTestInfo except) {
        HELD.keySet().removeIf(GameTestInfo::isDone);
        List<AABB> out = new ArrayList<>();
        for (GameTestInfo t : GameTestTicker.SINGLETON.testInfos) {
            if (t == except || t.isDone() || t.getLevel() != level) continue;
            out.addAll(HELD.getOrDefault(t, List.of()));
            if (t.getStructureBlockPos() == null) continue;
            try {
                out.add(t.getStructureBounds().inflate(GUARD, MARGIN, GUARD));
            } catch (RuntimeException ex) {
                // Its structure block is not there: it has no ground yet.
            }
        }
        return out;
    }

    /** The session is over: nothing it held or spawned counts for the next one. */
    @SubscribeEvent
    public static void sessionEnds(ServerStoppedEvent e) {
        HELD.clear();
        FRESH.clear();
    }

    /** Puts {@link #LISTENER} on every test the GameTest ticker runs, before the ticker runs them this tick. */
    @SubscribeEvent
    public static void attach(ServerTickEvent.Pre e) {
        if (!GameTestHooks.isGametestEnabled()) return;
        for (GameTestInfo test : GameTestTicker.SINGLETON.testInfos) {
            if (test.getListeners().noneMatch(l -> l == LISTENER)) test.addListener(LISTENER);
        }
    }

    /** What the listener does for a failed test (see the class comment); the weather is cleared whatever happens. */
    static void cleanUp(GameTestInfo failed) {
        ServerLevel level = failed.getLevel();
        try {
            AABB bounds = failed.getStructureBounds();
            AABB own = bounds.inflate(1); // what succeed() sweeps
            List<AABB> reach = new ArrayList<>(HELD.getOrDefault(failed, List.of())); // the far ground it held, too
            reach.add(bounds.inflate(MARGIN));
            List<AABB> running = runningGround(level, failed); // (drops what done tests held: read its own first)
            for (Entity e : level.getEntitiesOfClass(Entity.class, own, e -> !(e instanceof Player))) discard(e);
            for (AABB r : reach) {
                for (Entity e : level.getEntitiesOfClass(Entity.class, r, e -> isOurs(e) || isTestPlayer(e))) {
                    Vec3 at = e.position();
                    if (!own.contains(at) && running.stream().anyMatch(g -> g.contains(at))) continue; // a running test's
                    if (e instanceof ServerPlayer p) level.getServer().getPlayerList().remove(p);
                    else discard(e);
                }
            }
        } finally {
            CoreTests.clearWeather(level);
        }
    }

    /** One of this mod's entities: a boss, a minion, a projectile or anything else of its own. */
    private static boolean isOurs(Entity e) {
        return CelestialAscent.MODID.equals(EntityType.getKey(e.getType()).getNamespace());
    }

    /**
     * A test's player: no network behind it. The framework's mock players and {@code Bosses2Tests.survivalPlayer} sit on
     * an {@link EmbeddedChannel}; a real player never does.
     */
    static boolean isTestPlayer(Entity e) {
        return e instanceof ServerPlayer p && p.connection != null && p.connection.getConnection().channel() instanceof EmbeddedChannel;
    }

    private static void discard(Entity e) {
        AiRuleTests.unpin(e); // a pinned boss would stay in the pin map
        if (!e.isRemoved()) e.discard();
    }
}
