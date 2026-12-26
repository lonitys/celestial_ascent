package com.celestialascent.core.station;

import com.celestialascent.economy.Coins;
import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.trial.TrialAltarLayout;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A station screen's places without the client (decisions D.1–D.4; a GameTest checks every text fits, in both languages,
 * for the default font, and that each place answers its own clicks): the three tabs above the 176 x 166 panel; the Perks
 * and Sockets overlays over its machine area (y 16 to 70), the base slot kept where it is; the Evolve tab's card left of
 * the panel (the next stage's pick, or the confirm of an upgrade into the next set: the panel's note corner keeps C1's
 * notes and has no room for more); the refusal box and the lines it echoes; the pace of the edit presses; the small
 * text's scale; where station_tabs.png keeps its sprites (the generator, tools/art/gen_station_tabs.py, draws them at
 * these places: keep both in step); the lines the screen composes, for the screen and the GameTest alike. Coordinates are
 * the panel's (its top-left corner is 0, 0): the tabs' y and the card's x are negative.
 */
public final class StationLayout {
    private StationLayout() {}

    /** The panel: the station GUIs' image. */
    public static final int WIDTH = 176, HEIGHT = 166;
    /** The inventory label's line (StationScreen's inventoryLabelY): the overlays end above it. */
    public static final int INVENTORY_LABEL_Y = 72;
    /** The small text's scale; a line of full text and of small text on the screen. */
    public static final float SMALL = 0.75f;
    public static final int LINE = 9, SMALL_LINE = 8;

    // ---- the tabs, above the panel's top edge

    public static final int TABS = 3;
    private static final List<String> TAB_KEYS = List.of("gui.celestialascent.station.tab.evolve", "gui.celestialascent.station.tab.perks",
            "gui.celestialascent.station.tab.sockets");
    /** Where a tab answers a click: from TAB_X, TAB_W wide, TAB_GAP apart; from TAB_Y (above the panel), TAB_H tall. */
    public static final int TAB_X = 2, TAB_W = 56, TAB_GAP = 2, TAB_Y = -20, TAB_H = 20;
    /**
     * The sprites: an inactive tab at TAB_OFF_Y, TAB_OFF_H tall; the active one at TAB_ON_Y, TAB_ON_H tall (its last four
     * rows lie on the panel's top border, outline, lit trim, gold row and inner shadow, and open it under the tab); each
     * one's label line.
     */
    public static final int TAB_OFF_Y = -17, TAB_OFF_H = 17, TAB_ON_Y = -20, TAB_ON_H = 24, TAB_OFF_TEXT_Y = -12, TAB_ON_TEXT_Y = -14;

    public static String tabKey(int tab) {
        return TAB_KEYS.get(tab);
    }

    public static int tabX(int tab) {
        return TAB_X + tab * (TAB_W + TAB_GAP);
    }

    /** The strip the three tabs take, from TAB_X. */
    public static int tabsWidth() {
        return TABS * TAB_W + (TABS - 1) * TAB_GAP;
    }

    /** A tab's label, full text. */
    public static int tabTextWidth() {
        return TAB_W - 6;
    }

    // ---- station_tabs.png: a row of ART_ROW pixels a station (THEMES order), a gem below them

    private static final List<String> THEMES = List.of("titan_forge", "imperial_forge", "sky_altar", "void_infuser", "ascension_altar");
    public static final int ART_ROW = 24, ART_TAB_OFF_U = 0, ART_TAB_ON_U = 56, ART_FRAME_U = 112, ART_GEM_U = 0, ART_GEM_V = 120;
    /** A socket frame (a slot's frame, as the base slot's on the overlays) and the gem inside it. */
    public static final int FRAME = 18, GEM = 10;
    /**
     * Each station's panel colour (its GUI's darkest, opaque: no slot frame or arrow of the machine area shows through an
     * overlay's text) and edge colour, for the overlays and the card.
     */
    private static final int[] PANEL = {0xFF1B1F3B, 0xFF22163A, 0xFF0C1028, 0xFF120B1C, 0xFF2A221A};
    private static final int[] EDGE = {0xFFA8873A, 0xFFAC8634, 0xFFBC9E58, 0xFF843496, 0xFFE2C46E};

    /** A station's row in station_tabs.png (and its colours): the Titan Forge's for a station it does not know. */
    public static int theme(String stationId) {
        return Math.max(0, THEMES.indexOf(stationId));
    }

    public static int panelColor(int theme) {
        return PANEL[theme];
    }

