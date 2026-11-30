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
 * The Leviathan sanctum (R-2c; tools/ruins/leviathan.py): a nebula-stained observatory torn open, on sky islands over the
 * Fallen Stars (fixed_y 236). The arena has its own round island of the old size, so the leviathan's rim break runs all the
 * way round it; the observatory's islands stand round it. Its vault loot, inscriptions, arena and tour.
 */
public final class LeviathanSite implements RuinSite {
    public static final LeviathanSite SITE = new LeviathanSite();

    private LeviathanSite() {}

    @Override
    public String key() {
        return "leviathan";
    }

    @Override
    public String structure() {
        return "leviathan_sanctum";
    }

    /**
     * One tier below the star bosses (their star core, stardust, star and ender asters): the Empire's plating and gears,
     * diamonds and netherite scrap, titan and gold asters; a grain of stardust now and then (sixteen call the leviathan).
     */
    @Override
    public RuinLoot.Vault vault() {
        return new RuinLoot.Vault("leviathan",
                List.of(item(Items.PURPUR_BLOCK, 12, 4, 12), item(Items.AMETHYST_SHARD, 8, 2, 6), item(Items.PURPLE_STAINED_GLASS, 6, 2, 8), item(Items.CRYING_OBSIDIAN, 4, 1, 3),
                        item(Items.END_ROD, 6, 1, 4), item(Items.TINTED_GLASS, 4, 1, 3)), 2, 3,
                List.of(item(Items.GOLDEN_CARROT, 10, 2, 6), item(Items.CHORUS_FRUIT, 8, 2, 6), item(Items.PHANTOM_MEMBRANE, 4, 1, 2),
                        item(Items.EXPERIENCE_BOTTLE, 6, 1, 4), item(Items.GOLDEN_APPLE, 3, 1, 1)), 1, 3,
                List.of(item(Items.DIAMOND, 10, 1, 3), item(Items.GOLD_INGOT, 12, 2, 6), item(Items.EMERALD, 8, 2, 5), item(Items.NETHERITE_SCRAP, 4, 1, 1),
                        registered(Empire.IMPERIAL_PLATING, 6, 1, 3), registered(Empire.ENDER_GEAR, 4, 1, 2),
                        registered(Economy.COINS.get(CoinTier.TITAN), 6, 1, 2), registered(Economy.COINS.get(CoinTier.GOLD), 10, 1, 3)), 1, 2,
                Stars.STARDUST, 0.05f, 0.3f);
    }

    @Override
    public void lore() {
        LoreEntries.ruin("leviathan_sanctum", "The Leviathan Sanctum", "Das Leviathanheiligtum",
                "An unread inscription. It waits somewhere in the ruins of the torn observatory.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo in den Ruinen der zerrissenen Sternwarte.");
        LoreEntries.entry("leviathan_sanctum", "sigil", "Bait for the Deep Sky", "Köder für den tiefen Himmel",
                "It hunts the dark between the islands and follows the scent of starlight. Lay sixteen grains of %s on the altar and step back from the edge. It does not rise. It surfaces.",
                "Es jagt im Dunkel zwischen den Inseln und folgt dem Duft des Sternenlichts. Leg sechzehn Körner %s auf den Altar und tritt vom Rand zurück. Es steigt nicht auf. Es taucht auf.",
                new ItemArg(Stars.STARDUST));
        LoreEntries.entry("leviathan_sanctum", "torn", "The Night the Dome Tore", "Die Nacht, in der die Kuppel riss",
                "We watched the nebula through the great telescope for forty years. On the last night something in it watched back. It came through the dome like a whale through ice and took half the island with it. What is left still drifts where it was thrown.",
                "Vierzig Jahre lang beobachteten wir den Nebel durch das große Teleskop. In der letzten Nacht sah etwas darin zurück. Es brach durch die Kuppel wie ein Wal durchs Eis und riss die halbe Insel mit sich. Was übrig ist, treibt noch dort, wohin es geschleudert wurde.");
        LoreEntries.entry("leviathan_sanctum", "boss", "Its Hunger", "Sein Hunger",
                "When it is near death it tears the island's rim away, so do not fight it at the edge. It dives through stone and bursts up beneath its prey. At the end it opens its maw and drinks everything near: run from its mouth, and walk against its pull when the tide comes.",
                "Wenn es dem Tod nahe ist, reißt es den Rand der Insel ab, also kämpfe nicht an der Kante. Es taucht durch Stein und bricht unter seiner Beute hervor. Am Ende öffnet es sein Maul und trinkt alles in seiner Nähe: Lauf vor seinem Maul davon, und geh gegen seinen Sog an, wenn die Flut kommt.");
        LoreEntries.entry("leviathan_sanctum", "keepers", "The Starlings", "Die Sternlinge",
                "Its young nest in the warmth of the vault: small serpents of its own scales whose bite withers. The keepers fed them once. Now nothing feeds them but whoever opens the door.",
                "Seine Jungen nisten in der Wärme des Gewölbes: kleine Schlangen aus seinen eigenen Schuppen, deren Biss verdorren lässt. Einst fütterten die Hüter sie. Jetzt füttert sie nur noch, wer die Tür öffnet.");
    }

    /** The old sanctum's floor (radius 13, its pillars at 10) and a ring to 17.5; the altar on the dais, 2 over the floor. */
    @Override
    public List<RuinArena> arenas() {
        // The arena is its own round island (radius 13.6 to 14.6): its fight ring is the island's edge beyond the old floor.
        return List.of(RuinArena.core(13.5, 14.5, 2));
    }

    @Override
    public Tour tour() {
        return new Tour("celestialascent:fallen_stars", new int[][]{{1000, 1000}, {-3000, 2000}, {4000, -5000}},
                new TourPieces("isle_ribs|isle_telescope", "vault_hall", "vault_ante", "vault_treasury|vault_orrery", "approach_bridge", "approach_bridge", "vault_stairs"),
                new BossCheck("celestialascent:nebula_leviathan", 0.3f, "star_rain"));
    }
}
