package com.celestialascent.boss;

import net.minecraft.world.entity.LivingEntity;

import java.util.function.Consumer;

/**
 * A lingering hazard a boss leaves behind: a steady warning zone that acts on every enemy standing in it every few ticks
 * (a frost line, a frost field, a burning patch), e.g.
 * <pre>{@code
 * Hazard.start(this, Telegraph.line(a, b, 0.75), 300, 20, e -> { strikeHazard(e, 2); chill(e); });
 * }</pre>
 * Its pulses go through {@link CelestialBoss#laterUnlessDead}, so it lasts as shown even if the attack that made it is cut
 * short. It ends with its time, with {@link #discard()} (a burst), or with the boss's death (zone and pulses go with the
 * boss). Not saved: after a reload it is gone, by design. Register it with {@link BossArtifacts#hazard} when something
 * like a shatter should find it. Its damage is a hazard's ({@link CelestialBoss#strikeHazard}: past shields, no
 * knockback), never a blow.
 */
public final class Hazard {
    private final CelestialBoss boss;
    private final Telegraph area;
    private final long until;
    private final WarningZone zone;
    private boolean discarded;

    private Hazard(CelestialBoss boss, Telegraph area, long until, WarningZone zone) {
        this.boss = boss;
        this.area = area;
        this.until = until;
        this.zone = zone;
    }

    /**
     * Starts a hazard over {@code area} (shown steady, in the boss's colour) for {@code ticks}: every {@code every} ticks
     * from the first, {@code pulse} runs for each enemy inside it ({@link CelestialBoss#enemiesIn(Telegraph)}).
     */
    public static Hazard start(CelestialBoss boss, Telegraph area, int ticks, int every, Consumer<LivingEntity> pulse) {
        return start(boss, area, ticks, every, boss.stageColor(), pulse);
    }

    /**
     * {@link #start(CelestialBoss, Telegraph, int, int, Consumer)} shown in {@code colour} (0xRRGGBB) instead of the boss's
     * stage colour: a hazard whose look is its own (the First Ascendant's magma patch, magma's orange in any stage).
     */
    public static Hazard start(CelestialBoss boss, Telegraph area, int ticks, int every, int colour, Consumer<LivingEntity> pulse) {
        Telegraph steady = area.isSteady() ? area : area.steady();
        WarningZone zone = boss.telegraph(steady, colour, ticks);
        Hazard h = new Hazard(boss, steady, boss.level().getGameTime() + ticks, zone);
        for (int k = every; k < ticks; k += Math.max(1, every)) {
            boss.laterUnlessDead(k, () -> {
                if (h.gone()) return;
                for (LivingEntity e : boss.enemiesIn(steady)) pulse.accept(e);
            });
        }
        return h;
    }

    /** The area it covers (steady). */
    public Telegraph area() {
        return area;
    }

    /** Whether it is over: its time is up, it was discarded, or its boss is dead or gone. */
    public boolean gone() {
        return discarded || boss.isRemoved() || !boss.isAlive() || boss.level().getGameTime() >= until;
    }

    /** Game time it ends by itself. */
    public long until() {
        return until;
    }

    /** Ends it now: its zone goes and its pulses do nothing more. */
    public void discard() {
        discarded = true;
        if (zone != null) zone.discard();
    }
}
