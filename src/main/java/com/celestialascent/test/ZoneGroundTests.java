package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ZoneGround;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link ZoneGround#groundUnder}: the framework's one "ground under a player", where a boss puts a zone under (or right
 * by) a creature. Looked for from the feet down, never from above them, and judged at the point, not by whole blocks.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ZoneGroundTests {
    private ZoneGroundTests() {}

    /**
     * The cases, each at a column of the floor (helper y 1 is the floor block, players stand at 2): the open floor; under
     * a low roof (2 blocks of headroom) the floor, not the roof ({@link ZoneGround#groundY} from the feet finds the roof:
     * it starts 2 blocks over them); a 1-high step is ground, a 2-high pillar at the feet is none (a wall); in an open
     * door, a closed door, on a ladder (also 2 up it) and in an open trapdoor the floor (they collide along one side only);
     * inside the closed door's side none; a bottom slab half a block up, a top slab a block up, a carpet 1/16 up, one snow
     * layer on the floor at its drawn top (1/8), three layers at 3/8; nothing under the point within the depth: none.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "zone_ground")
    public static void groundUnderThePlayer(GameTestHelper h) {
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        List<BlockPos> placed = new ArrayList<>();
        java.util.function.BiConsumer<BlockPos, BlockState> put = (rel, s) -> {
            BlockPos at = h.absolutePos(rel);
            h.getLevel().setBlock(at, s, quiet);
            placed.add(at);
        };
        put.accept(new BlockPos(2, 4, 2), Blocks.STONE_BRICKS.defaultBlockState()); // a low roof over (2, 2)
        put.accept(new BlockPos(5, 2, 2), Blocks.STONE_BRICKS.defaultBlockState()); // a step
        put.accept(new BlockPos(8, 2, 2), Blocks.STONE_BRICKS.defaultBlockState()); // a pillar, 2 high
        put.accept(new BlockPos(8, 3, 2), Blocks.STONE_BRICKS.defaultBlockState());
        for (int k = 0; k < 2; k++) {
            BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH).setValue(DoorBlock.OPEN, k == 0);
            put.accept(new BlockPos(2 + 3 * k, 2, 6), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            put.accept(new BlockPos(2 + 3 * k, 3, 6), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }
        for (int y = 2; y <= 4; y++) {
            put.accept(new BlockPos(8, y, 5), Blocks.STONE_BRICKS.defaultBlockState());
            put.accept(new BlockPos(8, y, 6), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
        }
        put.accept(new BlockPos(11, 2, 6), Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.NORTH).setValue(TrapDoorBlock.OPEN, true));
        put.accept(new BlockPos(2, 2, 10), Blocks.STONE_BRICK_SLAB.defaultBlockState());
        put.accept(new BlockPos(5, 2, 10), Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        put.accept(new BlockPos(8, 2, 10), Blocks.WHITE_CARPET.defaultBlockState());
        put.accept(new BlockPos(11, 2, 10), Blocks.SNOW.defaultBlockState());
        put.accept(new BlockPos(14, 2, 10), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3));
        double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
        h.runAfterDelay(1, () -> {
            check(h, floor, "the open floor", 12.5, 2.5, 0, 0.0);
            check(h, floor, "under a low roof", 2.5, 2.5, 0, 0.0);
            Vec3 roof = h.absoluteVec(new Vec3(2.5, 2, 2.5));
            double viaGroundY = ZoneGround.groundY(h.getLevel(), (int) Math.floor(roof.x), (int) Math.floor(roof.z), roof.y, 16);
            h.assertTrue(Math.abs(viaGroundY - (floor + 3)) < 1e-6, "groundY from the feet finds the roof (why zones under players use groundUnder): " + (viaGroundY - floor));
            check(h, floor, "on a 1-high step", 5.5, 2.5, 0, 1.0);
            check(h, floor, "a 2-high pillar at the feet", 8.5, 2.5, 0, null);
            check(h, floor, "in an open door", 2.5, 6.5, 0, 0.0);
            check(h, floor, "in a closed door", 5.5, 6.5, 0, 0.0);
            check(h, floor, "inside the closed door's side", 5.5, 6.95, 0, null);
            check(h, floor, "on a ladder", 8.5, 6.5, 0, 0.0);
            check(h, floor, "climbing the ladder 2 up", 8.5, 6.5, 2, 0.0);
            check(h, floor, "in an open trapdoor", 11.5, 6.5, 0, 0.0);
            check(h, floor, "on a bottom slab", 2.5, 10.5, 0.5, 0.5);
            check(h, floor, "on a top slab", 5.5, 10.5, 1, 1.0);
            check(h, floor, "on a carpet", 8.5, 10.5, 1 / 16.0, 1 / 16.0);
            check(h, floor, "in one snow layer", 11.5, 10.5, 0, 0.125);
            check(h, floor, "on three snow layers", 14.5, 10.5, 0.25, 0.375);
            Vec3 high = h.absoluteVec(new Vec3(12.5, 2, 13.5));
            h.assertTrue(Double.isNaN(ZoneGround.groundUnder(h.getLevel(), high.x, high.z, high.y + 8, 4)), "nothing within the depth: none");
            for (BlockPos p : placed) h.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), quiet);
            h.succeed();
        });
    }

    /** groundUnder at helper {@code x, z} from feet {@code feet} over the floor: {@code want} over the floor, or none for null. */
    private static void check(GameTestHelper h, double floor, String what, double x, double z, double feet, Double want) {
        Vec3 v = h.absoluteVec(new Vec3(x, 0, z));
        double g = ZoneGround.groundUnder(h.getLevel(), v.x, v.z, floor + feet, 16);
        if (want == null) h.assertTrue(Double.isNaN(g), what + ": none, not " + (g - floor));
        else h.assertTrue(Math.abs(g - (floor + want)) < 1e-6, what + ": " + (Double.isNaN(g) ? "none" : String.valueOf(g - floor)) + ", not " + want);
    }
}
