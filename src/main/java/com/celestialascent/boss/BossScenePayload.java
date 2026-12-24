package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: a boss scene starts (or is already running) for this player, who stands within
 * {@link CelestialBoss#SCENE_RADIUS} of the boss: letterbox bars and a title card for {@code length} more ticks
 * (client.SceneOverlay). Sent at the start of every scene, and with the time left to a player who starts seeing the
 * boss during one. Only sent while cinematic scenes are on ({@code fights.cinematicScenes}). Its own payload because
 * {@link BossStagePayload} already has more fields than a StreamCodec composite takes (six).
 *
 * @param entity the boss's entity id
 * @param boss   the boss's id (its name, epithet and accent colour), so the card works before the entity is known
 * @param scene  {@link BossScene} ordinal
 * @param stage  the boss's stage index (0 to 2) when the scene starts: a TRANSITION's new stage
 * @param length ticks the scene still lasts
 * @param tier   the boss's Ascension tier (1 to 5): the intro card's tier line from II on (B2a)
 */
public record BossScenePayload(int entity, ResourceLocation boss, int scene, int stage, int length, int tier) implements CustomPacketPayload {
    public static final Type<BossScenePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "boss_scene"));
    public static final StreamCodec<ByteBuf, BossScenePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BossScenePayload::entity,
            ResourceLocation.STREAM_CODEC, BossScenePayload::boss,
            ByteBufCodecs.VAR_INT, BossScenePayload::scene,
            ByteBufCodecs.VAR_INT, BossScenePayload::stage,
            ByteBufCodecs.VAR_INT, BossScenePayload::length,
            ByteBufCodecs.VAR_INT, BossScenePayload::tier,
            BossScenePayload::new);

    public BossScene sceneType() {
        return BossScene.byId(scene);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BossScenePayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> com.celestialascent.client.SceneOverlay.accept(msg)); // only ever runs on the client
    }
}
