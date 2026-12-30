package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.SetId;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.weapons.BossCounters;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.Weapons;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.Shot;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The ranged bench: how fast the bow and the crossbow of a set kill a boss beside the set's sword, in BossBench's fights. Run
 * only with {@code -Pbench} ({@code bench_ranged_<boss>_<row>}: the three weapons one after the other, {@link #rows}); the
 * bench's own arithmetic, its archer and the perks' pairs are in the suite ({@link #BATCH}).
 * <p>
 * <b>A row</b> is a boss under Standard, solo, and one gear for all three weapons: the same armour, and all three on the hotbar,
 * so the boss's gear scaling is the same whichever is held ({@link #check} holds it to that). A stage I row fights tier I, a
 * stage V row tier V. The same seeds, too: what differs is the weapon.
 * <p>
 * <b>The archer</b> ({@link Archer}) shoots full shots through the item, with arrows from the inventory, and each arrow that
 * leaves flies into the boss with vanilla's own impact, so the weapon's number, the enchantments, the build, the set's ability,
 * the 8 % cap and the armour are the game's. The archer stands where the sword's attacker does and shoots at its own pace whatever
 * the boss's hurt cooldown is (nobody aims at that), but never at a raised ward.
 * <p>
 * <b>The pace</b> ({@link #interval}): the ticks the item takes to draw or load, and {@link #BOW_PAUSE} or
 * {@link #CROSSBOW_PAUSE} more to let go and press again: 22 for a bow, 33 for a crossbow. The bench's sword hits every 13
 * ticks (BossBench.fullStrengthTicks: 12 in real play), and never with a critical hit; {@link #critFactor} says what one with
 * {@link #CRITS} of them would do.
 * <p>
 * <b>The goals</b> ({@link #problem}, ranged spec §7.2) are for the rows without enchantments, against the sword that never
 * crits: each weapon at {@link #LOW} to {@link #HIGH} of the sword's speed with its own set's armour, with and without a build,
 * the mean of these rows at {@link #MEAN_LOW} to {@link #MEAN_HIGH}, and at least {@link #LOW} in full Ascendant armour. The
 * rows with enchantments are measured beside them.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RangedBenchTests {
    private RangedBenchTests() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    static final String LOG = "[BenchRanged]", LOG_MEAN = "[BenchRangedMean]", LOG_PAIR = "[RangedPair]";
    static final String BATCH = "d1_ranged_bench";

    /** One boss of each armour class: 14, 20 and 25 points. */
    static final List<String> BOSSES = List.of("frost_titan", "ender_colossus", "void_sovereign");
    static final List<WeaponKind> KINDS = List.of(WeaponKind.SWORD, WeaponKind.BOW, WeaponKind.CROSSBOW);
    static final double LOW = 0.75, HIGH = 1.05, MEAN_LOW = 0.80, MEAN_HIGH = 0.95;
    /** The most one perk of a pair may be better than the other both against one boss and against a group. */
    static final double PAIR = 1.6;
    /** Ticks from the end of a draw to the next one, and from the end of a load over the shot to the next load. */
    static final int BOW_PAUSE = 2, CROSSBOW_PAUSE = 3;
    /** The share of its hits a sword crits with in the second comparison. */
    static final double CRITS = 0.3;
    /** Blocks from the boss a build's archer shoots from: what Eagle Eye counts, within a melee fight's reach. */
    static final double AWAY = 10;

    /**
     * The perks of each weapon that hurt a boss most together with three First Ascendant splitters. The splitters, the armour's
     * perks and Siege Bolt or Eagle Eye reach the +30 % a boss takes at most, so the one perk that makes the sword and the
     * crossbow faster is worth more than its pair's +5 %; Bleed counts beside the hit, and the bench has no critical hits.
     */
    static final Map<WeaponKind, List<PerkId>> BEST = Map.of(WeaponKind.SWORD, List.of(PerkId.FLOW, PerkId.BLEED, PerkId.EXECUTION, PerkId.STAR_BLADE),
            WeaponKind.BOW, List.of(PerkId.TAUT_STRING, PerkId.EAGLE_EYE, PerkId.VOLLEY, PerkId.COMET_ARROW),
            WeaponKind.CROSSBOW, List.of(PerkId.QUICK_CRANK, PerkId.ARMOR_PIERCER, PerkId.BLAST_BOLT, PerkId.SIEGE_BOLT));

    /** One gear the three weapons are compared in. */
    record Row(String boss, String name, int stage, boolean ascendant, boolean enchanted, boolean build) {
        String test() {
            return BossBench.BATCH_PREFIX + "ranged_" + boss + "_" + name;
        }

        /** Whether the goals count it. */
        boolean goal() {
            return !enchanted;
        }

        SetId set() {
            return ascendant ? SetId.ASCENDANT : boss.equals("void_sovereign") ? SetId.STELLAR : SetId.TITAN;
        }

        /** The Titan weapons' element: the one of the boss's row, neutral to it. */
        Element element() {
            return set() != SetId.TITAN ? null : boss.equals("frost_titan") ? BenchCompat.neutralElement(boss) : BossReference.row(boss).weapons().get(0).element();
        }
    }

    static List<Row> rows(String boss) {
        List<Row> out = new ArrayList<>();
        for (boolean enchanted : new boolean[]{false, true}) {
            String with = enchanted ? "_enchanted" : "";
            out.addAll(List.of(new Row(boss, "1" + with, 1, false, enchanted, false),
                    new Row(boss, "5" + with, 5, false, enchanted, false), new Row(boss, "5_build" + with, 5, false, enchanted, true),
                    new Row(boss, "ascendant" + with, 5, true, enchanted, false), new Row(boss, "ascendant_build" + with, 5, true, enchanted, true)));
        }
        return out;
    }

    @GameTestGenerator
    public static Collection<TestFunction> rangedBench() {
        List<TestFunction> out = new ArrayList<>();
        for (String boss : BOSSES) {
            for (Row row : rows(boss)) {
                out.add(BenchCompat.benchTest(row.test(), boss, KINDS.size() * BossBench.timeout(BossBench.runs(boss)), h -> fight(h, row, new ArrayList<>())));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ the gear

    /**
     * The row's gear on {@code p}: the armour of the boss's reference row (the Frost Titan's: Titan armour, as from tier II on;
     * an Ascendant row's: the whole set), the set's sword, bow and crossbow on the hotbar, {@code held} selected, all at the
     * row's stage. Enchanted: the reference row's Sharpness, as much Power, Quick Charge III. A build: the armour's reference
     * build, and on each weapon its {@link #BEST} perks and three First Ascendant splitters; the crossbow's archer sneaks.
     */
    static void equip(ServerPlayer p, Row row, WeaponKind held) {
        BossReference.Row ref = BossReference.row(row.boss);
        if (row.ascendant) BenchGear.equip(p, BossReference.row("first_ascendant"));
        else if (row.boss.equals("frost_titan")) BenchCompat.titanGear(p, ref, row.element());
        else BenchGear.equip(p, ref);
        for (int i = 0; i < 9; i++) p.getInventory().setItem(i, ItemStack.EMPTY);
        for (WeaponKind kind : KINDS) {
            ItemStack s = new ItemStack(Weapons.get(row.set(), kind).get());
            if (row.element() != null) s.set(Titans.ELEMENT.get(), row.element());
            if (row.enchanted) {
                enchant(p, s, kind == WeaponKind.SWORD ? Enchantments.SHARPNESS : kind == WeaponKind.BOW ? Enchantments.POWER : Enchantments.QUICK_CHARGE,
                        kind == WeaponKind.CROSSBOW ? 3 : ref.sharpness());
            }
            p.getInventory().setItem(KINDS.indexOf(kind), s);
        }
        p.getInventory().selected = KINDS.indexOf(held);
        BenchCompat.stageGear(p, row.stage);
        if (!row.build) return;
        BenchCompat.buildGear(p, BenchCompat.buildSplitter(row.boss));
        for (int i = 0; i < KINDS.size(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            for (PerkId id : BEST.get(KINDS.get(i))) Perks.set(s, id.stage, id.option);
            BuildTestKit.sockets(s, "first_ascendant", "first_ascendant", "first_ascendant");
        }
        p.setShiftKeyDown(held == WeaponKind.CROSSBOW);
        BenchGear.applyEquipment(p);
    }

    private static void enchant(ServerPlayer p, ItemStack s, ResourceKey<Enchantment> key, int level) {
        Holder<Enchantment> e = p.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
        s.enchant(e, level);
    }

    // ------------------------------------------------------------------ the archer

    /** Ticks from one full shot of the bow or crossbow {@code p} holds to the next; between two bolts never less than their gap. */
    static int interval(ServerPlayer p) {
        ItemStack weapon = p.getMainHandItem();
        int full = ShotTestKit.fullTicks(p, weapon);
        return weapon.getItem() instanceof CrossbowItem ? Math.max(RangedValues.BOLT_GAP, full + CROSSBOW_PAUSE) : full + BOW_PAUSE;
    }

    /** Shoots with what the attacker holds. Its counts run over all fights of its test. */
    static final class Archer implements BossBench.Attack {
        private final GameTestHelper h;
        private final boolean away;
        /** Full shots; ticks one was ready and kept for a raised ward; shots whose own arrow did not hurt the boss. */
        int shots, paused, missed;

        Archer(GameTestHelper h, boolean away) {
            this.h = h;
            this.away = away;
        }

        @Override
        public int interval(ServerPlayer p) {
            return RangedBenchTests.interval(p);
        }

        @Override
        public boolean waits(CelestialBoss boss) {
            if (!boss.isWarded()) return false;
            paused++;
            return true;
        }

        @Override
        public void hit(CelestialBoss boss, ServerPlayer p) {
            shots++;
            if (!rangedHit(h, boss, p, away)) missed++;
        }
    }

    /**
     * One full shot of the weapon {@code p} holds: drawn or loaded and shot through the item, then every arrow that left, the
     * shot's own first, flies into the boss from above with vanilla's own tick. {@code away}: as if shot from {@link #AWAY}
     * blocks. Whether the shot's own arrow hurt the boss.
     */
    static boolean rangedHit(GameTestHelper h, CelestialBoss boss, ServerPlayer p, boolean away) {
        ItemStack weapon = p.getMainHandItem();
        if (weapon.isDamaged()) weapon.setDamageValue(0);
        p.getInventory().setItem(9, new ItemStack(Items.ARROW, 64));
        weapon.use(p.level(), p, InteractionHand.MAIN_HAND);
        weapon.releaseUsing(p.level(), p, weapon.getUseDuration(p) - ShotTestKit.fullTicks(p, weapon));
        p.stopUsingItem();
        if (weapon.getItem() instanceof CrossbowItem) weapon.use(p.level(), p, InteractionHand.MAIN_HAND);
        List<AbstractArrow> arrows = ShotTestKit.arrows(h, p);
        if (arrows.isEmpty()) throw new IllegalStateException(weapon + " did not shoot");
        for (AbstractArrow a : arrows) {
            Shot s = Shot.of(a);
            if (away) new Shot(s.power(), s.full(), s.extra(), s.mainHand(), s.sneaking(), away(boss, p)).put(a);
            ShotTestKit.hit(a, boss, new Vec3(0, -a.getDeltaMovement().length(), 0));
        }
        Shot own = Shot.of(arrows.get(0));
        boolean hurt = own != null && own.landed() && own.main(boss);
        for (AbstractArrow a : arrows) if (!a.isRemoved()) a.discard();
        return hurt;
    }

    /** The point {@link #AWAY} blocks from the boss's box, behind {@code p}. */
    private static Vec3 away(CelestialBoss boss, ServerPlayer p) {
        AABB box = boss.getBoundingBox();
        Vec3 step = p.position().subtract(boss.position()).multiply(1, 0, 1).normalize().scale(0.25), at = box.getCenter();
        while (box.distanceToSqr(at) < AWAY * AWAY + 0.01) at = at.add(step);
        return at;
    }

    // ------------------------------------------------------------------ the sword with critical hits

    /**
     * What the sword of {@code p} would do with {@link #CRITS} of its hits as critical ones, against itself without: a critical
     * hit is x1.5 of the attack damage, not of the enchantments' (Player.attack), then the boss's own factors, its 8 % cap and
     * its armour. The falling star an Ascendant sword's critical hit calls is not in it.
     */
    static double critFactor(CelestialBoss boss, ServerPlayer p) {
        DamageSource src = p.damageSources().playerAttack(p);
        float attack = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float more = EnchantmentHelper.modifyDamage(p.serverLevel(), p.getMainHandItem(), boss, src, attack) - attack;
        return 1 - CRITS + CRITS * taken(boss, src, attack * 1.5f + more) / taken(boss, src, attack + more);
    }

    private static double taken(CelestialBoss boss, DamageSource src, float hit) {
        float scale = (float) (boss.effectiveMaxHealth() / boss.getMaxHealth());
        return pierced(boss, src, Math.min(hit * BossCounters.bossHit(boss, src), boss.getMaxHealth() * CelestialBoss.HIT_CAP * scale) / scale, BossCounters.weapon(src));
    }

    /** What is left of a hit of {@code weapon} behind the boss's armour, of which a Void or Ascendant one ignores a part. */
    private static float pierced(CelestialBoss boss, DamageSource src, float hit, ItemStack weapon) {
        float left = CombatRules.getDamageAfterAbsorb(boss, hit, src, boss.getArmorValue(), (float) boss.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        float keep = WeaponAbilities.has(weapon, WeaponAbilities.Ability.VOID) ? 1 - WeaponAbilities.voidPierce(WeaponAbilities.stage(weapon)) : 1;
        return hit - (hit - left) * keep;
    }

    // ------------------------------------------------------------------ a row

    /** One weapon's fights of a row; {@code gear}: the boss's gear multiplier, {@code crit}: the sword's {@link #critFactor}. */
    private record Run(WeaponKind kind, BossBench.Median fights, int interval, double gear, double crit, Archer archer) {
        /** Shares of the boss's health a tick, healed ones included: the speed without the luck of a fight's heals. */
        double rate() {
            return fights.runs().stream().mapToDouble(r -> 1 - r.hpLeft() + r.healed()).sum() / fights.runs().stream().mapToInt(BossBench.Result::fightTicks).sum();
        }
    }

    /** The next weapon's fights of the row, and after the last the row's lines and verdict. */
    private static void fight(GameTestHelper h, Row row, List<Run> done) {
        if (done.size() == KINDS.size()) {
            check(h, row, done);
            return;
        }
        WeaponKind kind = KINDS.get(done.size());
        Archer archer = new Archer(h, row.build);
        double[] seen = new double[3];
        BossBench.fights(h, row.boss, "standard", 1, BossBench.runs(row.boss), (boss, attackers) -> {
            ServerPlayer p = attackers.get(0);
            equip(p, row, kind);
            // the tier here, not by a tier preset, whose own gear the boss's gear scaling would never forget (its ratchet)
            boss.setAscensionTier(AscensionTier.of(row.stage));
            boss.retune(BossTuning.forPreset(Preset.STANDARD));
            seen[0] = kind == WeaponKind.SWORD ? BossBench.Attack.SWORD.interval(p) : archer.interval(p);
            seen[1] = boss.gearMultipliers().health();
            seen[2] = kind == WeaponKind.SWORD ? critFactor(boss, p) : 1;
        }, kind == WeaponKind.SWORD ? BossBench.Attack.SWORD : archer, m -> {
            done.add(new Run(kind, m, (int) seen[0], seen[1], seen[2], archer));
            fight(h, row, done);
        });
    }

    /** The goal rows' shares measured in this run, by weapon and test (server thread): the mean needs all of them. */
    private static final Map<WeaponKind, Map<String, Double>> SHARES = new EnumMap<>(WeaponKind.class);

    /** Logs the row's lines; fails it on a fight that did not end, an unequal gear multiplier or a missed goal. */
    private static void check(GameTestHelper h, Row row, List<Run> done) {
        Run sword = done.get(0);
        List<String> problems = new ArrayList<>();
        for (Run r : done) {
            LOGGER.info(r.fights.line());
            double share = (double) sword.fights.fightTicks() / r.fights.fightTicks();
            double held = r.fights.runs().stream().mapToDouble(BossBench.Result::netHeld).average().orElse(0);
            LOGGER.info(String.format(Locale.ROOT, "%s boss=%s row=%s weapon=%s interval=%d median=%d share=%.3f shareCrit=%.3f shareRate=%.3f shots=%d paused=%d missed=%d gearH=%.3f netHeld=%.4f crit=%.3f",
                    LOG, row.boss, row.name, r.kind.key, r.interval, r.fights.fightTicks(), share, share / sword.crit, r.rate() / sword.rate(),
                    r.archer.shots, r.archer.paused, r.archer.missed, r.gear, held, sword.crit));
            if (!r.fights.finished()) problems.add(r.kind.key + ": a fight did not end");
            if (r.gear != sword.gear) problems.add(r.kind.key + ": the boss's gear multiplier is x" + r.gear + ", with the sword x" + sword.gear);
            if (r == sword || !row.goal()) continue;
            String missed = problem(row, share);
            if (missed != null) problems.add(r.kind.key + ": " + missed);
            if (row.ascendant) continue;
            Map<String, Double> shares = SHARES.computeIfAbsent(r.kind, k -> new HashMap<>());
            shares.put(row.test(), share);
            if (shares.size() < goalRows()) continue;
            double mean = shares.values().stream().mapToDouble(s -> s).average().orElse(0);
            LOGGER.info(String.format(Locale.ROOT, "%s weapon=%s rows=%d mean=%.3f", LOG_MEAN, r.kind.key, shares.size(), mean));
            if (mean < MEAN_LOW - 1e-9 || mean > MEAN_HIGH + 1e-9) problems.add(String.format(Locale.ROOT, "%s: the mean of its rows is %.3f, the goal %.2f to %.2f", r.kind.key, mean, MEAN_LOW, MEAN_HIGH));
        }
        if (problems.isEmpty()) h.succeed();
        else h.fail(row.boss + " " + row.name + ": " + String.join("; ", problems));
    }

    /** The rows each weapon's mean is of. */
    static long goalRows() {
        return BOSSES.stream().flatMap(b -> rows(b).stream()).filter(r -> r.goal() && !r.ascendant).count();
    }

    /** What is wrong with a weapon's share of the sword's speed in a row the goals count; null when nothing is. */
    static String problem(Row row, double share) {
        if (share < LOW - 1e-9) return String.format(Locale.ROOT, "%.3f of the sword's speed, the goal is at least %.2f", share, LOW);
        if (!row.ascendant && share > HIGH + 1e-9) return String.format(Locale.ROOT, "%.3f of the sword's speed, the goal is at most %.2f", share, HIGH);
        return null;
    }

    // ------------------------------------------------------------------ in the suite

    /** The bench's shape and its verdicts on their edges. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void rangedBenchArithmetic(GameTestHelper h) {
        List<String> names = rangedBench().stream().map(TestFunction::testName).toList();
        CoreTests.eq(h, 30, names.size(), "three bosses, ten rows each");
        CoreTests.eq(h, 30L, names.stream().distinct().filter(n -> n.startsWith(BossBench.BATCH_PREFIX)).count(), "each of its own name, run with the bench only");
        CoreTests.eq(h, 9L, goalRows(), "each weapon's mean: three bosses at the stages I and V, and at V with a build");
        Row own = rows("frost_titan").get(0), ascendant = rows("frost_titan").get(3);
        h.assertTrue(own.goal() && !own.ascendant && ascendant.goal() && ascendant.ascendant, "the rows the goals count");
        CoreTests.eq(h, List.of(true, true, false, false), List.of(problem(own, 0.75) == null, problem(own, 1.05) == null, problem(own, 0.749) == null, problem(own, 1.051) == null),
                "a row of the own set: 75 to 105 %, the edges inside");
        CoreTests.eq(h, List.of(true, true, false), List.of(problem(ascendant, 0.75) == null, problem(ascendant, 1.2) == null, problem(ascendant, 0.749) == null),
                "in Ascendant armour: at least 75 %");
        h.succeed();
    }

    /**
     * The bench's archer: its pace with each gear, one gear score whichever of the three weapons it holds, a full shot's damage
     * behind the boss's armour, no wait for the boss's hurt cooldown, as the sword's attacker has, but one at a raised ward.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void theArcherOnTheBench(GameTestHelper h) {
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), new BlockPos(8, 2, 9));
        boss.setNoAi(true);
        boss.skipIntro();
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        try {
            Map<String, List<Integer>> paces = Map.of("1", List.of(13, 22, 33), "1_enchanted", List.of(13, 22, 25), "5", List.of(13, 22, 33), "5_enchanted", List.of(13, 22, 25),
                    "5_build", List.of(12, 22, 31), "5_build_enchanted", List.of(12, 22, 24), "ascendant", List.of(10, 18, 27), "ascendant_enchanted", List.of(10, 18, 21),
                    "ascendant_build", List.of(10, 18, 26), "ascendant_build_enchanted", List.of(10, 18, 20));
            for (Row row : rows("frost_titan")) {
                List<Integer> pace = new ArrayList<>();
                List<GearScaling.Ratios> gear = new ArrayList<>();
                for (WeaponKind kind : KINDS) {
                    equip(p, row, kind);
                    boss.retune(BossTuning.forPreset(Preset.STANDARD).withMinFightShare(0)); // no safety net: many shots in one tick
                    CoreTests.eq(h, Weapons.get(row.set(), kind).get(), p.getMainHandItem().getItem(), row.name + ": the weapon in hand");
                    pace.add(kind == WeaponKind.SWORD ? BossBench.Attack.SWORD.interval(p) : interval(p));
                    gear.add(boss.gearRatios(p)); // not the multiplier: the boss keeps a player's best
                    if (kind == WeaponKind.SWORD) continue;
                    CoreTests.eq(h, row.build, Build.of(p).has(kind == WeaponKind.BOW ? PerkId.EAGLE_EYE : PerkId.SIEGE_BOLT), row.name + ": the weapon's build");
                    boss.setHealth(boss.getMaxHealth());
                    boss.invulnerableTime = 0;
                    ShotTestKit.forget(p);
                    h.assertTrue(rangedHit(h, boss, p, row.build), row.name + ", " + kind + ": the shot hurts the boss");
                    float took = boss.getMaxHealth() - boss.getHealth();
                    int full = RangedValues.damage(row.set(), kind, row.stage) + (row.ascendant ? Math.round(6 * RangedValues.factor(kind)) : 0) + (row.enchanted && kind == WeaponKind.BOW ? 4 : 0);
                    DamageSource arrow = p.damageSources().source(DamageTypes.ARROW, p);
                    float counted = Math.min(full * (row.ascendant ? 1.25f : 1), boss.getMaxHealth() * CelestialBoss.HIT_CAP);
                    float wanted = pierced(boss, arrow, counted, p.getMainHandItem());
                    GearScoreTests.near(h, Math.min(wanted * (row.build ? 1.3f : 1), boss.getMaxHealth() * CelestialBoss.HIT_CAP), took, 0.02, row.name + ", " + kind + ": the damage behind the armour");
                }
                CoreTests.eq(h, paces.get(row.name), pace, row.name + ": ticks between two hits of the sword, the bow and the crossbow");
                CoreTests.eq(h, 1L, gear.stream().distinct().count(), row.name + ": one gear score: " + gear);
            }
            Archer archer = new Archer(h, false);
            boss.invulnerableTime = 11;
            h.assertTrue(BossBench.Attack.SWORD.waits(boss) && !archer.waits(boss), "in the hurt cooldown: the sword waits, the archer shoots");
            boss.invulnerableTime = 10;
            h.assertFalse(BossBench.Attack.SWORD.waits(boss), "a full hit lands again");
            h.assertTrue(boss.ai().raiseWard(), "the ward rises");
            h.assertTrue(archer.waits(boss) && archer.waits(boss) && archer.paused == 2, "the shot waits while the ward is up, and every such tick counts");
            equip(p, rows("frost_titan").get(0), WeaponKind.SWORD);
            h.assertTrue(critFactor(boss, p) > 1.15 && critFactor(boss, p) < 1.25, "30 % critical hits through 14 armour: " + critFactor(boss, p));
        } finally {
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /**
     * The perks of the bow and the crossbow at stage V, each alone: what they do to one boss and to a group of five monsters,
     * with arrows really flown over about ten blocks, a tick. No perk is more than {@link #PAIR} times as good as the other of
     * its pair in both.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void noPerkOfAPairIsFarBetterEverywhere(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        Vec3 middle = new Vec3(7.5, 2, 12);
        List<String> wrong = new ArrayList<>();
        Map<PerkId, double[]> rates = new EnumMap<>(PerkId.class);
        SentinelConstruct boss = null;
        List<LivingEntity> group = new ArrayList<>();
        try {
            p.setShiftKeyDown(true); // Siege Bolt at its best
            for (int against = 0; against < 2; against++) {
                if (against == 0) {
                    boss = h.spawn(Empire.SENTINEL.get(), BlockPos.containing(middle));
                    boss.setNoAi(true);
                    boss.skipIntro();
                    boss.retune(BossTuning.legacy()); // no safety net: many shots in one tick
                    boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024); // no arrow here meets its 8 % cap
                    group.add(boss);
                } else {
                    group.forEach(Entity::discard);
                    group.clear();
                    for (Vec3 at : List.of(Vec3.ZERO, new Vec3(1.5, 0, 0), new Vec3(-1.5, 0, 0), new Vec3(0, 0, 1.5), new Vec3(1.2, 0, 1.2))) {
                        group.add(ShotTestKit.dummy(h, middle.add(at)));
                    }
                }
                for (PerkId id : PerkId.values()) {
                    if (id.kind != PerkKind.BOW && id.kind != PerkKind.CROSSBOW) continue;
                    ItemStack s = ShotTests.weapon(SetId.TITAN, id.kind == PerkKind.BOW ? WeaponKind.BOW : WeaponKind.CROSSBOW, 5);
                    Perks.set(s, id.stage, id.option);
                    rates.computeIfAbsent(id, k -> new double[2])[against] = rate(h, p, s, group);
                }
            }
            for (PerkId a : rates.keySet()) {
                if (a.option != PerkOption.A) continue;
                PerkId b = rates.keySet().stream().filter(o -> o.kind == a.kind && o.stage == a.stage && o.option == PerkOption.B).findFirst().orElseThrow();
                double one = rates.get(a)[0] / rates.get(b)[0], five = rates.get(a)[1] / rates.get(b)[1];
                LOGGER.info(String.format(Locale.ROOT, "%s %s %s against %s: boss x%.3f (%.4f, %.4f a tick), five monsters x%.3f (%.4f, %.4f)", LOG_PAIR, a.kind, a, b,
                        one, rates.get(a)[0], rates.get(b)[0], five, rates.get(a)[1], rates.get(b)[1]));
                if (Math.min(one, five) > PAIR || Math.max(one, five) < 1 / PAIR) wrong.add(a + " against " + b + ": x" + one + " and x" + five);
            }
            CoreTests.eq(h, 8, rates.size() / 2, "pairs");
            CoreTests.eq(h, List.of(), wrong, "pairs with one side far better in both");
        } finally {
            p.setShiftKeyDown(false);
            group.forEach(Entity::discard);
            ShotTestKit.arrows(h, p).forEach(Entity::discard);
            if (boss != null) CoreTests.cleanUp(h, boss, p);
        }
        h.succeed();
    }

    /** What twenty full shots of {@code weapon} at the middle one take from all of {@code group}, a tick at the archer's pace. */
    private static double rate(GameTestHelper h, ServerPlayer p, ItemStack weapon, List<LivingEntity> group) {
        int shots = 20; // Volley's every fourth, Comet Arrow's every fifth
        double sum = 0;
        for (int i = 0; i < shots; i++) {
            for (LivingEntity e : group) {
                e.setHealth(1000);
                e.invulnerableTime = 0;
            }
            for (AbstractArrow a : ShotTestKit.shoot(h, p, weapon, InteractionHand.MAIN_HAND, ShotTestKit.fullTicks(p, weapon), new ItemStack(Items.ARROW))) {
                for (int t = 0; t < 20 && !a.isRemoved() && Shot.of(a) != null; t++) ShotTestKit.tick(a);
                a.discard();
            }
            for (LivingEntity e : group) sum += 1000 - e.getHealth();
        }
        return sum / (shots * interval(p));
    }
}
