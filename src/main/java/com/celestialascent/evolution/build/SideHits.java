package com.celestialascent.evolution.build;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.core.Scheduler;
import com.celestialascent.evolution.Resonance;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * The extra hits of perks and socket powers (decision C.8): Bleed's ticks, Star Blade's wave, Quake, Whirlwind, Stomper,
 * the Storm weapon's bolt. One damage type, {@code celestialascent:build_side_hit}: through the hurt cooldown, without
 * knockback (answer Q5; armour applies) and without a motion packet to a player it hits ({@code #minecraft:no_impact}: the
 * server's velocity of a player is stale), the player its cause, so a kill, a boss's poise and its loot share are the
 * player's (each reads the causing entity), and no direct entity: no source position, so a raised shield neither blocks it
 * nor, against a battleaxe in the player's hand, is disabled by it. Vanilla's hurt sets the target's cooldown and last hurt
 * even for such a hit (LivingEntity.hurt), which would swallow or cut the next real swing: {@link #hit} puts both back. A
 * side hit is no hit of the player's own weapon, no melee hit and no shot, also when an arrow's hit set it off (no damage
 * perk, no on-hit part, outside the +30 %); its kill then feeds the arrow's bow ({@link Resonance#byArrow}). On a
 * CelestialBoss it goes through its hurt and meets its 8 % cap. Data-driven: datagen writes the type (DataGen) and its tags
 * (DamageTypeTagGen).
 */
public final class SideHits {
    private SideHits() {}

    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "build_side_hit"));

    /**
     * The target whose hit's afterHit dispatch runs now ({@link #during}), or null. A side hit on it from there would nest
     * a kill inside its own hurt, and NeoForge's LivingEntity.die posts LivingDeathEvent before its dead guard, so the death
     * would be posted twice (the kill hooks, Resonance, the Trial's death listener).
     */
    private static @Nullable LivingEntity struck;

    /** Datagen: the damage type (never scaled by the difficulty; its death message {@code death.attack.celestialascent.build_side_hit}). */
    public static void bootstrap(BootstrapContext<DamageType> ctx) {
        ctx.register(TYPE, new DamageType(CelestialAscent.MODID + ".build_side_hit", DamageScaling.NEVER, 0.1f));
    }

    /** A side hit of {@code p}: the player as its cause, no direct entity (and so no source position a shield would face). */
    public static DamageSource source(ServerPlayer p) {
        return new DamageSource(p.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TYPE), null, p);
    }

    /**
     * The magic of a falling star that {@code p}'s weapon or armour called some ticks ago: vanilla's indirect magic, and told
     * from the magic of what the player does now ({@link #leftBehind}).
     */
    public static DamageSource star(ServerPlayer p) {
        return new Star(p.damageSources().indirectMagic(p, p).typeHolder(), p);
    }

    private static final class Star extends DamageSource {
        private Star(Holder<DamageType> magic, ServerPlayer p) {
            super(magic, p, p);
        }
    }

    /**
     * Whether {@code src} hurts for something that lies back, or that its player never did by hand: any side hit, a falling
     * star, Thorns. For a boss that answers whoever strikes him now: nobody is to blame for these. Everything else is a blow,
     * with whatever weapon, spell or ability of whichever mod.
     */
    public static boolean leftBehind(DamageSource src) {
        return is(src) || src instanceof Star || src.is(DamageTypes.THORNS);
    }

    public static boolean is(DamageSource src) {
        return src.is(TYPE);
    }

    /**
     * Runs {@code afterHits}, the on-hit parts of a main-target hit on {@code target} (BuildEvents.post): while they run, a
     * side hit on {@code target} is refused ({@link #hit}). Nests: the target before is put back after.
     */
    public static void during(LivingEntity target, Runnable afterHits) {
        LivingEntity outer = struck;
        struck = target;
        try {
            afterHits.run();
        } finally {
            struck = outer;
        }
    }

    /**
     * One side hit of {@code amount}; the target's hurt cooldown and last hurt are as before it. Whether the hurt landed.
     * Nothing for an amount that is no positive number, the player itself, a dead target or a player gone from the
     * target's level: logged out (Bleed ticking on after its holder left), or gone to another dimension (a player who
     * changes dimension is revived in the new level, so it is not removed). On the target whose own hit's afterHit runs
     * now ({@link #during}) it is a part's mistake: it throws in development, and in production goes the next tick (false
     * now).
     */
    public static boolean hit(ServerPlayer p, LivingEntity target, float amount) {
        if (!(amount > 0) || target == p || !target.isAlive() || p.isRemoved() || p.level() != target.level()) return false;
        if (target == struck) {
            if (!FMLEnvironment.production) {
                throw new IllegalStateException("a side hit on " + target + " from its own hit's afterHit: it goes the next tick (Scheduler.later)");
            }
            if (p.level() instanceof ServerLevel level) Scheduler.later(level, 1, Resonance.keeping(() -> hit(p, target, amount)));
            return false;
        }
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
