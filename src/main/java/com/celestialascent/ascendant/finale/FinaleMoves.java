package com.celestialascent.ascendant.finale;

import com.celestialascent.boss.BossAttack;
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

    /** The game time the running move of this group started (its onStart): its attack tick j runs on runStart + 1 + j. */
    protected long runStart;

    /** A move of the group starts: its strikes' record afresh, a Shadow Echo charge taken if one is left, its start time. */
    protected void begin() {
        host.freshStrikes();
        host.finale().startRun(true);
        runStart = host.level().getGameTime();
    }

    /**
     * The life of a warning drawn now for a hit on attack tick {@code hit} of the running move: the ticks until that tick,
     * keyed to the move's own start ({@link #runStart}), so it stands, filled, on its hit's tick from any callback, as a
     * windup's warning does on its impact. From onStart it is FirstAscendant.untilHit(0, hit); from a later tick of the
     * move, that one counted from it. At least 1.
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
     * Moves him to {@code p}, the whole way in one move, with collision (a scripted move: never through a block, so a
     * block on the way stops him short of it). A path is followed by calling it each tick with the next point on it.
     */
    protected void toward(Vec3 p) {
        host.moveSelf(p.subtract(host.position()));
    }
}
