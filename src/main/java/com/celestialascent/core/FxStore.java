package com.celestialascent.core;

import com.celestialascent.boss.BossFxPayload;
import com.mojang.logging.LogUtils;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedCollection;
import java.util.function.IntPredicate;

/**
 * The effects a client is drawing, apart from the drawing itself so the rules can be checked on the server: an effect
 * starts {@code elapsed} ticks in the past (a late joiner sees it at the right point), ends on its own life even if no
 * stop ever comes (a chunk unload never sends one), fades out over {@link #FADE_TICKS} when stopped, and goes when its
 * boss's entity is gone on this client for {@link #GONE_GRACE} client ticks (out of range, unloaded, dead and removed).
 * Times are ticks of an {@link FxClock} (the client's is {@link FxClock#CLIENT}, shared with the warning zones), never the
 * level's game time, which the server's time packet sets back now and then. The client keeps one (client.fx.FxRenderer);
 * tick it every client tick.
 *
 * <p>At most {@link #MAX_PER_ENTITY} effects per boss and {@link #MAX_TOTAL} in all: past that the one that ends soonest
 * goes first (it had the least left to show; an arena-wide whirlpool started long ago stays, a stopped one ends with its
 * fade-out), so a flood of effects (a bug, a hostile server) cannot grow without end.
 */
public final class FxStore {
    /** Ticks a stopped effect takes to fade out. */
    public static final int FADE_TICKS = 6;
    /** Client ticks an effect waits for its boss's entity before it is dropped (payload and entity in either order). */
    public static final int GONE_GRACE = 10;
    /** Most effects kept per boss, and in all; the one that ends soonest drops first. */
    public static final int MAX_PER_ENTITY = 64, MAX_TOTAL = 512;

    private static final Logger LOGGER = LogUtils.getLogger();
    /** Unknown kinds or materials are logged once per run. */
    private static boolean warnedUnknown;

    /** One running effect on this client. */
    public static final class Entry {
        public final int entity, id;
        public final Fx2.Spec spec;
        /** Clock tick it started on. */
        public final long start;
        public final int life;
        public final AABB bounds;
        /** Clock tick it was stopped on, or {@link Long#MIN_VALUE}. */
        long stoppedAt = Long.MIN_VALUE;
        int missing;
        /** The renderer's own data for this effect (looks sampled once, its quality), or null. */
        public Object cache;

        Entry(int entity, int id, Fx2.Spec spec, long start) {
            this.entity = entity;
            this.id = id;
            this.spec = spec;
            this.start = start;
            this.life = Fx2Hits.life(spec);
            this.bounds = Fx2Shapes.bounds(spec);
        }

        /** Ticks since it started at clock time {@code now} (fractional with the partial tick). */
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

        /** The clock tick it is gone on: its life's end, or its fade-out's once stopped (whichever comes first). */
        long end() {
            return stopped() ? Math.min(start + life, stoppedAt + FADE_TICKS) : start + life;
        }
    }

    private final FxClock clock;
    /** By (entity, id), in the order they came: replacing one is a lookup, not a scan. */
    private final LinkedHashMap<Long, Entry> entries = new LinkedHashMap<>();
    private final SequencedCollection<Entry> view = Collections.unmodifiableSequencedCollection(entries.sequencedValues());
    private final Map<Integer, Integer> perEntity = new HashMap<>();

    /** A store on its own clock (tests, tools): drive it with the explicit-time methods. */
    public FxStore() {
        this(new FxClock());
    }

    /** A store on {@code clock} (the client: {@link FxClock#CLIENT}). */
    public FxStore(FxClock clock) {
        this.clock = clock;
    }

    public FxClock clock() {
        return clock;
    }

    /** Applies a payload now, on this store's clock. */
    public void accept(BossFxPayload msg) {
        accept(msg, clock.ticks());
    }

    /**
     * Applies a payload at clock time {@code now}. A spec that cannot be drawn is ignored, and so is one of a kind or
     * material this version does not know (logged once).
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
                long key = key(msg.entity(), msg.id());
                remove(entries.get(key)); // sent again (a re-track): replaces, never doubles
                Entry e = new Entry(msg.entity(), msg.id(), spec, now - Math.max(0, msg.elapsed()));
                entries.put(key, e);
                int n = perEntity.merge(e.entity, 1, Integer::sum);
                if (n > MAX_PER_ENTITY) remove(endingSoonest(e.entity));
                if (entries.size() > MAX_TOTAL) remove(endingSoonest(null));
            }
            case BossFxPayload.STOP -> {
                Entry e = entries.get(key(msg.entity(), msg.id()));
                if (e != null && !e.stopped()) e.stoppedAt = now;
            }
            case BossFxPayload.CLEAR -> {
                for (Entry e : entries.values()) if (e.entity == msg.entity() && !e.stopped()) e.stoppedAt = now;
            }
            default -> { }
        }
    }

    /** One client tick now, on this store's clock. */
    public void tick(IntPredicate present) {
        tick(clock.ticks(), present);
    }

    /**
     * One client tick at clock time {@code now}: drops effects past their life, faded out after a stop, or whose entity
     * ({@code present}) has been missing for {@link #GONE_GRACE} ticks. The grace counts client ticks, so it runs on
     * while the game is frozen; lives count the clock, which stands still then.
     */
    public void tick(long now, IntPredicate present) {
        for (Iterator<Entry> it = entries.values().iterator(); it.hasNext(); ) {
            Entry e = it.next();
            boolean gone;
            if (now - e.start > e.life) gone = true;
            else if (e.stopped() && now - e.stoppedAt >= FADE_TICKS) gone = true;
            else if (present.test(e.entity)) {
                e.missing = 0;
                gone = false;
            } else {
                gone = ++e.missing > GONE_GRACE;
            }
            if (gone) {
                it.remove();
                uncount(e.entity);
            }
        }
    }

    /** The running effects, oldest arrival first (read only; changes with the next accept or tick). */
    public SequencedCollection<Entry> entries() {
        return view;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** Forgets everything (leaving a level). */
    public void clear() {
        entries.clear();
        perEntity.clear();
    }

    private void remove(Entry e) {
        if (e == null || entries.remove(key(e.entity, e.id)) == null) return;
        uncount(e.entity);
    }

    private void uncount(int entity) {
        perEntity.computeIfPresent(entity, (k, n) -> n > 1 ? n - 1 : null);
    }

    /**
     * The effect that ends soonest (of that entity, or of all for null): on its own life, or a stopped one when its
     * fade-out does ({@link Entry#end}). It has the least left to show. Among equals the first to arrive.
     */
    private Entry endingSoonest(Integer entity) {
        Entry best = null;
        for (Entry e : entries.values()) {
            if (entity != null && e.entity != entity) continue;
            if (best == null || e.end() < best.end()) best = e;
        }
        return best;
    }

    private static long key(int entity, int id) {
        return ((long) entity << 32) | (id & 0xFFFFFFFFL);
    }
}
