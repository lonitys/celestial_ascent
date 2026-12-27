package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossHazardDamage;
import com.celestialascent.evolution.build.SideHits;
import com.celestialascent.stars.SunFireDamage;
import com.celestialascent.zenith.ZenithFallDamage;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageType;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

/**
 * The tags of the mod's damage types: a boss's hazards ({@link BossHazardDamage}) and the Sun Herald's sun-fire burn
 * ({@link SunFireDamage}) knock nobody back and pass every shield. The sun fire is deliberately not in
 * {@code #minecraft:is_fire}, so Fire Resistance does not erase it. The Zenith's fall rescue cost
 * ({@link ZenithFallDamage}, B3a) knocks nobody back and passes shields, armor, enchantments and effects. A build's side
 * hit ({@link SideHits}, C2) knocks nobody back, sends a player no motion and passes the hurt cooldown; armour applies.
 */
public final class DamageTypeTagGen extends TagsProvider<DamageType> {
    public DamageTypeTagGen(PackOutput out, CompletableFuture<HolderLookup.Provider> lookup, ExistingFileHelper files) {
        super(out, Registries.DAMAGE_TYPE, lookup, CelestialAscent.MODID, files);
    }

    @Override
    protected void addTags(HolderLookup.Provider lookup) {
        tag(DamageTypeTags.NO_KNOCKBACK).add(BossHazardDamage.TYPE, SunFireDamage.TYPE, ZenithFallDamage.TYPE, SideHits.TYPE);
        tag(DamageTypeTags.BYPASSES_SHIELD).add(BossHazardDamage.TYPE, SunFireDamage.TYPE, ZenithFallDamage.TYPE);
        // B3a: the fall rescue's cost passes armor, enchantments and effects (decision G).
        tag(DamageTypeTags.BYPASSES_ARMOR).add(ZenithFallDamage.TYPE);
        tag(DamageTypeTags.BYPASSES_ENCHANTMENTS).add(ZenithFallDamage.TYPE);
        tag(DamageTypeTags.BYPASSES_EFFECTS).add(ZenithFallDamage.TYPE);
        // C2: a build's side hit lands through the hurt cooldown (its helper restores the cooldown after it, SideHits.hit).
        tag(DamageTypeTags.BYPASSES_COOLDOWN).add(SideHits.TYPE);
        // Nor does it mark its target for a motion packet (LivingEntity.hurt: markHurt): a player would get the server's
        // stale velocity of it, which stops the knockback of the hit before it.
        tag(DamageTypeTags.NO_IMPACT).add(SideHits.TYPE);
    }
}
