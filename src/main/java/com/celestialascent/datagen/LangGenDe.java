package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.guide.WeaponNumbers;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * German translation. Every English key must have a German entry with the same number of format
 * arguments, otherwise datagen fails, so the two files cannot drift apart.
 */
public class LangGenDe extends LanguageProvider {
    public LangGenDe(PackOutput out) {
        super(out, CelestialAscent.MODID, "de_de");
    }

    private static final Map<String, String> DE = new HashMap<>();

    private static void de(String key, String value) {
        if (DE.put(key, value) != null) throw new IllegalStateException("Duplicate German key " + key);
    }

    private static final Pattern ARG = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");

    /** Number of format arguments in a translation string (ignores %%). */
    public static int argCount(String s) {
        Matcher m = ARG.matcher(s);
        int n = 0;
        while (m.find()) if (!"%".equals(m.group(2))) n++;
        return n;
    }

    @Override
    protected void addTranslations() {
        Map<String, String> english = LangGen.english();
        Map<String, String[]> guide = GuideBook.strings();
        List<String> problems = new ArrayList<>();
        for (var e : english.entrySet()) {
            String key = e.getKey();
            String german = guide.containsKey(key) ? guide.get(key)[1] : DE.get(key);
            if (german == null) {
                problems.add("missing: " + key);
                continue;
            }
            if (argCount(german) != argCount(e.getValue())) problems.add("argument count differs: " + key);
            add(key, german);
        }
        for (String key : DE.keySet()) if (!english.containsKey(key)) problems.add("no English original: " + key);
        if (!problems.isEmpty()) throw new IllegalStateException("German translation problems:\n" + String.join("\n", problems));
    }

