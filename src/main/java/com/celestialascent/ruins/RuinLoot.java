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
 * gives the boss's drops themselves ({@link #forbidden}: a GameTest rolls every table and checks).
 *
 * <p>To add a vault (R-2): add a {@link Vault} to {@link #ALL}, run datagen, and point the chests of the ruin's vault
 * pieces at {@link Vault#table()} (tools/ruins writes {@code LootTable} into the chest's NBT).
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
                        Supplier<? extends ItemLike> summon, float summonChance, float bookChance, List<Supplier<? extends ItemLike>> forbidden) {
        public ResourceKey<LootTable> table() {
            return key(id);
        }
    }

    public static ResourceKey<LootTable> key(String id) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "chests/ruins/" + id + "_vault"));
    }

    private static Pick p(Supplier<? extends ItemLike> item, int weight, int min, int max) {
        return new Pick(item, weight, min, max);
    }

    private static Pick v(ItemLike item, int weight, int min, int max) {
        return new Pick(() -> item, weight, min, max);
    }

    /** The titans' drops: no vault of a titan's ruin may give these. */
    private static List<Supplier<? extends ItemLike>> titanDrops() {
        return List.of(Titans.TITAN_SHARD, Titans.CORES.get(Element.FROST), Titans.CORES.get(Element.TIDE), Titans.CORES.get(Element.STORM),
                Titans.CORES.get(Element.MAGMA), Economy.COINS.get(CoinTier.TITAN), Economy.COINS.get(CoinTier.ENDER),
                Economy.COINS.get(CoinTier.STAR), Economy.COINS.get(CoinTier.VOID));
    }

    public static final List<Vault> ALL = List.of(
            new Vault("frost",
                    List.of(v(Items.PACKED_ICE, 15, 4, 12), v(Items.BLUE_ICE, 8, 1, 4), v(Items.SNOW_BLOCK, 10, 4, 16), v(Items.POLISHED_DIORITE, 8, 4, 12),
                            v(Items.STONE_BRICKS, 8, 6, 16), v(Items.SOUL_LANTERN, 5, 1, 3), v(Items.SPRUCE_LOG, 6, 2, 8)), 2, 3,
                    List.of(v(Items.GOLDEN_CARROT, 10, 2, 6), v(Items.BREAD, 10, 2, 5), v(Items.COOKED_SALMON, 8, 2, 5), v(Items.ARROW, 8, 6, 16),
                            v(Items.EXPERIENCE_BOTTLE, 6, 1, 4), v(Items.GOLDEN_APPLE, 3, 1, 1), v(Items.SNOWBALL, 5, 4, 16)), 1, 3,
                    List.of(v(Items.DIAMOND, 10, 1, 3), v(Items.GOLD_INGOT, 12, 2, 6), v(Items.EMERALD, 8, 2, 5), v(Items.NETHERITE_SCRAP, 3, 1, 1),
                            p(Economy.COINS.get(CoinTier.GOLD), 10, 1, 3), p(Economy.COINS.get(CoinTier.SILVER), 10, 3, 9)), 1, 2,
                    Titans.SIGILS.get(Element.FROST), 0.05f, 0.25f, titanDrops())
    );

    public static Vault get(String id) {
        for (Vault v : ALL) if (v.id().equals(id)) return v;
        return null;
    }
}
