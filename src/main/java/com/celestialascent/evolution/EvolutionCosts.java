package com.celestialascent.evolution;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.TitanArmorItem;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What each evolution step costs and where it is done: per set, one {@link Step} for each stage a piece leaves (a station
 * and its materials, one per material slot, in order). Titan pieces and titan swords and battleaxes pay with cores of their
 * own element, the titan multitool with any core ({@link #titanStep}). The station recipes are built from the table in
 * common setup ({@link #recipes}), which datagen calls itself (datagen.EmcGen).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class EvolutionCosts {
    private EvolutionCosts() {}

    /** One evolution step: the station it is done at (its block, for texts) and its materials, one per slot in order. */
    public record Step(StationType station, Supplier<? extends ItemLike> stationBlock, List<StationRecipe.Mat> mats) {}

    /** The steps of each set but the elemental titan items, index = the stage a piece leaves - 1; filled in common setup. */
    private static final Map<SetId, List<Step>> STEPS = new EnumMap<>(SetId.class);

    static StationRecipe.Mat mat(Supplier<? extends ItemLike> item, int count) {
        return new StationRecipe.Mat(Ingredient.of(item.get()), count);
    }

    /** The step a stack takes next, or null: at its last stage, or for anything that does not evolve. */
    public static @Nullable Step step(ItemStack s) {
        SetId set = Stages.setOf(s);
        int from = Stages.stage(s);
        if (set == null || from < 1 || from >= Stages.MAX_STAGE) return null;
        if (s.getItem() instanceof TitanArmorItem && TitanArmorItem.element(s) != null) return titanStep(TitanArmorItem.element(s), from);
        if (CelestialWeapon.element(s) != null) return titanStep(CelestialWeapon.element(s), from);
        if (set == SetId.TITAN && s.getItem() instanceof CelestialWeapon) return titanStep(null, from);
        List<Step> steps = STEPS.get(set);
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

    /** A titan step: cores of the element and shards at the Titan Forge; a null element (the titan multitool) takes any core. */
    static Step titanStep(@Nullable Element e, int from) {
        Ingredient core = e == null ? Weapons.anyCore() : Ingredient.of(Titans.CORES.get(e).get());
        List<StationRecipe.Mat> mats = from == 1 ? List.of(new StationRecipe.Mat(core, 1), mat(Titans.TITAN_SHARD, 3))
                : List.of(new StationRecipe.Mat(core, 2), mat(Titans.TITAN_SHARD, 6));
        return new Step(Titans.FORGE, Titans.TITAN_FORGE, mats);
    }

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent e) {
        e.enqueueWork(EvolutionCosts::recipes);
    }

    public static void recipes() {
        STEPS.put(SetId.TITAN, List.of(new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of()), new Step(Titans.FORGE, Titans.TITAN_FORGE, List.of())));
        STEPS.put(SetId.IMPERIAL, List.of(
                new Step(Empire.FORGE, Empire.IMPERIAL_FORGE, List.of(mat(Empire.IMPERIAL_PLATING, 3), mat(Empire.ENDER_GEAR, 2))),
                new Step(Empire.FORGE, Empire.IMPERIAL_FORGE, List.of(mat(Empire.COLOSSUS_CORE, 1), mat(Empire.ENDER_GEAR, 3), mat(Empire.IMPERIAL_PLATING, 3)))));
        STEPS.put(SetId.STELLAR, List.of(
                new Step(Stars.SKY_ALTAR_TYPE, Stars.SKY_ALTAR, List.of(mat(Stars.STARDUST, 12))),
                new Step(Stars.SKY_ALTAR_TYPE, Stars.SKY_ALTAR, List.of(mat(Stars.STAR_CORE, 1), mat(Stars.STARDUST, 16)))));
        STEPS.put(SetId.VOID, List.of(
                new Step(Abyss.INFUSER, Abyss.VOID_INFUSER, List.of(mat(Abyss.VOID_ESSENCE, 8))),
                new Step(Abyss.INFUSER, Abyss.VOID_INFUSER, List.of(mat(Abyss.PRIMORDIAL_CORE, 1), mat(Abyss.VOID_ESSENCE, 12)))));
        STEPS.put(SetId.ASCENDANT, List.of(
                new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(mat(Stars.STAR_CORE, 1), mat(Abyss.VOID_ESSENCE, 16))),
                new Step(Abyss.ASCENSION, Abyss.ASCENSION_ALTAR, List.of(mat(Abyss.PRIMORDIAL_CORE, 1), mat(Stars.STAR_CORE, 1), mat(Empire.DRAGON_HEART, 1)))));

        for (var holder : CAReg.ITEMS.getEntries()) {
            Item piece = holder.get();
            SetId set = Stages.setOf(piece);
            if (set == null) continue;
            boolean elemental = piece instanceof TitanArmorItem || (piece instanceof CelestialWeapon w && set == SetId.TITAN && w.kind().fights());
            boolean anyCore = piece instanceof CelestialWeapon w2 && set == SetId.TITAN && w2.kind() == WeaponKind.MULTITOOL;
            for (int from = 1; from < Stages.MAX_STAGE; from++) {
                int stageFrom = from;
                if (anyCore) {
                    Step st = titanStep(null, stageFrom);
                    st.station().add(StationRecipe.of(s -> s.is(piece) && Stages.stage(s) == stageFrom && Stages.ready(s), st.mats(), Stages::evolve,
                            () -> List.of(sample(piece, null, stageFrom))));
                } else if (elemental) {
                    for (Element el : Element.values()) {
                        Step st = titanStep(el, stageFrom);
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

    /** A piece at a stage with full resonance, ready to evolve (titan pieces infused with an element): for recipe viewers. */
    public static ItemStack sample(Item piece, @Nullable Element elementOrNull, int stage) {
        ItemStack s = new ItemStack(piece);
        if (elementOrNull != null) s.set(Titans.ELEMENT.get(), elementOrNull);
        s.set(Stages.STAGE.get(), stage);
        s.set(Stages.RESONANCE.get(), Stages.required(s));
        return s;
    }
}
