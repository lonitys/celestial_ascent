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
 * The Herald sanctum (R-2c; tools/ruins/herald.py): a sun temple of gilded stone with a cracked dais, on a sky island over
 * the Fallen Stars (fixed_y 228), a sun road of pylon islands to its arrival; its gold pillars stay the cover from the supernova. Its vault loot, inscriptions, arena and
 * tour.
 */
public final class HeraldSite implements RuinSite {
    public static final HeraldSite SITE = new HeraldSite();

    private HeraldSite() {}

    @Override
    public String key() {
        return "herald";
    }

    @Override
    public String structure() {
        return "herald_sanctum";
    }

    /**
     * One tier below the star bosses (their star core, stardust, star and ender asters): the Empire's plating and gears,
     * diamonds and netherite scrap, titan and gold asters; a grain of stardust now and then (sixteen call the herald, once the seraph and the leviathan are beaten).
     */
    @Override
    public RuinLoot.Vault vault() {
        return new RuinLoot.Vault("herald",
                List.of(item(Items.SMOOTH_SANDSTONE, 12, 4, 12), item(Items.CUT_SANDSTONE, 10, 4, 12), item(Items.CHISELED_SANDSTONE, 6, 2, 6), item(Items.SHROOMLIGHT, 5, 1, 3),
                        item(Items.WAXED_CUT_COPPER, 6, 2, 6), item(Items.ORANGE_STAINED_GLASS, 4, 2, 8)), 2, 3,
                List.of(item(Items.GOLDEN_CARROT, 10, 2, 6), item(Items.COOKED_BEEF, 8, 2, 5), item(Items.HONEY_BOTTLE, 5, 1, 3),
                        item(Items.EXPERIENCE_BOTTLE, 6, 1, 4), item(Items.GOLDEN_APPLE, 3, 1, 1)), 1, 3,
                List.of(item(Items.DIAMOND, 10, 1, 3), item(Items.GOLD_INGOT, 12, 2, 6), item(Items.EMERALD, 8, 2, 5), item(Items.NETHERITE_SCRAP, 4, 1, 1),
                        registered(Empire.IMPERIAL_PLATING, 6, 1, 3), registered(Empire.ENDER_GEAR, 4, 1, 2),
                        registered(Economy.COINS.get(CoinTier.TITAN), 6, 1, 2), registered(Economy.COINS.get(CoinTier.GOLD), 10, 1, 3)), 1, 2,
                Stars.STARDUST, 0.05f, 0.3f);
    }

    @Override
    public void lore() {
        LoreEntries.ruin("herald_sanctum", "The Herald Sanctum", "Das Heroldsheiligtum",
                "An unread inscription. It waits somewhere in the ruins of the sun temple.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo in den Ruinen des Sonnentempels.");
        LoreEntries.entry("herald_sanctum", "sigil", "The Last Dawn", "Die letzte Dämmerung",
                "Only one who has bested the seraph and the leviathan may wake the herald: the altar knows. Then lay sixteen grains of %s upon it, and the sun that died here rises one last time.",
                "Nur wer den Seraph und den Leviathan bezwungen hat, darf den Herold wecken: Der Altar weiß es. Dann leg sechzehn Körner %s auf ihn, und die Sonne, die hier starb, geht ein letztes Mal auf.",
                new ItemArg(Stars.STARDUST));
        LoreEntries.entry("herald_sanctum", "dawn", "The Temple of the Dying Sun", "Der Tempel der sterbenden Sonne",
                "This temple was built to greet the dawn, but no dawn comes to the Fallen Stars. The priests gilded every stone to catch what light was left, and when the last star fell, they gave it a body. The dais cracked beneath its first step.",
                "Dieser Tempel wurde gebaut, um die Morgendämmerung zu grüßen, doch über den Gefallenen Sternen dämmert es nie. Die Priester vergoldeten jeden Stein, um das letzte Licht zu fangen, und als der letzte Stern fiel, gaben sie ihm einen Leib. Der Sockel zerbrach unter seinem ersten Schritt.");
        LoreEntries.entry("herald_sanctum", "boss", "Behind the Pillars", "Hinter den Säulen",
                "When the herald gathers the sun into its heart, no height will save you: only stone between its light and your eyes. Hide behind the golden pillars, or build yourself a wall. Do not stand in its fire; it burns through any shield. And when it rises into the sky, keep moving: its rain follows you.",
                "Wenn der Herold die Sonne in seinem Herzen sammelt, rettet dich keine Höhe: nur Stein zwischen seinem Licht und deinen Augen. Versteck dich hinter den goldenen Säulen oder bau dir eine Mauer. Steh nicht in seinem Feuer; es brennt durch jeden Schild. Und wenn er in den Himmel steigt, bleib in Bewegung: Sein Regen folgt dir.");
        LoreEntries.entry("herald_sanctum", "keepers", "The Acolytes", "Die Akolythen",
                "The temple's acolytes still tend the embers in the vault. They have forgotten their names and their prayers, but not their duty. Their touch sears.",
                "Die Akolythen des Tempels hüten noch immer die Glut im Gewölbe. Sie haben ihre Namen und Gebete vergessen, nicht aber ihre Pflicht. Ihre Berührung versengt.");
    }

    /** The old sanctum's floor (radius 13, its pillars at 10) and a ring to 17.5; the altar on the dais, 2 over the floor. */
    @Override
    public List<RuinArena> arenas() {
        return List.of(RuinArena.core(13.5, 17.5, 2));
    }

    @Override
    public Tour tour() {
        return new Tour("celestialascent:fallen_stars", new int[][]{{1000, 1000}, {-3000, 2000}, {4000, -5000}},
                new TourPieces("isle_shrine|isle_pylon", "vault_hall", "vault_ante", "vault_treasury|vault_sun_chamber", "approach_bridge", "approach_bridge", "vault_stairs"),
                new BossCheck("celestialascent:sun_herald", 0.6f, "eclipse"));
    }
}