    static {
        de("itemGroup.celestialascent", "Celestial Ascent");
        de("key.categories.celestialascent", "Celestial Ascent");
        de("key.celestialascent.ability", "Rüstungsfähigkeit");
        de("key.celestialascent.toggle", "Zweite Rüstungsfähigkeit");

        // ---- economy ----
        de("item.celestialascent.copper_aster", "Kupferaster");
        de("item.celestialascent.silver_aster", "Silberaster");
        de("item.celestialascent.gold_aster", "Goldaster");
        de("item.celestialascent.titan_aster", "Titanaster");
        de("item.celestialascent.ender_aster", "Enderaster");
        de("item.celestialascent.star_aster", "Sternaster");
        de("item.celestialascent.void_aster", "Leerenaster");
        de("block.celestialascent.bank_counter", "Bankschalter");
        de("block.celestialascent.shop_stall", "Marktstand");
        de("block.celestialascent.titan_anvil", "Titanenamboss");
        de("block.celestialascent.relic_pedestal", "Reliquiensockel");
        de("block.celestialascent.celestial_crystal", "Himmelskristall");
        de("entity.minecraft.villager.celestialascent.banker", "Bankier");
        de("entity.minecraft.villager.celestialascent.titansmith", "Titanenschmied");
        de("entity.minecraft.villager.celestialascent.relic_dealer", "Reliquienhändler");
        de("tooltip.celestialascent.coin_value", "Wert: %s");
        de("tooltip.celestialascent.coin_stack", "Stapel: %s");
        de("container.celestialascent.bank", "Bank");
        de("container.celestialascent.shop", "Laden von %s");
        de("container.celestialascent.shop_manage", "Laden verwalten");
        de("gui.celestialascent.balance", "Guthaben: %s");
        de("gui.celestialascent.carried", "Dabei: %s");
        de("gui.celestialascent.withdraw", "1 × %s abheben (%s)\nUmschalt-Klick: 10 abheben");
        de("gui.celestialascent.deposit_all", "Alle Münzen einzahlen");
        de("gui.celestialascent.price", "Preis pro Bündel");
        de("gui.celestialascent.bundle", "Bündel: %s");
        de("gui.celestialascent.buy", "Kaufen");
        de("gui.celestialascent.sold_out", "Ausverkauft");
        de("gui.celestialascent.in_stock", "Vorrat: %s");
        de("message.celestialascent.shop_sold", "%s hat %s × %s in deinem Laden für %s gekauft");
        de("message.celestialascent.shop_own_shop", "Du kannst nicht in deinem eigenen Laden kaufen");
        de("message.celestialascent.shop_cannot_afford", "Das kannst du dir nicht leisten (Münzen oder Bankguthaben)");
        de("message.celestialascent.shop_out_of_stock", "Dieser Laden ist ausverkauft");
        de("message.celestialascent.stall_unclaimed", "Freier Stand. Schleichen + Rechtsklick, um ihn für %s zu mieten");
        de("message.celestialascent.stall_rented", "Du hast diesen Stand gemietet. Rechtsklick, um Waren einzulegen.");
        de("block.celestialascent.quest_board", "Auftragstafel");
        de("container.celestialascent.quest_board", "Auftragstafel");
        de("gui.celestialascent.deliver", "Abgeben");
        de("gui.celestialascent.quest_done", "Erledigt");
        de("gui.celestialascent.quest_line", "Bring %s × %s");
        de("message.celestialascent.quest_missing", "Du brauchst %s × %s");
        de("message.celestialascent.prosperity", "Wohlstand des Dorfes: %s (nächstes Gebäude bei %s)");
        de("message.celestialascent.village_grew", "Das Dorf ist gewachsen: Ein neues Gebäude (%s) wurde gebaut!");
        de("building.celestialascent.market_stall", "Marktstand");
        de("building.celestialascent.lamp_post", "Laternenpfahl");
        de("building.celestialascent.cottage", "Häuschen");
        de("building.celestialascent.garden", "Garten");
        de("building.celestialascent.fountain", "Brunnen");
        de("building.celestialascent.smithy", "Schmiede");
        de("building.celestialascent.bank_kiosk", "Bankkiosk");
        de("building.celestialascent.watchtower", "Wachturm");

        // ---- titans ----
        de("item.celestialascent.titan_shard", "Titanensplitter");
        de("item.celestialascent.frost_core", "Frosttitanen-Kern");
        de("item.celestialascent.tide_core", "Gezeitentitanen-Kern");
        de("item.celestialascent.storm_core", "Sturmtitanen-Kern");
        de("item.celestialascent.magma_core", "Magmatitanen-Kern");
        de("block.celestialascent.lore_tablet", "Uralte Tafel");
        de("tooltip.celestialascent.lore_blank", "Glatt verwittert, ohne Inschrift");
        de("message.celestialascent.lore_read", "Inschrift in deinen Kodex übertragen: %s");
        de("message.celestialascent.lore_worn", "Die Inschrift ist bis zur Unleserlichkeit verwittert.");
        de("item.celestialascent.frost_sigil", "Frostsiegel");
        de("item.celestialascent.tide_sigil", "Gezeitensiegel");
        de("item.celestialascent.storm_sigil", "Sturmsiegel");
        de("item.celestialascent.magma_sigil", "Magmasiegel");
        de("block.celestialascent.frost_altar", "Frostschrein-Altar");
        de("block.celestialascent.tide_altar", "Gezeitenschrein-Altar");
        de("block.celestialascent.storm_altar", "Sturmschrein-Altar");
        de("block.celestialascent.magma_altar", "Magmaschrein-Altar");
        de("entity.celestialascent.frost_titan", "Frosttitan");
        de("entity.celestialascent.tide_titan", "Gezeitentitan");
        de("entity.celestialascent.storm_titan", "Sturmtitan");
        de("entity.celestialascent.magma_titan", "Magmatitan");
        de("entity.celestialascent.frost_shardling", "Frostsplitter");
        de("element.celestialascent.frost", "Frost");
        de("element.celestialascent.tide", "Gezeiten");
        de("element.celestialascent.storm", "Sturm");
        de("element.celestialascent.magma", "Magma");
        de("filled_map.celestialascent.frost_shrine", "Frostschrein-Karte");
        de("filled_map.celestialascent.tide_shrine", "Gezeitenschrein-Karte");
        de("filled_map.celestialascent.storm_shrine", "Sturmschrein-Karte");
        de("filled_map.celestialascent.magma_shrine", "Magmaschrein-Karte");
        de("item.celestialascent.titan_helmet", "Titanenhelm");
        de("item.celestialascent.titan_chestplate", "Titanenharnisch");
        de("item.celestialascent.titan_leggings", "Titanenbeinschutz");
        de("item.celestialascent.titan_boots", "Titanenstiefel");
        de("item.celestialascent.titan_infused", "%2$s (%1$s)");
        de("tooltip.celestialascent.element", "Element: %s");
        de("tooltip.celestialascent.no_element", "Ohne Element");
        de("tooltip.celestialascent.sigil", "Am %s benutzen, um seinen Titanen zu beschwören");
        de("tooltip.celestialascent.set.titan", "Titanenset (alle 4 Teile):");
        de("tooltip.celestialascent.set.titan.1", "Je Element: Stufe I auf einem Teil, II auf zwei");
        de("tooltip.celestialascent.set.titan.2", "Frost: kein Erfrieren, Frostläufer, verlangsamt Angreifer");
        de("tooltip.celestialascent.set.titan.3", "Gezeiten: Unterwasseratmung, schnelles Schwimmen, Gunst des Delfins");
        de("tooltip.celestialascent.set.titan.4", "Sturm: Tempo, Blitze schlagen in Angreifer ein");
        de("tooltip.celestialascent.set.titan.5", "Magma: Feuerimmunität, über Lava laufen, verbrennt Angreifer");
        de("block.celestialascent.titan_forge", "Titanenschmiede");
        de("container.celestialascent.titan_forge", "Titanenschmiede");
        de("message.celestialascent.titan_awakens", "Der %s erwacht!");
        de("message.celestialascent.titan_present", "Hier regt sich bereits ein Titan");
        de("message.celestialascent.wrong_sigil", "Dieser Altar antwortet einem anderen Element");
        de("message.celestialascent.altar_cooldown", "Der Altar erholt sich (%s Min.)");
        de("block.celestialascent.cooled_magma", "Abgekühltes Magma");

        // ---- empire ----
        de("item.celestialascent.dragon_heart", "Drachenherz");
        de("item.celestialascent.imperial_plating", "Imperiale Panzerplatte");
        de("item.celestialascent.ender_gear", "Enderzahnrad");
        de("item.celestialascent.colossus_core", "Kolosskern");
        de("item.celestialascent.imperial_seal", "Imperiales Siegel");
        de("item.celestialascent.imperial_helmet", "Imperialer Helm");
        de("item.celestialascent.imperial_chestplate", "Imperialer Harnisch");
        de("item.celestialascent.imperial_leggings", "Imperialer Beinschutz");
        de("item.celestialascent.imperial_boots", "Imperiale Stiefel");
        de("block.celestialascent.imperial_pylon", "Imperialer Pylon");
        de("block.celestialascent.imperial_barrier", "Imperiale Barriere");
        de("block.celestialascent.empty_throne", "Leerer Thron");
        de("block.celestialascent.imperial_forge", "Imperiale Schmiede");
        de("container.celestialascent.imperial_forge", "Imperiale Schmiede");
        de("entity.celestialascent.sentinel_construct", "Wächterkonstrukt");
        de("entity.celestialascent.ender_colossus", "Ender-Koloss");
        de("entity.celestialascent.ender_merchant", "Ender-Händler");
        de("message.celestialascent.dragon_heart", "Das Herz des Drachen schlägt noch. Auf den äußeren Inseln regt sich das verlorene Ender-Imperium ...");
        de("message.celestialascent.pylon_guarded", "Ein Wächterkonstrukt bewacht diesen Pylon");
        de("message.celestialascent.pylon_needs", "Um diesen Pylon wiederherzustellen, bring %s Imperiale Panzerplatten, %s Purpurblöcke und %s");
        de("message.celestialascent.pylon_restore.craft", "Der Pylon der Schmiede erwacht! Die Imperiale Schmiede gehört dir.");
        de("message.celestialascent.pylon_restore.trade", "Der Pylon des Handels leuchtet. Ein Ender-Händler tritt aus der Leere.");
        de("message.celestialascent.pylon_restore.throne", "Der Pylon des Throns brüllt. Die Barriere der Thronhalle fällt!");
        de("message.celestialascent.pylon_restored.craft", "Pylon der Schmiede (wiederhergestellt)");
        de("message.celestialascent.pylon_restored.trade", "Pylon des Handels (wiederhergestellt)");
        de("message.celestialascent.pylon_restored.throne", "Pylon des Throns (wiederhergestellt)");
        de("message.celestialascent.throne_hint", "Der Thron verlangt nach einem Drachenherz");
        de("message.celestialascent.colossus_awakens", "Der Ender-Koloss erhebt sich vom Leeren Thron!");
        de("tooltip.celestialascent.set.imperial", "Imperiales Set (alle 4 Teile):");
        de("tooltip.celestialascent.set.imperial.1", "Enderblink: Taste für Rüstungsfähigkeit drücken (H)");
        de("tooltip.celestialascent.set.imperial.2", "Endermen bleiben ruhig; +1 Reichweite");

        // ---- stars ----
        de("block.celestialascent.starstone", "Sternstein");
        de("block.celestialascent.starlit_starstone", "Leuchtender Sternstein");
        de("block.celestialascent.starstone_bricks", "Sternsteinziegel");
        de("block.celestialascent.stardust_ore", "Sternenstaub-Erz");
        de("block.celestialascent.star_crystal", "Sternkristall");
        de("block.celestialascent.star_gate_frame", "Sternentor-Rahmen");
        de("block.celestialascent.star_gate_pedestal", "Sternentor-Podest");
        de("block.celestialascent.star_portal", "Sternenportal");
        de("block.celestialascent.seraph_altar", "Seraph-Altar");
        de("block.celestialascent.leviathan_altar", "Leviathan-Altar");
        de("block.celestialascent.herald_altar", "Herold-Altar");
        de("block.celestialascent.sky_altar", "Himmelsaltar");
        de("container.celestialascent.sky_altar", "Himmelsaltar");
        de("gui.celestialascent.needs_night_sky", "Braucht freien Nachthimmel");
        de("gui.celestialascent.resets_stage", "Das Aufwerten setzt es auf Stufe I zurück");
        de("item.celestialascent.stardust", "Sternenstaub");
        de("item.celestialascent.dormant_star_core", "Ruhender Sternkern");
        de("item.celestialascent.star_core", "Sternkern");
        de("item.celestialascent.star_compass", "Sternenkompass");
        de("item.celestialascent.stellar_helmet", "Stellarer Helm");
        de("item.celestialascent.stellar_chestplate", "Stellarer Harnisch");
        de("item.celestialascent.stellar_leggings", "Stellarer Beinschutz");
        de("item.celestialascent.stellar_boots", "Stellare Stiefel");
        de("entity.celestialascent.astral_seraph", "Astralseraph");
        de("entity.celestialascent.nebula_leviathan", "Nebelleviathan");
        de("entity.celestialascent.sun_herald", "Sonnenherold");
        de("message.celestialascent.gate_needs_head", "Das Podest erwartet einen Drachenkopf");
        de("message.celestialascent.gate_head", "Der Drachenkopf ruht auf dem Podest. Zeige nun das Imperiale Siegel vor.");
        de("message.celestialascent.gate_needs_seal", "Zeige das Imperiale Siegel vor, um das Tor zu öffnen");
        de("message.celestialascent.gate_open", "Das Sternentor öffnet sich zu den Gefallenen Sternen!");
        de("message.celestialascent.compass_spins", "Die Nadel dreht sich wild. Er funktioniert nur im End.");
        de("message.celestialascent.compass_nothing", "Kein Sternentor antwortet dem Kompass");
        de("message.celestialascent.compass_searching", "Die Kompassnadel zittert, sie sucht noch ...");
        de("filled_map.celestialascent.uncharted", "Wird noch kartiert ...");
        de("filled_map.celestialascent.ruined_capital", "Karte der verfallenen Hauptstadt");
        de("filled_map.celestialascent.nothing", "Kein Schrein in Reichweite");
        de("message.celestialascent.compass_points", "Ein Sternentor liegt im %s, %s Blöcke entfernt");
        de("direction.celestialascent.north", "Norden");
        de("direction.celestialascent.north_east", "Nordosten");
        de("direction.celestialascent.east", "Osten");
        de("direction.celestialascent.south_east", "Südosten");
        de("direction.celestialascent.south", "Süden");
        de("direction.celestialascent.south_west", "Südwesten");
        de("direction.celestialascent.west", "Westen");
        de("direction.celestialascent.north_west", "Nordwesten");
        de("message.celestialascent.altar_offer", "Opfere dem Altar %s × %s");
        de("message.celestialascent.altar_requires", "Du musst zuerst den %s besiegen");
        de("tooltip.celestialascent.set.stellar", "Stellares Set (alle 4 Teile):");
        de("tooltip.celestialascent.set.stellar.1", "Sternengleiten: sanft fallen (schleichen zum Fallenlassen)");
        de("tooltip.celestialascent.set.stellar.2", "Regeneration unter dem Nachthimmel");
        de("tooltip.celestialascent.set.stellar.3", "Nachtsicht (mit G umschalten)");
        de("message.celestialascent.night_vision_on", "Nachtsicht an");
        de("message.celestialascent.night_vision_off", "Nachtsicht aus");

        // ---- abyss ----
        de("block.celestialascent.abyssal_stone", "Abgrundstein");
        de("block.celestialascent.void_essence_ore", "Leerenessenz-Erz");
        de("block.celestialascent.void_infuser", "Leereninfusor");
        de("container.celestialascent.void_infuser", "Leereninfusor");
        de("block.celestialascent.ascension_altar", "Aufstiegsaltar");
        de("container.celestialascent.ascension_altar", "Aufstiegsaltar");
        de("item.celestialascent.void_essence", "Leerenessenz");
        de("item.celestialascent.void_heart", "Leerenherz");
        de("item.celestialascent.primordial_core", "Urkern");
        de("item.celestialascent.abyssal_beacon", "Abgrundleuchtfeuer");
        de("item.celestialascent.ascension_pearl", "Aufstiegsperle");
        de("item.celestialascent.void_helmet", "Leerenhelm");
        de("item.celestialascent.void_chestplate", "Leerenharnisch");
        de("item.celestialascent.void_leggings", "Leerenbeinschutz");
        de("item.celestialascent.void_boots", "Leerenstiefel");
        de("item.celestialascent.ascendant_helmet", "Aufgestiegene Krone");
        de("item.celestialascent.ascendant_chestplate", "Aufgestiegener Harnisch");
        de("item.celestialascent.ascendant_leggings", "Aufgestiegener Beinschutz");
        de("item.celestialascent.ascendant_boots", "Aufgestiegene Stiefel");
        de("entity.celestialascent.void_wraith", "Leerengeist");
        de("entity.celestialascent.void_sovereign", "Leerenherrscher");
        de("entity.celestialascent.warning_zone", "Warnzone");
        de("tooltip.celestialascent.set.void", "Leerenset (alle 4 Teile):");
        de("tooltip.celestialascent.set.void.1", "Leerensprint: Taste für Rüstungsfähigkeit drücken (H)");
        de("tooltip.celestialascent.set.void.2", "Immun gegen Ausdörrung und Dunkelheit; +2 Herzen, +10% Tempo");
        de("tooltip.celestialascent.set.void.3", "Die Leere kann dich nicht holen");
        de("tooltip.celestialascent.set.ascendant", "Aufgestiegenes Set (alle 4 Teile):");
        de("tooltip.celestialascent.set.ascendant.1", "Kreativflug, +10 Herzen, +6 Schaden, +25% Tempo, +2 Reichweite");
        de("tooltip.celestialascent.set.ascendant.2", "Immun gegen Feuer, Lava, Fallschaden, Ertrinken, Erfrieren, Ausdörrung und die Leere");
        de("tooltip.celestialascent.set.ascendant.3", "Nie hungrig; dauerhaft Regeneration II; unzerbrechlich");
        de("tooltip.celestialascent.set.ascendant.4", "Alle vier Titanenelemente auf Stufe II");
        de("tooltip.celestialascent.set.ascendant.5", "H: Enderblink · Schleichen+H: Leerensprint · G: Nachtsicht");
        de("tooltip.celestialascent.set2.titan", "2 beliebige Teile: jedes getragene Element auf Stufe I");
        de("tooltip.celestialascent.set2.imperial", "2 beliebige Teile: +0,5 Reichweite");
        de("tooltip.celestialascent.set2.stellar", "2 beliebige Teile: sanft fallen beim Schleichen in der Luft (nicht mit dem vollen Set)");
        de("tooltip.celestialascent.set2.void", "2 beliebige Teile: immun gegen Dunkelheit");
        de("tooltip.celestialascent.set2.ascendant", "2 beliebige Teile: +2 Herzen");
        de("message.celestialascent.abyss_rejects", "Die Leere unter dir weist dich ab. Besiege zuerst den Sonnenherold.");
        de("message.celestialascent.abyss_enter", "Du fällst durch den Grund der Sterne ... in den Abgrund.");
        de("message.celestialascent.beacon_deeper", "Das Leuchtfeuer antwortet nur tief im Abgrund (unter y=40)");
        de("message.celestialascent.sovereign_awakens", "DER LEERENHERRSCHER ERWACHT");
        de("message.celestialascent.sovereign_phase_1", "Der Herrscher ruft die Geister der Tiefe!");
        de("message.celestialascent.sovereign_phase_3", "DIE AUSLÖSCHUNG HAT BEGONNEN");

        // ---- progression ----
        de("message.celestialascent.boss_defeated", "%s wurde besiegt!");
        de("message.celestialascent.constellation", "Ein neues Sternbild erscheint an deinem Nachthimmel: %s");
        de("constellation.celestialascent.frost", "Die Gletscherkrone");
        de("constellation.celestialascent.tide", "Das Kielwasser des Leviathans");
        de("constellation.celestialascent.storm", "Der Donnerspeer");
        de("constellation.celestialascent.magma", "Das Glutherz");
        de("constellation.celestialascent.dragon", "Der letzte Drache");
        de("constellation.celestialascent.colossus", "Der gefallene Thron");
        de("constellation.celestialascent.seraph", "Die Astralschwinge");
        de("constellation.celestialascent.leviathan", "Die Nebelwindung");
        de("constellation.celestialascent.herald", "Der Herold der Sonne");
        de("constellation.celestialascent.sovereign", "Der Leerenherrscher");

        // ---- boss stages ----
        de("boss.celestialascent.frost_titan.stage2", "Gletscherzorn");
        de("boss.celestialascent.frost_titan.stage3", "Absoluter Nullpunkt");
        de("boss.celestialascent.tide_titan.stage2", "Steigende Flut");
        de("boss.celestialascent.tide_titan.stage3", "Tsunami");
        de("boss.celestialascent.storm_titan.stage2", "Aufziehender Sturm");
        de("boss.celestialascent.storm_titan.stage3", "Orkan");
        de("boss.celestialascent.magma_titan.stage2", "Glühender Kern");
        de("boss.celestialascent.magma_titan.stage3", "Kataklysmus");
        de("boss.celestialascent.sentinel_construct.stage2", "Übertaktet");
        de("boss.celestialascent.sentinel_construct.stage3", "Überlastung");
        de("boss.celestialascent.ender_colossus.stage2", "Rissgänger");
        de("boss.celestialascent.ender_colossus.stage3", "Schwerkraftkollaps");
        de("boss.celestialascent.astral_seraph.stage2", "Strahlende Schwingen");
        de("boss.celestialascent.astral_seraph.stage3", "Kristallchor");
        de("boss.celestialascent.nebula_leviathan.stage2", "Hungrige Tiefe");
        de("boss.celestialascent.nebula_leviathan.stage3", "Sternenfresser");
        de("boss.celestialascent.sun_herald.stage2", "Finsternis");
        de("boss.celestialascent.sun_herald.stage3", "Supernova");
        de("boss.celestialascent.void_sovereign.stage2", "Die Tiefe ruft");
        de("boss.celestialascent.void_sovereign.stage3", "Die Auslöschung");
        // Each boss's own entries (epithet, ...) in its own method below, so parallel work on bosses does not conflict.
        frostTitan();
        tideTitan();
        stormTitan();
        magmaTitan();
        sentinelConstruct();
        enderColossus();
        astralSeraph();
        nebulaLeviathan();
        sunHerald();
        voidSovereign();
        firstAscendant();
        difficulty();
        ascension();
        trial();
        zenith();
        BuildLang.de(LangGenDe::de);

        // ---- attack hints ----
        de("message.celestialascent.hint.absolute_zero", "Bleib in Bewegung oder erfriere!");
        de("message.celestialascent.hint.tsunami", "Spring über die Welle!");
        de("message.celestialascent.hint.tempest", "Finde eine Lücke im Blitzring!");
        de("message.celestialascent.hint.cataclysm", "Weg von den glühenden Rissen!");
        de("message.celestialascent.hint.crystal_choir", "Zerschlag die Kristalle, bevor sie ihn heilen!");
        de("message.celestialascent.hint.devour", "Lauf weg von seinem Schlund!");
        de("message.celestialascent.hint.grounding_pulse", "Erdungsimpuls: runter mit dir!");

        // ---- stages: banner, armor evolution ----
        de("boss.celestialascent.banner", "STUFE %s");
        de("boss.celestialascent.exhausted", "Erschöpft");
        de("boss.celestialascent.defeated", "Besiegt");
        de("tooltip.celestialascent.stage", "Stufe %s");
        de("tooltip.celestialascent.max_stage", "Voll entwickelt");
        de("tooltip.celestialascent.stage_ward", "Stufenschutz: %s %% weniger erlittener Schaden");
        de("tooltip.celestialascent.resonance", "%s / %s Resonanz");
        de("tooltip.celestialascent.ready", "Bereit zur Entwicklung: %s");
        de("tooltip.celestialascent.resonance_hint", "Kämpfe damit, um die Resonanz zu füllen");
        de("message.celestialascent.resonance_full", "%s resoniert! Schließe die Entwicklung ab: %s");
        de("message.celestialascent.evolved", "%s hat Stufe %s erreicht!");
        de("tooltip.celestialascent.set_stage.titan.2", "Set-Stufe %s: Jedes Element zählt eine Stufe höher");
        de("tooltip.celestialascent.set_stage.titan.3", "Set-Stufe %s: dauerhaft Resistenz I");
        de("tooltip.celestialascent.set_stage.titan.4", "Set-Stufe %s: Titanenschritt – ein Sprintsprung landet mit einer Druckwelle deiner Elemente");
        de("tooltip.celestialascent.set_stage.titan.5", "Set-Stufe %s: Urgewalt (G) – schlag mit all deinen Elementen zugleich zu");
        de("tooltip.celestialascent.set_stage.imperial.2", "Set-Stufe %s: Blink 16 Blöcke, alle 4 s");
        de("tooltip.celestialascent.set_stage.imperial.3", "Set-Stufe %s: Blink 20 Blöcke, alle 3,2 s, Druckwelle bei der Ankunft");
        de("tooltip.celestialascent.set_stage.imperial.4", "Set-Stufe %s: Blink 24 Blöcke, alle 2,55 s; Nachbild – Monster jagen das Bild, das du zurücklässt");
        de("tooltip.celestialascent.set_stage.imperial.5", "Set-Stufe %s: Blink 28 Blöcke, alle 2,05 s; Kaiserlicher Befehl (G) – zwei verbündete Wächter");
        de("tooltip.celestialascent.set_stage.stellar.2", "Set-Stufe %s: Regeneration II unter dem Nachthimmel");
        de("tooltip.celestialascent.set_stage.stellar.3", "Set-Stufe %s: Sternschnuppen treffen nachts deine Angreifer");
        de("tooltip.celestialascent.set_stage.stellar.4", "Set-Stufe %s: Taghelle Sterne – die Sternschnuppen treffen auch am Tag, halb so oft");
        de("tooltip.celestialascent.set_stage.stellar.5", "Set-Stufe %s: Supernova (H) – ein Ring aus Sternenlicht, der Monster blendet");
        de("tooltip.celestialascent.set_stage.void.2", "Set-Stufe %s: Leerensprint alle 3,2 s");
        de("tooltip.celestialascent.set_stage.void.3", "Set-Stufe %s: Leerensprint alle 2,55 s, reißt Monster mit");
        de("tooltip.celestialascent.set_stage.void.4", "Set-Stufe %s: Leerensprint alle 2,05 s; Leerenriss – der Sprint hinterlässt einen Riss, der Monster hineinzieht");
        de("tooltip.celestialascent.set_stage.void.5", "Set-Stufe %s: Leerensprint alle 1,65 s; Leerenschleier – entgehe alle 5 Minuten einmal dem Tod");
        de("tooltip.celestialascent.set_stage.ascendant.2", "Set-Stufe %s: weiterer Blink, schnellerer Sprint");
        de("tooltip.celestialascent.set_stage.ascendant.3", "Set-Stufe %s: Verbündete in deiner Nähe regenerieren");
        de("tooltip.celestialascent.set_stage.ascendant.4", "Set-Stufe %s: Krone – Verbündete im Umkreis von 8 Blöcken verursachen +10 %% Schaden");
        de("tooltip.celestialascent.set_stage.ascendant.5", "Set-Stufe %s: Vier Siegel – vier Reichssiegel fangen je einen Treffer ab");

        // ---- weapons, enchantments, consumables ----
        de("item.celestialascent.titan_sword", "Titanen-Schwert");
        de("item.celestialascent.titan_battleaxe", "Titanen-Kampfaxt");
        de("item.celestialascent.titan_multitool", "Titanen-Multiwerkzeug");
        de("item.celestialascent.titan_bow", "Titanen-Bogen");
        de("item.celestialascent.titan_crossbow", "Titanen-Armbrust");
        de("item.celestialascent.imperial_sword", "Imperial-Schwert");
        de("item.celestialascent.imperial_battleaxe", "Imperial-Kampfaxt");
        de("item.celestialascent.imperial_multitool", "Imperial-Multiwerkzeug");
        de("item.celestialascent.imperial_bow", "Imperial-Bogen");
        de("item.celestialascent.imperial_crossbow", "Imperial-Armbrust");
        de("item.celestialascent.stellar_sword", "Stellar-Schwert");
        de("item.celestialascent.stellar_battleaxe", "Stellar-Kampfaxt");
        de("item.celestialascent.stellar_multitool", "Stellar-Multiwerkzeug");
        de("item.celestialascent.stellar_bow", "Stellar-Bogen");
        de("item.celestialascent.stellar_crossbow", "Stellar-Armbrust");
        de("item.celestialascent.void_sword", "Leeren-Schwert");
        de("item.celestialascent.void_battleaxe", "Leeren-Kampfaxt");
        de("item.celestialascent.void_multitool", "Leeren-Multiwerkzeug");
        de("item.celestialascent.void_bow", "Leeren-Bogen");
        de("item.celestialascent.void_crossbow", "Leeren-Armbrust");
        de("item.celestialascent.ascendant_sword", "Aufstiegs-Schwert");
        de("item.celestialascent.ascendant_battleaxe", "Aufstiegs-Kampfaxt");
        de("item.celestialascent.ascendant_multitool", "Aufstiegs-Multiwerkzeug");
        de("item.celestialascent.ascendant_bow", "Aufstiegs-Bogen");
        de("item.celestialascent.ascendant_crossbow", "Aufstiegs-Armbrust");
        de("item.celestialascent.celestial_oil", "Himmelsöl");
        de("effect.celestialascent.steadfast", "Standhaftigkeit");
        de("effect.celestialascent.grounded", "Geerdet");
        de("death.attack.celestialascent.boss_hazard", "%1$s wurde vom Toben von %2$s erfasst");
        de("item.minecraft.potion.effect.steadfast", "Trank der Standhaftigkeit");
        de("item.minecraft.splash_potion.effect.steadfast", "Wurftrank der Standhaftigkeit");
        de("item.minecraft.lingering_potion.effect.steadfast", "Verweiltrank der Standhaftigkeit");
        de("item.minecraft.tipped_arrow.effect.steadfast", "Pfeil der Standhaftigkeit");
        de("enchantment.celestialascent.celestial_bane", "Himmelsbann");
        de("enchantment.celestialascent.stage_breaker", "Stufenbrecher");
        de("enchantment.celestialascent.starward", "Sternenwehr");
        de("enchantment.celestialascent.resonance", "Resonanz");
        de("enchantment.celestialascent.celestial_bane.desc", "Mehr Schaden gegen Bosse: die Elementar-Titanen, die Bosse der Leiter, den Enderdrachen und den Wither.");
        de("enchantment.celestialascent.stage_breaker.desc", "Direkt nachdem ein Boss eine neue Stufe erreicht, verursachen deine Treffer an ihm einige Sekunden lang mehr Schaden.");
        de("enchantment.celestialascent.starward.desc", "Weniger Schaden durch die Angriffe der Bosse von Celestial Ascent (6 % pro Stufe, höchstens 40 % für alle Teile zusammen).");
        de("enchantment.celestialascent.resonance.desc", "Der Gegenstand bekommt pro Stufe 25 % mehr Resonanz und entwickelt sich so schneller.");
        de("tooltip.celestialascent.ability.multitool", "Baut ab wie Spitzhacke, Axt und Schaufel");
        de("tooltip.celestialascent.ability.multitool_speed", "Entwicklung: +%s Abbautempo");
        de("tooltip.celestialascent.ability.frost", "Frost: Treffer verlangsamen das Ziel (Langsamkeit II, %s s)");
        de("tooltip.celestialascent.ability.tide", "Gezeiten: +%s Rückstoß, +%s Schaden an nassen Zielen");
        de("tooltip.celestialascent.ability.storm", "Sturm: %s %% Chance auf Blitz zu %s Gegnern (%s %% Schaden)");
        de("tooltip.celestialascent.ability.magma", "Magma: Treffer setzen das Ziel %s s in Brand");
        de("tooltip.celestialascent.ability.ender_strike", "Enderstoß: Rechtsklick, %s Blöcke sprinten und zuschlagen (%s s)");
        de("tooltip.celestialascent.ability.falling_star", "Nächtliche Krits rufen eine Sternschnuppe: %s Schaden (alle %s s)");
        de("tooltip.celestialascent.ability.falling_star_any", "Krits rufen eine Sternschnuppe, Tag und Nacht: %s Schaden (%s s)");
        de("tooltip.celestialascent.ability.ender_arrow", "Enderpfeil: Voller Schuss springt zum Ziel, bis zu %s Blöcke weit (%s s)");
        de("tooltip.celestialascent.ability.falling_star_shot", "Volle Schüsse rufen nachts eine Sternschnuppe: %s Schaden (alle %s s)");
        de("tooltip.celestialascent.ability.falling_star_shot_any", "Volle Schüsse rufen eine Sternschnuppe, Tag und Nacht: %s Schaden (%s s)");
        de("tooltip.celestialascent.ability.void", "Leere: Treffer ignorieren %s %% der Rüstung, %s %% des Schadens heilen dich");
        de("tooltip.celestialascent.shot.bow", "Voller Schuss: %s Schaden, %s s zum Spannen");
        de("tooltip.celestialascent.shot.crossbow", "Schuss: %s Schaden, %s s zum Laden");
        de("tooltip.celestialascent.ability.area_mining", "Schleichen + Rechtsklick in die Luft: 3×3-Abbau (%s)");
        de("tooltip.celestialascent.on", "an");
        de("tooltip.celestialascent.off", "aus");
        de("tooltip.celestialascent.ability.ore_sense", "Erzabbau zeigt alle Erze im Umkreis von %s Blöcken (%s s)");
        de("tooltip.celestialascent.ability.direct_drops", "Abgebautes landet direkt im Inventar");
        de("tooltip.celestialascent.strong_all", "Stark gegen: jeden Boss (+%s %%)");
        de("tooltip.celestialascent.strong_against", "Stark gegen: %s");
        de("tooltip.celestialascent.resisted_by", "Widerstand: %s");
        de("tooltip.celestialascent.resonance_hint_weapon", "Besiege Monster damit, um die Resonanz zu füllen");
        de("tooltip.celestialascent.resonance_hint_tool", "Besiege Monster damit oder baue Erze ab, um die Resonanz zu füllen");
        de("tooltip.celestialascent.oiled", "Himmelsöl: %s");
        de("tooltip.celestialascent.celestial_oil", "Überzieht eine Waffe oder ein Werkzeug %s Minuten lang: 25 %% mehr Schaden gegen Bosse");
        de("tooltip.celestialascent.celestial_oil.use", "Rechtsklick, während die andere Hand die Waffe hält");
        de("message.celestialascent.area_mining.on", "3×3-Abbau an");
        de("message.celestialascent.area_mining.off", "3×3-Abbau aus");
        de("message.celestialascent.oil_applied", "%s ist mit Himmelsöl überzogen (%s min)");
        de("message.celestialascent.oil_needs_weapon", "Halte eine Waffe oder ein Werkzeug in der anderen Hand");
        de("message.celestialascent.oil_expired", "Das Öl auf %s ist verbraucht");
        de("jei.celestialascent.drop_book", "%s %% Chance: ein verzaubertes Buch");
        de("jei.celestialascent.drop_book_low", "Himmelsbann, Stufenbrecher, Sternenwehr oder Resonanz, untere Hälfte ihrer Stufen");
        de("jei.celestialascent.drop_book_high", "Himmelsbann, Stufenbrecher, Sternenwehr oder Resonanz, bis zur höchsten Stufe");
        de("jei.celestialascent.info.weapons", "Geschmiedet an denselben Stationen wie die Rüstung, angefangen mit einem Netheritschwert, einer Netheritaxt, einer Netheritspitzhacke, einem Bogen oder einer Armbrust; jeder Schritt kostet so viel wie der Helm dieser Stufe. Verzauberungen und Namen bleiben erhalten.\n\nWie Rüstung entwickeln sich Waffen in fünf Stufen: Besiege Monster damit, um ihre Resonanz zu füllen (600, 1.800, 4.000, dann 8.000), und schließe die Entwicklung dort ab, wo es die Rüstung ihrer Stufe tut (Stufe V am Aufstiegsaltar). Jede Stufe bringt mehr Schaden (beim Multiwerkzeug Abbautempo), stärkt die Fähigkeit und verändert das Aussehen.");
        de("jei.celestialascent.info.bow", WeaponNumbers.de("Der Tooltip zeigt, wie viel Schaden ein voller Schuss verursacht, egal wie weit der Pfeil fliegt. Nach {draw} s ist der Bogen voll gespannt, und beim Spannen gehst du mit {walk} % deines Tempos.\n\nEin Pfeil ist ein Treffer des Bogens, aus dem er kommt: Seine Fähigkeit, Verzauberungen und Sockel, sein Himmelsöl und der Schaden aus seinen Perks zählen, auch wenn du dann schon etwas anderes in der Hand hältst. Aus der Nebenhand wirken seine Perks und Sockel nicht.\n\nWie im normalen Minecraft verletzen Pfeile keinen Enderman, keinen Wither unter der Hälfte seiner Lebenspunkte und keinen Enderdrachen, der gerade sitzt."));
        de("jei.celestialascent.info.crossbow", WeaponNumbers.de("Der Tooltip zeigt, wie viel Schaden ein Schuss verursacht, egal wie weit der Bolzen fliegt; ein Spieler erleidet {player_bolt} % davon. Das Laden dauert {load} s (mit Schnellladen weniger), und nach einem Bolzen dauert es {gap} s bis zum nächsten, auch aus einer anderen Armbrust. Sie verschießt jede Art von Pfeil, aber keine Feuerwerksraketen.\n\nEin Bolzen ist ein Treffer der Armbrust, aus der er kommt: Ihre Fähigkeit, Verzauberungen und Sockel, ihr Himmelsöl und der Schaden aus ihren Perks zählen, auch wenn du dann schon etwas anderes in der Hand hältst. Aus der Nebenhand wirken ihre Perks und Sockel nicht.\n\nWie im normalen Minecraft verletzen Bolzen keinen Enderman, keinen Wither unter der Hälfte seiner Lebenspunkte und keinen Enderdrachen, der gerade sitzt."));
        de("jei.celestialascent.info.weaknesses", "Schwach gegen (1,5-facher Schaden), widersteht (0,5-fach):\nFrosttitan: Magmawaffen; widersteht Frost\nMagmatitan: Frostwaffen; widersteht Magma\nGezeitentitan: Sturmwaffen; widersteht Gezeiten\nSturmtitan: Gezeitenwaffen; widersteht Sturm\nWächterkonstrukt, Ender-Koloss: Sturmwaffen\nAstralseraph, Nebelleviathan, Sonnenherold: Imperiale Waffen\nLeerenherrscher: Stellare Waffen\n\nAufstiegswaffen verursachen gegen jeden Boss 1,25-fachen Schaden. Es zählt die Waffe in deiner Haupthand, bei Pfeilen und Bolzen der Bogen oder die Armbrust dieser Mod, mit der du sie verschossen hast. Ein einzelner Treffer nimmt einem Boss weiterhin höchstens 8 % seiner Lebenspunkte.");
        de("jei.celestialascent.info.celestial_oil", "Rechtsklicke mit dem Öl, während die andere Hand eine Waffe oder ein Werkzeug hält (jedes Schwert, jede Axt, Spitzhacke, Schaufel, Hacke, jeder Streitkolben oder Dreizack geht, von Bögen und Armbrüsten nur die dieser Mod). 5 Minuten lang verursacht sie 25 % mehr Schaden gegen Bosse; solange das Öl hält, glänzt sie, und der Tooltip zeigt die Restzeit.\n\nHergestellt aus einem Titanensplitter, Lohenstaub und einer Glasflasche (ergibt 2).");
        de("jei.celestialascent.info.steadfast", "Standhaftigkeit nimmt 40 % des Schadens von Ultimate-Angriffen der Bosse weg, den großen Angriffen der dritten Stufe, vor denen dich die Aktionsleiste warnt. Andere Angriffe sind nicht betroffen.\n\nBraue einen Titanensplitter in einen Seltsamen Trank (3:00); mit Redstone 8:00. Wurf- und Verweiltränke wirken wie gewohnt.");

        // ---- codex ----
        de("item.celestialascent.celestial_codex", "Himmelskodex");
        de("tooltip.celestialascent.codex", "Rechtsklick zum Lesen");
        de("message.celestialascent.codex_given", "Du hast den Himmelskodex erhalten. Rechtsklicke ihn, um zu sehen, was als Nächstes zu tun ist.");

        // ---- JEI (only shown when JEI is installed) ----
        de("jei.celestialascent.summon", "Bossbeschwörung");
        de("jei.celestialascent.trades.banker", "Bankier-Angebote");
        de("jei.celestialascent.trades.titansmith", "Titanenschmied-Angebote");
        de("jei.celestialascent.trades.relic_dealer", "Reliquienhändler-Angebote");
        de("jei.celestialascent.time", "Dauer: %s s");
        de("jei.celestialascent.needs_resonance", "Braucht volle Resonanz (%s)");
        de("jei.celestialascent.level", "Stufe %s");
        de("jei.celestialascent.health", "Lebenspunkte: %s");
        de("jei.celestialascent.drop_count", "Beute: %s");
        de("jei.celestialascent.drop_looting", "Plünderung: bis zu +1 pro Stufe");
        de("jei.celestialascent.drop_each", "Jeder Spieler beim Kampf bekommt eigene Beute");
        de("jei.celestialascent.minions", "Schergen: %s");
        de("jei.celestialascent.exhaustion", "Erschöpfung: 9 %% Leben in 3 s oder Ultimate → taumelt 2,5 s, +25 %% Schaden");
        de("jei.celestialascent.where.shrine", "Benutze sein Elementarsiegel am Altar in der Mitte seines Schreins. Frost-, Gezeiten- und Sturmschreine liegen in der Oberwelt, der Magmaschrein im Nether.");
        de("jei.celestialascent.where.end", "Besiege ihn im End: Jeder Spieler im Umkreis von 200 Blöcken bekommt ein Drachenherz. Vier Endkristalle auf dem Ausgangsportal rufen ihn erneut.");
        de("jei.celestialascent.where.capital", "Bewacht die Pylonen der verfallenen Hauptstadt auf den äußeren Endinseln, nahe einem noch zerstörten Pylon. Titanenschmiede (Meister) verkaufen Karten dorthin.");
        de("jei.celestialascent.where.throne", "Benutze ein Drachenherz am leeren Thron in der Thronhalle der verfallenen Hauptstadt.");
        de("jei.celestialascent.where.fallen_stars", "Opfere 16 Sternenstaub an seinem Altar in einem Heiligtum der Gefallenen Sterne.");
        de("jei.celestialascent.where.herald", "Opfere 16 Sternenstaub an seinem Altar in den Gefallenen Sternen, sobald du den Astralseraph und den Nebelleviathan besiegt hast.");
        de("jei.celestialascent.where.abyss", "Benutze das Abgrundleuchtfeuer unterhalb von Höhe 40 im Abgrund. Der Thronboden der Abgrundzitadelle, in einer Halle tief im Gestein auf etwa Höhe 16, ist für diesen Kampf gemacht.");
        de("jei.celestialascent.info.coins", "Aster-Münzen gibt es in sieben Stufen, jede ist zehn Münzen der Stufe darunter wert. Bankiers tauschen Smaragde gegen Münzen, und Bosse und Auftragstafeln zahlen in Münzen.\n\nLeg eine Münze ins Handwerksfeld, um sie in zehn der Stufe darunter zu teilen. Um kleine Münzen zusammenzulegen, zahl sie an einem Bankschalter ein und heb größere ab.");
        de("jei.celestialascent.info.dragon_heart", "Wenn der Enderdrache stirbt, bekommt jeder Spieler im Umkreis von 200 Blöcken ein Drachenherz. Mit vier Endkristallen beschwörst du den Drachen erneut und bekommst weitere.\n\nDu brauchst Herzen für den Sternenkompass, um den Ender-Koloss zu wecken, und um Aufgestiegene Rüstung und Waffen auf Stufe III und noch einmal auf Stufe V zu entwickeln.");
        de("jei.celestialascent.info.dormant_star_core", "Die Himmlischen der Gefallenen Sterne lassen ihn fallen. Lade ihn in einem Himmelsaltar in der Oberwelt auf, nachts unter offenem Himmel, um einen Sternkern zu bekommen.");
        de("jei.celestialascent.info.shop_stall", "Dein eigener Laden: Füll sein Lager und leg Preis und Bündelgröße fest. Käufer zahlen mit Münzen oder ihrem Bankguthaben, und das Geld geht direkt auf dein Konto, auch wenn du offline bist.\n\nFreie Stände in Handelsstädten kannst du für 100 Münzen mieten: schleichen und rechtsklicken.");
        de("jei.celestialascent.info.quest_board", "Bietet jeden Tag drei Lieferaufträge. Sie bringen Münzen und steigern den Wohlstand des Dorfes. Bei jeder Wohlstandsstufe baut das Dorf von selbst etwas Neues.");
        de("jei.celestialascent.info.bank_counter", "Bewahrt deine Münzen auf einem Konto auf. Dein Guthaben gilt an jeder Bank, bleibt beim Tod erhalten, und Läden und Pylonen können davon abbuchen.\n\nEin Dorfbewohner ohne Beruf daneben wird zum Bankier.");
        de("jei.celestialascent.info.codex", "Jeder Spieler bekommt den Himmelskodex, wenn er zum ersten Mal beitritt. Er zeigt immer deinen nächsten Schritt auf dem Weg nach oben, mit Rezepten.\n\nVerloren? Stell aus einem Buch und einem Amethystsplitter einen neuen her.");
        de("jei.celestialascent.info.armor", "Diese Rüstung entwickelt sich in fünf Stufen. Kämpfe damit: Jedes besiegte Monster bringt ein Drittel seiner Lebenspunkte als Resonanz, ein Boss die Hälfte seiner Lebenspunkte.\n\nMit voller Resonanz (600 für Stufe II, 1.800 für III, 4.000 für IV, 8.000 für V) schließt du die Entwicklung ab: Stufe II bis IV an der Station des Sets (IV mit zwei Aufstiegssplittern eines der Bosse des Sets), Stufe V am Aufstiegsaltar mit einem Funken des Ersten und einem Prüfungsstern. Jede Stufe bringt mehr Rüstung und Härte, ab III auch Rückstoßresistenz.");
        de("jei.celestialascent.info.celestial_crystal", "Ein schwebender, sich drehender Kristall, der seine Umgebung erhellt (Lichtstufe 15). Er krönt den Sternenturm in Handelsstädten.\n\nHergestellt aus 4 Amethystsplittern, einem Goldbarren und Glowstonestaub.");
    }

