package com.celestialascent.stars;

import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import net.minecraft.world.phys.Vec3;

/**
 * What the three Stars bosses' real effects (Fx 2.0, stage c) share: the sizes a drawn shape is fitted to its hit with,
 * the ambient accents' pace and when they run, the stage change's ring of light, and the shells of light (domes and
 * bubbles drawn as a rim of light, {@link Fx2#RIM}).
 */
public final class StarFx {
    private StarFx() {}

    /**
     * A player's half width (blocks): a circle's column hits by the feet; a drawn beam or ring that must cover what the
     * circle hits reaches this much farther.
     */
    public static final double PLAYER_HALF = 0.3;
    /**
     * How far a dome swells past its radius ({@code Fx2Hits.domeScale}: its overshoot, then 12 % as it pops): a shell that
     * must end at its circle's edge (what it strikes) is drawn this much smaller.
     */
    public static final double SHELL_SWELL = 1.12;
    /** Ticks between a boss's ambient accents (a feather, two shards, two sparks). */
    public static final int AMBIENT_EVERY = 24;
    /** Life of the ring racing out under a boss as its stage change begins (as far as the shockwave pushes). */
    public static final int STAGE_RING_TICKS = 10;

    /**
     * The spec an effect was sent with ({@code handle.spec()}: its seed filled in when it had none, a fixed-up spec as
     * fixed), or {@code local} when it was not sent: what a hit read from a drawn effect reads, so it hits with what the
     * players see. (The seed changes no hit function the Stars bosses read today: beams, spreading pools and domes.)
     */
    public static Fx2.Spec drawn(Fx2.Handle handle, Fx2.Spec local) {
        Fx2.Spec sent = handle.spec();
        return sent != null ? sent : local;
    }

    /**
     * Whether a boss's ambient accent is due this tick: on the server, alive and still there, every {@link #AMBIENT_EVERY}
     * ticks, and never in its intro (the cocoon, the rift, the eclipse it kneels in show nothing of it).
     */
    public static boolean ambientDue(CelestialBoss b) {
        return !b.level().isClientSide && b.isAlive() && !b.isRemoved() && b.scene() != BossScene.INTRO
                && b.tickCount % AMBIENT_EVERY == 0;
    }

    /**
     * The stage change's own ring in place of the framework's ground ring: a ring of {@code material} racing out from
     * {@code ground} ({@link Fx2#SPREAD}) as far as the shockwave pushes ({@code radius}), its band {@code band} wide,
     * tinted {@code color} (0: the material's own).
     */
    public static Fx2.Spec stageRing(Vec3 ground, double radius, double band, Fx2.Material material, int color) {
        return Fx2.pool(ground, radius, STAGE_RING_TICKS).inner(radius - band).material(material).color(color).with(Fx2.SPREAD);
    }

    /**
     * A bubble of light round {@code centre} ({@code radius}), drawn as a rim of light ({@link Fx2#RIM}): clear in the
     * middle, white-bright at its edge, so it reads as light and never as a glassy ball.
     */
    public static Fx2.Spec bubble(Vec3 centre, double radius, int ticks, int color) {
        return Fx2.dome(centre.subtract(0, radius, 0), radius, ticks).height(radius).with(Fx2.SPHERE)
                .material(Fx2.Material.LIGHT).color(color).with(Fx2.RIM);
    }
}
