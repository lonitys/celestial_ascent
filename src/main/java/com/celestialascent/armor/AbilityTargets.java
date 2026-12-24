package com.celestialascent.armor;

import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.weapons.Weapons;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Who a set ability may touch. A boss ({@link #boss}: the mod's, the vanilla ones, other mods') is never pulled (Void Rift),
 * blinded (Supernova), pushed (a set ability's push) or fooled by a decoy (Afterimage): each would take a fight's moves out
 * of its hands, so every boss, whoever made it, is held to the same limits. Every ability's damage reaches a boss through
 * its own hurt; the 8 % cap is CelestialBoss's own (CelestialBoss.hurt) and nothing here widens it. A player's ally
 * ({@link PlayerAlly}) is never hit.
 *
 * <p>The First Ascendant's realm seals (ascendant.finale.RealmSeal) are out of every ability: they are no Enemy, so
 * {@link #monster} leaves them out. Their health is counted in his reference gear's melee hits within his charge's fixed
 * window (a skill check, not a share of his fight), and one area ability would break all four at once.
 */
public final class AbilityTargets {
    private AbilityTargets() {}

    /**
     * Whether {@code e} is a boss for the abilities' limits (not fooled, not pulled, not blinded, not pushed): every
     * CelestialBoss, minor bosses and guards too, and every entity whose type is in the mod's boss tag ({@link Weapons#BOSSES}:
     * the Wither, the Ender Dragon) or in NeoForge's ({@link Tags.EntityTypes#BOSSES}: other mods' bosses). Minions are not.
     * Only the limits read this; the 8 % cap stays CelestialBoss's own.
     */
    public static boolean boss(@Nullable Entity e) {
        return e instanceof CelestialBoss || e != null && (e.getType().is(Weapons.BOSSES) || e.getType().is(Tags.EntityTypes.BOSSES));
    }

    /** Whether {@code e} fights for a player (a PlayerAlly). */
    public static boolean ally(@Nullable Entity e) {
        return e instanceof PlayerAlly;
    }

    /** Whether {@code e} is a player's decoy ({@link PlayerAlly#decoy}): a boss's minions may take it as their target. */
    public static boolean decoy(@Nullable Entity e) {
        return e instanceof PlayerAlly a && a.decoy();
    }

    /**
     * Whether one of {@code p}'s abilities may hit {@code e}: a living Enemy (bosses and minions too), not {@code p}, no ally,
     * not on {@code p}'s scoreboard team ({@code p.isAlliedTo(e)}, as the storm arc spares). No realm seal: it is no Enemy.
     */
    public static boolean monster(ServerPlayer p, @Nullable Entity e) {
        return e != p && e instanceof LivingEntity le && le.isAlive() && !le.isSpectator() && e instanceof Enemy && !ally(e)
                && !p.isAlliedTo(e);
    }

    /** The monsters ({@link #monster}) whose body is within {@code r} blocks of {@code centre}. */
    public static List<LivingEntity> monstersNear(ServerPlayer p, Vec3 centre, double r) {
        AABB box = new AABB(centre, centre).inflate(r + 2);
        return p.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> monster(p, e) && e.getBoundingBox().distanceToSqr(centre) <= r * r);
    }

    /**
     * Whether {@code m} targets through its brain, as vanilla's brain mobs do (hoglins, zoglins, piglins, breezes: their
     * target is the brain's attack target, Mob.getTargetFromBrain), where Mob.setTarget does not reach it: its brain
     * registers an attack target and its target is that memory's value. A mob that registers the memory but targets
     * through its goals (a modded one) targets through its target field.
     */
    private static boolean targetsThroughBrain(Mob m) {
        LivingEntity t = m.getTarget();
        return t != null && m.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)
                && m.getBrain().isMemoryValue(MemoryModuleType.ATTACK_TARGET, t);
    }

    /**
     * Points {@code m} at {@code target}: its target field is set (Mob.setTarget), and for a mob that targets through its
     * brain ({@link #targetsThroughBrain}) the brain's attack target too, with the expiry {@code ticks}, written after the
     * field so that it holds. Both, as a goal mob may mirror its field into that memory, which a brain write alone would
     * leave its goals ignoring, and such a mob cannot be told from a brain mob here. On a vanilla brain mob the field is
     * written though nothing reads it (its getTarget reads the brain): it changes nothing there, the LivingChangeTargetEvent
     * Mob.setTarget fires decides nothing (the memory is written either way), and the field holds the target until the
     * mob's next setTarget, which keeps a short-lived target (the Afterimage) referenced a while, harmlessly. Never a Warden:
     * its anger picks its target. A known limit: a piglin's fight keeps only the target its own rules pick
     * (StopAttackingIfTargetInvalid), so it drops what is set here on its next brain tick.
     */
    public static void setTarget(Mob m, LivingEntity target, long ticks) {
        if (m instanceof Warden) return;
        boolean brain = targetsThroughBrain(m);
        m.setTarget(target);
        if (brain) m.getBrain().setMemoryWithExpiry(MemoryModuleType.ATTACK_TARGET, target, ticks);
    }

    /**
     * Drops {@code m}'s target: its target, and for a mob that targets through its brain the brain's attack target too
     * ({@link #dropBrainTarget}), which Mob.setTarget alone leaves (a hoglin would go on attacking).
     */
    public static void dropTarget(Mob m) {
        m.setTarget(null);
        dropBrainTarget(m);
    }

    /**
     * Erases the brain's attack target of a mob that targets through its brain ({@link #targetsThroughBrain}); nothing on
     * any other mob. A Warden's memory stays: its anger picks its target.
     */
    public static void dropBrainTarget(Mob m) {
        if (!(m instanceof Warden) && targetsThroughBrain(m)) m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
    }
}
