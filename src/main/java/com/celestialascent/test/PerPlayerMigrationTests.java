package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.core.ModConfig;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The health per player's migration (the user's decision of 2026-12-04, B1 spec amendment): a stored scalePerPlayer
 * that still equals the old default 0.5 exactly moves to 0.2, once ({@link ModConfig#migratePerPlayer(ModConfig.PerPlayer)}).
 * <p>
 * A GameTest can't make FML load a file into the live config without swapping every test's config under it, so the
 * file tests replay what FML does with a file ({@link File}) and run the handler's own method on it, and
 * {@link #theLoadEventsReachTheMigration} checks the wiring on the live config this server loaded.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class PerPlayerMigrationTests {
    private PerPlayerMigrationTests() {}

    /** A config file before 2.0: no preset, no marker, scalePerPlayer at the old default, a health multiplier of its own. */
    static final String OLD_110 = "[bosses]\nhealthMultiplier = 2.0\ndamageMultiplier = 1.0\nscalePerPlayer = 0.5\nlootShare = 0.05\n";

    /**
     * A config file as FML loads it ({@code ConfigTracker.loadConfig}): parsed, corrected when the spec finds it incorrect
     * (a key missing, such as the marker in every file from before it), then handed to the load event. {@link #save}
     * writes it as TOML text, as FML's save ({@code ILoadedConfig.save}, a sealed interface) writes the file.
     */
    static final class File {
        private final CommentedConfig config;
        String text;
        int saves;

        private File(String toml) {
            config = new TomlParser().parse(toml);
            if (!ModConfig.SPEC.isCorrect(config)) ModConfig.SPEC.correct(config);
        }

        /** A server starts with this file: FML's load, then what the Loading event's handler runs. */
        static File start(String toml) {
            File f = new File(toml);
            ModConfig.migratePerPlayer(f.config, f::save, "PerPlayerMigrationTests (a test file, not the server's)");
            return f;
        }

        CommentedConfig config() {
            return config;
        }

        void save() {
            saves++;
            text = new TomlWriter().writeToString(config);
        }

        double value() {
            return ((Number) config.get("bosses.scalePerPlayer")).doubleValue();
        }

        boolean marker() {
            return Boolean.TRUE.equals(config.get("bosses.perPlayerMigrated"));
        }
    }

    private static void state(GameTestHelper h, File f, double value, boolean marker, int saves, String what) {
        CoreTests.eq(h, value, f.value(), what + ": scalePerPlayer");
        CoreTests.eq(h, marker, f.marker(), what + ": the marker");
        CoreTests.eq(h, saves, f.saves, what + ": saves");
    }

    /** The rule as a pure unit: only 0.5 exactly, only while the marker is unset; the marker is set either way. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void ruleMovesOnlyTheOldDefaultOnce(GameTestHelper h) {
        CoreTests.eq(h, 0.5, ModConfig.OLD_SCALE_PER_PLAYER, "the old default");
        CoreTests.eq(h, 0.2, ModConfig.BOSS_SCALE_PER_PLAYER.getDefault(), "the new default");
        CoreTests.eq(h, BossTuning.Globals.DEFAULT.scalePerPlayer(), ModConfig.BOSS_SCALE_PER_PLAYER.getDefault(),
                "the resolver's default globals take the config's default");
        CoreTests.eq(h, false, ModConfig.BOSS_PER_PLAYER_MIGRATED.getDefault(), "a file without the marker reads it as unset");
        double[][] cases = {
                // stored value, marker (1 = set), value after, marker after
                {0.5, 0, 0.2, 1}, {0.3, 0, 0.3, 1}, {0.2, 0, 0.2, 1}, {0.0, 0, 0.0, 1}, {0.5000001, 0, 0.5000001, 1},
                {0.4999999, 0, 0.4999999, 1}, {1.0, 0, 1.0, 1}, {0.5, 1, 0.5, 1}, {0.3, 1, 0.3, 1}};
        for (double[] c : cases) {
            ModConfig.PerPlayer got = ModConfig.migratePerPlayer(new ModConfig.PerPlayer(c[0], c[1] == 1));
            CoreTests.eq(h, new ModConfig.PerPlayer(c[2], c[3] == 1), got, "stored " + c[0] + (c[1] == 1 ? " (marker set)" : ""));
        }
        h.succeed();
    }

    /**
     * A file from 1.1.0 holds 0.5: it moves to 0.2 and the marker is set, saved once; its other values stay. The next start
     * reads the saved file and changes nothing; an admin who then sets 0.5 again keeps it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void oldFileMovesToTheNewDefaultOnce(GameTestHelper h) {
        File f = File.start(OLD_110);
        state(h, f, 0.2, true, 1, "a 1.1.0 file");
        CoreTests.eq(h, 2.0, f.config().get("bosses.healthMultiplier"), "its own health multiplier stays");
        h.assertTrue(ModConfig.SPEC.isCorrect(f.config()), "the migrated file is correct for the spec");
        File next = File.start(f.text);
        state(h, next, 0.2, true, 0, "the next start");
        next.config().set("bosses.scalePerPlayer", 0.5); // the admin edits the file
        next.save();
        File edited = File.start(next.text);
        state(h, edited, 0.5, true, 0, "0.5 set again after the migration");
        h.succeed();
    }

    /** A file from a 2.0 preview (preset and sections already there, no marker) holding 0.5 moves too; its preset stays. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void previewFileMovesToo(GameTestHelper h) {
        File f = File.start("[bosses]\npreset = \"finale\"\nscalePerPlayer = 0.5\nshowScaling = false\n"
                + "[bosses.frost_titan]\ndamageMultiplier = 2.0\n");
        state(h, f, 0.2, true, 1, "a 2.0 preview file");
        CoreTests.eq(h, "finale", f.config().get("bosses.preset"), "its preset stays");
        CoreTests.eq(h, false, f.config().get("bosses.showScaling"), "its chat line setting stays");
        CoreTests.eq(h, 2.0, f.config().get("bosses.frost_titan.damageMultiplier"), "its boss section stays");
        h.succeed();
    }

    /** Any other stored value is the admin's choice: it stays, and only the marker is written. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void otherValuesStay(GameTestHelper h) {
        for (double v : new double[]{0.3, 0.0, 1.0, 0.55}) {
            File f = File.start(OLD_110.replace("scalePerPlayer = 0.5", "scalePerPlayer = " + v));
            state(h, f, v, true, 1, "a file holding " + v);
            state(h, File.start(f.text), v, true, 0, "its next start");
        }
        h.succeed();
    }

    /** A new file gets the new default and an unset marker from FML's correction; the handler only sets the marker. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void newFileGetsTheNewDefault(GameTestHelper h) {
        CommentedConfig fresh = new TomlParser().parse("");
        ModConfig.SPEC.correct(fresh);
        CoreTests.eq(h, 0.2, fresh.get("bosses.scalePerPlayer"), "a new file's scalePerPlayer");
        CoreTests.eq(h, false, fresh.get("bosses.perPlayerMigrated"), "a new file's marker before the handler");
        File f = File.start("");
        state(h, f, 0.2, true, 1, "a new file");
        state(h, File.start(f.text), 0.2, true, 0, "its next start");
        h.succeed();
    }

    /**
     * The wiring, on the live config this server loaded through FML: the load events reached the migration, the file's
     * marker is set, and a Reloading posted on the mod's bus (as FML's watcher posts it) reaches it again. With the marker
     * set that check writes nothing. Its own batch: it posts on the mod's event bus.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_config_migration")
    public static void theLoadEventsReachTheMigration(GameTestHelper h) {
        h.assertTrue(ModConfig.perPlayerChecks() > 0, "the Loading event of this server's config reached ModConfig.migrateOnLoad");
        h.assertTrue(ModConfig.BOSS_PER_PLAYER_MIGRATED.get(), "the live config's marker is set (run/config/celestialascent-common.toml)");
        net.neoforged.fml.config.ModConfig config = ModConfigs.getModConfigs(CelestialAscent.MODID).stream()
                .filter(c -> c.getSpec() == ModConfig.SPEC).findFirst().orElseThrow();
        IEventBus bus = ModList.get().getModContainerById(CelestialAscent.MODID).orElseThrow().getEventBus();
        int before = ModConfig.perPlayerChecks();
        double value = ModConfig.BOSS_SCALE_PER_PLAYER.get();
        bus.post(new ModConfigEvent.Reloading(config));
        CoreTests.eq(h, before + 1, ModConfig.perPlayerChecks(), "a Reloading on the mod's bus reaches the migration");
        CoreTests.eq(h, value, ModConfig.BOSS_SCALE_PER_PLAYER.get(), "with the marker set it changes nothing");
        h.succeed();
    }
}
