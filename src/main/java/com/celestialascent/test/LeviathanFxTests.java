package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.stars.NebulaLeviathan;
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
 * The Nebula Leviathan's real effects (Bosses 2.0 stage c, Fx 2.0): its falling stars streak down onto their circles
 * with their hit, its breath's jet stays in its cone and stands whole on the first pulse, its coil's wall stands on the
 * ring it squeezes, its tide's waves alternate a whirlpool (pull) and a ring racing out (push) and its crush is no wider
 * than its core, its devour's vortex inhales into its maw and closes into it; its effects start and stop with their
 * attack (cut ones stop, finished ones run out) and its death leaves none of the fight's. Its hits stay its zones (no
 * effect of it is a moving hit front); these tests pin that what it draws lies on them.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class LeviathanFxTests {
    private LeviathanFxTests() {}

    private static final int START = 65;
    private static final BlockPos LEV_ON = new BlockPos(8, 2, 14);
    private static final Vec3 MID = new Vec3(8.5, 2, 8.5);

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    /** Equal within a float's precision (a spec keeps its sizes as floats). */
    private static void near(GameTestHelper h, double want, double got, String what) {
        if (Math.abs(want - got) > 1e-4 * Math.max(1, Math.abs(want))) h.fail(what + ": expected " + want + ", got " + got);
    }

    private static List<Fx2.Handle> of(List<Fx2.Handle> fx, Kind kind) {
        return fx.stream().filter(f -> f.spec().kind() == kind).toList();
    }

    /** A leviathan in {@code phase} at {@code at}, without AI until its forced attack, pinned on {@code p} and idle. */
    private static NebulaLeviathan leviathan(GameTestHelper h, BlockPos at, int phase, ServerPlayer p) {
        NebulaLeviathan boss = NebulaLeviathanTests.leviathan(h, at, phase);
        boss.setNoAi(true);
        AstralSeraphTests.target(h, boss, p);
        AiRuleTests.idle(boss);
        return boss;
    }

    private static void force(GameTestHelper h, NebulaLeviathan boss, BossAttack a, ServerPlayer p) {
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
        });
    }

    // ------------------------------------------------------------------ the stars

    /**
     * A falling star lands with its hit: a thin streak of light (a beam, no standing slab) whose head (the star) falls over
     * {@code STAR_STREAK} ticks onto its circle's middle as the hit comes and not a tick before, from {@code STAR_HEIGHT} up
     * and {@code STAR_SLANT} to the side the shower comes from (its going out after it: {@link #starsStreakDownAndStopWhenCut}).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "leviathan_fx_core")
    public static void starStreakLandsWithItsHit(GameTestHelper h) {
        Vec3 at = new Vec3(4.5, 64, 4.5), slant = new Vec3(0.6, 0, 0.8);
        Spec s = NebulaLeviathan.starStreak(at, slant, true);
        check(h, s.kind() == Kind.BEAM && s.width() <= 0.4, "a thin streak: " + s.kind() + " " + s.width());
        near(h, 1, Fx2Hits.beamReach(s, NebulaLeviathan.STAR_STREAK), "its head down on the hit");
        check(h, Fx2Hits.beamReach(s, NebulaLeviathan.STAR_STREAK - 1) < 1, "not a tick before");
        check(h, Fx2Hits.beamHead(s, NebulaLeviathan.STAR_STREAK).distanceTo(at) < 1e-6, "on its circle's middle");
        check(h, Fx2Hits.beamReach(s, 1) < 0.25, "falling from the sky, not standing at once");
        near(h, NebulaLeviathan.STAR_HEIGHT, s.from().y - at.y, "from the sky");
        near(h, NebulaLeviathan.STAR_SLANT, Math.hypot(s.from().x - at.x, s.from().z - at.z), "slanting in");
        check(h, s.color() == NebulaLeviathan.VIOLET && NebulaLeviathan.starStreak(at, slant, false).color() == NebulaLeviathan.TEAL,
                "aimed stars violet, strays teal");
        h.succeed();
    }

    /**
     * The star rain: each star's streak comes down onto its circle (it ends on a star circle's middle), where it lands star
     * fragments burst and the ground flashes, and the player standing still is struck; its streaks go out
     * {@code STAR_STREAK_HOLD} ticks after; cut while the second wave falls, the shower stops its streaks at once and no star
     * comes down after.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_fx_stars")
    public static void starsStreakDownAndStopWhenCut(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 1, p);
        float[] dealt = AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("star_rain");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, p);
        h.runAfterDelay(impact - 2, () -> {
            List<Fx2.Handle> streaks = of(boss.runFx(), Kind.BEAM);
            CoreTests.eq(h, 2, streaks.size(), "the first wave's two streaks (the aimed star and the stray)");
            for (Fx2.Handle f : streaks) {
                Vec3 to = f.spec().to();
                check(h, h.getLevel().getEntitiesOfClass(com.celestialascent.boss.WarningZone.class, new AABB(to, to).inflate(0.1)).stream()
                        .anyMatch(z -> Math.abs(z.size() - NebulaLeviathan.STAR_RADIUS) < 1e-3), "a streak ends on a star's circle: " + to);
            }
            dealt[0] = 0;
        });
        h.runAfterDelay(impact + 1, () -> {
            check(h, of(boss.runningFx(), Kind.DEBRIS).stream().anyMatch(f -> Fx2Shapes.debrisPiece(f.spec()) == Fx2.Piece.STAR), "star fragments burst");
            check(h, of(boss.runningFx(), Kind.POOL).stream().anyMatch(f -> f.spec().material() == Fx2.Material.NEBULA), "the ground flashed");
        });
        h.runAfterDelay(impact + 2, () -> check(h, dealt[0] > 0, "the aimed star struck the player"));
        h.runAfterDelay(impact + NebulaLeviathan.STAR_STREAK_HOLD + 1, () -> check(h, of(boss.runningFx(), Kind.BEAM).stream()
                .noneMatch(f -> f.age() > NebulaLeviathan.STAR_STREAK + NebulaLeviathan.STAR_STREAK_HOLD), "the first wave's streaks went out"));
        List<Fx2.Handle> before = new ArrayList<>();
        h.runAfterDelay(impact + NebulaLeviathan.STAR_STEP - 3, () -> {
            before.addAll(boss.runFx());
            check(h, !before.isEmpty(), "the second wave's streaks fall");
            boss.abortAttack();
            check(h, before.stream().noneMatch(Fx2.Handle::running), "the cut shower stopped its streaks");
        });
        h.runAfterDelay(impact + NebulaLeviathan.STAR_STEP + 3, () -> {
            check(h, of(boss.runningFx(), Kind.BEAM).isEmpty(), "no star came down after the cut");
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the breath, the coil

    /**
     * The breath's jet: whole on the first pulse (its head out at the cone's end), and inside its cone all along (its
     * radius at each point no more than the cone's half width there, measured from the cone's apex on the ground); its
     * coloured cloud fills the cone's far half while it breathes and drifts on past its last pulse.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_fx_breath")
    public static void breathJetFillsItsCone(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 0, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("nebula_breath");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, p);
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> jets = of(boss.runFx(), Kind.TUBE);
            CoreTests.eq(h, 1, jets.size(), "the breath's jet");
            Fx2.Handle jet = jets.getFirst();
            Spec s = jet.spec();
            CoreTests.eq(h, Fx2.Material.NEBULA, s.material(), "of nebula");
            check(h, Fx2Hits.tubeHead(s, jet.age()) >= 1, "whole on the first pulse: its head at " + Fx2Hits.tubeHead(s, jet.age()));
            List<com.celestialascent.boss.WarningZone> cones = h.getLevel().getEntitiesOfClass(com.celestialascent.boss.WarningZone.class,
                    boss.getBoundingBox().inflate(20), z -> z.shape() == com.celestialascent.boss.Telegraph.Shape.CONE);
            check(h, !cones.isEmpty(), "its cone shows");
            Vec3 apex = cones.getFirst().position();
            double tan = Math.tan(Math.toRadians(NebulaLeviathan.BREATH_HALF_ANGLE));
            for (int k = 0; k <= 10; k++) {
                double f = k / 10.0;
                Vec3 at = Fx2Hits.tubePoint(s, f);
                double along = Math.hypot(at.x - apex.x, at.z - apex.z);
                check(h, Fx2Hits.tubeRadius(s, f) <= along * tan + 0.6, "inside the cone " + f + " of the way: radius "
                        + Fx2Hits.tubeRadius(s, f) + ", the cone's half width " + along * tan);
            }
            check(h, boss.runFx().stream().anyMatch(f -> f.spec().kind() == Kind.VOLUME && f.spec().material() == Fx2.Material.NEBULA),
                    "its coloured cloud");
        });
        h.runAfterDelay(impact + a.activeTicks() + 2, () -> {
            check(h, boss.currentAttack() == a && boss.inRecovery(), "the breath is in its recovery");
            check(h, boss.runningFx().stream().anyMatch(f -> f.spec().kind() == Kind.VOLUME), "its cloud runs on past the last pulse");
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The coil's wall of nebula stands on the ring it squeezes (centred on it, as wide as its edge) and is open by the
     * impact; each squeeze flashes nebula over the ring; a player who comes along later gets the wall, part run.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_fx_coil")
    public static void coilWallStandsOnItsRing(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 0, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("coil");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, p);
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> walls = of(boss.runFx(), Kind.FUNNEL);
            CoreTests.eq(h, 1, walls.size(), "the coil's wall");
            Fx2.Handle wall = walls.getFirst();
            Spec s = wall.spec();
            List<com.celestialascent.boss.WarningZone> rings = h.getLevel().getEntitiesOfClass(com.celestialascent.boss.WarningZone.class,
                    boss.getBoundingBox().inflate(20), z -> Math.abs(z.size() - NebulaLeviathan.COIL_RADIUS) < 1e-3);
            check(h, !rings.isEmpty(), "its ring shows");
            Vec3 c = rings.getFirst().position();
            check(h, Math.hypot(s.from().x - c.x, s.from().z - c.z) < 1e-6, "centred on the ring");
            check(h, Math.abs(s.width() - NebulaLeviathan.COIL_RADIUS) < 0.5 && Math.abs(s.inner() - NebulaLeviathan.COIL_RADIUS) < 0.5,
                    "standing on its edge: " + s.inner() + " to " + s.width());
            check(h, Fx2Hits.funnelScale(s, wall.age()) > 0.95, "open by the impact: " + Fx2Hits.funnelScale(s, wall.age()));
            check(h, s.ticks() > com.celestialascent.boss.BossFx.LONG, "long enough to reach a late joiner");
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            check(h, boss.fxSent().subList(mark, boss.fxSent().size()).stream().anyMatch(m -> m.player().equals(late.getUUID())
                    && m.payload().op() == com.celestialascent.boss.BossFxPayload.START && m.payload().id() == wall.id()
                    && m.payload().elapsed() > 0), "a player who comes along later gets the wall, part run");
            h.getLevel().getServer().getPlayerList().remove(late);
        });
        h.runAfterDelay(impact + 2, () -> check(h, of(boss.runningFx(), Kind.POOL).stream()
                .anyMatch(f -> f.spec().material() == Fx2.Material.NEBULA), "the first squeeze flashed over the ring"));
        h.runAfterDelay(START + a.duration() + 2, () -> {
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ stage 3: the tide, the devour

    /**
     * The tide's waves: a pull is a whirlpool of nebula over its whole reach, a push a ring of nebula racing out to the
     * reach's edge (a spreading ring pool), each as long as its wave; the crush's shell is no wider than the core it
     * strikes (its overshoot ends at the core's edge).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "leviathan_fx_tide")
    public static void tideWavesPullAndPush(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        NebulaLeviathan boss = leviathan(h, new BlockPos(8, 2, 8), 2, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("gravity_tide");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, p);
        h.runAfterDelay(impact + 3, () -> {
            List<Fx2.Handle> pulls = of(boss.runFx(), Kind.FUNNEL).stream().filter(f -> f.spec().has(Fx2.VORTEX)).toList();
            CoreTests.eq(h, 1, pulls.size(), "the pull's whirlpool");
            near(h, NebulaLeviathan.TIDE_REACH, pulls.getFirst().spec().width(), "over the whole reach");
            CoreTests.eq(h, NebulaLeviathan.TIDE_WAVE, pulls.getFirst().spec().ticks(), "as long as its wave");
        });
        h.runAfterDelay(impact + NebulaLeviathan.TIDE_WAVE + 3, () -> {
            List<Fx2.Handle> pushes = of(boss.runFx(), Kind.POOL).stream().filter(f -> f.spec().has(Fx2.SPREAD)).toList();
            CoreTests.eq(h, 1, pushes.size(), "the push's ring");
            near(h, NebulaLeviathan.TIDE_REACH, pushes.getFirst().spec().width(), "racing out to the reach's edge");
            List<Fx2.Handle> crush = of(boss.runningFx(), Kind.DOME);
            CoreTests.eq(h, 1, crush.size(), "the first pull's crush");
            Spec d = crush.getFirst().spec();
            double most = 0;
            for (int t = 0; t <= d.ticks(); t++) most = Math.max(most, Fx2Hits.domeScale(d, t) * d.width());
            check(h, most <= NebulaLeviathan.TIDE_CORE + 1e-3, "the crush's shell no wider than its core: " + most);
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The devour's vortex: a funnel of nebula on its side, its narrow end at its maw and its wide end out along its aim,
     * from the inhale on; cut mid-inhale (as a stagger cuts it), it stops at once.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "leviathan_fx_devour")
    public static void devourVortexInhalesAndStopsWhenCut(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 2, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("devour");
        force(h, boss, a, p);
        h.runAfterDelay(START + 2 + NebulaLeviathan.DEVOUR_PULL_FROM + 2, () -> {
            List<Fx2.Handle> vortex = new ArrayList<>(of(boss.runFx(), Kind.FUNNEL));
            CoreTests.eq(h, 4, vortex.size(), "the devour's whirlpool: its vortex, two spiral bands inside it, its throat");
            vortex.sort(java.util.Comparator.comparingDouble(f -> -f.spec().width()));
            check(h, vortex.get(1).spec().has(Fx2.COUNTER_CLOCKWISE) != vortex.get(0).spec().has(Fx2.COUNTER_CLOCKWISE),
                    "its inner band turns the other way");
            check(h, vortex.stream().anyMatch(f -> f.spec().material() == Fx2.Material.LIGHT), "a glowing throat at its maw");
            check(h, of(boss.runFx(), Kind.VOLUME).stream().anyMatch(f -> f.spec().material() == Fx2.Material.NEBULA),
                    "star dust streaming in");
            Spec s = vortex.getFirst().spec();
            CoreTests.eq(h, Fx2.Material.NEBULA, s.material(), "of nebula");
            check(h, s.inner() < s.width() / 4, "narrow at its maw, wide out over the circle: " + s.inner() + " to " + s.width());
            Vec3 axis = s.to().subtract(s.from());
            check(h, axis.y > 0 && axis.y < 0.4 * axis.length(), "lying on its side, tilted up: " + axis);
            boss.abortAttack();
            check(h, !vortex.getFirst().running(), "the cut devour stopped its vortex");
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The death leaves none of the fight's effects: killed while its coil's wall stands, none runs on (only the death's
     * own), and once the death scene is over its store is empty.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "leviathan_fx_death", skyAccess = true)
    public static void deathLeavesNoEffects(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        NebulaLeviathan boss = leviathan(h, LEV_ON, 0, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("coil");
        List<Fx2.Handle> before = new ArrayList<>();
        force(h, boss, a, p);
        h.runAfterDelay(START + 2 + a.impactTick() + 3, () -> {
            before.addAll(boss.runningFx());
            check(h, !before.isEmpty(), "the coil's effects run");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            check(h, before.stream().noneMatch(Fx2.Handle::running), "the death ended the fight's effects");
            CoreTests.eq(h, List.of(), boss.runFx(), "no attack effect left");
        });
        h.runAfterDelay(START + a.impactTick() + 8 + CelestialBoss.DEATH_TICKS, () -> {
            check(h, boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), boss.runningFx(), "its effects after its death");
            AstralSeraphTests.done(h, boss, p); // the player leaves too: one left on the server counts in later tests' fights
            AstralSeraphTests.clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }
}
