package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Stages;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What C1 shows (spec §1.7): the next cost at the station, JEI's choices, the tooltip's choices, the materials' texts. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StageDisplayTests {
    private StageDisplayTests() {}

    static final String DISPLAY = "c1_display";

    private static String boss(ItemStack s) {
        ResourceLocation b = AscensionItems.bossOf(s);
        return b == null ? "none" : b.getPath();
    }

    /**
     * Decision F, adaptation A8: the station shows the next stage's materials in its empty slots, a slot's choices taking
     * turns each second; a filled slot shows nothing, and so does a piece whose next stage is another station's. The
     * station warns when the recipe its slots match would take a piece above stage I back to stage I
     * (EvolutionCosts.resetsStage): a stage IV Void piece's upgrade to Ascendant; not its own stage V, not a stage I piece.
     */
    @GameTest(template = CoreTests.FLOOR, batch = DISPLAY)
    public static void theStationShowsTheNextCost(GameTestHelper h) {
        ItemStack imp = StageFiveTests.at(Empire.CHESTPLATE.get(), 3, 100);
        List<ItemStack> empty = List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        List<ItemStack> at0 = EvolutionCosts.ghosts(Empire.FORGE, imp, empty, 0);
        CoreTests.eq(h, "sentinel_construct", boss(at0.get(0)), "the first listed boss's splitters first");
        CoreTests.eq(h, 2, at0.get(0).getCount(), "two of them");
        h.assertTrue(at0.get(1).is(Empire.COLOSSUS_CORE.get()) && at0.get(2).is(Empire.IMPERIAL_PLATING.get()) && at0.get(2).getCount() == 3,
                "then the Colossus Core and 3 Imperial Plating");
        CoreTests.eq(h, "ender_colossus", boss(EvolutionCosts.ghosts(Empire.FORGE, imp, empty, 20).get(0)), "a second later the other boss's");
        List<ItemStack> filled = EvolutionCosts.ghosts(Empire.FORGE, imp, List.of(StageFiveTests.splitters("ender_colossus", 2), ItemStack.EMPTY, ItemStack.EMPTY), 0);
        h.assertTrue(filled.get(0).isEmpty() && filled.get(1).is(Empire.COLOSSUS_CORE.get()), "a filled slot shows nothing, the others still do");
        h.assertTrue(EvolutionCosts.ghosts(Empire.FORGE, StageFiveTests.titanAt(Titans.HELMET.get(), Element.FROST, 3, 0), empty, 0).stream().allMatch(ItemStack::isEmpty),
                "a titan piece's stage IV is the Titan Forge's");
        h.assertTrue(EvolutionCosts.ghosts(Abyss.ASCENSION, StageFiveTests.at(Empire.HELMET.get(), 5, 0), empty, 0).stream().allMatch(ItemStack::isEmpty),
                "nothing after stage V");
        List<ItemStack> five = EvolutionCosts.ghosts(Abyss.ASCENSION, StageFiveTests.at(Empire.HELMET.get(), 4, 0), empty, 0);
        h.assertTrue(five.get(0).is(Ascendant.SPARK_OF_THE_FIRST.get()) && five.get(1).is(TrialItems.TRIAL_STAR.get()) && five.get(2).is(Empire.COLOSSUS_CORE.get()),
                "stage V at the altar: Spark, Trial Star, Colossus Core");
        ItemStack voidFour = StageFiveTests.at(Abyss.VOID_HELMET.get(), 4, 8000), voidOne = new ItemStack(Abyss.VOID_HELMET.get());
        List<ItemStack> upgrade = List.of(StageFiveTests.of(Abyss.PRIMORDIAL_CORE, 1), StageFiveTests.of(Stars.STAR_CORE, 1), StageFiveTests.of(Abyss.VOID_ESSENCE, 16));
        List<ItemStack> stageFive = List.of(StageFiveTests.of(Ascendant.SPARK_OF_THE_FIRST, 1), StageFiveTests.of(TrialItems.TRIAL_STAR, 1),
                StageFiveTests.of(Abyss.PRIMORDIAL_CORE, 1));
        StationRecipe up = Abyss.ASCENSION.find(voidFour, upgrade), evolve = Abyss.ASCENSION.find(voidFour, stageFive), upOne = Abyss.ASCENSION.find(voidOne, upgrade);
        h.assertTrue(up != null && evolve != null && upOne != null, "the altar takes all three");
        h.assertTrue(EvolutionCosts.resetsStage(voidFour, up), "a stage IV Void piece upgraded to Ascendant starts over: the warning");
        h.assertFalse(EvolutionCosts.resetsStage(voidFour, evolve), "its own stage V: no warning");
        h.assertFalse(EvolutionCosts.resetsStage(voidOne, upOne), "a stage I piece upgraded: nothing to lose");
        h.assertFalse(EvolutionCosts.resetsStage(voidFour, null), "no recipe: no warning");
        h.succeed();
    }

    /** Amendment 1, adaptation A6: JEI's examples carry each slot's choices: the listed bosses' splitters, two each. */
    @GameTest(template = CoreTests.FLOOR, batch = DISPLAY)
    public static void jeiCyclesTheListedBosses(GameTestHelper h) {
        CoreTests.eq(h, Set.of("sentinel_construct", "ender_colossus"), firstSlotBosses(Empire.FORGE, Empire.CHESTPLATE.get(), 3), "the Imperial Forge's stage IV");
        CoreTests.eq(h, Set.of("astral_seraph", "nebula_leviathan", "sun_herald"), firstSlotBosses(Stars.SKY_ALTAR_TYPE, Stars.HELMET.get(), 3), "the Sky Altar's stage IV");
        CoreTests.eq(h, Set.of("frost_titan", "tide_titan", "storm_titan", "magma_titan"),
                firstSlotBosses(Titans.FORGE, Weapons.get(SetId.TITAN, WeaponKind.MULTITOOL).get(), 3), "the titan multitool: any titan's");
        Set<SetId> atTheAltar = new HashSet<>();
        for (StationRecipe r : Abyss.ASCENSION.recipes) {
            for (StationRecipe.Example ex : r.examples().get()) {
                if (Stages.stage(ex.base()) == 4 && Stages.stage(ex.result()) == 5) atTheAltar.add(Stages.setOf(ex.base()));
            }
        }
        CoreTests.eq(h, Set.of(SetId.values()), atTheAltar, "every set's stage V is the Ascension Altar's");
        h.succeed();
    }

    private static Set<String> firstSlotBosses(StationType station, Item piece, int from) {
        Set<String> out = new HashSet<>();
        for (StationRecipe r : station.recipes) {
            for (StationRecipe.Example ex : r.examples().get()) {
                if (!ex.base().is(piece) || Stages.stage(ex.base()) != from) continue;
                for (ItemStack s : ex.choices().get(0)) if (s.getCount() == 2) out.add(boss(s));
            }
        }
        return out;
    }

    /** Adaptation A7: a ready piece's tooltip names every choice of a slot (both Imperial bosses' splitters). */
    @GameTest(template = CoreTests.FLOOR, batch = DISPLAY)
    public static void theTooltipNamesEveryChoice(GameTestHelper h) {
        Set<String> found = EvolutionSplitTests.tooltipKeys(StageFiveTests.at(Empire.CHESTPLATE.get(), 3, 4000));
        h.assertTrue(found.contains("entity.celestialascent.sentinel_construct") && found.contains("entity.celestialascent.ender_colossus"),
                "both bosses' splitters are named: " + found);
        h.succeed();
    }

    /**
     * Spec §1.7, adaptation A9: the splitter, the Trial Star and the Spark say what stage they are for, in their tooltips and
     * JEI pages, in both languages; "Evolution 2.0" is said nowhere any more.
     */
    @GameTest(template = CoreTests.FLOOR, batch = DISPLAY)
    public static void theMaterialsSayWhatTheyAreFor(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (String key : List.of("tooltip.celestialascent.ascension_splitter", "jei.celestialascent.info.ascension_splitter")) {
            h.assertTrue(en.get(key).contains("stage IV") && de.get(key).contains("Stufe IV"), "the splitter is for stage IV: " + key);
        }
        for (String key : List.of("tooltip.celestialascent.trial_star", "jei.celestialascent.info.trial_star", "tooltip.celestialascent.spark_of_the_first",
                "jei.celestialascent.info.spark_of_the_first")) {
            h.assertTrue(en.get(key).contains("stage V") && de.get(key).contains("Stufe V"), "for stage V: " + key);
        }
        for (var e : en.entrySet()) h.assertFalse(e.getValue().contains("Evolution 2.0"), "English still says Evolution 2.0: " + e.getKey());
        for (var e : de.entrySet()) h.assertFalse(e.getValue().contains("Evolution 2.0"), "German still says Evolution 2.0: " + e.getKey());
        Map<Item, String> lineOf = Map.of(AscensionItems.SPLITTER.get(), "tooltip.celestialascent.ascension_splitter", TrialItems.TRIAL_STAR.get(),
                "tooltip.celestialascent.trial_star", Ascendant.SPARK_OF_THE_FIRST.get(), "tooltip.celestialascent.spark_of_the_first");
        for (var e : lineOf.entrySet()) {
            List<Component> lines = new ArrayList<>();
            e.getKey().appendHoverText(new ItemStack(e.getKey()), Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
            Set<String> found = new HashSet<>();
            for (Component l : lines) EvolutionSplitTests.keys(l, found);
            h.assertTrue(found.contains(e.getValue()), e.getKey() + "'s tooltip line");
        }
        h.succeed();
    }
}
