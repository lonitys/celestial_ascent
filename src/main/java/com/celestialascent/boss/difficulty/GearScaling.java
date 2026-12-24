package com.celestialascent.boss.difficulty;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Gear scaling (B1 spec §2). The participants' gear ratios to the boss's reference ({@link GearScore},
 * {@link BossReference}) become a health and a damage multiplier, each ratio divided by the boss's referenceGear:
 * <pre>
 * health = clamp(1 + (mean of max(offense ratio, 1) - 1) x strength, 1, 4)
 * damage = clamp(1 + (mean of max(defense ratio, 1) - 1) x strength, 1, 2.5)
 * </pre>
 * Only up, per player: gear below the reference never makes a boss weaker than its preset, and counts as reference
 * gear in the mean (each ratio counts as at least 1), so an idle companion in no armor dilutes a tank's scaling no more
 * than a companion in reference gear would.
 * The ratchet: within one fight (one boss entity, saved with it) each player counts with the highest ratios they have
 * shown, so starting with a weak weapon and switching later doesn't help; a player who leaves drops out of the mean. The
 * ratchet holds the ratios before the referenceGear, which divides them when the mean is taken, so a change to it
 * applies at once to every player already seen.
 * <p>
 * Nothing non-finite gets through: a NaN or infinite ratio counts as 1 (no scaling), a negative one as 0, and a huge one
 * is capped, so sums and means stay finite and {@code Mth.clamp} never sees a NaN (it would return it, and the boss's
 * health would become NaN). {@link Ratios} sanitizes on construction, so observe, load and save are covered too.
 */
public final class GearScaling {
    public static final double MAX_HEALTH = 4.0, MAX_DAMAGE = 2.5;
    /** A ratio above this is capped: far past both clamps, and small enough that a sum of ratios cannot overflow. */
    static final double MAX_RATIO = 1.0e6;

    /**
     * A player's gear divided by the boss's reference row, before the boss's referenceGear ({@link #multipliers} divides by
     * it). Always finite, 0 to {@link #MAX_RATIO}.
     */
    public record Ratios(double offense, double defense) {
        public Ratios {
            offense = ratio(offense);
            defense = ratio(defense);
        }

        public Ratios max(Ratios o) {
            return new Ratios(Math.max(offense, o.offense), Math.max(defense, o.defense));
        }
    }

    public record Multipliers(double health, double damage) {
        public static final Multipliers NONE = new Multipliers(1, 1);
    }

    private final Map<UUID, Ratios> best = new LinkedHashMap<>();

    public static double health(double meanOffense, double strength) {
        return Mth.clamp(1 + (ratio(meanOffense) - 1) * strength(strength), 1, MAX_HEALTH);
    }

    public static double damage(double meanDefense, double strength) {
        return Mth.clamp(1 + (ratio(meanDefense) - 1) * strength(strength), 1, MAX_DAMAGE);
    }

    /** Records what a player shows now; returns their best so far (the ratchet). */
    public Ratios observe(UUID player, Ratios now) {
        return best.merge(player, now, Ratios::max);
    }

    /** A player's best ratios in this fight, or null if never seen. */
    public Ratios best(UUID player) {
        return best.get(player);
    }

    /** {@link #multipliers(Collection, double, double)} at reference gear 1. */
    public Multipliers multipliers(Collection<UUID> present, double strength) {
        return multipliers(present, strength, 1);
    }

    /**
     * The multipliers for the players present: the mean of their best ratios, each divided by the boss's
     * {@code referenceGear} and counted as at least 1 per component (gear below the reference counts as reference gear).
     * A reference gear that is not finite or not above 0 counts as 1, as the resolver reads the config (BossTuning). None
     * for nobody or strength 0.
     */
    public Multipliers multipliers(Collection<UUID> present, double strength, double referenceGear) {
        double ref = Double.isFinite(referenceGear) && referenceGear > 0 ? referenceGear : 1;
        double off = 0, def = 0;
        int n = 0;
        for (UUID id : present) {
            Ratios r = best.get(id);
            if (r == null) continue;
            off += atLeastOne(r.offense() / ref);
            def += atLeastOne(r.defense() / ref);
            n++;
        }
        if (n == 0 || strength(strength) <= 0) return Multipliers.NONE;
        return new Multipliers(health(off / n, strength), damage(def / n, strength));
    }

    /** A ratio as the mean counts it: at least 1, at most {@link #MAX_RATIO} (a tiny reference gear can't overflow the sum). */
    private static double atLeastOne(double ratio) {
        return Mth.clamp(ratio, 1, MAX_RATIO);
    }

    public CompoundTag save() {
        ListTag list = new ListTag();
        best.forEach((id, r) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", id);
            t.putDouble("Offense", r.offense());
            t.putDouble("Defense", r.defense());
            list.add(t);
        });
        CompoundTag tag = new CompoundTag();
        tag.put("Players", list);
        return tag;
    }

    /**
     * Loads a saved ratchet; a stored NaN or infinity (an older or edited save) comes back as a sane ratio. The ratios are
     * read as before the referenceGear: a save from before it divided at the mean holds them after a referenceGear,
     * always 1 unless a boss's section set another, so they read the same.
     */
    public void load(CompoundTag tag) {
        best.clear();
        for (Tag t : tag.getList("Players", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (c.hasUUID("Id")) best.put(c.getUUID("Id"), new Ratios(c.getDouble("Offense"), c.getDouble("Defense")));
        }
    }

    /** NaN or infinite: 1 (no scaling); negative: 0; capped at {@link #MAX_RATIO}. */
    static double ratio(double v) {
        if (!Double.isFinite(v)) return 1;
        return Mth.clamp(v, 0, MAX_RATIO);
    }

    /** A strength that is not finite counts as 0 (off); never negative. */
    private static double strength(double s) {
        return Double.isFinite(s) ? Math.max(0, s) : 0;
    }
}
