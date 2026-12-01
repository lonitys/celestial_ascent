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
 * The tide shrine (R-2a; tools/ruins/tide.py): a sunken temple of the tide on a sea shore. Its vault loot, its inscriptions,
 * its arena and its tour.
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

    /** The compact fallback in the tide set (second fix round): the same vault, inscriptions and arena. */
    @Override
    public List<String> fallbacks() {
        return List.of("tide_shrine_compact");
    }

    /** R-1's scaffolding, kept: the tide's building blocks, sea food, a tier under the titan (diamonds, scrap, a shell). */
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

    @Override
    public void lore() {
        LoreEntries.ruin("tide_shrine", "The Tide Shrine", "Der Gezeitenschrein",
                "An unread inscription. It waits somewhere in the ruins of the tide shrine.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo in den Ruinen des Gezeitenschreins.");
        LoreEntries.entry("tide_shrine", "tidecallers", "The Tide Callers", "Die Flutrufer",
                "We kept the lanterns of the shore and called the tide by its name, twice a day, as our mothers had. The sea came to the foot of the pillars and no farther. When the Empire drained the bay for its harbour, the tide stopped answering us. Something else answered instead.",
                "Wir hüteten die Laternen der Küste und riefen die Flut bei ihrem Namen, zweimal am Tag, wie unsere Mütter vor uns. Das Meer kam bis an den Fuß der Säulen und nicht weiter. Als das Imperium die Bucht für seinen Hafen trockenlegte, hörte die Flut auf, uns zu antworten. Etwas anderes antwortete an ihrer Stelle.");
        LoreEntries.entry("tide_shrine", "sigil", "The Sigil of the Tide", "Das Gezeitensiegel",
                "To call the tide home, bring the %s: prismarine shards at its four corners, nautilus shells along its edges and a scrap of netherite at its heart. Lay it on the altar between the pillars, where the floor stays dry. Then mind your footing. The sea remembers this place.",
                "Wer die Flut heimrufen will, bringe das %s: Prismarinscherben an seinen vier Ecken, Nautilusschalen an seinen Kanten und ein Stück Netherit in seinem Herzen. Leg es auf den Altar zwischen den Säulen, wo der Boden trocken bleibt. Dann achte auf deinen Stand. Das Meer erinnert sich an diesen Ort.",
                new ItemArg(Titans.SIGILS.get(Element.TIDE)));
        LoreEntries.entry("tide_shrine", "sleeper", "What Rises", "Was sich erhebt",
                "It walks out of the surf with a trident of coral and salt. Wounded, it calls the sea up around itself: a pool behind a wall of reef, one block deep, then two. Do not let it drag you into the deep. The reef holds the water in; break one stone of it and the whole tide runs away, and its strength with it.",
                "Es steigt aus der Brandung, mit einem Dreizack aus Koralle und Salz. Verwundet ruft es das Meer um sich herauf: ein Becken hinter einer Riffmauer, einen Block tief, dann zwei. Lass dich nicht ins Tiefe ziehen. Das Riff hält das Wasser; brich einen einzigen Stein heraus, und die ganze Flut läuft davon, und seine Kraft mit ihr.");
        LoreEntries.entry("tide_shrine", "keepers", "The Keepers", "Die Hüter",
                "The last of the callers sealed the cistern and left the drowned to keep it. They no longer remember whose servants they were. The crawlers in the treasury have no master at all: they guard because the tide told them to, long ago, and never told them to stop.",
                "Die letzten Rufer versiegelten die Zisterne und ließen die Ertrunkenen als Wächter zurück. Sie wissen nicht mehr, wessen Diener sie waren. Die Krabbler in der Schatzkammer haben gar keinen Herrn: Sie wachen, weil die Flut es ihnen vor langer Zeit befahl und nie befahl, damit aufzuhören.");
    }

    /** The old tide shrine's fight floor (radius 15, pillars at 12) and its ring to 24.5; the altar 3 over the floor. */
    @Override
    public List<RuinArena> arenas() {
        return List.of(RuinArena.core(15.5, 24.5, 3));
    }

    @Override
    public Tour tour() {
        return new Tour("minecraft:overworld", TOUR_ORIGINS,
                new TourPieces("lighthouse|sea_shrine", "cistern_hall", "vault_ante", "vault_treasury|vault_crypt|vault_cistern", "tide_gate",
                        "approach_[ab]", "vault_stairs"),
                new BossCheck("celestialascent:tide_titan", 0.6f, "whirlpool"));
    }

    /** Tide shrines found from these (dev world seed 1448277976, fresh coasts; /celestialascent ruins find tide_shrine x z). */
    static final int[][] TOUR_ORIGINS = {{-20000, 30000}, {30000, 20000}, {-40000, -20000},
            {-39760, -19040}}; // the compact fallback (second fix round): the nearest of the tide_shrine tag there
}
