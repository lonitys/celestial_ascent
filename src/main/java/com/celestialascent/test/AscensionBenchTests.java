package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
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
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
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
 * within 10 % of the median). Each tier is fought with gear of its own stage ({@link #gearStage}: tier V with stage V
 * gear), and tier V's ratio is checked against the goal and against <b>the floor</b> (C1, spec §6.4): with stage V gear a
 * tier V fight still lasts at least {@link #RATIO_FLOOR} x its tier I fight ({@link #goalChecked}). Tiers II to IV are
 * logged only. Every tier is held to {@link #STRETCH}: its fight may grow no more than its health does (better gear only
 * shortens it), so its adds, hazards and rage never drag it out.
 * <p>
 * Log, one line per tier fight (BALANCE.md "Tier bench" reads it; {@code stretch} is the ratio over the health factor,
 * held to {@link #STRETCH}):
 * <pre>
 * [BenchTier] boss=&lt;id&gt; tier=&lt;II-V&gt; stage=&lt;gear stage&gt; median= tierI= ratio= health= stretch= damage= goal=&lt;-|met|missed&gt;[(recorded)] floor=&lt;-|ok|under&gt;[(recorded)]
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
        log.info(String.format(Locale.ROOT,
                "%s boss=%s tier=%s stage=%d median=%d tierI=%d ratio=%.3f health=x%.2f stretch=%.3f damage=x%.2f goal=%s floor=%s",
                LOG_TIER, r.boss(), tier.roman(), gearStage(tier), r.fightTicks(), target, ratio, tier.health(),
                ratio / tier.health(), tier.damage(), goal, floor));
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
        if (goalChecked(t) && ratio < RATIO_FLOOR - 1e-9) {
            return String.format(Locale.ROOT, "%d fight ticks against tier I's %d (x%.2f): the floor is at least x%.2f",
                    ticks, target, ratio, RATIO_FLOOR);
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
        CoreTests.eq(h, BossReference.BOSSES.size() * (TIERS.size() + 1), tierBench().size(), "every boss at every tier, and its survey");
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
        h.assertTrue(tierProblem(1000, 1000, AscensionTier.V, 1.8) == null, "x1.0 at tier V: the floor's edge, inside");
        h.assertTrue(tierProblem(999, 1000, AscensionTier.V, 1.8) != null, "under the floor");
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
}
