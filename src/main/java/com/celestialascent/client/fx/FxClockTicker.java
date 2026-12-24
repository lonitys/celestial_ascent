package com.celestialascent.client.fx;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.FxClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Advances {@link FxClock#CLIENT} once per client tick in which the level's entities tick (not paused, not frozen by
 * {@code /tick freeze}): the clock the real effects ({@link FxRenderer}) and the warning zones count on. Its own subscriber,
 * first of the tick (highest priority), so every reader of the clock in that tick sees it already advanced, whatever
 * order the other tick handlers run in.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class FxClockTicker {
    private FxClockTicker() {}

    /** Whether the clock advanced in the current client tick (the game ran). */
    private static boolean ran;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        ran = level != null && !mc.isPaused() && level.tickRateManager().runsNormally();
        if (ran) FxClock.CLIENT.advance();
    }

    /** Whether the game ran in this client tick (the clock advanced): no new spray while frozen. */
    public static boolean ran() {
        return ran;
    }
}
