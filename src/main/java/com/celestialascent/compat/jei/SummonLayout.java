package com.celestialascent.compat.jei;

/**
 * The JEI summon page's text layout, without the client or JEI (GuideTests checks the longest page fits): the boss's
 * name under its box, then "where to go" and the fight lines (minions, exhaustion) in small text over the full width.
 */
public final class SummonLayout {
    private SummonLayout() {}

    /** The page's size: room for the longest page (five lines of where to go in German, a minion line, two of exhaustion). */
    public static final int WIDTH = 150, HEIGHT = 136;
    /** The boss stands in this box (feet on its bottom edge). */
    public static final int BOX_X0 = 24, BOX_X1 = 108, BOX_Y0 = 2, BOX_Y1 = 62;
    /** Scale of the small text, and where it starts (below the name). */
    public static final float SMALL = 0.75f;
    public static final int TEXT_TOP = BOX_Y1 + 14;
    /** The font's line height, and the gap between where to go and the fight lines (both in unscaled pixels). */
    public static final int LINE = 9, GAP = 4;

    /** The width the small text wraps at, in unscaled font pixels. */
    public static int wrapWidth() {
        return (int) (WIDTH / SMALL);
    }

    /** Where the small text ends on the page (pixels from its top) with that many lines of each part. */
    public static float textBottom(int whereLines, int fightLines) {
        return TEXT_TOP + (whereLines * LINE + GAP + fightLines * LINE) * SMALL;
    }
}
