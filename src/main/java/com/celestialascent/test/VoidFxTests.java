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
 * The Void Sovereign's real effects (Bosses 2.0 stage c, Fx 2.0): its chains and snare are tendrils of void that follow
 * their victims (re-aimed every tick) and its snare strikes as a beam of void; black_hole is a whirlpool of void whose drawn
 * rim is the pull's reach; its shadow steps open rifts at both ends; its meteors burst under a shell of void over their
 * circles; its stage-3 darkness is a volume of void motes with their dark fog; each starts and stops with its attack, the
 * long ones reach a player who comes along later, the stage change has its own burst.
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

    /**
     * void_chains: a tendril of void from its chest to each chained creature, following it as it moves (re-aimed every
     * tick), for the whole channel; cut short, they go.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "sovereign_fx_chains")
    public static void chainsAreTendrilsThatFollow(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        VoidSovereign boss = setUp(h, AT, 1, p);
        BossAttack a = boss.attack("void_chains");
        Vec3[] tip = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 2 + a.impactTick() + 5, () -> {
            List<Fx2.Handle> t = running(boss, Kind.TUBE, Material.VOID);
            CoreTests.eq(h, 1, t.size(), "a tendril of void to the one chained");
            Vec3 mid = p.position().add(0, p.getBbHeight() * 0.55, 0);
            check(h, t.getFirst().spec().to().distanceTo(mid) < 0.4, "to it: " + t.getFirst().spec().to() + " vs " + mid);
            check(h, Fx2Hits.life(t.getFirst().spec()) >= a.duration(), "for the whole channel");
            tip[0] = t.getFirst().spec().to();
            p.teleportTo(p.getX() + 1.5, p.getY(), p.getZ());
        });
        h.runAfterDelay(START + 2 + a.impactTick() + 8, () -> {
            Fx2.Handle t = running(boss, Kind.TUBE, Material.VOID).getFirst();
            check(h, t.spec().to().distanceTo(tip[0]) > 1, "it follows the one chained: " + t.spec().to());
            boss.abortAttack();
            check(h, !t.running(), "cut short, the chain goes");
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
        BossAttack a = boss.attack("black_hole");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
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

    /** A meteor bursts where it lands: a shell of void over exactly its circle, shards of crying obsidian, chunks of the ground. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sovereign_fx_meteors")
    public static void meteorsBurstOverTheirCircles(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        VoidSovereign boss = setUp(h, AT, 0, p);
        BossAttack a = boss.attack("void_meteors");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 2 + a.impactTick() + VoidSovereign.METEOR_FALL + 1, () -> {
            check(h, running(boss, Kind.DOME, Material.VOID).stream().anyMatch(d -> Math.abs(d.spec().width() - VoidSovereign.METEOR_RADIUS) < 1e-4
                    && Math.hypot(d.spec().from().x - p.getX(), d.spec().from().z - p.getZ()) < 6), "a shell of void over the first circle");
            check(h, boss.runningFx().stream().anyMatch(f -> f.spec().kind() == Kind.DEBRIS && Fx2Shapes.debrisPiece(f.spec()) == Fx2.Piece.ARMOR),
                    "shards of crying obsidian");
            done(h, boss, p);
            h.succeed();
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
