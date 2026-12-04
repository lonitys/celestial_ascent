package com.celestialascent.boss.ascension;

import com.celestialascent.CelestialAscent;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

/** Server to client: the highest tier the player has won at each boss (the Codex's front page). */
public record AscensionSync(Map<ResourceLocation, Integer> won) implements CustomPacketPayload {
    public static final Type<AscensionSync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ascension_sync"));
    public static final StreamCodec<ByteBuf, AscensionSync> STREAM_CODEC = ByteBufCodecs.<ByteBuf, ResourceLocation, Integer, Map<ResourceLocation, Integer>>map(
            HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.VAR_INT).map(AscensionSync::new, AscensionSync::won);

    /** The client's copy, read by the Codex. */
    public static volatile Map<ResourceLocation, Integer> clientWon = Map.of();

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(AscensionSync msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> clientWon = Map.copyOf(msg.won()));
    }
}
