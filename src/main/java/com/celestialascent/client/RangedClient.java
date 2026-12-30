package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.weapons.ranged.RangedValues;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

/** The bows' and crossbows' part of a player's own movement: it is the client's in vanilla. */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class RangedClient {
    private RangedClient() {}

    /**
     * Drawing a bow of ours leaves 60 % of the walking speed, all of it with Light Step, and so does loading a crossbow with
     * Running Reload: here the input grows, before vanilla takes 0.2 of it.
     */
    @SubscribeEvent
    public static void walkWhileShooting(MovementInputUpdateEvent e) {
        float factor = RangedValues.walkFactor(e.getEntity(), e.getInput().leftImpulse, e.getInput().forwardImpulse);
        e.getInput().leftImpulse *= factor;
        e.getInput().forwardImpulse *= factor;
    }
}
