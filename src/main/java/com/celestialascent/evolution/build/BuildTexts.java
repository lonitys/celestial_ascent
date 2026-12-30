package com.celestialascent.evolution.build;

import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.socket.PowerId;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What every perk, every kind of piece and every boss power is called and says, English and German side by side: the one
 * place these texts are written. The language files take them from here (datagen.BuildLang), and with those the tooltips, the
 * station and JEI; so do the Codex's lists (guide.GuideChapters, {@link #list}). A new perk or power gets its text here. The
 * writing rules are BuildLang's.
 */
public final class BuildTexts {
    private BuildTexts() {}

    /** The two languages, as every {@code lang} here counts them. */
    public static final int EN = 0, DE = 1;

    // name and text in English, name and text in German; a kind's name and a power's line: English, German
    private static final Map<PerkId, String[]> PERKS = new EnumMap<>(PerkId.class);
    private static final Map<PerkKind, String[]> KINDS = new EnumMap<>(PerkKind.class);
    private static final Map<PowerId, String[]> POWERS = new EnumMap<>(PowerId.class), RANGED = new EnumMap<>(PowerId.class);
    /** Between a power's text and the one it has on a bow or crossbow, in the Codex's list. */
    private static final String[] ON_RANGED = {"; on a bow or crossbow: ", "; auf Bogen oder Armbrust: "};

    public static String name(PerkId id, int lang) {
        return of(PERKS, id)[2 * lang];
    }

    public static String text(PerkId id, int lang) {
        return of(PERKS, id)[2 * lang + 1];
    }

    public static String name(PerkKind kind, int lang) {
        return of(KINDS, kind)[lang];
    }

    public static String text(PowerId id, int lang) {
        return of(POWERS, id)[lang];
    }

    /** What a weapon power says on a bow or crossbow (PowerId.rangedLineKey): the same, unless it does something else there. */
    public static String rangedText(PowerId id, int lang) {
        return RANGED.containsKey(id) ? RANGED.get(id)[lang] : text(id, lang);
    }

    /** The Codex's list of a kind's eight perks, in stage order: a line each, "%s: " (its name) and its text. */
    public static String list(PerkKind kind, int lang) {
        return lines(PerkId.of(kind), id -> text(id, lang));
    }

    /**
     * The Codex's list of a side's eleven powers, in ladder order: a line each, "%s: " (its boss) and its text, with the one on
     * a bow or crossbow after it where that is another.
     */
    public static String list(PowerId.Side side, int lang) {
        return lines(PowerId.of(side), id -> text(id, lang) + (RANGED.containsKey(id) ? ON_RANGED[lang] + rangedText(id, lang) : ""));
    }

    private static <T> String lines(List<T> ids, Function<T, String> text) {
        return ids.stream().map(id -> "%s: " + text.apply(id)).collect(Collectors.joining("\n"));
    }

    private static <T> String[] of(Map<T, String[]> texts, T id) {
        String[] t = texts.get(id);
        if (t == null) throw new IllegalStateException("no text for " + id);
        return t;
    }

    private static void perk(PerkId id, String en, String enText, String de, String deText) {
        PERKS.put(id, new String[]{en, numbers(enText, id.shown(), EN), de, numbers(deText, id.shown(), DE)});
    }

    private static void kind(PerkKind kind, String en, String de) {
        KINDS.put(kind, new String[]{en, de});
    }

    private static void power(PowerId id, String en, String de) {
        POWERS.put(id, new String[]{en, de});
    }

    /** What a weapon power says on a bow or crossbow, where that is another text. */
    private static void ranged(PowerId id, String en, String de) {
        RANGED.put(id, new String[]{numbers(en, id.rangedShown(), EN), numbers(de, id.rangedShown(), DE)});
    }

    /** {@code text} with {0}, {1}... replaced by the numbers its perk or power shows, in their order, as the language writes them. */
    private static String numbers(String text, List<Shown> shown, int lang) {
        for (int i = 0; i < shown.size(); i++) text = text.replace("{" + i + "}", lang == DE ? shown.get(i).de() : shown.get(i).en());
        return text;
    }

