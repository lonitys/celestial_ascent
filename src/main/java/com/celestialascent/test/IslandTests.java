package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.ascendant.finale.SeamBreak;
import com.celestialascent.core.ModConfig;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The islands (spec §1.3, §2.3, §4.4; decisions D, E): the seams break away at his break and come back after him. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class IslandTests {
    static final String ISLANDS = "b3b_islands";
    /** Arena changes off (a batch of its own: the config is the server's). */
    static final String REFUSED = "b3b_break_refused";

    /**
     * The geometry the finale reads (pure): each island's centre and radius agree with island() for every column; the
     * island nearest a point over air; 312 island edge columns (48 on the central island, 44 on each outer one), each an
     * island column next to a seam; the nearest edge of a seam column (ties in the list's order); 1406 seams, in the break's
     * order from C outward, never C's own column (his throne is read from its floor block after a reload).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ISLANDS)
    public static void theIslandsGeometry(GameTestHelper h) {
        CoreTests.eq(h, Vec3.ZERO, ZenithArena.islandCentre(0), "the central island round C");
        h.assertTrue(ZenithArena.islandCentre(1).distanceTo(new Vec3(0, 0, 19)) < 1e-9, "island 1 to the south, 19 out");
        h.assertTrue(ZenithArena.islandCentre(4).distanceTo(new Vec3(0, 0, -19)) < 1e-9, "island 4 to the north (the throne's)");
        CoreTests.eq(h, 9, ZenithArena.islandRadius(0), "central: 9");
        CoreTests.eq(h, 8, ZenithArena.islandRadius(3), "outer: 8");
        for (int dx = -30; dx <= 30; dx++) {
            for (int dz = -30; dz <= 30; dz++) {
                int k = ZenithArena.island(dx, dz);
                if (k < 0) continue;
                double d = ZenithArena.islandCentre(k).distanceTo(new Vec3(dx, 0, dz));
                h.assertTrue(d <= ZenithArena.islandRadius(k) + 1e-6, "column " + dx + "," + dz + " within island " + k + "'s disc");
                CoreTests.eq(h, k, ZenithArena.islandOf(dx, dz), "an island's column is nearest its own disc: " + dx + "," + dz);
            }
        }
        CoreTests.eq(h, 0, ZenithArena.islandOf(0, 9.6), "0.6 past the central island: the central one");
        CoreTests.eq(h, 1, ZenithArena.islandOf(0, 10.2), "0.8 short of island 1: island 1");
        List<ZenithArena.Column> edges = ZenithArena.islandEdges();
        CoreTests.eq(h, 312, edges.size(), "312 edge columns");
        CoreTests.eq(h, 48, ZenithArena.islandEdges(0).size(), "48 on the central island");
        for (int k = 1; k < ZenithArena.ISLANDS; k++) CoreTests.eq(h, 44, ZenithArena.islandEdges(k).size(), "44 on island " + k);
        for (ZenithArena.Column e : edges) {
            h.assertTrue(ZenithArena.island(e.dx(), e.dz()) >= 0, "an edge is an island column");
            boolean seam = false;
            for (int[] n : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) seam |= ZenithArena.island(e.dx() + n[0], e.dz() + n[1]) == ZenithArena.SEAM;
            h.assertTrue(seam, "an edge has a seam beside it");
        }
        CoreTests.eq(h, new ZenithArena.Column(0, 9), ZenithArena.nearestIslandEdge(0, 10),
                "the seam at 10 on the axis: the central island's edge at 9 (a tie with 11, the list's order)");
        CoreTests.eq(h, new ZenithArena.Column(0, 9), ZenithArena.nearestIslandEdge(0, 9), "an edge is its own nearest edge");
        List<ZenithArena.Column> seams = ZenithArena.seamsOutward();
        CoreTests.eq(h, SeamBreak.SEAM_COLUMNS, seams.size(), "1406 seam columns");
        h.assertTrue(seams.stream().noneMatch(s -> s.dx() == 0 && s.dz() == 0), "C's own column is never a seam: no break touches the floor block his throne is read from");
        for (int i = 0; i < seams.size(); i++) {
            ZenithArena.Column b = seams.get(i);
            CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(b.dx(), b.dz()), "a seam: " + b);
            if (i == 0) continue; // the nearest has none before it to follow
            ZenithArena.Column a = seams.get(i - 1);
            h.assertTrue(a.dx() * a.dx() + a.dz() * a.dz() <= b.dx() * b.dx() + b.dz() * b.dz(), "outward from C");
        }
        h.succeed();
    }

    /**
     * On a placed throne: none of his edits stand as the break begins (his realm's restored), and still none on its tick 69,
     * the seam at 10 whole; by its tick 85 the nearer half of the seams is gone (726 columns) and the rim's still stand; by
     * 100 every seam column is air through its three layers (4218 edits), every island and gate column as it was; at his
     * removal every seam is back, and none of his edits stands.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ISLANDS, timeoutTicks = 300)
    public static void theSeamsBreakAwayAndComeBack(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_SEAMS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        boolean[] seen = new boolean[4];
        h.runAfterDelay(20, () -> k.setHealth(k.getMaxHealth() * 0.39f)); // the Void realm's cracks spread first (12 ticks)
        h.onEachTick(() -> {
            long t = BreakTests.breakTick(k);
            if (t == 1) {
                seen[0] = true;
                CoreTests.eq(h, 0, k.arena().count(), "his realm's edits restored as the break began");
            } else if (t == SeamBreak.SEAMS_FROM - 1) {
                seen[3] = true;
                CoreTests.eq(h, 0, k.arena().count(), "no seam broken by tick 69: they go from 70");
                h.assertTrue(level.getBlockState(c.offset(0, -1, 10)).is(ZenithBlocks.ZENITH_SEAM_STONE.get()), "the inner seam at 10 whole at 69");
            } else if (t == 85) {
                seen[1] = true;
                CoreTests.eq(h, 2178, k.arena().count(), "726 columns by tick 85 (16 of the break's 31 ticks), three layers each");
                h.assertTrue(level.getBlockState(c.offset(0, -1, 10)).isAir(), "the inner seam at 10 gone");
                h.assertTrue(level.getBlockState(c.offset(0, -1, 29)).is(ZenithBlocks.ZENITH_SEAM_STONE.get()), "the rim's seam at 29 still there");
            } else if (t == Finale.GROW_TO + 1) {
                seen[2] = true;
                CoreTests.eq(h, SeamBreak.SEAM_EDITS, k.arena().count(), "4218 edits: every seam column, three layers");
                for (int dx = -30; dx <= 30; dx++) {
                    for (int dz = -30; dz <= 30; dz++) {
                        int i = ZenithArena.island(dx, dz);
                        if (i == ZenithArena.OUTSIDE) continue;
                        for (int y = 1; y <= 3; y++) {
                            BlockState s = level.getBlockState(c.offset(dx, -y, dz));
                            if (i == ZenithArena.SEAM) h.assertTrue(s.isAir(), "seam " + dx + "," + dz + " layer " + y + " gone");
                            else h.assertFalse(s.isAir(), "island or gate " + dx + "," + dz + " layer " + y + " stands");
                        }
                    }
                }
                k.discard(); // his removal: restoreForGood
                for (ZenithArena.Column s : ZenithArena.seamsOutward()) {
                    h.assertTrue(level.getBlockState(c.offset(s.dx(), -1, s.dz())).is(ZenithBlocks.ZENITH_SEAM_STONE.get()), "seam " + s + " back");
                    h.assertFalse(level.getBlockState(c.offset(s.dx(), -3, s.dz())).isAir(), "its bottom layer back");
                }
                CoreTests.eq(h, 0, k.arena().count(), "nothing of his left standing");
                for (boolean b : seen) h.assertTrue(b, "every check ran");
                h.succeed();
            }
        });
    }

    /**
     * At the break's tick 68 a player standing on a seam moves to the nearest island edge's top, at rest and at no cost;
     * one whose nearest edge is blocked (island 4's at -11, for the seam at -10) to the next nearest (the central island's
     * at -9); one on an island stays, and so does a creative flier over a seam. A break resumed after a reload once seams
     * had broken (at its tick 85) moves the player who stepped onto an unbroken seam since (the rim's at 29) first, to its
     * island's edge, then finishes with exactly 4218 edits: each seam column's three layers once, the broken ones not again.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ISLANDS, timeoutTicks = 300)
    public static void aPlayerOnASeamIsMovedToTheNearestEdge(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_SEAM_PLAYERS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        ServerPlayer onSeam = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer onIsland = AscendantKitTests.victim(h, new Vec3(8.5, 2, 9.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(8.5, 2, 10.5));
        ServerPlayer edgeBlocked = AscendantKitTests.victim(h, new Vec3(9.5, 2, 8.5));
        float[] health = new float[1];
        int reloadAt = 85;
        h.runAfterDelay(3, () -> {
            onSeam.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 10.5, 0, 0);    // column (0, 10): a seam
            onIsland.teleportTo(level, c.getX() + 3.5, c.getY(), c.getZ() + 6.5, 0, 0);   // the central island
            flier.setGameMode(GameType.CREATIVE);
            flier.getAbilities().flying = true;
            flier.onUpdateAbilities();
            flier.teleportTo(level, c.getX() + 1.5, c.getY() + 1, c.getZ() + 10.5, 0, 0); // over (1, 10), a seam
            level.setBlock(c.offset(0, 0, -11), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS); // island 4's edge at -11 blocked
            edgeBlocked.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() - 9.5, 0, 0); // column (0, -10): a seam
            health[0] = onSeam.getHealth();
            k.setHealth(k.getMaxHealth() * 0.39f);
        });
        FirstAscendant[] back = {null};
        long[] reloaded = {0};
        h.onEachTick(() -> {
            FirstAscendant b = back[0];
            if (b != null) {
                if (level.getGameTime() - reloaded[0] < 3) return;
                h.assertTrue(b.inTransition(), "the resumed break still runs");
                h.assertTrue(onSeam.position().distanceTo(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 27.5)) < 0.01,
                        "the resumed break moved the player on the rim's seam to island 1's edge at 27: " + onSeam.position().subtract(Vec3.atLowerCornerOf(c)));
                CoreTests.eq(h, SeamBreak.SEAM_EDITS, b.arena().count(), "finished: exactly 4218 edits");
                Set<BlockPos> layers = new HashSet<>();
                for (ZenithArena.Column s : ZenithArena.seamsOutward()) for (int y = 1; y <= ZenithArena.FLOOR_THICK; y++) layers.add(c.offset(s.dx(), -y, s.dz()));
                Set<BlockPos> taken = new HashSet<>(b.arena().positions(SeamBreak.TAG));
                long stray = taken.stream().filter(pos -> !layers.contains(pos)).count();
                h.assertTrue(taken.size() == SeamBreak.SEAM_EDITS && stray == 0,
                        "each seam column's three layers taken once, nothing else: " + taken.size() + " positions, " + stray + " off the seams");
                h.succeed();
                return;
            }
            long t = BreakTests.breakTick(k);
            if (t == SeamBreak.MOVE_PLAYERS + 1) {
                h.assertTrue(onSeam.position().distanceTo(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 9.5)) < 0.01,
                        "on the central island's edge at 9: " + onSeam.position().subtract(Vec3.atLowerCornerOf(c)));
                CoreTests.eq(h, Vec3.ZERO, onSeam.getDeltaMovement(), "at rest");
                DifficultyWiringTests.near(h, health[0], onSeam.getHealth(), 1e-6, "no cost");
                h.assertTrue(edgeBlocked.position().distanceTo(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() - 8.5)) < 0.01,
                        "its nearest edge blocked: the next, the central island's at -9: " + edgeBlocked.position().subtract(Vec3.atLowerCornerOf(c)));
                h.assertTrue(onIsland.position().distanceTo(new Vec3(c.getX() + 3.5, c.getY(), c.getZ() + 6.5)) < 0.01, "the island's player stays");
                h.assertTrue(flier.position().distanceTo(new Vec3(c.getX() + 1.5, c.getY() + 1, c.getZ() + 10.5)) < 0.01, "the creative flier stays");
            } else if (t == reloadAt - 1) {
                h.assertTrue(level.getBlockState(c.offset(0, -1, 29)).is(ZenithBlocks.ZENITH_SEAM_STONE.get()), "the rim's seam at 29 still there");
                onSeam.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 29.5, 0, 0); // onto it, after the tick-68 move
            } else if (t == reloadAt) {
                h.assertTrue(k.arena().count() > 0 && k.arena().count() < SeamBreak.SEAM_EDITS, "some seams broke before the reload: " + k.arena().count());
                back[0] = BreakTests.reload(h, k, c);
                reloaded[0] = level.getGameTime();
            }
        });
    }

    /**
     * A knight that comes into stage 5 past the break (loaded straight in) finds the islands at once: his first AI step
     * moves a player standing on a seam to the nearest island edge (as the break's tick 68 would), then breaks every seam
     * stone column (4218 edits), saved as SeamsBroken. A seam column topped with plain Zenith Stone (a real island's top, as
     * under a knight whose home is not a throne's C) is none of his seams: it stays whole. A block low over C stands in his
     * grown body's way: he grows clear of it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ISLANDS, timeoutTicks = 100)
    public static void aKnightLoadedPastTheBreakFindsTheIslands(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_SEAMS_LOADED);
        BlockPos low = c.above(5); // in the giant's body (9 high) over C from his floor (C.y + 2) up
        level.setBlock(low, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        TrialTestKit.afterTest(h, () -> level.setBlock(low, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        BlockPos plain = c.offset(-10, -1, 0); // the top of the seam column (-10, 0)
        level.setBlock(plain, ZenithBlocks.ZENITH_STONE.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer onSeam = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        onSeam.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 10.5, 0, 0); // column (0, 10): a seam
        h.runAfterDelay(4, () -> {
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "the giant");
            h.assertTrue(level.noCollision(k), "grown clear of the block over C, at " + k.position().subtract(Vec3.atLowerCornerOf(c)));
            h.assertTrue(onSeam.position().distanceTo(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 9.5)) < 0.01,
                    "the player on a seam moved to the central island's edge at 9: " + onSeam.position().subtract(Vec3.atLowerCornerOf(c)));
            h.assertTrue(level.getBlockState(plain).is(ZenithBlocks.ZENITH_STONE.get()) && !level.getBlockState(plain.below()).isAir()
                    && !level.getBlockState(plain.below(2)).isAir(), "the seam column topped with plain Zenith Stone stays whole");
            CoreTests.eq(h, SeamBreak.SEAM_EDITS - ZenithArena.FLOOR_THICK, k.arena().count(), "every seam stone column at once, the plain one left");
            h.assertTrue(h.getLevel().getBlockState(c.offset(0, -1, 29)).isAir(), "the rim's seam too");
            CompoundTag t = k.saveWithoutId(new CompoundTag());
            h.assertTrue(t.getBoolean("SeamsBroken"), "saved as SeamsBroken");
            h.succeed();
        });
    }

    /**
     * Where the arena refuses his changes (arena changes off) the platform stays whole (decision D): no seam breaks, nobody
     * is moved; the sky frees and he ascends as anywhere. At the break's tick 100 the islands are settled for his life,
     * saved as SeamsBroken: the knight loaded from that save with arena changes back on breaks no seam, in his break's
     * rest nor after it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = REFUSED, timeoutTicks = 300)
    public static void aRefusingArenaKeepsThePlatformWhole(GameTestHelper h) {
        TrialTestKit.refuseArenaChanges();
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_SEAMS_REFUSED);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        ServerPlayer onSeam = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        h.runAfterDelay(3, () -> {
            onSeam.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 10.5, 0, 0);
            k.setHealth(k.getMaxHealth() * 0.39f);
        });
        FirstAscendant[] back = {null};
        long[] after = {-1};
        h.onEachTick(() -> {
            FirstAscendant b = back[0];
            if (b != null) {
                if (b.inScene()) return;
                if (after[0] < 0) after[0] = level.getGameTime();
                if (level.getGameTime() - after[0] < 5) return;
                CoreTests.eq(h, 0, b.arena().count(), "loaded from that save with arena changes back on: no edit of his, after his break too");
                for (ZenithArena.Column s : ZenithArena.seamsOutward()) {
                    h.assertTrue(level.getBlockState(c.offset(s.dx(), -1, s.dz())).is(ZenithBlocks.ZENITH_SEAM_STONE.get()), "seam " + s + " still whole");
                }
                h.assertTrue(b.finale().seams().settled() && b.flies(), "settled, his ascended form flying over the whole platform");
                h.succeed();
                return;
            }
            if (BreakTests.breakTick(k) != Finale.GROW_TO + 1) return;
            CoreTests.eq(h, 0, k.arena().count(), "no edit of his");
            for (ZenithArena.Column s : ZenithArena.seamsOutward()) {
                h.assertTrue(level.getBlockState(c.offset(s.dx(), -1, s.dz())).is(ZenithBlocks.ZENITH_SEAM_STONE.get()), "seam " + s + " whole");
            }
            h.assertTrue(onSeam.position().distanceTo(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 10.5)) < 0.01, "nobody moved off a seam that stays");
            h.assertTrue(k.finale().skyFree(), "the sky free all the same");
            h.assertTrue(k.finale().seams().settled(), "settled at the break's tick 100: the platform whole for his life");
            h.assertTrue(k.saveWithoutId(new CompoundTag()).getBoolean("SeamsBroken"), "saved as SeamsBroken");
            TrialTestKit.configForBatch(ModConfig.ARENA_CHANGES, true); // the batch's restore puts the switch back as it was
            back[0] = BreakTests.reload(h, k, c);
            h.assertTrue(back[0].arena().allowed(), "arena changes back on");
        });
    }

    /** After the refused batch, however its test ended (a timeout too): arena changes back as they were. */
    @AfterBatch(batch = REFUSED)
    public static void restoreArenaChanges(ServerLevel level) {
        TrialTestKit.restoreBatchConfig();
    }
}
