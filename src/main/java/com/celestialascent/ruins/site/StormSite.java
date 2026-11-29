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
 * The storm shrine (R-2a): peaks and highlands. Its vault loot is R-1's scaffolding.
 *
 * <p>R-2: fill in {@link #vault}, {@link #lore}, {@link #arenas} and {@link #tour} here (see FrostSite); never edit
 * {@link RuinSites#ALL}, which names this ruin already.
 */
public final class StormSite implements RuinSite {
    public static final StormSite SITE = new StormSite();

    private StormSite() {}

    @Override
    public String key() {
        return "storm";
    }

    @Override
    public String structure() {
        return "storm_shrine";
    }

    /** Scaffolding from R-1 (same shape as frost's, its theme): R-2a may tune it. */
    @Override
    public RuinLoot.Vault vault() {
        return new RuinLoot.Vault("storm",
                List.of(item(Items.CALCITE, 12, 4, 12), item(Items.WAXED_OXIDIZED_COPPER, 8, 2, 6), item(Items.LIGHTNING_ROD, 6, 1, 3),
                        item(Items.AMETHYST_SHARD, 10, 2, 8), item(Items.POLISHED_DEEPSLATE, 8, 4, 12), item(Items.COPPER_INGOT, 10, 3, 9)), 2, 3,
                List.of(item(Items.COOKED_MUTTON, 10, 2, 6), item(Items.BREAD, 10, 2, 5), item(Items.ARROW, 8, 6, 16), item(Items.EXPERIENCE_BOTTLE, 6, 1, 4),
                        item(Items.GOLDEN_APPLE, 3, 1, 1), item(Items.FIREWORK_ROCKET, 5, 2, 6)), 1, 3,
                List.of(item(Items.DIAMOND, 10, 1, 3), item(Items.GOLD_INGOT, 12, 2, 6), item(Items.EMERALD, 8, 2, 5), item(Items.NETHERITE_SCRAP, 3, 1, 1),
                        registered(Economy.COINS.get(CoinTier.GOLD), 10, 1, 3), registered(Economy.COINS.get(CoinTier.SILVER), 10, 3, 9)), 1, 2,
                Titans.SIGILS.get(Element.STORM), 0.05f, 0.25f);
    }
}
