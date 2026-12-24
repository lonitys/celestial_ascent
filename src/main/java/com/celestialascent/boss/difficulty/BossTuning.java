package com.celestialascent.boss.difficulty;

import com.celestialascent.core.ModConfig;

/**
 * A boss type's effective difficulty values (B1 spec §1): the preset, then the global options, then the boss's own
 * config section. The one resolver: the health scaling and every damage path of a boss read it
 * ({@code CelestialBoss.tuning()}, {@code CelestialBoss.damageFactor()}).
 *
 * @param health        multiplies the base health: the section's value or the preset's, times the global healthMultiplier
 * @param damage        multiplies every hit of the boss and its helpers: section or preset, times the global damageMultiplier
 * @param attackPace    multiplies the gaps between attacks ({@link #pacedGap}), never windups, active windows or scenes; an attack with
 *                      {@code cooldownNeverShortened} keeps its own cooldown as a floor (a defensive effect's cap: the
 *                      heals and shields, the Colossus's crystals, the Seraph's choir, the Sentinel's repair and drones,
 *                      the Magma Titan's shell)
 * @param gearScaling   strength of the gear scaling, 0 (off) to 1
 * @param minFightShare share of the boss's target length it lasts at least (0: no safety net)
 * @param perPlayer     extra health per added player: the global scalePerPlayer times the preset's factor
 * @param referenceGear multiplies the boss's reference gear (2 = expect gear twice as strong)
 * @param showScaling   whether the participants get the chat line when the boss adapts to their gear
 */
public record BossTuning(Preset preset, double health, double damage, double attackPace, double gearScaling,
                         double minFightShare, double perPlayer, double referenceGear, boolean showScaling) {

    /** The server-wide options of the {@code [bosses]} section. */
    public record Globals(double healthMultiplier, double damageMultiplier, double scalePerPlayer, boolean showScaling) {
        /** The config's defaults ({@code ModConfig}; {@code TuningTests} checks they agree). */
        public static final Globals DEFAULT = new Globals(1.0, 1.0, 0.2, true);
    }

    /**
     * One boss's own section ({@code [bosses.<id>]}). A negative value (the file writes -1) takes the preset's value;
     * health, damage, attack pace and reference gear must also be above 0 to count, while 0 gear scaling and 0 minimum
     * fight share are real values (off).
     */
    public record Overrides(double health, double damage, double attackPace, double gearScaling, double minFightShare,
                            double referenceGear) {
        public static final Overrides NONE = new Overrides(-1, -1, -1, -1, -1, -1);
    }

    /** The shortest gap after an attack a faster pace may leave (a gap that is already shorter is never shortened). */
    public static final int MIN_GAP = 20;

    /** Standard with the default global options and no section: what a fresh install gives every boss. */
    public static final BossTuning DEFAULT = resolve(Preset.STANDARD, Globals.DEFAULT, Overrides.NONE);

    /** The preset, then the global options, then the boss's section. */
    public static BossTuning resolve(Preset p, Globals g, Overrides o) {
        return new BossTuning(p,
                (o.health() > 0 ? o.health() : p.health) * g.healthMultiplier(),
                (o.damage() > 0 ? o.damage() : p.damage) * g.damageMultiplier(),
                o.attackPace() > 0 ? o.attackPace() : p.attackPace,
                o.gearScaling() >= 0 ? o.gearScaling() : p.gearScaling,
                o.minFightShare() >= 0 ? o.minFightShare() : p.minFightShare,
                g.scalePerPlayer() * p.perPlayerFactor,
                o.referenceGear() > 0 ? o.referenceGear() : 1.0,
                g.showScaling());
    }

    /** A preset with the default global options and no section (tests, the bench). */
    public static BossTuning forPreset(Preset p) {
        return resolve(p, Globals.DEFAULT, Overrides.NONE);
    }

    /** Standard without gear scaling and safety net: the boss as phase 3 left it. For old tests that measure raw numbers. */
    public static BossTuning legacy() {
        return DEFAULT.withGearScaling(0).withMinFightShare(0);
    }

    /**
     * A boss type's effective values from the config: {@code bosses.preset}, the global options, then the boss's own
     * section ({@code bosses.<path>}; none for null or a path without one). Before the config has loaded: {@link #DEFAULT}.
     * Server side only: COMMON is not synced; a client reads its own file.
     */
    public static BossTuning forBoss(String bossPath) {
        if (!ModConfig.SPEC.isLoaded()) return DEFAULT;
        Preset p = Preset.byName(ModConfig.BOSS_PRESET.get());
        Globals g = new Globals(ModConfig.BOSS_HEALTH_MULT.get(), ModConfig.BOSS_DAMAGE_MULT.get(),
                ModConfig.BOSS_SCALE_PER_PLAYER.get(), ModConfig.BOSS_SHOW_SCALING.get());
        ModConfig.BossSection s = bossPath == null ? null : ModConfig.BOSS_SECTIONS.get(bossPath);
        Overrides o = s == null ? Overrides.NONE : new Overrides(s.health().get(), s.damage().get(), s.attackPace().get(),
                s.gearScaling().get(), s.minFightShare().get(), s.referenceGear().get());
        return resolve(p, g, o);
    }

    /**
     * A gap between attacks (an attack's own cooldown, a combo's, the global gap after an attack) at an attack pace:
     * {@code base * pace}, rounded. A faster pace ({@code pace < 1}) never takes it below {@link #MIN_GAP}, and never
     * shortens a gap that is already shorter than that.
     */
    public static int pacedGap(int base, double pace) {
        if (base <= 0) return base;
        int paced = (int) Math.round(base * pace);
        return pace >= 1 ? paced : Math.max(paced, Math.min(base, MIN_GAP));
    }

    public BossTuning withGearScaling(double s) {
        return new BossTuning(preset, health, damage, attackPace, s, minFightShare, perPlayer, referenceGear, showScaling);
    }

    public BossTuning withAttackPace(double p) {
        return new BossTuning(preset, health, damage, p, gearScaling, minFightShare, perPlayer, referenceGear, showScaling);
    }

    public BossTuning withMinFightShare(double s) {
        return new BossTuning(preset, health, damage, attackPace, gearScaling, s, perPlayer, referenceGear, showScaling);
    }

    public BossTuning withDamage(double d) {
        return new BossTuning(preset, health, d, attackPace, gearScaling, minFightShare, perPlayer, referenceGear, showScaling);
    }

    public BossTuning withHealth(double hm) {
        return new BossTuning(preset, hm, damage, attackPace, gearScaling, minFightShare, perPlayer, referenceGear, showScaling);
    }

    public BossTuning withPerPlayer(double pp) {
        return new BossTuning(preset, health, damage, attackPace, gearScaling, minFightShare, pp, referenceGear, showScaling);
    }

    public BossTuning withReferenceGear(double r) {
        return new BossTuning(preset, health, damage, attackPace, gearScaling, minFightShare, perPlayer, r, showScaling);
    }

    public BossTuning withShowScaling(boolean show) {
        return new BossTuning(preset, health, damage, attackPace, gearScaling, minFightShare, perPlayer, referenceGear, show);
    }
}
