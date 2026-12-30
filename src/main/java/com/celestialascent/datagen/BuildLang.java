package com.celestialascent.datagen;

import com.celestialascent.evolution.build.BuildTexts;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.socket.PowerId;

import java.util.function.BiConsumer;

/**
 * The builds' texts (perks, sockets, the side hit's death messages, the station's tabs, the coin shortfall), English and
 * German side by side in one file: LangGen.addTranslations calls {@link #en}, LangGenDe's table {@link #de}. What the perks
 * and powers say comes from {@link BuildTexts}, which the Codex's lists read too. German numbers in the German style (a
 * decimal comma, a space before %, a thousands dot); a percent sign is written %%; a line shown in a tooltip ends without a
 * period.
 */
final class BuildLang {
    private BuildLang() {}

    static void en(BiConsumer<String, String> add) {
        coinsEn(add);
        perks(add, BuildTexts.EN);
        powers(add, BuildTexts.EN);
        sideHitsEn(add);
        stationEn(add);
        effectsEn(add);
        tooltipEn(add);
        jeiEn(add);
    }

    static void de(BiConsumer<String, String> de) {
        coinsDe(de);
        perks(de, BuildTexts.DE);
        powers(de, BuildTexts.DE);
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

    // ---- the perks, their kinds and the boss powers: written by BuildTexts, for the Codex too

    /** Every perk's name and text and every kind's name in one language; a missing entry fails datagen. */
    private static void perks(BiConsumer<String, String> add, int lang) {
        for (PerkId id : PerkId.values()) {
            add.accept(id.nameKey(), BuildTexts.name(id, lang));
            add.accept(id.descKey(), BuildTexts.text(id, lang));
        }
        for (PerkKind k : PerkKind.values()) add.accept(k.nameKey(), BuildTexts.name(k, lang));
    }

    /** Every power's line in one language; a missing entry fails datagen. */
    private static void powers(BiConsumer<String, String> add, int lang) {
        for (PowerId id : PowerId.values()) {
            add.accept(id.lineKey(), BuildTexts.text(id, lang));
            if (!id.rangedLineKey().equals(id.lineKey())) add.accept(id.rangedLineKey(), BuildTexts.rangedText(id, lang));
        }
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
        add.accept("tooltip.celestialascent.socket.on_ranged", "On a bow or crossbow: %s");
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
        de.accept("tooltip.celestialascent.socket.on_ranged", "Auf Bogen oder Armbrust: %s");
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
        add.accept("jei.celestialascent.info.perks.bow", "Bow perks: from stage II on, every stage brings one of two perks. You choose it at the station of the bow's set or at the Ascension Altar. It acts while you hold the bow in your main hand, and on the arrows you shot from there.");
        add.accept("jei.celestialascent.info.perks.crossbow", "Crossbow perks: from stage II on, every stage brings one of two perks. You choose it at the station of the crossbow's set or at the Ascension Altar. It acts while you hold the crossbow in your main hand, and on the bolts you shot from there.");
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
        de.accept("jei.celestialascent.info.perks.bow", "Perks des Bogens: Ab Stufe II bringt jede Stufe einen von zwei Perks. Du wählst ihn an der Station des Sets, zu dem der Bogen gehört, oder am Aufstiegsaltar. Er wirkt, solange du den Bogen in der Haupthand hältst, und auf die Pfeile, die du von dort verschossen hast.");
        de.accept("jei.celestialascent.info.perks.crossbow", "Perks der Armbrust: Ab Stufe II bringt jede Stufe einen von zwei Perks. Du wählst ihn an der Station des Sets, zu dem die Armbrust gehört, oder am Aufstiegsaltar. Er wirkt, solange du die Armbrust in der Haupthand hältst, und auf die Bolzen, die du von dort verschossen hast.");
    }
}
