package com.celestialascent.empire;

import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * What the Empire lane's three bosses' real effects (Fx 2.0, stage c: the Sentinel Construct, the Ender Colossus, the Void
 * Sovereign) share: a running attack's effects and how they end, instant beams, hits read from a drawn beam, beams of void,
 * rifts, and projectiles drawn as a glowing body with a trail (a mortar shell, a meteor).
 */
public final class EmpireFx {
    private EmpireFx() {}

    /**
     * Ticks an instant beam is started in the past: past its shoot-out ({@code Fx2Hits.beamExtend}, at most 6), so it
     * stands at its full reach and width from its first tick. (Take {@code Fx2Hits.beamExtend} once it is public.)
     */
    public static final int INSTANT = 6;

    /**
     * A running attack's effects: started through it, they all stop at once when the attack is cut short (a stagger, a
     * scene, its target lost: {@link #drop}), while a finished attack's run out on their own.
     */
    public static final class Run {
        private final CelestialBoss boss;
        private final List<Fx2.Handle> fx = new ArrayList<>();

        public Run(CelestialBoss boss) {
            this.boss = boss;
        }

        /** Starts an effect of the running attack. */
        public Fx2.Handle start(Fx2.Spec spec) {
            return add(boss.fx(spec));
        }

        /**
         * Starts a beam of the running attack as an instant one: {@link #INSTANT} ticks in the past, so it stands at its
         * full reach and width from its first tick (a laser, a strike: no flight), for {@code spec.ticks()} ticks from now.
         */
        public Fx2.Handle instant(Fx2.Spec spec) {
            return add(EmpireFx.instant(boss, spec));
        }

        /** Counts an effect started elsewhere as the running attack's. */
        public Fx2.Handle add(Fx2.Handle h) {
            fx.add(h);
            return h;
        }

        /** The attack ends: cut short ({@code early}), its effects stop at once (fading on the clients); else they run out. */
        public void drop(boolean early) {
            if (early) for (Fx2.Handle h : fx) h.stop();
            fx.clear();
        }
    }

    /** A beam started {@link #INSTANT} ticks in the past (whole from its first tick), for {@code spec.ticks()} ticks from now. */
    public static Fx2.Handle instant(CelestialBoss boss, Fx2.Spec spec) {
        return boss.fxStartedAgo(spec.ticks(spec.ticks() + INSTANT), INSTANT);
    }

    /** Whether a creature's box touches a running beam as it is drawn now ({@code Fx2Hits.beamHits} on the sent spec). */
    public static boolean touches(Fx2.Handle beam, LivingEntity e) {
        return beam.running() && beam.spec() != null && Fx2Hits.beamHits(beam.spec(), beam.age(), e.getBoundingBox());
    }

    /** A beam of void (a dark core in its violet glow): {@code glow} its glow's radius, {@code core} its core's. */
    public static Fx2.Spec voidBeam(Vec3 from, Vec3 to, double glow, double core, int ticks) {
        return Fx2.beam(from, to, glow, ticks).inner(core).material(Fx2.Material.VOID);
    }

    /** How deep a rift's swirl runs into it (its axis: the narrow end behind, the wide face in front), blocks. */
    public static final double RIFT_DEPTH = 0.4;

    /**
     * A rift: an upright, swirling disc of void (a shallow funnel whose axis lies flat), {@code radius} wide, its middle at
     * {@code centre}, facing along {@code facing} (flat; none: north), opening and closing over its {@code ticks}. The
     * clients turn it a little toward the camera when it is seen edge-on and fade it out right at the camera
     * ({@code SheetPainter.uprightDisc}).
     */
    public static Fx2.Spec riftSheet(Vec3 centre, Vec3 facing, double radius, int ticks) {
        Vec3 n = new Vec3(facing.x, 0, facing.z);
        double half = RIFT_DEPTH * 0.5;
        n = n.lengthSqr() < 1e-6 ? new Vec3(0, 0, half) : n.normalize().scale(half);
        return new Fx2.Spec(Fx2.Kind.FUNNEL, Fx2.Material.VOID, centre.subtract(n), centre.add(n), (float) radius, (float) RIFT_DEPTH,
                (float) (radius * 0.2), ticks, 0, 0L, Fx2.NO_GAPS, 0);
    }

    /** A ball round {@code centre} ({@code radius}): a dome drawn whole ({@link Fx2#SPHERE}). */
    public static Fx2.Spec sphere(Vec3 centre, double radius, int ticks) {
        return Fx2.dome(centre.subtract(0, radius, 0), radius, ticks).with(Fx2.SPHERE).height(radius);
    }

    /** Ticks a dome takes to swell to its size ({@code Fx2Hits.domeScale}'s growth, at most 8): a body started that long ago is whole. */
    static final int SWELL = 8;

    /**
     * A projectile drawn in Fx 2.0 (a mortar shell, a meteor): a glowing body (a {@link #sphere}) riding along its path and a
     * trail behind it (a beam from where it was {@code tail} ticks before to where it is), both re-aimed every tick of its
     * flight ({@link #tick}) and stopped as it lands ({@link #land}). Every client draws a re-aim about two ticks after it
     * was sent ({@code FxStore.Entry#drawn}: an ease over the tick after the next), so each tick aims where the path will
     * be two ticks on: the body reaches the spot on the tick it lands. The path is the server's, its hit is the boss's.
     */
    public static final class Shot {
        /** How many ticks ahead each re-aim is sent (the clients' ease lags that much). */
        public static final int LEAD = 2;
        private final IntFunction<Vec3> path;
        private final int flight, tail;
        private final double radius;
        private final Fx2.Handle body, trail;

        /**
         * A shot along {@code path} (where it is on each tick from 0 at its launch to {@code flight}, where it lands): its
         * body {@code body} (a sphere spec of radius {@code radius}, any centre: it is moved onto the path) and its trail
         * {@code trail} (a beam spec, any ends), both started now as instant ones, counted in {@code run}.
         */
        public Shot(CelestialBoss boss, Run run, IntFunction<Vec3> path, int flight, int tail, double radius, Fx2.Spec body, Fx2.Spec trail) {
            this.path = path;
            this.flight = flight;
            this.tail = tail;
            this.radius = radius;
            int life = flight + 4;
            Vec3 c = at(1);
            this.body = run.add(boss.fxStartedAgo(body.ends(c.subtract(0, radius, 0), c.subtract(0, radius, 0)).ticks(life + SWELL), SWELL));
            this.trail = run.add(EmpireFx.instant(boss, trail.ends(at(0), c).ticks(life)));
            tick(0);
        }

        /** Where it is on tick {@code n} of its flight (held at its launch before 0 and at its spot after it lands). */
        public Vec3 at(int n) {
            return path.apply(Math.max(0, Math.min(flight, n)));
        }

        /** Tick {@code n} of its flight: its body and trail re-aimed where the path will be {@link #LEAD} ticks on. */
        public void tick(int n) {
            Vec3 c = at(n + LEAD), b = c.subtract(0, radius, 0);
            body.aim(b, b);
            Vec3 back = at(n + LEAD - tail);
            trail.aim(back.distanceToSqr(c) < 1e-4 ? c.subtract(0, 0.05, 0) : back, c);
        }

        /** It lands (or is cut short): body and trail go (fading out on the clients). */
        public void land() {
            body.stop();
            trail.stop();
        }

        /** Its body and trail (GameTest hooks). */
        public Fx2.Handle body() {
            return body;
        }

        public Fx2.Handle trail() {
            return trail;
        }
    }
}
