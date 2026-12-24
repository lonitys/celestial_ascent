package com.celestialascent.armor;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossFx;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A player ability's real effects (Fx 2.0) on the server: a part with a spot past the world border (either end of a line)
 * is left out here, for every ability ({@link BossFx#insideBorder}: a debug line in development, nothing in production),
 * so no ability checks the border itself; the rest is checked as a boss's is ({@link BossFx#prepare}: a problem throws
 * in development, is fixed or dropped in production), seeded, and sent with
 * {@link BossFxPayload#start} under the owner's entity id (the player, or an entity of its ability: a decoy, an ally) to
 * every player tracking the owner and to the owner if it is a player, each only if its connection has the channel; fake
 * players (NeoForge's FakePlayer, which has no channel to ask) are never receivers. No payload of its own.
 *
 * <p>The effects are short, at most {@link #MAX_LIFE} ticks ({@link Fx2Hits#life}): a player who starts tracking the owner
 * later is not sent the running ones. A longer one throws in development, so its GameTest catches it. A boss is never an
 * owner: its own BossFx ids start at 1 under its entity id too, so the two would replace and stop each other's effects on
 * the client; one throws in development and is dropped in production.
 *
 * <p>Development runs keep the last {@link #LOG_SIZE} effects of each owner for the tests ({@link #sentBy}), emptied when
 * the owner leaves its level for good (logout, death, discard, unload).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class PlayerFx {
    private PlayerFx() {}

    /** One effect a player ability sent (or would have sent: mock players have no channel), and to whom. */
    public record Sent(int owner, int id, Fx2.Spec spec, List<UUID> to) {}

    /** The longest a player ability's effect may last, in ticks: 3 s. */
    public static final int MAX_LIFE = 60;
    private static final int LOG_SIZE = 256;
    private static final Logger LOGGER = LogUtils.getLogger();
    /** Development runs: each owner's last effects, by its UUID; null in production. */
    private static final Map<UUID, ArrayDeque<Sent>> LOG = FMLEnvironment.production ? null : new HashMap<>();
    /** Effect ids: one counter for every owner, so no two of an owner's effects share one (the client keys by both). */
    private static int nextId = 1;

    /** Starts {@code spec} under {@code owner}; returns the spec as sent, or null when it is not sent. */
    public static @Nullable Fx2.Spec send(Entity owner, Fx2.Spec spec) {
        if (owner instanceof CelestialBoss) {
            if (!FMLEnvironment.production) throw new IllegalArgumentException("a boss is no PlayerFx owner: " + owner);
            return null;
        }
        if (!(owner.level() instanceof ServerLevel sl) || owner.isRemoved() || spec == null) return null;
        // A part past the world border is left out, whatever placed it there: a rim 5 blocks off its owner, a spark on a
        // target's head, a bolt on a struck monster, an owner standing outside the border. A spec with a problem goes on
        // to BossFx.prepare, whose guards it is for.
        if (spec.problem() == null && !BossFx.insideBorder(sl.getWorldBorder(), spec)) {
            if (!FMLEnvironment.production) LOGGER.debug("PlayerFx: {} left out, past the world border", spec);
            return null;
        }
        spec = BossFx.prepare(spec, sl.getWorldBorder(), FMLEnvironment.production);
        if (spec == null) return null;
        if (!FMLEnvironment.production && Fx2Hits.life(spec) > MAX_LIFE) {
            throw new IllegalArgumentException("a player effect lasts " + Fx2Hits.life(spec) + " ticks, more than " + MAX_LIFE);
        }
        if (spec.seed() == 0) spec = spec.seed(owner.getRandom().nextLong() | 1L);
        int id = nextId++;
        if (nextId == Integer.MAX_VALUE) nextId = 1;
        BossFxPayload msg = BossFxPayload.start(owner.getId(), id, spec, 0);
        List<ServerPlayer> to = new ArrayList<>(sl.getChunkSource().chunkMap.getPlayersWatching(owner));
        if (owner instanceof ServerPlayer self && !(self instanceof FakePlayer) && !to.contains(self)) to.add(self);
        List<UUID> names = new ArrayList<>(to.size());
        for (ServerPlayer p : to) {
            if (p instanceof FakePlayer) continue; // its connection has no channel: hasChannel would throw
            names.add(p.getUUID());
            if (p.connection != null && p.connection.hasChannel(BossFxPayload.TYPE)) PacketDistributor.sendToPlayer(p, msg);
        }
        if (LOG != null) {
            ArrayDeque<Sent> mine = LOG.computeIfAbsent(owner.getUUID(), u -> new ArrayDeque<>());
            if (mine.size() >= LOG_SIZE) mine.removeFirst();
            mine.addLast(new Sent(owner.getId(), id, spec, List.copyOf(names)));
        }
        return spec;
    }

    /** Development runs: the last effects sent under {@code owner}, oldest first; empty in production. */
    public static List<Sent> sentBy(Entity owner) {
        ArrayDeque<Sent> mine = LOG == null ? null : LOG.get(owner.getUUID());
        return mine == null ? List.of() : List.copyOf(mine);
    }

    /** An owner gone from the server (logout, death, discard, unload; not a change of dimension) takes its log along. */
    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent e) {
        if (LOG == null || e.getLevel().isClientSide()) return;
        Entity gone = e.getEntity();
        if (gone.getRemovalReason() != Entity.RemovalReason.CHANGED_DIMENSION) LOG.remove(gone.getUUID());
    }
}
