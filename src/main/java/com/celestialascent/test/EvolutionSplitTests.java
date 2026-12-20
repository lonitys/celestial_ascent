package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.evolution.Stages;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The stage logic in evolution/ (C1 decision C.2): the same components and numbers, ArmorStages handing them on. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EvolutionSplitTests {
    private EvolutionSplitTests() {}

    /**
     * The components keep their ids (old saves read them), ArmorStages hands on the very same objects, the numerals come
     * from one helper (AscensionTier's too), and a station step reads as before: an Imperial helmet at stage I evolves at
     * the Imperial Forge with 3 Imperial Plating and 2 Ender Gears; stage II adds 1 armour and 0.5 toughness.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void theSplitKeepsIdsValuesAndNumerals(GameTestHelper h) {
        CoreTests.eq(h, "celestialascent:armor_stage", String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(Stages.STAGE.get())),
                "the stage component's id");
        CoreTests.eq(h, "celestialascent:resonance", String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(Stages.RESONANCE.get())),
                "the resonance component's id");
        h.assertTrue(ArmorStages.STAGE == Stages.STAGE && ArmorStages.RESONANCE == Stages.RESONANCE, "ArmorStages hands on the same components");
        CoreTests.eq(h, Stages.MAX_STAGE, ArmorStages.MAX_STAGE, "one MAX_STAGE");
        String[] want = {"I", "II", "III", "IV", "V"};
        for (int n = 1; n <= 5; n++) {
            CoreTests.eq(h, want[n - 1], Numerals.roman(n), "the numeral of " + n);
            CoreTests.eq(h, Numerals.roman(n), AscensionTier.roman(n), "AscensionTier's numeral of " + n);
        }
        CoreTests.eq(h, "I", Numerals.roman(0), "0 reads I");
        CoreTests.eq(h, "V", Numerals.roman(9), "above V reads V");
        ItemStack helm = new ItemStack(Empire.HELMET.get());
        EvolutionCosts.Step step = EvolutionCosts.step(helm);
        h.assertTrue(step != null && step.station() == Empire.FORGE, "a stage I Imperial piece evolves at the Imperial Forge");
        CoreTests.eq(h, 2, step.mats().size(), "two materials");
        h.assertTrue(step.mats().get(0).ingredient().test(new ItemStack(Empire.IMPERIAL_PLATING.get())) && step.mats().get(0).count() == 3,
                "3 Imperial Plating first");
        h.assertTrue(step.mats().get(1).ingredient().test(new ItemStack(Empire.ENDER_GEAR.get())) && step.mats().get(1).count() == 2,
                "then 2 Ender Gears");
        CoreTests.eq(h, 1.0, StageValues.armor(2), "stage II: +1 armour");
        CoreTests.eq(h, 0.5, StageValues.toughness(2), "stage II: +0.5 toughness");
        for (SetId family : SetId.values()) {
            CoreTests.eq(h, 1, StageValues.weaponDamage(family, 2), "stage II: +1 damage, " + family.key);
        }
        h.succeed();
    }
}
