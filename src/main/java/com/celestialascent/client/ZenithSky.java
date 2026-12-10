package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.StarsSky;
import com.celestialascent.core.Travel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The Zenith's star field brightness (coordinator's answer 11): it fades to {@link StarsSky#DIM} while a First Ascendant
 * in the Stars realm is within 96 blocks of the local player (read from his synced phase: no payload), and back after.
 * Outside the Zenith it is 1 at once, so the Trial's and the Fallen Stars' sky never change. {@code FallenStarsEffects}
 * scales its stars, nebulae and fog by it.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class ZenithSky {
    private static final double REACH = 96;
    private static float factor = 1f;

    private ZenithSky() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || !Travel.ZENITH.equals(level.dimension())) {
            factor = 1f;
            return;
        }
        if (mc.isPaused()) return;
        boolean dark = false;
        for (Entity en : level.entitiesForRendering()) {
            if (StarsSky.takesTheStars(en) && en.distanceToSqr(mc.player) < REACH * REACH) {
                dark = true;
                break;
            }
        }
        factor = StarsSky.approach(factor, dark);
    }

    /** The star field's brightness now, from DIM to 1. */
    public static float factor() {
        return factor;
    }
}
