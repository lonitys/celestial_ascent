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
 * The hook of a boss's final damage step (B1 spec §2): a boss's hit, at its final damage (after armor, enchantments,
 * effects and the other listeners), goes through {@link CelestialBoss#finalDamage}: the bonus of the attacker's build, the
 * boss's own cut (the Astral Seraph's ward, the Magma Titan's shell), then the safety net's window. Their order is
 * structural, inside that one method. It runs inside {@code LivingEntity.actuallyHurt}, before the health is set, so the loot share (credited
 * there, after the health is set) counts only what got through; the 8 % per-hit cap ({@code CelestialBoss.hurt})
 * comes before it.
 * <p>
 * Against other mods' listeners the place is best effort: the lowest priority, and registered from common setup's work
 * queue. Listeners of one priority run in the order they were registered, so the step comes after every lowest-priority
 * listener registered before that queue runs: every {@code @EventBusSubscriber} (injected as the mods are constructed),
 * and those added in a mod's constructor or directly in its common setup handler. One that another mod registers later
 * (in its own queued work, at load complete or at server start) may run after it.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class SafetyNet {
    private SafetyNet() {}

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent e) {
        e.enqueueWork(() -> NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Pre.class, SafetyNet::clamp));
    }

    /** A boss's hit through its final damage step ({@link CelestialBoss#finalDamage}); anything else is untouched. */
    public static void clamp(LivingDamageEvent.Pre e) {
        if (e.getEntity() instanceof CelestialBoss boss) {
            e.setNewDamage(boss.finalDamage(e.getSource(), e.getNewDamage()));
        }
    }
}
