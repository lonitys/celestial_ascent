package com.celestialascent.compat.jei;

import com.celestialascent.boss.ascension.AscensionTier;

import java.util.ArrayList;
import java.util.List;

/**
 * The JEI Ascension page's layout, without the client or JEI (GuideTests checks every page fits in both languages): the
 * costs on the left and the rewards on the right in two rows of slots, between them the tier's name over JEI's recipe arrow;
 * below the slots, in small text over the full width, its health and damage on one line, then what the tier adds.
 * The page fit is measured for the default font; a resource pack's font or Force Unicode may differ.
 */
public final class AscensionLayout {
    private AscensionLayout() {}

    /** The pages: tiers II to V. */
    public static final List<AscensionTier> TIERS = List.of(AscensionTier.II, AscensionTier.III, AscensionTier.IV, AscensionTier.V);

    /**
     * The page's size: the longest German tier name between the slots (111 of 118 pixels), German health and damage on one
     * line, and below them tier V's three reinforcements in German (they end at 113.5).
     */
    public static final int WIDTH = 170, HEIGHT = 115;
    /** The slots (an item's top left corner; its background reaches one pixel further out): costs left, rewards right. */
    public static final int LEFT_X = 4, RIGHT_X = WIDTH - 22, ROW0 = 4, ROW1 = 24;
    /** Below the slots' bottom row (its background included). */
    public static final int SLOTS_BOTTOM = ROW1 + 18;
    /** The middle column between the slots: the tier's name at full size, level with the top row. */
    public static final int MIDDLE_X0 = LEFT_X + 22, MIDDLE_X1 = RIGHT_X - 4, TITLE_Y = ROW0 + 4;
    /** JEI's recipe arrow (24 by 17) from the costs to the rewards, level with the bottom row. */
    public static final int ARROW_X = (WIDTH - 24) / 2, ARROW_Y = ROW1;
    /** Scale of the small text, and where it starts. */
    public static final float SMALL = 0.75f;
    public static final int TEXT_X = 4, TEXT_TOP = SLOTS_BOTTOM + 4;
    /** The font's line height, and the gap before each reinforcement (both in unscaled pixels). */
    public static final int LINE = 9, GAP = 3;

    /** The middle column's width (the tier's name must fit in it). */
    public static int middleWidth() {
        return MIDDLE_X1 - MIDDLE_X0;
    }

    /** The width the small text wraps at, in unscaled font pixels. */
    public static int textWrap() {
        return (int) ((WIDTH - 2 * TEXT_X) / SMALL);
    }

    /** Where the small text ends (pixels from the page's top) with that many lines of health and damage and of each reinforcement. */
    public static float textBottom(int statsLines, List<Integer> addsLines) {
        int sum = statsLines;
        for (int n : addsLines) sum += n;
        return TEXT_TOP + (sum * LINE + addsLines.size() * GAP) * SMALL;
    }

    /** Whether (x, y), in page pixels, is over the health and damage line(s): the hover area of its "default values" tooltip. */
    public static boolean overStats(double x, double y, int statsLines) {
        return x >= TEXT_X && x < WIDTH - TEXT_X && y >= TEXT_TOP && y < TEXT_TOP + statsLines * LINE * SMALL;
    }

    /** What a tier adds, as lang keys: its own reinforcement and every one the tiers below it add (they are kept). */
    public static List<String> addsKeys(AscensionTier t) {
        List<String> out = new ArrayList<>();
        if (t.earlierMoves()) out.add("jei.celestialascent.ascension.moves");
        if (t.moreAdds()) out.add("jei.celestialascent.ascension.adds"); // more adds and longer hazards come together at IV
        if (t.rage()) out.add("jei.celestialascent.ascension.rage");
        return out;
    }
}
