package com.celestialascent.ascendant.finale;

import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * One group of his ascended form's moves (decision G), registered with his attacks once ({@link #registerMoves}), each
 * allowed in stage 5 alone. As his realms, a group is made in his registerAttacks, before his own fields are
 * initialised: its constructor only stores the host, and it reads nothing of him until a move of it runs.
 */
public abstract class FinaleMoves {
    protected final FinaleHost host;

    protected FinaleMoves(FinaleHost host) {
        this.host = host;
    }

    /** Its moves, added to {@code attacks} in their order. */
    public abstract void registerMoves(List<BossAttack> attacks);

    /**
     * The game time of the running move's attack tick -1 ({@link #begin}): its attack tick j runs on runStart + 1 + j,
     * also for a chained link that skips its windup (its onStart comes on its impact tick, and runStart is counted back
     * from there).
     */
    protected long runStart;

    /**
     * A move of the group starts, from its onStart (every move of every group calls it there, Shadow Echo too, so
     * {@link #runStart} is never left from the move before): its strikes' record afresh, a Shadow Echo charge taken if
     * one is left, its start time counted back from {@code fromTick} (onStart's tick: 0, or the impact tick of a chained
     * link that skips its windup).
     */
    protected void begin(int fromTick) {
        begin(fromTick, true);
    }

    /** {@link #begin(int)}; {@code takesCharge} false for a move that never takes a Shadow Echo charge ({@link Finale#startRun}). */
    protected void begin(int fromTick, boolean takesCharge) {
        host.freshStrikes();
        host.finale().startRun(takesCharge);
        runStart = host.level().getGameTime() - fromTick;
    }

    /**
     * The life of a warning drawn now for a hit on attack tick {@code hit} of the running move: the ticks until that tick,
     * keyed to the move's own start ({@link #runStart}), so it stands, filled, on its hit's tick from any callback, as a
     * windup's warning does on its impact. From onStart it is FirstAscendant.untilHit(fromTick, hit); from a later tick
     * of the move, that one counted from it. At least 1.
     */
    protected int untilHitAt(int hit) {
        return (int) Math.max(1, runStart + 1 + hit - host.level().getGameTime());
    }

    /** Whether the running move leaves a shadow: it took a charge as it started ({@link Finale#startRun}). */
    protected boolean shadowed() {
        return host.finale().shadowedRun();
    }

    /** The ground a stage-5 zone lies on under {@code p} ({@link Finale#finaleGround}): never from his height in flight. */
    protected Vec3 ground(Vec3 p) {
        return host.finale().finaleGround(p);
    }

    /**
     * How far under its zone the column of a move that answers fliers reaches (the gale's, the giant grasp's slash, and
     * their shadows): on a throne down to the fall rescue's line, ZenithArena.RESCUE_BELOW under the floor (C.y, where
     * every stage-5 zone lies there), so a flier in the gaps under the islands, above that line, is struck as one over
     * them is; off a throne the zone's usual reach below, Telegraph.HEIGHT_RANGE: the ground there is solid, no island
     * over the void. Its zone is the same outline on the floor, drawn over the gaps too ({@link #column}): laid on the
     * islands' tops, which hide it from under them, and flat at the floor's height over every gap, so a flier in a seam's
     * gap or under an island's edge sees it from below.
     */
    protected double columnDepth() {
        return host.finale().onThrone() ? ZenithArena.RESCUE_BELOW : Telegraph.HEIGHT_RANGE;
    }

    /**
     * The zone of such a column as it is warned and struck: drawn over the gaps too (Telegraph.throughGaps) where its
     * column reaches deeper than the zone's usual reach ({@link #columnDepth}: on a throne), so the warning stands over
     * the gaps under which it strikes; off a throne, where the ground under it is solid, {@code zone} as it is. Its area
     * and hit test are the same either way, and its shadow, drawn from it, is drawn over the gaps as it is.
     */
    protected Telegraph column(Telegraph zone) {
        return columnDepth() > Telegraph.HEIGHT_RANGE ? zone.throughGaps() : zone;
    }

    /**
     * The least height over C of such a column's top on a throne: the edge's ceiling hold in his ascended form
     * (FinaleEdge.ASCENDED_CEILING_HOLD, C + 30) and 2 more, a flier's whole height held there. So while he hovers low
     * over a grounded target, a flier he does not target cannot perch over his crown out of the column's reach.
     */
    public static final int COLUMN_TOP = FinaleEdge.ASCENDED_CEILING_HOLD + 2;

    /**
     * How far over {@code zone}'s origin such a column reaches: {@code up} (to his head, or up his body), on a throne at
     * least to C + {@link #COLUMN_TOP}; off a throne {@code up} as it is.
     */
    protected double columnUp(Telegraph zone, double up) {
        return host.finale().onThrone() ? Math.max(up, host.finale().centre().getY() + COLUMN_TOP - zone.origin().y) : up;
    }

    /**
     * The island under {@code e} on a throne (ZenithArena.islandOf: the island whose disc lies nearest, so a flier's over
     * the gaps too), or -1 off one.
     */
    protected int islandOf(LivingEntity e) {
        return islandAt(e.position());
    }

    /** {@link #islandOf} for a point: the island whose disc lies nearest {@code p} on a throne, or -1 off one. */
    protected int islandAt(Vec3 p) {
        if (!host.finale().onThrone()) return -1;
        BlockPos c = host.finale().centre();
        return ZenithArena.islandOf(p.x - (c.getX() + 0.5), p.z - (c.getZ() + 0.5));
    }

    /** Island {@code k}'s centre on the throne's floor (C.y). */
    protected Vec3 islandFloor(int k) {
        return Vec3.atBottomCenterOf(host.finale().centre()).add(ZenithArena.islandCentre(k));
    }

    /**
     * Moves him to {@code p}, the whole way in one move, with collision (a scripted move: never through a block, so a
     * block on the way stops him short of it). A path is followed by calling it each tick with the next point on it.
     */
    protected void toward(Vec3 p) {
        host.moveSelf(p.subtract(host.position()));
    }
}
