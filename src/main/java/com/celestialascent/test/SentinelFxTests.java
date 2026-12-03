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
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.empire.ShieldDrone;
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
 * The Sentinel Construct's real effects (Bosses 2.0 stage c, Fx 2.0): its lasers are beams of violet light that follow
 * their aim (re-aimed every tick) and stand at full reach the tick they fire; the low beam of the sweep and the overload
 * is a beam along the ground turning round it, and what it hits is what it was drawn crossing; mortar shells fly as balls
 * of light trailing a dark violet beam and burst as debris under a shell of light over their circles; the charge trails a
 * streak of light and scrapes the ground; the drones' tethers are arcs that follow them; each effect starts and
 * stops with its attack (a cut attack's go at once), the long ones reach a player who comes along later, the stage change
 * has its own burst and the death leaves nothing behind.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SentinelFxTests {
    private SentinelFxTests() {}

    private static final int START = 65;
    /** In the floor (it cannot walk there), and on it (the low beams' tests: their pivot must clear the floor). */
    private static final BlockPos AT = new BlockPos(8, 1, 11), ON = new BlockPos(8, 2, 11);
    private static final Vec3 MID = new Vec3(8.5, 2, 6.5);

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    private static SentinelConstruct setUp(GameTestHelper h, BlockPos at, int phase, ServerPlayer p) {
        SentinelConstruct boss = SentinelConstructTests.construct(h, at, phase);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
        AiRuleTests.idle(boss);
        return boss;
    }

    private static void done(GameTestHelper h, CelestialBoss boss, ServerPlayer... players) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
    }

    /** Its beams running now of glow radius {@code glow}. */
    private static List<Fx2.Handle> beams(CelestialBoss boss, double glow) {
        return boss.runningFx().stream().filter(f -> f.spec().kind() == Kind.BEAM && Math.abs(f.spec().width() - glow) < 1e-4).toList();
    }

    /**
     * The stomp is a blast ({@code EmpireFx.blast}): a tall shell of its violet light over the circle (no rim, no flat
     * lens) and a ring racing out at its foot (a spreading ring pool, {@code EmpireFx.FOOT_BAND} wide, out to the circle's
     * edge in about half the shell's life), both started on the impact.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sentinel_fx_blast")
    public static void stompIsABlastWithAFootRing(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 11.5));
        SentinelConstruct boss = setUp(h, AT, 0, p);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        com.celestialascent.boss.BossAttack a = boss.attack("stomp");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 1 + a.impactTick() + 1, () -> {
            List<Fx2.Handle> shells = running(boss, Kind.DOME, Material.LIGHT);
            check(h, shells.stream().anyMatch(d -> Math.abs(d.spec().width() - 4.5) < 1e-4 && d.spec().height() >= SentinelConstruct.STOMP_SHELL - 1e-4
                    && !d.spec().has(Fx2.RIM)), "a tall shell of light over the circle, no rim: " + shells);
            List<Fx2.Handle> rings = running(boss, Kind.POOL, Material.LIGHT).stream().filter(r -> r.spec().has(Fx2.SPREAD)).toList();
            check(h, rings.size() == 1, "one ring racing out at its foot: " + rings);
            Fx2.Spec ring = rings.getFirst().spec();
            check(h, Math.abs(ring.width() - 4.8) < 1e-4 && Math.abs(ring.width() - ring.inner() - com.celestialascent.empire.EmpireFx.FOOT_BAND) < 1e-4,
                    "out to the circle's edge, its band " + com.celestialascent.empire.EmpireFx.FOOT_BAND + ": " + ring.width() + " / " + ring.inner());
            check(h, ring.ticks() <= 11, "it reaches the edge within the shell's life: " + ring.ticks());
            done(h, boss, p);
            h.succeed();
        });
    }

    private static List<Fx2.Handle> running(CelestialBoss boss, Kind kind, Material material) {
        return boss.runningFx().stream().filter(f -> f.spec().kind() == kind && f.spec().material() == material).toList();
    }

    /** The flat angle (degrees) of a beam's direction. */
    private static double yaw(Spec s) {
        return Math.toDegrees(Math.atan2(s.to().z - s.from().z, s.to().x - s.from().x));
    }

    // ------------------------------------------------------------------ the laser

    /**
     * The laser: a thin sight line from its eye through the windup, a wider flare swelling along it over the last
     * {@link SentinelConstruct#SIGHT_FLARE} windup ticks, then the firing beam, at its full reach the tick it fires (its
     * first hit is the beam as drawn) and re-aimed after its target as it moves; cut short, every beam goes at once.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sentinel_fx_laser")
    public static void laserBeamsFollowTheirAim(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = setUp(h, AT, 0, p);
        BossAttack a = boss.attack("laser");
        int impact = START + 1 + a.impactTick();
        Vec3[] end = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 3, () -> CoreTests.eq(h, 1, beams(boss, SentinelConstruct.SIGHT_GLOW).size(), "a thin sight line from the windup on"));
        h.runAfterDelay(impact - 2, () -> CoreTests.eq(h, 1, beams(boss, SentinelConstruct.FLARE_GLOW).size(), "the flare swells over the last windup ticks"));
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> fire = beams(boss, SentinelConstruct.LASER_GLOW);
            CoreTests.eq(h, 1, fire.size(), "the firing beam from the impact on");
            Fx2.Handle f = fire.getFirst();
            check(h, f.age() <= SentinelConstruct.INSTANT + 2, "fired on the impact tick: " + f.age());
            CoreTests.eq(h, 1.0, Fx2Hits.beamReach(f.spec(), f.age()), "at its full reach at once");
            CoreTests.eq(h, 1.0, Fx2Hits.beamScale(f.spec(), f.age()), "and its full width");
            check(h, f.spec().has(Fx2.PULSE) && f.spec().color() == SentinelConstruct.VIOLET, "a pulsing violet laser");
            check(h, Fx2Hits.beamHits(f.spec(), f.age(), p.getBoundingBox()), "on the player it aims at");
            end[0] = f.spec().to();
            p.teleportTo(p.getX() + 2.5, p.getY(), p.getZ()); // the player steps aside: the beam follows, lagging
        });
        h.runAfterDelay(impact + 7, () -> {
            Fx2.Handle f = beams(boss, SentinelConstruct.LASER_GLOW).getFirst();
            check(h, f.spec().to().distanceTo(end[0]) > 0.5, "re-aimed after the player: " + f.spec().to() + " from " + end[0]);
            boss.abortAttack();
            check(h, boss.runningFx().stream().noneMatch(x -> x.spec().kind() == Kind.BEAM), "the cut laser's beams stopped");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The laser and the tracking laser die down as their windows end (stopped, fading on the clients), never left standing
     * frozen and unaimed through the recovery.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sentinel_fx_laser_end")
    public static void lasersDieDownAsTheirWindowsEnd(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = setUp(h, AT, 0, p);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        BossAttack a = boss.attack("laser");
        Fx2.Handle[] fire = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.onEachTick(() -> {
            if (fire[0] == null && !beams(boss, SentinelConstruct.LASER_GLOW).isEmpty()) fire[0] = beams(boss, SentinelConstruct.LASER_GLOW).getFirst();
        });
        h.runAfterDelay(START + 1 + a.impactTick() + a.activeTicks() - 2, () -> check(h, fire[0] != null && fire[0].running(), "firing through its window"));
        h.runAfterDelay(START + 2 + a.impactTick() + a.activeTicks(), () -> {
            check(h, !fire[0].running(), "its window over, it died down");
            check(h, boss.currentAttack() == a, "while the laser's recovery goes on");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the low beams

    /**
     * sweep_laser's low beam is drawn along the ground from its pivot, at the beam's height, turning through its half
     * circle a step each tick ({@code SWEEP_ARC} over {@code SWEEP_ACTIVE - 1} ticks), and its hit is what it was drawn
     * crossing: each player is struck on the tick the drawn beam crosses them ({@code Fx2Hits.beamSweepHits} between its
     * spec the tick before and now), never before.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sentinel_fx_sweep")
    public static void sweepHitsWhatItIsDrawnCrossing(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        ServerPlayer side = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 9.5));
        SentinelConstruct boss = setUp(h, ON, 0, p);
        boss.setNoAi(true);
        BossAttack a = boss.attack("sweep_laser");
        Spec[] last = {null};
        List<Double> yaws = new ArrayList<>();
        long[] hitAt = {-1, -1}, crossedAt = {-1, -1};
        ServerPlayer[] players = {p, side};
        h.onEachTick(() -> {
            List<Fx2.Handle> g = beams(boss, SentinelConstruct.LOW_GLOW);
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
            if (now != null && now != last[0]) yaws.add(yaw(now));
            if (now != null && g.getFirst().running()) {
                // the hit reads the spec as it was sent and aimed (the handle's, its seed filled in), never a local copy
                check(h, boss.lowHitSpec() == now, "the hits read the drawn spec: " + boss.lowHitSpec() + " vs " + now);
                check(h, now.seed() != 0, "a sent spec has its seed");
                CoreTests.eq(h, boss.getY() + SentinelConstruct.BEAM_HEIGHT, now.from().y, "the beam at its height");
                check(h, Math.hypot(now.from().x - boss.getX(), now.from().z - boss.getZ()) < 1e-6, "from its pivot");
            }
            last[0] = now;
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            double step = SentinelConstruct.SWEEP_ARC / (a.activeTicks() - 1.0);
            check(h, yaws.size() >= a.activeTicks() - 1, "re-aimed every ACTIVE tick: " + yaws.size());
            for (int k = 1; k < Math.min(yaws.size(), a.activeTicks()); k++) {
                double d = ((yaws.get(k) - yaws.get(k - 1)) % 360 + 540) % 360 - 180;
                check(h, Math.abs(Math.abs(d) - step) < 0.05, "a step of " + step + " degrees a tick, not " + d + " (tick " + k + ")");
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
     * The overload's low beam turns once all the way round, a step every tick; cut short (a stagger) its beams stop at
     * once; one that runs its turn dies down on its last ACTIVE tick and hits nothing after. Its beam lives longer than a
     * late joiner's threshold: a player who starts tracking mid-turn gets it as aimed now.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "sentinel_fx_overload")
    public static void overloadTurnsFullCircle(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = setUp(h, ON, 2, p);
        boss.setNoAi(true);
        BossAttack a = boss.attack("overload");
        List<Double> yaws = new ArrayList<>();
        Spec[] last = {null};
        Fx2.Handle[] held = {null};
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            if (held[0] == null) {
                List<Fx2.Handle> g = beams(boss, SentinelConstruct.LOW_GLOW);
                if (!g.isEmpty()) held[0] = g.getFirst();
            }
            Spec now = held[0] == null ? null : held[0].spec(); // as last aimed (its last aim comes as it is stopped)
            if (now != null && now != last[0]) yaws.add(yaw(now));
            last[0] = now;
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        int mid = START + 1 + a.impactTick() + 30;
        h.runAfterDelay(mid, () -> {
            Fx2.Handle g = beams(boss, SentinelConstruct.LOW_GLOW).getFirst();
            check(h, Fx2Hits.life(g.spec()) > com.celestialascent.boss.BossFx.LONG, "a long effect: sent again to newcomers");
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            boolean got = false;
            for (int i = mark; i < boss.fxSent().size(); i++) {
                BossFxPayload m = boss.fxSent().get(i).payload();
                if (boss.fxSent().get(i).player().equals(late.getUUID()) && m.op() == BossFxPayload.START && m.id() == g.id()) {
                    got = m.spec().to().distanceTo(g.spec().to()) < 1e-6 && m.elapsed() == g.age();
                }
            }
            check(h, got, "the newcomer gets the low beam as it is aimed now, at its age");
            h.getLevel().getServer().getPlayerList().remove(late);
        });
        h.runAfterDelay(START + a.duration() + 3, () -> {
            double turned = 0;
            for (int k = 1; k < yaws.size(); k++) turned += Math.abs(((yaws.get(k) - yaws.get(k - 1)) % 360 + 540) % 360 - 180);
            check(h, Math.abs(turned - 360.0 * (a.activeTicks() - 1) / a.activeTicks()) < 1, "all the way round: " + turned + " degrees");
            CoreTests.eq(h, 0, beams(boss, SentinelConstruct.LOW_GLOW).stream().filter(Fx2.Handle::running).toList().size(),
                    "the beam died down with its turn");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** A sweep cut short by a stagger stops both its beams at once. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sentinel_fx_cut")
    public static void cutSweepStopsItsBeams(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = setUp(h, ON, 0, p);
        BossAttack a = boss.attack("sweep_laser");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        List<Fx2.Handle> fx = new ArrayList<>();
        h.runAfterDelay(START + 1 + a.impactTick() + 5, () -> {
            fx.addAll(beams(boss, SentinelConstruct.LOW_GLOW));
            fx.addAll(beams(boss, SentinelConstruct.LOW_GLOW * 0.8));
            CoreTests.eq(h, 2, fx.size(), "the ground beam and the drop from its eye");
            ServerPlayer hitter = h.makeMockServerPlayerInLevel(); // poise broken: it staggers on its next AI tick
            boss.invulnerableTime = 0;
            boss.hurt(boss.damageSources().indirectMagic(hitter, hitter), (float) (0.07 * boss.effectiveMaxHealth()));
            boss.addPoise(CelestialBoss.POISE_SHARE);
            h.getLevel().getServer().getPlayerList().remove(hitter);
        });
        h.runAfterDelay(START + 1 + a.impactTick() + 9, () -> {
            check(h, boss.isStaggered(), "staggered");
            check(h, fx.stream().noneMatch(Fx2.Handle::running), "the staggered sweep stopped its beams");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the mortar, the shield, the pylons

    /**
     * A mortar shell bursts where it lands: a shell of violet light over exactly its circle (its radius, on its spot: the
     * first one right on the player), chunks of the ground and shards of the shell.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sentinel_fx_mortar")
    public static void shellsBurstOverTheirCircles(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        SentinelConstruct boss = setUp(h, AT, 0, p);
        BossAttack a = boss.attack("mortar_salvo");
        Vec3[] spot = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 1 + a.impactTick(), () -> spot[0] = p.position());
        h.runAfterDelay(START + 1 + a.impactTick() + SentinelConstruct.SHELL_FLIGHT + 1, () -> {
            List<Fx2.Handle> domes = running(boss, Kind.DOME, Material.LIGHT);
            check(h, domes.stream().anyMatch(d -> Math.abs(d.spec().width() - SentinelConstruct.SHELL_RADIUS) < 1e-4
                    && Math.hypot(d.spec().from().x - spot[0].x, d.spec().from().z - spot[0].z) < 0.3), "a shell of light over the first circle: " + domes);
            check(h, boss.runningFx().stream().anyMatch(f -> f.spec().kind() == Kind.DEBRIS && Fx2Shapes.debrisPiece(f.spec()) == Fx2.Piece.ROCK),
                    "chunks of the ground");
            check(h, boss.runningFx().stream().anyMatch(f -> f.spec().kind() == Kind.DEBRIS && Fx2Shapes.debrisPiece(f.spec()) == Fx2.Piece.ARMOR),
                    "shards of the shell");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * A mortar shell flies as a ball of its violet light trailing a dark violet beam, on an arc out of its back
     * ({@link SentinelConstruct#shellPath}), re-aimed every tick: drawn reaching its spot by the tick it lands (the first
     * one right on the player), then gone.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sentinel_fx_shells")
    public static void shellsFlyAsBallsOfLight(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        SentinelConstruct boss = setUp(h, AT, 0, p);
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        BossAttack a = boss.attack("mortar_salvo");
        Fx2.Handle[] body = {null};
        double[] last = {Double.NaN, Double.NaN}, top = {0};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.onEachTick(() -> {
            if (body[0] == null) {
                List<Fx2.Handle> b = running(boss, Kind.DOME, Material.LIGHT).stream()
                        .filter(d -> d.spec().has(Fx2.SPHERE) && Math.abs(d.spec().width() - SentinelConstruct.SHELL_BODY) < 1e-4).toList();
                if (!b.isEmpty()) body[0] = b.getFirst();
            }
            if (body[0] != null && body[0].running()) {
                Vec3 c = body[0].spec().from().add(0, SentinelConstruct.SHELL_BODY, 0); // the ball's middle
                last[0] = c.y - p.getY();
                last[1] = Math.hypot(c.x - p.getX(), c.z - p.getZ());
                top[0] = Math.max(top[0], last[0]);
            }
        });
        h.runAfterDelay(START + 1 + a.impactTick() + 4, () -> {
            check(h, body[0] != null && body[0].spec().color() == SentinelConstruct.VIOLET, "a ball of its violet light in flight");
            Vec3 c = body[0].spec().from().add(0, SentinelConstruct.SHELL_BODY, 0);
            check(h, boss.runningFx().stream().anyMatch(f -> f.spec().kind() == Kind.BEAM && f.spec().color() == SentinelConstruct.SHELL_TRAIL
                    && f.spec().to().distanceTo(c) < 1e-6), "a dark violet trail behind it");
        });
        h.runAfterDelay(START + 2 + a.impactTick() + SentinelConstruct.SHELL_FLIGHT + 1, () -> {
            check(h, top[0] > 6, "on an arc high over the ground: " + top[0]);
            check(h, !body[0].running(), "landed, it goes");
            check(h, Math.abs(last[0]) < 0.05 && last[1] < 0.3, "drawn reaching its spot by the tick it lands: " + last[0] + " up, " + last[1] + " off");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The charge trails a streak of its violet light at chest height from where the ram began (re-aimed as it rams),
     * scrapes the ground (chunks of it kicked out), and the streak dies down as the ram ends.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sentinel_fx_charge")
    public static void chargeTrailsAStreak(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 0.5));
        SentinelConstruct boss = setUp(h, ON, 1, p);
        boss.setNoAi(true); // it waits where it stands (on the floor: it walks), then rams the whole way
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        BossAttack a = boss.attack("charge");
        Fx2.Handle[] streak = {null};
        double[] length = {0};
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(a, p);
        });
        h.onEachTick(() -> {
            List<Fx2.Handle> s = beams(boss, SentinelConstruct.STREAK_GLOW);
            if (streak[0] == null && !s.isEmpty()) {
                streak[0] = s.getFirst();
                from[0] = boss.position();
            }
            if (streak[0] != null && streak[0].running()) {
                Spec sp = streak[0].spec();
                length[0] = Math.max(length[0], sp.from().distanceTo(sp.to()));
            }
        });
        h.runAfterDelay(START + 1 + a.impactTick() + 6, () -> {
            check(h, streak[0] != null && streak[0].spec().color() == SentinelConstruct.VIOLET, "a streak of violet light from the ram on");
            Vec3 chest = boss.position().add(0, SentinelConstruct.STREAK_HEIGHT * boss.stageSize(), 0);
            check(h, streak[0].spec().to().distanceTo(chest) < SentinelConstruct.CHARGE_STEP + 0.1, "ending at its chest as it rams: "
                    + streak[0].spec().to() + " vs " + chest);
            check(h, boss.runningFx().stream().anyMatch(f -> f.spec().kind() == Kind.DEBRIS && Fx2Shapes.debrisPiece(f.spec()) == Fx2.Piece.ROCK),
                    "its feet scrape the ground");
        });
        h.runAfterDelay(START + 2 + a.impactTick() + a.activeTicks(), () -> {
            double moved = Math.hypot(boss.getX() - from[0].x, boss.getZ() - from[0].z);
            check(h, moved > 3, "it rammed: " + moved + " from " + from[0] + " to " + boss.position());
            check(h, length[0] > Math.min(SentinelConstruct.STREAK_LENGTH, moved) - SentinelConstruct.CHARGE_STEP - 0.3,
                    "trailing it from where the ram began: " + length[0] + " of " + moved);
            check(h, !streak[0].running(), "the ram over, the streak died down");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Each linked drone's tether is a violet arc from the drone to the Construct's chest that follows the drone round its
     * orbit (re-aimed every tick); a drone that breaks apart takes its tether with it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "sentinel_fx_tethers")
    public static void tethersFollowTheDrones(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        SentinelConstruct boss = setUp(h, AT, 1, p);
        BossAttack a = boss.attack("shield_drones");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        int at = START + 1 + a.impactTick() + 12;
        for (int t : new int[]{at, at + 7}) {
            h.runAfterDelay(t, () -> {
                List<ShieldDrone> drones = boss.shieldDrones();
                CoreTests.eq(h, SentinelConstruct.SHIELD_DRONES, drones.size(), "its linked drones");
                for (ShieldDrone d : drones) {
                    Fx2.Handle th = d.tether();
                    check(h, th.running() && th.spec().kind() == Kind.ARC && th.spec().color() == SentinelConstruct.VIOLET, "a violet arc tether");
                    Vec3 drone = d.position().add(0, d.getBbHeight() / 2, 0);
                    check(h, th.spec().from().distanceTo(drone) < 0.5, "from the drone where it is now: " + th.spec().from() + " vs " + drone);
                    check(h, Math.abs(th.spec().to().y - (boss.getY() + 2.05 * boss.stageSize())) < 0.05, "to the Construct's chest");
                }
            });
        }
        h.runAfterDelay(at + 9, () -> {
            ShieldDrone d = boss.shieldDrones().getFirst();
            Fx2.Handle th = d.tether();
            d.kill();
            check(h, !th.running(), "a broken drone's tether goes with it");
            for (BossMinion m : boss.minions()) m.discard();
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the stage change and the death

    /**
     * The stage change has its own burst instead of the framework's ground ring: a low shell of its violet light round its
     * feet (never over its body: it stands clear above the title card), chunks of the ground, arcs over its body.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "sentinel_fx_stage")
    public static void stageChangeHasItsOwnBurst(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        SentinelConstruct boss = setUp(h, ON, 0, p);
        boss.setNoAi(true);
        h.onEachTick(() -> {
            for (BossMinion m : boss.minions()) m.discard();
        });
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setHealth(boss.getMaxHealth() * 0.6f);
        });
        h.runAfterDelay(START + 3, () -> {
            CoreTests.eq(h, 1, boss.phase(), "stage 2");
            List<Fx2.Handle> domes = running(boss, Kind.DOME, Material.LIGHT);
            check(h, domes.size() == 1 && domes.getFirst().spec().height() <= 1.2, "one low shell of light at its feet: " + domes);
            check(h, Math.abs(domes.getFirst().spec().from().y - boss.getY()) < 0.6, "on the ground it stands on");
            check(h, boss.runningFx().stream().anyMatch(f -> f.spec().kind() == Kind.DEBRIS), "chunks of the ground");
            check(h, boss.runningFx().stream().filter(f -> f.spec().kind() == Kind.ARC).count() >= 3, "arcs over its body");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** Its death ends with its core overloading (a bubble of light, its armour plates flying); once it is gone, nothing is left. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "sentinel_fx_death")
    public static void deathLeavesNothingBehind(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        SentinelConstruct boss = setUp(h, AT, 0, p);
        boolean[] burst = {false};
        h.onEachTick(() -> {
            if (boss.isDeadOrDying() && !boss.isRemoved() && running(boss, Kind.DOME, Material.LIGHT).stream()
                    .anyMatch(d -> d.spec().has(Fx2.SPHERE))) burst[0] = true;
        });
        h.runAfterDelay(5, () -> boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(5 + CelestialBoss.DEATH_TICKS + 10, () -> {
            check(h, boss.isRemoved(), "removed after its death");
            check(h, burst[0], "its core burst as a bubble of light");
            CoreTests.eq(h, List.of(), boss.runningFx(), "no effect left");
            for (net.minecraft.world.entity.item.ItemEntity d : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO)).inflate(16))) d.discard();
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            h.succeed();
        });
    }
}
