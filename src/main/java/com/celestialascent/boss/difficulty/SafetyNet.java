package com.celestialascent.boss.difficulty;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * The safety net's hook (B1 spec §2): a boss's hit, at its final damage (after armor, enchantments, effects and the other
 * listeners), is cut to what the boss's window allows ({@link CelestialBoss#paceDamage}). It runs inside
 * {@code LivingEntity.actuallyHurt}, before the health is set, so the loot share (credited there, after the health is set)
 * counts only what got through; the 8 % per-hit cap ({@code CelestialBoss.hurt}) comes before it.
 * <p>
 * Last of all: at the lowest priority, and registered at common setup, after every {@code @EventBusSubscriber} has been
 * registered while the mods were constructed. Listeners of one priority run in the order they were registered, so the
 * other lowest-priority listeners (the Astral Seraph's ward, the Magma Titan's shell, other mods') always come first:
 * the shell takes the whole hit and breaks on schedule, and what the net holds back (the poise counts it, the shimmer
 * shows it) is measured on the hit the boss would really have lost.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class SafetyNet {
    private SafetyNet() {}

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent e) {
        e.enqueueWork(() -> NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Pre.class, SafetyNet::clamp));
    }

    /** Cuts a boss's hit to its window; anything else passes untouched. */
    public static void clamp(LivingDamageEvent.Pre e) {
        if (e.getEntity() instanceof CelestialBoss boss) e.setNewDamage(boss.paceDamage(e.getSource(), e.getNewDamage()));
    }
}
