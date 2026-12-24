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

    /**
     * The timings round-trip: every boss's live timings, written as the file is written and read back, are equal to
     * themselves (so a stale verdict always means a real change), a float-valued point included (Gson would write a float
     * by Float.toString, which reads back as another double); and the converted bosses' animation files were read as the
     * server started ({@link com.celestialascent.boss.BossClips#warm}), not by the first death of a fight.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void timingsRoundTripAndClipsAreWarm(GameTestHelper h) {
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = EntityType.getKey(type);
            if (!id.getNamespace().equals(CelestialAscent.MODID) || !(type.create(h.getLevel()) instanceof CelestialBoss boss)) continue;
            JsonObject live = BossTimings.of(boss);
            boolean converted = boss.fullAnimationSet();
            boss.discard();
            CoreTests.eq(h, live, com.google.gson.JsonParser.parseString(BossTimings.text(live)), id + ": the timings read back");
            if (converted) h.assertTrue(com.celestialascent.boss.BossClips.cached(id.getPath()), id + ": its clips were read at the server start");
        }
        BossTimings.Extras x = new BossTimings.Extras().point("float_point", 0.1f, 1.3f, -25.7f).beat("attack.test", "hits", 3, 9);
        JsonObject extras = new JsonObject();
        extras.add("points", x.pointsJson());
        extras.add("beats", x.beatsJson());
        CoreTests.eq(h, extras, com.google.gson.JsonParser.parseString(BossTimings.text(extras)), "a float-valued point reads back unchanged");
        h.succeed();
    }
}
