package com.celestialascent.effects;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.CAReg;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Grounded ({@code celestialascent:grounded}, spec 1.8): a ground boss's answer to a target in the air. While it lasts, a
 * player cannot glide with an elytra or fly ({@code abilities.flying}, which also stops modded flight that uses it), and
 * Slow Falling is taken away when it is applied and whenever it comes back. Creative and spectator players are never
 * affected. Enforced every tick from {@link EntityTickEvent.Post} on both sides (the server, and the client for its own
 * player, so a glide it starts stops at once instead of a tick later), not from the effect's own tick, which runs while
 * the entity's effects are being iterated and must not remove one.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class GroundedEffect extends MobEffect {
    /** Effect colour: earth brown. */
    public static final int COLOR = 0xB0703A;

    public static final DeferredHolder<MobEffect, MobEffect> GROUNDED = CAReg.MOB_EFFECTS.register("grounded", GroundedEffect::new);

    private GroundedEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }

    /** Loads the class, so the effect is queued before the registers fire. */
    public static void init() {}

    /** Creative and spectator players are never grounded. */
    public static boolean exempt(LivingEntity e) {
        return e instanceof Player p && (p.isCreative() || p.isSpectator());
    }

    /** Runs whenever the effect is applied, also when it is refreshed: Slow Falling goes. */
    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        if (!entity.level().isClientSide && !exempt(entity)) entity.removeEffect(MobEffects.SLOW_FALLING);
    }

    /** A grounded player stops gliding and flying, every tick; Slow Falling that comes back goes again. */
    @SubscribeEvent
    public static void tick(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof Player p) || !p.hasEffect(GROUNDED) || exempt(p)) return;
        if (p.isFallFlying()) p.stopFallFlying();
        if (p.getAbilities().flying) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        if (!p.level().isClientSide && p.hasEffect(MobEffects.SLOW_FALLING)) p.removeEffect(MobEffects.SLOW_FALLING);
    }
}
