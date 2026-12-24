package com.celestialascent.boss;

import net.minecraft.world.entity.LivingEntity;

/**
 * One boss attack. Built fluently, e.g.
 * {@code BossAttack.of("slam").phase(0).cooldown(80).windup(15).active(10).recovery(15).range(0, 6).onTick((b, t, i) -> ...)}.
 * The attack's id is also the name of its triggerable animation ("attack.&lt;id&gt;").
 *
 * <p>An attack runs through three windows: WINDUP (the telegraph, which players read and dodge), ACTIVE (the hit,
 * {@link #onImpact(Tick)}, lands on its first tick) and RECOVERY (the player's opening: the boss holds still, only turns
 * toward its target and starts nothing new). The animation is authored to the same timing.
 *
 * <p>Attacks can also run as links of a {@link BossCombo}.
 */
public final class BossAttack {
    /** Part of an attack's timeline; see {@link #window(int)}. */
    public enum Window { WINDUP, ACTIVE, RECOVERY }

    /**
     * One callback of an attack, with the boss's current target: alive in onStart, and in onTick and onImpact unless the
     * attack {@link #persists()} and its target died or was lost (then <b>null</b>, or the boss's new target once it has
     * one). onEnd may always get null.
     */
    @FunctionalInterface
    public interface Tick {
        void run(CelestialBoss boss, LivingEntity target, int tick);
    }

    @FunctionalInterface
    public interface Check {
        boolean test(CelestialBoss boss, LivingEntity target);
    }

    public final String id;
    int minPhase = 0;
    int maxPhase = Integer.MAX_VALUE;
    int cooldown = 60;
    boolean cooldownFloor = false;
    int windup = 0;
    int active = 20;
    int recovery = 0;
    int weight = 10;
    double minRange = 0;
    double maxRange = 64;
    boolean locksMovement = true;
    boolean animated = true;
    boolean ultimate = false;
    boolean gapCloser = false;
    boolean antiAir = false;
    boolean chainSkipsWindup = false;
    boolean persists = false;
    /** Set by duration(n): the legacy single window, so windup/recovery may no longer be set. */
    private boolean singleWindow = false;
    /** Set by active(n) or duration(n): the ACTIVE time was named, not left at its default. */
    private boolean activeSet = false;
    /** Set by windup(n) or recovery(n): the attack uses windows, so it must name its ACTIVE time. */
    private boolean usesWindows = false;
    String variantOf;
    String animation;
    Check extra = (b, t) -> true;
    Tick onStart = (b, t, i) -> {};
    Tick onTick = (b, t, i) -> {};
    Tick onImpact = (b, t, i) -> {};
    Tick onEnd = (b, t, i) -> {};

    private BossAttack(String id) {
        this.id = id;
        this.animation = "attack." + id;
    }

    public static BossAttack of(String id) {
        return new BossAttack(id);
    }

