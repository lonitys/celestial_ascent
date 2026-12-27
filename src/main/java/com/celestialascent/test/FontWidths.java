package com.celestialascent.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The vanilla default font's character widths, read on the server from the game's own font files on the classpath
 * (assets/minecraft/font/include/space.json and default.json, and their bitmaps), the way the client's bitmap provider
 * measures them: a glyph's width is its rightmost non-transparent column, scaled to the provider's height, plus one
 * pixel of spacing; the first provider that has a character wins. Characters only the unifont fallback has count
 * {@link #FALLBACK} (a full-width glyph, pessimistic), but for the no-break space U+00A0, which unifont draws as a blank
 * glyph of advance {@link #NO_BREAK_SPACE}. Lines wrap as {@code Font.split} wraps them: at spaces (U+0020 only: a word
 * joined by U+00A0 stays whole), never past the width, the space at the break dropped. For GameTests that check text
 * fits a fixed box (the JEI pages).
 */
public final class FontWidths {
    private FontWidths() {}

    /** Width of a character no bitmap of the default font has (unifont's full width). */
    public static final int FALLBACK = 9;
    /**
     * The advance of U+00A0, which no bitmap or space provider of the default font defines: unifont's blank 8-bit glyph,
     * 9 wide by UnihexProvider's count of an empty glyph, so an advance of 9 / 2 + 1.
     */
    public static final int NO_BREAK_SPACE = 5;

    private static Map<Integer, Integer> advances;

    /** The advance in pixels of every character the default font's bitmaps and spaces define. */
    private static synchronized Map<Integer, Integer> advances() {
        if (advances != null) return advances;
        Map<Integer, Integer> out = new HashMap<>();
        JsonObject space = json("/assets/minecraft/font/include/space.json");
        for (JsonElement p : space.getAsJsonArray("providers")) {
            JsonObject adv = p.getAsJsonObject().getAsJsonObject("advances");
            for (String k : adv.keySet()) out.putIfAbsent(k.codePointAt(0), adv.get(k).getAsInt());
        }
        JsonObject def = json("/assets/minecraft/font/include/default.json");
        for (JsonElement el : def.getAsJsonArray("providers")) {
            JsonObject p = el.getAsJsonObject();
            if (!"bitmap".equals(p.get("type").getAsString())) continue;
            String file = p.get("file").getAsString().replace("minecraft:", "");
            BufferedImage img = image("/assets/minecraft/textures/" + file);
            JsonArray rows = p.getAsJsonArray("chars");
            int cols = rows.get(0).getAsString().codePointCount(0, rows.get(0).getAsString().length());
            int cellW = img.getWidth() / cols, cellH = img.getHeight() / rows.size();
            float scale = (p.has("height") ? p.get("height").getAsInt() : 8) / (float) cellH;
            for (int r = 0; r < rows.size(); r++) {
                int[] chars = rows.get(r).getAsString().codePoints().toArray();
                for (int c = 0; c < chars.length; c++) {
                    if (chars[c] == 0 || out.containsKey(chars[c])) continue;
                    out.put(chars[c], (int) (0.5 + glyphWidth(img, c * cellW, r * cellH, cellW, cellH) * scale) + 1);
                }
            }
        }
        out.putIfAbsent(0x00A0, NO_BREAK_SPACE);
        advances = out;
        return out;
    }

    /** The glyph's width: its rightmost column with any opaque pixel, plus one (0 for an empty cell). */
    private static int glyphWidth(BufferedImage img, int x0, int y0, int w, int h) {
        for (int i = w - 1; i >= 0; i--) {
            for (int k = 0; k < h; k++) {
                if ((img.getRGB(x0 + i, y0 + k) >>> 24) != 0) return i + 1;
            }
        }
        return 0;
    }

    /** A text's width in pixels (plain, not bold). */
    public static int width(String text) {
        Map<Integer, Integer> adv = advances();
        return text.codePoints().map(c -> adv.getOrDefault(c, FALLBACK)).sum();
    }

    /** Lines the text takes when wrapped at {@code maxWidth} pixels, as Font.split wraps (newlines start a line). */
    public static int lines(String text, int maxWidth) {
        int n = 0;
        for (String para : text.split("\n", -1)) {
            n++;
            int line = -1;
            for (String word : para.split(" ", -1)) {
                int w = width(word);
                if (line < 0) {
                    line = w;
                } else if (line + width(" ") + w > maxWidth) {
                    n++;
                    line = w;
                } else {
                    line += width(" ") + w;
                }
                while (line > maxWidth) { // a word longer than the line breaks inside it
                    n++;
                    line -= maxWidth;
                }
            }
        }
        return n;
    }

    /**
     * A resource of the game's client files: in development they are on the JVM's own classpath (the "client extra"
     * jar), which the mod's class loader does not search, so the system class loader is asked too.
     */
    private static InputStream resource(String path) {
        InputStream in = FontWidths.class.getResourceAsStream(path);
        if (in == null) in = ClassLoader.getSystemClassLoader().getResourceAsStream(path.substring(1));
        if (in == null && Thread.currentThread().getContextClassLoader() != null) {
            in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path.substring(1));
        }
        return in;
    }

    private static JsonObject json(String path) {
        try (InputStream in = resource(path)) {
            if (in == null) throw new IllegalStateException("no " + path + " on the classpath (the client resources)");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static BufferedImage image(String path) {
        try (InputStream in = resource(path)) {
            if (in == null) throw new IllegalStateException("no " + path + " on the classpath (the client resources)");
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