    static {
        // ---- the kinds
        kind(PerkKind.HELMET, "Helmet", "Helm");
        kind(PerkKind.CHESTPLATE, "Chestplate", "Harnisch");
        kind(PerkKind.LEGGINGS, "Leggings", "Beinschutz");
        kind(PerkKind.BOOTS, "Boots", "Stiefel");
        kind(PerkKind.SWORD, "Sword", "Schwert");
        kind(PerkKind.BATTLEAXE, "Battleaxe", "Kampfaxt");
        kind(PerkKind.MULTITOOL, "Multitool", "Multiwerkzeug");
        kind(PerkKind.BOW, "Bow", "Bogen");
        kind(PerkKind.CROSSBOW, "Crossbow", "Armbrust");

        // ---- the perks (spec §3.2; the names are final)
        perk(PerkId.HUNTERS_SIGHT, "Hunter's Sight", "Monsters under your crosshair within 32 blocks glow for you for 5 s",
                "Jägerblick", "Monster unter deinem Fadenkreuz im Umkreis von 32 Blöcken leuchten 5 s lang für dich auf");
        perk(PerkId.CLEAR_HEAD, "Clear Head", "Blindness and Nausea last half as long",
                "Klarer Kopf", "Blindheit und Übelkeit halten nur halb so lange an");
        perk(PerkId.HEADHUNTER, "Headhunter", "Critical hits deal 10%% more damage",
                "Kopfjäger", "Kritische Treffer verursachen 10 %% mehr Schaden");
        perk(PerkId.VIGILANCE, "Vigilance", "Projectiles from behind deal 25%% less damage",
                "Wachsamkeit", "Geschosse von hinten verursachen 25 %% weniger Schaden");
        perk(PerkId.WEAK_SPOT, "Weak Spot", "+10%% damage against targets under 30%% health",
                "Schwachstelle", "+10 %% Schaden gegen Ziele unter 30 %% Leben");
        perk(PerkId.IRON_WILL, "Iron Will", "Under 30%% health you take 4%% less damage",
                "Eiserner Wille", "Unter 30 %% Leben nimmst du 4 %% weniger Schaden");
        perk(PerkId.FOCUS, "Focus", "Every 5th hit on the same target deals 50%% more damage",
                "Fokus", "Jeder 5. Treffer auf dasselbe Ziel verursacht 50 %% mehr Schaden");
        perk(PerkId.PRESENCE_OF_MIND, "Presence of Mind", "A hit that takes over 20%% of your max health gives you Resistance II for 2 s (at most every 30 s)",
                "Geistesgegenwart", "Ein Treffer, der dir über 20 %% deines maximalen Lebens nimmt, gibt dir 2 s lang Resistenz II (höchstens alle 30 s)");

        perk(PerkId.BATTLE_LUST, "Battle Lust", "A kill gives you 15%% more damage for 5 s",
                "Kampfeslust", "Ein besiegter Gegner gibt dir 15 %% mehr Schaden für 5 s");
        perk(PerkId.PADDING, "Padding", "+2 max health",
                "Polsterung", "+2 maximale Lebenspunkte");
        perk(PerkId.LIFESTEAL, "Lifesteal", "3%% of your melee damage heals you",
                "Lebensraub", "3 %% deines Nahkampfschadens heilen dich");
        perk(PerkId.BULWARK, "Bulwark", "Bosses knock you back 25%% less",
                "Bollwerk", "Bosse stoßen dich 25 %% weniger zurück");
        perk(PerkId.BLOODRUSH, "Bloodrush", "+5%% damage for each kill in the last 10 s (at most 3)",
                "Blutrausch", "+5 %% Schaden für jeden besiegten Gegner der letzten 10 s (höchstens 3)");
        perk(PerkId.SECOND_SKIN, "Second Skin", "Every 20 s a barrier absorbs up to 4 damage",
                "Zweite Haut", "Alle 20 s fängt eine Barriere bis zu 4 Schaden ab");
        perk(PerkId.TITAN_HEART, "Titan Heart", "+10%% damage while you are above 80%% health",
                "Titanenherz", "+10 %% Schaden, solange du über 80 %% Leben hast");
        perk(PerkId.UNBENDING, "Unbending", "+4 max health; a hit that takes over 30%% of your max health deals 15%% less",
                "Unbeugsam", "+4 maximale Lebenspunkte; ein Treffer, der dir über 30 %% deines maximalen Lebens nimmt, verursacht 15 %% weniger");

        perk(PerkId.CHARGE, "Charge", "+10%% speed while sprinting",
                "Ansturm", "+10 %% Tempo beim Sprinten");
        perk(PerkId.FIRM_STANCE, "Firm Stance", "You are knocked back 10%% less, by bosses' pushes too",
                "Standfest", "Du wirst 10 %% weniger zurückgestoßen, auch von den Stößen der Bosse");
        perk(PerkId.BREAKTHROUGH, "Breakthrough", "Sprinting pushes small monsters aside",
                "Durchbruch", "Beim Sprinten schiebst du kleine Monster beiseite");
        perk(PerkId.ENDURANCE, "Endurance", "Your hunger drains 25%% slower",
                "Ausdauer", "Dein Hunger nimmt 25 %% langsamer zu");
        perk(PerkId.NIMBLE, "Nimble", "+10%% speed for 3 s after you take a hit",
                "Flink", "+10 %% Tempo für 3 s, nachdem du getroffen wurdest");
        perk(PerkId.ROCK, "Rock", "You take 15%% less damage while sneaking",
                "Fels", "Beim Schleichen nimmst du 15 %% weniger Schaden");
        perk(PerkId.HUNTING_FEVER, "Hunting Fever", "+15%% speed while a boss fights near you",
                "Jagdfieber", "+15 %% Tempo, solange ein Boss in deiner Nähe kämpft");
        perk(PerkId.ROOTS, "Roots", "While sneaking: no knockback, bosses' pushes halved and 2%% less damage taken",
                "Wurzeln", "Beim Schleichen: kein Rückstoß, Stöße von Bossen halbiert und 2 %% weniger Schaden");

        perk(PerkId.LIGHT_FOOT, "Light Foot", "+0.5 step height: you walk up full blocks",
                "Leichtfuß", "+0,5 Schritthöhe: du gehst ganze Blöcke hinauf");
        perk(PerkId.SOFT_LANDING, "Soft Landing", "You take 50%% less fall damage",
                "Sanfte Landung", "Du nimmst 50 %% weniger Fallschaden");
        perk(PerkId.SPRING, "Spring", "You jump 1 block higher",
                "Sprungkraft", "Du springst 1 Block höher");
        perk(PerkId.SURE_FOOTING, "Sure Footing", "No sliding on ice, no slowing in soul sand, honey or cobwebs",
                "Trittsicher", "Kein Rutschen auf Eis, kein Abbremsen in Seelensand, Honig oder Spinnweben");
        perk(PerkId.STOMPER, "Stomper", "Landing from 4 or more blocks deals monsters within 3 blocks 1 damage per block beyond 3 (at most 8)",
                "Stampfer", "Landest du aus 4 oder mehr Blöcken, erleiden Monster im Umkreis von 3 Blöcken 1 Schaden je Block über 3 (höchstens 8)");
        perk(PerkId.FEATHERFALL, "Featherfall", "No fall damage from falls of up to 8 blocks",
                "Federfall", "Kein Fallschaden bei Stürzen bis 8 Blöcke");
        perk(PerkId.DOUBLE_JUMP, "Double Jump", "Jump once more in the air (every 3 s)",
                "Doppelsprung", "Spring in der Luft ein zweites Mal (alle 3 s)");
        perk(PerkId.AIR_STEP, "Air Step", "Hover for 0.5 s when you step off an edge",
                "Luftschritt", "Schwebe 0,5 s lang, wenn du über eine Kante trittst");

        perk(PerkId.EDGE, "Edge", "+5%% damage",
                "Schneide", "+5 %% Schaden");
        perk(PerkId.FLOW, "Flow", "+5%% attack speed",
                "Schwung", "+5 %% Angriffstempo");
        perk(PerkId.KEEN_EDGE, "Keen Edge", "Critical hits deal 15%% more damage",
                "Scharfe Klinge", "Kritische Treffer verursachen 15 %% mehr Schaden");
        perk(PerkId.BLEED, "Bleed", "Hits make the target bleed: 1 damage a second for 3 s",
                "Blutung", "Treffer lassen das Ziel bluten: 1 Schaden pro Sekunde für 3 s");
        perk(PerkId.EXECUTION, "Execution", "+20%% damage against targets under 25%% health (bosses: +10%%)",
                "Hinrichtung", "+20 %% Schaden gegen Ziele unter 25 %% Leben (Bosse: +10 %%)");
        perk(PerkId.SCYTHE, "Scythe", "Your sweep attack covers 50%% more ground",
                "Sense", "Dein Schwungangriff deckt 50 %% mehr Fläche ab");
        perk(PerkId.STAR_BLADE, "Star Blade", "Every 4th hit sends a blade wave 6 blocks ahead (50%% of the sword's damage)",
                "Sternenklinge", "Jeder 4. Treffer schickt eine Klingenwelle 6 Blöcke nach vorn (50 %% des Schwertschadens)");
        perk(PerkId.SOUL_HARVEST, "Soul Harvest", "Each kill heals 2 hearts",
                "Seelenernte", "Jeder besiegte Gegner heilt 2 Herzen");

        perk(PerkId.HEFT, "Heft", "+5%% damage",
                "Wucht", "+5 %% Schaden");
        perk(PerkId.WOODCUTTER, "Woodcutter", "+50%% mining speed on logs and wood",
                "Holzfäller", "+50 %% Abbautempo bei Stämmen und Holz");
        perk(PerkId.CLEAVER, "Cleaver", "Hits ignore 10%% of the target's armor (bosses: +10%% damage)",
                "Spalter", "Treffer ignorieren 10 %% der Rüstung des Ziels (Bosse: +10 %% Schaden)");
        perk(PerkId.CONCUSSION, "Concussion", "Hits slow the target for 1 s (not bosses)",
                "Erschütterung", "Treffer verlangsamen das Ziel 1 s lang (keine Bosse)");
        perk(PerkId.QUAKE, "Quake", "Critical hits send out a shockwave: 30%% of the axe's damage to monsters within 3 blocks",
                "Beben", "Kritische Treffer lösen eine Schockwelle aus: 30 %% des Axtschadens an Monster im Umkreis von 3 Blöcken");
        perk(PerkId.ARMORBREAKER, "Armorbreaker", "Hits take 2 armor off the target for 5 s (up to 3 times; bosses: +2%% damage each)",
                "Panzerbrecher", "Treffer nehmen dem Ziel 2 Rüstungspunkte für 5 s (bis zu 3-mal; Bosse: je +2 %% Schaden)");
        perk(PerkId.EXECUTIONERS_AXE, "Executioner's Axe", "Fully charged blows deal 25%% more damage",
                "Henkersbeil", "Voll aufgeladene Schläge verursachen 25 %% mehr Schaden");
        perk(PerkId.WHIRLWIND, "Whirlwind", "Hit while sneaking to spin: 60%% of the axe's damage to monsters within 3 blocks (every 6 s)",
                "Wirbelwind", "Schlag beim Schleichen zu und dreh dich: 60 %% des Axtschadens an Monster im Umkreis von 3 Blöcken (alle 6 s)");

        perk(PerkId.EFFICIENCY, "Quick Hands", "+15%% mining speed",
                "Flinke Hände", "+15 %% Abbautempo");
        perk(PerkId.FORTUNES_FAVOR, "Fortune's Favor", "+1 Fortune level on the blocks you mine (not with Silk Touch)",
                "Glücksgunst", "+1 Stufe Glück auf die Blöcke, die du abbaust (nicht mit Behutsamkeit)");
        perk(PerkId.LONG_REACH, "Long Reach", "+1 block of mining reach",
                "Weiter Griff", "+1 Block Abbaureichweite");
        perk(PerkId.SMELTING, "Smelting", "Ores and raw ores drop smelted (not with Silk Touch)",
                "Schmelze", "Erze und Roherze fallen geschmolzen ab (nicht mit Behutsamkeit)");
        perk(PerkId.TUNNELER, "Tunneler", "Sneak to mine one ring wider: 3×3, or 5×5 where the 3×3 is on",
                "Tunnelgräber", "Beim Schleichen baust du einen Ring breiter ab: 3×3, oder 5×5, wo das 3×3 an ist");
        perk(PerkId.LUMBERJACK, "Lumberjack", "Breaking a log of a grown tree fells the tree from there up and out, never down (up to 128 logs; sneak to break one)",
                "Baumfäller", "Ein abgebauter Stamm eines gewachsenen Baums bringt den Baum von dort aufwärts und seitwärts zu Fall, nie abwärts (bis zu 128 Stämme; schleichend nur einen)");
        perk(PerkId.VEIN_FINDER, "Vein Finder", "Breaking an ore mines its whole vein (up to 16 blocks)",
                "Adernfinder", "Ein abgebautes Erz baut die ganze Ader ab (bis zu 16 Blöcke)");
        perk(PerkId.MAGNET, "Magnet", "Drops and experience come straight to you; loose items and experience within 6 blocks fly to you",
                "Magnet", "Beute und Erfahrung kommen direkt zu dir; lose Gegenstände und Erfahrung im Umkreis von 6 Blöcken fliegen zu dir");

        // the bows' and crossbows' take their numbers from the perk (numbers below); an ordinal ("4th") is written out
        perk(PerkId.TAUT_STRING, "Taut String", "+{0} damage",
                "Straffe Sehne", "+{0} Schaden");
        perk(PerkId.LIGHT_STEP, "Light Step", "You walk at full speed while drawing the bow",
                "Leichter Schritt", "Du gehst mit vollem Tempo, während du den Bogen spannst");
        perk(PerkId.EAGLE_EYE, "Eagle Eye", "+{0} damage for each block between you and the target (at most +{1})",
                "Adlerauge", "+{0} Schaden für jeden Block zwischen dir und dem Ziel (höchstens +{1})");
        perk(PerkId.SWIFT_ESCAPE, "Swift Escape", "A hit gives you +{0} speed for {1} s",
                "Rückzug", "Ein Treffer gibt dir +{0} Tempo für {1} s");
        perk(PerkId.VOLLEY, "Volley", "Every 4th full shot sends two more arrows to the left and right ({1} of the damage each)",
                "Salve", "Jeder 4. voll gespannte Schuss schickt zwei weitere Pfeile nach links und rechts (je {1} des Schadens)");
        perk(PerkId.GALE_ARROW, "Gale Arrow", "Your arrows fly {0} faster",
                "Windpfeil", "Deine Pfeile fliegen {0} schneller");
        perk(PerkId.COMET_ARROW, "Comet Arrow", "Every 5th hit with a full shot bursts: {1} of the bow's damage to the other monsters within {2} blocks",
                "Kometenpfeil", "Jeder 5. Treffer mit voll gespanntem Bogen explodiert: {1} des Bogenschadens an die anderen Monster im Umkreis von {2} Blöcken");
        perk(PerkId.SKYHUNTER, "Skyhunter", "You fall slowly while drawing the bow in the air (up to {0} s)",
                "Himmelsjäger", "Du fällst langsam, während du den Bogen in der Luft spannst (bis zu {0} s)");

        perk(PerkId.HEAVY_BOLT, "Heavy Bolt", "+{0} damage",
                "Schwerer Bolzen", "+{0} Schaden");
        perk(PerkId.QUICK_CRANK, "Quick Crank", "The crossbow loads {0} faster",
                "Schnelle Kurbel", "Die Armbrust lädt {0} schneller");
        perk(PerkId.ARMOR_PIERCER, "Armor Piercer", "Bolts ignore {0} of the target's armor (bosses: +{1} damage)",
                "Panzerstecher", "Bolzen ignorieren {0} der Rüstung des Ziels (Bosse: +{1} Schaden)");
        perk(PerkId.NAIL_BOLT, "Nail Bolt", "Hits nail a monster to the ground for {0} s, at most every {1} s (not bosses)",
                "Nagelbolzen", "Treffer nageln ein Monster {0} s lang am Boden fest, höchstens alle {1} s (keine Bosse)");
        perk(PerkId.BLAST_BOLT, "Blast Bolt", "Every hit bursts: {0} of the crossbow's damage to the other monsters within {1} blocks",
                "Sprengbolzen", "Jeder Treffer explodiert: {0} des Armbrustschadens an die anderen Monster im Umkreis von {1} Blöcken");
        perk(PerkId.RUNNING_RELOAD, "Running Reload", "You walk at full speed while loading the crossbow",
                "Laufend laden", "Du gehst mit vollem Tempo, während du die Armbrust lädst");
        perk(PerkId.SIEGE_BOLT, "Siege Bolt", "Bolts you shoot while sneaking deal {0} more damage",
                "Rammbolzen", "Bolzen, die du beim Schleichen verschießt, verursachen {0} mehr Schaden");
        perk(PerkId.COVER, "Cover", "You take {0} less damage while loading the crossbow",
                "Deckung", "Du nimmst {0} weniger Schaden, während du die Armbrust lädst");

        // ---- the boss powers (spec §4.2): one socketed copy's line, English and German
        power(PowerId.FROST_TITAN_ARMOR, "Attackers are slowed for 1 s (not bosses)", "Angreifer werden 1 s lang verlangsamt (keine Bosse)");
        power(PowerId.FROST_TITAN_WEAPON, "Hits slow the target for 2 s (not bosses)", "Treffer verlangsamen das Ziel 2 s lang (keine Bosse)");
        power(PowerId.TIDE_TITAN_ARMOR, "In water or rain, half a heart of healing every 10 s", "In Wasser oder Regen ein halbes Herz Heilung alle 10 s");
        power(PowerId.TIDE_TITAN_WEAPON, "Hits push the target back with a small wave (not bosses)", "Treffer stoßen das Ziel mit einer kleinen Welle zurück (keine Bosse)");
        power(PowerId.STORM_TITAN_ARMOR, "+5%% speed", "+5 %% Tempo");
        power(PowerId.STORM_TITAN_WEAPON, "10%% chance of a lightning strike (2 damage)", "10 %% Chance auf einen Blitzschlag (2 Schaden)");
        power(PowerId.MAGMA_TITAN_ARMOR, "Attackers burn for 2 s", "Angreifer brennen 2 s lang");
        power(PowerId.MAGMA_TITAN_WEAPON, "Hits set the target on fire for 3 s", "Treffer setzen das Ziel 3 s lang in Brand");
        power(PowerId.SENTINEL_CONSTRUCT_ARMOR, "You take 1.25%% less damage", "Du nimmst 1,25 %% weniger Schaden");
        power(PowerId.SENTINEL_CONSTRUCT_WEAPON, "Hits ignore 5%% of the target's armor (bosses: +5%% damage)", "Treffer ignorieren 5 %% der Rüstung des Ziels (Bosse: +5 %% Schaden)");
        power(PowerId.ENDER_COLOSSUS_ARMOR, "10%% chance to dodge a projectile with a short teleport", "10 %% Chance, einem Geschoss mit einem kurzen Teleport auszuweichen");
        power(PowerId.ENDER_COLOSSUS_WEAPON, "+0.5 attack reach", "+0,5 Angriffsreichweite");
        ranged(PowerId.ENDER_COLOSSUS_WEAPON, "+{0} arrow speed", "+{0} Pfeilgeschwindigkeit");
        power(PowerId.ASTRAL_SERAPH_ARMOR, "You take 15%% less fall damage", "Du nimmst 15 %% weniger Fallschaden");
        power(PowerId.ASTRAL_SERAPH_WEAPON, "+10%% damage against flying monsters", "+10 %% Schaden gegen fliegende Monster");
        power(PowerId.NEBULA_LEVIATHAN_ARMOR, "5%% chance to dodge a melee hit in a burst of mist", "5 %% Chance, einem Nahkampftreffer in einer Nebelwolke auszuweichen");
        power(PowerId.NEBULA_LEVIATHAN_WEAPON, "Hits blind the target for 1 s, at most every 5 s (not bosses)", "Treffer blenden das Ziel 1 s lang, höchstens alle 5 s (keine Bosse)");
        power(PowerId.SUN_HERALD_ARMOR, "In daylight under the open sky, half a heart of healing every 8 s", "Bei Tageslicht unter freiem Himmel ein halbes Herz Heilung alle 8 s");
        power(PowerId.SUN_HERALD_WEAPON, "+10%% damage against undead", "+10 %% Schaden gegen Untote");
        power(PowerId.VOID_SOVEREIGN_ARMOR, "+2 max health", "+2 maximale Lebenspunkte");
        power(PowerId.VOID_SOVEREIGN_WEAPON, "2%% of the weapon's damage heals you", "2 %% des Waffenschadens heilen dich");
        power(PowerId.FIRST_ASCENDANT_ARMOR, "You take 1%% less damage, +1 max health, +3%% speed", "Du nimmst 1 %% weniger Schaden, +1 maximaler Lebenspunkt, +3 %% Tempo");
        power(PowerId.FIRST_ASCENDANT_WEAPON, "+5%% damage", "+5 %% Schaden");
    }
}
