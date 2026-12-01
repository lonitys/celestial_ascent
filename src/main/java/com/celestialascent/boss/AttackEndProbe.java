package com.celestialascent.boss;

/**
 * GameTest hook: reads {@link CelestialBoss#attackEndedEarly()} and calls {@link CelestialBoss#stopAttackFx()} (protected:
 * for a boss's own onEnd) from a test's attack callbacks. A file of its own, so the framework's class stays as it is.
 */
public final class AttackEndProbe {
    private AttackEndProbe() {}

    /** {@link CelestialBoss#attackEndedEarly()} of this boss now. */
    public static boolean endedEarly(CelestialBoss boss) {
        return boss.attackEndedEarly();
    }

    /** {@link CelestialBoss#stopAttackFx()} of this boss now (protected: for a boss's own onEnd). */
    public static void stopAttackFx(CelestialBoss boss) {
        boss.stopAttackFx();
    }
}
