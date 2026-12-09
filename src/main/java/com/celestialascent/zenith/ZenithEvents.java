package com.celestialascent.zenith;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.SkyBinding;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The Zenith's player ticks (B3a decision G): the fall rescue first in the tick (before vanilla's void check and every
 * mod's normal-priority listener), the bound sky at its end. Player ticks run before ServerTickEvent.Post, where the
 * Trial steps its runs, so a rescued player is back in the box before the run looks.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class ZenithEvents {
    private ZenithEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void rescue(PlayerTickEvent.Pre e) {
        if (e.getEntity() instanceof ServerPlayer p) FallRescue.tick(p);
    }

    @SubscribeEvent
    public static void sky(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p) SkyBinding.tick(p);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        FallRescue.forget(e.getEntity().getUUID());
        SkyBinding.forget(e.getEntity().getUUID());
    }
}
