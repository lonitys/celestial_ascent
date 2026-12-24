package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.economy.Coins;

import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The Trial Altar's screen without the client (a GameTest checks every text fits, in both languages, for the default
 * font): the rushes as 2 x 2 buttons, the tier selector across the screen, the cost and rewards on the left and the best
 * times on the right in small text, a line when a run is going at this altar, Start at the bottom. The GUI texture
 * (tools/art/gen_trial.py, trial_altar_gui) frames these places: keep both in step. The cost, first-win, each-win and
 * best-time lines are composed here too ({@link #costLine} and the others), for the screen and the GameTest alike, and a
 * line too long for its place ends with {@link #ELLIPSIS} ({@link #fit}).
 */
public final class TrialAltarLayout {
    private TrialAltarLayout() {}

    public static final int WIDTH = 252, HEIGHT = 200;
    /** The rush buttons: two rows of two. */
    public static final int RUSH_X = 8, RUSH_Y = 18, RUSH_W = 116, RUSH_H = 20, RUSH_GAP = 4;
    /** The tier selector: two arrow buttons and the tier between them. */
    public static final int TIER_X = 8, TIER_Y = 66, TIER_W = 236, ARROW_W = 14, ARROW_H = 14;
    /** The two text columns (small text), each in its own inset of the texture; the last pixel row inside them. */
    public static final int TEXT_Y = 88, LEFT_X = 8, RIGHT_X = 128, COLUMN_W = 116, COLUMN_BOTTOM = 160;
    /** The small text's scale and one small line on the screen. */
    public static final float SMALL = 0.75f;
    public static final int SMALL_LINE = 7;
    /**
     * Lines the cost, the first win's rewards (German: four), each win's rewards, the Trial-is-off line and a locked rush's
     * condition (shown in the cost's place) may take.
     */
    public static final int COST_LINES = 2, FIRST_LINES = 4, EACH_LINES = 2, OFF_LINES = 3, CONDITION_LINES = 3;
    /** The Start button. */
    public static final int START_X = 8, START_Y = 174, START_W = 236, START_H = 20;

    public static int rushX(Rush r) {
        return RUSH_X + (r.ordinal() % 2) * (RUSH_W + RUSH_GAP);
    }

    public static int rushY(Rush r) {
        return RUSH_Y + (r.ordinal() / 2) * (RUSH_H + RUSH_GAP);
    }

    /** A rush's name on its button. */
    public static int rushTextWidth() {
        return RUSH_W - 8;
    }

    /** The tier between the arrows. */
    public static int tierTextWidth() {
        return TIER_W - 2 * ARROW_W - 8;
    }

    /** A column's width in small text's unscaled pixels. */
    public static int smallTextWidth() {
        return (int) (COLUMN_W / SMALL);
    }

    /** The whole screen's width inside its margins in small text's unscaled pixels (the running line, under both columns). */
    public static int wideTextWidth() {
        return (int) ((WIDTH - 2 * LEFT_X) / SMALL);
    }

    /** Where the first win's rewards start, under the cost; and each win's, under them. */
    public static int firstY() {
        return TEXT_Y + (COST_LINES + 1) * SMALL_LINE;
    }

    public static int eachY() {
        return firstY() + (FIRST_LINES + 1) * SMALL_LINE;
    }

    /** The best times' heading (i = -1) and its lines (i = 0 to 4) in the right column. */
    public static int bestY(int i) {
        return TEXT_Y + (i + 1) * (SMALL_LINE + 1);
    }

    /** The line saying a run is going at this altar: between the columns' insets and Start, across the screen. */
    public static int runningY() {
        return START_Y - SMALL_LINE - 2;
    }

    /** The last pixel row of {@code lines} small lines from {@code y}. */
    public static int bottom(int y, int lines) {
        return y + lines * SMALL_LINE - 1;
    }

    /** The mark at the end of a text cut to fit its place. */
    public static final String ELLIPSIS = "…";

    /**
     * A language's texts as the game fills them in: {@code key}'s text with {@code args} put in by String.format (on the
     * client I18n.get, in a GameTest the language file read as JSON).
     */
    @FunctionalInterface
    public interface Texts {
        String get(String key, Object... args);
    }

    /** The cost: "Cost: 10 Ascension Seals, 3 splitters of each boss" ({@link Rush}'s; the seals alone while a summon costs no splitters). */
    public static String costLine(Texts t, Rush rush, AscensionTier tier) {
        String cost = t.get("trial.celestialascent.cost.seals", rush.seals());
        int each = rush.splittersPerBoss(tier);
        if (each > 0) cost += ", " + splitters(t, each);
        return t.get("trial.celestialascent.menu.cost", cost);
    }

    /** The first win's rewards: "First win at this tier: Stars Rush Trophy, Trial Star". */
    public static String firstLine(Texts t, Rush rush) {
        return t.get("trial.celestialascent.menu.first", t.get("trial.celestialascent.rush." + rush.key() + ".trophy"),
                t.get("item.celestialascent.trial_star"));
    }

    /**
     * Each win's rewards: "Each win: 3 splitters of each boss, 585,000 ✦" (tier I: the coins alone; {@link Rush#splitterReward}),
     * the coins grouped for {@code language} (Coins.format).
     */
    public static String eachLine(Texts t, String language, Rush rush, AscensionTier tier, long coins) {
        int each = rush.splitterReward(tier);
        return t.get("trial.celestialascent.menu.each", (each > 0 ? splitters(t, each) + ", " : "") + Coins.format(coins, language));
    }

    /** "1 splitter of each boss", "3 splitters of each boss". */
    private static String splitters(Texts t, int n) {
        return n == 1 ? t.get("trial.celestialascent.menu.each_splitter") : t.get("trial.celestialascent.menu.each_splitters", n);
    }

    /**
     * A best time's line, "1. 12:34.5  Ann, Bo", fitted to {@code room} pixels: should the winners' names not fit (a tie
     * of long names), they are {@link #cut} to what does and end with "…"; the rank and the time stay whole.
     * {@code width} is the font's width of a text.
     */
    public static String bestLine(Texts t, int rank, String time, List<String> names, int room, ToIntFunction<String> width) {
        String all = String.join(", ", names), line = t.get("trial.celestialascent.menu.best_line", rank, time, all);
        if (width.applyAsInt(line) <= room) return line;
        int forNames = room - width.applyAsInt(t.get("trial.celestialascent.menu.best_line", rank, time, ""));
        return t.get("trial.celestialascent.menu.best_line", rank, time, cut(all, forNames, width));
    }

    /** {@code text} whole if it fits {@code room} pixels, else {@link #cut} to it. */
    public static String fit(String text, int room, ToIntFunction<String> width) {
        return width.applyAsInt(text) <= room ? text : cut(text, room, width);
    }

    /**
     * The longest start of {@code text} that fits {@code room} pixels with "…" after it, without the spaces and commas
     * it would end in ("Kai, Lena…"): for a text that goes on past what is shown. A character's width is added up one by
     * one, which is never less than the font's width of them together.
     */
    public static String cut(String text, int room, ToIntFunction<String> width) {
        int left = room - width.applyAsInt(ELLIPSIS), end = 0;
        for (int i = 0; i < text.length(); i = end) {
            int next = text.offsetByCodePoints(i, 1);
            left -= width.applyAsInt(text.substring(i, next));
            if (left < 0) break;
            end = next;
        }
        while (end > 0 && (text.charAt(end - 1) == ' ' || text.charAt(end - 1) == ',')) end--;
        return text.substring(0, end) + ELLIPSIS;
    }
}
