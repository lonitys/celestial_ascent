package com.celestialascent.trial;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The Trial's listeners (B2b decision J): the tick, deaths; later the respawn, login and logout, the stop, the no-building rule. */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class TrialEvents {
    private TrialEvents() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post e) {
        TrialFlow.tick(e.getServer());
    }

    /** Last, and only if no listener cancelled the death: a rush boss's death is noted by its run. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof CelestialBoss boss && boss.inRush()) TrialFlow.onBossDeath(boss);
    }
}
