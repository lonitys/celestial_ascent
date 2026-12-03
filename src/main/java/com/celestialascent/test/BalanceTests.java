package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.TideTitan;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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

    // ------------------------------------------------------------------ Tide: the tsunami's jump (Task 26)

    /** One held jump's feet heights per tick, vanilla's arc, the landing tick (0) last. */
    static List<Double> jumpArc() {
        List<Double> out = new ArrayList<>();
        double y = 0, vy = 0.42;
        do {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            out.add(Math.max(0, y));
        } while (y > 0);
        return out;
    }

    /**
     * Tide (spec §4): a player holding jump clears the tsunami's crest at every phase, as a swimmer holding swim does.
     * The crest's pass over a player is at least 3 roll steps anywhere in its zone (BALANCE.md, Task 26), and the whole
     * pass decides, so every 3 consecutive ticks of the arc must hold a tick that clears.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_tide")
    public static void tsunamiCanBeJumpedAtAnyPhase(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        double floor = p.getY();
        List<Double> arc = jumpArc();
        int period = arc.size(), pass = 3; // the crest's shortest pass, measured (Task 26)
        boolean[] clears = new boolean[period];
        for (int t = 0; t < period; t++) {
            p.setPos(p.getX(), floor + arc.get(t), p.getZ());
            p.setOnGround(arc.get(t) <= 0);
            clears[t] = TideTitan.clearsTheWave(p);
        }
        List<Integer> caught = new ArrayList<>();
        for (int o = 0; o < period; o++) {
            boolean any = false;
            for (int k = 0; k < pass; k++) any |= clears[(o + k) % period];
            if (!any) caught.add(o);
        }
        CoreTests.eq(h, List.of(), caught, "phases of a held jump at which the crest catches the player (TSUNAMI_JUMP " + TideTitan.TSUNAMI_JUMP + ")");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /** Where the Tide Titan stands in the real tsunami tests (in the test floor, as in TideTitanTests). */
    private static final BlockPos TIDE_AT = new BlockPos(8, 1, 11);
    /** First tick a survival test player can be hurt, with a margin (as TideTitanTests). */
    private static final int TIDE_START = 65;
    /** Chunks the real tsunami tests forced, and the blocks they put down off the floor (absolute), to undo. */
    private static final List<ChunkPos> TIDE_FORCED = new ArrayList<>();
    private static final List<BlockPos> TIDE_GROUND = new ArrayList<>();

    @AfterBatch(batch = "b1_balance_tide_wave")
    public static void tideWaveDone(ServerLevel level) {
        tideGroundBack(level);
    }

    @AfterBatch(batch = "b1_balance_tide_end")
    public static void tideEndDone(ServerLevel level) {
        tideGroundBack(level);
    }

    /** Takes the ground put down off the floor away again (without waking anything) and lets its chunks go. */
    private static void tideGroundBack(ServerLevel level) {
        for (BlockPos b : TIDE_GROUND) level.setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        TIDE_GROUND.clear();
        for (ChunkPos c : TIDE_FORCED) level.setChunkForced(c.x, c.z, false);
        TIDE_FORCED.clear();
    }

    /**
     * One real tsunami (a Tide Titan in stage 3, aimed due north at a player on the ground {@code ahead} blocks in front
     * of it) over players at that same distance, so they share the crest's pass:
     * <ul>
     * <li>12 moved every tick through vanilla's held jump ({@link #jumpArc}), player o at phase o, side by side 1.2 blocks
     *     apart either side of the one on the ground (within 7.2 blocks of the path, where the crest stands over 4
     *     high);</li>
     * <li>with {@code taper}, 12 more jumpers (phases 0 to 11) and one on the ground all at one spot 9.5 blocks east of
     *     the path, where the wave tapers to a crest of 0.15: a jumper is above it on most ticks.</li>
     * </ul>
     * Every jumper is spared, every player on the ground is hit exactly once. Players off the floor get stone under
     * them (helper y 1, as the floor), their chunks forced.
     */
    private static void tsunamiOverJumpers(GameTestHelper h, double ahead, boolean taper) {
        double z = TIDE_AT.getZ() + 0.5 - ahead;
        List<ServerPlayer> players = new ArrayList<>(); // the jumpers first, then the ones on the ground
        List<String> names = new ArrayList<>();
        for (int o = 0; o < 12; o++) {
            players.add(Bosses2Tests.survivalPlayer(h, new Vec3(8.5 + 1.2 * (o < 6 ? o - 6 : o - 5), 2, z)));
            names.add("path, phase " + o);
        }
        if (taper) {
            for (int o = 0; o < 12; o++) {
                players.add(Bosses2Tests.survivalPlayer(h, new Vec3(18.0, 2, z)));
                names.add("tapered side, phase " + o);
            }
        }
        int jumpers = players.size();
        ServerPlayer control = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, z));
        players.add(control);
        names.add("on the ground, on the path");
        if (taper) {
            players.add(Bosses2Tests.survivalPlayer(h, new Vec3(18.0, 2, z)));
            names.add("on the ground, tapered side");
        }
        for (ServerPlayer p : players) {
            BlockPos under = BlockPos.containing(p.getX(), h.absoluteVec(new Vec3(0, 1.5, 0)).y, p.getZ());
            BlockPos rel = h.relativePos(under);
            if (rel.getX() >= 0 && rel.getX() < 16 && rel.getZ() >= 0 && rel.getZ() < 16) continue; // the floor's stone
            ChunkPos c = new ChunkPos(under);
            if (!TIDE_FORCED.contains(c) && h.getLevel().setChunkForced(c.x, c.z, true)) TIDE_FORCED.add(c);
            if (!TIDE_GROUND.contains(under)) {
                h.getLevel().setBlockAndUpdate(under, Blocks.STONE.defaultBlockState());
                TIDE_GROUND.add(under);
            }
        }
        TideTitan boss = TideTitanTests.titan(h, TIDE_AT, 2);
        AiRuleTests.pin(boss, control);
        boss.setTarget(control);
        AiRuleTests.idle(boss);
        List<Double> arc = jumpArc();
        int period = arc.size();
        double floor = control.getY();
        int[] hits = new int[players.size()];
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(control);
            long t = h.getTick();
            for (int i = 0; i < jumpers; i++) {
                ServerPlayer p = players.get(i);
                double y = arc.get((int) ((t + i % 12) % period));
                p.setPos(p.getX(), floor + y, p.getZ());
                p.setOnGround(y <= 0);
                p.setDeltaMovement(Vec3.ZERO);
            }
            for (int i = 0; i < players.size(); i++) { // hits from the titan, counted on the tick they land
                ServerPlayer p = players.get(i);
                DamageSource src = p.getLastDamageSource();
                if (p.getHealth() < p.getMaxHealth() && src != null && src.getEntity() == boss) hits[i]++;
                p.setHealth(p.getMaxHealth());
            }
        });
        BossAttack tsunami = boss.attack("tsunami");
        h.runAfterDelay(TIDE_START, () -> {
            java.util.Arrays.fill(hits, 0);
            boss.forceAttack(tsunami, control);
        });
        h.runAfterDelay(TIDE_START + tsunami.duration() + 2, () -> {
            List<String> caught = new ArrayList<>();
            for (int i = 0; i < jumpers; i++) if (hits[i] > 0) caught.add(names.get(i));
            CoreTests.eq(h, List.of(), caught, "held jumps the crest caught " + ahead + " ahead (TSUNAMI_JUMP " + TideTitan.TSUNAMI_JUMP
                    + ", TSUNAMI_SETTLE " + TideTitan.TSUNAMI_SETTLE + ")");
            for (int i = jumpers; i < players.size(); i++) CoreTests.eq(h, 1, hits[i], "hits on the player " + names.get(i) + ", " + ahead + " ahead");
            AiRuleTests.unpin(boss);
            boss.discard();
            for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
            CoreTests.clearWeather(h.getLevel());
            tideGroundBack(h.getLevel());
            h.succeed();
        });
    }

    /**
     * Tide (spec §4), the real wave: a held jump is spared at all 12 phases mid-zone (8.1 blocks ahead: a crest pass of
     * 4 steps), on the path and where the wave tapers at its side (above its crest counts as clearing it); a player on the
     * ground beside them is hit once. In a batch of its own (its players would be other tests' targets).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "b1_balance_tide_wave")
    public static void tsunamiSparesAHeldJumpAtEveryPhase(GameTestHelper h) {
        tsunamiOverJumpers(h, 8.1, true);
    }

    /**
     * Tide (spec §4), the zone's far end: in its last 0.2 blocks (26.3 of 26.4 ahead) the crest's pass is 3 steps only
     * with {@link TideTitan#TSUNAMI_SETTLE} (the front arrives on the run's last ACTIVE step and stays); a held jump is
     * spared at all 12 phases there, and the wave, breaking, still hits a player on the ground once.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "b1_balance_tide_end")
    public static void tsunamiSettlesOverTheZonesEnd(GameTestHelper h) {
        tsunamiOverJumpers(h, 26.3, false);
    }
}
