package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Material;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The Void Sovereign's real effects (Bosses 2.0 stage c, Fx 2.0): its chains and snare are beams of void with a violet arc
 * along them that follow their victims (re-aimed every tick) and its snare strikes as a beam of void; black_hole is a
 * whirlpool of void whose drawn rim is the pull's reach; its shadow steps open rifts at both ends; its cleave is a blade of
 * void sweeping its cone; its meteors fall as balls of void trailing a beam of void and burst under a shell of void over
 * their circles; the throne's trenches are void motes and a ring of void along their edge (no pool); its stage-3 darkness
 * is a volume of void motes with their dark fog; each starts and stops with its attack, the long ones reach a player who
 * comes along later, the stage change has its own burst.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class VoidFxTests {
    private VoidFxTests() {}

    private static final int START = 65;
    private static final BlockPos AT = new BlockPos(8, 1, 12), ON = new BlockPos(8, 2, 12);
    private static final Vec3 MID = new Vec3(8.5, 2, 5.5);

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    private static VoidSovereign setUp(GameTestHelper h, BlockPos at, int phase, ServerPlayer p) {
        VoidSovereign boss = VoidSovereignTests.sovereign(h, at, phase);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
            p.setHealth(p.getMaxHealth());
        });
        AiRuleTests.idle(boss);
        return boss;
    }

    private static void done(GameTestHelper h, CelestialBoss boss, ServerPlayer... players) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
    }

    private static List<Fx2.Handle> running(CelestialBoss boss, Kind kind, Material material) {
        return boss.runningFx().stream().filter(f -> f.spec().kind() == kind && f.spec().material() == material).toList();
    }

    /** Its chains running now: the beams of void ({@link VoidSovereign#CHAIN_GLOW}) and the violet arcs along them. */
    private static List<Fx2.Handle> chainBeams(CelestialBoss boss) {
        return running(boss, Kind.BEAM, Material.VOID).stream().filter(f -> Math.abs(f.spec().width() - VoidSovereign.CHAIN_GLOW) < 1e-4).toList();
    }

    private static List<Fx2.Handle> chainArcs(CelestialBoss boss) {
        return boss.runningFx().stream().filter(f -> f.spec().kind() == Kind.ARC && f.spec().color() == VoidSovereign.VIOLET
                && Math.abs(f.spec().width() - VoidSovereign.CHAIN_ARC) < 1e-4).toList();
    }

    /**
     * void_chains: a chain of void from its chest to each chained creature (a pulsing beam of void and a violet arc
     * crackling along it, so it reads by day and in the dark), following it as it moves (re-aimed every tick), for the
     * whole channel; cut short, they go.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "sovereign_fx_chains")
    public static void chainsAreBeamsOfVoidThatFollow(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        VoidSovereign boss = setUp(h, AT, 1, p);
        BossAttack a = boss.attack("void_chains");
        Vec3[] tip = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 2 + a.impactTick() + 5, () -> {
            List<Fx2.Handle> t = chainBeams(boss), arcs = chainArcs(boss);
            CoreTests.eq(h, 1, t.size(), "a beam of void to the one chained");
            CoreTests.eq(h, 1, arcs.size(), "a violet arc along it");
            check(h, t.getFirst().spec().has(Fx2.PULSE), "pulsing");
            Vec3 mid = p.position().add(0, p.getBbHeight() * 0.55, 0);
            check(h, t.getFirst().spec().to().distanceTo(mid) < 0.4, "to it: " + t.getFirst().spec().to() + " vs " + mid);
            check(h, arcs.getFirst().spec().to().distanceTo(t.getFirst().spec().to()) < 1e-6
                    && arcs.getFirst().spec().from().distanceTo(t.getFirst().spec().from()) < 1e-6, "the arc along the beam");
            check(h, Fx2Hits.life(t.getFirst().spec()) >= a.duration() && Fx2Hits.life(arcs.getFirst().spec()) >= a.duration(), "for the whole channel");
            tip[0] = t.getFirst().spec().to();
            p.teleportTo(p.getX() + 1.5, p.getY(), p.getZ());
        });
        h.runAfterDelay(START + 2 + a.impactTick() + 8, () -> {
            Fx2.Handle t = chainBeams(boss).getFirst(), arc = chainArcs(boss).getFirst();
            check(h, t.spec().to().distanceTo(tip[0]) > 1, "it follows the one chained: " + t.spec().to());
            check(h, arc.spec().to().distanceTo(t.spec().to()) < 1e-6, "its arc with it");
            boss.abortAttack();
            check(h, !t.running() && !arc.running(), "cut short, the chain goes");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * black_hole's vortex is a whirlpool of void as wide as its pull, open by the time it pulls, and its pull reaches as far
     * as its rim is drawn; a sphere of void hangs over its eye while it pulls; a newcomer gets the vortex at its age.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "sovereign_fx_hole")
    public static void blackHolePullsAsFarAsItIsDrawn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        VoidSovereign boss = setUp(h, AT, 0, p);
        Vec3 c = h.absoluteVec(MID);
        ServerPlayer inside = ColossusFxTests.rimPlayer(h, c, VoidSovereign.HOLE_PULL_RADIUS - 0.6),
                outside = ColossusFxTests.rimPlayer(h, c, VoidSovereign.HOLE_PULL_RADIUS + 0.6);
        double[] pulled = ColossusFxTests.rimWatch(h, inside, outside);
        h.onEachTick(() -> p.teleportTo(c.x, c.y, c.z)); // its target stays on the vortex's middle
        BossAttack a = boss.attack("black_hole");
        h.runAfterDelay(START, () -> {
            pulled[0] = pulled[1] = 0;
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + 2 + a.impactTick() + 4, () -> {
            check(h, pulled[0] > 1e-4, "one just inside the drawn rim is pulled: " + pulled[0]);
            CoreTests.eq(h, 0.0, pulled[1], "the pull on one just outside the drawn rim");
        });
        h.runAfterDelay(START + 3, () -> {
            List<Fx2.Handle> w = running(boss, Kind.FUNNEL, Material.VOID).stream().filter(f -> f.spec().has(Fx2.VORTEX)).toList();
            CoreTests.eq(h, 1, w.size(), "a vortex of void from the windup on");
            CoreTests.eq(h, (float) VoidSovereign.HOLE_PULL_RADIUS, w.getFirst().spec().width(), "as wide as the pull");
            CoreTests.eq(h, (float) VoidSovereign.HOLE_CORE, w.getFirst().spec().inner(), "its eye the core");
            check(h, boss.holeRadius() < VoidSovereign.HOLE_PULL_RADIUS, "still opening: " + boss.holeRadius());
        });
        h.runAfterDelay(START + 2 + a.impactTick() + 2, () -> {
            check(h, Math.abs(VoidSovereign.HOLE_PULL_RADIUS - boss.holeRadius()) < 1e-4, "open by the time it pulls: " + boss.holeRadius());
            check(h, running(boss, Kind.DOME, Material.VOID).stream().anyMatch(d -> d.spec().has(Fx2.SPHERE)), "the hole hangs over its eye");
            Fx2.Handle w = running(boss, Kind.FUNNEL, Material.VOID).stream().filter(f -> f.spec().has(Fx2.VORTEX)).findFirst().orElseThrow();
            CoreTests.eq(h, Fx2Hits.funnelRadius(w.spec(), w.age(), 1), boss.holeRadius(), "the pull's reach is the drawn rim");
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            boolean got = false;
            for (int i = mark; i < boss.fxSent().size(); i++) {
                BossFxPayload m = boss.fxSent().get(i).payload();
                if (boss.fxSent().get(i).player().equals(late.getUUID()) && m.op() == BossFxPayload.START && m.id() == w.id()) got = m.elapsed() == w.age();
            }
            check(h, got, "a newcomer gets the vortex at its age");
            h.getLevel().getServer().getPlayerList().remove(late);
            CoreTests.eq(h, 0.0, pulled[1], "the pull on one just outside the drawn rim, all through");
            done(h, boss, p, inside, outside);
            h.succeed();
        });
    }

    /**
     * void_cleave's blade: a beam of void sweeping its cone over {@link VoidSovereign#BLADE_SWEEP} ticks from its impact
     * (re-aimed as it turns), the crescent's sheets of void rising behind it; it goes once it has swept.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_fx_cleave")
    public static void cleaveSweepsABladeOfVoid(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        VoidSovereign boss = setUp(h, AT, 0, p);
        BossAttack a = boss.attack("void_cleave");
        double[] first = {Double.NaN};
        Fx2.Handle[] blade = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.onEachTick(() -> {
            if (blade[0] != null) return;
            List<Fx2.Handle> b = running(boss, Kind.BEAM, Material.VOID).stream()
                    .filter(f -> Math.abs(f.spec().width() - VoidSovereign.BLADE_GLOW) < 1e-4).toList();
            if (b.isEmpty()) return;
            blade[0] = b.getFirst();
            first[0] = Math.toDegrees(Math.atan2(blade[0].spec().to().z - blade[0].spec().from().z, blade[0].spec().to().x - blade[0].spec().from().x));
        });
        h.runAfterDelay(START + 2 + a.impactTick() + VoidSovereign.BLADE_SWEEP - 1, () -> {
            check(h, blade[0] != null, "a blade of void from the impact on");
            Fx2.Spec s = blade[0].spec();
            double now = Math.toDegrees(Math.atan2(s.to().z - s.from().z, s.to().x - s.from().x));
            double turned = Math.abs(((now - first[0]) % 360 + 540) % 360 - 180);
            // first seen already turned toward the target (each aim is sent ahead of the clients' ease), it ends at the far edge
            check(h, turned > VoidSovereign.CLEAVE_HALF_ANGLE * 0.8, "it sweeps across the cone: " + turned + " degrees");
            double toTarget = Math.toDegrees(Math.atan2(p.getZ() - boss.getZ(), p.getX() - boss.getX()));
            double off = Math.abs(((now - toTarget) % 360 + 540) % 360 - 180);
            check(h, Math.abs(off - VoidSovereign.CLEAVE_HALF_ANGLE * 0.9) < 8, "out to the cone's far edge: " + off + " degrees off its aim");
            check(h, running(boss, Kind.WALL, Material.VOID).size() >= 3, "the crescent's sheets of void rising behind it");
        });
        h.runAfterDelay(START + 2 + a.impactTick() + VoidSovereign.BLADE_SWEEP + 2, () -> {
            check(h, !blade[0].running(), "it goes once it has swept");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** shadow_step opens a rift (an upright swirling disc of void) where it sinks and where it will come out, and two as it steps. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_fx_step")
    public static void shadowStepOpensRiftsAtBothEnds(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        VoidSovereign boss = setUp(h, ON, 0, p);
        BossAttack a = boss.attack("shadow_step");
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            from[0] = boss.position();
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + 2, () -> {
            List<Fx2.Handle> r = running(boss, Kind.FUNNEL, Material.VOID).stream().filter(f -> !f.spec().has(Fx2.VORTEX)).toList();
            CoreTests.eq(h, 2, r.size(), "a rift at each end");
            Vec3 spot = boss.stepSpot();
            check(h, r.stream().anyMatch(f -> Math.hypot(f.spec().from().x - from[0].x, f.spec().from().z - from[0].z) < 0.5), "where it sinks");
            check(h, r.stream().anyMatch(f -> Math.hypot(f.spec().from().x - spot.x, f.spec().from().z - spot.z) < 0.5), "where it comes out");
        });
        h.runAfterDelay(START + 2 + VoidSovereign.STEP_AT, () -> {
            check(h, running(boss, Kind.FUNNEL, Material.VOID).stream().filter(f -> !f.spec().has(Fx2.VORTEX)).count() >= 2, "rifts as it steps");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A meteor falls as a ball of void with a beam of void streaking behind it (re-aimed as it falls), reaches the ground on
     * the tick it lands and goes; it bursts where it lands: a shell of void over exactly its circle, shards of crying
     * obsidian, chunks of the ground.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_fx_meteors")
    public static void meteorsBurstOverTheirCircles(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        VoidSovereign boss = setUp(h, AT, 0, p);
        BossAttack a = boss.attack("void_meteors");
        Fx2.Handle[] body = {null};
        double[] high = {0};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 2 + a.impactTick() + 3, () -> {
            List<Fx2.Handle> bodies = running(boss, Kind.DOME, Material.VOID).stream()
                    .filter(d -> d.spec().has(Fx2.SPHERE) && Math.abs(d.spec().width() - VoidSovereign.METEOR_BODY) < 1e-4).toList();
            CoreTests.eq(h, 1, bodies.size(), "the first meteor falls as a ball of void");
            body[0] = bodies.getFirst();
            high[0] = body[0].spec().from().y - p.getY();
            check(h, high[0] > 8, "high above the ground: " + high[0]);
            check(h, running(boss, Kind.BEAM, Material.VOID).stream().anyMatch(b -> Math.abs(b.spec().width() - VoidSovereign.METEOR_TRAIL_GLOW) < 1e-4
                    && b.spec().to().distanceTo(body[0].spec().from().add(0, VoidSovereign.METEOR_BODY, 0)) < 1e-6), "a beam of void streaking behind it");
        });
        double[] last = {Double.NaN};
        h.onEachTick(() -> {
            if (body[0] != null && body[0].running()) last[0] = body[0].spec().from().y - p.getY();
        });
        h.runAfterDelay(START + 2 + a.impactTick() + VoidSovereign.METEOR_FALL + 1, () -> {
            check(h, !body[0].running(), "landed, its ball of void goes");
            check(h, Math.abs(last[0]) < 0.3, "drawn reaching the ground by the tick it lands: " + last[0]);
            check(h, running(boss, Kind.DOME, Material.VOID).stream().anyMatch(d -> Math.abs(d.spec().width() - VoidSovereign.METEOR_RADIUS) < 1e-4
                    && Math.hypot(d.spec().from().x - p.getX(), d.spec().from().z - p.getZ()) < 6), "a shell of void over the first circle");
            check(h, boss.runningFx().stream().anyMatch(f -> f.spec().kind() == Kind.DEBRIS && Fx2Shapes.debrisPiece(f.spec()) == Fx2.Piece.ARMOR),
                    "shards of crying obsidian");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The throne's open trenches are drawn without a pool over them: void motes rising out of them from the innermost open
     * ring out to the edge (their dark fog), and a ring of void along their inner edge ({@link VoidSovereign#RIM_SEGMENTS}
     * beams of void), re-aimed onto the new edge as the next ring crumbles (the same beams, still running).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 420, batch = "sovereign_fx_throne")
    public static void throneTrenchesAreMotesAndARim(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        VoidSovereign boss = setUp(h, AT, 2, p);
        BossAttack a = boss.attack("abyssal_throne");
        List<Fx2.Handle> rim = new java.util.ArrayList<>();
        int[] seen = {0};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.onEachTick(() -> {
            if (!boss.throneRunning() || seen[0] >= 2) return;
            long now = h.getLevel().getGameTime();
            int ring = seen[0];
            if (now != boss.ringCrumbleAt(ring) + 2) return;
            seen[0]++;
            Vec3 mid = Vec3.atBottomCenterOf(boss.throneCentre());
            double inner = VoidSovereign.ringRadii(ring)[0];
            check(h, running(boss, Kind.POOL, Material.VOID).stream().noneMatch(f -> f.spec().width() >= VoidSovereign.THRONE_OUTER - 1e-4),
                    "no pool over the trenches");
            check(h, running(boss, Kind.VOLUME, Material.VOID).stream().anyMatch(f -> Math.abs(f.spec().width() - VoidSovereign.THRONE_OUTER) < 1e-4
                    && Math.abs(f.spec().inner() - inner) < 1e-4), "void motes rising out of the trenches from ring " + ring + " out");
            check(h, running(boss, Kind.VOLUME, Material.NEBULA).stream().anyMatch(f -> Math.abs(f.spec().width() - VoidSovereign.THRONE_OUTER) < 1e-4
                    && Math.abs(f.spec().inner() - inner) < 1e-4 && f.spec().color() == VoidSovereign.VIOLET),
                    "violet star dust rising out of them too (it reads from above) from ring " + ring + " out");
            List<Fx2.Handle> r = running(boss, Kind.BEAM, Material.VOID).stream()
                    .filter(f -> Math.abs(f.spec().width() - VoidSovereign.RIM_GLOW) < 1e-4).toList();
            CoreTests.eq(h, VoidSovereign.RIM_SEGMENTS, r.size(), "a ring of void along their inner edge");
            for (Fx2.Handle f : r) {
                for (Vec3 e : new Vec3[]{f.spec().from(), f.spec().to()}) {
                    check(h, Math.abs(Math.hypot(e.x - mid.x, e.z - mid.z) - inner) < 1e-3, "on the edge (" + inner + "): " + e);
                }
            }
            if (ring == 0) rim.addAll(r);
            else check(h, rim.stream().allMatch(Fx2.Handle::running) && r.containsAll(rim), "the same beams, re-aimed onto the new edge");
            if (seen[0] == 2) {
                done(h, boss, p);
                h.succeed();
            }
        });
    }

    /** Its stage-3 darkness is a volume of void motes round it (their dark fog for whoever stands in it), renewed as it goes. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_fx_dark")
    public static void stageThreeDarknessIsAVolume(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        VoidSovereign boss = setUp(h, AT, 2, p);
        h.runAfterDelay(START + 45, () -> {
            List<Fx2.Handle> v = running(boss, Kind.VOLUME, Material.VOID).stream()
                    .filter(f -> Math.abs(f.spec().width() - VoidSovereign.DARK_RADIUS) < 1e-4).toList();
            check(h, !v.isEmpty(), "a volume of darkness round it");
            check(h, Math.hypot(v.getFirst().spec().from().x - boss.getX(), v.getFirst().spec().from().z - boss.getZ()) < 1.5, "where it stands");
            check(h, v.getFirst().spec().mask() <= Fx2.MAX_DENSITY * 100 && VoidSovereign.DARK_DENSITY <= 2, "its density within the guide's cap");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The stage change has its own burst instead of the framework's ground ring: a low shell of void round its feet. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "sovereign_fx_stage")
    public static void stageChangeHasItsOwnBurst(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        VoidSovereign boss = setUp(h, ON, 0, p);
        boss.setNoAi(true);
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        h.runAfterDelay(START + 3, () -> {
            CoreTests.eq(h, 1, boss.phase(), "stage 2");
            List<Fx2.Handle> domes = running(boss, Kind.DOME, Material.VOID);
            check(h, domes.size() == 1 && domes.getFirst().spec().height() <= 1.3, "one low shell of void at its feet: " + domes);
            check(h, Math.abs(domes.getFirst().spec().from().y - boss.getY()) < 0.6, "on the ground it stands on");
            done(h, boss, p);
            h.succeed();
        });
    }
}
