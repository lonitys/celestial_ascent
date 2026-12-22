package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.evolution.Stages;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The armour's stage parts (C1 decision E): the bones' prefixes, the stage IV/V band of the atlas, the stage V glow. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ArmorLookTests {
    private ArmorLookTests() {}

    static final String LOOK = "c1_look";
    static final String ASSETS = "/assets/" + CelestialAscent.MODID + "/";
    static final Map<String, List<String>> SETS = Map.of("titan", List.of("", "_frost", "_tide", "_storm", "_magma"), "imperial", List.of(""),
            "stellar", List.of(""), "void", List.of(""), "ascendant", List.of(""));

    static InputStream open(GameTestHelper h, String path) {
        InputStream in = ArmorLookTests.class.getResourceAsStream(path);
        h.assertTrue(in != null, path + " exists");
        return in;
    }

    static JsonObject geo(GameTestHelper h, String set) {
        try (InputStream in = open(h, ASSETS + "geo/item/armor/" + set + "_armor.geo.json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static BufferedImage png(GameTestHelper h, String path) {
        try (InputStream in = open(h, path)) {
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * client.StageBones' rule, from Stages.boneStage: stage<k>_ shows from stage k (2 to 5), the bare prefix too (as the
     * art's stage_level reads it); every other bone is base, stage1_ among them.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LOOK)
    public static void boneStagesFollowTheirPrefix(GameTestHelper h) {
        CoreTests.eq(h, List.of(2, 3, 4, 5, 1, 1, 1), List.of(Stages.boneStage("stage2_horn"), Stages.boneStage("stage3_crown"),
                Stages.boneStage("stage4_crownPoints"), Stages.boneStage("stage5_crystalHalo"), Stages.boneStage("stage6_x"),
                Stages.boneStage("armorHead"), Stages.boneStage("stage4")), "each bone's stage");
        CoreTests.eq(h, List.of(2, 3, 4, 5, 1), List.of(Stages.boneStage("stage2_"), Stages.boneStage("stage3_"),
                Stages.boneStage("stage4_"), Stages.boneStage("stage5_"), Stages.boneStage("stage1_x")), "the bare prefixes, and stage1_");
        h.succeed();
    }

    /**
     * Decision E.1, for every set that has stage IV/V bones: they come after every other bone, their cubes' UVs lie below
     * every stage I-III cube's footprint (the band), and each texture and its glowmask are twice the declared atlas.
     */
    @GameTest(template = CoreTests.FLOOR, batch = LOOK)
    public static void stagePartsLiveInTheBand(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (var e : SETS.entrySet()) {
            JsonObject g = geo(h, e.getKey());
            int tw = g.getAsJsonObject("description").get("texture_width").getAsInt(), th = g.getAsJsonObject("description").get("texture_height").getAsInt();
            boolean late = false;
            double earlyBottom = 0, lateTop = Double.MAX_VALUE;
            for (JsonElement be : g.getAsJsonArray("bones")) {
                JsonObject b = be.getAsJsonObject();
                int stage = Stages.boneStage(b.get("name").getAsString());
                if (stage >= 4) late = true;
                else if (late) problems.add(e.getKey() + ": " + b.get("name").getAsString() + " after a stage IV/V bone");
                if (!b.has("cubes")) continue;
                for (JsonElement ce : b.getAsJsonArray("cubes")) {
                    JsonObject c = ce.getAsJsonObject();
                    double v = c.getAsJsonArray("uv").get(1).getAsDouble();
                    double hh = Math.floor(c.getAsJsonArray("size").get(1).getAsDouble() + 1e-6) + Math.floor(c.getAsJsonArray("size").get(2).getAsDouble() + 1e-6);
                    if (stage >= 4) lateTop = Math.min(lateTop, v);
                    else earlyBottom = Math.max(earlyBottom, v + hh);
                }
            }
            if (late && lateTop < earlyBottom) problems.add(e.getKey() + ": a stage IV/V cube at v " + lateTop + " above the I-III atlas's end " + earlyBottom);
            for (String variant : e.getValue()) {
                BufferedImage tex = png(h, ASSETS + "textures/item/armor/" + e.getKey() + "_armor" + variant + ".png");
                BufferedImage glow = png(h, ASSETS + "textures/item/armor/" + e.getKey() + "_armor" + variant + "_glowmask.png");
                if (tex.getWidth() != tw * 2 || tex.getHeight() != th * 2) problems.add(e.getKey() + variant + ": texture not twice the atlas");
                if (glow.getWidth() != tex.getWidth() || glow.getHeight() != tex.getHeight()) problems.add(e.getKey() + variant + ": glowmask not the texture's size");
            }
        }
        CoreTests.eq(h, List.of(), problems, "the armour's band");
        h.succeed();
    }
}
