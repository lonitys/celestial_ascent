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
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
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
     * arena data written out and read back (the in-memory copy dropped) still holds them with their chunk index (a sweep
     * of one chunk takes exactly the edits in it), and the boss loaded again (the same UUID) restores the rest when it
     * goes. In a batch of its own: the sweep is level-wide, and other tests' records may share its chunk.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH + "_reload")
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
            ArenaEditData copy = ArenaEditData.get(level);
            CoreTests.eq(h, 20, copy.count(boss.getUUID()), "edits read back");
            ChunkPos first = new ChunkPos(floor.get(0));
            List<BlockPos> inFirst = floor.stream().filter(p -> new ChunkPos(p).equals(first)).toList();
            copy.setLastSeen(boss.getUUID(), level.getGameTime() - ArenaEditData.SWEEP_AFTER - 1);
            CoreTests.eq(h, inFirst.size(), copy.sweep(level, first), "edits swept in one chunk after the reload");
            allAre(h, inFirst, Blocks.STONE, "the swept chunk's edits");
            int left = 20 - inFirst.size();
            CoreTests.eq(h, left, copy.count(boss.getUUID()), "edits left after the sweep");

            CelestialBoss back = Titans.FROST_TITAN.get().create(level);
            back.load(saved);
            h.assertTrue(level.addFreshEntity(back), "the boss is loaded again");
            CoreTests.eq(h, boss.getUUID(), back.getUUID(), "the same boss");
            CoreTests.eq(h, left, back.arena().count(), "the reloaded boss's edits");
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
     * Blocks in {@code celestialascent:arena_protected} (bedrock, respawn anchors, our altars and gates, ...) and fluids
     * the boss did not place are never changed. End stone, obsidian and iron bars are not protected.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaRespectsProtectedTag(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        for (Block b : List.of(Blocks.BEDROCK, Blocks.BARRIER, Blocks.END_PORTAL_FRAME, Blocks.NETHER_PORTAL, Blocks.COMMAND_BLOCK,
                Blocks.SPAWNER, Blocks.REINFORCED_DEEPSLATE, Titans.ALTARS.get(Element.FROST).get(), Stars.SERAPH_ALTAR.get(),
                Stars.STAR_GATE_PEDESTAL.get(), Stars.STAR_PORTAL.get(), Empire.PYLON.get(), Empire.THRONE.get(),
                Economy.RELIC_PEDESTAL.get(), Blocks.RESPAWN_ANCHOR, Blocks.LODESTONE)) {
            h.assertTrue(b.defaultBlockState().is(ArenaEdits.PROTECTED), b + " is protected");
        }
        for (Block b : List.of(Blocks.STONE, Blocks.END_STONE, Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.IRON_BARS)) {
            h.assertFalse(b.defaultBlockState().is(ArenaEdits.PROTECTED), b + " is not protected");
        }
        // Water and lava far apart: lava beside water would turn into obsidian.
        List<Block> kept = List.of(Blocks.WATER, Blocks.BEDROCK, Blocks.REINFORCED_DEEPSLATE, Empire.IMPERIAL_BARRIER.get(),
                Stars.STAR_GATE_FRAME.get(), Blocks.RESPAWN_ANCHOR, Blocks.LODESTONE, Blocks.LAVA);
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
            CoreTests.eq(h, 1, itemsAt(h, built, Items.COBBLESTONE), "the original under the player's block, as an item");
            h.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
            h.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
            clearDrops(h, new AABB(built).inflate(3));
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
     * boss's heartbeat renews its record. In a batch of its own: the sweep is level-wide, and other tests' records may
     * share its chunks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH + "_sweep")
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

    /** Items of that kind within 1.5 blocks of a position, counted. */
    private static int itemsAt(GameTestHelper h, BlockPos pos, Item item) {
        int n = 0;
        for (ItemEntity d : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5))) {
            if (d.getItem().is(item)) n += d.getItem().getCount();
        }
        return n;
    }

    /** Water on the test floor (the layer above the stone). */
    private static int waterOnFloor(GameTestHelper h) {
        int n = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                if (h.getLevel().getFluidState(h.absolutePos(new BlockPos(x, 2, z))).is(FluidTags.WATER)) n++;
            }
        }
        return n;
    }

    /** A refusal that is a programming error: it throws in development (GameTests run there). */
    private static void assertRefusedLoudly(GameTestHelper h, Runnable r, String what) {
        try {
            r.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        h.fail(what + ": expected a refusal that throws in development");
    }

    /**
     * Water a boss put into air dries up when it is taken back, through set (back to air) and through the restore: both
     * wake the flowing water around (the edits themselves update no neighbours).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void arenaWaterDriesUp(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        BlockPos source = h.absolutePos(new BlockPos(7, 2, 7));
        BlockState water = Blocks.WATER.defaultBlockState();
        h.runAfterDelay(2, () -> h.assertTrue(boss.arena().set(source, water), "a water source into air"));
        h.runAfterDelay(40, () -> {
            h.assertTrue(waterOnFloor(h) > 10, "the water spread: " + waterOnFloor(h));
            h.assertTrue(boss.arena().set(source, Blocks.AIR.defaultBlockState()), "the source taken back");
            CoreTests.eq(h, 0, boss.arena().count(), "edits (the original is back)");
        });
        h.runAfterDelay(120, () -> {
            CoreTests.eq(h, 0, waterOnFloor(h), "water left after set took the source back");
            h.assertTrue(boss.arena().set(source, water), "a water source again");
        });
        h.runAfterDelay(160, () -> {
            h.assertTrue(waterOnFloor(h) > 10, "the water spread again: " + waterOnFloor(h));
            boss.arena().restoreAll();
        });
        h.runAfterDelay(240, () -> {
            CoreTests.eq(h, 0, waterOnFloor(h), "water left after the restore");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * Every refusal of set: gravity blocks, block entities, fire and lava (programming errors, loud in development); an
     * edit that would leave sand unsupported; a door half; obsidian beside a portal; no mob griefing; a claim refusing
     * the place event.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaRefusals(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        h.runAfterDelay(2, () -> {
            ServerLevel level = h.getLevel();
            BlockPos air = h.absolutePos(new BlockPos(2, 2, 6));
            for (BlockState bad : List.of(Blocks.SAND.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(),
                    Blocks.POINTED_DRIPSTONE.defaultBlockState(), Blocks.CHEST.defaultBlockState(), Blocks.FIRE.defaultBlockState(),
                    Blocks.SOUL_FIRE.defaultBlockState(), Blocks.LAVA.defaultBlockState(),
                    Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 3), Blocks.OAK_DOOR.defaultBlockState(),
                    Blocks.TALL_GRASS.defaultBlockState())) {
                assertRefusedLoudly(h, () -> boss.arena().set(air, bad), "placing " + bad);
                h.assertTrue(level.getBlockState(air).isAir(), "nothing placed for " + bad);
            }
            // The support of a gravity block.
            BlockPos under = floorAt(h, 4, 2);
            h.setBlock(new BlockPos(4, 2, 2), Blocks.SAND);
            h.assertFalse(boss.arena().set(under, Blocks.AIR.defaultBlockState()), "taking away the floor under sand");
            h.assertFalse(boss.arena().set(under, Blocks.WATER.defaultBlockState()), "water under sand");
            h.assertTrue(level.getBlockState(under).is(Blocks.STONE), "the floor under the sand stays");
            h.assertTrue(boss.arena().set(under, ICE), "ice under sand still holds it");
            // A door: neither half.
            BlockPos door = h.absolutePos(new BlockPos(6, 2, 2));
            h.setBlock(new BlockPos(6, 2, 2), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            h.setBlock(new BlockPos(6, 3, 2), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            h.assertFalse(boss.arena().set(door, ICE), "the lower half of a door");
            h.assertFalse(boss.arena().set(door.above(), ICE), "the upper half of a door");
            h.assertTrue(level.getBlockState(door).is(Blocks.OAK_DOOR) && level.getBlockState(door.above()).is(Blocks.OAK_DOOR),
                    "the door stays whole");
            // Obsidian beside a portal block is a frame; obsidian elsewhere can change. (The portal goes before any tick.)
            BlockPos frame = floorAt(h, 9, 2), loose = floorAt(h, 12, 2);
            h.setBlock(new BlockPos(9, 1, 2), Blocks.OBSIDIAN);
            h.setBlock(new BlockPos(9, 2, 2), Blocks.END_PORTAL);
            h.setBlock(new BlockPos(12, 1, 2), Blocks.OBSIDIAN);
            h.assertFalse(boss.arena().set(frame, ICE), "obsidian beside a portal");
            h.assertTrue(level.getBlockState(frame).is(Blocks.OBSIDIAN), "the portal's obsidian stays");
            h.assertTrue(boss.arena().set(loose, ICE), "obsidian away from portals");
            h.setBlock(new BlockPos(9, 2, 2), Blocks.AIR);
            // No mob griefing (the game rule; claim mods answer the same event): nothing changes.
            BlockPos ground = floorAt(h, 2, 4);
            GameRules.BooleanValue griefing = level.getGameRules().getRule(GameRules.RULE_MOBGRIEFING);
            boolean before = griefing.get();
            griefing.set(false, level.getServer());
            boolean edited;
            try {
                edited = boss.arena().set(ground, ICE);
            } finally {
                griefing.set(before, level.getServer());
            }
            h.assertFalse(edited, "an edit with mobGriefing off");
            h.assertTrue(level.getBlockState(ground).is(Blocks.STONE), "the floor stays without mob griefing");
            // A land-claim mod refusing the boss there: asked before anything changes (the place event's snapshot holds
            // the block it would replace, and that block is still there), nothing changes and nothing is recorded.
            // Taking the floor away goes through the destroy event, putting ice on it through both.
            BlockPos claimed = floorAt(h, 4, 4), claimedAir = h.absolutePos(new BlockPos(4, 2, 6));
            int edits = boss.arena().count();
            boolean placed, dug, placedInAir;
            ClaimGuard.snapshotState = null;
            ClaimGuard.levelState = null;
            ClaimGuard.guarded = claimed;
            try {
                placed = boss.arena().set(claimed, ICE);
                dug = boss.arena().set(claimed, Blocks.AIR.defaultBlockState());
                ClaimGuard.guarded = claimedAir;
                placedInAir = boss.arena().set(claimedAir, ICE);
            } finally {
                ClaimGuard.guarded = null;
            }
            h.assertFalse(placed, "ice on the floor a claim protects");
            h.assertFalse(dug, "digging the floor a claim protects");
            h.assertFalse(placedInAir, "ice in the air a claim protects");
            h.assertTrue(level.getBlockState(claimed).is(Blocks.STONE), "the claimed floor stays");
            h.assertTrue(level.getBlockState(claimedAir).isAir(), "the claimed air stays");
            CoreTests.eq(h, edits, boss.arena().count(), "edits after the claim's refusals");
            h.assertTrue(ClaimGuard.snapshotState != null && ClaimGuard.snapshotState.isAir(),
                    "the place event's snapshot holds the air it would replace, was " + ClaimGuard.snapshotState);
            h.assertTrue(ClaimGuard.levelState != null && ClaimGuard.levelState.isAir(),
                    "nothing was placed before the claim was asked, the level had " + ClaimGuard.levelState);

            boss.arena().restoreAll();
            h.assertTrue(level.getBlockState(under).is(Blocks.STONE), "the floor under the sand restored");
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE; // the door halves go without dropping a door
            level.setBlock(door.above(), Blocks.AIR.defaultBlockState(), quiet);
            level.setBlock(door, Blocks.AIR.defaultBlockState(), quiet);
            h.setBlock(new BlockPos(4, 2, 2), Blocks.AIR);
            h.setBlock(new BlockPos(9, 1, 2), Blocks.STONE);
            h.setBlock(new BlockPos(12, 1, 2), Blocks.STONE);
            boss.discard();
            h.succeed();
        });
    }

    /**
     * A block a boss placed drops nothing while its position is recorded, broken or blown up; a player's own block on an
     * edited position drops as usual, and so does the same block placed by no boss.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaBossBlocksDropNothing(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        h.runAfterDelay(2, () -> {
            ServerLevel level = h.getLevel();
            BlockState magma = Blocks.MAGMA_BLOCK.defaultBlockState();
            BlockPos broken = floorAt(h, 2, 2), built = floorAt(h, 4, 2), plain = floorAt(h, 6, 2), blown = floorAt(h, 10, 2),
                    plainBlown = floorAt(h, 13, 2);
            for (BlockPos p : List.of(broken, built, blown)) h.assertTrue(boss.arena().set(p, magma), "magma at " + p);
            level.setBlockAndUpdate(built, Blocks.OAK_PLANKS.defaultBlockState()); // a player's block on the edit
            level.setBlockAndUpdate(plain, magma);
            level.setBlockAndUpdate(plainBlown, magma);
            // Explosions first and apart, so they cannot hit the other drops; a small one breaks the magma, not the stone.
            for (BlockPos p : List.of(blown, plainBlown)) {
                level.explode(null, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 1f, Level.ExplosionInteraction.BLOCK);
            }
            level.destroyBlock(broken, true);
            level.destroyBlock(built, true);
            level.destroyBlock(plain, true);
            h.assertTrue(level.getBlockState(blown).isAir() && level.getBlockState(plainBlown).isAir(), "the explosions broke the magma");
            CoreTests.eq(h, 0, itemsAt(h, broken, Items.MAGMA_BLOCK), "magma from a broken boss block");
            CoreTests.eq(h, 0, itemsAt(h, blown, Items.MAGMA_BLOCK), "magma from a blown-up boss block");
            CoreTests.eq(h, 1, itemsAt(h, built, Items.OAK_PLANKS), "planks from a player's block on an edit");
            CoreTests.eq(h, 1, itemsAt(h, plain, Items.MAGMA_BLOCK), "magma from magma no boss placed");
            CoreTests.eq(h, 1, itemsAt(h, plainBlown, Items.MAGMA_BLOCK), "magma from blown-up magma no boss placed");
            boss.arena().restoreAll();
            for (BlockPos p : List.of(broken, built, blown)) h.assertTrue(level.getBlockState(p).is(Blocks.STONE), "restored: " + p);
            level.setBlockAndUpdate(plain, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(plainBlown, Blocks.STONE.defaultBlockState());
            clearDrops(h, new AABB(broken).inflate(16));
            boss.discard();
            h.succeed();
        });
    }

    /**
     * No piston moves a boss's block, nor pushes anything into a recorded position (one whose boss block was broken);
     * elsewhere pistons push as usual.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 30, batch = BATCH)
    public static void arenaPistonsLeaveEditsAlone(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        ServerLevel level = h.getLevel();
        BlockPos ice = h.absolutePos(new BlockPos(5, 2, 2)), into = h.absolutePos(new BlockPos(6, 2, 5)),
                stone = h.absolutePos(new BlockPos(5, 2, 5)), free = h.absolutePos(new BlockPos(5, 2, 8));
        int[] rows = {2, 5, 8};
        h.runAfterDelay(2, () -> {
            h.assertTrue(boss.arena().set(ice, ICE), "ice into air");
            h.assertTrue(boss.arena().set(into, ICE), "ice at the second place");
            level.destroyBlock(into, false); // broken: free, and still recorded
            h.setBlock(new BlockPos(5, 2, 5), Blocks.STONE);
            h.setBlock(new BlockPos(5, 2, 8), Blocks.STONE);
            for (int z : rows) {
                h.setBlock(new BlockPos(4, 2, z), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
                h.setBlock(new BlockPos(3, 2, z), Blocks.REDSTONE_BLOCK);
            }
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(level.getBlockState(ice).is(Blocks.ICE) && level.getBlockState(ice.east()).isAir(), "the boss's ice was not pushed");
            h.assertTrue(level.getBlockState(stone).is(Blocks.STONE) && level.getBlockState(into).isAir(),
                    "no stone pushed into the recorded place");
            h.assertTrue(level.getBlockState(free).is(Blocks.PISTON_HEAD) && level.getBlockState(free.east()).is(Blocks.STONE),
                    "elsewhere the piston pushes");
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (int z : rows) {
                for (int x = 3; x <= 6; x++) level.setBlock(h.absolutePos(new BlockPos(x, 2, z)), Blocks.AIR.defaultBlockState(), quiet);
            }
            boss.discard();
            h.succeed();
        });
    }

    /**
     * A restored solid block traps nobody: a player and a mob standing in pits the boss dug end up on top of the restored
     * floor, not inside it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaRestoreUnsticksEntities(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        h.runAfterDelay(2, () -> {
            ServerLevel level = h.getLevel();
            BlockPos pit = floorAt(h, 3, 3), pigPit = floorAt(h, 6, 3);
            h.assertTrue(boss.arena().set(pit, Blocks.AIR.defaultBlockState()), "a pit dug");
            h.assertTrue(boss.arena().set(pigPit, Blocks.AIR.defaultBlockState()), "a second pit dug");
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.teleportTo(pit.getX() + 0.5, pit.getY(), pit.getZ() + 0.5);
            Pig pig = h.spawn(EntityType.PIG, new BlockPos(6, 1, 3));
            boss.arena().restoreAll(); // in the same tick: the pig has not fallen through the pit
            h.assertTrue(level.getBlockState(pit).is(Blocks.STONE) && level.getBlockState(pigPit).is(Blocks.STONE), "the pits are filled");
            for (LivingEntity e : List.<LivingEntity>of(p, pig)) {
                h.assertTrue(e.getY() >= pit.getY() + 1 - 1.0E-6, e.getName().getString() + " stands on the restored floor, at y " + e.getY());
                h.assertTrue(level.noCollision(e, e.getBoundingBox()), e.getName().getString() + " is not inside a block");
            }
            pig.discard();
            level.getServer().getPlayerList().remove(p);
            boss.discard();
            h.succeed();
        });
    }

    /**
     * A player's block on an edited position stays at the restore, and the original comes back as an item there (its
     * drops: stone gives cobblestone); where the boss had placed into air, nothing comes back.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaKeptPlayerBlockDropsOriginal(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        h.runAfterDelay(2, () -> {
            ServerLevel level = h.getLevel();
            BlockPos ground = floorAt(h, 3, 3), raised = h.absolutePos(new BlockPos(7, 2, 3));
            h.assertTrue(boss.arena().set(ground, ICE), "ice in the floor");
            h.assertTrue(boss.arena().set(raised, ICE), "ice into air");
            level.setBlockAndUpdate(ground, Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(raised, Blocks.OAK_PLANKS.defaultBlockState());
            boss.arena().restoreAll();
            h.assertTrue(level.getBlockState(ground).is(Blocks.OAK_PLANKS), "the player's block in the floor stays");
            h.assertTrue(level.getBlockState(raised).is(Blocks.OAK_PLANKS), "the player's block above it stays");
            CoreTests.eq(h, 1, itemsAt(h, ground, Items.COBBLESTONE), "the floor's stone, back as cobblestone");
            CoreTests.eq(h, List.of(), level.getEntitiesOfClass(ItemEntity.class, new AABB(raised).inflate(1.5)), "items where the original was air");
            level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(raised, Blocks.AIR.defaultBlockState());
            clearDrops(h, new AABB(ground).inflate(3));
            boss.discard();
            h.succeed();
        });
    }

    /**
     * A boss removed for good leaves nothing behind: its edits it could not restore (here kept while it was unloaded,
     * then released) are swept as soon as each chunk loads, without the 30 minutes' wait. In a batch of its own: the
     * sweep is level-wide, and other tests' records may share its chunks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH + "_released")
    public static void arenaReleasedEditsSweptOnLoad(GameTestHelper h) {
        CelestialBoss gone = boss(h, 8);
        ServerLevel level = h.getLevel();
        List<BlockPos> corners = List.of(floorAt(h, 0, 0), floorAt(h, 15, 15));
        boolean twoChunks = !new ChunkPos(corners.get(0)).equals(new ChunkPos(corners.get(1)));
        h.runAfterDelay(2, () -> {
            editAll(h, gone, corners, ICE);
            gone.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            ArenaEditData.get(level).release(gone.getUUID());
            ArenaEditData.onChunkLoad(new ChunkEvent.Load(level.getChunkAt(corners.get(0)), false));
        });
        h.runAfterDelay(5, () -> {
            h.assertTrue(level.getBlockState(corners.get(0)).is(Blocks.STONE), "the released edit in the loaded chunk is swept");
            if (twoChunks) {
                h.assertTrue(level.getBlockState(corners.get(1)).is(Blocks.ICE), "the one in a chunk that has not loaded again");
                ArenaEditData.onChunkLoad(new ChunkEvent.Load(level.getChunkAt(corners.get(1)), false));
            }
        });
        h.runAfterDelay(8, () -> {
            allAre(h, corners, Blocks.STONE, "every released edit");
            CoreTests.eq(h, null, ArenaEditData.get(level).lastSeen(gone.getUUID()), "the released boss's record");
            h.succeed();
        });
    }

    /**
     * Stands in for a land-claim mod: refuses a boss's block placement and block destruction at one position while a test
     * sets it, and remembers what the place event reported there (the replaced block in its snapshot, and the block in
     * the level when it was asked).
     */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class ClaimGuard {
        static volatile BlockPos guarded;
        static volatile BlockState snapshotState, levelState;

        private ClaimGuard() {}

        @SubscribeEvent
        public static void onPlace(BlockEvent.EntityPlaceEvent e) {
            if (!e.getPos().equals(guarded) || !(e.getEntity() instanceof CelestialBoss)) return;
            snapshotState = e.getBlockSnapshot().getState();
            levelState = e.getLevel().getBlockState(e.getPos());
            e.setCanceled(true);
        }

        @SubscribeEvent
        public static void onDestroy(LivingDestroyBlockEvent e) {
            if (e.getPos().equals(guarded) && e.getEntity() instanceof CelestialBoss) e.setCanceled(true);
        }
    }

    /**
     * Lava stays where it is: the boss may not open the wall beside lava (air, or a slab not sturdy toward it), dig the
     * floor under it, or put water beside or above it; a sturdy block in the wall is fine. Ten ticks later the lava is
     * still a source in its box.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 30, batch = BATCH)
    public static void arenaLavaStaysPut(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        ServerLevel level = h.getLevel();
        BlockPos lava = h.absolutePos(new BlockPos(5, 2, 5));
        List<BlockPos> walls = List.of(lava.west(), lava.east(), lava.north(), lava.south());
        BlockState air = Blocks.AIR.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
        h.runAfterDelay(2, () -> {
            for (BlockPos w : walls) level.setBlockAndUpdate(w, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
            h.assertFalse(boss.arena().set(lava.west(), air), "opening the wall beside lava");
            h.assertFalse(boss.arena().set(lava.west(), Blocks.OAK_SLAB.defaultBlockState()), "a slab in the wall, not sturdy toward the lava");
            h.assertFalse(boss.arena().set(lava.below(), air), "digging the floor under lava");
            h.assertFalse(boss.arena().set(lava.east(), water), "water beside lava");
            h.assertFalse(boss.arena().set(lava.above(), water), "water above lava");
            h.assertFalse(boss.arena().set(lava.west(), ICE), "ice in the wall beside lava (its light melts ice into water)");
            h.assertFalse(boss.arena().set(lava.south(), Blocks.FROSTED_ICE.defaultBlockState()), "frosted ice beside lava");
            h.assertFalse(boss.arena().set(lava.above(), ICE), "ice above lava");
            h.assertFalse(boss.arena().set(lava.below(), ICE), "ice under lava");
            h.assertTrue(boss.arena().set(lava.north(), Blocks.PACKED_ICE.defaultBlockState()), "a sturdy block in the wall");
            CoreTests.eq(h, 1, boss.arena().count(), "edits");
        });
        h.runAfterDelay(14, () -> {
            h.assertTrue(level.getFluidState(lava).is(FluidTags.LAVA) && level.getFluidState(lava).isSource(), "the lava is still a source");
            for (BlockPos w : List.of(lava.west(), lava.east(), lava.south())) h.assertTrue(level.getBlockState(w).is(Blocks.STONE), "the wall stays at " + w);
            h.assertTrue(level.getBlockState(lava.north()).is(Blocks.PACKED_ICE), "the sturdy edit stands");
            h.assertTrue(level.getBlockState(lava.below()).is(Blocks.STONE), "the floor under the lava stays");
            h.assertTrue(level.getBlockState(lava.above()).isAir(), "no water above the lava");
            boss.discard();
            h.assertTrue(level.getBlockState(lava.north()).is(Blocks.STONE), "the edit restored");
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            level.setBlock(lava, air, quiet);
            for (BlockPos w : walls) level.setBlock(w, air, quiet);
            h.succeed();
        });
    }

    /**
     * A plain piston retracts even with a recorded block two in front (it pulls nothing back), while a sticky piston may
     * not pull one out of its place; a slime block that would carry a recorded block along stops the push, while one
     * carrying a plain block pushes both.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void arenaPistonEdgeCases(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        ServerLevel level = h.getLevel();
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
        BlockPos plainBase = h.absolutePos(new BlockPos(4, 2, 2)), ahead = h.absolutePos(new BlockPos(6, 2, 2));
        BlockPos stickyBase = h.absolutePos(new BlockPos(4, 2, 9)), pulledIce = h.absolutePos(new BlockPos(6, 2, 9));
        BlockPos stuckBase = h.absolutePos(new BlockPos(4, 3, 6)), stuckSlime = h.absolutePos(new BlockPos(5, 3, 6)),
                carried = h.absolutePos(new BlockPos(5, 3, 7));
        BlockPos freeSlime = h.absolutePos(new BlockPos(5, 3, 13)), freeStone = h.absolutePos(new BlockPos(5, 3, 14));
        h.runAfterDelay(2, () -> {
            h.setBlock(new BlockPos(4, 2, 2), piston);
            h.setBlock(new BlockPos(3, 2, 2), Blocks.REDSTONE_BLOCK); // extends before anything in front is recorded
            h.setBlock(new BlockPos(4, 2, 9), Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
            h.setBlock(new BlockPos(3, 2, 9), Blocks.REDSTONE_BLOCK);
            h.assertTrue(boss.arena().set(carried, ICE), "ice beside the first slime block");
            h.setBlock(new BlockPos(5, 3, 6), Blocks.SLIME_BLOCK);
            h.setBlock(new BlockPos(5, 3, 13), Blocks.SLIME_BLOCK);
            h.setBlock(new BlockPos(5, 3, 14), Blocks.STONE);
            for (int z : new int[]{6, 13}) {
                h.setBlock(new BlockPos(4, 3, z), piston);
                h.setBlock(new BlockPos(3, 3, z), Blocks.REDSTONE_BLOCK);
            }
        });
        h.runAfterDelay(8, () -> {
            h.assertTrue(level.getBlockState(plainBase).getValue(PistonBaseBlock.EXTENDED), "the plain piston extended");
            h.assertTrue(boss.arena().set(ahead, ICE), "ice two in front of the extended piston");
            h.setBlock(new BlockPos(3, 2, 2), Blocks.AIR); // unpowered: it retracts
            h.assertTrue(level.getBlockState(stickyBase).getValue(PistonBaseBlock.EXTENDED), "the sticky piston extended");
            h.assertTrue(boss.arena().set(pulledIce, ICE), "ice against the sticky piston's head");
            h.setBlock(new BlockPos(3, 2, 9), Blocks.AIR); // unpowered: it would pull the ice back with it
            h.assertTrue(level.getBlockState(stuckSlime).is(Blocks.SLIME_BLOCK) && level.getBlockState(carried).is(Blocks.ICE),
                    "the slime block that would carry the boss's ice was not pushed");
            h.assertFalse(level.getBlockState(stuckBase).getValue(PistonBaseBlock.EXTENDED), "that piston did not extend");
            h.assertTrue(level.getBlockState(freeSlime.east()).is(Blocks.SLIME_BLOCK) && level.getBlockState(freeStone.east()).is(Blocks.STONE),
                    "the slime block carrying plain stone pushed both");
        });
        h.runAfterDelay(16, () -> {
            h.assertFalse(level.getBlockState(plainBase).getValue(PistonBaseBlock.EXTENDED), "the plain piston retracted");
            h.assertTrue(level.getBlockState(plainBase.east()).isAir(), "its head is gone");
            h.assertTrue(level.getBlockState(ahead).is(Blocks.ICE), "the recorded ice stays");
            h.assertTrue(level.getBlockState(pulledIce).is(Blocks.ICE) && level.getBlockState(pulledIce.west()).is(Blocks.PISTON_HEAD),
                    "the sticky piston did not pull the recorded ice");
            h.assertTrue(level.getBlockState(stickyBase).getValue(PistonBaseBlock.EXTENDED), "the sticky piston stays extended");
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            List<BlockPos> recorded = List.of(ahead, carried, pulledIce);
            for (int z : new int[]{2, 6, 7, 9, 13, 14}) {
                for (int y = 2; y <= 3; y++) {
                    for (int x = 3; x <= 7; x++) {
                        BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                        if (!recorded.contains(p)) level.setBlock(p, Blocks.AIR.defaultBlockState(), quiet);
                    }
                }
            }
            boss.discard();
            for (BlockPos p : recorded) h.assertTrue(level.getBlockState(p).isAir(), "the recorded ice restored to air at " + p);
            h.succeed();
        });
    }

    /** The unstick never sets a creature down in lava: with lava right above the pit, the player ends up above it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void arenaUnstickSkipsLava(GameTestHelper h) {
        CelestialBoss boss = boss(h, 8);
        h.runAfterDelay(2, () -> {
            ServerLevel level = h.getLevel();
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            BlockPos pit = floorAt(h, 3, 3);
            h.assertTrue(boss.arena().set(pit, Blocks.AIR.defaultBlockState()), "a pit dug");
            level.setBlock(pit.above(), Blocks.LAVA.defaultBlockState(), quiet); // gone again before its first flow tick
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.teleportTo(pit.getX() + 0.5, pit.getY(), pit.getZ() + 0.5);
            boss.arena().restoreAll();
            h.assertTrue(level.getBlockStates(p.getBoundingBox()).noneMatch(s -> s.getFluidState().is(FluidTags.LAVA)),
                    "the player is not set down in the lava, at y " + p.getY());
            h.assertTrue(p.getY() >= pit.getY() + 2 - 1.0E-6, "set down above the lava, at y " + p.getY());
            level.setBlock(pit.above(), Blocks.AIR.defaultBlockState(), quiet);
            level.getServer().getPlayerList().remove(p);
            boss.discard();
            h.succeed();
        });
    }

    /**
     * A sticky piston's pull carries more than the slime block it pulls: a block stuck to the slime block pushes the
     * line ahead of it, so a recorded block two deep in that line stops the pull (it stays, and so does the piston's
     * head). Honey does not stick to slime: a recorded block behind a honey block beside the pulled slime block does not
     * stop the pull, and it stays where it is.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = BATCH)
    public static void arenaStickyPullCarriedLine(GameTestHelper h) {
        CelestialBoss boss = boss(h, 13);
        ServerLevel level = h.getLevel();
        BlockState sticky = Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
        // In the air (y 4 and 5), so the slime blocks carry no floor with them. Carried line (z 3): piston (4,4), head
        // (5,4), slime (6,4); stone (6,5) on the slime pushes stone (5,5) and the recorded ice (4,5), above the piston.
        BlockPos linePiston = h.absolutePos(new BlockPos(4, 4, 3)), lineSlime = h.absolutePos(new BlockPos(6, 4, 3)),
                lineIce = h.absolutePos(new BlockPos(4, 5, 3));
        // Honey (z 8): piston (4,4), head (5,4), slime (6,4); honey beside the slime (6,4,9) and the recorded ice behind
        // it (6,4,10).
        BlockPos honeyPiston = h.absolutePos(new BlockPos(4, 4, 8)), honeySlime = h.absolutePos(new BlockPos(6, 4, 8)),
                honey = h.absolutePos(new BlockPos(6, 4, 9)), honeyIce = h.absolutePos(new BlockPos(6, 4, 10));
        h.runAfterDelay(2, () -> {
            for (int z : new int[]{3, 8}) {
                h.setBlock(new BlockPos(4, 4, z), sticky);
                h.setBlock(new BlockPos(3, 4, z), Blocks.REDSTONE_BLOCK);
            }
        });
        h.runAfterDelay(8, () -> {
            h.assertTrue(level.getBlockState(linePiston).getValue(PistonBaseBlock.EXTENDED), "the first piston extended");
            h.assertTrue(level.getBlockState(honeyPiston).getValue(PistonBaseBlock.EXTENDED), "the second piston extended");
            h.setBlock(new BlockPos(6, 4, 3), Blocks.SLIME_BLOCK);
            h.setBlock(new BlockPos(6, 5, 3), Blocks.STONE);
            h.setBlock(new BlockPos(5, 5, 3), Blocks.STONE);
            h.assertTrue(boss.arena().set(lineIce, ICE), "ice two deep in the line the stone pushes");
            h.setBlock(new BlockPos(6, 4, 8), Blocks.SLIME_BLOCK);
            h.setBlock(new BlockPos(6, 4, 9), Blocks.HONEY_BLOCK);
            h.assertTrue(boss.arena().set(honeyIce, ICE), "ice stuck to the honey block");
            h.setBlock(new BlockPos(3, 4, 3), Blocks.AIR); // unpowered: both would pull their slime block back
            h.setBlock(new BlockPos(3, 4, 8), Blocks.AIR);
        });
        h.runAfterDelay(18, () -> {
            h.assertTrue(level.getBlockState(lineIce).is(Blocks.ICE), "the recorded ice in the carried line stays");
            h.assertTrue(level.getBlockState(lineIce.west()).isAir(), "nothing pushed it out");
            h.assertTrue(level.getBlockState(lineSlime).is(Blocks.SLIME_BLOCK), "the first slime block was not pulled");
            h.assertTrue(level.getBlockState(linePiston).getValue(PistonBaseBlock.EXTENDED), "the first piston stays extended");
            h.assertFalse(level.getBlockState(honeyPiston).getValue(PistonBaseBlock.EXTENDED), "the second piston retracted");
            h.assertTrue(level.getBlockState(honeySlime.west()).is(Blocks.SLIME_BLOCK), "it pulled its slime block");
            h.assertTrue(level.getBlockState(honey).is(Blocks.HONEY_BLOCK), "the honey block stayed: it does not stick to slime");
            h.assertTrue(level.getBlockState(honeyIce).is(Blocks.ICE), "the recorded ice behind the honey stays");
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            List<BlockPos> recorded = List.of(lineIce, honeyIce);
            for (int z = 2; z <= 11; z++) {
                for (int y = 4; y <= 5; y++) {
                    for (int x = 3; x <= 7; x++) {
                        BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                        if (!recorded.contains(p)) level.setBlock(p, Blocks.AIR.defaultBlockState(), quiet);
                    }
                }
            }
            boss.discard();
            for (BlockPos p : recorded) h.assertTrue(level.getBlockState(p).isAir(), "the recorded ice restored to air at " + p);
            h.succeed();
        });
    }
}
