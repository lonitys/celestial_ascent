package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.stars.SunFireDamage;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageType;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

/**
 * The Sun Herald's sun-fire burn ({@link SunFireDamage}): no knockback and past every shield. Deliberately not in
 * {@code #minecraft:is_fire}, so Fire Resistance does not erase it.
 */
public final class SunFireDamageTagGen extends TagsProvider<DamageType> {
    public SunFireDamageTagGen(PackOutput out, CompletableFuture<HolderLookup.Provider> lookup, ExistingFileHelper files) {
        super(out, Registries.DAMAGE_TYPE, lookup, CelestialAscent.MODID, files);
    }

    @Override
    protected void addTags(HolderLookup.Provider lookup) {
        tag(DamageTypeTags.NO_KNOCKBACK).add(SunFireDamage.TYPE);
        tag(DamageTypeTags.BYPASSES_SHIELD).add(SunFireDamage.TYPE);
    }
}
