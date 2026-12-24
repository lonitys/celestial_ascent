package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;

/**
 * The damage type of a boss's area and environmental hazards, {@code celestialascent:boss_hazard}
 * ({@link CelestialBoss#strikeHazard}). A hazard is no blow from the boss: a burn, a stream, a pool, damage over time,
 * something that falls from above or rises from below, an expanding nova that is aimed at no one. So no shield blocks it
 * ({@code #minecraft:bypasses_shield}) and it knocks nobody back ({@code #minecraft:no_knockback}): a raised shield
 * facing the boss would block rain falling from the sky, and vanilla's knockback would come from wherever the boss
 * stands. The boss's directed blows (melee, charges, projectiles, beams aimed at a player, a shockwave from the boss) stay
 * {@code mob_attack} ({@link CelestialBoss#strike}): blockable, knocked back from the boss.
 * <p>
 * Otherwise it is a boss's hit like any other: attributed to the boss (its source's entity and direct entity), scaled
 * with the difficulty as {@code mob_attack} is ({@code when_caused_by_living_non_player}, the same exhaustion), taken by
 * armour, and with a death message of its own ({@code death.attack.celestialascent.boss_hazard}). Data-driven: datagen
 * writes it ({@code DataGen}) and its tags ({@code datagen/DamageTypeTagGen}); every port's data pack needs the JSON.
 */
public final class BossHazardDamage {
    private BossHazardDamage() {}

    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "boss_hazard"));

    /** Datagen: the damage type itself, as {@code mob_attack} but with its own death message. */
    public static void bootstrap(BootstrapContext<DamageType> ctx) {
        ctx.register(TYPE, new DamageType(CelestialAscent.MODID + ".boss_hazard", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f));
    }

    /** A hazard of {@code boss}: its source and its cause are the boss. */
    public static DamageSource of(LivingEntity boss) {
        return new DamageSource(boss.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TYPE), boss);
    }
}
