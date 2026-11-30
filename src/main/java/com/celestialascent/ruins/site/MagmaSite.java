package com.celestialascent.ruins.site;

import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.guide.GuideBook.ItemArg;
import com.celestialascent.guide.LoreEntries;
import com.celestialascent.ruins.RuinArena;
import com.celestialascent.ruins.RuinLoot;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.world.item.Items;

import java.util.List;

import static com.celestialascent.ruins.RuinLoot.item;
import static com.celestialascent.ruins.RuinLoot.registered;

/**
 * The magma shrine (R-2a; tools/ruins/magma.py): a sunken forge-temple out on the Nether's lava sea (fixed_y 31, no skirt,
 * every piece rigid). Its vault loot, its inscriptions, its arena and its tour.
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

    /** R-1's scaffolding, kept: blackstone, basalt and magma, nether food, a tier under the titan (diamonds, gold, scrap). */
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

    @Override
    public void lore() {
        LoreEntries.ruin("magma_shrine", "The Magma Shrine", "Der Magmaschrein",
                "An unread inscription. It waits somewhere in the ruins of the magma shrine.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo in den Ruinen des Magmaschreins.");
        LoreEntries.entry("magma_shrine", "smiths", "The Titan Smiths", "Die Titanenschmiede",
                "Here we forged for the titans: chains for the sea, rods for the storm, crowns of ice for the north. The fire came up through the lava to our anvils and asked nothing in return. When the Empire took our hammers for its legions, the fire began to ask. Now it only takes.",
                "Hier schmiedeten wir für die Titanen: Ketten für das Meer, Stäbe für den Sturm, Kronen aus Eis für den Norden. Das Feuer stieg durch die Lava zu unseren Ambossen herauf und verlangte nichts dafür. Als das Imperium unsere Hämmer für seine Legionen nahm, begann das Feuer zu verlangen. Jetzt nimmt es nur noch.");
        LoreEntries.entry("magma_shrine", "sigil", "The Sigil of Magma", "Das Magmasiegel",
                "To light the forge again, bring the %s: magma cream at its four corners, blaze rods along its edges and a scrap of netherite at its heart. Lay it on the altar at the heart of the floor, and keep solid stone at your back. The lava is closer than it looks.",
                "Wer die Schmiede wieder entfachen will, bringe das %s: Magmacreme an seinen vier Ecken, Lohenruten an seinen Kanten und ein Stück Netherit in seinem Herzen. Leg es auf den Altar im Herzen des Bodens, und halte festen Stein in deinem Rücken. Die Lava ist näher, als sie aussieht.",
                new ItemArg(Titans.SIGILS.get(Element.MAGMA)));
        LoreEntries.entry("magma_shrine", "sleeper", "What Burns", "Was brennt",
                "It rises out of the lava with a fist of molten rock. It charges across the floor and punches cracks into it; wounded, it splits the shrine's own stones and fills them with magma. It will not chase you over the lava, and it stops at the edge. So should you: one throw too many, and the sea takes you.",
                "Es steigt aus der Lava, mit einer Faust aus geschmolzenem Fels. Es stürmt über den Boden und schlägt Risse hinein; verwundet spaltet es die Steine des Schreins selbst und füllt sie mit Magma. Über die Lava folgt es dir nicht, am Rand bleibt es stehen. Das solltest du auch: ein Wurf zu viel, und das Meer holt dich.");
        LoreEntries.entry("magma_shrine", "keepers", "The Keepers", "Die Hüter",
                "The cubes in the treasury were drops of the first lava we tamed. They still fear the hammer, but not thieves. Take what you need for the fight. The brood that keeps the door belongs to no titan, and it will not follow you up.",
                "Die Würfel in der Schatzkammer waren Tropfen der ersten Lava, die wir zähmten. Sie fürchten noch den Hammer, aber keine Diebe. Nimm, was du für den Kampf brauchst. Die Brut, die die Tür hütet, gehört keinem Titanen, und sie folgt dir nicht hinauf.");
    }

    /** The old magma shrine's fight floor (radius 15, pillars at 12) and its ring to 24.5; the altar 3 over the floor. */
    @Override
    public List<RuinArena> arenas() {
        return List.of(RuinArena.core(15.5, 24.5, 3));
    }

    @Override
    public Tour tour() {
        return new Tour("minecraft:the_nether", TOUR_ORIGINS,
                new TourPieces("forge_tower|forge_shrine", "crucible_hall", "vault_ante", "vault_treasury|vault_forge|vault_crucible", "magma_gate",
                        "approach_[ab]", "vault_stairs"),
                new BossCheck("celestialascent:magma_titan", 0.6f, "magma_fist"));
    }

    /** Magma shrines found from these (the dev world's Nether, seed 1448277976 land nobody generated; /celestialascent ruins find). */
    static final int[][] TOUR_ORIGINS = {{-3000, 4000}, {4000, 3000}, {-5000, -4000}};
}
