package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

    /**
     * The boss's water taken in by a player's block (a slab put into it is waterlogged by it) goes with the record: the
     * timed water ends with its boss unloaded (as a chunk unload leaves it), the slab stays (the player's block) and is
     * dry; a plain stone block put into the water beside it stays as it was. Without that the slab would pour the boss's
     * water out for ever.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 60, batch = BATCH)
    public static void bossWaterInAPlayersBlockGoesWithIt(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        BlockPos slab = h.absolutePos(new BlockPos(2, 2, 2)), stone = h.absolutePos(new BlockPos(3, 2, 2));
        // a pool for the water: walls round both cells, so nothing flows while it stands
        List<BlockPos> walls = new ArrayList<>();
        for (BlockPos c : List.of(slab, stone)) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = c.relative(d);
                if (!n.equals(slab) && !n.equals(stone) && !walls.contains(n)) walls.add(n);
            }
        }
        h.runAfterDelay(2, () -> {
            for (BlockPos w : walls) h.getLevel().setBlockAndUpdate(w, Blocks.STONE_BRICKS.defaultBlockState());
            long now = h.getLevel().getGameTime();
            for (BlockPos c : List.of(slab, stone)) h.assertTrue(boss.arena().set(c, Blocks.WATER.defaultBlockState(), "test_water", now + 15), "the boss's water at " + c);
            h.getLevel().setBlockAndUpdate(slab, Blocks.STONE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true));
            h.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
            boss.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        });
        h.runAfterDelay(24, () -> {
            BlockState s = h.getLevel().getBlockState(slab);
            h.assertTrue(s.is(Blocks.STONE_SLAB), "the player's slab stays: " + s);
            h.assertTrue(s.getFluidState().isEmpty(), "the slab gave the boss's water back: " + s);
            h.assertTrue(h.getLevel().getBlockState(stone).is(Blocks.STONE), "the plain block put there stays");
            CoreTests.eq(h, 0, ArenaEditData.get(h.getLevel()).count(boss.getUUID()), "records left");
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos c : List.of(slab, stone)) h.getLevel().setBlock(c, Blocks.AIR.defaultBlockState(), quiet);
            for (BlockPos w : walls) h.getLevel().setBlock(w, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    /**
     * Ending a group early ({@code expire}) with part of it in an unloaded chunk: the loaded part ends at once, the part
     * that was away ends as its chunk loads again, long before its own expiry (a tide drained early must not stand on
     * there with its wall gone beside it). The chunk lies far from every test; the boss's home is moved next to it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = BATCH + "_unloaded")
    public static void earlyEndInAnUnloadedChunkEndsAsItLoads(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        boss.setNoAi(true);
        ServerLevel level = h.getLevel();
        BlockPos near = h.absolutePos(new BlockPos(8, 6, 8)).offset(-4096, 0, 4096);
        net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(near);
        BlockPos far = new BlockPos(chunk.getMiddleBlockX(), near.getY(), chunk.getMiddleBlockZ());
        BlockPos here = h.absolutePos(new BlockPos(2, 1, 2));
        int[] step = {0};
        long[] waitUntil = {0};
        h.onEachTick(() -> {
            long now = level.getGameTime();
            switch (step[0]) {
                case 0 -> { // the far chunk loaded, a long-lived block there and one here, both in one group
                    level.setChunkForced(chunk.x, chunk.z, true);
                    level.getChunk(chunk.x, chunk.z);
                    boss.setHome(far);
                    h.assertTrue(level.getBlockState(far).isAir(), "air at the far spot, " + level.getBlockState(far));
                    h.assertTrue(boss.arena().set(far, ICE, "test_early", now + 100_000), "the edit in the far chunk");
                    boss.setHome(here);
                    h.assertTrue(boss.arena().set(here, ICE, "test_early", now + 100_000), "the edit here");
                    level.setChunkForced(chunk.x, chunk.z, false);
                    waitUntil[0] = now + 250;
                    step[0] = 1;
                }
                case 1 -> { // wait for it to unload
                    if (level.isLoaded(far)) {
                        if (now >= waitUntil[0]) h.fail("the far chunk did not unload");
                        return;
                    }
                    boss.arena().expire("test_early");
                    h.assertTrue(level.getBlockState(here).is(Blocks.STONE), "the loaded part ended at once: " + level.getBlockState(here));
                    CoreTests.eq(h, 1, boss.arena().count(), "the part away is still recorded");
                    level.setChunkForced(chunk.x, chunk.z, true);
                    step[0] = 2;
                }
                case 2 -> { // loading again: the part away ends a tick after the load
                    if (!level.isLoaded(far)) return;
                    waitUntil[0] = now + 3;
                    step[0] = 3;
                }
                case 3 -> {
                    if (now < waitUntil[0]) return;
                    h.assertTrue(level.getBlockState(far).isAir(), "the part away ended as its chunk loaded, " + level.getBlockState(far));
                    CoreTests.eq(h, 0, boss.arena().count(), "records left");
                    level.setChunkForced(chunk.x, chunk.z, false);
                    boss.discard();
                    step[0] = 4;
                    h.succeed();
                }
                default -> {}
            }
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
     * A change to the timed layers in the tick just before an expiry (another wall rising, another boss's arena restored)
     * does not skip that expiry. The change has the expiry index recomputed on the next level tick, the very tick the
     * layer is due: it must still count it. (The cause of the old flake of {@link #layersStack} and
     * {@link #timedEditExpires}: a neighbouring test's edit one tick before their expiry left their layers standing.) In
     * a batch of its own, so no other test's expiry ends the layer by chance.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH + "_edge")
    public static void aChangeJustBeforeAnExpiryKeepsIt(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        ServerLevel level = h.getLevel();
        BlockPos due = h.absolutePos(new BlockPos(2, 1, 6));
        BlockPos other = h.absolutePos(new BlockPos(4, 1, 6));
        long[] at = {0};
        h.runAfterDelay(2, () -> {
            at[0] = level.getGameTime() + 10;
            h.assertTrue(boss.arena().set(due, ICE, "test_due", at[0]), "the timed edit");
        });
        h.runAfterDelay(11, () -> {
            CoreTests.eq(h, at[0] - 1, level.getGameTime(), "the game time one tick before the expiry");
            h.assertTrue(boss.arena().set(other, ICE, "test_other", at[0] + 100), "a timed change one tick before the expiry");
        });
        h.runAfterDelay(13, () -> {
            h.assertTrue(level.getBlockState(due).is(Blocks.STONE), "the layer ended on time, " + level.getBlockState(due));
            CoreTests.eq(h, List.of(), boss.arena().positions("test_due"), "the group after its expiry");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The lossless rule at an expiry: where a player built over a timed layer, the player's block stays and the original
     * drops as an item (nothing is lost, nothing is overwritten); where a player broke the boss's block, the original comes
     * back. Either way the record goes.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void playerBlockOverATimedLayerIsKept(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        ServerLevel level = h.getLevel();
        BlockPos built = h.absolutePos(new BlockPos(2, 1, 13)); // dirt under the boss's ice, then a player's planks
        BlockPos broken = h.absolutePos(new BlockPos(4, 1, 13)); // dirt under the boss's ice, which a player mines
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        h.runAfterDelay(2, () -> {
            level.setBlock(built, Blocks.DIRT.defaultBlockState(), quiet);
            level.setBlock(broken, Blocks.DIRT.defaultBlockState(), quiet);
            long expires = level.getGameTime() + 10;
            h.assertTrue(boss.arena().set(built, ICE, "test_timed", expires), "the timed layer the player builds over");
            h.assertTrue(boss.arena().set(broken, ICE, "test_timed", expires), "the timed layer the player breaks");
        });
        h.runAfterDelay(5, () -> {
            level.setBlock(built, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL); // a player builds over it
            level.setBlock(broken, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL); // a player mines the ice
        });
        h.runAfterDelay(16, () -> {
            h.assertTrue(level.getBlockState(built).is(Blocks.OAK_PLANKS), "the player's block stays, " + level.getBlockState(built));
            h.assertTrue(level.getBlockState(broken).is(Blocks.DIRT), "the original is back where the player broke the ice, " + level.getBlockState(broken));
            List<net.minecraft.world.entity.item.ItemEntity> drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(built).inflate(1.5), e -> e.getItem().is(net.minecraft.world.item.Items.DIRT));
            CoreTests.eq(h, 1, drops.size(), "the original dropped as an item where the player built");
            CoreTests.eq(h, 0, boss.arena().count(), "records left");
            drops.forEach(Entity::discard);
            level.setBlock(built, Blocks.STONE.defaultBlockState(), quiet);
            level.setBlock(broken, Blocks.STONE.defaultBlockState(), quiet);
            boss.discard();
            h.succeed();
        });
    }

    /**
     * A layer that falls due while its chunk is unloaded ends as the chunk loads again. The chunk lies far from every test
     * (so nothing else keeps it loaded); the boss's home is moved next to it, so the edit is within its reach. The test
     * loads it, puts a timed block into the air there, lets the chunk unload, waits past the expiry (the record waits
     * too), loads it again and sees the air back.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = BATCH + "_unloaded")
    public static void expiryInAnUnloadedChunkEndsAsItLoads(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        boss.setNoAi(true); // its home moves far away: no anti-cheese pull back there
        ServerLevel level = h.getLevel();
        BlockPos near = h.absolutePos(new BlockPos(8, 6, 8)).offset(4096, 0, 4096);
        net.minecraft.world.level.ChunkPos chunk = new net.minecraft.world.level.ChunkPos(near);
        // In the middle of its chunk: every side of it is in the same chunk (set() takes an unloaded side for lava).
        BlockPos far = new BlockPos(chunk.getMiddleBlockX(), near.getY(), chunk.getMiddleBlockZ());
        int[] step = {0};
        long[] expires = {0}, waitUntil = {0};
        h.onEachTick(() -> {
            long now = level.getGameTime();
            switch (step[0]) {
                case 0 -> { // load the far chunk and put the timed block there
                    level.setChunkForced(chunk.x, chunk.z, true);
                    level.getChunk(chunk.x, chunk.z);
                    boss.setHome(far);
                    h.assertTrue(level.getBlockState(far).isAir(), "air at the far spot, " + level.getBlockState(far));
                    expires[0] = now + 60;
                    h.assertTrue(boss.arena().set(far, ICE, "test_far", expires[0]), "the timed edit in the far chunk");
                    level.setChunkForced(chunk.x, chunk.z, false);
                    step[0] = 1;
                }
                case 1 -> { // wait for it to unload, well before the expiry
                    if (level.isLoaded(far)) {
                        if (now >= expires[0] - 10) h.fail("the far chunk did not unload before the expiry");
                        return;
                    }
                    step[0] = 2;
                }
                case 2 -> { // past the expiry, unloaded: the record waits for the chunk
                    if (now < expires[0] + 5) return;
                    h.assertFalse(level.isLoaded(far), "the far chunk stays unloaded");
                    CoreTests.eq(h, 1, boss.arena().count(), "the due record waits for its chunk");
                    level.setChunkForced(chunk.x, chunk.z, true);
                    step[0] = 3;
                }
                case 3 -> { // loading again: the expiry ends the layer a tick after the load
                    if (!level.isLoaded(far)) return;
                    waitUntil[0] = now + 3;
                    step[0] = 4;
                }
                case 4 -> {
                    if (now < waitUntil[0]) return;
                    h.assertTrue(level.getBlockState(far).isAir(), "the expired layer ended as its chunk loaded, " + level.getBlockState(far));
                    CoreTests.eq(h, 0, boss.arena().count(), "records left");
                    level.setChunkForced(chunk.x, chunk.z, false);
                    boss.discard();
                    step[0] = 5;
                    h.succeed();
                }
                default -> {}
            }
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

    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Walls a cell above the floor in on its four sides with {@code block} (stone: no water flows out; air: cleaned up). */
    private static void walls(GameTestHelper h, BlockPos cell, Block block) {
        for (Direction d : Direction.Plane.HORIZONTAL) h.getLevel().setBlock(cell.relative(d), block.defaultBlockState(), QUIET);
    }

    /**
     * Ice that forms from the boss's water is still the boss's: a source the cold freezes into ice (vanilla's
     * tickPrecipitation freezes edge sources in cold biomes) and one a player's Frost Walker turns into frosted ice end
     * with the water layer, and the original comes back, with no water and no ice left. (The ice used to count as a
     * player's block: it stayed, the record went, and it later melted into a water source no record knew.) Each source
     * sits in a stone basin, so no water flows out.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void iceFromAWaterLayerEndsWithIt(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        ServerLevel level = h.getLevel();
        BlockPos iced = h.absolutePos(new BlockPos(2, 2, 6)), frosted = h.absolutePos(new BlockPos(5, 2, 6)); // air above the floor
        h.runAfterDelay(2, () -> {
            walls(h, iced, Blocks.STONE);
            walls(h, frosted, Blocks.STONE);
            long expires = level.getGameTime() + 10;
            h.assertTrue(boss.arena().set(iced, WATER, "test_tide", expires), "the water layer the cold freezes");
            h.assertTrue(boss.arena().set(frosted, WATER, "test_tide", expires), "the water layer a Frost Walker crosses");
        });
        h.runAfterDelay(5, () -> {
            level.setBlock(iced, ICE, Block.UPDATE_ALL); // the cold freezes the source
            level.setBlock(frosted, Blocks.FROSTED_ICE.defaultBlockState(), Block.UPDATE_ALL); // a Frost Walker crosses it
        });
        h.runAfterDelay(16, () -> {
            for (BlockPos p : List.of(iced, frosted)) {
                BlockState s = level.getBlockState(p);
                h.assertTrue(s.isAir(), "the original (air) is back, no water and no ice: " + p + " is " + s);
            }
            CoreTests.eq(h, 0, boss.arena().count(), "records left");
            for (BlockPos p : List.of(iced, frosted)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
                walls(h, p, Blocks.AIR);
            }
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The ice rule is only for ice and frosted ice over the boss's water: a player's other block over a water layer
     * (planks, packed ice) stays at the expiry and the record goes, as over any layer; and ice a player put over a layer
     * that is not water (the boss's packed ice) stays too, with the original dropped as an item (lossless).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void playerBlocksOverAWaterLayerAreKept(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        ServerLevel level = h.getLevel();
        BlockPos planks = h.absolutePos(new BlockPos(2, 2, 6)), packed = h.absolutePos(new BlockPos(5, 2, 6)); // water layers
        BlockPos dry = h.absolutePos(new BlockPos(3, 1, 9)); // floor stone under the boss's packed ice: no water layer
        h.runAfterDelay(2, () -> {
            walls(h, planks, Blocks.STONE);
            walls(h, packed, Blocks.STONE);
            long expires = level.getGameTime() + 10;
            h.assertTrue(boss.arena().set(planks, WATER, "test_tide", expires), "the water layer a player builds planks over");
            h.assertTrue(boss.arena().set(packed, WATER, "test_tide", expires), "the water layer a player puts packed ice over");
            h.assertTrue(boss.arena().set(dry, PACKED, "test_tide", expires), "the layer that is not water");
        });
        h.runAfterDelay(5, () -> {
            level.setBlock(planks, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(packed, PACKED, Block.UPDATE_ALL);
            level.setBlock(dry, ICE, Block.UPDATE_ALL);
        });
        h.runAfterDelay(16, () -> {
            h.assertTrue(level.getBlockState(planks).is(Blocks.OAK_PLANKS), "the planks stay, " + level.getBlockState(planks));
            h.assertTrue(level.getBlockState(packed).is(Blocks.PACKED_ICE), "the packed ice stays, " + level.getBlockState(packed));
            h.assertTrue(level.getBlockState(dry).is(Blocks.ICE), "the ice over a layer that is not water stays, " + level.getBlockState(dry));
            List<net.minecraft.world.entity.item.ItemEntity> drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(dry).inflate(1.5), e -> e.getItem().is(net.minecraft.world.item.Items.COBBLESTONE));
            CoreTests.eq(h, 1, drops.size(), "the original under the player's ice, as an item");
            CoreTests.eq(h, 0, boss.arena().count(), "records left");
            drops.forEach(Entity::discard);
            for (BlockPos p : List.of(planks, packed)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), QUIET);
                walls(h, p, Blocks.AIR);
            }
            level.setBlock(dry, Blocks.STONE.defaultBlockState(), QUIET);
            boss.discard();
            h.succeed();
        });
    }
}
