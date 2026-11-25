package com.celestialascent.boss;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * A fixed chain of attacks of one boss, run back to back. Declared next to the attacks, e.g.
 * {@code combos.add(BossCombo.of("crush", "slam", "ice_spikes").phase(1).weight(8).cooldown(240).range(0, 6))}.
 *
 * <p>A combo joins the boss's weighted pool like an attack: by its own phase, range and cooldown, and only when its
 * first link could start on its own right then (allowed in this phase, in range, its {@code when} check passing, off
 * cooldown) and every link is allowed in this phase. From then on the chain is committed: each next link starts on the
 * tick the previous one ended, with no global cooldown in between, even if the target has left that link's range or
 * the link is on cooldown. Each link still starts its own cooldown when it ends; the combo's own starts when it
 * starts.
 *
 * <p>Every link is a normal attack run with its own zones and delayed hits. If one ends early (target lost, stage
 * change, an attack forced over it), the combo ends with it: no further link starts, while the links already done
 * keep their delayed hits. A chained link plays its WINDUP (its telegraph) like any attack unless it has
 * {@link BossAttack#chainSkipsWindup()}.
 */
public final class BossCombo {
    public final String id;
    private final String[] attackIds;
    /** The links themselves for a combo made with {@link #ofAttacks}, else null: links are looked up by id. */
    private final BossAttack[] given;
    int minPhase = 0;
    int cooldown = 200;
    int weight = 10;
    double minRange = 0;
    double maxRange = 64;

    private BossCombo(String id, String[] attackIds, BossAttack[] given) {
        this.id = id;
        this.attackIds = attackIds;
        this.given = given;
    }

    /** A combo of the boss's attacks with these ids, in this order (2 or more; checked by {@link #validate}). */
    public static BossCombo of(String id, String... attackIds) {
        return new BossCombo(id, attackIds.clone(), null);
    }

    /**
     * GameTest hook, like {@link CelestialBoss#forceAttack(BossAttack, LivingEntity)}: a combo of these attack objects,
     * which need not be in the boss's moveset. Run it with {@link CelestialBoss#forceCombo(BossCombo, LivingEntity)};
     * bosses declare their combos by attack id with {@link #of}.
     */
    public static BossCombo ofAttacks(String id, BossAttack... attacks) {
        String[] ids = new String[attacks.length];
        for (int i = 0; i < attacks.length; i++) ids[i] = attacks[i].id;
        return new BossCombo(id, ids, attacks.clone());
    }

    /** First phase the combo is used in (0 by default); at least the first phase of each of its links. */
    public BossCombo phase(int min) { this.minPhase = min; return this; }
    public BossCombo weight(int w) { this.weight = w; return this; }
    /** Ticks before the combo may be picked again, counted from its start (200 by default). */
    public BossCombo cooldown(int ticks) { this.cooldown = ticks; return this; }
    /** Distance to the target in which the combo may start; its first link's own range applies too. */
    public BossCombo range(double min, double max) { this.minRange = min; this.maxRange = max; return this; }

    /** Number of links. */
    public int size() { return attackIds.length; }

    /** Link {@code i} as run on {@code boss}, or null if the boss has no such attack. */
    BossAttack link(int i, CelestialBoss boss) {
        return given != null ? given[i] : boss.attack(attackIds[i]);
    }

    /**
     * Checks the combo against its boss; the boss calls it for each of its combos once they are registered (its
     * constructor): every link is an attack of the boss, there are at least 2, and the combo's phase is no lower than
     * the first phase of any link.
     */
    public void validate(CelestialBoss boss) {
        String where = "combo " + id + " on " + EntityType.getKey(boss.getType());
        if (size() < 2) throw new IllegalStateException(where + ": a combo chains at least 2 attacks, has " + size());
        for (int i = 0; i < size(); i++) {
            if (boss.attack(attackIds[i]) == null) throw new IllegalStateException(where + ": the boss has no attack " + attackIds[i]);
            BossAttack a = link(i, boss);
            if (a.minPhase > minPhase) {
                throw new IllegalStateException(where + ": starts in phase " + minPhase + " but its link " + a.id
                        + " only from phase " + a.minPhase + "; raise the combo's phase");
            }
        }
    }

    /**
     * Phase, range and links of the combo itself; the boss adds the cooldowns and its first link
     * ({@link CelestialBoss#canStart(BossCombo, LivingEntity)}).
     */
    boolean usable(CelestialBoss boss, LivingEntity target, int phase) {
        if (phase < minPhase) return false;
        double d = boss.distanceTo(target);
        if (d < minRange || d > maxRange) return false;
        for (int i = 0; i < size(); i++) {
            BossAttack a = link(i, boss);
            if (a == null || phase < a.minPhase || phase > a.maxPhase) return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return "BossCombo[" + id + ": " + String.join(", ", attackIds) + "]";
    }
}
