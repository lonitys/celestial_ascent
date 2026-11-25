package com.celestialascent.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The ground under a warning zone, one height per block column: what the client draws a big zone on (a carpet laid
 * flat on every column, see client/WarningZoneRenderer). One grid per zone, sampled all at once on the client and
 * again every few ticks, so arena edits are followed.
 *
 * <p>Which surface a column gets ({@link #surface}): the exposed top closest to the zone's height. It looks down
 * from the zone's height (at most {@link Telegraph#HEIGHT_RANGE} blocks) and climbs only through solid blocks, at
 * most two (a step up). A surface needs two blocks of headroom, so roofs and canopies above the zone never take it,
 * and blocks taller than a full block (fences, walls) are passed through, so the zone lies on the ground around them.
 */
public final class ZoneGround {
    /** Highest step a zone climbs onto, in blocks. */
    public static final int MAX_STEP = 2;

    private final int minX, minZ, size;
    private final double baseY;
    private final float[] tops;
    private boolean flat;
    private int sampledAge;

    /** A grid covering a zone at (x, y, z) reaching {@code reach} blocks; its size is bounded whatever the input. */
    public ZoneGround(double x, double y, double z, float reach) {
        float r = Float.isFinite(reach) ? Mth.clamp(reach, 0, Telegraph.MAX_REACH) : 0;
        int cells = Mth.ceil(r) + 2;
        minX = Double.isFinite(x) ? Mth.floor(x) - cells : 0;
        minZ = Double.isFinite(z) ? Mth.floor(z) - cells : 0;
        size = 2 * cells + 1;
        baseY = Double.isFinite(y) ? y : 0;
        tops = new float[size * size];
    }

    /** Samples every column now (zone age {@code age}). */
    public void sample(BlockGetter level, int age) {
        boolean allBase = true;
        for (int iz = 0; iz < size; iz++) {
            for (int ix = 0; ix < size; ix++) {
                float h = surface(level, minX + ix, minZ + iz, baseY);
                tops[iz * size + ix] = h;
                if (h != 0) allBase = false;
            }
        }
        flat = allBase;
        sampledAge = age;
    }

    /** Every column lies at the zone's own height: the zone can be drawn flat, without cutting it into columns. */
    public boolean isFlat() {
        return flat;
    }

    public int sampledAge() {
        return sampledAge;
    }

    /** Height of a column's surface relative to the zone, or NaN where nothing is drawn (wall, deep pit, off the grid). */
    public float top(int bx, int bz) {
        int ix = bx - minX, iz = bz - minZ;
        if (ix < 0 || iz < 0 || ix >= size || iz >= size) return Float.NaN;
        return tops[iz * size + ix];
    }

    /**
     * The surface a zone at height {@code baseY} lies on in a block column, relative to {@code baseY}, or NaN if it
     * has none within reach: a wall or pillar of three or more blocks, a pit deeper than {@link Telegraph#HEIGHT_RANGE},
     * a ledge without two blocks of headroom.
     */
    public static float surface(BlockGetter level, int bx, int bz, double baseY) {
        int y0 = Mth.floor(baseY + 1e-3); // the block the zone's surface lies in (air above the ground, or a slab)
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, y0, bz);
        // A step up: climb through solid blocks only, at most MAX_STEP of them.
        for (int y = y0; y < y0 + MAX_STEP; y++) {
            double top = standableTop(level, p.setY(y));
            if (Double.isNaN(top)) break;
            if (clear(level, p.setY(y + 1)) && clear(level, p.setY(y + 2))) return (float) (y + top - baseY);
        }
        if (!Double.isNaN(standableTop(level, p.setY(y0)))) return Float.NaN; // a wall or pillar
        // Otherwise down: the first solid block below, if it has headroom.
        int bottom = Mth.floor(baseY - Telegraph.HEIGHT_RANGE) - 1; // the block whose top is HEIGHT_RANGE down
        for (int y = y0 - 1; y >= bottom; y--) {
            double top = standableTop(level, p.setY(y));
            if (Double.isNaN(top)) continue; // air, or a fence or wall passed through
            if (y + top < baseY - Telegraph.HEIGHT_RANGE - 1e-3) return Float.NaN;
            return clear(level, p.setY(y + 1)) && clear(level, p.setY(y + 2)) ? (float) (y + top - baseY) : Float.NaN;
        }
        return Float.NaN;
    }

    /** Top of a block one can stand on (collision at most a full block high), within the block; NaN otherwise. */
    private static double standableTop(BlockGetter level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        if (shape.isEmpty()) return Double.NaN;
        double top = shape.max(Direction.Axis.Y);
        return top <= 1 + 1e-6 ? top : Double.NaN;
    }

    /** Headroom: no collision, or a block taller than a full one (fence, wall) that the zone shows around. */
    private static boolean clear(BlockGetter level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) > 1 + 1e-6;
    }
}
