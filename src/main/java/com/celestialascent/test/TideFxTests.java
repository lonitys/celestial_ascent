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

    /** The titan's running effects of one kind, its ambient accents left out. */
    private static List<Fx2.Handle> running(CelestialBoss boss, Kind kind) {
        return attackFx(boss).stream().filter(f -> f.spec().kind() == kind).toList();
    }

    /** The titan's running effects but its ambient accents (drips). */
    private static List<Fx2.Handle> attackFx(CelestialBoss boss) {
        return boss.runningFx().stream().filter(f -> !TideTitan.accent(f.spec())).toList();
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

    /** Whether a point lies on the ground: a block under it, open air over it. */
    private static boolean onTheGround(GameTestHelper h, Vec3 at) {
        return !h.getLevel().getBlockState(BlockPos.containing(at.x, at.y - 0.3, at.z)).isAir()
                && h.getLevel().getBlockState(BlockPos.containing(at.x, at.y + 0.3, at.z)).isAir();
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
            CoreTests.eq(h, List.of(), attackFx(boss), "nothing of the cut attack runs on");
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
     * The tidal wave's hit follows the drawn crest ({@code Fx2Hits.waveHits}) of the wave as it was sent (its seed picked,
     * {@code handle.spec()}: the crest varies along it by the seed, so a hit reading another seed's crest would reach
     * other heights): the hit's spec is the drawn one; a player on a 1-block pillar in its path is under the crest
     * whatever its seed and is hit; one on a 6-block pillar is over any crest it can draw (its envelope, 1.7 times its
     * height) and is not; one just past the line's end (beyond its foot) is not. In a batch of its own (the pillars).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_fx_wave_hits")
    public static void tidalWaveHitsFollowItsCrest(GameTestHelper h) {
        List<BlockPos> placed = new ArrayList<>();
        Vec3 low = pillar(h, placed, 8, 5, 1), high = pillar(h, placed, 9, 6, 6);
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
        h.runAfterDelay(START + 3 + a.impactTick(), () -> {
            Fx2.Handle wave = running(boss, Kind.WAVE).getFirst();
            check(h, wave.spec().seed() != 0, "the wave was sent with its own seed");
            CoreTests.eq(h, wave.spec(), boss.waveHitSpec(), "the hit reads the wave as it was sent");
            check(h, TideTitan.WAVE_HEIGHT * 1.7 + 0.25 < 6, "6 blocks is over any crest it can draw");
        });
        h.runAfterDelay(START + a.duration() + 2, () -> {
            check(h, lowHurt[0] > 0, "the player on the 1-block pillar, under the crest, was hit");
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
            CoreTests.eq(h, TideTitan.TSUNAMI_PREROLL + 48, s.ticks(), "pre-rolled, then the zone's life");
            check(h, Math.abs(Fx2Hits.waveLength(s) - 0.55 * (TideTitan.TSUNAMI_PREROLL + 48)) < 1e-3,
                    "its path the zone's and the pre-roll's behind the titan: " + Fx2Hits.waveLength(s));
            CoreTests.eq(h, s, boss.waveHitSpec(), "the hit reads the wave as it was sent");
            // its foot on the titan at the impact: TSUNAMI_PREROLL ticks into its path then (this is 1 tick after it)
            CoreTests.eq(h, TideTitan.TSUNAMI_PREROLL + 1, w.getFirst().age(), "its age a tick after the impact");
            Vec3 foot = Fx2Hits.waveFrontPoint(s, TideTitan.TSUNAMI_PREROLL), origin = h.absoluteVec(Vec3.atBottomCenterOf(TITAN_AT));
            check(h, Math.hypot(foot.x - origin.x, foot.z - origin.z) < 1e-3, "its foot at the titan on the impact: " + foot);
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
            int lead = TideTitan.jetLead(jet.spec());
            CoreTests.eq(h, TideTitan.JET_LEAD, lead, "it left the trident as long before the impact as its head takes to land");
            check(h, Fx2Hits.tubeHead(jet.spec(), lead) >= 1 && Fx2Hits.tubeTail(jet.spec(), lead + a.activeTicks() - 1) == 0,
                    "landed at the first hit, its tail still at the trident on the last");
            check(h, jet.spec().height() > 0, "a stream arcing over its line");
            CoreTests.eq(h, 1L, running(boss, Kind.POOL).stream().filter(f -> f.spec().inner() == 0).count(), "a splash pool where it lands");
            check(h, dealt[0] > 0, "the player in its line was hit");
        });
        h.runAfterDelay(impact + 6, () -> {
            List<Fx2.Handle> fx = attackFx(boss);
            boss.abortAttack();
            check(h, fx.stream().noneMatch(Fx2.Handle::running), "the cut jet stopped its tube and pool");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The jet hits only where its water is: with its tube stopped before the first hit (no water drawn), the player in
     * its zone takes nothing on the impact or the next hit; without that gate the zone alone would hit them.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_fx_jet_gate")
    public static void stoppedJetHitsNobody(GameTestHelper h) {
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
        h.runAfterDelay(impact - 1, () -> {
            Fx2.Handle jet = boss.jetFx();
            check(h, jet != null && jet.running(), "the jet stands before the impact");
            jet.stop();
        });
        h.runAfterDelay(impact + TideTitan.JET_EVERY + 2, () -> {
            check(h, boss.currentAttack() == a, "the jet attack still runs");
            CoreTests.eq(h, 0f, dealt[0], "damage from a jet with no water");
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

    // ------------------------------------------------------------------ the storm's place and the accent

    /**
     * The stage-3 sea storm stays over the fight: it is centred where the titan stands, stays put while the titan is
     * less than {@link TideTitan#STORM_MOVE} from its middle, and once the titan is farther it moves to it (a new storm,
     * started already full, the old one stopped). The titan here has no AI, so it stands where it is put, and it drips
     * no accents (checked too).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_fx_storm")
    public static void seaStormFollowsTheFight(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        TideTitan boss = titan(h, 2);
        boss.setNoAi(true);
        boolean[] dripped = {false};
        h.onEachTick(() -> {
            if (boss.runningFx().stream().anyMatch(f -> TideTitan.accent(f.spec()))) dripped[0] = true;
        });
        Fx2.Handle[] first = {Fx2.Handle.NONE};
        h.runAfterDelay(30, () -> {
            first[0] = boss.seaStormFx();
            check(h, first[0].running(), "stage 3 has its sea storm");
            Spec s = first[0].spec();
            check(h, Math.abs(s.width() - TideTitan.STORM_RADIUS) < 1e-3, "as wide as the fight: " + s.width());
            check(h, Math.hypot(s.from().x - boss.getX(), s.from().z - boss.getZ()) < 0.5, "centred where the titan stands: " + s.from());
            Vec3 near = h.absoluteVec(new Vec3(12.5, 2, 14.5)); // 5 blocks from its middle
            boss.moveTo(near.x, near.y, near.z, 0, 0);
        });
        h.runAfterDelay(55, () -> {
            check(h, boss.seaStormFx() == first[0] && first[0].running(), "5 blocks away it stays put");
            Vec3 far = h.absoluteVec(new Vec3(1.5, 2, 2.5)); // 11.4 blocks from its middle, past STORM_MOVE
            boss.moveTo(far.x, far.y, far.z, 0, 0);
        });
        h.runAfterDelay(80, () -> {
            Fx2.Handle now = boss.seaStormFx();
            check(h, now != first[0] && now.running() && !first[0].running(), "past STORM_MOVE it moves: a new storm, the old one stopped");
            check(h, Math.hypot(now.spec().from().x - boss.getX(), now.spec().from().z - boss.getZ()) < 0.5,
                    "round the titan again: " + now.spec().from());
            check(h, now.age() >= 12, "started already full (TideTitan.STORM_FULL), not thin: age " + now.age());
            CoreTests.eq(h, 1, running(boss, Kind.VOLUME).size(), "one storm at a time");
            check(h, !dripped[0], "a titan without AI drips no accents");
            done(h, boss, p);
            h.succeed();
        });
    }

    /**
     * Its ambient accent: outside its scenes it drips water every {@link TideTitan#ACCENT_EVERY} ticks, a thin stream
     * from its body down to the ground and a small splash ring where it lands; once it has no AI (the showcase's and the
     * tests' stand-ins) no new drip starts.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "tide_fx_accent")
    public static void dripsBetweenItsMoves(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        TideTitan boss = titan(h, 0);
        Vec3 on = h.absoluteVec(new Vec3(8.5, 2, 11.5)); // on the floor's top, where a player stands
        boss.moveTo(on.x, on.y, on.z, 0, 0);
        AiRuleTests.idle(boss);
        java.util.Map<Integer, Integer> seen = new java.util.HashMap<>(); // accent id -> test tick first seen
        int[] tick = {0}, streams = {0}, splashes = {0};
        h.onEachTick(() -> {
            tick[0]++;
            if (!boss.isAlive()) return;
            for (Fx2.Handle f : boss.runningFx()) {
                Spec s = f.spec();
                if (!TideTitan.accent(s) || seen.putIfAbsent(f.id(), tick[0]) != null) continue;
                if (s.kind() == Kind.TUBE) {
                    streams[0]++;
                    check(h, s.from().y - boss.getY() > boss.getBbHeight() * 0.4 && s.from().y > s.to().y + 0.6 && onTheGround(h, s.to()),
                            "a stream from its body down to the ground: " + s.from() + " to " + s.to() + " (feet at " + boss.getY() + ")");
                } else {
                    splashes[0]++;
                    check(h, onTheGround(h, s.from()), "the splash on the ground: " + s.from());
                }
            }
        });
        h.runAfterDelay(60, () -> {
            check(h, streams[0] >= 2 && splashes[0] >= 2, "it dripped every " + TideTitan.ACCENT_EVERY + " ticks: "
                    + streams[0] + " streams, " + splashes[0] + " splashes");
            boss.setNoAi(true);
        });
        h.runAfterDelay(130, () -> {
            check(h, seen.values().stream().noneMatch(t -> t > 62), "without AI no new drip: " + seen);
            done(h, boss, p);
            h.succeed();
        });
    }
}