    public static int edgeColor(int theme) {
        return EDGE[theme];
    }

    // ---- the Perks and Sockets overlays over the machine area; the base slot keeps its place (30, 35)

    public static final int OVERLAY_X = 7, OVERLAY_Y = 16, OVERLAY_W = 162, OVERLAY_H = 55;
    /**
     * Where an overlay's text ends at the latest: 2 px off its inner frame on the right (the outline's column at OVERLAY_X +
     * OVERLAY_W - 1), so no line touches it. Every text's width on the overlays comes from it.
     */
    public static final int TEXT_RIGHT = OVERLAY_X + OVERLAY_W - 1 - 2;
    /** How far right of its place's left edge the screen starts a cell's and a Remove line's text. */
    public static final int CELL_TEXT_DX = 2, REMOVE_TEXT_DX = 2;
    /** The base slot's frame, drawn again over the overlay. */
    public static final int BASE_FRAME_X = 29, BASE_FRAME_Y = 34;
    /** A note in the overlay's place (no piece, a station of another set, no socket open yet): full text, right of the base slot. */
    public static final int NOTE_X = 50, NOTE_Y = 17, NOTE_W = TEXT_RIGHT - NOTE_X, NOTE_LINES = 6;

    /** The four stages' rows: II and III above the base slot, IV and V below it. */
    private static final int[] ROW_Y = {17, 25, 54, 62};
    /** A row's height; its numeral's x; its two cells (small text). */
    public static final int ROW_H = 8, NUMERAL_X = 9, CELL_W = 73, CELL_A_X = 20, CELL_B_X = 95;

    public static int rowY(int stage) {
        return ROW_Y[stage - Perks.FIRST_STAGE];
    }

    public static int cellX(PerkOption o) {
        return o == PerkOption.B ? CELL_B_X : CELL_A_X;
    }

    /** A perk's name in a cell, in small text's unscaled pixels (P9: every name fits 90). */
    public static int cellTextWidth() {
        return (int) ((CELL_W - 4) / SMALL);
    }

    /** A stage's numeral before its cells, unscaled. */
    public static int numeralWidth() {
        return (int) ((CELL_A_X - NUMERAL_X - 1) / SMALL);
    }

    /** The band right of the base slot, between rows III and IV: the re-choose button (full text), else a hint (small, two lines). */
    public static final int MID_X = 50, MID_Y = 35, MID_W = 118, MID_H = 16, MID_LINES = 2;

    public static int midTextWidth() {
        return MID_W - 6;
    }

    /** The hint in the band, in small text's unscaled pixels, ending at TEXT_RIGHT. */
    public static int midSmallWidth() {
        return (int) ((TEXT_RIGHT - MID_X) / SMALL);
    }

    /** The Sockets rows right of the base slot: a frame, then the boss's name (line 1) and the Remove line (line 2, REMOVE_Y down). */
    public static final int SOCKET_FRAME_X = 51, SOCKET_Y = 17, SOCKET_ROW_H = 18, SOCKET_TEXT_X = 72, REMOVE_Y = 10, REMOVE_W = 96, REMOVE_H = 8,
            SOCKET_TEXT_LINES = 2;

    public static int socketY(int frame) {
        return SOCKET_Y + frame * SOCKET_ROW_H;
    }

    /** A socket row's text, in small text's unscaled pixels, ending at TEXT_RIGHT. */
    public static int socketTextWidth() {
        return (int) ((TEXT_RIGHT - SOCKET_TEXT_X) / SMALL);
    }

    public static int removeTextWidth() {
        return (int) ((REMOVE_W - 4) / SMALL);
    }

    /** The stage that opens socket frame {@code frame} (Sockets.open: III the first, IV the second, V the third). */
    public static int opensAt(int frame) {
        for (int s = 1; s <= Stages.MAX_STAGE; s++) if (Sockets.open(s) > frame) return s;
        return Stages.MAX_STAGE + 1;
    }

    // ---- the Evolve tab's card, left of the panel

    public static final int CARD_W = 104, CARD_GAP = 4, CARD_Y = 16, CARD_PAD = 4, CARD_CELL_H = 12, CARD_BUTTON_H = 14, CARD_NOTE_LINES = 4,
            CARD_CONFIRM_LINES = 8;

    /** The card's x: left of the panel when the screen has the room ({@code leftPos} the panel's), else at the screen's left edge. */
    public static int cardX(int leftPos) {
        return leftPos >= CARD_W + CARD_GAP ? -(CARD_W + CARD_GAP) : -leftPos;
    }

