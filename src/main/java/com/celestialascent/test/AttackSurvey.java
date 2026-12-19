package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.stars.AstralSeraph;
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
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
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
 * the damage over time per second (stacked hazards included)"). One test per boss, each in its own bench
 * batch ({@code bench_survey_<boss>}, run only with {@code -Pbench}), on 2.0 only: the fight bench's copy in
 * 1.1.0 leaves this out.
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
 * area is the air), {@link #RUNS} times, and again while none of its runs has landed, {@link #MAX_RUNS} runs at most:
 * shots aimed or placed at random land differently each time ({@link #combine}: the largest hit of them all, the rest
 * from the median run). During attacks the ambient hazards that would reach the victim are calm ({@link #calmAmbient}:
 * the Storm Titan's sky, the Magma Titan's heat): they belong to the ambient row.
 * <p>
 * <b>The window</b> of a run: the attack, then until it has been <b>quiet</b> for {@link #QUIET} ticks, so whatever it
 * leaves lingering (pools, fields, rain still falling, rifts still firing) is measured to the end. A tick is quiet when
 * the boss's own damage took nothing, and none of its projectiles flies and no warning zone stands (a shot may land long
 * after it was fired; a zone may still strike). At most {@link #MAX_TAIL} ticks after the attack, and never so long that
 * the boss's own stuck rule could blink it to the victim ({@link #FAR_IDLE}): a window closed that way, or one whose last
 * {@link #SECOND} ticks still saw damage, is {@code cut=true}.
 * <p>
 * <b>Attribution.</b> Everything the boss deals in an attack's window is that attack's: no other attack runs, and once it
 * ended it goes back on the long cooldown its end replaced (any attack that ran anyway is listed as {@code also=}, the
 * same one again as {@code <id>(again)}). The part after the attack ended, its hazards and damage over time outliving it,
 * is also given on its own ({@code after}, and per second {@code dot}). The boss's adds (minions, wraiths, guards: hits
 * whose attacker is an entity other than the boss) are kept out of the attack's numbers and listed apart ({@code adds},
 * {@code addsHit}); the boss's projectiles and hazards are its own (their source's entity is the boss). The largest hit
 * is the hit as dealt (before the victim's immunity: {@code LivingIncomingDamageEvent}); totals are health lost.
 * <p>
 * <b>Not measured</b> (a row reading 0 does not make an attack harmless; {@code note=} says why, {@link #NOTES}):
 * <ul>
 * <li>what moves the victim: pulls into a maw or a crash ({@code note=pull}), chains that hurt only who strays
 *     ({@code chains}), throws ({@code throw}): the victim never moves;</li>
 * <li>an area away from the boss's middle: the Void Sovereign's throne band, 6 to 18 blocks out ({@code far_band}); the
 *     Storm Titan's eye is calm where the victim stands ({@code calm_eye});</li>
 * <li>what needs the fight's leftovers: the Frost Titan's shatter bursts the frost it left ({@code needs_frost});</li>
 * <li>summons (their damage is the adds': {@code summons}), heals, shells, shields, walls, water;</li>
 * <li>a delayed part that shows nothing for {@link #QUIET} ticks (no warning zone, no projectile) comes after the window
 *     closed: the Astral Seraph's choir crystals, left standing, burst for 12 within 4 blocks 300 ticks after the choir,
 *     their warning only 40 ticks before ({@code heal,late_burst});</li>
 * <li>what a stage change sets up (no stage change runs; the ambient row of each stage names what it lacks,
 *     {@link #STAGE_SETUP}, by the log's stage 1 and 2, the boss's second and third): the Frost Titan's frost field
 *     slows only (no note); the Tide Titan's risen tide (both); the Storm Titan's lightning rods (both: grown in its second
 *     stage, standing in its third); the Magma Titan's cracks (both) and streams (third only); the Sentinel's pylons
 *     (both); the Colossus's pillars and guards (both); the Seraph's pillars (both: raised in its second stage, standing
 *     in its third); the Leviathan's broken rim and its rifts (third only); the Herald's patches of sun fire (both); the
 *     Void Sovereign's stage changes set nothing up;</li>
 * <li>combos: only single attacks are forced (a combo's links are attacks of the moveset, each surveyed on its own).</li>
 * </ul>
 * <b>The capped hit</b> ({@code cappedShare}): what one player hit far above the 8 % cap really takes from a fresh boss
 * through the real {@code hurt} path (its armor, its own cuts), as a share of its effective max health, at legacy tuning
 * with one participant (the gear multipliers x1, no safety net, no ward, checked). The armor formula weighs a hit by its
 * size, so the share depends on the boss's max health: this is Standard's, one player. The poise share (BALANCE.md) is
 * set with it.
 * <p>
 * <b>Log</b> (the reference rows are read from it), one line per stage's ambient, one per attack and one per boss:
 * <pre>
 * [Survey] boss=&lt;id&gt; stage=&lt;0-3&gt; hazard=ambient maxHit= total= avg= dps= hits= adds= addsHit= ticks= [also=] [note=]
 * [Survey] boss=&lt;id&gt; stage=&lt;0-3&gt; attack=&lt;id&gt; maxHit= total= worst= dps= after= dot= hits= adds= addsHit= length= last= ticks=
 *          runs= landed=&lt;k&gt;/&lt;n&gt; cut= [also=] [note=]
 * [Survey] boss=&lt;id&gt; typicalHit= cappedShare= armor= toughness= attacks= hitting= maxDps= maxDot= ambientDps=
 * </pre>
 * (an attack's line is one line). {@code maxHit} the largest single hit (of all runs); {@code total} the health lost by a
 * player who stands still (the median run: it and the columns after {@code worst} are that run's); {@code worst} the
 * largest total of the runs; {@code avg} the ambient's mean per second; {@code dps} the most of the total in any 20
 * ticks; {@code hits} the hits that took health; {@code length} the attack's ticks, {@code last} the tick (from its start)
 * of its last damage, -1 for none, and {@code ticks} how long the window was; {@code landed} how many runs took health;
 * {@code cut} whether any run's window closed before its hazards were done. Damage in health points, shares as
 * fractions.
 * <p>
 * <b>Tier V</b> (B2a, {@code bench_survey_tier5_<boss>}, generated by AscensionBenchTests): the same jobs with each
 * job's boss at tier V under Finale with the gear scaling's top damage ({@code OneShotCapTests.worst()}) instead of
 * legacy tuning; the rows are logged with the boss as {@code <id>_tier5}, and instead of the typical-hit pin the survey
 * fails on any hit above the boss's one-shot cap ({@link #capProblems}). The cap acts on the hit before armor (its
 * listener at HIGH sets the incoming amount to at most {@link OneShotCap#capOf}, the pre-armor number whose hit the
 * row's reference armor takes down to {@link OneShotCap#limit}, 16), and the recorder reads that same incoming amount
 * at LOWEST, after the cap; so the check compares like with like: the largest incoming hit, before armor, against
 * {@code capOf(row)}. The victim wears no armor and has no defence, so nothing cuts the capped hit before the recorder.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AttackSurvey {
    private AttackSurvey() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String LOG = "[Survey]";
    public static final String LOG_CAP = "[SurveyCap]";
    /** How far a recorded hit may pass {@link OneShotCap#capOf} and still count as capped: the listener sets a float. */
    static final double CAP_MARGIN = 1e-3;
    /** Ticks between two jobs (the next boss settles in them). */
    static final int GAP = 20;
    /** Quiet ticks that end an attack's window once it is over; the most it records after the attack. */
    static final int QUIET = 60, MAX_TAIL = 400;
    /**
     * Ticks outside an attack, more than {@link #STUCK_DISTANCE} blocks from the victim, at which a window closes (cut):
     * the boss's own stuck rule blinks it to its target after 160 such ticks (CelestialBoss.antiCheese), counted only
     * while its path is done, so never sooner than this count.
     */
    static final int FAR_IDLE = 150;
    static final double STUCK_DISTANCE = 6;
    /** Ticks a stage's ambient hazards are recorded: a minute (the sky strikes every 50 ticks at random, burns every 20). */
    static final int AMBIENT = 1200;
    /** The window the damage per second is counted in. */
    static final int SECOND = 20;
    /** The victim's distance from the boss's middle: at least NEAR (the ambient spot), at most FAR (blocks). */
    static final double NEAR = 3, FAR = 10;
    /** Blocks round the boss in which its projectiles and warning zones are looked for. */
    static final double REACH = 64;
    /**
     * The boss stands on the floor here, facing the victim to its north; it cannot walk ({@link #holdStill}). Not sunk in
     * the floor as single-attack GameTests have it: a boss whose box is in a block cannot move at all (no dash, no
     * charge), and its low beams pass under the victim's feet.
     */
    static final BlockPos BOSS_AT = new BlockPos(8, 2, 13);
    /** The modifier that takes a surveyed boss's walking and flying speed to 0. */
    static final ResourceLocation STILL = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "survey_still");
    /** Runs of each attack, each on a fresh boss; more while none has landed, up to MAX_RUNS ({@link #combine}). */
    static final int RUNS = 5, MAX_RUNS = 15;
    /**
     * The test's timeout: every job of the longest survey (the Void Sovereign's, about 30 000 ticks with its re-runs of the
     * attacks that never reach a victim standing still) with room to spare.
     */
    static final int TIMEOUT = 80_000;
    /** The tier V survey's timeout ({@code bench_survey_tier5_<boss>}, AscensionBenchTests): twice {@link #TIMEOUT}. */
    static final int TIER5_TIMEOUT = TIMEOUT * 2;

    /**
     * Why an attack reads 0 here though it hurts players ("boss/attack": the {@code note=} of its row): the survey's victim
     * stands still where the boss's middle is near, alone, without what the fight left (see the class: Not measured).
     */
    static final Map<String, String> NOTES = Map.ofEntries(
            Map.entry("frost_titan/glacier_wall", "wall"),
            Map.entry("frost_titan/shatter", "needs_frost"),
            Map.entry("tide_titan/rising_tide", "water"),
            Map.entry("tide_titan/undertow", "pull"),
            Map.entry("storm_titan/eye_of_storm", "calm_eye"),
            Map.entry("magma_titan/obsidian_shell", "shell"),
            Map.entry("sentinel_construct/shield_drones", "shield"),
            Map.entry("sentinel_construct/self_repair", "heal"),
            Map.entry("ender_colossus/healing_crystals", "heal"),
            Map.entry("astral_seraph/crystal_wardens", "summons"),
            Map.entry("astral_seraph/crystal_choir", "heal,late_burst"),
            Map.entry("nebula_leviathan/starspawn", "summons"),
            Map.entry("nebula_leviathan/gravity_tide", "pull"),
            Map.entry("sun_herald/solar_wind", "throw"),
            Map.entry("void_sovereign/wraith_call", "summons"),
            Map.entry("void_sovereign/void_chains", "chains"),
            Map.entry("void_sovereign/abyssal_throne", "far_band"));

    /**
     * What the stage changes up to a stage set up (still standing in a real fight) and the survey, loading the boss
     * straight into it, lacks: by "boss/stage", the log's stage (1: the boss's second, 2: its third), the {@code note=} of
     * that stage's ambient row. Read from each boss's onPhaseChange (the class: Not measured).
     */
    static final Map<String, String> STAGE_SETUP = Map.ofEntries(
            Map.entry("tide_titan/1", "no_risen_tide"), Map.entry("tide_titan/2", "no_risen_tide"),
            Map.entry("storm_titan/1", "no_rods"), Map.entry("storm_titan/2", "no_rods"),
            Map.entry("magma_titan/1", "no_cracks"), Map.entry("magma_titan/2", "no_cracks_streams"),
            Map.entry("sentinel_construct/1", "no_pylons"), Map.entry("sentinel_construct/2", "no_pylons"),
            Map.entry("ender_colossus/1", "no_pillars_guards"), Map.entry("ender_colossus/2", "no_pillars_guards"),
            Map.entry("astral_seraph/1", "no_pillars"), Map.entry("astral_seraph/2", "no_pillars"),
            Map.entry("nebula_leviathan/2", "no_rim_rifts"),
            Map.entry("sun_herald/1", "no_sun_fire_patches"), Map.entry("sun_herald/2", "no_sun_fire_patches"));

    @GameTestGenerator
    public static Collection<TestFunction> surveys() {
        List<TestFunction> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) {
            String name = BossBench.BATCH_PREFIX + "survey_" + boss;
            out.add(BenchCompat.benchTest(name, boss, TIMEOUT, h -> run(h, boss))); // his with sky access: his finale flies
        }
        return out;
    }

    /**
     * What one attack (or a stage's ambient hazards: {@link AttackSurvey#AMBIENT_ID}) dealt to a player standing in it
     * ({@link AttackSurvey} has the columns; {@link Builder} makes one). {@code after}, {@code dot}, {@code length} and
     * {@code last} are 0, 0, 0 and -1 for the ambient; {@code also} lists attacks that ran in the window besides it (none
     * expected); {@code worst}, {@code runs}, {@code landed} and {@code cut} are over its runs ({@link #combine}).
     */
    record Row(String attack, int stage, float maxHit, float total, float worst, float maxDps, float after, float dot, int hits,
               float adds, float addsHit, int length, int last, int ticks, int runs, int landed, boolean cut, String also,
               String note) {
        String line(String boss) {
            String head = LOG + " boss=" + boss + " stage=" + stage;
            String tail = (also.isEmpty() ? "" : " also=" + also) + (note.isEmpty() ? "" : " note=" + note);
            if (attack.equals(AMBIENT_ID)) {
                return head + " hazard=" + AMBIENT_ID + String.format(Locale.ROOT,
                        " maxHit=%.2f total=%.2f avg=%.2f dps=%.2f hits=%d adds=%.2f addsHit=%.2f", maxHit, total,
                        total * SECOND / Math.max(1, ticks), maxDps, hits, adds, addsHit) + " ticks=" + ticks + tail;
            }
            return head + " attack=" + attack + String.format(Locale.ROOT,
                    " maxHit=%.2f total=%.2f worst=%.2f dps=%.2f after=%.2f dot=%.2f hits=%d adds=%.2f addsHit=%.2f",
                    maxHit, total, worst, maxDps, after, dot, hits, adds, addsHit) + " length=" + length + " last=" + last
                    + " ticks=" + ticks + " runs=" + runs + " landed=" + landed + "/" + runs + " cut=" + cut + tail;
        }

        /** Whether this run took health from the victim (by the boss's own damage). */
        boolean took() {
            return total > 0.01f;
        }

        /** A row by name: what it is, then what it measured (unset: none; one run, landed if it took health). */
        static final class Builder {
            private final String attack;
            private final int stage;
            private float maxHit, total, maxDps, after, dot, adds, addsHit;
            private float worst = Float.NaN;
            private int hits, length, last = -1, ticks, runs = 1, landed = -1;
            private boolean cut;
            private String also = "", note = "";

            Builder(String attack, int stage) {
                this.attack = attack;
                this.stage = stage;
            }

            Builder hit(float maxHit, int hits) {
                this.maxHit = maxHit;
                this.hits = hits;
                return this;
            }

            Builder loss(float total, float maxDps) {
                this.total = total;
                this.maxDps = maxDps;
                return this;
            }

            Builder after(float after, float dot) {
                this.after = after;
                this.dot = dot;
                return this;
            }

            Builder adds(float adds, float addsHit) {
                this.adds = adds;
                this.addsHit = addsHit;
                return this;
            }

            Builder timing(int length, int last, int ticks) {
                this.length = length;
                this.last = last;
                this.ticks = ticks;
                return this;
            }

            Builder runs(int runs, int landed, float worst) {
                this.runs = runs;
                this.landed = landed;
                this.worst = worst;
                return this;
            }

            Builder cut(boolean cut) {
                this.cut = cut;
                return this;
            }

            Builder also(String also) {
                this.also = also;
                return this;
            }

            Builder note(String note) {
                this.note = note == null ? "" : note;
                return this;
            }

            Row build() {
                float w = Float.isNaN(worst) ? total : worst;
                int l = landed >= 0 ? landed : (total > 0.01f ? 1 : 0);
                return new Row(attack, stage, maxHit, total, w, maxDps, after, dot, hits, adds, addsHit, length, last, ticks, runs,
                        l, cut, also, note);
            }
        }
    }

    /**
     * One row of an attack's runs: the largest hits of them all (an aimed-at-random shot that missed in one run hit in
     * another), the rest from the run with the median total (the upper middle one: a real run's numbers together), its
     * worst total, how many runs took health, whether any was cut short, and every attack noted besides it.
     */
    static Row combine(List<Row> runs) {
        List<Row> byTotal = runs.stream().sorted(Comparator.comparingDouble(Row::total)).toList();
        Row mid = byTotal.get(byTotal.size() / 2);
        float maxHit = 0, addsHit = 0;
        int landed = 0;
        boolean cut = false;
        TreeSet<String> also = new TreeSet<>();
        for (Row r : runs) {
            maxHit = Math.max(maxHit, r.maxHit());
            addsHit = Math.max(addsHit, r.addsHit());
            if (r.took()) landed++;
            cut |= r.cut();
            if (!r.also().isEmpty()) also.addAll(List.of(r.also().split(",")));
        }
        return new Row.Builder(mid.attack(), mid.stage()).hit(maxHit, mid.hits()).loss(mid.total(), mid.maxDps())
                .after(mid.after(), mid.dot()).adds(mid.adds(), addsHit).timing(mid.length(), mid.last(), mid.ticks())
                .runs(runs.size(), landed, byTotal.get(byTotal.size() - 1).total()).cut(cut).also(String.join(",", also))
                .note(mid.note()).build();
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
     * Whether an attack needs another run: fewer than {@link #RUNS} so far, or none of them took health and fewer than
     * {@link #MAX_RUNS} were run.
     */
    static boolean needsAnotherRun(List<Row> runs) {
        if (runs.size() < RUNS) return true;
        return runs.size() < MAX_RUNS && runs.stream().noneMatch(Row::took);
    }

    /**
     * The survey's arithmetic: the typical hit (median of the hits, zeros left out, to 0.5), the most in a window, the
     * row an attack's runs make, and when an attack runs again.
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
        Row c = combine(List.of(run(0, 0, "", false), run(6, 18, "x", true), run(4, 12, "", false), run(5, 9, "y,x", false)));
        CoreTests.eq(h, 6f, c.maxHit(), "runs: the largest hit of them all");
        CoreTests.eq(h, 12f, c.total(), "runs: the total of the median run (upper middle of 0, 9, 12, 18)");
        CoreTests.eq(h, 12f, c.maxDps(), "runs: the rest from that run");
        CoreTests.eq(h, 18f, c.worst(), "runs: the worst total");
        CoreTests.eq(h, "x,y", c.also(), "runs: every attack noted besides it");
        CoreTests.eq(h, 4, c.runs(), "runs: how many");
        CoreTests.eq(h, 3, c.landed(), "runs: how many took health");
        CoreTests.eq(h, true, c.cut(), "runs: one was cut short");
        List<Row> none = new ArrayList<>();
        for (int k = 0; k < RUNS; k++) none.add(run(0, 0, "", false));
        CoreTests.eq(h, true, needsAnotherRun(none), "five runs and none landed: once more");
        none.set(2, run(4, 4, "", false));
        CoreTests.eq(h, false, needsAnotherRun(none), "five runs, one landed: done");
        while (none.size() < MAX_RUNS) none.add(run(0, 0, "", false));
        none.set(2, run(0, 0, "", false));
        CoreTests.eq(h, false, needsAnotherRun(none), "at most fifteen runs");
        h.succeed();
    }

    private static Row row(float maxHit) {
        return new Row.Builder("a", 0).hit(maxHit, 1).loss(maxHit, maxHit).timing(10, 1, 20).build();
    }

    private static Row run(float maxHit, float total, String also, boolean cut) {
        return new Row.Builder("a", 0).hit(maxHit, 1).loss(total, total).timing(10, 1, 20).cut(cut).also(also).build();
    }

    /** One job: a stage's ambient hazards (attack null) or one run of an attack in its lowest stage, each on a fresh boss. */
    record Job(int stage, String attack) {}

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
        final boolean tier5;
        final List<Job> jobs = new ArrayList<>();
        final List<Row> rows = new ArrayList<>(), ambient = new ArrayList<>();
        /** The runs of the attack being surveyed so far ({@link #needsAnotherRun}). */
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
        /** Quiet ticks in a row since the attack ended; ticks outside an attack far from the victim (its stuck count). */
        int quiet, farTicks;
        float maxHit, addsHit;
        int hits;
        final TreeSet<String> others = new TreeSet<>();

        // This tick's hits, from the damage events (counted at the test's tick, after the level's).
        float tickHit, tickAdds, tickAddsHit;
        int tickHits;

        Survey(GameTestHelper h, String bossId, EntityType<?> type, ServerPlayer victim, double floorY, BossBench.Arena arena,
               boolean tier5) {
            this.h = h;
            this.bossId = bossId;
            this.type = type;
            this.victim = victim;
            this.floorY = floorY;
            this.arena = arena;
            this.tier5 = tier5;
        }

        /** The boss's name in the log: its id, {@code <id>_tier5} for the tier V survey. */
        String label() {
            return tier5 ? bossId + "_tier5" : bossId;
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
        run(h, bossId, false);
    }

    /** A survey of one boss; {@code tier5}: at tier V's worst case, checked against the one-shot cap (B2a). */
    static void run(GameTestHelper h, String bossId, boolean tier5) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, bossId));
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);
        victim.setHealth(victim.getMaxHealth());
        // The bench's ground: chunks round the boss ticking, held for FailedTestCleanup, swept between jobs, given back in finish.
        BossBench.Arena arena = new BossBench.Arena(h, h.absolutePos(BOSS_AT), BossBench.CHUNKS);
        Survey s = new Survey(h, bossId, type, victim, h.absoluteVec(new Vec3(0, 2, 0)).y, arena, tier5);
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
        BossBench.later(h, 1, () -> tick(h, s));
    }

    /**
     * One survey tick, then the next one scheduled: one entry at a time ({@link BossBench#later}), where
     * {@code onEachTick} would put one per tick of the timeout in the test's schedule, which it walks whole every tick.
     */
    private static void tick(GameTestHelper h, Survey s) {
        step(h, s);
        if (!s.done) BossBench.later(h, 1, () -> tick(h, s));
    }

    /**
     * The capped hit on a fresh boss in its first stage (and its moveset, for the jobs): one player hit far above the 8 %
     * cap through the real hurt path, with the gear multipliers at x1 and no safety net (legacy tuning), and no ward up:
     * neither the projectile ward nor the Astral Seraph's pillars (the pillars' 0.7 is a factor of their own).
     */
    private static void cappedHit(GameTestHelper h, Survey s) {
        CelestialBoss first = spawnInStage(h, s.type, 0);
        first.retune(BossTuning.legacy());
        GearScaling.Multipliers gear = first.gearMultipliers();
        boolean pillars = first instanceof AstralSeraph seraph && seraph.shielded();
        if (gear.health() != 1 || gear.damage() != 1 || first.minFightTicks() != 0 || first.isWarded() || pillars) {
            h.fail(s.bossId + ": the capped hit needs gear x1, no safety net and no ward (gear " + gear + ", min fight "
                    + first.minFightTicks() + " ticks, warded " + first.isWarded() + ", pillar ward " + pillars + ")");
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
        s.jobs.addAll(jobs(first));
        first.discard();
    }

    /**
     * The survey's jobs for a boss, in their order: stage by stage from 0 to {@link #lastStage}, its ambient hazards, then
     * each attack whose lowest stage it is, {@link #RUNS} times (FinaleBenchTests reads his).
     */
    static List<Job> jobs(CelestialBoss first) {
        List<Job> out = new ArrayList<>();
        for (int stage = 0; stage <= lastStage(first); stage++) {
            out.add(new Job(stage, null));
            for (BossAttack a : first.moveset()) {
                if (a.minPhase() != stage) continue; // each in its lowest stage
                for (int k = 0; k < RUNS; k++) out.add(new Job(stage, a.id));
            }
        }
        return out;
    }

    /**
     * The last stage the survey walks (B3a decision E4h): every stage of the boss, its stage list's length, so a boss with
     * more than three is surveyed in all of them. The First Ascendant's stage 5, his ascended form, too (a knight loaded
     * into it is the flying giant at his first AI step). The ten others: 2, as before.
     */
    static int lastStage(CelestialBoss boss) {
        return CelestialBoss.stagesOf(boss.bossId().getPath()).length;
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
        tune(s);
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
        s.farTicks = 0;
    }

    /** A job's boss: legacy tuning (the survey's raw numbers), or tier V's worst case for the cap check (B2a). */
    private static void tune(Survey s) {
        if (!s.tier5) {
            s.boss.retune(BossTuning.legacy());
            return;
        }
        s.boss.retune(OneShotCapTests.worst());
        s.boss.setAscensionTier(AscensionTier.V);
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
     * of reach outside attacks) never comes: a window closes before ({@link #FAR_IDLE}).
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
        int length = s.attack == null ? AMBIENT : s.attack.duration() + MAX_TAIL + 1;
        s.own = new float[length];
        s.adds = new float[length];
        s.at = 0;
        s.endedAt = -1;
        s.quiet = 0;
        s.maxHit = s.addsHit = 0;
        s.hits = 0;
        s.others.clear();
        s.tickHit = s.tickAdds = s.tickAddsHit = 0;
        s.tickHits = 0;
        s.running = s.attack != null;
        s.ended = false;
        s.recording = true; // before the attack starts: a hit of its onStart counts
        // An anti-air attack's area is the air: its victim flies, as the player it is made for (it spares one on the ground).
        // Only now, as it is forced: the idle boss's anti-air attacks are free, and one fired in the settle would ground it.
        if (s.attack != null && s.attack.isAntiAir()) fly(s.victim, true);
        if (s.attack != null) s.boss.forceAttack(s.attack, s.victim);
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
        BossAttack now = s.boss.currentAttack();
        // The boss's stuck count, at its fastest: outside attacks, far from the victim (an attack holds it, nearness ends it).
        if (now == null) s.farTicks = s.boss.distanceTo(s.victim) > STUCK_DISTANCE ? s.farTicks + 1 : 0;
        if (!s.recording) {
            if (s.settle > 0) s.settle--;
            else if (s.victim.tickCount > 61) begin(s); // the victim's own spawn protection over
            return;
        }
        if (s.attack == null) {
            if (now != null) s.others.add(now.id);
            if (s.at >= s.own.length) endJob(s, false);
            return;
        }
        // Whether the attack still runs, for the next tick's count. Its end gave it its own cooldown, after which the AI
        // would pick it again: back on the long one. Any attack starting after it is noted.
        if (!s.ended && now != s.attack) {
            s.ended = true;
            AiRuleTests.idle(s.boss);
            s.boss.setCooldown(s.attack, 100_000); // an anti-air attack too
        }
        s.running = !s.ended;
        if (now != null && (now != s.attack || s.ended)) s.others.add(now == s.attack ? now.id + "(again)" : now.id);
        if (s.ended) s.quiet = s.own[s.at - 1] > 0 || lingering(s) ? 0 : s.quiet + 1;
        if (s.ended && s.quiet >= QUIET) endJob(s, false);
        else if (s.at >= s.own.length || (s.ended && s.at - s.endedAt >= MAX_TAIL) || s.farTicks >= FAR_IDLE) endJob(s, true);
    }

    /** Whether something of the boss's may still strike: a projectile of its in flight, or a warning zone (the job's only boss's). */
    private static boolean lingering(Survey s) {
        AABB box = s.boss.getBoundingBox().inflate(REACH);
        if (!s.boss.level().getEntitiesOfClass(Projectile.class, box, p -> p.getOwner() == s.boss).isEmpty()) return true;
        return !s.boss.level().getEntitiesOfClass(WarningZone.class, box, z -> !z.isRemoved()).isEmpty();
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

    /**
     * The job's run: logged as its row (the ambient), or kept with its attack's runs until they are enough
     * ({@link #needsAnotherRun}), then their row logged. {@code limit}: the window closed at a limit, not quiet. Its boss
     * goes and the arena is swept.
     */
    private static void endJob(Survey s, boolean limit) {
        s.recording = false;
        int n = s.at;
        int last = -1;
        for (int i = n - 1; i >= 0 && last < 0; i--) if (s.own[i] > 0) last = i + 1;
        boolean cut = limit || sum(s.own, Math.max(0, n - SECOND), n) > 0;
        float total = sum(s.own, 0, n);
        if (s.attack == null) {
            String setup = STAGE_SETUP.get(s.bossId + "/" + s.job.stage());
            Row r = new Row.Builder(AMBIENT_ID, s.job.stage()).hit(s.maxHit, s.hits).loss(total, mostIn(s.own, 0, n, SECOND))
                    .adds(sum(s.adds, 0, n), s.addsHit).timing(0, last, n).also(String.join(",", s.others)).note(setup).build();
            s.ambient.add(r);
            LOGGER.info(r.line(s.label()));
        } else {
            int end = s.endedAt < 0 ? n : s.endedAt;
            s.runs.add(new Row.Builder(s.attack.id, s.job.stage()).hit(s.maxHit, s.hits).loss(total, mostIn(s.own, 0, n, SECOND))
                    .after(sum(s.own, end, n), mostIn(s.own, end, n, SECOND)).adds(sum(s.adds, 0, n), s.addsHit)
                    .timing(s.attack.duration(), last, n).cut(cut).also(String.join(",", s.others))
                    .note(NOTES.get(s.bossId + "/" + s.attack.id)).build());
            boolean queued = !s.jobs.isEmpty() && s.attack.id.equals(s.jobs.get(0).attack());
            if (!queued && needsAnotherRun(s.runs)) {
                s.jobs.add(0, new Job(s.job.stage(), s.attack.id)); // none landed yet: once more
            } else if (!queued) { // its last run: one row of them all
                Row r = combine(s.runs);
                s.runs.clear();
                s.rows.add(r);
                LOGGER.info(r.line(s.label()));
            }
        }
        s.dropBoss();
        s.arena.sweep();
    }

    /**
     * Tier V's check (B2a spec §4, Bench): no hit of the survey, the boss's own or an add's, above the boss's one-shot cap
     * before armor ({@link OneShotCap#capOf}; the recorder listens after the cap). Null when none is, else the rows over it.
     * The margin of {@link #CAP_MARGIN} covers only the float the cap is set as.
     */
    static String capProblems(String bossId, List<Row> rows) {
        double cap = OneShotCap.capOf(BossReference.row(bossId));
        List<String> over = new ArrayList<>();
        for (Row r : rows) {
            if (r.maxHit() > cap + CAP_MARGIN) over.add(String.format(Locale.ROOT, "%s/%d hit %.2f", r.attack(), r.stage(), r.maxHit()));
            if (r.addsHit() > cap + CAP_MARGIN) over.add(String.format(Locale.ROOT, "%s/%d add hit %.2f", r.attack(), r.stage(), r.addsHit()));
        }
        return over.isEmpty() ? null : String.format(Locale.ROOT, "above the cap %.2f: ", cap) + String.join(", ", over);
    }

    /**
     * The boss's summary line, then the pin: the survey fails when its typical hit is more than 0.5 off the one in
     * {@link BossReference} (set from this survey; the gear score's defense reads it). The tier V survey
     * (B2a) checks the one-shot cap instead ({@link #capProblems}).
     */
    private static void finish(GameTestHelper h, Survey s) {
        double typical = typicalHit(s.rows);
        long hitting = s.rows.stream().filter(r -> r.maxHit() > 0.01f).count();
        double maxDps = s.rows.stream().mapToDouble(Row::maxDps).max().orElse(0);
        double maxDot = s.rows.stream().mapToDouble(Row::dot).max().orElse(0);
        double ambientDps = s.ambient.stream().mapToDouble(Row::maxDps).max().orElse(0);
        LOGGER.info("{} boss={} typicalHit={} cappedShare={} armor={} toughness={} attacks={} hitting={} maxDps={} maxDot={}"
                + " ambientDps={}", LOG, s.label(), typical, String.format(Locale.ROOT, "%.4f", s.cappedShare), s.armor, s.toughness,
                s.rows.size(), hitting, String.format(Locale.ROOT, "%.2f", maxDps), String.format(Locale.ROOT, "%.2f", maxDot),
                String.format(Locale.ROOT, "%.2f", ambientDps));
        s.close();
        s.arena.sweep();
        s.arena.release(); // before the test passes: see BossBench.Arena
        if (s.tier5) {
            List<Row> all = new ArrayList<>(s.ambient);
            all.addAll(s.rows);
            double cap = OneShotCap.capOf(BossReference.row(s.bossId));
            float maxHit = 0, maxAdds = 0;
            for (Row r : all) {
                maxHit = Math.max(maxHit, r.maxHit());
                maxAdds = Math.max(maxAdds, r.addsHit());
            }
            String over = capProblems(s.bossId, all);
            LOGGER.info(String.format(Locale.ROOT, "%s boss=%s cap=%.2f maxHit=%.2f maxAddsHit=%.2f over=%s", LOG_CAP, s.bossId, cap,
                    maxHit, maxAdds, over == null ? "none" : over));
            if (over != null) {
                h.fail(s.bossId + " at tier V: " + over);
                return;
            }
            h.succeed();
            return;
        }
        double pinned = BossReference.row(s.bossId).typicalHit();
        if (Math.abs(typical - pinned) > 0.5) {
            h.fail(s.bossId + ": typical hit " + typical + ", BossReference says " + pinned + " (measure again and update BossReference)");
            return;
        }
        h.succeed();
    }
}
