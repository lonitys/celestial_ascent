package com.celestialascent.datagen;

import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.socket.PowerId;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The builds' texts (perks, sockets, the side hit's death messages, the station's tabs, the coin shortfall), English and
 * German side by side in one file: LangGen.addTranslations calls {@link #en}, LangGenDe's table {@link #de}. German numbers
 * in the German style (a decimal comma, a space before %, a thousands dot); a percent sign is written %%; a line shown in a
 * tooltip ends without a period.
 */
final class BuildLang {
    private BuildLang() {}

    static void en(BiConsumer<String, String> add) {
        coinsEn(add);
        perks(add, 0);
        powers(add, 0);
        sideHitsEn(add);
        stationEn(add);
        effectsEn(add);
        tooltipEn(add);
        jeiEn(add);
    }

    static void de(BiConsumer<String, String> de) {
        coinsDe(de);
        perks(de, 1);
        powers(de, 1);
        sideHitsDe(de);
        stationDe(de);
        effectsDe(de);
        tooltipDe(de);
        jeiDe(de);
    }

    // ---- coins (the price and the shortfall come formatted for their reader)

    private static void coinsEn(BiConsumer<String, String> add) {
        add.accept("message.celestialascent.coins_short", "Costs %s: you are %s short. Your carried coins or your bank balance must cover it on its own.");
    }

    private static void coinsDe(BiConsumer<String, String> de) {
        de.accept("message.celestialascent.coins_short", "Kostet %s: dir fehlen %s. Deine mitgeführten Münzen oder dein Bankguthaben müssen es allein decken.");
    }

    // ---- the side hit's death messages (a monster a perk's extra hit kills; a named weapon in the killer's hand: .item)

    private static void sideHitsEn(BiConsumer<String, String> add) {
        add.accept("death.attack.celestialascent.build_side_hit", "%1$s was cut down by %2$s");
        add.accept("death.attack.celestialascent.build_side_hit.item", "%1$s was cut down by %2$s using %3$s");
    }

    private static void sideHitsDe(BiConsumer<String, String> de) {
        de.accept("death.attack.celestialascent.build_side_hit", "%1$s wurde von %2$s niedergestreckt");
        de.accept("death.attack.celestialascent.build_side_hit.item", "%1$s wurde von %2$s mit %3$s niedergestreckt");
    }

    // ---- the station: its refusals on the action bar (core.station.StationEdits), then its screen's tabs, notes and buttons

    private static void stationEn(BiConsumer<String, String> add) {
        add.accept("message.celestialascent.station.away", "You are too far from the station.");
        add.accept("message.celestialascent.station.wrong_tab", "That button belongs to another tab.");
        add.accept("message.celestialascent.station.no_piece", "Put a piece of evolving gear in the station first.");
        add.accept("message.celestialascent.station.no_next_stage", "This piece has reached its last stage: there is nothing left to pick.");
        add.accept("message.celestialascent.station.pick_elsewhere", "Pick this piece's next perk at the station of its next stage: %s.");
        add.accept("message.celestialascent.station.wrong_station", "Perks and sockets of this piece are changed only at its set's station (%s) or at the Ascension Altar.");
        add.accept("message.celestialascent.station.not_reached", "This piece has not reached that stage yet.");
        add.accept("message.celestialascent.station.already_chosen", "That stage already has a perk: re-choose it for coins.");
        add.accept("message.celestialascent.station.not_chosen", "That stage has no perk yet: choose one for free.");
        add.accept("message.celestialascent.station.same_perk", "That perk is already chosen.");
        add.accept("message.celestialascent.station.socket_closed", "That socket opens at a later stage.");
        add.accept("message.celestialascent.station.socket_full", "That socket holds a splitter: remove it first.");
        add.accept("message.celestialascent.station.not_a_splitter", "Carry a boss's Ascension Splitter to fill a socket.");
        add.accept("message.celestialascent.station.socket_empty", "That socket is empty.");
        add.accept("message.celestialascent.station.socket_moved", "That socket holds another splitter now: look again before you remove one.");
        add.accept("message.celestialascent.station.nothing_to_confirm", "No upgrade here waits for a confirm.");
        add.accept("message.celestialascent.station.already_confirmed", "Another player has already confirmed this upgrade: the splitters go to them.");
        add.accept("message.celestialascent.station.splitters_back", "The splitters of the upgraded piece are back with you.");
        // the screen (client.StationScreen; places and fits: core.station.StationLayout)
        add.accept("gui.celestialascent.station.tab.evolve", "Evolve");
        add.accept("gui.celestialascent.station.tab.perks", "Perks");
        add.accept("gui.celestialascent.station.tab.sockets", "Sockets");
        add.accept("gui.celestialascent.station.pick", "Stage %s perk");
        add.accept("gui.celestialascent.station.pick_wait", "Pick one: the stage-up waits for it");
        add.accept("gui.celestialascent.station.pick_free", "Free to change until the piece reaches the stage");
        add.accept("gui.celestialascent.station.upgrade", "Into the next set");
        add.accept("gui.celestialascent.station.confirm_note", "The piece starts over at stage I: its perks are cleared, and its splitters come back to whoever confirms");
        add.accept("gui.celestialascent.station.confirm", "Confirm upgrade");
        add.accept("gui.celestialascent.station.confirmed", "Confirmed");
        add.accept("gui.celestialascent.station.rechoose", "Re-choose: %s");
        add.accept("gui.celestialascent.station.perks_hint", "Click a stage's other perk to re-choose it");
        add.accept("gui.celestialascent.station.choose_free", "A stage without a perk: one click chooses it, free");
        add.accept("gui.celestialascent.station.state.chosen", "Chosen");
        add.accept("gui.celestialascent.station.state.free", "Click to choose it, free");
        add.accept("gui.celestialascent.station.state.rechoose", "Click, then Re-choose for %s");
        add.accept("gui.celestialascent.station.state.pending", "Picked for stage %s");
        add.accept("gui.celestialascent.station.state.locked", "From stage %s");
        add.accept("gui.celestialascent.station.socket_empty", "Empty socket: click it with a splitter");
        add.accept("gui.celestialascent.station.socket_next", "Empty socket: the one above fills first");
        add.accept("gui.celestialascent.station.unknown_boss", "Unknown boss");
        add.accept("gui.celestialascent.station.socket_locked", "Opens at stage %s");
        add.accept("gui.celestialascent.station.remove", "Remove: %s");
        add.accept("gui.celestialascent.station.sockets_closed", "Sockets open at stages III, IV and V");
        add.accept("gui.celestialascent.station.no_piece", "Put a piece of evolving gear in the slot");
        add.accept("gui.celestialascent.station.edit_here", "Perks and sockets of this piece: only at its set's station (%s) or at the Ascension Altar");
        add.accept("gui.celestialascent.station.jei_evolve_only", "Recipes go in from the Evolve tab");
    }

    private static void stationDe(BiConsumer<String, String> de) {
        de.accept("message.celestialascent.station.away", "Du bist zu weit von der Station entfernt.");
        de.accept("message.celestialascent.station.wrong_tab", "Diese Schaltfläche gehört zu einem anderen Tab.");
        de.accept("message.celestialascent.station.no_piece", "Leg zuerst ein entwicklungsfähiges Ausrüstungsteil in die Station.");
        de.accept("message.celestialascent.station.no_next_stage", "Dieses Teil hat seine letzte Stufe erreicht: es gibt nichts mehr zu wählen.");
        de.accept("message.celestialascent.station.pick_elsewhere", "Den nächsten Perk dieses Teils wählst du an der Station seiner nächsten Stufe: %s.");
        de.accept("message.celestialascent.station.wrong_station", "Perks und Sockel dieses Teils änderst du nur an der Station seines Sets (%s) oder am Aufstiegsaltar.");
        de.accept("message.celestialascent.station.not_reached", "Dieses Teil hat diese Stufe noch nicht erreicht.");
        de.accept("message.celestialascent.station.already_chosen", "Diese Stufe hat schon einen Perk: wähle ihn gegen Münzen neu.");
        de.accept("message.celestialascent.station.not_chosen", "Diese Stufe hat noch keinen Perk: wähle einen kostenlos.");
        de.accept("message.celestialascent.station.same_perk", "Dieser Perk ist schon gewählt.");
        de.accept("message.celestialascent.station.socket_closed", "Dieser Sockel öffnet sich erst auf einer späteren Stufe.");
        de.accept("message.celestialascent.station.socket_full", "In diesem Sockel steckt ein Aufstiegssplitter: entferne ihn zuerst.");
        de.accept("message.celestialascent.station.not_a_splitter", "Nimm einen Aufstiegssplitter eines Bosses auf, um einen Sockel zu füllen.");
        de.accept("message.celestialascent.station.socket_empty", "Dieser Sockel ist leer.");
        de.accept("message.celestialascent.station.socket_moved", "In diesem Sockel steckt jetzt ein anderer Aufstiegssplitter: sieh noch einmal hin, bevor du einen entfernst.");
        de.accept("message.celestialascent.station.nothing_to_confirm", "Hier wartet keine Aufwertung auf eine Bestätigung.");
        de.accept("message.celestialascent.station.already_confirmed", "Ein anderer Spieler hat diese Aufwertung schon bestätigt: die Aufstiegssplitter gehen an ihn.");
        de.accept("message.celestialascent.station.splitters_back", "Die Aufstiegssplitter des aufgewerteten Teils sind wieder bei dir.");
        // the screen
        de.accept("gui.celestialascent.station.tab.evolve", "Entwickeln");
        de.accept("gui.celestialascent.station.tab.perks", "Perks");
        de.accept("gui.celestialascent.station.tab.sockets", "Sockel");
        de.accept("gui.celestialascent.station.pick", "Perk der Stufe %s");
        de.accept("gui.celestialascent.station.pick_wait", "Wähle einen: die Entwicklung wartet darauf");
        de.accept("gui.celestialascent.station.pick_free", "Kostenlos änderbar, bis das Teil die Stufe erreicht");
        de.accept("gui.celestialascent.station.upgrade", "Ins nächste Set");
        de.accept("gui.celestialascent.station.confirm_note", "Das Teil beginnt wieder bei Stufe I: seine Perks werden gelöscht, seine Aufstiegssplitter gehen an den, der bestätigt");
        de.accept("gui.celestialascent.station.confirm", "Bestätigen");
        de.accept("gui.celestialascent.station.confirmed", "Bestätigt");
        de.accept("gui.celestialascent.station.rechoose", "Neu wählen: %s");
        de.accept("gui.celestialascent.station.perks_hint", "Klick den anderen Perk einer Stufe, um ihn neu zu wählen");
        de.accept("gui.celestialascent.station.choose_free", "Stufe ohne Perk: ein Klick wählt ihn, kostenlos");
        de.accept("gui.celestialascent.station.state.chosen", "Gewählt");
        de.accept("gui.celestialascent.station.state.free", "Klick zum Wählen, kostenlos");
        de.accept("gui.celestialascent.station.state.rechoose", "Klick, dann neu wählen für %s");
        de.accept("gui.celestialascent.station.state.pending", "Für Stufe %s gewählt");
        de.accept("gui.celestialascent.station.state.locked", "Ab Stufe %s");
        de.accept("gui.celestialascent.station.socket_empty", "Leerer Sockel: klicke mit einem Aufstiegssplitter");
        de.accept("gui.celestialascent.station.socket_next", "Leerer Sockel: wird nach dem oberen gefüllt");
        de.accept("gui.celestialascent.station.unknown_boss", "Unbekannter Boss");
        de.accept("gui.celestialascent.station.socket_locked", "Öffnet ab Stufe %s");
        de.accept("gui.celestialascent.station.remove", "Entfernen: %s");
        de.accept("gui.celestialascent.station.sockets_closed", "Sockel öffnen sich ab den Stufen III, IV und V");
        de.accept("gui.celestialascent.station.no_piece", "Leg ein entwicklungsfähiges Ausrüstungsteil in den Platz");
        de.accept("gui.celestialascent.station.edit_here", "Perks und Sockel dieses Teils: nur an der Station seines Sets (%s) oder am Aufstiegsaltar");
        de.accept("gui.celestialascent.station.jei_evolve_only", "Rezepte nur über den Tab Entwickeln");
    }

    // ---- the perks (spec §3.2; the names are final): name and text in English, name and text in German

    private static final Map<PerkId, String[]> PERKS = new EnumMap<>(PerkId.class);
    private static final Map<PerkKind, String[]> KINDS = new EnumMap<>(PerkKind.class);
    private static final Map<PowerId, String[]> POWERS = new EnumMap<>(PowerId.class);

    private static void perk(PerkId id, String en, String enText, String de, String deText) {
        PERKS.put(id, new String[]{en, enText, de, deText});
    }

    private static void kind(PerkKind kind, String en, String de) {
        KINDS.put(kind, new String[]{en, de});
    }

    private static void power(PowerId id, String en, String de) {
        POWERS.put(id, new String[]{en, de});
    }

    /** Every perk's name and text and every kind's name in one language (0 English, 1 German); a missing entry fails datagen. */
    private static void perks(BiConsumer<String, String> add, int lang) {
        for (PerkId id : PerkId.values()) {
            String[] t = PERKS.get(id);
            if (t == null) throw new IllegalStateException("no text for the perk " + id);
            add.accept(id.nameKey(), t[2 * lang]);
            add.accept(id.descKey(), t[2 * lang + 1]);
        }
        for (PerkKind k : PerkKind.values()) {
            String[] t = KINDS.get(k);
            if (t == null) throw new IllegalStateException("no name for the kind " + k);
            add.accept(k.nameKey(), t[lang]);
        }
    }

    /** Every power's line in one language (0 English, 1 German); a missing entry fails datagen. */
    private static void powers(BiConsumer<String, String> add, int lang) {
        for (PowerId id : PowerId.values()) {
            String[] t = POWERS.get(id);
            if (t == null) throw new IllegalStateException("no line for the power " + id);
            add.accept(id.lineKey(), t[lang]);
        }
    }

    static {
        kind(PerkKind.HELMET, "Helmet", "Helm");
        kind(PerkKind.CHESTPLATE, "Chestplate", "Harnisch");
        kind(PerkKind.LEGGINGS, "Leggings", "Beinschutz");
        kind(PerkKind.BOOTS, "Boots", "Stiefel");
        kind(PerkKind.SWORD, "Sword", "Schwert");
        kind(PerkKind.BATTLEAXE, "Battleaxe", "Kampfaxt");
        kind(PerkKind.MULTITOOL, "Multitool", "Multiwerkzeug");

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
        perk(PerkId.CLEAVER, "Cleaver", "Hits ignore 10%% of the target's armor",
                "Spalter", "Treffer ignorieren 10 %% der Rüstung des Ziels");
        perk(PerkId.CONCUSSION, "Concussion", "Hits slow the target for 1 s (not bosses)",
                "Erschütterung", "Treffer verlangsamen das Ziel 1 s lang (keine Bosse)");
        perk(PerkId.QUAKE, "Quake", "Critical hits send out a shockwave: 30%% of the axe's damage to monsters within 3 blocks",
                "Beben", "Kritische Treffer lösen eine Schockwelle aus: 30 %% des Axtschadens an Monster im Umkreis von 3 Blöcken");
        perk(PerkId.ARMORBREAKER, "Armorbreaker", "Hits take 2 armor off the target for 5 s (up to 3 times)",
                "Panzerbrecher", "Treffer nehmen dem Ziel 2 Rüstungspunkte für 5 s (bis zu 3-mal)");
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
        power(PowerId.SENTINEL_CONSTRUCT_WEAPON, "Hits ignore 5%% of the target's armor", "Treffer ignorieren 5 %% der Rüstung des Ziels");
        power(PowerId.ENDER_COLOSSUS_ARMOR, "10%% chance to dodge a projectile with a short teleport", "10 %% Chance, einem Geschoss mit einem kurzen Teleport auszuweichen");
        power(PowerId.ENDER_COLOSSUS_WEAPON, "+0.5 attack reach", "+0,5 Angriffsreichweite");
        power(PowerId.ASTRAL_SERAPH_ARMOR, "You take 15%% less fall damage", "Du nimmst 15 %% weniger Fallschaden");
        power(PowerId.ASTRAL_SERAPH_WEAPON, "+10%% damage against flying monsters", "+10 %% Schaden gegen fliegende Monster");
        power(PowerId.NEBULA_LEVIATHAN_ARMOR, "5%% chance to dodge a melee hit in a burst of mist", "5 %% Chance, einem Nahkampftreffer in einer Nebelwolke auszuweichen");
        power(PowerId.NEBULA_LEVIATHAN_WEAPON, "Hits blind the target for 1 s, at most every 5 s (not bosses)", "Treffer blenden das Ziel 1 s lang, höchstens alle 5 s (keine Bosse)");
        power(PowerId.SUN_HERALD_ARMOR, "In daylight under the open sky, half a heart of healing every 8 s", "Bei Tageslicht unter freiem Himmel ein halbes Herz Heilung alle 8 s");
        power(PowerId.SUN_HERALD_WEAPON, "+10%% damage against undead", "+10 %% Schaden gegen Untote");
        power(PowerId.VOID_SOVEREIGN_ARMOR, "+2 max health", "+2 maximale Lebenspunkte");
        power(PowerId.VOID_SOVEREIGN_WEAPON, "2%% of your melee damage heals you", "2 %% deines Nahkampfschadens heilen dich");
        power(PowerId.FIRST_ASCENDANT_ARMOR, "You take 1%% less damage, +1 max health, +3%% speed", "Du nimmst 1 %% weniger Schaden, +1 maximaler Lebenspunkt, +3 %% Tempo");
        power(PowerId.FIRST_ASCENDANT_WEAPON, "+5%% damage", "+5 %% Schaden");
    }

    // ---- the perks' effects (the sword's Bleed; the battleaxe's Armorbreaker)

    private static void effectsEn(BiConsumer<String, String> add) {
        add.accept("effect.celestialascent.bleeding", "Bleeding");
        add.accept("effect.celestialascent.armor_broken", "Armor Broken");
    }

    private static void effectsDe(BiConsumer<String, String> de) {
        de.accept("effect.celestialascent.bleeding", "Blutung");
        de.accept("effect.celestialascent.armor_broken", "Rüstungsbruch");
    }

    // ---- tooltips (a piece's perks and stones, a splitter's powers; no line ends with a period)

    private static void tooltipEn(BiConsumer<String, String> add) {
        add.accept("tooltip.celestialascent.perk.chosen", "Perks: %s");
        add.accept("tooltip.celestialascent.perk.empty", "Choose at a station: perk %s");
        add.accept("tooltip.celestialascent.perk.empty_many", "Choose at a station: perks %s");
        add.accept("tooltip.celestialascent.perk.pending", "Next perk (%s): %s");
        add.accept("tooltip.celestialascent.socket.line", "%s: %s");
        add.accept("tooltip.celestialascent.socket.each", "%s, each: %s");
        add.accept("tooltip.celestialascent.socket.empty", "Empty socket");
        add.accept("tooltip.celestialascent.socket.empty_many", "Empty sockets");
        add.accept("tooltip.celestialascent.socket.unknown", "A splitter of an unknown boss: no power");
        add.accept("tooltip.celestialascent.socket.over_cap", "over the cap of %s, no effect");
        add.accept("tooltip.celestialascent.socket.some_over_cap", "%s over the cap of %s");
        add.accept("tooltip.celestialascent.socket.splitter", "In a core socket (stage III and up):");
        add.accept("tooltip.celestialascent.socket.on_armor", "On armor: %s");
        add.accept("tooltip.celestialascent.socket.on_weapon", "On a weapon: %s");
        add.accept("tooltip.celestialascent.stage_ward_short", "Ward: %s%%");
        add.accept("tooltip.celestialascent.page.armor", "Shift: set bonuses");
        add.accept("tooltip.celestialascent.page.weapon", "Shift: abilities");
        add.accept("tooltip.celestialascent.set_name.titan", "Titan Set");
        add.accept("tooltip.celestialascent.set_name.imperial", "Imperial Set");
        add.accept("tooltip.celestialascent.set_name.stellar", "Stellar Set");
        add.accept("tooltip.celestialascent.set_name.void", "Void Set");
        add.accept("tooltip.celestialascent.set_name.ascendant", "Ascendant Set");
    }

    private static void tooltipDe(BiConsumer<String, String> de) {
        de.accept("tooltip.celestialascent.perk.chosen", "Perks: %s");
        de.accept("tooltip.celestialascent.perk.empty", "An einer Station wählen: Perk %s");
        de.accept("tooltip.celestialascent.perk.empty_many", "An einer Station wählen: Perks %s");
        de.accept("tooltip.celestialascent.perk.pending", "Nächster Perk (%s): %s");
        de.accept("tooltip.celestialascent.socket.line", "%s: %s");
        de.accept("tooltip.celestialascent.socket.each", "%s, je Stein: %s");
        de.accept("tooltip.celestialascent.socket.empty", "Leerer Sockel");
        de.accept("tooltip.celestialascent.socket.empty_many", "Leere Sockel");
        de.accept("tooltip.celestialascent.socket.unknown", "Ein Aufstiegssplitter eines unbekannten Bosses: keine Kraft");
        de.accept("tooltip.celestialascent.socket.over_cap", "über der Grenze von %s, ohne Wirkung");
        de.accept("tooltip.celestialascent.socket.some_over_cap", "%s über der Grenze von %s");
        de.accept("tooltip.celestialascent.socket.splitter", "In einem Kernsockel (ab Stufe III):");
        de.accept("tooltip.celestialascent.socket.on_armor", "Auf Rüstung: %s");
        de.accept("tooltip.celestialascent.socket.on_weapon", "Auf einer Waffe: %s");
        de.accept("tooltip.celestialascent.stage_ward_short", "Schutz: %s %%");
        de.accept("tooltip.celestialascent.page.armor", "Umschalt: Set-Boni");
        de.accept("tooltip.celestialascent.page.weapon", "Umschalt: Fähigkeiten");
        de.accept("tooltip.celestialascent.set_name.titan", "Titanenset");
        de.accept("tooltip.celestialascent.set_name.imperial", "Imperiales Set");
        de.accept("tooltip.celestialascent.set_name.stellar", "Stellares Set");
        de.accept("tooltip.celestialascent.set_name.void", "Leerenset");
        de.accept("tooltip.celestialascent.set_name.ascendant", "Aufgestiegenes Set");
    }

    // ---- JEI: the Sockets category (its powers' lines are the tooltip's on_armor and on_weapon) and the perk pages

    private static void jeiEn(BiConsumer<String, String> add) {
        add.accept("jei.celestialascent.sockets", "Sockets");
        add.accept("jei.celestialascent.sockets.note", "Sockets open at stages III, IV and V; a power counts at most 3 times");
        add.accept("jei.celestialascent.info.perks.entry", "%s %s: %s");
        add.accept("jei.celestialascent.info.perks.helmet", "Helmet perks: from stage II on, every stage brings one of two perks. You choose it at the station of the helmet's set or at the Ascension Altar. It acts while you wear the helmet.");
        add.accept("jei.celestialascent.info.perks.chestplate", "Chestplate perks: from stage II on, every stage brings one of two perks. You choose it at the station of the chestplate's set or at the Ascension Altar. It acts while you wear the chestplate.");
        add.accept("jei.celestialascent.info.perks.leggings", "Leggings perks: from stage II on, every stage brings one of two perks. You choose it at the station of the leggings' set or at the Ascension Altar. It acts while you wear the leggings.");
        add.accept("jei.celestialascent.info.perks.boots", "Boots perks: from stage II on, every stage brings one of two perks. You choose it at the station of the boots' set or at the Ascension Altar. It acts while you wear the boots.");
        add.accept("jei.celestialascent.info.perks.sword", "Sword perks: from stage II on, every stage brings one of two perks. You choose it at the station of the sword's set or at the Ascension Altar. It acts while you hold the sword in your main hand.");
        add.accept("jei.celestialascent.info.perks.battleaxe", "Battleaxe perks: from stage II on, every stage brings one of two perks. You choose it at the station of the battleaxe's set or at the Ascension Altar. It acts while you hold the battleaxe in your main hand.");
        add.accept("jei.celestialascent.info.perks.multitool", "Multitool perks: from stage II on, every stage brings one of two perks. You choose it at the station of the multitool's set or at the Ascension Altar. It acts while you hold the multitool in your main hand.");
    }

    private static void jeiDe(BiConsumer<String, String> de) {
        de.accept("jei.celestialascent.sockets", "Sockel");
        de.accept("jei.celestialascent.sockets.note", "Sockel öffnen sich auf Stufe III, IV und V; eine Kraft zählt höchstens 3-mal");
        de.accept("jei.celestialascent.info.perks.entry", "%s %s: %s");
        de.accept("jei.celestialascent.info.perks.helmet", "Perks des Helms: Ab Stufe II bringt jede Stufe einen von zwei Perks. Du wählst ihn an der Station des Sets, zu dem der Helm gehört, oder am Aufstiegsaltar. Er wirkt, solange du den Helm trägst.");
        de.accept("jei.celestialascent.info.perks.chestplate", "Perks des Harnischs: Ab Stufe II bringt jede Stufe einen von zwei Perks. Du wählst ihn an der Station des Sets, zu dem der Harnisch gehört, oder am Aufstiegsaltar. Er wirkt, solange du den Harnisch trägst.");
        de.accept("jei.celestialascent.info.perks.leggings", "Perks des Beinschutzes: Ab Stufe II bringt jede Stufe einen von zwei Perks. Du wählst ihn an der Station des Sets, zu dem der Beinschutz gehört, oder am Aufstiegsaltar. Er wirkt, solange du den Beinschutz trägst.");
        de.accept("jei.celestialascent.info.perks.boots", "Perks der Stiefel: Ab Stufe II bringt jede Stufe einen von zwei Perks. Du wählst ihn an der Station des Sets, zu dem die Stiefel gehören, oder am Aufstiegsaltar. Er wirkt, solange du die Stiefel trägst.");
        de.accept("jei.celestialascent.info.perks.sword", "Perks des Schwerts: Ab Stufe II bringt jede Stufe einen von zwei Perks. Du wählst ihn an der Station des Sets, zu dem das Schwert gehört, oder am Aufstiegsaltar. Er wirkt, solange du das Schwert in der Haupthand hältst.");
        de.accept("jei.celestialascent.info.perks.battleaxe", "Perks der Kampfaxt: Ab Stufe II bringt jede Stufe einen von zwei Perks. Du wählst ihn an der Station des Sets, zu dem die Kampfaxt gehört, oder am Aufstiegsaltar. Er wirkt, solange du die Kampfaxt in der Haupthand hältst.");
        de.accept("jei.celestialascent.info.perks.multitool", "Perks des Multiwerkzeugs: Ab Stufe II bringt jede Stufe einen von zwei Perks. Du wählst ihn an der Station des Sets, zu dem das Multiwerkzeug gehört, oder am Aufstiegsaltar. Er wirkt, solange du das Multiwerkzeug in der Haupthand hältst.");
    }
}
