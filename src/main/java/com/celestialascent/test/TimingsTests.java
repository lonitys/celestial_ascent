package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * The bosses' timings files (tools/art/timings/&lt;boss&gt;.json, {@link BossTimings}) match the live values: the art
 * scripts read them, so a timing changed in Java without a new file fails here instead of in a clip that no longer
 * fits. {@code ./gradlew runGameTestServer -PwriteTimings} writes every file afresh (then this passes).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TimingsTests {
    private TimingsTests() {}

    /** Where the files are: the build's system property, else tools/art/timings next to the run directory. */
    static Path timingsDir() {
        String dir = System.getProperty("celestialascent.timings.dir");
        return dir != null && !dir.isEmpty() ? Path.of(dir) : Path.of("..", "tools", "art", "timings").toAbsolutePath().normalize();
    }

    /**
     * Every boss of the mod has its file and it holds exactly the live timings ({@link BossTimings#of}); no file is left
     * for a boss that is gone. Compared as JSON, so line ends and spacing do not matter.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void timingsFilesAreCurrent(GameTestHelper h) {
        Path dir = timingsDir();
        boolean write = Boolean.getBoolean("celestialascent.timings.write");
        List<String> stale = new ArrayList<>();
        Set<String> bosses = new TreeSet<>();
        try {
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
                ResourceLocation id = EntityType.getKey(type);
                if (!id.getNamespace().equals(CelestialAscent.MODID) || !(type.create(h.getLevel()) instanceof CelestialBoss boss)) continue;
                JsonObject live = BossTimings.of(boss);
                boss.discard();
                bosses.add(id.getPath());
                if (write) {
                    BossTimings.write(dir, live);
                    continue;
                }
                JsonElement file = BossTimings.read(dir, id.getPath());
                if (file == null) stale.add(id.getPath() + " (no file)");
                else if (!file.equals(live)) stale.add(id.getPath());
            }
            if (Files.isDirectory(dir)) {
                try (Stream<Path> files = Files.list(dir)) {
                    files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".json"))
                            .map(n -> n.substring(0, n.length() - 5)).filter(n -> !bosses.contains(n))
                            .forEach(n -> stale.add(n + " (no such boss)"));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("timings files in " + dir + ": " + e, e);
        }
        h.assertTrue(bosses.size() >= 10, "bosses exported: " + bosses);
        CoreTests.eq(h, List.of(), stale, "timings files in " + dir + " out of date (./gradlew runGameTestServer -PwriteTimings)");
        h.succeed();
    }
}
