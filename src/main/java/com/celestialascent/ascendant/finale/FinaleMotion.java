package com.celestialascent.ascendant.finale;

import com.celestialascent.boss.CelestialBoss;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * His flight in his ascended form (decision F), by his velocity alone (FirstAscendant.travel moves him by it with
 * collision and keeps 0.91 of it, as FlyingBoss). Outside scenes, with no attack running and not staggered, he drifts to
 * his hover spot ({@link #hoverSpot}) facing his target; otherwise, and in scenes, he holds. A guard keeps him in his
 * bounds ({@link #guard}): each AI step, once a second in a scene (not while the break's lift moves him,
 * {@link Finale#lifting}), and once a second while no clear spot inside them was found.
 */
public final class FinaleMotion {
    /** His bounds: within 28 (flat) of the centre; his feet from its y + 2 to its y + 24. */
    public static final double FLIGHT_RADIUS = 28;
    public static final int FLIGHT_FLOOR = 2, FLIGHT_CEILING = 24;
    /** The zenith: the centre + (0, 20, 0), where the Last Ascension charges. */
    public static final int ZENITH_HEIGHT = 20;
    /** His hover: 5 above his target's floor (or above the target itself if it flies), 8 (flat) from it toward C. */
    public static final double HOVER_HEIGHT = 5, HOVER_OFFSET = 8;
    /** At most this far a tick toward his hover spot; holding, he keeps this share of his speed a tick. */
    public static final double DRIFT = 0.35, HOLD = 0.6;
    /** In a scene the guard looks once a second; after a search that found no clear spot, so does every AI step's. */
    public static final int SCENE_GUARD_EVERY = 20;

    private final FinaleHost host;
    private final Finale finale;
    /**
     * Not saved: the game time before which an AI step's guard does not search again, after a search found no clear spot
     * (a giant under a roof too low for him would otherwise test dozens of big boxes every step).
     */
    private long searchAgainAt;

    FinaleMotion(FinaleHost host, Finale finale) {
        this.host = host;
        this.finale = finale;
    }

    /** One AI step of his flight: the guard, then the drift or the hold. */
    public void tick(@Nullable LivingEntity target) {
        CelestialBoss b = host.boss();
        if (b.inScene()) {
            // In a scene the guard looks once a second, but not while the break's lift moves him: it starts on his floor,
            // below the guard's C.y + 2. He holds: the break's beats move him by moveSelf and teleports, never by his
            // velocity, so the hold never fights them.
            if (b.tickCount % SCENE_GUARD_EVERY == 0 && !finale.lifting()) guard();
            hold();
            return;
        }
        if (host.level().getGameTime() >= searchAgainAt) guard();
        if (b.isStaggered() || b.currentAttack() != null || target == null || !target.isAlive()) {
            hold();
            return;
        }
        Vec3 to = hoverSpot(target).subtract(host.position());
        double d = to.length();
        host.setDeltaMovement(d > DRIFT ? to.scale(DRIFT / d) : to);
        host.holdFacing(target.position());
    }

    /** Whether a target flies: it glides, or flies as a creative or set flier. */
    public static boolean aloft(LivingEntity t) {
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying);
    }

    /**
     * Where he hovers for {@code t}: {@link #HOVER_HEIGHT} over its floor ({@link Finale#finaleGround}; over the target
     * itself if it flies), {@link #HOVER_OFFSET} (flat) from it toward the centre (toward him for a target on the
     * centre's column), inside his bounds ({@link #clamp}).
     */
    public Vec3 hoverSpot(LivingEntity t) {
        Vec3 c = Vec3.atBottomCenterOf(finale.centre());
        Vec3 dir = new Vec3(c.x - t.getX(), 0, c.z - t.getZ());
        if (dir.lengthSqr() < 1) dir = new Vec3(host.getX() - t.getX(), 0, host.getZ() - t.getZ());
        dir = dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, -1) : dir.normalize();
        double base = aloft(t) ? t.getY() : finale.finaleGround(t.position()).y;
        return clamp(new Vec3(t.getX() + dir.x * HOVER_OFFSET, base + HOVER_HEIGHT, t.getZ() + dir.z * HOVER_OFFSET));
    }

    /** {@code p} brought inside his bounds: flat onto the 28 circle round the centre, its height between floor and ceiling. */
    public Vec3 clamp(Vec3 p) {
        BlockPos cb = finale.centre();
        double cx = cb.getX() + 0.5, cz = cb.getZ() + 0.5, dx = p.x - cx, dz = p.z - cz, d = Math.hypot(dx, dz);
        if (d > FLIGHT_RADIUS) {
            dx *= FLIGHT_RADIUS / d;
            dz *= FLIGHT_RADIUS / d;
        }
        double y = Math.max(cb.getY() + FLIGHT_FLOOR, Math.min(cb.getY() + FLIGHT_CEILING, p.y));
        return new Vec3(cx + dx, y, cz + dz);
    }

    public boolean inBounds(Vec3 p) {
        return clamp(p).distanceToSqr(p) < 1e-6;
    }

    /**
     * He is put back inside his bounds when he is out of them (decision D: he never falls in stage 5), never into a block:
     * the nearest spot inside, then a block at a time toward the centre's C.y + 3 (the whole walk, the rim at his ceiling
     * included), to the first spot where his body is clear (a gate's pillar at the rim), at rest, his fall forgotten.
     * Where no spot on the way is clear (a roof too low for him), he stays where he is, at rest, and an AI step's guard
     * searches again only after {@link #SCENE_GUARD_EVERY} ticks.
     */
    public void guard() {
        Vec3 at = host.position();
        if (inBounds(at)) return;
        Vec3 c = clamp(Vec3.atBottomCenterOf(finale.centre()).add(0, FLIGHT_FLOOR + 1, 0));
        AABB box = host.getBoundingBox();
        Vec3 to = clamp(at);
        for (int i = 0, n = (int) Math.ceil(to.distanceTo(c)) + 1; i <= n; i++) {
            if (host.level().noCollision(host.boss(), box.move(to.subtract(at)))) {
                host.teleportTo(to.x, to.y, to.z);
                rest();
                searchAgainAt = 0;
                return;
            }
            if (to.equals(c)) break;
            Vec3 in = c.subtract(to);
            to = in.length() <= 1 ? c : to.add(in.normalize());
        }
        rest(); // nowhere clear inside his bounds: he stays, at rest
        searchAgainAt = host.level().getGameTime() + SCENE_GUARD_EVERY;
    }

    private void rest() {
        host.setDeltaMovement(Vec3.ZERO);
        host.resetFallDistance();
    }

    private void hold() {
        host.setDeltaMovement(host.boss().getDeltaMovement().scale(HOLD));
    }
}
