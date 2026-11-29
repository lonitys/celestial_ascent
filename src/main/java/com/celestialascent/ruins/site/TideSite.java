package com.celestialascent.ruins.site;

import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.ruins.RuinLoot;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.world.item.Items;

import java.util.List;

import static com.celestialascent.ruins.RuinLoot.item;
import static com.celestialascent.ruins.RuinLoot.registered;

/**
 * The tide shrine (R-2a): the coast and the sea. Its vault loot is R-1's scaffolding.
 *
 * <p>R-2: fill in {@link #vault}, {@link #lore}, {@link #arenas} and {@link #tour} here (see FrostSite); never edit
 * {@link RuinSites#ALL}, which names this ruin already.
 */
public final class TideSite implements RuinSite {
    public static final TideSite SITE = new TideSite();

    private TideSite() {}

    @Override
    public String key() {
        return "tide";
    }

    @Override
    public String structure() {
        return "tide_shrine";
    }

    /** Scaffolding from R-1 (same shape as frost's, its theme): R-2a may tune it. */
    @Override
    public RuinLoot.Vault vault() {
        return new RuinLoot.Vault("tide",
                List.of(item(Items.PRISMARINE_BRICKS, 12, 4, 12), item(Items.DARK_PRISMARINE, 8, 2, 8), item(Items.SEA_LANTERN, 6, 1, 3),
                        item(Items.PRISMARINE_SHARD, 10, 3, 9), item(Items.PRISMARINE_CRYSTALS, 6, 2, 6), item(Items.KELP, 6, 4, 12)), 2, 3,
                List.of(item(Items.COOKED_COD, 10, 2, 6), item(Items.COOKED_SALMON, 10, 2, 5), item(Items.DRIED_KELP, 8, 4, 10),
                        item(Items.EXPERIENCE_BOTTLE, 6, 1, 4), item(Items.GOLDEN_APPLE, 3, 1, 1), item(Items.TURTLE_SCUTE, 3, 1, 2)), 1, 3,
                List.of(item(Items.DIAMOND, 10, 1, 3), item(Items.GOLD_INGOT, 12, 2, 6), item(Items.EMERALD, 8, 2, 5), item(Items.NETHERITE_SCRAP, 3, 1, 1),
                        item(Items.NAUTILUS_SHELL, 4, 1, 1), registered(Economy.COINS.get(CoinTier.GOLD), 10, 1, 3), registered(Economy.COINS.get(CoinTier.SILVER), 10, 3, 9)), 1, 2,
                Titans.SIGILS.get(Element.TIDE), 0.05f, 0.25f);
    }
}