    public BossAttack phase(int min) { this.minPhase = min; return this; }
    /** Used only from phase {@code min} to phase {@code max}: e.g. a base attack its stage-3 variant replaces. */
    public BossAttack phases(int min, int max) { this.minPhase = min; this.maxPhase = max; return this; }
    /** Whether the attack is used in that phase ({@link #phase}, {@link #phases}). */
    public boolean allowedIn(int phase) { return phase >= minPhase && phase <= maxPhase; }
    public BossAttack cooldown(int ticks) { this.cooldown = ticks; return this; }
    /**
     * Its cooldown is a limit on what the attack does, not only the boss's tempo: it caps a defensive effect's uptime (a
     * heal, a shield, an immunity). A faster attack pace never shortens it below its own value, while a slower pace still
     * lengthens it ({@link #cooldownAt}); threats get faster.
     */
    public BossAttack cooldownNeverShortened() { this.cooldownFloor = true; return this; }
    /**
     * Telegraph time before the hit (0 or more ticks): onTick runs, so telegraph logic lives here. An attack with
     * windows must also call {@link #active(int)} ({@link #validate()}).
     */
    public BossAttack windup(int ticks) {
        this.windup = window(ticks, "windup");
        return this;
    }
    /**
     * Time the attack does its work (at least 1 tick, so the impact tick always runs); the hit lands on its first
     * tick ({@link #impactTick()}, {@link #onImpact(Tick)}).
     */
    public BossAttack active(int ticks) {
        this.active = atLeast(1, ticks, "active");
        this.activeSet = true;
        return this;
    }
    /**
     * Time after the work (0 or more ticks): the player's opening. onTick no longer runs, the boss holds still (even
     * in a {@link #mobile()} attack) and only turns toward its target, and no other attack starts. An attack with
     * windows must also call {@link #active(int)} ({@link #validate()}).
     */
    public BossAttack recovery(int ticks) {
        this.recovery = window(ticks, "recovery");
        return this;
    }
    /**
     * Single-window timing of attacks not yet converted to windows (at least 1 tick): the whole duration is ACTIVE,
     * so they behave exactly as before (onTick on every tick, no opening). Use either this or windup/active/recovery,
     * never both: it throws if a non-zero windup or recovery is already set, and a non-zero windup or recovery set
     * after it throws too.
     */
    public BossAttack duration(int ticks) {
        if (windup != 0 || recovery != 0) {
            throw new IllegalStateException("attack " + id + ": duration(n) is the single-window form; use either it or windup/active/recovery");
        }
        this.active = atLeast(1, ticks, "duration");
        this.activeSet = true;
        this.singleWindow = true;
        return this;
    }

