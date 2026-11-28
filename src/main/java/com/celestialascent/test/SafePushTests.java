package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.SafePush;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** {@link SafePush}: pushes that never land anyone in the void, in lava, in fire or on magma. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SafePushTests {
    private SafePushTests() {}

    /** The SafePush tests build their own ground and push past it: a batch of their own. */
    private static final String BATCH = "safe_push";

    /**
     * A push that would land in lava, in fire or on a magma block counts as unsafe, as one over the void does: it is
     * shortened to the first share that lands on plain ground ({@link SafePush#of}), still away and with its lift. Four
     * lanes of the floor, a pig at the start of each and the same push along each (1 block a tick out, 0.4 up: it lands
     * about 7 blocks out); from 4.5 to 8.5 blocks out lie a lava pool, fire on the floor and magma blocks; the last lane
     * is plain floor, where the push stays in full.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 20, batch = BATCH)
    public static void pushNeverLandsInLavaFireOrMagma(GameTestHelper h) {
        Vec3 push = new Vec3(1.0, 0.4, 0);
        String[] lanes = {"lava", "fire", "magma", "plain"};
        Map<BlockPos, BlockState> before = new HashMap<>();
        List<Entity> pigs = new ArrayList<>();
        for (int lane = 0; lane < lanes.length; lane++) {
            int z = 3 + 3 * lane;
            for (int x = 7; x <= 10; x++) {
                BlockPos floor = new BlockPos(x, 1, z);
                before.put(floor, h.getBlockState(floor));
                before.put(floor.above(), h.getBlockState(floor.above()));
                switch (lanes[lane]) {
                    case "lava" -> h.setBlock(floor, Blocks.LAVA);
                    case "fire" -> h.setBlock(floor.above(), Blocks.FIRE);
                    case "magma" -> h.setBlock(floor, Blocks.MAGMA_BLOCK);
                    default -> { }
                }
            }
            pigs.add(h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(2.5, 2, z + 0.5)));
        }
        h.runAfterDelay(1, () -> {
            for (int lane = 0; lane < lanes.length; lane++) {
                Entity pig = pigs.get(lane);
                Vec3 from = pig.position();
                double fullX = h.relativeVec(SafePush.landing(from, push)).x;
                h.assertTrue(fullX >= 7 && fullX < 11, lanes[lane] + ": the full push lands 7 to 10 blocks out, at " + fullX);
                Vec3 safe = SafePush.of(pig, push);
                if (lanes[lane].equals("plain")) {
                    h.assertTrue(safe.equals(push), "plain floor: the full push, " + safe);
                    continue;
                }
                h.assertFalse(SafePush.landsOnGround(h.getLevel(), from, push), lanes[lane] + ": the full push is unsafe");
                h.assertTrue(safe.x > 0.05 && safe.x < push.x - 1e-6, lanes[lane] + ": a shorter push away, " + safe);
                h.assertTrue(Math.abs(safe.y - push.y) < 1e-9 && Math.abs(safe.z) < 1e-9, lanes[lane] + ": the lift kept, " + safe);
                double x = h.relativeVec(SafePush.landing(from, safe)).x;
                h.assertTrue(x < 7, lanes[lane] + ": it lands short of it, at " + x);
            }
            before.forEach(h::setBlock);
            pigs.forEach(Entity::discard);
            h.succeed();
        });
    }
}
