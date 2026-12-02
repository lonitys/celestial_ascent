package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Runs part of the GameTest suite. {@code ./gradlew runGameTestServer -PtestOnly=<regex>} keeps the tests whose
 * {@code batch:name} the regex finds (Java regex, case-insensitive; names are the test methods in lower case, a test
 * without a batch is in {@code defaultBatch}); the bench batches ({@link #BENCH_PREFIX}) run only with {@code -Pbench}.
 * <p>
 * The GameTest server copies the registry's tests in its constructor and groups them into batches in
 * {@code initServer}, right after {@code ServerAboutToStartEvent}: this listener filters that copy in between. Other
 * servers (the dev server, a client's integrated server) are left alone.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class TestFilter {
    private TestFilter() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    /** Every bench batch starts with this (Task 19's BossBench.BATCH_PREFIX must say the same; TestFilterTests gets that check when BossBench lands). */
    public static final String BENCH_PREFIX = "bench_";

    @SubscribeEvent
    public static void filter(ServerAboutToStartEvent e) {
        if (!(e.getServer() instanceof GameTestServer server)) return;
        Pattern only = pattern(System.getProperty("celestialascent.test.only", ""));
        boolean bench = Boolean.getBoolean("celestialascent.bench");
        List<TestFunction> tests = testFunctions(server);
        int before = tests.size();
        tests.removeIf(t -> !keep(t.batchName(), t.testName(), only, bench));
        String shown = only == null ? "none" : "'" + only.pattern() + "'";
        LOGGER.info("[TestFilter] {} of {} tests run (filter {}, bench {})", tests.size(), before, shown, bench);
        failIfEmpty(tests.size(), shown, bench);
    }

    /** A run that keeps no test would print "All 0 required tests passed" and exit 0: fail it instead. */
    static void failIfEmpty(int kept, String filter, boolean bench) {
        if (kept == 0) {
            throw new IllegalStateException("[TestFilter] the filter " + filter + " (bench " + bench
                    + ") keeps no test: check the -PtestOnly regex (or add -Pbench for the bench batches)");
        }
    }

    /** The filter for a -PtestOnly value, or null for none (blank). */
    public static Pattern pattern(String regex) {
        return regex == null || regex.isBlank() ? null : Pattern.compile(regex.trim(), Pattern.CASE_INSENSITIVE);
    }

    /** Whether a test runs: no bench batch without -Pbench, and the filter (if any) finds its {@code batch:name}. */
    public static boolean keep(String batch, String name, Pattern only, boolean bench) {
        if (batch.toLowerCase(Locale.ROOT).startsWith(BENCH_PREFIX) && !bench) return false;
        return only == null || only.matcher(batch + ":" + name).find();
    }

    @SuppressWarnings("unchecked")
    private static List<TestFunction> testFunctions(GameTestServer server) {
        try {
            // findField throwing UnableToFindFieldException (a renamed field) is the intended loud failure.
            Field f = ObfuscationReflectionHelper.findField(GameTestServer.class, "testFunctions");
            return (List<TestFunction>) f.get(server);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("cannot read the GameTest server's tests", ex);
        }
    }
}
