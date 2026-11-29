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
 * The magma shrine (R-2a): the Nether's lava sea (fixed_y 31, no skirt). Its vault loot is R-1's scaffolding.
 *
 * <p>R-2: fill in {@link #vault}, {@link #lore}, {@link #arenas} and {@link #tour} here (see FrostSite); never edit
 * {@link RuinSites#ALL}, which names this ruin already.
 */
public final class MagmaSite implements RuinSite {
    public static final MagmaSite SITE = new MagmaSite();

    private MagmaSite() {}

    @Override
    public String key() {
        return "magma";
    }

    @Override
    public String structure() {
        return "magma_shrine";
    }

    /** Scaffolding from R-1 (same shape as frost's, its theme): R-2a may tune it. */
    @Override
    public RuinLoot.Vault vault() {
        return new RuinLoot.Vault("magma",
                List.of(item(Items.POLISHED_BLACKSTONE_BRICKS, 12, 4, 12), item(Items.BASALT, 10, 4, 12), item(Items.MAGMA_BLOCK, 6, 2, 6),
                        item(Items.GILDED_BLACKSTONE, 3, 1, 2), item(Items.SHROOMLIGHT, 5, 1, 3), item(Items.CRYING_OBSIDIAN, 4, 1, 3)), 2, 3,
                List.of(item(Items.COOKED_PORKCHOP, 10, 2, 6), item(Items.MAGMA_CREAM, 8, 1, 4), item(Items.BLAZE_POWDER, 6, 1, 4),
                        item(Items.EXPERIENCE_BOTTLE, 6, 1, 4), item(Items.GOLDEN_APPLE, 3, 1, 1), item(Items.GOLDEN_CARROT, 8, 2, 6)), 1, 3,
                List.of(item(Items.DIAMOND, 8, 1, 3), item(Items.GOLD_INGOT, 14, 3, 8), item(Items.QUARTZ, 10, 4, 12), item(Items.NETHERITE_SCRAP, 4, 1, 1),
                        registered(Economy.COINS.get(CoinTier.GOLD), 10, 1, 3), registered(Economy.COINS.get(CoinTier.SILVER), 10, 3, 9)), 1, 2,
                Titans.SIGILS.get(Element.MAGMA), 0.05f, 0.25f);
    }
}
