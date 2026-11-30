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
     * walks off sideways the beam turns after it and is re-drawn at its new angle (new beams, the old ones stopped).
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
            near(h, SunHerald.FLARE_HALF - SunHerald.PLAYER_HALF, Fx2Hits.beamRadius(strip, boss.flareStrip().age()), "the strip burns as wide as the line");
            check(h, first[0].spec().to().distanceTo(strip.to().add(0, SunHerald.FLARE_LOW - SunHerald.FLARE_STRIP, 0)) < 1e-3,
                    "the beam ends over the strip's end");
            p.teleportTo(p.getX() + 6, p.getY(), p.getZ()); // it walks off sideways
        });
        h.runAfterDelay(impact + 3, () -> check(h, dealt[0] > 0, "the flare burned the player standing in its line"));
        h.runAfterDelay(impact + 9, () -> {
            check(h, !first[0].running(), "the first beam was stopped as the flare turned");
            check(h, boss.flareBeam().running() && boss.flareBeam().id() != first[0].id(), "a new beam at its new angle");
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            check(h, !boss.flareBeam().running() && !boss.flareStrip().running(), "the beam went out with the flare");
            AstralSeraphTests.done(h, boss, p);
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
     * An eclipse pillar strikes what it draws: on its strike it has come down and stands full, its hit radius its circle's
     * less a player's half width; a player 0.1 inside the circle is struck, one 0.25 outside is not, one up a ladder 10
     * blocks over it is.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 40, batch = "herald_fx_core")
    public static void eclipsePillarStrikesWhatItDraws(GameTestHelper h) {
        Vec3 at = h.absoluteVec(new Vec3(7.5, 2, 7.5));
        Spec pillar = SunHerald.eclipsePillar(at);
        near(h, 1, Fx2Hits.beamReach(pillar, SunHerald.PILLAR_LEAD), "down on its strike");
        near(h, SunHerald.ECLIPSE_RADIUS - SunHerald.PLAYER_HALF, Fx2Hits.beamRadius(pillar, SunHerald.PILLAR_LEAD), "its hit radius");
        ServerPlayer in = Bosses2Tests.survivalPlayer(h, new Vec3(7.5 + SunHerald.ECLIPSE_RADIUS - 0.1, 2, 7.5));
        ServerPlayer out = Bosses2Tests.survivalPlayer(h, new Vec3(7.5, 2, 7.5 - SunHerald.ECLIPSE_RADIUS - 0.25));
        ServerPlayer up = Bosses2Tests.survivalPlayer(h, new Vec3(7.4, 12, 7.6));
        SunHerald boss = SunHeraldTests.herald(h, new BlockPos(14, 2, 14), 1);
        boss.setNoAi(true);
        h.runAfterDelay(2, () -> {
            List<LivingEntity> hit = boss.pillarTargets(pillar, SunHerald.PILLAR_LEAD);
            check(h, hit.contains(in) && hit.contains(up), "the players in its column are struck");
            check(h, !hit.contains(out), "the player outside its circle is not");
            AstralSeraphTests.done(h, boss, in, out, up);
            h.succeed();
        });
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
            check(h, of(fx, Kind.DOME).stream().anyMatch(f -> f.spec().material() == Fx2.Material.VOID && f.spec().has(Fx2.SPHERE)), "the moon's dark disc");
            check(h, of(fx, Kind.DOME).stream().anyMatch(f -> f.spec().material() == Fx2.Material.LIGHT && f.spec().has(Fx2.SPHERE)), "the corona round it");
            check(h, of(fx, Kind.VOLUME).stream().anyMatch(f -> f.spec().material() == Fx2.Material.VOID), "the darkening");
            check(h, of(fx, Kind.BEAM).stream().anyMatch(f -> f.spec().width() > 1), "the first strike's pillar of sunlight");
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
     * The supernova: a dome of light races out over its whole reach (a spreading dome, its foot glowing); a ray of its light
     * reaches the eyes of the player in the open (burned) and stops on the wall in front of the player behind it (spared).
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
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> fx = boss.runningFx();
            check(h, of(fx, Kind.DOME).stream().anyMatch(f -> f.spec().has(Fx2.SPREAD) && Math.abs(f.spec().width() - SunHerald.NOVA_REACH) < 1e-3),
                    "a shell of light racing out over its reach");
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
