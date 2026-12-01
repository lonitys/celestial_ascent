package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Material;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.SentinelConstruct;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The Ender Colossus's real effects (Bosses 2.0 stage c, Fx 2.0): its ender beam is a beam of void turning along the
 * ground, and what it hits is what it was drawn crossing; its rifts are upright swirling discs of void (at both ends of a
 * blink, for its guards, rift_storm's tears in the air); gravity_well is a dark funnel of void whose drawn rim is the
 * pull's reach; inversion is void motes drifting up through its circle; sky_inversion's tether and strike are beams of
 * void; each starts and stops with its attack, the long ones reach a player who comes along later, the stage change has
 * its own burst.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ColossusFxTests {
    private ColossusFxTests() {}

    private static final int START = 65;
    private static final BlockPos AT = new BlockPos(8, 1, 11), ON = new BlockPos(8, 2, 11);
    private static final Vec3 MID = new Vec3(8.5, 2, 5.5);

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    private static EnderColossus setUp(GameTestHelper h, BlockPos at, int phase, ServerPlayer p) {
        EnderColossus boss = EnderColossusTests.colossus(h, at, phase);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
            for (BossMinion m : boss.minions()) m.discard();
            for (SentinelConstruct g : h.getLevel().getEntitiesOfClass(SentinelConstruct.class, boss.getBoundingBox().inflate(32),
                    CelestialBoss::minorBoss)) g.discard();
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

    private static List<Fx2.Handle> beams(CelestialBoss boss, double glow) {
        return boss.runningFx().stream().filter(f -> f.spec().kind() == Kind.BEAM && Math.abs(f.spec().width() - glow) < 1e-4).toList();
    }

    /** Its rift sheets running: funnels of void whose axis lies flat (an upright disc). */
    private static List<Fx2.Handle> rifts(CelestialBoss boss) {
        return running(boss, Kind.FUNNEL, Material.VOID).stream().filter(f -> !f.spec().has(Fx2.VORTEX)
                && Math.abs(f.spec().to().y - f.spec().from().y) < 1e-6).toList();
    }

    private static double yaw(Spec s) {
        return Math.toDegrees(Math.atan2(s.to().z - s.from().z, s.to().x - s.from().x));
    }

    // ------------------------------------------------------------------ the ender beam

    /**
     * The ender beam is a beam of void drawn along the ground from its pivot at hip height, turning through its quarter
     * circle a step each tick, and each player is struck on the tick the drawn beam crosses them, never before.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "colossus_fx_beam")
    public static void enderBeamHitsWhatItIsDrawnCrossing(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer side = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 6.5));
        EnderColossus boss = setUp(h, ON, 0, p);
        boss.setNoAi(true);
        BossAttack a = boss.attack("ender_beam");
        Spec[] last = {null};
        List<Double> yaws = new ArrayList<>();
        long[] hitAt = {-1, -1}, crossedAt = {-1, -1};
        ServerPlayer[] players = {p, side};
        h.onEachTick(() -> {
            List<Fx2.Handle> g = beams(boss, EnderColossus.BEAM_GLOW);
            Spec now = g.isEmpty() ? null : g.getFirst().spec();
            for (int n = 0; n < 2; n++) {
                ServerPlayer q = players[n];
                if (now != null && crossedAt[n] < 0
                        && Fx2Hits.beamSweepHits(last[0] != null ? last[0] : now, now, g.getFirst().age(), q.getBoundingBox())) {
                    crossedAt[n] = h.getTick();
                }
                DamageSource src = q.getLastDamageSource();
                if (hitAt[n] < 0 && q.getHealth() < q.getMaxHealth() && src != null && src.getEntity() == boss) hitAt[n] = h.getTick();
                q.setHealth(q.getMaxHealth());
            }
            if (now != null) {
                check(h, now.material() == Material.VOID, "a beam of void");
                CoreTests.eq(h, boss.getY() + EnderColossus.BEAM_HEIGHT, now.from().y, "the beam at hip height");
                if (now != last[0]) yaws.add(yaw(now));
            }
            last[0] = now;
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            double step = EnderColossus.BEAM_ARC / (a.activeTicks() - 1.0);
            check(h, yaws.size() >= a.activeTicks() - 1, "re-aimed every ACTIVE tick: " + yaws.size());
            for (int k = 1; k < Math.min(yaws.size(), a.activeTicks()); k++) {
                double d = ((yaws.get(k) - yaws.get(k - 1)) % 360 + 540) % 360 - 180;
                check(h, Math.abs(Math.abs(d) - step) < 0.05, "a step of " + step + " degrees a tick, not " + d);
            }
            for (int n = 0; n < 2; n++) {
                check(h, crossedAt[n] > 0, "the drawn beam crossed player " + n);
                CoreTests.eq(h, crossedAt[n], hitAt[n], "player " + n + " struck the tick the drawn beam crossed them");
            }
            done(h, boss, p, side);
            h.succeed();
        });
    }

    /**
     * A pillar is no escape from the ender beam (the coordinator's call: leave the wedge or take cover): players standing
     * two and four blocks up in its wedge are struck as the one on the ground is, and its blade shows why: beams of void
     * over the ground beam along its line, the top one {@link EnderColossus#BLADE_HEIGHT} over its ground, swept with it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "colossus_fx_beam_pillar")
    public static void enderBeamHitsAPlayerOnAPillar(GameTestHelper h) {
        for (int y = 2; y <= 3; y++) h.setBlock(new BlockPos(8, y, 5), net.minecraft.world.level.block.Blocks.STONE);
        for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(6, y, 5), net.minecraft.world.level.block.Blocks.STONE);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 4, 5.5));
        ServerPlayer high = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 6, 5.5));
        ServerPlayer low = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 5.5));
        EnderColossus boss = setUp(h, ON, 0, p);
        boss.setNoAi(true);
        float[] dealt = {0, 0, 0};
        boolean[] blade = {false};
        ServerPlayer[] q = {p, high, low};
        h.onEachTick(() -> {
            for (int n = 0; n < 3; n++) {
                DamageSource src = q[n].getLastDamageSource();
                if (q[n].getHealth() < q[n].getMaxHealth() && src != null && src.getEntity() == boss) dealt[n] += q[n].getMaxHealth() - q[n].getHealth();
                q[n].setHealth(q[n].getMaxHealth());
            }
            List<Fx2.Handle> g = beams(boss, EnderColossus.BEAM_GLOW);
            for (Fx2.Handle w : beams(boss, EnderColossus.BLADE_GLOW)) {
                if (g.isEmpty() || w.spec().material() != Material.VOID) continue;
                Spec b = g.getFirst().spec();
                double along = Math.abs(yaw(w.spec()) - yaw(b)) % 360;
                if (Math.min(along, 360 - along) < 1 && Math.abs(w.spec().from().y - boss.getY() - EnderColossus.BLADE_HEIGHT) < 0.01) blade[0] = true;
            }
        });
        BossAttack a = boss.attack("ender_beam");
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            check(h, dealt[0] > 0, "the player two blocks up is struck");
            check(h, dealt[1] > 0, "the player four blocks up is struck");
            check(h, dealt[2] > 0, "the one on the ground is struck");
            check(h, blade[0], "a beam of void along the ground beam's line, " + EnderColossus.BLADE_HEIGHT + " over its ground");
            for (int y = 2; y <= 5; y++) {
                h.setBlock(new BlockPos(8, y, 5), net.minecraft.world.level.block.Blocks.AIR);
                h.setBlock(new BlockPos(6, y, 5), net.minecraft.world.level.block.Blocks.AIR);
            }
            done(h, boss, p, high, low);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ rifts

    /** rift_blink opens a rift (an upright swirling disc of void) where it stands and where it steps out, and two more as it steps. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "colossus_fx_rifts")
    public static void blinkOpensRiftsAtBothEnds(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        EnderColossus boss = setUp(h, ON, 0, p);
        BossAttack a = boss.attack("rift_blink");
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            from[0] = boss.position();
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + 2, () -> {
            List<Fx2.Handle> r = rifts(boss);
            CoreTests.eq(h, 2, r.size(), "a rift at each end");
            Vec3 spot = boss.riftSpot();
            check(h, r.stream().anyMatch(f -> Math.hypot(f.spec().from().x - from[0].x, f.spec().from().z - from[0].z) < 0.5), "one where it stands");
            check(h, r.stream().anyMatch(f -> Math.hypot(f.spec().from().x - spot.x, f.spec().from().z - spot.z) < 0.5), "one where it steps out");
            check(h, r.stream().allMatch(f -> f.spec().width() >= EnderColossus.RIFT_SHEET), "wide enough for its body");
        });
        h.runAfterDelay(START + 2 + EnderColossus.BLINK_AT, () -> {
            check(h, rifts(boss).size() >= 2, "rifts as it steps through: " + rifts(boss).size());
            done(h, boss, p);
            h.succeed();
        });
    }

    /** rift_storm's four rifts are swirling discs of void hanging where they fire, for as long as they fire. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "colossus_fx_storm")
    public static void riftStormHangsDiscsOfVoid(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        EnderColossus boss = setUp(h, AT, 2, p);
        BossAttack a = boss.attack("rift_storm");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 2 + a.impactTick() + 5, () -> {
            List<Vec3> spots = boss.riftSpots();
            CoreTests.eq(h, EnderColossus.RIFTS, spots.size(), "rifts open");
            List<Fx2.Handle> r = rifts(boss);
            for (Vec3 at : spots) {
                check(h, r.stream().anyMatch(f -> f.spec().from().add(f.spec().to()).scale(0.5).distanceTo(at) < 0.01),
                        "a disc of void at the rift " + at);
            }
            check(h, r.stream().allMatch(f -> Fx2Hits.life(f.spec()) >= EnderColossus.RIFT_TICKS - 10), "as long as they fire");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ gravity well and inversion

    /**
     * gravity_well's dark funnel is a whirlpool of void as wide as its pull, drawn open from its first tick, and the pull
     * reaches as far as its rim is drawn: one just inside the rim is pulled from the first pull tick, one just outside it
     * never. A newcomer gets it at its age.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "colossus_fx_well")
    public static void wellPullsAsFarAsItsFunnelIsDrawn(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        EnderColossus boss = setUp(h, AT, 2, p);
        Vec3 c = h.absoluteVec(Vec3.atBottomCenterOf(AT));
        ServerPlayer inside = rimPlayer(h, c, EnderColossus.WELL_PULL - 0.5), outside = rimPlayer(h, c, EnderColossus.WELL_PULL + 0.6);
        double[] pulled = rimWatch(h, inside, outside);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        BossAttack a = boss.attack("gravity_well");
        h.runAfterDelay(START, () -> {
            pulled[0] = pulled[1] = 0;
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + 3, () -> {
            List<Fx2.Handle> w = running(boss, Kind.FUNNEL, Material.VOID).stream().filter(f -> f.spec().has(Fx2.VORTEX)).toList();
            CoreTests.eq(h, 1, w.size(), "a dark funnel from the windup on");
            CoreTests.eq(h, (float) EnderColossus.WELL_PULL, w.getFirst().spec().width(), "as wide as the pull");
            check(h, Math.abs(boss.wellRadius() - EnderColossus.WELL_PULL) < 1e-6, "drawn open from its first tick: " + boss.wellRadius());
            CoreTests.eq(h, Fx2Hits.funnelRadius(w.getFirst().spec(), w.getFirst().age(), 1), boss.wellRadius(), "the pull's reach is the drawn rim");
            check(h, pulled[0] > 1e-4, "one just inside the drawn rim is pulled from the first pull ticks: " + pulled[0]);
        });
        h.runAfterDelay(START + 20, () -> {
            check(h, Math.abs(boss.wellRadius() - EnderColossus.WELL_PULL) < 1e-6, "the whole pull: " + boss.wellRadius());
            CoreTests.eq(h, 0.0, pulled[1], "the pull on one just outside the drawn rim");
            Fx2.Handle w = running(boss, Kind.FUNNEL, Material.VOID).stream().filter(f -> f.spec().has(Fx2.VORTEX)).findFirst().orElseThrow();
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            boolean got = false;
            for (int i = mark; i < boss.fxSent().size(); i++) {
                BossFxPayload m = boss.fxSent().get(i).payload();
                if (boss.fxSent().get(i).player().equals(late.getUUID()) && m.op() == BossFxPayload.START && m.id() == w.id()) got = m.elapsed() == w.age();
            }
            check(h, got, "a newcomer gets the funnel at its age");
            h.getLevel().getServer().getPlayerList().remove(late);
            done(h, boss, p, inside, outside);
            h.succeed();
        });
    }

    /**
     * A survival player held {@code r} blocks east of {@code c} (absolute), in the air past the floor if need be (no
     * gravity): what a pull does to it shows in its velocity, which {@link #rimWatch} reads and clears each tick.
     */
    static ServerPlayer rimPlayer(GameTestHelper h, Vec3 c, double r) {
        Vec3 at = new Vec3(c.x + r, c.y, c.z);
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, h.relativeVec(at));
        q.setNoGravity(true);
        h.onEachTick(() -> {
            q.teleportTo(at.x, at.y, at.z);
            q.setHealth(q.getMaxHealth());
        });
        return q;
    }

    /** The most horizontal velocity each of {@code players} got in a tick (a pull), cleared each tick: its array. */
    static double[] rimWatch(GameTestHelper h, ServerPlayer... players) {
        double[] most = new double[players.length];
        h.onEachTick(() -> {
            for (int n = 0; n < players.length; n++) {
                most[n] = Math.max(most[n], players[n].getDeltaMovement().horizontalDistance());
                players[n].setDeltaMovement(Vec3.ZERO);
            }
        });
        return most;
    }

    /** inversion fills its circle with star dust drifting up from the windup on (it reads by day); cut short, it goes. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "colossus_fx_inversion")
    public static void inversionIsRisingStarDust(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        EnderColossus boss = setUp(h, AT, 1, p);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        BossAttack a = boss.attack("inversion");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 3, () -> {
            List<Fx2.Handle> v = running(boss, Kind.VOLUME, Material.NEBULA).stream()
                    .filter(f -> Math.abs(f.spec().width() - EnderColossus.INVERSION_RADIUS) < 1e-4).toList();
            CoreTests.eq(h, 1, v.size(), "star dust over its circle");
            check(h, Fx2Shapes.volumeWind(v.getFirst().spec()).y > 0, "drifting up");
            check(h, Fx2Hits.life(v.getFirst().spec()) >= a.impactTick() + EnderColossus.INVERSION_HOLD, "until the slam");
            boss.abortAttack();
            check(h, !v.getFirst().running(), "cut short, they go");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ sky inversion, stage change

    /**
     * sky_inversion: a thin tether of void follows the flier through the windup, then the strike, a beam of void at its full
     * reach at once, on the flier (its hit is the beam as drawn).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "colossus_fx_sky", skyAccess = true)
    public static void skyInversionIsATetherOfVoid(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 8, 4.5));
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        EnderColossus boss = setUp(h, AT, 0, p);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        BossAttack a = boss.attack("sky_inversion");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 3, () -> {
            List<Fx2.Handle> t = beams(boss, EnderColossus.TETHER_GLOW);
            CoreTests.eq(h, 1, t.size(), "a thin tether");
            check(h, t.getFirst().spec().material() == Material.VOID, "of void");
            check(h, t.getFirst().spec().to().distanceTo(p.position().add(0, p.getBbHeight() * 0.6, 0)) < 0.6, "on the flier");
        });
        h.runAfterDelay(START + 2 + a.impactTick(), () -> {
            List<Fx2.Handle> s = beams(boss, EnderColossus.SKY_GLOW);
            CoreTests.eq(h, 1, s.size(), "the strike");
            check(h, Fx2Hits.beamReach(s.getFirst().spec(), s.getFirst().age()) >= 1, "at its full reach at once");
            check(h, Fx2Hits.beamHits(s.getFirst().spec(), s.getFirst().age(), p.getBoundingBox()), "on the flier");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The stage change has its own burst instead of the framework's ground ring: a low shell of void round its feet (never
     * over its body: it stands above the title card), end stone breaking up, void motes rising.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "colossus_fx_stage")
    public static void stageChangeHasItsOwnBurst(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        EnderColossus boss = setUp(h, ON, 0, p);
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
            check(h, boss.runningFx().stream().anyMatch(f -> f.spec().kind() == Kind.DEBRIS
                    && Fx2Shapes.debrisPiece(f.spec()) == Fx2.Piece.END_STONE), "end stone breaking up");
            check(h, running(boss, Kind.VOLUME, Material.VOID).stream().anyMatch(f -> f.spec().width() > boss.getBbWidth()), "void motes rising round it");
            done(h, boss, p);
            h.succeed();
        });
    }
}
