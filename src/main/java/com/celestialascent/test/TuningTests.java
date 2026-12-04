package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.FrostTitan;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The difficulty presets and the one resolver (B1 spec §1). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TuningTests {
    private TuningTests() {}

    static final String PURE = "b1_pure";

    /** Doubles equal to 1e-6 (B1's pure tests compare floats widened to double too). */
    static void near(GameTestHelper h, double expected, double actual, String what) {
        if (Math.abs(expected - actual) > 1e-6) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    /** The spec's table, value for value. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void presetsMatchTheSpecTable(GameTestHelper h) {
        double[][] want = {
                // health, damage, attack pace, gear scaling, min fight share, per-player factor
                {0.7, 0.7, 1.25, 0.0, 0.0, 0.75},
                {1.0, 1.0, 1.0, 0.5, 0.4, 1.0},
                {1.25, 1.5, 0.8, 1.0, 0.7, 1.25}};
        Preset[] presets = {Preset.RELAXED, Preset.STANDARD, Preset.FINALE};
        for (int i = 0; i < 3; i++) {
            Preset p = presets[i];
            double[] got = {p.health, p.damage, p.attackPace, p.gearScaling, p.minFightShare, p.perPlayerFactor};
            for (int k = 0; k < 6; k++) near(h, want[i][k], got[k], p.id + " value " + k);
        }
        CoreTests.eq(h, List.of("relaxed", "standard", "finale"), Preset.ids(), "config ids in order");
        h.succeed();
    }

    /** An unknown, empty or missing preset reads as Standard, as an old config file without the key does. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void presetByNameDefaultsToStandard(GameTestHelper h) {
        CoreTests.eq(h, Preset.FINALE, Preset.byName("finale"), "finale");
        CoreTests.eq(h, Preset.RELAXED, Preset.byName(" Relaxed "), "any case, trimmed");
        CoreTests.eq(h, Preset.STANDARD, Preset.byName("hardcore"), "unknown");
        CoreTests.eq(h, Preset.STANDARD, Preset.byName(""), "empty");
        CoreTests.eq(h, Preset.STANDARD, Preset.byName(null), "missing");
        h.succeed();
    }

    /** The preset, then the global options, then the boss's section; -1 falls through to the preset. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void resolveTakesPresetThenGlobalsThenSection(GameTestHelper h) {
        BossTuning.Globals g = new BossTuning.Globals(2.0, 3.0, 0.4, true);
        BossTuning std = BossTuning.resolve(Preset.STANDARD, g, BossTuning.Overrides.NONE);
        near(h, 2.0, std.health(), "standard health x global");
        near(h, 3.0, std.damage(), "standard damage x global");
        near(h, 0.4, std.perPlayer(), "standard per player");
        near(h, 0.3, BossTuning.resolve(Preset.RELAXED, g, BossTuning.Overrides.NONE).perPlayer(), "relaxed per player: 0.4 x 0.75");
        BossTuning fin = BossTuning.resolve(Preset.FINALE, g, BossTuning.Overrides.NONE);
        near(h, 2.5, fin.health(), "finale health x global");
        near(h, 4.5, fin.damage(), "finale damage x global");
        near(h, 0.5, fin.perPlayer(), "finale per player: 0.4 x 1.25");
        near(h, 0.8, fin.attackPace(), "finale pace");
        near(h, 1.0, fin.gearScaling(), "finale gear scaling");
        near(h, 0.7, fin.minFightShare(), "finale min fight share");
        near(h, 1.0, fin.referenceGear(), "reference gear without a section");

        BossTuning.Overrides o = new BossTuning.Overrides(1.5, -1, 0.5, 0, 0.2, 2.0);
        BossTuning own = BossTuning.resolve(Preset.FINALE, BossTuning.Globals.DEFAULT, o);
        near(h, 1.5, own.health(), "the section's health replaces the preset's");
        near(h, 1.5, own.damage(), "-1 damage falls through to the preset");
        near(h, 0.5, own.attackPace(), "the section's pace");
        near(h, 0.0, own.gearScaling(), "0 gear scaling is a value (off), not a fall-through");
        near(h, 0.2, own.minFightShare(), "the section's min fight share");
        near(h, 2.0, own.referenceGear(), "the section's reference gear");
        BossTuning withGlobal = BossTuning.resolve(Preset.FINALE, g, o);
        near(h, 3.0, withGlobal.health(), "the global multiplier still multiplies the section's health");

        BossTuning fallThrough = BossTuning.resolve(Preset.FINALE, BossTuning.Globals.DEFAULT, BossTuning.Overrides.NONE);
        CoreTests.eq(h, BossTuning.forPreset(Preset.FINALE), fallThrough, "every -1 falls through to the preset");
        CoreTests.eq(h, Preset.STANDARD, BossTuning.DEFAULT.preset(), "the default is Standard");
        h.succeed();
    }

    /**
     * The health per extra player at the default global options (the user's decision of 2026-12-04): +15 %, +20 % and
     * +25 %, as the boss info command prints them, and the resolver's default globals are the config's defaults.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void perPlayerHealthByPreset(GameTestHelper h) {
        double[] want = {0.15, 0.2, 0.25};
        String[] printed = {"15", "20", "25"};
        Preset[] presets = {Preset.RELAXED, Preset.STANDARD, Preset.FINALE};
        for (int i = 0; i < 3; i++) {
            double pp = BossTuning.forPreset(presets[i]).perPlayer();
            near(h, want[i], pp, presets[i].id + " per player");
            // BossInfo's "+%.0f%% health per added player"
            CoreTests.eq(h, printed[i], String.format(java.util.Locale.ROOT, "%.0f", pp * 100), presets[i].id + " as boss info prints it");
            near(h, 1 + 3 * want[i], CelestialBoss.scaledHealth(1, 4, pp), presets[i].id + " health at 4 players");
        }
        near(h, 1.6, BossTuning.DEFAULT.perPlayer() * 3 + 1, "Standard at 4 players: health x1.6");
        CoreTests.eq(h, ModConfig.BOSS_HEALTH_MULT.getDefault(), BossTuning.Globals.DEFAULT.healthMultiplier(), "default health multiplier");
        CoreTests.eq(h, ModConfig.BOSS_DAMAGE_MULT.getDefault(), BossTuning.Globals.DEFAULT.damageMultiplier(), "default damage multiplier");
        CoreTests.eq(h, ModConfig.BOSS_SCALE_PER_PLAYER.getDefault(), BossTuning.Globals.DEFAULT.scalePerPlayer(), "default scalePerPlayer");
        CoreTests.eq(h, ModConfig.BOSS_SHOW_SCALING.getDefault(), BossTuning.Globals.DEFAULT.showScaling(), "default showScaling");
        h.succeed();
    }

    /** Attack pace scales the gaps between attacks; a faster pace never takes a gap below 20 ticks. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void pacedGapScalesTheGaps(GameTestHelper h) {
        CoreTests.eq(h, 160, BossTuning.pacedGap(160, 1.0), "standard keeps it");
        CoreTests.eq(h, 128, BossTuning.pacedGap(160, 0.8), "finale shortens it");
        CoreTests.eq(h, 200, BossTuning.pacedGap(160, 1.25), "relaxed lengthens it");
        CoreTests.eq(h, 20, BossTuning.pacedGap(22, 0.8), "never below 20 ticks");
        CoreTests.eq(h, 20, BossTuning.pacedGap(20, 0.8), "20 stays 20");
        CoreTests.eq(h, 12, BossTuning.pacedGap(12, 0.8), "a gap already shorter than 20 is never shortened");
        CoreTests.eq(h, 6, BossTuning.pacedGap(6, 0.8), "the stage-3 global gap stays");
        CoreTests.eq(h, 25, BossTuning.pacedGap(20, 1.25), "relaxed global gap");
        CoreTests.eq(h, 8, BossTuning.pacedGap(6, 1.25), "relaxed stage-3 global gap (7.5 rounds up)");
        CoreTests.eq(h, 0, BossTuning.pacedGap(0, 0.8), "no gap stays none");
        h.succeed();
    }

    /** legacy(): Standard without gear scaling and safety net, the boss as phase 3 left it (for old tests). */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void legacyHasNoGearScalingOrSafetyNet(GameTestHelper h) {
        BossTuning l = BossTuning.legacy();
        CoreTests.eq(h, Preset.STANDARD, l.preset(), "standard");
        near(h, 0, l.gearScaling(), "no gear scaling");
        near(h, 0, l.minFightShare(), "no safety net");
        near(h, 1, l.health(), "health");
        near(h, 1, l.damage(), "damage");
        near(h, 2.5, BossTuning.DEFAULT.withDamage(2.5).damage(), "withDamage");
        h.assertFalse(BossTuning.DEFAULT.withShowScaling(false).showScaling(), "withShowScaling");
        h.succeed();
    }

    static final String CONFIG = "b1_config";

    /** A config file from before B1 has no preset: it reads as Standard and keeps its own values. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void oldConfigWithoutPresetReadsStandard(GameTestHelper h) {
        CommentedConfig cfg = new TomlParser().parse(
                "[bosses]\nhealthMultiplier = 2.0\ndamageMultiplier = 1.5\nscalePerPlayer = 0.5\nlootShare = 0.05\n");
        h.assertFalse(ModConfig.SPEC.isCorrect(cfg), "the old file lacks the new keys");
        ModConfig.SPEC.correct(cfg);
        CoreTests.eq(h, "standard", cfg.get("bosses.preset"), "no preset reads as standard");
        CoreTests.eq(h, 2.0, cfg.get("bosses.healthMultiplier"), "its own health multiplier stays");
        CoreTests.eq(h, 1.5, cfg.get("bosses.damageMultiplier"), "its own damage multiplier stays");
        // FML's correction keeps the old default; the load event's migration moves it (PerPlayerMigrationTests).
        CoreTests.eq(h, 0.5, cfg.get("bosses.scalePerPlayer"), "its scalePerPlayer stays through the correction");
        CoreTests.eq(h, false, cfg.get("bosses.perPlayerMigrated"), "the correction adds the marker unset");
        CoreTests.eq(h, -1.0, cfg.get("bosses.frost_titan.damageMultiplier"), "a new boss section takes the preset's value");
        CoreTests.eq(h, true, cfg.get("bosses.showScaling"), "the chat line is on");
        h.succeed();
    }

    /** The preset key accepts any case; an unknown value is corrected to standard. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void presetKeyAcceptsAnyCase(GameTestHelper h) {
        CommentedConfig ok = new TomlParser().parse("[bosses]\npreset = \"Finale\"\n");
        ModConfig.SPEC.correct(ok);
        CoreTests.eq(h, "Finale", ok.get("bosses.preset"), "a mixed-case preset survives correction");
        CoreTests.eq(h, Preset.FINALE, Preset.byName(ok.get("bosses.preset")), "and reads as finale");
        CommentedConfig bad = new TomlParser().parse("[bosses]\npreset = \"hard\"\n");
        ModConfig.SPEC.correct(bad);
        CoreTests.eq(h, "standard", bad.get("bosses.preset"), "an unknown preset is corrected to standard");
        h.succeed();
    }

    /** One section per boss, in ladder order. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void configHasASectionPerBoss(GameTestHelper h) {
        CoreTests.eq(h, BossReference.BOSSES, List.copyOf(ModConfig.BOSS_SECTIONS.keySet()), "the sections");
        h.succeed();
    }

    /**
     * Values set in the config reach the resolver: the preset, a boss's own section, the fall-through of the others. A
     * boss that read the config before the change picks it up on its next scaling update.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG, timeoutTicks = 100)
    public static void configReachesTheResolver(GameTestHelper h) {
        ModConfigSpec.DoubleValue frostDamage = ModConfig.BOSS_SECTIONS.get("frost_titan").damage();
        double global = ModConfig.BOSS_DAMAGE_MULT.get(), globalHealth = ModConfig.BOSS_HEALTH_MULT.get();
        FrostTitan boss = DifficultyWiringTests.frost(h);
        try {
            ModConfig.BOSS_PRESET.set(Preset.STANDARD.id); // run/config is shared with the dev client: never assume its preset
            CoreTests.eq(h, Preset.STANDARD, boss.tuning().preset(), "the boss has read the config before the change");
            ModConfig.BOSS_PRESET.set("finale");
            frostDamage.set(2.0);
            BossTuning frost = BossTuning.forBoss("frost_titan"), tide = BossTuning.forBoss("tide_titan");
            CoreTests.eq(h, Preset.FINALE, frost.preset(), "the preset");
            near(h, 2.0 * global, frost.damage(), "the frost titan's own damage");
            near(h, 1.5 * global, tide.damage(), "the tide titan falls through to finale");
            near(h, 1.25 * globalHealth, tide.health(), "finale health");
            near(h, 1.5 * global, BossTuning.forBoss(null).damage(), "no boss: the preset and the global options");
            boss.rescaleNow();
            CoreTests.eq(h, Preset.FINALE, boss.tuning().preset(), "a boss picks the config up on its next scaling update");
            near(h, 2.0 * global, boss.damageFactor(), "with its own section's damage");
        } finally {
            restoreConfig(h.getLevel());
            boss.discard();
        }
        CoreTests.eq(h, Preset.STANDARD, BossTuning.forBoss("frost_titan").preset(), "restored");
        h.succeed();
    }

    /**
     * Every boss reads its own section ({@code bosses.<path of its bossId>}): each section gets its own damage, and a boss
     * whose id path missed its section would fall through to the preset's.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG, timeoutTicks = 100)
    public static void everyBossReadsItsOwnSection(GameTestHelper h) {
        double global = ModConfig.BOSS_DAMAGE_MULT.get();
        List<String> ids = BossReference.BOSSES;
        try {
            for (int i = 0; i < ids.size(); i++) ModConfig.BOSS_SECTIONS.get(ids.get(i)).damage().set(1.1 + 0.1 * i);
            for (int i = 0; i < ids.size(); i++) {
                CelestialBoss boss = BossReferenceTests.create(h, ids.get(i)); // made, never added: its tuning reads the config
                near(h, (1.1 + 0.1 * i) * global, boss.damageFactor(), ids.get(i) + " (bossId " + boss.bossId() + ") reads its own section");
            }
        } finally {
            restoreConfig(h.getLevel());
        }
        h.succeed();
    }

    @AfterBatch(batch = CONFIG)
    public static void restoreConfig(ServerLevel level) {
        ModConfig.BOSS_PRESET.set(Preset.STANDARD.id);
        for (ModConfig.BossSection s : ModConfig.BOSS_SECTIONS.values()) s.damage().set(-1.0);
    }
}
