package com.celestialascent.evolution.build;

import com.celestialascent.weapons.ranged.Shot;
import net.minecraft.world.damagesource.DamageSource;
import org.jetbrains.annotations.Nullable;

/**
 * One hit as a build's attacker hooks see it: a melee hit of the player's held weapon ({@code melee}: a playerAttack the
 * player deals itself, the bench's too), an arrow or bolt of their Celestial bow or crossbow ({@code shot}, {@link #ranged}),
 * or neither (a side hit, magic: then nothing else is true of it but the target's two answers).
 *
 * <p>Of a melee hit: the main target of a real swing ({@code main}, the rule of {@link Build#mainTarget}), a critical hit, a
 * fully charged blow (each only on a main-target hit; a sneaking swing is {@link Build#sneakSwing}). Of a shot: the first
 * creature its own arrow hit, shot from the main hand ({@code main}, {@link Shot#main}: one pierced after it, an extra
 * arrow's and one from the off hand have none), a full draw ({@code charged}), never a critical hit.
 *
 * <p>Two questions about the target, never one for the other. {@code boss} ({@link Build#capsAsBoss}: every boss and the
 * realm seals): a pierce counts in the percentage sum, a perk's boss value holds, and nothing slows, pushes or blinds it.
 * {@code capped} ({@link Build#capsNumbers}: those and every player, ruling B.30): the sum adds at most
 * {@link Build#BOSS_PERCENT_CAP} to the hit and lifesteal heals at most {@link Build#BOSS_LIFESTEAL_CAP} of it, nothing more.
 *
 * <p>{@code source} is the hit's damage source: a hook has no other way to see what dealt it, such as the arrow of a bow
 * (its direct entity).
 */
public record Hit(DamageSource source, boolean melee, @Nullable Shot shot, boolean main, boolean crit, boolean charged, boolean boss, boolean capped) {
    /** Whether an arrow or bolt of the player's own Celestial bow or crossbow deals it. */
    public boolean ranged() {
        return shot != null;
    }

    /** Whether it is a hit of the player's own weapon, a melee hit or a shot. */
    public boolean own() {
        return melee || ranged();
    }
}