    /** A windup or recovery length: 0 or more ticks, and nothing but 0 after duration(n). */
    private int window(int ticks, String what) {
        atLeast(0, ticks, what);
        if (singleWindow && ticks != 0) {
            throw new IllegalStateException("attack " + id + ": " + what + "(" + ticks + ") after duration(n), the single-window form; use either it or windup/active/recovery");
        }
        usesWindows = true;
        return ticks;
    }
    public BossAttack weight(int w) { this.weight = w; return this; }
    public BossAttack range(double min, double max) { this.minRange = min; this.maxRange = max; return this; }
    /** The boss may keep moving during WINDUP and ACTIVE; it still holds still in RECOVERY. */
    public BossAttack mobile() { this.locksMovement = false; return this; }
    public BossAttack noAnimation() { this.animated = false; return this; }
    /** Whether the attack plays an animation (it does unless {@link #noAnimation()}). */
    public boolean isAnimated() { return animated; }
    /** Plays another animation of the model (e.g. "attack.slam" or "phase") instead of "attack.&lt;id&gt;". */
    public BossAttack animation(String name) { this.animation = name; return this; }
    /** The animation it plays: "attack.&lt;id&gt;", or the one {@link #animation(String)} names. */
    public String animationName() { return animation; }
    /**
     * The animation it plays as a chained link that skips its windup ({@link #chainSkipsWindup()}):
     * "attack.&lt;id&gt;_chain", named by its id even when {@link #animation(String)} plays another one.
     */
    public String chainAnimationName() { return "attack." + id + CHAIN_SUFFIX; }
    public BossAttack when(Check c) { this.extra = c; return this; }
    /**
     * The boss's stage-3 ultimate: damage it deals counts as ultimate damage (Potion of Steadfastness), and when it
     * completes (not when it is cut short) the boss is exhausted: it staggers ({@link CelestialBoss#isStaggered()}).
     * In a {@link BossCombo} it can only be the last link.
     */
    public BossAttack ultimate() { this.ultimate = true; return this; }
    public boolean isUltimate() { return ultimate; }
    /**
     * The boss's answer to a target that keeps its distance: the AI's ranged rule ({@link BossAi}) starts it when it could
     * start now, else it raises the projectile ward. Give it the range it can close.
     */
    public BossAttack gapCloser() { this.gapCloser = true; return this; }
    public boolean isGapCloser() { return gapCloser; }
    /**
     * The ground boss's answer to a flying or gliding target: the AI's flying rule ({@link BossAi}) starts it. Its hit
     * calls {@link BossAi#groundTarget}. While a boss has one for its current phase, the framework's
     * {@link BossAi#GROUNDING_PULSE} stands aside.
     */
    public BossAttack antiAir() { this.antiAir = true; return this; }
    public boolean isAntiAir() { return antiAir; }
    /**
     * Keeps running when its target dies or is lost; for channelled area moves that hit whoever stands in the zone (a
     * storm, a whirlpool, a blizzard, a gravity well, a choir burst). Without it an attack ends at once when its target
     * is lost, which is right for a targeted move (a beam that follows its target, a grab, a lunge): in a group fight
     * the first player to die would otherwise take a zone move away from everyone else, its zones and delayed hits
     * with it. A persisting attack runs to its normal end, so its zones stay and its {@link CelestialBoss#later} hits
     * come; every other early end still ends it (a stagger, a scene such as a stage change or the boss's death,
     * {@link CelestialBoss#abortAttack()}, another attack forced over it).
     *
     * <p>From the tick its target is lost, its onTick and onImpact get a <b>null</b> target (or the boss's new target
     * once it picks one), and the boss stops turning toward it. Its code must therefore never need the live target:
     * hit through its zones ({@link CelestialBoss#enemiesIn(Telegraph)}), and anything it aims at the target is aimed
     * in onStart and kept in a field (check that a captured entity is still {@link CelestialBoss#isEnemy} before acting
     * on it). In a {@link BossCombo} the next link starts only with a target: without one the combo ends with this link.
     * Off by default.
     */
    public BossAttack persists() { this.persists = true; return this; }
    /** Whether the attack keeps running when its target dies or is lost ({@link #persists()}). */
    public boolean isPersistent() { return persists; }
    /** Marks a stronger later-phase form of another attack (e.g. slam_triple of slam), so the AI and tests can relate them. */
    public BossAttack variantOf(String baseId) { this.variantOf = baseId; return this; }
    /** The id of the attack this one is a variant of, or its own id if it is no variant. */
    public String baseId() { return variantOf != null ? variantOf : id; }
    /**
     * As a chained link of a {@link BossCombo} (not as a combo's first link, nor on its own), the attack skips its
     * WINDUP: it starts at {@link #impactTick()} and hits on its first tick, because the previous link's recovery
     * pose already leads into the hit. Off by default: a chained link plays its windup like any attack, since that is
     * its telegraph and its animation always starts from the first frame.
     *
     * <p>An animated attack using it needs a second animation, {@code "attack.<id>_chain"} (named by its id even if
     * {@link #animation(String)} plays another one), that starts at the impact; the boss's author provides it. Setup
     * belongs in onStart, which still runs (its tick is then the impact tick), since onTick never sees the skipped
     * windup ticks. A skipped windup leaves no time for {@link CelestialBoss#telegraph(Telegraph)}.
     */
    public BossAttack chainSkipsWindup() { this.chainSkipsWindup = true; return this; }
    public boolean skipsWindupInChain() { return chainSkipsWindup; }
    /** Suffix of the triggerable animation a chained link that skips its windup plays: "&lt;id&gt;_chain". */
    static final String CHAIN_SUFFIX = "_chain";

    /**
     * Runs once when the attack starts, with the attack tick it starts on: 0, or {@link #impactTick()} for a chained
     * link that skips its windup ({@link #chainSkipsWindup()}).
     */
    public BossAttack onStart(Tick t) { this.onStart = t; return this; }
    public BossAttack onTick(Tick t) { this.onTick = t; return this; }
    /**
     * The hit: runs once, on {@link #impactTick()} (the first ACTIVE tick), before that tick's onTick. Put the damage
     * here instead of checking a hardcoded tick in onTick, so it stays in sync with the windows and the animation.
     */
    public BossAttack onImpact(Tick t) { this.onImpact = t; return this; }
    /**
     * Runs once when the attack ends, on every path: normally, or early ({@link CelestialBoss#abortAttack()}, a stagger,
     * a scene or the boss's death, another attack forced over it, a lost target unless it {@link #persists()}), with the
     * attack tick it ended on.
     * <b>The target may be null</b> (the target was lost or died): onEnd is the place for cleanup, which must not wait for a
     * target, so handle null. It counts as after the attack's work: damage dealt here is ordinary damage, never ultimate
     * damage ({@link CelestialBoss#dealingUltimate()}), even for an ultimate cut short in its windup. It cannot end the
     * attack a second time (abortAttack does nothing in it). A channel zone ({@link CelestialBoss#telegraphChannel})
     * is gone by then without any help.
     */
    public BossAttack onEnd(Tick t) { this.onEnd = t; return this; }

