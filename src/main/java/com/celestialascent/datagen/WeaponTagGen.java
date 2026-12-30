package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.EntityTypeTagsProvider;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

/** Tags for the weapons update: the boss entity tag (Celestial Bane) and where the four enchantments belong. */
public final class WeaponTagGen {
    private WeaponTagGen() {}

    public static final class Entities extends EntityTypeTagsProvider {
        public Entities(PackOutput out, CompletableFuture<HolderLookup.Provider> lookup, ExistingFileHelper files) {
            super(out, lookup, CelestialAscent.MODID, files);
        }

        @Override
        protected void addTags(HolderLookup.Provider lookup) {
            tag(Weapons.BOSSES).add(Titans.FROST_TITAN.get(), Titans.TIDE_TITAN.get(), Titans.STORM_TITAN.get(), Titans.MAGMA_TITAN.get(),
                    Empire.SENTINEL.get(), Empire.COLOSSUS.get(), Stars.SERAPH.get(), Stars.LEVIATHAN.get(), Stars.HERALD.get(),
                    Abyss.VOID_SOVEREIGN.get(), com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT.get(), EntityType.ENDER_DRAGON, EntityType.WITHER);
        }
    }

    /** Treasure only: never from the enchanting table or librarians (not non_treasure, in_enchanting_table or tradeable). */
    public static final class Enchantments extends TagsProvider<Enchantment> {
        public Enchantments(PackOutput out, CompletableFuture<HolderLookup.Provider> lookup, ExistingFileHelper files) {
            super(out, Registries.ENCHANTMENT, lookup, CelestialAscent.MODID, files);
        }

        @Override
        protected void addTags(HolderLookup.Provider lookup) {
            var treasure = tag(EnchantmentTags.TREASURE);
            for (var key : Enchants.ALL) treasure.add(key);
            tag(EnchantmentTags.DAMAGE_EXCLUSIVE).add(Enchants.CELESTIAL_BANE);
            tag(Enchants.BANE_EXCLUSIVE).addTag(EnchantmentTags.DAMAGE_EXCLUSIVE).add(net.minecraft.world.item.enchantment.Enchantments.POWER);
            tag(EnchantmentTags.ARMOR_EXCLUSIVE).add(Enchants.STARWARD);
        }
    }
}
