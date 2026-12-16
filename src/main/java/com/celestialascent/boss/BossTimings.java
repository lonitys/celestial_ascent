package com.celestialascent.boss;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A boss's timings as one machine-readable file, tools/art/timings/&lt;boss&gt;.json, the single source the art scripts
 * (the *_anims.py clips, validate.py) read instead of copying numbers by hand:
 * <ul>
 *   <li>every attack: windup, active, recovery, duration, impact tick, the stages it runs in (1 to the boss's last
 *       stage: 3, the First Ascendant's 5), its clip;</li>
 *   <li>how many looks the boss has where they are not three ({@code lookStages});</li>
 *   <li>the combos and the stage each starts in;</li>
 *   <li>the scene lengths in both modes (cinematic scenes on and off), a boss's own stage changes too
 *       ({@code transitionByStage}), the stagger and the clips' speed limit;</li>
 *   <li>the controllers' blends and the leads that follow from them ({@link CelestialBoss#attackClipLead()},
 *       {@link CelestialBoss#clipLag()});</li>
 *   <li>what the boss adds itself ({@link CelestialBoss#exportTimings}): model points the gameplay and a clip share (the
 *       grasp's hand), beats of an attack or a scene clip (several impacts, a throw, the death's cracks), and the scene
 *       clips a clip cut short pops into ({@code cutPops}, written only for a boss that has any, with
 *       {@link CelestialBoss#CUT_MARGIN} as {@code cutMargin}), and the stages each attack clip runs in at tier III
 *       ({@code tierThreeStages}, written only for a boss that gives them).</li>
 * </ul>
 * The GameTest {@code TimingsTests.timingsFilesAreCurrent} fails while a checked-in file differs from the live values;
 * {@code ./gradlew runGameTestServer -PwriteTimings} writes them all.
 */
public final class BossTimings {
    private BossTimings() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /**
     * What a boss adds to its timings: model points and beats, in the order given. Numbers are written as doubles (points)
     * or ints (beats), never as floats: Gson writes a float by Float.toString, which reads back as a different double, so
     * a float-valued extra would never match its file again (and {@code TimingsTests} would call it stale for ever).
     */
    public static final class Extras {
        private final Map<String, double[]> points = new LinkedHashMap<>();
        private final Map<String, Map<String, int[]>> beats = new LinkedHashMap<>();
        private final Map<String, String[]> cutPops = new LinkedHashMap<>();
        private final Map<String, int[]> tierThreeStages = new LinkedHashMap<>();

        /** A point of the model (model pixels, Bedrock axes) that the gameplay and a clip both use. */
        public Extras point(String name, Vec3 px) {
            return point(name, px.x, px.y, px.z);
        }

        /** {@link #point(String, Vec3)} from any numbers: each is taken as a double (a float as the double it is). */
        public Extras point(String name, Number x, Number y, Number z) {
            points.put(name, new double[]{x.doubleValue(), y.doubleValue(), z.doubleValue()});
            return this;
        }

        /** A point of several values, one per look of the boss (a walk's speed per stage). */
        public Extras point(String name, double[] values) {
            points.put(name, values.clone());
            return this;
        }

        /** The points as written to the file: name to [x, y, z] (or a value per look), doubles. */
        public JsonObject pointsJson() {
            JsonObject points = new JsonObject();
            this.points.forEach((name, v) -> {
                JsonArray a = new JsonArray();
                for (double c : v) a.add(c);
                points.add(name, a);
            });
            return points;
        }

        /** The beats as written to the file: clip to name to ticks, ints. */
        public JsonObject beatsJson() {
            JsonObject beats = new JsonObject();
            this.beats.forEach((clip, named) -> {
                JsonObject j = new JsonObject();
                named.forEach((name, ticks) -> {
                    JsonArray a = new JsonArray();
                    for (int t : ticks) a.add(t);
                    j.add(name, a);
                });
                beats.add(clip, j);
            });
            return beats;
        }

        /** Ticks of a clip's beat ({@code clip}: "attack.&lt;id&gt;" in attack ticks, or a scene clip in clip ticks). */
        public Extras beat(String clip, String name, int... ticks) {
            beats.computeIfAbsent(clip, c -> new LinkedHashMap<>()).put(name, ticks.clone());
            return this;
        }

        /**
         * The scene clips a clip cut short (an attack's, the stagger) pops into instead of blending
         * ({@link CelestialBoss#cutBlendTicks}), which the art scripts leave out of their seam check (and check every other).
         */
        public Extras cutPops(String clip, String... scenes) {
            cutPops.put(clip, scenes.clone());
            return this;
        }

        /** The cut pops as written to the file: cut clip to scene clips; null when the boss has none. */
        public JsonObject cutPopsJson() {
            if (cutPops.isEmpty()) return null;
            JsonObject o = new JsonObject();
            cutPops.forEach((clip, scenes) -> {
                JsonArray a = new JsonArray();
                for (String s : scenes) a.add(s);
                o.add(clip, a);
            });
            return o;
        }

        /**
         * The stages (1 to the boss's last) an attack's clip can run in at tier III, whose earlier moves draw from a later
         * stage ({@link CelestialBoss#phaseFor(BossAttack)}): the art scripts check its seams in each of them. Written only
         * for a boss that gives them (the First Ascendant), whether or not it pops a cut clip, so none is dropped.
         */
        public Extras tierThreeStages(String clip, int... stages) {
            tierThreeStages.put(clip, stages.clone());
            return this;
        }

        /** The tier-III stages as written to the file: clip to stages, ints; null when the boss gave none. */
        public JsonObject tierThreeStagesJson() {
            if (tierThreeStages.isEmpty()) return null;
            JsonObject o = new JsonObject();
            tierThreeStages.forEach((clip, stages) -> {
                JsonArray a = new JsonArray();
                for (int s : stages) a.add(s);
                o.add(clip, a);
            });
            return o;
        }
    }

    /** The boss's timings as JSON (keys in a fixed order). */
    public static JsonObject of(CelestialBoss boss) {
        JsonObject o = new JsonObject();
        o.addProperty("boss", EntityType.getKey(boss.getType()).getPath());
        o.addProperty("fullAnimationSet", boss.fullAnimationSet());
        // A boss whose looks have other than three stages (CelestialBoss.lookStages: the First Ascendant's realms and his
        // ascended form) writes how many; every other boss writes nothing here, so its file stays as it was.
        if (boss.lookStages() != 3) o.addProperty("lookStages", boss.lookStages());
        JsonObject blend = new JsonObject();
        blend.addProperty("main", boss.mainBlendTicks());
        blend.addProperty("attack", boss.attackBlendTicks());
        o.add("blend", blend);
        JsonObject lead = new JsonObject();
        lead.addProperty("attack", boss.attackClipLead());
        lead.addProperty("scene", boss.clipLag());
        o.add("lead", lead);
        JsonObject scenes = new JsonObject();
        scenes.add("intro", pair("cinematic", CelestialBoss.INTRO_TICKS, "veteran", CelestialBoss.INTRO_TICKS_SEEN));
        scenes.add("transition", pair("cinematic", CelestialBoss.TRANSITION_TICKS, "plain", CelestialBoss.TRANSITION_TICKS_PLAIN));
        // A boss whose change into a stage lasts otherwise (CelestialBoss.transitionTicks) writes those stages' lengths,
        // by stage number (2 up); every other boss writes nothing here, so its file stays as it was.
        JsonObject byStage = new JsonObject();
        for (int p = 1; p <= boss.phaseThresholds().length; p++) {
            int cinematic = boss.transitionTicks(p, true), plain = boss.transitionTicks(p, false);
            if (cinematic != CelestialBoss.TRANSITION_TICKS || plain != CelestialBoss.TRANSITION_TICKS_PLAIN) {
                byStage.add(String.valueOf(p + 1), pair("cinematic", cinematic, "plain", plain));
            }
        }
        if (byStage.size() > 0) scenes.add("transitionByStage", byStage);
        scenes.add("death", pair("cinematic", CelestialBoss.DEATH_TICKS, "plain", CelestialBoss.DEATH_TICKS_PLAIN));
        scenes.addProperty("stagger", CelestialBoss.STAGGER_TICKS);
        scenes.addProperty("maxSpeed", CelestialBoss.MAX_SCENE_SPEED);
        o.add("scenes", scenes);
        int stages = boss.phaseThresholds().length + 1;
        JsonArray attacks = new JsonArray();
        for (BossAttack a : boss.attacks) {
            JsonObject j = new JsonObject();
            j.addProperty("id", a.id);
            j.addProperty("clip", a.animated ? a.animationName() : null);
            j.addProperty("windup", a.windupTicks());
            j.addProperty("active", a.activeTicks());
            j.addProperty("recovery", a.recoveryTicks());
            j.addProperty("duration", a.duration());
            j.addProperty("impact", a.impactTick());
            JsonArray in = new JsonArray();
            for (int p = 0; p < stages; p++) if (a.allowedIn(p)) in.add(p + 1);
            j.add("stages", in);
            j.addProperty("ultimate", a.isUltimate());
            j.addProperty("chainSkipsWindup", a.skipsWindupInChain());
            attacks.add(j);
        }
        o.add("attacks", attacks);
        JsonArray combos = new JsonArray();
        for (BossCombo c : boss.combos) {
            JsonObject j = new JsonObject();
            j.addProperty("id", c.id);
            JsonArray links = new JsonArray();
            for (int i = 0; i < c.size(); i++) links.add(c.link(i, boss).id);
            j.add("links", links);
            j.addProperty("fromStage", c.minPhase + 1);
            combos.add(j);
        }
        o.add("combos", combos);
        Extras x = new Extras();
        boss.exportTimings(x);
        o.add("points", x.pointsJson());
        o.add("beats", x.beatsJson());
        JsonObject pops = x.cutPopsJson();
        if (pops != null) { // only a boss that pops a cut clip (the others' files stay as they were)
            o.add("cutPops", pops);
            o.addProperty("cutMargin", CelestialBoss.CUT_MARGIN);
        }
        JsonObject tierThree = x.tierThreeStagesJson();
        if (tierThree != null) o.add("tierThreeStages", tierThree); // only a boss that gives them (after its pops, if any)
        return o;
    }

    private static JsonObject pair(String a, int va, String b, int vb) {
        JsonObject o = new JsonObject();
        o.addProperty(a, va);
        o.addProperty(b, vb);
        return o;
    }

    /**
     * The file's text: indented JSON with each list of plain values on one line, LF line ends, a final newline. Arrays
     * compare in order: re-registering attacks or beats in another order makes the file stale (on purpose, the art
     * scripts read them in order too).
     */
    public static String text(JsonObject timings) {
        StringBuilder b = new StringBuilder();
        write(b, timings, "");
        return b.append('\n').toString();
    }

    private static void write(StringBuilder b, JsonElement e, String indent) {
        String inner = indent + "  ";
        if (e.isJsonObject()) {
            b.append('{');
            boolean first = true;
            for (Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
                b.append(first ? "\n" : ",\n").append(inner).append(GSON.toJson(en.getKey())).append(": ");
                write(b, en.getValue(), inner);
                first = false;
            }
            b.append(first ? "}" : "\n" + indent + "}");
        } else if (e.isJsonArray()) {
            boolean flat = e.getAsJsonArray().asList().stream().allMatch(JsonElement::isJsonPrimitive);
            b.append('[');
            boolean first = true;
            for (JsonElement x : e.getAsJsonArray()) {
                b.append(first ? "" : ",").append(flat ? (first ? "" : " ") : "\n" + inner);
                write(b, x, inner);
                first = false;
            }
            b.append(flat || first ? "]" : "\n" + indent + "]");
        } else {
            b.append(GSON.toJson(e));
        }
    }

    /** The checked-in file of a boss in {@code dir}, parsed, or null if there is none. */
    public static JsonElement read(Path dir, String boss) throws IOException {
        Path f = dir.resolve(boss + ".json");
        return Files.exists(f) ? JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)) : null;
    }

    /** Writes a boss's file into {@code dir}. */
    public static void write(Path dir, JsonObject timings) throws IOException {
        Files.createDirectories(dir);
        Files.writeString(dir.resolve(timings.get("boss").getAsString() + ".json"), text(timings), StandardCharsets.UTF_8);
    }
}
