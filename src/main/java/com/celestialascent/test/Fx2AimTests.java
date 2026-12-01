package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossFx;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.FxClock;
import com.celestialascent.core.FxStore;
import com.celestialascent.titans.Titans;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Re-aiming a running effect (Fx 2.0, added in stage c by the Empire lane): {@code Fx2.Handle#aim} moves a beam's,
 * arc's or jet's ends while it runs, the server keeps the new ends for players who start tracking later and sends them
 * to those tracking now (BossFxPayload AIM), every client eases the drawn ends over a tick ({@code FxStore.Entry#drawn}),
 * and {@code Fx2Hits.beamSweepHits} checks what that ease crossed.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class Fx2AimTests {
    private Fx2AimTests() {}

    private static final String BATCH = "fx2_aim";
    private static final Vec3 O = new Vec3(100.5, 64, 100.5);
    private static final double EPS = 1e-9;

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    private static void near(GameTestHelper h, Vec3 want, Vec3 got, String what) {
        check(h, got.distanceTo(want) < 1e-6, what + ": " + got + " instead of " + want);
    }

    /** An AIM payload carries the effect's id and its new ends, and comes back as it went. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void aimPayloadRoundTrips(GameTestHelper h) {
        BossFxPayload msg = BossFxPayload.aim(77, 5, new Vec3(1.25, 64.5, -3), new Vec3(-30000000, 320, 12.125));
        ByteBuf buf = Unpooled.buffer();
        BossFxPayload.STREAM_CODEC.encode(buf, msg);
        BossFxPayload back = BossFxPayload.STREAM_CODEC.decode(buf);
        CoreTests.eq(h, BossFxPayload.AIM, back.op(), "an aim");
        CoreTests.eq(h, 77, back.entity(), "its boss");
        CoreTests.eq(h, 5, back.id(), "its effect");
        CoreTests.eq(h, msg.spec().from(), back.spec().from(), "its new start");
        CoreTests.eq(h, msg.spec().to(), back.spec().to(), "its new end");
        CoreTests.eq(h, 0, buf.readableBytes(), "nothing left over");
        h.succeed();
    }

    /**
     * A client eases a re-aimed beam's ends from where they were drawn to the new ones over the tick after the next tick
     * boundary; a second re-aim within the tick lets the first ease run on until its own starts (nothing jumps), and the
     * box it never leaves holds both. Its age, life and sizes stay.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void storeEasesAReaimedBeam(GameTestHelper h) {
        FxClock clock = new FxClock();
        FxStore store = new FxStore(clock);
        Spec beam = Fx2.beam(O, O.add(10, 0, 0), 0.3, 100).seed(3);
        store.accept(BossFxPayload.start(9, 1, beam, 0), 0);
        FxStore.Entry e = store.entries().getFirst();
        Vec3 a = O.add(10, 0, 0), b = O.add(0, 0, 10), c = O.add(-10, 0, 0);
        store.accept(BossFxPayload.aim(9, 1, O, b), 5); // re-aimed in clock tick 5: eased over 6 to 7
        near(h, a, e.drawn(5.5).to(), "the old end until the next tick boundary");
        near(h, a, e.drawn(6).to(), "the ease starts at the boundary");
        near(h, a.lerp(b, 0.5), e.drawn(6.5).to(), "half way through the tick");
        near(h, b, e.drawn(7).to(), "the new end a tick later");
        near(h, b, e.spec.to(), "the spec holds the new end");
        CoreTests.eq(h, beam.width(), e.spec.width(), "its size stays");
        CoreTests.eq(h, 0L, e.start, "its start stays");
        check(h, e.bounds.contains(a) && e.bounds.contains(b), "its box holds both ends: " + e.bounds);
        store.accept(BossFxPayload.aim(9, 1, O, c), 6); // the next tick's re-aim (eased over 7 to 8)
        near(h, a.lerp(b, 0.75), e.drawn(6.75).to(), "the first ease runs on until the second starts");
        near(h, b, e.drawn(7).to(), "the second starts where the first ended");
        near(h, b.lerp(c, 0.5), e.drawn(7.5).to(), "and eases to its own end");
        near(h, c, e.drawn(9).to(), "then stays");
        check(h, e.bounds.contains(a.lerp(b, 0.75)) && e.bounds.contains(c), "its box holds what is drawn now and next");
        // a stop still fades it; an aim for an effect the client does not have changes nothing
        store.accept(BossFxPayload.aim(9, 2, O, a), 9);
        CoreTests.eq(h, 1, store.entries().size(), "no effect made by an aim");
        h.succeed();
    }

    /** A volume's {@code to} is its wind, no end: an aim leaves it alone, on the server and on a client. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void aimLeavesAVolumeAlone(GameTestHelper h) {
        FxStore store = new FxStore(new FxClock());
        Spec snow = Fx2.blizzard(O, 6, 4, 100).seed(4);
        store.accept(BossFxPayload.start(9, 1, snow, 0), 0);
        store.accept(BossFxPayload.aim(9, 1, O.add(5, 0, 0), O.add(9, 0, 9)), 2);
        CoreTests.eq(h, snow, store.entries().getFirst().spec, "the volume as it was");
        CelestialBoss boss = boss(h);
        h.runAfterDelay(2, () -> {
            Fx2.Handle v = boss.fx(Fx2.blizzard(boss.position(), 6, 4, 100));
            Spec before = v.spec();
            v.aim(boss.position().add(3, 0, 0), boss.position().add(3, 0, 9));
            CoreTests.eq(h, before, v.spec(), "the server keeps it too");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The server keeps a re-aimed effect's new ends: a player who starts tracking the boss later gets it as aimed now, with
     * its age; a player tracking it now gets the aim; ends that did not move send nothing, and an ended effect is not
     * re-aimed.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 60)
    public static void aimReachesTrackersAndNewcomers(GameTestHelper h) {
        CelestialBoss boss = boss(h);
        ServerPlayer watching = h.makeMockServerPlayerInLevel();
        Fx2.Handle[] beam = {null};
        Vec3[] end = {null};
        h.runAfterDelay(2, () -> {
            boss.startSeenByPlayer(watching);
            Vec3 o = boss.position().add(0, 2, 0);
            beam[0] = boss.fx(Fx2.beam(o, o.add(8, 0, 0), 0.3, 200));
            end[0] = o.add(0, 0, 8);
            int mark = boss.fxAimed().size(), sentMark = boss.fxSent().size();
            beam[0].aim(o, end[0]);
            List<BossFxPayload> got = aimedTo(boss, watching, mark);
            check(h, got.size() == 1 && got.getFirst().op() == BossFxPayload.AIM && got.getFirst().id() == beam[0].id(),
                    "the aim goes to the tracking player: " + got);
            near(h, end[0], got.getFirst().spec().to(), "with the new end");
            near(h, end[0], beam[0].spec().to(), "the handle holds it");
            beam[0].aim(o, end[0]);
            CoreTests.eq(h, 1, aimedTo(boss, watching, mark).size(), "the same ends again send nothing");
            // A beam re-aimed every tick never pushes the starts and stops out of the tests' log: its aims log apart.
            for (int k = 0; k < 300; k++) beam[0].aim(o, o.add(8 * Math.cos(k * 0.05), 0, 8 * Math.sin(k * 0.05)));
            CoreTests.eq(h, sentMark, boss.fxSent().size(), "re-aims are not in the payload log");
            check(h, boss.fxAimed().size() <= 64, "the re-aims' log keeps the last ones: " + boss.fxAimed().size());
            beam[0].aim(o, end[0]);
        });
        h.runAfterDelay(12, () -> {
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            List<BossFxPayload> got = sentTo(boss, late, mark);
            check(h, got.size() == 1 && got.getFirst().op() == BossFxPayload.START, "the newcomer gets the beam: " + got);
            near(h, end[0], got.getFirst().spec().to(), "as it is aimed now");
            CoreTests.eq(h, 10, got.getFirst().elapsed(), "with the ticks it has run");
            beam[0].stop();
            List<BossFx.Sent> before = boss.fxAimed();
            beam[0].aim(beam[0].spec().from(), end[0].add(0, 3, 0));
            check(h, boss.fxAimed().equals(before), "a stopped beam is not re-aimed");
            CoreTests.cleanUp(h, boss, watching);
            h.getLevel().getServer().getPlayerList().remove(late);
            h.succeed();
        });
    }

    /**
     * {@code beamSweepHits} asks the ease a client draws: a beam turning 10 degrees round its start between two ticks hits
     * a box half way between where it was and where it is (which neither end on its own touches), never one past its
     * reach or above it (a jump), and with no move it is {@code beamHits}.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void beamSweepHitsFollowTheEase(GameTestHelper h) {
        Vec3 o = O;
        double reach = 13;
        Spec before = Fx2.beam(o, o.add(reach, 0, 0), 0.3, 60).inner(0.1).seed(5);
        double turn = Math.toRadians(10);
        Spec after = before.ends(o, o.add(reach * Math.cos(turn), 0, reach * Math.sin(turn)));
        double mid = turn / 2, r = 11;
        AABB between = box(o.add(r * Math.cos(mid), -0.7, r * Math.sin(mid)));
        int t = 20;
        check(h, !Fx2Hits.beamHits(before, t - 1, between) && !Fx2Hits.beamHits(after, t, between), "neither end touches the box between");
        check(h, Fx2Hits.beamSweepHits(before, after, t, between), "the sweep crosses it");
        AABB past = box(o.add((reach + 1.2) * Math.cos(mid), -0.7, (reach + 1.2) * Math.sin(mid)));
        check(h, !Fx2Hits.beamSweepHits(before, after, t, past), "nothing past its reach");
        AABB above = box(o.add(r * Math.cos(mid), 0.35, r * Math.sin(mid)));
        check(h, !Fx2Hits.beamSweepHits(before, after, t, above), "nothing whose feet are above it");
        AABB on = box(o.add(6, -0.7, 0));
        CoreTests.eq(h, Fx2Hits.beamHits(before, t, on), Fx2Hits.beamSweepHits(before, before, t, on), "no move: beamHits");
        check(h, Fx2Hits.beamSweepHits(before, before, t, on), "and it hits what it lies on");
        // fast: a quarter turn in a tick still crosses everything on the way, as far as the ease reaches (its end moves on
        // the straight line between the two, so it reaches 13 cos 45 = 9.2 blocks half way round, not 13)
        Spec quarter = before.ends(o, o.add(0, 0, reach));
        for (int d = 0; d <= 90; d += 5) {
            double a = Math.toRadians(d);
            check(h, Fx2Hits.beamSweepHits(before, quarter, t, box(o.add(8.8 * Math.cos(a), -0.7, 8.8 * Math.sin(a)))),
                    "a quarter turn crosses the box at " + d + " degrees");
        }
        check(h, !Fx2Hits.beamSweepHits(before, quarter, t, box(o.add(12 * Math.cos(Math.PI / 4), -0.7, 12 * Math.sin(Math.PI / 4)))),
                "nor past what the ease draws: 12 blocks out half way round");
        h.succeed();
    }

    /** A player-sized box standing with its feet at {@code feet}. */
    private static AABB box(Vec3 feet) {
        return new AABB(feet.x - 0.3, feet.y, feet.z - 0.3, feet.x + 0.3, feet.y + 1.8, feet.z + 0.3);
    }

    /** A frost titan that does nothing (no AI, no intro, its attacks on cooldown), as Fx2Tests' boss. */
    private static CelestialBoss boss(GameTestHelper h) {
        CelestialBoss boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 8));
        boss.skipIntro();
        boss.setNoAi(true);
        for (BossAttack a : boss.moveset()) boss.setCooldown(a, 100_000);
        return boss;
    }

    private static List<BossFxPayload> aimedTo(CelestialBoss boss, ServerPlayer p, int mark) {
        List<BossFx.Sent> all = boss.fxAimed();
        List<BossFxPayload> out = new ArrayList<>();
        for (int i = mark; i < all.size(); i++) if (all.get(i).player().equals(p.getUUID())) out.add(all.get(i).payload());
        return out;
    }

    private static List<BossFxPayload> sentTo(CelestialBoss boss, ServerPlayer p, int mark) {
        List<BossFx.Sent> all = boss.fxSent();
        List<BossFxPayload> out = new ArrayList<>();
        for (int i = mark; i < all.size(); i++) if (all.get(i).player().equals(p.getUUID())) out.add(all.get(i).payload());
        return out;
    }
}
