package com.celestialascent.stars;

import com.celestialascent.armor.ArmorAbility;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Stellar set: star glide while falling, regeneration under the night sky, toggleable night vision (G). */
public class StellarAbilities implements ArmorAbility {
    private final Set<UUID> nightVisionOff = new HashSet<>();

    public static boolean underNightSky(ServerPlayer p) {
        var level = p.serverLevel();
        return com.celestialascent.core.Travel.starryNight(level.dimension())
                || (Stars.nightSky(level) && level.canSeeSky(p.blockPosition().above()));
    }

    @Override
    public void tick(ServerPlayer p) {
        if (!p.onGround() && !p.isShiftKeyDown() && p.getDeltaMovement().y < -0.35 && !p.getAbilities().flying) {
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 0, true, false, true));
        }
        if (p.tickCount % 40 == 0 && underNightSky(p)) {
            int amp = com.celestialascent.armor.ArmorStages.setStage(p) >= 2 ? 1 : 0;
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, amp, true, false, true));
        }
        if (!nightVisionOff.contains(p.getUUID())) {
            MobEffectInstance nv = p.getEffect(MobEffects.NIGHT_VISION);
            if (nv == null || nv.getDuration() < 240) p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, true, false, true));
        }
    }

    @Override
    public void onKey(ServerPlayer p, int key) {
        if (key != 1) return;
        if (!nightVisionOff.remove(p.getUUID())) {
            nightVisionOff.add(p.getUUID());
            p.removeEffect(MobEffects.NIGHT_VISION);
            p.displayClientMessage(Component.translatable("message.celestialascent.night_vision_off"), true);
        } else {
            p.displayClientMessage(Component.translatable("message.celestialascent.night_vision_on"), true);
        }
    }

    private final java.util.Map<UUID, Long> lastStar = new java.util.HashMap<>();

    /** Set stage III: under the night sky, a falling star strikes whoever hurts you (every 2 s at most). */
    @Override
    public void onHurt(ServerPlayer p, net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) {
        if (com.celestialascent.armor.ArmorStages.setStage(p) < 3 || !underNightSky(p)) return;
        if (!(e.getSource().getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker) || attacker == p) return;
        long now = p.level().getGameTime();
        if (now - lastStar.getOrDefault(p.getUUID(), -1000L) < 40) return;
        lastStar.put(p.getUUID(), now);
        var level = p.serverLevel();
        var at = attacker.position();
        com.celestialascent.core.Fx.fall(level, at, Stars.STAR_CRYSTAL.get().defaultBlockState(), 1.0f, 12f, 10);
        com.celestialascent.core.Scheduler.later(level, 10, () -> {
            if (!attacker.isAlive()) return;
            attacker.hurt(p.damageSources().indirectMagic(p, p), 8);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.WAX_ON, at.x, at.y + 1, at.z, 25, 0.5, 0.6, 0.5, 0.3);
            level.playSound(null, attacker.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_CLUSTER_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1f, 1.2f);
        });
    }

    @Override
    public void onUnequip(ServerPlayer p) {
        p.removeEffect(MobEffects.NIGHT_VISION);
    }

    /**
     * The Stellar 2-piece (spec §2.1): slow falling while sneaking in the air and falling. Never while Grounded
     * (GroundedEffect removes slow falling on every refresh, so it would flicker) nor in creative flight. Idle while the
     * full Stellar set is worn: its glide works while not sneaking, so sneaking is how its wearer drops fast, which the slow
     * fall would take away (the set's tooltip and the Codex say "sneak to drop").
     */
    public static class TwoPiece implements ArmorAbility {
        @Override
        public void tick(ServerPlayer p) {
            if (com.celestialascent.armor.ArmorSets.fullSet(p) == com.celestialascent.armor.SetId.STELLAR) return;
            if (!p.onGround() && p.isShiftKeyDown() && p.getDeltaMovement().y < 0 && !p.getAbilities().flying
                    && !p.hasEffect(com.celestialascent.effects.GroundedEffect.GROUNDED)) {
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 0, true, false, true));
            }
        }
    }
}
