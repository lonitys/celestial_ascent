package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaLoot;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.data.GlobalLootModifierProvider;

import java.util.concurrent.CompletableFuture;

/** The global loot modifier that keeps boss-placed blocks from dropping anything ({@link ArenaLoot}). */
public class ArenaLootGen extends GlobalLootModifierProvider {
    public ArenaLootGen(PackOutput out, CompletableFuture<HolderLookup.Provider> lookup) {
        super(out, lookup, CelestialAscent.MODID);
    }

    @Override
    protected void start() {
        add("boss_placed_blocks", new ArenaLoot.NoDrops(new LootItemCondition[]{ArenaLoot.BossPlacedBlock.INSTANCE}));
    }
}
