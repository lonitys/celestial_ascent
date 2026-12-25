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
 * mod's client mixin), so it is not in this map. The damage bonuses are shares of the build's percentage sum: the
 * dispatch asks them for melee hits only, and their sum stops at +30 % against a boss (decision G.1). The cuts are wards
 * in the build's one sum (decision B.6). Both are queries that change nothing; Focus counts in afterHit.
 */
public final class HelmetPerks {
    private HelmetPerks() {}

    /** Focus: each wearer's main-target hits on its current target. */
    private static final HitCounter FOCUS_HITS = new HitCounter();
    /** Presence of Mind: each wearer's last Resistance from it, its cooldown. */
    private static final PlayerStamps PRESENCE = new PlayerStamps();

    /** The helmet's perks that have a behaviour, for evolution.build.Parts. */
    public static Map<PerkId, Perk> perks() {
        Map<PerkId, Perk> m = new EnumMap<>(PerkId.class);
        m.put(PerkId.CLEAR_HEAD, new Perk() {
            @Override
            public void effectAdded(ServerPlayer p, MobEffectEvent.Added e, int n) {
                clearHead(e.getEffectInstance());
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
     * <p>MobEffectEvent.Added comes before LivingEntity.addEffect stores or merges the instance. So a fresh effect is
     * stored halved, and a refresh merges its halved duration into the running one (MobEffectInstance.update keeps the
     * longer one).
     *
     * <p>The instance is the caller's own; the mod's access transformer opens its duration. Every caller builds a new
     * instance for each entity it touches (vanilla's potions, clouds and mobs, and the mod's own), so halving it changes
     * no one else's.
     */
    private static void clearHead(MobEffectInstance in) {
        if (!in.is(MobEffects.BLINDNESS) && !in.is(MobEffects.CONFUSION)) return;
        if (in.isInfiniteDuration() || in.getDuration() <= 1) return;
        in.duration = Math.max(1, Math.round(in.getDuration() * PerkValues.CLEAR_HEAD_SHARE));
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
