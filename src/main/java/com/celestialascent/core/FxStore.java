package com.celestialascent.core;

import com.celestialascent.boss.BossFxPayload;
import com.mojang.logging.LogUtils;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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
 * stop ever comes (a chunk unload never sends one), fades out over {@link #FADE_TICKS} when stopped, eases to new ends
 * when re-aimed ({@link Entry#drawn}), and goes when its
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
    /**
     * Ticks a sheet or volume re-sent to a late joiner ({@code BossFxPayload#late}), or started with
     * {@link Fx2#FADE_IN} (the Tide's pre-rolled tsunami, a re-centred storm), takes to fade in on this client, whatever
     * its age: without it such an effect pops in at full size. A deliberate pre-roll that must stand whole at once (a
     * gravity well open as it pulls, a projectile's body, a thrown disc) does not fade in, nor does anything started at
     * age 0; beams, bolts, arcs and debris never do (an instant laser stands at full strength on its first tick).
     */
    public static final int FADE_IN_TICKS = 6;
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
        /** What it draws, with its ends as last aimed (AIM: {@link #drawn} eases toward them). */
        public Fx2.Spec spec;
        /** Clock tick it started on. */
        public final long start;
        public final int life;
        /** The box it never leaves (with the ends it is easing from, while it is re-aimed). */
        public AABB bounds;
        /**
         * The last re-aim's ease: from these ends at clock time {@code aimedAt} to {@link #spec}'s one tick later; and the
         * one before it (from {@code fromEarlier} at {@code earlierAt} to {@code fromBefore}), still drawn until
         * {@code aimedAt} when two re-aims come within a tick of each other.
         */
        Vec3 fromBefore, toBefore, fromEarlier, toEarlier;
        double aimedAt = Double.NaN, earlierAt = Double.NaN;
        /** Clock tick it was stopped on, or {@link Long#MIN_VALUE}. */
        long stoppedAt = Long.MIN_VALUE;
        /** Clock tick it first arrived on this client (kept when it is sent again), and whether it fades in from there. */
        long arrived;
        boolean fadesIn;
        /** Client ticks it has been shown (they run on while the game is frozen, the clock does not), and when it stopped. */
        int shown, shownAtStop;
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

        /**
         * The spec as drawn at clock time {@code now} (fractional): a re-aimed effect ({@link BossFxPayload#AIM}) eases its
         * ends from where they were drawn to the new ones over the tick after the one it was re-aimed in (the next tick
         * boundary, whether or not a tick ran in the same frame), so a beam re-aimed every tick turns smoothly. The server's
         * hits check the same ease ({@code Fx2Hits.beamSweepHits}).
         */
        public Fx2.Spec drawn(double now) {
            if (Double.isNaN(aimedAt) || now >= aimedAt + 1) return spec;
            if (now >= aimedAt) return spec.ends(fromBefore.lerp(spec.from(), now - aimedAt), toBefore.lerp(spec.to(), now - aimedAt));
            if (fromEarlier == null) return spec.ends(fromBefore, toBefore); // not started yet: the ends as they were
            double f = Fx2Shapes.clamp(now - earlierAt, 0, 1); // the ease before it, still running until this one starts
            return spec.ends(fromEarlier.lerp(fromBefore, f), toEarlier.lerp(toBefore, f));
        }

        /** Ticks since it started at clock time {@code now} (fractional with the partial tick). */
        public double age(double now) {
            return now - start;
        }

        /**
         * 1 while it runs, falling to 0 over {@link #FADE_TICKS} once stopped; a sheet or volume that arrived part run rises
         * from 0 over its first {@link #FADE_IN_TICKS} ticks on this client ({@link #fadesIn}).
         */
        public double fade(double now) {
            if (stoppedAt == Long.MIN_VALUE) return ramp(now, shown);
            // stopped: from the level it had reached (one stopped while it faded in goes on from there, never brighter)
            return ramp(stoppedAt, shownAtStop) * Fx2Shapes.clamp(1 - (now - stoppedAt) / FADE_TICKS, 0, 1);
        }

        /** Its fade-in at clock time {@code now} with {@code shownTicks} client ticks shown (1 when it does not fade in). */
        private double ramp(double now, int shownTicks) {
            if (!fadesIn) return 1;
            // over its first shown ticks: by the clock, or by client ticks where the game stands frozen
            double f = Fx2Shapes.clamp(Math.max(now - arrived, shownTicks) / FADE_IN_TICKS, 0, 1);
            return f * f * (3 - 2 * f);
        }

        /** Whether it fades in on this client (a sheet or volume that arrived part run: {@link #FADE_IN_TICKS}). */
        public boolean fadesIn() {
            return fadesIn;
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
                Entry old = entries.get(key);
                remove(old); // sent again (a re-track): replaces, never doubles
                Entry e = new Entry(msg.entity(), msg.id(), spec, now - Math.max(0, msg.elapsed()));
                // a pre-rolled sheet or volume fades in from where it first came (a re-send does not fade it in again)
                e.arrived = old != null ? old.arrived : now;
                e.shown = old != null ? old.shown : 0;
                e.fadesIn = old != null ? old.fadesIn : msg.elapsed() > 0 && (msg.late() || spec.has(Fx2.FADE_IN))
                        && (spec.kind().isSheet() || spec.kind() == Fx2.Kind.VOLUME);
                entries.put(key, e);
                int n = perEntity.merge(e.entity, 1, Integer::sum);
                if (n > MAX_PER_ENTITY) remove(endingSoonest(e.entity));
                if (entries.size() > MAX_TOTAL) remove(endingSoonest(null));
            }
            case BossFxPayload.STOP -> {
                Entry e = entries.get(key(msg.entity(), msg.id()));
                if (e != null && !e.stopped()) {
                    e.stoppedAt = now;
                    e.shownAtStop = e.shown;
                }
            }
            case BossFxPayload.CLEAR -> {
                for (Entry e : entries.values()) {
                    if (e.entity == msg.entity() && !e.stopped()) {
                        e.stoppedAt = now;
                        e.shownAtStop = e.shown;
                    }
                }
            }
            case BossFxPayload.AIM -> {
                Entry e = entries.get(key(msg.entity(), msg.id()));
                if (e == null || msg.spec() == null || !e.spec.kind().toIsPosition()) return;
                Fx2.Spec next = e.spec.ends(msg.spec().from(), msg.spec().to());
                if (next.problem() != null) next = next.sanitized();
                if (next == null) return;
                // The ease starts at the next tick boundary, from the ends drawn then; until then the ease before goes on.
                double at = now + 1;
                Fx2.Spec before = e.drawn(at);
                AABB box = Fx2Shapes.bounds(next).minmax(Fx2Shapes.bounds(before));
                if (!Double.isNaN(e.aimedAt) && e.aimedAt + 1 > now) { // the last ease is still drawn before the new one starts
                    e.fromEarlier = e.fromBefore;
                    e.toEarlier = e.toBefore;
                    e.earlierAt = e.aimedAt;
                    box = box.minmax(Fx2Shapes.bounds(e.spec.ends(e.fromEarlier, e.toEarlier)));
                } else {
                    e.fromEarlier = e.toEarlier = null;
                    e.earlierAt = Double.NaN;
                    box = box.minmax(Fx2Shapes.bounds(e.drawn(now)));
                }
                e.fromBefore = before.from();
                e.toBefore = before.to();
                e.aimedAt = at;
                e.spec = next;
                e.bounds = box;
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
                e.shown++;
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
