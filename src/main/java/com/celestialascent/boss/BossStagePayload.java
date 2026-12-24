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
 * Server to client: which boss a boss bar belongs to, its stage, whether it is exhausted (staggered), whether the server
 * plays Modpack Finale (B1: a star after the name), its Ascension tier (B2a: a numeral after the name and the star) and
 * whether it rages (B2a: a red fill), for the custom boss bar; {@code announce} plays the stage banner because the boss has
 * just evolved. Sent when the player starts seeing the boss, when it evolves, when a stagger begins or ends, when the
 * preset or its tier changes and when its rage begins. The four flags travel in one byte, the tier as a VarInt.
 */
public record BossStagePayload(UUID bar, ResourceLocation boss, int stage, int color, boolean announce, boolean staggered,
                               boolean finale, int tier, boolean rage) implements CustomPacketPayload {
    public static final Type<BossStagePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "boss_stage"));
    public static final StreamCodec<ByteBuf, BossStagePayload> STREAM_CODEC = StreamCodec.of(BossStagePayload::write, BossStagePayload::read);

    private static void write(ByteBuf buf, BossStagePayload m) {
        UUIDUtil.STREAM_CODEC.encode(buf, m.bar);
        ResourceLocation.STREAM_CODEC.encode(buf, m.boss);
        ByteBufCodecs.VAR_INT.encode(buf, m.stage);
        ByteBufCodecs.INT.encode(buf, m.color);
        buf.writeByte((m.announce ? 1 : 0) | (m.staggered ? 2 : 0) | (m.finale ? 4 : 0) | (m.rage ? 8 : 0));
        ByteBufCodecs.VAR_INT.encode(buf, m.tier);
    }

    private static BossStagePayload read(ByteBuf buf) {
        UUID bar = UUIDUtil.STREAM_CODEC.decode(buf);
        ResourceLocation boss = ResourceLocation.STREAM_CODEC.decode(buf);
        int stage = ByteBufCodecs.VAR_INT.decode(buf);
        int color = ByteBufCodecs.INT.decode(buf);
        int flags = buf.readByte();
        int tier = ByteBufCodecs.VAR_INT.decode(buf);
        return new BossStagePayload(bar, boss, stage, color, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, tier, (flags & 8) != 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BossStagePayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> com.celestialascent.client.BossBarOverlay.accept(msg)); // only ever runs on the client
    }
}
