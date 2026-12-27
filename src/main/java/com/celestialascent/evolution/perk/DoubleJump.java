package com.celestialascent.evolution.perk;

import com.celestialascent.CelestialAscent;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client to server: a wearer of Double Jump boots pressed the jump key in the air (client.DoubleJumpClient). It carries
 * nothing: the server checks everything itself (BootsPerks.doubleJump), on its own thread.
 */
public record DoubleJump() implements CustomPacketPayload {
    public static final DoubleJump INSTANCE = new DoubleJump();
    public static final Type<DoubleJump> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "double_jump"));
    public static final StreamCodec<ByteBuf, DoubleJump> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(DoubleJump msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) BootsPerks.doubleJump(p);
        });
    }
}