    // ---- per boss (the title card of its intro shows its epithet) ----

    private static void frostTitan() {
        de("boss.celestialascent.frost_titan.epithet", "Herr des ewigen Winters");
        // Hinweise zu Angriffen, auf die man reagieren muss (absolute_zero steht bei den 1.x-Hinweisen oben).
        de("message.celestialascent.hint.frozen_grasp", "Weich seinem Griff aus!");
        de("message.celestialascent.hint.glacier_wall", "Eismauern wachsen: runter von den Linien!");
        de("message.celestialascent.hint.shatter", "Halt dich vom Eis fern!");
        de("message.celestialascent.hint.icicle_volley", "Eiszapfensalve: runter mit dir!");
    }

    private static void tideTitan() {
        de("boss.celestialascent.tide_titan.epithet", "Hüter der versunkenen Tiefe");
        de("entity.celestialascent.brine_crawler", "Salzkrabbler");
        de("entity.celestialascent.tide_bubble", "Wasserblase");
        // Hinweise zu Angriffen, auf die man reagieren muss (tsunami steht bei den 1.x-Hinweisen oben).
        de("message.celestialascent.hint.riptide_lunge", "Weich seinem Ausfall aus!");
        de("message.celestialascent.hint.bubble_prison", "Schlag auf die Blase, dann platzt sie!");
        de("message.celestialascent.hint.rising_tide", "Die Flut steigt! Brich ihren Riffwall auf, dann läuft sie ab.");
        de("message.celestialascent.hint.undertow", "Sog: lauf dagegen an!");
        de("message.celestialascent.hint.trident_volley", "Dreizacksalve: runter mit dir!");
        de("message.celestialascent.hint.tide_spout", "Die Flut zerrt dich aus deiner Deckung!");
    }

