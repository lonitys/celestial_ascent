package com.celestialascent.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Pushes that never throw anyone off solid ground into the void (the Stars sanctums float over it, the Ender Colossus
 * fights in The End), nor into lava, fire or onto a magma block (the Magma Titan's arena). A push is a velocity set on a
 * living thing; {@link #of} shortens it until it lands on safe ground.
 *
 * <p>Where a push lands ({@link #landing}) follows vanilla's flight (LivingEntity.travel): each tick the thing moves
 * by its velocity, then loses {@link #GRAVITY} of its vertical speed and keeps {@link #VERTICAL_DRAG} of it and
 * {@link #AIR_DRAG} of its horizontal speed. It lands where it comes back down to its launch height. One pushed off the
 * ground has ground friction on its first tick and lands nearer: the guess errs on the far side.
 */
public final class SafePush {
    private SafePush() {}

    /** Vanilla's gravity on a living thing, per tick. */
    public static final double GRAVITY = 0.08;
    /** Share of its vertical speed a living thing in the air keeps each tick. */
    public static final double VERTICAL_DRAG = 0.98;
    /** Share of its horizontal speed a living thing in the air keeps each tick. */
    public static final double AIR_DRAG = 0.91;
    /** Ticks of flight followed at most: one still higher than its launch then lands where it is. */
    public static final int FLIGHT_TICKS = 20;
    /** A push lands on ground if there is ground under its landing point at most this many blocks below its launch. */
    public static final int GROUND_DROP = 3;
    /** Shares of a push's horizontal part tried in turn, strongest first; the last is the smallest push there is. */
    private static final double[] SCALES = {1, 0.75, 0.5, 0.3, 0.15};

    /**
     * Where a push of {@code v} from {@code from} lands: the first tick it is back at its launch height (or lower),
     * without collisions, after at most {@link #FLIGHT_TICKS} ticks. Made for pushes with lift; one without lands after
     * a tick here, while it would slide along the ground.
     */
    public static Vec3 landing(Vec3 from, Vec3 v) {
        double x = from.x, y = from.y, z = from.z, vx = v.x, vy = v.y, vz = v.z;
        for (int t = 0; t < FLIGHT_TICKS; t++) {
            x += vx;
            y += vy;
            z += vz;
            if (y <= from.y) break;
            vy = (vy - GRAVITY) * VERTICAL_DRAG;
            vx *= AIR_DRAG;
            vz *= AIR_DRAG;
        }
        return new Vec3(x, y, z);
    }

    /**
     * Whether a push of {@code v} from {@code from} lands on safe ground. Going down the column under its {@link #landing}
     * from two blocks above the launch height, for at most {@link #GROUND_DROP} blocks below it, the first block that
     * matters decides: a block one can stand on (as {@link ZoneGround#groundY} finds it; also a step or a wall it runs
     * into) or water to fall into is safe; lava, fire or a magma block ({@link #burns}) is not, as the void is not. Not
     * over the void, nor off a high ledge, nor where the chunk is not loaded.
     */
    public static boolean landsOnGround(Level level, Vec3 from, Vec3 v) {
        Vec3 at = landing(from, v);
        int bx = Mth.floor(at.x), bz = Mth.floor(at.z), top = Mth.floor(from.y) + 2, depth = GROUND_DROP + 4;
        if (!level.hasChunk(SectionPos.blockToSectionCoord(bx), SectionPos.blockToSectionCoord(bz))) return false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, top, bz);
        for (int i = 0; i < depth; i++) {
            p.setY(top - i);
            if (burns(level, p)) return false;
            if (ZoneGround.standable(level, p) || level.getFluidState(p).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    /** Lava, fire (soul fire too) or a magma block: ground that burns whoever lands on it. */
    private static boolean burns(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.FIRE) || state.is(Blocks.MAGMA_BLOCK);
    }

    /**
     * {@code push} for {@code e}, made safe: unchanged if it lands on safe ground ({@link #landsOnGround}); else its
     * horizontal part shortened to the first share that does (3/4, 1/2, 0.3, 0.15); else none at all, so {@code e} only
     * hops. The lift is kept. Never pushes anyone off solid ground into the void, nor into lava, fire or onto magma.
     */
    public static Vec3 of(Entity e, Vec3 push) {
        Vec3 from = e.position();
        for (double s : SCALES) {
            Vec3 v = s == 1 ? push : new Vec3(push.x * s, push.y, push.z * s);
            if (landsOnGround(e.level(), from, v)) return v;
        }
        return new Vec3(0, push.y, 0);
    }
}
