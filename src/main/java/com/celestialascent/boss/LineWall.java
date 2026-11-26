package com.celestialascent.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.IntFunction;

/**
 * A wall along a line on the ground, raised through arena edits (glacier walls, rising pillars in a row):
 * <ul>
 *   <li>{@link #columns} turns the line into block columns on the ground. {@code thick}: each column touches the next one
 *       by a side, never only by a corner, so a diagonal wall reads as a solid line with no stair gaps;</li>
 *   <li>{@link #raise} builds the columns up as one edit group (its tag and expiry, {@link ArenaEdits#group}), the
 *       bottom row at once and each row above {@code rowDelay} ticks later through {@link CelestialBoss#later} (a cut
 *       attack raises no more rows). Only into free space ({@link #free}): a creature standing in a column keeps it
 *       free, as do blocks that are no cover. If the arena refuses the wall outright (some column was free, none could
 *       be placed: arena changes off, mob griefing, claims), {@link #refused()} is true: start the stand-in then, a
 *       {@link Hazard} along the line.</li>
 * </ul>
 */
public final class LineWall {
    private final List<BlockPos> blocks = new ArrayList<>();
    private boolean refused;

    private LineWall() {}

    /**
     * The bottom block of each wall column from {@code from} to {@code to} (horizontal; the heights come from the ground,
     * looked for from the boss's height): the first free block on the ground, where a cover on it (a snow layer, grass)
     * is replaced. Columns without ground within 8 blocks are left out. Thick: diagonal steps get the in-between column
     * nearer the line, so neighbours always share a side.
     */
    public static List<BlockPos> columns(CelestialBoss boss, Vec3 from, Vec3 to, boolean thick) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        double len = d.length();
        LinkedHashSet<Long> cells = new LinkedHashSet<>();
        int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
        for (double t = 0; t <= len + 1e-6; t += 0.25) {
            double k = len < 1e-6 ? 0 : t / len;
            int x = Mth.floor(from.x + d.x * k), z = Mth.floor(from.z + d.z * k);
            if (x == lastX && z == lastZ) continue;
            if (thick && lastX != Integer.MIN_VALUE && x != lastX && z != lastZ) {
                // A corner step: add the in-between column whose centre lies nearer the line.
                double ax = distance(from, d, lastX + 0.5, z + 0.5), bx = distance(from, d, x + 0.5, lastZ + 0.5);
                if (ax <= bx) cells.add(BlockPos.asLong(lastX, 0, z));
                else cells.add(BlockPos.asLong(x, 0, lastZ));
            }
            cells.add(BlockPos.asLong(x, 0, z));
            lastX = x;
            lastZ = z;
        }
        List<BlockPos> out = new ArrayList<>();
        for (long c : cells) {
            BlockPos base = base(boss, BlockPos.getX(c), BlockPos.getZ(c));
            if (base != null) out.add(base);
        }
        return out;
    }

    /** Distance of point (x, z) from the line through {@code from} along {@code d} (horizontal). */
    private static double distance(Vec3 from, Vec3 d, double x, double z) {
        double len = Math.sqrt(d.x * d.x + d.z * d.z);
        if (len < 1e-6) return Math.hypot(x - from.x, z - from.z);
        return Math.abs((x - from.x) * d.z - (z - from.z) * d.x) / len;
    }

    /** The lowest block of a wall column: the first free block on the ground (a cover on the ground is replaced), or null. */
    private static BlockPos base(CelestialBoss boss, int x, int z) {
        Level level = boss.level();
        double top = ZoneGround.groundY(level, x, z, boss.getY(), 8);
        if (Double.isNaN(top)) return null;
        int y = Mth.ceil(top - 1e-3);
        BlockState below = level.getBlockState(new BlockPos(x, y - 1, z));
        if (below.canBeReplaced() && below.getFluidState().isEmpty() && !below.isAir()) y--; // a snow layer, grass
        return new BlockPos(x, y, z);
    }

    /**
     * Free for a wall block: air or a replaceable cover without fluid (grass, a snow layer), and no living thing in it.
     */
    public static boolean free(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (!s.isAir() && !(s.canBeReplaced() && s.getFluidState().isEmpty())) return false;
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(p), LivingEntity::isAlive).isEmpty();
    }

    /**
     * Raises a wall of {@code height} rows on {@code bases} as the group's edits: row r's state is {@code rowState(r)}.
     * Row 0 now, row r after {@code r * rowDelay} ticks (an attack's later: a cut attack raises no more rows), each block
     * only on its own row below (still standing) and into free space.
     */
    public static LineWall raise(CelestialBoss boss, List<BlockPos> bases, int height, IntFunction<BlockState> rowState,
                                 int rowDelay, ArenaEdits.Group group) {
        LineWall wall = new LineWall();
        Level level = boss.level();
        List<BlockPos> placed = new ArrayList<>();
        int tried = 0;
        for (BlockPos base : bases) {
            if (!free(level, base)) continue;
            tried++;
            if (group.set(base, rowState.apply(0))) placed.add(base);
        }
        wall.blocks.addAll(placed);
        wall.refused = tried > 0 && placed.isEmpty();
        for (int row = 1; row < height && !placed.isEmpty(); row++) {
            int r = row;
            boss.later(rowDelay * row, () -> {
                for (BlockPos base : placed) {
                    BlockPos p = base.above(r);
                    if (!level.getBlockState(base.above(r - 1)).is(rowState.apply(r - 1).getBlock()) || !free(level, p)) continue;
                    if (group.set(p, rowState.apply(r))) wall.blocks.add(p);
                }
            });
        }
        return wall;
    }

    /** The blocks placed so far (rows above the first are added as they rise). */
    public List<BlockPos> blocks() {
        return Collections.unmodifiableList(blocks);
    }

    /** Whether the arena refused the wall outright: some column was free and none of them could be placed. */
    public boolean refused() {
        return refused;
    }
}
