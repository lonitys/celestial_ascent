package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.StormTitan;
import com.mojang.logging.LogUtils;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

/**
 * The attack survey (B1 spec §4: "the victim stands in every attack's area"; recorded: "the damage each attack deals, and
 * the damage over time per second (stacked hazards included)"), plan Task 20. One test per boss, each in its own bench
 * batch ({@code bench_survey_<boss>}, run only with {@code -Pbench}), on 2.0 only: Task 22 copies the fight bench into
 * 1.1.0, not this.
 * <p>
 * <b>The victim</b> is a survival test player in no armor, so a row reads an attack's raw damage, as
 * {@link BossReference}'s typical hit is meant (the gear score puts it through the armor formula), with 1024 max health
 * so nothing kills it, healed every tick and kept on its spot. Healing leaves its hurt immunity alone: vanilla's 10 ticks
 * after a hit (a test player counts them down in {@code ServerPlayer.tick}), so overlapping hits are swallowed, or cut to
 * what exceeds the last one, exactly as for a real player standing there, and the most health lost in any 20 ticks is
 * what such a player loses in a second, stacked hazards included. Its effects never tick (test players have none of
 * that), so an effect's own damage (Wither, poison) is not measured; they are cleared before each job.
 * <p>
 * <b>Jobs.</b> Each on a fresh boss loaded straight into the stage (no stage change, no intro: {@link #spawnInStage}),
 * standing at {@link #BOSS_AT} unable to walk ({@link #holdStill}), facing the victim to its north, at legacy tuning
 * (damage x1, no gear scaling, no safety net), every attack of its own on a long cooldown; the arena swept between jobs,
 * so nothing an attack left behind reaches the next. Per stage, first its <b>ambient</b> hazards: the boss idle for
 * {@link #AMBIENT} ticks with the victim {@link #NEAR} it (auras, the sky's strikes; logged as {@code hazard=ambient}).
 * Then each attack whose lowest stage this is, forced with the victim in its range (flying for an anti-air attack, whose
 * area is the air), recorded over the attack and {@link #TAIL} ticks after it (what it leaves lingering: pools, rain
 * still falling); each attack {@link #RUNS} times, as shots aimed or placed at random land differently each time
 * ({@link #combine}: the largest hit of them all, the rest from the median run). During attacks the ambient hazards that
 * would reach the victim are calm ({@link #calmAmbient}: the Storm Titan's sky, the Magma Titan's heat): they belong to
 * the ambient row. What a stage change sets up (the Seraph's pillars, the Herald's patches of sun fire, the Leviathan's
 * rifts) is not there: no stage change runs.
 * <p>
 * <b>Attribution.</b> Everything the boss deals in an attack's window is that attack's: no other attack runs, and once it
 * ended it goes back on the long cooldown its end replaced (any attack that ran anyway is listed as {@code also=}, the
 * same one again as {@code <id>(again)}). The part after the attack ended, its hazards and damage over time outliving it,
 * is also given on its own ({@code after}, and per second {@code dot}). The boss's adds (minions, wraiths, guards: hits
 * whose attacker is an entity other than the boss) are kept out of the attack's numbers and listed apart ({@code adds},
 * {@code addsHit}); the boss's projectiles and hazards are its own (their source's entity is the boss). The largest hit
 * is the hit as dealt (before the victim's immunity: {@code LivingIncomingDamageEvent}); totals are health lost.
 * <p>
 * <b>The capped hit</b> ({@code cappedShare}): what one player hit far above the 8 % cap really takes from a fresh boss
 * through the real {@code hurt} path (its armor, its own cuts), as a share of its effective max health, at legacy tuning
 * with one participant (the gear multipliers x1, no safety net, checked). The armor formula weighs a hit by its size, so
 * the share depends on the boss's max health: this is Standard's, one player. Task 23 decides the poise share with it.
 * <p>
 * <b>Log</b> (Task 21 reads it), one line per stage's ambient, one per attack and one per boss:
 * <pre>
 * [Survey] boss=&lt;id&gt; stage=&lt;0-2&gt; hazard=ambient maxHit= total= dps= hits= adds= addsHit= ticks=
 * [Survey] boss=&lt;id&gt; stage=&lt;0-2&gt; attack=&lt;id&gt; maxHit= total= worst= dps= after= dot= hits= adds= addsHit= length= last= runs= [also=]
 * [Survey] boss=&lt;id&gt; typicalHit= cappedShare= armor= toughness= attacks= hitting= maxDps= maxDot= ambientDps=
 * </pre>
 * {@code maxHit} the largest single hit (of all runs); {@code total} the health lost by a player who stands still (the
 * median run: it and the columns after {@code worst} are that run's); {@code worst} the largest total of the runs;
 * {@code dps} the most of the total in any 20 ticks; {@code hits} the hits that took health; {@code length} the attack's
 * ticks and {@code last} the tick (from its start) of its last damage, -1 for none: {@code last} near
 * {@code length + TAIL} means a hazard still hurt as the window closed. Damage in health points, shares as fractions.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AttackSurvey {
    private AttackSurvey() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String LOG = "[Survey]";
    /** Ticks recorded after an attack ends (lingering hazards), and between two jobs (the next boss settles in them). */
    static final int TAIL = 100, GAP = 20;
    /** Ticks a stage's ambient hazards are recorded (its auras and clocks: the sky strikes every 50, burns every 20). */
    static final int AMBIENT = 400;
    /** The window the damage per second is counted in. */
    static final int SECOND = 20;
    /** The victim's distance from the boss's middle: at least NEAR (the ambient spot), at most FAR (blocks). */
    static final double NEAR = 3, FAR = 10;
    /**
     * The boss stands on the floor here, facing the victim to its north; it cannot walk ({@link #holdStill}). Not sunk in
     * the floor as single-attack GameTests have it: a boss whose box is in a block cannot move at all (no dash, no
     * charge), and its low beams pass under the victim's feet.
     */
    static final BlockPos BOSS_AT = new BlockPos(8, 2, 13);
    /** The modifier that takes a surveyed boss's walking and flying speed to 0. */
    static final ResourceLocation STILL = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "survey_still");
    /** The test's timeout: every job of the longest moveset (about 11 000 ticks, the Sun Herald's) with room to spare. */
    static final int TIMEOUT = 30_000;

    @GameTestGenerator
    public static Collection<TestFunction> surveys() {
        List<TestFunction> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) {
            String name = BossBench.BATCH_PREFIX + "survey_" + boss;
            out.add(new TestFunction(name, name, CelestialAscent.MODID + ":" + CoreTests.FLOOR, TIMEOUT, 0, true, h -> run(h, boss)));
        }
        return out;
    }

    /**
     * What one attack (or a stage's ambient hazards: {@link AttackSurvey#AMBIENT_ID}) dealt to a player standing in it
     * ({@link AttackSurvey} has the columns). {@code after}, {@code dot}, {@code length} and {@code last} are 0, 0, 0 and
     * -1 for the ambient; {@code also} lists attacks that ran in the window besides it (none expected); {@code worst} the
     * largest total of its {@code runs} ({@link #combine}).
     */
    record Row(String attack, int stage, float maxHit, float total, float maxDps, float after, float dot, int hits, float adds,
               float addsHit, int length, int last, String also, float worst, int runs) {
        String line(String boss) {
            String head = LOG + " boss=" + boss + " stage=" + stage;
            String tail = also.isEmpty() ? "" : " also=" + also;
            if (attack.equals(AMBIENT_ID)) {
                return head + " hazard=" + AMBIENT_ID + String.format(Locale.ROOT,
                        " maxHit=%.2f total=%.2f dps=%.2f hits=%d adds=%.2f addsHit=%.2f", maxHit, total, maxDps, hits, adds, addsHit)
                        + " ticks=" + AMBIENT + tail;
            }
            return head + " attack=" + attack + String.format(Locale.ROOT,
                    " maxHit=%.2f total=%.2f worst=%.2f dps=%.2f after=%.2f dot=%.2f hits=%d adds=%.2f addsHit=%.2f",
                    maxHit, total, worst, maxDps, after, dot, hits, adds, addsHit) + " length=" + length + " last=" + last
                    + " runs=" + runs + tail;
        }
    }

    /**
     * One row of an attack's runs: the largest hits of them all (an aimed-at-random shot that missed in one run hit in
     * another), the rest from the run with the median total (the upper middle one: a real run's numbers together), its
     * worst total, and every attack noted besides it.
     */
    static Row combine(List<Row> runs) {
        List<Row> byTotal = runs.stream().sorted(Comparator.comparingDouble(Row::total)).toList();
        Row mid = byTotal.get(byTotal.size() / 2);
        float maxHit = 0, addsHit = 0;
        TreeSet<String> also = new TreeSet<>();
        for (Row r : runs) {
            maxHit = Math.max(maxHit, r.maxHit());
            addsHit = Math.max(addsHit, r.addsHit());
            if (!r.also().isEmpty()) also.addAll(List.of(r.also().split(",")));
        }
        return new Row(mid.attack(), mid.stage(), maxHit, mid.total(), mid.maxDps(), mid.after(), mid.dot(), mid.hits(), mid.adds(),
                addsHit, mid.length(), mid.last(), String.join(",", also), byTotal.get(byTotal.size() - 1).total(), runs.size());
    }

    /** The {@link Row#attack} of a stage's ambient row. */
    static final String AMBIENT_ID = "ambient";

    /** The median of the attacks' largest single hits (those that hit at all), rounded to 0.5: the boss's typical hit. */
    static double typicalHit(List<Row> rows) {
        List<Float> hits = rows.stream().map(Row::maxHit).filter(v -> v > 0.01f).sorted().toList();
        if (hits.isEmpty()) return 0;
        int n = hits.size();
        double median = n % 2 == 1 ? hits.get(n / 2) : (hits.get(n / 2 - 1) + hits.get(n / 2)) / 2.0;
        return Math.round(median * 2) / 2.0;
    }

    /** The most in any {@code window} ticks in a row of {@code perTick[from, to)} (0 for none). */
    static float mostIn(float[] perTick, int from, int to, int window) {
        float best = 0;
        for (int i = from; i < to; i++) {
            float sum = 0;
            for (int k = i; k < Math.min(to, i + window); k++) sum += perTick[k];
            best = Math.max(best, sum);
        }
        return best;
    }

    /** The sum of {@code perTick[from, to)}. */
    static float sum(float[] perTick, int from, int to) {
        float s = 0;
        for (int i = from; i < to; i++) s += perTick[i];
        return s;
    }

    /**
     * The survey's arithmetic: the typical hit (median of the hits, zeros left out, to 0.5), the most in a window, and the
     * row an attack's runs make.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void surveyArithmetic(GameTestHelper h) {
        CoreTests.eq(h, 12.0, typicalHit(List.of(row(0), row(14), row(9), row(12.2f))), "odd count: the middle one, rounded to 0.5");
        CoreTests.eq(h, 10.5, typicalHit(List.of(row(9), row(12.3f), row(0))), "even count: the mean of the middle two (10.65), rounded");
        CoreTests.eq(h, 0.0, typicalHit(List.of(row(0))), "no hit at all");
        float[] t = {0, 5, 0, 0, 3, 0, 4, 0};
        CoreTests.eq(h, 8f, mostIn(t, 0, t.length, 4), "the most in four ticks in a row (5 + 3)");
        CoreTests.eq(h, 7f, mostIn(t, 3, t.length, 4), "from tick 3 on (3 + 4)");
        CoreTests.eq(h, 0f, mostIn(t, 4, 4, 4), "an empty range");
        CoreTests.eq(h, 12f, sum(t, 0, t.length), "the sum");
        Row c = combine(List.of(run(0, 0, ""), run(6, 18, "x"), run(4, 12, ""), run(5, 9, "y,x")));
        CoreTests.eq(h, 6f, c.maxHit(), "runs: the largest hit of them all");
        CoreTests.eq(h, 12f, c.total(), "runs: the total of the median run (upper middle of 0, 9, 12, 18)");
        CoreTests.eq(h, 12f, c.maxDps(), "runs: the rest from that run");
        CoreTests.eq(h, 18f, c.worst(), "runs: the worst total");
        CoreTests.eq(h, "x,y", c.also(), "runs: every attack noted besides it");
        CoreTests.eq(h, 4, c.runs(), "runs: how many");
        h.succeed();
    }

    private static Row row(float maxHit) {
        return new Row("a", 0, maxHit, maxHit, maxHit, 0, 0, 1, 0, 0, 10, 1, "", maxHit, 1);
    }

    private static Row run(float maxHit, float total, String also) {
        return new Row("a", 0, maxHit, total, total, 0, 0, 1, 0, 0, 10, 1, also, total, 1);
    }

    /** Runs of each attack, each on a fresh boss: random aim and placement land differently each time ({@link #combine}). */
    static final int RUNS = 5;

    /** One job: a stage's ambient hazards (attack null) or one run of an attack in its lowest stage, each on a fresh boss. */
    private record Job(int stage, String attack) {}

    /** The survey running for each victim, by UUID (server thread): what its damage events go to ({@link Hits}). */
    private static final Map<UUID, Survey> RUNNING = new HashMap<>();

    /** The victim's damage events: the hit as dealt, and the health it took, for the survey running on it. */
    @EventBusSubscriber(modid = CelestialAscent.MODID)
    public static final class Hits {
        private Hits() {}

        /** The hit as dealt to the victim (lowest priority: after every other listener), before its hurt immunity. */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void incoming(LivingIncomingDamageEvent e) {
            if (RUNNING.isEmpty() || e.getEntity().level().isClientSide) return; // a dev client's /test shares this map
            Survey s = RUNNING.get(e.getEntity().getUUID());
            if (s != null) s.incoming(e.getSource(), e.getAmount());
        }

        /** The health a hit took from the victim (after its immunity cut it). */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void landed(LivingDamageEvent.Post e) {
            if (RUNNING.isEmpty() || e.getEntity().level().isClientSide) return;
            Survey s = RUNNING.get(e.getEntity().getUUID());
            if (s != null) s.landed(e.getSource(), e.getNewDamage());
        }
    }

    private static final class Survey {
        final GameTestHelper h;
        final String bossId;
        final EntityType<?> type;
        final ServerPlayer victim;
        final double floorY;
        final BossBench.Arena arena;
        final List<Job> jobs = new ArrayList<>();
        final List<Row> rows = new ArrayList<>(), ambient = new ArrayList<>();
        /** The runs of the attack being surveyed so far ({@link #RUNS} make its row). */
        final List<Row> runs = new ArrayList<>();
        double cappedShare, armor, toughness;
        boolean done;

        // The job running: its boss, its attack (null: the ambient), the victim's spot.
        Job job;
        CelestialBoss boss;
        BossAttack attack;
        Vec3 spot;
        int settle;
        boolean recording;
        /** Whether the attack was running at the last look (the tick before the one being counted); whether it has ended. */
        boolean running, ended;
        float[] own, adds;
        int at, endedAt;
        float maxHit, addsHit;
        int hits;
        final TreeSet<String> others = new TreeSet<>();

        // This tick's hits, from the damage events (counted at the test's tick, after the level's).
        float tickHit, tickAdds, tickAddsHit;
        int tickHits;

        Survey(GameTestHelper h, String bossId, EntityType<?> type, ServerPlayer victim, double floorY, BossBench.Arena arena) {
            this.h = h;
            this.bossId = bossId;
            this.type = type;
            this.victim = victim;
            this.floorY = floorY;
            this.arena = arena;
        }

        /** A hit by one of the boss's adds: its attacker is an entity other than the boss (the boss's own shots and hazards are its). */
        boolean fromAdd(DamageSource src) {
            Entity attacker = src.getEntity();
            return attacker != null && attacker != boss;
        }

        void incoming(DamageSource src, float amount) {
            if (!recording || !(amount > 0)) return;
            if (fromAdd(src)) tickAddsHit = Math.max(tickAddsHit, amount);
            else tickHit = Math.max(tickHit, amount);
        }

        void landed(DamageSource src, float damage) {
            if (!recording || !(damage > 0)) return;
            if (fromAdd(src)) tickAdds += damage;
            else tickHits++;
        }

        /** Ends the survey's hold on the world (once the test is done, however): the boss and the victim gone. */
        void close() {
            done = true;
            recording = false;
            RUNNING.remove(victim.getUUID());
            dropBoss();
            var list = h.getLevel().getServer().getPlayerList();
            if (list.getPlayer(victim.getUUID()) == victim) list.remove(victim);
        }

        void dropBoss() {
            if (boss == null) return;
            AiRuleTests.unpin(boss);
            if (!boss.isRemoved()) boss.discard();
            boss = null;
        }
    }

    static void run(GameTestHelper h, String bossId) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, bossId));
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);
        victim.setHealth(victim.getMaxHealth());
        // The bench's ground: chunks round the boss ticking, held for FailedTestCleanup, swept between jobs, given back in finish.
        BossBench.Arena arena = new BossBench.Arena(h, h.absolutePos(BOSS_AT), BossBench.CHUNKS);
        Survey s = new Survey(h, bossId, type, victim, h.absoluteVec(new Vec3(0, 2, 0)).y, arena);
        h.testInfo.addListener(new GameTestListener() {
            @Override
            public void testStructureLoaded(GameTestInfo test) {}

            @Override
            public void testPassed(GameTestInfo test, GameTestRunner runner) {
                s.close();
            }

            @Override
            public void testFailed(GameTestInfo test, GameTestRunner runner) {
                // Called from inside the test's tick: never throw out of it (the arena's listener sweeps, the runner frees the chunks).
                try {
                    s.close();
                } catch (RuntimeException e) {
                    LOGGER.warn("{} could not clean up after {}", LOG, test.getTestName(), e);
                }
            }

            @Override
            public void testAddedForRerun(GameTestInfo oldTest, GameTestInfo newTest, GameTestRunner runner) {}
        });
        RUNNING.put(victim.getUUID(), s);
        cappedHit(h, s);
        h.onEachTick(() -> step(h, s));
    }

    /**
     * The capped hit on a fresh boss in its first stage (and its moveset, for the jobs): one player hit far above the 8 %
     * cap through the real hurt path, with the gear multipliers at x1 and no safety net (legacy tuning), and no ward up.
     */
    private static void cappedHit(GameTestHelper h, Survey s) {
        CelestialBoss first = spawnInStage(h, s.type, 0);
        first.retune(BossTuning.legacy());
        GearScaling.Multipliers gear = first.gearMultipliers();
        if (gear.health() != 1 || gear.damage() != 1 || first.minFightTicks() != 0 || first.isWarded()) {
            h.fail(s.bossId + ": the capped hit needs gear x1, no safety net and no ward (gear " + gear
                    + ", min fight " + first.minFightTicks() + " ticks, warded " + first.isWarded() + ")");
        }
        first.invulnerableTime = 0;
        float before = first.getHealth();
        boolean hit = first.hurt(s.victim.damageSources().playerAttack(s.victim), 1e6f);
        s.cappedShare = (before - first.getHealth()) / first.getMaxHealth();
        s.armor = first.getAttributeValue(Attributes.ARMOR);
        s.toughness = first.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        if (!hit || !(s.cappedShare > 0) || s.cappedShare > 0.08 + 1e-4 || first.netHeld() != 0) {
            h.fail(s.bossId + ": the capped hit took " + s.cappedShare + " of its health (landed " + hit + ", net held "
                    + first.netHeld() + "): expected more than 0, at most the 8 % cap");
        }
        for (int stage = 0; stage <= 2; stage++) {
            s.jobs.add(new Job(stage, null));
            for (BossAttack a : first.moveset()) {
                if (a.minPhase() != stage) continue; // each in its lowest stage
                for (int k = 0; k < RUNS; k++) s.jobs.add(new Job(stage, a.id));
            }
        }
        first.discard();
    }

    /** A boss loaded straight into a stage (no stage change, no intro), on the floor at BOSS_AT, facing north. */
    static CelestialBoss spawnInStage(GameTestHelper h, EntityType<?> type, int stage) {
        CelestialBoss b = (CelestialBoss) type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", stage);
        tag.putBoolean("IntroDone", true);
        b.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(BOSS_AT));
        b.moveTo(pos.x, pos.y, pos.z, 180, 0);
        h.getLevel().addFreshEntity(b);
        return b;
    }

    /**
     * The victim whole again (health, no fire or frost; not its hurt immunity), its packets dropped (its test connection
     * keeps them all).
     */
    private static void heal(ServerPlayer p) {
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.setTicksFrozen(0);
        if (p.connection.getConnection().channel() instanceof EmbeddedChannel channel) channel.outboundMessages().clear();
    }

    /** The next job's boss and the victim's spot; it waits {@link #GAP} ticks before it starts. */
    private static void startJob(GameTestHelper h, Survey s) {
        s.job = s.jobs.remove(0);
        s.boss = spawnInStage(h, s.type, s.job.stage());
        s.boss.retune(BossTuning.legacy());
        holdStill(s.boss);
        AiRuleTests.idle(s.boss);
        AiRuleTests.pin(s.boss, s.victim);
        // The fresh boss's own attack: an attack's callbacks may act on the boss that built it.
        s.attack = s.job.attack() == null ? null : s.boss.attack(s.job.attack());
        if (s.job.attack() != null && s.attack == null) h.fail(s.bossId + ": a fresh boss has no attack " + s.job.attack());
        if (s.attack != null) calmAmbient(s.boss);
        double d = s.attack == null ? NEAR
                : Mth.clamp(Math.max(s.attack.minRange() + 1, NEAR), NEAR, Math.min(s.attack.maxRange() - 0.5, FAR));
        s.spot = new Vec3(s.boss.getX(), s.floorY, s.boss.getZ() - d);
        fly(s.victim, false); // flying only from the anti-air attack's start (begin): idle, the boss would answer it by itself
        s.victim.teleportTo(s.spot.x, s.spot.y, s.spot.z);
        s.boss.setTarget(s.victim);
        s.settle = GAP;
    }

    /** The victim flying (its abilities' flight: a flier to anti-air attacks) or not. */
    private static void fly(ServerPlayer p, boolean flies) {
        p.getAbilities().mayfly = flies;
        p.getAbilities().flying = flies;
        p.onUpdateAbilities();
    }

    /**
     * The boss never walks (or flies) after the victim: its speed attributes x0 (transient). Its attacks' own movement
     * (dashes, charges, leaps, blinks) does not go through them and moves it as in a fight. Its stuck rule (160 ticks out
     * of reach outside attacks) never comes: a job has at most GAP + TAIL ticks outside its attack.
     */
    private static void holdStill(CelestialBoss boss) {
        for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.FLYING_SPEED)) {
            AttributeInstance speed = boss.getAttribute(attribute);
            if (speed == null) continue;
            speed.addOrUpdateTransientModifier(new AttributeModifier(STILL, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /**
     * Calms what the boss deals near players on its own clocks during an attack's job (its stage's ambient row has it):
     * the Storm Titan's strikes from the sky (at random near players) and the Magma Titan's heat (summed into the same
     * burn as a pool's).
     */
    private static void calmAmbient(CelestialBoss boss) {
        if (boss instanceof StormTitan storm) storm.setSkyCalm(true);
        if (boss instanceof MagmaTitan magma) magma.setHeatCalm(true);
    }

    /** Starts recording the job: the attack forced (the ambient: the boss stays idle). */
    private static void begin(Survey s) {
        heal(s.victim);
        s.victim.removeAllEffects();
        int length = s.attack == null ? AMBIENT : s.attack.duration() + TAIL;
        s.own = new float[length];
        s.adds = new float[length];
        s.at = 0;
        s.endedAt = -1;
        s.maxHit = s.addsHit = 0;
        s.hits = 0;
        s.others.clear();
        s.tickHit = s.tickAdds = s.tickAddsHit = 0;
        s.tickHits = 0;
        // An anti-air attack's area is the air: its victim flies, as the player it is made for (it spares one on the ground).
        // Only now, as it is forced: the idle boss's anti-air attacks are free, and one fired in the settle would ground it.
        if (s.attack != null && s.attack.isAntiAir()) fly(s.victim, true);
        if (s.attack != null) s.boss.forceAttack(s.attack, s.victim);
        s.running = s.attack != null;
        s.ended = false;
        s.recording = true;
    }

    private static void step(GameTestHelper h, Survey s) {
        if (s.done) return;
        if (s.boss == null) {
            if (s.jobs.isEmpty()) {
                finish(h, s);
                return;
            }
            startJob(h, s);
        }
        if (s.recording) count(s);
        heal(s.victim);
        s.victim.teleportTo(s.spot.x, s.spot.y, s.spot.z);
        s.victim.setDeltaMovement(Vec3.ZERO);
        if (s.boss.isAlive()) s.boss.setTarget(s.victim);
        if (!s.recording) {
            if (s.settle > 0) s.settle--;
            else if (s.victim.tickCount > 61) begin(s); // the victim's own spawn protection over
            return;
        }
        // Whether the attack still runs, for the next tick's count. Its end gave it its own cooldown, after which the AI
        // would pick it again within the tail: back on the long one. Any attack starting after it is noted.
        BossAttack now = s.boss.currentAttack();
        if (s.attack != null && !s.ended && now != s.attack) {
            s.ended = true;
            AiRuleTests.idle(s.boss);
            s.boss.setCooldown(s.attack, 100_000); // an anti-air attack too
        }
        s.running = s.attack != null && !s.ended;
        if (now != null && (now != s.attack || s.ended)) s.others.add(now == s.attack ? now.id + "(again)" : now.id);
        if (s.at >= s.own.length) endJob(s);
    }

    /** Counts the level's tick just run: the health the victim lost, its adds' part, and the hits as dealt. */
    private static void count(Survey s) {
        float lost = Math.max(0, s.victim.getMaxHealth() - s.victim.getHealth());
        float adds = Math.min(lost, s.tickAdds), own = lost - adds;
        if (own > 0.001f && s.tickHit == 0) s.tickHit = own; // health lost past the damage events (none expected): one hit
        s.own[s.at] = own;
        s.adds[s.at] = adds;
        if (!s.running && s.endedAt < 0) s.endedAt = s.at;
        s.maxHit = Math.max(s.maxHit, s.tickHit);
        s.addsHit = Math.max(s.addsHit, s.tickAddsHit);
        s.hits += s.tickHits;
        s.tickHit = s.tickAdds = s.tickAddsHit = 0;
        s.tickHits = 0;
        s.at++;
    }

    /** The job's row, logged; its boss gone and the arena swept. */
    private static void endJob(Survey s) {
        s.recording = false;
        int n = s.own.length;
        int last = -1;
        for (int i = n - 1; i >= 0 && last < 0; i--) if (s.own[i] > 0) last = i + 1;
        float total = sum(s.own, 0, n);
        if (s.attack == null) {
            Row r = new Row(AMBIENT_ID, s.job.stage(), s.maxHit, total, mostIn(s.own, 0, n, SECOND), 0, 0, s.hits,
                    sum(s.adds, 0, n), s.addsHit, 0, -1, String.join(",", s.others), total, 1);
            s.ambient.add(r);
            LOGGER.info(r.line(s.bossId));
        } else {
            int end = s.endedAt < 0 ? n : s.endedAt;
            s.runs.add(new Row(s.attack.id, s.job.stage(), s.maxHit, total, mostIn(s.own, 0, n, SECOND), sum(s.own, end, n),
                    mostIn(s.own, end, n, SECOND), s.hits, sum(s.adds, 0, n), s.addsHit, s.attack.duration(), last,
                    String.join(",", s.others), total, 1));
            boolean more = !s.jobs.isEmpty() && s.attack.id.equals(s.jobs.get(0).attack());
            if (!more) { // its last run: one row of them all
                Row r = combine(s.runs);
                s.runs.clear();
                s.rows.add(r);
                LOGGER.info(r.line(s.bossId));
            }
        }
        s.dropBoss();
        s.arena.sweep();
    }

    private static void finish(GameTestHelper h, Survey s) {
        double typical = typicalHit(s.rows);
        long hitting = s.rows.stream().filter(r -> r.maxHit() > 0.01f).count();
        double maxDps = s.rows.stream().mapToDouble(Row::maxDps).max().orElse(0);
        double maxDot = s.rows.stream().mapToDouble(Row::dot).max().orElse(0);
        double ambientDps = s.ambient.stream().mapToDouble(Row::maxDps).max().orElse(0);
        LOGGER.info("{} boss={} typicalHit={} cappedShare={} armor={} toughness={} attacks={} hitting={} maxDps={} maxDot={}"
                + " ambientDps={}", LOG, s.bossId, typical, String.format(Locale.ROOT, "%.4f", s.cappedShare), s.armor, s.toughness,
                s.rows.size(), hitting, String.format(Locale.ROOT, "%.2f", maxDps), String.format(Locale.ROOT, "%.2f", maxDot),
                String.format(Locale.ROOT, "%.2f", ambientDps));
        s.close();
        s.arena.sweep();
        s.arena.release(); // before the test passes: see BossBench.Arena
        h.succeed();
    }
}
