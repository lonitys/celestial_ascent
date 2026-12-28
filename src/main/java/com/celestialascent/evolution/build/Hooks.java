package com.celestialascent.evolution.build;

import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/**
 * What a perk or a socket power may do (decision C.3): one method per event of the build's dispatch (BuildEvents), each
 * empty by default, so a part implements only what it needs and has no listener of its own. {@code n} is the part's count:
 * 1 for a perk, a power's counted copies (1 to {@link Build#MAX_COPIES}), by which a power scales its values (decision
 * B.5). Server side unless the player is a plain Player. {@link #percent}, {@link #pierce} and {@link #lifesteal} are
 * queries: they change nothing, a counter moves in {@link #afterHit} or {@link #kill}; the dispatch asks them only for a
 * hit of the player's own weapon, a melee hit or an arrow of their Celestial bow or crossbow ({@link Hit#ranged}; Build.own:
 * never a side hit, another projectile or magic). A part that is for one of the two asks the hit. {@link #invulnerableTo},
 * {@link #dodgesInCooldown} and {@link #ward} are never asked for damage that bypasses invulnerability or effects (the fixed costs).
 */
public interface Hooks {
    // ---- the holder: its tick, its modifiers, its equipment

    /** Every server tick of a living holder that is no spectator (after ArmorSets' tick). */
    default void tick(ServerPlayer p, int n) {}

    /**
     * Conditional player modifiers (a speed while sprinting): added to {@code out} on every sync, on
     * Build.PLAYER_ATTRIBUTES only, under Build.playerModifierId(name). A real tick syncs before the parts' tick
     * (ArmorSets at NORMAL, BuildEvents at LOW), so a part whose modifier follows state its own tick sets calls
     * Build.syncPlayer when that state changes, or the modifier lags a tick.
     */
    default void playerModifiers(ServerPlayer p, int n, Build.Modifiers out) {}

    /** The part left the holder's build: its piece was taken off, swapped or moved out of the main hand. */
    default void unequip(ServerPlayer p) {}

    // ---- the holder as the victim

    /** Whether the hit does not land at all (a dodge); may be asked more than once a hit. */
    default boolean invulnerableTo(ServerPlayer p, DamageSource source, int n) {
        return false;
    }

    /**
     * Whether a hit in the holder's hurt cooldown does not land after all (a dodge): one stronger than the hit the cooldown
     * holds, which vanilla would land for the difference. Asked once a hit, when its amount is final
     * (BuildEvents.dodgeInCooldown): {@link #invulnerableTo} is asked before any amount is known.
     */
    default boolean dodgesInCooldown(ServerPlayer p, DamageSource source, int n) {
        return false;
    }

    /** A share of the hit taken off (a ward), summed over the build and applied once (never for fixed costs). */
    default float ward(ServerPlayer p, DamageSource source, int n) {
        return 0;
    }

    /** The hit after armour, before it is taken (LivingDamageEvent.Pre). */
    default void preDamage(ServerPlayer p, LivingDamageEvent.Pre e, int n) {}

    /** The hit taken (LivingDamageEvent.Post). */
    default void postDamage(ServerPlayer p, LivingDamageEvent.Post e, int n) {}

    /** A knockback, before BossKnockback's; {@code byBoss} when a boss or its side deals it. */
    default void knockback(ServerPlayer p, LivingKnockBackEvent e, boolean byBoss, int n) {}

    /**
     * A factor on a boss's push (SafePush), multiplied over the build: each part returns one in (0, 1] (it weakens a push,
     * never strengthens it); Build.pushFactor holds the product within [Build.PUSH_FACTOR_FLOOR, Build.PUSH_FACTOR_CEILING],
     * so a build at most halves a push and never makes it stronger.
     */
    default double pushFactor(ServerPlayer p, int n) {
        return 1;
    }

    /**
     * A projectile hitting the holder, before its own handlers (HIGH). A part that cancels the impact (a dodge) ends the
     * dispatch: no later part is asked, and the NORMAL handlers never see it (BossAi's projectile ward, the Ender Colossus
     * bullets' own impact, TideBubble).
     */
    default void projectileImpact(ServerPlayer p, ProjectileImpactEvent e, int n) {}

