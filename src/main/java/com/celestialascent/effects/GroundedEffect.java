package com.celestialascent.effects;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.SafePush;
import com.celestialascent.core.CAReg;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Grounded ({@code celestialascent:grounded}, spec 1.8): a ground boss's answer to a target in the air. While it lasts:
 * <ul>
 * <li>a player cannot glide with an elytra or fly ({@code abilities.flying}, which also stops modded flight that uses
 *     it);</li>
 * <li>Slow Falling is taken away when it is applied and whenever it comes back, except in a safe descent: a flier whose
 *     pull would have brought it down in lava or the void floats down instead, to safe ground ({@link #allowSlowFalling})
 *     or, with none in reach, as long as it is in the air ({@link #allowFloating});</li>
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

    /**
     * Stops a player's glide and flight (either side), as Grounded does every tick; true if either was on. The bound sky of
     * the Zenith (B3a, ascendant.SkyBinding) uses it too, without the effect itself (milk would clear it).
     */
    public static boolean stopFlight(Player p) {
        boolean was = false;
        if (p.isFallFlying()) {
            p.stopFallFlying();
            was = true;
        }
        if (p.getAbilities().flying) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            was = true;
        }
        return was;
    }

    /**
     * A safe descent still in the air renews its Slow Falling (and, toward safe ground, Grounded) once its Slow Falling is
     * down to this many ticks.
     */
    public static final int DESCENT_RENEW_AT = 20;
    /** ... to this many ticks. */
    public static final int DESCENT_RENEW = 100;
    /**
     * Marks a living thing in a safe descent, saved with it: {@link #TO_GROUND} ({@link #allowSlowFalling}) or
     * {@link #FLOATING} ({@link #allowFloating}); absent (0) when it is in none.
     */
    private static final String SAFE_DESCENT = CelestialAscent.MODID + ":safe_descent";
    /** {@link #SAFE_DESCENT}: steered toward safe ground; Slow Falling and Grounded are renewed until it is down. */
    private static final byte TO_GROUND = 1;
    /** {@link #SAFE_DESCENT}: no safe ground in reach; only Slow Falling is renewed, Grounded ends at its normal time. */
    private static final byte FLOATING = 2;

    /**
     * Starts a safe descent toward safe ground: {@code e} keeps Slow Falling although it is grounded, a flier whose pull
     * would bring it down in lava or the void floating down to safe ground instead ({@code BossAi.groundTarget}), and
     * stays grounded until it is down. It lasts until it is down (Slow Falling and the descent end then), its Slow
     * Falling or Grounded is removed or runs out (milk, {@code /effect clear}, a totem; {@link #onRemoved},
     * {@link #onExpired}), its player turns creative or spectator, or the next anti-air hit decides afresh; not by time,
     * so it holds also while the entity is not ticked. No saved descent is left behind.
     */
    public static void allowSlowFalling(LivingEntity e) {
        e.getPersistentData().putByte(SAFE_DESCENT, TO_GROUND);
    }

    /**
     * Starts a floating descent: as {@link #allowSlowFalling}, for a flier with no safe ground in reach. Its Slow Falling
     * is renewed while it is in the air, but Grounded is not: it ends at its normal time, so the flier can glide or fly
     * away (never kill through the void), and the descent outlives it (Grounded removed still ends it). The descent also
     * ends as soon as it glides or flies again; the boss's flying rule answers that.
     */
    public static void allowFloating(LivingEntity e) {
        e.getPersistentData().putByte(SAFE_DESCENT, FLOATING);
    }

    /** Ends a safe descent: Slow Falling goes again while it is grounded. */
    public static void endSafeDescent(LivingEntity e) {
        e.getPersistentData().remove(SAFE_DESCENT);
    }

    /** Whether {@code e} is in a safe descent and keeps Slow Falling while grounded ({@link #allowSlowFalling}, {@link #allowFloating}). */
    public static boolean slowFallingAllowed(LivingEntity e) {
        return descent(e) != 0;
    }

    /** Whether {@code e} is in a floating descent ({@link #allowFloating}): no safe ground was in reach. */
    public static boolean floating(LivingEntity e) {
        return descent(e) == FLOATING;
    }

    /** {@code e}'s safe descent: {@link #TO_GROUND}, {@link #FLOATING}, or 0 for none. */
    private static byte descent(LivingEntity e) {
        return e.getPersistentData().getByte(SAFE_DESCENT);
    }

    /** Runs whenever the effect is applied, also when it is refreshed: Slow Falling goes (unless it is allowed). */
    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        if (!entity.level().isClientSide && !exempt(entity) && !slowFallingAllowed(entity)) entity.removeEffect(MobEffects.SLOW_FALLING);
    }

    /**
     * Every tick of a grounded living thing: its fall is clamped (server) and a player stops gliding and flying. Then, on
     * the server, for one that is grounded or has Slow Falling: Slow Falling that comes back to a grounded one goes again
     * unless it is in a safe descent, and a safe descent goes on or ends ({@link #descentTick}). A creative or spectator
     * player is left alone, but loses its safe descent (it turned creative mid-descent).
     */
    @SubscribeEvent
    public static void tick(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof LivingEntity living)) return;
        boolean grounded = living.hasEffect(GROUNDED);
        if (exempt(living)) {
            if (!living.level().isClientSide && (grounded || living.hasEffect(MobEffects.SLOW_FALLING)) && slowFallingAllowed(living)) {
                endSafeDescent(living);
            }
            return;
        }
        if (grounded) {
            if (!living.level().isClientSide && living.fallDistance > MAX_FALL) living.fallDistance = MAX_FALL;
            if (living instanceof Player p) stopFlight(p);
        }
        if (!living.level().isClientSide && (grounded || living.hasEffect(MobEffects.SLOW_FALLING))) descentTick(living, grounded);
    }

    /**
     * A tick of a safe descent, after Grounded has stopped any glide or flight. Not in one: a grounded thing loses Slow
     * Falling. In one: once down (on the ground, in water or lava; or riding, as a passenger is never on the ground; or
     * no longer falling at all, {@link SafePush#falls}) its Slow Falling goes and the descent ends; gliding or
     * flying again (only possible once Grounded has lapsed: a floating descent) ends it too, leaving what is left of its
     * Slow Falling; still in the air with its Slow Falling nearly out, it is renewed ({@link #DESCENT_RENEW} ticks), and
     * toward safe ground Grounded with it, so neither ends mid-air (a floating descent lets Grounded end at its normal
     * time); its Slow Falling gone another way (milk), the descent ends.
     */
    private static void descentTick(LivingEntity living, boolean grounded) {
        MobEffectInstance slow = living.getEffect(MobEffects.SLOW_FALLING);
        byte descent = descent(living);
        if (descent == 0) {
            if (grounded && slow != null) living.removeEffect(MobEffects.SLOW_FALLING);
        } else if (slow == null) {
            endSafeDescent(living);
        } else if (living.onGround() || living.isInWater() || living.isInLava() || living.isPassenger() || !SafePush.falls(living)) {
            living.removeEffect(MobEffects.SLOW_FALLING);
            endSafeDescent(living);
        } else if (living.isFallFlying() || living instanceof Player p && p.getAbilities().flying) {
            endSafeDescent(living);
        } else if (slow.getDuration() <= DESCENT_RENEW_AT) {
            living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, DESCENT_RENEW, 0, false, false, true));
            MobEffectInstance g = living.getEffect(GROUNDED);
            if (descent == TO_GROUND && (g == null || g.getDuration() < DESCENT_RENEW)) {
                living.addEffect(new MobEffectInstance(GROUNDED, DESCENT_RENEW, 0, false, false, true));
            }
        }
    }

    /**
     * Grounded or Slow Falling removed (by itself, milk, {@code /effect clear}, a totem) ends a safe descent, so none is
     * left saved. After the other listeners: a removal one of them cancels changes nothing.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRemoved(MobEffectEvent.Remove e) {
        MobEffect effect = e.getEffect().value();
        if (!e.getEntity().level().isClientSide && (effect == GROUNDED.get() || effect == MobEffects.SLOW_FALLING.value())) {
            endSafeDescent(e.getEntity());
        }
    }

    /**
     * Slow Falling running out ends a safe descent, and so does Grounded running out under a descent toward safe ground
     * (a longer Slow Falling of its own stays); a floating descent outlives Grounded's normal end on purpose
     * ({@link #allowFloating}). After the other listeners: an expiry one of them cancels changes nothing.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onExpired(MobEffectEvent.Expired e) {
        MobEffectInstance instance = e.getEffectInstance();
        LivingEntity living = e.getEntity();
        if (instance == null || living.level().isClientSide) return;
        MobEffect effect = instance.getEffect().value();
        if (effect == MobEffects.SLOW_FALLING.value() || effect == GROUNDED.get() && !floating(living)) endSafeDescent(living);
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