    /** The card's text, full. */
    public static int cardTextWidth() {
        return CARD_W - 2 * CARD_PAD;
    }

    /** A perk's name or a button's label in one of the card's cells. */
    public static int cardCellTextWidth() {
        return cardTextWidth() - 6;
    }

    public static int cardHeadingY() {
        return CARD_Y + CARD_PAD;
    }

    /** The pick card's cell of option A (0) or B (1). */
    public static int pickCellY(int i) {
        return cardHeadingY() + LINE + 2 + i * (CARD_CELL_H + 2);
    }

    public static int pickNoteY() {
        return pickCellY(2);
    }

    public static int confirmNoteY() {
        return cardHeadingY() + LINE + 2;
    }

    public static int confirmButtonY() {
        return confirmNoteY() + CARD_CONFIRM_LINES * LINE + 2;
    }

    public static int cardHeight(boolean confirm) {
        return (confirm ? confirmButtonY() + CARD_BUTTON_H : pickNoteY() + CARD_NOTE_LINES * LINE) + CARD_PAD - CARD_Y;
    }

    // ---- the refusal box: a refused press's line, echoed on the screen (the action bar lies under the screen's dimming)

    /**
     * The box's padding, its most lines, its gap to the panel, the tabs or the screen's edge, its inset over the inventory,
     * how long it shows and how long it fades at the end (ticks), and its frame's colour.
     */
    public static final int REFUSAL_PAD = 4, REFUSAL_LINES = 4, REFUSAL_GAP = 2, REFUSAL_INSET = 4, REFUSAL_TICKS = 80, REFUSAL_FADE = 10,
            REFUSAL_FRAME = 0xFFB03030;

    /** Where the box goes: below the panel, above its tabs, or inside it over the player's inventory. */
    public enum RefusalPlace { BELOW, ABOVE, INSIDE }

    /** The box: its place, its top in the panel's coordinates and its height. It is the panel's width, at the panel's x. */
    public record RefusalBox(RefusalPlace place, int y, int height) {
        public boolean contains(double x, double py) {
            return in(x, py, 0, y, WIDTH, height);
        }
    }

    /** A refusal's line in the box, full text. */
    public static int refusalTextWidth() {
        return WIDTH - 2 * REFUSAL_PAD;
    }

    public static int refusalHeight(int lines) {
        return 2 * REFUSAL_PAD + lines * LINE - 1;
    }

    /**
     * Where a box of {@code lines} lines (1 to REFUSAL_LINES) goes for a panel {@code panelHeight} tall at {@code panelTop}
     * (the screen's y) on a screen {@code screenHeight} tall: below the panel when it ends REFUSAL_GAP above the screen's
     * bottom, else above the tabs when it starts REFUSAL_GAP below the screen's top, else inside the panel over the
     * player's inventory, REFUSAL_INSET above the panel's bottom. A centred panel has less room above its tabs than below
     * itself, so the second place serves a panel set below the screen's middle.
     */
    public static RefusalBox refusalBox(int panelTop, int panelHeight, int screenHeight, int lines) {
        int h = refusalHeight(Math.max(1, Math.min(REFUSAL_LINES, lines)));
        int below = panelHeight + REFUSAL_GAP;
        if (panelTop + below + h <= screenHeight - REFUSAL_GAP) return new RefusalBox(RefusalPlace.BELOW, below, h);
        int above = TAB_Y - REFUSAL_GAP - h;
        if (panelTop + above >= REFUSAL_GAP) return new RefusalBox(RefusalPlace.ABOVE, above, h);
        return new RefusalBox(RefusalPlace.INSIDE, panelHeight - REFUSAL_INSET - h, h);
    }

    /**
     * How long a refusal must have shown for the screen to let it go with it: a younger one goes to the action bar when the
     * screen closes (ticks), so a refusal that came just before (the player stepped away, the station broke) is still read.
     */
    public static final int REFUSAL_YOUNG = 20;

    /** The translation keys of a station's refusals: this prefix and one of StationEdits.REFUSALS. */
    public static final String REFUSAL_PREFIX = "message.celestialascent.station.";

