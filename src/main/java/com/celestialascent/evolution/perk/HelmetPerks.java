package com.celestialascent.evolution.perk;

import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.evolution.build.Hit;
import com.celestialascent.evolution.build.HitCounter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

import java.util.EnumMap;
import java.util.Map;

/**
 * The helmet's perks (spec §3.2; decision E, Helmet).
 *
 * <p>Hunter's Sight has no part on the server: it is the wearer's own client glow (client.HuntersSight, asked by the
 * mod's client mixin), so it is not in this map. The damage bonuses are shares of the build's percentage sum, of melee hits
 * and arrows alike (an arrow is never a critical hit), which stops at +30 % against a boss or a player (decisions G.1, B.30).
 * The cuts are wards in the build's one sum (decision B.6). Both are queries that change nothing; Focus counts in afterHit.
 */
public final class HelmetPerks {
    private HelmetPerks() {}

    /** Focus: each wearer's main-target hits on its current target. */
    private static final HitCounter FOCUS_HITS = new HitCounter();
    /** Presence of Mind: each wearer's last Resistance from it, its cooldown. */
    private static final PlayerStamps PRESENCE = new PlayerStamps();
    /** Clear Head: the halved copy being added in place of a caller's instance, which its own Applicable lets pass. */
    private static final ThreadLocal<MobEffectInstance> HALVED = new ThreadLocal<>();

