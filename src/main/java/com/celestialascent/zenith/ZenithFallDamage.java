package com.celestialascent.zenith;

import com.celestialascent.CelestialAscent;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.Level;

/**
 * The fall rescue's cost, {@code celestialascent:zenith_fall} (B3a decision G): no blow of the boss (outside R1 to R3 and
 * BossTuning), never scaled by the difficulty; it passes armor, enchantments and effects and knocks nobody back (its
 * tags: datagen/DamageTypeTagGen). FallRescue never lets it kill.
 */
public final class ZenithFallDamage {
    private ZenithFallDamage() {}

    public static final ResourceKey<DamageType> TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "zenith_fall"));

    /** Datagen: the damage type (its death message, never shown: {@code death.attack.celestialascent.zenith_fall}). */
    public static void bootstrap(BootstrapContext<DamageType> ctx) {
        ctx.register(TYPE, new DamageType(CelestialAscent.MODID + ".zenith_fall", DamageScaling.NEVER, 0.0f));
    }

    public static DamageSource of(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(TYPE));
    }
}
