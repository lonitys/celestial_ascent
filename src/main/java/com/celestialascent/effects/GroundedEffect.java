package com.celestialascent.effects;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.CAReg;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Grounded ({@code celestialascent:grounded}, spec 1.8): a ground boss's answer to a target in the air. While it lasts:
 * <ul>
 * <li>a player cannot glide with an elytra or fly ({@code abilities.flying}, which also stops modded flight that uses
 *     it);</li>
 * <li>Slow Falling is taken away when it is applied and whenever it comes back, except while a flier floats down to safe
 *     ground ({@link #allowSlowFalling}: its pull would have brought it down in lava or the void);</li>
 * <li>a fall never counts for more than {@link #MAX_FALL} blocks, for any living thing that has it, so being pulled out
 *     of the sky hurts ({@code MAX_FALL - 3} points, 4 hearts, before armour and Feather Falling) but does not kill a
 *     healthy player.</li>
 * </ul>
 * Creative and spectator players are never affected. Enforced every tick from {@link EntityTickEvent.Post} on both
 * sides (the server, and the client for its own player, so a glide it starts stops at once instead of a tick later),
 * not from the effect's own tick, which runs while the entity's effects are being iterated and must not remove one.
 * The fall is clamped there on the server, and the landing itself is capped through {@link LivingFallEvent}, so the
 * last tick of a fast fall cannot add to it.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class GroundedEffect extends MobEffect {
    /** Effect colour: earth brown. */
    public static final int COLOR = 0xB0703A;
    /** The most a fall counts for while grounded (blocks): 8 points (4 hearts) of landing damage. */
    public static final float MAX_FALL = 11;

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

    /** A safe descent still in the air renews its Slow Falling and Grounded once its Slow Falling is down to this many ticks. */
    public static final int DESCENT_RENEW_AT = 20;
    /** ... to this many ticks. */
    public static final int DESCENT_RENEW = 100;
    /** Marks a grounded living thing in a safe descent ({@link #allowSlowFalling}); saved with it. */
    private static final String SAFE_DESCENT = CelestialAscent.MODID + ":safe_descent";

    /**
     * Starts a safe descent: {@code e} keeps Slow Falling although it is grounded, a flier whose pull would bring it
     * down in lava or the void floating down instead ({@code BossAi.groundTarget}). It lasts until it is down (Slow
     * Falling and the descent end then), its Slow Falling goes another way, or the next anti-air hit decides afresh;
     * not by time, so it holds also while the entity is not ticked.
     */
    public static void allowSlowFalling(LivingEntity e) {
        e.getPersistentData().putBoolean(SAFE_DESCENT, true);
    }

    /** Ends a safe descent: Slow Falling goes again while it is grounded. */
    public static void endSafeDescent(LivingEntity e) {
        e.getPersistentData().remove(SAFE_DESCENT);
    }

    /** Whether {@code e} is in a safe descent and keeps Slow Falling while grounded ({@link #allowSlowFalling}). */
    public static boolean slowFallingAllowed(LivingEntity e) {
        return e.getPersistentData().getBoolean(SAFE_DESCENT);
    }

    /** Runs whenever the effect is applied, also when it is refreshed: Slow Falling goes (unless it is allowed). */
    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        if (!entity.level().isClientSide && !exempt(entity) && !slowFallingAllowed(entity)) entity.removeEffect(MobEffects.SLOW_FALLING);
    }

    /**
     * Every tick of a grounded living thing: its fall is clamped (server), Slow Falling that comes back goes again unless
     * it is allowed (server), and a player stops gliding and flying. A safe descent (Slow Falling allowed): once down (on
     * the ground, in water or lava) its Slow Falling goes and the descent ends; still in the air with its Slow Falling
     * nearly out, both it and Grounded are renewed ({@link #DESCENT_RENEW} ticks), so it never ends mid-air; its Slow
     * Falling gone another way (milk), the descent ends.
     */
    @SubscribeEvent
    public static void tick(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof LivingEntity living) || !living.hasEffect(GROUNDED) || exempt(living)) return;
        if (!living.level().isClientSide) {
            if (living.fallDistance > MAX_FALL) living.fallDistance = MAX_FALL;
            MobEffectInstance slow = living.getEffect(MobEffects.SLOW_FALLING);
            if (slow == null) {
                if (slowFallingAllowed(living)) endSafeDescent(living);
            } else {
                if (!slowFallingAllowed(living)) {
                    living.removeEffect(MobEffects.SLOW_FALLING);
                } else if (living.onGround() || living.isInWater() || living.isInLava()) {
                    living.removeEffect(MobEffects.SLOW_FALLING);
                    endSafeDescent(living);
                } else if (slow.getDuration() <= DESCENT_RENEW_AT) {
                    living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, DESCENT_RENEW, 0, false, false, true));
                    MobEffectInstance grounded = living.getEffect(GROUNDED);
                    if (grounded == null || grounded.getDuration() < DESCENT_RENEW) {
                        living.addEffect(new MobEffectInstance(GROUNDED, DESCENT_RENEW, 0, false, false, true));
                    }
                }
            }
        }
        if (!(living instanceof Player p)) return;
        if (p.isFallFlying()) p.stopFallFlying();
        if (p.getAbilities().flying) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
    }

    /** A grounded landing counts for {@link #MAX_FALL} blocks at most. */
    @SubscribeEvent
    public static void onFall(LivingFallEvent e) {
        LivingEntity living = e.getEntity();
        if (!living.level().isClientSide && living.hasEffect(GROUNDED) && !exempt(living) && e.getDistance() > MAX_FALL) {
            e.setDistance(MAX_FALL);
        }
    }
}
