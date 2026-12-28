package com.celestialascent.compat.jei;

import com.celestialascent.evolution.socket.PowerId;

import java.util.List;

/**
 * The JEI Sockets page's layout, without the client or JEI (BuildJeiTests checks every page fits in both languages): the
 * boss's splitter top left, its stone and its name beside it; below, in small text over the full width, its armour power,
 * its weapon power (and what that is on a bow or crossbow, where it is something else) and a note on sockets, a little apart.
 * The fit is measured for the default font; a resource pack's font or Force Unicode may differ.
 */
public final class SocketsLayout {
    private SocketsLayout() {}

    /** The pages: each ladder boss's armour power (its weapon power is {@link PowerId#other}), in BossReference.BOSSES order. */
    public static final List<PowerId> PAGES = PowerId.of(PowerId.Side.ARMOR);

    /**
     * The page's size: the widest German name ("Erster Aufgestiegener", 115 of 129 pixels beside the slot) and the longest
     * German page (5 lines of its two powers, 2 of the note) ending at 77.75.
     */
    public static final int WIDTH = 170, HEIGHT = 80;
    /** The splitter's slot (an item's top left corner; its background reaches one pixel further out). */
    public static final int SLOT_X = 4, SLOT_Y = 4;
    /** The stone and, a space after it, the boss's name at full size, level with the slot's middle. */
    public static final int STONE_X = 26, NAME_X = 37, NAME_Y = 9;
    /** Scale of the small text, and where it starts: below the slot. */
    public static final float SMALL = 0.75f;
    public static final int TEXT_X = 4, TEXT_TOP = SLOT_Y + 18 + 4;
    /** The font's line height, and the gap between two blocks of small text (both in unscaled pixels). */
    public static final int LINE = 9, GAP = 3;
    /** The two powers' lines (the tooltip's own keys, one argument: the power's line) and the note. */
    public static final String ARMOR_KEY = "tooltip.celestialascent.socket.on_armor", WEAPON_KEY = "tooltip.celestialascent.socket.on_weapon",
            RANGED_KEY = "tooltip.celestialascent.socket.on_ranged",
            NOTE_KEY = "jei.celestialascent.sockets.note";

    /** The room for the boss's name, right of the stone. */
    public static int nameWidth() {
        return WIDTH - NAME_X - 4;
    }

    /** The width the small text wraps at, in unscaled font pixels. */
    public static int textWrap() {
        return (int) ((WIDTH - 2 * TEXT_X) / SMALL);
    }

    /** Where the small text ends (pixels from the page's top) with blocks of that many lines each, a gap between two. */
    public static float textBottom(int... blockLines) {
        int sum = 0;
        for (int n : blockLines) sum += n;
        return TEXT_TOP + (sum * LINE + Math.max(0, blockLines.length - 1) * GAP) * SMALL;
    }
}
