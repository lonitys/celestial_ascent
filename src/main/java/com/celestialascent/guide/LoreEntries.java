package com.celestialascent.guide;

import com.celestialascent.guide.GuideBook.Arg;
import com.celestialascent.guide.GuideBook.ItemArg;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The inscriptions of the ruins' lore tablets (ruins.LoreTabletBlock) and how the codex shows them: chapter "lore"
 * lists every ruin's inscriptions, the ones a player has read in full, the others as a hint where to look.
 *
 * <p>To add a ruin's inscriptions (R-2): in the ruin's own {@code ruins.site.<Name>Site#lore}, call {@link #ruin} with its
 * heading and hint, then {@link #entry} per tablet (never edit a shared list here: the sites are read from
 * {@code RuinSites.ALL}). The id ("frost_shrine/sigil") is what the tablet's block entity holds ({@code "Lore"} in the
 * structure NBT), so keep ids stable once released. Texts go through the codex string table (both languages, LangGen:
 * run datagen after rebasing or merging).
 */
public final class LoreEntries {
    private LoreEntries() {}

    /** One inscription: its id, its ruin, title and text keys, and the %s arguments of the text. */
    public record Entry(String id, String ruin, String titleKey, String textKey, List<Arg> args) {}

    /** One ruin's group: its heading and the hint shown for an inscription not read yet. */
    public record Ruin(String id, String headingKey, String hintKey) {}

    private static final Map<String, Ruin> RUINS = new LinkedHashMap<>();
    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();

    private static String key(String id, String part) {
        return "lore." + id.replace('/', '.') + "." + part;
    }

    /** One ruin's group of inscriptions: its heading and the hint for an unread one (EN, DE). */
    public static void ruin(String id, String en, String de, String hintEn, String hintDe) {
        RUINS.put(id, new Ruin(id, GuideBook.text("lore." + id, en, de), GuideBook.text("lore." + id + ".hint", hintEn, hintDe)));
    }

    /** One inscription of a ruin's group: its title and text (EN, DE), and the %s arguments of the text. */
    public static void entry(String ruin, String name, String titleEn, String titleDe, String en, String de, Arg... args) {
        String id = ruin + "/" + name;
        ENTRIES.put(id, new Entry(id, ruin, GuideBook.text(key(id, "title"), titleEn, titleDe), GuideBook.text(key(id, "text"), en, de), List.of(args)));
    }

    static {
        for (com.celestialascent.ruins.site.RuinSite site : com.celestialascent.ruins.site.RuinSites.ALL) site.lore();
    }

    public static Map<String, Entry> entries() {
        return ENTRIES;
    }

    public static Entry get(String id) {
        return ENTRIES.get(id);
    }

    public static Map<String, Ruin> ruins() {
        return RUINS;
    }

    /**
     * Chapter "lore" as a player sees it: its fixed elements, then per ruin a heading, the inscriptions read (an anchor
     * named by the id, the title as a heading, the text), and one tip card with the ruin's hint for all its unread ones
     * (their anchors before it, so a tablet still opens the codex at the right ruin).
     */
    public static List<GuideBook.Element> expand(GuideBook.Chapter chapter, Set<String> read) {
        if (!chapter.id().equals(GuideChapters.LORE)) return chapter.elements();
        List<GuideBook.Element> out = new ArrayList<>(chapter.elements());
        for (Ruin r : RUINS.values()) {
            out.add(new GuideBook.Heading(r.headingKey()));
            List<Entry> unread = new ArrayList<>();
            for (Entry e : ENTRIES.values()) {
                if (!e.ruin().equals(r.id())) continue;
                if (!read.contains(e.id())) {
                    unread.add(e);
                    continue;
                }
                out.add(new GuideBook.Anchor(e.id()));
                out.add(new GuideBook.Heading(e.titleKey()));
                out.add(new GuideBook.Text(e.textKey(), e.args(), false));
            }
            if (!unread.isEmpty()) {
                for (Entry e : unread) out.add(new GuideBook.Anchor(e.id()));
                out.add(new GuideBook.Text(r.hintKey(), List.of(), true));
            }
        }
        return out;
    }
}
