package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.guide.GuideChapters;
import com.celestialascent.guide.NextStep;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The Codex chapter "The First Ascendant" (spec §3.7; decision J). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FinaleCodexTests {
    static final String CODEX = "b3b_codex";
    static final String ID = "ascendant_finale";

    /**
     * Between the Abyss and the Ascendant armour; its titles; every string in both generated language files, up to date,
     * the German its own, German numbers; the numbers the code's: who goes (the roster's radius), the realms' thresholds and
     * the break's, the seven islands, his growth, Shadow Echo's charges, the Last Ascension's height, charge and seals'
     * orbit (each a whole number, so the text cannot round one), the rescue's line, his health (the bench's, in each
     * language's form: a thousands comma in English, a thousands dot in German) and its shares; "four realms, then his
     * ascended form" and never "four phases"; no riptide (the Zenith has neither water nor rain); the next step after the
     * armour points at it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CODEX)
    public static void finaleChapter(GameTestHelper h) {
        GuideBook.Chapter c = GuideChapters.byId(ID);
        h.assertTrue(c != null, "the codex has his chapter");
        List<String> order = GuideChapters.ALL.stream().map(GuideBook.Chapter::id).toList();
        h.assertTrue(order.indexOf(ID) == order.indexOf("abyss") + 1 && order.indexOf("ascendant") == order.indexOf(ID) + 1,
                "after the Abyss, before the Ascendant armour: " + order);
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        CoreTests.eq(h, "The First Ascendant", en.get(c.titleKey()), "the English title");
        CoreTests.eq(h, "Der Erste Aufgestiegene", de.get(c.titleKey()), "the German title");
        List<String> keys = new ArrayList<>();
        keys.add(c.titleKey());
        for (GuideBook.Element e : c.elements()) {
            if (e instanceof GuideBook.Heading hd) keys.add(hd.key());
            else if (e instanceof GuideBook.Text t) keys.add(t.key());
        }
        var strings = GuideBook.strings();
        StringBuilder allEn = new StringBuilder(), allDe = new StringBuilder();
        for (String key : keys) {
            String e = en.get(key), d = de.get(key);
            h.assertTrue(e != null && !e.isBlank() && !e.equals(key), "English text for " + key + " (run runData?)");
            h.assertTrue(d != null && !d.isBlank() && !d.equals(key), "German text for " + key + " (run runData?)");
            h.assertTrue(!e.equals(d), "German differs from English: " + key);
            CoreTests.eq(h, strings.get(key)[0], e, "en_us is up to date for " + key);
            CoreTests.eq(h, strings.get(key)[1], d, "de_de is up to date for " + key);
            // "Evolution 2.0" is a version's name, not a number (the Spark's use): left out of the number check.
            String dn = d.replace("Evolution 2.0", "");
            h.assertFalse(dn.matches("(?s).*\\d\\.\\d{1,2}(?!\\d).*"), "no decimal point in German (a thousands dot is German): " + d);
            h.assertFalse(d.matches("(?s).*\\d%.*"), "a space before the percent sign in German: " + d);
            h.assertFalse(e.matches("(?s).*\\d %.*"), "no space before the percent sign in English: " + e);
            allEn.append(e).append('\n');
            allDe.append(d).append('\n');
        }
        String te = allEn.toString(), td = allDe.toString();
        h.assertTrue(TrialStart.ROSTER_RADIUS == Math.rint(TrialStart.ROSTER_RADIUS), "the roster's radius a whole number of blocks");
        int radius = (int) TrialStart.ROSTER_RADIUS;
        h.assertTrue(te.contains("within " + radius + " blocks") && td.contains("im Umkreis von " + radius + " Blöcken"), "who goes: the roster's radius");
        float[] t = CelestialBoss.stagesOf("first_ascendant");
        CoreTests.eq(h, 4, t.length, "four thresholds: three realm changes and the break");
        String realms = Math.round(t[0] * 100) + ", " + Math.round(t[1] * 100) + " and " + Math.round(t[2] * 100) + "%";
        String realmsDe = Math.round(t[0] * 100) + ", " + Math.round(t[1] * 100) + " und " + Math.round(t[2] * 100) + " %";
        h.assertTrue(te.contains("at " + realms) && td.contains("bei " + realmsDe), "the realm changes at the thresholds: " + realms);
        h.assertTrue(te.contains("At " + Math.round(t[3] * 100) + "%") && td.contains("Bei " + Math.round(t[3] * 100) + " %"), "the break at its threshold");
        CoreTests.eq(h, 7, ZenithArena.ISLANDS, "seven islands");
        h.assertTrue(te.contains("seven islands") && td.contains("sieben Inseln"), "the islands");
        CoreTests.eq(h, 3f, FirstAscendant.GIANT_SCALE, "three times his size");
        h.assertTrue(te.contains("grows to three times his size") && td.contains("wächst auf das Dreifache seiner Größe"), "his growth");
        CoreTests.eq(h, 3, AscendedMoves.ECHO_CHARGES, "Shadow Echo's three charges");
        h.assertTrue(te.contains("his next three moves leave shadows") && td.contains("seine nächsten drei Angriffe Schatten"), "Shadow Echo's charges");
        h.assertTrue(te.contains(FinaleMotion.ZENITH_HEIGHT + " blocks above the central island") && td.contains(FinaleMotion.ZENITH_HEIGHT + " Blöcke über die mittlere Insel"), "the zenith's height");
        CoreTests.eq(h, 0, LastAscension.CHARGE % 20, "the charge a whole number of seconds");
        h.assertTrue(te.contains("for " + LastAscension.CHARGE / 20 + " seconds") && td.contains(LastAscension.CHARGE / 20 + " Sekunden lang"), "the charge");
        CoreTests.eq(h, 4, LastAscension.SEALS, "four seals");
        h.assertTrue(RealmSeal.ORBIT_RADIUS == Math.rint(RealmSeal.ORBIT_RADIUS), "the seals' orbit a whole number of blocks");
        h.assertTrue(te.contains("four realm seals circle him " + (int) RealmSeal.ORBIT_RADIUS + " blocks out")
                && td.contains("vier Reichssiegel ihn in " + (int) RealmSeal.ORBIT_RADIUS + " Blöcken Abstand umkreisen"), "the seals' orbit");
        int below = ZenithArena.RESCUE_BELOW - 1;
        h.assertTrue(te.contains("more than " + below + " blocks below the floor") && td.contains("mehr als " + below + " Blöcke unter den Boden"), "the rescue's line");
        h.assertTrue(te.contains("four realms, then his ascended form") && td.contains("vier Reiche, dann seine aufgestiegene Gestalt"), "his fight's shape");
        h.assertFalse(te.contains("four phases") || td.contains("vier Phasen"), "never four phases");
        CoreTests.eq(h, 0f, AscendantDamage.blast(0), "all four seals broken: the blast only throws back");
        h.assertTrue(te.contains("with all four broken it only throws you back") && td.contains("wirft sie dich nur zurück"), "the blast with every seal broken");
        // The Zenith has no water and no rain (no precipitation, no realm places water, buckets refused): riptide never works there.
        // In German only the bound sky's paragraph is held to it: elsewhere "Sog" may name his pull, as the mod's hints do.
        String sky = keys.stream().filter(k -> k.endsWith(".sky.text")).findFirst().orElse(null);
        h.assertTrue(sky != null, "the bound sky's paragraph");
        h.assertFalse(te.toLowerCase(Locale.ROOT).contains("riptide"), "no riptide in the Zenith");
        h.assertFalse(de.get(sky).matches("(?s).*\\bSog\\b.*"), "no riptide (Sog, the enchantment) in the bound sky's paragraph: " + de.get(sky));
        h.assertFalse(te.contains("armour"), "the mod's English spelling: armor");
        CoreTests.eq(h, ID, NextStep.FINALE.chapter, "the next step after the armour: his chapter");
        CoreTests.eq(h, "zenith", NextStep.FINALE.anchor, "at its top");
        long health = Math.round(FirstAscendant.BASE_HEALTH);
        String hEn = java.text.NumberFormat.getIntegerInstance(Locale.ENGLISH).format(health);
        String hDe = java.text.NumberFormat.getIntegerInstance(Locale.GERMAN).format(health);
        h.assertTrue(te.contains("He has " + hEn + " health") && td.contains("Er hat " + hDe + " Lebenspunkte"), "his health: " + hEn + " / " + hDe);
        float[] th = CelestialBoss.stagesOf("first_ascendant");
        CoreTests.eq(h, 15, Math.round((th[0] - th[1]) * 100), "15 % a realm (its first change at 85 %, the next at 70 %)");
        // The Codex strings are kept as written, "%%" for a percent sign (en_us.json holds them so).
        h.assertTrue(te.contains("15%% of it for each of his four realms, the last " + Math.round(th[3] * 100) + "%%"), "the shares");
        h.assertTrue(td.contains("15 %% davon für jedes seiner vier Reiche, die letzten " + Math.round(th[3] * 100) + " %%"), "the shares in German");
        h.succeed();
    }
}
