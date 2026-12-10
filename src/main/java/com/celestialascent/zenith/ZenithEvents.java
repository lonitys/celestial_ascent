package com.celestialascent.zenith;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.SkyBinding;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The Zenith's player ticks (B3a decision G): the fall rescue first in the tick (before vanilla's void check and every
 * mod's normal-priority listener), the bound sky at its end. Player ticks run before ServerTickEvent.Post, where the
 * Trial steps its runs, so a rescued player is back in the box before the run looks. The rescue's damage never kills
 * ({@link #neverKills}).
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

    /**
     * The rescue's {@code zenith_fall} never kills, unconditionally (Task 9 fix): late in the chain, after the mods that
     * scale the damage before it, it is held to the victim's health and absorption less one point; the Post backstop
     * ({@link #neverKillsAfter}) makes it certain. Absorption comes off after this event (NeoForge 21.1:
     * LivingDamageEvent.Pre, then the ABSORPTION reduction), so it counts as health here, and the clamp keeps it honest:
     * the absorption is spent first, as health.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void neverKills(LivingDamageEvent.Pre e) {
        if (!e.getSource().is(ZenithFallDamage.TYPE)) return;
        LivingEntity v = e.getEntity();
        float limit = Math.max(0f, v.getHealth() + v.getAbsorptionAmount() - 1f);
        if (e.getNewDamage() > limit) e.setNewDamage(limit);
    }

    /**
     * The backstop of {@link #neverKills} (Task 9 fix 2): a mod listening later at the lowest priority can still raise the
     * damage past the clamp. LivingDamageEvent.Post fires inside actuallyHurt, after the health is taken and before
     * hurt()'s death and totem check (NeoForge 21.1), so a {@code zenith_fall} that took the victim to 0 or below sets its
     * health back to 1 there, and the fall never kills.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void neverKillsAfter(LivingDamageEvent.Post e) {
        if (e.getSource().is(ZenithFallDamage.TYPE) && e.getEntity().getHealth() <= 0f) e.getEntity().setHealth(1f);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        FallRescue.forget(e.getEntity().getUUID());
        SkyBinding.forget(e.getEntity().getUUID());
    }
}
