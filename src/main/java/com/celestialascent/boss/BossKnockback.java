package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;

import org.jetbrains.annotations.Nullable;

/**
 * Vanilla's knockback from a boss's or a boss minion's hit, made safe: it never carries anyone off solid ground into the
 * void, nor into lava, fire or onto magma. Every hit a boss deals knocks its victim back the vanilla way: the 0.4 away
 * (with a lift from the ground) that {@code LivingEntity.hurt} gives after every hit that is not swallowed by the damage
 * immunity, and a minion's own knockback on top of its bite ({@link BossMinion#doHurtTarget}). The listener cancels such
 * a knockback and sets {@link SafePush#knockback} instead: vanilla's, after the other listeners (lowest priority; a
 * knockback another listener cancelled stays cancelled), shortened only when it would come down on unsafe ground. Where
 * it lands on ground it is exactly vanilla's: the same velocity, the same lift. Lanes write no knockback listener of
 * their own.
 *
 * <p><b>Whose knockback it is.</b> The knockback event names its victim only. NeoForge keeps a stack of the damage a
 * living thing is taking ({@code damageContainers}: pushed when {@code hurt} starts, popped when it ends), and the hit's
 * own knockback comes from inside {@code hurt}, so the top of the victim's stack is the damage that knocks it back,
 * with its source. A knockback is a boss's ({@link #byBoss}) when that source's attacker ({@code getEntity()}) is a
 * boss, a boss minion or a boss's {@link Ally} ({@link #bossSide}). That covers every way a boss hurts with itself as the
 * attacker:
 * <ul>
 * <li>{@link CelestialBoss#strike} (and {@code hitTarget}, {@code hitArea}), so every telegraphed blow that hits through
 *     it. A hazard ({@link CelestialBoss#strikeHazard}: {@link BossHazardDamage}, a burn, damage over time, what falls
 *     from above or rises from below) has no knockback at all ({@code #minecraft:no_knockback}), so none comes here;</li>
 * <li>a minion's bite and its own area or projectile hits ({@link BossMinion#hitTarget});</li>
 * <li>projectiles a boss or minion owns (the Tide Titan's tridents, the Ender Colossus's shulker bullets, every
 *     projectile the ward reflects back as the boss's own): their damage names their owner as the attacker;</li>
 * <li>any other entity of a boss's that hurts with the boss as the attacker;</li>
 * <li>a helper that is no {@link BossMinion} but fights on a boss's side, an {@link Ally} (the Void Sovereign's Void
 *     Wraiths, vexes underneath): while its {@link Ally#fightsForBoss} says so, its own hits knock back as a boss's do
 *     (its damage names it as the attacker, and it is boss-side), and its knockback on top of a hit goes through
 *     {@link #knockback}. A wild one (an Abyss wraith with no Sovereign) answers false: vanilla's knockback.</li>
 * </ul>
 * A boss's {@link CelestialBoss#strikeHazard hazards} have no knockback at all ({@code #minecraft:no_knockback}).
 * NeoForge does not pop the damage when a {@code LivingIncomingDamageEvent} listener cancels it (this mod cancels none:
 * its immunities answer the invulnerability check; another mod's listener may), so a stale boss damage could lie on top
 * of the stack when no hurt is under way. The listener therefore also asks that the boss be the victim's last attacker
 * this very tick ({@code getLastHurtByMob}, which {@code hurt} sets just before it knocks back): a knockback outside
 * the boss's hurt (a player's sweep, an ownerless arrow, another mod's shove) never counts. Neither check alone would
 * do: the last attacker alone would claim every other knockback the victim gets in the same tick after a boss's hit;
 * the stack alone would claim knockbacks on a victim with a stale boss damage. Knockback from vanilla mobs, other mods
 * and players is never touched: its damage names them.
 *
 * <p>A knockback a boss gives outside {@code hurt}, on top of a hit (the minion's), goes through {@link #knockback},
 * which marks its victim for the listener. Pushes boss code sets or adds itself are no knockback events and never come
 * here: they are made safe where they are set, with {@link SafePush#of} on the velocity they leave (the stage change's
 * shockwave, {@link CelestialBoss#hitArea}'s push and the Frost Titan's slam, spikes and throw on top of the hit's
 * knockback), so nothing is made safe twice. An explosion's knockback adds a raw vector too: {@link #onExplosionKnockback}
 * makes it safe when a boss is behind the explosion.
 *
 * <p>The victim's build (evolution.build.Build: Bulwark, Firm Stance, Roots) cuts each of them once. A knockback event
 * is cut by the build's knockback hooks, at a higher priority than this listener, so {@link SafePush#knockback} adds no
 * cut of its own. Every push set through {@link SafePush#of}, an explosion's here among them (no knockback event fires
 * for it), takes the build's push factor ({@link SafePush#factored}, at least half).
 *
 * <p>Like vanilla's knockback, the safe one reaches a player's own screen only when {@code hurt} marked the player
 * ({@code hurtMarked}, set before the knockback for every hit but one a shield blocks whole); the listener leaves that
 * mark as {@code hurt} set it, so a fully blocked hit still never pushes the blocker on screen. Server only.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BossKnockback {
    private BossKnockback() {}

    /** The victim of the knockback {@link #knockback} is giving, or null. The server thread only. */
    @Nullable
    private static LivingEntity explicitVictim;

    /**
     * An entity that fights on a boss's side without being a {@link BossMinion} (the Void Sovereign's own Void Wraiths,
     * vexes underneath): while {@link #fightsForBoss} says so, its hits knock back as a boss's do (made safe), and its own
     * knockback on top of a hit goes through {@link #knockback}.
     */
    public interface Ally {
        /** Whether it fights on a boss's side now. */
        boolean fightsForBoss();
    }

    /** Whether an entity fights on a boss's side for the knockback: a boss, a boss minion, or a boss's {@link Ally}. */
    public static boolean bossSide(@Nullable Entity e) {
        return e instanceof CelestialBoss || e instanceof BossMinion || (e instanceof Ally a && a.fightsForBoss());
    }

    /** The damage {@code victim} is taking right now, inside its hurt (the top of NeoForge's damage stack), or null. */
    @Nullable
    public static DamageSource taking(LivingEntity victim) {
        return victim.damageContainers.isEmpty() ? null : victim.damageContainers.peek().getSource();
    }

    /**
     * Whether the knockback {@code victim} is getting now is a boss's or a boss minion's: the damage it is taking (the top
     * of its damage stack) has one of them as the attacker, who is also its last attacker this very tick; or
     * {@link #knockback} is giving it.
     */
    public static boolean byBoss(LivingEntity victim) {
        if (victim == explicitVictim) return true;
        DamageSource src = taking(victim);
        Entity by = src == null ? null : src.getEntity();
        return bossSide(by) && victim.getLastHurtByMob() == by && victim.getLastHurtByMobTimestamp() == victim.tickCount;
    }

    /**
     * A boss's own knockback on top of a hit, outside {@code hurt} (a minion's melee knockback): vanilla's
     * {@code victim.knockback(strength, ratioX, ratioZ)} (its event fires, other listeners have their say), made safe
     * like the hit's own. Marks the victim ({@code hurtMarked}) so a player's client gets it, as the hit before it does.
     * Boss code calls this instead of {@code knockback} on the victim.
     */
    public static void knockback(LivingEntity victim, double strength, double ratioX, double ratioZ) {
        LivingEntity outer = explicitVictim;
        explicitVictim = victim;
        try {
            victim.knockback(strength, ratioX, ratioZ);
        } finally {
            explicitVictim = outer;
        }
        victim.hurtMarked = true;
    }

    /**
     * An explosion a boss is behind knocks back safely: one whose source is a boss or a boss minion or is owned by one (a
     * wind charge or a fireball the ward reflected; {@code Explosion.getIndirectSourceEntity}: the source itself when it
     * is living, a projectile's owner, a TNT's igniter). Its knockback is added to the victim's velocity raw (no knockback event); the listener sets it
     * so that the velocity it leaves is {@link SafePush#of} the one it would: cut by the victim's build (its push factor,
     * the only cut an explosion meets) and made safe. Its knockback reaches a player's client as that changed vector.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onExplosionKnockback(ExplosionKnockbackEvent e) {
        if (!(e.getAffectedEntity() instanceof LivingEntity victim) || victim.level().isClientSide) return;
        Explosion explosion = e.getExplosion();
        if (!bossSide(explosion.getIndirectSourceEntity())) return;
        Vec3 now = victim.getDeltaMovement();
        e.setKnockbackVelocity(SafePush.of(victim, now.add(e.getKnockbackVelocity())).subtract(now));
    }

    /**
     * A boss's knockback: cancelled, and {@link SafePush#knockback} set instead, from the event's strength and direction
     * as the other listeners left them ({@code SafePush} takes off the knockback resistance as vanilla does). Nothing
     * happens when the resistance takes it all, as in vanilla.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onKnockback(LivingKnockBackEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim.level().isClientSide || !byBoss(victim)) return;
        if (e.getStrength() * (1 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)) <= 0) return;
        e.setCanceled(true);
        victim.setDeltaMovement(SafePush.knockback(victim, e.getStrength(), e.getRatioX(), e.getRatioZ()));
        victim.hasImpulse = true;
    }
}
