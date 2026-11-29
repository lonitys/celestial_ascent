package com.celestialascent.core;

import com.celestialascent.boss.BossFxPayload;
import com.mojang.logging.LogUtils;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * The effects a client is drawing, apart from the drawing itself so the rules can be checked on the server: an effect
 * starts {@code elapsed} ticks in the past (a late joiner sees it at the right point), ends on its own life even if no
 * stop ever comes (a chunk unload never sends one), fades out over {@link #FADE_TICKS} when stopped, and goes when its
 * boss's entity is gone on this client for {@link #GONE_GRACE} client ticks (out of range, unloaded, dead and removed).
 * The client keeps one (client.fx.FxRenderer); tick it every client tick.
 */
public final class FxStore {
    /** Ticks a stopped effect takes to fade out. */
    public static final int FADE_TICKS = 6;
    /** Client ticks an effect waits for its boss's entity before it is dropped (payload and entity in either order). */
    public static final int GONE_GRACE = 10;

    /** One running effect on this client. */
    public static final class Entry {
        public final int entity, id;
        public final Fx2.Spec spec;
        /** Game time it started (on this client's clock). */
        public final long start;
        public final int life;
        public final AABB bounds;
        /** Game time it was stopped, or {@link Long#MIN_VALUE}. */
        long stoppedAt = Long.MIN_VALUE;
        int missing;
        /** The renderer's own data for this effect (looks sampled once), or null. */
        public Object cache;

        Entry(int entity, int id, Fx2.Spec spec, long start) {
            this.entity = entity;
            this.id = id;
            this.spec = spec;
            this.start = start;
            this.life = Fx2Shapes.life(spec);
            this.bounds = Fx2Shapes.bounds(spec);
        }

        /** Ticks since it started at game time {@code now} (fractional with the partial tick). */
        public double age(double now) {
            return now - start;
        }

        /** 1 while it runs, falling to 0 over {@link #FADE_TICKS} once stopped. */
        public double fade(double now) {
            if (stoppedAt == Long.MIN_VALUE) return 1;
            return Fx2Shapes.clamp(1 - (now - stoppedAt) / FADE_TICKS, 0, 1);
        }

        public boolean stopped() {
            return stoppedAt != Long.MIN_VALUE;
        }
    }

    private static final Logger LOGGER = LogUtils.getLogger();
    /** Unknown kinds or materials are logged once per run. */
    private static boolean warnedUnknown;

    private final List<Entry> entries = new ArrayList<>();
    private final List<Entry> view = Collections.unmodifiableList(entries);

    /**
     * Applies a payload at this client's game time {@code now}. A spec that cannot be drawn is ignored, and so is one of a
     * kind or material this version does not know (logged once).
     */
    public void accept(BossFxPayload msg, long now) {
        switch (msg.op()) {
            case BossFxPayload.START -> {
                if (msg.spec() == null) return;
                if (msg.spec().kind() == null || msg.spec().material() == null) { // an id this version does not know
                    if (!warnedUnknown) {
                        warnedUnknown = true;
                        LOGGER.warn("Dropping a boss effect of a kind or material this client does not know (a newer server?)");
                    }
                    return;
                }
                Fx2.Spec spec = msg.spec().problem() == null ? msg.spec() : msg.spec().sanitized();
                if (spec == null) return;
                entries.removeIf(e -> e.entity == msg.entity() && e.id == msg.id());
                entries.add(new Entry(msg.entity(), msg.id(), spec, now - Math.max(0, msg.elapsed())));
            }
            case BossFxPayload.STOP -> {
                for (Entry e : entries) if (e.entity == msg.entity() && e.id == msg.id() && !e.stopped()) e.stoppedAt = now;
            }
            case BossFxPayload.CLEAR -> {
                for (Entry e : entries) if (e.entity == msg.entity() && !e.stopped()) e.stoppedAt = now;
            }
            default -> { }
        }
    }

    /**
     * One client tick at game time {@code now}: drops effects past their life, faded out after a stop, or whose entity
     * ({@code present}) has been missing for {@link #GONE_GRACE} ticks. The grace counts client ticks, so it runs on
     * while the game is frozen; lives count game time, which stands still then.
     */
    public void tick(long now, IntPredicate present) {
        entries.removeIf(e -> {
            if (now - e.start > e.life) return true;
            if (e.stopped() && now - e.stoppedAt >= FADE_TICKS) return true;
            if (present.test(e.entity)) {
                e.missing = 0;
                return false;
            }
            return ++e.missing > GONE_GRACE;
        });
    }

    /** The running effects (read only; changes with the next accept or tick). */
    public List<Entry> entries() {
        return view;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** Forgets everything (leaving a level). */
    public void clear() {
        entries.clear();
    }
}
