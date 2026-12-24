package com.celestialascent.test;

import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.ruins.RuinAudit;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.RuinStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * What the three sanctums' tests share (R-2c): the boss at its altar for the arena round trip, a placed sanctum for the
 * geometry checks (the old arena kept on the ruin: the pillars, the island's rim), and the pillar count.
 */
final class SanctumChecks {
    private SanctumChecks() {}

    /** A boss at the altar's arena: intro done, home at the altar, {@code up} blocks over the floor, 7 south of the altar. */
    static <T extends CelestialBoss> T boss(ServerLevel level, EntityType<T> type, BlockPos altar, int altarAbove, double up) {
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        T boss = type.create(level);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("IntroDone", true);
        tag.putBoolean("PersistenceRequired", true);
        boss.load(tag);
        boss.moveTo(altar.getX() + 0.5, altar.getY() - altarAbove + up, altar.getZ() + 7.5, 180, 0);
        boss.setHome(altar);
        level.addFreshEntity(boss);
        return boss;
    }

    /** The usual drive: only what the test forces, pinned on its target, then its stage change at {@code health} of its life. */
    static RuinChecks.ArenaFight stageChange(float health) {
        return (helper, boss, target) -> {
            AiRuleTests.idle(boss);
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * health));
        };
    }

    /** Places the sanctum at (x, z) (its floor at its fixed_y), runs {@code check} on it with its altar, then puts the air back. */
    static void placed(GameTestHelper h, RuinChecks.Case c, int x, int z, BiConsumer<StructureStart, BlockPos> check) {
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, c, x, z, level.getSeed());
        var area = RuinChecks.area(start);
        RuinChecks.hold(h, area);
        RuinChecks.restore(level, area);
        RuinPlacer.place(level, start);
        BlockPos altar = c.main().findAltar(level, start);
        h.assertTrue(altar != null, "the altar stands on the core");
        try {
            check.accept(start, altar);
        } finally {
            RuinChecks.restore(level, area);
        }
    }

    /**
     * The old sanctum's six pillars round the altar, each standing (at least {@code minHigh} blocks of {@code pillar}) with
     * its star crystal on top: how many stand.
     */
    static int pillars(ServerLevel level, BlockPos altar, int altarAbove, Block pillar, int minHigh) {
        int floor = altar.getY() - altarAbove, standing = 0;
        for (int dx = -11; dx <= 11; dx++) {
            for (int dz = -11; dz <= 11; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < 9 || d > 11) continue;
                BlockPos base = new BlockPos(altar.getX() + dx, floor + 1, altar.getZ() + dz);
                int h = 0;
                while (level.getBlockState(base.above(h)).is(pillar)) h++;
                if (h >= minHigh && level.getBlockState(base.above(h)).is(com.celestialascent.stars.Stars.STAR_CRYSTAL.get())) standing++;
            }
        }
        return standing;
    }

    /**
     * Seeds (from 0 up) whose starts at (x, z) cover every core variant in every rotation: 3 x 4 of them, one per pair, in
     * the order found.
     */
    static List<Long> everyCoreAndTurn(ServerLevel level, RuinChecks.Case c, int x, int z) {
        Map<String, Long> found = new LinkedHashMap<>();
        for (long s = 0; s < 600 && found.size() < 12; s++) {
            var core = RuinStructure.core(RuinChecks.start(level, c, x, z, s));
            if (core != null) found.putIfAbsent(RuinAudit.name(core) + " " + core.getRotation(), s);
        }
        return new ArrayList<>(found.values());
    }

    /** The start at (x, z) for a seed with only its core (the arena and its island): cheap to place. */
    static StructureStart coreOnly(ServerLevel level, RuinChecks.Case c, int x, int z, long seed) {
        StructureStart full = RuinChecks.start(level, c, x, z, seed);
        return new StructureStart(full.getStructure(), full.getChunkPos(), 0, new PiecesContainer(List.of(RuinStructure.core(full))));
    }

    /** Places a start, runs {@code check} on it with its altar, then puts the air back. */
    static void placedStart(GameTestHelper h, RuinChecks.Case c, StructureStart start, BiConsumer<StructureStart, BlockPos> check) {
        ServerLevel level = h.getLevel();
        var area = RuinChecks.area(start);
        RuinChecks.hold(h, area);
        RuinChecks.restore(level, area);
        RuinPlacer.place(level, start);
        BlockPos altar = c.main().findAltar(level, start);
        try {
            h.assertTrue(altar != null, "the altar stands on the core");
            check.accept(start, altar);
        } finally {
            RuinChecks.restore(level, area);
        }
    }

    /** The first piece of a start whose template name contains {@code part}, or null. */
    static StructurePiece piece(StructureStart start, String part) {
        return start.getPieces().stream().filter(p -> RuinAudit.name(p).contains(part)).findFirst().orElse(null);
    }

    /** Whether a block has nothing to bump into (a player passes through it). */
    static boolean free(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    /**
     * Whether a survival player on the stone {@code lo} gets onto {@code hi} (R-2c's rule for the stair): one higher with at
     * most one block between (their middles within 2.25) or level with at most two between (3.2), with room to jump: the
     * 3 blocks over the lower stone and the 2 over the higher one free.
     */
    static boolean jumpable(ServerLevel level, BlockPos lo, BlockPos hi) {
        int dy = hi.getY() - lo.getY();
        double hd = Math.hypot(hi.getX() - lo.getX(), hi.getZ() - lo.getZ());
        if (!(dy == 1 && hd <= 2.25 || dy == 0 && hd <= 3.2)) return false;
        for (int k = 1; k <= 3; k++) if (!free(level, lo.above(k))) return false;
        for (int k = 1; k <= 2; k++) if (!free(level, hi.above(k))) return false;
        return true;
    }

    /**
     * The stair from the arrival landing down to the plain (R-2c), walked by a survival player's rules ({@link #jumpable}):
     * its head level with the landing's floor and beside it, its foot at the plain's lowest top (184) or under it, and every
     * one of its stones reached from the foot. The landing and the stair alone are placed (they hang in the air here).
     */
    static void stairWalk(GameTestHelper h, RuinChecks.Case c, int x, int z, long seed) {
        ServerLevel level = h.getLevel();
        StructureStart full = RuinChecks.start(level, c, x, z, seed);
        StructurePiece stair = piece(full, "/stair_"), landing = piece(full, "isle_arrival");
        h.assertTrue(stair != null && landing != null, "the arrival landing and its stair (seed " + seed + "): " + full.getPieces().stream().map(RuinAudit::name).toList());
        StructureStart part = new StructureStart(full.getStructure(), full.getChunkPos(), 0, new PiecesContainer(List.of(landing, stair)));
        var area = part.getBoundingBox().inflatedBy(3);
        RuinChecks.hold(h, area);
        RuinChecks.restore(level, area);
        RuinPlacer.place(level, part);
        try {
            BoundingBox b = stair.getBoundingBox();
            List<BlockPos> stones = new ArrayList<>();
            for (BlockPos q : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                if (level.getBlockState(q).isCollisionShapeFullBlock(level, q)) stones.add(q.immutable());
            }
            h.assertTrue(stones.size() >= 30, "the stair's stones (seed " + seed + "): " + stones.size());
            int foot = stones.stream().mapToInt(BlockPos::getY).min().orElseThrow(), head = stones.stream().mapToInt(BlockPos::getY).max().orElseThrow();
            h.assertTrue(foot <= 184, "its foot meets the plain (184 to 193) or lies under it: " + foot);
            BlockPos top = stones.stream().filter(q -> q.getY() == head).findFirst().orElseThrow();
            boolean beside = false;
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos n = top.relative(d);
                if (!b.isInside(n) && level.getBlockState(n).isFaceSturdy(level, n, net.minecraft.core.Direction.UP)) beside = true;
            }
            h.assertTrue(beside, "its head lies beside the landing's floor, level with it: " + top.toShortString());
            Set<BlockPos> reached = new HashSet<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            for (BlockPos q : stones) {
                if (q.getY() == foot) {
                    reached.add(q);
                    queue.add(q);
                }
            }
            while (!queue.isEmpty()) {
                BlockPos a = queue.poll();
                for (BlockPos q : stones) {
                    if (!reached.contains(q) && (jumpable(level, a, q) || jumpable(level, q, a))) {
                        reached.add(q);
                        queue.add(q);
                    }
                }
            }
            List<String> lost = stones.stream().filter(q -> !reached.contains(q)).map(BlockPos::toShortString).toList();
            h.assertTrue(lost.isEmpty(), "every stone is reached from the foot (seed " + seed + "); not: " + lost);
        } finally {
            RuinChecks.restore(level, area);
        }
    }

    /**
     * The vault stays in its island's rock (R-2c: the first tour saw a vault's wall through a thin edge): on the placed
     * sanctum every block just outside a vault piece's box (the spiral, the antechamber, the rooms) is solid or lies in
     * another vault piece or the hall.
     */
    static void vaultInRock(GameTestHelper h, RuinChecks.Case c, int x, int z, long seed) {
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, c, x, z, seed);
        placedStart(h, c, start, (s, altar) -> {
            List<StructurePiece> vault = s.getPieces().stream().filter(p -> RuinAudit.name(p).contains("/vault_")).toList();
            h.assertTrue(vault.size() >= 4, "the vault's pieces (seed " + seed + "): " + vault.stream().map(RuinAudit::name).toList());
            List<String> open = new ArrayList<>();
            for (StructurePiece p : vault) {
                if (RuinAudit.name(p).contains("vault_hall")) continue;
                BoundingBox b = p.getBoundingBox();
                for (BlockPos q : BlockPos.betweenClosed(b.minX() - 1, b.minY() - 1, b.minZ() - 1, b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1)) {
                    if (b.isInside(q)) continue;
                    int out = (q.getX() < b.minX() || q.getX() > b.maxX() ? 1 : 0) + (q.getY() < b.minY() || q.getY() > b.maxY() ? 1 : 0)
                            + (q.getZ() < b.minZ() || q.getZ() > b.maxZ() ? 1 : 0);
                    if (out != 1 || !level.getBlockState(q).isAir()) continue; // the faces' cells only
                    BlockPos qq = q.immutable();
                    if (vault.stream().noneMatch(o -> o != p && o.getBoundingBox().isInside(qq))) open.add(RuinAudit.name(p) + " " + qq.toShortString());
                }
            }
            h.assertTrue(open.isEmpty(), "the vault's boxes are wrapped in rock (seed " + seed + "); open: " + open.subList(0, Math.min(8, open.size())) + " (" + open.size() + ")");
        });
    }

    /** Whether a position lies in any piece of the start but its core (the vault hall, a bridge, a debris island). */
    static boolean inOtherPiece(StructureStart start, BlockPos p) {
        var core = RuinStructure.core(start);
        return start.getPieces().stream().anyMatch(piece -> piece != core && piece.getBoundingBox().isInside(p));
    }
}
