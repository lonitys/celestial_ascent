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

/** The frost shrine (R-1, the pilot; tools/ruins/frost.py): its vault loot, its inscriptions, its arena and its tour. */
public final class FrostSite implements RuinSite {
    public static final FrostSite SITE = new FrostSite();

    private FrostSite() {}

    @Override
    public String key() {
        return "frost";
    }

    @Override
    public String structure() {
        return "frost_shrine";
    }

    @Override
    public RuinLoot.Vault vault() {
        return new RuinLoot.Vault("frost",
                List.of(item(Items.PACKED_ICE, 15, 4, 12), item(Items.BLUE_ICE, 8, 1, 4), item(Items.SNOW_BLOCK, 10, 4, 16), item(Items.POLISHED_DIORITE, 8, 4, 12),
                        item(Items.STONE_BRICKS, 8, 6, 16), item(Items.SOUL_LANTERN, 5, 1, 3), item(Items.SPRUCE_LOG, 6, 2, 8)), 2, 3,
                List.of(item(Items.GOLDEN_CARROT, 10, 2, 6), item(Items.BREAD, 10, 2, 5), item(Items.COOKED_SALMON, 8, 2, 5), item(Items.ARROW, 8, 6, 16),
                        item(Items.EXPERIENCE_BOTTLE, 6, 1, 4), item(Items.GOLDEN_APPLE, 3, 1, 1), item(Items.SNOWBALL, 5, 4, 16)), 1, 3,
                List.of(item(Items.DIAMOND, 10, 1, 3), item(Items.GOLD_INGOT, 12, 2, 6), item(Items.EMERALD, 8, 2, 5), item(Items.NETHERITE_SCRAP, 3, 1, 1),
                        registered(Economy.COINS.get(CoinTier.GOLD), 10, 1, 3), registered(Economy.COINS.get(CoinTier.SILVER), 10, 3, 9)), 1, 2,
                Titans.SIGILS.get(Element.FROST), 0.05f, 0.25f);
    }

    @Override
    public void lore() {
        LoreEntries.ruin("frost_shrine", "The Frost Shrine", "Der Frostschrein",
                "An unread inscription. It waits somewhere in the ruins of the frost shrine.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo in den Ruinen des Frostschreins.");
        LoreEntries.entry("frost_shrine", "choir", "The Ice Choir", "Der Eischor",
                "We were the Ice Choir. Our song kept the cold asleep beneath the ring of pillars, and the mountain kept its peace. When the Empire came for the songstones, we fell silent one by one, and the cold beneath the floor began to dream.",
                "Wir waren der Eischor. Unser Gesang hielt die Kälte unter dem Säulenring im Schlaf, und der Berg hielt Frieden. Als das Imperium die Singsteine holte, verstummten wir einer nach dem anderen, und die Kälte unter dem Boden begann zu träumen.");
        LoreEntries.entry("frost_shrine", "sigil", "The Sigil of Frost", "Das Frostsiegel",
                "To wake the sleeper, bring the %s: blue ice at its four corners, diamonds along its edges and a scrap of netherite at its heart. Lay it on the altar in the middle of the ring. The ritual is short. What follows is not.",
                "Wer den Schläfer wecken will, bringe das %s: Blaueis an seinen vier Ecken, Diamanten an seinen Kanten und ein Stück Netherit in seinem Herzen. Leg es auf den Altar in der Mitte des Rings. Das Ritual ist kurz. Was danach kommt, nicht.",
                new ItemArg(Titans.SIGILS.get(Element.FROST)));
        LoreEntries.entry("frost_shrine", "sleeper", "What Sleeps Beneath", "Was darunter schläft",
                "It wakes as a block of ice and walks as a mountain. Wounded, it freezes the ground around it, and in its anger it raises walls of glacier ice across the floor. Do not stand where its frost gathers, and never stand still when the air turns white.",
                "Es erwacht als Eisblock und geht als Berg. Verwundet lässt es den Boden um sich gefrieren, und in seinem Zorn wachsen Wände aus Gletschereis über den Boden. Steh nicht dort, wo sein Frost sich sammelt, und bleib niemals stehen, wenn die Luft weiß wird.");
        LoreEntries.entry("frost_shrine", "keepers", "The Keepers", "Die Hüter",
                "The last of us sealed the vault and bound the shardlings to guard it. They do not answer to the sleeper; they answer to no one now. Take what you need for the climb ahead, and leave the rest to the cold.",
                "Die Letzten von uns versiegelten das Gewölbe und banden die Frostsplitter an seinen Schutz. Sie gehorchen nicht dem Schläfer, sie gehorchen niemandem mehr. Nimm, was du für den Aufstieg brauchst, und überlass den Rest der Kälte.");
    }

    /** The old frost shrine's fight floor (radius 15, pillars at 12) and its ring to 24.5; the altar 3 over the floor. */
    @Override
    public List<RuinArena> arenas() {
        return List.of(RuinArena.core(15.5, 24.5, 3));
    }

    @Override
    public Tour tour() {
        // Frost shrines found from these (R-1's locate positions; the fourth now finds its neighbour: R-1's fourth straddled
        // a stony shore, which the stricter biome share refuses).
        return new Tour("minecraft:overworld", new int[][]{{-19024, 34368}, {36160, 24976}, {-41376, -18704}, {-56304, 4064}},
                new TourPieces("watch_post|shrine_house", "vault_hall", "vault_ante", "vault_treasury|vault_crypt|vault_choir", "approach_gate",
                        "approach_[ab]", "vault_stairs"),
                new BossCheck("celestialascent:frost_titan", 0.6f, "glacier_wall"));
    }
}