    private static void stormTitan() {
        de("boss.celestialascent.storm_titan.epithet", "Stimme der Gewitterfront");
        de("entity.celestialascent.storm_wisp", "Sturmirrlicht");
        // Hinweise zu Angriffen, auf die man reagieren muss (tempest steht bei den 1.x-Hinweisen oben).
        de("message.celestialascent.hint.storm_dash", "Weich seinem Sturmangriff aus!");
        de("message.celestialascent.hint.chain_lightning", "Kettenblitz: verteilt euch! Er springt auf jeden im Umkreis von 8 Blöcken über.");
        de("message.celestialascent.hint.static_field", "Statisches Feld: raus aus den geladenen Kreisen!");
        de("message.celestialascent.hint.eye_of_storm", "Auge des Sturms: hinein ins ruhige Auge oder raus aus dem Sturm!");
        de("message.celestialascent.hint.sky_bolt", "Der Blitz sucht Flieger: runter mit dir!");
        de("message.celestialascent.hint.storm_rods", "Blitzableiter wachsen! Zerstör sie, bevor sie einschlagen.");
    }

    private static void magmaTitan() {
        de("boss.celestialascent.magma_titan.epithet", "Herz des glühenden Kerns");
        de("entity.celestialascent.magma_brood", "Magmabrut");
        // Hinweise zu Angriffen, auf die man reagieren muss (cataclysm steht bei den 1.x-Hinweisen oben).
        de("message.celestialascent.hint.magma_fist", "Magmafaust: Risse laufen von ihrem Schlag weiter. Runter von der Linie!");
        de("message.celestialascent.hint.obsidian_shell", "Obsidianpanzer: Zerbrich ihn, um den Titanen taumeln zu lassen!");
        de("message.celestialascent.hint.lava_geysers", "Lavageysire: raus aus den Kreisen!");
        de("message.celestialascent.hint.molten_rain", "Glutregen! Bleib in Bewegung.");
        de("message.celestialascent.hint.fire_geyser", "Feuer steigt zu Fliegern auf: runter mit dir!");
        de("message.celestialascent.hint.magma_cracks", "Der Boden reißt zu Magma auf: schleich darüber oder geh außen herum.");
        de("message.celestialascent.hint.lava_streams", "Lavaströme fließen! Bleib ihnen fern.");
    }