    public int windupTicks() { return windup; }
    public int activeTicks() { return active; }
    public int recoveryTicks() { return recovery; }
    /** Total length of the attack in ticks: windup + active + recovery. */
    public int duration() { return windup + active + recovery; }
    /** Attack tick on which the hit lands: the first ACTIVE tick. */
    public int impactTick() { return windup; }
    /**
     * Its cooldown in ticks at the Standard pace (the boss scales it by its attack pace, {@link #cooldownAt}, except where
     * {@link #cooldownNeverShortened()} keeps a faster pace from shortening it).
     */
    public int cooldownTicks() { return cooldown; }
    /** Whether a faster attack pace leaves its cooldown at its own value ({@link #cooldownNeverShortened()}). */
    public boolean hasCooldownFloor() { return cooldownFloor; }
    /** The cooldown the boss waits after it at an attack pace: {@link com.celestialascent.boss.difficulty.BossTuning#pacedGap}, never below its own value with a floor. */
    public int cooldownAt(double pace) {
        int paced = com.celestialascent.boss.difficulty.BossTuning.pacedGap(cooldown, pace);
        return cooldownFloor ? Math.max(cooldown, paced) : paced;
    }
    /** The lowest stage (0 to 2) it runs in. */
    public int minPhase() { return minPhase; }
    public double minRange() { return minRange; }
    public double maxRange() { return maxRange; }

    /** The window an attack tick (0-based, as passed to onTick) falls in; ticks past the end count as RECOVERY. */
    public Window window(int tick) {
        if (tick < windup) return Window.WINDUP;
        if (tick < windup + active) return Window.ACTIVE;
        return Window.RECOVERY;
    }

    /**
     * Runs one attack tick: onTick in WINDUP and ACTIVE (plus onImpact first on the impact tick), nothing in RECOVERY.
     * Called by the boss every tick of the attack.
     */
    public void tick(CelestialBoss boss, LivingEntity target, int tick) {
        if (window(tick) == Window.RECOVERY) return;
        if (tick == impactTick()) onImpact.run(boss, target, tick);
        onTick.run(boss, target, tick);
    }

    /**
     * Checks what the builder cannot check call by call. The boss calls it for each of its attacks once they are
     * registered (its constructor), so a mistake fails at once instead of in a fight:
     * <ul>
     *   <li>an attack with windows (windup or recovery) names its ACTIVE time with active(n) instead of silently
     *       getting the default 20 ticks;</li>
     *   <li>{@link #chainSkipsWindup()} needs a windup to skip;</li>
     *   <li>its weight is at least 1, or the AI's weighted draw would break.</li>
     * </ul>
     */
    public void validate() {
        if (usesWindows && !activeSet) {
            throw new IllegalStateException("attack " + id + ": an attack with windup/recovery must set active(n); it would get the default " + active + " ticks");
        }
        if (chainSkipsWindup && windup == 0) {
            throw new IllegalStateException("attack " + id + ": chainSkipsWindup() without a windup to skip");
        }
        if (weight < 1) throw new IllegalStateException("attack " + id + ": weight must be at least 1, was " + weight);
    }

    /** Fails at registration (the boss's constructor) so a timing typo never becomes a silent no-op attack. */
    private int atLeast(int min, int ticks, String what) {
        if (ticks < min) throw new IllegalArgumentException("attack " + id + ": " + what + " must be at least " + min + ", was " + ticks);
        return ticks;
    }

    boolean usable(CelestialBoss boss, LivingEntity target, int phase) {
        if (phase < minPhase || phase > maxPhase) return false;
        double d = boss.distanceTo(target);
        return d >= minRange && d <= maxRange && extra.test(boss, target);
    }
}
