package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.finale.FinaleEdge;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.ascendant.finale.GiantMoves;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.Realm;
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

/**
 * The aerial arena (decision E): the box, the soft edge, the rescue near the fall point (the final review's M6), and his
 * reach in it: no flier out of it over his crown or under the islands.
 */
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
     * step, its outward speed turned into the push and sent to its client right behind the teleport (no stall); one over
     * his crown (C + 34) is held at C + 30, under it, and told too: in his ascended form the ceiling's hold is his
     * flight's ceiling + 6 (FinaleEdge.ASCENDED_CEILING_HOLD), where a knight not yet ascended keeps the box's C + 66. A
     * flier of the run that a burst of its move packets carried past the box (48) between two ticks is held at 42 by his
     * next tick, before the run's step at that tick's end. The run's five stay in it: neither the pushed nor the held are
     * dropped from the run or sent to the altar.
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
        Vec3 climbed = new Vec3(c.getX() + 0.5 - 10, c.getY() + FinaleEdge.ASCENDED_CEILING_HOLD + 4, c.getZ() + 0.5); // over his crown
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
                CoreTests.eq(h, 30, FinaleEdge.ASCENDED_CEILING_HOLD, "his ascended form's ceiling: his flight's ceiling (24) + 6");
                CoreTests.eq(h, FinaleEdge.ASCENDED_CEILING_HOLD, k.finale().edge().ceilingHold(), "the ceiling's hold in his ascended form");
                FirstAscendant knight = Ascendant.FIRST_ASCENDANT.get().create(level);
                CoreTests.eq(h, FinaleEdge.CEILING_HOLD, knight.finale().edge().ceilingHold(), "a knight not yet ascended keeps the box's C + 66");
                knight.discard();
                DifficultyWiringTests.near(h, c.getY() + FinaleEdge.ASCENDED_CEILING_HOLD, climber.getY(), 1e-9, "the climber over his crown held at C + 30");
                double crown = FinaleMotion.FLIGHT_CEILING + k.getType().getDimensions().height() * FirstAscendant.GIANT_SCALE;
                h.assertTrue(c.getY() + crown > climber.getY() + climber.getBbHeight(), "held whole under his crown at his flight's ceiling (C + "
                        + crown + "): " + (climber.getY() - c.getY()));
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
     * His reach in the aerial arena (spec §2.4: fliers are hit as well), on a throne, his seams broken, he held at his
     * flight's ceiling (C + 24, his crown at C + 33). A flier over his crown (C + 34), out of reach of every move that
     * strikes up his body, is held at C + 30 under it; a flier 8 under the floor (C.y − 8) in the gap of the seam south of
     * the central island is under the islands, above the rescue's line (C.y − 13). His next two attacks hold a Shadow
     * Echo charge each. The gale, cast at the one over his crown, strikes both, its cone's warning standing over their
     * columns on its hit tick, and so does its shadow 40 ticks later; then the giant grasp's slash, its circle round the
     * central island's floor under him, strikes both, and its shadow. Each is a hit of its column, from the rescue's
     * line up to his crown: the gale's and its shadow's 24, the slash's and its shadow's 26 (shadowed numbers).
     */
    @GameTest(template = CoreTests.FLOOR, batch = EDGE, timeoutTicks = 320)
    public static void noFlierHidesOverHisCrownOrUnderTheIslands(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_EDGE_REACH);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        Vec3 him = at(c, 0, FinaleMotion.FLIGHT_CEILING, 2);
        ServerPlayer high = flier(h, at(c, 0, FinaleEdge.ASCENDED_CEILING_HOLD + 4, 8));
        ServerPlayer low = flier(h, at(c, 0, -8, 10));
        CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(0, 10), "the low flier's column is a seam's");
        AscendantKitTests.target(h, k, high);
        float[] onHigh = TrialArenaMechanicsTests.tracker(h, k, high);
        float[] onLow = TrialArenaMechanicsTests.tracker(h, k, low);
        h.onEachTick(() -> hold(k, him)); // at his flight's ceiling, over the central island
        int start = AscendantKitTests.START;
        // Forced at gale, his attack's tick 0 comes on gale + 1: its hit on gale + 1 + GALE_WINDUP, its shadow 40 later.
        int gale = start, galeHit = gale + 1 + AscendedMoves.GALE_WINDUP, galeShadow = galeHit + VoidRealm.SHADOW_DELAY;
        int grasp = gale + 50, slash = grasp + 1 + GiantMoves.GRASP_WINDUP + GiantMoves.GRASP_PULL, slashShadow = slash + VoidRealm.SHADOW_DELAY;
        h.runAfterDelay(gale, () -> {
            h.assertTrue(level.getBlockState(c.offset(0, -1, 10)).isAir(), "the seam south of the central island broken");
            DifficultyWiringTests.near(h, c.getY() + FinaleEdge.ASCENDED_CEILING_HOLD, high.getY(), 1e-9, "the flier over his crown held at C + 30");
            CoreTests.eq(h, 0, TrialTestKit.receivedCount(low, EDGE_LINE, true), "the flier under the islands not held");
            k.finale().chargeShadows(2);
            AiRuleTests.idle(k);
            hold(k, him);
            k.forceAttack("wing_gale", high);
        });
        h.runAfterDelay(galeHit - 1, () -> {
            AscendantKitTests.standsOnTheHit(h, onTheFloor(c, high), FirstAscendant.GOLD, "the cone under the flier held over his crown");
            AscendantKitTests.standsOnTheHit(h, onTheFloor(c, low), FirstAscendant.GOLD, "the cone over the seam's gap");
        });
        h.runAfterDelay(galeHit + 1, () -> {
            AscendantKitTests.near(h, AscendantDamage.GALE, onHigh[0], "the gale on the flier held under his crown");
            AscendantKitTests.near(h, AscendantDamage.GALE, onLow[0], "the gale on the flier under the islands");
        });
        h.runAfterDelay(galeShadow - 1, () -> {
            AscendantKitTests.standsOnTheHit(h, onTheFloor(c, high), VoidRealm.SHADOW_COLOUR, "the gale's shadow under the flier held over his crown");
            AscendantKitTests.standsOnTheHit(h, onTheFloor(c, low), VoidRealm.SHADOW_COLOUR, "the gale's shadow over the seam's gap");
        });
        h.runAfterDelay(galeShadow + 5, () -> { // a shadow strikes from the server tick's end: read 5 ticks after (ShadowEchoTests)
            AscendantKitTests.near(h, 2 * AscendantDamage.GALE, onHigh[0], "the gale's shadow on the flier held under his crown");
            AscendantKitTests.near(h, 2 * AscendantDamage.GALE, onLow[0], "the gale's shadow on the flier under the islands");
        });
        h.runAfterDelay(grasp, () -> {
            AiRuleTests.idle(k);
            hold(k, him);
            k.forceAttack("void_grasp_giant", high);
        });
        h.runAfterDelay(slash - 1, () -> {
            AscendantKitTests.standsOnTheHit(h, onTheFloor(c, high), Realm.VOID.colour(), "the slash's circle under the flier held over his crown");
            AscendantKitTests.standsOnTheHit(h, onTheFloor(c, low), Realm.VOID.colour(), "the slash's circle over the seam's gap");
        });
        h.runAfterDelay(slash + 2, () -> {
            float sum = 2 * AscendantDamage.GALE + AscendantDamage.GRASP_GIANT_SHADOWED;
            AscendantKitTests.near(h, sum, onHigh[0], "the slash on the flier held under his crown");
            AscendantKitTests.near(h, sum, onLow[0], "the slash on the flier under the islands");
        });
        h.runAfterDelay(slashShadow - 1, () -> {
            AscendantKitTests.standsOnTheHit(h, onTheFloor(c, high), VoidRealm.SHADOW_COLOUR, "the slash's shadow under the flier held over his crown");
            AscendantKitTests.standsOnTheHit(h, onTheFloor(c, low), VoidRealm.SHADOW_COLOUR, "the slash's shadow over the seam's gap");
        });
        h.runAfterDelay(slashShadow + 5, () -> {
            float sum = 2 * AscendantDamage.GALE + 2 * AscendantDamage.GRASP_GIANT_SHADOWED;
            AscendantKitTests.near(h, sum, onHigh[0], "the slash's shadow on the flier held under his crown");
            AscendantKitTests.near(h, sum, onLow[0], "the slash's shadow on the flier under the islands");
            h.assertTrue(high.isAlive() && low.isAlive() && low.getY() >= c.getY() - ZenithArena.RESCUE_BELOW, "both alive, the low one above the rescue's line");
            h.succeed();
        });
    }

    /** A point {@code (dx, dy, dz)} from the throne's C, its floor at dy 0. */
    private static Vec3 at(BlockPos c, double dx, double dy, double dz) {
        return Vec3.atBottomCenterOf(c).add(dx, dy, dz);
    }

    /** The throne's floor (C.y) under a player: where a stage-5 warning over their column is drawn. */
    private static Vec3 onTheFloor(BlockPos c, ServerPlayer p) {
        return new Vec3(p.getX(), c.getY(), p.getZ());
    }

    /**
     * A sturdy player at an absolute point, flying (survival, its abilities' flight on), off the ground: in the throne's
     * ticking chunks from the test's start, so its spawn immunity runs out before his first hit.
     */
    private static ServerPlayer flier(GameTestHelper h, Vec3 abs) {
        ServerPlayer p = AscendantKitTests.victim(h, h.relativeVec(abs));
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.setOnGround(false);
        return p;
    }

    /** Holds him at {@code at}, still (his flight would take him to his hover spot). */
    private static void hold(FirstAscendant k, Vec3 at) {
        k.teleportTo(at.x, at.y, at.z);
        k.setDeltaMovement(Vec3.ZERO);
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
