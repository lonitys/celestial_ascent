package com.celestialascent.compat;

import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * ProjectE EMC. Datagen writes data/celestialascent/pe_custom_conversions/celestialascent.json, which ProjectE reads
 * when installed.
 *
 * <p>Only things that are found or dropped get a fixed value ({@link #set}): boss materials, world blocks and coins.
 * Everything crafted or made at a station has none. ProjectE works its value out from the recipe, so it is never
 * worth more than its ingredients and crafting cannot create EMC. ProjectE reads crafting and brewing recipes
 * itself; it does not know our stations, so the file also lists every station recipe as a conversion
 * ({@link #stationConversions}).
 */
public final class Emc {
    private Emc() {}

    /** Fixed values of found and dropped items. */
    public static final Map<ItemLike, Long> VALUES = new LinkedHashMap<>();

    public static void set(ItemLike item, long value) {
        VALUES.put(item, value);
    }

    /** One way to make an item at a station, as ProjectE sees it: these ingredients (with amounts) make one output. */
    public record Conversion(Item output, Map<Item, Integer> ingredients) {}

    /**
     * Every station recipe that turns its base into another item, from the recipes' examples. Evolution and
     * re-infusion keep the item and are left out. An ingredient that accepts several items (a titan core of any
     * element) gives one conversion per item; ProjectE takes the cheapest.
     */
    public static List<Conversion> stationConversions() {
        Set<Conversion> out = new LinkedHashSet<>();
        for (StationType type : StationType.all()) {
            for (StationRecipe r : type.recipes) {
                for (StationRecipe.Example ex : r.examples().get()) {
                    Item base = ex.base().getItem(), result = ex.result().getItem();
                    if (result == base) continue;
                    List<Map<Item, Integer>> choices = new ArrayList<>();
                    choices.add(add(new LinkedHashMap<>(), base, 1));
                    for (StationRecipe.Mat m : r.mats()) {
                        List<Map<Item, Integer>> next = new ArrayList<>();
                        for (Map<Item, Integer> c : choices) {
                            for (ItemStack option : m.ingredient().getItems()) next.add(add(new LinkedHashMap<>(c), option.getItem(), m.count()));
                        }
                        choices = next;
                    }
                    for (Map<Item, Integer> c : choices) out.add(new Conversion(result, c));
                }
            }
        }
        return List.copyOf(out);
    }

    private static Map<Item, Integer> add(Map<Item, Integer> m, Item item, int count) {
        m.merge(item, count, Integer::sum);
        return m;
    }
}
