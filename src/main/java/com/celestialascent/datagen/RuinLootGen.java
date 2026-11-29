package com.celestialascent.datagen;

import com.celestialascent.ruins.RuinLoot;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.loot.LootTableSubProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;

import java.util.List;
import java.util.function.BiConsumer;

/** The ruins' vault chest tables, from {@link RuinLoot#ALL}. */
public class RuinLootGen implements LootTableSubProvider {
    private final HolderLookup.Provider registries;

    public RuinLootGen(HolderLookup.Provider registries) {
        this.registries = registries;
    }

    private static LootPool.Builder pool(List<RuinLoot.Pick> picks, int min, int max) {
        LootPool.Builder pool = LootPool.lootPool().setRolls(UniformGenerator.between(min, max));
        for (RuinLoot.Pick p : picks) {
            var entry = LootItem.lootTableItem(p.item().get()).setWeight(p.weight());
            if (p.max() > 1 || p.min() != 1) entry.apply(SetItemCountFunction.setCount(UniformGenerator.between(p.min(), p.max())));
            pool.add(entry);
        }
        return pool;
    }

    @Override
    public void generate(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> out) {
        for (RuinLoot.Vault v : RuinLoot.ALL) {
            LootTable.Builder table = LootTable.lootTable()
                    .withPool(pool(v.building(), v.buildingMin(), v.buildingMax()))
                    .withPool(pool(v.consumables(), v.consumablesMin(), v.consumablesMax()))
                    .withPool(pool(v.progression(), v.progressionMin(), v.progressionMax()))
                    .withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1)).when(LootItemRandomChanceCondition.randomChance(v.summonChance()))
                            .add(LootItem.lootTableItem(v.summon().get())))
                    .withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1)).when(LootItemRandomChanceCondition.randomChance(v.bookChance()))
                            .add(LootItem.lootTableItem(Items.BOOK).apply(EnchantRandomlyFunction.randomApplicableEnchantment(registries))));
            out.accept(v.table(), table);
        }
    }
}
