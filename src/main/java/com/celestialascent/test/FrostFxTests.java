package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossFxPayload;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2.Kind;
import com.celestialascent.core.Fx2.Material;
import com.celestialascent.core.Fx2.Spec;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The Frost Titan's real effects (Bosses 2.0 stage c, Fx 2.0): the blizzard is a volume of driven snow over its reach
 * with a frost sheet under it, the breath a jet of ice crystals in a mist of snow, the glacier walls and the stage-3 spikes
 * crystal ice that shatter bursts into shards, absolute zero diamond dust and frost with crystals closing in on the still
 * zones and the frozen encased; each starts and stops with its attack (a cut attack stops it, the death leaves none), the
 * long ones reach a player who comes along later, and the stage change has its own gust of snow.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FrostFxTests {
    private FrostFxTests() {}

    private static final int START = 65;
    private static final BlockPos TITAN_AT = new BlockPos(8, 1, 11);
    private static final Vec3 MID = new Vec3(8.5, 2, 6.5), FAR = new Vec3(8.5, 2, 3.5);

    private static FrostTitan titan(GameTestHelper h, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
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
            p.setHealth(p.getMaxHealth());
        });
    }

    private static void done(GameTestHelper h, CelestialBoss boss, ServerPlayer... players) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        CoreTests.clearWeather(h.getLevel());
    }

    /** The titan's running effects of one kind and material, its ambient accents left out. */
    private static List<Fx2.Handle> running(CelestialBoss boss, Kind kind, Material material) {
        return attackFx(boss).stream().filter(f -> f.spec().kind() == kind && f.spec().material() == material).toList();
    }

    /** The titan's running effects but its ambient accents (shards off its crown). */
    private static List<Fx2.Handle> attackFx(CelestialBoss boss) {
        return boss.runningFx().stream().filter(f -> !FrostTitan.accent(f.spec())).toList();
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    /** Whether a point lies on the ground: a block under it, open air over it. */
    private static boolean onTheGround(GameTestHelper h, Vec3 at) {
        return !h.getLevel().getBlockState(BlockPos.containing(at.x, at.y - 0.3, at.z)).isAir()
                && h.getLevel().getBlockState(BlockPos.containing(at.x, at.y + 0.3, at.z)).isAir();
    }

    /** A titan in {@code phase} with a survival player at {@code at}, idle until the test forces something. */
    private static FrostTitan setUp(GameTestHelper h, int phase, Vec3 at, ServerPlayer[] player) {
        player[0] = Bosses2Tests.survivalPlayer(h, at);
        FrostTitan boss = titan(h, phase);
        target(h, boss, player[0]);
        AiRuleTests.idle(boss);
        return boss;
    }

    // ------------------------------------------------------------------ the blizzard

    /**
     * The blizzard is a volume of driven snow over its whole reach, building through the windup (it is drawn from its
     * start), with a frost sheet creeping out under it from the impact; cut short, both stop at once.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "frost_fx_blizzard")
    public static void blizzardIsAVolumeThatStopsWhenCut(GameTestHelper h) {
        ServerPlayer[] p = {null};
        FrostTitan boss = setUp(h, 1, MID, p);
        BossAttack a = boss.attack("blizzard");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p[0]));
        h.runAfterDelay(START + 2, () -> {
            List<Fx2.Handle> v = running(boss, Kind.VOLUME, Material.ICE);
            CoreTests.eq(h, 1, v.size(), "a blizzard from the windup on");
            Spec s = v.getFirst().spec();
            CoreTests.eq(h, 14.0, (double) s.width(), "over its reach");
            check(h, Fx2Shapes.volumeWind(s).length() > 0.5, "driven by an 11 blocks a second wind: " + Fx2Shapes.volumeWind(s) + " a tick");
            check(h, Fx2Hits.life(s) >= a.impactTick() + a.activeTicks(), "through its whole storm");
        });
        h.runAfterDelay(START + 3 + a.impactTick(), () -> CoreTests.eq(h, 1, running(boss, Kind.POOL, Material.ICE).size(),
                "a frost sheet under it from the impact"));
        h.runAfterDelay(START + 3 + a.impactTick() + 10, () -> {
            List<Fx2.Handle> fx = attackFx(boss);
            boss.abortAttack();
            check(h, fx.stream().noneMatch(Fx2.Handle::running), "the cut blizzard stopped its snow and frost");
            done(h, boss, p[0]);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the frost breath

    /**
     * The frost breath is a jet of ice crystals from the mouth, its head landing as the hits begin (it left
     * {@link FrostTitan#BREATH_LEAD} ticks before), in a mist of driven snow along the cone, a frost sheet under it; cut
     * short, all of it stops.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "frost_fx_breath")
    public static void breathIsAJetOfIce(GameTestHelper h) {
        ServerPlayer[] p = {null};
        FrostTitan boss = setUp(h, 0, MID, p);
        BossAttack a = boss.attack("frost_breath");
        int impact = START + 1 + a.impactTick();
        h.runAfterDelay(START, () -> boss.forceAttack(a, p[0]));
        h.runAfterDelay(impact - 2, () -> CoreTests.eq(h, 1, running(boss, Kind.TUBE, Material.ICE).size(), "the jet leaves the mouth before the impact"));
        h.runAfterDelay(impact + 2, () -> {
            Fx2.Handle jet = running(boss, Kind.TUBE, Material.ICE).getFirst();
            check(h, Fx2Hits.tubeHead(jet.spec(), jet.age()) >= 1, "its head has landed as the hits begin");
            check(h, jet.spec().inner() > jet.spec().width(), "it widens as it goes");
            CoreTests.eq(h, 1, running(boss, Kind.VOLUME, Material.ICE).size(), "a mist of snow along the cone");
            CoreTests.eq(h, 1, running(boss, Kind.POOL, Material.ICE).size(), "a frost sheet under it");
        });
        h.runAfterDelay(impact + 8, () -> {
            List<Fx2.Handle> fx = attackFx(boss);
            boss.abortAttack();
            check(h, fx.stream().noneMatch(Fx2.Handle::running), "the cut breath stopped its jet, mist and frost");
            done(h, boss, p[0]);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ frost: walls, spikes, shatter

    /**
     * The glacier walls grow crystals over their blocks (a crystal ice wall along each, for the wall's life), which a
     * player who comes along later gets with the ticks they have run; shatter (stage 3) stops them and bursts the frost
     * into ice shards, and nothing of the frost is left.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 260, batch = "frost_fx_walls")
    public static void glacierCrystalsShatterIntoShards(GameTestHelper h) {
        ServerPlayer[] p = {null};
        FrostTitan boss = setUp(h, 2, FAR, p);
        BossAttack walls = boss.attack("glacier_wall"), shatter = boss.attack("shatter");
        int afterWalls = START + walls.duration() + 2;
        h.runAfterDelay(START, () -> boss.forceAttack(walls, p[0]));
        List<Fx2.Handle> crystals = new ArrayList<>();
        h.runAfterDelay(afterWalls, () -> {
            crystals.addAll(running(boss, Kind.WALL, Material.ICE));
            CoreTests.eq(h, 3, crystals.size(), "crystals over each of the three walls (or the frost line standing for it)");
            check(h, crystals.stream().allMatch(c -> c.spec().ticks() == FrostTitan.WALL_TICKS || c.spec().ticks() == FrostTitan.WALL_FALLBACK_TICKS),
                    "for the wall's life");
            ServerPlayer late = h.makeMockServerPlayerInLevel();
            int mark = boss.fxSent().size();
            boss.startSeenByPlayer(late);
            long got = boss.fxSent().subList(mark, boss.fxSent().size()).stream().filter(sent -> sent.player().equals(late.getUUID())
                    && sent.payload().op() == BossFxPayload.START && crystals.stream().anyMatch(c -> c.id() == sent.payload().id())
                    && sent.payload().elapsed() > 0).count();
            CoreTests.eq(h, 3L, got, "a late joiner gets the walls' crystals, part run");
            h.getLevel().getServer().getPlayerList().remove(late);
            check(h, boss.hasFrost(), "frost stands");
            boss.forceAttack(shatter, p[0]);
        });
        h.runAfterDelay(afterWalls + 2 + shatter.impactTick(), () -> {
            check(h, crystals.stream().noneMatch(Fx2.Handle::running), "shatter stopped the crystals");
            check(h, !running(boss, Kind.DEBRIS, Material.ICE).isEmpty(), "and burst the frost into ice shards");
            check(h, !boss.hasFrost(), "no frost left");
            done(h, boss, p[0]);
            h.succeed();
        });
    }

    /**
     * The ice spikes race out as clusters of crystal ice (a crystal wall over each pair of segments); before stage 3 they
     * sink within the attack's time, in stage 3 they linger as frost for {@link FrostTitan#SPIKE_LINGER} ticks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "frost_fx_spikes")
    public static void iceSpikesAreCrystals(GameTestHelper h) {
        ServerPlayer[] p = {null}, q = {null};
        FrostTitan early = setUp(h, 0, FAR, p);
        BossAttack a = early.attack("ice_spikes");
        h.runAfterDelay(START, () -> early.forceAttack(a, p[0]));
        h.runAfterDelay(START + 1 + a.impactTick() + a.activeTicks(), () -> {
            List<Fx2.Handle> w = running(early, Kind.WALL, Material.ICE);
            CoreTests.eq(h, 6, w.size(), "six clusters of crystals along the line");
            check(h, w.stream().allMatch(c -> c.spec().ticks() < FrostTitan.SPIKE_LINGER), "sinking soon before stage 3");
            done(h, early, p[0]);
            FrostTitan late = setUp(h, 2, FAR, q);
            h.runAfterDelay(5, () -> late.forceAttack(late.attack("ice_spikes"), q[0]));
            h.runAfterDelay(6 + a.impactTick() + a.activeTicks(), () -> {
                List<Fx2.Handle> f = running(late, Kind.WALL, Material.ICE);
                CoreTests.eq(h, 6, f.size(), "six clusters in stage 3 too");
                check(h, f.stream().allMatch(c -> c.spec().ticks() == FrostTitan.SPIKE_LINGER), "lingering as frost");
                check(h, late.hasFrost(), "frost for shatter");
                done(h, late, q[0]);
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ absolute zero

    /**
     * absolute_zero: diamond dust over its whole reach and a frost sheet round the titan; crystals close in round each
     * still zone; a player who stays in its zone at a check is encased in crystal ice.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "frost_fx_zero")
    public static void absoluteZeroFreezesTheAir(GameTestHelper h) {
        ServerPlayer[] p = {null};
        FrostTitan boss = setUp(h, 2, MID, p);
        BossAttack a = boss.attack("absolute_zero");
        h.runAfterDelay(START, () -> boss.forceAttack(a, p[0]));
        h.runAfterDelay(START + 2, () -> {
            List<Fx2.Handle> dust = running(boss, Kind.VOLUME, Material.ICE);
            CoreTests.eq(h, 1, dust.size(), "diamond dust");
            check(h, dust.getFirst().spec().width() >= 23.9, "over its whole reach");
            CoreTests.eq(h, (long) FrostTitan.STILL_CLUSTERS, running(boss, Kind.WALL, Material.ICE).stream()
                    .filter(f -> f.spec().ticks() == boss.attack("absolute_zero").impactTick()).count(),
                    "crystal clusters closing in round the still zone, living until its check");
            check(h, running(boss, Kind.POOL, Material.ICE).stream().anyMatch(f -> f.spec().inner() == 0
                    && Math.abs(f.spec().width() - FrostTitan.ZERO_FROST) < 1e-4), "a frost sheet round the titan");
        });
        h.runAfterDelay(START + 3 + a.impactTick(), () -> CoreTests.eq(h, 1, running(boss, Kind.DOME, Material.ICE).size(),
                "the player who stayed is encased in ice"));
        h.runAfterDelay(START + a.duration() + 2, () -> {
            done(h, boss, p[0]);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ scenes

    /** The death leaves nothing running once it is over: the storm's effects end with it, and so do the death's own shards. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "frost_fx_death")
    public static void deathLeavesNoEffects(GameTestHelper h) {
        ServerPlayer[] p = {null};
        FrostTitan boss = setUp(h, 1, MID, p);
        BossAttack a = boss.attack("blizzard");
        int[] shardsAt = {-1};
        h.onEachTick(() -> {
            if (shardsAt[0] < 0 && boss.isDeadOrDying() && !boss.isRemoved() && running(boss, Kind.DEBRIS, Material.ICE).stream()
                    .anyMatch(f -> Fx2Shapes.debrisCount(f.spec()) == FrostTitan.DEATH_SHARDS)) shardsAt[0] = boss.deathTime;
        });
        h.runAfterDelay(START, () -> boss.forceAttack(a, p[0]));
        h.runAfterDelay(START + 3 + a.impactTick(), () -> {
            check(h, !attackFx(boss).isEmpty(), "the storm runs");
            boss.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            check(h, running(boss, Kind.VOLUME, Material.ICE).isEmpty(), "the death ended the blizzard");
        });
        h.runAfterDelay(START + 3 + a.impactTick() + CelestialBoss.DEATH_TICKS + 6, () -> {
            check(h, boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, boss.deathShatterTick(), shardsAt[0], "its shards burst on the shatter's tick");
            CoreTests.eq(h, List.of(), boss.runningFx(), "the store is empty after the death");
            AiRuleTests.unpin(boss);
            h.getLevel().getServer().getPlayerList().remove(p[0]);
            for (var d : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, boss.getBoundingBox().inflate(32))) d.discard();
            for (var o : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, boss.getBoundingBox().inflate(32))) o.discard();
            h.succeed();
        });
    }

    /**
     * Its own stage-change burst: as the TRANSITION begins a gust of snow whirls up round it (a volume hollow over its body,
     * so the body stays in view) and a ring of frost bursts out just outside it; the framework's dust ring is not used.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "frost_fx_stage")
    public static void stageChangeHasItsOwnGust(GameTestHelper h) {
        ServerPlayer[] p = {null};
        FrostTitan boss = setUp(h, 0, FAR, p);
        h.runAfterDelay(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(START + 2, () -> {
            check(h, boss.phase() == 1, "stage 2 began");
            List<Fx2.Handle> gust = running(boss, Kind.VOLUME, Material.ICE);
            check(h, gust.size() == 1 && gust.getFirst().spec().inner() > boss.getBbWidth() / 2, "a gust of snow, hollow over its body: "
                    + gust.stream().map(Fx2.Handle::spec).toList());
            check(h, running(boss, Kind.POOL, Material.ICE).stream().anyMatch(f -> f.spec().inner() > 0), "a ring of frost bursting out");
            done(h, boss, p[0]);
            for (var m : h.getLevel().getEntitiesOfClass(com.celestialascent.titans.FrostShardling.class, boss.getBoundingBox().inflate(24))) m.discard();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ its accent

    /**
     * Its ambient accent: outside its scenes, every {@link FrostTitan#ACCENT_EVERY} ticks a few small ice shards break
     * off its crown and fall round its feet; once it has no AI (the showcase's and the tests' stand-ins) none breaks off.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "frost_fx_accent")
    public static void shardsFallOffItsCrown(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, FAR);
        FrostTitan boss = titan(h, 0);
        Vec3 on = h.absoluteVec(new Vec3(8.5, 2, 11.5)); // on the floor's top, where a player stands
        boss.moveTo(on.x, on.y, on.z, 0, 0);
        AiRuleTests.idle(boss);
        java.util.Map<Integer, Integer> seen = new java.util.HashMap<>(); // accent id -> test tick first seen
        int[] tick = {0};
        h.onEachTick(() -> {
            tick[0]++;
            if (!boss.isAlive()) return;
            for (Fx2.Handle f : boss.runningFx()) {
                Spec s = f.spec();
                if (!FrostTitan.accent(s) || seen.putIfAbsent(f.id(), tick[0]) != null) continue;
                check(h, s.material() == Material.ICE, "ice shards: " + s.material());
                check(h, s.from().y - boss.getY() > boss.getBbHeight() * 0.8 && s.from().y > s.to().y + 2 && onTheGround(h, s.to()),
                        "off its crown down to its feet: " + s.from() + " to " + s.to() + " (feet at " + boss.getY() + ")");
            }
        });
        h.runAfterDelay(60, () -> {
            check(h, seen.size() >= 2, "shards broke off every " + FrostTitan.ACCENT_EVERY + " ticks: " + seen.size());
            boss.setNoAi(true);
        });
        h.runAfterDelay(130, () -> {
            check(h, seen.values().stream().noneMatch(t -> t > 62), "without AI none breaks off: " + seen);
            done(h, boss, p);
            h.succeed();
        });
    }
}
