package com.celestialascent.core;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Keeps a number and its unit on one line. The font breaks a wrapped line only at U+0020, so the space between a digit and
 * a unit after it ("10 %", "5 s", "1.000 ✦") becomes the no-break space U+00A0. The language files keep their plain spaces:
 * this is for the places that wrap a text (the codex, the station's boxes).
 */
public final class Units {
    private Units() {}

    /** U+00A0: the game's font has no glyph of its own for it; unifont draws a blank one, a pixel wider than a space. */
    public static final char NO_BREAK = '\u00A0';
    private static final Pattern GAP = Pattern.compile("(?<=\\d) (?=%|✦|s(?!\\p{L}))");

    /** {@code text} with every number bound to a "%", an "s" (seconds, as a word of its own) or a "✦" after it. */
    public static String keep(String text) {
        return GAP.matcher(text).replaceAll(String.valueOf(NO_BREAK));
    }

    /** {@link #keep(String)} for a text of several styles, read as one: a translated "10 %%" comes in two pieces, "10 " and "%". */
    public static MutableComponent keep(FormattedText text) {
        StringBuilder whole = new StringBuilder();
        List<Style> styles = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        text.visit((style, piece) -> {
            whole.append(piece);
            styles.add(style);
            ends.add(whole.length());
            return Optional.empty();
        }, Style.EMPTY);
        String kept = keep(whole.toString()); // as long as before
        MutableComponent out = Component.empty();
        for (int i = 0, from = 0; i < styles.size(); from = ends.get(i++)) {
            out.append(Component.literal(kept.substring(from, ends.get(i))).withStyle(styles.get(i)));
        }
        return out;
    }
}
