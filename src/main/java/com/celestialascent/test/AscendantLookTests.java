package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.titans.Titans;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The First Ascendant's model, his realm look and his clips (decisions E4c, E11). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantLookTests {
    static final String ART = "b3a_art";
    static final String ASSETS = "/assets/" + CelestialAscent.MODID + "/";

    private static InputStream open(GameTestHelper h, String path) {
        InputStream in = AscendantLookTests.class.getResourceAsStream(path);
        h.assertTrue(in != null, path + " exists");
        return in;
    }

    private static JsonObject json(GameTestHelper h, String path) {
        try (InputStream in = open(h, path)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A PNG's width and height, from its IHDR chunk (bytes 16 to 23, big-endian). */
    private static List<Integer> pngSize(GameTestHelper h, String path) {
        try (InputStream in = open(h, path)) {
            byte[] b = in.readNBytes(24);
            h.assertTrue(b.length == 24 && b[12] == 'I' && b[13] == 'H' && b[14] == 'D' && b[15] == 'R', path + " is a PNG");
            int w = ((b[16] & 0xFF) << 24) | ((b[17] & 0xFF) << 16) | ((b[18] & 0xFF) << 8) | (b[19] & 0xFF);
            int ht = ((b[20] & 0xFF) << 24) | ((b[21] & 0xFF) << 16) | ((b[22] & 0xFF) << 8) | (b[23] & 0xFF);
            return List.of(w, ht);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * His model: every bone the Java side and the clips name (the gems, the plates B3b breaks off, B3b's wings and halo, the
     * sword, the cape), the head without a rest turn; an HD texture (an atlas of 128 or more, drawn at twice its size) and
     * its glowmask.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void modelCarriesHisBonesAndTexture(GameTestHelper h) {
        JsonObject g = json(h, ASSETS + "geo/entity/first_ascendant.geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        Set<String> bones = new HashSet<>();
        for (JsonElement b : g.getAsJsonArray("bones")) {
            JsonObject o = b.getAsJsonObject();
            bones.add(o.get("name").getAsString());
            if (o.get("name").getAsString().equals("head")) h.assertFalse(o.has("rotation"), "the head has no rest rotation");
        }
        List<String> want = new ArrayList<>(List.of("root", "body", "torso", "neck", "head", "crown", "sword", "cape", "cape_low",
                "right_arm", "right_forearm", "right_hand", "left_arm", "left_forearm", "left_hand",
                "right_leg", "right_shin", "right_foot", "left_leg", "left_shin", "left_foot",
                "plate_chest", "plate_back", "right_pauldron", "left_pauldron", "right_tasset", "left_tasset"));
        want.addAll(FirstAscendant.GEMS);
        want.addAll(FirstAscendant.B3B_BONES);
        List<String> missing = new ArrayList<>();
        for (String b : want) if (!bones.contains(b)) missing.add(b);
        CoreTests.eq(h, List.of(), missing, "bones his model lacks");
        int tw = g.getAsJsonObject("description").get("texture_width").getAsInt();
        int th = g.getAsJsonObject("description").get("texture_height").getAsInt();
        h.assertTrue(tw >= 128 && th >= 128, "an HD atlas: " + tw + " x " + th);
        CoreTests.eq(h, List.of(2 * tw, 2 * th), pngSize(h, ASSETS + "textures/entity/first_ascendant.png"), "the texture at twice the atlas");
        CoreTests.eq(h, List.of(2 * tw, 2 * th), pngSize(h, ASSETS + "textures/entity/first_ascendant_glowmask.png"), "the glowmask too");
        h.succeed();
    }

    /** The gem of a realm shows only in that realm's phase (none in stage 5); B3b's wings and halo never show in B3a. */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void gemsShowOnlyTheirRealm(GameTestHelper h) {
        for (int p = 0; p <= FirstAscendant.ASCENDED; p++) {
            FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), p, AscensionTier.I);
            h.assertTrue(k.toggledBones().containsAll(FirstAscendant.GEMS) && k.toggledBones().containsAll(FirstAscendant.B3B_BONES),
                    "the gems and B3b's bones are toggled");
            for (int g = 0; g < FirstAscendant.GEMS.size(); g++) {
                CoreTests.eq(h, g == p ? 1f : 0f, k.boneShown(FirstAscendant.GEMS.get(g), 0f), FirstAscendant.GEMS.get(g) + " in phase " + p);
            }
            for (String b : FirstAscendant.B3B_BONES) CoreTests.eq(h, 0f, k.boneShown(b, 0f), b + " hidden in phase " + p);
            k.discard();
        }
        h.succeed();
    }

    /**
     * His four realm looks (decision E4c): a loop per realm, "phase4" for the change into the Void realm, his 2.0 set with
     * them, the fallbacks; every other boss keeps three looks and its set exactly as before.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void realmLoopsAndTransitions(GameTestHelper h) {
        FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), 3, AscensionTier.I);
        CoreTests.eq(h, 4, k.lookStages(), "four realm looks");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "idle_p4", "idle_p4"), List.of(k.stageLoop("idle", 0), k.stageLoop("idle", 1),
                k.stageLoop("idle", 2), k.stageLoop("idle", 3), k.stageLoop("idle", 4)), "his idle per realm; stage 5 capped (B3b raises it)");
        CoreTests.eq(h, List.of("phase2", "phase3", "phase4"), List.of(k.transitionClip(1), k.transitionClip(2), k.transitionClip(3)),
                "his realm changes");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "idle_p4", "walk", "walk_p2", "walk_p3", "walk_p4", "intro", "phase2",
                "phase3", "phase4", "death", "stagger"), k.fullAnimationNames(), "his 2.0 set");
        CoreTests.eq(h, List.of("idle_p4", "idle"), k.animationChain("idle_p4"), "the Void realm's idle falls back to idle");
        CoreTests.eq(h, List.of("walk_p4", "walk"), k.animationChain("walk_p4"), "its walk to walk");
        CoreTests.eq(h, List.of("phase4", "phase"), k.animationChain("phase4"), "its change to phase");
        CelestialBoss titan = Titans.FROST_TITAN.get().create(h.getLevel());
        CoreTests.eq(h, 3, titan.lookStages(), "every other boss: three looks");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "walk", "walk_p2", "walk_p3", "intro", "phase2", "phase3", "death", "stagger"),
                titan.fullAnimationNames(), "the ten's set unchanged");
        CoreTests.eq(h, "idle_p3", titan.stageLoop("idle", 3), "capped at its third look, as phaseVariant");
        CoreTests.eq(h, "phase3", titan.transitionClip(3), "no fourth change for the ten");
        CoreTests.eq(h, List.of("phase4"), titan.animationChain("phase4"), "phase4 is nothing of theirs");
        k.discard();
        titan.discard();
        h.succeed();
    }
}
