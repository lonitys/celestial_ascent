package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.retrogen.StructureSurvey;
import com.celestialascent.titans.ShrineMaps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * The structure survey behind shrine maps and the star compass ({@link StructureSurvey}) and the maps themselves
 * ({@link ShrineMaps}): the nearest structure of a ring wins, the budget is shared fairly, finished surveys let go of their
 * walk and are forgotten, what a map found survives a restart, and broken maps or a failed biome preview never crash the
 * server tick.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SurveyTests {
    private SurveyTests() {}

    static final String BATCH = "surveys";
    static final int X = 30000, Z = 30000;

    private static TagKey<Structure> villages() {
        return TagKey.create(Registries.STRUCTURE, ResourceLocation.withDefaultNamespace("village"));
    }

    /** Ring 1 holds a far structure first and a nearer one after it: the walk finishes the ring and takes the nearer. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void surveyTakesTheNearestInItsRing(GameTestHelper h) {
        BlockPos from = new BlockPos(X, 70, Z), far = from.offset(300, 0, 0), near = from.offset(0, 0, -100), next = from.offset(40, 0, 0);
        var s = StructureSurvey.fake(h.getLevel(), from, 8, k -> switch (k) {
            case 0 -> Collections.nCopies(1, null);
            case 1 -> java.util.Arrays.asList(null, far, null, near, null);
            default -> List.of(next);
        });
        for (int i = 0; i < 50 && !s.done(); i++) StructureSurvey.advanceForTest(s);
        h.assertTrue(s.done(), "done after its second ring");
        CoreTests.eq(h, near, s.result().orElse(null), "the nearest of its ring, not the first one found");
        CoreTests.eq(h, List.of(near), s.chosen(), "only the chosen one is referenced");
        CoreTests.eq(h, 0, s.cellsHeld(), "a finished survey holds no cells");
        h.succeed();
    }

    /**
     * The shared 2 ms budget, on a fake clock that only the cells move (exact counts, whatever the machine's speed): cells
     * of 0.5 ms make 4 cells a round, shared cell by cell between two surveys; cells of 3 ms make one cell a round for the
     * whole set, the surveys taking turns (each survey used to get a cell every tick, whatever the budget); and every
     * round checks at least one cell, however dear.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void surveysShareTheBudgetFairly(GameTestHelper h) {
        BlockPos from = new BlockPos(X + 500, 70, Z);
        long budget = 2_000_000L;
        StructureSurvey.FakeClock clock = new StructureSurvey.FakeClock();
        var cheap = StructureSurvey.fake(h.getLevel(), from, 32, k -> Collections.nCopies(8, null), 500_000L, clock);
        for (int tick = 1; tick <= 3; tick++) {
            StructureSurvey.roundForTest(List.of(cheap), budget, tick, clock);
            CoreTests.eq(h, 4 * tick, cheap.cellsChecked(), "0.5 ms cells after round " + tick + " (4 a round)");
        }
        var c = StructureSurvey.fake(h.getLevel(), from, 32, k -> Collections.nCopies(8, null), 500_000L, clock);
        var d = StructureSurvey.fake(h.getLevel(), from.offset(64, 0, 0), 32, k -> Collections.nCopies(8, null), 500_000L, clock);
        StructureSurvey.roundForTest(List.of(c, d), budget, 1, clock);
        CoreTests.eq(h, List.of(2, 2), List.of(c.cellsChecked(), d.cellsChecked()), "two surveys of 0.5 ms cells share a round's 4");
        var a = StructureSurvey.fake(h.getLevel(), from, 32, k -> Collections.nCopies(8, null), 3_000_000L, clock);
        var b = StructureSurvey.fake(h.getLevel(), from.offset(64, 0, 0), 32, k -> Collections.nCopies(8, null), 3_000_000L, clock);
        StructureSurvey.Survey last = null;
        for (int tick = 1; tick <= 6; tick++) {
            int before = a.cellsChecked() + b.cellsChecked(), beforeA = a.cellsChecked();
            StructureSurvey.roundForTest(List.of(a, b), budget, tick, clock);
            CoreTests.eq(h, before + 1, a.cellsChecked() + b.cellsChecked(), "3 ms cells: one cell in round " + tick + " for the whole set");
            StructureSurvey.Survey now = a.cellsChecked() > beforeA ? a : b;
            h.assertTrue(now != last, "the surveys take turns (round " + tick + ")");
            last = now;
        }
        CoreTests.eq(h, List.of(3, 3), List.of(a.cellsChecked(), b.cellsChecked()), "each survey's share of six rounds");
        var dear = StructureSurvey.fake(h.getLevel(), from, 32, k -> Collections.nCopies(8, null), 50_000_000L, clock);
        for (int tick = 1; tick <= 3; tick++) StructureSurvey.roundForTest(List.of(dear), budget, tick, clock);
        CoreTests.eq(h, 3, dear.cellsChecked(), "a 50 ms cell still gets checked once a round");
        h.succeed();
    }

    /**
     * The saved map targets: an entry without its target (broken data) is skipped when loading, not read as 0 0; and a
     * target that is read again (a map asks for it after a restart) moves to the newest end of the eviction order.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "surveys_restart")
    public static void savedSurveyTargetsSkipBrokenEntriesAndStayWhileUsed(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CompoundTag tag = new CompoundTag();
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        CompoundTag good = new CompoundTag(), noTarget = new CompoundTag(), noKey = new CompoundTag();
        good.putString("Key", "a");
        good.putLong("At", 42L);
        noTarget.putString("Key", "b");
        noKey.putLong("At", 7L);
        list.add(good);
        list.add(noTarget);
        list.add(noKey);
        tag.put("Found", list);
        CoreTests.eq(h, java.util.Map.of("a", 42L), StructureSurvey.loadSavedForTest(tag, level.registryAccess()), "what loads");
        StructureSurvey.clear();
        StructureSurvey.clearSaved(level.getServer());
        BlockPos one = new BlockPos(X + 3000, 0, Z), two = new BlockPos(X + 3500, 0, Z);
        StructureSurvey.finishNow(StructureSurvey.request(level, villages(), one, true), one.offset(100, 70, 0));
        StructureSurvey.finishNow(StructureSurvey.request(level, villages(), two, true), two.offset(100, 70, 0));
        String idOne = StructureSurvey.idForTest(new StructureSurvey.Key(level.dimension(), villages(), ChunkPos.asLong(one.getX() >> 4, one.getZ() >> 4),
                true, StructureSurvey.MAX_RINGS));
        CoreTests.eq(h, idOne, StructureSurvey.savedKeysForTest(level.getServer()).get(0), "the first found is the oldest");
        StructureSurvey.clear(); // a restart: the next request reads the saved target
        h.assertTrue(StructureSurvey.request(level, villages(), one, true).done(), "done from the saved target");
        List<String> keys = StructureSurvey.savedKeysForTest(level.getServer());
        CoreTests.eq(h, idOne, keys.get(keys.size() - 1), "read again, it is the newest now");
        StructureSurvey.clear();
        StructureSurvey.clearSaved(level.getServer());
        h.succeed();
    }

    /** A finished survey drops its walk at once and is forgotten five minutes after it finished. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void finishedSurveysAreForgotten(GameTestHelper h) {
        BlockPos from = new BlockPos(X + 1000, 70, Z);
        var s = StructureSurvey.fake(h.getLevel(), from, 8, k -> List.of(from.offset(16 * (k + 1), 0, 0)));
        StructureSurvey.hold(s);
        for (int i = 0; i < 10 && !s.done(); i++) StructureSurvey.advanceForTest(s);
        int finished = h.getLevel().getServer().getTickCount();
        h.assertTrue(s.done() && s.cellsHeld() == 0, "done, its cells dropped");
        StructureSurvey.evictForTest(finished + StructureSurvey.EVICT_TICKS - 1);
        h.assertTrue(StructureSurvey.held(s), "kept for a while (every map of a villager points at the same place)");
        StructureSurvey.evictForTest(finished + StructureSurvey.EVICT_TICKS);
        h.assertFalse(StructureSurvey.held(s), "then forgotten");
        h.succeed();
    }

    /**
     * A "skip known" survey's target is saved with the world: after a restart (the surveys in memory gone) the same
     * request is done at once with the same target, never walking on to the next structure (the first one is referenced
     * by then). A compass survey (not skipping known ones) is not saved: its walk finds the same anyway.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "surveys_restart")
    public static void mapSurveysKeepTheirTargetAfterARestart(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureSurvey.clear();
        StructureSurvey.clearSaved(level.getServer());
        BlockPos from = new BlockPos(X + 1500, 0, Z), target = new BlockPos(X + 1700, 70, Z + 90);
        var first = StructureSurvey.request(level, villages(), from, true);
        StructureSurvey.finishNow(first, target);
        var compass = StructureSurvey.request(level, villages(), from, false);
        StructureSurvey.finishNow(compass, target);
        StructureSurvey.clear(); // the restart
        var again = StructureSurvey.request(level, villages(), from, true);
        h.assertTrue(again.done(), "done at once after the restart");
        CoreTests.eq(h, target, again.result().orElse(null), "the target it found before");
        h.assertFalse(StructureSurvey.request(level, villages(), from, false).done(), "a compass survey walks again");
        StructureSurvey.clear();
        StructureSurvey.clearSaved(level.getServer());
        h.succeed();
    }

    /** An uncharted map that knows its target (written into it as soon as found) is charted there, no survey started. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void mapsThatKnowTheirTargetNeedNoSurvey(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = new BlockPos(X + 2000, 0, Z), target = new BlockPos(X + 2100, 70, Z - 40);
        ItemStack map = uncharted("minecraft:village", level.dimension().location().toString(), origin);
        CustomData.update(DataComponents.CUSTOM_DATA, map, root -> {
            CompoundTag mark = root.getCompound("celestialascent_survey");
            mark.putInt("TX", target.getX());
            mark.putInt("TY", target.getY());
            mark.putInt("TZ", target.getZ());
            root.put("celestialascent_survey", mark);
        });
        ShrineMaps.resolve(map, level);
        var key = new StructureSurvey.Key(level.dimension(), villages(), ChunkPos.asLong(origin.getX() >> 4, origin.getZ() >> 4), true, StructureSurvey.MAX_RINGS);
        h.assertTrue(StructureSurvey.get(key) == null, "no survey was started");
        h.succeedWhen(() -> {
            h.assertFalse(ShrineMaps.uncharted(map), "charted");
            CoreTests.eq(h, target.getX() + " " + target.getZ(), com.celestialascent.ruins.RuinCommands.mapTarget(map), "at its own target");
        });
    }

    /** A map with a mark that does not parse (made in creative, broken data) is ignored, not a crash in the tick. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void brokenShrineMapsAreIgnored(GameTestHelper h) {
        ItemStack map = uncharted("Not A Tag!", "::bad dimension::", BlockPos.ZERO);
        ShrineMaps.resolve(map, h.getLevel());
        h.assertTrue(ShrineMaps.uncharted(map), "left as it is");
        ItemStack empty = new ItemStack(Items.FILLED_MAP);
        CompoundTag root = new CompoundTag();
        root.put("celestialascent_survey", new CompoundTag());
        empty.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        ShrineMaps.resolve(empty, h.getLevel());
        h.succeed();
    }

    /** A biome preview that failed still lets the map be charted (it threw out of the tick before), just without it. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void aFailedPreviewStillChartsTheMap(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos target = new BlockPos(X + 2600, 70, Z + 20);
        ShrineMaps.previewForTest(level, target, CompletableFuture.failedFuture(new IllegalStateException("test: preview failed")));
        try {
            ItemStack made = ShrineMaps.charted(level, target, Component.literal("Test Map"));
            h.assertTrue(made.get(DataComponents.MAP_ID) != null, "charted without its preview");
            ItemStack map = uncharted("minecraft:village", level.dimension().location().toString(), BlockPos.ZERO);
            ShrineMaps.chart(map, level, java.util.Optional.of(target));
            h.assertFalse(ShrineMaps.uncharted(map), "an uncharted map is charted too");
            // Kept failed for a while (no new sampling for every map), then sampled again: not failed until a restart.
            var failed = CompletableFuture.<boolean[]>failedFuture(new IllegalStateException("test: preview failed"));
            ShrineMaps.previewForTest(level, target, failed, 10);
            h.assertTrue(ShrineMaps.previewNowForTest(level, target) == failed, "just failed: the maps go without it for now");
            ShrineMaps.previewForTest(level, target, failed, 1300);
            var again = ShrineMaps.previewNowForTest(level, target);
            h.assertTrue(again != failed, "failed over a minute ago: sampled again");
            again.join();
            h.assertTrue(again.getNow(null) != null, "and this time it worked");
        } finally {
            ShrineMaps.previewForTest(level, target, null);
        }
        h.succeed();
    }

    private static ItemStack uncharted(String tag, String dim, BlockPos origin) {
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        CompoundTag mark = new CompoundTag();
        mark.putString("Tag", tag);
        mark.putString("Dim", dim);
        mark.putInt("X", origin.getX());
        mark.putInt("Y", origin.getY());
        mark.putInt("Z", origin.getZ());
        CompoundTag root = new CompoundTag();
        root.put("celestialascent_survey", mark);
        map.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        return map;
    }
}
