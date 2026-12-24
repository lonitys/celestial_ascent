package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.core.Travel;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import com.celestialascent.zenith.ZenithLampBlock;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** B3a decisions B and C: the Zenith's dimension files, its blocks, the throne's geometry, and the template placed against it. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ZenithWorldTests {
    private ZenithWorldTests() {}

    static final String WORLD = "b3a_zenith_world";

    private static JsonObject data(GameTestHelper h, String path) {
        var res = h.getLevel().getServer().getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path));
        h.assertTrue(res.isPresent(), path + " exists (run tools/make_dimensions.py)");
        try (var reader = res.get().openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Decision B: the trial's settings under the Zenith's own keys: a void, a fixed night, the Fallen Stars' sky, no beds or anchors. */
    @GameTest(template = CoreTests.FLOOR, batch = WORLD)
    public static void zenithDimensionFiles(GameTestHelper h) {
        JsonObject type = data(h, "dimension_type/zenith.json");
        CoreTests.eq(h, 18000L, type.get("fixed_time").getAsLong(), "a fixed night");
        CoreTests.eq(h, Travel.FALLEN_STARS.location().toString(), type.get("effects").getAsString(), "the Fallen Stars' sky");
        CoreTests.eq(h, 0.4, type.get("ambient_light").getAsDouble(), "readable without torches");
        h.assertFalse(type.get("bed_works").getAsBoolean() || type.get("respawn_anchor_works").getAsBoolean() || type.get("has_raids").getAsBoolean(),
                "no beds, anchors or raids");
        CoreTests.eq(h, 0, type.get("min_y").getAsInt(), "min_y");
        CoreTests.eq(h, 256, type.get("height").getAsInt(), "height");
        JsonObject dim = data(h, "dimension/zenith.json");
        CoreTests.eq(h, "celestialascent:zenith", dim.get("type").getAsString(), "its type");
        JsonObject settings = dim.getAsJsonObject("generator").getAsJsonObject("settings");
        CoreTests.eq(h, "celestialascent:zenith", settings.get("biome").getAsString(), "its biome");
        CoreTests.eq(h, 0, settings.getAsJsonArray("layers").size(), "a void");
        JsonObject biome = data(h, "worldgen/biome/zenith.json");
        h.assertFalse(biome.get("has_precipitation").getAsBoolean(), "no rain or snow");
        for (var e : biome.getAsJsonObject("spawners").entrySet()) CoreTests.eq(h, 0, e.getValue().getAsJsonArray().size(), "no " + e.getKey() + " spawns");
        h.succeed();
    }

    /** Decision C: stone and seam are natural ground, the bricks and the lamp are not; the lamp's light follows its lit state; all breakable. */
    @GameTest(template = CoreTests.FLOOR, batch = WORLD)
    public static void zenithBlocks(GameTestHelper h) {
        BlockState stone = ZenithBlocks.ZENITH_STONE.get().defaultBlockState();
        BlockState seam = ZenithBlocks.ZENITH_SEAM_STONE.get().defaultBlockState();
        BlockState bricks = ZenithBlocks.ZENITH_BRICKS.get().defaultBlockState();
        BlockState lamp = ZenithBlocks.ZENITH_LAMP.get().defaultBlockState();
        h.assertTrue(stone.is(ArenaEdits.NATURAL_GROUND) && seam.is(ArenaEdits.NATURAL_GROUND), "stone and seam are natural ground");
        h.assertFalse(bricks.is(ArenaEdits.NATURAL_GROUND) || lamp.is(ArenaEdits.NATURAL_GROUND), "bricks and lamp are not");
        h.assertFalse(lamp.is(ArenaEdits.PROTECTED), "the lamp is no protected block: the realms light it as an arena edit (decision E8)");
        h.assertFalse(lamp.getValue(ZenithLampBlock.LIT), "a lamp is dark by default");
        CoreTests.eq(h, 4, lamp.getLightEmission(), "a dark lamp glows faintly");
        CoreTests.eq(h, 15, lamp.setValue(ZenithLampBlock.LIT, true).getLightEmission(), "a lit lamp shines");
        for (Realm r : Realm.values()) h.assertTrue(lamp.setValue(ZenithLampBlock.REALM, r).getBlock() == ZenithBlocks.ZENITH_LAMP.get(), "a lamp per realm");
        for (BlockState s : new BlockState[]{stone, seam, bricks, lamp}) {
            CoreTests.eq(h, 2.0f, s.getBlock().defaultDestroyTime(), s + " breaks as the trial's blocks (ArenaEdits refuses unbreakable ones)");
            CoreTests.eq(h, 1200f, s.getBlock().getExplosionResistance(), s + " resists blasts");
            h.assertFalse(s.hasBlockEntity(), s + " has no block entity");
        }
        h.succeed();
    }

    /** Decision C: the islands, the seams between them, the gates' footprints, outside the disc; and the gaps no wider than planned. */
    @GameTest(template = CoreTests.FLOOR, batch = WORLD)
    public static void islandGeometry(GameTestHelper h) {
        CoreTests.eq(h, 0, ZenithArena.island(0, 0), "C is on the central island");
        CoreTests.eq(h, 0, ZenithArena.island(9, 0), "radius 9 still central");
        CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(0, 10), "radius 10 on the south axis: a seam");
        CoreTests.eq(h, 1, ZenithArena.island(0, 19), "south (0 degrees) is island 1");
        CoreTests.eq(h, 2, ZenithArena.island(16, 10), "60 degrees towards east is island 2");
        CoreTests.eq(h, 3, ZenithArena.island(16, -10), "120 degrees is island 3");
        CoreTests.eq(h, 4, ZenithArena.island(0, -19), "north (180 degrees) is island 4, the throne's");
        CoreTests.eq(h, 5, ZenithArena.island(-16, -10), "240 degrees is island 5");
        CoreTests.eq(h, 6, ZenithArena.island(-16, 10), "300 degrees is island 6");
        CoreTests.eq(h, 1, ZenithArena.island(0, 27), "the outer island reaches radius 27");
        CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(0, 28), "under the south gate's arch: a seam");
        CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(3, 28), "a gate pillar's footprint");
        CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(-4, 30), "a gate pillar's footprint at the rim");
        CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(29, 4), "the east gate");
        CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(-3, -29), "the north gate");
        CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(-30, -3), "the west gate");
        CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(21, 21), "inside the disc (29.7) between islands: a seam");
        CoreTests.eq(h, ZenithArena.OUTSIDE, ZenithArena.island(22, 22), "radius 31.1: outside");
        CoreTests.eq(h, ZenithArena.OUTSIDE, ZenithArena.island(0, 31), "radius 31: outside");
        int[] counts = new int[7];
        int gates = 0;
        for (int dx = -ZenithArena.HALF; dx <= ZenithArena.HALF; dx++) {
            for (int dz = -ZenithArena.HALF; dz <= ZenithArena.HALF; dz++) {
                int k = ZenithArena.island(dx, dz);
                if (k >= 0) counts[k]++;
                if (k == ZenithArena.GATE) gates++;
            }
        }
        CoreTests.eq(h, 4 * 4 * 3, gates, "four gates of two 2 x 3 pillar footprints");
        CoreTests.eq(h, counts[1], counts[4], "the south and north islands are mirror images (their edge columns at radius 8 on both sides)");
        for (int k : new int[]{3, 5, 6}) CoreTests.eq(h, counts[2], counts[k], "the four slanted islands are mirror images (" + k + ")");
        h.assertTrue(ZenithArena.island(8, -19) == 4 && ZenithArena.island(-8, -19) == 4, "both edge columns of the north island");
        h.assertTrue(counts[0] > counts[1], "the central island is the largest");
        h.succeed();
    }

    /** Decision C: the arrival spots on the south island facing C, the knight's spawn on the dais, the box of radius 46 from the floor - 24 to C + 72. */
    @GameTest(template = CoreTests.FLOOR, batch = WORLD)
    public static void arrivalSpawnAndBox(GameTestHelper h) {
        BlockPos c = new BlockPos(1000, 101, 2000);
        for (int i = 0; i < ZenithArena.ARRIVAL_SPOTS; i++) {
            Vec3 at = ZenithArena.arrival(c, i);
            int dx = Mth.floor(at.x) - c.getX(), dz = Mth.floor(at.z) - c.getZ();
            CoreTests.eq(h, 1, ZenithArena.island(dx, dz), "arrival spot " + i + " stands on the south island");
            CoreTests.eq(h, (double) c.getY(), at.y, "on the floor");
        }
        CoreTests.eq(h, ZenithArena.arrival(c, 0), ZenithArena.arrival(c, ZenithArena.ARRIVAL_SPOTS), "a larger roster shares the spots again");
        h.assertTrue(Math.abs(Mth.wrapDegrees(ZenithArena.arrivalYaw(0) - 180f)) < 0.01f, "the pad's player faces north, the throne ahead");
        Vec3 spawn = ZenithArena.bossSpawn(c);
        CoreTests.eq(h, new Vec3(1000.5, 102, 1979.5), spawn, "on the dais at C + (0, 1, -21)");
        CoreTests.eq(h, 4, ZenithArena.island(0, -21), "the dais lies on the north island");
        h.assertTrue(ZenithArena.inside(c, new Vec3(1000.5, 101 - 25, 2000.5)), "the box reaches the floor (y 100) - 24 (below the rescue line)");
        h.assertFalse(ZenithArena.inside(c, new Vec3(1000.5, 101 - 26, 2000.5)), "not lower");
        h.assertTrue(ZenithArena.inside(c, new Vec3(1000.5 + 46, 120, 2000.5)), "radius 46 (the aerial finale's room)");
        h.assertFalse(ZenithArena.inside(c, new Vec3(1000.5 + 47, 120, 2000.5)), "not wider");
        CoreTests.eq(h, 40.0, ZenithArena.SOFT_EDGE, "the soft edge for fliers at 40, inside the box");
        h.assertTrue(ZenithArena.inside(c, new Vec3(1000.5, 101 + 72, 2000.5)) && !ZenithArena.inside(c, new Vec3(1000.5, 101 + 73, 2000.5)), "up to C + 72");
        h.succeed();
    }

    /**
     * Decision C: the placed template against ZenithArena: three layers of floor over the disc, the top Zenith Stone on the
     * islands and gates, seam stone on the seams, bricks under it and on the arrival pad; nothing beyond the disc; air over
     * the floor within radius 19 up to C + 56; the dais, the throne, the four gates with their realm's lamp (dark), the beacon.
     */
    @GameTest(template = CoreTests.FLOOR, batch = WORLD, timeoutTicks = 200)
    public static void templateMatchesTheGeometry(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ZENITH_TEMPLATE);
        Block stone = ZenithBlocks.ZENITH_STONE.get(), seam = ZenithBlocks.ZENITH_SEAM_STONE.get(), bricks = ZenithBlocks.ZENITH_BRICKS.get();
        for (int dx = -ZenithArena.HALF; dx <= ZenithArena.HALF; dx++) {
            for (int dz = -ZenithArena.HALF; dz <= ZenithArena.HALF; dz++) {
                int k = ZenithArena.island(dx, dz);
                BlockPos top = c.offset(dx, -1, dz);
                if (k == ZenithArena.OUTSIDE) {
                    for (int y = -3; y <= -1; y++) h.assertTrue(level.getBlockState(c.offset(dx, y, dz)).isAir(), "nothing outside the disc at " + dx + ", " + dz);
                    continue;
                }
                Block want = ZenithArena.onPad(dx, dz) ? bricks : k == ZenithArena.SEAM ? seam : stone;
                h.assertTrue(level.getBlockState(top).is(want), "the top at " + dx + ", " + dz + " (" + k + ") is " + want + ", not " + level.getBlockState(top));
                h.assertTrue(level.getBlockState(top.below()).is(bricks) && level.getBlockState(top.below(2)).is(bricks), "bricks under " + dx + ", " + dz);
                if (dx * dx + dz * dz <= 19 * 19) {
                    for (int y = 0; y <= ZenithArena.CLEAR; y++) {
                        h.assertTrue(level.getBlockState(c.offset(dx, y, dz)).isAir(), "air over the floor within radius 19 at " + dx + ", " + y + ", " + dz);
                    }
                }
            }
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -24; dz <= -20; dz++) h.assertTrue(level.getBlockState(c.offset(dx, 0, dz)).is(bricks), "the dais at " + dx + ", " + dz);
        }
        BlockPos throne = c.offset(ZenithArena.THRONE);
        BlockState seat = level.getBlockState(throne);
        h.assertTrue(seat.is(Blocks.QUARTZ_STAIRS) && seat.getValue(StairBlock.FACING) == Direction.NORTH && seat.getValue(StairBlock.HALF) == Half.BOTTOM,
                "the throne's seat: a bottom quartz stair facing north (its back to the north, so it faces the arrival pad), not " + seat);
        for (Direction side : new Direction[]{Direction.WEST, Direction.EAST}) {
            BlockState arm = level.getBlockState(throne.relative(side));
            h.assertTrue(arm.is(Blocks.QUARTZ_SLAB) && arm.getValue(SlabBlock.TYPE) == SlabType.BOTTOM, "the throne's " + side + " arm, a bottom quartz slab, not " + arm);
        }
        for (int y = 0; y < 3; y++) h.assertTrue(level.getBlockState(throne.north().above(y)).is(bricks), "its back, three high, at " + y);
        h.assertTrue(level.getBlockState(throne.north().above(3)).is(Blocks.GOLD_BLOCK), "its gold crown on the back");
        h.assertTrue(level.getBlockState(c.offset(ZenithArena.BOSS_SPAWN)).isAir() && level.getBlockState(c.offset(ZenithArena.BOSS_SPAWN).above()).isAir()
                && level.getBlockState(c.offset(ZenithArena.BOSS_SPAWN).above(2)).isAir(), "room for the knight in front of the throne");
        h.assertTrue(level.getBlockState(c.offset(ZenithArena.BEACON)).is(TrialItems.RETURN_BEACON.get()), "the return beacon");
        for (Realm r : Realm.values()) {
            BlockState lamp = level.getBlockState(c.offset(ZenithArena.lamp(r)));
            h.assertTrue(lamp.is(ZenithBlocks.ZENITH_LAMP.get()) && lamp.getValue(ZenithLampBlock.REALM) == r && !lamp.getValue(ZenithLampBlock.LIT),
                    r + "'s gate carries its dark lamp, not " + lamp);
            for (int t : new int[]{-4, -3, 3, 4}) {
                for (int rad = 28; rad <= 30; rad++) {
                    for (int y = 0; y < ZenithArena.GATE_PILLAR_HEIGHT; y++) {
                        h.assertTrue(level.getBlockState(c.offset(ZenithArena.gateBlock(r, t, y, rad))).is(bricks), r + "'s pillar at " + t + ", " + y + ", " + rad);
                    }
                }
            }
            for (int t = -4; t <= 4; t++) {
                if (t != 0) h.assertTrue(level.getBlockState(c.offset(ZenithArena.gateBlock(r, t, ZenithArena.GATE_PILLAR_HEIGHT, 29))).is(bricks), r + "'s lintel at " + t);
            }
        }
        CoreTests.eq(h, Map.of(Realm.ELEMENTS, Direction.SOUTH, Realm.ENDER, Direction.EAST, Realm.STARS, Direction.NORTH, Realm.VOID, Direction.WEST),
                Map.of(Realm.ELEMENTS, Realm.ELEMENTS.gate(), Realm.ENDER, Realm.ENDER.gate(), Realm.STARS, Realm.STARS.gate(), Realm.VOID, Realm.VOID.gate()),
                "the gates' sides");
        h.succeed();
    }
}
