package com.celestialascent.stars;

import com.celestialascent.CelestialAscent;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageEffects;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;

/**
 * The damage type of the Sun Herald's sun fire, {@code celestialascent:sun_fire} (data-driven: datagen writes it with the
 * mod's enchantments, {@code DataGen}, and its tags, {@code datagen/SunFireDamageTagGen}). The burn of standing in sun
 * fire is no blow from the Herald: it knocks nobody back ({@code #minecraft:no_knockback}) and no shield blocks it
 * ({@code #minecraft:bypasses_shield}). It is not in {@code #minecraft:is_fire}, so a potion of Fire Resistance does not
 * erase it (sun fire is the Herald's sunlight, not a flame). It is attributed to the Herald (its source's entity), scales
 * with the difficulty as the Herald's blows do, and burns as fire sounds.
 */
public final class SunFireDamage {
    private SunFireDamage() {}

    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sun_fire"));

    /** Datagen: the damage type itself (its death message: {@code death.attack.celestialascent.sun_fire}). */
    public static void bootstrap(BootstrapContext<DamageType> ctx) {
        ctx.register(TYPE, new DamageType(CelestialAscent.MODID + ".sun_fire", DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1f,
                DamageEffects.BURNING));
    }

    /** The burn of {@code herald}'s sun fire: its source and its cause are the Herald. */
    public static DamageSource of(LivingEntity herald) {
        return new DamageSource(herald.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TYPE), herald);
    }
}