    private static void sentinelConstruct() {
        de("boss.celestialascent.sentinel_construct.epithet", "Letzte Wache des Imperiums");
        de("entity.celestialascent.shield_drone", "Schilddrohne");
        de("entity.celestialascent.allied_sentinel", "Verbündeter Wächter");
        de("entity.celestialascent.afterimage", "Nachbild");
        de("message.celestialascent.hint.overload", "Spring über den Strahl oder geh in Deckung!");
        de("message.celestialascent.hint.sweep_laser", "Spring über den Strahl oder geh in Deckung!");
        de("message.celestialascent.hint.mortar_salvo", "Mörsergranaten: raus aus den Kreisen!");
        de("message.celestialascent.hint.shield_drones", "Zerstöre die Drohnen, um seinen Schild zu brechen!");
        de("message.celestialascent.hint.self_repair", "Es repariert sich: Triff es hart, um die Reparatur zu unterbrechen!");
        de("message.celestialascent.hint.tracking_laser", "Laser erfasst: runter!");
        de("message.celestialascent.hint.pylons", "Die Pylonen schocken jeden in ihrer Nähe: Zerbrich ihre Endstäbe!");
    }

    private static void enderColossus() {
        de("boss.celestialascent.ender_colossus.epithet", "Wächter des zerbrochenen Endes");
        de("entity.celestialascent.riftling", "Risswicht");
        de("entity.celestialascent.healing_crystal", "Heilkristall");
        de("message.celestialascent.hint.ender_beam", "Enderstrahl: raus aus dem Keil oder in Deckung!");
        de("message.celestialascent.hint.portal_ambush", "Es tritt hinter dir aus einem Riss: weg da!");
        de("message.celestialascent.hint.sky_inversion", "Die Schwerkraft packt dich: runter!");
        de("message.celestialascent.hint.inversion", "Die Schwerkraft kehrt sich um: weg von ihm!");
        de("message.celestialascent.hint.healing_crystals", "Zerschlag die Kristalle, bevor sie ihn heilen!");
        de("message.celestialascent.hint.gravity_well", "Stemm dich gegen den Sog: raus aus dem inneren Kreis!");
        de("message.celestialascent.hint.rift_storm", "Rissturm: schieß die Kugeln ab oder bleib in Bewegung!");
    }

