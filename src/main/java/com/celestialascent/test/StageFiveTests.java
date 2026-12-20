package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidAbilities;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.station.StationBlockEntity;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.ImperialAbilities;
import com.celestialascent.evolution.EvolutionCosts;
import com.celestialascent.evolution.Resonance;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.evolution.Stages;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.TitanArmorItem;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.Weapons;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Stages IV and V (C1, spec §1): resonance 4000 and 8000, stage IV at the set's station with two splitters of one of the
 * set's bosses, stage V at the Ascension Altar with a Spark of the First and a Trial Star, the values and weapon rows at
 * IV and V, the recast cooldowns, the gear score, old pieces and the numerals.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StageFiveTests {
    private StageFiveTests() {}

    static final String STAGES = "c1_stages";

    static ItemStack at(Item item, int stage, int resonance) {
        ItemStack s = new ItemStack(item);
        s.set(Stages.STAGE.get(), stage);
        if (resonance > 0) s.set(Stages.RESONANCE.get(), resonance);
        return s;
    }

    static ItemStack titanAt(Item item, Element e, int stage, int resonance) {
        ItemStack s = at(item, stage, resonance);
        s.set(Titans.ELEMENT.get(), e);
        return s;
    }

    static ItemStack splitters(String boss, int n) {
        return AscensionItems.splitter(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss), n);
    }

    static ItemStack of(java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> item, int n) {
        return new ItemStack(item.get(), n);
    }

    /** What a station's recipe for these slots makes of the base, or an empty stack when the station refuses them. */
    static ItemStack resultAt(StationType station, ItemStack base, ItemStack... mats) {
        StationRecipe r = station.find(base, List.of(mats));
        return r == null ? ItemStack.EMPTY : r.result().apply(base.copy());
    }

    /** The stage a station's recipe for these slots gives, or 0 when the station refuses them. */
    static int evolveAt(StationType station, ItemStack base, ItemStack... mats) {
        ItemStack out = resultAt(station, base, mats);
        return out.isEmpty() ? 0 : Stages.stage(out);
    }

    /** Each set's own station: where its stage IV is done (stage V is the Ascension Altar's for every set). */
    static final Map<SetId, StationType> STATION = Map.of(SetId.TITAN, Titans.FORGE, SetId.IMPERIAL, Empire.FORGE, SetId.STELLAR,
            Stars.SKY_ALTAR_TYPE, SetId.VOID, Abyss.INFUSER, SetId.ASCENDANT, Abyss.ASCENSION);

    /**
     * Every evolving item (the 20 armour pieces and the 15 weapons; titan pieces and titan swords and battleaxes in each of
     * the four elements: 53 cases) at stage {@code from} with full resonance: its step is at the right station (its set's
     * at III, the Ascension Altar at IV), and that station takes it one stage on with each slot's first listed material.
     * The problems found, empty when every case holds.
     */
    static List<String> everyItemsStep(int from) {
        List<String> problems = new ArrayList<>();
        int cases = 0;
        for (var holder : CAReg.ITEMS.getEntries()) {
            Item item = holder.get();
            SetId set = Stages.setOf(item);
            if (set == null) continue;
            boolean elemental = item instanceof TitanArmorItem || (item instanceof CelestialWeapon w && set == SetId.TITAN && w.kind().fights());
            for (Element el : elemental ? Element.values() : new Element[]{null}) {
                cases++;
                String name = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath() + (el == null ? "" : "/" + el);
                ItemStack base = EvolutionCosts.sample(item, el, from);
                EvolutionCosts.Step step = EvolutionCosts.step(base);
                StationType want = from >= 4 ? Abyss.ASCENSION : STATION.get(set);
                if (step == null || step.station() != want) {
                    problems.add(name + ": not at its station");
                    continue;
                }
                ItemStack[] mats = step.mats().stream().map(m -> m.ingredient().getItems()[0].copyWithCount(m.count())).toArray(ItemStack[]::new);
                if (evolveAt(want, base, mats) != from + 1) problems.add(name + ": its own materials do not take it to stage " + (from + 1));
            }
        }
        if (cases != 53) problems.add(cases + " cases, not 53");
        return problems;
    }

    /** Spec §1.1: 600, 1800, 4000, 8000; full resonance stops at what the next stage needs; stage V is the last. */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void resonanceLeadsToStagesFourAndFive(GameTestHelper h) {
        CoreTests.eq(h, 5, Stages.MAX_STAGE, "five stages");
        int[] need = {600, 1800, 4000, 8000, 0};
        for (int st = 1; st <= 5; st++) {
            CoreTests.eq(h, need[st - 1], Stages.required(at(Empire.HELMET.get(), st, 0)), "resonance to leave stage " + st);
        }
        ItemStack three = at(Empire.HELMET.get(), 3, 0);
        Resonance.resonate(three, 100_000, h.getLevel());
        CoreTests.eq(h, 4000, Stages.resonance(three), "a stage III piece fills up to stage IV's 4000");
        h.assertTrue(Stages.ready(three), "and is ready");
        ItemStack four = at(Empire.HELMET.get(), 4, 7999);
        h.assertFalse(Stages.ready(four), "7999 of 8000 is not ready");
        ItemStack five = Stages.evolve(at(Empire.HELMET.get(), 4, 8000));
        CoreTests.eq(h, 5, Stages.stage(five), "IV evolves into V");
        h.assertFalse(Stages.ready(five) || Resonance.resonate(five, 1000, h.getLevel()), "nothing grows past stage V");
        CoreTests.eq(h, 5, Stages.stage(Stages.evolve(five)), "V stays V");
        h.succeed();
    }

    /**
     * Spec §1.4: the stage codec reads 1 to 5 (old saves' 2 and 3 unchanged), refuses 0 and 6; a stage III piece with
     * stage IV's resonance evolves on at its station, a stage II piece still evolves with stage III's old materials.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void oldPiecesReadAndEvolveOn(GameTestHelper h) {
        var codec = Stages.STAGE.get().codecOrThrow();
        for (int st = 1; st <= 5; st++) {
            CoreTests.eq(h, st, codec.parse(NbtOps.INSTANCE, IntTag.valueOf(st)).getOrThrow(), "stage " + st + " reads");
        }
        h.assertTrue(codec.parse(NbtOps.INSTANCE, IntTag.valueOf(6)).error().isPresent(), "stage 6 is refused");
        h.assertTrue(codec.parse(NbtOps.INSTANCE, IntTag.valueOf(0)).error().isPresent(), "stage 0 is refused");
        ItemStack two = at(Abyss.VOID_HELMET.get(), 2, 1800);
        CoreTests.eq(h, 3, evolveAt(Abyss.INFUSER, two, of(Abyss.PRIMORDIAL_CORE, 1), of(Abyss.VOID_ESSENCE, 12)), "II to III as before");
        ItemStack three = at(Abyss.VOID_HELMET.get(), 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Abyss.INFUSER, three, splitters("void_sovereign", 2), of(Abyss.PRIMORDIAL_CORE, 1)), "an old stage III piece goes on to IV");
        CoreTests.eq(h, 0, evolveAt(Abyss.INFUSER, at(Abyss.VOID_HELMET.get(), 3, 3999), splitters("void_sovereign", 2), of(Abyss.PRIMORDIAL_CORE, 1)),
                "not without full resonance");
        CoreTests.eq(h, 0, evolveAt(Abyss.INFUSER, three, of(Abyss.PRIMORDIAL_CORE, 1), of(Abyss.VOID_ESSENCE, 12)), "never with stage III's materials");
        h.succeed();
    }

    /**
     * Spec §1.2 with amendment 1: stage IV at the set's own station, two splitters of one listed boss in the first slot,
     * then the set's material; another set's boss, a single splitter, a plain splitter and the wrong station are refused;
     * and every evolving item's stage IV at its set's station ({@link #everyItemsStep}).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void stageFourAtTheSetStations(GameTestHelper h) {
        ItemStack imp = at(Empire.CHESTPLATE.get(), 3, 4000);
        for (String boss : List.of("sentinel_construct", "ender_colossus")) {
            CoreTests.eq(h, 4, evolveAt(Empire.FORGE, imp, splitters(boss, 2), of(Empire.COLOSSUS_CORE, 1), of(Empire.IMPERIAL_PLATING, 3)), "Imperial with " + boss);
        }
        CoreTests.eq(h, 0, evolveAt(Empire.FORGE, imp, splitters("ender_colossus", 1), of(Empire.COLOSSUS_CORE, 1), of(Empire.IMPERIAL_PLATING, 3)), "one splitter is not two");
        CoreTests.eq(h, 0, evolveAt(Empire.FORGE, imp, splitters("astral_seraph", 2), of(Empire.COLOSSUS_CORE, 1), of(Empire.IMPERIAL_PLATING, 3)), "a Celestial's splitter is not the Empire's");
        CoreTests.eq(h, 0, evolveAt(Empire.FORGE, imp, of(AscensionItems.SPLITTER, 2), of(Empire.COLOSSUS_CORE, 1), of(Empire.IMPERIAL_PLATING, 3)), "a plain splitter names no boss");
        ItemStack stel = at(Stars.LEGGINGS.get(), 3, 4000);
        for (String boss : List.of("astral_seraph", "nebula_leviathan", "sun_herald")) {
            CoreTests.eq(h, 4, evolveAt(Stars.SKY_ALTAR_TYPE, stel, splitters(boss, 2), of(Stars.STAR_CORE, 1)), "Stellar with " + boss);
        }
        CoreTests.eq(h, 0, evolveAt(Stars.SKY_ALTAR_TYPE, stel, splitters("void_sovereign", 2), of(Stars.STAR_CORE, 1)), "the Sovereign's splitter is the Void set's");
        ItemStack vd = at(Abyss.VOID_BOOTS.get(), 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Abyss.INFUSER, vd, splitters("void_sovereign", 2), of(Abyss.PRIMORDIAL_CORE, 1)), "Void with the Sovereign's");
        CoreTests.eq(h, 0, evolveAt(Abyss.INFUSER, vd, splitters("first_ascendant", 2), of(Abyss.PRIMORDIAL_CORE, 1)), "the First Ascendant's is the Ascendant set's");
        ItemStack asc = at(Abyss.ASC_HELMET.get(), 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Abyss.ASCENSION, asc, splitters("first_ascendant", 2), of(Abyss.PRIMORDIAL_CORE, 1), of(Stars.STAR_CORE, 1)), "Ascendant at the altar");
        CoreTests.eq(h, 0, evolveAt(Abyss.ASCENSION, imp, splitters("sentinel_construct", 2), of(Empire.COLOSSUS_CORE, 1), of(Empire.IMPERIAL_PLATING, 3)),
                "an Imperial piece's stage IV is not done at the altar");
        ItemStack sword = at(Weapons.get(SetId.STELLAR, WeaponKind.SWORD).get(), 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Stars.SKY_ALTAR_TYPE, sword, splitters("sun_herald", 2), of(Stars.STAR_CORE, 1)), "a Stellar sword like its set");
        CoreTests.eq(h, List.of(), everyItemsStep(3), "every evolving item's stage IV");
        h.succeed();
    }

    /** Titan items follow their element: its titan's splitters and its cores; the titan multitool takes any titan's and any core. */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void titanStageFourFollowsTheElement(GameTestHelper h) {
        ItemStack frost = titanAt(Titans.HELMET.get(), Element.FROST, 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Titans.FORGE, frost, splitters("frost_titan", 2), of(Titans.CORES.get(Element.FROST), 2)), "frost: the Frost Titan's and frost cores");
        CoreTests.eq(h, 0, evolveAt(Titans.FORGE, frost, splitters("tide_titan", 2), of(Titans.CORES.get(Element.FROST), 2)), "frost: not the Tide Titan's");
        CoreTests.eq(h, 0, evolveAt(Titans.FORGE, frost, splitters("frost_titan", 2), of(Titans.CORES.get(Element.MAGMA), 2)), "frost: not magma cores");
        CoreTests.eq(h, 0, evolveAt(Titans.FORGE, frost, splitters("frost_titan", 2), of(Titans.CORES.get(Element.FROST), 1)), "frost: two cores");
        ItemStack axe = titanAt(Weapons.get(SetId.TITAN, WeaponKind.BATTLEAXE).get(), Element.STORM, 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Titans.FORGE, axe, splitters("storm_titan", 2), of(Titans.CORES.get(Element.STORM), 2)), "a storm battleaxe: the Storm Titan's");
        CoreTests.eq(h, 0, evolveAt(Titans.FORGE, axe, splitters("magma_titan", 2), of(Titans.CORES.get(Element.STORM), 2)), "a storm battleaxe: not the Magma Titan's");
        ItemStack tool = at(Weapons.get(SetId.TITAN, WeaponKind.MULTITOOL).get(), 3, 4000);
        CoreTests.eq(h, 4, evolveAt(Titans.FORGE, tool, splitters("magma_titan", 2), of(Titans.CORES.get(Element.TIDE), 2)), "the multitool: any titan's, any core");
        CoreTests.eq(h, 0, evolveAt(Titans.FORGE, tool, splitters("sentinel_construct", 2), of(Titans.CORES.get(Element.TIDE), 2)), "the multitool: only a titan's");
        h.succeed();
    }

    /**
     * Stage V at the Ascension Altar for every set: a Spark, a Trial Star, then the set's material; never at a set's own
     * station; and every evolving item's stage V there ({@link #everyItemsStep}). The altar keeps a Void piece's two recipes
     * apart by the first slot: with a Spark it stays Void at stage V, with a Primordial Core it becomes Ascendant as before.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void stageFiveAtTheAscensionAltar(GameTestHelper h) {
        ItemStack spark = of(Ascendant.SPARK_OF_THE_FIRST, 1), star = of(TrialItems.TRIAL_STAR, 1);
        Map<Item, ItemStack> material = Map.of(Empire.HELMET.get(), of(Empire.COLOSSUS_CORE, 1), Stars.HELMET.get(), of(Stars.STAR_CORE, 1),
                Abyss.VOID_HELMET.get(), of(Abyss.PRIMORDIAL_CORE, 1), Abyss.ASC_HELMET.get(), of(Empire.DRAGON_HEART, 1));
        for (var e : material.entrySet()) {
            ItemStack four = at(e.getKey(), 4, 8000);
            CoreTests.eq(h, 5, evolveAt(Abyss.ASCENSION, four, spark, star, e.getValue()), e.getKey() + ": V at the altar");
            CoreTests.eq(h, 0, evolveAt(Abyss.ASCENSION, four, spark, e.getValue()), e.getKey() + ": not without the Trial Star");
        }
        ItemStack imp = at(Empire.HELMET.get(), 4, 8000);
        CoreTests.eq(h, 0, evolveAt(Empire.FORGE, imp, spark, star, of(Empire.COLOSSUS_CORE, 1)), "not at the Imperial Forge");
        ItemStack frost = titanAt(Titans.CHESTPLATE.get(), Element.FROST, 4, 8000);
        CoreTests.eq(h, 5, evolveAt(Abyss.ASCENSION, frost, spark, star, of(Titans.CORES.get(Element.FROST), 2)), "titan: two cores of its element");
        CoreTests.eq(h, 0, evolveAt(Abyss.ASCENSION, frost, spark, star, of(Titans.CORES.get(Element.TIDE), 2)), "titan: not another element's");
        ItemStack tool = at(Weapons.get(SetId.TITAN, WeaponKind.MULTITOOL).get(), 4, 8000);
        CoreTests.eq(h, 5, evolveAt(Abyss.ASCENSION, tool, spark, star, of(Titans.CORES.get(Element.MAGMA), 2)), "the titan multitool: any two cores");
        CoreTests.eq(h, 0, evolveAt(Abyss.ASCENSION, at(Empire.HELMET.get(), 4, 7999), spark, star, of(Empire.COLOSSUS_CORE, 1)), "not without full resonance");
        CoreTests.eq(h, List.of(), everyItemsStep(4), "every evolving item's stage V");
        ItemStack voidFour = at(Abyss.VOID_HELMET.get(), 4, 8000);
        ItemStack five = resultAt(Abyss.ASCENSION, voidFour, spark, star, of(Abyss.PRIMORDIAL_CORE, 1));
        h.assertTrue(five.is(Abyss.VOID_HELMET.get()) && Stages.stage(five) == 5, "a Void piece's stage V keeps it Void: " + five);
        ItemStack up = resultAt(Abyss.ASCENSION, voidFour, of(Abyss.PRIMORDIAL_CORE, 1), of(Stars.STAR_CORE, 1), of(Abyss.VOID_ESSENCE, 16));
        h.assertTrue(up.is(Abyss.ASC_HELMET.get()) && Stages.stage(up) == 1, "a stage IV Void piece still upgrades to Ascendant, starting over: " + up);
        h.succeed();
    }

    private static double sum(ItemStack s, EquipmentSlot slot, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr) {
        double[] out = {0};
        s.forEachModifier(slot, (a, mod) -> {
            if (a.is(attr)) out[0] += mod.amount();
        });
        return out[0];
    }

    /**
     * Spec §1.3: per piece +3 armour, +1.5 toughness, +0.10 knockback resistance at IV; +4, +2, +0.15 at V, on top of what
     * the piece has at stage I (the Imperial set's own 0.2 knockback resistance a piece among it); stage modifier ids.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void armourValuesAtStagesFourAndFive(GameTestHelper h) {
        double[] armor = {0, 1, 2, 3, 4}, tough = {0, 0.5, 1, 1.5, 2}, kb = {0, 0, 0.05, 0.10, 0.15};
        ItemStack one = new ItemStack(Empire.CHESTPLATE.get());
        double a1 = sum(one, EquipmentSlot.CHEST, Attributes.ARMOR), t1 = sum(one, EquipmentSlot.CHEST, Attributes.ARMOR_TOUGHNESS),
                k1 = sum(one, EquipmentSlot.CHEST, Attributes.KNOCKBACK_RESISTANCE);
        for (int st = 1; st <= 5; st++) {
            ItemStack s = at(Empire.CHESTPLATE.get(), st, 0);
            GearScoreTests.near(h, a1 + armor[st - 1], sum(s, EquipmentSlot.CHEST, Attributes.ARMOR), 1e-9, "armour at stage " + st);
            GearScoreTests.near(h, t1 + tough[st - 1], sum(s, EquipmentSlot.CHEST, Attributes.ARMOR_TOUGHNESS), 1e-9, "toughness at stage " + st);
            GearScoreTests.near(h, k1 + kb[st - 1], sum(s, EquipmentSlot.CHEST, Attributes.KNOCKBACK_RESISTANCE), 1e-9, "knockback resistance at stage " + st);
            CoreTests.eq(h, armor[st - 1], StageValues.armor(st), "StageValues.armor(" + st + ")");
        }
        boolean[] ids = {false};
        at(Empire.CHESTPLATE.get(), 5, 0).forEachModifier(EquipmentSlot.CHEST, (a, mod) -> {
            // Every modifier is visited (the piece's own knockback resistance too): any one of them with the stage id will do.
            if (a.is(Attributes.KNOCKBACK_RESISTANCE)) ids[0] |= Stages.isStageModifier(mod.id()) && mod.id().getPath().equals("stage_knockback_chest");
        });
        h.assertTrue(ids[0], "stage V's knockback resistance has a stage modifier id");
        h.succeed();
    }

    /** A weapon family's damage over its stage I, stage by stage I to V ({@link StageValues#weaponDamage}). */
    static List<Integer> damageRow(SetId family) {
        return IntStream.rangeClosed(1, 5).mapToObj(st -> StageValues.weaponDamage(family, st)).toList();
    }

    /**
     * Spec §1.3 and decision D.2 as extended (the coordinator's decision R1): swords and battleaxes of every weapon family
     * get what StageValues gives them, the spec's +3 and +4 to start with; in each family III's +2 < IV < V, V at most
     * {@link StageValues#WEAPON_DAMAGE_CAP}; a later family's sword (battleaxe) at stage V deals at least an earlier one's
     * (titan, imperial, stellar, void, ascendant; base damage plus bonus). The multitool +3 and +4 mining speed (never
     * tuned); Tide's knockback 2.5 and 3.
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void weaponValuesAtStagesFourAndFive(GameTestHelper h) {
        // The start values (spec §1.3, decision D.1): +1 a stage in every family; only the tier bench's tuning moves IV and V.
        for (SetId family : SetId.values()) CoreTests.eq(h, List.of(0, 1, 2, 3, 4), damageRow(family), family.key + "'s weapon damage by stage");
        List<String> problems = new ArrayList<>();
        for (SetId family : SetId.values()) {
            List<Integer> d = damageRow(family);
            if (!d.subList(0, 3).equals(List.of(0, 1, 2)) || d.get(3) <= d.get(2) || d.get(4) <= d.get(3) || d.get(4) > StageValues.WEAPON_DAMAGE_CAP) {
                problems.add(family.key + " " + d);
            }
            for (WeaponKind kind : List.of(WeaponKind.SWORD, WeaponKind.BATTLEAXE)) {
                Item weapon = Weapons.get(family, kind).get();
                double d1 = sum(new ItemStack(weapon), EquipmentSlot.MAINHAND, Attributes.ATTACK_DAMAGE);
                for (int st = 1; st <= 5; st++) {
                    double applied = sum(at(weapon, st, 0), EquipmentSlot.MAINHAND, Attributes.ATTACK_DAMAGE);
                    if (Math.abs(applied - (d1 + StageValues.weaponDamage(family, st))) > 1e-9) problems.add(family.key + " " + kind.key + " at stage " + st + ": " + applied);
                }
            }
        }
        for (WeaponKind kind : List.of(WeaponKind.SWORD, WeaponKind.BATTLEAXE)) {
            for (int f = 1; f < SetId.values().length; f++) {
                SetId earlier = SetId.values()[f - 1], later = SetId.values()[f];
                int a = WeaponTier.of(earlier).damage(kind) + StageValues.weaponDamage(earlier, 5), b = WeaponTier.of(later).damage(kind) + StageValues.weaponDamage(later, 5);
                if (b < a) problems.add(later.key + " " + kind.key + " at stage V (" + b + ") below " + earlier.key + "'s (" + a + ")");
            }
        }
        CoreTests.eq(h, List.of(), problems, "the weapon families' stage damage and its bounds");
        Item tool = Weapons.get(SetId.VOID, WeaponKind.MULTITOOL).get();
        float m1 = new ItemStack(tool).getDestroySpeed(Blocks.STONE.defaultBlockState());
        for (int st = 1; st <= 5; st++) {
            GearScoreTests.near(h, m1 + (st - 1), at(tool, st, 0).getDestroySpeed(Blocks.STONE.defaultBlockState()), 1e-6, "mining speed at stage " + st);
        }
        ItemStack tide = titanAt(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get(), Element.TIDE, 5, 0);
        GearScoreTests.near(h, 3, sum(tide, EquipmentSlot.MAINHAND, Attributes.ATTACK_KNOCKBACK), 1e-9, "Tide's knockback at stage V");
        h.succeed();
    }

    /** Spec §1.3: every weapon row has five entries, each rising (the Ender cooldown falling to its floor), at the design values. */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void weaponRowsRiseWithTheirFloors(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (int st = 2; st <= 5; st++) {
            int p = st - 1;
            if (WeaponAbilities.frostTicks(st) <= WeaponAbilities.frostTicks(p)) problems.add("frost at " + st);
            if (WeaponAbilities.tideKnockback(st) <= WeaponAbilities.tideKnockback(p)) problems.add("tide at " + st);
            if (WeaponAbilities.stormTargets(st) <= WeaponAbilities.stormTargets(p)) problems.add("storm targets at " + st);
            if (WeaponAbilities.stormShare(st) <= WeaponAbilities.stormShare(p)) problems.add("storm share at " + st);
            if (WeaponAbilities.magmaSeconds(st) <= WeaponAbilities.magmaSeconds(p)) problems.add("magma at " + st);
            if (WeaponAbilities.enderRange(st) <= WeaponAbilities.enderRange(p)) problems.add("ender range at " + st);
            if (WeaponAbilities.enderCooldown(st) >= WeaponAbilities.enderCooldown(p)) problems.add("ender cooldown at " + st);
            if (WeaponAbilities.starDamage(st) <= WeaponAbilities.starDamage(p)) problems.add("star damage at " + st);
            if (WeaponAbilities.voidPierce(st) <= WeaponAbilities.voidPierce(p)) problems.add("void pierce at " + st);
            if (WeaponAbilities.voidHeal(st) <= WeaponAbilities.voidHeal(p)) problems.add("void heal at " + st);
            if (WeaponAbilities.oreRadius(st) <= WeaponAbilities.oreRadius(p)) problems.add("ore radius at " + st);
            if (WeaponAbilities.enderCooldown(st) < WeaponAbilities.ENDER_COOLDOWN_FLOOR) problems.add("ender cooldown below its floor at " + st);
            if (WeaponAbilities.voidPierce(st) > WeaponAbilities.VOID_PIERCE_CAP + 1e-6) problems.add("void pierce above its cap at " + st);
        }
        CoreTests.eq(h, List.of(), problems, "rows that do not rise");
        CoreTests.eq(h, List.of(120, 140), List.of(WeaponAbilities.frostTicks(4), WeaponAbilities.frostTicks(5)), "frost IV/V");
        CoreTests.eq(h, List.of(12, 14, 100, 85), List.of(WeaponAbilities.enderRange(4), WeaponAbilities.enderRange(5),
                WeaponAbilities.enderCooldown(4), WeaponAbilities.enderCooldown(5)), "ender IV/V");
        CoreTests.eq(h, List.of(10f, 12f), List.of(WeaponAbilities.starDamage(4), WeaponAbilities.starDamage(5)), "star damage IV/V");
        CoreTests.eq(h, List.of(0.45f, 0.5f, 0.14f, 0.16f), List.of(WeaponAbilities.voidPierce(4), WeaponAbilities.voidPierce(5),
                WeaponAbilities.voidHeal(4), WeaponAbilities.voidHeal(5)), "void IV/V");
        CoreTests.eq(h, List.of(10, 11), List.of(WeaponAbilities.oreRadius(4), WeaponAbilities.oreRadius(5)), "ore radius IV/V");
        CoreTests.eq(h, WeaponAbilities.frostTicks(5), WeaponAbilities.frostTicks(9), "a stage above V reads V");
        h.succeed();
    }

    /** Spec §2.3: the blink 100/80/64/51/41 and the dash 80/64/51/41/33 ticks, never at or below their floors; the blink's range rises by 4. */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void recastCooldownsKeepTheirFloors(GameTestHelper h) {
        CoreTests.eq(h, List.of(100, 80, 64, 51, 41), List.of(ImperialAbilities.cooldown(1), ImperialAbilities.cooldown(2), ImperialAbilities.cooldown(3),
                ImperialAbilities.cooldown(4), ImperialAbilities.cooldown(5)), "the blink's cooldown by set stage");
        CoreTests.eq(h, List.of(12.0, 16.0, 20.0, 24.0, 28.0), List.of(ImperialAbilities.range(1), ImperialAbilities.range(2), ImperialAbilities.range(3),
                ImperialAbilities.range(4), ImperialAbilities.range(5)), "the blink's range by set stage");
        CoreTests.eq(h, List.of(80, 64, 51, 41, 33), List.of(VoidAbilities.dashCooldown(1), VoidAbilities.dashCooldown(2), VoidAbilities.dashCooldown(3),
                VoidAbilities.dashCooldown(4), VoidAbilities.dashCooldown(5)), "the dash's cooldown by set stage");
        for (int st = 1; st <= 5; st++) {
            h.assertTrue(ImperialAbilities.cooldown(st) > ImperialAbilities.COOLDOWN_FLOOR, "the blink above its floor at " + st);
            h.assertTrue(VoidAbilities.dashCooldown(st) > VoidAbilities.DASH_INVULNERABLE, "the dash above its 12 invulnerable ticks at " + st);
        }
        CoreTests.eq(h, ImperialAbilities.COOLDOWN_FLOOR, ImperialAbilities.cooldown(9), "the blink's floor holds past V");
        CoreTests.eq(h, VoidAbilities.DASH_FLOOR, VoidAbilities.dashCooldown(9), "the dash's floor holds past V");
        h.succeed();
    }

    /** Spec §1.5: a Titan set and a frost sword at stage V score exactly as at stage I; the applied values grew. */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void theGearScoreLeavesStagesFourAndFiveOut(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        FrostTitan frost = Titans.FROST_TITAN.get().create(h.getLevel());
        MagmaTitan magma = Titans.MAGMA_TITAN.get().create(h.getLevel());
        try {
            p.getInventory().clearContent();
            for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
                ItemStack s = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_" + piece, Enchantments.PROTECTION, 0);
                p.setItemSlot(p.getEquipmentSlotForItem(s), s);
            }
            ItemStack sword = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_sword", Enchantments.SHARPNESS, 0);
            sword.set(Titans.ELEMENT.get(), Element.FROST);
            p.getInventory().setItem(0, sword);
            p.getInventory().selected = 0;
            BenchGear.applyEquipment(p);
            double offense = GearScore.offense(p, magma), defense = GearScore.defense(p, frost, 9);
            double armor = GearScore.armor(p), toughness = GearScore.toughness(p);
            for (int st : new int[]{4, 5}) {
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    if (Stages.evolves(p.getItemBySlot(slot))) p.getItemBySlot(slot).set(Stages.STAGE.get(), st);
                }
                p.getInventory().getItem(0).set(Stages.STAGE.get(), st);
                BenchGear.applyEquipment(p);
                GearScoreTests.near(h, 9 + StageValues.weaponDamage(SetId.TITAN, st), p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1e-6,
                        "applied: stage " + st + "'s damage is on the player");
                GearScoreTests.near(h, offense, GearScore.offense(p, magma), 0, "stage " + st + ": offense as at stage I");
                GearScoreTests.near(h, armor, GearScore.armor(p), 0, "stage " + st + ": armour as at stage I");
                GearScoreTests.near(h, toughness, GearScore.toughness(p), 0, "stage " + st + ": toughness as at stage I");
                GearScoreTests.near(h, defense, GearScore.defense(p, frost, 9), 0, "stage " + st + ": defense as at stage I");
            }
        } finally {
            frost.discard();
            magma.discard();
            CoreTests.removePlayers(h, p);
        }
        h.succeed();
    }

    /**
     * Spec §1.7: the numerals I–V from one helper: the tooltip's stage line, the station's message, the set-stage lines'
     * argument; stage V is the last ("fully evolved"); every set-stage line has one %s in both languages and no lone %
     * (a line with an argument writes a percent sign as %%; a lone one makes the game show the raw template).
     */
    @GameTest(template = CoreTests.FLOOR, batch = STAGES)
    public static void theNumeralsReadIToV(GameTestHelper h) {
        String[] want = {"I", "II", "III", "IV", "V"};
        for (int st = 1; st <= 5; st++) {
            List<Component> lines = new ArrayList<>();
            ArmorStages.tooltip(at(Empire.HELMET.get(), st, 0), lines);
            TranslatableContents t = (TranslatableContents) lines.get(0).getContents();
            CoreTests.eq(h, "tooltip.celestialascent.stage", t.getKey(), "the stage line at " + st);
            CoreTests.eq(h, want[st - 1], t.getArgs()[0], "the stage line's numeral at " + st);
        }
        List<Component> five = new ArrayList<>();
        ArmorStages.tooltip(at(Empire.HELMET.get(), 5, 0), five);
        h.assertTrue(five.get(1).getSiblings().stream()
                .anyMatch(c -> c.getContents() instanceof TranslatableContents tc && tc.getKey().equals("tooltip.celestialascent.max_stage")), "stage V is fully evolved");
        Component msg = StationBlockEntity.evolvedMessage(at(Empire.HELMET.get(), 4, 0));
        CoreTests.eq(h, "IV", ((TranslatableContents) msg.getContents()).getArgs()[1], "the station's message names stage IV");
        List<Component> item = new ArrayList<>();
        Empire.HELMET.get().appendHoverText(at(Empire.HELMET.get(), 5, 0), Item.TooltipContext.EMPTY, item, TooltipFlag.NORMAL);
        List<Object> setStageArgs = new ArrayList<>();
        for (Component line : item) {
            for (Component part : line.getSiblings()) {
                if (part.getContents() instanceof TranslatableContents tc && tc.getKey().startsWith("tooltip.celestialascent.set_stage.")) setStageArgs.add(tc.getArgs()[0]);
            }
        }
        CoreTests.eq(h, List.of("II", "III", "IV", "V"), setStageArgs, "the set-stage lines' numerals");
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (SetId set : SetId.values()) {
            for (int st = 2; st <= 5; st++) {
                String key = "tooltip.celestialascent.set_stage." + set.key + "." + st;
                String e = en.getOrDefault(key, ""), d = de.getOrDefault(key, "");
                h.assertTrue(e.startsWith("Set stage %s: ") && countArgs(e) == 1, "English " + key + ": " + e);
                h.assertTrue(d.startsWith("Set-Stufe %s: ") && countArgs(d) == 1, "German " + key + ": " + d);
                h.assertFalse(e.replace("%%", "").replace("%s", "").contains("%"), "no lone % in English " + key + ": " + e);
                h.assertFalse(d.replace("%%", "").replace("%s", "").contains("%"), "no lone % in German " + key + ": " + d);
            }
        }
        h.succeed();
    }

    private static int countArgs(String s) {
        return s.split("%s", -1).length - 1;
    }
}
