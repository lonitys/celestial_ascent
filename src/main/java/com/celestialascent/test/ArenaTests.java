package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.ModConfig;
import com.celestialascent.economy.Economy;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Arena edits (boss overhaul, spec 1.7): bosses change blocks during their fight, and every change is restored. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaTests {
    private ArenaTests() {}

    private static final String BATCH = "boss_arena";
    private static final BlockState ICE = Blocks.ICE.defaultBlockState();

    /** A frost titan on the test floor without an intro (these tests are not about scenes). No player is a target. */
    private static CelestialBoss boss(GameTestHelper h, int x) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(x, 1, 11));
        boss.skipIntro();
        return boss;
    }

    /** 20 stone blocks of the test floor, away from the boss: x 1 to 5, z 1 to 4 (the floor is y 1: y 0 is the structure block's layer). */
    private static List<BlockPos> floor(GameTestHelper h) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 4; z++) out.add(h.absolutePos(new BlockPos(x, 1, z)));
        }
        return out;
    }

    private static void allAre(GameTestHelper h, List<BlockPos> positions, Block block, String what) {
        for (BlockPos p : positions) {
            BlockState s = h.getLevel().getBlockState(p);
            if (!s.is(block)) h.fail(what + ": " + p + " is " + s + ", expected " + block);
        }
    }

    private static void editAll(GameTestHelper h, CelestialBoss boss, List<BlockPos> positions, BlockState to) {
        for (BlockPos p : positions) h.assertTrue(boss.arena().set(p, to), "the edit at " + p);
    }

    private static BlockPos floorAt(GameTestHelper h, int x, int z) {
        return h.absolutePos(new BlockPos(x, 1, z));
    }

    /** Removes what a dead boss left: its loot and XP. */
    private static void clearDrops(GameTestHelper h, AABB around) {
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) d.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    /** 20 edits (stone to ice) stay through the DEATH scene and are restored at its end, after the loot. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = BATCH)
    public static void arenaRestoresOnDeath(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        List<BlockPos> floor = floor(h);
        AABB around = new AABB(boss.blockPosition()).inflate(14);
        boolean[] lootBeforeRestore = {false};
        h.runAfterDelay(2, () -> {
            allAre(h, floor, Blocks.STONE, "the floor before");
            editAll(h, boss, floor, ICE);
            CoreTests.eq(h, 20, boss.arena().count(), "edits");
            allAre(h, floor, Blocks.ICE, "the edited floor");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        });
        h.runAfterDelay(100, () -> {
            CoreTests.eq(h, BossScene.DEATH, boss.scene(), "dying");
            allAre(h, floor, Blocks.ICE, "the arena during the death scene");
        });
        h.onEachTick(() -> {
            // The loot is there while the arena is still edited: it comes first.
            if (!boss.isRemoved() && h.getLevel().getBlockState(floor.get(0)).is(Blocks.ICE)
                    && !h.getLevel().getEntitiesOfClass(ItemEntity.class, around).isEmpty()) lootBeforeRestore[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(boss.isRemoved(), "removed after its death scene");
            allAre(h, floor, Blocks.STONE, "the floor after the death scene");
            CoreTests.eq(h, 0, boss.arena().count(), "edits left");
            h.assertTrue(lootBeforeRestore[0], "the loot came before the restore");
            clearDrops(h, around);
        });
    }

    /** A discarded boss restores its edits right away. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaRestoresOnDiscard(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        List<BlockPos> floor = floor(h);
        h.runAfterDelay(2, () -> {
            editAll(h, boss, floor, ICE);
            boss.discard();
            allAre(h, floor, Blocks.STONE, "the floor right after the discard");
            CoreTests.eq(h, 0, boss.arena().count(), "edits left");
            CoreTests.eq(h, null, ArenaEditData.get(h.getLevel()).lastSeen(boss.getUUID()), "the boss's record");
            h.succeed();
        });
    }

    /**
     * The edits are saved with the level: a boss unloaded with its chunk keeps them (nothing is restored); the level's
     * arena data written out and read back (the in-memory copy dropped) still holds them, and the boss loaded again (the
     * same UUID) restores them when it goes.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaSurvivesReload(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        List<BlockPos> floor = floor(h);
        ServerLevel level = h.getLevel();
        h.runAfterDelay(2, () -> {
            editAll(h, boss, floor, ICE);
            CompoundTag saved = boss.saveWithoutId(new CompoundTag()); // keeps its UUID
            boss.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // as a chunk unload does: remove() is not called
            allAre(h, floor, Blocks.ICE, "the arena after the boss unloaded");

            ArenaEditData before = ArenaEditData.get(level);
            CompoundTag data = before.save(new CompoundTag(), level.registryAccess());
            level.getDataStorage().set(ArenaEditData.NAME, ArenaEditData.load(data, level.registryAccess()));
            h.assertTrue(ArenaEditData.get(level) != before, "a fresh copy of the arena data");
            CoreTests.eq(h, 20, ArenaEditData.get(level).count(boss.getUUID()), "edits read back");

            CelestialBoss back = Titans.FROST_TITAN.get().create(level);
            back.load(saved);
            h.assertTrue(level.addFreshEntity(back), "the boss is loaded again");
            CoreTests.eq(h, boss.getUUID(), back.getUUID(), "the same boss");
            CoreTests.eq(h, 20, back.arena().count(), "the reloaded boss's edits");
            back.discard();
            allAre(h, floor, Blocks.STONE, "the floor restored by the reloaded boss");
            CoreTests.eq(h, 0, back.arena().count(), "edits left");
            h.succeed();
        });
    }

    /** A chest (a block entity) is never changed, and its contents stay; the floor under it can be edited. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaSkipsChests(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        BlockPos chestRel = new BlockPos(3, 2, 3);
        h.setBlock(chestRel, Blocks.CHEST);
        ChestBlockEntity box = (ChestBlockEntity) h.getBlockEntity(chestRel);
        box.setItem(0, new ItemStack(Items.DIAMOND, 5));
        h.runAfterDelay(2, () -> {
            BlockPos chest = h.absolutePos(chestRel);
            h.assertFalse(boss.arena().set(chest, ICE), "set on a chest");
            h.assertTrue(h.getLevel().getBlockState(chest).is(Blocks.CHEST), "the chest stays");
            CoreTests.eq(h, 0, boss.arena().count(), "nothing recorded");
            h.assertTrue(boss.arena().set(chest.below(), ICE), "the floor under the chest");
            boss.arena().restoreAll();
            h.assertTrue(h.getLevel().getBlockState(chest.below()).is(Blocks.STONE), "the floor under it is restored");
            h.assertTrue(h.getLevel().getBlockEntity(chest) == box, "the same chest");
            CoreTests.eq(h, 5, box.getItem(0).getCount(), "its diamonds");
            box.clearContent();
            h.setBlock(chestRel, Blocks.AIR);
            boss.discard();
            h.succeed();
        });
    }

    /** Edits reach 32 blocks from home, measured horizontally; a summoned boss's home is where it appeared. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaRefusesFar(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        BlockPos o = BlockPos.ZERO;
        h.assertTrue(ArenaEdits.withinReach(o, new BlockPos(32, 0, 0)), "32 blocks");
        h.assertFalse(ArenaEdits.withinReach(o, new BlockPos(33, 0, 0)), "33 blocks");
        h.assertTrue(ArenaEdits.withinReach(o, new BlockPos(22, 0, -22)), "31.1 blocks diagonally");
        h.assertFalse(ArenaEdits.withinReach(o, new BlockPos(-23, 0, 23)), "32.5 blocks diagonally");
        h.assertTrue(ArenaEdits.withinReach(o, new BlockPos(0, 200, 0)), "any height");
        h.runAfterDelay(2, () -> {
            BlockPos home = boss.home();
            CoreTests.eq(h, h.absolutePos(new BlockPos(8, 1, 11)), home, "the home of a boss spawned without an altar");
            BlockPos far = home.offset(40, 0, 0);
            BlockState there = h.getLevel().getBlockState(far);
            h.assertFalse(boss.arena().set(far, ICE), "an edit 40 blocks from home");
            CoreTests.eq(h, there, h.getLevel().getBlockState(far), "the block 40 blocks from home");
            BlockPos near = floorAt(h, 2, 2);
            boss.setHome(home.offset(40, 0, 0));
            h.assertFalse(boss.arena().set(near, ICE), "the floor, 40 blocks from a home set elsewhere");
            boss.setHome(home);
            h.assertTrue(boss.arena().set(near, ICE), "the floor near home");
            CoreTests.eq(h, 1, boss.arena().count(), "edits");
            boss.discard();
            h.assertTrue(h.getLevel().getBlockState(near).is(Blocks.STONE), "restored");
            h.succeed();
        });
    }

    /**
     * Blocks in {@code celestialascent:arena_protected} (bedrock, our altars and gates, ...) and fluids the boss did not
     * place are never changed.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaRespectsProtectedTag(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        for (Block b : List.of(Blocks.BEDROCK, Blocks.BARRIER, Blocks.END_PORTAL_FRAME, Blocks.NETHER_PORTAL, Blocks.COMMAND_BLOCK,
                Blocks.SPAWNER, Blocks.REINFORCED_DEEPSLATE, Titans.ALTARS.get(Element.FROST).get(), Stars.SERAPH_ALTAR.get(),
                Stars.STAR_GATE_PEDESTAL.get(), Stars.STAR_PORTAL.get(), Empire.PYLON.get(), Empire.THRONE.get(),
                Economy.RELIC_PEDESTAL.get())) {
            h.assertTrue(b.defaultBlockState().is(ArenaEdits.PROTECTED), b + " is protected");
        }
        h.assertFalse(Blocks.STONE.defaultBlockState().is(ArenaEdits.PROTECTED), "stone is not protected");
        // Water and lava far apart: lava beside water would turn into obsidian.
        List<Block> kept = List.of(Blocks.WATER, Blocks.BEDROCK, Blocks.REINFORCED_DEEPSLATE, Empire.IMPERIAL_BARRIER.get(),
                Stars.STAR_GATE_FRAME.get(), Blocks.OBSIDIAN, Blocks.LAVA);
        for (int i = 0; i < kept.size(); i++) h.setBlock(new BlockPos(1 + i, 1, 2), kept.get(i));
        h.runAfterDelay(2, () -> {
            for (int i = 0; i < kept.size(); i++) {
                BlockPos p = floorAt(h, 1 + i, 2);
                h.assertFalse(boss.arena().set(p, ICE), "set on " + kept.get(i));
                h.assertTrue(h.getLevel().getBlockState(p).is(kept.get(i)), kept.get(i) + " stays");
            }
            CoreTests.eq(h, 0, boss.arena().count(), "nothing recorded");
            for (int i = 0; i < kept.size(); i++) h.setBlock(new BlockPos(1 + i, 1, 2), Blocks.STONE);
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The restore leaves a block a player put over an edit, and restores an edit a player broke (air) or that melted
     * (water). The original is recorded once: a position edited twice gets its first state back; putting the original
     * back drops the record. A player's block under a new edit becomes the ground restored there.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaKeepsPlayerBlocks(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        h.runAfterDelay(2, () -> {
            ServerLevel level = h.getLevel();
            BlockPos built = floorAt(h, 1, 1), broken = floorAt(h, 2, 1), melted = floorAt(h, 3, 1), kept = floorAt(h, 4, 1),
                    twice = floorAt(h, 5, 1), back = floorAt(h, 1, 2), rebuilt = floorAt(h, 2, 2);
            editAll(h, boss, List.of(built, broken, melted, kept, twice, back, rebuilt), ICE);
            level.setBlockAndUpdate(built, Blocks.OAK_PLANKS.defaultBlockState()); // a player builds over the ice
            level.destroyBlock(broken, false); // a player breaks the ice
            level.setBlockAndUpdate(melted, Blocks.WATER.defaultBlockState()); // the ice melts, or breaks into water
            h.assertTrue(boss.arena().set(twice, Blocks.PACKED_ICE.defaultBlockState()), "a second edit of one position");
            h.assertTrue(boss.arena().set(back, Blocks.STONE.defaultBlockState()), "the original put back");
            level.setBlockAndUpdate(rebuilt, Blocks.OAK_PLANKS.defaultBlockState());
            h.assertTrue(boss.arena().set(rebuilt, Blocks.MAGMA_BLOCK.defaultBlockState()), "an edit over a player's block");
            CoreTests.eq(h, 6, boss.arena().count(), "edits (the original put back is no edit)");
            boss.arena().restoreAll();
            h.assertTrue(level.getBlockState(built).is(Blocks.OAK_PLANKS), "the player's block stays");
            h.assertTrue(level.getBlockState(broken).is(Blocks.STONE), "a broken edit is restored");
            h.assertTrue(level.getBlockState(melted).is(Blocks.STONE), "melted ice is restored");
            h.assertTrue(level.getBlockState(kept).is(Blocks.STONE), "an untouched edit is restored");
            h.assertTrue(level.getBlockState(twice).is(Blocks.STONE), "a position edited twice gets its first state");
            h.assertTrue(level.getBlockState(back).is(Blocks.STONE), "the original put back");
            h.assertTrue(level.getBlockState(rebuilt).is(Blocks.OAK_PLANKS), "the player's block under the later edit");
            CoreTests.eq(h, 0, boss.arena().count(), "edits left");
            h.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
            h.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
            boss.discard();
            h.succeed();
        });
    }

    /** A position belongs to one boss: another cannot change it until the first has restored it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaTwoBossesDontOverlap(GameTestHelper h) {
        CelestialBoss a = boss(h, 4), b = boss(h, 12);
        h.runAfterDelay(2, () -> {
            ServerLevel level = h.getLevel();
            BlockState magma = Blocks.MAGMA_BLOCK.defaultBlockState();
            BlockPos p = floorAt(h, 6, 3), q = floorAt(h, 10, 3);
            h.assertTrue(a.arena().set(p, ICE), "the first boss edits p");
            h.assertFalse(b.arena().set(p, magma), "the second boss cannot edit p");
            h.assertTrue(level.getBlockState(p).is(Blocks.ICE), "p stays the first boss's");
            h.assertTrue(b.arena().set(q, magma), "the second boss edits q");
            h.assertFalse(a.arena().set(q, ICE), "the first boss cannot edit q");
            a.arena().restoreAll();
            h.assertTrue(level.getBlockState(p).is(Blocks.STONE), "the first boss restored p");
            h.assertTrue(level.getBlockState(q).is(Blocks.MAGMA_BLOCK), "q stays the second boss's");
            CoreTests.eq(h, 1, b.arena().count(), "the second boss's edits");
            h.assertTrue(b.arena().set(p, magma), "p is free again");
            b.discard();
            h.assertTrue(level.getBlockState(p).is(Blocks.STONE) && level.getBlockState(q).is(Blocks.STONE), "both restored");
            a.discard();
            h.succeed();
        });
    }

    /**
     * The safety sweep: the edits of a boss that has not been seen for 30 minutes of game time and is not loaded are
     * restored when their chunk loads (the event handler sweeps on the next tick), chunk by chunk, and the boss is
     * forgotten with its last edit. A boss seen lately, and a loaded boss whose record is old, are not swept; a loaded
     * boss's heartbeat renews its record.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void arenaSweepRestoresOrphans(GameTestHelper h) {
        CelestialBoss gone = boss(h, 8), here = boss(h, 13);
        List<BlockPos> floor = floor(h);
        BlockPos herePos = floorAt(h, 14, 4);
        ServerLevel level = h.getLevel();
        long[] old = {0};
        h.runAfterDelay(2, () -> {
            editAll(h, gone, floor, ICE);
            h.assertTrue(here.arena().set(herePos, ICE), "the loaded boss's edit");
            gone.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            ArenaEditData data = ArenaEditData.get(level);
            ChunkPos first = new ChunkPos(floor.get(0));
            CoreTests.eq(h, 0, data.sweep(level, first), "records swept for a boss seen just now");
            old[0] = level.getGameTime() - ArenaEditData.SWEEP_AFTER - 1;
            data.setLastSeen(gone.getUUID(), old[0]);
            data.setLastSeen(here.getUUID(), old[0]);
            ArenaEditData.onChunkLoad(new ChunkEvent.Load(level.getChunkAt(floor.get(0)), false));
            allAre(h, floor, Blocks.ICE, "nothing is restored while the chunk loads");
        });
        h.runAfterDelay(5, () -> {
            ArenaEditData data = ArenaEditData.get(level);
            ChunkPos first = new ChunkPos(floor.get(0));
            List<BlockPos> inFirst = floor.stream().filter(p -> new ChunkPos(p).equals(first)).toList();
            List<BlockPos> others = floor.stream().filter(p -> !new ChunkPos(p).equals(first)).toList();
            allAre(h, inFirst, Blocks.STONE, "the gone boss's edits in the loaded chunk");
            allAre(h, others, Blocks.ICE, "its edits in other chunks");
            CoreTests.eq(h, others.size(), data.count(gone.getUUID()), "the gone boss's edits left");
            Set<ChunkPos> chunks = new LinkedHashSet<>();
            for (BlockPos p : others) chunks.add(new ChunkPos(p));
            for (ChunkPos c : chunks) data.sweep(level, c);
            data.sweep(level, new ChunkPos(herePos));
            allAre(h, floor, Blocks.STONE, "every edit of the gone boss");
            CoreTests.eq(h, null, data.lastSeen(gone.getUUID()), "the gone boss's record");
            h.assertTrue(level.getBlockState(herePos).is(Blocks.ICE), "the loaded boss's edit stays");
            CoreTests.eq(h, 1, here.arena().count(), "the loaded boss's edits");
        });
        h.runAfterDelay(110, () -> {
            Long seen = ArenaEditData.get(level).lastSeen(here.getUUID());
            h.assertTrue(seen != null && seen > old[0] + ArenaEditData.SWEEP_AFTER, "the heartbeat renewed the loaded boss's record");
            here.discard();
            h.assertTrue(level.getBlockState(herePos).is(Blocks.STONE), "the loaded boss's edit is restored when it goes");
            h.succeed();
        });
    }

    /** {@code fights.arenaChanges=false}: no edit at all. The config is put back right away. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaChangesOffRefuses(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        BlockPos p = floorAt(h, 2, 2);
        boolean before = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        boolean edited;
        try {
            edited = boss.arena().set(p, ICE);
        } finally {
            ModConfig.ARENA_CHANGES.set(before);
        }
        h.assertFalse(edited, "an edit with arena changes off");
        h.assertTrue(h.getLevel().getBlockState(p).is(Blocks.STONE), "the floor stays");
        CoreTests.eq(h, 0, boss.arena().count(), "nothing recorded");
        boss.discard();
        h.succeed();
    }
}
