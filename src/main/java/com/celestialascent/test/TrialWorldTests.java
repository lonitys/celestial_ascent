package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.Travel;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Trial's world (B2b decisions A, B, C): its dimension, its blocks, its arena. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialWorldTests {
    private TrialWorldTests() {}

    static final String DIMENSION = "b2b_dimension";

    /** A data file of the mod as the server reads it (the GameTest server has the files, not the dimension). */
    private static JsonObject data(GameTestHelper h, String path) {
        var res = h.getLevel().getServer().getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path));
        h.assertTrue(res.isPresent(), path + " exists (run tools/make_dimensions.py)");
        try (var reader = res.get().openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Decision B: a void with a fixed night, the Fallen Stars' sky, no weather, no mobs, no structures, a warm biome. */
    @GameTest(template = CoreTests.FLOOR, batch = DIMENSION)
    public static void trialDimensionFiles(GameTestHelper h) {
        JsonObject type = data(h, "dimension_type/trial.json");
        CoreTests.eq(h, 18000L, type.get("fixed_time").getAsLong(), "a fixed night");
        h.assertTrue(type.get("has_skylight").getAsBoolean() && !type.get("has_ceiling").getAsBoolean(), "an open sky");
        CoreTests.eq(h, "celestialascent:fallen_stars", type.get("effects").getAsString(), "the Fallen Stars' sky");
        CoreTests.eq(h, 0.4, type.get("ambient_light").getAsDouble(), "readable without torches");
        CoreTests.eq(h, 0, type.get("min_y").getAsInt(), "min_y");
        CoreTests.eq(h, 256, type.get("height").getAsInt(), "height");
        CoreTests.eq(h, 256, type.get("logical_height").getAsInt(), "logical height");
        h.assertFalse(type.get("natural").getAsBoolean() || type.get("bed_works").getAsBoolean()
                || type.get("respawn_anchor_works").getAsBoolean() || type.get("has_raids").getAsBoolean(), "no beds, anchors or raids");
        CoreTests.eq(h, 0, type.get("monster_spawn_light_level").getAsInt(), "no monster spawn light");
        JsonObject dim = data(h, "dimension/trial.json");
        CoreTests.eq(h, "celestialascent:trial", dim.get("type").getAsString(), "its type");
        JsonObject gen = dim.getAsJsonObject("generator");
        CoreTests.eq(h, "minecraft:flat", gen.get("type").getAsString(), "a flat generator");
        JsonObject settings = gen.getAsJsonObject("settings");
        CoreTests.eq(h, "celestialascent:trial", settings.get("biome").getAsString(), "its biome");
        CoreTests.eq(h, 0, settings.getAsJsonArray("layers").size(), "no layers: a void");
        h.assertFalse(settings.get("lakes").getAsBoolean() || settings.get("features").getAsBoolean(), "no lakes, no features");
        CoreTests.eq(h, 0, settings.getAsJsonArray("structure_overrides").size(), "no structures");
        JsonObject biome = data(h, "worldgen/biome/trial.json");
        h.assertFalse(biome.get("has_precipitation").getAsBoolean(), "no rain or snow");
        h.assertTrue(biome.get("temperature").getAsDouble() >= 0.8, "warm: the Tide Titan's water never snows");
        CoreTests.eq(h, 0.0, biome.get("downfall").getAsDouble(), "no downfall");
        for (var e : biome.getAsJsonObject("spawners").entrySet()) CoreTests.eq(h, 0, e.getValue().getAsJsonArray().size(), "no " + e.getKey() + " spawns");
        JsonArray features = biome.getAsJsonArray("features");
        for (int i = 0; i < features.size(); i++) CoreTests.eq(h, 0, features.get(i).getAsJsonArray().size(), "no features at step " + i);
        h.succeed();
    }

    /** Decision A6: the trial counts as a starry night sky (the Stellar set, the Falling Star); the overworld does not by its key. */
    @GameTest(template = CoreTests.FLOOR, batch = DIMENSION)
    public static void trialSkyIsStarry(GameTestHelper h) {
        CoreTests.eq(h, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "trial"), Travel.TRIAL.location(), "the key");
        h.assertTrue(Travel.starryNight(Travel.TRIAL), "the trial's sky");
        h.assertTrue(Travel.starryNight(Travel.FALLEN_STARS), "the Fallen Stars' sky");
        h.assertFalse(Travel.starryNight(Level.OVERWORLD) || Travel.starryNight(Travel.ABYSS), "the overworld and the Abyss by their keys");
        h.succeed();
    }
}
