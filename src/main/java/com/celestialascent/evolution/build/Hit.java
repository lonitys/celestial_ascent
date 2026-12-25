package com.celestialascent.evolution.build;

import net.minecraft.world.damagesource.DamageSource;

/**
 * One hit as a build's attacker hooks see it: whether it is a melee hit of the player's held weapon ({@code melee}: a
 * playerAttack the player deals itself, the bench's too), the main target of a real swing ({@code main}, the rule of
 * {@link Build#mainTarget}), a critical hit, a fully charged blow, a sneaking swing (each only on a main-target hit), and
 * whether the target is a boss for the limits ({@code boss}: Build.capsAsBoss, every boss and the realm seals).
 */
public record Hit(DamageSource source, boolean melee, boolean main, boolean crit, boolean charged, boolean sneaking, boolean boss) {}