    /**
     * Whether the screen echoes an action-bar line with this translation key: a station's refusal (one of
     * StationEdits.REFUSALS), or the cost a station press could not take (Coins.shortfallMessage). Any other line under
     * the station's prefix (the splitters given back after an upgrade) is no refusal.
     */
    public static boolean echoed(String key) {
        if (key.equals("message.celestialascent.coins_short")) return true;
        return key.startsWith(REFUSAL_PREFIX) && StationEdits.REFUSALS.contains(key.substring(REFUSAL_PREFIX.length()));
    }

    // ---- an edit press, once at a time

    /**
     * The shortest time between two edit presses on one place (milliseconds; Windows' default double-click time, longer
     * than vanilla's 250): a double click there sends its first press alone, whether or not the server's answer came in
     * between.
     */
    public static final long EDIT_GAP_MS = 500;
    /** {@link #mayEdit}'s last edit before the screen's first. */
    public static final long NO_EDIT = Long.MIN_VALUE;

    /**
     * Whether the screen sends an edit press at {@code nowMs}: none waits for the server's answer
     * ({@code waitingForAnswer}: the piece the last press went out for is still in the slot unchanged), and a press on the
     * place of the last edit ({@code samePlace}, an {@link EditPlace}) comes at least {@link #EDIT_GAP_MS} after it
     * ({@code lastEditMs}, or {@link #NO_EDIT}). So a double click on Remove pays once at any latency: the answer may come
     * before the second click (a singleplayer or LAN world answers within a frame or two), and that click's id then names
     * a valid splitter. A press on another place (the next free stage, the next socket) waits for the answer alone.
     */
    public static boolean mayEdit(long nowMs, long lastEditMs, boolean waitingForAnswer, boolean samePlace) {
        if (waitingForAnswer) return false;
        return !samePlace || lastEditMs == NO_EDIT || nowMs - lastEditMs >= EDIT_GAP_MS;
    }

    /**
     * The place of an edit press, for {@link #mayEdit}'s time floor: a socket frame (its insert and its Remove are one
     * place, as a double click there inserts and then finds the Remove line under the mouse), a perk cell (its stage and
     * option), the card's pick cell, the re-choose button for one candidate ({@link #rechoose}: re-choosing stage II and
     * then stage III are two places). The upgrade's confirm is no edit and has no floor: a second confirm stamps the same
     * confirmer again.
     */
    public record EditPlace(Part part, int index, int stage, PerkOption option) {
        /**
         * The place a hit names: a socket row's two parts as one, any other edit part as it is. Never for the re-choose
         * button, whose place names the candidate it re-chooses ({@link #rechoose}: a hit knows no candidate, so every
         * re-choice would be one place), nor for the upgrade's confirm (no edit, no place): such a hit throws in development
         * and is kept as it is in production.
         */
        public static EditPlace of(Hit hit) {
            if ((hit.part() == Part.RECHOOSE || hit.part() == Part.CONFIRM) && !FMLEnvironment.production) {
                throw new IllegalArgumentException("EditPlace.of(" + hit.part() + "): the re-choose button's place is "
                        + "EditPlace.rechoose(stage, option); the confirm has no place");
            }
            return switch (hit.part()) {
                case SOCKET, REMOVE -> new EditPlace(Part.SOCKET, hit.index(), 0, PerkOption.NONE);
                default -> new EditPlace(hit.part(), hit.index(), hit.stage(), hit.option());
            };
        }

        /** The re-choose button's place for the candidate it re-chooses: that stage's option. */
        public static EditPlace rechoose(int stage, PerkOption option) {
            return new EditPlace(Part.RECHOOSE, -1, stage, option);
        }
    }

    // ---- what a click hits

    public enum Part { TAB, CELL, RECHOOSE, SOCKET, REMOVE, PICK, CONFIRM }

    /** A place hit: its part, a tab's or frame's or card cell's index (-1 for none), a cell's stage (0 for none) and option. */
    public record Hit(Part part, int index, int stage, PerkOption option) {}

    /** A stage's two options in their order on the screen: A left (or above, on the card), B right. */
    public static final List<PerkOption> OPTIONS = List.of(PerkOption.A, PerkOption.B);

    private static boolean in(double x, double y, int rx, int ry, int rw, int rh) {
        return x >= rx && x < rx + rw && y >= ry && y < ry + rh;
    }

    public static @Nullable Hit tabAt(double x, double y) {
        for (int t = 0; t < TABS; t++) if (in(x, y, tabX(t), TAB_Y, TAB_W, TAB_H)) return new Hit(Part.TAB, t, 0, PerkOption.NONE);
        return null;
    }

