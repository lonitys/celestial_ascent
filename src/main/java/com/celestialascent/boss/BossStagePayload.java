package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * Server to client: which boss a boss bar belongs to, its stage and whether it is exhausted (staggered), for the
 * custom boss bar; {@code announce} plays the stage banner because the boss has just evolved. Sent when the player
 * starts seeing the boss, when it evolves, and when a stagger begins or ends.
 */
public record BossStagePayload(UUID bar, ResourceLocation boss, int stage, int color, boolean announce, boolean staggered) implements CustomPacketPayload {
    public static final Type<BossStagePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "boss_stage"));
    public static final StreamCodec<ByteBuf, BossStagePayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, BossStagePayload::bar,
            ResourceLocation.STREAM_CODEC, BossStagePayload::boss,
            ByteBufCodecs.VAR_INT, BossStagePayload::stage,
            ByteBufCodecs.INT, BossStagePayload::color,
            ByteBufCodecs.BOOL, BossStagePayload::announce,
            ByteBufCodecs.BOOL, BossStagePayload::staggered,
            BossStagePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BossStagePayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> com.celestialascent.client.BossBarOverlay.accept(msg)); // only ever runs on the client
    }
}
