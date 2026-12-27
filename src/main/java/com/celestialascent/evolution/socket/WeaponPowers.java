package com.celestialascent.evolution.socket;

import com.celestialascent.armor.PlayerFx;
import com.celestialascent.boss.SafePush;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Scheduler;
import com.celestialascent.evolution.build.Hit;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.stars.StellarAbilities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The boss powers a splitter gives in a weapon's socket, the multitool's too (spec §4.2; decisions F, B.4, B.5, B.12,
 * B.14): only from the main hand, every value times the counted copies. The damage powers are queries the dispatch asks
 * for melee hits only (percent, pierce, lifesteal: inside +30 % and 5 % against a boss or a player); the on-hit powers act
 * on the main target of a hit that dealt damage (afterHit): never a slow, a blind or a push on a boss or a realm seal
 * (Hit.boss; a player gets them); fire and lightning reach one. The Ender Colossus's reach is the table's item modifier, so
 * it has no entry here. Two extras land the tick after the hit: the Storm bolt (a side hit on the target being hit, from inside its own
 * hurt, could kill it there and fire its death twice) and the Tide push (vanilla's knockback after the hit would halve it);
 * on a player the push comes in that knockback itself ({@link #tideKnockback}).
 */
public final class WeaponPowers {
    private WeaponPowers() {}

    /** Showcase only: every hit calls the Storm bolt (as WeaponAbilities.alwaysArc does the weapon's arc). */
    public static boolean alwaysStorm;

    /** The Storm bolt's look: the Storm Titan's bolts' colour, how high above the target it starts, its life (ticks). */
    public static final int STORM_COLOR = 0x9FC4FF, BOLT_TICKS = 6;
    public static final double BOLT_HEIGHT = 7;
    /** The Tide wave's look: its travel (ticks; it breaks in Fx2Hits.WAVE_BREAK more), half width and height, and how far
     *  before and past the target it runs (blocks): it rolls over the target's legs. */
    public static final int WAVE_TICKS = 10;
    public static final double WAVE_HALF_WIDTH = 1.4, WAVE_HEIGHT = 1.1, WAVE_BEFORE = 1.2, WAVE_PAST = 2.4;

    /** The weapon powers that have hooks. */
    public static Map<PowerId, SocketPower> powers() {
        EnumMap<PowerId, SocketPower> out = new EnumMap<>(PowerId.class);
        out.put(PowerId.FROST_TITAN_WEAPON, onHit((p, target, hit, n) -> {
            if (!hit.boss()) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PowerValues.FROST_WEAPON_TICKS * n, 0), p);
        }));
        out.put(PowerId.TIDE_TITAN_WEAPON, onHit((p, target, hit, n) -> {
            if (!hit.boss()) tidePush(p, target, n);
        }));
        out.put(PowerId.STORM_TITAN_WEAPON, onHit((p, target, hit, n) -> {
            if (storms(p.getRandom(), n)) stormBolt(p, target);
        }));
        out.put(PowerId.MAGMA_TITAN_WEAPON, onHit((p, target, hit, n) -> {
            if (!target.fireImmune()) target.igniteForSeconds(PowerValues.MAGMA_WEAPON_SECONDS * n); // vanilla's fire keeps the longer
        }));
        out.put(PowerId.SENTINEL_CONSTRUCT_WEAPON, new SocketPower() {
            @Override
            public float pierce(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return PowerValues.SENTINEL_PIERCE * n;
            }
        });
        out.put(PowerId.ASTRAL_SERAPH_WEAPON, new SocketPower() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return flying(target) ? PowerValues.SERAPH_FLYING * n : 0;
            }
        });
        out.put(PowerId.NEBULA_LEVIATHAN_WEAPON, onHit((p, target, hit, n) -> {
            if (!hit.boss()) nebulaBlind(p, target, n);
        }));
        out.put(PowerId.SUN_HERALD_WEAPON, new SocketPower() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return undead(target) ? PowerValues.HERALD_UNDEAD * n : 0;
            }
        });
        out.put(PowerId.VOID_SOVEREIGN_WEAPON, new SocketPower() {
            @Override
            public float lifesteal(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return PowerValues.VOID_LIFESTEAL * n;
            }
        });
        out.put(PowerId.FIRST_ASCENDANT_WEAPON, new SocketPower() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return PowerValues.ASCENDANT_DAMAGE * n;
            }
        });
        return out;
    }

    /** What an on-hit power does to the main target of {@code hit}, {@code n} copies counted. */
    private interface OnHit {
        void act(ServerPlayer p, LivingEntity target, Hit hit, int n);
    }

    /** An on-hit power: only for a hit that dealt damage (one a shield or the absorption took whole does nothing, as Bleed). */
    private static SocketPower onHit(OnHit power) {
        return new SocketPower() {
            @Override
            public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
                if (e.getNewDamage() > 0) power.act(p, target, hit, n);
            }
        };
    }

    /** Whether a hit calls the Storm bolt: 10 % a copy, from the attacker's own random (decision F). */
    public static boolean storms(RandomSource random, int n) {
        return alwaysStorm || random.nextFloat() < PowerValues.STORM_CHANCE * n;
    }

    /** A flying monster (the Astral Seraph's weapon power, decision F): a monster, and one that {@link SafePush#flies}. */
    public static boolean flying(LivingEntity e) {
        return e instanceof Enemy && SafePush.flies(e);
    }

    /** An undead (the Sun Herald's weapon power): the vanilla entity tag. */
    public static boolean undead(LivingEntity e) {
        return e.getType().is(EntityTypeTags.UNDEAD);
    }

    /**
     * On what the Nebula power blinded: the game time it last did, whoever hit it. It goes with its creature; neither saved
     * nor synced.
     */
    private static final Supplier<AttachmentType<Long>> NEBULA_BLINDED = CAReg.ATTACHMENTS.register("nebula_blinded",
            () -> AttachmentType.builder(() -> 0L).build());

    /**
     * The Nebula blind: 1 s a copy, the Supernova's ({@link StellarAbilities#blindFor}), at most once every
     * {@link PowerValues#NEBULA_BLIND_EVERY} ticks on the same target (ruling B.21: a blind on every hit would never end).
     * The Supernova itself neither starts that gap nor waits for it.
     */
    private static void nebulaBlind(ServerPlayer p, LivingEntity target, int n) {
        long now = p.level().getGameTime();
        Long last = target.getExistingDataOrNull(NEBULA_BLINDED);
        if (last != null && now - last < PowerValues.NEBULA_BLIND_EVERY) return;
        target.setData(NEBULA_BLINDED, now);
        StellarAbilities.blindFor(p, target, PowerValues.NEBULA_BLIND_TICKS * n);
    }

    /**
     * A Tide hit on a player, for that swing's own knockbacks: who hit whom (entity ids), when, the push (blocks a tick);
     * once the first knockback has come, the velocity the target had before it and the push's share of its strength.
     */
    private record TideHit(int by, int target, long at, double push, @Nullable Vec3 before, double share) {}

    /** The last Tide hit on a player whose knockbacks have not both come yet, or null. */
    private static @Nullable TideHit tideHit;

    /**
     * The Tide push on a player, in the knockback of the swing itself, which follows the hit's damage in the same hurt: more
     * strength, as much of it as is safe ({@link SafePush#strengthOnTop}; the player's knockback resistance cuts it with the
     * rest). Not the tick after, as on anything else: the server's velocity of a player is stale then, and sending it would
     * replace the knockback the player's own game is flying. A sprint, the Knockback enchantment or a weapon's own knockback
     * brings a second one, which halves the velocity the first gave: then the push leaves the first
     * ({@link SafePush#withoutPush}) and joins the second whole, so what is judged safe is the velocity the swing ends with,
     * and with no safe share it is the plain swing's. Only for the attacker's own knockback: a Tide hit inside the target's
     * hurt cooldown brings none, and another attacker's may follow in the same tick. Asked for every knockback, before the
     * victim's parts (BuildEvents.knockback).
     */
    public static void tideKnockback(LivingKnockBackEvent e) {
        TideHit tide = tideHit;
        LivingEntity target = e.getEntity();
        if (tide == null || tide.target() != target.getId() || target.level().isClientSide()) return;
        tideHit = null;
        LivingEntity by = target.getLastHurtByMob(); // set before the knockback of the same hurt
        if (tide.at() != target.level().getGameTime() || by == null || by.getId() != tide.by()) return;
        if (tide.before() != null) target.setDeltaMovement(SafePush.withoutPush(target, tide.before(), tide.share()));
        Vec3 before = target.getDeltaMovement();
        float plain = e.getStrength(), with = SafePush.strengthOnTop(target, plain, tide.push(), e.getRatioX(), e.getRatioZ());
        e.setStrength(with);
        if (tide.before() == null) tideHit = new TideHit(tide.by(), tide.target(), tide.at(), tide.push(), before, with > 0 ? 1 - (double) plain / with : 0);
    }

    /**
     * The Tide push: 0.3 a copy, horizontal, away from the attacker, on top of the motion the target has the tick after the
     * hit ({@link SafePush#onTop}: never into the void, lava or fire, and never less than the hit's own knockback); a
     * player gets it with that knockback ({@link #tideKnockback}); a small water wave at once.
     */
    private static void tidePush(ServerPlayer p, LivingEntity target, int n) {
        Vec3 away = new Vec3(target.getX() - p.getX(), 0, target.getZ() - p.getZ());
        if (away.lengthSqr() < 1e-6) return;
        away = away.normalize();
        Vec3 push = away.scale(PowerValues.TIDE_PUSH * n);
        Vec3 foot = target.position();
        PlayerFx.send(p, Fx2.wave(foot.subtract(away.scale(WAVE_BEFORE)), foot.add(away.scale(WAVE_PAST)), WAVE_HALF_WIDTH, WAVE_HEIGHT,
                WAVE_TICKS).material(Fx2.Material.WATER));
        ServerLevel level = p.serverLevel();
        level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.6f, 1.2f);
        if (target instanceof Player) {
            tideHit = new TideHit(p.getId(), target.getId(), level.getGameTime(), PowerValues.TIDE_PUSH * n, null, 0);
            return;
        }
        Scheduler.later(level, 1, () -> {
            if (!target.isAlive()) return;
            target.setDeltaMovement(SafePush.onTop(target, push));
            target.hasImpulse = true;
            target.hurtMarked = true;
        });
    }

    /** The Storm bolt: the tick after the hit, a bolt from the sky onto the target and 2 damage as a side hit (a boss too). */
    private static void stormBolt(ServerPlayer p, LivingEntity target) {
        ServerLevel level = p.serverLevel();
        Scheduler.later(level, 1, () -> {
            if (!target.isAlive() || p.isRemoved() || p.level() != target.level()) return;
            Vec3 at = target.position();
            PlayerFx.send(p, Fx2.bolt(at.add(0, BOLT_HEIGHT, 0), at, BOLT_TICKS).color(STORM_COLOR));
            level.playSound(null, target.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.7f, 1.5f);
            SideHits.hit(p, target, PowerValues.STORM_DAMAGE);
        });
    }
}
