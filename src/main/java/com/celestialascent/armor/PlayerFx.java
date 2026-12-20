package com.celestialascent.armor;

import com.celestialascent.boss.BossFx;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.core.Fx2;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A player ability's real effects (Fx 2.0) on the server: a spec checked as a boss's is ({@link BossFx#prepare}: a problem
 * or a spot outside the world border throws in development, is fixed or dropped in production), seeded, and sent with
 * {@link BossFxPayload#start} under the owner's entity id (the player, or an entity of its ability: a decoy, an ally) to
 * every player tracking the owner and to the owner if it is a player, each only if its connection has the channel. No
 * payload of its own. The effects are short (at most a few seconds): a player who starts tracking the owner later is not
 * sent the running ones. Development runs keep the last ones sent for the tests ({@link #sent}).
 */
public final class PlayerFx {
    private PlayerFx() {}

    /** One effect a player ability sent (or would have sent: mock players have no channel), and to whom. */
    public record Sent(int owner, int id, Fx2.Spec spec, List<UUID> to) {}

    private static final int LOG_SIZE = 256;
    private static final ArrayDeque<Sent> LOG = FMLEnvironment.production ? null : new ArrayDeque<>();
    /** Effect ids: one counter for every owner, so no two of an owner's effects share one (the client keys by both). */
    private static int nextId = 1;

    /** Starts {@code spec} under {@code owner}; returns the spec as sent, or null when it is not sent. */
    public static @Nullable Fx2.Spec send(Entity owner, Fx2.Spec spec) {
        if (!(owner.level() instanceof ServerLevel sl) || owner.isRemoved() || spec == null) return null;
        spec = BossFx.prepare(spec, sl.getWorldBorder(), FMLEnvironment.production);
        if (spec == null) return null;
        if (spec.seed() == 0) spec = spec.seed(owner.getRandom().nextLong() | 1L);
        int id = nextId++;
        if (nextId == Integer.MAX_VALUE) nextId = 1;
        BossFxPayload msg = BossFxPayload.start(owner.getId(), id, spec, 0);
        List<ServerPlayer> to = new ArrayList<>(sl.getChunkSource().chunkMap.getPlayersWatching(owner));
        if (owner instanceof ServerPlayer self && !to.contains(self)) to.add(self);
        List<UUID> names = new ArrayList<>(to.size());
        for (ServerPlayer p : to) {
            names.add(p.getUUID());
            if (p.connection != null && p.connection.hasChannel(BossFxPayload.TYPE)) PacketDistributor.sendToPlayer(p, msg);
        }
        if (LOG != null) {
            if (LOG.size() >= LOG_SIZE) LOG.removeFirst();
            LOG.addLast(new Sent(owner.getId(), id, spec, List.copyOf(names)));
        }
        return spec;
    }

    /** Development runs: the last effects sent, oldest first; empty in production. */
    public static List<Sent> sent() {
        return LOG == null ? List.of() : List.copyOf(LOG);
    }

    /** Development runs: the last effects sent under {@code owner}, oldest first. */
    public static List<Sent> sentBy(Entity owner) {
        return sent().stream().filter(s -> s.owner() == owner.getId()).toList();
    }
}
