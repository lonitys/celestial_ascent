package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.client.fx.FxBudget;
import com.celestialascent.client.fx.FxForm;
import com.celestialascent.client.fx.FxPainters;
import com.celestialascent.client.fx.FxQuality;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.core.FxStore;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.SentinelConstruct;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Empire lane's real stage-3 mixes (Bosses 2.0 stage c, Fx 2.0) against the clients' limits, with four players in the
 * arena (the pattern of the Stars lane's {@code StarsFxMixTests} and the titans' {@code TitansFxMixTests}): the boss's own
 * running effects while its heaviest moves play out one after the other right after its stage-3 change (the Sentinel's
 * pylons charging, the Colossus's rift storm firing on through the rest, the Sovereign's throne open under it all with
 * its darkness), every tick no more than the clients' cap of effects a boss ({@link FxStore#MAX_PER_ENTITY}, so none is
 * dropped), and every few ticks the whole mix, each effect at its distance from the target player's eyes, decided as the
 * client's budget would at high, medium and low: nothing lowered, nothing a silhouette, the mix within that quality's
 * budget (at high 70k). The most each move cost is logged ({@code [EmpireFxMix]}). The Colossus's guard (a boss of its
 * own, with its own cap) is sent away: these count the Colossus's effects.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EmpireFxMixTests {
    private EmpireFxMixTests() {}

    /** Ticks between the budget's samples of a mix. */
    private static final int SAMPLE_EVERY = 2;
    private static final FxQuality[] QUALITIES = {FxQuality.HIGH, FxQuality.MEDIUM, FxQuality.LOW};
    private static final Vec3[] AROUND = {new Vec3(8.5, 2, 3.5), new Vec3(3.5, 2, 9.5), new Vec3(13.5, 2, 9.5), new Vec3(10.5, 2, 14.5)};
    private static final BlockPos AT = new BlockPos(8, 2, 9);
    /** When the stage-3 change is called, and the first move after its scene. */
    private static final int CHANGE = 5, FROM = CHANGE + CelestialBoss.TRANSITION_TICKS + 12;

    /** What one move cost at its worst: the most effects at once, and the most each quality's mix cost. */
    private static final class Worst {
        int effects, samples;
        final long[] cost = new long[QUALITIES.length];
    }

    /** Four survival players round the boss's spot (the first its target), held still and healthy. */
    private static List<ServerPlayer> four(GameTestHelper h) {
        List<ServerPlayer> out = new ArrayList<>();
        for (Vec3 v : AROUND) {
            ServerPlayer p = Bosses2Tests.survivalPlayer(h, v);
            Vec3 abs = h.absoluteVec(v);
            h.onEachTick(() -> {
                p.teleportTo(abs.x, abs.y, abs.z);
                p.setDeltaMovement(Vec3.ZERO);
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                p.clearFire();
            });
            out.add(p);
        }
        return out;
    }

    /** Pins the boss on its target and keeps it so; no minions of its own, no other boss beside it (a guard). */
    private static void hold(GameTestHelper h, CelestialBoss boss, ServerPlayer target) {
        AiRuleTests.pin(boss, target);
        boss.setTarget(target);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(target);
            for (BossMinion m : boss.minions()) m.discard();
            for (CelestialBoss other : h.getLevel().getEntitiesOfClass(CelestialBoss.class, boss.getBoundingBox().inflate(48), b -> b != boss)) other.discard();
        });
        AiRuleTests.idle(boss);
    }

    /**
     * Watches the boss's running effects every tick of each move ({@code moves}: its id, from when to when, test ticks),
     * counting the most at once, and every {@link #SAMPLE_EVERY} ticks decides the mix at each quality ({@link #holds}).
     */
    private static Map<String, Worst> watch(GameTestHelper h, CelestialBoss boss, ServerPlayer cam, Map<String, int[]> moves) {
        Map<String, Worst> worst = new LinkedHashMap<>();
        for (String m : moves.keySet()) worst.put(m, new Worst());
        int[] tick = {0};
        h.onEachTick(() -> {
            int t = tick[0]++;
            if (boss.isRemoved()) return;
            for (var m : moves.entrySet()) {
                if (t < m.getValue()[0] || t > m.getValue()[1]) continue;
                Worst w = worst.get(m.getKey());
                w.effects = Math.max(w.effects, boss.runningFx().size());
                if ((t - m.getValue()[0]) % SAMPLE_EVERY == 0) holds(h, boss, cam.getEyePosition(), boss.bossId().getPath() + " " + m.getKey(), w);
            }
        });
        return worst;
    }

    /**
     * The boss's effects running now, each at its distance from {@code cam} (to its box), decided as the client's budget
     * would (three ticks) at high, at medium and at low: at each, every effect stays at that quality and whole, and the
     * whole mix costs no more than that quality's budget.
     */
    private static void holds(GameTestHelper h, CelestialBoss boss, Vec3 cam, String what, Worst worst) {
        FxPainters painters = new FxPainters();
        worst.samples++;
        List<Fx2.Handle> running = boss.runningFx();
        for (int qi = 0; qi < QUALITIES.length; qi++) {
            FxQuality q = QUALITIES[qi];
            FxBudget budget = new FxBudget();
            List<FxBudget.Item> items = new ArrayList<>();
            for (Fx2.Handle f : running) {
                FxBudget.Item it = new FxBudget.Item(f.spec());
                AABB b = Fx2Shapes.bounds(f.spec());
                double dx = Math.max(0, Math.max(b.minX - cam.x, cam.x - b.maxX)), dy = Math.max(0, Math.max(b.minY - cam.y, cam.y - b.maxY)),
                        dz = Math.max(0, Math.max(b.minZ - cam.z, cam.z - b.maxZ));
                it.distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                items.add(it);
            }
            for (int t = 0; t < 3; t++) budget.decide(items, q, painters::estimate);
            worst.cost[qi] = Math.max(worst.cost[qi], budget.total());
            for (FxBudget.Item it : items) {
                if (it.quality() == q && !it.silhouette()) continue;
                h.fail(what + " at " + q + ": " + it.spec.kind() + " " + it.spec.material() + " at " + it.quality()
                        + (it.silhouette() ? " (silhouette)" : "") + ", " + items.size() + " effects cost " + budget.total() + " of " + q.budget
                        + ":" + costs(painters, items, q));
            }
            if (budget.total() > q.budget) {
                h.fail(what + " at " + q + ": " + items.size() + " effects cost " + budget.total() + ", over its " + q.budget + ":"
                        + costs(painters, items, q));
            }
        }
    }

    private static String costs(FxPainters painters, List<FxBudget.Item> items, FxQuality q) {
        StringBuilder s = new StringBuilder();
        for (FxBudget.Item it : items) {
            s.append(' ').append(it.spec.kind()).append('/').append(it.spec.material()).append('=').append(painters.estimate(it.spec, q, FxForm.FULL));
        }
        return s.toString();
    }

    /** Logs each move's worst and checks it stayed under the clients' cap. */
    private static void report(GameTestHelper h, String boss, Map<String, Worst> worst) {
        for (var e : worst.entrySet()) {
            Worst w = e.getValue();
            LogUtils.getLogger().info("[EmpireFxMix] {} {} at four players: at most {} effects (cap {}), worst {} high / {} medium / {} low"
                    + " ({} samples)", boss, e.getKey(), w.effects, FxStore.MAX_PER_ENTITY, w.cost[0], w.cost[1], w.cost[2], w.samples);
            if (w.samples == 0) h.fail(boss + " " + e.getKey() + ": never sampled");
            if (w.effects >= FxStore.MAX_PER_ENTITY) {
                h.fail(boss + " " + e.getKey() + " at four players: " + w.effects + " effects at once, the clients keep " + FxStore.MAX_PER_ENTITY
                        + " a boss");
            }
        }
    }

    /** Forces {@code ids} one after the other from {@code from}, each two ticks after the one before ends; their windows. */
    private static Map<String, int[]> sequence(GameTestHelper h, CelestialBoss boss, ServerPlayer target, int from, String... ids) {
        Map<String, int[]> moves = new LinkedHashMap<>();
        int t = from;
        for (String id : ids) {
            BossAttack a = boss.attack(id);
            int at = t;
            h.runAfterDelay(at, () -> {
                boss.setNoAi(false);
                boss.setTarget(target);
                boss.forceAttack(a, target);
            });
            moves.put(id, new int[]{at, at + a.duration() + 12}); // and its effects' tails
            t = at + a.duration() + 2;
        }
        moves.put("end", new int[]{t, t});
        return moves;
    }

    /** Into stage 3 at {@link #CHANGE} (its stage change plays out: the Sentinel's pylons rise, the throne's arena is set). */
    private static void intoStageThree(GameTestHelper h, CelestialBoss boss) {
        h.runAfterDelay(CHANGE, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        h.runAfterDelay(FROM - 2, () -> {
            if (boss.phase() != 2) h.fail("stage 3 has not begun: " + boss.phase());
        });
    }

    private static void done(GameTestHelper h, CelestialBoss boss, List<ServerPlayer> players) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        AABB around = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40);
        for (ItemEntity i : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) i.discard();
        for (ExperienceOrb o : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) o.discard();
    }

    // ------------------------------------------------------------------ the Sentinel Construct

    /**
     * The Sentinel Construct in stage 3 with four players, its pylons risen (their rods charging): its shield drones
     * (tethered), the overload, the mortar salvo on all four, the self repair and the charge.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1200, batch = "empire_mix_sentinel")
    public static void sentinelStageThreeHolds(GameTestHelper h) {
        List<ServerPlayer> ps = four(h);
        SentinelConstruct boss = SentinelConstructTests.construct(h, AT, 1);
        hold(h, boss, ps.get(0));
        intoStageThree(h, boss);
        Map<String, int[]> moves = sequence(h, boss, ps.get(0), FROM, "overload", "mortar_salvo", "self_repair", "charge", "sweep_laser");
        int end = moves.remove("end")[0];
        Map<String, Worst> worst = watch(h, boss, ps.get(0), moves);
        h.runAfterDelay(end + 14, () -> {
            report(h, "sentinel_construct", worst);
            done(h, boss, ps);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the Ender Colossus

    /**
     * The Ender Colossus in stage 3 with four players: the rift storm (its four rifts firing on through the moves after it),
     * the gravity well, the inversion on all four, the ender beam and the shulker barrage.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1200, batch = "empire_mix_colossus")
    public static void colossusStageThreeHolds(GameTestHelper h) {
        List<ServerPlayer> ps = four(h);
        EnderColossus boss = EnderColossusTests.colossus(h, AT, 1);
        hold(h, boss, ps.get(0));
        intoStageThree(h, boss);
        Map<String, int[]> moves = sequence(h, boss, ps.get(0), FROM, "rift_storm", "gravity_well", "inversion", "ender_beam", "shulker_barrage");
        int end = moves.remove("end")[0];
        Map<String, Worst> worst = watch(h, boss, ps.get(0), moves);
        h.runAfterDelay(end + 14, () -> {
            report(h, "ender_colossus", worst);
            done(h, boss, ps);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the Void Sovereign

    /**
     * The Void Sovereign in stage 3 with four players, its darkness round it: the abyssal throne (its trenches open under
     * everything after it), the black hole, its chains on all four, the meteors on all four, the unmaking and the collapse.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1400, batch = "empire_mix_sovereign")
    public static void sovereignStageThreeHolds(GameTestHelper h) {
        List<ServerPlayer> ps = four(h);
        VoidSovereign boss = VoidSovereignTests.sovereign(h, AT, 1);
        hold(h, boss, ps.get(0));
        intoStageThree(h, boss);
        Map<String, int[]> moves = sequence(h, boss, ps.get(0), FROM, "abyssal_throne", "black_hole", "void_chains", "void_meteors", "unmaking",
                "collapse");
        int end = moves.remove("end")[0];
        Map<String, Worst> worst = watch(h, boss, ps.get(0), moves);
        h.runAfterDelay(end + 14, () -> {
            report(h, "void_sovereign", worst);
            done(h, boss, ps);
            h.succeed();
        });
    }
}
