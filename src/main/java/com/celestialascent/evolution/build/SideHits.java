package com.celestialascent.evolution.build;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * The extra hits of perks and socket powers (decision C.8): Bleed's ticks, Star Blade's wave, Quake, Whirlwind, Stomper,
 * the Storm weapon's bolt. One damage type, {@code celestialascent:build_side_hit}: through the hurt cooldown and without
 * knockback (answer Q5; armour applies), the player its cause and its direct entity, so a kill, a boss's poise and its loot
 * share are the player's. Vanilla's hurt sets the target's cooldown and last hurt even for such a hit (LivingEntity.hurt),
 * which would swallow or cut the next real swing: {@link #hit} puts both back. A side hit is no melee hit (no damage perk,
 * no on-hit part, outside the +30 %); on a CelestialBoss it goes through its hurt and meets its 8 % cap. Data-driven:
 * datagen writes the type (DataGen) and its tags (DamageTypeTagGen).
 */
public final class SideHits {
    private SideHits() {}

    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "build_side_hit"));

    /** Datagen: the damage type (never scaled by the difficulty; its death message {@code death.attack.celestialascent.build_side_hit}). */
    public static void bootstrap(BootstrapContext<DamageType> ctx) {
        ctx.register(TYPE, new DamageType(CelestialAscent.MODID + ".build_side_hit", DamageScaling.NEVER, 0.1f));
    }

    /** A side hit of {@code p}: the player as its cause and its direct entity. */
    public static DamageSource source(ServerPlayer p) {
        return new DamageSource(p.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TYPE), p);
    }

    public static boolean is(DamageSource src) {
        return src.is(TYPE);
    }

    /** One side hit of {@code amount}; the target's hurt cooldown and last hurt are as before it. Whether the hurt landed. */
    public static boolean hit(ServerPlayer p, LivingEntity target, float amount) {
        if (amount <= 0 || target == p || !target.isAlive()) return false;
        int cooldown = target.invulnerableTime;
        float last = target.lastHurt;
        try {
            return target.hurt(source(p), amount);
        } finally {
            target.invulnerableTime = cooldown;
            target.lastHurt = last;
        }
    }

    /** A side hit on each target; how many it hurt. */
    public static int hitAll(ServerPlayer p, Collection<? extends LivingEntity> targets, float amount) {
        int n = 0;
        for (LivingEntity t : List.copyOf(targets)) if (hit(p, t, amount)) n++;
        return n;
    }

    /** The monsters an area's side hit strikes (AbilityTargets.monstersNear), without the target already struck (decision B.11). */
    public static List<LivingEntity> around(ServerPlayer p, Vec3 centre, double radius, @Nullable Entity except) {
        List<LivingEntity> out = new ArrayList<>(AbilityTargets.monstersNear(p, centre, radius));
        out.removeIf(e -> e == except);
        return out;
    }
}
