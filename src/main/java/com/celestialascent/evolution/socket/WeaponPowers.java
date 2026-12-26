package com.celestialascent.evolution.socket;

import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.FlyingBoss;
import com.celestialascent.boss.SafePush;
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
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import java.util.EnumMap;
import java.util.Map;

/**
 * The boss powers a splitter gives in a weapon's socket, the multitool's too (spec §4.2; decisions F, B.4, B.5, B.12,
 * B.14): only from the main hand, every value times the counted copies. The damage powers are queries the dispatch asks
 * for melee hits only (percent, pierce, lifesteal: inside +30 % and 5 % against a boss); the on-hit powers act on the
 * main target of a hit that dealt damage (afterHit): never a slow, a blind or a push on a boss; fire and lightning reach one. The Ender Colossus's
 * reach is the table's item modifier, so it has no entry here. Two extras land the tick after the hit: the Storm bolt (a
 * side hit on the target being hit, from inside its own hurt, could kill it there and fire its death twice) and the Tide
 * push (vanilla's knockback after the hit would halve it).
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
        out.put(PowerId.FROST_TITAN_WEAPON, onHit((p, target, n) -> {
            if (!AbilityTargets.boss(target)) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PowerValues.FROST_WEAPON_TICKS * n, 0), p);
            }
        }));
        out.put(PowerId.TIDE_TITAN_WEAPON, onHit((p, target, n) -> {
            if (!AbilityTargets.boss(target)) tidePush(p, target, n);
        }));
        out.put(PowerId.STORM_TITAN_WEAPON, onHit((p, target, n) -> {
            if (storms(p.getRandom(), n)) stormBolt(p, target);
        }));
        out.put(PowerId.MAGMA_TITAN_WEAPON, onHit((p, target, n) -> {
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
        out.put(PowerId.NEBULA_LEVIATHAN_WEAPON, onHit((p, target, n) -> {
            StellarAbilities.blindFor(p, target, PowerValues.NEBULA_BLIND_TICKS * n); // never a boss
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

    /** What an on-hit power does to the main target, {@code n} copies counted. */
    private interface OnHit {
        void act(ServerPlayer p, LivingEntity target, int n);
    }

    /** An on-hit power: only for a hit that dealt damage (one a shield or the absorption took whole does nothing, as Bleed). */
    private static SocketPower onHit(OnHit power) {
        return new SocketPower() {
            @Override
            public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
                if (e.getNewDamage() > 0) power.act(p, target, n);
            }
        };
    }

    /** Whether a hit calls the Storm bolt: 10 % a copy, from the attacker's own random (decision F). */
    public static boolean storms(RandomSource random, int n) {
        return alwaysStorm || random.nextFloat() < PowerValues.STORM_CHANCE * n;
    }

    /**
     * A flying monster (the Astral Seraph's weapon power, decision F): a monster that is a FlyingMob (a Ghast, a Phantom),
     * a flying boss (the Astral Seraph, the Nebula Leviathan, the Wither, the Ender Dragon, the First Ascendant in his
     * ascended flight), a Vex (the Void wraiths), a Blaze, one a FlyingMoveControl moves (the storm wisps, the shield
     * drones), or one without gravity (SafePush.falls).
     */
    public static boolean flying(LivingEntity e) {
        if (!(e instanceof Enemy)) return false;
        if (e instanceof FirstAscendant first) return first.flies();
        if (e instanceof FlyingMob || e instanceof FlyingBoss || e instanceof Vex || e instanceof Blaze || e instanceof WitherBoss
                || e instanceof EnderDragon) return true;
        return e instanceof Mob m && m.getMoveControl() instanceof FlyingMoveControl || !SafePush.falls(e);
    }

    /** An undead (the Sun Herald's weapon power): the vanilla entity tag. */
    public static boolean undead(LivingEntity e) {
        return e.getType().is(EntityTypeTags.UNDEAD);
    }

    /**
     * The Tide push: 0.3 a copy, horizontal, away from the attacker, through SafePush (never into the void, lava or fire),
     * the tick after the hit; a small water wave at once.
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
        Scheduler.later(level, 1, () -> {
            if (!target.isAlive()) return;
            target.setDeltaMovement(SafePush.of(target, target.getDeltaMovement().add(push)));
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
