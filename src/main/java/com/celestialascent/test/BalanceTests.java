package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.SunHerald;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.TideTitan;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;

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
     * A player in a real tsunami test: where it starts (helper coordinates, its feet), the hits it must take from the
     * titan, the roll step its hit must land after (or -1), and what it does each tick ({@code step}: test ticks since
     * the impact, below 0 before it; the roll step at the end of that tick sees it).
     */
    private record Rider(String name, Vec3 at, int hits, int landsAfter, BiConsumer<ServerPlayer, Integer> move) {}

    /** Vanilla's held jump at phase {@code phase}: the feet at the arc's height for this step, on the ground on landing. */
    private static Rider jumper(GameTestHelper h, String name, Vec3 at, int phase) {
        List<Double> arc = jumpArc();
        double floor = h.absoluteVec(at).y;
        return new Rider(name + ", phase " + phase, at, 0, -1, (p, step) -> {
            double y = arc.get(Math.floorMod(step + phase, arc.size()));
            p.setPos(p.getX(), floor + y, p.getZ());
            p.setOnGround(y <= 0);
            p.setDeltaMovement(Vec3.ZERO);
        });
    }

    /** A player on the ground (it says so each tick: test players never work it out), hit {@code hits} times. */
    private static Rider grounded(String name, Vec3 at, int hits) {
        return new Rider(name, at, hits, -1, (p, step) -> p.setOnGround(true));
    }

    /** The 12 held jumps (phases 0 to 11) side by side, 1.2 apart either side of x 8.5, at helper z {@code z}. */
    private static List<Rider> pathRow(GameTestHelper h, double z) {
        List<Rider> out = new ArrayList<>();
        for (int o = 0; o < 12; o++) out.add(jumper(h, "path", new Vec3(8.5 + 1.2 * (o < 6 ? o - 6 : o - 5), 2, z), o));
        return out;
    }

    /**
     * One real tsunami (a Tide Titan in stage 3, aimed due north at the first rider, which stands on the path) over
     * riders: each takes exactly its hits, landing after its step if it names one. Riders off the floor get stone under
     * their feet (chunks forced, the area held as the test's ground), taken away after it and in {@code @AfterBatch}.
     */
    private static void tsunamiOver(GameTestHelper h, double ahead, List<Rider> riders) {
        List<ServerPlayer> players = new ArrayList<>();
        AABB held = null;
        for (Rider r : riders) {
            ServerPlayer p = Bosses2Tests.survivalPlayer(h, r.at());
            players.add(p);
            BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.5, p.getZ());
            BlockPos rel = h.relativePos(under);
            if (rel.getX() >= 0 && rel.getX() < 16 && rel.getZ() >= 0 && rel.getZ() < 16 && rel.getY() == 1) continue; // the floor's stone
            ChunkPos c = new ChunkPos(under);
            if (!TIDE_FORCED.contains(c) && h.getLevel().setChunkForced(c.x, c.z, true)) TIDE_FORCED.add(c);
            if (!TIDE_GROUND.contains(under)) {
                h.getLevel().setBlockAndUpdate(under, Blocks.STONE.defaultBlockState());
                TIDE_GROUND.add(under);
            }
            held = held == null ? new AABB(under) : held.minmax(new AABB(under));
        }
        if (held != null) FailedTestCleanup.holdGround(h, held.inflate(2));
        ServerPlayer target = players.get(0);
        TideTitan boss = TideTitanTests.titan(h, TIDE_AT, 2);
        TideTitanTests.target(h, boss, target);
        AiRuleTests.idle(boss);
        BossAttack tsunami = boss.attack("tsunami");
        int impact = TideTitanTests.START + 1 + tsunami.impactTick();
        int[] hits = new int[riders.size()], landed = new int[riders.size()];
        Arrays.fill(landed, -1);
        h.onEachTick(() -> {
            int step = (int) (h.getTick() - impact);
            for (int i = 0; i < riders.size(); i++) riders.get(i).move().accept(players.get(i), step);
            for (int i = 0; i < players.size(); i++) { // hits from the titan, counted on the tick they land
                ServerPlayer p = players.get(i);
                DamageSource src = p.getLastDamageSource();
                if (p.getHealth() < p.getMaxHealth() && src != null && src.getEntity() == boss) {
                    hits[i]++;
                    landed[i] = step - 1; // the roll runs at the end of its tick, after this tick's check
                }
                p.setHealth(p.getMaxHealth());
            }
        });
        h.runAfterDelay(TideTitanTests.START, () -> {
            Arrays.fill(hits, 0);
            boss.forceAttack(tsunami, target);
        });
        h.runAfterDelay(TideTitanTests.START + tsunami.duration() + 2, () -> {
            List<String> wrong = new ArrayList<>();
            for (int i = 0; i < riders.size(); i++) {
                Rider r = riders.get(i);
                if (hits[i] > 0) com.mojang.logging.LogUtils.getLogger().info("[Balance] tsunami ahead={} rider='{}' hits={} the last on roll step {}", ahead, r.name(), hits[i], landed[i]);
                if (hits[i] != r.hits()) wrong.add(r.name() + ": " + hits[i] + " hits, not " + r.hits());
                else if (r.landsAfter() >= 0 && landed[i] <= r.landsAfter()) wrong.add(r.name() + ": hit on step " + landed[i] + ", not after " + r.landsAfter());
            }
            CoreTests.eq(h, List.of(), wrong, "players the tsunami hit wrongly " + ahead + " ahead (TSUNAMI_JUMP " + TideTitan.TSUNAMI_JUMP
                    + ", TSUNAMI_SETTLE " + TideTitan.TSUNAMI_SETTLE + ")");
            TideTitanTests.done(h, boss, players.toArray(ServerPlayer[]::new));
            tideGroundBack(h.getLevel());
            h.succeed();
        });
    }

    /**
     * Tide (spec §4), the real wave mid-zone, 8.1 blocks ahead (a crest pass of 4 steps, steps 14 to 17):
     * <ul>
     * <li>a held jump is spared at all 12 phases, on the path and 9.5 blocks to the side, where the wave tapers to a crest
     *     of 0.15 (the crest is over a player where its sweep is, whatever its reach: the jump's high ticks count there);
     *     a player on the ground is hit once, on the path and there;</li>
     * <li>a player on the ground on one block at the other tapered side (above the crest without clearing it) is
     *     spared;</li>
     * <li>a player on the ground 10 to the side who steps out of the zone sideways while the crest is over it (steps 16
     *     to 20) and back once the front has passed is spared: it got out from under the crest.</li>
     * </ul>
     * In a batch of its own (its players would be other tests' targets).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "b1_balance_tide_wave")
    public static void tsunamiSparesAHeldJumpAtEveryPhase(GameTestHelper h) {
        double z = TIDE_AT.getZ() + 0.5 - 8.1;
        List<Rider> riders = new ArrayList<>();
        riders.add(grounded("on the ground, on the path", new Vec3(8.5, 2, z), 1));
        riders.addAll(pathRow(h, z));
        for (int o = 0; o < 12; o++) riders.add(jumper(h, "tapered side", new Vec3(18.0, 2, z), o));
        riders.add(grounded("on the ground, tapered side", new Vec3(18.0, 2, z), 1));
        riders.add(grounded("on the ground on a block, tapered side", new Vec3(-1.0, 3, z), 0));
        Vec3 in = new Vec3(8.5 - 10, 2, z);
        riders.add(new Rider("on the ground, out of the zone sideways under the crest", in, 0, -1, (p, step) -> {
            Vec3 at = h.absoluteVec(step >= 16 && step <= 20 ? in.add(-1, 0, 0) : in);
            p.setPos(at.x, at.y, at.z);
            p.setOnGround(true);
        }));
        tsunamiOver(h, 8.1, riders);
    }

    /**
     * Tide (spec §4), the zone's far end: in its last 0.2 blocks (26.3 of 26.4 ahead) the crest's pass is 3 steps only
     * with {@link TideTitan#TSUNAMI_SETTLE} (the front arrives on the run's last ACTIVE step and stays): a held jump is
     * spared at all 12 phases there, and the wave, breaking, still hits a player on the ground once. A second player on
     * the ground there takes a stronger hit 2 steps before its pass ends (on the roll's last step), so the wave's is
     * swallowed: it lands once the cooldown is over, on a retry after the roll's last step.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 220, batch = "b1_balance_tide_end")
    public static void tsunamiSettlesOverTheZonesEnd(GameTestHelper h) {
        double z = TIDE_AT.getZ() + 0.5 - 26.3;
        int last = TideTitan.TSUNAMI_STEPS + TideTitan.TSUNAMI_SETTLE;
        List<Rider> riders = new ArrayList<>();
        riders.add(grounded("on the ground, on the path", new Vec3(8.5, 2, z), 1));
        riders.addAll(pathRow(h, z));
        riders.add(new Rider("on the ground, the wave's hit swallowed", new Vec3(8.5, 2, z), 1, last, (p, step) -> {
            p.setOnGround(true);
            if (step == last - 2) h.assertTrue(p.hurt(h.getLevel().damageSources().generic(), 15), "the stronger hit landed");
        }));
        tsunamiOver(h, 26.3, riders);
    }

    // ------------------------------------------------------------------ Herald: single hits (Task 27)

    /** Herald (spec §4): its single hits lie within half and twice its typical hit (R1). */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void heraldSingleHitsInTheirBand(GameTestHelper h) {
        double m = typicalHit("sun_herald"), low = ceilTo(0.5 * m, 0.5), high = floorTo(2 * m, 0.5);
        // every public static final *_DAMAGE field of SunHerald is a single hit, except damage over time (R3)
        java.util.Set<String> notSingleHits = java.util.Set.of("SUN_FIRE_DAMAGE"); // damage over time, not a single hit
        java.util.Set<String> scanned = new java.util.TreeSet<>();
        List<String> outside = new ArrayList<>();
        try {
            for (java.lang.reflect.Field f : SunHerald.class.getDeclaredFields()) {
                int mod = f.getModifiers();
                if (!java.lang.reflect.Modifier.isPublic(mod) ||!java.lang.reflect.Modifier.isStatic(mod) || !java.lang.reflect.Modifier.isFinal(mod)
                        || !f.getName().endsWith("_DAMAGE") || notSingleHits.contains(f.getName())) continue;
                List<Float> values = new ArrayList<>();
                if (f.getType() == float.class) values.add(f.getFloat(null));
                else if (f.getType() == float[].class) for (float v : (float[]) f.get(null)) values.add(v);
                else continue;
                scanned.add(f.getName());
                for (float v : values) if (v < low - 1e-6 || v > high + 1e-6) outside.add(f.getName() + "=" + v);
            }
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
        List<String> known = List.of("FLARE_DAMAGE", "SUNBURST_DAMAGE", "CORONA_DAMAGE", "DAWN_DAMAGE", "SKY_DAMAGE",
                "ECLIPSE_DAMAGE", "SPEAR_DAMAGE", "NOVA_DAMAGE", "RAIN_DAMAGE", "LAND_DAMAGE");
        h.assertTrue(scanned.containsAll(known), "the scan found the ten known single-hit fields, found " + scanned);
        CoreTests.eq(h, List.of(), outside, "single hits outside [" + low + ", " + high + "]");
        h.succeed();
    }

    /** Colossus (spec §4): unbroken crystals mend at most a quarter of its health, and never come back to back. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void colossusCrystalsHealAtMostAQuarter(GameTestHelper h) {
        double unbroken = EnderColossus.PILLAR_COUNT * EnderColossus.CRYSTAL_HEAL * (EnderColossus.CRYSTAL_LIFE / (double) EnderColossus.CRYSTAL_HEAL_EVERY);
        h.assertTrue(unbroken <= 0.25 + 1e-6, "all its crystals, never broken, mend " + unbroken + " of its health");
        EnderColossus c = Empire.COLOSSUS.get().create(h.getLevel());
        h.assertTrue(c.attack("healing_crystals").cooldownTicks() >= EnderColossus.CRYSTAL_LIFE,
                "the crystals' cooldown " + c.attack("healing_crystals").cooldownTicks() + " is no shorter than their life");
        h.assertTrue(c.attack("healing_crystals").hasCooldownFloor(), "a fast attack pace never shortens it");
        for (double pace : new double[]{0.5, 0.8, 1.0, 1.25, 2.0}) {
            h.assertTrue(c.attack("healing_crystals").cooldownAt(pace) >= EnderColossus.CRYSTAL_LIFE, "its cooldown at pace " + pace);
        }
        for (com.celestialascent.boss.difficulty.Preset pr : com.celestialascent.boss.difficulty.Preset.values()) {
            h.assertTrue(c.attack("healing_crystals").cooldownAt(pr.attackPace) >= EnderColossus.CRYSTAL_LIFE, "its cooldown at " + pr.id);
        }
        CoreTests.eq(h, BossTuning.pacedGap(600, 1.25), c.attack("healing_crystals").cooldownAt(1.25), "Relaxed lengthens it (750)");
        h.succeed();
    }

    /** Seraph (spec §4): its choir's crystals, never broken, mend at most a quarter of its health (the Colossus's rule). */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void seraphChoirHealsAtMostAQuarter(GameTestHelper h) {
        double unbroken = AstralSeraph.CHOIR_CRYSTALS * AstralSeraph.CHOIR_HEAL * (AstralSeraph.CHOIR_TICKS / 20.0);
        h.assertTrue(unbroken <= 0.25 + 1e-6, "its choir, never broken, mends " + unbroken + " of its health");
        h.succeed();
    }

    /** Self-heals (spec §4): a share of max health counts the health without the per-player bonus. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void selfHealsCountHealthWithoutThePerPlayerBonus(GameTestHelper h) {
        h.assertTrue(Math.abs(CelestialBoss.healBase(2500, 4, 0.5) - 1000) < 1e-6, "4 players at +50 %: 2500 heals as 1000");
        h.assertTrue(Math.abs(CelestialBoss.healBase(1600, 4, 0.2) - 1000) < 1e-6, "4 players at +20 % (Standard since 2026-12-04): 1600 heals as 1000");
        h.assertTrue(Math.abs(CelestialBoss.healBase(1000, 1, 0.5) - 1000) < 1e-6, "1 player: max health");
        h.assertTrue(Math.abs(CelestialBoss.healBase(1000, 0, 0.5) - 1000) < 1e-6, "no player counts as one");
        h.succeed();
    }

    /** Ticks before {@link #seraphChoirHealsWithoutThePerPlayerBonus} forces the choir. */
    private static final int HEAL_START = 20;

    /**
     * Self-heals (spec §4) on a real boss: an Astral Seraph with 4 players round it and a health per player of 0.5 (its max
     * health x2.5) heals {@link CelestialBoss#healBase()}, a 2.5th of its max health, x {@link AstralSeraph#CHOIR_HEAL} a
     * second for each standing choir crystal, not that share of its max health. In a batch of its own: its players count
     * for its health (the plan header's gotcha), and the choir edits the arena.
     * <p>
     * The health per player is set to 0.5 on purpose, the default before 2026-12-04 (now 0.2): the rule doesn't depend on
     * the value, and the larger bonus keeps the two answers far apart (a 2.5th of its max health against all of it, where
     * 0.2 gives a 1.6th).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "b1_balance_heal")
    public static void seraphChoirHealsWithoutThePerPlayerBonus(GameTestHelper h) {
        ServerPlayer[] players = {
                Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5)), Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 14.5)),
                Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 8.5)), Bosses2Tests.survivalPlayer(h, new Vec3(14.5, 2, 8.5))};
        AstralSeraph boss = AstralSeraphTests.seraph(h, new BlockPos(8, 2, 8), 2);
        boss.setNoAi(true);
        AstralSeraphTests.target(h, boss, players[0]);
        AiRuleTests.idle(boss);
        AstralSeraphTests.holdInPlace(h, () -> boss);
        // Standard without gear scaling and safety net, its health per player 0.5 (the old default, on purpose: above)
        BossTuning legacy = BossTuning.legacy();
        boss.retune(legacy.withPerPlayer(0.5));
        CoreTests.eq(h, 4, boss.participants().size(), "players round it");
        double scaled = CelestialBoss.scaledHealth(boss.baseMaxHealth() * legacy.health(), 4, 0.5);
        h.assertTrue(Math.abs(boss.effectiveMaxHealth() - scaled) < 1, "its health counts 4 players: " + boss.effectiveMaxHealth()
                + ", expected " + scaled);
        h.assertTrue(Math.abs(boss.healBase() - boss.getMaxHealth() / 2.5f) < 0.01f, "healBase " + boss.healBase()
                + " is its max health / 2.5 (" + boss.getMaxHealth() / 2.5f + ")");
        BossAttack choir = boss.attack("crystal_choir");
        int risen = HEAL_START + 1 + choir.impactTick() + 2;
        float[] health = {0};
        h.runAfterDelay(HEAL_START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(choir, players[0]);
        });
        h.runAfterDelay(risen, () -> {
            CoreTests.eq(h, AstralSeraph.CHOIR_CRYSTALS, boss.choirCrystals().size(), "crystals risen");
            boss.setHealth(boss.getMaxHealth() * 0.5f);
            health[0] = boss.getHealth();
        });
        h.runAfterDelay(risen + 40, () -> {
            float healed = boss.getHealth() - health[0];
            float want = 2 * AstralSeraph.CHOIR_CRYSTALS * AstralSeraph.CHOIR_HEAL * boss.healBase();
            float ofMax = 2 * AstralSeraph.CHOIR_CRYSTALS * AstralSeraph.CHOIR_HEAL * boss.getMaxHealth();
            h.assertTrue(Math.abs(healed - want) < 1, "two seconds of three crystals' healing: " + healed + ", expected " + want
                    + " (a share of its max health: " + ofMax + ")");
            AstralSeraphTests.done(h, boss, players);
            AstralSeraphTests.clearDrops(h, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(24));
            h.succeed();
        });
    }

    /** Colossus (spec §4): a lifted creature rests on the ground before a bullet lifts it again. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void colossusLiftsAgainOnlyAfterARest(GameTestHelper h) {
        int again = EnderColossus.BULLET_LEVITATION + EnderColossus.LEVITATION_REST;
        h.assertTrue(EnderColossus.liftsAgain(null, 100), "never lifted");
        h.assertFalse(EnderColossus.liftsAgain(100L, 100 + EnderColossus.BULLET_GAP), "the next bullet does not lift");
        h.assertFalse(EnderColossus.liftsAgain(100L, 100 + again - 1), "not before its rest");
        h.assertTrue(EnderColossus.liftsAgain(100L, 100 + again), "after its rest");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_levitation", timeoutTicks = 220)
    public static void colossusBulletsDoNotChainLevitation(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus c = h.spawn(Empire.COLOSSUS.get(), DifficultyWiringTests.AT);
        c.setNoAi(true);
        c.skipIntro();
        c.retune(BossTuning.legacy());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        Runnable shoot = () -> {
            ShulkerBullet bullet = EntityType.SHULKER_BULLET.create(h.getLevel());
            bullet.moveTo(victim.getX(), victim.getY() + 1, victim.getZ());
            h.getLevel().addFreshEntity(bullet);
            c.bulletHit(bullet, victim);
        };
        int t0 = 80;
        h.runAfterDelay(t0, () -> {
            float before = victim.getHealth();
            shoot.run();
            h.assertTrue(victim.getHealth() < before, "the first bullet hurts (the victim can be hurt by now)");
            h.assertTrue(victim.hasEffect(MobEffects.LEVITATION), "and lifts");
            victim.removeEffect(MobEffects.LEVITATION);
        });
        h.runAfterDelay(t0 + EnderColossus.BULLET_GAP, () -> {
            float before = victim.getHealth();
            shoot.run();
            h.assertTrue(victim.getHealth() < before, "the second bullet still hurts");
            h.assertFalse(victim.hasEffect(MobEffects.LEVITATION), "but lifts no more");
        });
        h.runAfterDelay(t0 + EnderColossus.BULLET_LEVITATION + EnderColossus.LEVITATION_REST, () -> {
            victim.setHealth(victim.getMaxHealth());
            shoot.run();
            h.assertTrue(victim.hasEffect(MobEffects.LEVITATION), "after its rest a bullet lifts again");
            CoreTests.cleanUp(h, c, victim);
            h.succeed();
        });
    }

    /** Colossus: a bullet never extends a levitation another source gave (inversion, gravity_well); it counts as the lift. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_levitation", timeoutTicks = 220)
    public static void colossusBulletsNeverExtendALevitation(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus c = h.spawn(Empire.COLOSSUS.get(), DifficultyWiringTests.AT);
        c.setNoAi(true);
        c.skipIntro();
        c.retune(BossTuning.legacy());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        Runnable shoot = () -> {
            ShulkerBullet bullet = EntityType.SHULKER_BULLET.create(h.getLevel());
            bullet.moveTo(victim.getX(), victim.getY() + 1, victim.getZ());
            h.getLevel().addFreshEntity(bullet);
            c.bulletHit(bullet, victim);
        };
        int t0 = 80;
        h.runAfterDelay(t0, () -> {
            victim.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 10, 0));
            float before = victim.getHealth();
            shoot.run();
            h.assertTrue(victim.getHealth() < before, "the bullet still hurts");
            MobEffectInstance fx = victim.getEffect(MobEffects.LEVITATION);
            h.assertTrue(fx != null && fx.getDuration() == 10 && fx.getAmplifier() == 0, "the other levitation is kept as it was (a bullet's 30 ticks would extend 10)");
            victim.removeEffect(MobEffects.LEVITATION);
        });
        h.runAfterDelay(t0 + EnderColossus.BULLET_GAP, () -> {
            shoot.run();
            h.assertFalse(victim.hasEffect(MobEffects.LEVITATION), "the levitation it found counted as a lift: no lift before the rest");
        });
        h.runAfterDelay(t0 + EnderColossus.BULLET_LEVITATION + EnderColossus.LEVITATION_REST, () -> {
            victim.setHealth(victim.getMaxHealth());
            shoot.run();
            h.assertTrue(victim.hasEffect(MobEffects.LEVITATION), "after its rest a bullet lifts again");
            CoreTests.cleanUp(h, c, victim);
            h.succeed();
        });
    }

    /** Colossus (spec §4): with its guards, never more than ADD_CAP adds; Riftlings fill only what is left. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_crowd", timeoutTicks = 100)
    public static void colossusCrowdStaysUnderItsCap(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus c = h.spawn(Empire.COLOSSUS.get(), DifficultyWiringTests.AT);
        c.setNoAi(true);
        c.skipIntro();
        List<SentinelConstruct> guards = new ArrayList<>();
        for (int k = 0; k < 4; k++) {
            SentinelConstruct g = h.spawn(Empire.SENTINEL.get(), new BlockPos(2 + 4 * k, 2, 2));
            g.setNoAi(true);
            g.setMinorBoss(true);
            g.setGuardOf(c);
            guards.add(g);
        }
        int made = c.summonMinions(4);
        h.assertTrue(made == EnderColossus.ADD_CAP - guards.size(), "with four guards exactly " + (EnderColossus.ADD_CAP - guards.size())
                + " Riftlings, made " + made);
        h.assertTrue(c.minionCount() == EnderColossus.ADD_CAP - guards.size(), "Riftlings alive: " + c.minionCount());
        h.assertTrue(c.minionCount() + guards.size() <= EnderColossus.ADD_CAP, "adds alive: " + (c.minionCount() + guards.size()));
        for (var m : c.minions()) m.discard();
        for (SentinelConstruct g : guards) g.discard();
        c.discard();
        h.succeed();
    }

    /**
     * Colossus, the real stage change (the framework summons its Riftlings before its guards step out): two guards from
     * an earlier stage, three more arriving, so the five guards leave room for one Riftling at most.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_crowd_stage", timeoutTicks = 120)
    public static void colossusStageChangeCrowdStaysUnderItsCap(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus c = h.spawn(Empire.COLOSSUS.get(), DifficultyWiringTests.AT);
        c.skipIntro();
        List<SentinelConstruct> old = new ArrayList<>();
        for (int k = 0; k < 2; k++) {
            SentinelConstruct g = h.spawn(Empire.SENTINEL.get(), new BlockPos(2 + 4 * k, 2, 2));
            g.setNoAi(true);
            g.setMinorBoss(true);
            g.setGuardOf(c);
            old.add(g);
        }
        c.setHealth(c.getMaxHealth() * 0.1f); // straight to stage 3: three Riftlings and three guards are called
        int[] worst = {0};
        for (int t = 5; t <= 90; t += 5) {
            h.runAfterDelay(t, () -> {
                int guards = (int) h.getLevel().getEntitiesOfClass(SentinelConstruct.class, c.getBoundingBox().inflate(64),
                        g -> g.isAlive() && c.getUUID().equals(g.guardOf())).size();
                worst[0] = Math.max(worst[0], guards + c.minionCount());
                h.assertTrue(guards + c.minionCount() <= EnderColossus.ADD_CAP, "adds alive: " + guards + " guards + " + c.minionCount() + " Riftlings");
            });
        }
        h.runAfterDelay(95, () -> {
            h.assertTrue(worst[0] >= 5, "the guards did arrive (most adds " + worst[0] + ")");
            for (var m : c.minions()) m.discard();
            for (SentinelConstruct g : h.getLevel().getEntitiesOfClass(SentinelConstruct.class, c.getBoundingBox().inflate(64))) g.discard();
            c.discard();
            h.succeed();
        });
    }

    /**
     * Colossus, stage 2's leftovers: two guards and two Riftlings alive when stage 3 brings three more guards. Seven adds
     * would stand, so the guard that makes it seven sends the youngest Riftling back into its rift: never more than
     * ADD_CAP, all five guards arrive, the older Riftling stays.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_crowd_dismiss", timeoutTicks = 160)
    public static void colossusDismissesTheYoungestRiftlingForAGuardOverTheCap(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus c = h.spawn(Empire.COLOSSUS.get(), DifficultyWiringTests.AT);
        c.skipIntro();
        for (int k = 0; k < 2; k++) {
            SentinelConstruct g = h.spawn(Empire.SENTINEL.get(), new BlockPos(2 + 4 * k, 2, 2));
            g.setNoAi(true);
            g.setMinorBoss(true);
            g.setGuardOf(c);
        }
        java.util.UUID[] ids = new java.util.UUID[2];
        h.runAfterDelay(2, () -> {
            h.assertTrue(c.summonMinions(1) == 1, "the first Riftling");
            ids[0] = c.minions().get(0).getUUID();
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(c.summonMinions(1) == 1, "the second Riftling");
            for (var m : c.minions()) if (!m.getUUID().equals(ids[0])) ids[1] = m.getUUID();
            h.assertTrue(ids[1] != null, "two different Riftlings");
            c.setHealth(c.getMaxHealth() * 0.1f); // stage 3: three more guards, no new Riftling
        });
        for (int t = 14; t <= 110; t += 2) {
            h.runAfterDelay(t, () -> {
                int guards = (int) h.getLevel().getEntitiesOfClass(SentinelConstruct.class, c.getBoundingBox().inflate(64),
                        g -> g.isAlive() && c.getUUID().equals(g.guardOf())).size();
                h.assertTrue(guards + c.minionCount() <= EnderColossus.ADD_CAP, "adds alive: " + guards + " guards + " + c.minionCount() + " Riftlings");
            });
        }
        h.runAfterDelay(120, () -> {
            var left = c.minions();
            int guards = (int) h.getLevel().getEntitiesOfClass(SentinelConstruct.class, c.getBoundingBox().inflate(64),
                    g -> g.isAlive() && c.getUUID().equals(g.guardOf())).size();
            h.assertTrue(guards == 5, "all five guards arrived: " + guards);
            h.assertTrue(left.size() == 1 && left.get(0).getUUID().equals(ids[0]), "the younger Riftling went, the older stays: " + left.size());
            h.assertTrue(h.getLevel().getEntity(ids[1]) == null || h.getLevel().getEntity(ids[1]).isRemoved(), "the younger Riftling is gone");
            for (var m : left) m.discard();
            for (SentinelConstruct g : h.getLevel().getEntitiesOfClass(SentinelConstruct.class, c.getBoundingBox().inflate(64))) g.discard();
            c.discard();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ Void Sovereign: the throne band and the Unmaking (Task 31)

    /**
     * Void Sovereign (spec §4): all its damage over time within R3 (half its typical hit a second): a pulse of the throne
     * band or the black hole's core is the rule's value, and at most one of them hurts a victim a second
     * ({@link VoidSovereign#DOT_GATE}), so with Wither II's 1 a second the sum stays within R3. BALANCE.md, Task 31.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void sovereignDamageOverTimeInBudget(GameTestHelper h) {
        double m = typicalHit("void_sovereign");
        double wither = 20.0 / (40 >> 1); // Wither II (its meteors, its cleave): 1 every 40 >> amplifier = 20 ticks
        double pulse = Math.min(8, floorTo(0.5 * m - wither, 0.5));
        CoreTests.eq(h, 20, VoidSovereign.DOT_GATE, "one pulse of its damage over time a victim a second");
        TuningTests.near(h, pulse, VoidSovereign.THRONE_DAMAGE, "the band's pulse is the rule's value");
        TuningTests.near(h, pulse, VoidSovereign.HOLE_DAMAGE, "the core's pulse is the rule's value");
        double most = Math.max(VoidSovereign.THRONE_DAMAGE, VoidSovereign.HOLE_DAMAGE) * 20.0 / VoidSovereign.DOT_GATE + wither;
        h.assertTrue(most <= 0.5 * m + 1e-6, "its damage over time a second, Wither included: " + most + " of " + 0.5 * m);
        h.succeed();
    }

    /**
     * Void Sovereign (spec §4): a blast of the Unmaking a single hit within R1, and one cast's blasts on a player who
     * stands still within the ultimate's R2 (3.5 typical hits), whole blasts only: {@link VoidSovereign#UNMAKING_HITS} of
     * them. BALANCE.md, Task 31.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void sovereignUnmakingInBudget(GameTestHelper h) {
        double m = typicalHit("void_sovereign"), budget = floorTo(3.5 * m, 0.5);
        double low = ceilTo(0.5 * m, 0.5), high = floorTo(2 * m, 0.5);
        h.assertTrue(VoidSovereign.UNMAKING_DAMAGE >= low - 1e-6 && VoidSovereign.UNMAKING_DAMAGE <= high + 1e-6,
                "a blast within R1 [" + low + ", " + high + "]: " + VoidSovereign.UNMAKING_DAMAGE);
        TuningTests.near(h, budget, VoidSovereign.UNMAKING_PLAYER_BUDGET, "the Unmaking's limit per player is the rule's value");
        CoreTests.eq(h, (int) Math.floor(budget / VoidSovereign.UNMAKING_DAMAGE + 1e-9), VoidSovereign.UNMAKING_HITS,
                "the Unmaking's blasts on a player are the rule's value");
        double cast = Math.min(VoidSovereign.UNMAKING_BLINKS, VoidSovereign.UNMAKING_HITS) * VoidSovereign.UNMAKING_DAMAGE;
        h.assertTrue(cast <= 3.5 * m + 1e-6, "one Unmaking on a player standing still: " + cast + " of " + 3.5 * m);
        // its aim counts the blasts that landed: each lands before the next blink is aimed
        h.assertTrue(VoidSovereign.UNMAKING_BLAST < VoidSovereign.UNMAKING_EVERY, "a blast lands before the next blink");
        h.succeed();
    }

    /** A Sovereign without AI and {@code n} loaded, tracked wraiths of its own (no AI), spread along the floor. */
    private static VoidSovereign sovereignWithWraiths(GameTestHelper h, int n, List<VoidWraith> into, ServerPlayer[] bystander) {
        // A wraith despawns at once when the nearest player is over 128 blocks off (the grid puts other tests' players
        // there), so a player of this test stands by it (removed by wraithTestDone).
        bystander[0] = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5));
        VoidSovereign boss = h.spawn(Abyss.VOID_SOVEREIGN.get(), DifficultyWiringTests.AT);
        boss.setNoAi(true);
        boss.skipIntro();
        for (int k = 0; k < n; k++) {
            VoidWraith w = Abyss.VOID_WRAITH.get().create(h.getLevel());
            w.moveTo(h.absoluteVec(new Vec3(2.5 + 3 * k, 4, 3.5)));
            w.setNoAi(true);
            h.getLevel().addFreshEntity(w);
            w.setSovereign(boss);
            into.add(w);
        }
        return boss;
    }

    /** Ends a wraith test: its wraiths, its Sovereign and its player go. */
    private static void wraithTestDone(GameTestHelper h, VoidSovereign boss, List<VoidWraith> ws, ServerPlayer bystander) {
        for (VoidWraith w : ws) if (!w.isRemoved()) w.discard();
        h.getLevel().getServer().getPlayerList().remove(bystander); // only the one this test made
        boss.discard();
        h.succeed();
    }

    /** Void Sovereign (spec 4): a wraith just unloaded still counts toward the cap for a while, so no fifth one comes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_wraith", timeoutTicks = 100)
    public static void sovereignCountsAnUnloadedWraith(GameTestHelper h) {
        List<VoidWraith> ws = new ArrayList<>();
        ServerPlayer[] who = new ServerPlayer[1];
        VoidSovereign boss = sovereignWithWraiths(h, VoidSovereign.WRAITH_CAP, ws, who);
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP, boss.wraithCount(), "four wraiths");
            ws.get(0).setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // its chunk unloaded: no longer in the level's lookup
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP - 1, boss.wraiths().size(), "three loaded");
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP, boss.wraithCount(), "but four toward the cap");
        });
        h.runAfterDelay(4 + VoidSovereign.WRAITH_GRACE, () -> {
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP - 1, boss.wraithCount(), "after the grace it is gone from the count");
            wraithTestDone(h, boss, ws, who[0]);
        });
    }

    /**
     * A wraith removed for good frees its slot at once, with no grace. The discard half pins the untrack hook in
     * {@code VoidWraith.remove} (a discarded wraith is gone from the lookup and would sit in the grace); the kill half pins
     * "no grace for a dying wraith" (it is not alive while it dies). The removal after the death is pinned by the next test.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_wraith_kill", timeoutTicks = 100)
    public static void sovereignFreesTheSlotOfAKilledWraith(GameTestHelper h) {
        List<VoidWraith> ws = new ArrayList<>();
        ServerPlayer[] who = new ServerPlayer[1];
        VoidSovereign boss = sovereignWithWraiths(h, VoidSovereign.WRAITH_CAP, ws, who);
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP, boss.wraithCount(), "four wraiths");
            ws.get(0).discard();
            ws.get(1).kill();
        });
        h.runAfterDelay(4, () -> CoreTests.eq(h, VoidSovereign.WRAITH_CAP - 2, boss.wraithCount(), "two slots free at once"));
        h.runAfterDelay(40, () -> {
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP - 2, boss.wraithCount(), "and still after the grace and the death animation");
            wraithTestDone(h, boss, ws, who[0]);
        });
    }

    /**
     * A killed wraith's slot stays free once its death is over and it has left the lookup: the count is not read while it
     * dies (reading it would drop the dying wraith as not alive), so only the untrack in {@code VoidWraith.remove(KILLED)}
     * keeps it from counting as a missing wraith in the grace.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_wraith_death", timeoutTicks = 100)
    public static void sovereignFreesTheSlotOfAWraithAfterItsDeath(GameTestHelper h) {
        List<VoidWraith> ws = new ArrayList<>();
        ServerPlayer[] who = new ServerPlayer[1];
        VoidSovereign boss = sovereignWithWraiths(h, VoidSovereign.WRAITH_CAP, ws, who);
        h.runAfterDelay(2, () -> ws.get(1).kill());
        h.runAfterDelay(2 + 30, () -> {
            h.assertTrue(ws.get(1).isRemoved(), "the dead wraith has left the level");
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP - 1, boss.wraithCount(), "its slot is free, not held by the grace");
            wraithTestDone(h, boss, ws, who[0]);
        });
    }

    /**
     * A wraith the Sovereign forgot (a long unload) and replaced, back with the cap already loaded, leaves at its check:
     * never a fifth. It is loaded from its saved data, as after an unload (it knows its Sovereign, which does not track it).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_wraith_return", timeoutTicks = 100)
    public static void sovereignSendsAwayAReturningFifthWraith(GameTestHelper h) {
        List<VoidWraith> ws = new ArrayList<>();
        ServerPlayer[] who = new ServerPlayer[1];
        VoidSovereign boss = sovereignWithWraiths(h, VoidSovereign.WRAITH_CAP, ws, who);
        VoidWraith fifth = Abyss.VOID_WRAITH.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Sovereign", boss.getUUID());
        fifth.readAdditionalSaveData(tag);
        fifth.moveTo(h.absoluteVec(new Vec3(8.5, 4, 8.5)));
        fifth.setNoAi(true);
        h.getLevel().addFreshEntity(fifth);
        h.runAfterDelay(2, () -> {
            h.assertFalse(fifth.isRemoved(), "the fifth has not checked yet");
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP, boss.wraithCount(), "four tracked");
        });
        h.runAfterDelay(VoidWraith.CHECK_TICKS + 6, () -> {
            h.assertTrue(fifth.isRemoved(), "the fifth left at its check");
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP, boss.wraithCount(), "four stay");
            for (VoidWraith w : ws) h.assertFalse(w.isRemoved(), "a tracked wraith stays");
            wraithTestDone(h, boss, ws, who[0]);
        });
    }
}
