package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossSummons;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.datagen.LangGenDe;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.guide.Guide;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.guide.GuideChapters;
import com.celestialascent.guide.NextStep;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The codex: given once, its next step follows the ladder, and every recipe it shows really exists. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GuideTests {
    private GuideTests() {}

    @GameTest(template = CoreTests.FLOOR)
    public static void codexIsGivenOnce(GameTestHelper h) {
        // Creating the mock player logs it in, which already hands out the codex.
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        h.assertTrue(p.getData(Guide.RECEIVED), "login marks the codex as given");
        CoreTests.eq(h, 1, p.getInventory().countItem(Guide.CODEX.get()), "login put the codex in the inventory");
        h.assertTrue(!Guide.giveOnce(p), "logging in again gives nothing");
        CoreTests.eq(h, 1, p.getInventory().countItem(Guide.CODEX.get()), "still one codex");

        p.setData(Guide.RECEIVED, false);
        p.getInventory().clearContent();
        h.assertTrue(Guide.giveOnce(p), "a player who never had it gets one");
        CoreTests.eq(h, 1, p.getInventory().countItem(Guide.CODEX.get()), "exactly one codex");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void nextStepFollowsTheLadder(GameTestHelper h) {
        List<ResourceLocation> kills = new ArrayList<>();
        CoreTests.eq(h, NextStep.TITANS, NextStep.of(kills, false), "fresh player");
        kills.addAll(NextStep.TITAN_IDS.subList(0, 3));
        CoreTests.eq(h, NextStep.TITANS, NextStep.of(kills, false), "three titans are not enough");
        kills.add(NextStep.TITAN_IDS.get(3));
        CoreTests.eq(h, NextStep.DRAGON, NextStep.of(kills, false), "all titans");
        kills.add(NextStep.DRAGON_ID);
        CoreTests.eq(h, NextStep.EMPIRE, NextStep.of(kills, false), "dragon");
        kills.add(NextStep.COLOSSUS_ID);
        CoreTests.eq(h, NextStep.CELESTIALS, NextStep.of(kills, false), "colossus");
        kills.add(NextStep.CELESTIAL_IDS.get(0));
        CoreTests.eq(h, NextStep.CELESTIALS, NextStep.of(kills, false), "one celestial");
        kills.add(NextStep.CELESTIAL_IDS.get(1));
        CoreTests.eq(h, NextStep.HERALD, NextStep.of(kills, false), "both celestials");
        kills.add(NextStep.HERALD_ID);
        CoreTests.eq(h, NextStep.SOVEREIGN, NextStep.of(kills, false), "herald");
        kills.add(NextStep.SOVEREIGN_ID);
        CoreTests.eq(h, NextStep.ASCEND, NextStep.of(kills, false), "every boss");
        CoreTests.eq(h, NextStep.DONE, NextStep.of(kills, true), "wearing Ascendant armor");

        for (NextStep step : NextStep.values()) {
            GuideBook.Chapter c = GuideChapters.byId(step.chapter);
            h.assertTrue(c != null, step + " points at a missing chapter " + step.chapter);
            if (step.anchor != null) {
                boolean found = c.elements().stream().anyMatch(e -> e instanceof GuideBook.Anchor a && a.id().equals(step.anchor));
                h.assertTrue(found, step + " points at a missing anchor " + step.anchor);
            }
        }
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void codexRecipesExist(GameTestHelper h) {
        var recipes = h.getLevel().getRecipeManager();
        int stations = 0, crafts = 0;
        for (GuideBook.Chapter c : GuideChapters.ALL) {
            for (GuideBook.Element e : c.elements()) {
                if (e instanceof GuideBook.Crafting cr) {
                    h.assertTrue(recipes.byKey(cr.recipe()).isPresent(), "crafting recipe " + cr.recipe() + " in chapter " + c.id());
                    crafts++;
                } else if (e instanceof GuideBook.Station st) {
                    ItemStack base = new ItemStack(st.base().get());
                    List<ItemStack> mats = st.mats().stream().map(m -> new ItemStack(m.item().get(), m.count())).toList();
                    var recipe = st.type().get().find(base, mats);
                    h.assertTrue(recipe != null, "station " + st.type().get().id + " accepts " + base.getItem() + " + " + mats);
                    ItemStack out = recipe.result().apply(base.copy());
                    CoreTests.eq(h, st.result().get().asItem(), out.getItem(), "station result in chapter " + c.id());
                    stations++;
                }
            }
        }
        h.assertTrue(crafts >= 15 && stations >= 8, "codex shows recipes (" + crafts + " crafting, " + stations + " station)");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void codexTextIsComplete(GameTestHelper h) {
        var strings = GuideBook.strings();
        for (var e : strings.entrySet()) {
            String[] v = e.getValue();
            h.assertTrue(!v[0].isBlank() && !v[1].isBlank(), "text in both languages: " + e.getKey());
            CoreTests.eq(h, LangGenDe.argCount(v[0]), LangGenDe.argCount(v[1]), "same arguments in both languages: " + e.getKey());
        }
        Set<String> seen = new java.util.HashSet<>();
        for (GuideBook.Chapter c : GuideChapters.ALL) {
            h.assertTrue(seen.add(c.id()), "unique chapter id " + c.id());
            for (GuideBook.Element e : c.elements()) {
                if (e instanceof GuideBook.Text t) {
                    CoreTests.eq(h, t.args().size(), LangGenDe.argCount(strings.get(t.key())[0]), "argument count of " + t.key());
                }
            }
        }
        h.succeed();
    }

    /** The generated language file for {@code lang} (en_us, de_de), as datagen wrote it: key to text. */
    static Map<String, String> langFile(String lang) {
        String path = "/assets/" + CelestialAscent.MODID + "/lang/" + lang + ".json";
        try (var in = GuideTests.class.getResourceAsStream(path)) {
            if (in == null) return Map.of();
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, String> out = new HashMap<>();
            for (var e : json.entrySet()) out.put(e.getKey(), e.getValue().getAsString());
            return out;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /**
     * The Boss Fights chapter: it exists, comes after Getting Started and before the first boss chapter, every one of its
     * strings is in both generated language files with real text (not missing, not the key, not left in English), and
     * its numbers are the ones the fight code uses, as are the JEI exhaustion line's.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void bossFightsChapter(GameTestHelper h) {
        GuideBook.Chapter c = GuideChapters.byId("boss_fights");
        h.assertTrue(c != null, "the codex has a boss_fights chapter");
        List<String> order = GuideChapters.ALL.stream().map(GuideBook.Chapter::id).toList();
        int at = order.indexOf("boss_fights");
        h.assertTrue(at > order.indexOf("intro") && at < order.indexOf("titans"),
                "boss_fights comes after Getting Started and before the first boss chapter: " + order);

        // Every key of the chapter (and the titans chapter's pointer to it, and the JEI lines), in both generated files.
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        h.assertTrue(!en.isEmpty() && !de.isEmpty(), "generated en_us and de_de language files on the classpath");
        List<String> keys = new ArrayList<>();
        keys.add(c.titleKey());
        for (GuideBook.Element e : c.elements()) {
            if (e instanceof GuideBook.Heading hd) keys.add(hd.key());
            else if (e instanceof GuideBook.Text t) keys.add(t.key());
        }
        h.assertTrue(keys.size() >= 15, "the chapter has its sections, got " + keys.size() + " strings");
        keys.add(GuideBook.PREFIX + "titans.fight.rules");
        keys.add("jei.celestialascent.minions");
        keys.add("jei.celestialascent.exhaustion");
        var strings = GuideBook.strings();
        for (String key : keys) {
            String e = en.get(key), d = de.get(key);
            h.assertTrue(e != null && !e.isBlank() && !e.equals(key), "English text for " + key + " (run runData?)");
            h.assertTrue(d != null && !d.isBlank() && !d.equals(key), "German text for " + key + " (run runData?)");
            h.assertTrue(!e.equals(d), "German differs from English: " + key);
            String[] codex = strings.get(key);
            if (codex != null) {
                CoreTests.eq(h, codex[0], e, "en_us is up to date for " + key);
                CoreTests.eq(h, codex[1], d, "de_de is up to date for " + key);
            }
        }

        // The numbers mirror the code (CelestialBoss, BossAi, GroundedEffect): change both together.
        String p = GuideBook.PREFIX + "boss_fights.";
        String exhaustion = en.get(p + "exhaustion.text");
        int poise = Math.round(CelestialBoss.POISE_SHARE * 100), bonus = Math.round((CelestialBoss.STAGGER_DAMAGE - 1) * 100);
        String window = seconds(CelestialBoss.POISE_WINDOW), reel = seconds(CelestialBoss.STAGGER_TICKS);
        for (String part : List.of(poise + "%% of its health within " + window + " seconds", "for " + reel + " seconds", bonus + "%% more damage")) {
            h.assertTrue(exhaustion.contains(part), "exhaustion text says \"" + part + "\": " + exhaustion);
        }
        String lockout = seconds(CelestialBoss.STAGGER_LOCKOUT);
        h.assertTrue(en.get(p + "exhaustion.tip").contains("once every " + lockout + " seconds"), "exhaustion lockout of " + lockout + " s");
        h.assertTrue(en.get(p + "minions.text").contains("more than " + CelestialBoss.MAX_MINIONS + " at once"), "minion cap " + CelestialBoss.MAX_MINIONS);
        String air = en.get(p + "cheese.air");
        int hearts = Math.round((GroundedEffect.MAX_FALL - 3) / 2);
        h.assertTrue(air.contains("for " + seconds(BossAi.GROUNDED_TICKS) + " seconds") && air.contains(hearts + " hearts"),
                "grounded for " + seconds(BossAi.GROUNDED_TICKS) + " s, a fall costs at most " + hearts + " hearts: " + air);
        String jei = en.get("jei.celestialascent.exhaustion");
        for (String part : List.of(poise + "%% of its health in " + window + " s", "reels " + reel + " s", "+" + bonus + "%%")) {
            h.assertTrue(jei.contains(part), "JEI exhaustion line says \"" + part + "\": " + jei);
        }
        h.succeed();
    }

    /** Ticks as seconds the way the texts write them: "3", "2.5". */
    private static String seconds(int ticks) {
        return ticks % 20 == 0 ? String.valueOf(ticks / 20) : String.valueOf(ticks / 20f);
    }

    /**
     * Recipe viewers show the creature that fights at a boss's side: the boss minion where it has one (the Frost Titan's
     * Frost Shardling), the Void Wraiths for the Void Sovereign, and nothing for a boss without either.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void shownMinionsMatchTheBosses(GameTestHelper h) {
        int checked = 0;
        for (BossSummons.Summon s : BossSummons.all()) {
            if (!(s.type().get().create(h.getLevel()) instanceof CelestialBoss b)) continue;
            EntityType<?> shown = b.shownMinion();
            if (b instanceof FrostTitan) {
                CoreTests.eq(h, Titans.FROST_SHARDLING.get(), shown, "the Frost Titan shows its Frost Shardling");
            } else if (b instanceof VoidSovereign) {
                CoreTests.eq(h, Abyss.VOID_WRAITH.get(), shown, "the Void Sovereign shows its Void Wraiths");
            }
            b.discard();
            checked++;
        }
        CoreTests.eq(h, 10, checked, "every boss of the mod was checked");
        h.succeed();
    }
}
