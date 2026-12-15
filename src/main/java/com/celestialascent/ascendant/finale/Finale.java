package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ZoneGround;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The First Ascendant's ascended form (spec §2.3, §2.4; decisions C, D, F): what his stage 5 keeps and what it does on
 * each of his AI steps ({@link #step}). One for his whole life, made in his registerAttacks, which the framework's
 * constructor calls before his own fields are initialised: the constructor only stores the host and makes the flight,
 * and nothing here reads the host before his first AI step.
 * <p>A stage-5 knight outside the break's TRANSITION is the ascended form: his first AI step there sets it up
 * ({@link #ascend}: no gravity, the flight's centre fixed) and completes it ({@link #settle}: the giant's scale, a
 * throne's islands, the sky free), so a knight loaded straight into stage 5 (a summon, the tests, the survey, the bench)
 * is the flying giant over the islands at once. In the break's TRANSITION the same state is built beat by beat
 * ({@link #breakTick}), keyed to the scene's start.
 */
public final class Finale {
    private final FinaleHost host;
    private final FinaleMotion motion;
    private final SeamBreak seams;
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

    /**
     * The break's beats (spec §2.3; decision D), in ticks from its scene's start at the cinematic 140: the lift to 36, his
     * plates bursting from 10 to 40, his growth from 40 to 100, the sky free at 100. A plain scene scales each
     * ({@link #beat}).
     */
    public static final int LIFT_END = 36, PLATES_FROM = 10, PLATES_TO = 40, GROW_FROM = 40, GROW_TO = 100, SKY_FREE = 100;
    /** The lift: this far above his spot ({@link #liftTarget}), or this far above the centre; a seam within SEAM_NEAR counts. */
    public static final double LIFT = 2, LIFT_HIGH = 3;
    public static final int SEAM_NEAR = 3;
    /**
     * The soft edge's push back toward C (blocks a tick): the outward part of a flier's speed past the edge becomes at least
     * this much inward, each tick out there ({@link #edgeTick}).
     */
    public static final double EDGE_PUSH = 0.8;
    /** The ticks between two edge lines ("The Zenith ends here") to one player. */
    public static final int EDGE_GAP = 40;
    /**
     * The edge's hold (flat from C): a flier past it is put back onto it on their own radial line, by the server, whatever
     * their client's speed (a rocket's boost outruns the push), well inside the box's 46 where the run drops a player.
     */
    public static final double EDGE_HOLD = 42;
    /** The ceiling's hold: a flier higher than C + this (6 under the box's top, ZenithArena.TOP) is put back down onto it. */
    public static final int CEILING_HOLD = ZenithArena.TOP - 6;
    /** How far past a hold a flier may be before it moves them: what a hold leaves of rounding never holds them again. */
    static final double HOLD_SLACK = 1e-4;
    /** The last edge line each player was told (not saved: a line again after a reload at worst). */
    private final Map<UUID, Long> edgeTold = new HashMap<>();
    /** The plates' shards: every this many ticks. */
    static final int SHARDS_EVERY = 5;

    /** The lift's start and goal, fixed as the break begins (not saved: a reloaded break does not lift). */
    private Vec3 liftFrom = Vec3.ZERO, liftGoal = Vec3.ZERO;
    /**
     * Not saved (afresh at a load, as {@link #applied}): this life has seen the break's start (or found it resumed), has
     * finished what a resume left, and has checked that his grown body fits where the lift left him.
     */
    private boolean breakSeen, breakDone, fitChecked;
    /** Shadow Echo's charges left (saved: {@code ShadowCharges}): each of his next stage-5 attacks takes one as it starts. */
    private int shadowCharges;
    /** Whether the running attack took a charge (not saved: an attack in flight ends at a reload). */
    private boolean shadowedRun;

    public Finale(FinaleHost host) {
        this.host = host;
        this.motion = new FinaleMotion(host, this);
        this.seams = new SeamBreak(host, this);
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

    public int shadowCharges() {
        return shadowCharges;
    }

    /** Shadow Echo: {@code n} charges (spec §2.4: his next three attacks each leave a shadow). */
    public void chargeShadows(int n) {
        shadowCharges = n;
    }

    /**
     * A stage-5 attack starts (every one but Shadow Echo and the ultimate): it takes a charge when one is left, and then
     * deals its shadowed numbers and leaves its shadow ({@link #shadowedRun}).
     */
    public void startRun(boolean takesCharge) {
        shadowedRun = takesCharge && shadowCharges > 0;
        if (shadowedRun) shadowCharges--;
    }

    public boolean shadowedRun() {
        return shadowedRun;
    }

    /** The seams' break on a throne. */
    public SeamBreak seams() {
        return seams;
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
     * One of his AI steps in stage 5, after the framework's (scenes included); nothing before. The setup once per life;
     * in the break's scene its beats ({@link #breakTick}), else the form completed ({@link #settle}); then his flight
     * ({@link FinaleMotion#tick}: the guard alone in a scene). The soft edge runs on each of his ticks instead
     * ({@link #edgeTick}), his DEATH scene included.
     */
    public void step(@Nullable LivingEntity target) {
        if (host.phase() < FirstAscendant.ASCENDED) return;
        if (!applied) ascend();
        if (host.boss().inTransition()) breakTick();
        else settle();
        motion.tick(target);
    }

    /**
     * The soft edge of his aerial arena (decision E), on each of his server ticks once his sky is free on a throne: after
     * his AI step, and through his DEATH scene too, where no AI step runs while the run's drop rule goes on
     * (FirstAscendant.tick). Each player of the arena flying or gliding ({@link FinaleMotion#aloft}) more than
     * ZenithArena.SOFT_EDGE (flat) from C is pushed back on every tick out there: the outward part of their speed becomes
     * {@link #EDGE_PUSH} inward, its tangential and vertical parts kept. Past {@link #EDGE_HOLD} they are held: put back
     * onto that circle on their own radial line, their height, look and gliding kept, by a teleport the server keeps until
     * their client takes it, so neither a rocket's boost nor their latency carries them to the box's 46, where the run
     * drops a player (its step comes at the server tick's end, after his). Above C + {@link #CEILING_HOLD} the same: held
     * there, the upward part of their speed a push down. Each is told "The Zenith ends here" at most once every
     * {@link #EDGE_GAP} ticks. Spectators, players outside the box ({@link #playersInArena}) and players on the ground (not
     * aloft: on no island out there, the fall rescue has them) are left alone. hurtMarked sends the new speed to the
     * player's client after a hold's position.
     */
    public void edgeTick() {
        if (host.phase() < FirstAscendant.ASCENDED || !skyFree || !onThrone() || !(host.level() instanceof ServerLevel sl)) return;
        BlockPos c = centre();
        double cx = c.getX() + 0.5, cz = c.getZ() + 0.5, ceiling = c.getY() + CEILING_HOLD;
        long now = sl.getGameTime();
        Component line = null;
        for (Player p : playersInArena()) {
            if (!FinaleMotion.aloft(p)) continue;
            double dx = p.getX() - cx, dz = p.getZ() - cz, d = Math.hypot(dx, dz);
            boolean out = d > ZenithArena.SOFT_EDGE, high = p.getY() > ceiling;
            if (!out && !high) continue;
            Vec3 v = p.getDeltaMovement();
            double x = p.getX(), y = p.getY(), z = p.getZ();
            if (out) {
                double ux = dx / d, uz = dz / d, radial = v.x * ux + v.z * uz, by = Math.min(radial, -EDGE_PUSH) - radial;
                v = v.add(ux * by, 0, uz * by);
                if (d > EDGE_HOLD + HOLD_SLACK) {
                    x = cx + ux * EDGE_HOLD;
                    z = cz + uz * EDGE_HOLD;
                }
            }
            if (high) {
                v = new Vec3(v.x, Math.min(v.y, -EDGE_PUSH), v.z);
                y = ceiling;
            }
            if ((x != p.getX() || y != p.getY() || z != p.getZ()) && p instanceof ServerPlayer sp) hold(sp, x, y, z);
            p.setDeltaMovement(v);
            p.hurtMarked = true;
            Long last = edgeTold.get(p.getUUID());
            if (last != null && now - last < EDGE_GAP && now >= last) continue;
            edgeTold.put(p.getUUID(), now);
            if (line == null) line = Component.translatable("message.celestialascent.zenith.edge").withColor(CelestialBoss.accentColor("first_ascendant"));
            p.displayClientMessage(line, true);
        }
    }

    /**
     * A flier held at the edge: moved to (x, y, z) on the server and on their client, their look as their client has it
     * (the rotation relative, by nothing). The server takes no move of theirs until their client confirms the teleport.
     * The client's speed is reset by the teleport; the speed the edge set reaches it after (hurtMarked).
     */
    private static void hold(ServerPlayer sp, double x, double y, double z) {
        sp.connection.teleport(x, y, z, sp.getYRot(), sp.getXRot(), EnumSet.of(RelativeMovement.Y_ROT, RelativeMovement.X_ROT));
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

    /**
     * His form complete: the giant's scale (where his grown body fits: {@link #clearForGrowth} first, so a knight loaded
     * or summoned into stage 5 under a roof never grows into it), the islands (a throne's seams gone, the players on them
     * moved to the nearest island edge first, as the break's tick 68 moves them), the sky free. Idempotent: every AI step
     * outside the break's scene.
     */
    private void settle() {
        if (host.formScale() < FirstAscendant.GIANT_SCALE) {
            clearForGrowth();
            host.setFormScale(FirstAscendant.GIANT_SCALE);
        }
        if (!seams.settled()) {
            seams.movePlayersOnce();
            seams.breakAll();
        }
        skyFree = true;
    }

    /** Cinematic beat {@code tick} in a scene of {@code length} ticks: tick x length / 140, rounded (plain 60: x 3 / 7). */
    public static int beat(int tick, int length) {
        return Math.round(tick * length / (float) FirstAscendant.BREAK_TICKS);
    }

    /**
     * One step of the break's scene, at tick t from its start ({@link CelestialBoss#sceneStart}, which a load resumes).
     * Its first step this life fixes the lift (t 0), or, finding the scene resumed (a reload), finishes at once what was
     * left ({@link #finishBreak}) and does nothing more. Then each beat on its tick, each once: the lift, the plates, on a
     * throne the players on seams moved and the seams broken ({@link SeamBreak#breakTick}), the growth (a body that would
     * not fit where the lift left him, or that the lift left outside his flight's bounds, goes to open sky over the centre
     * first: {@link #openSky}), the sky free.
     */
    private void breakTick() {
        CelestialBoss b = host.boss();
        int length = b.sceneLength();
        long t = b.level().getGameTime() - b.sceneStart();
        if (!breakSeen) {
            breakSeen = true;
            if (t > 0) {
                finishBreak();
                return;
            }
            liftFrom = host.position();
            liftGoal = liftTarget();
        }
        if (breakDone) return;
        host.setDeltaMovement(Vec3.ZERO);
        int liftEnd = beat(LIFT_END, length), growFrom = beat(GROW_FROM, length), growTo = beat(GROW_TO, length);
        if (t <= liftEnd) {
            double f = smooth(liftEnd <= 0 ? 1 : (double) t / liftEnd);
            host.moveSelf(liftFrom.lerp(liftGoal, f).subtract(host.position()));
        }
        if (t == beat(PLATES_FROM, length)) host.playSound(SoundEvents.ANVIL_BREAK, 2f, 0.6f); // the plates crack
        if (t >= beat(PLATES_FROM, length) && t <= beat(PLATES_TO, length) && (t - beat(PLATES_FROM, length)) % SHARDS_EVERY == 0) shards();
        seams.breakTick(t, length);
        if (t >= growFrom && !fitChecked) { // once, also if his AI step skipped the growth's first tick
            fitChecked = true;
            clearForGrowth();
        }
        if (t >= growFrom) {
            double f = growTo <= growFrom ? 1 : Mth.clamp((double) (t - growFrom) / (growTo - growFrom), 0, 1);
            host.setFormScale((float) (1 + (FirstAscendant.GIANT_SCALE - 1) * smooth(f)));
        }
        if (t >= beat(SKY_FREE, length)) freeTheSky();
    }

    /**
     * A break found resumed (a reload: only a knight outside a run): what was left of it at once, where he is (no lift;
     * to open sky over the centre first if his grown body would not fit there): the giant's scale, on a throne the players
     * on seams moved and every seam left broken, the sky free. The rest of the scene plays out.
     */
    private void finishBreak() {
        breakDone = true;
        fitChecked = true;
        clearForGrowth();
        host.setFormScale(FirstAscendant.GIANT_SCALE);
        seams.movePlayersOnce(); // the players on seams first, as the scene's tick 68 would have
        seams.breakAll();
        freeTheSky();
    }

    /**
     * Before he grows: where his grown body would not fit, or outside his flight's bounds (where his guard would move him
     * later, his box checked at its size then), he goes to the nearest spot inside his bounds ({@link FinaleMotion#clamp})
     * if his grown body fits there (he rises in place), else to open sky over the centre ({@link #openSky}). His box grows
     * about its feet, so every size on the way lies inside the grown one, and he holds still through the rest of the scene.
     */
    private void clearForGrowth() {
        Vec3 at = host.position();
        if (grownFits(at) && motion.inBounds(at)) return;
        Vec3 in = motion.clamp(at);
        Vec3 to = grownFits(in) ? in : openSky();
        host.teleportTo(to.x, to.y, to.z);
        host.setDeltaMovement(Vec3.ZERO);
    }

    /** smoothstep: eased in and out, 0 to 1. */
    static double smooth(double f) {
        double x = Mth.clamp(f, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /**
     * The sky free (once): {@link #skyFree}, his roar, and on a throne the line "The sky is free" on the action bar of every
     * player in the arena's box. Off a throne nothing was bound, so no line tells it.
     */
    private void freeTheSky() {
        if (skyFree) return;
        skyFree = true;
        if (onThrone()) {
            Component line = Component.translatable("message.celestialascent.zenith.sky_free").withColor(CelestialBoss.accentColor("first_ascendant"));
            for (Player p : playersInArena()) p.displayClientMessage(line, true);
        }
        host.playSound(SoundEvents.ENDER_DRAGON_GROWL, 3f, 0.8f);
    }

    /** The players of his arena: in the throne's box, alive, not spectating; off a throne those near him (48). */
    List<Player> playersInArena() {
        if (!onThrone()) return host.playersNear(48);
        BlockPos c = centre();
        return host.level().getEntitiesOfClass(Player.class, ZenithArena.box(c),
                p -> p.isAlive() && !p.isSpectator() && ZenithArena.inside(c, p.position()));
    }

    /** His plates burst: gold shards flung from his shoulders and hips (never on his face or chest). */
    private void shards() {
        double r = host.boss().getBbWidth() / 2 + 0.6, hgt = host.boss().getBbHeight();
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * 2 * k / 8;
            Vec3 at = host.position().add(Math.cos(a) * r, hgt * (k % 2 == 0 ? 0.42 : 0.72), Math.sin(a) * r);
            host.dust(at, FirstAscendant.GOLD, 3, 0.25);
            host.particles(ParticleTypes.CRIT, at, 2, 0.2);
        }
    }

    /**
     * Where the break lifts him before he grows (decision D; BALANCE B3b decision 5): {@link #LIFT} above his spot where
     * his grown body fits there, inside his flight's bounds, and, on a throne, no seam lies under him or within
     * {@link #SEAM_NEAR}; else open sky over the centre ({@link #openSky}: {@link #LIFT_HIGH} above it over the central
     * island, or over his home).
     */
    public Vec3 liftTarget() {
        Vec3 at = host.position();
        if (onThrone() && nearSeam(at)) return openSky();
        Vec3 up = at.add(0, LIFT, 0);
        return grownFits(up) && motion.inBounds(up) ? up : openSky();
    }

    /**
     * Open sky for his grown body over the centre: {@link #LIFT_HIGH} above it (on a throne the central island's open sky,
     * which nothing of the template reaches); where something stands there (off a throne: a roof over his home), the lowest
     * spot above it up to his flight's ceiling where his grown body fits; {@link #LIFT_HIGH} above it if none does.
     */
    public Vec3 openSky() {
        BlockPos c = centre();
        Vec3 high = Vec3.atBottomCenterOf(c).add(0, LIFT_HIGH, 0);
        for (Vec3 at = high; at.y <= c.getY() + FinaleMotion.FLIGHT_CEILING; at = at.add(0, 1, 0)) {
            if (grownFits(at)) return at;
        }
        return high;
    }

    /** The lift's goal fixed as the break began (tests). */
    public Vec3 liftGoal() {
        return liftGoal;
    }

    /**
     * Whether the break's lift moves him now (a fresh break's first LIFT_END ticks): his flight's guard waits for it, or it
     * would put him up on his floor (C.y + 2) and the lift's next step would pull him back down onto its path.
     */
    boolean lifting() {
        CelestialBoss b = host.boss();
        return b.inTransition() && breakSeen && !breakDone
                && b.level().getGameTime() - b.sceneStart() <= beat(LIFT_END, b.sceneLength());
    }

    /** Whether a seam (or the disc's rim) lies under {@code at} or within {@link #SEAM_NEAR} (flat) of its column. */
    private boolean nearSeam(Vec3 at) {
        BlockPos c = centre();
        int x = Mth.floor(at.x) - c.getX(), z = Mth.floor(at.z) - c.getZ();
        for (int dx = -SEAM_NEAR; dx <= SEAM_NEAR; dx++) {
            for (int dz = -SEAM_NEAR; dz <= SEAM_NEAR; dz++) {
                if (dx * dx + dz * dz > SEAM_NEAR * SEAM_NEAR) continue;
                int i = ZenithArena.island(x + dx, z + dz);
                if (i == ZenithArena.SEAM || i == ZenithArena.OUTSIDE) return true;
            }
        }
        return false;
    }

    /** Whether his body at the giant's size fits with its feet at {@code feet} (vanilla nudges nothing that large out of blocks). */
    public boolean grownFits(Vec3 feet) {
        EntityDimensions d = host.boss().getType().getDimensions().scale(FirstAscendant.GIANT_SCALE);
        return host.level().noCollision(host.boss(), d.makeBoundingBox(feet));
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

    /** {@code Ascended}, {@code SkyFree}, {@code SeamsBroken}, {@code ShadowCharges}. */
    public void save(CompoundTag tag) {
        tag.putBoolean("Ascended", ascended);
        tag.putBoolean("SkyFree", skyFree);
        tag.putBoolean("SeamsBroken", seams.settled());
        tag.putInt("ShadowCharges", shadowCharges);
    }

    /**
     * A load: what was saved; the setup is applied again on his next AI step in stage 5, and a break's scene resumed by the
     * load finishes what was left at once ({@link #finishBreak}).
     */
    public void load(CompoundTag tag) {
        ascended = tag.getBoolean("Ascended");
        skyFree = tag.getBoolean("SkyFree");
        seams.load(tag.getBoolean("SeamsBroken"));
        shadowCharges = tag.getInt("ShadowCharges");
        shadowedRun = false;
        applied = false;
        breakSeen = breakDone = fitChecked = false;
    }
}
