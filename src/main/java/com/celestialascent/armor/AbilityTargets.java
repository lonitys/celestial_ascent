package com.celestialascent.armor;

import com.celestialascent.boss.CelestialBoss;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Who a set ability may touch (C1 decision C.5). A boss is never pulled (Void Rift), blinded (Supernova), pushed (a titan's
 * tide) or fooled by a decoy (Afterimage); every ability's damage reaches it through its own hurt, under its 8 % cap. A
 * player's ally ({@link PlayerAlly}) is never hit.
 */
public final class AbilityTargets {
    private AbilityTargets() {}

    /** Whether {@code e} is a boss for the abilities' limits: every CelestialBoss, minor bosses and guards too; minions are not. */
    public static boolean boss(@Nullable Entity e) {
        return e instanceof CelestialBoss;
    }

    /** Whether {@code e} fights for a player (a PlayerAlly). */
    public static boolean ally(@Nullable Entity e) {
        return e instanceof PlayerAlly;
    }

    /** Whether one of {@code p}'s abilities may hit {@code e}: a living Enemy (bosses and minions too), not {@code p}, no ally. */
    public static boolean monster(ServerPlayer p, @Nullable Entity e) {
        return e != p && e instanceof LivingEntity le && le.isAlive() && !le.isSpectator() && e instanceof Enemy && !ally(e);
    }

    /** The monsters ({@link #monster}) whose body is within {@code r} blocks of {@code centre}. */
    public static List<LivingEntity> monstersNear(ServerPlayer p, Vec3 centre, double r) {
        AABB box = new AABB(centre, centre).inflate(r + 2);
        return p.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> monster(p, e) && e.getBoundingBox().distanceToSqr(centre) <= r * r);
    }
}
