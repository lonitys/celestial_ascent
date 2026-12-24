package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.AscendantAbilities;
import com.celestialascent.abyss.VoidAbilities;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.empire.Afterimage;
import com.celestialascent.empire.AlliedSentinel;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.ImperialAbilities;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.evolution.Stages;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.guide.GuideChapters;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.StellarAbilities;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.TitanAbilities;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The Codex's texts of stages IV and V (decision F): every number the code decides, in both languages, as the code has it,
 * each looked for in its own paragraph with the words around it (a bare "3 s" could be any of several); both languages'
 * formats; both language files current.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EvolutionCodexTests {
    private EvolutionCodexTests() {}

    static final String CODEX = "c1_codex";
    static final String G = "guide.celestialascent.";
    /** The stages II to V, as the texts write them. */
    static final String[] ROMAN = {"II", "III", "IV", "V"};

    /** A number as the English text writes it: no trailing ".0", a thousands comma. */
    static String en(double v) {
        if (v == Math.rint(v)) return String.format(java.util.Locale.ROOT, "%,d", (long) v);
        return new java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** As German writes it: a decimal comma, a thousands dot. */
    static String de(double v) {
        return en(v).replace(",", "\u0000").replace(".", ",").replace("\u0000", ".");
    }

    /** "a / b / c / d / e" over the five stages. */
    static String row(IntFunction<Double> value, boolean german) {
        return IntStream.rangeClosed(1, 5).mapToObj(st -> german ? de(value.apply(st)) : en(value.apply(st))).collect(Collectors.joining(" / "));
    }

    /** One key's text, or "<missing key>" (so a missing key fails its checks and never throws). */
    static String one(Map<String, String> lang, String key) {
        String v = lang.get(G + key);
        return v == null ? "<missing " + key + ">" : v;
    }

    /** The paragraph of a text that starts with {@code start} ("Imperial:"), or "" when none does. */
    static String paragraph(String text, String start) {
        for (String p : text.split("\n\n")) if (p.startsWith(start)) return p;
        return "";
    }

    private static void need(List<String> problems, String text, String what, String... parts) {
        for (String p : parts) if (!text.contains(p)) problems.add(what + ": \"" + p + "\"");
    }

    /** A count as the texts write it before a material: "a" (German "ein") for one, else the number. */
    static String n(int count, boolean german) {
        return count == 1 ? (german ? "ein" : "a") : german ? de(count) : en(count);
    }

    /** The material counts, slot by slot, of a piece's step from {@code stage} (EvolutionCosts). */
    static int[] counts(Item piece, @Nullable Element el, int stage) {
        EvolutionCosts.Step step = EvolutionCosts.step(EvolutionCosts.sample(piece, el, stage));
        return step == null ? new int[0] : step.mats().stream().mapToInt(StationRecipe.Mat::count).toArray();
    }

    /**
     * What each slot of a piece's step from {@code stage} takes (EvolutionCosts), in order: "count items", the items
     * sorted and joined by " | " (a slot's choices), each named by {@link #what}.
     */
    static List<String> slots(Item piece, @Nullable Element el, int stage) {
        EvolutionCosts.Step step = EvolutionCosts.step(EvolutionCosts.sample(piece, el, stage));
        if (step == null) return List.of();
        return step.mats().stream().map(m -> slot(m.count(), Arrays.stream(m.ingredient().getItems()).map(EvolutionCodexTests::what)
                .toArray(String[]::new))).toList();
    }

    /** An ingredient's item as {@link #slots} names it: a splitter by its boss ("splitter of void_sovereign"), else its id. */
    static String what(ItemStack s) {
        ResourceLocation boss = s.get(AscensionItems.BOSS.get());
        return boss != null ? "splitter of " + boss.getPath() : id(s.getItem());
    }

    static String id(ItemLike item) {
        return BuiltInRegistries.ITEM.getKey(item.asItem()).getPath();
    }

    /** A slot as {@link #slots} writes it: the count, then the choices sorted. */
    static String slot(int count, String... choices) {
        return count + " " + Arrays.stream(choices).distinct().sorted().collect(Collectors.joining(" | "));
    }

    /**
     * The key mappings by the key number ArmorSets.onKey gets: the client sends a press of key.celestialascent.ability (H)
     * as key 0 and of key.celestialascent.toggle (G) as key 1 (client.ClientSetup, which a server test cannot load).
     */
    static final List<String> KEY_MAPPINGS = List.of("key.celestialascent.ability", "key.celestialascent.toggle");

    static String mapping(int key) {
        return key >= 0 && key < KEY_MAPPINGS.size() ? KEY_MAPPINGS.get(key) : "<no key sets it off>";
    }

    /** The key mappings a text's key arguments name, in order (GuideChapters builds them as KeyArgs). */
    static List<String> keyArgs(String key) {
        for (GuideBook.Chapter c : GuideChapters.ALL) {
            for (GuideBook.Element e : c.elements()) {
                if (e instanceof GuideBook.Text t && t.key().equals(G + key)) {
                    return t.args().stream().map(a -> a instanceof GuideBook.KeyArg k ? k.mapping() : a.getClass().getSimpleName()).toList();
                }
            }
        }
        return List.of("<missing " + key + ">");
    }

    /**
     * The key (ArmorSets.onKey's 0 = H, 1 = G) that sets an ability off: the first whose press changes what {@code fired}
     * reads, -1 for neither. G goes first, so an Imperial wearer is never blinked off the test (its H blinks).
     */
    static int firingKey(ServerPlayer p, IntSupplier fired) {
        for (int key : new int[]{1, 0}) {
            int before = fired.getAsInt();
            ArmorSets.onKey(p, key);
            if (fired.getAsInt() != before) return key;
        }
        return -1;
    }

    /** A small count as the texts spell it ("two", German "zwei"), else its digits. */
    static String word(int n, boolean german) {
        String[] words = german ? new String[]{"kein", "ein", "zwei", "drei", "vier", "fünf"} : new String[]{"no", "one", "two", "three", "four", "five"};
        return n >= 0 && n < words.length ? words[n] : Integer.toString(n);
    }

    static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** A sword's and battleaxe's damage at stages II to V in a weapon family, as the texts write it: "+1 / +2 / +3 / +4". */
    static String damageRow(SetId family) {
        return IntStream.rangeClosed(2, 5).mapToObj(st -> "+" + StageValues.weaponDamage(family, st)).collect(Collectors.joining(" / "));
    }

    /** A share as the texts write it in percent (0.02: "2"). */
    static double pct(double share) {
        return Math.round(share * 10000) / 100.0;
    }

    /**
     * The formats (as FinaleCodexTests checks its chapter): German a decimal comma (a thousands dot is German) and a space
     * before %, English neither; and both language files as GuideBook.strings() has them (a forgotten runData).
     */
    static void formats(List<String> problems, Map<String, String> enL, Map<String, String> deL, String... keys) {
        Map<String, String[]> strings = GuideBook.strings();
        for (String k : keys) {
            String key = G + k, e = enL.get(key), d = deL.get(key);
            String[] gen = strings.get(key);
            if (e == null || d == null || gen == null) {
                problems.add("missing " + key);
                continue;
            }
            if (!gen[0].equals(e)) problems.add("en_us out of date for " + key + " (run runData)");
            if (!gen[1].equals(d)) problems.add("de_de out of date for " + key + " (run runData)");
            if (d.matches("(?s).*\\d\\.\\d{1,2}(?!\\d).*")) problems.add("a decimal point in German: " + key);
            if (d.matches("(?s).*\\d%.*")) problems.add("no space before % in German: " + key);
            if (e.matches("(?s).*\\d %.*")) problems.add("a space before % in English: " + key);
        }
    }

    /**
     * The evolution chapter and the sets' stage paragraphs: the resonance per stage; the stage ward per piece and per full
     * set past the armour cap, which every full set reaches by stage III; each set's stage IV and V materials from
     * EvolutionCosts, their counts and what each slot takes (the items, the bosses whose splitters fit, the titan
     * multitool's any titan and any core); the blink's and the dash's range and cooldown per set stage, in their sets'
     * lines, and the Ascendant's up to stage V; the 2-piece bonuses as a worn pair gives them; each new ability's numbers
     * from its constants, in its own paragraph (the Afterimage's and the rift's gaps among them, the open sky by day too);
     * the key each text names as the press that sets its ability off; the sentinels one command calls and the seals a
     * wearer holds, as counted.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CODEX)
    public static void theEvolutionChapterSaysTheCodesNumbers(GameTestHelper h) {
        Map<String, String> enL = GuideTests.langFile("en_us"), deL = GuideTests.langFile("de_de");
        List<String> problems = new ArrayList<>();
        formats(problems, enL, deL, "intro.keys.text", "evolution.intro", "evolution.resonance.text", "evolution.complete.text",
                "evolution.complete.list", "evolution.complete.five", "evolution.complete.reset", "evolution.pairs.text", "evolution.sets.text",
                "titans.armor.stages", "empire.armor.stages", "stars.armor.stages", "abyss.armor.stages", "ascendant.powers.stages");

        // evolution.resonance.text: what each stage needs
        int[] need = {600, 1800, 4000, 8000};
        String resE = one(enL, "evolution.resonance.text"), resD = one(deL, "evolution.resonance.text");
        for (int st = 1; st <= 4; st++) {
            int r = Stages.required(StageFiveTests.at(Empire.HELMET.get(), st, 0));
            CoreTests.eq(h, need[st - 1], r, "the code's resonance at stage " + st);
            need(problems, resE, "English resonance", (st == 1 ? "Stage II needs " : "stage " + ROMAN[st - 1] + " ") + en(r));
            need(problems, resD, "German resonance", "Stufe " + ROMAN[st - 1] + (st == 1 ? " braucht " : " ") + de(r));
        }

        // evolution.intro's second paragraph: the stage ward per piece and per full set, past the armour cap
        double cap = ((RangedAttribute) Attributes.ARMOR.value()).getMaxValue();
        double w4 = pct(StageValues.ward(4)), w5 = pct(StageValues.ward(5)), set4 = pct(4 * StageValues.ward(4)), set5 = pct(4 * StageValues.ward(5));
        for (int st = 1; st <= 3; st++) CoreTests.eq(h, 0.0, StageValues.ward(st), "the text's \"stages IV and V\": no ward at stage " + st);
        need(problems, paragraph(one(enL, "evolution.intro"), "Stages IV and V"), "English stage ward",
                "every piece at stage IV takes " + en(w4) + "%% off incoming damage, at stage V " + en(w5) + "%% (a full set " + en(set4) + "%% / " + en(set5) + "%%)",
                "the game's armor cap of " + en(cap) + ", which every full set reaches by stage III");
        need(problems, paragraph(one(deL, "evolution.intro"), "Stufe IV und V"), "German stage ward",
                "Jedes Teil auf Stufe IV nimmt " + de(w4) + " %% vom erlittenen Schaden, auf Stufe V " + de(w5) + " %% (ein volles Set " + de(set4) + " %% / " + de(set5) + " %%)",
                "Rüstungsgrenze von " + de(cap) + " hinaus, die jedes volle Set schon auf Stufe III erreicht");
        ServerPlayer wearer = h.makeMockServerPlayerInLevel();
        try {
            Item[][] sets = {{Titans.HELMET.get(), Titans.CHESTPLATE.get(), Titans.LEGGINGS.get(), Titans.BOOTS.get()},
                    {Empire.HELMET.get(), Empire.CHESTPLATE.get(), Empire.LEGGINGS.get(), Empire.BOOTS.get()},
                    {Stars.HELMET.get(), Stars.CHESTPLATE.get(), Stars.LEGGINGS.get(), Stars.BOOTS.get()},
                    {Abyss.VOID_HELMET.get(), Abyss.VOID_CHESTPLATE.get(), Abyss.VOID_LEGGINGS.get(), Abyss.VOID_BOOTS.get()},
                    {Abyss.ASC_HELMET.get(), Abyss.ASC_CHESTPLATE.get(), Abyss.ASC_LEGGINGS.get(), Abyss.ASC_BOOTS.get()}};
            for (Item[] set : sets) {
                StageFiveTests.wearAt(wearer, 3, set);
                BenchGear.applyEquipment(wearer);
                GearScoreTests.near(h, cap, wearer.getAttributeValue(Attributes.ARMOR), 1e-9, "the text's \"every full set reaches it by stage III\": " + set[0]);
            }
        } finally {
            CoreTests.removePlayers(h, wearer);
        }

        // evolution.complete.list: each set's paragraph, its last clause stage IV's materials; evolution.complete.five: stage V's
        int[] t4 = counts(Titans.HELMET.get(), Element.FROST, 3), i4 = counts(Empire.HELMET.get(), null, 3), s4 = counts(Stars.HELMET.get(), null, 3),
                v4 = counts(Abyss.VOID_HELMET.get(), null, 3), a4 = counts(Abyss.ASC_HELMET.get(), null, 3);
        int[] t5 = counts(Titans.HELMET.get(), Element.FROST, 4), i5 = counts(Empire.HELMET.get(), null, 4), s5 = counts(Stars.HELMET.get(), null, 4),
                v5 = counts(Abyss.VOID_HELMET.get(), null, 4), a5 = counts(Abyss.ASC_HELMET.get(), null, 4);
        CoreTests.eq(h, List.of(2, 3, 2, 2, 3, 3, 3, 3, 3, 3), List.of(t4.length, i4.length, s4.length, v4.length, a4.length,
                t5.length, i5.length, s5.length, v5.length, a5.length), "the slots of stage IV and V per set");
        // ... and what each slot takes, as the texts name it: the items, and the bosses whose splitters fit
        String spark = id(Ascendant.SPARK_OF_THE_FIRST.get()), trialStar = id(TrialItems.TRIAL_STAR.get()), frostCore = id(Titans.CORES.get(Element.FROST).get());
        String[] anyCore = Arrays.stream(Element.values()).map(e -> id(Titans.CORES.get(e).get())).toArray(String[]::new);
        String[] anyTitan = Stream.of("frost_titan", "tide_titan", "storm_titan", "magma_titan").map(b -> "splitter of " + b).toArray(String[]::new);
        Item multitool = Weapons.get(SetId.TITAN, WeaponKind.MULTITOOL).get();
        Map<String, List<List<String>>> costs = new java.util.LinkedHashMap<>(); // what: {the text's slots, EvolutionCosts' slots}
        costs.put("Titan stage IV: splitters of the element's titan, cores of the element", List.of(
                List.of(slot(t4[0], "splitter of frost_titan"), slot(t4[1], frostCore)), slots(Titans.HELMET.get(), Element.FROST, 3)));
        costs.put("the titan multitool's stage IV: any titan's splitters, any cores", List.of(
                List.of(slot(2, anyTitan), slot(2, anyCore)), slots(multitool, null, 3)));
        costs.put("Imperial stage IV", List.of(List.of(slot(i4[0], "splitter of sentinel_construct", "splitter of ender_colossus"),
                slot(i4[1], id(Empire.COLOSSUS_CORE.get())), slot(i4[2], id(Empire.IMPERIAL_PLATING.get()))), slots(Empire.HELMET.get(), null, 3)));
        costs.put("Stellar stage IV: one of the three Celestials", List.of(List.of(slot(s4[0], "splitter of astral_seraph", "splitter of nebula_leviathan",
                "splitter of sun_herald"), slot(s4[1], id(Stars.STAR_CORE.get()))), slots(Stars.HELMET.get(), null, 3)));
        costs.put("Void stage IV", List.of(List.of(slot(v4[0], "splitter of void_sovereign"), slot(v4[1], id(Abyss.PRIMORDIAL_CORE.get()))),
                slots(Abyss.VOID_HELMET.get(), null, 3)));
        costs.put("Ascendant stage IV", List.of(List.of(slot(a4[0], "splitter of first_ascendant"), slot(a4[1], id(Abyss.PRIMORDIAL_CORE.get())),
                slot(a4[2], id(Stars.STAR_CORE.get()))), slots(Abyss.ASC_HELMET.get(), null, 3)));
        costs.put("Titan stage V: cores of the piece's element", List.of(List.of(slot(1, spark), slot(1, trialStar), slot(t5[2], frostCore)),
                slots(Titans.HELMET.get(), Element.FROST, 4)));
        costs.put("the titan multitool's stage V: any two cores", List.of(List.of(slot(1, spark), slot(1, trialStar), slot(2, anyCore)), slots(multitool, null, 4)));
        costs.put("Imperial stage V", List.of(List.of(slot(1, spark), slot(1, trialStar), slot(i5[2], id(Empire.COLOSSUS_CORE.get()))),
                slots(Empire.HELMET.get(), null, 4)));
        costs.put("Stellar stage V", List.of(List.of(slot(1, spark), slot(1, trialStar), slot(s5[2], id(Stars.STAR_CORE.get()))), slots(Stars.HELMET.get(), null, 4)));
        costs.put("Void stage V", List.of(List.of(slot(1, spark), slot(1, trialStar), slot(v5[2], id(Abyss.PRIMORDIAL_CORE.get()))),
                slots(Abyss.VOID_HELMET.get(), null, 4)));
        costs.put("Ascendant stage V", List.of(List.of(slot(1, spark), slot(1, trialStar), slot(a5[2], id(Empire.DRAGON_HEART.get()))),
                slots(Abyss.ASC_HELMET.get(), null, 4)));
        costs.forEach((what, both) -> {
            if (!both.get(0).equals(both.get(1))) problems.add(what + ": the texts name " + both.get(0) + ", EvolutionCosts has " + both.get(1));
        });
        String listE = one(enL, "evolution.complete.list"), listD = one(deL, "evolution.complete.list");
        need(problems, paragraph(listE, "Titan ("), "English Titan stage IV",
                "then " + n(t4[0], false) + " Ascension Splitters of the titan of that element and " + n(t4[1], false) + " cores");
        need(problems, paragraph(listE, "Imperial ("), "English Imperial stage IV", n(i4[0], false) + " splitters of the Sentinel Construct or of the Ender Colossus, "
                + n(i4[1], false) + " Colossus Core and " + n(i4[2], false) + " Plating");
        need(problems, paragraph(listE, "Stellar ("), "English Stellar stage IV",
                n(s4[0], false) + " splitters of one of the three Celestials and " + n(s4[1], false) + " Star Core");
        need(problems, paragraph(listE, "Void ("), "English Void stage IV", n(v4[0], false) + " splitters of the Void Sovereign and " + n(v4[1], false) + " Primordial Core");
        need(problems, paragraph(listE, "Ascendant ("), "English Ascendant stage IV", n(a4[0], false) + " splitters of the First Ascendant, "
                + n(a4[1], false) + " Primordial Core and " + n(a4[2], false) + " Star Core");
        need(problems, paragraph(listD, "Titan ("), "German Titan stage IV",
                "danach " + n(t4[0], true) + " Aufstiegssplitter des Titanen dieses Elements und " + n(t4[1], true) + " Kerne");
        need(problems, paragraph(listD, "Imperial ("), "German Imperial stage IV", n(i4[0], true) + " Aufstiegssplitter des Wächterkonstrukts oder des Ender-Kolosses, "
                + n(i4[1], true) + " Kolosskern und " + n(i4[2], true) + " Platten");
        need(problems, paragraph(listD, "Stellar ("), "German Stellar stage IV",
                n(s4[0], true) + " Aufstiegssplitter eines der drei Himmlischen und " + n(s4[1], true) + " Sternkern");
        need(problems, paragraph(listD, "Leere ("), "German Void stage IV", n(v4[0], true) + " Aufstiegssplitter des Leerenherrschers und " + n(v4[1], true) + " Urkern");
        need(problems, paragraph(listD, "Aufgestiegen ("), "German Ascendant stage IV", n(a4[0], true) + " Aufstiegssplitter des Ersten Aufgestiegenen, "
                + n(a4[1], true) + " Urkern und " + n(a4[2], true) + " Sternkern");
        String fiveE = one(enL, "evolution.complete.five"), fiveD = one(deL, "evolution.complete.five");
        need(problems, fiveE, "English stage V", n(i5[0], false) + " Spark of the First", n(i5[1], false) + " Trial Star",
                n(t5[2], false) + " cores of the piece's element (Titan", n(i5[2], false) + " Colossus Core (Imperial)", n(s5[2], false) + " Star Core (Stellar)",
                n(v5[2], false) + " Primordial Core (Void)", n(a5[2], false) + " Dragon Heart (Ascendant)");
        need(problems, fiveD, "German stage V", n(i5[0], true) + " Funke des Ersten", n(i5[1], true) + " Prüfungsstern",
                n(t5[2], true) + " Kerne vom Element des Teils (Titan", n(i5[2], true) + " Kolosskern (Imperial)", n(s5[2], true) + " Sternkern (Stellar)",
                n(v5[2], true) + " Urkern (Leere)", n(a5[2], true) + " Drachenherz (Aufgestiegen)");
        // evolution.complete.reset: an upgrade into the next set starts over at stage I, and the station says so first
        need(problems, one(enL, "evolution.complete.reset"), "English upgrade warning", "starts its evolution over at stage I", "the station warns you");
        need(problems, one(deL, "evolution.complete.reset"), "German upgrade warning", "beginnt seine Entwicklung wieder auf Stufe I", "die Station warnt dich");

        // evolution.sets.text: the blink in the Imperial line, the dash in the Void line, per set stage
        String setsE = one(enL, "evolution.sets.text"), setsD = one(deL, "evolution.sets.text");
        String impE = paragraph(setsE, "Imperial:"), impD = paragraph(setsD, "Imperial:"), voidE = paragraph(setsE, "Void:"), voidD = paragraph(setsD, "Leere:");
        for (int st = 2; st <= 5; st++) {
            String r = ROMAN[st - 2];
            need(problems, impE, "English blink", r + (st == 2 ? " blink " : " ") + en(ImperialAbilities.range(st)) + (st == 2 ? " blocks" : "") + " every "
                    + en(ImperialAbilities.cooldown(st) / 20.0) + " s");
            need(problems, impD, "German blink", r + (st == 2 ? " Blink " : " ") + de(ImperialAbilities.range(st)) + (st == 2 ? " Blöcke" : "") + " alle "
                    + de(ImperialAbilities.cooldown(st) / 20.0) + " s");
            need(problems, voidE, "English dash", r + (st == 2 ? " dash every " : " every ") + en(VoidAbilities.dashCooldown(st) / 20.0) + " s");
            need(problems, voidD, "German dash", r + (st == 2 ? " Sprint alle " : " alle ") + de(VoidAbilities.dashCooldown(st) / 20.0) + " s");
        }
        // the Ascendant's blink and dash run on its own set stage, up to the last (AscendantAbilities holds the Imperial and Void abilities)
        need(problems, paragraph(setsE, "Ascendant:"), "English Ascendant blink and dash", "a farther blink and a faster dash with each stage up to stage "
                + ROMAN[Stages.MAX_STAGE - 2]);
        need(problems, paragraph(setsD, "Aufgestiegen:"), "German Ascendant blink and dash", "mit jeder Stufe bis Stufe " + ROMAN[Stages.MAX_STAGE - 2]
                + " ein weiterer Blink und ein schnellerer Sprint");

        // evolution.pairs.text: the 2-piece bonuses as a worn pair gives them
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        double pairReach, pairHearts;
        try {
            double reach = p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), health = p.getAttributeValue(Attributes.MAX_HEALTH);
            TwoPieceTests.wear(p, "imperial", "helmet", "boots");
            ArmorSets.syncBonuses(p);
            pairReach = p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE) - reach;
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            TwoPieceTests.wear(p, "ascendant", "helmet", "boots");
            ArmorSets.syncBonuses(p);
            pairHearts = (p.getAttributeValue(Attributes.MAX_HEALTH) - health) / 2;
        } finally {
            CoreTests.removePlayers(h, p);
        }
        String pairsE = one(enL, "evolution.pairs.text"), pairsD = one(deL, "evolution.pairs.text");
        need(problems, pairsE, "English 2-piece", "Imperial: +" + en(pairReach) + " reach", "Ascendant: +" + en(pairHearts) + " hearts");
        need(problems, pairsD, "German 2-piece", "Imperial: +" + de(pairReach) + " Reichweite", "Aufgestiegen: +" + de(pairHearts) + " Herzen");

        // each set's stage IV and V paragraph, its numbers in their own words
        CoreTests.eq(h, 20, TitanAbilities.STRIDE_GAP, "the text's \"once a second\"");
        CoreTests.eq(h, 2 * StellarAbilities.STAR_GAP, StellarAbilities.STAR_GAP_DAY, "the text's \"half as often\"");
        need(problems, one(enL, "titans.armor.stages"), "English Titan",
                "(" + en(TitanAbilities.STRIDE_DAMAGE) + " damage and each element's touch within " + en(TitanAbilities.STRIDE_RADIUS) + " blocks, once a second)",
                en(TitanAbilities.PRIMAL_DAMAGE) + " damage within " + en(TitanAbilities.PRIMAL_RADIUS) + " blocks",
                "(every " + en(TitanAbilities.PRIMAL_COOLDOWN / 20.0) + " s)",
                "the tide pushes monsters away flat along the ground", "the tide's push flat along the ground and never on a boss");
        need(problems, one(deL, "titans.armor.stages"), "German Titan",
                "(" + de(TitanAbilities.STRIDE_DAMAGE) + " Schaden und die Wirkung jedes Elements im Umkreis von " + de(TitanAbilities.STRIDE_RADIUS) + " Blöcken, einmal pro Sekunde)",
                de(TitanAbilities.PRIMAL_DAMAGE) + " Schaden im Umkreis von " + de(TitanAbilities.PRIMAL_RADIUS) + " Blöcken",
                "(alle " + de(TitanAbilities.PRIMAL_COOLDOWN / 20.0) + " s)",
                "die Gezeiten stoßen Monster flach über den Boden weg", "der Stoß der Gezeiten flach über den Boden und nie gegen einen Boss");
        need(problems, one(enL, "empire.armor.stages"), "English Imperial", "at most one every " + en(ImperialAbilities.IMAGE_GAP / 20.0) + " s",
                "monsters within " + en(Afterimage.LURE_RADIUS) + " blocks", "instead of you for " + en(Afterimage.LIFE / 20.0) + " s",
                "for " + en(AlliedSentinel.LIFE / 20.0) + " s (every " + en(ImperialAbilities.COMMAND_COOLDOWN / 20.0) + " s)");
        need(problems, one(deL, "empire.armor.stages"), "German Imperial", "höchstens eines alle " + de(ImperialAbilities.IMAGE_GAP / 20.0) + " s",
                "Monster im Umkreis von " + de(Afterimage.LURE_RADIUS) + " Blöcken", "jagen es " + de(Afterimage.LIFE / 20.0) + " s lang statt dich",
                de(AlliedSentinel.LIFE / 20.0) + " s lang an deiner Seite kämpfen (alle " + de(ImperialAbilities.COMMAND_COOLDOWN / 20.0) + " s)");
        need(problems, one(enL, "stars.armor.stages"), "English Stellar", "(every " + en(StellarAbilities.STAR_GAP_DAY / 20.0) + " s at most), and as at night only under open sky",
                en(StellarAbilities.NOVA_DAMAGE) + " damage within " + en(StellarAbilities.NOVA_RADIUS) + " blocks",
                "blinded for " + en(StellarAbilities.NOVA_BLIND / 20.0) + " s", "every " + en(StellarAbilities.NOVA_COOLDOWN / 20.0) + " s)");
        need(problems, one(deL, "stars.armor.stages"), "German Stellar", "(höchstens alle " + de(StellarAbilities.STAR_GAP_DAY / 20.0) + " s), und wie nachts nur unter offenem Himmel",
                de(StellarAbilities.NOVA_DAMAGE) + " Schaden im Umkreis von " + de(StellarAbilities.NOVA_RADIUS) + " Blöcken",
                de(StellarAbilities.NOVA_BLIND / 20.0) + " s lang geblendet", "alle " + de(StellarAbilities.NOVA_COOLDOWN / 20.0) + " s)");
        need(problems, one(enL, "abyss.armor.stages"), "English Void", "pulls monsters in for " + en(VoidAbilities.RIFT_TICKS / 20.0) + " s",
                "at most one every " + en(VoidAbilities.RIFT_GAP / 20.0) + " s",
                "intangible for " + en(VoidAbilities.SHROUD_TICKS / 20.0) + " s", "with " + en(VoidAbilities.SHROUD_HEALTH * 100) + "%% of your max health",
                "once every " + en(VoidAbilities.SHROUD_COOLDOWN / 1200.0) + " minutes");
        need(problems, one(deL, "abyss.armor.stages"), "German Void", "der " + de(VoidAbilities.RIFT_TICKS / 20.0) + " s lang Monster hineinzieht",
                "höchstens einer alle " + de(VoidAbilities.RIFT_GAP / 20.0) + " s",
                de(VoidAbilities.SHROUD_TICKS / 20.0) + " s lang unverwundbar", "mit " + de(VoidAbilities.SHROUD_HEALTH * 100) + " %% deiner maximalen Lebenspunkte",
                "einmal alle " + de(VoidAbilities.SHROUD_COOLDOWN / 1200.0) + " Minuten");
        need(problems, one(enL, "ascendant.powers.stages"), "English Ascendant",
                "within " + en(AscendantAbilities.CROWN_RADIUS) + " blocks of you deal +" + en(Math.round((AscendantAbilities.CROWN_FACTOR - 1) * 100)) + "%% damage",
                "comes back " + en(AscendantAbilities.SEAL_RECHARGE / 20.0) + " s after");
        need(problems, one(deL, "ascendant.powers.stages"), "German Ascendant",
                "im Umkreis von " + de(AscendantAbilities.CROWN_RADIUS) + " Blöcken um dich verursachen +" + de(Math.round((AscendantAbilities.CROWN_FACTOR - 1) * 100)) + " %% Schaden",
                "kehrt " + de(AscendantAbilities.SEAL_RECHARGE / 20.0) + " s danach zurück");

        // the keys the texts name, as the code takes them (which press sets each ability off), and the counts they spell:
        // the sentinels one Imperial Command calls, the seals a stage V Ascendant wearer holds ready
        ServerPlayer k = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        List<AlliedSentinel> called = new ArrayList<>();
        int primalKey, commandKey, novaKey, seals;
        try {
            TitanStageTests.wearTitan(k, 5, Element.FROST, Element.TIDE, Element.STORM, Element.MAGMA);
            primalKey = firingKey(k, () -> PlayerFx.sentBy(k).size());
            ImperialStageTests.wearImperial(k, 5);
            commandKey = firingKey(k, () -> ImperialStageTests.alliesOf(h, AlliedSentinel.class, k).size());
            called.addAll(ImperialStageTests.alliesOf(h, AlliedSentinel.class, k));
            StellarStageTests.wearStellar(k, 5);
            novaKey = firingKey(k, () -> PlayerFx.sentBy(k).size());
            TitanStageTests.wearAscendant(k, 5);
            AscendantStageTests.tick(k);
            seals = Integer.bitCount(AscendantStageTests.seals(k));
        } finally {
            for (AlliedSentinel s : called) s.discard();
            CoreTests.removePlayers(h, k);
        }
        CoreTests.eq(h, List.of(mapping(primalKey)), keyArgs("titans.armor.stages"), "Primal Force's key in its paragraph");
        CoreTests.eq(h, List.of(mapping(commandKey)), keyArgs("empire.armor.stages"), "Imperial Command's key in its paragraph");
        CoreTests.eq(h, List.of(mapping(novaKey)), keyArgs("stars.armor.stages"), "the Supernova's key in its paragraph");
        CoreTests.eq(h, List.of(mapping(primalKey), mapping(commandKey), mapping(novaKey)), keyArgs("evolution.sets.text"),
                "the set stages' keys: Primal Force, Imperial Command, the Supernova");
        need(problems, one(enL, "empire.armor.stages"), "English sentinels", "calls " + word(called.size(), false) + " allied sentinel constructs");
        need(problems, one(deL, "empire.armor.stages"), "German sentinels", "ruft " + word(called.size(), true) + " verbündete Wächterkonstrukte");
        need(problems, impE, "English sentinels in the set stages", "calls " + word(called.size(), false) + " allied sentinels");
        need(problems, impD, "German sentinels in the set stages", "ruft " + word(called.size(), true) + " verbündete Wächter");
        need(problems, one(enL, "ascendant.powers.stages"), "English seals", word(seals, false) + " realm seals orbit you");
        need(problems, one(deL, "ascendant.powers.stages"), "German seals", capital(word(seals, true)) + " Reichssiegel umkreisen dich");
        CoreTests.eq(h, List.of(), problems, "the evolution texts against the code");
        h.succeed();
    }

    /**
     * The weapons chapter: every ability row I to V, each in its tier's paragraph with its clause's words, and the
     * resonance per stage of a weapon, as the code has them; the titan weapons' materials (a sword's stage IV checked); the swords' and
     * battleaxes' stage damage per weapon family (StageValues.weaponDamage): one row while every family has the same, else
     * each family's own, named as the chapter names the tiers.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CODEX)
    public static void theWeaponsEvolutionSaysTheCodesNumbers(GameTestHelper h) {
        Map<String, String> enL = GuideTests.langFile("en_us"), deL = GuideTests.langFile("de_de");
        List<String> problems = new ArrayList<>();
        formats(problems, enL, deL, "weapons.abilities.list", "weapons.abilities.multitool", "weapons.evolution.text", "weapons.evolution.gains");
        for (boolean german : new boolean[]{false, true}) {
            Map<String, String> lang = german ? deL : enL;
            String list = one(lang, "weapons.abilities.list"), tool = one(lang, "weapons.abilities.multitool"), text = one(lang, "weapons.evolution.text");
            String what = german ? "German" : "English";
            // each row in its own tier's paragraph, with the words of its clause (the Stellar damage row and Magma's burn
            // seconds are the same numbers, so is Frost's slow a possible storm row: a bare row could be found in another's)
            String titan = paragraph(list, german ? "Titan, je nach Element:" : "Titan, by element:"), imperial = paragraph(list, "Imperial:"),
                    stellar = paragraph(list, "Stellar:"), voidP = paragraph(list, german ? "Leere:" : "Void:");
            String frost = row(st -> WeaponAbilities.frostTicks(st) / 20.0, german), tide = row(WeaponAbilities::tideKnockback, german),
                    storm = row(st -> (double) WeaponAbilities.stormTargets(st), german),
                    share = row(st -> (double) Math.round(WeaponAbilities.stormShare(st) * 100), german),
                    magma = row(st -> (double) WeaponAbilities.magmaSeconds(st), german), range = row(st -> (double) WeaponAbilities.enderRange(st), german),
                    cooldown = row(st -> WeaponAbilities.enderCooldown(st) / 20.0, german), star = row(st -> (double) WeaponAbilities.starDamage(st), german),
                    pierce = row(st -> (double) Math.round(WeaponAbilities.voidPierce(st) * 100), german),
                    heal = row(st -> (double) Math.round(WeaponAbilities.voidHeal(st) * 100), german),
                    ore = row(st -> (double) WeaponAbilities.oreRadius(st), german);
            if (german) {
                need(problems, titan, "German Titan rows", "(Langsamkeit II, " + frost + " s)", "(+" + tide + ")", "auf " + storm + " Gegner",
                        "(" + share + " %% des Schadens)", "in Brand (" + magma + " s)");
                need(problems, imperial, "German Imperial rows", "bis zu " + range + " Blöcke", "(Abklingzeit " + cooldown + " s)");
                need(problems, stellar, "German Stellar row", "auf das Ziel: " + star + " Schaden");
                need(problems, voidP, "German Void rows", pierce + " %% jedes Treffers", "heilst " + heal + " %%");
                need(problems, tool, "German ore radius", "im Umkreis von " + ore + " Blöcken");
            } else {
                need(problems, titan, "English Titan rows", "(Slowness II, " + frost + " s)", "(+" + tide + ")", "arcs to " + storm + " enemies",
                        "for " + share + "%% of the damage", "burns (" + magma + " s)");
                need(problems, imperial, "English Imperial rows", "up to " + range + " blocks", "(cooldown " + cooldown + " s)");
                need(problems, stellar, "English Stellar row", "onto the target: " + star + " damage");
                need(problems, voidP, "English Void rows", pierce + "%% of each hit", "heal " + heal + "%%");
                need(problems, tool, "English ore radius", "within " + ore + " blocks");
            }
            // the resonance of a weapon's stages, read through a weapon
            for (int st = 1; st <= 4; st++) {
                int r = Stages.required(StageFiveTests.at(Weapons.get(SetId.IMPERIAL, WeaponKind.SWORD).get(), st, 0));
                need(problems, text, what + " resonance", german ? "Stufe " + ROMAN[st - 1] + (st == 1 ? " braucht " : " ") + de(r)
                        : (st == 1 ? "Stage II needs " : "stage " + ROMAN[st - 1] + " ") + en(r));
            }
            // the titan weapons' materials: the swords' and battleaxes' element, the multitool's exception (its slots are
            // checked against EvolutionCosts with the armor's, theEvolutionChapterSaysTheCodesNumbers)
            need(problems, text, what + " titan materials", german
                    ? "Titanenschwerter und -kampfäxte: Kerne ihres eigenen Elements und Aufstiegssplitter seines Titanen; das Titanen-Multiwerkzeug: beliebige Kerne und die Aufstiegssplitter eines beliebigen Titanen"
                    : "titan swords and battleaxes: cores of their own element and splitters of its titan; the titan multitool: any cores and any one titan's splitters");
        }
        // a titan sword takes its element's titan's splitters and cores at stage IV, as the armor does
        Item sword = Weapons.get(SetId.TITAN, WeaponKind.SWORD).get();
        CoreTests.eq(h, List.of(slot(2, "splitter of frost_titan"), slot(2, id(Titans.CORES.get(Element.FROST).get()))), slots(sword, Element.FROST, 3),
                "a frost titan sword's stage IV");
        // The stage damage per weapon family (decision D.2 as extended, the coordinator's decision R1).
        Map<SetId, String[]> names = Map.of(SetId.TITAN, new String[]{"Titan", "Titan"}, SetId.IMPERIAL, new String[]{"Imperial", "Imperial"},
                SetId.STELLAR, new String[]{"Stellar", "Stellar"}, SetId.VOID, new String[]{"Void", "Leere"}, SetId.ASCENDANT, new String[]{"Ascendant", "Aufstieg"});
        boolean alike = Arrays.stream(SetId.values()).map(EvolutionCodexTests::damageRow).distinct().count() == 1;
        String gainsE = one(enL, "weapons.evolution.gains"), gainsD = one(deL, "weapons.evolution.gains");
        for (SetId f : SetId.values()) {
            need(problems, gainsE, "English gains", alike ? damageRow(f) + " damage at stages II / III / IV / V" : names.get(f)[0] + " " + damageRow(f));
            need(problems, gainsD, "German gains", alike ? "Stufe II / III / IV / V " + damageRow(f) + " Schaden" : names.get(f)[1] + " " + damageRow(f));
        }
        CoreTests.eq(h, List.of(), problems, "the weapons' texts against the code");
        h.succeed();
    }
}
