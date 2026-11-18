package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import net.minecraft.gametest.framework.GameTestServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * A GameTest run starts under a clear sky. Vanilla 1.21.1's GameTestServer already clears the weather when it starts;
 * Forge 1.20.x loads its test world like a saved world, where a thunderstorm the Storm Titan started in the last run
 * would still be going (the weather cycle is off). Saying it here keeps every branch the same.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class GameTestWorld {
    private GameTestWorld() {}

    @SubscribeEvent
    public static void clearSkyAtStart(ServerStartedEvent e) {
        if (e.getServer() instanceof GameTestServer server) CoreTests.clearWeather(server.overworld());
    }
}
