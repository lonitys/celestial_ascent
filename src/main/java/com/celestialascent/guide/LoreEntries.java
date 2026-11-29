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
 * <p>To add a ruin's inscriptions (R-2): add a {@link #ruin} with its heading and hint, then its {@link #entry}s. The
 * id ("frost_shrine/sigil") is what the tablet's block entity holds ({@code "Lore"} in the structure NBT), so keep ids
 * stable once released. Texts go through the codex string table (both languages, LangGen).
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

    private static void ruin(String id, String en, String de, String hintEn, String hintDe) {
        RUINS.put(id, new Ruin(id, GuideBook.text("lore." + id, en, de), GuideBook.text("lore." + id + ".hint", hintEn, hintDe)));
    }

    private static void entry(String ruin, String name, String titleEn, String titleDe, String en, String de, Arg... args) {
        String id = ruin + "/" + name;
        ENTRIES.put(id, new Entry(id, ruin, GuideBook.text(key(id, "title"), titleEn, titleDe), GuideBook.text(key(id, "text"), en, de), List.of(args)));
    }

    static {
        ruin("frost_shrine", "The Frost Shrine", "Der Frostschrein",
                "An unread inscription. It waits somewhere in the ruins of the frost shrine.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo in den Ruinen des Frostschreins.");
        entry("frost_shrine", "choir", "The Ice Choir", "Der Eischor",
                "We were the Ice Choir. Our song kept the cold asleep beneath the ring of pillars, and the mountain kept its peace. When the Empire came for the songstones, we fell silent one by one, and the cold beneath the floor began to dream.",
                "Wir waren der Eischor. Unser Gesang hielt die Kälte unter dem Säulenring im Schlaf, und der Berg hielt Frieden. Als das Imperium die Singsteine holte, verstummten wir einer nach dem anderen, und die Kälte unter dem Boden begann zu träumen.");
        entry("frost_shrine", "sigil", "The Sigil of Frost", "Das Frostsiegel",
                "To wake the sleeper, bring the %s: blue ice at its four corners, diamonds along its edges and a scrap of netherite at its heart. Lay it on the altar in the middle of the ring. The ritual is short. What follows is not.",
                "Wer den Schläfer wecken will, bringe das %s: Blaueis an seinen vier Ecken, Diamanten an seinen Kanten und ein Stück Netherit in seinem Herzen. Leg es auf den Altar in der Mitte des Rings. Das Ritual ist kurz. Was danach kommt, nicht.",
                new ItemArg(Titans.SIGILS.get(Element.FROST)));
        entry("frost_shrine", "sleeper", "What Sleeps Beneath", "Was darunter schläft",
                "It wakes as a block of ice and walks as a mountain. Wounded, it freezes the ground around it, and in its anger it raises walls of glacier ice across the floor. Do not stand where its frost gathers, and never stand still when the air turns white.",
                "Es erwacht als Eisblock und geht als Berg. Verwundet lässt es den Boden um sich gefrieren, und in seinem Zorn wachsen Wände aus Gletschereis über den Boden. Steh nicht dort, wo sein Frost sich sammelt, und bleib niemals stehen, wenn die Luft weiß wird.");
        entry("frost_shrine", "keepers", "The Keepers", "Die Hüter",
                "The last of us sealed the vault and bound the shardlings to guard it. They do not answer to the sleeper; they answer to no one now. Take what you need for the climb ahead, and leave the rest to the cold.",
                "Die Letzten von uns versiegelten das Gewölbe und banden die Frostsplitter an seinen Schutz. Sie gehorchen nicht dem Schläfer, sie gehorchen niemandem mehr. Nimm, was du für den Aufstieg brauchst, und überlass den Rest der Kälte.");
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
