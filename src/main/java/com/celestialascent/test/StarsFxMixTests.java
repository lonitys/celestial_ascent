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
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.NebulaLeviathan;
import com.celestialascent.stars.SunHerald;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Stars bosses' real stage-3 mixes (Bosses 2.0 stage c, Fx 2.0) against the clients' limits, with four players in the
 * arena: the effects each boss runs while its heaviest moves play out, one after the other (its ambient accents, a
 * Seraph's standing choir, a Herald's burning arena as its stage change kindled it), every tick no more than the clients'
 * cap of effects a boss ({@link FxStore#MAX_PER_ENTITY}, so none is dropped), and every few ticks the whole mix, each
 * effect at its distance from the target player's eyes, decided as the client's budget would at high, medium and low:
 * nothing lowered, nothing a silhouette, the mix within that quality's budget. The most each move cost is logged
 * ({@code [StarsFxMix]}).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StarsFxMixTests {
    private StarsFxMixTests() {}

    private static final int START = 65;
    /** Ticks between the budget's samples of a mix. */
    private static final int SAMPLE_EVERY = 3;
    private static final FxQuality[] QUALITIES = {FxQuality.HIGH, FxQuality.MEDIUM, FxQuality.LOW};

    /** What one move cost at its worst: the most effects at once, and the most each quality's mix cost. */
    private static final class Worst {
        int effects, samples;
        final long[] cost = new long[QUALITIES.length];
    }

    /** Four survival players round the boss's spot (the first its target), held still and healthy. */
    private static List<ServerPlayer> four(GameTestHelper h, Vec3... at) {
        List<ServerPlayer> out = new ArrayList<>();
        for (Vec3 v : at) {
            ServerPlayer p = Bosses2Tests.survivalPlayer(h, v);
            Vec3 abs = h.absoluteVec(v);
            h.onEachTick(() -> {
                p.teleportTo(abs.x, abs.y, abs.z);
                p.setDeltaMovement(Vec3.ZERO);
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                p.clearFire();
                p.setTicksFrozen(0);
            });
            out.add(p);
        }
        return out;
    }

    private static final Vec3[] AROUND = {new Vec3(8.5, 2, 3.5), new Vec3(3.5, 2, 9.5), new Vec3(13.5, 2, 9.5), new Vec3(10.5, 2, 14.5)};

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
     * whole mix costs no more than that quality's budget (not merely under the 10 % the budget lets pass before it lowers).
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

    /** Logs each move's worst and checks it stayed under the clients' cap (with {@code extra} effects a move may meet more). */
    private static void report(GameTestHelper h, String boss, Map<String, Worst> worst, Map<String, Integer> extra) {
        for (var e : worst.entrySet()) {
            Worst w = e.getValue();
            int more = extra.getOrDefault(e.getKey(), 0);
            LogUtils.getLogger().info("[StarsFxMix] {} {} at four players: at most {} effects{} (cap {}), worst {} high / {} medium / {} low"
                            + " ({} samples)", boss, e.getKey(), w.effects, more > 0 ? " + " + more : "", FxStore.MAX_PER_ENTITY, w.cost[0], w.cost[1],
                    w.cost[2], w.samples);
            if (w.samples == 0) h.fail(boss + " " + e.getKey() + ": never sampled");
            if (w.effects + more >= FxStore.MAX_PER_ENTITY) {
                h.fail(boss + " " + e.getKey() + " at four players: " + w.effects + (more > 0 ? " + " + more : "") + " effects at once, the clients keep "
                        + FxStore.MAX_PER_ENTITY + " a boss");
            }
        }
    }

    /** Forces {@code ids} one after the other from {@link #START}, each two ticks after the one before ends; their windows. */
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

    // ------------------------------------------------------------------ the Seraph

    /**
     * The Astral Seraph in stage 3 with four players: its choir (standing for the rest of the test, its glows and heal
     * threads), then the light lances on all four, the judgement beam, the radiant nova and the feather storm.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1400, batch = "stars_mix_seraph")
    public static void seraphStageThreeHolds(GameTestHelper h) {
        List<ServerPlayer> ps = four(h, AROUND);
        AstralSeraph boss = AstralSeraphTests.seraph(h, new BlockPos(8, 2, 9), 2);
        boss.setNoAi(true);
        AstralSeraphTests.target(h, boss, ps.get(0));
        AiRuleTests.idle(boss);
        Map<String, int[]> moves = sequence(h, boss, ps.get(0), START, "crystal_choir", "light_lances", "judgement_beam", "radiant_nova",
                "feather_storm");
        int end = moves.remove("end")[0];
        Map<String, Worst> worst = watch(h, boss, ps.get(0), moves);
        h.runAfterDelay(end + 14, () -> {
            report(h, "astral_seraph", worst, Map.of());
            AstralSeraphTests.done(h, boss, ps.toArray(ServerPlayer[]::new));
            AstralSeraphTests.clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the Leviathan

    /**
     * The Nebula Leviathan in stage 3 with four players: the star rain on all four (counted with a refused rim's
     * {@code RIFTS_MAX} rifts, which stage 3 may hold over the whole fight), the gravity tide, the devour and the nebula
     * breath.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1200, batch = "stars_mix_leviathan")
    public static void leviathanStageThreeHolds(GameTestHelper h) {
        List<ServerPlayer> ps = four(h, AROUND);
        NebulaLeviathan boss = NebulaLeviathanTests.leviathan(h, new BlockPos(8, 2, 9), 2);
        boss.setNoAi(true);
        AstralSeraphTests.target(h, boss, ps.get(0));
        AiRuleTests.idle(boss);
        Map<String, int[]> moves = sequence(h, boss, ps.get(0), START, "star_rain", "gravity_tide", "devour", "nebula_breath");
        int end = moves.remove("end")[0];
        Map<String, Worst> worst = watch(h, boss, ps.get(0), moves);
        h.runAfterDelay(end + 14, () -> {
            report(h, "nebula_leviathan", worst, Map.of("star_rain", NebulaLeviathan.RIFTS_MAX, "gravity_tide", NebulaLeviathan.RIFTS_MAX,
                    "devour", NebulaLeviathan.RIFTS_MAX, "nebula_breath", NebulaLeviathan.RIFTS_MAX));
            AstralSeraphTests.done(h, boss, ps.toArray(ServerPlayer[]::new));
            AstralSeraphTests.clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the Herald

    /**
     * The Sun Herald in stage 3 with four players, its arena burning (the heat over it, the stage's patches, as its stage
     * change kindled them): the supernova, the heliacal rise's rain on all four, the eclipse's strikes on all four and the
     * solar flare.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 1400, batch = "stars_mix_herald", skyAccess = true)
    public static void heraldStageThreeHolds(GameTestHelper h) {
        List<ServerPlayer> ps = four(h, AROUND);
        SunHerald boss = SunHeraldTests.herald(h, new BlockPos(8, 2, 9), 1);
        AstralSeraphTests.target(h, boss, ps.get(0));
        AiRuleTests.idle(boss);
        h.runAfterDelay(5, () -> boss.setHealth(boss.getMaxHealth() * 0.3f)); // into stage 3: its patches kindle
        int from = 5 + CelestialBoss.TRANSITION_TICKS + 10;
        h.runAfterDelay(from - 2, () -> {
            if (boss.phase() != 2) h.fail("stage 3 has not begun: " + boss.phase());
            if (boss.heat() == null || !boss.heat().running()) h.fail("its arena's heat burns");
        });
        Map<String, int[]> moves = sequence(h, boss, ps.get(0), from, "supernova", "heliacal_rise", "eclipse", "solar_flare");
        int end = moves.remove("end")[0];
        Map<String, Worst> worst = watch(h, boss, ps.get(0), moves);
        h.runAfterDelay(end + 14, () -> {
            report(h, "sun_herald", worst, Map.of());
            AstralSeraphTests.done(h, boss, ps.toArray(ServerPlayer[]::new));
            AstralSeraphTests.clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(32));
            h.succeed();
        });
    }
}
