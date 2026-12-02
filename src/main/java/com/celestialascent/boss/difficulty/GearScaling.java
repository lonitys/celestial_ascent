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
 * {@link BossReference}) become a health and a damage multiplier:
 * <pre>
 * health = clamp(1 + (mean offense ratio - 1) x strength, 1, 4)
 * damage = clamp(1 + (mean defense ratio - 1) x strength, 1, 2.5)
 * </pre>
 * Only up: gear below the reference never makes a boss weaker than its preset. The ratchet: within one fight (one boss
 * entity, saved with it) each player counts with the highest ratios they have shown, so starting with a weak weapon and
 * switching later doesn't help; a player who leaves drops out of the mean.
 * <p>
 * Nothing non-finite gets through: a NaN or infinite ratio counts as 1 (no scaling), a negative one as 0, and a huge one
 * is capped, so sums and means stay finite and {@code Mth.clamp} never sees a NaN (it would return it, and the boss's
 * health would become NaN). {@link Ratios} sanitizes on construction, so observe, load and save are covered too.
 */
public final class GearScaling {
    public static final double MAX_HEALTH = 4.0, MAX_DAMAGE = 2.5;
    /** A ratio above this is capped: far past both clamps, and small enough that a sum of ratios cannot overflow. */
    static final double MAX_RATIO = 1.0e6;

    /** A player's gear divided by the reference (times the boss's referenceGear). Always finite, 0 to {@link #MAX_RATIO}. */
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

    /** The multipliers for the players present (their best ratios); none for nobody or strength 0. */
    public Multipliers multipliers(Collection<UUID> present, double strength) {
        double off = 0, def = 0;
        int n = 0;
        for (UUID id : present) {
            Ratios r = best.get(id);
            if (r == null) continue;
            off += r.offense();
            def += r.defense();
            n++;
        }
        if (n == 0 || strength(strength) <= 0) return Multipliers.NONE;
        return new Multipliers(health(off / n, strength), damage(def / n, strength));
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

    /** Loads a saved ratchet; a stored NaN or infinity (an older or edited save) comes back as a sane ratio. */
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
