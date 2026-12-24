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
 * The storm shrine (R-2a; tools/ruins/storm.py): a wind-scoured sanctum on the peaks and highlands. Its vault loot, its
 * inscriptions, its arena and its tour.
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

    /** The compact fallback in the storm set (fix round): the same vault, inscriptions and arena. */
    @Override
    public List<String> fallbacks() {
        return List.of("storm_shrine_compact");
    }

    /** R-1's scaffolding, kept: copper, calcite and rods, mountain food, a tier under the titan (diamonds, scrap). */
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

    @Override
    public void lore() {
        LoreEntries.ruin("storm_shrine", "The Storm Shrine", "Der Sturmschrein",
                "An unread inscription. It waits somewhere in the ruins of the storm shrine.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo in den Ruinen des Sturmschreins.");
        LoreEntries.entry("storm_shrine", "rodkeepers", "The Rod Keepers", "Die Stabhüter",
                "We raised the copper rods on the highest stone and let the sky strike them, so that it would not strike the valleys. Every bolt we caught we sang down into the floor. The Empire wanted that song for its engines. They took the rods, and the sky had nowhere left to put its anger but here.",
                "Wir errichteten die Kupferstäbe auf dem höchsten Stein und ließen den Himmel in sie einschlagen, damit er nicht in die Täler schlug. Jeden Blitz, den wir fingen, sangen wir hinab in den Boden. Das Imperium wollte dieses Lied für seine Maschinen. Sie nahmen die Stäbe, und der Himmel hatte für seinen Zorn keinen Ort mehr als diesen.");
        LoreEntries.entry("storm_shrine", "sigil", "The Sigil of the Storm", "Das Sturmsiegel",
                "To wake the storm, bring the %s: lightning rods at its four corners, amethyst shards along its edges and a scrap of netherite at its heart. Lay it on the altar in the ring and step back from the copper. It answers quickly.",
                "Wer den Sturm wecken will, bringe das %s: Blitzableiter an seinen vier Ecken, Amethystscherben an seinen Kanten und ein Stück Netherit in seinem Herzen. Leg es auf den Altar im Ring und tritt vom Kupfer zurück. Er antwortet schnell.",
                new ItemArg(Titans.SIGILS.get(Element.STORM)));
        LoreEntries.entry("storm_shrine", "sleeper", "What Gathers", "Was sich zusammenbraut",
                "It comes down as a cloud with one burning eye. Wounded, it drives six rods of its own into the floor around itself, and every few breaths the sky strikes them. Break the rods; they do not grow back. When the wind closes in from every side, run for the calm at its heart, or out of the storm altogether.",
                "Es kommt herab als Wolke mit einem einzigen brennenden Auge. Verwundet treibt es sechs eigene Stäbe in den Boden um sich, und alle paar Atemzüge schlägt der Himmel in sie ein. Zerbrich die Stäbe; sie wachsen nicht nach. Wenn der Wind sich von allen Seiten schließt, lauf in die Stille in seiner Mitte, oder ganz aus dem Sturm hinaus.");
        LoreEntries.entry("storm_shrine", "keepers", "The Keepers", "Die Hüter",
                "The last keepers sealed the vault beneath the conductor hall. The wisps that guard it were sparks once, caught from the storm and taught to wait. They wait still. They do not serve the thing on the altar; they only remember that someone told them to keep the door.",
                "Die letzten Hüter versiegelten das Gewölbe unter der Leiterhalle. Die Irrlichter, die es bewachen, waren einst Funken, aus dem Sturm gefangen und gelehrt zu warten. Sie warten noch immer. Sie dienen nicht dem Wesen auf dem Altar; sie erinnern sich nur, dass jemand ihnen befahl, die Tür zu hüten.");
    }

    /** The old storm shrine's fight floor (radius 15, pillars at 12) and its ring to 24.5; the altar 3 over the floor. */
    @Override
    public List<RuinArena> arenas() {
        return List.of(RuinArena.core(15.5, 24.5, 3));
    }

    @Override
    public Tour tour() {
        return new Tour("minecraft:overworld", TOUR_ORIGINS,
                new TourPieces("rod_tower|weather_chapel", "conductor_hall", "vault_ante", "vault_treasury|vault_capacitor|vault_crypt", "storm_gate",
                        "approach_[ab]", "vault_stairs"),
                new BossCheck("celestialascent:storm_titan", 0.6f, "thunder_clap"));
    }

    /**
     * Storm shrines found from these (dev world seed 1448277976, fresh highlands; /celestialascent ruins find): three full
     * shrines, then the compact fallback (the tour finds through the storm_shrine tag, which holds both; the boss check runs
     * on the last site, the compact one).
     */
    static final int[][] TOUR_ORIGINS = {{-24048, 30800}, {30112, 19408}, {-27936, 40352}, {-40128, -19904}};
}
