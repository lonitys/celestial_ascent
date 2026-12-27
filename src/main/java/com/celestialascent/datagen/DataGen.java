package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.data.event.GatherDataEvent;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class DataGen {
    private DataGen() {}

    @SubscribeEvent
    public static void gather(GatherDataEvent e) {
        DataGenerator gen = e.getGenerator();
        PackOutput out = gen.getPackOutput();
        ExistingFileHelper files = e.getExistingFileHelper();
        // Our data-driven entries (the four enchantments, the boss hazard, sun fire, the Zenith's fall and the builds' side hit damage types) on top of vanilla's, so tags and loot can refer to them.
        var datapack = gen.addProvider(e.includeServer(), new net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider(out, e.getLookupProvider(),
                new net.minecraft.core.RegistrySetBuilder().add(net.minecraft.core.registries.Registries.ENCHANTMENT, com.celestialascent.weapons.Enchants::bootstrap)
                        .add(net.minecraft.core.registries.Registries.DAMAGE_TYPE, ctx -> {
                            com.celestialascent.boss.BossHazardDamage.bootstrap(ctx);
                            com.celestialascent.stars.SunFireDamage.bootstrap(ctx);
                            com.celestialascent.zenith.ZenithFallDamage.bootstrap(ctx);
                            com.celestialascent.evolution.build.SideHits.bootstrap(ctx);
                        }),
                Set.of(CelestialAscent.MODID)));
        CompletableFuture<HolderLookup.Provider> lookup = datapack.getRegistryProvider();

        gen.addProvider(e.includeClient(), new LangGen(out));
        gen.addProvider(e.includeClient(), new LangGenDe(out));
        gen.addProvider(e.includeClient(), new BlockStateGen(out, files)); // before item models (lenient skip list)
        gen.addProvider(e.includeClient(), new ItemModelGen(out, files));

        gen.addProvider(e.includeServer(), new LootTableProvider(out, Set.of(), List.of(
                new LootTableProvider.SubProviderEntry(BlockLootGen::new, LootContextParamSets.BLOCK),
                new LootTableProvider.SubProviderEntry(EntityLootGen::new, LootContextParamSets.ENTITY),
                new LootTableProvider.SubProviderEntry(RuinLootGen::new, LootContextParamSets.CHEST)), lookup));
        gen.addProvider(e.includeServer(), new RecipeGen(out, lookup));
        BlockTagGen blockTags = gen.addProvider(e.includeServer(), new BlockTagGen(out, lookup, files));
        gen.addProvider(e.includeServer(), new ItemTagGen(out, lookup, blockTags.contentsGetter(), files));
        gen.addProvider(e.includeServer(), new EmcGen(out));
        gen.addProvider(e.includeServer(), new ArenaLootGen(out, lookup));
        gen.addProvider(e.includeServer(), new WeaponTagGen.Entities(out, lookup, files));
        gen.addProvider(e.includeServer(), new WeaponTagGen.Enchantments(out, lookup, files));
        gen.addProvider(e.includeServer(), new DamageTypeTagGen(out, lookup, files));
    }
}
