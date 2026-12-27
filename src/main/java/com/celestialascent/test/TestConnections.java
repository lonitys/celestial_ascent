package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Set;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import software.bernie.geckolib.network.packet.EntityAnimTriggerPacket;
import software.bernie.geckolib.network.packet.StopTriggeredEntityAnimPacket;

/**
 * Lets every test player receive GeckoLib's animation triggers. A test player joins without the handshake that agrees on
 * the mods' payloads, so NeoForge throws on the first one sent to it ("Payload geckolib:entity_anim_trigger may not be
 * sent to the client!"). Whether one is sent depends on time: a test player is sent a single batch of chunks (it never
 * confirms one), and only if that batch holds the boss's chunk does it track the boss.
 * <p>
 * This mod's own payloads stay unknown to a test player: the mod asks hasChannel before it sends one, and tests check
 * what a player without the channel gets (AscendantStageTests.fourSealsRechargeAndShow).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class TestConnections {
    private TestConnections() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void joined(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !(p.getServer() instanceof GameTestServer)) return;
        var connection = p.connection.getConnection();
        if (connection.channel() instanceof EmbeddedChannel) {
            NetworkRegistry.onMinecraftRegister(connection, Set.of(EntityAnimTriggerPacket.TYPE.id(), StopTriggeredEntityAnimPacket.TYPE.id()));
        }
    }
}