    public static @Nullable Hit perksAt(double x, double y) {
        if (in(x, y, MID_X, MID_Y, MID_W, MID_H)) return new Hit(Part.RECHOOSE, -1, 0, PerkOption.NONE);
        for (int stage = Perks.FIRST_STAGE; stage <= Stages.MAX_STAGE; stage++) {
            for (PerkOption o : OPTIONS) if (in(x, y, cellX(o), rowY(stage), CELL_W, ROW_H)) return new Hit(Part.CELL, -1, stage, o);
        }
        return null;
    }

    /**
     * A socket row's place: a filled frame's Remove line ({@code filled}: how many sockets the piece has filled), else the
     * row. An empty frame's second text line lies where a filled one's Remove does: it answers as its row, so a Remove is
     * answered only where one is drawn. A double click there with a splitter (the insert, then the new splitter's Remove
     * under the mouse once the answer came) is held off by {@link #mayEdit}'s time floor: both presses are one
     * {@link EditPlace}.
     */
    public static @Nullable Hit socketsAt(double x, double y, int filled) {
        for (int f = 0; f < Sockets.MAX; f++) {
            int sy = socketY(f);
            if (f < filled && in(x, y, SOCKET_TEXT_X, sy + REMOVE_Y, REMOVE_W, REMOVE_H)) return new Hit(Part.REMOVE, f, 0, PerkOption.NONE);
            if (in(x, y, SOCKET_FRAME_X, sy, OVERLAY_X + OVERLAY_W - SOCKET_FRAME_X, SOCKET_ROW_H)) return new Hit(Part.SOCKET, f, 0, PerkOption.NONE);
        }
        return null;
    }

    /** The pick card's two cells, or the confirm card's button. */
    public static @Nullable Hit cardAt(double x, double y, int cardX, boolean confirm) {
        int cx = cardX + CARD_PAD, w = cardTextWidth();
        if (confirm) return in(x, y, cx, confirmButtonY(), w, CARD_BUTTON_H) ? new Hit(Part.CONFIRM, -1, 0, PerkOption.NONE) : null;
        for (int i = 0; i < 2; i++) if (in(x, y, cx, pickCellY(i), w, CARD_CELL_H)) return new Hit(Part.PICK, i, 0, OPTIONS.get(i));
        return null;
    }

    public static boolean inCard(double x, double y, int cardX, boolean confirm) {
        return in(x, y, cardX, CARD_Y, CARD_W, cardHeight(confirm));
    }

    /** The strip the tabs stand in, their gaps too: inside the screen, as JEI's extra area has it. */
    public static boolean inTabStrip(double x, double y) {
        return in(x, y, TAB_X, TAB_Y, tabsWidth(), TAB_H);
    }

    // ---- the lines the screen composes (TrialAltarLayout.Texts: I18n.get on the client, the language file in a GameTest)

    /** "Stage III perk". */
    public static String pickHeading(TrialAltarLayout.Texts t, int stage) {
        return t.get("gui.celestialascent.station.pick", Numerals.roman(stage));
    }

    /** "Re-choose: 5,000 ✦", the cost grouped for {@code language}. */
    public static String rechooseLabel(TrialAltarLayout.Texts t, String language, int stage) {
        return t.get("gui.celestialascent.station.rechoose", Coins.format(Perks.rechooseCost(stage), language));
    }

    /**
     * {@code text} with every coin amount's "✦" bound to its number: the space Coins.format puts before it becomes U+00A0,
     * as the font breaks a wrapped line only at U+0020, so no line starts with "✦" ("Kostet 1.000 ✦: ..." on two lines).
     */
    public static String keepCoins(String text) {
        return text.replace(" ✦", "\u00A0✦");
    }

    /** "Remove: 10,000 ✦". */
    public static String removeLabel(TrialAltarLayout.Texts t, String language) {
        return t.get("gui.celestialascent.station.remove", Coins.format(Sockets.REMOVE_COST, language));
    }

    /** "Opens at stage IV": a socket frame the piece's stage has not opened. */
    public static String lockedLine(TrialAltarLayout.Texts t, int frame) {
        return t.get("gui.celestialascent.station.socket_locked", Numerals.roman(opensAt(frame)));
    }

    /** The note at a station of another set, naming the piece's own ({@code homeStationId}, a StationType's id). */
    public static String editHere(TrialAltarLayout.Texts t, String homeStationId) {
        return t.get("gui.celestialascent.station.edit_here", t.get("container.celestialascent." + homeStationId));
    }
}
