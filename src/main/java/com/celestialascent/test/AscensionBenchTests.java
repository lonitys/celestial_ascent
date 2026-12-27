package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.perk.PerkChoices;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.evolution.socket.PowerId;
import com.celestialascent.evolution.socket.PowerValues;
import com.celestialascent.evolution.socket.Sockets;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.TitanArmorItem;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.BossCounters;
import com.celestialascent.weapons.CelestialWeapon;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The tier bench (B2a spec §4, Bench), run only with {@code -Pbench}: every boss's Standard solo fight at tiers II to V
 * ({@code bench_tier_<boss>_<n>}: BossBench's fights, the tier and the gear stage set by {@link BenchCompat#prepare}),
 * tier V once more with the reference build ({@code bench_tier_<boss>_build}, C2), and the attack survey at tier V's
 * worst case ({@code bench_survey_tier5_<boss>}: Finale, the gear scaling's top damage), which must find no hit above the
 * boss's one-shot cap ({@link AttackSurvey#capProblems}).
 * <p>
 * <b>The goal</b> (spec §1): with gear a player realistically has at that tier, a tier V fight lasts at most {@link #GOAL}
 * x its tier I fight (Standard, solo; tier I is the boss's target length in {@link BossReference}, which BenchTests holds
 * within 10 % of the median). Each tier is fought with gear of its own stage ({@link #gearStage}: tier V with stage V
 * gear), and tier V's ratio is checked against the goal and against <b>the floor</b> (C1, spec §6.4): with stage V gear a
 * tier V fight still lasts at least {@link #RATIO_FLOOR} x its tier I fight ({@link #goalChecked}). Tiers II to IV are
 * logged only. Every tier is held to {@link #STRETCH}: its fight may grow no more than its health does (better gear only
 * shortens it), so its adds, hazards and rage never drag it out.
 * <p>
 * <b>The reference build</b> (C2, decision K.2): tier V with the same gear and, on every evolving worn piece and the held
 * sword, the A perk of every stage it has reached and a boss's splitter in every socket (one boss per row,
 * {@link BenchCompat#buildSplitter}). Its fight is held to the goal and to a full build's own floor, {@link #BUILD_FLOOR}
 * ({@link #buildProblem}). The stage-only tier V fight is held to that floor at the cap as well: its ratio divided by the
 * most a build multiplies a boss hit by ({@link #AT_CAP}, +30 %, after the boss's armour) is at least {@link #BUILD_FLOOR}
 * (C2's answer Q10). The bench lands no crits and no sweeps and makes its attackers whole every tick, so of a build it measures the damage perks
 * and powers of a bare hit, Titan Heart always on.
 * <p>
 * Log, one line per tier fight and one per build fight (BALANCE.md "Tier bench" reads them; {@code stretch} is the ratio
 * over the health factor, held to {@link #STRETCH}; {@code atCap} the ratio over {@link #AT_CAP} and its verdict):
 * <pre>
 * [BenchTier] boss=&lt;id&gt; tier=&lt;II-V&gt; stage=&lt;gear stage&gt; median= tierI= ratio= health= stretch= damage= goal=&lt;-|met|missed&gt;[(recorded)] floor=&lt;-|ok|under&gt;[(recorded)] atCap=&lt;-|x.xxx/ok|x.xxx/under&gt;[(recorded)]
 * [BenchBuild] boss=&lt;id&gt; tier=V stage=&lt;gear stage&gt; median= tierI= ratio= goal=&lt;met|missed&gt; floor=&lt;ok|under&gt;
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
    /** The floor (C1, spec §6.4): a tier V fight with stage V gear lasts at least this many times its tier I fight. */
    static final double RATIO_FLOOR = 1.0;
    /**
     * A full build's floor (C2, decision K.2, amendment B.16): with stage V gear and the reference build a tier V fight
     * lasts at least this many times its tier I fight ({@link #buildProblem}); the stage-only fight's ratio over
     * {@link #AT_CAP} must reach it too ({@link #tierProblem}).
     */
    static final double BUILD_FLOOR = 0.85;
    /**
     * The most a build multiplies the health a hit takes off a boss by, after the boss's armour (CelestialBoss.finalDamage,
     * ruling B.29): 1 + Build.BOSS_PERCENT_CAP, as the decimal it is (x1.30; the float 0.30f is 0.3000000119, which would put
     * x1.105 a hair under its own edge). So the stage-only ratio over this is what a build at the cap on every hit leaves of
     * the fight (BALANCE.md, "Tier bench with the reference build").
     */
    static final double AT_CAP = Math.round((1 + (double) Build.BOSS_PERCENT_CAP) * 1000) / 1000.0;
    public static final String LOG_BUILD = "[BenchBuild]";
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
                out.add(BenchCompat.benchTest(name, boss, BossBench.timeout(runs),
                        h -> BossBench.fights(h, boss, BenchCompat.tierPreset(tier), 1, runs, m -> check(h, m, tier))));
            }
            String survey = BossBench.BATCH_PREFIX + "survey_tier5_" + boss;
            out.add(BenchCompat.benchTest(survey, boss, AttackSurvey.TIER5_TIMEOUT, h -> AttackSurvey.run(h, boss, true)));
            String build = BossBench.BATCH_PREFIX + "tier_" + boss + "_build";
            out.add(BenchCompat.benchTest(build, boss, BossBench.timeout(runs),
                    h -> BossBench.fights(h, boss, BenchCompat.buildPreset(AscensionTier.V), 1, runs, (b, attackers) -> buildIsOn(h, b, attackers),
                            m -> checkBuild(h, m))));
        }
        return out;
    }

    /**
     * Logs the median and its ratio to tier I; fails on a fight that did not end, a stretch, or, once checked, a missed goal
     * or a fight under the floor.
     */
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
        String floor = tier != AscensionTier.V ? "-" : (ratio >= RATIO_FLOOR ? "ok" : "under") + (goalChecked(tier) ? "" : "(recorded)");
        String atCap = tier != AscensionTier.V ? "-" : String.format(Locale.ROOT, "%.3f/%s", ratio / AT_CAP,
                ratio / AT_CAP >= BUILD_FLOOR - 1e-9 ? "ok" : "under") + (goalChecked(tier) ? "" : "(recorded)");
        log.info(String.format(Locale.ROOT,
                "%s boss=%s tier=%s stage=%d median=%d tierI=%d ratio=%.3f health=x%.2f stretch=%.3f damage=x%.2f goal=%s floor=%s atCap=%s",
                LOG_TIER, r.boss(), tier.roman(), gearStage(tier), r.fightTicks(), target, ratio, tier.health(),
                ratio / tier.health(), tier.damage(), goal, floor, atCap));
        String problem = tierProblem(r.fightTicks(), target, tier, tier.health());
        if (problem != null) {
            h.fail(r.boss() + " tier " + tier.roman() + ": " + problem);
            return;
        }
        h.succeed();
    }

    /** The gear stage a player realistically has at a tier: the tier's own (tier V: stage V), at most the highest there is. */
    static int gearStage(AscensionTier t) {
        return Math.min(t.number, ArmorStages.MAX_STAGE);
    }

    /**
     * Whether the goal ({@link #GOAL}) and the floor ({@link #RATIO_FLOOR}) are checked, not only recorded: tier V, fought
     * with gear of its own stage (C's stage V).
     */
    static boolean goalChecked(AscensionTier t) {
        return t == AscensionTier.V && gearStage(t) >= t.number;
    }

    /**
     * The verdict on a tier's median against tier I: null when fine, else what is wrong (at tier V the goal, the floor, and
     * the floor of a full build at the cap).
     */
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
        if (goalChecked(t) && ratio < RATIO_FLOOR - 1e-9) {
            return String.format(Locale.ROOT, "%d fight ticks against tier I's %d (x%.2f): the floor is at least x%.2f",
                    ticks, target, ratio, RATIO_FLOOR);
        }
        if (goalChecked(t) && ratio / AT_CAP < BUILD_FLOOR - 1e-9) {
            return String.format(Locale.ROOT, "%d fight ticks against tier I's %d (x%.3f): at the cap a build makes it x%.3f (/%.2f), under a full build's floor x%.2f",
                    ticks, target, ratio, ratio / AT_CAP, AT_CAP, BUILD_FLOOR);
        }
        return null;
    }

    /**
     * Fails a build fight at its start if an attacker's build does not count on the boss: without the build it would be the
     * stage-only fight, whose ratio lies within a build's bounds as well, and pass.
     */
    static void buildIsOn(GameTestHelper h, CelestialBoss boss, List<ServerPlayer> attackers) {
        for (ServerPlayer p : attackers) {
            float factor = Build.bossFactor(boss, p.damageSources().playerAttack(p));
            h.assertTrue(factor > 1, "a build fight without its build: a bare hit counts x" + factor);
        }
    }

    /** Logs a build fight's median and its ratio to tier I; fails on a fight that did not end, a missed goal or a fight under {@link #BUILD_FLOOR}. */
    static void checkBuild(GameTestHelper h, BossBench.Median r) {
        Logger log = LogUtils.getLogger();
        log.info(r.line());
        if (!r.finished()) {
            BossBench.Result last = r.runs().get(r.runs().size() - 1);
            h.fail("a fight did not end within " + BossBench.MAX_TICKS + " ticks: " + last.line());
            return;
        }
        int target = BossReference.row(r.boss()).targetTicks();
        double ratio = (double) r.fightTicks() / target;
        log.info(String.format(Locale.ROOT, "%s boss=%s tier=%s stage=%d median=%d tierI=%d ratio=%.3f goal=%s floor=%s",
                LOG_BUILD, r.boss(), AscensionTier.V.roman(), gearStage(AscensionTier.V), r.fightTicks(), target, ratio,
                ratio <= GOAL + 1e-9 ? "met" : "missed", ratio >= BUILD_FLOOR - 1e-9 ? "ok" : "under"));
        String problem = buildProblem(r.fightTicks(), target);
        if (problem != null) {
            h.fail(r.boss() + " tier V with the reference build: " + problem);
            return;
        }
        h.succeed();
    }

    /** The verdict on a build fight's median against tier I (C2's answer Q10): the goal and a full build's floor; null when fine. */
    static String buildProblem(int ticks, int target) {
        double ratio = (double) ticks / target;
        if (ratio > GOAL + 1e-9) {
            return String.format(Locale.ROOT, "%d fight ticks against tier I's %d (x%.3f): the goal is at most x%.2f", ticks, target, ratio, GOAL);
        }
        if (ratio < BUILD_FLOOR - 1e-9) {
            return String.format(Locale.ROOT, "%d fight ticks against tier I's %d (x%.3f): a full build's floor is at least x%.2f",
                    ticks, target, ratio, BUILD_FLOOR);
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
        // the bench's shape: tiers II to V, each boss's fights at every one and its survey, so tier V's checks run
        CoreTests.eq(h, List.of(AscensionTier.II, AscensionTier.III, AscensionTier.IV, AscensionTier.V), TIERS, "the tiers the bench fights");
        CoreTests.eq(h, BossReference.BOSSES.size() * (TIERS.size() + 2), tierBench().size(), "every boss at every tier, its build fight and its survey");
        List<String> names = tierBench().stream().map(TestFunction::testName).toList();
        for (String boss : BossReference.BOSSES) {
            h.assertTrue(names.contains(BossBench.BATCH_PREFIX + "tier_" + boss + "_build"), boss + ": a tier V fight with the reference build");
        }
        CoreTests.eq(h, 2, gearStage(AscensionTier.II), "tier II: stage II gear");
        CoreTests.eq(h, Math.min(5, ArmorStages.MAX_STAGE), gearStage(AscensionTier.V), "tier V: the highest stage there is");
        h.assertFalse(goalChecked(AscensionTier.IV), "the goal is tier V's");
        CoreTests.eq(h, AscensionTier.III, BenchCompat.tierOf(BenchCompat.tierPreset(AscensionTier.III)), "a tier preset names its tier");
        for (String plain : List.of("standard", "finale", "hard_tough", "standard_t", "standard_t9", "standard_t3x")) {
            CoreTests.eq(h, null, BenchCompat.tierOf(plain), plain + " is no tier preset");
        }
        h.assertTrue(tierProblem(1150, 1000, AscensionTier.II, 1.0) == null, "x1.15 of x1 health: on the edge, inside");
        h.assertTrue(tierProblem(1151, 1000, AscensionTier.II, 1.0) != null, "past the edge");
        h.assertTrue(goalChecked(AscensionTier.V), "the goal and the floor are checked at tier V (stage V exists)");
        h.assertTrue(tierProblem(1500, 1000, AscensionTier.V, 1.8) == null, "x1.5 at tier V: the goal's edge, inside");
        h.assertTrue(tierProblem(1501, 1000, AscensionTier.V, 1.8) != null, "past the goal");
        String floor = tierProblem(999, 1000, AscensionTier.V, 1.8);
        h.assertTrue(floor != null && floor.contains("the floor is at least"), "under the floor: " + floor);
        GearScoreTests.near(h, 1.3, AT_CAP, 0, "the most a build multiplies a boss hit by: x1.30");
        CoreTests.eq(h, 0.85, BUILD_FLOOR, "a full build's floor (decision K.2)");
        h.assertTrue(tierProblem(1105, 1000, AscensionTier.V, 1.8) == null, "x1.105 at tier V: x0.85 at the cap, the worst case's edge, inside");
        String worst = tierProblem(1104, 1000, AscensionTier.V, 1.8);
        h.assertTrue(worst != null && worst.contains("at the cap"), "x1.104 at tier V: under a full build's floor at the cap: " + worst);
        String c1Edge = tierProblem(1000, 1000, AscensionTier.V, 1.8);
        h.assertTrue(c1Edge != null && c1Edge.contains("at the cap"), "x1.0, C1's floor's edge, is under the worst case now: " + c1Edge);
        h.assertTrue(tierProblem(1000, 1000, AscensionTier.IV, 1.6) == null, "tier IV: no worst case either (logged only)");
        h.assertTrue(buildProblem(1500, 1000) == null && buildProblem(850, 1000) == null, "a build fight at x1.5 and x0.85: the edges, inside");
        String past = buildProblem(1501, 1000), tooShort = buildProblem(849, 1000);
        h.assertTrue(past != null && past.contains("goal"), "a build fight past the goal: " + past);
        h.assertTrue(tooShort != null && tooShort.contains("a full build's floor"), "a build fight under a full build's floor: " + tooShort);
        h.assertTrue(buildProblem(900, 1000) == null, "x0.9: under C1's floor, over a full build's, which is a build fight's own");
        CoreTests.eq(h, "standard_t5_build", BenchCompat.buildPreset(AscensionTier.V), "the build preset");
        h.assertTrue(BenchCompat.isBuild(BenchCompat.buildPreset(AscensionTier.V)) && !BenchCompat.isBuild(BenchCompat.tierPreset(AscensionTier.V))
                && !BenchCompat.isBuild("standard") && !BenchCompat.isBuild("standard_build"), "only a tier preset with the mark builds");
        CoreTests.eq(h, BenchCompat.tierPreset(AscensionTier.V), BenchCompat.withoutBuild(BenchCompat.buildPreset(AscensionTier.V)), "without the mark: tier V's preset");
        CoreTests.eq(h, null, BenchCompat.tierOf(BenchCompat.buildPreset(AscensionTier.V)), "the build preset is no plain tier preset (prepare strips the mark first)");
        h.assertTrue(tierProblem(999, 1000, AscensionTier.IV, 1.6) == null && tierProblem(1700, 1000, AscensionTier.IV, 1.6) == null,
                "tier IV: neither the goal nor the floor (logged only, amendment 4)");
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
     * Standard. The Sentinel Construct's row: Titan weapons and armor, all of them evolving, toughness under its cap; no
     * titan, so it keeps its own items and elements (only a titan's row changes into Titan gear of one element, C1
     * amendment 3).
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
            List<BossReference.Gear> own = new ArrayList<>(row.weapons());
            own.addAll(row.armor());
            for (int i = 0; i < gear.size(); i++) {
                ItemStack s = gear.get(i);
                h.assertTrue(ArmorStages.evolves(s), s + " evolves");
                CoreTests.eq(h, 2, ArmorStages.stage(s), s + " at the tier's stage");
                CoreTests.eq(h, own.get(i).id(), BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), "the row's own item");
                CoreTests.eq(h, own.get(i).element(), s.get(Titans.ELEMENT.get()), s + ": the row's own element");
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

    /** The batch of {@link #titanRowsWearTitanGearFromTierII}: a boss and a player of its own. */
    static final String TITAN_GEAR = "c1_bench_gear";

    /** The four titans, whose rows fight in Titan gear from tier II (C1 amendment 3). */
    static final List<String> TITANS = List.of("frost_titan", "tide_titan", "storm_titan", "magma_titan");

    /** An item's level of an enchantment. */
    static int level(GameTestHelper h, ItemStack s, ResourceKey<Enchantment> enchantment) {
        return s.getEnchantmentLevel(h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(enchantment));
    }

    /**
     * C1 amendment 3: from tier II a titan's row fights in the Titan set and with a titan sword and battleaxe, all of an
     * element neutral for that titan (the Frost Titan: tide), at the tier's stage, with the row's Sharpness and Protection;
     * a plain preset (tier I, B1's bench) keeps the row's netherite. Each titan's element is neither its weakness nor its
     * resistance in BossCounters.COUNTERS, and every other boss of the bench has none, so its row keeps its own gear
     * ({@link #tierPresetStagesTheGear} checks the Sentinel Construct's).
     */
    @GameTest(template = CoreTests.FLOOR, batch = TITAN_GEAR)
    public static void titanRowsWearTitanGearFromTierII(GameTestHelper h) {
        BossReference.Row row = BossReference.row("frost_titan");
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), DifficultyWiringTests.AT);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        try {
            BenchGear.equip(p, row);
            BenchCompat.prepare(boss, "standard");
            h.assertTrue(p.getItemBySlot(EquipmentSlot.CHEST).is(Items.NETHERITE_CHESTPLATE), "tier I: the row's netherite");
            BenchGear.equip(p, row);
            BenchCompat.prepare(boss, BenchCompat.tierPreset(AscensionTier.II));
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack s = p.getItemBySlot(slot);
                h.assertTrue(s.getItem() instanceof TitanArmorItem, slot + ": a titan piece");
                CoreTests.eq(h, Element.TIDE, TitanArmorItem.element(s), slot + ": tide, neutral for the Frost Titan");
                CoreTests.eq(h, 2, ArmorStages.stage(s), slot + ": at the tier's stage");
                CoreTests.eq(h, row.protection(), level(h, s, Enchantments.PROTECTION), slot + ": the row's Protection");
            }
            ItemStack sword = p.getInventory().getItem(0), axe = p.getInventory().getItem(1);
            h.assertTrue(sword.is(Weapons.get(SetId.TITAN, WeaponKind.SWORD).get()) && axe.is(Weapons.get(SetId.TITAN, WeaponKind.BATTLEAXE).get()),
                    "a titan sword and battleaxe");
            for (ItemStack w : List.of(sword, axe)) {
                CoreTests.eq(h, Element.TIDE, CelestialWeapon.element(w), w + ": tide");
                CoreTests.eq(h, 2, ArmorStages.stage(w), w + " at the tier's stage");
                CoreTests.eq(h, row.sharpness(), level(h, w, Enchantments.SHARPNESS), w + ": the row's Sharpness");
            }
            CoreTests.eq(h, List.of(Element.TIDE, Element.FROST, Element.FROST, Element.TIDE),
                    TITANS.stream().map(BenchCompat::neutralElement).toList(), "the titans' neutral elements (frost, tide, storm, magma)");
            for (String titan : TITANS) {
                BossCounters.Counter c = BossCounters.COUNTERS.get(titan);
                Element e = BenchCompat.neutralElement(titan);
                h.assertTrue(c != null && !c.weakElements().contains(e) && !c.resists().contains(e),
                        titan + ": " + e + " is neither its weakness nor its resistance (" + c + ")");
            }
            for (String other : BossReference.BOSSES) {
                if (!TITANS.contains(other)) CoreTests.eq(h, null, BenchCompat.neutralElement(other), other + ": no titan, no neutral element");
            }
        } finally {
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /** The batch of {@link #theReferenceBuildOnTheBench}: a boss and a player of its own. */
    static final String BUILD = "c2_bench_build";

    /** The armour slots, helmet first. */
    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    /**
     * C2, decision K.2: each row's splitter is the decision's; the build preset puts the reference build on the tier V gear
     * (the Sentinel Construct's row: Titan armour, frost titan weapons, the Frost Titan's splitters): every worn piece and
     * the held sword at stage V with the A perk of stages II to V and a splitter in each of its three sockets, the battleaxe
     * on the hotbar without; tier I and the stage-only tier V without any (B1's bench and C1's run, decision K.1); the gear
     * scaling as without the build (decision H.4). On the bench's bare hit at full health the build adds Edge and Titan
     * Heart to the factor of its final damage; with the boss under 25 % Weak Spot and Execution come on top, and the sum stops at +30 %. The
     * build's modifiers reach the attacker in their two kinds: the items' through the equipment (Spring), the player's
     * through syncBonuses (the First Ascendant row's capped armour health, three copies of twelve). The gear score is
     * checked on both routes: the Frost build guards the item route (the boss's gear scaling as without it), the First
     * Ascendant's the player route (the score's health as without his +3). The other two sums the bench hinges on are
     * pinned too: the First Ascendant row's +30 % and the Imperial rows' (the Sentinel splitters' pierce) at full health.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BUILD)
    public static void theReferenceBuildOnTheBench(GameTestHelper h) {
        Map<String, String> splitters = new LinkedHashMap<>();
        for (String b : List.of("frost_titan", "magma_titan")) splitters.put(b, "tide_titan");
        for (String b : List.of("tide_titan", "storm_titan", "sentinel_construct", "ender_colossus")) splitters.put(b, "frost_titan");
        for (String b : List.of("astral_seraph", "nebula_leviathan", "sun_herald")) splitters.put(b, "sentinel_construct");
        splitters.put("void_sovereign", "astral_seraph");
        splitters.put("first_ascendant", "first_ascendant");
        CoreTests.eq(h, new java.util.HashSet<>(BossReference.BOSSES), splitters.keySet(), "every bench row has its splitter");
        for (Map.Entry<String, String> e : splitters.entrySet()) {
            CoreTests.eq(h, Sockets.id(e.getValue()), BenchCompat.buildSplitter(e.getKey()), e.getKey() + "'s splitter (decision K.2)");
        }
        BossReference.Row row = BossReference.row("sentinel_construct");
        SentinelConstruct boss = h.spawn(Empire.SENTINEL.get(), DifficultyWiringTests.AT);
        boss.setNoAi(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        try {
            BenchGear.equip(p, row);
            BenchCompat.prepare(boss, "standard");
            h.assertTrue(noBuild(p), "tier I (B1's bench): no perks, no sockets");
            BenchGear.equip(p, row);
            BenchCompat.prepare(boss, BenchCompat.tierPreset(AscensionTier.V));
            h.assertTrue(noBuild(p), "tier V, stages alone (C1's run): no perks, no sockets");
            h.assertTrue(refuses(h, boss, p), "a build fight with it fails at its start");
            double gearHealth = boss.gearMultipliers().health(), gearDamage = boss.gearMultipliers().damage();
            DamageSource hit = p.damageSources().playerAttack(p);
            float plain = BossCounters.bossHit(boss, hit);
            BenchGear.equip(p, row);
            BenchCompat.prepare(boss, BenchCompat.buildPreset(AscensionTier.V));
            ResourceLocation frost = Sockets.id("frost_titan");
            List<ItemStack> built = new ArrayList<>();
            for (EquipmentSlot slot : ARMOR) built.add(p.getItemBySlot(slot));
            built.add(p.getMainHandItem());
            for (ItemStack s : built) {
                CoreTests.eq(h, 5, ArmorStages.stage(s), s + " at stage V");
                CoreTests.eq(h, new PerkChoices(PerkOption.A, PerkOption.A, PerkOption.A, PerkOption.A), Perks.choices(s), s + ": the A perk of stages II to V");
                CoreTests.eq(h, List.of(frost, frost, frost), Sockets.of(s), s + ": a Frost Titan splitter in each of its three sockets");
            }
            h.assertTrue(p.getMainHandItem() == p.getInventory().getItem(0), "the row's sword, held");
            ItemStack axe = p.getInventory().getItem(1);
            h.assertTrue(!axe.isEmpty() && !Perks.has(axe) && !Sockets.has(axe), "the battleaxe on the hotbar: no build (only the held weapon acts)");
            Build b = Build.of(p);
            CoreTests.eq(h, 20, b.perks().size(), "four perks on each of the four pieces and the sword");
            CoreTests.eq(h, 12, b.rawCopies(PowerId.FROST_TITAN_ARMOR), "twelve Frost Titan splitters worn");
            CoreTests.eq(h, 3, b.copies(PowerId.FROST_TITAN_ARMOR), "three of them count");
            CoreTests.eq(h, 3, b.copies(PowerId.FROST_TITAN_WEAPON), "the sword's three: its weapon power");
            DifficultyWiringTests.near(h, gearHealth, boss.gearMultipliers().health(), 1e-9, "the gear scaling as without the build: health");
            DifficultyWiringTests.near(h, gearDamage, boss.gearMultipliers().damage(), 1e-9, "and damage");
            BossBench.restore(p); // as the bench does every tick: full health, so Titan Heart acts
            h.assertFalse(refuses(h, boss, p), "a build fight starts with it");
            float sum = Build.percent(p, boss, hit);
            DifficultyWiringTests.near(h, PerkValues.EDGE + PerkValues.TITAN_HEART, sum, 1e-6,
                    "a bare hit at full health: Edge and Titan Heart (no crit, not a 5th hit, no kill)");
            DifficultyWiringTests.near(h, 1 + sum, Build.bossFactor(boss, hit), 1e-6, "the factor of the hit's final damage");
            DifficultyWiringTests.near(h, plain, BossCounters.bossHit(boss, hit), 1e-6, "and nothing in bossHit");
            boss.setHealth(boss.getMaxHealth() * 0.2f);
            sum = Build.percent(p, boss, hit);
            DifficultyWiringTests.near(h, PerkValues.EDGE + PerkValues.TITAN_HEART + PerkValues.WEAK_SPOT + PerkValues.EXECUTION_BOSS, sum, 1e-6,
                    "the boss under 25 %: Weak Spot and Execution on top");
            h.assertTrue(sum > Build.BOSS_PERCENT_CAP, "the sum over +30 %: " + sum);
            DifficultyWiringTests.near(h, 1 + Build.BOSS_PERCENT_CAP, Build.bossFactor(boss, hit), 1e-6, "the build's factor stops at x1.30");
            // the modifiers' two kinds: Spring's item modifier from the equipment, a row's capped armour powers on the player
            ResourceLocation spring = Build.modifierId("spring_jump");
            h.assertTrue(p.getAttribute(Attributes.JUMP_STRENGTH).getModifier(spring) != null && !Build.isPlayerModifier(spring),
                    "the boots' Spring on the player as an item modifier (applyEquipment): " + spring);
            // the First Ascendant row's splitters: his capped armour health on the player (the player route of H.4), then his
            // weapon power's +15 % on a bare hit; the Imperial rows' Sentinel splitters: the weapon's pierce, +15 % on a boss
            boss.setHealth(boss.getMaxHealth());
            BenchGear.equip(p, row);
            BenchCompat.stageGear(p, 5);
            double scoredHealth = com.celestialascent.boss.difficulty.GearScore.maxHealth(p), maxHealth = p.getMaxHealth();
            BenchCompat.buildGear(p, BenchCompat.buildSplitter("first_ascendant"));
            ResourceLocation health = Build.playerModifierId("first_ascendant_armor_health");
            var ascendant = p.getAttribute(Attributes.MAX_HEALTH).getModifier(health);
            h.assertTrue(ascendant != null && Build.isPlayerModifier(health), "the First Ascendant row's armour health, synced with the set bonuses: " + health);
            DifficultyWiringTests.near(h, 3 * PowerValues.ASCENDANT_HEALTH, ascendant.amount(), 1e-9,
                    "twelve of his splitters worn, three count (syncBonuses, the player-kind id)");
            DifficultyWiringTests.near(h, maxHealth + 3 * PowerValues.ASCENDANT_HEALTH, p.getMaxHealth(), 1e-9, "applied: +3 health");
            DifficultyWiringTests.near(h, scoredHealth, com.celestialascent.boss.difficulty.GearScore.maxHealth(p), 1e-9,
                    "the gear score's health as without the build (decision H.4): a player-kind modifier, skipped");
            BossBench.restore(p);
            DifficultyWiringTests.near(h, PerkValues.EDGE + PerkValues.TITAN_HEART + 3 * PowerValues.ASCENDANT_DAMAGE, Build.percent(p, boss, hit), 1e-6,
                    "the First Ascendant row's splitters: +30 % on a bare hit at full health");
            BenchGear.equip(p, row);
            BenchCompat.stageGear(p, 5);
            BenchCompat.buildGear(p, BenchCompat.buildSplitter("sun_herald"));
            BossBench.restore(p);
            DifficultyWiringTests.near(h, PerkValues.EDGE + PerkValues.TITAN_HEART + 3 * PowerValues.SENTINEL_PIERCE, Build.percent(p, boss, hit), 1e-6,
                    "the Imperial rows' Sentinel splitters: the pierce counts +15 % on a boss (B.14)");
        } finally {
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /** Whether a build fight of this attacker fails at its start ({@link #buildIsOn}). */
    private static boolean refuses(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        try {
            buildIsOn(h, boss, List.of(p));
            return false;
        } catch (GameTestAssertException e) {
            return true;
        }
    }

    /** Whether nothing the player wears or holds on its hotbar has perks or sockets. */
    private static boolean noBuild(ServerPlayer p) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack s = p.getItemBySlot(slot);
            if (Perks.has(s) || Sockets.has(s)) return false;
        }
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (Perks.has(s) || Sockets.has(s)) return false;
        }
        return true;
    }
}
