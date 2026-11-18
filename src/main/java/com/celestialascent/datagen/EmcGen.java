package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.compat.Emc;
import com.celestialascent.core.station.StationType;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.world.item.Item;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Writes our EMC data in ProjectE's custom-conversion format (ignored when ProjectE is absent): fixed values for
 * found and dropped items, and the station recipes as conversions. See {@link Emc}.
 */
public class EmcGen implements DataProvider {
    public static final String PATH = "pe_custom_conversions/" + CelestialAscent.MODID + ".json";

    private final PackOutput out;

    public EmcGen(PackOutput out) {
        this.out = out;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        buildStationRecipes();
        Path path = out.getOutputFolder(PackOutput.Target.DATA_PACK).resolve(CelestialAscent.MODID).resolve(PATH);
        return DataProvider.saveStable(cache, json(), path);
    }

    /**
     * The modules build their station recipes in common setup, which datagen never fires; build them here.
     * Same calls as the modules' setup handlers (the conversions are sorted, so the order does not matter).
     */
    private static void buildStationRecipes() {
        if (StationType.all().stream().anyMatch(t -> !t.recipes.isEmpty())) return;
        com.celestialascent.abyss.Abyss.recipes();
        com.celestialascent.armor.ArmorStages.recipes();
        com.celestialascent.empire.Empire.recipes();
        com.celestialascent.stars.Stars.recipes();
        com.celestialascent.titans.Titans.recipes();
        com.celestialascent.weapons.Weapons.recipes();
    }

    /** The file's content. The EMC GameTest compares it with the committed file, so datagen cannot fall behind. */
    public static JsonObject json() {
        JsonArray before = new JsonArray();
        Emc.VALUES.forEach((item, value) -> {
            JsonObject o = item(item.asItem());
            o.addProperty("emc_value", value);
            before.add(o);
        });
        JsonObject values = new JsonObject();
        values.add("before", before);

        List<Emc.Conversion> sorted = Emc.stationConversions().stream()
                .sorted(Comparator.comparing((Emc.Conversion c) -> id(c.output())).thenComparing(EmcGen::ingredientKey)).toList();
        JsonArray conversions = new JsonArray();
        for (Emc.Conversion c : sorted) {
            JsonArray ingredients = new JsonArray();
            c.ingredients().forEach((item, amount) -> {
                JsonObject i = item(item);
                if (amount > 1) i.addProperty("amount", amount);
                ingredients.add(i);
            });
            JsonObject conv = new JsonObject();
            conv.add("output", item(c.output()));
            conv.add("ingredients", ingredients);
            conversions.add(conv);
        }
        JsonObject stations = new JsonObject();
        stations.addProperty("comment", "Celestial Ascent station recipes, which ProjectE cannot see on its own");
        stations.add("conversions", conversions);
        JsonObject groups = new JsonObject();
        groups.add("stations", stations);

        JsonObject root = new JsonObject();
        root.addProperty("comment", "Celestial Ascent EMC: fixed values only for found and dropped items; crafted and station-made items take their value from their recipe");
        root.add("groups", groups);
        root.add("values", values);
        return root;
    }

    private static JsonObject item(Item item) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "projecte:item");
        o.addProperty("id", id(item));
        return o;
    }

    private static String ingredientKey(Emc.Conversion c) {
        StringBuilder sb = new StringBuilder();
        c.ingredients().forEach((item, amount) -> sb.append(id(item)).append('*').append(amount).append(' '));
        return sb.toString();
    }

    private static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    @Override
    public String getName() {
        return "Celestial Ascent EMC values";
    }
}