    private static void astralSeraph() {
        de("boss.celestialascent.astral_seraph.epithet", "Chor des gefallenen Lichts");
        de("entity.celestialascent.crystal_warden", "Kristallwächter");
        // Hinweise zu Angriffen, auf die man reagieren muss (crystal_choir steht bei den 1.x-Hinweisen oben).
        de("message.celestialascent.hint.halo_disc", "Sein Heiligenschein kehrt zurück: runter von der Linie!");
        de("message.celestialascent.hint.radiant_nova", "Spring über den Lichtring!");
        de("message.celestialascent.hint.judgement_beam", "Bleib in Bewegung: der Strahl folgt dir!");
        de("message.celestialascent.hint.crystal_pillars", "Zerschlag die Kristalle auf den Säulen: sie schützen ihn!");
    }

    private static void nebulaLeviathan() {
        de("boss.celestialascent.nebula_leviathan.epithet", "Verschlinger zwischen den Sternen");
        de("entity.celestialascent.starling", "Sternling");
        // Hinweise zu Angriffen, auf die man reagieren muss (devour steht bei den 1.x-Hinweisen oben).
        de("message.celestialascent.hint.coil", "Raus aus dem Ring, bevor er sich um dich windet!");
        de("message.celestialascent.hint.tail_whip", "Er dreht dir den Schwanz zu: lauf an seinem Kopf vorbei!");
        de("message.celestialascent.hint.burrow_dive", "Er taucht unter dir auf: raus aus dem Kreis!");
        de("message.celestialascent.hint.gravity_tide", "Die Flut zieht und stößt: geh dagegen an!");
        de("message.celestialascent.hint.island_edge", "Der Inselrand bricht weg: bleib vom Rand fern!");
        de("message.celestialascent.hint.nebula_rifts", "Nebelrisse reißen im Boden auf: bleib ihnen fern!"); // B2b: der Ring
    }

    private static void sunHerald() {
        de("boss.celestialascent.sun_herald.epithet", "Bote der sterbenden Sonne");
        de("entity.celestialascent.ember_acolyte", "Glutakolyth");
        de("block.celestialascent.sun_fire", "Sonnenfeuer");
        de("death.attack.celestialascent.sun_fire", "%1$s verbrannte im Sonnenfeuer von %2$s");
        // Hinweise zu Angriffen, auf die man reagieren muss.
        de("message.celestialascent.hint.dawn_blade", "Drei Hiebe seines Stabs: weich zurück!");
        de("message.celestialascent.hint.corona_ring", "Ein Feuerring rast heran: spring darüber!");
        de("message.celestialascent.hint.skyward_spears", "Sonnenspeere steigen zu dir auf: runter mit dir!");
        de("message.celestialascent.hint.eclipse", "Bleib in Bewegung: das Licht schlägt ein, wo du standest!");
        de("message.celestialascent.hint.sunspear_volley", "Tritt aus den Warnlinien!");
        de("message.celestialascent.hint.solar_wind", "Der Sonnenwind schleudert dich zurück!");
        de("message.celestialascent.hint.supernova", "Such Deckung vor der Supernova!");
        de("message.celestialascent.hint.heliacal_rise", "Feuer regnet herab, dann landet er auf dir: bleib in Bewegung!");
        de("message.celestialascent.hint.sun_fire", "Sonnenfeuer brennt: halte dich fern!");
    }

    private static void voidSovereign() {
        de("boss.celestialascent.void_sovereign.epithet", "Herrscher über das Ungeschaffene");
        de("message.celestialascent.hint.void_meteors", "Meteore fallen: raus aus den Kreisen!");
        de("message.celestialascent.hint.black_hole", "Schwarzes Loch: geh aus seinem Sog heraus!");
        de("message.celestialascent.hint.shadow_step", "Er tritt hinter dir aus den Schatten: weg da!");
        de("message.celestialascent.hint.void_snare", "Eine Leerenkette greift nach dir: runter!");
        de("message.celestialascent.hint.collapse", "Der Boden bricht ein: weg von den Rissen!");
        de("message.celestialascent.hint.void_chains", "Leerenketten: bleib innerhalb von 8 Blöcken bei ihm!");
        de("message.celestialascent.hint.unmaking", "Die Auslöschung: raus aus jedem Kreis, bevor er zuschlägt!");
        de("message.celestialascent.hint.abyssal_throne", "Der Boden zerbröckelt vom Rand her: rück nah an ihn heran!");
    }

    /** B3a: der Erste Aufgestiegene. */
    private static void firstAscendant() {
        de("entity.celestialascent.first_ascendant", "Erster Aufgestiegener");
        de("boss.celestialascent.first_ascendant.the", "Der Erste Aufgestiegene");
        de("boss.celestialascent.first_ascendant.epithet", "Gefallene Krone der vier Reiche");
        de("boss.celestialascent.first_ascendant.stage2", "Reich der Ender");
        de("boss.celestialascent.first_ascendant.stage3", "Reich der Sterne");
        de("boss.celestialascent.first_ascendant.stage4", "Reich der Leere");
        de("boss.celestialascent.first_ascendant.stage5", "Aufgestiegen");
        de("boss.celestialascent.first_ascendant.line.1", "Noch einer, der aufsteigen will. Ich war der Erste. Ich werde der Letzte sein.");
        de("boss.celestialascent.first_ascendant.line.2", "Ein Imperium kniete vor mir. Knie auch du.");
        de("boss.celestialascent.first_ascendant.line.3", "Ich habe die Sterne vom Himmel gerissen. Sieh, wie sie für mich fallen.");
        de("boss.celestialascent.first_ascendant.line.4", "Die Leere hat mich nicht verschlungen. Ich habe sie verschlungen.");
        de("boss.celestialascent.first_ascendant.line.5", "Genug! Sieh, was Aufstieg wirklich bedeutet!");
        de("boss.celestialascent.first_ascendant.line.6", "Die Krone … ist schwer. Trag sie besser als ich.");
        de("item.celestialascent.zenith_sigil", "Zenitsiegel");
        de("item.celestialascent.spark_of_the_first", "Funke des Ersten");
        de("tooltip.celestialascent.spark_of_the_first", "Bringt mit einem Prüfungsstern ein Ausrüstungsteil am Aufstiegsaltar auf Stufe V");
        de("jei.celestialascent.info.spark_of_the_first", "Der Erste Aufgestiegene lässt ihn für jeden fallen, der gegen ihn gekämpft hat.\n\nStufe V jedes Ausrüstungsteils kostet am Aufstiegsaltar einen Funken des Ersten, einen Prüfungsstern und das Material des Sets: einen Kolosskern (Imperiale Ausrüstung), einen Sternkern (Stellare Ausrüstung), einen Urkern (Leerenausrüstung), ein Drachenherz (Aufgestiegene Ausrüstung), zwei Kerne vom Element des Teils (Titanenausrüstung; beim Titanen-Multiwerkzeug zwei beliebige).");
        de("constellation.celestialascent.crown", "Die Krone");
        de("jei.celestialascent.where.zenith", "Benutze ein Zenitsiegel am Aufstiegsaltar, sobald du den Leerenherrscher besiegt hast: der Aufstieg führt hinauf zum Thron des Zenits.");
        de("message.celestialascent.zenith.sky_bound", "Der Erste Aufgestiegene bindet den Himmel.");
        de("message.celestialascent.zenith.sky_free", "Der Himmel ist frei");
        de("message.celestialascent.zenith.edge", "Hier endet der Zenit");
        de("entity.celestialascent.realm_seal", "Reichssiegel");
        de("message.celestialascent.hint.seals", "Brich die Siegel!");
        de("message.celestialascent.hint.riposte_stance", "Seine Klinge ist erhoben: halt dich zurück, jeder Schlag wird beantwortet!");
        de("message.celestialascent.hint.blade_frost", "Seine Klinge wird zu Frost: ihre Treffer verlangsamen!");
        de("message.celestialascent.hint.blade_tide", "Seine Klinge wird zur Flut: ihre Treffer werfen dich zurück!");
        de("message.celestialascent.hint.blade_storm", "Seine Klinge wird zum Sturm: halt Abstand, ihre Treffer springen über!");
        de("message.celestialascent.hint.blade_magma", "Seine Klinge wird zu Magma: ihre Treffer hinterlassen brennenden Boden!");
        de("message.celestialascent.hint.ender_pylons", "Pylonen erheben sich: geh hinter den Säulen in Deckung, zerbrich beide Endstäbe, um einen zum Schweigen zu bringen!");
        de("message.celestialascent.hint.ender_marked", "Markierte Stellen fegen Strahlen über die Plattform: tritt aus ihren Linien!");
        de("message.celestialascent.hint.stars_constellation", "Er zeichnet Sternbilder: stell dich in die Lücken zwischen den Linien!");
        de("message.celestialascent.hint.void_holes", "Der äußere Ring bricht: Löcher der Leere öffnen sich, wo der Boden markiert ist!");
        de("message.celestialascent.hint.void_marked", "Die Leere bricht hervor, wo der Boden markiert ist: tritt aus den markierten Feldern!");
        de("message.celestialascent.hint.void_grasp", "Er zieht dich heran: sprinte gegen den Zug an!");
        de("message.celestialascent.hint.void_shadow", "Jeder Schlag hinterlässt einen Schatten, der erneut zuschlägt: weich zweimal aus!");
        de("message.celestialascent.hint.ascended", "Steig in die Lüfte oder spring von Insel zu Insel!");
    }

