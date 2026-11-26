package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Timed, tagged and stacked arena edits (after the Frost Titan pilot): a layer ends by itself at its expiry, also with
 * its boss unloaded and after the arena data is saved and read back; a group is found by its tag; and an ended layer
 * gives back the one under it (a wall over frozen ground melts back to the frozen ground), the original only at the end.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaTimedTests {
    private ArenaTimedTests() {}

    private static final String BATCH = "boss_arena_timed";
    private static final BlockState ICE = Blocks.ICE.defaultBlockState();
    private static final BlockState PACKED = Blocks.PACKED_ICE.defaultBlockState();

    /** A frost titan in the floor without an intro and without attacks of its own; no target. */
    private static CelestialBoss boss(GameTestHelper h, int x) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(x, 1, 11));
        boss.skipIntro();
        for (BossAttack a : boss.moveset()) boss.setCooldown(a, 100_000);
        return boss;
    }

    /** Six stone blocks of the floor: x 1 to 3, z 1 to 2. */
    private static List<BlockPos> floor(GameTestHelper h) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 2; z++) out.add(h.absolutePos(new BlockPos(x, 1, z)));
        }
        return out;
    }

    private static void allAre(GameTestHelper h, List<BlockPos> positions, Block block, String what) {
        for (BlockPos p : positions) {
            BlockState s = h.getLevel().getBlockState(p);
            if (!s.is(block)) h.fail(what + ": " + p + " is " + s + ", expected " + block);
        }
    }

    /** A tagged layer ends by itself at its expiry; a plain edit beside it stays until the boss goes. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = BATCH)
    public static void timedEditExpires(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        List<BlockPos> floor = floor(h);
        BlockPos plain = h.absolutePos(new BlockPos(5, 1, 1));
        long[] at = {0};
        h.runAfterDelay(2, () -> {
            at[0] = h.getLevel().getGameTime();
            for (BlockPos p : floor) h.assertTrue(boss.arena().set(p, ICE, "test_timed", at[0] + 20), "the timed edit at " + p);
            h.assertTrue(boss.arena().set(plain, ICE), "the plain edit");
        });
        h.runAfterDelay(12, () -> {
            allAre(h, floor, Blocks.ICE, "before the expiry");
            CoreTests.eq(h, 6, boss.arena().positions("test_timed").size(), "the group found by its tag");
        });
        h.runAfterDelay(25, () -> {
            allAre(h, floor, Blocks.STONE, "after the expiry");
            CoreTests.eq(h, List.of(), boss.arena().positions("test_timed"), "the group after the expiry");
            h.assertTrue(h.getLevel().getBlockState(plain).is(Blocks.ICE), "the plain edit stays");
            CoreTests.eq(h, 1, boss.arena().count(), "edits left");
            boss.discard();
            h.assertTrue(h.getLevel().getBlockState(plain).is(Blocks.STONE), "the plain edit goes with the boss");
            h.succeed();
        });
    }

    /** The level's own tick ends a timed layer: it ends on time with its boss unloaded (as a chunk unload leaves it). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void expiryWithTheBossUnloaded(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        List<BlockPos> floor = floor(h);
        h.runAfterDelay(2, () -> {
            long now = h.getLevel().getGameTime();
            for (BlockPos p : floor) boss.arena().set(p, ICE, "test_timed", now + 15);
            boss.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // remove() is not called: the edits stay
            allAre(h, floor, Blocks.ICE, "the arena after the boss unloaded");
        });
        h.runAfterDelay(20, () -> {
            allAre(h, floor, Blocks.STONE, "the timed edits ended without their boss");
            CoreTests.eq(h, 0, ArenaEditData.get(h.getLevel()).count(boss.getUUID()), "records left");
            h.succeed();
        });
    }

    /**
     * Tag and expiry are saved: the arena data written out and read back (the in-memory copy dropped) still finds the group
     * by its tag, and ends it at its expiry. In a batch of its own: it swaps the level's arena data.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = BATCH + "_reload")
    public static void timedEditsSurviveAReload(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        List<BlockPos> floor = floor(h);
        ServerLevel level = h.getLevel();
        h.runAfterDelay(2, () -> {
            long now = level.getGameTime();
            for (BlockPos p : floor) boss.arena().set(p, ICE, "test_timed", now + 30);
            ArenaEditData before = ArenaEditData.get(level);
            CompoundTag data = before.save(new CompoundTag(), level.registryAccess());
            level.getDataStorage().set(ArenaEditData.NAME, ArenaEditData.load(data, level.registryAccess()));
            h.assertTrue(ArenaEditData.get(level) != before, "a fresh copy of the arena data");
            CoreTests.eq(h, 6, ArenaEditData.get(level).positions(level, boss.getUUID(), "test_timed").size(), "the group by its tag after the reload");
        });
        h.runAfterDelay(20, () -> allAre(h, floor, Blocks.ICE, "before the expiry"));
        h.runAfterDelay(36, () -> {
            allAre(h, floor, Blocks.STONE, "the read-back edits ended at their expiry");
            CoreTests.eq(h, 0, boss.arena().count(), "edits left");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * Layers stack: a timed wall block over the boss's snow layer melts back to the snow, not to the air before it; a lower
     * layer that ends under a later one changes nothing in the world; two timed layers end in turn; the original comes back
     * only when the boss goes.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = BATCH)
    public static void layersStack(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        ServerLevel level = h.getLevel();
        BlockPos snow = h.absolutePos(new BlockPos(3, 2, 3)); // air above the floor
        BlockPos under = h.absolutePos(new BlockPos(5, 1, 3)); // floor stone
        BlockPos twice = h.absolutePos(new BlockPos(7, 1, 3)); // floor stone
        h.runAfterDelay(2, () -> {
            long now = level.getGameTime();
            h.assertTrue(boss.arena().set(snow, Blocks.SNOW.defaultBlockState()), "the frozen ground (plain)");
            h.assertTrue(boss.arena().set(snow, PACKED, "test_wall", now + 15), "a wall over it (timed)");
            h.assertTrue(boss.arena().set(under, ICE, "test_wall", now + 15), "a timed layer");
            h.assertTrue(boss.arena().set(under, Blocks.AIR.defaultBlockState()), "a plain layer over it (an opening)");
            h.assertTrue(boss.arena().set(twice, ICE, "test_long", now + 30), "a long timed layer");
            h.assertTrue(boss.arena().set(twice, PACKED, "test_short", now + 15), "a short timed layer over it");
            h.assertTrue(level.getBlockState(snow).is(Blocks.PACKED_ICE) && level.getBlockState(under).isAir()
                    && level.getBlockState(twice).is(Blocks.PACKED_ICE), "the top layers stand");
        });
        h.runAfterDelay(22, () -> {
            h.assertTrue(level.getBlockState(snow).is(Blocks.SNOW), "the wall melted back to the snow, " + level.getBlockState(snow));
            h.assertTrue(level.getBlockState(under).isAir(), "the opening over an ended layer stays");
            h.assertTrue(level.getBlockState(twice).is(Blocks.ICE), "the short layer gave back the long one");
        });
        h.runAfterDelay(36, () -> {
            h.assertTrue(level.getBlockState(twice).is(Blocks.STONE), "the long layer gave back the original");
            CoreTests.eq(h, 2, boss.arena().count(), "records left (the snow, the opening)");
            boss.discard();
            h.assertTrue(level.getBlockState(snow).isAir() && level.getBlockState(under).is(Blocks.STONE), "the originals with the boss's end");
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            level.setBlock(snow, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }
}
