package com.celestialascent.evolution.build;

import net.minecraft.world.damagesource.DamageSource;

/**
 * One hit as a build's attacker hooks see it: whether it is a melee hit of the player's held weapon ({@code melee}: a
 * playerAttack the player deals itself, the bench's too), the main target of a real swing ({@code main}, the rule of
 * {@link Build#mainTarget}), a critical hit, a fully charged blow (each only on a main-target hit; a sneaking swing is
 * {@link Build#sneakSwing}).
 *
 * <p>Two questions about the target, never one for the other. {@code boss} ({@link Build#capsAsBoss}: every boss and the
 * realm seals): a pierce counts in the percentage sum, a perk's boss value holds, and nothing slows, pushes or blinds it.
 * {@code capped} ({@link Build#capsNumbers}: those and every player, ruling B.30): the sum adds at most
 * {@link Build#BOSS_PERCENT_CAP} to the hit and lifesteal heals at most {@link Build#BOSS_LIFESTEAL_CAP} of it, nothing more.
 *
 * <p>{@code source} is the hit's damage source: a hook has no other way to see what dealt it, such as the arrow of a bow
 * (its direct entity).
 */
public record Hit(DamageSource source, boolean melee, boolean main, boolean crit, boolean charged, boolean boss, boolean capped) {}
