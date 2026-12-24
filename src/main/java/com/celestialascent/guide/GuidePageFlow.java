package com.celestialascent.guide;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How a codex chapter flows onto fixed-height pages, without the client: which piece (the title, a heading, a line of a
 * paragraph or a tip card, an item row, a recipe) stands on which page at which height. The codex screen measures the
 * text with its font ({@link Measure}) and draws the pieces; GuideTests checks the rules with made-up measures.
 *
 * <p>The rules:
 * <ul>
 *   <li>Gaps vanish at the top of a page.</li>
 *   <li>A heading never ends a page: it keeps on its page as much of what follows as would move on as one piece (a
 *       short paragraph or two lines of a long one, a whole tip card, an item row, a recipe). A heading followed by a
 *       heading keeps the second one and what that one keeps.</li>
 *   <li>A tip card stays on one page whenever it fits on one. Right under a heading it stays whole only if heading and
 *       card fit on one page together; a taller card splits under the heading, which keeps the card's top and two of
 *       its lines (a card moved away whole would leave its heading alone).</li>
 *   <li>A short paragraph (up to 4 lines) moves whole; a long one splits but leaves at least two lines behind.</li>
 *   <li>Item rows (at most six icons, balanced: seven become 4 + 3) stay together when they fit.</li>
 * </ul>
 */
public final class GuidePageFlow {
    private GuidePageFlow() {}

    /** Heights in pixels: a line of text, a tip card's top and bottom pad, an item row, a crafting grid, a station row. */
    public static final int LINE = 10, TIP_TOP = 3, TIP_BOTTOM = 4, ITEM_ROW = 20, CRAFT = 56, STATION = 40;

    /** The text sizes of a chapter, as the screen's font lays them out. */
    public interface Measure {
        /** Lines of the chapter's title. */
        int titleLines();

        /** Lines of a heading. */
        int headingLines(GuideBook.Heading h);

        /** Lines of a text: a tip at the card's inner width, a paragraph at the page's width. */
        int textLines(GuideBook.Text t);
    }

    /** What a piece is. */
    public enum Kind { TITLE, HEADING, LINE, TIP_TOP, TIP_LINE, TIP_BOTTOM, ITEM_ROW, CRAFT, STATION }

    /**
     * One piece on a page: its kind, the element it comes from (its index in the chapter; -1 for the title), which line
     * or item row of it ({@code part}), its page, its height from the page's top and its own height.
     */
    public record Piece(Kind kind, int element, int part, int page, int y, int height) {}

    /** A chapter laid out: its pieces in order, its number of pages, and the page of each anchor. */
    public record Flow(List<Piece> pieces, int pages, Map<String, Integer> anchors) {}

    public static int titleHeight(int lines) {
        return lines * LINE + 10;
    }

    public static int headingHeight(int lines) {
        return lines * LINE + 3;
    }

    /** A tip card with {@code lines} lines: its pads and its lines. */
    public static int tipCard(int lines) {
        return TIP_TOP + lines * LINE + TIP_BOTTOM;
    }

    /** Item rows for {@code n} items (at most six to a row). */
    public static int itemRows(int n) {
        return (n + 5) / 6;
    }

    /** Items per row for {@code n} items, the rows balanced. */
    public static int itemsPerRow(int n) {
        int rows = itemRows(n);
        return rows == 0 ? 0 : (n + rows - 1) / rows;
    }

