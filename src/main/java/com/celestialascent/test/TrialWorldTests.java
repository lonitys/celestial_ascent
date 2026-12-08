package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.compat.Emc;
import com.celestialascent.core.Travel;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialItems;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The Trial's world (B2b decisions A, B, C): its dimension, its blocks, its arena. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialWorldTests {
    private TrialWorldTests() {}

    static final String DIMENSION = "b2b_dimension";
    static final String ITEMS = "b2b_items";
    static final String ARENA = "b2b_arena";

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
        CoreTests.eq(h, Travel.FALLEN_STARS.location().toString(), type.get("effects").getAsString(), "the Fallen Stars' sky (the key SkyRenderer registers)");
        h.assertTrue(type.has("infiniburn") && type.get("infiniburn").getAsString().startsWith("#"), "infiniburn set to a block tag");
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
        h.assertTrue(biome.has("carvers") && biome.get("carvers").isJsonObject(), "a carvers entry");
        for (var e : biome.getAsJsonObject("carvers").entrySet()) {
            h.assertTrue(e.getValue().isJsonArray() && e.getValue().getAsJsonArray().isEmpty(), "no " + e.getKey() + " carvers");
        }
        h.succeed();
    }

    /**
     * The Void set's void rescue keeps to the level of its footing (Task 8 fix; it predates B2b): a footing noted in one level
     * is never the way back in another, where it lies over that level's void. Footing in the test's overworld, then below the
     * Nether's rescue height: no rescue there (no footing of its own, and the shared spawn is the overworld's). A footing in
     * the Nether brings the wearer back there; back in the overworld with only that one, the overworld's own spawn as before.
     */
    @GameTest(template = CoreTests.FLOOR, batch = DIMENSION, timeoutTicks = 100)
    public static void voidRescueKeepsToTheLevelOfItsFooting(GameTestHelper h) {
        ServerLevel overworld = h.getLevel();
        ServerLevel nether = overworld.getServer().getLevel(Level.NETHER);
        h.assertTrue(nether != null, "the test server's Nether");
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Abyss.VOID_HELMET.get()));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Abyss.VOID_CHESTPLATE.get()));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Abyss.VOID_LEGGINGS.get()));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Abyss.VOID_BOOTS.get()));
        p.setOnGround(true);
        ArmorSets.onTick(new PlayerTickEvent.Post(p)); // the set's tick notes the footing in the overworld
        BlockPos footing = p.blockPosition();
        p.setOnGround(false);
        // Into the Nether, right under the overworld footing's column and below the Nether's rescue height.
        double low = nether.getMinBuildHeight() - 20;
        p.teleportTo(nether, footing.getX() + 0.5, low, footing.getZ() + 0.5, 0, 0);
        h.assertTrue(p.level() == nether, "the wearer is in the Nether");
        Vec3 fell = p.position();
        ArmorSets.onTick(new PlayerTickEvent.Post(p));
        h.assertTrue(p.level() == nether && p.position().equals(fell),
                "no rescue to the overworld's footing in the Nether: " + fell + " became " + p.position());
        // A footing of the Nether's own brings the wearer back there.
        BlockPos netherFooting = new BlockPos(footing.getX() + 37, 140, footing.getZ() - 23);
        p.teleportTo(netherFooting.getX() + 0.5, netherFooting.getY(), netherFooting.getZ() + 0.5);
        p.setOnGround(true);
        ArmorSets.onTick(new PlayerTickEvent.Post(p));
        p.setOnGround(false);
        p.teleportTo(netherFooting.getX() + 0.5, low, netherFooting.getZ() + 0.5);
        ArmorSets.onTick(new PlayerTickEvent.Post(p));
        CoreTests.eq(h, netherFooting.above(), p.blockPosition(), "back at the Nether's footing");
        h.assertTrue(p.level() == nether, "still in the Nether");
        // Back in the overworld with only the Nether's footing noted: the overworld's own spawn, as the set always did.
        p.teleportTo(overworld, netherFooting.getX() + 0.5, overworld.getMinBuildHeight() - 20, netherFooting.getZ() + 0.5, 0, 0);
        h.assertTrue(p.level() == overworld, "the wearer is back in the overworld");
        ArmorSets.onTick(new PlayerTickEvent.Post(p));
        CoreTests.eq(h, overworld.getSharedSpawnPos().above(), p.blockPosition(), "the overworld's spawn, not the Nether's footing");
        TrialTestKit.removePlayer(h, p.getUUID());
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
        CoreTests.eq(h, PushReaction.BLOCK, TrialItems.TRIAL_ALTAR.get().defaultBlockState().getPistonPushReaction(), "no piston moves the altar");
        CoreTests.eq(h, PushReaction.BLOCK, TrialItems.RETURN_BEACON.get().defaultBlockState().getPistonPushReaction(),
                "no piston moves the beacon: the arena's way out");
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

    /**
     * Task 9 fix: no spot beside the altar with a fluid in it (a player respawned into water or lava). Water in front of it,
     * lava to its right: its left; water at head height there as well: behind it. Task 11 fix: water under the front spot
     * (not in it) is no ground to stand on: its right.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void standBesideTheAltarKeepsDry(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 8), abs = h.absolutePos(rel);
        h.setBlock(rel, TrialItems.TRIAL_ALTAR.get().defaultBlockState().setValue(TrialAltarBlock.FACING, Direction.NORTH));
        h.setBlock(rel.north(), Blocks.WATER);
        h.setBlock(rel.east(), Blocks.LAVA);
        CoreTests.eq(h, Vec3.atBottomCenterOf(abs.west()), TrialAltarBlock.standBeside(h.getLevel(), abs),
                "water in front, lava to the right: to its left (west)");
        h.setBlock(rel.west().above(), Blocks.WATER);
        CoreTests.eq(h, Vec3.atBottomCenterOf(abs.south()), TrialAltarBlock.standBeside(h.getLevel(), abs),
                "water at head height on the left as well: behind it (south)");
        for (Direction d : Direction.Plane.HORIZONTAL) {
            h.setBlock(rel.relative(d), Blocks.AIR);
            h.setBlock(rel.relative(d).above(), Blocks.AIR);
        }
        BlockPos under = rel.north().below(); // the floor under the front spot, the spot itself free and dry
        BlockState floor = h.getBlockState(under);
        h.setBlock(under, Blocks.WATER);
        CoreTests.eq(h, Vec3.atBottomCenterOf(abs.east()), TrialAltarBlock.standBeside(h.getLevel(), abs),
                "water under the front spot: no ground there, to its right (east)");
        h.setBlock(under, floor);
        h.setBlock(rel, Blocks.AIR);
        h.succeed();
    }

    /**
     * Task 9 fix: the floor's trial stone comes in four turns (vanilla's random variant list: one model at y 0, 90, 180 and
     * 270), so its tiling does not repeat visibly; the bricks keep their courses (one variant). Read from the generated
     * blockstate on the classpath (the server's resource manager holds data, not assets).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trialStoneTurnsAtRandom(GameTestHelper h) {
        JsonObject stone = blockstate(h, "trial_stone").getAsJsonObject("variants");
        h.assertTrue(stone.has("") && stone.get("").isJsonArray(), "the trial stone's variant is a list: " + stone);
        JsonArray turns = stone.getAsJsonArray("");
        CoreTests.eq(h, 4, turns.size(), "four turns");
        for (int i = 0; i < 4; i++) {
            JsonObject v = turns.get(i).getAsJsonObject();
            CoreTests.eq(h, CelestialAscent.MODID + ":block/trial_stone", v.get("model").getAsString(), "turn " + i + "'s model");
            CoreTests.eq(h, i * 90, v.has("y") ? v.get("y").getAsInt() : 0, "turn " + i + "'s rotation");
            h.assertFalse(v.has("x"), "turn " + i + " stays level");
        }
        JsonObject bricks = blockstate(h, "trial_bricks").getAsJsonObject("variants");
        h.assertTrue(bricks.has("") && bricks.get("").isJsonObject(), "the bricks keep one variant: " + bricks);
        h.succeed();
    }

    /** A generated blockstate of the mod, read from the classpath (as GuideTests.langFile reads the lang files). */
    private static JsonObject blockstate(GameTestHelper h, String block) {
        String path = "/assets/" + CelestialAscent.MODID + "/blockstates/" + block + ".json";
        try (var in = TrialWorldTests.class.getResourceAsStream(path)) {
            h.assertTrue(in != null, path + " exists (./gradlew runData)");
            return JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Degrees between where a player at {@code at} looks with {@code yaw} (flat) and the way to C's centre. */
    private static double offCentre(BlockPos c, Vec3 at, float yaw) {
        double tx = c.getX() + 0.5 - at.x, tz = c.getZ() + 0.5 - at.z, r = Math.hypot(tx, tz);
        double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw)); // a yaw faces (-sin, cos)
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, (fx * tx + fz * tz) / r))));
    }

    /** Decision C: the colosseum as placed: floor, ring, lamps, wall, barrier ring, pillars, beacon, 56 blocks clear, the arrival spots; the sweep; the clear pass. */
    @GameTest(template = CoreTests.FLOOR, batch = ARENA, timeoutTicks = 200)
    public static void colosseumGeometry(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_ARENA);
        for (int dx = -18; dx <= 18; dx++) {
            for (int dz = -18; dz <= 18; dz++) {
                if (dx * dx + dz * dz > 18 * 18) continue;
                BlockPos col = c.offset(dx, 0, dz);
                h.assertTrue(level.getBlockState(col.below()).is(TrialItems.TRIAL_STONE.get()), "trial stone on top at " + dx + ", " + dz);
                h.assertTrue(level.getBlockState(col.below(2)).is(TrialItems.TRIAL_BRICKS.get())
                        && level.getBlockState(col.below(3)).is(TrialItems.TRIAL_BRICKS.get()), "two layers of bricks under it at " + dx + ", " + dz);
                h.assertTrue(level.getBlockState(col.below(4)).isAir(), "the void under the floor at " + dx + ", " + dz);
                for (int y = 0; y < TrialArena.CLEAR; y++) {
                    if (!level.getBlockState(col.above(y)).isAir()) h.fail("a block over the floor within 18 at " + dx + ", " + y + ", " + dz);
                }
            }
        }
        h.assertTrue(level.getBlockState(c.offset(20, -1, 0)).is(TrialItems.TRIAL_BRICKS.get()), "the ring of bricks at radius 20");
        h.assertTrue(level.getBlockState(c.offset(40, -1, 0)).is(TrialItems.TRIAL_STONE.get()), "the fight floor reaches 40");
        for (int y = 0; y < TrialArena.WALL_HEIGHT; y++) h.assertFalse(level.getBlockState(c.offset(41, y, 0)).isAir(), "the wall at 41, " + y);
        h.assertTrue(level.getBlockState(c.offset(0, TrialArena.WALL_HEIGHT, -41)).isAir(), "the wall's inner ring is 8 high");
        // The barrier ring, one block thick (coordinator answer 5): a ray from C's centre meets a barrier at every degree. A ray
        // can cross a barrier on a short chord (near where two of them touch at a corner), which three samples step over at 16
        // degrees; so it is read in tenths from 41 to 43 out, and the open cells round C are flooded as well: no way between them.
        int mid = TrialArena.CLEAR / 2;
        for (int deg = 0; deg < 360; deg++) {
            double a = Math.toRadians(deg);
            boolean barrier = false;
            for (int i = 0; i <= 20 && !barrier; i++) {
                double r = 41 + i * 0.1;
                barrier = level.getBlockState(c.offset((int) Math.round(r * Math.cos(a)), mid, (int) Math.round(r * Math.sin(a)))).is(Blocks.BARRIER);
            }
            h.assertTrue(barrier, "the barrier ring has no gap at " + deg + " degrees");
        }
        int reach = 44;
        boolean[][] seen = new boolean[2 * reach + 1][2 * reach + 1];
        java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<>();
        open.add(new int[]{0, 0});
        seen[reach][reach] = true;
        while (!open.isEmpty()) {
            int[] q = open.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = q[0] + d.getStepX(), z = q[1] + d.getStepZ();
                if (x * x + z * z > 43 * 43) h.fail("a way round the barrier ring at C + " + mid + ", out at " + x + ", " + z);
                if (seen[x + reach][z + reach] || level.getBlockState(c.offset(x, mid, z)).is(Blocks.BARRIER)) continue;
                seen[x + reach][z + reach] = true;
                open.add(new int[]{x, z});
            }
        }
        h.assertTrue(level.getBlockState(c.offset(42, TrialArena.CLEAR, 0)).is(Blocks.BARRIER), "the barriers reach C + 56");
        h.assertTrue(level.getBlockState(c.offset(42, TrialArena.CLEAR + 1, 0)).isAir(), "and end there");
        CoreTests.eq(h, TrialArena.PILLARS, TrialArena.pillars().size(), "eight pillars");
        for (BlockPos off : TrialArena.pillars()) {
            BlockPos p = c.offset(off);
            CoreTests.eq(h, TrialArena.PILLAR_RADIUS, (int) Math.round(Math.hypot(off.getX(), off.getZ())), "a pillar at radius 24");
            for (int y = 0; y < TrialArena.PILLAR_HEIGHT - 1; y++) h.assertTrue(level.getBlockState(p.above(y)).is(TrialItems.TRIAL_BRICKS.get()), "pillar bricks");
            h.assertTrue(level.getBlockState(p.above(TrialArena.PILLAR_HEIGHT - 1)).is(TrialItems.TRIAL_LAMP.get()), "a lamp on top");
            h.assertTrue(level.getBlockState(p.above(TrialArena.PILLAR_HEIGHT)).isAir(), "7 high");
        }
        h.assertTrue(level.getBlockState(c.offset(TrialArena.BEACON)).is(TrialItems.RETURN_BEACON.get()), "the Return Beacon at C + (0, 0, 36)");
        Vec3 pad = TrialArena.arrival(c, 0);
        CoreTests.eq(h, new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 30.5), pad, "the first arrival spot on the pad");
        h.assertTrue(level.getBlockState(BlockPos.containing(pad).below()).is(TrialItems.TRIAL_BRICKS.get()), "the pad's bricks");
        // Task 10 fix: the arrival arcs. Every spot of any roster size (each distinct spot, then the shared ones after them) is
        // free and on the floor, never in the beacon, the wall or a pillar; at least 26 from C, where the first boss spawns;
        // south of C within 75 degrees of the axis; its player faces C (Task 12 fix 2, TrialArena.arrivalYaw). The distinct spots
        // stand apart, so up to that many players stand alone. Every bad spot is collected, and the test fails once with them all.
        int spots = TrialArena.ARRIVAL_SPOTS;
        h.assertTrue(spots >= 120, "room for a large roster: " + spots + " spots");
        List<Vec3> distinct = new ArrayList<>();
        List<String> bad = new ArrayList<>();
        for (int i = 0; i <= Math.max(120, 2 * spots); i++) {
            Vec3 v = TrialArena.arrival(c, i);
            BlockPos at = BlockPos.containing(v);
            if (!level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir() || level.getBlockState(at.below()).isAir()) {
                bad.add(i + ": not free and on the floor at " + at.subtract(c));
            }
            double dx = v.x - (c.getX() + 0.5), dz = v.z - (c.getZ() + 0.5), r = Math.hypot(dx, dz);
            if (r < 26) bad.add(i + ": nearer C than 26, " + r + " (at " + at.subtract(c) + ")");
            if (dz <= 0 || Math.toDegrees(Math.atan2(Math.abs(dx), dz)) > TrialArena.ARRIVAL_HALF_ANGLE + 1e-6) {
                bad.add(i + ": not south of C within " + TrialArena.ARRIVAL_HALF_ANGLE + " degrees of the axis, at " + at.subtract(c));
            }
            double off = offCentre(c, v, TrialArena.arrivalYaw(i));
            if (off > 1) bad.add(i + ": its yaw " + TrialArena.arrivalYaw(i) + " misses C by " + off + " degrees (at " + at.subtract(c) + ")");
            if (i < spots) distinct.add(v);
        }
        for (int i = 0; i < distinct.size(); i++) {
            for (int j = i + 1; j < distinct.size(); j++) {
                if (distinct.get(i).distanceTo(distinct.get(j)) < 1.45) bad.add(i + " and " + j + ": closer than 1.45");
            }
        }
        CoreTests.eq(h, List.of(), bad, "the arrival spots (free on the floor, 26 or more from C, south within 75 degrees, facing C, apart)");
        // Task 12 fix 2: the pad's player, the farthest east and the farthest west face C within a degree (not all north).
        int east = 0, west = 0;
        for (int i = 0; i < distinct.size(); i++) {
            if (distinct.get(i).x > distinct.get(east).x) east = i;
            if (distinct.get(i).x < distinct.get(west).x) west = i;
        }
        h.assertTrue(distinct.get(east).x - (c.getX() + 0.5) > 20 && distinct.get(west).x - (c.getX() + 0.5) < -20,
                "far east and far west spots: " + distinct.get(east).subtract(Vec3.atCenterOf(c)) + ", " + distinct.get(west).subtract(Vec3.atCenterOf(c)));
        for (int i : new int[]{0, east, west}) {
            double off = offCentre(c, distinct.get(i), TrialArena.arrivalYaw(i));
            h.assertTrue(off <= 1, "arrival spot " + i + " at " + distinct.get(i).subtract(Vec3.atCenterOf(c)) + " faces C with yaw "
                    + TrialArena.arrivalYaw(i) + ": " + off + " degrees off");
        }
        h.assertTrue(Math.abs(Mth.wrapDegrees(TrialArena.arrivalYaw(0) - 180f)) < 0.01f, "the pad's player faces north: " + TrialArena.arrivalYaw(0));
        // The sweep (decision D10): a mob and a test player inside, an item and an XP orb; a mob just outside its box (50 from C).
        Pig pig = EntityType.PIG.create(level);
        pig.moveTo(c.getX() + 5.5, c.getY(), c.getZ() + 5.5);
        level.addFreshEntity(pig);
        Pig outside = EntityType.PIG.create(level);
        outside.moveTo(c.getX() + 0.5 + 50, c.getY(), c.getZ() + 0.5);
        level.addFreshEntity(outside);
        TrialTestKit.afterTest(h, outside::discard); // outside the arena's box: the arena's cleanup would leave it
        h.assertTrue(level.getEntitiesOfClass(Pig.class, outside.getBoundingBox()).contains(outside), "the outside pig is in a loaded chunk");
        ItemEntity item = new ItemEntity(level, c.getX() + 4.5, c.getY(), c.getZ() + 4.5, new ItemStack(Items.DIAMOND));
        level.addFreshEntity(item);
        ExperienceOrb orb = new ExperienceOrb(level, c.getX() + 3.5, c.getY(), c.getZ() + 3.5, 5);
        level.addFreshEntity(orb);
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + 2.5, c.getY(), c.getZ() + 2.5));
        h.assertTrue(TrialArena.sweep(level, c) >= 1, "the sweep discarded something");
        h.assertTrue(pig.isRemoved(), "the mob is gone");
        h.assertFalse(item.isRemoved() || orb.isRemoved() || p.isRemoved(), "items, XP orbs and players stay");
        h.assertFalse(outside.isRemoved(), "the sweep spares a mob outside its box");
        outside.discard();
        item.discard(); // the clear pass's check below wants no item in the arena
        orb.discard();
        // Coordinator answer 11: a stray block and a water source left over the floor are gone after the next placement.
        level.setBlock(c.offset(5, 1, 5), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);  // the floor + 2
        level.setBlock(c.offset(-5, 0, 5), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS); // the floor + 1, a source
        // Task 10 fix: a chest with an item in it goes without spilling it into the arena. The clear pass keeps to radius 40.5
        // (the wall's ring stays as it was, a block on its inner ring over its top as well: the template writes no air) and to
        // C + 12 (a block one over that stays).
        BlockPos chest = c.offset(7, 0, -7), onWall = c.offset(41, 9, 0), high = c.offset(3, TrialArena.CLEAR_PASS_TOP + 1, 3);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
        h.assertTrue(level.getBlockEntity(chest) instanceof ChestBlockEntity, "a chest");
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 5));
        level.setBlock(onWall, Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(high, Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        Map<BlockPos, BlockState> wall = new HashMap<>();
        for (int dx = -43; dx <= 43; dx++) {
            for (int dz = -43; dz <= 43; dz++) {
                double r = Math.hypot(dx, dz);
                if (r <= TrialArena.FLOOR_RADIUS || r > TrialArena.WALL_RADIUS) continue;
                for (int y = 0; y <= TrialArena.CLEAR_PASS_TOP; y++) wall.put(c.offset(dx, y, dz), level.getBlockState(c.offset(dx, y, dz)));
            }
        }
        h.assertTrue(wall.get(onWall).is(Blocks.GOLD_BLOCK), "the block on the wall's inner ring is in the wall's snapshot");
        h.assertTrue(TrialArena.place(level, c), "placed again");
        h.assertTrue(level.getBlockState(c.offset(5, 1, 5)).isAir() && level.getFluidState(c.offset(-5, 0, 5)).isEmpty(), "the leftovers are gone");
        h.assertTrue(level.getBlockState(chest).isAir(), "the chest is gone");
        CoreTests.eq(h, List.of(), level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(c)), "no item spilled into the arena");
        List<String> changed = new ArrayList<>();
        wall.forEach((q, s) -> {
            if (level.getBlockState(q) != s && changed.size() < 8) changed.add(q.subtract(c) + ": " + s + " -> " + level.getBlockState(q));
        });
        CoreTests.eq(h, List.of(), changed, "the clear pass leaves the wall's ring (past 40.5) as it was");
        h.assertTrue(level.getBlockState(high).is(Blocks.GOLD_BLOCK), "a block over C + 12 stays");
        BlockPos pillar = c.offset(TrialArena.pillars().get(0));
        h.assertTrue(level.getBlockState(pillar.above(TrialArena.PILLAR_HEIGHT - 1)).is(TrialItems.TRIAL_LAMP.get())
                && level.getBlockState(c.offset(TrialArena.BEACON)).is(TrialItems.RETURN_BEACON.get()), "the pillars and the beacon stand");
        h.succeed();
    }

    /**
     * Task 12 fix: placing a slot forgets the stale arena-edit records in its box ({@link ArenaEditData#forgetIn}). A boss
     * made but never added stands in for a crashed run's (its records saved, the boss never back, so never restored): it
     * froze the floor's top and put a block over it, inside the template's box, and one over the barriers' top, outside
     * it. After the next placement its records in the box are gone (none of any boss is left there), the one outside
     * stands, the floor is the template's again, and a new boss edits a formerly recorded position: no "another boss owns
     * the position" refusal for the 30 minutes of the safety sweep.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ARENA, timeoutTicks = 100)
    public static void placementForgetsStaleArenaEdits(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_STALE);
        CelestialBoss stale = Titans.FROST_TITAN.get().create(level), next = Titans.FROST_TITAN.get().create(level);
        for (CelestialBoss b : List.of(stale, next)) {
            b.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
            b.setHome(c);
        }
        BlockPos top = c.offset(6, -1, 0), over = c.offset(0, 1, 6), outside = c.offset(3, TrialArena.CLEAR + 2, 3);
        TrialTestKit.afterTest(h, () -> { // after the arena's own cleanup (registered first), which took the box's blocks away
            ArenaEditData.get(level).forgetIn(TrialArena.footprint(c));
            stale.arena().restoreAll(); // the record outside the box: its block goes
            next.arena().restoreAll();
        });
        BlockState ice = Blocks.PACKED_ICE.defaultBlockState(), stone = Blocks.STONE.defaultBlockState();
        h.assertTrue(stale.arena().set(top, ice), "the stale boss froze the floor's top");
        h.assertTrue(stale.arena().set(over, stone), "and put a block over the floor");
        h.assertTrue(stale.arena().set(outside, stone), "and one over the barriers' top, outside the template's box");
        h.assertFalse(TrialArena.footprint(c).isInside(outside), "outside the box indeed");
        CoreTests.eq(h, 3, ArenaEditData.get(level).count(stale.getUUID()), "the stale boss's records");
        h.assertTrue(TrialArena.place(level, c), "the slot placed again (a new run)");
        CoreTests.eq(h, 1, ArenaEditData.get(level).count(stale.getUUID()), "its records in the box forgotten, the one outside kept");
        h.assertTrue(ArenaEditData.get(level).isBossPlaced(outside, stone) && level.getBlockState(outside).is(Blocks.STONE),
                "the record outside the box stands, its block with it");
        CoreTests.eq(h, 0, ArenaEditData.get(level).forgetIn(TrialArena.footprint(c)), "no record of any boss left in the box");
        h.assertTrue(level.getBlockState(top).is(TrialItems.TRIAL_STONE.get()) && level.getBlockState(over).isAir(),
                "the template's floor again: trial stone, nothing over it");
        h.assertTrue(next.arena().set(top, ice), "a new boss edits a formerly recorded position");
        next.arena().restoreAll();
        h.assertTrue(level.getBlockState(top).is(TrialItems.TRIAL_STONE.get()), "its edit restored");
        CoreTests.eq(h, 0, ArenaEditData.get(level).count(next.getUUID()), "the new boss's records");
        h.succeed();
    }

    /** The grid (decision C): slot to centre; the chunks a colosseum covers; what counts as inside an arena. */
    @GameTest(template = CoreTests.FLOOR, batch = TrialPureTests.PURE)
    public static void arenaGridChunksAndInside(GameTestHelper h) {
        CoreTests.eq(h, new BlockPos(0, 101, 0), TrialArena.Grid.DEFAULT.centre(0), "slot 0");
        CoreTests.eq(h, new BlockPos(2048, 101, 0), TrialArena.Grid.DEFAULT.centre(1), "slot 1");
        CoreTests.eq(h, new BlockPos(0, 101, 2048), TrialArena.Grid.DEFAULT.centre(32), "slot 32: the next row");
        CoreTests.eq(h, new BlockPos(2048, 101, 2048), TrialArena.Grid.DEFAULT.centre(33), "slot 33");
        BlockPos c = TrialTestKit.grid(TrialTestKit.K_ARENA).centre(0);
        List<ChunkPos> chunks = TrialArena.chunks(c);
        CoreTests.eq(h, 36, chunks.size(), "six by six chunks");
        h.assertTrue(chunks.contains(new ChunkPos((c.getX() - 42) >> 4, (c.getZ() + 42) >> 4)), "the template's corner chunk");
        h.assertTrue(TrialArena.inside(c, new Vec3(c.getX() + 40, c.getY(), c.getZ())), "at the wall: inside");
        h.assertTrue(TrialArena.inside(c, new Vec3(c.getX(), c.getY() + 55, c.getZ())), "under the barriers' top: inside");
        // Final fix: the box reaches a margin over the barriers' top (C + CLEAR), so a player thrown over them is not out at once.
        h.assertTrue(TrialArena.TOP >= TrialArena.CLEAR + 16, "the box's top 16 or more over the barriers': C + " + TrialArena.TOP);
        h.assertTrue(TrialArena.inside(c, new Vec3(c.getX() + 0.5, c.getY() + TrialArena.CLEAR + 15, c.getZ() + 0.5)), "15 over the barriers' top: inside");
        h.assertFalse(TrialArena.inside(c, new Vec3(c.getX() + 0.5, c.getY() + TrialArena.TOP + 1, c.getZ() + 0.5)), "over the box's top: outside");
        CoreTests.eq(h, (double) c.getY() + TrialArena.TOP, TrialArena.box(c).maxY, "the sweep's box reaches the same top");
        h.assertFalse(TrialArena.inside(c, new Vec3(c.getX() + 50, c.getY(), c.getZ())), "past the sweep radius: outside");
        h.assertFalse(TrialArena.inside(c, new Vec3(c.getX(), c.getY() - 20, c.getZ())), "far under the floor: outside");
        h.succeed();
    }
}
