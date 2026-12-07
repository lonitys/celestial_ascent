package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialItems;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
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

    /** Each test's own far grid (decision K: one origin per test, so tests never overlap): ids below. */
    static final int K_ARENA = 0, K_FROST = 1, K_TIDE = 2, K_STORM = 3, K_MAGMA = 4, K_SENTINEL = 5, K_COLOSSUS = 6, K_VOID = 7,
            K_SERAPH = 8, K_LEVIATHAN = 9, K_HERALD = 10, K_STALE = 11;

    /** Test {@code k}'s grid: origins 8192 blocks apart, C at y 151 (the floor's top at 150), far from the GameTest grid. */
    static TrialArena.Grid grid(int k) {
        return new TrialArena.Grid(new BlockPos(20_000 + k * 8192, 151, 20_000));
    }

    /**
     * The colosseum at slot 0 of test {@code k}'s grid, force-loaded and ticking entities, held as the test's ground and
     * taken away when the test ends. Returns its centre C. Its floor's top is checked to be Trial Stone under C and 8 and
     * 16 out on the four axes (Task 11 fix), where the bosses edit it: the Frost and Magma tests ask that their freeze and
     * cracks act on Trial Stone, so a template with another floor fails here, at the start, not on that other block.
     */
    static BlockPos arena(GameTestHelper h, int k) {
        BlockPos c = grid(k).centre(0);
        ServerLevel level = h.getLevel();
        h.assertTrue(TrialArena.place(level, c), "the colosseum's template placed");
        TrialArena.force(level, c, true);
        CoreTests.untilTheyTick(level, c.getX() >> 4, c.getZ() >> 4, 2); // the forced 6 x 6 runs from -3 to +2: radius 2 checks only forced chunks
        FailedTestCleanup.holdGround(h, TrialArena.box(c));
        afterTest(h, () -> clearArena(level, c));
        List<BlockPos> tops = new ArrayList<>(List.of(c.below()));
        for (int r : new int[]{8, 16}) {
            for (Direction d : Direction.Plane.HORIZONTAL) tops.add(c.relative(d, r).below());
        }
        for (BlockPos top : tops) {
            h.assertTrue(level.getBlockState(top).is(TrialItems.TRIAL_STONE.get()), "the floor's top is trial stone at C + " + top.subtract(c)
                    + ", not " + level.getBlockState(top));
        }
        return c;
    }

    /** Takes an arena away: every entity in its box but players, every block of the template's box, its chunks let go. */
    static void clearArena(ServerLevel level, BlockPos c) {
        TrialArena.sweep(level, c);
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(c))) e.discard();
        for (ExperienceOrb o : level.getEntitiesOfClass(ExperienceOrb.class, TrialArena.box(c))) o.discard();
        BlockPos from = c.offset(TrialArena.OFFSET);
        BlockPos to = from.offset(TrialArena.SIZE.getX() - 1, TrialArena.SIZE.getY() - 1, TrialArena.SIZE.getZ() - 1);
        BlockState air = Blocks.AIR.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            if (!level.getBlockState(p).isAir()) level.setBlock(p, air, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        TrialArena.force(level, c, false);
    }

    /** The player has defeated every boss of the rush once, and won tier {@code highest} at each (0: the kills only). */
    static void unlock(ServerPlayer p, Rush rush, int highest) {
        for (ResourceLocation boss : rush.bosses()) {
            Progress.recordKill(p, boss);
            if (highest > 0) AscensionProgress.set(p, boss, highest);
        }
    }
}
