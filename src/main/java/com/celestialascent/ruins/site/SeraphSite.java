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
 * The Seraph sanctum (R-2c; tools/ruins/seraph.py): a white and gold celestial cloister on a sky island over the Fallen
 * Stars (fixed_y 232): a quatrefoil cloister, its debris islands linked by broken bridges, a stair down to the plain. Its vault loot, inscriptions, arena and tour.
 */
public final class SeraphSite implements RuinSite {
    public static final SeraphSite SITE = new SeraphSite();

    private SeraphSite() {}

    @Override
    public String key() {
        return "seraph";
    }

    @Override
    public String structure() {
        return "seraph_sanctum";
    }

    /**
     * One tier below the star bosses (their star core, stardust, star and ender asters): the Empire's plating and gears,
     * diamonds and netherite scrap, titan and gold asters; a grain of stardust now and then (sixteen call the seraph).
     */
    @Override
    public RuinLoot.Vault vault() {
        return new RuinLoot.Vault("seraph",
                List.of(item(Items.QUARTZ_BLOCK, 12, 4, 12), item(Items.SMOOTH_QUARTZ, 10, 4, 12), item(Items.CALCITE, 8, 4, 12), item(Items.END_ROD, 6, 1, 4),
                        item(Items.GLOWSTONE, 4, 1, 3), item(Items.WAXED_CUT_COPPER, 5, 2, 6)), 2, 3,
                List.of(item(Items.GOLDEN_CARROT, 10, 2, 6), item(Items.GLISTERING_MELON_SLICE, 6, 2, 5), item(Items.HONEY_BOTTLE, 6, 1, 3),
                        item(Items.EXPERIENCE_BOTTLE, 6, 1, 4), item(Items.GOLDEN_APPLE, 3, 1, 1)), 1, 3,
                List.of(item(Items.DIAMOND, 10, 1, 3), item(Items.GOLD_INGOT, 12, 2, 6), item(Items.EMERALD, 8, 2, 5), item(Items.NETHERITE_SCRAP, 4, 1, 1),
                        registered(Empire.IMPERIAL_PLATING, 6, 1, 3), registered(Empire.ENDER_GEAR, 4, 1, 2),
                        registered(Economy.COINS.get(CoinTier.TITAN), 6, 1, 2), registered(Economy.COINS.get(CoinTier.GOLD), 10, 1, 3)), 1, 2,
                Stars.STARDUST, 0.05f, 0.3f);
    }

    @Override
    public void lore() {
        LoreEntries.ruin("seraph_sanctum", "The Seraph Sanctum", "Das Seraphenheiligtum",
                "An unread inscription. It waits somewhere in the ruins of the seraph's cloister.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo in den Ruinen des Seraphenklosters.");
        LoreEntries.entry("seraph_sanctum", "sigil", "The Offering of Light", "Die Gabe des Lichts",
                "The altar drinks starlight. Lay sixteen grains of %s upon it, and the light that sleeps in the cloister gathers itself into wings. It answers every offering, and it has never once been merciful.",
                "Der Altar trinkt Sternenlicht. Leg sechzehn Körner %s auf ihn, und das Licht, das im Kloster schläft, sammelt sich zu Flügeln. Es antwortet auf jede Gabe, und es war noch nie gnädig.",
                new ItemArg(Stars.STARDUST));
        LoreEntries.entry("seraph_sanctum", "hymn", "The Hymn of the Cloister", "Der Hymnus des Klosters",
                "We sang here before the islands broke. The cloister turned with the stars, and every pillar held a crystal that sang back. When the sky fell, our song became a creature of light, and it would not let the silence in. It still keeps the cloister, and it still sings.",
                "Wir sangen hier, bevor die Inseln zerbrachen. Das Kloster drehte sich mit den Sternen, und jede Säule trug einen Kristall, der zurücksang. Als der Himmel fiel, wurde unser Gesang zu einem Wesen aus Licht, und es ließ die Stille nicht herein. Es hütet das Kloster noch immer, und es singt noch immer.");
        LoreEntries.entry("seraph_sanctum", "boss", "The Crystal Wards", "Die Kristallwehr",
                "When the seraph is wounded, crystal pillars rise around it and turn your blows aside. Break the crystals at their tops: the rest crumbles with them. Its lances fall where you will stand, not where you stand. When the ring of light races over the floor, leap it. And when three crystals sing around it at the end, break them before they burst.",
                "Wird der Seraph verwundet, wachsen Kristallsäulen um ihn empor und lenken deine Schläge ab. Zerbrich die Kristalle an ihrer Spitze: Der Rest zerfällt mit ihnen. Seine Lanzen fallen dorthin, wo du stehen wirst, nicht dorthin, wo du stehst. Wenn der Lichtring über den Boden rast, spring darüber. Und wenn am Ende drei Kristalle um ihn singen, zerbrich sie, bevor sie bersten.");
        LoreEntries.entry("seraph_sanctum", "keepers", "The Crystal Wardens", "Die Wächter aus Kristall",
                "The last of the choir grew wardens out of the cloister's crystal to keep the vault. They hover a hand above the floor, and their touch steals strength. They belong to no one now, not even to the light.",
                "Die Letzten des Chors ließen aus dem Kristall des Klosters Wächter wachsen, die das Gewölbe hüten. Sie schweben eine Handbreit über dem Boden, und ihre Berührung raubt Kraft. Sie gehören niemandem mehr, nicht einmal dem Licht.");
    }

    /** The old sanctum's floor (radius 13, its pillars at 10) and a ring to 17.5; the altar on the dais, 2 over the floor. */
    @Override
    public List<RuinArena> arenas() {
        return List.of(RuinArena.core(13.5, 17.5, 2));
    }

    @Override
    public Tour tour() {
        return new Tour("celestialascent:fallen_stars", new int[][]{{1000, 1000}, {-3000, 2000}, {4000, -5000}},
                new TourPieces("isle_shrine|isle_fragment", "vault_hall", "vault_ante", "vault_treasury|vault_choir", "approach_bridge", "approach_bridge", "vault_stairs"),
                new BossCheck("celestialascent:astral_seraph", 0.6f, "light_lances"));
    }
}
