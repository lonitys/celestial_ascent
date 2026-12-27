package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorTiers;
import com.celestialascent.armor.SetId;
import com.celestialascent.titans.Titans;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

public class ItemTagGen extends ItemTagsProvider {
    public ItemTagGen(PackOutput out, CompletableFuture<HolderLookup.Provider> lookup,
                      CompletableFuture<TagLookup<Block>> blockTags, ExistingFileHelper files) {
        super(out, lookup, blockTags, CelestialAscent.MODID, files);
    }

    @Override
    protected void addTags(HolderLookup.Provider lookup) {
        tag(ArmorTiers.repairTag(SetId.TITAN)).add(Titans.TITAN_SHARD.get());
        tag(ArmorTiers.repairTag(SetId.IMPERIAL)).add(com.celestialascent.empire.Empire.IMPERIAL_PLATING.get());
        tag(ArmorTiers.repairTag(SetId.STELLAR)).add(com.celestialascent.stars.Stars.STARDUST.get());
        tag(ArmorTiers.repairTag(SetId.VOID)).add(com.celestialascent.abyss.Abyss.VOID_ESSENCE.get());
        tag(ArmorTiers.repairTag(SetId.ASCENDANT));
        java.util.List<java.util.List<net.minecraft.world.item.Item>> sets = java.util.List.of(
                java.util.List.of(Titans.HELMET.get(), Titans.CHESTPLATE.get(), Titans.LEGGINGS.get(), Titans.BOOTS.get()),
                java.util.List.of(com.celestialascent.empire.Empire.HELMET.get(), com.celestialascent.empire.Empire.CHESTPLATE.get(), com.celestialascent.empire.Empire.LEGGINGS.get(), com.celestialascent.empire.Empire.BOOTS.get()),
                java.util.List.of(com.celestialascent.stars.Stars.HELMET.get(), com.celestialascent.stars.Stars.CHESTPLATE.get(), com.celestialascent.stars.Stars.LEGGINGS.get(), com.celestialascent.stars.Stars.BOOTS.get()),
                java.util.List.of(com.celestialascent.abyss.Abyss.VOID_HELMET.get(), com.celestialascent.abyss.Abyss.VOID_CHESTPLATE.get(), com.celestialascent.abyss.Abyss.VOID_LEGGINGS.get(), com.celestialascent.abyss.Abyss.VOID_BOOTS.get()),
                java.util.List.of(com.celestialascent.abyss.Abyss.ASC_HELMET.get(), com.celestialascent.abyss.Abyss.ASC_CHESTPLATE.get(), com.celestialascent.abyss.Abyss.ASC_LEGGINGS.get(), com.celestialascent.abyss.Abyss.ASC_BOOTS.get()));
        // Weapons and tools: vanilla tool tags so enchantments and tool checks apply (the multitool is all three tools; no
        // vanilla tool tag holds bows, so a bow and a crossbow go into the enchantable tags themselves).
        var weapons = tag(com.celestialascent.weapons.Weapons.WEAPONS);
        for (var tier : com.celestialascent.armor.SetId.values()) {
            var sword = com.celestialascent.weapons.Weapons.get(tier, com.celestialascent.weapons.WeaponKind.SWORD).get();
            var axe = com.celestialascent.weapons.Weapons.get(tier, com.celestialascent.weapons.WeaponKind.BATTLEAXE).get();
            var multi = com.celestialascent.weapons.Weapons.get(tier, com.celestialascent.weapons.WeaponKind.MULTITOOL).get();
            var bow = com.celestialascent.weapons.Weapons.get(tier, com.celestialascent.weapons.WeaponKind.BOW).get();
            var crossbow = com.celestialascent.weapons.Weapons.get(tier, com.celestialascent.weapons.WeaponKind.CROSSBOW).get();
            weapons.add(sword, axe, multi, bow, crossbow);
            tag(ItemTags.SWORDS).add(sword);
            tag(ItemTags.AXES).add(axe, multi);
            tag(ItemTags.PICKAXES).add(multi);
            tag(ItemTags.SHOVELS).add(multi);
            tag(net.neoforged.neoforge.common.Tags.Items.MELEE_WEAPON_TOOLS).add(sword, axe);
            tag(net.neoforged.neoforge.common.Tags.Items.MINING_TOOL_TOOLS).add(multi);
            tag(ItemTags.BOW_ENCHANTABLE).add(bow);
            tag(ItemTags.CROSSBOW_ENCHANTABLE).add(crossbow);
            tag(ItemTags.DURABILITY_ENCHANTABLE).add(bow, crossbow);
            tag(net.neoforged.neoforge.common.Tags.Items.TOOLS_BOW).add(bow);
            tag(net.neoforged.neoforge.common.Tags.Items.TOOLS_CROSSBOW).add(crossbow);
            tag(net.neoforged.neoforge.common.Tags.Items.RANGED_WEAPON_TOOLS).add(bow, crossbow);
        }
        tag(com.celestialascent.weapons.Weapons.WEAPON_ENCHANTABLE).addTags(ItemTags.SWORDS, ItemTags.AXES, com.celestialascent.weapons.Weapons.WEAPONS);
        tag(com.celestialascent.weapons.Weapons.RESONANCE_ENCHANTABLE).addTags(ItemTags.ARMOR_ENCHANTABLE, com.celestialascent.weapons.Weapons.WEAPONS);

        for (var set : sets) {
            var all = set.toArray(net.minecraft.world.item.Item[]::new);
            tag(ItemTags.HEAD_ARMOR).add(set.get(0));
            tag(ItemTags.CHEST_ARMOR).add(set.get(1));
            tag(ItemTags.LEG_ARMOR).add(set.get(2));
            tag(ItemTags.FOOT_ARMOR).add(set.get(3));
            tag(ItemTags.HEAD_ARMOR_ENCHANTABLE).add(set.get(0));
            tag(ItemTags.CHEST_ARMOR_ENCHANTABLE).add(set.get(1));
            tag(ItemTags.LEG_ARMOR_ENCHANTABLE).add(set.get(2));
            tag(ItemTags.FOOT_ARMOR_ENCHANTABLE).add(set.get(3));
            tag(ItemTags.ARMOR_ENCHANTABLE).add(all);
            tag(ItemTags.DURABILITY_ENCHANTABLE).add(all);
            tag(ItemTags.EQUIPPABLE_ENCHANTABLE).add(all);
        }

        // B2a: the boss cores an Ascension Seal is made from (not the Sentinel's drops: too common).
        tag(com.celestialascent.boss.ascension.AscensionItems.ASCENSION_CORES)
                .add(Titans.CORES.get(com.celestialascent.titans.Element.FROST).get(), Titans.CORES.get(com.celestialascent.titans.Element.TIDE).get(),
                        Titans.CORES.get(com.celestialascent.titans.Element.STORM).get(), Titans.CORES.get(com.celestialascent.titans.Element.MAGMA).get(),
                        com.celestialascent.empire.Empire.COLOSSUS_CORE.get(), com.celestialascent.stars.Stars.DORMANT_STAR_CORE.get(),
                        com.celestialascent.abyss.Abyss.VOID_HEART.get());
    }
}
