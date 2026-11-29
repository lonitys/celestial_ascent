package com.celestialascent.ruins;

import com.celestialascent.CelestialAscent;
import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.List;
import java.util.function.Supplier;

/**
 * The loot of the ruins' vault chests, one table per element ({@code celestialascent:chests/ruins/<id>_vault}), written by
 * datagen (datagen.RuinLootGen) from this list. Each chest rolls its table once, when first opened, like vanilla chests.
 *
 * <p>The rule (spec 4): never better than the boss's own loot. A vault gives building blocks of its theme, consumables,
 * progression materials one tier below what its boss drops, and a small chance of the boss's summoning item. It never
 * gives the boss's drops themselves, other bosses' summoning items or the mod's treasure enchantments: a GameTest rolls
 * every table and checks against the boss data (BossSummons, BossDrops) and the enchantments.
 *
 * <p>To add a vault (R-2): return a {@link Vault} from the ruin's own {@code ruins.site.<Name>Site#vault} (never edit a
 * shared list: {@link #ALL} is made from {@code RuinSites.ALL}), run datagen (after rebasing or merging), and point the
 * chests of the ruin's vault pieces at {@link Vault#table()} (tools/ruins writes {@code LootTable} into the chest's NBT).
 */
public final class RuinLoot {
    private RuinLoot() {}

    /** One possible item of a pool: weight, and a count from min to max. */
    public record Pick(Supplier<? extends ItemLike> item, int weight, int min, int max) {}

    /**
     * A vault's table: pools of building blocks, consumables and progression materials (rolls min to max each), the
     * summoning item at {@code summonChance}, and an enchanted book from {@code bookChance} (vanilla enchant_randomly).
     */
    public record Vault(String id, List<Pick> building, int buildingMin, int buildingMax, List<Pick> consumables, int consumablesMin,
                        int consumablesMax, List<Pick> progression, int progressionMin, int progressionMax,
                        Supplier<? extends ItemLike> summon, float summonChance, float bookChance) {
        public ResourceKey<LootTable> table() {
            return key(id);
        }
    }

    public static ResourceKey<LootTable> key(String id) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "chests/ruins/" + id + "_vault"));
    }

    /** A pick of a registered (deferred) item. */
    public static Pick registered(Supplier<? extends ItemLike> item, int weight, int min, int max) {
        return new Pick(item, weight, min, max);
    }

    /** A pick of a vanilla item. */
    public static Pick item(ItemLike item, int weight, int min, int max) {
        return new Pick(() -> item, weight, min, max);
    }

    /** Every ruin's vault, in the order of {@code RuinSites.ALL} (each ruin's own file returns its {@link Vault}). */
    public static final List<Vault> ALL = com.celestialascent.ruins.site.RuinSites.ALL.stream()
            .map(com.celestialascent.ruins.site.RuinSite::vault).filter(java.util.Objects::nonNull).toList();

    public static Vault get(String id) {
        for (Vault v : ALL) if (v.id().equals(id)) return v;
        return null;
    }
}
