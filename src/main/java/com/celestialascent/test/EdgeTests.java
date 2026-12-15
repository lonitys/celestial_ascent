package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.FinaleEdge;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithArena;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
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
     * Once his sky is free, a player flying more than 40 blocks (flat) from C is pushed back toward C, its speed along the
     * edge kept, the push sent to its client (hurtMarked), and told "The Zenith ends here" once in 40 ticks however long
     * they stay; one not flying, a spectator and a flier outside the box are not pushed nor told (only the fight's fliers
     * and gliders). A flier at 45 racing outward at 1.5 a tick (a rocket's boost) is held on the 42 circle on its next
     * step, its outward speed turned into the push and sent to its client right behind the teleport (no stall); one above
     * C + 66 is held down there and told too. A flier of the run that a burst of its move packets carried past the box
     * (48) between two ticks is held at 42 by his next tick, before the run's step at that tick's end. The run's five stay
     * in it: neither the pushed nor the held are dropped from the run or sent to the altar.
     */
    @GameTest(template = CoreTests.FLOOR, batch = EDGE, timeoutTicks = 300)
    public static void theZenithEndsAtFortyForFliers(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer flier = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer walker = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        ServerPlayer racer = ZenithTestKit.worthy(h, new Vec3(4.5, 2, 6.5), 0);
        ServerPlayer climber = ZenithTestKit.worthy(h, new Vec3(2.5, 2, 6.5), 0);
        ServerPlayer strayer = ZenithTestKit.worthy(h, new Vec3(2.5, 2, 8.5), 0);
        ServerPlayer spectator = TrialTestKit.playerOnFloor(h, new Vec3(10.5, 2, 6.5)); // not in the run
        ServerPlayer outside = TrialTestKit.playerOnFloor(h, new Vec3(12.5, 2, 6.5));   // not in the run
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_SOFT_EDGE, altar, List.of(), flier, walker, racer, climber, strayer);
        BlockPos c = run.centre();
        Vec3 flown = new Vec3(c.getX() + 42.0, c.getY() + 10, c.getZ() + 0.5); // 41.5 east of C: pushed, not held
        Vec3 raced = new Vec3(c.getX() + 0.5, c.getY() + 10, c.getZ() + 0.5 - 45); // 45 north, racing outward
        Vec3 climbed = new Vec3(c.getX() + 0.5 - 10, c.getY() + FinaleEdge.CEILING_HOLD + 4, c.getZ() + 0.5); // 4 above the ceiling's hold
        Vec3 strayed = new Vec3(c.getX() + 0.5, c.getY() + 20, c.getZ() + 0.5 + 48); // 48 south: past the box's 46
        Vec3 along = new Vec3(0, 0, 0.5); // the flier's speed along the edge (east of C: tangential is z)
        long[] since = {-1};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying()) return;
            if (since[0] < 0) {
                ZenithTestKit.ascended(k); // his sky free: the edge holds from now
                for (ServerPlayer p : List.of(flier, racer, climber, strayer)) {
                    p.getAbilities().mayfly = true;
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                }
                flier.teleportTo(level, flown.x, flown.y, flown.z, 0, 0);
                racer.teleportTo(level, raced.x, raced.y, raced.z, 180, 0);
                climber.teleportTo(level, climbed.x, climbed.y, climbed.z, 0, -90);
                walker.teleportTo(level, c.getX() + 0.5, c.getY() + 10, c.getZ() + 42.5, 0, 0); // not flying nor gliding: not aloft
                spectator.setGameMode(GameType.SPECTATOR);
                spectator.teleportTo(level, c.getX() - 42.5, c.getY() + 10, c.getZ() + 0.5, 0, 0); // 43 out, flying as a spectator
                outside.getAbilities().mayfly = true;
                outside.getAbilities().flying = true;
                outside.onUpdateAbilities();
                // 50 out on the diagonal: past the box's 46, though inside the square it is searched in
                outside.teleportTo(level, c.getX() + 35.5, c.getY() + 10, c.getZ() - 35.5, 0, 0);
                flier.setDeltaMovement(along);
                racer.setDeltaMovement(new Vec3(0, 0, -1.5)); // outward (north) at 1.5 a tick
                climber.setDeltaMovement(new Vec3(0, 1, 0));
                walker.setDeltaMovement(Vec3.ZERO);
                spectator.setDeltaMovement(Vec3.ZERO);
                outside.setDeltaMovement(Vec3.ZERO);
                strayer.setDeltaMovement(Vec3.ZERO);
                // A burst of the strayer's move packets carries it past the box between this tick and his next: a task
                // on the server's queue, run between two ticks as packets are, after the run's step at this tick's end.
                MinecraftServer server = level.getServer();
                server.tell(new TickTask(server.getTickCount(), () -> strayer.teleportTo(level, strayed.x, strayed.y, strayed.z, 0, 0)));
                since[0] = level.getGameTime();
                return;
            }
            long t = level.getGameTime() - since[0];
            if (t == 1) { // his next tick
                double out = Math.hypot(racer.getX() - (c.getX() + 0.5), racer.getZ() - (c.getZ() + 0.5));
                h.assertTrue(out <= FinaleEdge.EDGE_HOLD + 1e-6, "the racer held at or within 42 on the next step: " + out);
                DifficultyWiringTests.near(h, raced.y, racer.getY(), 1e-9, "on its own height");
                DifficultyWiringTests.near(h, raced.x, racer.getX(), 1e-9, "on its own radial line");
                h.assertTrue(racer.getDeltaMovement().z >= FinaleEdge.EDGE_PUSH - 1e-9, "its outward speed turned into the push inward: " + racer.getDeltaMovement());
                DifficultyWiringTests.near(h, c.getY() + FinaleEdge.CEILING_HOLD, climber.getY(), 1e-9, "the climber held at C + 66");
                h.assertTrue(climber.getDeltaMovement().y <= -FinaleEdge.EDGE_PUSH + 1e-9, "its climb turned into a push down: " + climber.getDeltaMovement());
                h.assertTrue(flier.hurtMarked, "the push sent to the flier's client (hurtMarked) on the tick of the push");
                double strayedOut = Math.hypot(strayer.getX() - (c.getX() + 0.5), strayer.getZ() - (c.getZ() + 0.5));
                h.assertTrue(strayedOut <= FinaleEdge.EDGE_HOLD + 1e-6, "the run's flier carried past the box held at 42 on his next tick: " + strayedOut);
                DifficultyWiringTests.near(h, strayed.x, strayer.getX(), 1e-9, "the strayer on its own radial line");
            } else if (t == 2) { // the hold's packets, flushed at the end of the tick before
                h.assertTrue(motionRightBehindTheTeleport(racer), "the racer's client sent its speed right behind the hold's teleport");
            } else if (t == 3) { // the lines sent at the end of a tick: counted here
                h.assertTrue(flier.getDeltaMovement().x < -0.5, "the flier pushed back toward C: " + flier.getDeltaMovement());
                DifficultyWiringTests.near(h, along.z, flier.getDeltaMovement().z, 1e-9, "its speed along the edge kept");
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(flier, EDGE_LINE, true), "told once");
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(racer, EDGE_LINE, true), "the racer told");
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(climber, EDGE_LINE, true), "the climber told");
                CoreTests.eq(h, Vec3.ZERO, walker.getDeltaMovement(), "one standing, not flying, is not pushed");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(walker, EDGE_LINE, true), "nor told");
                CoreTests.eq(h, Vec3.ZERO, spectator.getDeltaMovement(), "a spectator is not pushed");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(spectator, EDGE_LINE, true), "nor told, the spectator");
                CoreTests.eq(h, Vec3.ZERO, outside.getDeltaMovement(), "a flier outside the box is not pushed");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(outside, EDGE_LINE, true), "nor told, the flier outside");
            } else if (t == 30) {
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(flier, EDGE_LINE, true), "still once within 40 ticks");
                for (ServerPlayer p : List.of(flier, walker, racer, climber, strayer)) {
                    h.assertTrue(run.isActive(p.getUUID()), p.getGameProfile().getName() + " in the run: inside the box of 46");
                    h.assertFalse(Bosses2Tests.received(p, "zenith.celestialascent.left_arena"), p.getGameProfile().getName() + " not told it left the arena");
                }
                h.assertTrue(flier.position().distanceTo(flown) < 1e-6, "the flier pushed back is where it flew, not sent to the altar: " + flier.position());
                h.assertTrue(racer.position().distanceTo(raced.add(0, 0, 45 - FinaleEdge.EDGE_HOLD)) < 1e-6, "the racer where it was held, not sent to the altar: " + racer.position());
                h.assertTrue(strayer.position().distanceTo(strayed.add(0, 0, FinaleEdge.EDGE_HOLD - 48)) < 1e-6, "the strayer where it was held, not sent to the altar: " + strayer.position());
                h.succeed();
            }
        });
    }

    /**
     * Whether the last teleport the player's client was sent comes with its speed right behind it: the next packet to it a
     * motion packet of its own, carrying the edge's push (at least EDGE_PUSH inward: the held racer is north of C, so +z).
     */
    private static boolean motionRightBehindTheTeleport(ServerPlayer p) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) {
            throw new IllegalStateException(p.getGameProfile().getName() + " has no test connection: its packets are not kept");
        }
        Object after = null;
        boolean teleported = false;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundPlayerPositionPacket) {
                teleported = true;
                after = null;
            } else if (teleported && after == null) {
                after = o;
            }
        }
        return after instanceof ClientboundSetEntityMotionPacket m && m.getId() == p.getId() && m.getZa() >= FinaleEdge.EDGE_PUSH - 1e-3;
    }

    /**
     * The rescue lands a player near where they fell, never in his body: under the dais, where he stands, the nearest safe
     * floor outside his box grown by 1.5, 3 blocks from the fall (nearest by distance, not the first corner of a ring
     * walked). Never on a gate's pillar either: under the east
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
            double off = Math.hypot(p.getX() - k.getX(), p.getZ() - k.getZ());
            h.assertTrue(off <= 3 + 1e-6, "the nearest spot outside it, 3 from where they fell (on the dais beside him), not a farther corner: " + off);
            h.assertTrue(ZenithArena.inside(c, p.position()), "on the arena's floor");
            CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(28, 3), "column (28, 3): the east gate's inner pillar row");
            q.teleportTo(level, c.getX() + 28.5, c.getY() - 14, c.getZ() + 3.5, 0, 0);
            h.assertTrue(FallRescue.tick(q), "rescued under the gate");
            CoreTests.eq(h, (double) c.getY(), q.getY(), "on the floor beside the gate, not on its pillar (C + 6)");
            h.succeed();
        });
    }
}
