package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossSummons;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.FightPace;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.datagen.LangGenDe;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.guide.Guide;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.guide.GuideChapters;
import com.celestialascent.guide.GuideUi;
import com.celestialascent.guide.NextStep;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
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
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void nextStepFollowsTheLadder(GameTestHelper h) {
        List<ResourceLocation> kills = new ArrayList<>();
        CoreTests.eq(h, NextStep.TITANS, NextStep.of(kills, false), "fresh player");
        // The armor (traded, or made in creative) and his kill skip no step of the ladder before them.
        CoreTests.eq(h, NextStep.TITANS, NextStep.of(List.of(), true), "the armor alone skips nothing");
        CoreTests.eq(h, NextStep.TITANS, NextStep.of(List.of(NextStep.FIRST_ASCENDANT_ID), false), "his kill alone skips nothing");
        CoreTests.eq(h, NextStep.TITANS, NextStep.of(List.of(NextStep.FIRST_ASCENDANT_ID), true), "his kill and the armor alone skip nothing");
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
        CoreTests.eq(h, NextStep.SOVEREIGN, NextStep.of(kills, true), "the armor worn before the Sovereign's kill: still the Sovereign");
        kills.add(NextStep.SOVEREIGN_ID);
        CoreTests.eq(h, NextStep.ASCEND, NextStep.of(kills, false), "every boss up to the Sovereign");
        CoreTests.eq(h, NextStep.FINALE, NextStep.of(kills, true), "wearing Ascendant armor: the First Ascendant");
        kills.add(NextStep.FIRST_ASCENDANT_ID);
        CoreTests.eq(h, NextStep.ASCEND, NextStep.of(kills, false), "his kill without the armor: forge it");
        CoreTests.eq(h, NextStep.DONE, NextStep.of(kills, true), "his kill and the armor: every constellation shines");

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
     * Every boss has three stages (CelestialBoss.STAGES), the Void Sovereign too: its codex text says so in both
     * languages (it said "four phases" from 1.x), and no codex text speaks of four phases.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void sovereignHasThreeStagesInTheCodex(GameTestHelper h) {
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        String key = GuideBook.PREFIX + "abyss.sovereign.text";
        h.assertTrue(en.getOrDefault(key, "").contains("three stages"), "the Sovereign's text, English: " + en.get(key));
        h.assertTrue(de.getOrDefault(key, "").contains("drei Stufen"), "the Sovereign's text, German: " + de.get(key));
        for (var e : en.entrySet()) {
            if (e.getKey().startsWith(GuideBook.PREFIX)) h.assertFalse(e.getValue().contains("four phases"), "four phases in " + e.getKey());
        }
        for (var e : de.entrySet()) {
            if (e.getKey().startsWith(GuideBook.PREFIX)) h.assertFalse(e.getValue().contains("vier Phasen"), "vier Phasen in " + e.getKey());
        }
        h.succeed();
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

        // The German texts, with German numbers: a decimal comma and a space before the percent sign ("2,5", "6 %").
        String dePoise = poise + " %%", deBonus = bonus + " %%";
        String deWindow = secondsDe(CelestialBoss.POISE_WINDOW), deReel = secondsDe(CelestialBoss.STAGGER_TICKS);
        String deExhaustion = de.get(p + "exhaustion.text");
        for (String part : List.of(dePoise + " seiner Lebenspunkte innerhalb von " + deWindow + " Sekunden", deReel + " Sekunden lang", deBonus + " mehr Schaden")) {
            h.assertTrue(deExhaustion.contains(part), "German exhaustion text says \"" + part + "\": " + deExhaustion);
        }
        String deTip = de.get(p + "exhaustion.tip");
        h.assertTrue(deTip.contains("höchstens alle " + secondsDe(CelestialBoss.STAGGER_LOCKOUT) + " Sekunden"), "German exhaustion lockout: " + deTip);
        h.assertTrue(de.get(p + "minions.text").contains("Mehr als " + CelestialBoss.MAX_MINIONS + " sind es nie"), "German minion cap");
        String deAir = de.get(p + "cheese.air");
        h.assertTrue(deAir.contains(secondsDe(BossAi.GROUNDED_TICKS) + " Sekunden lang") && deAir.contains(hearts + " Herzen"),
                "German grounded time and fall: " + deAir);
        String deJei = de.get("jei.celestialascent.exhaustion");
        for (String part : List.of(dePoise + " Leben in " + deWindow + " s", "taumelt " + deReel + " s", "+" + deBonus + " Schaden")) {
            h.assertTrue(deJei.contains(part), "German JEI exhaustion line says \"" + part + "\": " + deJei);
        }
        for (String text : List.of(deExhaustion, deTip, deAir, deJei)) {
            h.assertFalse(text.matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + text);
            h.assertFalse(text.matches("(?s).*\\d%.*"), "a space before the percent sign in German: " + text);
        }
        h.succeed();
    }

    /**
     * The Difficulty chapter (B1 spec §3): right after Boss Fights, every string in both generated language files, and its
     * numbers the ones the code uses (Preset, the default scalePerPlayer, GearScore, GearScaling, FightPace,
     * CelestialBoss.SCALING_EVERY and PARTICIPANT_RADIUS), in German with German numbers and the words of the config's
     * comments.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void difficultyChapter(GameTestHelper h) {
        GuideBook.Chapter c = GuideChapters.byId("difficulty");
        h.assertTrue(c != null, "the codex has a difficulty chapter");
        List<String> order = GuideChapters.ALL.stream().map(GuideBook.Chapter::id).toList();
        h.assertTrue(order.indexOf("difficulty") == order.indexOf("boss_fights") + 1, "right after Boss Fights: " + order);
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        List<String> keys = new ArrayList<>();
        keys.add(c.titleKey());
        for (GuideBook.Element e : c.elements()) {
            if (e instanceof GuideBook.Heading hd) keys.add(hd.key());
            else if (e instanceof GuideBook.Text t) keys.add(t.key());
        }
        var strings = GuideBook.strings();
        for (String key : keys) {
            String e = en.get(key), d = de.get(key);
            h.assertTrue(e != null && !e.isBlank() && !e.equals(key), "English text for " + key + " (run runData?)");
            h.assertTrue(d != null && !d.isBlank() && !d.equals(key), "German text for " + key + " (run runData?)");
            h.assertTrue(!e.equals(d), "German differs from English: " + key);
            CoreTests.eq(h, strings.get(key)[0], e, "en_us is up to date for " + key);
            CoreTests.eq(h, strings.get(key)[1], d, "de_de is up to date for " + key);
            // German numbers: a decimal comma and a space before the percent sign ("2,5", "40 %").
            h.assertFalse(d.matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + d);
            h.assertFalse(d.matches("(?s).*\\d%.*"), "a space before the percent sign in German: " + d);
        }
        String p = GuideBook.PREFIX + "difficulty.";
        double perPlayer = BossTuning.Globals.DEFAULT.scalePerPlayer();
        // "instead of 20 %" and Standard's 20 % are the config's default scalePerPlayer: the text can't drift from it.
        CoreTests.eq(h, perPlayer, com.celestialascent.core.ModConfig.BOSS_SCALE_PER_PLAYER.getDefault(), "the default scalePerPlayer the text names");
        String relaxedPlayer = pct(perPlayer * Preset.RELAXED.perPlayerFactor), finalePlayer = pct(perPlayer * Preset.FINALE.perPlayerFactor);
        String standardPlayer = pct(perPlayer * Preset.STANDARD.perPlayerFactor);
        String presets = en.get(p + "presets.list");
        for (String part : List.of(pct(Preset.RELAXED.health) + "%% health", pct(Preset.RELAXED.damage) + "%% damage",
                pct(Preset.RELAXED.attackPace - 1) + "%% more time between attacks",
                relaxedPlayer + "%% more health for each extra player instead of " + pct(perPlayer) + "%%",
                "Standard: the bosses as this book describes them, with " + standardPlayer + "%% more health for each extra player",
                pct(Preset.FINALE.health) + "%% health", pct(Preset.FINALE.damage) + "%% damage",
                pct(1 - Preset.FINALE.attackPace) + "%% less time between attacks",
                finalePlayer + "%% more health for each extra player instead of " + pct(perPlayer) + "%%", "\u2726")) {
            h.assertTrue(presets.contains(part), "presets text says \"" + part + "\": " + presets);
        }
        // The gear scaling's strength in words: off, half, full.
        CoreTests.eq(h, List.of(0.0, 0.5, 1.0), List.of(Preset.RELAXED.gearScaling, Preset.STANDARD.gearScaling, Preset.FINALE.gearScaling),
                "the presets' gear scaling the text describes as ignore, half strength, in full");
        CoreTests.eq(h, 0.0, Preset.RELAXED.minFightShare, "Relaxed has no minimum fight length, as the text says");
        for (String part : List.of("ignore your gear", "adapt to your gear at half strength", "adapt to your gear in full")) {
            h.assertTrue(presets.contains(part), "presets text says \"" + part + "\": " + presets);
        }
        String gear = en.get(p + "gear.text");
        for (String part : List.of("every " + seconds(CelestialBoss.SCALING_EVERY) + " seconds",
                "within " + (int) CelestialBoss.PARTICIPANT_RADIUS + " blocks",
                num(GearScaling.MAX_HEALTH) + " times its health", num(GearScaling.MAX_DAMAGE) + " times its damage")) {
            h.assertTrue(gear.contains(part), "gear text says \"" + part + "\": " + gear);
        }
        String score = en.get(p + "gear.score");
        h.assertTrue(score.contains("at most " + num(GearScore.MAX_HITS_PER_SECOND) + " hits a second"), "hits a second: " + score);
        String net = en.get(p + "net.text");
        for (String part : List.of(pct(Preset.STANDARD.minFightShare) + "%%", pct(Preset.FINALE.minFightShare) + "%%",
                "in any " + seconds(FightPace.WINDOW) + " seconds")) {
            h.assertTrue(net.contains(part), "safety net text says \"" + part + "\": " + net);
        }

        // German, with the words of the config's comments and the chat line.
        String dePresets = de.get(p + "presets.list"), deGear = de.get(p + "gear.text"), deNet = de.get(p + "net.text");
        for (String part : List.of(pct(Preset.RELAXED.health) + " %% Lebenspunkte", pct(Preset.RELAXED.damage) + " %% Schaden",
                pct(Preset.RELAXED.attackPace - 1) + " %% mehr Zeit",
                relaxedPlayer + " %% mehr Lebenspunkte statt " + pct(perPlayer) + " %%",
                "mit " + standardPlayer + " %% mehr Lebenspunkten für jeden weiteren Spieler",
                pct(Preset.FINALE.health) + " %% Lebenspunkte", pct(Preset.FINALE.damage) + " %% Schaden",
                pct(1 - Preset.FINALE.attackPace) + " %% weniger Zeit",
                finalePlayer + " %% mehr Lebenspunkte statt " + pct(perPlayer) + " %%", "\u2726",
                "Entspannt:", "Standard:", "Modpack-Finale:", "Bosse achten nicht auf die Ausrüstung",
                "passen sich mit halber Stärke an die Ausrüstung an", "schätzen die Ausrüstung voll ein", "keine Mindestkampfdauer")) {
            h.assertTrue(dePresets.contains(part), "German presets text says \"" + part + "\": " + dePresets);
        }
        h.assertTrue(de.get(p + "intro").contains("Schwierigkeitsstufe"), "German intro names the Schwierigkeitsstufe: " + de.get(p + "intro"));
        // Getting Started's group paragraph names Standard's health per extra player too.
        String team = en.get(GuideBook.PREFIX + "intro.bosses.team"), deTeam = de.get(GuideBook.PREFIX + "intro.bosses.team");
        h.assertTrue(team.contains(standardPlayer + "%% more health for each extra player"), "the group paragraph's health per player: " + team);
        h.assertTrue(deTeam.contains("für jeden weiteren Spieler in der Nähe " + standardPlayer + " %% mehr Lebenspunkte"),
                "the German group paragraph's health per player: " + deTeam);
        for (String part : List.of("alle " + secondsDe(CelestialBoss.SCALING_EVERY) + " Sekunden",
                "im Umkreis von " + (int) CelestialBoss.PARTICIPANT_RADIUS + " Blöcken",
                "das " + numDe(GearScaling.MAX_HEALTH) + "-Fache seiner Lebenspunkte", "das " + numDe(GearScaling.MAX_DAMAGE) + "-Fache seines Schadens")) {
            h.assertTrue(deGear.contains(part), "German gear text says \"" + part + "\": " + deGear);
        }
        String deScore = de.get(p + "gear.score");
        h.assertTrue(deScore.contains("höchstens " + numDe(GearScore.MAX_HITS_PER_SECOND) + " Treffer pro Sekunde"), "German hits a second: " + deScore);
        // Vanilla's German names (de_de): the hotbar, armor toughness, the world's difficulties.
        h.assertTrue(deGear.contains("Schnellzugriffsleiste"), "the vanilla hotbar name: " + deGear);
        for (String part : List.of("Rüstungshärte", "(Einfach, Normal oder Schwer)")) {
            h.assertTrue(deScore.contains(part), "German gear score text says \"" + part + "\": " + deScore);
        }
        // The loot share counts shares of max health; what the net holds back exhausts only with an attacker (boss_fights).
        h.assertTrue(en.get(p + "gear.loot").contains("maximum health") && de.get(p + "gear.loot").contains("maximalen Lebenspunkten"),
                "the loot tip says maximum health: " + en.get(p + "gear.loot") + " / " + de.get(p + "gear.loot"));
        h.assertTrue(en.get(p + "net.burst").contains("as long as it has an attacker") && de.get(p + "net.burst").contains("sofern es einen Angreifer gibt"),
                "held-back damage exhausts only with an attacker: " + en.get(p + "net.burst") + " / " + de.get(p + "net.burst"));
        for (String part : List.of(pct(Preset.STANDARD.minFightShare) + " %%", pct(Preset.FINALE.minFightShare) + " %%",
                "In " + secondsDe(FightPace.WINDOW) + " Sekunden", "Mindestkampfdauer")) {
            h.assertTrue(deNet.contains(part), "German safety net text says \"" + part + "\": " + deNet);
        }
        h.succeed();
    }

    /**
     * The chapter "Ascension Tiers" (B2a spec §4; coordinator decision 1: "Ascension" is the Ascendant armor's chapter, and
     * it stays): right after Difficulty, every string in both generated language files, and every number the code's: each
     * tier's name, health and damage (AscensionTier's defaults: the texts never quote a server's config), which tier adds
     * what, tier IV's add caps (CelestialBoss.MAX_MINIONS, EnderColossus.ADD_CAP, VoidSovereign.WRAITH_CAP through
     * AscensionTier.cap, and on the bosses themselves), the hazards' and the rage's numbers, the costs, the seal's recipe,
     * the rewards and trophies, the one-shot cap and that the player's defences come after it; in German with German
     * numbers and the B2a terms. The sneak + right-click works unless a block is in the main hand, or the main hand is
     * empty and the off-hand holds one (decision 15).
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void ascensionChapter(GameTestHelper h) {
        GuideBook.Chapter c = GuideChapters.byId("ascension_tiers");
        h.assertTrue(c != null, "the codex has an Ascension Tiers chapter");
        List<String> order = GuideChapters.ALL.stream().map(GuideBook.Chapter::id).toList();
        h.assertTrue(order.indexOf("ascension_tiers") == order.indexOf("difficulty") + 1, "right after Difficulty: " + order);
        h.assertTrue(order.contains("ascendant"), "the Ascendant armor's chapter stays: " + order);
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        CoreTests.eq(h, "Ascension Tiers", en.get(c.titleKey()), "the English title");
        CoreTests.eq(h, "Aufstiegsstufen", de.get(c.titleKey()), "the German title");
        CoreTests.eq(h, "Ascension", en.get(GuideBook.PREFIX + "ascendant"), "the Ascendant armor's chapter keeps its title");
        List<String> keys = new ArrayList<>();
        keys.add(c.titleKey());
        for (GuideBook.Element e : c.elements()) {
            if (e instanceof GuideBook.Heading hd) keys.add(hd.key());
            else if (e instanceof GuideBook.Text t) keys.add(t.key());
        }
        var strings = GuideBook.strings();
        StringBuilder allDe = new StringBuilder();
        for (String key : keys) {
            String e = en.get(key), d = de.get(key);
            h.assertTrue(e != null && !e.isBlank() && !e.equals(key), "English text for " + key + " (run runData?)");
            h.assertTrue(d != null && !d.isBlank() && !d.equals(key), "German text for " + key + " (run runData?)");
            h.assertTrue(!e.equals(d), "German differs from English: " + key);
            CoreTests.eq(h, strings.get(key)[0], e, "en_us is up to date for " + key);
            CoreTests.eq(h, strings.get(key)[1], d, "de_de is up to date for " + key);
            // German numbers: a decimal comma and a space before the percent sign ("2,5", "40 %").
            h.assertFalse(d.matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + d);
            h.assertFalse(d.matches("(?s).*\\d%.*"), "a space before the percent sign in German: " + d);
            allDe.append(d).append('\n');
        }
        // The B2a terms in German (decision 14: a boss's stages are "Kampfphasen" here, as "Stufe" is the tier).
        for (String term : List.of("Aufstiegssiegel", "Aufstiegssplitter", "Kampfphase", "Erstarkt", "Entfesselt", "Bedrängend", "Unerbittlich")) {
            h.assertTrue(allDe.indexOf(term) >= 0, "the German chapter uses \"" + term + "\"");
        }
        String p = GuideBook.PREFIX + "ascension_tiers.";

        // Choosing: sneak + right-click, unless a block is in the main hand, or the main hand is empty and the off-hand
        // holds one: that block is placed (decision 15).
        String choose = en.get(p + "choose.text"), chooseDe = de.get(p + "choose.text");
        h.assertTrue(choose.contains("with an empty hand or anything that isn't a block"), "the sneak-click's hand: " + choose);
        h.assertTrue(choose.contains("A block in your main hand, or in your off hand while your main hand is empty, is placed as always."), "the placed block: " + choose);
        h.assertTrue(chooseDe.contains("mit leerer Hand oder einem Gegenstand, der kein Block ist"), "the German sneak-click's hand: " + chooseDe);
        h.assertTrue(chooseDe.contains("Ein Block in der Haupthand, oder in der Nebenhand bei leerer Haupthand, wird wie immer gesetzt."), "the German placed block: " + chooseDe);
        // The Ascension Altar, the Ascendant armor's station, is the First Ascendant's summoning block (B3a decision I): a tip says so.
        h.assertTrue(Abyss.ASCENSION_ALTAR.get() instanceof com.celestialascent.boss.ascension.AscensionAltar.SummoningBlock, "the Ascension Altar is a summoning block");
        String altar = en.get(p + "choose.altar"), altarDe = de.get(p + "choose.altar");
        h.assertTrue(altar != null && altar.startsWith("The " + en.get("block.celestialascent.ascension_altar")
                + " is the Ascendant armor's station and the First Ascendant's summoning block"), "the altar's tip: " + altar);
        h.assertTrue(altarDe != null && altarDe.startsWith("Der " + de.get("block.celestialascent.ascension_altar")
                + " ist die Station der Aufgestiegenen Rüstung und der Beschwörungsblock des Ersten Aufgestiegenen"), "the German altar's tip: " + altarDe);

        // The table: a paragraph per tier II to V, its name as the lang names it, its health and damage the defaults.
        String tiers = en.get(p + "tiers.list"), tiersDe = de.get(p + "tiers.list");
        String[] para = tiers.split("\n\n"), paraDe = tiersDe.split("\n\n");
        CoreTests.eq(h, AscensionTier.MAX - 1, para.length, "a paragraph per tier II to V: " + tiers);
        CoreTests.eq(h, AscensionTier.MAX - 1, paraDe.length, "a German paragraph per tier II to V: " + tiersDe);
        CoreTests.eq(h, AscensionTier.DEFAULT_HEALTH, com.celestialascent.core.ModConfig.ASCENSION_HEALTH.getDefault(), "the health the text quotes is the config's default");
        CoreTests.eq(h, AscensionTier.DEFAULT_DAMAGE, com.celestialascent.core.ModConfig.ASCENSION_DAMAGE.getDefault(), "the damage the text quotes is the config's default");
        List<String> names = new ArrayList<>(), namesDe = new ArrayList<>();
        for (AscensionTier t : List.of(AscensionTier.II, AscensionTier.III, AscensionTier.IV, AscensionTier.V)) {
            int i = t.number - 2;
            names.add(en.get(t.nameKey()));
            namesDe.add(de.get(t.nameKey()));
            String health = pct(AscensionTier.DEFAULT_HEALTH.get(i)), damage = pct(AscensionTier.DEFAULT_DAMAGE.get(i));
            String head = "Tier " + t.roman() + ", " + en.get(t.nameKey()) + ": " + health + "%% health, " + damage + "%% damage";
            String headDe = "Stufe " + t.roman() + ", " + de.get(t.nameKey()) + ": " + health + " %% Lebenspunkte, " + damage + " %% Schaden";
            h.assertTrue(para[i].startsWith(head), "tier " + t.roman() + " starts \"" + head + "\": " + para[i]);
            h.assertTrue(paraDe[i].startsWith(headDe), "German tier " + t.roman() + " starts \"" + headDe + "\": " + paraDe[i]);
            // Each reinforcement is named in the paragraph of the first tier that has it (the tiers above keep it).
            AscensionTier below = AscensionTier.of(t.number - 1);
            boolean moves = t.earlierMoves() && !below.earlierMoves(), adds = t.moreAdds() && !below.moreAdds();
            boolean hazards = t.longerHazards() && !below.longerHazards(), rage = t.rage() && !below.rage();
            CoreTests.eq(h, List.of(moves, moves), List.of(para[i].contains("one stage early"), paraDe[i].contains("eine Kampfphase früher")),
                    "earlier moves named at tier " + t.roman() + " (EN, DE)");
            if (t == AscensionTier.III) {
                String pace = pct(1 - AscensionTier.FALLBACK_COMBO_PACE);
                h.assertTrue(para[i].contains("combos " + pace + "%% faster instead"), "the fallback pace: " + para[i]);
                h.assertTrue(paraDe[i].contains(pace + " %% schnellere Kombos"), "the German fallback pace: " + paraDe[i]);
                // Only threats come early: floored defences keep their real stage (CelestialBoss.phaseFor, EarlierMovesTests).
                h.assertTrue(para[i].contains("Its heals and shields keep their usual stage."), "the defences' stage: " + para[i]);
                h.assertTrue(paraDe[i].contains("Heilung und Schilde bleiben in ihrer gewohnten Kampfphase."), "the German defences' stage: " + paraDe[i]);
            }
            CoreTests.eq(h, List.of(adds, adds), List.of(para[i].contains("more minions"), paraDe[i].contains("mehr Schergen")),
                    "more adds named at tier " + t.roman() + " (EN, DE)");
            CoreTests.eq(h, List.of(hazards, hazards), List.of(para[i].contains("longer"), paraDe[i].contains("länger")),
                    "longer hazards named at tier " + t.roman() + " (EN, DE)");
            CoreTests.eq(h, List.of(rage, rage), List.of(para[i].contains("rage"), paraDe[i].contains("Raserei")),
                    "the rage named at tier " + t.roman() + " (EN, DE)");
        }
        CoreTests.eq(h, List.of("Empowered", "Unbound", "Besieging", "Relentless"), names, "the spec's English names");
        CoreTests.eq(h, List.of("Erstarkt", "Entfesselt", "Bedrängend", "Unerbittlich"), namesDe, "the spec's German names");

        // Tier IV's add caps (coordinator amendment): x1.5 on each boss's own cap; the Boss Fights chapter's "never more
        // than 4" stays true below tier IV. Then the hazards' 50 % and the rage's 25 % and 20 %.
        int minions = CelestialBoss.MAX_MINIONS, crowd = EnderColossus.ADD_CAP, wraiths = VoidSovereign.WRAITH_CAP;
        AscensionTier iv = AscensionTier.IV;
        String more = pct(AscensionTier.REINFORCED - 1);
        for (String part : List.of(more + "%% more minions and adds at once", "(" + iv.cap(minions) + " instead of " + minions + ";",
                "Sentinel Constructs and Riftlings together " + iv.cap(crowd) + " instead of " + crowd,
                "Void Wraiths " + iv.cap(wraiths) + " instead of " + wraiths, "last " + more + "%% longer",
                "below " + pct(AscensionTier.RAGE_SHARE) + "%%", pct(1 - AscensionTier.RAGE_PACE) + "%% less time between its attacks")) {
            h.assertTrue(tiers.contains(part), "the tiers say \"" + part + "\": " + tiers);
        }
        for (String part : List.of(more + " %% mehr Schergen und Helfer gleichzeitig", "(" + iv.cap(minions) + " statt " + minions + ";",
                "Wächterkonstrukte und Risswichte zusammen " + iv.cap(crowd) + " statt " + crowd, iv.cap(wraiths) + " Leerengeister statt " + wraiths,
                more + " %% länger", "unter " + pct(AscensionTier.RAGE_SHARE) + " %%",
                pct(1 - AscensionTier.RAGE_PACE) + " %% weniger Zeit zwischen seinen Angriffen")) {
            h.assertTrue(tiersDe.contains(part), "the German tiers say \"" + part + "\": " + tiersDe);
        }
        FrostTitan frost = Titans.FROST_TITAN.get().create(h.getLevel());
        EnderColossus colossus = Empire.COLOSSUS.get().create(h.getLevel());
        VoidSovereign sovereign = Abyss.VOID_SOVEREIGN.get().create(h.getLevel());
        h.assertTrue(frost != null && colossus != null && sovereign != null, "the three bosses (made, never added to the level)");
        for (AscensionTier t : List.of(AscensionTier.III, iv)) {
            frost.setAscensionTier(t);
            colossus.setAscensionTier(t);
            sovereign.setAscensionTier(t);
            CoreTests.eq(h, t == iv ? iv.cap(minions) : minions, frost.maxMinions(), "a boss's minion cap at tier " + t.roman());
            CoreTests.eq(h, t == iv ? iv.cap(crowd) : crowd, colossus.addCap(), "the Colossus's guards and Riftlings at tier " + t.roman());
            CoreTests.eq(h, t == iv ? iv.cap(wraiths) : wraiths, sovereign.wraithCap(), "the Sovereign's wraiths at tier " + t.roman());
        }
        frost.discard();
        colossus.discard();
        sovereign.discard();

        // The costs: a seal from tier II on, tier - 2 splitters.
        String costs = en.get(p + "costs.text"), costsDe = de.get(p + "costs.text");
        CoreTests.eq(h, 0, AscensionTier.I.seals() + AscensionTier.I.splitters() + AscensionTier.II.splitters(), "tier I costs nothing extra, tier II no splitter");
        AscensionTier ii = AscensionTier.II, iii = AscensionTier.III, v = AscensionTier.V;
        for (String part : List.of("tier II costs " + ii.seals() + " Ascension Seal,",
                "tier III " + iii.seals() + " seal and " + iii.splitters() + " Ascension Splitter of that boss",
                "tier IV " + iv.seals() + " seal and " + iv.splitters() + " splitters", "tier V " + v.seals() + " seal and " + v.splitters() + " splitters")) {
            h.assertTrue(costs.contains(part), "the costs say \"" + part + "\": " + costs);
        }
        for (String part : List.of("kostet Stufe II " + ii.seals() + " Aufstiegssiegel,",
                "Stufe III " + iii.seals() + " Aufstiegssiegel und " + iii.splitters() + " Aufstiegssplitter dieses Bosses",
                "Stufe IV " + iv.seals() + " Aufstiegssiegel und " + iv.splitters() + " Aufstiegssplitter",
                "Stufe V " + v.seals() + " Aufstiegssiegel und " + v.splitters() + " Aufstiegssplitter")) {
            h.assertTrue(costsDe.contains(part), "the German costs say \"" + part + "\": " + costsDe);
        }
        // The seal: one core of the tag (seven cores, the tip names them) and the gold ingots the recipe takes.
        var seal = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ascension_seal"));
        h.assertTrue(seal.isPresent(), "the seal's recipe");
        var ingredients = seal.get().value().getIngredients();
        long gold = ingredients.stream().filter(i -> i.test(new ItemStack(Items.GOLD_INGOT))).count();
        long cores = ingredients.stream().filter(i -> i.test(new ItemStack(Abyss.VOID_HEART.get()))).count();
        CoreTests.eq(h, gold + 1, (long) ingredients.size(), "the seal takes gold ingots and one core");
        CoreTests.eq(h, 1L, cores, "one core");
        CoreTests.eq(h, 7, net.minecraft.core.registries.BuiltInRegistries.ITEM.getTag(com.celestialascent.boss.ascension.AscensionItems.ASCENSION_CORES)
                .map(t -> t.size()).orElse(0), "the seven cores the tip names");
        h.assertTrue(en.get(p + "costs.seal").contains("and " + gold + " gold ingots"), "the seal's gold: " + en.get(p + "costs.seal"));
        h.assertTrue(de.get(p + "costs.seal").contains("und " + gold + " Goldbarren"), "the German seal's gold: " + de.get(p + "costs.seal"));

        // The rewards: tier - 1 splitters from tier II on, a trophy for each of tiers II to V.
        String rewards = en.get(p + "rewards.text"), rewardsDe = de.get(p + "rewards.text");
        CoreTests.eq(h, 0, AscensionTier.I.splitterReward(), "tier I pays no splitters");
        String counts = ii.splitterReward() + " at tier II, " + iii.splitterReward() + " at III, " + iv.splitterReward() + " at IV, " + v.splitterReward() + " at V";
        String countsDe = ii.splitterReward() + " auf Stufe II, " + iii.splitterReward() + " auf III, " + iv.splitterReward() + " auf IV, " + v.splitterReward() + " auf V";
        h.assertTrue(rewards.contains(counts), "the rewards say \"" + counts + "\": " + rewards);
        h.assertTrue(rewardsDe.contains(countsDe), "the German rewards say \"" + countsDe + "\": " + rewardsDe);
        h.assertTrue(!AscensionTier.I.hasTrophy() && ii.hasTrophy() && iii.hasTrophy() && iv.hasTrophy() && v.hasTrophy(), "a trophy for tiers II to V");
        for (String part : List.of("bronze for tier II", "silver for III", "gold for IV", "starlight for V")) {
            h.assertTrue(rewards.contains(part), "the trophies' frames: \"" + part + "\": " + rewards);
        }

        // The one-shot cap: 16 health (8 hearts) after each boss's reference armor, Protection IV on every piece; it comes
        // before the player's defences (Starward, Steadfastness, the armor sets' abilities), so they cut the capped hit.
        long limit = Math.round(OneShotCap.SHARE * BossReference.BASE_HEALTH);
        for (BossReference.Row row : BossReference.ROWS) {
            CoreTests.eq(h, 4, row.protection(), row.boss() + "'s reference armor has Protection IV on every piece");
            CoreTests.eq(h, limit, Math.round(OneShotCap.limit(row)), row.boss() + "'s cap after its reference armor");
        }
        String cap = en.get(p + "tiers.cap"), capDe = de.get(p + "tiers.cap");
        h.assertTrue(cap.contains("more than " + limit + " health (" + limit / 2 + " hearts)"), "the cap: " + cap);
        h.assertTrue(capDe.contains("mehr als " + limit + " Lebenspunkte (" + limit / 2 + " Herzen)"), "the German cap: " + capDe);
        EventPriority first = priority(OneShotCap.class, "cap");
        for (EventPriority defence : List.of(priority(com.celestialascent.weapons.Enchants.class, "starward"),
                priority(com.celestialascent.weapons.Consumables.class, "steadfast"), priority(com.celestialascent.armor.ArmorSets.class, "onHurt"))) {
            h.assertTrue(first.ordinal() < defence.ordinal(), "the cap (" + first + ") comes before the player's defences (" + defence + ")");
        }

        // The config tip names the section and its three keys.
        String config = en.get(p + "tiers.config");
        for (var value : List.<net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<?>>of(com.celestialascent.core.ModConfig.ASCENSION_ENABLED,
                com.celestialascent.core.ModConfig.ASCENSION_HEALTH, com.celestialascent.core.ModConfig.ASCENSION_DAMAGE)) {
            List<String> path = value.getPath();
            h.assertTrue(config.contains("section " + path.get(0)) && config.contains(path.get(path.size() - 1)), "the config tip names " + path + ": " + config);
        }
        h.succeed();
    }

    /** The front page's tooltip over the bosses defeated (B2a): a heading, then each boss's highest tier won, in ladder order. */
    @GameTest(template = CoreTests.FLOOR)
    public static void frontPageTierLines(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        ResourceLocation sovereign = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        List<Component> lines = GuideUi.tierLines(Map.of(frost, 3, sovereign, 5));
        CoreTests.eq(h, 1 + BossReference.BOSSES.size(), lines.size(), "a heading and every boss of the ladder");
        CoreTests.eq(h, GuideUi.TIERS, ((TranslatableContents) lines.get(0).getContents()).getKey(), "the heading");
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        for (int i = 0; i < BossReference.BOSSES.size(); i++) {
            String id = BossReference.BOSSES.get(i);
            TranslatableContents line = (TranslatableContents) lines.get(i + 1).getContents();
            boolean won = id.equals("frost_titan") || id.equals("void_sovereign");
            CoreTests.eq(h, won ? GuideUi.TIER_WON : GuideUi.TIER_NONE, line.getKey(), id + ": a tier won, or none yet");
            String name = ((TranslatableContents) ((Component) line.getArgs()[0]).getContents()).getKey();
            CoreTests.eq(h, "entity." + CelestialAscent.MODID + "." + id, name, "line " + (i + 1) + " names " + id);
            h.assertTrue(en.containsKey(name) && de.containsKey(name), "the boss's name in both languages: " + name);
        }
        CoreTests.eq(h, "III", ((TranslatableContents) lines.get(1).getContents()).getArgs()[1], "the Frost Titan's tier III");
        CoreTests.eq(h, "V", ((TranslatableContents) lines.get(BossReference.BOSSES.indexOf("void_sovereign") + 1).getContents()).getArgs()[1], "the Void Sovereign's tier V");
        for (String key : List.of(GuideUi.TIERS, GuideUi.TIER_WON, GuideUi.TIER_NONE)) {
            h.assertTrue(en.containsKey(key) && de.containsKey(key) && !en.get(key).equals(de.get(key)), "both languages have " + key + " (run runData?)");
        }
        h.succeed();
    }

    /** A share as a whole percent ("70"). */
    private static String pct(double share) {
        return String.valueOf(Math.round(share * 100));
    }

    /** A number as the texts write it: "4", "2.5". */
    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(v);
    }

    /** A number as the German texts write it: "4", "2,5". */
    private static String numDe(double v) {
        return num(v).replace('.', ',');
    }

    /** Ticks as seconds the way the texts write them: "3", "2.5". */
    private static String seconds(int ticks) {
        return ticks % 20 == 0 ? String.valueOf(ticks / 20) : String.valueOf(ticks / 20f);
    }

    /** Ticks as seconds the way the German texts write them: "3", "2,5". */
    private static String secondsDe(int ticks) {
        return seconds(ticks).replace('.', ',');
    }

    /** The priority of a {@code LivingIncomingDamageEvent} listener ({@code owner.method}, its {@link SubscribeEvent}). */
    static EventPriority priority(Class<?> owner, String method) {
        try {
            SubscribeEvent sub = owner.getMethod(method, LivingIncomingDamageEvent.class).getAnnotation(SubscribeEvent.class);
            if (sub == null) throw new IllegalStateException(owner.getSimpleName() + "." + method + " has no @SubscribeEvent");
            return sub.priority();
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + method + " is no damage listener", e);
        }
    }

    /**
     * Recipe viewers show the creature that fights at a boss's side, for every boss of the mod: its own boss minion
     * ({@link CelestialBoss#ownMinionType}), or nothing while it has none; the Void Sovereign shows its Void Wraiths
     * instead (it calls no boss minions). A boss with the full 2.0 set has its minion (spec 1.9: a minion per boss): the
     * Frost Titan its Frost Shardling. The line names {@link CelestialBoss#shownMinions} one after another: that one minion
     * for every boss but the First Ascendant, who calls none and names his echoes, every kind of each realm in turn.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void shownMinionsMatchTheBosses(GameTestHelper h) {
        List<String> checked = new ArrayList<>();
        for (EntityType<?> type : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE) {
            if (!EntityType.getKey(type).getNamespace().equals(CelestialAscent.MODID)) continue;
            if (!(type.create(h.getLevel()) instanceof CelestialBoss b)) continue;
            String id = EntityType.getKey(type).getPath();
            EntityType<?> own = b.ownMinionType(), shown = b.shownMinion();
            if (b instanceof VoidSovereign) {
                CoreTests.eq(h, Abyss.VOID_WRAITH.get(), shown, "the Void Sovereign shows its Void Wraiths");
                CoreTests.eq(h, null, own, "the Void Sovereign calls no boss minions");
            } else if (b instanceof com.celestialascent.ascendant.FirstAscendant) {
                CoreTests.eq(h, null, own, "the First Ascendant calls no boss minions: his echoes are his own (decision E10)");
                CoreTests.eq(h, null, shown, "and shows no single one");
                CoreTests.eq(h, List.of(Titans.FROST_SHARDLING.get(), Titans.BRINE_CRAWLER.get(), Titans.STORM_WISP.get(), Titans.MAGMA_BROOD.get(),
                                Empire.SHIELD_DRONE.get(), Empire.RIFTLING.get(), Stars.STARLING.get(), Stars.CRYSTAL_WARDEN.get(), Abyss.VOID_WRAITH.get()),
                        b.shownMinions(), "his echoes in turn, realm by realm (spec 2.2): the titans', the Empire's, the stars', the abyss's");
            } else {
                CoreTests.eq(h, own, shown, id + " shows its own minion");
                if (b.fullAnimationSet()) h.assertTrue(own != null, id + " has the full 2.0 set, so its minion too");
            }
            if (!(b instanceof com.celestialascent.ascendant.FirstAscendant)) {
                CoreTests.eq(h, shown == null ? List.of() : List.of(shown), b.shownMinions(), id + " names its one minion in turn, or none");
            }
            if (b instanceof FrostTitan) CoreTests.eq(h, Titans.FROST_SHARDLING.get(), own, "the Frost Titan's Frost Shardling");
            if (b instanceof com.celestialascent.titans.TideTitan) CoreTests.eq(h, Titans.BRINE_CRAWLER.get(), own, "the Tide Titan's Brine Crawler");
            if (b instanceof com.celestialascent.titans.StormTitan) CoreTests.eq(h, Titans.STORM_WISP.get(), own, "the Storm Titan's Storm Wisp");
            if (b instanceof com.celestialascent.titans.MagmaTitan) CoreTests.eq(h, Titans.MAGMA_BROOD.get(), own, "the Magma Titan's Magma Brood");
            b.discard();
            checked.add(id);
        }
        h.assertTrue(checked.contains("frost_titan") && checked.contains("void_sovereign"), "every boss of the mod was checked: " + checked);
        for (BossSummons.Summon s : BossSummons.all()) {
            ResourceLocation key = EntityType.getKey(s.type().get());
            if (key.getNamespace().equals(CelestialAscent.MODID)) h.assertTrue(checked.contains(key.getPath()), "the summonable boss " + key + " was checked");
        }
        h.succeed();
    }

    /**
     * The longest JEI summon page fits its 136 pixels, in English and German: the lines of where to go, a minion line
     * (every boss will have one, so each gets the longest minion name there is) and the exhaustion lines, wrapped as the
     * client's font wraps them (the game's own glyph widths, {@link FontWidths}).
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void jeiSummonPagesFit(GameTestHelper h) {
        int wrap = com.celestialascent.compat.jei.SummonLayout.wrapWidth();
        for (String lang : List.of("en_us", "de_de")) {
            Map<String, String> text = langFile(lang);
            h.assertTrue(!text.isEmpty(), "the generated " + lang + " language file");
            String longestMinion = "";
            for (EntityType<?> type : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE) {
                if (!EntityType.getKey(type).getNamespace().equals(CelestialAscent.MODID)) continue;
                if (!(type.create(h.getLevel()) instanceof CelestialBoss b)) continue;
                List<EntityType<?>> shown = b.shownMinions(); // every kind the line names in turn (the knight's echoes too)
                b.discard();
                for (EntityType<?> minion : shown) {
                    String name = text.get(minion.getDescriptionId());
                    if (name != null && FontWidths.width(name) > FontWidths.width(longestMinion)) longestMinion = name;
                }
            }
            h.assertTrue(!longestMinion.isEmpty(), "a minion name in " + lang);
            String minionLine = text.get("jei.celestialascent.minions").replace("%s", longestMinion);
            String exhaustion = text.get("jei.celestialascent.exhaustion").replace("%%", "%");
            h.assertTrue(FontWidths.lines(exhaustion, wrap) >= 2, "the real glyph widths wrap the exhaustion line (" + FontWidths.width(exhaustion) + " px)");
            int fight = FontWidths.lines(minionLine, wrap) + FontWidths.lines(exhaustion, wrap);
            float worst = 0;
            String worstWhere = null;
            for (BossSummons.Summon s : BossSummons.all()) {
                boolean modBoss = EntityType.getKey(s.type().get()).getNamespace().equals(CelestialAscent.MODID);
                String where = text.get(s.whereKey());
                h.assertTrue(where != null, lang + " has " + s.whereKey());
                float bottom = com.celestialascent.compat.jei.SummonLayout.textBottom(FontWidths.lines(where, wrap), modBoss ? fight : 0);
                if (bottom > worst) {
                    worst = bottom;
                    worstWhere = s.whereKey();
                }
            }
            h.assertTrue(worst <= com.celestialascent.compat.jei.SummonLayout.HEIGHT, "the longest " + lang + " JEI summon page (" + worstWhere
                    + ") ends at " + worst + " of " + com.celestialascent.compat.jei.SummonLayout.HEIGHT + " pixels");
        }
        h.succeed();
    }

    /**
     * The JEI texts of the Ascension tiers (B2a): both languages with German numbers, their numbers from the code, and the
     * Codex chapter's wording where both say the same (each tier's health and damage, what it adds, the sneak-click's hand,
     * the beacon, the seal's gold, the trophies' frames).
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void ascensionJeiTexts(GameTestHelper h) {
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        for (String key : List.of("jei.celestialascent.ascension", "jei.celestialascent.ascension.stats", "jei.celestialascent.ascension.defaults", "jei.celestialascent.ascension.moves",
                "jei.celestialascent.ascension.adds", "jei.celestialascent.ascension.rage", "jei.celestialascent.ascension.cost",
                "jei.celestialascent.ascension.each_win", "jei.celestialascent.ascension.first_win", "jei.celestialascent.info.ascension_seal",
                "jei.celestialascent.info.ascension_splitter", "jei.celestialascent.info.ascension_trophy")) {
            h.assertTrue(en.get(key) != null && !en.get(key).isBlank(), "English " + key + " (run runData?)");
            h.assertTrue(de.get(key) != null && !de.get(key).isBlank() && !de.get(key).equals(en.get(key)), "German " + key);
            h.assertFalse(de.get(key).matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + de.get(key));
            h.assertFalse(de.get(key).matches("(?s).*\\d%.*"), "a space before the percent sign in German: " + de.get(key));
        }
        String p = GuideBook.PREFIX + "ascension_tiers.";
        // Each page's health and damage (the defaults) read as in the Codex's table, in both languages.
        String stats = en.get("jei.celestialascent.ascension.stats"), statsDe = de.get("jei.celestialascent.ascension.stats");
        for (AscensionTier t : List.of(AscensionTier.II, AscensionTier.III, AscensionTier.IV, AscensionTier.V)) {
            int i = t.number - 2;
            String health = pct(AscensionTier.DEFAULT_HEALTH.get(i)), damage = pct(AscensionTier.DEFAULT_DAMAGE.get(i));
            String line = stats.replaceFirst("%s", health).replaceFirst("%s", damage), lineDe = statsDe.replaceFirst("%s", health).replaceFirst("%s", damage);
            h.assertTrue(en.get(p + "tiers.list").split("\n\n")[i].contains(": " + line), "tier " + t.roman() + " as in the Codex: " + line);
            h.assertTrue(de.get(p + "tiers.list").split("\n\n")[i].contains(": " + lineDe), "German tier " + t.roman() + " as in the Codex: " + lineDe);
        }
        // What a tier adds: the Codex's phrases and the code's numbers.
        String moves = en.get("jei.celestialascent.ascension.moves"), movesDe = de.get("jei.celestialascent.ascension.moves");
        h.assertTrue(moves.contains("one stage early") && movesDe.contains("eine Kampfphase früher"), "earlier moves: " + moves + " / " + movesDe);
        h.assertTrue(moves.contains(", except heals and shields") && movesDe.contains(", außer Heilung und Schilden"),
                "earlier moves leave the defences in their stage: " + moves + " / " + movesDe);
        String more = pct(AscensionTier.REINFORCED - 1);
        String adds = en.get("jei.celestialascent.ascension.adds"), addsDe = de.get("jei.celestialascent.ascension.adds");
        h.assertTrue(adds.contains(more + "%% more minions and adds at once") && adds.contains("last " + more + "%% longer"), "the adds' 50 %: " + adds);
        h.assertTrue(addsDe.contains(more + " %% mehr Schergen und Helfer gleichzeitig") && addsDe.contains(more + " %% länger"), "the German adds: " + addsDe);
        String rage = en.get("jei.celestialascent.ascension.rage"), rageDe = de.get("jei.celestialascent.ascension.rage");
        String share = pct(AscensionTier.RAGE_SHARE), faster = pct(1 - AscensionTier.RAGE_PACE);
        h.assertTrue(rage.contains(share + "%%") && rage.contains(faster + "%% less time between its attacks"), "the rage: " + rage);
        h.assertTrue(rageDe.contains(share + " %%") && rageDe.contains(faster + " %% weniger Zeit zwischen seinen Angriffen"), "the German rage: " + rageDe);
        // The splitter: what a win pays and what a summon costs.
        String splitter = en.get("jei.celestialascent.info.ascension_splitter"), splitterDe = de.get("jei.celestialascent.info.ascension_splitter");
        h.assertTrue(splitter.contains("(" + AscensionTier.II.splitterReward() + " to " + AscensionTier.V.splitterReward() + ")"), "the rewards: " + splitter);
        h.assertTrue(splitterDe.contains("(" + AscensionTier.II.splitterReward() + " bis " + AscensionTier.V.splitterReward() + ")"), "the German rewards: " + splitterDe);
        h.assertTrue(splitter.contains("Tier III costs " + AscensionTier.III.splitters() + " splitter of that boss, IV "
                + AscensionTier.IV.splitters() + ", V " + AscensionTier.V.splitters()), "the costs: " + splitter);
        h.assertTrue(splitterDe.contains("Stufe III kostet " + AscensionTier.III.splitters() + " Aufstiegssplitter dieses Bosses, IV "
                + AscensionTier.IV.splitters() + ", V " + AscensionTier.V.splitters()), "the German costs: " + splitterDe);
        // The seal: the recipe's gold, then how a tier is chosen, as the Codex says it (decision 15, the beacon's tooltip).
        var recipe = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ascension_seal"));
        h.assertTrue(recipe.isPresent(), "the seal's recipe");
        long gold = recipe.get().value().getIngredients().stream().filter(i -> i.test(new ItemStack(Items.GOLD_INGOT))).count();
        String seal = en.get("jei.celestialascent.info.ascension_seal"), sealDe = de.get("jei.celestialascent.info.ascension_seal");
        h.assertTrue(seal.contains("and " + gold + " gold ingots") && sealDe.contains("und " + gold + " Goldbarren"), "the seal's gold: " + seal + " / " + sealDe);
        h.assertTrue(seal.contains("with an empty hand or anything that isn't a block") && sealDe.contains("mit leerer Hand oder einem Gegenstand, der kein Block ist"), "the sneak-click's hand: " + seal);
        h.assertTrue(seal.contains("Abyssal Beacon") && seal.contains("tooltip") && sealDe.contains("Abgrundleuchtfeuer") && sealDe.contains("Tooltip"),
                "the beacon's tier: " + seal + " / " + sealDe);
        // The trophy: its frames as the Codex names them.
        String trophy = en.get("jei.celestialascent.info.ascension_trophy"), trophyDe = de.get("jei.celestialascent.info.ascension_trophy");
        for (String part : List.of("bronze for tier II", "silver for III", "gold for IV", "starlight for V")) {
            h.assertTrue(trophy.contains(part) && en.get(p + "rewards.text").contains(part), "the trophy's frames: \"" + part + "\": " + trophy);
        }
        for (String part : List.of("Bronze für Stufe II", "Silber für III", "Gold für IV", "Sternenlicht für V")) {
            h.assertTrue(trophyDe.contains(part) && de.get(p + "rewards.text").contains(part), "the German trophy's frames: \"" + part + "\": " + trophyDe);
        }
        h.succeed();
    }

    /** The rush trophy's frames, tier I to V, as the Codex and the JEI page name them (English, German). */
    static final List<String> RUSH_FRAMES = List.of("starstone for tier I", "bronze for II", "silver for III", "gold for IV", "starlight for V"),
            RUSH_FRAMES_DE = List.of("Sternstein für Stufe I", "Bronze für II", "Silber für III", "Gold für IV", "Sternenlicht für V");

    /** Asserts that {@code text} names {@code names} in this order in the sentence that starts with {@code start}. */
    private static void namesInOrder(GameTestHelper h, String text, String start, List<String> names) {
        int at = text.indexOf(start);
        h.assertTrue(at >= 0, "\"" + start + "\" in: " + text);
        int end = text.indexOf(". ", at), pos = at + start.length();
        if (end < 0) end = text.length();
        for (String name : names) {
            int i = text.indexOf(name, pos);
            h.assertTrue(i >= 0 && i < end, start + " names " + name + " next (in ladder order): " + text);
            pos = i + name.length();
        }
    }

    /**
     * The chapter "The Trial" (B2b decision I and the coordinator's amendment: the behaviour as built): right after Ascension
     * Tiers, every string in both generated language files, German numbers and the B2b terms, and every number and fact the
     * code's: each rush's bosses in ladder order (Rush.bosses), the altar's recipe, a seal per boss and the splitters per
     * tier (Rush, AscensionTier), the roster's radius, the arrival on the south side and the first boss's delay, the pause,
     * the heal to half, the return after a win, the beacon's window and gap, the rewards x1.5 and their splitters per tier
     * (Rush.splitterReward), the rush trophy's frames, the best five times, the switch's config key.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void trialChapter(GameTestHelper h) {
        GuideBook.Chapter c = GuideChapters.byId("trial");
        h.assertTrue(c != null, "the codex has a Trial chapter");
        List<String> order = GuideChapters.ALL.stream().map(GuideBook.Chapter::id).toList();
        h.assertTrue(order.indexOf("trial") == order.indexOf("ascension_tiers") + 1, "right after Ascension Tiers: " + order);
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        CoreTests.eq(h, "The Trial", en.get(c.titleKey()), "the English title");
        CoreTests.eq(h, "Die Prüfung", de.get(c.titleKey()), "the German title");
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
            h.assertFalse(d.matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + d);
            h.assertFalse(d.matches("(?s).*\\d%.*"), "a space before the percent sign in German: " + d);
            allEn.append(e).append('\n');
            allDe.append(d).append('\n');
        }
        // The B2b terms in German, and the blocks and items by the names the language files give them.
        for (String term : List.of("Ansturm", "Anstürme", "Prüfung", "Durchgang", "Stufe", "Aufstiegssiegel", "Aufstiegssplitter",
                de.get("block.celestialascent.trial_altar"), de.get("block.celestialascent.return_beacon"), de.get("item.celestialascent.trial_star"),
                de.get("block.celestialascent.rush_trophy"))) {
            h.assertTrue(term != null && allDe.indexOf(term) >= 0, "the German chapter uses \"" + term + "\"");
        }
        for (String name : List.of(en.get("block.celestialascent.trial_altar"), en.get("block.celestialascent.return_beacon"), en.get("item.celestialascent.trial_star"))) {
            h.assertTrue(name != null && allEn.indexOf(name) >= 0, "the chapter names the " + name);
        }
        String p = GuideBook.PREFIX + "trial.";

        // The rushes: each region rush's bosses in ladder order after its name, the Great Rush all eleven from first to last and
        // his kill in its unlock.
        String rushes = en.get(p + "rushes.text"), rushesDe = de.get(p + "rushes.text");
        for (Rush r : List.of(Rush.TITANS, Rush.EMPIRE_ABYSS, Rush.STARS)) {
            List<String> names = r.bosses().stream().map(b -> en.get("entity." + b.getNamespace() + "." + b.getPath())).toList();
            List<String> namesDe = r.bosses().stream().map(b -> de.get("entity." + b.getNamespace() + "." + b.getPath())).toList();
            namesInOrder(h, rushes, en.get("trial.celestialascent.rush." + r.key()) + ": ", names);
            namesInOrder(h, rushesDe, de.get("trial.celestialascent.rush." + r.key()) + ": ", namesDe);
        }
        List<ResourceLocation> all = Rush.GREAT.bosses();
        CoreTests.eq(h, 11, all.size(), "the Great Rush: all eleven bosses");
        ResourceLocation last = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");
        CoreTests.eq(h, last, all.get(all.size() - 1), "the Great Rush ends with the First Ascendant");
        java.util.function.BiFunction<Map<String, String>, ResourceLocation, String> name = (lang, b) -> lang.get("entity." + b.getNamespace() + "." + b.getPath());
        h.assertTrue(rushes.contains(en.get("trial.celestialascent.rush.great") + ": all eleven in turn, from the " + name.apply(en, all.get(0)) + " to the "
                + name.apply(en, last)), "the Great Rush's bosses: " + rushes);
        // German: the last boss in the dative ("bis zum Ersten Aufgestiegenen"), not his name's nominative ("Erster Aufgestiegener").
        h.assertTrue(rushesDe.contains(de.get("trial.celestialascent.rush.great") + ": alle elf nacheinander, vom " + name.apply(de, all.get(0))
                + " bis zum Ersten Aufgestiegenen"), "the German Great Rush's bosses: " + rushesDe);
        h.assertTrue(rushes.contains("once you have defeated each of its bosses once")
                && rushes.contains("once you have won the other three rushes at any tier and defeated the First Ascendant once"),
                "the unlocks (Rush.unlocked): " + rushes);
        h.assertTrue(rushesDe.contains("sobald du jeden seiner Bosse einmal besiegt hast")
                && rushesDe.contains("sobald du die anderen drei Anstürme auf beliebiger Stufe gewonnen und den Ersten Aufgestiegenen einmal besiegt hast"),
                "the German unlocks: " + rushesDe);
        h.assertTrue(rushes.contains("Its last act is in the Zenith") && rushesDe.contains("Sein letzter Akt spielt im Zenit"),
                "the last act's place: " + rushes);
        // The unlocks and the cap as the text states them, on a player (Rush.unlocked, Rush.cap): each boss of a region
        // killed once opens its rush and no other; the three region rushes won, at any tiers, and his kill open the Great Rush; the cap is
        // the lowest tier unlocked among the rush's bosses.
        ServerPlayer reader = TrialTestKit.playerOnFloor(h, new net.minecraft.world.phys.Vec3(8.5, 2, 8.5));
        TrialTestKit.unlock(reader, Rush.TITANS, 0);
        h.assertTrue(Rush.TITANS.unlocked(reader), "the four titans' kills open the Titans");
        h.assertFalse(Rush.EMPIRE_ABYSS.unlocked(reader) || Rush.STARS.unlocked(reader) || Rush.GREAT.unlocked(reader), "and no other rush");
        com.celestialascent.trial.TrialProgress.recordWin(reader, Rush.TITANS, AscensionTier.I);
        com.celestialascent.trial.TrialProgress.recordWin(reader, Rush.EMPIRE_ABYSS, AscensionTier.III);
        h.assertFalse(Rush.GREAT.unlocked(reader), "two region rushes won");
        com.celestialascent.trial.TrialProgress.recordWin(reader, Rush.STARS, AscensionTier.V);
        h.assertFalse(Rush.GREAT.unlocked(reader), "the three region rushes won, but not him");
        com.celestialascent.progress.Progress.recordKill(reader, last);
        h.assertTrue(Rush.GREAT.unlocked(reader), "the three region rushes won, at any tiers, and his kill open the Great Rush");
        List<ResourceLocation> titans = Rush.TITANS.bosses();
        for (ResourceLocation b : titans) com.celestialascent.boss.ascension.AscensionProgress.set(reader, b, 3);
        com.celestialascent.boss.ascension.AscensionProgress.set(reader, titans.get(0), 4);
        com.celestialascent.boss.ascension.AscensionProgress.set(reader, titans.get(1), 1);
        CoreTests.eq(h, AscensionTier.II, com.celestialascent.boss.ascension.AscensionProgress.unlocked(reader, titans.get(1)), "the lowest titan: tier I won, II unlocked");
        CoreTests.eq(h, AscensionTier.V, com.celestialascent.boss.ascension.AscensionProgress.unlocked(reader, titans.get(0)), "the highest titan: tier IV won, V unlocked");
        CoreTests.eq(h, AscensionTier.II, Rush.TITANS.cap(reader), "the cap: the lowest tier unlocked among the rush's bosses");
        h.assertTrue(en.get(p + "altar.text").contains("at most the lowest tier you have unlocked among the rush's bosses")
                && de.get(p + "altar.text").contains("höchstens die niedrigste Stufe, die du bei den Bossen des Ansturms freigeschaltet hast"), "the text states the cap so");
        // (the player is removed by the test kit when the test ends, passed or failed)

        // The altar: its recipe, the roster's radius, a seal per boss, from tier III on a single summon's splitters of each boss.
        var recipe = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "trial_altar"));
        h.assertTrue(recipe.isPresent(), "the Trial Altar's recipe");
        var ingredients = recipe.get().value().getIngredients();
        long seals = ingredients.stream().filter(i -> i.test(new ItemStack(com.celestialascent.boss.ascension.AscensionItems.SEAL.get()))).count();
        long obsidian = ingredients.stream().filter(i -> i.test(new ItemStack(Items.OBSIDIAN))).count();
        long lodestone = ingredients.stream().filter(i -> i.test(new ItemStack(Items.LODESTONE))).count();
        CoreTests.eq(h, 1L, lodestone, "one lodestone");
        CoreTests.eq(h, (long) ingredients.size(), seals + obsidian + lodestone, "nothing else in the recipe");
        String altar = en.get(p + "altar.text"), altarDe = de.get(p + "altar.text");
        h.assertTrue(altar.contains("from " + seals + " Ascension Seals, " + obsidian + " obsidian and a lodestone"), "the recipe: " + altar);
        h.assertTrue(altarDe.contains("aus " + seals + " Aufstiegssiegeln, " + obsidian + " Obsidian und einem Leitstein"), "the German recipe: " + altarDe);
        int radius = (int) TrialStart.ROSTER_RADIUS;
        CoreTests.eq(h, (double) radius, TrialStart.ROSTER_RADIUS, "a whole number of blocks");
        h.assertTrue(altar.contains("within " + radius + " blocks") && altarDe.contains("Umkreis von " + radius + " Blöcken"), "the roster's radius: " + altar);
        h.assertTrue(altarDe.contains("jeder im Umkreis von " + radius + " Blöcken kommt mit"), "the German radius without a second \"um den Altar\": " + altarDe);
        // The Great Rush's roster (Rush.mayGo, GreatRushTests.nobodyMeetsHimFirstInARush): only those who defeated him go.
        h.assertTrue(altar.contains("on the Great Rush only those who have defeated the First Ascendant go along, and anyone else nearby stays behind and is told why")
                && altarDe.contains("beim Großen Ansturm kommt nur mit, wer den Ersten Aufgestiegenen besiegt hat, und wer sonst in der Nähe ist, bleibt zurück und erfährt, warum"),
                "the Great Rush's roster: " + altar);
        for (Rush r : Rush.values()) CoreTests.eq(h, r.bosses().size(), r.seals(), r + ": a seal per boss");
        h.assertTrue(altar.contains("1 Ascension Seal per boss") && altarDe.contains("1 Aufstiegssiegel je Boss"), "a seal per boss");
        for (AscensionTier t : AscensionTier.values()) CoreTests.eq(h, t.splitters(), Rush.STARS.splittersPerBoss(t), "a single summon's splitters at " + t.roman());
        CoreTests.eq(h, 0, Rush.STARS.splittersPerBoss(AscensionTier.II), "no splitters below tier III");
        String cost = "(" + Rush.STARS.splittersPerBoss(AscensionTier.III) + " at tier III, " + Rush.STARS.splittersPerBoss(AscensionTier.IV) + " at IV, "
                + Rush.STARS.splittersPerBoss(AscensionTier.V) + " at V)";
        String costDe = "(" + Rush.STARS.splittersPerBoss(AscensionTier.III) + " auf Stufe III, " + Rush.STARS.splittersPerBoss(AscensionTier.IV) + " auf IV, "
                + Rush.STARS.splittersPerBoss(AscensionTier.V) + " auf V)";
        h.assertTrue(altar.contains("from tier III on") && altar.contains(cost) && altarDe.contains("ab Stufe III") && altarDe.contains(costDe), "the splitters: " + altar);

        // The run: the arrival on the south side (every spot), the first boss's delay, the pause, the heal to half, the return.
        for (int i = 0; i < TrialArena.ARRIVAL_SPOTS + 3; i++) {
            h.assertTrue(TrialArena.arrival(net.minecraft.core.BlockPos.ZERO, i).z > 1, "arrival spot " + i + " south of the centre");
        }
        String flow = en.get(p + "flow.text"), flowDe = de.get(p + "flow.text");
        h.assertTrue(flow.contains("arrives on the south side") && flowDe.contains("auf der Südseite"), "the arrival: " + flow);
        int arrival = TrialTimings.DEFAULT.arrival() / 20, pause = TrialTimings.DEFAULT.pause() / 20, back = TrialTimings.DEFAULT.returning() / 20;
        h.assertTrue(flow.contains(arrival + " seconds after the arrival") && flowDe.contains(arrival + " Sekunden nach der Ankunft"), "the first boss's delay: " + flow);
        h.assertTrue(flow.contains(pause + "-second pause") && flowDe.contains("Pause von " + pause + " Sekunden"), "the pause: " + flow);
        CoreTests.eq(h, 0.5f, TrialFlow.HEAL_SHARE, "the heal the text calls half");
        h.assertTrue(flow.contains("healed to half") && flowDe.contains("auf die Hälfte geheilt"), "healed to half");
        h.assertTrue(flow.contains(back + " seconds after a win") && flowDe.contains(back + " Sekunden nach einem Sieg"), "the return after a win: " + flow);
        String build = en.get(p + "flow.build"), buildDe = de.get(p + "flow.build");
        h.assertTrue(build.contains("creative mode") && buildDe.contains("Kreativmodus"), "the no-building rule spares creative players: " + build);
        h.assertTrue(build.contains("The blocks the bosses raise can be broken as in any fight")
                && buildDe.contains("Die Blöcke, die die Bosse errichten, lassen sich wie in jedem Kampf abbauen"), "the bosses' own blocks break (final fix): " + build);
        h.assertTrue(build.contains("(milk can still be drunk)") && buildDe.contains("(Milch kann man trotzdem trinken)"), "a bucket item, not milk: " + build);
        h.assertTrue(flow.contains("your own things stay") && flowDe.contains("deine eigenen Sachen bleiben"), "the pause spares the players' things: " + flow);

        // Death and leaving: the respawn beside the altar; the beacon at the south edge, its gap and window; the refunds.
        String death = en.get(p + "death.text"), deathDe = de.get(p + "death.text");
        h.assertTrue(death.contains("respawn beside the altar while it stands") && deathDe.contains("neben dem Altar wieder, solange er steht"), "the respawn: " + death);
        CoreTests.eq(h, 0, TrialArena.BEACON.getX(), "the beacon on the centre's line");
        h.assertTrue(TrialArena.BEACON.getZ() > TrialArena.PILLAR_RADIUS, "the beacon at the south edge, beyond the pillars");
        String beacon = en.get(p + "death.beacon"), beaconDe = de.get(p + "death.beacon");
        CoreTests.eq(h, 10, TrialRun.MIN_GAP, "the gap the text calls half a second");
        int window = TrialTimings.DEFAULT.giveUpWindow() / 20;
        h.assertTrue(beacon.contains("at the arena's south edge") && beaconDe.contains("am Südrand der Arena"), "the beacon's place: " + beacon);
        // The gap from the latest use (TrialRun.confirmGiveUp), the window from the first (final fix: the text said "after the first" for both).
        h.assertTrue(beacon.contains("at least half a second after the last click and at most " + window + " seconds after the first"),
                "the beacon's gap and window: " + beacon);
        h.assertTrue(beaconDe.contains("frühestens eine halbe Sekunde nach dem letzten Klick und spätestens " + window + " Sekunden nach dem ersten"),
                "the German beacon: " + beaconDe);
        String stop = en.get(p + "death.stop"), stopDe = de.get(p + "death.stop");
        h.assertTrue(stop.contains("unless the run was already won") && stopDe.contains("außer der Durchgang war schon gewonnen"), "a won run is not refunded: " + stop);
        h.assertTrue(stop.contains("Empty Throne") && stop.contains("Abyssal Beacon") && stopDe.contains("Leeren Thron") && stopDe.contains("Abgrundleuchtfeuer"),
                "the summons refunded too: " + stop);

        // The rewards: x1.5 of a single win's splitters (II 1, III 3, IV 4, V 6, none at I) and coins, the trophy's frames, the best five.
        String rewards = en.get(p + "rewards.text"), rewardsDe = de.get(p + "rewards.text");
        CoreTests.eq(h, 1.5, Rush.REWARD, "the rewards the text calls one and a half times");
        h.assertTrue(rewards.contains("one and a half times") && rewardsDe.contains("eineinhalbmal"), "x1.5");
        CoreTests.eq(h, 0, Rush.STARS.splitterReward(AscensionTier.I), "no splitters at tier I");
        String seq = Rush.STARS.splitterReward(AscensionTier.II) + " at tier II, " + Rush.STARS.splitterReward(AscensionTier.III) + " at III, "
                + Rush.STARS.splitterReward(AscensionTier.IV) + " at IV, " + Rush.STARS.splitterReward(AscensionTier.V) + " at V; none at tier I";
        String seqDe = Rush.STARS.splitterReward(AscensionTier.II) + " auf Stufe II, " + Rush.STARS.splitterReward(AscensionTier.III) + " auf III, "
                + Rush.STARS.splitterReward(AscensionTier.IV) + " auf IV, " + Rush.STARS.splitterReward(AscensionTier.V) + " auf V; keine auf Stufe I";
        h.assertTrue(rewards.contains(seq) && rewardsDe.contains(seqDe), "the splitters per tier: " + seq);
        h.assertTrue(rewards.contains("one and a half times the normal coin loot") && rewardsDe.contains("des Eineinhalbfachen der normalen Münzbeute"), "the coins: " + rewards);
        for (int i = 0; i < AscensionTier.MAX; i++) {
            h.assertTrue(rewards.contains(RUSH_FRAMES.get(i)) && rewardsDe.contains(RUSH_FRAMES_DE.get(i)), "the rush trophy's frame at tier " + (i + 1) + ": " + rewards);
        }
        // The Trial Star takes a piece of gear to stage V, with a Spark of the First (C1).
        h.assertTrue(rewards.contains("a rare material that, with a Spark of the First, takes a piece of gear to stage V")
                && rewardsDe.contains("das mit einem Funken des Ersten ein Ausrüstungsteil auf Stufe V bringt"), "the Trial Star's use: " + rewards + " / " + rewardsDe);
        // One person in the German paragraph, as in the rest of the chapter ("du"): a winner who dies, then the inventory.
        h.assertTrue(rewardsDe.contains("Stirbst du als Sieger, bevor der letzte Boss verschwunden ist, bekommst du alles beim Wiedererscheinen, und was nicht in dein Inventar passt, bekommst du,"),
                "the German winner's death in one person: " + rewardsDe);
        h.assertFalse(rewardsDe.contains("Wer als Sieger"), "no \"wer\" beside \"dein\": " + rewardsDe);
        CoreTests.eq(h, 5, TrialRecords.KEEP, "the best times the text calls five");
        h.assertTrue(en.get(p + "rewards.times").contains("five best times") && de.get(p + "rewards.times").contains("fünf besten Zeiten"), "the best five");

        // The switch: its section and key.
        List<String> path = com.celestialascent.core.ModConfig.ASCENSION_TRIAL_ENABLED.getPath();
        String config = en.get(p + "config"), configDe = de.get(p + "config");
        h.assertTrue(config.contains("section " + path.get(0)) && config.contains(path.get(path.size() - 1))
                && configDe.contains("Abschnitt " + path.get(0)) && configDe.contains(path.get(path.size() - 1)), "the config tip names " + path + ": " + config);
        h.succeed();
    }

    /**
     * B2b's JEI pages: the Trial Star, the rush trophy, the Trial Altar, in both languages with German numbers; the trophy's
     * frames and the altar's radius and seals as the Codex chapter says them.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void trialJeiTexts(GameTestHelper h) {
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        for (String key : List.of("jei.celestialascent.info.trial_star", "jei.celestialascent.info.rush_trophy", "jei.celestialascent.info.trial_altar")) {
            h.assertTrue(en.get(key) != null && !en.get(key).isBlank(), "English " + key + " (run runData?)");
            h.assertTrue(de.get(key) != null && !de.get(key).isBlank() && !de.get(key).equals(en.get(key)), "German " + key);
            h.assertFalse(de.get(key).matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + de.get(key));
            h.assertFalse(de.get(key).matches("(?s).*\\d%.*"), "a space before the percent sign in German: " + de.get(key));
        }
        String star = en.get("jei.celestialascent.info.trial_star"), starDe = de.get("jei.celestialascent.info.trial_star");
        h.assertTrue(star.contains("first win of each rush at each tier") && starDe.contains("ersten Sieg jedes Ansturms auf jeder Stufe"), "the star's first wins: " + star);
        h.assertTrue(star.contains("it takes a piece of gear to stage V at the Ascension Altar.")
                && starDe.contains("bringt er ein Ausrüstungsteil am Aufstiegsaltar auf Stufe V."), "the star is for stage V: " + star + " / " + starDe);
        String trophy = en.get("jei.celestialascent.info.rush_trophy"), trophyDe = de.get("jei.celestialascent.info.rush_trophy");
        for (int i = 0; i < AscensionTier.MAX; i++) {
            h.assertTrue(trophy.contains(RUSH_FRAMES.get(i)) && trophyDe.contains(RUSH_FRAMES_DE.get(i)), "the rush trophy's frame at tier " + (i + 1) + ": " + trophy);
        }
        int radius = (int) TrialStart.ROSTER_RADIUS;
        String altar = en.get("jei.celestialascent.info.trial_altar"), altarDe = de.get("jei.celestialascent.info.trial_altar");
        h.assertTrue(altar.contains("within " + radius + " blocks") && altarDe.contains("Umkreis von " + radius + " Blöcken"), "the altar's page quotes the roster's radius: " + altar);
        h.assertTrue(altar.contains("1 Ascension Seal per boss") && altarDe.contains("1 Aufstiegssiegel je Boss"), "and a seal per boss: " + altar);
        h.succeed();
    }

    /**
     * Each JEI Ascension page fits, in English and German, wrapped as the client's font wraps ({@link FontWidths}): the tier's
     * name between the slots, its health and damage on one line, what it adds within the page.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void jeiAscensionPagesFit(GameTestHelper h) {
        int middle = com.celestialascent.compat.jei.AscensionLayout.middleWidth(), textWrap = com.celestialascent.compat.jei.AscensionLayout.textWrap();
        // The pages are tiers II to V; each lists what it adds and what the tiers below it add (spec §1: kept on higher tiers).
        CoreTests.eq(h, List.of(AscensionTier.II, AscensionTier.III, AscensionTier.IV, AscensionTier.V), com.celestialascent.compat.jei.AscensionLayout.TIERS, "the pages");
        String moves = "jei.celestialascent.ascension.moves", adds = "jei.celestialascent.ascension.adds", rage = "jei.celestialascent.ascension.rage";
        CoreTests.eq(h, List.of(List.of(), List.of(moves), List.of(moves, adds), List.of(moves, adds, rage)),
                com.celestialascent.compat.jei.AscensionLayout.TIERS.stream().map(com.celestialascent.compat.jei.AscensionLayout::addsKeys).toList(),
                "what each page adds");
        Map<String, Float> bottoms = new java.util.LinkedHashMap<>();
        for (String lang : List.of("en_us", "de_de")) {
            Map<String, String> text = langFile(lang);
            h.assertTrue(!text.isEmpty(), "the generated " + lang + " language file");
            h.assertTrue(text.containsKey("jei.celestialascent.ascension.stats"), lang + " has jei.celestialascent.ascension.stats (run runData?)");
            float worst = 0;
            for (AscensionTier t : com.celestialascent.compat.jei.AscensionLayout.TIERS) {
                int i = t.number - 2;
                String title = String.format(java.util.Locale.ROOT, text.get("ascension.celestialascent.tier_line"), t.roman(), text.get(t.nameKey()));
                h.assertTrue(FontWidths.width(title) <= middle, lang + " \"" + title + "\" (" + FontWidths.width(title) + " px) fits between the slots (" + middle + ")");
                String stats = String.format(java.util.Locale.ROOT, text.get("jei.celestialascent.ascension.stats"),
                        pct(AscensionTier.DEFAULT_HEALTH.get(i)), pct(AscensionTier.DEFAULT_DAMAGE.get(i)));
                h.assertTrue(FontWidths.lines(stats, textWrap) == 1, lang + " tier " + t.roman() + ": \"" + stats + "\" (" + FontWidths.width(stats)
                        + " px) on one line (" + textWrap + ")");
                List<Integer> lines = new ArrayList<>();
                for (String key : com.celestialascent.compat.jei.AscensionLayout.addsKeys(t)) {
                    h.assertTrue(text.containsKey(key), lang + " has " + key);
                    lines.add(FontWidths.lines(String.format(java.util.Locale.ROOT, text.get(key)), textWrap));
                }
                worst = Math.max(worst, com.celestialascent.compat.jei.AscensionLayout.textBottom(1, lines));
            }
            bottoms.put(lang, worst);
        }
        for (float bottom : bottoms.values()) {
            h.assertTrue(bottom <= com.celestialascent.compat.jei.AscensionLayout.HEIGHT,
                    "the longest JEI Ascension page ends at " + bottoms + " of " + com.celestialascent.compat.jei.AscensionLayout.HEIGHT + " pixels");
        }
        h.succeed();
    }

    /**
     * The codex's page rules ({@link com.celestialascent.guide.GuidePageFlow}), with made-up text sizes: a heading never
     * ends a page, also when a tip card taller than a page comes right under it, when a tip fits on a page alone but not
     * with its heading, and when a heading follows a heading; and across every real chapter at several text sizes.
     *
     * <p>A list breaks only between its entries, wherever on a page it starts and right under a heading too; only an entry
     * taller than its room (15 lines under a heading, 20 anywhere) splits, two lines left behind. Paragraphs with blank
     * lines between them break as running text, and no page starts with a blank line. Units.keep binds a number to its unit.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void codexHeadingsKeepTheirText(GameTestHelper h) {
        int pageH = 160;
        GuideBook.Text filler = new GuideBook.Text("filler", List.of(), false);
        GuideBook.Heading heading = new GuideBook.Heading("heading");
        // A tip card taller than a page right under a heading: the heading keeps the card's top and two lines.
        GuideBook.Text tallTip = new GuideBook.Text("tall_tip", List.of(), true);
        for (int fill = 1; fill <= 12; fill++) {
            checkFlow(h, "tall tip under a heading, " + fill + " lines before", List.of(filler, heading, tallTip),
                    Map.of(filler, List.of(fill), tallTip, List.of(20)), pageH);
        }
        // A tip that fits on a page alone (147 pixels) but not together with its heading.
        GuideBook.Text bigTip = new GuideBook.Text("big_tip", List.of(), true);
        for (int fill = 1; fill <= 12; fill++) {
            checkFlow(h, "page-sized tip under a heading, " + fill + " lines before", List.of(filler, heading, bigTip),
                    Map.of(filler, List.of(fill), bigTip, List.of(14)), pageH);
        }
        // A heading followed by a heading, anywhere down the page.
        GuideBook.Heading second = new GuideBook.Heading("second");
        GuideBook.Text after = new GuideBook.Text("after", List.of(), false);
        for (int fill = 1; fill <= 14; fill++) {
            checkFlow(h, "heading after a heading, " + fill + " lines before", List.of(filler, heading, second, after),
                    Map.of(filler, List.of(fill), second, List.of(2), after, List.of(3)), pageH);
        }
        // A list (its entries' lines; 0: a blank line, which sets paragraphs apart), anywhere down the page, and under a heading.
        GuideBook.Text list = new GuideBook.Text("list", List.of(), false);
        for (List<Integer> parts : List.of(List.of(3, 3, 3, 3), List.of(1, 5, 2, 7, 3), List.of(15, 2), List.of(2, 20, 2), List.of(6, 0, 3, 5, 5),
                List.of(9, 0, 4, 0, 12, 0, 3))) {
            for (int fill = 1; fill <= 15; fill++) {
                checkFlow(h, "a text of " + parts + " after " + fill + " lines", List.of(filler, list), Map.of(filler, List.of(fill), list, parts), pageH);
                checkFlow(h, "a text of " + parts + " under a heading after " + fill + " lines", List.of(filler, heading, list),
                        Map.of(filler, List.of(fill), list, parts), pageH);
            }
        }
        CoreTests.eq(h, "10\u00A0% mehr, 0,5\u00A0s lang (1\u00A0s); 1.000\u00A0\u2726, 5 sockets, bis 5", com.celestialascent.core.Units.keep("10 % mehr, 0,5 s lang (1 s); 1.000 \u2726, 5 sockets, bis 5"),
                "a number keeps its unit");
        net.minecraft.network.chat.Component pieces = net.minecraft.network.chat.Component.literal("Nur 10 ").append(net.minecraft.network.chat.Component.literal("% Schaden").withStyle(net.minecraft.ChatFormatting.RED));
        net.minecraft.network.chat.MutableComponent kept = com.celestialascent.core.Units.keep(pieces);
        CoreTests.eq(h, "Nur 10\u00A0% Schaden", kept.getString(), "over two pieces too, as a translated %% comes");
        h.assertTrue(kept.getSiblings().getLast().getStyle().getColor() != null, "each piece keeps its style");
        // Every real chapter, at several made-up sizes (a tip's lines and a part's from their lengths): no heading ends a page.
        Map<String, String[]> strings = GuideBook.strings();
        for (int scale = 1; scale <= 5; scale++) {
            int by = scale;
            for (GuideBook.Chapter c : GuideChapters.ALL) {
                // The inscriptions chapter as a player sees it: with every inscription read, and with none.
                for (java.util.Set<String> read : List.of(com.celestialascent.guide.LoreEntries.entries().keySet(), java.util.Set.<String>of())) {
                    List<GuideBook.Element> elements = com.celestialascent.guide.LoreEntries.expand(c, read);
                    Map<GuideBook.Element, List<Integer>> sizes = new java.util.IdentityHashMap<>();
                    for (GuideBook.Element e : elements) {
                        if (e instanceof GuideBook.Heading hd) sizes.put(e, List.of(1 + hd.key().length() % 2));
                        if (e instanceof GuideBook.Text t && t.tip()) sizes.put(e, List.of(1 + (t.key().length() * scale) % 18));
                        if (e instanceof GuideBook.Text t && !t.tip()) {
                            sizes.put(e, java.util.Arrays.stream(strings.get(t.key())[0].split("\n")).map(part -> part.isEmpty() ? 0 : 1 + (part.length() * by) % 12).toList());
                        }
                    }
                    checkFlow(h, c.id() + " at size " + scale + (read.isEmpty() ? "" : " (all read)"), elements, sizes, pageH);
                }
            }
        }
        h.succeed();
    }

    /**
     * Lays the elements out with the given lines (a heading's, 1 without a number, or each part's of a text; 0: a blank line).
     * Fails if a heading ends a page or loses its tip card's start; if a list's entry or a paragraph of up to 4 lines is on
     * two pages though it fits on one (right under a heading: on the heading's), or a longer one leaves a line alone
     * behind; and if a blank line is anything but a gap.
     */
    private static void checkFlow(GameTestHelper h, String what, List<GuideBook.Element> elements, Map<GuideBook.Element, List<Integer>> sizes, int pageH) {
        com.celestialascent.guide.GuidePageFlow.Flow flow = com.celestialascent.guide.GuidePageFlow.flow(elements,
                new com.celestialascent.guide.GuidePageFlow.Measure() {
                    @Override
                    public int titleLines() {
                        return 1;
                    }

                    @Override
                    public int headingLines(GuideBook.Heading hd) {
                        return sizes.getOrDefault(hd, List.of(1)).get(0);
                    }

                    @Override
                    public List<Integer> textLines(GuideBook.Text t) {
                        return sizes.get(t);
                    }
                }, pageH);
        List<com.celestialascent.guide.GuidePageFlow.Piece> pieces = flow.pieces();
        Map<Integer, Map<Integer, Integer>> pages = new java.util.HashMap<>(); // each paragraph line's page, by element and line
        for (int i = 0; i < pieces.size(); i++) {
            var pc = pieces.get(i);
            h.assertTrue(pc.y() + pc.height() <= pageH || pc.y() == 0, what + ": " + pc + " runs past its page");
            if (pc.kind() == com.celestialascent.guide.GuidePageFlow.Kind.LINE) pages.computeIfAbsent(pc.element(), k -> new java.util.HashMap<>()).put(pc.part(), pc.page());
            if (pc.kind() != com.celestialascent.guide.GuidePageFlow.Kind.HEADING || i + 1 >= pieces.size()) continue;
            var next = pieces.get(i + 1);
            h.assertTrue(next.page() == pc.page(), what + ": the heading " + pc + " ends its page (next: " + next + ")");
            if (next.kind() == com.celestialascent.guide.GuidePageFlow.Kind.TIP_TOP && i + 3 < pieces.size()) {
                h.assertTrue(pieces.get(i + 3).page() == pc.page(), what + ": the heading keeps two lines of its tip card");
            }
        }
        int heading = 0; // the pixels of the heading right over the element
        for (int i = 0; i < elements.size(); i++) {
            if (elements.get(i) instanceof GuideBook.Anchor) continue;
            if (elements.get(i) instanceof GuideBook.Text t && !t.tip()) {
                List<Integer> parts = sizes.get(t);
                Map<Integer, Integer> page = pages.get(i);
                CoreTests.eq(h, parts.stream().mapToInt(Integer::intValue).sum(), page.size(), what + ": every line of " + t.key() + " has its place, a blank one none");
                int first = 0;
                for (int k = 0; k < parts.size(); first += Math.max(1, parts.get(k)), k++) {
                    int n = parts.get(k), from = first;
                    if (n == 0) continue;
                    boolean entry = k > 0 && parts.get(k - 1) > 0 || k + 1 < parts.size() && parts.get(k + 1) > 0;
                    int room = k == 0 && heading > 0 ? pageH - heading - 2 : pageH;
                    long behind = java.util.stream.IntStream.range(first, first + n).filter(line -> page.get(line).equals(page.get(from))).count();
                    h.assertTrue(n <= 4 || entry && n * com.celestialascent.guide.GuidePageFlow.LINE <= room ? behind == n : behind >= 2,
                            what + ": " + behind + " of the " + n + " lines of part " + k + " of " + t.key() + " are on the page it starts on");
                }
            }
            heading = elements.get(i) instanceof GuideBook.Heading hd ? com.celestialascent.guide.GuidePageFlow.headingHeight(sizes.getOrDefault(hd, List.of(1)).get(0)) : 0;
        }
    }
}