    /** The helmet's perks that have a behaviour, for evolution.build.Parts. */
    public static Map<PerkId, Perk> perks() {
        Map<PerkId, Perk> m = new EnumMap<>(PerkId.class);
        m.put(PerkId.CLEAR_HEAD, new Perk() {
            @Override
            public void effectApplicable(ServerPlayer p, MobEffectEvent.Applicable e, int n) {
                clearHead(p, e);
            }
        });
        m.put(PerkId.HEADHUNTER, new Perk() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return hit.crit() ? PerkValues.HEADHUNTER : 0;
            }
        });
        m.put(PerkId.VIGILANCE, new Perk() {
            @Override
            public float ward(ServerPlayer p, DamageSource source, int n) {
                return fromBehind(p, source) ? PerkValues.VIGILANCE : 0;
            }
        });
        m.put(PerkId.WEAK_SPOT, new Perk() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return target.getHealth() < PerkValues.WEAK_SPOT_BELOW * target.getMaxHealth() ? PerkValues.WEAK_SPOT : 0;
            }
        });
        m.put(PerkId.IRON_WILL, new Perk() {
            @Override
            public float ward(ServerPlayer p, DamageSource source, int n) {
                return p.getHealth() < PerkValues.IRON_WILL_BELOW * p.getMaxHealth() ? PerkValues.IRON_WILL : 0;
            }
        });
        m.put(PerkId.FOCUS, new Perk() {
            @Override
            public float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
                return hit.main() && (FOCUS_HITS.count(p, target) + 1) % PerkValues.FOCUS_EVERY == 0 ? PerkValues.FOCUS : 0;
            }

            @Override
            public void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {
                FOCUS_HITS.bump(p, target);
            }

            @Override
            public void unequip(ServerPlayer p) {
                FOCUS_HITS.clear(p);
            }
        });
        m.put(PerkId.PRESENCE_OF_MIND, new Perk() {
            @Override
            public void postDamage(ServerPlayer p, LivingDamageEvent.Post e, int n) {
                presenceOfMind(p, e);
            }
        });
        return m;
    }

    /**
     * Clear Head: a Blindness or a Nausea about to be added to the wearer keeps {@link PerkValues#CLEAR_HEAD_SHARE} of its
     * duration, at least a tick; an endless one stays endless.
     *
     * <p>The caller's instance is never written, as callers may share one: a tipped arrow's custom effects are its stack's
     * component value, the same object in every arrow split off the shooter's stack (Arrow.doPostHurtEffects). So the
     * effect is refused in MobEffectEvent.Applicable (at its last listener: an effect another listener refused stays
     * refused, and no copy comes for it), and a halved copy is added in its place, with the same amplifier, ambient,
     * particles, icon and cures, from the same source. The copy's own Applicable lets it pass ({@link #HALVED}), and
     * LivingEntity.addEffect stores or merges it as vanilla does: a fresh effect lasts half, and a refresh merges its
     * halved duration into the running one (MobEffectInstance.update keeps the longer one).
     *
     * <p>The caller's addEffect then returns false, so the effect command says it could not apply the effect, though the
     * halved copy holds, and {@code execute store success} (a command block's chain) reads 0 from it. Applicable also
     * fires in LivingEntity.forceAddEffect, which the server never calls (the client's effect packet does): a mod that
     * forces a Blindness on a wearer gets it merged as by addEffect.
     *
     * <p>What other mods see of it, for a wearer's Blindness or Nausea: Applicable fires twice, for the caller's instance
     * and for the copy, so a listener's side effects there (a counter, a statistic, a trigger) run twice; a mod that
     * shortens the effect in place in Applicable shortens both, so its cut is applied twice; and a second mod that also
     * refuses and adds a copy of its own would halve this one's copy and this one its copy, in turn, down to a tick (each
     * guards its own copy only). This mod has no other listener there.
     */
    private static void clearHead(ServerPlayer p, MobEffectEvent.Applicable e) {
        MobEffectInstance in = e.getEffectInstance();
        if (in == HALVED.get()) return;
        if (!in.is(MobEffects.BLINDNESS) && !in.is(MobEffects.CONFUSION)) return;
        if (in.isInfiniteDuration() || in.getDuration() <= 1) return;
        if (!e.getApplicationResult()) return;
        MobEffectInstance half = new MobEffectInstance(in.getEffect(), Math.max(1, Math.round(in.getDuration() * PerkValues.CLEAR_HEAD_SHARE)),
                in.getAmplifier(), in.isAmbient(), in.isVisible(), in.showIcon());
        half.getCures().clear();
        half.getCures().addAll(in.getCures());
        e.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        MobEffectInstance outer = HALVED.get();
        HALVED.set(half);
        try {
            p.addEffect(half, e.getEffectSource());
        } finally {
            if (outer == null) HALVED.remove();
            else HALVED.set(outer);
        }
    }

    /**
     * Vigilance: whether {@code source} is a projectile from behind {@code p}. Take the flat way from the hit's source
     * position (the projectile's own, or the one it names) to {@code p}: the hit comes from behind when that way points
     * the way {@code p}'s head faces. Vanilla's shield turns away a hit whose way points against the facing
     * (LivingEntity.isDamageSourceBlocked); this is the other half. A hit from the side, at a right angle, is neither.
     */
    private static boolean fromBehind(ServerPlayer p, DamageSource source) {
        if (!source.is(DamageTypeTags.IS_PROJECTILE)) return false;
        Vec3 from = source.getSourcePosition();
        if (from == null) return false;
        Vec3 way = from.vectorTo(p.position());
        way = new Vec3(way.x, 0, way.z);
        return way.lengthSqr() > 1.0E-6 && way.normalize().dot(p.calculateViewVector(0, p.getYHeadRot())) > 0;
    }

    /**
     * Presence of Mind: a hit that took more than {@link PerkValues#PRESENCE_HEAVY} of the wearer's max health (the health
     * it lost, after armour and absorption) gives vanilla's Resistance II for {@link PerkValues#PRESENCE_TICKS} ticks, at
     * most every {@link PerkValues#PRESENCE_COOLDOWN}. The fixed costs and damage that bypasses invulnerability are never a
     * heavy hit: every player defence lets them through. The gear score reads no effect, so the Resistance leaves a boss's
     * scaling as it was (decision H.3).
     */
    private static void presenceOfMind(ServerPlayer p, LivingDamageEvent.Post e) {
        DamageSource src = e.getSource();
        if (!p.isAlive() || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || src.is(DamageTypeTags.BYPASSES_EFFECTS)) return;
        if (e.getNewDamage() <= PerkValues.PRESENCE_HEAVY * p.getMaxHealth()) return;
        long now = p.level().getGameTime();
        if (!PRESENCE.ready(p, now, PerkValues.PRESENCE_COOLDOWN)) return;
        PRESENCE.stamp(p, now);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, PerkValues.PRESENCE_TICKS, PerkValues.PRESENCE_AMPLIFIER), p);
    }
}