    /** Lays a chapter's elements out on pages of {@code pageH} pixels. */
    public static Flow flow(List<GuideBook.Element> elements, Measure m, int pageH) {
        Pager p = new Pager(pageH);
        p.add(Kind.TITLE, -1, 0, titleHeight(m.titleLines()), 0);
        p.gap(4);
        for (int i = 0; i < elements.size(); i++) {
            switch (elements.get(i)) {
                case GuideBook.Heading h -> {
                    int height = headingHeight(m.headingLines(h));
                    p.gap(4);
                    p.add(Kind.HEADING, i, 0, height, 2 + lead(elements, i + 1, height, m, pageH));
                    p.gap(2);
                }
                case GuideBook.Text t -> {
                    int lines = m.textLines(t);
                    if (t.tip()) {
                        boolean underHeading = p.afterHeading;
                        p.gap(2);
                        // Whole onto the next page if it fits on one, unless that would leave its heading alone (the
                        // heading kept room for the whole card if both fit on a page, else for its top two lines).
                        if (!underHeading) p.ensure(Math.min(pageH, tipCard(lines)));
                        p.add(Kind.TIP_TOP, i, 0, TIP_TOP, LINE);
                        for (int k = 0; k < lines; k++) p.add(Kind.TIP_LINE, i, k, LINE, 0);
                        p.add(Kind.TIP_BOTTOM, i, 0, TIP_BOTTOM, 0);
                        p.gap(5);
                    } else {
                        int need = lines * LINE;
                        if (need > p.room() && (lines <= 4 || p.room() < 2 * LINE)) p.ensure(need);
                        for (int k = 0; k < lines; k++) p.add(Kind.LINE, i, k, LINE, 0);
                        p.gap(4);
                    }
                }
                case GuideBook.Items it -> {
                    int rows = itemRows(it.stacks().size());
                    p.ensure(rows * ITEM_ROW);
                    for (int r = 0; r < rows; r++) p.add(Kind.ITEM_ROW, i, r, ITEM_ROW, 0);
                    p.gap(4);
                }
                case GuideBook.Crafting cr -> {
                    p.add(Kind.CRAFT, i, 0, CRAFT, 0);
                    p.gap(5);
                }
                case GuideBook.Station st -> {
                    p.add(Kind.STATION, i, 0, STATION, 0);
                    p.gap(5);
                }
                case GuideBook.Anchor a -> p.pendingAnchors.add(a.id());
            }
        }
        return new Flow(List.copyOf(p.pieces), p.page + 1, Map.copyOf(p.anchors));
    }

    /**
     * How much of what follows a heading of {@code headingH} pixels (from element {@code from}, after any anchors) must
     * share a page with it, measured from just below the heading: what {@link #flow} moves to the next page as one piece
     * if it does not fit.
     */
    private static int lead(List<GuideBook.Element> elements, int from, int headingH, Measure m, int pageH) {
        for (int i = from; i < elements.size(); i++) {
            switch (elements.get(i)) {
                case GuideBook.Anchor a -> {
                    continue;
                }
                case GuideBook.Text t -> {
                    int lines = m.textLines(t);
                    if (t.tip()) {
                        int card = tipCard(lines);
                        // The gap after the heading (2, added by the caller), the card's gap (2) and the card: whole if it
                        // fits on a page with the heading, else its top and two lines.
                        return headingH + 2 + 2 + card <= pageH ? 2 + card : 2 + TIP_TOP + 2 * LINE;
                    }
                    return lines <= 4 ? lines * LINE : 2 * LINE;
                }
                case GuideBook.Items it -> {
                    return itemRows(it.stacks().size()) * ITEM_ROW;
                }
                case GuideBook.Crafting cr -> {
                    return CRAFT;
                }
                case GuideBook.Station st -> {
                    return STATION;
                }
                case GuideBook.Heading h -> {
                    // The next heading's gap, the heading, its gap and what it keeps itself.
                    int next = headingHeight(m.headingLines(h));
                    return 4 + next + 2 + lead(elements, i + 1, next, m, pageH);
                }
            }
        }
        return 0;
    }

    /** Flows pieces onto pages. Gaps vanish at the top of a page. */
    private static final class Pager {
        final int pageH;
        final List<Piece> pieces = new ArrayList<>();
        final Map<String, Integer> anchors = new HashMap<>();
        final List<String> pendingAnchors = new ArrayList<>();
        int page, y;
        /** The last piece placed was a heading (anchors and gaps after it do not count). */
        boolean afterHeading;

        Pager(int pageH) {
            this.pageH = pageH;
        }

        void gap(int h) {
            if (y > 0) y += h;
        }

        /** Starts a new page unless {@code h} more pixels fit on this one. */
        void ensure(int h) {
            if (y > 0 && y + h > pageH) {
                page++;
                y = 0;
            }
        }

        int room() {
            return pageH - y;
        }

        /** Adds a piece, also requiring {@code keep} pixels after it on the same page (headings). */
        void add(Kind kind, int element, int part, int height, int keep) {
            if (y > 0 && y + height + keep > pageH) {
                page++;
                y = 0;
            }
            for (String a : pendingAnchors) anchors.put(a, page);
            pendingAnchors.clear();
            pieces.add(new Piece(kind, element, part, page, y, height));
            y += height;
            afterHeading = kind == Kind.HEADING;
        }
    }
}
