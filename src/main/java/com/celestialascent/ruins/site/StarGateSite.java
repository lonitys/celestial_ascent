package com.celestialascent.ruins.site;

import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.empire.Empire;
import com.celestialascent.guide.GuideBook.ItemArg;
import com.celestialascent.guide.LoreEntries;
import com.celestialascent.ruins.RuinArena;
import com.celestialascent.ruins.RuinLoot;
import com.celestialascent.stars.Stars;
import net.minecraft.world.item.Items;

import java.util.List;

import static com.celestialascent.ruins.RuinLoot.item;
import static com.celestialascent.ruins.RuinLoot.registered;

/**
 * The star gate (R-2c; tools/ruins/star_gate.py): a fallen observatory round the gate to the Fallen Stars, on an island of the
 * outer End, 8 chunks from any capital (its set's exclusion zone). Its vault loot, its inscriptions, its arena (the gate's
 * plaza, measured from the pedestal) and its tour.
 */
public final class StarGateSite implements RuinSite {
    public static final StarGateSite SITE = new StarGateSite();

    /**
     * The compact gate (R-2c fix round; tools/ruins/star_gate.py compact_core): the same old gate, a forecourt and the hut
     * over its vault (built into its core, in its own rock: the main gate's rooms and loot), in the star gate's own grid cells where no island holds the whole complex (the set draws the main
     * gate nine times in ten first and tries the other when it finds no site). Its vault loot and inscriptions are the main
     * gate's (the same templates); its arena the same plaza.
     */
    public static final RuinSite COMPACT = new RuinSite() {
        @Override
        public String key() {
            return "star_gate_compact";
        }

        @Override
        public String structure() {
            return "star_gate_compact";
        }

        @Override
        public List<RuinArena> arenas() {
            return SITE.arenas();
        }

        @Override
        public Tour tour() {
            return new Tour("minecraft:the_end", new int[][]{{3000, 3000}, {-6000, 2000}},
                    new TourPieces(null, null, null, null, null, null, null), null); // (its vault is part of its core)
        }
    };

    /**
     * The medium gate (R-2c second fix round; tools/ruins/star_gate.py medium_core): the main core cut to its ring wall, the
     * archive and its vault right at the north gap, the arrival arch at the south one; in the star gate's set (main 90,
     * medium 9, compact 1). The main gate's vault loot, inscriptions and plaza.
     */
    public static final RuinSite MEDIUM = new RuinSite() {
        @Override
        public String key() {
            return "star_gate_medium";
        }

        @Override
        public String structure() {
            return "star_gate_medium";
        }

        @Override
        public List<RuinArena> arenas() {
            return SITE.arenas();
        }

        @Override
        public Tour tour() {
            return new Tour("minecraft:the_end", new int[][]{{3000, 3000}, {-6000, 2000}},
                    new TourPieces(null, "medium_hall", "vault_ante", "vault_treasury|vault_archive", "approach_gate", "approach_gate", "vault_stairs"), null);
        }
    };

    private StarGateSite() {}

    @Override
    public String key() {
        return "star_gate";
    }

    @Override
    public String structure() {
        return "star_gate";
    }

    /**
     * End-tier loot (the gate has no boss): the observatory's blocks, chorus and pearls, diamonds and coins up to the titan
     * aster; its "summoning item" is a grain of stardust now and then, a taste of what lies beyond (it calls the seraph).
     */
    @Override
    public RuinLoot.Vault vault() {
        return new RuinLoot.Vault("star_gate",
                List.of(item(Items.END_STONE_BRICKS, 12, 4, 12), item(Items.PURPUR_BLOCK, 10, 4, 12), item(Items.END_ROD, 6, 1, 4),
                        item(Items.OBSIDIAN, 6, 2, 6), item(Items.WAXED_OXIDIZED_CUT_COPPER, 5, 2, 6), item(Items.CHORUS_FLOWER, 3, 1, 2)), 2, 3,
                List.of(item(Items.CHORUS_FRUIT, 10, 2, 6), item(Items.GOLDEN_CARROT, 8, 2, 5), item(Items.ENDER_PEARL, 6, 1, 3),
                        item(Items.EXPERIENCE_BOTTLE, 6, 1, 4), item(Items.GOLDEN_APPLE, 3, 1, 1)), 1, 3,
                List.of(item(Items.DIAMOND, 10, 1, 3), item(Items.GOLD_INGOT, 12, 2, 6), item(Items.EMERALD, 8, 2, 5), item(Items.NETHERITE_SCRAP, 3, 1, 1),
                        registered(Economy.COINS.get(CoinTier.TITAN), 3, 1, 1), registered(Economy.COINS.get(CoinTier.GOLD), 10, 1, 3),
                        registered(Economy.COINS.get(CoinTier.SILVER), 10, 3, 9)), 1, 2,
                Stars.STARDUST, 0.05f, 0.25f);
    }

