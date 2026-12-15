package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The aerial arena (decision E): the box, the soft edge, the rescue near the fall point (the final review's M6). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EdgeTests {
    static final String EDGE = "b3b_edge";
    static final String EDGE_LINE = "message.celestialascent.zenith.edge";

    /**
     * Once his sky is free, a player flying more than 40 blocks (flat) from C is pushed back toward C, and told "The
     * Zenith ends here" once in 40 ticks however long they stay; one standing (not flying), a spectator and a flier outside
     * the box are not pushed nor told (only the fight's fliers and gliders), and the run's two stay in it inside the box
     * of 46: the flier pushed back is neither dropped from the run nor sent to the altar.
     */
    @GameTest(template = CoreTests.FLOOR, batch = EDGE, timeoutTicks = 300)
    public static void theZenithEndsAtFortyForFliers(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer flier = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer walker = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        ServerPlayer spectator = TrialTestKit.playerOnFloor(h, new Vec3(10.5, 2, 6.5)); // not in the run
        ServerPlayer outside = TrialTestKit.playerOnFloor(h, new Vec3(12.5, 2, 6.5));   // not in the run
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_SOFT_EDGE, altar, List.of(), flier, walker);
        BlockPos c = run.centre();
        Vec3 flown = new Vec3(c.getX() + 42.5, c.getY() + 10, c.getZ() + 0.5);
        long[] since = {-1};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying()) return;
            if (since[0] < 0) {
                ZenithTestKit.ascended(k); // his sky free: the edge holds from now
                flier.getAbilities().mayfly = true;
                flier.getAbilities().flying = true;
                flier.onUpdateAbilities();
                flier.teleportTo(level, flown.x, flown.y, flown.z, 0, 0);
                walker.teleportTo(level, c.getX() + 0.5, c.getY() + 10, c.getZ() + 42.5, 0, 0);
                walker.setOnGround(true); // standing, as the server sees it (test players never tick): not aloft
                spectator.setGameMode(GameType.SPECTATOR);
                spectator.teleportTo(level, c.getX() - 42.5, c.getY() + 10, c.getZ() + 0.5, 0, 0); // 43 out, flying as a spectator
                outside.getAbilities().mayfly = true;
                outside.getAbilities().flying = true;
                outside.onUpdateAbilities();
                // 50 out on the diagonal: past the box's 46, though inside the square it is searched in
                outside.teleportTo(level, c.getX() + 35.5, c.getY() + 10, c.getZ() - 35.5, 0, 0);
                flier.setDeltaMovement(Vec3.ZERO);
                walker.setDeltaMovement(Vec3.ZERO);
                spectator.setDeltaMovement(Vec3.ZERO);
                outside.setDeltaMovement(Vec3.ZERO);
                since[0] = level.getGameTime();
                return;
            }
            long t = level.getGameTime() - since[0];
            if (t == 3) {
                h.assertTrue(flier.getDeltaMovement().x < -0.5, "the flier pushed back toward C: " + flier.getDeltaMovement());
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(flier, EDGE_LINE, true), "told once");
                CoreTests.eq(h, Vec3.ZERO, walker.getDeltaMovement(), "one standing, not flying, is not pushed");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(walker, EDGE_LINE, true), "nor told");
                CoreTests.eq(h, Vec3.ZERO, spectator.getDeltaMovement(), "a spectator is not pushed");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(spectator, EDGE_LINE, true), "nor told, the spectator");
                CoreTests.eq(h, Vec3.ZERO, outside.getDeltaMovement(), "a flier outside the box is not pushed");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(outside, EDGE_LINE, true), "nor told, the flier outside");
            } else if (t == 30) {
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(flier, EDGE_LINE, true), "still once within 40 ticks");
                h.assertTrue(run.isActive(flier.getUUID()) && run.isActive(walker.getUUID()), "both in the run: inside the box of 46");
                h.assertTrue(flier.position().distanceTo(flown) < 1e-6, "the flier pushed back is where it flew, not sent to the altar: " + flier.position());
                h.assertFalse(Bosses2Tests.received(flier, "zenith.celestialascent.left_arena"), "nor told it left the arena");
                h.succeed();
            }
        });
    }

    /**
     * The rescue lands a player near where they fell, never in his body: under the dais, where he stands, the nearest safe
     * floor outside his box grown by 1.5, a few blocks from the fall. Never on a gate's pillar either: under the east
     * gate's inner pillar row, on the floor beside it, not on its top (C + 6), which the islands cannot reach once the
     * seams are gone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = EDGE, timeoutTicks = 200)
    public static void aRescueNeverLandsInHisBody(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer q = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_RESCUE_NEAR, altar, List.of(), p, q);
        BlockPos c = run.centre();
        boolean[] done = {false};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (done[0] || k == null || p.tickCount <= 60 || q.tickCount <= 60) return; // the knight on his dais, the players hurtable
            done[0] = true; // once: a second rescue within FallRescue.GUARD would not come
            p.teleportTo(level, k.getX(), c.getY() - 14, k.getZ(), 0, 0);
            h.assertTrue(FallRescue.tick(p), "rescued");
            AABB body = k.getBoundingBox().inflate(1.5);
            h.assertFalse(body.intersects(p.getBoundingBox()), "not in his body grown by 1.5: " + p.position() + " beside " + k.position());
            h.assertTrue(Math.hypot(p.getX() - k.getX(), p.getZ() - k.getZ()) < 4.5, "a few blocks from where they fell");
            h.assertTrue(ZenithArena.inside(c, p.position()), "on the arena's floor");
            CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(28, 3), "column (28, 3): the east gate's inner pillar row");
            q.teleportTo(level, c.getX() + 28.5, c.getY() - 14, c.getZ() + 3.5, 0, 0);
            h.assertTrue(FallRescue.tick(q), "rescued under the gate");
            CoreTests.eq(h, (double) c.getY(), q.getY(), "on the floor beside the gate, not on its pillar (C + 6)");
            h.succeed();
        });
    }
}
