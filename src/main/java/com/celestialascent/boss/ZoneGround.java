package com.celestialascent.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The ground under a warning zone, one height per block column: what the client draws a big zone on (a carpet laid
 * flat on every column, see client/WarningZoneRenderer). One grid per zone, covering the zone's turned bounding box,
 * sampled all at once on the client and again every few ticks, so arena edits are followed.
 *
 * <p>Which surface a column gets ({@link #surface}): the exposed top closest to the zone's height. It looks down
 * from the zone's height (at most {@link Telegraph#HEIGHT_RANGE} blocks) and climbs only through solid blocks, at
 * most {@value #MAX_STEP} (a step up). A surface needs two blocks of headroom, so roofs and canopies above the zone
 * never take it, and blocks taller than a full block (fences, walls) are passed through, so the zone lies on the
 * ground around them. The height is what one sees ({@link #standingHeight}): the drawn top of the block, and a thin
 * cover lying on it without collision (one snow layer, petals) lifts it further, so nothing hides the zone.
 */
public final class ZoneGround {
    /** Highest step a zone climbs onto, in blocks. */
    public static final int MAX_STEP = 2;
    /** Covers without collision this thin or thinner (one snow layer: 2 px) lie on the ground; zones go on top of them. */
    public static final double MAX_COVER = 3 / 16.0;
    /** Most a small zone is lifted onto what lies on its origin's column ({@link #originLift}): two snow layers. */
    public static final double MAX_ORIGIN_LIFT = 0.25;
    /** Columns sampled around the outline: the rim's dark edge reaches past it, and risers look at the next column. */
    private static final int MARGIN = 2;

    private final int minX, minZ, sizeX, sizeZ;
    private final double baseY;
    private final float[] tops;
    private boolean flat;
    private int sampledAge;

    /** A grid covering a zone's outline (its turned bounding box) and a margin; bounded whatever the input. */
    public ZoneGround(Telegraph t) {
        double[] b = t.bounds();
        double ox = t.origin().x, oz = t.origin().z, cap = Telegraph.MAX_REACH;
        boolean ok = t.isFinite() && Double.isFinite(b[0]) && Double.isFinite(b[1]) && Double.isFinite(b[2]) && Double.isFinite(b[3]);
        minX = ok ? Mth.floor(Math.max(b[0], ox - cap)) - MARGIN : 0;
        minZ = ok ? Mth.floor(Math.max(b[1], oz - cap)) - MARGIN : 0;
        sizeX = ok ? Mth.floor(Math.min(b[2], ox + cap)) + MARGIN - minX + 1 : 1;
        sizeZ = ok ? Mth.floor(Math.min(b[3], oz + cap)) + MARGIN - minZ + 1 : 1;
        baseY = ok ? t.origin().y : 0;
        tops = new float[sizeX * sizeZ];
    }

    /**
     * Samples every column now (zone age {@code age}). A zone with no surface under any of its columns lies in the open
     * air (a flying boss's zone at a flier's height): it is drawn flat at its own height, as a small zone always is, so
     * the flier sees what hits it (laid as a carpet it would draw nothing).
     */
    public void sample(BlockGetter level, int age) {
        boolean allBase = true, anySurface = false;
        for (int iz = 0; iz < sizeZ; iz++) {
            for (int ix = 0; ix < sizeX; ix++) {
                float h = surface(level, minX + ix, minZ + iz, baseY);
                tops[iz * sizeX + ix] = h;
                if (h != 0) allBase = false;
                if (!Float.isNaN(h)) anySurface = true;
            }
        }
        flat = allBase || !anySurface;
        sampledAge = age;
    }

    /** Every column lies at the zone's own height, or none has a surface (the open air): the zone is drawn flat, uncut. */
    public boolean isFlat() {
        return flat;
    }

    public int sampledAge() {
        return sampledAge;
    }

    /** Columns in the grid (for measuring). */
    public int columns() {
        return tops.length;
    }

    /** Height of a column's surface relative to the zone, or NaN where nothing is drawn (wall, deep pit, off the grid). */
    public float top(int bx, int bz) {
        int ix = bx - minX, iz = bz - minZ;
        if (ix < 0 || iz < 0 || ix >= sizeX || iz >= sizeZ) return Float.NaN;
        return tops[iz * sizeX + ix];
    }

    /**
     * The surface a zone at height {@code baseY} lies on in a block column, relative to {@code baseY}, or NaN if it
     * has none within reach: a wall or pillar of three or more blocks, a pit deeper than {@link Telegraph#HEIGHT_RANGE},
     * a ledge without two blocks of headroom.
     */
    public static float surface(BlockGetter level, int bx, int bz, double baseY) {
        int y0 = Mth.floor(baseY + 1e-3); // the block the zone's surface lies in (air above the ground, or a slab)
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, y0, bz);
        // A step up: climb through solid blocks only, at most MAX_STEP of them; a solid block at the zone's own height
        // that cannot be climbed is a wall or pillar.
        boolean blocked = false;
        for (int y = y0; y < y0 + MAX_STEP; y++) {
            if (!standable(level, p.setY(y))) break;
            blocked = true;
            if (clear(level, p.setY(y + 1)) && clear(level, p.setY(y + 2))) return (float) (standingHeight(level, p.setY(y)) - baseY);
        }
        if (blocked) return Float.NaN;
        // Otherwise down: the first solid block below, if it has headroom.
        int bottom = Mth.floor(baseY - Telegraph.HEIGHT_RANGE) - 1; // the block whose top is HEIGHT_RANGE down
        for (int y = y0 - 1; y >= bottom; y--) {
            if (!standable(level, p.setY(y))) continue; // air, a thin cover, or a fence or wall passed through
            double top = standingHeight(level, p);
            if (top < baseY - Telegraph.HEIGHT_RANGE - 1e-3) return Float.NaN;
            return clear(level, p.setY(y + 1)) && clear(level, p.setY(y + 2)) ? (float) (top - baseY) : Float.NaN;
        }
        return Float.NaN;
    }

    /**
     * Where to put something on the ground at a column, scanning down from {@code fromY + 3} for at most
     * {@code depth} blocks: the {@link #standingHeight} of the first block one can stand on. NaN if there is none,
     * so new code can tell "no ground" apart (CelestialBoss#ground keeps its old fallback instead).
     */
    public static double groundY(BlockGetter level, int bx, int bz, double fromY, int depth) {
        int start = Mth.floor(fromY + 3) - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, start, bz);
        for (int i = 0; i < depth; i++) {
            if (standable(level, p.setY(start - i))) return standingHeight(level, p);
        }
        return Double.NaN;
    }

    /**
     * The ground under a creature, for a zone a boss puts under it (or right by it, at its feet's height): under the
     * point {@code x, z}, looked for from the feet height {@code feetY} down, at most {@code depth} blocks. The first block
     * one can stand on at that point, at its standing height there ({@link #standingHeightAt}), if it has room over it (no
     * block colliding at that point right above it); else NaN, as over the void. From the feet, never from above them: a
     * player in a low hut gets its zone on the hut's floor, where it stands, not on the roof over it ({@link #groundY}
     * starts 2 blocks over the height it is given). With room over it: a column inside a wall or a pillar at the feet's
     * height is no ground, and the look goes no deeper.
     *
     * <p>Judged at the point, not by whole blocks: only collision boxes that hold the point (seen from above) count. A
     * door (open or closed), a ladder or an open trapdoor collides only along one side of its block, the full block high,
     * so a player standing in one has the floor under it and room over that, not a "wall" at its feet (or, in the open
     * trapdoor, its zone at head height); a side slab or a door's edge beside the point never blocks, a wall or a pillar
     * at the point still does. Slabs, carpets and snow lie as {@link #standingHeight} has them. (The Sun Herald's rule,
     * moved here in phase 3 for every boss.)
     */
    public static double groundUnder(BlockGetter level, double x, double z, double feetY, int depth) {
        int bx = Mth.floor(x), bz = Mth.floor(z), start = Mth.floor(feetY + 1e-3);
        double fx = x - bx, fz = z - bz;
        BlockPos.MutableBlockPos ground = new BlockPos.MutableBlockPos(bx, start, bz);
        for (int i = 0; i < depth; i++) {
            ground.setY(start - i);
            double top = topAt(level.getBlockState(ground).getCollisionShape(level, ground), fx, fz);
            if (top <= 0 || top > 1 + 1e-6) continue; // nothing at the point (air, a plant, a thin cover, a door's side beside it), a fence: further down
            BlockPos above = ground.above();
            double over = topAt(level.getBlockState(above).getCollisionShape(level, above), fx, fz);
            if (over > 0 && over <= 1 + 1e-6) return Double.NaN; // inside a wall or a pillar
            return standingHeightAt(level, ground.immutable(), fx, fz);
        }
        return Double.NaN;
    }

    /**
     * {@link #standingHeight} at a point {@code fx, fz} (0 to 1) of the block's column: the top one sees on the block at
     * that point (its collision, or its drawn top where that is higher: snow layers), lifted to the top of a thin cover
     * lying on it without collision (one snow layer, a carpet of petals).
     */
    public static double standingHeightAt(BlockGetter level, BlockPos pos, double fx, double fz) {
        BlockState state = level.getBlockState(pos);
        double top = Math.max(topAt(state.getCollisionShape(level, pos), fx, fz), Math.min(1, topAt(state.getShape(level, pos), fx, fz)));
        double h = pos.getY() + top;
        BlockPos above = pos.above();
        BlockState cover = level.getBlockState(above);
        if (cover.getCollisionShape(level, above).isEmpty()) {
            double c = topAt(cover.getShape(level, above), fx, fz);
            if (c > 0 && c <= MAX_COVER + 1e-6) h = Math.max(h, above.getY() + c);
        }
        return h;
    }

    /**
     * The top of the boxes of {@code shape} that hold the point {@code fx, fz} of the block's column (0 to 1, seen from
     * above; edges count), or 0 where none does.
     */
    public static double topAt(VoxelShape shape, double fx, double fz) {
        double top = 0;
        for (net.minecraft.world.phys.AABB box : shape.toAabbs()) {
            if (fx >= box.minX - 1e-6 && fx <= box.maxX + 1e-6 && fz >= box.minZ - 1e-6 && fz <= box.maxZ + 1e-6) top = Math.max(top, box.maxY);
        }
        return top;
    }

    /**
     * The height one sees on top of a block one can stand on: its drawn top (two-layer snow is drawn higher than it
     * collides, soul sand too), lifted to the top of a thin cover lying on it without collision (one snow layer).
     */
    public static double standingHeight(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        double top = state.getCollisionShape(level, pos).max(Direction.Axis.Y);
        VoxelShape drawn = state.getShape(level, pos);
        if (!drawn.isEmpty()) top = Math.max(top, Math.min(1, drawn.max(Direction.Axis.Y)));
        double h = pos.getY() + top;
        BlockPos above = pos.above();
        BlockState cover = level.getBlockState(above);
        if (cover.getCollisionShape(level, above).isEmpty()) {
            VoxelShape coverShape = cover.getShape(level, above);
            if (!coverShape.isEmpty() && coverShape.max(Direction.Axis.Y) <= MAX_COVER + 1e-6) {
                h = Math.max(h, above.getY() + coverShape.max(Direction.Axis.Y));
            }
        }
        return h;
    }

    /**
     * How far a small zone drawn flat at {@code originY} must be lifted to show on top of what lies on its origin's
     * column: one or two snow layers or a carpet when the origin is the ground's top under them. Between 0 and
     * {@value #MAX_ORIGIN_LIFT}; 0 for anything else (an origin already on top, a slab, a step).
     */
    public static float originLift(BlockGetter level, int bx, int bz, double originY) {
        int y0 = Mth.floor(originY + 1e-3);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, y0, bz);
        if (!standable(level, p) && !standable(level, p.setY(y0 - 1))) return 0;
        double lift = standingHeight(level, p) - originY;
        return lift > 1e-4 && lift <= MAX_ORIGIN_LIFT + 1e-4 ? (float) lift : 0;
    }

    /** A block one can stand on: it collides, at most a full block high (also SafePush's ground). */
    static boolean standable(BlockGetter level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) <= 1 + 1e-6;
    }

    /** Headroom: no collision, or a block taller than a full one (fence, wall) that the zone shows around. */
    private static boolean clear(BlockGetter level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) > 1 + 1e-6;
    }
}
