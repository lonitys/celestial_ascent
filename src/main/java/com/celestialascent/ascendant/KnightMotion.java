package com.celestialascent.ascendant;

import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ZoneGround;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import static com.celestialascent.ascendant.FirstAscendant.VERDICT_DEPTH;
import static com.celestialascent.ascendant.FirstAscendant.VERDICT_HEIGHT;

/**
 * Where the First Ascendant's body can go: his walk, the height his body rests at, the leash he keeps for his own moves.
 * It only answers and moves him nowhere. His base kit asks it (the lunge's line, Crown Strike's steps, Verdict's
 * landing), and so do Blink Chain's points (the Ender realm).
 */
public final class KnightMotion {
    /** How far from home his own moves may take him: the leash ({@link CelestialBoss#HOME_LEASH}, 48) less LANE-GUIDE §8's 4. */
    static final double LEASH_SAFE = CelestialBoss.HOME_LEASH - 4;
    /**
     * His walk ({@link #walk}, the Storm Titan's dash walk, StormTitan.dashSlide): half a block a step, the ground under him
     * at most 2 lower (MAX_DROP) and a step (1.6, MAX_RISE) higher than at the step before, looked for this deep.
     */
    public static final double WALK_STEP = 0.5, MAX_DROP = 2.01, MAX_RISE = 1.61;
    static final int WALK_DEPTH = 6;

    private final FirstAscendant k;

    KnightMotion(FirstAscendant k) {
        this.k = k;
    }

    /** Whether he can walk {@code d} blocks from where he stands along the flat unit {@code dir} ({@link #walk}). */
    public boolean canWalk(Vec3 dir, double d) {
        return walk(k.position(), k.getY(), dir, d) >= d - 1e-6;
    }

    /**
     * Where his body comes to rest on the way to {@code t} (the flat spot, at the height of the ground there): on the
     * ground under it, or {@code reach} blocks towards it; where his body does not fit there ({@link #restAt}, from the
     * target's feet), half a block at a time back towards him, the first spot where it does, inside the leash and within
     * his leap's height ({@link FirstAscendant#VERDICT_HEIGHT}) of him. Null where none does. Verdict's landing, and Blink
     * Chain's first point (a target hugging a pillar's face still has its point beside it).
     */
    public @Nullable Vec3 restToward(LivingEntity t, double reach) {
        Vec3 dir = flat(k.position(), t.position());
        double dist = Math.min(Math.hypot(t.getX() - k.getX(), t.getZ() - k.getZ()), reach);
        for (double d = dist; d > WALK_STEP / 2; d -= WALK_STEP) {
            Vec3 p = k.position().add(dir.scale(d));
            if (!inLeash(p)) continue;
            double h = restAt(p, t.getY(), VERDICT_DEPTH);
            if (!Double.isNaN(h) && Math.abs(h - k.getY()) <= VERDICT_HEIGHT) return new Vec3(p.x, h, p.z);
        }
        return null;
    }

    /**
     * How far his body walks from {@code from} (standing at height {@code y}) along the flat unit {@code dir}, up to
     * {@code want} blocks: every half block and at {@code want}, each spot inside the leash (measured flat) with his body
     * resting there ({@link #restAt}) at most 2 lower and a step higher than at the spot before. The first spot that fails
     * ends the walk: a wall, a block his body would be in, a drop of more than 2, the rim, a hole. StormTitan.dashSlide's
     * walk, with his box resting on the highest ground under it, so stepping off the 1-block dais (or onto it) is a step.
     */
    public double walk(Vec3 from, double y, Vec3 dir, double want) {
        double len = 0;
        for (double d = Math.min(WALK_STEP, want); d > 1e-9; d = Math.min(d + WALK_STEP, want)) {
            Vec3 p = from.add(dir.scale(d));
            if (!inLeash(p)) break;
            double h = restAt(p, y, WALK_DEPTH);
            if (Double.isNaN(h) || h < y - MAX_DROP) break;
            y = h;
            len = d;
            if (d >= want - 1e-9) break;
        }
        return len;
    }

    /**
     * The height his body rests at with its centre on the flat point {@code p}: the highest ground
     * ({@link ZoneGround#groundY} looked for from {@code fromY}, {@code depth} deep) under his box's centre and corners that
     * is at most a step above {@code fromY}, as vanilla rests a body on the highest block under any part of it (at a
     * ledge's edge on the ledge, at a step's foot on the step). NaN where his centre has no ground in reach (the void, a
     * hole, the rim), where that ground is more than a step up (a wall), or where his box at that height is not clear.
     * The box is checked 1e-4 short at its foot and its head (touching faces never collide): clear of the ground he rests
     * on, and room under a ceiling exactly his 3 blocks up, as vanilla lets him stand there.
     */
    public double restAt(Vec3 p, double fromY, int depth) {
        double centre = groundAt(p.x, p.z, fromY, depth);
        if (Double.isNaN(centre) || centre > fromY + MAX_RISE) return Double.NaN;
        double h = centre, r = k.getBbWidth() / 2 - 1e-3;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                double g = groundAt(p.x + sx * r, p.z + sz * r, fromY, depth);
                if (!Double.isNaN(g) && g > h && g <= fromY + MAX_RISE) h = g;
            }
        }
        AABB box = k.getBoundingBox().move(p.x - k.getX(), h - k.getY(), p.z - k.getZ()).deflate(0, 1e-4, 0);
        return k.level().noCollision(k, box) ? h : Double.NaN;
    }

    private double groundAt(double x, double z, double fromY, int depth) {
        return ZoneGround.groundY(k.level(), Mth.floor(x), Mth.floor(z), fromY, depth);
    }

    /** Inside the leash he keeps for his own moves ({@link #LEASH_SAFE}), measured flat from home. */
    public boolean inLeash(Vec3 p) {
        Vec3 home = Vec3.atBottomCenterOf(k.home());
        return Math.hypot(p.x - home.x, p.z - home.z) <= LEASH_SAFE;
    }

    /** The flat unit direction from a to b (south when they stand on one spot). */
    public static Vec3 flat(Vec3 a, Vec3 b) {
        Vec3 d = new Vec3(b.x - a.x, 0, b.z - a.z);
        return d.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : d.normalize();
    }
}
