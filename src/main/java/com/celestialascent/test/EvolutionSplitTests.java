package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.CAReg;
import com.celestialascent.empire.Empire;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Numerals;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.evolution.Stages;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.TitanArmorItem;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** The stage logic in evolution/ (C1 decision C.2): the same components and numbers, ArmorStages handing them on. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EvolutionSplitTests {
    private EvolutionSplitTests() {}

    /** Each set's own station block: where its stages II to IV are done (stage V is the Ascension Altar's for every set). */
    static final Map<SetId, Supplier<? extends ItemLike>> STATION_BLOCK = Map.of(SetId.TITAN, Titans.TITAN_FORGE, SetId.IMPERIAL, Empire.IMPERIAL_FORGE,
            SetId.STELLAR, Stars.SKY_ALTAR, SetId.VOID, Abyss.VOID_INFUSER, SetId.ASCENDANT, Abyss.ASCENSION_ALTAR);

    /** Every translation key in a component, its siblings and its arguments. */
    static void keys(Component c, Set<String> out) {
        if (c.getContents() instanceof TranslatableContents t) {
            out.add(t.getKey());
            for (Object a : t.getArgs()) if (a instanceof Component ac) keys(ac, out);
        }
        for (Component s : c.getSiblings()) keys(s, out);
    }

    /** Every translation key in a stack's evolution tooltip. */
    static Set<String> tooltipKeys(ItemStack s) {
        List<Component> lines = new ArrayList<>();
        ArmorStages.tooltip(s, lines);
        Set<String> out = new HashSet<>();
        for (Component line : lines) keys(line, out);
        return out;
    }

    private static boolean names(ItemStack piece, Supplier<? extends ItemLike> block) {
        ItemStack at = EvolutionCosts.stationFor(piece);
        return at != null && at.is(block.get().asItem());
    }

    /**
     * The components keep their ids (old saves read them), ArmorStages hands on the very same objects, the numerals come
     * from one helper (AscensionTier's too), and a station step reads as before: an Imperial helmet at stage I evolves at
     * the Imperial Forge with 3 Imperial Plating and 2 Ender Gears; stage II adds 1 armour and 0.5 toughness. The station
     * a piece's texts name (the tooltip's ready line, the resonance-full message) is its next step's: the set's own up to
     * stage IV, the Ascension Altar for stage V, none after it.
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
        h.assertTrue(names(helm, Empire.IMPERIAL_FORGE), "a stage I Imperial piece names the Imperial Forge");
        h.assertTrue(names(EvolutionCosts.sample(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get(), Element.FROST, 1), Titans.TITAN_FORGE),
                "a stage I frost titan sword names the Titan Forge");
        List<String> wrong = new ArrayList<>();
        for (var holder : CAReg.ITEMS.getEntries()) {
            Item item = holder.get();
            SetId set = Stages.setOf(item);
            if (set == null) continue;
            boolean elemental = item instanceof TitanArmorItem || (item instanceof CelestialWeapon w && set == SetId.TITAN && w.kind().fights());
            List<Element> elements = new ArrayList<>();
            elements.add(null);
            if (elemental) elements.addAll(List.of(Element.values()));
            for (Element el : elements) {
                String name = set.key + ": " + BuiltInRegistries.ITEM.getKey(item).getPath() + (el == null ? "" : "/" + el);
                if (!names(EvolutionCosts.sample(item, el, 3), STATION_BLOCK.get(set))) wrong.add(name + " at stage III does not name its set's station");
                if (!names(EvolutionCosts.sample(item, el, 4), Abyss.ASCENSION_ALTAR)) wrong.add(name + " at stage IV does not name the Ascension Altar");
                if (EvolutionCosts.stationFor(EvolutionCosts.sample(item, el, Stages.MAX_STAGE)) != null) wrong.add(name + " at its last stage names a station");
            }
        }
        CoreTests.eq(h, List.of(), wrong, "the stations a piece's texts name");
        Set<String> ready = tooltipKeys(EvolutionCosts.sample(Empire.HELMET.get(), null, 1));
        h.assertTrue(ready.contains("block.celestialascent.imperial_forge"), "a ready Imperial helmet's tooltip names the Imperial Forge: " + ready);
        Set<String> readyFour = tooltipKeys(EvolutionCosts.sample(Empire.HELMET.get(), null, 4));
        h.assertTrue(readyFour.contains("block.celestialascent.ascension_altar"), "a ready stage IV helmet's tooltip names the Ascension Altar: " + readyFour);
        h.succeed();
    }
}
