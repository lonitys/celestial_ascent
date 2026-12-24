package com.celestialascent.ruins;

import com.celestialascent.core.CAReg;
import com.celestialascent.guide.LoreEntries;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Which inscriptions each player has read (lore tablets, {@link LoreTabletBlock}): saved with the player, kept on death,
 * synced to their client for the codex's inscriptions chapter ({@link LoreEntries#expand}).
 */
public final class Lore {
    private Lore() {}

    /** A player's read inscriptions, in the order read. */
    public static final class Read {
        public static final Codec<Read> CODEC = Codec.STRING.listOf().xmap(Read::new, r -> new ArrayList<>(r.ids));
        private final Set<String> ids;

        Read(List<String> ids) {
            this.ids = new LinkedHashSet<>(ids);
        }

        public Set<String> ids() {
            return Collections.unmodifiableSet(ids);
        }
    }

    public static final Supplier<AttachmentType<Read>> TYPE = CAReg.ATTACHMENTS.register("lore",
            () -> AttachmentType.builder(() -> new Read(List.of())).serialize(Read.CODEC).copyOnDeath().build());

    public static Set<String> read(Player player) {
        return player.getData(TYPE).ids();
    }

    public static boolean has(Player player, String id) {
        return player.getData(TYPE).ids.contains(id);
    }

    /** Records that the player read an inscription; true the first time. Unknown ids are ignored (false). */
    public static boolean unlock(ServerPlayer player, String id) {
        if (LoreEntries.get(id) == null) return false;
        Read r = player.getData(TYPE);
        boolean added = r.ids.add(id);
        if (added) player.setData(TYPE, r); // marks the attachment for saving
        return added;
    }

    /** Forgets every inscription (debug, showcase). */
    public static void clear(ServerPlayer player) {
        player.setData(TYPE, new Read(List.of()));
    }

    /** Sends the player's read inscriptions to their client; a non-empty {@code open} opens the codex at that one. */
    public static void sync(ServerPlayer player, String open) {
        if (player.connection == null || !player.connection.hasChannel(Sync.TYPE)) return; // mock players, vanilla clients
        PacketDistributor.sendToPlayer(player, new Sync(new ArrayList<>(read(player)), open));
    }

    /** Server to client: the read inscriptions, and the one to show now ("" for none). */
    public record Sync(List<String> read, String open) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(com.celestialascent.CelestialAscent.MODID, "lore_sync"));
        public static final StreamCodec<ByteBuf, Sync> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Sync::read, ByteBufCodecs.STRING_UTF8, Sync::open, Sync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        /** Client copy, read by the codex. */
        public static volatile Set<String> clientRead = Set.of();

        public static void handle(Sync msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                clientRead = Set.copyOf(msg.read());
                if (!msg.open().isEmpty()) com.celestialascent.client.GuideScreen.openLore(msg.open()); // only ever runs on the client
            });
        }
    }
}
