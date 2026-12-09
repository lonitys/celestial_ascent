package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossDrops;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.ModConfig;
import com.celestialascent.economy.Coins;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialConfig;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The Trial's pure units (B2b spec §3, decisions D1, D4, F): the rushes, their costs and rewards, the timings, the switch. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialPureTests {
    private TrialPureTests() {}

    static final String PURE = "b2b_pure";
    static final String CONFIG = "b2b_config";

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path);
    }

    private static List<ResourceLocation> ids(String... paths) {
        return Arrays.stream(paths).map(TrialPureTests::id).toList();
    }

    /** The four rushes, their bosses in ladder order (decision D1), and their names. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void rushesAndTheirBosses(GameTestHelper h) {
        CoreTests.eq(h, List.of("titans", "empire_abyss", "stars", "great"), Arrays.stream(Rush.values()).map(Rush::key).toList(), "the rushes in order");
        CoreTests.eq(h, ids("frost_titan", "tide_titan", "storm_titan", "magma_titan"), Rush.TITANS.bosses(), "the Titans in ladder order");
        CoreTests.eq(h, ids("sentinel_construct", "ender_colossus", "void_sovereign"), Rush.EMPIRE_ABYSS.bosses(), "Empire & Abyss in ladder order");
        CoreTests.eq(h, ids("astral_seraph", "nebula_leviathan", "sun_herald"), Rush.STARS.bosses(), "the Stars in ladder order");
        CoreTests.eq(h, BossReference.BOSSES.stream().filter(id -> !id.equals("first_ascendant")).map(TrialPureTests::id).toList(), Rush.GREAT.bosses(),
                "the Great Rush: the whole ladder but the First Ascendant (B3a; B3b adds his act)");
        CoreTests.eq(h, id("void_sovereign"), Rush.GREAT.bosses().get(Rush.GREAT.bosses().size() - 1), "the Great Rush ends with the Void Sovereign");
        Set<ResourceLocation> regional = new HashSet<>();
        int sum = 0;
        for (Rush r : List.of(Rush.TITANS, Rush.EMPIRE_ABYSS, Rush.STARS)) {
            regional.addAll(r.bosses());
            sum += r.bosses().size();
        }
        CoreTests.eq(h, 10, sum, "the three regional rushes hold ten bosses");
        CoreTests.eq(h, 10, regional.size(), "no boss in two regional rushes");
        for (Rush r : Rush.values()) {
            CoreTests.eq(h, r, Rush.byKey(r.key()), "byKey " + r.key());
            CoreTests.eq(h, r, Rush.byIndex(r.ordinal()), "byIndex " + r.ordinal());
            CoreTests.eq(h, r.key(), r.getSerializedName(), "serialized name of " + r);
            CoreTests.eq(h, "trial.celestialascent.rush." + r.key(), ((TranslatableContents) r.title().getContents()).getKey(), "title of " + r);
            CoreTests.eq(h, "trial.celestialascent.rush." + r.key() + ".condition", ((TranslatableContents) r.condition().getContents()).getKey(),
                    "condition of " + r);
        }
        h.assertTrue(Rush.byKey("nope") == null && Rush.byIndex(4) == null && Rush.byIndex(-1) == null, "no rush for an unknown key or index");
        h.succeed();
    }

    /** The cost (decision D4: a seal per boss at every tier, from III the summon's splitters per boss) and the splitters a win pays (x1.5, rounded down). */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void rushCostsAndRewards(GameTestHelper h) {
        int[] splitters = {0, 0, 1, 2, 3}, rewards = {0, 1, 3, 4, 6};
        for (Rush r : Rush.values()) {
            CoreTests.eq(h, r.bosses().size(), r.seals(), r + ": a seal per boss");
            for (AscensionTier t : AscensionTier.values()) {
                CoreTests.eq(h, splitters[t.number - 1], r.splittersPerBoss(t), r + " splitters per boss at " + t);
                CoreTests.eq(h, t.splitters(), r.splittersPerBoss(t), r + " as a single summon at " + t);
                CoreTests.eq(h, rewards[t.number - 1], r.splitterReward(t), r + " splitters per boss a win pays at " + t);
                CoreTests.eq(h, (int) Math.floor(Rush.REWARD * t.splitterReward()), r.splitterReward(t), r + ": x1.5 a single win's at " + t);
            }
        }
        h.succeed();
    }

    /** Each rush's coins: 1.5 x the mean coin loot of its bosses, computed here from BossDrops (decision F). */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void rushCoinsFromTheBossDrops(GameTestHelper h) {
        for (Rush r : Rush.values()) {
            double mean = 0;
            for (ResourceLocation boss : r.bosses()) {
                BossDrops.Entry entry = BossDrops.of(BuiltInRegistries.ENTITY_TYPE.get(boss)).orElseThrow();
                for (BossDrops.Drop d : entry.drops()) {
                    long unit = Coins.unitValue(new ItemStack(d.item().get()));
                    if (unit > 0) mean += (d.min() + d.max()) / 2.0 * unit;
                }
            }
            h.assertTrue(mean > 0, r + "'s bosses drop coins");
            CoreTests.eq(h, (long) Math.floor(Rush.REWARD * mean), r.coins(), r + ": 1.5 x the mean coin loot of its bosses");
            CoreTests.eq(h, r.coins(), r.coins(), r + ": the same amount on every call");
        }
        h.succeed();
    }

    /** Every boss of the ladder has coin loot, so one added without a coin row (B3) fails here instead of paying less in the Great Rush. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void everyLadderBossHasCoinLoot(GameTestHelper h) {
        for (String path : BossReference.BOSSES) {
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id(path));
            h.assertTrue(type.isPresent(), path + " is a registered entity type");
            var entry = BossDrops.of(type.get());
            h.assertTrue(entry.isPresent(), path + " has a BossDrops entry");
            h.assertTrue(entry.get().drops().stream().anyMatch(d -> Coins.unitValue(new ItemStack(d.item().get())) > 0), path + " drops coins");
        }
        h.succeed();
    }

    /** The run's timings (decision D7): arrival 5 s, pause 15 s, return 30 s, the beacon's give-up window 5 s; the tests' shorter ones. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void trialTimings(GameTestHelper h) {
        CoreTests.eq(h, new TrialTimings(100, 300, 600, 100), TrialTimings.DEFAULT, "the default timings");
        h.assertTrue(TrialTimings.FAST.arrival() < TrialTimings.DEFAULT.arrival() && TrialTimings.FAST.pause() < TrialTimings.DEFAULT.pause()
                && TrialTimings.FAST.returning() < TrialTimings.DEFAULT.returning(), "the tests' timings are shorter");
        CoreTests.eq(h, TrialTimings.FAST, TrialTimings.of(TrialTimings.FAST.toArray()), "a round trip");
        CoreTests.eq(h, TrialTimings.DEFAULT, TrialTimings.of(new int[]{1, 2}), "a malformed save reads as the default");
        CoreTests.eq(h, TrialTimings.DEFAULT, TrialTimings.of(new int[]{0, 300, 600, 100}), "a timing below 1 reads as the default");
        CoreTests.eq(h, TrialTimings.DEFAULT, TrialTimings.of(null), "no save reads as the default");
        CoreTests.eq(h, TrialTimings.DEFAULT, TrialTimings.of(new int[]{1, 1, 1, 1, 1}), "five values read as the default");
        CoreTests.eq(h, TrialTimings.DEFAULT, TrialTimings.of(new int[]{1, 1, 1, -1}), "a negative last value reads as the default");
        h.succeed();
    }

    /** The switch (decision D17): on by default; off turns the Trial off. */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG)
    public static void trialSwitch(GameTestHelper h) {
        CoreTests.eq(h, true, ModConfig.ASCENSION_TRIAL_ENABLED.getDefault(), "the config's default: on");
        switchBefore = ModConfig.ASCENSION_TRIAL_ENABLED.get();
        try {
            ModConfig.ASCENSION_TRIAL_ENABLED.set(true);
            h.assertTrue(TrialConfig.enabled(), "on");
            ModConfig.ASCENSION_TRIAL_ENABLED.set(false);
            h.assertFalse(TrialConfig.enabled(), "off");
        } finally {
            restoreConfig(h.getLevel());
        }
        h.succeed();
    }

    /** The switch before {@link #trialSwitch} changed it, or null. */
    private static Boolean switchBefore;

    /** The switch back as it was before the test (final fix: a server that runs with the Trial off keeps it off), however the test ended. */
    @AfterBatch(batch = CONFIG)
    public static void restoreConfig(ServerLevel level) {
        if (switchBefore != null) ModConfig.ASCENSION_TRIAL_ENABLED.set(switchBefore);
        switchBefore = null;
    }
}
