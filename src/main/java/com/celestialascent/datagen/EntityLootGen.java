package com.celestialascent.datagen;

import com.celestialascent.boss.BossDrops;
import com.celestialascent.core.CAReg;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.loot.EntityLootSubProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.EnchantedCountIncreaseFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;

import java.util.stream.Stream;

/** Boss loot. Each eligible player rolls the table separately (see CelestialBoss). */
public class EntityLootGen extends EntityLootSubProvider {
    public EntityLootGen(HolderLookup.Provider lookup) {
        super(FeatureFlags.REGISTRY.allFlags(), lookup);
    }

    protected LootPool.Builder fixed(ItemLike item, float min, float max) {
        return LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                .add(LootItem.lootTableItem(item).apply(SetItemCountFunction.setCount(UniformGenerator.between(min, max))));
    }

    protected LootPool.Builder looted(ItemLike item, float min, float max) {
        return LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                .add(LootItem.lootTableItem(item).apply(SetItemCountFunction.setCount(UniformGenerator.between(min, max)))
                        .apply(EnchantedCountIncreaseFunction.lootingMultiplier(registries, UniformGenerator.between(0, 1))));
    }

    /** At the book's chance: an enchanted book with one of the four enchantments, each equally likely. */
    protected LootPool.Builder book(BossDrops.Book book) {
        var enchantments = registries.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        LootPool.Builder pool = LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                .when(net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition.randomChance(book.chance()));
        for (var key : com.celestialascent.weapons.Enchants.ALL) {
            int max = com.celestialascent.weapons.Enchants.lootMaxLevel(key, book.lowerHalf());
            pool.add(LootItem.lootTableItem(net.minecraft.world.item.Items.BOOK).apply(new net.minecraft.world.level.storage.loot.functions.SetEnchantmentsFunction.Builder()
                    .withEnchantment(enchantments.getOrThrow(key), UniformGenerator.between(1, max))));
        }
        return pool;
    }

    @Override
    public void generate() {
        // Boss tables come from the shared BossDrops list, which JEI shows as well.
        for (BossDrops.Entry e : BossDrops.all()) {
            LootTable.Builder table = LootTable.lootTable();
            for (BossDrops.Drop d : e.drops()) {
                table.withPool(d.looting() ? looted(d.item().get(), d.min(), d.max()) : fixed(d.item().get(), d.min(), d.max()));
            }
            if (e.book() != null) table.withPool(book(e.book()));
            add(e.type().get(), table);
        }
        // Boss minions drop nothing (BossMinion): an empty table, as every monster type needs one.
        add(com.celestialascent.titans.Titans.FROST_SHARDLING.get(), LootTable.lootTable());
        add(com.celestialascent.titans.Titans.BRINE_CRAWLER.get(), LootTable.lootTable());
        add(com.celestialascent.titans.Titans.STORM_WISP.get(), LootTable.lootTable());
        add(com.celestialascent.titans.Titans.MAGMA_BROOD.get(), LootTable.lootTable());
        add(com.celestialascent.stars.Stars.CRYSTAL_WARDEN.get(), LootTable.lootTable());
        add(com.celestialascent.stars.Stars.STARLING.get(), LootTable.lootTable());
        add(com.celestialascent.stars.Stars.EMBER_ACOLYTE.get(), LootTable.lootTable());
        add(com.celestialascent.empire.Empire.SHIELD_DRONE.get(), LootTable.lootTable());
        add(com.celestialascent.empire.Empire.RIFTLING.get(), LootTable.lootTable());
        add(com.celestialascent.abyss.Abyss.VOID_WRAITH.get(), LootTable.lootTable()
                .withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                        .add(LootItem.lootTableItem(com.celestialascent.abyss.Abyss.VOID_ESSENCE)
                                .when(net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition.randomChance(0.2f))
                                .apply(EnchantedCountIncreaseFunction.lootingMultiplier(registries, UniformGenerator.between(0, 1))))));
    }

    @Override
    protected Stream<EntityType<?>> getKnownEntityTypes() {
        return CAReg.ENTITIES.getEntries().stream().map(Holder::value).filter(t -> t.getCategory() == net.minecraft.world.entity.MobCategory.MONSTER);
    }
}
