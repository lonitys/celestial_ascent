package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.compat.Emc;
import com.celestialascent.core.Travel;
import com.celestialascent.stars.Stars;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialItems;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The Trial's world (B2b decisions A, B, C): its dimension, its blocks, its arena. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialWorldTests {
    private TrialWorldTests() {}

    static final String DIMENSION = "b2b_dimension";
    static final String ITEMS = "b2b_items";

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

    /** Decisions A1 and C: the floor's top is natural ground (starstone is not); beacon and altar are never edited; the lamp lights. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trialBlocksInTheirTags(GameTestHelper h) {
        h.assertTrue(TrialItems.TRIAL_STONE.get().defaultBlockState().is(ArenaEdits.NATURAL_GROUND), "trial stone is natural ground");
        h.assertFalse(Stars.STARSTONE.get().defaultBlockState().is(ArenaEdits.NATURAL_GROUND), "starstone stays out");
        h.assertFalse(TrialItems.TRIAL_BRICKS.get().defaultBlockState().is(ArenaEdits.NATURAL_GROUND), "the bricks are no ground");
        h.assertTrue(TrialItems.RETURN_BEACON.get().defaultBlockState().is(ArenaEdits.PROTECTED), "no boss edits the beacon");
        h.assertTrue(TrialItems.TRIAL_ALTAR.get().defaultBlockState().is(ArenaEdits.PROTECTED), "no boss edits the altar");
        h.assertFalse(TrialItems.TRIAL_STONE.get().defaultBlockState().is(BlockTags.ENDERMAN_HOLDABLE), "no enderman carries the floor away");
        CoreTests.eq(h, 15, TrialItems.TRIAL_LAMP.get().defaultBlockState().getLightEmission(), "the lamp's light");
        h.assertTrue(TrialItems.TRIAL_ALTAR.get().defaultBlockState().requiresCorrectToolForDrops(), "the altar wants its tool");
        h.assertTrue(TrialItems.TRIAL_ALTAR.get().defaultBlockState().is(BlockTags.NEEDS_DIAMOND_TOOL), "a diamond pickaxe, as obsidian");
        BlockPos at = h.absolutePos(new BlockPos(8, 2, 8));
        for (Block b : List.of(TrialItems.TRIAL_STONE.get(), TrialItems.TRIAL_BRICKS.get(), TrialItems.TRIAL_LAMP.get(),
                TrialItems.RETURN_BEACON.get(), TrialItems.TRIAL_ALTAR.get())) {
            List<ItemStack> drops = Block.getDrops(b.defaultBlockState(), h.getLevel(), at, null);
            h.assertTrue(drops.size() == 1 && drops.get(0).is(b.asItem()), b + " drops itself");
            h.assertTrue(b.defaultBlockState().getDestroySpeed(h.getLevel(), at) >= 0, b + " is breakable: ArenaEdits refuses unbreakable blocks");
        }
        h.succeed();
    }

    /** Decision F: the Trial Star is epic, worth more than the Void Heart; the altar's recipe (decision G). */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trialStarAndAltarRecipe(GameTestHelper h) {
        CoreTests.eq(h, Rarity.EPIC, new ItemStack(TrialItems.TRIAL_STAR.get()).getRarity(), "an epic star");
        h.assertTrue(new ItemStack(TrialItems.TRIAL_STAR.get()).has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT), "fire-resistant, as the Void Heart");
        CoreTests.eq(h, 500_000_000L, Emc.VALUES.get(TrialItems.TRIAL_STAR), "its EMC");
        h.assertTrue(Emc.VALUES.get(TrialItems.TRIAL_STAR) > Emc.VALUES.get(Abyss.VOID_HEART), "above the Void Heart's");
        var recipe = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "trial_altar"));
        h.assertTrue(recipe.isPresent() && recipe.get().value() instanceof ShapedRecipe, "a shaped recipe trial_altar");
        ShapedRecipe r = (ShapedRecipe) recipe.get().value();
        h.assertTrue(r.getResultItem(h.getLevel().registryAccess()).is(TrialItems.TRIAL_ALTAR.asItem()), "it makes the altar");
        var in = r.getIngredients();
        CoreTests.eq(h, 9, in.size(), "three by three");
        for (int i : new int[]{0, 2, 6, 8}) h.assertTrue(in.get(i).test(new ItemStack(AscensionItems.SEAL.get())), "a seal in corner " + i);
        for (int i : new int[]{1, 3, 5, 7}) h.assertTrue(in.get(i).test(new ItemStack(Items.OBSIDIAN)), "obsidian at " + i);
        h.assertTrue(in.get(4).test(new ItemStack(Items.LODESTONE)), "a lodestone in the middle");
        h.succeed();
    }

    /** Where a player comes back to the altar: in front of it if free, else beside it, else on top. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void standBesideTheAltar(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 8), abs = h.absolutePos(rel);
        h.setBlock(rel, TrialItems.TRIAL_ALTAR.get().defaultBlockState().setValue(TrialAltarBlock.FACING, Direction.NORTH));
        CoreTests.eq(h, Vec3.atBottomCenterOf(abs.north()), TrialAltarBlock.standBeside(h.getLevel(), abs), "in front of it (north)");
        h.setBlock(rel.north(), Blocks.STONE);
        CoreTests.eq(h, Vec3.atBottomCenterOf(abs.east()), TrialAltarBlock.standBeside(h.getLevel(), abs), "its front blocked: to its side (east)");
        for (Direction d : List.of(Direction.EAST, Direction.WEST, Direction.SOUTH)) h.setBlock(rel.relative(d), Blocks.STONE);
        CoreTests.eq(h, Vec3.atBottomCenterOf(abs.above()), TrialAltarBlock.standBeside(h.getLevel(), abs), "boxed in: on top");
        for (Direction d : Direction.Plane.HORIZONTAL) h.setBlock(rel.relative(d), Blocks.AIR);
        h.setBlock(rel, Blocks.AIR);
        h.succeed();
    }
}