    /** An effect added to the holder, before it is stored. */
    default void effectAdded(ServerPlayer p, MobEffectEvent.Added e, int n) {}

    /**
     * Whether an effect may be added to the holder (MobEffectEvent.Applicable), after every other listener: a part may
     * refuse it there and add a copy of its own instead, so the caller's instance is never written (Clear Head).
     */
    default void effectApplicable(ServerPlayer p, MobEffectEvent.Applicable e, int n) {}

    /**
     * A landing (LivingFallEvent), at LOW: the mod's other readers of the fall (Titan Stride's landing at NORMAL) have
     * seen the real distance before a part shortens it.
     */
    default void fall(ServerPlayer p, LivingFallEvent e, int n) {}

    /** A jump from the ground. */
    default void jump(ServerPlayer p, int n) {}

    // ---- the holder as the attacker

    /** A share added to the hit; the build's sum is capped at +30 % against a boss or another player ({@link Hit#capped}). */
    default float percent(ServerPlayer p, LivingEntity target, Hit hit, int n) {
        return 0;
    }

    /** A share of the target's armour ignored; against a boss it is added to the percentage sum instead (decision B.14). */
    default float pierce(ServerPlayer p, LivingEntity target, Hit hit, int n) {
        return 0;
    }

    /**
     * A share of the damage dealt healed (at most the health the target had: never the overkill past a kill); the build's
     * sum is capped at 5 % against a boss or another player. Asked for every melee hit and for a shot's main one.
     */
    default float lifesteal(ServerPlayer p, LivingEntity target, Hit hit, int n) {
        return 0;
    }

    /**
     * A main-target hit landed (an on-hit effect): of a swing, or a shot's ({@link Hit#main}; one from the off hand calls the
     * worn armour's parts, never the weapon's). Also for a hit that took nothing
     * (absorbed, or held back whole by a safety net: {@code e.getNewDamage()} is 0); a part that reacts only to damage dealt
     * checks {@code e.getNewDamage() > 0}. Never a side hit on {@code target} from here (SideHits.hit refuses it: a nested kill
     * would post its death twice); one goes the next tick (Scheduler.later with Resonance.keeping, so that its kill is still
     * the same weapon's).
     */
    default void afterHit(ServerPlayer p, LivingEntity target, LivingDamageEvent.Post e, Hit hit, int n) {}

    /** A real swing at a living target (AttackEntityEvent), before its hit. */
    default void swing(ServerPlayer p, LivingEntity target, int n) {}

    /**
     * The holder's full shot is on its way: {@code arrow}, the shot's own one, has its speed and place and is in the world. Not
     * for a half draw, nor for the extra arrows of the same shot. A weapon's parts hear of it only from the main hand.
     */
    default void shot(ServerPlayer p, AbstractArrow arrow, Shot shot, int n) {}

    /**
     * A factor on the speed of every arrow the holder shoots from their Celestial bow or crossbow, extra ones too, multiplied
     * over the build. Asked as each leaves the weapon; a weapon's parts are asked only for the main hand.
     */
    default double arrowSpeed(ServerPlayer p, int n) {
        return 1;
    }

    /** The holder killed {@code victim}: with an arrow, the parts of the weapon that shot it hear of it, not the held one's. */
    default void kill(ServerPlayer p, LivingEntity victim, int n) {}

    // ---- mining, with the main hand's tool

    /** A broken block's drops, before the multitool's direct drops. */
    default void drops(ServerPlayer p, BlockDropsEvent e, int n) {}

    /** The holder's mining speed on both sides, which must agree. */
    default void breakSpeed(Player p, PlayerEvent.BreakSpeed e, int n) {}

    /** An enchantment level asked of {@code stack} (any gameplay query, no player): only the stack's own reached perks. */
    default void enchantments(ItemStack stack, GetEnchantmentLevelEvent e) {}
}
