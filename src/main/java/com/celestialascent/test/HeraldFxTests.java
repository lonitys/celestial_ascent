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
import com.celestialascent.stars.StarFx;
import com.celestialascent.stars.SunHerald;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The Sun Herald's real effects (Bosses 2.0 stage c, Fx 2.0): its flare's beam starts at its staff's sun and the flare
 * burns what its beams draw, re-drawn as it turns; its corona's ring of sunlight is its hit and its moving zone; its
 * eclipse's pillars strike what they draw, under an eclipsed sun and a darkening sky that stop with a cut eclipse; its
 * supernova races out as a shell of light, a ray reaching each it burns and stopping on the cover of each it spares; the
 * heat over its arena and its patches' sheets reach a player who comes along later; its stage change bursts in its own
 * light; its death leaves none of the fight's effects.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class HeraldFxTests {
    private HeraldFxTests() {}

    private static final int START = 65;
    private static final BlockPos ON = new BlockPos(8, 2, 13);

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

    /** A herald in {@code phase} at {@code at}, without AI until its forced attack, pinned on {@code p} and idle. */
    private static SunHerald herald(GameTestHelper h, BlockPos at, int phase, ServerPlayer p) {
        SunHerald boss = SunHeraldTests.herald(h, at, phase);
        boss.setNoAi(true);
        AstralSeraphTests.target(h, boss, p);
        AiRuleTests.idle(boss);
        return boss;
    }

    private static void force(GameTestHelper h, SunHerald boss, BossAttack a, ServerPlayer p) {
        h.runAfterDelay(START, () -> {
            boss.setNoAi(false);
            boss.setTarget(p);
            boss.forceAttack(a, p);
        });
    }

    // ------------------------------------------------------------------ the flare

    /**
     * The flare's beam starts at its staff's sun (the model point {@code FLARE_SUN} as the herald stands now) and ends on
     * its line's end; its burning strip lies along the line; the player standing in the line is burned. As its target
     * walks off sideways the beam turns after it, re-aimed (the same beam and strip, their ends moved onto the new line:
     * {@code Fx2.Handle.aim}, no new beam whose old one would fade behind it as a ghost).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_fx_flare")
    public static void flareStartsAtTheStaffsSunAndTurns(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        SunHerald boss = herald(h, ON, 0, p);
        float[] dealt = AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("solar_flare");
        int impact = START + 1 + a.impactTick();
        Fx2.Handle[] first = {null};
        force(h, boss, a, p);
        h.runAfterDelay(impact + 1, () -> {
            first[0] = boss.flareBeam();
            check(h, first[0].running() && boss.flareStrip().running(), "the beam and its strip burn");
            Vec3 sun = boss.modelPoint(SunHerald.FLARE_SUN);
            check(h, first[0].spec().from().distanceTo(sun) < 0.05, "the beam starts at the staff's sun: " + first[0].spec().from() + ", the sun " + sun);
            Spec strip = boss.flareStrip().spec();
            near(h, SunHerald.FLARE_HALF - StarFx.PLAYER_HALF, Fx2Hits.beamRadius(strip, boss.flareStrip().age()), "the strip burns as wide as the line");
            check(h, first[0].spec().to().distanceTo(strip.to().add(0, SunHerald.FLARE_LOW - SunHerald.FLARE_STRIP, 0)) < 1e-3,
                    "the beam ends over the strip's end");
            p.teleportTo(p.getX() + 6, p.getY(), p.getZ()); // it walks off sideways
        });
        h.runAfterDelay(impact + 3, () -> check(h, dealt[0] > 0, "the flare burned the player standing in its line"));
        Vec3[] end0 = {null};
        h.runAfterDelay(impact + 2, () -> end0[0] = boss.flareBeam().spec().to());
        h.runAfterDelay(impact + 9, () -> {
            check(h, first[0].running() && boss.flareBeam().id() == first[0].id(), "the same beam burns on, re-aimed as the flare turns");
            check(h, boss.flareBeam().spec().to().distanceTo(end0[0]) > 0.5, "its end moved round after the target: "
                    + end0[0] + " to " + boss.flareBeam().spec().to());
            Spec strip = boss.flareStrip().spec(), beam = boss.flareBeam().spec();
            check(h, beam.to().distanceTo(strip.to().add(0, SunHerald.FLARE_LOW - SunHerald.FLARE_STRIP, 0)) < 1e-3,
                    "the strip turned with it");
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            check(h, !boss.flareBeam().running() && !boss.flareStrip().running(), "the beam went out with the flare");
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The flare as it burns touches nobody outside its line ({@code SunHerald.flareTouches}: its strip, and its beam from
     * the staff's sun, which lies off the line's axis, its hit radius narrowed by that): along the whole line, a player
     * whose feet stand 0.25 outside it on either side is never touched, one 0.1 inside it on either side is.
     */
    /**
     * The turning flare's hit ({@code SunHerald.flareSweptTouches}, what the boss strikes with): a player 0.25 outside its
     * line on the side of the staff's sun, anywhere along it, the flare turning away from them, is never touched (the
     * beam's radius narrowed by its start's offset from the line: without it the beam reaches them near the herald); a
     * player standing between where the line was the tick before and where it is now, raised over the strip's reach, is
     * touched (the sweep along the ease: neither end's beam reaches them).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "herald_fx_core")
    public static void turningFlareBurnsWhatItSweeps(GameTestHelper h) {
        Vec3 o = new Vec3(100.5, 64, 100.5);
        double a0 = Math.toRadians(20);
        Vec3 dir0 = new Vec3(Math.sin(a0), 0, Math.cos(a0)), side = new Vec3(dir0.z, 0, -dir0.x); // the sun's side
        Vec3 sun = o.add(dir0.scale(4)).add(side.scale(0.34)).add(0, 1.8, 0);
        double off = 0.34, age = 10;
        for (double turn : new double[]{1.5, 8}) {
            double a1 = a0 - Math.toRadians(turn);
            Vec3 dir1 = new Vec3(Math.sin(a1), 0, Math.cos(a1));
            if (dir1.dot(side) > dir0.dot(side)) { // turn away from the sun's side
                a1 = a0 + Math.toRadians(turn);
                dir1 = new Vec3(Math.sin(a1), 0, Math.cos(a1));
            }
            Telegraph l0 = Telegraph.line(o, o.add(dir0.scale(20)), SunHerald.FLARE_HALF), l1 = Telegraph.line(o, o.add(dir1.scale(20)), SunHerald.FLARE_HALF);
            // the staff's sun turns with the herald (its model point, the same offset from each line)
            Vec3 sun1 = o.add(dir1.scale(4)).add(new Vec3(dir1.z, 0, -dir1.x).scale(0.34)).add(0, 1.8, 0);
            Spec b0 = SunHerald.flareSpec(sun, l0), b1 = SunHerald.flareSpec(sun1, l1), s0 = SunHerald.flareStripSpec(l0), s1 = SunHerald.flareStripSpec(l1);
            for (double f : new double[]{0.02, 0.1, 0.25, 0.5, 0.75, 0.95, 1.0}) {
                Vec3 feet = o.add(dir0.scale(20 * f)).add(side.scale(SunHerald.FLARE_HALF + 0.25));
                AABB box = new AABB(feet.x - 0.3, feet.y, feet.z - 0.3, feet.x + 0.3, feet.y + 1.8, feet.z + 0.3);
                check(h, !SunHerald.flareSweptTouches(b0, b1, age, s0, s1, age, off, box),
                        "turning " + turn + " degrees away: a player 0.25 outside the line on the sun's side, " + f + " along it, is touched");
            }
            if (turn < 5) continue;
            Vec3 mid = new Vec3(Math.sin((a0 + a1) / 2), 0, Math.cos((a0 + a1) / 2));
            Vec3 feet = o.add(mid.scale(12)).add(0, 0.85, 0); // between the two lines, over the strip's reach
            AABB box = new AABB(feet.x - 0.3, feet.y, feet.z - 0.3, feet.x + 0.3, feet.y + 1.8, feet.z + 0.3);
            check(h, !SunHerald.flareSweptTouches(b0, b0, age, s0, s0, age, off, box) && !SunHerald.flareSweptTouches(b1, b1, age, s1, s1, age, off, box),
                    "the player between the lines is touched by neither end's beam alone");
            check(h, SunHerald.flareSweptTouches(b0, b1, age, s0, s1, age, off, box), "the sweep burns the player the flare was drawn crossing");
        }
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_fx_flare_line")
    public static void flareTouchesNobodyOutsideItsLine(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        ServerPlayer q = Bosses2Tests.survivalPlayer(h, new Vec3(1.5, 2, 1.5));
        SunHerald boss = herald(h, ON, 0, p);
        BossAttack a = boss.attack("solar_flare");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, p);
        h.runAfterDelay(impact + 1, () -> {
            Spec strip = boss.flareStrip().spec();
            Vec3 from = strip.from().subtract(0, SunHerald.FLARE_STRIP, 0), along = strip.to().subtract(strip.from());
            Vec3 side = new Vec3(-along.z, 0, along.x).normalize();
            check(h, boss.flareTouches(p), "the flare touches the player standing in its line");
            for (double f : new double[]{0.02, 0.1, 0.25, 0.5, 0.75, 0.95}) {
                for (int s : new int[]{-1, 1}) {
                    Vec3 on = from.add(along.scale(f));
                    Vec3 out = on.add(side.scale(s * (SunHerald.FLARE_HALF + 0.25))), in = on.add(side.scale(s * (SunHerald.FLARE_HALF - 0.1)));
                    q.setPos(out.x, out.y, out.z);
                    check(h, !boss.flareTouches(q), "a player 0.25 outside the line (" + f + " along it, side " + s + ") is touched");
                    q.setPos(in.x, in.y, in.z);
                    check(h, boss.flareTouches(q), "a player 0.1 inside the line (" + f + " along it, side " + s + ") is not touched");
                }
            }
            q.setPos(h.absoluteVec(new Vec3(1.5, 2, 1.5)).x, h.absoluteVec(new Vec3(1.5, 2, 1.5)).y, h.absoluteVec(new Vec3(1.5, 2, 1.5)).z);
            AstralSeraphTests.done(h, boss, p, q);
            h.succeed();
        });
    }

    /**
     * The flare's strip burns what it draws ({@code Fx2Hits.beamHits}): a player whose feet stand 0.1 inside the line is
     * burned, one 0.25 outside it is not.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "herald_fx_core")
    public static void flareStripBurnsWhatItDraws(GameTestHelper h) {
        Vec3 from = h.absoluteVec(new Vec3(2.5, 2, 8.5));
        Telegraph line = Telegraph.line(from, from.add(12, 0, 0), SunHerald.FLARE_HALF);
        Spec strip = SunHerald.flareStripSpec(line);
        ServerPlayer in = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5 + SunHerald.FLARE_HALF - 0.1));
        ServerPlayer out = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5 - SunHerald.FLARE_HALF - 0.25));
        h.runAfterDelay(2, () -> {
            check(h, Fx2Hits.beamHits(strip, 6, in.getBoundingBox()), "the player 0.1 inside the line is burned");
            check(h, !Fx2Hits.beamHits(strip, 6, out.getBoundingBox()), "the player 0.25 outside it is not");
            for (ServerPlayer q : List.of(in, out)) h.getLevel().getServer().getPlayerList().remove(q);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the corona, the eclipse

    /**
     * The corona's ring of sunlight is its hit and its moving zone: step k is the band of the ring drawn k + 1 ticks into
     * it (it starts a tick before the impact), 0.6 a tick and 1.8 wide (its old band, half a tick earlier), and a point a
     * little past its outer edge is outside it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "herald_fx_core")
    public static void coronaRingIsItsHit(GameTestHelper h) {
        Vec3 c = new Vec3(3.5, 64, 3.5);
        Spec ring = SunHerald.coronaSpec(c);
        check(h, ring.has(Fx2.SPREAD) && ring.material() == Fx2.Material.LIGHT, "a ring of sunlight racing out at constant speed");
        for (int k = 0; k <= SunHerald.CORONA_TICKS; k++) {
            double outer = SunHerald.CORONA_SPEED * (k + 1);
            near(h, outer, Fx2Hits.poolRadius(ring, k + 1), "step " + k + "'s outer edge");
            near(h, Math.max(0, outer - 2 * SunHerald.CORONA_BAND), Fx2Hits.poolInner(ring, k + 1), "step " + k + "'s inner edge");
            check(h, !SunHerald.coronaBand(ring, k).contains(c.add(outer + 0.1, 0, 0)), "past the drawn ring at step " + k);
        }
        check(h, Fx2Hits.poolRadius(ring, SunHerald.CORONA_TICKS + 1) >= SunHerald.CORONA_RADIUS, "out to its reach");
        h.succeed();
    }

    /**
     * The corona's steps strike with its ring as it was sent: the ring running is the handle's spec (its seed filled in by
     * the framework) and the one its steps read ({@code SunHerald.coronaRing}); a ring's band (its hit) is the same for any
     * seed, so a local spec and the drawn one never disagree.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_fx_corona")
    public static void coronaStrikesWithTheRingAsSent(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        SunHerald boss = herald(h, ON, 0, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("corona_ring");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, p);
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> rings = of(boss.runFx(), Kind.POOL).stream().filter(f -> f.running() && f.spec().has(Fx2.SPREAD)).toList();
            CoreTests.eq(h, 1, rings.size(), "the corona's ring of sunlight");
            Spec sent = rings.getFirst().spec();
            check(h, sent.seed() != 0 && sent.equals(boss.coronaRing()), "its steps strike with the ring as sent (seed " + sent.seed() + ")");
            Spec local = SunHerald.coronaSpec(sent.from());
            for (int k = 0; k <= SunHerald.CORONA_TICKS; k++) {
                Telegraph drawn = SunHerald.coronaBand(sent, k), plain = SunHerald.coronaBand(local, k);
                near(h, plain.size(), drawn.size(), "step " + k + "'s outer edge, seeded or not");
                near(h, plain.length(), drawn.length(), "step " + k + "'s inner edge, seeded or not");
            }
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * An eclipse pillar lights what it strikes: a modest beam (no slab as wide as its circle) come down onto its circle's
     * middle and standing full on its strike, and a pool of light exactly its circle's size there (the impact); its hit is
     * the column over the circle (the framework's, as its circle shows it: {@code SunHeraldTests}' eclipse strikes on
     * doors, ladders and still players).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "herald_fx_core")
    public static void eclipsePillarLightsWhatItStrikes(GameTestHelper h) {
        Vec3 at = new Vec3(7.5, 64, 7.5);
        Spec pillar = SunHerald.eclipsePillar(at);
        near(h, 1, Fx2Hits.beamReach(pillar, SunHerald.PILLAR_LEAD), "down on its strike");
        near(h, 1, Fx2Hits.beamScale(pillar, SunHerald.PILLAR_LEAD), "and standing full");
        check(h, Fx2Hits.beamHead(pillar, SunHerald.PILLAR_LEAD).distanceTo(at.subtract(0, SunHerald.PILLAR_SINK, 0)) < 1e-6,
                "on its circle's middle (its end sunk into the ground there, half its flare hidden)");
        Spec rim = SunHerald.eclipseRim(at);
        check(h, rim.has(Fx2.RING) && Math.abs(rim.width() - SunHerald.ECLIPSE_RADIUS) < 1e-4 && rim.material() == Fx2.Material.LIGHT,
                "a bright rim of light round the circle's edge");
        check(h, pillar.width() <= 1.25 && pillar.inner() <= 0.6, "a modest beam: " + pillar.width() + " / " + pillar.inner());
        near(h, SunHerald.ECLIPSE_HEIGHT, pillar.from().y - pillar.to().y, "from the sky");
        Spec pool = SunHerald.eclipseImpact(at);
        near(h, SunHerald.ECLIPSE_RADIUS, pool.width(), "its impact as big as its circle");
        near(h, SunHerald.ECLIPSE_RADIUS, Fx2Hits.poolRadius(pool, 6), "spread over it as it lands");
        check(h, pool.from().distanceTo(at) < 1e-6 && pool.material() == Fx2.Material.LIGHT, "a pool of light on the circle");
        h.succeed();
    }

    /**
     * The eclipse: its sun eclipsed high over it (a shell of light round a dark disc of void) and the arena darkening
     * (void motes) for the whole eclipse; each strike's pillar shoots down onto its circle; cut short, the eclipse stops
     * all of it at once.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_fx_eclipse")
    public static void eclipseDarkensAndStopsWhenCut(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5));
        SunHerald boss = herald(h, ON, 1, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("eclipse");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, p);
        h.runAfterDelay(impact + 2, () -> {
            List<Fx2.Handle> fx = boss.runFx();
            check(h, of(fx, Kind.DOME).stream().anyMatch(f -> f.spec().material() == Fx2.Material.VOID && f.spec().has(Fx2.SPHERE)
                    && Math.abs(f.spec().width() - SunHerald.ECLIPSE_MOON_R) < 1e-4), "the moon's dark disc");
            check(h, of(fx, Kind.DOME).stream().anyMatch(f -> f.spec().material() == Fx2.Material.LIGHT && f.spec().has(Fx2.SPHERE)
                    && f.spec().has(Fx2.RIM) && Math.abs(f.spec().width() - SunHerald.ECLIPSE_CORONA) < 1e-4), "the corona round it: a rim of light");
            Vec3 feet = boss.position();
            check(h, of(fx, Kind.VOLUME).stream().anyMatch(f -> f.spec().material() == Fx2.Material.VOID && f.spec().width() >= 24
                    && Math.hypot(f.spec().from().x - p.getX(), f.spec().from().z - p.getZ()) < f.spec().width() - 4
                    && f.spec().from().y < feet.y && f.spec().from().y + f.spec().height() > feet.y + 12), "the darkening over the whole arena, round its player");
            check(h, of(fx, Kind.BEAM).stream().anyMatch(f -> Math.abs(f.spec().width() - SunHerald.PILLAR_WIDTH) < 1e-4), "the first strike's pillar of sunlight");
        });
        h.runAfterDelay(impact + 8, () -> {
            List<Fx2.Handle> before = boss.runFx();
            boss.abortAttack();
            check(h, before.stream().noneMatch(Fx2.Handle::running), "the cut eclipse stopped its sky and its strikes");
            AstralSeraphTests.done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the supernova

    /**
     * The supernova: in its charge's last ticks, a thin aim of its light reaches from its core to the eyes of the player in
     * the open and none to the player behind the wall (its cover tell); its sphere of light is a rim of light; as it bursts a
     * low shell of white-hot light (a rim of light) races out over its whole reach, a bright ring at its foot; a ray of its
     * light reaches the eyes of the player in the open (burned) and stops on the wall in front of the player behind it
     * (spared).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_fx_nova")
    public static void supernovaRaysShowTheCover(GameTestHelper h) {
        for (int x = 1; x <= 5; x++) {
            for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 6), Blocks.STONE_BRICKS);
        }
        ServerPlayer hidden = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 4.5));
        ServerPlayer open = Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 4.5));
        SunHerald boss = herald(h, ON, 2, open);
        AstralSeraphTests.tracker(h, boss, open);
        AstralSeraphTests.tracker(h, boss, hidden);
        BossAttack a = boss.attack("supernova");
        int impact = START + 1 + a.impactTick();
        force(h, boss, a, open);
        h.runAfterDelay(impact - SunHerald.NOVA_TELL - 4, () -> check(h, of(boss.runFx(), Kind.BEAM).isEmpty(), "no aim before its tell"));
        h.runAfterDelay(impact - 6, () -> {
            List<Fx2.Handle> aims = of(boss.runFx(), Kind.BEAM).stream().filter(Fx2.Handle::running).toList();
            check(h, aims.stream().anyMatch(f -> f.spec().to().distanceTo(open.getEyePosition()) < 0.3 && f.spec().width() < 0.3),
                    "a thin aim reaches the player in the open: " + aims.stream().map(f -> f.spec().to()).toList());
            check(h, aims.stream().noneMatch(f -> f.spec().to().distanceTo(hidden.getEyePosition()) < 1.5), "none reaches the player in cover");
            check(h, of(boss.runFx(), Kind.DOME).stream().anyMatch(f -> f.running() && f.spec().has(Fx2.SPHERE) && f.spec().has(Fx2.RIM)),
                    "its sphere of light, a rim of light");
        });
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> fx = boss.runningFx();
            check(h, of(fx, Kind.DOME).stream().anyMatch(f -> f.spec().has(Fx2.SPREAD) && f.spec().has(Fx2.RIM)
                            && Math.abs(f.spec().width() - SunHerald.NOVA_REACH) < 1e-3 && f.spec().height() <= 8),
                    "a low shell of light racing out over its reach, a rim of light");
            check(h, of(fx, Kind.POOL).stream().anyMatch(f -> f.spec().has(Fx2.SPREAD) && Math.abs(f.spec().width() - SunHerald.NOVA_REACH) < 1e-3
                    && f.spec().inner() > 0), "a bright ring at its foot");
            List<Fx2.Handle> rays = of(fx, Kind.BEAM);
            check(h, rays.stream().anyMatch(f -> f.spec().to().distanceTo(open.getEyePosition()) < 0.3), "a ray reaches the player in the open");
            Vec3 eyes = hidden.getEyePosition();
            check(h, rays.stream().anyMatch(f -> f.spec().to().distanceTo(eyes) > 1 && Math.abs(f.spec().to().z - h.absoluteVec(new Vec3(0, 0, 7)).z) < 1.01),
                    "the ray toward the hidden player stops on the wall: " + rays.stream().map(f -> f.spec().to()).toList());
            for (int x = 1; x <= 5; x++) {
                for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(x, y, 6), Blocks.AIR);
            }
            AstralSeraphTests.done(h, boss, hidden, open);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the arena, the stage change, the death

    /**
     * As stage 2 begins, its own ring of sunlight races out under it (no framework ground ring), and as its patches kindle
     * the heat over its arena (embers) starts, with a sheet of sun fire's light over each patch; a player who comes along
     * later gets the heat and the sheets, part run.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "herald_fx_stage", skyAccess = true)
    public static void stageChangeLightsItsArena(GameTestHelper h) {
        SunHerald boss = SunHeraldTests.herald(h, new BlockPos(8, 2, 8), 0);
        BossClock clock = BossClock.of(h, boss);
        clock.at(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(8, () -> {
            CoreTests.eq(h, BossScene.TRANSITION, boss.scene(), "the stage change");
            double r = CelestialBoss.SHOCKWAVE_RADIUS + boss.getBbWidth() / 2;
            check(h, of(boss.runningFx(), Kind.POOL).stream().anyMatch(f -> f.spec().has(Fx2.SPREAD) && Math.abs(f.spec().width() - r) < 1e-4),
                    "its own ring of sunlight races out as far as the shockwave pushes");
        });
        clock.at(5 + SunHerald.PATCH_DELAY + 8, () -> {
            check(h, !boss.sunFireCells().isEmpty() || !boss.fallbackPatches().isEmpty(), "its patches kindled");
            Fx2.Handle heat = boss.heat();
            check(h, heat.running() && heat.spec().kind() == Kind.VOLUME && heat.spec().material() == Fx2.Material.LAVA, "the heat over its arena");
            List<Fx2.Handle> sheets = of(boss.runningFx(), Kind.POOL).stream().filter(f -> f.spec().ticks() == SunHerald.PATCH_TICKS).toList();
            check(h, !sheets.isEmpty(), "a sheet of sun fire's light over its patches");
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            List<BossFxPayload> got = new ArrayList<>();
            for (int i = mark; i < boss.fxSent().size(); i++) {
                if (boss.fxSent().get(i).player().equals(late.getUUID())) got.add(boss.fxSent().get(i).payload());
            }
            check(h, got.stream().anyMatch(m -> m.op() == BossFxPayload.START && m.id() == heat.id() && m.elapsed() > 0), "the late joiner got the heat");
            check(h, sheets.stream().allMatch(s -> got.stream().anyMatch(m -> m.id() == s.id() && m.elapsed() > 0)), "and every patch's sheet");
            h.getLevel().getServer().getPlayerList().remove(late);
            boss.discard();
            h.succeed();
        });
    }

    /**
     * The death leaves none of the fight's effects: killed while its supernova charges (its sphere of light and embers)
     * and its arena's heat burns, none of them runs on, and once its death is over its store is empty.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = "herald_fx_death", skyAccess = true)
    public static void deathLeavesNoEffects(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        SunHerald boss = herald(h, ON, 2, p);
        AstralSeraphTests.tracker(h, boss, p);
        BossAttack a = boss.attack("supernova");
        List<Fx2.Handle> before = new ArrayList<>();
        force(h, boss, a, p);
        h.runAfterDelay(START + 20, () -> {
            before.addAll(boss.runningFx());
            check(h, before.size() >= 2, "the charge's effects run: " + before.size());
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            check(h, before.stream().noneMatch(Fx2.Handle::running), "the death ended the fight's effects");
            CoreTests.eq(h, List.of(), boss.runFx(), "no attack effect left");
        });
        h.runAfterDelay(START + 24 + CelestialBoss.DEATH_TICKS, () -> {
            check(h, boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), boss.runningFx(), "its effects after its death");
            AstralSeraphTests.done(h, boss, p);
            AstralSeraphTests.clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }
}
