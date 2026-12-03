package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.titans.MagmaTitan;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Pins every balance decision of B1 (plan Phase 8, BALANCE.md "Balance decisions"). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BalanceTests {
    private BalanceTests() {}

    static final String PURE = TuningTests.PURE;

    /** x rounded down to a multiple of step. */
    static double floorTo(double x, double step) {
        return Math.floor(x / step + 1e-9) * step;
    }

    /** x rounded up to a multiple of step. */
    static double ceilTo(double x, double step) {
        return Math.ceil(x / step - 1e-9) * step;
    }

    /** The boss's typical hit m (the survey's median single hit, pinned in BossReference). */
    static double typicalHit(String boss) {
        return BossReference.row(boss).typicalHit();
    }

    /** Bosses whose two capped hits stay under the poise share (only when the rule of Task 23 fell back); else empty. */
    static final List<String> THREE_HITS = List.of();

    /**
     * Poise (spec §4): one capped hit never staggers a boss on its own; two do, the shielded Seraph's too. Logs each
     * boss's poise after one and after two capped hits ({@code [Balance] poise}; BALANCE.md, Task 23).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_poise", timeoutTicks = 100)
    public static void oneCappedHitNoLongerStaggers(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        List<String> problems = new ArrayList<>();
        for (String id : BossReference.BOSSES) {
            CelestialBoss b = (CelestialBoss) h.spawn(BuiltInRegistries.ENTITY_TYPE.get(
                    ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)), DifficultyWiringTests.AT);
            b.setNoAi(true);
            b.skipIntro();
            b.retune(BossTuning.legacy());
            b.invulnerableTime = 0;
            b.hurt(p.damageSources().playerAttack(p), 1e6f);
            float one = b.poise();
            b.invulnerableTime = 0;
            b.hurt(p.damageSources().playerAttack(p), 1e6f);
            float two = b.poise();
            com.mojang.logging.LogUtils.getLogger().info("[Balance] poise boss={} one={} two={} share={}", id,
                    String.format(java.util.Locale.ROOT, "%.4f", one), String.format(java.util.Locale.ROOT, "%.4f", two),
                    CelestialBoss.POISE_SHARE);
            if (one > CelestialBoss.POISE_SHARE) problems.add(id + ": one capped hit breaks the poise (" + one + ")");
            if (two <= CelestialBoss.POISE_SHARE && !THREE_HITS.contains(id)) problems.add(id + ": two capped hits do not (" + two + ")");
            if (id.equals("astral_seraph") && 2 * one * AstralSeraph.PILLAR_WARD <= CelestialBoss.POISE_SHARE
                    && !THREE_HITS.contains("astral_seraph_shielded")) {
                problems.add("the shielded Seraph: two capped hits do not (" + 2 * one * AstralSeraph.PILLAR_WARD + ")");
            }
            b.discard();
        }
        CoreTests.eq(h, List.of(), problems, "poise against the 8 % cap (POISE_SHARE " + CelestialBoss.POISE_SHARE + ")");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /** Magma (spec §4): all its damage over time together stays under one cap, R3: half its typical hit per second. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void magmaBurnsStayUnderOneCap(GameTestHelper h) {
        double perPulse = 0.5 * typicalHit("magma_titan") * MagmaTitan.BURN_EVERY / 20.0;
        TuningTests.near(h, floorTo(perPulse, 0.5), MagmaTitan.BURN_CAP, "the cap is the rule's value");
        float all = MagmaTitan.STREAM_DAMAGE + MagmaTitan.AURA_DAMAGE + MagmaTitan.POOL_DAMAGE + MagmaTitan.CRACK_FALLBACK_DAMAGE;
        TuningTests.near(h, Math.min(all, MagmaTitan.BURN_CAP), MagmaTitan.cappedBurn(all), "every burn at once is cut to the cap");
        TuningTests.near(h, Math.min(MagmaTitan.POOL_DAMAGE, MagmaTitan.BURN_CAP), MagmaTitan.cappedBurn(MagmaTitan.POOL_DAMAGE), "a pool alone");
        h.succeed();
    }

    /**
     * Magma (spec §4): a glob is a single hit within R1 (half to twice the typical hit), so the molten rain keeps its
     * volleys and lands on a player at most {@link MagmaTitan#RAIN_HITS} times instead; the rain and a lava pool each
     * deal at most 2.5 typical hits to a player who stands still (R2). BALANCE.md, Task 25.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void magmaRainAndPoolStayInTheirBudget(GameTestHelper h) {
        double m = typicalHit("magma_titan"), budget = 2.5 * m;
        double low = ceilTo(0.5 * m, 0.5), high = floorTo(2 * m, 0.5);
        h.assertTrue(MagmaTitan.GLOB_DAMAGE >= low - 1e-6 && MagmaTitan.GLOB_DAMAGE <= high + 1e-6,
                "a glob within R1 [" + low + ", " + high + "]: " + MagmaTitan.GLOB_DAMAGE);
        TuningTests.near(h, Math.max(low, Math.min(7, floorTo(budget / MagmaTitan.RAIN_VOLLEYS, 0.5))), MagmaTitan.GLOB_DAMAGE,
                "the glob is the rule's value");
        CoreTests.eq(h, (int) Math.floor(budget / MagmaTitan.GLOB_DAMAGE + 1e-9), MagmaTitan.RAIN_HITS, "the rain's hits on a player are the rule's value");
        double rain = Math.min(MagmaTitan.RAIN_VOLLEYS, MagmaTitan.RAIN_HITS) * MagmaTitan.GLOB_DAMAGE;
        h.assertTrue(rain <= budget + 1e-6, "the rain on a player standing still: " + rain + " of " + budget);
        double pool = MagmaTitan.POOL_PULSES * MagmaTitan.POOL_DAMAGE;
        h.assertTrue(pool <= budget + 1e-6, "a pool on a player standing still: " + pool + " of " + budget);
        h.succeed();
    }
}
