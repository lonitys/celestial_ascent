package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.station.StationEdits;
import com.celestialascent.core.station.StationLayout;
import com.celestialascent.core.station.StationType;
import com.celestialascent.economy.Coins;
import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.trial.TrialAltarLayout;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The station screen without the client (decisions D.1–D.4; StationLayout): every place where it belongs and answering
 * its own clicks, and every text the screen draws fitting its place in English and German for the default font.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StationScreenTests {
    private StationScreenTests() {}

    static final String SCREEN = "c2_screen";
    private static final List<PerkOption> OPTIONS = List.of(PerkOption.A, PerkOption.B);

    /**
     * The places: the three tabs above the panel, side by side within its width, each answering at its centre (the
     * screen's hasClickedOutside counts their strip, gaps too, as inside); the overlays in the machine area above the
     * inventory label, rows II and III above the base slot and IV and V below it, the cells and the re-choose band beside
     * it, the three socket rows right of it, each place answering its own click and the base slot none; the Evolve card
     * left of the panel (at the screen's edge when there is no room), its cells and its button answering, no card below
     * the panel; a Remove line answering only on a filled frame (an empty frame's second line answers as its row); an
     * edit press on the place of the last one 500 ms after it at the earliest, on another place at once (a frame's insert
     * and its Remove one place, every perk cell, card cell and button its own), and none while one waits for the server's
     * answer. The texts, in each language: the tabs, every perk's name in a cell and on the card (P9), the card's
     * heading, notes and buttons, the re-choose button with each stage's cost and the Remove line with its cost (grouped in
     * that language), the hints, every boss's name and the unknown boss's, the empty and closed sockets' lines, the
     * overlays' notes for every station; none ending with a period. Every text on the overlays ends at least 2 px off their
     * inner frame on the right. The refusal box: it echoes exactly StationEdits.REFUSALS and the coin shortfall, each
     * wrapping to its lines with the longest real arguments, in each language, and no other station line (the splitters
     * given back); it goes below the panel on a 300 px screen, inside it over the inventory on a very short one, and at
     * 240 px below it for a short refusal and inside it for a long one; above the tabs for a panel set below the screen's
     * middle; always within the panel's x-range, its rows its own.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SCREEN)
    public static void theStationScreenFitsInBothLanguages(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        places(problems);
        for (String lang : List.of("en_us", "de_de")) {
            Map<String, String> text = GuideTests.langFile(lang);
            h.assertTrue(text.containsKey(StationLayout.tabKey(0)), lang + " has the station's texts (run runData?)");
            texts(problems, lang, text);
        }
        h.assertTrue(problems.isEmpty(), problems.size() + " problems: " + String.join("; ", problems));
        h.succeed();
    }

    private static void places(List<String> problems) {
        for (int t = 0; t < StationLayout.TABS; t++) {
            int x = StationLayout.tabX(t);
            if (x < 0 || x + StationLayout.TAB_W > StationLayout.WIDTH) problems.add("tab " + t + " leaves the panel's width");
            if (t > 0 && x < StationLayout.tabX(t - 1) + StationLayout.TAB_W) problems.add("tab " + t + " over the one before");
            hit(problems, "tab " + t, StationLayout.tabAt(x + StationLayout.TAB_W / 2.0, StationLayout.TAB_Y + StationLayout.TAB_H / 2.0),
                    StationLayout.Part.TAB, t, 0, PerkOption.NONE);
        }
        if (StationLayout.TAB_Y + StationLayout.TAB_H > 0 || StationLayout.TAB_OFF_Y + StationLayout.TAB_OFF_H > 0 || StationLayout.TAB_ON_Y < StationLayout.TAB_Y) {
            problems.add("the tabs leave their strip above the panel");
        }
        if (StationLayout.tabAt(StationLayout.WIDTH / 2.0, 6) != null) problems.add("the title answers as a tab");
        if (!StationLayout.inTabStrip(StationLayout.tabX(1) - StationLayout.TAB_GAP / 2.0, StationLayout.TAB_Y + 1) || StationLayout.inTabStrip(StationLayout.WIDTH / 2.0, 6)) {
            problems.add("the tab strip: its gaps inside, the title outside");
        }
        if (StationLayout.OVERLAY_X < 0 || StationLayout.OVERLAY_X + StationLayout.OVERLAY_W > StationLayout.WIDTH || StationLayout.OVERLAY_Y < 15
                || StationLayout.OVERLAY_Y + StationLayout.OVERLAY_H > StationLayout.INVENTORY_LABEL_Y) {
            problems.add("the overlay leaves the machine area");
        }
        int frameBottom = StationLayout.BASE_FRAME_Y + StationLayout.FRAME;
        for (int stage = 2; stage <= 5; stage++) {
            int y = StationLayout.rowY(stage);
            if (stage <= 3 ? y + StationLayout.ROW_H > StationLayout.BASE_FRAME_Y : y < frameBottom) problems.add("row " + stage + " over the base slot");
            if (y < StationLayout.OVERLAY_Y || y + StationLayout.ROW_H > StationLayout.OVERLAY_Y + StationLayout.OVERLAY_H) problems.add("row " + stage + " leaves the overlay");
            if (stage > 2 && y < StationLayout.rowY(stage - 1) + StationLayout.ROW_H) problems.add("row " + stage + " over the one before");
            for (PerkOption o : OPTIONS) {
                hit(problems, "cell " + stage + o, StationLayout.perksAt(StationLayout.cellX(o) + StationLayout.CELL_W / 2.0, y + StationLayout.ROW_H / 2.0),
                        StationLayout.Part.CELL, -1, stage, o);
            }
        }
        if (StationLayout.cellX(PerkOption.A) + StationLayout.CELL_W > StationLayout.cellX(PerkOption.B)
                || StationLayout.cellX(PerkOption.B) + StationLayout.CELL_W > StationLayout.OVERLAY_X + StationLayout.OVERLAY_W) {
            problems.add("the cells overlap or leave the overlay");
        }
        if (StationLayout.MID_X < StationLayout.BASE_FRAME_X + StationLayout.FRAME || StationLayout.MID_Y < StationLayout.rowY(3) + StationLayout.ROW_H
                || StationLayout.MID_Y + StationLayout.MID_H > StationLayout.rowY(4) || StationLayout.MID_X + StationLayout.MID_W > StationLayout.OVERLAY_X + StationLayout.OVERLAY_W) {
            problems.add("the re-choose band leaves its place beside the base slot");
        }
        hit(problems, "the re-choose band", StationLayout.perksAt(StationLayout.MID_X + StationLayout.MID_W / 2.0, StationLayout.MID_Y + StationLayout.MID_H / 2.0),
                StationLayout.Part.RECHOOSE, -1, 0, PerkOption.NONE);
        double baseX = StationLayout.BASE_FRAME_X + StationLayout.FRAME / 2.0, baseY = StationLayout.BASE_FRAME_Y + StationLayout.FRAME / 2.0;
        if (StationLayout.perksAt(baseX, baseY) != null || StationLayout.socketsAt(baseX, baseY, Sockets.MAX) != null) problems.add("the base slot answers as an overlay's place");
        if (StationLayout.SOCKET_FRAME_X < StationLayout.BASE_FRAME_X + StationLayout.FRAME) problems.add("the socket frames over the base slot");
        for (int f = 0; f < Sockets.MAX; f++) {
            int y = StationLayout.socketY(f);
            if (y < StationLayout.OVERLAY_Y || y + StationLayout.SOCKET_ROW_H > StationLayout.OVERLAY_Y + StationLayout.OVERLAY_H) problems.add("socket row " + f + " leaves the overlay");
            hit(problems, "socket frame " + f, StationLayout.socketsAt(StationLayout.SOCKET_FRAME_X + StationLayout.FRAME / 2.0, y + StationLayout.FRAME / 2.0,
                    Sockets.MAX), StationLayout.Part.SOCKET, f, 0, PerkOption.NONE);
            double bandX = StationLayout.SOCKET_TEXT_X + StationLayout.REMOVE_W / 2.0, bandY = y + StationLayout.REMOVE_Y + StationLayout.REMOVE_H / 2.0;
            hit(problems, "socket " + f + "'s Remove, filled", StationLayout.socketsAt(bandX, bandY, f + 1), StationLayout.Part.REMOVE, f, 0, PerkOption.NONE);
            // the same line of the first empty frame (its text's second line) answers as its row: no Remove where none is
            // drawn (a double click there, an insert and then the new Remove, is one place for the time floor below)
            hit(problems, "socket " + f + "'s Remove line, empty", StationLayout.socketsAt(bandX, bandY, f), StationLayout.Part.SOCKET, f, 0, PerkOption.NONE);
        }
        // an edit press: on the place of the last one 500 ms after it at the earliest (a double click sends one), on another
        // place at once; none while one waits for its answer
        long t = 1_000_000;
        for (boolean waiting : new boolean[]{false, true}) {
            for (long gap : new long[]{0, 499, 500}) {
                boolean sent = !waiting && gap == 500;
                if (StationLayout.mayEdit(t + gap, t, waiting, true) != sent) {
                    problems.add("an edit on the same place " + gap + " ms after the last" + (waiting ? ", one waiting" : "") + (sent ? " is refused" : " is sent"));
                }
            }
            if (StationLayout.mayEdit(t, t, waiting, false) == waiting) {
                problems.add("an edit on another place 0 ms after the last" + (waiting ? ", one waiting, is sent" : " is refused"));
            }
            if (StationLayout.mayEdit(t, StationLayout.NO_EDIT, waiting, true) == waiting) problems.add("the screen's first edit" + (waiting ? ", one waiting" : "") + ": wrong");
        }
        editPlaces(problems, t);
        if (StationLayout.cardX(200) != -(StationLayout.CARD_W + StationLayout.CARD_GAP)) problems.add("the card is not left of the panel: " + StationLayout.cardX(200));
        if (StationLayout.cardX(60) != -60) problems.add("on a narrow screen the card is not at its left edge: " + StationLayout.cardX(60));
        int cx = StationLayout.cardX(200);
        double inX = cx + StationLayout.CARD_PAD + StationLayout.cardTextWidth() / 2.0;
        for (int i = 0; i < 2; i++) {
            hit(problems, "the card's cell " + i, StationLayout.cardAt(inX, StationLayout.pickCellY(i) + StationLayout.CARD_CELL_H / 2.0, cx, false),
                    StationLayout.Part.PICK, i, 0, OPTIONS.get(i));
        }
        hit(problems, "the card's confirm", StationLayout.cardAt(inX, StationLayout.confirmButtonY() + StationLayout.CARD_BUTTON_H / 2.0, cx, true),
                StationLayout.Part.CONFIRM, -1, 0, PerkOption.NONE);
        if (StationLayout.cardAt(inX, StationLayout.cardHeadingY() + 4, cx, false) != null) problems.add("the card's heading answers as a cell");
        if (StationLayout.CARD_Y + StationLayout.cardHeight(true) > StationLayout.HEIGHT || StationLayout.CARD_Y + StationLayout.cardHeight(false) > StationLayout.HEIGHT) {
            problems.add("a card runs below the panel");
        }
        if (!StationLayout.inCard(cx + 2, StationLayout.CARD_Y + 2, cx, true) || StationLayout.inCard(2, 40, cx, true)) problems.add("the card's area");

        // every text on the overlays ends 2 px off their inner frame (its outline's column) on the right
        int frame = StationLayout.OVERLAY_X + StationLayout.OVERLAY_W - 1;
        right(problems, "a B cell's name", StationLayout.cellX(PerkOption.B) + StationLayout.CELL_TEXT_DX + StationLayout.cellTextWidth() * StationLayout.SMALL, frame);
        right(problems, "the band's hint", StationLayout.MID_X + StationLayout.midSmallWidth() * StationLayout.SMALL, frame);
        right(problems, "the re-choose button's label", StationLayout.MID_X + (StationLayout.MID_W + StationLayout.midTextWidth()) / 2.0, frame);
        right(problems, "a socket's lines", StationLayout.SOCKET_TEXT_X + StationLayout.socketTextWidth() * StationLayout.SMALL, frame);
        right(problems, "the Remove line", StationLayout.SOCKET_TEXT_X + StationLayout.REMOVE_TEXT_DX + StationLayout.removeTextWidth() * StationLayout.SMALL, frame);
        right(problems, "the overlay's note", StationLayout.NOTE_X + StationLayout.NOTE_W, frame);

        // the refusal box's three places, for a centred panel (as the screen puts it) and for one set low
        int panel = StationLayout.HEIGHT, most = StationLayout.REFUSAL_LINES, tall = StationLayout.refusalHeight(most);
        placed(problems, "300 px", StationLayout.refusalBox((300 - panel) / 2, panel, 300, most), StationLayout.RefusalPlace.BELOW,
                panel + StationLayout.REFUSAL_GAP);
        placed(problems, "240 px, a short refusal", StationLayout.refusalBox((240 - panel) / 2, panel, 240, 2), StationLayout.RefusalPlace.BELOW,
                panel + StationLayout.REFUSAL_GAP);
        placed(problems, "240 px, a long refusal", StationLayout.refusalBox((240 - panel) / 2, panel, 240, most), StationLayout.RefusalPlace.INSIDE,
                panel - StationLayout.REFUSAL_INSET - tall);
        placed(problems, "180 px", StationLayout.refusalBox((180 - panel) / 2, panel, 180, 1), StationLayout.RefusalPlace.INSIDE,
                panel - StationLayout.REFUSAL_INSET - StationLayout.refusalHeight(1));
        placed(problems, "a panel set low on 240 px", StationLayout.refusalBox(70, panel, 240, most), StationLayout.RefusalPlace.ABOVE,
                StationLayout.TAB_Y - StationLayout.REFUSAL_GAP - tall);
        if (panel - StationLayout.REFUSAL_INSET - tall < StationLayout.INVENTORY_LABEL_Y) problems.add("the refusal box inside the panel leaves the inventory");
        StationLayout.RefusalBox inside = StationLayout.refusalBox(0, panel, 100, most);
        if (!inside.contains(1, inside.y() + 1) || !inside.contains(StationLayout.WIDTH - 1, inside.y() + 1) || inside.contains(-1, inside.y() + 1)
                || inside.contains(StationLayout.WIDTH, inside.y() + 1)) {
            problems.add("the refusal box is not the panel's width");
        }
        // the screen's mouse reads the box through contains: its first and last rows are its own, the rows beside them not
        if (!inside.contains(1, inside.y()) || !inside.contains(1, inside.y() + inside.height() - 0.5) || inside.contains(1, inside.y() - 0.5)
                || inside.contains(1, inside.y() + inside.height())) {
            problems.add("the refusal box's rows: " + inside);
        }
        // a station line that is no refusal is never echoed (the splitters given back after an upgrade go to the chat)
        if (StationLayout.echoed(StationLayout.REFUSAL_PREFIX + "splitters_back")) problems.add("the splitters given back are echoed as a refusal");
    }

    private static void right(List<String> problems, String what, double end, int frame) {
        if (end > frame - 2) problems.add(what + " ends at " + end + ", within 2 px of the overlay's frame at " + frame);
    }

    private static void placed(List<String> problems, String what, StationLayout.RefusalBox box, StationLayout.RefusalPlace place, int y) {
        if (box.place() != place || box.y() != y) problems.add("the refusal box on " + what + ": " + box + ", not " + place + " at " + y);
    }

    private static void texts(List<String> problems, String lang, Map<String, String> text) {
        TrialAltarLayout.Texts t = (key, args) -> String.format(Locale.ROOT, text.getOrDefault(key, key), args);
        for (int tab = 0; tab < StationLayout.TABS; tab++) fits(problems, lang + " a tab", t.get(StationLayout.tabKey(tab)), StationLayout.tabTextWidth());
        for (PerkId id : PerkId.values()) {
            String name = t.get(id.nameKey());
            fits(problems, lang + " " + id + " in a cell (unscaled)", name, StationLayout.cellTextWidth());
            fits(problems, lang + " " + id + " on the card", name, StationLayout.cardCellTextWidth());
        }
        for (int stage = 2; stage <= 5; stage++) {
            fits(problems, lang + " a numeral (unscaled)", Numerals.roman(stage), StationLayout.numeralWidth());
            fits(problems, lang + " the pick's heading", StationLayout.pickHeading(t, stage), StationLayout.cardTextWidth());
            fits(problems, lang + " the re-choose button", StationLayout.rechooseLabel(t, lang, stage), StationLayout.midTextWidth());
        }
        wraps(problems, lang + " the pick's waiting note", t.get("gui.celestialascent.station.pick_wait"), StationLayout.cardTextWidth(), StationLayout.CARD_NOTE_LINES);
        wraps(problems, lang + " the pick's note", t.get("gui.celestialascent.station.pick_free"), StationLayout.cardTextWidth(), StationLayout.CARD_NOTE_LINES);
        fits(problems, lang + " the upgrade's heading", t.get("gui.celestialascent.station.upgrade"), StationLayout.cardTextWidth());
        wraps(problems, lang + " the upgrade's note", t.get("gui.celestialascent.station.confirm_note"), StationLayout.cardTextWidth(), StationLayout.CARD_CONFIRM_LINES);
        fits(problems, lang + " the confirm button", t.get("gui.celestialascent.station.confirm"), StationLayout.cardCellTextWidth());
        fits(problems, lang + " the confirmed button", t.get("gui.celestialascent.station.confirmed"), StationLayout.cardCellTextWidth());
        wraps(problems, lang + " the Perks hint", t.get("gui.celestialascent.station.perks_hint"), StationLayout.midSmallWidth(), StationLayout.MID_LINES);
        wraps(problems, lang + " the free choice's hint", t.get("gui.celestialascent.station.choose_free"), StationLayout.midSmallWidth(), StationLayout.MID_LINES);
        wraps(problems, lang + " an empty socket", t.get("gui.celestialascent.station.socket_empty"), StationLayout.socketTextWidth(), StationLayout.SOCKET_TEXT_LINES);
        wraps(problems, lang + " a later empty socket", t.get("gui.celestialascent.station.socket_next"), StationLayout.socketTextWidth(), StationLayout.SOCKET_TEXT_LINES);
        fits(problems, lang + " an unknown boss", t.get("gui.celestialascent.station.unknown_boss"), StationLayout.socketTextWidth());
        fits(problems, lang + " the Remove line", StationLayout.removeLabel(t, lang), StationLayout.removeTextWidth());
        for (int f = 0; f < Sockets.MAX; f++) fits(problems, lang + " a closed socket", StationLayout.lockedLine(t, f), StationLayout.socketTextWidth());
        for (String boss : BossReference.BOSSES) fits(problems, lang + " a socket's boss", t.get("entity.celestialascent." + boss), StationLayout.socketTextWidth());
        wraps(problems, lang + " the Sockets note", t.get("gui.celestialascent.station.sockets_closed"), StationLayout.NOTE_W, StationLayout.NOTE_LINES);
        wraps(problems, lang + " the no-piece note", t.get("gui.celestialascent.station.no_piece"), StationLayout.NOTE_W, StationLayout.NOTE_LINES);
        for (StationType type : StationType.all()) {
            wraps(problems, lang + " the edit note for " + type.id, StationLayout.editHere(t, type.id), StationLayout.NOTE_W, StationLayout.NOTE_LINES);
        }
        if (!StationLayout.rechooseLabel(t, lang, 5).contains(lang.startsWith("de") ? "50.000" : "50,000")) problems.add(lang + " the cost not grouped in its language");
        // the lines the screen echoes in its refusal box, with their longest real arguments: the widest station name in this
        // language (pick_elsewhere, wrong_station), the largest cost a station press asks with nothing to pay it (coins_short)
        String station = "";
        for (StationType type : StationType.all()) {
            String name = t.get("container.celestialascent." + type.id);
            if (FontWidths.width(name) > FontWidths.width(station)) station = name;
        }
        long cost = Sockets.REMOVE_COST;
        for (int stage = Perks.FIRST_STAGE; stage <= 5; stage++) cost = Math.max(cost, Perks.rechooseCost(stage));
        String coins = Coins.format(cost, lang);
        List<String> refusals = new ArrayList<>();
        for (String reason : StationEdits.REFUSALS) refusals.add(StationLayout.REFUSAL_PREFIX + reason);
        refusals.add("message.celestialascent.coins_short");
        for (String key : refusals) {
            if (!text.containsKey(key)) problems.add(lang + " has no text for the refusal " + key);
            if (!StationLayout.echoed(key)) problems.add(lang + " the refusal " + key + " is not echoed");
            String line = key.equals("message.celestialascent.coins_short") ? t.get(key, coins, coins) : t.get(key, station, station);
            wraps(problems, lang + " the refusal " + key, StationLayout.keepCoins(line), StationLayout.refusalTextWidth(), StationLayout.REFUSAL_LINES);
        }
        for (String key : text.keySet()) {
            if (StationLayout.echoed(key) && !refusals.contains(key)) problems.add(lang + " " + key + " is echoed, but it is no refusal");
        }
        // an amount's "✦" stays with its number (U+00A0, where the font never breaks): the box's shortfall at 1,000 never
        // starts a line with it (in German it broke as "... dir fehlen 1.000 / ✦. Deine ...")
        String short1000 = StationLayout.keepCoins(t.get("message.celestialascent.coins_short", Coins.format(1_000, lang), Coins.format(1_000, lang)));
        List<String> boxLines = wrapped(short1000, StationLayout.refusalTextWidth());
        if (boxLines.size() != FontWidths.lines(short1000, StationLayout.refusalTextWidth())) problems.add(lang + " the box's wrap and FontWidths disagree");
        for (String l : boxLines) if (l.startsWith("✦")) problems.add(lang + " a line of the shortfall starts with ✦: " + boxLines);
        for (Map.Entry<String, String> e : text.entrySet()) {
            if (e.getKey().startsWith("gui.celestialascent.station.") && e.getValue().endsWith(".")) problems.add(lang + " " + e.getKey() + " ends with a period");
        }
    }

    /**
     * The places of the edit presses (StationLayout.EditPlace): a socket frame's insert and its Remove are one; two frames,
     * two stages' cells, a stage's two cells, the card's two cells and the re-choose button for each candidate are each
     * their own (the upgrade's confirm is no edit: no floor); a re-choose or confirm hit has no place of its own
     * (EditPlace.of refuses it in development). Two free stages pressed {@code t} ms apart with no answer to
     * wait for: the second goes out; so does a re-choice of stage III right after one of stage II. A second re-choice of
     * the same candidate at once is dropped (the screen then keeps the candidate selected: StationScreen clears it only when
     * sendEdit sent the press, a client class no GameTest reaches).
     */
    private static void editPlaces(List<String> problems, long t) {
        double bandX = StationLayout.SOCKET_TEXT_X + StationLayout.REMOVE_W / 2.0;
        double band0 = StationLayout.socketY(0) + StationLayout.REMOVE_Y + StationLayout.REMOVE_H / 2.0;
        StationLayout.EditPlace insert = place(problems, "socket 0's insert", StationLayout.socketsAt(bandX, band0, 0));
        StationLayout.EditPlace remove = place(problems, "socket 0's Remove", StationLayout.socketsAt(bandX, band0, 1));
        if (insert != null && !insert.equals(remove)) problems.add("socket 0's insert and its Remove are two places: " + insert + ", " + remove);
        List<StationLayout.EditPlace> own = new ArrayList<>();
        own.add(insert);
        own.add(place(problems, "socket 1", StationLayout.socketsAt(bandX, StationLayout.socketY(1) + StationLayout.REMOVE_Y + StationLayout.REMOVE_H / 2.0, 2)));
        for (int stage = 2; stage <= 3; stage++) {
            for (PerkOption o : OPTIONS) {
                own.add(place(problems, "cell " + stage + o, StationLayout.perksAt(StationLayout.cellX(o) + StationLayout.CELL_W / 2.0,
                        StationLayout.rowY(stage) + StationLayout.ROW_H / 2.0)));
            }
        }
        int cx = StationLayout.cardX(200);
        double inX = cx + StationLayout.CARD_PAD + StationLayout.cardTextWidth() / 2.0;
        for (int i = 0; i < 2; i++) own.add(place(problems, "the card's cell " + i, StationLayout.cardAt(inX, StationLayout.pickCellY(i) + StationLayout.CARD_CELL_H / 2.0, cx, false)));
        StationLayout.EditPlace rechooseTwo = StationLayout.EditPlace.rechoose(2, PerkOption.A), rechooseThree = StationLayout.EditPlace.rechoose(3, PerkOption.A);
        own.add(rechooseTwo);
        own.add(rechooseThree);
        own.add(StationLayout.EditPlace.rechoose(2, PerkOption.B));
        for (StationLayout.Part part : List.of(StationLayout.Part.RECHOOSE, StationLayout.Part.CONFIRM)) {
            try {
                StationLayout.EditPlace.of(new StationLayout.Hit(part, -1, 0, PerkOption.NONE));
                problems.add("EditPlace.of takes a " + part + " hit, which names no candidate");
            } catch (IllegalArgumentException refused) {
                if (!String.valueOf(refused.getMessage()).contains("EditPlace.rechoose")) problems.add("EditPlace.of's refusal names no way out: " + refused.getMessage());
            }
        }
        if (own.contains(null) || new HashSet<>(own).size() != own.size()) problems.add("two of the edit places are one: " + own);
        StationLayout.EditPlace two = own.get(2), three = own.get(4);
        if (two != null && three != null && !StationLayout.mayEdit(t, t, false, two.equals(three))) {
            problems.add("a free stage III pressed 0 ms after a free stage II, answered, is refused");
        }
        if (!StationLayout.mayEdit(t, t, false, rechooseThree.equals(rechooseTwo))) problems.add("a re-choice of stage III 0 ms after one of stage II, answered, is refused");
        if (StationLayout.mayEdit(t + 10, t, false, StationLayout.EditPlace.rechoose(2, PerkOption.A).equals(rechooseTwo))) {
            problems.add("a second re-choice of the same candidate 10 ms after the first is sent");
        }
    }

    private static @Nullable StationLayout.EditPlace place(List<String> problems, String what, @Nullable StationLayout.Hit hit) {
        if (hit == null) {
            problems.add(what + " answers nothing");
            return null;
        }
        return StationLayout.EditPlace.of(hit);
    }

    private static void hit(List<String> problems, String what, @Nullable StationLayout.Hit hit, StationLayout.Part part, int index, int stage, PerkOption option) {
        if (hit == null || hit.part() != part || hit.index() != index || hit.stage() != stage || hit.option() != option) problems.add(what + " answers " + hit);
    }

    private static void fits(List<String> problems, String what, String s, int room) {
        int w = FontWidths.width(s);
        if (w > room) problems.add(what + ": \"" + s + "\" " + w + " px > " + room);
    }

    /** The lines of {@code s} wrapped at {@code room} pixels as FontWidths.lines counts them (at U+0020 only), for words that fit a line. */
    private static List<String> wrapped(String s, int room) {
        List<String> out = new ArrayList<>();
        String line = null;
        for (String word : s.split(" ", -1)) {
            if (line == null) line = word;
            else if (FontWidths.width(line + " " + word) > room) {
                out.add(line);
                line = word;
            } else {
                line = line + " " + word;
            }
        }
        out.add(line);
        return out;
    }

    private static void wraps(List<String> problems, String what, String s, int room, int lines) {
        int n = FontWidths.lines(s, room);
        if (n > lines) problems.add(what + ": \"" + s + "\" " + n + " lines > " + lines + " at " + room + " px");
    }
}
