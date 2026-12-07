package com.celestialascent.trial;

/**
 * The Trial Altar's screen without the client (a GameTest checks every text fits, in both languages, for the default
 * font): the rushes as 2 x 2 buttons, the tier selector across the screen, the cost and rewards on the left and the best
 * times on the right in small text, a line when a run is going at this altar, Start at the bottom. The GUI texture
 * (tools/art/gen_trial.py, trial_altar_gui) frames these places: keep both in step.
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
}
