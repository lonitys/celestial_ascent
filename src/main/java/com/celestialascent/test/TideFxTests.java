package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.titans.TideBubble;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The Tide Titan's real effects (Bosses 2.0 stage c, Fx 2.0): every move draws what it does, the effects start and stop
 * with their attack (a cut attack stops them, a finished one lets them run out, the death leaves none), a player who
 * comes along later gets the long ones, and where an effect's shape is the hit (the waves, the jet) the hit follows the
 * drawn shape: a wave hits as high as its drawn crest and no farther than its foot, the jet only where its water is.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TideFxTests {
    private TideFxTests() {}

    private static final int START = 65;
    private static final BlockPos TITAN_AT = new BlockPos(8, 1, 11);

    private static TideTitan titan(GameTestHelper h, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        TideTitan boss = Titans.TIDE_TITAN.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(TITAN_AT));
        boss.moveTo(pos.x, pos.y, pos.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    private static void target(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
    }

    /** Damage the boss dealt the player since the last reset (its health refilled every tick). */
    private static float[] tracker(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        return dealt;
    }

    private static void done(GameTestHelper h, CelestialBoss boss, ServerPlayer... players) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        CoreTests.clearWeather(h.getLevel());
    }

    private static List<Fx2.Handle> running(CelestialBoss boss, Kind kind) {
        return boss.runningFx().stream().filter(f -> f.spec().kind() == kind).toList();
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    /** A stone pillar {@code height} blocks high on the floor at (x, z) (relative); its top, where a player stands. */
    private static Vec3 pillar(GameTestHelper h, List<BlockPos> placed, int x, int z, int height) {
        for (int y = 2; y < 2 + height; y++) {
            BlockPos b = new BlockPos(x, y, z);
            h.setBlock(b, Blocks.STONE);
            placed.add(b);
        }
        return new Vec3(x + 0.5, 2 + height, z + 0.5);
    }

    private static void clear(GameTestHelper h, List<BlockPos> placed) {
        for (BlockPos b : placed) h.setBlock(b, Blocks.AIR);
    }

    // ------------------------------------------------------------------ the tidal wave

    /**
     * The tidal wave is a real wave rolling along its line: on its impact it runs (a wave from the line's second step to
     * its end, as wide as the zone, in the moving zone's life), and it outlives its attack to break; cut short, it stops.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_fx_wave")
    public static void tidalWaveRollsAndStopsWhenCut(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        TideTitan boss = titan(h, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack a = boss.attack("tidal_wave");
        int impact = START + 1 + a.impactTick();
        Fx2.Handle[] wave = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(impact + 1, () -> {
            List<Fx2.Handle> w = running(boss, Kind.WAVE);
            CoreTests.eq(h, 1, w.size(), "one wave rolls");
            wave[0] = w.getFirst();
            Spec s = wave[0].spec();
            CoreTests.eq(h, 3.0, (double) s.width(), "as wide as the zone");
            CoreTests.eq(h, a.activeTicks() - 2, s.ticks(), "its travel: the moving zone's life");
            check(h, s.height() >= TideTitan.WAVE_HEIGHT - 1e-4, "as high as the tidal wave: " + s.height());
            check(h, Math.abs(Fx2Hits.waveLength(s) - 1.1 * 11) < 1e-3, "from the second step to the line's end: " + Fx2Hits.waveLength(s));
        });
        h.runAfterDelay(impact + 4, () -> {
            boss.abortAttack();
            check(h, !wave[0].running(), "the cut attack stopped its wave");
            CoreTests.eq(h, List.of(), boss.runningFx(), "nothing of the cut attack runs on");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** A finished tidal wave lets its wave break: it runs on into the recovery and past the attack's end. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_fx_wave_end")
    public static void tidalWaveBreaksAfterItsAttack(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        TideTitan boss = titan(h, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack a = boss.attack("tidal_wave");
        Fx2.Handle[] wave = {null};
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 2 + a.impactTick(), () -> wave[0] = running(boss, Kind.WAVE).getFirst());
        h.runAfterDelay(START + a.duration() + 2, () -> {
            check(h, boss.currentAttack() != a, "the attack ended");
            check(h, wave[0].running(), "its wave still breaks after it");
        });
        h.runAfterDelay(START + 2 + a.impactTick() + Fx2Hits.life(wave[0] == null ? Fx2.wave(Vec3.ZERO, new Vec3(0, 0, 1), 1, 1, 11) : wave[0].spec()) + 1, () -> {
            check(h, !wave[0].running(), "and is gone after its life");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The tidal wave's hit follows the drawn crest ({@code Fx2Hits.waveHits}): a player on a 2-block pillar in its path
     * (under the crest, where a zone's own check stops) is hit; one on a 6-block pillar (over it) is not; one just past
     * the line's end (beyond its foot) is not. In a batch of its own (the pillars).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_fx_wave_hits")
    public static void tidalWaveHitsFollowItsCrest(GameTestHelper h) {
        List<BlockPos> placed = new ArrayList<>();
        Vec3 low = pillar(h, placed, 8, 5, 2), high = pillar(h, placed, 9, 6, 6);
        ServerPlayer onLow = Bosses2Tests.survivalPlayer(h, low), onHigh = Bosses2Tests.survivalPlayer(h, high);
        Vec3 titanAt = Vec3.atBottomCenterOf(TITAN_AT);
        ServerPlayer past = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, titanAt.z - 13.2 - 1.0));
        TideTitan boss = titan(h, 0);
        target(h, boss, past);
        AiRuleTests.idle(boss);
        float[] lowHurt = tracker(h, boss, onLow), highHurt = tracker(h, boss, onHigh), pastHurt = tracker(h, boss, past);
        BossAttack a = boss.attack("tidal_wave");
        h.runAfterDelay(START, () -> {
            lowHurt[0] = highHurt[0] = pastHurt[0] = 0;
            boss.forceAttack(a, past);
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            check(h, lowHurt[0] > 0, "the player on the 2-block pillar, under the crest, was hit");
            CoreTests.eq(h, 0f, highHurt[0], "damage to the player on the 6-block pillar, over the crest");
            CoreTests.eq(h, 0f, pastHurt[0], "damage to the player a block past the line's end");
            done(h, boss, onLow, onHigh, past);
            clear(h, placed);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the tsunami

    /**
     * The tsunami's wall reaches a player standing on a 3-block pillar in its path (its drawn crest stands over them; the
     * old band stopped 2.5 blocks up and missed them), and still spares the one flying over it; its wave is as wide as its
     * zone and travels the zone's path in the zone's life (its foot the zone's fill front).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 240, batch = "tide_fx_tsunami")
    public static void tsunamiReachesAPlayerOnAPillar(GameTestHelper h) {
        List<BlockPos> placed = new ArrayList<>();
        Vec3 top = pillar(h, placed, 9, 2, 3);
        ServerPlayer onPillar = Bosses2Tests.survivalPlayer(h, top);
        ServerPlayer flier = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 12, 3.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        onPillar.setOnGround(true);
        TideTitan boss = titan(h, 2);
        target(h, boss, onPillar);
        AiRuleTests.idle(boss);
        float[] hurt = tracker(h, boss, onPillar), flierHurt = tracker(h, boss, flier);
        BossAttack a = boss.attack("tsunami");
        h.onEachTick(() -> onPillar.setOnGround(true)); // a test player has no physics: it stands where it is put
        h.runAfterDelay(START, () -> {
            hurt[0] = flierHurt[0] = 0;
            boss.forceAttack(a, onPillar);
        });
        h.runAfterDelay(START + 2 + a.impactTick(), () -> {
            List<Fx2.Handle> w = running(boss, Kind.WAVE);
            CoreTests.eq(h, 1, w.size(), "the wall of water rolls");
            Spec s = w.getFirst().spec();
            CoreTests.eq(h, 10.5, (double) s.width(), "as wide as its zone");
            CoreTests.eq(h, 48, s.ticks(), "in the zone's life");
            check(h, Math.abs(Fx2Hits.waveLength(s) - 26.4) < 1e-3, "along the zone's path: " + Fx2Hits.waveLength(s));
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            check(h, hurt[0] > 0, "the player on the 3-block pillar under the wall was hit");
            CoreTests.eq(h, 0f, flierHurt[0], "damage to the player flying over it");
            done(h, boss, onPillar, flier);
            clear(h, placed);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the jet

    /**
     * {@code Fx2Hits.tubeHits}, which the jet's hits read: only between its tail and its head, within its reach of the
     * jet's path (an arcing jet followed along its arc, not its chord). Golden: a 20-block jet over 40 ticks.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "tide_fx_tube")
    public static void tubeHitsFollowTheJet(GameTestHelper h) {
        Vec3 a = new Vec3(0, 64, 0), b = new Vec3(0, 64, 20);
        Spec jet = Fx2.tube(a, b, 0.4, 40).inner(0.8).seed(5);
        AABB near = box(0, 63.5, 5), far = box(0, 63.5, 15), end = box(0, 63.5, 19.5);
        check(h, Fx2Hits.tubeHits(jet, 4, near, 1.8) && !Fx2Hits.tubeHits(jet, 4, far, 1.8), "at t 4 its head is halfway: near hit, far not");
        check(h, Fx2Hits.tubeHits(jet, 8, end, 1.8), "at t 8 its head has landed: its end is hit");
        check(h, !Fx2Hits.tubeHits(jet, 0, near, 1.8), "nothing before it leaves");
        check(h, Fx2Hits.tubeHits(jet, 20, box(1.4, 63.5, 10), 1.8) && !Fx2Hits.tubeHits(jet, 20, box(2.4, 63.5, 10), 1.8),
                "its reach: 1.4 to the side hit, 2.4 not");
        check(h, !Fx2Hits.tubeHits(jet, 37, near, 1.8) && Fx2Hits.tubeHits(jet, 37, far, 1.8), "at t 37 its tail has passed the near box");
        check(h, !Fx2Hits.tubeHits(jet, 40, end, 1.8), "nothing once it is gone");
        Spec arc = Fx2.tube(a, b, 0.4, 40).height(4).seed(5);
        check(h, Fx2Hits.tubeHits(arc, 20, box(0, 67.5, 10), 0.8), "an arcing jet: its arc's top is hit");
        check(h, !Fx2Hits.tubeHits(arc, 20, box(0, 63, 10), 0.8), "not its chord under it");
        boolean threw = false;
        try {
            Fx2Hits.tubeHits(Fx2.pool(a, 3, 20), 5, near, 1);
        } catch (IllegalArgumentException e) {
            threw = true;
        }
        check(h, threw, "only a tube");
        h.succeed();
    }

    /** A standing player's box (0.6 wide, 1.8 high) with its feet at (x, y, z). */
    private static AABB box(double x, double y, double z) {
        return new AABB(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3);
    }

    /**
     * The water_jet draws its tube from the trident to the line's end, its head landing as the hits begin (it left
     * {@link TideTitan#JET_LEAD} ticks before the impact), a splash pool where it lands; both stop when the attack is cut.
     * Its hits land on a player in its line ({@code Fx2Hits.tubeHits}).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_fx_jet")
    public static void jetIsATubeThatHits(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        TideTitan boss = titan(h, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        BossAttack a = boss.attack("water_jet");
        int impact = START + 1 + a.impactTick();
        h.runAfterDelay(START, () -> {
            dealt[0] = 0;
            boss.forceAttack(a, p);
        });
        h.runAfterDelay(impact - 2, () -> CoreTests.eq(h, 1, running(boss, Kind.TUBE).size(), "the jet leaves the trident before the impact"));
        h.runAfterDelay(impact + 2, () -> {
            Fx2.Handle jet = running(boss, Kind.TUBE).getFirst();
            check(h, Fx2Hits.tubeHead(jet.spec(), jet.age()) >= 1, "its head has landed as the hits begin: " + Fx2Hits.tubeHead(jet.spec(), jet.age()));
            CoreTests.eq(h, 1, running(boss, Kind.POOL).size(), "a splash pool where it lands");
            check(h, dealt[0] > 0, "the player in its line was hit");
        });
        h.runAfterDelay(impact + 6, () -> {
            List<Fx2.Handle> fx = boss.runningFx();
            boss.abortAttack();
            check(h, fx.stream().noneMatch(Fx2.Handle::running), "the cut jet stopped its tube and pool");
            done(h, boss, p);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the whirlpool, the bubble, the tide

    /**
     * The whirlpool is drawn from its windup (a whirlpool as wide as its reach, its eye as wide as the eye that stings),
     * runs through its channel and closes in the recovery; cut short (a stagger, here an abort) it stops at once.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_fx_whirl")
    public static void whirlpoolOpensWithItsWindupAndStopsWhenCut(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        TideTitan boss = titan(h, 0);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack a = boss.attack("whirlpool");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 2, () -> {
            List<Fx2.Handle> f = running(boss, Kind.FUNNEL);
            CoreTests.eq(h, 1, f.size(), "the whirlpool opens with the windup");
            Spec s = f.getFirst().spec();
            check(h, s.has(Fx2.VORTEX), "a whirlpool");
            CoreTests.eq(h, 14.0, (double) s.width(), "as wide as its reach");
            CoreTests.eq(h, 3.5, (double) s.inner(), "its eye the eye that stings");
        });
        h.runAfterDelay(START + 1 + a.impactTick() + 20, () -> {
            Fx2.Handle f = running(boss, Kind.FUNNEL).getFirst();
            boss.abortAttack();
            check(h, !f.running(), "the cut whirlpool stopped");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The bubble is a sphere of water round its creature, stopped the moment it pops (a player's blow). */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_fx_bubble")
    public static void bubbleIsASphereThatPops(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        TideTitan boss = titan(h, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack a = boss.attack("bubble_prison");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 3 + a.impactTick(), () -> {
            CoreTests.eq(h, 1, boss.bubbles().size(), "it trapped the player");
            List<Fx2.Handle> d = running(boss, Kind.DOME);
            CoreTests.eq(h, 1, d.size(), "a bubble of water round it");
            Spec s = d.getFirst().spec();
            check(h, s.has(Fx2.SPHERE), "a whole sphere");
            TideBubble b = boss.bubbles().getFirst();
            AABB hold = b.getBoundingBox();
            check(h, s.width() > hold.getXsize() / 2 && s.height() >= hold.getYsize() / 2, "round the box that holds it");
            b.pop();
            check(h, !d.getFirst().running(), "the popped bubble's water stopped");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The rising tide's surface: as its water rises an animated pool lies on it (as wide as the tide, on the water's top),
     * and a surge of churned water races out; when the tide drains the surface goes with it. In stage 3 the sea storm's
     * rain stands over the arena. A player who starts tracking the titan later gets the long ones (the tide's surface,
     * the rain) with the ticks they have run. In a batch of its own (the tide).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "tide_fx_tide")
    public static void tideSurfaceAndStormReachLateJoiners(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        TideTitan boss = titan(h, 2);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack a = boss.attack("rising_tide");
        int impact = START + 1 + a.impactTick();
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(impact + TideTitan.TIDE_LAYER_DELAY + 2, () -> {
            check(h, boss.hasTide(), "the tide stands");
            List<Fx2.Handle> surface = running(boss, Kind.POOL).stream() // the surge rings are rings (inner > 0)
                    .filter(f -> f.spec().inner() == 0 && f.spec().width() > 4.5).toList();
            CoreTests.eq(h, 1, surface.size(), "one surface on the tide (the second layer's took over the first's)");
            double r = surface.getFirst().spec().width();
            int layer = (int) Math.floor(surface.getFirst().spec().from().y - 0.9 + 1e-6);
            check(h, r <= TideTitan.TIDE_RADIUS + 0.4 + 1e-4 && boss.tideReef().stream().filter(w -> w.getY() == layer).allMatch(w -> Math.hypot(w.getX() + 0.5
                    - surface.getFirst().spec().from().x, w.getZ() + 0.5 - surface.getFirst().spec().from().z) >= r + 0.5),
                    "inside its reef wall everywhere: radius " + r);
            Vec3 c = surface.getFirst().spec().from();
            check(h, h.getLevel().getFluidState(BlockPos.containing(c.x, c.y - 0.5, c.z)).isSource()
                    && !h.getLevel().getFluidState(BlockPos.containing(c.x, c.y + 0.3, c.z)).isSource(), "on the water's top: " + c);
            List<Fx2.Handle> rain = running(boss, Kind.VOLUME);
            CoreTests.eq(h, 1, rain.size(), "the stage-3 sea storm's rain");
            CoreTests.eq(h, Fx2.Material.WATER, rain.getFirst().spec().material(), "rain");
            // a player who starts tracking the titan now gets both, with the ticks they have run
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            List<BossFxPayload> got = new ArrayList<>();
            for (int i = mark; i < boss.fxSent().size(); i++) {
                if (boss.fxSent().get(i).player().equals(late.getUUID())) got.add(boss.fxSent().get(i).payload());
            }
            check(h, got.stream().anyMatch(m -> m.op() == BossFxPayload.START && m.id() == surface.getFirst().id() && m.elapsed() > 0),
                    "the late joiner got the tide's surface, part run: " + got);
            check(h, got.stream().anyMatch(m -> m.op() == BossFxPayload.START && m.id() == rain.getFirst().id()), "and the rain");
            h.getLevel().getServer().getPlayerList().remove(late);
            boss.drainTideForTests();
            check(h, !surface.getFirst().running(), "the drained tide's surface went with it");
            done(h, boss, p);
            h.succeed();
        });
    }

    /** The death leaves nothing running: the attack's effects, the tide's surface and the storm end, and so do the death's own. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 340, batch = "tide_fx_death")
    public static void deathLeavesNoEffects(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        TideTitan boss = titan(h, 2);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        BossAttack a = boss.attack("whirlpool");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p));
        h.runAfterDelay(START + 1 + a.impactTick() + 5, () -> {
            check(h, !boss.runningFx().isEmpty(), "effects run");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            check(h, boss.runningFx().stream().noneMatch(f -> f.spec().kind() == Kind.FUNNEL || f.spec().kind() == Kind.VOLUME),
                    "the death ended the whirlpool and the storm");
        });
        h.runAfterDelay(START + 1 + a.impactTick() + 5 + CelestialBoss.DEATH_TICKS + 6, () -> {
            check(h, boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, List.of(), boss.runningFx(), "the store is empty after the death");
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p);
            for (var d : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, boss.getBoundingBox().inflate(32))) d.discard();
            for (var o : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, boss.getBoundingBox().inflate(32))) o.discard();
            h.succeed();
        });
    }

    /**
     * Its own stage-change burst: as the TRANSITION begins a ring of churned water races out from just outside its body
     * (the framework's dust ring is not used), and the stage-3 change brings the sea storm.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "tide_fx_stage")
    public static void stageChangeHasItsOwnBurst(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan boss = titan(h, 1);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        tracker(h, boss, p);
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        h.runAfterDelay(START + 2, () -> {
            check(h, boss.phase() == 2, "stage 3 began");
            double r = boss.getBbWidth() / 2 * boss.stageSize() + 3.2;
            check(h, running(boss, Kind.POOL).stream().anyMatch(f -> Math.abs(f.spec().width() - r) < 1e-3 && f.spec().inner() > 0),
                    "a ring of water races out from its feet: " + boss.runningFx().stream().map(Fx2.Handle::spec).toList());
            CoreTests.eq(h, 1, running(boss, Kind.VOLUME).size(), "the sea storm");
            done(h, boss, p);
            for (var m : h.getLevel().getEntitiesOfClass(com.celestialascent.titans.BrineCrawler.class, boss.getBoundingBox().inflate(24))) m.discard();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the waves' crests as drawn

    /**
     * The tsunami's drawn crest at the middle of its wall (what its hit reaches): it builds up while it travels and stands
     * over a player's head mid-way, so a player on a pillar there is under it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "tide_fx_tube")
    public static void tsunamiCrestBuildsIntoAWall(GameTestHelper h) {
        Spec s = Fx2.wave(new Vec3(0, 64, 0), new Vec3(0, 64, 26.4), 10.5, TideTitan.TSUNAMI_HEIGHT, 48).seed(77);
        double[] ts = {6, 18, 30, 42, 48};
        double prev = -1;
        for (double t : ts) {
            double top = Fx2Shapes.waveCrestTop(s, t, 0.5);
            check(h, top > 0 && top < TideTitan.TSUNAMI_HEIGHT * 1.7, "the crest at t=" + t + ": " + top);
            if (t <= 30) check(h, top > prev, "it builds up while it travels: " + top + " after " + prev);
            prev = top;
        }
        check(h, Fx2Shapes.waveCrestTop(s, 30, 0.5) > 3.5, "a wall over a player's head mid-way: " + Fx2Shapes.waveCrestTop(s, 30, 0.5));
        h.succeed();
    }
}
