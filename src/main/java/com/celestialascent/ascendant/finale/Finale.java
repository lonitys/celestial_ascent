package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.ZoneGround;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The First Ascendant's ascended form (spec §2.3, §2.4; decisions C, D, F): what his stage 5 keeps and what it does on
 * each of his AI steps ({@link #step}). One for his whole life, made in his registerAttacks, which the framework's
 * constructor calls before his own fields are initialised: the constructor only stores the host and makes the flight,
 * and nothing here reads the host before his first AI step.
 * <p>A stage-5 knight outside the break's TRANSITION is the ascended form: his first AI step there sets it up
 * ({@link #ascend}: no gravity, the flight's centre fixed) and completes it ({@link #settle}: the giant's scale, the sky
 * free), so a knight loaded straight into stage 5 (a summon, the tests, the survey, the bench) is the flying giant at once.
 */
public final class Finale {
    private final FinaleHost host;
    private final FinaleMotion motion;
    /** Saved ({@code Ascended}): his ascended form was set up (the break began, or he came past it). */
    private boolean ascended;
    /**
     * Not saved: the setup applied to this entity since it was made or loaded (no gravity, the flight's centre), so a
     * reload applies it again on his first AI step.
     */
    private boolean applied;
    /** Saved ({@code SkyFree}): the sky is free of his binding (SkyBinding lets fliers go). */
    private boolean skyFree;
    /** The flight's centre, fixed as he ascends: the throne's C, else his home. */
    private BlockPos centre = BlockPos.ZERO;
    private boolean onThrone;

    public Finale(FinaleHost host) {
        this.host = host;
        this.motion = new FinaleMotion(host, this);
    }

    public boolean ascended() {
        return ascended;
    }

    public boolean skyFree() {
        return skyFree;
    }

    public FinaleMotion motion() {
        return motion;
    }

    /** The flight's centre: the throne's C when he ascended on one (its floor's top at C.y - 1), else his home. */
    public BlockPos centre() {
        return applied ? centre : liveCentre();
    }

    /** Whether he fights over a Zenith throne (its islands, its seams). */
    public boolean onThrone() {
        return applied ? onThrone : host.throne() != null;
    }

    private BlockPos liveCentre() {
        BlockPos c = host.throne();
        return c != null ? c : host.home();
    }

    /**
     * One of his AI steps in stage 5, after the framework's (scenes included); nothing before. The setup once per life,
     * the form completed outside the break's scene, then his flight ({@link FinaleMotion#tick}).
     */
    public void step(@Nullable LivingEntity target) {
        if (host.phase() < FirstAscendant.ASCENDED) return;
        if (!applied) ascend();
        if (!host.boss().inTransition()) settle();
        motion.tick(target);
    }

    /** His ascended form set up: no gravity, still, the flight's centre fixed. */
    private void ascend() {
        centre = liveCentre();
        onThrone = host.throne() != null;
        applied = true;
        ascended = true;
        host.boss().setNoGravity(true);
        host.setDeltaMovement(Vec3.ZERO);
        host.resetFallDistance();
        host.boss().getNavigation().stop();
    }

    /** His form complete: the giant's scale, the sky free. Idempotent: every AI step outside the break's scene. */
    private void settle() {
        if (host.formScale() < FirstAscendant.GIANT_SCALE) host.setFormScale(FirstAscendant.GIANT_SCALE);
        skyFree = true;
    }

    /**
     * The ground a stage-5 zone lies on under {@code p} (decision C: never his own height, never floor(position()), which
     * looks from his height in flight): on a throne the floor's height, C.y (every island's top is the floor's, and a
     * zone over a gap is drawn at that height); off a throne the ground under the point, looked for from just over it, 32
     * deep, else C.y.
     */
    public Vec3 finaleGround(Vec3 p) {
        BlockPos c = centre();
        if (onThrone()) return new Vec3(p.x, c.getY(), p.z);
        double y = ZoneGround.groundUnder(host.level(), p.x, p.z, p.y + 0.5, 32);
        return new Vec3(p.x, Double.isNaN(y) ? c.getY() : y, p.z);
    }

    /** {@code Ascended}, {@code SkyFree}. */
    public void save(CompoundTag tag) {
        tag.putBoolean("Ascended", ascended);
        tag.putBoolean("SkyFree", skyFree);
    }

    /** A load: what was saved; the setup is applied again on his next AI step in stage 5. */
    public void load(CompoundTag tag) {
        ascended = tag.getBoolean("Ascended");
        skyFree = tag.getBoolean("SkyFree");
        applied = false;
    }
}