    // ---- B1: boss difficulty ----

    private static void difficulty() {
        // "Lebenspunkte", as the config comments and the Codex say it
        de("message.celestialascent.boss_adapts", "%s passt sich eurer Ausrüstung an: Lebenspunkte ×%s, Schaden ×%s");
        de("message.celestialascent.decimal", "%1$d,%2$d");
        de("message.celestialascent.decimal2", "%1$d,%2$d%3$d");
        de("boss.celestialascent.frost_titan.the", "Der Frosttitan");
        de("boss.celestialascent.tide_titan.the", "Der Gezeitentitan");
        de("boss.celestialascent.storm_titan.the", "Der Sturmtitan");
        de("boss.celestialascent.magma_titan.the", "Der Magmatitan");
        de("boss.celestialascent.sentinel_construct.the", "Das Wächterkonstrukt");
        de("boss.celestialascent.ender_colossus.the", "Der Ender-Koloss");
        de("boss.celestialascent.astral_seraph.the", "Der Astralseraph");
        de("boss.celestialascent.nebula_leviathan.the", "Der Nebelleviathan");
        de("boss.celestialascent.sun_herald.the", "Der Sonnenherold");
        de("boss.celestialascent.void_sovereign.the", "Der Leerenherrscher");
    }

    // ---- B2a: Ascension tiers ----

    private static void ascension() {
        de("ascension.celestialascent.tier.2", "Erstarkt");
        de("ascension.celestialascent.tier.3", "Entfesselt");
        de("ascension.celestialascent.tier.4", "Bedrängend");
        de("ascension.celestialascent.tier.5", "Unerbittlich");
        de("ascension.celestialascent.tier_line", "Stufe %s · %s");
        de("ascension.celestialascent.tier_plain", "Stufe %s");
        de("ascension.celestialascent.cost.none", "keine Zusatzkosten");
        de("ascension.celestialascent.cost.seal", "1 Aufstiegssiegel"); // "Siegel" alone would read as a sigil (Frostsiegel)
        de("ascension.celestialascent.cost.seals", "%s Aufstiegssiegel");
        de("ascension.celestialascent.cost.splitter", "1 Aufstiegssplitter"); // "Splitter" alone: the Titanensplitter
        de("ascension.celestialascent.cost.splitters", "%s Aufstiegssplitter");
        // the config option's name stays as the TOML file writes it
        de("message.celestialascent.boss_info_tier", "Aufstieg: %s");
        de("message.celestialascent.boss_info_tier_off", "Aufstieg: %s (eingestellt: %s, aber ascension.enabled ist aus)");
        de("item.celestialascent.ascension_seal", "Aufstiegssiegel");
        de("item.celestialascent.ascension_splitter", "Aufstiegssplitter");
        de("item.celestialascent.ascension_splitter.boss", "Aufstiegssplitter (%s)");
        de("block.celestialascent.ascension_trophy", "Aufstiegstrophäe");
        de("block.celestialascent.ascension_trophy.named", "Trophäe: %s (%s)");
        de("ascension.celestialascent.unlocked", "%s: %s freigeschaltet");
        de("ascension.celestialascent.selected", "%s: %s");
        de("ascension.celestialascent.first_kill", "Stufe II öffnet sich mit dem ersten Sieg");
        de("ascension.celestialascent.off", "Aufstiegsstufen sind auf diesem Server abgeschaltet");
        de("ascension.celestialascent.missing", "%s – fehlt: %s");
        de("ascension.celestialascent.paid", "%s bezahlt: %s");
        de("item.celestialascent.abyssal_beacon.tier", "Beschwört auf %s");
        // JEI: worded as the Codex chapter ascension_tiers; a boss's stages are "Kampfphasen", as "Stufe" is the tier
        de("jei.celestialascent.ascension", "Aufstiegsstufen");
        de("jei.celestialascent.ascension.stats", "%s %% Lebenspunkte, %s %% Schaden");
        de("jei.celestialascent.ascension.defaults", "Standardwerte; die Konfiguration eines Servers kann sie ändern");
        de("jei.celestialascent.ascension.moves", "Angriffe und Kombos eine Kampfphase früher, außer Heilung und Schilden");
        de("jei.celestialascent.ascension.adds", "Bis zu 50 %% mehr Schergen und Helfer gleichzeitig; seine Gefahren und Zonen am Boden bleiben 50 %% länger");
        de("jei.celestialascent.ascension.rage", "Unter 25 %% Lebenspunkten Raserei bis zum Ende des Kampfes: 20 %% weniger Zeit zwischen seinen Angriffen");
        de("jei.celestialascent.ascension.cost", "Bezahlt zusätzlich zum üblichen Opfer");
        de("jei.celestialascent.ascension.each_win", "Jeder Sieg, für jeden, der eigene Beute bekommt");
        de("jei.celestialascent.ascension.first_win", "Dein erster Sieg auf dieser Stufe mit eigener Beute");
        de("jei.celestialascent.info.ascension_seal", "Bezahlt Bossbeschwörungen ab Aufstiegsstufe II: ein Aufstiegssiegel je Beschwörung, zusätzlich zum üblichen Opfer. Ein Aufstiegssiegel entsteht aus einem beliebigen Bosskern (den vier Titanenkernen, dem Kolosskern, einem Ruhenden Sternkern oder dem Leerenherz) und 4 Goldbarren.\n\nSchleiche und klicke mit Rechts auf den Beschwörungsblock eines Bosses, mit leerer Hand oder einem Gegenstand, der kein Block ist, um die Stufen durchzugehen, die du dort freigeschaltet hast; deine Aktionsleiste zeigt jede Stufe und ihre Kosten. Dann beschwörst du wie gewohnt, und die Aktionsleiste bestätigt Stufe und Kosten. Der Leerenherrscher hat keinen Beschwörungsblock: Schleiche und benutze das Abgrundleuchtfeuer, um seine Stufe durchzugehen. Das Leuchtfeuer behält die Stufe und zeigt sie in seinem Tooltip.\n\nDie Stufen eines Bosses öffnen sich mit dem ersten Sieg über ihn: Dann gehört dir Stufe II, und jeder Sieg auf der höchsten Stufe, die dir offensteht, öffnet die nächste.");
        de("jei.celestialascent.info.ascension_splitter", "Gewonnen ab Aufstiegsstufe II von jedem, der eigene Beute bekommt: je Sieg einer weniger als die Stufe (1 bis 4). Stufe III kostet 1 Aufstiegssplitter dieses Bosses, IV 2, V 3, zusätzlich zu einem Aufstiegssiegel.\n\nJeder Boss hat seinen eigenen Aufstiegssplitter, in seiner Farbe.\n\nZwei Aufstiegssplitter eines Bosses bringen ein Teil seines Sets an der Station des Sets auf Stufe IV: die eines Titanen für Titanenausrüstung seines Elements (beim Titanen-Multiwerkzeug: die eines beliebigen Titanen), die des Wächterkonstrukts oder des Ender-Kolosses für Imperiale Ausrüstung, die eines Himmlischen für Stellare Ausrüstung, die des Leerenherrschers für Leerenausrüstung, die des Ersten Aufgestiegenen für Aufgestiegene Ausrüstung.");
        de("tooltip.celestialascent.ascension_splitter.tiers", "Aufstiegsstufen III bis V kosten Aufstiegssplitter ihres Bosses");
        de("tooltip.celestialascent.ascension_splitter", "Zwei desselben Bosses bringen ein Teil seines Sets auf Stufe IV");
        de("jei.celestialascent.info.ascension_trophy", "Dein erster Sieg auf jeder Aufstiegsstufe ab II, bei dem du eigene Beute bekommst, bringt eine Trophäe: den Boss in Miniatur auf einem Sockel, gerahmt in Bronze für Stufe II, Silber für III, Gold für IV und Sternenlicht für V. Sie behält ihren Boss und ihre Stufe, wenn du sie abbaust.");
    }

