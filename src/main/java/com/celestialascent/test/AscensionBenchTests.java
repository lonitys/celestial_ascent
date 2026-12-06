package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * The tier bench (B2a spec §4, Bench), run only with {@code -Pbench}: every boss's Standard solo fight at tiers II to V
 * ({@code bench_tier_<boss>_<n>}: BossBench's fights, the tier and the gear stage set by {@link BenchCompat#prepare}),
 * and the attack survey at tier V's worst case ({@code bench_survey_tier5_<boss>}: Finale, the gear scaling's top
 * damage), which must find no hit above the boss's one-shot cap ({@link AttackSurvey#capProblems}).
 * <p>
 * <b>The goal</b> (spec §1): with gear a player realistically has at that tier, a tier V fight lasts at most {@link #GOAL}
 * x its tier I fight (Standard, solo; tier I is the boss's target length in {@link BossReference}, which BenchTests holds
 * within 10 % of the median). Until Evolution 2.0 (sub-project C) adds stages IV and V, tiers III to V are fought with
 * stage III gear ({@link #gearStage}) and tier V's ratio is recorded, not checked ({@link #goalChecked}); C re-measures,
 * and the check turns itself on once a stage V exists. Every tier is held to {@link #STRETCH}: its fight may grow no more
 * than its health does (better gear only shortens it), so its adds, hazards and rage never drag it out.
 * <p>
 * Log, one line per tier fight (BALANCE.md "Tier bench" reads it; {@code stretch} is the ratio over the health factor,
 * held to {@link #STRETCH}):
 * <pre>
 * [BenchTier] boss=&lt;id&gt; tier=&lt;II-V&gt; stage=&lt;gear stage&gt; median= tierI= ratio= health= stretch= damage= goal=&lt;-|met|missed&gt;[(recorded)]
 * </pre>
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionBenchTests {
    private AscensionBenchTests() {}

    public static final String LOG_TIER = "[BenchTier]";
    /** The spec's bench goal: a tier V fight at most this many times its tier I fight, with realistic gear. */
    static final double GOAL = 1.5;
    /**
     * The most a tier's fight may grow beyond what its health grows: x1.15 of its health factor. Measured against the
     * boss's tier I target, it inherits B1's ±10 % on that target (BenchTests): a boss whose tier I runs short of its
     * target looks less stretched.
     */
    static final double STRETCH = 1.15;
    static final List<AscensionTier> TIERS = List.of(AscensionTier.II, AscensionTier.III, AscensionTier.IV, AscensionTier.V);
    /** The batch of {@link #tierPresetStagesTheGear}: a boss and a player of its own, so nobody else's gear or count. */
    static final String GEAR = "b2a_bench_gear";

    @GameTestGenerator
    public static Collection<TestFunction> tierBench() {
        List<TestFunction> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) {
            int runs = BossBench.runs(boss);
            for (AscensionTier tier : TIERS) {
                String name = BossBench.BATCH_PREFIX + "tier_" + boss + "_" + tier.number;
                out.add(new TestFunction(name, name, CelestialAscent.MODID + ":" + CoreTests.FLOOR, BossBench.timeout(runs), 0, true,
                        h -> BossBench.fights(h, boss, BenchCompat.tierPreset(tier), 1, runs, m -> check(h, m, tier))));
            }
            String survey = BossBench.BATCH_PREFIX + "survey_tier5_" + boss;
            out.add(new TestFunction(survey, survey, CelestialAscent.MODID + ":" + CoreTests.FLOOR, AttackSurvey.TIMEOUT * 2, 0, true,
                    h -> AttackSurvey.run(h, boss, true)));
        }
        return out;
    }

    /** Logs the median and its ratio to tier I; fails on a fight that did not end, a stretch, or a missed goal once checked. */
    static void check(GameTestHelper h, BossBench.Median r, AscensionTier tier) {
        Logger log = LogUtils.getLogger();
        log.info(r.line());
        if (!r.finished()) {
            BossBench.Result last = r.runs().get(r.runs().size() - 1);
            h.fail("a fight did not end within " + BossBench.MAX_TICKS + " ticks: " + last.line());
            return;
        }
        int target = BossReference.row(r.boss()).targetTicks();
        double ratio = (double) r.fightTicks() / target;
        String goal = tier != AscensionTier.V ? "-" : (ratio <= GOAL ? "met" : "missed") + (goalChecked(tier) ? "" : "(recorded)");
        log.info(String.format(Locale.ROOT,
                "%s boss=%s tier=%s stage=%d median=%d tierI=%d ratio=%.3f health=x%.2f stretch=%.3f damage=x%.2f goal=%s",
                LOG_TIER, r.boss(), tier.roman(), gearStage(tier), r.fightTicks(), target, ratio, tier.health(),
                ratio / tier.health(), tier.damage(), goal));
        String problem = tierProblem(r.fightTicks(), target, tier, tier.health());
        if (problem != null) {
            h.fail(r.boss() + " tier " + tier.roman() + ": " + problem);
            return;
        }
        h.succeed();
    }

    /** The gear stage a player realistically has at a tier: the tier's own, at most the highest there is (III until C). */
    static int gearStage(AscensionTier t) {
        return Math.min(t.number, ArmorStages.MAX_STAGE);
    }

    /** Whether the goal is checked, not only recorded: tier V, fought with gear of its own stage (C's stage V). */
    static boolean goalChecked(AscensionTier t) {
        return t == AscensionTier.V && gearStage(t) >= t.number;
    }

    /** The verdict on a tier's median against tier I: null when fine, else what is wrong. */
    static String tierProblem(int ticks, int target, AscensionTier t, double health) {
        double ratio = (double) ticks / target;
        if (ratio > STRETCH * health + 1e-9) {
            return String.format(Locale.ROOT, "%d fight ticks against tier I's %d (x%.2f): more than x%.2f its health (x%.2f) allows",
                    ticks, target, ratio, STRETCH * health, health);
        }
        if (goalChecked(t) && ratio > GOAL + 1e-9) {
            return String.format(Locale.ROOT, "%d fight ticks against tier I's %d (x%.2f): the goal is at most x%.2f",
                    ticks, target, ratio, GOAL);
        }
        return null;
    }

    /** The tier bench's arithmetic, the survey's cap check, and the spec's guideline (damage rises faster than health). */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void tierBenchArithmetic(GameTestHelper h) {
        for (int i = 0; i < TIERS.size(); i++) {
            h.assertTrue(AscensionTier.DEFAULT_DAMAGE.get(i) > AscensionTier.DEFAULT_HEALTH.get(i),
                    TIERS.get(i) + ": damage rises faster than health (spec §1)");
        }
        CoreTests.eq(h, 2, gearStage(AscensionTier.II), "tier II: stage II gear");
        CoreTests.eq(h, Math.min(5, ArmorStages.MAX_STAGE), gearStage(AscensionTier.V), "tier V: the highest stage there is");
        CoreTests.eq(h, ArmorStages.MAX_STAGE >= 5, goalChecked(AscensionTier.V), "the goal is checked once a stage V exists");
        h.assertFalse(goalChecked(AscensionTier.IV), "the goal is tier V's");
        CoreTests.eq(h, AscensionTier.III, BenchCompat.tierOf(BenchCompat.tierPreset(AscensionTier.III)), "a tier preset names its tier");
        for (String plain : List.of("standard", "finale", "hard_tough", "standard_t", "standard_t9", "standard_t3x")) {
            CoreTests.eq(h, null, BenchCompat.tierOf(plain), plain + " is no tier preset");
        }
        h.assertTrue(tierProblem(1150, 1000, AscensionTier.II, 1.0) == null, "x1.15 of x1 health: on the edge, inside");
        h.assertTrue(tierProblem(1151, 1000, AscensionTier.II, 1.0) != null, "past the edge");
        h.assertTrue(goalChecked(AscensionTier.V) || tierProblem(2000, 1000, AscensionTier.V, 1.8) == null,
                "x2.0 at x1.8 health: within the stretch, the goal recorded until stage V");
        double cap = OneShotCap.capOf(BossReference.row("frost_titan"));
        AttackSurvey.Row under = new AttackSurvey.Row.Builder("slam", 0).hit((float) cap, 1).loss(1, 1).timing(10, 1, 20).build();
        AttackSurvey.Row over = new AttackSurvey.Row.Builder("slam", 1).hit((float) cap + 1, 1).loss(1, 1).timing(10, 1, 20).build();
        AttackSurvey.Row add = new AttackSurvey.Row.Builder("summon", 2).hit(0, 0).loss(0, 0).adds(5, (float) cap + 1)
                .timing(10, 1, 20).build();
        h.assertTrue(AttackSurvey.capProblems("frost_titan", List.of(under)) == null, "a hit at the cap passes");
        String found = AttackSurvey.capProblems("frost_titan", List.of(under, over, add));
        h.assertTrue(found != null && found.contains("slam/1 hit") && found.contains("summon/2 add hit") && !found.contains("slam/0"),
                "the rows over the cap: " + found);
        h.succeed();
    }

    /**
     * A tier preset's gear ({@link BenchCompat#prepare}): every evolving item the attacker wears or holds goes to the tier's
     * stage through the STAGE component, so its damage and armor rise by that stage's bonuses (Weapons, ArmorStages), the
     * boss's gear scaling stays x1 (the score counts every item at stage I) and the boss stands at the tier under
     * Standard. The Sentinel Construct's row: Titan weapons and armor, all of them evolving, toughness under its cap.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GEAR)
    public static void tierPresetStagesTheGear(GameTestHelper h) {
        BossReference.Row row = BossReference.row("sentinel_construct");
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), DifficultyWiringTests.AT);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        try {
            BenchGear.equip(p, row);
            double damage = p.getAttributeValue(Attributes.ATTACK_DAMAGE), armor = p.getAttributeValue(Attributes.ARMOR),
                    toughness = p.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            BenchCompat.prepare(boss, BenchCompat.tierPreset(AscensionTier.II));
            List<ItemStack> gear = new ArrayList<>();
            for (int i = 0; i < row.weapons().size(); i++) gear.add(p.getInventory().getItem(i));
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                gear.add(p.getItemBySlot(slot));
            }
            for (ItemStack s : gear) {
                h.assertTrue(ArmorStages.evolves(s), s + " evolves");
                CoreTests.eq(h, 2, ArmorStages.stage(s), s + " at the tier's stage");
            }
            DifficultyWiringTests.near(h, damage + 1, p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1e-9, "the sword at stage II: +1 damage");
            DifficultyWiringTests.near(h, armor + 4, p.getAttributeValue(Attributes.ARMOR), 1e-9, "four pieces at stage II: +1 armor each");
            DifficultyWiringTests.near(h, toughness + 2, p.getAttributeValue(Attributes.ARMOR_TOUGHNESS), 1e-9,
                    "four pieces at stage II: +0.5 toughness each");
            CoreTests.eq(h, AscensionTier.II, boss.ascensionTier(), "the boss at the tier");
            DifficultyWiringTests.near(h, BossTuning.forPreset(Preset.STANDARD).health() * AscensionTier.II.health(),
                    boss.tuning().health(), 1e-9, "Standard's health at tier II");
            DifficultyWiringTests.near(h, 1, boss.gearMultipliers().health(), 1e-9, "the stages stay out of the gear score: health x1");
            DifficultyWiringTests.near(h, 1, boss.gearMultipliers().damage(), 1e-9, "the stages stay out of the gear score: damage x1");
        } finally {
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }
}
