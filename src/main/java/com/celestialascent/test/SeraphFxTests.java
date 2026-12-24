package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.StarFx;
import com.celestialascent.stars.SunHerald;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The Astral Seraph's real effects (Bosses 2.0 stage c, Fx 2.0): its strikes from the sky are pillars of light that hit
 * exactly what they draw, its nova's ring of light is its hit, its effects start and stop with their attack (a cut attack
 * stops them, a finished one lets them run out, the death leaves none of its own), a player who comes along later gets
 * the long ones, and the stage change bursts in its own light. Also the core's constant-speed spread ({@code Fx2.SPREAD})
 * the nova's ring is drawn with.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SeraphFxTests {
    private SeraphFxTests() {}

    private static final int START = 65;
    private static final BlockPos SERAPH_ON = new BlockPos(8, 2, 14);
    private static final Vec3 MID = new Vec3(8.5, 2, 8.5), FAR = new Vec3(8.5, 2, 5.5);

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

    /** A seraph in {@code phase} at {@code at}, without AI until its forced attack, pinned on {@code p} and idle. */
    private static AstralSeraph seraph(GameTestHelper h, BlockPos at, int phase, ServerPlayer p) {
        AstralSeraph boss = AstralSeraphTests.seraph(h, at, phase);
        boss.setNoAi(true);
        AstralSeraphTests.target(h, boss, p);
        AiRuleTests.idle(boss);
        return boss;
    }

    private static void force(GameTestHelper h, AstralSeraph boss, BossAttack a, ServerPlayer p) {
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
        });
    }

    // ------------------------------------------------------------------ ambient accents (all three Stars bosses)

    /**
     * The Stars bosses' ambient accents are Fx (in place of vanilla's particles round them): within two of its periods a
     * seraph sheds a single feather of light, a leviathan two star shards, a herald two sparks of sun fire from its halo;
     * none is long enough to be stored for late joiners.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 80, batch = "seraph_fx_ambient")
    public static void ambientAccentsAreFx(GameTestHelper h) {
        AstralSeraph seraph = AstralSeraphTests.seraph(h, new BlockPos(3, 2, 3), 0);
        com.celestialascent.stars.NebulaLeviathan leviathan = NebulaLeviathanTests.leviathan(h, new BlockPos(12, 2, 4), 0);
        SunHerald herald = SunHeraldTests.herald(h, new BlockPos(8, 2, 12), 0);
        for (CelestialBoss b : List.of(seraph, leviathan, herald)) b.setNoAi(true);
        h.runAfterDelay(2 * StarFx.AMBIENT_EVERY + 2, () -> {
            check(h, has(seraph, Fx2.Piece.FEATHER, 1), "the seraph shed a feather of light");
            check(h, has(leviathan, Fx2.Piece.STAR, 2), "the leviathan shed star shards");
            check(h, has(herald, Fx2.Piece.LAVA_BOMB, 2), "the herald's halo threw off sparks");
            for (CelestialBoss b : List.of(seraph, leviathan, herald)) {
                check(h, b.runningFx().stream().allMatch(f -> f.spec().life() <= com.celestialascent.boss.BossFx.LONG), "nothing of it stored for late joiners");
                b.discard();
            }
            h.succeed();
        });
    }

    private static boolean has(CelestialBoss b, Fx2.Piece piece, int count) {
        return b.runningFx().stream().anyMatch(f -> f.spec().kind() == Kind.DEBRIS && Fx2Shapes.debrisPiece(f.spec()) == piece
                && Fx2Shapes.debrisCount(f.spec()) == count);
    }

    // ------------------------------------------------------------------ the core: constant-speed spread

    /**
     * {@code Fx2.SPREAD}: a ring pool races out at constant speed over its whole life, keeping its band; a plain spreading
     * pool has no hole; a spreading dome grows at constant speed and fades out at its end instead of popping. Without
     * the flag a pool still spreads fast first. The flag is a known one (sanitizing keeps it).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "seraph_fx_core")
    public static void spreadPoolsAndDomesRaceOutAtConstantSpeed(GameTestHelper h) {
        Vec3 o = new Vec3(0.5, 64, 0.5);
        Spec ring = Fx2.pool(o, 20, 25).inner(18).with(Fx2.SPREAD);
        for (int t = 0; t <= 25; t++) {
            near(h, 20.0 * t / 25, Fx2Hits.poolRadius(ring, t), "the ring's outer edge at " + t);
            near(h, Math.max(0, 20.0 * t / 25 - 2), Fx2Hits.poolInner(ring, t), "its inner edge, its band behind, at " + t);
        }
        near(h, 20, Fx2Hits.poolRadius(ring, 40), "whole past its end");
        near(h, 0, Fx2Hits.poolInner(Fx2.pool(o, 6, 30).with(Fx2.SPREAD), 15), "a plain spreading pool's hole");
        Spec shell = Fx2.dome(o, 8, 16).with(Fx2.SPHERE).with(Fx2.SPREAD);
        for (int t = 0; t <= 16; t++) near(h, t / 16.0, Fx2Hits.domeScale(shell, t), "the shell's size at " + t);
        near(h, 0, Fx2Hits.domePop(shell, 12), "the shell has not begun to fade 4 ticks before its end");
        near(h, 1, Fx2Hits.domePop(shell, 16), "and has faded out at its end");
        check(h, Fx2Hits.poolRadius(Fx2.pool(o, 20, 25), 5) > 20.0 * 5 / 25 + 1, "a pool without the flag still spreads fast first");
        check(h, ring.sanitized().has(Fx2.SPREAD), "the flag survives sanitizing");
        h.succeed();
    }

    // ------------------------------------------------------------------ pillars of light from the sky

    /**
     * A lance's pillar of light lights what it strikes: a modest beam (no slab as wide as its circle) that has reached its
     * circle's middle and stands full on its hit, and a pool of light exactly the circle's size there (the impact), whose
     * hit is the column over the circle (the framework's, as the circle shows it); its pillar's flares stay within the
     * renderer's caps (no cap the size of a house over its top, no plate over its foot).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "seraph_fx_core")
    public static void lancePillarLightsWhatItStrikes(GameTestHelper h) {
        pillarLightsWhatItStrikes(h, true);
    }

    /** {@link #lancePillarLightsWhatItStrikes} for a judgement strike's pillar (22 blocks high, pulsing). */
    @GameTest(template = CoreTests.FLOOR, batch = "seraph_fx_core")
    public static void judgementPillarLightsWhatItStrikes(GameTestHelper h) {
        pillarLightsWhatItStrikes(h, false);
    }

    private static void pillarLightsWhatItStrikes(GameTestHelper h, boolean lance) {
        double r = lance ? AstralSeraph.LANCE_RADIUS : AstralSeraph.BEAM_RADIUS;
        Vec3 at = new Vec3(7.5, 64, 7.5);
        Spec pillar = lance ? AstralSeraph.lanceSpec(at) : AstralSeraph.judgementSpec(at);
        int lead = AstralSeraph.PILLAR_LEAD;
        near(h, 1, Fx2Hits.beamReach(pillar, lead), "the pillar reached the ground on its hit");
        near(h, 1, Fx2Hits.beamScale(pillar, lead), "and stands full");
        check(h, Fx2Hits.beamHead(pillar, lead).distanceTo(at) < 1e-6, "on its circle's middle");
        check(h, pillar.width() <= 1.25 && pillar.inner() <= 0.6, "a modest beam: " + pillar.width() + " / " + pillar.inner());
        near(h, lance ? AstralSeraph.LANCE_HEIGHT : AstralSeraph.BEAM_HEIGHT, pillar.from().y - pillar.to().y, "from the sky");
        Spec pool = AstralSeraph.impactSpec(at, r);
        near(h, r, pool.width(), "its impact as big as its circle");
        near(h, r, Fx2Hits.poolRadius(pool, 6), "and spread over it when it lands");
        check(h, pool.from().distanceTo(at) < 1e-6 && pool.material() == Fx2.Material.LIGHT, "a pool of light on the circle");
        h.succeed();
    }

    /**
     * A judgement strike's column is its circle's: the player whose feet stand 0.1 inside the circle (round its target) is
     * struck, the one 0.25 outside it is not (the circle, and its pool of light, end there).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_fx_pillar_beam")
    public static void judgementStrikesItsCircleOnly(GameTestHelper h) {
        Vec3 c = new Vec3(8.5, 2, 6.5);
        ServerPlayer target = Bosses2Tests.survivalPlayer(h, c);
        ServerPlayer in = Bosses2Tests.survivalPlayer(h, c.add(AstralSeraph.BEAM_RADIUS - 0.1, 0, 0));
        ServerPlayer out = Bosses2Tests.survivalPlayer(h, c.add(-AstralSeraph.BEAM_RADIUS - 0.25, 0, 0));
        AstralSeraph boss = seraph(h, SERAPH_ON, 2, target);
        float[] onIn = AstralSeraphTests.tracker(h, boss, in), onOut = AstralSeraphTests.tracker(h, boss, out);
        AstralSeraphTests.tracker(h, boss, target);
        for (ServerPlayer p : List.of(target, in, out)) {
            Vec3 at = h.absoluteVec(p == target ? c : p == in ? c.add(AstralSeraph.BEAM_RADIUS - 0.1, 0, 0) : c.add(-AstralSeraph.BEAM_RADIUS - 0.25, 0, 0));
            h.onEachTick(() -> {
                p.teleportTo(at.x, at.y, at.z);
                p.setDeltaMovement(Vec3.ZERO);
            });
        }
        BossAttack a = boss.attack("judgement_beam");
        force(h, boss, a, target);
        h.runAfterDelay(START + 1, () -> onIn[0] = onOut[0] = 0);
        h.runAfterDelay(START + a.duration() + 2, () -> {
            check(h, onIn[0] > 0, "the player 0.1 inside the circle was struck");
            CoreTests.eq(h, 0f, onOut[0], "damage to the player 0.25 outside it");
            AstralSeraphTests.done(h, boss, target, in, out);
            h.succeed();
        });
    }

    /**
     * The lances fall as pillars of light: each wave's thin aim runs while its circle fills, its pillar shoots down
     * {@code PILLAR_LEAD} ticks before the hit (a lance's pillar onto the circle's middle), and where it lands star shards
     * burst and the ground flashes; the first wave hits the player standing in its circle. Cut while the second wave
     * falls, the attack stops its light at once, and no pillar comes down after it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_fx_lances")
    public static void lancesFallAsPillarsAndStopWhenCut(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, MID);
        AstralSeraph boss = seraph(h, SERAPH_ON, 0, p);
        float[] dealt = AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("light_lances");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, p);
        h.runAfterDelay(impact - 5, () -> {
            List<Fx2.Handle> beams = of(boss.runFx(), Kind.BEAM);
            check(h, beams.size() == 1 && beams.getFirst().spec().width() < 0.2, "only the first lance's thin aim runs: " + beams.size());
            dealt[0] = 0;
        });
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> pillars = of(boss.runFx(), Kind.BEAM).stream().filter(f -> f.spec().width() >= AstralSeraph.PILLAR_WIDTH - 1e-4).toList();
            CoreTests.eq(h, 1, pillars.size(), "the first lance's pillar");
            Spec s = pillars.getFirst().spec();
            Spec want = AstralSeraph.lanceSpec(s.to());
            near(h, want.width(), s.width(), "a lance's pillar's glow");
            near(h, want.inner(), s.inner(), "and core");
            near(h, AstralSeraph.LANCE_HEIGHT, s.from().y - s.to().y, "from the sky");
            check(h, Math.abs(pillars.getFirst().age() - (AstralSeraph.PILLAR_LEAD + 1)) <= 1, "it began PILLAR_LEAD ticks before the hit: " + pillars.getFirst().age());
            check(h, of(boss.runningFx(), Kind.DEBRIS).stream().anyMatch(f -> Fx2Shapes.debrisPiece(f.spec()) == Fx2.Piece.STAR), "star shards burst where it landed");
            check(h, of(boss.runningFx(), Kind.POOL).stream().anyMatch(f -> f.spec().material() == Fx2.Material.LIGHT), "the ground flashed");
        });
        // a tick later: the tracker (a tick callback, in no fixed order with this one) has seen the hit
        h.runAfterDelay(impact + 2, () -> check(h, dealt[0] > 0, "the first lance struck the player in its circle"));
        List<Fx2.Handle> before = new ArrayList<>();
        h.runAfterDelay(impact + AstralSeraph.LANCE_STEP - 3, () -> {
            before.addAll(boss.runFx());
            check(h, !before.isEmpty(), "the second wave's light runs");
            boss.abortAttack();
            check(h, before.stream().noneMatch(Fx2.Handle::running), "the cut attack stopped its lances' light");
            CoreTests.eq(h, List.of(), boss.runFx(), "nothing of the cut attack runs on");
        });
        h.runAfterDelay(impact + AstralSeraph.LANCE_STEP + 3, () -> {
            check(h, of(boss.runningFx(), Kind.BEAM).isEmpty(), "no lance came down after the cut");
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the nova's ring of light

    /**
     * The nova's ring of light is its hit: step k strikes the band of the ring drawn k + 1 ticks into it (it starts a
     * tick before the impact), exactly where the ring of the old steps was ({@code NOVA_BAND} either side of k times
     * {@code NOVA_SPEED}); a point a little past the drawn ring's outer edge is outside the band, its middle inside.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "seraph_fx_core")
    public static void novaRingIsItsHit(GameTestHelper h) {
        Vec3 c = new Vec3(3.5, 64, 3.5);
        Spec ring = AstralSeraph.novaSpec(c);
        check(h, ring.has(Fx2.SPREAD) && ring.material() == Fx2.Material.LIGHT, "a ring of light racing out at constant speed");
        for (int k = 0; k <= AstralSeraph.NOVA_TICKS; k++) {
            double mid = k * AstralSeraph.NOVA_SPEED;
            near(h, mid + AstralSeraph.NOVA_BAND, Fx2Hits.poolRadius(ring, k + 1), "step " + k + "'s outer edge");
            near(h, Math.max(0, mid - AstralSeraph.NOVA_BAND), Fx2Hits.poolInner(ring, k + 1), "step " + k + "'s inner edge");
            Telegraph band = AstralSeraph.novaBand(ring, k);
            check(h, !band.contains(c.add(mid + AstralSeraph.NOVA_BAND + 0.1, 0, 0)), "past the drawn ring at step " + k);
            if (k > 0) check(h, band.contains(c.add(0, 0, mid)), "the ring's middle at step " + k);
        }
        h.succeed();
    }

    /**
     * The nova runs its ring of light (started a tick before the impact, a spreading ring pool as {@code novaSpec}), its
     * steps reading the ring as it was sent (the handle's spec, its seed filled in), and it strikes the player standing 9.5
     * blocks out once; a player 1.5 blocks up (jumping) is not struck.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_fx_nova")
    public static void novaRingRacesOutAndStrikesOnce(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ServerPlayer jumper = Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 3.5, 12.5));
        AstralSeraph boss = seraph(h, SERAPH_ON, 1, p);
        float[] dealt = AstralSeraphTests.tracker(h, boss, p), jumped = AstralSeraphTests.tracker(h, boss, jumper);
        BossAttack a = boss.attack("radiant_nova");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, p);
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> rings = of(boss.runFx(), Kind.POOL).stream().filter(f -> f.spec().has(Fx2.SPREAD)).toList();
            CoreTests.eq(h, 1, rings.size(), "the nova's ring of light");
            Spec s = rings.getFirst().spec(), want = AstralSeraph.novaSpec(s.from());
            near(h, want.width(), s.width(), "its reach");
            near(h, want.inner(), s.inner(), "its band");
            CoreTests.eq(h, want.ticks(), s.ticks(), "its life");
            check(h, Math.abs(rings.getFirst().age() - 2) <= 1, "it began a tick before the impact: " + rings.getFirst().age());
            check(h, s.seed() != 0 && s.equals(boss.novaRing()), "its steps strike with the ring as it was sent (seed " + s.seed() + ")");
            dealt[0] = jumped[0] = 0;
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            check(h, dealt[0] > 0 && dealt[0] < 2 * AstralSeraph.NOVA_DAMAGE, "the ring struck the player once: " + dealt[0]);
            CoreTests.eq(h, 0f, jumped[0], "damage to the player 1.5 blocks up");
            AstralSeraphTests.done(h, boss, p, jumper);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the dive's and the disc's light

    /**
     * The dive draws a streak of light along its skim, its head with the seraph (a segment a tick); a finished dive lets
     * it run out past the attack's end.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_fx_dive")
    public static void diveTrailRunsOutAfterItsDive(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        AstralSeraph boss = seraph(h, SERAPH_ON, 0, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("dive");
        int impact = START + 1 + a.impactTick();
        Fx2.Handle[] trail = {null};
        force(h, boss, a, p);
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> tubes = of(boss.runFx(), Kind.TUBE);
            CoreTests.eq(h, 1, tubes.size(), "the dive's streak of light");
            trail[0] = tubes.getFirst();
            Spec s = trail[0].spec();
            CoreTests.eq(h, Fx2.Material.LIGHT, s.material(), "of light");
            int segments = s.ticks() / 4;
            near(h, AstralSeraph.DIVE_SPACING, Fx2Hits.tubeHead(s, 1) * s.from().distanceTo(s.to()), "its head moves a segment a tick");
            near(h, 1, Fx2Hits.tubeHead(s, segments), "and reaches the strip's end with the skim");
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            check(h, boss.currentAttack() != a, "the dive ended");
            check(h, trail[0].running(), "its streak runs out after it");
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    /** Cut mid-skim (as a stagger or a scene cuts it: {@code abortAttack}), the dive's streak of light stops with it. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_fx_dive_cut")
    public static void diveTrailStopsWhenCut(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        AstralSeraph boss = seraph(h, SERAPH_ON, 0, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("dive");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, p);
        h.runAfterDelay(impact + 3, () -> {
            List<Fx2.Handle> tubes = of(boss.runFx(), Kind.TUBE);
            CoreTests.eq(h, 1, tubes.size(), "the dive's streak of light");
            boss.abortAttack();
            check(h, !tubes.getFirst().running(), "the cut dive stopped its streak");
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The thrown halo's light: a streak along its lane out to the far end (its head there on the disc's last step out), a
     * ring of light where it hangs, the streak gone as it turns and a streak back from the far end, gone as it is caught.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_fx_disc")
    public static void discTrailsFollowTheDisc(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        AstralSeraph boss = seraph(h, SERAPH_ON, 0, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("halo_disc");
        int impact = START + 1 + a.impactTick();
        Fx2.Handle[] out = {null};
        force(h, boss, a, p);
        Fx2.Handle[] disc = {null};
        Vec3[] at = {null};
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> discs = of(boss.runFx(), Kind.FUNNEL);
            CoreTests.eq(h, 2, discs.size(), "the disc: two flat cones of light");
            disc[0] = discs.getFirst();
            at[0] = disc[0].spec().to();
            List<Fx2.Handle> tubes = of(boss.runFx(), Kind.TUBE);
            CoreTests.eq(h, 1, tubes.size(), "the streak out");
            out[0] = tubes.getFirst();
            Spec s = out[0].spec();
            near(h, AstralSeraph.DISC_REACH, Math.hypot(s.to().x - s.from().x, s.to().z - s.from().z), "along the whole lane");
            near(h, 1, Fx2Hits.tubeHead(s, AstralSeraph.DISC_OUT), "its head at the far end on the disc's last step out");
        });
        int turn = AstralSeraph.DISC_OUT + AstralSeraph.DISC_HANG;
        h.runAfterDelay(impact + 4, () -> {
            check(h, disc[0].running(), "the same disc flies on (re-aimed, not made again)");
            Vec3 now = disc[0].spec().to();
            double along = AstralSeraph.DISC_REACH / AstralSeraph.DISC_OUT * 3; // three steps out
            check(h, Math.abs(Math.hypot(now.x - at[0].x, now.z - at[0].z) - along) < 0.05 && Math.abs(now.y - at[0].y) < 1e-6,
                    "re-aimed onto the disc as it flies: moved " + Math.hypot(now.x - at[0].x, now.z - at[0].z) + " in three ticks, not " + along);
        });
        h.runAfterDelay(impact + turn + 2, () -> {
            check(h, !out[0].running(), "the streak out went as the disc turned");
            check(h, of(boss.runFx(), Kind.POOL).stream().anyMatch(f -> f.spec().material() == Fx2.Material.LIGHT), "a ring of light where it hangs");
            List<Fx2.Handle> back = of(boss.runFx(), Kind.TUBE);
            CoreTests.eq(h, 1, back.size(), "the streak back");
            check(h, back.getFirst().spec().from().distanceTo(out[0].spec().to()) < 1e-6, "from the far end");
        });
        h.runAfterDelay(impact + turn + AstralSeraph.DISC_BACK + 2, () -> {
            check(h, of(boss.runFx(), Kind.TUBE).isEmpty(), "the streak back went as the disc was caught");
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the stage change, the choir, the death

    /**
     * The stage change bursts in the seraph's own light: as it begins, a ring of golden light races out over the ground
     * under it (a spreading ring pool as far as the shockwave pushes) in place of the framework's ground ring; on its
     * clip's burst (phase2's 16) a shell of light swells off it and its sprays of feathers fly.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "seraph_fx_stage", skyAccess = true)
    public static void stageChangeBurstsInItsOwnLight(GameTestHelper h) {
        AstralSeraph boss = AstralSeraphTests.seraph(h, new BlockPos(8, 2, 8), 0);
        BossClock clock = BossClock.of(h, boss);
        long[] sprayAt = {-1};
        h.onEachTick(() -> {
            if (sprayAt[0] < 0 && boss.scene() == BossScene.TRANSITION && AstralSeraphTests.featherSprays(boss, 1000) > 0) {
                sprayAt[0] = h.getLevel().getGameTime() - boss.sceneStart();
            }
        });
        clock.at(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(8, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "the stage change");
            double r = CelestialBoss.SHOCKWAVE_RADIUS + boss.getBbWidth() / 2;
            check(h, of(boss.runningFx(), Kind.POOL).stream().anyMatch(f -> f.spec().has(Fx2.SPREAD) && Math.abs(f.spec().width() - r) < 1e-4
                    && f.spec().material() == Fx2.Material.LIGHT), "a ring of light racing out as far as the shockwave pushes");
        });
        clock.at(8 + boss.sceneTickOf(BossScene.TRANSITION, AstralSeraph.PHASE2_BURST) + 2, () -> {
            CoreTests.eq(h, (long) boss.sceneTickOf(BossScene.TRANSITION, AstralSeraph.PHASE2_BURST) + 1, sprayAt[0],
                    "the feathers fly on the clip's burst (seen a tick later: a scheduled task)");
            CoreTests.eq(h, AstralSeraph.UNFURL_SPRAYS, AstralSeraphTests.featherSprays(boss, 1000), "its sprays of feathers");
            check(h, of(boss.runningFx(), Kind.DOME).stream().anyMatch(f -> f.spec().has(Fx2.SPHERE) && f.spec().has(Fx2.SPREAD)),
                    "a shell of light swelling off it");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The choir's crystals glow round their pedestals for the choir's whole time, a player who starts tracking the seraph
     * later gets the glows with the ticks they have run, each crystal sends a pulse of light into the seraph with each
     * heal, and a broken crystal's glow goes with it. In a batch of its own (arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "seraph_fx_choir")
    public static void choirGlowsReachLateJoinersAndGoWithTheirCrystal(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 2, p);
        AstralSeraphTests.tracker(h, boss, p);
        AstralSeraphTests.holdInPlace(h, () -> boss);
        BossAttack a = boss.attack("crystal_choir");
        int risen = START + 1 + a.impactTick() + 2;
        List<Fx2.Handle> glows = new ArrayList<>();
        boolean[] pulsed = {false};
        h.onEachTick(() -> {
            if (of(boss.runningFx(), Kind.BEAM).stream().anyMatch(f -> f.spec().has(Fx2.PULSE) && f.spec().width() > 0.3)) pulsed[0] = true;
        });
        force(h, boss, a, p);
        h.runAfterDelay(risen + 30, () -> {
            List<BlockPos> crystals = boss.choirCrystals();
            CoreTests.eq(h, AstralSeraph.CHOIR_CRYSTALS, crystals.size(), "crystals risen");
            glows.addAll(of(boss.runningFx(), Kind.POOL).stream().filter(f -> f.spec().ticks() == AstralSeraph.CHOIR_TICKS).toList());
            CoreTests.eq(h, crystals.size(), glows.size(), "a glow round each crystal for the choir's time");
            check(h, pulsed[0], "a pulse of light from a crystal with a heal");
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            List<BossFxPayload> got = new ArrayList<>();
            for (int i = mark; i < boss.fxSent().size(); i++) {
                if (boss.fxSent().get(i).player().equals(late.getUUID())) got.add(boss.fxSent().get(i).payload());
            }
            for (Fx2.Handle g : glows) {
                check(h, got.stream().anyMatch(m -> m.op() == BossFxPayload.START && m.id() == g.id() && m.elapsed() > 0),
                        "the late joiner got a glow, part run: " + got);
            }
            h.getLevel().getServer().getPlayerList().remove(late);
            h.getLevel().destroyBlock(crystals.getFirst(), false);
        });
        h.runAfterDelay(risen + 45, () -> {
            CoreTests.eq(h, 1L, glows.stream().filter(g -> !g.running()).count(), "the broken crystal's glow went with it");
            AstralSeraphTests.done(h, boss, p);
            AstralSeraphTests.clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /**
     * The death leaves none of the fight's effects: killed while its choir glows and a judgement strike aims, none of them
     * runs on (only the death's own, which start with it), and once the death scene is over the seraph's store is empty.
     * In a batch of its own (arena edits).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "seraph_fx_death", skyAccess = true)
    public static void deathLeavesNoEffects(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        AstralSeraph boss = seraph(h, new BlockPos(8, 2, 8), 2, p);
        AstralSeraphTests.tracker(h, boss, p);
        AstralSeraphTests.holdInPlace(h, () -> boss);
        BossAttack choir = boss.attack("crystal_choir"), beam = boss.attack("judgement_beam");
        List<Fx2.Handle> before = new ArrayList<>();
        force(h, boss, choir, p);
        h.runAfterDelay(START + choir.duration() + 4, () -> boss.forceAttack(beam, p));
        h.runAfterDelay(START + choir.duration() + 8, () -> {
            before.addAll(boss.runningFx());
            check(h, before.size() > AstralSeraph.CHOIR_CRYSTALS, "the choir's glows and the strike's aim run: " + before.size());
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            check(h, before.stream().noneMatch(Fx2.Handle::running), "the death ended the fight's effects");
            CoreTests.eq(h, List.of(), boss.runFx(), "no attack effect left");
        });
        h.runAfterDelay(START + choir.duration() + 12 + CelestialBoss.DEATH_TICKS, () -> {
            check(h, boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), boss.runningFx(), "the seraph's effects after its death");
            AstralSeraphTests.done(h, boss, p); // the player leaves too: one left on the server counts in later tests' fights
            AstralSeraphTests.clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }
}
