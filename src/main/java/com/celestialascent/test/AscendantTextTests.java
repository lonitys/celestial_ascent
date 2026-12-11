package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.ElementsRealm;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.boss.BossSummons;
import com.celestialascent.zenith.Realm;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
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

    /** Every key B3a's code builds: the knight's, the Zenith's, the two Codex lines B3a rewrote, the sigil's JEI page. */
    static final List<String> KEYS = List.of(
            // the knight: his name, his stages, his realm cards, his items, his constellation, his summon
            "entity.celestialascent.first_ascendant",
            "boss.celestialascent.first_ascendant.the",
            "boss.celestialascent.first_ascendant.epithet",
            "boss.celestialascent.first_ascendant.stage2",
            "boss.celestialascent.first_ascendant.stage3",
            "boss.celestialascent.first_ascendant.stage4",
            "boss.celestialascent.first_ascendant.stage5",
            "boss.celestialascent.first_ascendant.realm.elements",
            "boss.celestialascent.first_ascendant.realm.ender",
            "boss.celestialascent.first_ascendant.realm.stars",
            "boss.celestialascent.first_ascendant.realm.void",
            "item.celestialascent.zenith_sigil",
            "item.celestialascent.spark_of_the_first",
            "tooltip.celestialascent.spark_of_the_first",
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
            "zenith.celestialascent.return",
            // the Codex: the Ascension Altar's tip (his summoning block now) and the constellations' list (The Crown's line)
            "guide.celestialascent.ascension_tiers.choose.altar",
            "guide.celestialascent.constellations.list",
            // JEI: the Zenith Sigil's page
            "jei.celestialascent.info.zenith_sigil");

    /** The one line whose German is its English: the arrival bar's "%s · %s s" (a name and seconds). */
    private static final Set<String> SAME_IN_GERMAN = Set.of("zenith.celestialascent.bar.arrival");
    private static final Pattern ARGUMENT = Pattern.compile("%(\\d+\\$)?[sd]");

    /**
     * Decision J: each of B3a's lines exists in English and German, the German one of its own, both with the same
     * arguments, the numbers by medium (German: a decimal comma, a space before %); every key of his or the Zenith's in
     * the file is on the list (a line added later gets these checks too), and the keys his code builds from its own
     * constants are on it. His echoes, the realms' minions, keep their own names, each in both languages.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS)
    public static void everyLineOfHisIsInBothLanguages(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        CoreTests.eq(h, 57, KEYS.size(), "the list's length");
        CoreTests.eq(h, KEYS.size(), Set.copyOf(KEYS).size(), "no key twice on the list");
        for (String key : KEYS) {
            String e = en.getOrDefault(key, ""), d = de.getOrDefault(key, "");
            h.assertFalse(e.isBlank(), "English for " + key + " (run runData?)");
            h.assertFalse(d.isBlank(), "German for " + key);
            if (!SAME_IN_GERMAN.contains(key)) h.assertFalse(e.equals(d), "German of its own for " + key + ": " + d);
            CoreTests.eq(h, arguments(e), arguments(d), "the same arguments in both languages: " + key);
            // "Evolution 2.0" is a version's name, not a number (the Spark's tooltip): left out of the number checks.
            String dn = d.replace("Evolution 2.0", ""), ep = e.replace("Evolution 2.0", "");
            h.assertFalse(dn.matches("(?s).*\\d\\.\\d.*") || dn.matches("(?s).*\\d%.*"), "German numbers (a decimal comma, a space before %): " + key + ": " + d);
            h.assertFalse(ep.matches("(?s).*\\d,\\d.*") || ep.matches("(?s).*\\d %.*"), "English numbers (a decimal point, no space before %): " + key + ": " + e);
        }
        for (String key : en.keySet()) {
            if (key.contains("first_ascendant") || key.contains("zenith") || key.contains("spark_of_the_first")
                    || key.equals("constellation.celestialascent.crown")) {
                h.assertTrue(KEYS.contains(key), "on the list: " + key);
            }
        }
        for (Realm r : Realm.values()) {
            h.assertTrue(KEYS.contains("boss.celestialascent.first_ascendant.realm." + r.key()), "the realm card of " + r);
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
     * summon's block is one of them, and the Zenith Sigil's recipe is there (JEI shows it by itself).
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
        var recipe = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "zenith_sigil"));
        h.assertTrue(recipe.isPresent(), "the Zenith Sigil's recipe (run runData?)");
        h.assertTrue(recipe.get().value().getResultItem(h.getLevel().registryAccess()).is(Ascendant.ZENITH_SIGIL.get()), "it makes a Zenith Sigil");
        h.succeed();
    }

    /**
     * Decision J ("dodge twice"): in the Void realm his first shadow is announced on the action bar, and only the first:
     * Verdict's shadow brings the line; Crown Strike's after it (it strikes: 11, 11, 16 and 16 again) brings none. He
     * stands in the floor, as in the Void realm's shadow tests: both moves strike from where he stands.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS, timeoutTicks = 320)
    public static void theShadowIsAnnouncedOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, FirstAscendant.VOID);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        float[] before = {0};
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 0, count(p, SHADOW_HINT), "no shadow yet, no line");
            k.forceAttack("verdict", p);
        });
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.VERDICT_ACTIVE + 2,
                () -> CoreTests.eq(h, 1, count(p, SHADOW_HINT), "his first shadow is announced"));
        int crown = START + FirstAscendant.VERDICT_WINDUP + VoidRealm.SHADOW_DELAY + 20;
        h.runAfterDelay(crown, () -> {
            Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(AscendantKitTests.AT)); // back where he started: Verdict leapt to p
            k.moveTo(at.x, at.y, at.z, 180, 0);
            before[0] = dealt[0];
            k.forceAttack("crown_combo", p);
        });
        // Forced on that tick, his attack's tick 0 comes on the next: the last strike on CROWN_WINDUP + 2 x STRIKE_EVERY.
        h.runAfterDelay(crown + FirstAscendant.CROWN_WINDUP + 2 * FirstAscendant.STRIKE_EVERY + VoidRealm.SHADOW_DELAY + 5, () -> {
            float strikes = AscendantDamage.CROWN_1_P4 + AscendantDamage.CROWN_2_P4 + 2 * AscendantDamage.CROWN_3_P4;
            AscendantKitTests.near(h, before[0] + strikes, dealt[0], "the three strikes and the last one's shadow: a second shadow fell");
            CoreTests.eq(h, 1, count(p, SHADOW_HINT), "announced once, not at every shadow");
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

    /** How many action-bar lines with this key a test player was sent (its connection keeps every packet). */
    static int count(ServerPlayer p, String key) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return -1;
        int n = 0;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && chat.overlay() && chat.content().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) n++;
        }
        return n;
    }
}
