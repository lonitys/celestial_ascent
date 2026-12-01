package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.client.fx.FxBudget;
import com.celestialascent.client.fx.FxForm;
import com.celestialascent.client.fx.FxPainters;
import com.celestialascent.client.fx.FxQuality;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Shapes;
import com.celestialascent.core.FxStore;
import com.celestialascent.titans.FrostShardling;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.BrineCrawler;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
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
 * The Frost and Tide Titans' real stage-3 mixes (Bosses 2.0 stage c, Fx 2.0) against the clients' limits, with four
 * players in the arena (the pattern of the Stars lane's {@code StarsFxMixTests}): the titan's own running effects while its
 * heaviest moves play out one after the other right after its stage-3 change (the risen tide, the sea storm, the frozen
 * ground's crystals, its ambient accents; the Frost Titan's glacier walls and stage-3 spike line standing through the
 * rest), every tick no more than the clients' cap of effects a boss ({@link FxStore#MAX_PER_ENTITY}, so none is dropped),
 * and every few ticks the whole mix, each effect at its distance from the target player's eyes, decided as the client's
 * budget would at high, medium and low: nothing lowered, nothing a silhouette, the mix within that quality's budget (at
 * high 70k: under the 77k where it lowers, with room). The most each move cost is logged ({@code [TitansFxMix]}).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TitansFxMixTests {
    private TitansFxMixTests() {}

    private static final int START = 65;
    /** Ticks between the budget's samples of a mix. */
    private static final int SAMPLE_EVERY = 2;
    private static final FxQuality[] QUALITIES = {FxQuality.HIGH, FxQuality.MEDIUM, FxQuality.LOW};
    private static final Vec3[] AROUND = {new Vec3(8.5, 2, 3.5), new Vec3(3.5, 2, 9.5), new Vec3(13.5, 2, 9.5), new Vec3(10.5, 2, 14.5)};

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
                if (p.position().distanceToSqr(abs) > 0.25) p.teleportTo(abs.x, abs.y, abs.z); // a bubble may hold it a little up
                p.setDeltaMovement(Vec3.ZERO);
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                p.setAirSupply(p.getMaxAirSupply());
                p.setTicksFrozen(0);
            });
            out.add(p);
        }
        return out;
    }

    private static <T extends CelestialBoss> T titan(GameTestHelper h, net.minecraft.world.entity.EntityType<T> type, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        T boss = type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 2, 9)));
        boss.moveTo(pos.x, pos.y, pos.z, 0, 0);
        h.getLevel().addFreshEntity(boss);
        return boss;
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
     * would (three ticks) at high, medium and low: every effect stays at that quality and whole, and the whole mix costs
     * no more than that quality's budget.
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
            LogUtils.getLogger().info("[TitansFxMix] {} {} at four players: at most {} effects (cap {}), worst {} high / {} medium / {} low ({} samples)",
                    boss, e.getKey(), w.effects, FxStore.MAX_PER_ENTITY, w.cost[0], w.cost[1], w.cost[2], w.samples);
            if (w.samples == 0) h.fail(boss + " " + e.getKey() + ": never sampled");
            if (w.effects >= FxStore.MAX_PER_ENTITY) {
                h.fail(boss + " " + e.getKey() + " at four players: " + w.effects + " effects at once, the clients keep " + FxStore.MAX_PER_ENTITY + " a boss");
            }
        }
    }

    /** Forces {@code ids} one after the other from {@code from}, each two ticks after the one before ends; their windows. */
    private static Map<String, int[]> sequence(GameTestHelper h, CelestialBoss boss, ServerPlayer target, int from, String... ids) {
        Map<String, int[]> moves = new LinkedHashMap<>();
        int t = from;
        int n = 0;
        for (String id : ids) {
            BossAttack a = boss.attack(id);
            int at = t;
            h.runAfterDelay(at, () -> {
                boss.setNoAi(false);
                boss.setTarget(target);
                boss.forceAttack(a, target);
            });
            moves.put(id + (moves.containsKey(id) ? "_" + (++n) : ""), new int[]{at, at + a.duration() + 12}); // and its effects' tails
            t = at + a.duration() + 2;
        }
        moves.put("end", new int[]{t, t});
        return moves;
    }

    private static void cleanUp(GameTestHelper h, CelestialBoss boss, List<ServerPlayer> ps) {
        AiRuleTests.unpin(boss);
        boss.discard();
        for (ServerPlayer p : ps) h.getLevel().getServer().getPlayerList().remove(p);
        AABB around = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40);
        for (var e : h.getLevel().getEntitiesOfClass(ItemEntity.class, around)) e.discard();
        for (var e : h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around)) e.discard();
        for (var e : h.getLevel().getEntitiesOfClass(BrineCrawler.class, around)) e.discard();
        for (var e : h.getLevel().getEntitiesOfClass(FrostShardling.class, around)) e.discard();
        CoreTests.clearWeather(h.getLevel());
    }

    // ------------------------------------------------------------------ the Tide

    /**
     * The Tide Titan's stage-3 change (the tide surges up two blocks, its surface and the stage's lingering ring, the sea
     * storm begins), then with four players: a rising tide, the tsunami straight after it, a bubble, the undertow, a rising
     * tide again, the whirlpool on it, the water jet and the tidal wave.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1500, batch = "titans_mix_tide")
    public static void tideStageThreeHolds(GameTestHelper h) {
        List<ServerPlayer> ps = four(h);
        TideTitan boss = titan(h, Titans.TIDE_TITAN.get(), 1);
        AiRuleTests.pin(boss, ps.get(0));
        boss.setTarget(ps.get(0));
        AiRuleTests.idle(boss);
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        Map<String, int[]> moves = new LinkedHashMap<>();
        moves.put("stage_change", new int[]{6, 5 + CelestialBoss.TRANSITION_TICKS + 4});
        int from = 5 + CelestialBoss.TRANSITION_TICKS + 6;
        h.runAfterDelay(from - 1, () -> {
            if (boss.phase() != 2) h.fail("stage 3 has not begun: " + boss.phase());
            for (BrineCrawler m : h.getLevel().getEntitiesOfClass(BrineCrawler.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40))) m.discard();
        });
        moves.putAll(sequence(h, boss, ps.get(0), from, "rising_tide", "tsunami", "bubble_prison", "undertow", "rising_tide", "whirlpool",
                "water_jet", "tidal_wave"));
        int end = moves.remove("end")[0];
        Map<String, Worst> worst = watch(h, boss, ps.get(0), moves);
        h.runAfterDelay(end + 14, () -> {
            report(h, "tide_titan", worst);
            cleanUp(h, boss, ps);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the Frost

    /**
     * The Frost Titan's stage-3 change (the frost spreads, its gust and lingering ring, the crystals at the frost's edge),
     * then with four players: the glacier walls, the stage-3 spike line (both standing on), absolute zero on all four, the
     * blizzard, the triple slam, the breath, the avalanche and the shatter.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1600, batch = "titans_mix_frost")
    public static void frostStageThreeHolds(GameTestHelper h) {
        List<ServerPlayer> ps = four(h);
        FrostTitan boss = titan(h, Titans.FROST_TITAN.get(), 1);
        AiRuleTests.pin(boss, ps.get(0));
        boss.setTarget(ps.get(0));
        AiRuleTests.idle(boss);
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        Map<String, int[]> moves = new LinkedHashMap<>();
        moves.put("stage_change", new int[]{6, 5 + CelestialBoss.TRANSITION_TICKS + 4});
        int from = 5 + CelestialBoss.TRANSITION_TICKS + 6;
        h.runAfterDelay(from - 1, () -> {
            if (boss.phase() != 2) h.fail("stage 3 has not begun: " + boss.phase());
            for (FrostShardling m : h.getLevel().getEntitiesOfClass(FrostShardling.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40))) m.discard();
        });
        moves.putAll(sequence(h, boss, ps.get(0), from, "glacier_wall", "ice_spikes", "absolute_zero", "blizzard", "slam_triple",
                "frost_breath", "avalanche", "shatter"));
        int end = moves.remove("end")[0];
        Map<String, Worst> worst = watch(h, boss, ps.get(0), moves);
        h.runAfterDelay(end + 14, () -> {
            report(h, "frost_titan", worst);
            cleanUp(h, boss, ps);
            h.succeed();
        });
    }
}
