package com.celestialascent.boss;

import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A boss's real effects on the server (Fx 2.0): sends each to the players tracking the boss
 * ({@link CelestialBoss#fx}), keeps the long ones (more than {@link #LONG} ticks) to send again, with the ticks they have
 * already run, to a player who starts tracking the boss while they run, and ends them all when the boss dies or is
 * removed. Nothing is saved: like Fx displays, effects never survive a reload (a chunk unload drops the entity, its
 * clients drop the effects with it, and the boss that loads again starts with none).
 */
public final class BossFx {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** Effects longer than this (ticks) are sent again to players who start tracking the boss while they run. */
    public static final int LONG = 40;
    /**
     * Development runs remember the last payloads per boss for the GameTests ({@link #sent()}); the re-aims
     * ({@link BossFxPayload#AIM}, one a tick per re-aimed effect and player) in a log of their own ({@link #aimed()}), so a
     * beam re-aimed every tick never pushes the starts and stops a test reads out of {@link #sent()}.
     */
    private static final int LOG_SIZE = 256, AIM_LOG_SIZE = 64;

    /** One payload a boss sent (or would have sent: mock players have no channel), for tests. */
    public record Sent(UUID player, BossFxPayload payload) {}

    private final CelestialBoss boss;
    /** Every effect still running, short and long, oldest first. */
    private final List<Running> running = new ArrayList<>();
    /** The players tracking the boss (startSeenByPlayer / stopSeenByPlayer). */
    private final Set<ServerPlayer> watchers = new LinkedHashSet<>();
    private final ArrayDeque<Sent> log = FMLEnvironment.production ? null : new ArrayDeque<>();
    private final ArrayDeque<Sent> aimLog = FMLEnvironment.production ? null : new ArrayDeque<>();
    private int nextId = 1;

    BossFx(CelestialBoss boss) {
        this.boss = boss;
    }

    /** A running effect and its handle. */
    private final class Running implements Fx2.Handle {
        final int id;
        /** As sent, with its ends as last aimed ({@link #aim}). */
        Fx2.Spec spec;
        final long start;
        boolean ended;

        Running(int id, Fx2.Spec spec, long start) {
            this.id = id;
            this.spec = spec;
            this.start = start;
        }

        @Override public int id() { return id; }
        @Override public Fx2.Spec spec() { return spec; }

        @Override
        public int age() {
            return (int) (now() - start);
        }

        @Override
        public boolean running() {
            return !ended && age() < Fx2Hits.life(spec) && !boss.isRemoved();
        }

        @Override
        public void stop() {
            if (ended) return;
            ended = true;
            running.remove(this);
            for (ServerPlayer p : watchers) send(p, BossFxPayload.stop(boss.getId(), id));
        }

        /**
         * New ends ({@link Fx2.Handle#aim}): checked as a new spec would be ({@link #prepare}: throws in development,
         * dropped in production for ends outside the world border), kept for players who start tracking later, and sent
         * to those tracking now.
         */
        @Override
        public void aim(Vec3 from, Vec3 to) {
            if (!running() || !spec.kind().toIsPosition() || from == null || to == null) return;
            if (from.equals(spec.from()) && to.equals(spec.to())) return;
            Fx2.Spec next = prepare(spec.ends(from, to), boss.level().getWorldBorder(), FMLEnvironment.production);
            if (next == null) return;
            spec = next;
            watchers.removeIf(ServerPlayer::isRemoved);
            for (ServerPlayer p : watchers) send(p, BossFxPayload.aim(boss.getId(), id, next.from(), next.to()));
        }

        boolean isLong() {
            return Fx2Hits.life(spec) > LONG;
        }
    }

    /**
     * Starts an effect {@code elapsed} ticks in the past and sends it to every player tracking the boss. A spec that
     * cannot be drawn ({@link Fx2.Spec#problem}) throws in development and is logged and fixed in production (or
     * dropped if it cannot be fixed). A seed of 0 is replaced by a random one.
     */
    Fx2.Handle start(Fx2.Spec spec, int elapsed) {
        if (!(boss.level() instanceof ServerLevel) || boss.isRemoved() || spec == null) return Fx2.Handle.NONE;
        spec = prepare(spec, boss.level().getWorldBorder(), FMLEnvironment.production);
        if (spec == null) return Fx2.Handle.NONE;
        if (spec.seed() == 0) spec = spec.seed(boss.getRandom().nextLong() | 1L);
        prune();
        watchers.removeIf(ServerPlayer::isRemoved);
        int age = Math.max(0, elapsed);
        Running r = new Running(nextId++, spec, now() - age);
        running.add(r);
        for (ServerPlayer p : watchers) send(p, BossFxPayload.start(boss.getId(), r.id, spec, age));
        return r;
    }

    /**
     * The spec as it is sent, or null when it is not sent: one that cannot be drawn ({@link Fx2.Spec#problem}) throws in
     * development and is fixed ({@link Fx2.Spec#sanitized}) in production; then the world border is checked on the spec
     * as it will be sent (a fixed-up one too), throwing in development and dropping it in production; a production server
     * strips the forced quality (the showcase's side-by-side hook) so no client is made to draw past its setting.
     */
    public static Fx2.Spec prepare(Fx2.Spec spec, WorldBorder border, boolean production) {
        String problem = spec.problem();
        if (problem != null) {
            String what = "effect " + spec + ": " + problem;
            LOGGER.warn(what);
            if (!production) throw new IllegalArgumentException(what);
            spec = spec.sanitized();
            if (spec == null) return null;
        }
        if (!insideBorder(border, spec)) {
            String what = "effect " + spec + ": outside the world border";
            LOGGER.warn(what);
            if (!production) throw new IllegalArgumentException(what);
            return null;
        }
        if (production && spec.quality() != 0) spec = spec.quality(0);
        return spec;
    }

    /**
     * Whether the spec's positions lie inside the world border: {@code from}, and {@code to} for the kinds where it is a
     * position ({@link Fx2.Kind#toIsPosition}; a volume's {@code to} is its wind).
     */
    public static boolean insideBorder(WorldBorder border, Fx2.Spec spec) {
        if (!border.isWithinBounds(spec.from().x, spec.from().z)) return false;
        return !spec.kind().toIsPosition() || border.isWithinBounds(spec.to().x, spec.to().z);
    }

    /** A player starts tracking the boss: the long effects still running, each with the ticks it has run. */
    void startSeenBy(ServerPlayer p) {
        watchers.add(p);
        prune();
        for (Running r : running) {
            if (r.isLong()) send(p, BossFxPayload.startLate(boss.getId(), r.id, r.spec, r.age()));
        }
    }

    void stopSeenBy(ServerPlayer p) {
        watchers.remove(p);
    }

    /** Ends every effect on every tracking client (death, removal, a showcase reset). */
    void clear() {
        watchers.removeIf(ServerPlayer::isRemoved);
        boolean any = !running.isEmpty();
        for (Running r : running) r.ended = true;
        running.clear();
        if (any) for (ServerPlayer p : watchers) send(p, BossFxPayload.clear(boss.getId()));
    }

    /** Forgets effects past their life. */
    void prune() {
        running.removeIf(r -> {
            boolean over = r.age() >= Fx2Hits.life(r.spec);
            if (over) r.ended = true;
            return over;
        });
    }

    /** The effects still running, oldest first. */
    List<Fx2.Handle> running() {
        prune();
        return List.copyOf(running);
    }

    /** Development runs: the last payloads this boss sent but its re-aims, oldest first; empty in production. */
    List<Sent> sent() {
        return log == null ? List.of() : List.copyOf(log);
    }

    /** Development runs: the last re-aims ({@link BossFxPayload#AIM}) this boss sent, oldest first; empty in production. */
    List<Sent> aimed() {
        return aimLog == null ? List.of() : List.copyOf(aimLog);
    }

    private long now() {
        return boss.level().getGameTime();
    }

    private void send(ServerPlayer p, BossFxPayload msg) {
        ArrayDeque<Sent> into = msg.op() == BossFxPayload.AIM ? aimLog : log;
        if (into != null) {
            if (into.size() >= (into == aimLog ? AIM_LOG_SIZE : LOG_SIZE)) into.removeFirst();
            into.addLast(new Sent(p.getUUID(), msg));
        }
        if (p.connection != null && p.connection.hasChannel(BossFxPayload.TYPE)) PacketDistributor.sendToPlayer(p, msg);
    }
}