    /** B2b: die Prüfung (Boss-Ansturm). */
    private static void trial() {
        de("trial.celestialascent.rush.titans", "Titanen");
        de("trial.celestialascent.rush.empire_abyss", "Imperium & Abgrund");
        de("trial.celestialascent.rush.stars", "Sterne");
        de("trial.celestialascent.rush.great", "Großer Ansturm");
        de("trial.celestialascent.rush.titans.condition", "Besiege alle vier Elementar-Titanen einmal.");
        de("trial.celestialascent.rush.empire_abyss.condition", "Besiege das Wächterkonstrukt, den Ender-Koloss und den Leerenherrscher einmal.");
        de("trial.celestialascent.rush.stars.condition", "Besiege den Astralseraph, den Nebelleviathan und den Sonnenherold einmal.");
        de("trial.celestialascent.rush.great.condition", "Gewinne die anderen drei Anstürme und besiege den Ersten Aufgestiegenen.");
        de("trial.celestialascent.cost.seal", "1 Aufstiegssiegel");
        de("trial.celestialascent.cost.seals", "%s Aufstiegssiegel");
        de("trial.celestialascent.cost.boss_splitter", "1 Aufstiegssplitter (%s)");
        de("trial.celestialascent.cost.boss_splitters", "%s Aufstiegssplitter (%s)");
        de("trial.celestialascent.delivered", "Was dir die Prüfung, eine Beschwörung oder eine Station schuldete, ist bei dir: eine Rückerstattung nach einem Serverstopp, Belohnungen, die nicht ins Inventar passten, oder die Aufstiegssplitter eines aufgewerteten Teils.");
        de("block.celestialascent.trial_stone", "Prüfungsstein");
        de("block.celestialascent.trial_bricks", "Prüfungsziegel");
        de("block.celestialascent.trial_lamp", "Prüfungslampe");
        de("block.celestialascent.return_beacon", "Rückkehrfeuer");
        de("block.celestialascent.trial_altar", "Prüfungsaltar");
        de("item.celestialascent.trial_star", "Prüfungsstern");
        de("trial.celestialascent.refuse.off", "Die Prüfung ist auf diesem Server abgeschaltet.");
        de("trial.celestialascent.refuse.dimension", "Dieser Server hat keine Prüfungsdimension.");
        de("trial.celestialascent.refuse.away", "Du bist nicht an diesem Altar: Beginne die Prüfung direkt neben ihm.");
        de("trial.celestialascent.refuse.running", "An diesem Altar läuft bereits eine Prüfung.");
        de("trial.celestialascent.refuse.in_run", "Du bist bereits in einer Prüfung.");
        de("trial.celestialascent.refuse.locked", "%s ist gesperrt: %s");
        de("trial.celestialascent.refuse.tier", "Du hast %s für diesen Ansturm nicht freigeschaltet.");
        de("trial.celestialascent.refuse.missing", "Es fehlt: %s");
        de("trial.celestialascent.refuse.full", "Alle Arenen der Prüfung sind belegt.");
        de("trial.celestialascent.refuse.arena", "Die Arena der Prüfung konnte nicht gebaut werden.");
        de("trial.celestialascent.refuse.dead_or_spectating", "Tot oder als Zuschauer kannst du keine Prüfung beginnen.");
        de("trial.celestialascent.refuse.left_out", "Nur wer den Ersten Aufgestiegenen besiegt hat, darf sich ihm im Großen Ansturm stellen.");
        de("trial.celestialascent.time", "%s:%s,%s");
        de("trial.celestialascent.bar.first", "Zuerst: %s · %s s");
        de("trial.celestialascent.bar.zenith", "Der Zenit: %s · %s s");
        de("trial.celestialascent.bar.next", "Als Nächstes: %s · %s s");
        de("trial.celestialascent.bar.return", "Rückkehr in %s s");
        de("trial.celestialascent.won", "Prüfung gewonnen: %s auf %s in %s.");
        de("trial.celestialascent.failed", "Die Prüfung ist gescheitert (%s): Niemand ist mehr in der Arena, und ihre Kosten sind verbraucht.");
        de("trial.celestialascent.returned", "Du wurdest aus der Prüfung zu ihrem Altar zurückgebracht.");
        de("trial.celestialascent.returned_spawn", "Du wurdest aus der Prüfung zu deinem Einstiegspunkt zurückgebracht: Ihr Altar war nicht erreichbar.");
        de("trial.celestialascent.beacon.confirm", "Benutze das Feuer noch einmal, um die Prüfung aufzugeben.");
        de("trial.celestialascent.beacon.left", "Du hast die Prüfung verlassen.");
        de("trial.celestialascent.aborted", "Die Prüfung (%s) wurde abgebrochen: Sie konnte nicht weitergehen.");
        de("trial.celestialascent.left_arena", "Du hast die Arena verlassen: Du bist aus der Prüfung ausgeschieden.");
        de("trial.celestialascent.move_failed", "Der Weg in den Zenit ist gescheitert; du bist zurück am Altar.");
        de("block.celestialascent.rush_trophy", "Ansturm-Trophäe");
        de("block.celestialascent.rush_trophy.named", "%s · %s");
        de("trial.celestialascent.rush.titans.trophy", "Trophäe des Titanen-Ansturms");
        de("trial.celestialascent.rush.empire_abyss.trophy", "Trophäe des Ansturms Imperium & Abgrund");
        de("trial.celestialascent.rush.stars.trophy", "Trophäe des Sternen-Ansturms");
        de("trial.celestialascent.rush.great.trophy", "Trophäe des Großen Ansturms");
        de("trial.celestialascent.record", "Eine neue Bestzeit auf diesem Server: Platz %s von %s.");
        de("container.celestialascent.trial_altar", "Prüfungsaltar");
        de("trial.celestialascent.menu.start", "Prüfung beginnen");
        de("trial.celestialascent.menu.off", "Die Prüfung ist auf diesem Server abgeschaltet.");
        de("trial.celestialascent.menu.running", "An diesem Altar läuft eine Prüfung.");
        de("trial.celestialascent.menu.cost", "Kosten: %s");
        de("trial.celestialascent.menu.first", "Erster Sieg auf dieser Stufe: %s, %s");
        de("trial.celestialascent.menu.first_done", "Erster Sieg auf dieser Stufe: schon deiner");
        de("trial.celestialascent.menu.each", "Jeder Sieg: %s");
        de("trial.celestialascent.menu.each_splitter", "1 Aufstiegssplitter je Boss");
        de("trial.celestialascent.menu.each_splitters", "%s Aufstiegssplitter je Boss");
        de("trial.celestialascent.menu.best", "Bestzeiten (%s)");
        de("trial.celestialascent.menu.best_none", "Noch keine Zeit.");
        de("trial.celestialascent.menu.best_line", "%s. %s  %s");
        de("jei.celestialascent.info.trial_star", "Ein seltenes Material: Einen gibt es für deinen ersten Sieg jedes Ansturms auf jeder Stufe der Prüfung. Mit einem Funken des Ersten und dem Material des Sets bringt er ein Ausrüstungsteil am Aufstiegsaltar auf Stufe V.");
        de("tooltip.celestialascent.trial_star", "Bringt mit einem Funken des Ersten ein Ausrüstungsteil am Aufstiegsaltar auf Stufe V");
        de("jei.celestialascent.info.rush_trophy", "Es gibt sie für deinen ersten Sieg in einem Ansturm auf jeder Stufe der Prüfung: das Wappen des Ansturms auf einem Sockel, gerahmt in Sternstein für Stufe I, Bronze für II, Silber für III, Gold für IV und Sternenlicht für V. Sie behält Ansturm und Stufe, wenn du sie abbaust.");
        de("jei.celestialascent.info.trial_altar", "Klicke ihn mit Rechts an, um einen Ansturm der Prüfung zu beginnen: Wähle einen freigeschalteten Ansturm und eine Stufe, und jeder im Umkreis von 8 Blöcken kommt mit. Wer startet, bezahlt 1 Aufstiegssiegel je Boss und ab Stufe III außerdem die Aufstiegssplitter jedes Bosses, die eine einzelne Beschwörung auf dieser Stufe kostet.");
    }

    /** B3a: der Zenit (der Aufstieg zum Ersten Aufgestiegenen). */
    private static void zenith() {
        de("zenith.celestialascent.failed", "Der Aufstieg ist gescheitert (%s): Niemand ist mehr auf dem Zenit, und seine Kosten sind verbraucht.");
        de("zenith.celestialascent.aborted", "Der Aufstieg (%s) wurde abgebrochen: Er konnte nicht weitergehen.");
        de("zenith.celestialascent.left_arena", "Du hast den Thron des Zenits verlassen: Du bist aus dem Aufstieg ausgeschieden.");
        de("zenith.celestialascent.beacon.confirm", "Benutze das Feuer noch einmal, um den Aufstieg aufzugeben.");
        de("zenith.celestialascent.beacon.left", "Du hast den Aufstieg verlassen.");
        de("zenith.celestialascent.bar.arrival", "%s · %s s");
        de("zenith.celestialascent.return", "Rückkehr in %s s");
        de("zenith.celestialascent.refuse.off", "Der Aufstieg ist auf diesem Server abgeschaltet.");
        de("zenith.celestialascent.refuse.dead_or_spectating", "Tot oder als Zuschauer kannst du nicht aufsteigen.");
        de("zenith.celestialascent.refuse.dimension", "Dieser Server hat keine Zenitdimension.");
        de("zenith.celestialascent.refuse.away", "Du bist nicht an diesem Altar: Steig direkt neben ihm auf.");
        de("zenith.celestialascent.refuse.running", "Von diesem Altar aus läuft bereits ein Aufstieg.");
        de("zenith.celestialascent.refuse.in_run", "Du bist bereits in einer Prüfung oder einem Aufstieg.");
        de("zenith.celestialascent.refuse.full", "Alle Throne des Zenits sind belegt.");
        de("zenith.celestialascent.refuse.arena", "Der Thron des Zenits konnte nicht gebaut werden.");
        de("zenith.celestialascent.refuse.not_worthy", "Nur wer den Leerenherrscher besiegt hat, darf aufsteigen.");
        de("zenith.celestialascent.refuse.left_out", "Nur wer den Leerenherrscher besiegt hat, darf aufsteigen.");
        de("zenith.celestialascent.refuse.tier", "%s ist für den Ersten Aufgestiegenen noch nicht freigeschaltet.");
        de("zenith.celestialascent.refuse.sigil", "Zum Aufsteigen brauchst du ein Zenitsiegel.");
        de("zenith.celestialascent.refuse.missing", "%s – fehlt: %s");
        de("block.celestialascent.zenith_stone", "Zenitstein");
        de("block.celestialascent.zenith_seam_stone", "Zenit-Nahtstein");
        de("block.celestialascent.zenith_bricks", "Zenitziegel");
        de("block.celestialascent.zenith_lamp", "Zenitlampe");
        de("death.attack.celestialascent.zenith_fall", "%1$s stürzte vom Zenit");
        de("jei.celestialascent.info.zenith_sigil", "Öffnet den Weg zum Zenit. Benutze es am Aufstiegsaltar, sobald du den Leerenherrscher besiegt hast: Du und jeder im Umkreis von 8 Blöcken, der ihn ebenfalls besiegt hat, steigt zu einem eigenen Thron auf, um dem Ersten Aufgestiegenen gegenüberzutreten.\n\nJeder Aufstieg kostet ein Zenitsiegel; ab Stufe II kommen die Kosten der Stufe hinzu, wie bei jeder Beschwörung. Ein verlorener Kampf verbraucht es, ein durch einen Serverstopp oder Absturz abgebrochener Aufstieg gibt es zurück.\n\nHergestellt aus Titanensplittern, Sternenstaub, Leerenessenz, Imperialer Panzerplatte und einem Goldbarren.");
    }
}
