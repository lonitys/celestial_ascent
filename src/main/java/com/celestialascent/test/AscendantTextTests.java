package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.ElementsRealm;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.boss.BossSummons;
import com.celestialascent.datagen.LangGen;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.zenith.Realm;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * B3a's texts (decision J): the knight's and the Zenith's lines in both languages, JEI's view of his summon, the shadow's
 * hint.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantTextTests {
    private AscendantTextTests() {}

    static final String TEXTS = "b3a_texts";
    private static final int START = AscendantKitTests.START;
    private static final String SHADOW_HINT = "message.celestialascent.hint.void_shadow";
    /** Four blocks south of him: behind him (he faces north), out of his melee cones. */
    private static final Vec3 BEHIND = new Vec3(8.5, 2, 16.5);

    /**
     * Every key B3a's code builds: the knight's, the Zenith's, the two Codex lines B3a rewrote, the sigil's JEI page, and
     * C2's two socket lines of his splitter.
     */
    static final List<String> KEYS = List.of(
            // the knight: his name, his stages, his lines (SceneLines), his items, his constellation, his summon
            "entity.celestialascent.first_ascendant",
            "boss.celestialascent.first_ascendant.the",
            "boss.celestialascent.first_ascendant.epithet",
            "boss.celestialascent.first_ascendant.stage2",
            "boss.celestialascent.first_ascendant.stage3",
            "boss.celestialascent.first_ascendant.stage4",
            "boss.celestialascent.first_ascendant.stage5",
            "boss.celestialascent.first_ascendant.line.1",
            "boss.celestialascent.first_ascendant.line.2",
            "boss.celestialascent.first_ascendant.line.3",
            "boss.celestialascent.first_ascendant.line.4",
            "boss.celestialascent.first_ascendant.line.5",
            "boss.celestialascent.first_ascendant.line.6",
            "item.celestialascent.zenith_sigil",
            "item.celestialascent.spark_of_the_first",
            "tooltip.celestialascent.spark_of_the_first",
            "jei.celestialascent.info.spark_of_the_first",
            "constellation.celestialascent.crown",
            "jei.celestialascent.where.zenith",
            // his hints: the riposte, the blade's four elements, the pylons and the marked spots that stand in for them,
            // the constellations, the void holes and the void zones that stand in for them, the grasp, the shadow
            "message.celestialascent.hint.riposte_stance",
            "message.celestialascent.hint.blade_frost",
            "message.celestialascent.hint.blade_tide",
            "message.celestialascent.hint.blade_storm",
            "message.celestialascent.hint.blade_magma",
            "message.celestialascent.hint.ender_pylons",
            "message.celestialascent.hint.ender_marked",
            "message.celestialascent.hint.stars_constellation",
            "message.celestialascent.hint.void_holes",
            "message.celestialascent.hint.void_marked",
            "message.celestialascent.hint.void_grasp",
            SHADOW_HINT,
            // the bound sky and the fall rescue's damage type
            "message.celestialascent.zenith.sky_bound",
            "message.celestialascent.zenith.sky_free",
            "message.celestialascent.zenith.edge",
            "entity.celestialascent.realm_seal",
            "message.celestialascent.hint.seals",
            "message.celestialascent.hint.ascended",
            "death.attack.celestialascent.zenith_fall",
            // the Zenith's blocks
            "block.celestialascent.zenith_stone",
            "block.celestialascent.zenith_seam_stone",
            "block.celestialascent.zenith_bricks",
            "block.celestialascent.zenith_lamp",
            // the Zenith's run: its end, its beacon, the start's refusals (the shared ones under its prefix, then its own
            // terms), the arrival bar and the return
            "zenith.celestialascent.failed",
            "zenith.celestialascent.aborted",
            "zenith.celestialascent.left_arena",
            "zenith.celestialascent.beacon.confirm",
            "zenith.celestialascent.beacon.left",
            "zenith.celestialascent.refuse.off",
            "zenith.celestialascent.refuse.dead_or_spectating",
            "zenith.celestialascent.refuse.dimension",
            "zenith.celestialascent.refuse.away",
            "zenith.celestialascent.refuse.running",
            "zenith.celestialascent.refuse.in_run",
            "zenith.celestialascent.refuse.full",
            "zenith.celestialascent.refuse.arena",
            "zenith.celestialascent.refuse.not_worthy",
            "zenith.celestialascent.refuse.left_out",
            "zenith.celestialascent.refuse.tier",
            "zenith.celestialascent.refuse.sigil",
            "zenith.celestialascent.refuse.missing",
            "zenith.celestialascent.bar.arrival",
            "trial.celestialascent.bar.zenith",
            "zenith.celestialascent.return",
            // the Codex: the Ascension Altar's tip (his summoning block now) and the constellations' list (The Crown's line)
            "guide.celestialascent.ascension_tiers.choose.altar",
            "guide.celestialascent.constellations.list",
            // JEI: the Zenith Sigil's page
            "jei.celestialascent.info.zenith_sigil",
            // C2: his splitter's two socket powers
            "socket.celestialascent.first_ascendant.armor",
            "socket.celestialascent.first_ascendant.weapon");

    /** The one line whose German is its English: the arrival bar's "%s · %s s" (a name and seconds). */
    private static final Set<String> SAME_IN_GERMAN = Set.of("zenith.celestialascent.bar.arrival");
    private static final Pattern ARGUMENT = Pattern.compile("%(\\d+\\$)?[sd]");

    /**
     * Decision J: each of B3a's lines ({@link #KEYS}) exists in English and German, the German one of its own (but the
     * arrival bar's), both with the same arguments, the numbers by medium (German: a decimal comma, a space before %).
     * The list misses no line of his: every key in the English file that names him, the Zenith or his items
     * ("first_ascendant", "zenith", "spark_of_the_first", The Crown's) is on it, and so is every key
     * LangGen.firstAscendant() writes, his hints among them, whose keys name neither; so a line added to either gets
     * these checks too. The keys his code builds from its own constants are on it: a blade hint per element, the stage
     * names 2 to 5, and his six lines (SceneLines); the realm cards are gone. His echoes, the realms' minions, keep their
     * own names, each in both languages, the German one of its own.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS)
    public static void everyLineOfHisIsInBothLanguages(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        CoreTests.eq(h, 68, KEYS.size(), "the list's length");
        CoreTests.eq(h, KEYS.size(), Set.copyOf(KEYS).size(), "no key twice on the list");
        for (String key : KEYS) {
            String e = en.getOrDefault(key, ""), d = de.getOrDefault(key, "");
            h.assertFalse(e.isBlank(), "English for " + key + " (run runData?)");
            h.assertFalse(d.isBlank(), "German for " + key);
            if (!SAME_IN_GERMAN.contains(key)) h.assertFalse(e.equals(d), "German of its own for " + key + ": " + d);
            CoreTests.eq(h, arguments(e), arguments(d), "the same arguments in both languages: " + key);
            h.assertFalse(d.matches("(?s).*\\d\\.\\d.*") || d.matches("(?s).*\\d%.*"), "German numbers (a decimal comma, a space before %): " + key + ": " + d);
            h.assertFalse(e.matches("(?s).*\\d,\\d.*") || e.matches("(?s).*\\d %.*"), "English numbers (a decimal point, no space before %): " + key + ": " + e);
        }
        for (String key : en.keySet()) {
            if (key.contains("first_ascendant") || key.contains("zenith") || key.contains("spark_of_the_first")
                    || key.equals("constellation.celestialascent.crown")) {
                h.assertTrue(KEYS.contains(key), "on the list: " + key);
            }
        }
        List<String> his = LangGen.firstAscendantKeys();
        h.assertTrue(his.contains(SHADOW_HINT) && his.contains("message.celestialascent.hint.riposte_stance"), "LangGen.firstAscendant() writes his hints");
        for (String key : his) h.assertTrue(KEYS.contains(key), "on the list (LangGen.firstAscendant() writes it): " + key);
        // His lines (SceneLines): each scene's on the list; the realm cards are gone (the stage names stand on the card).
        for (int n = 1; n <= 6; n++) h.assertTrue(KEYS.contains("boss.celestialascent.first_ascendant.line." + n), "his line " + n);
        for (Realm r : Realm.values()) {
            h.assertFalse(en.containsKey("boss.celestialascent.first_ascendant.realm." + r.key()), "no realm card for " + r);
            h.assertFalse(de.containsKey("boss.celestialascent.first_ascendant.realm." + r.key()), "no German realm card for " + r);
        }
        for (ElementsRealm.Element el : ElementsRealm.Element.values()) {
            h.assertTrue(KEYS.contains("message.celestialascent.hint.blade_" + el.name().toLowerCase(Locale.ROOT)), "the blade's hint for " + el);
        }
        for (int stage = 2; stage <= 5; stage++) {
            h.assertTrue(KEYS.contains("boss.celestialascent.first_ascendant.stage" + stage), "the name of stage " + stage);
        }
        // His echoes are the realms' own minions under their own names, which his JEI page names in turn: each in both
        // languages, the German one of its own.
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        List<EntityType<?>> echoes = k.shownMinions();
        k.discard();
        h.assertFalse(echoes.isEmpty(), "his echoes are named");
        for (EntityType<?> echo : echoes) {
            String key = echo.getDescriptionId(), e = en.getOrDefault(key, ""), d = de.getOrDefault(key, "");
            h.assertFalse(e.isBlank() || d.isBlank(), "an echo's name in both languages: " + key);
            h.assertFalse(e.equals(d), "an echo's German name of its own: " + key + ": " + d);
        }
        h.succeed();
    }

    /**
     * Decision J: JEI's summon page has the Ascension Altar among its catalysts (the eleventh summoning block), every
     * summon's block is one of them; the Zenith Sigil's page quotes the roster's radius ({@link TrialStart#ROSTER_RADIUS})
     * in both languages, and its recipe is there (JEI shows it by itself).
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS)
    public static void jeiFindsTheZenithAtTheAscensionAltar(GameTestHelper h) {
        List<Item> catalysts = BossSummons.summoningBlocks().stream().map(ItemLike::asItem).toList();
        CoreTests.eq(h, 11, catalysts.size(), "ten summoning blocks and the Ascension Altar");
        h.assertTrue(catalysts.contains(Abyss.ASCENSION_ALTAR.get().asItem()), "the Ascension Altar summons the First Ascendant");
        for (BossSummons.Summon s : BossSummons.all()) {
            if (s.inputs().isEmpty()) continue; // the Ender Dragon: no block
            Item block = s.inputs().get(0).get().getItem();
            h.assertTrue(catalysts.contains(block), "the summon page's block is a catalyst: " + block);
        }
        // The sigil's page quotes the roster's radius from the code (B2a's numbers-from-code style, GuideTests).
        int radius = (int) TrialStart.ROSTER_RADIUS;
        CoreTests.eq(h, (double) radius, TrialStart.ROSTER_RADIUS, "a whole number of blocks");
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        String page = en.get("jei.celestialascent.info.zenith_sigil"), pageDe = de.get("jei.celestialascent.info.zenith_sigil");
        h.assertTrue(page.contains("everyone within " + radius + " blocks"), "the sigil's page quotes the roster's radius: " + page);
        h.assertTrue(pageDe.contains("im Umkreis von " + radius + " Blöcken"), "the German page quotes it too: " + pageDe);
        h.assertTrue(pageDe.contains("kostet ein Zenitsiegel"), "the German page names the sigil by its item's name: " + pageDe);
        var recipe = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "zenith_sigil"));
        h.assertTrue(recipe.isPresent(), "the Zenith Sigil's recipe (run runData?)");
        h.assertTrue(recipe.get().value().getResultItem(h.getLevel().registryAccess()).is(Ascendant.ZENITH_SIGIL.get()), "it makes a Zenith Sigil");
        h.succeed();
    }

    /**
     * Decision J ("dodge twice"): in the Void realm the shadow's line comes on the action bar with the first shadow each
     * player is near for, and only the first: Verdict's shadow brings it to p; Crown Strike's after it (it strikes: 11, 11,
     * 16 and 16 again) brings p nothing more, but brings it to a player who came after the first shadow, once. He stands
     * in the floor, as in the Void realm's shadow tests: both moves strike from where he stands. The late player stands
     * behind him, out of Crown Strike's cones.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS, timeoutTicks = 320)
    public static void theShadowIsAnnouncedOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, FirstAscendant.VOID);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        float[] before = {0};
        ServerPlayer[] late = {null};
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 0, TrialTestKit.receivedCount(p, SHADOW_HINT, true), "no shadow yet, no line");
            k.forceAttack("verdict", p);
        });
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.VERDICT_ACTIVE + 2,
                () -> CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, SHADOW_HINT, true), "his first shadow is announced"));
        int crown = START + FirstAscendant.VERDICT_WINDUP + VoidRealm.SHADOW_DELAY + 20;
        h.runAfterDelay(crown, () -> {
            Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(AscendantKitTests.AT)); // back where he started: Verdict leapt to p
            k.moveTo(at.x, at.y, at.z, 180, 0);
            late[0] = AscendantKitTests.victim(h, BEHIND); // comes after the first shadow
            CoreTests.eq(h, 0, TrialTestKit.receivedCount(late[0], SHADOW_HINT, true), "the late player has seen no shadow yet");
            before[0] = dealt[0];
            k.forceAttack("crown_combo", p);
        });
        // Forced on that tick, his attack's tick 0 comes on the next: the last strike on CROWN_WINDUP + 2 x STRIKE_EVERY.
        h.runAfterDelay(crown + FirstAscendant.CROWN_WINDUP + 2 * FirstAscendant.STRIKE_EVERY + VoidRealm.SHADOW_DELAY + 5, () -> {
            float strikes = AscendantDamage.CROWN_1_P4 + AscendantDamage.CROWN_2_P4 + 2 * AscendantDamage.CROWN_3_P4;
            AscendantKitTests.near(h, before[0] + strikes, dealt[0], "the three strikes and the last one's shadow: a second shadow fell");
            CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, SHADOW_HINT, true), "announced once to p, not at every shadow");
            CoreTests.eq(h, 1, TrialTestKit.receivedCount(late[0], SHADOW_HINT, true), "announced to the player who came later, with the first shadow they were near for");
            h.succeed();
        });
    }

    /** The arguments of a line (%s, %1$s, %d), sorted: both languages must take the same. */
    private static List<String> arguments(String line) {
        List<String> out = new ArrayList<>();
        Matcher m = ARGUMENT.matcher(line);
        while (m.find()) out.add(m.group());
        Collections.sort(out);
        return out;
    }
}
