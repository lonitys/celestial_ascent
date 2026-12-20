package com.celestialascent.stars;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.ArmorAbility;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.Fx2;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Stellar set: star glide while falling, regeneration under the night sky, toggleable night vision (G); falling stars on attackers at set stage III (by night), IV (by day too, half as often); the Supernova on H at V. */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public class StellarAbilities implements ArmorAbility {
    private final Set<UUID> nightVisionOff = new HashSet<>();
    /** Falling stars: the least gap between two (ticks), under the night sky and by day (set stage IV, Daylight Stars). */
    public static final int STAR_GAP = 40, STAR_GAP_DAY = 80;
    /** Supernova (set stage V, H): reach, damage, blindness and cooldown (ticks). */
    public static final double NOVA_RADIUS = 6;
    public static final float NOVA_DAMAGE = 6;
    public static final int NOVA_BLIND = 60, NOVA_COOLDOWN = 800;
    private static final int NOVA_COLOR = 0xFFF6DC;
    private static final PlayerStamps LAST_NOVA = new PlayerStamps();
    /**
     * Monsters a Supernova blinded, and until when (game time): they take no new target meanwhile. An until more than the
     * blindness ahead of now (another world's clock) counts as none.
     */
    private static final Map<UUID, Long> BLINDED = new HashMap<>();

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
        if (key == 0) {
            nova(p);
            return;
        }
        if (key != 1) return;
        if (!nightVisionOff.remove(p.getUUID())) {
            nightVisionOff.add(p.getUUID());
            p.removeEffect(MobEffects.NIGHT_VISION);
            p.displayClientMessage(Component.translatable("message.celestialascent.night_vision_off"), true);
        } else {
            p.displayClientMessage(Component.translatable("message.celestialascent.night_vision_on"), true);
        }
    }

    /**
     * Supernova: H at set stage V of a worn Stellar set. A ring of starlight: {@link #NOVA_DAMAGE} to every monster within
     * {@link #NOVA_RADIUS} blocks, and those that are no boss blinded for {@link #NOVA_BLIND} ticks (Blindness, their target
     * dropped, no new one taken: {@link #blind}); every {@link #NOVA_COOLDOWN} ticks.
     */
    static void nova(ServerPlayer p) {
        if (ArmorSets.fullSet(p) != SetId.STELLAR || ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        if (!LAST_NOVA.ready(p, now, NOVA_COOLDOWN)) return;
        LAST_NOVA.stamp(p, now);
        BLINDED.values().removeIf(until -> stale(until, now));
        Vec3 c = p.position();
        for (LivingEntity e : AbilityTargets.monstersNear(p, c, NOVA_RADIUS)) {
            e.hurt(p.damageSources().indirectMagic(p, p), NOVA_DAMAGE);
            if (AbilityTargets.boss(e)) continue; // a boss is never blinded
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, NOVA_BLIND, 0), p);
            if (e instanceof Mob m) {
                m.setTarget(null);
                BLINDED.put(m.getUUID(), now + NOVA_BLIND);
            }
        }
        PlayerFx.send(p, Fx2.dome(c, NOVA_RADIUS, 6).height(NOVA_RADIUS * 0.5).material(Fx2.Material.LIGHT).color(NOVA_COLOR).with(Fx2.SPREAD));
        PlayerFx.send(p, Fx2.pool(c, NOVA_RADIUS, 14).inner(NOVA_RADIUS - 1.5).material(Fx2.Material.LIGHT).color(NOVA_COLOR).with(Fx2.SPREAD));
        p.serverLevel().playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE, net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, 1.6f);
    }

    /** Whether a blindness until {@code until} is over at {@code now}, or from a later clock than this world's. */
    private static boolean stale(long until, long now) {
        return until <= now || until - now > NOVA_BLIND;
    }

    /** A monster a Supernova blinded takes no new target until its blindness ends (vanilla's Blindness alone does little to a mob). */
    @SubscribeEvent
    public static void blind(LivingChangeTargetEvent e) {
        if (e.getEntity().level().isClientSide()) return;
        Long until = BLINDED.get(e.getEntity().getUUID());
        if (until == null) return;
        if (stale(until, e.getEntity().level().getGameTime())) {
            BLINDED.remove(e.getEntity().getUUID());
            return;
        }
        if (e.getNewAboutToBeSetTarget() != null) e.setCanceled(true);
    }

    private final PlayerStamps lastStar = new PlayerStamps();

    /** Set stage III: under the night sky, a falling star strikes whoever hurts you (every 2 s at most); from IV by day too (every 4 s at most). */
    @Override
    public void onHurt(ServerPlayer p, net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) {
        int stage = ArmorStages.setStage(p);
        boolean night = underNightSky(p);
        // Daylight Stars: from set stage IV a worn Stellar set calls them away from the night sky too, half as often.
        if (stage < 3 || (!night && (stage < 4 || ArmorSets.fullSet(p) != SetId.STELLAR))) return;
        if (!(e.getSource().getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker) || attacker == p) return;
        long now = p.level().getGameTime();
        if (!lastStar.ready(p, now, night ? STAR_GAP : STAR_GAP_DAY)) return;
        lastStar.stamp(p, now);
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
