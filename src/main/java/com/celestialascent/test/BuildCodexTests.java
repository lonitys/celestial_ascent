package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.build.Shown;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.PowerValues;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.guide.GuideChapters;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Codex's builds (spec §5.3; ruling B.25): the chapter "Perks & Sockets" right after Armor Evolution, each perk and
 * each power on a line of its own, word for word what the tooltip and the station say (the language files), every number of
 * the table in each language's form; the costs, the cap and the limits as the code has them; the pointers to the chapter at
 * Armor Evolution's end and in the weapons chapter.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BuildCodexTests {
    private BuildCodexTests() {}

    static final String CODEX = "c2_codex";
    static final String G = GuideBook.PREFIX;

    /**
     * Ruling B.25: the chapter "builds", with the splitter as its icon, comes right after Armor Evolution, whose last words
     * point to it by its name, and has the anchors evolution_perks and evolution_sockets, each followed by its heading and a
     * paragraph; Armor Evolution keeps neither. The Perks section's paragraphs are its intro, then one a kind in PerkKind
     * order under a heading, the kind's name, then a tip on what Lumberjack takes for built (by its own name; wall torches
     * count, standing ones do not) and that it leaves it alone. The intro names the Evolve and the Perks tab (the station's
     * own names) and the four re-choosing costs (English 1,000, German 1.000); each kind's paragraph takes its 8 perks in
     * stage order as arguments (the codex writes "II Hunter's Sight" from the perk itself), each line "%s: " and its text
     * exactly as the language file has it, showing every number of its entry (Shown.en, Shown.de).
     */
    @GameTest(template = CoreTests.FLOOR, batch = CODEX)
    public static void theCodexListsEveryPerkAsItsTextSaysIt(GameTestHelper h) {
        Map<String, String[]> src = GuideBook.strings();
        List<Map<String, String>> langs = List.of(GuideTests.langFile("en_us"), GuideTests.langFile("de_de"));
        h.assertTrue(langs.get(0).containsKey(PerkId.EDGE.nameKey()), "the language files have the perks (run runData?)");
        List<String> chapters = GuideChapters.ALL.stream().map(GuideBook.Chapter::id).toList();
        CoreTests.eq(h, chapters.indexOf("evolution") + 1, chapters.indexOf("builds"), "Perks & Sockets right after Armor Evolution: " + chapters);
        h.assertTrue(chapter("builds").icon().get().asItem() == AscensionItems.SPLITTER.get(), "its icon: the Ascension Splitter");
        List<GuideBook.Element> elements = chapter("builds").elements(), evolution = chapter("evolution").elements();
        CoreTests.eq(h, List.of("evolution_perks", "evolution_sockets"), anchors(elements), "its sections, by the anchors they had");
        h.assertTrue(anchors(evolution).stream().noneMatch(anchors(elements)::contains), "Armor Evolution keeps neither: " + anchors(evolution));
        h.assertTrue(evolution.get(evolution.size() - 1) instanceof GuideBook.Text last && last.key().equals(G + "evolution.builds"), "Armor Evolution ends with the pointer");
        headed(h, elements, "evolution_perks", G + "builds.perks");
        headed(h, elements, "evolution_sockets", G + "builds.sockets");
        List<String> perkTexts = new ArrayList<>(List.of(G + "builds.perks.text"));
        for (PerkKind kind : PerkKind.values()) perkTexts.add(G + "builds.perks." + kind.key() + ".list");
        perkTexts.add(G + "builds.perks.lumberjack");
        CoreTests.eq(h, perkTexts, textsBetween(elements, "evolution_perks", "evolution_sockets"), "the Perks section: its intro, a paragraph a kind, the Lumberjack's tip");
        for (PerkKind kind : PerkKind.values()) {
            underHeading(h, elements, G + "builds.perks." + kind.key());
            CoreTests.eq(h, PerkId.of(kind).stream().map(GuideBook.PerkArg::new).toList(), text(elements, G + "builds.perks." + kind.key() + ".list").args(),
                    kind + ": its perks, in order");
        }
        h.assertTrue(text(elements, G + "builds.perks.lumberjack").tip(), "what Lumberjack takes for built is a tip");
        List<String> problems = new ArrayList<>();
        for (int lang = 0; lang < 2; lang++) {
            boolean de = lang == 1;
            Map<String, String> file = langs.get(lang);
            need(problems, src.get(G + "evolution.builds")[lang], "Armor Evolution's pointer names the chapter", src.get(G + "builds")[lang]);
            String intro = src.get(G + "builds.perks.text")[lang];
            for (String tab : List.of("evolve", "perks")) need(problems, intro, "the intro names the tab", file.get("gui.celestialascent.station.tab." + tab));
            for (int st = Perks.FIRST_STAGE; st <= 5; st++) need(problems, intro, "re-choosing at stage " + st, coins(Perks.rechooseCost(st), de));
            String built = src.get(G + "builds.perks.lumberjack")[lang];
            for (String part : List.of(file.get(PerkId.LUMBERJACK.nameKey()), de ? "Wandfackeln" : "wall torches",
                    de ? "Fackeln, die auf dem Boden stehen" : "Torches standing on the ground", de ? "lässt ihn stehen" : "leaves it alone")) {
                need(problems, built, "the Lumberjack's tip", part);
            }
            for (PerkKind kind : PerkKind.values()) {
                String[] text = src.get(G + "builds.perks." + kind.key() + ".list"), name = src.get(G + "builds.perks." + kind.key());
                if (text == null || name == null) {
                    problems.add("no paragraph for " + kind);
                    continue;
                }
                String[] lines = text[lang].split("\n");
                List<PerkId> ids = PerkId.of(kind);
                if (lines.length != ids.size()) {
                    problems.add(kind + (de ? " DE" : " EN") + ": " + lines.length + " lines, not " + ids.size());
                    continue;
                }
                if (!name[lang].equals(file.get(kind.nameKey()))) problems.add(kind + (de ? " DE" : " EN") + ": its heading \"" + name[lang] + "\"");
                for (int i = 0; i < ids.size(); i++) {
                    PerkId id = ids.get(i);
                    String want = "%s: " + file.get(id.descKey());
                    String line = lines[i];
                    if (!line.equals(want)) problems.add(id + (de ? " DE" : " EN") + ": the Codex says \"" + line + "\", the language file \"" + want + "\"");
                    for (Shown s : id.shown()) need(problems, line, id + (de ? " DE" : " EN") + " shows", de ? s.de() : s.en());
                }
            }
        }
        h.assertTrue(problems.isEmpty(), problems.size() + " problems: " + String.join("; ", problems));
        h.succeed();
    }

    /**
     * The Sockets section's paragraphs are its intro, the armour powers and the weapon powers, each under a heading, and two
     * tips: the limits against a boss or another player, and what no socket power does. The intro names the Sockets tab, the
     * splitter (an item argument), the removal's 10,000 coins, the cap ("at most 3 times", "höchstens 3-mal") and three Frost copies' 3 s; the
     * two power paragraphs take the 11 ladder bosses as entity arguments in BossReference.BOSSES order, each line "%s: " and
     * its power's line exactly, with its numbers; the first tip says +30 % and 5 % in each language's form, the 5 % of the
     * perks' and sockets' own lifesteal only (Void and Ascendant weapons heal by their own rule), the second that no socket
     * power slows, blinds or pushes a boss and nothing dodges what a warning zone announced; the weapons chapter's evolution
     * section points to the chapter by its name, right after its gains.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CODEX)
    public static void theCodexListsEveryPowerAsItsLineSaysIt(GameTestHelper h) {
        Map<String, String[]> src = GuideBook.strings();
        List<Map<String, String>> langs = List.of(GuideTests.langFile("en_us"), GuideTests.langFile("de_de"));
        h.assertTrue(langs.get(0).containsKey(PowerId.FROST_TITAN_ARMOR.lineKey()), "the language files have the powers (run runData?)");
        List<GuideBook.Element> elements = chapter("builds").elements();
        CoreTests.eq(h, List.of(G + "builds.sockets.text", G + "builds.sockets.armor.list", G + "builds.sockets.weapon.list", G + "builds.sockets.limits",
                G + "builds.sockets.never"), textsBetween(elements, "evolution_sockets", null), "the Sockets section: intro, armour, weapon, limits, what they never do");
        for (PowerId.Side side : PowerId.Side.values()) underHeading(h, elements, G + "builds.sockets." + side.key());
        GuideBook.Text intro = text(elements, G + "builds.sockets.text");
        h.assertTrue(intro.args().size() == 1 && intro.args().get(0) instanceof GuideBook.ItemArg item && item.item().get().asItem() == AscensionItems.SPLITTER.get(),
                "the intro's argument: the Ascension Splitter");
        for (String tip : List.of("limits", "never")) h.assertTrue(text(elements, G + "builds.sockets." + tip).tip(), "a tip: " + tip);
        List<String> problems = new ArrayList<>();
        for (PowerId.Side side : PowerId.Side.values()) {
            GuideBook.Text t = text(elements, G + "builds.sockets." + side.key() + ".list");
            List<String> bosses = new ArrayList<>();
            for (GuideBook.Arg a : t.args()) {
                bosses.add(a instanceof GuideBook.EntityArg e ? BuiltInRegistries.ENTITY_TYPE.getKey(e.type().get()).getPath() : "not an entity: " + a);
            }
            CoreTests.eq(h, BossReference.BOSSES, bosses, side + ": the ladder's bosses, in order");
        }
        for (int lang = 0; lang < 2; lang++) {
            boolean de = lang == 1;
            Map<String, String> file = langs.get(lang);
            String text = src.get(G + "builds.sockets.text")[lang];
            need(problems, text, "the intro names the tab", file.get("gui.celestialascent.station.tab.sockets"));
            need(problems, text, "the removal's cost", coins(Sockets.REMOVE_COST, de));
            need(problems, text, "the cap", de ? "höchstens " + Build.MAX_COPIES + "-mal" : "at most " + Build.MAX_COPIES + " times");
            need(problems, text, "three Frost copies' slow", Shown.secs(Build.MAX_COPIES * PowerValues.FROST_ARMOR_TICKS).en() + " s");
            for (PowerId.Side side : PowerId.Side.values()) {
                need(problems, src.get(G + "builds.sockets." + side.key())[lang], side + ": its heading", side == PowerId.Side.ARMOR
                        ? de ? "Auf Rüstung" : "On armor" : de ? "Auf einer Waffe" : "On a weapon");
                String[] lines = src.get(G + "builds.sockets." + side.key() + ".list")[lang].split("\n");
                List<PowerId> powers = PowerId.of(side);
                if (lines.length != powers.size()) {
                    problems.add(side + (de ? " DE" : " EN") + ": " + lines.length + " lines");
                    continue;
                }
                for (int i = 0; i < powers.size(); i++) {
                    PowerId id = powers.get(i);
                    boolean twice = !id.rangedLineKey().equals(id.lineKey()); // the Ender Colossus's, another one on a bow
                    String want = "%s: " + file.get(id.lineKey()) + (twice ? (de ? "; auf Bogen oder Armbrust: " : "; on a bow or crossbow: ") + file.get(id.rangedLineKey()) : "");
                    if (!lines[i].equals(want)) problems.add(id + (de ? " DE" : " EN") + ": the Codex says \"" + lines[i] + "\", the language file \"" + want + "\"");
                    for (Shown s : id.shown()) need(problems, lines[i], id + (de ? " DE" : " EN") + " shows", de ? s.de() : s.en());
                    for (Shown s : id.rangedShown()) need(problems, lines[i], id + (de ? " DE" : " EN") + " shows for a bow", de ? s.de() : s.en());
                }
            }
            String limits = src.get(G + "builds.sockets.limits")[lang];
            need(problems, limits, "against whom (ruling B.30)", de ? "Gegen einen Boss oder einen anderen Spieler" : "Against a boss or another player");
            need(problems, limits, "whose lifesteal the 5 % cap", de ? "ihr Lebensraub" : "their lifesteal");
            need(problems, limits, "the +30 %", "+" + (de ? Shown.pct(Build.BOSS_PERCENT_CAP).de() : Shown.pct(Build.BOSS_PERCENT_CAP).en()));
            need(problems, limits, "the 5 %", de ? Shown.pct(Build.BOSS_LIFESTEAL_CAP).de() : Shown.pct(Build.BOSS_LIFESTEAL_CAP).en());
            String never = src.get(G + "builds.sockets.never")[lang];
            need(problems, never, "a boss's immunity", de ? "verlangsamen, blenden oder stoßen einen Boss nie" : "never slow, blind or push a boss");
            need(problems, never, "no dodge in a zone", de ? "was eine Warnzone angekündigt hat" : "what a warning zone has announced");
            need(problems, src.get(G + "weapons.evolution.builds")[lang], "the weapons' pointer names the chapter", src.get(G + "builds")[lang]);
        }
        List<GuideBook.Element> weapons = chapter("weapons").elements();
        int gains = -1;
        for (int i = 0; i < weapons.size(); i++) if (weapons.get(i) instanceof GuideBook.Text t && t.key().equals(G + "weapons.evolution.gains")) gains = i;
        h.assertTrue(gains >= 0 && gains + 1 < weapons.size() && weapons.get(gains + 1) instanceof GuideBook.Text t2 && t2.key().equals(G + "weapons.evolution.builds"),
                "the weapons' evolution section: the pointer right after its gains");
        h.assertTrue(problems.isEmpty(), problems.size() + " problems: " + String.join("; ", problems));
        h.succeed();
    }

    // ---- helpers

    private static GuideBook.Chapter chapter(String id) {
        return GuideChapters.ALL.stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    private static List<String> anchors(List<GuideBook.Element> elements) {
        List<String> out = new ArrayList<>();
        for (GuideBook.Element e : elements) if (e instanceof GuideBook.Anchor a) out.add(a.id());
        return out;
    }

    /** The paragraph {@code key}.list comes right under the heading {@code key}. */
    private static void underHeading(GameTestHelper h, List<GuideBook.Element> elements, String key) {
        int at = elements.indexOf(text(elements, key + ".list"));
        h.assertTrue(at > 0 && elements.get(at - 1) instanceof GuideBook.Heading hd && hd.key().equals(key), key + ": a heading right over its list");
    }

    private static GuideBook.Text text(List<GuideBook.Element> elements, String key) {
        for (GuideBook.Element e : elements) if (e instanceof GuideBook.Text t && t.key().equals(key)) return t;
        throw new IllegalStateException("no paragraph " + key);
    }

    /** The paragraphs' keys after anchor {@code from}, up to anchor {@code to} (null: the chapter's end). */
    private static List<String> textsBetween(List<GuideBook.Element> elements, String from, String to) {
        List<String> out = new ArrayList<>();
        boolean in = false;
        for (GuideBook.Element e : elements) {
            if (e instanceof GuideBook.Anchor a) {
                if (a.id().equals(from)) in = true;
                else if (in && a.id().equals(to)) break;
            } else if (in && e instanceof GuideBook.Text t) {
                out.add(t.key());
            }
        }
        return out;
    }

    /** The anchor is followed by the heading {@code key}, and the heading by a paragraph. */
    private static void headed(GameTestHelper h, List<GuideBook.Element> elements, String anchor, String key) {
        for (int i = 0; i < elements.size(); i++) {
            if (elements.get(i) instanceof GuideBook.Anchor a && a.id().equals(anchor)) {
                h.assertTrue(i + 2 < elements.size() && elements.get(i + 1) instanceof GuideBook.Heading hd && hd.key().equals(key)
                        && elements.get(i + 2) instanceof GuideBook.Text, anchor + ": its heading, then a paragraph");
                return;
            }
        }
        h.fail("no anchor " + anchor);
    }

    private static void need(List<String> problems, String text, String what, String part) {
        if (part == null || !text.contains(part)) problems.add(what + ": \"" + part + "\"");
    }

    /** A coin amount as the text writes it: English 1,000, German 1.000. */
    private static String coins(long amount, boolean german) {
        return german ? EvolutionCodexTests.de(amount) : EvolutionCodexTests.en(amount);
    }
}
