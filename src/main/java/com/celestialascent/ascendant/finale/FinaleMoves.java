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

    /** A move of the group starts: its strikes' record afresh, and a Shadow Echo charge taken if one is left. */
    protected void begin() {
        host.freshStrikes();
        host.finale().startRun(true);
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
