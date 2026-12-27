package com.celestialascent.evolution;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.SetId;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.TitanArmorItem;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What each evolution step costs and where it is done: per set, one {@link Step} for each stage a piece leaves (a station
 * and its materials, one per material slot, in order). Titan pieces and titan swords and battleaxes pay with cores of their
 * own element, the titan multitool with any core ({@link #titanStep}). The table, the titan steps among it, and the
 * station recipes from the same steps are built once in common setup ({@link #recipes}), which datagen calls itself
 * (datagen.EmcGen); before it, no stack has a step. No recipe here relies on its position
 * relative to other modules' recipes on the same station (StationType.find takes the first match): each stays matchable
 * on its own by its base item or by its first slot. At the Ascension Altar a Void piece is the base of both the Void to
 * Ascendant upgrade (abyss.Abyss) and its own stage V; the first slot, a Primordial Core or a Spark of the First, keeps
 * them apart.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class EvolutionCosts {
    private EvolutionCosts() {}

    /** One evolution step: the station it is done at (its block, for texts) and its materials, one per slot in order. */
    public record Step(StationType station, Supplier<? extends ItemLike> stationBlock, List<StationRecipe.Mat> mats) {}

    /**
     * The steps of each set, index = the stage a piece leaves - 1; filled in common setup. Titan items with an element and
     * the titan swords, battleaxes and multitool take the titan steps instead ({@link #TITAN_STEPS},
     * {@link #multitoolSteps}): the TITAN entry's steps are placeholders without materials, which serve only an un-infused
     * titan armour piece's station name.
     */
    private static final Map<SetId, List<Step>> STEPS = new EnumMap<>(SetId.class);
    /** Each element's titan steps ({@link #titanStep}), index = the stage a piece leaves - 1; filled in common setup. */
    private static final Map<Element, List<Step>> TITAN_STEPS = new EnumMap<>(Element.class);
    /** The titan multitool's steps (any core, at IV any one titan's splitters); filled in common setup. */
    private static List<Step> multitoolSteps = List.of();

    static StationRecipe.Mat mat(Supplier<? extends ItemLike> item, int count) {
        return new StationRecipe.Mat(Ingredient.of(item.get()), count);
    }

    /** Each titan element's titan: whose splitters stage IV of an item of that element takes. */
    static final Map<Element, String> TITAN_OF = Map.of(Element.FROST, "frost_titan", Element.TIDE, "tide_titan",
            Element.STORM, "storm_titan", Element.MAGMA, "magma_titan");

    /**
     * {@code count} splitters of any one of {@code bosses} in one slot (splitters of different bosses do not stack, so a
     * slot holds one boss's): an ingredient per boss that tests the splitter's boss component, put together. Its items
     * (JEI, the tooltip) are each boss's splitter. Every id must be a boss of BossReference.BOSSES: a misspelt one would
     * leave its gear stuck below stage IV with every recipe test still green, so it throws, at common setup.
     */
    static StationRecipe.Mat splitters(int count, String... bosses) {
        Ingredient[] each = new Ingredient[bosses.length];
        for (int i = 0; i < bosses.length; i++) {
            if (!BossReference.BOSSES.contains(bosses[i])) throw new IllegalStateException("no boss " + bosses[i] + " for a stage IV cost");
            each[i] = DataComponentIngredient.of(false, AscensionItems.BOSS, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, bosses[i]),
                    AscensionItems.SPLITTER.get());
        }
        return new StationRecipe.Mat(CompoundIngredient.of(each), count);
    }

    /** Stage V, for every set at the Ascension Altar: a Spark of the First, a Trial Star, then the set's material. */
    static Step stageFive(StationRecipe.Mat material) {
        return new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(mat(Ascendant.SPARK_OF_THE_FIRST, 1), mat(TrialItems.TRIAL_STAR, 1), material));
    }

    /** The step a stack takes next, or null: at its last stage, or for anything that does not evolve. */
    public static @Nullable Step step(ItemStack s) {
        SetId set = Stages.setOf(s);
        int from = Stages.stage(s);
        if (set == null || from < 1 || from >= Stages.MAX_STAGE) return null;
        List<Step> steps;
        if (s.getItem() instanceof TitanArmorItem && TitanArmorItem.element(s) != null) steps = TITAN_STEPS.get(TitanArmorItem.element(s));
        else if (CelestialWeapon.element(s) != null) steps = TITAN_STEPS.get(CelestialWeapon.element(s));
        else if (set == SetId.TITAN && s.getItem() instanceof CelestialWeapon) steps = multitoolSteps;
        else steps = STEPS.get(set);
        return steps == null || from > steps.size() ? null : steps.get(from - 1);
    }

    /** Materials to evolve this piece from its current stage (titan pieces need cores of their own element). */
    public static List<StationRecipe.Mat> matsFor(ItemStack s) {
        Step st = step(s);
        return st == null ? List.of() : st.mats();
    }

    /** The station block (as an item, for its name) where this piece's next stage is done, or null. */
    public static @Nullable ItemStack stationFor(ItemStack s) {
        Step st = step(s);
        return st == null ? null : new ItemStack(st.stationBlock().get());
    }

    /**
     * What a station shows in its material slots for the piece in its base slot (decision F: the next stage's cost): the
     * next step's materials, if that step is this station's, in each slot still empty, a slot's choices taking turns each
     * second ({@code gameTime / 20}); empty stacks where nothing shows. As many entries as the station has material slots.
     */
    public static List<ItemStack> ghosts(StationType here, ItemStack base, List<ItemStack> slots, long gameTime) {
        List<ItemStack> out = new ArrayList<>();
        Step st = base.isEmpty() ? null : step(base);
        for (int i = 0; i < here.mats.length; i++) {
            ItemStack show = ItemStack.EMPTY;
            if (st != null && st.station() == here && i < st.mats().size() && (i >= slots.size() || slots.get(i).isEmpty())) {
                ItemStack[] options = st.mats().get(i).ingredient().getItems();
                if (options.length > 0) show = options[(int) Math.floorMod(gameTime / 20, (long) options.length)].copyWithCount(st.mats().get(i).count());
            }
            out.add(show);
        }
        return out;
    }

    /**
     * A titan step. II and III: cores of the element and shards at the Titan Forge. IV: two splitters of the element's
     * titan and two of its cores there. V: the Ascension Altar's Spark and Trial Star with two cores. A null element (the
     * titan multitool) takes any core, and at IV any one titan's splitters.
     */
    static Step titanStep(@Nullable Element e, int from) {
        Ingredient core = e == null ? Weapons.anyCore() : Ingredient.of(Titans.CORES.get(e).get());
        return switch (from) {
            case 1 -> new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of(new StationRecipe.Mat(core, 1), mat(Titans.TITAN_SHARD, 3)));
            case 2 -> new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of(new StationRecipe.Mat(core, 2), mat(Titans.TITAN_SHARD, 6)));
            case 3 -> new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of(e == null
                    ? splitters(2, Arrays.stream(Element.values()).map(TITAN_OF::get).toArray(String[]::new)) : splitters(2, TITAN_OF.get(e)),
                    new StationRecipe.Mat(core, 2)));
            default -> stageFive(new StationRecipe.Mat(core, 2));
        };
    }

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent e) {
        e.enqueueWork(EvolutionCosts::recipes);
    }

    /** A titan item's steps, one for each stage it leaves ({@link #titanStep}). */
    private static List<Step> titanSteps(@Nullable Element e) {
        List<Step> out = new ArrayList<>();
        for (int from = 1; from < Stages.MAX_STAGE; from++) out.add(titanStep(e, from));
        return List.copyOf(out);
    }

    public static void recipes() {
        for (Element el : Element.values()) TITAN_STEPS.put(el, titanSteps(el));
        multitoolSteps = titanSteps(null);
        Step none = new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of());
        STEPS.put(SetId.TITAN, List.of(none, none, none, new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of())));
        STEPS.put(SetId.IMPERIAL, List.of(
                new Step(Empire.FORGE, Empire.IMPERIAL_FORGE, List.of(mat(Empire.IMPERIAL_PLATING, 3), mat(Empire.ENDER_GEAR, 2))),
                new Step(Empire.FORGE, Empire.IMPERIAL_FORGE, List.of(mat(Empire.COLOSSUS_CORE, 1), mat(Empire.ENDER_GEAR, 3), mat(Empire.IMPERIAL_PLATING, 3))),
                new Step(Empire.FORGE, Empire.IMPERIAL_FORGE, List.of(splitters(2, "sentinel_construct", "ender_colossus"), mat(Empire.COLOSSUS_CORE, 1),
                        mat(Empire.IMPERIAL_PLATING, 3))),
                stageFive(mat(Empire.COLOSSUS_CORE, 1))));
        STEPS.put(SetId.STELLAR, List.of(
                new Step(Stars.SKY_ALTAR_TYPE, Stars.SKY_ALTAR, List.of(mat(Stars.STARDUST, 12))),
                new Step(Stars.SKY_ALTAR_TYPE, Stars.SKY_ALTAR, List.of(mat(Stars.STAR_CORE, 1), mat(Stars.STARDUST, 16))),
                new Step(Stars.SKY_ALTAR_TYPE, Stars.SKY_ALTAR, List.of(splitters(2, "astral_seraph", "nebula_leviathan", "sun_herald"), mat(Stars.STAR_CORE, 1))),
                stageFive(mat(Stars.STAR_CORE, 1))));
        STEPS.put(SetId.VOID, List.of(
                new Step(Abyss.INFUSER, Abyss.VOID_INFUSER, List.of(mat(Abyss.VOID_ESSENCE, 8))),
                new Step(Abyss.INFUSER, Abyss.VOID_INFUSER, List.of(mat(Abyss.PRIMORDIAL_CORE, 1), mat(Abyss.VOID_ESSENCE, 12))),
                new Step(Abyss.INFUSER, Abyss.VOID_INFUSER, List.of(splitters(2, "void_sovereign"), mat(Abyss.PRIMORDIAL_CORE, 1))),
                stageFive(mat(Abyss.PRIMORDIAL_CORE, 1))));
        STEPS.put(SetId.ASCENDANT, List.of(
                new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(mat(Stars.STAR_CORE, 1), mat(Abyss.VOID_ESSENCE, 16))),
                new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(mat(Abyss.PRIMORDIAL_CORE, 1), mat(Stars.STAR_CORE, 1), mat(Empire.DRAGON_HEART, 1))),
                new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(splitters(2, "first_ascendant"), mat(Abyss.PRIMORDIAL_CORE, 1), mat(Stars.STAR_CORE, 1))),
                stageFive(mat(Empire.DRAGON_HEART, 1))));

        for (var holder : CAReg.ITEMS.getEntries()) {
            Item piece = holder.get();
            SetId set = Stages.setOf(piece);
            if (set == null) continue;
            boolean elemental = piece instanceof TitanArmorItem || (piece instanceof CelestialWeapon w && set == SetId.TITAN && w.kind().fights());
            boolean anyCore = piece instanceof CelestialWeapon w2 && set == SetId.TITAN && w2.kind() == WeaponKind.MULTITOOL;
            for (int from = 1; from < Stages.MAX_STAGE; from++) {
                int stageFrom = from;
                if (anyCore) {
                    Step st = multitoolSteps.get(stageFrom - 1);
                    st.station().add(StationRecipe.of(s -> s.is(piece) && Stages.stage(s) == stageFrom && Stages.ready(s), st.mats(), Stages::evolve,
                            () -> List.of(sample(piece, null, stageFrom))));
                } else if (elemental) {
                    for (Element el : Element.values()) {
                        Step st = TITAN_STEPS.get(el).get(stageFrom - 1);
                        st.station().add(StationRecipe.of(s -> s.is(piece) && s.get(Titans.ELEMENT.get()) == el && Stages.stage(s) == stageFrom && Stages.ready(s),
                                st.mats(), Stages::evolve, () -> List.of(sample(piece, el, stageFrom))));
                    }
                } else {
                    Step st = STEPS.get(set).get(stageFrom - 1);
                    st.station().add(StationRecipe.of(s -> s.is(piece) && Stages.stage(s) == stageFrom && Stages.ready(s), st.mats(), Stages::evolve,
                            () -> List.of(sample(piece, null, stageFrom))));
                }
            }
        }
    }

    /**
     * Whether a station's matching recipe would take a piece above stage I back to stage I: an upgrade into the next set
     * (Empire.upgrade starts the evolution over), which the station warns of. False for no recipe, a piece at stage I or
     * none, and every evolution, infusion and re-infusion (they keep or raise the stage). Reads the recipe's result for a
     * copy of the base.
     */
    public static boolean resetsStage(ItemStack base, @Nullable StationRecipe r) {
        if (r == null || base.isEmpty() || Stages.stage(base) <= 1) return false;
        return resultResetsStage(base, r.result().apply(base.copy()));
    }

    /** {@link #resetsStage} for a recipe's result already made from a copy of {@code base} (the station's tick makes it once). */
    public static boolean resultResetsStage(ItemStack base, ItemStack result) {
        return !base.isEmpty() && Stages.stage(base) > 1 && Stages.stage(result) < Stages.stage(base);
    }

    /** A piece at a stage with full resonance, ready to evolve (titan pieces infused with an element): for recipe viewers. */
    public static ItemStack sample(Item piece, @Nullable Element elementOrNull, int stage) {
        ItemStack s = new ItemStack(piece);
        if (elementOrNull != null) s.set(Titans.ELEMENT.get(), elementOrNull);
        s.set(Stages.STAGE.get(), stage);
        s.set(Stages.RESONANCE.get(), Stages.required(s));
        return s;
    }
}