    @Override
    public void lore() {
        LoreEntries.ruin("star_gate", "The Star Gate", "Das Sternentor",
                "An unread inscription. It waits somewhere in the ruins round the star gate.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo in den Ruinen um das Sternentor.");
        LoreEntries.entry("star_gate", "sigil", "The Opening of the Gate", "Die Öffnung des Tores",
                "The gate does not answer to force. Crown the pedestal with a dragon's head, then show it the %s, the seal of the Empire that built this place. The floor before the pedestal will open onto the Fallen Stars. Where you arrive, a gate of starlight burns beside you: it is the only way home. Remember where it lies.",
                "Das Tor gehorcht keiner Gewalt. Kröne den Sockel mit einem Drachenkopf und zeig ihm dann das Siegel des Imperiums, das diesen Ort erbaute: %s. Der Boden vor dem Sockel öffnet sich zu den Gefallenen Sternen. Wo du ankommst, brennt neben dir ein Tor aus Sternenlicht: der einzige Weg nach Hause. Merk dir, wo es liegt.",
                new ItemArg(Empire.IMPERIAL_SEAL));
        LoreEntries.entry("star_gate", "watchers", "The Watchers of the Sky", "Die Wächter des Himmels",
                "We built the observatory at the edge of the world, where the sky is closest. For a hundred years we charted the stars that fell past the islands, and one night we saw where they came to rest: a shore of starstone beyond the void, burning with their light. The Empire wanted that shore. We built them a door.",
                "Wir bauten die Sternwarte am Rand der Welt, wo der Himmel am nächsten ist. Hundert Jahre lang verzeichneten wir die Sterne, die an den Inseln vorbeifielen, und in einer Nacht sahen wir, wo sie zur Ruhe kamen: ein Ufer aus Sternenstein jenseits der Leere, das in ihrem Licht brannte. Das Imperium wollte dieses Ufer. Wir bauten ihm eine Tür.");
        LoreEntries.entry("star_gate", "falling", "Stars That Fell", "Gefallene Sterne",
                "The fragments in the craters are not stone. Hold one to your ear and it still hums the song of the sky it fell from. Beyond the gate three such songs still burn: a seraph of light among crystal pillars, a leviathan that swims through the dark between the islands, and a herald who wears the sun. Each keeps a sanctum floating above the starstone. Do not wake them unprepared.",
                "Die Bruchstücke in den Kratern sind kein Stein. Halte eines ans Ohr, und es summt noch das Lied des Himmels, aus dem es fiel. Jenseits des Tores brennen noch drei solche Lieder: ein Seraph aus Licht zwischen Kristallsäulen, ein Leviathan, der durch das Dunkel zwischen den Inseln schwimmt, und ein Herold, der die Sonne trägt. Jeder hütet ein Heiligtum, das über dem Sternenstein schwebt. Weck sie nicht unvorbereitet.");
        LoreEntries.entry("star_gate", "beyond", "The Other Shore", "Das andere Ufer",
                "Those who went through came back changed, or not at all. They spoke of islands hanging over a sea of starstone, of broken bridges that lead nowhere, and of altars that drink stardust. Sixteen grains, they said, and something answers.",
                "Wer hindurchging, kam verändert zurück oder gar nicht. Sie sprachen von Inseln, die über einem Meer aus Sternenstein hängen, von zerbrochenen Brücken, die ins Nichts führen, und von Altären, die Sternenstaub trinken. Sechzehn Körner, sagten sie, und etwas antwortet.");
        LoreEntries.entry("star_gate", "keepers", "The Last Watch", "Die letzte Wache",
                "When the Empire fell, the dome fell with it. We sealed what was left of our charts in the vault and asked the endermen to keep it, for they never sleep and they never forget a face. Take what you need for the other shore. The stars will not wait for you.",
                "Als das Imperium fiel, stürzte die Kuppel mit ihm. Wir verschlossen, was von unseren Karten blieb, im Gewölbe und baten die Endermen, es zu hüten, denn sie schlafen nie und vergessen kein Gesicht. Nimm, was du für das andere Ufer brauchst. Die Sterne warten nicht auf dich.");
    }

    /**
     * The gate's plaza: measured from the pedestal (it stands on the floor, the gate's centre five blocks in front of it),
     * open within 12 blocks, its floor whole; no fight ring (the gate has no boss). The core is centred on the pedestal.
     */
    @Override
    public List<RuinArena> arenas() {
        return List.of(new RuinArena("gate", null, s -> s.is(Stars.STAR_GATE_PEDESTAL.get()), 12, 12, 1, 14));
    }

    @Override
    public Tour tour() {
        return new Tour("minecraft:the_end", new int[][]{{3000, 3000}, {-6000, 2000}, {2000, -7000}},
                new TourPieces("tower|chart_house", "vault_hall", "vault_ante", "vault_treasury|vault_archive", "approach_gate",
                        "approach_[ab]", "vault_stairs"),
                null);
    }
}
