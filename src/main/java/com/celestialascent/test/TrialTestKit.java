package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.Rush;
import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * Helpers of the B2b tests. The Trial reaches past a test's floor (an arena thousands of blocks away, players moved,
 * runs saved in the overworld's data), and FailedTestCleanup sweeps only a failed test's own area: so every test hands
 * what it puts elsewhere to {@link #afterTest}, which runs when the test ends, passed or failed.
 */
final class TrialTestKit {
    private TrialTestKit() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Runs {@code cleanup} when the test ends, passed, failed or timed out (vanilla's per-test listener). */
    static void afterTest(GameTestHelper h, Runnable cleanup) {
        h.testInfo.addListener(new GameTestListener() {
            @Override
            public void testStructureLoaded(GameTestInfo test) {}

            @Override
            public void testPassed(GameTestInfo test, GameTestRunner runner) {
                run(test);
            }

            @Override
            public void testFailed(GameTestInfo test, GameTestRunner runner) {
                run(test); // called from inside the test's tick: an exception here would crash the test server
            }

            @Override
            public void testAddedForRerun(GameTestInfo oldTest, GameTestInfo newTest, GameTestRunner runner) {}

            private void run(GameTestInfo test) {
                try {
                    cleanup.run();
                } catch (RuntimeException e) {
                    LOGGER.warn("B2b cleanup after {} failed", test.getTestName(), e);
                }
            }
        });
    }

    /** Takes the player with this UUID out of the player list, whichever instance it is now (a respawn makes a new one). */
    static void removePlayer(GameTestHelper h, UUID id) {
        var list = h.getLevel().getServer().getPlayerList();
        ServerPlayer now = list.getPlayer(id);
        if (now != null) list.remove(now);
    }

    /** A survival player (Bosses2Tests.survivalPlayer) at an absolute position, removed when the test ends. */
    static ServerPlayer player(GameTestHelper h, Vec3 at) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        p.moveTo(at.x, at.y, at.z);
        UUID id = p.getUUID();
        afterTest(h, () -> removePlayer(h, id));
        return p;
    }

    /** A survival player on the test's floor (helper coordinates), removed when the test ends. */
    static ServerPlayer playerOnFloor(GameTestHelper h, Vec3 rel) {
        return player(h, h.absoluteVec(rel));
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path);
    }

    /** The player has defeated every boss of the rush once, and won tier {@code highest} at each (0: the kills only). */
    static void unlock(ServerPlayer p, Rush rush, int highest) {
        for (ResourceLocation boss : rush.bosses()) {
            Progress.recordKill(p, boss);
            if (highest > 0) AscensionProgress.set(p, boss, highest);
        }
    }
}
